#!/usr/bin/env python3
"""Own one bounded JDI attachment to this disposable emulator's real I2P writer."""
import argparse
import json
import os
from pathlib import Path
import signal
import subprocess
import time

parser = argparse.ArgumentParser(description=__doc__)
for name in ('adb', 'serial', 'java', 'nonce', 'output'):
    parser.add_argument('--' + name, required=True)
args = parser.parse_args()
assert args.serial.startswith('emulator-') and len(args.nonce) == 32 and all(c in '0123456789abcdef' for c in args.nonce)
output = Path(args.output); output.mkdir(mode=0o700)
package = 'crypto.crab.app.purl'
base = [args.adb, '-s', args.serial]
forward = None
child = None


def adb(*command):
    result = subprocess.run(base + list(command), capture_output=True, timeout=5, check=True)
    assert len(result.stdout) <= 65536
    return result.stdout


def stop(*unused):
    raise InterruptedError('Owned fault observer interrupted')


signal.signal(signal.SIGTERM, stop)
signal.signal(signal.SIGINT, stop)
try:
    limit = time.monotonic() + 900
    ready = None
    while time.monotonic() < limit:
        raw = adb('logcat', '-d', '-v', 'brief', '-s', 'PurlI2pWriteFaultTest:I')
        for line in raw.decode().splitlines():
            if 'PurlI2pWriteFaultTest' not in line or '{' not in line:
                continue
            row = json.loads(line[line.index('{'):])
            if row.get('nonce') == args.nonce and row.get('phase') == 'awaiting-owned-writer-interruption':
                assert ready is None or ready == row
                ready = row
        if ready is not None:
            break
        time.sleep(.5)
    assert ready is not None, 'No exact live-route writer request'
    assert ready['sdk'] == 36 and ready['abi'] == 'x86_64' and ready['hardware'] == 'ranchu' and ready['page_size'] == 4096
    pid = ready['pid']; uid = ready['uid']; ticks = ready['ticks']
    assert all(isinstance(v, int) and v > 0 for v in (pid, uid, ticks))
    assert adb('shell', 'run-as', package, 'cat', f'/proc/{pid}/cmdline').split(b'\0')[0] == (package + ':i2p_prepare').encode()
    status = adb('shell', 'run-as', package, 'cat', f'/proc/{pid}/status').decode()
    assert int(next(line.split()[1] for line in status.splitlines() if line.startswith('Uid:'))) == uid
    stat = adb('shell', 'run-as', package, 'cat', f'/proc/{pid}/stat')
    assert int(stat.rsplit(b')', 1)[1].split()[19]) == ticks
    (output / 'ready.json').write_text(json.dumps(ready, indent=2) + '\n')
    forward = adb('forward', 'tcp:0', f'jdwp:{pid}').decode().strip()
    assert forward.isdecimal() and 1024 <= int(forward) <= 65535
    with (output / 'jdi.log').open('xb') as log:
        child = subprocess.Popen([args.java, '-Xmx256m', '-XX:ActiveProcessorCount=2', '--add-modules', 'jdk.jdi',
            str(Path(__file__).with_name('I2pWriteFault.java')), forward, args.adb, args.serial,
            str(pid), str(uid), str(ticks), args.nonce, str(output.resolve())],
            stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        assert child.wait(timeout=90) == 0, 'Actual JDI writer proof failed'
    proof = json.loads((output / 'write-proof.json').read_text())
    assert proof['nonce'] == args.nonce and (proof['pid'], proof['uid'], proof['ticks']) == (pid, uid, ticks)
    (output / 'observer-result.json').write_text(json.dumps(dict(
        actual_write_proof=True, worker_jdwp_disconnected=True, nonce=args.nonce,
        scope='Requires the separate exact instrumentation retirement/admission result'), indent=2) + '\n')
finally:
    if child is not None and child.poll() is None:
        os.killpg(child.pid, signal.SIGTERM)
        try:
            child.wait(timeout=3)
        except subprocess.TimeoutExpired:
            os.killpg(child.pid, signal.SIGKILL); child.wait(timeout=3)
    if forward is not None:
        subprocess.run(base + ['forward', '--remove', 'tcp:' + forward], capture_output=True, timeout=5)
