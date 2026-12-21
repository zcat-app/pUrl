#!/usr/bin/env python3
"""Serial, dependency-aware queue for focused test-local.sh checks on disposable guests."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
RUNNER = ROOT / 'scripts/test-local.sh'


def validate(plan):
    seen = set()
    if not isinstance(plan, list) or not plan:
        raise ValueError('Expected a nonempty array of checks')
    for cell in plan:
        if not isinstance(cell, dict) or set(cell) != {'id', 'sdk', 'test', 'requires'}:
            raise ValueError('Each check needs id, sdk, test and requires')
        name, test, deps = cell['id'], cell['test'], cell['requires']
        if not isinstance(name, str) or not re.fullmatch(r'[a-z][a-z0-9_-]*', name) or name in seen:
            raise ValueError('Expected unique lowercase check IDs')
        if type(cell['sdk']) is not int or cell['sdk'] not in (30, 36):
            raise ValueError('Expected SDK 30 or 36')
        if not isinstance(test, str) or not re.fullmatch(
                r'crypto\.crab\.app\.purl(?:\.[A-Za-z_]\w*)+#[A-Za-z_]\w*', test, re.ASCII):
            raise ValueError('Expected an exact pURL class#method')
        if not isinstance(deps, list) or any(not isinstance(d, str) or d not in seen for d in deps):
            raise ValueError('Dependencies must reference earlier checks')
        seen.add(name)


def classify(output, device_log):
    if any(signal in output for signal in ('Emulator boot timed out', 'Emulator exited;',
            'Emulator UI is unhealthy', 'Emulator window is unhealthy', 'current-boot am_anr')):
        return 'guest-health'
    if 'Queue APK install failed' in output:
        return 'install'
    if 'RootViewWithoutFocusException' in device_log:
        return 'dialog-focus'
    if 'AssertionError' in device_log or 'AssertionFailedError' in device_log:
        return 'assertion'
    if 'Queue guest SDK mismatch' in output or 'The queue accepts ordinary' in output:
        return 'queue-refused'
    if 'ValueError: Unexpected instrumentation' in output or 'ValueError: Incomplete or failed instrumentation' in output:
        return 'selection'
    if 'Phase 1:' in output and 'Phase 2:' not in output:
        return 'build'
    return 'unclassified'


def run_cell(cell, directory):
    env = dict(os.environ, PURL_TEST_CLASS=cell['test'], PURL_TEST_READ_ONLY='1',
               PURL_TEST_AVD=f"Purl_P053_API{cell['sdk']}_ReadOnly", PURL_QUEUE_SDK=str(cell['sdk']))
    logfile = directory / (cell['id'] + '.log')
    with logfile.open('x') as out:
        code = subprocess.run([RUNNER, '--full'], cwd=ROOT, env=env, stdin=subprocess.DEVNULL, stdout=out,
                              stderr=subprocess.STDOUT).returncode
    output = logfile.read_text(errors='replace')
    final = re.search(r'Test emulator stopped\. Result: (\d+)\. Logs: ([^\n]+)\n?\Z', output)
    if not final or int(final[1]) != code or code not in (0, 1, 124):
        return 'runner-stopped', False
    run = Path(final[2])
    if not (run / 'queue-cleanup.ok').is_file():
        # No PID exists on a Phase 1 failure. Keep the symptom but stop dispatch.
        if code and classify(output, '') == 'build':
            return 'build', False
        return 'cleanup-unconfirmed', False
    if code == 0:
        return 'pass', True
    log = run / 'device-tests.log'
    return classify(output, log.read_text(errors='replace') if log.exists() else ''), True


def execute(plan, directory, run=run_cell):
    validate(plan)
    directory.mkdir(parents=True, exist_ok=False)
    (directory / 'plan.json').write_text(json.dumps(plan, indent=2) + '\n')
    results = {}
    safe = True
    with (directory / 'results.jsonl').open('x') as log:
        for cell in plan:
            blocked = [key for key in cell['requires'] if results[key] != 'pass']
            if not safe:
                status = 'stopped'
            elif blocked:
                status = 'blocked'
            else:
                status, safe = run(cell, directory)
            results[cell['id']] = status
            row = dict(id=cell['id'], status=status, blocked_by=blocked)
            print(json.dumps(row), file=log, flush=True)
            print(cell['id'], status, flush=True)
    return 0 if safe and all(v == 'pass' for v in results.values()) else 1


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('plan', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    try:
        sys.exit(execute(json.loads(args.plan.read_text()), args.output))
    except (ValueError, OSError) as exc:
        parser.error(str(exc))
