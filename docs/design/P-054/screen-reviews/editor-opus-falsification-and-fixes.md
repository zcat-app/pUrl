# Editor (AddressBookDetailActivity): falsification and correction pass, B Clear + E Zorro

Date: 2026-10-24. Implementer: Claude Opus 5.5 (medium). Scope: the editor Activity and its own dialogs and states only. This is
one bounded pass. It contains no self-score, no new verdict and no promotion. The independent **REWORK** verdict in
`editor-opus-experiment-review.md` stands. Workspace: `.scratch/p054-editor-opus-recovered-20261024` (persistent, no nested Git).
Evidence: `.scratch/P-054-editor-falsification/`. Host only: no emulator, phone, ADB, device, network or instrumentation was used.

## 1. Recovery proof (completed before any correction)

- **Inputs:**
  - Transcript: canonical `.scratch/P-054-layout-rounds/editor-opus-design-experiment.jsonl` (session `376b6e9e…`).
  - Baseline manifest: `parallel-editor-baseline-manifest.json` (2141 files).
- **Baseline check:**
  - All 2141 manifest entries exist in the workspace.
  - Exactly 4 differ: the accepted parallel Saved files `AddressBookActivity`, `AddressRecycleAdapter`, `TopicFlowLayoutManager` and `ActualSavedPopulatedHostTest`. They were left untouched.
  - The editor Activity, both editor layouts and `values-ru/strings.xml` match the manifest.
- **Method:** `tools/replay_recovery.py` re-applied **only** the recorded file mutations, in their original order:
  - Writes #49/#51/#52/#60/#62.
  - Edits #63/#64, each asserted to match exactly once.
  - Heredoc file bodies from #54/#55/#56.
  - The string generator in #56.
  - Asserted sed equivalents of #58/#78.
  - Python patches #69/#74/#76.
  - The handoff append #100.

  No build, test or delete command was replayed. Journal: `recovery/replay-journal.txt`.
- **Result:** all **14/14** final hashes are identical to the transcript's `sha256-after.txt` output (`toolu_01LZtz6rGpsypo6fVFDPnCNe`). Files:
  - `recovery/sha256-after-original-transcript.txt`
  - `recovery/sha256-check.txt` (all OK)
  - `recovery/recovered-reviewed-copy/` (byte copies)
  - `recovery/recovered-vs-baseline.patch` (1593 lines, the same line count as the original patch)
- **Other recovered documents:**
  - The recovered implementation handoff `editor-opus-experiment-implementation.md` was rebuilt from Write #49 plus append #100. No original hash exists for it, so it is reconstructed text, not hash-verified.
  - The review was copied verbatim from canonical, with matching sha256 `ae916ed8…`.
- **Portability:** the recovered code writes renders to a relative path (`build/actual-editor-renders`) and contains no `/tmp` path. Only the historical handoff text names `/tmp/p054-opus-editor-experiment-20261024`. No portability fix was needed.
- **Evidence lost:** the original run1–run5 renders, logs, JUnit XML, lint SARIF and baseline tree are gone with `/tmp`. Their results survive only as transcript text (9 tests / 0 failures; assembly and lint PASS). I did not recreate them. All images and logs below are new runs on the current host.

## 2. Per-claim falsification

Notes on method:
- "Tap" means a real DOWN/UP `MotionEvent` dispatched through the window root after scrolling the control into view. This exercises hit testing, the enabled state and the queued click (`ActualEditorFalsificationHostTest.tap`).
- "Listener directly" means `performClick`.
- Facts files: `facts-before1/` (recovered source) and `facts-final/` (corrected source).

### F1: Save, and in B also Visit/Copy, disabled while a non-empty URL is invalid. Outcome: **PARTLY (unresolved product decision; gating left unchanged)**

**Source facts:**
- Baseline: Save `setEnabled(storageAvailable)`. Visit/Copy were enabled whenever shown (Edit with storage available). Each command refused at press time through `validate()`/`validateUrl()`.
- Current: `linkBlocked = !url.isEmpty() && !BookmarkUrlValidator.isValid(url)`.
  - Save is disabled when `linkBlocked` (both skins).
  - B also disables Visit/Copy.
  - An empty URL leaves Save enabled, so pressing it reports both required errors.
- Both original designs draw exactly these states:
  - B `addressbook_edit__phone-light` (round 6): locked Visit, Copy link and Save changes, with "Fix the link above to save, visit or copy it."
  - E `addressbook_edit__phone-dark` (round 6): dashed hourglass "waiting" Save, with Visit and Copy URL enabled.

**Host matrix** (`f1-action-matrix.tsv`; 2 skins × Add/Edit × name empty/named × URL empty/invalid/valid × 3 commands):
- **Root's claim "no successful operation is lost" survives.**
  - `linkBlocked` is the same pure predicate under which `validateUrl()` refuses.
  - Each disabled command was also invoked through its listener directly. Every one refused: no Activity started, the clipboard was unchanged, the screen did not finish, the DAO was not reached.
  - A real tap on a disabled control did nothing.
- **Confirmed user consequence: missing-name feedback is deferred.**
  - Counterexample: Edit, empty name, invalid URL.
  - A tap on the disabled Save gives `nameError=false`. The baseline-equivalent listener gives `nameError=true`.
  - The name requirement is reported only after the link is fixed.
- **Accessibility:** a disabled Save reports `a11yEnabled=false, a11yClickable=true`. The reason row is a separate polite live-region text.
- **Skin difference:** for the same state, B Visit/Copy are disabled, while E keeps them enabled; tapping them refuses with the URL error that is already visible.

**Spec:** D-2 says "Copy/Visit validate only the URL. Existing action availability is retained."
- Read literally, availability changed: baseline commands were enabled and refused on press.
- A narrower reading is possible: "availability" means which actions exist per mode.
- This is a genuine conflict between the design and the spec, not an implementation bug.
- No spec amendment is authorized, so the gating, the designs and all features are unchanged. The options are in §4.

### F2: B's Add-mode reason names absent Visit/Copy. Outcome: **CONFIRMED → fixed**

- **Before** (`facts-before1/f2`): `en add visit=false copy=false "Fix the link above to save, visit or copy it."` The check failed.
- **Fix:** a new `editor_save_reason_add_clear` in all four locales ("Fix the link above to save it.", plus cs/es/ru). Selected when `!editMode`.
- **After:** Add shows the new text in all 4 locales. Edit still uses the original design sentence.

### F3: B error banner double padding; Czech action wraps to 4 lines; spacing rated 4 vs 5. Outcome: **CONFIRMED (padding) → fixed; Czech 4-line PARTLY**

- **Cause:** the inner `android:padding="16dp"` inside `B.Card.Error`, which already inherits `contentPadding=@dimen/b_card_pad` (16dp).
- **Before:** start, top and end insets were each **32.0dp**. Every original B error container uses 12–16dp.
- **Fix:** removed the inner padding.
- **After:** start, top and end insets are 16.0dp in every locale on phone and compact.
- **Czech:** "Otevřít existující uložený odkaz" now wraps to **3 lines** on compact 200% (the same as en).
- **Additional observation:** ru wraps to **5 lines (174dp)** on compact 200%. It is fully drawn and reachable (not clipped, 48dp target). I left it unchanged and record it as a remaining compact-200% space cost, not a defect.
- The review's "spacing 4 vs 5" refuted the broad "no lower" claim for this one state. That claim is now addressed only for the inset itself; I give no new rating.

### F4: conflict remains after URL edits; Open existing targets the old URL; navigation stacks editors. Outcome: **PARTLY → misleading control fixed**

- **Stale banner: REFUTED as a regression.**
  - Baseline never cleared `storageError` on edits.
  - The banner is the record of the refused save and is kept unchanged.
- **Open existing after editing the URL: CONFIRMED misleading.**
  - Counterexample (`facts-before1/f4`): conflict on `TOR_BLOG`, then the URL is edited to `OTHER`. `openExistingShown=true`.
  - The banner says "This URL already belongs…", yet the button opens a record whose URL is no longer the visible one.
  - **Fix:** `renderOpenExisting()` shows the button only while the visible URL equals `conflictUrl`. It is recomputed on every URL change, on restore and on recreation. `conflictUrl` itself is still kept and saved.
  - **After:** both skins hide the button for another URL and show it again for the conflicting URL. It survives recreation. A real tap opens exactly `EDIT_URL_DETAIL=TOR_BLOG` with `EDIT_EXISTING`, and this draft stays. Recreating with another URL keeps it hidden.
- **Stacking: REFUTED as a defect.** Each Open is an explicit forward navigation that keeps this draft underneath, as documented. Back unwinds the stack. Double-tap timing is UNVERIFIABLE on the host and is generic to every launching button in the app.

### F5: the selected B Saved rail item is clickable with no action, a possible accessibility issue. Outcome: **original claim REFUTED; a different defect CONFIRMED → fixed**

- **Claim refuted:**
  - In `AppearanceActivity.bindCommands`, every rail screen's selected destination is clickable with no action (`if (!selected) startActivity…`).
  - Standard `RadioButton.toggle()` does nothing on an already-checked button.
  - The baseline editor had no rail.
  - After the fix, a tap on Saved starts nothing and Saved stays checked.
- **New concrete defect:**
  - **Before** (`facts-before1/f5`), the rail reported `checked=false` (only `selected=true`, state "Selected").
  - Cause: `bindCommands` unchecks Saved, because the editor is not `AddressBookActivity`. `RadioGroup` keeps the last id, so `markSavedDestination`'s `radio.setChecked(true)` is undone by the group's own listener.
  - Effect: the `b_nav_label` `state_checked` primary label colour was not drawn, and AccessibilityNodeInfo reported the item as not checked.
- **Fix:** `group.clearCheck(); group.check(R.id.nav_saved)`.
- **After:** `checked=true`, `labelColor` equals `b_primary` (#2644b0), and it stays checked after its own tap. The `edit-invalid-clear-light-en-wide` render shows the primary "Saved" label.
- **Out of scope (not changed):** a tap on another destination (Clean) checks that radio in this screen's rail (`cleanChecked=true savedChecked=false` afterwards). This behaviour is shared by every rail screen through `AppearanceActivity`, so it is not editor-specific.

### F6: cs/ru titles wrap to 3 lines (~130dp) on compact 200%. Outcome: **CONFIRMED (worse than reported) → shorter clear titles**

- **Before** (`f6-compact-title.tsv`, 320×480 at 200%), for B:

  | Title | Lines | Header | Viewport left |
  |---|---|---|---|
  | ru Edit "Изменить сохранённую ссылку" | **4** | **182dp** (38% of 480) | 298dp |
  | ru Add | 3 | 137dp | — |
  | cs Edit "Upravit uložený odkaz" | 3 | 137dp | — |

  E ru: 3 lines.
- Nothing was clipped or unreachable, so reachability is not the defect. The defect is the fixed header's share of the window.
- **Fix:** shorter clear titles:
  - cs: "Přidat odkaz" / "Upravit odkaz"
  - ru: "Добавить ссылку" / "Изменить ссылку"

  The context (Saved rail and route, "Delete this saved link", "Save link") still identifies the saved link. en and es are unchanged.
- **After:** B cs/ru headers are 64–92dp (en Edit is 92dp). E cs is 1 line, E ru is 2 lines.
- These strings are also the window's accessible title.
- With the IME open the remaining viewport is UNVERIFIABLE on the host.

### F7: conflicts restored synthetically; `performClick` bypasses the enabled state; real availability not established. Outcome: **CONFIRMED (test gap) → fixed; real CONFLICT result UNVERIFIABLE**

- `ActualEditorHostTest` now uses `press()`, which requires a visible, enabled and clickable control before every user command:
  - Delete entry, Cancel/Delete in the dialog
  - Save, Copy, Visit
  - Chip, Open existing, Back
- The one remaining direct listener call (invalid `ftp:` Copy/Visit) is labelled as such. Next to it, the test asserts that these buttons are pressable only in Zorro.
- The new falsification test taps through real touch dispatch.
- Conflict scenes still enter through production saved-state restoration with a synthetic bundle. The host cannot produce a real `SaveResult.CONFLICT` without faking the DAO, which I did not do. That remains device-only.

### F8: older tests render the unused legacy delete layout labelled as a current dialog. Outcome: **CONFIRMED → relabelled**

- `address_book_dialog_remove` has no production reference. The editor uses `address_book_editor_delete_dialog`; Saved uses `address_book_delete_dialog`.
- Changes:
  - `ActualSavedEditorTransferNamesHostTest`: frame renamed to `legacy-unused-delete-layout`, with a comment pointing to the real dialogs.
  - `ActualViewerDialogsHostTest`: scenario renamed `saved-delete` → `legacy-unused-delete` (5 occurrences), with a comment.
- These are label changes only. Both classes compiled in the final run. **Neither was executed**: they are cross-Activity render batches, which this pass did not authorize.
- The editor's actual current dialog evidence is `renders-final/delete*` (82 frames). I opened `delete/edit-invalid-clear-light-en-phone`: trash mark, a question naming the record, the consequence, the saved URL, Delete and Cancel.

## 3. Changed files (correction only, applied on top of the recovered source)

Patch: `.scratch/P-054-editor-falsification/correction.patch` (368 lines, `pre-fix-copy/` → `final-copy/`).

| File | Before sha256 | After sha256 |
|---|---|---|
| `ui/addressbook/AddressBookDetailActivity.java` | 408990a3…6f8f | ce345f3e…58d8 |
| `res/layout/address_book_detail_activity.xml` | f7409acd…70e3 | abca7d76…3104 |
| `res/values/editor_design_strings.xml` | 518025f6…26bc | c69e8877…2ed2c |
| `res/values-cs/editor_design_strings.xml` | aa0ed1ea…4fc0 | 22142921…5e5e |
| `res/values-es/editor_design_strings.xml` | 53f5e5c8…426 | a82a63c1…e9a |
| `res/values-ru/editor_design_strings.xml` | 87ab40e2…a1bb | 46884edf…dd4 |
| `appearanceHostTest/…/ActualEditorHostTest.java` | 6523540b…c4 | fd97683a…2ad4 |
| `appearanceHostTest/…/ActualSavedEditorTransferNamesHostTest.java` | b522a4bf…d2d5 | 4fe1317d…c6 |
| `appearanceHostTest/…/web/ActualViewerDialogsHostTest.java` | d6d312a2…c525 | 44558af0…bec6 |
| new `appearanceHostTest/…/ActualEditorFalsificationHostTest.java` | (85c74a63… at the before-fix run) | ae1c4df6…53ac |

Full hashes: `final-hashes.sha256`.

**Unchanged:**
- The DAO, validator, `DestinationLabels`, `RequestUtils`, `ScreenCapturePolicy` and `AppearanceActivity`.
- The E layout, both delete dialogs, the chips and the drawables.
- The SPEC and the Saved screen files.

**Preserved:**
- Command, DAO and key authority: `edit(originalUrl, draft)` / `create`, original-key Delete, URL-only Copy/Visit.
- Viewer routing, recreation keys, lifecycle and screen protection.

## 4. Unresolved product decision (F1). Gating left as designed; none of these is chosen

1. **Keep the designs; user rules that D-2 permits this.** Accept that presentation-disabling a command that can only refuse is allowed under D-2. This needs your explicit ruling or amendment. The consequence: the name-required error is deferred until the link is valid.
2. **Keep every command enabled.** Keep the error stroke and reason, and keep the locked/waiting look as a visual hint only. Availability is exactly as before. This departs from the design's disabled semantics, and an "enabled but looks locked" control may itself mislead.
3. **Make E's behaviour the rule.** Save waits; Visit/Copy are re-enabled in B too. This still changes Save's availability and departs from B's mock.

## 5. Host checks (final source; source hashes verified unchanged after every command)

| Run | Command | Result |
|---|---|---|
| before1 | `run-host.sh before1 ActualEditorFalsificationHostTest` (recovered source + new test) | 6 tests, **4 failed** as reproductions: F2, F3 (32dp), F4, F5 (checked=false). F1 and F6 recorded. Log: `logs/before1-*`. |
| after1 | Falsification + `ActualEditorHostTest` | 15 tests, 1 failed: F5, caused by my own test ordering (the Clean tap happened before the reading). Test corrected; production unchanged. |
| final | Falsification + `ActualEditorHostTest` | **15/15 pass** (6 + 9). XML in `logs/final-results/`, renders in `renders-final/` (546 PNG), facts in `facts-final/`. |
| final | `:app:assembleDebug :app:lintDebug` | **BUILD SUCCESSFUL**, `exit 0` (`logs/final-assemble-lint.log`, `final-lint.sarif`). |

- Every Gradle call went through `parallel-host-gradle.sh`: offline, one worker, 2 GiB, the shared flock, a 3600s timeout.
- **Lint:** the SARIF has 980 results, none at error level. 21 are in editor files, all in the rule categories already present in the recovered build1 listing (UseCompatLoadingForDrawables, UseCompoundDrawables, NestedWeights, UnusedResources for strings not used by the active skin, …). The new `editor_save_reason_add_clear` is not flagged.
- **Images I opened myself:**
  - Originals: B edit phone-light; E edit phone-dark and edit_conflict phone-dark.
  - Current: `conflict-clear-light-en-phone` (16dp banner), `conflict-full-clear-light-cs-compact`, `edit-invalid-clear-light-en-wide` (rail Saved checked), `edit-invalid-clear-light-ru-compact` (2-line title) and the B delete dialog (en phone).

## 6. Remaining limits

- **Not verifiable on the host:** real Realm commit, CONFLICT and MISSING results; IME and insets; TalkBack speech; secure window; device fonts.
- **Not run:** `BookmarkEditingActivityTest` (a device test) and the two relabelled cross-Activity host batches.
- **Space cost left as is:** the ru Open-existing button wraps to 5 lines on compact 200%.
- **Shared, out of scope:** after tapping another rail destination, that radio stays checked in the screen left behind. This is `AppearanceActivity` behaviour shared by every rail screen and was not changed.
- **Gating:** F1 needs a user decision. The REWORK verdict stands, and no new review was run.
