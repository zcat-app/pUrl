#!/usr/bin/env python3
"""Exercise runner refusal/cleanup with tiny fake SDK/build processes, never an AVD.

Requires the same Linux/systemd environment as the runner. All work still runs in
real resource-limited scopes. Only the fixture's MemAvailable reading is simulated.
"""
import os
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
import os, signal, sys
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
args = sys.argv[1:]
if args == ['devices']:
    print('List of devices attached')
    if (state / 'running').exists(): print('emulator-5556\tdevice')
elif args[-2:] == ['emu', 'kill']:
    os.kill(int((state / 'emulator.pid').read_text()), signal.SIGTERM)
elif 'getprop' in args: print('1')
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
''')
        self.write("jdk/bin/java", "#!/bin/sh\necho 'java.specification.version = 25' >&2\n")
        self.write("gradlew", r'''#!/usr/bin/env python3
import os, sys
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
connected = any(arg.startswith(':app:connected') for arg in sys.argv)
if os.environ.get('PURL_FIXTURE_RELEASE') == '1':
    assert '--init-script' in sys.argv
    assert (':app:connectedReleaseAndroidTest' if connected else ':app:assembleRelease') in sys.argv
if connected:
    assert os.environ['ANDROID_SERIAL'] == 'emulator-5556'
    (state / 'device-args').write_text('\n'.join(sys.argv[1:]))
(state / ('device-called' if connected else 'build-called')).touch()
assert '--no-daemon' in sys.argv and '--max-workers=1' in sys.argv
heap = '-Xmx512m' if connected else '-Xmx1536m'
assert '-Dorg.gradle.jvmargs=' + heap + ' -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8' in sys.argv
assert (state / 'running').exists() == connected
mode = os.environ['PURL_FIXTURE_MODE']
if connected:
    variant = 'release' if os.environ.get('PURL_FIXTURE_RELEASE') == '1' else 'debug'
    report = state / 'app/build/outputs/androidTest-results/connected' / variant / 'TEST-fixture.xml'
    report.parent.mkdir(parents=True, exist_ok=True)
    report.write_text('<testsuites tests="1" failures="' + ('1' if mode == 'xml-fail' else '0') + '" errors="0" skipped="0"/>')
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
        self.env = dict(os.environ, ANDROID_HOME=str(self.root / "sdk"),
                        PURL_TEST_JAVA_HOME=str(self.root / "jdk"), PURL_FIXTURE_STATE=str(self.root),
                        PATH=str(self.root / "bin") + os.pathsep + os.environ['PATH'])
        self.env.pop('PURL_TEST_SCOPE', None)
        self.env.pop('PURL_MIN_AVAILABLE_MIB', None)
        self.env.pop('PURL_TEST_GPU', None)

    def write(self, relative, content):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
        path.chmod(0o755)

    def tearDown(self):
        self.temp.cleanup()

    def run_fixture(self, mode, *, threshold="6144", release=False, profile='--smoke'):
        self.env.update(PURL_FIXTURE_MODE=mode, PURL_MIN_AVAILABLE_MIB=threshold,
                        PURL_FIXTURE_RELEASE='1' if release else '0')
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
        self.assertIn('memory.high=4294967296', limits)
        self.assertIn('memory.max=5368709120', limits)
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

    def test_xml_failure_is_not_hidden_by_successful_gradle_exit(self):
        result = self.run_fixture('xml-fail')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Selected device checks did not all pass', result.stderr)


if __name__ == '__main__':
    unittest.main(verbosity=2)
