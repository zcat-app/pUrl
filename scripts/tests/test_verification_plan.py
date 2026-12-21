from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import verification_plan as selector
import check_transfer_guide as guide


class PlanTest(unittest.TestCase):
    def test_activation_finds_indirect_callers(self):
        plan = selector.plan(['app/src/main/java/crypto/crab/app/purl/model/ArchiveLimits.java'], [])
        self.assertEqual([], plan['missing'])
        names = {Path(p).stem for p in plan['tests']}
        for name in ('SettingsFidelityHostTest','SettingsCycle3HostTest','SettingsReviewRegressionHostTest',
                     'OwnedContentServiceRecoveryTest','OwnedLiveDeadlineTest','LiveDeliveryDeviceTest'):
            self.assertIn(name, names)
        self.assertIn('ArchiveStorageFixture', {Path(p).stem for p in plan['inspect_fixtures']})
        self.assertTrue(plan['check_transfer_guide'])

    def test_unknown_changes_remain_visible(self):
        plan = selector.plan(['unknown.java', *guide.GUIDES], [])
        self.assertEqual(['unknown.java'], plan['unmapped_paths'])
        self.assertFalse(plan['tests'])
        self.assertTrue(plan['check_transfer_guide'])

    def test_control_callers_include_indirect_test_sources(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(selector, 'ROOT', Path(tmp)):
            for name, text in {
                    'main/App.java': 'R.id.reload',
                    'androidTest/Helper.java': 'R.id.reload_extra',
                    'settingsHostTest/Limit.kt': 'targetId("reload")',
                    'isolated/Fixture.xml': '@id/reload',
                    'androidTest/Screen.java': 'R.id.reload, R.id.reload'}.items():
                path = Path(tmp)/'app/src'/name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text('\n' + text)
            self.assertEqual({'reload': ['app/src/androidTest/Screen.java:2',
                                         'app/src/isolated/Fixture.xml:2',
                                         'app/src/settingsHostTest/Limit.kt:2'], 'missing': []},
                             selector.control_callers(['reload', 'missing']))

    def test_broken_reference(self):
        with tempfile.TemporaryDirectory() as tmp:
            page = Path(tmp)/'guide.md'
            page.write_text('[go](#missing)')
            with self.assertRaises(ValueError):
                guide.check_links(page)

    def test_fenced_examples_are_neither_links_nor_targets(self):
        with tempfile.TemporaryDirectory() as tmp:
            page = Path(tmp) / 'guide.md'
            target = Path(tmp) / 'other.md'
            for marker in ('`', '~'):
                with self.subTest(marker=marker):
                    example = (f'  {marker * 4}markdown\n[demo](missing.md)\n'
                               f'{marker * 3}\n# Example\n  {marker * 5}  \n# Real\n')
                    target.write_text(example)
                    page.write_text(example + '[good](other.md#real)\n')
                    guide.check_links(page)
                    for ref in ('#example', 'other.md#example'):
                        page.write_text(example + f'[bad]({ref})\n')
                        with self.assertRaises(ValueError):
                            guide.check_links(page)

    def test_fence_requires_matching_close(self):
        self.assertEqual('before', guide.prose('before\n~~~\n```\n# Hidden'))
        self.assertEqual('after', guide.prose('```\n``` text\n# Hidden\n```\nafter'))

    def test_recovery_names_match_each_locale(self):
        for locale in ('', '-cs', '-es', '-ru'):
            strings = guide.labels(locale)
            guide.check_recovery(strings)
            for key in ('live_file_limit_error', 'size_send_repair'):
                with self.subTest(locale=locale, key=key), self.assertRaises(ValueError):
                    guide.check_recovery({**strings, key: 'Obsolete name'})

    def test_real_guide_and_bad_variants(self):
        summary, detail = [(guide.ROOT / path).read_text() for path in guide.GUIDES]
        strings = guide.labels()
        guide.check_flow(summary, detail, strings)
        for old, new in [('Library → Send a file','Library → Send live'), ('Review connection','Review setup'),
                         ('Save a copy…','Save'), ('Transfer acknowledged','Transport acknowledged')]:
            with self.subTest(old=old), self.assertRaises(ValueError):
                guide.check_flow(summary,detail.replace(old,new,1),strings)
        with self.assertRaises(ValueError):
            guide.check_flow(summary+'07-library-clear.png',detail,strings)


if __name__ == '__main__':
    unittest.main()
