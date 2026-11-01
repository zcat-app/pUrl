# About: cycle 3 independent review (Opus 5.5, medium effort, read-only, host only)

## 1. Verdict: **REWORK**: TARGET NOT MET

Everything fixed in About itself holds up. R1, R2, R3 and R4 are resolved, and B1–B3 remain fixed across the apps, credits and notices dialogs in both skins.

The shared AppearanceActivity candidate (`d687d3e1…`), which About now carries, adds one new blocking regression:

- **N-1:** in Clear at the ordinary wide size (100% text), the rail's five items are no longer centred in the 96dp rail. They are pushed toward the left edge, off the logo's axis.
- The current images show it, and the pre-composition render of the same cell does not, so the shared composition caused it.
- Clear's structure and spacing scores are therefore below the fixed original (5) on the wide profile. PASS is not possible.

This is cycle 3 of 3: root must ask the human whether to park or extend before any cycle 4.

**Host limits:** Robolectric renders and assertions only. Nothing here tests a device, emulator, TalkBack speech, IME, insets, real fonts, Custom Tabs/Tor, FLAG_SECURE on a real device, process death or jank.

## 2. What I inspected

**Sources (read in full):**
- Current `AboutActivity.java` (1–460) and the original read-only `app/src/.../AboutActivity.java` (1–67).
- `AppearanceActivity.java` at the candidate hash: `bindCommands`, `holdNavigationSelection`, `scrollShortRails`, `adaptDestinations`, `iconOnly`, `stackSegmentsWhenTheyDoNotFit`.
- Layouts: `about_activity`, `e_about_activity`, `b_part_rail_settings`, `about_credits_dialog`, `about_/e_about_notices_dialog`, `about_/e_about_notice_row`, `e_about_notice_empty`.
- Strings: `values/about_strings.xml`, plus the cs/es/ru notice strings.

**Tests:** `ActualAboutHostTest.java` 140–951. That covers the matrix and layout settling, assertWindow, the pixel-based icon check, the independent merged-asset notice oracle, notice state and actions, contrast, the 9th rail-tap test and recreation.

**Root evidence (not re-run by me):**
- 23 changed/new app source files covered by hashes; nothing deleted.
- SPEC unchanged.
- `xml-final`: 9 methods, 0 failures/errors/skips.
- test-final and assemble/lint logs: BUILD SUCCESSFUL.
- `ABOUT-NOTICES bundledAssets=47 licenceTexts=22` is the implementer's log line. I did not open that log.

**Implementer-only claims:**
- The R2 diagnosis that the dialog's layout direction was unresolved on the host.
- The failing before-runs.
- The "before" result for the 9th test: it stopped at its first assertion and never reached the tap checks, as the handoff says honestly.

**Images opened:**

| Cell | Clear | Zorro |
|---|---|---|
| Original round 6 | `option-b/round-6/about__tablet-light` | `option-e/round-6-light/about__phone-light` |
| Current phone | — | `actual-about-renders/zorro-light-en-phone` (matches the original) |
| Current wide 100% | `clear-light-en-wide`, `clear-dark-cs-wide` (**N-1**) | — |
| Pre-composition wide (older source, comparison only) | `.scratch/P-054-about/cycle3/renders/.../clear-light-en-wide` (items centred) | — |
| Wide 200% | `clear-light-en-wide-font200`, `clear-light-ru-wide-font200` (about 3dp off centre) | — |
| Credits dialog | `clear-light-en-phone-credits` (icon beside label), `clear-dark-ru-wide-font200-credits` (icon, two-line label), `clear-light-cs-compact320x480-font200-credits` (icon, whole words) | N/A: credits are inline in Zorro |
| Compact 320×480 @200% | — | `zorro-dark-ru-compact320x480-font200` (mascot, spot, whole words) |
| Notices dialog | — | `zorro-dark-ru-compact…-notices`, a downscaled 16742px sheet: proves order only (I2P rows, chevrons, Close) |

**Gaps:**
- Not opened this cycle: phone@200% renders, es main screen, Clear notices crops, apps dialog renders, Zorro wide.
- The original columns were fixed in cycle 1 and stay fixed.
- These gaps do not change the verdict, which N-1 decides.

## 3. Preservation map and findings

**Original app features, all preserved:**
- Back through the dispatcher.
- Twitter, Website and the six apps open through `visitLink` (Direct and fixed-Tor intents tested). The six apps keep their original row ids, distinct mipmap logos and full descriptions.
- E-mail chooser unchanged: `plain/text`, the constant address, subject `pURL`. The zero-width space is display-only.
- Explicit intent to UserGuide; `initChromeTabs` unchanged.
- No new permission, network access or storage. Notices are read-only local assets, capped at 256 KiB.

**Design features, preserved:**
- Clear: logo mark, version pill, summary, tonal guide button, contact card, more-apps and credits rows.
- Zorro: calm mascot with its yellow spot, Small credits text, 18dp header and 14dp panel gaps, inline notices entry.

**Prior findings:**

| Finding | Status | Evidence |
|---|---|---|
| R1 I2P/Bouncy Castle licences | **Resolved** | `NOTICE_SOURCES` `:58-59` adds exactly the two `LICENSE-*` files; `STATUS.md` and the inventory are excluded. The intro in all four locales says "selected… not exhaustive". The oracle (`:704-747`) walks every merged asset with an independent rule, requires 5 literal paths and byte-compares against the source folders. I don't infer full legal compliance, and showing existing public notices raises no SPEC conflict. |
| R2 credits icon | **Resolved** | Explicit decor direction at `:424`. Pixel-difference icon assertion `:338-360`. Icon is visibly drawn in en phone, ru wide200 and cs compact. |
| R3 expand state | **Resolved** | Chevron rotation, `setStateDescription`, a single EXPAND/COLLAPSE action with localized labels, and one owner (`toggleNotice` `:319`). Test `:750-769`. Real speech is not verified. |
| R4 dark Zorro empty list | **Resolved** | `e_about_notice_empty` (BodySoft, 48dp). Contrast ≥4.5 against the painted panel in 2 skins × 2 modes × 4 locales. |
| R5 UI-thread read | Recorded and unchanged: bounded local read; jank not measured | — |
| R6/R7 re-wrap and hyphenation | Recorded: licence text kept verbatim and unhyphenated | — |
| R8 counts | Resolved as derived counts (22 of 47); not independently re-counted by me | — |
| B1–B3 | **Still resolved** | Mascot/spot render, six distinct logos asserted, ru guide button whole |

**Legal-body oracle (root's process note):** the "nonzero box" check (`:787`) applies only to the short empty/unreadable state text. For the actual licence text:
- Each cell renders one opened notice (go-runtime/LICENSE, or libjpeg-turbo for en phone) through `assertWindow`, which checks the full layout height is not clipped, there is no ellipsis, every glyph is real and the text lies inside the full window.
- Every row's text is byte-equal to the bundled file.
- That is enough for this scope. Layout reachability is only rendered for one notice per cell, which I note as a residual risk.

**Shared navigation (9th test, `:533-576`):**
- It performs real `performClick` on all five items in wide/wide200 × en/cs/es/ru, plus dark en/ru.
- After each tap it checks the exact owner class, REORDER_TO_FRONT, exactly one start, then resume, stop/restart and recreate, with only Settings checked, selected and accessibly selected, and nothing replayed.
- Source agrees: About's Settings listener (`:181-186`) replaces the shared one, keeps REORDER_TO_FRONT, and `onResume → holdNavigationSelection` re-asserts Settings.
- Screens with no selected destination keep calling `clearCheck` (`:209`).
- **Gap:** no test checks rail geometry. That is how N-1 got through.

**New regression:** N-1 (below).

## 4. Scores (original columns fixed at 5 since cycle 1)

| Dimension | Clear orig | Clear cur | Zorro orig | Zorro cur |
|---|---|---|---|---|
| Structure/hierarchy | 5 | **4** (N-1 wide rail) | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | **4** (N-1) | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons/illustration | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 |
| Complete visible/reachable content | 5 | 5 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |

Zorro meets its target on host. Clear is let down only by the wide profile.

## 5. Findings

### Blocking

**N-1: the shared candidate shrinks the Clear rail's item column and pushes it off the logo's axis.**

*Source chain:*
1. `AppearanceActivity.java:311` takes `rail = group.getParent()`. For About, that parent is the ScrollView already declared in `b_part_rail_settings.xml:23-28`, whose width is `match_parent` (-1). `scrollShortRails` doesn't re-wrap it, because the RadioGroup's parent is not a LinearLayout.
2. `:316` tests `railWidth > -1`, which is always true. So `:317` gives the ScrollView a fixed width of widest label + 8dp padding + 2dp.
3. The ScrollView then sits start-aligned inside the 96dp column (`b_part_rail_settings.xml:9`).
4. About's `widenRailForLargeText` (`AboutActivity.java:189-201`) only widens the column when needed. At 100% text it changes nothing, so the full offset remains; at 200% the gap mostly closes.

*Images (executed host renders):*
- `clear-light-en-wide.png`:
  - The logo is centred at about 96px (48dp).
  - The item labels and the Settings pill are centred at about 60px.
  - The pill starts about 2.5dp from the rail's left edge and leaves about 37dp empty on its right.
- `clear-dark-cs-wide.png`: the same shift (item centre about 70px).
- At 200% text the offset is about 3dp (`en`/`ru-wide-font200`).
- The pre-composition render of the same cell has every item centred at 96px.

*Rule and consequence:* the original B tablet frame centres every rail item under the logo. The ordinary wide/tablet About now shows a lopsided rail with off-centre selection pills. This is a visible design regression from the shared code, not a functional loss: targets stay ≥48dp, names are kept, and navigation works.

*Suggested fix for Sonnet / the Home owner (shared file, so root has to recompose it, not fork it inside About):*
- In `adaptDestinations`, find the rail as the nearest fixed-width vertical column, skipping a ScrollView parent.
- Only widen a positive fixed width, and never narrow it.
- Add a host assertion: each rail item's horizontal centre equals the logo/column centre within 1dp, and the item column fills the rail, for wide and wide200 × 4 locales × both modes.

### Non-blocking

- **N-2:** `about_notices_none` ("No notice files are bundled in this build") claims more than the new "selected" scope supports. Something like "None of the selected notice files is available in this build" would match the intro.
- **N-3:** About's replacement Settings listener (`:184`) skips the shared `holdNavigationSelection` call. That is harmless today, because Settings is already checked and `onResume` re-holds it, but it differs from the shared contract.
- **R5/R6/R7** carried over as recorded limits.

### Unverified risks (host scope)
- Real TalkBack announcement of the expanded/collapsed state and actions.
- That the explicit dialog layout direction matches device behaviour.
- Jank from the 256 KiB read on the UI thread.
- Rendering of the notice texts that were never opened in a render.
- Device fonts and insets, Custom Tabs/Tor, process death.

**Evidence classes:**
- **Host renders:** N-1 and the R2 icon.
- **Source-derived:** N-1's mechanism, R1, R3, routes and lifecycle.
- **Root-checked:** hashes, 9/9 XML, build/lint.

**Verdict: REWORK, TARGET NOT MET (N-1).** This is the cycle cap, so root must ask the human whether to park or extend. Other Activities are unaffected, apart from any that include `b_part_rail_settings` with this candidate, which root should check separately.