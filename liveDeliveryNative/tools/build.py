#!/usr/bin/env python3
"""Portable offline ordinary binding generation/link. Run under existing resource controls."""
from pathlib import Path
import argparse, hashlib, json, os, platform, re, shlex, subprocess, sys

HERE=Path(__file__).resolve().parent
MODULE=HERE.parent
RAW=json.loads((HERE/'ordinary-generated-inputs.json').read_text())
CHANGED=('src/gobind/go_deliverycoremain.go','src/gobind/deliverycore_android.c','src/gobind/deliverycore_android.h')
ABIS={
 'arm64-v8a':('arm64','aarch64-linux-android26-clang','AArch64'),
 'armeabi-v7a':('arm','armv7a-linux-androideabi26-clang','ARM'),
 'x86_64':('amd64','x86_64-linux-android26-clang','Advanced Micro Devices X86-64'),
 'x86':('386','i686-linux-android26-clang','Intel 80386'),
}
FORBIDDEN=('JniProbe','JniTransfer','jni_source_probe','jni_transfer_probe','purl_source_send_jni_probe','purl_transfer_jni_probe','loopbackfixture','rendezvousservertest','net/http/httptest','github.com/gorilla/websocket')
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def require(value,message):
 if not value: raise ValueError(message)
def validate_sources():
 frozen=json.loads((HERE/'source-inputs.json').read_text())
 expected=set(frozen)
 actual={str(p.relative_to(MODULE)) for p in MODULE.rglob('*') if p.is_file() and not p.is_relative_to(MODULE/'build')
         and not p.is_relative_to(MODULE/'.gradle') and p!=HERE/'source-inputs.json'}
 require(actual==expected,'Source inventory drift: '+str(sorted(actual^expected)))
 for name,digest in frozen.items():
  path=MODULE/name
  require(not path.is_symlink() and sha(path)==digest,'Source hash drift: '+name)
 source=MODULE/'src/main/go'
 verify_core_vendor(core_inventory(source/'core'),core_inventory(source/'vendor/github.com/psanford/wormhole-william'))
def core_inventory(folder):
 return {str(p.relative_to(folder)):sha(p) for p in folder.rglob('*') if p.is_file()}
def verify_core_vendor(core,vendored):
 # Vendoring omits module metadata. Every other source/build/license leaf must agree.
 require('go.mod' in core,'Local core module metadata missing')
 expected={name:digest for name,digest in core.items() if name!='go.mod'}
 require(expected and set(expected)==set(vendored),'Local core/vendor inventory drift: '+str(sorted(set(expected)^set(vendored))))
 for name,digest in expected.items():require(vendored[name]==digest,'Local core/vendor byte drift: '+name)
def transform(inputs):
 require(set(inputs)==set(RAW),'Raw generator inventory changed')
 for name,data in inputs.items():require(hashlib.sha256(data).hexdigest()==RAW[name],'Raw ordinary template changed: '+name)
 outputs=dict(inputs)
 original=inputs[CHANGED[0]].decode()
 require(original.count('import (\n')==1 and original.count('func (p *proxydeliverycore_Source) Read(')==1,'Source proxy shape changed')
 outputs[CHANGED[0]]=(original.replace('import (\n','import (\n\t"runtime"\n',1)+'\n'+(HERE/'region/proxy.go.inc').read_text()).encode()
 original=inputs[CHANGED[1]]
 require(b'static jmethodID mid_Source_Read;' in original and b'cproxydeliverycore_Source_Read(int32_t refnum,' in original,'Source JNI shape changed')
 outputs[CHANGED[1]]=original+b'\n'+(HERE/'region/region.c.inc').read_bytes()
 original=inputs[CHANGED[2]].decode()
 require(original.count('#endif\n')==1,'Header shape changed')
 outputs[CHANGED[2]]=original.replace('#endif\n',(HERE/'region/region.h.inc').read_text()+'#endif\n',1).encode()
 require({n for n in outputs if outputs[n]!=inputs[n]}==set(CHANGED),'Unexpected bridge delta')
 return outputs
def objects(text):
 decoder=json.JSONDecoder();i=0;out=[]
 while i<len(text):
  while i<len(text) and text[i].isspace():i+=1
  if i==len(text):break
  item,i=decoder.raw_decode(text,i);out.append(item)
 return out
def audit(packages,linked=False):
 require(packages,'Empty actual closure')
 names={p['ImportPath'] for p in packages}
 require('purl.local/live-delivery/deliverycore' in names,'Actual production package missing')
 require('github.com/psanford/wormhole-william/wormhole' in names,'Actual modified core missing')
 allowed=set(json.loads((HERE/'runtime-packages.json').read_text()))
 actual={p['ImportPath'] for p in packages if not p.get('Standard')}
 require(actual<=allowed,'Unexpected ordinary package: '+str(sorted(actual-allowed)))
 for name in names:require(not any(token in name for token in FORBIDDEN),'Diagnostic linked package: '+name)
 for p in packages:
  files=p.get('GoFiles',[])+p.get('CgoFiles',[])
  require(not any(n.endswith('_test.go') or 'probe' in n for n in files),'Test/probe in actual GoFiles')
 if linked:
  require(not any(name.startswith(('golang.org/x/tools/','golang.org/x/mod/','golang.org/x/sync/')) for name in names),'Generator-only dependency linked')
 return sorted(names)
def verify_elf(header,abi):
 fields={key:value.strip() for key,value in re.findall(r'^\s*(Class|Machine):\s*(.*?)\s*$',header,re.M)}
 expected_class='ELF64' if ABIS[abi][0] in ('arm64','amd64') else 'ELF32'
 require(fields.get('Class')==expected_class and fields.get('Machine')==ABIS[abi][2],'Wrong actual ELF Class/Machine: '+abi)
 loads=[line.split() for line in header.splitlines() if line.lstrip().startswith('LOAD ')]
 require(loads,'ELF has no LOAD segments')
 for values in loads:
  alignment=int(values[-1],16);offset=int(values[1],16);address=int(values[2],16)
  require(alignment>=16384 and alignment&(alignment-1)==0 and (address-offset)%16384==0,'ELF16KiB LOAD alignment refused')
 return fields
REQUIRED_SYMBOLS={
 'Java_go_Seq_init','Java_go_Seq_setContext','Java_go_Universe__1init',
 'Java_deliverycore_Deliverycore__1init','Java_deliverycore_Client__1_1NewClient',
 'Java_deliverycore_Deliverycore_newPlatformClient',
 'Java_deliverycore_Client_claimPlatformWorkspace','Java_deliverycore_Client_claimPlatformReceiveWorkspace',
 'Java_deliverycore_Client_newReceive','Java_deliverycore_ReceiveOperation_connect','Java_deliverycore_ReceiveOperation_connectBefore',
 'Java_deliverycore_ReceiveOperation_receive','Java_deliverycore_ReceiveOperation_decline','Java_deliverycore_ReceiveOperation_cancel',
 'Java_deliverycore_Client_newSend','Java_deliverycore_SendOperation__1_1New','purl_Source_read_region',
 'Java_crypto_crab_app_purl_live_OwnedReceiveAdapter_captureNative',
 'purl_receive_capture','purl_receive_call','purl_receive_event',
 'Java_crypto_crab_app_purl_live_OwnedTransferService_00024SendOwner_startNative','purl_send_start','purl_send_matches',
}
def verify_symbols(text):
 # Require defined dynamic function names, not substrings or undefined references.
 actual={m[1] for line in text.splitlines() if (m:=re.fullmatch(r'[0-9A-Fa-f]+ [TW] ([A-Za-z_][A-Za-z_0-9]*)',line.strip()))}
 require(REQUIRED_SYMBOLS<=actual,'Missing supported ordinary JNI symbols: '+str(sorted(REQUIRED_SYMBOLS-actual)))
 require(not any(token.lower() in text.lower() for token in FORBIDDEN),'Diagnostic native export')
 return sorted(REQUIRED_SYMBOLS)
def verify_initializer(inputs):
 text={n:b.decode() for n,b in inputs.items()}
 checks={
 'java/go/Seq.java':['System.loadLibrary("gojni");\n\t\tinit();\n\t\tUniverse.touch();','private static native void init();'],
 'java/go/Universe.java':['Seq.touch(); // for loading the native library\n\t\t_init();'],
 'java/deliverycore/Deliverycore.java':['Seq.touch(); // for loading the native library\n\t\t_init();','public static native Client newClient(String mailboxURL, String relayHost, int relayPort, int routeMode, String proxyIP, int proxyPort, long routeGeneration, byte[] systemRoots, Gate gate, Trust trust) throws Exception;','public static native Client newPlatformClient(String mailboxURL, String relayHost, int relayPort, int routeMode, String proxyIP, int proxyPort, long routeGeneration, Gate gate, Trust trust) throws Exception;'],
 'java/deliverycore/Client.java':['static { Deliverycore.touch(); }','public native long claimPlatformWorkspace(String job, long worker, long operation, long generation, long source, long length, long maximum) throws Exception;','public native long claimPlatformReceiveWorkspace(String job, long worker, long operation, long generation, long maximum) throws Exception;','public native ReceiveOperation newReceive(long generation, String code, boolean originConfirmed, OwnedReceiveSink sink, ReceiveEvents events) throws Exception;'],
 'src/gobind/seq_android.c':['Java_go_Seq_init(JNIEnv *env, jclass clazz)','(*env)->GetJavaVM(env, &jvm)','pthread_key_create(&jnienvs, env_destructor)','seq_class = (*env)->NewGlobalRef(env, clazz);','(*env)->GetStaticMethodID(env, seq_class, "getRef", "(I)Lgo/Seq$Ref;")','(*env)->FindClass(env, "go/Seq$Ref")','\tinitClasses();'],
 'src/gobind/deliverycore_android.c':['Java_deliverycore_Deliverycore__1init(JNIEnv *env, jclass _unused)','(*env)->FindClass(env, "deliverycore/Source")','mid_Source_Read = (*env)->GetMethodID(env, clazz, "read", "(JJJI)[B");','mid_Source_Verify = (*env)->GetMethodID(env, clazz, "verify", "(JJJ)I");','(*env)->FindClass(env, "deliverycore/Gate")','(*env)->FindClass(env, "deliverycore/Trust")'],
 'src/gobind/universe_android.c':['Java_go_Universe__1init(JNIEnv *env, jclass _unused)','(*env)->FindClass(env, "go/Universe$proxyerror")'],
 }
 for name,needles in checks.items():
  require(name in text and all(text[name].count(needle)==1 for needle in needles),'Ordinary initializer path changed: '+name)
 return {'path':'Client->Deliverycore->Seq.loadLibrary/init->Universe.init->Deliverycore.init',
         'generated_sources_verified':sorted(checks),'JNI_OnLoad_required':False,'runtime_verified':False,
         'private_receive_entry':'OwnedReceiveAdapter.captureNative->original Client Seq ref->deliverycore private owner->NewReceive',
         'private_receive_worker_callbacks':'retained concrete Seq adapter; no worker FindClass; synchronous fixed arrays'}
def command(argv,cwd,env,log,label):
 # No shell, downloads, daemon, tags or unbounded diagnostic output.
 result=subprocess.run([str(a) for a in argv],cwd=cwd,env=env,text=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=300)
 (log/(label+'.stdout')).write_text(result.stdout);(log/(label+'.stderr')).write_text(result.stderr)
 require(result.returncode==0,'Command failed '+label+'; inspect its local log')
 return result.stdout
def output_root(path):
 path=path.resolve();require(path.is_relative_to((MODULE/'build').resolve()),'Output must be inside this module build directory')
 return path
def bind_raw(folder):
 actual={str(p.relative_to(folder)) for p in folder.rglob('*') if p.is_file()}
 require(actual==set(RAW),'Unexpected generated artifact')
 source={n:(folder/n).read_bytes() for n in RAW};changed=transform(source)
 for name in CHANGED:(folder/name).write_bytes(changed[name])
 return {'before':{n:hashlib.sha256(b).hexdigest() for n,b in source.items()},
         'after':{n:hashlib.sha256(b).hexdigest() for n,b in changed.items()},'changed':list(CHANGED),'java_api_changed':False}
def main():
 parser=argparse.ArgumentParser();parser.add_argument('--go-root',type=Path,required=True);parser.add_argument('--ndk-root',type=Path,required=True)
 parser.add_argument('--out',type=Path,required=True);parser.add_argument('--cache',type=Path)
 parser.add_argument('--abis',nargs='+',choices=list(ABIS),default=list(ABIS));args=parser.parse_args()
 validate_sources();out=output_root(args.out)
 require(not out.exists(),'Use a fresh build output directory; Gradle task owns replacement')
 out.mkdir(parents=True);logs=out/'logs';logs.mkdir();temporary=out/'tmp';temporary.mkdir()
 require(len(args.abis)==len(set(args.abis)),'Duplicate ABI')
 go=args.go_root.resolve()/'bin/go';ndk=args.ndk_root.resolve()
 require('Pkg.Revision = 30.0.16248370' in (ndk/'source.properties').read_text(),'NDK r30 required')
 system=platform.system();host={'Linux':'linux-x86_64','Darwin':'darwin-x86_64'}.get(system)
 require(host is not None,'Build host currently requires Linux or macOS; no untested fallback')
 llvm=ndk/'toolchains/llvm/prebuilt'/host/'bin'
 # The source inventory verifies provenance. Git stamping can misidentify an ancestor
 # repository when this generated module is built from a linked worktree.
 env=dict(os.environ,GOROOT=str(args.go_root.resolve()),GOTOOLCHAIN='local',GOPROXY='off',GOSUMDB='off',GOWORK='off',
          GOFLAGS='-mod=vendor -p=1 -buildvcs=false',GOENV='off',GOEXPERIMENT='',GOAMD64='v1',CGO_ENABLED='0',
          GOMAXPROCS='2',GOTELEMETRY='off',GOPACKAGESDRIVER='off',GOVCS='*:off',
          GOPRIVATE='',GOINSECURE='',GONOPROXY='none',GONOSUMDB='none')
 for key in ['GOOS','GOARCH','GOARM','GO386','GOARM64','GO_EXTLINK_ENABLED','GOCACHEPROG','CC','CXX',
             'CGO_CFLAGS','CGO_CPPFLAGS','CGO_CXXFLAGS','CGO_LDFLAGS','CGO_CFLAGS_ALLOW','CGO_CFLAGS_DISALLOW',
             'CGO_CPPFLAGS_ALLOW','CGO_CPPFLAGS_DISALLOW','CGO_CXXFLAGS_ALLOW','CGO_CXXFLAGS_DISALLOW',
             'CGO_LDFLAGS_ALLOW','CGO_LDFLAGS_DISALLOW']:env.pop(key,None)
 cache=(args.cache or MODULE/'build/go-cache').resolve();cache.mkdir(parents=True,exist_ok=True);env['GOCACHE']=str(cache);env['TMPDIR']=str(temporary)
 env['PATH']=str(go.parent)+os.pathsep+env.get('PATH','')
 version=command([go,'version'],MODULE,env,logs,'go-version')
 require(re.fullmatch(r'go version go1\.27\.4 [^\s]+\s*',version),'Go1.27.4 required')
 tool=out/'gobind';command([go,'build','-trimpath','-o',tool,'golang.org/x/mobile/cmd/gobind'],MODULE/'tools/go',env,logs,'build-gobind')
 # Minimal clone-relative projections, not copied trees/caches. Source/manifests remain read-only.
 source=MODULE/'src/main/go';work=out/'module';work.mkdir()
 for name in ['go.mod','go.sum','vendor','core','deliverycore']:(work/name).symlink_to(source/name,target_is_directory=(source/name).is_dir())
 first=ABIS[args.abis[0]]
 cross=dict(env,GOOS='android',GOARCH=first[0],CGO_ENABLED='1',CC=shlex.quote(str(llvm/first[1])))
 if first[0]=='arm':cross['GOARM']='7'
 ordinary=objects(command([go,'list','-deps','-compiled','-json','./deliverycore'],work,cross,logs,'ordinary-closure'))
 audit(ordinary)
 raw=out/'generated'
 command([tool,'-lang=go,java','-outdir='+str(raw),'./deliverycore'],work,cross,logs,'generate-ordinary')
 bridge=bind_raw(raw);initializer=verify_initializer({n:(raw/n).read_bytes() for n in RAW});(out/'region-receipt.json').write_text(json.dumps(bridge,indent=2)+'\n')
 gobind=work/'gobind';gobind.mkdir()
 for path in sorted((raw/'src/gobind').iterdir()):(gobind/path.name).symlink_to(path)
 native=out/'jni';native.mkdir();receipts=[]
 for abi in args.abis:
  arch,compiler,machine=ABIS[abi]
  target=dict(env,GOOS='android',GOARCH=arch,CGO_ENABLED='1',CC=shlex.quote(str(llvm/compiler)))
  if arch=='arm':target['GOARM']='7'
  closure=objects(command([go,'list','-deps','-compiled','-json','./gobind'],work,target,logs,'closure-'+abi));packages=audit(closure,True)
  library=native/abi/'libgojni.so';library.parent.mkdir()
  command([go,'build','-trimpath','-buildmode=c-shared','-ldflags=-extldflags=-Wl,-z,max-page-size=16384,-z,common-page-size=16384','-o',library,'./gobind'],work,target,logs,'link-'+abi)
  header=command([llvm/'llvm-readelf','-h','-l','-W',library],work,target,logs,'elf-'+abi)
  elf_fields=verify_elf(header,abi)
  symbols=command([llvm/'llvm-nm','--dynamic','--defined-only',library],work,target,logs,'symbols-'+abi)
  required_symbols=verify_symbols(symbols)
  # Headers are build metadata, never an Android jniLibs entry.
  library.with_suffix('.h').unlink(missing_ok=True)
  receipts.append({'abi':abi,'goarch':arch,'compiler':compiler,'compiler_api':26,'elf_fields':elf_fields,'required_defined_symbols':required_symbols,'bytes':library.stat().st_size,'sha256':sha(library),'packages':packages})
 validate_sources()
 (out/'result.json').write_text(json.dumps({'status':'ORDINARY_SOURCE_BIND_LINK_PASS_NOT_RUNTIME','go':version.strip(),'native':receipts,'raw_templates':RAW,'region':bridge,'ordinary_initializer':initializer,'runtime_verified':False,'Start_or_scanner_enabled':False,'Android_receive_sink_enabled':False},indent=2)+'\n')
if __name__=='__main__':main()
