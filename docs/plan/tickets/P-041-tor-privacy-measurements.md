---
id: P-041
title: Measure bounded native Tor traffic and remaining privacy observation limits
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-3-viewer-controls]
---

# P-041: Tor privacy measurements

## Problem and evidence

The user selected a privacy measurement phase before performance/design work.
P-007 observed native WebSocket/worker TCP attempts but fixture TLS failed: an
attempt is not an established exchange. P-028 installed the production native
SOCKS lease and page-level WebRTC removal; its local coverage showed routed TCP
attempts and no observed UDP in its bounded probes. Browser DNS, Safe Browsing,
successful worker fetches and established-connection lifecycle remain unverified.
These are questions to measure, not proof of a defect or permission to alter SPEC.

## Approach and boundaries

The adapter uses the selected OkHttp client while Chromium native TCP uses the
process-wide NativeFormProxyCoordinator lease. Activity pause suspends the lease
but does not destroy the WebView; workers/connections can outlive page actions.
TorController readiness and actual SOCKS availability are distinct: a test can
close the recording endpoint and mark readiness failed independently. Fixtures
must retain that distinction. A worker registration alone is not worker execution;
require a worker message after a successful fetch. A WebSocket open alone is not
an exchange; require a greeting/echo and observe the same connection across phases.

Use an opt-in debug-only loopback HTTP fixture overlay to overcome P-007's
native certificate rejection without replacing the production interceptor,
proxy lease, document-start control or controller gate. It permits cleartext only
for localhost/literal loopback and synthetic reserved-domain destinations. The
normal APK remains unchanged. This measures production routing with changed
fixture transport policy, not public HTTPS/TLS or native Tor circuit readiness.
Keep new files isolated under app/src/torPrivacy and a single opt-in init script;
do not edit existing TorCoverageTest or rebuild general test infrastructure.

Alternative exact-DER SSL exceptions already exist in native form tests, but
WebSocket/service-worker trust does not reliably share those exceptions. A real
public HTTPS/WSS service would require external hosting/trust and adds dependencies.
The selected local cleartext fixture is bounded and must be disclosed as such.

Emulator packet capture can observe external DNS/system packets without root.
It cannot capture guest loopback fixture traffic or attribute encrypted system
connections to this app or Safe Browsing. Combine named fixture socket counters
with whole-emulator capture; do not equate their scopes. Use fresh synthetic
reserved hostnames and explicit resolver/native-browser direct controls. If no
DNS positive packet is captured, mark browser-DNS classification unavailable.
Safe Browsing setting/getter and enabled/disabled observation windows are useful,
but absent traffic does not prove protection. Do not modify the system resolver,
install a VPN/CA, bind privileged host port 53 or invent UID attribution.

Risks: service-worker persistence across phases, proxy cleanup races, silently
weakened app builds, fixture thread/socket leaks and bogus absence conclusions.
Bound sockets/queues/timeouts; use unique origins and explicit unregister; record
native feature completion, phase start/end and actual elapsed windows. Restore
preferences/controller/clients, destroy viewers before fixture shutdown, and
require fixture health/cleanup. Normal builds must exclude the overlay/classes.

## Implementation and test plan

1. Add an isolated bounded two-channel HTTP/SOCKS/WebSocket/STUN fixture and
   opt-in instrumentation class. Use direct/recording-proxy positive controls.
2. Exercise direct and Tor-selected production viewers, explicit script consent,
   successful WebSocket greeting/echo, active service-worker fetch/message,
   dedicated worker and cross-origin frame fetch/message, and WebRTC STUN.
3. Keep a native WebSocket established across Activity pause/resume and SOCKS
   outage; record exchanges/failure, direct/proxy deltas and no automatic replay
   after Retry. Explicitly load a new page to establish the recovered phase.
4. Exercise fresh reserved hostnames through native WebSocket and the adapter;
   record SOCKS address identity and selected-client DNS callbacks. Add explicit
   system-resolver positive controls for packet capture classification.
5. Record Safe Browsing setting and bounded idle/enabled/disabled windows; report
   service attribution unavailable unless actual evidence supplies it.
6. Root serializes opt-in debug/test assembly, JVM/lint, exact focused device
   selection and emulator packet capture with the existing guarded runner.
   Brief implementer correction then fresh Astra/high independent review.

## Acceptance

- [x] Exact source/build/provider/API/settings and actual phase windows recorded.
- [x] Successful direct positive controls distinguish attempts, established
  exchanges, worker execution and cross-origin activity; failed capabilities
  are recorded explicitly rather than called blocked or private.
- [x] Tor ready/unavailable/recovered and pause/resume observations include
  established native connections, actual SOCKS failure and explicit recovery.
- [x] Hostname/DNS and Safe Browsing results distinguish client evidence,
  whole-emulator capture, unattributed system traffic and unavailable cells.
- [x] No production behavior/SPEC/signing changes; opt-in fixture policy and
  normal APK exclusion are verified. Preferences/socket/process cleanup retained.
- [ ] A bounded outcome matrix, meaningful checks and independent review are
  recorded without universal anonymity or physical-device claims.

## Verification

Root owns resource-heavy commands and exact test selection. Historical P-007 and
P-028 records are not results for this implementation. A new standalone JDK 25
check of HttpPrivacyFixture passed direct/proxied WebSocket 101/greeting/echo,
server phase delivery, hard proxy socket outage, new SOCKS refusal, recovery HTTP,
health counters and owned cleanup. The initial sandbox denied opening loopback
sockets; the same check passed under the authorized ephemeral-localhost exception.
This is fixture validation, not Android/WebView runtime evidence. Exact source
freeze and raw check source remain in ignored local evidence.

Opt-in build/device commands use the same
`--init-script scripts/test-tor-privacy.init.gradle`, plus the exact class
`crypto.crab.app.purl.tor.TorPrivacyMeasurementTest` and
`-Pandroid.testInstrumentationRunnerArguments.purlPrivacyProbe=true`. Required
methods are investigateNativeExchangesAndLifecycle, investigateHostnamesAndResolver
and investigateSafeBrowsingObservationWindows. The temporary runner records
emulator packet capture and restores its explicit portrait/font profile. Require
three fresh selected outcomes, no skips/errors, debug/test assembly, JVM checks,
lint and ordinary APK optional-policy/class exclusion after measurements.

Brief implementer correction before device execution: narrowed adapter admission
to exact fixture destination port AND allowed host, added runtime overlay presence
and outside-domain denial assertions, separated actual proxy outage from readiness,
allowed a bounded 60-second established-socket idle (not a test UI deadline), and
made preference restoration independent of fixture cleanup failure. Canonical
runner and every existing application/test file remain unchanged.

## Review and completion

Current measurements are complete. The first independent Astra/high review
required the rejected-preflight cleanup correction. That correction now passed
focused verification; independent re-review is pending before integration.
Native WebSocket/service-worker/frame exchanges passed the
controlled route/outage checks. Actual Netsim radio capture positively found
manual DNS-prefetch leakage in Tor-ready/outage states; static scripts-off and
both off-header hint controls also leaked. Production known-threat Direct and
real-native Tor on/off callbacks worked with stable observers and fresh main GETs;
lookup-service traffic attribution remains unverified. No product/SPEC change.

Final network-measurement source was
`52375af70499a3ae2650923b0c87e7b22d85aa6baac07c211cb98d0b61ae267e`.
The clean ordinary exclusion build was source
`07fdc455069fda20ec7b18a3b0f86736da1d917bcfdaab7f15429eab940d5386`,
before later corrections confined to excluded optional sources (reflection,
setup/cleanup and the added preflight regression). No exact-current ordinary
rebuild is claimed; the opt-in source-set boundary is unchanged.
The [verification record](../../verification/P-041-tor-privacy-measurements.md)
leads with current outcomes and separates immutable generations, failures,
resources, packaging checks, observation scopes and retained limitations.

### Historical first native-exchange generation

The initial successful run selected exactly three fresh methods: all passed, 239 JVM
tests passed, debug/test assembly passed and lint had zero errors/263 warnings.
Native WebSocket greeting/echo, active service-worker fetch/message, dedicated
worker and cross-origin frame exchanges completed on both routes. The dedicated
worker's HTTP went through the adapter; service-worker fetch and WebSockets did
not. Tor page/frame RTC was absent while the direct page produced actual STUN.
Pause retained the server-side Tor socket without browser acknowledgments; outage
really closed it and refused both new WS and active SW fetch. Retry alone produced
no fixture requests during 1522 ms; separate explicit Load authorized a fresh
successful proxied WS. These are bounded local HTTP/WS observations, not TLS or
native circuit verification.

DNS classification was unavailable in this first generation: the explicit resolver control returned
unresolved but no synthetic query appeared in PCAP; all four observed DNS packets
were unrelated. Capture and guest clocks differ by about one hour without
calibration, preventing phase correlation. Native hostname WS did positively
reach SOCKS domain-address delivery with zero selected-client DNS callbacks.
Safe Browsing settings matched all four combinations, but neither a positive
public threat check nor system-service attribution was available. These cells
are retained limits, not privacy passes or instructions to expand infrastructure.

Clean no-init ordinary debug/test/unsigned-release assembly and all-DEX/ZIP/binary-
manifest inspection passed: no P-041 class definitions or fixture policy appeared
in any ordinary artifact. Production source/SPEC and canonical runner are
unchanged. The optional-source SHA-256 remained
`1b0c60becd6071b84106b82ceaa0bfa0c318b4456764fc558551dbde20d66935`
across device and exclusion runs; catalog SHA-256 remained
`8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.

That first-generation brief correction check cross-read JavaScript callbacks, adapter counters,
fixture deltas, raw XML/receipt/profile/capture and exclusion reports. It removed
overclaims from the report: no browser acknowledgment during Tor pause/resume,
no captured synthetic DNS positive control, no calibrated packet phase mapping,
dedicated-worker success is an adapter path, and absence is not protection.
The source stayed frozen for that generation; later optional-probe corrections
and their separate checks are recorded below.

### Reassessment after user steering: external DNS and known threats

The user challenged ending the DNS/Safe Browsing cells at the first capability
limit. The initial DNS premise was wrong: RFC 6761 section 6.4 directs resolver
implementations to return immediate negative results for .invalid without a
DNS query. Its section 6.5 instead treats names under example.com as ordinary
DNS requests. Therefore retain .invalid as valid SOCKS domain-delivery evidence,
but replace its DNS positive control with unique example.com names. The first
results remain preserved and are not retroactively reclassified.

The initial Safe Browsing local idle window also was insufficient: Google
publishes harmless URLs intentionally listed as threats. A real known-threat
navigation, service initialization and a platform control can discriminate a
production interception issue from missing provider/service capability.
Chromium documents Google Play Services and Play Protect prerequisites; its
hard-coded chrome://safe-browsing/match?type=malware URL can independently prove
callback/UI handling without a real service lookup. That control cannot establish
network routing. Current V5 lookup uses a separate Google proxy, which must not
be confused with pURL's Tor SOCKS route.

Revised bounded plan, before further code:

1. Add a second isolated instrumentation class; retain the successful three-method
   native-exchange evidence without rerunning it. Use fresh generated example.com
   names for independent explicit resolver, native WSS, adapter HTTPS and optional
   DNS-prefetch invocations. Direct captures must positively expose named DNS
   before a Tor absence result can be classified. Chromium documents proxy-side
   DNS for SOCKS5 URL requests; speculation/other components are separate probes.
2. Extend only the recording fixture's exact approved-host set for generated
   names. WSS/HTTPS avoid enlarging cleartext exceptions. The plain local listener
   will reject TLS after SOCKS CONNECT; log that as destination/DNS routing rather
   than a successful encrypted exchange. Tor-ready and actual proxy-outage phases
   get different fresh names; no root resolver/VPN/Private DNS changes.
3. Root captures bounded host/guest clocks and generates a named calibration
   DNS packet, mapping PCAP to phases only if the positive packet and receipt
   support the offset. Keep unique names as the primary attribution independent
   of clocks; record encrypted resolver/UID limits if actual transport is opaque.
4. Add a non-exported debug-only plain WebView diagnostic Activity through the
   existing optional init/manifest. Initialize Safe Browsing and try the current
   official HTTPS malware test URL and hard-coded callback/UI control on/off.
   This platform diagnostic stays separate from production pURL measurements.
5. On the actual pURL viewer, preserve its interceptor while recording/delegating
   Safe Browsing callbacks, errors, page progress and selected setting. Use
   explicit Load after wrapping and initialization; exercise known-threat on/off.
   Attempt real-native Tor readiness before a Tor public-URL cell; synthetic local
   SOCKS cannot supply public Safe Browsing/Tor routing evidence. A bounded native
   failure remains an explicit unavailable cell. Never proceed through a threat.
6. Inventory service/Play Protect availability without changing user settings or
   installing GMS. Root queues only the new exact methods, with capture and fresh
   APK exclusion for the added diagnostic source. No production/SPEC change.

Root summarized and authorized this focused reassessment before coding. Added
only the isolated TorPrivacyDnsSafeBrowsingTest, the non-exported debug diagnostic
Activity and its opt-in manifest/Java source-set entry, plus the fixture's exact
bounded generated-host allowlist. Cleartext domain exceptions did not expand.
During the DNS/Safe Browsing extension, TorPrivacyMeasurementTest stayed
byte-identical to its successful initial run. The later independent-review
correction changes only its setup/preflight/cleanup; measurement bodies remain
byte-identical, as recorded below. New methods are investigateOrdinaryHostDnsWithPositiveCaptureControls and
investigateKnownThreatSafeBrowsingAndPlatformControls; gate is
purlPrivacyDnsSafeProbe=true. No old native-exchange suite rerun is planned.

Brief correction inspected production client overrides against the delegating
observer, real controller state/deadline, fresh Activity ownership for each
platform threat case, initialization callbacks and restore paths. The pure-Java
fixture regression passed again after the exact generated-host extension. XML
checks confirmed unchanged cleartext domains and non-exported diagnostic.
Android compilation/device evidence for these new methods remains pending.

The corrected two-method run passed compilation, 239 JVM tests, lint (zero errors/
266 warnings) and both fresh instrumented methods. Platform controls initialized
successfully with GMS enabled, official known-threat on hit=1/off=0, and the
hard-coded on/off callback control worked. Real native Tor reached READY in
7429 ms. However, every production observation had hit/finish=0 despite progress
100: source inspection found configureViewer resets the WebView client during
Load/Reload. This detached the test observer. Those four cells are inconclusive,
not evidence that the product works or fails. Retain the exact prior raw results.

A single bounded discriminator now activates the app's visible Advanced/Reload
control, reattaches the same delegating observer on the same main-thread turn,
records the reset/reattachment, and observes identity throughout. Actual exact-
URL main GET, commit/finish or threat callbacks must affirm the new navigation;
otherwise classification stops at observer/control unavailable. No new inspector
registration, production hook, TLS bypass or warning Proceed is introduced.
Bounded screenshot/accessibility text evidence captures the actual fixture UI;
performClick alone makes no touch/UX reachability claim. The recording fixture now
rejects TLS/non-HTTP input before path/HTTP counters; the host regression proved
this does not alter real HTTP/WS controls. Prior TLS-contaminated counter names
must be excluded from publication and cannot establish an HTTP exchange.

Packet capture also contradicted its premise: both captures contained the same
70-record Ethernet boot-pattern counts, absent synthetic DNS/public known-threat/
native Tor activity, with a clock offset unsupported by host/guest date receipts.
This is a capture-coverage failure, not a measured absence of DNS leakage. Root
verified the emulator's separate Netsim Wi-Fi capture option and will use an owned
per-job ANDROID_TMP with --pcap, without changing guest routing/Private DNS. Only
the corrected two methods rerun to pair actual positive DNS and threat controls
with the new capture; the original native-exchange suite remains untouched.

Primary references: [RFC 6761](https://www.rfc-editor.org/rfc/rfc6761.html),
[Chromium SOCKS5 behavior](https://chromium.googlesource.com/chromium/src/+/master/net/docs/proxy.md),
[Google safe testing links](https://testsafebrowsing.appspot.com/),
[WebView service/control prerequisites](https://chromium.googlesource.com/chromium/src.git/+/master/android_webview/browser/safe_browsing/README.md),
[Android initialization guidance](https://developer.android.com/develop/ui/views/layout/webapps/managing-webview).

The Netsim generation captured genuine Wi-Fi traffic and completed the DNS method;
the Safe Browsing method failed before production Reload. Source inspection gives
a concrete test cause: Advanced's listener belongs to R.id.advanced, while the
probe invoked its non-clickable advanced_label child. Correct that test target,
then wait at most three seconds for Reload's shown/enabled/nonzero visible bounds
through separate bounded main-thread observations. Capture the active UI before
asserting a preparation failure. Only after settled layout, perform Reload and
reattach the original delegating observer on the same main-thread turn. Preserve
the affirmative request/observer checks and visibility requirement; this test
activation still does not prove touch reachability. No product behavior changes.
The next focused run selects only the Safe Browsing method; the successful DNS
measurement and immutable Wi-Fi capture do not need repeating.

### Confirmed DNS-prefetch defect: containment options before product work

Actual radio traffic contains one A and one AAAA system-resolver question for
the uniquely named manual dns-prefetch link in Tor-ready and Tor-unavailable
states. Direct resolver/native/adapter/prefetch controls each produced the same
positive pair; Tor native/adapter names did not. The script created a link hint
after page commitment; the browser owns speculative resolution outside pURL's
OkHttp interceptor. A SOCKS URL route therefore does not contain that mechanism.
Existing document-start WebRTC removal and consent remain relevant but do not
establish speculation containment; scripts-off alone also cannot guarantee that
static resource hints or response Link headers will not resolve.

Options to investigate, without implementing or promising them:

1. Force X-DNS-Prefetch-Control: off on intercepted documents. This may address
   automatic hyperlink prediction, but Chromium's design document explicitly
   excludes manual prefetch from that policy. Header/meta alone cannot be accepted
   as a repair for this observed link-hint defect without an actual positive-
   control regression. Meta insertion can be too late for parser speculation.
2. Remove explicit hints from response Link headers/HTML and intercept dynamic
   link mutation before native processing. This changes delivered content,
   requires bounded parsing rather than regex, and may miss native/parser races,
   frames, header processing, workers or aliases. A MutationObserver runs after
   insertion and cannot by itself establish preventive ownership. Test evidence
   would need to discriminate each coverage cell and stop at gaps.
3. A supported native browser-engine network/speculation control could own the
   resolver before document processing. Current supported WebView proxy behavior
   demonstrably does not do so here; no hidden Chromium flags or undocumented
   reflective APIs should become the product guarantee. A renderer replacement
   is larger work and must preserve cleaning/viewer/debug/archive/body features.
4. An application VPN/firewall route could cover traffic below the WebView, but
   adds OS consent, routing, DNS, IPv4/IPv6, failure/recovery and resource ownership;
   interaction with another VPN and GMS external processes remains separate. This
   is a broad product/architecture decision, not measurement scaffolding.

SPEC B-2 explicitly excludes DNS resolution from the accepted engine TCP proxy
requirement. This is a measured privacy gap, not proof that its existing TCP
contract failed. A compatible targeted mitigation can be selected and implemented
without automatically changing SPEC. A new DNS-containment commitment, removal
of accepted JavaScript/native capabilities, or VPN/engine architecture decision
requires an exact product proposal and user approval. No such promise is made by
this investigation.

Recommended next discriminator is a small optional fixture matrix for supported
header/control behavior before selecting any content or engine repair. Include
scripts off/on, static/dynamic hints, preconnect, Link response headers, nested
cross-origin frames, page attempts to re-enable policy, ready/outage states,
positive Direct capture and exact fresh names. Keep static hints distinct from
the current script-enabled manual-link leak. Do not claim a complete DNS fix or
amend SPEC without user approval of the exact behavior/capability proposal.

Primary evidence: [Chromium DNS-prefetch control and manual-hint boundary](https://new.chromium.org/developers/design-documents/dns-prefetching/)
and [Chromium resolver-owned Link/header hint paths](https://chromium.googlesource.com/chromium/src/+/971494e1f9e95e3459babf789b8a8f6d21580de6%5E%21/).

First guarded optional build completed debug/test compilation and 239 JVM tests,
then stopped before emulator startup at lint: two NetworkSecurityConfig errors
required explicit includeSubdomains on localhost and 127.0.0.1. The correction
sets both attributes to false, preserving their previous exact-host defaults;
the synthetic purl.invalid subtree remains the sole subdomain exception. No lint
suppression or baseline change was made. Raw failed receipt remains preserved;
this run produced no Android privacy measurement. A new source freeze supersedes
the initial build identity for the next guarded run.

Root read and summarized this analysis before code on 2026-10-08. The opt-in
fixture overlay is authorized as measurement scaffolding. Only new isolated files
will be edited, after the frozen baseline session terminates. The canonical runner
and production source/SPEC remain unchanged. Root owns a temporary guarded runner
copy for packet capture and exact three-method selection. Historical raw records
P-009/probe-logcat and P-028/coverage-prod-3 confirm the fixture limitation:
WebSocket and worker API invocation occurred, TCP counters increased, but native
TLS/HTTP were zero and JavaScript reported errors; worker active=0. No successful
native worker or WebSocket claim can be extracted from those observations.

## Primary measurement references

- [Android emulator packet capture](https://developer.android.com/studio/run/emulator-commandline)
- [Android network security configuration](https://developer.android.com/privacy-and-security/security-config)
- [W3C secure contexts and localhost](https://www.w3.org/TR/secure-contexts/)
- [Android Safe Browsing controls](https://developer.android.com/develop/ui/views/layout/webapps/managing-webview)
- [Android worker controller](https://developer.android.com/reference/android/webkit/ServiceWorkerController)

### Bounded header hypothesis discriminator, before code

The corrected Safe Browsing single-method run passed with affirmative exact main
GET and stable observer in all four production cells: Direct/real-native Tor
on hits=1, off hits=0. Native READY took 5557 ms. The platform public on control
varied to zero after earlier positives; keep that limitation. No lookup-service
Tor attribution or complete protection follows. Screenshot metadata/nodes survived,
but PNG pull failed after target uninstall; no visual pixel claim is made.

Root authorized exactly six fresh-name hint cells: Direct dynamic/no-policy;
Direct static/scripts-off/no-policy; Tor dynamic/no-policy; Tor dynamic/header-off;
Tor static/scripts-off/no-policy; Tor static/scripts-off/header-off. Both hint
mechanisms have paired controls. No preconnect/worker/frame cross-product is added.
A fixed, validated per-document fixture response supplies header off before
parser processing; a bounded network interceptor records that the selected
production adapter received the exact header. Static phase boundaries begin
before launch; dynamic hints are added after fixture commitment. Wait two seconds
post-commit/invocation, record actual settings/controller/proxy receipt, restore
preferences/clients and assert owned fixture cleanup. Actual radio DNS positives
are required before classifying missing questions. A single off-cell leak rejects
header sufficiency; zero questions establishes only this bounded provider/path
observation, not global mitigation or a product selection. This adds one isolated
opt-in method and a six-entry fixture document map, no production/SPEC changes.

Brief correction for this discriminator passed: standalone fixture compilation
and local socket regression verified actual off-header/static-hint bytes, absent-
header/empty-dynamic controls, rejection of unapproved/duplicate documents and
six-entry bound, alongside existing HTTP/WS/SOCKS/outage/TLS classification.
The method requires actual production-adapter header receipt and selected script
settings before classification. The original native probe file was unchanged
at that header-discriminator checkpoint; the later setup/cleanup correction is
recorded separately below.
At this preparation point no Android compilation/device result was available
for the new method. Current
[Blink hint implementation](https://chromium.googlesource.com/chromium/src/+/refs/heads/main/third_party/blink/renderer/core/loader/preload_helper.cc)
checks its engine DNS-prefetch setting for manual hint processing; the header
hypothesis remains a measurement question, not a selected remedy.

The first six-cell header run stopped before any fixture measurement: the new
method's reflective directClient name did not exist. The established adjacent
method and TorUtils both use httpClientNoTor; that single typo was corrected.
All reflective names and app resource IDs were checked against current source
and XML. Raw P-041-dns-header-1 preserves fresh exact1 failure, source
07fdc455069fda20ec7b18a3b0f86736da1d917bcfdaab7f15429eab940d5386,
239 passing JVM tests and lint zero errors/266 warnings. No header effectiveness
outcome follows from that run; production behavior/SPEC remain untouched.

### Final measurement outcome and implementer correction

Corrected header run passed exact fresh1/239 JVM/debug-test assembly/lint zero
errors (266 warnings), immutable source52375af70499a3ae2650923b0c87e7b22d85aa6baac07c211cb98d0b61ae267e.
Actual radio capture showed A1/AAAA1 in all six paired cells, including Tor dynamic
header off and Tor static/scripts-off header off. Actual adapter header receipt,
script settings and proxied document traffic distinguish that leak from a missing
policy/route control. This disproves header sufficiency and scripts-off static-
hint containment on the measured provider; no additional fixture/lab scope is
needed. Future preventive native-control/architecture work requires selection
and exact product decisions where applicable, not a silent stronger privacy claim.

The final report leads with current outcomes and retains failed premises/typos,
all source/capture generations, functional SB versus unattributed lookup route,
missing screenshot pixels and packaging exclusions. Brief correction checked
meaningful positive/negative controls against actual raw observations and normal
build boundaries. Implementation and required measurement checks are ready;
independent fresh-context Astra/high review and local integration remain pending.

### Independent-review rework: rejected preflight preference ownership

Fresh Astra/high review identified a reachable test-scaffolding mutation: @Before
assigned context, then ran fallible overlay assertions before capturing preferences.
If preflight rejected an ordinary target, JUnit still ran @After; its context gate
restored uninitialized Java-default false values and disabled Tor, JavaScript and
Safe Browsing. This is a P041 setup/cleanup defect, not production behavior or a
new privacy observation. Full review identity/findings will be recorded from the
reviewer's actual report; the first substantive outcome requires rework.

Before correction: move all three preference reads immediately after context
acquisition and before fallible preflight. Mark snapshot-ready only when all reads
completed; restore only that owned completed snapshot. Keep preflight assertions
unchanged in an extracted protected test-only method. The flag also avoids writing
partially read preferences if a getter itself fails. A context-only cleanup gate
is insufficient because obtaining context does not own a preference snapshot.
Skipping cleanup entirely for setup failure would instead break failures after
setup mutations; retain the same @After ownership/cleanup paths.

Meaningful test: one new isolated opt-in method seeds all three settings true,
then invokes a rejecting subclass through an exact JUnitCore Request. Inherited
@Before must reach the context/preflight path; real @After must execute, while
the fixture test body must never run. Assert the intentional single failure,
after invocation count and preservation of all three nondefault values. Finally
restore the outer test's prior preferences. Reject before constructing local
fixture/controller/clients, so this regression requires no browser or network
measurement. The pre-correction ordering would restore false and fail the check.

Root retains the active P044 aggregate-source freeze; no executable edits will
be made until its terminal notice. After the source window opens, make only this
setup/cleanup refactor and regression, brief correction, focused build/lint/device
check and fresh re-review. Preserve every measured outcome and immutable source
generation; do not rerun the native/known-threat/header suites or broaden privacy
scope for this rejection-path repair. No production/SPEC changes.

Actual independent review recorded: reviewer /root/privacy_measurement_review,
fresh-context gpt-6-astra at high effort, verdict REWORK (first substantive round).
Reviewed base a3937cf3c6d29864ab997d1eff4e31ba1604cde1; final full-patch SHA-256
c1a6f13d3956234a888a7369e6f93c60e4637cc3ebfcadb22672671518dd0c10.
The preserved actual report is .scratch/P-041-review-1/actual-verdict.md. P2 finding:
rejected fixture-policy preflight at TorPrivacyMeasurementTest:66–75 reaches
@After:373–376 with uninitialized false values. The reviewer independently
validated measurement/exclusion evidence and requested only this correction,
focused preservation regression, optional-source compilation and re-review.
Disposition before code: accepted; correction and evidence pending, no approval.

Chosen correction implemented after root opened the source window: completed
preference snapshot precedes policy preflight, @After restores only the captured
snapshot, and all three wrong-APK/policy assertions remain intact. New optional
TorPrivacyPreflightTest#rejectedPreflightPreservesEnabledPreferences uses an exact
nested JUnit method request, asserts the intentional setup failure, actual @After
execution, absent body execution and all three enabled values. Its own finally
restores the original settings. Brief source check confirmed transport helpers
and original measurement bodies are byte-identical to the reviewed snapshot;
only setup/preflight/cleanup ownership changed. Android compilation/device proof
and independent re-review remain pending.

### R1 correction verification and re-review readiness

P-041-preflight-1 passed the exact new isolated method
TorPrivacyPreflightTest#rejectedPreflightPreservesEnabledPreferences, no skips or
failures, fresh XML timestamp 2026-10-08T14:42:25. It exercised real inherited
JUnit @Before and @After after intentional preflight rejection, asserted body=0/
after=1 and preserved Tor/JavaScript/Safe Browsing=true, then restored outer
preferences. Debug/test assembly, 239 JVM tests and lint zero errors/266 warnings
passed. Root runner started 14:41:11.105 and finished 14:42:31.768 UTC, UID 1000,
source cb5f152059de710b05ef5e2c9d8b0f5addb5417705bef80c9f87236c955be041
and catalog 8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466
unchanged. This aggregate includes frozen P044 optional sources; reviewed P041
file identities are separately recorded, not conflated with the snapshot aggregate.

Cleanup verification confirmed the owned emulator PID absent, display/font restore
byte-identical to pre-run receipt, final power auto. Peak memory 4,385,865,728 bytes;
high/max/OOM=0, minimum host available 5737 MiB. No native/SB/header matrix rerun,
new privacy claim, production/SPEC change or heavy check was performed by the
implementer. Brief since-R1 correction check matched actual fresh XML and
cleanup receipts, preserved policy assertions and confirmed original measurement
bodies/transport helpers unchanged while overall native-probe hash changed.
R1 finding is corrected and focused verification passed; approval awaits fresh
Astra/high re-review and integration remains pending.

### Final independent review and local integration

Fresh-context reviewer /root/privacy_measurement_review_r2, actual model
gpt-6-astra at high effort, returned **APPROVE** against base
a3937cf3c6d29864ab997d1eff4e31ba1604cde1, full-patch SHA-256
2c074133e401287d4e05019597614b3bbeabec7385481fd702ba6ebfda00bf58.
All 12 files and 400 snapshot entries were independently verified; R1 P2 is
closed by the actual JUnit device regression. No required check remains missing
for this bounded investigation. The reviewer parsed retained passing JVM reports;
the correction-run JVM task was UP-TO-DATE, not freshly re-executed. Actual report
is retained in ignored P-041-review-2/actual-verdict.md.

The reviewed result is locally integrated on the project integration branch;
post-review edits only record this verdict and completion. Production/SPEC,
distribution signing and publication are unchanged. Approval validates the
measurements and test ownership, **not DNS containment or Safe Browsing lookup
routing**. The direct DNS-prefetch defect remains a selected follow-up discussion.
