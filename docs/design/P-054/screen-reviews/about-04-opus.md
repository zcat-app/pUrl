# About: cycle 4 of 4 independent review (Opus 5.5, medium effort, read-only, host only)

## 1. Verdict: **PASS for the host scope**: TARGET MET (host-only)

- **N-1 is resolved:** the Clear wide rail items are back on the logo's axis.
- **N-2 is resolved:** the empty-notices wording now claims only the "selected" files, in all four locales.
- Every earlier fix still holds: R1–R4 and B1–B3.
- I found no new regression and no missing app or design feature in About or any connected UI. Both skins are at their fixed original columns in every dimension.

**Host limits:**
- Robolectric renders and assertions only. Nothing here tests a device, emulator, TalkBack speech, IME, insets, real fonts, Custom Tabs/Tor, FLAG_SECURE on a real device, process death or jank.
- This is not runtime, final Astra or Git-integration approval.
- The shared `AppearanceActivity` change (`97812a64…`) also affects other screens that use the rail, notably Settings, which includes the same `b_part_rail_settings`. Root must still run those screens' own tests on this candidate. That is outside this About verdict, and I found no About-side defect in it.

## 2. What I inspected

**Sources, read in full:**
- Current `AboutActivity.java` (1–460).
- The original read-only `app/src/.../AboutActivity.java` (1–67).
- `AppearanceActivity.java:130–390`: `bindCommands`, `holdNavigationSelection`, `scrollShortRails`, `adaptDestinations`, the new `railColumn`, `isSelectedItem`.
- `b_part_rail_settings.xml`.
- The list of About layouts: 13 files covering the main screen, apps, credits, notices, notice row and notice empty state, in both B and E variants.
- `about_notices_none` and `about_notices_intro` in all four locales.
- `cycle4.patch`.
- Which layouts include the rail parts.

**Tests:**
- `ActualAboutHostTest.java:360–733` (matrix hook, `assertRailAxis`, `RailFixture`, the shared-shape test, the 9th rail-tap test, command intents).
- The patch hunk for `EMPTY_NOTICES` at `:1027–1043`.

**Root evidence, checked by me but not recomputed:**
- `about-04-root-evidence-check.json`: 23 guards match the 23-file delta, nothing deleted, SPEC `7ec1abf4…` unchanged, candidate `97812a64…`.
- `xml-final`: 10 tests, 0 failures/errors/skips. I read the testsuite and testcase lines myself.
- I did not open the test-run-c or assemble/lint logs; root records them as BUILD SUCCESSFUL.

**Implementer-only claims:**
- The 16 Clear wide images are byte-identical to the pre-composition renders.
- The before-run failed with 121 vs 192.
- The line `ABOUT-NOTICES 47/22`.
- The `app/build` phone, E and dialog renders come from run c. I cannot read timestamps with my tools. The cycle-4 code delta only touches wide-only rail sizing and the empty-notice string, so those paths are logically unaffected.

**Images opened:**

| Cell | Clear (B) | Zorro (E) |
|---|---|---|
| Original | `option-b/round-6/about__tablet-light` | `option-e/round-6-light/about__phone-font200-light` |
| Wide, en light | cycle4 `clear-light-en-wide`: logo, 5 items and pill centred at about 96px | — |
| Wide, cs dark | cycle4 `clear-dark-cs-wide`: centred, whole labels (Navštívit, Knihovna, Nastavení) | — |
| Wide 200%, ru light | cycle4 `clear-light-ru-wide-font200`: rail widened, every label whole and centred, pill under the logo | `zorro-light-ru-wide-font200`: mascot, spot, whole words |
| Wide 200%, es dark | cycle4 `clear-dark-es-wide-font200`: centred, whole labels | — |
| Phone 200% | — | `zorro-light-ru-font200`: matches the original's structure; tagline wraps whole |
| Compact 320×480 @200% | `clear-light-ru-compact…`: whole words | `zorro-dark-es-compact…`: mascot, spot, whole words |
| Apps dialog | `clear-dark-ru-compact…-apps`: downscaled 9374px sheet, proves order only (six logos, Close) | — |
| Credits dialog | `clear-light-es-compact…-credits`: readable; icon above a two-line whole label, Close present | N/A: credits are inline in Zorro |
| Notices dialog | `clear-light-cs-compact…-notices`: downscaled 16061px sheet, proves order only (intro, rows, I2P LICENSE rows, Close) | — |

**Gaps:**
- I did not open: the Zorro notices or apps renders, the Clear phone-411 100% render this cycle, or the empty-state render.
- My view of licence text is order-level only. I don't claim glyph fidelity for the downscaled sheets.
- These gaps do not block acceptance. The cycle-4 delta leaves those paths untouched. They were opened and accepted in cycle 3, and the passing matrix asserts them (whole-window, no ellipsis, real glyphs, 48dp, contrast).

## 3. Preservation map and findings

**Original app features, all preserved** (`AboutActivity.java` hash `e7dd251d…` is unchanged since cycle 3):
- Back goes through the dispatcher.
- Twitter, Website and the six apps open through `visitLink`. The six apps keep their original row ids and URLs, distinct mipmap logos and descriptions (`:67–74`, `:226–250`).
- E-mail `ACTION_SEND`: `plain/text`, the constant address, subject `pURL`, empty text, chooser (`:99–106`).
- Explicit intent to UserGuide; `initChromeTabs` is unchanged.
- No new permission, network access or storage. Notices are read-only bounded assets.
- The dialog survives recreation through `STATE_DIALOG`, and cancellation is owner-checked (`:428–431`).

**Design features, all preserved:**
- Clear: logo mark, version pill, summary, tonal guide button, contact card, more-apps and credits rows, and a 96dp rail with Settings selected.
- Zorro: calm mascot with its yellow spot, Small tagline and credits, 18dp header and 14dp panel gaps, inline notices.

**Prior findings:**

| Finding | Status | Evidence |
|---|---|---|
| **N-1** wide rail off-axis | **Resolved** | See the analysis below this table. |
| **N-2** empty-notices overclaim | **Resolved** | All four locales now say "selected… available" (`values*/about_strings.xml`). This matches the intro's "selected… not exhaustive". The test checks the exact literals in all four locales × 2 skins × 2 modes; the source and bound are unchanged. |
| N-3 About's own Settings listener | Unchanged, nonblocking | `AboutActivity.java:181–186` skips `holdNavigationSelection`. `onResume` re-holds the selection, and the 9th test covers tap, return and recreate. |
| R1 I2P/Bouncy Castle licences | Still resolved | `NOTICE_SOURCES:58–59`; I2P LICENSE rows are visible in the cs notices sheet. |
| R2 credits icon | Still resolved | The icon is drawn in the es compact credits render. |
| R3 expand/collapse state and actions | Still resolved | `:285–337`, one owner (`toggleNotice`). |
| R4 dark Zorro empty list | Still resolved | The empty-state contrast test still runs. |
| R5 UI-thread read, R6/R7 re-wrap and hyphenation | Recorded limits | Bounded 256 KiB local read; licence text verbatim and unhyphenated (`:283–284`). |
| B1–B3 | Still resolved | Mascot and spot render; six logos; guide button labels whole. |

**N-1, how the fix works (source):**
- `railColumn` (`AppearanceActivity.java:373–380`) starts at `group.getParent()`, so the RadioGroup itself, which is a vertical LinearLayout, is never chosen.
- It returns the first vertical LinearLayout whose layout params give a positive fixed width.
- It skips only FrameLayout ancestors, which includes ScrollView, and returns null at any other parent.
- The condition `:316`, `railWidth > positive width`, can therefore only widen the column. A `match_parent` or `wrap_content` view is never pinned.
- For About, the chain is RadioGroup → `match_parent` ScrollView → the 96dp column (`b_part_rail_settings.xml:9,23`). The ScrollView keeps -1 and fills the rail.
- Ordering still holds: `bindCommands → adaptDestinations` runs before `scrollShortRails` (`:146–147`), so the direct layouts are decided on their original parent. About's own `widenRailForLargeText` (`:189–201`) only widens, and its depth-3 walk reaches the same column.

**N-1, how it is tested and shown:**
- `assertRailAxis` (`:617–657`) checks that the rail is ≥96dp, holds the widest whole label and stays within About's bound at 100% text.
- It checks that every wrapper fills the rail, starts at its edge and keeps a declared width ≤0.
- It checks that the logo, each item box, each drawn label line and each painted icon or pill share the centre within 1dp, and that targets are ≥48dp and named.
- This runs across About's full wide and wide-200% matrix: 4 locales × 2 modes.
- The shared-fixture test (`:689–733`) covers both real rail shapes. Its synthetic cases are: `wrap_content` stays -2, a 400dp column is not narrowed, a 40dp column widens, and the ScrollView stays -1.
- The images I opened agree.

**Selection and state ownership:**
- Clear rail items are not saved (`setSaveEnabled(false)`, `:172,180`).
- `holdNavigationSelection` calls `clearCheck` when no destination is selected (`:209`) and is untouched by the patch, so screens with no selected destination stay without one.
- The guard is limited to destination ids (`isDestination`) and touches no unrelated radio, switch or input state.

**New regressions:** none found.

## 4. Scores (original columns fixed at 5 since cycle 1)

| Dimension | Clear orig | Clear cur | Zorro orig | Zorro cur |
|---|---|---|---|---|
| Structure/hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons/illustration | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 |
| Complete visible/reachable content | 5 | 5 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |

- Clear wide and wide-200% now match the original tablet frame: items centred under the logo. The host canvas is 1800×1200 against the original's 1920×1200, so this comparison is visual.
- The ordinary-text rail widens for ru, a little over 96dp. That is About's existing rule to keep labels whole, not a loss of design.

## 5. Findings

**Blocking:** none.

**Non-blocking:**
- **N-3** (source: `AboutActivity.java:184`): About's replacement Settings listener differs from the shared contract, which calls `holdNavigationSelection` on tap. It has no observable effect: the selection is already Settings, and the 9th test passes. Optional fix for Sonnet: call through to the shared hold, or document why it isn't needed.
- **R5–R7:** recorded limits, unchanged.
- **Test-side note:** `railColumnOf` in the test (`:585–593`) finds the column by "contains an ImageView" rather than reusing the production rule. That is acceptable as an independent oracle; no change needed.

**Unverified risks (host scope):**
- The new `railColumn` is shared. Settings, which uses the same ScrollView shape, and Home, Saved, Visit and Library, which use the direct shape, are only covered here through `RailFixture`. Root must run their own suites on `97812a64…` before integration.
- A future rail inside a MaterialCardView or another FrameLayout would be skipped up to an outer fixed column. That is a hypothetical risk, not a current one.
- Real TalkBack announcement of the notice state and actions.
- Device fonts and insets, Custom Tabs/Tor, process death, jank from the UI-thread read.
- Licence bodies I saw only as downscaled sheets.

**Evidence classes:**
- **Executed host renders I opened:** the N-1 resolution, the Zorro and compact cells, the credits dialog.
- **Source-derived:** the `railColumn` contract, N-2 strings, routes, lifecycle and ownership.
- **Root-checked:** hashes, 10/10 XML, build/lint.
- **Implementer-only:** byte-identical restoration, failing before-runs, freshness of the `app/build` renders.

**Verdict: PASS (host scope), TARGET MET for About and all connected UI in both skins.** This is not runtime, Astra or Git-integration approval, and integration of the shared candidate still depends on the other rail screens passing their own tests.