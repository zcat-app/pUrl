## Cleaning (`PurlActivity`): cycle 1 review, Opus 5.5 at medium effort, host only

### 1. Verdict: **REWORK**, TARGET NOT MET

The core editor is close to the design in both skins: the result card, parameter rows, explanation sheets, route sheets and wide two-pane layout. Commands still reach their original owners. But several designed states of this Activity are missing or were never reskinned:

- the empty manual-entry screen (`clean_empty`);
- the empty-output error;
- the "already clean" / no-parameters state;
- B's editable cleaned-link field.

Some localized 200% labels also split mid-word. The handoff's claim that `clean_empty` is a Home-only frame is contradicted by both designs' own DESIGN.md capability maps and by the E frame itself (see §3).

**Host scope:** source/resource reading plus the implementer's Robolectric renders and XML. Nothing here proves behaviour on a real device, IME, TalkBack, insets, fonts, process death or native/network paths.

### 2. What I inspected

**Root-checked evidence (from root; I could not hash-verify with Read/Glob/Grep):**
- manifest595 hash match;
- 17 changed/new `app/src` files against the unit's own baseline, no deletions;
- SPEC unchanged;
- 16 test methods, 0 failures;
- assembly and lint BUILD SUCCESSFUL.

**Evidence I checked myself:**
- `res-diff.txt` lists the 16 changed/new resource and Java files consistent with that count (plus the new test makes 17).
- `xml-final/*.xml`: `ActualCleaningHostTest` 7, `ActualRouteSheetHostTest` 1, `AppearanceEntryHostTest` 4, `AppearanceHostLifecycleTest` 4. All have 0 failures, errors and skips.
- `run17` and `run18` logs both end in BUILD SUCCESSFUL.
- `ActualCoreScreensHostTest` (`run15`) predates the final source and is excluded as evidence.

**Sources I read in full:**
- current `PurlActivity.java` and the baseline `/app/src/.../PurlActivity.java`;
- layouts: `purl_activity`, `layout-w600dp/purl_activity`, `b_clean_result_card`, `b_clean_params_head`, `parameter_layout` (current and baseline), the baseline `purl_activity`;
- E layouts: `e_purl_activity` (phone and w600), `e_clean_result_panel`, `e_clean_params_head`, `e_clean_original_panel`, `e_clean_dock`, `e_clean_route_panel`, `e_parameter_layout`;
- `clean_explain_sheet`, `e_clean_explain_sheet`, `notice_layout`, `e_notice_layout`, `info_layout`, `e_info_layout`;
- drawables `background_red` and `background_violet`;
- `cleaning_explain_strings` (en, ru), `FastCleanEnum`, `RequestUtils.viewerIntent`;
- callers of `AddressBookDetailActivity.EDIT_URL_DETAIL`;
- `AppearanceActivity` (navigation binding and `skinLayout`), `MainActivity`;
- SPEC C-1–C-4, B-1, U-1–U-3; ARCHITECTURE §Entry points and §Screen map; `compatibility.md`; both DESIGN.md files (screen lists and capability maps);
- `ActualCleaningHostTest.java` in full.

**Images opened.** Originals are from `.scratch/design/option-*/png/round-6` and `round-6-light`. Current images are from `app/build/actual-*-renders` and `cycle1/renders`.

| Cell | B Clear (original → current) | E Zorro (original → current) |
|---|---|---|
| clean, phone 411, en | `clean__phone-light` → `clear-light-en-0-clean` | `clean__phone-dark` → (`zorro-dark-en-0-edited` used for row grammar) |
| edited / warnings | `clean_edited__phone-light` → `clear-light-en-0-edited` | `clean_warnings__phone-dark` → `zorro-dark-en-0-edited` |
| empty manual entry | `clean_empty__phone-light` → `clear-light-en-0-empty`, `clear-dark-cs-2-empty` | `clean_empty__phone-dark` (and `home__phone-dark` to compare) → `zorro-light-en-0-empty` |
| no parameters / already clean | `clean_noparams__phone-light` → `clear-light-en-0-noparams` | `clean_clean__phone-light` (round-6-light) → `zorro-light-en-0-noparams` |
| empty-output error | `clean_errors__phone-light` → **no current render** | `clean_error__phone-light` → **no current render** |
| explanation sheet | `clean_explain__phone-light` → `clear-light-en-0-why-default` | `clean_explain__phone-dark` → `zorro-dark-en-0-why-default` |
| route sheet | → `clear-light-en-0-forced-onion` | `clean_route__phone-dark` → `zorro-dark-ru-0-default-tor` |
| 200% phone | `clean_largetext__phone-font200-light` → `clear-light-en-1-clean`, `clear-light-ru-1-clean`, `clear-light-es-1-clean`, `clear-light-cs-1-clean` | `clean__phone-font200-light` → `zorro-light-ru-1-clean` |
| compact 320×480 @200% | → `clear-light-cs-2-clean`, `clear-dark-cs-2-empty` | → `zorro-dark-ru-2-clean` |
| wide 900×700 | `clean__tablet-light` → `clear-light-en-3-clean` | `clean__tablet-dark` → `zorro-dark-en-3-clean` |

**Missing cells:**
- No wide@200% render exists.
- No render at all of the empty-URL error, the Undo-history-interrupted notice or the copied toast.
- No dialog renders at 411@200% or wide.
- `capture()` draws only the window, even though its comment (`ActualCleaningHostTest.java:102`) claims "a second tall image". So reachability of lower rows is checked by the view walk, not by any image.

The missing error and empty-state cells do block this scope. The rest only limit how confident the scores can be.

### 3. Preservation map and the handoff's claims

**Preserved (checked in source):**
- **CleaningSession ownership:** edit, toggle, undo and reset; `closeField` before commands; retained session plus `cleaning.*` bundle; `onRetainCustomNonConfigurationInstance`.
- **Occurrence order and duplicates:** the commands test keeps 5 rows after a toggle.
- **Explanation text:** occurrence/location reason text (`cleaning_occurrence_reason`) and the exact rule/manual reason (`reasonText`, `PurlActivity.java:705-715`).
- **P-038 row action:** content and state descriptions keep n of N, location and name (`:865-869`).
- **Fragment rule:** host shown only for fragment occurrences (`:771-775`).
- **Copy:** writes the exact text and never reads the clipboard.
- **Save:** opens `AddressBookDetailActivity` in add mode (no `EDIT_EXISTING`), the same contract as `WebViewExportActivity`.
- **Open:**
  - B uses `viewerIntent(url)`.
  - E's per-visit choice goes through `ExplicitVisitActivity.WITH_TOR`, and onion/I2P fall through to the host-classified path (`RequestUtils.java:90-95`).
  - B's sheet writes the global preference with failure feedback.
  - This matches SPEC B-1 ("B's global route control retains its stated scope; E's Open route sheet is a next-visit choice").
- **Share:** keeps its finish-on-external-entry behaviour.
- **Screen capture:** `ScreenCapturePolicy.showDialog` is used for both sheets.
- **Notices:** the direct-output and Undo-interrupted notice texts are restored, with polite live regions.
- **Fields:** IME/input type preserved on all four fields; `labelFor` preserved.
- **Global Tor switch → route control:** compatible under B-1 as adopted.
- **"Parameters available" icon → live counts:** acceptable.

**Claim: "both fields editable in both modes" (compatibility.md decision 2, "already in snapshot").**
- Decision 2 is a *Recommendation* ("explicit affordances in every entry mode").
- The approval paragraph covers only B-1/B-4. It *characterizes* editor capabilities as compatible integration work.
- No SPEC clause restricts editability by entry mode. C-4 says "wherever those actions are available", and C-2 already defines that a source edit resets choices.
- Not a SPEC conflict, and capability is only added. Provenance and Undo go through `session.edit`.
- "Already in snapshot" is an unverified implementer claim; I could not read the unit baseline file, only hashes.
- The B DESIGN map (lines 84-85) describes the original as read-only in external mode and the cleaned link as an explicit "Cleaned link (editable)" field. That explicit B affordance is missing (finding B4).

**Claim: "`clean_empty` is the Home-only frame" — FALSE for both skins.**
- B DESIGN line 75 maps the Home landing to `screen_home`. Line 78 separately maps "Manual entry mode | `screen_clean_empty` (focused field, paste chip, 'Check parameters', 3-step explanation)".
- E DESIGN line 88 has `screen_clean_empty`: "Mascot above a Tip, link field, Clean link, Check clipboard, other ways in". Line 318: "Manual URL entry | Home field, `screen_clean_empty`".
- The E frame has the editor's back-arrow "Clean link" header, which differs from `home__phone-dark` (pURL masthead plus tiles).
- In B, `AppearanceActivity.java:158-170` opens `PurlActivity` (not `MainActivity`) from the Clean destination. That reaches this Activity's empty draft directly.

**Prior handoff findings 1–6** (notice text, E why button size, explanation sheet, E warning bubbles, E Original pill, non-http on an empty draft): resolved in source and in the images I opened.

### 4. Scores (1–5; original columns from the actual reference frames, fixed for later cycles)

**B Clear**

| Dimension | Original | Current | Basis |
|---|---|---|---|
| Structure / hierarchy | 5 | 3 | Main and wide are faithful; the empty, no-parameter and error states lack their composition |
| Components | 5 | 3 | No editable-field treatment; legacy `info_layout` boxes; double border on the no-params box inside the card |
| Spacing | 5 | 3 | 320@200% pinned bar plus nav leave about 4 content lines; the cleaned link is not visible at first |
| Typography | 5 | 3 | ru 411@200% "Копиров/ать", "Сохрани/ть"; cs 320@200% "Kopír/ovat"; weaker sheet label hierarchy; URL breaks before "-" |
| Colours | 5 | 4 | Error state has no error colour (`background_red` is a neutral surface) |
| Icons / illustration | 5 | 4 | Missing no-params check, error "!" icon, link-field icon |
| State presentation | 5 | 2 | Empty, no-params and error not designed; Copy/Save look enabled on an empty draft with no reason line |
| Complete visible / reachable content | 5 | 3 | No 3-step guide or helper text; no "from Share" provenance |
| 48dp named targets | 5 | 5 | Asserted on every render; why-button names are generic (see B6) |

**E Zorro**

| Dimension | Original | Current | Basis |
|---|---|---|---|
| Structure / hierarchy | 5 | 3 | `clean_empty` composition absent; wide uses the phone dock with no "Save to address book" |
| Components | 5 | 4 | Rows, stamps, dock and sheets are good; Tip and Error bubbles absent |
| Spacing | 5 | 4 | The 2×2 dock at 200% takes about 25% of the height (the original keeps one row) |
| Typography | 5 | 4 | URL breaks before "-", against the DESIGN break policy |
| Colours | 5 | 4 | "Changed directly" title not amber; error not vermilion |
| Icons / illustration | 5 | 2 | `mascot_calm` (empty) and `mascot_stop` (error) missing; Tip bulb (clean) missing |
| State presentation | 5 | 2 | `clean_empty`, `clean_error`, `clean_clean` not implemented |
| Complete visible / reachable content | 5 | 3 | Tip, "Link to clean" helper and "Other ways in" missing |
| 48dp named targets | 5 | 5 | Why button is now 48dp |

### 5. Findings

**Blocking**

**B1. The empty manual-entry draft is not the designed `clean_empty` (both skins).**
- Source: `PurlActivity.java:98-103` only opens the Original field.
- Images:
  - `clear-light-en-0-empty`: blank result area, "0 kept / 0 dropped", "0 parameters", a switch hint with no switches.
  - `zorro-light-en-0-empty`: no mascot, Tip, helper text or "Other ways in".
  - `clear-dark-cs-2-empty`: at 320@200% no input field is visible at first.
- Rule: B DESIGN line 78 and E DESIGN line 88.
- Fix: compose an empty-draft state in `PurlActivity` that binds the *existing* `original_url` as the "Link to clean" field, with:
  - helper text;
  - the 3-step guide (B) or mascot, Tip and "Other ways in" text (E);
  - a Clean / Check action mapped to the existing `closeField` + render.
- Hide the result-card commands and counts, or show them disabled with a reason line.
- Any Paste / Check-clipboard button must read only on an explicit tap, as `MainActivity` already does (compatibility.md "compatible additions").

**B2. The empty-output error has no designed error presentation.**
- Source: `PurlActivity.java:610-629`. `background_red.xml` is `purlSurface` (neutral), the same family as `background_violet`.
- No current render exists. Originals: B `clean_errors__phone-light` (red field error with icon) and E `clean_error__phone-light` (stop mascot above an "Error" banner).
- Rules: E "Errors: 'Error:' + icon + box"; B "field errors with a 2dp error stroke, an error icon and a message".
- Consequence: an error is visually indistinguishable from a neutral information box.
- Fix: add skin error layouts (B error card or field-error treatment; E Error banner with `mascot_stop`) and render the state in every locale.

**B3. The no-parameters / already-clean state was not reskinned.**
- Source: `PurlActivity.java:634-636`.
- Images:
  - `clear-light-en-0-noparams`: legacy box with a double border inside the card; "0 parameters"; a switch hint with no switches.
  - `zorro-light-en-0-noparams`: plain box, no "Nothing to cut" Tip, no bulb, no "Nothing to remove" status.
- Originals: B `clean_noparams` (message with a check icon inside the result card) and E `clean_clean`.
- Fix: move the message into the result card (B) or an E Tip bubble, and hide the irrelevant heading and hint. Keep the existing `no_parameters` string.

**B4. B's cleaned link has no editable affordance.**
- Source: `b_clean_result_card.xml:9` (bare `EditText`, `background=@null`).
- Images: `clear-light-en-0-edited` vs `clean_edited__phone-light`, which shows an outlined "Cleaned link (editable)" field.
- Consequence: the output-edit capability carried over from the original external mode can't be discovered in B. E has a pencil; B has nothing.
- Fix: give B an explicit field outline/label, or an Edit control like E's.

**B5. Mid-word label splits at large text.**
- Source: `pinActionsAtLargeText`, `PurlActivity.java:147-170`, which uses equal-weight Copy/Save columns.
- Images: `clear-light-ru-1-clean` ("Копиров/ать", "Сохрани/ть"); `clear-light-cs-2-clean` and `clear-dark-cs-2-empty` ("Kopír/ovat", plus unequal button heights).
- The test checks ellipsis and clipping but not word splits.
- Fix: stack the buttons full width when the longest word doesn't fit, as the original `fitActions` did, and assert no break inside a word.

**Nonblocking**

**B6. Why-button names don't identify the occurrence.**
- Source: `parameter_layout.xml:14`, `e_parameter_layout.xml:18`. Every row's button reads the same "Explain this parameter choice".
- E DESIGN also makes the whole row the explanation target; that is not implemented.
- Suggestion: set the name per row ("Explain parameter n of N, location, name").

**B7. URL line breaks violate both DESIGN break rules.**
- Seen in every clean render: "domaci/-xyz", "novinky/.cz".
- Display-only spans are required. This applies at least to the non-editable `original_view`.

**B8. External-entry provenance is missing.**
- Both designs show "Original · from Share · read-only". Current shows "Original · read-only" only.

**B9. E wide doesn't follow the tablet design.**
- It uses the phone circle dock instead of the right-aligned labelled bar, and has no "Save to address book" in the route panel.

**B10. Manual-mode Reset skips `captureSelections()`.**
- Source: `PurlActivity.java:461`; the external branch does call it (`:451-456`).
- Consequence: Undo after Reset may restore stale caret positions. Source-derived only, not reproduced.

**B11. ARCHITECTURE.md is out of date for this screen.**
- Lines 168-181 and 192 still describe green/red rows, the Use Tor switch, mode-specific fields and the Detail/Preview/Share row.
- The guide requires updating it when documented behaviour changes.

**B12. Explanation sheets are a little weaker than the designs.**
- B: label hierarchy is weaker and there is no divider above Done.
- E: the "What this site keeps" section, which used real data, was dropped.

**Unverified risks (host can't establish these)**
- **Live region on the E cleaned-link field:** `accessibilityLiveRegion="polite"` on the editable `base_url` (`e_clean_result_panel.xml:12`). TalkBack may re-announce the whole URL on every keystroke or toggle.
- **B count pills:** both pills are live, so one toggle may produce two announcements.
- **Sheets on recreation:** the explanation and route sheets are not restored after recreation (dismissed silently).
- **Device behaviour:** IME, insets, real touch, process death and font fallback are all unverified.