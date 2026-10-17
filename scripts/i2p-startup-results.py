#!/usr/bin/env python3
"""Complement exact device XML with whole-generation diagnostic crash admission.

The runner captures this current-boot log after instrumentation proves worker
retirement. This does not establish graceful Stop, peer readiness or anonymity.
"""
import argparse
import json
from pathlib import Path
import re


MAX_BYTES = 1024 * 1024
LINE = re.compile(r"^(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})\s+(\d+)\s+\d+\s+([A-Z])\s+([^:]+): (.*)$")
CELL = re.compile(r"cell sdk=(\d+) abi=x86_64 parentPid=(\d+) application=android\.app\.Application$")
RESULT = re.compile(r"local startup result=true phase=complete-local-startup-cell failure=none cause=none elapsedMs=\d+ pid=(\d+)$")
RETIRE = re.compile(r"forced diagnostic retirement=explicit-retire pid=(\d+)$")


def verify(data, expected_sdk):
    def incomplete(reason):
        return {"accepted": False, "outcome": "incomplete", "reason": reason}

    if not data or len(data) > MAX_BYTES:
        return incomplete("missing_or_oversized_log")
    try:
        lines = data.decode("utf-8").splitlines()
    except UnicodeError:
        return incomplete("invalid_log_encoding")
    records = []
    for line in lines:
        match = LINE.fullmatch(line)
        if match:
            timestamp, pid, severity, tag, body = match.groups()
            records.append((timestamp, int(pid), severity, tag.strip(), body))
        elif line and not re.fullmatch(r"--------- beginning of [a-z]+", line):
            return incomplete("malformed_log_record")
    cells = [(i, r, CELL.fullmatch(r[4])) for i, r in enumerate(records)
             if r[3] == "PurlI2pProbe" and r[4].startswith("cell ")]
    results = [(i, r, RESULT.fullmatch(r[4])) for i, r in enumerate(records)
               if r[3] == "PurlI2pProbe" and r[4].startswith("local startup result=")]
    if len(cells) != 1 or cells[0][2] is None:
        return incomplete("missing_or_ambiguous_parent_receipt")
    cell_i, cell, parsed_cell = cells[0]
    if int(parsed_cell[1]) != expected_sdk or cell[1] != int(parsed_cell[2]):
        return incomplete("wrong_parent_or_sdk")
    if len(results) != 1 or results[0][2] is None:
        return incomplete("missing_or_ambiguous_worker_result")
    result_i, result, parsed_result = results[0]
    worker = int(parsed_result[1])
    if worker <= 0 or result[1] != worker or worker == cell[1] or result_i <= cell_i:
        return incomplete("wrong_worker_receipt")
    retirements = [(i, r, RETIRE.fullmatch(r[4])) for i, r in enumerate(records)
                   if r[3] == "PurlI2pProbe" and r[4].startswith("forced diagnostic retirement=")]
    if (len(retirements) != 1 or retirements[0][2] is None
            or int(retirements[0][2][1]) != worker or retirements[0][1][1] != worker
            or retirements[0][0] <= result_i):
        return incomplete("missing_or_ambiguous_worker_retirement")
    errors = [r for r in records if r[1] == worker and r[3] == "AndroidRuntime"
              and r[2] in ("E", "F")]
    if errors:
        # An incomplete fatal block still cannot be admitted as a clean outcome.
        exception = None
        for error in errors:
            match = re.match(r"([A-Za-z_$][\w.$]*)(?::|$)", error[4])
            if match and (match[1].endswith("Exception") or match[1].endswith("Error")):
                exception = match[1]
                break
        return {"accepted": False, "outcome": "failed", "reason": "worker_android_runtime_error",
                "worker_pid": worker, "first_error_time": errors[0][0], "exception_class": exception}
    return {"accepted": True, "outcome": "accepted_diagnostic_records", "worker_pid": worker}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--log", type=Path, required=True)
    parser.add_argument("--expected-sdk", type=int, required=True)
    args = parser.parse_args()
    if args.expected_sdk < 26:
        parser.error("expected SDK must be at least26")
    try:
        if args.log.stat().st_size > MAX_BYTES:
            data = b""
        else:
            # Bound the read even if a caller changes the file after stat.
            with args.log.open("rb") as stream:
                data = stream.read(MAX_BYTES + 1)
        result = verify(data, args.expected_sdk)
    except OSError:
        result = {"accepted": False, "outcome": "incomplete", "reason": "unavailable_log"}
    print(json.dumps(result, sort_keys=True))
    return 0 if result["accepted"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
