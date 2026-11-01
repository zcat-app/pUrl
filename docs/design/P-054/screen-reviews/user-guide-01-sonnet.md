# User Guide - cycle 1 implementer handoff (Sonnet 5.5 medium)

Scope: the whole `UserGuideActivity` and every connected UI (B Clear and E Zorro shells, the four pages, the dots, the Back/Next/Done
dock, the wide Clear rail, and the legacy How-To / adjustments / Dictionary topics). Host-only; no device, emulator or ADB. No Git
mutation. No SPEC edit. Evidence: `.scratch/P-054-user-guide/cycle1/`.

## 1. Pre-code inventory (written before any edit)

### 1.1 Production owners, commands and state (pre-reskin baseline `/app/src` compared with this snapshot)
| Command / state | Baseline owner | Now |
|---|---|---|
| `back_arrow` | `getOnBackPressedDispatcher().onBackPressed()`; a `LinearLayout` with a `❮` TextView, no accessible name | same command; `ImageButton` (B `B.IconBtn`, E `E.Purl.IconButton.Bar`) with `contentDescription=@string/back` |
| `next` / `back` | `Button`s, `setPage(index ± 1)`; Back GONE on page 0, Next GONE on page 3 (hard-coded `> 2`) | `MaterialButton`s, same ids/listeners; range is `pages.length` (4). On the last page Next becomes **Done** and runs the *same* close command as the back arrow (design: E page 4 "Done", "Close the guide") |
| page owner | `enum Page` + `dynamicLayout.removeAllViews()` + inflate + `scrollView.scrollTo(0,0)` | unchanged mechanism; `skinLayout(this, layout)` picks the Zorro twin |
| recreation | `pageIndex = 0` in `onCreate`, nothing saved | **unchanged**: a recreated guide opens on page 1 (tested). I did not add state saving: it would be a new contract |
| inherited | `attachBaseContext(updateBaseContextLocale)`, `ScreenCapturePolicy.attachActivity`, `AppearanceActivity` skin/mode + shared `bindCommands` | unchanged |
| inputs, IME flags, filters, key listeners, `saveEnabled`, validation, storage, routes, Tor/I2P, consent, intents extras | **none exist** in the baseline guide (no `EditText`, no preference read/write, no network, no Realm, no extra) | none added; test asserts paging starts no Activity and writes no preference |
| launch entry points | Settings `guide`, About `user_guide`, Main `guide`/`action_info`, Purl x2: all explicit `Intent(…, UserGuideActivity.class)` | untouched |
| manifest | `exported=true`, `configChanges=uiMode` | untouched |
| baseline a11y | back arrow unnamed, no headings, no live region, images `importantForAccessibility=no` | added: named back arrow, `accessibilityHeading` on title/page heading/step titles, polite live region on the page position, dots row `contentDescription` "Page n of 4" |

### 1.2 Original app instructional content -> new home (nothing dropped)
| Baseline topic (string ids unchanged) | Where it is now |
|---|---|
| How To Use, 1. Context Menu (2 screenshots), 2. Share Button (2 screenshots), 3. Manual Entry (`guide_trigger`/`e_guide_trigger`) | page 1 "More detail" |
| Parameters adjustments (1 screenshot), TOR switch (1 screenshot), Detail (1 screenshot), Preview, Share (`guide_adjust`/`e_guide_adjust`) | page 1 "More detail". TOR card text said "(see next page)"; the Dictionary is now on page 2, so only this card uses the new `guide_adjustment_tor_description` ("see the Dictionary on page 2"; 4 locales). Legacy string left in place |
| Dictionary intro, 1. Tor, 2. URL, 3. URL parameters (`guide_dictionary`/`e_guide_dictionary`) | page 2 "More detail". The hard-coded English "3. URL parameters" is now localized (`guide_dict_params`); "1. Tor"/"2. URL" stay as terms |
| 7 original screenshots (`guide_context1/2`, `guide_share1/2`, `guide_adjust01/02/03`) | still the same mipmaps in the same cards; test counts exactly 7 on page 1 |

### 1.3 Original design (B round6 `screen_guide`; E round6 `screen_guide`, `_2`, `_3`, `_4`) -> production mapping
| Design feature | Production |
|---|---|
| B header: back arrow, "User guide", "Page 1 of 3" (secondary) | `guide_activity.xml`: back, `@string/purl_guide` (existing translations), `guide_page_position` TextView (polite live region). Count is 4, see 1.4 |
| B Display heading + intro | `guide_page_clean` etc.: `B.Text.Display` heading (`accessibilityHeading`) + `B.Text.Body` |
| B Before/After demo card (tonal card, mono text, strike-through parameters, blue arrow, blue bold After) | `guide_page_clean`: `B.Card.Tonal`, `B.Text.MonoSmall/Mono`, struck `<strike>` spans, `b_ic_arrow_down`; one spoken description (`guide_b1_demo_cd`) because the zero-width break points would be read oddly. It is an illustrative static example, labelled Before/After |
| B three icon rows (share / check-circle / send, 40dp tonal circle, TitleSmall + Secondary) | `b_row(...)` with `b_bg_icon_tonal`, `b_ic_share`, `b_ic_check_circle`, `b_ic_send` |
| B dots (24x8 filled pill + two outlined) and dock with divider, `surface_low`, full-width Next "Next: the viewer" + arrow | dock in `guide_activity.xml`: `B.Divider`, 4 dots (`guide_b_dot` selector via `activated`), Next `B.Btn.Filled` with `iconGravity=textEnd`; text "Next: %s" named from the next page |
| B wide rail with Settings selected | `<include b_part_rail_settings>` (was missing in the baseline-reskinned guide); shared `bindCommands` for Clean/Saved/Visit/Library; Settings item reorders to front instead of stacking (Activity-scoped); rail widens at large text (copy of Settings' proven helper, Activity-scoped) |
| E dark header band with arrow, "Guide", "Page n of 4 · name" (soft colour), accent stripe (`e_bg_header`) | `e_guide_activity.xml`, `E.Purl.Text.Small` + `e_on_header_band_soft`, live region |
| E mascot + intro (calm / calm / serious / cut, spot background) | `e_head`: `e_mascot_calm/serious/cut`, `e_deco_spot_calm/serious`, `E.Purl.Mascot`, decorative |
| E four numbered panels (square number caption, italic Section title heading, body) | `e_panel`: `E.Purl.Panel`, `E.Purl.Text.Caption` (decorative), `E.Purl.Text.Section` (heading) with a derived accessible name "Step n of 4: title" |
| E four dots right after the panels (active ink dot, handle chips), spoken "Page n of 4" | `e_guide_dots.xml` included in each page after the panels, before "More detail"; `e_guide_dot` selector over `e_bg_dot_active`/`e_bg_handle` |
| E dock `e_bg_dock`: Back (outlined, chevron-left) + Next (chevron-right) equal halves; page 1 Next only; page 4 Back + Done; accessible names "Next page: viewer and routes" etc. | `e_guide_activity.xml` dock; Back GONE on page 1; Done with check icon; names "Next: <page>", "Back: <page>", "Done, close the guide" (each starts with the visible label, which the design's names did not) |
| E page copy (4 pages x intro + 4 steps), B page 1 copy (intro, 3 steps, Before/After) | new `values{,-cs,-es,-ru}/guide_strings.xml` (generator in `tools/`). B pages 2-4 (not drawn in B's round 6, which has one guide frame) reuse E's page copy with B's heading/row vocabulary |

### 1.4 Decisions and incompatibilities
- B's frame shows "Page 1 of 3"; E has four pages and the app has to keep every legacy topic. Both skins share **one** four-page model (a pager cannot have different page sets per skin without forking its owner). B therefore reads "Page 1 of 4" and has four dots. B pages 2-4 are not designed; they follow B's own heading/rows pattern. **This is the one presentation deviation to confirm**, not a SPEC conflict.
- Page-1 steps differ by skin on purpose, as in the designs (B 3 steps + Before/After, E 4 steps).
- Copy claims are limited to what the shipped behaviour and AGENTS/SPEC state (fresh GET on Load, forms never resent, Tor/I2P no anonymity guarantee, DNS hints outside the route, scripts ask on Tor/I2P viewers, snapshots offline, nothing scanned for malware, live-share metadata, ack != saved). No mock network/privacy data is presented as an app fact.
- No genuine app/design incompatibility needing a human SPEC decision was found.

## 2. Changed files (before hashes `cycle1/hashes-before.txt`, final `hashes-final.txt`, unified diff `patch.diff`)
Modified (7): `UserGuideActivity.java`, `layout/guide_activity.xml`, `layout/e_guide_activity.xml`, `layout/guide_adjust.xml`, `layout/e_guide_adjust.xml` (TOR pointer string),
`layout/guide_dictionary.xml`, `layout/e_guide_dictionary.xml` (localized title). New (16): layouts `guide_page_{clean,routes,saving,live}`, `e_guide_page_*` (4),
`e_guide_dots`; drawables `guide_b_dot`, `e_guide_dot`; `values{,-cs,-es,-ru}/guide_strings.xml`; test `ActualUserGuideHostTest.java`; this handoff.
Shared files / global styles / manifest / SPEC / other Activities / `AppearanceActivity` / `SettingsActivity`: **not touched** (no shared-authority change). Source was
frozen across the final assemble, lint and test runs (`hashes-before-assemble-lint2.txt` equals `hashes-final.txt`).

### What changed in production
`UserGuideActivity`: 4-page enum (names, next-topic names), `setPage` now also updates position text (live region), dots (`activated`; Clear active pill widened to 24dp),
Back/Next/Done labels and accessible names, derived step names (Zorro `tag=guide_step`), large-text hyphenation (not on buttons), `arrangeDock` (Back/Next share a row while each
label fits on one line, otherwise Next takes the row and Back sits under it; estimated from paints because the row is not laid out yet), rail Settings `REORDER_TO_FRONT`, rail widening.

## 3. Checks (all through `parallel-host-gradle.sh`, from this cwd, offline, 1 worker, 2 GiB, `-PpurlAppearanceHost=true` for tests)
| Run | Result | Artifact |
|---|---|---|
| run1 | FAILED: test compile (`assertEquals(Skin, ...)`) | `logs/test-run1.log` |
| run2 | PASS 4/4 (small methods) | `xml-run2-pass/` |
| run3 | FAILED: my wrong expectation (Clear page 1 has its own copy) | `xml-run3-failed-b1-expectation.xml` |
| run4 | FAILED: mascot counter counted the ImageButton | `xml-run4-failed-mascot-count.xml` |
| run5 | FAILED, real defect: Clear "Next: live sharing" clipped at 320x480@200% (4 lines in a half row) -> `arrangeDock` | `xml-run5-failed-b-next-clipped-320x480-font200.xml` |
| run6 | FAILED, real defect: wide@200% rail "Settings" broke inside the word -> `widenRailForLargeText` | `xml-run6-failed-rail-settings-wide-font200.xml` |
| run7 | FAILED, real defect: es Back accessible name did not start with the visible label ("Volver" vs existing "Atrás") -> copy fixed | `xml-run7-failed-es-back-name-label.xml` |
| run8 | FAILED, real defect: ru compact legacy title broke mid-word -> large-text hyphenation | `xml-run8-failed-ru-compact-legacy-title-midword.xml` |
| run9, run10 | PASS (run10 5/5 after E dots moved into the pages and the demo card padding fix) | `xml-run10-pass/` |
| assemble+lint #1 | assembleDebug ok; **lintDebug FAILED**: `MissingConstraints` in `e_guide_activity.xml` dock (my file) -> top/bottom constraints added | `logs/assemble-lint-run1-FAILED-missing-constraint.log` |
| assemble+lint #2 | BUILD SUCCESSFUL, 0 lint errors | `logs/assemble-lint.log`, `logs/lint-results-debug.sarif` |
| run11 (final, same source hashes) | PASS 5/5, 0 failures/errors/skips | `logs/test-run11-final.log`, `xml-run11-final-pass.xml` |

Guide-file lint warnings only (DisableBaselineAlignment, NestedWeights, Overdraw, UseCompoundDrawables, UnusedResources for the skin-variant pattern, HardcodedText for the
untouched "1. Tor"/"2. URL" terms). ~1068 repository-wide warnings are pre-existing and not triaged.

`ActualUserGuideHostTest` (5 tests, real `UserGuideActivity`):
1. matrix en/cs/es/ru x Clear/Zorro x light/dark x phone411, 200%, compact 320x480@200%, wide 900x600, wide@200% x all 4 pages (reached with the production Next click): global
   window bounds on the full-content layout (header + whole scroll + dock), real glyphs (zero-width points excluded), no ellipsis, no clipped text, no mid-word break for buttons or unhyphenated
   text, >=48dp named targets, page position text/live region/heading, dots count and active dot, Back/Next/Done labels and accessible names (start with the visible label), every
   design string and every legacy string present, 7 screenshots, DNS/malware-scan/metadata limits present, Zorro steps/headings/derived names/mascot, Clear rail only on wide, demo description.
   192 PNGs (viewport + full) in `renders/actual-guide-renders/`.
2. pager commands: Next x3, scroll reset, Back, Done closes, back arrow closes; paging starts no Activity and writes no preference (both skins).
3. recreation starts on page 1 (baseline contract).
4. wide rail: Clean/Saved/Visit/Library intents; Settings intent has `REORDER_TO_FRONT`; rail hidden on phones.
5. every `guide_*` string exists in cs/es/ru, differs from English (except the intentionally identical ones), keeps its placeholders.
No fake DAO/native/network seams were needed (the guide has none).

## 4. Images opened and compared with originals
Opened (current): `clear-light-en-phone-page1`, `clear-light-en-wide-page1`, `clear-dark-ru-compact320x480-font200-page3`, `zorro-light-en-phone-page2`, `zorro-light-en-phone-page4`
(and an earlier `clear-light-en-phone-page1` before the card padding fix). Originals: B round-6 `guide__phone-light`, `guide__tablet-light`; E round-6 `guide_2__phone-light`, `guide__tablet-dark`.
- Clear page 1 matches the original in order and treatment: back + title + secondary position, Display heading, intro, tonal Before/After card with struck parameters and blue After, three tonal-circle
  rows, dots with the filled pill, full-width filled Next with trailing arrow, and (wide) the rail with Settings selected. Differences: title reads the existing "User Guide" (capital G); the first render
  doubled the card padding (text at 48dp instead of 32dp) - fixed from the PNG; the legacy "More detail" cards continue below the design content, so the viewport bottom shows the start of the next card.
- Zorro pages 2 and 4 match the original frames: ink header band with the position and page name, mascot (calm / cut) with the spot background, four numbered panels with italic section titles, dots after the panels,
  Back + Next / Back + Done dock. First render put the dots after the "More detail" cards (off-screen on pages 1-2); fixed by including them in each page right after the panels.
- Compact 320x480@200% Russian: the large title takes three lines and little content shows per viewport; everything is reachable by scrolling, stacked Next over Back, no ellipsis. Cramped but whole.
Not claimed: mock font metrics (host fonts), status-bar clock, exact mascot crop.

## 5. Preservation / limits / unresolved
- Preserved: back/close command, Next/Back ids and listeners, locale base context, screen-capture attachment, skin/mode and shared rail binder, launch contracts, recreation to page 1, all legacy topics, screenshots,
  existing translations (only one pointer sentence re-worded; one title localized), no route/network/preference/storage authority.
- Deviations to confirm (presentation, not SPEC): four pages / four dots in Clear (design drew three); Done replaces the hidden Next on the last page (design shows Done); B pages 2-4 are extrapolated from B's own vocabulary.
- Limits: host Robolectric native graphics only; no device/emulator/TalkBack/system-inset/process-death evidence; translations are my own concise cs/es/ru (a native-speaker pass is advisable);
  no per-row logo exists in the guide designs beyond the icon circles/mascots (all present); the wide rail's destinations only start Intents in the host.
- Implementer correction check (brief): re-read each row of 1.1-1.3 against the final source and tests. Six defects found by evidence and fixed (dock clipping, rail label wrap, es Back name, ru legacy title, E dots placement,
  lint constraint) plus one from my PNG review (card padding). No self-score and no independent PASS claim.
