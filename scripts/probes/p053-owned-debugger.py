#!/usr/bin/env python3
"""Bounded owned-I2P debugger trial with the published client and original runner."""
from pathlib import Path
import fcntl,hashlib,json,os,re,runpy,secrets,shutil,signal,subprocess,sys,tarfile,time,zipfile
ROOT=Path(__file__).resolve().parents[2]
shared=runpy.run_path(str(ROOT/'scripts/probes/p053-http-i2p.py'))
freeze,incarnation=shared['freeze'],shared['incarnation']
def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def disk_headroom():
 facts=os.statvfs(ROOT);available=facts.f_bavail*facts.f_frsize
 assert available>=10*1024**3,'Owned debugger trial needs10GiB free host disk before build/guest launch'
 print('Available host disk: '+str(available)+' bytes (minimum10737418240).',flush=True)
def post_build_headroom(output):
 # No guest/peer exists yet. This observes the unchanged floor, never retries runtime.
 until=time.monotonic()+30;samples=[]
 for _ in range(32):
  available=int(next(line.split()[1] for line in Path('/proc/meminfo').read_text().splitlines() if line.startswith('MemAvailable:')))//1024
  samples.append(dict(time=time.time(),available_mib=available))
  admitted=available>=8192
  (output/'post-build-headroom.json').write_text(json.dumps(dict(required_mib=8192,admitted=admitted,samples=samples),indent=2)+'\n')
  if admitted:return
  remaining=until-time.monotonic()
  if remaining<=0:break
  time.sleep(min(1,remaining))
 raise AssertionError('Post-build headroom did not reach8192MiB within30s; no guest/peer launched')
def stage_host_peer_cache(source,host,output):
 source=Path(source)
 assert source.is_absolute() and source.resolve()==source and source.is_relative_to(ROOT/'.scratch')
 def unique(pairs):
  result=dict(pairs);assert len(result)==len(pairs),'Duplicate cache metadata';return result
 manifest=source/'manifest.json';assert manifest.resolve()==manifest and manifest.is_file()
 with manifest.open('rb') as stream:raw=stream.read(65537)
 assert len(raw)<=65536
 data=json.loads(raw,object_pairs_hook=unique)
 assert set(data)=={'version','files'} and type(data['version']) is int and data['version']==1
 files=data['files'];assert isinstance(files,dict) and 20<=len(files)<=256
 staged=[];total=0
 for name,digest in sorted(files.items()):
  assert isinstance(name,str) and re.fullmatch(r'r[A-Za-z0-9~-]/routerInfo-[A-Za-z0-9~-]{43}=\.dat',name)
  assert isinstance(digest,str) and re.fullmatch('[0-9a-f]{64}',digest)
  path=source/name;assert path.resolve()==path and path.is_file()
  with path.open('rb') as stream:body=stream.read(65537)
  assert 0<len(body)<=65536 and hashlib.sha256(body).hexdigest()==digest
  total+=len(body);assert total<=1024*1024
  staged.append((name,body))
 target=host/'router/netDb';marker=host/'router/p053-owned-public-peer-cache'
 assert (host/'router').is_dir() and not target.exists() and not target.is_symlink() and not marker.exists() and not marker.is_symlink()
 assert (host/'router').resolve()==host/'router'
 target.mkdir()
 for name,body in staged:
  destination=target/name;destination.parent.mkdir(exist_ok=True)
  with destination.open('xb') as stream:stream.write(body)
 with marker.open('xb') as stream:stream.write(b'Existing public peer-cache input; require initialized library count.\n')
 receipt=dict(status='HOST_PUBLIC_CACHE_STAGED_NOT_ANDROID_BOOTSTRAP_OR_READINESS',manifest_sha256=hashlib.sha256(raw).hexdigest(),files=files,total_bytes=total)
 with output.open('x') as stream:stream.write(json.dumps(receipt,indent=2)+'\n')
def make_profile(host,target):
 target.mkdir();nonce=secrets.token_hex(16)
 rows=[line.split('\t') for line in (host/'destinations.tsv').read_text().splitlines()]
 assert len(rows)==3 and rows[0][0]=='purl-good.i2p' and all(len(row)==3 for row in rows)
 info=dict(kind='p053-owned-debugger',nonce=nonce,b32=rows[0][1],destination=rows[0][2])
 files={'res/raw/p053_owned_debugger_ca.pem':(host/'ca.pem').read_bytes(),
        'assets/p053-owned-debugger.json':(json.dumps(info,sort_keys=True)+'\n').encode(),
        'res/xml/viewer_network_security.xml':b'''<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
 <domain-config cleartextTrafficPermitted="true"><domain includeSubdomains="true">onion</domain><domain includeSubdomains="true">i2p</domain></domain-config>
 <debug-overrides><trust-anchors><certificates src="@raw/p053_owned_debugger_ca" /></trust-anchors></debug-overrides>
</network-security-config>
'''}
 for name,data in files.items():
  path=target/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
 marker=dict(kind=info['kind'],nonce=nonce,files={name:hashlib.sha256(data).hexdigest() for name,data in files.items()})
 (target/'manifest.json').write_text(json.dumps(marker,sort_keys=True,indent=2)+'\n')
 with (host/'debugger-nonce').open('xb') as stream:stream.write(nonce.encode('ascii'))
 (host/'debugger-nonce').chmod(0o600)
 return marker

def main():
 assert len(sys.argv)==2
 terminal=os.environ.get('PURL_I2P_DEBUGGER_TERMINAL','stop')
 verifier=runpy.run_path(str(ROOT/'scripts/probes/p053-owned-debugger-verify.py'))
 selected=verifier['CLASS']+'#'+verifier['method_for_terminal'](terminal)
 output=Path(sys.argv[1]);assert output.is_absolute() and output.resolve()==output and output.is_relative_to(ROOT/'.scratch') and not output.exists()
 scope=os.environ.get('PURL_TEST_SCOPE','');group=next(line.split(':',2)[2] for line in Path('/proc/self/cgroup').read_text().splitlines() if line.startswith('0:'))
 assert scope and group.endswith('/'+scope+'.scope'),'Use the original shared capped scope'
 cgroup=Path('/sys/fs/cgroup'+group)
 expected={'memory.max':'6442450944','memory.high':'5368709120','memory.swap.max':'536870912'}
 for name,value in expected.items():assert (cgroup/name).read_text().strip()==value
 quota,period=map(int,(cgroup/'cpu.max').read_text().split());assert quota==3*period
 assert os.environ.get('PURL_TEST_AVD') in ['Purl_P053_API30_ReadOnly','Purl_P053_API36_ReadOnly']
 assert os.environ.get('PURL_TEST_READ_ONLY')=='1' and os.environ.get('PURL_MIN_AVAILABLE_MIB')=='8192'
 assert os.readlink('/proc/self/ns/pid')=='pid:[4026531836]'
 disk_headroom()
 output.mkdir(mode=0o700)
 (output/'selection.json').write_text(json.dumps(dict(terminal=terminal,selector=selected),indent=2)+'\n')
 for name in [*expected,'cpu.max']:(output/name).write_text((cgroup/name).read_text())
 paths=[Path(p) for p in subprocess.check_output(['git','ls-files','--cached','--others','--exclude-standard','-z','.'],cwd=ROOT).decode().split('\0') if p and (ROOT/p).is_file()]
 inputs={str(p):sha(ROOT/p) for p in paths};(output/'source-sha256.json').write_text(json.dumps(inputs,indent=2)+'\n')
 with tarfile.open(output/'sources.tar.gz','w:gz') as archive:
  for p in paths:archive.add(ROOT/p,arcname=str(p),recursive=False)
 env=os.environ.copy();assert not env.get('PURL_I2P_DEBUGGER_PROFILE') and not env.get('PURL_HTTP_BOUNDS_TRIAL')
 java=Path(env['JAVA_HOME'])/'bin/java'
 gradle=['./gradlew','--no-daemon','--max-workers=1','--no-parallel','-Dorg.gradle.java.home='+env['JAVA_HOME'],
         '-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=384m','--init-script','scripts/test-i2p-owned-debugger.init.gradle']
 peer=runner=None;identity=None;lock=None
 def stop_signal(signum,frame):raise KeyboardInterrupt('Owned debugger trial interrupted')
 signal.signal(signal.SIGINT,stop_signal);signal.signal(signal.SIGTERM,stop_signal)
 def run(command,log,seconds,selected=None):
  with (output/log).open('wb') as stream:subprocess.run(command,cwd=ROOT,env=env if selected is None else selected,stdout=stream,stderr=subprocess.STDOUT,timeout=seconds,check=True)
 try:
  check=env.copy()
  for name in ['PURL_TEST_CLASS','PURL_TEST_READ_ONLY']:check.pop(name,None)
  run(['scripts/test-local.sh','--check'],'preflight.log',30,check)
  lock=(ROOT/'.scratch/local-test.lock').open('a');fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
  print('Phase A: ordinary published host classpath; emulator and peer off.',flush=True)
  run(gradle+[':app:writeP053OwnedDebuggerClasspath'],'classpath-build.log',600)
  shutil.copy2(ROOT/'app/build/p053-owned-debugger/classpath-omitted.json',output/'classpath-omitted.json')
  classpath=freeze((ROOT/'app/build/p053-owned-debugger/classpath.txt').read_text(),output/'frozen')
  for item in classpath.split(os.pathsep):
   path=Path(item);assert 'okhttp-bounds' not in str(path)
   if path.is_file() and zipfile.is_zipfile(path):
    with zipfile.ZipFile(path) as z:assert 'okhttp3/internal/http2/PurlBoundsTrial.class' not in z.namelist()
   elif path.is_dir():assert not list(path.rglob('PurlBoundsTrial.class'))
  host=output/'host';command=[str(java),'-Xmx256m','-XX:MaxMetaspaceSize=128m','-cp',classpath,'crypto.crab.app.purl.i2p.I2pOwnedTlsFixture']
  run(command+['prepare',str(host)],'host-prepare.log',60)
  if env.get('PURL_I2P_HOST_PEER_CACHE'):
   stage_host_peer_cache(env['PURL_I2P_HOST_PEER_CACHE'],host,output/'host-peer-cache-input.json')
  marker=make_profile(host,output/'profile');env['PURL_I2P_DEBUGGER_PROFILE']=str(output/'profile')
  env['PURL_TEST_CLASS']=selected
  print('Phase B: clean diagnostic CA/profile build; no client substitution.',flush=True)
  run(gradle+['-PpurlI2pOwnedDebugger=true',':app:clean',':app:assembleDebug',':app:assembleDebugAndroidTest',':app:testDebugUnitTest',':app:lintDebug'],'build.log',600)
  verify=['python3','scripts/probes/p053-owned-debugger-verify.py']
  run(verify+['artifacts',str(output/'artifacts')],'artifacts.log',30)
  artifacts=json.loads((output/'artifacts/artifacts.json').read_text());(output/'prelaunch-artifacts.json').write_text(json.dumps(artifacts,indent=2)+'\n')
  for item in artifacts['apks'].values():shutil.copy2(item['path'],output/Path(item['path']).name)
  shutil.copytree(ROOT/'app/build/test-results/testDebugUnitTest',output/'unit-results')
  post_build_headroom(output)
  lock.close();lock=None
  disk_headroom()
  print('Phase C: original runner boots alone; peer remains off.',flush=True)
  with (output/'runner.log').open('wb') as log:runner=subprocess.Popen(['scripts/test-local.sh','--full'],cwd=ROOT,env=env,stdout=log,stderr=subprocess.STDOUT)
  boot=output/'profile/runner-boot-ready.json';until=time.monotonic()+350
  while not boot.is_file():
   assert runner.poll() is None,'Original runner stopped before healthy boot';assert time.monotonic()<until,'Healthy boot handoff deadline';time.sleep(0.2)
  receipt=json.loads(boot.read_text());assert receipt['nonce']==marker['nonce'];assert receipt['sdk']==(30 if env['PURL_TEST_AVD']=='Purl_P053_API30_ReadOnly' else 36)
  original=Path(receipt['run']);pid=int((original/'emulator.pid').read_text());proc=Path('/proc')/str(pid)
  emulator=dict(pid=pid,start_ticks=int((proc/'stat').read_text().rsplit(')',1)[1].split()[19]),pid_namespace=os.readlink('/proc/self/ns/pid'),host_boot_id=Path('/proc/sys/kernel/random/boot_id').read_text().strip(),run=str(original))
  assert 'qemu-system' in os.readlink(proc/'exe');(output/'emulator-identity.json').write_text(json.dumps(emulator,indent=2)+'\n')
  print('Phase D: original owned peer after healthy boot; instrumentation waits for ready.',flush=True)
  with (output/'host-serve.log').open('wb') as log:peer=subprocess.Popen(command+['serve',str(host)],cwd=ROOT,env=env,stdout=log,stderr=subprocess.STDOUT)
  identity=incarnation(peer);(output/'host-identity.json').write_text(json.dumps(identity,indent=2)+'\n')
  until=time.monotonic()+240
  while not (host/'ready').is_file():
   assert peer.poll() is None,'Owned peer stopped before readiness';assert runner.poll() is None,'Original runner stopped during peer preparation';assert time.monotonic()<until,'Owned peer readiness deadline';time.sleep(0.2)
  assert (host/'ready').read_bytes()==b'owned_debugger_i2p_session\n'
  code=runner.wait(timeout=1250);(output/'runner-exit.json').write_text(json.dumps(dict(exit_code=code))+'\n')
  assert code==0,'Exact owned I2P method failed; inspect original XML'
  run(verify+['results',str(output/'results')],'results.log',30)
  if terminal=='resources':run(verify+['resource-receipts',str(output/'resource-results')],'resource-results.log',30)
  if terminal=='forms':run(verify+['form-receipts',str(output/'form-results')],'form-results.log',30)
  if terminal=='capacity':run(verify+['capacity-receipts',str(output/'capacity-results')],'capacity-results.log',30)
  assert json.loads((output/'profile/manifest.json').read_text())==marker
  (output/'result.json').write_text(json.dumps(dict(status='METHOD_PASS_REQUIRES_SOURCE_ARTIFACT_RETIREMENT_RECONCILIATION'),indent=2)+'\n')
 finally:
  if lock is not None:lock.close()
  unresolved=False
  if runner is not None and runner.poll() is None:
   runner.terminate()
   try:runner.wait(timeout=20)
   except subprocess.TimeoutExpired:unresolved=True
  if peer is not None:
   if peer.poll() is None:
    peer.terminate()
    try:peer.wait(timeout=5)
    except subprocess.TimeoutExpired:peer.kill();peer.wait(timeout=5)
   (output/'host-retirement.json').write_text(json.dumps(dict(original=identity,exit_code=peer.returncode,direct_child_wait_completed=True),indent=2)+'\n')
  changed=[p for p,h in inputs.items() if not (ROOT/p).is_file() or sha(ROOT/p)!=h]
  (output/'source-terminal.json').write_text(json.dumps(dict(inputs=len(inputs),changed=changed),indent=2)+'\n')
  assert not unresolved,'Original runner retirement unresolved; do not start another job'
  assert not changed,'Source inputs changed during trial'
if __name__=='__main__':main()
