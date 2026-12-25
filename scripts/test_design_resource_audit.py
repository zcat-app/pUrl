"""Mutation checks against temporary copies of the audited source XML."""
from pathlib import Path
import runpy
import shutil
import tempfile
import unittest

SCRIPT = Path(__file__).with_name("design-resource-audit.py")
PROJECT = SCRIPT.resolve().parents[1]
audit = runpy.run_path(str(SCRIPT))["audit"]


class ResourceAuditTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.res = self.root / "app/src/main/res"
        for path in (PROJECT / "app/src/main/res").glob("*/*.xml"):
            target = self.res / path.parent.name / path.name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, target)

    def report(self):
        return audit(self.root, PROJECT / "docs/design/contracts.json")

    def test_current(self):
        self.assertEqual(self.report()["counts"], {"PASS": 29})

    def test_night_layout_alias(self):
        (self.res / "values-night/alias.xml").write_text(
            '<resources><item type="layout" name="e_guide_page_clean">'
            '@layout/e_guide_page_routes</item></resources>')
        self.assertEqual(self.report()["counts"], {"PASS": 18, "GAP": 11})

    def test_night_selector(self):
        (self.res / "color-night").mkdir()
        (self.res / "color-night/test_fill.xml").write_text(
            '<selector xmlns:android="http://schemas.android.com/apk/res/android">'
            '<item android:color="#FFFFFF"/></selector>')
        (self.res / "values/test.xml").write_text(
            '<resources><color name="test_fill">#E4E2DF</color></resources>')
        path = self.res / "values-night/e_speech_colors.xml"
        path.write_text(path.read_text().replace("#E4E2DF", "@color/test_fill"))
        self.assertEqual(self.report()["counts"], {"PASS": 20, "GAP": 9})

    def test_night_paint_overrides(self):
        source = self.res / "layout/e_guide_page_clean.xml"
        night = self.res / "layout-night" / source.name
        night.parent.mkdir(exist_ok=True)
        for tag in ("TextView", "ImageView"):
            for attr in ("backgroundTint", "foreground"):
                with self.subTest(tag=tag, attr=attr):
                    night.write_text(source.read_text().replace(
                        f"<{tag}", f'<{tag} android:{attr}="#000000"', 1))
                    self.assertGreater(self.report()["counts"]["GAP"], 0)

    def test_unknown_vectors(self):
        path = self.res / "drawable/e_guide_neutral_spot.xml"
        original = path.read_text()
        for old, new in [
            ("<vector ", '<vector android:alpha="0" '),
            ("<path ", '<path android:fillAlpha="0" '),
            ("</vector>", '<group><path android:pathData="M0,0 L120,120"/></group></vector>'),
            ("</vector>", "<clip-path/></vector>"),
            ("120dp", "60dp"),
        ]:
            with self.subTest(new=new):
                path.write_text(original.replace(old, new, 1))
                self.assertEqual(self.report()["counts"], {"PASS": 21, "GAP": 8})

    def test_extra_speech_shape(self):
        path = self.res / "drawable/e_i2p_neutral_bubble.xml"
        path.write_text(path.read_text().replace("</shape>", "<gradient/></shape>", 1))
        self.assertEqual(self.report()["counts"], {"PASS": 21, "GAP": 8})

    def test_guide_exception_overrides_neutral_speech_ink(self):
        import json
        contracts_copy = self.root / "docs/design/contracts.json"
        contracts_copy.parent.mkdir(parents=True, exist_ok=True)
        data = json.loads((PROJECT / "docs/design/contracts.json").read_text())
        for doc in data["principles"]:
            dest = self.root / doc
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(PROJECT / doc, dest)
        data["exceptions"].append({
            "id": "exc.guide.ink",
            "overrides": "zorro.dark.neutral_speech",
            "role": "neutral_speech",
            "scope": {"skin": "zorro", "mode": "dark", "screen": "guide"},
            "field": "reference",
            "dimension": "theme",
            "rationale": "Test Guide-scoped exception precedence in XML audit",
            "authority": "docs/design/ui-design-rules.md#zorro-dark-speech-bubbles",
            "status": "approved",
            "verification": "measured",
            "evaluator": "paint",
            "expect": {"ink": "#FFFFFF"}
        })
        contracts_copy.write_text(json.dumps(data))
        report = audit(self.root, contracts_copy)
        self.assertEqual(report["counts"], {"PASS": 27, "FAIL": 2})


if __name__ == "__main__":
    unittest.main()
