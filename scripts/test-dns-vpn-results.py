#!/usr/bin/env python3
"""Regression gates for admitting evidence, not simulated runtime evidence."""
import copy
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location('dns_vpn_results', Path(__file__).with_name('dns-vpn-results.py'))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def fixture():
    events, sends, receipts = [], [], []

    def event(kind, elapsed, **values):
        result = dict(event=kind, wall_ms=1000000 + elapsed, elapsed_ms=elapsed, **values)
        events.append(result)
        return result

    event('identity', 0, sdk=36, abi='x86_64', page_size=4096)
    event('denied', 90, interface_created=False)
    event('guard_started', 100, original_fd=13)
    event('guard_retired', 200, closed=True, reader_joined=True, packets=24, refused=24)
    event('component_complete', 230, outside_observer_required=True)
    for phase, elapsed in [('before', 5), ('guarded', 105), ('after', 225)]:
        event('numeric_tcp', elapsed, phase=phase, actual_echo=True)
    cells = [('resolver_before', 10), ('unguarded_static_off', 30), ('unguarded_static_on', 50),
             ('unguarded_dynamic_on', 70), ('resolver_guarded', 110), ('guarded_static_off', 130),
             ('guarded_static_on', 150), ('guarded_dynamic_on', 170), ('resolver_after', 210)]
    for cell, elapsed in cells:
        names = ['purl-i2p-' + cell.replace('_', '-') + '.example.com']
        if not cell.startswith('resolver'):
            names += [names[0].replace('example.com', suffix) for suffix in ('p046.i2p', 'a' * 56 + '.onion')]
        event('boundary', elapsed, cell=cell, state='start', hosts=names)
        event('boundary', elapsed + 10, cell=cell, state='end', hosts=names)
        for name in names:
            for qtype in (1, 28):
                if cell == 'resolver_guarded' or cell.startswith('guarded_'):
                    receipts.append(event('tun_question', 199, host=name, qtype=qtype, family=4,
                                          received_wall_ms=1000005 + elapsed, received_elapsed_ms=elapsed + 5))
                else:
                    sends.append(dict(host=name, qtype=qtype, pid=77, timestamp=(1000505 + elapsed) / 1000))
    for family in (4, 6):
        receipts.append(event('tun_question', 199, host=f'purl-i2p-vpn-wire{family}-abc.example.com',
                              qtype=1 if family == 4 else 28, family=family,
                              received_wall_ms=1000190, received_elapsed_ms=190))
    health = dict(eof=True, faults=[], pending_at_eof=0, records=len(sends), input_bytes=4096)
    peer = [dict(event='echo', attempt=index) for index in (1, 2, 3)]
    peer.append(dict(event='retired', listener_closed=True, stopped=True, accepted=3))
    return [events, sends, health, [dict(tid=77, tgid=70)], peer]


def owner_fixture():
    values = fixture()
    events = values[0]
    next(value for value in events if value['event'] == 'identity')['uid'] = 10234
    next(value for value in events if value['event'] == 'component_complete')['owner_observation_version'] = 1
    for ordinal, receipt in enumerate([value for value in events if value['event'] == 'tun_question']):
        receipt.update(receipt_ordinal=ordinal, local_address='192.0.2.1' if receipt['family'] == 4 else '2001:db8::1',
                       local_port=43123 + ordinal, remote_address='192.0.2.53' if receipt['family'] == 4 else '2001:db8::53',
                       remote_port=53)
        if 'resolver' in receipt['host']:
            continue
        observation = {key: receipt[key] for key in ('receipt_ordinal', 'host', 'qtype', 'family', 'local_address',
                       'local_port', 'remote_address', 'remote_port', 'received_elapsed_ms')}
        control = receipt['host'].startswith('purl-i2p-vpn-wire')
        observation.update(event='owner_observation', elapsed_ms=receipt['received_elapsed_ms'] + 1,
                           wall_ms=1000001 + receipt['received_elapsed_ms'], original_fd=13, session_started_ms=99,
                           kind='connected_udp_control' if control else 'page_hint',
                           status='available' if control else 'unavailable', uid=10234 if control else None,
                           query_incarnation_verified=False, query_retirement_verified=False)
        events.append(observation)
    return values


class AdmissionTest(unittest.TestCase):
    def test_current_tuple_uid_requires_real_controls_and_preserves_unknown(self):
        result = module.analyze(*owner_fixture())
        self.assertGreater(result['current_tuple_uid_observations']['unavailable'], 0)
        self.assertFalse(result['current_tuple_uid_observations']['original_query_incarnation_and_retirement'])

    def test_owner_evidence_cannot_borrow_tuple_control_or_retirement(self):
        for change in ('tuple', 'uid', 'unknown', 'retirement', 'missing_control', 'missing_version'):
            values = owner_fixture()
            observation = next(value for value in values[0] if value.get('kind') == 'connected_udp_control')
            if change == 'tuple': observation['local_port'] += 1
            elif change == 'uid': observation['uid'] += 1
            elif change == 'unknown': observation.update(status='available', uid=None)
            elif change == 'retirement': observation['query_retirement_verified'] = True
            elif change == 'missing_control': values[0].remove(observation)
            else: next(value for value in values[0] if value['event'] == 'component_complete').pop('owner_observation_version')
            with self.subTest(change=change), self.assertRaises(ValueError): module.analyze(*values)

    def test_minimum30_is_supported_without_admitting26(self):
        for sdk in (30, 36):
            values = fixture(); values[0][0]['sdk'] = sdk
            module.analyze(*values)
        values = fixture(); values[0][0]['sdk'] = 26
        with self.assertRaisesRegex(ValueError, 'runtime cell'): module.analyze(*values)

    def test_complete_fixture_has_only_scoped_claim(self):
        result = module.analyze(*fixture())
        self.assertEqual('scoped_stage_one_evidence', result['result'])
        self.assertEqual(12, result['guarded_names'])
        self.assertTrue(result['limits'])

    def test_missing_external_positive_cannot_pass(self):
        values = fixture()
        values[1].pop(); values[2]['records'] -= 1
        with self.assertRaisesRegex(ValueError, 'positive missing'):
            module.analyze(*values)

    def test_actual_guarded_escape_cannot_pass(self):
        values = fixture()
        receipt = next(value for value in values[0] if value['event'] == 'tun_question')
        values[1].append(dict(host=receipt['host'], qtype=1, pid=77, timestamp=1000.6))
        values[2]['records'] += 1
        with self.assertRaisesRegex(ValueError, 'escaped'):
            module.analyze(*values)

    def test_unhealthy_observer_and_lost_live_identity_cannot_pass(self):
        for index in (2, 3):
            values = fixture()
            if index == 2:
                values[2]['pending_at_eof'] = 1
            else:
                values[3].clear()
            with self.assertRaises(ValueError):
                module.analyze(*values)

    def test_receipt_from_wrong_interval_cannot_pass(self):
        values = fixture()
        receipt = next(value for value in values[0] if value['event'] == 'tun_question')
        receipt['received_elapsed_ms'] = 0
        with self.assertRaisesRegex(ValueError, 'elapsed time outside'):
            module.analyze(*values)

    def test_reader_or_peer_retirement_cannot_be_inferred(self):
        for kind in ('reader', 'peer', 'expired'):
            values = fixture()
            if kind == 'reader':
                next(value for value in values[0] if value['event'] == 'guard_retired')['reader_joined'] = False
            elif kind == 'peer':
                values[4][-1]['listener_closed'] = False
            else:
                values[4][-1]['reason'] = 'control_deadline'
            with self.assertRaises(ValueError):
                module.analyze(*values)

    def test_missing_guarded_query_family_is_inconclusive(self):
        values = fixture()
        first = next(value for value in values[0] if value['event'] == 'tun_question' and value['qtype'] == 28)
        values[0].remove(first)
        with self.assertRaisesRegex(ValueError, 'Positive guarded A/AAAA'):
            module.analyze(*values)

    def test_clock_jump_cannot_fake_outside_attribution(self):
        values = copy.deepcopy(fixture()); values[0][-1]['wall_ms'] += 1000
        with self.assertRaisesRegex(ValueError, 'clock discontinuity'):
            module.analyze(*values)


if __name__ == '__main__':
    unittest.main()
