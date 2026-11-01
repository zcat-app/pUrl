# Home (MainActivity) — screen handoff 03 (Sonnet 5.5, medium), cycle 3 of max 3 (FINAL)

Scope: `MainActivity` plus everything it composes or opens: B Clear and E Zorro Home (phone, wide), the Clear header overflow,
field, Paste, tips fold, tiles, and the shared Clear rail/bar that Home shows. Host-only, offline, one worker, 2 GiB, shared lock.
No Git mutation, SPEC change, device/ADB/emulator, agent/reviewer, self-score or promotion. Evidence: `.scratch/P-054-home/cycle3/`.
This file contains no verdict. It answers `home-02-opus.md` (BL1, N-a..N-j); the cycle 2 reports are untouched.

## 1. Pre-code analysis (brief)

| Finding | Cause (traced) | Decision |
| --- | --- | --- |
| BL1 wide rail clips | `AppearanceActivity.compactDestination` only reduced padding on wide screens; `b_part_rail_clean` is a fixed 96dp column. At 200% "Сохранённое" needs ~165dp. The test filed it as notes (`sharedRail`). | **Shared fix** (Home-scoped code cannot reach the rail the shared binder builds): one group pass `adaptDestinations`. The wide rail grows to the widest MEASURED whole label, capped at 30% of the screen; only if that cannot hold does it keep just the selected label (named icons otherwise). Exemption removed from the test. |
| N-h English 411@200% | The old estimate divided the bar width by `getChildCount()` (5: four items plus the `Flow` helper) and by the full width, so English "Library" looked too wide and the fallback fired. | The same group pass measures the real row: every label stays when the sum of the items' own widths (72dp minimum each) fits the bar's real width. Only otherwise the named selected-label fallback applies. |
| N-a nested scroll | Global skin dialog layouts wrap the whole sheet in a `ScrollView`; Home added its own, so Cancel was never "pinned". | Home's rows go in a plain column. The sheet's own `ScrollView` is the single scroller (title, rows, Cancel scroll together). The handoff claim is corrected in section 5. |
| N-b | The Library's pre-start screen already owns E's joined Send\|Receive control; its Send segment runs `leaveLive()` then the existing kept-item chooser (the design's `send_receive` screen is that screen). | **Verified, then removed** the Home choice dialog, the `SEND_KEPT` extra/`sendEntry`, four strings and the ARCHITECTURE text. Zorro tile = one direct `RECEIVE_LIVE` entry (Clear's way row unchanged). |
| N-c | `receiveEntry` stayed armed until the first idle LIBRARY state. | Consumed at the first non-busy result whatever state it is; only an idle LIBRARY opens Receive; still fresh-launch only (`state==null`). `sendEntry` is gone with N-b. |
| N-d/e | Rows added 24dp inside the panel padding; es used usted; ru About was "О сайте". | Rows have 0 horizontal padding. New es strings use tú. New Home-scoped `home_about` ×4. The dialog strings that carried lower-case destinations were deleted with the dialog. |
| N-f/g | androidTest used `private_library` only; `bottomObstruction` returned 0. | Skin-aware entry helper; real overlap measurement plus assertion. |

Alternatives rejected: widening the rail unconditionally (changes normal-size rails on every Clear screen); icon-only rail always (loses
labels where they fit); keeping the Home dialog (extra step, duplicated choice, relied on a wrong premise); a Home-only rail hack (other
screens keep clipping, and Home's own binder runs the shared code).

## 2. Exact files (patch: `cycle3/cycle3.patch`; exact predecessors: `cycle3/before/files/`)

Production: `ui/AppearanceActivity.java` (shared; `compactDestination` replaced by `adaptDestinations` + 4 small helpers),
`ui/MainActivity.java` (tile direct, overflow dialog rewritten, `showChoices`/`openSendChooser`/`showSendOrReceive` removed),
`ui/web/PrivateLibraryActivity.java` (`SEND_KEPT`/`sendEntry` removed; now identical to the pre-cycle-2 file except the N-c consume line),
`res/layout{,-w600dp}/e_main_activity.xml` (About row text `home_about`), `res/values{,-cs,-es,-ru}/b_home_strings.xml`
(−4 strings, +`home_about`; es register). Docs: `docs/ARCHITECTURE.md` (Live sharing paragraph). Tests: `ActualHomeHostTest` (reworked),
new `web/ActualHomeLibraryEntryHostTest`; androidTest `PrivateLibraryDeviceTest` (compile only).
Unchanged this cycle: `values-cs/strings.xml` (Czech "Ukončit" kept for the shared string), `layout/main_activity.xml`,
`layout-w600dp/main_activity.xml`, SPEC, dialog layouts, rail/bar part layouts, `b_styles.xml`, `ScreenCapturePolicy`
(hashes in `guarded-unchanged-inputs.json`, all equal to the Home baseline).
Before hashes: `before/frozen-hashes-cycle2-final.txt` + `before/PROVENANCE.txt` (14 files). Manifest vs `home-baseline-manifest.json`:
`home-cycle3-diff-from-baseline.json` (changed/new/deleted lists; 0 deleted; new files include the cycle 1/2 docs and the two host tests).

## 3. Behaviour of the new navigation (source `AppearanceActivity.adaptDestinations`)

* Every destination keeps its localized name as content description and tooltip at ≥130% text; state description unchanged.
* Phone bar: all labels stay when they fit one row; else the selected label stays beside 56dp icon cells (a real `setMinWidth(56dp)`; the
  style's 72dp TextView minimum otherwise decided the cell); else every destination is a named icon.
* Wide rail: ordinary text unchanged (96dp, 4dp side padding). Large text: rail width = widest label, ≤30% of the screen, so all five
  destinations (Settings last) keep whole labels; beyond the cap only the selected label stays.
* Only paints and the configuration are read, not laid-out sizes: no layout feedback loop.

## 4. Evidence (all host; wrapper script; every Gradle call offline, 1 worker, 2 GiB, shared lock; 6-minute Test bound)

| Run | Result | Where |
| --- | --- | --- |
| **run1-before** | New tests vs the cycle 2 source: **9 of 11 fail** for the intended reasons: wide ru/es/cs rail label whole (203>176, 251>176, 185>176), English 411@200% keeps 1 of 4 labels, overflow dialog 144 violations (nested scroll, double indent), Zorro tile opens a dialog, `home_about` missing, Receive entry not consumed. 2 pass: the Library Send-segment path (so the existing flow works) and no replay after recreation. | `run1-before/` |
| run2/run3/run4 | After-batches during development. run4: ru **failed** (the longer ru About broke mid-word at 320@200% in Zorro; changed to "О pURL"); kept as evidence. | `run2-after-batch1`, `run3-…`, `run4-…` (+`renders-INVALID-ru-about-midword`) |
| run5 | Shared `ActualCoreScreensHostTest` **failed** on my first fallback (icon cells are 72dp, not 56dp; the fourth item wrapped at 320dp). Fixed, run6 passed. | `run5-shared-core/`, `run6-…` |
| run7 | The short-window dialog test failed twice for test bugs (clamped the decor, which the host does not forward; then an `idle()` re-measured the dialog and undid the clamp), then passed. | `run7-short-window-debug/` |
| run8 | A second source change (real 56dp icon cells so the selected label shows at 320dp) failed once: ru 320dp genuinely cannot fit (measured), so the test is scoped to that exact cell. | `run8-selected-label-320/` |
| final-v2 | A complete final set, superseded when the 56dp change was made, plus its f5 attempt killed by **my own outer `timeout`** while queued for the lock (invalid). Kept. | `final-v2-SUPERSEDED-before-selected-label-320-source/` |
| **final-v3** | **Same-source, frozen**: sources hash-identical before and after (`frozen-hashes-*`). `ActualHomeHostTest` 31/31 (f1 2 + f2 2 matrices, f3 27 others), `ActualHomeLibraryEntryHostTest` 3/3, shared `ActualCoreScreensHostTest` 1/1, `AppearanceSettingsHostTest` 2/2, `AppearanceChromeHostTest` 1/1, `ActualSavedPopulatedHostTest` 10/10; `assembleDebug`, `lintDebug` (0 errors, 997 warnings; +1 vs cycle 2: `design_send_receive` now reported unused, the same class as the existing Zorro-only `home_clean_link`/`home_zorro_title`), `compileDebugAndroidTestJavaWithJavac` all BUILD SUCCESSFUL. Violation files empty; 416 renders and 48 dialog renders. | `final-v3/` (`summary.txt`, `xml-f*`, logs, `renders/`, `dialogs/`) |

Note: `assembleDebug`/`lintDebug` reused identical-input `compileDebugJavaWithJavac`/`mergeDebugResources` outputs (UP-TO-DATE) from the host
runs that compiled these same sources; the `-PpurlAppearanceHost` flag was not used for them.

One disclosure: while resetting `cycle3/final/` I deleted that folder's contents, which held an intermediate failed log of the first (decor-clamping)
short-window test and an earlier non-final batch. Its failure text was "ru: the window is clamped (669 <= 468)"; the later failures and the pass are kept in `run7-…`.

Meaningful regressions (new or changed): wide-200% rail whole labels/routes/states in 4 locales × 2 modes × 8 profiles (no exemption; `visit()`
clipping checks also run on rail items in the 416-render matrix); English 411@200% keeps all four labels; one-row bar and one-column rail; real
`bottomObstruction` (no pane may be overlapped by navigation); overflow dialog: single scroll container, text start equals title start, every
row/Cancel brought into view (natural sizes and a forced 70% window with a real scroll range); Zorro tile direct launch, no dialog, no
`SEND_KEPT`/`sendEntry`/removed strings; copy (es informal, About ×4, no lower-case destinations); Library entry consumption and the pre-start
Send segment leading to the real chooser.

Images actually opened. Originals: B round6 `home__phone-font200-light`, `home__tablet-light`; E round6-light `home__phone-light`,
`send_receive__phone-light` (the E send_receive original IS the Library's joined Send|Receive screen). Final-v3 current: `clear-light-es-1-s0`
(320@200%, selected label beside icons), `clear-light-ru-1-s0` (ru 320@200% limit, complete named-icon row), `clear-dark-en-3-s2` (compact focused,
hint in the cutout, bar clear). From earlier runs of the same production code for the rail (the rail/bar logic is unchanged since, except the 320dp
cell): `clear-light-cs-7-s0`, `clear-light-ru-7-s0`, `clear-dark-cs-7-s3` (wide 200% whole labels), `clear-light-en-5-s0`, `clear-light-ru-5-s0`
(411@200%), `clear-dark-es-3-s2`, `zorro-dark-es-7-s0`, dialogs `CLEAR-DARK-ru-p3`, `CLEAR-LIGHT-es-p0`. Not opened: the remaining renders and
dialogs (checked structurally only).

## 5. App and design preservation

Unchanged owners: locale base context, `ScreenCapturePolicy.attachActivity/showDialog` (the overflow still goes through it, per-skin themes,
dismissed in `onStop`, never replayed), routes/extras (`URL_TYPED_ENTRY` exact text + manual provenance, archive without URL, `RECEIVE_LIVE`),
explicit-Paste-only clipboard, 65,536-unit whole-edit refusal and exact-bound admission, bounded Intent/saved state, old draft kept on error with
localized feedback, no preference writes, draft/fold recreation, language `recreate()`, Exit = `finish()`. The tests for all of these pass in f3.
Every original command is reachable in both skins; Send AND Receive are preserved through the Library's own joined control (no unsupported Send, no
new transport/native admission, no SPEC change). Shared `purl_exit` (cs "Ukončit") is untouched; I did not read, touch or mirror any other Activity
copy. Corrected claim: the dialog's Cancel is **not pinned**; it scrolls with the sheet and is reachable through the one sheet scroller
(source-derived plus a host scroll-range check; no real window clamp is established).

## 6. Real residuals and limits

1. Shared-code consequence: every Clear screen (Saved, Visit, Library, Settings, editor) gets the same rail/bar rule. Their rails were only checked
   through the shared `ActualCoreScreensHostTest`/Settings/Chrome/Saved host tests (all pass) and through Home's own wide-200% matrix; I did not
   render those screens at wide 200%. If the parallel Settings copy changed `AppearanceActivity`, root must merge by hand; I did not look.
2. Russian at 320dp/200%: every destination is a named icon (measured: four 69dp cells + 108dp label > 304dp). Asserted as that exact case, with
   name/tooltip/state kept. An icon-only bar still reserves the labelled item height (empty band under the icons), as in cycles 1–2.
3. A wide rail is not scrollable: at window heights under about 470dp at 200% its five items would overflow. That is pre-existing at 1× too (five
   72dp items), is not in the matrix, and was not changed.
4. The B hint stays "Link" (design: "Link to clean"); a 3-line reserve caused the cycle 1 gap. No original exists at wide/compact 200%.
5. The existing `ActualLibraryStatesHostTest` (a 1,000+ render matrix that also drives the Send segment) was not re-run this cycle; the Send path is
   covered by the new, lighter `ActualHomeLibraryEntryHostTest` using the same synthetic presentation-state harness (no native readiness/transfer claimed).
6. The host cannot establish: real window clamping of dialogs, soft-IME newline/composition behaviour, real hint animation, TalkBack/focus
   rings/insets, real fonts, the Library's native admission, process death, or any device/emulator behaviour. Soft-IME and native Binder remain
   runtime-unverified.

## 7. Implementer correction check (brief)

Re-read the patch against each finding: no unrelated resource changed (`main_activity.xml` unchanged), the old `compactDestination` has no remaining
caller, no test whitelists a shared clipping (`sharedRail` is gone), and the one test exception (ru 320dp) is exact and asserted. Failed, invalid and
superseded runs are kept and labelled (one intermediate folder was deleted by me, disclosed above). No self-score, no independent PASS claim. Ready
for ONE fresh Opus review.
