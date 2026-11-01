# Editor (AddressBookDetailActivity) — independent Opus verification after Sonnet's Russian/Material-label fixes

**Verdict: PASS (host-only, Editor only).** I found no blocking defect. R1 and R2 are fixed. Nothing was run on a device, and this is not final Astra review or integration approval.

## Inspected scope

- **Sonnet's report:** `editor-russian-fixes-sonnet.md` and `correction.patch`, which changes 6 files: the B layout, 4 locale string files and `ActualEditorHostTest`.
- **Current sources:**
  - `AddressBookDetailActivity.java`, all 642 lines (production Java is unchanged by this round).
  - B layout `address_book_detail_activity.xml`.
  - The E layout's Description label (line 50) and Open-existing button (line 62).
  - `editor_design_strings.xml` in all 4 locales.
  - `b_styles.xml` `B.Field`, and `colorOnSurfaceVariant` in `b_themes.xml`.
- **Original design:** B `screen_addressbook_edit.xml` and the `ed_*` strings.
- **Test evidence:**
  - Every suite XML: before1 to before4 fail (1, 1, 1 and 2 failures); after1 has 10 tests with 1 failure; after2 has 10 + 6 tests with 0 failures, errors or skips.
  - `facts-after2/labels.tsv`: no row has a non-zero ellipsis count, and the Description rows match their hints.
- **Hashes:** I did not recompute them (read-only); I rely on the root's verification of the current input hashes.

### Images opened (current images are `renders-after2` only)

| Skin / mode | Locale | Profile | State | Current | Original round-6 |
|---|---|---|---|---|---|
| B light | ru | 411 @200% | add-required, full | ✔ | `addressbook_edit__phone-font200-light` |
| B light | ru | compact 320×480 @200% | add-required, full | ✔ | (same) |
| B dark | es | compact @200% | add-required, full | ✔ | — |
| B light | ru | compact @200% | conflict, full | ✔ | — |
| E light | ru | compact @200% | conflict, full | ✔ | — |
| B light | en | wide 900×600 | edit-invalid | ✔ | `addressbook_edit__tablet-light` (960×600dp) |
| B light | ru | 411 @200% | Delete dialog | ✔ | — |
| E light | ru | 411 @200% | Delete dialog, full | ✔ | E `round-6-light/addressbook_delete__phone-font200-light` |

**Not opened:**
- cs at compact.
- en at compact. I accept it from the label TSV, the passing test and the es compact image, which has the same structure.
- Dark-mode ru, and all of the E wide images.
- Any Editor PNG from before this change.

## R1: Material field labels

**Fixed.** In B, Description now uses the hint `editor_description_clear` with Material helper text `editor_optional_clear` (`address_book_detail_activity.xml:41`).

- **"Optional" is still visible.** "Необязательно" and "Opcional" appear whole under the field in the ru and es compact/200% images. "Описание" and "Descripción" are whole, not cut off.
- **Colour.** The helper colour comes from the theme's `colorOnSurfaceVariant`, which is `b_on_surface_variant` (`b_themes.xml:20`). That is the same colour as the Topic note.
- **The helper is never replaced by an error.** B shows errors in separate TextViews, and the Activity never calls `setError` on the Description layout. `renderFieldError` covers only Name and Link (`AddressBookDetailActivity.java:450-458`).
- **Follows the original pattern.** The original B design already puts field notes in Material `helperText` (Topic and the URL error, original `screen_addressbook_edit.xml:6,10`). The new line is the same kind of element, not a new view.
- **Accessibility.** Material's TextInputLayout passes helper text to the field's accessibility node. This is not device/TalkBack-verified.
- **Visible change in en/cs/es (non-blocking).** These locales now show "Description" plus "Optional" instead of the original "Description (optional)". The meaning is the same, and it is an allowed clearer/shorter localised wording. The evidence supports Sonnet's claim that this goes beyond Russian: before3 and before4 failed on en and es compact as well as ru. No feature is lost.

### Is the new Material probe adequate? Yes

- It draws each field before reading Material's internal state.
- A missing reflection field throws, so the probe cannot silently pass.
- It asserts exactly 4 labels in B and 0 in E, so it cannot pass with nothing checked.
- It compares the exact hint string with `textToDraw` (expanded) or `textToDrawCollapsed` (collapsed), and checks layout ellipsis counts for the expanded label.
- It catches collapsed truncation through the string comparison. The pre-fix failure text proves this works (`'Описание (необяза…'`).
- No production code changed for the test.
- **Limits:**
  - The ellipsis count is checked only for expanded labels; collapsed labels rely on the string comparison.
  - Edit mode and the conflict state are not run through this probe, but their collapsed labels match the "filled" case.
  - The probe is pinned to Material 1.14.0.

## R2: Russian Open-existing button

**Fixed in both skins.** The shared string is now "Открыть уже сохранённую ссылку".

- **B (compact):** it wraps on whole words over three lines inside the error card.
- **E (compact):** it wraps on whole words inside its full-width button. Its earlier mid-word break was also fixed.
- **The mid-word check is real.** `assertNoMidWordBreak` reads the button's actual `Layout` line ends and fails only when a letter sits on both sides of a line break.
  - It applies only to MaterialButtons, so URLs are not checked and cannot produce false positives.
  - It failed on the true pre-fix string (before4) and on the first B-only fix attempt (after1).
- **The action is unchanged.** The button opens exactly `conflictUrl` with `EDIT_EXISTING` (`:253-256`). It is visible only while the visible URL equals the conflicting one (`:444-448`), and its state is restored after recreation (`:305,323`).

## B/E fidelity against comparable original states

| State | Original vs current | Outcome |
|---|---|---|
| B phone @200% | Same order: Name, Topic with note and chips, Link with error stroke/icon/reason, Description, meta, Save with reason. The only addition is the helper line. | No loss |
| B wide | Same rail with Saved highlighted, centred column, red Delete, error Link, disabled Save with reason. | Minor difference (below) |
| E conflict / Delete | E unchanged: wrapping label "Описание (необязательно)" over two whole-word lines; Delete keeps its kicker, question, name/URL box, red Delete and Cancel. At ru 200% the buttons stack. | No loss |

**Wide difference (non-blocking).** The current wide render is 900×600dp; the original is 960×600dp. In the current render the meta row and the Visit/Copy buttons are below the fold and reachable by scrolling. In the original they are visible. The "Optional" line adds about one row to this. The cause is mixed: the extra line, the slightly narrower width and the URL wrapping onto two lines. There is no loss of capability or of the error/gating display. Root may choose to note it for later design polish.

## Earlier corrections and approved D2 behaviour still in place

Production Java is unchanged; I checked the source directly.

- **Approved D2 gating:**
  - A non-empty invalid URL disables Save, Visit and Copy in B. In E it disables only Save; Visit and Copy stay actionable (`:515-530`).
  - Each blocked state shows its localised reason.
  - An empty URL or name shows field errors when Save is pressed (`:349-362`).
  - Copy and Visit check only the URL, never the name (`:273-289`).
- **Error presentation:** B shows a 2dp error stroke, error hint colour and end icon; E shows a 3dp stroke, cut-colour label and warning row (`:461-483`).
- **Save and storage refusals:**
  - Save in Add mode uses create; in Edit mode it uses edit against the original key.
  - CONFLICT, missing original, save failure and delete failure each show a distinct banner title and reason, and the draft stays in the fields.
  - The draft and error state are restored after recreation.
- **Delete:**
  - It acts on the exact `originalUrl` and shows the original name, not the edited draft.
  - Cancel, onPause reset and the stale-cancel guard are in place (`:401-405`).
  - The dialog is shown through `ScreenCapturePolicy.showDialog` (screen protection).
- **Other features:**
  - Locally loaded topic chips with the typed topic checked.
  - Destination label recomputed from the visible link, plus the saved time.
  - B wide rail: Saved checked, selected and with its accessibility state.
  - Short-screen footer moved into the form (`:628-639`).
  - Locale-aware `attachBaseContext` and Back.
- **Fixes since the previous report:** both are in resources only (the B Description field and one Russian string). Neither touches the Java the earlier F2–F8 corrections depend on.

## Findings

No blocking findings.

1. **Non-blocking design note.** In B, en/cs/es changed from "Description (optional)" to "Description" with "Optional" as helper text (`address_book_detail_activity.xml:41`).
   - Observable effect: one extra helper line under Description.
   - Original rule: the original used a single hint containing "(optional)".
   - Counterexample if reverted: the original string is cut off at compact 320/200% in en and es (before3/before4).
   - Suggestion: keep it. The user can decide whether en/cs/es should differ, at the cost of the compact profile failing again.
2. **Non-blocking.** On the wide 900×600 Edit screen, Visit/Copy and the meta row are below the fold, where the original tablet shows them; they are reachable by scrolling. No correction is required.

## Not verified

- Real Realm commit, CONFLICT and missing-record behaviour; the host conflict is a synthetic restore.
- TalkBack announcement of the helper text.
- IME, insets, secure window and device fonts.
- cs and en compact, dark-mode ru, and E wide images were not opened by me.

This is one fresh verdict. No further Editor round is triggered automatically.