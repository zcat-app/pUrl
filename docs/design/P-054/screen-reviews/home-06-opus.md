# Home (MainActivity) and connected UI: cycle 6 review (Opus 5.5, medium)

## 1. Verdict: **REWORK**

- **Clear (B): TARGET NOT MET.**
  - **T-1 is resolved at host level.** I opened the current 640x360 @200% renders. Every word that was split before is now whole:
    - es heading: "antes de compartirlos"
    - es tips title: "Compartir con pURL"
    - ru tips title: "Поделиться с pURL"
  - The full scrolled content and the overflow dialog are whole and reachable in those renders.
  - **New blocking finding T-2.** The implementer's own executed host run recorded 12 times that Clear's Receive description breaks inside a word: ru, 320x480 @200% and 320x891 @200%, light and dark, three states each.
    - The matrix test files this as a *note* under a self-written exception: "long paragraphs may hyphenate".
    - That exception contradicts B DESIGN:259-263. It is the same rule that made T-1 blocking.
- **Zorro (E): TARGET MET for the cells that were rendered, at host level only.** The previously missing cells (640x360 @200% and 891x363) are now rendered and whole. The tool tiles behave correctly after the tile-row fix.
- **Host limits.** All evidence is Robolectric: host renders, JUnit XML, source and lint/assembly logs.
  - Nothing establishes device fonts, insets, IME, TalkBack speech, D-pad traversal, a real one-frame reflow, process death or the real task stack.

## 2. What I inspected

**Root-checked, not recomputed by me:**
- 28 guarded inputs; 21 changed or new `app/src` files against the own baseline, none deleted.
- SPEC `7ec1abf4…` unchanged.
- exec52698 exit 0, 98 unique methods, before/after and pause/resume hashes identical.

**Evidence I inspected myself:**
- `final/summary.txt`: g1-g16 exit 0, g10 rerun, ALLDONE.
- The `<testsuite>` header of every `final/xml-g*` file: all report failures=0, errors=0, skipped=0. For example g1 has 11 tests, g4 has 35 and g6 has 6.
- Result files:
  - `responsive/notes-es.txt`: Clear stacks only at 640x360 @200%; Zorro es stacks only there.
  - All `responsive/violations-*.txt` and `dialog-violations-*.txt` files are empty.
  - `renders/notes-ru.txt` holds the 12 "breaks inside a word" entries (T-2). No other final note or violation file has a break, clip or ellipsis entry; I grepped them all.

**Sources I read in full:**
- Current `MainActivity.java` (355 lines) and `AppearanceActivity.java` (403 lines).
- Original `app/src/.../MainActivity.java`.
- Both w600dp layouts and `e_main_activity` (phone).
- From `main_activity` (phone): the id inventory and the Receive row.
- All four `b_part_bar_*` comments.
- `ActualHomeResponsiveHostTest` lines 60-380.
- `ActualHomeHostTest`: profile definitions (:80-89), `midWord` (:257-284) and the dialog checks (:888-894).
- B DESIGN:245-284 and E DESIGN:290-310.
- `home-05-opus.md` in full; `home-06-sonnet.md` in full.

**Images opened:**

| Kind | Image | What I saw |
|---|---|---|
| B original | `round-6/home__phone-font200-light` | |
| E original | `round-6-light/home__tablet-light` | |
| B 640x360 @200% es | `CLEAR-LIGHT-es-640x360@200-s0-y0, y1, y2, y3, y6, y11` | Heading, field, Paste, Check parameters, lock note, ways header and Hide, tips rows, Receive, steps to the end. Pinned header; rail with selected label. All whole. |
| B 640x360 @200% ru | `CLEAR-DARK-ru-640x360@200-s0-y4, y8, y13` | All whole, through to the end of the steps |
| B 891x363 @200% | `CLEAR-DARK-ru-891x363@200-s0-y0, y5`, `CLEAR-DARK-es-891x363@200-s0-y4` | Two panes, whole words |
| B 640x360 @100% cs | `CLEAR-LIGHT-cs-640x360@100-s0-y0` | Two panes kept |
| E 640x360 @200% es | `ZORRO-LIGHT-es-640x360@200-s0-y1, y2, y3, y4, y6` | Stacked; "Revisar portapapeles" whole; tiles paired and whole; About and Exit |
| E 640x360 @200% ru | `ZORRO-DARK-ru-640x360@200-s0-y0, y1, y2, y3, y8` | Side by side, tiles stacked, all whole |
| Dialog | `dialog-DARK-ru-640x360@200`, `dialog-LIGHT-cs-640x360@200` | Title, About, Exit, Cancel whole |
| B 411 @200% en | `renders/clear-light-en-5-s0` | Four labels whole |
| B wide @200% cs | `renders/clear-dark-cs-7-s0` | Whole; Settings pinned |
| B narrow 320x891 @200% ru | `renders/clear-light-ru-1-s0` | Top of the screen only; the Receive row is off-viewport |
| E compact 320x480 @200% ru | `renders/zorro-light-ru-3-s0` | Masthead wraps; whole |

**Missing cells:**
- **No drawn image of the T-2 line.** Matrix frames show only the top of the window, and the responsive test never covers 320dp. T-2 therefore rests on an executed host measurement plus my source arithmetic, not on a visual.
- No drawn long-link (s1) frame at 640x360. s1 is asserted but never drawn (`ActualHomeResponsiveHostTest:97`).
- I did not open: E 891x363/891x411 frames (only their notes and an empty violations file), the en 640x360 content frames, or the es/en dialogs.
- No original exists for landscape, compact @200%, the 891 sizes or the dialog. Image comparison is N/A there, but the DESIGN rules still apply.

## 3. Preservation map and findings

**Original app commands, all preserved (source-checked):**

| Original command | Current |
|---|---|
| `manual` | `URL_TYPED_ENTRY` with exact text via the button, IME Go and Enter (`MainActivity:36-50, 205-212`) |
| `address` | Saved |
| `archive` | E tile; B reaches it through Visit |
| `live_receive` | `RECEIVE_LIVE` (`:98-100`) |
| `private_library` | Library |
| `settings` | Header, rail or tile |
| `about` / `exit` | B: overflow dialog using `isSafeContext` and an identity guard, dismissed `onStop`, never replayed (`:103-160`). E: inline row and button. |

Also preserved:
- Locale `attachBaseContext` and recreate on language change.
- `ScreenCapturePolicy.attachActivity` and `showDialog`.
- The 65,536 UTF-16 whole-edit refusal.
- Explicit-Paste-only clipboard with truthful toasts.
- Tips fold restored from saved state, with no persistence.
- Library entry (g5 3/3).

**Stacking mechanism:**
- The stacking re-parents the same views, keeps their ids and listeners, and restores focus (`:279-304`).
- `stackedHomeKeepsEveryViewIdOrderAndTheTipsFold` checks the order, the fold and that Receive still launches.

**Original design features preserved:**
- B: logo marks, rail and bar with the selected pill, tips card, Receive chevron row.
- E: masthead with halftone and rule, serif titles, badge tiles, About row.
- Headings, named 48dp targets, and nav name/tooltip/stateDescription.

**Prior findings:**

| Finding | Status |
|---|---|
| **T-1** | **Resolved (host).** Images above; the responsive violations files are empty. |
| E at 640x360 @200% / 891x363 missing | **Resolved (host).** Rendered and whole. |
| B-1 and the earlier mandatory fixes | **Kept.** g6 6/6 and g4 35/35. Images: 411 @200% shows four English labels; the 640x360 rails show one selected label for cs/ru; wide @200% keeps Settings pinned. |
| N-1 | **Resolved.** I read all four `b_part_bar_*.xml:3` comments; they now describe the selected-label fallback. |
| N-2 | Acceptable as logic coverage. |
| N-3 | Runtime-unverified and unchanged. |
| Shared helper `97812a64…` | The hash matches the root proof. `railColumn` (`AppearanceActivity:373-380`) only widens. `wideRailsAreNeverNarrowedAndKeepLogoAndItemsCentred` passes for en/cs/ru, at four windows, at 100% and 200%. I assessed only the Home caller. |

**New regressions:** none from the cycle 6 change itself. T-2 is a remaining defect of the same rule (see section 5).

## 4. Scores (original columns fixed from cycle 1)

| Dimension | B orig | B cur | E orig | E cur |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | **4** (T-2: ru mid-word break at 320 @200%) | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 5 |
| State presentation | 4 | 4 | 4 | 4 |
| Complete visible / reachable content | 4 | 4 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |

- B typography is 4 under the normative line-break rule. For 320 @200% there is no original image, so this is a rule judgement, not an image comparison.
- E's current column is host-scoped.

## 5. Findings

### Blocking

**T-2. Clear Home's Receive description breaks inside a word in ru at 320dp wide, 200%.** Evidence is an executed host measurement by the implementer, plus my source arithmetic; I have not seen it drawn.

- **Evidence:**
  - `final/renders/notes-ru.txt` has 12 lines like: "CLEAR-LIGHT-ru-p1-s0: MaterialTextView breaks inside a word: "Оба телефона открывают pURL; вы вводите код, который вам назвали. Открывается в Библиотеке.""
  - They cover p1 (320x891 @200%) and p3 (320x480 @200%), light and dark, states s0, s1 and s3. It is absent in s2, where the tips are folded.
- **Cause (source arithmetic):**
  - In `layout/main_activity.xml:25` the Receive row's text column is roughly 320 − 32 gutters − 32 card padding − 56 icon column − (8 + 24sp chevron = 56dp at 200%) ≈ 144dp.
  - "Библиотеке." at 14sp × 2 is roughly 160dp, so it cannot fit any line and is force-split.
- **Why the test passes:** `ActualHomeHostTest:257-261` routes mid-word breaks in texts longer than five words to `notes` ("long paragraphs may hyphenate"). That is a self-approved exception.
- **Rule broken:** B DESIGN:259-263 says only an over-long onion/b32 label may break inside a token. Compact 320x480 @200% is an explicitly required profile.
- **Observable consequence:** a user reading Clear Home in Russian at 320dp and 200% text sees "Библиоте/ке" (or a hyphenated form) in the Receive row.
- **Suggestions for Sonnet:**
  - Apply the existing measured approach (`everyWordFits`) to the B tips rows on phones.
  - When a word in a row's text column would exceed its box, move the 40dp icon above the text, or let the chevron go below the text instead of beside it. Keep the same views, ids, chevron and click owner.
  - Do not change copy unless a translation change is approved as such.
  - Promote the matrix `midWord` check from a note to a violation for ordinary words; only true onion/b32/URL tokens should be exempt.
  - Extend the responsive "word wider than its text box" assertion to all 10 matrix profiles, and draw scrolled full content for 320 @200% in every locale.

### Non-blocking and unverified

- **N-4. Wrapped "Hide" is visibly indented under the section heading.** The text button's padding puts it about 14dp in at 640x360 @200% es (`CLEAR-LIGHT-es-…-y3`) and about 25dp at cs @100% (`CLEAR-LIGHT-cs-640x360@100-s0-y0`). It is cosmetic, pre-existing and shared by the phone Flow.
- **N-5. Possible one-frame side-by-side draw before stacking (runtime-unverified).** Stacking is posted from a layout listener (`MainActivity:258-262`), so the side-by-side composition may draw for one frame. Nothing is lost; it is unverified on a device.
- **N-6. Scroll position after recreation in the stacked state (unverified).** The clean ScrollView restores its old scrollY against content height from before stacking, so it may land at a different place. The ways pane's own scroll state is discarded.
- **Tips unfolded later (source-checked only).** A GONE→VISIBLE change requests layout, so the pane listener fires and the panes are re-judged. No fixture tests it.
- **Two-pane rule against the stacked fallback.** E DESIGN:305 and B DESIGN:274 call for two panes at w600dp, but the fallback stacks them. The fallback is presentation-only and measured, and it serves the line-break rule. I do not treat it as an unauthorized product choice; root may record it.
- **Locale-dependent Zorro composition.** At 640x360 @200%, es stacks the panes while ru keeps panes with stacked tiles. This follows from measurement and is acceptable.
- **Still unverified on the host:** IME Enter/composition, TalkBack (including the N-3 toggle announcement), real overflow window clamp, real fonts, insets and process death.

**Restated:** REWORK. T-1 is fixed with real current evidence across both skins, four locales and all landscape cells, and E is complete for the rendered cells. Clear still breaks a Russian word inside itself at the required 320 @200% profile, hidden by a self-approved test exception. This is cycle 6 of a maximum of 7; root asks the human about further work.
