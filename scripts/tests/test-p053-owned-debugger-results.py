#!/usr/bin/env python3
"""Exact terminal-case result admission; synthetic XML is never runtime evidence."""
from pathlib import Path
import os
import hashlib
import runpy
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
VERIFY = runpy.run_path(str(ROOT / 'scripts/probes/p053-owned-debugger-verify.py'))


class ResultsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='p053-results-')
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.reports = self.root / 'app/build/outputs/androidTest-results/connected/debug'
        self.reports.mkdir(parents=True)

    def write(self, methods, tag=None, classname=None):
        suite = ET.Element('testsuite')
        for method in methods:
            case = ET.SubElement(suite, 'testcase', classname=classname or VERIFY['CLASS'], name=method)
            if tag:
                ET.SubElement(case, tag)
        ET.ElementTree(suite).write(self.reports / 'TEST-fixture.xml')

    def result(self, terminal):
        with patch.dict(os.environ, {'PURL_I2P_DEBUGGER_TERMINAL': terminal}), \
                patch.dict(VERIFY['results'].__globals__, {'ROOT': self.root}):
            return VERIFY['results'](self.root / 'result')

    def test_each_terminal_requires_its_exact_single_case_and_reports_its_own_scope(self):
        for terminal, method in VERIFY['TERMINAL_METHODS'].items():
            with self.subTest(terminal=terminal):
                self.write([method])
                result = self.result(terminal)
                self.assertEqual(terminal, result['terminal'])
                self.assertEqual(method, result['cases'][0]['name'])
                self.assertEqual(terminal == 'stop', 'explicit Stop' in result['scope'])

    def test_other_terminal_cannot_substitute_for_the_selected_one(self):
        for expected, method in VERIFY['TERMINAL_METHODS'].items():
            for actual, other in VERIFY['TERMINAL_METHODS'].items():
                if actual == expected:
                    continue
                with self.subTest(expected=expected, actual=actual):
                    self.write([other])
                    with self.assertRaises(AssertionError):
                        self.result(expected)

    def test_default_terminal_still_requires_the_original_stop_case(self):
        self.write([VERIFY['METHOD']])
        with patch.dict(os.environ), patch.dict(VERIFY['results'].__globals__, {'ROOT': self.root}):
            os.environ.pop('PURL_I2P_DEBUGGER_TERMINAL', None)
            result = VERIFY['results'](self.root / 'result')
        self.assertEqual('stop', result['terminal'])
        self.assertEqual(VERIFY['METHOD'], result['cases'][0]['name'])

    def test_empty_extra_foreign_failed_error_and_skipped_results_refuse(self):
        method = VERIFY['METHOD']
        for methods, tag, classname in [([], None, None), ([method, method], None, None),
                                        ([method], None, 'fixture.Foreign'),
                                        ([method], 'failure', None), ([method], 'error', None),
                                        ([method], 'skipped', None)]:
            with self.subTest(methods=methods, tag=tag, classname=classname):
                self.write(methods, tag, classname)
                with self.assertRaises(AssertionError):
                    self.result('stop')

    def test_unknown_or_combined_terminal_refuses_before_result_admission(self):
        self.write([VERIFY['METHOD']])
        for terminal in ['', 'STOP', 'stop,network', 'all', '../screen']:
            with self.subTest(terminal=terminal):
                with self.assertRaises(AssertionError):
                    self.result(terminal)

    def test_wrapper_rejects_unknown_terminal_before_output_or_resource_actions(self):
        output = self.root / 'never-created'
        result = subprocess.run([sys.executable, str(ROOT / 'scripts/probes/p053-owned-debugger.py'), str(output)],
                                env={**os.environ, 'PURL_I2P_DEBUGGER_TERMINAL': 'all'},
                                text=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=5)
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Exact owned debugger case required', result.stderr)
        self.assertFalse(output.exists())

    def test_one_actual_resource_receipt_is_required_for_either_stylesheet(self):
        host=self.root/'host';host.mkdir()
        for label in ['a','b']:
            with self.subTest(label=label):
                (host/'receipts.tsv').write_text('1\t0\tdebugger_headers_held\t0\n2\t0\tdebugger_style_'+label+'\t0\n')
                result=VERIFY['resource_receipts'](host,self.root/'resource-result')
                self.assertEqual('debugger_style_'+label,result['event'])

    def test_one_exact_native_form_body_receipt_is_required(self):
        host=self.root/'host';host.mkdir();body=b'value=pURL-owned-fixture&attempt=step'
        event='debugger_form_body_'+hashlib.sha256(body).hexdigest()
        (host/'receipts.tsv').write_text('1\t0\tdebugger_form\t0\n2\t0\t'+event+'\t'+str(len(body))+'\n')
        result=VERIFY['form_receipts'](host,self.root/'form-result')
        self.assertEqual(event,result['event']);self.assertEqual(len(body),result['bytes'])

    def test_missing_duplicate_foreign_wrong_digest_size_and_refused_native_form_receipts_refuse(self):
        host=self.root/'host';host.mkdir();body=b'value=pURL-owned-fixture&attempt=step'
        event='debugger_form_body_'+hashlib.sha256(body).hexdigest()
        good='2\t0\t'+event+'\t'+str(len(body))+'\n'
        earlier='debugger_form_body_'+hashlib.sha256(b'value=pURL-owned-fixture&attempt=drop').hexdigest()
        for text in ['', '1\t0\tdebugger_form\t0\n',good+good,
                     good.replace('\t0\t','\t1\t'),good.replace(event,'debugger_form_body_'+'0'*64),
                     good.replace(event,earlier),
                     good.replace(str(len(body))+'\n','0\n'),good+'3\t0\tdebugger_form_body_refused\t1\n',
                     'broken\n']:
            with self.subTest(text=text):
                (host/'receipts.tsv').write_text(text)
                with self.assertRaises(AssertionError):VERIFY['form_receipts'](host,self.root/'form-result')

    def test_missing_extra_foreign_unknown_and_malformed_resource_receipts_refuse(self):
        host=self.root/'host';host.mkdir()
        for text in ['', '1\t0\tdebugger_headers_held\t0\n',
                     '1\t0\tdebugger_style_a\t0\n2\t0\tdebugger_style_b\t0\n',
                     '1\t1\tdebugger_style_a\t0\n', '1\t0\tdebugger_style_c\t0\n',
                     '1\t0\tdebugger_style_a\t1\n', 'broken\n']:
            with self.subTest(text=text):
                (host/'receipts.tsv').write_text(text)
                with self.assertRaises(AssertionError):
                    VERIFY['resource_receipts'](host,self.root/'resource-result')

    def test_capacity_receipts_require_positive_original_body_and_no_unexpected_path(self):
        host=self.root/'host';host.mkdir()
        prefix='1\t0\tincoming_leases_ready\t1\n2\t0\tdebugger_headers_held\t0\n3\t0\tdebugger_body_written\t130\n4\t0\tdebugger_release\t0\n'
        (host/'receipts.tsv').write_text(prefix+'5\t0\tstream_refused\t0\n6\t0\tdebugger_favicon\t0\n')
        result=VERIFY['capacity_receipts'](host,self.root/'capacity-result')
        self.assertEqual('OWNED_HOST_POSITIVE_PREFIX_NO_UNEXPECTED_PATH_RECEIPT_ONLY',result['status'])
        self.assertIn('Absence alone is not no-send proof',result['scope'])

    def test_capacity_empty_missing_duplicate_foreign_body_and_unexpected_path_receipts_refuse(self):
        host=self.root/'host';host.mkdir()
        rows=['1\t0\tincoming_leases_ready\t1\n','2\t0\tdebugger_headers_held\t0\n',
              '3\t0\tdebugger_body_written\t130\n','4\t0\tdebugger_release\t0\n'];prefix=''.join(rows)
        invalid=['',prefix+rows[1],prefix.replace('\t0\t','\t1\t'),prefix.replace('\t130\n','\t131\n'),
                 prefix+'5\t0\tother_path\t0\n',prefix+'5\t0\tdebugger_capacity_path\t0\n',
                 prefix+'5\t1\tdebugger_favicon\t0\n',prefix+'5\t0\tdebugger_favicon\t1\n',prefix+'broken\n']
        invalid+=[''.join(row for index,row in enumerate(rows) if index!=missing) for missing in range(4)]
        for text in invalid:
            with self.subTest(text=text):
                (host/'receipts.tsv').write_text(text)
                with self.assertRaises(AssertionError):VERIFY['capacity_receipts'](host,self.root/'capacity-result')


if __name__ == '__main__':
    unittest.main()
