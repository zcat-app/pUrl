#!/usr/bin/env python3
"""Real runner option refusals and exact XML gate, without a build or emulator."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET

RUNNER = Path(__file__).resolve().parents[1] / 'test-local.sh'
CASES = {
    'component': ('crypto.crab.app.purl.dnsvpn.DnsVpnDeviceTest', 'resolverAndDirectHintsHaveTunAndOutsideControls'),
    'guard-loss': ('crypto.crab.app.purl.dnsvpn.DnsVpnGuardLossDeviceTest', 'originalRendererHintsAcrossOriginalTunLossNeedOutsideEvidence'),
}


class ProfileTest(unittest.TestCase):
    def command(self, case, sdk='36', mode='--dns-vpn'):
        env = {k: v for k, v in os.environ.items() if not k.startswith(('PURL_', 'ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.'))}
        env.update(ANDROID_HOME='/unavailable-diagnostic-sdk', PURL_TEST_JAVA_HOME='/unavailable-diagnostic-jdk',
                   PURL_DNS_VPN_EXPECTED_SDK=sdk)
        if case is not None: env['PURL_DNS_VPN_CASE'] = case
        return subprocess.run(['bash', str(RUNNER), mode], env=env, capture_output=True, text=True, timeout=5)

    def test_invalid_selectors_refuse_before_sdk_or_work(self):
        for case, sdk, mode, reason in (
            ('', '36', '--dns-vpn', 'must be component or guard-loss'),
            ('unknown', '36', '--dns-vpn', 'must be component or guard-loss'),
            ('guard-loss', '30', '--dns-vpn', 'positive-hint SDK36'),
            ('guard-loss', '36', '--full', 'requires --dns-vpn'),
            ('component', '36', '--check', 'requires --dns-vpn'),
        ):
            with self.subTest(case=case, sdk=sdk, mode=mode):
                result = self.command(case, sdk, mode)
                self.assertNotEqual(0, result.returncode)
                self.assertIn(reason, result.stderr)

    def test_default_and_selected_cases_reach_sdk_preflight_without_starting_work(self):
        for case in (None, 'component', 'guard-loss'):
            with self.subTest(case=case):
                result = self.command(case)
                self.assertNotEqual(0, result.returncode)
                self.assertIn('Configure ANDROID_HOME', result.stderr)
                self.assertNotIn('Logs: ', result.stdout)

    def gate(self, selected, cases, skipped=False, stale=False):
        source = RUNNER.read_text()
        marker = 'python3 - "$module/build/outputs/androidTest-results/connected/${variant,,}"'
        self.assertEqual(1, source.count(marker))
        program = source.split(marker, 1)[1].split("<<'PY'\n", 1)[1].split('\nPY\n', 1)[0]
        with tempfile.TemporaryDirectory() as directory:
            suite = ET.Element('testsuite', tests=str(len(cases)), failures='0', errors='0', skipped='1' if skipped else '0')
            for kind in cases:
                name, method = CASES[kind]
                case = ET.SubElement(suite, 'testcase', classname=name, name=method)
                if skipped: ET.SubElement(case, 'skipped')
            path = Path(directory) / 'TEST-case.xml'; ET.ElementTree(suite).write(path)
            if stale: os.utime(path, ns=(1, 1))
            return subprocess.run([sys.executable, '-c', program, directory, '--dns-vpn', '2' if stale else '0', '', selected],
                                  capture_output=True, text=True, timeout=5)

    def test_exact_component_and_loss_results_are_distinct(self):
        for selected in CASES:
            with self.subTest(selected=selected):
                result = self.gate(selected, [selected])
                self.assertEqual(0, result.returncode, result.stderr)
                other = 'component' if selected == 'guard-loss' else 'guard-loss'
                self.assertNotEqual(0, self.gate(selected, [other]).returncode)

    def test_missing_extra_skipped_stale_or_unknown_case_never_pass(self):
        for selected, cases, skipped, stale in (
            ('guard-loss', [], False, False), ('guard-loss', ['guard-loss', 'component'], False, False),
            ('guard-loss', ['guard-loss'], True, False), ('guard-loss', ['guard-loss'], False, True),
            ('unknown', ['component'], False, False),
        ):
            with self.subTest(selected=selected, cases=cases, skipped=skipped, stale=stale):
                self.assertNotEqual(0, self.gate(selected, cases, skipped, stale).returncode)


if __name__ == '__main__':
    unittest.main()
