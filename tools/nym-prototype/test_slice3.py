import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("slice3", Path(__file__).with_name("run-slice3.py"))
slice3 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(slice3)


def receipt():
    sessions = []
    for index, scenario in enumerate(["startup-stop", "active-fetch-stop", "controlled-refusal-blocked-stop",
                                      "ready-unexpected-death", "fresh-idle-stop"]):
        sessions.append(dict(generation=index + 1, pid=200 + index, uid=10101,
            process="fixture:nymLifecycle", scenario=scenario, stopAdmissionClosed=True,
            replacementRefusedBeforeRetirement=True, binderDead=True, listenerRefused=True,
            callerJoined=True, sdkDisconnectObserved=index not in (0, 2, 3),
            forcedRetirementAfterDisconnectDeadline=False, native={"sdk": "1.21.6"}))
    sessions[0]["observedStartupStage"] = 3
    sessions[0]["abortAcceptedStage"] = 3
    sessions[1].update(requestHeadersCallbackObserved=True, controlledHeadersBarrier=True,
                       activeCallCancelled=True, activeCallerJoined=True,
                       stopOwnedCancellation=True, barrierExpiredOrInterrupted=False)
    sessions[2].update(controlledRefusalObserved=True, refusedReadyAdmission=True,
                       forcedRetirementAfterDisconnectDeadline=True, sdkDisconnectObserved=False, stopMs=10050)
    sessions[3].update(readyBeforeUnexpectedDeath=True, unexpectedDeathObserved=True, abortAcceptedStage=4,
                       deadLoadRefusedBeforeDispatch=True, deadRegistrationRefusedBeforeDispatch=True)
    requests = []
    for phase in ["direct-before", "active-generation-positive", "controlled-active-fetch",
                  "dead-generation-registration",
                  "explicit-recovery-ip", "explicit-recovery-website", "unavailable", "direct-after"]:
        direct = phase.startswith("direct")
        entry = dict(phase=phase, proxy="DIRECT" if direct else "SOCKS", dnsLookups=[],
                     status=200, body=json.dumps({"ip": "192.0.2.1" if direct else "198.51.100.1"}))
        if phase in ("controlled-active-fetch", "unavailable", "dead-generation-registration"):
            entry.pop("status")
            entry.pop("body")
            entry["failureType"] = "java.net.SocketException"
        if phase == "dead-generation-registration":
            entry.update(connects=[], failureType="java.io.IOException")
        requests.append(entry)
    return dict(result="LIFECYCLE_OBSERVED", slice=3, sdk="1.21.6", uid=10101, mainPid=100,
        staleReadyRejected=True, firstExitDiffersFromDirect=True, freshExitDiffersFromDirect=True,
        postRetirementQuiet=True, stoppedProxyConnectionRefused=True, directIpStable=True,
        recoveryAutomaticLoads=0, refusalAutomaticLoads=0, explicitLoads=4, sessions=sessions, requests=requests,
        idleOwnUid=dict(txBytes=100, rxBytes=50, elapsedMs=3001),
        retiredOwnUid=dict(txBytes=0, rxBytes=0, elapsedMs=3001))


class LifecycleReceiptTest(unittest.TestCase):
    def test_complete_observation(self):
        self.assertEqual(slice3.classify(receipt()), "LIFECYCLE_GATES_PASSED")

    def test_each_missing_original_retirement_witness_refuses_completion(self):
        for witness in ["binderDead", "listenerRefused", "callerJoined"]:
            for index in range(5):
                with self.subTest(witness=witness, index=index):
                    value = receipt()
                    value["sessions"][index][witness] = False
                    with self.assertRaises(RuntimeError):
                        slice3.classify(value)

    def test_java_queued_start_is_not_native_startup(self):
        value = receipt()
        value["sessions"][0]["observedStartupStage"] = 0
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_earlier_startup_sample_does_not_override_ready_or_failure_at_abort(self):
        for stage in [4, -1, None]:
            value = receipt()
            value["sessions"][0]["abortAcceptedStage"] = stage
            with self.assertRaises(RuntimeError):
                slice3.classify(value)

    def test_ready_death_must_reject_both_load_and_registration(self):
        for flag in ["deadLoadRefusedBeforeDispatch", "deadRegistrationRefusedBeforeDispatch"]:
            value = receipt()
            value["sessions"][3][flag] = False
            with self.assertRaises(RuntimeError):
                slice3.classify(value)

    def test_barrier_expiry_or_interruption_is_not_stop_cancellation(self):
        value = receipt()
        value["sessions"][1]["barrierExpiredOrInterrupted"] = True
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_active_direct_route_is_rejected(self):
        value = receipt()
        value["requests"][2].update(proxy="DIRECT", dnsLookups=["example.invalid"])
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_forced_retirement_cannot_certify_either_normal_stop(self):
        for index in (1, 4):
            value = receipt()
            value["sessions"][index]["forcedRetirementAfterDisconnectDeadline"] = True
            with self.assertRaises(RuntimeError):
                slice3.classify(value)

    def test_forced_ready_disconnect_is_recorded_as_missing_normal_stop(self):
        value = receipt()
        value["sessions"][1]["sdkDisconnectObserved"] = False
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_stale_callback_or_replayed_load_refuses_completion(self):
        for key, content in [("staleReadyRejected", False), ("recoveryAutomaticLoads", 1), ("explicitLoads", 5)]:
            value = receipt()
            value[key] = content
            with self.assertRaises(RuntimeError):
                slice3.classify(value)

    def test_deadline_fallback_needs_its_own_evidence(self):
        value = receipt()
        value["sessions"][2]["forcedRetirementAfterDisconnectDeadline"] = False
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_http_503_after_stop_is_not_refusal(self):
        value = receipt()
        value["requests"][-2]["status"] = 503
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_nonzero_or_unsupported_counter_is_not_quiet(self):
        for count in [-1, 1]:
            value = receipt()
            value["retiredOwnUid"]["txBytes"] = count
            with self.assertRaises(RuntimeError):
                slice3.classify(value)

    def test_idle_needs_positive_observation(self):
        value = receipt()
        value["idleOwnUid"].update(txBytes=0, rxBytes=0)
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def test_bool_cannot_override_matching_direct_and_exit_ip(self):
        value = receipt()
        value["requests"][1]["body"] = value["requests"][0]["body"]
        with self.assertRaises(RuntimeError):
            slice3.classify(value)

    def exercise_install_outcome(self, error, state):
        with tempfile.TemporaryDirectory(prefix="p061-lifecycle-install-") as directory:
            root = Path(directory)
            apk = root / "android/build/outputs/apk/debug/nymPrototype-debug.apk"
            apk.parent.mkdir(parents=True)
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("lib/arm64-v8a/libpurl_nym_probe.so", b"fixture")
            argv = ["run-slice3.py", "--adb", "fixture-adb", "--serial", "fixture",
                    "--endpoint", "https://example.invalid", "--ip-endpoint", "https://ip.example.invalid",
                    "--output", str(root / "run")]
            with patch.object(slice3, "ROOT", root), patch.object(sys, "argv", argv), \
                    patch.object(slice3.phone, "probe_installed", return_value=False), \
                    patch.object(slice3.subprocess, "run", side_effect=error) as install, \
                    patch.object(slice3.phone, "cleanup_probe") as cleanup:
                with self.assertRaises(type(error)):
                    slice3.main()
            cleanup.assert_not_called()
            command = install.call_args.args[0]
            self.assertIn("-R", command)
            self.assertNotIn("-r", command)
            self.assertEqual(json.loads((root / "run/host.json").read_text())["installState"], state)

    def test_install_collision_preserves_competing_package(self):
        self.exercise_install_outcome(subprocess.CalledProcessError(
            1, "install", stderr=b"Failure [INSTALL_FAILED_ALREADY_EXISTS]"), "rejected")

    def test_install_timeout_preserves_uncertain_package(self):
        self.exercise_install_outcome(subprocess.TimeoutExpired("install", 90), "indeterminate")

    def test_instrumentation_error_still_cleans_confirmed_owned_package(self):
        with tempfile.TemporaryDirectory(prefix="p061-lifecycle-owned-") as directory:
            root = Path(directory)
            apk = root / "android/build/outputs/apk/debug/nymPrototype-debug.apk"
            apk.parent.mkdir(parents=True)
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("lib/arm64-v8a/libpurl_nym_probe.so", b"fixture")
            argv = ["run-slice3.py", "--adb", "fixture-adb", "--serial", "fixture",
                    "--endpoint", "https://example.invalid", "--ip-endpoint", "https://ip.example.invalid",
                    "--output", str(root / "run")]
            with patch.object(slice3, "ROOT", root), patch.object(sys, "argv", argv), \
                    patch.object(slice3.phone, "probe_installed", return_value=False), \
                    patch.object(slice3.subprocess, "run", side_effect=[
                        subprocess.CompletedProcess([], 0), subprocess.TimeoutExpired("instrument", 600)]), \
                    patch.object(slice3.phone, "cleanup_probe", return_value=[]) as cleanup:
                with self.assertRaises(subprocess.TimeoutExpired):
                    slice3.main()
            cleanup.assert_called_once()


if __name__ == "__main__":
    unittest.main()
