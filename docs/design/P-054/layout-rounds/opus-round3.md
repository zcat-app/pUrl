<!-- Actual CLI model: claude-opus-5-5; effort: medium; fresh session: a4c170d4-2638-4e75-b265-2c12f849ff58. -->
# P-054 layout round 3 (final of 3): independent design review — Opus 5.5, medium

**Verdict: REWORK.** B scores **7.7** against its 8.4 threshold and E scores **7.4** against 8.3. Round 3 fixed the structure the round-2 review asked for: the viewer has its own page pane outside the scroll, there are skin-styled sheets and dialogs, Library uses the B/E card system with pinned decisions, and the bottom bars now wrap instead of scrolling sideways. But it left reachable layout defects at 200% and compact sizes, and some template features are still missing. This verdict grants no runtime or final implementation approval.

## 1. What I reviewed, and the limits

**Reports and notes read in full:**
- `opus-round2.md`, `sonnet-round3.md` and `root-round3-handoff-notes.md`
- the layout-rounds `README.md`
- the `root-opus3-submission.json` header (digest `fae358bc…deb8`, render counts)

**Source read:**
- `layout/e_webview_activity.xml`: constraint structure. `viewer_top` has unbounded `wrap_content`. `viewer_notices` is a ScrollView capped by the `viewer_notice_limit` guideline at 0.45. `viewer_page_pane` sits outside any ScrollView. `viewer_details_sheet` is capped at 0.30.
- `webview_activity.xml`: `i2p_controls_container` sits inside `viewer_notices` in both skins.
- `WebActivity.styleStatusPills` (l.987–998)
- `I2pVisitActivity` (l.79–80, l.255–285)
- `PrivateLibrarySession.open` (l.377) and `openLive` (l.459)
- `PrivateLibraryActivity` tiles, header and pinned bar (l.360–425)
- `PurlActivity.showRouteChoice` binding (l.248–291)
- `AppearanceActivity` status inset (l.57, l.127–150)
- the appearanceHost `ProductionLayoutsTest` fixture binding (l.119–204)

**Actual-Activity renders, viewed at full size:**
- **Library** (`app/build/actual-library-renders/`):
  - `clear-light-en-phone-library`
  - `clear-light-en-phone-raw`
  - `zorro-light-en-phone-live-offer`
  - `zorro-light-en-phone-send-setup`
- **Clean screen** (`actual-appearance-renders/`):
  - `zorro-dark-ru-3-Purl` and `clear-light-ru-3-Purl` (320x480 at 200%)
  - `zorro-light-es-1-Purl` (200%)
  - `zorro-light-en-4-Purl` (tall)
- **Route sheet** (`actual-route-sheet-renders/`): `zorro-light-en-0-forced-onion` and `clear-light-en-0-default-tor`
- **Saved** (`actual-secondary-renders/`): `zorro-light-en-phone-AddressBookActivity` (error state only)

**Resource-fixture renders, viewed at full size (`appearanceHost/build/renders-bound/`):**
- B: `viewer-tor-ready`, `viewer-tor-blocked`, `dialog-js-consent`, `i2p-limit`, tablet `viewer-details-open`
- E: `viewer-tor-ready` and `viewer-inspect-open` (Parchment), `i2p-connecting`, `zorro-midnight-ru-compact320x480-font200-viewer-tor-ready`
- B cs 200%: `clear-light-cs-font200-viewer-tor-ready`

**Original references (read-only):**
- B round 6: `viewer`, `viewer_blocked`, `viewer_js_consent`, `library`
- E round 6 light: `viewer`, `i2p_visit`, `send_setup`

**Limits. I am not excusing any of these:**
- **Coverage.** I opened about 25 of more than 2,800 images and did not inspect every locale/mode/state combination.
- **The viewer is never shown as a real Activity.** Viewer, I2P panel, names and dialog states are resource fixtures (appearanceHost). The test sets text and visibility itself. It does not run WebView, the controllers, `styleStatusPills` (B route-pill tinting) or the real dialog builders; the dialogs reuse the builders' arguments in test code.
- **The full I2P Visit screen is unrendered.** Only the panel is rendered on its own. In production that panel is placed inside the viewer's capped notices scroller (see finding C1).
- **Saved has no populated actual render.** Only the database-error state exists, so topic group headers and type icons are unverified in images. The older `renders`/`renders-tall` are stale, as the submission declares.
- **About is unrendered** (`NOT-RENDERED.txt`: NullPointerException).
- **Nothing ran.** No device, TalkBack or system UI. The status-inset check is synthetic host pixels, not proof of Android system-UI behaviour.
- **Unverified pass claims.** I did not run Gradle. The 37 passing focused tests, 0 lint errors and the 1255-case run are root's reports, which I did not re-run.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.2 | 8.0 |
| Simplicity / UX | 7.7 | 7.4 |
| Accessibility | 7.3 | 7.1 |
| Adaptive layout | 7.4 | 7.0 |
| Craft | 7.6 | 7.4 |
| Feature completeness and fidelity | 7.6 | 7.3 |
| **Overall** | **7.7** | **7.4** |
| Threshold | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Change from round 2:** B 7.3 → 7.7 and E 7.0 → 7.4. Home, Clean and Settings at standard phone size still match the originals, about B 8.5 and E 8.3. The viewer at standard phone size is now about 8 in B and 7.8 in E. The score is pulled down by the 200%/compact viewer and Clean screens, the I2P Visit placement, and the remaining Library/live fidelity gaps.

## 3. Findings

### A. Previous blocking findings, rechecked

**1. Page pane outside the scroll: corrected at standard phone and wide sizes.**
- **Source:** `viewer_page_pane` is a 0dp FrameLayout between the notices and the task bar.
- **Images:** B and E `viewer-tor-ready` show the template's header → strip → page → task bar order. The tablet `details-open` puts the page beside a 400dp details pane.
- **Not corrected:** the bounded-chrome behaviour at large text; see C1.

**2. B/E header, status and task-bar grammar: mostly corrected.**
- **E:**
  - ink masthead with the status line
  - circular Reload/Save/Inspect/Details dock with a count badge
  - serif *Inspect* sheet with handle and close button
- **B:**
  - icon-over-label bar with "37"
  - route, page and scripts pills
- **Remaining:**
  - In the fixture, B pills are neutral grey with text glyphs ("✓", "!"), not B's tonal icon pills. Java tints only the route pill (`styleStatusPills`), and that tint is unrendered.
  - The B blocked state therefore has no rendered red severity. Compare B `viewer_blocked` (red pill and red panel).
  - The E masthead shows "Preview" plus the full URL in two mono lines rather than the host title. The "Tor: Ready ✓ Page: Loaded Scripts off" items are spaced without the template's "·" separators.
  - A full-width "Close viewer" button and a duplicate "Status: ✓ Page: Loaded" line sit in the notices area. Neither appears in either template viewer, and they repeat the pills.

**3. Skin-composed consent and inspection: corrected as skinned AlertDialogs and sheets.**
- B `dialog-js-consent` has the full localized warning text, a filled "Keep off (recommended)" button, outlined alternatives and no clipping.
- **Simpler than the B template:** it has no icon, no separate warning panel and no secondary/explanatory hierarchy. It is acceptable but not faithful.
- Only fixtures were rendered (limit above).

**4. Library and live composition with pinned decisions: substantially corrected.**
- **Implemented:**
  - shield note with Limits disclosure, and tiles
  - "Kept items" section and rows with icon, metadata and chevron
  - pending-decision card with the hourglass "Decide: keep or delete"
  - raw warning panel
  - pinned "Decide on the pending content" Keep/Delete bar (`clear-light-en-phone-raw`)
  - E live offer: serif *Receive live* header, route pill, code card, "Accept this file?" panel and pinned Receive/Decline (`zorro-light-en-phone-live-offer`)
- **Remaining gaps:** see B1–B3.

**5. I2P states, without semantic recolouring: partially corrected.**
- **Corrected:**
  - `applyNetworkSurface` repainting is removed
  - Limit panel and progress were added
  - disabled buttons are greyed in E
- **Remaining:**
  - Neither skin has the template's state heading ("I2P: Connecting" with stage line). The panel heading is the static "I2P visit" plus the destination.
  - Every control (Start, Cancel, Load, Stop, Check, Names, Network details) is stacked at once, rather than E's single Cancel, dashed disabled-with-reason Load, Stop with its scope sentence and the Route-details disclosure row.
  - The Limit panel appears only for deadline notices.
  - In B, `i2p-limit` draws Start as a filled primary button, although the fixture calls `setEnabled(false)` (l.204). The disabled state is visually indistinguishable from enabled, which is an accessibility/state defect.
  - The B progress bar renders as blank space.
  - Placement is a structural defect; see C1.

**6. Visible compact actions at 200%: actions are now visible, but the content area is lost.**
- `clear-light-ru-3`: all four B destinations are visible.
- `zorro-dark-ru-3` (320x480 at 200%): the E dock wraps to three rows and takes about two thirds of the screen. Only "Очищенная" is visible of the result card, so the user cannot see the link that Copy, Share and Save act on.
- `zorro-light-es-1` (200%): the dock takes about 32% in an unbalanced 2+1+1 arrangement. E's own `clean__phone-font200` keeps four across with wrapped labels.
- In the viewer dock at compact and 200% sizes, labels break mid-word: "Перез/агрузи", "Прове/рка", "Подро/бност", "Prozkou/mat", "Podrobn/osti". The Inspect badge overlaps its icon.

**7. Saved grouping, typography, menu and icons: unverified, partly absent.**
- The source claims topic headers and type icons, but there is no populated actual render; only the error state was rendered.
- The design overflow menu is absent. As root notes, keeping direct Delete does not prevent also adding the overflow.

**8. Localized viewer labels: corrected in source** (`viewer_design_strings.xml`). The cs and ru fixture renders show localized pills and dock labels.

**9. Bound states:**
- **Route sheet: rendered with real binding.** E forced-onion shows the scope note, the onion rule and "Open via Tor".
- **B `default-tor`:** the checked Tor radio draws as an empty ring and the confirm reads "OK" (global-scope path, l.256). The radio is probably an unsettled drawable, like the round-2 switch, but this is not verified.
- **E forced-onion:** the disabled Direct option looks identical to an enabled one.
- **Rendered as fixtures:** inspector, console, save, archive-online and names confirmations; these are styled.
- **Rendered as real Activities:** Library Select/Post/Raw/Opaque, send setup/live and receive expired.

### B. Missing app or design features

**1. B "Send a kept item" tile is still absent.**
- **Sonnet's claim is not supported:** Sonnet says a product decision is needed. The source shows `PrivateLibrarySession.open(selected)` already reviews a kept item into POST or RAW. `openLive(false)` accepts those reviewed states, and the Activity already offers Send there (l.417, l.548).
- **Fix:** the tile can enter explicit item selection and review, then the existing Send action. No new backend or spec is needed. Review, raw readiness and confirmation must not be bypassed.
- **Status:** an unimplemented design feature, not an accepted deviation.

**2. E Send/Receive segmented control and E "Use Tor for this session" panel are missing.**
- `zorro-light-en-phone-send-setup` shows a header with a route pill and a bare "Tor" checkbox. The confirm button is enabled, with no unavailable reason or disabled-with-reason treatment.
- **The control does not need to switch a running protocol.** In the pre-start setup state it is navigation: Receive is reachable from LIBRARY, and Send is reachable from reviewed POST/RAW. Where a direction is unavailable, it can be shown disabled with a reason.
- **B is different:** B's DESIGN keeps a Tor checkbox in Send setup, so that is not a B defect. E's reference composition (grouped Tor/consent panel with refusal reason) is not met.

**3. Unrendered states and screens:**
- About
- the full I2P Visit Activity
- populated Saved
- the bound viewer with real Java tinting
- I2P names replace confirmation
- the expanded Limits disclosure

Because these are unrendered, their fidelity is unscored.

### C. Bound-state and accessibility defects

**C1. Privacy warning and recovery content can be hidden or clipped by the 45% notices cap. Blocking.**
- **Source:** `viewer_top` is unbounded `wrap_content` and is not scrollable. `viewer_notices` is capped by a 0.45 guideline.
- **Compact 200%:**
  - `zorro-midnight-ru-compact320x480-font200-viewer-tor-ready`: the masthead alone passes the cap. The status line is clipped ("✓ Страница:" with a cut third line), and the DNS warning gets zero height.
  - `clear-light-cs-font200-viewer-tor-ready`: the warning is cut mid-sentence ("mimo Tor i při vypnutém…") with no visible scroll affordance.
  - This conflicts with "no clipped full privacy warning".
- **Phone at 100%:** `clear-light-en-phone-viewer-tor-blocked` cuts "Retry connection" at the cap, while the empty page pane takes about 45% of the screen. B `viewer_blocked` gives the blocked panel the body area and pins Retry/Close.
- **I2P:** `i2p_controls_container` is inside the same capped scroller. The roughly 700dp I2P panel, including Stop, Names and Network details, therefore competes with the DNS strip inside a nested scroll region of less than half the screen, beside an unloaded empty page pane. This is a structural inference; the full Activity is unrendered.
- **Required fix:**
  - Bound the top chrome (scroll or collapse it at large font scale).
  - When no page is loaded or the viewer is blocked, give the state/I2P panel the body area.
  - Keep the privacy warning reachable and visibly scrollable at every font scale.

**C2. Mid-word label breaks** in the 200% viewer task bar/dock in cs and ru, and the badge overlaps its icon. **Fix:** allow two-line labels that break only at word boundaries, or wrap the bar into rows.

**C3. E Clean dock at compact 200% leaves almost no content area.** **Fix:** a denser grid (2×2 with icon and label), or an icon-only dock with labelled long-press/accessibility labels plus a visible label row.

**C4. Disabled states are not visually distinct:** B I2P Start, and the route-sheet forced options.

**C5. Status inset: acceptable in source.** Zorro uses the ink band with light icons, and Clear uses the background with mode-matched icons (`AppearanceActivity` l.57, l.127–150). The host contrast test reportedly passes. No actual Android system-UI proof exists.

## 4. Final design verdict

**REWORK. B 7.7 < 8.4 and E 7.4 < 8.3.**

**Corrected this round:**
- page-primary viewer
- skinned sheets and dialogs
- Library card, tile and pinned-decision system
- E live-offer composition
- localized labels
- removal of I2P recolouring
- wrapping bars

**Remaining blockers:**
1. **Privacy warning and actions hidden or clipped.** The DNS warning and blocked/I2P recovery content can be hidden or clipped by the unbounded header and the 45% notices cap, and I2P controls sit in a nested capped scroller.
2. **Compact and 200% layouts.** Mid-word label breaks, and an E dock that hides the content it acts on.
3. **Missing design features.** The B Send tile is feasible through the existing review → Send path. The E segmented direction control and grouped Tor/consent panel are missing. Neither the B nor the E I2P panel has its state heading, disabled-with-reason Load or Route-details row.
4. **Unverified or unrendered surfaces.** Populated Saved grouping and overflow, the full I2P Visit Activity, About and the B route-sheet checked state.

This was the last authorized round. These blockers return to the root implementer. The verdict grants no runtime or final implementation approval; device acceptance and the fresh Astra/high review are still outstanding.
