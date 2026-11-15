#!/usr/bin/env python3
"""Synthetic interoperability counterpart using the unmodified Python CLI.

Codes travel only through private pipes, never argv or retained logs. A process
exit receipt is reported instead of inventing the Go fixture's socket counters.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import signal
import struct
import subprocess
import sys
import tempfile
import threading

p = argparse.ArgumentParser()
p.add_argument('--cli', required=True)
a = p.parse_args()
request = json.load(sys.stdin)
assert request['Mode'] in ('send', 'receive')
# Fixture generation is independently bounded; this is not the product file limit.
assert 0 <= request.get('Size', 0) <= 256*1024*1024
child = None

def terminate(*_):
    if child is not None and child.poll() is None:
        child.terminate()
        try:
            child.wait(timeout=10)
        except subprocess.TimeoutExpired:
            child.kill()
            child.wait(timeout=10)
    raise SystemExit(1)

signal.signal(signal.SIGTERM, terminate)
signal.signal(signal.SIGINT, terminate)

def emit(value):
    print(json.dumps(value), flush=True)

def digest(path):
    h = hashlib.sha256()
    length = 0
    with path.open('rb') as source:
        for block in iter(lambda: source.read(32768), b''):
            h.update(block)
            length += len(block)
    return length, h.hexdigest()

with tempfile.TemporaryDirectory(prefix='p060-independent-peer-') as directory:
    source = Path(directory)/'synthetic.bin'
    output = Path(directory)/'received.bin'
    if request['Mode'] == 'send':
        with source.open('wb') as f:
            kind = request.get('Kind', 'opaque')
            if kind == 'malformed':
                f.write(b'PURLPOSTmalformed')
            elif kind == 'post':
                text = b'complete received text'
                f.write(b'PURLPOST'+struct.pack('>4H3I', 1, 0, 1, 0, 0, 0, 0)
                        +b'\x01\0\0\0'+struct.pack('>I', len(text))+text)
            elif kind == 'opaque':
                length = request['Size']
                block = bytes((i*31+7) & 255 for i in range(32768))
                for offset in range(0, length, len(block)):
                    f.write(block[:min(len(block), length-offset)])
            else:
                raise ValueError('unsupported synthetic fixture')
        expected = digest(source)
    common = [a.cli, '--relay-url', 'wss://relay.magic-wormhole.io/v1',
              '--transit-helper', 'tcp:transit.magic-wormhole.io:4001']
    if request['Mode'] == 'send':
        command = common+['send', '--code-length', '6', '--no-listen', '--no-qr', '--hide-progress', str(source)]
    else:
        command = common+['receive', '--no-listen', '--hide-progress', '--accept-file', '--output-file', str(output)]
    version = subprocess.check_output([a.cli, '--version'], text=True).strip()
    assert version == 'magic-wormhole 0.24.0', 'unverified external client version'
    child = subprocess.Popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                             stderr=subprocess.STDOUT, text=True,
                             env=dict(os.environ, PYTHONUNBUFFERED='1'))
    if request['Mode'] == 'receive':
        code = request['Code']
        assert re.fullmatch(r'[1-9][0-9]*(?:-[a-z]+){6}', code)
        child.stdin.write(code+'\n')
        child.stdin.flush()
    child.stdin.close()
    code_seen = threading.Event()

    def observe():
        for line in child.stdout:
            match = re.search(r'Wormhole code is: ([1-9][0-9]*(?:-[a-z]+){6})\b', line)
            if request['Mode'] == 'send' and match and not code_seen.is_set():
                code_seen.set()
                emit({'code': match.group(1)})
        child.stdout.close()

    observer = threading.Thread(target=observe)
    observer.start()
    try:
        exit_code = child.wait(timeout=7200)
        observer.join(timeout=10)
        assert not observer.is_alive(), 'external output actor retained'
        length, sha = expected if request['Mode'] == 'send' else digest(output) if output.is_file() else (0, '')
        emit({'done': True, 'ack': exit_code == 0, 'length': length, 'sha256': sha,
              'independent_peer': version, 'process_exited': child.poll() is not None,
              'exit_code': exit_code, 'code_allocated': code_seen.is_set()})
    finally:
        if child.poll() is None:
            child.terminate()
            child.wait(timeout=10)
        observer.join(timeout=10)
