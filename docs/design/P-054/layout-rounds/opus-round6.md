# P-054 layout round 6: independent whole-batch design review (Opus 5.5, medium effort, fresh context)

**Verdict: REWORK.** B Clear scores **8.1** against its 8.4 floor, and E Zorro scores **8.0** against 8.3. Neither meets its floor, and the whole-batch fidelity requirement is not yet supported.

Round 6 fixed most of the round-5 list:
- **F1:** B compact navigation no longer wraps.
- **F5:** the consent dialogs now have a lead line and icon facts.
- **F9:** Raw Delete is now a red text button.
- **F4:** archive recovery is truthful and neutral.
- **F6:** the fixture now shows the forms notice exactly as production does.
- **Approved choices:** the Saved single overflow and the JS pill follow the human's decisions and keep every existing guard.

Making the fixture honest (F6) exposed the main remaining problem. On the app's most-used screen, a loaded page in the viewer, both skins now spend about 40% of the stage on a full DNS paragraph and a forms notice whose buttons are cut off. On E compact at 200%, the DNS warning is not visible at all in the first frame. The inspector also stays a short sheet confined to the page body, far from both templates.

This design verdict grants no runtime, final implementation, Astra/high or integration approval.

## 1. What I reviewed, and the limits

**Identity**
- Branch `codex/p054-selectable-skins`, baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. The work under review is uncommitted.
- `round6e-final-input-digest.txt` records `bd55466661c14bf7206d7f1f6954cd67eb406f59be44ed248046193bd82a05bf` for `round6e-final-source-manifest.sha256`. I did not recompute any hashes.
- The APK hashes are as reported and were not recomputed.

**Logs and XML**
- I checked that each `round6e-final-{focused,resource,ordinary,debug,release,lint,androidtest}.log` and `round6e-resource-rerun.log` contains `BUILD SUCCESSFUL`.
- `round6e-resource-rerun-xml-actual/TEST-…ProductionLayoutsTest.xml` shows 4 tests with 0 failures, errors or skips.
- The focused count (40), the ordinary count (1,260) and lint (0 errors, 920 warnings) are Sonnet's figures. I did not re-tally them.
- Assembly and packaging are not runtime evidence.

**Documents read**
- `opus-round5.md` and `sonnet-round6.md`, both in full (§8 is treated as current)
- SPEC B-3 (lines 233–282) and the I2P status lines 765–780
- The AGENTS.md behaviour and validation sections

**Source read**
- `webview_activity.xml`, all of it
- `e_webview_activity.xml`: where the ids sit
- `ViewerPresentation.java`:
  - l.1–140: the share/plan/apply/state bar
  - l.259–327: the scripts pill
  - l.533–541: consent builders
- `WebActivity.java`:
  - l.521: pill forwarding
  - l.1974–2028: forms and JS dialogs, notice
  - l.2262–2302: debug controls and queue
- `RequestDebugger.java` l.150–194: `head()`, `queue()`, `pendingCount()`
- `AddressRecycleAdapter.java` l.90–193
- The `address_more` id, present in both item layouts
- `ActualViewerSceneHostTest.java` l.60–359
- `ProductionLayoutsTest.java` l.109, 132 and 220–230
- `PurlActivity.java` l.300–324
- ru/cs/es strings for `design_open_via` and `archive_route_direct`

**Current images (`round6e-frozen/`, viewed at full size)**
- **Viewer:**
  - `clear-light-en-phone-{inspect_paused, tor_blocked, archive_recovery, page_ready_tor}`
  - `clear-light-en-wide-inspect_paused`
  - `zorro-dark-en-phone-inspect_paused`
  - `zorro-light-en-phone-{tor_blocked, page_ready_tor}`
  - `zorro-light-ru-compact320x480-font200-page_ready_tor`
- **Consent:** `clear-light-en-phone-forms`
- **Saved:** `zorro-light-en-phone`, `clear-light-es-phone`
- **Library:** `clear-light-en-phone-raw`, `zorro-light-en-phone-{send-setup, library}`
- **Core screens:** `clear-light-ru-3-PurlActivity` (320×480 at 200%), `clear-light-ru-0-PurlActivity`
- **Secondary:** `clear-light-en-wide-VisitActivity`
- **Bound resource renders:** `clear-light-en-phone-{names-confirm-replace, dialog-forms-consent}`

**Originals compared**
- **B round 6:** `viewer__phone-light`, `viewer_notices`, `viewer_forms_enabled`, `viewer_blocked`, `viewer_inspector__phone-light`, `viewer_inspector__tablet-light`, `archive_recovery`, `viewer_form_consent`, `addressbook`
- **E round 6 dark:** `viewer_inspector__phone-dark`
- **E round 6 light:** `viewer__phone-light`, `viewer__phone-font200-light`, `addressbook`, `send_setup`, `library`

**Not verified this round**
- **Scenes:** I2P scenes (idle, connecting, limit, ready, blocked) and `js_choice`.
- **Dialogs:** the console and save dialogs, and the archive-child launch dialog.
- **Settings, Guide, About** images.
- **Saved:** edit, transfer, and the overflow popup itself.
- **Library:** Select, Post, opaque, limits and chooser.
- **Live transfer:** receive setup, offer, expiry, progress and cancel.
- **Modes and locales:** most dark-mode frames, cs images (except where cited) and most wide frames.
- **Uncovered screens:** there are still no host renders for the bookmark editing or transfer activities, or for the Names list beyond the confirmation renders.
- **Runtime:** none. That covers dialogs, popup menus, BottomSheet behaviour, section-jump scrolling, pill click, queue refresh, insets, TalkBack, the WebView and native/controller state.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.4 | 8.3 |
| Simplicity / UX | 7.9 | 7.8 |
| Accessibility (presentation only) | 8.1 | 7.9 |
| Adaptive layout | 7.8 | 7.7 |
| Craft | 8.2 | 8.0 |
| Feature completeness / fidelity | 8.0 | 7.9 |
| **Overall** | **8.1** | **8.0** |
| Floor | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Change from round 5:** B 8.0 → 8.1 and E 7.9 → 8.0.
- **B gains** from compact navigation, consent, Raw and archive.
- **E gains** from the consent dialog, the single-icon masthead and the smaller mascot.
- **Both are held back** by the loaded-page viewer (G1) and the inspector container (G2).
- **E's adaptive score** is also reduced because its status band sits inside the capped notice area (G1b).

## 3. Findings

### A. Round-5 findings, rechecked

| Round-5 finding | Status now | Evidence |
|---|---|---|
| **F1** B compact navigation | **Corrected** | `clear-light-ru-3-PurlActivity` shows a single icon row with the checked item tonal. The title, counts and three URL lines are visible. Actions are reached by scrolling at 320×480 at 200%, which is acceptable. |
| **F2** Inspector structure | **Partly corrected** | Section control, "Pause new requests" row with the never-by-time hint, Next/numbered queue, outlined Step/Drop/Run, and the correct "Inspect" title are all present. The container is still wrong; see G2. |
| **F3** JS pill premise | **Resolved as approved** | `WebActivity.java:521` forwards to `native_forms_javascript.performClick()`. The pill is clickable and focusable only while the notice is shown (`ViewerPresentation.java:304–313`, called at `WebActivity.java:1974` with `!isImport && !effectiveJavaScriptEnabled`). The accessibility click is removed when it is not actionable. `configureViewer` keeps the incapable-engine refusal, and the dialog does not reload (`WebActivity.java:2013–2024`). |
| **F4** Archive recovery | **Corrected within the approved scope** | Neutral `archive_recovery_not_shown` text, icons, the existing Import again, and Close pinned. The source line and the JS pill are still not in the header pill row (minor). |
| **F5** Forms consent | **Corrected** | `clear-light-en-phone-forms` shows the icon above a centred title, a lead line and three icon facts. Production uses `nativeFormsConsentView` (`WebActivity.java:1989`). Cancel is outlined rather than a text button (minor). |
| **F6** Fixture hid the forms notice | **Corrected**, and it exposes G1 | `ActualViewerSceneHostTest.java:164` now mirrors `updateNativeFormsNotice`. |
| **F7** Details over a blocked page | **Not re-opened** | I did not view this frame. The blank band in the inspect frames is the host's undrawable WebView (`pageDisplayed`, l.121–122), not a production defect. |
| **F8** Two red reasons | **Corrected** | `tor_blocked` shows one panel reason, and the band is now just a pill. |
| **F9** Raw Delete emphasis | **Corrected** | Red text "Delete pending content", with a disabled tonal Keep. |
| **F10** E Send setup | **Still open** | See G4. |
| **F11** Small issues | **Mixed** | Masthead glyphs, mascot and chevron are fixed. Retry/Close icons are drawn in B; E Retry has no icon in the host raster and wraps to two lines, so its binding is not pixel-verified. The Saved search icon and seconds in timestamps remain. |

### B. Blocking findings

**G1. The loaded-page viewer is much heavier than both templates, and the forms actions are clipped (both skins, fidelity / UX / adaptive).**
- **Images:**
  - `clear-light-en-phone-page_ready_tor` and `zorro-light-en-phone-page_ready_tor`: the 40% notice area holds the pills, the full four-line DNS paragraph and the "Scripts are off…" card. The "Enable forms" / "Enable JavaScript" / help buttons are cut in half under the fade.
  - `clear-light-en-wide-inspect_paused` shows the same clipping across the full width.
- **Templates:**
  - B `viewer__phone-light` and E `viewer__phone-light` both show a one- or two-line DNS banner with a chevron, no permanent forms card, and the page starting at about 25% of the height.
  - B `viewer_forms_enabled` shows the forms notice as a compact tinted band with one button.
- **Source:**
  - `webview_activity.xml:4`: `tor_privacy_notice` is a full-text card.
  - `webview_activity.xml:17–22`: the forms card has a body plus a three-button row.
  - `ViewerPresentation.java:28`: `PAGE_SHARE = 0.4`.
- **G1b, E compact:** in `e_webview_activity.xml:4`, `viewer_route_summary` (the masthead status band) sits inside `viewer_notices`.
  - In `zorro-light-ru-compact320x480-font200-page_ready_tor`, the three status lines use the whole 40% cap.
  - Only a few pixels of the DNS card's border are visible; the warning text is not visible at all without scrolling.
  - The E template `viewer__phone-font200-light` keeps the status in the fixed header with the DNS banner visible.
- **Reachable effect:** every scripts-off Tor/I2P/Direct viewer with a page (the dominant runtime state) opens with half-drawn primary buttons. The host's reachability assertion (l.352–358) passes, but that is not first-frame visibility.
- **Guards checked:** SPEC B-3 requires a visible limitation notice and an adjacent Enable JavaScript option. Both stay satisfiable when compacted. The notice's visibility rule (`WebActivity.java:1974`) must not change.
- **Needed correction:**
  - **DNS warning:** compact it to its first sentence plus a chevron to the existing Network details, as both templates do. The full sentence must stay in the details and in the banner's content description. If root reads P-053's "clear warnings" as requiring the full persistent paragraph, report that as an incompatibility rather than silently choosing.
  - **Forms notice:** compact it to one line plus "Enable forms", and keep Enable JavaScript and help reachable in the same row or via the pill. Keep the notice's text and visibility rule.
  - **E status band:** move it out of the capped scroller into `viewer_top`.
- **Check:** add a host assertion that, at page-ready, the DNS lead line and the forms primary action are fully drawn in the first frame for phone, 200% and 320×480 at 200%, in both skins and all four locales.

**G2. The inspector lives inside the page body, so it is about 35% of the phone height and half-height on wide (fidelity, both skins).**
- **Source:** in `webview_activity.xml:31`, `viewer_details_sheet` is constrained inside `viewer_body` below a 0.30 guideline. `viewer_body` itself is only what is left after the 40% notice cap.
- **Images:**
  - `clear-light-en-phone-inspect_paused`: the sheet starts at y≈1000 of 1780. Only the Next row is visible; rows 2–3, Step/Drop/Run and Request/Response are below the fold.
  - `zorro-dark-en-phone-inspect_paused`: the same.
  - `clear-light-en-wide-inspect_paused`: the side sheet takes only the lower 55%, under a full-width notice band.
- **Templates:**
  - B phone: a sheet of about 85% with the queue, actions and Pause row all visible.
  - E: a full-screen Inspector.
  - B tablet: a full-height side pane from below the header.
- **Needed correction:**
  - Re-parent the sheet to the root `ConstraintLayout`, between `viewer_top` and the task bar, so it covers the stage. That is a presentation-only move; the ids and listeners are unchanged.
  - On wide layouts, a full-height side pane.
  - On E, optionally full-screen.
- **Check:** in `inspect_paused`, Step/Drop/Run and the first three queue rows are fully drawn in the first frame on phone. On wide, the pane spans from header to task bar.
- **Optional:** the template's inline "Request still paused" card. The existing 60-second dialog satisfies P-029, so this is not required.

### C. Major / evidence findings

**G3. The bound resource renders contradict the production dialogs (evidence integrity).**
- `ProductionLayoutsTest.java:220–230` still builds `dialog@forms-consent`, `js-consent` and `debug-prompt` with mirrored `setMessage` builders.
- `renders-bound/clear-light-en-phone-dialog-forms-consent` therefore shows the old single paragraph, while production now uses `nativeFormsConsentView` (`WebActivity.java:1988–1989`).
- This is a fixture mismatch, not a production failure.
- **Fix:** switch these cases to the production builders, or label the set as legacy and remove it from fidelity claims.

**G4. E Send setup is still denser than its template (F10 partly open).**
- **Image:** `zorro-light-en-phone-send-setup`. The item card now comes first, but it is followed by three boxed panels (Receive hint, warning, TLS) and a servers box before the session card. A filled Confirm, a disabled "Receive later" and a further info panel follow.
- **Template:** `send_setup` has plain warning prose, a small TLS paragraph, one session card, a disabled-with-reason Confirm and a servers footnote.
- **Fix:**
  - Render the warning and TLS text as unboxed prose, and the servers as a footnote.
  - Fold the Receive hint into the footnote.
  - Keep every string and control, including the existing "Receive later" refusal.

### D. Minor craft / accessibility findings

**G5. Localization**
- `design_open_via` combined with `archive_route_direct` produces ungrammatical labels in ru ("Открыть через Напрямую") and awkward ones in es ("Abrir con Directa"). Seen in `clear-light-ru-0-PurlActivity`; source `PurlActivity.java:312`.
- **Fix:** use a per-route full string ("Открыть напрямую" / "Abrir directamente" / "Otevřít přímo").
- "Деталь" (`values-ru/strings.xml:52`) is the wrong word for "Details". It may be legacy; confirm and fix if it is shown in the Clean header actions (it appears in `clear-light-ru-0`).

**G6. Queue projection consistency**
- `refreshDebugControls` takes three separate lock snapshots: `head()`, `pendingCount()` and `queue()` (`WebActivity.java:2285–2296`). The count and the rows can briefly disagree.
- This is presentation-only and has no authority effect. A single `queue()` snapshot could provide the head and the count.
- `queue()` itself (`RequestDebugger.java:173–179`) uses the same lock and liveness rule as `head()`, returns an unmodifiable copy, and feeds only strings to `showQueue`. STEP/DROP still go through `decideHead`/`dropOldest`. No B-12, clock, charge or ownership change.

**G7. Remaining small fidelity gaps**
- **Saved:**
  - no search icon
  - seconds in timestamps
  - E card titles in serif italic (the template uses bold sans)
  - title "Address Book" versus the template's "Saved links"
- **Archive recovery:** the source/JS pills are not in the header, and the template's link counts are not shown.
- **Forms consent:** Cancel is outlined rather than a text button.

### E. Authority and feature check
- **Saved:** one overflow per card. Open forwards to the row click. Delete runs the unchanged confirmation, DAO call and failure text (`AddressRecycleAdapter.java:100–151`). `address_more` exists in both item layouts, so Delete stays reachable in both skins. The direct shortcut removal follows the approved decision.
- **Archive:** Import again forwards to the existing `open_archive` command, with no cancelled state.
- **Original boundaries:** no route, consent, lease, reader, worker, storage, clock or retirement boundary changed in the source I read.
- **Not removed:** I found no feature removal. The I2P, Library, Send/Receive and Settings groups were not re-imaged this round (see §1).

## 4. Final design verdict

**REWORK.** B 8.1 < 8.4 and E 8.0 < 8.3. Whole-batch fidelity is not supported because of the loaded-page viewer (G1) and the inspector container (G2).

Required before round 7:
1. **G1:** compact the DNS and forms notices on the loaded-page viewer, and move the E status band into the fixed header. Add a first-frame visibility assertion.
2. **G2:** move the Inspect/Details sheet to the root layout, with a full-height pane on wide.
3. **G3:** make the bound dialog renders use the production builders, or relabel them.
4. **G4:** de-box E Send setup.
5. **G5:** fix the ru/es "Open via" strings.

Then re-image all four locales, both skins and both modes, at phone, 200%, 320×480 at 200% and wide. Include the I2P, Library flow, live-transfer and Settings/Guide groups that were not opened this round.

This verdict grants no runtime, device, TalkBack, Astra/high or integration approval.