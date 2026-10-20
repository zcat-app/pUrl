#!/usr/bin/env python3
"""Profile structure/hash refusal only; no certificate, APK, router or Android claim."""
from pathlib import Path
import hashlib,json,runpy,tempfile,unittest
ROOT=Path(__file__).resolve().parents[2]
validate=runpy.run_path(str(ROOT/'scripts/probes/p053-owned-debugger-verify.py'))['profile']
class ProfileTest(unittest.TestCase):
 def setUp(self):
  self.temp=tempfile.TemporaryDirectory(prefix='owned-debugger-profile-test-',dir=ROOT/'.scratch');self.path=Path(self.temp.name)/'profile';self.path.mkdir()
  self.files={'res/xml/viewer_network_security.xml':b'<network-security-config/>','res/raw/p053_owned_debugger_ca.pem':b'fixture-schema-only','assets/p053-owned-debugger.json':json.dumps(dict(kind='p053-owned-debugger',nonce='a'*32,b32='a'*52+'.b32.i2p',destination='A'*616)).encode()}
  for name,data in self.files.items():p=self.path/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
  self.manifest=dict(kind='p053-owned-debugger',nonce='a'*32,files={n:hashlib.sha256(d).hexdigest() for n,d in self.files.items()});self.save()
 def save(self):(self.path/'manifest.json').write_text(json.dumps(self.manifest))
 def tearDown(self):self.temp.cleanup()
 def refused(self):
  with self.assertRaises((AssertionError,ValueError,KeyError)):validate(self.path)
 def test_exact_profile_is_accepted(self):self.assertEqual('a'*32,validate(self.path)['nonce'])
 def test_changed_resource_or_extra_source_refuses(self):
  p=self.path/'res/raw/p053_owned_debugger_ca.pem';p.write_bytes(b'changed');self.refused();p.write_bytes(self.files['res/raw/p053_owned_debugger_ca.pem'])
  p=self.path/'res/xml-v21/viewer_network_security.xml';p.parent.mkdir();p.write_bytes(b'<network-security-config/>');self.refused()
 def test_nonce_mismatch_and_unknown_fields_refuse(self):
  self.manifest['nonce']='b'*32;self.save();self.refused();self.manifest['nonce']='a'*32;self.manifest['extra']=True;self.save();self.refused()
 def test_symbolic_resource_refuses_even_with_same_bytes(self):
  p=self.path/'res/raw/p053_owned_debugger_ca.pem';target=Path(self.temp.name)/'copy';target.write_bytes(p.read_bytes());p.unlink();p.symlink_to(target);self.refused()
 def test_oversized_json_refuses_before_parsing(self):
  p=self.path/'assets/p053-owned-debugger.json';p.write_bytes(b' '*4097);self.manifest['files']['assets/p053-owned-debugger.json']=hashlib.sha256(p.read_bytes()).hexdigest();self.save();self.refused()
if __name__=='__main__':unittest.main(verbosity=2)
