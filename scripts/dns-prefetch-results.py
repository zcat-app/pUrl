#!/usr/bin/env python3
"""Admit only positive-controlled synthetic static-hint evidence; never all-DNS safety."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
KINDS = ('static_off', 'static_on', 'dom', 'write', 'inner', 'srcdoc', 'header')


def digest(path):
    result = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            result.update(chunk)
    return result.hexdigest()


def inputs():
    files = set()
    for directory in ('app/src', 'scripts', 'gradle', 'liveDeliveryNative', 'ownedStorageGuard', 'rasterNative', 'vendor'):
        for path in (ROOT / directory).rglob('*'):
            relative = path.relative_to(ROOT)
            if (path.is_file() and not any(part in ('build', '.gradle', '.scratch', '__pycache__') for part in relative.parts)
                    and path.suffix != '.pyc'):
                files.add(path)
    for name in ('app/build.gradle', 'build.gradle', 'settings.gradle', 'gradle.properties', 'gradlew'):
        path = ROOT / name
        if path.is_file(): files.add(path)
    return {str(path.relative_to(ROOT)): digest(path) for path in sorted(files)}


def artifacts():
    return {name: digest(ROOT / path) for name, path in {
        'main': 'app/build/outputs/apk/debug/app-debug.apk',
        'test': 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'}.items()}


def evaluate(events, sends, health, identities, nonce):
    if not re.fullmatch('[0-9a-f]{32}', nonce): raise ValueError('Invalid original run nonce')
    if any(event.get('nonce') != nonce for event in events): raise ValueError('Foreign event nonce')
    if health.get('eof') is not True or health.get('faults') != [] or health.get('pending_at_eof') != 0:
        raise ValueError('Unhealthy/incomplete outside observer')
    if health.get('records') != len(sends): raise ValueError('Outside receipt count mismatch')
    owners = {identity['tid']: identity for identity in identities}
    if len(owners) != len(identities) or not owners: raise ValueError('Missing/duplicate original forwarding identities')
    for send in sends:
        owner = owners.get(send.get('pid'))
        if (owner is None or owner.get('uid') != [os.getuid()] * 4 or '/purl-test-' not in owner.get('cgroup', '')
                or not owner.get('thread_start_ticks') or not owner.get('process_start_ticks')):
            raise ValueError('Outside sender ownership missing')
        if send.get('qtype') not in (1, 28) or send.get('syscall') != 'sendto' or send.get('sent_bytes', 0) < 17:
            raise ValueError('Unqualified outside query')
    def one(kind):
        selected = [event for event in events if event.get('event') == kind]
        if len(selected) != 1: raise ValueError('Missing/duplicate event: ' + kind)
        return selected[0]
    identity = one('identity')
    if identity.get('sdk') not in (30, 36) or identity.get('abi') != 'x86_64' or identity.get('page_size') != 4096:
        raise ValueError('Wrong actual runtime cell')
    completion = one('component_complete')
    if completion.get('outside_observer_required') is not True or completion.get('production_filter_enabled') is not False:
        raise ValueError('Wrong diagnostic completion scope')
    if completion.get('socks_connects', 0) <= 0 or completion.get('http_requests', 0) <= 0:
        raise ValueError('Missing actual TLS/SOCKS exchanges')
    controls = [event for event in events if event.get('event') == 'resolver']
    if len(controls) != 2 or {event.get('phase') for event in controls} != {'before', 'after'}:
        raise ValueError('Missing bracketing resolver controls')
    queries = {}
    for send in sends: queries.setdefault(send['host'], []).append(send)
    for event in controls:
        if not queries.get(event['host']): raise ValueError('Unobserved resolver positive: ' + event['phase'])
    hints = [event for event in events if event.get('event') == 'hint']
    expected = {(route, kind, filtered) for route in ('direct', 'controlled_tor') for kind in KINDS for filtered in (False, True)}
    by_case = {(event.get('route'), event.get('kind'), event.get('filtered')): event for event in hints}
    if len(hints) != len(expected) or set(by_case) != expected: raise ValueError('Missing/duplicate exact hint cases')
    names = [event['host'] for event in hints + controls]
    if len(set(names)) != len(names): raise ValueError('DNS names reused across cases')
    prefix = 'purl-i2p-pf-'
    if any(not host.startswith(prefix) or not host.endswith('-' + nonce[:12] + '.example.com') for host in names):
        raise ValueError('Wrong synthetic DNS name scope')
    if any(send['host'] not in names for send in sends): raise ValueError('Foreign synthetic send')
    results = []
    for (route, kind, filtered), event in sorted(by_case.items()):
        expected_patches = 1 if filtered and kind.startswith('static') else 0
        if event.get('patches') != expected_patches or event.get('scripts') != (kind != 'static_off') or event.get('observation_ms') != 2500:
            raise ValueError('Wrong actual filter/script invocation')
        found = queries.get(event['host'], [])
        results.append(dict(route=route, kind=kind, filtered=filtered, outside_queries=len(found),
                            qtypes=sorted({send['qtype'] for send in found})))
    missing = [result for result in results if not result['filtered'] and result['kind'] in ('static_off', 'static_on', 'dom')
               and not result['outside_queries']]
    if missing: raise ValueError('Required same-attempt engine positives missing: ' + repr(missing))
    compatibility = [event for event in events if event.get('event') == 'compatibility']
    if (len(compatibility) != 4 or {(event.get('route'), event.get('filtered')) for event in compatibility}
            != {(route, filtered) for route in ('direct', 'controlled_tor') for filtered in (False, True)}
            or any(event.get('passed') is not True or event.get('security_controls_preserved') is not True for event in compatibility)):
        raise ValueError('Missing normal behavior/security controls')
    escaped = [result for result in results if result['filtered'] and result['outside_queries']]
    static_escaped = [result for result in escaped if result['kind'].startswith('static')]
    return dict(result='STATIC_FILTER_LEAKS' if static_escaped else
                'STATIC_PATH_SUPPRESSED_OTHER_HINT_PATHS_REMAIN' if escaped else 'STATIC_PATH_SUPPRESSED_OTHER_PATHS_UNPROVEN',
                actual_cell=identity, cases=results, counterexamples=escaped,
                compatibility_controls=len(compatibility),
                scope='Synthetic UTF-8 controlled response/HTML paths; explicit host UDP53 sendto observer only. '
                      'No all-websites, all-DNS, I2P composition, real Tor circuit or production enablement claim.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('prepare', 'artifacts', 'analyze'))
    parser.add_argument('directory', type=Path)
    args = parser.parse_args(); directory = args.directory
    if args.action == 'prepare':
        (directory / 'dns-prefetch-inputs.json').write_text(json.dumps(inputs(), indent=2) + '\n')
        return
    if inputs() != json.loads((directory / 'dns-prefetch-inputs.json').read_text()):
        raise ValueError('Source/build inputs changed during trial')
    if args.action == 'artifacts':
        (directory / 'dns-prefetch-artifacts.json').write_text(json.dumps(artifacts(), indent=2) + '\n')
        return
    if artifacts() != json.loads((directory / 'dns-prefetch-artifacts.json').read_text()):
        raise ValueError('Original APK artifacts changed during trial')
    events = [json.loads(line) for line in (directory / 'dns-prefetch-events.log').read_text().splitlines() if line.startswith('{')]
    sends = [json.loads(line) for line in (directory / 'dns-sends.jsonl').read_text().splitlines()]
    identities = [json.loads(line) for line in (directory / 'dns-send-identities.jsonl').read_text().splitlines()]
    health = json.loads((directory / 'dns-sends.health.json').read_text())
    result = evaluate(events, sends, health, identities, (directory / 'dns-prefetch-nonce.txt').read_text().strip())
    (directory / 'dns-prefetch-analysis.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result, indent=2))


if __name__ == '__main__':
    try: main()
    except (OSError, ValueError, KeyError, TypeError) as error:
        print('DNS-prefetch evidence NOT ADMITTED: ' + str(error), file=sys.stderr)
        sys.exit(1)
