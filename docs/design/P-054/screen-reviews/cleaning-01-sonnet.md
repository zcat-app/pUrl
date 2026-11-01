# Cleaning (PurlActivity) — cycle 1 Sonnet implementer handoff

Unit: the whole URL-cleaning editor `PurlActivity` and every connected row, dialog, sheet, notice and command, in Clear (B) and Zorro (E). Cycle 1 of at most 3. Host only (no emulator, phone, ADB, instrumentation or network). No Git mutation, no SPEC edit, no Astra, no self-score. Evidence: `.scratch/P-054-cleaning/cycle1/` (logs, XML, lint, 13 PNGs in `renders/`; the full 456-PNG set is in `app/build/actual-cleaning-renders/` of this copy).

## 1. Pre-code inventory

### State owners (unchanged)
`CleaningSession` (current state, bounded Undo, field step, interruption flag, draft decoding); `PurlActivity` view state `detailsVisible/originalOpen/originalEditing/visitTor/rendering`; saved-instance keys `cleaning.*`; retained `CleaningSession` through configuration change; `SharedPreferencesUtils.isAppUseTor/setAppUseTor` for the global route.

### Commands and their owners (all kept, verified by the new host test)
| Command | Production owner / effect | Host observation |
| --- | --- | --- |
| Edit source / output text | `fieldWatcher` → `session.edit` → `renderState` | `edited`, `empty` scenarios |
| Keep/Drop one occurrence | row action → `session.toggle(i)`, output rebuilt by `ParseURLUtils.rebuildURL` | commands test, duplicate order kept |
| Undo / Reset | `session.undo()` / `session.reset()` | commands test (Undo restores exact text) |
| Detail | rebuilds rows; empty draft → localized error | empty-draft test |
| Copy | `ClipboardManager.setPrimaryClip`, never reads | commands test (exact text + toast) |
| Save | starts `AddressBookDetailActivity` with `EDIT_URL_DETAIL`; saves nothing | commands test |
| Open | Clear: `RequestUtils.viewerIntent` with global route; Zorro: per-visit route sheet → `ExplicitVisitActivity.WITH_TOR` | commands test (Tor choice carried, global preference unchanged) |
| Share | `ACTION_SEND` chooser; external entry finishes | commands test |
| Route control / sheet | global (Clear) or next-visit (Zorro, SPEC-adopted B-1 amendment of 2026-10-22); forced onion/I2P disables choice | existing `ActualRouteSheetHostTest` (rerun) |
| Original disclosure / Edit / Done | `originalOpen/originalEditing`, `session.closeField()` | `original` scenario, recreation test |
| Why? explanation | now a sheet, §3 | new tests |
| Guide / Settings / Back | `UserGuideActivity`, `design_settings`, `back_arrow` | unchanged |

### Critical attributes: pre-reskin baseline (`/app/src`) vs this copy
| Attribute | Baseline | This copy |
| --- | --- | --- |
| URL fields input / IME | `textUri|textMultiLine|textNoSuggestions`, `flagNoExtractUi|flagNoFullscreen` | identical on all four fields (B card, E panel, E original panel, B original) |
| `saveEnabled` / state | no per-field override; draft in `cleaning.*` bundle, `onRestoreInstanceState` renders from the session | identical; rows use `setSaveFromParentEnabled(false)` |
| Field enablement | shared link: source disabled, output editable; typed: output disabled, Reset hidden | both editable in both modes (compatibility.md decision 2 "explicit edit modes", already in this snapshot; not changed by me) |
| Direct-edit warning / Undo-interrupted notice | `android:text` set in layout | **lost in earlier B/E layouts (blank box); restored — see §3** |
| `alert_params` "parameters available" icon | shown when parameters exist | replaced by live kept/dropped counts (a11y live region); no standalone icon |
| Tor switch (`tor_switch`) on the editor | wrote the global preference immediately | replaced by the Route control (decision recorded in compatibility.md 1 and SPEC B-1); Settings keeps the global switch |
| Row identity / P-038 labels / occurrence metadata | content descriptions with n of N, location, name | unchanged; row `parameter_name_add` keeps content + state description |
| `no_parameters` / non-http notices | shown whenever empty / non-http | now not shown for an empty draft (§3) |
| Screen-capture policy | `ScreenCapturePolicy.showDialog` | sheets/dialogs still use it |

No Material `TextInputLayout` exists in this Activity (plain `EditText`s with the original hints), so there is no Material-drawn hint to assert; hints are measured with `StaticLayout` instead (see §4).

### Original (B/E round-6) feature → production mapping
Clean/result card + counts, Share/Copy/Save/Open + route, Original disclosure with struck-through removed parts, parameter rows with state pill/stamp and Keep/Drop, Undo/Reset/Restore, edited/warnings/undo-history notices, non-http notice, explain sheet, route sheet, wide two-pane, 200% pinned actions/dock: all mapped to production views/owners above.
Frames that are **not this Activity**: B/E `clean_empty` is the Home entry card (Check clipboard, mascot, tip, Other ways in) = `MainActivity`; status-bar clock/icons are mock chrome. Wording differences kept (app terms): "dropped" instead of "removed", fuller P-040 reason text, extra `Detail` command, route labels from the real route (e.g. "Open directly").

### Incompatibilities
None genuine found. No SPEC quote needed; no authority moved. Open points for the reviewer, not choices on the human's behalf: (a) an explicit Zorro status icon for a *forced* route (the dock shows the existing route glyph); (b) the original's inline "Other ways in" lives in Home.

## 2. Findings before changing code (host-measured)
1. Direct-edit warning and Undo-history notice rendered as **empty boxes** in B and E (text dropped from layouts; one visible Toast is not the notice).
2. Zorro `parameter_why` was 20×20dp (a fixed-size ImageButton ignores `minWidth`), failing the 48dp target.
3. "Why?" opened a plain AlertDialog with one line; both originals show a designed sheet (state, location, name=value, why, rules, Keep/Drop, Done).
4. Zorro warnings were unframed text above the result; originals are titled bubble cards below it, with "Edited directly" replacing the counts.
5. Zorro "Original" was a bare link; original is an outlined pill.
6. An empty manual draft showed "Warning: URL is not http or https!" plus "No parameters were found" and no way to type except through a collapsed disclosure.

## 3. Changes (exact files; sha256 prefixes before → after)
| File | Before → After |
| --- | --- |
| `ui/PurlActivity.java` | 4ce247320011 → 4050b3d3038a |
| `res/layout/purl_activity.xml` | 384538a8f46e → 4382f8805515 |
| `res/layout-w600dp/purl_activity.xml` | a5ef3e15e4a9 → 313a6639db50 |
| `res/layout/b_clean_result_card.xml` | 5d87f5d01b99 → 6a8fc3388b53 |
| `res/layout/e_purl_activity.xml` | 86e46ea6ea88 → df3b8913e0fb |
| `res/layout-w600dp/e_purl_activity.xml` | 478c32afb4e4 → e1fa7e0e5e96 |
| `res/layout/e_parameter_layout.xml` | 343edfbf0299 → 5de4c609aa31 |
| `res/layout/e_clean_params_head.xml` | fd55956781dd → a79d23b491ef |
| new `layout/clean_explain_sheet.xml` | → 7f343c7108da |
| new `layout/e_clean_explain_sheet.xml` | → cdfbe99fd288 |
| new `layout/notice_layout.xml`, `e_notice_layout.xml` | → af70baea9ae2, c37eb3617289 |
| new `values{,-cs,-es,-ru}/cleaning_explain_strings.xml` | → d7f68b5f8b57, be354d1ba9a4, 7c8a15c0f60a, 5f7737d618b7 |
| new test `appearanceHostTest/.../ActualCleaningHostTest.java` | → e0928c046a6a |

Per-file before/after list: `.scratch/P-054-cleaning/cycle1/res-before.sha256`, `res-after.sha256`, `res-diff.txt`, `before.sha256`, `after.sha256`.

What changed:
- **Notices**: restored `android:text` (`cleaning_direct_output_warning`, `cleaning_undo_interrupted`) in every layout; B shows tonal cards with warning/undo icons, E shows titled bubble cards (Changed directly / Undo history) below the result. One `setNotice` owns body+card visibility. Non-http uses new `notice_layout`/`e_notice_layout` (B warning card; E "Not a web link" bubble) and no longer uses the legacy violet drawable.
- **E result status** reads "✎ Edited directly" while the output no longer follows the choices (otherwise the real kept/dropped counts).
- **Explanation sheet** (`showExplanation`/`bindExplanation`): state pill/stamp, `Query/Fragment · n of N`, name = value, why (the session's recorded rule/manual/default reason, `reasonText` shared with the row), a fragment-rule paragraph **only for fragment occurrences and naming the URL's actual host**, the built-in rule summary (matches `FastCleanEnum`/`CleaningSession` first-match behavior), and Keep/Drop (B switch, E segmented with check) that clicks the row's own action, so output/Undo/counts/rows follow the one command path. Large text on a phone stacks the E choice so labels are whole. Done dismisses. `ScreenCapturePolicy.showDialog` is used.
- **E why button** 48×48dp (icon 20dp via padding); **E Original** is an outlined pill.
- **Empty manual draft** opens its Original field (hint "Insert URL", measured), and shows no non-http or "no parameters" notice.
- 16 new strings × 4 locales; no existing string changed.
No change to `CleaningSession`, `ParseURLUtils`, route/consent/native/storage/DAO owners, intents, clipboard or SharedPreferences.

## 4. Host tests (all through `parallel-host-gradle.sh`, `-PpurlAppearanceHost=true`)
Final-source results (hashes above): `run17-final-host.log` — BUILD SUCCESSFUL: `ActualCleaningHostTest` 7/7, `ActualRouteSheetHostTest` 1, `AppearanceEntryHostTest` 4, `AppearanceHostLifecycleTest` 4; 0 failures/errors/skips (`xml-final/`). `run18-assemble-lint-final.log` — `:app:assembleDebug :app:lintDebug` BUILD SUCCESSFUL, lint **0 errors, 1049 warnings** (new ones are the existing `UnusedResources` category for `e_*` layouts reached by name, plus `UseCompatTextViewDrawable`). `ActualCoreScreensHostTest` (also renders Home/Settings) passed in `run15` before the last two source edits (empty-draft, counts colour); it was not rerun on the final hash. No other batch, release or JVM-wide run.

Failed attempts kept: `run1` (my own wrong occurrence count), `run3/4` (my SYSTEM-mode loop and a text-width tolerance), `run4/5` (real defects 1 and 2 above found by the new assertions), `run7/9/10/11` (my dialog assertions/missing string/test variable), `run12` fixed the E choice at 320dp@200% es (real ellipsis found by the test). Logs and XML for each are in `cycle1/`.

`ActualCleaningHostTest` (real `PurlActivity`, synthetic URLs only, no fake DAO/native authority):
1. `stateMatrixRendersAndFitsAcrossLocalesSkinsAndSizes`: clean, long values, YouTube rule, no-parameter, non-http, onion, I2P × en/cs/es/ru × B/E × light/dark (subsets by state) at phone 411, 411@200%, compact 320×480@200%, wide 900×700.
2. `emptyTypedEntryAndEditedStatesRenderAndFit`: empty draft, direct-edited output (warning + Undo), Original editing.
3. `explanationDialogAndRouteSheetRenderForEveryReasonAndRoute`: explain sheet, default and rule reasons, 4 locales × 2 sizes × both skins/modes.
4. `explanationSheetUses…ActualFragmentHost`: fragment host named, Keep from the sheet changes real output/Undo/row.
5. `commandsReachTheirExistingOwnersWithExactIdentity`, 6. `emptyDraftRefuses…`, 7. `recreationKeepsTheSessionAndRouteDecision` (see §1 table).
Every render asserts: no ellipsis, no clipped line height, no line wider than its box, no child leaving a clipping non-scrolling ancestor horizontally, 48dp targets and accessible names on clickable controls, hint of an empty EditText fits via `StaticLayout`.

## 5. PNG inspection (opened by me; originals = option-b/e `png/round-6`)
Opened current vs original: B `clean__phone-light` vs `clear-light-en-0-clean`; B `clean_edited` vs `clear-light-en-0-edited`; B `clean_explain` vs `clear-light-en-0-why-default`; E `clean__phone-light` vs `zorro-light-en-0-clean`; E `clean_warnings`/`clean_nonhttp` vs `zorro-light-en-0-edited`/`zorro-dark-ru-1-nonhttp`; E `clean_explain` vs `zorro-light-en-0-why-rule`; plus current-only `clear-light-cs-1-edited`, `zorro-dark-ru-2-clean` (320×480@200%), `clear-dark-es-3-nonhttp` (wide), `clear/zorro-light-en-0-empty`.
After the changes: layout, result card, pills, rows, Keep/Drop, bubbles, dock, sheet hierarchy and chips match the originals' composition. Remaining visible differences (deliberate/real data): "dropped" wording, longer real reasons, `Detail`, "Open directly", Undo drawn disabled when nothing to undo (real state), rule name shown as the enum name (`YOUTUBE`, existing string), no status bar, the explain sheet's first line "Why it is dropped" is the real session reason not designer copy. At 320×480@200% the link/parameters need scrolling (Zorro keeps its icon-only dock there; names are tooltips/content descriptions).

## 6. Preservation statement
All app commands in §1 retain their owners, extras and admission; P-038 names/occurrence+location/state descriptions, P-040 reasons/Undo/recreation are untouched and re-asserted; route/consent/native/storage/persistence code untouched. Original B/E features present: all of §1 except the Home-only empty entry. Unresolved/unknown: nothing runtime (IME, insets, TalkBack, real touch, process death, device fonts), `ActualCoreScreensHostTest` not on final hash, no wider locale/phone matrix than listed, androidTest sources not recompiled.

## 7. Implementer correction check (brief)
Rechecked the final diff for: no logic moved out of existing owners; every new string present in 4 locales (counts 16/16/16/16); no baseline critical attribute lost; the sheet cannot change state except through the row's click; empty-draft changes do not affect shared-link entry. No further defects found; no score or PASS claim made.
