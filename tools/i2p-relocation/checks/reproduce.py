#!/usr/bin/env python3
"""Clone-relative maintained transport compilation and reviewed BC relocation checks."""
from pathlib import Path
import hashlib,io,json,os,subprocess,sys,tempfile,time,zipfile
sys.dont_write_bytecode=True
from structural import require,read_jar,typed_old,independent_check,access_check,stored_check
from classfile import parse
from synthetic_controls import check as synthetic_check


def main():
    require(len(sys.argv)==6,'root/build/java/classpath/fullBC arguments required')
    root,build,java,classpath,full_arg=sys.argv[1:]
    root=Path(root).resolve(strict=True);build=Path(build).absolute();java=Path(java);full=Path(full_arg)
    vendor=root/'vendor/i2p';tools=root/'tools/i2p-relocation';pins=json.loads((vendor/'artifacts.json').read_text())
    digest=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
    def verify():
        for item in pins['files']:
            rel=Path(item['path']);require(not rel.is_absolute() and '..' not in rel.parts,'unsafe manifest path')
            p=root/rel
            require(p.is_file() and not p.is_symlink() and p.absolute()==p.resolve(strict=True)
                    and p.stat().st_size==item['bytes'] and digest(p)==item['sha256'],'input changed: '+item['path'])
        require(full.stat().st_size==pins['full_bc']['bytes'] and digest(full)==pins['full_bc']['sha256'],'fullBC changed')
    verify();manifest_hash=digest(vendor/'artifacts.json')
    mapping=json.loads((vendor/'provenance/class-name-map.json').read_text())
    require(len(mapping)==55 and len(set(mapping.values()))==55,'exact55 map')
    expected={x['class'] for x in json.loads((vendor/'provenance/expected-reference-callers.json').read_text())}
    require(len(expected)==56,'exact56 callers')
    require((tools/'map.tsv').read_text()==''.join(a+'\t'+b+'\n' for a,b in sorted(mapping.items())),'TSV map differs')
    jars=[];original={};refs=[]
    for module in pins['modules']:
        entries=read_jar(root/module['original']['path'],True);jars.append((module,entries))
        for name,body in entries.items():
            if name.endswith('.class'):
                c=parse(body);require(c['name'] not in original,'original duplicate');original[c['name']]=c
                if typed_old(c,mapping):refs.append(c['name'])
    require(len(original)==1841 and {n for n in original if n.startswith('org/bouncycastle/')}==set(mapping),'original inventory')
    require(set(refs)==expected,'original rewrite callers')
    full_classes={parse(b)['name'] for n,b in read_jar(full).items() if n.endswith('.class')}
    require(len(full_classes)==5902 and not set(mapping.values())&full_classes,'fullBC inventory/collision')
    build.mkdir(parents=True,exist_ok=True)
    require(build.absolute()==build.resolve(strict=True) and not build.is_symlink(),'owned build directory')
    run_dir=Path(tempfile.mkdtemp(prefix='reproduction-',dir=build));deadline=time.monotonic()+540
    def command(args,label,cap):
        remaining=deadline-time.monotonic();require(remaining>0,'finite reproduction deadline')
        with (run_dir/(label+'.log')).open('xb') as out:
            result=subprocess.run([str(x) for x in args],cwd=root,stdout=out,stderr=subprocess.STDOUT,
                                  timeout=min(cap,remaining),check=False)
        require(result.returncode==0,label+' failed; retain output')
    cli=[java,'-Xmx1536m','-cp',classpath]
    command(cli+['BcRelocatorTest',run_dir],'synthetic',60)
    synthetic=json.loads((run_dir/'synthetic-result.json').read_text())
    identities=json.loads((vendor/'provenance/synthetic-identities.json').read_text())
    require(synthetic.get('passed')==18 and synthetic.get('names')==identities['java_methods']
            and synthetic.get('inputClassExecution') is False,'exact18 synthetic tests')
    synthetic_check(run_dir)
    transport=json.loads((vendor/pins['maintained_transport']['provenance'].removeprefix('vendor/i2p/')).read_text())
    require(transport['source_commit']==pins['source_commit'] and transport['java_release']==25
            and len(transport['sources'])==6 and len(transport['compiled_classes'])==22,'exact maintained source selection')
    expected_compiled={row['name']:row['sha256'] for row in transport['compiled_classes']}
    require(len(expected_compiled)==22,'duplicate maintained output')
    def maintained_router(directory,attempt):
        classes=directory/'transport-classes';classes.mkdir()
        source_files=[root/row['path'] for row in transport['sources']]
        symbols=os.pathsep.join(str(root/module['original']['path']) for module in pins['modules'])
        command([java.parent/'javac','-J-Xmx256m','-J-XX:ActiveProcessorCount=2',
                 '--release','25','-proc:none','-cp',symbols,'-d',classes]+source_files,
                attempt+'-compile-maintained-transport',90)
        compiled={str(p.relative_to(classes)):p.read_bytes() for p in classes.rglob('*') if p.is_file()}
        require({name:hashlib.sha256(body).hexdigest() for name,body in compiled.items()}==expected_compiled,
                'maintained compiler outputs differ from pinned22 production classes')
        require(all(parse(body)['major']==69 for body in compiled.values()),'Java25 maintained class version')
        router=next(module for module in pins['modules'] if module['name']=='router')
        upstream={n:b for n,b in read_jar(root/router['original']['path'],True).items() if not n.endswith('/')}
        prefix='net/i2p/router/transport/ntcp/'
        owners=('EventPumper','NTCPConnection','NTCPTransport','NTCPWireBudget','WireBudget','OutboundNTCP2State')
        removed={n for n in upstream if n.endswith('.class') and any(
            n==prefix+owner+'.class' or n.startswith(prefix+owner+'$') for owner in owners)}
        require(removed==set(transport['removed_classes']) and len(removed)==16,'exact original owned16 outputs')
        require(removed-set(compiled)==set(transport['obsolete_markers'])=={
            prefix+'EventPumper$1.class',prefix+'NTCPConnection$1.class'},'only two obsolete empty markers disappear')
        merged={n:b for n,b in upstream.items() if n not in removed};merged.update(compiled)
        require(len(upstream)-len(removed)==1027 and all(merged[n]==b for n,b in upstream.items() if n not in removed),
                'unrelated upstream payload changed')
        target=io.BytesIO()
        with zipfile.ZipFile(target,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
            for name,body in sorted(merged.items()):
                info=zipfile.ZipInfo(name,date_time=(1980,1,2,0,0,0))
                info.compress_type=zipfile.ZIP_DEFLATED;info.external_attr=0o100444<<16
                z.writestr(info,body)
        raw=directory/'router-maintained-input.jar';raw.write_bytes(target.getvalue())
        require(raw.stat().st_size==transport['raw_router']['bytes'] and digest(raw)==transport['raw_router']['sha256'],
                'maintained raw router differs')
        return raw,merged,removed,compiled
    outputs=[];derived={};changed=[]
    for attempt in ['first','second']:
        directory=run_dir/attempt;directory.mkdir();this=[]
        maintained,maintained_entries,removed,compiled=maintained_router(directory,attempt)
        if attempt=='first':
            for name in removed: original.pop(name[:-6])
            original.update({name[:-6]:parse(body) for name,body in compiled.items()})
            require(len(original)==1847,'maintained raw class inventory')
        for index,(module,source) in enumerate(jars):
            inp=maintained if module['name']=='router' else root/module['original']['path']
            if module['name']=='router': source=maintained_entries
            out=directory/(module['name']+'-'+pins['version']+'.jar')
            command(cli+['BcRelocator','transform',tools/'map.tsv',inp,out],attempt+'-transform-'+str(index),45)
            command(cli+['BcRelocator','check',tools/'map.tsv',inp,out],attempt+'-check-'+str(index),45)
            stored_check(out);target=read_jar(out)
            _,delta,classes=independent_check(source,target,mapping,expected)
            require(out.stat().st_size==module['jar']['bytes'] and digest(out)==module['jar']['sha256'],'reproduction bytes differ')
            if attempt=='first':
                require(not set(derived)&set(classes),'derived duplicate');derived.update(classes);changed+=delta
            this.append({'name':out.name,'bytes':out.stat().st_size,'sha256':digest(out)})
        outputs.append(this)
    require(outputs[0]==outputs[1],'two-directory reproduction differs')
    require(len(derived)==1847 and len(changed)==56 and set(changed)==expected,'transformed inventory')
    require(not set(derived)&full_classes and set(mapping.values())<=set(derived)
            and not set(mapping)&set(derived),'output/full-provider namespace')
    access=access_check(original,derived,mapping)
    verify();require(digest(vendor/'artifacts.json')==manifest_hash,'manifest changed')
    result={'status':'PASS','kind':'six-source transport compilation and binary relocation reproduction; no target execution/full-source-build/distribution admission',
            'reproducible_two_dirs':True,'classes':1847,'transport_sources':6,'transport_classes':22,'mapped':55,'changed':56,'synthetic':18,'access':access,
            'outputs':outputs,'manifest_sha256':manifest_hash,'inputClassExecution':False}
    (run_dir/'result.json').write_text(json.dumps(result,indent=2)+'\n')
    print('PASS: '+str(run_dir/'result.json'))

if __name__=='__main__':main()
