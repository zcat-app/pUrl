#!/usr/bin/env python3
"""Lifecycle diagnostic, restricted to the approved owner package and report."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import shlex
import subprocess
import sys
import zipfile
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("phone", ROOT / "run-phone.py")
phone = importlib.util.module_from_spec(spec)
spec.loader.exec_module(phone)


def classify(receipt):
    if receipt.get("result") != "LIFECYCLE_OBSERVED" or receipt.get("slice") != 3:
        raise RuntimeError("Lifecycle sequence incomplete")
    if not isinstance(receipt.get("uid"), int) or receipt["uid"] < 10000 or receipt.get("sdk") != "1.21.6":
        raise RuntimeError("Missing application UID or pinned SDK")
    required = ["staleReadyRejected", "firstExitDiffersFromDirect", "freshExitDiffersFromDirect",
                "postRetirementQuiet", "stoppedProxyConnectionRefused", "directIpStable"]
    if (any(receipt.get(key) is not True for key in required) or receipt.get("recoveryAutomaticLoads") != 0
            or receipt.get("refusalAutomaticLoads") != 0):
        raise RuntimeError("Missing lifecycle or route control")
    sessions = receipt.get("sessions", [])
    if [s.get("scenario") for s in sessions] != ["startup-stop", "active-fetch-stop",
                                                "controlled-refusal-blocked-stop", "ready-unexpected-death",
                                                "fresh-idle-stop"]:
        raise RuntimeError("Missing lifecycle scenarios")
    if len({s.get("generation") for s in sessions}) != 5 or len({s.get("pid") for s in sessions}) != 5:
        raise RuntimeError("Expected five distinct original generations and processes")
    for session in sessions:
        if not isinstance(session.get("generation"), int) or session["generation"] <= 0:
            raise RuntimeError("Missing generation identity")
        if any(session.get(k) is not True for k in ["stopAdmissionClosed", "replacementRefusedBeforeRetirement",
                                                    "binderDead", "listenerRefused", "callerJoined"]):
            raise RuntimeError("Original retirement evidence incomplete")
        if session.get("uid") != receipt.get("uid") or not session.get("process", "").endswith(":nymLifecycle"):
            raise RuntimeError("SDK must be inside the approved package's private process")
        if not isinstance(session.get("pid"), int) or session["pid"] <= 0 or session["pid"] == receipt.get("mainPid"):
            raise RuntimeError("Missing private-process evidence")
    if (sessions[0].get("observedStartupStage") not in (2, 3)
            or sessions[0].get("abortAcceptedStage") not in (2, 3)):
        raise RuntimeError("Stop did not observe actual native startup")
    if any(sessions[1].get(k) is not True for k in ["requestHeadersCallbackObserved", "controlledHeadersBarrier",
                                                  "activeCallCancelled", "activeCallerJoined", "stopOwnedCancellation"]):
        raise RuntimeError("Missing original active-call evidence")
    if sessions[1].get("barrierExpiredOrInterrupted") is not False:
        raise RuntimeError("Barrier safety cancellation cannot certify Stop")
    refused = sessions[2]
    if (any(refused.get(k) is not True for k in ["controlledRefusalObserved", "refusedReadyAdmission",
                                               "forcedRetirementAfterDisconnectDeadline"])
            or refused.get("sdkDisconnectObserved") is not False or not 10000 <= refused.get("stopMs", 0) < 16000):
        raise RuntimeError("Missing controlled refusal/deadline fallback evidence")
    death = sessions[3]
    if (any(death.get(k) is not True for k in ["readyBeforeUnexpectedDeath", "unexpectedDeathObserved",
                                             "deadLoadRefusedBeforeDispatch", "deadRegistrationRefusedBeforeDispatch"])
            or death.get("abortAcceptedStage") != 4):
        raise RuntimeError("Missing ready-death admission checks")
    for session in (sessions[1], sessions[4]):
        if session.get("sdkDisconnectObserved") is not True:
            raise RuntimeError("Normal SDK disconnect was not observed; inspect forced retirement")
        if session.get("forcedRetirementAfterDisconnectDeadline") is not False:
            raise RuntimeError("Forced retirement cannot certify normal SDK Stop")
        if session.get("native", {}).get("sdk") != "1.21.6":
            raise RuntimeError("Unexpected SDK")
    quiet = receipt.get("retiredOwnUid", {})
    if quiet.get("txBytes") != 0 or quiet.get("rxBytes") != 0 or quiet.get("elapsedMs", 0) < 3000:
        raise RuntimeError("No measured post-retirement quiet window")
    idle = receipt.get("idleOwnUid", {})
    if (idle.get("elapsedMs", 0) < 3000 or idle.get("txBytes", -1) < 0
            or idle.get("rxBytes", -1) < 0 or idle["txBytes"] + idle["rxBytes"] <= 0):
        raise RuntimeError("No positive own-UID idle-traffic observation")
    phases = ["direct-before", "active-generation-positive", "controlled-active-fetch",
              "dead-generation-registration",
              "explicit-recovery-ip", "explicit-recovery-website", "unavailable", "direct-after"]
    if [r.get("phase") for r in receipt.get("requests", [])] != phases or receipt.get("explicitLoads") != 4:
        raise RuntimeError("Unexpected request sequence or replay")
    for phase in ["active-generation-positive", "explicit-recovery-ip", "explicit-recovery-website"]:
        matches = [r for r in receipt.get("requests", []) if r.get("phase") == phase]
        if len(matches) != 1 or matches[0].get("status") != 200 or matches[0].get("proxy") != "SOCKS":
            raise RuntimeError("Missing positive explicit SOCKS load")
    by_phase = {r["phase"]: r for r in receipt["requests"]}
    try:
        direct = []
        for phase in ("direct-before", "direct-after"):
            entry = by_phase[phase]
            if entry.get("proxy") != "DIRECT" or entry.get("status") != 200:
                raise RuntimeError("Missing direct route control")
            direct.append(json.loads(entry["body"])["ip"])
        if direct[0] != direct[1]:
            raise RuntimeError("Changed direct baseline")
        for phase in ("active-generation-positive", "explicit-recovery-ip"):
            if json.loads(by_phase[phase]["body"])["ip"] == direct[0]:
                raise RuntimeError("Observed Nym IP equals direct baseline")
    except (ValueError, KeyError, TypeError) as error:
        raise RuntimeError("Invalid IP observation") from error
    for request in receipt.get("requests", []):
        if request.get("proxy") == "SOCKS" and request.get("dnsLookups") != []:
            raise RuntimeError("Unexpected local destination DNS callback")
    controls = [r for r in receipt.get("requests", []) if r.get("phase") == "unavailable"]
    if (len(controls) != 1 or "status" in controls[0] or controls[0].get("proxy") != "SOCKS"
            or controls[0].get("failureType") not in {"java.net.ConnectException", "java.net.SocketException"}):
        raise RuntimeError("Stopped proxy must refuse connection without HTTP")
    active = [r for r in receipt.get("requests", []) if r.get("phase") == "controlled-active-fetch"]
    if (len(active) != 1 or "status" in active[0] or not active[0].get("failureType")
            or active[0].get("proxy") != "SOCKS" or active[0].get("dnsLookups") != []):
        raise RuntimeError("Original active fetch did not fail before HTTP delivery")
    rejected = by_phase["dead-generation-registration"]
    if ("status" in rejected or rejected.get("proxy") != "SOCKS" or rejected.get("connects") != []
            or rejected.get("failureType") != "java.io.IOException"):
        raise RuntimeError("Dead generation did not refuse registration before connect")
    return "LIFECYCLE_GATES_PASSED"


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
    if phone.probe_installed(adb):
        raise RuntimeError("Preserve the existing diagnostic installation")
    apk = ROOT / "android/build/outputs/apk/debug/nymPrototype-debug.apk"
    if not apk.is_file():
        parser.error("Build the diagnostic first")
    args.output.mkdir(parents=True, exist_ok=False)
    with zipfile.ZipFile(apk) as archive:
        native = archive.read("lib/arm64-v8a/libpurl_nym_probe.so")
    sources = [p for p in ROOT.rglob("*") if p.is_file() and (
        p.suffix in (".java", ".rs", ".py", ".toml", ".lock", ".gradle", ".xml"))
        and not any(part in ("build", "target", "__pycache__") for part in p.relative_to(ROOT).parts)]
    facts = {
        "apkSha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "nativeSha256": hashlib.sha256(native).hexdigest(),
        "sourceSha256": {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(sources)},
        "installState": "unconfirmed", "endpoint": args.endpoint, "ipEndpoint": args.ip_endpoint,
    }
    owned = False
    errors = []
    try:
        try:
            subprocess.run(adb + ["install", "--no-streaming", "-R", str(apk)],
                           check=True, capture_output=True, timeout=90)
        except subprocess.CalledProcessError as error:
            message = (error.stdout or b"") + (error.stderr or b"")
            facts["installState"] = "rejected" if b"Failure [INSTALL_" in message else "indeterminate"
            raise
        except subprocess.TimeoutExpired:
            facts["installState"] = "indeterminate"
            raise
        owned = True
        facts["installState"] = "confirmed-owned"
        command = ["am", "instrument", "-w", "-r", "-e", "endpoint", args.endpoint,
                   "-e", "ipEndpoint", args.ip_endpoint, phone.PACKAGE + "/.NymLifecycleProbe"]
        with (args.output / "instrumentation.txt").open("wb") as log:
            subprocess.run(adb + ["shell", shlex.join(command)], stdout=log,
                           stderr=subprocess.STDOUT, check=True, timeout=600)
    except Exception as error:
        facts["runFailure"] = repr(error)
        raise
    finally:
        if owned:
            errors = phone.cleanup_probe(adb, args.output, facts)
        else:
            (args.output / "host.json").write_text(json.dumps(facts, indent=2) + "\n")
            if facts["installState"] in ("unconfirmed", "indeterminate"):
                print("Uncertain installation: explicit disposition required before device access.", file=sys.stderr)
    if errors:
        raise RuntimeError("Diagnostic cleanup reported errors")
    result = classify(json.loads((args.output / "slice1-report.json").read_text()))
    (args.output / "summary.json").write_text(json.dumps({"result": result}, indent=2) + "\n")
    print(result)


if __name__ == "__main__":
    main()
