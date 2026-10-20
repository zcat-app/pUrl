#!/usr/bin/env python3
"""Build the explicitly approved diagnostic AAR from the accepted complete source.

Requires existing ignored, hash-pinned host-trial inputs. No downloads, published
client classes, host Android stubs, shipping dependency changes or patch expansion.
Run under the local runner's resource scope, before starting its emulator.
"""
from pathlib import Path
import hashlib
import io
import json
import os
import shutil
import subprocess
import zipfile


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    repo = Path(__file__).resolve().parents[2]
    root = repo / '.scratch/p053-http-bounds-trial'
    manifest = root / 'full-source-accepted-input-artifact-sha256.json'
    assert digest(manifest) == 'eb2f933552ac16ea3179d01cd3c28ea126d3f59f48bceefed19ac928d1360cbc'
    accepted = json.loads(manifest.read_text())
    assert len(accepted) == 1204
    for relative, expected in accepted.items():
        assert digest(root / relative) == expected, relative
    original = root / 'full-patched-1'
    # Verify external SDK/compiler/dependency inputs as well as the accepted tree.
    for row in json.loads((original / 'inputs.json').read_text()):
        assert digest(Path(row['path'])) == row['sha256'], row['path']
    license_file = root / 'android-inputs-1/LICENSE.txt'
    assert digest(license_file) == 'cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30'
    cache = Path(os.environ.get('GRADLE_USER_HOME', str(Path.home() / '.gradle')))
    aar_inputs = list((cache / 'caches/modules-2/files-2.1/com.squareup.okhttp3/okhttp-android/5.5.0').rglob('*.aar'))
    assert len(aar_inputs) == 1
    published = aar_inputs[0]
    # The classes from this AAR are NEVER used. Only original packaging/data.
    out = root / 'android-built-2'
    if out.exists():
        result = json.loads((out / 'result.json').read_text())
        assert result['status'] == 'BUILT_DIAGNOSTIC_ONLY'
        assert result['packager_sha256'] == digest(Path(__file__).resolve())
        assert result['published_aar_sha256'] == digest(published)
        for relative, expected in result['outputs'].items():
            assert digest(out / relative) == expected, relative
        print('Verified existing complete diagnostic build and all inputs')
        return
    out.mkdir()
    shutil.copytree(original / 'src', out / 'src')
    command = json.loads((original / 'command.json').read_text())
    command = [part.replace(str(original / 'src'), str(out / 'src')) for part in command]
    command[command.index('-d') + 1] = str(out / 'classes')
    cp = command[command.index('-classpath') + 1]
    assert '/platforms/android-37.1/android.jar' in cp and 'host-stub' not in cp
    assert len([p for p in (out / 'src').rglob('*.kt')]) == 174
    (out / 'command.json').write_text(json.dumps(command, indent=2) + '\n')
    built = subprocess.run(command, cwd=repo, capture_output=True, text=True, timeout=180)
    (out / 'compile.log').write_text(built.stdout + built.stderr)
    assert built.returncode == 0, (out / 'compile.log')
    classes = sorted((out / 'classes').rglob('*.class'))
    assert len(classes) == 405
    assert not (out / 'classes/android').exists()
    # Identical inputs/compiler produce identical class and Kotlin module bytes.
    for path in (out / 'classes').rglob('*'):
        if path.is_file():
            assert path.read_bytes() == (original / 'classes' / path.relative_to(out / 'classes')).read_bytes(), path
    trial = dict(diagnosticOnly=True, sourceManifestSha256=digest(manifest), sourceFiles=174,
                 classes=405, compiler='K2 2.4.20', androidStubsPackaged=False)
    jar_bytes = io.BytesIO()
    with zipfile.ZipFile(jar_bytes, 'w', zipfile.ZIP_DEFLATED) as jar:
        for path in sorted((out / 'classes').rglob('*')):
            if path.is_file():
                jar.writestr(str(path.relative_to(out / 'classes')), path.read_bytes())
        jar.writestr('META-INF/LICENSE.txt', license_file.read_bytes())
        jar.writestr('META-INF/PURL-DIAGNOSTIC.txt', 'Modified complete OkHttp5.5.0 source; emulator-only P-053 bounds trial.\n')
    coordinate = out / 'maven/crypto/crab/app/purl/diagnostic/okhttp-bounds/5.5.0-p053-2'
    coordinate.mkdir(parents=True)
    target = coordinate / 'okhttp-bounds-5.5.0-p053-2.aar'
    with zipfile.ZipFile(published) as upstream, zipfile.ZipFile(target, 'w', zipfile.ZIP_DEFLATED) as aar:
        original_names = {n for n in upstream.namelist() if not n.endswith('/')}
        assert original_names == {'R.txt', 'AndroidManifest.xml', 'classes.jar', 'proguard.txt',
                                  'META-INF/com/android/build/gradle/aar-metadata.properties',
                                  'assets/PublicSuffixDatabase.list'}, original_names
        for name in sorted(original_names - {'classes.jar'}):
            aar.writestr(name, upstream.read(name))
        aar.writestr('classes.jar', jar_bytes.getvalue())
        aar.writestr('assets/p053-http-bounds-trial.json', json.dumps(trial, sort_keys=True))
        aar.writestr('assets/p053-http-bounds-LICENSE.txt', license_file.read_bytes())
    dependencies = [('org.jetbrains.kotlin', 'kotlin-stdlib', '2.4.20'),
                    ('com.squareup.okio', 'okio-jvm', '3.18.1'),
                    ('androidx.annotation', 'annotation-jvm', '1.10.0'),
                    ('androidx.startup', 'startup-runtime', '1.2.0')]
    pom = coordinate / 'okhttp-bounds-5.5.0-p053-2.pom'
    pom.write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion>'
                   '<groupId>crypto.crab.app.purl.diagnostic</groupId><artifactId>okhttp-bounds</artifactId>'
                   '<version>5.5.0-p053-2</version><packaging>aar</packaging><dependencies>' + ''.join(
                       f'<dependency><groupId>{g}</groupId><artifactId>{a}</artifactId><version>{v}</version></dependency>'
                       for g, a, v in dependencies) + '</dependencies></project>\n')
    previous = root / 'android-built-1/maven/crypto/crab/app/purl/diagnostic/okhttp-bounds/5.5.0-p053-1/okhttp-bounds-5.5.0-p053-1.aar'
    def contents(path):
        with zipfile.ZipFile(path) as aar:
            entries = {n: aar.read(n) for n in aar.namelist()}
        with zipfile.ZipFile(io.BytesIO(entries.pop('classes.jar'))) as jar:
            entries.update({'classes.jar/' + n: jar.read(n) for n in jar.namelist()})
        return entries
    assert contents(target) == contents(previous), 'Portability change altered actual runtime bytes'
    outputs = {str(p.relative_to(out)): digest(p) for p in out.rglob('*') if p.is_file()}
    result = dict(status='BUILT_DIAGNOSTIC_ONLY', packager_sha256=digest(Path(__file__).resolve()),
                  published_aar_sha256=digest(published), previous_runtime_contents_equal=True,
                  outputs=outputs, **trial)
    (out / 'result.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps({k: v for k, v in result.items() if k != 'outputs'}))


if __name__ == '__main__':
    main()
