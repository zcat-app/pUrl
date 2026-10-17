#!/usr/bin/env python3
"""Synthetic admission faults only; no Android process or network is launched."""
import contextlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("i2p_process_stop_results",
                                            Path(__file__).resolve().parents[1] / "i2p-process-stop-results.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)

PARENT_PID, WORKER_PID, UID = 3515, 3742, 10123
PARENT_TICKS, WORKER_TICKS = 12345, 12400


def line(pid, body, tag="PurlI2pProbe", severity="I", timestamp="10-09 00:08:48.154"):
    return f"{timestamp}  {pid}  3874 {severity} {tag}: {body}\n"


def identity(mono):
    return (f"parentPid={PARENT_PID} uid={UID} generation=1 startTicks={WORKER_TICKS} "
            f"parentStartTicks={PARENT_TICKS} monotonicMs={mono}")


def worker_stage(stage, mono):
    return line(WORKER_PID, f"process-stop stage={stage} pid={WORKER_PID} " + identity(mono))


CELL = line(PARENT_PID, f"process-stop cell sdk=36 abi=x86_64 parentPid={PARENT_PID} uid={UID} "
            f"generation=1 parentStartTicks={PARENT_TICKS} application=android.app.Application")
WORKER_ADMITTED = worker_stage("admitted", 10001)
PARENT_ADMITTED = line(PARENT_PID, f"process-stop parent stage=admitted workerPid={WORKER_PID} " + identity(10002))
CLOSED = worker_stage("admission-closed", 16600)
EXCHANGE = line(WORKER_PID, f"process-stop exchange observation=true phase=process-stop-exchange-complete "
                f"failure=none elapsedMs=6718 pid={WORKER_PID}")
READY = worker_stage("observation-ready", 16601)
EXPLICIT = worker_stage("explicit-stop", 16602)
RETIRING = worker_stage("retiring", 16603)
FORCED = line(WORKER_PID, f"forced diagnostic retirement=process-stop-self-retire pid={WORKER_PID}")
STOPPED = line(PARENT_PID, f"process-stop stopped=true workerPid={WORKER_PID} parentPid={PARENT_PID} "
               f"uid={UID} generation=1 startTicks={WORKER_TICKS} parentStartTicks={PARENT_TICKS} "
               "binderDead=true pidGone=true cleanupComplete=true monotonicMs=16604")
RECEIPTS = [CELL, WORKER_ADMITTED, PARENT_ADMITTED, CLOSED, EXCHANGE, READY, EXPLICIT, RETIRING, FORCED, STOPPED]
VALID = "".join(RECEIPTS)
FATAL = line(WORKER_PID, "FATAL EXCEPTION: EDH Precalc", "AndroidRuntime", "E")
EXCEPTION = line(WORKER_PID, "java.lang.IllegalStateException: PRIVATE-KEY-URL-PATH-MESSAGE", "AndroidRuntime", "E")


class I2pProcessStopResultsTest(unittest.TestCase):
    def verify(self, text=VALID, sdk=36):
        return gate.verify(text.encode("utf-8"), sdk)

    def assertRejected(self, text, reason=None):
        result = self.verify(text)
        self.assertFalse(result["accepted"])
        if reason is not None:
            self.assertEqual(reason, result["reason"])
        return result

    def test_complete_source_receipts_admit_records_only(self):
        result = self.verify("--------- beginning of main\n" + VALID)
        self.assertTrue(result["accepted"])
        self.assertEqual("accepted_process_stop_diagnostic_records", result["outcome"])
        self.assertEqual(WORKER_PID, result["worker_pid"])

    def test_valid_worker_parent_admission_delivery_interleavings(self):
        reordered = [CELL, PARENT_ADMITTED, WORKER_ADMITTED, *RECEIPTS[3:]]
        self.assertTrue(self.verify("".join(reordered))["accepted"])
        # The parent may compute/log its clock before worker admission logging.
        early_parent = PARENT_ADMITTED.replace("monotonicMs=10002", "monotonicMs=10000")
        self.assertTrue(self.verify(VALID.replace(PARENT_ADMITTED, early_parent))["accepted"])
        self.assertTrue(self.verify("".join([CELL, early_parent, WORKER_ADMITTED, *RECEIPTS[3:]]))["accepted"])

    def test_owned_error_before_cell_before_result_after_result_and_after_stopped_rejects(self):
        for index in (0, 4, 6, 9, 10):
            with self.subTest(index=index):
                parts = RECEIPTS[:index] + [FATAL, EXCEPTION] + RECEIPTS[index:]
                result = self.assertRejected("".join(parts), "worker_android_runtime_error")
                self.assertEqual("failed", result["outcome"])
                self.assertEqual(WORKER_PID, result["worker_pid"])
                self.assertEqual("java.lang.IllegalStateException", result["exception_class"])
                self.assertNotIn("PRIVATE", json.dumps(result))

    def test_owned_f_severity_and_incomplete_error_block_reject(self):
        for error in (FATAL.replace(" E ", " F "), EXCEPTION, FATAL):
            result = self.assertRejected(VALID + error, "worker_android_runtime_error")
            self.assertEqual("10-09 00:08:48.154", result["first_error_time"])
        self.assertIsNone(self.verify(VALID + FATAL)["exception_class"])

    def test_unrelated_runtime_error_does_not_become_worker_failure(self):
        error = line(9988, "FATAL EXCEPTION: unrelated", "AndroidRuntime", "E")
        self.assertTrue(self.verify(CELL + error + "".join(RECEIPTS[1:]))["accepted"])
        self.assertTrue(self.verify(VALID + error)["accepted"])

    def test_worker_android_runtime_non_error_priority_is_not_a_crash(self):
        self.assertTrue(self.verify(VALID + line(WORKER_PID, "benign", "AndroidRuntime", "I"))["accepted"])

    def test_watchdog_owner_loss_abort_unknown_retirement_reject(self):
        for reason in ("watchdog", "local-absolute-deadline", "local-phase-deadline-await-process-stop",
                       "owner-died", "process-stop-stop-owner-dead", "explicit-retire", "unknown"):
            with self.subTest(reason=reason):
                self.assertRejected(VALID.replace("retirement=process-stop-self-retire", "retirement=" + reason),
                                    "worker_retirement_not_explicit_process_stop")
        self.assertRejected(VALID.replace("stage=explicit-stop", "stage=abort-stop"),
                            "worker_abort_or_unrecognized_stage")
        self.assertRejected(VALID.replace("stage=explicit-stop", "stage=unknown"),
                            "worker_abort_or_unrecognized_stage")

    def test_missing_each_required_receipt_rejects(self):
        for receipt in RECEIPTS:
            with self.subTest(receipt=receipt):
                self.assertRejected(VALID.replace(receipt, ""))

    def test_duplicate_each_required_receipt_rejects(self):
        for receipt in RECEIPTS:
            with self.subTest(receipt=receipt):
                self.assertRejected(VALID + receipt)

    def test_generation_uid_start_ticks_and_parent_identity_mismatches_reject(self):
        for receipt in (PARENT_ADMITTED, WORKER_ADMITTED, CLOSED, READY, EXPLICIT, RETIRING, STOPPED):
            mutations = (("generation=1", "generation=2"), (f"uid={UID}", "uid=10124"),
                         (f"startTicks={WORKER_TICKS}", "startTicks=12401"),
                         (f"parentStartTicks={PARENT_TICKS}", "parentStartTicks=12346"),
                         (f"parentPid={PARENT_PID}", "parentPid=3516"))
            for old, new in mutations:
                with self.subTest(receipt=receipt, new=new):
                    self.assertRejected(VALID.replace(receipt, receipt.replace(old, new)))
        self.assertRejected(VALID.replace("generation=1", "generation=2"))
        self.assertRejected(VALID.replace("parentStartTicks=12345", "parentStartTicks=0"))
        self.assertRejected(VALID.replace("startTicks=12400", "startTicks=0"))
        self.assertRejected(VALID.replace("startTicks=12400", "startTicks=9223372036854775808"))

    def test_body_and_threadtime_worker_or_parent_pid_mismatches_reject(self):
        for receipt in RECEIPTS:
            with self.subTest(receipt=receipt):
                actor = PARENT_PID if receipt in (CELL, PARENT_ADMITTED, STOPPED) else WORKER_PID
                self.assertRejected(VALID.replace(receipt, receipt.replace(f"  {actor}  3874 ", "  8888  3874 ")))
        for receipt in (PARENT_ADMITTED, STOPPED):
            self.assertRejected(VALID.replace(receipt, receipt.replace(f"workerPid={WORKER_PID}", "workerPid=8888")))
        for receipt in (WORKER_ADMITTED, EXCHANGE, FORCED):
            self.assertRejected(VALID.replace(receipt, receipt.replace(f"pid={WORKER_PID}", "pid=8888")))
        # A same-PID parent/worker is not a private worker boundary even when all bodies agree.
        self.assertRejected(VALID.replace(str(WORKER_PID), str(PARENT_PID)))

    def test_sdk_abi_application_parent_cell_mismatches_reject(self):
        self.assertFalse(self.verify(sdk=26)["accepted"])
        for old, new in (("sdk=36", "sdk=26"), ("abi=x86_64", "abi=arm64-v8a"),
                         ("application=android.app.Application", "application=crypto.crab.app.purl.App"),
                         (f"parentPid={PARENT_PID}", "parentPid=9988")):
            self.assertRejected(VALID.replace(CELL, CELL.replace(old, new)))
        for sdk in (25, None, "36", True, 2147483648):
            self.assertFalse(gate.verify(VALID.encode(), sdk)["accepted"])

    def test_final_binder_pid_or_cleanup_claims_must_all_exist_and_be_true(self):
        for flag in ("binderDead", "pidGone", "cleanupComplete"):
            self.assertRejected(VALID.replace(f"{flag}=true", f"{flag}=false"))
            self.assertRejected(VALID.replace(f" {flag}=true", ""))
        self.assertRejected(VALID.replace("stopped=true", "stopped=false"))

    def test_causal_order_failures_reject(self):
        for left, right in ((0, 1), (2, 3), (3, 4), (4, 5), (5, 6), (6, 7), (7, 8), (8, 9)):
            parts = RECEIPTS.copy()
            parts[left], parts[right] = parts[right], parts[left]
            with self.subTest(left=left, right=right):
                self.assertRejected("".join(parts), "invalid_causal_receipt_order")

    def test_monotonic_regression_and_clock_bound_reject(self):
        self.assertRejected(VALID.replace("monotonicMs=16602", "monotonicMs=16599"), "invalid_monotonic_receipt_order")
        self.assertRejected(VALID.replace("monotonicMs=16604", "monotonicMs=16602"), "invalid_monotonic_receipt_order")
        self.assertRejected(VALID.replace("monotonicMs=16603", "monotonicMs=0"))
        self.assertRejected(VALID.replace("elapsedMs=6718", "elapsedMs=120001"))

    def test_negative_exchange_or_wrong_operation_cannot_pass(self):
        for old, new in (("observation=true", "observation=false"),
                         ("phase=process-stop-exchange-complete", "phase=complete-local-startup-cell"),
                         ("failure=none", "failure=java.lang.IllegalStateException")):
            self.assertRejected(VALID.replace(EXCHANGE, EXCHANGE.replace(old, new)))
        self.assertRejected(VALID + line(WORKER_PID, "local first failure phase=cleanup failure=java.io.IOException cause=java.io.IOException"))
        self.assertRejected(VALID + line(WORKER_PID, "local startup result=true phase=complete-local-startup-cell"))
        self.assertRejected(VALID + line(WORKER_PID, "process-stop admission failure=PRIVATE-MESSAGE"))

    def test_encoding_oversized_missing_and_truncation_reject(self):
        for data in (b"", None, "not bytes", b"\xff", b"x" * (gate.MAX_BYTES + 1), VALID.encode()[:-1]):
            with self.subTest(kind=type(data)):
                self.assertFalse(gate.verify(data, 36)["accepted"])
        self.assertRejected(VALID + "logcat: Unexpected EOF! PRIVATE-SECRET\n", "malformed_log_record")
        self.assertRejected(VALID + "PRIVATE-TRUNCATED-RECORD\n", "malformed_log_record")
        self.assertRejected(VALID + "\x00\n", "malformed_log_record")

    def test_malformed_threadtime_priority_tag_timestamp_numeric_fields_reject(self):
        for old, new in (("10-09 00:08:48.154", "99-99 00:08:48.154"),
                         ("10-09 00:08:48.154", "10-09 99:08:48.154"),
                         ("  3515  3874 I ", "  0  3874 I "),
                         ("  3515  3874 I ", "  3515  0 I "),
                         ("  3515  3874 I ", "  3515  3874 X "),
                         ("  3515  3874 I ", "  3515  3874 D "),
                         ("PurlI2pProbe:", "PurlI2pProbe-without-colon")):
            self.assertRejected(VALID.replace(CELL, CELL.replace(old, new)))
        self.assertRejected(VALID.replace("generation=1", "generation=PRIVATE"))
        self.assertRejected(VALID.replace("generation=1", "generation=01"))
        self.assertRejected(VALID.replace("startTicks=12400", "startTicks=012400"))

    def test_output_contains_only_safe_metadata(self):
        result = self.verify(VALID + FATAL + EXCEPTION)
        self.assertLessEqual(set(result), {"accepted", "outcome", "reason", "worker_pid", "first_error_time", "exception_class"})
        self.assertNotIn("PRIVATE", json.dumps(result))
        malformed = self.verify(VALID + "PRIVATE-URL-KEY-PATH\n")
        self.assertNotIn("PRIVATE", json.dumps(malformed))

    def test_invalid_cli_arguments_do_not_echo_private_values(self):
        for args in (["--log", "PRIVATE-PATH", "--expected-sdk", "PRIVATE-SECRET"],
                     ["--log", "PRIVATE-PATH"], ["--PRIVATE-SECRET"]):
            output, errors = io.StringIO(), io.StringIO()
            with contextlib.redirect_stdout(output), contextlib.redirect_stderr(errors):
                self.assertEqual(1, gate.main(args))
            self.assertEqual("invalid_verifier_arguments", json.loads(output.getvalue())["reason"])
            self.assertNotIn("PRIVATE", output.getvalue() + errors.getvalue())
        self.assertEqual("unavailable_log", gate.verify_file("PRIVATE\x00PATH", 36)["reason"])

    def test_unavailable_file_and_bounded_file_reader_and_cli_status(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.assertEqual("unavailable_log", gate.verify_file(root / "PRIVATE-MISSING", 36)["reason"])
            path = root / "log.txt"
            path.write_bytes(VALID.encode())
            self.assertTrue(gate.verify_file(path, 36)["accepted"])
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                status = gate.main(["--log", str(path), "--expected-sdk", "36"])
            self.assertEqual(0, status)
            self.assertTrue(json.loads(output.getvalue())["accepted"])
            path.write_bytes(VALID.encode() + FATAL.encode())
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(1, gate.main(["--log", str(path), "--expected-sdk", "36"]))
            path.write_bytes(b"x" * (gate.MAX_BYTES + 1))
            self.assertEqual("missing_or_oversized_log", gate.verify_file(path, 36)["reason"])
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                self.assertEqual(1, gate.main(["--log", str(root / "PRIVATE-MISSING"), "--expected-sdk", "36"]))
            self.assertNotIn("PRIVATE", output.getvalue())


if __name__ == "__main__":
    unittest.main()
