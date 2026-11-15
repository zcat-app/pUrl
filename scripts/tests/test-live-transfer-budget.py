#!/usr/bin/env python3
"""Simulated late requests and code consumption, without ADB or real waits."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("budget", Path(__file__).resolve().parents[1] / "live_transfer_budget.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class BudgetTest(unittest.TestCase):
    def test_new_request_after_old_25_minute_cutoff_still_has_handoff(self):
        now = [0]
        budget = module.PeerBudget(7200, lambda: now[0])
        now[0] = 1501
        self.assertTrue(budget.accepting())
        handoff = budget.handoff_deadline()
        self.assertEqual(1531, handoff)
        now[0] = 1530.999
        self.assertTrue(budget.before(handoff))
        now[0] = 1531
        self.assertFalse(budget.before(handoff))
        self.assertTrue(budget.accepting())

    def test_full_90_minute_instrumentation_window_does_not_expire_peer(self):
        now = [0]
        budget = module.PeerBudget(7200, lambda: now[0])
        now[0] = 300 + 5400  # Even five minutes of pre-instrumentation setup fits.
        self.assertTrue(budget.accepting())
        self.assertEqual(5730, budget.handoff_deadline())

    def test_native_tor_request_after_one_hour_retains_only_30_second_handoff(self):
        now = [0]
        budget = module.PeerBudget(7200, lambda: now[0])
        now[0] = 3601
        self.assertTrue(budget.accepting())
        self.assertEqual(3631, budget.handoff_deadline())
        now[0] = 7190
        self.assertEqual(7200, budget.handoff_deadline())
        now[0] = 7200
        self.assertFalse(budget.accepting())

    def test_handoff_cannot_extend_original_session(self):
        now = [0]
        budget = module.PeerBudget(60, lambda: now[0])
        now[0] = 50
        self.assertEqual(60, budget.handoff_deadline())
        now[0] = 60
        self.assertFalse(budget.accepting())
        self.assertFalse(budget.before(60))

    def test_invalid_lifetime_is_refused(self):
        for seconds in (0, -1, 7201):
            with self.assertRaises(ValueError):
                module.PeerBudget(seconds)


if __name__ == "__main__":
    unittest.main(verbosity=2)
