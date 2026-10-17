from structural import *
import json

def check(run_dir):
    corpus=run_dir/'checker-fixtures'
    synthetic_map={'org/bouncycastle/synthetic/A':'crypto/crab/app/purl/i2pvendored/bc213/synthetic/A',
                   'org/bouncycastle/synthetic/B':'crypto/crab/app/purl/i2pvendored/bc213/synthetic/B',
                   'org/bouncycastle/base/Base':'crypto/crab/app/purl/i2pvendored/bc213/base/Base'}
    synthetic_source=read_jar(corpus/'input.jar')
    independent_check(synthetic_source,read_jar(corpus/'good.jar'),synthetic_map,set(synthetic_map))
    rejected=[]
    for kind in ('under','over','access','string','member'):
        try:independent_check(synthetic_source,read_jar(corpus/(kind+'.jar')),synthetic_map,set(synthetic_map))
        except RuntimeError:rejected.append(kind)
        else:raise RuntimeError('Independent checker accepted synthetic mutation '+kind)
    # Actual enum-shaped Code is generated/read, never loaded. Compare its parsed pool using
    # the same production multiset assertion; retain lost/duplicated edge sensitivity.
    array_source=read_jar(corpus/'array-input.jar');array_target=read_jar(corpus/'array-good.jar')
    array_old='org/bouncycastle/synthetic/A';array_new=synthetic_map[array_old]
    independent_check(array_source,array_target,synthetic_map,{array_old})
    original_refs=parse(array_source[array_old+'.class'])['refs']
    derived_refs=parse(array_target[array_new+'.class'])['refs']
    clones=[i for i,r in enumerate(derived_refs)if r['owner']=='[L'+array_new+';' and r['name']=='clone']
    require(len(clones)==1,'actual array clone reference missing/duplicated');clone_index=clones[0]
    require_member_edges(original_refs,derived_refs,synthetic_map)
    array_rejected=[]
    for kind in ('wrong_owner','unrelocated_owner','wrong_member','wrong_descriptor','lost_edge','duplicated_edge'):
        changed=[dict(r)for r in derived_refs]
        if kind=='wrong_owner':changed[clone_index]['owner']='[Lwrong/Other;'
        elif kind=='unrelocated_owner':changed[clone_index]['owner']='[L'+array_old+';'
        elif kind=='wrong_member':changed[clone_index]['name']='wrongClone'
        elif kind=='wrong_descriptor':changed[clone_index]['descriptor']='()Ljava/lang/String;'
        elif kind=='lost_edge':del changed[clone_index]
        else:changed.append(dict(changed[clone_index]))
        try:require_member_edges(original_refs,changed,synthetic_map)
        except RuntimeError:array_rejected.append(kind)
        else:raise RuntimeError('Independent array member check accepted '+kind)
    admission_rejected=[]
    for kind in ('traversal','duplicate','symlink','nonempty_directory','digest_manifest'):
        archive=corpus/('admission-'+kind+'.jar')
        with zipfile.ZipFile(archive,'x',compression=zipfile.ZIP_STORED)as z:
            if kind=='traversal':z.writestr('../borrowed',b'x')
            elif kind=='duplicate':
                import warnings
                with warnings.catch_warnings():
                    warnings.simplefilter('ignore',UserWarning);z.writestr('owned/value',b'a');z.writestr('owned/value',b'b')
            elif kind=='symlink':
                entry=zipfile.ZipInfo('owned/alias');entry.create_system=3;entry.external_attr=(stat.S_IFLNK|0o777)<<16;z.writestr(entry,b'../borrowed')
            elif kind=='nonempty_directory':z.writestr('owned/',b'nonempty')
            else:z.writestr('META-INF/MANIFEST.MF',b'Manifest-Version: 1.0\r\nSHA-256-Digest: fake\r\n\r\n')
        try:read_jar(archive,True)
        except RuntimeError:admission_rejected.append(kind)
        else:raise RuntimeError('Independent admission accepted '+kind)
    (run_dir/'independent-synthetic-result.json').write_text(json.dumps({'positive':1,'rejected':rejected,
        'admission_rejected':admission_rejected,'array_positive':1,'array_rejected':array_rejected,'inputClassExecution':False},indent=2)+'\n')
