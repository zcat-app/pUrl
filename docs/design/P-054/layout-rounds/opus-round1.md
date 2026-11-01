<!-- Actual CLI model: claude-opus-5-5; effort: medium; session: 50f63e9b-eee2-4ae6-b69c-f47d5b600c79. -->

# P-054 layout round 1: independent design review (Opus 5.5, medium)

**Verdict: REWORK and INCOMPLETE. The work goes back to Sonnet for round 2 of 3.** B scores **7.0** against its 8.4 threshold and E scores **6.5** against 8.3. Both are below the originals on the same screens. This verdict grants no runtime or final implementation approval.

## 1. What I reviewed, and the limits

**Submission and docs:** `docs/design/P-054/layout-rounds/sonnet-round1.md`, `layout-rounds/README.md`, `root-binding-notes.md`, `compatibility.md` and AGENTS.md.

**Production source I read:**
- `res/layout/main_activity.xml` (B home) and `e_main_activity.xml`
- `purl_activity.xml` and `e_purl_activity.xml`
- `parameter_layout.xml` and `e_parameter_layout.xml`
- `settings_activity.xml` and `e_settings_activity.xml`
- `AppearanceActivity.java`: chooses the `e_<name>` layout for Zorro (l.90–98) and maps the nav targets (l.128–131).
- `MainActivity.java`: home bindings.
- `PurlActivity.java`: `initTor`, `showRouteChoice`, `updateRoute` (l.115–146) and `updateParameterControl` (l.421–451).

**Host renders:** `appearanceHost/build/renders/*`. All 240 PNGs are newer than the changed layouts and Java. The only file changed after them is the unrun `AppearanceHostLifecycleTest.java`. I looked at these at full size:
- Clear light en: phone, 200% and tablet for main, purl and settings.
- Clear: dark en phone purl, and ru 200% main.
- Zorro Parchment: en phone (main, purl, settings), en 200% purl, en tablet purl, ru phone purl.
- Zorro Midnight: en phone purl and en 200% settings.

**Original references (read-only):**
- B `png/round-6`: `home__phone-light`, `clean__phone-light`, `clean__phone-font200-light`, `clean__tablet-light`, `settings__phone-light`, `settings__tablet-light`.
- E `png/round-6-light`: `home__phone-light`, `clean__phone-light`, `clean__phone-font200-light`, `clean_route__phone-light`, `settings__phone-light`.

**Limits. None of these is excused:**
- **Fixed-height renders only.** There are no tall renders now, so these were never rendered:
  - Clean parameter rows beyond the first one or two
  - the Settings sections for Appearance, Theme, Language, Help and Exit
  - the bottom of the B home ways card
- **Missing render variants:**
  - no compact 320dp renders, although the prompt and both originals have them
  - Midnight only in English
  - Clear dark only in English
  - no Zorro 200% render in cs, es or ru
- **The host Clean fixture is synthetic and hard-codes English text** (`ProductionLayoutsTest.java:79–81`). So:
  - the ru/cs/es Clean renders do not show localized row text, counts or positions
  - the row state shown in the renders is the layout default, not what `PurlActivity` binds
- **Nothing ran.** No device, ADB, lint, assembly or JVM tests. The new lifecycle host test was not run, and I don't treat its existence as a pass.
- **Six screens are not the app.** These still use the legacy composition the user rejected: About, Guide, Address book (list, detail, delete, transfer), Sharing servers, I2P names, I2P visit, Private library (including Receive setup and live confirmation), the viewer (including the Response inspector), archive import, Visit, the console/info/save dialogs, info rows and web preview. There are also no `layout-w600dp` overrides; the directory is empty.

## 2. Scores

These scores cover only the submitted screens: home, Clean and Settings for each skin. They compare each screen with the same screen in the original round-6 template. A whole-app B/E score is **UNSCORED/INCOMPLETE**, because most app screens are still legacy compositions.

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 7.8 | 7.2 |
| Simplicity / UX | 7.4 | 6.5 |
| Accessibility | 6.8 | 6.3 |
| Adaptive layout | 5.8 | 5.8 |
| Craft | 7.0 | 6.6 |
| Feature completeness (submitted screens) | 6.5 | 6.3 |
| **Overall** | **7.0** | **6.5** |
| Threshold | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

Where these screens beat or match the originals:
- B home is nearly identical to `home__phone-light`.
- B Settings phone follows B's card, icon-tile and switch composition faithfully.
- E home is unchanged from the original and still faithful.

Those are not enough to offset the Clean and wide-layout regressions below.

## 3. Findings

### A. Template fidelity

1. **The B Clean action row breaks up (B)**
   - **Evidence:** `clear-light-en-phone-purl_activity.png`.
   - **Problem:** Undo, "Restore automatic parameter choices" and Detail each sit on their own row, with large gaps. Detail is indented away from the start edge. The reference has one row: "Undo · Restore defaults".
   - **Fix:** Use B's concise "Restore defaults" label and keep the full accessibility name (the root ledger already asks for this). Lay Undo, Restore and Detail out as a single wrapping text-button row aligned to the start.

2. **The B original-link disclosure is a legacy underlined field (B)**
   - **Evidence:** the reference shows "Original · from Share · read-only" with the removed parts struck through. Production shows a plain "Original URL:" label and an underlined EditText inside the tonal card.
   - **Fix:** Rebuild the read-only and editable states in B's components and keep the removed-parts visualisation. This must stay compatible with the decision in `compatibility.md` §2 that both original and cleaned text remain editable.

3. **B's wide two-pane layouts are gone (B)**
   - **Evidence:** `clear-light-en-tablet-purl_activity.png` and `…-settings_activity.png` are single centred columns. The references (`clean__tablet-light`, `settings__tablet-light`) put the result card beside the parameter list, and Privacy beside Appearance/Help. The rail is kept.
   - **Fix:** Add `layout-w600dp` (or equivalent) two-pane compositions for Clean and Settings in both skins.

4. **The E parameter toolbar is broken up (E)**
   - **Evidence:** `zorro-parchment-en-phone-purl_activity.png`. E's single "Undo · Reset · Original" row becomes four rows: Undo; a two-line "Restore automatic parameter choices"; a full-width "Original link · show"; and "Route · Detail".
   - **Effect:** At 200% (`zorro-parchment-en-font200-purl_activity.png`) no parameter row appears in the first viewport. The reference's first row is visible at 200%.
   - **Cause:** Sonnet moved Route and Detail into this chip group, and the long production label is used.
   - **Fix:**
     - Use the designed "Reset" label and keep the full accessibility name.
     - Put Route back in E's route sheet or dock, as the original does.
     - Make Detail a secondary or overflow item so the parameter list stays above the fold.

5. **E Settings has lost its rules and editorial text (E)**
   - **Evidence:** in `zorro-parchment-en-phone-settings_activity.png` and Midnight 200%, the ink rules between rows are gone. Each switch now gets a short summary plus an outlined "Details" pill, which crowds the next row at 200%.
   - **Effect:** This is B's summary-plus-details pattern inside E chrome, not E's full-text panel.
   - **Fix:** Restore the dividers. Either show E's full text inline, as `settings__phone-light` does, or use an E-styled disclosure that sits inside its rule.

6. **The E route choice is a generic dialog (E)**
   - **Evidence:** `PurlActivity.showRouteChoice` builds a plain `AlertDialog`: a scope title and two single-choice items. The original `clean_route` sheet has:
     - "Open in viewer"
     - the default noted as coming from Settings
     - a description for each option
     - a note that .i2p always opens in the I2P visit
     - a pinned "Open via Tor" and Cancel
   - **Status:** not rendered by the host.
   - **Fix:** Build E's bottom-sheet composition. It must state the approved per-visit scope and the rules for mandatory onion and I2P routes.

### B. Missing app or design features

7. **"Open" is not labelled with its route, in either skin (B, E)**
   - Both references say "Open via Tor". Production shows a static "Open", and nothing binds a route into the Open label.
   - **E dock:** it always shows the Tor glyph (`e_purl_activity.xml`, static `@drawable/e_ic_tor`). With the Direct route this misstates the route identity.
   - **B route control:** `updateRoute` binds "Route: X" at runtime, which is acceptable.
   - **Fix:** Bind the Open label and icon to the effective route, and handle mandatory onion/I2P routes.

8. **Whole-app coverage is missing**
   - Every screen listed under §1 limits is still legacy.
   - B's missing Receive setup, live confirmation and Response inspector have not been designed.
   - No E `e_` variants exist beyond home, Clean, parameter row and Settings.
   - Under the stated scope this is the main blocker. It is not a scoring footnote.

9. **The B home "Check parameters" button is an addition**
   - It is borrowed from B's `screen_clean_empty`. It fits B's visual system, but it changes the reference composition.
   - The visit-only Hide also changes the reference composition.
   - Both need the orchestrator's acceptance, as Sonnet noted.

### C. Bound state and accessibility

10. **The B Kept/Dropped pill does not follow state**
    - **Evidence:** `parameter_layout.xml` gives the state pill a fixed `b_surface_container` tint and minus icon. `updateParameterControl` changes only the text for the B skin.
    - **Effect:** A kept row would show "Kept" on a grey pill with a minus icon, which contradicts the reference's blue check pill.
    - **Fix:** Bind tint and icon to state; the root ledger lists this too.

11. **E stamp/action grammar is fixed in source but shown wrong by the host**
    - **Source:** `PurlActivity.java:433–443` restyles the stamp background, icon and ink and the row panel. This looks correct.
    - **Host render:** every row shows a green ✓ stamp, including "Dropped", and every action says "Drop", for example green "✓ Dropped" next to "⊖ Drop". The fixture shows the layout default, not the bound state.
    - **Conclusion:** the corrected grammar is unverified at every text size.
    - **Further conflicts:**
      - The Keep action reuses `e_ic_check`, the same glyph as the Kept stamp. The root ledger says "E Keep action must not reuse a state checkmark", although the original reference itself shows "✓ Keep". This conflict needs a decision.
      - `parameter_name_add` has `maxLines="1"`, so cs/ru Keep/Drop labels at 200% may clip. No render covers this.
    - **Fix:** Make the host fixture drive the real binding, or set state per row. Then render 200% in all four locales.

12. **The E Original toggle is clipped in every locale**
    - **Evidence:** `e_purl_activity.xml` gives `original_toggle` `maxLines="1"`, and the label is cut with no ellipsis:
      - en shows "Original link · show" (the full text ends "show what was removed")
      - ru shows "Исходная ссылка ·" (the full text continues "показать изменения")
    - The content description is complete, but the visible label is clipped.
    - **Fix:** Allow wrapping or use the designed short "Original" label.

13. **Bottom navigation breaks words in ru at 200% (B)**
    - **Evidence:** `clear-light-ru-font200-main_activity.png` shows "Очист/ка", "Сохра/нённо", "Перей/ти", "Библи/отека".
    - **Fix:** Use a single-line label with autosize or a smaller minimum, or switch to icon-plus-label stacking that avoids hyphen-free splits. Check cs as well.

14. **The B home field icon overlaps the hint**
    - **Evidence:** in every B home render the link icon sits on "Link to clean" ("⊝nk to clean"). At ru 200% the hint is also cut to "Ссылка для очис…".
    - The original B layout uses the same `startIconDrawable`, but its field has no `textDirection="ltr"` and its reference render has no overlap.
    - **Status:** could be a host artifact, but not verified.
    - **Fix:** Check the start-icon padding with `textDirection` and on a device.

15. **Smaller polish issues**
    - B Settings: the "Details" buttons are indented off the title column.
    - B Clean: "Parameters" has lost the count from "5 parameters".
    - E home copy changed from the designed labels to production title case ("Open Archive", "Address Book", "Clean a link" on the button). This is acceptable as production strings, but it is a slight copy regression.

**Does E's stamp and action grammar survive larger text, with production labels and the original-source controls?** No. The bound grammar looks right in source but is not rendered. At 200% the long production Restore label, plus Route and Detail moved into the toolbar, push every parameter row below the first viewport. The Original toggle is clipped in all locales, and the dock's Open loses both its route label and correct route glyph.

## 4. Final design verdict

**REWORK (B 7.0 < 8.4, E 6.5 < 8.3) and INCOMPLETE (whole-app fidelity is unscored).**

Round 2 should focus on:
1. Clean toolbar labels and density in both skins.
2. Wide two-pane compositions.
3. A route-labelled Open, and E's route sheet.
4. B pill state binding.
5. A host fixture that drives real row state, plus tall, compact, 200% and four-locale renders.
6. Toggle clipping and ru navigation wrapping.
7. Restoring E Settings' rules and editorial text.

Beyond that, every legacy screen named in §1 still needs a faithful B and E composition, including B's Receive setup, live confirmation and Response inspector. Runtime and device acceptance, and the final fresh Astra/high review, remain outstanding.
