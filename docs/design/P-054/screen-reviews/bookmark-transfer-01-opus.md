# BookmarkTransferActivity: independent Opus review, cycle 1 of 3 (B Clear + E Zorro)

## 1. Verdict: **REWORK**

The work is close, but one real state defect blocks a pass. In B, the pinned "Selected: N of M new bookmarks" line keeps showing the last preview's numbers during later export or import steps. E has also lost small parts of the original design: the export-ready signifier, the provider/local-storage note in the export step, and the green Done tone. Several fixes are cheap, and no SPEC change is needed.

## 2. What I inspected and host limits

**Source I read myself:**
- `BookmarkTransferActivity.java` in full, compared with `.scratch/P-054-bookmark-transfer/cycle1/before/BookmarkTransferActivity.java` and the before layout.
- `BookmarkTransferPresentation.java` and `BookmarkTransferCoordinator.java`, which is unchanged.
- The layouts `layout/` and `layout-w600dp/` `bookmark_transfer_activity.xml`, `e_bookmark_transfer_activity.xml`, `bookmark_transfer_row.xml`, `e_bookmark_transfer_row.xml`, and the `nav_saved` entry in `b_part_rail_saved.xml`.
- `values/bookmark_transfer_design_strings.xml` and the existing `transfer_*` strings in `values/strings.xml`.
- SPEC D-3 (lines 980–1004).
- From `ActualBookmarkTransferHostTest.java` (appearanceHostTest): lines 577–656 and the test list. `test-result-run6.xml`: 10 tests, 0 failures, errors or skips.

**Not inspected by me:**
- The remaining host-test bodies, the cs/es/ru string files, and the `BookmarkTransferDeviceTest` diff.
- The root says it checked hashes, assemble/lint logs and the Android-test compile. I did not re-check those.

**Editable fields:** this Activity has no TextInputLayout or EditText, so a Material hint probe does not apply.

**Host limits:**
- Nothing here is device evidence: no TalkBack, IME, insets, secure window, real SAF provider, Realm commit or export snapshot.
- The Export-ready, Preview, Applying and Done pictures come from synthetic Session fields.
- Apply on the host reaches the real DAO, which refuses with a STORAGE failure. That proves nothing about a successful atomic commit.

### Coverage table (images I actually opened)

| Profile / state | B original | B current | E original | E current |
|---|---|---|---|---|
| Phone preview | r6 `addressbook_transfer__phone-light` | `clear-light-en-phone-preview`, `-preview-tall` | r6-light `addressbook_transfer__phone-light` | `zorro-light-en-phone-preview` |
| Status / error / slow / done | r6 `_status__phone-light` | `clear-light-en-phone-provider` | r6-light `_export__`, `_done__phone-light` | `zorro-light-en-phone-export_ready`, `-slow`, `-import_done` |
| 200% font | r6 `__phone-font200-light` | `clear-dark-es-font200-preview` | not opened | `zorro-dark-cs-font200-export_legacy` |
| 320×480 @200% | n/a | `clear-light-ru-compact320x480-font200-preview` | n/a | `zorro-light-ru-compact320x480-font200-preview` |
| Wide | r6 `__tablet-light` | `clear-light-en-wide-preview` (rail) | r6-light `__tablet-light` | `zorro-light-en-wide-preview` |

**Locales:** I opened en, es, cs and ru across the hardest states.

**Not opened:**
- B dark originals, the E font200 originals, and E tablet export/done.
- Current B export_ready, applying, reconfirm, lost, busy, storage and format; current E idle, reading, reconfirm, applying, export_done and the error states.
- Roughly 515 other renders.

None of these gaps changes the verdict. They should be spot-checked in cycle 2.

**Dialogs and menus:** none exist. The only system UI is the SAF pickers.

## 3. Feature preservation map

**App behaviour, preserved (checked in source):**
- **Commands and ids:** all command ids, `onActivityResult` gating and pickers. Pickers use OPEN/CREATE_DOCUMENT with `application/json`, CATEGORY_OPENABLE, EXTRA_LOCAL_ONLY, and the default title `purl-bookmarks.json`, now held in the `DEFAULT_NAME` constant.
- **Session lifecycle:** saved-state token and picker, `lost` with no replay, and cancel on finishing in `onDestroy`.
- **Messages:** all 4 failure strings, plus the BUSY, slow, finishing, reconfirm, legacy and cancelled strings.
- **Apply rules:** enabled only when `preview && selected != 0 && !busy`, with a disabled reason. Cancel is disabled with a reason during APPLYING.
- **Rows:** checkbox enabled only for NEW rows; the 256-character bound and `(null)` marker kept; the exact `name\nurl\ntopic\ndescription` order kept; Integer tags kept.
- **Timestamp:** now a localized date plus the exact signed milliseconds; the stored value is not rewritten.
- **Coordinator, DAO, codec:** unchanged.
- **Done button:** calls `finish()`, the same as Back, and only appears on COMPLETE with no failure.

**Original-design features, preserved:**
- B: cards, tinted tiles, preview heading, row card, pinned bar, toned status banner, and the wide rail. The rail restores Saved with checked, selected and stateDescription.
- E: ink outlined buttons, the destination panel with default name, dashed progress, Cancel with ×, 8 shadow tiles, serif heading, mono-URL rows, the Done bubble with "Back to saved links", and the two-column wide layout.

**Accepted deviations:**
- A truthful "Import preview" heading instead of a mock filename.
- Unknown fields shown as "Ignored fields: N" in B.

**Losses and regressions:** F1–F5 below.

**Compact-screen hidden selected line:** the information survives. N is in the Apply label, M is in the New tile, and the head's stateDescription carries the full summary. The visible "of M" pairing is lost only on cramped screens, so I accept this as a non-blocking compromise.

**Previous findings:** none (first cycle).

## 4. Original vs current scores (1–5)

**B Clear** (originals: r6 phone, font200, tablet and status)

| Dimension | Orig | Curr |
|---|---|---|
| Structure / hierarchy | 4 | 4 |
| Components | 4 | 3 (tonal pills became full-width buttons; disabled grey cards dominate the preview) |
| Spacing | 4 | 4 |
| Typography | 4 | 4 |
| Colours | 4 | 4 |
| Icons | 4 | 4 |
| State presentation | 4 | 3 (F1 stale selected line) |
| Complete visible / reachable content | 3 (mock filename; tiles cut under the bar) | 4 |
| 48dp targets | 4 | 4 |

**B: TARGET NOT MET.** Components and state presentation score lower, and there is a blocking defect (F1).

**E Zorro** (originals: r6-light phone, export, done and tablet)

| Dimension | Orig | Curr |
|---|---|---|
| Structure | 4 | 4 |
| Components | 4 | 4 |
| Spacing | 4 | 4 |
| Typography | 4 | 4 |
| Colours | 4 | 3 (F3: Done label and check are black, not green) |
| Icons | 4 | 3 (F2: the export-ready check is gone because the INFO tone hides the icon) |
| State presentation | 4 | 3 (F2, F3) |
| Complete visible content | 4 | 3 (F2: export-step provider/local-storage note missing) |
| 48dp targets | 4 | 4 |

**E: TARGET NOT MET.**

## 5. Findings

### Blocking

**F1. Stale "Selected" line in B (real defect, phone and wide).**
- **Source:** `BookmarkTransferActivity.java:207-213` sets the visibility and text of `transfer_selected` only inside `if (preview)`. Line 186 shows `transfer_bar` for every non-idle state.
- **Counterexample:** Preview → Cancel → CANCELLED (bar hidden) → Export → EXPORTING or PICK_EXPORT. The bar comes back above Cancel with the old "Selected: 2 of 3 new bookmarks" while an export runs. The same happens with Import → PICK_IMPORT or READING, and after a STORAGE failure followed by a new action.
- **Why it matters:** this is stale data shown as current, which the review rules forbid.
- **Test gap:** the host matrix launches each scene fresh, so it misses this. `cancelAndBackAbandonTheSessionWithoutApplying` stops at CANCELLED.
- **Fix:** in render, outside the preview branch, set `line.setVisibility(GONE)` whenever `!preview`. Add a host test: Preview → Cancel → Export, then assert the line is not shown.

**F2. E export step lost the "ready" signifier and the provider note (missing original-design feature).**
- **Original:** `addressbook_transfer_export__phone-light` shows a green check next to "export is ready". Under the button it reads "Default name: purl-bookmarks.json. Local storage is requested; document providers control their own network access."
- **Current:** `zorro-light-en-phone-export_ready` has no icon or label. `Presentation.tone` gives INFO no icon (`:61`), and `Activity:156-158` keeps PICK_EXPORT at INFO. The hint (`:137`) shows only the filename.
- **Why it matters:** the local-only / provider-network disclosure exists today only in the idle `transfer_notice`. It disappears exactly when the user is choosing a destination.
- **Fix:**
  - Give non-legacy PICK_EXPORT a DONE-like "ready" tone with a check icon.
  - Add the existing `transfer_notice` provider sentence to the destination hint as a separate localized string in all 4 locales. This needs no new claim.
  - Consider the same in B, which shows the same gap in `clear-…-export_ready`. I did not open that image.

### Non-blocking

**F3. E Done tone.**
- **Original:** `_done__` uses a green check and a green "Imported" label.
- **Current:** `zorro-light-en-phone-import_done` uses a black check and "Done". `ink` resolves to `e_label_tip` for DONE (`Presentation:50`).
- **Fix:** use the E success/positive colour for DONE.

**F4. Orphaned "ms)" in the time line.**
- **Where:** `clear-light-en-wide-preview` and `zorro-light-en-wide-preview` both wrap "(1700000000000 ms)" so that "ms)" sits alone on the next line.
- **Fix:** put a non-breaking space between the number and the unit in `transfer_row_time` in all 4 locales (`%2$d\u00A0ms`).

**F5. E excluded rows use the block glyph.**
- **Original:** the E tablet shows a disabled empty checkbox for excluded rows.
- **Current:** `Activity:253-256` uses `e_ic_block` for both skins.
- **Assessment:** the meaning is kept, but this is a fidelity drift. Use the disabled empty box for Zorro and keep the glyph for Clear.

**F6. B action buttons are full width.**
- **Original:** tonal buttons are wrap-content pills (r6 phone and tablet).
- **Current:** full-width (`layout/bookmark_transfer_activity.xml:19,24`). In Preview the two greyed full-width buttons draw the eye before the preview (`clear-light-en-phone-preview`).
- **Fix:** use `wrap_content` with the original pill composition; keep `match_parent` only if the label would otherwise wrap at large text.

**F7. Lost live region for the count summary.**
- **Before:** the `transfer_counts` TextView had `accessibilityLiveRegion="polite"`.
- **Now:** the summary is only the stateDescription on `transfer_preview_head`, and the live `transfer_selected` line is hidden on compact screens.
- **Status:** unverified risk. Device TalkBack would need to confirm whether the counts are still announced when a preview appears.

### Baseline observations (not defects)

- **Compact screen:** the 320×480 @200% ru frame is cramped but reachable. The scroll window is about 46%, below the banner and above a two-line Apply. This is acceptable given the original font200 bar.
- **Wide rail:** the B rail's Saved action finishes the screen and cancels the session, the same as Back. That matches existing authority.

**Next step for the root:** send F1 and F2 (required) plus F3–F6 to Sonnet for cycle 2. In cycle 2, recheck the unopened B export_ready, error and applying renders and the E idle and error renders.