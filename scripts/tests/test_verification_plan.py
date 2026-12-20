from pathlib import Path
import sys
import tempfile
import unittest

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

    def test_broken_reference(self):
        with tempfile.TemporaryDirectory() as tmp:
            page = Path(tmp)/'guide.md'
            page.write_text('[go](#missing)')
            with self.assertRaises(ValueError):
                guide.check_links(page)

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
