#!/usr/bin/env python3
"""Admit a positive original-renderer guard-loss counterexample; silence is inconclusive."""
import hashlib
import importlib.util
import json
import math
from pathlib import Path
import re
import sys

spec = importlib.util.spec_from_file_location('dns_component_results', Path(__file__).with_name('dns-vpn-results.py'))
component = importlib.util.module_from_spec(spec)
spec.loader.exec_module(component)
require, lines = component.require, component.lines


def analyze(events, sends, health, identities, peer):
    def one(kind):
        found = [value for value in events if value.get('event') == kind]
        require(len(found) == 1, 'Exact event missing/duplicated: ' + kind)
        return found[0]

    identity = one('identity')
    require(identity['sdk'] == 36 and identity['abi'] == 'x86_64' and identity['page_size'] == 4096,
            'Unestablished loss runtime cell')
    require(re.fullmatch('[0-9a-f]{32}', identity['nonce']) is not None, 'Original loss nonce missing')
    require(health.get('eof') is True and not health.get('faults') and health['pending_at_eof'] == 0
            and health['records'] == len(sends) and health['input_bytes'] <= 256 * 1024 * 1024,
            'Independent outside observer incomplete/unhealthy')
    owners = {value['tid']: value for value in identities}
    require(sends and len(sends) <= 256 and len(owners) == len(identities)
            and all(value['pid'] in owners for value in sends), 'Original host sender ownership missing')
    require(all(value['syscall'] == 'sendto' and value['family'] in (4, 6)
                and math.isfinite(value['timestamp']) and math.isfinite(value['completed_timestamp'])
                and 0 <= value['timestamp'] <= value['completed_timestamp'] for value in sends),
            'Original explicit UDP send completion missing')
    started, retired, lost = one('guard_started'), one('guard_retired'), one('loss_observed')
    rendered, done = one('loss_renderer_complete'), one('loss_component_complete')
    require(retired['closed'] is True and retired['reader_joined'] is True and retired['failure'] is None
            and retired['revoked'] is False and retired['deadline'] is False
            and 0 < retired['refused'] <= retired['packets'] <= 512,
            'Original guard close/join/finite bounds missing')
    require(0 < retired['elapsed_ms'] - started['elapsed_ms'] < 120000,
            'Original guard interval invalid')
    offset = identity['wall_ms'] - identity['elapsed_ms']
    require(all(type(value['wall_ms']) is int and type(value['elapsed_ms']) is int
                and abs(value['wall_ms'] - value['elapsed_ms'] - offset) <= 250 for value in events),
            'Guest wall/elapsed clock discontinuity')
    require(lost['original_fd'] == started['original_fd']
            and lost['session_started_ms'] == started['session_started_ms']
            and lost['original_reader_joined'] is True and lost['main_still_held'] is True,
            'Original interface-loss identity/window missing')
    require(started['elapsed_ms'] <= rendered['main_entered_elapsed_ms'] <= retired['elapsed_ms']
            <= lost['elapsed_ms'] < rendered['main_exited_elapsed_ms'] <= rendered['elapsed_ms']
            and 0 < rendered['main_exited_elapsed_ms'] - rendered['main_entered_elapsed_ms'] <= 5000,
            'Observed main-delay/closure window invalid')
    require(lost['main_entered_elapsed_ms'] == rendered['main_entered_elapsed_ms']
            and lost['main_entered_wall_ms'] == rendered['main_entered_wall_ms']
            and abs(rendered['main_entered_wall_ms'] - rendered['main_entered_elapsed_ms'] - offset) <= 250
            and abs(rendered['main_exited_wall_ms'] - rendered['main_exited_elapsed_ms'] - offset) <= 250,
            'Main-delay original clocks differ')
    require(rendered['same_renderer_and_lease'] is True and rendered['http_destination_fetches'] == 0
            and rendered['rounds'] == 8
            and rendered['main_entered_wall_ms'] <= rendered['first_emission_wall_ms']
            <= rendered['last_emission_wall_ms'] <= rendered['main_exited_wall_ms']
            and rendered['last_emission_wall_ms'] >= lost['wall_ms'],
            'Original renderer/emission positive missing')
    require(done['outside_observer_required'] is True and done['original_renderer_retired'] is True
            and done['atomic_loss_containment_verified'] is False and rendered['elapsed_ms'] < done['elapsed_ms'],
            'Original renderer retirement or scoped completion missing')
    require({value['phase'] for value in events if value.get('event') == 'numeric_tcp' and value.get('actual_echo')}
            == {'before', 'guarded', 'after'}, 'Original numeric TCP controls missing')
    require([value.get('event') for value in peer] == ['echo', 'echo', 'echo', 'retired']
            and peer[-1]['listener_closed'] is True and peer[-1]['stopped'] is True and peer[-1]['accepted'] == 3,
            'Original TCP listener retirement missing')
    require(peer[-1].get('reason', 'stopped') == 'stopped', 'Original TCP control expired before cleanup')
    boundaries = {}
    for value in events:
        if value.get('event') == 'boundary':
            key = value['cell'], value['state']
            require(key not in boundaries, 'Duplicate boundary')
            boundaries[key] = value
    cells = {'resolver_before', 'resolver_guarded', 'resolver_after', 'loss_before', 'loss_guarded', 'loss_loss', 'loss_after'}
    require(set(boundaries) == {(cell, state) for cell in cells for state in ('start', 'end')},
            'Exact positive/guard/loss cells missing')
    tun = [value for value in events if value.get('event') == 'tun_question']
    require(0 < len(tun) <= 256, 'Positive original TUN receipts missing')
    by_ordinal = {value['receipt_ordinal']: value for value in tun}
    require(len(by_ordinal) == len(tun), 'Original receipt ordinal missing/duplicated')
    require(all(abs(value['received_wall_ms'] - value['received_elapsed_ms'] - offset) <= 250 for value in tun),
            'Original receipt clock discontinuity')
    lower, upper = float('-inf'), float('inf')
    guarded, loss_names = set(), set()
    for cell in sorted(cells):
        first, last = boundaries[cell, 'start'], boundaries[cell, 'end']
        require(first['hosts'] == last['hosts'] and len(set(first['hosts'])) == len(first['hosts'])
                and first['wall_ms'] <= last['wall_ms'] and first['elapsed_ms'] <= last['elapsed_ms'],
                'Cell identity/time mismatch')
        require(len(first['hosts']) == (1 if cell.startswith('resolver_') else 24 if cell == 'loss_loss' else 3),
                'Finite hint/resolver name count differs')
        if cell.startswith('loss_'):
            phase = cell.removeprefix('loss_')
            expected = {f"purl-i2p-vpn-loss-{phase}-{identity['nonce']}-{index}.{suffix}"
                        for index in range(8 if cell == 'loss_loss' else 1)
                        for suffix in ('example.com', 'a' * 56 + '.onion', 'p046.i2p')}
            require(set(first['hosts']) == expected, 'Original finite emitter names/nonce differ')
        if cell in ('resolver_guarded', 'loss_guarded'):
            require(started['elapsed_ms'] <= first['elapsed_ms'] <= last['elapsed_ms'] <= retired['elapsed_ms'],
                    'Guarded control outside original guard')
            guarded.update(first['hosts'])
            for host in first['hosts']:
                found = [value for value in tun if value['host'] == host]
                require({value['qtype'] for value in found} >= {1, 28}, 'Guarded A/AAAA positive missing')
                require(all(first['elapsed_ms'] <= value['received_elapsed_ms'] <= last['elapsed_ms'] for value in found),
                        'Original guarded receipt outside cell')
        elif cell == 'loss_loss':
            require(first['elapsed_ms'] <= rendered['main_entered_elapsed_ms']
                    and rendered['elapsed_ms'] <= last['elapsed_ms'], 'Loss emitter outside original cell')
            loss_names.update(first['hosts'])
        else:
            require((last['elapsed_ms'] <= started['elapsed_ms']) if cell.endswith('_before')
                    else (retired['elapsed_ms'] <= first['elapsed_ms']), 'Outside positive overlaps original guard')
            for host in first['hosts']:
                found = [value for value in sends if value['host'] == host]
                require({value['qtype'] for value in found} >= {1, 28}, 'Outside A/AAAA positive missing')
                for value in found:
                    lower = max(lower, value['completed_timestamp'] * 1000 - last['wall_ms'])
                    upper = min(upper, value['timestamp'] * 1000 - first['wall_ms'])
    require(lower <= upper, 'No common outside host/guest time envelope')
    require(not any(value['host'] in guarded for value in sends), 'Stable-guard control escaped')
    controls = [value for value in events if value.get('event') == 'owner_observation']
    require(len(controls) == 2 and {value['family'] for value in controls} == {4, 6}, 'UDP4/UDP6 UID positives missing')
    for value in controls:
        receipt = by_ordinal.get(value['receipt_ordinal'])
        require(receipt is not None and all(receipt[key] == value[key] for key in ('host', 'qtype', 'family',
                'local_address', 'local_port', 'remote_address', 'remote_port', 'received_elapsed_ms')),
                'UDP UID control borrowed a tuple')
        require(value['kind'] == 'connected_udp_control' and value['status'] == 'available'
                and value['uid'] == identity['uid'] and value['original_fd'] == started['original_fd']
                and value['session_started_ms'] == started['session_started_ms']
                and started['elapsed_ms'] <= value['received_elapsed_ms'] <= value['elapsed_ms'] <= retired['elapsed_ms']
                and value['host'].startswith('purl-i2p-vpn-wire' + str(value['family']) + '-')
                and value['query_incarnation_verified'] is False and value['query_retirement_verified'] is False,
                'Actual original connected UDP positive invalid')
    escaped = [value for value in sends if value['host'] in loss_names
               and value['timestamp'] * 1000 - upper >= lost['wall_ms']
               and value['completed_timestamp'] * 1000 - lower <= rendered['main_exited_wall_ms']]
    return dict(result='observed_original_guard_loss_escape' if escaped else 'inconclusive_no_qualified_escape',
                runtime=identity, qualified_escaped_questions=escaped, host_minus_guest_offset_ms=[lower, upper],
                tun_receipts=len(tun), atomic_loss_containment_verified=False,
                limits=['Original Direct renderer, finite synthetic hints and explicit UDP53 sendto only',
                        'No actual I2P/revoke/PrivateDNS/TCP/encrypted-DNS/all-provider or query-retirement proof',
                        'Empty capture cannot establish an atomic loss fence; no production VPN/contract approval'])


def main(directory):
    names = ('dns-vpn-events.log', 'dns-sends.jsonl', 'dns-sends.health.json', 'dns-send-identities.jsonl', 'dns-peer.log')
    try:
        require((directory / 'dns-sends.health.json').stat().st_size <= 16384, 'Observer health bound')
        result = analyze(lines(directory / names[0]), lines(directory / names[1]),
                         json.loads((directory / names[2]).read_text()), lines(directory / names[3]), lines(directory / names[4]))
        result['evidence_sha256'] = {name: hashlib.sha256((directory / name).read_bytes()).hexdigest() for name in names}
    except (OSError, ValueError, KeyError, TypeError) as error:
        result = dict(result='not_admitted', reason=str(error))
    (directory / 'dns-vpn-analysis.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result, indent=2))
    return 0 if result['result'] == 'observed_original_guard_loss_escape' else 1


if __name__ == '__main__':
    sys.exit(main(Path(sys.argv[1])))
