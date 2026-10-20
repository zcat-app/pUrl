#!/usr/bin/env python3
"""Exact diagnostic resources, published client and owned debugger result admission."""
from pathlib import Path
import hashlib,json,os,re,runpy,subprocess,sys,zipfile
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[2]
METHOD='ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger'
CLASS='crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest'
TERMINAL_METHODS={'stop':METHOD,'network':'ownedTlsPausedRequestNetworkLossRetiresWithoutReplay',
                 'screen':'ownedTlsPausedRequestScreenOffRetiresWithoutReplay','expiry':'ownedTlsExpiryWarnsAndStepRefusesWithoutReplay',
                 'resources':'ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay',
                 'forms':'ownedTlsNativeFormConsentDropAndStepsForwardOnlyOriginalPost',
                 'capacity':'ownedLogicalCapacityRefusesSeventeenthAndStopDisposesOriginalCallbacks',
                 'transport':'ownedTlsWithoutDebuggerUsesOriginalTransportAndRetires'}
FILES={'res/xml/viewer_network_security.xml','res/raw/p053_owned_debugger_ca.pem','assets/p053-owned-debugger.json'}

def method_for_terminal(terminal):
    assert terminal in TERMINAL_METHODS,'Exact owned debugger case required'
    return TERMINAL_METHODS[terminal]

def profile(directory):
    directory=Path(directory).resolve();assert directory.is_relative_to(ROOT/'.scratch')
    marker=directory/'manifest.json';assert marker.is_file() and not marker.is_symlink() and marker.stat().st_size<=8192
    data=json.loads(marker.read_text());assert set(data)=={'kind','nonce','files'} and data['kind']=='p053-owned-debugger'
    assert re.fullmatch('[a-f0-9]{32}',data['nonce']) and set(data['files'])==FILES
    members=[p for base in ['res','assets'] for p in (directory/base).rglob('*')]
    assert not any(p.is_symlink() for p in members)
    assert {str(p.relative_to(directory)) for p in members if p.is_file()}==FILES
    for name,expected in data['files'].items():
        path=directory/name;assert path.is_file() and not path.is_symlink() and path.resolve().is_relative_to(directory)
        assert path.stat().st_size <= (16384 if name.endswith('.pem') else 4096) and re.fullmatch('[a-f0-9]{64}',expected)
        assert hashlib.sha256(path.read_bytes()).hexdigest()==expected
    info=json.loads((directory/'assets/p053-owned-debugger.json').read_text())
    assert set(info)=={'kind','nonce','b32','destination'} and info['kind']==data['kind'] and info['nonce']==data['nonce']
    assert re.fullmatch(r'[a-z2-7]{52}\.b32\.i2p',info['b32']) and 500<=len(info['destination'])<=4096
    return data

def artifacts(output,ordinary=False):
    output.mkdir(parents=True,exist_ok=True)
    marker=None if ordinary else profile(os.environ['PURL_I2P_DEBUGGER_PROFILE'])
    definitions=runpy.run_path(str(ROOT/'scripts/probes/p053-http-android-verify.py'))['definitions']
    results={}
    aapt=Path(os.environ.get('ANDROID_HOME',str(Path.home()/'Android/Sdk')))/'build-tools/36.0.0/aapt2'
    for kind,path in [('main',ROOT/'app/build/outputs/apk/debug/app-debug.apk'),('test',ROOT/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk')]:
        classes=definitions(path)
        assert not any(n.startswith(('Lokhttp3/internal/http2/PurlBoundsTrial','Lcrypto/crab/app/purl/httpbounds/','Lcrypto/crab/app/purl/dnsvpn/','Lcrypto/crab/app/purl/dnsseed/','Lcrypto/crab/app/purl/archivecapture/','Lcrypto/crab/app/purl/dnsprefetch/','Lcrypto/crab/app/purl/ui/web/DnsPrefetchDeviceTest')) for n in classes)
        assert 'Lcrypto/crab/app/purl/i2p/I2pHttpBoundsDeviceTest;' not in classes
        assert ('L'+CLASS.replace('.','/')+';' in classes)==(kind=='test')
        assert ('Lcrypto/crab/app/purl/i2p/I2pDebuggerCallObservation;' in classes)==(kind=='test')
        for name in ['I2pClientDisposals','I2pClientDisposals$Task','I2pClientDisposals$Owner']:
            assert ('Lcrypto/crab/app/purl/i2p/'+name+';' in classes)==(kind=='main')
        for name in ['I2pClientDisposalsTest','I2pClientDisposalsSocketTest']:
            assert 'Lcrypto/crab/app/purl/i2p/'+name+';' not in classes
        assert 'Lcrypto/crab/app/purl/i2p/I2pOwnedTlsFixture;' not in classes
        with zipfile.ZipFile(path) as archive:
            forbidden={'assets/p053-http-bounds-trial.json','res/raw/p053_http_i2p_ca.pem','assets/p053-http-i2p-profile.json','assets/owned-i2p-destinations.tsv'}
            assert not forbidden.intersection(archive.namelist())
            for name in ['res/raw/p053_owned_debugger_ca.pem','assets/p053-owned-debugger.json']:
                present=not ordinary and ((kind=='main' and name.startswith('res/')) or (kind=='test' and name.startswith('assets/')))
                assert (name in archive.namelist())==present,(kind,name)
                if present:assert hashlib.sha256(archive.read(name)).hexdigest()==marker['files'][name]
        manifest=subprocess.check_output([str(aapt),'dump','xmltree',str(path),'--file','AndroidManifest.xml'],text=True,timeout=20)
        assert 'BIND_VPN_SERVICE' not in manifest and 'DnsVpnTrial' not in manifest
        (output/(path.name+'.manifest.txt')).write_text(manifest)
        if kind=='main':
            xml=subprocess.check_output([str(aapt),'dump','xmltree',str(path),'--file','res/xml/viewer_network_security.xml'],text=True,timeout=20)
            assert ('debug-overrides' in xml)==(not ordinary)
            (output/'network-security.txt').write_text(xml)
            if not ordinary:
                resources=subprocess.check_output([str(aapt),'dump','resources',str(path)],text=True,timeout=20)
                matches=[line for line in resources.splitlines() if re.fullmatch(r'\s*resource 0x[0-9a-fA-F]{8} raw/p053_owned_debugger_ca\s*',line)]
                assert len(matches)==1,matches
                identifier=re.search(r'0x[0-9a-fA-F]{8}',matches[0]);assert identifier and identifier.group() in xml
        results[kind]=dict(path=str(path),sha256=hashlib.sha256(path.read_bytes()).hexdigest())
    result=dict(status='ORDINARY_EXCLUSION_PASS' if ordinary else 'DIAGNOSTIC_ARTIFACTS_ONLY_NOT_RUNTIME',nonce=None if ordinary else marker['nonce'],apks=results)
    (output/'artifacts.json').write_text(json.dumps(result,indent=2)+'\n');return result

def results(output):
    terminal=os.environ.get('PURL_I2P_DEBUGGER_TERMINAL','stop');expected=method_for_terminal(terminal)
    cases=[]
    for path in (ROOT/'app/build/outputs/androidTest-results/connected/debug').glob('TEST*.xml'):
        cases+=list(ET.parse(path).getroot().iter('testcase'))
    assert len(cases)==1 and cases[0].get('classname')==CLASS and cases[0].get('name')==expected
    assert not any(cases[0].find(tag) is not None for tag in ['failure','error','skipped'])
    output.mkdir(parents=True,exist_ok=True)
    ending={'stop':'explicit Stop','network':'paused request network loss/replacement','screen':'paused request screen-off/return',
            'expiry':'held response final warning/expiry/STEP refusal and final retirement; no delivered body claim',
            'resources':'native subresource epoch/targeted DROP/off-on and final retirement',
            'forms':'native form consent/unsent DROP/two pre-send STEP/original body and final retirement',
            'capacity':'controlled original interceptor logical16/17th refusal/DROP/refill and final retirement',
            'transport':'transport-only control with debugger disabled and original retirement; not debugger/resource acceptance'}[terminal]
    status='OWNED_I2P_TRANSPORT_CONTROL_PASS_REQUIRES_IDENTITY_RECONCILIATION' if terminal=='transport' else 'OWNED_I2P_DEBUGGER_METHOD_PASS_REQUIRES_IDENTITY_RECONCILIATION'
    result=dict(status=status,terminal=terminal,cases=[dict(cases[0].attrib)],scope='Original owned TLS body/count/controls/'+ending+'. Not all B12, H2, DNS or P053 acceptance.')
    (output/'results.json').write_text(json.dumps(result,indent=2)+'\n');return result

def resource_receipts(host,output):
    source=host/'receipts.tsv';assert source.is_file() and not source.is_symlink() and source.stat().st_size<=65536
    raw=source.read_bytes();rows=[line.split('\t') for line in raw.decode('ascii').splitlines()]
    assert 0<len(rows)<=512 and all(len(row)==4 for row in rows)
    styles=[row for row in rows if row[2].startswith('debugger_style_')]
    assert len(styles)==1 and styles[0][1]=='0' and styles[0][3]=='0'
    assert styles[0][0].isdigit() and styles[0][2] in ('debugger_style_a','debugger_style_b')
    output.mkdir(parents=True,exist_ok=True)
    result=dict(status='OWNED_HOST_SINGLE_STYLESHEET_RECEIPT_ONLY',event=styles[0][2],source_sha256=hashlib.sha256(raw).hexdigest(),
                scope='One completed owned stylesheet response; requires the exact Android case, original host and source/artifact/retirement reconciliation.')
    (output/'resource-receipts.json').write_text(json.dumps(result,indent=2)+'\n');return result

def form_receipts(host,output):
    source=host/'receipts.tsv';assert source.is_file() and not source.is_symlink() and source.stat().st_size<=65536
    raw=source.read_bytes();rows=[line.split('\t') for line in raw.decode('ascii').splitlines()]
    assert 0<len(rows)<=512 and all(len(row)==4 for row in rows)
    body=b'value=pURL-owned-fixture&attempt=step';expected='debugger_form_body_'+hashlib.sha256(body).hexdigest()
    posts=[row for row in rows if row[2].startswith('debugger_form_body_')]
    assert len(posts)==1 and posts[0][1]=='0' and posts[0][2]==expected and posts[0][3]==str(len(body)) and posts[0][0].isdigit()
    output.mkdir(parents=True,exist_ok=True)
    result=dict(status='OWNED_HOST_SINGLE_EXACT_NATIVE_FORM_BODY_RECEIPT_ONLY',event=expected,bytes=len(body),source_sha256=hashlib.sha256(raw).hexdigest(),
                scope='One completed owned exact form body response; requires exact Android case and original source/artifact/retirement reconciliation. Not a transport ACK.')
    (output/'form-receipts.json').write_text(json.dumps(result,indent=2)+'\n');return result

def capacity_receipts(host,output):
    source=host/'receipts.tsv';assert source.is_file() and not source.is_symlink() and source.stat().st_size<=65536
    raw=source.read_bytes();rows=[line.split('\t') for line in raw.decode('ascii').splitlines()]
    assert 0<len(rows)<=512 and all(len(row)==4 and row[0].isdigit() for row in rows)
    for label in ['incoming_leases_ready','debugger_headers_held','debugger_body_written','debugger_release']:
        matched=[row for row in rows if row[2]==label]
        assert len(matched)==1 and matched[0][1]=='0'
        assert matched[0][3]==('1' if label=='incoming_leases_ready' else '130' if label=='debugger_body_written' else '0')
    assert not any(row[2] in ['other_path','debugger_capacity_path'] for row in rows)
    assert all(row[1]=='0' and row[3]=='0' for row in rows if row[2]=='debugger_favicon')
    output.mkdir(parents=True,exist_ok=True)
    result=dict(status='OWNED_HOST_POSITIVE_PREFIX_NO_UNEXPECTED_PATH_RECEIPT_ONLY',source_sha256=hashlib.sha256(raw).hexdigest(),
                scope='Positive original headers/body/release; exact owned favicon404 is classified separately. No capacity or unknown path receipt. Absence alone is not no-send proof; requires exact controlled-interceptor Android counters and full original retirement.')
    (output/'capacity-receipts.json').write_text(json.dumps(result,indent=2)+'\n');return result

if __name__=='__main__':
    mode,directory=sys.argv[1:];assert mode in ['profile','artifacts','ordinary','results','resource-receipts','form-receipts','capacity-receipts']
    if mode in ['resource-receipts','form-receipts','capacity-receipts']:
        configured=Path(os.environ['PURL_I2P_DEBUGGER_PROFILE']);profile(configured)
        selected={'resource-receipts':('resources',resource_receipts),'form-receipts':('forms',form_receipts),'capacity-receipts':('capacity',capacity_receipts)}[mode]
        assert os.environ.get('PURL_I2P_DEBUGGER_TERMINAL')==selected[0]
        result=selected[1](configured.parent/'host',Path(directory))
    else:result=profile(directory) if mode=='profile' else results(Path(directory)) if mode=='results' else artifacts(Path(directory),mode=='ordinary')
    print(json.dumps(result,indent=2))
