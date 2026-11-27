---
id: P-065
title: Implement the approved themed Settings sections
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md]
design_refs: []
---

# P-065: Implement the approved themed Settings sections

## Approval and acceptance

The owner approved Settings proposal v2 on 2026-11-24: `.scratch/settings-proposal-20261124-v2/index.html`. Implement both skins and all four languages; show actual native-host previews before independent review. C01 stays deferred. No network, emulator, phone or ADB work in this implementation step. No integration or release.

- Seven landing entries grouped into Connection and App; Guide/About/Exit in a themed bottom sheet.
- Focused Browsing, Appearance and Screen protection pages; Language in a sheet. Keep Back, independently remembered modes, deferred safe-boundary activation, write failures and all screen-protection warnings.
- Appearance has subtly striped radio tables; Zorro's guidance comes first. Stripes never identify selection.
- Contextual Info uses section widgets, separate themed surfaces and reachable Close. Full existing warnings/caveats remain available.
- Sharing servers keeps exact draft/validation, effective addresses, explicit atomic Save/Restore, saved feedback and the existing Zorro saved composition. Use a real Official/Custom selector, contextual Info and the approved short groups.
- Preserve approved Nym child screens and feature/routing/consent owners unchanged.

## Analysis and approach

Current SettingsActivity binds preference listeners and owns asynchronous appearance persistence, process observers and screen-protection status. SharingServersActivity owns its bounded draft, asynchronous file reader/writer and process-wide save gate. The long mixed hierarchy is the presentation problem; neither owner needs replacement. Compose new scoped native presentation components, reuse existing field instances and their filters, and retain the existing write/admission callbacks. Keep internal Settings page state separate from preferences. Opening/dismissing sheets must never save, start a route or replay work.

The alternative of copying the old UX worktree would overwrite current Nym integration; avoid it. Replacing persistence/controllers would create unrelated risk. Scoped surfaces avoid changing other already approved screens.

Risks: Radio rendering must not trigger writes; closed/recreated sheets must retain only UI state; full descriptions must not be lost when split; server selection and successful-save feedback must follow actual owner state; pending/failure controls must keep working; old fields must retain invalid pasted port text and length bounds. Nym baseline source hashes are recorded in `.scratch/settings-implementation-20261124/baseline.json`.

## Implementation and validation plan

1. Add scoped native Settings pages/sheets and localized copy, approved illustrations and colours. Retain feature listeners/owners.
2. Recompose Sharing servers around its original fields and save state; preserve all negative/failure/pending behavior.
3. Add focused host coverage for navigation, radio semantics, exact warnings, no-write sheet dismissal, selection and recreation. Reuse current persistence tests. Compile instrumentation sources; assemble debug and run scoped lint offline.
4. Capture actual native-host screens/dialogs at normal/200%, both skins and light/dark; all four locales. Check rendered text/targets and contrast. These are not device/TalkBack proof.
5. Show resulting previews and wait for explicit approval. Independent review remains pending; run no reviewer before that approval. Runtime gates remain separately scoped.

## Verification and completion

See the [local integration record](#local-integration) for the final review and
the verification scope. Earlier checkpoints retain the evidence for their own
source and artifact identities.

## Implementation checkpoint — 2026-11-24

The approved pages, sheets, contextual Info and server compositions are implemented in native Android views. Presentation is scoped to Settings; global skin tokens, Nym child pages, network/routing/consent and storage implementations are unchanged. Existing Clear wide navigation is retained. The original input widgets retain their limits, native selection, invalid pasted port text and save gate. The two existing appearance failure/replacement regression classes moved to the Settings host source group; the general appearance opt-in still includes them.

Focused host validation passed 65 tests: 6 presentation/state tests plus 59 retained appearance/server persistence and policy checks. This includes one deferred notice on Appearance with the global notice retained on other pages, exact warning sentences in every locale, visible/painted Back, the restored comic Save outline, actual selector entry, invalid input, recreation, independent modes and failed/asynchronous appearance saves. Initial assertion failures (sentence grouping and object identity), the duplicated pending notice, and build/lint failures are preserved separately in the local evidence.

- Debug assembly: PASS, with the existing optional native Nym build enabled using already available offline inputs.
- Android instrumentation-source compilation: PASS; instrumentation was not run.
- Debug lint: PASS, 0 errors and 1,200 warnings. This is not a claim that the warning backlog is resolved.
- Fresh native-host previews: 18 approved surface/state variants, both skins, light/dark, all four locales and 100/200% text. The gallery distinguishes approved drawings from native-host windows and includes scrolled states. Dialog images composite the actual native window over its dimmed Activity. A capture-only drawable settling step avoids recording intermediate radio animations.
- All 60 new localized keys have matching membership in the four locale resources. Nym Settings Java and both layouts retain their baseline hashes. SPEC was not edited.

Evidence, source hashes, APK receipt, logs and native preview gallery: `.scratch/settings-implementation-20261124/`. This local evidence is not available in a public clone. Initial SDK selection was missing the already installed 37.2 platform; it was linked locally without downloading. Stale generated NDK metadata was preserved locally and regenerated against the selected r29 installation, without deleting source or review evidence.

Resulting-preview approval is pending. No independent reviewer has started. API30/current device/runtime and installed-TalkBack acceptance remain pending after the approval/review gates; no emulator, Nokia, ADB, network checks, commit, integration, push or release occurred. C01 remains deferred. Ticket remains in progress.

## Authorized fidelity corrections — 2026-11-24

The owner requested fixing all leftovers from `.scratch/settings-fidelity-audit-20261124/REPORT.md`. Correct D01–D10, F01–F04 and G01 together, without replacing persistence/routing owners or reducing input admission. Restore the existing server-mode summary and known-name count within their respective navigation rows; restore one Zorro live region and short-window/IME Save placement. Restore approved header/divider/switch/form/modal/saved typography and composition. Keep the earlier scripts-off safety advice available in Code Info rather than deleting it for drawing parity. Remove the stale “below” reference in scoped provider Info while retaining all warning meaning. All four locales are included. Retain unchanged Nym screens.

Add native fidelity assertions for the corrected properties and actual Official saved state, then capture all approved surfaces and true Info bottom states at normal/large text. Compare matching data, check all four locales and preserve old evidence. Show corrected actual previews before independent review. Host checks only; C01 deferred, no emulator/phone/ADB/network operations. No new review or integration is authorized by this implementation step.

## Fidelity correction checkpoint — 2026-11-24

All confirmed D01–D10, F01–F04 and G01 items have implementation corrections and
scoped host evidence in `.scratch/settings-fidelity-fixes-20261124/closure.md`.
The existing server-mode summary and accepted-name count are within their own
navigation rows. Zorro feedback has one visible polite live-region owner. The
server Save area uses the original short-window criteria against actual root
height. Original fields, invalid pasted text, validation, explicit atomic saves,
recreation and appearance write/failure ownership remain covered.

Native fidelity checks cover the masthead, five row separators, painted switch
geometry/tick, Clear pending card, selector corners, external field labels and
accessible errors, full Info reading width, separate Close footer, saved provider
visibility, action spacing and short/tall window adaptation. Clear's original
EditTexts are reparented directly to avoid a reproduced Material 1.14.0 null-hint
measurement crash; the existing Activity error-row path and a scoped native error
accessibility delegate retain validation feedback. Info windows also keep their
contextual accessibility titles. Failed-before logs and the original implementation
are preserved locally.

Final offline validation: 70 tests passed, zero failures/errors/skips; debug assembly,
instrumentation-source compilation and debug lint passed. Lint reports zero errors
and 1,199 existing warnings. Instrumentation was compiled, not run. The final gallery
has 856 native-host images: 19 surface/state keys × 32 top combinations (608), plus
248 bottom states. It covers both skins, light/dark, all four languages and 100/200%
text. Official and Custom saved states are separate. Scroll receipts assert zero
at the top and the true end for every overflowing captured scroller; Language uses
its real Home backdrop. All 64 localized keys have matching four-language membership.
The three approved Nym source/layout hashes match the original baseline. SPEC was
not edited. Lessons are recorded in the Settings section of the design rules.

Resulting-preview approval is pending before independent review. Device/API30/current
runtime and installed-TalkBack acceptance remain separate pending gates. C01 remains
deferred. No emulator, phone, ADB or network operations, independent review, staging,
commit, integration, push or release occurred in this correction pass.

## Resulting-preview approval and independent review — 2026-11-24

The owner approved the corrected native preview batch with “approved”. The approval
covers `.scratch/settings-fidelity-fixes-20261124/index.html` and its recorded
source hashes. A fresh-context Astra 6.2 high review of P-065 Settings and its
connected server/Info/dialog/sheet surfaces is now authorized. Runtime remains
host-only; device/API30/current and installed-TalkBack gates remain pending.
No new UI change, SPEC amendment or integration is authorized by this approval.
The immutable approval/source receipt and review packet are retained under
`.scratch/settings-review-20261124/`. Review result is pending.

## Astra review and verified correction plan — 2026-11-24

Fresh reviewer `/root/p065_settings_review`, `gpt-6.2-astra`, high effort, no
inherited conversation, returned **REWORK** on scoped patch SHA-256
`d18a4d5ed163c0380f2790026783c245e82453ed705afdc2be360fed73be1d3f`.
The complete recorded findings are in `.scratch/settings-review-20261124/astra-review.md`.
All 23 reviewed source hashes matched the approved preview result.

Implementer verification reproduced all four findings with focused native-host
checks: generic Info node name; lost server sheet; Info scroll 652→0 on recreation;
zero painted Clear disabled-outline pixels; and the old Details test dereferencing
a removed label. The device test sources also directly target a hidden mode radio,
expect the removed combined Saved text, and enter protection without its page.
The failing-before XML/logs and immutable source snapshot are preserved in
`.scratch/settings-review-corrections-20261124/`. Enabling the unrelated general
appearance-host source group additionally exposed pre-existing Library test-source
compilation errors; those are preserved, not changed in this Settings slice.

Correction plan: retain the approved visible Info glyph and add contextual localized
spoken names. Save only presentation identity/scroll for open server and Settings
surfaces; restore them after layout without executing a selection, Save or Restore.
Keep exact draft and stored-pair ownership with the existing Activity. Restore
Clear's native Material button background so its existing disabled-state owner can
apply the intended 2dp outline; keep Zorro's own surface. Adapt old Settings tests to
the approved focused pages, native radio rows and visible modal selector, preserving
secure-window, actual input, failure, atomic-pair, deadline and no-replay assertions.
Retain revised Settings regression coverage in the Settings host source group.
No implementation of unrelated Library issues, SPEC edit or runtime operation.

Run focused failed-before/passed-after host checks, affected legacy host tests,
ordinary selected persistence tests, assembly, instrumentation-source compilation
and lint offline. Show resulting previews, including invalid/pending Save, before
any re-review. Device/API30/current and installed-TalkBack gates remain pending;
C01 remains deferred. No final approval or integration is claimed by this review.

## Verified review corrections checkpoint — 2026-11-24

R1–R4 were reproduced and corrected; dispositions and failed-before proof are in
`.scratch/settings-review-corrections-20261124/disposition.md`. The original Astra
verdict remains REWORK, not approval of this later snapshot. The four new checks
and all eight adapted legacy Settings checks pass alongside the prior 70 cases:
**82 tests, zero failures/errors/skips**. Debug assembly, instrumentation-source
compilation and lint pass; lint has zero errors and 1,199 warnings. The unrelated
general appearance-host compilation failure remains outside this slice.

The updated native-host gallery contains 984 images: 21 surface/state variants ×
32 top combinations (672), plus 312 bottom states. It covers both skins, light/dark,
English/Czech/Spanish/Russian and 100/200% text. The two added states show invalid
and gate-pending Save with the existing themed disabled treatment. Info retains
its visible glyph while its spoken name now identifies its setting. Server and
Settings modal recreation keeps presentation state/reading position without saving
or replaying a command. Clear uses Material's supported background/stroke owner;
Zorro and the global DisabledActionStyle remain unchanged. All 65 scoped localized
keys have matching four-language membership; the Nym baseline hashes still match.

The visible disabled-boundary correction requires resulting-preview approval before
re-review, per AGENTS.md. No second independent review has started. Runtime on
API30/current, installed TalkBack and actual touch/keyboard/IME checks remain
pending. C01 is deferred. No emulator, phone, ADB/network check, staging, commit,
integration, push or release was performed. The ticket remains in progress.

## Correction-preview approval and fresh re-review — 2026-11-24

The owner approved the updated Settings result with “approved”, including the
restored disabled-Save boundary and all four verified review corrections. The
approved gallery and 27 source hashes are recorded in
`.scratch/settings-rereview-20261124/preview-approval.json`. A fresh Astra 6.2 high
review is now authorized for this bounded Settings snapshot and its related tests.
Runtime remains host-only; C01 is deferred; device/network testing and integration
remain outside this approval. Review result is pending.

## Fresh re-review result — 2026-11-24

Fresh agent `/root/p065_settings_rereview`, `gpt-6.2-astra`, high effort, returned
**REWORK** on patch `aa699ad6bdc85a862621df2444d12083fa9d014b4d0d260cf2e5e5fd47537ca4`.
It confirms the previous Info-name, modal-scroll and disabled-outline corrections,
but identifies a restored-selector loading race and additional stale Settings-only
host/device checks. The four complete findings, source references and required
verification are preserved in `.scratch/settings-rereview-20261124/astra-review.md`.
All 27 approved source hashes still match; no implementation correction or third
review has started. These findings have not yet all been independently reproduced
by the implementer. The owner switched the immediate task to preparing an I2P
addresses design-slice prompt. P-065 remains in progress with these items and its
API30/current/TalkBack runtime gates open; C01 remains deferred.

## Second re-review findings verified and bounded correction plan — 2026-11-24

The 27 reviewed source hashes matched before any edit. Each finding was
reproduced before planning; evidence is under
`.scratch/settings-rereview-corrections-20261124/` (host-only, offline).

1. **Restored selector over its own read — confirmed.** `restore()` posts the
   selector from `onCreate`, while the store read is still queued. The sheet's
   rows are enabled although `controls()` has disabled the screen's own mode
   radios. A tap moves the row's check, the guarded group listener returns
   without undoing it, and nothing re-renders the open sheet when loading
   settles. Holding the process-wide store monitor across recreation and
   tapping Official failed: `While loading, the sheet cannot show a choice the
   draft did not accept expected:<true> but was:<false>`. A second check failed
   with `A refused tap is not shown as a choice`.
2. **Four-locale device test — confirmed.** A quiet status returns from
   `status()` without re-attaching its text view, so
   `findViewById(R.id.sharing_status)` is null while the draft notice is quiet;
   `SaveEvidence` dereferences it. Locales share one store, so after the first
   Custom save each later screen starts on Custom, and tapping the already
   selected row fires no check change and leaves the sheet open. Both facts
   pass as host checks on the unmodified source; the retired combined
   `sharing_saved` wording is no longer displayed by either skin.
3. **Protection and save-lifetime device tests — confirmed by reading**
   (compiled here, not executed). The protection test waits for a switch on the
   page that Home no longer shows, uses the removed single description view and
   the replaced title string. The lifetime test waits for `sharing_saved`.
   Both sharing classes admit API 26, below the API 30 minimum.
4. **Legacy Settings host tests — confirmed.** Thirteen sampled methods of
   `ActualSettingsHostTest`, `SettingsCycle3HostTest`,
   `ActualSharingServersHostTest` and `ActualCoreScreensHostTest` fail against
   the approved UI when compiled in isolation: removed language rows and
   Details controls, `RadioGroup` cast to a segment group, icon tiles, the old
   summary and Saved wording, and the detached status view. They are wired only
   through `purlAppearanceHost`, which still fails on the unrelated Library
   `opaqueSaved` compile error, so the 82-test run never reached them.

Correction plan, in order:

- **Selector.** A selector restored over a still-loading store opens only once
  loading has settled, from the settled draft; it replays no choice. An open
  sheet becomes a rendering of the draft: its rows carry the screen's own
  admission, a tap the screen refuses is rolled back at once, and a draft change
  under it is re-rendered. No change to Save, Restore, the draft, the stored
  pair, the write path or any settled screen. Rejected alternative: disabling
  rows while loading leaves a sheet that cannot be used and adds a transient
  disabled look.
- **Four-locale device test.** Hold the exact status owner rather than a
  window lookup, and observe the real Saving and Saved transitions on it.
  Choose Custom through the visible selector for every locale; when the
  stored row is already selected, tap Close. Keep the physical Save tap, the
  IME check, the original deadline and the exact persisted-pair assertions.
- **Protection and lifetime device tests.** Enter Screen protection from Home
  with a real tap, assemble the split warning and require every line of each
  part to reach the viewport. Recognize each skin's current Saved text. Admit
  API 30 or 36 only. Failed-write, touch, atomic-move, worker-retirement,
  destroyed-callback and no-replay assertions are unchanged.
- **Legacy host tests.** Move the three Settings-only classes and their naming
  fixture into the Settings host source group and adapt them there; no class is
  duplicated or dropped. Each retired geometry assertion is mapped to the
  approved composition; warning, accessibility, selection, persistence and
  failure checks remain. The mixed `ActualCoreScreensHostTest` keeps its render
  matrix and delegates its Settings check to that group.
- **Checks.** Focused failed-before/passed-after host evidence for the
  selector, all affected Settings host classes, debug assembly, device-test
  source compilation and lint, offline. Device execution stays with the
  separately approved runtime phase.

Risk: the selector change touches recreation only; settled screens must render
identically, which the existing native previews are compared against. The
device sources cannot be executed here, so their corrections are compile
evidence only. No SPEC change, integration, device or network operation.

## Second re-review corrections checkpoint — 2026-11-24

The four findings above are corrected. Evidence, logs and failed-before
results: `.scratch/settings-rereview-corrections-20261124/`. Host-only,
offline; nothing staged or committed.

**Selector (finding 1).** `SharingServersPresentation.restore()` no longer
opens the selector; `loadSettled()` opens it when the store read has finished
(in either settle path), from the settled draft, and replays no choice. The open
sheet is a rendering of the draft: its rows follow the screen's own admission, a
refused tap is rolled back at once, and a draft change under it is re-rendered.
Failed before: `While loading, the sheet cannot show a choice the draft did not
accept expected:<true> but was:<false>` and `A refused tap is not shown as a
choice`. Both checks pass after, alongside the earlier recreation test.

**Device sources (findings 2 and 3; compiled, not executed).**
`SharingServersDeviceTest` holds the screen's one status owner (a window lookup
is null while the quiet notice is current) and observes the real Saving and
Saved transitions on it; each locale chooses Custom through the visible
selector, and the already-selected row is closed with the sheet's own Close.
`ScreenCaptureSupplementalDeviceTest` enters Screen protection from Home with a
real tap, uses the approved title, assembles the split warning and requires
every line of each part, the title and the status to reach the viewport.
`ScreenCaptureRestartDeviceTest` reaches the page before its refused toggle.
`SharingServersSaveLifetimeDeviceTest` waits for each skin's current Saved text.
Both sharing classes admit API 30 or 36 only. Physical Save tap, IME readiness,
original deadline, exact persisted-pair, failed-write, touch, atomic-move,
worker-retirement, destroyed-callback and no-replay assertions are unchanged.

**Legacy host tests (finding 4).** Three Settings-only classes and their naming
fixture moved from the appearance group into the Settings host group and were
adapted there; no class is duplicated or dropped. Thirteen sampled methods
failed before and pass after. The mixed `ActualCoreScreensHostTest` keeps its
render matrix and delegates its Settings check to the Settings group.

| Retired assertion | Approved-UI coverage that replaces it |
| --- | --- |
| Inline Details disclosures | Contextual Info; every sentence of the original description and its caveat required in every locale and skin |
| Material segment treatment | One native checked radio per table; accessibility state agrees; row colours follow position, never selection |
| Two-column wide layout, level cards | One readable column (<=720dp) at every width and text size; headings whole |
| Language rows and glosses on the page | Language sheet of native radios; exactly the stored language checked |
| Neutral names-count text | Count withheld while unknown; exact plural text when known |
| Clear icon tiles | None; each switch in its own card with its title and short line |
| Status kicker and icon rows | The one status owner; quiet, or each skin's Saved text |
| Clear floating field hints | A shown label above each original field, whole, empty or filled |
| Official addresses while Custom | Shown while the draft is Official; a Custom draft shows its own effective addresses |
| Provider statements on the page | Contextual Info |
| Zorro labelled saved slot | The approved saved card; labels found by text, above their values |

The legacy JavaScript caveat is reworded in the approved Czech, Spanish and
Russian copy, so the Info check requires the approved consent and safety
sentences there.

**Three further defects, found by the migrated tests and fixed.** None is in
the second review; none changes an approved settled screen.
- The selector sheet's radio group was not marked as one single-choice
  collection, as the former on-page group was.
- A reparented Clear field lost its 60dp minimum after its text wrapped and then
  shortened: Material 1.14.0's detached `TextInputLayout` still observes the
  field and restores its original zero minimum when the line count falls. The
  screen's own text watcher, registered after it, re-applies the minimum.
- The migration had dropped one address rule helper used by
  `AddressWrapWidthHostTest`; restored. The six helpers are token-identical to
  the originals.

**Known limit, reported and not changed.** On a 320dp-wide window at 200% text
the Russian screen title "Настройки" breaks inside the word. It is complete and
is the only such case; an explicit test pins it. Changing the title is a visible
change that needs preview approval.

**Affected classes.**
- Settings host group (run): `SettingsSectionsHostTest` 6,
  `SettingsFidelityHostTest` 5, `SettingsReviewCorrectionsHostTest` 4,
  `SettingsReviewRegressionHostTest` 8, `AppearanceSettingsHostTest` 2,
  `SettingsFinalReviewHostTest` 2, `SettingsRereviewCorrectionsHostTest` 4 (new),
  `ActualSettingsHostTest` 14, `SettingsCycle3HostTest` 9,
  `ActualSharingServersHostTest` 31; `ActualCoreScreensHostTest` 1 through a
  temporary copy, removed afterwards. `NamingCountFixture` moved unchanged;
  `SettingsPagesCoverage` is a new helper.
- JVM, sources unchanged (run): `AppearanceStoreTest` 8, `AppearanceTest` 6,
  `SharingServerConfigTest` 20, `SharingServerSaveGateTest` 5,
  `SharingServerStoreTest` 16.
- Appearance group, not run: it still fails to compile the unrelated
  `ActualLibraryStatesHostTest` (`opaqueSaved`, two errors) and nothing else.
  `AddressWrapWidthHostTest` uses the migrated rule helpers; it compiles, and
  its width sweep exceeds the bounded host run. `ActualI2pNamesHostTest` uses the
  moved fixture. `ActualAboutHostTest`, `ActualCleaningCycle3HostTest`,
  `ActualHomeHostTest`, `ActualNavigationSelectionHostTest`,
  `ActualUserGuideHostTest`, `ActualSecondaryScreensHostTest`,
  `ActualLibraryStatesHostTest` and `ActualI2pVisitDialogsHostTest` reference
  Settings only as a destination or for `ScreenCapturePolicy.showDialog`.
- `performanceProbe/PerformanceDesignProbeTest`: launches Settings for a
  generic capture; opt-in, not run.
- Device sources, compiled only: the four corrected classes above, plus
  `ScreenCapturePolicyDeviceTest` (already entered the page),
  `I2pNamesDeviceTest`, `I2pByteFenceDeviceTest`, `I2pSharedOwnersDeviceTest`,
  `ScreenCaptureFreshPopupDeviceTest`, `ScreenCaptureViewerDeviceTest` and
  `ScreenCapturePrimarySuite`, which use no Settings control.
- Build hooks: `app/build.gradle` and `settings.gradle` are unchanged; the
  Settings group is wired by `purlSettingsHost` and included by
  `purlAppearanceHost`. No script names a moved class.

**Checks that ran.**
- Affected Settings host tests: 141, zero failures, errors or skips.
- Debug assembly and device-test source compilation: PASS. Instrumentation was
  not run.
- Debug lint: 0 errors, 1199 warnings, the same total as before; two
  `UnusedResources` entries moved with test references.
- The approved native gallery was re-captured twice: all 984 images match the
  approved set. Fifteen differ only in the scroll indicator's fade phase, and
  the two captures differ from each other the same way. No visible change.
- `docs/ARCHITECTURE.md` records the selector, collection and minimum-height
  behavior. SPEC was not edited.

Remaining: fresh independent review of this batch; then the authorized
API30/current runtime and installed-TalkBack, real keyboard/touch/IME
acceptance. C01 remains deferred.

## Third independent review: REWORK — 2026-11-24

Fresh thread `01a20e5b-4224-7233-936a-6e071d36f12d`, `gpt-6.2-astra`, high
effort, no inherited history (Codex CLI `exec`), returned **REWORK** on scoped
patch `3e332df422f2e3c1167ff3d547384ad74a98636e6cf3263799b272cae3bc3ed3`.
It confirms the selector race is fixed for an uninterrupted recreation and
found no path that saves a pair, changes a routing preference or starts a
connection by opening a page or sheet. Packet, run record, report and the
reviewer's command audit: `.scratch/settings-third-review-20261124/`.

The reviewer ran without an OS sandbox: this host forbids unprivileged user
namespaces, so the Codex sandbox cannot start (a first attempt returned
BLOCKED for that reason only). Instead the reviewer's whole process tree ran
under a kernel Landlock restriction with the checkout and home directory
read-only. It ran 40 read-only commands, attempted no write, and the checkout
was byte-identical afterwards.

Findings, each verified against code or bytecode before acting:
1. **Deferred selector can dismiss a newer Info.** While the recreated screen
   waits for its read, Info still opens. The pending selector is not
   cancelled, so `loadSettled()` later replaces the Info being read, and a
   second recreation saves "servers" over the Info identity. Introduced by the
   correction above.
2. **Back loses the landing reading position after recreation.** Every page's
   offset is posted once at creation; hidden pages are never measured, so the
   scroll is clamped to zero, and showing the page later does not reapply it.
   Pre-existing in the page restoration.
3. **Protection device test stops early.** It taps the last Home row without
   scrolling it into view, which fails in the admitted landscape profile, and
   its warning comparison uses `"\s"`, which Java reads as one space.
4. **Sharing device test can fail a timely Save.** It requires *Saving* after
   Espresso's click returns, but that click pumps the main loop for the
   pressed-state duration, so a fast write can show *Saved* first.
5. **Review packet omitted four deletions.** The generator listed only the
   destination of the latest moves, so the patch would rebuild each moved class
   twice.

## Reassessment after three rework rounds

**Original problem, acceptance and approach.** P-065 composes the approved
Settings pages, sheets and server composition over the original Activity
owners. Acceptance is both skins and four languages with every feature,
warning and owner preserved. The approach was scoped presentation with the
persistence, routing and consent owners untouched, and fixes made finding by
finding with focused host checks.

**What three rounds show.** No round found a persistence, routing, consent or
privacy regression. The rework has two recurring classes:
- *Presentation state restored as a one-shot side effect.* Round 1: modal
  identity was not saved. Round 2: the server sheet was posted over its own
  asynchronous read. Round 3: the deferred sheet can replace a newer dialog,
  and a hidden page cannot receive its offset. Each fix treated one surface at
  one moment. The assumption that no longer holds is that a posted action at
  creation time is a sufficient place to restore state.
- *Checks whose execution lagged their correction.* The legacy host classes
  were adapted twice before they ever ran. Device sources cannot run in this
  phase, so three rounds of compile-only edits each carried a logic error:
  a hidden control, a null lookup, then an unscrolled row, a mis-escaped
  pattern and a timing assumption.

**Cause across boundaries.** Restoration is owned by two presentations and
rests on layout timing and asynchronous owners. `SettingsSurfaces` already
restores a modal's scroll correctly by waiting for a real viewport. Pages and
the server selector do not use that discipline: pages post blindly, and the
selector is an imperative command that outranks whatever the user did since.

**Options.** Replace the owners: rejected, nothing implicates them. Keep
patching per surface: rejected, it produced rounds 2 and 3. Retain the
architecture and make restoration a single rule: the restored state is data,
applied when its surface is ready, and replaced by anything the user does
afterwards. Chosen.

**Revised plan.**
- Treat the pending selector as the surface state: any surface the user opens
  replaces it, and saving writes the current surface only.
- Keep each page's offset as state and apply it when that page is next laid
  out, as the modal scroll already does.
- Device sources: scroll the entry into view before the tap as the companion
  test does, compare paragraphs with correct whitespace handling, and record
  an attached *Saving* status without requiring it after the click.
- Packet: include both sides of each move and compare the path set with
  `git diff --name-status` against the base.
- Prove findings 1 and 2 with failing host checks before fixing them, re-run
  the affected host tests, assembly, device-source compilation and lint, then
  one more fresh review.

**Retained.** All earlier corrections stand; the reviewers confirmed the
Info names, modal scroll, disabled outline and the uninterrupted selector
case. The known Russian title wrap stays an owner decision.

## Third-review corrections checkpoint — 2026-11-24

Findings 1–5 are corrected and the optional point is applied. Evidence:
`.scratch/settings-rereview-corrections-20261124/third-review/`. Host-only and
offline; nothing staged or committed.

- **Waiting selector (finding 1).** It is now surface state: any surface opened
  after restoration replaces it, saving records the newer surface, and the
  read's completion opens nothing over an open surface. Failed before in both
  skins: `Info the user opened is not replaced when the read settles
  expected:<server-info> but was:<servers>`, and after a second recreation the
  Info identity was lost. Both pass after, with Info's reading position, the
  exact draft and the stored bytes unchanged.
- **Page reading position (finding 2).** Each page's saved offset is kept as
  state and applied when that page is next laid out, as a modal's scroll
  already was. Failed before: `Back returns to the landing where the user left
  it expected:<107> but was:<0>`. Passes after for the hidden landing and for
  the page being read.
- **Protection device test (finding 3).** The last Home row is scrolled into
  the viewport before the real tap, as the companion test does. A host
  measurement confirmed the row lies at 1250–1378px of a 720px-high window in
  the landscape profile at both text sizes. The paragraph comparison now uses
  a real whitespace pattern and checks the paragraphs in order.
- **Sharing device test (finding 4).** An attached *Saving* status is recorded,
  not required after the click. Every second locale holds the screen's worker
  so the real Save waits behind the holder; there *Saving* must be on screen.
  The other locales may reach *Saved* before the click returns.
- **Review packet (finding 5).** The generator now includes both sides of each
  move and is checked by rebuilding the base tree and comparing it with the
  checkout.
- **Known limit.** The host-test exception is narrowed to the compact 200%
  Russian title and pinned at its four cells, so a later fix makes it stale.

Checks that ran:
- Affected Settings host tests: 144, zero failures, errors or skips
  (`final2-host-b/` 129, `final2-host-a/` 14, `final2-core-screens/` 1).
- Debug assembly and device-test source compilation: PASS; instrumentation
  not run. Debug APK sha256
  `5fcb1a59f05f441371ae91cd86062b04cb390f2c1ae651d424f472418e02cb30`.
- Debug lint: 0 errors, 1199 warnings, the same total.
- The approved gallery re-captured: all 984 images match outside the
  scroll-indicator column; 965 are byte-identical.
- The appearance opt-in still fails only on the two unrelated `opaqueSaved`
  errors.

Remaining: one more fresh independent review; then the authorized API30/current
runtime and installed-TalkBack, real keyboard/touch/IME acceptance. C01 remains
deferred.

## Fourth independent review: REWORK — 2026-11-24

Fresh thread `01a20e7a-b66b-7bb2-9e66-68ed0bf5c52c`, `gpt-6.2-astra`, high
effort, no inherited history, returned **REWORK** on scoped patch
`70cff2890141446dda6696248af9cc63fcee6fa66b785ca4bdea95570ece801d`. It confirms
that a newer Info dialog now survives the delayed store read and that Back
restores the landing position after one recreation, and again found no path that
writes a preference, saves a pair or starts a connection by opening a page or
sheet. The reviewer rebuilt the scoped diff against the base, verified all 40
file hashes, the seven deletions and the APK digest, and re-compared all 984
preview pairs. It ran under the same Landlock read-only restriction: 34
read-only commands, no write attempted, checkout unchanged. Packet, run record
and report: `.scratch/settings-fourth-review-20261124/`.

Findings, each verified against code before acting:
1. **A second recreation loses the landing position.** A waiting page offset
   lived only in memory; the next save wrote the hidden page's own zero offset
   over it.
2. **A waiting selector lost its reading position.** The deliberately closed
   sheet saved its identity but not its offset.
3. **The four-locale device test's keyboard readiness measures the old
   hierarchy.** It requires the screen's own root to carry the keyboard inset as
   padding and the scroller to fill that root. Since P-065 the content container
   carries the insets and the root has a header and may pin the Save area, so a
   correctly shown keyboard never satisfies it. The predicate predates this
   work; P-065 changed what it measures.

## Fourth-review corrections checkpoint — 2026-11-24

Evidence: `.scratch/settings-rereview-corrections-20261124/fourth-review/`.
Host-only and offline; nothing staged or committed.

- **Waiting positions (findings 1 and 2).** A position is saved as restored
  until the surface has laid out and applied it: each page keeps a waiting
  offset through every save, and the waiting selector saves its offset with its
  identity. Failed before: `Back returns to the landing where the user left it
  expected:<107> but was:<0>` after a second recreation, and `The selector
  keeps its reading position expected:<4> but was:<0>`. Both pass after, with
  the checked row, exact draft and stored bytes unchanged.
- **Keyboard readiness (finding 3).** It now measures the real inset owner (the
  Activity's content container) and requires the scroller's whole viewport to
  end above the keyboard. A host check delivers a docked keyboard's insets to
  that owner and confirms the assumptions: the container carries the keyboard
  as bottom padding, the screen's root carries none, and the scroller gives up
  at least the keyboard's height. This is not a device IME result.
- `docs/ARCHITECTURE.md` records both details.

Checks that ran on the final sources:
- Affected Settings host tests: 146, zero failures, errors or skips
  (`final4-host-b/` 131 on the final sources, `final3-host-a/` 14 and
  `final3-core-screens/` 1; the later edits touched only the device-test
  predicate and one host-test import).
- Debug assembly and device-test source compilation: PASS; instrumentation
  not run. Debug APK sha256
  `b435233100504c6323d6e5b57f83a9628217165655b9e9324ad5da660ff32392`.
- Debug lint on the final sources: 0 errors, 1199 warnings, the same total.
- The appearance opt-in still fails only on the two unrelated `opaqueSaved`
  errors.
- The approved gallery re-captured: all 984 images match outside the
  scroll-indicator column; 964 are byte-identical.

- Full unfiltered unit-test run, after the fourth review: `:app:testDebugUnitTest`
  with the Settings host group and no filter, 139 classes, 1,488 tests, zero
  failures, errors or skips, 15m24s (`full-suite/`). The appearance host group
  and every device test are not part of it.

**Status.** Four consecutive independent reviews have returned REWORK. The
corrections made after the fourth review have host evidence only and have not
been reviewed. The third and fourth reviews ran on hand-selected tests (141 and
144), not on the full suite; the unfiltered suite was first run after the fourth
review, which is the reverse of the order the repository's slice record keeps
(tests, then review). A fresh review of that state is the next gate before any
integration; it has not been started, because repeated rework needs the
owner's decision rather than another automatic round.

Remaining runtime gates, all open:
- API 30 and the current API 36 cell, x86_64, 4 KiB pages, disposable packages:
  `SharingServersDeviceTest` (four-locale physical Save with the keyboard open,
  fast and held completions, in the baseline, large-portrait and large-landscape
  profiles) and `SharingServersSaveLifetimeDeviceTest`.
- `ScreenCaptureSupplementalDeviceTest` (four-locale warning reachability and
  failed write in the narrow1, narrow2, landscape2 and wide2 profiles),
  `ScreenCapturePolicyDeviceTest` and `ScreenCaptureRestartDeviceTest`.
- Installed TalkBack: contextual Info names, the selector as one single-choice
  group, the Language and Menu sheets, and status announcements.
- Real touch and keyboard: selector rows including the already-selected row,
  Save with the keyboard open, Back on pages and sheets.
- The appearance-group classes once the unrelated Library compile error is
  fixed separately, including `AddressWrapWidthHostTest`.
- The Russian Settings title at 320dp and 200% text remains an owner decision.
- C01 remains deferred.

## Restoration state model: analysis and plan — 2026-11-24

Open item 4 of `.scratch/P-065-session-resume-20261124.md`, done before any fifth
review. Host-only and offline. Before any edit the sources matched the verified
packet (`.scratch/settings-fifth-review-20261124/manifest.json`, 40 files, no
mismatch) and the unfiltered suite result stood (139 classes, 1,488 tests, green).

**Why this comes before the review.** The second, third and fourth reviews each
found one class of defect: presentation state restored as a one-shot side effect.
Each was closed with a check for the reviewer's own sequence, and the next review
found the next sequence. The workflow places state and transition analysis before
implementation, where it informs the tests. That analysis was never written down.
This section writes the states and transitions once and tests the rule as a whole.

**States.** Settings (`SettingsPresentation`): the current page; for each of the
four pages a reading position that is *waiting* (restored, not yet applied) or
*live* (the page's own offset, once it has been laid out visibly); at most one
modal (`language`, `menu`, `tor`, `js`, `safe`) that is *pending* (restored, not
yet opened) or *open*, with its own reading position. Sharing servers
(`SharingServersPresentation` inside `SharingServersActivity`): the store read
(pending, settled or refused); the surface, which is none, a selector *waiting* for
the read, the selector *open*, or Info (pending or open); and the selector's
reading position.

**Rule**, as chosen in the reassessment: restored state is data; it is applied when
its surface has a real viewport; anything the user does afterwards replaces it.
The testable form: **a save at any moment, followed by a restore and one layout of
every surface, shows the same page and positions, the same modal or selector, and
nothing else differs.** In particular no check may write a preference, a stored
pair or an admission.

**Reading the current code against that form** (hypotheses, to be settled by the
checks below, not treated as facts):

- *G1, Settings modal identity.* `restore()` opens a restored modal from a posted
  runnable, not from state. A save before that runnable runs writes no modal.
- *G2, modal reading position.* A position restored into an open dialog lives in a
  layout listener. A save before the dialog's first layout reads the dialog's own
  zero offset. The same holds for the selector opened by `loadSettled()`.
- *G3, page reading position.* `applyRestoredScroll()` drops a page's waiting
  position from the state when the page is shown, and applies it at that page's
  next layout. A save in between writes the page's own offset, which is zero in a
  new instance.
- *G4, Info identity on the servers screen.* `restore()` opens a restored
  `server-info` from a posted runnable, as in G1.
- *G5, servers page position.* `save()` reads the page's own offset. In an
  instance that has not been laid out, or before the posted scroll has run, that
  is zero; the framework's own restoration of that scroll view does not run until
  the instance has been laid out either.

Each window is shorter than one frame on a device, so these are not reported user
scenarios; they are places where the code does not hold the rule it states. The
checks pin the rule. A check that fails before its correction is the reproduction
for that correction.

**Transitions and checks**, all in both skins, in one new Settings-host class
(`SettingsRestorationModelHostTest`; M2 and M5 share one check):

| Area | Check |
| --- | --- |
| S1 | Every page keeps its own position across a recreation; a later user scroll replaces the restored one |
| S2 | A hidden page's position survives three recreations and returns when that page is next opened |
| S3 | A save before the restored page is laid out keeps that page's position (G3) |
| S4 | Back before the first layout, then a save before that layout, keeps the landing's position (G3) |
| M1 | Each of the five modals returns, opened through its real control; nothing is written |
| M2 | A scrolling modal keeps its position across two recreations |
| M3 | A save before the restored modal is opened keeps its identity and position (G1) |
| M4 | A save between a restored modal opening and its window's first layout keeps its position (G2) |
| M5 | A modal the user dismissed does not return; the page under an open modal keeps its position |
| P1 | A waiting selector survives three recreations and returns with its position when the read settles |
| P2 | Info opened and closed during the wait: nothing opens when the read settles and nothing is restored next time |
| P3 | An open, scrolled selector returns with its position across two ordinary recreations |
| P4 | A save between the read settling, which opens the returned sheet, and that sheet's first layout keeps the sheet's position, and the page its own (G2, G5) |
| P5 | A save before a restored Info is opened keeps its identity and position, and the page its own (G4, G5) |
| P6 | A choice made in the restored sheet survives the next recreation as the changed draft, with no sheet |

Already covered and not repeated: the earlier selector, Info-over-held-read and
second-recreation checks in `SettingsRereviewCorrectionsHostTest` and
`SettingsThirdReviewHostTest`.

**Plan.**

1. Write the checks and run them. A failing check is recorded as failed-before.
2. Correct only what a check shows, and only inside presentation state:
   `SettingsPresentation` and `SharingServersPresentation` keep a restored surface
   and its position as state until it is opened or applied, and `SettingsSurfaces`
   keeps a position restored into a dialog as state until that dialog's content
   has a viewport and it has been applied. No owner of a preference, a stored pair,
   a save or an admission changes, and no settled screen may change: a visible
   change would need preview approval before re-review.
3. Re-run the new class, then the whole Settings host group, then the full
   unfiltered suite; assemble debug, compile the device-test sources, run lint,
   re-capture the approved gallery and compare it.
4. Record results here, update `docs/ARCHITECTURE.md` if production changed, and
   rebuild the review packet. The review itself waits for the owner's decisions on
   the appearance-group Library test and device runs, which the full-suite rule
   needs first.

## Restoration state model: results — 2026-11-24

**Outcome.** The model confirmed all five hypotheses. The class has fourteen
checks for the fifteen transitions. Eight passed on the sources the fourth
review left, and the six that hold the save-at-any-moment rule at the five gaps
failed. All fourteen pass after the correction. The correction is not reviewed. Evidence:
`.scratch/settings-rereview-corrections-20261124/model/`.

**What the checks showed, before the correction.** `failed-before/` is the final
test source run against the three presentation classes of the verified packet
(`swap-prefix.sh`; their hashes match `settings-fifth-review-20261124/manifest.json`).
Fourteen tests, six failures, each at the assertion named here. The two checks
that also hold the servers page position (P4, P5) stop at an earlier assertion
first, so G5 has a one-off probe of its own, run the same way against the same
sources and not kept in the source set (`model/probe-g5/`); it passes on the
corrected sources:

| Check | Gap | Failing assertion before the correction |
| --- | --- | --- |
| S3 | G3 | A page that is shown but not laid out yet saves its restored position: expected 664, was 0 |
| S4 | G3 | HOME keeps its reading position: expected 424, was 0 |
| M3 | G1 | A modal that is restored but not opened yet is saved with its identity: expected `tor`, was null |
| M4 | G2 | A modal that has opened but is not laid out yet saves its restored reading position: expected 286, was 0 |
| P4 | G2, G5 | A selector that has returned but is not laid out yet saves its restored reading position: expected 42, was 0 |
| P5 | G4 | Info that is restored but not opened yet is saved with its identity: expected `server-info`, was null |
| probe | G5 | The servers page position, saved before the posted scroll has run: expected 337, was 0 |

S1, S2, M1, M2, P1, P2, P3 and P6 passed before and after: the behaviour the
earlier reviews confirmed stands. `passed-after/`: fourteen tests, zero failures.

**Correction**, in the three presentation classes only. No owner of a preference,
a stored pair, a save or an admission changed.

- `SettingsPresentation`: a restored modal and its reading position are state
  until the posted restoration opens it. A page's waiting position is consumed
  by the layout that applies it, no longer by `show()`.
- `SettingsSurfaces`: a position restored into an open dialog is state until
  that dialog's content has a viewport and the position has been applied;
  `saveModal` writes it until then.
- `SharingServersPresentation`: the restored surface (`servers` or
  `server-info`), its reading position and the page position are state until
  each is in place. `selectorPending` and `selectorScroll` became
  `restoredSurface` and `restoredSurfaceScroll`.

**Two facts about the host that a reader of the checks needs.**

- The host runs a restored instance's whole first frame inside its own lifecycle
  call. M4 and P4 therefore stop the main loop one task at a time, and M4
  restores the saved state the way `onCreate` does, on an attached root. M3, S3
  and P5 give the next instance only `onCreate`. None of these moments is a
  reported device scenario; each is shorter than a device frame.
- A position at the very end of a scroller is clamped when content arrives after
  the first layout (a landing summary row, a validation row). The checks scroll
  to the middle of the range, so that they measure state and not that clamp.

**Checks on the final sources** (each through the bounded offline runner with
`-PpurlSettingsHost=true`).

- Full unfiltered unit-test run, no filter: **140 classes, 1,502 tests, zero
  failures, errors or skips**, 8m29s (`model/full-suite/`). The previous run had
  139 classes and 1,488 tests; every class is present with its former count, and
  the new class adds 14.
- Debug assembly and device-test source compilation: PASS. The device-test
  compilation was also forced to run again (`androidtest-compile.log`), since
  the correction changes no class signature and Gradle would otherwise have
  kept the former result. Instrumentation was not run. Debug APK sha256
  `b313c4a07cc2129146080d69b0cabc1c7352354352945387640c2f5046da2d8c`.
- Debug lint: 0 errors, 1,199 warnings, the same total (`model/lint.xml`).
- The approved gallery re-captured: all 984 images present, 973 byte-identical
  to the approved set. The other 11 differ only inside one vertical strip eight
  pixels wide at the right edge, the scroll indicator's fade. Scroll receipts
  are identical (`model/preview-comparison.json`). No visible change, so no new
  preview approval is needed for this correction.

**Not run.** No emulator, phone, ADB or network check. The appearance host group
still does not compile (the two Library lines named above). C01 is deferred.

**Status.** The corrections after the fourth review and this correction have
host evidence only; neither is reviewed. Nothing is staged, committed or merged.
The fifth review waits for two owner decisions: whether the unrelated Library
test may be corrected so the appearance group can run, and whether the device
runs may start. Both are part of the complete test evidence the repository
requires before a review.

## Owner decisions after the state model — 2026-11-24

- **Appearance host group.** The two stale Library lines may be corrected and the
  whole group run. That is Library test code outside Settings: if the run exposes
  more stale Library tests, they are reported and left, not fixed, here.
- **Device runs.** Plan first. No emulator starts until the owner approves the
  wiring plan written below. The standing instruction stays host checks only
  until then.
- **Fifth review.** After all evidence: the appearance group, the device runs and
  the restoration-model correction. Not before.
- **Russian Settings title** at 320dp and 200% text: keep as it is. The pinned
  check stays; this closes the open owner decision.
- **Host memory.** After the first attempt at the complete JVM configuration
  stalled at its 8 GB `memory.high`, the owner said the 64 GB host has room. The
  limits of that host scope may be raised for these runs
  (`appearance/run-host-wide.sh`: 24 GB high, 28 GB max). They were the earlier
  session's choice, not a repository rule. The CPU quota, the host lock and the
  rest of the runner are unchanged.

## Device runs: wiring plan for owner approval — 2026-11-24

Written for the owner's decision above. Nothing here has been built or run: no
emulator has started, and no file under `scripts/` has changed. The emulator
inventory was corrected on 2026-11-25 after the owner pointed out that
emulators already exist; see "What does exist" below. The facts come
from reading the five device-test classes, `scripts/test-local.sh`,
`docs/process/local-testing.md` and the host.

**What has to run.** Every class below asserts x86_64, 4 KiB pages and an explicit
API 30 or API 36, and refuses any other package than its disposable one.

| Family | Methods | Package | Arguments the test requires | Device profile the test asserts |
| --- | --- | --- | --- | --- |
| Sharing servers | `SharingServersDeviceTest` 11, `SharingServersSaveLifetimeDeviceTest` 3 | `.sharingservers` | `purlSharingSdk`, `purlSharingProfile` | `baseline` (100%, portrait), `large-portrait` or `large-landscape` (150%); every launch of the screen checks it |
| Screen protection text | `ScreenCaptureSupplementalDeviceTest` 5 | `.screencapture` | `purlCaptureSdk`, `purlCaptureProfile` | `narrow1`, `narrow2`, `landscape2` or `wide2`; the four-locale method checks font scale 100%/200% and the width or height class |
| Screen protection policy | `ScreenCapturePolicyDeviceTest` 7 | `.screencapture` | none | default |
| Restart | `ScreenCaptureRestartDeviceTest` 3 | `.screencapture` | `purlCapturePrevious` | two separately selected phases; the driver force-stops the target between them, and the cold-start method needs an installation that never wrote the preference |

**What exists.** The test sources (compiled only), the `@IsolatedTorProbe` marker
that keeps them out of ordinary suites, the runner's resource, health and
ownership guards, the system images for API 30 (google_apis, x86_64) and API 36
(default and google_apis, x86_64), and `/dev/kvm`.

**What does not exist, in the repository or on this host.**

- Both disposable-package builds. No init script sets the `.sharingservers` or
  `.screencapture` suffix; `scripts/test-scanner-isolation.init.gradle` is the
  pattern.
- Any runner profile that selects these classes or passes their arguments.
- A driver for the font scale and display profiles and for the two-phase
  force-stop. (Searched: every `*.sh`, `*.py` and `*.gradle` under `.scratch`,
  `/tmp/purl-dependency-upgrade.Rd6Dkj` and `/tmp/purl-p061-nym-slice1`; none
  passes `purlSharingSdk`, `purlSharingProfile` or `purlCaptureProfile`. The
  existing `manual.init.gradle` files use a different suffix, `.uxvalidation`.)

**What does exist and must be reused: the emulators.** An earlier version of
this section said owned API 30 and API 36 AVDs did not exist and proposed
creating two. That was wrong: only `~/.android/avd` had been looked at.
Corrected 2026-11-25. No emulator is created.

| AVD | API | Where it lives | Shape |
| --- | --- | --- | --- |
| `Purl_P064_Tor_API30`, `Purl_P064_Tor_API36` | 30, 36 | `/tmp/purl-dependency-upgrade.Rd6Dkj/tor-avd` (configured 2026-11-24) | 720x1600, 280 dpi, x86_64, 2 cores, 2048 MiB, automatic graphics |
| `Purl_P063_Entry_API30`, `Purl_P063_Entry_API36` | 30, 36 | `/tmp/purl-p061-nym-slice1/pUrl/.scratch/p063-implementation/*/avd` | 1080x1920, 420 dpi, x86_64, 4 cores |
| `Purl_Ux_API30` | 30 | `.scratch/ux-batch-runtime/avds` | 1080x2280, 440 dpi |
| `Medium_Phone_API_36.0`, `Purl_P066_Offline_API36` | 36 | `~/.android/avd` | the local runner's default and an offline guest |

The first pair is the newest and matches the shape the local runner documents.
They are selected with `ANDROID_AVD_HOME` and `PURL_TEST_AVD`, as the runner
already does for its other owned guests. They live under `/tmp`, so if that
directory is ever cleaned they would have to be recreated then. The three
`zcat_phase0_*` AVDs in `~/.android/avd` belong to another project and are not
touched.

**Proposed wiring.** All of it is new test infrastructure; no production source,
manifest, resource or dependency changes.

1. `scripts/test-sharing-servers.init.gradle` and
   `scripts/test-screen-capture.init.gradle`: gated by
   `-PpurlSharingServers=true` and `-PpurlScreenCapture=true`, each sets the debug
   `applicationIdSuffix`.
2. Two runner profiles in `scripts/test-local.sh`, `--sharing-servers` and
   `--screen-capture`, following its existing guarded pattern: one exact class or
   method per invocation, SDK and profile arguments owned by the runner, the
   isolated-marker exclusion omitted for that exact selection only, fresh exact
   XML with no failure, error or skip, and the same memory, CPU, lock, ANR and
   build-before-boot guards.
3. A driver script that sequences the matrix, sets the font scale on the owned
   emulator only, force-stops the target between the two restart phases, and
   records each run's XML, APK hash, guest facts and font scale.
4. The existing emulators, `Purl_P064_Tor_API30` and `Purl_P064_Tor_API36`,
   selected through `PURL_TEST_AVD` and `ANDROID_AVD_HOME`. The driver sets the
   font scale and, for the four screen shapes one test asserts, the display size
   and density on that owned emulator before each run, and restores them after.
5. Regression checks for the two runner profiles in `scripts/tests/`, and after
   every disposable build `:app:clean` plus a DEX and manifest check that the
   ordinary APKs do not carry the suffix.

**Matrix.**

| Runs | Content |
| --- | --- |
| 2 | Sharing suite, all 14 methods, `baseline`, each SDK |
| 4 | Sharing four-locale Save method, `large-portrait` and `large-landscape`, each SDK |
| 8 | Screen-protection four-locale method, each of the four profiles, each SDK |
| 2 | The other four supplemental methods, each SDK |
| 2 | Policy class, 7 methods, each SDK |
| 8 | Restart: two phases, old choice on and off, each SDK, each on a fresh installation |
| 26 | before any repeat |

**Time.** Wiring with its regression checks: about half a day. Emulator time: 26
serialized sessions at an estimated 10 to 15 minutes each, 4 to 6 hours, during
which the host lock is held and no other Gradle work runs. First-run corrections:
these sources have never executed, and each of three earlier correction rounds
carried a logic error, so several failed runs and repeats are to be expected. One
to two working days in total.

**Proposed order.** Step A: items 1 to 5 and two smoke sessions on API 36 (the
sharing suite on `baseline`, and the four-locale method on `narrow1`). I report
the real timings and every failure before Step B, the rest of the matrix.

**Risks and limits.**

- A failure may be in the test source, the wiring or the product. Each is
  classified before anything is changed, and a product defect gets a failing
  host check first where the host can show it.
- A change to `scripts/test-local.sh` was part of a REWORK in P-060, on stale
  fixtures. The new profiles get their own fixtures.
- The emulator may refuse a session before instrumentation (the System UI ANR
  refusals recorded in P-060). A refused session is recorded as refused.
- Not covered by this wiring: installed TalkBack, and the owner's own eyes on a
  device. Those stay separate gates and need their own decision.

**Approval needed for:** adding the files in items 1 to 3 and 5; and starting
the existing emulators for Step A, then Step B.

## Appearance host group: first complete run — 2026-11-25

**Fixture correction** (the owner's decision above). In
`app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/web/ActualLibraryStatesHostTest.java`,
line 823 now clears the session's private `savedFileId` and line 893 sets it to the
item's id, each with the test's own reflective `put` helper, the way the production
code has derived "saved" since b358e34. Three lines changed, in that test only.
Before: `appearance/compile-before.log`, two `cannot find symbol` errors at 823
and 893. After: `appearance/compile-after.log`, the group compiles.

**Run.** The complete JVM unit-test configuration, unfiltered: every JVM class,
the whole Settings host group and the whole appearance host group
(`-PpurlAppearanceHost=true :app:testDebugUnitTest --continue`). **246 classes,
2,227 tests, 103 failures in 27 classes, zero errors, zero skipped**, finished
2026-11-24T23:07Z in 1h19m42s. All 111 appearance-group source files are
accounted for: 106 test classes ran and 5 are helpers; all 12 Settings-group test
classes ran. Evidence: `.scratch/settings-rereview-corrections-20261124/appearance/`
(`host-forked.log`, `results-forked/`, `summary.txt`).

**How it had to be run.** In one test JVM the run stalled after about 45 minutes:
Robolectric's native rendering memory had grown past the host scope's 8 GB
`memory.high`, and the kernel throttled it over a million times
(`appearance/run-1-*`). The second attempt recycled the test JVM every five
classes (`appearance/fork-every.init.gradle`); it selects and excludes nothing.
The owner then confirmed the 64 GB host has room, so the next complete run uses
`appearance/run-host-wide.sh` (24 GB high, 28 GB max) and needs no recycling.

**Every Settings and sharing-server class passes** in this wider configuration:
the 12 Settings-group classes, and in the appearance group `ActualSettingsHostTest`,
`ActualSharingServersHostTest`, `ActualCoreScreensHostTest`,
`AddressWrapWidthHostTest` (6 tests, 70 seconds; the first session believed it
too long for a bounded run), `ActualI2pNamesHostTest`, `ActualAboutHostTest`,
`ActualUserGuideHostTest`, `ActualSecondaryScreensHostTest`,
`ActualNavigationSelectionHostTest`, `ActualHomeHostTest`,
`ActualHomeResponsiveHostTest`, `AppearanceEntryHostTest` and
`AppearanceChromeHostTest`. Eight appearance-group classes reference Settings or
the sharing servers in their source. Six pass. The two that fail do so on
assertions that are not about Settings: `ActualCleaningCycle3HostTest` on a
removed icon of the Cleaning legend, and `ActualLibraryStatesHostTest` on Library
cells (below).

**The 27 failing classes are outside P-065's change.** P-065's production scope
is five Java classes (`SettingsActivity`, `SettingsPresentation`,
`SettingsSurfaces`, `SharingServersActivity`, `SharingServersPresentation`) and
Settings-only resources.

| Area | Classes | Tests | What fails |
| --- | --- | --- | --- |
| Cleaning editor, its route sheet and browser action | 14 | 27 | Views that no longer exist (`NullPointerException` on a missing icon), geometry comparisons, the Tor route dialog that is no longer a `Dialog`, a method found by reflection that no longer exists, timing probes |
| Viewer | 12 | 69 | A missing `banner` view; debugger and Load labels whose accessible names now begin with the button's own name, where the checks still expect the bare word; the I2P destination field |
| Library | 1 | 7 | In Clear only: the empty chooser (16 cells), and the file-limit row "Limit souboru: 128 MiB" splitting its number from its unit at 320x480 and 200% text (7 cells) |

- This is classified by reading each failure message against P-065's scope. The
  same classes were not run at the base commit, where the group did not compile.
- `ActualLibraryStatesHostTest` is the class whose two lines were corrected. None
  of its failing cells is the `opaque-saved` scenario those lines touch.
- `AppearanceHostLifecycleTest` is counted with the Cleaning editor: its one
  failing assertion is the pending-appearance notice on the cleaning editor, not
  a Settings screen.

**Disposition.** Reported, not fixed, as the owner decided. The group has not
compiled since b358e34, so none of these failures has been observed since then;
when each one broke is not established here. They are candidates for separate
tickets; this ticket does not select them. For P-065 the documented ordinary host
command is green (140 classes), and nothing that P-065 changed fails in the wider
configuration.

## Approved device execution — 2026-11-27

The owner authorized the device plan and verified in-scope fixes, followed by
the fifth review after required checks pass. The debug-only suffix scripts and
the `--sharing-servers` and `--screen-capture` runner modes implement the plan.
See [the runner guide](../../process/local-testing.md#p-065-settings-device-checks)
for the stage and single-cell commands. Baseline sharing runs two exact classes
in separate instrumentation invocations on the same owned boot. The restart
cases run the cold check and the two selected phases on a single fresh package
installation so phase two can inspect the original bytes after a real stop.

The original P-064 AVDs and SDK payload under `/tmp` were absent. Android SDK
37.2 revision 2 was restored with SDK Manager using the existing SDK link. The
driver selects existing `Purl_Ux_API30` and `Purl_P066_Offline_API36` guests when
the P-064 guests are unavailable. Host preflight confirmed KVM, the existing
API 36 AVD, no attached device and the unchanged resource floor. The five
runner regressions passed. A first API 36 sharing attempt built both disposable
APKs and verified the clean ordinary APK, then stopped before instrumentation
because the shell runner was edited during the active run. The owning scope
retired the guest. The retry uses the finalized runner.

### API 36 sharing baseline finding

The four-locale method reported `RootViewWithoutFocusException` at the selector
row assertion. Espresso had chosen the base Activity window, which lacked focus
after the physical selector tap. The synthetic receipt confirms that this failure
preceded port editing and any Save. The selector is constructed as a separate
`BottomSheetDialog`, with its own tagged modal content and a separately observable
decor lifecycle. Increasing the Espresso timeout would keep waiting on the same
base window. Scope the row and Close interactions to the actual tagged modal
window, retain physical input, and require that exact window to detach and the
Activity window to regain focus before editing. Rerun the API 36 baseline with
the same font, ABI and page-size admission. This is an instrumentation change;
the original Save timing, persistence and UI assertions still apply.

The next attempt used the identical app APK and hit the same base-window focus
exception earlier, in the Info text check. This establishes that default root
selection can pick the Activity for either modal. Use the same tagged root for
Info and verify its decor detaches before opening the selector.

After that attempt the emulator exited, but its ADB transport was still
listed when the next cell ran preflight. The list cleared on its own after
the preflight refusal. Cleanup now waits for the original transport to leave
the list after the owned emulator process exits. The next cell still uses the
ordinary attached-device guard.

The corrected API 36 baseline passed all 14 methods (11 sharing and three
lifetime), with zero errors, failures or skips. The app and clean ordinary
APK hashes matched the earlier sharing attempt. The four-locale receipts
show a settled IME, a real Save tap and the exact stored pair in English,
Czech, Spanish and Russian, with the fast and held completions exercised.
The disposable packages were removed, settings restored and the ADB
transport retired. Evidence: `.scratch/local-test-PgfTsyIi/`.

The next cell then hit a short-lived inherited repository lock after the
sharing runner exited. The host confirmed the lock cleared and ADB had no
devices. P-065 cleanup now explicitly releases its own lock after retiring
the guest and the resource monitor. The next cell acquires the normal lock.

### API 36 narrow Screen protection finding

The first narrow smoke admitted API 36/x86_64/4 KiB and 360 × 800 dp at
100% text. English entered Screen protection, verified all three warning
paragraphs and observed the real failed write. The viewport walk then failed
when it repeated a shown-only title search during scrolling. The exact
title already passed its layout and spoken-name checks before the walk.
Retain that actual attached view for the duration of this screen, sample its
lines before moving down to the toggle, and count only lines that intersect
the actual viewport completely. The traversal still uses native swipes and
still requires every title, warning and status line, real failed-write
feedback and an unchanged persisted choice. Rerun the same narrow cell.

The corrected API 36 narrow run passed all four locales and recorded all
three warning paragraphs in each. It used the same app APK as the failed
attempt. The runner verified package removal, restored the display settings,
and retired the ADB transport. The admitted configuration was API 36,
x86_64, 4 KiB, 360 × 800 dp at 100% text, WebView 133. The passing sharing and
protection scopes took 6m 17s and 4m 44s, respectively. Evidence:
`.scratch/local-test-zUX4fZ1z/`. Both Stage A cells have passed.

### API 30 Sharing servers keyboard admission

Stage B reached the first API 30 baseline. The four-locale method failed
before Save because it required the API 36 inset-padding and animation
callback path on API 30. Its receipt shows a real visible IME with a 696 px
inset, the screen shrinking from 2065 to 1501 px, no outer padding, no
animation callbacks, and 167 stable frames. `AppearanceActivity` accepts
outer insets when the platform delivers them. This API 30 window had already
been resized by the platform. Expanding the deadline would never supply the
missing padding or callback. Keep the strict current-Android callback and
padding proof. On the measured API 30 resize path, require positive real IME
insets, a vertical shrink from the original owner frame, a fully visible
scroller wholly above the measured keyboard boundary, and settled frame
geometry within the same five seconds. Exercise the physical Save and
settlement checks on the same API 30 baseline before admitting the cell.

The corrected API 30 baseline passed all 14 methods. All four locales
recorded a visible IME, two stable frames, an owner frame shrinking from
screen y=2148 to y=1584, and the scroller ending at y=1408. The physical
Save and original settlement checks passed on that frame. Cleanup restored
display settings, removed both packages and retired the transport. Evidence:
`.scratch/local-test-HaxiUujg/`. The next matrix cell acquired the lock
and started its build without a retry.

### API 30 large-landscape input admission

API 30 passed the 150% portrait check. Its next cell reached the requested
Activity orientation at 150% text and failed before Info
opened: Espresso could not inject the first tap at x=1993 after a live
Activity rotation from a 1080 px-wide portrait display. The original driver
still set the guest's physical rotation to portrait for this cell. Enter
the landscape cell with the guest rotation already locked to landscape,
as the narrow landscape protection cell does. Retain the test's independent
Activity orientation and lifecycle admission and all physical input. Rerun
the failing cell, then continue the remaining matrix from that point while
retaining source-matched passing evidence for the earlier cells.

The landscape retry passed all four locales with the guest rotation locked
at 1. The next API 30 boot was refused before instrumentation. Its pre-input
sample had focused `FallbackHome`, and Android then recorded a real Nexus
Launcher ANR with no focused window. P-065 will require the resolved Home
component itself to own the healthy input channel before sending MENU. The
following ordinary health check still rejects any current-boot ANR. Verify
the exact pre-input sequence with a host fixture, then retry the same cell.

The new pre-input guard waited through `FallbackHome` and admitted the real
launcher. The 200% narrow instrumentation passed all four locales. The
cell remained failed because cleanup could not verify the original font
setting. Package removal and transport retirement completed. Preserve that
instrumentation result, but rerun the cell before counting its cleanup as
passing. Record both the original and restored settings, wait for two
matching reads, and allow numeric equivalence for a present `font_scale`
because Android stores a numeric configuration value. An originally absent
setting still requires absence. Evidence: `.scratch/local-test-kU9G5bE5/`.

The retry passed the full 200% narrow cell. Its original font setting was
absent. Android recreated a `1.0` entry after the first deletion. The
second deletion verified `null` on both reads. Size, density, rotation,
package cleanup and transport retirement also passed. Evidence:
`.scratch/local-test-we7Ru2O5/`.

The next landscape protection cell refused the profile before its text
checks. The driver wrote `user_rotation=1`, but the guest receipt recorded
0 after the display overrides. Use the discovered WindowManager rotation
command for the selected guest, check the provider state twice, and
recheck after installing the packages. Keep the Activity's independent
width, height and font assertions. Android 11 and newer command spellings
are taken from the installed command help. [Android 11 WindowManager source](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android11-mainline-release/services/core/java/com/android/server/wm/WindowManagerShellCommand.java)
Evidence: `.scratch/local-test-BsYNbe7o/`.
The first retry showed that this API 30 image exits 255 from `wm help`.
Read the inventory from its output and still require the exact supported
rotation command before touching that setting. That retry stopped before
profile changes or instrumentation. Evidence: `.scratch/local-test-Clj3yiBq/`.

The subsequent API 30 landscape run used the guest's actual
`set-user-rotation lock 1` command. All four locale checks passed at
752 × 330 dp and 200% text. Cleanup restored the guest and the next wide
cell acquired the lock. Evidence: `.scratch/local-test-7DdPhS7W/`.

The API 30 wide run then passed all four locales at 640 × 822 dp and
200% text, with guest settings restored and transport retired. Evidence:
`.scratch/local-test-hVWODeOd/`.

### API 30 recording, Overview and clipboard

The combined capture case, standalone recording and standalone Overview passed
on the owned API 30 guest. The clipboard test captured the OFF screenshot and
verified the first protected copy's actual localized framework Toast event and
exact clipboard bytes. The protected screenshot call returned null, which the
fixture then rejected. Keep the actual Toast event and clipboard comparison for
every copy. Require an OFF screenshot as the positive control, record the
protected screenshot outcome, and verify that the original foreground window
has its secure flag during each protected attempt. Use the existing recording
and Overview checks for pixel isolation. The
[API 30 framework screenshot API](https://android.googlesource.com/platform/prebuilts/fullsdk/sources/android-30/+/refs/heads/main/android/app/UiAutomation.java)
can return null. No production capture setting changes. Evidence:
`.scratch/local-test-Z4jf0sbj/`.

The corrected API 30 run passed all four methods. The 16 Toast receipts
cover both copy routes, both policy choices and all four languages. Each
unprotected control produced a screenshot. Each protected foreground
window retained its secure flag and its screenshot was unavailable, with
the exact generic local feedback event and clipboard bytes verified.
Cleanup restored the guest. Evidence: `.scratch/local-test-wiVzhTCp/`.

### API 30 editor selection toolbar

Six policy methods passed. The editor's native selection test passed its
unprotected pixel control, then found more than one exact owned accessibility
node labeled Paste after enabling protection. The ambiguity check is deliberate.
The runner did not collect the existing bounded popup trace, so this run cannot
identify whether the nodes are in the same toolbar, in a second window, or
transient during the policy change. Include the diagnostic's existing tag in
the synthetic capture and rerun the unchanged policy assertions before deciding
how to handle the ambiguity. Evidence: `.scratch/local-test-QOZyZaj2/`.

The diagnostic retry reproduced the failure. The OFF pixel reference was
the editor's in-page Paste button in application window 93. When the real
floating selection toolbar became observable, its separate owned window 96
exposed an exact Paste text node inside a Paste action. The original editor
button remained visible. Capture the editor window identity before the long
press. Then require a unique exact Paste label in a separate owned interactive
window and the same toolbar window and glyph bounds across OFF/ON/OFF. This
keeps the real selection, accessibility and pixel checks tied to the same
target. The two-owner policy fixture also currently activates the hidden
protection control from Home. Enter the actual protection page and tap its
visible control so the action follows the production route. Both corrections are
test-only. Rerun all seven policy methods before using this receipt.
[Android 11 floating toolbar implementation](https://android.googlesource.com/platform/prebuilts/fullsdk/sources/android-30/+/refs/heads/main/com/android/internal/widget/FloatingToolbar.java)
Evidence: `.scratch/local-test-tu1pmQMn/`.

An initial build caught the shared label helper's existing viewer callers.
Retain the original entry point and unfiltered window behavior for those tests.
The next build compiled, verified both disposable packages and the clean ordinary
APK, then received SIGTERM during emulator boot before instrumentation. Host
inspection established that its emulator PID, ADB transport and lock had retired.
The same guarded matrix resumed as a one-off host service. Evidence:
`.scratch/local-test-ehHjRfeN/` and `.scratch/local-test-IGKtMue4/`.

The service run passed all seven API 30 policy methods. The native selection
test found Paste in popup window 96 at the same bounds throughout, with the
positive screenshot, protected pixel exclusion, restored screenshot and unchanged
draft assertions all passing. The two-owner check used visible Settings controls.
The runner restored the guest settings and retired its transport. Evidence:
`.scratch/local-test-JgEhD7ff/`.

Both API 30 restart cells passed. Each fresh install started protected without
creating the preference, verified a refused protection change and an independent
preference commit, then checked the accepted choice in a different process.
The host recorded the target absent immediately after `am force-stop` before
phase two. The prior ON and prior OFF cells used separate fresh installations.
This completes the required API 30 cells. Evidence:
`.scratch/local-test-bB92d021/` and `.scratch/local-test-HJBtOvM4/`.

### API 36 large-text Sharing servers keyboard

At 150% portrait, English, Czech and Spanish reached a fully visible real
keyboard and committed the expected pair. In Russian the port had the correct
draft value, but the keyboard remained invisible for all 277 stable samples and
no IME animation began. The test requested the keyboard once immediately after
its click/replace sequence and did not prove the port was the served editor or
check whether the platform accepted the request. Android can refuse an unserved
editor. Apply the draft before the real edit-field tap, then observe the active
served editor before any explicit request, inside the original five-second
deadline. Keep the same real IME animation, inset geometry, physical Save and
commit checks. Record focus and the platform request result if this recurs.
Evidence: `.scratch/local-test-r4pX266E/`.

The corrected 150% portrait run passed all four locales. Each port was
focused and served with observed and finished keyboard animation and a
settled viewport before the real Save. Android accepted the fixture's one
explicit keyboard request in English. The physical tap was sufficient to open
the keyboard in Czech, Spanish and Russian. The unchanged app APK and the
restored guest were verified. Evidence: `.scratch/local-test-LLb3fVSG/`.

The first API 36 landscape run reached a landscape Activity but the first
physical Info tap yielded no tagged sheet. Espresso saw only the focused base
window. The guest receipt recorded the setting, which does not establish the
active input transform at the tap. Use the same WindowManager rotation lock
already verified for the landscape protection cell, before and after install.
Require the resumed sharing window to gain focus with its measured decor,
window metrics and display rotation agreeing before tapping. Keep the real
touch and tagged modal assertions. Evidence: `.scratch/local-test-hjpafuuq/`.

The corrected API 36 landscape run passed all four locales. Each recording
shows the focused 2400 × 1080 window, agreeing metrics, display rotation 1
and the exact Info, keyboard and Save path. The runner recorded WindowManager
rotation lock and restored the guest. Evidence: `.scratch/local-test-r8p2vtRn/`.

### API 36 Screen protection scroll coverage

The first 360 × 800 dp, 200% API 36 run laid out all 25 English warning
lines, observed the real failed protection write and reached the status.
The native swipe loop only observed the first warning part and three lines
of the second. Its gestures began 20 px from the bottom of the viewport,
where the platform also handles navigation gestures. Center the same
short, slow gestures in the measured viewport and record the scroll offsets
and content extent. Continue requiring all glyph lines to enter the visible
viewport plus the original failed-write and screenshot controls. Evidence:
`.scratch/local-test-pOxhxIXl/`.

The centered gestures passed the same API 36 narrow profile in all four
locales. English advanced from offset 0 to 1512 px and observed all 25
warning lines. The other locales likewise recorded actual offsets and
complete viewport coverage, alongside the unchanged protection preference.
Evidence: `.scratch/local-test-zN7NO8EP/`.

The next API 36 landscape cell reached all warning lines in English, Czech
and Spanish at 800 × 360 dp. The Russian Activity instead reported
360 × 800 dp despite the recorded user rotation lock, so the shape guard
correctly refused it. The guest's WindowManager supports a separate
`fixed-to-user-rotation` mode for app orientation requests. In this one cell,
read and preserve the existing mode, force the selected display rotation for
the whole test, and verify exact restoration. Keep the per-locale live shape
assertions. Evidence: `.scratch/local-test-dKtuIApq/`.
[WindowManager rotation command](https://android.googlesource.com/platform/frameworks/base/+/167b01edf8258a5846838a13b4051b2233bc82af/services/core/java/com/android/server/wm/WindowManagerShellCommand.java)

The fixed-mode rerun passed all four locales at 800 × 360 dp and 200% text.
In Russian, native scrolling reached the last warning lines at offset 1458 px.
WindowManager returned the requested `enabled` mode during the test and the
original `default` mode during cleanup. Evidence: `.scratch/local-test-woY2zF4X/`.

The API 36 wide run passed all four locales at 640 × 900 dp and 200% text.
All warnings and the status entered the real viewport. Together with the
API 30 runs, this completes all eight protection layout cells. Evidence:
`.scratch/local-test-wvyr2zg7/`.

### API 36 Overview return path

The combined supplemental run completed recording and found the real
unprotected Overview card with 27,769 marker pixels. The next protected
attempt lost editor focus but exposed only a SystemUI window at the first
inspection, and never admitted a launcher card. This is missing capture
evidence. The fixture currently returns from Overview by starting the editor
with an Intent and waiting for window focus. Return by touching the measured
card itself, then require the original resumed editor window and task before
the next Overview action. On another failed admission, record the terminal
window tree as well as the initial one. Keep the original bounded card
admission and all pixel assertions. Evidence: `.scratch/local-test-CtfmpNal/`.

The retry passed all four supplemental methods. Both Overview executions
observed the same original card bounds with 27,769 OFF marker pixels and zero
new marker pixels in each protected thumbnail before and after recreation.
Recording and all 16 localized Toast and exact clipboard receipts passed.
Evidence: `.scratch/local-test-5QDiwKd1/`.

All seven API 36 policy methods also passed. The exact native Paste label
remained within popup window 94 at the same measured bounds throughout the
OFF/ON/OFF checks. Evidence: `.scratch/local-test-sF64V9Oc/`.

Both API 36 restart cells passed all three methods and independently retained
the accepted prior choices after the real process stop. The core matrix is
complete across API 30 and 36 with 22 successful emulator cells and 74 selected
methods. The raw instrumentation, XML, APK and cleanup receipts were audited.
Restart evidence: `.scratch/local-test-ImiBlkZn/` and
`.scratch/local-test-VnTgi1QL/`.

### Installed TalkBack check

The owner authorized TalkBack on the emulator. Use the disposable API 36
sharing package and the existing archive check's real gesture approach.
Require an installed, enabled TalkBack service and touch exploration.
Verify the three contextual Info names and actual open/Close path, Language
and Menu controls in their own windows, and the sharing selector's two
checkable choices in one single-selection collection. Trigger the controlled
protection write failure through TalkBack's real double tap and check the
actual polite live-region event and unchanged preference bytes. Record
the service/version and restore the guest accessibility settings. The
emulator check observes the framework event with TalkBack active and does
not measure audio quality or speech synthesis.

The first owned API 36 TalkBack run admitted installed version
16.0.0.738667889 and reached each contextual Info and Close action. After
the Back gesture, Settings was destroyed before the Menu assertion.
The run had no independent receipt for the window or page before each
subsequent action. Add explicit heading receipts for each opened Info,
the returned Browsing page and Settings Home. Record the actual click and
window events to distinguish a stale test target from a production Back
transition. Preserve the real TalkBack gesture and the original failure
record. Evidence: `.scratch/local-test-ThSCA6BS/`.

The tracing run proved that the `UiAutomation` tap pair produced two
application click events. It opened two distinct JavaScript and Site checks
windows and issued two clicks on the original Back control. The first Back
did return to Home and the second closed the Activity. This trace does not
prove a single TalkBack gesture dispatches twice. Replace the fixture input
with the emulator console's hardware touchscreen path, keeping the active
TalkBack and exact focused-node checks. The host accepts only sequenced,
nonce-bound coordinates from the instrumentation process of its owned guest.
Require the original Back control to report a single click and keep the
window/content/status receipts. [Android emulator hardware events](https://developer.android.com/studio/run/emulator-console#event)
Original failed traces: `.scratch/local-test-8WY8uJYF/`.

The first hardware run confirmed one application Back click and reached
the real Menu and Language sheets. It then entered Screen protection in
Czech, so the expected English failure-event assertion timed out. The app
changes language only from the radio rows' click listeners. Strengthen the
fixture to establish focus through a single hardware touch before the
hardware double tap, wait for the exact modal window to retire, and prove
that closing Language preserved the English preference before continuing.
Keep the localized status and persisted-byte assertions. The recorded
trace does not yet establish which target TalkBack activated at dismissal.
Evidence: `.scratch/local-test-MbxAjPua/`.

The subsequent touch-exploration retry received SIGTERM after the launcher
was admitted and before instrumentation started. Cleanup retired the guest
and its ADB transport. This attempt provides no new TalkBack result.
Evidence: `.scratch/local-test-EiaPie9t/`.

The one-off host run reached the installed TalkBack service but its first
hardware touch failed to focus Browsing. The direct input mapper reported
raw axes of 0–32767 for both directions and an active 1080 × 2400 viewport.
The driver had sent screen pixels directly as raw absolute input, so that
receipt established console delivery to a different location. Parse the
actual direct touchscreen, require the expected active unrotated viewport,
and scale each bounded target into its measured axes. Preserve nonce,
process, sequence and range guards and record both coordinate systems.
Repeat with real focus and activation checks. Evidence:
`.scratch/local-test-5gkiWO7b/`.

The calibrated run translated the first target at screen (540, 533) to raw
(16399, 7284). The console acknowledged the touch, but the intended node
still did not gain accessibility focus. Add bounded TalkBack exploration and
focused-window observations and a read-only trace of the direct guest touch
device. Hold the single exploration contact long enough to distinguish it
from a double tap, retaining the fast two-tap activation and the exact focused
node requirement. Evidence: `.scratch/local-test-roLYAEgE/`.

The held-contact run recorded actual down/up events on the direct guest
touchscreen. It emitted a TalkBack exploration gesture, focused Browsing and
opened the page through the physical double tap. The next stationary contact
also reached the exact raw touchscreen coordinates, but emitted no new
exploration event and focus stayed on Back. Add a short motion wholly within
each target during the held exploration contact. Preserve exact focus before
activation and the fast real double tap. Evidence: `.scratch/local-test-O0Ql6H68/`.

One retry ended at disposable APK installation. Its successor demonstrated
physical focus and activation of Browsing again, then could not move TalkBack
focus from Back to Tor Info with the short touch. Retain physical touch
exploration for the Browsing admission. For the subsequent exact nodes use
Android's accessibility-focus action, as in the existing `ArchiveTalkBackCheck`.
Require that the service remains active and the same node is focused before each
real, calibrated hardware double tap. This still tests the original installed
TalkBack acceptance (contextual names, grouped radio choices, sheets and the
polite status event). It measures direct touch exploration on Browsing and
accessible focus plus TalkBack activation on the other controls. Evidence:
`.scratch/local-test-yyiukDrN/` and `.scratch/local-test-CtQwC9Zg/`.

The exact-focus run opened Tor and JavaScript Info and closed the original Tor
dialog. JavaScript's Close held accessibility focus, but the actual window did
not retire after the next double tap. The existing fast hardware pair had just
47 ms between the first up and the second down in the admitted kernel trace,
near the Android gesture detector's 40 ms minimum. Use a 95 ms gap and a 65 ms
press, comfortably inside the existing fast tap interval, and record the exact
kernel events for the next run. Preserve the one Back click and actual window
retirement assertions. Evidence: `.scratch/local-test-pCisIjhv/`.

The next run still missed initial Browsing focus. The kernel trace proves a
453 ms first contact at the right coordinates, so the double-tap cadence
change was not exercised. Earlier failed boots started instrumentation while
Android was still dispatching `BOOT_COMPLETED`; delivery finished 25–32 seconds
after instrumentation started in three captured runs. Wait for Android's
broadcast queues to become idle after package installation before starting
only this TalkBack test. This keeps the actual gesture and focus assertions
and removes the observed overlap with guest startup. Evidence:
`.scratch/local-test-kinKb0hv/`.
[Android CTS broadcast-idle check](https://android.googlesource.com/platform/cts/+/0f8d3b6f9cd3cc07458356b165f53b9b15bb9efd/hostsidetests/devicepolicy/src/com/android/cts/devicepolicy/BaseDevicePolicyTest.java)

After broadcast idle, all three Info names reached their real windows and
Tor and JavaScript closed. The Site checks window emitted accessibility focus
on Close, then its automatic initial focus moved to the Site checks text.
The fixture stopped before a double tap. Within the existing focus deadline,
wait for a stable focus interval on the exact node and re-request native focus
when the same owned window is still active. Issue one double tap after positive
stable focus. Preserve the physical first focus and all return assertions.
Evidence: `.scratch/local-test-2pcGcmHv/`.

The stable-focus revision was blocked by another missed initial exploration
gesture. The kernel and framework already positively verified physical focus
on Browsing in the earlier runs. All those app APKs share SHA-256
`2dc2f9194c704e78579ae0700dd559309e9a0ec25b557cbd3b6047bda2dad169`.
Carry the direct exploration observation on that exact artifact forward.
Start the full walkthrough by acquiring the original node with the same
stable native accessibility-focus action used subsequently, and require one
physical TalkBack double tap for each activation. Both evidence types are
required for the combined acceptance record. Latest intermittent exploration
result: `.scratch/local-test-8a37bbmq/`.

The stable-focus full run reached Site checks and re-established Close after
TalkBack's autofocus moved to the content. Tor and JavaScript dismissed. The
first Site checks Close double tap issued but its original dialog remained
open, with no application click event. Permit one physical retry only when
that exact owned modal still exists and its same actionable Close can regain
stable focus. Require that the original modal retire and the parent heading
return. The original Back and write-path assertions are unaffected. Evidence:
`.scratch/local-test-hoL1JeXa/`.

The installed TalkBack 16.0.0.738667889 run passed. Nineteen calibrated
hardware double taps included one bounded retry on the same Language Close
control. The test confirmed the Info names and their modal paths, one Back
activation, Menu, the four Language choices and unchanged English preference,
the Official/Custom single-selection collection and the selected Custom row
after reopening. The real protection action produced the polite failure
event with the saved bytes unchanged. The same app artifact also has the
earlier direct touch-exploration receipt. Accessibility settings and guest
transport retired. This establishes the framework event with active TalkBack
on the emulator; speech audio was outside the measured path. Evidence:
`.scratch/local-test-hKbEGquu/` and `.scratch/local-test-O0Ql6H68/`.

The final device audit contains 23 successful emulator cells and 75 selected
methods, including the installed TalkBack case. It matches actual guest facts,
APK hashes, raw instrumentation, exact XML and cleanup. Evidence:
`.scratch/p065-device-review-20261127/device-evidence-audit.json`.

### Final host verification

The fresh ordinary unfiltered Settings host build ran all 1,502 JVM tests
in 140 classes with zero failures, errors or skips. Debug assembly and Android
instrumentation source compilation succeeded. Debug lint reported zero errors
and 1,199 warnings. The ordinary debug APK SHA-256 is
`d7036893534a9fa16054ea9f596b82b08c120ea7e1a2e1f7ba9c0f2a32cf0f1f`,
matching all core device build receipts. The new runner and emulator health
checks passed 9 and 24 tests respectively. Evidence:
`.scratch/p065-device-review-20261127/host-final/`.

After the final TalkBack fixture correction, the ordinary Android test
compilation and debug lint were rerun on the exact review source. Both
passed. Lint retained zero errors and 1,199 warnings. All 18 production
source and resource hashes still match the source set of the accepted native
preview comparison. Evidence:
`.scratch/p065-device-review-20261127/host-final-android/` and
`.scratch/settings-rereview-corrections-20261124/model/preview-comparison.json`.

### Fifth review and dismissal-state reassessment

Independent reviewer `/root/p065_fifth_review`, `gpt-6.2-astra` at high
effort with fresh context, returned **REWORK** on scoped patch SHA-256
`696422b4d66bd0d63f02f1741fc81caebe742447735614a2d4a7231a14269f9c`.
It independently verified the scope, host and device evidence and reproduced
one P2 on the exact compiled app. Selecting Custom in the sharing selector or
pressing Close in Tor Info removes the actual dialog window synchronously.
Android posts its dismissal listener afterward. A save during that interval
currently writes the stale modal identity and a new Activity reopens it. The
previous tests drained the main loop before saving. The reviewer reproduced
both reopenings on API 36 Robolectric. Evidence:
`.scratch/p065-device-review-20261127/astra-review.md`.

The accepted model still applies. A surface the user closed has no visible
window to restore. The sharing draft and page scroll continue to have their
existing owners. Record a live surface from the dialog's actual showing state,
while keeping an independently restored surface pending its first opening in
the existing presentation owners. This corrects the earlier reliance on the
notification callback at the shared boundary, without changing dismissal,
dialog rendering, listeners, or persistence. Test both exact paths on both
skins by obtaining each Activity's real save bundle before the dismissal
message, then using that bundle to create a replacement. Verify the retained
page/choice and unchanged committed pair. The existing open, pending, and
before-first-layout tests remain required. Run the focused baseline first and
recheck the settled preview, ordinary host verification and affected emulator
entry points on the corrected artifact before another independent gate.

The two added model tests both failed on the reviewed source at the
fresh-instance assertion, reopening Tor Info and the selector respectively.
The corrected selector fixture verifies the actual checked-mode transition;
`RadioButton.performClick()` can return false after toggling through the
group listener. Evidence:
`.scratch/p065-device-review-20261127/host--dismiss-before/`.

Both new regressions passed on the corrected source in Clear and Zorro.
The unfiltered Settings host configuration passed 1,504 tests in 140
classes, with no failures, errors or skips. Ordinary debug assembly, Android
test compilation and lint passed; lint retained zero errors and 1,199
warnings. The corrected ordinary debug APK SHA-256 is
`3a2892e05f8a9c4a9b37ade0f03192d9d13304177c803649dae6faee347449e3`.
The first combined preview capture showed the protection read-error banner
in the 32 differing top images. That is a different policy state from the
approved gallery. Preserve that run, then repeat only the preview method in
its own worker, as in the approved capture. Evidence:
`.scratch/p065-device-review-20261127/host--dismiss-after/` and
`.scratch/p065-dismissal-review-20261127/host-final/`.

The isolated native preview passed. All 984 previous approved states were
captured, 968 PNGs matched byte for byte, and the other 16 differ only on
pixels 814–821 where the scroll indicator fades. The scroll receipts match
both the approved and fifth-review galleries. This verifies that the saved
modal correction leaves the approved settled UI intact. Evidence:
`.scratch/p065-dismissal-review-20261127/preview-comparison.json`.

The first corrected API 30 emulator boot timed out before instrumentation.
Its process and ADB transport retired, and the same guarded check passed on
retry with all 14 methods. Evidence: `.scratch/local-test-TeTBlMq2/` and
`.scratch/local-test-Bpoh7n5V/`.

The owned API 36 guest timed out twice at its usual 2 GiB/two-vCPU request
and then once at the documented 3 GiB/four-vCPU request. The latter reached
the Android package manager's data scan. All three attempts ended before
instrumentation and retired the owned transport. A scratch copy of the runner
extends only the cold-start property polling limit from 120 to 300 iterations.
The checked-in runner and host resource caps, admission floor, launcher/ANR
checks, exact instrumentation and cleanup requirements still apply. Evidence
for the three attempts and the single-line local runner diff is in
`.scratch/p065-dismissal-review-20261127/`.

With the longer wait, the 3 GiB/four-vCPU run reached both launcher gates and
started instrumentation. Android then recorded multiple startup ANRs. Its
launcher ANR dialog took and held input focus over the pURL Activity. The
sharing class failed eight methods, including the actions that lost focus
and the paste that retained its earlier value. The original re-creation case
passed in the same run. Preserve this failed run and the focus trace. Retry
the same exact methods with the original guest sizing and the bounded longer
boot wait. Evidence: `.scratch/local-test-9PYqH0OU/`.

The original-size retry also reached both launcher gates. During
instrumentation, System UI's startup ANR window took focus from the pURL
Activity. Preserve the guest's ANR and focus observation. The repository's
process-only NVIDIA GLES profile kept the original guest sizing and resource
caps. The runtime reported the RTX 4050 GLES translator with Vulkan disabled.
The owned guest reached healthy launcher focus 47 seconds after launch and
passed all 14 baseline methods, followed by package, display and transport
cleanup. Evidence: `.scratch/local-test-syCffQaU/` and
`.scratch/local-test-JfGqNLpb/`.

On the corrected APK, the first installed TalkBack retry passed Browsing and
the three contextual Info interactions. The host rejected an out-of-display
request for Menu Close while the framework still reported focus on that node.
The next guest acknowledged the first four hardware gestures, but the fourth
produced no JavaScript Info click or dialog. Preserve both failures and the
exact raw receipts. The device fixture now requires the refreshed, focused
node's visible bounds to stay at the same in-display position for its existing
350 ms stability interval, within its existing six-second deadline. The
driver still refuses out-of-display coordinates and requires the same owned
process, nonce and sequence. Actual clicks, headings, selection, committed
bytes and polite-event assertions remain required. Recheck only the installed
TalkBack path on this instrumentation-only adjustment. Evidence:
`.scratch/local-test-MQnBU3nz/` and `.scratch/local-test-IJ8Xcp5I/`.

The adjusted fixture passed the full installed TalkBack walkthrough on API 36
and completed its cleanup. TalkBack 16.0.0.738667889 received 19 recorded
hardware double taps, including one bounded retry for Close on the original
JavaScript Info window. The walkthrough confirmed Back, contextual Info, the
Menu and Language sheets, the single-selection selector and retained Custom
choice, and the polite framework event for the failed protection write with
the previous bytes preserved. Speech audio was outside the measured path.
Evidence: `.scratch/local-test-zrqipJnC/`.

The corrected-device audit verifies all 29 selected methods, the actual SDK/
ABI and 4 KiB page size, each APK hash, raw instrumentation and exact XML, and
guest cleanup. The three passed cells used the same corrected disposable app
SHA-256 `55201747bcbcf890edb32327009096b2d6da21abbf1e2e538ee677dca1a8a96c`.
The two baseline runs retain their own test APK identities. The final TalkBack
test APK is `1aaa1f99863693269374c2c87bc3a0313248ce57aa98c9f47adf3c298ef580ff`.
The full earlier matrix and separate direct touch-exploration observation
remain associated with the earlier app artifact. Evidence:
`.scratch/p065-dismissal-review-20261127/device-recheck-audit.json`.

The original host incremental assemble and the clean ordinary recheck
have different APK hashes. The clean ordinary build and the disposable
build both disassemble to the corrected `Dialog.isShowing()` save guard.
The clean ordinary APK SHA-256 is
`3cc6ddbd4d741fcbf6bbed206c16f9a435a78a0cc3c7ccf06bf0511eb98825ab`.
The host suite and device evidence are tracked with their own exact build
identities.

Ordinary Android test compilation and debug lint passed again after the
TalkBack fixture correction. Lint reported zero errors and 1,199 warnings.
The device runner and emulator-health suites passed all 33 tests on recheck.
Evidence: `.scratch/p065-dismissal-review-20261127/host-final-android/`.

## Completion coverage and review authorization — 2026-11-27

The approved design and preview checkpoints are recorded above. The selected
changes in the current candidate extend the Settings presentation, its server
screen and their verification. The reassessment's restoration model supplies
the lifecycle cases. This coverage map combines it with the approved display,
input, and ownership checks.

| Entry and owner | Required outcome and relevant cases | Evidence |
| --- | --- | --- |
| Settings landing, focused pages, and Menu/Language in `SettingsPresentation` | Real Back and menu entry preserve navigation. Language selection remains explicit and the dismissed sheet leaves the current choice intact. Controls and warnings stay reachable across the approved skins, appearances, locales, and text sizes. | `SettingsSectionsHostTest`, Settings/navigation host classes, native comparison and installed TalkBack walkthrough. |
| Contextual Info and page positions in `SettingsSurfaces` and `SettingsPresentation` | Pending, live and dismissed windows restore according to the actual user action. Keep positions through repeated recreation and through saves before first layout or dismissal callback. Contextual Info exposes the original warning text and an actionable Close. | Restoration model S1–S4 and M1–M5, both new dismissal regressions, approved preview comparison and installed TalkBack walkthrough. |
| Transfer servers entry and selector in `SharingServersActivity` and `SharingServersPresentation` | A selector waiting for a read respects a newer Info action. Custom retains the exact draft after selection and immediate recreation. Preserve current effective addresses, invalid paste, atomic Save and Restore, deadline, error handling and owner retirement. | Restoration model P1–P6 and the selector dismissal regression, both corrected sharing baselines, and earlier large-font and landscape cells on the prior app artifact. |
| Appearance and Screen protection through `SettingsActivity` and the original preference owners | Keep independent appearances and deferred activation. Preserve warning reachability, default protection, failed-write behavior, and prior bytes through restart. Exercise the status event with installed TalkBack. | Settings host suite and previews, prior scoped policy, restart, input and protection device cells, and the corrected TalkBack run. |
| Ordinary and disposable build entry points | Exact test selection, proven SDK/ABI/page size, unchanged runtime guards and diagnostic exclusion from the ordinary build. | Runner and health regressions, clean ordinary artifact checks and both device audits. |

The process-only integration at `f0b554e` changed four workflow documents
outside the slice. The current packet is reconstructed against that base and
compared against both the fifth completed review and the candidate saved at
the pause. Runtime and preview evidence keeps its exact original artifact
identity. The wider appearance suite's reported outside-scope failures and
the C01 deferral remain recorded above.

Five independent reviews reached verdicts. The next launch was interrupted
at the owner's stop and produced no verdict. Completion requires an independent
approval of this corrected candidate and scoped local integration. The sixth
round requires explicit authorization under the current review workflow.

## Sixth independent review and reassessment — 2026-11-27

The owner authorized one full review. Fresh Astra 6.2 at high effort
(`/root/p065_completion_review`) returned **REWORK** on patch SHA-256
`5ca36efdb2c62dab9683132ec84e2cea71cab53c9541d8c1dbd8d802bedb594a`
at base `f0b554e8752b54cd031415a8caa2de8828b1f973`. The reviewer
reconstructed tree `4c9ce07e7af330f55a6b984ce8cbec1c82fd6c76`, accounted for
all 59 paths, checked the prior and corrected device and host receipts, and
confirmed the fifth-round dismissal correction. It returned one P2 and identified
no other findings. Evidence: `.scratch/p065-completion-review-20261127/`.

The approved Appearance page has one deferred-appearance warning. Other
pages keep the global banner and the existing safe-boundary behavior. The
reviewer changed skin through the real Settings control and writer in Clear
and Zorro. After the Settings callback correctly hid the global banner, the
Sharing servers Activity's callback caused the shared refresh to show it
again. Both warnings stayed visible with identical localized text and polite
live-region settings. Reproducer and output are in `appearance-callback-repro/`
under the review packet. Speech audio was outside this check.

The original design kept the preference and session owners while composing a
new page. Earlier findings showed the need to query real window state at save
time. This finding exposes a separate ownership assumption: Settings and the
shared Activity base both write the global banner's visibility, and the
single-warning test only exercised the order in which Settings writes last.
Changing callback order or adding another cleanup would leave competing writers.
Removing the shared broadcast would also change feedback in adjacent Activities.

The proposed correction keeps a single writer for the global banner in
`AppearanceActivity`. Its refresh consults whether the current page owns its
own warning, and Settings uses that same refresh on page changes. Other
Activities retain their original global-banner rule. Preserve the existing
preference/session owners, appearance status presentation and dismissal fix.
Run the regression before and after the change through both callback orders in
both skins, including Back to Home and the adjacent Activity's own banner.
Verify affected host tests, ordinary build and lint, and compare the affected
approved native previews. Reuse prior results whose relevant inputs still
apply. The owner authorized the targeted correction and verification. Any
subsequent independent review requires its own authorization.

The in-tree Clear and Zorro regressions each exercised both callback orders
and reproduced the duplicate when the Sharing servers callback ran last.
They also exercise real Back and check the adjacent Activity's retained banner.
`AppearanceActivity` now owns global-banner visibility and consults the current
page on every refresh. Settings provides that decision and uses the same
refresh when rendering the page. The local status and appearance session
remain with their original owners. Failed-before evidence is under
`.scratch/p065-appearance-warning-20261127/before/`.

The corrected candidate passed all 51 selected host tests in six classes,
including both callback orders in both skins, one visible polite warning on
Appearance, real Back to Home and retained feedback in Sharing servers. Debug
assembly, Android test compilation and lint passed. Lint reported zero errors
and 1,199 warnings. The resulting ordinary debug APK SHA-256 is
`420162a068ff7fc61b1d491a411f4b6e272fe6ff82cca55d3b1802a0ac0ca248`.
Evidence: `.scratch/p065-appearance-warning-20261127/after/`.

The isolated native recapture produced all 984 approved states. Of those,
962 images match the approved PNGs byte for byte. The other 22 differ only in
the scrollbar strip, with identical scroll receipts. Compared with the
sixth-review gallery, 978 images match byte for byte and the remaining six
differ only in that strip. Both pending Appearance pages match the approved
composition. Evidence: `.scratch/p065-appearance-warning-20261127/preview-comparison.json`.
The recorded emulator and TalkBack results remain associated with the earlier
artifacts. The new callback order was exercised on the host.

## Local integration

The owner approved the displayed Clear and Zorro pending-warning previews
and authorized one seventh independent review on 2026-11-27. Fresh Astra 6.2
at high effort (`/root/p065_seventh_review`) returned **APPROVE** for patch
SHA-256 `633d7cf0eb5514e26aff4ef24fc0ed974120033611e74b20f1955f20a0424322`
against `f0b554e8752b54cd031415a8caa2de8828b1f973`. The reviewer
reconstructed tree `6e2058d6fb9f28d4d06696a593951864b95789e5` from both the
complete patch and the five-path delta. It accounted for all 60 changed
paths and all outside-scope entries, and closed the prior P2. It reproduced
the corrected callback behavior in both skins and verified that selecting
the active skin clears pending feedback in Settings and Sharing servers.
It independently repeated the 33 runner and emulator-health tests and
checked diagnostic exclusion in the final ordinary APK. It reported no
additional actionable findings or missing required checks. Evidence:
`.scratch/p065-banner-candidate-20261127/` and
`.scratch/p065-appearance-warning-20261127/`.

This commit integrates the reviewed slice onto local `main` and regenerates
the topic board. The original 75 device executions and the 29 dismissal
rechecks, including the installed TalkBack walkthrough, retain their
recorded earlier artifact identities. The final banner callback and reversal
checks were host checks. C01 and the reported outside-scope wider-suite
failures keep their recorded dispositions.
