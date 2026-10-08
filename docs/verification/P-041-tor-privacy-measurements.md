# P-041 Tor privacy measurement record

Status: reviewed and locally integrated native exchanges, corrected DNS and functional Safe Browsing measurements
complete, including the header-policy discriminator. First review required a
preflight cleanup correction. Focused verification passed; re-review pending.
Recorded 2026-10-08. This extends P-007/P-028 with successful local native exchanges.
The measured native WebSocket, service-worker and cross-origin-frame paths used the
selected SOCKS route. Explicit DNS-prefetch leaked directly with Tor selected,
including unavailable-Tor state. Safe Browsing routing remains unverified.
No universal anonymity, public HTTPS trust, all-process or physical-device claim.

## Current measured outcome matrix

| Path | Current bounded outcome | Practical limit |
| --- | --- | --- |
| Native WebSocket / active service-worker fetch | Successful actual exchanges through selected SOCKS; outage refused without direct destination traffic | Local cleartext fixture, controlled readiness; not public TLS/all-engine coverage |
| Dedicated worker / cross-origin frame | Successful messages and fetch/WS controls; identified adapter/native paths | Only measured mechanisms/origins |
| WebRTC | Direct offer/STUN positive; Tor page API removed and no fixture UDP | Page-level removal, not every possible technique |
| Native URL / adapter DNS | Direct DNS positives; Tor SOCKS domain destination; exact Tor names absent from captured plaintext DNS | Failed TLS intentionally; encrypted/TCP/all-process DNS not measured |
| Manual DNS-prefetch | **Direct DNS leaked with Tor-ready/outage; static hints also leaked with scripts off; off-header did not contain either hint** | Fresh-name A+AAAA positives in radio capture; repair not selected |
| Safe Browsing functionality | Production official threat on hits1 / off hits0, both Direct and real-native Tor | Provider/URL observations; platform control varied across runs |
| Safe Browsing lookup route | **Unattributed** | Callback capability does not prove Google/GMS traffic uses pURL Tor |

## Environment and measurement scope

Android API 36, x86_64 emulator; Google WebView 153.0.8010.36. The actual test
window was 720x1600 at density 280 (411x914 dp), portrait, font scale 1.0.
The prior 1600x720 override/font 2.0 was restored afterwards. Gradle 9.8.0,
AGP 9.4.1 and JDK 25; host GLES selected Intel/Mesa Iris Xe, Vulkan disabled.

The opt-in debug APK permits cleartext only for localhost, 127.0.0.1 and the
synthetic purl.invalid subtree; other hosts retain denial. This removes the old
fixture's native TLS obstacle without replacing production Java interception,
proxy leasing, document-start controls or request gating. In the initial native-exchange suite all destinations are
local; a recording SOCKS fixture maps approved names to its separate local listener.
Controller readiness is controlled, not a real Tor circuit or relay observation.
Results establish local HTTP/WS routing with that disclosed fixture policy;
public HTTPS/WSS, native circuit recovery and arbitrary domains remain separate.

A successful server body/message or WebSocket echo establishes delivery. A
registration, error callback, failed connect or absence of packets does not.
The observation windows below include the actual asynchronous callback wait and
an additional 700 ms; they are bounded, not indefinite guarantees.

## Successful positive controls and routing

| Path | Direct browser control | Tor-selected production viewer | Actual window |
| --- | --- | --- | --- |
| Native WebSocket | HTTP 101, hello, browser ack and echo; server ack=1 | Same successful exchange, SOCKS=1/proxied connection=1, direct delta=0 | 805 / 803 ms |
| Dedicated worker | Worker fetch returned exact synthetic body and message | Same successful worker result; two proxied HTTP requests, direct delta=0 | 805 / 803 ms |
| Active service worker | Secure context, active=1, server fetch and message ok=1 | Same activation, successful native fetch/message; two SOCKS/proxied requests, direct delta=0 | 754 / 832 ms |
| Cross-origin frame | Frame script and native WebSocket ack/echo reached parent; RTC available | Frame script and native WebSocket succeeded through SOCKS; frame RTC unavailable; direct delta=0 | 817 / 848 ms |
| WebRTC/STUN | RTC offer succeeded and one actual valid STUN request reached collector | Page RTC API absent; no STUN/UDP fixture delta in this invocation | 925 / 702 ms |
| Native hostname WebSocket | Fresh reserved name produced browser error, no fixture connection | Fresh reserved name reached SOCKS domain-address path and successful hello/ack/echo | 804 / 804 ms |

Dedicated-worker script/fetch and frame HTML appear in the application's adapter
counters. They demonstrate those worker/frame actions but are not new independent
native bypass paths. Service-worker script/fetch and all WebSocket exchanges do
not appear in adapter counters: those native exchanges are the new successful
coverage evidence. Frame origin differs by localhost versus literal loopback;
this is not coverage of every arbitrary public cross-origin or worker mechanism.
The collector itself also passed an explicit STUN request/reply control, separate
from the browser's direct positive control. Adapter direct/proxied HTTP and domain
SOCKS body controls passed in each isolated method. No capability was censored for
these successful native exchanges; service worker supported=1 and active=1.

## Established connection, pause, hard outage and recovery

Before pause, an already-established socket acknowledged a fixture phase message
on both routes. During a 1532 ms direct pause and 1501 ms resume window, the same
server-side socket remained open and acknowledged both phase messages. During
1519 ms Tor pause and 1501 ms resume windows, the server-side proxied socket
remained open, and its writes succeeded, but no browser acknowledgment arrived.
That establishes retained server-side connection ownership, not browser receipt
or active page code while paused. Resume produced no new page/fixture connection
in that bounded window; no automatic navigation was requested by the probe.

Hard outage separately closed accepted/proxied/relay sockets and refused future
SOCKS requests, then marked the controlled readiness backend FAILED. The existing
proxied WebSocket closed. A new WebSocket and an already-active service-worker
fetch each reached the SOCKS refusal, reported an error and delivered no HTTP
request to the direct or proxied destination. The whole outage observation lasted
2112 ms; the two invocations each lasted 803/804 ms. This is actual controlled
transport refusal, not simply a mocked readiness failure.

Restoring fixture availability and explicit controller Retry produced no fixture
traffic over 1522 ms. The separate app Load action then loaded a new document;
a new native WebSocket exchange succeeded through SOCKS in 803 ms. These results
do not reproduce every OS link loss, persistent worker or native Tor circuit outage.

## Retained partial generations and corrected premises

| Generation | Immutable evidence and observed limitation |
| --- | --- |
| Initial native suite | Source `1b0c60becd6071b84106b82ceaa0bfa0c318b4456764fc558551dbde20d66935`; successful exchanges above; .invalid resolver control failed in 8 ms and Ethernet capture had no synthetic positive. Idle-only Safe Browsing windows verified settings, not threat handling. |
| First ordinary exclusion | Same source; clean ordinary debug/test/unsigned release excluded original P041 classes/overlay. This does not cover the subsequently added diagnostic. |
| Corrected DNS/SB first run | Source `4d282f5a59b58aae1cbc213ae1ec08b0be7b18aeba3c8dbcf3281d1a3b7ed65e`; exact2 PASS, 239 JVM, lint 0 errors/266 warnings. Platform public on/off hits1/0 and hardcoded2/0; native Tor READY7429ms. Production wrapper detached during configureViewer; all four hit/finish0 cells were inconclusive. |
| Netsim DNS/SB second run | Source `dae85e98b922f2ed68e1803c47f42c14b4fbc2189bcaae912ee2fe4e6f618548`; exact2, DNS passed, SB failed before Reload due to wrong Advanced label target. Actual radio capture establishes the leak below. |
| SB affirmative follow-up | Source `9f1c77871b4ab26024d26cdf581b28fe7abe3e38bfcd701d60d65e391a3f61aa`; exact1 PASS, functional production Direct/real-Tor on/off controls below. |
| Header first run | Source `07fdc455069fda20ec7b18a3b0f86736da1d917bcfdaab7f15429eab940d5386`; exact1 failed before measurement due to a non-existent reflective field name. Corrected to the established httpClientNoTor name; no product change or header conclusion. |

RFC 6761's .invalid behavior invalidated the first DNS-positive premise; fresh
example.com names corrected it. Both Ethernet captures had the same 70-record
boot pattern, absent even demonstrated public SB/native Tor activity; their
uncalibrated timestamps could not support phase attribution or browser-wide
absence claims. Genuine Netsim Wi-Fi capture supersedes that capture premise.
TLS ClientHello input initially contaminated plain-fixture HTTP/path counters;
only TCP/domain counts are usable from that partial generation. A bounded guard
now rejects TLS before parsing, with the real HTTP/WS regression preserved.
Raw failures are retained separately, not overwritten by successful follow-ups.

## Actual Wi-Fi capture: DNS-prefetch leak

The immutable Netsim radio generation decoded as IEEE802_11_RADIO using tcpdump,
with an actual positive control for every Direct DNS path. Twelve fresh synthetic
UDP/53 questions were captured: one A and one AAAA for each of the following six
hosts; all were sent directly to the emulator system resolver, outside SOCKS.

| Fresh-name invocation | Direct A / AAAA | Tor-ready A / AAAA | Tor-unavailable A / AAAA |
| --- | --- | --- | --- |
| Explicit resolver calibration | 1 / 1 | — | — |
| Native WSS destination | 1 / 1 | 0 / 0 | 0 / 0 |
| Selected OkHttp HTTPS destination | 1 / 1 | 0 / 0 | 0 / 0 |
| Explicit link DNS-prefetch | 1 / 1 | **1 / 1** | **1 / 1** |

This is a positive DNS privacy failure for manual page DNS-prefetch, with the Tor
viewer route selected and held, both before and during an actual SOCKS outage.
The fresh name is unique to that invocation; unrelated relay/system traffic is
not used to attribute the leak. The Tor native WSS and adapter hosts instead
reached domain-address SOCKS, with zero plaintext DNS questions for those exact
names throughout this radio capture. TLS was deliberately rejected by the local
fixture; those cells prove domain routing, not successful WSS/HTTPS exchanges.
Native outage reached SOCKS refusal; adapter outage was rejected before transport.
This matrix does not cover every DNS mechanism, encrypted DNS, TCP DNS, all
providers, all processes or public native Tor anonymity.

Calibration emitted both questions during a 35 ms explicit resolver call. It
bounds guest wall time minus PCAP time to 349.86–382.71 ms for that call; coarse
host/guest date receipts support the same epoch. Fresh host identity is primary
phase attribution. Applying that interval globally leaves at most 4.1 ms boundary
uncertainty for the very short adapter control/outage start; it is not proof of
an exactly constant clock offset. The leak questions belong to the fresh named
prefetch phases; previous boot-only Ethernet captures cannot substitute for this
radio evidence or support earlier browser-wide absence claims.

Run P-041-dns-safebrowsing-2 preserved source
`dae85e98b922f2ed68e1803c47f42c14b4fbc2189bcaae912ee2fe4e6f618548`
and catalog `8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.
Supervisor ran 13:53:04.518–13:54:37.179 UTC, fresh two-method XML 13:54:30;
239 JVM tests passed, debug/test compiled, lint zero errors/266 warnings. DNS
method passed; Safe Browsing failed before production Reload because the test
clicked the Advanced label rather than its listener-owning parent. The four
plain platform controls still passed: hardcoded on/off hits 2/0, public known-
threat on/off hits 1/0; enabled GMS and initialization=1. No production Safe
Browsing result follows from this failed method. Prior snapshots and failure
receipt are retained. The next single-method run corrects that test target and
waits for settled visible Reload bounds, with a pre-failure snapshot.

Raw radio PCAP is 843,555 bytes, SHA-256
`4c79497701a3971cbc044b95b617fc35e494a50322959a972f27d802ae74a8b5`.
Runner SHA-256
`ecab77affdd69bc32ba31afbaecc34383592a61779c3194b8e1efc5b852915c2`.
The ignored generation includes the owned Netsim artifact ZIP, original radio
PCAP, offline synthetic-only counts/clock analysis, receipt and Logcat. Full radio
traffic remains ignored; committed evidence publishes only controlled synthetic
outcomes. No guest Wi-Fi, Private DNS, Play Protect or system proxy change was
introduced for capture. Privacy containment repair is separate selected work;
these measurements make no new product promise.

## Header-policy discriminator: rejected as sufficient containment

All six fresh-name cells emitted one A and one AAAA plaintext DNS question to the
system resolver in the genuine Wi-Fi capture. The selected production adapter
actually received the expected response policy, and actual script settings were
asserted. Tor document/favicons used SOCKS with direct destination HTTP/TCP delta
zero; the independent DNS hints escaped that route.

| Cell | Route | Hint | Actual JavaScript | Actual response policy | Direct DNS A / AAAA | Elapsed |
| --- | --- | --- | --- | --- | --- | --- |
| Positive dynamic | Direct | Dynamic link | On | Absent | 1 / 1 | 3449 ms |
| Positive static | Direct | Static markup | Off | Absent | 1 / 1 | 2374 ms |
| Dynamic control | Tor | Dynamic link | On | Absent | 1 / 1 | 2641 ms |
| Dynamic off-policy | Tor | Dynamic link | On | off | **1 / 1** | 2607 ms |
| Static control | Tor | Static markup | Off | Absent | 1 / 1 | 2221 ms |
| Static off-policy | Tor | Static markup | Off | off | **1 / 1** | 2256 ms |

Each boundary began before navigation; observation lasted 2000 ms after document
commitment/dynamic insertion. Fresh names establish exact invocation attribution.
These positive off-policy cells reject X-DNS-Prefetch-Control: off as sufficient
containment for manual link hints on this provider. Scripts off also failed to
contain static markup hints. This does not test automatic hyperlink prediction,
preconnect, headers containing Link hints, arbitrary frames, all providers or every
DNS mechanism. The chosen local HTTP fixture overlay and controlled Tor readiness
remain disclosed. No production mitigation, new spec guarantee or broad VPN/engine
work follows automatically; supported preventive engine controls or a separately
approved architecture proposal remain future work.

P-041-dns-header-2 passed exactly one fresh method at XML timestamp 14:18:37 UTC,
239 JVM tests, debug/test assembly and lint zero errors/266 warnings. Supervisor
ran 14:17:12.035–14:18:42.688 UTC, under UID1000. Source
`52375af70499a3ae2650923b0c87e7b22d85aa6baac07c211cb98d0b61ae267e`
and catalog were unchanged. PCAP 774,628 bytes, SHA-256
`7ff83ebd052e7439a6e3cc65edd658f1d8869a86615a4d9ef0ab8add254f1e72`;
runner SHA-256
`9c32b3038b6a30eaf4d82dc743a2c62cb2ae37b55a9ec88f0772c12267b5e134`.
Ignored receipts/Logcat/synthetic-only radio summary preserve exact controls.
Peak memory 5,152,112,640 bytes, high/max/OOM=0, minimum host available 5362 MiB;
portrait/font1 profile and prior landscape/font1 restoration are recorded. Owned
Netsim cleanup is recorded. No earlier native/SB suite was repeated.

## Production Safe Browsing affirmative discriminator

The corrected single-method generation P-041-safe-browsing-3 positively observed
the official HTTPS known-threat URL on production pURL. Direct and real-native
Tor each emitted one malware callback with Safe Browsing on; each emitted zero
with it off and completed the exact URL. All four cells saw a new exact main GET,
held a stable delegating observer, and honored the selected WebView setting.
Reload reset the original client, and the test reattached the same observer on
that main-thread turn, preserving the single production inspector. Actual native
Tor reached READY in 5557 ms; no controlled SOCKS fixture supplied these public
Tor cells. Observations lasted Direct off/on 108/115 ms and Tor off/on 308/107 ms
until an affirmative finish or threat, followed by bounded UI collection.

The on callbacks delegated to the existing production default response; the test
never proceeded through a warning. This proves the selected setting permits
known-threat detection on this provider/URL in these observations. It does not
attribute Google/GMS lookup transport to pURL Tor, prove every threat classification,
or establish all-device protection. The plain platform public control returned
zero hits with on in this generation, after hits=1 in two previous generations;
cache/service variability remains observed, not explained away. The hardcoded
platform on/off control again returned 2/0, proving callback/UI capability only.

Logcat preserves screenshot labels/byte lengths and bounded visible node text,
but the actual PNG pull failed after AGP uninstalled the target. This generation
therefore has no retained screenshot pixels for independent visual verification.
Its functional callback/request/client-identity evidence remains valid; do not
infer actual warning layout from those metadata or from performClick.

Exact one fresh method passed at XML timestamp 14:05:39 UTC, 239 JVM tests and
assembly passed, lint zero errors/266 warnings. Supervisor ran
14:04:13.049–14:05:45.717 UTC. Source
`9f1c77871b4ab26024d26cdf581b28fe7abe3e38bfcd701d60d65e391a3f61aa`
and catalog remained unchanged. Runner SHA-256
`736cfcad4b01bbed15868062ae10f78489b3e19caa1fbade19b594ec4ee07939`.
The preserved Wi-Fi capture SHA-256 is
`27c4168f5d3fc0a068fd4d79d2373c6e455fd777ab99d8d56964ca1a3aa25cfd`.
Its 36 all-process DNS questions include two official test/service hostname
questions, without UID or lookup-route attribution; unrelated names are withheld.
Root verified owned emulator/Netsim cleanup and restored display/font settings,
with final power auto. Peak scope memory was 5,374,943,232 bytes; high=201 and
max/OOM=0; minimum host available memory 5404 MiB.

Earlier observer-reset and wrong-Advanced-target failures remain separate receipts;
this affirmative generation supersedes their inconclusive production cells.

## Validation, resource ownership and failures retained

The guarded focused run executed exactly all three new methods, zero failures,
errors or skips, plus 239 passing JVM tests, debug/app-test assembly and lint with
zero errors/263 warnings. Fresh XML timestamp was 2026-10-08T13:15:21; supervisor
started 13:13:30.537 UTC and finished 13:15:27.483 UTC. Source/catalog hashes were
unchanged before/after. The owned emulator stopped and the prior display/font
settings were restored; final power policy remained auto. Fixture health counters
and bounded worker cleanup passed; preferences/controller/HTTP clients restored.

Launch memory guard was 6144 MiB; actual preflight was 9914 MiB. Scope high/max
were 5/6 GiB, swap 512 MiB, CPU 300%, one Gradle worker/no daemon/no parallel build.
Peak scope memory was 5,375,143,936 bytes; high events=688, max/OOM/kill=0; minimum
host available memory=5897 MiB. High throttling occurred and is retained as an
actual resource fact; successful measurements are not a low-memory or timing
performance benchmark.

Earlier failures remain recorded: the first frozen existing-coverage baseline
could not click Tor script consent because an inherited short landscape window
clipped the button; it stopped before traffic. One explicit portrait/font-1
baseline rerun passed. This is a real layout/UX finding for the next design phase,
not a Tor routing result. The first optional build passed compilation and JVM
checks but lint required explicit includeSubdomains attributes on two exact
loopback domains; adding false preserved their defaults. No suppression or
production change was used, and no emulator started for that failed build.

Standalone JDK fixture validation also passed direct/proxied WebSocket handshake,
hello/echo/server phase, hard outage/refusal, recovered HTTP, health and cleanup.
Initial sandbox socket creation was denied; the identical check passed with an
approved ephemeral-localhost exception. This is fixture evidence only.

## Exact identities and reproduction

Initial native measurement source SHA-256:
`1b0c60becd6071b84106b82ceaa0bfa0c318b4456764fc558551dbde20d66935`.
Catalog SHA-256:
`8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.
Temporary guarded runner SHA-256:
`e2166f60856df1e550a5291863c1992dcc6b8bcf7ee8280fa21c0c2d44401e1c`.
Raw PCAP SHA-256:
`14bfff39b70d4a7ab13870816596af9f92f8072214566536c16837e4e0327a42`.
Raw focused XML SHA-256:
`84400d390409c0a6e190f861294aa49855aee627f050735f17a0580b9d8ac174`.
Raw probe JSON Logcat SHA-256:
`6e284ba5980cfcff6e35125e8929f1744756762b2edd751f37c5649967d8a989`.

Ignored evidence is P-041-focused-privacy-2: receipt, executed runner, exact XML,
JVM/lint reports, profile/cleanup/resource records, parsed observations and offline
PCAP classification. Historical failures are separate baseline-coverage-1 and
focused-privacy-1 records; they are not overwritten by the passing run.

Root's bounded runner copy retains the canonical resource/cleanup controls, adds
`-tcpdump` for an owned ignored capture, applies the same
`--init-script scripts/test-tor-privacy.init.gradle` to assembly and device Gradle,
and selects only `crypto.crab.app.purl.tor.TorPrivacyMeasurementTest` with
`-Pandroid.testInstrumentationRunnerArguments.purlPrivacyProbe=true`.
Methods: investigateNativeExchangesAndLifecycle, investigateHostnamesAndResolver,
investigateSafeBrowsingObservationWindows. The optional fixture APK must never be
distributed.

Clean ordinary `:app:clean :app:assembleDebug :app:assembleDebugAndroidTest
:app:assembleRelease` ran without the optional init, passed and preserved source/
catalog identities. Every APK DEX class_def was parsed: no P-041 probe definitions;
ZIP entries and binary manifests contained no fixture overlay/resource reference.
All three APKs were preserved separately from optional measurement artifacts:

| Ordinary artifact | SHA-256 |
| --- | --- |
| Debug | `1e9dbbca255715bcb08755694e3d3461688fb24c256362ccdddd44b2bfb7b948` |
| Debug instrumentation | `4d0d2cd92e48783620ff858c7a2a60a5e1d1d396045c0bc67c1e501b7b743c15` |
| Unsigned release | `b04464464612553fc80748c8304ed77ce1f73f8adb3d1af10edadc5ba3f5a21d` |

This no-emulator assembly ran 13:21:49.436–13:23:02.334 UTC under UID 1000;
peak memory 2,668,294,144 bytes, high/max/OOM=0. It did not sign for distribution
or rerun runtime checks; the exact-source focused run provides those separate
outcomes. Ignored P-041-ordinary-exclusion-1 receipts, inspection script and parsed
results support the exclusion. Review and local integration remain pending.

The clean exclusion generation P-041-ordinary-exclusion-2 covered all
P041 source before the later optional-source reflection/setup corrections and
added preflight regression, including
the new diagnostic/header method, and current
P044 optional source. Ordinary debug/test/unsigned-release assembly passed without
any optional init, under UID1000 and without emulator/distribution signing. DEX
class definitions, ZIP entries and manifests in all three preserved APKs excluded
these optional probes/diagnostics/overlays. Debug and test SHA-256 are byte-identical
to the first exclusion table above; current unsigned release SHA-256 is
`a8e88359c086cec9777387c303a0c9e1b6f1106638700bc5c63949228141916f`.
The earlier unsigned release hash remains separate historical evidence. Build
source `07fdc455069fda20ec7b18a3b0f86736da1d917bcfdaab7f15429eab940d5386`
and catalog stayed unchanged. This clean build ran 14:11:52.870–14:13:02.261 UTC;
peak memory 2,537,857,024 bytes, high/max/OOM=0. Runtime/lint evidence remains the
separately recorded focused measurements; this is assembly and packaging proof.

See [ticket and analysis](../plan/tickets/P-041-tor-privacy-measurements.md).

Pre-first-review implementer correction checked the actual synthetic radio counts against
positive controls and adapter header/settings receipts; kept native delivery
separate from failed TLS/DNS attempts and Safe Browsing functionality separate
from lookup-route attribution. Failed generations, PNG loss, exact source/build
identities and normal-build exclusion scope remain explicit. No production/SPEC
changes or universal privacy claims were introduced. The first review and its
required correction are recorded below.

## Independent-review correction verified; re-review pending

Fresh-context Astra/high reviewer /root/privacy_measurement_review returned
REWORK for patch c1a6f13d3956234a888a7369e6f93c60e4637cc3ebfcadb22672671518dd0c10
against base a3937cf3c6d29864ab997d1eff4e31ba1604cde1. The actual report is
retained in ignored P-041-review-1/actual-verdict.md. Measurement conclusions and
ordinary exclusion were independently supported; the one P2 defect was a rejected
fixture-policy @Before reaching @After before original preferences were captured,
which could persist false for all three settings. No approval has been recorded.

Correction captures all three values before fallible policy checks and gates
restoration on a completed snapshot, preserving wrong-APK refusal. One isolated
regression invokes real JUnit @Before/@After through an exact rejecting-subclass
method with Tor/JS/Safe Browsing seeded true, checking untouched values and a body
that never ran. It finally restores the outer values. Source correction checks
passed, followed by the focused compilation/device result below. Original measurement bodies
and transport helpers are byte-identical to the reviewed source; their immutable
network evidence is retained without another network matrix run. The original
probe file's overall hash changes because setup/cleanup ownership was corrected.

The focused R1 correction run passed exactly
TorPrivacyPreflightTest#rejectedPreflightPreservesEnabledPreferences with fresh
XML 14:42:25, no skips/failures, 239 passing JVM tests, debug/test assembly and
lint zero errors/266 warnings. Actual nested JUnit checks proved one intentional
preflight failure, @After=1/body=0 and all three seeded preferences preserved true;
the outer finally restored its prior values. No viewers/network fixtures were
created by the rejecting setup and no original network matrices were repeated.

Source cb5f152059de710b05ef5e2c9d8b0f5addb5417705bef80c9f87236c955be041
and catalog 8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466
were unchanged before/after this UID 1000 run, 14:41:11.105–14:42:31.768 UTC. Runner
SHA-256 de52804f6a1863b2fd501aa6061b2923bf5dc14a34fcba8ec09a1a0224da869d.
The overall app/src receipt includes separate P044 optional files; new P041
regression SHA-256 is 5555c3094f7322889aed820dcfff2129daacb1184235765e6e7e09241274218b;
corrected native-probe SHA-256 is deb6b8f50b498af464edc5eaa1909bf391dff0afaf832cd764b919d7e9f2c983.
Its original measurement bodies and transport helpers remain byte-identical to
R1, while setup/preflight/cleanup and whole-file hash changed.

Ignored P-041-preflight-1 retains exact XML/runner/receipts and focused cleanup
check: owned emulator process absent, restored display/font byte-identical to
pre-run values, power auto. Peak scope memory 4,385,865,728 bytes, high/max/OOM=0,
minimum host available 5737 MiB. This closes requested verification, not the
independent approval gate. R2 review and integration remain pending. No selected
DNS mitigation or product/SPEC change has been introduced.

Correction reproduction selection uses the same opt-in init
scripts/test-tor-privacy.init.gradle, exact instrumentation class/method
crypto.crab.app.purl.tor.TorPrivacyPreflightTest#rejectedPreflightPreservesEnabledPreferences
and purlPrivacyProbe=true in the preserved resource-guarded runner. The ordinary
runner/source sets remain unchanged; this optional regression is not part of
normal discovery or any distributed artifact.

## Final independent review

Fresh-context Astra/high reviewer /root/privacy_measurement_review_r2 returned
**APPROVE** for full-patch SHA-256
2c074133e401287d4e05019597614b3bbeabec7385481fd702ba6ebfda00bf58.
The rejected-preflight P2 is closed; independently checked retained logs, actual
radio captures and historical ordinary APK exclusion support the bounded record.
The 239 passing JVM reports were retained; the focused correction-run task was
UP-TO-DATE. No remaining required check was identified. This outcome approves the
investigation, not a DNS containment guarantee. See the ticket for integration
and actual review identity; the ignored full report remains preserved.
