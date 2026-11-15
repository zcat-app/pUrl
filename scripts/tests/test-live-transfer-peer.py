#!/usr/bin/env python3
"""Black-box test-only IPC ordering. Fake ADB/peer, no network or Android claim."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest

ROOT = Path(__file__).resolve().parents[2]
RUN = 'a' * 32
NONCE = 'b' * 32
CODE = '1-alpha-bravo-charlie-delta-echo-foxtrot'


class PeerDeliveryTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='live-peer-ipc-', dir=ROOT / '.scratch')
        self.root = Path(self.temp.name)
        (self.root / 'cache').mkdir()
        self.adb = self.root / 'adb'
        self.adb.write_text('#!' + sys.executable + '\n' + r'''
import json,os,shlex,sys
from pathlib import Path
root=Path(os.environ['PURL_PEER_IPC_FIXTURE'])
parts=shlex.split(sys.argv[-1]);assert parts[:2]==['run-as','crypto.crab.app.purl']
args=parts[2:];op=args[0]
def cache(name):
 p=root/name;assert p.parent==root/'cache';return p
if op=='cat':
 p=cache(args[1])
 if not p.exists():
  (root/'idle-request-observed').write_text('observed')
  sys.exit(1)
 sys.stdout.buffer.write(p.read_bytes())
elif op=='rm':cache(args[1]).unlink(missing_ok=True)
elif op=='dd':
 target=next(x[3:] for x in args if x.startswith('of='));data=sys.stdin.buffer.read()
 value=json.loads(data)
 if value.get('done'):(root/'terminal-publish-attempt').write_text('observed')
 cache(target).write_bytes(data)
elif op=='sh':
 # The implementation's fixed presence query; no arbitrary shell is executed.
 assert args[1]=='-c' and 'cache/live-response-' in args[2]
 import re
 names=re.findall(r'cache/live-response-[a-f0-9]{32}',args[2]);assert len(names)==1
 if (root/'presence-failure').exists():sys.exit(9)
 if (root/'presence-unknown').exists():print('unknown');sys.exit(0)
 present=cache(names[0]).exists()
 if present:(root/'consumption-wait-observed').write_text('observed')
 print('present' if present else 'absent')
else:raise AssertionError('Unexpected fake ADB operation: '+op)
''')
        self.adb.chmod(0o700)
        self.peer = self.root / 'peer'
        self.response = self.root / 'cache' / ('live-response-' + NONCE)
        self.process = None

    def tearDown(self):
        if self.process is not None and self.process.poll() is None:
            self.process.terminate()
            self.process.communicate(timeout=5)
        self.temp.cleanup()

    def start(self, code=True, hold=False, exit_status=None):
        body = "import json,sys,os,time\nfrom pathlib import Path\njson.load(sys.stdin)\n"
        body += "Path(os.environ['PURL_PEER_IPC_FIXTURE']+'/peer-pid').write_text(str(os.getpid()))\n"
        if code:
            body += 'print(json.dumps({"code":' + repr(CODE) + '}),flush=True)\n'
        if hold:
            body += 'time.sleep(30)\n'
        if exit_status is not None:
            body += 'sys.exit(' + str(exit_status) + ')\n'
        body += 'print(json.dumps({"done":True,"ack":False,"setup_failure_kind":"fixture_terminal"}),flush=True)\n'
        self.peer.write_text('#!' + sys.executable + '\n' + body)
        self.peer.chmod(0o700)
        request = dict(nonce=NONCE, Mode='send', Kind='opaque', Size=1, Code='')
        (self.root / 'cache' / ('live-request-' + RUN)).write_text(json.dumps(request))
        env = os.environ.copy()
        env['PURL_PEER_IPC_FIXTURE'] = str(self.root)
        self.process = subprocess.Popen([sys.executable, str(ROOT / 'scripts/live-transfer-peer.py'),
            '--nonce', RUN, '--adb', str(self.adb), '--serial', 'fake-only', '--peer', str(self.peer),
            '--output', str(self.root / 'output')], env=env, stdout=subprocess.PIPE, stderr=subprocess.PIPE)

    def wait(self, condition):
        deadline = time.monotonic() + 5
        while not condition():
            if self.process.poll() is not None:
                self.fail('Original coordinator exited: ' + self.process.communicate()[1].decode())
            self.assertLess(time.monotonic(), deadline, 'Fixed fixture condition deadline')
            time.sleep(.01)

    def test_code_cannot_be_overwritten_before_original_consumer_deletes_it(self):
        self.start()
        self.wait(lambda: (self.root / 'consumption-wait-observed').exists()
                  or (self.root / 'terminal-publish-attempt').exists())
        self.assertFalse((self.root / 'terminal-publish-attempt').exists(),
                         'Terminal publication overwrote an unconsumed original code')
        self.assertEqual({'code': CODE}, json.loads(self.response.read_text()))
        self.response.unlink()  # The original app consumer acknowledges this exact nonce.
        self.wait(lambda: (self.root / 'terminal-publish-attempt').exists() and self.response.exists())
        self.assertEqual({'done': True, 'ack': False, 'setup_failure_kind': 'fixture_terminal'},
                         json.loads(self.response.read_text()))
        self.assertNotIn(CODE, ''.join(p.read_text() for p in (self.root / 'output').glob('*.json')))

    def assert_exit_without_receipt(self, status):
        self.start(exit_status=status)
        self.wait(lambda: (self.root / 'consumption-wait-observed').exists())
        self.assertEqual({'code': CODE}, json.loads(self.response.read_text()))
        self.response.unlink()
        self.wait(lambda: (self.root / 'idle-request-observed').exists())
        self.assertFalse((self.root / 'terminal-publish-attempt').exists(),
                         'Process exit fabricated a terminal transfer receipt')
        self.assertFalse(self.response.exists())
        self.assertFalse(list((self.root / 'output').glob('*.json')))

    def test_unsuccessful_exit_without_receipt_cannot_fabricate_terminal(self):
        self.assert_exit_without_receipt(7)

    def test_successful_exit_without_receipt_cannot_fabricate_terminal(self):
        self.assert_exit_without_receipt(0)

    def test_preallocation_terminal_is_published_without_fabricated_code(self):
        self.start(code=False)
        self.wait(lambda: self.response.exists())
        result = json.loads(self.response.read_text())
        self.assertTrue(result['done'])
        self.assertNotIn('code', result)
        self.assertEqual('fixture_terminal', result['setup_failure_kind'])

    def test_adb_failure_cannot_acknowledge_or_publish_terminal_over_code(self):
        (self.root / 'presence-failure').touch()
        self.start()
        self.wait(lambda: self.process.poll() is not None)
        self.assertNotEqual(0, self.process.returncode)
        self.assertFalse((self.root / 'terminal-publish-attempt').exists())
        self.assertEqual({'code': CODE}, json.loads(self.response.read_text()))
        self.assertNotIn(CODE, self.process.communicate()[1].decode())

    def test_cancellation_during_handoff_retires_original_peer(self):
        self.start(hold=True)
        self.wait(lambda: (self.root / 'consumption-wait-observed').exists())
        pid = int((self.root / 'peer-pid').read_text())
        original = Path('/proc') / str(pid)
        ticks = original.joinpath('stat').read_text().rsplit(')', 1)[1].split()[19]
        self.process.terminate()
        self.process.communicate(timeout=5)
        self.assertFalse(original.exists() and original.joinpath('stat').read_text().rsplit(')', 1)[1].split()[19] == ticks)
        self.assertFalse((self.root / 'terminal-publish-attempt').exists())

    def test_unknown_successful_adb_reply_cannot_acknowledge_code(self):
        (self.root / 'presence-unknown').touch()
        self.start()
        self.wait(lambda: self.process.poll() is not None)
        self.assertNotEqual(0, self.process.returncode)
        self.assertFalse((self.root / 'terminal-publish-attempt').exists())
        self.assertEqual({'code': CODE}, json.loads(self.response.read_text()))
        self.assertNotIn(CODE, self.process.communicate()[1].decode())


if __name__ == '__main__':
    unittest.main(verbosity=2)
