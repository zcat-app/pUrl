#!/usr/bin/env python3
"""Observe a guest userspace page-size interface; never infer native backing or assistance."""
import argparse
import json
from pathlib import Path
import re
import struct
import subprocess
import time

MAX_AUXV_BYTES = 16384
BUDGET_SECONDS = 5


class PageSizeUnavailable(ValueError):
    pass


def valid_page_size(value):
    return 1024 <= value <= 65536 and value & (value - 1) == 0


def decode_auxv(payload):
    """Require one observed little-endian native-word layout, complete pairs and final AT_NULL."""
    if not payload or len(payload) > MAX_AUXV_BYTES:
        raise PageSizeUnavailable("Auxv payload empty or oversized")
    candidates = []
    for word_bytes, code in ((4, "I"), (8, "Q")):
        pair_bytes = word_bytes * 2
        if len(payload) % pair_bytes:
            continue
        pairs = list(struct.iter_unpack("<" + code + code, payload))
        # proc auxv includes its single final terminator; extra bytes/zero pairs are not accepted.
        if pairs[-1] != (0, 0) or any(kind == 0 for kind, value in pairs[:-1]):
            continue
        pages = [value for kind, value in pairs[:-1] if kind == 6]
        if len(pages) != 1 or not valid_page_size(pages[0]):
            continue
        candidates.append((pages[0], word_bytes))
    if len(candidates) != 1:
        raise PageSizeUnavailable("Auxv missing/ambiguous AT_PAGESZ or invalid native-word layout/termination")
    return candidates[0]


def require_expected(observed, expected):
    if observed != expected:
        raise PageSizeUnavailable("Guest page-size interface differs from required compatibility cell")


def observe(adb, serial, *, budget=BUDGET_SECONDS, runner=None, clock=None, record=None):
    runner = runner or subprocess.run
    clock = clock or time.monotonic
    deadline = clock() + budget

    def command(arguments, label, limit):
        remaining = deadline - clock()
        if remaining <= 0:
            raise PageSizeUnavailable("Guest page-size observation deadline expired")
        try:
            result = runner([adb, "-s", serial, *arguments], capture_output=True, timeout=remaining)
        except subprocess.TimeoutExpired as timeout:
            raise PageSizeUnavailable("Guest page-size observation timed out") from timeout
        if record:
            record(label, result.stdout[:limit], result.stderr[:1024], result.returncode)
        if len(result.stdout) > limit:
            raise PageSizeUnavailable("Guest page-size receipt oversized: " + label)
        return result

    result = command(["shell", "getconf", "PAGE_SIZE"], "getconf", 128)
    if result.returncode == 0:
        try:
            value = result.stdout.decode("ascii").strip()
        except UnicodeDecodeError as malformed:
            raise PageSizeUnavailable("Successful getconf receipt is not ASCII") from malformed
        if not re.fullmatch(r"[1-9][0-9]*", value):
            raise PageSizeUnavailable("Successful getconf receipt is not one decimal value")
        page_size = int(value)
        if not valid_page_size(page_size):
            raise PageSizeUnavailable("Successful getconf receipt has an invalid page size")
        return page_size, {"source": "getconf", "pageSize": page_size, "getconfReturnCode": 0}

    auxv = command(["exec-out", "cat", "/proc/self/auxv"], "auxv", MAX_AUXV_BYTES)
    if auxv.returncode != 0:
        raise PageSizeUnavailable("Auxv observation command failed")
    page_size, word_bytes = decode_auxv(auxv.stdout)
    return page_size, {"source": "auxv", "pageSize": page_size,
                       "getconfReturnCode": result.returncode, "auxvNativeWordBytes": word_bytes,
                       "auxvByteCount": len(auxv.stdout)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("adb")
    parser.add_argument("serial")
    parser.add_argument("run_dir", type=Path)
    parser.add_argument("phase", choices=("initial", "pretest", "posttest"))
    parser.add_argument("--expected", type=int, required=True)
    args = parser.parse_args()
    prefix = args.run_dir / ("compatibility-page-interface-" + args.phase)

    def record(label, stdout, stderr, returncode):
        Path(str(prefix) + "-" + label + (".bin" if label == "auxv" else ".txt")).write_bytes(stdout)
        Path(str(prefix) + "-" + label + "-stderr.txt").write_bytes(stderr)
        Path(str(prefix) + "-" + label + "-exit.txt").write_text(str(returncode) + "\n")

    try:
        page_size, evidence = observe(args.adb, args.serial, record=record)
        # Retain the observed fact even when it does not match the requested cell.
        Path(str(prefix) + ".json").write_text(json.dumps(evidence, sort_keys=True) + "\n")
        require_expected(page_size, args.expected)
    except (OSError, PageSizeUnavailable) as error:
        parser.exit(1, "ERROR: Guest page-size interface unavailable: " + str(error) + "\n")
    print(page_size)


if __name__ == "__main__":
    main()
