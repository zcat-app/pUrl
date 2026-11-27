#!/usr/bin/env python3
"""Exercise P-065 selection and result admission without launching an emulator."""

import io
import os
from pathlib import Path
import re
import runpy
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]
DEVICE = runpy.run_path(str(ROOT / 'scripts/p065-device.py'))


def report_for(class_name, methods):
    lines = []
    for method in methods:
        for code in (1, 0):
            lines.extend((f'INSTRUMENTATION_STATUS: class={class_name}', f'INSTRUMENTATION_STATUS: test={method}',
                          f'INSTRUMENTATION_STATUS: numtests={len(methods)}', f'INSTRUMENTATION_STATUS_CODE: {code}'))
    lines.extend((f'OK ({len(methods)} {"tests" if len(methods) != 1 else "test"})', 'INSTRUMENTATION_CODE: -1'))
    return '\n'.join(lines)


class SettingsDeviceProfilesTest(unittest.TestCase):
    def test_matrix_covers_each_cell_once(self):
        cases = []
        for stage in ('A', 'B'):
            lines = subprocess.check_output(['bash', ROOT / 'scripts/test-p065-matrix.sh', stage, '--list'], text=True).splitlines()
            if stage == 'A':
                self.assertEqual(['36 sharing-servers baseline', '36 screen-capture narrow1'], lines)
            cases.extend(lines)
        expected = {f'{sdk} {family} {case}' for sdk in ('30', '36') for family, profiles in (
            ('sharing-servers', DEVICE['SHARING_CASES']), ('screen-capture', DEVICE['CAPTURE_CASES'])) for case in profiles}
        self.assertEqual(expected, set(cases))
        self.assertEqual(len(expected), len(cases))

    def test_stage_b_resume_keeps_the_failed_cell_and_all_following_cells(self):
        command = ['bash', ROOT / 'scripts/test-p065-matrix.sh', 'B', '--list']
        env = {'PATH': os.environ['PATH']}
        full = subprocess.check_output(command, env=env, text=True).splitlines()
        cell = '30 sharing-servers large-landscape'
        resumed = subprocess.check_output(command, env=env | {'PURL_P065_RESUME_AT': cell.replace(' ', '/')},
                                          text=True).splitlines()
        self.assertEqual(full[full.index(cell):], resumed)
        invalid = subprocess.run(command, env=env | {'PURL_P065_RESUME_AT': '36/sharing-servers/baseline'},
                                 capture_output=True, text=True)
        self.assertEqual(2, invalid.returncode)
        self.assertEqual('', invalid.stdout)

    def test_method_ledger_matches_real_instrumentation_sources(self):
        select = DEVICE['select']
        expected = {}
        for family, cases in (('sharing-servers', (*DEVICE['SHARING_CASES'], 'talkback')), ('screen-capture', DEVICE['CAPTURE_CASES'])):
            for case in cases:
                _, args, selectors = select(family, case, '36')
                self.assertIn('36', args)
                for class_name, method in selectors:
                    names = expected.setdefault(class_name, set())
                    names.update((method,) if method else DEVICE['METHODS'][class_name])
        sources = ROOT / 'app/src/androidTest/java/crypto/crab/app/purl/utils'
        for class_name, methods in expected.items():
            source = (sources / f'{class_name}.java').read_text()
            self.assertIn('@IsolatedTorProbe', source)
            self.assertEqual(methods, set(re.findall(r'@Test\s+public void (\w+)\(', source)), class_name)

    def test_cross_family_unknown_and_wrong_sdk_are_refused(self):
        for args in (('sharing-servers', 'restart-true', '36'), ('screen-capture', 'baseline', '36'),
                     ('not-owned', 'narrow1', '36'), ('screen-capture', 'narrow1', '34'), ('sharing-servers', 'talkback', '30')):
            with self.subTest(args=args), self.assertRaises(ValueError):
                DEVICE['select'](*args)

    def test_runner_rejects_wrong_avd_and_external_instrumentation_filter(self):
        env = {'PATH': os.environ['PATH'], 'PURL_P065_CASE': 'baseline', 'PURL_P065_SDK': '36'}
        guards = (
            ({'PURL_TEST_AVD': 'Purl_Ux_API30'}, 'existing owned AVD'),
            ({'PURL_TEST_AVD': 'Purl_P066_Offline_API36',
              'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class': 'some.OtherTest'}, 'P-065 owns class'),
        )
        for changes, message in guards:
            with self.subTest(changes=changes):
                result = subprocess.run(['bash', ROOT / 'scripts/test-local.sh', '--sharing-servers'], cwd=ROOT,
                                        env=env | changes, capture_output=True, text=True, timeout=5)
                self.assertEqual(1, result.returncode)
                self.assertIn(message, result.stderr)
                self.assertNotIn('Phase 1', result.stdout)

    def test_only_an_exact_complete_run_writes_a_fresh_report(self):
        cases = ('first', 'second')
        class_name = 'exact.Only'
        valid = report_for(class_name, cases)
        invalid = (report_for(class_name, ('first', 'first')), report_for('other.Class', cases),
                   valid.replace('OK (2 tests)', ''), valid.replace('INSTRUMENTATION_CODE: -1', ''),
                   valid + '\nINSTRUMENTATION_RESULT: shortMsg=Process crashed.',
                   valid.replace('INSTRUMENTATION_STATUS: numtests=2', 'INSTRUMENTATION_STATUS: numtests=1', 1))
        with tempfile.TemporaryDirectory() as temp:
            report = Path(temp) / 'generated.xml'
            for raw in invalid:
                with self.subTest(raw=raw), self.assertRaises(ValueError):
                    DEVICE['verify_result'](raw, report, class_name, cases)
                self.assertFalse(report.exists())
            DEVICE['verify_result'](valid, report, class_name, cases)
            root = ET.parse(report).getroot()
            self.assertEqual([(class_name, method) for method in cases],
                             [(test.get('classname'), test.get('name')) for test in root])
            for code, count in ((-2, 'failures'), (-4, 'skipped')):
                raw = valid.replace('INSTRUMENTATION_STATUS_CODE: 0', f'INSTRUMENTATION_STATUS_CODE: {code}', 1)
                with self.subTest(code=code), self.assertRaises(ValueError):
                    DEVICE['verify_result'](raw, report, class_name, cases)
                self.assertEqual('1', ET.parse(report).getroot().get(count))

    def test_talkback_hardware_taps_require_exact_process_nonce_sequence_and_screen_bounds(self):
        package = 'crypto.crab.app.purl.sharingservers'
        nonce = 'a' * 32
        calls = []

        def call(*command, **_):
            calls.append(command)
            return '42' if command[:2] == ('shell', 'pidof') else 'OK'

        notify = DEVICE['collect_talkback_taps']
        receipt = io.StringIO()
        ignored = 'I/P065HardwareTap( 43): ' + 'b' * 32 + ' 1 10 20 2'
        line = f'I/P065HardwareTap( 42): {nonce} 1 10 20 2'
        axes = ((0, 32767), (0, 32767))
        self.assertEqual(1, notify([ignored, line], call, package, nonce, (80, 120), axes, receipt))
        hardware = [command for command in calls if command[:3] == ('emu', 'event', 'send')]
        self.assertEqual(4, len(hardware))
        self.assertTrue(all(command[-1] == 'EV_SYN:0:0' for command in hardware))
        self.assertIn('EV_ABS:ABS_MT_POSITION_X:4300', hardware[0])
        self.assertIn('EV_ABS:ABS_MT_POSITION_Y:5597', hardware[0])
        self.assertIn('EV_ABS:ABS_MT_TRACKING_ID:-1', hardware[-1])
        self.assertEqual('1 10 20 2 4300 5597\n', receipt.getvalue())
        calls.clear()
        self.assertEqual(0, notify([line.removesuffix('2') + '1'], call, package, nonce, (80, 120), axes, io.StringIO()))
        self.assertFalse(calls)
        for raw in (line.replace(' 42)', ' 43)'), line.replace(' 1 10', ' 2 10'), line.replace(' 10 ', ' 80 ')):
            calls.clear()
            with self.subTest(raw=raw), self.assertRaises(ValueError):
                notify([raw], call, package, nonce, (80, 120), axes, io.StringIO())
            self.assertFalse(any(command[:3] == ('emu', 'event', 'send') for command in calls))

    def test_talkback_touches_use_only_the_own_active_direct_touchscreen(self):
        dump = ('    Touch Input Mapper (mode - DIRECT):\n'
                '        DeviceType: TOUCH_SCREEN\n'
                '        X: min=0, max=32767, flat=0\n'
                '        Y: min=0, max=32767, flat=0\n'
                '      Viewport INTERNAL: displayId=0, uniqueId=local:1, port=0, orientation=0, '
                'logicalFrame=[0, 0, 80, 120], physicalFrame=[0, 0, 80, 120], deviceSize=[80, 120], isActive=[1]\n')
        axes = DEVICE['touchscreen_axes']
        self.assertEqual(((0, 32767), (0, 32767)), axes(dump, (80, 120)))
        for invalid in (dump + dump, dump.replace('orientation=0', 'orientation=1'),
                        dump.replace('DIRECT', 'DISABLED'), dump.replace('isActive=[1]', 'isActive=[0]')):
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                axes(invalid, (80, 120))

    def test_restart_keeps_one_fresh_install_and_force_stops_between_phases(self):
        package = 'crypto.crab.app.purl.screencapture'
        packages = set()
        settings = {'font_scale': '1.50', 'accelerometer_rotation': '1', 'user_rotation': '0'}
        original = settings.copy()
        events = []

        def adb(command, **_):
            self.assertEqual(['adb', '-s', 'emulator-5556'], command[:3])
            match command[3:]:
                case ['shell', 'getprop', key]:
                    return {'ro.build.version.sdk': '30', 'ro.product.cpu.abi': 'x86_64', 'ro.build.fingerprint': 'owned-fixture'}[key]
                case ['shell', 'pm', 'list', 'packages', '--user', '0', prefix]:
                    self.assertEqual(package, prefix)
                    return '\n'.join(f'package:{name}' for name in packages)
                case ['shell', 'settings', 'get', 'system', key]:
                    return settings[key]
                case ['shell', 'settings', 'put', 'system', key, value]:
                    settings[key] = str(float(value)) if key == 'font_scale' else value
                    return ''
                case ['shell', 'wm', kind]:
                    return {'size': 'Physical size: 720x1600', 'density': 'Physical density: 280'}[kind]
                case ['install', '-t', name]:
                    installed = package + ('.test' if Path(name).name == 'test.apk' else '')
                    self.assertNotIn(installed, packages)
                    packages.add(installed)
                    events.append(('install', installed))
                    return 'Performing Streamed Install\nSuccess'
                case ['shell', 'am', 'force-stop', stopped]:
                    events.append(('stop', stopped))
                    return ''
                case ['shell', 'ps', '-A', '-o', 'NAME']:
                    return 'NAME\ninit'
                case ['uninstall', removed]:
                    packages.remove(removed)
                    events.append(('uninstall', removed))
                    return 'Success'
                case ['logcat', *_]:
                    return ''
                case _:
                    self.fail(f'Unexpected ADB command: {command}')

        def instrument(command, stdout, **_):
            self.assertEqual({'crypto.crab.app.purl.screencapture', 'crypto.crab.app.purl.screencapture.test'}, packages)
            self.assertEqual(['shell', 'am', 'instrument', '-w', '-r'], command[3:8])
            self.assertIn('purlCapturePrevious', command)
            self.assertEqual('false', command[command.index('purlCapturePrevious') + 1])
            class_name, method = command[command.index('class') + 1].split('#')
            events.append(('run', method))
            stdout.write(report_for(class_name, (method,)))

        with tempfile.TemporaryDirectory() as temp, patch.object(subprocess, 'check_output', side_effect=adb), \
                patch.object(subprocess, 'run', side_effect=instrument):
            directory = Path(temp)
            DEVICE['run_device']('adb', 'emulator-5556', directory, 'screen-capture', 'restart-false', '30')
            self.assertEqual(3, len(list(directory.glob('*.xml'))))
        first, phase_one, phase_two = DEVICE['RESTART_PHASES']
        self.assertEqual([('install', package), ('install', package + '.test'), ('run', first), ('run', phase_one),
                          ('stop', package), ('run', phase_two), ('uninstall', package + '.test'), ('uninstall', package)], events)
        self.assertEqual(original | {'font_scale': '1.5'}, settings)
        self.assertFalse(packages)


if __name__ == '__main__':
    unittest.main()
