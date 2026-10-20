#!/usr/bin/env python3
"""Actual owned loopback sockets with a controlled clock; no emulator or benchmark."""
import contextlib
import importlib.util
import io
import json
import os
from pathlib import Path
import signal
import socket
import tempfile
import threading
import time
import types
import unittest

SOURCE = Path(__file__).resolve().parents[1] / 'dns-vpn-peer.py'
NONCE = 'a' * 32
PAYLOAD = ('p053-' + NONCE + '\n').encode('ascii')


class Clock:
    def __init__(self):
        self.lock = threading.Lock(); self.value = 0; self.calls = 0; self.polling = threading.Event()

    def __call__(self):
        with self.lock:
            self.calls += 1
            if self.calls >= 2: self.polling.set()
            return self.value

    def set(self, value):
        with self.lock: self.value = value


class PeerClockTest(unittest.TestCase):
    def run_peer(self, steps, allow_last_refusal=False):
        spec = importlib.util.spec_from_file_location('peer_under_test', SOURCE)
        module = importlib.util.module_from_spec(spec); spec.loader.exec_module(module)
        clock = Clock(); module.time = types.SimpleNamespace(monotonic=clock)
        output = io.StringIO(); received, client_errors = [], []
        old = {kind: signal.getsignal(kind) for kind in (signal.SIGTERM, signal.SIGINT)}
        with tempfile.TemporaryDirectory() as directory:
            port_file = Path(directory) / 'port.json'

            def client():
                try:
                    end = time.monotonic() + 3
                    while not port_file.exists() and time.monotonic() < end: time.sleep(.005)
                    self.assertTrue(port_file.exists(), 'Original listener ready')
                    self.assertTrue(clock.polling.wait(3), 'Original deadline initialized before virtual startup delay')
                    port = json.loads(port_file.read_text())['port']
                    for index, (at, payload) in enumerate(steps):
                        clock.set(at)
                        try:
                            with socket.create_connection(('127.0.0.1', port), timeout=2) as connection:
                                connection.settimeout(2); connection.sendall(payload)
                                data = b''
                                while len(data) < len(PAYLOAD):
                                    part = connection.recv(len(PAYLOAD) - len(data))
                                    if not part: break
                                    data += part
                                received.append(data)
                        except (ConnectionRefusedError, ConnectionResetError):
                            if not allow_last_refusal or index != len(steps) - 1: raise
                            received.append(b'')
                except BaseException as error: client_errors.append(repr(error))
                finally:
                    # The original handler remains installed until this thread joins.
                    if port_file.exists(): os.kill(os.getpid(), signal.SIGTERM)

            thread = threading.Thread(target=client, name='owned-peer-client', daemon=True)
            thread.start(); result = error = None
            try:
                with contextlib.redirect_stdout(output):
                    try: result = module.run(port_file, NONCE)
                    except BaseException as failure: error = failure
            finally:
                thread.join(5)
                for kind, handler in old.items(): signal.signal(kind, handler)
            self.assertFalse(thread.is_alive(), 'Original test client retired')
            self.assertFalse(client_errors, (client_errors, repr(error)))
            events = [json.loads(line) for line in output.getvalue().splitlines()]
            if port_file.exists():
                port = json.loads(port_file.read_text())['port']
                with self.assertRaises(OSError): socket.create_connection(('127.0.0.1', port), timeout=.2)
            return result, error, received, events

    def test_long_instrumentation_startup_does_not_expire_the_control_window(self):
        result, error, received, events = self.run_peer([(181, PAYLOAD), (190, PAYLOAD), (210, PAYLOAD)])
        self.assertIsNone(error); self.assertEqual(0, result)
        self.assertEqual([PAYLOAD] * 3, received)
        self.assertEqual(['echo', 'echo', 'echo', 'retired'], [value['event'] for value in events])
        self.assertTrue(events[-1]['listener_closed']); self.assertTrue(events[-1]['stopped'])

    def test_authenticated_activity_never_resets_the_original_control_wall(self):
        result, error, received, events = self.run_peer([(10, PAYLOAD), (100, PAYLOAD), (191, PAYLOAD)], True)
        self.assertIsNone(error); self.assertEqual(1, result)
        self.assertEqual([PAYLOAD, PAYLOAD, b''], received)
        self.assertEqual('control_deadline', events[-1]['reason']); self.assertTrue(events[-1]['listener_closed'])

    def test_absolute_wall_does_not_add_another_control_window(self):
        result, error, received, events = self.run_peer([(1190, PAYLOAD), (1201, PAYLOAD)], True)
        self.assertIsNone(error); self.assertEqual(1, result)
        self.assertEqual([PAYLOAD, b''], received)
        self.assertEqual('absolute_deadline', events[-1]['reason']); self.assertTrue(events[-1]['listener_closed'])

    def test_invalid_exchange_never_authenticates_or_echoes(self):
        result, error, received, events = self.run_peer([(181, b'X' + PAYLOAD[1:])])
        self.assertIsNone(result); self.assertIsInstance(error, RuntimeError)
        self.assertEqual([b''], received); self.assertEqual([], events)

    def test_later_activity_cannot_exceed_four_control_attempts(self):
        result, error, received, events = self.run_peer([(at, PAYLOAD) for at in range(1, 6)], True)
        self.assertIsNone(result); self.assertIsInstance(error, RuntimeError)
        self.assertEqual([PAYLOAD] * 4 + [b''], received)
        self.assertEqual(['echo'] * 4, [value['event'] for value in events])

    def test_invalid_nonce_refuses_before_creating_a_listener(self):
        spec = importlib.util.spec_from_file_location('peer_invalid', SOURCE)
        module = importlib.util.module_from_spec(spec); spec.loader.exec_module(module)
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'port.json'
            with self.assertRaises(ValueError): module.run(path, 'not-a-nonce')
            self.assertFalse(path.exists())


if __name__ == '__main__':
    unittest.main()
