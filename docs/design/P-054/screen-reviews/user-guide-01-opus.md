# User Guide — cycle 1 independent review (Opus 5.5, medium, host-only)

## 1. Verdict: **REWORK** — TARGET NOT MET

The Zorro (E) skin is very close to its original. Clear (B) has a design deviation that was never approved and that a local change can fix. Both skins also have truthfulness and accessibility defects in content this Activity owns. All of this evidence comes from the host. No device, TalkBack, IME, inset, real-font, process-death or provider behaviour is established.

**Blocking issues (summary)**
- **B-1:** Clear shows 4 pages and 4 dots. The Clear DESIGN calls for 3.
- **B-2:** A newly written string repeats the claim that Tor carries "all traffic of the application". The guide's own page 2 and the project's measurements say otherwise.
- **B-3:** None of the 13 Clear "More detail" card titles is an accessibility heading. The Zorro versions are.
- **B-4:** The legacy text describes controls the new skins no longer have: red/green colours, a TOR switch, a top-right edit button. It is presented as current instructions.

## 2. What I inspected

**Root-level evidence (not verified by me)**
- I did not check the manifest hashes against the 23 guarded inputs or check for baseline deletions. I can't run shell commands, so the root has to confirm these.
- I did read `cycle1/changed-files.txt`: it lists 23 entries, all under `app/src`, and has no deletions.
- I found no SPEC clause about the guide (`docs/SPEC.md` only matches the word "guide" at line 5).

**Evidence I inspected myself**
- **Final test XML:** `xml-run11-final-pass.xml` reports tests=5, failures=0, errors=0, skipped=0.
- **Logs:** `logs/test-run11-final.log:83` and `logs/assemble-lint.log:141` both end in BUILD SUCCESSFUL.
- **Excluded runs:** runs 1, 3–8 and assemble/lint #1 failed or were superseded, so I did not count them.
- **Not verified:** whether the implementer's CLI exited 0. I have no artifact for it.

**Sources read in full**
- Current code and layouts:
  - `UserGuideActivity.java`, `guide_activity.xml`, `e_guide_activity.xml`
  - `guide_page_{clean,routes,saving,live}.xml`, `e_guide_page_routes.xml`, `e_guide_dots.xml`
  - `guide_trigger.xml`, `guide_adjust.xml`
  - `values/guide_strings.xml`, the manifest entry, and `ActualUserGuideHostTest.java`
- Unit baseline: `cycle1/before/UserGuideActivity.java` and `guide_activity.xml`.
- Original app (`/app/src`): `UserGuideActivity.java`, `guide_activity.xml`, `guide_trigger.xml`, and the legacy strings.
- Design:
  - B: `DESIGN.md` (whole file) and `tools/screens.py` `screen_guide`.
  - E: `tools/screens3.py` (guide section), the mascot mapping in `ui.py`, and the guide rows of E `DESIGN.md`.

**Images I opened (original ↔ current)**

| Skin / case | Original | Current |
|---|---|---|
| B phone light, page 1 | `b/round-6/guide__phone-light` | `clear-light-en-phone-page1` |
| B wide | `b/round-6/guide__tablet-light` | `clear-light-en-wide-page1` |
| B page 2 | none (B drew one frame) | `clear-light-en-phone-page2` |
| B ru wide@200% | none | `clear-light-ru-wide-font200-page1` |
| B ru compact 320×480@200% | none | `clear-light-ru-compact320x480-font200-page2` |
| B full page (order only) | none | `clear-light-en-phone-page1-full` |
| E page 1 light | `e/round-6-light/guide__phone-light` | `zorro-light-en-phone-page1` |
| E page 4 dark | `e/round-6/guide_4__phone-dark` | `zorro-dark-en-phone-page4` |
| E page 2 @200% | `e/round-6/guide_2__phone-font200-dark` | `zorro-dark-en-font200-page2` |
| E wide page 3 | `e/round-6-light/guide_3__tablet-light` | `zorro-light-en-wide-page3` |
| E cs compact 320×480@200% | none | `zorro-dark-cs-compact320x480-font200-page4` |
| E full page (order only) | none | `zorro-dark-en-phone-page2-full` |

**Coverage gaps (named)**
- I opened no es render and no cs Clear render. The test asserts these, but I have not looked at their glyphs.
- I didn't open B font200 phone images or E phone-dark pages 1–3.
- The full-page images are downscaled, so they show order only, not glyph fidelity.
- The Activity has no dialogs or menus, and I confirmed that from the source. So "every connected dialog/menu" is empty and isn't a gap.
- These gaps don't change the verdict: the blocking findings come from source and design rules, not from those cells.

**Claims from the implementer only (not verified):** the hash-freeze statement, and that the translations are adequate.

## 3. Preservation map

| Feature | Original app / design | Current | Status |
|---|---|---|---|
| Close (back arrow) | `onBackPressed` dispatcher; unnamed `❮` | same command; ImageButton named "Back" | ✔ improved |
| Next / Back paging, bounds, scroll reset | 3 pages; Back hidden on page 1; Next hidden on the last page | same ids and listeners; `pages.length`; Done closes via the same dispatcher (E design has Done; B design shows no last page) | ✔ |
| Legacy How-To (3 ways in), 2+2 screenshots | page 1 | Page 1 "More detail" | ✔ present; screenshots marked decorative (R-2) |
| Adjustments: TOR / Detail / Preview / Share, 3 screenshots | page 2 | Page 1 "More detail" | ⚠ present but stale/untrue (B-2, B-4) |
| Dictionary: Tor / URL / parameters | page 3 | Page 2 "More detail"; "3. URL parameters" now localized | ✔ (the Tor text says "anonymous", see N-4) |
| 7 screenshots | yes | 7, counted by the test | ✔ |
| Locale base context, screen-capture attach | yes | unchanged | ✔ |
| Recreation | `pageIndex=0`, nothing saved (baseline and original) | same; SPEC is silent | ✔ claim verified; see R-1 for the scroll side-effect |
| Launch entries, explicit Intents, `exported`, `configChanges=uiMode` | — | untouched (manifest:87-90) | ✔ |
| No preference / network / clipboard authority | — | none added; the test checks it | ✔ |
| B: header with secondary "Page 1 of 3" | design | "Page n of 4", polite live region | ✖ count (B-1) |
| B: Display heading, intro, Before/After card with struck parameters, 3 tonal icon rows | design | all present, one spoken example description | ✔ |
| B: 3 dots with active pill; dock with divider; full-width Next on page 1; "Previous" on later pages | design | 4 dots; label says "Back", not "Previous" | ✖ (B-1), N-1 |
| B: wide rail with Settings selected | design | present; widened at large text | ✔ (N-3) |
| B: headings on card titles (DESIGN Accessibility) | rule | the 13 legacy card titles are not headings | ✖ (B-3) |
| E: ink header band, "Page n of 4 · name", stripe | design | present, live region | ✔ |
| E: mascots tip→calm, wait→calm, serious, done→cut, with spot background | design | matches | ✔ |
| E: numbered panels, italic heading spoken "Step n of 4: …" | design | present | ✔ |
| E: dots after panels, spoken "Page n of 4" | design | present | ✔ |
| E: dock Back/Next; page 4 Done with **leading** check, name "Close the guide", `maxLines=1` | design | Done check is **trailing**; name "Done, close the guide" | ⚠ N-2 |

**Prior findings:** none. This is cycle 1, and no earlier review report was supplied.

## 4. Scores (1–5; the original column is fixed from this cycle on)

**B Clear** (original = B round-6 phone/tablet page 1 plus DESIGN)

| Dimension | Original | Current |
|---|---|---|
| Structure / hierarchy | 5 | 4 (4 pages vs 3) |
| Components | 5 | 5 |
| Spacing | 5 | 5 |
| Typography | 5 | 4 (forced hyphenation, N-5) |
| Colours | 5 | 5 |
| Icons / illustration | 5 | 5 |
| State presentation (page position / dots) | 5 | 3 (wrong page count and dots) |
| Complete, truthful content | 5 | 3 (stale and false legacy claims) |
| 48dp named targets | 5 | 5 |
| A11y semantics (headings) | 5 | 3 (B-3) |

**E Zorro** (original = E round-6 / round-6-light, 4 pages, phone, 200%, tablet)

| Dimension | Original | Current |
|---|---|---|
| Structure | 5 | 5 |
| Components | 5 | 4 (Done icon side) |
| Spacing | 5 | 5 |
| Typography | 5 | 4 (N-5) |
| Colours | 5 | 5 |
| Mascots / illustration | 5 | 5 |
| State presentation | 5 | 5 |
| Complete, truthful content | 5 | 3 (B-2, B-4) |
| 48dp targets | 5 | 5 |
| A11y semantics | 5 | 5 |

Neither skin meets "no lower dimension".

## 5. Findings

### Blocking

**B-1 — Clear has 4 pages and 4 dots; the B DESIGN requires 3. The claimed implementation constraint is false.**
- **Design:** B `DESIGN.md:173` says "User Guide (3 pages) … pager with dots, 'Previous' and 'Next: the viewer'". `strings.xml:439,451` has "Page 1 of 3". `screens.py:1163-1167` draws 3 dots.
- **Where the content would go:** B's information architecture puts Send live / Receive live in Library (`DESIGN.md:36`). B's Settings row describes the guide as "How cleaning, the viewer and the library work". So a three-topic B (clean / viewer / library + live) keeps the live-sharing content. The original app also had 3 pages.
- **Why the handoff's reason fails:** The handoff says skin-specific page counts would require forking the owner. They don't:
  - `pages` is a per-instance field (`UserGuideActivity.java:55`).
  - All paging logic already uses `pages.length` (`:90,107,113,142`).
  - The dot views are skin-specific XML (`guide_activity.xml:25-30` is the B-only shell).
  - `skinLayout` already picks a layout per skin (`:133`).
- **Current images:** `clear-light-en-phone-page1` shows "Page 1 of 4" and four dots.
- **Fix (for Sonnet):**
  1. In `onCreate`, assign `pages` per skin: E = all four; B = CLEAN, ROUTES, and a B-only third page that combines the saving rows with the live-sharing rows (keep every E3/E4 statement, including the malware-scan and metadata limits).
  2. Give B three dot views.
  3. Make the test's `PAGES` depend on the skin.
  4. Or get explicit human approval for 4 pages. An implementer's deviation note is not approval.

**B-2 — A new string restates a false privacy claim.**
- **Where:** `values/guide_strings.xml:21` (`guide_adjustment_tor_description`, new in 4 locales, used at `guide_adjust.xml:12`) says "all traffic of the application is redirected through the TOR network".
- **What it contradicts:**
  - The guide's own page 2 (`guide_e2_s3_d`: DNS hints go through Android's resolver outside the route).
  - The AGENTS.md "Behavior to preserve" section (P-007 native WebSocket/WebRTC direct paths; P-041/P-049 DNS).
- **Why it counts as new:** It's legacy wording, but the implementer rewrote this exact sentence. That makes it newly authored copy that keeps an overclaim the brief says to avoid.
- **Fix:** Keep the topic and pointer, but limit the claim to what's true. For example: "page requests of a Tor viewer go through Tor; some browser mechanisms such as DNS hints can bypass it (see page 2)". Do this in all 4 locales.

**B-3 — Clear's 13 "More detail" card titles have no heading semantics.**
- **Where:** `guide_trigger.xml:4,10,17,24`, `guide_adjust.xml:4,11,18,25,31` and `guide_dictionary.xml` all have 0 `accessibilityHeading`. The E twins have 13.
- **Rule:** B `DESIGN.md:243-244` puts "accessibilityHeading on … card titles".
- **Effect:** On the longest pages (page 1 is about 7300px tall), screen-reader heading navigation skips every topic in Clear. It's only partly pre-existing, but it's still a concrete violation in this Activity's own layouts.
- **Fix:** Add `android:accessibilityHeading="true"` to each B legacy card title.

**B-4 — Legacy instructions describe UI that's gone in both skins.**
- **Stale strings:** `adjustment_detail_description` (red/green highlighting; edit "button in the top right corner of the parameter widget") and `adjustment_tor` "TOR switch" with its screenshot `guide_adjust02` (an old "Control Panel / TOR status" switch).
- **What the new skins actually show:** B uses Kept/Dropped word + icon pills and a "Route: Tor ▾" control (`DESIGN.md:89,17-20`). E uses the same vocabulary.
- **Image:** `clear-light-en-phone-page1-full` (order only). The violet screenshots sit under this text.
- **Effect:** The brief requires legacy topics to survive with *truthful* text. As shown, they read as current instructions and are false.
- **Fix:** Keep every topic and all 7 screenshots, but either:
  - (a) label the section clearly, e.g. "Earlier version of pURL — screens look different now" (localized), or
  - (b) update the descriptions to the current vocabulary without dropping any topic.

  Note: changing a shipped string's meaning also needs cs/es/ru updates.

### Nonblocking

- **N-1 — B dock label.** It says "Back"; the B DESIGN says "Previous". This also gives two different controls the visible label "Back": the top arrow closes the guide, the dock button goes to the previous page. Suggest "Previous" for B, with an accessible name that starts with that label.
- **N-2 — E Done button.** The check icon is trailing, because `iconGravity=textEnd` is inherited from Next (`e_guide_activity.xml:21`). The design has it leading (`screens3.py:605`). Images: `zorro-dark-en-phone-page4` vs the original. Fix: set `next.setIconGravity(ICON_GRAVITY_TEXT_START)` when on Done.
- **N-3 — Rail widening.** `widenRailForLargeText` is duplicated from Settings and departs from the 96dp rail rule. B `DESIGN.md:283-285` calls for label fallback instead. Acceptable, but prefer a shared helper so the rail width is consistent across screens.
- **N-4 — Dictionary wording.** The "Tor" entry ("enables anonymous internet browsing") sits next to "Tor and I2P do not guarantee anonymity". Consider adding a qualifier.
- **N-5 — Forced hyphenation.** At font scale ≥1.3, every text block gets full hyphenation (`:136-138`). That splits words that would fit on the next line: "Как просмотр по-" in `clear-light-ru-compact…-page2`, and the incorrect Czech split "příspě-vku" in `zorro-dark-cs-compact…-page4`. Suggest `HYPHENATION_FREQUENCY_NORMAL`, or apply it only to views whose longest word is wider than the column.

### Unverified risks (from source; no host reproduction)

- **R-1 — Scroll position after recreation.** `ScrollView#scroll_view` saves its own state. After rotation, `onRestoreInstanceState` can put the old page's scroll offset onto the new page 1, so the user lands mid-"More detail". The recreation test (`ActualUserGuideHostTest:385-402`) doesn't check `getScrollY()`. Suggest asserting it in the test, and either saving `pageIndex` (ordinary view state, not new authority) or resetting the scroll after restore.
- **R-2 — Screenshot accessibility.** The 7 instructional screenshots are `importantForAccessibility="no"`. That's defensible because the adjacent text carries the instructions, but screen-reader users then get no signal that an example image exists.
- **R-3 — Dots semantics.** The dots row is a ViewGroup with a content description and non-actionable children. How TalkBack focuses it isn't verified on a device.