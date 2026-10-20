#!/usr/bin/env python3
"""Bounded owned numeric-TCP control for the disposable DNS-only VPN trial."""
import json
from pathlib import Path
import re
import signal
import socket
import sys
import time

CONTROL_WINDOW_SECONDS = 180
# Same finite wall as the existing DNS connected-test invocation. Startup does
# not consume the control window, and neither window resets on later exchanges.
ABSOLUTE_WINDOW_SECONDS = 20 * 60


def run(destination, nonce):
    if not re.fullmatch(r'[0-9a-f]{32}', nonce):
        raise ValueError('Exact trial nonce required')
    stopping = False

    def stop(_signal, _frame):
        nonlocal stopping
        stopping = True

    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)
    expected = ('p053-' + nonce + '\n').encode('ascii')
    accepted = 0
    first_authenticated = None
    reason = None
    with socket.socket() as listener:
        listener.bind(('127.0.0.1', 0))
        listener.listen(1)
        listener.settimeout(.2)
        started = time.monotonic()
        absolute_until = started + ABSOLUTE_WINDOW_SECONDS

        def expired(now):
            if now >= absolute_until:
                return 'absolute_deadline'
            if first_authenticated is not None and now >= first_authenticated + CONTROL_WINDOW_SECONDS:
                return 'control_deadline'
            return None

        destination.write_text(json.dumps({'port': listener.getsockname()[1]}) + '\n')
        while not stopping:
            reason = expired(time.monotonic())
            if reason is not None:
                break
            try:
                connection, _ = listener.accept()
            except TimeoutError:
                continue
            with connection:
                accepted += 1
                if accepted > 4:
                    raise RuntimeError('TCP control attempt bound')
                reason = expired(time.monotonic())
                if reason is not None:
                    break
                connection.settimeout(2)
                data = b''
                while len(data) < len(expected):
                    part = connection.recv(len(expected) - len(data))
                    if not part:
                        raise RuntimeError('Incomplete owned TCP control')
                    data += part
                if data != expected:
                    raise RuntimeError('Unexpected TCP control')
                now = time.monotonic()
                reason = expired(now)
                if reason is not None:
                    break
                if first_authenticated is None:
                    first_authenticated = now
                connection.sendall(expected)
                print(json.dumps({'event': 'echo', 'attempt': accepted}), flush=True)
    if reason is None:
        reason = 'stopped'
    print(json.dumps({'event': 'retired', 'listener_closed': listener.fileno() == -1,
                      'accepted': accepted, 'stopped': stopping, 'reason': reason}), flush=True)
    return 0 if reason == 'stopped' else 1


if __name__ == '__main__':
    sys.exit(run(Path(sys.argv[1]), sys.argv[2]))
