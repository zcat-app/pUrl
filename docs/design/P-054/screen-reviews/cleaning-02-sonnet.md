# Cleaning (PurlActivity) — cycle 2 Sonnet implementer handoff

Unit: whole `PurlActivity` URL cleaner and every connected row, sheet, notice, route sheet and command, Clear (B) and Zorro (E). Cycle 2 of at most 3. Host only: no emulator, phone, ADB, install, connected/instrumentation test, native, network or browser work. No Git mutation, no SPEC edit, no agents/reviewers, no score or PASS claim. Evidence: `.scratch/P-054-cleaning/cycle2/` (logs/, xml-final2/, evidence/, renders/); full render set in `app/build/actual-cleaning-renders/` (1282 PNG, 1211 content-unique, 578 whole-height scroll images).

Inputs read in full: both cycle-1 reviews, `PurlActivity`, all connected layouts/sheets/rows, `CleaningSession`, `MainActivity` clipboard owner, `AppearanceActivity` rail/dock code, the existing host test, ARCHITECTURE cleaning sections, B/E DESIGN break rule and capability maps, and the original B/E round-6 frames (opened: B clean_empty, clean_errors, clean_noparams, clean_edited, clean_explain, clean_largetext, compact320; E clean_empty, clean_error, clean_clean, clean_explain, clean_copied, tablet clean).

## 1. Findings → fix / falsification

| # | Fix (existing owners only) | Falsification / evidence |
| --- | --- | --- |
| B1 | Real `clean_empty` state in `PurlActivity`. A draft with empty source shows `b_clean_entry` / `e_clean_entry` (Clear: labelled outlined "Link to clean", helper, Paste, locked Check parameters with reason, 3-step guide. Zorro: mascot, Tip, link field, Clean link, Check clipboard, Other ways in). The existing `original_url` EditText is moved into `entry_field_host` (text, selection, focus, session untouched) and back on Check/Clean (`commitEntry`: `closeField`, then render). Result card/counts/Undo/dock hidden while empty. Clipboard read only inside the paste tap (plain text, ≤`MAX_PAYLOAD/8` chars, else localized refusal). Mode saved as `cleaning.entry`. Entry/error mascots are `ViewStub`s inflated only when needed. | `ActualCleaningCycle2HostTest`: create/resume/recreate never read a primed clipboard; paste fills the one session; Check reveals 2 rows, toggle+Undo exact; oversize/non-text refusals leave field unchanged; entry round-trips saved state. Matrix `empty`, `entry-text`, `entry-error` ×4 locales ×B/E ×5 profiles. |
| B2 | Skin error: Clear field error stroke (`b_bg_field_outline` activated), error icon and message under the field; Zorro stop mascot + Error bubble (`e_clean_error`). Same `error_empty_url` text; rows are no longer replaced. Cleared when output/source returns. | `emptyOutputErrorIsSkinSpecific…` (both skins), matrix `error`, `entry-error`, existing empty-draft refusal test rewritten to the entry error. |
| B3 | Already-clean: Clear check message inside the card, Zorro "Nothing to cut" Tip + "Nothing to remove" status. Heading, switch hint, 0/0 pills, empty rows card and the Undo/Restore/Detail head hidden unless they can act. `no_parameters` kept. | `alreadyCleanLinkShowsOnly…`, matrix `noparams` asserts. |
| B4 | Clear cleaned link is an outlined field labelled "Cleaned link (editable)" (legend inset follows a 2-line legend at large text). Same `session.edit` owner. | Renders `clear-*-error/edited/clean`; B4 legend overlap found in my own render at 411@200 and fixed (`bindLegendInset`). |
| B5 | Pinned Share/Copy/Save: Copy+Save stack at full width when a label word would not fit its half (`stackWhenAWordWouldSplit`). Short screens (<600dp tall) keep commands in the card flow so the link stays visible. Parameter controls drop under the row at large text; two-choice groups stack; this screen widens its rail for the longest label. | `largeTextCopyAndSaveKeepWholeWordsAndEqualTargets` (ru/cs/es/en at 411@200 and 320x480@200). Generic whole-word assertion now runs on **every** TextView in every matrix render (found and fixed: Zorro row label, B state pill, ru warning, route toggle, entry guide badges, wide rail). |
| B6 | Explain target content description: "Explain parameter n of N, location, name". Zorro whole row opens the sheet; Keep/Drop keeps its click. | `explainTargetsIdentify…` (5 distinct names, row clickable+focusable, Keep/Drop does not open sheet). |
| B7 | `UrlBreaks`: one-character display spans over existing delimiters (after `://`, between host labels, after `/ ? & # = -`), read-only `original_view` only. | `urlBreakSpansNever…`: text equals source, no U+200B/U+2060, whole+partial selection Copy exact, accessibility text exact. `urlBreakRulesHold…`: 68 widths, no overflow; lines that start with a delimiter: 13 with spans vs 30 plain. **Residual:** a line can still start with `-` when "token-" does not fit but "token" does (visible in `clear-light-en-0-original-view`). |
| B8 | Label from real entry: `URL_TO_PROCESS` → "from another app", `URL_TYPED_ENTRY` → "entered here", neither → neutral; editing label unchanged. No router touched. | `originalProvenanceIsTruthfulForEveryEntry`. |
| B9 | Zorro tablet: right-aligned labelled bar (`layout-w600dp/e_clean_dock`), "Save to address book" in route panel, same command owners; no duplicate dock. | `zorroTabletBarIsLabelled…` (Save intent extras exact), renders `zorro-*-3/4-clean`. |
| B10 | Manual Reset calls `captureSelections()` first. | **Before** (log `run1-b10-before.log`, xml `run1-b10-before.xml`): FAILED "output selection start restored by Undo". After: passes (13/13). |
| B11 | `docs/ARCHITECTURE.md` cleaning section and screen-map row rewritten (no SPEC change). | diff in patch. |
| B12 | Sheets: heading hierarchy + divider above Done (Clear), "What this site keeps" from `FastCleanEnum.forUrl(actual host)` + session manual keeps (both skins); static rules paragraph kept for Clear only. | `whatThisSiteKeepsIsDerived…`; sheet images incl. whole-height `-sheet-scroll.png`. |

Also from review "unverified risks": removed live region from Zorro's editable URL; Clear's two count pills share one polite region.

## 2. Feature / score-gap map (both original score columns stay 5)

State→owner: entry (`clean_empty`), edited, warnings, undo-interrupted, non-http, error, already-clean, explain, route sheet, wide two-pane, 200% dock/pin, copied, original disclosure all present. **Copied:** the design frame is an OS toast; asserted by text (`url_copied_private`), not drawn. All original-design contexts/dialogs present: explain sheet, route sheet (existing `ActualRouteSheetHostTest` rerun, 1/1), screen-capture policy dialogs unchanged.
Preserved attributes: IME/input types of all four URL fields, `labelFor`, P-038 names/state descriptions, P-040 session/recreation/duplicate order/query-fragment locations, route consent/gates, clipboard write-only on Copy, intents/extras, Save/Share/Open owners, `ScreenCapturePolicy.showDialog`.
Deliberate differences: app wording ("dropped", Detail), E helper copy says results appear after "Clean link" (commit model, truthful), title "Clean a link" (existing string).
Not closed / gaps: residual leading-delimiter break above; sheets are not restored after recreation; dialog window images are viewports (whole content is in `-sheet-scroll.png`); wide left pane scroll content is covered by window image + view walk only; no device IME/TalkBack/process-death/provider fonts; ru "Отредактированный" cannot fit 320dp@200% so paragraph texts opt into hyphenation (test exempts only hyphenation-enabled paragraphs; labels/buttons/pills/headings are strict). Robolectric may not hyphenate.
Shared chrome: `b_part_rail_clean.xml` restored byte-identical (hash 24932751012e); rail clipped "Settings" at wide@200 (shared `compactDestination`/96dp) is worked around locally in `PurlActivity` only.

## 3. Whole-unit manifest vs `cleaning-baseline-manifest.json` (2220 entries)
Counts: changed 15, new 24, deleted 0 (baseline copy is in `cycle2/`; identical to the integrated worktree's app/src, 1187/1187 hashes). Cycle-1 plus cycle-2 changes together. Full lists: `evidence/manifest-after-final-runs.json`; patch vs baseline: `evidence/cleaning-unit-vs-baseline.patch` (cycle-2-only patch is not separable: cycle-1 baseline copies were not kept, hashes in `cycle1/`).

Changed:
| file | sha256[:12] |
| --- | --- |
| `app/src/androidTest/java/crypto/crab/app/purl/ui/CleaningAccessibilityTest.java` | `c2d10f36da46` |
| `app/src/androidTest/java/crypto/crab/app/purl/ui/CleaningUndoTest.java` | `24afdf4b6ee2` |
| `app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java` | `341b71a4958f` |
| `app/src/main/res/layout-w600dp/e_purl_activity.xml` | `3d5511ae433d` |
| `app/src/main/res/layout-w600dp/purl_activity.xml` | `8472ce1be7ff` |
| `app/src/main/res/layout/b_clean_params_head.xml` | `7f6f03122ee0` |
| `app/src/main/res/layout/b_clean_result_card.xml` | `27d8b66a91ea` |
| `app/src/main/res/layout/e_clean_dock.xml` | `fd3c497c851a` |
| `app/src/main/res/layout/e_clean_params_head.xml` | `17944cff39a2` |
| `app/src/main/res/layout/e_clean_result_panel.xml` | `8285a05dc2d9` |
| `app/src/main/res/layout/e_clean_route_panel.xml` | `7f1fb703a361` |
| `app/src/main/res/layout/e_parameter_layout.xml` | `9556ac0b93cc` |
| `app/src/main/res/layout/e_purl_activity.xml` | `41a71d843fc5` |
| `app/src/main/res/layout/purl_activity.xml` | `fbf3a7cb3182` |
| `docs/ARCHITECTURE.md` | `6c40416cd80c` |

New:
| file | sha256[:12] |
| --- | --- |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualCleaningCycle2HostTest.java` | `2c0e69be8ddc` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualCleaningHostTest.java` | `b0e5480d6377` |
| `app/src/main/java/crypto/crab/app/purl/ui/UrlBreaks.java` | `023b30f0a80c` |
| `app/src/main/res/drawable/b_bg_field_outline.xml` | `43510527dc2d` |
| `app/src/main/res/drawable/e_bg_entry_field.xml` | `19a2457390eb` |
| `app/src/main/res/layout-w600dp/e_clean_dock.xml` | `3c3ebf6d23ca` |
| `app/src/main/res/layout/b_clean_entry.xml` | `028c428a8477` |
| `app/src/main/res/layout/clean_explain_sheet.xml` | `7ab65d63c73a` |
| `app/src/main/res/layout/e_clean_entry.xml` | `a4a20a0a75ea` |
| `app/src/main/res/layout/e_clean_error.xml` | `d36d1767ea24` |
| `app/src/main/res/layout/e_clean_explain_sheet.xml` | `605006497c9a` |
| `app/src/main/res/layout/e_clean_notes.xml` | `893df38d2add` |
| `app/src/main/res/layout/e_notice_layout.xml` | `38d58154ad66` |
| `app/src/main/res/layout/notice_layout.xml` | `c4f1171b273c` |
| `app/src/main/res/values-cs/cleaning_entry_strings.xml` | `99b0e0874bd2` |
| `app/src/main/res/values-cs/cleaning_explain_strings.xml` | `be354d1ba9a4` |
| `app/src/main/res/values-es/cleaning_entry_strings.xml` | `2e461fa0aa3d` |
| `app/src/main/res/values-es/cleaning_explain_strings.xml` | `7c8a15c0f60a` |
| `app/src/main/res/values-ru/cleaning_entry_strings.xml` | `4bbe4ff39fb5` |
| `app/src/main/res/values-ru/cleaning_explain_strings.xml` | `5f7737d618b7` |
| `app/src/main/res/values/cleaning_entry_strings.xml` | `fa58a80eeeb5` |
| `app/src/main/res/values/cleaning_explain_strings.xml` | `d7f68b5f8b57` |
| `docs/design/P-054/screen-reviews/cleaning-01-opus.md` | `b5f18b261d4b` |
| `docs/design/P-054/screen-reviews/cleaning-01-sonnet.md` | `fc0d42fd83f8` |

Source frozen: `manifest-frozen-before-final-runs.json` is byte-identical to `manifest-after-final-runs.json` (checked with `cmp`) around all final runs. Other-job processes were not touched; my two orphaned test JVMs from timed-out runs were killed.

## 4. Checks (all through `parallel-host-gradle.sh` from own cwd, `-PpurlAppearanceHost=true`, 1 worker, offline)
Final positive XML (`xml-final2/`): ActualCleaningHostTest 9 methods (state matrix 1, entry+error/edited 2, original/history 1, dialogs/commands 5) / ActualCleaningCycle2HostTest 13 / ActualRouteSheetHostTest 1 / AppearanceEntryHostTest 4 / AppearanceHostLifecycleTest 4 = **31 tests, 0 failures, 0 errors, 0 skips**. `s2-assemble-lint.log`: assembleDebug + lintDebug BUILD SUCCESSFUL, lint **0 errors, 1078 warnings** (cycle 1: 1049; new are UnusedResources, drawable/compat, 3 HardcodedText digits in the step guide). `s2-androidtest-compile.log`: androidTest Java compiles (device tests were adapted: manual launches press Check before Undo; manual `base_url` is editable per compat decision 2; none executed). Not run: full suite, release, devices, ActualCoreScreensHostTest.
Kept failures (not hidden): `run1-b10-before.log` (intended falsification); `run4`–`run9`/`run14` class failures (real layout defects, list above); `run6-class-oom.log`, `final-D-oom-combined-four-classes.log`, `final-F-routesheet-oom.log` (heap exhaustion: RouteSheet test OOM'd after my first entry layouts; fixed by ViewStub lazy inflation, then passes 55 s); several `*queue-timeout*`/`killed` logs where the shared Gradle lock never started or my 598 s wrapper cut the run; `xml-final/` is the pre-ViewStub set.

## 5. Images opened (this cycle) and comparison
Current (final or same-code): B entry empty/entry-error (en 411, ru 411@200, wide), E entry empty/entry-error (en, ru 320@200, wide), B/E error, B/E noparams (before head-hiding), B original-view, B 411@200 and ru 411@200, cs 320x480@200, E wide@100 and wide@200 (ru), E why sheet viewport and sheet-scroll (en, ru), B why-rule viewport and sheet-scroll. Compared with originals listed above: composition, field legend/outline, helper/reason/lock rows, 3-step guide, Tip/mascot/Other ways in, error stroke+icon / stop mascot+Error bubble, check message / Nothing to cut, labelled tablet bar and Save in route panel match; differences are wording, real reasons, Undo-disabled drawing, "Open directly". Not re-opened after final stub change: most dark-mode and es images (assertions passed; images exist in `renders/`, 223 selected PNG).
Limits: Robolectric host rendering, fixed 2x density, no IME/insets/TalkBack; viewport images show only the window, `*-scroll*.png` show whole columns.

## 6. Implementer correction check (brief)
Rechecked: no command moved from its owner; clipboard `getPrimaryClip` appears once (`pasteFromClipboard`); original field attributes restored on exit (background, padding, hint, min height); entry/stub paths null-safe in non-entry mode; every new string in 4 locales (29 each); shared rail file unchanged; no SPEC edit. Known soft spot: the break rule residual and the unrecreated sheets. No score or PASS claim.
