#!/usr/bin/env python3
"""Observe process-syscall rejection in an already-running, debuggable pURL process.

The caller compiles i2pFunctional/cpp/guard_probe.c for the observed device ABI.
No app is started/stopped, no other package is used, and no device settings change.
"""
import argparse
import errno
import json
from pathlib import Path
import secrets
import subprocess
import time

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--adb', required=True)
parser.add_argument('--serial', required=True)
parser.add_argument('--process', choices=['main', 'worker'], required=True)
parser.add_argument('--agent', type=Path, required=True)
parser.add_argument('--output', type=Path, required=True)
args = parser.parse_args()
package = 'crypto.crab.app.purl'
process = package + (':i2p_prepare' if args.process == 'worker' else '')
base = [args.adb, '-s', args.serial]

def adb(*command, data=None, check=True):
    return subprocess.run(base + list(command), input=data, capture_output=True,
                          timeout=20, check=check)

def owned(*command):
    return adb('shell', 'run-as', package, *command).stdout

pid_text = adb('shell', 'pidof', process).stdout.decode().strip()
assert pid_text.isdecimal(), 'Exactly one original pURL process required'
pid = int(pid_text)
assert owned('cat', f'/proc/{pid}/cmdline').split(b'\0')[0] == process.encode()
before = owned('cat', f'/proc/{pid}/stat')
ticks = before.rsplit(b')', 1)[1].split()[19]
status = owned('cat', f'/proc/{pid}/status').decode()
uid = next(line.split()[1] for line in status.splitlines() if line.startswith('Uid:'))
nonce = secrets.token_hex(16)
agent = 'code_cache/purl_i2p_guard_probe.so'
receipt = f'code_cache/i2p-guard-{nonce}.txt'
args.output.mkdir(parents=True, exist_ok=True)
(args.output / 'before.json').write_text(json.dumps({'pid': pid, 'start_ticks': int(ticks), 'uid': int(uid), 'process': process}) + '\n')
try:
    # Fixed shell text only; binary agent data travels through stdin.
    adb('shell', 'run-as', package, 'sh', '-c',
        "'umask 077; cat > code_cache/purl_i2p_guard_probe.so'", data=args.agent.read_bytes())
    owned('chmod', '700', agent)
    attached = adb('shell', 'am', 'attach-agent', str(pid),
                   '/data/user/0/' + package + '/' + agent + '=' + nonce)
    (args.output / 'attach.txt').write_bytes(attached.stdout + attached.stderr)
    deadline = time.monotonic() + 10
    result = None
    while time.monotonic() < deadline:
        read = adb('shell', 'run-as', package, 'cat', receipt, check=False)
        if read.returncode == 0 and read.stdout.endswith(b'\n') and b'thread_clone=' in read.stdout:
            result = read.stdout
            break
        time.sleep(.1)
    assert result is not None, 'No complete bounded native receipt'
    assert len(result) <= 768
    (args.output / 'receipt.txt').write_bytes(result)
    fields = dict(line.split('=', 1) for line in result.decode('ascii').splitlines())
    assert len(fields) == 14 and fields['nonce'] == nonce
    assert fields['process'] == process and fields['pid'] == str(pid) and fields['uid'] == uid
    after = owned('cat', f'/proc/{pid}/stat')
    assert after.rsplit(b')', 1)[1].split()[19] == ticks, 'Original incarnation must remain alive'
    assert fields['thread'] == '0', 'Ordinary native thread creation must work'
    if args.process == 'worker':
        assert fields['no_new_privs'] == '1' and fields['seccomp'] == '2'
        for key in ['clone', 'exec', 'thread_clone']:
            assert fields[key] == str(-errno.EPERM), (key, fields[key])
        for key in ['fork', 'vfork']:
            assert fields[key] in [str(-errno.EPERM), '-2000'], (key, fields[key])
        assert fields['clone3'] in ['-2002', '-2000'], 'clone3 baseline is isolated in the main control child'
        assert fields['execat'] == '-2002', 'Only the baseline child probes execveat'
    else:
        assert fields['clone'] == fields['thread_clone'] == '1', 'Main control must actually reap both children'
        assert fields['exec'] == str(-errno.ENOENT)
    (args.output / 'identity.json').write_text(json.dumps({
        'process': process, 'pid': pid, 'uid': int(uid), 'start_ticks': int(ticks),
        'serial': args.serial, 'result': 'PASS',
        'clone3_scope': 'observed only; Android baseline may already refuse'}, indent=2) + '\n')
    print('PASS:', args.process, 'original-incarnation syscall control')
finally:
    owned('rm', '-f', receipt, agent)
