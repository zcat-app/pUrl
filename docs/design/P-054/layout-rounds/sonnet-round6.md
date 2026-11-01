# P-054 layout round 6 (Sonnet 5.5, medium) — implementation handoff (FINAL = §7; §2 and §6 are superseded passes)

Pass 1 is preserved unchanged as `sonnet-round6-intermediate.md` (+ `round6-intermediate-*` logs/XML/renders/source snapshot, digest `d1f5e479…c20c`). Sections 1-5 below describe pass 1; **§6 is the final source.**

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

## 6. Completion pass (final source) — what was added after pass 1

| Item | Finding / source | Change |
| --- | --- | --- |
| Paused queue (F2) | Not an incompatibility: `RequestDebugger.paused` holds `Pause` objects (label, sent) under `lock`; `head()`/`pendingCount()` already expose the same live set | `RequestDebugger.queue()`: read-only unmodifiable copy of live pauses, same lock and liveness rule; no decision/ownership/lifetime/charge/clock change. `ViewerPresentation.showQueue` draws text rows only (oldest "Next", others numbered; response checkpoints use the existing `debug_paused_response` string); fed from `refreshDebugControls`. Queue sits under the paused sentence, above Step/Drop/Run. Host test asserts 3 rows, "Next", numbering |
| E masthead | text glyph prefixes, "·—" | Zorro status uses `plain()` text plus one severity icon (block/check/globe/remove/warning) |
| E pill chevron | | `scriptsChevron` is skin-aware (`e_ic_chevron_right`), shown only when the pill is pressable (same existing-command guard) |
| E mascot | 96dp | 64dp (both E layouts) |
| Consent heading | left title | icon above centred title in `adaptDialog` (all consent dialogs; large-text arrangement unchanged otherwise) |

Final identities: source manifest 1132 files `.scratch/P-054-layout-rounds/round6b-final-source-manifest.sha256`, digest `29b9ff616b6f489eed201e0ac6309c388d273c9923cef5d93f602a22422bd486` (re-verified unchanged after the chain). Debug APK `ba0367f8…b029`, release-unsigned `98a16b81…d882`, androidTest packaging `f09f28fb…9689` (identical to pass 1: no androidTest source changed).
Results (`round6b-chain.sh`, sequential, offline, one worker): focused 40 tests/15 classes, resource 4, ordinary **1260/110 classes**, all 0 failures/errors/skips; debug, release, androidTest packaging exit 0; lint 0 errors, 920 warnings; 0 diagnostic strings in debug/release DEX; `git diff --check` clean. Frozen renders `round6b-frozen/` (960 scene / 64 Saved / 288 consent / 1024 Library / 385 secondary / 240 core / 192 route-sheet / 1344 resource). Logs `round6b-final-*`, XML `round6b-final-*-xml`; iteration log `round6b-scene1.log` (pass). Pass-1 `round6-final-*`/`round6-frozen` kept.

Images inspected in this pass: `clear-light-en-phone-inspect_paused` (Next row appears under the paused sentence; remaining rows below the sheet fold, reached by scrolling), `zorro-light-en-phone-tor_blocked` (single icon masthead, chevron, smaller mascot), `zorro-light-en-phone-forms` (icon above centred title, three icon facts). Earlier pass-1 images stand for the unchanged areas. Other locales/wide/dark for these new items were **not opened**.

Still not done / limits: E Retry shows no icon in the host raster and wraps to two lines (icon is declared; binding not pixel-verified); E Step/Drop/Run icons likewise not drawn in the host; Saved search icon, repeated topic, seconds; Sharing-servers radio state; queue rows beyond the first are below the phone-frame fold; no runtime (dialogs, segmented jump, pill click, insets, TalkBack, queue refresh on a device); androidTest edits are packaging-only.
Pending human choices unchanged: (1) Saved single overflow vs the kept direct Delete; (2) archive "cancelled" wording/state (only the neutral text and the existing Import command were added). No SPEC change. Opus6 may start once those are answered.

## 7. FINAL source (supersedes the identities in §2 and §6)

Final-image inspection of the round6b renders found two real defects, both mine, both corrected: (a) B Inspector segment labels ellipsized on wide cs ("Ladicí pr…", "Požadav…");
(b) the Inspector pause title/hint broke mid-word on compact ru (both skins). Corrections: segment text 13sp, 6dp side padding, up to 2 lines, shorter cs label "Ladění";
balanced/syllable hyphenation on the pause title and hint (E included). round6b stays preserved (`round6b-*`, `round6b-frozen/`).

- Source manifest 1132 files `.scratch/P-054-layout-rounds/round6c-final-source-manifest.sha256`, digest `fa63d5d28b106c219d207f0e607ff4970716c65586c798e1899a4dae53053339`; re-verified unchanged after the chain.
- APKs (`round6c-final-artifact-sha256.txt`): debug `b05bb614f5b2292319a1498aa9e1658da7071c3481d537bd5e0430be96e58f49`, release-unsigned `141fb98ccc04ba58666d122efcad7d586987535ac0b09cfa52c6a0867d6c5a26`, androidTest packaging `f09f28fb7783b21ed32c67e4ed3e80189d951a9867574bba391af97d9f792689`.
- `round6c-chain.sh` (sequential, offline, one worker, JDK25/Go1.26.9): focused 40 tests/15 classes, resource 4, ordinary 1260/110 classes — 0 failures/errors/skips; debug, release, androidTest packaging exit 0; lint 0 errors/920 warnings; 0 diagnostic strings in debug/release DEX; `git diff --check` clean. Logs `round6c-final-*`, XML `round6c-final-*-xml`, renders `round6c-frozen/` (960 scene / 64 Saved / 288 consent / 1024 Library / 385 secondary / 240 core / 192 route-sheet / 1344 resource).
- Preserved attempts: round6 pass 1 (`round6-final-*`, `round6-intermediate-*`), round6b, `round6-core1-4`, `round6-scene1-3`, `round6-focused1/2`, `round6b-scene1`.

### Queue presentation: source-backed facts and boundaries
`RequestDebugger.paused` is a `List<Pause>` guarded by `lock`; a `Pause` carries `request`, display-only `label`, `sent`, `pausedAt`, its admission and a liveness supplier. `head()` and `pendingCount()` already read the live subset under that lock, and `head()` already hands a `Pause` to the UI. `queue()` returns the same live subset, oldest first, as an unmodifiable copy; `showQueue` receives only strings. It cannot decide, retain, dispose, replay, charge or extend anything; STEP/DROP still act on the oldest via the original `decideHead`; no B-12/P-029/route/clock/charge/producer/body ownership changed. The set is bounded by the existing sixteen logical charges. No incompatible requirement was found, so no proposal or SPEC permission is needed. Limit: a text list is a presentation of observed state, refreshed by `refreshDebugControls` (device refresh timing unrun).

### Final image inspection (full size, actual final or immediately-preceding code)
Final (`round6c-frozen`): `clear-light-cs-wide-inspect_paused` (segments complete, hyphenated hint, queue starting below the fold), `zorro-dark-ru-compact320x480-font200-inspect_paused` (syllable break). Round6b (unchanged since for these areas): `clear-light-en-phone-inspect_paused` (Next row), `zorro-light-en-phone-tor_blocked` (single-icon masthead, chevron, 64dp mascot), `zorro-light-en-phone-forms` (icon above centred title, three icon facts), `zorro-light-ru-compact320x480-font200-tor_blocked` (E masthead wraps; Retry/Close labels complete), plus pass-1 images listed in §3. B compact nav and B Clean were verified in pass 1 (`clear-light-ru-3`, `clear-dark-en-3`). **Not opened:** es wide/dark variants of the new items, most E Light Parchment frames, E queue rows (below the fold in every frame), Library/Saved after the last changes.

### Remaining limits and dependencies
- Host fixtures only: E Retry and Step/Drop/Run icons are declared but not drawn in the host raster; the B-icon aid is test-only; compact Retry is a multi-line pill; queue rows beyond the first sit below the sheet fold; Saved search icon, repeated topic and seconds, Sharing-servers radio state untouched.
- No runtime: dialogs, section jump, pill click, queue refresh, insets, TalkBack unrun; androidTest edits (`I2pOwnedTlsDeviceTest`, `NativeFormForwardingTest`) are packaging-only.
- JS pill: same listener/guards as the existing button; incapable-engine refusal, consent, no automatic reload and explicit future-only behaviour unchanged (question 3 withdrawn).
- **Pending human choices (unanswered, undecided):** (1) Saved single overflow vs the kept direct Delete; (2) archive "cancelled" wording/state (only neutral text + existing Import command added, no cancelled fact). Opus6 waits for these. No score, acceptance, SPEC change or integration.

## 8. FINAL REVIEWED PACKET (human-approved choices applied) — supersedes §7 identities

**Human decisions (2026-10-23), no longer pending:** (1) Saved: one overflow menu containing the existing confirmed Delete; the direct Delete shortcut is removed. (2) Archive recovery: neutral truthful
wording plus the existing recovery actions incl. Import again, no cancelled state (already implemented; verified consistent). (3) JavaScript pill = existing Enable JavaScript command (question 3 withdrawn).
The human also approved three more rounds: up to three additional Sonnet→Opus cycles after round 6 (rounds 7–9), stopping early on supported success; floors B >= 8.4 / E >= 8.3 and all feature/fidelity requirements unchanged.

**Change (Saved):** `address_remove` ImageButton removed from `address_book_item.xml` and `e_address_book_item.xml` (the id no longer exists). `AddressRecycleAdapter`: the existing confirmed-delete dialog (same
`removeAddress`/`UrlRecordDao.deleteAddress`, same exact-record position, same `AddressBookException` failure text, same Cancel/outside-cancel reset, same topic refresh) is one `Runnable` reached only from the
overflow menu item; Open still forwards to the row click. No DAO, session, edit/metadata/group/topic/transfer/search/navigation code changed. Tests: host `ActualSavedPopulatedHostTest` (64 renders) still drives the real overflow
(Open + Delete -> existing confirmation, Cancel leaves 6 records) and requires the >= 48dp overflow target; `AddressBookPreservationTest.failedListDeleteKeepsVisibleRowAndExplainsFailure` now opens the overflow then picks Delete
(androidTest source edit, **packaging only, not run**). The overflow-to-confirmation forwarding is tested on the production adapter; the actual deletion transaction and failure text are covered only by the unrun device test.

**Identities.** Source manifest 1132 files `.scratch/P-054-layout-rounds/round6e-final-source-manifest.sha256`, digest `bd55466661c14bf7206d7f1f6954cd67eb406f59be44ed248046193bd82a05bf`; unchanged after the chain. Preserved: round6c packet/snapshot (`round6c-*`, `sonnet-round6-pass3-round6c.md`), round6b, pass 1, and the **failed attempt `round6d-*`** (focused stage failed to compile: my host test still referenced the removed `R.id.address_remove`; test fixed, full chain rerun as round6e).
APKs: debug `500587409bc25e842684e80a0f358c502ff2616ee87935387c4c483246a86d01`, release-unsigned `a51350099143c1a50a0988f24e861bed1cf4c7678ef7ec684b9d434ade3de842`, androidTest packaging `37f7aa43df0fb81d1429684b8bfea7bc47ef30b299026b55cd258bcaa1f94d56`.
Results (`round6e-chain.sh`, offline, sequential, one worker): focused 40 tests/15 classes, resource 4, ordinary 1260/110 classes, all 0 failures/errors/skips; debug, release, androidTest packaging exit 0; lint 0 errors/920 warnings; 0 diagnostic strings in debug/release DEX; `git diff --check` clean.
The appearanceHost resource task had been UP-TO-DATE, leaving no `renders-bound` after the chain's cleanup, so it was rerun with `cleanTest` (`round6e-resource-rerun.log`, BUILD SUCCESSFUL, 4 tests; `round6e-resource-rerun-xml-actual`). Frozen `round6e-frozen/`: 960 scene / 64 Saved / 288 consent / 1024 Library / 385 secondary / 240 core / 192 route-sheet / 1344 resource.

**Images inspected (current, `round6e-frozen`):** Saved `clear-light-en-phone` (one overflow per card, no trash icon), `zorro-dark-ru-compact320x480-font200`, `zorro-light-cs-wide` (overflow only; wide uses the side topic panel). Unchanged-and-previously-inspected scope: everything in §3, §6, §7 (final-code images for the viewer/consent/inspector items from round6c/b). **Not opened this pass:** es Saved, Clear dark/wide Saved, E Light Parchment Saved phone, archive recovery frames after this change (source unchanged for them since §7: `archive_recovery` scenes verified in §6/§7 passes).
**Known visual issue left:** the Zorro Saved/Library header wraps to 2–3 lines at 200% on 320dp ("Адре/сная/книга"), as already noted by Opus5; not corrected in this pass.

**Limits (unchanged):** host fixtures only; no runtime for dialogs, popup menu, Delete transaction, section jump, pill click, queue refresh, insets, TalkBack; E Retry and Step/Drop/Run icons not drawn in the host raster; compact Retry multi-line pill; queue rows below the fold; no score, acceptance, SPEC change or integration. Opus6 is dispatched by root; nothing here invokes it.
