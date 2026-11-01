# P-054 layout round 6 (Sonnet 5.5, medium) — implementation handoff

> **Preserved intermediate packet (round 6 pass 1).** Source digest `d1f5e479…c20c`, logs/XML `round6-intermediate-*`, renders `round6-intermediate-frozen/`, source `round6-intermediate-source-snapshot.tar.gz`. The completed pass is `sonnet-round6.md`.

Claude Code owned design, implementation and host validation. **Not a score, not acceptance, not runtime.** Host only (JVM/Robolectric renders, assembly, lint,
test-APK packaging). No emulator/phone/ADB/install/instrumentation/`test-local.sh`/native probe, no agent spawn, no commit/reset/checkout/stash/branch, no SPEC or
original-reference edit. Floors unchanged: B >= 8.4, E >= 8.3. Prior actual scores: R1 7.0/6.5, R2 7.3/7.0, R3 7.7/7.4, R4 7.9/7.6, R5 8.0/7.9 (all REWORK;
[Opus 5 verbatim](opus-round5.md)). **Two human choices are pending and unanswered** (below), so this is an independent packet, not a full pass.

## 1. Correction map to Opus round 5

| Finding | Source cause / counterexample | Change | Evidence |
| --- | --- | --- | --- |
| F1 B compact nav wraps, hides result | `Flow` chain + wrap-content labels | `AppearanceActivity.compactDestination`: at fontScale >= 1.3 on phones the 4 destinations are one icon row (label = content description + tooltip; checked item stays tonal; empty label `maxLines=0`) | new `assertNavigationFits` (all locales/skins/profiles, Clean+Home): same row, >= 48dp, bar <= 20-22% of height, first URL line above bar, first Share action above bar except 320x480@200% (long URL fills the viewport; reached by scrolling — stated). Images `clear-light-ru-3`, `clear-dark-en-3` |
| F2 Inspector | pre-skin switch/buttons, filled Run | Row retitled "Pause new requests" + hint stating time never sends/drops (4 locales); Step/Drop/Run all outlined; B `inspector_sections` control (Debugger/Console/Requests) jumps the single scroll (nothing hidden, to keep device-test visibility); duplicate inner "Network details" heading removed; fixture sets the Inspect title; new `INSPECT_PAUSED` scene (production controls, synthetic queue values) with Response visible | `clear-light-en-phone-inspect_paused`, `zorro-dark-en-phone-inspect_paused` |
| F3 JS pill | premise withdrawn | `viewer_scripts_pill` click -> `native_forms_javascript.performClick()` (same listener, same `showNativeScriptExplanation(true)` guards; `configureViewer` unchanged); pressable only while `updateNativeFormsNotice` shows the notice; B chevron only then | fixture assert `isClickable == !archive`; [correction](round6-compatibility-correction.md) |
| F4 Archive recovery | status reused button label | neutral `archive_recovery_not_shown` (both status call sites); icons; existing Import command surfaced (`archive_import_again` -> `open_archive.performClick()`). **No cancelled wording/state** | `clear-light-en-phone-archive_recovery`, `zorro-light-es-phone-archive_recovery` |
| F5 Consent | single `setMessage` | `ViewerPresentation.nativeFormsConsentView`/`consentFacts`: lead + 3 icon facts (4 locales); JS-enable dialog = explanation lead + warning fact; `R.id.consent_body` content description keeps the original sentence. Host test now uses the production builders (no mirrored text); new `native-js`, `native-js-private` consent renders; androidTest lookups adapted (`I2pOwnedTlsDeviceTest`, `NativeFormForwardingTest`) — not run | `clear-light-en-phone-forms`, `zorro-light-ru-compact…native-js-private` |
| F6 fixture hid forms notice | l.117 | notice shown for every non-archive scene (production rule) | scenes/caps pass |
| F7 details over blocked | empty white page pane, duplicate heading | page pane hidden over state scenes; heading removed | `clear-light-en-phone-details_open_blocked` |
| F8 two red reasons | fixture appended route timeout | removed from fixture | `…tor_blocked` |
| F9 Raw Delete | filled red | B red text button (`B.ThemeOverlay.BtnDangerText`) | `clear-light-en-phone-raw` |
| F10 E Send | order/duplication | item first; repeated title and route badge omitted in Zorro pre-start | `zorro-light-en-phone-send-setup` |
| F11 | Retry/Close icons | declared in layouts; host raster did not draw MaterialButton icons, so a host-only aid places the same drawable (production unchanged). Dense compact bar drops icons so labels stay complete | compact ru image |

Additional: host fixture `resolveButtonIcons` is a raster aid only. Compatibility record corrected; original kept (banner only).

## 2. Identity and results (sequential, JDK25, offline, `--no-daemon --max-workers=1 -Xmx2g`, Go pin; `round6-chain.sh`)

- Source manifest 1132 files: `.scratch/P-054-layout-rounds/round6-final-source-manifest.sha256`; digest `d1f5e479abe78c43f05bb04645f0ac1fc7c436aa432ef94676d98088c379c20c`; re-verified after the chain (unchanged). Round-5 digest `bbd48b46…8ffb5` verified before edits; its snapshot is `round5-final-source-snapshot.tar.gz`; `round5-frozen/`, round4/intermediate packets untouched.
- APKs (`round6-final-artifact-sha256.txt`): debug `a736e0db…a7f0`, release-unsigned `5663e6fb…1ca7f`, androidTest (packaging only) `f09f28fb…9689`.
- Focused host 40 tests/15 classes, resource 4, ordinary **1260/110 classes**: 0 failures/errors/skips. Debug, release, androidTest packaging exit 0. Lint 0 errors, 919 warnings (924 before). No diagnostic-source strings in debug/release DEX; `git diff --check` clean.
- Frozen renders `round6-frozen/`: 960 scene / 64 Saved / 288 consent / 1024 Library / 385 secondary / 240 core / 192 route-sheet / 1344 resource.
- Failed/intermediate attempts kept: `round6-core1..4.log` (core: row-wrap failure at 320x891, then the 320x480 first-action assertion that was legitimately scoped), `round6-scene1..3.log`, `round6-focused1/2.log` (all pass; they drove the icon-aid, compact-button and consent-padding fixes).

## 3. Images inspected (full size)
B Clean ru compact, B dark en compact; viewer `clear-light-en-phone-{inspect_paused,tor_blocked,details_open_blocked,archive_recovery}`, `clear-light-ru-compact-tor_blocked`, `zorro-dark-en-phone-inspect_paused`, `zorro-light-es-phone-archive_recovery`; consent `clear-light-en-phone-forms`, `zorro-light-ru-compact-native-js-private` (before the padding fix; not reopened); Library `zorro-light-en-phone-send-setup`, `clear-light-en-phone-raw`; originals B/E `viewer_inspector`, B `archive_recovery`. Locales en/ru/es; phone and compact only. **Not opened:** wide, cs, most dark, E Light Parchment, most other scenes.

## 4. Not done / limits (honest)
- Paused-queue list with "Next" marker: no read-only queue snapshot exists in `RequestDebugger` (only head/count); not invented.
- E masthead glyphs ("✓ …"), E mascot size, E chevron on the pill, E Step/Drop/Run icons not drawn in the host, centred consent heading, Saved search icon/duplicate topic/seconds, Sharing-servers radio state: untouched.
- Compact Retry on 320x480@200% is a 3-line pill; forms-consent facts at 320dp re-rendered but not re-viewed.
- No runtime: dialogs, scroll-jump segmented control, pill click, insets, TalkBack unrun; androidTest edits compile-packaged only.

## 5. Pending human decisions (not inferred)
1. Saved cards: single overflow with confirmed Delete (templates) vs keep the additional direct Delete. **Direct Delete kept.**
2. Archive recovery: neutral heading + Import again (done) vs first proposing a cancelled-state fact. No cancelled state added.
Opus6 (last scored cycle) should start only after these are answered.
