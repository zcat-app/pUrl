#!/usr/bin/env python3
"""Opt-in S5 A11 Wormhole probe orchestrator for prebuilt APKs (16/64/128/old-U1) and force-stop sequences.

Runs exact S5LiveTransferDeviceTest methods against an owned booted disposable emulator using
scripts/live-transfer-peer.py, records exact APK SHA-256 identities, enforces real am force-stop
between seed and cold-reopen steps, and refuses skipped/masked instrumentation results.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import secrets
import signal
import subprocess
import sys

from verify_instrumentation import verify

PACKAGE = 'crypto.crab.app.purl'
TEST_CLASS = PACKAGE + '.ui.web.S5LiveTransferDeviceTest'
RUNNER = PACKAGE + '.test/androidx.test.runner.AndroidJUnitRunner'

# Exact paired/single method inventories per profile. No silent skipping or fallback.
PROFILES = {
    'direct-16': {
        'tor': False,
        'steps': [
            ('direct16DormantReceiveReviewKeepAndBoundaries', 'first'),
            ('direct16DormantColdReopenAndResend', 'first'),
        ],
    },
    'direct-64': {
        'tor': False,
        'steps': [
            ('direct64ReceiveReviewKeepAndBoundaries', 'first'),
            ('direct64ColdReopenLowerLimitAndResend', 'first'),
        ],
    },
    'direct-64-slow': {
        'tor': False,
        'steps': [
            ('direct64SlowProgressBeyondFiveMinutesSucceeds', 'first'),
        ],
    },
    'direct-128': {
        'tor': False,
        'steps': [
            ('direct128ReceiveReviewKeepAndBoundaries', 'first'),
            ('direct128ColdReopenAndResend', 'first'),
        ],
    },
    'direct-128-retry': {
        'tor': False,
        'steps': [
            ('direct128ReceiveReviewKeepOnly', 'first'),
            ('direct128ColdReopenAndResendOnly', 'first'),
        ],
    },
    'direct-128-to-64': {
        'tor': False,
        'requires_second_apk': True,
        'steps': [
            ('direct128ReceiveReviewKeepAndBoundaries', 'first'),
            ('direct128ColdReopenAndResend', 'second'),
        ],
    },
    'tor-64': {
        'tor': True,
        'steps': [
            ('tor64ReceiveReviewKeepAndSeed', 'first'),
            ('tor64ColdReopenAndResend', 'first'),
        ],
    },
    'tor-128': {
        'tor': True,
        'steps': [
            ('tor128ReceiveReviewKeepAndSeed', 'first'),
            ('tor128ColdReopenAndResend', 'first'),
        ],
    },
    'old-u1-direct': {
        'tor': False,
        'steps': [
            ('oldU1ReceiverOverLimitFormatAndValidMhtDirect', 'first'),
            ('oldU1ColdReopenAndSenderDirect', 'first'),
        ],
    },
    'old-u1-tor': {
        'tor': True,
        'steps': [
            ('oldU1TorOverLimitAndValidMht', 'first'),
        ],
    },
}


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda: f.read(65536), b''):
            h.update(chunk)
    return h.hexdigest()


def run_adb(adb: str, serial: str, *args: str, timeout: int = 120) -> subprocess.CompletedProcess:
    proc = subprocess.run([adb, '-s', serial, *args], capture_output=True, text=True, timeout=timeout)
    if proc.returncode != 0:
        raise RuntimeError(f'adb {args!r} failed ({proc.returncode}): {proc.stdout}\n{proc.stderr}')
    return proc


def install_apk(adb: str, serial: str, apk: Path) -> None:
    proc = run_adb(adb, serial, 'install', '-r', '-t', str(apk), timeout=120)
    if 'Success' not in proc.stdout:
        raise RuntimeError(f'APK install did not report Success for {apk}: {proc.stdout}\n{proc.stderr}')


def force_stop(adb: str, serial: str) -> None:
    run_adb(adb, serial, 'shell', 'am', 'force-stop', PACKAGE, timeout=15)
    run_adb(adb, serial, 'shell', 'am', 'force-stop', PACKAGE + '.test', timeout=15)


def verify_instrument_output(raw: str, method: str, cls: str = TEST_CLASS) -> None:
    verify(raw, f'{cls}#{method}')


def check_peer(peer, env, out):
    # Exercise the exact executable used by the live bridge, without a code or network.
    mib = 1024 * 1024
    receipts = []
    for size, seconds in ((16 * mib, 350), (16 * mib + 1, 2400), (128 * mib, 2400), (0, None)):
        request = {'Mode': 'receive-window', 'Kind': 'opaque', 'Size': size}
        proc = subprocess.run([str(peer)], input=json.dumps(request), capture_output=True,
                              text=True, timeout=10, env=env)
        result = json.loads(proc.stdout)
        if seconds is None:
            if proc.returncode != 1 or result != {'done': True, 'error': 'synthetic peer failed'}:
                raise RuntimeError('S5 peer did not refuse missing resend size')
            receipts.append({'size': size, 'refused': True})
        else:
            if proc.returncode or result != {'size': size, 'seconds': seconds}:
                raise RuntimeError(f'S5 peer window mismatch for {size} bytes')
            receipts.append(result)
    (out / 'peer-windows.json').write_text(json.dumps(receipts, indent=2) + '\n')


def install_slot(args, slot, *apks):
    force_stop(args.adb, args.serial)
    for phase in ('before', 'after'):
        directory = args.output / f'{slot}-{phase}-install'
        directory.mkdir()
        subprocess.run([sys.executable, str(Path(__file__).with_name('emulator-health.py')),
                        args.adb, args.serial, str(directory), '--require-home'],
                       check=True, timeout=60)
        if phase == 'before':
            for apk in apks:
                install_apk(args.adb, args.serial, apk)
            force_stop(args.adb, args.serial)


def activate_retry(args):
    # Start on a fresh default-64 installation. Exercise the real Settings editor.
    cls = PACKAGE + '.ui.web.RawLargeDeviceTest'
    method = 'a13Select128'
    cmd = [args.adb, '-s', args.serial, 'shell', 'am', 'instrument', '-w', '-r',
           '-e', 'class', f'{cls}#{method}', '-e', 'purlS6', 'true', RUNNER]
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=180)
    (args.output / f'{method}.txt').write_text(proc.stdout + proc.stderr)
    proc.check_returncode()
    verify_instrument_output(proc.stdout, method, cls)
    force_stop(args.adb, args.serial)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--adb', required=True)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--app-apk', required=True, type=Path)
    parser.add_argument('--second-app-apk', type=Path, help='Required for direct-128-to-64 (64 MiB APK installed after force-stop).')
    parser.add_argument('--test-apk', required=True, type=Path)
    parser.add_argument('--peer', required=True, type=Path, help='Compiled app/src/androidTest/peer/main.go binary.')
    parser.add_argument('--output', required=True, type=Path)
    parser.add_argument('--profile', required=True, choices=sorted(PROFILES))
    parser.add_argument('--expected-sdk', choices=('30', '36'), help='Required for Tor profiles.')
    parser.add_argument('--expected-app-version', help='Optional exact PackageInfo.versionName check.')
    parser.add_argument('--session-seconds', type=int, default=7200)
    args = parser.parse_args()

    spec = PROFILES[args.profile]
    if spec['tor'] and not args.expected_sdk:
        parser.error(f'Profile {args.profile} requires --expected-sdk 30 or 36.')
    if spec.get('requires_second_apk') and not args.second_app_apk:
        parser.error(f'Profile {args.profile} requires --second-app-apk (the 64 MiB APK).')
    if not spec.get('requires_second_apk') and args.second_app_apk:
        parser.error(f'--second-app-apk is only supported with direct-128-to-64.')
    for label, path in (('app-apk', args.app_apk), ('test-apk', args.test_apk), ('peer', args.peer)):
        if not path.is_file():
            parser.error(f'Missing {label}: {path}')
    if args.second_app_apk and not args.second_app_apk.is_file():
        parser.error(f'Missing second-app-apk: {args.second_app_apk}')

    out = args.output
    out.mkdir(parents=True, exist_ok=False)
    nonce = secrets.token_hex(16)
    manifest = {
        'profile': args.profile,
        'serial': args.serial,
        'expected_sdk': args.expected_sdk,
        'expected_app_version': args.expected_app_version,
        'app_apk': str(args.app_apk),
        'app_apk_sha256': sha256_file(args.app_apk),
        'test_apk': str(args.test_apk),
        'test_apk_sha256': sha256_file(args.test_apk),
        'peer_sha256': sha256_file(args.peer),
        'steps': [method for method, _ in spec['steps']],
    }
    if args.second_app_apk:
        manifest['second_app_apk'] = str(args.second_app_apk)
        manifest['second_app_apk_sha256'] = sha256_file(args.second_app_apk)
    (out / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')

    peer_env = dict(os.environ, PURL_S5_REQUIRE_SIZE='1')
    check_peer(args.peer, peer_env, out)
    install_slot(args, 'first', args.app_apk, args.test_apk)
    if args.profile == 'direct-128-retry':
        activate_retry(args)

    peer_script = Path(__file__).with_name('live-transfer-peer.py')
    peer_log = (out / 'live-peer.log').open('wb')
    peer_proc = subprocess.Popen(
        [sys.executable, str(peer_script),
         '--session-seconds', str(args.session_seconds),
         '--nonce', nonce,
         '--adb', args.adb,
         '--serial', args.serial,
         '--peer', str(args.peer),
         '--output', str(out / 'live-peer-results')],
        stdout=peer_log,
        env=peer_env,
        stderr=subprocess.STDOUT,
    )
    try:
        installed_slot = 'first'
        for index, (method, slot) in enumerate(spec['steps']):
            if index > 0:
                if slot == installed_slot:
                    force_stop(args.adb, args.serial)
                else:
                    assert slot == 'second' and args.second_app_apk is not None
                    install_slot(args, slot, args.second_app_apk)
                    installed_slot = slot
            cmd = [
                args.adb, '-s', args.serial, 'shell', 'am', 'instrument', '-w', '-r',
                '-e', 'class', f'{TEST_CLASS}#{method}',
                '-e', 'purlS5Live', 'true',
                '-e', 'purlLiveNonce', nonce,
            ]
            if spec['tor']:
                cmd += ['-e', 'purlNativeTorLiveExpectedSdk', args.expected_sdk]
            if args.expected_app_version:
                cmd += ['-e', 'purlExpectedAppVersion', args.expected_app_version]
            cmd.append(RUNNER)
            timeout_s = 5400 if spec['tor'] else 1800
            proc = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout_s)
            log_path = out / f'{index + 1:02d}-{method}.txt'
            log_path.write_text(proc.stdout + ('\n' + proc.stderr if proc.stderr else ''))
            if proc.returncode != 0:
                raise RuntimeError(f'am instrument exited {proc.returncode} for {method}; inspect {log_path}')
            verify_instrument_output(proc.stdout, method)
        (out / 'summary.json').write_text(json.dumps({'ok': True, 'profile': args.profile, 'steps': manifest['steps']}, indent=2) + '\n')
        return 0
    finally:
        if peer_proc.poll() is None:
            peer_proc.send_signal(signal.SIGTERM)
            try:
                peer_proc.wait(timeout=10)
            except subprocess.TimeoutExpired:
                peer_proc.kill()
                peer_proc.wait(timeout=10)
        peer_log.close()


if __name__ == '__main__':
    raise SystemExit(main())
