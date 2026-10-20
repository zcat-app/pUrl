#!/usr/bin/env python3
"""Hold one exact original storage allocation while its real client cancels it."""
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
forward = child = None


def adb(*command):
    result = subprocess.run(base + list(command), capture_output=True, timeout=5, check=True)
    assert len(result.stdout) <= 65536
    return result.stdout


def stop(*unused):
    raise InterruptedError('Owned receipt observer interrupted')


signal.signal(signal.SIGTERM, stop)
signal.signal(signal.SIGINT, stop)
try:
    limit = time.monotonic() + 300
    ready = None
    while time.monotonic() < limit:
        relative = 'cache/p053-memory-receipt-' + args.nonce + '/ready'
        result = subprocess.run(base + ['shell', 'run-as', package, 'cat', relative],
                                capture_output=True, timeout=5)
        assert len(result.stdout) <= 16384 and len(result.stderr) <= 4096
        if result.returncode:
            # App installation may not have completed yet. No other error is a wait.
            message = (result.stdout + result.stderr).decode().strip()
            assert message in ('run-as: unknown package: ' + package,
                               'cat: ' + relative + ': No such file or directory'), message
        elif result.stdout:
            row = json.loads(result.stdout)
            assert set(row) == {'phase','nonce','pid','uid','ticks','mainPid','sdk','abi','process64','pageSize','hardware','directory'}
            assert row['nonce'] == args.nonce and row['phase'] == 'ready'
            assert row['directory'] in ('/data/user/0/' + package + '/' + relative.rsplit('/',1)[0],
                                         '/data/data/' + package + '/' + relative.rsplit('/',1)[0])
            for key in ('pid','uid','ticks','mainPid','sdk','pageSize'):
                assert type(row[key]) is int, key
            ready = row
            break
        time.sleep(.25)
    assert ready is not None, 'No exact original memory request'
    assert ready['sdk'] in (30, 36) and ready['abi'] == 'x86_64' and ready['hardware'] == 'ranchu'
    assert ready['process64'] is True and ready['pageSize'] == 4096
    pid, uid, ticks = (int(ready[k]) for k in ('pid', 'uid', 'ticks'))
    assert pid > 0 and uid >= 0 and ticks > 0 and int(ready['mainPid']) != pid
    assert adb('exec-out', 'run-as', package, 'cat', f'/proc/{pid}/cmdline').split(b'\0')[0] == (package + ':owned_content').encode()
    status = adb('exec-out', 'run-as', package, 'cat', f'/proc/{pid}/status').decode()
    assert int(next(line.split()[1] for line in status.splitlines() if line.startswith('Uid:'))) == uid
    stat = adb('exec-out', 'run-as', package, 'cat', f'/proc/{pid}/stat')
    assert int(stat.rsplit(b')', 1)[1].split()[19]) == ticks
    (output / 'ready.json').write_text(json.dumps(ready, indent=2) + '\n')
    forward = adb('forward', 'tcp:0', f'jdwp:{pid}').decode().strip()
    assert forward.isdecimal() and 1024 <= int(forward) <= 65535
    with (output / 'jdi.log').open('xb') as log:
        child = subprocess.Popen([args.java, '-Xmx256m', '-XX:ActiveProcessorCount=2', '--add-modules', 'jdk.jdi',
            str(Path(__file__).with_name('LibraryMemoryReceipt.java')), forward, args.adb, args.serial,
            str(pid), str(uid), str(ticks), args.nonce, ready['directory'], str(output.resolve())],
            stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        assert child.wait(timeout=90) == 0, 'Original JDI memory observation failed'
    proof = json.loads((output / 'jdi-result.json').read_text())
    assert proof == dict(nonce=args.nonce, originalAllocationHeld=True, workerResumed=True, jdwpDisposed=True)
    adb('forward', '--remove', 'tcp:' + forward); forward = None
    (output / 'observer-result.json').write_text(json.dumps(dict(
        nonce=args.nonce, actual_memory_observation=True, worker_resumed=True, jdwp_disposed=True, forward_removed=True,
        scope='Receipt/physical memory-END acceptance requires the separate exact instrumentation result'), indent=2) + '\n')
finally:
    if child is not None and child.poll() is None:
        os.killpg(child.pid, signal.SIGTERM)
        try:
            child.wait(timeout=3)
        except subprocess.TimeoutExpired:
            os.killpg(child.pid, signal.SIGKILL); child.wait(timeout=3)
    if forward is not None:
        subprocess.run(base + ['forward', '--remove', 'tcp:' + forward], capture_output=True, timeout=5)
