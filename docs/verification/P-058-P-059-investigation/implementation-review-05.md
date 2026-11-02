# Focused re-review: mapping content boundary and native input falsifiers

**Verdict: BLOCKED.** No additional concrete code-rework finding was established in the reviewed delta. The Names change addresses the measured decorative-padding defect without removing the requirement to reach actual data. The I2P assertion correction is supported by measured glyph geometry. Required runtime validation remains incomplete; the latest API30 run is a failure, not a passing Names result.

## Identity and scope

- Reviewer: `/root/p058_p059_fix_review`, continuing the independent Astra/high review.
- Base: `9e708f1e149b233f07c72d10abd1e300376e96c0`.
- Saved diff SHA-256: `c8a2afdb0703659bba4a7452930c63db030efa5e5b21b6278e1a95ac7348c9a4`.
- Explicit new-file hashes: `ViewerStateBar.java` = `7343793aae44643ef9640e79adee92984a796ddc6a8d27847b79a3eea5c63c9f`; `I2pPresentationDeviceTest.java` = `d927d46846f852e49c327cdf9651b4ff6c438a5b412096bf6537fac207f861ee`.
- Saved/live identities and diff whitespace checked. Scope was the delta since review04 and surrounding guards, layouts and tests. No build, ADB/device action, source edit or Git mutation was performed. Only this report was written.

## Code and test disposition

`I2pNamesActivity.java:552–567` now measures the one mapping child and excludes its trailing root padding. Both review containers are rebuilt with one entry well (or the existing None/Removed TextView). The vertical well ends with the full provenance value or explicit empty-source marker; there is no trailing value outside the measured boundary. The new calculation therefore removes decoration while retaining the last actual value. The zero-height and exact-candidate/pending-position guards remain; the existing one-pixel comparison tolerance is unchanged. This does not grant write authority or change confirmation data.

The original API30 keyboard evidence supports an application defect: focused window, provenance caret at 424/424, viewport bottom456 and mapping bottom468, with12dp trailing well padding. Reaching the last data left the old gate closed. This was not established merely by unsuccessful key presses. The host `mapping-padding-control` also fails at the exact content end. Its replacement regression independently measures the final child: data three pixels below the viewport remains gated, while the exact data end unlocks, across empty/full provenance and font1/2. `mapping-content-boundary-final` passes its four selected methods, including candidate/navigation, accessibility-heading and touch/edge regressions.

The two review-entry XML files make the existing empty-source marker keyboard-focusable. It remains nonselectable and nonclickable; its text, visibility condition and data meaning are unchanged. This supplies a reachable endpoint for ordinary keyboard traversal without introducing a new action.

The native test uses real Ctrl+End and Tab events from the review heading, with focus/caret/viewport traces. It does not set the reading flag or programmatically advance the review selection. Font2 exercises the empty marker; font1 retains the long source note. The positive IME-open precondition before initial Replace and heading/focus/IME-hidden postcondition remain intact, so review03's V2 source correction remains resolved.

`I2pPresentationDeviceTest.java:272–291` measures the first sentence's painted bounds against the viewport using its actual layout baselines and TextView paint. The current reason is plain uniform text, so this is an appropriate visibility assertion. The supplied falsifier measured a line-box bottom449 against viewport447 but actual baseline430 plus ink bottom1 =431: visible glyphs were16px inside. The changed assertion uses no fixed tolerance and does not conceal a product-layout modification. The I2P method passes in `native-30-paging-ink-final`, `native-30-keyboard-geometry`, and the latest mapping-content run; each run's separate Names failure must remain visible.

## Runtime status and required checks

During review, `native-30-mapping-content-final/result.json` completed with exit1. Its JUnit XML records I2P presentation PASS and Names FAIL: **“Cancelled review owner is ready” at native-test line127**. The log includes Zorro/font1 keyboard traversal progressing beyond the previous gate failure. This is useful partial evidence, not completion of the Names method or all font/input cells. The later cancellation failure's cause is not established by the reviewed packet; no speculative production defect is assigned to it. Preserve and resolve that failure, then obtain the final passing source-matched API30/API36 native results.

V1 also retains the final installed-TalkBack retry on the selected Nokia/API34 in both skins, including the previously failed review-entry usability path. Earlier ordinary-touch walks, helper-preclosed-IME runs and invalid-skin attempts retain their recorded qualifications. Actual API30/API36 native keyboard/accessibility/IME checks plus the selected-phone installed-TalkBack evidence cover the agreed scope when completed; no Cartesian emulator TalkBack campaign is added. C01 remains deferred. This focused assessment does not authorize approval or integration while those gates remain open.
