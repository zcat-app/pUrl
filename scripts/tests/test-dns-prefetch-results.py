#!/usr/bin/env python3
"""Evidence-admission regressions only; synthetic data is never Android evidence."""
import copy
import os
from pathlib import Path
import runpy
import subprocess
import unittest

MODULE = runpy.run_path(str(Path(__file__).resolve().parents[1] / 'dns-prefetch-results.py'))
evaluate = MODULE['evaluate']
NONCE = 'a' * 32


def fixture():
    events, sends = [], []
    def event(event_type, **values):
        value = dict(event=event_type, nonce=NONCE, **values); events.append(value); return value
    def name(cell): return 'purl-i2p-pf-' + cell.replace('_', '-') + '-' + NONCE[:12] + '.example.com'
    def send(host): sends.append(dict(host=host, qtype=1, syscall='sendto', pid=77, sent_bytes=48))
    event('identity', sdk=36, abi='x86_64', page_size=4096)
    for phase in ('before', 'after'):
        host = name('resolver_' + phase); event('resolver', phase=phase, host=host); send(host)
    for route in ('direct', 'controlled_tor'):
        for filtered in (False, True):
            for kind in MODULE['KINDS']:
                cell = route + '_' + kind + '_' + str(filtered)
                host = name(cell)
                event('hint', route=route, kind=kind, filtered=filtered, host=host,
                      scripts=kind != 'static_off', observation_ms=2500,
                      patches=1 if filtered and kind.startswith('static') else 0)
                if not filtered or kind == 'dom': send(host)
            event('compatibility', route=route, filtered=filtered, passed=True, security_controls_preserved=True)
    event('component_complete', outside_observer_required=True, production_filter_enabled=False, socks_connects=10, http_requests=50)
    health = dict(eof=True, faults=[], pending_at_eof=0, records=len(sends))
    identities = [dict(tid=77, uid=[os.getuid()] * 4, cgroup='0::/user.slice/purl-test-fixture.scope',
                       thread_start_ticks=10, process_start_ticks=9)]
    return [events, sends, health, identities, NONCE]


class AdmissionTest(unittest.TestCase):
    def test_static_success_keeps_dynamic_counterexample_and_scoped_claim(self):
        result = evaluate(*fixture())
        self.assertEqual('STATIC_PATH_SUPPRESSED_OTHER_HINT_PATHS_REMAIN', result['result'])
        self.assertEqual(2, len(result['counterexamples']))
        self.assertIn('No all-websites', result['scope'])

    def test_actual_static_escape_is_reported_as_failure_of_filter(self):
        values = fixture()
        event = next(item for item in values[0] if item.get('kind') == 'static_off' and item.get('filtered'))
        values[1].append(dict(host=event['host'], qtype=28, syscall='sendto', pid=77, sent_bytes=48))
        values[2]['records'] += 1
        self.assertEqual('STATIC_FILTER_LEAKS', evaluate(*values)['result'])

    def test_empty_capture_cannot_be_a_privacy_pass(self):
        values = fixture(); values[1].clear(); values[2]['records'] = 0
        with self.assertRaisesRegex(ValueError, 'resolver positive'): evaluate(*values)

    def test_missing_matching_engine_positive_is_inconclusive(self):
        values = fixture()
        host = next(item['host'] for item in values[0] if item.get('kind') == 'static_on' and not item.get('filtered'))
        values[1][:] = [item for item in values[1] if item['host'] != host]; values[2]['records'] = len(values[1])
        with self.assertRaisesRegex(ValueError, 'engine positives'): evaluate(*values)

    def test_observer_fault_pending_and_missing_sender_identity_refuse(self):
        for kind in ('fault', 'pending', 'identity', 'uid'):
            values = fixture()
            if kind == 'fault': values[2]['faults'].append('input bound')
            elif kind == 'pending': values[2]['pending_at_eof'] = 1
            elif kind == 'identity': values[3].clear()
            else: values[3][0]['uid'] = [os.getuid() + 1] * 4
            with self.subTest(kind=kind), self.assertRaises(ValueError): evaluate(*values)

    def test_stale_or_reused_names_and_duplicate_cases_refuse(self):
        for kind in ('nonce', 'name', 'duplicate'):
            values = fixture(); hints = [item for item in values[0] if item['event'] == 'hint']
            if kind == 'nonce': hints[0]['nonce'] = 'b' * 32
            elif kind == 'name': hints[0]['host'] = hints[1]['host']
            else: values[0].append(copy.deepcopy(hints[0]))
            with self.subTest(kind=kind), self.assertRaises(ValueError): evaluate(*values)

    def test_noop_filter_or_wrong_scripts_refuse(self):
        for kind in ('patches', 'scripts'):
            values = fixture()
            event = next(item for item in values[0] if item.get('kind') == 'static_off' and item.get('filtered'))
            event[kind] = 0 if kind == 'patches' else True
            with self.subTest(kind=kind), self.assertRaises(ValueError): evaluate(*values)

    def test_missing_compatibility_and_security_refusal_cannot_pass(self):
        for kind in ('missing', 'security'):
            values = fixture(); event = next(item for item in values[0] if item['event'] == 'compatibility')
            if kind == 'missing': values[0].remove(event)
            else: event['security_controls_preserved'] = False
            with self.subTest(kind=kind), self.assertRaises(ValueError): evaluate(*values)

    def test_incomplete_run_and_borrowed_transport_refuse(self):
        for kind in ('complete', 'socks', 'sdk'):
            values = fixture(); event = next(item for item in values[0] if item['event'] == 'component_complete')
            if kind == 'complete': values[0].remove(event)
            elif kind == 'socks': event['socks_connects'] = 0
            else: values[0][0]['sdk'] = 26
            with self.subTest(kind=kind), self.assertRaises(ValueError): evaluate(*values)


class SelectionTest(unittest.TestCase):
    def test_invalid_trial_selections_refuse_before_adb_build_or_emulator(self):
        runner = Path(__file__).resolve().parents[1] / 'test-local.sh'
        method = 'crypto.crab.app.purl.ui.web.DnsPrefetchDeviceTest#staticFilteringAndDynamicHoldoutsHavePositiveDnsAndCompatibilityControls'
        base = {key: value for key, value in os.environ.items() if not key.startswith(('PURL_', 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'))}
        valid = dict(PURL_DNS_PREFETCH_TRIAL='1', PURL_TEST_CLASS=method, PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API36_ReadOnly')
        for change, message in [({'PURL_DNS_PREFETCH_TRIAL': '2'}, 'unset or 1'),
                                ({'PURL_TEST_READ_ONLY': ''}, 'exact --full read-only method'),
                                ({'PURL_TEST_CLASS': method.split('#')[0]}, 'exact --full read-only method'),
                                ({'PURL_TEST_AVD': 'foreign_avd'}, 'owned API30/36'),
                                ({'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class': method}, 'owns class')]:
            with self.subTest(change=change):
                result = subprocess.run(['bash', str(runner), '--full'], env=base | valid | change,
                                        capture_output=True, text=True, timeout=5)
                self.assertNotEqual(0, result.returncode)
                self.assertIn(message, result.stderr)
                self.assertNotIn('Phase 1', result.stdout)


if __name__ == '__main__': unittest.main(verbosity=2)
