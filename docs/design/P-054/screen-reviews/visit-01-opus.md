# Visit (VisitActivity) and connected UI: independent review, cycle 1 of 3 (Opus 5.5, medium effort, host only)

## 1. Verdict: **REWORK**

| Scope | Target | Basis |
|---|---|---|
| **B Clear** | **NOT MET** | The connected navigation drops required labels. Every wide@200% rail label is cut off in all four locales (B-1). In English at 411@200%, three of the four bar labels disappear (B-2). |
| **E Zorro** | **NOT ESTABLISHED** (no blocking defect found) | No original Visit screen exists for E. The composition matches E vocabulary. Only nonblocking items remain, plus an evidence gap: rows below the fold were never rendered. |
| **Whole Activity** | **NOT MET** | A PASS cannot coexist with a proven loss of required connected-UI features. |

**Host limits.** I read source, tests, logs and images only. I ran nothing: no build, test, render, emulator, ADB, IME, TalkBack, insets, font, process-death, network or native check. The causes I give for B-1 and B-2 come from reading source. I confirmed both defects in the actual final f7 images. I did not reproduce anything by running it.

Both blockers sit in unchanged shared code (`AppearanceActivity`, `B.NavItem`), which this unit did not edit. That does not waive them. Visit's composition shows them, and Home's review already found the same family of defects. Root may hold promotion until the reviewed shared nav fix lands in Visit's copy and Visit is re-rendered.

## 2. What I inspected

**Sources, read in full:**
- `VisitActivity.java` (current), and the baseline snapshot in `visit-01-baseline-source`.
- `visit_activity.xml`, `e_visit_activity.xml`, `b_part_bar_browse.xml`, `b_part_rail_browse.xml`.
- `AppearanceActivity.java` (bind, selection, `compactDestination`, segment stacking).
- `visit_strings.xml` (en and ru), plus the shared strings it uses in all four locales.
- `RequestUtils.viewerIntent` (both overloads), the `BookmarkUrlValidator.isValid` head, the `I2pVisitActivity` destination handling (`:86-93`) and `I2pNamesActivity.markVisitRail` (`:362-368`).
- `SettingsActivity.widenRailForLargeText` (`:441-453`), for comparison.
- The `B.NavItem` style (`b_styles.xml:304-320`) and `b_integers` with its w600dp variant.
- Manifest entries.
- SPEC B-1 (`:97-159`) and U-3 (`:1154-1188`).
- AGENTS.md.
- B DESIGN (`:28-35`, `:79`, `:139`, `:220-307`) and E DESIGN (`:66-87`, `:176`, `:322`).
- `home-04-opus.md`, for the shared nav B-1 context.

**Tests:** I read all of `ActualVisitHostTest.java`.

**Root evidence I checked myself:**
- `visit-01-root-evidence-check.json` lists 10 hashes and no deletions. The SPEC hash is `7ec1abf4…`, recorded as unchanged.
- The f7 XML files show 6 tests in `ActualVisitHostTest` and 1 in `ActualSecondaryScreensHostTest`, with 0 failures, errors or skips. The method names match.
- The f8 log ends with `BUILD SUCCESSFUL in 3m 17s`, after `:app:lint` ran.

**Implementer claims only** (no separate pre-f7 hash file exists):
- That the source was frozen from f7 through f8.
- That lint had 0 errors.
- That labels.tsv semantics are as described.

**Original app:** `/app/src/main` has no `VisitActivity` or `ExplicitVisitActivity`; I confirmed this with a glob. The original capabilities Visit connects to are:
- `WebActivity` started without a URL, which is archive-import mode;
- `I2pNamesActivity`;
- `I2pVisitActivity`, chosen by host dispatch;
- `BookmarkUrlValidator`.

**Images I opened (original):**
- B round-6: `browse__phone-light`, `browse__phone-dark`, `browse__phone-font200-light`, `browse__tablet-light`.
- E round-6-light: `clean_route__phone-light`, `home__phone-light`.
- E has no Visit original.

**Images I opened (current, final f7 `png/`):**

| Skin, mode | Image | What it showed |
|---|---|---|
| Clear light | `en-phone-long` | Full card. The rows are cut off at the bar. The third row is not visible. |
| Clear dark | `en-phone-empty` | Same structure. The selected segment has a filled primary background. |
| Clear light | `en-font200-error` | **The bar keeps only the "Visit" label; Clean, Saved and Library are icon-only.** The error stroke, icon and reason are whole. |
| Clear light | `cs-font200-empty` | Segments stacked. The hint "Odkaz" is whole. Only the selected label is kept (the DESIGN fallback for cs). |
| Clear light | `ru-compact320x480-font200-error` | Scrolled to the reason, which is still cut off at the viewport (reachable by scrolling). All bar items are icon-only. |
| Clear light | `ru-wide-font200-long` | **Rail shows "Очистк", "Сохран", "Перей", "Библи", "Настр", all clipped.** |
| Clear dark | `es-wide-font200-error` | **Rail shows "Guarda", "Bibliote", "Ajuste", all clipped.** The error state is whole. |
| Clear light | `en-wide-font200-empty` | **Rail shows "Settin", clipped.** |
| Clear light | `cs-wide-long` | At 100% the rail and content are whole. |
| Zorro light | `en-phone-long` | Panel, serif section, mono field, toggles. The rows are cut off. |
| Zorro light | `en-wide-empty` | Column OK. The rows are below the viewport. |
| Zorro dark | `ru-font200-error` | Warning glyph, bold reason and red label are whole. |
| Zorro dark | `cs-font200-empty` | Stacked toggles with a check. Whole. |
| Zorro light | `cs-compact320x480-font200-empty`, `es-compact320x480-font200-long` | Whole. They only show the top of the screen. |

**Coverage gaps:**
- **Every PNG is clipped to the viewport.** The test measures with an EXACT height (`ActualVisitHostTest:207-217`), although the comment at `:212` claims the whole content is laid out. No current image shows the "I2P trusted names" row at any profile, and no E image shows the full rows panel.
- Missing cells: landscape phone 891x411 at 1× and 200%; pressed and keyboard-focus states; the route group with the I2P row focused; any dialog or menu. **Visit owns no dialogs or menus**: I found no `AlertDialog`, `PopupMenu` or sheet in its source.
- The missing full-content images and the missing landscape cell **do prevent acceptance**, together with B-1 and B-2.

## 3. Preservation map

| Feature, original source or rule | Current | Status |
|---|---|---|
| App title heading; phone gear to Settings; Settings item on the rail (B DESIGN :28) | `visit_activity.xml:7-8`; rail `nav_settings` | Preserved for phone portrait. **The rail labels are clipped at wide@200% (B-1).** In landscape, Settings may be unreachable (R-1). |
| E Back | `e_visit_activity.xml:3`, `VisitActivity:85-86` | Preserved |
| Card "Open a link in the viewer" | "Open a link" plus a notice | Wording is shorter. The notice was added. Nonblocking. |
| Outlined field with link icon and label "Link to open" | Present (`:18-20`). The cs/es/ru hint is shortened to "Odkaz", "Enlace", "Ссылка". | Partly preserved; see N-5 |
| Literal URL: no trim, wraps, LTR, Go | `:40-42`, `:19`, `textUri`, `actionGo`; the test asserts the literal value | Preserved |
| Validation with BookmarkUrlValidator; 2dp error stroke, icon and message (B DESIGN :251) | `renderUrlError`; Clear stroke 2dp, end icon and reason; E 3dp, glyph and bold reason | Preserved. It is not restored after recreation (N-3). |
| Route Direct/Tor starts from the global setting and never writes it (SPEC B-1 :104-108) | `:52`; the test covers both globals | Preserved |
| Label that the choice applies to the next visit only (SPEC B-1 :106) | `visit_route_scope` | Added; meets SPEC |
| Route meaning | `visit_route_desc` (polite live region) | Added from E's route-sheet copy |
| Note ".i2p … .onion links always **ask** to use Tor" (B DESIGN :79) | The shared note says ".onion links always **use** Tor" | Wording deviation (N-4) |
| Open: ordinary links go to `ExplicitVisitActivity` with WITH_TOR; onion/I2P go by actual-host dispatch; destination gates are untouched | `:114-126` with `RequestUtils:90-95`; tested for ordinary and `.i2p` | Preserved. No network or clipboard work happens when the screen is shown (asserted). |
| IME Go and hardware Enter | `:62-68`; tested | Preserved. Key auto-repeat can fire again (N-2). |
| Saved-snapshot row starts `WebActivity` with no URL extra | `:70-73`; tested | Preserved. The title is now "Saved page, offline" instead of the original "Open a saved snapshot" (minor). |
| I2P visit row | Moves focus to the field and shows the IME only (`:75-81`), with an honest summary and accessible name | Acceptable mapping: `I2pVisitActivity` refuses to start without a destination (`:92`). SPEC grants Start only after an explicit, confirmed Visit. Nothing new is authorised. See N-1. |
| Trusted-names row starts `I2pNamesActivity`; the rail marks Visit | `:82-84`; `I2pNamesActivity:362` | Preserved |
| Rows: 40dp tonal tile, 64dp height, chevron, 72dp divider inset, `bg_row` focus ring (B DESIGN :229, :264) | Present in Clear | Preserved. E rows have no press or focus background (R-2). |
| Rows announced as buttons | `button()` | Preserved |
| Headings: app title, card title, section | Present in both skins | Preserved |
| Nav: real checked state, `isSelected`, `stateDescription` (B DESIGN :231-234) | Bind time plus `onResume` re-assertion (`:99-111`) | Preserved; see Home B-1 below |
| **Nav labels whole; "English fits at 200%" (B DESIGN :257, :283; original `browse__phone-font200-light` shows 4 labels)** | English at 411@200% shows the selected label only. The wide@200% rail is clipped in every locale. | **LOST (B-1, B-2)** |
| Screen protection and locale | `ScreenCapturePolicy.attachActivity`, `attachBaseContext` | Preserved |
| Recreation keeps the draft and route without replaying Open | Tested | Preserved |

**Home B-1 (checked state), mitigated inside Visit.**
- `onResume` checks and selects only `nav_browse` and unchecks the other three, in both the bar and the rail.
- Clicks are `OnClickListener`s, so `setChecked` cannot cause navigation (`AppearanceActivity:169-171`).
- `stateDescription` is set at bind time with `this` being Visit, so it stays correct.
- On the rail, `nav_settings` is unchecked by the RadioGroup's checked-state tracker when `nav_browse.setChecked(true)` runs. That is framework behaviour I read from source. **The test does not cover rail Settings** (`navigationKeepsVisitSelectedAfterAnotherDestinationWasChosen` taps Clean only) and does not cover recreation followed by resume.
- Verdict: the state is truthful as far as I can read. The mitigation is resolved for Visit, but under-tested.

**Prior findings:** this is the first review, so there are none. The implementer's 8 self-fixes are present in source.

**New regressions:** B-1, B-2 and R-1. All three come from the composition with unchanged shared nav code, which Home's copy already partly fixed.

## 4. Scores (1-5)

The original columns come from the evidence above. Later cycles must keep these original columns and this scale.

| Dimension | B original (round-6 browse phone, dark, 200%, tablet) | B current | E reference (round-6 route sheet and home; no Visit original) | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 4 | 5 | 4 |
| Components | 5 | 4 | 5 | 4 |
| Spacing | 5 | 4 | 5 | 4 |
| Typography | 5 | 4 | 5 | 5 |
| Colours | 5 | 4 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 4 |
| State presentation | 4 | **3** | 5 | 4 |
| Complete visible / reachable content | 5 | **2** | 5 | 4 (rows not rendered; reachable in source) |
| 48dp targets | 5 | 4 (landscape rail risk) | 5 | 4 |

B is lower on state and content because of B-1 and B-2. The added scope and route text does not offset the loss of nav labels. For E, the original column describes E's idiom, not a matching screen. It is N/A for image comparison, but E vocabulary rules still apply.

## 5. Findings

### Blocking

**B-1. The wide@200% rail clips every destination label, in all four locales.**
- Proof: confirmed in the actual images `clear-light-ru-wide-font200-long` ("Очистк", "Перей", "Настр"), `clear-dark-es-wide-font200-error` ("Bibliote", "Ajuste") and `clear-light-en-wide-font200-empty` ("Settin").
- Cause: the rail column is a fixed 96dp (`b_part_rail_browse.xml:9`). `B.NavItem` sets `maxLines=1` with no ellipsis (`b_styles.xml:320`). On wide screens, `AppearanceActivity:215-217` only reduces the side padding to 4dp. `SettingsActivity:441-453` already widens its own rail for exactly this case; Visit does not.
- The audit misses it because `ActualVisitHostTest:234-235` only checks the ellipsis count. A `maxLines=1` label is cut off without an ellipsis.
- Rules broken: B DESIGN :231 and :257, and the brief's "no clipping" requirement.
- Suggested fixes:
  - Take the reviewed shared rail fix from Home5. Home's review reports whole "Nastavení" at wide 200%.
  - Until then, do not add a Visit-only copy of `widenRailForLargeText` unless root asks for one.
  - Add a clipping assertion to the audit: label paint width greater than the available width.

**B-2. In English at 411@200%, Clean, Saved and Library lose their visible labels.**
- Proof: confirmed in `clear-light-en-font200-error`. The original `browse__phone-font200-light` shows all four labels. B DESIGN :257 says "navigation labels fit at 200% in English (4 tabs)".
- Cause: `AppearanceActivity:223-224` divides the width by `siblings.getChildCount()`. The bar's ConstraintLayout has 5 children, because the `Flow` at `b_part_bar_browse.xml:10` counts too. Each label is therefore tested against a fifth of the width, and `everyLabelFits` becomes false.
- The cs/es/ru fallback to the selected label is allowed by DESIGN :283; English is not.
- Suggested fix: compose with Home's fix (the 12dp gap rule, with English keeping four labels), re-render, and assert four whole labels in English at 200%.

### Source-derived blocking risk (needs a host render to confirm)

**R-1. On a landscape phone (about 891x411, w600dp), Settings may be unreachable.**
- `values-w600dp/b_integers.xml` hides the phone gear and shows the rail.
- The rail (`b_part_rail_browse.xml:8-34`) has no scroll container. It needs about 448dp at 1× (logo plus five 72dp items), which is more than the height available.
- If so, the pinned `nav_settings` is pushed out of view, which conflicts with U-3.4 ("retain Settings access").
- Home's review (N1) reports this was fixed by `scrollShortRails`, which is absent from this copy.
- No Visit render covers this cell.
- Suggestion: add an 891x411 profile at 1× and 200% after composing the shared fix, and assert that rail Settings is reachable.

### Nonblocking

- **N-1. The I2P row only moves focus; it does not scroll back to the field** (`VisitActivity:78-81`).
  - If the field already has focus and the user has scrolled down to the row, `requestFocus()` changes nothing. The ScrollView then gets no request to bring the field into view, so the tap appears to do nothing, especially at 320x480@200%.
  - The test clears focus first (`:113`), so it does not cover this case.
  - Suggestion: also call `input.requestRectangleOnScreen` or scroll to the field, and test the already-focused case.
  - The meaning of the row is otherwise consistent with SPEC B-1 and U-3.4.
- **N-2. Holding hardware Enter can open several viewers.** `:63-65` acts on every `ACTION_DOWN`, including auto-repeats. Suggestion: ignore events where `event.getRepeatCount() > 0`.
- **N-3. The test name overclaims.** `draftRouteAndErrorSurviveRecreation` (`:158-178`) asserts nothing about the error. Reading the source, the reason, stroke and icon are all lost after recreation. The state stays consistent rather than half-shown, and the baseline `setError` behaved the same. Suggestion: rename the test, or save `urlErrorShown` and re-render the error, then assert it.
- **N-4. The route note dropped "ask".** B's mapped note says ".onion links always **ask** to use Tor" (B DESIGN :79). The shared string `design_route_sheet_note` says ".onion links always use Tor". That is true, but it no longer tells the user about the confirmation step. Suggestion: restore the "ask" wording for Clear. Do not change shared strings without checking their other users.
- **N-5. The Clear field label is shortened in cs/es/ru at every profile.** It reads "Odkaz", "Enlace", "Ссылка", even at 100% and on wide screens where the full label would fit. Meaning is kept through the "Open a link" heading. The accessible name becomes just "Link" (not verified with TalkBack). Suggestion: use the full label where its drawn collapsed width fits, or document this as a reviewed presentation choice.
- **N-6. Smaller wording and visual differences.**
  - `appearance_visit_notice` says "choose Open", but the button reads "Open in viewer".
  - Clear's selected segment is filled with the primary container colour, while the original shows a primary outline only.
  - E's Open button is the generic "Open in viewer", while E's route sheet uses a route-specific label ("Open via Tor").
  - E row icons are bare, not E's framed tiles.
- **N-7. E-skin reachability.** No E layout contains a Visit entry (no `nav_browse` in any `e_*.xml`). In E, this composition only appears for a Visit window that already exists. That is consistent with E DESIGN :66 ("no bottom navigation"). This is information, not a defect.

### Unverified risks (host cannot establish)

- **R-2.** E rows have no `android:background`, so there is no press feedback. Keyboard focus relies on the platform's default focus highlight. The same pattern appears in `e_about_activity`.
- Not checked: real IME Go behaviour, the keyboard focus order, TalkBack wording for the toggle group and the short hint, insets with the IME open, and process death.

### For Sonnet, in order

1. Compose the reviewed shared nav fix from Home5. Do not fork it.
2. Re-render with **full-content** captures (unclipped scroll content), and add landscape 891x411 at 1× and 200%.
3. Add an audit for horizontal label clipping.
4. Fix N-1 through N-4.
5. Extend the nav test to rail Settings and to recreation followed by resume.