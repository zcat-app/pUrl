#!/usr/bin/env python3
"""Synthetic whole-generation admission cases; no Android process is launched."""
import importlib.util
from pathlib import Path
import unittest


spec = importlib.util.spec_from_file_location("i2p_startup_results",
                                            Path(__file__).resolve().parents[1] / "i2p-startup-results.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)


def line(pid, tag, message, severity="I"):
    return f"10-09 00:08:48.154  {pid}  3874 {severity} {tag}: {message}\n"


CELL = line(3515, "PurlI2pProbe", "cell sdk=36 abi=x86_64 parentPid=3515 application=android.app.Application")
RESULT = line(3742, "PurlI2pProbe", "local startup result=true phase=complete-local-startup-cell failure=none cause=none elapsedMs=6718 pid=3742")
RETIRE = line(3742, "PurlI2pProbe", "forced diagnostic retirement=explicit-retire pid=3742")
FATAL = line(3742, "AndroidRuntime", "FATAL EXCEPTION: EDH Precalc", "E")
EXCEPTION = line(3742, "AndroidRuntime", "java.lang.IllegalStateException: PRIVATE-MESSAGE-MUST-NOT-ESCAPE", "E")


class I2pStartupResultsTest(unittest.TestCase):
    def check(self, text, sdk=36):
        return gate.verify(text.encode(), sdk)

    def test_complete_records_complement_xml(self):
        self.assertTrue(self.check("--------- beginning of main\n" + CELL + RESULT + RETIRE)["accepted"])

    def test_real_fatal_shape_before_result_refuses_and_omits_message(self):
        result = self.check(CELL + FATAL + EXCEPTION + RESULT + RETIRE)
        self.assertFalse(result["accepted"])
        self.assertEqual("failed", result["outcome"])
        self.assertEqual("java.lang.IllegalStateException", result["exception_class"])
        self.assertNotIn("PRIVATE-MESSAGE", str(result))

    def test_late_fatal_after_result_or_retirement_still_refuses(self):
        for text in (CELL + RESULT + FATAL + RETIRE, CELL + RESULT + RETIRE + FATAL):
            with self.subTest(text=text):
                self.assertEqual("failed", self.check(text)["outcome"])

    def test_unrelated_process_crash_does_not_become_owned_worker_failure(self):
        unrelated = line(9988, "AndroidRuntime", "FATAL EXCEPTION: unrelated", "E")
        self.assertTrue(self.check(CELL + unrelated + RESULT + RETIRE)["accepted"])

    def test_incomplete_error_block_is_never_clean(self):
        self.assertFalse(self.check(CELL + EXCEPTION + RESULT + RETIRE)["accepted"])

    def test_absent_malformed_oversized_and_invalid_encoding_refuse(self):
        for text in ("", CELL + RESULT, CELL + RETIRE, RESULT + RETIRE,
                     CELL + RESULT + RETIRE + "truncated logcat record",
                     CELL + RESULT + RETIRE + "logcat: Unexpected EOF!\n"):
            with self.subTest(text=text):
                self.assertEqual("incomplete", self.check(text)["outcome"])
        self.assertFalse(gate.verify(b"x" * (gate.MAX_BYTES + 1), 36)["accepted"])
        self.assertFalse(gate.verify(b"\xff", 36)["accepted"])

    def test_duplicate_or_misattributed_pid_receipts_refuse(self):
        for text in (CELL + CELL + RESULT + RETIRE, CELL + RESULT + RESULT + RETIRE,
                     CELL + RESULT + RETIRE + RETIRE,
                     CELL + RESULT.replace("pid=3742", "pid=8888") + RETIRE,
                     CELL.replace("parentPid=3515", "parentPid=3742") + RESULT + RETIRE,
                     CELL + RESULT + RETIRE.replace("pid=3742", "pid=9988"),
                     CELL + RETIRE + RESULT):
            with self.subTest(text=text):
                self.assertFalse(self.check(text)["accepted"])

    def test_expected_sdk_and_failed_result_cannot_pass(self):
        self.assertFalse(self.check(CELL + RESULT + RETIRE, sdk=26)["accepted"])
        self.assertFalse(self.check(CELL + RESULT.replace("result=true", "result=false") + RETIRE)["accepted"])


if __name__ == "__main__":
    unittest.main()
