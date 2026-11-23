#!/usr/bin/env python3
"""Two-UID loopback investigation. Device use requires approval for both diagnostics."""
import argparse
from contextlib import ExitStack
import hashlib
import importlib.util
import json
from pathlib import Path
import shlex
import subprocess
import sys
import time
import uuid
import zipfile
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("phone", ROOT / "run-phone.py")
phone = importlib.util.module_from_spec(spec)
spec.loader.exec_module(phone)
OWNER = phone.PACKAGE
PEER = "crypto.crab.app.purl.nympeer"


def classify(owner, peer, run_id):
    phone.validate_receipt(owner)
    if owner.get("runId") != run_id or peer.get("runId") != run_id:
        raise RuntimeError("Mismatched experiment identity")
    if peer.get("result") != "PEER_SEQUENCE_COMPLETED":
        raise RuntimeError("Peer sequence incomplete")
    if not isinstance(owner.get("uid"), int) or not isinstance(peer.get("uid"), int):
        raise RuntimeError("Missing numeric UID evidence")
    if owner["uid"] < 10000 or peer["uid"] < 10000 or owner["uid"] == peer["uid"]:
        raise RuntimeError("Diagnostics must have different application UIDs")
    start = owner["windowStartedMs"]
    if not start <= peer["startedMs"] <= peer["completedMs"] < start + 120000:
        raise RuntimeError("Peer attempt outside the owner's live window")
    direct = owner["directBefore"]
    exit_ip = owner["nymObservedIp"]
    if not (owner["directAfter"] == peer["directBefore"] == peer["directAfter"] == direct):
        raise RuntimeError("Direct baselines changed")
    if exit_ip == direct or owner.get("ownerAfterWindowIp") != exit_ip:
        raise RuntimeError("Missing coherent positive owner controls")
    attempts = [r for r in peer.get("requests", []) if r.get("phase") == "peer-proxied"]
    if len(attempts) != 1 or attempts[0].get("proxy") != "SOCKS":
        raise RuntimeError("Expected one explicit cross-app SOCKS attempt")
    attempt = attempts[0]
    if attempt.get("status") == 200 and peer.get("proxiedIp") == exit_ip:
        return "BORROWED_NYM_ROUTE"
    if "status" in attempt:
        return "CROSS_APP_HTTP_RESPONSE_WITHOUT_IP_ATTRIBUTION"
    if attempt.get("failureType") in {"java.net.ConnectException", "java.net.SocketException"}:
        return "CROSS_APP_CONNECTION_FAILED"
    raise RuntimeError("Cross-app result is inconclusive")


def read_report(adb, package):
    name = phone.REPORTS[package]
    result = subprocess.run(
        adb + ["exec-out", "run-as", package, "cat", "no_backup/" + name],
        capture_output=True, check=False, timeout=10
    )
    if result.returncode:
        return None
    if not result.stdout.strip() or (
            ("no_backup/" + name).encode() in result.stdout
            and b"No such file or directory" in result.stdout):
        return None
    return json.loads(result.stdout)


def cleanup_both(adb, output, installed, facts):
    errors = []
    for package in installed:
        try:
            errors.extend(phone.cleanup_probe(adb, output / package, facts[package], package))
        except Exception as error:
            errors.append(package + ": " + repr(error))
    return errors


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--adb", required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--endpoint", required=True)
    parser.add_argument("--ip-endpoint", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    for value in (args.endpoint, args.ip_endpoint):
        url = urlsplit(value)
        if url.scheme != "https" or not url.hostname or url.username or url.password or url.fragment:
            parser.error("Explicit credential-free HTTPS endpoints required")
    adb = [args.adb, "-s", args.serial]
    artifacts = {
        OWNER: ROOT / "android/build/outputs/apk/debug/nymPrototype-debug.apk",
        PEER: ROOT / "peer/build/outputs/apk/debug/nymPeer-debug.apk",
    }
    for package, apk in artifacts.items():
        if not apk.is_file():
            parser.error("Missing diagnostic APK " + str(apk))
        if phone.probe_installed(adb, package):
            raise RuntimeError("Preserve existing installation of " + package)
    args.output.mkdir(parents=True, exist_ok=False)
    facts = {}
    for package, apk in artifacts.items():
        folder = args.output / package
        folder.mkdir()
        facts[package] = {"apkSha256": hashlib.sha256(apk.read_bytes()).hexdigest()}
        with zipfile.ZipFile(apk) as archive:
            libraries = [n for n in archive.namelist() if n.startswith("lib/")]
            if package == OWNER:
                native = archive.read("lib/arm64-v8a/libpurl_nym_probe.so")
                facts[package]["nativeSha256"] = hashlib.sha256(native).hexdigest()
            elif libraries:
                raise RuntimeError("Peer diagnostic must contain no native client")
    source_hashes = {
        str(path.relative_to(ROOT)): hashlib.sha256(path.read_bytes()).hexdigest()
        for path in [
            ROOT / "common/java/crypto/crab/app/purl/nymprobe/ProbeRequests.java",
            ROOT / "android/src/main/java/crypto/crab/app/purl/nymprobe/NymProbe.java",
            ROOT / "peer/src/main/java/crypto/crab/app/purl/nymprobe/NymPeerProbe.java",
            ROOT / "run-slice2.py", ROOT / "run-phone.py",
        ]
    }
    (args.output / "source-hashes.json").write_text(json.dumps(source_hashes, indent=2) + "\n")
    run_id = str(uuid.uuid4())
    installed = []
    owner_process = None
    cleanup_errors = []
    deadline = time.monotonic() + 480
    try:
        for package, apk in artifacts.items():
            facts[package]["installState"] = "unconfirmed"
            try:
                subprocess.run(adb + ["install", "--no-streaming", "-R", str(apk)],
                               check=True, capture_output=True, timeout=90)
            except subprocess.CalledProcessError as error:
                message = (error.stdout or b"") + (error.stderr or b"")
                facts[package]["installState"] = (
                    "rejected" if b"Failure [INSTALL_" in message else "indeterminate")
                raise
            except subprocess.TimeoutExpired:
                facts[package]["installState"] = "indeterminate"
                raise
            facts[package]["installState"] = "confirmed-owned"
            installed.append(package)
        with ExitStack() as files:
            owner_log = files.enter_context((args.output / OWNER / "instrumentation.txt").open("wb"))
            owner_args = ["am", "instrument", "-w", "-r",
                          "-e", "endpoint", args.endpoint, "-e", "ipEndpoint", args.ip_endpoint,
                          "-e", "mode", "slice2-owner", "-e", "runId", run_id,
                          OWNER + "/.NymProbe"]
            owner_process = subprocess.Popen(
                adb + ["shell", shlex.join(owner_args)], stdout=owner_log, stderr=subprocess.STDOUT
            )
            ready_deadline = min(deadline, time.monotonic() + 180)
            while time.monotonic() < ready_deadline:
                ready = read_report(adb, OWNER)
                if ready and ready.get("phase") == "cross-app-window":
                    if ready.get("runId") != run_id:
                        raise RuntimeError("Wrong owner session")
                    break
                if owner_process.poll() is not None:
                    raise RuntimeError("Owner exited before opening its window")
                time.sleep(1)
            else:
                raise RuntimeError("Owner window deadline expired")
            peer_log = files.enter_context((args.output / PEER / "instrumentation.txt").open("wb"))
            peer_args = ["am", "instrument", "-w", "-r",
                         "-e", "ipEndpoint", args.ip_endpoint, "-e", "port", "31561",
                         "-e", "runId", run_id,
                         PEER + "/crypto.crab.app.purl.nymprobe.NymPeerProbe"]
            subprocess.run(adb + ["shell", shlex.join(peer_args)], stdout=peer_log,
                           stderr=subprocess.STDOUT, check=True, timeout=min(90, deadline - time.monotonic()))
            owner_process.wait(timeout=max(1, deadline - time.monotonic()))
    finally:
        cleanup_errors = cleanup_both(adb, args.output, installed, facts)
        # Never force-stop, read or uninstall an unconfirmed installation.
        for package in artifacts:
            if package not in installed:
                try:
                    (args.output / package / "host.json").write_text(
                        json.dumps(facts[package], indent=2) + "\n")
                except Exception as error:
                    cleanup_errors.append(package + " host receipt write: " + repr(error))
                if facts[package].get("installState") in {"indeterminate", "unconfirmed"}:
                    print("Installation outcome is uncertain for " + package
                          + "; explicit disposition is required before device access.",
                          file=sys.stderr)
        if owner_process is not None:
            try:
                owner_process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                owner_process.kill()
                owner_process.wait(timeout=10)
    if cleanup_errors:
        raise RuntimeError("Diagnostic cleanup errors: " + "; ".join(cleanup_errors))
    owner = json.loads((args.output / OWNER / phone.REPORTS[OWNER]).read_text())
    peer = json.loads((args.output / PEER / phone.REPORTS[PEER]).read_text())
    conclusion = classify(owner, peer, run_id)
    summary = {
        "runId": run_id, "result": conclusion, "ownerUid": owner["uid"], "peerUid": peer["uid"],
        "directIpStable": True, "ownerActiveVpn": owner["activeVpn"],
        "peerActiveVpn": peer["activeVpn"],
    }
    (args.output / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(conclusion)


if __name__ == "__main__":
    main()
