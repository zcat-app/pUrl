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


class HealthTest(unittest.TestCase):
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

    def run_poll(self, answers):
        now, records, calls = [0], [], []
        def query(kind, timeout):
            calls.append((kind, timeout))
            now[0] += min(timeout, 0.1)
            return answers(kind, now[0])
        def sleep(seconds): now[0] += seconds
        result = health.wait_ready(query, lambda *x: records.append(x), budget=4,
                                   clock=lambda: now[0], sleep=sleep)
        self.assertLessEqual(now[0], 4.0001)
        return result, records, calls

    def test_transient_focus_can_become_ready(self):
        result, records, _ = self.run_poll(lambda kind, t: NO_ANR if kind == "lastanr" else INPUT if t > 1 else "")
        self.assertTrue(result)
        self.assertEqual(["waiting", "ready"], [r[0] for r in records])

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
