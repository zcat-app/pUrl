## 1. Verdict: **REWORK** (Settings, cycle 2 of 3). **TARGET NOT MET.**

All seven cycle-1 findings are fixed, and their fixes are sound: B1, B2, mode label-in-name, Details names/state/recreation, the B dividers and wide headings, and the E dividers. Three defects still block a PASS:
- **N1** is new in cycle 2.
- **N2** was missed in review 1.
- **N3** is newly seen in a state render.

Each one lowers a comparable score below the original.

## 2. What I inspected and host limits

**Source I read myself (working copy):**
- `SettingsActivity.java` (all of it).
- `layout/settings_activity.xml`, `layout/e_settings_activity.xml`, `layout-w600dp/settings_activity.xml` (all of each).
- `values{,-cs,-es,-ru}/settings_design_strings.xml` (the relevant keys).
- The app strings `enable_*_description`, `safe_browsing_description`, `screen_capture_*` and `appearance_*`.
- The `B.Btn.Segment` and `B.Btn.Segment.On` styles in `b_styles.xml:206-229`.
- `ActualSettingsHostTest.java` (all of it) and `SettingsReviewRegressionHostTest.java:98-268`.
- SPEC U-1, U-2 and U-3 (`SPEC.md:1114-1188`).

**Originals:**
- B `layout/screen_settings.xml` and `layout-w600dp/screen_settings.xml`.
- E `layout/screen_settings.xml`, plus the E strings for the four descriptions.
- B `Btn.Segment` and `Btn.Segment.On` styles.

**Pre-reskin baseline:** `app/src/.../SettingsActivity.java`, all of it.

**Result XMLs (testsuite headers read; detailed content read for the regression class):**

| Run | Methods | Result |
|---|---|---|
| run3 | 1 | 0 failures/errors/skips |
| run4 | 6 | 0 failures/errors/skips |
| run5 | 5 | 0 failures/errors/skips |
| root-validation Regression | 8 | 0 failures/errors/skips |
| root-validation Appearance | 2 | 0 failures/errors/skips |
| prior-failures (against cycle-1 sources) | 8 | 8 failures, as intended |

That is 22 current host methods. I did not open the assemble or lint logs, and I did not recompute any hashes; those are root-checked claims.

**Images I opened:**

| | B Clear | E Zorro |
|---|---|---|
| Original | r6 phone-light, r6 tablet-light | r6-light phone-light |
| Current, main matrix | light-en-phone, light-en-wide, light-es-wide, light-ru-wide-font200, dark-cs-compact320x480-font200 (full and viewport) | light-en-phone-full, dark-en-phone-full, light-ru-wide-font200 |
| Current, states | details light-en-font200-full; capture-pending dark-ru-compact-full; appearance-failed dark-en-compact-full | appearance-failed dark-en-font200-full and light-en-compact-full |

**Images not opened:** unreadable, capture-failed and names-count renders (asserted by tests only), all E cs/es renders, and B dark phone.

**No dialogs, menus or fragments exist** on this screen.

**Host limits:** nothing here establishes device TalkBack, IME, insets, fonts, process death or real file locks.

## 3. Preservation and prior findings

**App capabilities match the baseline:**
- The four preference switches go through `SharedPreferencesUtils` and are restored in `onResume`.
- The screen-capture `renderScreenCaptureSetting` is byte-equivalent to the baseline, including its pending/failed/unreadable logic.
- The Sharing and I2P names entries are explicit Intents.
- Language choice saves the preference, restarts with `reloadLocale`, then calls `finish`.
- Back and `attachBaseContext` are preserved.
- Additions: Guide, About, Exit; the skin/mode chooser with saving/failed status; the off-main Sharing summary.
- The names count still uses `observedAcceptedCount` with the Watch held only between `onStart` and `onStop`. Cold, active, error and never-initialized all show the neutral text, never 0. Its source and fixtures are unchanged.
- The U-2 wording is complete in both skins.

**Prior findings:**

| Finding | Status | How I checked |
|---|---|---|
| B1 (cs/ru heading repeat and help naming wrong skins) | Resolved | cs "Styl", ru "Стиль"; help is built from the live button labels at `SettingsActivity.java:50-51`; seen in the cs-compact and ru-wide200 renders |
| B2 (language rows announced as navigation) | Resolved | `:361-377`: row is a RadioButton-class node, checkable, checked follows the saved language, inner radio hidden |
| Mode label-in-name | Resolved | All four locales |
| Details names, state and recreation | Resolved | `:141-156`; recreation tested |
| Wide heading alignment | Resolved | Holds in en/es; ru wide200 still differs, see nonblocking 1 |
| B dividers to the card edge | Resolved | Seen in renders |
| E extra dividers | Resolved | E dividers now match the original exactly (seen) |
| E Paper/Night labels | Accepted | No change, no gate, as instructed |

**New regressions:** N1 (introduced in cycle 2), N2 (present since cycle 1, missed in review 1) and N3 (newly observed in a state render). Details are in section 5.

## 4. Scores (1–5). The original columns are fixed from review 1.

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 4 | 5 | 5 |
| Components | 5 | **4** (N2) | 5 | 5 |
| Spacing | 5 | 4 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons | 5 | **4** (N2: no selected check) | 5 | 5 |
| State presentation | 4 | **3** (N1, N2) | 4 | **3** (N3) |
| Complete visible / reachable content | 4 | **3** (N1) | 4 | 4 |
| 48dp targets | 5 | 5 | 5 | 5 |

Why the other B scores are below the original:
- **Hierarchy and spacing 4:** each Details control still adds a 48dp row, about 230px per row in `clear-light-en-phone`, compared with the original's compact rows.
- **ru wide200:** the card tops are misaligned.

## 5. Findings

### Blocking

**N1 – B: opening Details removes privacy caveats the collapsed state shows (new in cycle 2).**
- **Where:** `SettingsActivity.java:145-146` hides the short line whenever the full text is shown. The full texts (`strings.xml:276-281`, `:493-495`) do not contain the short lines' unique statements:
  - JS: "Tor and I2P viewers still ask before scripts run."
  - Safe Browsing: "Its lookup route is not verified."
- **Contrast:** Zorro appends `settings_js_ask_first` (`:56-57`); Clear has no such append.
- **Seen in:** `details/clear-light-en-font200-full`, where Safe Browsing expanded shows only the Google description.
- **Rules broken:**
  - The original B shows `st_sb_d` and `st_js_d` as row content.
  - SPEC U-3.7 requires complete localized warnings in both skins.
  - P-049 leaves the Safe Browsing lookup route unattributed, so this caveat is a truthfulness statement.
- **Consequence:** a user who asks for *more* detail sees *less* caveat. The test `clearDetailsExpand…` (`ActualSettingsHostTest.java:279`) asserts this removal as correct.
- **Fix:** keep the short line visible above the full text, or append the short caveat to the full text in Clear, as Zorro already does for JS. Then assert that the expanded state contains both caveats in all four locales.
- **Evidence type:** source-derived and confirmed in an executed host render.

**N2 – B: the selected Design/Theme segment is shown by fill colour only (missed in review 1).**
- **Where:** all five B segments use plain `B.Btn.Segment` (`settings_activity.xml:132-133`, `:145-147`, and the matching w600 lines). The existing `B.Btn.Segment.On` style (`b_styles.xml:222-229`: check icon, medium weight, primary stroke) is never applied to the checked button.
- **Original rule:** `Btn.Segment.On` marks the selected segment with "✓ System", a primary outline and medium weight (B tablet-light r6).
- **Seen in:** `clear-light-en-wide` and `clear-light-es-wide`, where the selected "Clear cards"/"Tarjetas claras" differs only by a pale lavender fill.
- **Consequence:**
  - A design feature is omitted.
  - Selection is shown by colour alone, against the screen's own "never colour alone" rule (`SettingsActivity.java:343`). Its light-mode contrast is low.
  - Accessibility checked-state metadata is still provided by MaterialButton.
- **Fix:** on check/uncheck, apply the On treatment to the checked segment (check icon, medium weight, primary stroke, container tint), for example via a checked-state selector or in the checked listener. Assert the icon and stroke on the checked button.

**N3 – E: after a refused appearance save, no skin is shown as selected.**
- **Seen in:** `appearance-failed/zorro-dark-en-font200-full` and `zorro-light-en-compact320x480-font200-full`.
  - After clicking Clear and the save failing, neither "Clear cards" nor "Zorro" shows the ✓ or fill.
  - Theme still shows ✓Night or ✓Paper.
  - The status says "The previous choice is kept."
- **Contrast:**
  - The B equivalent (`clear-dark-en-compact-full`) correctly re-shows Clear.
  - The main-matrix E render (`zorro-dark-en-phone-full`) shows ✓Zorro.
- **Rule broken:** SPEC U-3.3 retains the previous selection with truthful feedback, and the state must be truthful.
- **Likely cause (unverified):** `renderAppearance` calls `skinChoices.check(...)` re-entrantly from inside the group's own checked callback (`:272-275` → `saveAppearance` → `renderAppearance(false)` at `:313`). This can desync the group's checked id from the button's visual state, so the later `check(zorro)` at `:331` is a no-op.
- **Test gap:** `appearanceFailureStatusIsShownAndSwitchesStayAvailable` (`:380-393`) never asserts which skin button is checked.
- **Fix:**
  - Avoid re-entrant `check()` inside the listener; post the re-render, or clear the group and check again explicitly.
  - Add assertions for `isChecked()` of the previous skin, and only that skin, after failure, in both skins.
- **Evidence type:** executed host render; root cause not reproduced.

### Non-blocking

1. **B ru wide200:** the left heading "Конфиденциальность и / сеть" wraps, so the card tops differ by about one line (`clear-light-ru-wide-font200`). There is no original wide-font200 to compare against, so this is N/A rather than a score drop. Options: give the right heading a matching minimum line count, or top-align the cards.
2. **B wide layout:** it uses one shared ScrollView and keeps a Back button. The original uses two independent column scrolls and has no Back in wide. App Back behaviour justifies keeping Back; this is acceptable.
3. **B Limits box:** the "Limits:" lead-in and the original's separate short line are replaced by the single complete U-2 wording. That is acceptable, because the content is complete and shown once.
4. **Large-text hyphenation:** at compact 200% it produces cuts like "Использо-вать" in titles. These are legal hyphenation points, not clipping; acceptable.

**Coverage I did not open:** E cs/es renders, B dark phone, and the unreadable, capture-failed and names-count images. These rest on test assertions only.

The original score columns are unchanged from review 1. PASS needs N1–N3 fixed, with assertions for each.