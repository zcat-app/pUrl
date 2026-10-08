#!/usr/bin/env python3
"""Exercise runner refusal/cleanup with tiny fake SDK/build processes, never an AVD.

Requires the same Linux/systemd environment as the runner. All work still runs in
real resource-limited scopes. Only the fixture's MemAvailable reading is simulated.
"""
import os
import json
import re
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import unittest

RUNNER = Path(__file__).resolve().parents[1] / "test-local.sh"
REAL_AWK = shutil.which("awk")


class LocalRunnerTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="purl-runner-test-")
        self.root = Path(self.temp.name)
        (self.root / "scripts").mkdir()
        shutil.copy2(RUNNER, self.root / "scripts/test-local.sh")
        shutil.copy2(RUNNER.parent / "emulator-health.py", self.root / "scripts/emulator-health.py")
        for helper in ('compatibility-results.py', 'compatibility-page-size.py', 'test-compatibility.init.gradle'):
            shutil.copy2(RUNNER.parent / helper, self.root / 'scripts' / helper)
        suite_path = Path('app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java')
        (self.root / suite_path).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(RUNNER.parent.parent / suite_path, self.root / suite_path)
        self.write("sdk/emulator/emulator", r'''#!/usr/bin/env python3
import os, signal, sys, time
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
if '-list-avds' in sys.argv:
    print('Medium_Phone_API_36.0'); sys.exit(0)
if '-accel-check' in sys.argv:
    print('fixture acceleration check'); sys.exit(0)
(state / 'emulator-args').write_text('\n'.join(sys.argv[1:]))
(state / 'emulator.pid').write_text(str(os.getpid()))
(state / 'running').touch()
def stop(*args):
    (state / 'running').unlink(missing_ok=True)
    sys.exit(0)
signal.signal(signal.SIGTERM, stop)
while True: time.sleep(1)
''')
        self.write("sdk/platform-tools/adb", r'''#!/usr/bin/env python3
import os, signal, struct, sys
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
args = sys.argv[1:]
if args == ['devices']:
    print('List of devices attached')
    if (state / 'running').exists(): print('emulator-5556\tdevice')
elif args[-2:] == ['emu', 'kill']:
    os.kill(int((state / 'emulator.pid').read_text()), signal.SIGTERM)
elif 'getprop' in args:
    prop = args[-1]
    print({'sys.boot_completed': '1', 'ro.build.version.sdk': os.environ.get('PURL_FIXTURE_SDK', '26'),
           'ro.product.cpu.abi': 'x86_64', 'ro.build.fingerprint': 'fixture/fingerprint',
           'bionic.linker.16kb.app_compat.enabled': 'true', 'pm.16kb.app_compat.disabled': 'false'}.get(prop, ''))
elif args[-2:] == ['getconf', 'PAGE_SIZE']:
    if os.environ['PURL_FIXTURE_MODE'].startswith('getconf-absent'):
        print('/system/bin/sh: getconf: not found', file=sys.stderr); sys.exit(127)
    print('16384' if os.environ['PURL_FIXTURE_MODE'] == 'guest-wrong-page' else os.environ.get('PURL_FIXTURE_PAGE_SIZE', '4096'))
elif args[-3:] == ['exec-out', 'cat', '/proc/self/auxv']:
    (state / 'auxv-read').touch()
    mode = os.environ['PURL_FIXTURE_MODE']
    page = 16384 if mode == 'getconf-absent-wrong-page' else int(os.environ.get('PURL_FIXTURE_PAGE_SIZE', '4096'))
    payload = struct.pack('<QQQQ', 6, page, 0, 0)
    if mode == 'getconf-absent-corrupt': payload = payload[:-1]
    sys.stdout.buffer.write(payload)
elif 'install' in args:
    assert (state / 'running').exists()
    (state / 'installed').touch(); print('Success')
elif args[-3:] == ['dumpsys', 'package', 'crypto.crab.app.purl']:
    print('Unable to find package: crypto.crab.app.purl')
elif args[-2:] == ['dumpsys', 'webviewupdate']:
    print('fixture provider receipt')
elif 'force-stop' in args:
    with (state / 'force-stopped').open('a') as output: output.write(args[-1] + '\n')
elif 'wm' in args: print('fixture display')
elif args[-2:] == ['activity', 'lastanr']:
    print('ACTIVITY MANAGER LAST ANR')
    print('Process: com.android.systemui' if os.environ['PURL_FIXTURE_MODE'] == 'health-anr' else '  <no ANR has occurred since boot>')
elif args[-2:] == ['dumpsys', 'input']:
    print("  DispatchEnabled: true\n  DispatchFrozen: false\n  FocusedWindows:\n    displayId=0, name='abc com.example.home/.Home'\n  Connections:\n    1: channelName='abc com.example.home/.Home', status=NORMAL, monitor=false, responsive=true")
elif 'logcat' in args:
    assert (state / 'running').exists()
    assert '-d' in args
    if 'PurlCoverage:I' in args: (state / 'diagnostics-captured').touch()
    if 'ActivityManager:I' in args: (state / 'ui-diagnostics-captured').touch()
    if 'PurlCompatibility:I' in args: (state / 'compatibility-diagnostics-captured').touch()
    if 'PurlScannerIsolation:I' in args: (state / 'scanner-diagnostics-captured').touch()
''')
        self.write("jdk/bin/java", "#!/bin/sh\necho 'java.specification.version = 25' >&2\n")
        self.write("gradlew", r'''#!/usr/bin/env python3
import json, os, re, sys, xml.etree.ElementTree as ET
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
connected = any(arg.startswith(':app:connected') for arg in sys.argv)
if os.environ.get('PURL_FIXTURE_RELEASE') == '1':
    assert '--init-script' in sys.argv
    assert (':app:connectedReleaseAndroidTest' if connected else ':app:assembleRelease') in sys.argv
if connected:
    assert os.environ['ANDROID_SERIAL'] == 'emulator-5556'
    (state / 'device-args').write_text('\n'.join(sys.argv[1:]))
else:
    (state / 'build-args').write_text('\n'.join(sys.argv[1:]))
if os.environ.get('PURL_FIXTURE_COMPATIBILITY') == '1':
    assert '--init-script' in sys.argv
    assert 'scripts/test-compatibility.init.gradle' in sys.argv
    assert (state / 'scripts/test-compatibility.init.gradle').is_file()
else:
    assert 'scripts/test-compatibility.init.gradle' not in sys.argv
    assert not (state / 'app/src/androidTest/java/crypto/crab/app/purl/CompatibilitySuite.java').exists()
(state / ('device-called' if connected else 'build-called')).touch()
assert '--no-daemon' in sys.argv and '--max-workers=1' in sys.argv
heap = '-Xmx512m' if connected else '-Xmx1536m'
assert '-Dorg.gradle.jvmargs=' + heap + ' -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8' in sys.argv
assert (state / 'running').exists() == connected
mode = os.environ['PURL_FIXTURE_MODE']
if connected:
    if os.environ.get('PURL_FIXTURE_COMPATIBILITY') == '1':
        if (state / 'installed').exists() or mode == 'agp-install-fail':
            print('INSTALL_FAILED_ALREADY_EXISTS: AGP installation failed', file=sys.stderr)
            sys.exit(19)
        # Model AGP installation separately from the adb preinstall marker.
        (state / 'agp-installed').touch()
    (state / 'instrumentation-called').touch()
    variant = 'release' if os.environ.get('PURL_FIXTURE_RELEASE') == '1' else 'debug'
    report = state / 'app/build/outputs/androidTest-results/connected' / variant / 'TEST-fixture.xml'
    report.parent.mkdir(parents=True, exist_ok=True)
    # Actual AGP 9.4.1 serializes key=value entries with commas; engine 1.0.1 drops non-pairs.
    prefix = '-Pandroid.testInstrumentationRunnerArguments.'
    serialized = ','.join(arg[len(prefix):] for arg in sys.argv if arg.startswith(prefix))
    effective = dict(token.split('=', 1) for token in serialized.split(',') if '=' in token)
    (state / 'effective-instrumentation-args.json').write_text(json.dumps(effective))
    selection = effective.get('class', '')
    if selection == 'crypto.crab.app.purl.CompatibilitySuite':
        assert 'notAnnotation' not in effective
        source = (state / 'app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java').read_text()
        cases = re.findall(r'"(crypto[.]crab[.]app[.]purl[.][A-Za-z0-9_.]+#[A-Za-z0-9_]+)"', source)
    elif ('TorNativeCompatibilityTest#' in selection or 'DeviceCompatibilityTest#' in selection
          or 'HiddenRouteWebViewTest#' in selection
          or 'ScannerIsolationTest#' in selection):
        cases = [selection]
    else:
        cases = ['fixture.Test#example']
    if mode == 'xml-first-only': cases = cases[:1]
    if mode == 'xml-empty': cases = []
    if mode == 'xml-wrong-method': cases[0] = 'fixture.Wrong#unselected'
    if mode == 'xml-extra': cases.append('fixture.Extra#unselected')
    if mode == 'xml-duplicate': cases.append(cases[0])
    root = ET.Element('testsuite', tests=str(len(cases)), failures='1' if mode == 'xml-fail' else '0',
                      errors='0', skipped='1' if mode == 'xml-skip' else '0')
    for selected in cases:
        classname, name = selected.split('#', 1)
        case = ET.SubElement(root, 'testcase', classname=classname, name=name)
        if mode in ('xml-skip', 'xml-lied-skip'): ET.SubElement(case, 'skipped')
    if mode == 'xml-count': root.set('tests', '0')
    if mode != 'xml-no-report': report.write_text(ET.tostring(root, encoding='unicode'))
    if mode == 'xml-stale': os.utime(report, (1, 1))
else:
    for relative in ('app/build/outputs/apk/debug/app-debug.apk',
                     'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'):
        apk = state / relative
        apk.parent.mkdir(parents=True, exist_ok=True)
        apk.write_bytes(b'fixture APK')
sys.exit(7 if mode == ('device-fail' if connected else 'build-fail') else 0)
''')
        # A fake memory reading allows safe, low-cost refusal/cleanup tests even
        # when real host memory is too low for an actual emulator trial.
        self.write("bin/awk", f'''#!/bin/sh
case "$*" in
    *"/^MemAvailable:/"*) echo 9000 ;;
    *) exec {REAL_AWK} "$@" ;;
esac
''')
        self.write("compatibility-hook", "#!/bin/sh\nexit 99\n")
        self.env = dict(os.environ, ANDROID_HOME=str(self.root / "sdk"),
                        PURL_TEST_JAVA_HOME=str(self.root / "jdk"), PURL_FIXTURE_STATE=str(self.root),
                        PATH=str(self.root / "bin") + os.pathsep + os.environ['PATH'])
        self.env.pop('PURL_TEST_SCOPE', None)
        self.env.pop('PURL_MIN_AVAILABLE_MIB', None)
        self.env.pop('PURL_TEST_GPU', None)
        self.env.pop('PURL_COMPATIBILITY_PRETEST', None)
        self.env.pop('PURL_SCANNER_EXPECTED_SDK', None)
        for key in tuple(self.env):
            if key.startswith('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'):
                self.env.pop(key)

    def write(self, relative, content):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
        path.chmod(0o755)

    def tearDown(self):
        self.temp.cleanup()

    def run_fixture(self, mode, *, threshold="6144", release=False, profile='--smoke'):
        self.env.update(PURL_FIXTURE_MODE=mode, PURL_MIN_AVAILABLE_MIB=threshold,
                        PURL_FIXTURE_RELEASE='1' if release else '0',
                        PURL_FIXTURE_COMPATIBILITY='1' if profile in ('--compatibility', '--tor-compatibility') else '0')
        result = subprocess.run([str(self.root / 'scripts/test-local.sh'), '--release' if release else profile],
                                env=self.env, text=True, capture_output=True, timeout=40)
        self.assertFalse((self.root / 'running').exists(), result.stdout + result.stderr)
        if (self.root / 'emulator.pid').exists():
            pid = int((self.root / 'emulator.pid').read_text())
            with self.assertRaises(ProcessLookupError):
                os.kill(pid, 0)
        return result

    def test_low_memory_never_builds_or_launches(self):
        result = self.run_fixture('success', threshold="999999")
        self.assertNotEqual(0, result.returncode)
        self.assertIn('need 999999 MiB', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_memory_floor_cannot_be_lowered(self):
        result = self.run_fixture('success', threshold="6143")
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Memory threshold must be at least 6144 MiB', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_live_port_refuses_emulator_start(self):
        with socket.socket() as listener:
            listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            listener.bind(('127.0.0.1', 5556))
            listener.listen()
            result = self.run_fixture('success')
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_build_failure_never_launches_emulator(self):
        result = self.run_fixture('build-fail')
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_device_failure_stops_owned_emulator(self):
        result = self.run_fixture('device-fail')
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'device-called').exists(), result.stdout + result.stderr)
        self.assertTrue((self.root / 'ui-diagnostics-captured').exists())

    def test_anr_prevents_device_tests_and_preserves_diagnostics(self):
        result = self.run_fixture('health-anr')
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('Device tests were not started', result.stderr)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertTrue((self.root / 'ui-diagnostics-captured').exists())
        evidence = next((self.root / '.scratch').glob('local-test-*/health-lastanr.txt')).read_text()
        self.assertIn('Process: com.android.systemui', evidence)

    def test_release_uses_signed_release_tasks_and_owned_serial(self):
        result = self.run_fixture('success', release=True)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_success_stops_owned_emulator(self):
        result = self.run_fixture('success')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'device-called').exists())
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual('auto', args[args.index('-gpu') + 1])
        self.assertIn('gpu_mode_requested=auto', result.stdout)
        limits = next((self.root / '.scratch').glob('local-test-*/limits.txt')).read_text()
        self.assertIn('memory.high=5368709120', limits)
        self.assertIn('memory.max=6442450944', limits)
        self.assertIn('memory.swap.max=536870912', limits)

    def test_host_gpu_reaches_emulator_and_is_reported(self):
        self.env['PURL_TEST_GPU'] = 'host'
        result = self.run_fixture('success')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual('host', args[args.index('-gpu') + 1])
        self.assertIn('Requested emulator GPU mode: host', result.stdout)
        self.assertIn('gpu_mode_requested=host', result.stdout)

    def test_invalid_gpu_never_builds_or_launches(self):
        for gpu in ('', 'HOST', 'swiftshader', 'host -no-window'):
            with self.subTest(gpu=gpu):
                self.env['PURL_TEST_GPU'] = gpu
                result = self.run_fixture('success')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('PURL_TEST_GPU must be auto or host', result.stderr)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())

    def test_isolated_profiles_select_one_probe_and_capture_before_cleanup(self):
        for profile, test_class, flag in (
                ('--tor-readiness', 'TorNativeReadinessTest', 'purlNativeReadiness'),
                ('--tor-coverage', 'TorCoverageTest', 'purlCoverageProbe')):
            with self.subTest(profile=profile):
                (self.root / 'diagnostics-captured').unlink(missing_ok=True)
                result = self.run_fixture('device-fail', profile=profile)
                self.assertNotEqual(0, result.returncode)
                args = (self.root / 'device-args').read_text().splitlines()
                self.assertIn('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.tor.' + test_class, args)
                self.assertIn('-Pandroid.testInstrumentationRunnerArguments.' + flag + '=true', args)
                self.assertTrue((self.root / 'diagnostics-captured').exists())

    def test_regular_suite_excludes_isolated_probes(self):
        result = self.run_fixture('success', profile='--full')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'device-args').read_text().splitlines()
        self.assertIn('-Pandroid.testInstrumentationRunnerArguments.notAnnotation='
                      'crypto.crab.app.purl.tor.IsolatedTorProbe', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.tor.IsolatedTorProbe', effective['notAnnotation'])

    def test_hidden_route_profile_selects_exact_gate_and_cleans_up(self):
        self.write('scripts/test-hidden-routes.init.gradle', '// fixture source-set hook\n')
        result = self.run_fixture('success', profile='--hidden-routes')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        for phase in ('build', 'device'):
            args = (self.root / (phase + '-args')).read_text().splitlines()
            self.assertIn('scripts/test-hidden-routes.init.gradle', args)
        build_args = (self.root / 'build-args').read_text().splitlines()
        self.assertIn('--tests', build_args)
        self.assertIn('crypto.crab.app.purl.hiddenroutes.HiddenRouteBrokerTest', build_args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.hiddenroutes.HiddenRouteWebViewTest#'
                         'nativeHostnameAdmissionPrecedesLoopbackForwarding', effective['class'])
        self.assertEqual('true', effective['purlHiddenRouteProbe'])

    def test_hidden_route_missing_hook_refuses_build(self):
        result = self.run_fixture('success', profile='--hidden-routes')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Hidden-route source-set init script unavailable', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_hidden_route_wrong_missing_stale_or_skipped_results_refuse_success(self):
        self.write('scripts/test-hidden-routes.init.gradle', '// fixture source-set hook\n')
        for mode in ('xml-wrong-method', 'xml-empty', 'xml-stale', 'xml-lied-skip',
                     'xml-extra', 'xml-duplicate'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--hidden-routes')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)

    def scanner_cell(self):
        self.env['PURL_SCANNER_EXPECTED_SDK'] = '26'
        self.write('scripts/test-scanner-isolation.init.gradle', '// fixture source-set hook\n')

    def test_scanner_profile_selects_exact_cell_and_captures_before_cleanup(self):
        self.scanner_cell()
        result = self.run_fixture('success', profile='--scanner-isolation')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        for phase in ('build', 'device'):
            args = (self.root / (phase + '-args')).read_text().splitlines()
            self.assertIn('scripts/test-scanner-isolation.init.gradle', args)
            self.assertIn('-PpurlScannerIsolation=true', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.scannerisolation.ScannerIsolationTest#'
                         'descriptorsPathsScratchAndNumericNetworkAreMeasured', effective['class'])
        self.assertEqual('true', effective['purlScannerIsolation'])
        self.assertEqual('26', effective['purlScannerIsolationExpectedSdk'])
        self.assertTrue((self.root / 'scanner-diagnostics-captured').exists())
        self.assertIn('crypto.crab.app.purl.scannerisolation', (self.root / 'force-stopped').read_text())

    def test_scanner_missing_invalid_or_conflicting_cell_refuses_before_build(self):
        for sdk in ('', '25', '37', '26,class=other'):
            with self.subTest(sdk=sdk):
                self.env['PURL_SCANNER_EXPECTED_SDK'] = sdk
                result = self.run_fixture('success', profile='--scanner-isolation')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('PURL_SCANNER_EXPECTED_SDK', result.stderr)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())
        self.scanner_cell()
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--scanner-isolation')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Scanner isolation selection owns class', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())

    def test_scanner_missing_hook_refuses_before_build(self):
        self.env['PURL_SCANNER_EXPECTED_SDK'] = '26'
        result = self.run_fixture('success', profile='--scanner-isolation')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Scanner isolation source-set init script unavailable', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_scanner_guest_mismatch_refuses_instrumentation_and_stops_emulator(self):
        self.scanner_cell()
        self.env['PURL_SCANNER_EXPECTED_SDK'] = '36'
        result = self.run_fixture('success', profile='--scanner-isolation')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Guest SDK differs from required scanner isolation cell', result.stderr)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertTrue((self.root / 'scanner-diagnostics-captured').exists())

    def test_scanner_wrong_missing_stale_or_skipped_results_refuse_success(self):
        self.scanner_cell()
        for mode in ('xml-wrong-method', 'xml-empty', 'xml-stale', 'xml-lied-skip',
                     'xml-extra', 'xml-duplicate', 'xml-no-report'):
            with self.subTest(mode=mode):
                # Avoid an earlier synthetic report satisfying a missing-output case.
                reports = self.root / 'app/build/outputs/androidTest-results/connected/debug'
                if reports.exists(): shutil.rmtree(reports)
                result = self.run_fixture(mode, profile='--scanner-isolation')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)

    def test_xml_failure_is_not_hidden_by_successful_gradle_exit(self):
        result = self.run_fixture('xml-fail')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Selected device checks did not all pass', result.stderr)


    def compatibility_cell(self, *, strict=False):
        prefix = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'
        self.env.update({prefix + 'purlExpectedSdk': '26' if not strict else '36',
                         prefix + 'purlExpectedAbi': 'x86_64',
                         prefix + 'purlExpectedPageSize': '4096' if not strict else '16384',
                         prefix + 'purlRequireStrictPageMode': 'true' if strict else 'false',
                         'PURL_FIXTURE_SDK': '26' if not strict else '36',
                         'PURL_FIXTURE_PAGE_SIZE': '4096' if not strict else '16384'})
        if strict:
            self.env['PURL_COMPATIBILITY_PRETEST'] = str(self.root / 'compatibility-hook')

    def test_compatibility_requires_arguments_before_build_or_guest(self):
        result = self.run_fixture('success', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Required compatibility argument absent', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_strict_is_unavailable_before_build_even_with_hook(self):
        for profile in ('--compatibility', '--tor-compatibility'):
            for with_hook in (False, True):
                with self.subTest(profile=profile, with_hook=with_hook):
                    self.compatibility_cell(strict=True)
                    if not with_hook: self.env.pop('PURL_COMPATIBILITY_PRETEST')
                    result = self.run_fixture('success', profile=profile)
                    self.assertNotEqual(0, result.returncode)
                    self.assertIn('Strict page mode unavailable: AGP owns installation', result.stderr)
                    self.assertFalse((self.root / 'build-called').exists())
                    self.assertFalse((self.root / 'emulator.pid').exists())
                    self.assertFalse((self.root / 'instrumentation-called').exists())

    def test_compatibility_rejects_conflicting_filter_before_build(self):
        self.compatibility_cell()
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Compatibility selection owns class', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())

    def test_invalid_matrix_facts_refuse_before_build(self):
        prefix = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'
        for argument, value in (('purlExpectedSdk', '25'), ('purlExpectedAbi', 'arm64-v8a'),
                                ('purlExpectedPageSize', '8192'), ('purlRequireStrictPageMode', 'yes'),
                                ('purlExpectedWebViewVersion', 'fixture,class=other')):
            with self.subTest(argument=argument):
                self.compatibility_cell()
                self.env[prefix + argument] = value
                result = self.run_fixture('success', profile='--compatibility')
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())

    def test_regular_compatibility_selects_exact_focused_methods(self):
        self.compatibility_cell()
        result = self.run_fixture('success', profile='--compatibility')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.root / 'installed').exists())
        self.assertTrue((self.root / 'agp-installed').exists())
        self.assertTrue((self.root / 'instrumentation-called').exists())
        package_status = next((self.root / '.scratch').glob('local-test-*/compatibility-package-status.txt')).read_text()
        self.assertIn('pretest_package_state=unknown_or_not_installed', package_status)
        self.assertIn('assistance=unknown', package_status)
        args = (self.root / 'device-args').read_text().splitlines()
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.CompatibilitySuite', effective['class'])
        self.assertIn('scripts/test-compatibility.init.gradle', (self.root / 'build-args').read_text())
        self.assertIn('scripts/test-compatibility.init.gradle', args)
        self.assertFalse(any('notAnnotation=' in arg for arg in args))
        source = (self.root / 'app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java').read_text()
        selected = re.findall(r'"(crypto[.]crab[.]app[.]purl[.][A-Za-z0-9_.]+#[A-Za-z0-9_]+)"', source)
        expected = {
            'DeviceCompatibilityTest#environmentMatchesRequestedMatrixCell',
            'ui.CleaningActivityTest#clipboardAndOpenLinkRoutesAgreeWithEditorDefaults',
            'ui.CleaningActivityTest#flagsAndDuplicateSelectionsKeepTheirOriginalOrder',
            'ui.CleaningActivityTest#emptySelectionSurvivesRecreationAndResetRestoresDefaults',
            'ui.CleaningActivityTest#queryAndFragmentRowsAreIndependentlySelectable',
            'model.RealmUpgradeTest#legacyRecordsSurviveUpgradeAndReopen',
            'model.AddressBookPreservationTest#productionPolicyRetainsLegacyRecordsAndDetachedDaoWrites',
            'ui.web.WebActivityJavaScriptTest#javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation',
            'ui.web.ArchiveSnapshotDeviceTest#htmlBlocksMissingResourcesLocalFilesProvidersAndRefresh',
            'ui.web.ArchiveSnapshotDeviceTest#realSavedEmbeddedImageRendersWithGlobalScriptsOffWithoutRefetch',
            'ui.web.ArchiveSnapshotDeviceTest#touchCancelThenConfirmOpensExactUrlAndBackKeepsSnapshot',
            'ui.web.TorContainmentFallbackTest#unsupportedProxyOverrideBlocksTorViewerWithoutAnyRequest',
            'ui.web.TorContainmentFallbackTest#missingDocumentStartScriptsKeepTorScriptsOffWithExplanation',
        }
        self.assertEqual(13, len(selected))
        self.assertEqual({'crypto.crab.app.purl.' + method for method in expected}, set(selected))
        self.assertTrue((self.root / 'force-stopped').exists())
        self.assertTrue((self.root / 'compatibility-diagnostics-captured').exists())
        self.assertIn('exact 13 selected methods passed', result.stdout)

    def test_compatibility_suite_missing_or_wrong_method_source_refuses_exact_receipt(self):
        self.compatibility_cell()
        path = self.root / 'app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java'
        original = path.read_text()
        for mutation in ('missing', 'wrong'):
            with self.subTest(mutation=mutation):
                selected = '"crypto.crab.app.purl.DeviceCompatibilityTest#environmentMatchesRequestedMatrixCell"'
                path.write_text(original.replace(selected,
                        '"fixture.Wrong#unselected"' if mutation == 'wrong' else '""'))
                result = self.run_fixture('success', profile='--compatibility')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Compatibility XML selection mismatch', result.stderr)
                self.assertTrue((self.root / 'ui-diagnostics-captured').exists())
        path.write_text(original)

    def test_ordinary_single_marker_covers_all_opt_in_fixtures(self):
        java = RUNNER.parent.parent / 'app/src/androidTest/java/crypto/crab/app/purl'
        expected = {'DeviceCompatibilityTest.java',
                    'TorNativeCompatibilityTest.java', 'TorNativeStartupTest.java',
                    'TorNativeReadinessTest.java', 'TorCoverageTest.java', 'NativePostProxyTest.java'}
        isolated = {p.name for p in java.rglob('*.java') if '@IsolatedTorProbe' in p.read_text()}
        self.assertTrue(expected.issubset(isolated))
        suite = RUNNER.parent.parent / 'app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java'
        self.assertTrue(suite.is_file())
        self.assertFalse((java / 'CompatibilitySuite.java').exists())
        for path in [*java.rglob('*.java'), suite]:
            if '@CompatibilityProbe' in path.read_text():
                self.assertIn('@IsolatedTorProbe', path.read_text(), str(path))
        for profile, release in (('--full', False), ('--release', True), ('--smoke', False)):
            with self.subTest(profile=profile):
                result = self.run_fixture('success', profile=profile, release=release)
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
                self.assertEqual('crypto.crab.app.purl.tor.IsolatedTorProbe', effective['notAnnotation'])
                self.assertNotIn('test-compatibility.init.gradle', (self.root / 'build-args').read_text())
                self.assertNotIn('test-compatibility.init.gradle', (self.root / 'device-args').read_text())

    def test_missing_compatibility_init_refuses_before_build_or_guest(self):
        self.compatibility_cell()
        (self.root / 'scripts/test-compatibility.init.gradle').unlink()
        result = self.run_fixture('success', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Compatibility source-set init script unavailable', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_suite_in_ordinary_source_location_refuses_fake_discovery(self):
        optional = self.root / 'app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java'
        ordinary = self.root / 'app/src/androidTest/java/crypto/crab/app/purl/CompatibilitySuite.java'
        ordinary.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(optional, ordinary)
        result = self.run_fixture('success', profile='--full')
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_native_compatibility_selects_only_positive_opt_in(self):
        self.compatibility_cell()
        result = self.run_fixture('success', profile='--tor-compatibility')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.root / 'installed').exists())
        self.assertTrue((self.root / 'agp-installed').exists())
        self.assertTrue((self.root / 'instrumentation-called').exists())
        package_status = next((self.root / '.scratch').glob('local-test-*/compatibility-package-status.txt')).read_text()
        self.assertIn('pretest_package_state=unknown_or_not_installed', package_status)
        self.assertIn('assistance=unknown', package_status)
        args = (self.root / 'device-args').read_text().splitlines()
        selections = [arg for arg in args if arg.startswith('-Pandroid.testInstrumentationRunnerArguments.class=')]
        self.assertEqual(['-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.tor.'
                          'TorNativeCompatibilityTest#disabledNetworkExecutesNativeTorAndAnswersControl'], selections)
        self.assertIn('-Pandroid.testInstrumentationRunnerArguments.purlTorCompatibility=true', args)
        self.assertFalse(any('notAnnotation=' in arg for arg in args))
        self.assertIn('crypto.crab.app.purl\ncrypto.crab.app.purl.test\n',
                      (self.root / 'force-stopped').read_text())

    def test_compatibility_observer_hook_is_unavailable_before_build(self):
        self.compatibility_cell()
        self.env['PURL_COMPATIBILITY_PRETEST'] = str(self.root / 'compatibility-hook')
        result = self.run_fixture('success', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Compatibility observer hooks unavailable: AGP owns installation', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_agp_install_failure_never_instruments_and_preserves_cleanup(self):
        self.compatibility_cell()
        result = self.run_fixture('agp-install-fail', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertTrue((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'installed').exists())
        self.assertFalse((self.root / 'instrumentation-called').exists())
        self.assertTrue((self.root / 'ui-diagnostics-captured').exists())
        self.assertTrue((self.root / 'compatibility-diagnostics-captured').exists())
        log = next((self.root / '.scratch').glob('local-test-*/device-tests.log')).read_text()
        self.assertIn('INSTALL_FAILED_ALREADY_EXISTS', log)
        self.assertFalse(list(self.root.glob('app/build/outputs/androidTest-results/connected/debug/TEST*.xml')))

    def test_wrong_guest_page_refuses_before_instrumentation(self):
        self.compatibility_cell()
        result = self.run_fixture('guest-wrong-page', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Guest page-size interface differs', result.stderr)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'hook-pretest').exists())

    def test_absent_getconf_observes_auxv_and_keeps_exact_selection(self):
        self.compatibility_cell()
        result = self.run_fixture('getconf-absent', profile='--compatibility')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'auxv-read').exists())
        receipt = next((self.root / '.scratch').glob('local-test-*/compatibility-page-interface-initial.json'))
        evidence = json.loads(receipt.read_text())
        self.assertEqual({'source': 'auxv', 'pageSize': 4096, 'getconfReturnCode': 127,
                          'auxvNativeWordBytes': 8, 'auxvByteCount': 32}, evidence)
        self.assertIn('exact 13 selected methods passed', result.stdout)

    def test_absent_getconf_wrong_or_corrupt_auxv_never_starts_instrumentation(self):
        self.compatibility_cell()
        for mode in ('getconf-absent-wrong-page', 'getconf-absent-corrupt'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--compatibility')
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root / 'device-called').exists())
                self.assertFalse((self.root / 'installed').exists())
                self.assertTrue((self.root / 'ui-diagnostics-captured').exists())

    def test_compatibility_xml_must_match_exact_real_passes(self):
        self.compatibility_cell()
        for mode in ('xml-empty', 'xml-first-only', 'xml-skip', 'xml-lied-skip', 'xml-wrong-method', 'xml-extra',
                     'xml-duplicate', 'xml-count', 'xml-stale', 'xml-no-report', 'xml-fail'):
            with self.subTest(mode=mode):
                # Prevent a no-report fixture from inheriting a previous loop's result.
                for old in self.root.glob('app/build/outputs/androidTest-results/connected/debug/TEST*.xml'):
                    old.unlink()
                result = self.run_fixture(mode, profile='--compatibility')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertTrue((self.root / 'ui-diagnostics-captured').exists())

    def test_ordinary_mode_does_not_execute_compatibility_hook(self):
        self.env['PURL_COMPATIBILITY_PRETEST'] = str(self.root / 'compatibility-hook')
        result = self.run_fixture('success', profile='--full')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.root / 'hook-pretest').exists())
        self.assertFalse((self.root / 'hook-posttest').exists())


if __name__ == '__main__':
    unittest.main(verbosity=2)
