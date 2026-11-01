Current disposition, 2026-11-01: this is the historical implementation record.
Its older runtime prohibition and pending gates were superseded by later user
authorization and recorded offline checks. See the
[local integration record](../P-054-local-integration.md) and final UI follow-ups
for current evidence and actual verdicts. C01 remains deferred; no network testing.
Earlier failed/unrun results below remain historical, not relabelled as passing.

# P-054 historical host progress

Source baseline: canonical main `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`.
Worktree topic: `codex/p054-selectable-skins`.

The user explicitly approved implementation and U-3, then B-1/B-4 amendments,
and requested faithful preservation of all app and B/E design features. Device
work remains prohibited: no emulator/phone/ADB operation or runtime testing.
No final repository review or integration has occurred.

## Preliminary results (superseded source, not current acceptance)

- First host compile attempt could not write the installed Gradle wrapper lock
  inside the restricted filesystem; subsequent authorized host runs used the
  installed caches through normal escalation.
- First native task invocation selected `/usr/local/go` (Go1.26.4), which correctly
  refused the pinned1.26.9 contract. Subsequent runs selected the existing local
  pinned SDK under `remaining-transfer-gate-1/toolchain/go`; no SDK download.
- First Java compilation found7 errors: base onCreate visibility and two
  adapter-context substitutions. Those were corrected before subsequent checks.
- The first focused JVM run passed14 appearance tests:6 policy/session and8
  durable-record cases. Their source has since changed; current rerun is pending.
- First resource-host run passed3 tests for inflation/configurations/contrast.
  Its screenshots used a platform inflater and its composition was rejected by
  the user. This is **not** evidence of selected-design fidelity.
- A subsequent resource run used an AppCompat Activity inflater and passed3 tests
  in42s, but remaining blank-data/background/night-qualifier issues were identified.
  The layouts and harness are under active revision and need current-source checks.

## Authorized remaining host work

Faithful B/E layout and real presentation binding completion; actual user-requested
Sonnet5.5/medium adjustment and Opus5.5/medium scoring (up to3 rounds); meaningful
current-source JVM checks, host renders/inspection, debug/release assembly, lint,
and production resource/DEX/manifest diagnostic/mock exclusion checks. Record exact
source/artifact identities only after those final source checks settle.

## Required unrun runtime acceptance

Actual API30/current Android: both skins/all modes and system toggles, independent
persistence/restarts/write failures, all real screens/states/dialogs/actions,
rotation/process restoration/focus/keyboard, 200% text/compact/wide/en-cs-es-ru,
accessibility semantics and warning visibility, preserved route generations and
consents, library/reader/transfer ownership and cancellation, original retirement,
background rules and absence of appearance-driven request/form/data replay.
Runtime authorization has not been given; none of these checks is claimed.
The final Astra/high gate and reviewed local-main integration remain pending.

## Current partial-source focused host run — after Sonnet round1

`:app:testDebugUnitTest` with `-PpurlAppearanceHost=true`, pinned JDK25/Go1.26.9,
one Gradle worker and2GiB heap passed the filtered Appearance and ArchiveChildRoute
suites. Actual counts are listed below. This includes real PurlActivity contexts
under Robolectric with a deliberately plain host Application (no production native
engine installation), not merely resource inflation. The tests check durable write
refusal, pending-selection draft/Undo/context preservation, normal final closure
activating the next session, and direct uiMode callback deferral without an Activity
launch. They do not establish actual Android configuration dispatch, native route/
worker retention, WebView traffic or device/runtime acceptance.

- `crypto.crab.app.purl.ui.AppearanceHostLifecycleTest`: 4 tests, 0 failures, 0 errors.
- `crypto.crab.app.purl.ui.web.ArchiveChildRouteTest`: 5 tests, 0 failures, 0 errors.
- `crypto.crab.app.purl.utils.AppearanceStoreTest`: 8 tests, 0 failures, 0 errors.
- `crypto.crab.app.purl.utils.AppearanceTest`: 6 tests, 0 failures, 0 errors.

Total: 23. Main-source digest: `f87e5a31db7dba0007eda677b76dcbad3acafa9a32e84ede6ece0412dd87e38c` (SHA-256 over the ordered
path/content-hash records retained in the ignored source manifest). The source is
still incomplete and may change after Opus feedback; revalidate affected checks.

## Actual core-screen render failure — round1 source

The subsequent `ActualCoreScreensHostTest` run failed (1 test, 1 error) before
finishing its matrix: the live editor's second parameter row could not resolve
`parameter_name_add` after its legacy generated-ID reassignment. This test creates
the actual Main/Purl/Settings controllers with synthetic local input and a plain
host Application; it does not install native engines or fetch a page. Sonnet
round2 received the failure and the related Zorro Flow-reference binding finding.
The test and its incomplete images are not passing visual evidence. This filtered
run overwrote the normal Gradle result directory; the earlier23-test pass above
is a separate recorded run, not the result of this failed render command.

## Independent layout review — round1

The user-requested fresh Claude Code Opus5.5/medium review returned **REWORK**:
B **7.0** and E **6.5**, below the original comparison thresholds B8.4/E8.3.
Whole-app coverage was **UNSCORED/INCOMPLETE**. The actual report is preserved in
`docs/design/P-054/layout-rounds/opus-round1.md`; Sonnet5.5/medium is implementing
round2. These scores do not grant runtime or implementation acceptance.

## Round2 intermediate actual-controller failures

The expanded host run found two actual failures in the four-case
`AppearanceEntryHostTest`: output headings had no `labelFor` relationship, and
the folded tips container reopened after configuration recreation. Its typed-home
versus external-Share cases passed. The same result set recorded passing
AppearanceHostLifecycle4, AppearanceStore8, Appearance6, ArchiveChildRoute5 and
ActualCoreScreens1 (the144-capture matrix). That is28 tests with2 failures, not a
green run. Sonnet received the tests during its adjustment stage and is correcting
the source; current-source reruns are still required. The new three-case
ExplicitVisitIntentHostTest was not included in that filter and remains unrun.

## Round2 partial-source correction checks

The next root host run passed30 focused tests: AppearanceEntry4,
AppearanceHostLifecycle4 (including focus/selection preservation), AppearanceStore8,
Appearance6, ArchiveChildRoute5 and ExplicitVisitIntentHost3, all without failures
or errors. Main-source digest:
`affe54b7d769fd8fd197804c17b9cdd8c21321c37fc75071bb5439b0b3ee07da`.
Ordered path/content hashes, host-input hashes and artifact hashes are retained in
`.scratch/P-054-layout-rounds/root-host-source-round2-intermediate.json`.

Instrumentation APK compilation initially failed on two removed warning-view IDs.
The actual complete Sharing Servers warnings remain in production; the test now
finds their visible localized text and retains wrapping checks. The subsequent
`:app:assembleDebugAndroidTest` passed in52s. This only compiles/packages the tests;
no instrumentation, emulator, phone or ADB operation ran.

Sonnet's initial round2 handoff still listed required viewer/Library/Visit/wide
composition work as unbuilt. It is preserved as
`docs/design/P-054/layout-rounds/sonnet-round2-initial-handoff.md`. Round2 continues
before Opus review2; this intermediate green host result is not whole-app layout
acceptance. Revalidate affected sources after completion. Full JVM/debug/release/
lint/artifact checks and all required runtime acceptance remain pending.

## Completed round2 submission and actual review

Frozen production source digest:
`ef22e22cebc04700c7aec1197b8946bdfc0fd68660e8e5f320aeb673258f6083`.
The source/host-input records, actual35-case result counts and image counts are in
`.scratch/P-054-layout-rounds/root-opus2-submission.json`. All35 focused cases
passed, including actual Settings selection/write-failure behavior. Renders:
240 actual core,320 actual secondary,256 synthetic Library presentation states
through the real Activity/Rows,1088 resource frames and1088 tall resource frames.
Read Sonnet's final report for unrendered states and host-only limits.

Fresh actual Claude Code Opus5.5/medium session
`600a27bb-84cc-4e42-a9d0-e128d521b422` returned **REWORK**: whole-app B **7.3**,
E **7.0**, below8.4/8.3. Core-only subscores around8.5/8.3 are explicitly not the
gate. Viewer, Library/live, I2P, compact actions and bound-state evidence remain
material findings. The exact report is preserved in
`docs/design/P-054/layout-rounds/opus-round2.md`. Round3 is the final allowed
adjustment/review round.

## Ordinary host checks on that frozen source

- Full ordinary JVM: **1255 tests,0 failures/errors/skips**,109 classes.
- `assembleDebug` and ordinary unsigned `assembleRelease`: passed.
- `lint`: **failed**,169 errors and960 warnings. Errors:4 WebViewLayout,
  1 MissingConstraints,2 Orientation,162 AppCompat UseAppTint. Full report and
  structured error list are preserved beside the source records. Do not suppress
  these to pass; fix the production layouts.
- The combined command stopped at lint, so its following instrumentation assembly
  did not run. The earlier partial-source52s assembly pass is not a current-source
  replacement.
- Actual APK DEX inventories show no definitions from the inventoried excluded
  test/diagnostic/host classes (including nested classes), nor the checked JUnit/
  Robolectric/standalone-host packages. Compiled resource and asset inspection
  also finds none of the unique excluded-source names/files checked.
- Decoded actual manifests verify ordinary package,minSdk30,targetSdk36 and
  non-exported uiMode-handling Visit/ExplicitVisit entries. This is packaging
  evidence, not routing/runtime acceptance.

Debug APK SHA256: `053a4974a0217fab599514d7c16b9f0e6724e4b02ecd923c985467af059cbecf`.
Release APK SHA256: `307864c36d7130a26d2edce629b35d3fc7e6326acba43416cbced4fbedb7e353`.
The DEX checker correctly detected known test classes in the instrumentation APK
as its negative control. The22 portable original reference documents/images
still match the original read-only inputs.

## Additional status-inset host failure

The separately added `AppearanceChromeHostTest` failed (1 test,1 failure) on
Zorro Light: app-drawn status-inset contrast with the requested icon tone is
**1.1549985:1**. It uses synthetic insets and app-view pixels, not Android system-UI
capture; it is not included in the35-case pass. Root's correction notes link the
current official edge-to-edge guidance. Sonnet round3 must correct this; actual
API30/current-Android system-bar verification remains unrun.

The frozen-source APK and test evidence must be revalidated for affected changes
after round3. No device work, final Astra gate, integration or completion is claimed.

## Round3 frozen host handoff — design verdict pending

Production source digest:
`fae358bc3d7c42a809581faa955bdb523f53387e1033cbf3a2d41c185703deb8`.
Ordered production and validation-input hashes, current result counts and image
counts are sealed in `.scratch/P-054-layout-rounds/root-opus3-submission.json`.
Root reran the focused suite after Sonnet's final production edit: **37 tests,
0 failures/errors/skips**, including the previously failing status-inset contrast
case and actual bound route sheets. The results/log are preserved separately.

The sequential ordinary checks passed:1255 JVM cases/109 classes with no failures,
errors or skips; debug and unsigned release APK assembly; lint with **0 errors,
929 warnings**; instrumentation APK assembly. The resource harness passed4 cases.
These are functional/packaging host checks, not performance or runtime acceptance.

Current PNG counts:240 core,320 secondary,768 Library presentation states,192 bound
route sheets,1280 bound resource/component frames. The older standalone `renders`
and `renders-tall` directories are explicitly stale and not claimed as current.
Synthetic states never establish native readiness, storage, transfer or route
authority. About still has only the recorded resource/host-provider-limited scope.

Actual rebuilt APK inspections again found no inventoried excluded class
definitions, unique excluded resource names or fixture assets. Decoded manifests
verify ordinary package,minSdk30,targetSdk36 and internal uiMode-handling entries.
Debug SHA256: `f8360c1b015737807a5a1a67b702616385366415817f2f7ef04868a301616804`.
Release SHA256: `16cd0a9755dabf2b1ca22ac0af82d962315277408fd6e325f9746d03944000e7`.

Root then adapted test-only lookups for pinned Library/live decision controls and
the moved I2P elapsed row, retaining actual clicks, state/privacy assertions and
list-control scoping. The subsequent instrumentation packaging passed in31s;
no instrumentation/device execution occurred. Production source was unchanged.

Fresh actual Opus5.5/medium session
`a4c170d4-2638-4e75-b265-2c12f849ff58` is reviewing this third and final submission.
Sonnet's admitted missing controls are not accepted feature omissions; root's
source checks in `root-round3-handoff-notes.md` distinguish real constraints from
missing entry mappings. No fourth scored round is authorized. All actual device
acceptance, final fresh Astra/high and local-main integration remain unrun.

## Final round3 verdict and stop — 2026-10-23

The fresh actual Opus5.5/medium session identified above returned **REWORK:
B7.7 versus8.4; E7.4 versus8.3**. The verbatim report is
[Opus round3](../../design/P-054/layout-rounds/opus-round3.md). The three-round
user limit is exhausted. No further layout correction or scored submission ran.
The [mandatory reassessment](../../design/P-054/layout-rounds/round3-reassessment.md)
records the state/viewport diagnosis and recommended next work.

Remaining findings include clipped viewer privacy/recovery content at compact/
large text sizes, excessive dock height, incomplete I2P state/action grammar,
missing Send/E workflow/Saved overflow features, and incomplete actual-screen
render coverage. No omission is accepted as a spec conflict or waived feature.

The frozen production source and successful host checks above remain unchanged.
Final `git diff --check` reports five trailing-whitespace blank lines, each at
line7 of the B about, bookmark-transfer, guide, I2P-names and sharing-servers XML
layouts. This minor formatting failure is preserved with the reviewed source;
do not describe all checks as green. It is separate from the blocking design
defects. Instrumentation packaging is compilation only, with no test execution.

All2800 current PNGs and their content identities are preserved separately in
ignored `.scratch/P-054-layout-rounds/round3-render-evidence/`. No device work,
final implementation review, commit or integration is claimed.

## Round 5 host checks — 2026-10-23

Source digest `430068ad8148ecaf31ac5f54335bff06c36efce2ad39165f6fdfef274db9a357`. Host only: focused appearance/actual
scene set 40 tests, appearanceHost 4, ordinary JVM 1255 (109 classes), all with zero failures; debug, unsigned release and
androidTest packaging exit 0; lint 0 errors/934 warnings; no diagnostic markers in the debug/release DEX. Fixtures remain
synthetic presentation evidence; no runtime, Astra/high review or integration has run, and no round5 design score exists.
Details, failed attempts and image inventory: [Sonnet round 5](../../design/P-054/layout-rounds/sonnet-round5.md).

Round 5 completion pass (final source digest `bbd48b461849916b2658a7f3f9c5c7e807d67769426a43593854a6e78158ffb5`): focused 40, resource 4, ordinary 1260
(110 classes), all zero failures; debug/release/androidTest packaging exit 0; lint 0 errors/924 warnings; no diagnostic markers. Route-check lists (Tor/I2P),
Network-details row, B pill icons, E mascot/dashed Load/joined segments added; three template choices await the human
([proposal](../../design/P-054/layout-rounds/round5-compatibility-proposal.md)). Still no runtime, review score or integration.

Round 8 pass (final source digest `e76cc4e00a0a02dfd5f4fa50b46d7e60f0733b73023657d8e1cb60429c0ca3b4`, 1133 files): focused 41 (16 suites), resource 4, ordinary 1260 (110 classes), all zero
failures; debug/release/androidTest packaging exit 0; lint 0 errors/917 warnings; no diagnostic markers in the debug/release DEX. I2P state order, Zorro large-text status/dock, inspector hierarchy, es "Descartar", the
fixture inputs and a Saved editor/transfer/I2P names/delete-confirm composition test were added; the large-text warning presentation (H1) awaits the human's decision. Host evidence only: no runtime, Astra/high review or
integration has run, and no round 8 score exists. Details, preserved attempts (including the lost scene-iteration logs) and image inventory: [Sonnet round 8](../../design/P-054/layout-rounds/sonnet-round8.md).

Round 8d (approved compact warning; final source digest `9c6c000fe37aa60a95627da812aa20701dc216c1fe93fa42b451116718c4c907`, 1133 files): focused 41, resource 4, ordinary 1260, all zero failures; debug/release/androidTest packaging exit 0; lint 0 errors/918 warnings; no diagnostic markers in the DEX.
The human approved the compact all-size warning (SPEC U-3 item 7 clarification) and cap 11. 320×480@200% is a measured limit (lead/forms commands need scrolling in cs/es/ru). Host evidence only; no round 8 score, runtime, Astra/high review or integration. See [Sonnet round 8 §A](../../design/P-054/layout-rounds/sonnet-round8.md).
