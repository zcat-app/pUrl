#!/usr/bin/env python3
"""Run the explicit P-061 diagnostic on one selected phone, with a host deadline."""
import argparse
import hashlib
import json
from pathlib import Path
import shlex
import subprocess
import sys
import zipfile
from urllib.parse import urlsplit

PACKAGE = "crypto.crab.app.purl.nymprobe"
REPORTS = {
    PACKAGE: "slice1-report.json",
    "crypto.crab.app.purl.nympeer": "slice2-peer-report.json",
}


def probe_installed(adb, package=PACKAGE):
    if package not in REPORTS:
        raise ValueError("Unknown diagnostic package")
    result = subprocess.run(
        adb + ["shell", "pm path " + package],
        check=False, capture_output=True, timeout=30
    )
    if result.returncode == 1 and not result.stdout.strip() and not result.stderr.strip():
        return False
    if result.returncode == 0 and result.stdout.startswith(b"package:") and not result.stderr.strip():
        return True
    raise RuntimeError("Could not establish diagnostic package status")


def cleanup_probe(adb, output, facts, package=PACKAGE):
    report_name = REPORTS[package]
    errors = []
    try:
        subprocess.run(
            adb + ["shell", "am force-stop " + package],
            check=True, capture_output=True, timeout=30
        )
    except Exception as error:
        errors.append("force-stop: " + repr(error))
    try:
        receipt = subprocess.run(
            adb + ["exec-out", "run-as", package, "cat", "no_backup/" + report_name],
            check=False, capture_output=True, timeout=30
        )
        facts["receiptExitCode"] = receipt.returncode
        (output / report_name).write_bytes(receipt.stdout)
        if receipt.returncode:
            errors.append("receipt read exit code " + str(receipt.returncode))
    except Exception as error:
        errors.append("receipt collection: " + repr(error))
    # Uninstall is independent of force-stop, receipt collection and local disk I/O.
    try:
        subprocess.run(adb + ["uninstall", package], check=True, capture_output=True, timeout=30)
        facts["uninstalled"] = True
    except Exception as error:
        errors.append("uninstall: " + repr(error))
    facts["cleanupErrors"] = errors
    try:
        (output / "host.json").write_text(json.dumps(facts, indent=2) + "\n")
    except Exception as error:
        errors.append("host receipt write: " + repr(error))
    if errors:
        print("Diagnostic cleanup errors: " + "; ".join(errors), file=sys.stderr)
    return errors


def validate_receipt(receipt):
    if receipt.get("result") != "REQUESTS_COMPLETED_REQUIRES_ATTRIBUTION":
        raise RuntimeError("Probe did not complete; inspect the recorded failure")
    controls = [entry for entry in receipt.get("requests", []) if entry.get("phase") == "unavailable"]
    if len(controls) != 1:
        raise RuntimeError("Expected exactly one stopped-proxy request")
    control = controls[0]
    connection_errors = {"java.net.ConnectException", "java.net.SocketException"}
    if ("status" in control or control.get("failureType") not in connection_errors
            or control.get("proxy") != "SOCKS" or not receipt.get("listenerRefusedAfterStop")):
        raise RuntimeError("Stopped-proxy control must fail the connection without an HTTP response")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--adb", type=Path, required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--endpoint", required=True)
    parser.add_argument("--ip-endpoint", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    for value in (args.endpoint, args.ip_endpoint):
        endpoint = urlsplit(value)
        if endpoint.scheme != "https" or not endpoint.hostname or endpoint.username or endpoint.password or endpoint.fragment:
            parser.error("endpoints must be explicit credential-free HTTPS URLs")
    args.output.mkdir(parents=True, exist_ok=False)
    root = Path(__file__).resolve().parent
    apk = root / "android/build/outputs/apk/debug/nymPrototype-debug.apk"
    if not apk.is_file():
        parser.error("build the diagnostic APK first")
    with zipfile.ZipFile(apk) as archive:
        library = archive.read("lib/arm64-v8a/libpurl_nym_probe.so")
        if library[:4] != b"\x7fELF" or library[4] != 2 or int.from_bytes(library[18:20], "little") != 183:
            raise RuntimeError("APK must contain the ARM64 native diagnostic library")
    adb = [str(args.adb), "-s", args.serial]

    def shell(*words, **kwargs):
        return subprocess.run(
            adb + ["shell", shlex.join(words)],
            check=True, capture_output=True, timeout=30, **kwargs
        )

    # Preserve any pre-existing diagnostic installation.
    if probe_installed(adb):
        raise RuntimeError("Diagnostic package already installed; choose its disposition explicitly")
    device = shell("getprop", "ro.product.model").stdout.decode().strip()
    facts = {
        "model": device,
        "sdk": shell("getprop", "ro.build.version.sdk").stdout.decode().strip(),
        "abi": shell("getprop", "ro.product.cpu.abilist").stdout.decode().strip(),
        "pageSize": shell("getconf", "PAGESIZE").stdout.decode().strip(),
        "apkSha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "nativeSha256": hashlib.sha256(library).hexdigest(),
        "sourceSha256": {
            str(path.relative_to(root)): hashlib.sha256(path.read_bytes()).hexdigest()
            for path in [
                root / "native/Cargo.toml",
                root / "native/Cargo.lock",
                root / "native/src/lib.rs",
                root / "android/src/main/java/crypto/crab/app/purl/nymprobe/NymProbe.java",
                root / "android/src/main/java/crypto/crab/app/purl/nymprobe/NymNative.java",
            ]
        },
        "endpoint": args.endpoint,
        "ipEndpoint": args.ip_endpoint,
    }
    (args.output / "host.json").write_text(json.dumps(facts, indent=2) + "\n")
    installed = False
    cleanup_errors = []
    try:
        subprocess.run(adb + ["install", "--no-streaming", "-R", str(apk)], check=True, timeout=90)
        installed = True
        command = ["am", "instrument", "-w", "-r", "-e", "endpoint", args.endpoint,
                   "-e", "ipEndpoint", args.ip_endpoint,
                   PACKAGE + "/.NymProbe"]
        with (args.output / "instrumentation.txt").open("wb") as stream:
            try:
                subprocess.run(
                    adb + ["shell", shlex.join(command)], stdout=stream,
                    stderr=subprocess.STDOUT, check=True, timeout=480
                )
            except subprocess.TimeoutExpired:
                facts["hostDeadlineExpired"] = True
    except Exception as error:
        facts["runFailure"] = repr(error)
        raise
    finally:
        if installed:
            cleanup_errors = cleanup_probe(adb, args.output, facts)
    if cleanup_errors:
        raise RuntimeError("Diagnostic cleanup reported errors; inspect its recorded results")
    receipt = json.loads((args.output / "slice1-report.json").read_text())
    if facts.get("hostDeadlineExpired"):
        raise RuntimeError("Probe exceeded its host deadline")
    validate_receipt(receipt)
    print("HTTP/control sequence completed. Exit attribution requires inspecting the receipt.")


if __name__ == "__main__":
    main()
