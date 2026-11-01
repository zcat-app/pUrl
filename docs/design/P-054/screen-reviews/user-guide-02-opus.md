# User Guide: cycle 2 independent review (Opus 5.5, medium, host only)

## 1. Verdict: **PASS**, TARGET MET for the stated host scope

This review covers the whole `UserGuideActivity` and all its connected UI, in both B Clear and E Zorro. All four cycle-1 blocking findings (B-1 to B-4) are fixed in the source and visible in the renders I opened. No required app or design feature is missing, and no comparable dimension scores below its fixed original.

**Host limits.** Everything here comes from source reading, Robolectric graphics renders and the saved test and build artifacts. None of the following is established: a real device, TalkBack, IME, system insets, real fonts, a real rotation or first-layout restore, process death, or skin switching while the guide is open. The recreation test fixes the display and layout at 420dp, so it is not device proof. This verdict does not approve runtime, the final Astra review or Git integration.

## 2. What I inspected

**Root evidence (stated by root; I did not re-verify it):**
- All 33 guarded inputs match their final hashes.
- All 26 changed or new `app/src` inputs are covered, and no source was deleted.
- SPEC hash is unchanged at `7ec1abf4…c964`.
- The CLI exited 0, and the saved XML holds 9 unique methods.

**Artifacts I checked myself:**
- `xml-final-pass.xml:2`: tests=9, failures=0, errors=0, skipped=0.
- `logs/test-final.log:83` and `logs/assemble-lint.log:141`: both end in BUILD SUCCESSFUL.

**Sources I read in full:**
- `UserGuideActivity.java` (current and original `/app/src`).
- `guide_activity.xml`, `e_guide_activity.xml`, `b_part_rail_settings.xml`.
- B layouts: `guide_page_{clean,routes,library}.xml`, `guide_{trigger,adjust,dictionary}.xml`.
- E layouts: `e_guide_page_{clean,live}.xml`, `e_guide_adjust.xml`, `e_guide_dots.xml`. For `e_guide_page_routes`, `e_guide_page_saving`, `e_guide_trigger` and `e_guide_dictionary` I grepped only the includes, headings, mascots and notes.
- `values/guide_strings.xml`, plus the new keys in cs/es/ru.
- Legacy strings `strings.xml:108-224` and `cleaning_direct_output_warning` (`strings.xml:635`).
- The `AppearanceActivity` shared binder and `setContentView` (`:91-178`).
- All five entry points: `MainActivity:33-34`, `SettingsActivity:61`, `AboutActivity:50-52`, `PurlActivity:420,568`, and manifest lines 87-90.
- Original `guide_trigger.xml`.
- Cycle-1 snapshots `before/guide_adjust.xml` and `before/guide_page_clean.xml`.
- `ActualUserGuideHostTest.java:440-639`: pager, recreation, clamp, headings, Done icon, hyphenation and rail tests.

**Dialogs and menus:** there are none. The Activity inflates only its shell, its pages and their includes, so "every connected dialog/menu" is empty and not a gap.

**Images I opened:**

| Skin / case | Original | Current |
|---|---|---|
| B phone, light, page 1 | `b/round-6/guide__phone-light` | `clear-light-en-phone-page1` |
| B phone, 200%, page 1 | `b/round-6/guide__phone-font200-light` | `clear-light-en-font200-page1` |
| B wide | `b/round-6/guide__tablet-light` | `clear-light-en-wide-page3` |
| B page 3 (Library + Live) | none (B drew only one frame) | `clear-light-en-phone-page3` |
| B es compact 320×480 @200%, pages 2 and 3, dark and light (readable) | none | `clear-dark-es-…-page2`, `clear-light-es-…-page3` |
| B ru wide @200%, page 3, dark | none | `clear-dark-ru-wide-font200-page3` |
| B legacy section with captions (shows order only) | — | `clear-light-en-phone-page1-full` |
| E page 4, light | `e/round-6-light/guide_4__phone-light` | `zorro-light-en-phone-page4` |
| E es compact @200%, page 4 | none | `zorro-light-es-compact320x480-font200-page4` |
| E cs compact @200%, page 2 | none | `zorro-light-cs-compact320x480-font200-page2` |
| E ru compact @200%, page 1, dark | none | `zorro-dark-ru-compact320x480-font200-page1` |
| E legacy section (shows order only) | — | `zorro-dark-en-phone-page1-full` |

**Named gaps.** None of these prevents acceptance for this scope, because the matrix test asserts these cells and the cells I opened show no defect class that would be specific to them:
- I didn't open E pages 1–3 at phone size against their originals in this cycle. Cycle 1 compared pages 1 and 2 at 200% and the wide page 3.
- I didn't open E wide.
- I didn't open cs Clear at readable size in this cycle (the implementer did).
- I didn't open any 200% wide images other than ru.
- The legacy screenshot section is checked for order only (downscaled full-page images), not glyph fidelity.

**Implementer-only claims:** translation quality, the counts in `manifest-vs-baseline.txt`, and the four failing "before" runs.

## 3. Preservation map and prior findings

| Feature | Status |
|---|---|
| Five explicit entry Intents; `exported`, `configChanges=uiMode`; locale base context; screen-capture attach | ✔ unchanged |
| Back arrow → back dispatcher; Done → the same dispatcher (`:102-104`) | ✔ |
| Paging bounds, Back hidden on page 1, scroll reset on page change (`:119,128,176`) | ✔ |
| Original order How-To → Adjustments → Dictionary (`guide_trigger` = How-To, as in the original) | ✔ page 1 then page 2 |
| All 7 screenshots, each group captioned "earlier version" | ✔ (seen in both full-page images) |
| 13 legacy title headings, both skins | ✔ (counted in the source; asserted at test `:566-605`) |
| B: 3 pages and 3 dots, Library + Live on page 3, all eight E3 and E4 statements | ✔ (`guide_page_library.xml`; render page 3) |
| E: 4 pages, mascots, numbered panels, "Step n of 4" names, dots after the panels | ✔ |
| No new authority: no preference writes, network, clipboard or started Intent; the saved page is view state only and clamped (`:81`) | ✔ |
| Rail: shared binder for the four destinations; Settings uses `REORDER_TO_FRONT` | ✔ |

**Prior findings:**

| Finding | Status | Evidence |
|---|---|---|
| B-1 | resolved | `:60-61,79`; `guide_activity.xml:25-29`; Clear shows "Page 3 of 3" in the images |
| B-2 | resolved | `guide_strings.xml:21`; the "all traffic" claim is gone in all 4 locales |
| B-3 | resolved | 13 `accessibilityHeading` attributes in B |
| B-4 | resolved | new current-vocabulary strings (`:76-78`), legacy note and captions. The direct-edit warning is real (`strings.xml:635`) and Kept/Dropped are real (`cleaning_strings`) |
| N-1 | resolved | Previous / Предыдущая / Anterior visible in the images |
| N-2 | resolved | leading check on Zorro Done (`:140`); matches the original page-4 frame |
| N-3 | accepted | widening stays scoped to this Activity; the ru wide render is whole |
| N-4 | resolved | `guide_dict_tor_note` added |
| N-5 | resolved | hyphenation is conditional (`:260-274`); no forced splits in the ru/cs/es renders |
| R-1 | resolved for host | page and offset are restored together; test `:501-538` |
| R-2 | decided, acceptable | screenshots stay decorative, with visible captions |
| R-3 | decided | one live region carries the position; the dots are hidden from accessibility |

**New regressions:** none found.

## 4. Scores (original column fixed from cycle 1, all 5)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 |
| Complete, truthful, reachable content | 5 | 5 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |
| A11y semantics | 5 | 5 | 5 | 5 |

Some cells have no original frame to compare against (B pages 2–3, Done, and every locale/compact cell). For those I scored against the DESIGN rules and the B row vocabulary instead.

## 5. Findings

**Blocking:** none.

**Nonblocking** (all source-derived; none reproduced on a device):
- **NB-1:** `guide_adjustment_tor_description` says "(Direct or Tor)", but page 2 says "Direct, Tor or I2P". That's incomplete rather than false. Suggest "Direct, Tor or I2P" in all 4 locales.
- **NB-2:** If the skin changes while the guide is open and the Activity is recreated, the saved scroll offset is applied to a different page set: Zorro page 4 is clamped to Clear page 3 and gets the old offset. This affects position only and grants no authority. An option is to save the skin together with the page and drop the offset when they don't match.
- **NB-3:** The header uses the legacy `purl_guide` string "User Guide"; the B original shows "User guide". This is cosmetic, and the string already shipped.
- **NB-4:** At compact 320×480 and 200%, the wrapped header and stacked dock in Clear leave about 40% of the height for content (`clear-light-es-…-page3`). Everything stays reachable by scrolling, but consider a single-line title at that size.
- **NB-5:** The legacy note ends "The steps still apply", while the screenshots show the old UI. The captions qualify this, so it's acceptable.

**Unverified risks:**
- `setHyphenationFrequency` runs inside `onLayoutChange` (`:271-272`). It may cost one extra layout pass or frame on a device.
- The restore only applies in the device's own first layout, which the host test doesn't exercise.
- How TalkBack actually announces the hidden dots and the live region is unverified.
- The shared rail's selected Settings item gets no "selected" state description (shared component, outside this scope).