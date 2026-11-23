"""Regressions for exact-package admission after the first host launch failure."""
import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("run_phone", Path(__file__).with_name("run-phone.py"))
runner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)


class PackageAdmissionTest(unittest.TestCase):
    def result(self, code, stdout=b"", stderr=b""):
        return subprocess.CompletedProcess([], code, stdout, stderr)

    def test_absent_package_nonzero_is_admitted(self):
        with patch.object(runner.subprocess, "run", return_value=self.result(1)) as run:
            self.assertFalse(runner.probe_installed(["adb", "-s", "fixture-phone"]))
            self.assertEqual(run.call_args.args[0][-1], "pm path " + runner.PACKAGE)

    def test_present_package_is_preserved(self):
        with patch.object(runner.subprocess, "run", return_value=self.result(0, b"package:/fixture/base.apk\n")):
            self.assertTrue(runner.probe_installed(["adb"]))

    def test_device_failure_is_not_absence(self):
        with patch.object(runner.subprocess, "run", return_value=self.result(1, stderr=b"device offline")):
            with self.assertRaises(RuntimeError):
                runner.probe_installed(["adb"])

    def test_unexpected_success_output_is_refused(self):
        with patch.object(runner.subprocess, "run", return_value=self.result(0)):
            with self.assertRaises(RuntimeError):
                runner.probe_installed(["adb"])


def successful_receipt():
    return {
        "result": "REQUESTS_COMPLETED_REQUIRES_ATTRIBUTION",
        "listenerRefusedAfterStop": True,
        "requests": [{
            "phase": "unavailable", "proxy": "SOCKS",
            "failureType": "java.net.SocketException",
        }],
    }


class StoppedProxyClassificationTest(unittest.TestCase):
    def test_connection_failure_without_response_is_accepted(self):
        runner.validate_receipt(successful_receipt())

    def test_http_503_is_not_refusal(self):
        receipt = successful_receipt()
        receipt["requests"][0].update(status=503, failureType="java.io.IOException")
        with self.assertRaises(RuntimeError):
            runner.validate_receipt(receipt)

    def test_body_failure_after_headers_is_not_refusal(self):
        receipt = successful_receipt()
        receipt["requests"][0].update(status=200)
        with self.assertRaises(RuntimeError):
            runner.validate_receipt(receipt)

    def test_plain_io_error_without_connection_evidence_is_refused(self):
        receipt = successful_receipt()
        receipt["requests"][0]["failureType"] = "java.io.IOException"
        with self.assertRaises(RuntimeError):
            runner.validate_receipt(receipt)

    def test_duplicate_control_is_refused(self):
        receipt = successful_receipt()
        receipt["requests"].append(dict(receipt["requests"][0]))
        with self.assertRaises(RuntimeError):
            runner.validate_receipt(receipt)


class MainCleanupTest(unittest.TestCase):
    def exercise_failure(self, stage):
        with tempfile.TemporaryDirectory(prefix="p061-host-test-") as directory:
            root = Path(directory)
            apk = root / "android/build/outputs/apk/debug/nymPrototype-debug.apk"
            apk.parent.mkdir(parents=True)
            library = bytearray(64)
            library[:4] = b"\x7fELF"
            library[4] = 2
            library[18:20] = (183).to_bytes(2, "little")
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("lib/arm64-v8a/libpurl_nym_probe.so", library)
            for name in ["native/Cargo.toml", "native/Cargo.lock", "native/src/lib.rs",
                         "android/src/main/java/crypto/crab/app/purl/nymprobe/NymProbe.java",
                         "android/src/main/java/crypto/crab/app/purl/nymprobe/NymNative.java"]:
                source = root / name
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text("fixture")
            calls = []

            def execute(command, **kwargs):
                calls.append(command)
                if "pm path " + runner.PACKAGE in command:
                    return subprocess.CompletedProcess(command, 1, b"", b"")
                if stage == "force-stop" and "am force-stop " + runner.PACKAGE in command:
                    raise subprocess.CalledProcessError(1, command)
                if "exec-out" in command:
                    if stage == "receipt-timeout":
                        raise subprocess.TimeoutExpired(command, 30)
                    return subprocess.CompletedProcess(command, 0, json.dumps(successful_receipt()).encode(), b"")
                if stage == "instrumentation" and command[-1].startswith("am instrument"):
                    raise RuntimeError("instrumentation lost")
                return subprocess.CompletedProcess(command, 0, b"fixture\n", b"")

            original_write = Path.write_bytes

            def write_bytes(path, data):
                if stage == "disk-write" and path.name == "slice1-report.json":
                    raise OSError("fixture disk full")
                return original_write(path, data)

            argv = ["run-phone.py", "--adb", "fixture-adb", "--serial", "fixture",
                    "--endpoint", "https://example.invalid",
                    "--ip-endpoint", "https://ip.example.invalid",
                    "--output", str(root / "run")]
            with patch.object(runner, "__file__", str(root / "run-phone.py")), \
                    patch.object(sys, "argv", argv), \
                    patch.object(runner.subprocess, "run", side_effect=execute), \
                    patch.object(Path, "write_bytes", write_bytes):
                with self.assertRaises(RuntimeError) as failure:
                    runner.main()
            self.assertTrue(any("uninstall" in command for command in calls))
            for command in calls:
                if "install" in command:
                    self.assertIn("-R", command)
                    self.assertNotIn("-r", command)
            facts = json.loads((root / "run/host.json").read_text())
            if stage == "instrumentation":
                self.assertEqual(str(failure.exception), "instrumentation lost")
                self.assertIn("instrumentation lost", facts["runFailure"])
            else:
                self.assertTrue(facts["cleanupErrors"])
            self.assertTrue(facts["uninstalled"])

    def test_uninstall_after_force_stop_failure(self):
        self.exercise_failure("force-stop")

    def test_uninstall_after_receipt_timeout(self):
        self.exercise_failure("receipt-timeout")

    def test_uninstall_after_local_write_failure(self):
        self.exercise_failure("disk-write")

    def test_original_instrumentation_failure_survives_cleanup(self):
        self.exercise_failure("instrumentation")


if __name__ == "__main__":
    unittest.main()
