import importlib.util
import json
import subprocess
import sys
import tempfile
from pathlib import Path
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("slice2", Path(__file__).with_name("run-slice2.py"))
slice2 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(slice2)


def reports():
    owner = {
        "result": "REQUESTS_COMPLETED_REQUIRES_ATTRIBUTION", "runId": "fixture",
        "uid": 10101, "windowStartedMs": 1000, "directBefore": "192.0.2.1",
        "directAfter": "192.0.2.1", "nymObservedIp": "198.51.100.1",
        "ownerAfterWindowIp": "198.51.100.1", "listenerRefusedAfterStop": True,
        "requests": [{"phase": "unavailable", "proxy": "SOCKS",
                      "failureType": "java.net.SocketException"}],
    }
    peer = {
        "result": "PEER_SEQUENCE_COMPLETED", "runId": "fixture", "uid": 10102,
        "startedMs": 2000, "completedMs": 3000, "directBefore": "192.0.2.1",
        "directAfter": "192.0.2.1", "proxiedIp": "198.51.100.1",
        "requests": [{"phase": "peer-proxied", "proxy": "SOCKS", "status": 200}],
    }
    return owner, peer


class CrossAppClassificationTest(unittest.TestCase):
    def test_different_uid_matching_exit_is_borrowed(self):
        owner, peer = reports()
        self.assertEqual(slice2.classify(owner, peer, "fixture"), "BORROWED_NYM_ROUTE")

    def test_same_uid_is_not_a_cross_app_test(self):
        owner, peer = reports()
        peer["uid"] = owner["uid"]
        with self.assertRaises(RuntimeError):
            slice2.classify(owner, peer, "fixture")

    def test_attempt_after_owner_window_is_rejected(self):
        owner, peer = reports()
        peer["completedMs"] = owner["windowStartedMs"] + 120000
        with self.assertRaises(RuntimeError):
            slice2.classify(owner, peer, "fixture")

    def test_changed_direct_route_is_inconclusive(self):
        owner, peer = reports()
        peer["directAfter"] = "203.0.113.1"
        with self.assertRaises(RuntimeError):
            slice2.classify(owner, peer, "fixture")

    def test_missing_positive_after_control_is_inconclusive(self):
        owner, peer = reports()
        owner.pop("ownerAfterWindowIp")
        with self.assertRaises(RuntimeError):
            slice2.classify(owner, peer, "fixture")

    def test_http_error_does_not_prove_confinement(self):
        owner, peer = reports()
        peer.pop("proxiedIp")
        peer["requests"][0].update(status=503, failureType="java.io.IOException")
        self.assertEqual(slice2.classify(owner, peer, "fixture"),
                         "CROSS_APP_HTTP_RESPONSE_WITHOUT_IP_ATTRIBUTION")

    def test_timeout_does_not_prove_confinement(self):
        owner, peer = reports()
        peer.pop("proxiedIp")
        peer["requests"][0].pop("status")
        peer["requests"][0]["failureType"] = "java.net.SocketTimeoutException"
        with self.assertRaises(RuntimeError):
            slice2.classify(owner, peer, "fixture")

    def test_connection_failure_records_only_connection_failure(self):
        owner, peer = reports()
        peer.pop("proxiedIp")
        peer["requests"][0] = {
            "phase": "peer-proxied", "proxy": "SOCKS",
            "failureType": "java.net.ConnectException",
        }
        self.assertEqual(slice2.classify(owner, peer, "fixture"), "CROSS_APP_CONNECTION_FAILED")

    def test_mismatched_session_is_rejected(self):
        owner, peer = reports()
        peer["runId"] = "different"
        with self.assertRaises(RuntimeError):
            slice2.classify(owner, peer, "fixture")

    def test_second_cleanup_runs_when_first_cleanup_raises(self):
        facts = {slice2.OWNER: {}, slice2.PEER: {}}
        with patch.object(slice2.phone, "cleanup_probe",
                          side_effect=[RuntimeError("owner cleanup failed"), []]) as cleanup:
            errors = slice2.cleanup_both(["adb"], Path("fixture"),
                                        [slice2.OWNER, slice2.PEER], facts)
        self.assertEqual(cleanup.call_count, 2)
        self.assertEqual(cleanup.call_args.args[-1], slice2.PEER)
        self.assertTrue(errors)

    def test_not_yet_created_checkpoint_with_zero_adb_exit_is_pending(self):
        result = subprocess.CompletedProcess([], 0,
            b"cat: no_backup/slice1-report.json: No such file or directory\n", b"")
        with patch.object(slice2.subprocess, "run", return_value=result):
            self.assertIsNone(slice2.read_report(["adb"], slice2.OWNER))

    def test_malformed_existing_checkpoint_is_an_error(self):
        result = subprocess.CompletedProcess([], 0, b"{malformed", b"")
        with patch.object(slice2.subprocess, "run", return_value=result):
            with self.assertRaises(json.JSONDecodeError):
                slice2.read_report(["adb"], slice2.OWNER)

    def exercise_second_install_failure(self, error, expected_state):
        with tempfile.TemporaryDirectory(prefix="p061-dual-install-") as directory:
            root = Path(directory)
            for module, apk_name in [("android", "nymPrototype"), ("peer", "nymPeer")]:
                apk = root / module / f"build/outputs/apk/debug/{apk_name}-debug.apk"
                apk.parent.mkdir(parents=True)
                with zipfile.ZipFile(apk, "w") as archive:
                    if module == "android":
                        archive.writestr("lib/arm64-v8a/libpurl_nym_probe.so", b"fixture")
            sources = [
                "common/java/crypto/crab/app/purl/nymprobe/ProbeRequests.java",
                "android/src/main/java/crypto/crab/app/purl/nymprobe/NymProbe.java",
                "peer/src/main/java/crypto/crab/app/purl/nymprobe/NymPeerProbe.java",
                "run-slice2.py", "run-phone.py",
            ]
            for name in sources:
                source = root / name
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text("fixture")
            argv = ["run-slice2.py", "--adb", "fixture-adb", "--serial", "fixture",
                    "--endpoint", "https://example.invalid",
                    "--ip-endpoint", "https://ip.example.invalid",
                    "--output", str(root / "run")]
            with patch.object(slice2, "ROOT", root), patch.object(sys, "argv", argv), \
                    patch.object(slice2.phone, "probe_installed", return_value=False), \
                    patch.object(slice2.subprocess, "run", side_effect=[
                        subprocess.CompletedProcess([], 0), error
                    ]) as installs, patch.object(slice2, "cleanup_both", return_value=[]) as cleanup:
                with self.assertRaises(type(error)):
                    slice2.main()
            self.assertEqual(cleanup.call_args.args[2], [slice2.OWNER])
            self.assertEqual(len(installs.call_args_list), 2)
            for invocation in installs.call_args_list:
                command = invocation.args[0]
                self.assertIn("install", command)
                self.assertIn("-R", command)
                self.assertNotIn("-r", command)
            facts = json.loads((root / "run" / slice2.PEER / "host.json").read_text())
            self.assertEqual(facts["installState"], expected_state)

    def test_uncertain_second_install_is_preserved_and_reported(self):
        self.exercise_second_install_failure(
            subprocess.TimeoutExpired("install", 90), "indeterminate")

    def test_definitive_collision_preserves_competing_peer(self):
        self.exercise_second_install_failure(
            subprocess.CalledProcessError(
                1, "install", stderr=b"Failure [INSTALL_FAILED_ALREADY_EXISTS]"),
            "rejected")


if __name__ == "__main__":
    unittest.main()
