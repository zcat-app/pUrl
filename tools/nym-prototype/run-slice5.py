#!/usr/bin/env python3
"""One owned-package phone cell; device/file/permission scope stays explicit."""
import argparse
import base64
import hashlib
import importlib.util
import ipaddress
import json
from pathlib import Path
import shlex
import struct
import subprocess
import sys
import time
import urllib.request
import urllib.error
import uuid
import zipfile

ROOT=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('phone',ROOT/'run-phone.py')
phone=importlib.util.module_from_spec(spec);spec.loader.exec_module(phone)


def extract_previews(receipt,output):
    if receipt.get('result')!='PREVIEWS_READY' or receipt.get('cell')!='preview':
        raise RuntimeError('Native preview did not complete')
    for key in ('preview100','preview200'):
        raw=base64.b64decode(receipt[key],validate=True)
        if raw[:8]!=b'\x89PNG\r\n\x1a\n' or len(raw)>4*1024*1024:
            raise RuntimeError('Invalid owned-view PNG')
        width,height=struct.unpack('>II',raw[16:24])
        if not 1<=width<=4000 or not 1<=height<=4000:
            raise RuntimeError('Invalid preview bounds')
        (output/(key+'.png')).write_bytes(raw)


DNS_KEYS=('dnsAndroid','dnsDirectBefore','dnsNymControl','dnsNymHint','dnsDirectAfter')

def observe_dns(token):
    if len(token)!=32 or any(c not in '0123456789abcdef' for c in token):raise ValueError('Invalid DNS token')
    request=urllib.request.Request('https://am.i.mullvad.net/dnsleak/'+token,headers={'User-Agent':'pURL-P061-diagnostic'})
    try:
        with urllib.request.urlopen(request,timeout=20) as response:
            raw=response.read(16385);status=response.status
    except urllib.error.HTTPError as error:
        status=error.code;raw=error.read(16385)
    if len(raw)>16384 or status not in (200,404):raise RuntimeError('DNS observer response invalid')
    data=json.loads(raw)
    if status==200 and (not isinstance(data,list) or not all(isinstance(r,dict) and isinstance(r.get('ip'),str) for r in data)):
        raise RuntimeError('DNS observer records invalid')
    if status==200:
        for record in data:
            record['ip']=str(ipaddress.ip_address(record['ip']))
    if status==404 and data!={'error':'Invalid UUID'}:raise RuntimeError('Unknown DNS observer miss')
    return {'status':status,'records':data}

def dns_assessment(observations):
    def ips(key):
        row=observations[key]['after']
        return {r['ip'] for r in row['records']} if row['status']==200 else set()
    android=ips('dnsAndroid');nym=ips('dnsNymControl');hint=ips('dnsNymHint')
    if not android or not nym:return 'INCONCLUSIVE_CONTROLS'
    if android & nym:return 'INCONCLUSIVE_RESOLVER_OVERLAP'
    if hint & android:return 'SYSTEM_RESOLVER_OBSERVED_WITH_NYM'
    if hint & nym:return 'NYM_CONTROL_RESOLVER_OBSERVED_FOR_HINT'
    if hint:return 'INCONCLUSIVE_UNATTRIBUTED_RESOLVER'
    if ips('dnsDirectBefore') and ips('dnsDirectAfter'):
        return 'NO_NYM_HINT_OBSERVED_IN_CALIBRATED_WINDOW'
    return 'INCONCLUSIVE_HINT_CALIBRATION'

def replay_dns(facts,observer):
    observations=observer.get('observations',{})
    if set(observations)!=set(DNS_KEYS) or observations!=facts.get('dns'):raise RuntimeError('DNS observer identities do not match host receipt')
    computed=dns_assessment(observations)
    if computed!=observer.get('assessment') or computed!=facts.get('dnsAssessment'):raise RuntimeError('DNS assessment mismatch')
    return computed

def check_network_recovery(receipt):
    restored=receipt.get('networkRestored',{});selected=receipt.get('recoverySelectedNetwork')
    def wifi(row):return row.get('wifi') is True and row.get('vpn') is False and row.get('validated') is True
    if not selected or selected!=restored.get('network') or not wifi(restored):raise RuntimeError('Missing selected validated Wi-Fi recovery')
    admission=receipt.get('recoveryAdmission',{});observed=admission.get('observed',{})
    if admission.get('matched') is not True or admission.get('selected')!=selected or observed.get('network')!=selected or not wifi(observed):
        raise RuntimeError('Recovery admission does not match selected Wi-Fi')
    activities=receipt.get('activities',[])
    if len(activities)!=2 or activities[1].get('expectedDefaultNetwork')!=selected:raise RuntimeError('Recovery owner captured a different Network')
    check_network_scope(selected,activities[1].get('networkEvents',[]))
    after=receipt.get('networkAfter',{})
    if after.get('network')!=selected or not wifi(after):raise RuntimeError('Recovery final Network/conditions changed')


def check_network_scope(expected,events,allow_disconnect=False):
    disconnected=False
    for event in events:
        kind=event.get('event')
        if kind=='original-lost':
            if event.get('network')!=expected:raise RuntimeError('Loss event does not belong to original Network')
            if not allow_disconnect:raise RuntimeError('Resource/DNS scope lost its original default Network')
            disconnected=True
        elif kind=='default-replaced' or (kind=='available' and event.get('network')!=expected):
            if not allow_disconnect or not disconnected:raise RuntimeError('Original default Network replaced during scope')

def check_network_receipt(receipt,cell):
    expected=receipt.get('networkBefore',{}).get('network')
    after=receipt.get('networkAfter',{}).get('network')
    if cell not in ('network','preview') and expected is not None and after is not None and expected!=after:
        raise RuntimeError('Default Network endpoints differ for stable scope')
    if receipt.get('networkEvents'):
        if expected is None:raise RuntimeError('Missing original default Network')
        check_network_scope(expected,receipt['networkEvents'],cell=='network')
    for index,activity in enumerate(receipt.get('activities',[])):
        if activity.get('networkEvents'):
            original=activity.get('expectedDefaultNetwork')
            if original is None:raise RuntimeError('Missing Activity original default Network')
            check_network_scope(original,activity['networkEvents'],cell=='network' and index==0)


def validate(receipt,cell,run_id):
    if receipt.get('runId')!=run_id or receipt.get('slice')!=5 or receipt.get('cell')!=cell:raise RuntimeError('Wrong probe receipt')
    expected={'preview':'PREVIEWS_READY','background':'BACKGROUND_CELL_COMPLETED','vpn':'VPN_CELL_COMPLETED',
              'network':'NETWORK_CELL_COMPLETED','dns':'DNS_CELL_COMPLETED','resource':'RESOURCE_CELL_COMPLETED','ownership':'OWNERSHIP_CELL_COMPLETED','binding':'BINDING_CELL_COMPLETED'}[cell]
    if receipt.get('result')!=expected:raise RuntimeError('Phone cell failed: '+str(receipt.get('failure',receipt.get('result'))))
    if any(key.endswith('CleanupFailure') for key in receipt):raise RuntimeError('Phone cleanup incomplete')
    if any(a.get('failure') for a in receipt.get('activities',[])):raise RuntimeError('Original Activity observations incomplete')
    for route in receipt.get('routes',[]):
        client=route.get('client',{})
        if not route.get('retired') or not all(client.get(key) is True for key in ('binderDead','listenerRefused','callerJoined')):
            raise RuntimeError('Original Nym process retirement not proved')
        if not all(route.get('viewer',{}).get(k) is True for k in ('callsRetired','brokerRetired','destroyed','proxyCleared')):
            raise RuntimeError('Original renderer retirement not proved')
    if cell!='ownership':check_network_receipt(receipt,cell)
    if cell=='binding':
        cases=receipt.get('bindingCases',[])
        if len(cases)!=2:raise RuntimeError('Missing original binding cases')
        for index,row in enumerate(cases):
            client=row.get('client',{})
            if row.get('controlled') is not True or row.get('revokedDuringBinding') is not (index==0) or row.get('startMessagesBeforeRelease')!=0:
                raise RuntimeError('Wrong controlled binding ordering')
            if not all(row.get(k) is True for k in ('startCallerJoined','replacementRefusedBeforeRetirement','retired')):
                raise RuntimeError('Original bound resources/caller not retired')
            if type(client.get('sdkStartMessages')) is not int or client['sdkStartMessages']!=index:
                raise RuntimeError('Wrong original SDK START count')
            common=('bindingAttempted','replyThreadStarted','binderObservedBeforeStart','binderDead','callerJoined','replyThreadJoined')
            required=common+ (('unstartedRetirementReceipt','neverOwnedSdkListener','unstartedResourcesRetired','replyThreadJoined') if index==0 else ('listenerRefused','startReceipt'))
            if not all(client.get(k) is True for k in required):raise RuntimeError('Missing original binding retirement witnesses')
            if index==0 and (row.get('refusedAfterBinding') is not True or client.get('startAdmissionCurrent') is not False):
                raise RuntimeError('Revoked pending binding was not refused')
            if index==1 and client.get('startAdmissionCurrent') is not True:raise RuntimeError('Matching binding not admitted')
    if cell=='ownership':
        if not all(receipt.get(k) is True for k in ('ownedControlJoined','ownedControlRevocationCompleted','ownedControlStopClaim','ownedControlValidStop','listenerOpenAfterOwnerLoss','controlledNetworkReplacement','actualNetworkUnchanged','controlledRecoveryRefusedBeforeStart')) or receipt.get('replacementReason')!='NETWORK_REPLACED':
            raise RuntimeError('Original control/network ownership evidence incomplete')
        late=[r for r in receipt.get('requests',[]) if r.get('phase','').startswith('ownership-late-warm-') or r.get('phase')=='ownership-network-late']
        if sorted(r.get('phase') for r in late)!=['ownership-late-warm-0','ownership-late-warm-1','ownership-late-warm-2','ownership-network-late']:
            raise RuntimeError('Missing late original control attempts')
        if any(not r.get('registrationRefused') or 'status' in r or r.get('connects')!=[] or r.get('dnsLookups')!=[] for r in late):
            raise RuntimeError('Late control connected after original owner revocation')
        routes=receipt.get('routes',[])
        if len(routes)!=2 or any(type(r.get('client',{}).get('generation')) is not int for r in routes):raise RuntimeError('Missing original control generations')
        generations=[r['client']['generation'] for r in routes]
        if not 0<generations[0]<generations[1]:raise RuntimeError('Invalid original control generations')
        for row in late:
            expected=generations[1] if row['phase']=='ownership-network-late' else generations[0]
            if type(row.get('generation')) is not int or row['generation']!=expected or row.get('proxy')!='SOCKS':
                raise RuntimeError('Late control does not belong to its original generation')
        for index,counts in enumerate(((2,3,1),(1,1,0))):
            pool=routes[index].get('controls',{})
            if any(type(pool.get(k)) is not int or pool[k]!=v for k,v in zip(('registered','refused','cancelled'),counts)):
                raise RuntimeError('Original control ownership counts incomplete')
        active=[r for r in receipt.get('requests',[]) if r.get('phase')=='ownership-active']
        if len(active)!=1 or 'status' in active[0] or not active[0].get('failureType') or active[0].get('proxy')!='SOCKS' or active[0].get('generation')!=generations[0] or not active[0].get('connects'):
            raise RuntimeError('Original active control was not cancelled before HTTP')
        for route in receipt.get('routes',[]):
            controls=route.get('controls',{})
            if controls.get('retired') is not True or controls.get('active')!=0 or controls.get('producers')!=0:raise RuntimeError('Original control callers remain live')
    if cell=='background' and (not receipt.get('backgroundOwnsCancellation') or not receipt.get('oldCallbackRejected')
            or any(receipt.get(k)!=0 for k in ('resumeAutomaticLoads','resumeAutomaticControlCalls','readyAutomaticLoads'))):
        raise RuntimeError('Background/recovery evidence incomplete')
    if cell=='network' and (receipt.get('lossReason')!='NETWORK_LOST' or not receipt.get('lostRouteLoadRefused')
            or any(receipt.get(k)!=0 for k in ('networkAutomaticLoads','networkAutomaticControlCalls'))):
        raise RuntimeError('Network recovery evidence incomplete')
    if cell=='network':
        check_network_recovery(receipt)
        controls={r.get('phase'):r for r in receipt.get('requests',[])}
        try:
            direct=json.loads(controls['direct-after']['body'])['ip'];nym=json.loads(controls['network-recovery-ip']['body'])['ip']
        except (KeyError,ValueError,TypeError):raise RuntimeError('Missing restored-network IP controls')
        if direct==nym:raise RuntimeError('Recovered Nym route indistinguishable from restored ordinary route')
    if cell=='vpn' and not all(receipt.get(k,{}).get('vpn') is True for k in ('networkBefore','networkAfter')):
        raise RuntimeError('VPN coexistence not observed throughout endpoints')
    if cell=='resource':
        windows=receipt.get('windows',[])
        if [w.get('phase') for w in windows]!=['idle-before','nym-idle','idle-after']:raise RuntimeError('Incomplete resource windows')
        for window,duration in zip(windows,(120000,180000,120000)):
            start=window.get('start',{});end=window.get('end',{})
            try:
                elapsed=end['atMs']-start['atMs']
                delta=(end['txBytes']-start['txBytes'])+(end['rxBytes']-start['rxBytes'])
                valid=(elapsed>=duration and elapsed==window['elapsedMs'] and delta==window['uidBytes'] and delta>=0
                       and all(end[k]>=start[k]>=0 for k in ('txBytes','rxBytes'))
                       and start['uid']==end['uid']==receipt['uid'])
            except (KeyError,TypeError):valid=False
            if not valid:raise RuntimeError('Invalid original resource counter interval')
        if not receipt.get('routes'):raise RuntimeError('No measured Nym process')
        if not all(r['client'].get('sdkDisconnectObserved') is True and not r['client'].get('forcedRetirementAfterDisconnectDeadline') for r in receipt['routes']):
            raise RuntimeError('Original SDK liveness through the measured interval not established')
        controls=[r for r in receipt.get('requests',[]) if r.get('phase')=='resource-positive']
        if len(controls)!=1 or controls[0].get('status')!=200 or controls[0].get('failureType') or controls[0].get('dnsLookups')!=[]:
            raise RuntimeError('Working original Nym HTTPS control not established')
        try:ipaddress.ip_address(json.loads(controls[0]['body'])['ip'])
        except (KeyError,ValueError,TypeError):raise RuntimeError('Nym resource control did not return a numeric IP')
    if cell not in ('preview','resource','binding') and not receipt.get('routes'):raise RuntimeError('No original Nym route')
    if receipt.get('driverFinished') is not True:raise RuntimeError('Original driver did not complete cleanup')

def read_owned(adb,run_id):
    value=subprocess.run(adb+['exec-out','run-as',phone.PACKAGE,'cat','no_backup/slice1-report.json'],capture_output=True,timeout=10)
    if value.returncode:return None
    try:receipt=json.loads(value.stdout)
    except (ValueError,UnicodeError):return None
    return receipt if receipt.get('runId')==run_id else None


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--adb',required=True)
    parser.add_argument('--serial',required=True)
    parser.add_argument('--cell',choices=['preview','background','vpn','network','dns','resource','ownership','binding'],required=True)
    parser.add_argument('--output',type=Path,required=True)
    parser.add_argument('--usb-attached-data-only',action='store_true')
    args=parser.parse_args()
    if args.usb_attached_data_only and args.cell!='resource':parser.error('USB data-only mode requires resource cell')
    adb=[args.adb,'-s',args.serial]
    if phone.probe_installed(adb):raise RuntimeError('Preserve existing probe installation')
    apk=ROOT/'android/build/outputs/apk/debug/nymPrototype-debug.apk'
    if not apk.is_file():parser.error('Build the owned diagnostic first')
    args.output.mkdir(parents=True,exist_ok=False)
    with zipfile.ZipFile(apk) as archive:native=archive.read('lib/arm64-v8a/libpurl_nym_probe.so')
    sources=[p for p in ROOT.rglob('*') if p.is_file() and p.suffix in ('.java','.rs','.py','.xml','.gradle','.toml','.lock')
             and not any(x in ('build','target','__pycache__') for x in p.relative_to(ROOT).parts)]
    run_id=str(uuid.uuid4())
    facts={'cell':args.cell,'runId':run_id,'apkSha256':hashlib.sha256(apk.read_bytes()).hexdigest(),
           'nativeSha256':hashlib.sha256(native).hexdigest(),'installState':'unconfirmed','usbAttachedDataOnly':args.usb_attached_data_only,
           'sourceSha256':{str(p.relative_to(ROOT)):hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(sources)}}
    owned=False;errors=[];dns={}
    if args.cell=='dns':
        for key in DNS_KEYS:
            token=uuid.uuid4().hex;before=observe_dns(token)
            if before['status']!=404:raise RuntimeError('Fresh DNS token already observed')
            dns[key]={'token':token,'before':before}
        facts['dns']=dns
    try:
        try:subprocess.run(adb+['install','--no-streaming','-R',str(apk)],check=True,capture_output=True,timeout=90)
        except subprocess.CalledProcessError as error:
            message=(error.stdout or b'')+(error.stderr or b'')
            facts['installState']='rejected' if b'Failure [INSTALL_' in message else 'indeterminate'
            raise
        except subprocess.TimeoutExpired:
            facts['installState']='indeterminate';raise
        owned=True;facts['installState']='confirmed-owned'
        command=['am','instrument','-r','-e','cell',args.cell,'-e','runId',run_id]
        if args.usb_attached_data_only:command+=['-e','usbAttachedDataOnly','true']
        for key,row in dns.items():command+=['-e',key,row['token']]
        if args.cell!='resource':command.insert(2,'-w')
        command.append(phone.PACKAGE+'/.NymPhoneProbe')
        with (args.output/'instrumentation.txt').open('wb') as log:
            process=subprocess.Popen(adb+['shell',shlex.join(command)],stdout=log,stderr=subprocess.STDOUT)
            deadline=time.monotonic()+(1500 if args.cell=='resource' else 600)
            last_phase=None;terminal=False;seen_receipt=False;began=time.monotonic()
            while time.monotonic()<deadline:
                try:receipt=read_owned(adb,run_id)
                except subprocess.TimeoutExpired:receipt=None
                if process.poll() not in (None,0):raise RuntimeError('Instrumentation launch failed')
                if not seen_receipt and time.monotonic()-began>60:raise RuntimeError('No original probe receipt within startup deadline')
                if receipt:
                    seen_receipt=True
                    phase=receipt.get('phase')
                    if phase!=last_phase:print('PHONE_PHASE '+str(phase),flush=True);last_phase=phase
                    if receipt.get('result')=='FAILED':terminal=True;break
                    if args.cell=='resource':
                        # Completion is read only after physical USB reconnection, never a global network command.
                        if receipt.get('driverFinished') is True:
                            time.sleep(2);terminal=True;break
                if args.cell!='resource' and process.poll() is not None:terminal=True;break
                time.sleep(2)
            if not terminal:
                process.terminate();process.wait(timeout=10);raise RuntimeError('Host cell deadline')
            if args.cell!='resource' and process.wait(timeout=15)!=0:raise RuntimeError('Instrumentation transport failed')
        if dns:
            time.sleep(5)
            for key,row in dns.items():row['after']=observe_dns(row['token'])
            facts['dnsAssessment']=dns_assessment(dns)
            (args.output/'dns-observer.json').write_text(json.dumps({'observations':dns,'assessment':facts['dnsAssessment']},indent=2)+'\n')
    except Exception as error:
        facts['runFailure']=repr(error);raise
    finally:
        if owned:errors=phone.cleanup_probe(adb,args.output,facts)
        else:
            (args.output/'host.json').write_text(json.dumps(facts,indent=2)+'\n')
            if facts['installState'] in ('unconfirmed','indeterminate'):
                print('Uncertain installation preserved; explicit disposition required before app access.',file=sys.stderr)
    if errors:raise RuntimeError('Owned package cleanup failed')
    receipt=json.loads((args.output/'slice1-report.json').read_text())
    validate(receipt,args.cell,run_id)
    if args.cell=='preview':extract_previews(receipt,args.output)
    print(receipt['result'],flush=True)
    if dns:
        observer=json.loads((args.output/'dns-observer.json').read_text())
        print('DNS_OBSERVER '+replay_dns(facts,observer),flush=True)


if __name__=='__main__':main()
