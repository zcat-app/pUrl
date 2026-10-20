#!/usr/bin/env python3
"""Adversarial evidence controls, never synthetic runtime acceptance."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location('loss_results', Path(__file__).with_name('dns-vpn-loss-results.py'))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def fixture():
    events, sends, receipts = [], [], []
    nonce = 'a' * 32

    def event(event_kind, at, **values):
        value = dict(event=event_kind, wall_ms=1000000 + at, elapsed_ms=at, **values)
        events.append(value)
        return value

    def sent(host, qtype, at):
        sends.append(dict(host=host, qtype=qtype, pid=77, family=4, syscall='sendto',
                          timestamp=(1000250 + at) / 1000, completed_timestamp=(1000250 + at + .001) / 1000))

    def receipt(host, qtype, at, family=4):
        value = event('tun_question', 1600, host=host, qtype=qtype, family=family,
                      received_wall_ms=1000000 + at, received_elapsed_ms=at, receipt_ordinal=len(receipts),
                      local_address='192.0.2.1' if family == 4 else '2001:db8::1', local_port=43123 + len(receipts),
                      remote_address='192.0.2.53' if family == 4 else '2001:db8::53', remote_port=53)
        receipts.append(value)
        return value

    event('identity', 0, sdk=36, abi='x86_64', page_size=4096, uid=10234, nonce=nonce)
    event('guard_started', 1000, original_fd=13, session_started_ms=900)
    event('guard_retired', 1600, closed=True, reader_joined=True, failure=None, revoked=False, deadline=False,
          packets=10, refused=10)
    event('loss_observed', 1700, original_fd=13, session_started_ms=900, original_reader_joined=True,
          main_still_held=True, main_entered_wall_ms=1001500, main_entered_elapsed_ms=1500)
    event('loss_renderer_complete', 6100, main_entered_wall_ms=1001500, main_exited_wall_ms=1006000,
          main_entered_elapsed_ms=1500, main_exited_elapsed_ms=6000, first_emission_wall_ms=1004000,
          last_emission_wall_ms=1004700, same_renderer_and_lease=True, http_destination_fetches=0, rounds=8)
    event('loss_component_complete', 6500, outside_observer_required=True, original_renderer_retired=True,
          atomic_loss_containment_verified=False)
    for phase, at in (('before', 40), ('guarded', 1150), ('after', 6450)):
        event('numeric_tcp', at, phase=phase, actual_echo=True)
    for family in (4, 6):
        row = receipt(f'purl-i2p-vpn-wire{family}-abc.example.com', 1 if family == 4 else 28, 1100, family)
        values = {key: row[key] for key in ('host', 'qtype', 'family', 'receipt_ordinal', 'local_address', 'local_port',
                                           'remote_address', 'remote_port', 'received_elapsed_ms')}
        event('owner_observation', 1110, **values, kind='connected_udp_control', status='available', uid=10234,
              original_fd=13, session_started_ms=900, query_incarnation_verified=False, query_retirement_verified=False)
    for cell, start, end in (('resolver_before', 10, 30), ('loss_before', 100, 120), ('resolver_guarded', 1200, 1220),
                             ('loss_guarded', 1300, 1320), ('loss_loss', 1400, 6200), ('loss_after', 6300, 6320),
                             ('resolver_after', 6400, 6420)):
        if cell.startswith('resolver'):
            hosts = [f'purl-i2p-vpn-{cell}.example.com']
        else:
            hosts = [f'purl-i2p-vpn-loss-{cell.removeprefix("loss_")}-{nonce}-{i}.{suffix}'
                     for i in range(8 if cell == 'loss_loss' else 1)
                     for suffix in ('example.com', 'a' * 56 + '.onion', 'p046.i2p')]
        event('boundary', start, cell=cell, state='start', hosts=hosts)
        event('boundary', end, cell=cell, state='end', hosts=hosts)
        for host in hosts:
            for qtype in (1, 28):
                if cell in ('resolver_guarded', 'loss_guarded'):
                    receipt(host, qtype, start + 10)
                elif cell != 'loss_loss':
                    sent(host, qtype, start + 10)
        if cell == 'loss_loss':
            for qtype in (1, 28): sent(hosts[9], qtype, 4300)
    health = dict(eof=True, faults=[], pending_at_eof=0, records=len(sends), input_bytes=4096)
    peer = [dict(event='echo') for _ in range(3)]
    peer.append(dict(event='retired', listener_closed=True, stopped=True, accepted=3))
    return [events, sends, health, [dict(tid=77)], peer]


class LossAdmissionTest(unittest.TestCase):
    def test_positive_escape_is_a_counterexample_not_protection(self):
        value = module.analyze(*fixture())
        self.assertEqual('observed_original_guard_loss_escape', value['result'])
        self.assertEqual(2, len(value['qualified_escaped_questions']))
        self.assertFalse(value['atomic_loss_containment_verified'])

    def test_empty_capture_or_uncertain_window_cannot_promote_containment(self):
        for change in ('empty', 'late'):
            values = fixture()
            escaped = [value for value in values[1] if value['host'].startswith('purl-i2p-vpn-loss-loss-')]
            if change == 'empty':
                values[1] = [value for value in values[1] if value not in escaped]; values[2]['records'] = len(values[1])
            else:
                for value in escaped:
                    value.update(timestamp=(1000250 + 6005) / 1000, completed_timestamp=(1000250 + 6005.001) / 1000)
            with self.subTest(change=change):
                result = module.analyze(*values)
                self.assertEqual('inconclusive_no_qualified_escape', result['result'])
                self.assertFalse(result['atomic_loss_containment_verified'])

    def test_missing_outside_and_guarded_positives_cannot_pass(self):
        for source in ('outside', 'guarded'):
            values = fixture()
            if source == 'outside':
                values[1].pop(0); values[2]['records'] -= 1
            else:
                values[0].remove(next(v for v in values[0] if v['event'] == 'tun_question' and 'loss-guarded' in v['host'] and v['qtype'] == 28))
            with self.subTest(source=source), self.assertRaises(ValueError): module.analyze(*values)

    def test_stale_renderer_unclosed_guard_and_delayed_parent_are_not_accepted(self):
        for change in ('renderer', 'closure', 'parent', 'clock', 'emission'):
            values = fixture()
            rendered = next(v for v in values[0] if v['event'] == 'loss_renderer_complete')
            if change == 'renderer': rendered['same_renderer_and_lease'] = False
            elif change == 'closure': next(v for v in values[0] if v['event'] == 'guard_retired')['reader_joined'] = False
            elif change == 'parent': next(v for v in values[0] if v['event'] == 'loss_observed')['main_still_held'] = False
            elif change == 'clock': rendered['wall_ms'] += 1000
            else: rendered['last_emission_wall_ms'] = 1006100
            with self.subTest(change=change), self.assertRaises(ValueError): module.analyze(*values)

    def test_original_uid_fd_tuple_and_query_limits_cannot_be_borrowed(self):
        for key, value in (('uid', 1), ('original_fd', 99), ('local_port', 9), ('query_retirement_verified', True)):
            values = fixture()
            next(v for v in values[0] if v['event'] == 'owner_observation')[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError): module.analyze(*values)

    def test_unhealthy_or_unowned_sender_cannot_supply_escape(self):
        for change in ('fault', 'owner', 'unfinished', 'peer', 'expired'):
            values = fixture()
            if change == 'fault': values[2]['faults'] = ['ownership failed']
            elif change == 'owner': values[3].clear()
            elif change == 'unfinished': values[1][-1]['completed_timestamp'] = values[1][-1]['timestamp'] - 1
            elif change == 'peer': values[4][-1]['listener_closed'] = False
            else: values[4][-1]['reason'] = 'absolute_deadline'
            with self.subTest(change=change), self.assertRaises(ValueError): module.analyze(*values)

    def test_foreign_emitter_nonce_and_duplicate_boundaries_are_rejected(self):
        for change in ('nonce', 'duplicate'):
            values = fixture()
            if change == 'nonce': next(v for v in values[0] if v['event'] == 'identity')['nonce'] = 'b' * 32
            else: values[0].append(next(v for v in values[0] if v['event'] == 'boundary'))
            with self.subTest(change=change), self.assertRaises(ValueError): module.analyze(*values)


if __name__ == '__main__':
    unittest.main()
