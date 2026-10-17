"""Exact retained independent structural functions; no target class execution."""
from pathlib import Path
import hashlib,re,stat,struct,zipfile
from classfile import parse
def require(condition,message):
    if not condition:raise RuntimeError(message)
def sha(body):return hashlib.sha256(body).hexdigest()
def regular(path):
    require(path.is_file() and not path.is_symlink() and path.absolute()==path.resolve(strict=True),'noncanonical input: '+str(path))
KNOWN_ATTRS={'Code','ConstantValue','Deprecated','EnclosingMethod','Exceptions','InnerClasses','RuntimeVisibleAnnotations','Signature','SourceFile','Code/LineNumberTable','Code/LocalVariableTable','Code/LocalVariableTypeTable','Code/StackMapTable'}
def safe_name(name):
    require(name and not name.startswith('/') and '\\' not in name and '\x00' not in name and ':' not in name and '//' not in name, 'unsafe ZIP name')
    require(all(part not in ('.','..') for part in name.split('/')), 'unsafe ZIP component')
def read_jar(path, admit=False):
    regular(path); result={}; expanded=0
    with zipfile.ZipFile(path) as z:
        require(len(z.infolist()) <= 8192, 'ZIP entry count')
        for item in z.infolist():
            name=item.filename; safe_name(name)
            require(name not in result and 0 <= item.file_size <= 8*1024*1024, 'duplicate/entry bound')
            expanded += item.file_size; require(expanded <= 64*1024*1024, 'expanded ZIP bound')
            require(not item.flag_bits & 1, 'encrypted input unsupported')
            require(stat.S_IFMT(item.external_attr >> 16) not in (stat.S_IFLNK,stat.S_IFBLK,stat.S_IFCHR,stat.S_IFIFO,stat.S_IFSOCK), 'nonregular ZIP node')
            body=z.read(item); require(len(body)==item.file_size, 'ZIP size mismatch'); require(not name.endswith('/') or not body,'nonempty directory entry')
            result[name]=body
            if not admit: continue
            upper=name.upper()
            require(not upper.endswith(('.SF','.RSA','.DSA','.EC')) and not name.startswith(('META-INF/services/','META-INF/versions/')) and not name.endswith('module-info.class'), 'signed/service/module/multi-release seam')
            if name.endswith('.class'):
                c=parse(body); require(c['name']+'.class'==name and c['major'] in (49,51), 'declaration/version mismatch')
                for owner in [c]+c['fields']+c['methods']:
                    require(all(a['name'] in KNOWN_ATTRS for a in owner['attributes']), 'unknown class/member attribute')
            elif name=='META-INF/MANIFEST.MF':
                text=body.decode('utf-8'); require(not re.search(r'(?im)^([^\r\n:]*digest[^\r\n:]*|sealed|multi-release):',text), 'manifest signature/seal seam')
            elif not name.endswith('/'):
                require(b'bouncycastle' not in body.lower(), 'resource namespace seam')
    return result

def map_desc(desc, mapping): return re.sub(r'L([^;]+);', lambda m:'L'+mapping.get(m.group(1),m.group(1))+';',desc)
def map_type(name,mapping): return map_desc(name,mapping) if name.startswith('[') else mapping.get(name,name)
def member_ref(ref,mapping): return (ref['kind'],map_type(ref['owner'],mapping),ref['name'],map_desc(ref['descriptor'],mapping))
def require_member_edges(original_refs,derived_refs,mapping):
    require(sorted(member_ref(r,mapping)for r in original_refs)==sorted(member_ref(r,{})for r in derived_refs),'member edge changed')
def typed_old(c,mapping):
    return ([s for s in c['cp_classes'] if map_type(s,mapping)!=s]
            +[d for d in c['cp_descriptors'] if map_desc(d,mapping)!=d]
            +[m['descriptor'] for m in c['fields']+c['methods'] if map_desc(m['descriptor'],mapping)!=m['descriptor']])

def independent_check(source,target,mapping,expected):
    old_classes={};new_classes={}; provenance=[];changed=[]
    expected_files={}
    for name,body in source.items():
        if name.endswith('/'): continue
        dest=mapping.get(name[:-6],name[:-6])+'.class' if name.endswith('.class') else name
        require(dest not in expected_files,'expected-name collision'); expected_files[dest]=body
        require(dest in target,'missing output entry '+dest); actual=target[dest]
        changed_payload=body!=actual
        provenance.append({'original':name,'derived':dest,'original_sha256':sha(body),'derived_sha256':sha(actual),'bytes_original':len(body),'bytes_derived':len(actual),'payload_changed':changed_payload})
        if name.endswith('.class'):
            original=parse(body); derived=parse(actual); old_classes[original['name']]=original;new_classes[derived['name']]=derived
            require(derived['name']==mapping.get(original['name'],original['name']),'declared mapping mismatch')
            require(not typed_old(derived,mapping),'old mapped structural type remains')
            require(original['access']==derived['access'] and original['major']==derived['major'],'access/version changed')
            # Raw modified-UTF8 CONSTANT_String bytes stay unchanged; descriptor/Class entries are separate.
            require(set(original['string_bytes_hex'])==set(derived['string_bytes_hex']),'ordinary String constant changed/dropped')
            require_member_edges(original['refs'],derived['refs'],mapping)
            require(sorted((m['access'],m['name'],map_desc(m['descriptor'],mapping))for m in original['fields'])==sorted((m['access'],m['name'],m['descriptor'])for m in derived['fields']),'field API changed')
            require(sorted((m['access'],m['name'],map_desc(m['descriptor'],mapping))for m in original['methods'])==sorted((m['access'],m['name'],m['descriptor'])for m in derived['methods']),'method API changed')
            require(changed_payload==(original['name']in expected),'exact56 payload changes differ')
            if changed_payload: changed.append(original['name'])
        else:require(body==actual,'resource/manifest changed')
    require({n for n in target if not n.endswith('/')}==set(expected_files),'extra output payload')
    expected_dirs=set()
    for name in expected_files:
        parts=name.split('/')
        expected_dirs.update('/'.join(parts[:i])+'/'for i in range(1,len(parts)))
    expected_dirs.update(n for n in source if n.endswith('/') and not n.startswith('org/bouncycastle/'))
    require({n for n in target if n.endswith('/')}==expected_dirs,'directory inventory mismatch')
    for name,body in source.items():
        if name.endswith('/'):
            provenance.append({'original':name,'derived':name if name in target else None,'original_sha256':sha(body),
                'derived_sha256':sha(target[name]) if name in target else None,'bytes_original':len(body),
                'bytes_derived':len(target[name]) if name in target else None,'action':'preserved_directory' if name in target else 'retired_stale_directory'})
    for name in sorted(expected_dirs-set(source)):
        provenance.append({'original':None,'derived':name,'original_sha256':None,'derived_sha256':sha(target[name]),
            'bytes_original':None,'bytes_derived':len(target[name]),'action':'minted_exact_directory'})
    require(len(old_classes)==len(new_classes),'class loss')
    return provenance,changed,new_classes

def access_check(original,derived,mapping):
    def lookup(classes,owner,ref,seen=None):
        seen=set() if seen is None else seen
        if owner in seen or owner not in classes:return None
        seen.add(owner);c=classes[owner]
        for member in c['fields' if ref['kind']==9 else 'methods']:
            if member['name']==ref['name'] and member['descriptor']==ref['descriptor']:return owner,member
        if ref['name']=='<init>':return None
        for parent in [c['parent']]+c['interfaces']:
            result=lookup(classes,parent,ref,seen)
            if result:return result
        return None
    resolved=0;platform=0;outside=0
    for caller,c in original.items():
        for ref in c['refs']:
            if ref['owner']not in mapping:continue
            before=lookup(original,ref['owner'],ref)
            transformed={'kind':ref['kind'],'owner':mapping[ref['owner']],'name':ref['name'],'descriptor':map_desc(ref['descriptor'],mapping)}
            after=lookup(derived,transformed['owner'],transformed)
            if before is None:
                require(after is None and ref['owner']=='org/bouncycastle/crypto/CryptoServicePurpose' and ref['name']in('equals','ordinal'),'unresolved member seam')
                platform+=1;continue
            require(after is not None,'new access resolution missing');old_owner,old_member=before;new_owner,new_member=after
            require(new_owner==mapping.get(old_owner,old_owner) and old_member['access']==new_member['access'],'declaring access identity changed')
            require((caller.rsplit('/',1)[0]==old_owner.rsplit('/',1)[0])==(mapping.get(caller,caller).rsplit('/',1)[0]==new_owner.rsplit('/',1)[0]),'package access relation changed')
            if caller not in mapping:
                require(new_member['access']&1 and derived[new_owner]['access']&1,'external nonpublic access');outside+=1
            resolved+=1
    require((resolved,platform,outside)==(424,3,19),'access inventory drift')
    return {'resolved':resolved,'inherited_platform_enum':platform,'external_public_edges':outside,'package_relation_changes':0}

def stored_check(path):
    with zipfile.ZipFile(path)as z, path.open('rb')as raw:
        names=z.namelist();require(names==sorted(names)and len(names)==len(set(names)),'ZIP order/duplicates')
        require(z.comment==b'','ZIP comment')
        for e in z.infolist():
            require(e.compress_type==zipfile.ZIP_STORED and e.date_time==(1980,1,2,0,0,0) and not e.comment and not e.extra,'deterministic central envelope: '+e.filename)
            raw.seek(e.header_offset);header=raw.read(30);require(len(header)==30,'truncated local header')
            fields=struct.unpack('<IHHHHHIIIHH',header)
            require(fields[0]==0x04034b50 and fields[2]==e.flag_bits and (fields[2]&9)==0
                    and fields[3]==zipfile.ZIP_STORED and fields[4]==0 and fields[5]==0x22
                    and fields[6]==e.CRC and fields[7]==e.compress_size and fields[8]==e.file_size,
                    'local method/date/size/CRC mismatch: '+e.filename)
            require(fields[10]==0,'deterministic local envelope extra: '+e.filename)
            require(raw.read(fields[9])==e.filename.encode('utf-8'),'local name mismatch: '+e.filename)

