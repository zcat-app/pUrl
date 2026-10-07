#!/usr/bin/env python3
"""Bounded, read-only admission check for the local runner's owned emulator."""
from pathlib import Path
import re
import subprocess
import sys
import time


def classify(anr, inputs):
    """Return ready, waiting, or failed; unknown dump formats cannot pass."""
    if "ACTIVITY MANAGER LAST ANR" not in anr:
        return "waiting", "ANR state unavailable"
    if "<no ANR has occurred since boot>" not in anr:
        return "failed", "Android recorded an ANR in this boot"
    if not re.search(r"^\s*DispatchEnabled: true$", inputs, re.M) or not re.search(
            r"^\s*DispatchFrozen: false$", inputs, re.M):
        return "waiting", "input dispatch unavailable, disabled or frozen"
    focus = re.search(r"^  FocusedWindows:\n    displayId=0, name='([^']+)'", inputs, re.M)
    if not focus or not re.fullmatch(r"[\da-f]+ [\w.]+/[\w.$]+", focus[1]):
        return "waiting", "no application window focused on display 0"
    channel = re.search(r"channelName='" + re.escape(focus[1]) +
                        r"', status=NORMAL, monitor=false, responsive=true(?:\s|$)", inputs)
    if not channel:
        return "waiting", "focused input channel is not responsive"
    return "ready", focus[1]


def wait_ready(query, record, *, budget=45, clock=time.monotonic, sleep=time.sleep):
    deadline = clock() + budget
    while clock() < deadline:
        anr = query("lastanr", min(3, max(0.01, deadline - clock())))
        inputs = query("input", min(3, max(0.01, deadline - clock()))) if clock() < deadline else ""
        state, reason = classify(anr, inputs)
        record(state, reason)
        if state == "failed":
            return False
        if state == "ready" and clock() <= deadline:
            return True
        remaining = deadline - clock()
        if remaining > 0:
            sleep(min(1, remaining))
    record("failed", "emulator UI readiness deadline expired")
    return False


def main():
    adb, serial, directory = sys.argv[1:]
    output = Path(directory)

    def query(kind, timeout):
        args = ["activity", "lastanr"] if kind == "lastanr" else ["input"]
        try:
            result = subprocess.run([adb, "-s", serial, "shell", "dumpsys", *args],
                                    capture_output=True, text=True, timeout=timeout)
            text = result.stdout if result.returncode == 0 else ""
            evidence = result.stdout + result.stderr
        except subprocess.TimeoutExpired:
            text, evidence = "", "ADB diagnostic timed out\n"
        (output / f"health-{kind}.txt").write_text(evidence)
        return text.replace("\r", "")

    def record(state, reason):
        line = f"{time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())} {state}: {reason}"
        with (output / "health.txt").open("a") as log:
            log.write(line + "\n")
        print(line, flush=True)

    return 0 if wait_ready(query, record) else 1


if __name__ == "__main__":
    sys.exit(main())
