#!/usr/bin/env python3
"""Expected parent crash + independent kernel observations + separate cold check."""
import argparse
import json
from pathlib import Path
import secrets
import subprocess
import time

p = argparse.ArgumentParser(description=__doc__)
for key in ('adb', 'serial', 'output'):
    p.add_argument('--' + key, required=True)
a = p.parse_args()
assert a.serial == 'emulator-5556', 'Disposable runner serial only'
out = Path(a.output); out.mkdir(mode=0o700)
base = [a.adb, '-s', a.serial]
package = 'crypto.crab.app.purl'
klass = package + '.i2p.I2pParentLossDeviceTest'
nonce = secrets.token_hex(16)


def adb(*args, check=True, timeout=5):
    r = subprocess.run(base + list(args), capture_output=True, timeout=timeout)
    assert len(r.stdout) <= 65536 and len(r.stderr) <= 65536
    if check:
        assert r.returncode == 0, (args, r.stderr.decode(errors='replace'))
    return r


def identity(row, suffix):
    pid, uid, ticks = (row[k] for k in ('pid', 'uid', 'ticks'))
    assert all(isinstance(v, int) and v > 0 for v in (pid, uid, ticks))
    cmd = adb('shell', 'run-as', package, 'cat', f'/proc/{pid}/cmdline').stdout.split(b'\0')[0]
    assert cmd == (package + suffix).encode()
    status = adb('shell', 'run-as', package, 'cat', f'/proc/{pid}/status').stdout.decode()
    assert int(next(line.split()[1] for line in status.splitlines() if line.startswith('Uid:'))) == uid
    stat = adb('shell', 'run-as', package, 'cat', f'/proc/{pid}/stat').stdout
    assert int(stat.rsplit(b')', 1)[1].split()[19]) == ticks


def absent(row):
    r = adb('shell', 'run-as', package, 'cat', f"/proc/{row['pid']}/stat", check=False)
    if r.returncode == 0:
        assert int(r.stdout.rsplit(b')', 1)[1].split()[19]) == row['ticks'], 'PID reused before absence proof'
        return False
    assert r.returncode == 1 and b'No such file or directory' in r.stderr, 'Unavailable proc read is not absence'
    return True


def instrument(method, path):
    log = path.open('xb')
    child = subprocess.Popen(base + ['shell', 'am', 'instrument', '-w', '-r', '-e', 'class', klass + '#' + method,
        '-e', 'purlI2pParentLoss', 'true', '-e', 'purlI2pParentLossNonce', nonce,
        package + '.test/androidx.test.runner.AndroidJUnitRunner'], stdout=log, stderr=subprocess.STDOUT)
    return child, log


for apk in ('app/build/outputs/apk/debug/app-debug.apk', 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'):
    r = adb('install', '-r', apk, timeout=60)
    assert b'Success' in r.stdout
child = None
try:
    first_path = out / 'expected-parent-crash.txt'
    child, log = instrument('readyParentSelfLossWithoutNormalStop', first_path)
    until = time.monotonic() + 660
    ready = False
    while time.monotonic() < until:
        rows = adb('logcat', '-d', '-v', 'brief', '-s', 'PurlI2pParentLossTest:I').stdout.decode().splitlines()
        for line in rows:
            if '{' in line:
                r = json.loads(line[line.index('{'):])
                ready |= r.get('nonce') == nonce and r.get('phase') == 'ready-for-parent-loss'
        if ready: break
        assert child.poll() is None, 'Preparation ended before actual parent-loss request'
        time.sleep(.2)
    assert ready
    proof = json.loads(adb('shell', 'run-as', package, 'cat', f'code_cache/i2p-parent-{nonce}.json').stdout)
    assert proof['nonce'] == nonce
    identity(proof['parent'], ''); identity(proof['worker'], ':i2p_prepare')
    (out / 'positive-original-identities.json').write_text(json.dumps(proof, indent=2) + '\n')
    ack_at = time.monotonic()
    adb('shell', f"run-as {package} sh -c 'printf %s {nonce} > code_cache/i2p-parent-{nonce}.ack.tmp && mv code_cache/i2p-parent-{nonce}.ack.tmp code_cache/i2p-parent-{nonce}.ack'")
    until = ack_at + 5
    observations = []
    while time.monotonic() < until:
        parent_absent, worker_absent = absent(proof['parent']), absent(proof['worker'])
        observations.append(dict(after_ack_ms=round((time.monotonic()-ack_at)*1000), parent_absent=parent_absent, worker_absent=worker_absent))
        if parent_absent and worker_absent: break
        time.sleep(.05)
    assert parent_absent and worker_absent, 'Original processes did not retire within five seconds'
    assert child.wait(timeout=10) == 0
    log.close(); child = None
    raw = first_path.read_text()
    assert 'shortMsg=Process crashed.' in raw and 'OK (' not in raw, 'Expected crash must remain distinct from passing JUnit'
    for _ in range(6):
        assert absent(proof['parent']) and absent(proof['worker'])
        r = adb('shell', 'pidof', package + ':i2p_prepare', check=False)
        assert r.returncode == 1 and not r.stdout.strip(), 'Unexpected replacement private worker'
        time.sleep(.5)
    (out / 'original-retirement.json').write_text(json.dumps(observations, indent=2) + '\n')
    cold_path = out / 'cold-admission.txt'
    child, log = instrument('coldAdmissionAfterObservedParentAndWorkerLoss', cold_path)
    assert child.wait(timeout=660) == 0
    log.close(); child = None
    raw = cold_path.read_text()
    assert 'OK (1 test)' in raw and 'FAILURES!!!' not in raw and 'shortMsg=' not in raw
    assert 'INSTRUMENTATION_STATUS: class=' + klass in raw
    assert 'INSTRUMENTATION_STATUS: test=coldAdmissionAfterObservedParentAndWorkerLoss' in raw
    assert 'INSTRUMENTATION_STATUS_CODE: -3' not in raw and 'INSTRUMENTATION_STATUS_CODE: -4' not in raw
    (out / 'result.json').write_text(json.dumps(dict(nonce=nonce, expected_crash=True, independent_original_retirement=True,
        no_automatic_worker=True, exact_cold_check_passed=True), indent=2)+'\n')
finally:
    if child is not None and child.poll() is None:
        child.terminate()
        try: child.wait(timeout=3)
        except subprocess.TimeoutExpired: child.kill(); child.wait(timeout=3)
