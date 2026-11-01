# Visit (VisitActivity) and connected UI: independent review, cycle 2 of 3 (Opus 5.5, medium effort, host only)

## 1. Verdict: **REWORK**

| Scope | Target | Basis |
|---|---|---|
| **B Clear** | **NOT MET** | Every cycle-1 blocker (B-1, B-2, R-1) is resolved in the host renders. The first full-content renders expose a new problem: at ru 320x480@200%, words in the row titles are split mid-word (new B-3). |
| **E Zorro** | **NOT MET** | At 320x480@200%, words in the row titles and summaries are split mid-word in cs, es and ru (new E-1). The row text column is too narrow. |
| **Whole Activity** | **NOT MET** | Visible text broken inside words breaks a normative line-break rule in both skins. A PASS cannot coexist with that. |

**Host limits.** I read source, tests, logs and PNGs only. I ran no build, test, render, emulator, ADB, IME, TalkBack, font, inset, process-death, network or native check. B-3 and E-1 are proven from the actual cycle-2 renders, and their causes from layout source. I did not reproduce them by running anything.

## 2. What I inspected

**Sources, read in full:**
- `VisitActivity.java` (233 lines) and `AppearanceActivity.java`. The latter is the copied shared helper with hash 97812a64…6020.
- `visit_activity.xml`, `e_visit_activity.xml`, `e_bg_visit_row.xml`.
- `visit_strings.xml` in all four locales.
- Shared code for necessary behaviour: `RequestUtils.viewerIntent` (`:84-95`), `ViewerDestination.classifyUrl`/`classifyHost` (`:40-122`) and `WebActivity` `:485-492` (the onion override condition).
- SPEC B-1 (`:97-161`) and U-3 (`:1154-1188`).
- B DESIGN `:25-319`, and E DESIGN `:240-259`.

**Tests:** all of `ActualVisitHostTest.java` (13 methods).

**Root evidence (`visit-02-root-evidence-check.json`):**
- 14 `app/src` differences are covered by the current guards, with 0 deletions.
- The SPEC hash is still 7ec1abf4….
- 14 positive methods: 13 Visit plus 1 Secondary.
- g11/g12 logs are BUILD SUCCESSFUL.

**Implementer-only claims:** the source freeze from g8 to g12, lint at 0 errors, the `hint-fit.tsv` and `labels.tsv` contents (I did not open them), and the assertion that the PNGs come from this exact source.

**Original app:** `app/src/main` has no Visit Activity. Visit connects to existing owners: `WebActivity` with no URL (archive import), `I2pNamesActivity`, `I2pVisitActivity` and `ExplicitVisitActivity`. That mapping is unchanged from cycle 1.

**Images I opened:**

| Kind | Image | Finding |
|---|---|---|
| Original B | `round-6/browse__phone-light`, `browse__phone-font200-light` | Outlined Tor segment with a check badge. Four labels at 200%. "Route" label. Row titles "Open a saved snapshot" and "I2P visit". |
| Original E | `round-6-light/clean_route__phone-font200-light` | Idiom only: serif italic title, ink "Open via Tor" button, note. |
| Clear light en | `phone-long-content-full`, `phone-long-viewport-top` | Full card and rows whole. Outlined Direct segment with check. Four labels in the bar. |
| Clear light en | `font200-long-viewport-top`, `-content-full` | **Four whole bar labels.** All three rows whole. |
| Clear light en | `compact320x480-font200-error-viewport-top` | Bar shows the Visit label only, the rest are icons. The error reason is cut off at the bar in this capture (see R-3). |
| Clear light ru | `compact320x480-font200-error-content-full`, `-empty-viewport-end` | **"Сохраненна\|я страница" and "Доверенн\|ые имена"** (B-3). The selected label "Перейти" is kept. |
| Clear dark cs, Clear light es | `compact320x480-font200-empty-content-full` | Whole words. Short hint "Odkaz"/"Enlace". Stacked segments. |
| Clear light es, Clear dark ru | `font200-empty-viewport-top` | Selected-label fallback (es too). Short hint "Ссылка" in ru. Stacked ru segments. |
| Clear light ru | `wide-font200-error-viewport-top` | Rail widened, every label whole ("Сохранённое", "Настройки"). Full hint. Error stroke, icon and two-line reason are whole. |
| Clear dark es | `landscape891x411-font200-long-viewport-end` | Rail scrolled so "Ajustes" is reachable. Last row whole. |
| Zorro light ru | `font200-empty-content-full` (411) | Whole words. "Открыть через Tor" with the onion icon. Framed tiles. |
| Zorro light ru | `compact320x480-font200-empty-content-full` | **"Сохран\|ённая", "Посе\|щение", "ссы\|лку", "выключен\|ы", "загружа\|ется", "Локальны\|е", "сохранён\|ные"** (E-1) |
| Zorro light es | same cell | **"des\|activados"** (E-1) |
| Zorro dark cs | same cell | **"Důvěryho\|dné"** (E-1) |
| Zorro light en | same cell | Whole words, but the row column holds only 1-3 words per line. |
| Zorro dark es | `wide-font200-long-viewport-top` | Centred column, Back, serif title, mono field. Whole. |
| Rows | `png-rows/zorro-light-visit_i2p-focus-drawablestate`, `zorro-dark-visit_i2p-pressed` | Focus ring and pressed outline are distinct, using E tokens. |

**Coverage gaps:**
- Visit owns no dialogs, menus or sheets. I re-checked the source and found no AlertDialog, PopupMenu or sheet, so the N/A is honest. The onion confirmation belongs to WebActivity.
- Not opened: Clear dark wide, the en landscape at 100%, Zorro landscape, and the B dark and tablet originals in this cycle. I used the cycle-1 reading for those originals.
- Focus is drawable state, not real keyboard traversal.
- No IME, TalkBack or device check.
- These gaps do not change the verdict. B-3 and E-1 alone prevent acceptance.

## 3. Preservation map and prior findings

**Preserved, verified in source and tests:**
- Literal URL: no trim, LTR, wrapping, Go action.
- Validator, with no Intent on invalid text.
- Route defaults from `isAppUseTor`, with no preference write.
- Next-visit scope label.
- Route meaning as a polite live region.
- Ordinary URLs go to `ExplicitVisitActivity(WITH_TOR)`.
- `.onion`/`.i2p` go by actual-host dispatch.
- Snapshot row starts `WebActivity` with no URL extra.
- Names row starts `I2pNamesActivity`.
- I2P row moves focus only.
- Rows are announced as buttons. Headings are kept.
- `ScreenCapturePolicy` and `LanguageUtils` are applied.
- Draft and route survive recreation without replay.
- E Back; gear and rail Settings.

**The route note matches the real dispatcher.** The note says ".onion always uses Tor; unless Tor is already on and started, you are asked to confirm first". `WebActivity:488-489` asks when `!isTorEnabled || !torController.hasStarted()`, which matches. It is also consistent with SPEC `:129-131`.

**Changes from the original design** (minor, not blocking):
- The card title "Open a link in the viewer" became "Open a link".
- "Open a saved snapshot" became "Saved page, offline".
- The trusted-names summary now uses the shared Settings string ("Local names stored on this phone") instead of the original "Readable .i2p names you trust on this phone".
- The "Route" label became "Open in viewer with" plus the scope line.

| Prior finding | Status | Evidence |
|---|---|---|
| B-1 wide@200% rail clipped | **Resolved (host)** | ru wide200: whole labels, centred. The helper widens up to 30% (`AppearanceActivity:309-320`). The audit now checks paint width. |
| B-2 English 411@200% lost labels | **Resolved (host)** | en font200 shows four labels. The audit asserts this at ≥360dp. |
| R-1 landscape Settings | **Resolved (host)** | `scrollShortRails`. The es landscape200 end capture shows Ajustes. Focus reach is not asserted, although the comment at test `:642` claims "AND by focus" (overclaim). |
| N-1 I2P row with an already-focused field | **Resolved (host)** | `revealField` (`:118-133`). The test covers focus, selection 11-19, the caret line and no Intent. |
| N-2 held Enter | **Resolved** | `:70-81` acts only on the key down with repeat 0. The test covers ENTER and NUMPAD_ENTER, five repeats and key up, giving exactly one Intent with no newline. IME Go and the button each give one. |
| N-3 recreation error | **Resolved** | Saved flag, re-validated against the restored text (`:107`). The test covers stroke, icon or row, and clearing on edit. Real process death is not tested. |
| N-4 "ask" wording | **Resolved** | `visit_route_note` in all four locales is accurate (see above). |
| N-5 short Clear hint | **Resolved / acceptable** | The full label is used wherever Material draws it whole. The short label appears only in cs/es 320 and ru 411/320 at 200%. Rendered: "Odkaz", "Enlace", "Ссылка" are whole and the heading carries the meaning. One label covers both states, so it does not change while typing. Clear and concise. The accessible name is the short hint (TalkBack unverified). |
| N-6 wording and visuals | **Resolved** | Outlined segment with check and medium weight (matches B DESIGN `:213-216` and the original). Route-specific E Open label. Framed E tiles. |
| N-7 E has no nav | Information | Back is kept. |
| R-2 E row press/focus | **Resolved (drawable level)** | `e_bg_visit_row` uses E tokens and the images differ. Real keyboard traversal is not established. |

**English at 320x480@200% and es at 411@200%: selected-label fallback.**
- B DESIGN `:44-45` derives "labels fit at 200%" from a quarter of 411dp. `:257` and `:283` state "English fits at 200%" and allow the fallback "for cs/ru".
- No rule says English must show four labels at 320dp. At that width each quarter is 80dp, and "Library" at 26sp needs more than that. The only other option is a two-row bar of about 220dp on a 480dp screen.
- es at 411@200% also falls back ("Biblioteca" is wider than a quarter), and DESIGN does not mention es.
- Both cells keep the selected label, named 48dp icon targets, tooltips and a truthful state description; the test covers cs/ru at 320.
- I do not treat these as a proven loss of a required feature. The fallback is not human-approved either. Root should record these two cells as an explicit DESIGN-scope clarification, not as silent acceptance.

**Navigation state is truthful** (`holdNavigationSelection`, `:200-215`). The test `navigationStateIsTruthfulAcrossTapsResumeAndRecreationOnBarAndRail` covers checked, selected and stateDescription after every tap, resume and recreation, on both the bar and the rail, including rail Settings. That is at 1×. The 200% fallback cells are covered only through `auditNavigation`. The selected icon colour follows checked state through the shared NavItem style, which I checked only in the images.

**New regressions:** none from this cycle's code. B-3 and E-1 are defects that the new full-content captures exposed for the first time.

## 4. Scores (1-5, original columns fixed from cycle 1)

| Dimension | B original | B current | E reference (idiom) | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 4 | 5 | 4 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 4 | 5 | **3** (compact row column about 110dp) |
| Typography | 5 | **3** (ru compact mid-word splits) | 5 | **3** (cs/es/ru compact splits) |
| Colours | 5 | 5 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 5 |
| State presentation | 4 | 4 | 5 | 5 (drawable-level focus) |
| Complete visible / reachable content | 5 | **3** | 5 | **3** |
| 48dp targets | 5 | 5 | 5 | 5 |

Gains in navigation, segments and tiles do not offset the typography and content losses. B's state score stays at 4, the same as the original column.

## 5. Findings

### Blocking

**B-3. Clear, ru 320x480@200%: row titles split mid-word.**
- Proof: in the actual images `clear-light-ru-compact320x480-font200-error-content-full` and `-empty-viewport-end`, "Сохраненна|я страница, офлайн" and "Доверенн|ые имена I2P" break inside the word.
- Rules broken:
  - B DESIGN `:262`: "A single label longer than the line (onion and b32 labels) is the only case that still breaks inside a token."
  - B DESIGN `:277`: at 320dp, "titles and pills **wrap**".
- Cause: `visit_activity.xml:33-48`. Card gutter (2×16) + row padding (2×16) + 40dp tile + 16dp margin + 24+8dp chevron take about 152dp, leaving about 168dp. A 32sp medium "Сохранённая" is wider than that. `audit()` (test `:724-735`) checks only ellipsis and `getLineMax`, so it cannot detect a word broken inside itself.
- Suggestions for Sonnet:
  - At fontScale ≥1.3 and width <360dp, give the row text the full width. For example, put the 40dp tile above the title, or hide the decorative tile and chevron there and keep the row's 48dp target and its named button.
  - Alternatively, reduce the inner padding.
  - Add an audit: for each non-editable TextView line break, the character before the break must be whitespace or a permitted break character, never a letter followed by a letter.

**E-1. Zorro, cs/es/ru 320x480@200%: row titles and summaries split mid-word.**
- Proof, in the actual images:
  - `zorro-light-ru-compact320x480-font200-empty-content-full`: "Сохран|ённая", "Посе|щение", "ссы|лку", "выключен|ы", "загружа|ется", "Локальны|е", "сохранён|ные".
  - `zorro-light-es-…`: "des|activados".
  - `zorro-dark-cs-…`: "Důvěryho|dné".
- Even in English, the column holds only 1-3 words per line. The same rows at ru 411@200% are whole.
- Rules broken:
  - E DESIGN `:253-254` ("one rule, everywhere … never inside a letter or digit run").
  - The brief's no-avoidable-orphan-split requirement.
  - SPEC U-3.7 ("complete localized warnings"): the snapshot summary "Scripts stay off and nothing is fetched" is privacy copy rendered as fragments.
- Cause: `e_visit_activity.xml:32-48`. Panel padding + 6dp row padding + 48dp tile + 12dp + 8dp + chevron, inside the e_gutter column, leave about 110dp at 200%.
- Suggestions:
  - Use the same compact large-text arrangement as B-3: tile above or beside the title only, with the summary spanning the full width. Or drop the decorative tile in that cell.
  - Re-render all three states at the four locales × compact200 in both modes, and add the break audit.

### Nonblocking

- **N-8.** Record the English 320x480@200% and es 411@200% selected-label fallbacks as an explicit DESIGN-scope clarification for root or the human. No contrary rule exists, but no approval exists either (see §3).
- **N-9.** The test comment at `:642` claims rail Settings is "reachable … by focus". Only scrolling is asserted. Rename it, or add a focus-traversal assertion.
- **N-10.** For a syntactically INVALID `.onion` (bad v3 checksum) that `BookmarkUrlValidator` admits, the Zorro button says "Open directly" or "Open via Tor" (`:155-161`). The dispatcher then sends it to `WebActivity`, which refuses it visibly (SPEC `:125`). No network fallback follows. Consider a neutral label for `Kind.INVALID`.
- **N-11.** Minor copy drift from the original (title, snapshot row, names summary). Each is acceptable if root agrees.

### Unverified risks (host cannot establish)

- **R-3.** In `clear-light-en-compact320x480-font200-error-viewport-top`, the reason is cut off at the bar. `open()` posts `requestRectangleOnScreen` (`:171-172`) before the harness's final `layoutAt`, so this capture may not show what a device does. A device check is needed to show the reason ends up visible after Open at compact 200%. It is announced through its polite live region either way.
- Also not established: real keyboard focus order and traversal, TalkBack wording (toggle group, short hint, row descriptions), real IME and insets, the Clear ripple on a device, process death, and other fonts and providers.

### For Sonnet, in order

1. Fix B-3 and E-1 with a compact large-text row arrangement in both skins. Do not shrink text or add ellipses.
2. Add the mid-word break audit to the matrix and re-render.
3. Fix N-9 and, optionally, N-10.
4. Leave N-8 for root to decide.
