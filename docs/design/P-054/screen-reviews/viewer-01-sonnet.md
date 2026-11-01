# Viewer (WebActivity + connected UI) - Sonnet 5.5 medium, cycle 1 of at most 3

Implementer handoff. Host only; no emulator, phone, ADB, install, instrumentation, `test-local`, native/network probe or browser was
used. No Git mutation, no integration/cleanup, no edit to an original design, canonical source, another copy or the SPEC. Work was done
only in `.scratch/p054-viewer-20261024`; evidence is in `.scratch/P-054-viewer/cycle1/` (relative to that copy). No self-score and no
independent review is claimed here. A build or a Robolectric frame is not runtime proof; actual native route, renderer, WebView, SAF,
TalkBack, process-death and device behaviour are unverified.

Scope notes: (a) a late environment message named another primary directory; the task's explicit boundary (this isolated copy) was kept
and all paths below are absolute or relative to this copy. (b) Derived `ExplicitVisitActivity`, `ArchiveOnlineActivity` and
`I2pVisitActivity` were only traced for shared entry/admission contracts; the shared I2P scenes in the scene test were rendered but their
panel is that unit's.

## 1. Inventory and feature-to-production map (WebActivity + connected UI)

Production owners read in full: `WebActivity` (2915 lines), `ViewerPresentation`, `ShareScrollView`, `ConsoleCopy`,
`WebConsoleRecycleAdapter`, `ArchiveLinksController`, `WebViewExportActivity` (save/info dialogs, archive capture/export),
`NativeFormProxyCoordinator`/`RequestDebugger`/`ViewerRequestScope` entry points, `webview_activity` / `e_webview_activity`
(+ `layout-w600dp`), `webview_console_dialog`, `webview_save_dialog`, `webview_info_dialog` (B and E). Derived
`ExplicitVisitActivity` / `ArchiveOnlineActivity` / `I2pVisitActivity` are NOT reviewed here; their shared entry contract
(`WebActivity.URL_TO_LOAD_IN_WEBVIEW`, `entryAdmitted`, `initialEntryAllowed()`, `viewerRoute()`) is unchanged.

| Surface / control | Production owner (unchanged) | B Clear | E Zorro | Contract preserved |
|---|---|---|---|---|
| Header: back arrow, host/URL (`web_url`, selectable), Details chevron | `onCreate`, `ViewerPresentation.bindHeader` | compact host + disclosed URL | masthead band | `back_arrow` -> `OnBackPressedDispatcher`; URL text is the exact visited URL, never rewritten |
| Route/page/script pills (`viewer_route_summary`, `viewer_page_summary`, `viewer_scripts_pill`, `viewer_route_reason`) | `updateNetworkDisplay`, `ViewerPresentation.showStatus/showPage` | tonal pills | one status line | polite live regions (baseline: route/page/reason; pill added); pill click == Enable-JavaScript command only while that notice shows |
| Direct checks (VPN/DNS/WebRTC compact lines) | `updateNetworkDisplay`, `hangingIndent` | pills | header lines | texts "Not tested" never green; **VPN line live region restored (fix 4)** |
| DNS/Tor/I2P privacy notice (compact + full via Details) | `showPrivacy`, `syncPrivacyDetails` | warning band | bubble | compact at every size, full unchanged warning in details; accessible description |
| Tor connect/blocked/Load/Retry/Cancel/Close, checklist | `updateTorPanel`, `routeBlockedMessage`, `retryRouteExplicitly`, `loadPageExplicitly` | state card + pinned bar | state card + mascot_stop | no direct fallback; Load explicit; Retry never replays a page |
| Scripts-off forms notice + Enable forms / Enable JavaScript / Why? | `updateNativeFormsNotice`, `showNativeFormsConfirmation`, `showNativeScriptExplanation` | notice + consent dialogs | same | consent per viewer session, no auto-resend, route-matched lease; dialogs recreate through `STATE_NATIVE_FORMS` |
| JS-with-Tor/I2P choice (panel + dialog) | `showTorJavaScriptChoice`, `resolveTorJavaScript` | tonal dialog | bubble dialog | recommended-off primary; Cancel; stale-dialog guard |
| Onion override dialog | `showOnionOverride` | consent hierarchy | same | explicit Open only |
| Redirect cookie / request-body failure notices | `showCookieNotice`, `showCaptureFailure` | info rows | info rows | polite live regions |
| Dock: Reload, Save, Inspect (counter), Details | `onCreate`, `adjustButton` | icon+label dock | round icon dock | 48dp; disabled = alpha .6 + state |
| Inspector: sections (Debugger/Console/Requests), pause switch, Step/Drop/Run, queue, 60 s prompt, I2P time | `setAdvancedLayout`, `refreshDebugControls`, `showDebugPrompt` | segmented/stacked | stacked | never decides by time; prompt only asks; STEP/DROP act on oldest |
| Request / response cards | `printResponse`, request counters | cards | panel | selectable text |
| Console (full screen) + **Copy** | `showConsoleDialog`, `ConsoleCopy` | header icon Copy | masthead Copy | B-5a: displayed rows only, <= 65536 units, oversize refused whole, sensitive clip API33+, truthful uncertain feedback, no retry |
| Save sheet / archive progress & result info dialog | `WebViewExportActivity.createSaveDialog/createInfoDialog` | sheet | sheet | archive capture sealed-before-SAF, I2P refuses archive |
| Archive import entry (`open_archive`) | `onCreate` (import mode), `onImportArchive` | **new: dashed drop-zone card (fix 3)** | **new: calm mascot + Tip panel + primary face (fix 3)** | ONE clickable/focusable `ScrollView` region, original id/click owner/permission path/visibility owner; the face button is non-clickable and not an accessibility node |
| Archive panel / recovery / Display snapshot / Import again / Cancel / Links | `archiveRecovery`, `displayCommittedArchive`, `ArchiveLinksController` | cards | panels | no replay; actual-WebView-destruction barriers untouched |
| Archive-child "Open online?" confirmation | `ArchiveLinksController.confirm` | **new framing (fix 1)** | **new framing (fix 1)** | exact canonical message text/selectable/LTR; radio ids; stale-token guards; one-use open |
| Debug prompt dialog | `showDebugPrompt` | adapted for large text (fix 2b) | same | Keep waiting/Drop/Run-all-off |

Input filters / IME flags / key listeners: the viewer has no editable field (no `EditText`); the only selectable text is
status/URL/message `TextView`s (`textIsSelectable` 10 occurrences per layout, unchanged). Saved-state owner: the seven
`viewer.*` / `archive.rendererSuspended` bundle keys in `onSaveInstanceState` (URL, navigation, JS choice, forms consent, session
JS, last JS preference, archive suspended) - unchanged; no WebView history is restored.

## 2. Findings, actual fixes and unresolved items

All fixes are presentation-only. No route, renderer, lease, consent, debugger, clock, capture, storage or retirement owner
was edited. No SPEC text, no original design, no other copy and no Git state was touched.

### Fixed (each has a production source edit and a host regression)

| # | Finding in the supplied source | Fix (file) | Regression |
|---|---|---|---|
| 1 | **Archive-child "Open online?" confirmation** was a raw `TextView` with px padding (Opus round 10 L6): no "Your choice / One fresh visit" label, no destination well, no route emphasis. | `ViewerPresentation.archiveConfirmation/styleArchiveMessage`, `ArchiveLinksController.confirm`: info-icon label, destination-kind line (`DestinationLabels`, real parsed destination), canonical message in a well with a monospace destination, bold Route paragraph and short paragraph gaps as display spans. **The message view keeps its exact canonical text (`archive_online_confirmation`/`archive_i2p_confirmation`), `android.R.id.message`, selectability and the radio ids**, because device tests assert that text. Four-locale strings `archive_confirm_choice`, `archive_confirm_destination`. | `ActualViewerDialogsHostTest` `archive-confirm`: label, kind line, exact canonical text per chosen route, selectable, exactly one monospace span covering the destination, 48dp actions, 640 frames |
| 2a | **Native-JavaScript explanation dialog** (`showNativeScriptExplanation`) skipped the warning icon and large-text adaptation that every other consent dialog gets, while the consent host test applied them to it (the test did not match production). | `WebActivity.showNativeScriptExplanation`: `warnIcon` before and `warnBody` after `ScreenCapturePolicy.showDialog`, as the sibling dialogs. | `ActualConsentDialogsHostTest` `native-js`, `native-js-private` (icon asserted) |
| 2b | **Debug "Request still paused" prompt** had no host coverage and no large-text adaptation. A new regression showed Russian "Запустить все, выключить отладку" at 320x480@200% broke "выключить" mid-word although the word fits (balanced + hyphenation). | `WebActivity.showDebugPrompt` calls `ViewerPresentation.adaptDialog`; `adaptDialog` now keeps whole words in answer buttons (`wholeWordsUnlessTooLong`) and only hyphenates a word wider than the button, re-evaluated on each layout. The three answers, `setOnCancelListener(keepWaiting)` and the never-by-time contract are unchanged. | `ActualConsentDialogsHostTest` `debug-prompt` (4 locales x 5 profiles x 4 skin/mode); it failed on the real source first (`run1b`, recorded in section 4), then passed |
| 3 | **Archive import entry** (`open_archive`, no-URL/import mode) was the legacy "text + 56dp icon" in both skins; both originals (`archive_empty`) have a dedicated composition. | Layouts (4 files) now draw B: dashed drop-zone card, folder disc, instruction, filled "Choose snapshot file" face, limits, sensitive-archive note; E: calm Zorro mascot, Tip panel, primary face with upload icon, limits. New strings `archive_choose_file`, `archive_import_limits`, `archive_import_tip`, `archive_import_note`, `archive_import_entry_description` (4 locales). `open_archive` stays the ONE clickable/focusable command with the original id, click owner (`onImportArchive`) and visibility owner, now a `ScrollView` so it stays reachable at 320x480@200%; the face `MaterialButton` is non-clickable and hidden from accessibility; the entry is named by the full instruction. `ViewerPresentation.arrangeImportEntry` collapses card/illustration/instruction to the bare choose command beside a displayed snapshot (the original control never hid, so it keeps overlaying the pane) and hides only the decorative illustration in a short pane; `importEntryCap` limits the notices to half the stage while the entry is the pane content. | `ActualViewerSceneHostTest` new `ARCHIVE_EMPTY` scene (collected findings), `ViewerAccessibilityContractHostTest.importEntry...`; the scene run first found two real defects (entry < 48dp at 320x480@200%, Zorro es 150% command below the fold) before the share cap |
| 4 | **VPN compact line lost its polite live region** in both skins and both `layout-w600dp` variants (the pre-reskin `viewer_vpn_compact` announced changes; 7 of the 8 baseline announcements survived). | `webview_activity.xml`, `e_webview_activity.xml` and both `layout-w600dp` copies. | `ViewerAccessibilityContractHostTest.everyBaselineAnnouncementSurvivesInBothSkinsPhoneAndWide`: all 8 baseline live regions, both skins, phone and wide |
| 5 | **Console** card filled the screen for a short log and the last row drew a trailing divider (Opus round 10 L7). | `e_webview_console_dialog.xml`, `webview_console_dialog.xml` (card hugs, Close pinned), `console_divider` id in both item layouts, `WebConsoleRecycleAdapter` hides the last row's divider. Copy (SPEC B-5a) code untouched. | `ActualViewerDialogsHostTest` console: per-bound-row divider rule and hugging height |
| 6 | **Coverage holes**: no wide@200% frame in any viewer matrix; consent dialogs had no phone@200%; no import-entry, debug-prompt or accessibility-contract test. | Added profile 900x600@200% to scenes (own test method, own output dir), dialogs and consent; phone@200% to consent. | counts below |

### Considered and left unchanged (with reasons)

- **E outlined "Cancel" fill in the archive confirmation** is brown (66,53,39) where the original shows the panel colour (38,31,34)
  (pixel-sampled). An experiment that flattened button elevation did not change the pixel, was removed, and the cause (likely a
  focus/state layer in the host frame; not proven) is NOT diagnosed. The consent dialogs' outlined buttons render the panel colour.
- **Info label sits below the dialog title** in the confirmation (the original puts it above the heading); it is the AlertDialog's own
  title region. The original's separate "Route: Tor" icon row is not drawn; the route stays in the bold canonical Route paragraph
  inside the same well. The body paragraph is inside the well because the canonical message is one view.
- **B import note** sits inside the clickable entry card (the original has it outside the dashed card) because the entry is a single
  view whose visibility `WebActivity` owns; a sibling would need a new visibility owner.
- **Debug prompt dialog** is an AlertDialog; the original puts the prompt inline in the Debugger section. Kept (existing owner, three
  answers). Not a SPEC conflict.
- **ExplicitVisitActivity / ArchiveOnlineActivity / I2pVisitActivity** flows are out of scope; shared admission/presentation is unchanged.

### SPEC conflicts

None found. B-3 (forms/JS consent), B-4 (snapshot policy), B-5a (console Copy), B-8, B-12, B-13 owners are unchanged; the new
strings state only existing facts (limits and "scripts stay off, nothing fetched" already stated by `import_mht_intro` and
`archive_import_failed`). No amendment is requested.

## 3. Complete changed/new/deleted manifest against MY initial baseline

Baseline: `P-054-layout-rounds/viewer-baseline-manifest.json` (2229 files). I verified my copy equalled it exactly (2229/2229, 0
differences) before editing. Final set (script `tools/manifest.py`; output `changed-manifest-frozen-run19.txt`, SHA-256
`1d9b2f0271e0c1def3865b2bd0062657d65349c6172bd0a3b5c5d6d0cae8d00f`). **21 files: 20 CHANGED, 1 NEW, 0 DELETED**, all under `app/src`
(no build.gradle, settings, version catalog, Manifest, docs or SPEC input changed):

| Status | Path under app/src | Baseline SHA-256 | Final SHA-256 |
|---|---|---|---|
| CHANGED | `appearanceHostTest/java/crypto/crab/app/purl/ui/web/ActualConsentDialogsHostTest.java` | `f20c945ff61cde1abfd6f51faca6c86e7f7160d3ecc30b64c54e014428e1be7e` | `9f4ef80552a3f435f774cd7386719a0d0af89da29cfd9b4378ee9feaad3c52f5` |
| CHANGED | `appearanceHostTest/java/crypto/crab/app/purl/ui/web/ActualViewerDialogsHostTest.java` | `44558af089ad0ea4f84f3e9944832aae7607155ff151a3d691cc458c49e4bec6` | `a0866b75b42eb3f80659bdaa2360b4b61e1ffaf88b53ded5dcf6e41f1d13c2a5` |
| CHANGED | `appearanceHostTest/java/crypto/crab/app/purl/ui/web/ActualViewerSceneHostTest.java` | `a699cf846c818a81f719b48e165609ec1b2abe6ec437faab49ca716148170657` | `e494cf573ffbd5ccee029b839808563638496073651116de69510e9c90c14db9` |
| NEW | `appearanceHostTest/java/crypto/crab/app/purl/ui/web/ViewerAccessibilityContractHostTest.java` | `-` | `64918c8d0c7090228393a7bbd70a7ec77f2bad327c167dfc4d1b9271df295bc3` |
| CHANGED | `main/java/crypto/crab/app/purl/ui/web/ArchiveLinksController.java` | `85f100f554a584099103f9245175c195600c022b2807948528e60369da5cb54a` | `b73176dcca3ad84c071733e7f644f17829717aebdd7db8f614db6ffc2bec0e7a` |
| CHANGED | `main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java` | `6e74b2ff63c85edfbed0c72d8fec2fa7e03d664ca1c07a4d32aeff536a58ed35` | `13ac54dce469018a811288c8b01fa635c2d08a79d728e7603397148c6c2e0631` |
| CHANGED | `main/java/crypto/crab/app/purl/ui/web/WebActivity.java` | `cca5f25ab7eb7c58707a009c9d1b4e300c9aaf5a483c4dea05fffd95f6cc03b6` | `0017a6e955184fd6abc65bcec4f0d76fb35682fad81aa9a3a3c361e194ee3366` |
| CHANGED | `main/java/crypto/crab/app/purl/ui/web/WebConsoleRecycleAdapter.java` | `99b70900d1c0655971fc101314b8e6b8441c9d44655075e43259e4e55d1449a8` | `a8828290f3b18b4a2048f0c65839758eed7e6e7c1ff4d544d36c4f2bb339cd28` |
| CHANGED | `main/res/layout-w600dp/e_webview_activity.xml` | `2d58e30742af1255c3c388a5cc347b1c6fd6bc20ba317ddf3914e9747677103d` | `4c1af470b9ffd9a19db60f9d9c83ebd93619d3f9674f5af6c3843cb4b076f699` |
| CHANGED | `main/res/layout-w600dp/webview_activity.xml` | `4e0f9e3d96146a45270b17672e57b57e8b8866827c75a111dfed9845c938d50c` | `10197900a391e5c069ba0a51fbdd2f5afbf34a51145b91aa7852aa50f16fa1cc` |
| CHANGED | `main/res/layout/e_webview_activity.xml` | `3852900ff51f9a053c25b53473c7317a118e4f06cad7b13fc539e8e8df4ef3a8` | `661520768267272b8b841910c74a4b72529f6be2b15ab997bf2b9e595eacf852` |
| CHANGED | `main/res/layout/e_webview_console_dialog.xml` | `e46ef013fed3a7c798b4704ec7818f30dcad38901c4fae092b87a650f37915ba` | `28e741a60518b293c1a55d8a560567bddf6f15261775c6d1db84b812ac0090ab` |
| CHANGED | `main/res/layout/e_webview_console_item.xml` | `d3cab0fb25584c18837166d82bea593a78f8e5250b61642e03d0c019c0911a8f` | `dcadd503e6333ec0d8a467688938dbeea796c85fec0596e0c06a6cda4c179a2b` |
| CHANGED | `main/res/layout/webview_activity.xml` | `eef5416a203b8ec31df610539c28ddb14f8e8dc60dd836c2678c3ff7fed0660e` | `5cad3c1bc3b2defcc1853876ea70bf065c2c416ad7a5319e59bf4efb1859add7` |
| CHANGED | `main/res/layout/webview_console_dialog.xml` | `2947f8cd97609ae094a73c243d19eb5ee76a34c20f6fb426a637c9a15233b0b9` | `1eae2f2a6c1cbb19eb39db7bac64304443d2d82e1cf9fbda6e5cdc243002e3ad` |
| CHANGED | `main/res/layout/webview_console_item.xml` | `53ccd324f277b4a2e150d71c9ef9563e39190f74e0166421b19e4ece7230e40f` | `fe2e4e723b86fce4e3796f6a49f7467b567aac8e1ef293342b7a33029320a282` |
| CHANGED | `main/res/values-cs/strings.xml` | `5957f16343536df7dc27702b74189dad2fdab2d50dd2a0abd85cac49420fc339` | `e08592a4b9aeab88c12eefc3c07d5e41a02af74c584ec4ec28aa0b1922f6a2fb` |
| CHANGED | `main/res/values-es/strings.xml` | `572a0891f25852cccadb778ff39c12aea4811a9f28a8d498d82a880a8afeccc8` | `c8b9d38e098cd8f37d5b7bd3eaeb38c99b7f3185e6f16bf2ad0b7006291a2d62` |
| CHANGED | `main/res/values-ru/strings.xml` | `2d1431e3f235d20b85d76845bab1dbc418a698006245abd55ce5d3aa0890ed52` | `fe57496106ec2c1f28596e7b20e91c6bfcbb433147146c7011d47aa84162ab47` |
| CHANGED | `main/res/values/appearance_ids.xml` | `3981ea6fd0ee5ea92faa22af3a4ce18dff25051c099ad35d2d4dea2fa0c82e90` | `69e1e5479013a00bf3df15c46635bec4bef596045648243a1f041ee9dcb01dab` |
| CHANGED | `main/res/values/strings.xml` | `e0624a6f22ab7e76744882d61ff571a395a3df51937b3ab45343025d96732fac` | `cc8f4dc294c385cecc9aab8f8e96080feffd36a39f758ff1bf6c0308d0d888b9` |

Combined digest over the 21 `path:sha256` lines: `f3bf5020682519bb426d81d746980c5a3a2feba52f91815e82d7b816109cbe50`.
Exact unified patch against the baseline content (every baseline hash matched the worktree file I diffed): `viewer-cycle1.patch`
(927 lines), SHA-256 `637cd6539db337344107b48b6c2e91c8722b1ee2b113dd4699a220c7053fad20`.

Guarded shared inputs, unchanged from the baseline hashes: `docs/SPEC.md` (`7ec1abf4ad60...`), `docs/ARCHITECTURE.md`, `AGENTS.md`,
`app/build.gradle`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`. This handoff file is the only other file I wrote
outside `app/src` and `.scratch/`; it is not an input to any check.

**Frozen identity of each check.** Production sources (`app/src/main`) are byte-identical in every run listed below from run 14 on
(verified by comparing the manifests: the only file that differs between `changed-manifest-frozen-final.txt` (run14),
`...-after-run14`, `...-after-run15` and `...-run19` is `ActualViewerSceneHostTest.java`). The scene test file changed twice between
runs (2px scroll-boundary tolerance, then the recorded open wide@200% limits); runs 16-20 and the assembly/lint used the final test file
except run 14 (first version) and run 15 (tolerance only). Debug APK (not installed, not distributed):
`app/build/outputs/apk/debug/app-debug.apk` SHA-256 `514f5fc420a4a2c6fb333bb097ac8b12ce69610df6740c875adcdbf1544e2311`
(built from the identical production sources).

## 4. Commands, results, frames, coverage

All Gradle ran from this copy through the pinned wrapper `P-054-layout-rounds/parallel-host-gradle.sh` (offline JDK25/SDK/Go 1.26.9/NDK29,
1 worker/2 GiB, shared flock). Appearance host tests used `-PpurlAppearanceHost=true :app:testDebugUnitTest` with exact class/method
filters. No full JVM batch, release build or unrelated Activity run (no shared-global change was made).

### Final passing checks (source-matched XML under `runN-results/`, logs `runN-*.log`)

| Run | Command filter | Result (XML) | Frames |
|---|---|---|---|
| run16 | `ActualViewerDialogsHostTest`, `ActualConsentDialogsHostTest`, `ConsoleCopyHostTest`, `ViewerAccessibilityContractHostTest` | `BUILD SUCCESSFUL`; 1/1 (45.0 s), 1/1 (49.8 s), 6/6, 2/2, 0 failures/errors | dialogs 4 loc x 5 profiles x 4 skin/mode x 8 scenarios = **640**; consent 4 x 5 x 4 x 7 = **560** (`run16-frames/`) |
| run19 | `ActualViewerSceneHostTest.viewerScenesAllocateBodyAndKeepRecoveryReachable` | `BUILD SUCCESSFUL`, 1/1 (217 s), **0 first-frame findings** | 4 loc x 6 profiles (phone, 130%, 150%, 200%, 320x480@200%, wide) x 4 x **16** scenes = **1536** (`run19-frames/`) |
| run20 | `...wideLargeTextScenesKeepRecoveryReachable` | `BUILD SUCCESSFUL`, 1/1 (65 s); **64 recorded OPEN limits** (below) | 4 x 1 x 4 x 16 = **256** (`run20-frames/`, `open-wide-font200-first-frame-limits.txt`) |
| run17 | `:app:assembleDebug` | `BUILD SUCCESSFUL` | APK above |
| run18 | `:app:lintDebug` | `BUILD SUCCESSFUL`: **0 errors, 1041 warnings** (`lint-results-debug.txt/.xml`; I did not diff the warnings against a baseline run) | - |

Frames: scenes = PAGE_READY_TOR/DIRECT, TOR_CONNECTING/BLOCKED/LOAD_PENDING, JS_CHOICE, ARCHIVE_RECOVERY, **ARCHIVE_EMPTY (new)**, I2P_x5,
INSPECT_OPEN/PAUSED, DETAILS_OPEN_BLOCKED; dialogs = console, console-empty, save, save-i2p, info, legacy-unused-delete, archive-links,
archive-confirm; consent = js, i2p-js, forms, native-js, native-js-private, onion, **debug-prompt (new)**. Locales en/cs/es/ru; Clear and
Zorro; light and dark. Consent/dialog profiles: phone 411, phone 200%, compact 320x480@200%, wide 900x600, **wide 900x600@200% (new)**.

### Open limits found by the new wide@200% frames (NOT fixed; reported, not hidden)

`open-wide-font200-first-frame-limits.txt` (64 lines): in the 900x600dp / 200% text window, **Inspect (debugger) side pane**: Step, Drop
and Run (16 each = every locale/skin/mode of `inspect_paused`) sit below the task bar (e.g. Step bottom 1251px vs bar 1022px) and 4 cells
leave the page under its share; **shared I2P panel**: `i2p_visit_load_reason` (4) and `i2p_visit_notice` (8) begin below the first
frame. Everything is reachable by scrolling the pane (no clipping of data), but the commands are not in the first frame. Fixing this
means reordering the Inspect arrangement at wide+large text (`arrangeInspectorCommands/Sections`), which I judged too large to verify in
this cycle; the wide@200% test asserts that ONLY these four scene categories report such findings.

### Failures and superseded attempts (all kept)

- `baseline-run.log` / `run1-dialogs.log` / `run3` / `run5` / `run8` queued attempts were cancelled by me before Gradle compiled
  (shared lock queue; sources changed again) - notes `*.NOTE.txt`, `superseded/`. **No pre-change baseline test run exists.**
- `run1b-dialogs-a11y.log`: BUILD FAILED, 3 failures on the then-current source: (1) `debug-prompt` consent case - real defect:
  Russian "Запустить все, выключить отладку" split "выключить" at 320x480@200% although it fits (314 <= 392 px); fixed by
  `wholeWordsUnlessTooLong`; (2)-(3) my accessibility test lacked `setAppLanguage` (test bug).
- `run2` (dialogs): 15 findings, all my own over-strict "every row is bound" assertion (RecyclerView virtualization); test corrected.
- `superseded/final-attempt1/run9`: scene test compile error (my test variable clash). `final-attempt2/run12`: 18 real ARCHIVE_EMPTY
  findings (entry < 48dp at 320x480@200% in every locale/skin; Zorro es@150% command below the fold) -> notices cap
  (`importEntryCap`). `run6`: a real structural defect in my first import-entry plan (`open_archive` is inside the page pane; treating it
  as a state panel would have hidden the pane and the entry) -> reverted. `run14`: 2 findings, 1px layout rounding -> 2px tolerance.
- "Fails before" evidence exists only where an executed run failed on the real defect (debug-prompt word split, the three ARCHIVE_EMPTY
  defects, my plan error). The archive-confirmation framing, VPN live region, console hugging and divider assertions were never run
  against the old source; they would fail by construction (new ids/attributes absent) but that is inference.

### PNGs I opened (current) and the originals they were compared with

Originals (read-only, `.scratch/design/...`): B `viewer__phone-light`, `archive_empty__phone-light`; E `viewer__phone-dark`,
`archive_open_online__phone-dark`, `archive_empty__phone-dark`, `viewer_console__phone-dark`, `viewer_js_consent__phone-dark`.
Current: `run1b-frames/{zorro-dark-en-phone,clear-light-en-phone}-archive-confirm`, `{zorro-dark-en-phone,zorro-light-ru-compact320x480-font200}-console`,
`clear-dark-es-font200-save`; `run2-frames/actual-viewer-dialog-renders/zorro-dark-en-phone-archive-confirm`,
`actual-consent-renders/{zorro-light-ru-compact320x480-font200-debug-prompt,zorro-dark-en-phone-js,clear-light-ru-font200-native-js-private}`;
`superseded/run5-frames/actual-viewer-dialog-renders/{zorro-dark-en-phone-console,clear-light-ru-compact320x480-font200-archive-confirm}`;
`superseded/final-attempt1/run9-frames/.../{zorro-dark-en-phone,clear-light-en-phone}-archive_empty`, `zorro-dark-en-phone-page_ready_tor`,
`clear-light-en-phone-inspect_paused`; `run14-frames/.../{clear-light-en-phone,zorro-light-ru-compact320x480-font200,zorro-dark-es-font150}-archive_empty`,
`clear-light-en-phone-tor_blocked`; `run20-frames/.../{zorro-dark-en-wide-font200-inspect_paused,clear-light-en-wide-font200-archive_empty}`.
Judgement from those frames: the archive confirmation, import entry (both skins), console, consent and debug prompt follow the originals'
hierarchy/typography/colour/assets; remaining visible differences are listed in section 2. Not compared pixel-for-pixel; most skin x
mode x locale x profile frames were checked by assertions, not by eye.

### Coverage gaps and host limits (honest)

- **B "Choose snapshot file" button icon**: asserted present (`MaterialButton.getIcon() != null`) but NOT drawn in the host frame (the
  Zorro face and every other B filled button draw theirs); host raster artifact suspected, device unverified.
- The Inspect Step/Drop/Run, I2P first-frame limits above; wide@200% archive entry shows the label wrapping to two lines.
- E dock Inspect badge "37" overlaps the icon at 200% (seen in the wide@200% frame); not addressed.
- No real WebView, route, native Tor/I2P, SAF, TalkBack speech, focus/keyboard traversal, IME, rotation/process death, device insets or
  scrolling-gesture evidence. Dialog text hierarchy was asserted on fixtures that mirror `WebActivity`'s builders (the Activity cannot
  start without native engines); the production presenters/binders (`ViewerPresentation`, `ArchiveLinksController`, `ConsoleCopy`,
  `WebConsoleRecycleAdapter`) are the real classes. Finding 2a is an example where such a mirror had diverged from production.
- Window-secure/`FLAG_SECURE` behaviour of the new dialogs was not host-asserted (unchanged `ScreenCapturePolicy.showDialog` calls).

## 5. Implementer correction check (no independent review, no score)

Checked against the inventory above and the task list: every control and owner in section 1 is untouched in behaviour; the only edits to
production Java are presentation (`ViewerPresentation`, `ArchiveLinksController` framing, two dialog-decoration calls in `WebActivity`,
console divider in the adapter); no listener, intent extra, consent state, lease, capture, clock, debugger or retirement code changed.
Console Copy (B-5a) code is byte-identical (`ConsoleCopy.java` unchanged; `ConsoleCopyHostTest` 6/6 still passes). Live regions now
8/8 of the baseline set in both skins. Logos/illustrations: the Zorro mascot and spot/stop assets already in the viewer remain; the import
entry gained the calm mascot (E) and folder disc (B). New text is localized in en/cs/es/ru. Known remaining deviations from the originals
are in section 2 ("Considered and left unchanged") and section 4 (open limits, host artifacts). I did not reach everything in the
Opus round 10 list that concerns this Activity (Zorro Cancel fill, route icon row, Inspect first-frame at wide@200%, I2P panel first
frame); these are for the reviewer to weigh.
