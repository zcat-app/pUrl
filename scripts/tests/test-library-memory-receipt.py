#!/usr/bin/env python3
"""Host controls for diagnostic ready-file admission; never an actual JDI/device proof."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).resolve().parents[1] / 'library-memory-receipt.py'
NONCE = 'a' * 32
PACKAGE = 'crypto.crab.app.purl'


class ReadyFileTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.record = dict(phase='ready', nonce=NONCE, pid=500, uid=12345, ticks=333, mainPid=501,
                           sdk=30, abi='x86_64', process64=True, pageSize=4096, hardware='ranchu',
                           directory='/data/user/0/' + PACKAGE + '/cache/p053-memory-receipt-' + NONCE)
        self.adb = self.root / 'adb'
        self.adb.write_text('''#!/usr/bin/env python3
import json,os,sys
from pathlib import Path
root=Path(os.environ['RECEIPT_FIXTURE_ROOT']);a=sys.argv[3:]
with (root/'calls').open('a') as f:f.write(json.dumps(a)+'\\n')
if a[:3]==['shell','run-as','crypto.crab.app.purl']:
 p=root/'polls';n=int(p.read_text())+1 if p.exists() else 1;p.write_text(str(n))
 mode=os.environ.get('RECEIPT_FIXTURE_MODE','')
 if mode=='startup' and n==1:print('run-as: unknown package: crypto.crab.app.purl',file=sys.stderr);sys.exit(1)
 if mode=='startup' and n==2:print('cat: '+a[-1]+': No such file or directory',file=sys.stderr);sys.exit(1)
 if mode=='not-debuggable':print('run-as: package not debuggable: crypto.crab.app.purl',file=sys.stderr);sys.exit(1)
 sys.stdout.write((root/'ready.json').read_text())
elif a[0]=='exec-out':
 path=a[-1]
 if path.endswith('/cmdline'):sys.stdout.buffer.write(b'crypto.crab.app.purl:owned_content\\0')
 elif path.endswith('/status'):print('Uid: 12345 12345 12345 12345')
 elif path.endswith('/stat'):print('500 (owned) '+' '.join(['S']+['0']*18+['333']+['0']*5))
 else:sys.exit(3)
elif a==['forward','tcp:0','jdwp:500']:print('40000')
elif a==['forward','--remove','tcp:40000']:(root/'forward-removed').touch()
else:sys.exit(4)
''')
        self.adb.chmod(0o755)
        self.java = self.root / 'java'
        self.java.write_text('''#!/usr/bin/env python3
import json,sys
from pathlib import Path
index=next(i for i,a in enumerate(sys.argv) if a.endswith('LibraryMemoryReceipt.java'))
a=sys.argv[index+1:];assert len(a)==9
out=Path(a[8]);(out/'jdi-result.json').write_text(json.dumps(dict(nonce=a[6],originalAllocationHeld=True,workerResumed=True,jdwpDisposed=True)))
''')
        self.java.chmod(0o755)

    def tearDown(self):
        self.temp.cleanup()

    def run_case(self, mode=''):
        (self.root / 'ready.json').write_text(json.dumps(self.record))
        return subprocess.run(['python3', str(SCRIPT), '--adb', str(self.adb), '--serial', 'emulator-5556',
                               '--java', str(self.java), '--nonce', NONCE, '--output', str(self.root / 'output')],
                              env=dict(os.environ, RECEIPT_FIXTURE_ROOT=str(self.root), RECEIPT_FIXTURE_MODE=mode),
                              capture_output=True, text=True, timeout=10)

    def forwarded(self):
        return any(json.loads(s)[:2] == ['forward', 'tcp:0'] for s in (self.root / 'calls').read_text().splitlines())

    def test_exact_record_and_original_identity_admit_and_remove_forward(self):
        result = self.run_case()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue(self.forwarded())
        first = json.loads((self.root / 'calls').read_text().splitlines()[0])
        self.assertEqual(['shell','run-as',PACKAGE,'cat'], first[:4])
        self.assertTrue((self.root / 'forward-removed').exists())
        self.assertTrue(json.loads((self.root / 'output/observer-result.json').read_text())['forward_removed'])

    def test_only_unknown_package_or_missing_record_waits_before_admission(self):
        result = self.run_case('startup')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual('3', (self.root / 'polls').read_text())
        self.assertTrue((self.root / 'forward-removed').exists())

    def test_wrong_nonce_refuses_before_forward(self):
        self.record['nonce'] = 'b' * 32
        self.assertNotEqual(0, self.run_case().returncode)
        self.assertFalse(self.forwarded())

    def test_foreign_directory_refuses_before_forward(self):
        self.record['directory'] = '/data/user/0/' + PACKAGE + '/cache/foreign'
        self.assertNotEqual(0, self.run_case().returncode)
        self.assertFalse(self.forwarded())

    def test_non_debuggable_is_refusal_not_a_startup_wait(self):
        self.assertNotEqual(0, self.run_case('not-debuggable').returncode)
        self.assertEqual('1', (self.root / 'polls').read_text())
        self.assertFalse(self.forwarded())

    def test_unknown_record_field_refuses_before_forward(self):
        self.record['unexpected'] = 'foreign'
        self.assertNotEqual(0, self.run_case().returncode)
        self.assertFalse(self.forwarded())

    def test_changed_original_uid_refuses_before_forward(self):
        self.record['uid'] = 12346
        self.assertNotEqual(0, self.run_case().returncode)
        self.assertFalse(self.forwarded())


if __name__ == '__main__':
    unittest.main()
