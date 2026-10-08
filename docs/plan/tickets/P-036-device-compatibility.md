---
id: P-036
title: Measure minimum-API and native page-size compatibility
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-3-viewer-controls, ../../SPEC.md#b-4-url-and-archive-entry-modes, ../../SPEC.md#d-1-data-preservation]
design_refs: []
---

# P-036: Measure minimum-API and native page-size compatibility

Current disposition: all selected available checks have terminal outcomes.
API26 regular4 retains two failures and its separate inspected-POST failure;
strict assistance OFF and physical ARM remain unavailable. The final candidate
packaging/controlled13 sections supersede earlier at-the-time pending statements.
Fresh Astra/high review approved the bounded results, and local integration is
complete at `d532a45`; the final completion section records the actual evidence.

## Problem and evidence

Topic 07 selects bounded compatibility evidence for minimum Android, native ABIs
and 16 KiB pages. Existing local runtime evidence mostly concerns API 36/x86_64.
A successful build, ZIP alignment or ELF inspection cannot establish framework,
provider and native runtime compatibility on the missing cells.

The October 7 static inventory identifies debug APK SHA256
`0367abc3c0c8a55ba32a0d42ed9a6f46c1ea487e23701e84103cfbb571ffe4cc`, minimum API 26,
target API 36, eight uncompressed native ZIP entries aligned to 16 KiB, and 16 KiB
LOAD alignment for the four 64-bit Realm/Tor libraries. The library bytes match
Realm 10.19.0 and Tor 0.4.9.13. That artifact predates final P-035 integration;
rebuild and reidentify it before new runtime attribution. The October 3 release
artifact is stale. Original preparation receipts are in the integration checkout's
ignored `.scratch/07-compatibility-current-1/` and
`.scratch/07-compatibility-plan-1/`; they are historical leads, not runtime passes.

The four 64-bit RELRO ends fail the Android guide's simple modulo criterion, but
the inspected protection pages do not overlap their separate writable data LOADs.
This is not an established defect. Actual native execution and Realm write/reopen
on a verified 16 KiB guest discriminate runtime failure from a harmless layout.
Do not replace libraries simply to remove the remainder.

**Native-call correction:** Tor ELF entry points and PT_INTERP do not establish a
subprocess call path. Cached Tor 0.4.9.13 bytecode shows `System.loadLibrary("tor")`
and native `runMain` on the service's Tor thread. Exercise the real TorService
binding and authenticated control connection, never a subprocess version check.
The earlier FAILED-only native probe could pass after a loading failure; this
investigation requires a positive nonempty `GETINFO version` reply.

## Approach and boundaries

Cleaning routes external intents through real Activities/editor/clipboard and
preserves occurrence order, duplicates and fragment location. Realm initializes
in App; AddressBookDatabase owns schema/configuration and DAO results are detached
copies. Existing preservation tests open, mutate and reopen the actual database,
so a second synthetic Realm fixture adds no useful evidence. WebActivity combines
framework WebView, AndroidX provider features and the inspector dependency; SDK,
provider version and feature support are distinct observations. Reuse the focused
ordinary/snapshot fixtures after P-035 integration, without modifying its controls.

TorActivity starts the process-owned TorController while observing. The controller
binds TorService through application context. The dependency publishes its control
object before authentication; listener discovery (`getSocksPort() >= 0`) occurs
after authentication. The production controller requires circuit-established=1
and a verified local SOCKS listener before returning a request client. Under
`DisableNetwork 1`, native code can answer authenticated control while the request
gate remains closed. The fixture writes that torrc before service start, opens the
production viewer without a URL (archive entry), and observes the public binder.
A single daemon control worker performs sequential commands, with per-call 5 s
and total native-proof 30 s bounds. Timeout fails and cancels best effort; it never
starts a replacement worker, restarts the native engine or retries a navigation.
Observer binding and fixture preferences/config are restored; the application's
production binding remains until the isolated instrumentation process exits.

Options considered: static-only checking leaves native writes and API/provider
questions unanswered; immediately running the complete suite risks repeating
host GLES instability and conflating unrelated failures; a small environment
receipt plus focused production checks and positive local native proof separates
these causes. Choose the last approach and widen only for a concrete failure or
unresolved acceptance question. The initial local-control plan selected no public
destination/circuit probe; the later authorized maintenance correction added the
existing network-enabled readiness/recovery check, recorded below.
A native-control pass does not establish circuit readiness, transport coverage or
anonymity, and an x86_64 pass cannot fill an ARM hardware cell.

Risks include minimum-API framework/desugaring calls, early native App startup,
native page-size writes, missing/obsolete provider features, empty selection or
assumption exports, reused native processes, renderer/ANR infrastructure faults,
and test-only release signatures being mistaken for distribution signing.
Record actual provider/features without inventing a minimum-version threshold;
optional explicitly requested provider/feature expectations must match. Unsupported
privacy mechanisms retain their existing fail-closed behavior.

Strict 16 KiB acceptance needs effective compatibility assistance off throughout
instrumentation as well as observed userspace page-size interfaces=16384. The
Java fixture and observations bracketing AGP-owned installation cannot establish
that continuity. Strict mode is explicitly unavailable on this engine; non-strict
observations never receive a strict pass. No guest root,
host administrator changes, forced software rendering or NVIDIA rendering is
selected. Physical devices remain unavailable until separately prepared.

The initial investigation selected no production, SPEC, dependency, schema,
SDK/ABI policy or release-version change. After the reproduced API26 constructor
failure, root authorized the bounded published Tor maintenance correction below;
that supersedes only the dependency-version boundary. Production Java, SPEC,
schema, minimum API/ABI policy and release version remain outside that correction. The isolated checkout is additive before P-035 integration; runner
changes wait for the root's updated-baseline handshake. Heavy builds, fake-runner
execution, SDK installation, ADB/emulator/device sessions and integration are
root-owned and sequential. Implementation does not claim any of those results.

## Implementation and test plan

1. Record this analysis before coding. Add `@CompatibilityProbe` to the two
   additive fixtures; the native class also keeps `@IsolatedTorProbe`. Required
   matrix arguments and native opt-in fail when absent, never assume/skip.
2. Add `DeviceCompatibilityTest#environmentMatchesRequestedMatrixCell`. Require
   expected SDK/64-bit ABI/process page size, assert actual process architecture
   and `Os.sysconf(_SC_PAGESIZE)`, and report supported ABIs/fingerprint. Initialize
   and inspect WebView on main via bounded dispatch, with no page navigation;
   require a named/versioned provider and report proxy/document-start/Safe Browsing/
   service-worker features. Optional explicit provider/features are assertions.
3. Add `TorNativeCompatibilityTest#disabledNetworkExecutesNativeTorAndAnswersControl`.
   Require fresh process and opt-in, recheck the same environment, require real
   service/authenticated version, DisableNetwork=1 and circuit-established=0,
   assert non-READY/no-ready-client, and use a positively controlled direct-client
   tripwire. Use BoundedActivityAction for short viewer observations and normal
   finish before framework close. No native-private reflection/shutdown/restart.
4. After root's P-035 handshake, add guarded `--compatibility` and
   `--tor-compatibility` runner profiles. Ordinary modes exclude required compatibility fixtures via the single
   historical IsolatedTorProbe marker and preserve prior isolated exclusions. Regular mode selects the exact 13
   classname/method pairs below; native mode selects only the native method and
   passes its required opt-in. Preserve build-before-boot, resource admission,
   lock, Intel renderer verification, fresh native process, health/cleanup and
   evidence. Require SDK/ABI/page arguments and refuse unsupported strict/hook
   requests before build; let AGP own installation.
   Exact XML must contain only the selected methods, with no skips/errors/failures.
   Fake SDK runner tests must exercise argument admission, selection/exclusions,
   strict-state refusal, nonzero/empty/skipped/mismatched XML, and owned cleanup.
5. Root runs API 26 smoke, regular focused batch, and isolated native batch; then
   verified API 36/16 KiB regular/native batches. Inspect fresh ordinary release
   packaging independently; label debug-key instrumentation release separately.
   Diagnose faults causally, with host faults recorded as infrastructure unavailable.
6. Root records matrix/artifact/image/provider/strict/resource/cleanup evidence,
   performs a brief correction check, and requests fresh-context Astra/high review.
   Integrate only after review disposition. Track missing physical cells honestly.

### Exact regular selectors (13 methods)

All class names below have prefix `crypto.crab.app.purl.`:

- `DeviceCompatibilityTest#environmentMatchesRequestedMatrixCell`
- `ui.CleaningActivityTest#clipboardAndOpenLinkRoutesAgreeWithEditorDefaults`
- `ui.CleaningActivityTest#flagsAndDuplicateSelectionsKeepTheirOriginalOrder`
- `ui.CleaningActivityTest#emptySelectionSurvivesRecreationAndResetRestoresDefaults`
- `ui.CleaningActivityTest#queryAndFragmentRowsAreIndependentlySelectable`
- `model.RealmUpgradeTest#legacyRecordsSurviveUpgradeAndReopen`
- `model.AddressBookPreservationTest#productionPolicyRetainsLegacyRecordsAndDetachedDaoWrites`
- `ui.web.WebActivityJavaScriptTest#javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation`
- `ui.web.ArchiveSnapshotDeviceTest#htmlBlocksMissingResourcesLocalFilesProvidersAndRefresh`
- `ui.web.ArchiveSnapshotDeviceTest#realSavedEmbeddedImageRendersWithGlobalScriptsOffWithoutRefetch`
- `ui.web.ArchiveSnapshotDeviceTest#touchCancelThenConfirmOpensExactUrlAndBackKeepsSnapshot`
- `ui.web.TorContainmentFallbackTest#unsupportedProxyOverrideBlocksTorViewerWithoutAnyRequest`
- `ui.web.TorContainmentFallbackTest#missingDocumentStartScriptsKeepTorScriptsOffWithExplanation`

This is focused cleaner/entry, native Realm/data preservation, ordinary viewer,
snapshot/Links and controlled unsupported-provider evidence, not a complete suite
or all-process archive isolation. Exact existing methods depend on final P-035.
Native mode selects only
`crypto.crab.app.purl.tor.TorNativeCompatibilityTest#disabledNetworkExecutesNativeTorAndAnswersControl`.

## Acceptance

- [x] Current debug and fresh ordinary release identities/signatures/SDK metadata
  and all ABI ZIP/ELF/library provenance are recorded.
- [x] API 26/x86_64/4 KiB focused checks have exact selected-method XML and observed
  pass/fail/unavailable results, plus a named/versioned provider/features receipt.
- [x] API 36/x86_64/16 KiB emulated userspace interface and target-process pages, assistance setting,
  Realm write/reopen and positive authenticated Tor native control have outcomes.
- [x] Missing opt-in/expected facts, empty/mismatched/assumed selections and failed
  control calls never count as passes; required native proof stays isolated.
- [x] Assistance unknown/on never counts as strict; loading never counts as circuit
  readiness; static evidence never substitutes for runtime or ARM hardware evidence.
- [x] ARM64/4 KiB, ARM64/16 KiB and optional ARM32 rows name actual hardware/results
  or unavailable scope; no emulator extrapolation.
- [x] Cause/limitations, resource/renderer/cleanup evidence, independent review and
  integration are recorded with the authorized dependency correction and without
  production Java/SPEC/minimum-API/release-version changes.

## Runner arguments and unavailable strict mode

Both profiles require environment project properties
`ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk`,
`.purlExpectedAbi` and `.purlExpectedPageSize` (each full prefix repeated).
The owned emulator profiles accept x86_64; the Java receipt also supports a
separately prepared physical arm64-v8a/64-bit cell. Provider package/version and
proxy/document-start/Safe Browsing/service-worker expectations are optional;
explicitly supplied expectations must match and actual facts are always recorded.
Native mode passes `purlTorCompatibility=true` itself. Conflicting class/annotation
filters are refused. Normal modes exclude the compatibility environment/native
fixtures through their shared historical IsolatedTorProbe marker; raw unfiltered
instrumentation deliberately fails its missing required facts instead of skipping.

`purlRequireStrictPageMode=true` is refused before build on this installation
engine. A nonempty `PURL_COMPATIBILITY_PRETEST` is likewise refused in either
compatibility profile; ordinary modes ignore that environment variable. AGP
owns installation, and pre/post hooks cannot establish effective assistance OFF
through instrumentation across its package install. The unused runtime hook and
JSON validator were removed; there is no privileged or AGP-hook workaround.

The non-strict runner retains built APK SHA256, guest SDK/ABI/fingerprint and
bounded page-interface observations, plus the app's independent sysconf receipt.
Its raw pre-AGP package dump may describe an absent package or prior state;
`compatibility-package-status.txt` explicitly records AGP installation ownership,
unknown/not-installed pretest state and unknown assistance. No preinstall occurs.
Exact XML checks actual classname/method identities, count, current-run timestamps
and every failure/error/skipped node. A pass is a non-strict focused result only.

## Verification

The recorded checks and current matrix below distinguish root-executed evidence
from pending checks. The implementation agent runs no builds, tests or devices.
Root preserves exact XML/log/artifact and image identities under exclusive P036
evidence directories before later jobs replace outputs. Runtime failures require the smallest distinguishing follow-up;
a successful build is not runtime proof. Physical cells and strict mode stay
unavailable if ordinary authorized access cannot establish them.

## API 26 health-format correction (before implementation)

Root's first API26 smoke assembled/JVM/lint and booted the Intel guest, then
refused admission before any instrumentation. The retained raw evidence is
`.scratch/P-036-api26-smoke-1/runner-evidence/health-lastanr.txt` and
`health-input.txt` in the integration checkout. This is an infrastructure
schema mismatch, not a product/device-test pass. Owned cleanup completed.

The raw ANR header is exactly `ACTIVITY MANAGER ACTIVITIES (dumpsys activity
lastanr)` with the separate `<no ANR has occurred since boot>` marker. The parser
recognizes only `ACTIVITY MANAGER LAST ANR`. API26 InputDispatcher uses numeric
DispatchEnabled1/DispatchFrozen0, singular FocusedWindow `Window{hex u0
package/activity}`, and no modern `responsive=true` field. The matching Windows
entry is display0, hasFocus=true, visible=true, canReceiveKeys=true and
paused=false. Its matching non-monitor Connection is NORMAL, unblocked, with
OutboundQueue and WaitQueue empty. PendingEvent is none and InboundQueue empty.
RecentQueue retains the runner-injected MENU82 down/up pair (device-1, no repeat),
both about44.2s old in the final retained poll. These observations are concrete
snapshot/acknowledgement-drain evidence; they do not assert the unreported modern
responsiveness property or future UI stability.

Options: declare the minimum-API cell unavailable because its diagnostic format
is unsupported, or recognize this exact legacy schema with equivalent positive
focus/connection/drained-input evidence. Merely accepting numeric flags or treating
missing responsive as true would weaken admission. Choose exact legacy support:
require the known ANR header and standalone no-ANR marker, numeric dispatch flags,
recognized single application Window identity and corresponding healthy display0
Windows/Connection records, empty current dispatcher and matching channel queues,
and a recent nonrepeated injected MENU down/up pair. Missing/ambiguous/unknown
fields stay waiting until the existing deadline refuses the run. Recorded ANR
stays terminal. Modern format checks are preserved, never routed through a legacy
fallback when their declared format is unhealthy or incomplete.

Risks are ambiguous window/channel matching, duplicate sections/records, a stale
or incomplete key pair, queues mistaken for empty, and false admission during a
real blocked channel. Bound legacy key age by the health budget (default45s) and
require down/up for the same injected device/key in order. Legacy connection
queues must be scoped to the exact focused window; another healthy or monitor
channel cannot satisfy it. Missing modern responsiveness still refuses a declared
modern format. This correction changes only infrastructure parsing/tests; app
controls, caps, Intel profile, ANR guard, polling/ADB bounds and unknown-format
refusal remain intact.

Ordered plan: (1) record this analysis and relay the summary before parser edits;
(2) add exact legacy ANR/input recognition and scoped positive evidence, retaining
modern behavior and total budget; (3) add actual-format positive fixture and
negative cases for recordedANR, dispatch disabled/frozen, focus/window/channel
mismatch, hidden/paused/non-key window, blocked/dead/monitor channel, nonempty or
missing queues, stale/incomplete/wrong injected events and unknown schema;
(4) root runs helper and fake-runner checks before another guarded smoke; record
its actual outcome separately. No checks run by the implementation agent.

## API 26 inspected-POST failure diagnosis (read-only)

Root's second guarded smoke passed the corrected health admission and ran one
real test. The retained integration-checkout evidence is
`.scratch/P-036-api26-smoke-2/device-results/TEST-Purl_Compat_API26_x64(AVD) - 8.0.0.xml`,
the corresponding per-test logcat beneath `device-results/`, and
`runner-evidence/{device-tests.log,final-system-log.txt,emulator.log,summary.txt}`.
XML records one failure, no errors/skips, in
`WebActivityJavaScriptTest#javascriptOnExecutesScriptsAndPreservesPostBodyInspection`:
`Inspected POST did not reach the adapter` at line178 after the existing15s latch.
This is a runtime failure, not a compatibility pass or another health-format issue.
The implementation agent only read retained artifacts/source; it ran no checks.

Observed provider facts: WebViewFactory loaded `com.android.chrome` version
`69.0.3497.100`, code349710067, at02:09:19.567 guest-log time; cr_LibraryLoader
reported the same expected/actual native version. DeviceCompatibilityTest was not
selected by smoke, so DOCUMENT_START_SCRIPT and other provider feature flags
remain unmeasured in this run. The provider lookup emitted caught
TracingController NoClassDefFoundError messages, but continued loading. Reaching
the POST assertion means the prior synthetic GET/title/document-count readiness,
JavaScript=true, DOM-storage=true and inspection-notice-hidden assertions passed.
The basic page script executed; the failure is later in the XHR/inspection path.

The fixture returns a synthetic HTTPS document from the real production OkHttp
adapter's test interceptor, then evaluates `sendFixture()` in the viewer. That
function opens same-origin POST `/body`, sets form-urlencoded Content-Type and
sends the exact string `fixture=value`. The interceptor counts any POST that
reaches it and retains its bytes. The evaluation callback currently discards its
value, the fixture does not retain an exception/XHR outcome, and the application
has no WebChromeClient console callback. Retained logs therefore do not establish
whether open/header/send threw, whether the committed document had the hooks,
whether the JavaScript bridge recorded a body, or whether a marked native request
reached and was rejected by the matcher before the adapter.

The actual cached request-inspector1.1.4 AAR was read without running Java/Gradle;
its embedded script/native-hook names and companion method metadata match the
application's integration contract. The dependency registers combined upstream
and application scripts at document start when that runtime feature is supported;
otherwise onPageStarted calls WebView.evaluateJavascript with a null callback.
Its 'Page started loading, enabling request inspection' line is emitted before
that feature branch, so the observed02:09:19.858 log does not prove injection
completion, the selected branch, or hook presence in the committed document.
The application supplies a single inspector and InspectorRequestCompat.SCRIPT,
then matches exact captured identities. Missing/mismatched capture fails closed
before the adapter. No second inspector or guessed body fallback is warranted.

The wrapper's XHR path needs native `_open`/`_setRequestHeader`/`_send` backups,
RequestInspection.recordXhr, URL/WeakMap, TextEncoder/TextDecoder, crypto random
values and String.padStart. Their actual availability/effect in this committed
provider document was not captured. Object.fromEntries appears in the fetch-only
path; the failing fixture uses XHR, so that method alone is not a causal finding.
An older provider version alone also does not prove any missing API or the
DOCUMENT_START_SCRIPT result.

Resource evidence does not support an OOM explanation: summary records
peak4606844928bytes, high/max/oom/oom_kill all0 and minimum host available6382MiB.
The renderer service-disconnected message at02:09:35.554 follows Activity
DESTROYED at02:09:35.534 and the test-failure log at02:09:35.553; it cannot be
promoted to the initiating cause from this sequence. EGL warnings and unrelated
guest services likewise do not identify the failing request boundary.

Remaining causal alternatives are (1) injection missing/lost/incomplete in the
committed document, including fallback timing; (2) an exception during the actual
XHR wrapper/native calls; (3) bridge/marker correlation or workload retirement
rejecting the capture; (4) a provider-specific native interception path that does
not reach this adapter. The logs do not distinguish these. Updating the provider
would change the measured cell and may hide its cause; changing production
injection/identity rules before observing the boundary risks regressions in
scripts-off, capture fidelity and lifecycle behavior. Increasing waits, bypassing
capture failure, or weakening the body assertion would provide no diagnosis.

Preferred next discriminator, after root authorizes a test-only diagnostic: keep
this exact method/body/adapter expectation and its bounded deadline, record the
actual provider feature receipt, and collect a bounded evaluation result in the
committed document immediately before send. Report fixed synthetic-only facts:
bridge/native-hook presence, the required JavaScript API types, whether the app's
wrapper is installed, and a try/catch result for the same sendFixture call. Retain
XHR readyState/status/error/abort outcomes if send returns. Use callback/latch
bounds and the existing bounded UI action helper; do not depend on whole-app idle
or silently continue with an absent callback. Do not reinject scripts, add an
inspector/bridge, or manually call recordXhr, since those could manufacture success.
If hooks and send are observed healthy but POST still fails, use a narrow test-only
observation of capture arrival and intercepted method/marker presence/capture-
failure classification, with counters rather than real URLs/bodies, to split
bridge/correlation rejection from absent native interception. Only then compare a
controlled local wire fixture if needed. These diagnostics retain the original
POST/byte assertion and require no public network.

No source correction is chosen from this evidence. Root will decide the smallest
next observation and execute it under the existing resource/Intel/cleanup guards.
The API26 cell remains failed pending causal evidence; this diagnostic does not
claim broad provider support or strict16KiB acceptance.

## Opt-in inspected-POST discriminator implementation

Root authorized the test-only discriminator after relaying the preceding analysis.
`purlJavascriptCompatibilityDiagnostic=true` selects it in the existing
WebActivityJavaScriptTest method; absent/false retains the original fixture and
send/evaluation/assertion branch. A supplied malformed boolean fails explicitly.
The diagnostic logs under `PurlJavascriptCompat`: actual provider/version and
DOCUMENT_START_SCRIPT/PROXY_OVERRIDE/START_SAFE_BROWSING/SERVICE_WORKER_BASIC_USAGE
results, committed-document bridge/native-hook/API types, fixed app-wrapper
function-signature booleans, secure-context boolean and returned/threw invocation
category with an allowlisted exception name. It neither infers hook support from
provider age nor injects an inspector, calls a bridge, or changes production code.

The opt-in synthetic HTML only adds XHR stage/state/event observations around the
same open/header/send arguments. The evaluation calls the same sendFixture once,
in try/catch. Its callback result is decoded and rebuilt through a closed Java
allowlist before logging; raw callback strings, exception messages/stacks, response
content, URL/header/body values are never logged. After exactly the original15s
POST latch window, a second bounded read observes XHR state/status/events. The
existing bounded UI helper limits dispatch to5s, then the final callback wait is2s.
That observation cannot rescue an out-of-window POST: admission uses the saved
original latch result and retains the original exact-byte assertion. Missing or
invalid callback receipts cannot pass the diagnostic when the POST/body pass.
Normal Activity finish precedes framework close only in this opt-in branch.

No build/device/check was run by the implementation agent. Root will run the
single existing method with the opt-in argument after unrelated owned work has
cleaned up, retaining both its original failure/pass XML and diagnostic logcat.
Absence of a receipt stays unknown rather than a causal conclusion.

## Instrumentation class-list truncation reassessment (before correction)

Root's bookmark focused3 run supplies contrary harness evidence:
`.scratch/P-037-bookmark-focused-3/executed-runner.sh` passes one properly quoted
explicit `-Pandroid.testInstrumentationRunnerArguments.class=Class1,Class2,Class3,Class4`
argument, while fresh XML contains only the first class's six methods. Gradle
returned0, but root's exact27-method coverage check correctly refused acceptance.
A preceding environment-only dotted property was ignored and ran an unintended
suite, which root interrupted. These are harness diagnostics, not evidence for
the omitted product methods. P036's current comma13 selector is therefore unsafe
to launch even though its exact-result guard would reject partial success.

Read-only inspection of actual cached AGP9.4.1 and android-test-engine1.0.1
class metadata establishes the serialization boundary. ProjectOptions reads
`ProviderFactory.gradlePropertiesPrefixedBy("android.testInstrumentationRunnerArguments.")`
and copies explicit keys/values to the runner map. Then
`AndroidTestEngineConfigurerKt$configureAndroidTestEngine$5.transform` maps
entries to `key=value` and uses comma joinToString, without escaping value commas.
`AndroidTestConfiguration` reads `android-test.instrumentation-args`, splits the
serialized string on commas, then splits each token on equals with limit2;
non-pairs are dropped. Thus class=A,B,C serializes/parses as class=A and two
ignored tokens. The relevant primary artifacts are the cached
`com.android.tools.build:gradle:9.4.1` jar and
`com.android.tools.androidtest:android-test-engine:1.0.1` jar; no Java/Gradle/device
execution was used to inspect them. The retained fresh XML agrees with that cause.

This affects comma-valued `notAnnotation` too: P036's ordinary
IsolatedTorProbe,CompatibilityProbe value would retain only the first exclusion.
Keep ordinary full/release unavailable for that snapshot. Required compatibility
facts are already read/validated explicitly and translated to `-P` by our runner;
that handles the environment-prefix issue, but does not fix comma serialization.
Changing the XML guard, accepting first-class coverage, percent/backslash quoting
without a demonstrated decode path, or choosing an untested legacy engine switch
would weaken the evidence or expand the investigation unnecessarily.

Preferred regular selection is one additive JUnit Suite selected by one class
name, following root's already exercised P035 suite path. Its custom Suite runner
should filter actual child descriptions to the unchanged13 exact class/method
identities (environment plus12 accepted focused methods), refusing an empty or
incomplete selected set. The Python result helper remains the final independent
exact13 XML/count/time/no-skip guard; duplicates/additional/missing/skipped/error/
failure cases remain negative. Selecting a suite of entire classes alone would
expand scope and miss that method boundary. Native profile continues its single
native class/method selector and opt-in/fresh-process controls.

For ordinary exclusion, two bounded options are (1) retain the existing single
IsolatedTorProbe exclusion and also mark the environment receipt/new regular
suite with that opt-in isolation marker, documenting its broader fixture scope;
this requires no edits to the existing native test classes, or (2) add a clearly
named shared explicit-device-probe marker to every old isolated class and every
new compatibility fixture/suite, then use that single exclusion. Option2 improves
naming but touches more test files and requires complete annotation coverage.
Either must preserve the prior native exclusions and prevent the new required-
argument receipt/suite from running in ordinary modes. No production app/SPEC/
dependency/release change is needed. Root will select/relay that marker detail
before implementation; app/src remains frozen during its active JS diagnostic.

Risks are Suite discovery escaping the method filter, mismatched identity lists,
new suite discovery in ordinary modes, and future opt-in classes missing the one
exclusion marker. Planned meaningful checks are fake-runner single-class argument
and no comma filter admission, exact13 fake XML plus first-only/missing/extra/
duplicate/skipped/stale negatives, source annotation/filter inventory, and root's
real runtime XML proving13 intended identities. Fake serialization must model the
actual comma boundary rather than generating success directly from a comma list.
Ordered correction: relay this causal reassessment/options; after diagnostic
cleanup/coordination, add focused suite/one exclusion and update only runner/fake
selection tests/docs; root runs infrastructure checks, then a guarded exact13
cell; retain unavailable/failed status until those actual results exist.

## API 26 discriminator actual outcome and selector choice

Root ran the opt-in single-method diagnostic and completed owned cleanup. Evidence
is `.scratch/P-036-api26-js-diagnostic-1` in the integration checkout. The test
still failed its unchanged POST assertion. Both bounded callback receipts arrived:
actual Chrome69 reports DOCUMENT_START_SCRIPT=false and PROXY_OVERRIDE=false,
START_SAFE_BROWSING=true and SERVICE_WORKER_BASIC_USAGE=true. The committed
synthetic document has RequestInspection object/recordXhr function, but upstream
_open/_setRequestHeader/_send are all undefined and both app-wrapper signatures
are false. URL, WeakMap, TextEncoder, TextDecoder, crypto/getRandomValues,
String.padStart, Array.from and Object.assign were observed present; secure context
was true. The unchanged sendFixture call returned without an observed exception.
After the original window, XHR stage=sent, readyState4, status502, load=true and
error/abort/timeout=false; adapter POST remained false.

The measured feature flag selects the dependency's onPageStarted fallback.
Java's bridge registration exists independently of script execution. The upstream
script installs its native backups before the extra app wrapper runs, so absent
backups locate the leading problem before this document's XHR capture/marker
correlation, rather than a send-time body-API exception. The completed502 is
consistent with production missing-capture refusal: WebActivity.failedRequest
returns502 and AppRequestMatcher rejects a POST without its exact capture.
It alone does not identify which502 branch ran. Whole combined-script parse
failure, an upstream runtime failure before the XHR assignments, and fallback
execution in a document replaced by navigation remain possible. Current retained
logs do not distinguish them. Do not promote provider age, fetch-only missing
Object.fromEntries, or the cleanup renderer message to a demonstrated cause.
No production change is selected; the API26 provider cell stays failed. If root
chooses another diagnostic, fixed upstream-helper presence and fixture-only early
console error categories could discriminate without replay/reinjection.

For selector correction choose the minimal shared exclusion option discussed
above: keep the existing IsolatedTorProbe name and single ordinary exclusion,
also apply it to the required environment receipt and regular compatibility Suite,
and document its historical broader opt-in scope. Every compatibility fixture
retains CompatibilityProbe. Regular compatibility selects only the new single
Suite class and applies no exclusion annotation; its own exact13 child method
filter excludes all native probes by construction. Native selection/opt-in stays
one existing class/method. A dedicated shared annotation with retagging of every
old probe offers clearer naming but touches additional unrelated test classes
without resolving a different runtime issue. The reused marker preserves the
already exercised ordinary exclusion and avoids comma-valued arguments entirely.
Root source/cleanup coordination precedes Suite implementation.

## Suite discovery boundary correction (before implementation)

A read-only check of actual androidx.test:runner1.7.0 contradicts the assumption
that a Suite container's exclusion annotation excludes all its children.
TestRequestBuilder.AnnotationExclusionFilter extends AbstractFilter. The latter
only calls evaluateTest for leaf descriptions; for a suite it recursively accepts
any permitted child. Annotating the container alone would therefore leave its
unmarked existing test methods discoverable in ordinary runs, creating duplicate
execution. Keep that intermediate snapshot unavailable for ordinary launches.

The bounded alternative was an abstract compatibility Suite container. ScanningTestLoader checks
Modifier.isAbstract and skips abstract classes before runner construction, whereas
DirectTestLoader for the explicitly selected class does Class.forName then
RunnerBuilder.safeRunnerForClass without that scanning-only refusal. The custom
Suite runner never instantiates the container. Its direct selection still builds
and filters the7 explicit child classes to the exact13 required methods. Retain
both container markers; environment/native leaf classes use the existing single
IsolatedTorProbe annotation exclusion. This is a deterministic discovery boundary,
not an empty successful runner or an assumption skip.

Alternatives are an opt-in test source set/init script like root's P035 scratch
suites (more build plumbing), or a runner returning no children without opt-in
(which can manufacture an empty successful run). Abstract container preserves the
single direct selector with the smallest test-only correction. Root must prove
its explicit runtime13 XML after compilation, while fake checks model scanning
skip vs leaf exclusion and refuse a concrete-container mutation. The final exact
XML helper remains unchanged. Root rejected reliance on abstract discovery and
relayed the opt-in source-set choice below before its implementation; no abstract
modifier was applied and no production source or JS disposition changes follow.

## Opt-in Suite compilation choice (before implementation)

Reassessing the actual leaf annotation filter, root chooses conventional opt-in
compilation instead of relying on abstract-container scanning semantics. Move
CompatibilitySuite to `app/src/compatibility/java/`. A narrow checked-in
`scripts/test-compatibility.init.gradle` adds that directory to app androidTest
only for invocations using the init script; the compatibility runner applies it
consistently to assembly and connected tests in its existing guarded scope.
Ordinary invocations have no Suite source in their source set, so there is no
container from which unmarked child tests can be rediscovered. The environment
and native fixtures retain the historical single leaf exclusion marker. This
follows the existing optional-source/init-script convention without altering
app/build.gradle, production dependencies or ordinary renderer/resource controls.

The source-set choice costs one small opt-in init script and directory, but avoids
assumptions about abstract direct-vs-scanning runner treatment and avoids changing
markers on existing tests. Regular mode still selects a single Suite class with
no annotation exclusion and filters/validates exactly13 original child methods.
Native mode still selects one existing native method with its required opt-in.
Fake tests must verify init-script presence in both compatibility build/device
commands, absence from ordinary commands, no Suite in ordinary source location,
exact source/receipt identities and negative partial/missing/wrong/extra results.
Root's real compile/runtime validates the Suite/filter; a later normal assembly
must remove optional Suite output rather than relying on stale classes.

## Final selector correction implementation

Root relayed the opt-in source-set plan before coding. CompatibilitySuite now
lives only in `app/src/compatibility/java/`; the normal androidTest directory has
no Suite. The guarded compatibility profiles apply test-compatibility.init.gradle
to both assembly and connected tests, and regular mode selects only its single
class with no exclusion filter. The custom Suite checks each selected identity
exists once before filtering, applies the exact13 method filter, and refuses any
missing, duplicate or unselected retained child. The independent Python exact13
XML outcome guard is unchanged. Native remains a single class/method and flag.

DeviceCompatibilityTest carries the historical IsolatedTorProbe marker, as does
the optional Suite/native fixture. Full/release/smoke retain one ordinary marker
exclusion. Explicit old readiness/coverage profiles remain selected single probes
without a conflicting exclusion. No comma-valued filter is used; optional provider
expectations reject commas before build so they cannot corrupt the engine's
serialized instrumentation map. Original resource/Intel/release/cleanup guards
and caps are preserved.

The fake runner now models the observed comma serialization and derives regular
child receipts from the optional Suite's declared identities rather than assuming
that a comma class-list reaches Android. New negatives cover first-only XML,
missing/wrong Suite identities, misplaced ordinary Suite source, unavailable init
script and a provider-expectation delimiter; existing extra/duplicate/skipped/
error/stale/result/cleanup cases remain. Positive checks cover both build/device
init plumbing, single selector, no conflicting regular exclusion, actual common
marker inventory and ordinary no-init commands. This models harness guards only,
not execution of the Java Suite filter; root's real13 method XML is required.
No checks were executed by the implementation agent. Source is ready to freeze
for root's sequential tests and independent review.

## Missing API 26 getconf and page-interface correction (before implementation)

Root's API26 regular1 cleanup completed with exit127 before instrumentation:
`.scratch/P-036-api26-regular-1/runner.log` records `/system/bin/sh: getconf: not
found` immediately after successful current-boot health admission. Source-before
and source-after receipt identities match124f345...; no runtime pass follows.
Files copied from prior connected output under that evidence directory cannot
fill this refused run. The runner relied on an optional guest shell utility;
required target-process Os.sysconf/64-bit assertions were never reached.

The observed failure permits either declaring this minimum-API cell unavailable,
or reading a standard independent process page-size interface without getconf.
Choose a narrow trusted helper: accept one successful valid getconf PAGE_SIZE
number where available; if that command exits unsuccessfully, use bounded
`adb -s SERIAL exec-out cat /proc/self/auxv` (binary, no shell text transform).
The installed primary Linux headers `/usr/include/linux/auxvec.h` and
`/usr/include/elf.h` define AT_NULL0, AT_PAGESZ6 and native32/64-bit type/value
pairs. Root's retained x86 kernel source elf.h declares little-endian ELF and
ELF_EXEC_PAGESIZE=__PAGE_SIZE. For these selected little-endian Android cells,
validate both4/8-byte native-word layouts from observed bytes and accept only one
valid layout, not the expected ABI/page argument as a decoder guess. Require
aligned complete pairs, one AT_PAGESZ, a valid bounded power-of-two page value,
and exactly one zero-valued final AT_NULL pair with no trailing bytes/records.
Duplicate/conflicting page entries, incomplete/missing terminator, malformed or
unknown layout are unavailable. A successful malformed getconf receipt is refused
rather than hidden by a fallback. Command timeout/transport failure must not become
an expected-derived page value. A shared5s observation deadline and a bounded
auxv payload/evidence size preserve infrastructure bounds. The parent app still
independently asserts its own Os.sysconf page size and actual64-bit process.

Root's page-model inventory additionally identifies the x86_64 16KiB image's
page_shift=14 emulated interface, with 4 KiB base backing. Retained
primary page_size_compat source distinguishes __PAGE_SIZE from PAGE_SIZE and
explicitly describes the x86_64 emulated16KiB case. Report getconf/auxv/Os.sysconf
as observed userspace page-size interfaces, not proof of native16KiB hardware or
backing pages. Runtime Os.sysconf for the app remains a separate required receipt;
it does not establish assistance off. Physical ARM16KiB remains a missing distinct
cell; strict assistance and after-last-install continuity remain unknown/separate.

Ordered plan: record these causal/source/format facts; add a focused Python
page-size helper with fixed commands, strict parsing,5s deadline and retained
source receipt; use it for initial identity observations while keeping
expected comparisons; add meaningful32/64-bit positive and corrupt/missing/
duplicate/termination/timeout/mismatch tests plus fake SDK missing-getconf fallback
and malformed/wrong auxv refusal; update misleading kernel-page labels; root runs
helper/fake checks before another guarded compatibility cell. No app/src,
app/build.gradle, SPEC, native dependencies, caps, renderer, deadline, native
binding, isolation or production JS change is selected. Agent performs no build,
test/device/Git operation; root's normal packaging job runs independently.

## Recorded checks and bounded matrix completion

Root froze app/src at SHA256
`124f3455bb6df553292f5ed0a59cc393aed90195b2ce0faa31ee6f2ce175b842`
and ran the prior frozen helper/runner snapshot sequentially: Bash syntax and Shellcheck
passed, page-size helper12/12, emulator health18/18, fake-runner31/31 (90.202s).
The retained fake-runner file is a completed-output tail, not a full transcript;
its footer records31 tests/OK and root separately retained the first test header.
These synthetic checks do not verify a guest, native library or Java Suite.
Root subsequently validated the scoped installation/refusal runner with Bash
syntax/Shellcheck and30/30 fake tests in71.361s, retained in
`.scratch/P-036-runner-regression-5.log`. The page/health helpers are unchanged;
their12/12 and18/18 results remain applicable. The corrected runner no longer
uses the former hook validator, and regression5 supersedes the older runner result.

Fresh ordinary unsigned release packaging succeeded and its exact APK matches
root's receipt:72514361 bytes, SHA256
`8188318b6291d556aa0c273fc5c54ee48bb0e3964ff021ca083fcdc233acfdb5`.
SDK zipalign passed; all eight native ZIP entries have16KiB offsets and all four
64-bit Realm/Tor ELF LOAD alignments are16KiB. RELRO remainders remain static
observations, not demonstrated runtime defects or passes.

Actual ordinary test-APK DEX inspection disproved incremental Suite absence:
SHA256`e26c3f75f000da505af2f61798158df32bda75f588924e2072e7e458bdbbc89b`
contains the Suite and three nested/synthetic classes. Root's no-init build reused
UP-TO-DATE test compilation/dex outputs. Switching from opt-in compilation back
to ordinary test packaging therefore requires clean ordinary compilation and a
new exact-artifact descriptor inventory. Root will do that after compatibility
profiles, preserving the unsigned release receipt first. No general cleanup
framework or broad AGP diagnosis is selected.

See [verification and current matrix](../../verification/P-036-device-compatibility.md)
for raw evidence and status. API26 regular1 was refused before instrumentation
because getconf was absent; API26 regular2 failed before instrumentation with
INSTALL_FAILED_ALREADY_EXISTS after runner preinstall. API26 regular3 then ran
exactly13 methods:10 passed and3 failed, with no errors/skips; see the recorded
assertion boundaries below. API26 native3 failed its exact1 method on the
FileObserver constructor. The x86_64 emulated16KiB regular3/native3 passed
exact13/exact1 with the old dependency (XML09:26:27/09:28:43).
The maintenance-release reruns remain pending.
Strict assistance OFF is unavailable on the current AGP engine; strict/hook
requests are refused before build and no workaround is selected. Physical ARM/ARM16KiB cells are unavailable.
The separately observed API26 inspected-JavaScript POST failure remains explicit,
regardless of the focused scripts-off batch outcome; no production repair or
minimum-API JavaScript pass is selected or claimed.

Complete this bounded investigation with the available focused fixture results,
recorded failure and unavailable cells. Completion is not a claim that all devices
or every minimum-API viewer path are compatible, and missing strict/physical
cells do not authorize an open-ended diagnostic framework or production repair.
Independent Astra/high review and root integration remain required.

## AGP installation continuity reassessment and scoped correction

Root's API26 regular2 reached initial environment admission but failed before
instrumentation. Retained `runner-evidence/device-tests.log` lines 95–97 in
`.scratch/P-036-api26-regular-2/` show AndroidTestRunner attempting its own install
and refusing `INSTALL_FAILED_ALREADY_EXISTS`. The runner had already installed
both APKs with `adb install -r -t`; this duplicated ownership conflicts with the
engine's non-replacement install. No exact13 runtime pass follows. The initial
bounded auxv receipt did succeed: getconf return code127,304 bytes,64-bit words,
AT_PAGESZ4096. This proves an observed shell-process userspace interface, not the
unexecuted app's sysconf assertion or product compatibility.

Alternatives are to retain preinstall and alter AGP's installation pipeline, or
remove redundant preinstall and retain AGP ownership. Choose the smaller latter
correction. Built APK hash/environment/page admission, app sysconf and exact13/1
XML requirements stay intact. Raw package metadata before AGP explicitly remains
unknown/not-installed. The strict hook premise also fails at this same ownership
boundary: observations before and after cannot prove effective assistance OFF
during instrumentation. Refuse strict/hook requests before build and remove the
unused runtime hook/JSON validator, without designing install receipts, engine
hooks or a production manifest workaround.

Meaningful fake coverage models AGP install separately from an adb-preinstall
marker and fails if both owners install. Regular/native positive paths require
AGP installation and actual instrumentation admission, with unknown package
policy. A concrete AGP install failure must prevent instrumentation/XML and retain
diagnostics/cleanup. Strict requests with/without a hook and non-strict hook
requests refuse before build; ordinary mode continues to ignore that environment
variable. Exact selector, negative XML, resources and cleanup checks are retained.
Root alone revalidates the corrected snapshot before another device batch.

## API26 regular3 bounded assertion reassessment

Root's fresh exact13 XML in `.scratch/P-036-api26-regular-3/device-results/`
(timestamp2026-10-08T01:29:34 UTC) records10 passes/3 failures, no errors/skips,
and unchanged frozen app/src identity. Initial app-process SDK26/x86_64/4096
assertions passed; actual Chrome69 provider has no PROXY_OVERRIDE or
DOCUMENT_START_SCRIPT, but advertises START_SAFE_BROWSING/service-worker support.
Runner exit1 refuses the batch; root reports cleanup and no memory high/max/OOM
counter increments. Preserve the actual failures rather than accepting the pass
count as overall compatibility.

Clipboard failure is fixture ownership: line170 constructs ClipboardManager on
an instrumentation thread with no Looper, before any Activity/route assertion.
Production ClipboardActivity gets the service in the onCreate/UI path. Proposed
smallest correction: use instrumentation.runOnMainSync to acquire that same
service through AtomicReference, retaining all existing scenario.onActivity
clipboard reads/writes/restoration, exact URL assertions and deadlines. Do not
prepare a test-thread Looper or change production behavior. Only a root-authorized
fixture edit, a new source freeze and affected-method rerun can fill this missing
clipboard observation. Root subsequently authorized the single acquisition edit;
it is applied and frozen at app/src SHA256
`8f38c7203cb3ad11d22d6666381b1ee5d2cedc72458986a55533e852526ccb55`.
No other fixture/production change was made. Regular4 subsequently passed the
unchanged clipboard/OpenLink assertions with this acquisition correction.
Regular3 preserves its original124f345... source identity and failure outcome.

The scripts-off method fails its line162 Safe Browsing equality, preference=true
versus WebSettings=false, after initial blocked-title/JavaScript-off/DOM-storage-off
assertions. It does not reach reload/recreation and is not a JavaScript-toggle
failure. Production setSafeBrowsingEnabled uses the preference, and feature
START_SAFE_BROWSING=true does not prove effective setting behavior. Leave actual
provider cause and later lifecycle behavior unknown; preserve the assertion.

The archive method passes selection/cancel and Direct confirmation, launches the
actual separate child, then times out on the exact fixture GET. Later rendering,
cookie/JavaScript and parent/back checks are unreached. ArchiveOnlineActivity
requiresFixedNativeRoute even for Direct; its coordinator refuses unsupported
PROXY_OVERRIDE and failure cancels pending navigation without replay. The actual
false feature receipt supports a fail-closed source explanation but does not
supply an observed child failure-reason assertion. Keep the GET check failed;
no product route relaxation, provider/injection experiment or repair is selected.

See [verification](../../verification/P-036-device-compatibility.md) for exact
pass scope, failures and receipts. Physical ARM and strict OFF remain unavailable;
complete the remaining bounded native/emulated cells and one API26 regular retry
without expanding diagnostics. Final evidence must bind exact13/1 XML and each
artifact/source/guest/process/provider/resource/cleanup identity separately.
Root then preserves existing unsigned/stale-test evidence and the current
compatibility test-APK hash/provenance (contemporaneous, not retroactive per-run
identity), and runs clean ordinary assembleRelease/debug androidTest compilation
without the compatibility init script. A fresh APK size/SHA
and all-DEX defined-class descriptor inspection must prove Suite/nested/synthetic
class absence; source-set omission is insufficient. See verification for the
bounded inventory procedure, then request independent Astra/high review.

## API26 Tor dependency constructor: cause and proposed bounded correction

Root's `.scratch/P-036-api26-native-3/verified-result.json` records exact1 native
method/1 failure, unchanged app/src8f38c720... and XML timestamp2026-10-08T09:23:43.
Actual failure is `NoSuchMethodError: FileObserver.<init>(java.io.File)` in
TorService$1$1/TorService$1 at line267. Cached published0.4.9.13 anonymous class
bytecode directly invokes `(Ljava/io/File;)V`. The [official constructor API](https://developer.android.com/reference/android/os/FileObserver)
places File at API29 and String at API1. The production application-context
BIND_AUTO_CREATE path reaches this same service worker, so this is a reachable
minimum-API production startup incompatibility, not fixture ownership. AAR
minSDK24 does not supply the missing framework method. Preserve the failure and
root's old-dependency simulated16KiB native3 positive outcome as separate cells.

Root fetched exact published0.4.9.13.2. AAR SHA256
`40be745450a8ecfaac8558950bf046f596d7ef6e88107f69334a8c4b6e7d14be`.
Its published source line266 takes getAbsolutePath, and anonymous constructor
bytecode invokes `(Ljava/lang/String;)V`. Raw Java method body delta is confined
to the control-socket worker run method; anonymous constructor descriptors change
File->String and TorService/BuildConfig version constants change. No Java classes
are added/removed. Manifest is byte-identical (min24/same service/INTERNET); POM
transitive versions are identical. All four native libtor.so bytes differ, while
embedded Tor0.4.9.13 strings and LOAD alignment remain (64-bit16KiB,32-bit4KiB).
This establishes a published wrapper fix with rebuilt native artifacts, not native
byte identity or candidate runtime compatibility. Evidence and exact native hashes
are retained in `.scratch/07-tor-api26-analysis-1/`; root download provenance is
`.scratch/P-036-tor-api26-candidate-1/`. Mutable upstream master or cached Maven UI
cannot replace that exact artifact evidence.

Options are (1) leave the measured defect as follow-up, (2) use this published
maintenance release, (3) maintain a local fork/shim/build transform, (4) downgrade
native Tor or raise minimum API. Prefer2: it fixes the exact missing constructor
without changing current native semantic version, application native ownership,
readiness/routing policy or product contract. Fork/transform/private override adds
maintenance and native-lifecycle risk; downgrade abandons current native selection;
raising minimum drops supported devices. Neither is chosen. Root relayed this narrow correction and authorized its catalog-only application.
The version is now 0.4.9.13.2; candidate runtime validation remains pending. It does not authorize old-provider repairs, minimum-API/spec relaxation or
an expanded compatibility framework.

Risks: all native bytes changed despite same embedded version, rebuilt alignment
and packaging must be rechecked, and local control success does not prove real
controller/circuit readiness or lifecycle/recovery. App/src hash alone does not
identify a dependency edit; bind catalog hash/resolved AAR and fresh APK identities.

Ordered change/test plan (catalog step applied; root validation pending):

1. Change only torAndroid version to published0.4.9.13.2 and relevant maintenance
   notes; retain production Java, native service ownership, SPEC and existing
   assertions/deadlines. Reidentify the resolved artifact and source/catalog freeze.
2. Root runs guarded assembly/JVM/lint and fresh all-ABI native ELF/APK ZIP checks.
   Repeat API26/simulated16KiB exact1 positive control and exact13 regular cells;
   preserve historical failure cells and remaining provider limitations.
3. Because native bytes changed, root runs existing current-API36 real-native
   `--tor-readiness` for controller readiness/discovered endpoint, controlled
   DisableNetwork recovery and viewer lifecycle. Keep network readiness separate
   from DisableNetwork1 local-control proof; failures remain failures/unavailable.
4. Root checks existing controlled TorStartupTest6, TorTransportTest1 and
   TorContainmentFallbackTest6 under guarded one-class selection and exact results,
   avoiding known comma serialization. No new Suite/profile infrastructure or
   parallel native sessions; resource/Intel/admission/cleanup remain unchanged.
5. Preserve original release/stale-test evidence; clean ordinary test compilation
   and inspect fresh all-DEX defined descriptors for Suite absence. Record final
   exact artifacts/matrix/known failures/unavailable physical ARM and strict OFF,
   brief implementer correction check, then independent fresh-context Astra/high
   review. No candidate pass or production repair is claimed before these checks.

## Authorized maintenance correction freeze

Root authorized the preceding published-release plan after relay. Only catalog
`torAndroid` changed from0.4.9.13 to0.4.9.13.2; relevant maintenance notes now name
that correction. Catalog SHA256
`8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.
App/src remains frozen at
`8f38c7203cb3ad11d22d6666381b1ee5d2cedc72458986a55533e852526ccb55`.
No service shim/fork, production Java, provider repair, SPEC or minimum-API change
was made. The implementation agent ran no build/tests/device/Git operation.
Root owns resolved-AAR/fresh-APK/static/runtime/clean-inventory verification and
independent review. Historical artifacts and failure/pass cells retain their old
resolved dependency/source identities; they do not become candidate passes.

## Applied maintenance release: API26 native4 result

Root's `.scratch/P-036-api26-native-4/verified-result.json` records exact1 native
pass at XML UTC2026-10-08T09:45:31, source8f38c720... and catalog8493ef... unchanged.
Resolved0.4.9.13.2 AAR independently matches inspected candidate SHA25640be7454...;
runtime debug APK SHA256
`995d0a1237b6fed1b3ac8a02ba417ab43311b6a7c8e91cf3c91dff9e6b9a7e2f`.
Actual API26 x86_64/sysconf4096/Chrome69 facts match the cell. Authenticated
GETINFO version0.4.9.13(git-8aa9ce2e4e3332ef), DisableNetwork1/circuit0, closed
request gate and directHits0 prove positive native control after the constructor
correction. They do not establish network readiness or provider-wide compatibility.
Build/JVM/lint passed (222 JVM/no failures;267 lint warnings), root reported Intel
cleanup, memory peak4813942784 with high/max/OOM counters0/min host6067MiB.
Keep failed old-dependency API26native3 as historical evidence. Remaining candidate
regular/native matrix, current-API36 readiness and controlled startup/gating,
fresh packaging/clean ordinary Suite absence and review remain required.

## Applied maintenance release: API26 regular4 result

Root's `.scratch/P-036-api26-regular-4/verified-result.json` and fresh XML record
exact13/11 passes/2 failures, no errors/skips, UTC2026-10-08T09:48:17. Source8f38c720...
and catalog8493ef... are unchanged; debug APK995d0a... matches native4. The clipboard/
OpenLink method now passes after the narrow fixture acquisition correction.
Safe Browsing equality at WebActivityJavaScriptTest162 and confirmed child GET
at ArchiveSnapshotDeviceTest162 still fail, with later assertions unreached.
Keep those failures and the separate enabled-script POST failure; no further
provider analysis/repair or assertion weakening is selected. Build/JVM/lint passed
(222 JVM/no bad cases;267 warnings); root reported Intel/owned cleanup, memory
peak3679539200/high-max-OOM0/min host5626MiB. Candidate simulated16KiB regular/
native, current-API36 readiness/controlled13, fresh packaging/clean Suite inventory
and independent review remain required. This11-pass subset is not a passing batch
or complete minimum-API viewer claim.

## Current artifact preservation and corrected runner checks

Root preserved current candidate APK bytes at2026-10-08T10:11:26.804084 UTC in
`.scratch/P-036-candidate-artifacts-before-clean-1/`, with source8f38c720... and
catalog8493ef.... App995d0a.../91791708 bytes; compatibility test APK SHA256
`71f40a59dcfd661e683a2c2b145b397781e53e006d36c58580250fa63a7a56f3`/1420953 bytes.
This is a contemporaneous current-artifact receipt after API26 regular4; the
retained test mtime predates the maintenance-release app build. No retroactive
observed test-APK hash is claimed for earlier runs. Fresh clean ordinary release/
test artifacts will have their own identities and defined-DEX absence inventory.
Current installation/refusal runner regression5 records30/30 passes in71.361s;
Bash/Shellcheck and unchanged page12/health18 passes are recorded separately.

## Applied maintenance release: simulated16KiB regular4/native4 results

Root's `.scratch/P-036-16k-regular-4` and `P-036-16k-native-4` retain fresh exact13
and exact1 passes, XML UTC2026-10-08T10:42:53/10:45:13 after starts10:39:58/10:43:22.
Source8f38c720..., catalog8493ef... and runnerbc41bff4... stay frozen; runtime APK
995d0a... matches the candidate. Actual SDK36/64-bit x86_64/sysconf16384/provider
133.0.6943.137/all four features match the cell. Native authenticated0.4.9.13
(git-8aa9ce2e4e3332ef), DisableNetwork1/circuit0, closed request gate/directHits0
and1525ms establish local control proof. Assistance is unknown; this is simulated
userspace16KiB, not strict OFF, hardware16KiB or physical ARM verification.

Both build/JVM/lint checks passed (222 JVM/no bad cases;267 warnings), root reported
Intel/owned cleanup. Regular peak4721168384/min host5438MiB and native
peak4573560832/min host5818MiB; high/max/OOM counters0 in both. Keep API26's two
remaining viewer failures and prior enabled-script POST failure. Readiness1,
controlled startup/transport/containment13, clean ordinary release/test inventory
and independent review remain pending. Original-main P-038/P-039 integration is
separate from this frozen compatibility checkout's evidence.

## Applied maintenance release: current-API36 readiness2

Root's `.scratch/P-036-candidate-readiness-2` records fresh exact1 readiness pass,
XML UTC2026-10-08T10:58:20/start10:55:48, frozen source8f38c720.../catalog8493ef.../
runnerbc41bff4.... Actual SDK36/x86_64/WebView153.0.8010.36 environment reaches READY
in12676ms, verified discovered SOCKS port44927 and recognized Tor check. Controlled
DisableNetwork blocks requests; explicit Retry recovery and recovered Tor check
pass, viewer lifecycle=true/total22645ms. Build/JVM/lint passed (222 JVM/no bad cases;
267 warnings); root reported Intel/owned cleanup, peak4944003072 bytes,
high/max/OOM0/min host7382MiB. This supplies real controller readiness/recovery
and lifecycle evidence separately from local DisableNetwork1 native proof.

Readiness1 failed before tests because the isolated P036 SDK lacked the normal
AVD image, as its emulator.log explicitly reports. No fresh XML/runtime verdict
comes from that attempt. Root changed only ignored supervisor SDK views to the
existing P035 SDK/normal Medium_Phone_API_36.0 AVD; source/catalog/runner/caps stayed
frozen. No provider fix or new investigation was selected. Controlled13, clean
ordinary release/test inventory and review remain pending. Original-main P038/
P039 combined-source checks are separate from this checkout's frozen evidence.

## Final candidate packaging and controlled13 profile correction

Root's candidate controlled13 attempt1 executed exact13,11 passed/2 failed
(XML UTC2026-10-08T11:01:42), frozen source8f38c720.../catalog8493ef...,222 JVM/no
bad cases/lint267. Both real consent-button clicks fail the90% visibility
precondition at TorStartupTest.launchViewer403 before later assertions. Retained
physical720x1600/override1400x560/density280 agrees with P038 restoration receipts
that preserve an inherited override. Controlled1 font/rotation and the override's
original creator are not captured; no normal-profile product verdict follows.
Keep this actual failed receipt. Root's separate controlled2 explicitly selects
720x1600/font1, restores prior settings and preserves source/assertions/caps;
its exact13/13 terminal pass is recorded below. The selected-suite wrapper SHA differs
intentionally from canonical runnerbc41bff4...; no source/runner fix was selected.

Clean package3 exit0 records unchanged source/catalog, UID1000/no emulator/no
distribution signing, UTC11:04:06–11:05:47 and peak2402537472/high/max/OOM0.
Package2's user-bus sandbox failure occurred before build and cannot supply fresh
artifacts. Preserved-copy inventory in `.scratch/07-compatibility-release-2/`
binds unsigned release72532409 bytes SHA256
`d95f277d37eafc5e2bd7a009c746049c37de0997ac169701f033bd5f57559021` and clean ordinary
test1031598 bytes SHA256
`54f922a517f6a48af01ce170998d359dea7a7392565feb88b9847ed9e63bc2b6`.
All four production DEX/three ordinary test DEX have no Suite class definitions;
the earlier incremental artifact's stale Suite failure remains historical.
Release minimum26/target36/version9/1.1.1 are preserved. Its eight native entries
are uncompressed/ZIP16KiB-aligned, SDK zipalign passes,64-bit Realm/Tor LOAD
alignment16384 remains, and native bytes match resolved Realm10.19.0/Tor.2 AARs.
32-bit Tor4096/Realm16384 and unknown strict-policy/physicalARM remain explicit.
Signature-layout observations are not apksigner verification or release runtime.
The verification record retains full hashes/provenance and precise limitations.

## Final candidate controlled13 normal-profile result

Root's `.scratch/P-036-candidate-tor-regression-2` records exact13/13 passes, fresh
XML UTC2026-10-08T11:09:47/start11:06:13, frozen source8f38c720.../catalog8493ef...,
222 JVM/no bad cases and build/lint passes with267 warnings. Actual profile-test
is720x1600/density280/font1/411x914dp portrait/API36/x86_64. The root-owned ignored
profile/selector wrapper SHA256
`a59e0f09f96b551f101bb5f4e7fec5ccf9eba33578a38c53ae98dcd03603d818` differs from
canonicalbc41 intentionally; source, dependency, assertions and caps stayed
frozen. The selected13 are startup6/transport1/containment6. Profile-before and
restore both observe1400x560/font2; this does not retrospectively fill attempt1's
missing font receipt or identify the original creator. Attempt1's actual11/2
failure remains. Root reported Intel/Mesa IrisXe, owned stopped-emulator/settings
restoration, peak5373894656/high33/max/OOM0/min host6834MiB. These controlled
normal-profile passes, native/local proofs, real readiness and clean packaging
complete the selected available checks; API26 viewer/POST failures and unavailable
strict OFF/physicalARM cells remain explicit. Independent review/integration are
pending; universal device compatibility is not claimed.

## Review and completion

Fresh independent `/root/compatibility_implementation_review`, Astra
(`gpt-6-astra`)/high/fresh context, returned APPROVE with no blockers or missing
required checks. Reviewed full patch SHA256
`9f1f3df96ecacf5d24f16491a6c8fc8cea9d6ba60300aca930e7a8e5bc725f77`, source8f38c720...,
catalog8493ef... and canonical runnerbc41bff4.... Reviewer independently rehashed
361 source and33 evidence entries, exact XML selections and preserved all-DEX
Suite absence, and reran12 page/18 health helper checks plus Bash syntax.
The optional guide wording correction now records the completed clean-artifact
check while retaining the actual incremental-artifact failure.

Exact reviewed executable/configuration changes were locally squashed at
`d532a45`; existing P038/P039 source and approved D2/D3 SPEC were preserved.
Combined-source identity14ab4ac2... and catalog8493ef... remained unchanged during
post-integration debug/ordinary-test assembly,229 JVM passes and lint0errors/
262warnings. This build/JVM/lint evidence is separate from the affected-source
runtime receipts above. No push, distribution signing or release-runtime claim.
Selected acceptance is complete as a bounded investigation with recorded failures
and unavailable cells; it does not claim universal device compatibility.
