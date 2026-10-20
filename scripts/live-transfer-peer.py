#!/usr/bin/env python3
"""One explicit emulator-test counterpart; codes stay in private pipes/temporary app cache.
No product code, settings, APK source overlay, alternate transport or retry is provided.
"""
import argparse,json,pathlib,re,subprocess,time,signal,shlex
signal.signal(signal.SIGTERM,lambda *_:(_ for _ in ()).throw(SystemExit(0)))
p=argparse.ArgumentParser();p.add_argument('--nonce',required=True);p.add_argument('--adb',required=True);p.add_argument('--serial',required=True);p.add_argument('--peer',required=True);p.add_argument('--output',required=True);a=p.parse_args()
out=pathlib.Path(a.output);out.mkdir()
package='crypto.crab.app.purl'
assert re.fullmatch('[a-f0-9]{32}',a.nonce)
request_name='cache/live-request-'+a.nonce
def adb(*args,data=None):
 return subprocess.run([a.adb,'-s',a.serial,'shell','-T',shlex.join(['run-as',package,*args])],input=data,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=5)
def publish(name,body):
 assert re.fullmatch(r'live-response-[a-f0-9]{32}',name)
 # The only shell text is this fixed command plus a validated generated filename.
 data=json.dumps(body).encode()
 result=adb('dd','of=cache/'+name,'bs=1','count='+str(len(data)),data=data);assert result.returncode==0
def await_code_consumption(name):
 assert re.fullmatch(r'live-response-[a-f0-9]{32}',name)
 deadline=min(end,time.monotonic()+30)
 while time.monotonic()<deadline:
  # Fixed command and validated nonce only. Failed/unknown observations cannot
  # acknowledge the code; the app removes this file after reading its field.
  query="if [ -e cache/"+name+" ]; then printf 'present\\n'; else printf 'absent\\n'; fi"
  result=adb('sh','-c',query)
  if time.monotonic()>=deadline:raise TimeoutError('Original code consumption observation arrived after its handoff deadline')
  assert result.returncode==0,'Original code consumption observation failed'
  if result.stdout==b'absent\n':return
  assert result.stdout==b'present\n','Original code consumption observation unknown'
  time.sleep(.1)
 raise TimeoutError('Original code file was not consumed within its fixed handoff deadline')
end=time.monotonic()+1500
while time.monotonic()<end:
 row=adb('cat',request_name)
 if row.returncode:time.sleep(.25);continue
 try:request=json.loads(row.stdout)
 except (ValueError,UnicodeError):time.sleep(.1);continue
 nonce=request.pop('nonce');assert re.fullmatch('[a-f0-9]{32}',nonce)
 assert request['Mode'] in ('send','send-cancel','send-expire','send-stall','send-slow','receive','decline') and request.get('Kind','opaque') in ('opaque','post','raw','postmax','malformed')
 assert 0<=request.get('Size',0)<=16777216
 adb('rm',request_name)
 peer=subprocess.Popen([a.peer],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True)
 try:
  peer.stdin.write(json.dumps(request));peer.stdin.close()
  for line in peer.stdout:
   result=json.loads(line)
   if 'code' in result:
    assert re.fullmatch(r'[1-9][0-9]*(?:-[a-z]+){6}',result['code']);publish('live-response-'+nonce,result)
    # One original code event, no queue or overwrite by a fast terminal event.
    # Cancellation/error still runs the original subprocess finally below.
    await_code_consumption('live-response-'+nonce)
   else:
    # Only nonsecret synthetic byte/retirement observations are retained in host evidence.
    (out/(nonce+'.json')).write_text(json.dumps(result,indent=2)+'\n');publish('live-response-'+nonce,result)
  peer.wait(timeout=10)
 finally:
  if peer.poll() is None:peer.terminate();peer.wait(timeout=10)
