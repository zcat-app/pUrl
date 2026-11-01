# Saved list (AddressBookActivity) — screen handoff 02 (Sonnet 5.5, medium) — final correction round

Unit: `AddressBookActivity` + `AddressRecycleAdapter`, `AddressTopicRecycleAdapter`, new `TopicFlowLayoutManager`, overflow menu,
Delete dialog, all states, phone and `w600dp` layouts, both skins. Baseline `ea1038b…` plus the uncommitted tree. Host only, offline.
No SPEC change. Round-1 evidence is untouched under `screen-saved-list-01-*`; everything below is `screen-saved-list-02-*`.

## Human decision (read from `screen-saved-list-02-user-decision.json`, status `approved`)
"Keep accessible and adapt E's row": the transfer entry stays available in both skins during a storage error; E draws an enabled
"Import or export bookmarks" row with the explanation "Import and export check the address book themselves and report here if it is
still unavailable." (en/cs/es/ru). B keeps its header transfer icon (no extra row). Implemented exactly that; no lock added.
I did not write or edit the decision file.

## Opus D1–D7 correction map
| Defect | Fix (production) | Evidence |
|---|---|---|
| D1 overflow lost behind chip | `address_book_item.xml`: chip inside a `0dp`/weight-1 `FrameLayout`, `address_more` fixed 48dp. Chip wraps inside its host. | `assertEveryRowKeepsItsTarget`: lays the list out tall so **all 8 rows** bind; per row overflow visible, ≥48dp, inside row, host right edge ≤ overflow left, in en/cs/es/ru × phone/200%/compact/wide × 2 skins × 2 modes. Includes the legacy invalid row (long ru label). |
| D2 unsupported looks like Web | `AddressRecycleAdapter.styleDestination`: INVALID gets `b_ic_warning_s`/`e_ic_warning` and `b_warn_container`; web/onion/I2P keep theirs. Fixture uses real v3 onion (DuckDuckGo) and a real INVALID URL. | `destinationFixturesAreRealKinds` guards the kinds; B test asserts four distinct surfaces and the expected tint per URL. E icon distinctness is source-level only (drawables cannot be compared on host). |
| D3 No-topic / filter / chips | `loadTopics`: one All, one `""` No-topic chip for null/""/blank rows, named topics deduped. `queryTopics()` adds all stored blank/null values when No topic is selected. Chips use new wrapping `TopicFlowLayoutManager` (bounded height, then scrolls; ≥1 row on very short windows, ~15% of window). Multi-select and All logic of the adapter untouched. Fixture mirrors the DAO (distinct nulls-first, exact `in()` semantics). | `topicChipsAndNoTopicFilterFollowTheDaoContract` for `DATA` ("" and null rows) and `NULL_TOPIC` (null only): 5 chips, single All, single No topic, All→none→No topic (2 / 1 rows)→+Tor→−No topic→re-select all returns to All. `assertChipsAreDrawn` (real width, ≥48dp, whole label, horizontally inside, scrollable if below cap). |
| D4 Delete dialog width | Window width `min(screen−32dp, 420dp)`, transparent window so the panel's own surface shows. | Width asserted equal to that value at every profile; images at phone/200%/compact/wide; `-full` image at compact proves Delete/Cancel reachable (root is a ScrollView). |
| D5 wide empty/error | Both wide layouts: `address_split` (search/topics/list/pane) hidden and a centred `address_full_state` column (max 640dp) shown for empty/error. `address_no_match` moved out of the state parts into the screen layouts. | `assertCentredColumn` (left margin == right margin ±2px, split/search/topics hidden) for B and E, empty and error. |
| D6 B detail pane / E transfer card | B wide: card selection (stroke 2dp + fill + state description) and `address_detail_pane` with destination chip, name, description, URL, "Saved … · Destination: …", Visit / Copy link / Edit / Delete…. They call the same adapter commands as the menu (`visit`, `copy`, `edit`, `confirmDelete(record)` re-finds the record by identity). Default selection = first record; kept by URL across reloads and recreation. E wide: "Bookmark transfer · Import or export readable JSON" card bound to the header transfer command. Phone and E unchanged (card tap = Edit). | `wide()` in the test: default selection, marks, selection without starting Edit, pane Copy/Visit/Edit/Delete(failure, Cancel), pane targets ≥48dp; E card opens `BookmarkTransferActivity`. |
| D7 evidence/seam | `AppearanceActivity.bindCommands`: `target.isInstance(this)` (identical for production classes) so the host subclass shows Saved selected (asserted). Fixture mirrors DAO. New no-match test with its own images (phone/compact/wide). Menu and Delete dialog rendered at 200%/compact/wide (en, ru). Seam artifacts are no longer labelled production. | see counts below |

## Original feature → production inventory
Header (back E / title / Add / transfer / settings B-phone / refresh E-error); search; topic chips; group headers "Topic · n"; cards (type chip,
name, description, mono URL, topic, date, ⋮); overflow menu (Visit, Copy link, Edit, Delete…) per record pane title; Delete confirmation
(identity, DAO failure keeps row+dialog, Cancel/outside-touch); no-match; empty (B Go to Clean / Import, E Add / Import); error (card, Try again,
locked Add with reason, E refresh, E enabled transfer row, transfer entry open); wide B list+detail pane; wide E transfer card;
bottom bar / rail navigation; Add and transfer entry commands (Add/BookmarkTransfer screens not touched).

## Checks run (all host-only, offline, `--no-daemon --max-workers=1`, JDK 25)
- `ActualSavedPopulatedHostTest` (`-PpurlAppearanceHost=true`): **8 tests, 0 failures** (`screen-saved-list-02-run10.log`, `…-test-result.xml`).
  Final run after the last edit; the full test file was last changed before run10.
- `:app:assembleDebug` OK (`…-assemble.log`); `:app:lintDebug` OK, 0 errors, 964 warnings (`…-lint.log`; includes the pre-existing
  DuplicateIncludedIds for the rail/bar nav ids).
- Preserved failed/intermediate runs (kept as evidence): `run1-passed-but-B-chips-invisible` (assertions too weak: Clear chips were 0px wide
  and invisible, found by opening the image), `run2` (wide B chips collapsed), `run3`/`run4` (compact chip row clipped), `run5` (chip area
  scroll range missing), `run6`/`run7` (compact list starved), `run9-passed-before-nomatch-pane-tweak`.
- Source identity: HEAD `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c` + uncommitted tree; 18 file hashes in `…-source-sha256.txt`.
- Renders (png counts): populated 64, search 16, empty 48, error 48, delete 112 (incl. `-failed` and compact `-full`), menu 40,
  nomatch 48, topics-data 24, topics-null_topic 24 (dirs `screen-saved-list-02-renders-*`).
- Not run: androidTest (the `AddressBookPreservationTest` edit remains compile-unchecked), full JVM suite, release, any device/emulator.

## Images opened this round
Originals: B `addressbook__tablet-light`, `addressbook__phone-light`, `addressbook_error__tablet-light`; E `addressbook__tablet-light`,
`addressbook_error__tablet-light`. Current: populated `clear-light-en-wide`, `zorro-light-en-wide`, `clear-light-en-phone`, `clear-light-ru-phone`,
`clear-light-cs-compact320x480-font200`; error `zorro-light-en-wide`, `clear-light-en-wide`; empty `clear-light-en-wide`; delete
`clear-light-en-wide-failed`, `zorro-light-ru-compact320x480-font200-failed(-full)`; search `clear-light-en-phone`; topics-data `clear-light-en-phone`;
nomatch `clear-light-ru-wide`; topics-null_topic `zorro-light-en-compact320x480-font200`. I did not visually open every menu image, the
dark/es/cs variants or the legacy-row (ru invalid chip) crop; those are covered by assertions only.

## Remaining incompatibilities and honest limits
1. Wide B pane: Delete… wraps to a second row at 900dp (four buttons do not fit); the original's 1920px tablet fits one row. Group order puts
   No-topic first (existing sort), the original shows it last. Date format shows seconds (existing).
2. Compact 320×480 at 200%: chip area is limited to ~1 row (+ scroll cue, a half row is visible) so the list is not starved; the list itself is
   still only a sliver there (header, search and bottom bar fill the window; known R2-F4 limit; search hint ellipsizes).
3. `TopicFlowLayoutManager` lays out every chip (no recycling): fine for user-authored topic counts, not for thousands.
4. E wide has no 320dp/wide original for populated search no-match; compared to the E tablet original only.
5. Host limits: no real window placement/scrim/Back/focus for menu and dialog, popup shadow, insets, TalkBack, rotation leaks; successful Delete
   is device-only (host proves the real DAO failure path). Dialogs and menu are drawn standalone.
6. Pane selection survives recreation by URL (state bundle) but was not exercised by a recreate test.

## Reviewer checklist
- [ ] D1: open any ru/cs invalid-row card; ⋮ visible/48dp (test) and in a render of a wide/compact list.
- [ ] D2: Onion/I2P/Web/warning chips distinct in B (source + test).
- [ ] D3: chips wrap, one All, one No topic; filter counts per test; null-only variant.
- [ ] D4: dialog width asserts + wide/compact images; `-full` compact image.
- [ ] D5/D6: wide empty/error centred; B pane and E transfer card present, commands correct.
- [ ] Approved decision: E error row enabled and opens transfer; B header entry works; Add locked.
- [ ] Detail/Add/Transfer Activities untouched (the `AddressBookDetailActivity` diff in the tree predates this unit).

---
# Addendum — human wording steering (after the sections above)

**Steering (read from `screen-saved-list-02-user-decision.json`, `additional_human_instruction`):** "the think is we can reconsider localized text
too - if it is too verbose (but it should stay clear to user)". The transfer-presentation approval is unchanged. I had not read this addition
while implementing; the decision file was re-read after the packet above was complete. The pre-wording packet is preserved in
`screen-saved-list-02-prewording/` (strings in four locales, this handoff, source hashes, test XML).

**Assessment.** Most Saved copy is short and clear and was left alone (titles, buttons, menu rows, empty/no-match, `address_add_unavailable`,
Clear delete body). Four Saved-only strings were verbose, mainly where cs/ru wrap to 3–4 lines at 200% on 320dp. Changed (en/cs/es/ru, all in
`saved_design_strings.xml`, used only by the Saved Activity):

| String | Before (en) | After (en) | Why meaning is kept |
|---|---|---|---|
| `address_delete_kicker` (E) | Your choice · Cannot be undone | Cannot be undone | The warning is the fact; "Your choice" was decoration. |
| `address_delete_body_zorro` (E) | Do you really want to delete this record? The saved link is removed from this device. | The saved link is removed from this device. | The title already asks "Delete this saved link?"; the consequence stays. |
| `address_pane_empty` (B wide) | Select a saved link to see its details and actions here. | Select a link to see its details here. | Same instruction. |
| `address_transfer_recheck` (E error) | Import and export check the address book themselves and report here if it is still unavailable. | Import and export recheck the address book and report if it is still unavailable. | Still truthful about the recheck and that failure is reported by that screen (approved decision unchanged). |

**Not changed on purpose:** `address_book_unavailable` / `address_book_delete_failed` live in shared `strings.xml` used by other screens (a change
would leak into them; the cs/es error card is long at compact 200% and remains a limit); the title, URL, record name and every action label
are untouched, so data identity and action distinctions are unchanged. No SPEC text involved.

**Evidence on the final source.** `ActualSavedPopulatedHostTest`: 8 tests, 0 failures (`screen-saved-list-02-run11-wording.log`,
`…-test-result-wording.xml`); `:app:assembleDebug` OK (`…-assemble-wording.log`); `:app:lintDebug` OK, 0 errors, 964 warnings (`…-lint-wording.log`).
Renders regenerated in `screen-saved-list-02-renders-wording-*` (same matrix as before). Opened: E delete ru compact 200% `-full` (kicker now 2 lines,
body 4 lines instead of 3+7; Delete/Cancel reachable) and E error es compact 200% (title wraps; the shared error message still dominates the
window — remaining limit). Hashes of the same 18 files in `…-source-sha256-wording.txt` (only the four `saved_design_strings.xml` files differ).
Not run: any device/androidTest, full suites. Not opened: the regenerated menu/dark/cs images beyond the two above.
