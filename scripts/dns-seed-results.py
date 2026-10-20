#!/usr/bin/env python3
"""Scoped original seed/hint host-send discriminator, never all-DNS or guest UID proof."""
import hashlib
import json
from pathlib import Path
import sys

SEED='reseed.stormycloud.org'
LIMITS=['host successful explicit UDP53 sends only, no guest UID/netd attribution',
        'no connected UDP/TCP/DoH/PrivateDNS/Safe Browsing coverage',
        'clock correlation is not proof that every overlapping query belongs to the worker',
        'caller/host-process retirement does not prove physical netd-query retirement',
        'no adverse loss/revoke/crash or production VPN/SPEC acceptance']


def analyze(events,sends,health,identities):
    failures=[]
    def require(value,label):
        if not value:failures.append(label)
    def one(kind,**match):
        found=[e for e in events if e.get('event')==kind and all(e.get(k)==v for k,v in match.items())]
        require(len(found)==1,'missing/duplicate event: '+kind+str(match))
        return found[0] if len(found)==1 else {}
    identity=one('i2p_bootstrap_identity');start=one('i2p_bootstrap_guard_started');hint=one('i2p_seed_hint_start')
    hint_end=one('i2p_seed_page_hint_refused');lookup=one('i2p_seed_result');retired=one('i2p_bootstrap_guard_retired')
    final=one('i2p_seed_final_guard_retired');done=one('i2p_seed_discriminator_complete')
    require(identity.get('sdk') in (30,36) and identity.get('abi')=='x86_64' and identity.get('page_size')==4096,'runtime cell')
    require(health.get('eof') is True and not health.get('faults') and health.get('pending_at_eof')==0
            and health.get('records')==len(sends) and health.get('pinned_seed') is True
            and 0<health.get('input_bytes',0)<=256*1024*1024,'observer incomplete/unhealthy/bounds')
    owners={e.get('tid'):e for e in identities}
    require(0<len(sends)<=256,'successful send receipt bound')
    require(identities and len(owners)==len(identities) and len({e.get('cgroup') for e in identities})==1,'original host identities')
    for owner in identities:
        uid=owner.get('uid',[])
        require(len(uid)==4 and len(set(uid))==1 and owner.get('tgid',0)>0
                and owner.get('thread_start_ticks',0)>0 and owner.get('process_start_ticks',0)>0
                and '/purl-test-' in owner.get('cgroup','') and '.scope' in owner.get('cgroup','')
                and owner.get('net_namespace','').startswith('net:[') and bool(owner.get('executable')),'original live sender identity fields')
    for send in sends:
        require(send.get('pid') in owners and send.get('syscall') in ('sendto','sendmsg')
                and send.get('qtype') in (1,28) and send.get('sent_bytes',0)>0
                and len(send.get('payload_sha256',''))==64,'unowned/malformed successful send')
        require(send.get('timestamp',-1)<=send.get('completed_timestamp',-2),'original syscall completion window')
    offset_low,offset_high=float('-inf'),float('inf');controls={}
    for phase in ('before','after'):
        first=one('i2p_seed_resolver_control',phase=phase,state='start');last=one('i2p_seed_resolver_control',phase=phase,state='end')
        name=first.get('host');questions=[s for s in sends if name and s.get('host')==name]
        require(name==last.get('host') and name and name.startswith('purl-i2p-seed-'+phase+'-') and name.endswith('.example.com')
                and first.get('wall_ms',1)<=last.get('wall_ms',0) and last.get('thread_joined') is True,'original outside control: '+phase)
        require({s.get('qtype') for s in questions}>={1,28},'outside positive A/AAAA missing: '+phase)
        require(last.get('elapsed_ms',0)<start.get('elapsed_ms',0) if phase=='before'
                else retired.get('elapsed_ms',0)<first.get('elapsed_ms',0),'control/guard ordering: '+phase)
        controls[phase]=len(questions)
        for send in questions:
            offset_low=max(offset_low,send['timestamp']*1000-last.get('wall_ms',0))
            offset_high=min(offset_high,send.get('completed_timestamp',send['timestamp'])*1000-first.get('wall_ms',0))
    require(offset_low<=offset_high and offset_high-offset_low<=250,'missing/inconsistent/ambiguous host-guest clock envelope')
    origin=identity.get('wall_ms',0)-identity.get('elapsed_ms',0)
    for event in events:
        if 'wall_ms' in event and 'elapsed_ms' in event:
            require(abs(event['wall_ms']-event['elapsed_ms']-origin)<=25,'guest clock discontinuity')
    began,returned=lookup.get('lookup_began_ms',0),lookup.get('lookup_returned_ms',0)
    began_wall,returned_wall=lookup.get('lookup_began_wall_ms',0),lookup.get('lookup_returned_wall_ms',0)
    require(lookup.get('resolver_began') is True and lookup.get('resolver_returned') is True
            and lookup.get('worker_pid',0)>0 and lookup.get('worker_uid')==identity.get('uid')
            and lookup.get('underlying_network',0)>0 and 0<lookup.get('addresses',0)<=64,'original authenticated worker lookup')
    require(start.get('elapsed_ms',0)<=hint.get('elapsed_ms',0)<=hint_end.get('elapsed_ms',0)<began<returned<retired.get('elapsed_ms',0)
            and returned-began==lookup.get('lookup_ms') and returned-began<30000,'original hint/worker/guard windows')
    require(abs(began_wall-began-origin)<=25 and abs(returned_wall-returned-origin)<=25,'lookup clock identity')
    questions=[e for e in events if e.get('event')=='tun_question' and e.get('host')==SEED]
    require({(e.get('qtype'),e.get('family')) for e in questions}>={(1,4),(28,4),(1,6),(28,6)} and hint_end.get('actual_tun_refusal') is True,'actual page seed TUN positive missing')
    for question in questions:
        require(hint.get('elapsed_ms',1)<=question.get('received_elapsed_ms',0)<=hint_end.get('elapsed_ms',0),'TUN receipt outside hint window')
    seed=[s for s in sends if s.get('host')==SEED];worker=[];outside=[];ambiguous=[]
    for send in seed:
        low=send['timestamp']*1000-offset_high;high=send.get('completed_timestamp',send['timestamp'])*1000-offset_low
        if began_wall<=low<=high<=returned_wall:worker.append(send)
        elif high<began_wall or returned_wall<low:outside.append(send)
        else:ambiguous.append(send)
    require({s.get('qtype') for s in worker}>={1,28},'fresh outside worker-window A/AAAA missing (cache/scope insufficient)')
    require(not outside,'outside seed send escaped the original lookup window')
    require(not ambiguous,'seed send ambiguous at original lookup boundary')
    for e in (retired,final):
        require(e.get('closed') is True and e.get('reader_joined') is True and e.get('failure') is None
                and e.get('revoked') is False and e.get('deadline') is False,'original TUN retirement/health')
    require(lookup.get('real_engine_ready') is True and lookup.get('real_page_loaded') is True and lookup.get('cause')=='STOP'
            and all(lookup.get(k) is True for k in ('binder_dead','process_absent','writer_retired','naming_released')),'real engine/page/original retirement')
    require(done.get('identity_preserved') is True and done.get('naming_preserved') is True
            and done.get('automatic_restart') is False and done.get('dns_containment_verified') is False,'scope/authority preservation')
    return dict(result='scoped_seed_send_evidence' if not failures else 'not_admitted',failures=list(dict.fromkeys(failures)),
                runtime=identity,outside_controls=controls,tun_seed_receipts=len(questions),worker_window_seed_questions=worker,
                outside_lookup_seed_questions=outside,ambiguous_seed_questions=ambiguous,
                host_minus_guest_offset_ms=[offset_low if abs(offset_low)!=float('inf') else None,offset_high if abs(offset_high)!=float('inf') else None],
                limits=LIMITS)


def lines(path):
    return [json.loads(line) for line in path.read_text().splitlines() if line.startswith('{')]


def main(directory):
    try:
        names=['dns-vpn-events.log','dns-sends.jsonl','dns-sends.health.json','dns-send-identities.jsonl']
        result=analyze(lines(directory/names[0]),lines(directory/names[1]),json.loads((directory/names[2]).read_text()),lines(directory/names[3]))
        result['evidence_sha256']={name:hashlib.sha256((directory/name).read_bytes()).hexdigest() for name in names}
    except (OSError,ValueError,KeyError,TypeError) as error:
        result=dict(result='not_admitted',failures=[str(error)],limits=LIMITS)
    (directory/'dns-seed-analysis.json').write_text(json.dumps(result,indent=2,allow_nan=False)+'\n')
    print(json.dumps(result,indent=2,allow_nan=False))
    return 0 if result['result']=='scoped_seed_send_evidence' else 1


if __name__=='__main__':
    sys.exit(main(Path(sys.argv[1])))
