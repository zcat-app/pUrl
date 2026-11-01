# P-054 layout round 4 (Sonnet 5.5, medium) - final implementation handoff

Claude Code owns this adaptation. This is **not a score, not acceptance, not runtime verification**. All checks are host-only
(JVM/Robolectric renders, assembly, lint). No emulator, phone, ADB, install, device test, `test-local.sh`, Tor/I2P native probe, Git
mutation (one exception, below), SPEC edit or original-reference edit occurred. Android runtime, TalkBack, real WebView/system-inset
behaviour, final Astra review and integration are unrun and withheld. Earlier reports and every failed probe are preserved.

Thresholds for the independent review: B >= 8.4, E >= 8.3 (unchanged). Previous actual Opus: 7.7 / 7.4 REWORK.

## What changed this round (design contract, by Opus-3 finding)

Root causes found by reading source and pixels: (1) the viewer used an absolute-screen guideline cap plus an unbounded header, so notices could
be clipped or reach under the dock; (2) a blocked/I2P/archive-recovery state reserved a blank page body; (3) full scenes were only resource fixtures,
so Java tint/I2P/dock rules were never rendered; (4) several design entries were missing (kept-item Send, E direction selector, grouped Tor/consent,
Saved overflow); (5) dialogs gave the warning body a sliver at 200%.

| # | Opus-3 item | Implementation (production) | Evidence |
|---|---|---|---|
| C1/1 | State-driven body allocation | New `viewer_stage` (between header and dock) holds `ShareScrollView` (wraps content, never more than a share of what the stage offers) + the page body. `ViewerPresentation.plan/observe/apply`: page displayed -> notices <= 40% of the stage (min 96dp), body keeps the rest; a state panel (Tor connecting/blocked/Load pending, JS choice, I2P controls, archive recovery) with no page -> the scroller takes the whole stage and the blank body is not reserved; details sheet open -> 50%. No absolute guideline remains. WebView, parent, renderer/lease/callback owners are untouched (only visibility of the body container and scroller share change). Scroller has an always-drawn scrollbar and fading edge. | `ActualViewerSceneHostTest` (14 scenes x 4 locales x 4 profiles x 4 skin/mode = 896 renders) with bounds asserts: header above stage, stage never under the dock, scroller inside stage, state scenes `body.height==0` and scroller = min(content, stage), page scenes keep body, every required control wholly usable at some scroll position, dock command pixels actually drawn |
| 1 | B compact host + full-URL disclosure; E host title | `viewer_host_title` + tappable `viewer_header_text` (state description show/hide full address), `web_url` keeps text/ids; host from the URL via `ViewerPresentation.bindHeader`, ellipsized in the middle at one line | scene renders |
| 1 | B tonal icon pills with Java severity; E separators | `ViewerPresentation.showStatus/showPage` (called by `WebActivity` and by the fixtures): route/page/scripts tint by stage/outcome; a reason-bearing route pill uses the 12dp rounded shape. E status line is an ink masthead band inside the scroller with "·" separators | clear/zorro `tor_blocked`, `page_ready_*` renders |
| 1 | Duplicate Status/Close chrome | "Status:" row hidden until it carries real feedback (debugger/drop messages preserved); `viewer_close` is offered only in state scenes (blocked/recovery/I2P/archive) beside the recovery content; the header close/back icon is the page-state command | scene asserts (`Close` VISIBLE in state scenes, GONE beside a page) |
| 1/3 | Skinned consent icon/warning hierarchy | `ViewerPresentation.warnIcon/warnBody/adaptDialog` wrap the production builders in `WebActivity` (Tor/I2P JS, native forms, onion): warning icon, tonal warning body, stacked actions; skin dialog root now scrolls as a whole and the body is no longer weight-squeezed; at large text the icon sits above the heading and text hyphenates at syllables | `ActualConsentDialogsHostTest` (192 renders, asserts icon/tonal body/whole body laid out/scrolling dialog) |
| 2 | Compact docks | Zorro Clean dock 2x2 at large text (`clean_dock_flow`); viewer dock regroups into two rows of icon-beside-label chips at fontScale >= 1.3 on narrow screens (Inspect gets a larger row share; Zorro count badge moves beside its icon so it never covers the glyph); label text/lines asserted (complete text, <= max lines, no ellipsis, horizontal and vertical bounds) | scene asserts + images |
| 3 | I2P full scenes | `I2pVisitPresentation.apply` used by `I2pVisitActivity.render` (same enable flags/texts as before): stage heading, disabled-with-reason Load, Stop scope sentence, Cancel/Check/Stop drawn only when their existing flag is true, limit severity panel, disabled B filled/tonal buttons drawn muted (`b_btn_*` state lists). I2P idle/connecting/limit/ready/blocked scenes render the production viewer layout with the real panel inside the stage | 5 I2P scenes in the scene test |
| 4 | B "Send a kept item" | Tile opens an explicit kept-item chooser; choosing a row runs the existing `session.open(item)` (real review into POST/RAW), after which the unchanged screen offers Send behind raw readiness and confirmation. Guarded by busy/rendering/state/identity; empty state shows its real reason. Never auto-selects or sends | `chooser-tile`, `chooser-empty` library renders (real rows counted) |
| 4 | Expanded Limits | `library-limits` scenario clicks the real disclosure | library renders |
| 5 | E Send/Receive segments + grouped Tor/consent | Pre-start segmented selector (navigation only): Send from Receive setup uses `leaveLive` then the same chooser; Receive is disabled with its real reason in Send setup (needs the library list; the reviewed item is untouched). Tor checkbox, readiness button/status and consent are one "This session" card (Zorro); B keeps its faithful flat Tor checkbox | `send-setup`, `chooser-receive-send` renders |
| 6 | Saved populated + overflow | Real `AddressRecycleAdapter` with synthetic unmanaged records (never production data): topic headers with counts, type icons (B), overflow (Open/Delete forwarding to the existing row open and the existing confirmed delete; direct Delete kept) | `ActualSavedPopulatedHostTest` (64 renders; asserts headers/targets and that the overflow Delete only opens the confirmation) |
| 7 | Coverage gaps | About now renders (host fixture: unbindable Custom Tabs service; production unchanged); Names Replace state added; Limits, chooser, consent, populated Saved, full I2P/viewer rendered | `ActualSecondaryScreensHostTest` now fails if About/Visit/Guide/Sharing/Saved are unavailable; `NOT-RENDERED.txt` is empty |
| 8 | Route sheet | `jumpDrawablesToCurrentState`; disabled mandatory options muted in both skins (`b_radio_*`, `e_control_tint` disabled-first, `e_radio_text`) | `actual-route-sheet-renders` (existing test, passes) |

Core Home/Clean/Settings compositions and all original owners are unchanged.

## Host commands and results (sequential, JDK25, Go 1.26.9 pinned, `--offline --no-daemon --max-workers=1 -Xmx2g`)

Final source digest (app, appearanceHost, gradle; computed immediately before the final chain; no edit during it):
`ab37637790ac7363951ddbd767b2899815dc905ddd9483d6da1435882bf0db72` (`.scratch/P-054-layout-rounds/round4-final-input-digest.txt`).

| Stage | Result | Log / XML |
|---|---|---|
| Focused app host (`-PpurlAppearanceHost=true`, `*Appearance* *ArchiveChildRoute* *ExplicitVisitIntentHost* *Actual*HostTest*`) | exit 0, **40 tests, 0 failures**, 15 classes | `round4-final-focused.log`, `round4-final-focused-xml/` |
| `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true` | exit 0, 4 tests, 0 failures | `round4-final-resource.log`, `round4-final-resource-xml/` |
| Ordinary `:app:testDebugUnitTest` (no host flag) | exit 0, **1255 tests / 109 classes**, 0 failures/errors/skips | `round4-final-ordinary.log`, `round4-final-ordinary-xml/` |
| `:app:assembleDebug` / `:app:assembleRelease` | exit 0 / exit 0 | `round4-final-debug.log`, `-release.log`; debug sha256 `0f6d52ac...55fa9`, release-unsigned `cdf4648b...de42` |
| `:app:lint` | exit 0, **0 errors**, 940 issues (warnings) | `round4-final-lint.log`, `app/build/reports/lint-results-debug.xml` |
| `:app:assembleDebugAndroidTest` (packaging only) | exit 0 | `round4-final-androidtest.log` |
| Exclusion check | no diagnostic-source-set markers (`hiddenRoutes`, `i2pFeasibility`, `scannerIsolation`, `dns*`) in the debug or release DEX strings | this run (`unzip -p classes*.dex | strings | grep`) |

Preserved earlier attempts (distinct names, real failures kept): `round4-compile0.log` (compile error `setMaxElementsWrapValue`), `round4-scene1.log`
(offsetDescendantRectToMyCoords compile error), `round4-focused2/3.log` (test compile errors `PopupMenu`), `round4-focused4.log` (3 genuine failures:
private `liveReturn` reflection, About NPE, cs dock label 3 lines), `round4-scene3/4.log` (E/Clear compact label failures that drove the chip layout),
`round4-attempt1-*` (resource module could not inflate `ShareScrollView`; lint `WrongConstant`), `round4-attempt2*` (lint `WrongConstant` for break strategy).
`round4-scene2-renders-intermediate/` is the earlier intermediate render set.

One Git-touching command: I ran `git checkout` on `CustomTabsUtils.java` to discard my own speculative null-guard once the cause was a test-provider
problem (file now equals the index; no production change remains there).

## Current render directories (all produced by the final or immediately preceding passing runs)

| Directory | Files | Scope |
|---|---|---|
| `app/build/actual-viewer-scene-renders` | 896 | production viewer layouts + production presenters, synthetic states (no WebView content/native authority); digest of the png list `0422320820815c6e528966e0904f94f423781a7a4db7b6192701370f33213375` |
| `app/build/actual-saved-populated-renders` | 64 | real adapter, synthetic records |
| `app/build/actual-consent-renders` | 192 | skin dialogs + production binder (builder args mirror `WebActivity`) |
| `app/build/actual-library-renders` | 1024 | real `PrivateLibraryActivity` with test-set presentation state (native engines absent), incl. chooser/limits |
| `app/build/actual-secondary-renders` | 385 | real Visit/About/Guide/Sharing/Saved(error state)/Library-unavailable |
| `app/build/actual-appearance-renders`, `actual-route-sheet-renders` | 240 / 192 | real Main/Purl/Settings and route sheet |
| `appearanceHost/build/renders-bound` | 1344 | resource fixtures incl. Names Replace; produced 02:06 (that test was up to date in the final chain; resource files did not change after) |

Older `renders`/`renders-tall` directories are stale and not claimed. Inventory: `round4-final-render-inventory.txt`.

Images I inspected after the final-code runs: Clear/Zorro phone `tor_blocked`, Zorro/Clear compact 320x480@200% `page_ready_tor`, `tor_blocked`,
`i2p_connecting`/`i2p_limit`, Clear phone `i2p_ready`, Zorro wide `i2p_idle`, E and B consent (phone + compact), populated Saved (E), B Library tile grid + chooser,
E Send setup, Names Replace. I did not open most of the ~2,800 images; the asserts cover geometry for all scene renders.

## Remaining issues and honest limits (not hidden)

- **No runtime.** `WebActivity.syncScene`/layout listener, the dock regrouping on a real device, BottomSheet/system insets, WebView, TalkBack,
  hyphenation dictionaries on devices, real dialog window sizing and Android 15 edge behaviour are unverified; host dialogs use the same layouts but
  not a real window.
- **Fixtures vs. controllers.** Scenes bind consistent named inputs through the production presenters; they do not run `WebActivity`, `I2pVisitActivity` or
  any native route/lease. Consent builders are mirrored (they sit in native-dependent methods).
- **Compact 320x480 at 200% remains very tight.** A page-ready Zorro scene leaves a small notices window (the Tor status band shows about two lines
  before the fade; the rest is reachable by scrolling but not visible at once). Russian/Czech dock labels wrap with syllable hyphens ("Переза-грузить",
  "Podrob-nosti"); that is legible but not elegant, and the Zorro blocked status line can start a wrapped line with a "·" separator.
- Names Replace confirmation sits below the fold in the phone render (state is rendered, not visible in the captured frame).
- Progress indicators (B `LinearProgressIndicator`) render as bars only in animation; the host frame cannot prove their drawing.
- The B Saved overflow shows two icon buttons per card (overflow + direct Delete) at narrow widths; visual density at 320dp was not reviewed image by image.
- Lint: 940 warnings remain (previously 929; 11 more from new strings/layout); none is an error and none was suppressed or baselined.
- `appearanceHost/build.gradle` now copies the single production source `ShareScrollView.java` (generated dir) so the resource-only module can inflate the
  production viewer layouts; it contains no logic of its own.

No spec or original-owner incompatibility was found: every added control is a presentation/navigation mapping over existing commands
(`session.open(item)`, `leaveLive`, the existing delete/open paths), and no controller, route, storage, consent, native, reader, worker, clock or retirement authority changed.

Next: fresh independent Opus 5.5 (medium) whole-batch review against B 8.4 / E 8.3 using the original references, this report, the source, and the evidence above.
