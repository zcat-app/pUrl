# Shared agent guide

This is the canonical repository guide for Codex, Claude Code, and other coding
agents. `CLAUDE.md` imports this file. Update shared instructions here.

## Project and reference files

pURL ("pure URL") is a small Java Android app that removes tracking query
parameters before sharing or opening links. It also has an address book and a
privacy-oriented viewer with optional Tor routing, JavaScript controls, request
inspection, and MHT archiving. Package: `crypto.crab.app.purl`.

- [docs/SPEC.md](docs/SPEC.md) defines the baseline product contract. Read its
  relevant requirements before behavior changes. [docs/design/](docs/design/README.md)
  holds proposed approaches and open decisions; proposals are not accepted behavior.
- **Spec changes require the user's explicit approval.** Do not create, edit,
  replace, or delete product-spec content without approval for the proposed change.
  General implementation authorization does not authorize spec changes. Present
  the proposed amendment and its behavior/capability consequences for approval;
  never weaken the spec to fit an implementation or make a failing check pass.
- Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before changing URL cleaning,
  intent routing, browsing/Tor, persistence, or localization. It includes the screen map.
- [docs/HANDOFF.md](docs/HANDOFF.md) is a dated session record with findings and
  proposals. Consult it for related follow-up work; recheck its Git state, test
  results, and hypotheses. Its historical workflow proposal is superseded by
  [docs/process/workflow.md](docs/process/workflow.md).
- [docs/plan/README.md](docs/plan/README.md) indexes candidate improvements. Use the
  workflow and [ticket template](docs/process/ticket-template.md) for selected work;
  the candidate list does not authorize implementation by itself.
- Substantive improvement reviews use an independent fresh-context **Astra
  (`gpt-6-astra`) agent at high reasoning effort**, following
  [the reviewer procedure](docs/process/reviewer-prompt.md). Spawn it with no
  inherited conversation history; record its actual verdict and evidence.
  Do not run a separate pre-review agent. Implementation analysis, meaningful tests
  and a brief implementer correction check lead directly to this independent review gate;
  that check is not another full review.
- [docs/agents/COMPARISON.md](docs/agents/COMPARISON.md) explains how this guide
  combines repository initialization with the previous Claude guide. Its input
  snapshots are historical evidence, not additional instruction sources.

Cleaning and address-book operations are local; browsing uses the network. The
product has no application backend. Keep that design unless a requested feature
explicitly changes it.

## Repository map

- `app/src/main/java/crypto/crab/app/purl/`: application sources.
  - `ui/`: screens; `ui/preprocess/`: selection/deep-link routers;
    `ui/addressbook/`: saved links; `ui/web/`: viewer, archive, and console.
  - `utils/`: URL, networking, preferences, locale, and UI helpers.
  - `url/` and `enums/FastCleanEnum.java`: parsed parameters and known-site rules.
  - `model/`: Realm entity/DAO; `tor/TorActivity.java`: Tor lifecycle base class.
- `app/src/main/res/`: layouts, strings, themes, and images.
- `app/src/main/AndroidManifest.xml`: Activities, intents, and permissions.
- `app/src/test/`: JVM tests; `app/src/androidTest/`: device tests.
- `gradle/libs.versions.toml`: dependency/plugin versions and aliases.

## Build and validation

Use the checked-in Gradle wrapper from the repository root. Current configuration:
Gradle 9.8.0, AGP 9.4.1, Java 11 source/target, compile SDK 37.1, target SDK 36,
minimum SDK 26.
Java source compatibility is separate from the JDK that runs Gradle.

Use JDK 25 for Gradle, with an Android SDK configured through `ANDROID_HOME` or an
untracked `local.properties`; install platform `android-37.1`. The workstation JDK
is `/usr/lib/jvm/java-25-openjdk-amd64`; use your own installation path elsewhere.
Gradle 9.8 supports this JDK. Realm Java 10.19 requires the module-scoped
`android.newDsl.optOut=:app` compatibility setting; reassess it before AGP 10.

```bash
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 # adjust for your machine
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest -Dorg.gradle.java.home="$JAVA_HOME"
./gradlew :app:lint

# One test (currently a template example):
./gradlew :app:testDebugUnitTest -Dorg.gradle.java.home="$JAVA_HOME" \
  --tests 'crypto.crab.app.purl.ExampleUnitTest.addition_isCorrect'

# Requires a connected device/emulator:
./gradlew :app:connectedDebugAndroidTest

# Release build; Gradle has no signingConfig:
./gradlew :app:assembleRelease
```

For local release-variant device checks, use
`./gradlew --init-script scripts/test-release.init.gradle :app:connectedReleaseAndroidTest`.
This opt-in script signs the non-debuggable release with the local debug key for
instrumentation only. Do not distribute its APK; normal release builds retain the
existing unsigned configuration.

On this workstation, prefer [the resource-aware local runner](docs/process/local-testing.md)
for device work: `scripts/test-local.sh --check`, then `--smoke` for a controlled
trial, `--full` for the full debug suite, or `--release` for non-debuggable
release instrumentation signed only with the local debug key. It limits resources,
builds before starting the emulator, and stops the emulator before review. Do not bypass its
memory guard or default back to forced software rendering. Use the raw commands
above where this Linux/systemd runner is unavailable, with equivalent resource care.

Choose validation for the change: meaningful JVM regressions for parsing/helpers,
debug assembly for Java/resource/manifest edits, and lint for affected Android
code. Intent resolution, Tor readiness/restart, WebView requests, locale changes,
and archive import/export need device checks when those behaviors change. State
which checks ran, failed, or were unavailable; a build is not runtime verification.
For documentation-only changes, check instructions, paths, links, and the diff.

CleaningAccessibilityTest covers P-038 localized labels, occurrence/state metadata,
real touch and keyboard/node activation, full targets and keyboard-open scrolling.
CleaningSessionTest and CleaningUndoTest cover P-040 grouped/bounded full-state Undo,
actual rule/manual explanations, draft provenance and retained recreation ownership.
Saved-draft decoding coverage does not claim a real OS process-kill experiment.
The recorded portrait, landscape, large-font and wider profiles are scoped emulator
evidence; they do not establish installed TalkBack speech or all-device coverage.

JVM tests include `ParseURLUtilsTest` regressions for raw URL components, selection,
known defaults, and fragment exceptions, plus the original template. Device tests
include `CleaningActivityTest` for editor state, clipboard, and explicit open-link
routing, as well as `WebActivityJavaScriptTest` regressions for viewer settings,
lifecycle, and enabled-script POST body inspection. `NetworkLoggingTest` checks routine Logcat
privacy with synthetic traffic and both client configurations. `RealmUpgradeTest`
opens a synthetic legacy database through the production configuration and checks
preservation and writes. `AddressBookPreservationTest` covers detached DAO records,
rejected databases and visible load/save/delete failures;
`BookmarkEditingDaoTest`, `BookmarkEditingActivityTest` and JVM `BookmarkUrlValidatorTest`
cover P-037 atomic original-key edits, collision/missing-source refusal, actual rollback,
visible draft actions, URL admission and recreation.
`BookmarkTransferCodecTest` covers P-039 strict JSON bounds, exact fields and complete
classification. `BookmarkTransferDaoTest` and `BookmarkTransferDeviceTest` cover
create-only atomic batches, coherent full export, actual rollback/late conflicts,
legacy bounds, owned provider I/O, immutable previews, cancellation/admission,
picker entry and rotation without replay. Android-test Realm fixtures use detached
copies for field assertions and unmanaged values plus Realm/DAO writes for seeding;
compiled test direct managed fields bypass native Realm access in this configuration.
`TorTransportTest` checks the real HTTP clients against a local endpoint with the
production Tor port unavailable; it does not verify native-service/circuit readiness.
`TorStartupTest` covers controlled readiness, deadlines, lifecycle and explicit recovery
without replay. `TorNativeStartupTest` is an opt-in, isolated real-native failure
probe (`purlNativeProbe=true`). `TorNativeReadinessTest` checks network-enabled native
readiness and controlled DisableNetwork recovery (`--tor-readiness`). `TorCoverageTest`
records local browser transport observations and test-only control experiments
(`--tor-coverage`); a passing investigation does not mean every path is protected.
The local runner excludes these isolated probes from ordinary suites.
The opt-in `app/src/hiddenRoutes/` source set and `--hidden-routes` runner profile
check synthetic SOCKS hostname admission against owned loopback fixtures (P-045).
Its diagnostic Activity/cleartext overlay and test broker are excluded from normal
APKs; a passing gate does not establish real onion/I2P readiness or DNS containment.
The opt-in `app/src/scannerIsolation/` and `--scanner-isolation` profile (P-047)
measure passed synthetic descriptors, private pathname/scratch access and actual
numeric-loopback socket refusal in a non-exported isolated Service. Require the
selected actual API26/36 x86_64/4KiB cell, descriptor closure and worker retirement.
This does not verify ClamAV, definitions or archive scanning. Never distribute it;
clean ordinary artifacts and verify diagnostic exclusion after opt-in builds.
P-036 `DeviceCompatibilityTest` requires explicit SDK/64-bit ABI/process-page
facts and records the real WebView provider/features. `TorNativeCompatibilityTest`
requires a positive authenticated version/DisableNetwork1/circuit0 response from
the real native service in a fresh isolated process; it does not prove circuit
readiness. Both carry `CompatibilityProbe` and the historical `IsolatedTorProbe`
marker used by the single ordinary exclusion. The regular compatibility Suite
is compiled only through the compatibility init script and uses an exact method
filter; see P-036 for discovery guards.
Use `--compatibility` for the exact focused 13-method batch or
`--tor-compatibility` for only positive local native proof. Strict 16 KiB mode is
unavailable on this AGP installation engine; see the local runner guide.
`BodyCaptureTest` checks actual textual XHR/fetch/form wire fidelity and rejection;
`MatcherLifecycleTest` checks capture consumption, pending completion and retirement.
`NativeFormForwardingTest` checks consented scripts-off native form forwarding on the
production viewer with controlled direct/SOCKS fixtures and a test-only TLS pin, plus
P-028 Tor route gating, archive links and WebRTC removal; `TorContainmentFallbackTest`
covers unsupported proxy/document-start providers and route timeout recovery.
`RequestDebuggerTest` (JVM) and `RequestDebuggerDeviceTest` cover the P-029 debugger queue,
targeted STEP/DROP, RUN, reload cancellation, archive network refusal through Reload, response-side feedback,
and the never-by-time prompt.
`BoundedActivityActionTest` checks test UI dispatch without a whole-app idle prerequisite,
pending-action cancellation, current-Activity/assertion handling, and normal Activity
finishing before the framework close helper waits for idle. Redirect, debugger
and Tor startup tests use that helper for short UI observations/actions; archive/Tor test cleanup can first request normal Activity finish through that helper.
ActivityScenario still owns lifecycle transitions and destruction tracking. A polling deadline around a blocking `onActivity`
call does not bound its initial instrumentation idle wait.
`ArchiveCapabilityTest` measures synthetic MHT capture, script/image independence and
file/content import differences for P-030; it does not verify archive network isolation.
`ArchiveTransferWorkerTest` and `ArchiveTransferDeviceTest` cover P-031 stream ownership,
blocked-provider cancellation and admission, lifecycle invalidation, immutable file
and content staging, cleanup, and real WebView export/roundtrip behavior.
`ArchiveLinksProbeTest` and `ArchiveLinksSelectionTest` investigate P-034 bounded
MHT anchor extraction and native selection against synthetic fixtures. Shared
`app/src/probeFixtures/` sources belong only to JVM/device tests. Released parser
dependencies also support the separate production `ArchiveDocument`, with NIO
core-library desugaring. `ArchiveDocumentTest` and `ArchiveSnapshotDeviceTest` cover
production format/index bounds, fixed snapshot settings and confirmed online launches.
The optional `purlArchiveAccessibility` source set exercises installed TalkBack;
it is excluded from ordinary suites. See P-035 for actual results and limitations.
This is not broad product coverage.
`TextUtils.getTopic` needs Android context/resources and an appropriate test setup.

## Behavior to preserve

- Parameters default to dropped (`Parameter.shouldBeAdded = false`). Known-site
  rules in `FastCleanEnum` keep essential parameters such as YouTube `v` or search
  `q`. Preserve manual keep/drop controls and the intended fragment-query support.
  The editor and clipboard use `ParseURLUtils.rebuildURL`; OpenLinkActivity forwards
  to the editor. Keep occurrence order/duplicates and query/fragment location.
  Fragment exceptions belong in `FragmentQueryRules` with actual-host matching,
  observed examples, and regressions; otherwise preserve the fragment verbatim.
- Tor enabled but not ready must not fall back to direct network requests.
  Keep controller readiness and per-request gating, with the selected OkHttp client. The
  application-context Tor service binding and process-lifetime service are
  deliberate responses to previously reported native restart crashes. Do not
  replace them with per-Activity service shutdown without validating the lifecycle.
  Activities only observe the controller while started. Retry must not replay
  pages/forms; a stuck worker must not spawn more workers.
- Preserve WebView request interception through OkHttp and request-body support
  from the request-inspector dependency. Do not assume it intercepts all possible
  WebView traffic; local archive paths and upstream limitations need care.
  [P-007 measurements](docs/verification/P-007-tor-coverage.md) found native
  WebSocket/worker direct TCP attempts and WebRTC direct STUN with Tor selected,
  including unavailable-Tor state. [P-028](docs/plan/tickets/P-028-tor-containment.md)
  makes every Tor viewer (archive viewers included) hold the SOCKS route lease before
  online navigation, with a recoverable error and no direct fallback, and removes WebRTC at
  document start (scripts stay off without that support). Tor scripts wait for the
  route and never start in a document committed with scripts off. Preserve these; the
  WebRTC removal is page-level. [P-041 measurements](docs/verification/P-041-tor-privacy-measurements.md)
  confirmed direct system-resolver DNS from manual page DNS-prefetch with Tor ready
  and unavailable; static hints also leaked with scripts off, and an off response
  header did not contain either measured hint mechanism. The measured native
  destination paths delivered hostnames through SOCKS; this does not contain every
  DNS mechanism. Safe Browsing threat detection
  worked on both routes, but its Google/system-service lookup route remains unattributed.
- Request-body captures use `AppRequestMatcher` and `InspectorRequestCompat` with
  the single inspector registration. Preserve consumed exact identities and UTF-8
  bytes; never restore latest-URL/substring guesses or send an empty body when
  capture failed. Native formdata capture must not fire page handlers twice.
  Clear captures on workload retirement/script disablement and preserve localized
  failure feedback. These wrappers are not native traffic containment.
- Scripts-off forms send natively only after the viewer's explicit consent (SPEC B-3).
  Preserve the notice, viewer-session consent, no automatic resend, route-matched
  `NativeFormProxyCoordinator` leases released only after WebView destruction, and
  fail-closed behavior when the route or proxy configuration is unavailable.
- Tor viewers require an informed choice before scripts execute when the global
  JavaScript preference is enabled. Preserve the viewer-specific decision, warning,
  recommended off choice, and ordinary-browsing preference. Consent is not network
  isolation. Keep one inspector registration per WebView and no automatic replay.
- Intercepted top-level redirects ending in GET use one-use retained-response
  handoffs at the destination URL; never refetch merely to display final bytes.
  Missing/stale handoff claims fail. Explicit app Load/Reload authorizes a fresh
  GET. Frame/script redirects and final non-GET responses fail with localized
  feedback, as accepted in SPEC B-8. Preserve lifecycle/transport checks and
  never promote an embedded frame into a top-level load.
- The request debugger (P-029) never sends or drops a paused request by elapsed time: STEP/DROP
  act on the oldest paused request, RUN or debug off releases all, invalidation cancels, and the
  60-second prompt only asks. Paused requests wait on request threads, never the UI thread.
- Imported MHT and standalone HTML follow the fixed snapshot policy (SPEC B-4):
  scripts off, embedded images enabled, owned bounded staging, and refusal of online
  resources, unrelated local files/providers and in-page online navigation. Native
  Links requires explicit destination/route confirmation before a separate ordinary
  browsing viewer; refusal/recovery never replays a visit. Both routes are fixed for
  that child. This is not an isolated cookie profile or all-process offline guarantee.
- Use shared intent-extra constants. In particular, opening the viewer requires
  `WebActivity.URL_TO_LOAD_IN_WEBVIEW`; no URL selects archive-import mode.
- Address-book objects returned by `UrlRecordDao` are detached Realm copies.
  `AddressBookDatabase` owns the production schema-1 configuration; incompatible
  databases fail without deletion. DAO failures must remain distinct from missing
  records and reach localized UI errors. For schema edits, increment `schemaVersion`
  and provide/test a data-preserving migration; never restore a destructive fallback.
- Route preferences through `SharedPreferencesUtils`. New settings use its
  constant plus getter/setter pattern. New Activities must use or inherit
  `LanguageUtils.updateBaseContextLocale` in `attachBaseContext`.

## Code conventions

- Keep Java 11 and the existing plain Activity/XML style: `findViewById`, static
  helpers, and the existing `var` / `final var` conventions. Match nearby code;
  avoid introducing Kotlin, DI, ViewBinding, fragments, or ViewModels incidentally.
- Utilities are `final`, all-static, with private constructors. Use existing
  LinearLayout rows or screen-specific RecyclerView adapters as appropriate.
- Keep UI work on the UI thread and preserve `ViewUtils.isSafeContext` guards in
  asynchronous callbacks. Feedback uses Toasts and `info_layout` rows.
- Put user-facing text in resources. Shipped locales are `en`, `cs`, `es`, `ru`.
  Adding a language also requires the supported-language set in `App` and the
  Settings language buttons/switch; see the architecture reference.
- Add dependencies via `gradle/libs.versions.toml`. Preserve Guardian Project and
  JitPack resolution in both `settings.gradle` and the root `buildscript`, and the
  legacy Realm plugin setup unless the task explicitly changes the build.

## Working and release boundaries

Inspect Git state first and preserve existing edits and staging. Before substantive
implementation, write the domain/causal analysis, alternatives, risks, ordered change
plan and meaningful test plan in the ticket; summarize them to the user before coding.
After three consecutive substantive review rounds requiring rework, stop patching
and reassess the original diagnosis and approach using all accumulated findings;
compare alternatives before continuing. Reassess sooner when evidence contradicts
the premise. Follow [the workflow](docs/process/workflow.md) for both requirements;
neither adds a routine approval or extra agent pre-review gate. Implement a focused
change, run relevant checks, and report remaining limitations. Update this guide
or its architecture reference when the documented behavior changes. Update the spec
only after the user's explicit approval of the proposed amendment. Follow the lightweight workflow for
selected improvements and keep process proportional to the task.

There is no Gradle release signing configuration; the prior guide records signing
in Android Studio with the ignored root `purlKeystore.jks`. Release work requires
updating `versionCode` and `versionName` in `app/build.gradle` as appropriate.
Keep keystores, credentials, local SDK paths, build output, APKs, and AABs out of
Git. Local screenshots under `screens/` are ignored and may be absent in a clone.
License choice, release automation, F-Droid metadata, and changing screenshot
policy are separate follow-up decisions; this setup does not select them.

## Optional viewer lab

`viewerLab/` is a separate, opt-in diagnostic application (`-PpurlViewerLab=true`).
It is not a production viewer replacement. Use `scripts/test-local.sh --viewer-lab`
for bounded non-debuggable lab instrumentation; see
[P-018](docs/plan/tickets/P-018-viewer-lab.md) and
[P-019](docs/plan/tickets/P-019-cdp-gates.md), and
[P-020](docs/plan/tickets/P-020-gecko-gates.md), and
[P-021](docs/plan/tickets/P-021-purl-fit.md). The suite includes comparison, CDP, Gecko and pURL-fit
feasibility probes, including expected negative privacy observations. It has English synthetic
fixture/diagnostic UI, no production locale/preferences/data dependency, and local
debug-key signing only. Keep investigations tied to pURL feature preservation and maintenance decisions;
reuse evidence and stop at unsupported APIs rather than building unselected features.
Never distribute its APKs or treat its HTTP/SOCKS observations
as native Tor, cookie-policy, TLS, archive or complete browser privacy verification.
