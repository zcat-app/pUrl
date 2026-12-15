#!/usr/bin/env python3
"""Exercise runner refusal/cleanup with tiny fake SDK/build processes, never an AVD.

Requires the same Linux/systemd environment as the runner. All work still runs in
real resource-limited scopes. Only the fixture's MemAvailable reading is simulated.
"""
import os
import importlib.util
import io
import json
import re
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import tempfile
import threading
import time
import unittest

RUNNER = Path(__file__).resolve().parents[1] / "test-local.sh"
REAL_AWK = shutil.which("awk")


class DnsSendObserverTest(unittest.TestCase):
    def test_success_failure_unrelated_and_resumed(self):
        spec = importlib.util.spec_from_file_location('dns_observer', RUNNER.parent / 'i2p-dns-send-observer.py')
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        import struct
        name = 'purl-i2p-unit.example.com'
        packet = struct.pack('!6H', 1, 256, 1, 0, 0, 0)
        packet += b''.join(bytes([len(label)]) + label.encode() for label in name.split('.'))
        packet += b'\0\0\1\0\1'
        encoded = ''.join('\\x%02x' % value for value in packet)
        body = 'sendto(3, "' + encoded + '", %d, 0, {sin_port=htons(53)}, 16)' % len(packet)
        lines = ['1 100.0 ' + body + ' = -1 EAGAIN',
                 '1 100.1 ' + body.replace('htons(53)', 'htons(80)') + ' = %d' % len(packet),
                 '1 100.2 ' + body.replace(encoded, '\\x00\\x01') + ' = 2',
                 '1 100.3 ' + body + ' <unfinished ...>',
                 '1 100.4 <... sendto resumed>) = %d' % len(packet)]
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / 'sends.jsonl'
            self.assertEqual(0, module.observe(io.BytesIO(('\n'.join(lines) + '\n').encode()), target))
            result = [json.loads(line) for line in target.read_text().splitlines()]
            self.assertEqual(1, len(result))
            self.assertEqual(name, result[0]['host'])
            self.assertEqual(100.3, result[0]['timestamp'])
            self.assertEqual(0, json.loads(target.with_suffix('.health.json').read_text())['pending_at_eof'])

    def test_line_bound_is_an_explicit_failure(self):
        spec = importlib.util.spec_from_file_location('dns_observer', RUNNER.parent / 'i2p-dns-send-observer.py')
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / 'sends.jsonl'
            self.assertEqual(1, module.observe(io.BytesIO(b'x' * 65537), target))
            self.assertFalse(json.loads(target.with_suffix('.health.json').read_text())['eof'])


class LocalRunnerTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="purl-runner-test-")
        self.root = Path(self.temp.name)
        (self.root / "scripts").mkdir()
        shutil.copy2(RUNNER, self.root / "scripts/test-local.sh")
        shutil.copy2(RUNNER.parent / "emulator-health.py", self.root / "scripts/emulator-health.py")
        for helper in ('compatibility-results.py', 'compatibility-page-size.py', 'test-compatibility.init.gradle',
                       'test-archive-capture.init.gradle', 'test-i2p-owned-debugger.init.gradle', 'test-dns-vpn.init.gradle', 'test-dns-seed.init.gradle', 'i2p-startup-results.py', 'i2p-process-stop-results.py', 'i2p-dns-send-observer.py', 'dns-seed-results.py', 'i2p-write-fault.py', 'I2pWriteFault.java', 'i2p-byte-fence.py', 'I2pByteFence.java', 'i2p-parent-loss.py', 'library-memory-receipt.py', 'LibraryMemoryReceipt.java'):
            shutil.copy2(RUNNER.parent / helper, self.root / 'scripts' / helper)
        # Fake runner plumbing only. Real evidence admission has separate adversarial tests.
        self.write('scripts/probes/p053-owned-debugger-verify.py', r'''#!/usr/bin/env python3
import json,sys,os
from pathlib import Path
if sys.argv[1]=='profile':
 data=json.loads((Path(sys.argv[2])/'manifest.json').read_text());assert data['kind']=='p053-owned-debugger' and len(data['nonce'])==32
else:Path(sys.argv[2]).mkdir(parents=True,exist_ok=True)
''')

        self.write('scripts/dns-seed-results.py', r'''#!/usr/bin/env python3
import json,os,sys
from pathlib import Path
run=Path(sys.argv[1]);state=Path(os.environ['PURL_FIXTURE_STATE'])
health=json.loads((run/'dns-sends.health.json').read_text())
assert health['eof'] and health['pinned_seed'] and (run/'dns-send-identities.jsonl').exists()
(state/'dns-seed-analysis-called').touch()
if os.environ['PURL_FIXTURE_MODE']=='dns-seed-observer-fail':sys.exit(9)
''')
        self.write('scripts/library-memory-receipt.py', r'''#!/usr/bin/env python3
import argparse,json,os,sys
from pathlib import Path
p=argparse.ArgumentParser()
for name in ('adb','serial','java','nonce','output'):p.add_argument('--'+name,required=True)
a=p.parse_args();out=Path(a.output);out.mkdir()
if os.environ['PURL_FIXTURE_MODE']=='memory-observer-fail':sys.exit(7)
nonce='0'*32 if os.environ['PURL_FIXTURE_MODE']=='memory-observer-wrong-nonce' else a.nonce
(out/'observer-result.json').write_text(json.dumps(dict(nonce=nonce,actual_memory_observation=True,worker_resumed=True,jdwp_disposed=True,forward_removed=True)))
''')
        self.write('scripts/i2p-write-fault.py', r'''#!/usr/bin/env python3
import argparse,json,os,sys
from pathlib import Path
p=argparse.ArgumentParser()
for name in ('adb','serial','java','nonce','output'): p.add_argument('--'+name,required=True)
a=p.parse_args();out=Path(a.output);out.mkdir()
if os.environ['PURL_FIXTURE_MODE']=='write-observer-fail':sys.exit(7)
(out/'observer-result.json').write_text(json.dumps(dict(nonce=a.nonce,actual_write_proof=True,worker_jdwp_disconnected=True)))
''')
        self.write('scripts/i2p-byte-fence.py', r'''#!/usr/bin/env python3
import argparse,json,os,sys
from pathlib import Path
p=argparse.ArgumentParser()
for name in ('adb','serial','java','nonce','output'): p.add_argument('--'+name,required=True)
a=p.parse_args();out=Path(a.output);out.mkdir()
if os.environ['PURL_FIXTURE_MODE']=='byte-observer-fail':sys.exit(7)
(out/'observer-result.json').write_text(json.dumps(dict(nonce=a.nonce,actual_socket_fence=True,overshoot_bytes=8192)))
''')
        self.write('scripts/i2p-parent-loss.py', r'''#!/usr/bin/env python3
import argparse,os,sys
from pathlib import Path
p=argparse.ArgumentParser()
for name in ('adb','serial','output'):p.add_argument('--'+name,required=True)
a=p.parse_args();assert a.serial=='emulator-5556'
Path(a.output).mkdir()
if os.environ['PURL_FIXTURE_MODE']=='parent-driver-fail':sys.exit(7)
(Path(os.environ['PURL_FIXTURE_STATE'])/'manual-parent-driver').touch()
''')
        suite_path = Path('app/src/compatibility/java/crypto/crab/app/purl/CompatibilitySuite.java')
        (self.root / suite_path).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(RUNNER.parent.parent / suite_path, self.root / suite_path)
        shutil.copy2(RUNNER.parent / 'tests/fixtures/input-api30-wrapped-modern.txt', self.root / 'input-api30.txt')
        self.write("sdk/emulator/emulator", r'''#!/usr/bin/env python3
import os, signal, sys, time
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
if '-list-avds' in sys.argv:
    print(os.environ.get('PURL_TEST_AVD','Medium_Phone_API_36.0')); sys.exit(0)
if '-accel-check' in sys.argv:
    print('fixture acceleration check'); sys.exit(0)
if os.environ.get('PURL_FIXTURE_OWNED_STORAGE') == '1':
    assert (state / 'build-finished').exists(), 'guest started before build completed'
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
import os, signal, struct, sys, time
from pathlib import Path
state = Path(os.environ['PURL_FIXTURE_STATE'])
args = sys.argv[1:]
if args == ['devices']:
    print('List of devices attached')
    if (state / 'running').exists(): print('emulator-5556\tdevice')
elif args[-2:] == ['emu', 'kill']:
    if (state / 'font-events').exists():
        with (state / 'font-events').open('a') as output: output.write('emu kill\n')
    os.kill(int((state / 'emulator.pid').read_text()), signal.SIGTERM)
elif args[-4:] == ['settings', 'get', 'system', 'font_scale']:
    default = 'null' if os.environ['PURL_FIXTURE_MODE'] == 'font-null' else 'invalid' if os.environ['PURL_FIXTURE_MODE'] == 'font-invalid' else '1.0'
    print((state / 'font-scale').read_text() if (state / 'font-scale').exists() else default)
elif args[-5:-1] == ['settings', 'put', 'system', 'font_scale']:
    value=args[-1]; mode=os.environ['PURL_FIXTURE_MODE']
    with (state / 'font-events').open('a') as output: output.write('put '+value+'\n')
    if (value == '1.6' and mode == 'font-set-fails') or (value == '1.0' and mode == 'font-restore-fails'): sys.exit(7)
    if not (value == '1.6' and mode == 'font-set-ignored'): (state / 'font-scale').write_text(value)
elif args[-4:] == ['settings', 'delete', 'system', 'font_scale']:
    with (state / 'font-events').open('a') as output: output.write('delete\n')
    (state / 'font-scale').write_text('null')
elif 'getprop' in args:
    prop = args[-1]
    print({'sys.boot_completed': '1', 'ro.build.version.sdk': os.environ.get('PURL_FIXTURE_SDK', '30'),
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
elif args[-3:] == ['input', 'keyevent', '82']:
    if os.environ['PURL_FIXTURE_MODE'] == 'slow-boot-input':
        time.sleep(6); (state / 'input-completed').touch()
    if os.environ['PURL_FIXTURE_MODE'] == 'failed-boot-input': sys.exit(7)
elif 'wm' in args: print('fixture display')
elif args[-2:] == ['activity', 'lastanr']:
    print('ACTIVITY MANAGER LAST ANR')
    print('Process: com.android.systemui' if os.environ['PURL_FIXTURE_MODE'] == 'health-anr' else '  <no ANR has occurred since boot>')
elif args[-2:] == ['dumpsys', 'input']:
    if os.environ['PURL_FIXTURE_MODE'] == 'wrapped-boot-input':
        sys.stdout.write((state / 'input-api30.txt').read_text())
    else:
        print("  DispatchEnabled: true\n  DispatchFrozen: false\n  FocusedWindows:\n    displayId=0, name='abc com.example.home/.Home'\n  Connections:\n    1: channelName='abc com.example.home/.Home', status=NORMAL, monitor=false, responsive=true")
elif 'logcat' in args:
    assert (state / 'running').exists()
    assert '-d' in args
    if 'PurlCoverage:I' in args: (state / 'diagnostics-captured').touch()
    if 'ActivityManager:I' in args: (state / 'ui-diagnostics-captured').touch()
    if 'PurlCompatibility:I' in args: (state / 'compatibility-diagnostics-captured').touch()
    if 'PurlI2pProbe:I' in args:
        (state / 'i2p-diagnostics-captured').touch()
        mode = os.environ['PURL_FIXTURE_MODE']
        if os.environ.get('PURL_FIXTURE_PROCESS_STOP') == '1':
            if mode == 'i2p-process-stop-capture-fail': sys.exit(8)
            if mode != 'i2p-process-stop-log-missing':
                sdk = os.environ.get('PURL_FIXTURE_SDK', '30')
                payload = (state / 'process-stop-fixture.log').read_text()
                assert payload.count('process-stop cell sdk=36 ') == 1
                sys.stdout.write(payload.replace('process-stop cell sdk=36 ', f'process-stop cell sdk={sdk} '))
                if mode == 'i2p-process-stop-fatal':
                    sys.stdout.write((state / 'process-stop-fixture-fatal.log').read_text())
            sys.exit(0)
        if mode == 'i2p-capture-fail': sys.exit(8)
        if mode != 'i2p-log-missing':
            sdk = os.environ.get('PURL_FIXTURE_SDK', '30')
            print(f'10-09 00:08:38.919 3515 3721 I PurlI2pProbe: cell sdk={sdk} abi=x86_64 parentPid=3515 application=android.app.Application')
            if mode == 'i2p-fatal':
                print('10-09 00:08:48.154 3742 3874 E AndroidRuntime: FATAL EXCEPTION: EDH Precalc')
                print('10-09 00:08:48.154 3742 3874 E AndroidRuntime: java.lang.IllegalStateException: synthetic failure')
            print('10-09 00:08:48.216 3742 3787 I PurlI2pProbe: local startup result=true phase=complete-local-startup-cell failure=none cause=none elapsedMs=6718 pid=3742')
            print('10-09 00:08:48.221 3742 3742 I PurlI2pProbe: forced diagnostic retirement=explicit-retire pid=3742')
    if 'PurlScannerIsolation:I' in args: (state / 'scanner-diagnostics-captured').touch()
    if 'PurlOwnedStorage:I' in args: (state / 'owned-storage-diagnostics-captured').touch()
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
    elif selection == 'crypto.crab.app.purl.ui.web.ArchiveNativeCaptureTest':
        assert 'scripts/test-archive-capture.init.gradle' in sys.argv
        assert (state / 'scripts/test-archive-capture.init.gradle').is_file()
        assert effective.get('purlArchiveCapture') == 'true'
        cases = [selection + '#' + name for name in (
            'captureNativeMhtThroughBoundedFifo', 'refuseLateNativeClaimAfterCancelledCollectorRetirement',
            'refuseNativeFifoOverflowWithoutStoringExcess', 'retireNativeFifoWriterAfterExplicitCancellation')]
    elif selection == 'crypto.crab.app.purl.i2p.I2pArchiveDeviceTest':
        assert effective.get('purlI2pArchive') == 'true'
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        assert 'scripts/test-archive-capture.init.gradle' not in sys.argv
        cases = [selection + '#' + name for name in (
            'actualI2pCaptureSurvivesRetirementAndReopensOffline',
            'actualI2pChildRetiresParentAndReturnsToExactOfflineBytes')]
    elif selection == 'crypto.crab.app.purl.i2p.DnsVpnI2pSeedTest#originalFreshBootstrapUsesBoundSeedWhilePageSeedHintIsRefused':
        assert effective.get('purlDnsVpnI2pSeed') == 'true'
        assert effective.get('purlDnsVpnExpectedSdk') == os.environ['PURL_FIXTURE_SDK']
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        assert 'scripts/test-dns-seed.init.gradle' in sys.argv
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.DnsVpnI2pBootstrapTest#originalFreshBootstrapReachesRefusingGuardAndRetiresWithoutReset':
        assert effective.get('purlDnsVpnI2pBootstrap') == 'true'
        assert effective.get('purlDnsVpnExpectedSdk') == os.environ['PURL_FIXTURE_SDK']
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        assert 'scripts/test-dns-vpn.init.gradle' in sys.argv
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pOwnedTlsDeviceTest#validAndRejectedTlsUseActualI2pAdapterAndNativeEngine':
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pWriteInterruptionDeviceTest#interruptedOriginalNetDbWritePreservesAuthorityAndRefusesUnsafeReuse':
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pByteFenceDeviceTest#actualAggregateBytesRetireOriginalWorkerAndPreparation':
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pFirstUseDeviceTest#uncheckedFirstUseRefusesWithoutOwnershipAndAllowsExplicitRecovery':
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pSharedOwnersDeviceTest#realVisibleOwnersShareRejoinAndStopWithoutReplay':
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pDnsDeviceTest#realI2pHintsHaveDirectEngineAndResolverControls':
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest#largeTextLandscapeKeepsLocalizedStatusAndControlsReachable':
        assert effective.get('purlNetworkLayoutProbe') == 'true' and effective.get('purlExpectedSdk') == '36'
        assert (state / 'font-scale').read_text() == '1.6'
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        cases = [selection]
    elif selection.startswith(('crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest',
                               'crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest')):
        cases = [selection if '#' in selection else selection + '#example']
    elif selection == 'crypto.crab.app.purl.i2p.I2pAdverseDeviceTest':
        cases = [selection + '#' + name for name in (
            'screenOffRetiresOriginalGenerationWithoutReturnReplay',
            'networkLossAndReplacementRetireOriginalGenerationWithoutReplay')]
    elif selection in ('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestNetworkLossRetiresWithoutReplay',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestScreenOffRetiresWithoutReplay',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsExpiryWarnsAndStepRefusesWithoutReplay',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsNativeFormConsentDropAndStepsForwardOnlyOriginalPost',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedLogicalCapacityRefusesSeventeenthAndStopDisposesOriginalCallbacks',
                        'crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsWithoutDebuggerUsesOriginalTransportAndRetires'):
        assert effective.get('purlI2pDebugger') == 'true' and effective.get('purlI2pOwnedDebuggerNonce') == 'a'*32
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.i2p.I2pDebuggerDeviceTest#actualWorkerTimesDriveVisibleControlsWithoutAutomaticSendAndStopRetires':
        assert effective.get('purlI2pDebugger') == 'true'
        assert effective.get('purlI2pDebuggerExpectedSdk') in ('30','36')
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay':
        assert effective.get('purlTerminalProxyTrial') == 'true'
        assert 'notAnnotation' not in effective and 'annotation' not in effective
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.model.OwnedStoragePrerequisiteTest':
        cases = [selection + '#' + name for name in
                 ('nativeIdentityAndCooperativeFileRetirement', 'pinnedRollbackSettingsAndBoundedChurn')]
    elif ('TorNativeCompatibilityTest#' in selection or 'DeviceCompatibilityTest#' in selection
          or 'HiddenRouteWebViewTest#' in selection or 'I2pOfflineCompatibilityTest#' in selection
          or 'ScannerIsolationTest#' in selection or 'ViewerDestinationDeviceTest#' in selection
          or 'OwnedLibraryMemoryDeviceTest#' in selection):
        cases = [selection]
    elif selection == 'crypto.crab.app.purl.httpbounds.HttpBoundsDeviceTest':
        cases = [selection + '#hpackFieldLimitOverTls']
    elif selection == 'crypto.crab.app.purl.i2p.I2pHttpBoundsDeviceTest#selectedPrivateCallsUseOriginalI2pRouteAndRetire':
        assert effective.get('purlHttpI2pTrial') == 'true'
        assert effective.get('purlHttpI2pExpectedSdk') == '30'
        assert effective.get('purlHttpI2pNonce') == '1234567890abcdef1234567890abcdef'
        assert 'scripts/test-http-bounds-i2p.init.gradle' in sys.argv
        cases = [selection]
    else:
        cases = ['fixture.Test#example']
    if mode == 'xml-first-only': cases = cases[:1]
    if mode == 'xml-empty': cases = []
    if mode == 'xml-wrong-method': cases[0] = 'fixture.Wrong#unselected'
    if mode == 'xml-extra': cases.append('fixture.Extra#unselected')
    if mode == 'xml-duplicate': cases.append(cases[0])
    if mode == 'xml-replace-duplicate': cases[1] = cases[0]
    if mode == 'xml-owned-wrong-method':
        cases[0] = 'crypto.crab.app.purl.model.OwnedStoragePrerequisiteTest#unselected'
    root = ET.Element('testsuite', tests=str(len(cases)), failures='1' if mode == 'xml-fail' else '0',
                      errors='0', skipped='1' if mode == 'xml-skip' else '0')
    for selected in cases:
        classname, name = selected.split('#', 1)
        case = ET.SubElement(root, 'testcase', classname=classname, name=name)
        if mode in ('xml-skip', 'xml-lied-skip'): ET.SubElement(case, 'skipped')
        if mode == 'xml-lied-fail': ET.SubElement(case, 'failure')
        if mode == 'xml-lied-error': ET.SubElement(case, 'error')
    if mode == 'xml-count': root.set('tests', '0')
    if mode != 'xml-no-report': report.write_text(ET.tostring(root, encoding='unicode'))
    if mode == 'xml-stale': os.utime(report, (1, 1))
else:
    for relative in ('app/build/outputs/apk/debug/app-debug.apk',
                     'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'):
        apk = state / relative
        apk.parent.mkdir(parents=True, exist_ok=True)
        apk.write_bytes(b'fixture APK')
exit_code = 7 if mode == ('device-fail' if connected else 'build-fail') else 0
if connected:
    (state / 'device-exit-code').write_text(str(exit_code))
elif exit_code == 0:
    (state / 'build-finished').touch()
sys.exit(exit_code)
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
        self.env.pop('PURL_DNS_VPN_EXPECTED_SDK', None)
        self.env.pop('PURL_I2P_ARCHIVE_EXPECTED_SDK', None)
        self.env.pop('PURL_CAPTURE_EXPECTED_SDK', None)
        self.env.pop('PURL_TEST_SCOPE', None)
        self.env.pop('PURL_MIN_AVAILABLE_MIB', None)
        self.env.pop('PURL_TEST_GPU', None)
        self.env.pop('PURL_TEST_GUEST_PROFILE', None)
        self.env.pop('PURL_TEST_READ_ONLY', None)
        self.env.pop('PURL_TEST_CLASS', None)
        self.env.pop('PURL_LIBRARY_MEMORY_RECEIPT', None)
        self.env.pop('PURL_LIVE_DIRECT_ONLY', None)
        self.env.pop('PURL_LIVE_TOR_ONLY', None)
        self.env.pop('PURL_COMPATIBILITY_PRETEST', None)
        self.env.pop('PURL_I2P_EXPECTED_SDK', None)
        self.env.pop('PURL_FIXTURE_PROCESS_STOP', None)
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
                        PURL_FIXTURE_COMPATIBILITY='1' if profile in ('--compatibility', '--tor-compatibility') else '0',
                        PURL_FIXTURE_OWNED_STORAGE='1' if profile == '--owned-storage' else '0')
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

    def test_api30_wrapped_native_responsiveness_reaches_exact_device_checks(self):
        result = self.run_fixture('wrapped-boot-input')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'device-called').exists())
        evidence = next((self.root / '.scratch').glob('local-test-*/health.txt')).read_text()
        self.assertIn('wrapped modern responsive/drained channel', evidence)

    def test_cold_boot_input_can_finish_before_unchanged_health_gate(self):
        result = self.run_fixture('slow-boot-input')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'input-completed').exists())
        self.assertTrue((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'running').exists())

    def test_failed_initial_input_still_refuses_instrumentation_and_retires_guest(self):
        result = self.run_fixture('failed-boot-input')
        self.assertEqual(7, result.returncode, result.stdout + result.stderr)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'running').exists())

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

    def test_explicit_ordinary_method_is_passed_to_agp_and_verified(self):
        self.env['PURL_TEST_CLASS']='fixture.Test#example'
        result=self.run_fixture('success',profile='--full')
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        effective=json.loads((self.root/'effective-instrumentation-args.json').read_text())
        self.assertEqual('fixture.Test#example',effective['class'])
        self.assertIn('Instrumentation selection: fixture.Test#example',result.stdout)

    def test_explicit_ordinary_method_rejects_wrong_stale_missing_or_hidden_failure(self):
        self.env['PURL_TEST_CLASS']='fixture.Test#example'
        for mode in ('xml-wrong-method','xml-extra','xml-duplicate','xml-stale','xml-no-report',
                     'xml-lied-skip','xml-lied-fail','xml-lied-error','xml-count'):
            with self.subTest(mode=mode):
                for old in self.root.glob('app/build/outputs/androidTest-results/connected/debug/TEST*.xml'):
                    old.unlink()
                result=self.run_fixture(mode,profile='--full')
                self.assertNotEqual(0,result.returncode,result.stdout+result.stderr)

    def test_explicit_method_refuses_conflicting_profile_or_invalid_identifier_before_work(self):
        for selected,profile in [('fixture.Test#example','--smoke'),('fixture.Test,other.Test','--full')]:
            with self.subTest(selected=selected,profile=profile):
                self.env['PURL_TEST_CLASS']=selected
                result=self.run_fixture('success',profile=profile)
                self.assertNotEqual(0,result.returncode)
                self.assertFalse((self.root/'build-finished').exists())
                self.assertFalse((self.root/'emulator.pid').exists())

    def test_i2p_write_fault_exact_selection_and_observer(self):
        result = self.run_fixture('success', profile='--i2p-write-fault')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertIn('-read-only', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        nonce = effective.pop('purlI2pWriteFaultNonce')
        self.assertRegex(nonce, r'^[a-f0-9]{32}$')
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pWriteInterruptionDeviceTest#interruptedOriginalNetDbWritePreservesAuthorityAndRefusesUnsafeReuse',
                          'purlI2pWriteFault': 'true'}, effective)
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)

    def test_i2p_write_fault_missing_selection_or_observer_refuses(self):
        for mode in ('xml-skip', 'xml-wrong-method', 'xml-extra', 'xml-duplicate', 'write-observer-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-write-fault')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                expected = ('Actual upstream writer observer failed' if mode == 'write-observer-fail'
                            else 'Exact actual-I2P interrupted-write functional method missing')
                self.assertIn(expected, result.stderr)

    def test_i2p_parent_loss_manual_driver_and_failure(self):
        result = self.run_fixture('success', profile='--i2p-parent-loss')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertTrue((self.root / 'manual-parent-driver').exists())
        self.assertFalse((self.root / 'instrumentation-called').exists())
        self.assertIn('-read-only', (self.root / 'emulator-args').read_text().splitlines())
        result = self.run_fixture('parent-driver-fail', profile='--i2p-parent-loss')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Test emulator stopped.', result.stdout)

    def test_i2p_byte_fence_exact_selection_and_observer(self):
        result = self.run_fixture('success', profile='--i2p-byte-fence')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertRegex(effective.pop('purlI2pByteFenceNonce'), r'^[a-f0-9]{32}$')
        self.assertEqual({'class':'crypto.crab.app.purl.i2p.I2pByteFenceDeviceTest#actualAggregateBytesRetireOriginalWorkerAndPreparation',
                          'purlI2pByteFence':'true'}, effective)
        self.assertIn('-read-only', (self.root / 'emulator-args').read_text().splitlines())

    def test_i2p_byte_fence_missing_selection_or_observer_refuses(self):
        for mode in ('xml-skip','xml-extra','xml-duplicate','xml-wrong-method','byte-observer-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-byte-fence')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Actual socket byte-fence observer failed' if mode=='byte-observer-fail'
                              else 'Exact actual aggregate byte-fence check did not pass', result.stderr)

    def test_i2p_first_use_exact_disposable_selection(self):
        result = self.run_fixture('success', profile='--i2p-first-use')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('-read-only', (self.root / 'emulator-args').read_text().splitlines())
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pFirstUseDeviceTest#uncheckedFirstUseRefusesWithoutOwnershipAndAllowsExplicitRecovery',
                          'purlI2pFirstUse': 'true'}, effective)

    def test_i2p_first_use_failed_or_conflicting_selection_refuses(self):
        for mode in ('xml-skip', 'xml-wrong-method', 'xml-extra', 'xml-duplicate'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-first-use')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Exact first-use consent/recovery method missing', result.stderr)
        (self.root / 'device-called').unlink(missing_ok=True)
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--i2p-first-use')
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.root / 'device-called').exists())

    def test_i2p_shared_owners_exact_disposable_selection(self):
        result = self.run_fixture('success', profile='--i2p-shared-owners')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertIn('-read-only', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pSharedOwnersDeviceTest#realVisibleOwnersShareRejoinAndStopWithoutReplay',
                          'purlI2pSharedOwners': 'true'}, effective)
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)

    def test_i2p_shared_owners_missing_or_conflicting_selection_refuses(self):
        for mode in ('xml-skip', 'xml-wrong-method', 'xml-extra', 'xml-duplicate'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-shared-owners')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Exact actual-I2P shared-owner functional method missing', result.stderr)
        (self.root / 'device-called').unlink(missing_ok=True)
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--i2p-shared-owners')
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.root / 'device-called').exists())

    def test_i2p_dns_exact_selection_and_capture(self):
        result = self.run_fixture('success', profile='--i2p-dns')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertIn('-read-only', args)
        self.assertEqual('i2p-ethernet.pcap', Path(args[args.index('-tcpdump') + 1]).name)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pDnsDeviceTest#realI2pHintsHaveDirectEngineAndResolverControls',
                          'purlI2pDns': 'true'}, effective)
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)

    def test_i2p_dns_missing_or_conflicting_selection_refuses(self):
        for mode in ('xml-skip', 'xml-wrong-method', 'xml-extra', 'xml-duplicate'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-dns')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Exact actual-I2P DNS functional method missing', result.stderr)
        (self.root / 'device-called').unlink(missing_ok=True)
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--i2p-dns')
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.root / 'device-called').exists())

    def test_i2p_adverse_uses_disposable_overlay_capture_and_exact_selection(self):
        result = self.run_fixture('success', profile='--i2p-adverse')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertIn('-read-only', args)
        capture = Path(args[args.index('-tcpdump') + 1])
        self.assertEqual('i2p-ethernet.pcap', capture.name)
        self.assertEqual(self.root / '.scratch', capture.parent.parent)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pAdverseDeviceTest',
                          'purlI2pAdverse': 'true'}, effective)
        self.assertIn('Device results: 2 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)

    def test_i2p_adverse_missing_or_skipped_method_refuses(self):
        for mode in ('xml-first-only', 'xml-skip', 'xml-wrong-method', 'xml-extra', 'xml-replace-duplicate'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-adverse')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Exact disposable I2P adverse methods missing', result.stderr)

    def test_i2p_adverse_conflicting_selection_never_boots(self):
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--i2p-adverse')
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_owned_tls_forms_exact_selection_and_disposable_overlay(self):
        self.write('owned-tls.init.gradle', '// local fixture profile\n')
        self.env['PURL_I2P_TLS_PROFILE'] = str(self.root / 'owned-tls.init.gradle')
        result = self.run_fixture('success', profile='--i2p-owned-tls')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertIn('-read-only', args)
        self.assertIn('-tcpdump', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pOwnedTlsDeviceTest#validAndRejectedTlsUseActualI2pAdapterAndNativeEngine',
                          'purlI2pOwnedTls': 'true'}, effective)
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)

    def test_owned_tls_forms_refuses_missing_skipped_or_extra_methods(self):
        self.write('owned-tls.init.gradle', '// local fixture profile\n')
        self.env['PURL_I2P_TLS_PROFILE'] = str(self.root / 'owned-tls.init.gradle')
        for mode in ('xml-empty', 'xml-skip', 'xml-extra'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-owned-tls')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Exact combined owned TLS/form functional method missing', result.stderr)

    def test_dns_i2p_seed_exact_diagnostic_selection_cell_and_cleanup(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        result = self.run_fixture('success', profile='--dns-vpn-i2p-seed')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class':'crypto.crab.app.purl.i2p.DnsVpnI2pSeedTest#originalFreshBootstrapUsesBoundSeedWhilePageSeedHintIsRefused',
                          'purlDnsVpnI2pSeed':'true', 'purlDnsVpnExpectedSdk':'30'}, effective)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual('2', args[args.index('-cores') + 1]); self.assertEqual('2048', args[args.index('-memory') + 1])
        self.assertIn('-read-only', args); self.assertIn('-tcpdump', args)
        self.assertIn(':app:clean', (self.root / 'build-args').read_text())
        self.assertIn('scripts/test-dns-seed.init.gradle', (self.root / 'build-args').read_text())
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
        self.assertFalse((self.root / 'dns-seed-analysis-called').exists())

    def test_dns_i2p_seed_observation_exact_trace_and_analysis(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30', PURL_DNS_SEED_OBSERVATION='1')
        result=self.run_fixture('success',profile='--dns-vpn-i2p-seed')
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        self.assertTrue((self.root/'dns-seed-analysis-called').exists())
        run=next((self.root/'.scratch').glob('local-test-*'))
        self.assertIn('expanded_seed_observation=true',(run/'dns-seed-observation-mode.txt').read_text())
        self.assertTrue(json.loads((run/'dns-sends.health.json').read_text())['pinned_seed'])

    def test_dns_i2p_seed_observation_option_is_strict(self):
        self.env['PURL_DNS_SEED_OBSERVATION']='0'
        self.assertNotEqual(0,self.run_fixture('success',profile='--dns-vpn-i2p-seed').returncode)
        self.assertFalse((self.root/'build-called').exists())
        self.env['PURL_DNS_SEED_OBSERVATION']='1'
        self.assertNotEqual(0,self.run_fixture('success',profile='--full').returncode)
        self.assertFalse((self.root/'build-called').exists())

    def test_dns_i2p_seed_observer_rejection_cannot_pass(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30', PURL_DNS_SEED_OBSERVATION='1')
        result=self.run_fixture('dns-seed-observer-fail', profile='--dns-vpn-i2p-seed')
        self.assertNotEqual(0,result.returncode)
        self.assertTrue((self.root/'dns-seed-analysis-called').exists(),result.stdout+result.stderr)
        self.assertFalse((self.root/'running').exists())

    def test_dns_i2p_seed_wrong_missing_skipped_extra_stale_hidden_failure_refuses(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        for mode in ('xml-empty','xml-wrong-method','xml-skip','xml-extra','xml-duplicate','xml-stale','xml-lied-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--dns-vpn-i2p-seed')
                self.assertNotEqual(0,result.returncode,result.stdout+result.stderr)

    def test_dns_i2p_seed_wrong_actual_cell_refuses_before_instrumentation(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='36')
        result = self.run_fixture('success', profile='--dns-vpn-i2p-seed')
        self.assertNotEqual(0,result.returncode); self.assertIn('Guest SDK differs from required DNS/I2P bootstrap cell',result.stderr)
        self.assertFalse((self.root / 'device-called').exists())

    def test_dns_i2p_seed_invalid_or_conflicting_selection_refuses(self):
        for sdk in ('','26','29','37','30,class=other'):
            with self.subTest(sdk=sdk):
                self.env['PURL_DNS_VPN_EXPECTED_SDK']=sdk
                result = self.run_fixture('success', profile='--dns-vpn-i2p-seed')
                self.assertNotEqual(0,result.returncode); self.assertFalse((self.root / 'build-called').exists())
        self.env['PURL_DNS_VPN_EXPECTED_SDK']='30'
        for key in ('class','annotation','notAnnotation'):
            with self.subTest(key=key):
                self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'+key]='fixture.Other'
                result = self.run_fixture('success', profile='--dns-vpn-i2p-seed')
                self.assertNotEqual(0,result.returncode); self.assertFalse((self.root / 'build-called').exists())
                self.env.pop('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'+key)

    def test_dns_i2p_bootstrap_exact_diagnostic_selection_cell_and_cleanup(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        result = self.run_fixture('success', profile='--dns-vpn-i2p-bootstrap')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class':'crypto.crab.app.purl.i2p.DnsVpnI2pBootstrapTest#originalFreshBootstrapReachesRefusingGuardAndRetiresWithoutReset',
                          'purlDnsVpnI2pBootstrap':'true', 'purlDnsVpnExpectedSdk':'30'}, effective)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual('2', args[args.index('-cores') + 1]); self.assertEqual('2048', args[args.index('-memory') + 1])
        self.assertIn('-read-only', args); self.assertIn('-tcpdump', args)
        self.assertIn(':app:clean', (self.root / 'build-args').read_text())
        self.assertIn('scripts/test-dns-vpn.init.gradle', (self.root / 'build-args').read_text())
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)

    def test_dns_i2p_bootstrap_wrong_missing_skipped_extra_stale_hidden_failure_refuses(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        for mode in ('xml-empty','xml-wrong-method','xml-skip','xml-extra','xml-duplicate','xml-stale','xml-lied-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--dns-vpn-i2p-bootstrap')
                self.assertNotEqual(0,result.returncode,result.stdout+result.stderr)

    def test_dns_i2p_bootstrap_wrong_actual_cell_refuses_before_instrumentation(self):
        self.env.update(PURL_DNS_VPN_EXPECTED_SDK='30', PURL_FIXTURE_SDK='36')
        result = self.run_fixture('success', profile='--dns-vpn-i2p-bootstrap')
        self.assertNotEqual(0,result.returncode); self.assertIn('Guest SDK differs from required DNS/I2P bootstrap cell',result.stderr)
        self.assertFalse((self.root / 'device-called').exists())

    def test_dns_i2p_bootstrap_invalid_or_conflicting_selection_refuses(self):
        for sdk in ('','26','29','37','30,class=other'):
            with self.subTest(sdk=sdk):
                self.env['PURL_DNS_VPN_EXPECTED_SDK']=sdk
                result = self.run_fixture('success', profile='--dns-vpn-i2p-bootstrap')
                self.assertNotEqual(0,result.returncode); self.assertFalse((self.root / 'build-called').exists())
        self.env['PURL_DNS_VPN_EXPECTED_SDK']='30'
        for key in ('class','annotation','notAnnotation'):
            with self.subTest(key=key):
                self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'+key]='fixture.Other'
                result = self.run_fixture('success', profile='--dns-vpn-i2p-bootstrap')
                self.assertNotEqual(0,result.returncode); self.assertFalse((self.root / 'build-called').exists())
                self.env.pop('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'+key)

    def test_i2p_archive_exact_ordinary_filter_cell_and_owned_cleanup(self):
        self.env.update(PURL_I2P_ARCHIVE_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        result = self.run_fixture('success', profile='--i2p-archive')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.i2p.I2pArchiveDeviceTest',
                          'purlI2pArchive': 'true', 'purlI2pArchiveExpectedSdk': '30'}, effective)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual('2', args[args.index('-cores') + 1])
        self.assertEqual('2048', args[args.index('-memory') + 1]); self.assertIn('-read-only', args)
        self.assertIn('Device results: 2 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
        self.assertIn('sdk=30', next((self.root / '.scratch').glob('local-test-*/i2p-archive-cell.txt')).read_text())
        self.assertTrue(next((self.root / '.scratch').glob('local-test-*/pretest-am-anr.txt')).exists())
        self.assertNotIn('scripts/test-archive-capture.init.gradle', (self.root / 'build-args').read_text())

    def test_i2p_archive_missing_wrong_skipped_extra_stale_or_hidden_failure_refuses(self):
        self.env.update(PURL_I2P_ARCHIVE_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        for mode in ('xml-empty', 'xml-first-only', 'xml-wrong-method', 'xml-replace-duplicate', 'xml-skip', 'xml-extra', 'xml-stale', 'xml-lied-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-archive')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)

    def test_i2p_archive_wrong_actual_cell_refuses_before_instrumentation(self):
        self.env.update(PURL_I2P_ARCHIVE_EXPECTED_SDK='30', PURL_FIXTURE_SDK='36')
        result = self.run_fixture('success', profile='--i2p-archive')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Guest SDK differs from required I2P archive cell', result.stderr)
        self.assertFalse((self.root / 'device-called').exists())

    def test_i2p_archive_invalid_or_conflicting_selection_refuses_before_work(self):
        for sdk in ('', '26', '29', '37', '30,class=other'):
            with self.subTest(sdk=sdk):
                self.env['PURL_I2P_ARCHIVE_EXPECTED_SDK'] = sdk
                result = self.run_fixture('success', profile='--i2p-archive')
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root / 'build-called').exists())
        self.env['PURL_I2P_ARCHIVE_EXPECTED_SDK'] = '30'
        for key in ('class', 'annotation', 'notAnnotation'):
            with self.subTest(key=key):
                name = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.' + key
                self.env[name] = 'other.Selection'
                result = self.run_fixture('success', profile='--i2p-archive')
                self.env.pop(name)
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root / 'build-called').exists())

    def test_native_capture_profiles_keep_exact_cell_selection_and_host_limits(self):
        for sdk, cores, memory in [('30', '2', '2048'), ('36', '4', '3072')]:
            with self.subTest(sdk=sdk):
                self.env.update(PURL_CAPTURE_EXPECTED_SDK=sdk, PURL_FIXTURE_SDK=sdk)
                result = self.run_fixture('success', profile='--archive-capture')
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                args = (self.root / 'emulator-args').read_text().splitlines()
                self.assertEqual(cores, args[args.index('-cores') + 1])
                self.assertEqual(memory, args[args.index('-memory') + 1])
                self.assertIn('-read-only', args)
                effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
                self.assertEqual({'class': 'crypto.crab.app.purl.ui.web.ArchiveNativeCaptureTest',
                                  'purlArchiveCapture': 'true', 'purlArchiveCaptureExpectedSdk': sdk}, effective)
                self.assertIn('Device results: 4 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
                limits = next((self.root / '.scratch').glob('local-test-*/limits.txt')).read_text()
                self.assertIn('memory.high=5368709120', limits)
                self.assertIn('memory.max=6442450944', limits)
                self.assertIn('memory.swap.max=536870912', limits)
                self.assertIn('cpu.max=300000 100000', limits)
                self.assertTrue(next((self.root / '.scratch').glob('local-test-*/pretest-am-anr.txt')).exists())

    def test_native_capture_missing_skipped_extra_duplicate_or_hidden_failure_refuses(self):
        self.env.update(PURL_CAPTURE_EXPECTED_SDK='30', PURL_FIXTURE_SDK='30')
        for mode in ('xml-first-only', 'xml-skip', 'xml-extra', 'xml-duplicate', 'xml-lied-fail', 'xml-stale'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--archive-capture')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)

    def test_native_capture_invalid_cell_refuses_before_work(self):
        for sdk in ('', '26', '29', '37', '30,class=other'):
            with self.subTest(sdk=sdk):
                self.env['PURL_CAPTURE_EXPECTED_SDK'] = sdk
                result = self.run_fixture('success', profile='--archive-capture')
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator-args').exists())

    def test_authorized_guest_profile_preserves_host_limits(self):
        self.env['PURL_TEST_GUEST_PROFILE'] = '3072x4'
        result = self.run_fixture('success')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual('4', args[args.index('-cores') + 1])
        self.assertEqual('3072', args[args.index('-memory') + 1])
        limits = next((self.root / '.scratch').glob('local-test-*/limits.txt')).read_text()
        self.assertIn('memory.high=5368709120', limits)
        self.assertIn('memory.max=6442450944', limits)
        self.assertIn('memory.swap.max=536870912', limits)
        self.assertTrue(next((self.root / '.scratch').glob('local-test-*/pretest-am-anr.txt')).exists())

    def test_unknown_guest_profile_refuses_before_build_or_launch(self):
        self.env['PURL_TEST_GUEST_PROFILE'] = '4096x8'
        result = self.run_fixture('success')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('PURL_TEST_GUEST_PROFILE must be unset or 3072x4', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_owned_debugger_refuses_partial_or_foreign_or_conflicting_selection(self):
        selected='crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger'
        profile=self.root/'.scratch/owned/profile';profile.mkdir(parents=True)
        (profile/'manifest.json').write_text(json.dumps(dict(kind='p053-owned-debugger',nonce='a'*32)))
        valid=dict(PURL_TEST_CLASS=selected,PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly',PURL_I2P_DEBUGGER_PROFILE=str(profile))
        for changed in ({'PURL_TEST_CLASS':selected.split('#')[0]}, {'PURL_TEST_READ_ONLY':''},
                        {'PURL_TEST_CLASS':selected.split('#')[0]+'#unselectedMethod'},
                        {'PURL_TEST_CLASS':selected+',crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestNetworkLossRetiresWithoutReplay'},
                        {'PURL_TEST_AVD':'Medium_Phone_API_36.0'}, {'PURL_TEST_CLASS':'fixture.Test#example'},
                        {'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlI2pOwnedDebuggerNonce':'b'*32}):
            with self.subTest(changed=changed):
                self.env.update(valid);self.env.update(changed)
                result=self.run_fixture('success',profile='--full')
                self.assertNotEqual(0,result.returncode)
                expected='Invalid PURL_TEST_CLASS.' if ',' in changed.get('PURL_TEST_CLASS','') else 'Owned I2P debugger'
                self.assertIn(expected,result.stderr)
                self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())
                self.env.pop('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlI2pOwnedDebuggerNonce',None)

    def test_owned_debugger_selects_one_method_profile_and_boot_before_peer_handoff(self):
        selected='crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger'
        self.assert_owned_debugger_selection(selected)

    def test_owned_debugger_selects_exact_paused_network_loss_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestNetworkLossRetiresWithoutReplay')

    def test_owned_debugger_selects_exact_paused_screen_off_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestScreenOffRetiresWithoutReplay')

    def test_owned_debugger_selects_exact_expiry_refusal_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsExpiryWarnsAndStepRefusesWithoutReplay')

    def test_owned_debugger_selects_exact_subresource_epoch_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay')

    def test_owned_debugger_selects_exact_native_form_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsNativeFormConsentDropAndStepsForwardOnlyOriginalPost')

    def test_owned_debugger_selects_exact_logical_capacity_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedLogicalCapacityRefusesSeventeenthAndStopDisposesOriginalCallbacks')

    def test_owned_debugger_selects_exact_transport_control_method(self):
        self.assert_owned_debugger_selection('crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsWithoutDebuggerUsesOriginalTransportAndRetires')

    def assert_owned_debugger_selection(self, selected):
        base=self.root/'.scratch/owned';profile=base/'profile';profile.mkdir(parents=True);(base/'host').mkdir()
        (profile/'manifest.json').write_text(json.dumps(dict(kind='p053-owned-debugger',nonce='a'*32)))
        self.env.update(PURL_TEST_CLASS=selected,PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly',PURL_I2P_DEBUGGER_PROFILE=str(profile))
        observations=[]
        def host_after_boot():
            end=time.monotonic()+10
            while not (profile/'runner-boot-ready.json').is_file() and time.monotonic()<end:time.sleep(0.01)
            if (profile/'runner-boot-ready.json').is_file():
                observations.append(not (self.root/'device-called').exists())
                (base/'host/ready').write_text('owned_debugger_i2p_session\n')
        peer=threading.Thread(target=host_after_boot);peer.start()
        result=self.run_fixture('success',profile='--full');peer.join(2)
        self.assertFalse(peer.is_alive());self.assertEqual([True],observations)
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        args=(self.root/'device-args').read_text();self.assertIn('class='+selected,args)
        self.assertIn('purlI2pOwnedDebuggerNonce='+'a'*32,args);self.assertIn('purlI2pDebuggerExpectedSdk=30',args)
        self.assertIn('test-i2p-owned-debugger.init.gradle',args);self.assertNotIn('notAnnotation=',args)
        self.assertTrue((profile/'runner-boot-ready.json').is_file());self.assertFalse((self.root/'running').exists())

    def test_owned_debugger_refuses_legacy_three_endpoint_ready_marker(self):
        selected='crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger'
        base=self.root/'.scratch/owned';profile=base/'profile';profile.mkdir(parents=True);(base/'host').mkdir()
        (profile/'manifest.json').write_text(json.dumps(dict(kind='p053-owned-debugger',nonce='a'*32)))
        (base/'host/ready').write_bytes(b'three_owned_i2p_sessions\n')
        self.env.update(PURL_TEST_CLASS=selected,PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly',PURL_I2P_DEBUGGER_PROFILE=str(profile))
        result=self.run_fixture('success',profile='--full')
        self.assertNotEqual(0,result.returncode)
        self.assertFalse((self.root/'device-called').exists());self.assertFalse((self.root/'running').exists())

    def test_i2p_debugger_requires_exact_isolated_owned_read_only_method(self):
        selected='crypto.crab.app.purl.i2p.I2pDebuggerDeviceTest#actualWorkerTimesDriveVisibleControlsWithoutAutomaticSendAndStopRetires'
        valid=dict(PURL_TEST_CLASS=selected,PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        for changed in ({'PURL_TEST_CLASS':selected.split('#')[0]}, {'PURL_TEST_READ_ONLY':''},
                        {'PURL_TEST_AVD':'Medium_Phone_API_36.0'},
                        {'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlI2pDebuggerExpectedSdk':'36'},
                        {'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.notAnnotation':'fixture.Annotation'}):
            with self.subTest(changed=changed):
                self.env.update(valid);self.env.update(changed)
                result=self.run_fixture('success',profile='--full')
                self.assertNotEqual(0,result.returncode)
                self.assertIn('I2P debugger composition',result.stderr)
                self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())
                self.env.pop('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlI2pDebuggerExpectedSdk',None)
                self.env.pop('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.notAnnotation',None)

    def test_i2p_debugger_exact_method_owns_arguments_and_stops_original_guest(self):
        selected='crypto.crab.app.purl.i2p.I2pDebuggerDeviceTest#actualWorkerTimesDriveVisibleControlsWithoutAutomaticSendAndStopRetires'
        self.env.update(PURL_TEST_CLASS=selected,PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        result=self.run_fixture('success',profile='--full')
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        args=(self.root/'device-args').read_text()
        self.assertIn('class='+selected,args);self.assertIn('purlI2pDebugger=true',args)
        self.assertIn('purlI2pDebuggerExpectedSdk=30',args);self.assertNotIn('notAnnotation=',args)
        self.assertEqual(1,(self.root/'emulator-args').read_text().splitlines().count('-read-only'))
        self.assertFalse((self.root/'running').exists())

    def test_terminal_proxy_refusal_requires_exact_isolated_owned_read_only_method(self):
        selected = 'crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay'
        valid = dict(PURL_TEST_CLASS=selected, PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        for changed in ({'PURL_TEST_CLASS':selected.split('#')[0]}, {'PURL_TEST_READ_ONLY':''},
                        {'PURL_TEST_AVD':'Medium_Phone_API_36.0'},
                        {'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.annotation':'fixture.Annotation'}):
            with self.subTest(changed=changed):
                self.env.update(valid); self.env.update(changed)
                result = self.run_fixture('success', profile='--full')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Terminal proxy refusal', result.stderr)
                self.assertFalse((self.root/'build-called').exists())
                self.assertFalse((self.root/'emulator.pid').exists())
                self.env.pop('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.annotation',None)

    def test_terminal_proxy_refusal_is_one_explicit_method_and_stops_original_guest(self):
        self.env.update(PURL_TEST_CLASS='crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay',
                        PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        result=self.run_fixture('success',profile='--full')
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        args=(self.root/'device-args').read_text()
        self.assertIn('class=crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay',args)
        self.assertIn('purlTerminalProxyTrial=true',args)
        self.assertNotIn('notAnnotation=',args)
        self.assertEqual(1,(self.root/'emulator-args').read_text().splitlines().count('-read-only'))
        self.assertFalse((self.root/'running').exists())

    def test_focused_ordinary_read_only_preserves_selector_and_health_guards(self):
        self.env['PURL_TEST_CLASS'] = 'fixture.Test#example'
        self.env['PURL_TEST_READ_ONLY'] = '1'
        result = self.run_fixture('success', profile='--full')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = (self.root / 'emulator-args').read_text().splitlines()
        self.assertEqual(1, args.count('-read-only'))
        self.assertNotIn('-wipe-data', args)
        self.assertNotIn('-tcpdump', args)
        self.assertIn('class=fixture.Test#example', (self.root / 'device-args').read_text())
        self.assertTrue(next((self.root / '.scratch').glob('local-test-*/pretest-am-anr.txt')).exists())
        self.assertFalse((self.root / 'running').exists())

    def test_invalid_or_unfocused_read_only_refuses_before_build_or_launch(self):
        for selected, value in (('fixture.Test#example', 'true'), ('', '1')):
            with self.subTest(selected=selected, value=value):
                self.env['PURL_TEST_CLASS'] = selected
                self.env['PURL_TEST_READ_ONLY'] = value
                result = self.run_fixture('success', profile='--full')
                self.assertNotEqual(0, result.returncode)
                self.assertIn('PURL_TEST_READ_ONLY', result.stderr)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())

    def test_read_only_live_profile_admits_only_owned_cells_and_retains_go_preflight(self):
        self.env['PURL_TEST_READ_ONLY']='1'
        self.env.pop('ORG_GRADLE_PROJECT_purlGoPath',None)
        for avd in ('Purl_P053_API30_ReadOnly','Purl_P053_API36_ReadOnly'):
            with self.subTest(avd=avd):
                self.env['PURL_TEST_AVD']=avd
                result=self.run_fixture('success',profile='--live-delivery')
                self.assertNotEqual(0,result.returncode)
                self.assertIn('Live peer requires ORG_GRADLE_PROJECT_purlGoPath',result.stderr)
                self.assertFalse((self.root/'build-called').exists())
                self.assertFalse((self.root/'emulator.pid').exists())
        self.env['PURL_TEST_AVD']='Medium_Phone_API_36.0'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('Read-only live delivery requires an owned P053',result.stderr)
        self.assertFalse((self.root/'build-called').exists())
        self.assertFalse((self.root/'emulator.pid').exists())

    def test_direct_live_flag_cannot_change_another_profile_or_skip_go_preflight(self):
        self.env['PURL_LIVE_DIRECT_ONLY']='1'
        result=self.run_fixture('success',profile='--full')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('PURL_LIVE_DIRECT_ONLY=1 requires --live-delivery',result.stderr)
        self.env.pop('ORG_GRADLE_PROJECT_purlGoPath',None)
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('Live peer requires ORG_GRADLE_PROJECT_purlGoPath',result.stderr)
        self.env['PURL_LIVE_DIRECT_ONLY']='true'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('PURL_LIVE_DIRECT_ONLY must be unset or 1',result.stderr)
        self.assertFalse((self.root/'build-called').exists())
        self.assertFalse((self.root/'emulator.pid').exists())

    def test_native_tor_live_subset_requires_owned_readonly_mode_and_retains_go_preflight(self):
        self.env['PURL_LIVE_TOR_ONLY']='1'
        for profile, readonly, avd, direct in (('--full','', 'Purl_P053_API30_ReadOnly',''),
                ('--live-delivery','', 'Purl_P053_API30_ReadOnly',''),
                ('--live-delivery','1', 'Medium_Phone_API_36.0',''),
                ('--live-delivery','1', 'Purl_P053_API30_ReadOnly','1')):
            with self.subTest(profile=profile,readonly=readonly,avd=avd,direct=direct):
                self.env.update(PURL_TEST_READ_ONLY=readonly,PURL_TEST_AVD=avd)
                self.env.pop('PURL_LIVE_DIRECT_ONLY',None)
                if direct:self.env['PURL_LIVE_DIRECT_ONLY']=direct
                result=self.run_fixture('success',profile=profile)
                self.assertNotEqual(0,result.returncode)
                self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())
        self.env.pop('PURL_LIVE_DIRECT_ONLY',None)
        self.env.update(PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        self.env.pop('ORG_GRADLE_PROJECT_purlGoPath',None)
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode);self.assertIn('Live peer requires ORG_GRADLE_PROJECT_purlGoPath',result.stderr)
        self.env['PURL_LIVE_TOR_ONLY']='true'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode);self.assertIn('PURL_LIVE_TOR_ONLY must be unset or 1',result.stderr)
        self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())

    def test_native_tor_live_subset_owns_sdk_argument_and_marker_discovery(self):
        self.env.update(PURL_LIVE_TOR_ONLY='1',PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API36_ReadOnly')
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlNativeTorLiveExpectedSdk']='30'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode);self.assertIn('owns purlNativeTorLiveExpectedSdk',result.stderr)
        self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())
        source=(RUNNER.parent.parent/'app/src/androidTest/java/crypto/crab/app/purl/ui/web/LiveDeliveryDeviceTest.java').read_text()
        names=re.findall(r'@NativeTorLiveCase\s+@Test public void (\w+)\(',source)
        self.assertEqual(['torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt',
                          'generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute'],names)
        lifecycle=re.findall(r'@NativeTorLiveCase\s+@TorLifecycleLiveCase\s+@Test public void (\w+)\(',source)
        self.assertEqual(['torLossBeforeAndAfterReceiptRetiresAndPreservesOriginalDecision'],lifecycle)
        general=re.findall(r'@GeneralFileLiveCase\s+@Test public void (\w+)\(',source)
        self.assertEqual({'documentPickerSendsEmptyAndMaximumFilesWithoutLibraryReview',
                          'generalFileReceiveAndMaximumExportPreserveEveryByteWithoutPreview'},set(general))

    def test_native_tor_lifecycle_requires_explicit_owned_tor_selection(self):
        self.env['PURL_LIVE_TOR_LIFECYCLE_ONLY']='1'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('Tor lifecycle-only requires the owned read-only Tor-only profile',result.stderr)
        self.env['PURL_LIVE_TOR_LIFECYCLE_ONLY']='true'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('PURL_LIVE_TOR_LIFECYCLE_ONLY must be unset or 1',result.stderr)
        self.env.update(PURL_LIVE_TOR_LIFECYCLE_ONLY='1',PURL_LIVE_TOR_ONLY='1',
                        PURL_TEST_READ_ONLY='1',PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        self.env.pop('ORG_GRADLE_PROJECT_purlGoPath',None)
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('Live peer requires ORG_GRADLE_PROJECT_purlGoPath',result.stderr)
        self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())

    def test_general_live_subset_requires_direct_selection_and_retains_go_preflight(self):
        self.env['PURL_LIVE_GENERAL_ONLY']='1'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('General-only requires the exact live Direct profile',result.stderr)
        self.env['PURL_LIVE_GENERAL_ONLY']='true'
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('PURL_LIVE_GENERAL_ONLY must be unset or 1',result.stderr)
        self.env.update(PURL_LIVE_GENERAL_ONLY='1',PURL_LIVE_DIRECT_ONLY='1')
        self.env.pop('ORG_GRADLE_PROJECT_purlGoPath',None)
        result=self.run_fixture('success',profile='--live-delivery')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('Live peer requires ORG_GRADLE_PROJECT_purlGoPath',result.stderr)
        self.assertFalse((self.root/'build-called').exists());self.assertFalse((self.root/'emulator.pid').exists())

    def test_live_xml_requires_exact_direct_subset_and_exact_full_default(self):
        import xml.etree.ElementTree as ET
        script=RUNNER.read_text().split('# A successful Gradle exit',1)[1].split("<<'PY'\n",1)[1].split('\nPY',1)[0]
        names={'directEmptySmallMaximumOpaqueAndRawStayExactAndFresh',
               'declineCancelExpiryAndMalformedNeverPublish',
               'torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt',
               'opaqueExportRequiresWarningCreatesNewExactCopyAndPreservesCancelledOrFailedDecision',
               'directSelectedPostUsesActualEntryOfferClosedReceiptAndNativePreview',
               'receiverAbsoluteAndNoProgressRetireOriginalOperationWithoutPublishing',
               'documentPickerSendsEmptyAndMaximumFilesWithoutLibraryReview',
               'generalFileReceiveAndMaximumExportPreserveEveryByteWithoutPreview',
               'generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute'}
        native={'torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt',
                'generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute'}
        direct=names-native
        general={'documentPickerSendsEmptyAndMaximumFilesWithoutLibraryReview',
                 'generalFileReceiveAndMaximumExportPreserveEveryByteWithoutPreview'}
        lifecycle={'torLossBeforeAndAfterReceiptRetiresAndPreservesOriginalDecision'}
        # Class discovery must match the peer matrix before instrumentation runs.
        source=(RUNNER.parent.parent/'app/src/androidTest/java/crypto/crab/app/purl/ui/web/LiveDeliveryDeviceTest.java').read_text()
        discovered=set(re.findall(r'@Test\s+public void (\w+)\(',source))
        excluded=set(re.findall(r'\$live_excluded#(\w+)',RUNNER.read_text()))
        self.assertEqual(discovered-(names|lifecycle),excluded)
        self.assertEqual(names|lifecycle,discovered-excluded)
        directory=self.root/'xml';directory.mkdir()
        def check(methods,selected,expected,skip=False,nativeOnly=False,wrongClass=False,generalOnly=False,lifecycleOnly=False):
            root=ET.Element('testsuite',tests=str(len(methods)),failures='0',errors='0',skipped='0')
            for index,name in enumerate(methods):
                child=ET.SubElement(root,'testcase',classname='fixture.Wrong' if wrongClass else 'crypto.crab.app.purl.ui.web.LiveDeliveryDeviceTest',name=name)
                if skip and index==0:ET.SubElement(child,'skipped')
            ET.ElementTree(root).write(directory/'TEST-live.xml')
            env=self.env.copy()
            if selected:env['PURL_LIVE_DIRECT_ONLY']='1'
            else:env.pop('PURL_LIVE_DIRECT_ONLY',None)
            if nativeOnly:env['PURL_LIVE_TOR_ONLY']='1'
            else:env.pop('PURL_LIVE_TOR_ONLY',None)
            if generalOnly:env['PURL_LIVE_GENERAL_ONLY']='1'
            else:env.pop('PURL_LIVE_GENERAL_ONLY',None)
            if lifecycleOnly:env['PURL_LIVE_TOR_LIFECYCLE_ONLY']='1'
            else:env.pop('PURL_LIVE_TOR_LIFECYCLE_ONLY',None)
            result=subprocess.run([sys.executable,'-c',script,str(directory),'--live-delivery','0',''],env=env,capture_output=True,text=True,timeout=5)
            self.assertEqual(expected,result.returncode==0,result.stdout+result.stderr)
        check(sorted(direct),True,True)
        check(sorted(names),False,True)
        check(sorted(names),True,False)
        check(sorted(direct),False,False)
        check(sorted(direct)[:-1],True,False)
        check(sorted(direct)[:-1]+['wrongMethod'],True,False)
        check(sorted(direct)[:-1]+[sorted(direct)[0]],True,False)
        check(sorted(direct),True,False,skip=True)
        check(sorted(native),False,True,nativeOnly=True)
        check(sorted(names),False,False,nativeOnly=True)
        check(sorted(direct),False,False,nativeOnly=True)
        check([],False,False,nativeOnly=True)
        check(sorted(native)*2,False,False,nativeOnly=True)
        check(['wrongMethod'],False,False,nativeOnly=True)
        check(sorted(native),False,False,nativeOnly=True,wrongClass=True)
        check(sorted(native),False,False,nativeOnly=True,skip=True)
        check(sorted(direct),True,False,nativeOnly=True)
        check(sorted(names|lifecycle),False,False)
        check(sorted(native|lifecycle),False,False,nativeOnly=True)
        for methods,selected,options in ((general,True,{'generalOnly':True}),
                                        (lifecycle,False,{'nativeOnly':True,'lifecycleOnly':True})):
            with self.subTest(selection=options):
                check(sorted(methods),selected,True,**options)
                check([],selected,False,**options)
                check(sorted(methods)[:-1],selected,False,**options)
                check(sorted(methods)+['wrongMethod'],selected,False,**options)
                check(sorted(methods)*2,selected,False,**options)
                check(sorted(methods),selected,False,skip=True,**options)
                check(sorted(methods),selected,False,wrongClass=True,**options)
                check(sorted(names),selected,False,**options)

    def test_only_exact_provider_onion_privacy_and_layout_checks_omit_ordinary_isolated_exclusion(self):
        owner = 'crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest'
        allowed = {owner + '#actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequest',
                   owner + '#actualProviderCapabilityControlsOnlineAdmission',
                   owner + '#torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect',
                   'crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest#largeTextLandscapeKeepsLocalizedStatusAndControlsReachable'}
        for requested in (*sorted(allowed), owner, 'fixture.Test#example',
                          owner + '#actualProviderCapabilityControlsOnlineAdmissionExtra',
                          owner + '#actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequestExtra',
                          owner + '#torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirectExtra',
                          'crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest#largeTextLandscapeKeepsLocalizedStatusAndControlsReachableExtra'):
            with self.subTest(requested=requested):
                for key in ('PURL_TEST_READ_ONLY', 'PURL_TEST_AVD',
                            'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'):
                    self.env.pop(key, None)
                if requested.endswith('#actualProviderCapabilityControlsOnlineAdmission'):
                    self.env.update(PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
                    self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'] = '30'
                if requested.endswith(('#torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect',
                                       '#largeTextLandscapeKeepsLocalizedStatusAndControlsReachable')):
                    self.env.update(PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API36_ReadOnly')
                    self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'] = '36'
                self.env['PURL_TEST_CLASS'] = requested
                result = self.run_fixture('success', profile='--full')
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                args = (self.root / 'device-args').read_text()
                self.assertIn('class=' + requested, args)
                self.assertEqual(requested not in allowed, 'notAnnotation=' in args)

    def test_exact_provider_forwards_explicit_sdk_for_each_owned_cell(self):
        for sdk in ('30', '36'):
            with self.subTest(sdk=sdk):
                self.env.update(PURL_TEST_CLASS='crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualProviderCapabilityControlsOnlineAdmission',
                                PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API' + sdk + '_ReadOnly')
                self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'] = sdk
                result = self.run_fixture('success', profile='--full')
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
                self.assertEqual(sdk, effective['purlExpectedSdk'])
                self.assertNotIn('notAnnotation', effective)

    def test_exact_provider_refuses_absent_foreign_or_mismatched_sdk_before_work(self):
        self.env['PURL_TEST_CLASS'] = 'crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualProviderCapabilityControlsOnlineAdmission'
        key = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'
        for sdk, avd, readonly, profile in ((None, 'Purl_P053_API30_ReadOnly', '1', '--full'),
                ('26', 'Purl_P053_API30_ReadOnly', '1', '--full'),
                ('30', 'Purl_P053_API36_ReadOnly', '1', '--full'),
                ('36', 'Medium_Phone_API_36.0', '1', '--full'),
                ('30', 'Purl_P053_API30_ReadOnly', '', '--full'),
                ('30', 'Purl_P053_API30_ReadOnly', '1', '--release')):
            with self.subTest(sdk=sdk, avd=avd, readonly=readonly, profile=profile):
                self.env.update(PURL_TEST_AVD=avd, PURL_TEST_READ_ONLY=readonly)
                self.env.pop(key, None)
                if sdk is not None: self.env[key] = sdk
                result = self.run_fixture('success', profile=profile)
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Provider admission', result.stderr)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())

    def test_exact_privacy_notice_forwards_sdk36(self):
        self.env.update(PURL_TEST_CLASS='crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect',
                        PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API36_ReadOnly')
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'] = '36'
        result = self.run_fixture('success', profile='--full')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('36', effective['purlExpectedSdk'])
        self.assertNotIn('notAnnotation', effective)

    def test_exact_privacy_notice_refuses_wrong_or_missing_cell_before_work(self):
        self.env['PURL_TEST_CLASS'] = 'crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect'
        key = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'
        for sdk, avd, readonly, profile in ((None, 'Purl_P053_API36_ReadOnly', '1', '--full'),
                ('30', 'Purl_P053_API30_ReadOnly', '1', '--full'),
                ('36', 'Purl_P053_API30_ReadOnly', '1', '--full'),
                ('36', 'Medium_Phone_API_36.0', '1', '--full'),
                ('36', 'Purl_P053_API36_ReadOnly', '', '--full'),
                ('36', 'Purl_P053_API36_ReadOnly', '1', '--release')):
            with self.subTest(sdk=sdk, avd=avd, readonly=readonly, profile=profile):
                self.env.update(PURL_TEST_AVD=avd, PURL_TEST_READ_ONLY=readonly)
                self.env.pop(key, None)
                if sdk is not None: self.env[key] = sdk
                result = self.run_fixture('success', profile=profile)
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Privacy notice check', result.stderr)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())

    NETWORK_LAYOUT = 'crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest#largeTextLandscapeKeepsLocalizedStatusAndControlsReachable'

    def select_network_layout(self):
        self.env.update(PURL_TEST_CLASS=self.NETWORK_LAYOUT, PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API36_ReadOnly')
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'] = '36'

    def test_exact_network_layout_owns_font_until_original_cleanup(self):
        self.select_network_layout()
        result = self.run_fixture('success', profile='--full')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('true', args['purlNetworkLayoutProbe']); self.assertEqual('36', args['purlExpectedSdk'])
        self.assertNotIn('notAnnotation', args)
        self.assertEqual(['put 1.6', 'put 1.0', 'emu kill'], (self.root / 'font-events').read_text().splitlines())
        self.assertEqual('1.0', (self.root / 'font-scale').read_text())
        self.assertFalse((self.root / 'running').exists())

    def test_exact_network_layout_restores_absent_font_setting(self):
        self.select_network_layout()
        result = self.run_fixture('font-null', profile='--full')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(['put 1.6', 'delete', 'emu kill'], (self.root / 'font-events').read_text().splitlines())
        self.assertEqual('null', (self.root / 'font-scale').read_text())
        self.assertFalse((self.root / 'running').exists())

    def test_exact_network_layout_refuses_wrong_cell_or_foreign_flag_before_work(self):
        self.env['PURL_TEST_CLASS'] = self.NETWORK_LAYOUT
        key = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk'
        flag = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlNetworkLayoutProbe'
        for sdk, avd, readonly, profile, probe in ((None, 'Purl_P053_API36_ReadOnly', '1', '--full', None),
                ('30', 'Purl_P053_API30_ReadOnly', '1', '--full', None),
                ('36', 'Purl_P053_API30_ReadOnly', '1', '--full', None),
                ('36', 'Medium_Phone_API_36.0', '1', '--full', None),
                ('36', 'Purl_P053_API36_ReadOnly', '', '--full', None),
                ('36', 'Purl_P053_API36_ReadOnly', '1', '--release', None),
                ('36', 'Purl_P053_API36_ReadOnly', '1', '--full', 'true')):
            with self.subTest(sdk=sdk, avd=avd, readonly=readonly, profile=profile, probe=probe):
                self.env.update(PURL_TEST_AVD=avd, PURL_TEST_READ_ONLY=readonly)
                self.env.pop(key, None); self.env.pop(flag, None)
                if sdk is not None: self.env[key] = sdk
                if probe is not None: self.env[flag] = probe
                result = self.run_fixture('success', profile=profile)
                self.assertNotEqual(0, result.returncode); self.assertIn('Network layout check', result.stderr)
                self.assertFalse((self.root / 'build-called').exists()); self.assertFalse((self.root / 'emulator.pid').exists())

    def test_exact_network_layout_rejected_setup_still_restores_font(self):
        for mode in ('font-set-fails', 'font-set-ignored'):
            with self.subTest(mode=mode):
                for name in ('font-events', 'font-scale'): (self.root / name).unlink(missing_ok=True)
                self.select_network_layout()
                result = self.run_fixture(mode, profile='--full')
                self.assertNotEqual(0, result.returncode)
                self.assertEqual(['put 1.6', 'put 1.0', 'emu kill'], (self.root / 'font-events').read_text().splitlines())
                self.assertFalse((self.root / 'device-args').exists()); self.assertFalse((self.root / 'running').exists())

    def test_exact_network_layout_invalid_original_refuses_before_mutation(self):
        self.select_network_layout()
        result = self.run_fixture('font-invalid', profile='--full')
        self.assertNotEqual(0, result.returncode); self.assertIn('Invalid original', result.stderr)
        self.assertFalse((self.root / 'font-events').exists()); self.assertFalse((self.root / 'running').exists())

    def test_exact_network_layout_restore_failure_cannot_pass(self):
        self.select_network_layout()
        result = self.run_fixture('font-restore-fails', profile='--full')
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(['put 1.6', 'put 1.0', 'emu kill'], (self.root / 'font-events').read_text().splitlines())
        self.assertEqual('1.6', (self.root / 'font-scale').read_text()); self.assertFalse((self.root / 'running').exists())

    def test_exact_network_layout_skipped_xml_restores_font_and_refuses_acceptance(self):
        self.select_network_layout()
        result = self.run_fixture('xml-skip', profile='--full')
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(['put 1.6', 'put 1.0', 'emu kill'], (self.root / 'font-events').read_text().splitlines())
        self.assertFalse((self.root / 'running').exists())

    MEMORY_RECEIPT = 'crypto.crab.app.purl.model.OwnedLibraryMemoryDeviceTest#cancellationAfterOriginalReservationPreservesItsExactRetirementReceipt'

    def memory_receipt_selection(self):
        self.env.update(PURL_LIBRARY_MEMORY_RECEIPT='1', PURL_TEST_CLASS=self.MEMORY_RECEIPT,
                        PURL_TEST_READ_ONLY='1', PURL_TEST_AVD='Purl_P053_API30_ReadOnly')

    def test_memory_receipt_exact_opt_in_and_original_observer_cleanup(self):
        self.memory_receipt_selection()
        result=self.run_fixture('success',profile='--full',threshold='8192')
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        args=json.loads((self.root/'effective-instrumentation-args.json').read_text())
        self.assertEqual(self.MEMORY_RECEIPT,args['class'])
        self.assertEqual('true',args['purlLibraryMemoryReceipt'])
        self.assertRegex(args['purlLibraryMemoryNonce'],r'^[a-f0-9]{32}$')
        self.assertNotIn('notAnnotation',args)
        self.assertIn('-read-only',(self.root/'emulator-args').read_text())

    def test_memory_receipt_observer_failure_or_wrong_nonce_refuses(self):
        self.memory_receipt_selection()
        for mode in ('memory-observer-fail','memory-observer-wrong-nonce'):
            with self.subTest(mode=mode):
                result=self.run_fixture(mode,profile='--full',threshold='8192')
                self.assertNotEqual(0,result.returncode,result.stdout+result.stderr)
                self.assertTrue((self.root/'device-called').exists())

    def test_memory_receipt_invalid_scope_refuses_before_work(self):
        for key,value in [('PURL_LIBRARY_MEMORY_RECEIPT','true'),('PURL_TEST_CLASS','fixture.Test#example'),
                          ('PURL_TEST_READ_ONLY',''),('PURL_TEST_AVD','Medium_Phone_API_36.0'),
                          ('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.notAnnotation','fixture.Marker')]:
            with self.subTest(key=key):
                self.memory_receipt_selection();self.env[key]=value
                result=self.run_fixture('success',profile='--full',threshold='8192')
                self.assertNotEqual(0,result.returncode)
                self.assertFalse((self.root/'build-called').exists())
                self.assertFalse((self.root/'emulator.pid').exists())
                self.env.pop(key,None)

    def test_memory_receipt_remains_isolated_without_explicit_opt_in(self):
        self.env['PURL_TEST_CLASS']=self.MEMORY_RECEIPT
        result=self.run_fixture('success',profile='--full',threshold='8192')
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        args=json.loads((self.root/'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.tor.IsolatedTorProbe',args['notAnnotation'])
        self.assertNotIn('purlLibraryMemoryReceipt',args)
        self.assertFalse(list((self.root/'.scratch').glob('local-test-*/memory-receipt-observer')))

    def test_memory_receipt_floor_cannot_be_lowered(self):
        self.memory_receipt_selection()
        result=self.run_fixture('success',profile='--full',threshold='8191')
        self.assertNotEqual(0,result.returncode)
        self.assertIn('8192 MiB launch admission floor',result.stderr)
        self.assertFalse((self.root/'build-called').exists())
        self.assertFalse((self.root/'emulator.pid').exists())

    def http_bounds_selection(self):
        self.env.update(PURL_HTTP_BOUNDS_TRIAL='1', PURL_TEST_READ_ONLY='1',
                        PURL_TEST_CLASS='crypto.crab.app.purl.httpbounds.HttpBoundsDeviceTest',
                        PURL_TEST_AVD='Purl_P053_API30_ReadOnly')
        shutil.copy2(RUNNER.parent / 'test-http-bounds.init.gradle', self.root / 'scripts')
        # This fixture tests runner plumbing only; actual DEX/TLS admission is separate.
        self.write('scripts/probes/p053-http-android-verify.py', '''import pathlib,sys
pathlib.Path(sys.argv[2]).mkdir(parents=True,exist_ok=True)
pathlib.Path(sys.argv[2],sys.argv[1]+'-called').touch()
''')

    def test_http_bounds_exact_opt_in(self):
        self.http_bounds_selection()
        result = self.run_fixture('success', profile='--full', threshold='8192')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        args = json.loads((self.root/'effective-instrumentation-args.json').read_text())
        self.assertEqual('true', args['purlHttpBoundsTrial'])
        self.assertEqual(self.env['PURL_TEST_CLASS'], args['class'])
        self.assertNotIn('notAnnotation', args)
        self.assertIn('-read-only', (self.root/'emulator-args').read_text())
        self.assertTrue(list((self.root/'.scratch').glob('local-test-*/http-bounds/artifacts-called')))
        self.assertTrue(list((self.root/'.scratch').glob('local-test-*/http-bounds/results-called')))

    def test_http_bounds_invalid_scope_refuses_before_work(self):
        for key, value in [('PURL_HTTP_BOUNDS_TRIAL','true'), ('PURL_TEST_CLASS','fixture.Test'),
                           ('PURL_TEST_READ_ONLY',''), ('PURL_TEST_AVD','Medium_Phone_API_36.0'),
                           ('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.notAnnotation','fixture.Marker')]:
            with self.subTest(key=key):
                self.http_bounds_selection(); self.env[key] = value
                result = self.run_fixture('success', profile='--full', threshold='8192')
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root/'build-called').exists())
                self.assertFalse((self.root/'emulator.pid').exists())
                self.env.pop(key, None)

    def test_http_bounds_floor_cannot_be_lowered(self):
        self.http_bounds_selection()
        result = self.run_fixture('success', profile='--full', threshold='8191')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('8192 MiB launch admission floor', result.stderr)
        self.assertFalse((self.root/'build-called').exists())

    def http_i2p_selection(self):
        self.http_bounds_selection()
        self.env['PURL_HTTP_BOUNDS_TRIAL'] = 'i2p'
        self.env['PURL_TEST_CLASS'] = 'crypto.crab.app.purl.i2p.I2pHttpBoundsDeviceTest#selectedPrivateCallsUseOriginalI2pRouteAndRetire'
        profile = self.root / '.scratch/owned-http-i2p-profile'
        profile.mkdir(parents=True, exist_ok=True)
        (profile/'manifest.json').write_text(json.dumps(dict(nonce='1234567890abcdef1234567890abcdef')))
        self.env['PURL_HTTP_I2P_PROFILE'] = str(profile)
        shutil.copy2(RUNNER.parent/'test-http-bounds-i2p.init.gradle', self.root/'scripts')

    def test_http_i2p_exact_owned_selection(self):
        self.http_i2p_selection()
        observations = []
        def host_after_boot():
            profile = Path(self.env['PURL_HTTP_I2P_PROFILE'])
            end = time.monotonic() + 10
            while not (profile/'runner-boot-ready.json').is_file() and time.monotonic() < end:
                time.sleep(0.01)
            if (profile/'runner-boot-ready.json').is_file():
                observations.append(not (self.root/'device-called').exists())
                host = profile.parent/'host'; host.mkdir()
                (host/'ready').write_bytes(b'three_owned_i2p_sessions\n')
        peer = threading.Thread(target=host_after_boot); peer.start()
        result = self.run_fixture('success', profile='--full', threshold='8192')
        peer.join(11)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual([True], observations, 'Device producer waited for host readiness after healthy boot')
        args = json.loads((self.root/'effective-instrumentation-args.json').read_text())
        self.assertEqual('true', args['purlHttpI2pTrial'])
        self.assertEqual('30', args['purlHttpI2pExpectedSdk'])
        self.assertNotIn('notAnnotation', args)
        self.assertIn('-read-only', (self.root/'emulator-args').read_text())

    def test_http_i2p_refuses_foreign_selection_or_missing_profile(self):
        for key, value in [('PURL_TEST_CLASS','fixture.Test'), ('PURL_HTTP_I2P_PROFILE',''),
                           ('ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlHttpI2pNonce','foreign')]:
            with self.subTest(key=key):
                self.http_i2p_selection(); self.env[key] = value
                result = self.run_fixture('success', profile='--full', threshold='8192')
                self.assertNotEqual(0, result.returncode)
                self.assertFalse((self.root/'build-called').exists())
                self.assertFalse((self.root/'emulator.pid').exists())
                self.env.pop(key, None)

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

    def owned_storage_cell(self):
        self.write('scripts/test-owned-storage.init.gradle', '// fixture source-set hook\n')

    def test_owned_storage_exact_two_methods_build_before_guest_and_cleanup(self):
        self.owned_storage_cell()
        result = self.run_fixture('success', profile='--owned-storage')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('Device results: 2 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
        for phase in ('build', 'device'):
            args = (self.root / (phase + '-args')).read_text().splitlines()
            self.assertEqual(1, args.count('--init-script'))
            self.assertEqual('scripts/test-owned-storage.init.gradle', args[args.index('--init-script') + 1])
        build_args = (self.root / 'build-args').read_text().splitlines()
        self.assertTrue({':app:assembleDebug', ':app:assembleDebugAndroidTest',
                         ':app:testDebugUnitTest', ':app:lint'}.issubset(build_args))
        self.assertEqual(1, build_args.count('--tests'))
        self.assertEqual('crypto.crab.app.purl.model.OwnedContentLedgerTest',
                         build_args[build_args.index('--tests') + 1])
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual({'class': 'crypto.crab.app.purl.model.OwnedStoragePrerequisiteTest',
                          'purlOwnedStorageDiagnostic': 'true'}, effective)
        self.assertTrue((self.root / 'build-finished').exists())
        self.assertEqual('0', (self.root / 'device-exit-code').read_text())
        self.assertTrue((self.root / 'owned-storage-diagnostics-captured').exists())
        # Fake adb only accepts capture while its guest is still alive; run_fixture
        # separately requires actual process retirement before returning.
        self.assertEqual(1, len(list((self.root / '.scratch').glob('local-test-*/owned-storage-logcat.txt'))))

    def test_owned_storage_conflicting_filters_refuse_before_build(self):
        self.owned_storage_cell()
        prefix = 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'
        for key in ('class', 'annotation', 'notAnnotation'):
            with self.subTest(filter=key):
                self.env[prefix + key] = 'fixture.Other'
                try:
                    result = self.run_fixture('success', profile='--owned-storage')
                finally:
                    self.env.pop(prefix + key)
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Owned storage selection owns ' + key, result.stderr)
                self.assertFalse((self.root / 'build-called').exists())
                self.assertFalse((self.root / 'device-called').exists())
                self.assertFalse((self.root / 'emulator.pid').exists())

    def test_owned_storage_missing_hook_refuses_before_build(self):
        result = self.run_fixture('success', profile='--owned-storage')
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('Owned storage test source-set init script unavailable', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_owned_storage_rejects_inexact_xml_after_zero_gradle_exit(self):
        self.owned_storage_cell()
        for mode in ('xml-stale', 'xml-no-report', 'xml-empty', 'xml-first-only',
                     'xml-wrong-method', 'xml-owned-wrong-method', 'xml-extra',
                     'xml-duplicate', 'xml-replace-duplicate', 'xml-count',
                     'xml-skip', 'xml-lied-skip', 'xml-fail', 'xml-lied-fail', 'xml-lied-error'):
            with self.subTest(mode=mode):
                reports = self.root / 'app/build/outputs/androidTest-results/connected/debug'
                if reports.exists(): shutil.rmtree(reports)
                for marker in ('build-called', 'build-finished', 'device-called', 'device-exit-code',
                               'owned-storage-diagnostics-captured', 'ui-diagnostics-captured'):
                    (self.root / marker).unlink(missing_ok=True)
                result = self.run_fixture(mode, profile='--owned-storage')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertTrue((self.root / 'device-called').exists())
                self.assertEqual('0', (self.root / 'device-exit-code').read_text())
                if mode == 'xml-stale':
                    refusal = 'Stale focused device report'
                elif mode == 'xml-no-report':
                    refusal = 'No connected-test XML result was produced'
                elif mode == 'xml-fail':
                    refusal = 'Selected device checks did not all pass'
                else:
                    refusal = 'The exact two owned storage prerequisites did not both execute and pass'
                self.assertIn(refusal, result.stderr)
                self.assertTrue((self.root / 'owned-storage-diagnostics-captured').exists())
                self.assertTrue((self.root / 'ui-diagnostics-captured').exists())

    def i2p_cell(self):
        self.env['PURL_I2P_EXPECTED_SDK'] = '30'
        self.write('scripts/test-i2p-feasibility.init.gradle', '// fixture source-set hook\n')

    def test_i2p_profile_selects_exact_offline_cell_and_captures_before_cleanup(self):
        self.i2p_cell()
        result = self.run_fixture('success', profile='--i2p-feasibility')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        for phase in ('build', 'device'):
            args = (self.root / (phase + '-args')).read_text().splitlines()
            self.assertIn('scripts/test-i2p-feasibility.init.gradle', args)
            self.assertIn('-PpurlI2pFeasibility=true', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest#'
                         'pinnedClassesCryptoAndInternalManagerRemainOffline', effective['class'])
        self.assertEqual('true', effective['purlI2pFeasibility'])
        self.assertEqual('30', effective['purlI2pExpectedSdk'])
        self.assertTrue((self.root / 'i2p-diagnostics-captured').exists())
        self.assertIn('crypto.crab.app.purl.i2pfeasibility', (self.root / 'force-stopped').read_text())

    def test_i2p_missing_or_conflicting_cell_refuses_before_build(self):
        result = self.run_fixture('success', profile='--i2p-feasibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('PURL_I2P_EXPECTED_SDK', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.i2p_cell()
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--i2p-feasibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('I2P selection owns class', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())

    def test_i2p_missing_hook_refuses_before_build(self):
        self.env['PURL_I2P_EXPECTED_SDK'] = '30'
        result = self.run_fixture('success', profile='--i2p-feasibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('I2P source-set init script unavailable', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'emulator.pid').exists())

    def test_i2p_guest_mismatch_refuses_instrumentation_and_stops_emulator(self):
        self.i2p_cell()
        self.env['PURL_I2P_EXPECTED_SDK'] = '36'
        result = self.run_fixture('success', profile='--i2p-feasibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Guest SDK differs from required I2P cell', result.stderr)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertTrue((self.root / 'i2p-diagnostics-captured').exists())

    def test_i2p_wrong_missing_stale_or_skipped_results_refuse_success(self):
        self.i2p_cell()
        for mode in ('xml-wrong-method', 'xml-empty', 'xml-stale', 'xml-lied-skip',
                     'xml-extra', 'xml-duplicate'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-feasibility')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)

    def test_i2p_local_startup_selects_distinct_command_and_exact_method(self):
        self.i2p_cell()
        result = self.run_fixture('success', profile='--i2p-local-startup')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest#'
                         'realRouterLocalDestinationsExchangeWithoutNetwork', effective['class'])
        self.assertEqual('true', effective['purlI2pFeasibility'])
        self.assertEqual('true', effective['purlI2pLocalStartup'])
        self.assertEqual('30', effective['purlI2pExpectedSdk'])
        self.assertTrue((self.root / 'i2p-diagnostics-captured').exists())

    def test_i2p_local_startup_fatal_log_refuses_success_xml_and_stops_guest(self):
        self.i2p_cell()
        result = self.run_fixture('i2p-fatal', profile='--i2p-local-startup')
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
        self.assertIn('I2P generation log refused', result.stderr)
        admission = next((self.root / '.scratch').glob('local-test-*/i2p-startup-admission.json'))
        self.assertEqual('worker_android_runtime_error', json.loads(admission.read_text())['reason'])
        self.assertTrue((self.root / 'ui-diagnostics-captured').exists())

    def test_i2p_local_startup_missing_or_failed_log_cannot_pass(self):
        self.i2p_cell()
        for mode in ('i2p-log-missing', 'i2p-capture-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-local-startup')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
                self.assertTrue((self.root / 'ui-diagnostics-captured').exists())

    def i2p_process_stop_cell(self):
        self.i2p_cell()
        self.env['PURL_FIXTURE_PROCESS_STOP'] = '1'
        # Reuse the frozen parser's synthetic source-shaped receipt fixture only in fake adb.
        spec = importlib.util.spec_from_file_location('process_stop_fixture',
                RUNNER.parent / 'tests/test-i2p-process-stop-results.py')
        fixture = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(fixture)
        (self.root / 'process-stop-fixture.log').write_text(fixture.VALID)
        (self.root / 'process-stop-fixture-fatal.log').write_text(fixture.FATAL + fixture.EXCEPTION)

    def test_i2p_process_stop_selects_exact_new_command_and_admits_complete_records(self):
        self.i2p_process_stop_cell()
        result = self.run_fixture('success', profile='--i2p-process-stop')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        for phase in ('build', 'device'):
            args = (self.root / (phase + '-args')).read_text().splitlines()
            self.assertIn('scripts/test-i2p-feasibility.init.gradle', args)
            self.assertIn('-PpurlI2pFeasibility=true', args)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest#'
                         'realRouterLocalExchangeThenPrivateProcessStopWithoutNetwork', effective['class'])
        self.assertEqual('true', effective['purlI2pFeasibility'])
        self.assertEqual('true', effective['purlI2pProcessStop'])
        self.assertEqual('30', effective['purlI2pExpectedSdk'])
        self.assertNotIn('purlI2pLocalStartup', effective)
        receipt = next((self.root / '.scratch').glob('local-test-*/i2p-process-stop-admission.json'))
        admission = json.loads(receipt.read_text())
        self.assertTrue(admission['accepted'])
        self.assertEqual('accepted_process_stop_diagnostic_records', admission['outcome'])
        self.assertTrue((self.root / 'i2p-diagnostics-captured').exists())
        self.assertIn('crypto.crab.app.purl.i2pfeasibility', (self.root / 'force-stopped').read_text())

    def test_i2p_process_stop_late_fatal_refuses_green_xml_and_cleans_guest(self):
        self.i2p_process_stop_cell()
        result = self.run_fixture('i2p-process-stop-fatal', profile='--i2p-process-stop')
        self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
        self.assertIn('I2P process-Stop generation log refused', result.stderr)
        receipt = next((self.root / '.scratch').glob('local-test-*/i2p-process-stop-admission.json'))
        self.assertEqual('worker_android_runtime_error', json.loads(receipt.read_text())['reason'])
        self.assertTrue((self.root / 'ui-diagnostics-captured').exists())
        self.assertIn('crypto.crab.app.purl.i2pfeasibility', (self.root / 'force-stopped').read_text())

    def test_i2p_process_stop_missing_or_failed_whole_capture_refuses_green_xml(self):
        self.i2p_process_stop_cell()
        for mode in ('i2p-process-stop-log-missing', 'i2p-process-stop-capture-fail'):
            with self.subTest(mode=mode):
                result = self.run_fixture(mode, profile='--i2p-process-stop')
                self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn('Device results: 1 tests, 0 failures, 0 errors, 0 skipped.', result.stdout)
                expected = ('I2P process-Stop generation log refused' if mode.endswith('log-missing')
                            else 'I2P process-Stop whole-generation log capture unavailable')
                self.assertIn(expected, result.stderr)
                self.assertTrue((self.root / 'ui-diagnostics-captured').exists())
                self.assertIn('crypto.crab.app.purl.i2pfeasibility', (self.root / 'force-stopped').read_text())

    def test_onion_classifier_exact_selection_and_sdk_observation(self):
        self.env['PURL_ONION_EXPECTED_SDK'] = '30'
        result = self.run_fixture('success', profile='--onion-classifier')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('crypto.crab.app.purl.utils.ViewerDestinationDeviceTest#'
                         'publishedChecksumVectorsAndRefusalsUseProductionDigestOnDevice', effective['class'])
        self.assertNotIn('notAnnotation', effective)
        self.assertNotIn('--init-script', (self.root / 'build-args').read_text())

    def test_onion_classifier_missing_or_conflicting_cell_refuses_before_build(self):
        result = self.run_fixture('success', profile='--onion-classifier')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('PURL_ONION_EXPECTED_SDK', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.env['PURL_ONION_EXPECTED_SDK'] = '30'
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.class'] = 'fixture.Other'
        result = self.run_fixture('success', profile='--onion-classifier')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Onion classifier selection owns class', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())

    def test_onion_classifier_guest_mismatch_stops_owned_emulator(self):
        self.env['PURL_ONION_EXPECTED_SDK'] = '36'
        result = self.run_fixture('success', profile='--onion-classifier')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Guest SDK differs from required onion classifier cell', result.stderr)
        self.assertFalse((self.root / 'device-called').exists())
        self.assertFalse((self.root / 'running').exists())

    def test_new_focused_profiles_reject_stale_extra_or_skipped_results(self):
        self.i2p_cell()
        self.env['PURL_ONION_EXPECTED_SDK'] = '30'
        for profile in ('--onion-classifier', '--i2p-local-startup'):
            for mode in ('xml-wrong-method', 'xml-stale', 'xml-extra', 'xml-lied-skip', 'xml-no-report'):
                with self.subTest(profile=profile, mode=mode):
                    reports = self.root / 'app/build/outputs/androidTest-results/connected/debug'
                    if reports.exists(): shutil.rmtree(reports)
                    result = self.run_fixture(mode, profile=profile)
                    self.assertNotEqual(0, result.returncode, result.stdout + result.stderr)
                    self.assertFalse((self.root / 'running').exists())

    def scanner_cell(self):
        self.env['PURL_SCANNER_EXPECTED_SDK'] = '30'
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
        self.assertEqual('30', effective['purlScannerIsolationExpectedSdk'])
        self.assertTrue((self.root / 'scanner-diagnostics-captured').exists())
        self.assertIn('crypto.crab.app.purl.scannerisolation', (self.root / 'force-stopped').read_text())

    def test_scanner_missing_invalid_or_conflicting_cell_refuses_before_build(self):
        for sdk in ('', '26', '29', '37', '30,class=other'):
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
        self.env['PURL_SCANNER_EXPECTED_SDK'] = '30'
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
        self.env.update({prefix + 'purlExpectedSdk': '30' if not strict else '36',
                         prefix + 'purlExpectedAbi': 'x86_64',
                         prefix + 'purlExpectedPageSize': '4096' if not strict else '16384',
                         prefix + 'purlRequireStrictPageMode': 'true' if strict else 'false',
                         'PURL_FIXTURE_SDK': '30' if not strict else '36',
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

    def test_compatibility_owned_ui_boundary_is_forwarded_only_when_explicit(self):
        self.compatibility_cell()
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlOwnedUiBoundary'] = 'true'
        result = self.run_fixture('success', profile='--compatibility')
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        effective = json.loads((self.root / 'effective-instrumentation-args.json').read_text())
        self.assertEqual('true', effective['purlOwnedUiBoundary'])

    def test_invalid_owned_ui_boundary_refuses_before_build(self):
        self.compatibility_cell()
        self.env['ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlOwnedUiBoundary'] = 'yes'
        result = self.run_fixture('success', profile='--compatibility')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('purlOwnedUiBoundary must be true or false', result.stderr)
        self.assertFalse((self.root / 'build-called').exists())
        self.assertFalse((self.root / 'instrumentation-called').exists())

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
