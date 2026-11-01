# pURL redesign — shared brief for all three options

Status: design-only exploration (2026-10-20). Android XML + PNG renders. No app code,
no emulator, no spec change. `FEATURES.md` (same folder) is the authoritative
inventory of what exists today; every capability listed there needs a home in each
option (a screen, a sheet/dialog, or a documented "lives in X" entry in DESIGN.md).

Goal from the user: three ways to make pURL look **modern, simple to use, with
accessibility support**, following the rules of the zecsite project (carried over
below, same as the earlier zCat redesign at
`/home/ubuntu5/Projects/open/android/zCat/.scratch/redesign/`, which you may read for
technique; its renderer is the one we reuse).

| Option | Folder | Direction |
| --- | --- | --- |
| A | `option-a-violet-refined/` | **Follows the original design**: pURL's violet/teal identity, the Home menu → task screen structure, the "Control panel" idea — but cleaned up, consistent, accessible. Recognisable to current users. |
| B | `option-b-clear-cards/` | **Different**: calm, light-first Material 3 card system with a bottom navigation (e.g. Clean · Saved · Browse · Library · Settings) and the cleaning editor as the home screen. |
| C | `option-c-route-first/` | **Different**: dark-first "privacy instrument" — the network route (Direct / Tor / I2P) and what is being dropped are always visible; single-task flows, bold type, high contrast. |

| D | `option-d-comic-ninja/` | **Character-led** (added later): comic-book aesthetics with an SVG ninja mascot whose poses (calm / alert "!" / stop) carry tips, honest limit warnings and blocking states in speech bubbles. |
| E | `option-e-zorro/` | **Skin over D's layouts** (added after D): Zorro mascot, red/black palette, sword-slash "cut" motif. Only tokens, type, shapes and mascot drawables differ. |

Each designer may refine their concept, but must keep the option clearly distinct.

## Accessibility rules (zecsite WCAG 2.2 AA, translated to Android)

1. **Semantic structure:** real headings (`android:accessibilityHeading="true"`), source
   order = focus order, native controls (switches, radio buttons, chips, toggle groups)
   instead of faked widgets, labelled navigation with a real selected state.
2. **Not by colour alone (1.4.1):** kept/dropped parameters, route status (Direct/Tor/I2P,
   ready/starting/unavailable), selection and errors always carry a word and/or an
   icon/shape as well as colour.
3. **Reflow & resize:** sizes in `sp`, rows `wrap_content`, no fixed-height text boxes;
   a 200% font render of every screen must stay usable (no clipped labels, no mid-word
   breaks, no horizontal page scroll).
4. **Contrast is computed:** `contrast-pairs.txt` + `renderer/tools/contrast.py` →
   `contrast-report.txt`. Body text AAA (7:1) where cheap, AA 4.5 floor; 3:1 for UI
   boundaries, icons, focus rings and state indicators. No full-screen gradients behind
   text unless every point passes.
5. **Readable measure:** reading text columns ≤ 640dp on tablets.
6. **Text alternatives:** every icon-only control has a `contentDescription` naming its
   action ("Copy cleaned link", not "copy icon"); decorative images are
   `importantForAccessibility="no"`.
7. **Link/button purpose:** labels name the result ("Open in viewer via Tor",
   "Share cleaned link"), sentence case, no ALL CAPS.
8. **Live updates:** route/connection status uses `accessibilityLiveRegion="polite"`.
9. **Touch targets ≥ 48dp**, spacing between adjacent targets.
10. **Safe glyphs:** no decorative Unicode that may render as tofu (`❮`, emoji) — use
    vector drawables.
11. **Localization:** shipped locales en/cs/es/ru; Czech/Russian strings run ~30–40%
    longer, so no fixed-width buttons with text; let rows wrap.
12. **Honesty:** never overclaim privacy (e.g. Tor ≠ "anonymous", I2P DNS is not fully
    isolated — FEATURES.md lists the existing warnings; keep them, phrased plainly).

These are design intentions; TalkBack/Switch Access/keyboard are not verified by renders.

## Required screens (`res/layout/screen_*.xml`, same names in every option)

Each `screen_*` is a full-window mock (status bar is simulated by the renderer). Use
believable sample data from FEATURES.md (English). Dialogs/sheets are rendered as a
full screen showing the dimmed parent context + the dialog/sheet on top (draw the scrim
as a translucent view over a simplified parent).

1. `screen_home` — launcher landing / start point (or the editor itself if your IA makes it home).
2. `screen_clean` — URL cleaning editor with a real tracked URL: original, cleaned
   result, per-parameter keep/drop rows (kept, dropped, duplicate occurrence, a
   fragment-query parameter), rule explanation, Undo, primary actions (Copy, Share,
   Open in viewer, Save to address book), route choice for opening.
3. `screen_clean_empty` — editor with no URL (paste prompt, clipboard suggestion), plus how manual URL entry works.
4. `screen_clean_explain` — explanation sheet for one parameter / the site rule (why kept/dropped, manual override).
5. `screen_viewer` — in-app viewer on Tor, page loaded: address/route bar, JavaScript state, actions (reload, save/archive, console/inspector, info), page area (placeholder web content).
6. `screen_viewer_starting` — Tor starting / not ready (fail-closed, no direct fallback), with progress, Stop/Retry, and the explicit choice.
7. `screen_viewer_js_consent` — JavaScript-with-Tor/I2P informed choice dialog (recommended off).
8. `screen_viewer_form_consent` — native form send consent (scripts off) dialog.
9. `screen_viewer_inspector` — request inspector / console with debugger (paused request, STEP / DROP / RUN, the 60-second "still paused" prompt as an inline banner or sheet).
10. `screen_viewer_save` — save page / MHT archive sheet (and add to address book).
11. `screen_archive` — imported snapshot viewer (offline badge, fixed policy explained) with the Native Links list and its "Open online?" destination + route confirmation.
12. `screen_i2p_visit` — I2P visit screen: Start / status / Load / Stop, trusted names entry, DNS warning.
13. `screen_i2p_names` — I2P trusted names list with Add / Replace / Delete and an exact confirmation.
14. `screen_addressbook` — saved links grouped by topic, search/filter, empty-state hint, transfer entry.
15. `screen_addressbook_edit` — add/edit a saved link (name, topic, URL validation error shown, description, delete).
16. `screen_addressbook_transfer` — import/export JSON with preview of what will be imported (counts, conflicts).
17. `screen_library` — private library list (raster/Raw items, quota), with Keep/Delete decision for a pending item.
18. `screen_send_receive` — Send live / Receive live (code, progress, offer acceptance) + link to sharing servers.
19. `screen_sharing_servers` — sharing servers configuration.
20. `screen_settings` — all settings grouped (privacy/network: Tor, JavaScript, Safe Browsing, screen capture protection, sharing servers, I2P names; appearance: language en/cs/es/ru, theme; about/guide).
21. `screen_guide` — user guide page (how cleaning works), with paging.
22. `screen_about` — About (version, description, contact, credits).

You may add extra screens (e.g. `screen_home_menu`, `screen_clean_landscape`). Put the
most important screens first in `render.properties` `order=`.

## Technical conventions (renderer contract)

- Folder: `option-x-…/res/` (layouts, `layout-w600dp` where useful for tablet,
  `values/` + `values-night/` colours, `styles.xml`, `themes.xml`, `dimens.xml`,
  vector `drawable/`, `color/` selectors, `menu/`). Plain Android + Material Components
  1.14 + AppCompat + ConstraintLayout only (no custom view classes, no Compose, no data binding).
- Theme must be named **`Theme.PurlDesign`** (parent e.g. `Theme.Material3.DayNight.NoActionBar`).
- `render.properties`: `primaryMode=notnight|night`, `compactScreens=screen_clean,screen_viewer`
  (shown at 320×640), `order=screen_home,screen_clean,...`.
- Root tag grammar on a screen root (`android:tag`): `nav:<menu item id>` selects a bottom
  nav item, `tab:<n>` selects a TabLayout tab, `focus:<view id>` shows keyboard focus on
  one control, `phone-only` skips tablet render.
- No layout may reference resources outside its own option folder. No `@android:string`
  text for visible labels — put text in `res/values/strings.xml` (English).
- Render: `/home/ubuntu5/Projects/open/android/pUrl/.scratch/design/render.sh optionA <round>`
  (optionB / optionC; optional 3rd arg = screen-name substring). It is serialised with a
  lock and runs offline (allow several minutes; do not run Gradle any other way and
  do not start an emulator). Output: `<option>/png/round-N/<screen>__<variant>.png`:
  `phone-light`, `phone-dark` (411×891dp), `phone-font200-<primary>`,
  `compact320-<primary>`, `tablet-<primary>` (1280×800 landscape), and `overview__*` sheets.
  Render failures print `RENDER-FAIL`. Renders are software: no shadows, viewport only
  (content below the fold isn't in the PNG — put the important content above it).
- Contrast: `python3 renderer/tools/contrast.py <option-dir>` with `contrast-pairs.txt`
  lines `fg_token bg_token min [note]` (colour tokens from `values/colors.xml`, overridden by `values-night/colors.xml`).
- Reference: current app renders in `current/png/round-0/` (light/dark of every shipped layout).

## Deliverables per option

- `res/…` as above, `render.properties`, `contrast-pairs.txt`, `contrast-report.txt`
- `DESIGN.md`: idea, information architecture, **capability map** (every FEATURES.md
  capability → where it lives), tokens table, type scale, components, accessibility
  decisions, adaptive rules, known limits / items needing code (e.g. stateDescription).
- `png/round-N/` renders; after each review round, a short `CHANGES-round-N.md`.
