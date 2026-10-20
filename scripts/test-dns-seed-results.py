#!/usr/bin/env python3
"""Negative admission controls only; these fixtures are not Android runtime evidence."""
import copy,importlib.util,io,json,os,struct,tempfile,unittest
from pathlib import Path

def load(name):
 spec=importlib.util.spec_from_file_location(name,Path(__file__).with_name(name+'.py'));module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module);return module
module=load('dns-seed-results');observer=load('i2p-dns-send-observer')

def fixture():
 events=[]
 def event(kind,at,**values):
  value=dict(event=kind,elapsed_ms=at,wall_ms=1000000+at,**values);events.append(value);return value
 event('i2p_bootstrap_identity',0,sdk=36,abi='x86_64',page_size=4096,uid=111)
 for phase,at in [('before',10),('after',210)]:
  name='purl-i2p-seed-'+phase+'-abc.example.com'
  event('i2p_seed_resolver_control',at,phase=phase,state='start',host=name)
  event('i2p_seed_resolver_control',at+2,phase=phase,state='end',host=name,thread_joined=True)
 event('i2p_bootstrap_guard_started',100);event('i2p_seed_hint_start',110)
 event('i2p_seed_page_hint_refused',120,actual_tun_refusal=True)
 for qtype in (1,28):
  for family in (4,6):event('tun_question',200,host=module.SEED,qtype=qtype,family=family,received_elapsed_ms=115)
 event('i2p_seed_result',190,lookup_began_ms=150,lookup_returned_ms=180,lookup_ms=30,
       lookup_began_wall_ms=1000150,lookup_returned_wall_ms=1000180,resolver_began=True,resolver_returned=True,
       worker_pid=66,worker_uid=111,underlying_network=99,addresses=4,real_engine_ready=True,real_page_loaded=True,
       cause='STOP',binder_dead=True,process_absent=True,writer_retired=True,naming_released=True)
 for kind in ('i2p_bootstrap_guard_retired','i2p_seed_final_guard_retired'):
  event(kind,200,closed=True,reader_joined=True,failure=None,revoked=False,deadline=False)
 event('i2p_seed_discriminator_complete',201,identity_preserved=True,naming_preserved=True,automatic_restart=False,dns_containment_verified=False)
 sends=[]
 for name,at in [('purl-i2p-seed-before-abc.example.com',11),('purl-i2p-seed-after-abc.example.com',211),(module.SEED,160)]:
  for qtype in (1,28):sends.append(dict(pid=77,timestamp=(1000000+at)/1000,completed_timestamp=(1000000+at+.1)/1000,
                                      host=name,qtype=qtype,syscall='sendto',sent_bytes=40,payload_sha256='a'*64))
 health=dict(eof=True,faults=[],pending_at_eof=0,records=len(sends),pinned_seed=True,input_bytes=4000)
 identities=[dict(tid=77,tgid=70,uid=[os.getuid()]*4,thread_start_ticks=10,process_start_ticks=5,
                  cgroup='0::/purl-test-fixture.scope',net_namespace='net:[123]',executable='/owned/netsimd')]
 return [events,sends,health,identities]

class ObservationTest(unittest.TestCase):
 def test_complete_fixture_is_scoped_and_has_positive_outside_queries(self):
  r=module.analyze(*fixture());self.assertEqual('scoped_seed_send_evidence',r['result']);self.assertEqual(2,len(r['worker_window_seed_questions']));self.assertTrue(r['limits'])
 def test_equal_clock_tick_is_valid_but_pre_guard_hint_refuses(self):
  f=fixture();next(e for e in f[0] if e['event']=='i2p_seed_hint_start').update(elapsed_ms=100,wall_ms=1000100)
  self.assertEqual('scoped_seed_send_evidence',module.analyze(*f)['result'])
  next(e for e in f[0] if e['event']=='i2p_seed_hint_start').update(elapsed_ms=99,wall_ms=1000099)
  self.assertEqual('not_admitted',module.analyze(*f)['result'])
 def test_seed_escape_outside_worker_window_refuses(self):
  f=fixture();s=copy.deepcopy(f[1][-1]);s['timestamp']=1000.115;s['completed_timestamp']=1000.116;f[1].append(s);f[2]['records']+=1
  r=module.analyze(*f);self.assertEqual('not_admitted',r['result']);self.assertEqual(1,len(r['outside_lookup_seed_questions']))
 def test_cache_or_missing_external_control_never_proves_query(self):
  for name in (module.SEED,'purl-i2p-seed-before-abc.example.com'):
   with self.subTest(name=name):
    f=fixture();f[1]=[s for s in f[1] if s['host']!=name];f[2]['records']=len(f[1]);self.assertEqual('not_admitted',module.analyze(*f)['result'])
 def test_original_identity_stream_and_syscall_completion_required(self):
  for case in ('uid','identity','stream','entry_only','negative_duration'):
   with self.subTest(case=case):
    f=fixture()
    if case=='uid':next(e for e in f[0] if e['event']=='i2p_seed_result')['worker_uid']=112
    elif case=='identity':f[3].clear()
    elif case=='stream':f[2]['pending_at_eof']=1
    elif case=='entry_only':f[1][-1].pop('completed_timestamp')
    else:f[1][-1]['completed_timestamp']=f[1][-1]['timestamp']-1
    self.assertEqual('not_admitted',module.analyze(*f)['result'])
 def test_ambiguous_time_and_guest_clock_discontinuity_refuse(self):
  for case in ('ambiguous','clock'):
   f=fixture()
   if case=='ambiguous':f[1][-1]['timestamp']=1000.150;f[1][-1]['completed_timestamp']=1000.1501
   else:f[0][-1]['wall_ms']+=1000
   self.assertEqual('not_admitted',module.analyze(*f)['result'])
 def test_missing_tun_or_retirement_refuses(self):
  for case in ('hint','retirement'):
   f=fixture()
   if case=='hint':f[0]=[e for e in f[0] if e['event']!='tun_question']
   else:next(e for e in f[0] if e['event']=='i2p_seed_result')['process_absent']=False
   self.assertEqual('not_admitted',module.analyze(*f)['result'])
 def test_seed_is_explicit_opt_in_and_no_other_real_host_is_retained(self):
  def packet(host):return struct.pack('!6H',1,256,1,0,0,0)+b''.join(bytes([len(p)])+p.encode() for p in host.split('.'))+b'\0\0\1\0\1'
  self.assertIsNone(observer.question(packet(module.SEED)));self.assertEqual((module.SEED,1),observer.question(packet(module.SEED),True))
  self.assertIsNone(observer.question(packet('unrelated.example.org'),True))
 def test_resumed_sendmsg_has_original_entry_and_return(self):
  name=module.SEED;p=struct.pack('!6H',1,256,1,0,0,0)+b''.join(bytes([len(x)])+x.encode() for x in name.split('.'))+b'\0\0\1\0\1'
  encoded=''.join('\\x%02x'%v for v in p)
  lines=f'5 100.0 sendmsg(3, {{msg_name={{sin_port=htons(53)}}, msg_iov=[{{iov_base="{encoded}", iov_len={len(p)}}}]}} <unfinished ...>\n5 100.2 <... sendmsg resumed>) = {len(p)}\n'
  with tempfile.TemporaryDirectory() as t:
   target=Path(t)/'out.jsonl';self.assertEqual(0,observer.observe(io.BytesIO(lines.encode()),target,pinned_seed=True));r=json.loads(target.read_text());self.assertEqual(100.0,r['timestamp']);self.assertEqual(100.2,r['completed_timestamp']);self.assertEqual('sendmsg',r['syscall'])

if __name__=='__main__':unittest.main(verbosity=2)
