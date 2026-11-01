## Settings review, cycle 3 of 3 (final): **PASS**, TARGET MET for the host scope

**What the verdict covers:** SettingsActivity and all of its connected UI, in Clear (B) and Zorro (E).
- **Covered:** host source, test results and renders.
- **Not established:** device, TalkBack speech, IME, insets, process death, real file locks or native behaviour. No runtime, Astra or integration approval follows from this review.

### 1. Verdict
- **PASS.** N1, N2 and N3 are each fixed. I checked the source, read the passing tests' assertions, and looked at the renders myself.
- The remaining B score gaps (hierarchy and spacing, previously 4) are closed by the inline disclosure.
- No comparable dimension is below the fixed original columns.
- No blocking defect and no unapproved product choice. SPEC is unchanged, per the root check.
- One small issue was missed in every earlier cycle: the B Language label has no accessibility heading (section 5). I rate it non-blocking, and it should be fixed before integration.

### 2. What I inspected, and the host limits

**Source I read myself:**
- `SettingsActivity.java`, all of it.
- `layout/settings_activity.xml` and `layout/e_settings_activity.xml`, all of each.
- `layout-w600dp/settings_activity.xml`: the segment, Details, heading and divider lines.
- `color/b_settings_segment_text.xml`.
- The `B.Btn.Segment` and `B.Btn.Segment.On` styles.
- The en/cs/es/ru `settings_design_strings` keys, plus `enable_tor_description`, `enable_javascript_description` and `safe_browsing_description` (en).
- `SettingsCycle3HostTest.java`, all of it.

**Originals and baseline:**
- B `layout/screen_settings.xml`.
- E `screen_settings.xml`: the clickable rows and the headings.
- Pre-reskin `app/src/.../SettingsActivity.java` (all of it) and the legacy layout's headings.

**Test results** (I read the XML headers and test-case lists; root-checked as well):

| Run | Methods | Result |
|---|---|---|
| run6-SettingsCycle3HostTest | 9 | 0 failures, errors or skips |
| run6-Regression | 8 | 0 failures, errors or skips |
| run6-Appearance | 2 | 0 failures, errors or skips |
| run3 / run4 / run5 | 1 / 6 / 5 | 0 failures, errors or skips |
| run7-core-screens | 1 | 0 failures, errors or skips |
| **Total** | **32** | all pass |

- I excluded `prior-failures-run1-superseded`, which has a wrong weight assertion, as the implementer disclosed.
- I also excluded `run7-…FAILED-stale-tile-count` (10 vs 11 tiles).
- `prior-failures-result.xml` shows 5 out of 5 failing against the cycle-2 sources, for the right reasons:
  - The JS caveat is missing.
  - The check icon is missing (twice).
  - Zorro's previous skin is unchecked.
  - Clear-dark's previous mode is unchecked.
- **Not mine:** the assemble/lint logs, hashes and the 37 reused JVM cases are root-checked or implementer-reported. I did not open them.

**Images I opened:**

| | B Clear | E Zorro |
|---|---|---|
| Original | r6 phone-light, r6 tablet-light | r6-light phone-light |
| Current | `clear-light-en-phone-full`; `clear-light-es-wide`; `clear-light-ru-wide-font200`; `clear-dark-cs-compact320x480-font200`; `details/clear-dark-en-font200-full`; `details/clear-light-ru-font200`; `details/clear-light-ru-compact320x480-font200-full` (at 98px wide, too small to read) | `zorro-light-es-phone`; `appearance-failed/zorro-dark-en-font200-full`; `appearance-failed/zorro-light-ru-compact320x480-font200` (viewport only) |

**Coverage I did not open myself:**
- E cs, E wide, B dark phone.
- The unreadable, capture-failed, capture-pending and names-count renders.

These rest on the matrix and state assertions only. There are no dialogs, menus or fragments on this screen.

### 3. Preservation and prior findings

**Compared with the pre-reskin baseline, every capability is intact:**
- The four switches still go through `SharedPreferencesUtils` and are restored in `onResume` (`:231-234`).
- `renderScreenCaptureSetting` is byte-identical to the baseline (`:264-277`).
- Sharing and Names are still explicit Intents (`:66-67`).
- Language still saves, calls `reloadLocale` and finishes (`:418-425`).
- `attachBaseContext` and Back are preserved.
- The names-count observation is unchanged: Watch is held only between `onStart` and `onStop`; cold, active and error all show the neutral text, never 0 (`:186-207`).
- The Sharing summary is still read off the main thread, with a neutral fallback.
- The appearance writer, status text and guards are unchanged.

| Finding | Status | Evidence |
|---|---|---|
| N1 (expanded Details drops caveats) | **Resolved** | `:135-140` appends `settings_js_ask_first` and the new `settings_sb_route_unverified` to the unchanged full texts in both skins. The Tor short text is semantically inside its legacy text. Test asserts both strings in 4 locales × 2 skins × 2 modes. Seen in `details/clear-dark-en-font200-full` ("…Its lookup route is not verified.") and in Zorro es. |
| N2 (B selected segment by colour only) | **Resolved** | XML `:132-133` and `:145-147` (and w600 `:135-150`): check-toggle icon, `b_chip_stroke`, `b_chip_bg`, and a checked-state text selector. Test asserts glyph, primary stroke, container colour, on-container text, weight ≥500 and the a11y checked state. Seen as ✓ plus outline in light, dark and stacked layouts. |
| N3 (no skin shown as selected after a refused save) | **Resolved** | The save is queued out of the checked callback (`:295-310`); `showChoice` verifies the group and every button, then repairs if needed (`:354-360`). Tests cover skin and mode refusal, both skins, en/ru, and check the group id, button, a11y node, unchanged stored value and file length, and no retry. Seen in `zorro-dark-en-font200-full`: ✓Zorro and ✓Night with the failure text. |
| B hierarchy and spacing (extra 48dp row) | **Resolved** | The text block is the control (`:23` etc.: `minHeight` 48, clickable, focusable, ripple). The label is not clickable. The next sibling is the divider. The switch is a separate control and neither toggles the other. Asserted across 5 profiles × 4 locales. |
| ru wide200 card tops | **Resolved** | `:468-475`; seen level in `clear-light-ru-wide-font200` |
| Cycle-1 fixes (B1/B2, mode label-in-name, Details names and recreation, dividers, E dividers) | Still resolved | The Regression class (8 methods) passes |

**New regressions:** none blocking. One non-blocking issue was missed earlier (finding 1 in section 5).

### 4. Scores (1–5). The original columns are fixed from review 1.

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 |
| State presentation | 4 | 5 | 4 | 5 |
| Complete visible / reachable content | 4 | 5 | 4 | 5 |
| 48dp targets | 5 | 5 | 5 | 5 |

- **Comparable profiles:** phone-light, B tablet-light against current wide, and font200. Compact 320×480 and wide200 have no original, so they are N/A for comparison; they are judged only for clipping and completeness.
- **B hierarchy and spacing back to 5:** Details is now a one-line inline link in the text column. Row padding is 8+4dp, which matches the original 12dp rhythm.
- **State and content up to 5:** there are now truthful pending, failed and unreadable states, and full localized access to every caveat.

### 5. Findings

**Blocking:** none.

**Non-blocking:**

1. **The B "Language" label is not a heading (design a11y metadata; source-derived only).**
   - **Where:** `settings_activity.xml:101` (and the matching w600 line) has no `android:accessibilityHeading`. The original B `screen_settings.xml:26` sets it on `st_lang`, as it does on `st_theme`. The current Theme title (`:140`) does have it.
   - **Consequence:** in TalkBack heading navigation, "Language" is skipped between the Appearance section heading and Theme. All content is still reachable and the language rows are correct radio nodes.
   - The legacy app had no headings and E matches its original, so this affects B only. Not tested.
   - **Fix:** add `accessibilityHeading="true"` to the Language title in both B layouts. Optionally add it to the new Design title too, for consistency with Theme.
2. **Unselected B segments reserve the empty 18dp glyph slot.** Labels sit slightly off-centre compared with the original's icon-less segments. This was seen in `clear-light-en-phone-full` and is minor; it was disclosed.
3. **A quick second tap can be dropped (source-derived risk, not reproduced).** Between a tap and its queued save, the buttons are still enabled. If a second tap lands in that window, its posted save is dropped by the `savingAppearance` guard. The final render does show the stored value truthfully, so state stays honest. One option is to disable the controls synchronously in the listener.
4. **The full Tor text overstates scope (legacy, not introduced here).** The legacy `enable_tor_description` says "the traffic of the application" goes through Tor, while the short line says "viewer pages". The unchanged legacy text is required, and Zorro has always shown it. Wording changes are a separate copy decision.
5. **B wide layout:** the shared scroll and the Back button are kept. This is acceptable, as before.

**Evidence type:**
- **Executed host reproduction:** N1–N3 plus the disclosure and wide-alignment behaviour, confirmed by before/after XML and renders.
- **Source-derived only:** finding 1 and the risk in finding 3.
- **Unverified on device:** TalkBack merged-name speech for the disclosure block, the real-device ripple and focus ring, IME, insets, process death and real-provider behaviour.

**TARGET MET** (host scope only). No further cycle is needed. The root should still fix non-blocking finding 1 before integration.