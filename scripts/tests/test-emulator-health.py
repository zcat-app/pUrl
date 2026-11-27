#!/usr/bin/env python3
"""Health gate regressions without a device, Gradle, or elapsed timeout waits."""
import importlib.util
from pathlib import Path
import sys
import unittest

sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("health", Path(__file__).resolve().parents[1] / "emulator-health.py")
health = importlib.util.module_from_spec(spec)
spec.loader.exec_module(health)
NO_ANR = "ACTIVITY MANAGER LAST ANR (dumpsys activity lastanr)\n  <no ANR has occurred since boot>\n"
INPUT = """Input Dispatcher State:
  DispatchEnabled: true
  DispatchFrozen: false
  FocusedWindows:
    displayId=0, name='abc com.example.home/.Home'
  Connections:
    123: channelName='abc com.example.home/.Home', status=NORMAL, monitor=false, responsive=true
"""


# Sanitized structural excerpt of the API26 smoke's actual dump: field names,
# indentation, duplicated app window titles, queue layout and retained key ages
# are preserved. No fabricated responsive flag is inserted into this schema.
LEGACY_NO_ANR = "ACTIVITY MANAGER ACTIVITIES (dumpsys activity lastanr)\n  <no ANR has occurred since boot>\n"
LEGACY_WINDOW = "    1: name='Window{15673c u0 com.example.home/com.example.home.Home}', displayId=0, paused=false, hasFocus=true, hasWallpaper=true, visible=true, canReceiveKeys=true, flags=0x81910120, type=0x00000001, layer=21000, frame=[0,0][720,1600], scale=1.000000, touchableRegion=[0,0][720,1600], inputFeatures=0x00000000, ownerPid=2412, ownerUid=10023, dispatchingTimeout=5000.000ms\n"
LEGACY_CONNECTION = """    1: channelName='15673c com.example.home/com.example.home.Home (server)', windowName='Window{15673c u0 com.example.home/com.example.home.Home}', status=NORMAL, monitor=false, inputPublisherBlocked=false
      OutboundQueue: <empty>
      WaitQueue: <empty>
"""
LEGACY_INPUT = """Input Dispatcher State:
  DispatchEnabled: 1
  DispatchFrozen: 0
  FocusedApplication: name='AppWindowToken{e872dc0 token=Token{e8bf343 ActivityRecord{76820f2 u0 com.example.home/.Home t5}}}', dispatchingTimeout=5000.000ms
  FocusedWindow: name='Window{15673c u0 com.example.home/com.example.home.Home}'
  TouchStates: <no displays touched>
  Windows:
    0: name='Window{86d5181 u0 com.example.home/com.example.home.Home}', displayId=0, paused=false, hasFocus=false, hasWallpaper=false, visible=true, canReceiveKeys=false, flags=0x81850118, type=0x00000004, layer=21005, frame=[0,0][720,1600], scale=1.000000, touchableRegion=[0,0][720,1600], inputFeatures=0x00000000, ownerPid=2591, ownerUid=10030, dispatchingTimeout=5000.000ms
""" + LEGACY_WINDOW + """  MonitoringChannels:
    0: 'WindowManager (server)'
  RecentQueue: length=4
    DeviceResetEvent(deviceId=-1), policyFlags=0x00000000, age=47902.4ms
    , age=47902.4ms
    KeyEvent(deviceId=-1, source=0x00000101, action=0, flags=0x00000000, keyCode=82, scanCode=0, metaState=0x00000000, repeatCount=0), policyFlags=0x6b000000, age=44183.2ms
    KeyEvent(deviceId=-1, source=0x00000101, action=1, flags=0x00000000, keyCode=82, scanCode=0, metaState=0x00000000, repeatCount=0), policyFlags=0x6b000000, age=44183.2ms
  PendingEvent: <none>
  InboundQueue: <empty>
  ReplacedKeys: <empty>
  Connections:
    0: channelName='86d5181 com.example.home/com.example.home.Home (server)', windowName='Window{86d5181 u0 com.example.home/com.example.home.Home}', status=NORMAL, monitor=false, inputPublisherBlocked=false
      OutboundQueue: <empty>
      WaitQueue: <empty>
""" + LEGACY_CONNECTION + """  AppSwitch: not pending
  Configuration:
    KeyRepeatDelay: 50.0ms
    KeyRepeatTimeout: 500.0ms
"""


# Exact owned API30 dispatcher excerpt; no responsiveness field is fabricated.
WRAPPED_MODERN_INPUT = (Path(__file__).with_name("fixtures") / "input-api30-wrapped-modern.txt").read_text()


class HealthTest(unittest.TestCase):
    def test_event_log_detects_anr_even_when_lastanr_reports_none(self):
        event = '--------- beginning of events\nI/am_anr  (  631): [0,898,com.android.systemui,550026765,executing service]\n'
        self.assertEqual('ready', health.classify(NO_ANR, INPUT)[0])
        self.assertEqual('failed', health.classify_anr_events(event)[0])

    def test_empty_or_header_only_successful_event_snapshot_is_clear(self):
        for text in ('', '\n', '--------- beginning of events\n'):
            self.assertEqual('ready', health.classify_anr_events(text)[0])

    def test_event_log_unavailable_or_unknown_output_cannot_pass(self):
        for text in ('Permission denied', 'logcat: am_anr unavailable', '--------- beginning of unknown',
                     'I/am_anr: missing original event structure', 'I/Other(631): [0,898]'):
            self.assertEqual('waiting', health.classify_anr_events(text)[0])

    def test_healthy_application_window(self):
        self.assertEqual("ready", health.classify(NO_ANR, INPUT)[0])

    def test_anr_rejected_even_with_responsive_channel(self):
        self.assertEqual("failed", health.classify("ACTIVITY MANAGER LAST ANR\nProcess: com.android.systemui", INPUT)[0])

    def test_unavailable_and_unhealthy_states_cannot_pass(self):
        for anr, inputs in [("", INPUT), ("permission denied", INPUT), (NO_ANR, ""),
                            (NO_ANR, INPUT.replace("DispatchEnabled: true", "DispatchEnabled: false")),
                            (NO_ANR, INPUT.replace("DispatchFrozen: false", "DispatchFrozen: true")),
                            (NO_ANR, INPUT.replace("responsive=true", "responsive=false")),
                            (NO_ANR, INPUT.replace("displayId=0", "displayId=1")),
                            (NO_ANR, INPUT.replace("abc com.example.home/.Home", "NotificationShade")),
                            (NO_ANR, INPUT.replace("abc com.example.home/.Home", "Application Not Responding: com.android.systemui"))]:
            with self.subTest(anr=anr, inputs=inputs):
                self.assertEqual("waiting", health.classify(anr, inputs)[0])

    def test_actual_api30_wrapped_modern_requires_original_responsive_channel(self):
        state, reason = health.classify(NO_ANR, WRAPPED_MODERN_INPUT)
        self.assertEqual('ready', state)
        self.assertIn('wrapped modern responsive/drained channel', reason)
        self.assertEqual('failed', health.classify('ACTIVITY MANAGER LAST ANR\nProcess: systemui', WRAPPED_MODERN_INPUT)[0])

    def test_api30_wrapped_modern_identity_flags_channel_and_queues_cannot_be_borrowed(self):
        import re
        raw = WRAPPED_MODERN_INPUT
        focus = re.search(r"^    displayId=0, name='(Window\{[^']+\})'$", raw, re.M)[1]
        window = next(line for line in raw.splitlines(True) if "name='" + focus + "', displayId=0" in line)
        identity = re.fullmatch(r"Window\{([\da-f]+) u0 ([\w.]+/[\w.$]+)\}", focus)
        name = identity[1] + ' ' + identity[2] + ' (server)'
        channel = next(line for line in raw.splitlines(True) if "channelName='" + name + "'" in line)
        mutations = [raw.replace('FocusedDisplayId: 0', 'FocusedDisplayId: 1'),
                     raw.replace('PendingEvent: <none>', 'PendingEvent: key'),
                     raw.replace('InboundQueue: <empty>', 'InboundQueue: key'),
                     raw.replace('DispatchEnabled: true', 'DispatchEnabled: false'),
                     raw.replace('DispatchFrozen: false', 'DispatchFrozen: true'),
                     raw.replace('DispatchEnabled: true', 'DispatchEnabled: true\n  DispatchEnabled: false'),
                     raw.replace("    displayId=0, name='" + focus + "'", "    displayId=1, name='" + focus + "'", 1),
                     raw.replace("    displayId=0, name='" + focus + "'", ("    displayId=0, name='" + focus + "'\n") * 2, 1),
                     raw.replace(window, window + window), raw.replace('  Display: 0\n', '  Display: 1\n', 1),
                     raw.replace(channel, ''), raw.replace(channel, channel + channel),
                     raw.replace(channel, channel.replace('responsive=true', 'responsive=false')),
                     raw.replace(channel, channel.replace('responsive=true', 'responsive=true, responsive=false')),
                     raw.replace(channel, channel.replace('status=NORMAL', 'status=BROKEN')),
                     raw.replace(channel, channel.replace('monitor=false', 'monitor=true')),
                     raw.replace(channel, channel.replace("windowName='" + name, "windowName='wrong "+name)),
                     raw.replace(channel, channel.replace("channelName='" + name, "channelName='wrong "+name)),
                     raw.replace(channel + '      OutboundQueue: <empty>', channel + '      OutboundQueue: pending'),
                     raw.replace(channel + '      OutboundQueue: <empty>\n      WaitQueue: <empty>',
                                 channel + '      OutboundQueue: <empty>\n      WaitQueue: pending')]
        for before, after in [('paused=false','paused=true'), ('hasFocus=true','hasFocus=false'),
                              ('visible=true','visible=false'), ('canReceiveKeys=true','canReceiveKeys=false'),
                              ('displayId=0','displayId=1'), ('visible=true','visible=true, visible=false')]:
            mutations.append(raw.replace(window, window.replace(before, after)))
        for mutated in mutations:
            with self.subTest(mutated=mutated):
                self.assertNotEqual(raw, mutated)
                self.assertEqual('waiting', health.classify(NO_ANR, mutated)[0])

    def test_actual_legacy_schema_has_positive_drained_acknowledgement(self):
        self.assertNotIn('responsive=', LEGACY_INPUT)
        state, reason = health.classify(LEGACY_NO_ANR, LEGACY_INPUT)
        self.assertEqual('ready', state)
        self.assertIn('acknowledged/drained MENU', reason)
        # Both recognized lastanr wrappers retain terminal ANR semantics.
        self.assertEqual('ready', health.classify(NO_ANR, LEGACY_INPUT)[0])
        self.assertEqual('ready', health.classify(LEGACY_NO_ANR, INPUT)[0])

    def test_legacy_recorded_anr_is_terminal(self):
        for anr in (LEGACY_NO_ANR.replace('  <no ANR has occurred since boot>', 'Process: com.android.systemui'),
                    LEGACY_NO_ANR + 'Process: com.android.systemui\n'):
            with self.subTest(anr=anr):
                self.assertEqual('failed', health.classify(anr, LEGACY_INPUT)[0])

    def test_legacy_unknown_anr_wrapper_cannot_pass(self):
        for anr in ('permission denied', LEGACY_NO_ANR.replace(' (dumpsys activity lastanr)', ''),
                    'UNKNOWN LAST ANR\n  <no ANR has occurred since boot>\n'):
            with self.subTest(anr=anr):
                self.assertEqual('waiting', health.classify(anr, LEGACY_INPUT)[0])

    def test_legacy_disabled_frozen_missing_or_ambiguous_flags_refuse(self):
        for old, new in (('DispatchEnabled: 1', 'DispatchEnabled: 0'),
                         ('DispatchFrozen: 0', 'DispatchFrozen: 1'),
                         ('DispatchEnabled: 1', 'DispatchEnabled: true'),
                         ('DispatchFrozen: 0', 'DispatchFrozen: false'),
                         ('  DispatchFrozen: 0\n', ''),
                         ('DispatchEnabled: 1', 'DispatchEnabled: 1\n  DispatchEnabled: 0')):
            with self.subTest(new=new):
                self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, LEGACY_INPUT.replace(old, new))[0])

    def test_legacy_focused_window_must_be_current_visible_unpaused_and_key_capable(self):
        variants = [
            LEGACY_INPUT.replace("FocusedWindow: name='Window{15673c", "FocusedWindow: name='Window{bbbbbb"),
            LEGACY_INPUT.replace("FocusedWindow: name='Window{15673c u0 com.example.home/com.example.home.Home}'",
                                 "FocusedWindow: name='NotificationShade'"),
            LEGACY_INPUT.replace(LEGACY_WINDOW, ''),
            LEGACY_INPUT.replace(LEGACY_WINDOW, LEGACY_WINDOW + LEGACY_WINDOW),
            LEGACY_INPUT.replace('hasFocus=false', 'hasFocus=true'),
        ]
        for old, new in (('displayId=0', 'displayId=1'), ('paused=false', 'paused=true'),
                         ('hasFocus=true', 'hasFocus=false'), ('visible=true', 'visible=false'),
                         ('canReceiveKeys=true', 'canReceiveKeys=false'),
                         ('paused=false, ', ''), ('hasFocus=true', 'hasFocus=true, hasFocus=false')):
            variants.append(LEGACY_INPUT.replace(LEGACY_WINDOW, LEGACY_WINDOW.replace(old, new)))
        for inputs in variants:
            with self.subTest(inputs=inputs):
                self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, inputs)[0])

    def test_legacy_channel_match_is_exact_and_never_borrowed_from_another_window(self):
        variants = [LEGACY_INPUT.replace(LEGACY_CONNECTION, ''),
                    LEGACY_INPUT.replace(LEGACY_CONNECTION, LEGACY_CONNECTION + LEGACY_CONNECTION)]
        for old, new in (("channelName='15673c", "channelName='bbbbbb"),
                         ("windowName='Window{15673c", "windowName='Window{bbbbbb"),
                         ('status=NORMAL', 'status=BROKEN'), ('monitor=false', 'monitor=true'),
                         ('inputPublisherBlocked=false', 'inputPublisherBlocked=true'),
                         (', inputPublisherBlocked=false', '')):
            variants.append(LEGACY_INPUT.replace(LEGACY_CONNECTION, LEGACY_CONNECTION.replace(old, new)))
        for inputs in variants:
            with self.subTest(inputs=inputs):
                self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, inputs)[0])

    def test_legacy_dispatcher_and_exact_channel_queues_must_be_drained(self):
        variants = [LEGACY_INPUT.replace('PendingEvent: <none>', 'PendingEvent: KeyEvent(deviceId=-1)'),
                    LEGACY_INPUT.replace('InboundQueue: <empty>', 'InboundQueue: length=1'),
                    LEGACY_INPUT.replace('  PendingEvent: <none>\n', ''),
                    LEGACY_INPUT.replace('  InboundQueue: <empty>\n', '')]
        for old, new in (('OutboundQueue: <empty>', 'OutboundQueue: length=1\n        KeyEvent(deviceId=-1)'),
                         ('WaitQueue: <empty>', 'WaitQueue: length=1\n        KeyEvent(deviceId=-1)'),
                         ('      OutboundQueue: <empty>\n', ''), ('      WaitQueue: <empty>\n', ''),
                         ('WaitQueue: <empty>', 'WaitQueue: UNKNOWN')):
            variants.append(LEGACY_INPUT.replace(LEGACY_CONNECTION, LEGACY_CONNECTION.replace(old, new)))
        for inputs in variants:
            with self.subTest(inputs=inputs):
                self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, inputs)[0])

    def test_legacy_recent_injected_menu_pair_is_required_and_bounded(self):
        for old, new in (('keyCode=82', 'keyCode=83'), ('deviceId=-1, source=', 'deviceId=1, source='),
                         ('source=0x00000101', 'source=0x00000000'), ('repeatCount=0', 'repeatCount=1'),
                         ('action=0', 'action=1'), ('action=1', 'action=0'),
                         ('44183.2ms', '45001.0ms'), ('RecentQueue: length=4', 'RecentQueue: length=5'),
                         ('RecentQueue: length=4', 'RecentQueue: unknown=4')):
            with self.subTest(new=new):
                self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, LEGACY_INPUT.replace(old, new))[0])
        self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, LEGACY_INPUT,
                                                   legacy_max_age_ms=43_000)[0])
        # Reversed timing or stale timestamps cannot form the observed pair.
        for down_age in ('100.0', '45200.0'):
            inputs = LEGACY_INPUT.replace('age=44183.2ms', 'age=' + down_age + 'ms', 1)
            self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, inputs)[0])
        fresh = LEGACY_INPUT.replace('44183.2ms', '1000.0ms')
        long_gap = fresh.replace('age=1000.0ms', 'age=2500.0ms', 1)
        self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, long_gap)[0])

    def test_unknown_legacy_schema_or_missing_sections_cannot_pass(self):
        for old, new in (('Input Dispatcher State:', 'Unknown Dispatcher State:'),
                         ('  Windows:', '  WindowInventory:'), ('  Connections:', '  Channels:'),
                         ("  FocusedWindow: name='", "  FocusedWindow: unknown='"),
                         ('  RecentQueue:', '  UnknownQueue:')):
            with self.subTest(new=new):
                self.assertEqual('waiting', health.classify(LEGACY_NO_ANR, LEGACY_INPUT.replace(old, new))[0])

    def test_declared_modern_format_never_falls_back_to_legacy_acknowledgement(self):
        # Even complete positive legacy evidence cannot mask a modern missing/false flag.
        for modern in (INPUT.replace('responsive=true', 'responsive=false'),
                       INPUT.replace(', responsive=true', ''),
                       INPUT.replace('  FocusedWindows:', '    FocusedWindows:'),
                       INPUT.replace("displayId=0, name='abc com.example.home/.Home'", 'unknown focus format')):
            with self.subTest(modern=modern):
                self.assertEqual('waiting', health.classify(NO_ANR, modern + LEGACY_INPUT)[0])

    def run_poll(self, answers, *, require_home=False):
        now, records, calls = [0], [], []
        def query(kind, timeout):
            calls.append((kind, timeout))
            now[0] += min(timeout, 0.1)
            return answers(kind, now[0])
        def sleep(seconds): now[0] += seconds
        result = health.wait_ready(query, lambda *x: records.append(x), budget=4, require_home=require_home,
                                   clock=lambda: now[0], sleep=sleep)
        self.assertLessEqual(now[0], 4.0001)
        return result, records, calls

    def test_transient_focus_can_become_ready(self):
        result, records, _ = self.run_poll(lambda kind, t: NO_ANR if kind == "lastanr" else INPUT if t > 1 else "")
        self.assertTrue(result)
        self.assertEqual(["waiting", "ready"], [r[0] for r in records])

    def test_home_gate_waits_for_the_resolved_launcher_instead_of_fallback_home(self):
        fallback = INPUT.replace('com.example.home/.Home', 'com.android.settings/.FallbackHome')

        def answer(kind, elapsed):
            if kind == 'lastanr':
                return NO_ANR
            if kind == 'input':
                return fallback if elapsed < 1 else INPUT
            if elapsed < 1:
                return 'com.android.settings/.FallbackHome\n'
            if elapsed < 2:
                return 'different.home/.Launcher\n'
            return 'priority=0 preferredOrder=0 match=0x108000 isDefault=true\ncom.example.home/com.example.home.Home\n'

        result, records, calls = self.run_poll(answer, require_home=True)
        self.assertTrue(result)
        self.assertEqual(['waiting', 'waiting', 'ready'], [record[0] for record in records])
        self.assertEqual(3, sum(kind == 'home' for kind, _ in calls))

    def test_legacy_can_become_ready_under_same_polling_deadline(self):
        fresh_legacy = LEGACY_INPUT.replace('44183.2ms', '1000.0ms')
        result, records, _ = self.run_poll(lambda kind, t: LEGACY_NO_ANR if kind == 'lastanr'
                                          else fresh_legacy if t > 1 else '')
        self.assertTrue(result)
        self.assertEqual(['waiting', 'ready'], [record[0] for record in records])

    def test_legacy_stale_acknowledgement_expires_under_custom_budget(self):
        result, records, _ = self.run_poll(lambda kind, t: LEGACY_NO_ANR if kind == 'lastanr' else LEGACY_INPUT)
        self.assertFalse(result)
        self.assertIn('deadline', records[-1][1])

    def test_unavailable_dumps_expire(self):
        result, records, _ = self.run_poll(lambda kind, t: "")
        self.assertFalse(result)
        self.assertIn("deadline", records[-1][1])

    def test_anr_is_terminal(self):
        result, records, calls = self.run_poll(lambda kind, t: "ACTIVITY MANAGER LAST ANR\nProcess: com.android.systemui" if kind == "lastanr" else INPUT)
        self.assertFalse(result)
        self.assertEqual(1, len(records))
        self.assertEqual(2, len(calls))


if __name__ == "__main__":
    unittest.main(verbosity=2)
