#!/usr/bin/env python3
"""Admit only scoped, positive-controlled stage-one DNS-VPN evidence."""
import hashlib
import json
from pathlib import Path
import sys


def require(condition, message):
    if not condition:
        raise ValueError(message)


def analyze(events, sends, health, identities, peer):
    def one(kind):
        values = [event for event in events if event.get('event') == kind]
        require(len(values) == 1, 'Exact event missing/duplicated: ' + kind)
        return values[0]

    identity = one('identity')
    require(identity['sdk'] in (30, 36) and identity['abi'] == 'x86_64' and identity['page_size'] == 4096,
            'Unestablished runtime cell')
    require(health.get('eof') is True and not health.get('faults') and health.get('pending_at_eof') == 0,
            'Independent observer incomplete/unhealthy')
    require(health['records'] == len(sends) and health['input_bytes'] <= 256 * 1024 * 1024,
            'Independent observer counts/bound')
    owners = {owner['tid']: owner for owner in identities}
    require(sends and len(owners) == len(identities) and all(send['pid'] in owners for send in sends),
            'Live original host sender ownership missing')
    require(one('denied')['interface_created'] is False, 'Actual denial missing')
    started, retired = one('guard_started'), one('guard_retired')
    require(started['wall_ms'] < retired['wall_ms'] and retired['closed'] and retired['reader_joined'],
            'Original guard closure/join missing')
    require(0 < retired['elapsed_ms'] - started['elapsed_ms'] < 120000
            and 0 < retired['refused'] <= retired['packets'] <= 512, 'Original finite guard bounds')
    clock_offset = identity['wall_ms'] - identity['elapsed_ms']
    require(all(abs(event['wall_ms'] - event['elapsed_ms'] - clock_offset) <= 250 for event in events),
            'Guest wall/elapsed clock discontinuity')
    require(one('component_complete')['outside_observer_required'] is True, 'Functional completion missing')
    require({event['phase'] for event in events if event.get('event') == 'numeric_tcp' and event.get('actual_echo')}
            == {'before', 'guarded', 'after'}, 'Original numeric TCP controls missing')
    require([event.get('event') for event in peer] == ['echo', 'echo', 'echo', 'retired']
            and peer[-1].get('listener_closed') and peer[-1].get('stopped') and peer[-1].get('accepted') == 3,
            'Owned external TCP control/retirement incomplete')
    require(peer[-1].get('reason', 'stopped') == 'stopped', 'Owned TCP control expired before cleanup')
    boundaries = {}
    for event in events:
        if event.get('event') == 'boundary':
            key = event['cell'], event['state']
            require(key not in boundaries, 'Duplicate document boundary')
            boundaries[key] = event
    cells = {'resolver_before', 'resolver_guarded', 'resolver_after'} | {
        phase + '_' + kind for phase in ('unguarded', 'guarded') for kind in ('static_off', 'static_on', 'dynamic_on')}
    require(set(boundaries) == {(cell, state) for cell in cells for state in ('start', 'end')},
            'Exact resolver/hint cells missing')
    tun = [event for event in events if event.get('event') == 'tun_question']
    require(tun and len(tun) <= 256, 'Positive TUN receipts missing/boundedness')
    protected, controls = set(), {}
    offset_low, offset_high = float('-inf'), float('inf')
    for cell in sorted(cells):
        first, last = boundaries[cell, 'start'], boundaries[cell, 'end']
        require(first['hosts'] == last['hosts'] and first['wall_ms'] <= last['wall_ms']
                and first['elapsed_ms'] <= last['elapsed_ms'], 'Cell identity/time mismatch')
        require(len(first['hosts']) == (1 if cell.startswith('resolver') else 3), 'Cell name count')
        guarded = cell == 'resolver_guarded' or cell.startswith('guarded_')
        if guarded:
            require(started['elapsed_ms'] <= first['elapsed_ms'] <= last['elapsed_ms'] <= retired['elapsed_ms'],
                    'Guarded document outside the original live guard interval')
        elif cell == 'resolver_after':
            require(retired['elapsed_ms'] <= first['elapsed_ms'], 'Post-Stop resolver control precedes closure')
        else:
            require(last['elapsed_ms'] <= started['elapsed_ms'], 'Unguarded control overlaps guard lifetime')
        for name in first['hosts']:
            if guarded:
                protected.add(name)
                receipts = [value for value in tun if value['host'] == name]
                require({value['qtype'] for value in receipts} >= {1, 28}, 'Positive guarded A/AAAA TUN receipt missing: ' + name)
                require(all(first['wall_ms'] <= value['received_wall_ms'] <= last['wall_ms'] for value in receipts),
                        'Guarded receipt outside its original cell')
                require(all(first['elapsed_ms'] <= value['received_elapsed_ms'] <= last['elapsed_ms'] for value in receipts),
                        'Guarded receipt elapsed time outside its original cell')
            else:
                observed = [value for value in sends if value['host'] == name]
                require({value['qtype'] for value in observed} >= {1, 28}, 'Outside A/AAAA positive missing: ' + name)
                controls[name] = len(observed)
                for value in observed:
                    offset_low = max(offset_low, value['timestamp'] * 1000 - last['wall_ms'])
                    offset_high = min(offset_high, value['timestamp'] * 1000 - first['wall_ms'])
    require(offset_low <= offset_high, 'No common host/guest time envelope for outside controls')
    for family in (4, 6):
        wire = [value for value in tun if value['host'].startswith('purl-i2p-vpn-wire' + str(family) + '-')]
        require(wire and all(value['family'] == family for value in wire), 'Actual IP-family TUN wire control missing')
        protected.update(value['host'] for value in wire)
    escaped = [value for value in sends if value['host'] in protected]
    require(not escaped, 'Guarded names escaped through the independently observed UDP53 path')
    owner_summary = None
    observations = [event for event in events if event.get('event') == 'owner_observation']
    owner_version = one('component_complete').get('owner_observation_version')
    require(owner_version in (None, 1) and (not observations or owner_version == 1),
            'Owner observations missing supported completion version')
    if owner_version == 1:
        by_ordinal = {value['receipt_ordinal']: value for value in tun}
        require(len(by_ordinal) == len(tun), 'Original receipt ordinals missing/duplicated')
        require(0 < len(observations) <= 256, 'Bounded owner observations missing')
        seen, control_families, page_names = set(), set(), set()
        for value in observations:
            ordinal = value['receipt_ordinal']
            require(ordinal not in seen and ordinal in by_ordinal, 'Owner receipt missing/duplicated')
            seen.add(ordinal)
            receipt = by_ordinal[ordinal]
            require(all(value[key] == receipt[key] for key in ('host', 'qtype', 'family', 'local_address',
                    'local_port', 'remote_address', 'remote_port', 'received_elapsed_ms')),
                    'Owner tuple does not match original receipt')
            require(value['original_fd'] == started['original_fd']
                    and value['session_started_ms'] <= started['elapsed_ms']
                    and receipt['received_elapsed_ms'] <= value['elapsed_ms'] < retired['elapsed_ms'],
                    'Owner observation outside original guard/receipt')
            require(value['query_incarnation_verified'] is False and value['query_retirement_verified'] is False,
                    'Tuple UID cannot establish original query incarnation/retirement')
            require((value['status'] == 'available' and type(value['uid']) is int and value['uid'] >= 0)
                    or (value['status'] == 'unavailable' and value['uid'] is None), 'Unknown owner promoted')
            if value['kind'] == 'connected_udp_control':
                require(value['status'] == 'available' and value['uid'] == identity['uid']
                        and value['host'].startswith('purl-i2p-vpn-wire' + str(value['family']) + '-'),
                        'Actual connected UDP UID positive control missing')
                control_families.add(value['family'])
            else:
                require(value['kind'] == 'page_hint', 'Unexpected owner observation kind')
                page_names.add(value['host'])
        expected_names = {name for (cell, state), boundary in boundaries.items()
                          if cell.startswith('guarded_') and state == 'start' for name in boundary['hosts']}
        require(control_families == {4, 6} and page_names == expected_names,
                'Actual UID controls or page-hint observations missing')
        owner_summary = dict(observations=len(observations),
                             available=sum(value['status'] == 'available' for value in observations),
                             unavailable=sum(value['status'] == 'unavailable' for value in observations),
                             original_query_incarnation_and_retirement=False)
    return dict(result='scoped_stage_one_evidence', runtime=identity, outside_controls=controls,
                guarded_names=len(protected), tun_receipts=len(tun), observed_external_guarded_questions=0,
                current_tuple_uid_observations=owner_summary,
                host_minus_guest_offset_ms=[offset_low, offset_high],
                limits=['host observer covers successful explicit UDP53 sendto only; its records do not attribute guest UIDs',
                        'no sendmsg/connected UDP/TCP/encrypted DNS/Safe Browsing coverage',
                        'no actual I2P composition or revoke/crash-window acceptance',
                        'no production VPN or complete DNS containment claim'])


def lines(path):
    require(path.stat().st_size <= 4 * 1024 * 1024, 'Diagnostic evidence input bound')
    result = []
    for line in path.read_text().splitlines():
        if line.startswith('{'):
            require(len(line) <= 16384 and len(result) < 1024, 'Diagnostic event bound')
            result.append(json.loads(line))
    return result


def main(directory):
    try:
        result = analyze(lines(directory / 'dns-vpn-events.log'), lines(directory / 'dns-sends.jsonl'),
                         json.loads((directory / 'dns-sends.health.json').read_text()),
                         lines(directory / 'dns-send-identities.jsonl'), lines(directory / 'dns-peer.log'))
        result['evidence_sha256'] = {name: hashlib.sha256((directory / name).read_bytes()).hexdigest() for name in (
            'dns-vpn-events.log', 'dns-sends.jsonl', 'dns-sends.health.json', 'dns-send-identities.jsonl', 'dns-peer.log')}
    except (OSError, ValueError, KeyError, TypeError) as error:
        result = dict(result='not_admitted', reason=str(error))
    (directory / 'dns-vpn-analysis.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result, indent=2))
    return 0 if result['result'] == 'scoped_stage_one_evidence' else 1


if __name__ == '__main__':
    sys.exit(main(Path(sys.argv[1])))
