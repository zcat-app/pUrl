#!/usr/bin/env python3
"""Filesystem admission controls only; synthetic bytes are not I2P crypto proof."""
import base64,hashlib,json,runpy,tempfile,unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
stage=runpy.run_path(str(ROOT/'scripts/probes/p053-owned-debugger.py'))['stage_host_peer_cache']
class PeerCacheTest(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory(dir=ROOT/'.scratch');self.root=Path(self.tmp.name)
  self.source=self.root/'cache';self.source.mkdir();self.host=self.root/'host';(self.host/'router').mkdir(parents=True)
  self.receipt=self.root/'receipt.json';self.files={}
  for i in range(20):
   encoded=base64.b64encode(bytes([i])*32).decode().replace('+','-').replace('/','~')
   name='r'+encoded[0]+'/routerInfo-'+encoded+'.dat';p=self.source/name;p.parent.mkdir(exist_ok=True)
   p.write_bytes(b'owned-public-fixture-'+bytes([i]));self.files[name]=hashlib.sha256(p.read_bytes()).hexdigest()
  self.write()
 def tearDown(self):self.tmp.cleanup()
 def write(self):self.manifest=self.source/'manifest.json';self.manifest.write_text(json.dumps(dict(version=1,files=self.files)))
 def refused(self):
  with self.assertRaises((AssertionError,ValueError,FileNotFoundError,IsADirectoryError)):stage(self.source,self.host,self.receipt)
  self.assertFalse((self.host/'router/p053-owned-public-peer-cache').exists());self.assertFalse(self.receipt.exists())
 def test_exact_public_files_only_and_input_unchanged(self):
  private=self.source/'router.keys.dat';private.write_bytes(b'never-copy')
  stage(self.source,self.host,self.receipt);r=json.loads(self.receipt.read_text());self.assertEqual(r['files'],self.files)
  self.assertEqual(r['total_bytes'],sum((self.source/n).stat().st_size for n in self.files))
  for n in self.files:self.assertEqual((self.source/n).read_bytes(),(self.host/'router/netDb'/n).read_bytes())
  self.assertFalse((self.host/'router/router.keys.dat').exists());self.assertEqual(b'never-copy',private.read_bytes())
 def test_private_manifest_name_refused_before_any_staging(self):
  self.files['router.keys.dat']='0'*64;self.write();self.refused();self.assertFalse((self.host/'router/netDb').exists())
 def test_tampered_last_file_cannot_partially_stage(self):
  (self.source/sorted(self.files)[-1]).write_bytes(b'tampered');self.refused();self.assertFalse((self.host/'router/netDb').exists())
 def test_symlink_file_refused(self):
  p=self.source/next(iter(self.files));p.unlink();p.symlink_to(self.source/sorted(self.files)[-1]);self.refused()
 def test_symlink_cache_root_refused(self):
  alias=self.root/'alias';alias.symlink_to(self.source,target_is_directory=True);self.source=alias;self.refused()
 def test_too_few_entries_refused(self):
  self.files.pop(next(iter(self.files)));self.write();self.refused()
 def test_oversized_entry_refused(self):
  p=self.source/next(iter(self.files));p.write_bytes(b'x'*65537);self.files[next(iter(self.files))]=hashlib.sha256(p.read_bytes()).hexdigest();self.write();self.refused()
 def test_aggregate_bound_refused(self):
  for n in self.files:(self.source/n).write_bytes(b'x'*65536);self.files[n]=hashlib.sha256((self.source/n).read_bytes()).hexdigest()
  self.write();self.refused();self.assertFalse((self.host/'router/netDb').exists())
 def test_existing_target_preserved(self):
  p=self.host/'router/netDb';p.mkdir();(p/'original').write_bytes(b'preserve');self.refused();self.assertEqual(b'preserve',(p/'original').read_bytes())
 def test_duplicate_metadata_refused(self):
  self.manifest.write_text('{"version":1,"version":1,"files":{}}');self.refused()
if __name__=='__main__':unittest.main()
