"""Offline checks for S5 orchestration. No device, process or live peer."""
import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

SCRIPT = Path(__file__).resolve().parents[1] / 's5-live-transfer.py'
sys.path.insert(0, str(SCRIPT.parent))
spec = importlib.util.spec_from_file_location('s5', SCRIPT)
s5 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(s5)


def receipt(cls, method):
    block = (f'INSTRUMENTATION_STATUS: class={cls}\nINSTRUMENTATION_STATUS: numtests=1\n'
             f'INSTRUMENTATION_STATUS: test={method}\nINSTRUMENTATION_STATUS_CODE: ')
    return block + '1\n' + block + '0\nOK (1 test)\nINSTRUMENTATION_CODE: -1\n'


class S5Test(unittest.TestCase):
    def test_retry_cannot_satisfy_full_profile(self):
        full = 'direct128ColdReopenAndResend'
        retry = full + 'Only'
        for method, other in [(full, retry), (retry, full)]:
            raw = receipt(s5.TEST_CLASS, method)
            s5.verify_instrument_output(raw, method)
            with self.assertRaises(ValueError):
                s5.verify_instrument_output(raw, other)
            with self.assertRaises(ValueError):
                s5.verify_instrument_output(raw, method, s5.TEST_CLASS[:-1])

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.out = self.root / 'out'
        self.events = []
        self.failure = None
        self.windows = {16 << 20: 350, (16 << 20) + 1: 2400, 128 << 20: 2400, 0: None}
        self.argv = ['s5', '--output', str(self.out), '--adb', 'adb', '--serial', 'guest']
        for name in ('app-apk', 'test-apk', 'peer'):
            (self.root / name).touch()
            self.argv.extend(['--' + name, str(self.root / name)])

    def run_command(self, cmd, **kwargs):
        if cmd == [str(self.root / 'peer')]:
            self.assertEqual('1', kwargs['env']['PURL_S5_REQUIRE_SIZE'])
            req = json.loads(kwargs['input'])
            size = req['Size']
            self.assertEqual({'Mode': 'receive-window', 'Kind': 'opaque', 'Size': size}, req)
            self.events.append(size)
            if self.windows[size] is None:
                return subprocess.CompletedProcess(cmd, 1, '{"done":true,"error":"synthetic peer failed"}', '')
            return subprocess.CompletedProcess(cmd, 0, json.dumps({'size': size, 'seconds': self.windows[size]}), '')
        if cmd[0] == sys.executable:
            directory = Path(cmd[4])
            self.assertTrue(directory.is_dir())
            self.assertEqual(cmd[1:], [str(SCRIPT.with_name('emulator-health.py')), 'adb', 'guest',
                                      str(directory), '--require-home'])
            self.assertTrue(kwargs['check'])
            self.events.append(directory.name)
            if self.failure == directory.name:
                raise subprocess.CalledProcessError(1, cmd)
        elif cmd[3] == 'install':
            self.events.append(Path(cmd[-1]).name)
        elif 'instrument' in cmd:
            cls, method = cmd[cmd.index('class') + 1].split('#')
            self.events.append(method)
            output = receipt(cls, method)
            return subprocess.CompletedProcess(cmd, 0, output, '')
        else:
            self.assertEqual(cmd[3:6], ['shell', 'am', 'force-stop'])
            if cmd[-1] == s5.PACKAGE:
                self.events.append('stop')
        return subprocess.CompletedProcess(cmd, 0, 'Success', '')

    def invoke(self, profile):
        if profile == 'direct-128-to-64':
            (self.root / 'second').touch()
            self.argv.extend(['--second-app-apk', str(self.root / 'second')])
        with patch.object(sys, 'argv', self.argv + ['--profile', profile]), \
                patch.object(subprocess, 'run', side_effect=self.run_command), \
                patch.object(subprocess, 'Popen') as launch:
            self.launch = launch
            launch.return_value.poll.return_value = None
            self.assertEqual(0, s5.main())
            self.assertEqual('1', launch.call_args.kwargs['env']['PURL_S5_REQUIRE_SIZE'])
            launch.return_value.send_signal.assert_called_once()

    def test_exact_retry_cold_reopen(self):
        self.invoke('direct-128-retry')
        self.assertEqual(self.events, [*self.windows, 'stop', 'first-before-install', 'app-apk',
                                      'test-apk', 'stop', 'first-after-install', 'a13Select128', 'stop',
                                      'direct128ReceiveReviewKeepOnly', 'stop', 'direct128ColdReopenAndResendOnly'])
        source = (SCRIPT.parents[1] / 'app/src/androidTest/java/crypto/crab/app/purl/ui/web/S5LiveTransferDeviceTest.java').read_text()
        self.assertIn('live.peer("receive", "opaque", expectedSize, code)', source)
        for method in json.loads((self.out / 'summary.json').read_text())['steps']:
            self.assertIn(f'public void {method}()', source)

    def test_full_second_install_keeps_boundaries(self):
        self.invoke('direct-128-to-64')
        self.assertNotIn('a13Select128', self.events)
        self.assertEqual(self.events[-7:], ['direct128ReceiveReviewKeepAndBoundaries', 'stop',
                                          'second-before-install', 'second', 'stop',
                                          'second-after-install', 'direct128ColdReopenAndResend'])

    def test_second_check_failure_stops_bridge(self):
        self.failure = 'second-after-install'
        with self.assertRaises(subprocess.CalledProcessError):
            self.invoke('direct-128-to-64')
        self.launch.return_value.send_signal.assert_called_once()
        self.assertEqual(self.events[-1], self.failure)
        self.assertFalse((self.out / 'summary.json').exists())

    def test_unhealthy_before_install(self):
        self.failure = 'first-before-install'
        with self.assertRaises(subprocess.CalledProcessError):
            self.invoke('direct-128-retry')
        self.launch.assert_not_called()
        self.assertNotIn('app-apk', self.events)

    def test_wrong_window_and_zero_acceptance_fail_before_adb(self):
        for size in (128 << 20, 0):
            with self.subTest(size=size):
                self.out = self.root / str(size)
                self.argv[2] = str(self.out)
                with patch.dict(self.windows, {size: 350}), self.assertRaises(RuntimeError):
                    self.invoke('direct-128-retry')
                self.launch.assert_not_called()
                self.assertNotIn('stop', self.events)


if __name__ == '__main__':
    unittest.main()
