<!-- Actual CLI model: claude-sonnet-5-5; effort: medium. Host-only: no emulator, ADB, device, install or runtime run. -->
# P-054 layout round 2 (Sonnet 5.5) - completed implementation handoff

Not a score, not acceptance. The earlier partial handoff is preserved as `sonnet-round2-initial-handoff.md`. This file covers the whole round 2 including the continuation.

## Opus round-1 findings and root notes: status
Corrected (details in the initial handoff, all still in place): Clean toolbar density/short labels with full accessible names; two-pane >=600dp Clean and Settings; read-only Original with struck removed parts + explicit Edit (display-only spans, text untouched); route-labelled Open, B route sheet / E route sheet + inline wide selector, forced onion/I2P; B pill and E stamp follow state; E Settings rules/inline text; row identity/Flow, counts, `edit_result`, typed-entry provenance, empty Copy/Save refusal, `labelFor`, Hide survives rotation.
Continuation corrections:
- Tips toggle's accessible name now follows the displayed action (`cd_hide_tips`/new `cd_show_tips`), also after restore.
- Original disclosure state is localized Expanded/Collapsed (`design_disclosure_*`), no longer navigation Selected/Destination. Topic chips expose "Selected" only when checked.
- No 10dp shrinking. B bottom nav is a full-width row that scrolls horizontally only when full-size labels cannot share the width (every destination reachable, 72dp-min items, labels at full scaled size). E dock likewise; labels wrap on words, never mid-word.
- E "Keep" keeps the original's check glyph; state is carried by the filled Kept/cut-Dropped stamp (word, shape, colour), the Keep/Drop wording, and localized state/action accessibility text.

## Newly built composition
- **Viewer** (`webview_activity`, `e_`, and `layout-w600dp` both skins): designed top bar (close/back, host/URL), route + page status pills, privacy/DNS strip, full real consent/warning panels, web content area, online actions, archive panel, debugger + Request/Response inspector cards, and a bottom task bar Reload | Save | Inspect (+request count) | Details. Wide: web pane beside a details pane. All original ids preserved (+`viewer_task_bar`); Details/Inspect hidden for local snapshots like their panels were (2 presentation lines in `WebActivity.updateNetworkDisplay`).
- **Library** (real `PrivateLibraryActivity` rows, programmatic): tonal/warning note cards for privacy and not-scanned notices, section labels, entry cards with file icon, mono code card, live progress bar, skin buttons/fields, panel rows; wide = two-column entry grid (header and working states span full width). Reused production code; no session/owner/retirement change.
- **Visit**: per-visit Direct/Tor segmented selector (starts from the saved default, never edits it; uses `RequestUtils.viewerIntent(url, tor)`; onion/I2P routed as before), "More ways to visit" rows (saved snapshot, I2P trusted names), B Settings icon. 
- **Saved wide** (both skins): search + vertical topic chips left, cards right. **I2P names wide**: list/status left, editor/confirmation right.
- Shared: B.NavItem scrolling bars, skin dialog theme, Library `layout-w600dp`.

## Host evidence (exact commands; JDK25, Go 1.26.9, `--offline --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g`, sequential, exit codes checked)
1. `:app:testDebugUnitTest -PpurlAppearanceHost=true --tests '*Appearance*' '*ArchiveChildRoute*' '*ExplicitVisitIntentHost*' '*ActualCoreScreensHostTest*' '*ActualSecondaryScreensHostTest*' '*ActualLibraryStatesHostTest*'` - BUILD SUCCESSFUL, 0 failures (root's 30 focused tests unchanged and passing, plus my 3).
2. `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true` and the same with `-PpurlRenderHeight=2600 -PpurlRenderDir=renders-tall` - both SUCCESSFUL.
All outputs under `app/build/` and `appearanceHost/build/`, regenerated after the last source edit:
- `app/build/actual-appearance-renders` (240): REAL MainActivity/PurlActivity/SettingsActivity with real bindings, both skins x light/dark x en/cs/es/ru x profiles 0 phone 411x891, 1 narrow-tall 320x891@200%, 2 wide 900x700, **3 genuine short compact 320x480@200%**, **4 tall 411x2400**.
- `app/build/actual-secondary-renders` (321): REAL Visit, Guide, Sharing servers, Address book, Library (UNAVAILABLE real state) activities, same matrix with profiles phone/200%/compact 320x480@200%/wide. About fails to start on the host (NullPointerException in `initChromeTabs`, no Chrome Tabs on the plain host Application); recorded in `NOT-RENDERED.txt`, About is covered by the resource renders.
- `app/build/actual-library-renders` (256): REAL PrivateLibraryActivity rebuilt through its production Rows for Library list, Choice, Receive setup and live offer/progress, 4 locales x both skins/modes x 4 profiles. Scope: native engines are absent, so the real session starts UNAVAILABLE; the test (package-private access, test-only) sets synthetic presentation state (ids, code, sizes) and recreates the Activity. It shows presentation only: no native readiness, transfer, storage or route is exercised. Select/Post/Raw/Opaque states are not rendered.
- `appearanceHost/build/renders` and `renders-tall` (1088 each): 17 production layouts/dialogs x 4 themes (clear light/dark, zorro parchment/midnight) x 4 locales x phone/200%/compact 320x480@200%/tablet; the old reduced filter is removed. Viewer fixture binds the REAL localized JavaScript, native-forms, Tor-privacy, VPN/DNS/WebRTC and route bodies (identifiers/URLs/counts synthetic); network details are expanded in non-phone profiles.
Images I inspected after the final edits: core Clean B/E ru compact, B Saved wide, E I2P names wide, viewer B phone / E ru tablet, Library receive-setup B / live-offer E / wide B, Visit E wide, About B/E.

## Limits and open items (no device acceptance)
- All device tests NOT RUN. Route sheet bottom-sheet theming, Visit/route behavior, rotation, TalkBack, IME on device unverified. Persistently "Invalid ID 0x0" stderr noise from constraint helpers in Robolectric; renders unaffected.
- The viewer keeps the existing scroll-of-panels model (panels reachable by scrolling, not true sheets); Inspect opens the debugger card inline.
- Library Select/Post/Raw/Opaque rows were restyled by the same builders but not rendered; no pinned Keep/Delete bar (in-list action rows).
- At compact 320x480@200% the nav/dock bars take much of the screen and scroll horizontally; content scrolls.
- `applyNetworkSurface` in `I2pVisitActivity` still recolours the network panel text/background to theme defaults.
- Old device tests referencing removed ids/types still need root adaptation (some already done by root). Dead layouts `webview_import_activity`, `web_preview` deleted.
