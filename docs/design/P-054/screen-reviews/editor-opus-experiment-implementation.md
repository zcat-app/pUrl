# P-054 Editor (AddressBookDetailActivity) — Opus 5.5 experiment implementation handoff

Implementer: Claude Code Opus 5.5, medium effort, fresh context. Isolated copy
`/tmp/p054-opus-editor-experiment-20261024` only. Not a review; no self-score.
Evidence: `.scratch/P-054-editor-opus-experiment/`.

## 1. Pre-coding inventory (written before any source edit)

### 1.1 Activity, entry points and owners (source-traced)

| Item | Source fact |
|---|---|
| Activity | `ui/addressbook/AddressBookDetailActivity` extends `AppearanceActivity` (skin/mode pinned per window; `setContentView` picks `e_` variant for Zorro, wraps with status band + deferred-appearance notice, binds `nav_*` ids). |
| Entry: Add | Saved list `add_address` → no extras (empty Add). Viewer/other callers → `EDIT_URL_DETAIL` (+ optional `EDIT_URL_NAME`) without `EDIT_EXISTING`: prefilled Add, or silently Edit if `UrlRecordDao.findByUrl` finds the record. |
| Entry: Edit | Saved row/menu/pane `edit()` → `EDIT_URL_DETAIL` + `EDIT_EXISTING=true`. Missing record → draft from extras + `address_book_missing_original` banner, still Edit mode with original key. |
| Storage read | `UrlRecordDao.findByUrl` (detached copy). `AddressBookException` → `storageAvailable=false`, `address_book_unavailable`. |
| Save command | `validate()` (name non-empty + `BookmarkUrlValidator`), then `UrlRecordDao.edit(originalUrl, draft)` or `create(draft)`; `SAVED`→finish; `CONFLICT`→`address_book_url_conflict`; `MISSING_ORIGINAL`→`address_book_missing_original`; exception→`address_book_save_failed`. Draft retained on every refusal. Topic trimmed; name/url/description exact. Timestamp = now only in the saved draft. |
| Copy | Edit mode && storage available only. `validateUrl()` only (no name). Clipboard = exact visible URL. Toast: `url_copied_private` when Protect screen content is on, else `copied_clipboard` with URL. |
| Visit | Same availability; `validateUrl()`; `RequestUtils.viewerIntent(this, visibleUrl)` (I2P → `I2pVisitActivity`, else `WebActivity` with `URL_TO_LOAD_IN_WEBVIEW`). No save. |
| Delete | Edit mode && storage available. Dialog (owned by this Activity) names `originalName` or `originalUrl`; Yes → `UrlRecordDao.deleteAddress(originalUrl)` (original key, never the draft URL) → finish; exception → dismiss + `address_book_delete_failed` banner. No/cancel/outside → dismiss. `onPause` dismisses; dialog is not restored after recreation. Shown through `ScreenCapturePolicy.showDialog`. |
| Destination label | `DestinationLabels.destination(visible URL)` recomputed on every edit (Web / Onion service / I2P · Eepsite / Invalid or unsupported). Local only. |
| Recreation | `onSaveInstanceState` keys `bookmark.edit/originalUrl/originalName/available/name/topic/url/description/storageError/nameError/urlError`; `onCreate` restores mode before draft; `onRestoreInstanceState` re-applies draft after widget restoration. |
| Screen protection / locale | `ScreenCapturePolicy.attachActivity`, dialog via `showDialog`; `attachBaseContext(updateBaseContextLocale)` (plus AppearanceActivity's pinned uiMode). |
| Back | App-bar back → `OnBackPressedDispatcher` → finish (draft discarded, as before). |

### 1.2 States

Add (empty) · Add prefilled · Edit (loaded) · Edit with missing original · storage
unavailable (Save disabled, Visit/Copy/Delete hidden) · name error · URL empty error ·
URL invalid/unsupported error · Save conflict · Save missing original · Save failure ·
Delete confirmation · Delete failure · recreation of each draft/error state.

### 1.3 Original-feature → production map (B = Clear cards, E = Zorro)

| Original design feature | B source | E source | Production plan |
|---|---|---|---|
| App bar: back + title | `screen_addressbook_edit` (Text.AppTitle) | ink masthead `bg_header`, ring back, BarTitle | Keep per-skin bars; title Add vs Edit ("Add/Edit saved link"). |
| Delete entry | red trash icon in app bar (`cd_ed_delete`) | full-width Danger "Delete saved link" at end of form | Same id `remove_address`, per-skin placement. |
| Fields | Outlined `TextInputLayout` (`Field`) with floating labels Name / Topic / Link / Description (optional) | Label above + `TextInputLayout` (theme `E.Widget.Purl.TextInput`) Name / Topic / URL / Description (optional) | TextInputLayout + TextInputEditText keeping ids `add_name/add_topic/add_url/add_description`. Names/URLs wrap (no newline insertion into name/topic/URL). |
| Topic suggestions from actual local topics | helper "Pick an existing topic or type a new one." + checkable chips, selected = check + primary container | "Existing topics" + ChipGroup filter chips (check) | New: `UrlRecordDao.findAllTopics()` (read-only, distinct, non-blank, trimmed); chip selects topic text; checked state follows the typed topic. Hidden when none or read fails. |
| URL error | 2dp error stroke, red label, start link icon, end error icon, red reason | URL label turns cut colour, `bg_field_error` stroke, warning icon + bold "Error: …" | Live validation of non-empty URL; existing localized error strings kept (`add_url_error`). Name error uses the same field treatment. |
| Meta line | "Saved <time> · Destination: <label>" | (no meta drawn) | B: meta + `address_destination`; E: destination row with kind icon under URL + "Saved <time>" line (Edit). Required by D-2 in both. |
| Save gating + reason | sticky footer: Save changes; locked (lock icon, disabled container) while link invalid; info reason "Fix the link above to save, visit or copy it." | Save waits: dashed Off button with hourglass + "Fix the URL to save. Your edits stay here." | Save disabled only when non-empty URL is invalid (Save would only refuse) or storage unavailable (with storage reason). Empty fields still use the original Save-time errors. |
| Visit / Copy | outlined pair; locked with lock icons while invalid | outlined Visit (globe) / Copy URL (copy), described | Edit mode && storage only (unchanged availability). B locks both with the same reason when URL invalid; E keeps them enabled (as drawn) and clicking shows the URL error. |
| Storage refusals (conflict/missing/save failed) | error banner (`Card.Error`) | `bubble_banner_stop` "Not saved" + message, edits kept | Banner with title (Not saved / Not deleted / Address book unavailable) + existing message. |
| Open the existing saved link (conflict) | — | outlined bookmark button under Save | Both skins: opens this editor for the conflicting URL (`EDIT_EXISTING`), current draft retained beneath. Read-only navigation; no DAO write. |
| Delete confirmation | centred trash, "Delete “name”?", consequence, mono URL, Danger filled Delete + text Cancel | "Your choice · Cannot be undone" kicker, serif question, name+URL well, consequence, rule, Danger/Outlined pair | New editor-owned dialog layouts (legacy `address_book_dialog_remove` untouched; Saved's `address_book_delete_dialog` untouched). Identity = original key. |
| Wide | B: rail (Saved selected) + 600dp column + sticky footer | E: centred column | B includes `b_part_rail_saved` (visible ≥600dp), Saved marked selected locally. |
| Large text / compact | B font200: sticky footer | E font200 | Compact (short height at ≥130% text) moves B footer into the scroll so fields stay reachable. |

## 2. Implementation (after the inventory above)

### 2.1 Changed files (only these; patch `.scratch/P-054-editor-opus-experiment/editor-opus-experiment.patch`)

Baseline copies/hashes: `.scratch/P-054-editor-opus-experiment/baseline/` (`sha256-before.txt`, full `tree/`).
After hashes: `.scratch/P-054-editor-opus-experiment/sha256-after.txt`.

| File | Before sha256 | After sha256 |
|---|---|---|
| `ui/addressbook/AddressBookDetailActivity.java` | 1ad3af65…440e | 408990a3…6f8f |
| `res/layout/address_book_detail_activity.xml` (B) | eba8c7ae…879f | f7409acd…70e3 |
| `res/layout/e_address_book_detail_activity.xml` (E) | 49b838af…7fbc | e6d87f7d…25c0 |
| new `res/layout/address_book_editor_delete_dialog.xml` / `e_…` | — | 78b3798f… / 77052c52… |
| new `res/layout/address_book_editor_topic_chip.xml` / `e_…` | — | b958aa05… / 5b0755fe… |
| new `res/color/b_editor_chip_text.xml` | — | c0107b82… |
| new `res/drawable/e_editor_button_off_outline.xml` | — | a950936c… |
| new `res/values{,-cs,-es,-ru}/editor_design_strings.xml` | — | 518025f6… / aa0ed1ea… / 53f5e5c8… / 87ab40e2… |
| new `appearanceHostTest/…/ActualEditorHostTest.java` | — | 6523540b… |

Not changed: DAO, validator, `DestinationLabels`, `RequestUtils`, `ScreenCapturePolicy`, `AppearanceActivity`, SPEC,
any Saved-list resource (`address_book_delete_dialog*`, adapters), and the legacy `address_book_dialog_remove*` layouts
(now unused by production; still inflated by `ActualViewerDialogsHostTest` "saved-delete"). Legacy strings
(`add_name`, `clipboard`, …) were left in place, not deleted.

### 2.2 Command / authority preservation

- Save: unchanged `validate()` → `UrlRecordDao.edit(originalUrl, draft)` / `create(draft)`; same SaveResult mapping, same
  draft retention, topic trim, exact name/URL/description, timestamp only in the saved draft. CONFLICT additionally
  remembers the draft URL (`bookmark.conflictUrl`, saved/restored) for **Open the existing saved link**, which only starts
  this editor with `EDIT_URL_DETAIL`=that URL + `EDIT_EXISTING` (read via `findByUrl`; no write).
- Copy/Visit: unchanged listeners, availability (Edit && storage available), URL-only `validateUrl()`, exact visible
  URL, private/plain toast, `RequestUtils.viewerIntent` (I2P owner vs WebActivity). Listeners still validate when invoked
  while a button is drawn disabled.
- Delete: same original-key `deleteAddress(originalUrl)`, finish on success, dismiss + banner on failure, onPause dismissal,
  `ScreenCapturePolicy.showDialog`. Dialog names the saved record (name, or URL when blank) and shows the original URL.
  Correction found by the host test: a queued cancel callback of a previous dialog could dismiss a newer one; the cancel
  listener now only resets its own dialog.
- Read seams (package-private): `readRecord(url)` → `findByUrl`, `readTopics()` → `findAllTopics()` (new read for
  suggestions: non-blank, trimmed, distinct; failure hides suggestions only). Writes have no seam.
- Recreation: all original keys kept; added `bookmark.timestamp`, `bookmark.conflictUrl`. Errors re-render with field strokes.
- Locale/attachBaseContext, `ScreenCapturePolicy.attachActivity`, Back (finish, no save) unchanged. Window title now set
  to Add/Edit title (accessible window name).
- Save gating (presentation of an existing refusal): Save is disabled only when a **non-empty** URL fails
  `BookmarkUrlValidator` (pressing would only refuse) or storage is unavailable (as before), each with a visible reason.
  Empty name/URL keep the original press-time errors. B also locks Visit/Copy link while the link is invalid (as drawn);
  E keeps them enabled as drawn and pressing shows the URL error. The URL is validated live; an empty URL keeps only an
  "empty" error a command produced. Name error clears when a name is typed.

### 2.3 Original-design features implemented (beyond §1.3 plan, as built)

B: outlined `B.Field` inputs with floating labels; link start icon; 2dp error stroke + red label + non-clickable end error
mark (decorative; reason text is the live region); helper + checkable topic chips (check + primary container); Saved/
Destination meta; outlined Visit/Copy link with lock look when invalid; sticky footer on `b_surface_low` with lock-look
Save changes / Save link and info reason; app-bar red trash; wide rail with Saved selected (selected destination is inert,
as AppearanceActivity's convention); `B.Card.Error` banner with error icon, title, message and the conflict button.
E: ink masthead; `bubble_banner_stop` banner with block icon + "Not saved"/"Not deleted"/"Address book unavailable";
labelled fields; Existing topics filter chips; URL label turns cut colour, 3dp cut stroke, warning row with bold error;
destination row with kind icon (globe/tor/i2p/warning) under the URL (required by D-2 though not drawn in E); "Saved …";
Save with check icon, waiting look = page fill, hourglass icon, dashed outline (foreground, reversible) + hourglass reason;
Open the existing saved link (bookmark icon); Visit (globe) / Copy URL (copy) with descriptions; full-width Danger
"Delete saved link". Dialogs: B centred trash/question/consequence/mono URL/Danger Delete/text Cancel; E kicker, serif
question, name+URL well, consequence, rule, Danger/Outlined pair; both transparent window ≤420dp, scrolling.

## 3. Commands and results (all via `parallel-host-gradle.sh` from the isolated root)

| Run | Command | Result | Evidence |
|---|---|---|---|
| run1 | `-PpurlAppearanceHost=true :app:testDebugUnitTest --tests '…ActualEditorHostTest'` | FAILED: test compile (`text(View,…)` given an Activity; wrong `I2pVisitActivity` package). Main compiled. | `logs/run1-*` |
| run2 | same | 9 run, 8 failed: generated-id lookup in test `describe()`, visibility asserted before re-layout, stale delete-cancel callback | `logs/run2-*` |
| run3 | same | 4 failed: **production NPE** in compact-200% footer move (detached footer children looked up in window) | `logs/run3-*` |
| run4 | same | 1 failed: B conflict button clipped (3-line max) at cs/compact/200% | `logs/run4-*`, `renders-run4/` |
| run5 | same | **9/9 passed** (58 s) | `logs/run5-*`, `renders-run5/` |
| build1 | `:app:assembleDebug :app:lintDebug` | BUILD SUCCESSFUL; lint 0 errors in editor files; warnings: UseCompatLoadingForDrawables (3), UseCompoundDrawables (7), DisableBaselineAlignment, NestedWeights, Overdraw, UnusedResources for `e_*`/Zorro strings reached only through `getIdentifier`/runtime skin choice | `logs/build1-*` |

Final source hashes equal run5 and build1 inputs (`sha256sum -c` clean). Not run: whole JVM suite, release, test APK,
any device/emulator/connected test, `ActualSavedEditorTransferNamesHostTest` (it inflates the changed B layout and may
need updating by its owner), `ActualViewerDialogsHostTest`.

### 3.1 Host test matrix (`ActualEditorHostTest`, real Activity)

- Visual + assertion matrix (B/E × light/dark × en/cs/es/ru × phone 411×891 / 200% / compact 320×480 at 200% / wide
  900×600): `edit-invalid` (+Delete dialog open/cancel), `conflict` (production restore path, synthetic bundle),
  `add-required` (press Save on empty Add). 64 window + 64 full-form renders each; 64 dialog renders (+18 full).
- Global checks per render: every visible view inside the window horizontally; outside-scroll views inside vertically;
  form views end inside the scrolled form; every non-edit TextView has real glyphs per code point, no ellipsis, no vertical
  clipping; every clickable focusable control ≥48dp with an accessible name; dialog contents inside panel, actions ≥48dp,
  dialog root scrolls.
- Command paths (B/E light/dark): Copy exact visible URL with private toast and empty name; Visit → WebActivity with
  URL extra; I2P edited URL → `i2p.I2pVisitActivity` + Eepsite label; invalid URL → no Visit, clipboard untouched, error;
  cleared URL → no stale error, Save enabled, press shows both required errors; real DAO Save failure (en/ru) keeps draft
  with "Not saved"; Delete identity (original name/key after draft edits), cancel, real DAO delete failure → "Not deleted",
  draft kept; real read failure (en/es, phone/200%) → unavailable banner, Save disabled + reason, Visit/Copy/Delete/
  suggestions hidden; missing original stays Edit with Delete; recreation keeps draft, chip-selected topic, Edit mode,
  conflict, invalid-URL gating; Open existing → editor intent for the conflicting URL, draft stays; Back finishes.

### 3.2 Images opened and compared (current vs original round 6)

Opened originals: B `addressbook_edit__phone-light/-dark/-font200-light/-tablet-light`, `addressbook_delete__phone-light`;
E `round-6/addressbook_edit__phone-dark`, `addressbook_edit_conflict__phone-dark`, `addressbook_delete__phone-dark`,
`round-6-light/addressbook_edit__phone-light`, `__tablet-light`, `addressbook_edit_conflict__phone-font200-light`,
`addressbook_delete__phone-light`. Opened current: `edit-invalid` B light en phone, B light en wide, B light ru 200%,
B dark cs compact, E dark en phone, E light cs compact full; `conflict` E light en phone, E dark ru wide, B light cs compact
full; `add-required` B dark es phone; `unavailable` B light es 200%; dialogs B light en, E dark ru.
Observed: compositions, components, colours, icons, chip/field/button states and dialog structure follow the originals.
Differences: host renders omit the status-bar band/insets; B error wording keeps the app's localized
`error_add_not_valid_url` ("Error: Enter a valid HTTP or HTTPS URL with a host.") instead of B's mock sentence (keeps the
existing localized, device-tested message); timestamps use the app's `dd.MM.yy HH:mm:ss`; B delete body says "this device"
instead of "this phone".

## 4. Remaining limits / incompatibility notes (for the reviewer, not resolved by me)

1. Save gating while a non-empty URL is invalid is a presentation of an always-refused command (D-2 "existing action
   availability" read as visibility of Visit/Copy/Delete, which is unchanged). If the user reads D-2 as forbidding any
   disabled state, the option is: keep Save enabled with the reason row only.
2. E's original edit mock draws no destination label; D-2 requires it, so E shows a destination row under the URL.
3. "Open the existing saved link" exists only in E's mock; added to both skins (same capability per U-3.4). It stacks a
   second editor over the retained draft.
4. At 200% in cs/ru the B/E titles wrap to 3 lines on compact 320×480, consuming ~130dp; the form still scrolls and B's
   Save moves into the form there (sticky elsewhere). No autosizing was applied.
5. Wide B rail: Saved is shown selected and is inert in the editor (Back returns to Saved); other destinations use the
   shared AppearanceActivity navigation and leave this editor in the task.
6. Not verified: real Realm commit/CONFLICT/MISSING results, IME/inset behaviour, TalkBack speech, real device fonts,
   secure-window behaviour, device `BookmarkEditingActivityTest` (ids/strings it asserts were kept:
   `add_name_error`, `add_url_error`, `address_storage_error`, `address_destination` text = label, `add_save` disabled when
   unavailable).
7. Lint UnusedResources reports for `e_*` layouts/Zorro strings are false positives of the runtime `e_` lookup, matching
   other `e_` screens.

## 5. Implementer correction check (brief, not a review)

Re-read the final diff for command paths and state keys; confirmed no DAO/validator/route call changed, no shared file
changed, cancel-listener guard and detached-footer fix present, final hashes equal tested/built inputs. No pending
background command remains.
