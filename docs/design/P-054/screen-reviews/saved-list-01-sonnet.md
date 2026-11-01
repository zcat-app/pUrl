# Saved list (AddressBookActivity) — screen handoff 01 (Sonnet 5.5, medium) — CURRENT (revision 2)

**Scope of this file.** Revision 2 completes the whole Activity unit: screen, overflow menu, Delete confirmation (incl. failure and
cancel), states, and the Add/transfer entries. Revision 1 (below, "Historical") is preserved verbatim as the intermediate; where
the two differ, **this section governs**. Intermediate artefacts kept under `.scratch/P-054-layout-rounds/screen-saved-list-01-intermediate1-*`
(handoff, renders, hashes, test result, run3/assemble/lint logs, source tarball).
Baseline `ea1038b…`, worktree uncommitted; host-only, offline, one worker. No SPEC change.

## R2-A. What changed since revision 1

| Item | Revision 1 | Revision 2 (current) |
| --- | --- | --- |
| Transfer entry during storage failure | disabled + hidden (my unapproved restriction) | **restored**: enabled and visible, opens the transfer screen as before (host test clicks it in failure). Only **Add** is disabled+hidden, as in baseline (it was already disabled in failure) |
| Locked “Import bookmarks” row in the error state | present (both skins) | **removed** (see R2-B) |
| Delete confirmation | shared legacy dialog + URL row (legacy wording) | **dedicated designed dialogs** `address_book_delete_dialog` (B) / `e_address_book_delete_dialog` (E) |
| Overflow | platform `PopupMenu` | **own `PopupWindow`** `address_book_menu` / `e_address_book_menu`, named per record |
| Device test string | menu item found by “Remove URL” | `AddressBookPreservationTest` now finds the menu item by `address_menu_delete` (compile-checked only; not run) |

## R2-B. Transfer entry versus the template's Import lock — traced facts

- `BookmarkTransferActivity` offers **Import** and **Export**. Both go through `BookmarkTransferCoordinator`, which catches
  `AddressBookException` and publishes `Failure.STORAGE` (export: `UrlRecordDao.exportAll`; import preview/apply: `importNew`,
  `transferOccupancy`). So the transfer screen **already owns its storage-failure presentation**, and the entry has always been reachable
  during failure (and works if the database has recovered since the list loaded).
- Template: B's error screen locks only Add; E's locks Add **and** Import (lock + reason) and removes the swap icon.
- Decision (no behaviour restriction): keep the entry available. B matches its template (Add locked only). For **E** the locked Import row is
  **not** drawn, because it would label as unavailable a command that the entry still offers and whose own failure handling is real.
- Exact options if the reviewer/user wants the E row: (1) approve blocking the transfer entry in failure (then re-add the row and lock
  `bookmark_transfer`, ~10 lines, previous revision shows it); (2) draw the lock/reason row but leave the entry usable (message must then
  say Import will report the failure, i.e. different copy from the template); (3) keep as is. Not decided here.

## R2-C. Delete confirmation (all selected-design parts now present)

- **B:** 28 dp error-tint trash mark, centred headline `Delete “<name>”?` (record name, URL if unnamed), body “It is removed from Saved on
  this phone. This can’t be undone.”, mono URL, inline failure line (live region), full-width **Delete** (danger, trash icon) over text **Cancel**.
- **E:** “Your choice · Cannot be undone” kicker with info mark, serif heading “Delete this saved link?”, name (bold) + URL in the well,
  consequence copy, error line, 2 dp rule, **Delete** (danger outline + trash) and **Cancel** (outline) side by side, ≥148 dp wide.
- Wording is new localized strings (en/cs/es/ru; routine design copy, no SPEC text): `address_delete_title_clear/zorro`, `_body_clear/zorro`,
  `_kicker`, `_confirm`, `_cancel`, `address_menu_title`. Accurate: the delete is local and permanent; copy says so.
- Preserved: record identity (items[position]), DAO call `UrlRecordDao.deleteAddress(url)`, refresh via `loadTopics`, failure keeps row **and**
  dialog with `address_book_delete_failed`, cancel / outside-touch / `setOnCancelListener` reset, `ScreenCapturePolicy.showDialog`.
- **Shared-resource isolation:** `AddressBookDetailActivity` keeps using `address_book_dialog_remove` / `e_…`. My revision-1 additions
  (URL row, button icon) were **reverted** there, so Detail's dialog is as before this unit. The new layouts are used only by the list adapter.

## R2-D. Overflow menu (original comparison)

Original B: one elevated rounded surface (`bg_dialog`), 240 dp, rows Visit / Copy link / Edit / red Delete… with 24 sp icons, TitleSmall
labels, pane title “Actions for <record>”. Implemented as `PopupWindow` (focusable, outside-touch/Back dismiss, 240 dp capped to screen
−32 dp, elevation, inner ScrollView for short screens at large text) inflating the skin's own menu layout; rows ≥56 dp, ripple, Delete
red (B `b_error`, E `e_cut_text`), pane title set per record. E has no original menu image; its rows use the E panel surface and label style.
Actions unchanged: Visit/Copy reuse Detail's commands with `BookmarkUrlValidator`, Edit = existing row click, Delete… = the single confirmation;
each row dismisses the window first. Not a platform menu any more, so no PopupMenu limitation remains; the **only** limit is that
the host cannot show the window's screen position/shadow, so the menu is drawn standalone.

## R2-E. Current checks (all host-only, offline, `--no-daemon --max-workers=1`)

- `ActualSavedPopulatedHostTest` (`-PpurlAppearanceHost=true`): **5 tests, 0 failures** — `screen-saved-list-01-run5.log`, `…-test-result.xml`.
  Preserved failure: `…-run4-failed-compile-no-popupwindow-shadow.log` (Robolectric 4.17 has no static latest-PopupWindow accessor; test now reads the
  attached window via `WindowManagerGlobal`).
  Adds this revision: menu rows/labels/pane title/click targets; actions copy exact URL, Visit/Edit intents, menu closes after an action;
  Delete dialog identity (name + exact URL, designed B title); **Delete → real production DAO failure on the host → failure line visible,
  dialog stays open, rows kept; Cancel closes, nothing deleted**; transfer entry enabled/visible/opens during storage failure; Add disabled+hidden;
  retry restores Add.
- Renders: populated 64, search 16, empty 32, error 32, delete 32 (shown + failed, 16 each), menu 16 — copied to `screen-saved-list-01-renders-*`.
- `:app:assembleDebug` OK, `:app:lintDebug` OK (warnings only: by-name `e_` layouts report UnusedResources, UseCompoundDrawables, mascot ContentDescription;
  pre-existing B rail/bar DuplicateIncludedIds). Logs `…-assemble.log`, `…-lint.log`.
- Source identity: HEAD `ea1038b1…` + uncommitted tree; 21 file hashes in `…-source-sha256.txt`; nothing edited after the run.
- Images opened this revision (original): `option-b…/round-6/addressbook_{delete,menu,error}__phone-light.png`, `option-e…/addressbook_{delete,error}__phone-light.png`
  (revision 1: others). Current: `-delete/{clear-light-en-phone,clear-light-en-phone-failed,zorro-light-en-phone-failed,zorro-dark-ru-phone}.png`,
  `-menu/{clear-light-en-phone,zorro-dark-en-phone}.png`, `-error/{clear-light-en-phone,zorro-light-en-phone}.png`.
- Not run: full JVM suite, release, any device/instrumentation (so `AddressBookPreservationTest` edit is unexecuted).

## R2-F. Genuine remaining limits

1. E locked-Import row intentionally absent (R2-B options).
2. Dialog/menu drawn standalone on the host: no scrim, window position, system insets, TalkBack, real focus/Back handling of the popup.
3. Delete success path and the DAO read paths are only exercised on a device (existing instrumentation, not run); host proves the production failure path.
4. cs/ru title still 3–4 lines at 200 % on 320 dp (hyphenated, inherent to size); search hint ellipsis in the narrow wide pane.
5. Dedicated dialogs are shown only for the list; Detail's own dialog design belongs to its unit.

## R2-G. Acceptance checklist for the reviewer

- [ ] Transfer button enabled+visible+working in failure; Add disabled+hidden with locked row/reason; Try again works; never “empty”.
- [ ] B and E Delete dialogs match the originals' composition; failure line, Cancel, outside-touch, identity (name + URL) intact; DAO call unchanged.
- [ ] Detail's dialog layouts unchanged from before this unit (compare to `intermediate1-sources.tgz` / branch baseline).
- [ ] Menu is the designed surface with four rows, per-record pane title, red Delete…, no direct Delete on the card.
- [ ] Decide R2-B option for E's Import row.

---

# Historical — revision 1 (kept as written; superseded where it conflicts with the section above)


Scope: `AddressBookActivity` and everything it owns: row adapter, topic-chip adapter, overflow menu, delete confirmation, empty /
search-empty / storage-error states, and the entry commands to `AddressBookDetailActivity` and `BookmarkTransferActivity`
(entries verified, contents untouched). Baseline `ea1038b`, worktree uncommitted. Host-only; no device, no ADB.
Originals read: B/E DESIGN Saved sections and round-6 `addressbook`, `_empty`, `_error`, `_delete`, `_menu` layouts/images.

## 1. Inventory (source-traced)

| State / part | Owner |
| --- | --- |
| Header, Add, transfer, (B) Settings, (E) Back | `address_book_activity.xml` / `e_…`, w600dp variants; binds in `AddressBookActivity.onCreate`, `AppearanceActivity.bindCommands` |
| Search (local, `afterTextChanged` → `reloadUrlRecords`) | Activity |
| Topic chips (multi-select, All, vertical in wide) | `AddressTopicRecycleAdapter`, `saved_topics_vertical` |
| Grouped rows with count header, destination chip, name, description, URL, topic, time | `AddressRecycleAdapter`, `address_book_item` / `e_…` |
| Row overflow (PopupMenu) | adapter `address_more` |
| Delete confirmation + inline failure | adapter `confirmDelete`, `address_book_dialog_remove` / `e_…` (layout shared with Detail) |
| Loading / populated / empty / search-empty / storage failure | Activity (`showAvailable`, `showEmpty`, `showStorageFailure`) |
| Retry (re-run `loadData()`, the same read-only owner `onResume` uses) | new `address_retry` (+ E `address_refresh`) |

## 2. Original feature → production

| Original (B / E) | Now |
| --- | --- |
| Grouped list, counts, full metadata, destination label | unchanged; verified in matrix |
| Search; topic filter; their composition | unchanged; `searchAndTopicFiltersDriveTheRealScreen` |
| Overflow = Visit / Copy link / Edit / Delete… with icons, Delete red | **was** Open + Remove only. Now the four entries with icons (`PopupMenu.setForceShowIcon`, min SDK 30) and a red Delete. Visit/Copy reuse Detail's commands (`RequestUtils.viewerIntent`, clipboard + private-toast rule, `BookmarkUrlValidator`); Edit = row click; Delete = the one confirmation. No second Delete shortcut. |
| Delete dialog identifies the record | URL line added (name was already there); Delete button gets the trash icon. Failure text/keep-dialog behaviour unchanged |
| Error: banner/“Cannot open” card, Try again, locked Add (+reason), (E) locked Import, (E) header refresh | **was** one plain text line. Now error cards (B banner, E mascot + card), Try again, locked Add and Import with lock marker and reason in both skins, E header refresh. Message still `address_list_info` with `address_book_unavailable`; data never reset, never shown as empty |
| Error: Add/transfer not offered | bar Add/transfer are disabled **and hidden** during failure; restored enabled+visible by the next successful read. (**Behaviour note:** transfer used to stay enabled during failure; the originals lock Import then.) |
| Empty: B tonal bookmark circle, “No saved links yet”, Go to Clean, Import from a file; E calm mascot + tip card, Add a saved link, Import bookmarks | **was** plain “No record found.” Implemented for both skins. Go to Clean = the Clean destination (`PurlActivity`, REORDER_TO_FRONT as the nav does); Import/Add reuse the transfer and Add commands |
| Search-empty | not in the originals; added a separate “no match” message (search/topics stay so they can be cleared); it is never worded as an empty book |
| Scrolling at 200%/compact | state panels are in a ScrollView; list scrolls itself |
| B “+” in primary colour | applied |
| L4 hyphenation | title `hyphenationFrequency=normal` + balanced; cs/ru now break at syllables (“Со-хранён-ное”). Not shorter: at 200% on 320 dp the word is 3–4 lines (inherent) |
| L7 E naming/typography | E title now “Saved links” (new `saved_links_title`, 4 locales) as in the template; E item name is bold sans 17sp (was serif italic heading) |
| Evidence defect | the host test now runs the real `AddressBookActivity` (production onCreate/`setContentView`/`bindCommands`), not an inflated mirror |

## 3. Files changed (this screen)

Java: `AddressBookActivity`, `AddressRecycleAdapter`. Layouts: `address_book_activity` (+w600dp), `e_address_book_activity` (+w600dp),
new `b_part_saved_state`, `e_part_saved_state`, `e_address_book_item`, `address_book_dialog_remove`, `e_address_book_dialog_remove`.
Strings: `saved_design_strings.xml` in en/cs/es/ru (18 keys). Test: `ActualSavedPopulatedHostTest` rewritten (previous copy kept at `/tmp/ActualSavedPopulatedHostTest.before-saved-list-01.java`).
Package-private seam `readTopics()/readRecords()` in the Activity delegates to `UrlRecordDao`; only the excluded host test overrides it.

**Shared-resource effects:** the two dialog layouts are also used by `AddressBookDetailActivity`. Their new URL row is `gone` unless the list adapter shows it; the Delete-button icon appears there too. Detail was not re-rendered here (its own unit). Shared styles untouched; all hyphenation/ellipsis changes are attributes local to these layouts.

## 4. Unresolved / decisions to carry

1. Copy: menu says “Delete…” (design) while the existing dialog title/button still say “Remove URL” / “Do you really want to delete selected record…” (legacy strings shared with Detail). The designed wording (“Delete “name”?”, “can’t be undone”, E kicker) is not applied; changing it touches Detail's dialog. Needs a decision.
2. The E dialog is not the designed ink sheet with a name/URL well; B dialog is not the centred trash-icon layout. Only content parity (identity, icon, actions) was done.
3. Transfer disabled during storage failure follows the originals but is a behaviour change from baseline; revert is one line (`setBookCommands`) if not wanted.
4. Overflow is a `PopupMenu`: platform popup surface/theme (not the designed 240 dp rounded sheet), and Robolectric cannot draw it; only its items, icons, colours and actions are asserted (no pixel of the menu).
5. Hint ellipsis (“Buscar en enlaces gua…”) in the 260 dp wide pane and compact ru is explicit but still truncated.
6. Loading text was removed: the read is synchronous, so “Loading” never painted.
7. Delete-failure and real-DAO paths are covered only by existing device tests (`AddressBookPreservationTest`), not run here.

## 5. Checks (all offline, host-only, `--no-daemon --max-workers=1`)

Source identity: HEAD `ea1038b1…` plus uncommitted tree; file hashes in `.scratch/P-054-layout-rounds/screen-saved-list-01-source-sha256.txt`; no edits after the final run.

- `ActualSavedPopulatedHostTest` (`-PpurlAppearanceHost=true`): 5 tests, 0 failures — `screen-saved-list-01-run3.log`, `…-test-result.xml`. Earlier attempts kept: `…-run1-failed-wrong-first-row-expectation.log` (my wrong expected first row), `…-run2-passed-before-polish.log`.
  Covers: populated (en/cs/es/ru × phone/200%/compact 320×480/wide × B,E × light,dark = 64 renders; counts, icons, 48 dp, E bold-sans name, title hyphenation, overflow 4 items+icons, Copy puts exact URL on clipboard, Visit/Edit intents, Delete opens confirmation with URL and cancel deletes nothing, Add/transfer entries); search + topic filter + search-empty; empty (32 renders, shortcuts); storage failure from the **production DAO** (32 renders; disabled/hidden bar commands, locked buttons with marker, Try again, never empty); recovery restores enabled/visible Add+transfer in both skins.
- `:app:assembleDebug` OK (`…-assemble.log`); `:app:lintDebug` OK, warnings only, none new-blocking (`…-lint.log`; pre-existing DuplicateIncludedIds for B rail/bar, new `UseCompoundDrawables` hints in `e_part_saved_state`).
- Not run: full JVM suite, release, device/instrumentation (per instruction).

Images opened (all under `.scratch/P-054-layout-rounds/`): originals `design/option-b…/png/round-6/addressbook_{error,empty,delete,menu}__phone-light.png`, `option-e…/addressbook{,_error,_empty,_delete}__phone-light.png`; current `screen-saved-list-01-renders-error/{clear-light-en-phone,zorro-light-en-phone,zorro-dark-ru-compact320x480-font200}.png`, `-empty/{clear,zorro}-light-en-phone.png`, `-populated/{clear-light-ru-compact320x480-font200,zorro-dark-ru-compact320x480-font200,zorro-light-en-phone,clear-dark-en-phone,zorro-light-es-wide}.png`, `-delete/{clear,zorro}-light-en-phone.png`.

Host limits: no system insets/status bar, no TalkBack, no real Realm/DAO success path, PopupMenu not drawn, rendering with Robolectric native graphics fonts.

## 6. Acceptance checklist for the reviewer

- [ ] Error: card (B banner / E “Cannot open”), Try again, Add+Import locked with lock icon and reason; never empty; message text unchanged.
- [ ] Bar Add/transfer disabled+hidden in failure, enabled+visible after recovery (test + `setBookCommands`).
- [ ] Empty: B Go to Clean / Import from a file; E Add / Import; search-empty differs from empty.
- [ ] Overflow has Visit, Copy link, Edit, Delete… only; no direct Delete on the card; Delete opens existing confirmation showing the URL.
- [ ] E item name bold sans; E title “Saved links”; ru/cs title hyphenates.
- [ ] Test drives real `AddressBookActivity`; seam used only in the test.
- [ ] Decide items 1–3 in §4.
