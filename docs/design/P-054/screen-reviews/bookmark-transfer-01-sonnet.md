# Bookmark transfer (BookmarkTransferActivity) — screen handoff 01 (Sonnet 5.5, medium), cycle 1 of max 3

Unit: `BookmarkTransferActivity` + everything it shows (info banner, action cards/buttons, export destination step, working/slow
states, import preview counts + row list, Apply/Cancel, completion), both skins (B Clear, E Zorro), light/dark, phone / 200% /
compact 320x480@200% / wide. Host only, offline. No SPEC edit, no Git mutation, no Astra. Written in three parts: (1) this
pre-code inventory (written before any edit), (2) change log, (3) evidence. Part 1.1/1.2 are the pre-code inventory; rows marked *(corrected)* and sections 1.3+ were revised after the root's correction and describe the FINAL state.

## 1. Pre-code inventory (before coding)

### 1.1 Activity states and commands (production, read from source)
Owner: `BookmarkTransferCoordinator` (application singleton, `Session` token kept in the saved-state Bundle; picker request kept as `picker`).

| Coordinator state | Activity shows now | Commands enabled now |
|---|---|---|
| IDLE / CANCELLED / FAILED / COMPLETE | info text (notice / cancelled / failure / success / `transfer_lost`) | Import, Export (if `picker==0 && !busy`); Cancel disabled |
| PICK_IMPORT | notice, picker launched by Import click | Cancel |
| READING / EXPORTING / WRITING / APPLY_PENDING | `transfer_working` or `transfer_slow` (>30 s) | Cancel |
| PICK_EXPORT | `transfer_export_ready` or `_legacy` (legacyInvalid) + Destination button | Destination (if `picker==0`), Cancel |
| PREVIEW | `transfer_preview_notice` or `transfer_reconfirm` (refreshed); counts text; RecyclerView rows; Apply "Import N new bookmarks" | row checkbox (NEW rows only), Apply (selected!=0 && !busy), Cancel |
| APPLYING | `transfer_finishing` | none (Cancel disabled, not cancellable) |

Failures (`Failure`): STORAGE, FORMAT, BUSY, PROVIDER → four localized texts. `lost` (token not found after recreation) → `transfer_lost`
(no replay). Back (`transfer_back`) = `finish()`; `onDestroy` while finishing cancels the session. Pickers: `ACTION_OPEN_DOCUMENT` /
`ACTION_CREATE_DOCUMENT` (`application/json`, `EXTRA_LOCAL_ONLY`, title `purl-bookmarks.json`), `ActivityNotFoundException` → `pickerFailed`.
Observer: 500 ms poll while resumed (`isSafeContext`). Row model: per record name, url, topic, description, raw timestamp;
status ∈ NEW/SAVED/CONFLICT/DUPLICATE/AMBIGUOUS/INVALID (checkbox only enabled for NEW), null → "(null)", values shortened to 256 chars.
Counts: 6 status counts + ignoredFields + selected. Device test contract (`BookmarkTransferDeviceTest`): ids `transfer_import/export/apply/
rows/scroll/title_text/info`, `transfer_row_choice`/`transfer_row_detail` with Integer tag = row index, detail text contains `name\nurl`.

### 1.2 Original design (round 6) → production mapping
| Original B (Clear) element | Production owner / mapping |
|---|---|
| Title "Import and export" + back | `transfer_title_text` keeps production title "Bookmark transfer"; back → `finish()` |
| Export card (title, 1-line desc, tonal "Export…") | new short copy; button keeps id `transfer_export`, same command; full existing label as content description |
| Import card (title, desc, tonal "Choose file…") | same for `transfer_import` |
| "Preview: file name" *(corrected)* | the mock name is design sample data; the coordinator does not know a name and obtaining it would be a new provider query, so the truthful fallback "Import preview" is used (the design capability, a heading that can carry a name, is kept) |
| Rule paragraph + "N unknown fields ignored" | `transfer_preview_notice` / `transfer_reconfirm` (real), ignored count = `preview.ignoredFields` |
| 6 count tiles (New/Saved/Conflicts/Duplicates/Ambiguous/Invalid) | real `preview.counts[]` |
| Row card: checkbox + title + "New · url · topic"; excluded rows block icon + "Left out" pill | same `CheckBox`/`TextView` ids; excluded rows keep the (disabled) CheckBox as owner of the localized status label with the block glyph; no invented rows |
| Pinned bottom bar: "Selected: 2 of 4 new links", Import N, Cancel | `transfer_apply`/`transfer_cancel` (same commands) + real selected/new counts line |
| Status screen: success / slow (hourglass) / error banners | one `transfer_status` banner whose tone is derived from the real state/failure (never mock text) |
| Rail on tablet *(corrected)* | RESTORED: `b_part_rail_saved` in `layout-w600dp`; Saved selected; Saved click returns to the list (`AddressBookActivity` REORDER_TO_FRONT + finish, as Back); Clean/Visit/Library/Settings keep the shared `AppearanceActivity` commands |

| Original E (Zorro) element | Mapping |
|---|---|
| Header, back | existing `e_bg_header` + `transfer_back` |
| Import / Export outlined buttons (+ note) | `transfer_import`, `transfer_export`; note = idle `transfer_notice` banner |
| Export-ready panel: check, text, black "Choose export destination", "Default name: purl-bookmarks.json…" | `transfer_destination` + real constant file name |
| Working panel: ⋯ icon, text, dashed progress bar, slow warning, Cancel with X | same state texts, `transfer_progress`, `transfer_cancel` |
| Import preview heading + 8 tiles (New, Already saved, Conflict, Identical duplicates, Ambiguous rows, Invalid, Ignored fields, Selected additions) | real counts incl. ignored and selected |
| Rows: checkbox "New — selectable", name, mono URL, topic | same checkbox/detail ids; spans: bold name, monospace URL, soft topic/description/timestamp |
| Apply "Import N new bookmarks" + Cancel | in-scroll (no pinned bar in E original) |
| Done: Imported bubble + "Back to saved links" | success banner + `transfer_done` = `finish()` (same as Back, shown only after COMPLETE) |
| Tablet: two columns (actions+counts | rows+apply) | `layout-w600dp` variants, same ids |

### 1.3 Re-evaluation of the earlier "incompatibilities" against the SPEC (final)
SPEC section on bookmark transfer (lines ~988-1004): export keeps exact URL/name/topic/description/ms timestamp; import "shows all result counts before any write", adds selected new records atomically "preserving supplied timestamps", excludes/explains the rest, "No empty selection is applied". Nothing there forbids any presentation below.
1. Pinned bar vs Espresso `scrollTo()`: framework test constraint, not a product conflict. Clear pins Apply; the device test helper scrolls only inside a ScrollView. (Not compiled/run.)
2. Preview file name: mock data / unavailable → truthful heading, no invented name (see 1.2).
3. Tablet rail: **restored** (no SPEC or product reason to omit it).
4. Mock sample rows/counts: never shipped; only host fixtures.
5. "Back to saved links"/Close: calls `finish()` exactly like Back; shown after COMPLETE only; no new authority.
6. Timestamp *(corrected)*: no longer the raw epoch alone. Each row's last line is "Time: <localized medium date + short time> (<exact signed ms> ms)" (en/cs/es/ru), so the supplied timestamp identity is visible and exact and readable. Device test only matches `name\nurl`.
Real shared-code note: none edited (`AppearanceActivity` untouched); the rail's Saved selection is set Activity-locally because the shared binder selects by `isInstance`, and a RadioGroup quirk (the binder's `setChecked(false)` registers as a selection) is handled with `clearCheck()/check()`.

## 2. Change log (final state)
Evidence: `.scratch/P-054-bookmark-transfer/cycle1/` — `before/`, `before-sha256.txt`, `after-sha256-final.txt` (16 files), `changed-files-final.patch` (Activity, 2 layouts, device test), `renders/` (534 PNGs from the final run), logs below. Superseded intermediate files (`after-sha256.txt`, `changed-files.patch`) kept.

| File | Change |
|---|---|
| `BookmarkTransferActivity.java` | render rewritten (status tone, destination step + real default name, progress, Cancel visible only while active/disabled+reason while APPLYING, Apply reason, Import/Export disabled reason, 8 real tiles, selected-of-new line [hidden at ≥150% font on <600dp-high windows], Done=finish, destination click re-renders); rows inflate skin layouts, excluded rows keep the disabled CheckBox with block glyph; detail text keeps `name\nurl\ntopic\ndescription\n` then the Time line; `maxLines(6)` removed (it hid data); wide Clear rail binding |
| `BookmarkTransferPresentation.java` (new) | tone, tile stacking at large text, detail spans |
| `layout/`, `layout-w600dp/` `bookmark_transfer_activity.xml`, `e_…` | B cards/pinned bar; E panels/bubble banner; wide two-pane; B wide includes the rail |
| `bookmark_transfer_row.xml`, `e_…_row.xml` (new) | row layouts, ids unchanged |
| `values*/bookmark_transfer_design_strings.xml` (new ×4), `bookmark_transfer_ids.xml`, `values-ru/strings.xml` | new copy incl. `transfer_row_time`; ru `transfer_apply` shortened |
| `BookmarkTransferDeviceTest.java` | `scrollWhenScrollable()` for Apply (not compiled/run) |
| `ActualBookmarkTransferHostTest.java` (new) | 10 Activity-only host tests |
No coordinator/DAO/codec/intent/extras/spec edits.

## 3. Evidence (final)
- Final source tests: `parallel-host-gradle.sh -PpurlAppearanceHost=true :app:testDebugUnitTest --tests '…ActualBookmarkTransferHostTest'` → `test-run6.log` / `test-result-run6.xml`: **10 tests, 0 failures**. Earlier runs preserved: run1 (4 failures: stale-window harness, picker-queue assertion, destination not re-rendered [product gap, fixed], busy race assumption), run2 (compact pinned bar 55%, fixed), run3 (9/9 before the correction), run4 (rail test failed: RadioGroup unchecked Saved), run5 (diagnostic message), run6 final.
- `:app:assembleDebug` (`assemble2.log`) and `:app:lintDebug` (`lint2.log`, `lint-results-debug2.txt`) both **BUILD SUCCESSFUL** on the final source; warnings only (InconsistentLayout for `transfer_preview_empty`, UseCompoundDrawables, DisableBaselineAlignment, PluralsCandidate on these files).
- Matrix (`everySceneIsComposedAndMeasuredInTheChosenMatrix`): 66 scene/locale/mode rows × 4 profiles (411 phone, 411@200%, 320x480@200%, 900x600 wide) × 2 skins = 528 launches; en/light all 17 scenes, en/dark + cs/es/ru light/dark for the 7 hardest (preview, export-legacy, slow, reconfirm, storage, import-done, export-ready). Per launch: production status string, command enabled/visible matrix + disabled reasons, counts = production classifier, all rows bound, 48dp targets + names, parent containment, no ellipsis/vertical clipping, no mid-word break (URL detail excepted), scroll viewport ≥20%, pinned bar ≤55%. Command tests: picker intents (OPEN/CREATE_DOCUMENT, json, local-only, title), cancel, real FORMAT/PROVIDER/STORAGE failures, real blocked-provider worker + Cancel interruption, busy refusal, exact staged-byte export + Done, row select/Apply-disabled/recreation/real Apply refusal, Cancel/Back, lost session without replay, **wide rail** (Saved checked+selected+state description, Visit starts VisitActivity without finishing, Saved starts AddressBookActivity and finishes, no rail on phone).
- Fixture seams: Export-ready, Preview*, Applying, Done states are written to the coordinator `Session` (no Realm on host); preview built by the production classifier from synthetic unmanaged records; nothing else faked.
- Not run: device/emulator/androidTest/compile of androidTest, full JVM, release.

## 4. Images opened and comparison
Originals opened: B `addressbook_transfer__phone-light`, `__phone-font200-light`, `__tablet-light`, `_status__phone-light`; E round-6-light `transfer__phone-light`, `_export__`, `_done__`, `__tablet-light`.
Current opened (final run unless noted): `clear-light-en-phone-preview`, `clear-light-en-phone-idle`, `zorro-light-en-phone-preview-tall` and `clear-light-ru-compact320x480-font200-preview`, `zorro-light-en-wide-preview` (pre-correction run, identical layout), `clear-light-en-wide-preview` (final: rail present).
Comparison: B tablet — rail with Saved selected, export/import cards, tinted tiles, right-hand row card, pinned Selected/Import/Cancel bar now match the original composition; phone matches cards/tiles/bar/banner; E matches ink buttons, shadowed 8 tiles, serif heading, checkbox rows with bold state label + mono URL, outlined Apply/Cancel, wide two-column. Intentional differences: no mock file name or sample data; B shows 6 tiles + "ignored fields" line (original: sentence); E done is a labeled bubble + button.
Weaknesses seen: at 320x480@200% (ru) the banner + pinned bar leave a small scroll window (reachable); B's two action cards stay above the preview on phones (as in the original). Not opened: dark, cs/es images, E export/done/error/slow PNGs and ~520 others (assertions only).

## 5. Preservation, unresolved items
Preserved: all commands/ids/intents/extras, retained-session/no-replay, exact row text order/tags/256-char bounds/`(null)` markers, exact ms timestamps (now beside a localized date), all localized warnings, cancel/admission semantics, language handling, existing navigation authority (rail uses shared commands).
Unresolved/limits: (1) device test edit uncompiled; (2) compact-window cramping above; (3) real preview/Apply-success/export-ready flows need Realm → device only; (4) cs/es/ru copy (incl. Time label) unreviewed by a speaker; (5) `transfer_preview_empty` exists only in w600dp (null-checked); (6) E has no rail in the original, so none added; (7) most generated images not opened.

## 6. Implementer correction check (brief, not a score or PASS claim)
After the root's correction: restored the original B tablet rail with truthful Saved selection, replaced the raw epoch with localized time + exact ms, re-examined every earlier incompatibility against the SPEC text (none stands), reran focused tests/assemble/lint on the final source, regenerated hashes and renders.
