# Saved list (AddressBookActivity): independent Opus review, round 2 (final)

**Verdict: REWORK.** Round 2 fixed all seven round-1 defects (D1–D7), but the fix for D6 introduced a new defect: on wide B, the ⋮ menu's **Edit** no longer opens Edit. That fails the rule that the current screen must be no worse than the original and must keep every feature. **The two-round cap is reached; the remaining issues go back to you. No third cycle is authorized.**

## Reviewer and evidence
- **Reviewer:** Claude Code, Opus 5.5 (`claude-opus-5-5`), medium effort, fresh context. Read/Glob/Grep only. I ran no builds, tests, devices or agents.
- **Source identity:** baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c` plus the uncommitted tree. I read the 18-file hash list in `screen-saved-list-02-source-sha256-wording.txt` but could not recompute the hashes with read-only tools.
- **Production source read in full:** `AddressBookActivity.java`, `AddressRecycleAdapter.java`, the w600dp B layout, `b_part_saved_state.xml` and `e_part_saved_state.xml`. I also grepped `address_book_item.xml` and `e_address_book_item.xml`.
- **Tests:** `screen-saved-list-02-test-result-wording.xml` reports 8 tests, 0 failures, 0 errors. I read the test file at lines 270–499. I did not open the assemble, lint or run11 logs; I am relying on Sonnet's report that the debug build passed and lint had 0 errors.
- **Prior reviews read:** `saved-list-01-opus.md` and `saved-list-02-sonnet.md`, including its wording addendum. Both approved human decisions are in `screen-saved-list-02-user-decision.json`.
- **Originals opened:**
  - B round-6: `addressbook__tablet-light`, `addressbook__phone-light`
  - E round-6-light: `addressbook__tablet-light`, `addressbook_error__tablet-light`
- **Current images opened** (all under `screen-saved-list-02-renders-wording-*`):
  - `populated/clear-light-en-wide`, `populated/zorro-light-ru-wide`, `populated/clear-light-ru-phone`
  - `error/zorro-light-en-wide`, `error/clear-light-cs-compact320x480-font200`
  - `empty/clear-light-en-wide`
  - `delete/clear-light-ru-wide (pane)-failed`, `delete/zorro-light-ru-compact320x480-font200-failed-full`
  - `menu/clear-light-ru-wide`
  - `nomatch/clear-light-ru-wide`
  - `topics-null_topic/clear-light-ru-compact320x480-font200`

## Coverage table

| State, dialog or menu | Current image (B / E) | Production source / command | Original feature | Result and limits |
|---|---|---|---|---|
| Populated: groups, counts, destination chip, metadata, ⋮ | `clear-light-ru-phone`, `clear-light-en-wide`, `zorro-light-ru-wide` | adapter :82-115, `groupHeader` :259 | "Topic · n" headers, type chip, name, description, mono URL, date, ⋮ | Present. D1 is fixed: the chip sits in a 0dp/weight-1 host and ⋮ is a fixed 48dp (`address_book_item.xml:5-6`). The per-row assertion covers all 8 rows (test :270-271). No-topic groups sort first, while the original lists them last (Sonnet limit 1). |
| Destination kinds (Web / Onion / I2P / unsupported) | Web chips seen; Onion/I2P/warning chips checked by assertion only | `styleDestination` :157-177 | Distinct onion/I2P chips | D2 is fixed in source. For B, the test asserts four distinct surface tints (:277-284). E icon distinctness is checked at source level only. I did not open an image showing the Onion chip. |
| Topic chips: wrap, All, No topic, null, blank, multi-select | `clear-light-ru-phone`, `nomatch/clear-light-ru-wide`, `topics-null_topic/clear-…compact…font200`, `zorro-light-ru-wide` | `loadTopics` :158-193, `queryTopics` :196 | Wrapping chips, one All, one No topic | D3 is fixed. There is one All and one No-topic chip standing for null and blank values, with deduped topics. The test drives All → none → No topic → +Tor → re-select All for both the DATA and NULL_TOPIC cases (:511-563). **Limit F2:** on wide E, the third chip row is cut off even though the left column is empty below it. All chips appear checked when All is selected (baseline multi-select behaviour); the original shows only All checked. |
| Search and no-match | `nomatch/clear-light-ru-wide` | `reloadUrlRecords` :211-216, `showEmpty(false)` | The no-match message is not the empty-book state | Correct. Search and topics stay visible, the message is shown, and the pane is hidden. |
| Empty book | `empty/clear-light-en-wide` | `showEmpty(true)`, `setFullState` | B: Go to Clean / Import. E: Add / Import | D5 is fixed: a centred column, with commands bound at :94-99. E empty wide is covered by assertion only; I did not open it. |
| Storage error, Try again, recovery, locked Add, transfer | `error/zorro-light-en-wide`, `error/clear-light-cs-compact320x480-font200` | `showStorageFailure` :338, `setBookCommands` :273, binding :96 | E error card, Try again, locked Add, refresh; transfer row (approved as enabled) | Matches the approved decision. E's row is enabled and its wording is truthful. The B header transfer stays available. Add is hidden and the locked row explains why. Retry restoring the enabled commands is asserted. At cs compact 200%, the shared error message pushes Try again below the fold; the area scrolls, but this is a limit. |
| Header, navigation, Add, transfer | Wide and phone images | :74-99, `bindCommands` uses `isInstance` | B: + / transfer / settings, rail or bottom bar. E: back / transfer / + | Present. Saved is shown selected. Add and transfer open the correct Activities (test :334-337). |
| Overflow menu: Visit, Copy, Edit, Delete…, dismissal | `menu/clear-light-ru-wide` | adapter :124-141 | Elevated surface, red Delete… | Composition and labels are fine. The menu closes after an action. **F1 (new):** on wide B, Edit runs `holder.card.performClick()`, which only *selects* the card. Runtime gates (placement, shadow, Back, focus) are withheld. |
| Delete confirmation: identity, failure, Cancel, width | `delete/clear-light-ru-wide (pane)-failed`, `delete/zorro-…compact…-failed-full` | `confirmDelete` :186-233 | B: centred trash, named question, URL. E: kicker, question, well | D4 is fixed: width is min(420dp, screen − 32dp). On DAO failure the row and dialog are kept; Cancel and the outside-touch cancel reset it. The record is re-found by identity before deletion. The shorter E wording keeps the "Cannot be undone" warning and the consequence. At compact 200%, E is reachable only by scrolling. Successful Delete is only verifiable on a device. |
| Wide B: selection and detail pane | `populated/clear-light-en-wide` vs original B tablet | `showDetail` :311-335, `enableSelection`/`select` | Selected-card highlight; pane with Visit / Copy link / Edit / Delete | D6 is fixed for the pane. Selection uses stroke + fill + state description, and the pane commands are asserted (:451-488). "Delete…" wraps to a second row (the original fits one row). Recreation restore was not exercised by a test. **F1 is a consequence of this mode.** |
| Wide E: transfer card | `populated/zorro-light-ru-wide` vs original E tablet | binding :95 | "Bookmark transfer · Import or export readable JSON" | Present, and it opens `BookmarkTransferActivity` (test :443-447). |
| Detail/Edit and BookmarkTransfer (separate units) | n/a | Entry intents only | n/a | Edit intent carries `EDIT_URL_DETAIL` + `EDIT_EXISTING`; transfer opens the class. I did not review their contents. |

## Round-1 defects
**Fixed, and verified against source plus tests/images:**
- D1: the ⋮ button can no longer be squeezed out.
- D2: unsupported destinations have their own surface in B.
- D3: one No-topic chip, null values included in the No-topic filter, no duplicate All.
- D4: the Delete dialog width is bounded.
- D5: wide empty and error states are centred.
- D6: the B detail pane and the E transfer card exist.
- D7: no-match, menu and dialog cells are rendered; the navigation seam is fixed.
- The approved transfer-entry decision is implemented exactly. The four shortened strings remain clear and keep the warning and consequence facts.

## New and remaining findings

**F1 (high, reachable, new in round 2): on wide B, the menu "Edit" selects the card instead of opening Edit.**
- **Where:** `AddressRecycleAdapter.java:137` maps `address_menu_edit` to `holder.card.performClick()`. On wide B, `onSelect != null`, so the card listener at :144-146 calls `select(urlRecord)` and never `edit()`.
- **Effect:** on any w600dp+ Clear window, tapping ⋮ → Edit just closes the menu and moves the selection. The Edit screen never opens. The command's label lies, and that breaks original menu parity (Edit is one of the four designed menu commands). The pane's Edit still works, so the capability can still be reached, but the menu command itself is broken.
- **Why tests missed it:** the deep Visit/Edit menu checks run only for `p == 0` (phone; test :317, :429). Wide runs `overlays(…, deep=false)`, so menu Edit is never asserted on wide.
- **Counterexamples checked:** phone B and every E layout are correct, because there `onSelect` is null and the card click calls `edit`.
- **Fix:** map menu Edit to `() -> edit(urlRecord)`. Run the deep menu assertions on the wide profile too.

**F2 (low–medium, adaptive): on wide E the topic chips are clipped even though there is free space.**
- **Where:** `zorro-light-ru-wide`. The third chip row ("Tor") shows as a cut-off sliver, while the blank left column has hundreds of dp to spare.
- **Cause:** the chip area is capped at about 15% of the window (`AddressBookActivity.java:185-187`).
- **Original:** the E tablet original shows every chip.
- **Effect:** the chip is reachable only by scrolling a small inner area on a tablet.
- **Fix:** when `address_split` is present in E (wide), size the chip area to its content.

**Remaining limits (accepted as recorded, not waived features):**
- At compact 320×480 / 200%, the list is starved (the null-topic image shows only a group header and no card), and the cs error shows Try again only after scrolling. There is no 320dp original reference.
- Wide B "Delete…" wraps to a second row.
- No-topic groups sort first.
- Recreation restore of the pane selection is untested.
- Runtime gates are withheld: real window placement, scrim, popup shadow, Back, focus, insets, TalkBack, rotation leaks and successful device Delete.
- The `AddressBookPreservationTest` edit has not been compiled.

## Scores (Saved screen only; same calibration as round 1)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Visual quality | 9 | 8.5 | 9 | 8.5 |
| UX / simplicity | 8.5 | 7.5 (F1; all chips checked) | 8.5 | 8 |
| Accessibility presentation | 8 | 8 | 8 | 8 |
| Adaptive layout | 9 | 8 (pane present; Delete wraps; compact starvation) | 8.5 | 7.5 (F2; compact) |
| Craft | 9 | 7.5 (F1 is a mode regression) | 9 | 8.5 |
| App / design fidelity | reference | 7.5 (menu Edit broken on wide) | reference | 8.5 |

- **B** is still below the original, mainly because of F1, so it does not pass.
- **E** has no functional defect. F2 is a minor wide fidelity gap, and E is close to passing on its own, but the verdict covers the whole Activity unit.

## Incompatibilities
There are no new genuine incompatibilities. The transfer-in-error decision and the wording changes are applied within their approved scope.

## Final verdict (Saved Activity only)
**REWORK**, caused by F1 (a reachable regression in a designed menu command on wide B), with F2 as a minor adaptive gap.
- Both are small, local fixes: one changed lambda, and wide-only chip sizing.
- **The two-round cap is reached; these issues go back to you. No third review cycle is authorized.**
- This review approves nothing outside this screen: no whole-batch, runtime, final-implementation, Astra or integration approval.