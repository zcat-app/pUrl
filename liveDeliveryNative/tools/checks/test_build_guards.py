#!/usr/bin/env python3
"""Small source-only negative controls; no Go/JDK/native/library execution."""
from pathlib import Path
import hashlib,importlib.util,unittest
HERE=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('purl_ordinary_build',HERE.parent/'build.py')
build=importlib.util.module_from_spec(spec);spec.loader.exec_module(build)
class Controls(unittest.TestCase):
 def fixture(self):
  return {'src/gobind/go_deliverycoremain.go':b'package main\nimport (\n)\nfunc (p *proxydeliverycore_Source) Read() {}\n',
   'src/gobind/deliverycore_android.c':b'static jmethodID mid_Source_Read;\ncproxydeliverycore_Source_Read(int32_t refnum, x) {}\n',
   'src/gobind/deliverycore_android.h':b'#ifndef X\n#define X\n#endif\n','java/X.java':b'ordinary'}
 def transform(self,data):
  original=build.RAW
  try:
   fixture=self.fixture();build.RAW={n:hashlib.sha256(b).hexdigest() for n,b in fixture.items()}
   return build.transform(data)
  finally:build.RAW=original
 def test_exact_three_private_implementation_additions_leave_java_bytes(self):
  fixture=self.fixture();actual=self.transform(fixture)
  self.assertEqual(set(build.CHANGED),{n for n in fixture if fixture[n]!=actual[n]})
  self.assertEqual(fixture['java/X.java'],actual['java/X.java'])
  self.assertIn(b'GetByteArrayRegion',actual['src/gobind/deliverycore_android.c'])
 def test_unknown_or_modified_raw_file_refuses_before_overlay(self):
  fixture=self.fixture();extra={**fixture,'java/Diagnostic.java':b'probe'}
  with self.assertRaises(ValueError):self.transform(extra)
  fixture['java/X.java']=b'changed'
  with self.assertRaises(ValueError):self.transform(fixture)
 def packages(self):
  return [{'ImportPath':'purl.local/live-delivery/deliverycore','GoFiles':['client.go','source.go']},
   {'ImportPath':'github.com/psanford/wormhole-william/wormhole','GoFiles':['send.go','recv.go','purl_record_workspace.go']}]
 def test_diagnostic_packages_never_enter_link(self):
  for name in ['github.com/gorilla/websocket','net/http/httptest','a/loopbackfixture','a/rendezvousservertest']:
   with self.subTest(name=name),self.assertRaises(ValueError):build.audit(self.packages()+[{'ImportPath':name}],True)
 def test_generator_and_test_sources_refuse_actual_native_closure(self):
  for name in ['golang.org/x/tools/go/packages','golang.org/x/mod/semver','golang.org/x/sync/errgroup']:
   with self.subTest(name=name),self.assertRaises(ValueError):build.audit(self.packages()+[{'ImportPath':name}],True)
  for name in ['jni_source_probe.go','jni_transfer_probe.go','source_test.go']:
   value=self.packages();value[0]['GoFiles'].append(name)
   with self.subTest(name=name),self.assertRaises(ValueError):build.audit(value,True)
 def test_output_cannot_mutate_sources_or_workspace_root(self):
  for path in [build.MODULE,build.MODULE/'src',build.MODULE.parent]:
   with self.assertRaises(ValueError):build.output_root(path)
  self.assertEqual((build.MODULE/'build/example').resolve(),build.output_root(build.MODULE/'build/example'))
 def test_elf_fields_and_load_alignment_are_actual_not_substring_matches(self):
  good='  Class: ELF64\n  Machine: AArch64\n  LOAD 0x004000 0x004000 0x004000 0x2000 0x2000 R E 0x4000\n'
  self.assertEqual({'Class':'ELF64','Machine':'AArch64'},build.verify_elf(good,'arm64-v8a'))
  for bad in [good.replace('Class: ELF64','Class: ELF32'),good.replace('Machine: AArch64','Machine: ARM')+'\ncomment AArch64',good.replace('0x4000\n','0x1000\n'),good.replace('0x004000 0x004000','0x004000 0x005000')]:
   with self.subTest(header=bad),self.assertRaises(ValueError):build.verify_elf(bad,'arm64-v8a')
 def test_all_existing_abis_use_api26_with_exact_receive_api_addition(self):
  self.assertEqual({'arm64-v8a','armeabi-v7a','x86_64','x86'},set(build.ABIS))
  for arch,compiler,machine in build.ABIS.values():self.assertIn('26-clang',compiler)
  self.assertEqual(27,len(build.RAW));self.assertEqual(14,len([p for p in build.RAW if p.startswith('java/')]))
  self.assertTrue({'java/deliverycore/OwnedReceiveSink.java','java/deliverycore/ReceiveOffer.java','java/deliverycore/ReceiveOperation.java','java/deliverycore/ReceiveEvents.java'}<=set(build.RAW))
  self.assertIn('Java_deliverycore_ReceiveOperation_connect',build.REQUIRED_SYMBOLS)
  self.assertNotIn('Java_deliverycore_SendOperation_start',build.REQUIRED_SYMBOLS)
 def test_complete_local_core_mirror_matches_before_build(self):
  source=build.MODULE/'src/main/go'
  core=build.core_inventory(source/'core');vendor=build.core_inventory(source/'vendor/github.com/psanford/wormhole-william')
  build.verify_core_vendor(core,vendor)
  self.assertEqual(set(core)-{'go.mod'},set(vendor))
 def test_missing_stale_extra_and_license_mirrors_refuse(self):
  source=build.MODULE/'src/main/go';core=build.core_inventory(source/'core')
  vendor=build.core_inventory(source/'vendor/github.com/psanford/wormhole-william')
  for name in sorted(vendor):
   with self.subTest(missing=name):
    bad=dict(vendor);del bad[name]
    with self.assertRaises(ValueError):build.verify_core_vendor(core,bad)
   with self.subTest(changed=name):
    bad=dict(vendor);bad[name]='0'*64
    with self.assertRaises(ValueError):build.verify_core_vendor(core,bad)
  for name in ['extra_android.go','extra.s','extra.h','go.mod']:
   with self.subTest(extra=name):
    with self.assertRaises(ValueError):build.verify_core_vendor(core,{**vendor,name:'0'*64})
 def test_core_side_addition_or_missing_metadata_also_refuses(self):
  core={'go.mod':'metadata','owner.go':'owner','LICENSE':'license'}
  vendor={k:v for k,v in core.items() if k!='go.mod'}
  with self.assertRaises(ValueError):build.verify_core_vendor({**core,'new_android.go':'new'},vendor)
  with self.assertRaises(ValueError):build.verify_core_vendor(vendor,vendor)
if __name__=='__main__':unittest.main()
