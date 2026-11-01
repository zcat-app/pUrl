# Editor (AddressBookDetailActivity) verification: B Clear and E Zorro, host only

**Verdict: REWORK.** The scope is narrow. All four reported Editor fixes, the approved F1 contract and every app and design feature I checked hold up. One visible-content defect stops a PASS: the Russian Description label in B is cut off with "…" at 200% text. The 15 host tests don't catch it.

This verdict is from source and images only. It is not a runtime, final Astra or integration approval.

## 1. Scope and evidence I inspected

- **Guides and spec:** the applicable `AGENTS.md`, plus SPEC D‑1, D‑2 (as amended, `docs/SPEC.md:949-963`) and U‑3. Both handoff documents were used as pointers only.
- **Source, read in full:**
  - `AddressBookDetailActivity.java` (all 642 lines)
  - `AppearanceActivity.java`, for the skin choice, `bindCommands` and the rail
  - both editor layouts, both editor Delete dialogs, and the en/cs/es/ru values in `editor_design_strings.xml`
  - `ActualEditorHostTest.java` in full, and the touch and test structure of `ActualEditorFalsificationHostTest.java`
- **Facts files:** `facts-final/f1`, `f2`, `f4` and `f5`.
- **Test results:** the suite headers in the result XML.
  - before1: Falsification 6 tests, 4 failures.
  - after1: Falsification 1 failure; Editor 9 tests, 0 failures.
  - final: Falsification 6/6 and Editor 9/9, with 0 failures, 0 errors and 0 skips.
- **Not done:** I could not re-run the hash checks (Read-only), so I'm relying on root's statement that they match. I did not open the lint SARIF, f3/f6 facts, or the cross-Activity relabelled batches.

**Images I opened myself:**

| Original (`.scratch/design`) | Current (`renders-final`) |
|---|---|
| B r6 edit phone-light | B edit-invalid en phone (window + full) |
| B r6 edit tablet-light | B edit-invalid en wide (rail) |
| B r6 edit phone-font200-light | B edit-invalid ru compact (window + full) |
| B r6 delete phone-light | B conflict en phone; ru font200 full; ru compact full |
| E r6 edit phone-dark | B add-required ru compact full; cs compact full |
| E r6 edit_conflict phone-dark | B delete en phone |
| E r6 delete phone-dark | E edit-invalid en phone dark (window + full); ru compact full |
| E r6-light edit tablet-light | E edit-invalid en wide light |
| | E conflict en phone dark (window + full) |
| | E delete en phone dark |

**Not inspected by me:**
- B dark renders, all es renders, E phone-light, and the font200 renders other than the ones listed.
- The unavailable, missing and save-failed renders, and dialogs in locales other than en.

I make no image claims about these.

## 2. F1 (approved contract) and F2–F8

- **F1 conforms to the amended D‑2.**
  - `linkBlocked = !url.isEmpty() && !isValid(url)` (`AddressBookDetailActivity.java:518`).
  - Save is disabled in both skins when `linkBlocked` or storage is unavailable (`:519`). Visit and Copy are disabled only in B (`:520-523`).
  - An empty URL leaves Save enabled, so a press shows both required errors (`:350-362`; f1 rows 2/20/38/56).
  - A missing name never disables Copy or Visit for a valid URL (f1 rows 27-28, 63-64).
  - In E, Visit and Copy stay pressable and refuse with the URL error (f1 rows 60-61, 69-70). The deferred name feedback (rows 23 and 59) is the approved consequence.
  - Disabled controls report `a11yEnabled=false`, and the reason sits in a polite live-region row. Existing mode and storage restrictions are unchanged (`:263-266`, `:524`).
- **F2 is fixed.** B's Add-mode reason is `editor_save_reason_add_clear` (`:526`). f2 shows it naming only Save in all four locales, while Edit keeps the designed sentence.
- **F3 is fixed (banner inset).** The B error card has no inner padding (`address_book_detail_activity.xml:19`). The current en conflict image shows a 16dp inset. I did not inspect the Czech 3-line claim.
- **F4 is fixed.** `renderOpenExisting()` (`:444-448`) is called on every URL change (`:200`) and on restore (`:440`).
  - f4 shows the button hidden for another URL. The recreation test restores it only for the conflicting URL, and the button opens exactly `EDIT_URL_DETAIL=TOR_BLOG` with `EDIT_EXISTING` (`ActualEditorHostTest.java:573-584`).
  - Keeping the banner, and stacking editors on each Open, both match the baseline. Neither is a defect.
- **F5 is fixed.** `group.clearCheck(); group.check(nav_saved)` (`:615-618`).
  - f5 shows `checked=true` with the primary label colour, and the wide image shows the highlighted Saved item.
  - The shared rail keeping another destination checked after navigating is a baseline dependency, noted only.
- **F6 is fixed.** The shorter cs/ru titles are in `values-cs`/`values-ru :4-5`. The ru compact image shows a 2-line title with the content still readable.
- **F7 test gap is fixed.** The `press()` helper requires a visible, enabled, clickable control (`:260-263`).
  - The falsification test sends real DOWN/UP touches through the window root after scrolling the control into view.
  - The only direct listener calls are labelled (`:453-454`).
  - The synthetic conflict restoration remains as stated in the test header.
- **F8 is relabelled.** The two cross-Activity batches were not executed, as reported.

## 3. Feature preservation (by source)

These are all preserved:
- **Add/Edit and identity:** Add/Edit entry and mode, and the original-key edit `edit(originalUrl, draft)` versus `create` (`:237`).
- **Fields:** all fields, local topic chips with toggle and checked sync (`:569-607`), the destination recomputed from the visible URL, and the Saved time.
- **Name versus URL rules:** Save requires a name; Copy and Visit check only the exact visible URL with no normalisation (`:275`, `:281-283`). The toast respects the private-copy setting.
- **Refusal and error paths:** conflict, missing original, unavailable storage, save failure and delete failure each show a distinct banner title and reason, and the draft stays (`:424-441`).
- **Delete dialog:**
  - It names the original record and key, never the draft (`:370-384`).
  - Cancel, a stale-cancel guard (`:402-405`), dismissal in `onPause` (`:338-341`) and screen protection (`:95`, `:414`) are all in place.
- **Recreation:** all draft, error and identity keys are kept (`:293-330`).
- **Navigation and appearance:** Back, locale and skin follow the shared base Activity. The B wide rail shows Saved checked and highlighted.

**No compatible feature is missing.**

## 4. Findings

**R1 (blocks PASS): the Russian Description label in B is cut off at 200% text.**
- **Source:** the B Description field label `@string/editor_description` (`address_book_detail_activity.xml:41`), with ru `"Описание (необязательно)"` (`values-ru/editor_design_strings.xml:12`).
- **Current images:**
  - `conflict-full/conflict-clear-light-ru-font200.png`, a full-width 411dp phone, shows "Описание (необязатель…".
  - `conflict-full/…-ru-compact320x480-font200.png` and `add-required-full/…-ru-compact…` show "Описание (необя…".
  - `edit-invalid-full/…-ru-compact…` shows the label cut off where it sits on the field border, as "Описание (необяза…".
- **What the user sees:** the only visible cue that the field is optional ("(необязательно)") is lost. The TalkBack name probably keeps the full text, but that is unverified.
- **Comparison:** E draws this label as a wrapping TextView and shows it whole (E ru compact image). cs "Popis (nepovinný)" is whole. The original B only shows labels whole and has no ru 200% image.
- **Why the tests missed it:** the "no ellipsis" check (`ActualEditorHostTest.java:198`, `:231-244`) only inspects TextViews. The label of a Material text field is drawn by the field itself, so the check never sees it.
- **Suggested fix:** use a ru label that fits, or show "Необязательно" as helper text under the field in B. Then add a test that measures each B field label against the space it has.

**R2 (minor, not blocking alone): a Russian word breaks mid-word on the B "Open existing" button at compact 200%.**
- **Source:** the button allows 6 lines and has no hyphenation (`address_book_detail_activity.xml:25`); ru string at `:34`.
- **Current image:** `conflict-full/conflict-clear-light-ru-compact320x480-font200.png` shows "существующу / ю", with one letter alone on a line, over 5 lines. The button is fully drawn and reachable.
- **Suggested fix:** turn on full hyphenation for this button, or use a shorter ru label.

**L1 (unverified limitation, not a finding):**
- **Behaviour:** in E, pressing Visit or Copy with an invalid URL re-sets the same error text (`:356-362`).
- **Gap:** on compact or 200% screens that error is scrolled off-screen, so a sighted user sees no change, and whether TalkBack re-announces it is unverified.
- **Baseline:** the old code was the same.
- **Suggestion (optional):** scroll to or focus the error when a press is refused.

## 5. Test adequacy

**Strong:**
- The real Activity is used, with only read-only, immutable record and topic fixtures substituted.
- User commands go through `press()` and real touch dispatch.
- Intents, clipboard and toast are actually checked.
- Save, Delete and unavailable failures come from the real host DAO failing.
- The window-wide checks cover horizontal fit, no TextView cut-off or clipping, 48dp targets with accessible names, and reachability by scrolling.

**Not real evidence:**
- The conflict state is restored from a synthetic bundle, not produced by a real Realm CONFLICT result.

**Unverified:**
- Real Realm commit, MISSING and CONFLICT results; TalkBack speech; insets and IME; the secure window; device fonts.
- `BookmarkEditingActivityTest` has not been run.

**Gaps:**
- Field labels drawn by the Material field are not checked for cut-off (R1).
- No check for mid-word breaks.
- No render of the Add + invalid URL state; the B Add reason is shown only in the facts files.

## 6. Fidelity scores (1–5, same dimensions; original r6 versus current, comparable en states)

| Dimension | B orig | B cur | E orig | E cur |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colour | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 |
| States (invalid, conflict, delete) | 5 | 5 | 5 | 5 |
| Whole content at 200% | 4* | 5 (en) / **4 (ru)** | 5 | 5 |
| 48dp targets | 5 | 5 | 5 | 5 |

\*The original B font200 image cuts its own URL error ("host") off under the sticky footer. The current en version is whole.

**Is current no lower?** For comparable original states (en phone, font200 and wide, and both Delete dialogs), current is no lower in either skin.

- **ru 200% in B:** current scores 4 for whole content. The original has no ru 200% image to compare against, so this is not offset by any comparison or added capability. It stands as R1.
- **Error wording:** current uses the app's existing localised error strings rather than the mock-up text. That is required preservation, not a loss.

**Next step:** fix R1 (and optionally R2), then add the label measurement test. Root stops here; no automatic design round has been started.