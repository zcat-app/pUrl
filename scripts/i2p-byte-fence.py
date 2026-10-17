#!/usr/bin/env python3
"""Observe the ordinary finite byte fence with independent socket receipts."""
import argparse
import json
import os
from pathlib import Path
import signal
import socket
import threading
import hashlib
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
reverse = None
listener = socket.socket(); listener.bind(('127.0.0.1', 0)); listener.listen(2); listener.settimeout(60)
start = threading.Event(); results = {}; faults = []
TOTAL = 134221824

def endpoint():
    sockets = []
    try:
        sockets.append(listener.accept()[0]); sockets.append(listener.accept()[0])
        for channel in sockets: channel.settimeout(420)
        assert start.wait(60), 'No bound original leases'
        def produce():
            try:
                digest=hashlib.sha256(); count=0; data=bytes(16384)
                while count<TOTAL:
                    piece=data[:min(len(data), TOTAL-count)]; sockets[0].sendall(piece); digest.update(piece); count+=len(piece)
                sockets[0].shutdown(socket.SHUT_WR); results['producer_bytes']=count; results['producer_sha256']=digest.hexdigest()
            except BaseException as e: faults.append(repr(e))
        producer=threading.Thread(target=produce,daemon=True); producer.start()
        digest=hashlib.sha256(); count=0
        while True:
            data=sockets[1].recv(16384)
            if not data: break
            assert count+len(data)<=TOTAL; assert not any(data), 'Echo bytes changed'
            digest.update(data); count+=len(data)
        results['receiver_bytes']=count; results['receiver_sha256']=digest.hexdigest(); producer.join(5); assert not producer.is_alive()
    except BaseException as e: faults.append(repr(e))
    finally:
        for channel in sockets: channel.close()

thread = None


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
        raw = adb('logcat', '-d', '-v', 'brief', '-s', 'PurlI2pByteFenceTest:I')
        for line in raw.decode().splitlines():
            if 'PurlI2pByteFenceTest' not in line or '{' not in line:
                continue
            row = json.loads(line[line.index('{'):])
            if row.get('nonce') == args.nonce and row.get('phase') == 'prepared-byte-fence':
                assert ready is None or ready == row
                ready = row
        if ready is not None:
            break
        time.sleep(.5)
    assert ready is not None, 'No exact live-route writer request'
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
    reverse = adb('reverse', 'tcp:0', f'tcp:{listener.getsockname()[1]}').decode().strip()
    assert reverse.isdecimal() and 1024 < int(reverse) <= 65535
    thread=threading.Thread(target=endpoint,daemon=True); thread.start()
    with (output / 'jdi.log').open('xb') as log:
        child = subprocess.Popen([args.java, '-Xmx256m', '-XX:ActiveProcessorCount=2', '--add-modules', 'jdk.jdi',
            str(Path(__file__).with_name('I2pByteFence.java')), forward, args.adb, args.serial,
            str(pid), str(uid), str(ticks), args.nonce, str(output.resolve()), reverse],
            stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        bound_until=time.monotonic()+60
        while not (output/'channels-bound').exists() and time.monotonic()<bound_until:
            assert child.poll() is None, 'Observer ended before real leases bound'
            time.sleep(.1)
        assert (output/'channels-bound').read_text()==args.nonce
        start.set()
        assert child.wait(timeout=440) == 0, 'Actual finite-fence observer failed'
        thread.join(10); assert not thread.is_alive() and not faults, faults
    before=json.loads((output/'before-final-write.json').read_text())
    terminal=json.loads((output/'private-retirement.json').read_text())
    assert before['nonce']==args.nonce and terminal['nonce']==args.nonce and terminal['vm_disconnected_during_final_write'] is True
    assert results['producer_bytes']==TOTAL
    aggregate=TOTAL+results['receiver_bytes']; assert 268435456 <= aggregate <= 268443648
    results.update(aggregate_bytes=aggregate, overshoot_bytes=aggregate-268435456, limit_bytes=268435456, nonce=args.nonce,
        same_installed_budget=before['same_installed_budget'], vm_disconnected_during_final_write=True)
    (output/'socket-receipts.json').write_text(json.dumps(results,indent=2)+'\n')
    (output / 'observer-result.json').write_text(json.dumps(dict(
        actual_socket_fence=True, nonce=args.nonce, overshoot_bytes=results['overshoot_bytes'],
        scope='Requires separate exact instrumentation terminal-record and retirement result'), indent=2)+'\n')
finally:
    if child is not None and child.poll() is None:
        os.killpg(child.pid, signal.SIGTERM)
        try: child.wait(timeout=3)
        except subprocess.TimeoutExpired: os.killpg(child.pid, signal.SIGKILL); child.wait(timeout=3)
    start.set(); listener.close()
    if thread is not None: thread.join(1)
    if forward is not None: subprocess.run(base+['forward','--remove','tcp:'+forward],capture_output=True,timeout=5)
    if reverse is not None: subprocess.run(base+['reverse','--remove','tcp:'+reverse],capture_output=True,timeout=5)
