<!-- Actual CLI model: claude-sonnet-5-5; effort: medium. Host-only: no emulator, ADB, device, install, runtime or native probe was run. -->
# P-054 layout round 3 (Sonnet 5.5) - implementation handoff

Not a score and not acceptance. Final allowed implement round. Previous reports are untouched. Native runtime and every device check remain unrun.

## Structural replacements (what changed, by Opus-2 finding)

**1. Viewer, both skins** (`layout{,-w600dp}/{,e_}webview_activity.xml`, regenerated; all original ids kept)
- Root is now a ConstraintLayout: top chrome (close/title/URL + route / page / new `viewer_scripts_pill` pills for B, masthead status line for E, direct-check pills in a second row) -> height-bounded notices scroller (max 45%: DNS/privacy strip, Tor panel, JS panel, cookie/body notices, forms notice, online actions, archive panel) -> **page pane (`viewer_page_pane`, FrameLayout) outside any ScrollView** -> task bar.
- Phone: Network details and Inspect are one bottom sheet (`viewer_details_sheet`, handle, title, close, own scroller, max 70%); >=600dp: 400dp side pane beside the page. `WebActivity.syncDetailsSheet`/`closeDetailsSheet` only toggle visibility.
- Task bar: B icon-over-label items, E circular icon dock; Reload / Save / **Inspect + request count** / Details (legacy "Advanced" removed; `actionReload` is now a `View`). Ids `action_reload`, `add_address`, `advanced`, `viewer_network_details_toggle` retained.
- Fixed real defect from round 2: in B the Tor privacy notice TextView sat in a `gone` card and could never show; it is now the DNS strip itself.
- Route pill is tinted by stage for Clear (`styleStatusPills`); glyph + wording remain the state cue.
- Lint WebViewLayout gone (WebView parent is a 0dp/match FrameLayout).
- Localized the literal labels (Status, Console log, URL, Proxy, User-Agent, HTTP, Date, Content type/length) in en/cs/es/ru (`viewer_design_strings.xml`), including both console dialog layouts and the Java dialog title.
- Skin dialogs: `B.Dialog` / `E.Dialog` + `b_alert_dialog` / `e_alert_dialog` (via `alertDialogStyle`) compose the real `AlertDialog` (heading, full scrollable body, stacked full-width real buttons: positive primary, others outlined). All JS / forms / onion / debug-prompt / confirmation dialogs keep their builders, callbacks and `getButton` semantics.

**2. Library / Live** (`LibraryViews.java` new reusable builders; `PrivateLibraryActivity` header/rows rewritten; layouts add `library_pinned_bar`)
- Not-scanned note with shield icon and **Limits disclosure** (full private notice, expanded/collapsed state); quota line; Import / Receive / Refresh **tiles** (stacked rows at fontScale >= 1.3); "Kept items" section; item rows with icon, title, metadata, chevron (`library_item` TextView, tag = id, still carries Offline snapshot + source text).
- Pending-decision card ("Decide: keep or delete", kind + bytes, source); choice cards (Select post / Review raw) with icon discs; SELECT notes/fields; POST metadata box; RAW/OPAQUE panels.
- **Pinned decisions outside the RecyclerView** via ConstraintLayout Flow: CHOICE Delete; SELECT Prepare + Delete; POST/RAW Keep + Delete; OPAQUE Save + Delete; live offer Receive + Decline (all existing ids, same guarded handlers, `rawKeep/rawSend` still enabled by the renderer callback).
- Live: direction header, route pill (Direct/Tor), server metadata box, mono code card, offer decision panel with metadata. Tor/consent checkboxes, start/cancel/close remain the real controls.
- B had no mock coverage for setup/live; it uses the same components as E.

**3. I2P visit** (`i2p_visit_activity`, `e_`): status header with icon + destination, progress, elapsed (moved here from Details), Limit severity panel (shown only with a real notice), Start/Cancel/Load/Stop/Check/Names, Route-details disclosure button. `applyNetworkSurface` and the forced text recolouring removed. All gates untouched.

**4. Compact 200%**: B bottom bars and the E dock are ConstraintLayout Flows (wrap to extra rows, never hidden horizontal scroll). In 320x480@200% ru all four destinations/actions are visible (render checked); the bars then occupy a large share of that very short screen and content scrolls - a real remaining weakness. B Kept switch now draws checked after `jumpDrawablesToCurrentState` (core test settles drawables; render checked) - no static stamp.

**5. Saved**: topic group headers with real counts ("Privacy · 2", adapter sorts the detached list by topic then address - ordering change from pure URL order), type icon (globe/Tor/I2P) in B, cards keep delete/edit/transfer/search/topics. No overflow menu added (would add a tap to Delete; kept direct).

**6. Chrome**: `AppearanceActivity` now draws a status-inset band (Zorro ink masthead colour with light icons, Clear background with mode icons). `AppearanceChromeHostTest` passes (was 1.15:1 failure).

**7. ConstraintLayout 2.2.2** moved to `libs.constraintlayout` for app and appearanceHost.
Lint: 162 `UseAppTint` fixed (`app:tint`), 2 Orientation, 1 MissingConstraints, 4 WebViewLayout fixed; no suppression/baseline.

## Host commands and results (JDK25, Go 1.26.9, `--offline --no-daemon --max-workers=1 -Xmx2g`, sequential)
- Focused app host (`*Appearance* *ArchiveChildRoute* *ExplicitVisitIntentHost* *Actual*HostTest*`, `-PpurlAppearanceHost=true`): **37 tests, 0 failures** (adds AppearanceChromeHost 1, new ActualRouteSheetHostTest 1).
- `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true`: 4 tests pass.
- `:app:testDebugUnitTest` full: **1255 tests / 109 classes, 0 failures/errors/skips**.
- `:app:assembleDebug`, `:app:assembleRelease`, `:app:assembleDebugAndroidTest` (packaging only): exit 0.
- `:app:lint`: exit 0, **0 errors**, 929 warnings.
- Not re-run this round: DEX/manifest exclusion inspection (root's checker), device tests. Test-source edits for removed legacy ids by root remain; androidTest compiles.

## Bound render paths (all synthetic ids/URLs/counts, real localized bodies, no native authority)
- `app/build/actual-appearance-renders` (240, real Main/Purl/Settings, B Kept switch settled); `actual-secondary-renders` (real Visit, Guide, Sharing, Saved(error state), Library-unavailable).
- `app/build/actual-library-renders` (768): real `PrivateLibraryActivity` via session presentation fields: library, library-empty, choice, select (real draft), post, raw, opaque, send-setup, send-live, receive-setup, live-offer, receive-expired x 4 locales x both skins/modes x phone/200%/320x480@200%/wide.
- `app/build/actual-route-sheet-renders` (192): real `PurlActivity.showRouteChoice` bound for default Direct, default Tor, forced onion (checksum-valid synthetic name), forced I2P.
- `appearanceHost/build/renders-bound` (1280): production viewer states tor-ready/connecting/blocked, direct-loaded, details-open, inspect-open (request+response populated), js-choice, archive-snapshot; I2P connecting/limit/ready; I2P names add/delete confirmations; real AlertDialogs for JS consent, forms consent, onion, archive online child, debug prompt; save and console dialogs; 4 locales x 4 themes x phone/200%/compact/tablet. Not re-rendered after edits: older `renders` / `renders-tall` / secondary matrices are stale and not claimed.
- Images I viewed: B/E viewer tor-ready, B inspect-open, E and B JS dialogs, I2P limit (B), B library, B raw decision, E live-offer, B and E 320x480 ru compact, route sheet E forced onion (before the onion fixture fix; the corrected test passed but I did not re-view it).

## Real limits / incompatibilities to decide (not silently resolved)
- **Send tile**: B's Library shows "Send a kept item"; the product has no send entry from the list (Send starts from a selected/pending item). Not invented; tiles are Import / Receive / Refresh.
- **Send/Receive segmented control**: direction cannot be switched inside the live screen (Send needs an item), so a header + route pill is shown rather than an inert segmented control. The Tor option remains the original checkbox, not a Direct|Tor segmented control.
- Resource viewer fixtures do not run WebView, controllers, or the stage tinting (Java); I2P progress bar and disabled-state visuals are not distinguishable in fixtures. Dialog fixtures duplicate production builder arguments (test-only), not the Activities.
- Limits disclosure defaults collapsed (as B's reference); `viewer@` privacy DNS strip is shown in full, not collapsed.
- Compact bars take most of a 320x480@200% screen; E dock about two thirds. Wide Saved/Library two-pane not individually re-inspected. Per-state route-sheet radio selection and I2P/library disabled visuals not re-viewed.
- Old device tests that tap `library_keep/delete/prepare/accept/decline` inside RecyclerView rows (`PrivateLibraryDeviceTest`, `LiveDeliveryDeviceTest`) now need root adaptation: those controls are pinned outside the list. `i2p_visit_elapsed` moved out of Network details.
- No actual device/TalkBack/system-UI verification; status-inset result is synthetic insets.
