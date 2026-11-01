# Sharing servers (SharingServersActivity): handoff 04 (Sonnet 5.5, medium), cycle 4 of 4

Scope: the whole Activity, B Clear and E Zorro. Host only: no emulator, phone, ADB, install, instrumentation, native or network probe, no agents, no Git or promotion. No SPEC change. No score and no PASS claim.
Paths are relative to `.scratch/p054-sharing-servers-20261024`. Evidence: `.scratch/P-054-sharing-servers/cycle4/`.

## 1. Findings and fixes

**R1: confirmed and fixed.** A valid 56-character v3 onion label or 63-character DNS label is one legal piece. Cycle 3 offered it as one unbreakable `ReplacementSpan` whatever the width. It ran past the box and was clipped.
- Failing on the exact cycle-3 sources (`logs/cycle3-source-before-fix-result.xml`): effective-address lines of 2016 px, 1824 px and 2048 px in a 512 px box (compact 320x480 at 200%), and 1134 px, 1026 px and 1152 px in a 694 px box (phone).
- Fix, in `AddressWrap` and the new `AddressTextView`:
  - The view re-fits its pieces to the width it is given, in `onMeasure`.
  - A piece that fits stays one span, exactly the cycle-3 piece. Lines where every piece fits are identical to cycle 3: 7881 of 7881 widths in the final sweep.
  - A piece, or an ASCII token with no break point such as a long IPv6 literal, that does not fit is cut into consecutive chunks that each fit. A separator stays with the letters before it, so no line starts with `.`, `:` or `-` on purpose.
  - Nothing is shrunk, hidden or ellipsized. The text is never edited. The view only changes spans, and only when the set of fitting pieces changes. Selection and text identity survive a re-measure at the same pieces.
  - The view disables hyphenation, so the platform cannot draw a hyphen that is not in the address. The accessibility role stays `TextView`.
- My first fallback left the oversize piece to the platform's emergency breaker. That was wrong: at a two-glyph box in HIGH_QUALITY it overfilled lines by 2.6 px (a 100.6 px line in a 98 px box). Chunking removed it. The overshoot is 0.0 px at every width from one glyph up. The failed runs are kept in `logs/run*-width.log`.
- Names has its own text-span fix. I did not copy it.

**R2: confirmed and fixed.** The original app attributes were absent from both layouts. I read the original `app/src/main/res/layout/sharing_servers_activity.xml` field by field.
- Mailbox: `maxLength` 2050, `minLines` 2, `maxLines` 4, `flagNoExtractUi`, `saveEnabled=false`.
- Host: the same, with `maxLength` 257.
- Port: `maxLength` 2050, `flagNoExtractUi`, `saveEnabled=false`. It has no `minLines` or `maxLines` in the original, so I added none.
- Clear: the attributes are on the `TextInputEditText`. Zorro: on the `EditText`. There is no other layout variant (checked `layout*`).
- The original port `inputType` was `textNoSuggestions`. I did not restore it. The Activity sets `setRawInputType(NUMBER)` for the port, as the original Activity does, so it is overridden either way. I changed no code there.
- `SharingServersDeviceTest` is unchanged this cycle. It compiles (the changed-AndroidTest compile passes), and it now agrees with the layouts (pastes ≤ LIMIT+2).

**Genuine incompatibility to decide, not hidden:** `minLines=2` (the original app) against the design frames (single-line boxes).
- I restored the app value as ordered.
- In Clear and Zorro the Mailbox and Host boxes are now two lines tall with top-aligned text. Compare `official/clear-light-en-phone.png` with cycle 3 and with `option-b-clear-cards/png/round-6/sharing_servers__phone-light.png`. In Zorro the mailbox URL wraps inside its box (`.../v1` on line 2).
- Satisfying both is not possible without a new rule, for example two lines only on focus. I added none.

**Chunk-granular selection (cycle-3 N10): not removable, only narrowed.**
- A replacement run is hit-tested as one unit by the platform. A touch inside a piece snaps to that piece's edge: 88 of 139 official characters and 209 of 267 effective characters at compact 200% (`metrics.txt`).
- Without editing the text or using API 33+ line-break APIs (minSdk 30), per-character hit-testing and custom break points cannot both be had.
- What stays exact: every external byte path, whole-text and partial selection offsets, Copy, Share, process-text text, accessibility text and selection (also checked on the fallback chunks of the long onion). Highlight and cursor positions are exact on the host. Touch-handle placement inside a piece is not.
- I did not weaken the piece rule to improve it. API 30 behaviour is unverified.

**Reassessed, unchanged:**
- F1 stays withdrawn (`save()` recomputes the mode).
- N9, N1, N3, N4 are covered by the unchanged tests, which pass.
- N11 (Russian words broken without a hyphen at 320x480 at 200%): not changed. Enabling hyphenation would change the English typography that matches the design frames.
- N5, N6, N12: still unverifiable on the host.

## 2. Tests (before-failing proof)

On the exact cycle-3 sources (cycle-4 tests kept, new view class absent), all 5 of these fail (`logs/cycle3-source-before-fix.log`, `...-result.xml`: 5 tests, 5 failures):

| Test | Cycle-3 result |
| --- | --- |
| `validLongOnionAndDnsLabelAddressesAreNeverClippedInAnyProfileOrSkin` | fails on the frame |
| `validLongAddressesInZorroSavedCompositionAreNeverClipped` | `LINE-WIDER-THAN-VIEW` 1134 > 694 |
| `longAddressFallbackKeepsCanonicalBytesAndPartialSelection` | 2016 > 512 |
| `fieldsKeepTheOriginalLimitsExtractUiSaveStateAndLineCounts` | `one length filter expected:<1> but was:<0>` |
| `pastedOversizeTextIsBoundedAndStillRefusedInBothSkins` | `clipped to the bound (2072)` |

Nothing below the widest piece is exempted any more.
- `AddressWrapWidthHostTest.everyWidth...` sweeps every width from one widest glyph (2 px steps up to three glyph widths, then 19 px) up to the whole text. It covers 2 faces, 3 break strategies, 2 sizes and 9 strings including 56-character onion and 63-character label cases. Final run: 14,550 frames, 6,669 of them narrower than the widest legal piece.
- Per frame it asserts: canonical text, no line wider than the box (0.01 px), no ellipsis, no lost characters, no ink more than 3 px beyond the box, and no rule violation.
- The only stated exemption: a line may begin inside a legal piece that is itself wider than the box.
- Where every piece fits, the lines equal the cycle-3 every-piece lines (7881 of 7881). The cycle-3 control clips in 2,058 sampled frames, so the checker can fail.
- Real-Activity frames: every address view of every scene now also runs `clipped` and `inkBeyond`. The long-pair tests cover 4 locales x phone, 200%, compact 320x480 at 200% and wide, both skins; Zorro saved in light and dark for en and ru.
- R2 tests: the length filters (2050, 257, 2050), `NO_EXTRACT_UI`, `isSaveEnabled()==false` plus nothing written to hierarchy state (with a positive control), min/max lines, a real paste command for each field, validation refusal with Save locked, and `setText` capped at 257.

## 3. Checks (frozen source, `final-sha256.txt`, 15 of 15 verified OK after all runs)

All via `parallel-host-gradle.sh` (offline, 1 worker, 2 GiB, flock, Test task 6 min).

| Check | Result | Log |
| --- | --- | --- |
| `:app:assembleDebug` | OK | `logs/assemble.log` |
| `:app:lintDebug` | OK. 974 warnings in the app; 17 touch this unit, all layout-structure/style warnings; none name `AddressTextView` or `AddressWrap` | `logs/lint.log` |
| `:app:compileDebugAndroidTestJavaWithJavac` | OK (no AndroidTest source changed this cycle) | `logs/compile-androidtest.log` |
| `ActualSharingServersHostTest` (full class) | 27 tests, 27 unique methods, 0 failures, 0 skipped | `logs/final-activity-result.xml` |
| `AddressWrapWidthHostTest` | 4 tests, 4 unique methods, 0 failures | `logs/final-width-result.xml` |

Total 31 unique methods.
- Earlier intermediate failures are kept (`run1`..`run10`).
- The first final width run failed on my own accessibility test (a null node class name on a detached view). I changed it to `getAccessibilityClassName()` and re-hashed. That run's XML was overwritten by the rerun; its log is `logs/final-width-attempt1-a11y-test-defect.log`.
- Not run: instrumentation, device tests, full JVM suite, release, any emulator or device.

## 4. Whole-source manifest against the original baseline

Baseline: `ea1038b` plus the canonical working tree. `manifest-vs-original.txt` lists status and hash per file. Deleted files: none.

| Status | Files |
| --- | --- |
| Changed | `SharingServersActivity.java`, `sharing_servers_activity.xml`, `SharingServersDeviceTest.java`, `SharingServersSaveLifetimeDeviceTest.java` (the two device tests were adapted in cycles 1–3, not in cycle 4) |
| New | `AddressWrap.java`, `AddressTextView.java`, `e_sharing_servers_activity.xml`, `b_bg_choice_card.xml`, `e_bg_field.xml`, `sharing_design_strings.xml` x4 locales, `ActualSharingServersHostTest.java`, `AddressWrapWidthHostTest.java` |

- Cycle-4 patch against the frozen cycle-3 snapshot (`before/`): `cycle4.patch`, 815 lines, sha256 `62abc31243080637cfcbae9c44bca7ba2158cc0088ca8b2c61af90ef74ae26b9`. It was generated from the frozen files, and `final-sha256.txt` verified 15 of 15 afterwards.
- It covers `SharingServersActivity`, `AddressWrap`, new `AddressTextView`, both layouts, `ActualSharingServersHostTest` and new `AddressWrapWidthHostTest`. Every other file is byte-identical to cycle 3.

## 5. Images opened, and gaps

Frames are in `renders/actual-sharing-renders/`. In `custom/` and `saved/`, the en and ru frames are overwritten by the long-address tests (same scene name); I judged them as the long-address frames.

Opened:

| Frame | Original compared |
| --- | --- |
| `official/clear-light-en-phone` | B round-6 `sharing_servers__phone-light`, and the cycle-3 frame |
| `official/zorro-light-en-phone` | E round-6-light `sharing_servers__phone-light` |
| `custom/clear-light-en-compact320x480-font200-full` (long values) | no original; downscaled to 112x2000, so only order and reachability can be judged |
| `saved/zorro-light-en-phone` (long values) | no original; all letters visible and wrapped inside their boxes |

Not opened: dark, cs, es and ru frames; the pending, load_failed, save_failed and errors frames; the font200 and wide frames of this cycle. That is 1 of 4 locales and 1 of 4 profiles compared against the originals. All locales and profiles were machine-checked by the sweeps and frame checks (0 `VIOLATIONS` in `metrics.txt`; 32 long-address lines). There are no dialogs, menus or toasts in this Activity or in the originals.

Limits: host Robolectric SDK 36 only. Nothing verifies API 30 text layout, real fonts, IME or the extract editor, TalkBack speech, selection handles on a device, the process-text menu (only the selected text is read), or insets. Hint glyphs (`clearHintsAreDrawnWholeExpandedAndCollapsed`) and 48 dp targets pass in the unchanged class; I did not look at them in images. The 3 px ink overhang slack is a judgement, stated in the test.

## 6. Brief correction check

I re-read the patch against the findings. R1: fix, fallback and tests agree, and the platform-breaker mistake was caught and replaced. R2: fields and values match the original, and the original port `inputType` was not copied blindly. Preserved: canonical text and every external byte path, B official literal/selectable addresses and CollectionInfo, Zorro's saved composition and Edit, radio/card centring, load-failure, pending, save and refusal states, validation and store (untouched). The visual cost of restoring `minLines=2` is reported above for your decision.
