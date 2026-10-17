#!/usr/bin/env python3
"""Complement exact fresh process-Stop XML with bounded whole-generation log admission.

Epoch and Stop ACK Bundle are not logged; this verifies only recorded PID/UID/start
identity, phase receipts and final parent death claims. It is not graceful Stop,
persistent-state recovery, restart, public networking or production acceptance.
"""
import argparse
from datetime import datetime
import json
from pathlib import Path
import re

MAX_BYTES = 1024 * 1024
INT_MAX = 2147483647
LONG_MAX = 9223372036854775807
NUMBER = r"(?:0|[1-9][0-9]{0,9})"
LONG = r"(?:0|[1-9][0-9]{0,18})"
LINE = re.compile(r"^(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})\s+(" + NUMBER
                  + r")\s+(" + NUMBER + r")\s+([VDIWEFAS])\s+([^:\r\n]{1,128}): (.*)$")
CELL = re.compile(r"process-stop cell sdk=(?P<sdk>" + NUMBER
                  + r") abi=x86_64 parentPid=(?P<parent>" + NUMBER + r") uid=(?P<uid>" + NUMBER
                  + r") generation=(?P<generation>" + NUMBER + r") parentStartTicks=(?P<parent_ticks>"
                  + LONG + r") application=android\.app\.Application$")
IDENTITY = (r"parentPid=(?P<parent>" + NUMBER + r") uid=(?P<uid>" + NUMBER
            + r") generation=(?P<generation>" + NUMBER + r") startTicks=(?P<worker_ticks>" + LONG
            + r") parentStartTicks=(?P<parent_ticks>" + LONG + r")")
TIMED_IDENTITY = IDENTITY + r" monotonicMs=(?P<mono>" + LONG + r")"
PARENT = re.compile(r"process-stop parent stage=admitted workerPid=(?P<worker>" + NUMBER + r") " + TIMED_IDENTITY + r"$")
STAGE = re.compile(r"process-stop stage=(?P<stage>[a-z-]{1,64}) pid=(?P<worker>" + NUMBER + r") " + TIMED_IDENTITY + r"$")
EXCHANGE = re.compile(r"process-stop exchange observation=true phase=process-stop-exchange-complete failure=none elapsedMs=(?P<elapsed>"
                      + LONG + r") pid=(?P<worker>" + NUMBER + r")$")
RETIRE = re.compile(r"forced diagnostic retirement=(?P<reason>[a-z0-9-]{1,128}) pid=(?P<worker>" + NUMBER + r")$")
STOPPED = re.compile(r"process-stop stopped=true workerPid=(?P<worker>" + NUMBER + r") "
                     + IDENTITY
                     + r" binderDead=true pidGone=true cleanupComplete=true monotonicMs=(?P<mono>" + LONG + r")$")
EXCEPTION = re.compile(r"^(?:Caused by: )?([A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*)+)(?::|$)")
STAGES = ("admitted", "admission-closed", "observation-ready", "explicit-stop", "retiring")


def reject(reason, outcome="incomplete", **safe):
    return {"accepted": False, "outcome": outcome, "reason": reason, **safe}


def values(match):
    return {name: int(value) for name, value in match.groupdict().items()
            if name not in ("stage", "reason")}


def bounded_identity(value):
    return (0 < value["parent"] <= INT_MAX and 0 <= value["uid"] <= INT_MAX
            and value["generation"] == 1 and 0 < value["parent_ticks"] <= LONG_MAX
            and ("worker" not in value or 0 < value["worker"] <= INT_MAX)
            and ("worker_ticks" not in value or 0 < value["worker_ticks"] <= LONG_MAX)
            and ("mono" not in value or 0 < value["mono"] <= LONG_MAX))


def verify(data, expected_sdk):
    if type(expected_sdk) is not int or not 26 <= expected_sdk <= INT_MAX:
        return reject("invalid_expected_sdk")
    if not isinstance(data, bytes) or not data or len(data) > MAX_BYTES:
        return reject("missing_or_oversized_log")
    try:
        text = data.decode("utf-8", errors="strict")
    except UnicodeError:
        return reject("invalid_log_encoding")
    if not text.endswith("\n") or any(ord(c) < 32 and c not in "\n\r\t" or ord(c) == 127 for c in text):
        return reject("malformed_log_record")
    records = []
    for raw in text.splitlines():
        if not raw or re.fullmatch(r"--------- beginning of [a-z]{1,64}", raw):
            continue
        match = LINE.fullmatch(raw)
        if match is None:
            return reject("malformed_log_record")
        timestamp, pid, tid, severity, tag, body = match.groups()
        try:
            datetime.strptime("2000-" + timestamp, "%Y-%m-%d %H:%M:%S.%f")
        except ValueError:
            return reject("malformed_log_record")
        if not 0 < int(pid) <= INT_MAX or not 0 < int(tid) <= INT_MAX:
            return reject("malformed_log_record")
        records.append((timestamp, int(pid), severity, tag.strip(), body))

    def candidates(prefix):
        return [(i, r) for i, r in enumerate(records) if r[3] == "PurlI2pProbe" and r[4].startswith(prefix)]

    def one(prefix, pattern):
        selected = candidates(prefix)
        if len(selected) != 1:
            return None
        index, record = selected[0]
        match = pattern.fullmatch(record[4])
        if match is None or record[2] != "I":
            return None
        return index, record, match, values(match)

    cell = one("process-stop cell ", CELL)
    if cell is None:
        return reject("missing_or_invalid_parent_cell")
    cell_i, cell_record, _, cv = cell
    if (not bounded_identity(cv) or cv["sdk"] != expected_sdk or cell_record[1] != cv["parent"]):
        return reject("wrong_parent_cell_identity_or_sdk")
    parent = one("process-stop parent ", PARENT)
    if parent is None:
        return reject("missing_or_invalid_parent_admission")
    parent_i, parent_record, _, identity = parent
    identity_fields = ("parent", "uid", "generation", "parent_ticks")
    if (not bounded_identity(identity) or any(identity[k] != cv[k] for k in identity_fields)
            or parent_record[1] != identity["parent"] or identity["worker"] == identity["parent"]):
        return reject("mismatched_parent_admission")
    worker = identity["worker"]

    # Scan the entire capture, including before the cell and after final Stopped.
    errors = [r for r in records if r[1] == worker and r[3] == "AndroidRuntime" and r[2] in ("E", "F")]
    if errors:
        exception = None
        for error in errors:
            match = EXCEPTION.match(error[4])
            if match and len(match[1]) <= 256 and match[1].endswith(("Exception", "Error")):
                exception = match[1]
                break
        return reject("worker_android_runtime_error", "failed", worker_pid=worker,
                      first_error_time=errors[0][0], exception_class=exception)

    for _, record in candidates("process-stop "):
        if not record[4].startswith(("process-stop cell ", "process-stop parent ", "process-stop stage=",
                                      "process-stop exchange observation=", "process-stop stopped=")):
            return reject("unrecognized_process_stop_receipt")
    for record in records:
        if record[1] == worker and record[3] == "PurlI2pProbe" and record[4].startswith(
                ("local fixture failure ", "local failure checkpoints ", "local first failure ", "local startup result=")):
            return reject("worker_probe_failure_or_wrong_operation", "failed", worker_pid=worker)

    def matches_identity(record, value, parent_actor=False):
        return (bounded_identity(value)
                and all(value[k] == identity[k] for k in ("worker", "parent", "uid", "generation", "worker_ticks", "parent_ticks"))
                and record[1] == (identity["parent"] if parent_actor else worker))

    stages = {}
    all_stages = candidates("process-stop stage=")
    for index, record in all_stages:
        match = STAGE.fullmatch(record[4])
        if match is None or record[2] != "I":
            return reject("malformed_worker_stage")
        value = values(match)
        if not matches_identity(record, value):
            return reject("mismatched_worker_identity")
        stage = match["stage"]
        if stage not in STAGES:
            return reject("worker_abort_or_unrecognized_stage", "failed", worker_pid=worker)
        if stage in stages:
            return reject("duplicate_worker_stage")
        stages[stage] = (index, value["mono"])
    if set(stages) != set(STAGES):
        return reject("missing_worker_stage")

    exchange = one("process-stop exchange observation=", EXCHANGE)
    if exchange is None:
        return reject("missing_or_invalid_exchange_observation")
    exchange_i, exchange_record, _, exchange_value = exchange
    if (exchange_record[1] != worker or exchange_value["worker"] != worker
            or not 0 <= exchange_value["elapsed"] <= 120000):
        return reject("mismatched_exchange_observation")
    retirement = one("forced diagnostic retirement=", RETIRE)
    if retirement is None:
        return reject("missing_or_invalid_worker_retirement")
    retire_i, retire_record, retire_match, retire_value = retirement
    if retire_record[1] != worker or retire_value["worker"] != worker:
        return reject("mismatched_worker_retirement")
    if retire_match["reason"] != "process-stop-self-retire":
        return reject("worker_retirement_not_explicit_process_stop", "failed", worker_pid=worker)
    stopped = one("process-stop stopped=", STOPPED)
    if stopped is None:
        return reject("missing_or_invalid_parent_stopped")
    stopped_i, stopped_record, _, stopped_value = stopped
    if not matches_identity(stopped_record, stopped_value, parent_actor=True):
        return reject("mismatched_parent_stopped")

    # Sending admission precedes worker logging. Parent may log admission first.
    worker_admit_i, worker_admit_mono = stages["admitted"]
    closed_i, closed_mono = stages["admission-closed"]
    ready_i, ready_mono = stages["observation-ready"]
    explicit_i, explicit_mono = stages["explicit-stop"]
    retiring_i, retiring_mono = stages["retiring"]
    if not (cell_i < parent_i < closed_i and cell_i < worker_admit_i < closed_i
            and closed_i < exchange_i < ready_i < explicit_i < retiring_i < retire_i < stopped_i):
        return reject("invalid_causal_receipt_order")
    if not (max(identity["mono"], worker_admit_mono) <= closed_mono <= ready_mono
            <= explicit_mono <= retiring_mono <= stopped_value["mono"]):
        return reject("invalid_monotonic_receipt_order")
    return {"accepted": True, "outcome": "accepted_process_stop_diagnostic_records", "worker_pid": worker}


def verify_file(path, expected_sdk):
    try:
        # One bounded read, including an extra byte to detect oversize despite a changing file.
        with Path(path).open("rb") as stream:
            data = stream.read(MAX_BYTES + 1)
    except (OSError, ValueError, TypeError):
        return reject("unavailable_log")
    return verify(data, expected_sdk)


class SafeArgumentParser(argparse.ArgumentParser):
    def error(self, message):
        # argparse otherwise echoes arbitrary argument values/pathnames.
        raise ValueError("Invalid verifier arguments")


def main(argv=None):
    parser = SafeArgumentParser(description=__doc__)
    parser.add_argument("--log", type=Path, required=True)
    parser.add_argument("--expected-sdk", type=int, required=True)
    try:
        args = parser.parse_args(argv)
        result = verify_file(args.log, args.expected_sdk)
    except ValueError:
        result = reject("invalid_verifier_arguments")
    print(json.dumps(result, sort_keys=True))
    return 0 if result["accepted"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
