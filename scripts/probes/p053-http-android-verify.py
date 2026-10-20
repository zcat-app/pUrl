#!/usr/bin/env python3
"""Admit actual diagnostic DEX/resources and the exact fixed device batch."""
from pathlib import Path
from collections import Counter
import hashlib
import json
import os
import struct
import sys
import xml.etree.ElementTree as ET
import zipfile


def definitions(apk):
    found = []
    with zipfile.ZipFile(apk) as archive:
        for name in archive.namelist():
            if not (name.startswith('classes') and name.endswith('.dex')):
                continue
            data = archive.read(name)
            assert data[:4] == b'dex\n'
            string_count, string_offset, type_count, type_offset = struct.unpack_from('<4I', data, 56)
            class_count, class_offset = struct.unpack_from('<2I', data, 96)
            strings = []
            for index in range(string_count):
                offset = struct.unpack_from('<I', data, string_offset + index * 4)[0]
                while data[offset] & 128:
                    offset += 1
                offset += 1
                strings.append(data[offset:data.index(0, offset)])
            types = [strings[struct.unpack_from('<I', data, type_offset + index * 4)[0]] for index in range(type_count)]
            found.extend(types[struct.unpack_from('<I', data, class_offset + index * 32)[0]].decode('ascii')
                         for index in range(class_count))
    assert not [key for key, count in Counter(found).items() if count != 1], 'Duplicate DEX definitions'
    return set(found)


def main():
    repo = Path(__file__).resolve().parents[2]
    mode, output = sys.argv[1:]
    output = Path(output)
    output.mkdir(parents=True, exist_ok=True)
    if mode == 'artifacts':
        built = repo / '.scratch/p053-http-bounds-trial/android-built-2'
        app = repo / 'app/build/outputs/apk/debug/app-debug.apk'
        test = repo / 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
        expected = {'L' + str(p.relative_to(built / 'classes'))[:-6] + ';'
                    for p in (built / 'classes').rglob('*.class')}
        assert len(expected) == 405
        actual, tests = definitions(app), definitions(test)
        assert expected <= actual, sorted(expected - actual)
        # D8's ordinary compatibility output includes20 Android namespace
        # definitions. Compare the actual source-pinned ordinary APK instead of
        # treating that entire namespace as a host-stub signature.
        baseline = repo / '.scratch/p053-library-memory-separation-api30-1/evidence/app-debug.apk'
        assert hashlib.sha256(baseline.read_bytes()).hexdigest() == 'b8375a5623100ed923d45b5d01f529afd9015623da8579da0ed096458c6c4d9c'
        ordinary = definitions(baseline)
        framework = lambda names: {n for n in names if n.startswith(('Landroid/os/', 'Landroid/util/'))}
        assert framework(actual) == framework(ordinary) and len(framework(actual)) == 20
        assert not {'Landroid/os/Build;', 'Landroid/os/Build$VERSION;', 'Landroid/util/Log;'}.intersection(actual)
        assert not any(n.startswith('Lcrypto/crab/app/purl/httpbounds/') for n in actual)
        assert 'Lcrypto/crab/app/purl/i2p/I2pHttpBoundsDeviceTest;' not in actual
        assert 'Lcrypto/crab/app/purl/httpbounds/HttpBoundsDeviceTest;' in tests
        assert not expected.intersection(tests), 'Client definitions mixed into test APK'
        with zipfile.ZipFile(app) as archive:
            marker = json.loads(archive.read('assets/p053-http-bounds-trial.json'))
            assert marker['diagnosticOnly'] and marker['classes'] == 405 and not marker['androidStubsPackaged']
            suffix = archive.read('assets/PublicSuffixDatabase.list')
            assert len(suffix) == 132737
            # Preserve the source license even if AGP omits conventional META-INF licenses.
            license_data = archive.read('assets/p053-http-bounds-LICENSE.txt')
            assert hashlib.sha256(license_data).hexdigest() == 'cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30'
            if os.environ.get('PURL_HTTP_BOUNDS_TRIAL') == 'i2p':
                profile = Path(os.environ['PURL_HTTP_I2P_PROFILE'])
                manifest = json.loads((profile / 'manifest.json').read_text())
                ca = archive.read('res/raw/p053_http_i2p_ca.pem')
                assert hashlib.sha256(ca).hexdigest() == manifest['files']['res/raw/p053_http_i2p_ca.pem']
                assert 'Lcrypto/crab/app/purl/i2p/I2pHttpBoundsDeviceTest;' in tests
                with zipfile.ZipFile(test) as instrumentation:
                    for name in ['assets/owned-i2p-destinations.tsv', 'assets/p053-http-i2p-profile.json']:
                        assert hashlib.sha256(instrumentation.read(name)).hexdigest() == manifest['files'][name]
            else:
                assert 'res/raw/p053_http_i2p_ca.pem' not in archive.namelist(), 'Stale fixture CA'
        graph = repo / 'app/build/p053-http-bounds/resolved-graph.json'
        assert len(json.loads(graph.read_text())) == 4
        (output / 'resolved-graph.json').write_bytes(graph.read_bytes())
        result = dict(status='ARTIFACTS_ADMITTED_NOT_RUNTIME', complete_source_classes=len(expected),
                      host_android_stubs=False, fixture_classes_in_main=False,
                      apks={p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in [app, test]})
    else:
        assert mode == 'results'
        expected = {'hpackFieldLimitOverTls', 'queuedHeaderLimitOverTls', 'headerCharacterLimitOverTls',
                    'dataWindowLimitOverTls', 'controlTaskLimitOverTls', 'pushRefusedOverTls',
                    'defaultHttp2PreservedOverTls', 'exactHttp1BodyOverTls', 'wrongHostnameRefused',
                    'untrustedCertificateRefused'}
        cases = []
        for path in (repo / 'app/build/outputs/androidTest-results/connected/debug').glob('*.xml'):
            cases.extend(ET.parse(path).getroot().iter('testcase'))
        if os.environ.get('PURL_HTTP_BOUNDS_TRIAL') == 'i2p':
            assert len(cases) == 1 and cases[0].attrib['name'] == 'selectedPrivateCallsUseOriginalI2pRouteAndRetire'
            assert cases[0].attrib['classname'] == 'crypto.crab.app.purl.i2p.I2pHttpBoundsDeviceTest'
            assert not any(cases[0].find(tag) is not None for tag in ['failure', 'error', 'skipped'])
            result = dict(status='PASS_ORIGINAL_I2P_TLS_COMPONENT', cases=[dict(cases[0].attrib)],
                          scope='Not a complete B12 resource allowance or worker pause acknowledgement')
            (output / (mode + '.json')).write_text(json.dumps(result, indent=2) + '\n')
            print(json.dumps(result)); return
        assert len(cases) == 10 and {c.attrib['name'] for c in cases} == expected
        assert all(c.attrib['classname'] == 'crypto.crab.app.purl.httpbounds.HttpBoundsDeviceTest'
                   and not any(c.find(tag) is not None for tag in ['failure', 'error', 'skipped']) for c in cases)
        result = dict(status='PASS_FIXED_ANDROID_TLS_COMPONENTS', cases=[dict(c.attrib) for c in cases],
                      scope='Not I2P composition, complete B-12 ledger or shipping-fork acceptance')
    (output / (mode + '.json')).write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result))


if __name__ == '__main__':
    main()
