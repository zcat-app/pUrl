# Visit (VisitActivity) and connected UI: cycle 2 implementer handoff (Sonnet 5.5, medium)

Host only: no emulator, phone, ADB, install, instrumentation, native, network or browser ran. No agents, no Git mutation, no SPEC edit,
no self-score. Evidence: `.scratch/P-054-visit/cycle2/`. The fixed original columns (B all five except state 4; E reference idiom all five)
and the scale are unchanged by this document; nothing here lowers them.

## 1. Shared dependency (common, not forked)

`AppearanceActivity.java` is a **byte-exact copy** of the immutable UNREVIEWED About4 candidate
`shared-nav-candidates/97812a64…6020/AppearanceActivity.java`; SHA256 read before and after the copy: `97812a64a9d4d0ee8b653eb18a92ef8e75cf431178c1e21768b902184a706020`
(matches the expected hash). The prior copy is kept as `cycle2/AppearanceActivity.before-cycle2.java` (`980fd9fa…8f0`). It is **not** claimed to have passed
About Opus 4 or root acceptance. Visit compatibility checked independently: the candidate's base behaviour is unchanged (bind, click, `holdNavigationSelection`, `scrollShortRails`, `adaptDestinations`, `iconOnly`);
`I2pNamesActivity.markVisitRail` (the "screen marks its own destination later" case the candidate documents) still compiles and the Visit tests and the existing
`ActualSecondaryScreensHostTest` pass on it. No compatibility failure was found, so nothing is reported to root for the helper's owner.

Visit's `onResume` mitigation (`selectOwnDestination`) was **removed**: the candidate's `holdNavigationSelection` in the base `onResume`, every tap and the bind replace it
with truthful checked/selected/state-description state (test below). No original Intent, no `FLAG_ACTIVITY_REORDER_TO_FRONT` behaviour or screen-owned "no selection" case was changed.

## 2. Findings: resolved / unresolved

| Finding | Status | Fix and evidence |
|---|---|---|
| B-1 wide@200% rail clipped, 4 locales | **Resolved (host)** | Shared candidate widens the rail to the widest whole label (≤30% screen) or keeps the selected label. Audit `auditNavigation` asserts no label needs more than its cell, rail never narrower than 96dp, centred logo (±2px) and full-width items. Images `*-wide-font200-*`, e.g. ru "Сохранённое" whole. |
| B-2 English 411@200% lost labels | **Resolved (host)** | Audit requires every English destination label at ≥360dp and 200% (4 of 4 bar; 5 of 5 rail). Image `clear-light-en-font200-*`. **Limit kept honest:** English at 320x480@200% still uses the selected-label fallback (not asserted; DESIGN lists the fallback for cs/ru only, so root should decide if that cell is acceptable). |
| R-1 short landscape Settings | **Resolved (host)** | 891x411 at 1× and 200% are in the matrix (all locales/skins/modes/states). Rail Settings is reachable by scrolling (`auditReachable`, every case). Focus reach is not separately asserted; see gaps. Image `clear-light-en-landscape891x411-font200-empty-viewport-end`. |
| N-1 I2P row, already-focused field | **Resolved** | `revealField()` reveals the whole field when it fits, else its caret line, immediately and again after the IME resizes. `i2pRowBringsAnAlreadyFocusedFieldBackIntoViewWithoutAdmission` (320x480@200%, both skins): scroll-change callback fired, field/caret line in the viewport, focus, literal text, selection 11-19 kept, no Intent, saved route unchanged. |
| N-2 held Enter | **Resolved** | Real cause found: this framework passes `IME_ACTION_GO` together with the key event, so the old listener opened on every down, repeat and up. The key event now decides first; only down+repeat 0 opens, repeats and up are consumed. `holdingHardwareEnterOpensExactlyOneViewer`: down, 5 repeats, up = 1 Intent (ENTER and NUMPAD_ENTER, both skins), no newline, a second press = a second command, IME Go and button still one each. Debug evidence `logs/g3-enter-debug-*`. |
| N-3 recreation test overclaim | **Resolved** | The reason is saved as a flag and re-rendered only while the restored text is still invalid. Test renamed `draftRouteAndValidationReasonSurviveRecreationWithoutReplay`: reason text, stroke width, Clear end icon / Zorro warning row before and after recreation, edit clears it, a later recreation shows none, no Intent, global route unchanged. Real process kill is not tested. |
| N-4 route note | **Resolved** | New Visit-owned `visit_route_note` (4 locales), from the real dispatcher: `.onion` always uses Tor and, unless Tor is already on and started, asks first (`WebActivity.onionOverridePending`); `.i2p` always opens in the I2P visit; the chosen route applies to neither. Shared `design_route_sheet_note` is untouched (still used by `route_sheet`, `e_route_sheet`). Old "always ask" wording was also not accurate (no ask when Tor is already started). |
| N-5 short Clear hint | **Resolved (host)** | Full label wherever it fits, short only where cut. Rule measured, not assumed (Material insets the expanded label; a label 21px under the area was cut). `clearLinkLabelIsFullWhereItFitsAndShortOnlyWhereTheFullOneWouldBeCut` forces the full label, draws the real Material field in both states and requires: full chosen ⇒ not cut; short chosen ⇒ the full is actually cut. Short only in `cs/es 320x480@200%`, `ru 411@200%`, `ru 320x480@200%` (`hint-fit.tsv`); English always full. No ellipsis, no shrink, no editable/a11y override. Accessible name in those four cells is the short hint (TalkBack unverified). |
| N-6 wording/visuals | **Resolved (host)** | Notice is Visit-owned (`visit_notice`: no "choose Open"). Clear chosen segment is a surface fill with 2dp primary outline, primary text/icon, medium weight, route icon kept (original `browse__phone-light`); `clearOutlinesTheChosenRouteSegmentInsteadOfFillingIt`. Zorro Open is route-specific from the same local classifier as the dispatcher (ordinary: Direct/Tor by the segment; valid `.onion`: Via Tor; `.i2p`: Via I2P; icons e_ic_direct/tor/i2p); `routeNoteAndOpenNameDescribeTheRealDispatcher` in 4 locales. No claim that the Tor segment forces onion/I2P through another flow. Zorro rows now use framed 48dp tiles (`e_bg_icon_badge`). |
| R-2 Zorro row press/focus | **Resolved (host)** | `e_bg_visit_row`: pressed = selected fill + ink outline, focus = 3dp focus ring. `rowsShowRealPressAndKeyboardFocusFeedbackInBothSkins` requires Zorro pressed ≠ normal ≠ focused pixels; Clear rows must be ripple and focus must differ. Images `png-rows/` (12 focus images). **Limit:** the harness never got real touch-mode focus (`focus-drawablestate`), so focus is the framework drawable state, not a real keyboard traversal. Clear ripple is not drawn by a software canvas, so only its structure is asserted. |
| N-7 Zorro has no Visit original/bottom nav | Information | Kept; Zorro keeps Back. No new backend, no other Activity edited. |
| E full content | **Resolved (host)** | Each case has `-viewport-top` (real window geometry and pinned chrome), `-viewport-end` (scrolled position) and `-content-full` (the scroll content at its own height, chrome excluded). 336 cases × 3 = 1008 PNGs. Audit covers glyph/line ends (`getLineMax` vs room, window bounds), ellipsis, errors, 48dp targets, Material labels, rows' reach (last row's end reached; a row taller than a 320x480@200% viewport is reached by scrolling, not whole at once). |

Unresolved or unverified: real keyboard focus order, TalkBack, a real IME, true row heights on devices, process death, Robolectric vs device Material animation. English at 320x480@200% is the stated fallback (above). The harness scroll "end" for rows taller than the viewport proves the bottom edge only.

## 3. Preservation map

Kept from cycle 1 (unchanged, still tested): literal URL (no trim/rewrite/clipboard/auto-open), validator, defaults from `isAppUseTor` with no preference write, next-visit scope label, route meaning live region,
ordinary → `ExplicitVisitActivity(WITH_TOR)`, `.onion`/`.i2p` by actual-host dispatch (`RequestUtils.viewerIntent`), snapshot row → `WebActivity` with no URL extra, names row → `I2pNamesActivity`,
I2P row focus-only (no Start/naming/request), button semantics, headings, screen protection, `LanguageUtils` base context, recreation of draft and route, Back in Zorro, gear/Settings and rail Settings.
Changed behaviour: Enter once per press; error reason restored with its text; I2P row reveals the field. No router, storage, consent or network authority was added.

SPEC mapping (no amendment): B-1 (next-visit route choice labelled, no global write, starts nothing until explicit Open), B-8 and the onion confirmation live in `WebActivity`/`ViewerDestination` and are untouched;
U-3.4 Settings access kept by the scrollable rail. SPEC hash unchanged.

## 4. Changed / new / deleted `app/src` and guards vs the OWN `visit-baseline-manifest.json`

Mutable handoff docs (`docs/HANDOFF.md`, `docs/design/P-054/screen-reviews/`), `build/`, `.gradle/`, `.scratch/`, `local.properties` excluded. Full list `cycle2/manifest-diff-vs-visit-baseline.txt`. **Deleted: none.**

| Status | Path | before | after |
|---|---|---|---|
| CHANGED | `app/src/main/java/crypto/crab/app/purl/ui/AppearanceActivity.java` | `980fd9fad5e0d58d0c486b2e93e078aaa7b5c1a2fc3a68c8f732acdf76eeb8f0` | `97812a64a9d4d0ee8b653eb18a92ef8e75cf431178c1e21768b902184a706020` |
| CHANGED | `app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java` | `0a875cdaa589317abe1eabe205bd376db49bb18a2016c2bcf149f556076ad149` | `2e1ca728cef62ccb6fe16ef58df48346eb78cf3e8810a73c7c5016ffd490d585` |
| CHANGED | `app/src/main/res/layout/visit_activity.xml` | `86a5e22086d2a40eafc29945f79ac5712109d46a2920b1e5b36aa849767ab49a` | `2379f6045e99fbc2b4ce2c38091b9daba7ec189698d2e42971aaef744289746d` |
| CHANGED | `app/src/main/res/layout/e_visit_activity.xml` | `29e2df0863491a2c8c99c6784e92440d564de28a31eba2270ba516c923a738b4` | `f538983322e8ca08aba04404be2bab2a9d0c423fe9d02e7ca250033708f2497a` |
| NEW | `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualVisitHostTest.java` | - | `ccca7bdc357ddc31ffdc6666f2c931d2d0226853bbe63cb2848bd0bf48e851e4` |
| NEW | `app/src/main/res/color/b_visit_segment_bg.xml` | - | `4f23e5a813defec982fd1982107d93ae086942a4dc3743cf9fea717f381fabdb` |
| NEW | `app/src/main/res/color/b_visit_segment_text.xml` | - | `2be41f4695fcad172634db896bf5aa2eebd40cca13ef794b275f0f85605d3175` |
| NEW | `app/src/main/res/drawable/b_route_direct_icon.xml` | - | `6c27df6a6f79b69f695e384c858442e35ee84c7ab90a6d55a6248a715dee3379` |
| NEW | `app/src/main/res/drawable/b_route_tor_icon.xml` | - | `abfe39fbb3ed0f290a8d18d20c1d1a8d7c064955ceec324e1be11f903016a101` |
| NEW | `app/src/main/res/drawable/e_bg_visit_row.xml` | - | `a975a9b43134d6acc648a0c1f7df5c93db73af923473f101cb4e5319c34deca9` |
| NEW | `app/src/main/res/values/visit_strings.xml` | - | `46ddb4f5d07a656557730674dced6a63c0b5013ac073f1cc02f7834a23fc7227` |
| NEW | `app/src/main/res/values-cs/visit_strings.xml` | - | `e16e6076970856213a2b8f0ecaeff67182243dddf41fe448e0ecf6c051d78d3d` |
| NEW | `app/src/main/res/values-es/visit_strings.xml` | - | `c49f3351929ca26757783eb0f493655cc8154dda82de4b57552dcd5e9a2229ce` |
| NEW | `app/src/main/res/values-ru/visit_strings.xml` | - | `221a9d717b1e4353281a50ea7c5713feb0c3fb7a8dccf207d3874903f9d2027e` |

The manifest file is the authority for every hash.

Guards byte-identical to baseline (not in the diff): `docs/SPEC.md` `7ec1abf4ad60297887e4acff966777b939418828002b44f8e6d34875addac964`, `AGENTS.md`, `docs/ARCHITECTURE.md`, `gradle/libs.versions.toml`, `app/build.gradle`, `gradle.properties`;
`design_strings.xml`, `clean_design_strings.xml`, `appearance_strings.xml`, `route_sheet*.xml` and every other Activity are unchanged. No Android-test sources changed, so no Android-test compile ran.
Code-before for VisitActivity: only the cycle-1 hash is retained (no copy was kept then); AppearanceActivity before-copy is kept.

## 5. Commands (parallel-host-gradle.sh, offline, 1 worker, 2 GiB, shared flock; source frozen during every run)

| Run | Filter | Result |
|---|---|---|
| g1 | 10 behaviour methods | FAILED 6 (hold-Enter double open, scroll, onion fixture, hint margin, ripple pressed, extra). Kept `logs/g1-*` |
| g2 | 7 methods | FAILED 5; kept `g2-*` |
| g3 | Enter debug, I2P scroll, hint fit | pass (debug-only test later removed); `g3-*` |
| g4 | 10 behaviour methods | pass (`g4-TEST-behaviour-pass.xml`) |
| g5 | empty matrix | FAILED: Zorro has no nav (audit bug); `g5-*` |
| g6 | empty matrix | FAILED 336 problems from my own audit (scroll offset not subtracted; English assertion at 320dp); `g6-*` |
| g7 | empty matrix + I2P focus | FAILED: rows taller than viewport; field taller than viewport (real: caret line now revealed); `g7-*` |
| g8 | empty matrix + I2P focus | pass |
| g9 / g10 | long / error matrix | pass |
| **g11** | whole `ActualVisitHostTest` + `web.ActualSecondaryScreensHostTest` | **pass: 13 + 1 tests, 0 failures/errors/skips** (`cycle2/xml/TEST-*.xml`, 2m41s); methods listed in the XML |
| **g12** | `:app:assembleDebug :app:lint` | **BUILD SUCCESSFUL**, lint 0 errors / 1039 warnings (`lint-results-debug-final.txt`); Visit warnings are the existing classes (DuplicateIncludedIds rail+bar, TooDeepLayout, NestedWeights, UnusedResources for runtime-resolved E layouts, UseCompoundDrawables) |

Final source hashes (VisitActivity, test) recorded before g11 in `cycle2/final-source-hashes.txt` equal section 4; no edit after g8 (the last source edit). Layout XML and shared geometry were not touched after g8, and the final wide 100/200%, hard-phone, landscape and Zorro full-row images are from g8-g10 on this exact source.

## 6. Images actually opened (current, cycle 2 `png/`, `png-rows/`) and original comparisons

Current: `clear-light-en-font200-empty-viewport-top` (4 labels), `clear-light-ru-wide-font200-empty-viewport-top` (rail whole, centred, Settings), `clear-light-en-landscape891x411-font200-empty-viewport-end` (rail scrolled to Settings, last rows whole),
`zorro-light-en-phone-empty-content-full` (tiles, route-specific button, note), `clear-dark-cs-compact320x480-font200-empty-content-full` (stacked segments, outlined chosen segment), `zorro-dark-ru-wide-font200-empty-viewport-top`,
`clear-light-en-font200-error-viewport-top` (error stroke, end icon, reason, nav whole), `png-rows/zorro-light-visit_i2p-pressed` and `-focus-drawablestate`.
Original (read-only): B `round-6/browse__phone-light` (outlined chosen segment, tonal folder/I2P tiles, route icons, "Open in viewer"); E `round-6-light/clean_route__phone-light` (route-specific "Open via Tor", ink buttons, serif title).
Coverage gaps: not every one of the 1008 images was opened; B `browse__phone-font200-light`, `browse__tablet-light` and the dark originals were compared only through the earlier cycle-1 reading; E has no Visit original (idiom comparison only, N/A as image comparison).

## 7. Implementer correction check (not a review)

Re-read each finding against code and test: N-2's first fix was wrong (cause misread) and was corrected from measured listener calls; my first audit versions reported false positives (scroll offset, Zorro nav, tall rows) and were fixed rather than loosened,
except the two stated scope limits (English at 320dp, rows taller than a viewport). Open for the reviewer: whether the English 320x480@200% fallback is acceptable, whether the short Clear hint in four cells is acceptable, and the focus-by-drawable-state limit.
