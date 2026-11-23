---
id: P-061
title: Investigate an embedded Nym route for the pURL viewer on Android
status: in-review
kind: investigation
blocked_by: []
spec_refs: []
design_refs: []
---

# P-061: Investigate an embedded Nym route for the pURL viewer on Android

## Problem and evidence

Can one scripts-off pURL viewer load a public HTTPS page through an on-device
Nym client and stop safely while other apps keep their ordinary routing?
The proposed path is pURL → embedded
client → public Nym mixnet and exit → destination. It requires neither a pURL
backend nor an Android VPN service. The user authorized slice 1 on 2026-11-15
and requested an isolated worktree. Slice2 was subsequently authorized in
the same worktree. Slice3 is now authorized using the current SDK and the same
phone-access restrictions. The user subsequently authorized slice4 in the same
worktree with those restrictions retained. Slice5 is now authorized in the same worktree
with those restrictions retained; measurements and independent review are in progress.

### Slice 4 implementation analysis

The ordinary viewer couples intercepted requests to its controller generation
and selected client, and native WebView traffic to a process-wide proxy lease.
The ordinary destination broker currently composes Direct/Tor/I2P production
types; adding Nym there would admit a product route before this investigation
has established it. Keep production unchanged. Build a headless, scripts-off
WebView experiment inside the approved owner package, with a small diagnostic
lease and bounded HTTPS CONNECT-to-Nym SOCKS adapter. Reuse the slice3 original
process/generation ownership, request cancellation barrier and official SDK.
The proxy affects only WebViews inside that disposable package, not phone
settings or other apps. No Activity, controls, screenshots or shipping UI are
introduced. If headless provider behavior cannot supply the observations, record
that limitation before selecting a visible diagnostic surface.

Both paths must capture the same original Nym generation. OkHttp manually checks
each redirect before execution, without automatic retry/follow-up; its bounded
response bytes are handed to WebView without a display refetch. Native TLS stays
end to end through the CONNECT adapter, which admits only the two already
approved public HTTPS hosts on443 and never resolves a destination locally.
This intentionally narrower allowlist refuses private/local, onion, I2P and
unexpected public hosts; it is not a generic public-host or DNS-rebinding policy.
Native proxy configuration has one proxy, no DIRECT rule and removes implicit
loopback bypass. Unsupported proxy capability refuses before starting Nym.

Use unique native/intercepted IP loads and an inert local HTML fixture with
resources on both approved hosts. Use the real zecsite.org /default/en redirect
observed from the workstation (308 to /default/en/), checking the actual runtime
response rather than assuming it stays that way. Controlled redirect refusals
and raw CONNECT cases separately exercise denied destinations before upstream
work. WebView's find API can check rendered IP text without enabling JavaScript.
Record its own user-agent and supported features rather than querying installed
provider packages. Bound response bytes, concurrent work, framing and teardown.

A second headless Direct viewer must receive BUSY while the Nym lease is held;
no Tor service or other app is opened. Invalidate before cancelling an intercepted
request or a native in-flight TLS load. A replacement waits for successful
WebView destruction, original request/broker retirement and actual proxy-clear
completion. A failed or missing completion quarantines the slot. Controlled
late callbacks cannot reopen admission or load a page.

An own-package numeric-loopback TCP canary supplies a positive direct-connection
observation. It accepts and immediately closes, storing nothing. An explicitly
labelled unfiltered engine control then targets that exact canary through a
refusing/unavailable proxy. Zero canary accepts plus a browser error distinguishes
that measured case from direct/implicit-loopback fallback. This control is not
normal URL admission and does not establish all browser/DNS containment.
Use the already approved peer during the existing two-minute Nym window to
repeat ordinary-routing observations while WebView's override is active.

Keep the same owner/peer package IDs, permissions, approved own-report paths and
agreed public endpoints; no provider files, logs, other apps, settings or phone
permissions are accessed. Add pure policy/lease and host-receipt/admission
regressions; build/lint; run the bounded Nokia experiment with cleanup; verify
ordinary clean-build exclusion; perform the correction check and fresh
Astra/high review. Production integration and broader phone/privacy behavior
remain outside this slice. Preserve failed and unavailable observations.

### Slice 3 implementation analysis

The SDK startup and disconnect currently hold a native session mutex while
blocking. Calling Stop on another Java thread cannot bound an in-progress
startup; cancelling that future or dropping its runtime would introduce an
unverified upstream teardown path. Keep the pinned SDK1.21.6 and its
one-start-attempt guard, but give each lifecycle generation its own non-exported
private process inside the already approved probe package. Ready clients first
attempt normal SDK disconnect. Startup cancellation and a bounded disconnect
fallback retire that original private process without returning. This is an
experimental Android ownership boundary, not a change to production Tor.

The caller closes generation admission before Stop, cancels and joins its
original HTTP worker, and requires original Binder death plus listener refusal
before releasing the generation slot. A missing witness leaves the slot occupied;
elapsed time alone never authorizes a replacement. Unbind before retirement to
avoid automatic service recreation. A read-only native atomic stage distinguishes
actual JNI startup from a Java task merely queued for startup. Late readiness
must pass the original generation gate. Recovery itself sends no request;
the instrumentation explicitly loads the next page.

Measure Stop during actual startup, during a real HTTPS request held at the
client's request-headers callback, and after an idle interval. The active-request
barrier is controlled and must not be described as a delayed server response.
Own-UID TrafficStats samples observe idle and post-retirement bytes; they do not
attribute every packet to cover traffic or establish DNS/kernel containment.
Use the existing approved owner package, permissions and slice1-report.json;
no additional phone files, apps, permissions or settings are needed.

Add pure generation-state regressions and host receipt/ownership regressions,
including a controlled startup-refusal callback after native connection and a
held disconnect. Those fixtures must leave admission closed, send no automatic
Load, exercise the actual ten-second Stop deadline/ABORT path and retire the
original Binder before recovery. They do not measure a real provider refusal
or naturally hung SDK shutdown.
Then build/lint, run the bounded Nokia diagnostic, clean-check ordinary artifact
exclusion and obtain fresh Astra/high review. Preserve failures and explicitly
label missing lifecycle observations rather than inferring them from a timeout.

### User scope clarification, 2026-11-15

The required boundary is opt-in routing of pURL's selected requests. Other
apps retain their ordinary routing and the phone's network setup stays under
the user's control. The agent had additionally required excluding deliberate
use of the loopback proxy by other apps. The user clarified that this stronger
restriction may be unnecessary.

Keep the measured cross-app access result as an observation. Whether to
restrict or support deliberate proxy use remains undecided and optional.
It does not block this prototype or require migration to smolmix. Continue the
planned lifecycle investigation using the current embedded SDK. Preserve
per-request route selection and no direct fallback for selected Nym traffic.

### Slice 2 implementation analysis

Measure the existing SDK listener and distinguish explicit proxy use from
changes to other apps' ordinary routing.
Add a second disposable Android package with its own UID and only INTERNET
and ACCESS_NETWORK_STATE. Share the bounded OkHttp request helper as source.
It carries no Nym native library and receives only the owner's numeric loopback
endpoint. It reports its own direct IP before/after and a proxied IP attempt.

The owner establishes its Nym path, records its own UID and readiness, then
holds that same client for a bounded120-second window. The host launches both
instrumentations, checks their own reports and that the owner remains in the
same window across the peer attempt, then independently cleans up both owned
installations. A successful peer HTTP response with the owner's exit IP proves
cross-app use. A rejection needs a positive owner control and a precise
connection/admission failure, not merely a timeout or broken network.
Different numeric UIDs are mandatory evidence.

Compare the peer's direct IP with the owner's direct baseline and repeat it
after the proxy attempt. Observe network/VPN presence only through each
diagnostic's own network-state permission. Changing VPN, proxy or DNS settings
is outside this test. An inactive VPN cell cannot establish active-VPN
coexistence. Record deliberate proxy use independently of ordinary-route
behavior. Authentication and stream alternatives are optional design work if
exclusive use is subsequently selected.

The user's phone restriction requires approval for the second diagnostic's
installation, declared permissions and own report file before any device run.
Prepare and build that concrete test first. Host classification and dual-package
cleanup need failure-case regressions. Review this bounded investigation with
fresh-context Astra/high after runtime evidence or name the missing gate.

### Slice 1 implementation analysis

Use a separately packaged, opt-in instrumentation probe in this repository.
Its plain Android Application avoids ordinary pURL startup and saved state.
A Java instrumentation runner owns one explicit direct request, one Nym request
and one unavailable-proxy control. Each uses a fresh bounded OkHttp client.
The user selected zecsite.org and later authorized any public IP-echo service.
Use api.ipify.org?format=json for direct/Nym source-IP observations. The IP
service's response applies to its own request. Website edge logs and
controlled-network observation remain additional evidence if available.

Build the official published nym-sdk 1.21.6 with a pURL-owned JNI bridge,
without Zingo wallet dependencies. Java calls JNI from the instrumentation
thread, never from a viewer. A single native runtime owns one ephemeral client.
Startup and disconnect may block inside upstream code. An external run deadline
and explicit diagnostic-package force-stop bound this experiment, without
claiming natural native retirement. No persistent Nym identity is created.
The host records source/archive hashes, dependency lock and build artifact hash.

The actual phone is Nokia G60 5G, Android14/API34, ARM64, 4096-byte pages.
Restarting the idle workstation ADB server restored communication.
The selected SDK reports Rust minimum1.87, while its dependency closure must be
checked against a pinned toolchain. Use a private /tmp toolchain/cache and two
build jobs. Pin dependencies before building. Reject missing or invalid HTTPS
endpoint input before starting Nym or sending a baseline request.

### Current slice 1 evidence

- The final locked ARM64 native build passed. The library is29,243,432 bytes
  and links only libdl, libm and libc. The Android certificate-verifier helper
  is checksum-pinned from its official archive and explicitly initialized with
  the Application context. The initial native build reached an obsolete bridge
  dependency graph while that integration was being added and failed. The
  subsequent locked build passed.
- Diagnostic assembly and lint passed with zero errors and two warnings for
  backup metadata and absent application icon. The module exposes no Activity
  or launcher UI.
- Ordinary Gradle configuration excludes nymPrototype. Ordinary clean rebuild
  and manifest/DEX/native diagnostic-exclusion inspection passed after one
  terminated build attempt.
- First phone launch stopped in the host package-preservation check, before
  installation. The final host check handles an absent package's expected
  nonzero exit while querying only the exact diagnostic package. Four mocked
  admission regressions cover absence, presence and refusal of device errors.
- Second launch installed and ran on the Nokia, failed the direct IP baseline
  with UnknownHostException before native startup, collected its failure
  receipt and uninstalled the diagnostic. Android then reported no active
  default network and airplane mode1. User was asked to connect Wi-Fi.
- Runs3 and4 failed on the old Android verifier's no-OCSP error. The published
  verifier0.7.1/helper0.2.0 correction passed on run5 with TLS verification
  enabled. Nym startup2527ms, IP echo1483ms and website2224ms. The direct IP
  was stable and the Nym IP differed and matched the selected requester's
  public directory host. Both Nym paths used SOCKS and recorded no local
  destination DNS callbacks. After disconnect14ms the listener refused a
  connection and the fresh proxied request failed in12ms.
- See [slice1 evidence](../../verification/P-061-slice1.md) for source/artifact
  identity, preserved failures and limits. Independent slice1 review passed.
  The later slice3 evidence is recorded below.
- The final exact-package host runner also passed run6 with the same APK.
  Startup5027ms, Nym website2935ms, matching requester-host IP, stable direct
  baseline, zero Nym destination DNS callbacks and stopped-proxy refusal11ms.
  Its diagnostic package was force-stopped and uninstalled.
- Fresh Astra/high slice1 round1 returned REWORK for cleanup ordering and
  stopped-proxy classification. Host-only corrections now have13 passing
  regressions. Both existing phone receipts pass the stricter classifier.
  The measured APK is unchanged. Re-review returned APPROVE on staged tree
  0b930bb6900e66ce23a80eed1545e03bd52725d1 from reviewer
  /root/p061_slice1_review, gpt-6-astra/high. No required slice1 checks remain.
  The reviewed checkpoint stays on codex/p061-nym-slice1, awaiting integration.

### Current slice 2 evidence

The user approved the two disposable packages, their network permissions and
their own reports. Run3 on the same Nokia recorded different UIDs10939/10940.
The peer completed a proxied HTTPS IP echo with the owner's Nym exit IP while
both direct baselines stayed stable. Owner controls before and after the
bounded window succeeded. Both packages were removed. This demonstrates
deliberate cross-app use of the original SDK listener, while the peer's
ordinary requests kept their direct IP. No active VPN was present,
so active-VPN coexistence remains unverified.

See [slice2 evidence](../../verification/P-061-slice2.md) for preserved failed
attempts, source/artifact identities, source analysis and optional alternatives.
The current SDK listener hardcodes NoAuth. The earlier recommendation for a
mandatory smolmix/private-JNI trial was based on the agent's stronger
exclusive-use assumption and is superseded by the clarification above.
Fresh Astra/high review passed
after the host corrections below.

Slice2 round1 Astra/high returned REWORK for install ownership across a
concurrent definitive collision. The host now preserves rejected/indeterminate
installations and automatically cleans only confirmed successful installs.
Twenty-seven host regressions pass, including mocked actual-main collision
and timeout cases. The measured Android APKs are unchanged. Re-review is pending.

Round2 found that Package Manager's default replacement policy contradicted
the assumption that install success meant creation. Reassessment selected
explicit create-only `-R` in both diagnostic runners. Success now establishes
creation at the package-manager boundary, while rejected/uncertain installs
remain preserved. Tests check the actual install options on both packages.
All27 host tests pass. The APKs remain unchanged. Round3 returned APPROVE from
/root/p061_slice2_review, gpt-6-astra/high, for staged tree
2bae0dbf2ab3a67a337c550f44a9038ac35232e9. No required slice2 investigation
checks remain. Active-VPN coexistence remains unverified. Exclusive app-private
admission is an optional product choice under the later user clarification.
The reviewed checkpoint stays on codex/p061-nym-slice1 in the same worktree.

### Current slice 3 evidence

The corrected five-generation Nokia run passed startup Stop, active Call cancellation,
normal ready-client disconnect, controlled startup refusal/blocked-disconnect
fallback, death-triggered dispatch refusal, stale-ready rejection and explicit
recovery Load. Startup is confirmed at ABORT acceptance, and the active-call
barrier must remain unexpired for Stop to own cancellation. Original Binder death,
listener refusal and original caller completion preceded each replacement.
The three-second post-retirement own-UID traffic sample was quiet. No backend,
phone-wide route, new package, permission or approved report path was introduced.
The owner diagnostic was removed with no cleanup errors.

Native build, diagnostic assembly/lint, eight JVM policy tests and45 host
regressions passed. Ordinary clean-build diagnostic exclusion passed with the
same ordinary APK hash as slice2. See [slice3 evidence](../../verification/P-061-slice3.md)
for exact artifacts, measured versus controlled cases and limits. Round1 Astra/high required four evidence/admission corrections; they are
implemented, retested on the Nokia and documented with the preserved request
timeout from run3. Round2 returned APPROVE from /root/p061_slice3_review,
gpt-6-astra/high, for staged treee9f06e0fb06d921516a0614da68bc8a16c50877c.
No required slice3 checks remain. The reviewed checkpoint stays in the same
worktree/branch pending integration. The complete P-061 investigation remains in progress;
WebView composition and the broader phone/privacy measurements are still open.

### Current slice 4 evidence

The pre-review full Nokia headless-viewer/peer run4 returned VIEWER_GATES_PASSED.
One renderer composed distinct native and intercepted IP resources with the same
Nym exit plus a second-host real HTTPS redirect. A separate native redirect,
conflicting Direct-viewer refusal, intercepted/native cancellation, pre-upstream
destination refusals, controlled unavailable-proxy canary and post-clear Direct
renderer passed. Peer direct controls stayed unchanged while WebView's override
was active. Both disposable packages were removed without cleanup errors.

Round1 fresh Astra/high review of tree9feb66df37539841522d841d94e156dba36c1668
returned REWORK for original-tunnel cancellation ownership, contradictory actual
connection/network-error receipts and mandatory optional borrowing. Corrections
are implemented: per-session first-close/Stop ownership, strict actual-connection
and network-error checks, and separately classified peer borrowing/refusal/
inconclusive outcomes. Nineteen JVM and69 host regressions plus assembly/lint
pass. Ordinary clean-build diagnostic exclusion passes with the unchanged
shipping APK. The corrected full run9 now passes, including the exact original Session
first-close receipt,40 matching input hashes and clean removal of both apps.
Round2 required one host-only same-trace/positive-ID check. It is corrected,
covered by two new regressions and replayed against unchanged run9 receipts;
Android/native artifacts are unchanged. Round3 returned APPROVE from
/root/p061_slice4_review, gpt-6-astra/high, for staged
treeed158ce7e6e2af7046bf0d50464a373ddc4ebd8b. No required slice4 checks remain.
The completed checkpoint stays in the same worktree/branch pending integration.

Corrected run5 timed out on Nym's first IP request. Runs6/7 then stalled during
create-only peer installation, before instrumentation. The confirmed owner was
removed; the uncertain peer was preserved. Subsequent exact-ID checks confirmed
both approved packages absent. The user was asked to check for an installation
prompt, and the delayed installation was subsequently resolved as recorded below. The user then reported declining the Google Play Protect upload prompt. A
late peer installation was preserved by preflight; the user explicitly approved
its removal and retry. Run9 completed after that exact approved cleanup. No
broader phone/files/permissions/apps/settings access was used.

See [slice4 evidence](../../verification/P-061-slice4.md) for exact scope, hashes,
measured versus corrected cases and preserved failures. Slice5 remains planned;
this diagnostic does not admit a production Nym route or complete DNS, VPN,
browser or resource-cost claims.

### Slice 5 implementation analysis

The user authorized slice5 in the same worktree, retaining the phone restrictions.
The current probe has no Activity; a headless load cannot establish foreground/
background lifecycle. Add a non-exported diagnostic Activity inside the approved
owner package, with inert native status UI and an owned renderer container. It
has no production theme, preferences or saved data. Native normal/200% previews
are captured from that app's own view into the existing report (not phone-wide
screenshots); resulting-preview approval precedes independent review. No product
UI or SPEC content changes. A lost/destroyed original Activity closes admission;
resume itself starts no client or Load.

Reuse the slice3 original private-process session and slice4 renderer/clear
barriers. New callbacks capture the original Activity/network/session rather than
looking up a replacement. Source retirement closes admission before cancelling
work; successors still require caller/broker retirement, renderer destruction,
proxy clear, original Binder death and SDK listener refusal. Fresh Start and Load
are explicit diagnostic actions, never work performed by a recovery callback.
Controlled lifecycle and actual network transitions are recorded separately.

Use only the approved owner package/INTERNET/ACCESS_NETWORK_STATE and
no_backup/slice1-report.json. Host package-status queries remain exact-ID and
create-only ownership/indeterminate-install preservation remain mandatory.
BatteryManager and TrafficStats supply bounded observations through the app's
normal APIs. No batterystats, proc files, logs, provider files, other apps or
settings are inspected. Charging, unsupported gauges, counter regressions or
interrupted intervals must prevent a battery-cost conclusion. Idle windows have
fixed durations and an own-UID byte ceiling; record startup, website TCP and
SDK cover/control intervals without pretending to attribute every byte. USB
charging can mask drain, so a user-operated unplug/replug interval is separately
coordinated if needed; it adds no wireless-debugging or phone permission change.

The user can enable an existing VPN manually and currently left it disconnected
for baseline measurements. Observe only whether the probe's effective network
has VPN transport and whether Direct/Nym controls still work. Do not open/query
the VPN app or alter its setup. For Wi-Fi loss, ask the user to toggle Wi-Fi when
the bounded test window is ready. Original network loss invalidates the captured
route; observation of a restored network does not authorize a Load. A UI-induced
lifecycle transition and network event must not be conflated into one cause.

DNS needs an observer independent of OkHttp's DNS callback. The user explicitly
approved fresh random names under dnsleak.dk-cph-conncheck-001.mullvad.net and
workstation retrieval from Mullvad's public connection-check API. A workstation
calibration observed a fresh-token404 before resolution and matching records
after resolution. Use separate unpredictable tokens for explicit Android DNS,
Direct WebView hints, Nym-ready hints and a hostname delivered only by SOCKS.
Never resolve the hint token during calibration or workstation polling. The
two approved website hosts remain the normal TCP allowlist; this DNS diagnostic
has exact one-use hostname capabilities, not a production policy exception.
Observer failure/missing positive controls makes absence inconclusive. Resolver
overlap can leave path attribution unknown; it never proves full DNS containment.
No STUN, resolver reconfiguration, capture VPN or pURL backend is introduced.

Implement and verify the status/lifecycle harness, bounded sampling policy,
observer protocol and host safety classifiers with focused negative tests.
Prepare previews and baseline/transition/resource/DNS/VPN cells; coordinate only
the necessary physical actions with the user. Record unavailable/failed cells
honestly. Finish with ordinary clean-build diagnostic exclusion, implementer
correction check and fresh Astra/high review after native UI preview approval.
The recommendation must distinguish this measured prototype from production
admission and preserve all earlier failures and remaining limitations.

Measured refinement: the first unplug window expired; a fresh unplugged run then
completed the stopped baseline but its Nym HTTPS control timed out before idle
sampling. Its100% charge gauge plateaued despite negative current. Exclude full/
unknown gauges from battery conclusions and preserve that failure. A separately
labelled USB-attached data-only run can measure the same finite own-UID windows
without another unplug action; it cannot establish battery cost. Keep Wi-Fi/no-VPN
controls and record actual network events even on failure. This refines measurement
availability, not product behavior or the DNS/lifecycle/data acceptance gates.

### Slice 5 observations (reviewed investigation)

See [slice5 evidence](../../verification/P-061-slice5.md). Actual Nokia background/
resume and Wi-Fi-loss/explicit-recovery cells completed without automatic loads;
old callbacks could not revoke a replacement. The manually connected VPN cell
completed with distinct ordinary/Nym exits and both viewer paths. The calibrated
DNS observer saw the Nym-ready static WebView hint at the ordinary resolver,
separate from the remote SOCKS control: this is a measured DNS bypass, not a
complete-DNS claim. Default ready-idle data was44,264,542 bytes over180.061s
(14.75 decimal MB/min), versus zero own-UID bytes in both120s stopped baselines.
Full-gauge/charging observations cannot yield a numerical battery-cost estimate.
Preserved USB-window expiry and first Nym-control timeout supply no full cost
comparison. The final data-only run is explicitly USB-attached on Wi-Fi/no-VPN.

Recommendation: continue only through a separately selected opt-in product plan,
retaining the official SDK adapter and original ownership model while addressing
measured data use, battery uncertainty and DNS warning/limits. No server, global
routing, shipping UI, production route or SPEC change is introduced here. Fresh
origin Astra/high round4 approved the reassessed investigation at c5219f9;
the actual verdict and remaining limits are recorded below.

## Approach and boundaries

Trace the existing [Tor controller](../../../app/src/main/java/crypto/crab/app/purl/tor/TorController.java)
and [viewer route ownership](../../ARCHITECTURE.md). Tor couples a ready session
to an endpoint and OkHttp client. The viewer also obtains a matching lease on
the process-wide WebView proxy before navigation. Reuse those ownership rules.
Determine Nym shutdown behavior independently of Tor's process-lifetime binding.

Start the comparison with the [official embedded SOCKS5 module](https://nym.com/docs/developers/rust/socks5)
and a small pURL-owned Android adapter. Use [Zingo's pinned mobile wrapper](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/nym-proxy-ffi/src/lib.rs)
as prior art for bindings, listener monitoring and late disconnect. Selective
reuse is optional. Stargate is prior art only. If exclusive proxy access is
later selected, [official smolmix streams](https://nym.com/docs/developers/smolmix)
and pURL's [stream connector](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java)
remain options. Any future listener needs its own access observations.

Use an opt-in diagnostic build on one physical ARM64 phone. Keep cleaning and
local data operations offline. Production route selection, scripts, forms,
debugging, archiving, external-browser routing and payment flows are outside
this experiment.

## Implementation and test plan

The following slices are ordered. Each ends with an observation that determines
what can proceed. Record a failed or unavailable check where it occurs.

1. **Real HTTPS request.** Pin the SDK source, dependency lock and build tools.
   Start the native client explicitly and fetch a unique test resource through
   OkHttp. Correlate the response with a destination-side observation and a
   direct-route control. Record exit, cold-start time and whether credential-free
   access worked. A local SOCKS handshake proves only that the listener answers.
2. **App-only access.** Give a separate test app the exact active endpoint and
   attempt a request to the controlled resource. Verify independently that its
   ordinary request keeps its original route. Record whether deliberate use
   succeeds. Exclusive proxy access is optional, pending a product decision.
   Repeat the ordinary-routing observation during viewer composition.
3. **Start, Stop and recovery.** Stop during startup, an active fetch and idle
   cover traffic. Observe closure of streams and listener and cessation of
   client traffic. Start a fresh session and exercise a late callback from the
   old one. Bound outstanding startup and shutdown work. Refuse a replacement
   while an earlier client still owns resources. Require an explicit Load after
   recovery, including when the requester or free-bandwidth path refuses access.
4. **One viewer.** Bind OkHttp and native WebView TCP to the same live session.
   Exercise each path with a distinguishable request, including a second-host
   resource and a redirect. Check public HTTPS destination policy at each hop,
   including refusal of private/local, onion and I2P targets. Exercise a
   conflicting Direct or Tor viewer and interrupt a load mid-request. Observe
   traffic on both paths for direct retries and cross-viewer route inheritance.
5. **Phone behavior and privacy.** Repeat across background/resume, Wi-Fi loss
   and an existing VPN. Compare cold/warm load time and idle bytes and battery
   over a recorded interval against a baseline. Use a unique DNS-prefetch name
   and a positive observation control. Distinguish bootstrap, website TCP and
   resolver traffic. Preserve observed leaks and inconclusive measurements.
   See [prior WebView DNS measurements](../../verification/P-041-tor-privacy-measurements.md).

## Acceptance

- [x] Identify the tested transport and its source and artifact revisions.
      Record whether a real request reached the public exit on the tested phone.
- [x] Establish whether another app can use any exposed listener and whether
      ordinary traffic and the existing VPN retain their routing.
- [x] Record lifecycle, stale-session, no-replay and no-direct-fallback results
      for the transport and both viewer paths actually exercised.
- [x] Report observed DNS behavior, latency, data and battery cost with their
      measurement limits. Recommend proceeding, revising the approach or stopping.
      If an earlier slice rules out the approach, record why and identify the
      downstream questions left unanswered.

## Verification and review

Slices1–5 now have recorded phone observations, including the DNS bypass,
USB-attached idle data comparison and explicitly unavailable battery estimate.
Slice5 independent review approved the investigation at c5219f9; this does not
admit a production route. The reviewed branch awaits integration.
Record reproducible steps, Android/ABI/page size,
WebView provider, network conditions and sanitized observations for each run.
After diagnostic builds, clean-rebuild the ordinary APK and inspect its manifest,
DEX and native libraries for diagnostic exclusion. Scope findings to tested devices.

Follow the [project workflow](../../process/workflow.md) for the implementer's
correction check, fresh-context Astra/high review and local integration. Any UI
revision requires approval of its resulting previews before independent review.
Record actual findings and verdict in the ticket. A production feature and any
proposed SPEC amendment require a separate product decision.

### Slice5 independent review round1 and correction plan

Fresh-context Astra (`gpt-6-astra`, high), agent `/root/p061_slice5_review`,
reviewed `b264fd202b8aedbe2a1bdb0cc75b11cbad122a2c`: **REWORK**. It independently
checked92 host cases,25 JVM results, artifact identities/exclusion, DNS attribution
and the idle-byte evidence. The historical measurements remain supported.

Two reachable ownership gaps require correction. A default-network handover can
emit available(B) without lost(A), so loss-only observation can keep an original
route open and mix network conditions. Also the standalone SOCKS HTTPS controls
used the unowned ProbeRequests overload: Activity Stop closed the generation but
could neither reject the next warm control nor cancel an already registered one.

Capture each original default before its UI episode admits a route; a replacement
must revoke that original and have a distinct event/cause, without Start/Load.
Use a small pure callback policy to test available(A)->available(B) without lost(A),
original disconnection, registration races, close and old-owner isolation. Refuse
resource/DNS receipts spanning a replacement; retain the recorded actual-loss case.
Bind standalone control permits to the captured original route, with atomic
registration/revocation, cancellation on owner loss and caller retirement before
process-slot release. Cover both Stop-before-registration and registered-call-
then-Stop, including all later warm attempts, with controlled real Call tests and
an excluded phone ordering cell. Apply the same ownership to the DNS control
socket. No callback may look up a replacement route. Rebuild/lint, run focused
regressions, exercise affected phone paths within the existing exact package/
permission/report approvals, recheck ordinary exclusion and resubmit the corrected
candidate to the same independent reviewer. The approved native UI stays unchanged.


Correction verification: assembly/lint and31 JVM/102 host cases pass. Actual Nokia
ownership1 exercises the registered-call cancellation and three late warm refusals
while the listener is still open, then a labelled synthetic default replacement
on a fresh generation. Background4 and DNS3 complete on the same corrected APK.
Background2's recovery timeout and background3's insufficient-topology refusal
remain preserved. Historical stable-network idle data is not relabelled as a new
APK run; the tightened receipt classifier rejects handover-spanning counterexamples
and still accepts the original measured interval and actual disconnect sequence.
Corrected ordinary clean-build exclusion passes with unchanged ordinary bytes.
The native UI source/strings remain the approved preview2 revision. Round2 pending.

### Slice5 independent review round2 and correction plan

The same fresh-origin Astra/high reviewer returned **REWORK** on
`9eb72dd772eaa347130fd8ef8dcd97c5917a1462`. It confirmed the first-round ownership
fixes,102 host/31 JVM cases and actual ownership/background traces. Two issues
remain: DNS3 was incorrectly described as positive although its saved observer
and host verdicts are INCONCLUSIVE_CONTROLS (remote control404), and recovery
could select cellular C after validated restored Wi-Fi B before creating its new
owner. DNS2's original positive and historical idle-byte observations still stand.

Correct the DNS narrative and require observer assessment in every DNS replay;
app completion/SOCKS connection alone is never a positive. A bounded no-payload
socket hold may improve the independent control opportunity, but missing observer
records must stay inconclusive. Preserve DNS3 unchanged.

Capture the selected restored network and its Wi-Fi/no-VPN/validated conditions
as immutable admission input. Validate that selection before creating a UI owner,
immediately before SDK Start and at standalone control registration; do not
silently capture whatever default appears later. Abort resource sampling or DNS
fixture dispatch if that selected state no longer matches. Verify matching B->B
and changed B->C before Start/control with pure policy and controlled phone cases.
The network receipt must identify the selected recovery admission, original fresh
scope and final Network, rejecting a handoff to C even if C is self-consistent.
Revalidate actual Wi-Fi loss/recovery on the corrected producer. Keep no automatic
Start/Load, original cancellation/retirement and existing phone restrictions.


Current correction verification:34 JVM/108 host cases and focused build/lint pass.
Ownership2 checks the selected-identity mismatch before any added SDK/control and
matching identity admission. Network2's manual-action window expired with no
observed loss and was cleaned up; a live cycle awaits the user's readiness.
DNS2 replays as positive and DNS3 as INCONCLUSIVE_CONTROLS when the independent
observer is included. No final round3 verdict or new positive replication is claimed.


Round3 verification inputs: ownership2's matching selected identity admits real
SDK/HTTPS and its changed identity refuses before UI/SDK/control. The actual
network3 cycle records restored-B/matching-B selected admission and zero automatic
work, then a recovery HTTPS timeout; full latest-APK cycle delivery is not claimed.
DNS4 is INCONCLUSIVE_UNATTRIBUTED_RESOLVER, DNS3 INCONCLUSIVE_CONTROLS, while
DNS2 remains the earlier positive. Observer-aware replay now records all three
assessments separately; SOCKS/app completion cannot upgrade an inconclusive run.
The stricter selected-recovery classifier intentionally cannot certify the older
network1 schema, although its actual original-loss sequence remains accepted.
All confirmed packages were removed and ordinary exclusion stays clean. Round3
independent review is pending; no final acceptance verdict is claimed.

### Mandatory reassessment after three substantive review rounds

Astra/high round3 returned **REWORK** on
`59d774ff244f73de761fbd000ac852f8f9aea2b1`. It confirmed corrected DNS attribution,
108 host/34 JVM results and selected-identity refusal, but reproduced a monitor
cycle and identified START after revocation during the constructor's Binder wait.
Incremental corrections stop here until the ownership/control-flow reassessment
below is complete. The user reiterated the original instruction to learn from
existing implementations and justify a different approach only where it fits
pURL better. This is not authorization to discard the earlier evidence.

**Original objective and assumptions.** The excluded phone prototype must provide
an embedded app-scoped Nym route, with no backend/global VPN, bounded original
Start/Stop/resources, no stale-session use or automatic page replay, and honest
DNS/data/battery observations. The initial approach reused slice3's private
service session plus small synchronized helpers for UI, network and Calls. It
assumed that independently synchronized helpers composed safely and that checking
selection before a session constructor covered SDK Start. Both assumptions are
now disproved. A green sequential test or a checked late Ready cannot establish
those properties.

**Combined evidence.** Round1 found available(B) without lost(A) and unowned Call
registration/cancellation. Round2 found the selected-B/current-C recovery gap and
an app-only DNS replay mistaken for independent attribution. Round3 demonstrated
Controls -> DefaultOwner versus DefaultOwner -> Episode -> Controls lock inversion.
It also exposed an unowned asynchronous interval: native START is sent inside the
session constructor after its Binder wait, before the caller can install the
revocation hook. Callback ownership must therefore exist before the wait and be
rechecked at the actual dispatch boundary. Cancellation after a stale Ready is
not prevention of stale Start. Historical DNS2/data/VPN observations remain scoped
measurements; later DNS3/4 inconclusive results and network request failures remain
preserved. None proves a safe lifecycle implementation.

**Existing implementations rechecked.** Current zingo-mobile dev pins the already
examined zingolib commit bb4b42def2f9be982f4bed4e231b8dd1148b2cd3.
Its [MixnetCoordinator](https://github.com/zingolabs/zingo-mobile/blob/dev/app/walletBackend/modules/MixnetCoordinator.ts)
serializes teardown through InFlight/afterSettled, checks enableEpoch around
asynchronous boundaries, and handles orphaned starts. Its
[Android host](https://github.com/zingolabs/zingo-mobile/blob/dev/android/app/src/main/java/org/ZingoLabs/Zingo/NymTransportModule.kt)
uses handle identity to reject predecessor death reports. The pinned
[Rust stop path](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/nym-proxy-ffi/src/lib.rs)
takes proxy/runtime ownership under a lock and starts teardown after releasing
that lock. Those are concrete patterns to reuse, not merely proof that Nym runs
on Android. They do not establish our cross-object lock ordering or Binder race:
Zingo directly hosts UniFFI in the app process. Its Rust timeout policy may retain
a live runtime and caps accumulated leaks, whereas pURL's private-process model
can establish actual original-process retirement. Its coordinator also implements
automatic reconnect/redraw, which is not blanket permission to replay pURL pages.

[Stargate's Nym configuration](https://github.com/zcat-app/stargate-v2/blob/main/compose.nym.yaml)
runs Nym in a separate container with bounded stop grace and restart policy.
That supports isolating the native runtime, but is not an Android Binder/Activity
coordinator to import. No Stargate server dependency is introduced.

| Option | Assessment |
|---|---|
| Copy Zingo's full host/coordinator | Imports UniFFI/React Native wallet assumptions, different background/retry and timeout-retention semantics; does not directly cover the Binder boundary. |
| Reuse Zingo's sequencing/epoch/snapshot-then-teardown patterns inside the existing pURL adapter | Recommended. Correct the original ownership flow, remove nested foreign actions/queries under helper monitors, and register ownership before binding. Keep existing reviewed transport/viewer pieces. |
| Keep adding local flags/locks or replace the whole stack | Rejected. Flags leave the constructor interval unowned; a new broad framework has no measured benefit and expands the investigation. |

**Recommended revised boundaries.** Revocation first closes a single original
admission capability; subsequent Call/SDK admissions must consult that capability.
Network/API readiness queries, Call/socket cancellation, Binder waits and SDK
teardown must not run while helper monitors are held. Snapshot original resources
under the owner lock, then perform external work after releasing it, as Zingo's
stop does. Preserve exact original references; callbacks never look up a later
route. Separate construction/registration, Binder acquisition, Start admission,
Start dispatch and retirement into explicit phases. The original session must be
stored and its revocation linked before any Binder wait. Claim a one-use Start
admission only after that wait and selected-network validation. If revoked while
binding, send zero SDK START messages and retire the actual bound resources;
that unstarted case must not invent an SDK listener/disconnect witness.

**Discriminating checks before another review.** First reproduce registration
versus replacement with latches and ThreadMXBean using the existing compiled
classes; avoid a timing-only sleep assertion. Then overlap them after the change:
both threads finish and registration is refused or the original is cancelled,
with zero active permits. Hold Binder completion after selection B, revoke with C,
then release; count zero START and actual bound-resource retirement. Matching B
must dispatch exactly once. Test revocation before binding, while binding, after
Start admission and during active Call, plus stale callbacks and retirement fences.
Use deterministic local checks before any further phone run; no new phone action
is required for the two reported races. Rebuild/lint, retain observer-aware DNS
classification and actual artifact identities, and resubmit only the resulting
coherent control flow. Source/UI/spec/native dependencies and the already measured
transport/data evidence are retained unless a specific contradiction requires a
separately explained change. No product behavior/spec amendment is proposed.

**Reassessment outcome and discriminating result.** The exact local overlap test
failed against the pre-reassessment implementation; ThreadMXBean identified the
two blocked monitors (38/39). `/tmp/p061-slice5-reassessment-before.log` retains
the failing run. The same controlled overlap now finishes under the revised flow.
The accumulated code is preserved in commit59d774f for comparison.

The revised implementation uses a volatile original epoch as the immediate
admission capability. Epoch/default/control monitors no longer invoke foreign
queries or cancellation while held. Controls snapshot cancellation targets under
their lock, perform generation-close/cancellation outside it, and keep an explicit
retirement fence until those effects and original callers finish. This applies
Zingo's resource-take/outside-teardown and teardown-fence patterns rather than
copying its React Native module. The native UniFFI shim is independent and could
be reused with another host; it is not rejected as requiring the entire wallet.
However, swapping JNI for that shim would not repair the pURL Binder/epoch span.
The measured existing SDK adapter and private-process isolation therefore remain.

Owned session preparation now does no binding or asynchronous work. The actual
session is stored and revocation is installed before reply-thread startup and
Binder acquisition. After the Binder wait, selected-network validation and a
one-use epoch claim admit SDK START. Revocation before that boundary sends zero
START; an already-admitted operation remains owned and cancellable. Legacy
headless probe constructors retain their explicit auto-start behavior. Every
owned route's admits() also reads the epoch directly, so delayed cancellation
effects cannot temporarily reopen renderer/Call admission.

A bound service which never received START has a separate authenticated
RETIRE_UNSTARTED receipt and original Binder-death/reply-thread/caller witnesses.
It does not report a fictional SDK disconnect or listener refusal. Unknown
binding retirement retains the slot. The ordinary started-client Stop contract
is retained. Retirement cannot precede outside-lock effects or caller completion.
Local overlap, outside-monitor/fence, pending-binding zero/one Start and exact
unstarted-witness regressions now pass:42 JVM cases,112 host cases, assembly/lint.
The pending-readiness producer case also prevents retirement before its original
caller finishes. The first host preflight found the Nokia absent and performed
no package/file action. The user then reconnected USB. Actual Android
`binding-2`, `ownership-4` and `background-5` completed on the same reassessed APK
`48146060e1ba05c325ef5782f64433e55a754b48d4fa29090f643727ee637e5b`.
The Binder negative sent zero START and positively retired its original bound
resources; the matching case sent exactly one. Both joined the original caller
and reply thread. The ownership case reached zero resources/producers and the
viewer case verified Stop, explicit recovery and predecessor rejection. All
confirmed installations were removed without cleanup errors. The failed
ownership3 HTTPS attempt remains preserved.

pURL's existing TorController keeps lifecycle state on the main thread, and
I2pController captures the original Preparation/connection and rechecks ownership
before queued ACCEPT/RUN dispatch. Those existing owners reinforce the same
principle as Zingo's epoch checks: check the captured operation at its actual
asynchronous dispatch boundary. No Tor/I2P production code was changed.

The brief implementer correction check compared the finished diff with the
revised plan: helper monitors contain no foreign readiness/cancellation work,
retirement covers outside effects and pending producers, original revocation is
installed before binding, and never-started retirement uses its own proof.
Approved preview2 UI and native dependencies remain unchanged. The clean ordinary
APK again matches its earlier hash and excludes diagnostic manifest/DEX/native
markers. See [the final reassessed verification](../../verification/P-061-slice5.md#reassessed-candidate-verification)
for identities and evidence. Independent re-review remains open. Latest-code
actual Wi-Fi-cycle page delivery and numerical battery cost remain unestablished;
the recorded timeouts and DNS2-positive/DNS3-and-DNS4-inconclusive results stand.

### Slice5 independent review round4: APPROVE

Fresh-origin reviewer `/root/p061_slice5_review`, model `gpt-6-astra`, reasoning
effort high, returned **APPROVE** on
`c5219f9438e53c5be7552285d2d74a6931f91dd1`. This is the fourth round for slice5,
following the mandatory reassessment. Both round3 blocking findings are resolved;
no required review check remains open for the excluded feasibility investigation.

The reviewer reran112 host tests and eight focused JVM regressions, verified all42
recorded passing JVM results, and matched the three final phone receipts to their
source/APK hashes. It reproduced registration/revocation completion and pending
producer/effects retirement. It verified the actual held-Binder zero-START case,
the matching one-START case, original Binder/thread/caller retirement and the
same-APK Activity/viewer result. It independently checked ordinary artifact
exclusion and the approved UI source identity. No phone/network access was used
for this review.

The reviewer independently preserved the original sampled DNS bypass and both
later inconclusive observations, historical44,264,542-byte/180.061-second idle
sample, unavailable battery estimate and actual Wi-Fi recovery HTTPS timeout.
Those are investigation findings, not suppressed failures or production admission.
The ticket remains `in-review` because local integration has not occurred. All
five slices have reviewed investigation checkpoints on the same branch/worktree;
no merge, push, product route, backend or phone-wide setup change follows.
