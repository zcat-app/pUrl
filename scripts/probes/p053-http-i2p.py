#!/usr/bin/env python3
"""Approved original-I2P composition in one existing resource-capped scope.

No phone, alternate transport/provider, production source change or shipping CA.
The normal local runner still owns emulator admission, tests and retirement.
"""
from pathlib import Path
import fcntl
import hashlib
import json
import os
import secrets
import shutil
import signal
import subprocess
import sys
import time


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def freeze(classpath, destination):
    paths = [Path(p) for p in classpath.split(os.pathsep)]
    assert 1 <= len(paths) <= 256 and len(set(paths)) == len(paths)
    destination.mkdir()
    rows, result, total = [], [], 0
    for index, source in enumerate(paths):
        assert source.is_absolute() and source.exists() and not source.is_symlink(), source
        members = [source] if source.is_file() else sorted(p for p in source.rglob('*') if p.is_file())
        assert not any(p.is_symlink() for p in source.rglob('*')) if source.is_dir() else True
        target = destination / (str(index) + ('-' + source.name if source.is_file() else '-classes'))
        if source.is_dir():
            target.mkdir()
        for member in members:
            assert member.is_file() and not member.is_symlink()
            size = member.stat().st_size
            total += size
            assert size <= 64 * 1024 * 1024 and total <= 256 * 1024 * 1024, 'Finite host classpath bound'
            copied = target if source.is_file() else target / member.relative_to(source)
            copied.parent.mkdir(parents=True, exist_ok=True)
            expected = sha(member)
            shutil.copy2(member, copied)
            assert sha(copied) == expected == sha(member), 'Host input changed while freezing'
            rows.append(dict(source=str(member), frozen=str(copied), sha256=expected, bytes=size))
        result.append(str(target))
    (destination / 'inputs.json').write_text(json.dumps(rows, indent=2) + '\n')
    (destination / 'classpath.txt').write_text(os.pathsep.join(result))
    return os.pathsep.join(result)


def profile(host, output):
    output.mkdir()
    nonce = secrets.token_hex(16)
    ca = host / 'ca.pem'; destinations = host / 'destinations.tsv'
    assert ca.stat().st_size <= 16384 and destinations.stat().st_size <= 32768
    files = {
        'res/raw/p053_http_i2p_ca.pem': ca.read_bytes(),
        'assets/owned-i2p-destinations.tsv': destinations.read_bytes(),
        'res/xml/viewer_network_security.xml': b'''<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
  <domain-config cleartextTrafficPermitted="true">
    <domain includeSubdomains="true">onion</domain>
    <domain includeSubdomains="true">i2p</domain>
  </domain-config>
  <debug-overrides><trust-anchors><certificates src="@raw/p053_http_i2p_ca" /></trust-anchors></debug-overrides>
</network-security-config>
''',
    }
    metadata = dict(kind='p053-owned-http-i2p-profile', nonce=nonce,
                    caSha256=sha(ca), destinationsSha256=sha(destinations))
    files['assets/p053-http-i2p-profile.json'] = (json.dumps(metadata, sort_keys=True) + '\n').encode()
    for name, data in files.items():
        target = output / name; target.parent.mkdir(parents=True, exist_ok=True); target.write_bytes(data)
    manifest = dict(kind=metadata['kind'], nonce=nonce,
                    files={name: hashlib.sha256(data).hexdigest() for name, data in files.items()})
    (output / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')


def incarnation(child):
    proc = Path('/proc') / str(child.pid)
    stat = (proc / 'stat').read_text()
    return dict(pid=child.pid, ticks=int(stat[stat.rfind(')') + 1:].split()[19]),
                boot=Path('/proc/sys/kernel/random/boot_id').read_text().strip(),
                namespace=os.readlink('/proc/self/ns/pid'),
                cmdline=(proc / 'cmdline').read_bytes().replace(b'\0', b' ').decode())


def main():
    assert len(sys.argv) == 2, 'Fresh absolute output directory required'
    repo = Path(__file__).resolve().parents[2]
    output = Path(sys.argv[1])
    assert output.is_absolute() and output.resolve() == output
    assert output.is_relative_to(repo / '.scratch') and not output.exists()
    scope = os.environ.get('PURL_TEST_SCOPE', '')
    group = next(line.split(':', 2)[2] for line in Path('/proc/self/cgroup').read_text().splitlines() if line.startswith('0:'))
    assert scope and group.endswith('/' + scope + '.scope'), 'Use the actual existing capped scope'
    cgroup = Path('/sys/fs/cgroup' + group)
    assert (cgroup / 'memory.max').read_text().strip() == '6442450944'
    assert (cgroup / 'memory.high').read_text().strip() == '5368709120'
    assert (cgroup / 'memory.swap.max').read_text().strip() == '536870912'
    quota, period = map(int, (cgroup / 'cpu.max').read_text().split())
    assert quota == 3 * period
    assert os.environ.get('PURL_TEST_AVD') in ['Purl_P053_API30_ReadOnly', 'Purl_P053_API36_ReadOnly']
    assert os.environ.get('PURL_TEST_READ_ONLY') == '1' and os.environ.get('PURL_MIN_AVAILABLE_MIB') == '8192'
    output.mkdir(mode=0o700)
    for name in ['memory.max', 'memory.high', 'memory.swap.max', 'cpu.max']:
        (output / name).write_text((cgroup / name).read_text())
    env = os.environ.copy()
    assert not env.get('PURL_HTTP_I2P_PROFILE'), 'Wrapper owns the fresh fixture profile'
    env['PURL_HTTP_BOUNDS_TRIAL'] = '1'
    env['PURL_TEST_CLASS'] = 'crypto.crab.app.purl.httpbounds.HttpBoundsDeviceTest'
    java = Path(env['JAVA_HOME']) / 'bin/java'
    gradle = ['./gradlew', '--no-daemon', '--max-workers=1', '--no-parallel',
              '-Dorg.gradle.java.home=' + env['JAVA_HOME'],
              '-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8',
              '--init-script', 'scripts/test-http-bounds.init.gradle', '-PpurlHttpBoundsTrial=true']
    fixture = 'crypto.crab.app.purl.i2p.I2pOwnedTlsFixture'
    host = output / 'host'
    peer = None; runner = None; peer_identity = None
    lock = None

    def stop_signal(signum, frame):
        raise KeyboardInterrupt('Owned diagnostic interrupted')
    signal.signal(signal.SIGTERM, stop_signal); signal.signal(signal.SIGINT, stop_signal)

    def run(command, log, seconds, selected=env):
        with (output / log).open('wb') as stream:
            subprocess.run(command, cwd=repo, env=selected, stdout=stream, stderr=subprocess.STDOUT,
                           timeout=seconds, check=True)

    try:
        preflight = env.copy()
        for name in ['PURL_HTTP_BOUNDS_TRIAL', 'PURL_TEST_CLASS', 'PURL_TEST_READ_ONLY']:
            preflight.pop(name, None)
        run(['scripts/test-local.sh', '--check'], 'preflight.log', 30, preflight)
        lock = (repo / '.scratch/local-test.lock').open('a')
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        print('Phase A: current host fixture classpath and fresh credentials; emulator off.', flush=True)
        run(gradle + [':app:writeP053HttpFixtureClasspath'], 'classpath-build.log', 300)
        shutil.copy2(repo / 'app/build/p053-http-bounds/fixture-classpath-omitted.json', output / 'classpath-omitted.json')
        classpath = freeze((repo / 'app/build/p053-http-bounds/fixture-classpath.txt').read_text(), output / 'frozen')
        host_command = [str(java), '-Xmx256m', '-XX:MaxMetaspaceSize=128m', '-cp', classpath, fixture]
        run(host_command + ['prepare', str(host)], 'host-prepare.log', 60)
        profile(host, output / 'profile')
        env['PURL_HTTP_BOUNDS_TRIAL'] = 'i2p'
        env['PURL_HTTP_I2P_PROFILE'] = str(output / 'profile')
        env['PURL_TEST_CLASS'] = 'crypto.crab.app.purl.i2p.I2pHttpBoundsDeviceTest#selectedPrivateCallsUseOriginalI2pRouteAndRetire'
        print('Phase B: clean, assemble and verify exact CA/client/test artifacts; emulator off.', flush=True)
        run(gradle + ['--init-script', 'scripts/test-http-bounds-i2p.init.gradle', ':app:clean',
                      ':app:assembleDebug', ':app:assembleDebugAndroidTest', ':app:testDebugUnitTest', ':app:lintDebug'],
            'build.log', 600)
        run(['python3', 'scripts/probes/p053-http-android-verify.py', 'artifacts', str(output / 'artifacts')],
            'artifacts.log', 30)
        lock.close(); lock = None
        print('Phase C: original runner boots alone, with the host endpoint stopped.', flush=True)
        with (output / 'runner.log').open('wb') as stream:
            runner = subprocess.Popen(['scripts/test-local.sh', '--full'], cwd=repo, env=env,
                                      stdout=stream, stderr=subprocess.STDOUT)
        boot = output / 'profile/runner-boot-ready.json'
        end = time.monotonic() + 350
        while not boot.is_file():
            assert runner.poll() is None, 'Original runner stopped before healthy boot'
            assert time.monotonic() < end, 'Owned healthy-boot handoff deadline'
            time.sleep(0.2)
        boot_receipt = json.loads(boot.read_text())
        assert boot_receipt['nonce'] == json.loads((output / 'profile/manifest.json').read_text())['nonce']
        assert boot_receipt['sdk'] == (36 if env['PURL_TEST_AVD'] == 'Purl_P053_API36_ReadOnly' else 30)
        print('Phase D: original host endpoint after healthy boot; device tests still wait for its ready record.', flush=True)
        with (output / 'host-serve.log').open('wb') as stream:
            peer = subprocess.Popen(host_command + ['serve', str(host)], cwd=repo, env=env,
                                    stdout=stream, stderr=subprocess.STDOUT)
        peer_identity = incarnation(peer)
        (output / 'host-identity.json').write_text(json.dumps(peer_identity, indent=2) + '\n')
        end = time.monotonic() + 240
        while not (host / 'ready').is_file():
            assert peer.poll() is None, 'Original host fixture exited before readiness'
            assert time.monotonic() < end, 'Owned host readiness deadline'
            time.sleep(0.2)
        assert (host / 'ready').read_bytes() == b'three_owned_i2p_sessions\n'
        result = runner.wait(timeout=1000)
        assert result == 0, 'Exact I2P composition failed; inspect retained runner/UTP evidence'
        assert peer.poll() is None, 'Host fixture reached its independent deadline during the trial'
        (output / 'result.json').write_text(json.dumps(dict(status='COMPONENT_RUNNER_PASS_REQUIRES_EVIDENCE_RECONCILIATION',
                                                            profile_sha256=sha(output / 'profile/manifest.json')), indent=2) + '\n')
    finally:
        if lock is not None: lock.close()
        # Only direct owned children. The normal runner retires its own emulator.
        unresolved = None
        if runner is not None and runner.poll() is None:
            runner.terminate()
            try: runner.wait(timeout=20)
            except subprocess.TimeoutExpired: unresolved = RuntimeError('Runner retirement is unresolved; do not start another job')
        if peer is not None:
            if peer.poll() is None:
                peer.terminate()
                try: peer.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    peer.kill(); peer.wait(timeout=5)
            (output / 'host-retirement.json').write_text(json.dumps(dict(original=peer_identity,
                                                                       exit_code=peer.returncode,
                                                                       direct_child_wait_completed=True), indent=2) + '\n')
        if unresolved is not None: raise unresolved


if __name__ == '__main__':
    main()
