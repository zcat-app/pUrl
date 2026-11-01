# Saved list (AddressBookActivity): independent Opus review, round 1

**Verdict: REWORK.** The screen has reachable defects, some original design features are missing, and the coverage claims overstate what the renders show.

## Scope and identity
- **Unit reviewed:** `AddressBookActivity` together with `AddressRecycleAdapter`, `AddressTopicRecycleAdapter`, the overflow menu (`PopupWindow`), the Delete dialog, and the populated, search, no-match, empty and error states. I covered both skins and the w600dp variants. I only checked the Add and Transfer entry commands, not those screens.
- **Identity:** baseline `ea1038b`, uncommitted tree. I read the 21-file list in `screen-saved-list-01-source-sha256.txt`, but I could not recompute hashes because I was limited to Read/Glob/Grep.
- **Test result:** `screen-saved-list-01-test-result.xml` reports `tests="5" failures="0" errors="0"`.
- **Handoff:** I read only sections R2-A to R2-G.
- **Originals opened:**
  - B round-6: `addressbook__phone-light`, `addressbook__tablet-light`, `addressbook_{delete,menu,error,empty}__phone-light`, `addressbook_{error,delete}__tablet-light`, and `res/layout/screen_addressbook_error.xml`.
  - E round-6-light: `addressbook__phone-light`, `addressbook__tablet-light`, `addressbook_{delete,error,empty}__phone-light`, `addressbook_error__tablet-light`.

## Coverage: original → current

Image paths below are relative to `.scratch/P-054-layout-rounds/screen-saved-list-01-renders-*`.

| State, dialog or menu | Current image opened | Production source | Original feature | Result / limit |
|---|---|---|---|---|
| Populated: groups, count headers, type chip, metadata | `populated/clear-light-en-phone`, `zorro-light-en-phone`, `clear-light-cs-compact320x480-font200`, `zorro-dark-ru-compact320x480-font200` | `AddressRecycleAdapter.java:61-96`, `groupHeader` :200 | Group header "Topic · n", type chip, title, description, mono URL, date, ⋮ | Present. **Gap:** the fixture onion URL is classified as unsupported, so no image shows the Onion chip. **Defect D1:** the B ⋮ button disappears (see below). |
| Topic chips | same images | `AddressBookActivity.java:141-160`, topic adapter | All plus topics plus a **No topic** chip, wrapping onto several rows | **D3:** the No-topic chip is missing from renders, and production can show a duplicate "All". Chips sit in a horizontal scroller, so at 320 dp "Reading" and "Tor" are clipped. When All is selected every chip shows as checked (baseline multi-select behaviour). |
| Search and no-match | `search/clear-light-ru-phone`, `search/zorro-dark-cs-phone` | `:181-187`, `showEmpty(false)` | Search field, a filter-empty state distinct from book-empty | The logic and assertions are correct (test :292-305). **No image shows the no-match text**; the saved frame is the Tor filter. |
| Empty book | `empty/clear-light-en-phone`, `empty/zorro-light-en-phone` | `showEmpty(true)`, `b_/e_part_saved_state` | B: icon, title, body, Go to Clean, Import from a file. E: mascot, tip bubble, Add, Import | Matches on phone. **Wide is not rendered**, and source leaves the 260 dp left column blank (D5). |
| Storage failure, Try again, recovery | `error/clear-light-en-phone`, `error/zorro-light-en-phone` | `showStorageFailure` :266, `setBookCommands` :238 | Error card, Try again, locked Add with reason, never shown as empty. E header Refresh. | Correct. Retry restores state (test :374-399). The error test runs on the real `AddressBookActivity` and the real DAO failure. **R2-B Import/transfer mismatch in both skins** (see the incompatibility section). Wide error is not rendered; source places the card off-centre (D5). |
| Header, navigation, Add, transfer | populated and error images above | layouts at line 7; `AppearanceActivity.bindCommands` :157-174 | B: + / transfer / settings, rail on wide, bottom bar. E: back / transfer / +. | Present. **Render artifact:** populated, empty and search use `SyntheticSavedActivity`, and the nav `selected` check is `target == getClass()` (:164). Those images therefore show Saved as *unselected*. Production is fine. |
| Overflow menu: Visit / Copy / Edit / Delete…, dismissal | `menu/clear-light-en-phone`, `menu/zorro-light-ru-phone` | adapter :149-166 | B: elevated 240 dp surface with red Delete… | The surface and the four commands match. Visit and Copy reuse the Detail validator and intent (Detail :178, :187), consistent with D-2. **Limit:** a transparent `ColorDrawable` background means the elevation shadow probably will not draw on a device. Placement, Back, focus and TalkBack are withheld runtime gates. Phone only; no 200%, compact or wide render. |
| Delete confirmation: identity, failure, cancel | `delete/clear-light-en-phone-failed`, `delete/zorro-light-en-phone-failed`, `delete/zorro-dark-ru-phone` | adapter :100-144 | B: centred trash, "Delete "name"?", URL, full-width Delete over Cancel. E: kicker, serif question, well, rule, two buttons. | The composition matches both originals. On failure the row and the dialog are kept. Cancel and outside-touch reset it. `UrlRecordDao.deleteAddress(url)` is unchanged. **D4:** the dialog window is MATCH_PARENT with no max width. Phone only. |
| Detail dialog isolation | n/a | Detail :270 still uses `address_book_dialog_remove` | n/a | Verified: the new layouts are used only by the list adapter. |

## Defects

**D1 (high, reachable): the B card's overflow button can disappear.**
- **Where:** `address_book_item.xml:3-6` and `renders-search/clear-light-ru-phone.png`, where the first card has no ⋮.
- **Cause:** `address_destination` is `wrap_content` followed by a weight spacer, so a long label such as ru "Недопустимый или неподдерживаемый адрес" takes the whole row. The ⋮ button is measured at zero width.
- **Effect:** Visit, Copy and Delete become unreachable from the list for that record. That overflow is the human-approved only list Delete entry.
- **Fix:** wrap the pill in a `0dp` / weight=1 container that allows two lines with no ellipsis, and keep `address_more` at a fixed 48 dp. Add an assertion that ⋮ is visible and at least 48 dp for every bound row, in every locale and profile.

**D2 (medium, D-2): unsupported destinations are styled like Web in B.**
- **Where:** adapter :74-85. Anything that is neither ONION nor I2P gets the globe icon and `b_direct_container`.
- **Effect:** an invalid or unsupported destination looks like a Web chip, with only the text differing (same image as D1). This is not "visibly unsupported" in the spirit of D-2.
- **Fix:** use a neutral or warning icon and container for the unsupported kind in B. Do the same check for E's icon.
- **Fixture:** use a valid v3 onion address in the fixture so the Onion chip is actually rendered.

**D3 (medium): the No-topic chip and topic data path.**
- Detail saves an empty topic as `""` (Detail :148), so production does show a "No topic" chip. The fixture's `readTopics` (test :55-60) omits it, so the renders do not show what production shows.
- **Duplicate "All":** records imported with a null topic (D-3 preserves null) make `findAllTopics` return null. `loadTopics` then adds another null at :150, which produces two "All" chips. Those records cannot be filtered on their own, which conflicts with the original's single No-topic chip.
- **Fix:**
  - Dedupe null out of the topic list.
  - Show one `""` No-topic chip whenever `""` or null topics exist.
  - When `""` is selected, add null to the DAO query set.
  - Make the fixture mirror DAO semantics.

**D4 (medium, adaptive): the Delete dialog stretches on wide screens.**
- **Where:** adapter :139-142 sets the dialog to MATCH_PARENT, and the B layout has no margin.
- **Effect:** on w600+ the dialog spans the whole window, while the original B tablet dialog is about 420 dp and centred. On a phone the B panel likely runs edge to edge without the original's side inset.
- **Fix:** width = min(screen − 32 dp, about 420–560 dp), as the menu already does. Render the dialog at wide, 200% and compact sizes.

**D5 (medium, adaptive): wide empty and error states are off-centre.**
- **Where:** both w600 layouts keep the 260 dp search/topic column, which is empty in the empty and error states because `showEmpty(true)` and `showStorageFailure` hide its contents.
- **Effect:** the original wide error is a single centred column; the current one sits to the right of a blank column.
- **Fix:** give the left column an id and hide it in those states. Add wide renders for empty and error.

**D6 (feature fidelity, wide): original wide features are missing.**
- **B tablet:** the original is list plus detail, with a selected-card highlight and a detail pane offering Visit / Copy link / Edit / Delete. Current wide B is topics plus list only.
- **E tablet:** the original has a left-column "Bookmark transfer · Import or export readable JSON" card. Current E wide has only the header icon.
- **Fix options:**
  - Implement both, reusing the existing `visit`, `copy`, Edit and `confirmDelete` commands. No new capability is needed. For the E card, use a new id bound via `bindIfPresent(..., openTransfer)`.
  - Or present each omission to the user for an explicit decision. Do not treat either as approved.

**D7 (coverage).**
- No 200%, compact or wide renders for the menu or the Delete dialog.
- No no-match image.
- Nav selection in the populated, empty and search images is a test-seam artifact. Either make the production check `target.isInstance(this)` (harmless) or state the limit.
- E's ru compact 200% header wraps the title to four lines and takes about 40% of the height (known limit R2-F4). The original E has no 320 dp reference, so this is noted rather than failed.

## Scores (this screen only; my estimates from the images and source listed)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Visual quality | 9 | 8 | 9 | 8.5 |
| UX / simplicity | 8.5 | 6.5 (D1, clipped chips, all chips checked) | 8.5 | 7.5 |
| Accessibility presentation | 8 | 6.5 (D1 loses a target, D2) | 8 | 7.5 |
| Adaptive layout | 9 | 5.5 (D4–D6, unrendered) | 8.5 | 6 (D4, D5, transfer card) |
| Craft | 9 | 7 | 9 | 8 |
| App / design feature fidelity | reference | 6 (detail pane, No-topic, transfer-in-error) | reference | 6.5 (Import row, transfer card, No-topic) |

Current is worse than original in several dimensions for both skins, so the pass rule is not met.

## The Import/transfer incompatibility (R2-B)

I checked the source, the templates and the SPEC.

- **The handoff is wrong about B.** It says B's error state "locks only Add", but `screen_addressbook_error.xml:5` keeps only the Settings button in the header. The B template also **removes the transfer entry** in the error state. Both originals therefore make transfer unavailable during a storage failure: B removes it silently, E shows a locked row with a reason.
- **What the SPEC requires.** U-3.4 says both skins "expose the same existing capabilities"; D-3 says the address book "offers explicit Export all bookmarks and Import actions". In baseline the entry stays reachable in failure, and `BookmarkTransferCoordinator` reports its own STORAGE failure. Export or import may also succeed if the database has recovered since the list loaded.
- **Entry versus operation.** Opening the transfer screen and performing Import are not the same thing. The template's statement "Import needs a readable address book" is true of the operation, but locking the *entry* removes a capability without approval.
- **Conclusion: the conflict is genuine in both skins** (the templates lock or remove the entry; the SPEC and baseline keep it). The current omission of the E row is the conservative choice, but it is an unapproved removal of a design element, not an approved one.

**Options:**
1. Get user approval to lock the entry during failure. This is a capability restriction, so it needs an explicit decision.
2. Keep the entry, and in E draw an *enabled* Import/Export row with accurate copy, such as "Import and export check the address book themselves and report if it is unavailable". This keeps the template's information slot without a false lock, but it changes the template's copy, so it needs user sign-off.
3. Keep the current state and record the omission explicitly as a user-approved deviation for both B and E.

## Withheld runtime gates
These need a device and are not shown by the host renders:
- Window placement, scrim, focus and Back for the menu and the dialog.
- Insets and TalkBack.
- Whether the PopupWindow shadow actually draws.
- Whether the dialog and popup leak on rotation.
- Successful Delete on a device (the `AddressBookPreservationTest` edit was not run).

## Verdict
**REWORK** for the Saved Activity only. Sonnet should fix D1–D5. D6 needs either implementation or explicit user decisions, and so does the R2-B option. Then re-render the missing cells (D7). This is not a whole-batch, runtime, Astra or integration approval.