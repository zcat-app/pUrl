#!/usr/bin/env python3
"""Filter an owned emulator's strace pipe before storing synthetic DNS receipts.

This observes successful host UDP sends, not guest UID attribution or every DNS
mechanism. Missing questions require positive controls and never prove containment.
No unrelated syscall payload is persisted. Input, lines, pending calls and output
are bounded; invalid/incomplete observation is explicit in the terminal receipt.
"""
import hashlib
import json
from pathlib import Path
import re
import struct
import sys

HOST = re.compile(r"purl-i2p-[a-z0-9-]+\.(?:example\.com|p046\.i2p|[a-z2-7]{56}\.onion)\Z")
PREFIX = re.compile(r"^(\d+)\s+(\d+\.\d+)\s+(.*)$")
BUFFER = re.compile(r'"((?:\\x[0-9a-f]{2})+)"')


def question(data):
    if len(data) < 17:
        return None
    _, flags, count, answers, authority, extra = struct.unpack('!6H', data[:12])
    if flags & 0xf800 or count != 1 or answers or authority or extra > 1:
        return None
    labels, pos = [], 12
    while pos < len(data):
        size = data[pos]
        pos += 1
        if size == 0:
            break
        if size > 63 or pos + size > len(data):
            return None
        try:
            labels.append(data[pos:pos + size].decode('ascii').lower())
        except UnicodeDecodeError:
            return None
        pos += size
    if pos + 4 > len(data):
        return None
    host = '.'.join(labels)
    kind, klass = struct.unpack('!2H', data[pos:pos + 4])
    if not HOST.fullmatch(host) or klass != 1 or kind not in (1, 28):
        return None
    return host, kind


def observe(stream, destination):
    pending, records = {}, 0
    total, lines, faults = 0, 0, []
    with destination.open('x') as output:
        while True:
            raw = stream.readline(65537)
            if not raw:
                break
            total += len(raw)
            lines += 1
            if len(raw) > 65536 or total > 256 * 1024 * 1024:
                faults.append('input bound exceeded')
                break
            match = PREFIX.match(raw.decode('ascii', errors='replace').strip())
            if not match:
                continue
            pid, timestamp, body = match.groups()
            if body.endswith('<unfinished ...>'):
                if len(pending) >= 4096:
                    faults.append('pending bound exceeded')
                    break
                pending[pid] = timestamp, body[:-len('<unfinished ...>')]
                continue
            if body.startswith('<... '):
                previous = pending.pop(pid, None)
                if previous is None:
                    continue
                timestamp, first = previous
                body = first + body.split('resumed>', 1)[-1]
            result = re.search(r'\)\s+=\s+([0-9]+)\Z', body)
            if not result or not body.startswith(('sendto(', 'sendmsg(')):
                continue
            # Require an explicit DNS destination. Connected UDP without an
            # explicit sockaddr is not admitted by this observer.
            if 'sin_port=htons(53)' not in body and 'sin6_port=htons(53)' not in body:
                continue
            for encoded in BUFFER.findall(body):
                data = bytes.fromhex(encoded.replace('\\x', ''))
                value = question(data)
                if value is None or int(result[1]) != len(data):
                    continue
                records += 1
                if records > 256:
                    faults.append('receipt bound exceeded')
                    break
                host, kind = value
                output.write(json.dumps(dict(pid=int(pid), timestamp=float(timestamp), syscall=body.split('(', 1)[0],
                    host=host, qtype=kind, sent_bytes=len(data),
                    payload_sha256=hashlib.sha256(data).hexdigest())) + '\n')
                output.flush()
            if faults:
                break
    health = dict(eof=not faults, faults=faults, input_bytes=total, lines=lines,
                  records=records, pending_at_eof=len(pending),
                  scope='owned emulator descendants; successful explicit UDP53 sends only')
    destination.with_suffix('.health.json').write_text(json.dumps(health, indent=2) + '\n')
    return 1 if faults else 0


if __name__ == '__main__':
    sys.exit(observe(sys.stdin.buffer, Path(sys.argv[1])))
