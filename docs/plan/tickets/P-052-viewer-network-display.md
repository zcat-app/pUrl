---
id: P-052
title: Show truthful viewer route, passive network checks and page state
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md#b-13-shared-viewer-route-and-network-status, ../../SPEC.md#b-2-no-direct-fallback-from-tor]
design_refs: []
---

# P-052: Show truthful viewer route, passive network checks and page state

## Problem and evidence

The human approved B-13 from `.scratch/P-046-direct-checks-proposal-revision-2/proposal.md`;
the adopted SPEC at analysis time has SHA-256
`f86ff6c6da99a7edf70bc5ea43abad1c4bcb8ad00107d2952d482151a0aa0690`.
This ticket implements the Direct/Tor display and passive Android VPN observation.
Production I2P (B-12) remains unapproved; active DNS/WebRTC tests remain unselected.

Current source evidence: `WebActivity.updateTorPanel()` makes `tor_status` green from
`TorController.Snapshot.state == READY` before testing `torRouteReady()`; the engine
may be ready while this renderer is preparing, refused or stale. The layout uses a
hard-coded `TOR:` label and color dot for Direct as well. Direct uses the existing
lease-preparing message. Request-debug `status` and `pageLoaded` do not form an
independent localized compact page outcome. There are no passive VPN observations
or DNS/WebRTC check results. These are source observations, not a runtime defect
reproduction. B-13 adds the presentation contract without replacing admission.

The neighboring zCat `HomeFragment.findVPN()` calls `getActiveNetwork()` /
`getNetworkCapabilities()` and checks `TRANSPORT_VPN` once on resume. This is a
useful passive API precedent only: its unguarded null handling, absence of
lifecycle/network identity fences and binary safety-like labels cannot satisfy B-13.
`ACCESS_NETWORK_STATE` already exists in pURL's manifest; no new permission is needed.

## Approach and boundaries

### Domain, causal flow and ownership

- `TorActivity` freezes `isTorEnabled` per viewer and restores it across recreation.
  `ArchiveOnlineActivity` inherits this production viewer; local imported snapshots
  are `isImport`, acquire no online lease and do not start Tor. The network panel
  applies to online viewers only, including admitted archive children.
- `TorController` alone owns its process-lifetime native binding, probe worker,
  freshness and generation. Its listener is active between Activity `onStart` /
  `onStop`. Snapshot READY is engine evidence, not this viewer's admission receipt.
- `WebActivity.Renderer` owns the actual WebView, request scope and capture matcher,
  exact native `RouteLease` and captured `ReadyRoute`. The coordinator is the sole
  process native-owner/proxy registry; it exposes `isRouteReady(owner, lease)`,
  `RouteLease.isCurrent()` and observational `availability()` / `observeAvailability()`.
  A renderer is released only after actual destruction. Existing acquire callbacks,
  timeouts and explicit Retry manage admission and empty-owner recovery. Presentation
  must neither call those operations nor add readiness authority.
- `refreshNativeForms()` records coarse resource-message failures today. Preserve
  the actual coordinator failure enum alongside that existing message solely for
  accurate presentation (unsupported/busy/stale/config/broker/retirement); keep the
  same failure routing and recovery. Global clearing/retirement availability may
  explain an unadmitted viewer; it never makes another viewer's lease Ready.
- Route rendering runs on the UI thread from existing viewer transitions plus a
  lifecycle-owned passive availability subscription. A pure presentation mapping
  consumes an immutable input of selected route, authoritative snapshot, current
  renderer/lease identity checks, preparation/failure and coordinator availability.
  Direct compact mode names the route and shows checks with no routine bootstrap
  stage. Actual blocking failure appears beside the checks. Tor maps STARTING to
  Connecting, verified engine without current matching viewer lease to Preparing
  viewer route, matching current transport+lease to Ready, observed retirement to
  retirement in progress, and failures/quarantine/ambiguous retirement to Blocked.
  Indeterminate progress only; no percentages, ETA or engine-off claim.
- VPN observation is Activity-owned and passive, registered/unregistered with
  foreground lifecycle. Callback delivery goes to the UI handler. Each registration
  has an identity; every network callback is accepted only for that registration
  and the current app-default Network. Network replacement first invalidates old
  capabilities. A pure observation reducer and an Android adapter preserve UNKNOWN,
  NO_DEFAULT_NETWORK, VPN_REPORTED and NO_VPN_REPORTED distinctly. Initial reads
  verify default-network identity around capabilities; incomplete/racing/failed
  reads stay Unknown. Delayed onAvailable/onCapabilitiesChanged/onLost from an old
  network or old lifecycle must not restore stale values. No periodic polling,
  request, DNS lookup, active probe, router operation or connectivity claim follows.
- Page presentation belongs to the renderer/navigation, separate from route and
  debug status. A navigation token/epoch must fence queued main-frame request
  outcomes and callbacks so late work cannot overwrite a newer page or retired
  renderer. `onPageFinished` cannot erase a previously observed main-frame HTTP,
  TLS, request or WebView error. Subresource errors do not become page failures.
  An explicit new Load starts a fresh page outcome; internal about:blank used for
  script containment is excluded. Local imports retain their existing snapshot UI.
  No WebView history, URI/provider request, form or GET is replayed by rendering.

### Options, uncertainty and choice

1. Extend the existing color dot with a fresh engine/VPN lookup: small but continues
   conflating engine, lease, destination and network claims; rejects B-13 ownership.
2. Build a new readiness/check controller: risks a second router/lease state machine,
   duplicated lifetimes, requests or fallback. Rejected because source admission is
   already authoritative and B-13 is observational.
3. Add small pure display/observation helpers and an Android lifecycle adapter,
   integrate them in the current Activity/XML flow. Chosen: testable stale-event
   fences and truthful mapping without changing transport ownership. More localized
   text and observer teardown need explicit coverage.

Source limitation found before implementation: WebView's page/error callbacks
provide WebView/URL but no authenticated document/navigation identifier. Existing
request-scope and cookie-page tokens can fence intercepted outcomes, including
late same-URL request work, but cannot distinguish an arbitrary delayed provider
callback from a subsequent same-URL visit. Use those existing tokens for app-posted
request outcomes and current renderer/accepted-address checks for provider
observations; do not invent provider IDs or claim that remaining ambiguity solved.
Provider ordering of `onPageStarted`, interception and error callbacks
must be tested on actual Android/WebView; do not assume onPageFinished means success.
Controlled page-error tests with a healthy lease distinguish page attribution from
route failure. Android can report no default network or incomplete capabilities;
neither is VPN off. Device callback tests supplement pure reducer tests, while no
UI test proves VPN traffic coverage. Existing dirty P-049/P-050/P-046 work is baseline,
not part of this implementation's claim.

### Preserved controls and risks

Keep fixed Direct/Tor route selection, exact generation/SOCKS/client matching,
refusal/no fallback, empty-route Retry, explicit fresh-GET Load, cancellation without
replay, service process lifetime, request debugger and capture/redirect attribution,
script/form consent and limitations, archive ownership and external browser routing.
Passive status cannot accept script consent, grant readiness, start/restart Tor,
change preferences, create I2P controls/stubs or alter request policy.

Details is a separate local expand/collapse control, not the existing request-debug
Advanced switch. Direct compact mode includes VPN/DNS leak/WebRTC leak; Tor has the
same checks in Details. DNS/WebRTC always say Not tested; Details says active tests
are unavailable. Include default-network scope, split-tunnel/DNS/kill-switch/other
apps/anonymity limitations, no provider/exit/country inference, existing Tor DNS
hints/system-service uncertainty and historical WebRTC mechanism limits. No shield,
combined Protected indicator or claims from scripts-off/API removal/page success.

Use wrap-content vertical rows in the existing ScrollView, 48dp controls, localized
text plus consistent accessible symbols and optional colors. Deduplicate polite
announcements by changed full summaries; do not steal focus. Page error and actual
route refusal remain visible when Details is collapsed. Keep consent rows beside
their existing controls. Show reachable Load/Details; offer Retry only on actual
recoverable failure; keep Cancel/Stop loading/Close viewer distinct from shutdown.
Actions are explicit user actions and reuse/cancel existing page work, never an
observation side effect. Tor closure text explains that native Tor stays running.

## Implementation and test plan

1. Capture current affected baseline files, including already dirty content, under
   `.scratch/P-052-network-display-implementation-1/baseline/` with hashes, Git state
   and binary-safe diff. Root summarizes this ticket before implementation starts.
2. Add pure presentation and passive-observation models plus an Android default
   network observer; model lifecycle identity/current-network admission and failed
   reads. No global router or active-test abstraction.
3. Integrate observational lifecycle setup/teardown and route rendering in
   `WebActivity`; use existing exact owner/lease/transport predicates and carry
   coordinator failure reasons without changing routing/recovery decisions. Replace
   the engine-only green dot. Keep local snapshots out of online status.
4. Track compact page outcome with renderer/navigation attribution; add main-frame
   HTTP/request/TLS/WebView error feedback and preserve failures through finish.
   Keep subresource/debug outcomes separate and exclude containment about:blank.
5. Add compact/check/Details/page/control rows in `webview_activity.xml`; localize
   every new visible/accessibility message in en/cs/es/ru. Preserve existing consent
   controls, reachable Load/Retry, explicit cancel/stop-loading and closure semantics.
6. Add meaningful JVM transition/mapping regressions and focused production-viewer
   instrumentation with controlled Tor/coordinator/HTTP fixtures. No active VPN,
   DNS or WebRTC probe is introduced. Root owns all serial Gradle/device execution.
7. Update architecture/screen-map and ticket/index documentation, brief implementer
   correction check, then root's fresh-context Astra/high independent review per
   the repository workflow. No separate pre-review agent.

Expected existing files: `WebActivity.java`, `webview_activity.xml`, all four
`values*/strings.xml`, `docs/ARCHITECTURE.md`, `docs/plan/README.md` and this ticket.
Expected new files: viewer route/page display model, passive VPN state/observer,
meaningful JVM tests and one focused viewer-display device test. TorController,
TorActivity, coordinator, manifest, SPEC, release/build/dependencies and unrelated
work are read-only baseline dependencies unless evidence requires a documented
in-scope change. No I2P production integration is implemented here; full future
B-13 I2P readiness/tunnel/retirement/controls remain an enablement gate linked to
[P-046](P-046-embedded-i2p-feasibility.md), which is still unapproved for production.

## Acceptance

- [x] Every online Direct/Tor viewer names its fixed route with accessible symbols
  and text; preference changes do not mutate the selected route. Local snapshots
  retain their existing local presentation and no network observer triggers work.
- [x] Direct compact mode shows VPN's truthful passive result plus DNS leak and
  WebRTC leak Not tested, no routine Preparing/Ready/Ending sequence, reachable
  Load/Details and any actual native-lease refusal reason beside those checks.
- [x] Tor compact readiness requires the current renderer's matching native lease
  and exact current verified transport. Engine-ready/lease-pending is preparing;
  clearing/retirement and blocked ambiguity are distinct and reasoned. Service
  closure is never claimed from viewer closure.
- [x] Passive VPN states distinguish reported/nonreported/no-default/unknown;
  current network and lifecycle fence old callbacks. Backgrounding unregisters,
  recreation obtains fresh observations, and observation sends no requests.
- [x] Details qualifies pURL's app-default network observation, limitations and
  unavailable active tests. No provider/exit/Tor-over-VPN, safety/anonymity, Passed
  or No leaks claim is made. Tor's three checks stay available in Details.
- [x] Compact Not loaded/Loading/Loaded/Page failed and applicable main-frame errors
  are independent of route health, survive finish callbacks and reject late old
  renderer/token-owned request outcomes. Provider callbacks retain the documented
  same-URL identity limitation. Actual refusal and page failures remain compact.
- [x] Explicit Load remains fresh GET; Retry only prepares; Cancel/Stop loading and
  Close viewer are reachable and never replay or imply engine shutdown. Existing
  forms/scripts consent, debugger, redirects, fixed-route archive children and
  local import ownership remain intact.
- [x] All four locales, large-font/landscape wrapping, natural focus order, 48dp
  controls, accessible symbols/text and deduplicated polite status updates pass
  controlled checks; installed TalkBack speech is claimed only if actually tested.
- [x] Focused JVM, debug build, lint, production-viewer device preservation and
  independent review evidence are recorded; no unimplemented I2P/active-test gate
  is presented as passed.

## Verification

Planned, not run during baseline analysis:

- JVM display mappings: verified engine with absent/stale/wrong-owner lease is
  never Ready; exact lease+transport is Ready; Direct never has a routine stage;
  busy/unsupported/stale/quarantine/blocked retirement reason wins; healthy route
  plus HTTP/request/TLS page failure stays route-ready; failure survives finish;
  old navigation/renderer finish/error is ignored.
- JVM observer transitions: registration start/stop/restart identities; initial
  null network versus missing capabilities/read failure; VPN/non-VPN current
  capabilities; replacement clears old result; delayed old available/capabilities/
  lost and previous-registration callbacks cannot restore it; identical updates
  are deduplicated. Android adapter must check actual default identity around reads.
- Root serial Java/resource checks: JDK25 wrapper `:app:testDebugUnitTest`,
  `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, affected lint. Inspect actual
  results, not template test/build success alone.
- Root resource-aware device runner preflight, controlled focused trial then
  required bounded checks: production Direct compact checks with actual passive
  default-network sample; controlled observation-source VPN/non-VPN/no-default/
  unknown replacement/lifecycle; delayed coordinator apply proving engine-ready
  cannot green the viewer; unsupported/conflict/stale/retirement refusal;
  zero additional requests on status/Details/observer transitions; destination
  HTTP/request failure with healthy ready route; explicit Retry then Load request
  count; Cancel and recreated/backgrounded viewer do not replay; archive local
  path does not start Tor/acquire lease; confirmed child inherits fixed status.
  Existing TorContainmentFallback, NativeFormForwarding/JavaScript and relevant
  route ownership tests provide preservation coverage. Controlled fixtures do not
  establish live VPN traffic coverage or native Tor readiness.
- Locale/device presentation: actual en/cs/es/ru content, font scale and landscape
  screenshots/UI nodes; checks and failure rows wrap and all controls can scroll
  into view and activate with keyboard/node action; no status update steals focus.
  Record actual SDK/ABI/page-size/WebView provider. Native Tor service lifetime
  closure evidence must reuse applicable real runtime checks or be marked missing,
  never inferred from a fixture.

Analysis-only verification: inspected current Git state, AGENTS/workflow/SPEC B-13,
architecture, handoff leads, production viewer/controller/coordinator/layout/
resources, test fixtures and neighboring zCat observer. No Gradle, adb, emulator or
network work has run for this ticket at this stage.

## Review and completion

Root delivered the pre-code summary and authorized implementation. The focused
working-tree source is prepared: four small display/observation helpers, viewer
integration, layout and 40 localized strings in each shipped locale; three focused
JVM classes (11 methods) and one controlled-viewer device class (8 methods).
The baseline and finite source packet are under
`.scratch/P-052-network-display-implementation-1/`; the packet separates this
delta from pre-existing dirty P-049/P-050 and other work.

Disk-only correction checks parsed all five affected XML files, checked uniqueness
and equal new keys across four locales, verified added layout/Java string and ID
references, checked affected diff whitespace and confirmed the SPEC, manifest,
TorController, TorActivity and coordinator still match their captured identities.
An initial string-reference check included the pre-existing library-owned
`appbar_scrolling_view_behavior`; the corrected check scopes newly added
references and passes. This is source preparation, not compiler or test evidence.
No Gradle, compiler, adb, emulator or network work was performed by the implementer.

The device source uses bounded Activity actions while work is pending, controlled
proxy/Tor fixtures and an in-process counted HTTP interceptor. Its four VPN
results are injected presentation inputs, not a configured real VPN; the actual
observer unregister check additionally rejects an old registration callback when
an actual default network exists. The pure reducer checks network replacement and
all stale lifecycle/network identities. Native-form completion has a pure scoped
observation check; preservation still needs the existing real form-forwarding
device suite. The eighth method,
`largeTextLandscapeKeepsLocalizedStatusAndControlsReachable`, is opt-in through
`purlNetworkLayoutProbe=true` and a root-selected owned-emulator font profile. It
requires actual fontScale >=1.6, requests/restores per-Activity landscape orientation,
checks all four locales for measured wrapping/fit and fully visible 48dp controls,
activates Retry/Details/Cancel/Load/Close, and checks keyboard focus survives a
presentation update. The existing instrumentation-only `IsolatedTorProbe` marker
now permits METHOD targets so ordinary suites exclude this method. It changes no
system setting or production seam; root must restore its external font profile.
These checks, real Tor service lifetime and installed TalkBack speech still require
separately recorded actual evidence. No screenshot is captured
and the Protect screen preference is not altered by these tests.

Root's first build failed at `:app:processDebugResources`: Android treated the
leading `?` in each locale's `viewer_vpn_unknown` as an attribute reference.
Evidence: `.scratch/P-052-network-display-implementation-1/root-build-1/build.log`.
The correction escapes that literal symbol as `\?` in all four resources, retaining
the visible question mark and translated text. Disk inspection found no other new
unescaped leading `?` or `@` values. The original packet is preserved under
`revision-1/`; revision 2 records this bounded resource correction. Assembly,
JVM/device tests and lint remain unverified pending root's next serial execution.

Root's pre-build source correction identified that provider `onReceivedHttpError`
can reflect the adapter's synthetic HTTP 502 after a TLS/request refusal. Revision 4
separates adapter-owned failure from provider status observation: owned refusal
keeps its reason with HTTP status 0 unless an actual intercepted HTTP error was
observed, and actual HTTP 503 survives later provider 502. The existing JVM method
covers both callback orderings; the TLS device method rejects the synthetic HTTP
label. Revision 3 preserves the preceding layout source packet. These regressions
are prepared source, not executed evidence. No routing/error-response behavior
or provider callback identity guarantee changes.

The first actual focused device batch ran all eight methods (five passed, three
failed, none skipped). Its immutable evidence is
`.scratch/local-test-gmYaphjR/preserved-device-results/TEST-Purl_P049_Fresh_API36_20261009(AVD) - 16.xml`
and the named per-method Logcat files beside it; this run directory contains no
`final-logcat.txt`. TLS presentation assertions passed before the exact total-request
assertion found two requests. The fixture records no URL receipts yet, so favicon
versus duplicate main GET remains unresolved; the data icon exists only in its
successful HTML response, not the production plain-text refusal body. The layout
receipt establishes en/font1.6/landscape914x411 before `requestFocus` failed. Existing
keyboard tests first send TAB to leave touch mode, which this helper omitted.
Recreation failed awaiting Load, with no captured admission state. The unchanged
coordinator rejects acquire as BUSY while the previous owner retires/clears; this
existing barrier requires explicit Retry before empty admission and explicit Load.

Revision 6 plan: (1) retain finite owned-fixture method/path receipts and the exact
TLS single-request assertion to discriminate any extra request; (2) send hardware
TAB and await non-touch mode before keyboard focus, without production focus
changes; (3) observe recreated Load or Retry, require exact BUSY for a Retry branch,
record the route/owner state, await actual retirement then explicitly Retry, and
assert no replay before Load; (4) include scoped UI/coordinator/receipt diagnostics
in bounded timeout failures. Rerun the exact eight-method batch under root control;
no failed/skipped result counts as acceptance, and the TLS cause still needs actual
receipts. No production authority, admission or response behavior changes.

Root owns serial validation and the required fresh-context Astra/high review.
Ticket remains in progress until acceptance, required evidence, review and
integration. I2P production and active DNS/WebRTC tests are not implemented and
their future enablement gates are not marked passed.


## Root actual validation, 2026-10-11

Source revision5 manifest
`194faf7697761bcd92ae3424259719d0ad8af1096ba82296f645b2af91bf946f`.
Build1 failed resource linking (leading question marks), preserved and corrected.
Build2 compiled Java/resources but its96-task scope prevented the test JVM from
starting (EAGAIN; pids.events max164; memory events0). No test pass was inferred.
Root selected the already-established512-task bound for the full app build, keeping
6144MiB floor, 5/6GiB memory,512MiB swap,CPU300 and deadlines. Build3 passed all459
JVM tests/41classes (no failures/errors/skips), including11 new methods, then device
compilation found a nonpublic NetworkCapabilities setter. Revision5 replaces only
that synthetic stale-callback input with the public constructor; the regression
still detects an unwanted publication. No hidden reflection/dependency was added.

Build4 finished naturally0: debug and clean ordinary device APK assembly/lint,
zero lint Error/Fatal; JVM source is unchanged from build3 and its actual XML is
preserved under root-build-3/jvm-results. Build4 peak1,359,638,528 bytes, all memory/
PID events0. Actual summaries/artifacts are under the ignored implementation
packet root-build-4. APK identities target
`1e60f7971c6b48e5d62b23fa072000a510b16aa48b046a496840948409b06eb8`
and test `6872ab3c62755d666020ae74df2474cdf16d6826a50c6f8e6380f6068c8061df`.

Root read the complete finite checked-runner derivative at
`.scratch/P-052-focused-runtime-source-1`, manifest
`456eaefc982aab212d321013c01e3cbfafd3e9cd7552f9ede7ab4f25fdba8683`,
verified every source pin and explicitly reconciled its older test snapshot to
revision5 without overwriting the frozen packet. It selects exactly8 methods,
owned API36/x86_64/4KiB/WebView154.0.8037.106, four cores/3072MiB/Intel/Vulkanoff,
unchanged memory guard and512tasks, and restores the owned emulator font setting.
Actual run `.scratch/local-test-gmYaphjR` is underway. Runtime/layout/preservation
and fresh independent review remain pending; build does not grant them. Existing
runner cleanup does not prove natural descendant retirement, and UI fixtures do
not prove native Tor/VPN/DNS/WebRTC traffic protection.


The first actual8-method run finished FAILED:5pass/3failure/0error/0skip.
Owned TLS page-error presentation passed its reason/no-synthetic502 assertions,
then failed aggregate requestcount2 versus1. Large-font layout reached keyboard
activation, where target requestFocus returnedfalse. HTTP503 preserved pagefailure
and healthyTorReady before recreation, then the post-recreation Load wait timedout.
The failures are retained in local-test-gmYaphjR/preserved-device-results and logs;
no unrun acceptance or pass is inferred. Root selects source/evidence causal analysis:
separate actual duplicate main GET from browser secondary/favicon requests, physical
keyboard touch-mode state from focusability, and legitimate old-owner retirement/
refusal from a presentation bug. No automatic retry/replay, focus-forcing production
change, blanket counter weakening or admission relaxation is selected.

Observed emulator/API/provider/font configuration passed before tests; font1.0 was
restored afterwards and the owned emulator stopped. Peak4,923,777,024 bytes with
all memory/PID events0 and taskscap512. Existing cleanup does not prove natural
all-descendant retirement. Native/privacy/preservation/review remain pending.

## Revision 7 selected finite device-source correction

The revision6 run completed eight methods: six passed, two failed, none skipped.
Immutable evidence is `.scratch/local-test-3VbRj20E/preserved-device-results/
TEST-Purl_P049_Fresh_API36_20261009(AVD) - 16.xml`, SHA256
`bb8801a93a5fd15b8dd3eace26c663bb247cd999ed09ad1ee245e3403cd5c976`.
TLS receipts prove exactly `GET /network-display` and `GET /favicon.ico`; the page
reason, no-synthetic502 and healthy Direct assertions passed. Recreation recorded
actual BUSY/refused renderer destruction and explicit Retry with zero replay, and
passed. Layout reached en/font1.6/landscape914x411, hardware focus, Details and focus
preservation before an unnamed reveal failed. The next source action is Cancel
while Retry has cleared routeRecovery and the recovered renderer is empty pending
admission: no page intent exists, so production correctly keeps Cancel hidden.
This target attribution is source-supported inference; the saved stack names no ID.

Root selects strict full synthetic URL/method accounting: exact one owned main GET,
zero or one observed same-origin favicon GET, complete receipt totals and refusal
of duplicate/unexpected requests. Layout releases empty native admission without a
request, then explicitly Load enters one bounded test-client main-response gate.
Only actual page Loading exercises visible/scrolled 48dp Cancel through node
activation. All cleanup releases the gate and waits boundedly for interceptor exit.
Cancellation permits no extra main request or stale page completion in the recorded
window; separate fresh Load must send exactly one additional main GET and complete.
All four locales retain real text/geometry/actions/focus checks and configuration
restoration. Reveal diagnostics name the resource and actual visibility/enabled/
keyboard state. No production authority/admission change, replay or arbitrary
same-URL provider callback-isolation claim is added. Source preparation is not a
passing device result; root builds/runs serially after inspecting this finite delta.

## Selected script-choice fixture ownership correction (revision 8)

Actual exact nine-method preservation run failed one first page predicate in
`TorJavaScriptChoiceTest.reviewingChoiceReusesInspectorWithoutReloadOrDuplicatePost`;
the other eight passed, with no skips. Original XML at
`.scratch/local-test-Z4NSxUHZ/preserved-device-results/TEST-Purl_P049_Fresh_API36_20261009(AVD) - 16.xml`
is SHA256 `b4dea60d6d4e59913b90621e60efb8cdfa09e5d98588b97cfa50deb4cdb72879`.
The real recommended-off button click was recorded; no page/title/progress/request/
route-source receipt exists, so the actual cause remains unproven. Source shows
that the production coordinator captures its first controller, while earlier
TorStartup and this fixture swap different controllers without coordinator
replacement. A retained source may refer to the earlier closed fixture despite
the viewer's new READY controller. This unchanged pre-P052 ownership premise is
stronger than a generic BUSY hypothesis; no production display bug is established.

Root selects existing actual-AndroidBackend fixture ownership instead of another
diagnostics-only cell. Ordered plan: capture the exact additional pre-change class;
read the existing coordinator without creating/binding one, record old/new source
controller object identities and snapshots, and require its actual IDLE/inactive
runtime/member/observation state within the existing 10s retirement bound. Only
then install the script-choice fixture controller, use the existing test singleton
seam to clear that exact inactive coordinator, create the actual production
AndroidBackend coordinator and verify it binds this exact controller. Preserve
all consent/body/single-inspector/no-replay assertions. Keep the original 15s page
predicate with bounded Activity observations and actual state diagnostics. Normal
Activity finish and observed owned IDLE/inactive retirement precede exact previous
coordinator/controller/client/preference restoration; busy/partial retirement
fails closed and must never overwrite a live owner. No automatic Retry/route/
consent change or production edit is selected.

Root will rebuild and rerun the same exact nine-method preservation suite because
fixture composition changed. Passing the corrected fixture does not retroactively
prove the original failure's cause; captured old-source receipts must support any
causal claim. The already-frozen P052 eight-method display suite is unchanged.
Source-only disk checks and finite manifests precede root compiler/runtime work.

## Revision 9 selected cleanup-thread correction

The revision8 exact9 run at `.scratch/local-test-fXgE8V0u/preserved-device-results`
finished eight passes and one failure, zero skips. Original script-choice consent/
inspector/POST assertions passed; only After cleanup failed because the implementer
placed `ActivityScenario.getState()` inside a main-thread fixture action. The API
requires the instrumentation thread. Original failed XML is SHA256
`07c1b108d5e6e613fe38ef74a392a0485d9d275cda1ab5fe33b46bf6ea280558`.
Receipts show prior coordinator c70cd39 captured controller da4ef7e/READY/g3,
new fixture d0803f5/STARTING/g0 and owned coordinator21c858a bound to d0803f5.
Different captured controller identities/generations are observed; the prior
controller was recorded READY, so a closed-source claim is not established.
The earlier failure's exact runtime cause remains source-supported rather than
retroactively proven.

Root selects only moving all-scenario DESTROYED assertions onto the instrumentation
thread after observed owned inactivity and immediately before guarded main-thread
restoration. Actual owned/previous inactive and exact singleton identity checks
stay on main. The destruction barrier, consent/body/single-inspector/no-replay
predicates and all other fixture behavior remain intact. Revision8 and failed
source/XML are preserved. Root rebuilds and reruns the same exact9 suite to verify
cleanup and composition; the frozen exact8 display source is unchanged. No
production change, compiler/device/ADB job or new test is selected here.

## Final implementer validation before independent review

Revision 9 built successfully with debug app and instrumentation APKs, and lint
reported zero Error/Fatal issues. The unchanged production/JVM sources retain
459 passing JVM tests across 41 classes from the preserved build-3 XML; that
earlier build subsequently failed Android-test compilation and is not represented
as a successful whole build. Build-9 provides the final successful compilation.

The eight display checks passed on API36/x86_64/4 KiB pages with Android WebView
154.0.8037.106, including en/cs/es/ru at font scale 1.6 in landscape, explicit
Load/Cancel/Close, route status, passive observation, page errors and recreation.
Preserved XML is `.scratch/local-test-uhfLQmbU/preserved-device-results/`, SHA256
`62409f9c493f42465a47ab3fda5383450c13e1db41b880969669adb4c9bd6de1`.

The final nine-method preservation batch passed all nine, zero failures/errors/
skips, including the script-choice fixture's consent, inspector, POST and cleanup.
Preserved XML is `.scratch/local-test-msW9l8ak/preserved-device-results/`, SHA256
`a1af9d473295b39a829b8a5692ff9180caff2e34c195fe26b6b839902ce63f0a`.
The exact opt-in `P052PreservationSuite` is included in the review scope. The
runner exited zero and stopped its emulator; peak cgroup memory was 4,829,003,776
bytes, memory/pid limit events were zero, and socket throttling counted 716.
Inherited cleanup does not prove natural retirement of every descendant.

Root inspected the complete fixture correction and one-line cleanup-thread fix,
verified the final source pins, and preserved earlier failed results. Production
source is unchanged since the passing display batch. The independent review is
pending. These results do not establish native Tor circuit privacy, real VPN
coverage, DNS/WebRTC leak testing, installed TalkBack speech, all Android versions
or future I2P integration. No active test or I2P approval is inferred.

## Selected independent-review correction (revision 10)

Fresh independent review returned REWORK for two app-owned display paths. R1:
the retained delivery currentness check followed by `page.request` could race
Cancel or a newer Load; `request` installs ownership, so a stale worker could
restore Loading after reset. R2: a reserved-target revisit correctly refuses
without refetch, but its early synthetic 502 lacked owned failure attribution,
allowing provider HTTP feedback to mislabel an app refusal as a site response.
The existing route/transport/refetch refusal is preserved.

Use a synchronized token-preserving retained-response transition: unlike initial
request admission it requires already-owned matching page identity, and updates
address plus response together. Reset/prepare/new token then reject old delivery
without requiring a new synchronization framework or blocking the UI behind body
processing. An admission-lock-only fix was considered; the model-level operation
also makes the crucial no-ownership-creation invariant directly testable. Record
reserved-target refusal under existing navigation admission using the existing
current cookie token and matching page address, without beginning a navigation,
workload or request. Unmatched/obsolete refusals cannot install page ownership.
Owned refusal keeps its localized reason through synthetic provider 502/finish.

Ordered work: preserve reviewed source; add these narrow operations and wire the
two paths; add deterministic JVM Cancel/new-Load interleavings and refusal tests;
add controlled device retained-destination/self-revisit plus delayed-finish/no
refetch assertions; freeze exact delta
and identities for root assembly/JVM/lint/device execution and independent re-review.
No route, consent, interception, automatic replay or provider-identity contract is
changed. Device work reuses the owned client/coordinator and bounded Activity helper.
Existing display8 and preservation9 evidence remains scoped to its original source
and scenarios; new source is not runtime evidence.

Historical native lookup: PublicOnionNativeTest captured source c195460a matches
its actual API36 passing method/XML (64dbd245). It observes actual viewer destruction
and a later authenticated DEL_ONION with the same service/control identity, with
an additional observer binding and manual cohort owner during closure. This
predates B13 and does not activate the new Close viewer control. The required
current Close action native-service identity check remains missing and is selected
separately by root; READY or fixture/screen closure is not substituted for it.

Revision10 correction check: production changes only the retained page transition
and the early reserved-target display attribution. Existing eligibility checks,
transport/body transfer, registry rejection, consent and initial admission stay
intact. JVM adds three methods (two deterministic worker interleavings plus
matching/stale refusal). The real TLS device regression is
`RedirectIdentityTest.reservedSelfRevisitKeepsOwnedRefusalWithoutSyntheticHttpOrRefetch`:
exact original/final GETs, successful retained render, actual same-URL DOM link,
localized refusal, no synthetic502 through explicit provider-finish/Details refresh
and a750ms observed window, zero refetch, then one separately authorized Load.
Its existing fixture and all prior method predicates are unchanged. R1's precise
post-guard concurrency window is tested at the pure atomic transition, not claimed
as a reproduced provider/worker device race; no production test barrier is added.
Root selects the new exact method plus unchanged relevant display/preservation
checks, JVM page tests, Android assembly and lint. No compiler/tests/device/ADB or
network execution occurred in this source-only correction.

## Independent review round 1 and correction validation

Fresh `/root/p052_independent_review`, actual gpt-6-astra/high with no inherited
context, returned REWORK on the frozen 20-file delta d1090dea. Report SHA256
`883e53d8adafe9ad8f2a5094f7a9807439e63713bc3b864f5ea16e4ddd7dc461`
records R1 stale retained outcome, R2 synthetic refusal attribution, and missing
new-Close native lifetime evidence. No opaque run ID was exposed by the tool.
Root read the complete report and selected revision10's narrow corrections.

Actual corrected build and focused device run at `.scratch/local-test-16qISwTX`
passed 462 JVM tests across 41 classes, debug/test assembly, lint with zero
Error/Fatal issues, and all five existing/current RedirectIdentityTest methods.
The class includes the new no-refetch/localized-refusal regression and existing
final-identity, form POST302/303, scripts-off and unsupported-redirect checks.
XML SHA256 is `0b780ccca521d899a8374a70f26a2b86cfcc6a046e13a1d2efeaeeac1b55a96f`.
The owned API36/x86_64/4KiB/WebView154.0.8037.106 emulator stopped; runner exited0,
peak4,906,721,280 bytes, memory/pid limit events0. Earlier eight display and nine
preservation passes remain evidence for their recorded unchanged scenarios.

The selected missing native check minimally extends existing PublicOnionNativeTest
with the new localized Close viewer action after rendering its owned onion page.
It removes the extra test ServiceConnection before Close, observes exact Activity/
WebView destruction and viewer-lease/member retirement, and positively queries the
same authenticated native control connection and running own service afterward.
The production application-context binding must remain the exact observed owner.
Its compatible manual proxy member holds no service binding; full cohort cleanup
remains separate. This extends the established native fixture rather than creating
a second startup framework. Current controller readiness or a retained Java
reference alone cannot satisfy the check. Source is prepared separately; actual
compiler/runtime evidence and re-review remain required. No broader native privacy
claim, new public website, endpoint choice or SPEC change follows.

## Final marked-refusal attribution correction

Root's implementer correction check found that revision10's refusal helper could
assign a delayed marked carrier to a newer same-address page: the rejected marker
no longer has a retained token, but the helper sampled the current page token.
An unmarked REJECT decision could also be overtaken by an explicit Load before
attribution. Select only unmarked reserved revisits for owned attribution and
recheck the decision epoch under existing navigation admission. Marked rejected
carriers cannot establish current-page error ownership. Request admission,
refusal response, no-refetch behavior and route controls stay intact. This fixes
app-owned attribution; credential-less provider same-URL ambiguity remains.

The staged regression uses the actual inspector callback with a delayed old
marker after a fresh same-URL Load, then separately delivers an actual unmarked
REJECT decision whose epoch another explicit Load invalidated. Both must preserve
the new Loaded model and zero extra requests through delayed finish/Details
observations. Existing genuine self-revisit refusal coverage remains required.
Root inspected the full two-file delta and registry epoch authority before
publication. New device method and the applicable redirect class will run under
the same resource guard; previous results are retained.

Native attempt2 reached real Tor READY but failed before Close at owned onion
descriptor setup (XML983ee451). The first attempt's missing baseline argument
was corrected, with its failed evidence retained. The site-delivery dependency
is unrelated to service lifetime; a separate actual ready-route/pending-debugger
Close check is being prepared, retaining the original HTTP/TLS method and its
failed result. No new native lifetime success is claimed yet.

### Final refusal correction runtime results

The exact stale-marker/overtaken-decision method passed on the owned API36 /
x86_64 / 4KiB / WebView154.0.8037.106 cell at `.scratch/local-test-tX0DUxOY`.
XML SHA256 `d9b6a195a884d63a9f9100a79412ca1bdd90308b35d260994d32de103c67d49a`;
one method, zero failures/errors/skips, runner exit0 and emulator stopped.
The complete five-method RedirectIdentityTest then passed against final production
WebActivity f365d594 at `.scratch/local-test-7VQ5YSBl`, XML SHA256
`94fbb685e12fb088ae2f824df3477272c2c6f97153fb3513c937eaaa9249c58c`.
The latter build also preserved 462 JVM tests across41classes, zero failures/errors/
skips, successful app/test assembly and zero lint Error/Fatal findings.
Both runs retained memory/CPU/PID guards with zero limit events. The first sandbox
launch of the latter runner could not access KVM/ADB and exited before a device
run; host execution succeeded without changing the runner or its guards.
Native Close verification and independent re-review remain outstanding.

## Review round 2 and bounded correction plan

Same independent Astra/high reviewer returned REWORK, report SHA256
`6ca090b8ce1d5fbdfc78b4622137500c7616bfbe7186ac0e013fa9d8e188130f`.
R1 is resolved. R2's same-address case is resolved, but A→B retained followed by
ordinary C then C→B leaves the display owning C. Reserved-target admission skips
preparation, and both owned refusal and provider callback address guards reject B.
Root read the complete report and confirmed reserved-set persistence and this path.

Selected correction: represent a current unmarked reserved navigation as an owned
display-only refusal, retaining current token, renderer and handoff epoch checks.
Do not grant fetch/work/route authority or allow marked/overtaken work to adopt the
new display. Existing same-address refusal semantics stay. A refusal observation
must not inherit the former page's response/HTTP/finish state or be rewritten by
late same-token response/retained work. Keep any additional state local to the
page display, reset on explicit preparation/new navigation. Removing all address
checks or changing handoff admission would broaden authority and is not selected.
Meaningful checks: pure token and late-outcome regressions; real owned A→B→C→B
link sequence, failed localized compact state, no synthetic HTTP502 or extra B
request, delayed finish/Details; retain existing stale-marker and epoch tests.
Root owns publication/build/device work after reading the finite source delta.

The separate native paused test compiled but failed before Close at its broad
paused-viewer-preferences phase (XMLbacf021e). Source diagnosis found the test's
confirmation equality excludes the currently displayed localized privacy paragraph.
Correct the exact full expected message, retain its assertions and add fixed phase
labels for launch/confirmation; do not weaken to substring matching. Preserve the
failed result. Actual Close/service lifetime is still unproved. This is the second
substantive REWORK; a third consecutive rework requires reassessment before patches.

### Native Close requirement: actual pass

After the exact confirmation expectation correction, the dedicated real-native
method passed at `.scratch/local-test-Gu1fWPzj`: one test, zero failures/errors/skips,
XML `46012e8bb6ae753b7b58518733239a2cddeba875fcdd951298e5dc8c1799df2c`.
The receipt verifies actual ready native Tor/current viewer lease, first unsent
request with no HTTP Call, zero origin requests, actual Close control, canceled
paused work, observed WebView destruction and viewer-member removal, then the same
production binding/native service PID and authenticated control response after the
extra test binding was removed. The owned emulator stopped and runner exited0;
peak4,983,005,184 bytes, memory/PID limit events0. APKs, source identities,462JVM,
assembly/lint and raw result are preserved. This establishes the scoped new-Close
service-lifetime requirement, not onion delivery or DNS/WebRTC containment.
Prior failed attempts remain failures. Cross-address refusal correction and final
independent re-review remain required before ticket acceptance.

## Completion — 2026-10-11

Locally integrated and independently APPROVED for the bounded Direct/Tor display;
production I2P and active DNS/WebRTC testing remain separate unaccepted gates.
Root read the complete final review. Reviewer `/root/p052_independent_review` used
gpt-6-astra/high, initial fresh context; no opaque run ID was exposed. Final report
SHA256 `db7e956ff4a5d5a41069cf51d76334752a5ccf25048033844355e5e004796794`
records R1/R2 resolved and no required missing check. Approved22file manifest
`e3edf24c8cf3cd6fa27ec99326e00309730bd32863cdf9beb61218a358ff7a5c`,
full bounded diff `7bb59ffb31e095cee8415bfe92f519f93453a2053db1dc91e86504d304b40ebc`.
Final evidence:464JVM/41classes, assembly and lint0Error/Fatal; six redirect tests
including real cross-address refusal (XML4c235e4f), exact stale-marker/overtaken
regression (XML5a67158f), and real-native Close/service-lifetime pass (XML46012e8b).
The final two device runs share the same app/test APKs. Prior eight display and
nine preservation checks retain their documented applicable scope. Commands:
`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`;
resource-aware device runs selected `RedirectIdentityTest` plus the exact stale
method and isolated native Close method recorded above. API36/x86_64/4KiB and
WebView154.0.8037.106; all selected terminal runs passed and owned emulators stopped.

The native pass predates only the final refusal-observation correction, which
does not enter its paused-request Close/service path; review explicitly checked
this applicability. No all-device, installed TalkBack speech, VPN traffic coverage
or leak-containment claim follows. Uncredentialed same-URL provider callback
ambiguity remains. Earlier failures and two REWORK reports remain preserved.
Only administrative completion/index metadata changes follow the reviewed source;
no executable changes, signing, publication or Git staging/commit were performed.
