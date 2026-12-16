#!/usr/bin/env python3
"""Select and run exact P-065 instrumentation inside the local runner's owned AVD."""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
from pathlib import Path
import re
import secrets
import shlex
import subprocess
import time
import xml.etree.ElementTree as ET
from zipfile import ZipFile


APP = 'crypto.crab.app.purl'
TEST_PREFIX = APP + '.utils.'
RUNNER = 'androidx.test.runner.AndroidJUnitRunner'
SHARING = 'SharingServersDeviceTest'
LIFETIME = 'SharingServersSaveLifetimeDeviceTest'
SUPPLEMENTAL = 'ScreenCaptureSupplementalDeviceTest'
POLICY = 'ScreenCapturePolicyDeviceTest'
RESTART = 'ScreenCaptureRestartDeviceTest'
TALKBACK = 'SettingsTalkBackDeviceTest'
TALKBACK_PACKAGE = 'com.google.android.marvin.talkback'
SHARING_LOCALES = 'allFourLocalesKeepCompleteLabelsHelpAndKeyboardSaveReachable'
PROTECTION_LOCALES = 'fourLocaleSettingsTextIsUnclippedAndEveryLineIsReachableInTheAdmittedProfile'
RESTART_PHASES = ('freshColdStartDefaultsOnBeforeAnyPreferenceWrite',
                  'phaseOneRejectChangeAndCommitUnrelatedPreference',
                  'phaseTwoProveOldPolicyAfterRealProcessRestart')
METHODS = {
    SHARING: ('actualSettingsEntryOpensTheNonExportedLocalScreen',
              'canonicalDraftAppearsBeforeSaveAndActualPairSurvivesReopen',
              'invalidPartialDraftShowsAFieldErrorWithoutChangingSavedPair',
              'explicitRestoreChangesBothEndpointsAndNeverMutatesAnEarlierSnapshot',
              'corruptPersistedRecordIsVisibleAndOpeningDoesNotRewriteIt',
              'saveIoFailureIsVisibleAndKeepsThePreviousCompletePair',
              'recreationPreservesOnlyAnUnsavedDraftAndDoesNotReplaySave',
              SHARING_LOCALES, 'ownSavedFeedbackSurvivesRealCallbackBeforeWorkerLeaseRelease',
              'realPastedOversizeEndpointNeverSavesAValidClippedPrefix',
              'pastedInvalidPortCharactersReachTheParserWithoutDigitStripping',
              'backProtectsChangedServerAfterRotationWithoutWriting'),
    LIFETIME: ('explicitQueuedSaveCompletesAfterRecreationWithoutDestroyedCallbackOrReplay',
               'explicitQueuedSaveCompletesAfterCloseWithoutDestroyedCallbackOrReplay',
               'submissionRefusalReleasesSaveAuthorityForANewScreen',
               'rotatedBackUsesOnlyConfirmedSaveOrRestoreWithoutReplacingLaterEdits'),
    SUPPLEMENTAL: ('recordingThenOverviewSupplyTheMissingCaptureEvidence',
                   'actualRecordingHasOffControlsAndProtectsBeforeAndDuringCapture',
                   'actualOverviewShowsOffControlsButNeverTheNewProtectedTaskContent',
                   'bothActualCopyRoutesEmitLocalizedFeedbackAndPreserveExactClipboardBytes'),
    POLICY: ('renderedActivitiesStartProtectedAndRecreationUsesTheAcceptedChoice',
             'aRealSettingsActionUpdatesTwoExistingActivityOwnersWithoutRecreatingDraft',
             'actualBookmarkDialogUpdatesWithoutRecreationAndDetachesWithoutGc',
             'realPendingWriteFailureKeepsOldOwnersAndANewViewerProtected',
             'systemScreenshotContainsOffControlAndExcludesProtectedPixelsWithoutLosingDraft',
             'actualEditorSelectionToolbarDoesNotRemainCapturableAfterEnabling',
             'localizedControlRendersWithoutWritesAndSupportsKeyboardAndNodeActions'),
    TALKBACK: ('settingsControlsAndLiveStatusWithInstalledTalkBack',),
}
SHARING_CASES = ('baseline', 'large-portrait', 'large-landscape')
CAPTURE_PROFILES = ('narrow1', 'narrow2', 'landscape2', 'wide2')
CAPTURE_CASES = (*CAPTURE_PROFILES, 'supplemental', 'policy', 'restart-true', 'restart-false')


def require(valid, message):
    if not valid:
        raise ValueError(message)


def select(family, case, sdk):
    require(sdk in ('30', '36'), 'Select PURL_P065_SDK=30 or 36.')
    if family == 'sharing-servers':
        if case == 'talkback':
            require(sdk == '36', 'Installed TalkBack uses the owned API 36 guest.')
            return 'sharingservers', ('purlSharingSdk', sdk), [(TALKBACK, None)]
        require(case in SHARING_CASES, f'Sharing cases: {", ".join(SHARING_CASES)}.')
        selectors = [(SHARING, None), (LIFETIME, None)] if case == 'baseline' else [(SHARING, SHARING_LOCALES)]
        return 'sharingservers', ('purlSharingSdk', sdk, 'purlSharingProfile', case), selectors
    require(family == 'screen-capture' and case in CAPTURE_CASES,
            f'Screen protection cases: {", ".join(CAPTURE_CASES)}.')
    arguments = ('purlCaptureSdk', sdk)
    if case in CAPTURE_PROFILES:
        return 'screencapture', (*arguments, 'purlCaptureProfile', case), [(SUPPLEMENTAL, PROTECTION_LOCALES)]
    if case == 'supplemental':
        return 'screencapture', arguments, [(SUPPLEMENTAL, method) for method in METHODS[SUPPLEMENTAL]]
    if case == 'policy':
        return 'screencapture', arguments, [(POLICY, None)]
    return 'screencapture', (*arguments, 'purlCapturePrevious', case.removeprefix('restart-')), [
        (RESTART, method) for method in RESTART_PHASES]


def verify_result(raw, report, class_name, expected):
    starts, finishes, outcomes, status = [], [], [], {}
    final_codes = []
    terminal = {'0': None, '-1': 'error', '-2': 'failure', '-3': 'skipped', '-4': 'skipped'}
    for line in raw.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: '):
            key, sep, value = line.removeprefix('INSTRUMENTATION_STATUS: ').partition('=')
            if sep:
                status[key] = value
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            code = line.removeprefix('INSTRUMENTATION_STATUS_CODE: ')
            require(code == '1' or code in terminal, f'Unrecognized instrumentation status {code}.')
            require(status.get('class') == class_name and status.get('test') in expected,
                    f'Unexpected instrumentation case: {status.get("class")}#{status.get("test")}.')
            require(status.get('numtests') == str(len(expected)), 'Instrumentation count differs from exact selection.')
            if code == '1':
                starts.append(status['test'])
            else:
                finishes.append(status['test'])
                outcomes.append((status['test'], terminal[code], status.get('stack')))
            require(finishes == starts[:len(finishes)] and len(starts) - len(finishes) in (0, 1),
                    'Instrumentation starts and finishes are out of order.')
            status = {}
        elif line.startswith('INSTRUMENTATION_CODE: '):
            final_codes.append(line.removeprefix('INSTRUMENTATION_CODE: '))
    require(final_codes == ['-1'] and 'INSTRUMENTATION_FAILED:' not in raw and 'INSTRUMENTATION_RESULT: shortMsg=' not in raw,
            'Instrumentation did not finish successfully.')
    require(len(finishes) == len(expected) and starts == finishes and set(finishes) == set(expected),
            'One or more exact selected methods did not finish once.')
    counts = {kind: sum(outcome == kind for _, outcome, _ in outcomes) for kind in ('failure', 'error', 'skipped')}
    passed = not any(counts.values())
    if passed:
        require(re.search(rf'^OK \({len(expected)} tests?\)$', raw, re.MULTILINE), 'JUnit success summary is missing.')
    suite = ET.Element('testsuite', name=class_name, tests=str(len(expected)), failures=str(counts['failure']),
                       errors=str(counts['error']), skipped=str(counts['skipped']))
    for name, outcome, stack in outcomes:
        result = ET.SubElement(suite, 'testcase', classname=class_name, name=name)
        if outcome:
            ET.SubElement(result, outcome, message=stack or f'AndroidJUnitRunner reported {outcome}.')
    ET.ElementTree(suite).write(report, encoding='utf-8', xml_declaration=True)
    require(passed, f'{counts["failure"]} failed, {counts["error"]} errors, {counts["skipped"]} skipped. See {report.with_suffix(".txt")}.')


def apk_manifest(aapt, apk, package, target=None):
    badging = subprocess.check_output([aapt, 'dump', 'badging', apk], text=True, timeout=15)
    require(re.search(rf"^package: name='{re.escape(package)}' ", badging, re.MULTILINE), f'Unexpected package in {apk}.')
    manifest = subprocess.check_output([aapt, 'dump', 'xmltree', apk, 'AndroidManifest.xml'], text=True, timeout=15)
    if target:
        require(f'="{target}"' in next((line for line in manifest.splitlines() if 'android:targetPackage(' in line), ''),
                f'Unexpected instrumentation target in {apk}.')
    return manifest


def verify_apks(aapt, run_dir, suffix, ordinary):
    package = f'{APP}.{suffix}'
    cases = (('app.apk', package, None), ('test.apk', f'{package}.test', package))
    for name, apk_package, target in cases:
        apk = run_dir / name
        (run_dir / f'{name}.manifest.txt').write_text(apk_manifest(aapt, apk, apk_package, target))
    manifest = apk_manifest(aapt, ordinary, APP)
    (run_dir / 'ordinary.manifest.txt').write_text(manifest)
    forbidden = (f'{APP}.sharingservers', f'{APP}.screencapture')
    probe_names = (*METHODS, RESTART)
    require(not any(value in manifest for value in (*forbidden, *probe_names)), 'Ordinary manifest contains P-065 diagnostics.')
    with ZipFile(ordinary) as apk:
        dex = [name for name in apk.namelist() if re.fullmatch(r'classes(?:[0-9]+)?\.dex', name)]
        require(dex, 'Ordinary APK has no DEX.')
        for name in dex:
            content = apk.read(name)
            require(not any(value.encode() in content for value in (*forbidden, *probe_names)),
                    f'Ordinary APK contains P-065 diagnostics in {name}.')
    with (run_dir / 'apk-sha256.txt').open('w') as receipt:
        for name, apk in [('app.apk', run_dir / 'app.apk'), ('test.apk', run_dir / 'test.apk'), ('ordinary.apk', ordinary)]:
            with apk.open('rb') as source:
                print(hashlib.file_digest(source, 'sha256').hexdigest(), name, file=receipt)


def touchscreen_axes(dump, dimensions):
    width, height = dimensions
    frame = re.escape(f'[0, 0, {width}, {height}]')
    geometry = (rf'^      Viewport INTERNAL: displayId=0, [^\n]*orientation=0, logicalFrame={frame}, '
                rf'physicalFrame={frame}, deviceSize=\[{width}, {height}\], isActive=\[1\]$')
    mappers = re.findall(r'^    Touch Input Mapper \(mode - DIRECT\):\n((?: {6}[^\n]*\n)+)', dump + '\n', re.MULTILINE)
    candidates = [mapper for mapper in mappers if re.search(geometry, mapper, re.MULTILINE)
                  and re.search(r'^        DeviceType: TOUCH_SCREEN$', mapper, re.MULTILINE)]
    require(len(candidates) == 1, 'Expected one active unrotated touchscreen on the owned display.')
    axes = re.findall(r'^        ([XY]): min=(\d+), max=(\d+),', candidates[0], re.MULTILINE)
    require([axis for axis, _, _ in axes] == ['X', 'Y'], 'Touchscreen absolute axes are unavailable.')
    result = tuple((int(low), int(high)) for _, low, high in axes)
    require(all(0 <= low < high <= 65535 for low, high in result), 'Invalid touchscreen absolute axes.')
    return result


def raw_touch_position(pixel, extent, axis):
    minimum, maximum = axis
    return minimum + (2 * pixel + 1) * (maximum - minimum + 1) // (2 * extent)


def collect_talkback_taps(lines, call, package, nonce, dimensions, axes, receipt):
    width, height = dimensions
    expected = 1
    for line in lines:
        match = re.fullmatch(r'I/P065HardwareTap\(\s*(\d+)\): ([0-9a-f]{32}) (\d+) (\d+) (\d+) 2', line.strip())
        if not match or match[2] != nonce:
            continue
        sequence, x, y = map(int, match.groups()[2:])
        require(sequence == expected and expected <= 40, 'Unexpected TalkBack hardware-tap sequence.')
        require(0 <= x < width and 0 <= y < height, 'TalkBack target is outside the owned display.')
        require(call('shell', 'pidof', package) == match[1], 'TalkBack gesture is from the wrong process.')
        raw_x = raw_touch_position(x, width, axes[0])
        raw_y = raw_touch_position(y, height, axes[1])
        for tap in range(2):
            try:
                pressed = call('emu', 'event', 'send', 'EV_ABS:ABS_MT_SLOT:0', f'EV_ABS:ABS_MT_TRACKING_ID:{2 * sequence + tap}',
                               f'EV_ABS:ABS_MT_POSITION_X:{raw_x}', f'EV_ABS:ABS_MT_POSITION_Y:{raw_y}',
                               'EV_ABS:ABS_MT_PRESSURE:129', 'EV_KEY:BTN_TOUCH:1', 'EV_SYN:0:0', timeout=3)
                require(pressed.splitlines()[-1:] == ['OK'], 'Emulator console did not accept touch down.')
                time.sleep(.065)
            finally:
                released = call('emu', 'event', 'send', 'EV_ABS:ABS_MT_SLOT:0', 'EV_ABS:ABS_MT_PRESSURE:0',
                                'EV_ABS:ABS_MT_TRACKING_ID:-1', 'EV_KEY:BTN_TOUCH:0', 'EV_SYN:0:0', timeout=3)
                require(released.splitlines()[-1:] == ['OK'], 'Emulator console did not accept touch up.')
            time.sleep(.095)
        call('shell', 'run-as', package, 'sh', '-c', shlex.quote(f'echo {sequence} > cache/p065-touch-receipt'), timeout=3)
        print(f'{sequence} {x} {y} 2 {raw_x} {raw_y}', file=receipt, flush=True)
        expected += 1
    return expected - 1


def run_talkback(command, output, adb, serial, call, package, nonce, dimensions, axes, directory):
    with (directory / 'p065-hardware-taps.txt').open('w') as receipt, ThreadPoolExecutor(max_workers=1) as worker:
        feed = subprocess.Popen([adb, '-s', serial, 'logcat', '-T', '1', '-v', 'brief', '-s', 'P065HardwareTap:I'],
                                stdout=subprocess.PIPE, stderr=output, text=True)
        gestures = worker.submit(collect_talkback_taps, feed.stdout, call, package, nonce, dimensions, axes, receipt)
        try:
            subprocess.run(command, stdout=output, stderr=subprocess.STDOUT, check=True, timeout=300)
        finally:
            feed.terminate()
            try:
                feed.wait(timeout=3)
            except subprocess.TimeoutExpired:
                feed.kill()
                feed.wait(timeout=3)
            try:
                gestures.result(timeout=10)
            finally:
                feed.stdout.close()


def run_device(adb, serial, directory, family, case, sdk):
    require(serial == 'emulator-5556', 'P-065 uses only the local runner’s owned emulator serial.')
    suffix, arguments, selectors = select(family, case, sdk)
    package = f'{APP}.{suffix}'
    test_package = f'{package}.test'

    def call(*args, timeout=10):
        return subprocess.check_output([adb, '-s', serial, *args], text=True, timeout=timeout).strip()

    def shell(*args):
        return call('shell', *args)

    def settings(key):
        return shell('settings', 'get', 'system', key)

    def restore(key, value):
        command = ('delete', 'system', key) if value == 'null' else ('put', 'system', key, value)
        def equivalent(observed):
            if key == 'font_scale' and value != 'null' and re.fullmatch(r'[0-9]+(?:\.[0-9]+)?', observed):
                return float(observed) == float(value)
            return observed == value

        for attempt in (1, 2):
            shell('settings', *command)
            first = settings(key)
            time.sleep(.25)
            second = settings(key)
            with (directory / 'p065-settings-restored.txt').open('a') as receipt:
                print(f'{key} attempt {attempt}: expected {value}, observed {first} then {second}', file=receipt)
            if equivalent(first) and equivalent(second):
                return
        raise ValueError(f'Could not restore guest setting {key}.')

    def display(kind, pattern, effective=False):
        output = shell('wm', kind)
        override = re.search(rf'^Override {kind}: ({pattern})$', output, re.MULTILINE)
        if override:
            return override[1]
        if effective:
            actual = re.search(rf'^Physical {kind}: ({pattern})$', output, re.MULTILINE)
            require(actual, f'Guest display {kind} is unavailable.')
            return actual[1]
        return 'reset'

    def admitted_packages():
        return set(shell('pm', 'list', 'packages', '--user', '0', package).splitlines())

    def uninstall(installed_package):
        if f'package:{installed_package}' in admitted_packages():
            require(call('uninstall', installed_package, timeout=30) == 'Success', f'Could not uninstall {installed_package}.')

    def lock_landscape():
        for _ in range(2):
            shell('wm', rotation_command, 'lock', '1')
            time.sleep(.3)
            if settings('accelerometer_rotation') == '0' and settings('user_rotation') == '1':
                time.sleep(.3)
                if settings('accelerometer_rotation') == '0' and settings('user_rotation') == '1':
                    return
        raise ValueError('WindowManager did not retain the landscape rotation lock.')

    def set_fixed_rotation(mode):
        shell('wm', 'fixed-to-user-rotation', mode)
        actual = shell('wm', 'fixed-to-user-rotation')
        with (directory / 'p065-fixed-rotation.txt').open('a') as receipt:
            print(f'expected {mode}, observed {actual}', file=receipt)
        require(actual == mode, 'WindowManager did not retain the fixed-rotation mode.')

    facts = {key: shell('getprop', key) for key in ('ro.build.version.sdk', 'ro.product.cpu.abi', 'ro.build.fingerprint')}
    require(facts['ro.build.version.sdk'] == sdk and facts['ro.product.cpu.abi'] == 'x86_64' and facts['ro.build.fingerprint'],
            'The owned guest does not match its admitted SDK, ABI and fingerprint.')
    if case == 'talkback':
        installed = shell('pm', 'list', 'packages', '--user', '0', TALKBACK_PACKAGE).splitlines()
        require(f'package:{TALKBACK_PACKAGE}' in installed, 'TalkBack is absent on this owned guest.')
        details = shell('dumpsys', 'package', TALKBACK_PACKAGE)
        version = re.search(r'^\s*versionName=([^\r\n]+)$', details, re.MULTILINE)
        require(version, 'Installed TalkBack version is unavailable.')
        (directory / 'p065-talkback.txt').write_text(f'{TALKBACK_PACKAGE} {version[1]}\n')
    require(not admitted_packages(), 'Disposable packages must be absent before installation.')
    values = {key: settings(key) for key in ('font_scale', 'accelerometer_rotation', 'user_rotation')}
    require(all(re.fullmatch(r'null|[0-9]+(?:\.[0-9]+)?', value) for value in values.values()), 'Unexpected guest setting value.')
    (directory / 'p065-settings-before.txt').write_text(''.join(f'{key}={value}\n' for key, value in values.items()))
    size = display('size', r'\d+x\d+')
    density = display('density', r'\d+')
    landscape = case in ('large-landscape', 'landscape2')
    fixed_landscape = sdk == '36' and case == 'landscape2'
    if landscape:
        # Android 11 can print the help inventory with exit 255.
        help_result = subprocess.run([adb, '-s', serial, 'shell', 'wm', 'help'], capture_output=True, text=True, timeout=10)
        help_text = help_result.stdout + help_result.stderr
        (directory / 'p065-wm-help.txt').write_text(help_text)
        rotation_match = re.search(r'^[ \t]+(user-rotation|set-user-rotation) \[', help_text, re.MULTILINE)
        require(rotation_match, 'Guest WindowManager does not expose a supported rotation lock command.')
        rotation_command = rotation_match[1]
        if fixed_landscape:
            require(re.search(r'^[ \t]+fixed-to-user-rotation \[', help_text, re.MULTILINE),
                    'Guest WindowManager cannot pin display rotation against app requests.')
            original_fixed_rotation = shell('wm', 'fixed-to-user-rotation')
            require(original_fixed_rotation in ('default', 'disabled', 'enabled', 'enabled_if_no_auto_rotation'),
                    'Unrecognized original fixed-rotation mode.')
    scale = '1.5' if case.startswith('large-') else '2.0' if case in ('narrow2', 'landscape2', 'wide2') else '1.0'
    cleanups = []
    try:
        cleanups.append(lambda: restore('font_scale', values['font_scale']))
        shell('settings', 'put', 'system', 'font_scale', scale)
        require(float(settings('font_scale')) == float(scale), 'Could not set the requested font scale.')
        if case in CAPTURE_PROFILES:
            new_size = '1280x1800' if case == 'wide2' else '720x1600'
            cleanups.append(lambda: shell('wm', 'size', size))
            cleanups.append(lambda: shell('wm', 'density', density))
            shell('wm', 'size', new_size)
            shell('wm', 'density', '320')
            require(display('size', r'\d+x\d+', effective=True) == new_size
                    and display('density', r'\d+', effective=True) == '320',
                    'Could not set the requested display size and density.')
        cleanups.append(lambda: restore('accelerometer_rotation', values['accelerometer_rotation']))
        cleanups.append(lambda: restore('user_rotation', values['user_rotation']))
        if fixed_landscape:
            cleanups.append(lambda: set_fixed_rotation(original_fixed_rotation))
            set_fixed_rotation('enabled')
        if landscape:
            lock_landscape()
        else:
            shell('settings', 'put', 'system', 'accelerometer_rotation', '0')
            shell('settings', 'put', 'system', 'user_rotation', '0')
            require(settings('accelerometer_rotation') == '0' and settings('user_rotation') == '0',
                    'Could not select the requested guest rotation.')
        facts.update(case=case, font_scale=settings('font_scale'), rotation=settings('user_rotation'),
                     size=shell('wm', 'size'), density=shell('wm', 'density'))
        (directory / 'p065-guest.txt').write_text(''.join(f'{key}={value}\n' for key, value in facts.items()))
        for name, installed_package in (('app.apk', package), ('test.apk', test_package)):
            cleanups.append(lambda installed_package=installed_package: uninstall(installed_package))
            installed = call('install', '-t', str(directory / name), timeout=60).splitlines()
            require(installed[-1:] == ['Success'], f'Install failed for {name}.')
        require(admitted_packages() == {f'package:{package}', f'package:{test_package}'}, 'Unexpected packages after installation.')
        if case == 'talkback':
            idle = call('shell', 'am', 'wait-for-broadcast-idle', timeout=120)
            (directory / 'p065-talkback-broadcast-idle.txt').write_text(idle + '\n')
            require('All broadcast queues are idle!' in idle.splitlines(), 'Guest broadcast queues did not settle before TalkBack.')
        if landscape:
            lock_landscape()
            (directory / 'p065-landscape-lock.txt').write_text(f'{rotation_command} lock {settings("user_rotation")}\n')
        for index, (test_class, method) in enumerate(selectors):
            class_name = TEST_PREFIX + test_class
            selector = f'{class_name}#{method}' if method else class_name
            log = directory / f'{index + 1:02d}-{method or test_class}.txt'
            args = [part for key, value in zip(arguments[::2], arguments[1::2]) for part in ('-e', key, value)]
            if test_class == RESTART and method == RESTART_PHASES[-1]:
                shell('am', 'force-stop', package)
                require(not shell('ps', '-A', '-o', 'NAME').splitlines().count(package), 'Original target process is still running.')
                (directory / 'restart-force-stop.txt').write_text(f'{package} absent from process list after force-stop\n')
            print(f'Instrumenting {selector}', flush=True)
            with log.open('w') as output:
                command = [adb, '-s', serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', selector,
                           '-e', 'disableAnalytics', 'true', *args]
                if case == 'talkback':
                    nonce = secrets.token_hex(16)
                    dimensions = tuple(map(int, display('size', r'\d+x\d+', effective=True).split('x')))
                    axes = touchscreen_axes(shell('dumpsys', 'input'), dimensions)
                    (directory / 'p065-touch-device.txt').write_text(f'dimensions={dimensions}\naxes={axes}\n')
                    command.extend(('-e', 'purlTalkBackInputNonce', nonce, f'{test_package}/{RUNNER}'))
                    run_talkback(command, output, adb, serial, call, package, nonce, dimensions, axes, directory)
                else:
                    subprocess.run([*command, f'{test_package}/{RUNNER}'], stdout=output, stderr=subprocess.STDOUT,
                                   check=True, timeout=300)
            verify_result(log.read_text(), log.with_suffix('.xml'), class_name, (method,) if method else METHODS[test_class])
        if fixed_landscape:
            require(shell('wm', 'fixed-to-user-rotation') == 'enabled', 'Fixed landscape rotation did not survive instrumentation.')
    finally:
        try:
            evidence = call('logcat', '-d', '-v', 'brief', '-s', 'SharingSettingsSaveEvidence:I', 'PurlSharingUiProbe:I',
                            'PurlCaptureSupplement:I', 'P050Evidence:I', 'P050PopupFixture:I',
                            'PurlSettingsTalkBack:I', timeout=15)
            (directory / 'p065-probe-logcat.txt').write_text(evidence + '\n')
        except (OSError, subprocess.SubprocessError) as problem:
            (directory / 'p065-probe-logcat-error.txt').write_text(str(problem) + '\n')
        errors = []
        for cleanup in reversed(cleanups):
            try:
                cleanup()
            except (OSError, ValueError, subprocess.SubprocessError) as problem:
                errors.append(str(problem))
        try:
            require(not admitted_packages(), 'Disposable packages remain after cleanup.')
            require(display('size', r'\d+x\d+') == size and display('density', r'\d+') == density,
                    'Guest display overrides were not restored.')
        except (OSError, ValueError, subprocess.SubprocessError) as problem:
            errors.append(str(problem))
        (directory / 'p065-cleanup.txt').write_text('\n'.join(errors) if errors else 'Packages removed and display settings restored.\n')
        require(not errors, f'Guest cleanup failed. See {directory / "p065-cleanup.txt"}.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    for command in ('select', 'run'):
        sub = commands.add_parser(command)
        for name in ('family', 'case', 'sdk'):
            sub.add_argument(name)
        if command == 'run':
            sub.add_argument('adb')
            sub.add_argument('serial')
            sub.add_argument('directory', type=Path)
    apk = commands.add_parser('artifacts')
    apk.add_argument('aapt')
    apk.add_argument('directory', type=Path)
    apk.add_argument('suffix', choices=('sharingservers', 'screencapture'))
    apk.add_argument('ordinary', type=Path)
    args = parser.parse_args()
    try:
        if args.command == 'select':
            print(select(args.family, args.case, args.sdk)[0])
        elif args.command == 'artifacts':
            verify_apks(args.aapt, args.directory, args.suffix, args.ordinary)
        else:
            run_device(args.adb, args.serial, args.directory, args.family, args.case, args.sdk)
    except (OSError, ValueError, subprocess.SubprocessError) as problem:
        parser.exit(1, f'P-065: {problem}\n')


if __name__ == '__main__':
    main()
