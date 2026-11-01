# Saved F1/F2 two-fix verification (Opus 5.5, fresh context, read-only)

Both fixes are proven at host level, and I found no relevant regression in the changed code paths. Everything here is Robolectric host evidence only. It is not runtime, device or integration acceptance.

## What I inspected
- **Handoff and review:** `docs/design/P-054/screen-reviews/saved-two-fixes-sonnet.md`, and the F1/F2 sections of `saved-list-02-opus.md` (lines 53–65).
- **Production source as it is now:**
  - `AddressRecycleAdapter.java` (whole file)
  - `AddressBookActivity.java:170-203` and `:343-344`
  - `TopicFlowLayoutManager.java` (whole file)
  - `layout-w600dp/e_address_book_activity.xml`
- **Baseline copies:** `.scratch/P-054-layout-rounds/saved-two-fixes-baseline-src/` (the adapter, the activity and the test).
- **Test:** `ActualSavedPopulatedHostTest.java:105-194` and `:488-601`, plus the list of which profiles each existing test runs.
- **Evidence:**
  - `saved-two-fixes-before-fix-test-result.xml`
  - `saved-two-fixes-after-fix-test-result.xml`, including the logged bounds in its system-out
  - the `BUILD SUCCESSFUL` lines of the run6, assemble and lint logs
  - the pre- and post-validation hash files
- **Images I opened myself:**
  - current `saved-two-fixes-renders-f2/zorro-light-ru-wide.png`
  - current `zorro-light-ru-wide-font200.png`
  - current `zorro-dark-cs-wide.png`
  - the original `option-e-zorro/png/round-6-light/addressbook__tablet-light.png`

I could not hash files myself because I had no shell. The pre- and post-validation hash files list the same four hashes, which match the hashes in the handoff. The build and lint results come from the implementer's logs; I checked only their `BUILD SUCCESSFUL` lines and did not rerun them.

## F1: PASS (host)

**Production event chain**
- The menu row listener (`AddressRecycleAdapter.java:139`) closes the popup with `popup.dismiss()` and then runs the command.
- In the baseline, Edit ran `holder.card.performClick()` (baseline :137). On wide B that call reached `select()`.
- Edit now runs `edit(urlRecord)` (`:137`). `edit()` (`:150-155`) builds one `Intent` to `AddressBookDetailActivity` carrying `EDIT_URL_DETAIL` = `record.url` and `EDIT_EXISTING` = true.
- The card listener (`:144-147`) is unchanged: it selects beside the detail pane and opens Edit everywhere else.
- Pane Edit (`AddressBookActivity.java:343`) still calls `adapter.edit(record)`.
- Visit, Copy and Delete…, with their URL checks, their dismiss-first wrapper and the `Map.of` list of four commands, are byte-identical to the baseline apart from the Edit entry.

**Test adequacy (`:553-601`)**
- The test clicks the real `address_more`, finds the attached menu window through `WindowManagerGlobal.mViews`, and clicks that menu's `address_menu_edit`. No helper is called directly.
- It runs rows 0, 1 and 2 on wide Clear, wide Zorro and phone, in en and ru, light and dark. On each row it asserts:
  - the menu closed
  - a non-null intent with the correct class
  - `EDIT_EXISTING` set
  - `EDIT_URL_DETAIL` equal to that row's bound URL
  - no second intent
  - the pane name unchanged (wide Clear only)
- It also checks the card contracts:
  - wide B: a card tap gives no intent and the card is selected
  - wide B: pane Edit sends one intent with the tapped row's URL
  - phone B, phone E and wide E: a card tap opens the editor with the URL and edit flag, as one intent

**Before and after the fix**
- **Before:** the before-fix XML shows 2 tests with 2 `AssertionError`s and 0 errors. F1 failed with `clear-light-en-wide row 0: menu Edit starts the editor`, which is the reported bug.
- **After:** the after-fix XML shows 10 tests, 0 failures, 0 errors and 0 skips.

**Limitations**
- The test asserts the selection only indirectly: row 0 is selected because `resolveSelection` picks the first item, but the test doesn't check that row 0 is the selected card. Because exactly one record can be selected, rows 1 and 2 are certainly unselected.
- The before-fix run stopped at row 0. The pre-fix failure for unselected rows was not recorded on its own; the handoff discloses this.
- The before-fix stack trace points to lines 567/550, but the current file has those statements at 572/554. So the test was edited after the before-fix run; the handoff says it was changed to bound the row index after run1. The assertion text is identical, so the regression is the same in substance but not byte-for-byte.
- I did not verify real popup placement, touch dispatch or the actual Activity launch on a device.

## F2: PASS (host)

**Source**
- `address_transfer_card` exists only in `layout-w600dp/e_address_book_activity.xml:20`, according to a search of all of `app/src`. Wide E is therefore the only branch that gets the new constructor (`AddressBookActivity.java:192-198`).
- In every other layout the `maxRows` expression and `new TopicFlowLayoutManager(maxRows)` are verbatim from the baseline (:185-188).
- The new code path is `setMeasuredDimension` (`TopicFlowLayoutManager.java:56-60`). It computes the height as `min(offered, max(floor = maxRows, offered − reserve))`, with no `maxHeight` cap. That is never less than the old `min(offered, maxRows)`, so the chip area never shrinks compared with the old code.
- Above the floor, the chips take only what is left after the card's natural height, so the card can lose no room it had before. On wide E the list sits in its own column, so list space is unaffected.
- The single-argument constructor delegates with `reservedBelow == null`, which is exactly the old behaviour.

**Logged bounds** (after-fix XML lines 14–45, window 1800×1200 px)
- **Ordinary text:** in all 8 cases (en/cs/es/ru, light/dark), the chip area is not scrollable and measures 568×296. All five chips fall within the column. Tor is at `[64,520][201,616]` and the card at `[64,648][632,835]`, with shown height 187 = natural height 187.
- **200% text:**
  - en, cs and ru: the chip area is 260 px high and scrollable; the card is 528 = natural and ends at y = 1200.
  - es: the chip area is 336 px high; the card is 452 = natural.
- **The 200% overflow is real.** At rest, the last row would end around y = 676, and adding the 32 px margin and the 528 px card gives about 1236 px, more than the 1200 px window.

**Assertions**
- `assertAllChipsWhole` requires that each chip's visible rectangle, clipped by every ancestor up to the content root, has the chip's full width and height. It also requires the chip width to be at least the measured label width.
- At ordinary text, `canScrollVertically(1)` must be false.
- At 200%, after `scrollBy` to the end, the last chip's visible area must equal its full area.
- In both cases the card's shown height must equal its re-measured natural height, and the card must be wholly visible and at least 48 dp.
- **Before the fix** this assertion failed: `zorro-light-en-wide: at ordinary text the finite fixture fits …`.

**Images**
- **Current `zorro-light-ru-wide`:** Все and Без темы, then Privacy and Reading, then Tor are all drawn whole. The card is whole below them with free space underneath. The original tablet has the same arrangement: chips in a free left column with the Bookmark transfer card right below. The original has one row because its labels are shorter.
- **Current `zorro-dark-cs-wide`:** the same, in dark, with the cs labels.
- **Current `zorro-light-ru-wide-font200`:** the Reading/Tor row is cut at rest. This is the accepted genuine overflow, and the assertion confirms both chips become fully visible after scrolling. The card is whole, and its commands are not lost.

**Preserved behaviour**
- Compact phone, phone, Clear wide and E phone use the unchanged expression.
- These existing tests passed in the after-fix XML:
  - `topicChipsAndNoTopicFilterFollowTheDaoContract`
  - `searchAndTopicFiltersDriveTheRealScreen`
  - `noMatchFrameKeepsSearchAndTopicsAndIsNotTheEmptyState`
  - `populatedSavedListUsesTheRealScreenBindingAndMenus` (which includes the compact 320×480 profile)
- The new fifth profile (`wide-font200`) is used only by the new F2 test. Existing tests still pass explicit profile indexes 0–3. Changing `p == 3` to `p >= 3` leaves the qualifier for profile 3 unchanged.

## Findings (none blocking)
1. **Minor, test scope:** the F1 test doesn't assert that row 0 is the selected card. The selected and unselected coverage follows from the single-selection rule rather than being asserted directly.
2. **Minor, source:** the reserve lambda (`AddressBookActivity.java:193-197`) measures the transfer card during the topic list's measure pass. The parent then re-measures the card later in the same pass, and the test confirms the final height equals the natural height. There is no observable effect on the host.
3. **Presentation note:** at 200% text on wide E, the card ends exactly at the window bottom (`card=[64,672][632,1200]`) with no bottom gap. It is wholly visible, so the acceptance holds. Real insets were not checked.
4. **Evidence note:** the before-fix XML was produced from a slightly earlier version of the test, as the line-number shift shows. The F1 and F2 assertion messages are identical to the current ones.

No correction is needed for F1 or F2.

## Not established
Real popup placement and dismissal, window insets and navigation bar, TalkBack, rotation and recreation, successful Realm runs, device or emulator launch of the editor, real scroll gestures, and other screen sizes, densities or providers. Nothing here approves the final implementation, an Astra review, integration or runtime behaviour.

**TWO-FIX VERIFICATION PASS** (F1 PASS, F2 PASS; host scope only; no relevant regression found in the changed paths)