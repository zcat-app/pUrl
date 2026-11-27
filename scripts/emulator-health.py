#!/usr/bin/env python3
"""Bounded, read-only admission check for the local runner's owned emulator."""
from pathlib import Path
import re
import subprocess
import sys
import time


def _single_field(text, field, expected, indent=2):
    values = re.findall(r"^" + " " * indent + re.escape(field) + r": (.*)$", text, re.M)
    return values == [expected]


def _section(text, label):
    matches = list(re.finditer(r"^  " + re.escape(label) + r":(?:[^\n]*)\n(.*?)(?=^  \S|\Z)",
                               text, re.M | re.S))
    return matches[0][1] if len(matches) == 1 else None


def _attributes_match(text, expected):
    # Match exact individual values, refusing duplicate/contradictory critical fields.
    for key, value in expected.items():
        values = re.findall(r"(?:^|, )" + re.escape(key) + r"=([^, ]+)", text)
        if values != [value]:
            return False
    return True


def _legacy_ready(inputs, max_age_ms):
    headers = list(re.finditer(r"^Input Dispatcher State:\n", inputs, re.M))
    if len(headers) != 1:
        return "waiting", "legacy input dispatcher schema unavailable"
    dispatcher = inputs[headers[0].end():]
    if not _single_field(dispatcher, "DispatchEnabled", "1") or not _single_field(
            dispatcher, "DispatchFrozen", "0"):
        return "waiting", "legacy input dispatch unavailable, disabled or frozen"
    focus_lines = re.findall(r"^  FocusedWindow: (.*)$", dispatcher, re.M)
    if len(focus_lines) != 1:
        return "waiting", "legacy focused application window unavailable or ambiguous"
    focused_name = re.fullmatch(r"name='([^']+)'", focus_lines[0])
    if not focused_name:
        return "waiting", "legacy focused application window schema unknown"
    focus = focused_name[1]
    identity = re.fullmatch(r"Window\{([\da-f]+) u0 ([\w.]+/[\w.$]+)\}", focus)
    if not identity:
        return "waiting", "legacy focus is not a recognized application window"
    windows = _section(dispatcher, "Windows")
    if windows is None:
        return "waiting", "legacy windows unavailable or ambiguous"
    entries = re.findall(r"^    \d+: name='([^']+)', (.*)$", windows, re.M)
    matching = [attributes for name, attributes in entries if name == focus]
    focused_on_display = [name for name, attributes in entries
                          if _attributes_match(attributes, {"displayId": "0", "hasFocus": "true"})]
    if (focused_on_display != [focus] or len(matching) != 1
            or not _attributes_match(matching[0], {
            "displayId": "0", "paused": "false", "hasFocus": "true",
            "visible": "true", "canReceiveKeys": "true"})):
        return "waiting", "legacy focused window is missing, hidden, paused or cannot receive keys"
    if not _single_field(dispatcher, "PendingEvent", "<none>") or not _single_field(
            dispatcher, "InboundQueue", "<empty>"):
        return "waiting", "legacy dispatcher still has pending or inbound input"
    connections = _section(dispatcher, "Connections")
    if connections is None:
        return "waiting", "legacy connections unavailable or ambiguous"
    entries = re.findall(r"^    \d+: channelName='([^']+)', windowName='([^']+)', ([^\n]+)\n"
                         r"((?:^      .*\n?)*)", connections, re.M)
    matching = [(channel, attributes, queues) for channel, window, attributes, queues in entries
                if window == focus]
    expected_channel = identity[1] + " " + identity[2] + " (server)"
    if (len(matching) != 1 or matching[0][0] != expected_channel
            or not _attributes_match(matching[0][1], {
                "status": "NORMAL", "monitor": "false", "inputPublisherBlocked": "false"})):
        return "waiting", "legacy focused input channel is missing, blocked or unhealthy"
    if matching[0][2].splitlines() != ["      OutboundQueue: <empty>", "      WaitQueue: <empty>"]:
        return "waiting", "legacy focused channel has undrained or unknown queues"
    recent = _section(dispatcher, "RecentQueue")
    counts = re.findall(r"^  RecentQueue: length=(\d+)$", dispatcher, re.M)
    if recent is None or len(counts) != 1 or int(counts[0]) != len(recent.splitlines()):
        return "waiting", "legacy recent input evidence unavailable or unknown"
    # The runner injects virtual-device MENU82 before polling. A down/up pair plus
    # drained dispatcher/channel queues supplies positive legacy acknowledgement
    # evidence; it never manufactures the missing modern responsive=true field.
    menu = [line for line in recent.splitlines() if re.search(r"\bkeyCode=82(?:,|\))", line)]
    event_pattern = (r"    KeyEvent\(deviceId=-1, source=0x00000101, action=([01]), "
                     r"flags=0x[\da-f]+, keyCode=82, scanCode=0, metaState=0x00000000, repeatCount=0\), "
                     r"policyFlags=0x[\da-f]+, age=(\d+(?:\.\d+)?)ms")
    pair = [re.fullmatch(event_pattern, line) for line in menu[-2:]]
    if len(pair) != 2 or not all(pair) or [event[1] for event in pair] != ["0", "1"]:
        return "waiting", "legacy injected MENU down/up acknowledgement unavailable"
    down_age, up_age = (float(event[2]) for event in pair)
    if not 0 <= up_age <= down_age <= max_age_ms or down_age - up_age > 1000:
        return "waiting", "legacy injected MENU acknowledgement is stale or mismatched"
    return "ready", identity[2] + " (legacy acknowledged/drained MENU input)"


def _wrapped_modern_ready(inputs, focus):
    """API30's observed window wrapper still requires its native responsive fact."""
    headers = list(re.finditer(r"^Input Dispatcher State:\n", inputs, re.M))
    if len(headers) != 1:
        return "waiting", "wrapped modern dispatcher unavailable or ambiguous"
    dispatcher = inputs[headers[0].end():]
    if not _single_field(dispatcher, "DispatchEnabled", "true") or not _single_field(
            dispatcher, "DispatchFrozen", "false"):
        return "waiting", "wrapped modern dispatch disabled, frozen or ambiguous"
    if (not _single_field(dispatcher, "FocusedDisplayId", "0")
            or not _single_field(dispatcher, "PendingEvent", "<none>")
            or not _single_field(dispatcher, "InboundQueue", "<empty>")):
        return "waiting", "wrapped modern focus or dispatcher queues unavailable or busy"
    identity = re.fullmatch(r"Window\{([\da-f]+) u0 ([\w.]+/[\w.$]+)\}", focus)
    focused = _section(dispatcher, "FocusedWindows")
    if (identity is None or focused is None or re.findall(
            r"^    displayId=0, name='([^']+)'$", focused, re.M) != [focus]):
        return "waiting", "wrapped modern focused application unavailable or ambiguous"
    displays = re.findall(r"^  Display: 0\n(.*?)(?=^  \S|\Z)", dispatcher, re.M | re.S)
    if len(displays) != 1:
        return "waiting", "wrapped modern display unavailable or ambiguous"
    entries = re.findall(r"^      \d+: name='([^']+)', (.*)$", displays[0], re.M)
    matching = [attributes for name, attributes in entries if name == focus]
    focused_on_display = [name for name, attributes in entries
                          if _attributes_match(attributes, {"displayId": "0", "hasFocus": "true"})]
    if (focused_on_display != [focus] or len(matching) != 1
            or not _attributes_match(matching[0], {
                "displayId": "0", "paused": "false", "hasFocus": "true",
                "visible": "true", "canReceiveKeys": "true"})):
        return "waiting", "wrapped modern focused window is hidden, paused or cannot receive keys"
    connections = _section(dispatcher, "Connections")
    if connections is None:
        return "waiting", "wrapped modern connections unavailable or ambiguous"
    expected = identity[1] + " " + identity[2] + " (server)"
    entries = re.findall(r"^    \d+: channelName='([^']+)', windowName='([^']+)', ([^\n]+)\n"
                         r"((?:^      .*\n?)*)", connections, re.M)
    matching = [(channel, window, attributes, queues) for channel, window, attributes, queues in entries
                if channel == expected or window == expected]
    if (len(matching) != 1 or matching[0][0] != expected or matching[0][1] != expected
            or not _attributes_match(matching[0][2], {
                "status": "NORMAL", "monitor": "false", "responsive": "true"})):
        return "waiting", "wrapped modern exact input channel is missing or unresponsive"
    if matching[0][3].splitlines() != ["      OutboundQueue: <empty>", "      WaitQueue: <empty>"]:
        return "waiting", "wrapped modern exact channel has undrained or unknown queues"
    return "ready", identity[2] + " (wrapped modern responsive/drained channel)"


def classify(anr, inputs, *, legacy_max_age_ms=45_000):
    """Return ready, waiting, or failed; unknown dump formats cannot pass."""
    header = anr.splitlines()[0] if anr.splitlines() else ""
    if not (re.fullmatch(r"ACTIVITY MANAGER LAST ANR(?: \(dumpsys activity lastanr\))?", header)
            or header == "ACTIVITY MANAGER ACTIVITIES (dumpsys activity lastanr)"):
        return "waiting", "ANR state unavailable"
    if (not re.search(r"^\s*<no ANR has occurred since boot>$", anr, re.M)
            or re.search(r"^\s*Process:", anr, re.M)):
        return "failed", "Android recorded an ANR in this boot"
    # A declared modern format must satisfy its own responsiveness check. An
    # incomplete/unhealthy modern dump never falls back to the legacy branch.
    if re.search(r"^\s*FocusedWindows:", inputs, re.M):
        if not re.search(r"^\s*DispatchEnabled: true$", inputs, re.M) or not re.search(
                r"^\s*DispatchFrozen: false$", inputs, re.M):
            return "waiting", "input dispatch unavailable, disabled or frozen"
        focus = re.search(r"^  FocusedWindows:\n    displayId=0, name='([^']+)'", inputs, re.M)
        if focus and focus[1].startswith("Window{"):
            return _wrapped_modern_ready(inputs, focus[1])
        if not focus or not re.fullmatch(r"[\da-f]+ [\w.]+/[\w.$]+", focus[1]):
            return "waiting", "no application window focused on display 0"
        channel = re.search(r"channelName='" + re.escape(focus[1]) +
                            r"', status=NORMAL, monitor=false, responsive=true(?:\s|$)", inputs)
        if not channel:
            return "waiting", "focused input channel is not responsive"
        return "ready", focus[1]
    return _legacy_ready(inputs, legacy_max_age_ms)


def _component(text):
    match = re.search(r"\b([\w.]+)/([\w.$]+)(?=\s|$)", text)
    if not match:
        return None
    package, activity = match.groups()
    return package, package + activity if activity.startswith('.') else activity


def wait_ready(query, record, *, require_home=False, budget=45, clock=time.monotonic, sleep=time.sleep):
    deadline = clock() + budget
    while clock() < deadline:
        anr = query("lastanr", min(3, max(0.01, deadline - clock())))
        inputs = query("input", min(3, max(0.01, deadline - clock()))) if clock() < deadline else ""
        state, reason = classify(anr, inputs, legacy_max_age_ms=budget * 1000)
        if state == "ready" and require_home and clock() < deadline:
            home = _component(query("home", min(3, max(0.01, deadline - clock()))))
            focused = _component(reason)
            if not home or home != focused or home == ('com.android.settings', 'com.android.settings.FallbackHome'):
                state, reason = "waiting", "the resolved launcher does not yet own the responsive input channel"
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


def classify_anr_events(text):
    """A second read-only source when lastanr misses an actual current-boot event."""
    lines = [line.strip() for line in text.splitlines() if line.strip()]
    if any(re.match(r"^[VDIWEF]/am_anr\s*\(\s*\d+\):\s*\[", line) for line in lines):
        return "failed", "current-boot am_anr event recorded"
    if any(line != "--------- beginning of events" for line in lines):
        return "waiting", "unknown current-boot ANR event diagnostic"
    return "ready", "no recorded current-boot am_anr event"


def main():
    adb, serial, directory = sys.argv[1:4]
    options = sys.argv[4:]
    if options not in ([], ['--require-home']):
        raise SystemExit('Expected only the optional --require-home flag.')
    output = Path(directory)

    def query(kind, timeout):
        args = {
            'lastanr': ['dumpsys', 'activity', 'lastanr'],
            'input': ['dumpsys', 'input'],
            'home': ['cmd', 'package', 'resolve-activity', '--brief', '--user', '0',
                     '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME'],
        }[kind]
        try:
            result = subprocess.run([adb, "-s", serial, "shell", *args],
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

    return 0 if wait_ready(query, record, require_home=bool(options)) else 1


if __name__ == "__main__":
    sys.exit(main())
