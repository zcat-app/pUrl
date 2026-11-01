# BookmarkTransferActivity: reviewed-file promotion (host composition only)

Scope: exact byte-identical promotion of the 16 reviewed files from the isolated tree
(`.scratch/p054-bookmark-transfer-20261024`) into this canonical P054 worktree, plus host composition checks.
Trigger: fresh Opus 5.5 medium cycle-2 review returned PASS / TARGET MET in both skins (reports `bookmark-transfer-01/02-opus.md`, verbatim).
No design change, no source edit, no Git mutation. This accepts the composed **host source only**, not runtime, final Astra or Git integration.

## What was done
- Manifest `.scratch/P-054-layout-rounds/bookmark-transfer-reviewed-promotion-manifest.json`: all 16 source hashes (= reviewed) and all 16 target-before hashes (11 absent as required, 5 matching the recorded baselines) verified BEFORE any copy; no drift. Then the 16 files were copied; every target-after hash equals the reviewed hash and, rechecked after validation, still does. Table: `.scratch/P-054-layout-rounds/bookmark-transfer-reviewed-promotion/hashes.tsv` (source reviewed / target before / target after).
- The isolated tree was not copied; accepted Editor/Saved source and the approved SPEC were not touched.
- Docs: `bookmark-transfer-01-opus.md` and `-02-opus.md` were already present and byte-identical to the isolated copies (left as is); `bookmark-transfer-01-sonnet.md` and `-02-sonnet.md` were absent and copied verbatim. The historical handoff is not reworded.

## Commands (from this cwd, via `.scratch/P-054-layout-rounds/parallel-host-gradle.sh`)
- `-PpurlAppearanceHost=true :app:testDebugUnitTest --tests '*ActualBookmarkTransferHostTest' --tests '*ActualEditorHostTest' --tests '*ActualEditorFalsificationHostTest' --tests '*ActualSavedPopulatedHostTest'` → BUILD SUCCESSFUL (`test.log`). Counts from the result XMLs (copied alongside): BookmarkTransfer 16, EditorFalsification 6, Editor 10, SavedPopulated 10 = **42 tests, 0 failures, 0 errors, 0 skipped** (expected 16+10+6+10).
- `:app:assembleDebug` → BUILD SUCCESSFUL (`assemble.log`).
- `:app:lintDebug` → BUILD SUCCESSFUL (`lint.log`, `lint-results-debug.txt`); warnings only, none newly investigated here.
- All evidence in `.scratch/P-054-layout-rounds/bookmark-transfer-reviewed-promotion/`. No failure occurred, so none is hidden.

## Accepted non-blocking note
Font note from the review: the actual exact-ms line scales 0.7225 (0.85 × 0.85 relative spans). Recorded as accepted and non-blocking; not changed.

## Limits
Host (Robolectric) only. `BookmarkTransferDeviceTest.java` is unchanged from the cycle-1 host compile; no instrumentation, test-APK, full JVM, release or cross-Activity render batch was run; no emulator/phone/ADB. Device Realm, SAF, TalkBack speech (live-region announcement), IME/insets/secure window and real fonts remain unverified; presentation fixtures use synthetic Session fields.
