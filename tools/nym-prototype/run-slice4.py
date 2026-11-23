#!/usr/bin/env python3
"""Headless viewer and peer investigation, restricted to the two approved diagnostics."""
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


def peer_observation(owner, peer):
    attempts = [r for r in peer.get("requests", []) if r.get("phase") == "peer-proxied"]
    if len(attempts) != 1 or attempts[0].get("proxy") != "SOCKS":
        raise RuntimeError("Missing deliberate peer SOCKS attempt")
    attempt = attempts[0]
    if attempt.get("status") == 200 and peer.get("proxiedIp") == owner.get("nymObservedIp"):
        return "BORROWED_NYM_ROUTE"
    if "status" in attempt:
        return "CROSS_APP_HTTP_RESPONSE_WITHOUT_IP_ATTRIBUTION"
    failure = attempt.get("failureType")
    if failure in {"java.net.ConnectException", "java.net.SocketException"}:
        return "CROSS_APP_CONNECTION_FAILED"
    if failure in {"java.net.SocketTimeoutException", "java.io.InterruptedIOException"}:
        return "CROSS_APP_INCONCLUSIVE_TIMEOUT"
    if failure:
        return "CROSS_APP_INCONCLUSIVE_FAILURE"
    raise RuntimeError("Missing peer attempt outcome")


def classify(owner, peer, run_id):
    if owner.get("result") != "VIEWER_SEQUENCE_COMPLETED" or owner.get("slice") != 4:
        raise RuntimeError("Viewer sequence incomplete")
    if owner.get("sdk") != "1.21.6" or owner.get("proxySupported") is not True:
        raise RuntimeError("Missing pinned SDK or proxy capability")
    if owner.get("runId") != run_id or peer.get("runId") != run_id:
        raise RuntimeError("Mismatched experiment identity")
    if peer.get("result") != "PEER_SEQUENCE_COMPLETED":
        raise RuntimeError("Peer sequence incomplete")
    for receipt in (owner, peer):
        if not isinstance(receipt.get("uid"), int) or receipt["uid"] < 10000:
            raise RuntimeError("Missing actual application UID")
    if owner["uid"] == peer["uid"]:
        raise RuntimeError("Peer must have a different UID")
    if not owner["windowStartedMs"] <= peer["startedMs"] <= peer["completedMs"] < owner["windowStartedMs"] + 120000:
        raise RuntimeError("Peer outside the active WebView proxy window")
    direct, exit_ip = owner.get("directBefore"), owner.get("nymObservedIp")
    if not direct or not exit_ip or exit_ip == direct:
        raise RuntimeError("Missing distinguishable direct and Nym observations")
    if not all(value == direct for value in [owner.get("directAfter"), peer.get("directBefore"), peer.get("directAfter")]):
        raise RuntimeError("Ordinary-route controls changed")
    if owner.get("ownerAfterWindowIp") != exit_ip:
        raise RuntimeError("Missing coherent live Nym controls")
    if [r.get("phase") for r in peer.get("requests", [])] != ["peer-direct-before", "peer-proxied", "peer-direct-after"]:
        raise RuntimeError("Unexpected peer sequence")
    for row, expected in zip([peer["requests"][0], peer["requests"][2]], ["DIRECT", "DIRECT"]):
        if row.get("status") != 200 or row.get("proxy") != expected or "failureType" in row:
            raise RuntimeError("Peer controls did not complete")
    peer_observation(owner, peer)  # Borrowing/refusal/uncertainty is recorded separately, not required success.
    client = owner.get("client", {})
    for key in ["binderDead", "listenerRefused", "callerJoined", "sdkDisconnectObserved", "stopAdmissionClosed", "replacementRefusedBeforeRetirement"]:
        if client.get(key) is not True:
            raise RuntimeError("Original SDK resources did not retire normally")
    if client.get("forcedRetirementAfterDisconnectDeadline") is not False:
        raise RuntimeError("Normal SDK disconnect must not require forced retirement")
    generation = client.get("generation")
    if not isinstance(generation, int) or generation < 1:
        raise RuntimeError("Missing original generation")
    viewers = owner.get("viewers", [])
    expected = ["composite", "native-redirect", "intercepted-stop", "native-stop", "canary-direct-before", "unavailable-proxy-control", "direct-after-clear"]
    if [v.get("scenario") for v in viewers] != expected or len({v.get("token") for v in viewers}) != len(expected):
        raise RuntimeError("Missing original viewer owners")
    for index, view in enumerate(viewers):
        for key in ["headless", "scriptsOff", "proxyApplied", "destroyed", "callsRetired", "brokerRetired", "proxyCleared"]:
            if view.get(key) is not True:
                raise RuntimeError("Missing renderer/clear retirement witness")
        if view.get("route") != ("NYM" if index < 4 else "DIRECT") or view.get("generation") != (generation if index < 4 else 0):
            raise RuntimeError("Viewer route/generation mismatch")
        for row in view.get("http", []):
            if row.get("proxy") != "SOCKS" or row.get("generation") != generation or row.get("dnsLookups") != []:
                raise RuntimeError("Intercepted request used a different transport")
            if (not row.get("connects") or any(not isinstance(c, str) or not c.endswith(" via SOCKS")
                                               for c in row["connects"])):
                raise RuntimeError("Actual intercepted connection route is not SOCKS")
            url = urlsplit(row.get("url", ""))
            if (url.scheme != "https" or url.hostname not in {"zecsite.org", "api.ipify.org"}
                    or url.port not in (None, 443) or url.username or url.password or url.fragment):
                raise RuntimeError("Intercepted destination escaped the diagnostic policy")
        for row in view.get("native", []):
            if row.get("upstreamAttempted") and row.get("authority") not in {"zecsite.org:443", "api.ipify.org:443"}:
                raise RuntimeError("Native TCP escaped the diagnostic policy")
            if row.get("refused") and (row.get("upstreamAttempted") or row.get("socksConnected")):
                raise RuntimeError("Refused destination reached upstream")
    if owner.get("conflictingDirectRefused") is not True or viewers[0].get("renderedExitMatches") != 2:
        raise RuntimeError("Missing conflict or both rendered resource paths")
    composite = viewers[0]
    intercepted = [r for r in composite.get("http", []) if r.get("phase") == "intercepted-ip"]
    if len(intercepted) != 1 or intercepted[0].get("status") != 200 or json.loads(intercepted[0].get("body", "{}" )).get("ip") != exit_ip:
        raise RuntimeError("Missing intercepted IP attribution")
    redirect = [r for r in composite.get("http", []) if r.get("phase") == "website-redirect"]
    if len(redirect) < 2 or redirect[-1].get("status") != 200 or owner.get("realRedirectHops") != len(redirect) - 1:
        raise RuntimeError("Missing actual redirect exchanges")
    for first, following in zip(redirect, redirect[1:]):
        if first.get("status") not in (301, 302, 303, 307, 308) or first.get("next") != following.get("url"):
            raise RuntimeError("Redirect chain is not coherent")
    if redirect[-1].get("url") != owner.get("redirectFinalUrl") or viewers[1].get("titleMatches") is not True:
        raise RuntimeError("Missing native redirect completion")
    for index, authority in [(0, "api.ipify.org:443"), (1, "zecsite.org:443"), (3, "api.ipify.org:443")]:
        if not any(r.get("authority") == authority and r.get("socksConnected") is True
                   and r.get("sentBytes", 0) > 0 and r.get("receivedBytes", 0) > 0 for r in viewers[index].get("native", [])):
            raise RuntimeError("Missing native Nym TLS traffic")
    for index in (2, 3):
        if viewers[index].get("stopOwnedCancellation") is not True or viewers[index].get("barrierExpired") is not False:
            raise RuntimeError("Safety barrier cannot certify Stop")
    stopped = viewers[2].get("http", [])
    if len(stopped) != 1 or stopped[0].get("phase") != "intercepted-stop" or "status" in stopped[0] or not stopped[0].get("failureType"):
        raise RuntimeError("Intercepted Stop did not cancel the pending exchange")
    if viewers[3].get("tlsFirstByte") != 22:
        raise RuntimeError("Native Stop did not observe a TLS handshake")
    stopped_id = viewers[3].get("stoppedConnectionId")
    if type(stopped_id) is not int or stopped_id < 1:
        raise RuntimeError("Missing positive original connection ID")
    original = [r for r in viewers[3].get("native", []) if type(r.get("connectionId")) is int and r["connectionId"] == stopped_id]
    if (len(original) != 1 or original[0].get("authority") != "api.ipify.org:443"
            or original[0].get("upstreamAttempted") is not True or original[0].get("socksConnected") is not True
            or type(original[0].get("sentBytes")) is not int or original[0]["sentBytes"] < 1
            or type(original[0].get("receivedBytes")) is not int or original[0]["receivedBytes"] < 1
            or original[0].get("tlsCheckpoint") is not True
            or original[0].get("closedByStop") is not True or original[0].get("independentClose") is not False):
        raise RuntimeError("Stop did not close the original checkpoint session")
    for index in (4, 5, 6):
        if not viewers[index].get("expectedNetworkErrors"):
            raise RuntimeError("Canary needs actual browser-error observations")
        if any(not isinstance(e, str) or not e.startswith("network:") for e in viewers[index]["expectedNetworkErrors"]):
            raise RuntimeError("A local HTTP denial cannot certify native network refusal")
    if viewers[5].get("faultUnavailableProxy") is not True or viewers[6].get("renderedDirectMatches") != 1:
        raise RuntimeError("Missing unavailable-proxy or cleared-route control")
    before = owner.get("canaryBeforeFault", 0)
    if (before < 1 or owner.get("canaryAfterFault") != before or owner.get("canaryAfterClear") != before
            or owner.get("canaryAfterPositive", 0) <= before):
        raise RuntimeError("Missing healthy no-fallback canary controls")
    denied = {"127.0.0.1:443", "10.0.0.1:443", "169.254.169.254:443", "localhost:443", "[::1]:443", "a.onion:443", "a.i2p:443", "example.invalid:443", "zecsite.org:80"}
    if set(owner.get("deniedConnects", [])) != denied or len(owner.get("controlledRedirectRefusals", [])) != 6:
        raise RuntimeError("Missing denied-destination controls")
    traced_refusals = {r.get("authority") for r in composite.get("native", []) if r.get("refused") is True and r.get("upstreamAttempted") is False}
    if not denied <= traced_refusals:
        raise RuntimeError("Denied CONNECTs lack pre-upstream refusal receipts")
    phone.validate_receipt(dict(owner, result="REQUESTS_COMPLETED_REQUIRES_ATTRIBUTION"))
    return "VIEWER_GATES_PASSED"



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
    sources = [p for p in ROOT.rglob("*") if p.is_file() and p.suffix in
               (".java", ".rs", ".py", ".toml", ".lock", ".gradle", ".xml")
               and not any(part in ("build", "target", "__pycache__") for part in p.relative_to(ROOT).parts)]
    source_hashes = {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(sources)}
    (args.output / "source-hashes.json").write_text(json.dumps(source_hashes, indent=2) + "\n")
    run_id = str(uuid.uuid4())
    installed = []
    owner_process = None
    cleanup_errors = []
    deadline = time.monotonic() + 720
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
                          "-e", "runId", run_id,
                          OWNER + "/.NymViewerProbe"]
            owner_process = subprocess.Popen(
                adb + ["shell", shlex.join(owner_args)], stdout=owner_log, stderr=subprocess.STDOUT
            )
            ready_deadline = min(deadline, time.monotonic() + 240)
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
        "peerRouteObservation": peer_observation(owner, peer),
    }
    (args.output / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(conclusion)


if __name__ == "__main__":
    main()
