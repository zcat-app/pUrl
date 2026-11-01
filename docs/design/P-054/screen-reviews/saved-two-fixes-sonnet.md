# Saved: two authorized fixes (F1, F2) — Sonnet 5.5 implementer handoff

Scope: exactly the two findings F1/F2 of `saved-list-02-opus.md`. No SPEC change, no new behavior, no Git mutation.
Host (Robolectric, `-PpurlAppearanceHost=true`) tests only; no emulator, phone, ADB or device test was run.
Baseline copies of the three touched sources/test are in `.scratch/P-054-layout-rounds/saved-two-fixes-baseline-src/` (+ `-baseline-sha256.txt`).

## Changes
| File | Change |
|---|---|
| `ui/addressbook/AddressRecycleAdapter.java` | F1: overflow-menu Edit now runs `edit(urlRecord)` (the existing method: `AddressBookDetailActivity`, `EDIT_URL_DETAIL`, `EDIT_EXISTING`) instead of `holder.card.performClick()`. Visit/Copy/Delete… commands, dismissal and the card listener are unchanged. |
| `ui/addressbook/AddressBookActivity.java` | F2: only when `address_transfer_card` exists (wide E, chips in their own column) the chip area uses a reserve-aware layout manager instead of the ~15% window cap. All other layouts keep the old cap expression verbatim. Added `ViewGroup` import. |
| `ui/addressbook/TopicFlowLayoutManager.java` | New optional constructor `(maxHeight, reservedBelow, floorHeight)`: offered height minus the sibling's natural height (the transfer card measured at the real width), never below the old two-row cap. Existing constructor/behavior unchanged. |
| `appearanceHostTest/.../ActualSavedPopulatedHostTest.java` | Two new tests, `visibleIn` / `assertAllChipsWhole` helpers, a 5th profile `wide-font200` (900x600 @200%). Existing tests unchanged (the landscape qualifier test is now `p >= 3`). |

Why a reserve instead of a flat larger percentage: my first fix (45% cap) passed the chip assertion but the log showed the transfer card squeezed at 200% text
(shown 492px vs natural 528px; it had fitted before). That was replaced by the reserve-aware sizing. That intermediate run is preserved (`...intermediate-fixed-45pct-cap-card-squeezed-at-font200-run5.log`).

## Acceptance -> observable test map
Test class `ActualSavedPopulatedHostTest`; results in `saved-two-fixes-after-fix-test-result.xml` (10 tests, 0 failures, 0 errors; full Saved class, run6).

### F1 `overflowMenuEditOpensTheExactEditorForSelectedAndUnselectedRows` (en+ru; phone and wide; Clear+Zorro; light+dark)
| Acceptance | Observable assertion |
|---|---|
| Real overflow menu Edit row (not a helper) | `row.address_more.performClick()` -> `openMenu()` (PopupWindow attached to WindowManagerGlobal) -> `address_menu_edit.performClick()` |
| Wide B, selected AND unselected | rows 0 (default selection) and 1, 2 (unselected) each checked; `paneMode` asserted only on wide Clear |
| Exactly one correct intent | `getNextStartedActivity()` non-null; component = `AddressBookDetailActivity`; `EDIT_EXISTING` true; `EDIT_URL_DETAIL` equals that row's URL; the next `getNextStartedActivity()` is null |
| Independent of card selection | on wide Clear the pane title is unchanged after menu Edit |
| Menu dismissed | `openMenu()` is null after the click |
| Wide B card tap still selects without intent | tap on row 1: intent null, card selected |
| Pane Edit still opens editor | pane Edit after selecting row 1 carries row 1's URL, one intent |
| Phone B and E (and wide E) card edit intact | `onSelect == null` branch: card tap opens Detail with URL + edit flag, one intent; menu Edit identical |
| Other guards retained | existing tests untouched: `populatedSavedListUsesTheRealScreenBindingAndMenus` (menu rows/targets/Copy/Visit/Edit deep on phone; Delete… confirmation and Cancel) still pass |

### F2 `wideZorroTopicChipsAreWhollyVisibleOrTrulyScrollable` (en, cs, es, ru; light+dark; wide 900x600 @100% and @200%; Zorro only asserted)
| Acceptance | Observable assertion |
|---|---|
| Whole chip drawn, not mere existence | `visibleIn(chip, contentRoot)` clips by every ancestor's bounds/scroll; width and height must equal the chip's own; `chip.getWidth() >= paint.measureText(label)` |
| Last row (Tor) | all 5 chips (All, No topic, Privacy, Reading, Tor) incl. the last row |
| Ordinary text: fits | at 100% `topics.canScrollVertically(1)` must be false and all chips whole |
| Large text / genuine overflow | if the area scrolls: `scrollBy` to the end, then the last chip is wholly visible; scrolled back after |
| Transfer card preserved | shown height equals natural height (re-measured at its width) and it is wholly visible, both profiles |
| ru wide reproduced; cs risk | ru and cs are in the matrix; bounds logged in the XML (`SavedTwoFixes ...`) |
| Preserved | compact phone/other profiles and Clear untouched (no code path change); existing topic/search/No-topic tests pass |

## Before the fix (current buggy source, assertion failures)
Log `saved-two-fixes-before-fix.log`, XML `saved-two-fixes-before-fix-test-result.xml`.
- F1: `AssertionError: clear-light-en-wide row 0: menu Edit starts the editor` (no intent after menu Edit on the selected row; the click only selects).
- F2: `AssertionError: zorro-light-en-wide: at ordinary text the finite fixture fits the free column, so nothing needs scrolling`.
- Preserved failed attempts: `...before-fix-attempt0-missing-host-property.log` (forgot `-PpurlAppearanceHost=true`, "No tests found" — setup, not evidence), `...after-fix-run1-test-fixture-npe-row-index.log` (my `getChildAt(2)` null on a profile; fixed the test to bound the index), `...after-fix-run2-no-bounds-log.log`, `...run3-first-bounds-log.log`, `...run4-card-height-log.log`.
- Limit: the before-fix F1 failure stops at the first (selected) row; the unselected rows are asserted in the same test and pass after the fix, but their pre-fix failure was not separately recorded.

## After the fix
- `saved-two-fixes-after-fix-run6-full-saved-class.log`: BUILD SUCCESSFUL; `ActualSavedPopulatedHostTest` 10 tests, 0 failures, 0 errors (8 existing + 2 new).
- Wide E bounds (px, window 1800x1200, ordinary): all 5 chips inside the column, last row Tor `[64,520][201,616]`, card `[64,648][632,835]` whole, in en/cs/es/ru, light/dark.
- At 200%: en/cs/ru chip area 260px high, scrollable (Reading/Tor row cut at rest, revealed after scroll); es 336px, scrollable; the card keeps its natural 528 (es 452) px and is whole.
- `:app:assembleDebug` OK (`saved-two-fixes-assemble.log`); `:app:lintDebug` OK, 0 error/fatal entries (`saved-two-fixes-lint.log`).
- Source hashes unchanged across validation: `saved-two-fixes-source-sha256-pre-validation.txt` == `...post-validation.txt`.

Final source hashes (SHA-256):
```
  7c61c3132f4083ca86ef66003ea2dcd9da91843e10d4a8751d170b2add492cb2  app/src/main/java/crypto/crab/app/purl/ui/addressbook/AddressRecycleAdapter.java
  3782df260e92d1403494023774a3b9826e23b88981d1f4b13c1a005352f6001e  app/src/main/java/crypto/crab/app/purl/ui/addressbook/AddressBookActivity.java
  bfea7d9b7b453757f3a88fb43ad0364749d4ad16b175db3789e492389bd8c2c9  app/src/main/java/crypto/crab/app/purl/ui/addressbook/TopicFlowLayoutManager.java
  8601d03d70b4d74a05f7d309513256d191a1f54b3d76c367b0bfaec1d2298fc6  app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/addressbook/ActualSavedPopulatedHostTest.java
```

## Images opened (current, source-matched) and comparison
Renders in `.scratch/P-054-layout-rounds/saved-two-fixes-renders-f2/` and `...-f1/` (copied from `app/build/`).
- Original E tablet `.scratch/design/option-e-zorro/png/round-6-light/addressbook__tablet-light.png`: every chip visible in a free left column, Bookmark transfer card directly below.
- Pre-fix `screen-saved-list-02-renders-wording-populated/zorro-light-ru-wide.png`: third row cut to a sliver, free space below the card.
- Current `zorro-light-ru-wide.png`: all five chips whole (Tor on row 3), card below, free space under it as in the original (the original has fewer chips so it is one row; the arrangement is the same).
- Current `zorro-light-ru-wide-font200.png`: Reading/Tor row cut at rest and the card whole — genuine overflow, area scrolls (asserted).
- Current `zorro-dark-cs-wide.png`: all chips and card whole in dark with the cs labels.
- Not opened: other generated images (the matrix is asserted numerically); no F1 image is meaningful (it is an intent check).

## Brief implementer correction check
Re-read the diff: menu Edit and card Edit use the same `edit()`; menu `Map.of` still has four commands and each still dismisses first; the F2 code path is selected by `address_transfer_card`, which exists only in `layout-w600dp/e_address_book_activity.xml`, so Clear (wide and phone) and E phone keep the original cap. The reserve measurement mutates the card's measured size during the chip measure, but the parent re-measures the card afterwards in the same pass (the test checks the final shown height equals natural).

## Honest limits
Host/Robolectric only: no device, real window insets, popup placement, TalkBack, rotation/recreation or Delete success; no full-Saved acceptance claim. 200% text on a 600dp-high wide window cannot show both all chips and the whole card; the chip area scrolls there by design (card preserved). Clear wide chips were not changed. The lint XML reports no error entries; the earlier recorded warning counts were not re-compared.
