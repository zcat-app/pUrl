---
id: P-063
title: Integrate Nym as an independent clearnet viewer route
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-1-routing-choice
  - ../../SPEC.md#b-2-no-direct-fallback-from-tor
  - ../../SPEC.md#b-3-viewer-controls
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#b-5-routine-network-logging
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
design_refs: []
---

# P-063: Integrate Nym as an independent clearnet viewer route

## Problem and evidence

**Requested outcome, user instruction 2026-11-15:** add an embedded Nym route to
the ordinary pURL application, with functionality comparable to its Tor viewer
for public websites. Direct (clearnet), I2P, Tor and Nym are mutually exclusive
routes. Do not chain Tor through Nym, use a pURL backend or change the phone's
global routing. The user subsequently approved the SPEC amendment and authorized starting
implementation.

P-061 produced an excluded diagnostic, not a selectable production route [E01,
E02, E04]. This ticket targets actual ordinary-app integration. Its first
implementation milestone must open a normal page in pURL through Nym; another
standalone probe is not that milestone. Scripts-off browsing is an intermediate
milestone, not permission to drop the remaining requested viewer functionality.

### Evidence rules and inspected revisions

Current-behavior statements below are tied to executable source, not inferred
from class names, comments or an earlier plan. Proposed behavior and unselected
choices are labelled separately. Source inspection establishes control flow; it
does not establish runtime success, anonymity, cost, availability or a delivery
date. No code-backed calendar estimate is claimed.

- Prototype snapshot: `23126ea78656941a197c709998e9ed0e15a72f63` on
  `codex/p061-nym-slice1`; executable slice5 candidate reviewed at
  `c5219f9438e53c5be7552285d2d74a6931f91dd1`.
- Integration comparison: canonical Android `main` at
  `b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`. Every production source entry in
  the accompanying [evidence manifest](../../verification/P-063-nym-code-evidence.json)
  was byte-compared with that checkout. Other main changes are not authorized
  to be overwritten or replaced by this older worktree.
- Source references and line spans below describe that snapshot. The manifest
  records full-file SHA256 values; recheck them and the active engineering/UI
  instructions before implementation. P-062 is already used by preserved
  bookmark work, so this ticket uses P-063.

### Executable evidence ledger

| ID | Observed behavior and exact source |
|---|---|
| E01 | The diagnostic modules are included by the explicit [init script](../../../scripts/test-nym-prototype.init.gradle#L1), lines1–6. The [diagnostic module](../../../tools/nym-prototype/android/build.gradle#L8), lines8–24 and32–34, has its own package, ARM64 filter and disabled release variant. This is not ordinary-app integration. |
| E02 | [RequestUtils](../../../app/src/main/java/crypto/crab/app/purl/utils/RequestUtils.java#L42), lines42–99, takes a Tor boolean, classifies I2P/onion, and may launch an external browser for ordinary Tor-off visits. [ExplicitVisitActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ExplicitVisitActivity.java#L6), lines6–12, passes `WITH_TOR`. [SharedPreferencesUtils](../../../app/src/main/java/crypto/crab/app/purl/utils/SharedPreferencesUtils.java#L20), lines20–29, persists a boolean with false default. These interfaces cannot encode Nym. |
| E03 | [ViewerDestination](../../../app/src/main/java/crypto/crab/app/purl/utils/ViewerDestination.java#L35), lines35–36,44–45 and103–118, permits ordinary HTTP(S), permits onion only with Tor, and distinguishes I2P. Ordinary classification is not a general public-address safety filter: the classifier also accepts valid IP literals, lines124–136. |
| E04 | [NativeRouteIdentity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteIdentity.java#L8), lines8–45, has only Direct/Tor/I2P policies and distinct generation/endpoint/owner fields. [WebActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L84), lines84–136, also selects only those three routes. |
| E05 | [NativeFormProxyCoordinator](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeFormProxyCoordinator.java#L506), lines506–512 and516–582, handles Direct, Tor and separate I2P refusal/adoption paths; different identities report busy. [NativeRouteRuntime](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteRuntime.java#L88), lines88–94, maps non-I2P identity to Tor or Direct. Merely adding an enum value risks the existing non-Tor Direct branch. |
| E06 | [NativeRouteBroker](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L288), lines288–305, checks destination policy before its connector; its ordinary constructors take a Tor boolean, lines104–122. [NativeRouteConnector](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteConnector.java#L45), lines45–51 and62–90, owns the socket and sends the hostname in SOCKS ATYP3 when using the supplied upstream. Sharing this connector mechanism would not invoke the Tor engine, but its API/messages still need an explicit Nym adaptation. |
| E07 | [WebActivity request creation](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L2629), lines2629–2654, chooses I2P, exact ready Tor client or Direct and checks each redirect/route. [Retained response delivery](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1778), lines1778–1809, preserves response metadata and transfers the existing body. Nym must participate in both gates; replacing only the initial request client is insufficient. |
| E08 | [WebActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L520), lines520–533,643–710 and2189–2246, owns native-form choices, debugger actions and private-viewer JavaScript consent/document transitions. [Archive admission](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L86), lines86–96, requires the current native lease and transport. These are production owners to extend, not features established by the diagnostic. |
| E09 | [App.onCreate](../../../app/src/main/java/crypto/crab/app/purl/App.java#L31), lines31–66, recognizes specific private processes, returns before main initialization for them and rejects any other process. Adding a Nym manifest service alone would reach that rejection. |
| E10 | [Native Cargo manifest](../../../tools/nym-prototype/native/Cargo.toml#L10), lines10–17, pins SDK1.21.6 and verifier/JNI dependencies. [Native start](../../../tools/nym-prototype/native/src/lib.rs#L51), lines51–91, creates one runtime/client attempt, resolves a requester, uses literal127.0.0.1:31561 and reports an ephemeral identity. This does not prove persistent identity/credential handling or an indefinite free-access entitlement. |
| E11 | [Diagnostic service](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L23), lines23–69 and88–95, initializes the verifier, starts/stops off-main and retires its own named process; it also contains controlled-failure hooks. Its [manifest](../../../tools/nym-prototype/android/src/main/AndroidManifest.xml#L1), lines1–13, uses a non-exported private service, two permissions and diagnostic instrumentation. Production must exclude test commands/instrumentation and give the worker its own application initialization path. |
| E12 | [PhoneRoute](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/PhoneRoute.java#L20), lines20–39, installs original revocation before startup. [NymLifecycleSession](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L62), lines62–89 and230–254, separates preparation, Binder acquisition, Start and never-started retirement. [PhoneStartBoundary](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/PhoneStartBoundary.java#L6), lines6–11, performs the post-wait original-epoch claim. Admission already claimed before revocation remains owned/cancellable; this is not a claim that all physical I/O stops at the same instant. |
| E13 | [PhoneControls](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/PhoneControls.java#L19), lines19–48 and58–78, tracks pending producers, performs readiness/cancellation outside its monitor and waits for original effects/callers. [NymGeneration](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymGeneration.java#L9), lines9–45, blocks replacement until original retirement proofs. Porting this code needs production request/body/renderer ownership, not just a timeout. |
| E14 | [ViewerPolicy](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/ViewerPolicy.java#L10), lines10–19, admits exactly two HTTPS/443 hosts. [ViewerHttp](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/ViewerHttp.java#L75), lines75–99, uses bounded GET/HTTP200 buffers. [HeadlessViewer](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/HeadlessViewer.java#L56), lines56–62 and213–232, disables JavaScript/Safe Browsing/cookies and returns intercepted bytes as text/plain. This does not establish arbitrary website rendering, POST/cookies, Safe Browsing or feature parity. |
| E15 | [Prototype native build](../../../tools/nym-prototype/build-native.sh#L9), lines9–16 and30–32, builds/copies aarch64 only; [ordinary app configuration](../../../app/build.gradle#L39), line39, lists arm64-v8a, armeabi-v7a, x86_64 and x86. The source does not establish Nym support on the other ABIs or16KiB devices. |
| E16 | [TorActivity](../../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java#L38), lines38–70, retains a boolean selection, obtains the Tor controller and starts observation conditionally. [ViewerNetworkDisplay](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerNetworkDisplay.java#L24), lines24–35, derives Tor status from transport/lease state. [ArchiveOnlineActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveOnlineActivity.java#L84), lines84–99, freezes child policy but encodes non-I2P choice as a Tor boolean. Each needs explicit Nym handling, including route names. |
| E17 | [PhoneNetworkWatch](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/PhoneNetworkWatch.java#L23), lines23–57, captures and rechecks an original default network/selected capabilities and revokes on loss/replacement. Its controlled-replacement method, lines60–63, is a test operation, not a measured real handover. Do not adopt its experimental Wi-Fi selection as an unapproved production mobile-data policy. |
| E18 | [Slice5 classifier](../../../tools/nym-prototype/run-slice5.py#L58), lines58–89, distinguishes DNS controls/bypass/inconclusive attribution and requires exact selected recovery identity. [Resource driver](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymPhoneProbe.java#L346), lines346–372, runs separate stopped/Nym/stopped windows. These are measurement mechanisms; the observed results are the separate runtime evidence below. |
| E19 / R1 | Exact locked SDK1.21.6 `src/mixnet/client.rs:908–924` calls the core listener starter and returns the client. Core1.21.6 `src/lib.rs:147–155` spawns `serve`; `src/socks/server.rs:66–68` binds fallibly inside it. `nym-task1.21.6/src/spawn.rs:34–39` uses `tokio::spawn`; that task's handle is not awaited by the starter. SDK `src/mixnet/socks5_client.rs:161–162` formats configuration. [Prototype readiness](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L123), lines123–143, lacks a positive listener-bind receipt. [Verified dependency/source evidence](../../verification/P-063-findings-verification.md#r1-listener-ownership-verified) identifies exact bytes and tested counterarguments. |
| E20 / R2 | The [Nym worker](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L23), lines23–97, has explicit command retirement but no parent-death link or destruction hook; reply failure at86 is ignored. The parent's link at [session46](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L46) observes worker death, not the reverse. [I2pPreparationService](../../../app/src/main/java/crypto/crab/app/purl/i2p/I2pPreparationService.java#L65), lines65–76,102–112 and301–306, already has a worker watchdog, parent-Binder death handling and terminal destruction. This proves the missing explicit owner path; actual Android orphan duration remains unmeasured. |
| E21 / R3 | [WebActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1992), lines1992–1994, blocks native loads when scripts are off without consent+ready. Lines1373–1398 release an explicitly consented original POST to Chromium. [NativeFormForwardingTest](../../../app/src/androidTest/java/crypto/crab/app/purl/utils/NativeFormForwardingTest.java#L189), lines189–198, distinguishes that native POST from adapter delivery. [TorContainmentFallbackTest](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/TorContainmentFallbackTest.java#L99), lines99–127, tests missing proxy/document-start support; [TorCoverageTest](../../../app/src/androidTest/java/crypto/crab/app/purl/tor/TorCoverageTest.java#L187), lines187–201, exercises WebSocket/worker/WebRTC paths. These are reusable tests, not passing Nym results. |
| E22 / R4 | [PurlActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L492), lines492–495,534–605 and1595–1611, preserves per-visit/global scope and passes `effectiveTor()` to Browser dispatch. [AboutActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/AboutActivity.java#L460), lines97–98,460–461, uses inherited [TorActivity.visitLink](../../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java#L98). E02's dispatcher therefore governs these actions too. The [entry inventory below](#entry-and-default-consumer-inventory) records remaining callers, including canonical-main Library code whose lines differ in this older worktree. |
| E23 / R5 | [Native warnings](../../../tools/nym-prototype/native/src/lib.rs#L22), lines22–35,47–48 and76–84, are captured in memory and included in a dynamic startup failure string; [service48](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L48) forwards failure details by Binder. [NetworkLoggingTest](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NetworkLoggingTest.java#L85), lines85–112, checks Direct/Tor; lines184–203 use a positive marker and only `Process.myPid()` for log capture. This proves missing Nym/cross-process test coverage, not an observed system-log leak. |

### Runtime evidence, not conclusions obtainable from code alone

[P-061 slice5 evidence](../../verification/P-061-slice5.md), including its final
review section, records the actual Nokia observations and their artifact identities:
one sampled system-resolver bypass, two later inconclusive DNS observations,
44,264,542 own-UID bytes in180.061 seconds of ready idle, unavailable numerical
battery cost, and an actual Wi-Fi recovery admission followed by HTTPS timeout.
The final controlled Binder/ownership/background cells passed on the same APK.
The measurement/classifier code is E18; its existence alone proves none of those
results. These are historical prototype observations, not shipping-app evidence
or claims of network-wide availability. No phone operation was performed to draft
this ticket. Raw endpoint/IP/report data remains in ignored local artifacts.

### Zingo and Stargate: source-backed implementation references

The user explicitly requested both integrations as inspiration. Compare the
relevant existing implementation before inventing another lifecycle/transport
mechanism. Reuse code only when its behavior, dependencies and licence fit; reuse
of a pattern is also valid. Record what is reused/adapted or rejected and the
specific pURL requirement/test explaining a different choice. Neither repository
is a required runtime dependency. The external evidence entries record refs and
symbols; mutable `dev`/`main` references must be rechecked before implementation.

| Reference | Executable evidence | Application to pURL and limits |
|---|---|---|
| Z01: Zingo coordinator | [MixnetCoordinator.ts](https://github.com/zingolabs/zingo-mobile/blob/dev/app/walletBackend/modules/MixnetCoordinator.ts#L78), lines78–107 and219–264: `InFlight` sequences teardown; `draw()` waits for teardown and checks `enableEpoch` around asynchronous startup/attachment. | Adapt sequencing and stale-owner checks to E12/E13. Its reconnect/redraw paths, lines396–438, do not authorize pURL page/form replay or select our lifetime policy. |
| Z02: Zingo Android host | [NymTransportModule.kt](https://github.com/zingolabs/zingo-mobile/blob/dev/android/app/src/main/java/org/ZingoLabs/Zingo/NymTransportModule.kt#L55), lines55–59,108–115 and132–147: reference identity fences death callbacks; the React Native module calls `MixnetProxyHandle.start` and publishes its endpoint. | Inspect bindings and predecessor rejection. This host is not a proof of pURL's Binder wait/worker retirement. Importing its whole module is optional. |
| Z03: Zingo native teardown | [Pinned Rust shim](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/nym-proxy-ffi/src/lib.rs#L534), lines534–554: `stop()` takes proxy/runtime ownership under locks, then starts teardown outside them. Lines218–255 retain a runtime on late/failed disconnect; lines196 and477–483 cap/refuse accumulated leaks. [binding-layer.json](https://github.com/zingolabs/zingo-mobile/blob/dev/binding-layer.json#L2) pins that Rust revision. | Reuse outside-lock teardown and the original-owner fence. The native shim can be evaluated independently of the wallet. Runtime retention does not satisfy pURL's original-process retirement requirement; retain E11–E13 unless an alternative proves it. |
| S01: Stargate route integration | [ProxyServer.java](https://github.com/zcat-app/stargate-v2/blob/main/proxy/src/main/java/app/zcat/stargate/proxy/ProxyServer.java#L328), lines328–333 and412–457: public-web Nym selection uses the Nym endpoint independently of Tor/I2P; SOCKS receives an unresolved target and Nym keeps its setup deadline after handshake success. | Consider explicit route dispatch, remote-hostname delivery and the distinction between handshake and destination response. This is a Netty proxy implementation, not pURL's WebView/OkHttp owner. Its target policy needs separate review before reuse. |
| S02: Stargate runtime boundary | [NymLauncher.java](https://github.com/zcat-app/stargate-v2/blob/main/proxy/src/main/java/app/zcat/stargate/runtime/NymLauncher.java#L22), lines22–29 and45–59, launches an external native child and escalates bounded shutdown. [compose.nym.yaml](https://github.com/zcat-app/stargate-v2/blob/main/compose.nym.yaml#L7), lines7–27, builds a separate Nym service with private volumes/resource limits. | Learn from isolation and explicit stop outcomes. These files describe a container/child-process design, not an Android embedded SDK host. Do not introduce a Stargate server, Docker, its0.0.0.0 listener or phone-wide routing into pURL. |

These references are concrete inspiration, not evidence that either project
solves every pURL problem. The recommended retained private-process adapter is
an adaptation to E09/E11–E13, not a rejection of prior work without comparison.
The evidence manifest records the fetched external content's Git blob hashes and
line spans; the Rust shim also has an immutable commit URL. Recheck source and
licence before copying code. No external repository was modified.

In the current implementation, the Zingo teardown pattern is visible in the
Rust JNI Stop entry: it takes the original transport under the lock and disconnects
outside it. The Android controller checks the original Binder on asynchronous
command failure, and waits for process retirement as well as Binder death before
releasing ownership. This supplies the additional B-2 ownership evidence needed
when a teardown stalls. Stargate's separate route and finite process-lifetime
patterns map to the fixed Nym Visit dispatch and the private worker's own Start
and Stop deadlines. For the approved pURL-managed mode, the broker sends validated
numeric targets through the SDK; Stargate's unresolved hostname handoff is a
different resolution mode. The native Cargo manifest pins the official Nym SDK
and the Android manifest owns the private embedded worker. The wallet module,
external process launcher and Compose service are absent from this integration.
[Original native Stop](../../../app/src/main/nym/src/android.rs#L80) ·
[Binder ownership check](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L196) ·
[Retirement check](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L430) ·
[Fixed Visit dispatch](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L307) ·
[Worker deadlines and modes](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L84) ·
[Pinned SDK](../../../app/src/main/nym/Cargo.toml) ·
[Private service declaration](../../../app/src/main/AndroidManifest.xml#L171)

## Approach and boundaries

**Proposed integration:** keep the existing viewer, request inspector and sole
native proxy coordinator. Add a first-class Nym identity/controller/client and
adapt the reviewed embedded SDK/private-process owner. The route contract must
be explicit at entry, saved state, redirect, Call creation, native connection,
retained body, renderer and archive-child boundaries [E02–E09,E16]. A Nym route
must never be represented by `withTor=false` or by a Tor identity with a different
port [E04–E07]. No Tor/I2P startup is authorized by choosing Nym.

The current request chain is `entry → fixed viewer → native lease + current
transport → adapter/native request → response/body/renderer retirement`
[E02,E04–E08]. The diagnostic chain is `original network/epoch → owned preparation
→ Binder → Start claim → SDK return reported as ready → viewer → original
retirement` [E11–E13,E17,E19]. That diagnostic ready event does not prove the
listener bound successfully. Production readiness must additionally establish
the original worker's successfully bound listener and its live authority [E19].
Join these owners rather than install the diagnostic's separate global proxy
registry beside the ordinary coordinator. The service/Binder interval, pending
Call producers, response streams and actual proxy clear remain separately owned.
Foreign network queries, callbacks and cancellation must not execute while owner
monitors are held [E12,E13].

| Alternative | Proposed disposition and evidence |
|---|---|
| Extend the current viewer/coordinator with a separate Nym route | Preferred: preserves the production metadata/body/consent owners in E07/E08 and adapts transport ownership in E11–E13. This is a design recommendation, not already implemented or runtime-proved. |
| Copy the prototype viewer into production | Reject as the default: E14 concretely removes production functionality and restricts hosts/responses. Its test policies are not production website support. |
| Treat Nym as Tor or as Direct by substituting an endpoint | Reject: E02/E04–E07/E16 encode route-specific startup, destination and client decisions; E05 can choose Direct for an unhandled policy. |
| Replace the viewer engine or import another app's complete host | No demonstrated necessity in this integration map. Reopen only for a reproduced failure of the selected seams, not as an assumed prerequisite. P-061's source comparison remains prior art, not proof of pURL integration. |

**Feature target proposed for acceptance:** public-web navigation and resources,
existing supported redirect/cookie/referrer behavior, scripts-off/on choices with
document-start WebRTC removal, supported body capture, consented native forms,
inspector/debugger and archive capture/export/offline reopen. Archive Links may
open a separately confirmed Nym child once its ownership path is extended
[E07,E08,E14,E16]. Unsupported features must remain visibly unavailable during
intermediate milestones; a feature may be removed from final acceptance only by
an explicit user decision.

**Preserved scope:** local cleaning/bookmarks remain local. Preserve Browser's
actual route-sensitive dispatcher: Tor and special destinations remain in-app;
ordinary Tor-off may launch externally with its existing in-app fallback
[E02,E22]. Nym's treatment at that control requires the explicit decision below.
An externally launched browser owns its networking; it cannot receive authority
for a selected in-app Nym route. No chained routes, VPN service, phone
proxy/DNS settings, backend, Nym live-file delivery, I2P clearnet outproxy or
fingerprint/anonymity guarantee is selected. The user has not requested exclusive
access to the localhost listener; P-061 cross-app borrowing observations do not
authorize diverting another app's ordinary traffic. Reusing the SDK is not proof
of all-DNS/UDP/Safe Browsing containment or indefinite credential-free access.

### First-release decisions and implementation details

The user approved revision 2 on 2026-11-20. The adopted SPEC governs the
first release. The remaining design and verification work follows these choices.

1. **Selection and defaults.** Nym is explicit for one in-app visit. The existing
   Direct/Tor default and destination-required Tor/I2P routes remain in force.
   Specify the exact Clear/Zorro controls and map Browser, About, Raw and
   live-transfer consumers before any shared dispatch changes [E02,E03,E16,E22].
2. **Lifetime and ownership.** A single foreground viewer owns a generation
   on a validated, unmetered app-default network. Recreation retires it. A new
   Start and Load follow the existing ownership and retirement checks. Select
   the listener and parent-death mechanisms and prove original retirement
   [E05,E12,E13,E17,E19,E20].
3. **Destination admission.** Apply B-1's HTTPS/443 public-hostname policy,
   [deployment qualification](#requester-deployment-evidence) and conditional
   native-path checks. E03 covers a broader parser and E14 covers only two
   prototype hosts. Prove both traffic paths with the actual requester and provider.
4. **Identity and limits.** The contract uses an ephemeral identity and explicit
   retry after retirement. Select and validate the finite startup, connection,
   response and retirement limits. The prototype's values in E10 describe its
   test configuration.
5. **Compatibility and disclosure.** Qualify the initial ARM64 release cells
   and preserve existing app compatibility. Verify scoped DNS, idle-data and
   battery observations, the Safe Browsing setting and the disclosure in B-13
   [E14,E15,E18].

The adopted [SPEC](../../SPEC.md#b-1-routing-choice) records the four fixed
routes and the Nym requirements in B-1 through B-5 and B-13. The
[reviewed proposal](../../design/P-063-nym-spec-amendment-proposal.md) preserves
the exact text presented for approval. Follow the active UI design rules and
obtain approval of the resulting Clear/Zorro previews before implementation
review.

### Entry and default consumer inventory

This is the observed baseline, not a chosen new preference schema. Determine and
record the proposed Nym outcome for each affected row before changing dispatch or
defaults. A missing/unknown value must not accidentally coerce Nym into `false`.

| Entry/consumer | Executable baseline | Required decision or preservation check |
|---|---|---|
| Cleaning Viewer and Browser, both skins | `PurlActivity:492–495,534–605,1595–1611` [E22]: explicit viewer intent versus shared Browser dispatcher; `zorro()` chooses per-visit selection, otherwise the route choice writes the global boolean. | Preserve the existing scope of each skin. Explicitly decide Nym's control/default/Browser outcome. Check forced onion/I2P behavior separately. |
| Shared Browser/About web dispatcher | `RequestUtils:42–68` [E02]; `AboutActivity:97–98,460–461` and `TorActivity:98–99` [E22]. | Keep legacy Direct/Tor/special-destination outcomes. Specify whether/how About and Browser can select Nym; never lose a selected Nym route into an external launch. |
| Visit | [VisitActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L61):61–65,268,295–302 reads the global default and passes its explicit next-visit boolean to `viewerIntent`. | Retain next-visit scope and destination-required routing. No route engine starts just from selecting/reading a value. |
| Saved links and editor Preview | [AddressRecycleAdapter](../../../app/src/main/java/crypto/crab/app/purl/ui/addressbook/AddressRecycleAdapter.java#L295):295 and [AddressBookDetailActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/addressbook/AddressBookDetailActivity.java#L275):275 call default `viewerIntent`; `TorActivity:38–52` [E16] supplies saved Tor choice on viewer creation. | Define the Nym/default outcome without rewriting stored URL/bookmark records or altering the editing-first entry. |
| Settings and main initialization | [SettingsActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/SettingsActivity.java#L110):110,234 writes/reads the boolean; `App:82` [E09] passes it to client construction. | Select representation/migration explicitly. Initializing clients or reading a default must not become consent to start Nym or fetch a page. |
| Library Raw and live transfer | Canonical main `b358e34...`, `PrivateLibrarySession:113,545`, has separate reads of the same boolean for `rawTor` and `liveTor`. Exact canonical source hash and retrieval command are in [the verification record](../../verification/P-063-findings-verification.md#r4-entry-and-default-consumers-verified). | Decide Raw archive-child Nym/default behavior. Preserve the existing Direct/Tor live-transfer contract; this ticket does not enable Nym transfer or silently reinterpret the old preference. |

Migration checks cover legacy absent/true/false, any selected new representation,
invalid/unknown values, stale defaults, explicit per-visit override and recreation.
Test actual entry outcomes, not only stored enum/boolean values. The `isAppUseTor`
call-site inventory is recorded with the verification evidence; re-run the source
search on the integration base so newly added readers are not missed.

### Engineering gates confirmed by source verification

**Original listener [E19].** Before production route admission, select a mechanism
that reports successful bind and live listener authority from the original worker.
The pinned SDK interface used by the prototype returns no such bind result.
Evaluate its actual source/API before selecting a minimal source-built readiness/
termination hook or a proved equivalent; document the exact dependency delta.
Do not promise an existing API provides this capability. An address string,
free-port check, stage4, Binder identity or SOCKS greeting is insufficient alone.
Tie late success/failure/termination to the original epoch; both adapter and native
gates remain closed without current positive proof. SDK connection, listener bind,
and successful remote destination delivery are separate observations.

**Worker/parent ownership [E20].** Define parent claim/death handling before SDK
work and independently bounded cleanup of an unclaimed/abandoned binding. Reuse
the I2P worker's Binder-death/watchdog/destruction pattern where appropriate;
do not copy its unrelated router/network/storage policies or assume permission
for phone process/file inspection. Specify the original worker's terminal action
when its parent disappears while binding, starting or ready, and a fresh-parent
reconciliation rule that blocks a successor until original retirement is proved.
Android may destroy or retain a service/process; no unmeasured OS timing is a
cleanup guarantee. This is separate from the open normal background/sharing policy.

**Logging [E23].** Preserve B-5 for normal Nym request/start/failure paths in debug
and release. Keep sensitive dynamic details out of routine system diagnostics
across native code, Binder callbacks and main-process handling, while retaining
the permitted in-app inspector. Define the allowed failure presentation before
porting diagnostic strings. Verify positive log-observation controls separately
for the main and original Nym-worker processes on an authorized disposable
emulator; never infer worker coverage from a main-PID-only capture.

## Implementation and test plan

Implementation status and completed checks are recorded below. Reconcile the
source snapshot with the selected integration base first; P-061 is reviewed but not merged. Reuse its
reviewed code selectively, keeping its controlled failures, fixture limits and
instrumentation out of the normal APK. Do not merge an older whole application
over current main. Record the selected code identities, approved decisions and
Z01–Z03/S01–S02 reuse/adaptation decisions. For a new failure, compare the matching
prior-art path before adding a workaround; justify divergence with the reachable
pURL failure and a discriminating test, rather than a general preference.

**P-061 baseline for the first milestone.** Reuse the verified Start, Stop,
recovery and revocation-before-Start behavior. Slice 3 observed cancellation,
original SDK retirement and explicit recovery on the Nokia. Slice 5 observed
zero SDK starts when revocation won the service-binding race and exactly one
for the matching owner. The first milestone ports these owners into ordinary
pURL and checks them there. Its two additional lifecycle requirements are
positive proof that the original SOCKS listener bound successfully and
worker-owned retirement if the parent process dies [E19, E20].
[Slice 3 results](../../verification/P-061-slice3.md#final-run-observations) ·
[Slice 5 results](../../verification/P-061-slice5.md#reassessed-candidate-verification)

1. **First integrated milestone: an ordinary-app Nym visit.** After the dependent
   decisions/spec/UI approval, add reproducible native build integration, the
   explicit private-process App branch, production service/controller and a fixed
   Nym viewer entry. Extend identity/runtime/coordinator/client selection together,
   including saved-state checks, actual route status and the original-listener/
   worker-parent gates above. Satisfy [qualification for the selected B-1 resolution mode](#app-only-alternatives-if-deployment-qualification-remains-unavailable)
   before the first live page. Use the current normal viewer to render a real
   non-allowlisted public page with subresources, initially scripts off.
   Prove actual intercepted delivery, matching native route ownership,
   and native refusal while scripts/form consent remain off [E21]. Positive native
   delivery is a milestone2 gate, not claimed from an intercepted HTML/image load.
   Unavailable SDK, absent/stale/failed bind proof, stale owner or proxy conflict
   must refuse before connection. Test proxy-override unsupported refusal here.
   No replacement test app counts as this deliverable.
2. **Viewer controls and content fidelity.** Extend the current script consent,
   WebRTC controls, capture matching, native forms, request scope/debugger,
   redirect metadata/handoff and cookie/referrer gates to the Nym identity. Exercise
   actual HTML/resources and original POST bytes, not only IP text. Require an
   explicitly consented scripts-off original native POST with independently
   attributed destination receipt and zero adapter reconstruction, alongside
   separate adapter delivery evidence. Without document-start support, keep scripts
   off with its explanation. With scripts on, adapt ready/unavailable WebSocket,
   worker and WebRTC observations; page success is not native-path proof [E21].
   Prove STEP,
   DROP, RUN, explicit reload, cancellation, stale retained bodies and no automatic
   resend. Add B-5 main/worker normal-request and synthetic-failure observations
   for debug/release on an authorized disposable emulator [E23]. Settings/consent
   remain effective; unhandled policy must never select
   Direct, Tor or I2P [E05,E07,E08,E14].
3. **All agreed entry/archive surfaces.** Connect the approved selection/migration
   to the complete entry/default inventory, including About and Browser;
   preserve editor-first incoming links and the selected route-sensitive Browser
   behavior. Preserve unrelated live-transfer defaults. Extend capture, sealed
   export/offline reopen and
   confirmed archive-child ownership to Nym. A local import must not start any
   engine; different-route entry must obey original renderer/clear/conflict
   barriers. Update route-specific status, names, help and all four locales.
4. **Production acceptance and integration.** Exercise the selected lifetime across
   Stop, background, rotation, parent/process loss, pending Binder, active Call/body,
   network loss/replacement and user-operated VPN changes. Independently observe
   original worker/listener retirement after parent loss while unclaimed/starting/
   ready, and fresh-parent refusal of replay or a premature successor [E20].
   Require actual
   integrated recovery page delivery after a real network cycle; prototype
   admission-plus-timeout does not pass that gate. Repeat bounded data/battery/DNS
   measurements on the integrated artifact, validate the selected compatibility
   cells and ordinary release packaging, obtain independent review and integrate
   only the reviewed result. Preserve all failed/inconclusive attempts.

## Acceptance

- [x] The user's approval of the revision 2 SPEC amendment is recorded and its
      wording is adopted.
- [ ] Resulting UI previews are approved and the shipped behavior follows the
      selected lifetime, default, destination and compatibility policies.
- [x] Zingo/Stargate comparison records the inspected source revisions, applied
      patterns and differences with links to the pURL implementation.
- [ ] Ordinary pURL offers distinct Direct, I2P, Tor and Nym routes. Every visit
      retains exactly one admitted route; no chaining, route substitution or
      automatic external fallback. Nym entry never starts Tor/I2P.
- [ ] Fix the requester and resolution mode for each generation. For
      requester-managed resolution, verify [deployment enforcement](#requester-deployment-evidence)
      at the actual dial. For pURL-managed resolution, qualify the authenticated
      resolver, the exact numeric encoding and the controlled requester dial
      under B-1. Missing, expired or invalidated mode evidence closes admission
      for intercepted and native requests.
- [ ] A normal public page and its actual resources render through Nym in the
      production viewer. Adapter and native paths share the exact current session;
      all app-controlled targets/hops satisfy the selected public-web policy.
- [ ] Production readiness includes positive successful bind/lifetime proof from
      the original worker; delayed/failed/stale/missing proof admits neither
      adapter nor native traffic. An answering port alone grants no route.
- [ ] Parent-loss and abandoned-binding retirement have a worker-owned path and
      independent unclaimed/starting/ready evidence. A fresh parent reconciles
      its predecessor before any successor; process/Activity loss replays no visit.
- [ ] Waiting/failed/stale/unretired Nym owners refuse new requests. Pending Binder
      revocation, concurrent registration/revocation and original retirement tests
      retain the P-061 zero/one-Start and effects/caller fences after porting.
- [ ] Agreed script/form/body/inspector/debugger/redirect/cookie/referrer features
      work on Nym without silently disabling existing settings or replaying work.
- [ ] Scripts-off/no-consent native traffic refuses; explicitly consented native
      form delivery has independent proof. Missing proxy override refuses online
      loading; missing document-start support keeps scripts off. Applicable
      scripts-on native WebSocket/worker/WebRTC ready/unavailable cases are recorded.
- [ ] Agreed cleaning/Visit/bookmark/archive paths select and retain Nym correctly;
      offline import starts no engine and archive-child return/recovery is local
      until another explicit online action.
- [ ] Selected background/network/Stop policy has actual integrated device evidence,
      including a recovered page after real network loss, no-replay and failed
      proxy-clear/retirement refusal. Existing Direct/Tor/I2P behavior regresses neither.
- [ ] Native source/dependencies, verifier, supported ABI/API/page-size matrix and
      release artifacts are verified. Diagnostic packages, commands and fixture
      policies are excluded. Unsupported cells remain explicit limitations.
- [ ] DNS results, idle cost, battery evidence and platform-service routing limits
      are reported honestly for the actual integrated artifact. Other apps' routing
      and the user's VPN/network settings are not changed by pURL.
- [ ] Complete entry/default migration cases preserve both skin scopes, Browser/
      About dispatch, Raw archive-child ownership and existing live-transfer routes.
      Unknown values cannot turn selected Nym into Direct/external routing.
- [ ] B-5 debug/release checks have synthetic positive controls for both main and
      original Nym-worker processes; request/start/failure paths preserve routine
      log privacy and the permitted in-app inspector.
- [ ] Focused checks, real user-flow tests, approved native UI previews, independent
      fresh-context Astra/high review and local integration are recorded.

## Verification

**Ticket preparation only:** code inspection and source comparison; check local
links, evidence hashes/line bounds, generated topic index and the documentation
diff. No build/device test or integration success is claimed for P-063.

Preparation checks on2026-11-15 passed:41 local links and referenced spec anchors,
33 local code hashes/line bounds, seven external source identities/spans, the
historical evidence-document hash and idempotent topic-board generation. All15
cited production files matched both the canonical main commit and its current
checkout. The documentation diff contains no production source or SPEC changes.

| Risk | Planned discriminating verification |
|---|---|
| An unhandled Nym value reaches a Direct/Tor branch [E02,E04–E07] | Exhaustive route/destination and invalid/missing/saved-state cases; controlled connector counters show zero wrong-route dials/start calls. Test adapter/native paths, redirect, form, retained response and archive child. |
| An exit-policy reply or old requester identity is mistaken for current dial enforcement | Verify the [deployed requester](#requester-deployment-evidence) and independent dial evidence for public, disallowed, changed and mixed answers. Exercise missing, expired and invalidated evidence and selection of a different recipient. Observe refusal on both app paths before a destination request. |
| An answering endpoint is mistaken for the original SDK listener [E19] | Current successful, delayed, failed and stale original binds; occupied endpoint and listener termination. Require original-worker successful-bind/lifetime evidence, then separate adapter/native gates; a greeting or port precheck must not pass. Record mechanism/source deltas before claiming this gate implemented. |
| Parent disappears before it can clean up [E20] | Observe an unclaimed/abandoned, starting and ready worker on an authorized disposable target; require independent original retirement and new-parent reconciliation. Stop commands and service destruction/parent death are separate causes. No successor or replay before proof. |
| Native positive scheduled before its consent path [E21] | M1: production scripts-off/no-consent native refusal plus actual adapter delivery and current lease. M2: explicitly consented original native POST/destination and independent adapter receipt, provider proxy/document-start fallback, ready/unavailable WebSocket/worker/WebRTC observations. Do not enable fixture-only bypasses. |
| A legacy consumer reinterprets the new default [E22] | Run every row in the entry inventory with absent/true/false legacy preferences, unknown new values, stale/recreated state and explicit per-visit overrides in both skins. Observe Browser/About/Raw dispatch and unchanged live-transfer routing; enum roundtrip alone is insufficient. |
| Routine diagnostics disclose dynamic data or worker logs go unobserved [E23] | Authorized disposable-emulator debug/release synthetic request, native/verifier/start and main/Binder failure markers; independent positive capture controls for main and original worker. Preserve inspector operation; report native/OS/page-console limits separately. No Nokia log access is authorized. |
| Reusing the diagnostic hides missing production behavior [E14] | Normal HTML, styles/images, cross-host resources and redirects with original response metadata; real POST/body/cookie/referrer cases. Preserve existing suite semantics. |
| Stale asynchronous Start or deadlock [E12,E13] | Port [PhoneStartBoundaryTest](../../../tools/nym-prototype/android/src/test/java/crypto/crab/app/purl/nymprobe/PhoneStartBoundaryTest.java) and [PhoneOwnershipOverlapTest](../../../tools/nym-prototype/android/src/test/java/crypto/crab/app/purl/nymprobe/PhoneOwnershipOverlapTest.java); repeat pending-Binder zero/one-Start against the production service, plus blocked readiness/effects/producer retirement. |
| Shared WebView proxy crosses routes [E05] | Direct↔Nym, Tor↔Nym and I2P↔Nym conflicts; current-renderer membership, stale callback, delayed/failed clear and actual destroy ordering. Never infer isolation from a successful intercepted GET. |
| Lost forms, premature handle release or debugger replay [E07,E08] | Adapt applicable body-capture, native-form, request-debugger and retained-handoff tests; Stop/loss while a body is retained or a request is paused must dispose the original and require fresh user action. |
| Archive entry/export grants unintended routing [E08,E16] | Actual capture/export/offline reopen, provider cancellation, confirmed Nym child and explicit local return/recreation; no import-triggered route startup or automatic page replay. |
| Lifetime/cost assumptions [E17,E18] | Selected background/metered/VPN/network matrix; real user-operated network loss and successful explicit recovery. Compare actual idle/stopped windows; an unsupported/full gauge remains unavailable, not zero. |
| DNS/Safe Browsing overclaim [E14,E18] | Mechanism-specific calibrated resolver controls and retained inconclusive outcomes under separately approved endpoints; retain Safe Browsing setting and document unmeasured service paths. No packet capture/VPN/other-app inspection implied. |
| Build or unrelated route regression [E01,E09,E15] | Ordinary debug/release assembly, affected lint/JVM tests, minimum/current Android and selected ABI/page-size cells; production process startup and source-built native loading. Repeat applicable Direct/Tor/I2P regression/device cases after shared changes. |

Use the checked-in wrapper and resource-aware local runner described by the active
repository guide. Do not invent new runner modes. Exact commands/method filters
and endpoint disclosures belong to the implementation plan after source/matrix
selection. Nokia authorization is per run. The recorded approvals cover their
named disposable packages, instrumentation or reports and cleanup. New Nokia
access, including any Logcat capture, requires specific user authorization.

## Review and completion

Implementation is in progress in the P-061/P-063 worktree with
[Android System WebView](#continue-with-purls-android-webview). Disposable
Nokia builds passed [Wi-Fi recovery](#corrected-nokia-wi-fi-recovery-passed),
[logging](#approved-nokia-logging-and-idle-data-checks),
[idle-data](#corrected-nokia-idle-data-result-and-ordinary-release),
[controlled native forms and WebSocket checks](#approved-nokia-native-forms-and-secure-websocket-checks),
and [public HTTPS and WSS on one session](#public-https-and-native-websocket-on-the-same-nokia-nym-generation).
Separate [directory-check builds](#exit-selection-and-directory-check-implementation)
passed Start, Load and Stop with two exits through Quad9. The Android 16
emulator and the [approved Nokia retry](#approved-combined-nokia-retry)
both passed the combined Settings default and session override flow with
a public Load through each exit. The
[approved release-candidate test](#approved-supported-device-release-test)
also passed the combined adapter, form-prompt and public WSS flow on
the Nokia. Each result applies to its exact artifact and scope. The
tested admission is [applied in the P-063 worktree](#ordinary-nym-admission-applied)
and the ordinary unsigned build passes packaging.

The approved design is [implemented in Settings and Start](#implemented-exit-picker).
The initial independent picker review returned REWORK. The owner approved
the resulting short-ID previews, and the [independent re-review](#independent-short-id-picker-re-review)
approved that revision. The bounded inline Details and Start-time directory
checks also have recorded Astra approvals. Keep this ticket open until the
ordinary release, selected acceptance checks and local integration are
verified. Release and publishing are separate actions.

The owner approved the [current Entry and Exit picker revision](#implemented-odd-node-stripes-by-country)
after the native visual checks. The [independent review](#independent-review-of-the-approved-odd-row-pickers)
approved the six-file UI diff. The [approved Nokia recheck](#approved-nokia-entry-recheck-with-odd-row-pickers)
passed Start, Load and Stop for both Automatic and manual Entry. The
unavailable Entry check stopped at an assertion about the preceding
renderer’s displayed request count. The [focused Nokia follow-up](#focused-nokia-unavailable-entry-result-2026-11-23)
passed that refusal with the same app APK and the revised companion.

### Independent plan review — REWORK, 2026-11-15

At the user's request, fresh-context agent `/root/p063_plan_review`,
`gpt-6-astra`, reasoning effort high, reviewed
`d721d45fc24adb914e38d9613898eb18fa1aa79b` and returned **REWORK** for plan
readiness. It recommends retaining the existing viewer/coordinator direction,
with five required corrections: positive original SDK listener provenance;
worker-owned parent-loss/abandoned-binding retirement; reachable production
native-path tests in the milestone sequence; full Browser/About/legacy-default
consumer mapping; and B-5 debug/release logging checks across both processes.

See [the review record](../../verification/P-063-plan-review.md) for source/line
evidence, counterexamples, correction criteria, code-backed reuse options and
dependency checksums. The reviewer independently verified the source manifest
and inspected exact pinned SDK source; it performed no implementation, build,
device test or phone access. All five findings were unaddressed at that reviewed
snapshot. This historical review record does not approve a revised plan.
Status remains pending; no production or SPEC changes were made.

### Source verification and authorized plan corrections — 2026-11-15

The user then requested implementer verification of each finding and ticket
correction only where real. All five were verified as plan gaps by reading actual
SDK/application/test paths and checking the cited guards. See [the proof and
disposition record](../../verification/P-063-findings-verification.md).
R1 is a missing successful-bind/lifetime guarantee; R2 proves missing worker-side
cleanup ownership, with actual Android retirement still to measure; R3 is a
reachable-action/milestone mismatch; R4 corrects the Browser baseline and missing
preference consumers; R5 proves missing logging coverage, without claiming an
observed leak. The updated E19–E23 evidence, engineering gates, entry inventory,
milestones, acceptance and risk tests incorporate those verified corrections.

### Independent plan re-review (2026-11-20)

Fresh-context reviewer `/root/p063_plan_review_round2` ran on Astra 6.2
(`gpt-6.2-astra`) at high reasoning effort. It returned **APPROVE for plan
readiness** on `777a8b868adbc8a1bd352c80f2420fc7b9c01e8d`.
The reviewer confirmed all five earlier findings were addressed in the plan and
found no further blocker. The pending proposal still lists the product
decisions, listener mechanism selection and integrated runtime checks.
See the [second-round record](../../verification/P-063-plan-review.md#second-independent-review)
for code citations and the optional scripts-off fixture refinement.

### Independent review of the proposed SPEC wording (2026-11-20)

Fresh-context reviewer `/root/p063_spec_proposal_review` ran on Astra 6.2
(`gpt-6.2-astra`) at high reasoning effort. It returned **REWORK** on the
[SPEC proposal](../../design/P-063-nym-spec-amendment-proposal.md) at
`2bc5f50`, blob `5db392007e654dbea2def5b62b2ecd694b0e55c8`. It supported the
four-route design, the foreground validated/unmetered effective-network choice
and the first milestone's reuse of P-061. The approval of the integration plan
applies to its reviewed snapshot. The disposition of the wording findings
follows below.

| Priority | Finding and requested correction |
| --- | --- |
| High | **Public-address enforcement must cover the requester actually selected.** The prototype discovers a requester on each Start. Evidence covering requester A alone cannot authorize a session using B. Require verified enforcement for each eligible requester or an independently verified common policy. Keep admission closed when coverage is unknown. Test selection changes and disallowed resolved addresses without phone-side destination DNS. If no deployment can establish the selected policy, return the policy decision to the user. [Requester selection](../../../tools/nym-prototype/native/src/lib.rs#L68) |
| High | **Name the native HTTPS and URL-userinfo boundary.** The broker receives address and port, while the consented native POST returns to Chromium. State which URL-aware controls check scheme and credentials, and how the native path enforces TLS. Verify valid TLS and controlled downgrade, certificate and credential-bearing redirect refusals as applicable. Keep a feature unavailable if a promised restriction cannot be proved. Preserve B-3/B-6's native-form exceptions. [SOCKS target parser](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L258) · [Native POST handoff](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1373) |
| Medium | **Choose the rotation behavior.** The reviewer recommends retiring Nym on configuration recreation, requiring new explicit Start and Load, and preserving consent only for the same logical viewer as applicable under B-3. Distinguish a transient dialog or pause from actual viewer loss. A bounded reattachment policy would need its own explicit terms. Test rotation during startup and when ready, and distinguish restored same-viewer consent from a fresh viewer. [I2P configuration retention](../../../app/src/main/java/crypto/crab/app/purl/i2p/I2pVisitActivity.java#L150) · [B-3 consent](../../SPEC.md#b-3-viewer-controls) |
| Medium | **Qualify recovery by ownership of the original snapshot.** Offer explicit local recovery only while the parent still owns the original bytes. Follow B-4's Import-again path after loss of an ordinary import receipt. Preserve kept Raw item ownership. Test child failure with an owned snapshot separately from parent process loss, including refusal of automatic provider reopening or visit replay. [Process-local snapshot retention](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L209) · [Import-again path](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L563) |

The reviewer also suggested replacing “unverified exit” in the status paragraph
with “unconfirmed worker termination” where that is the actual reason. It checked
the draft identity, documentation diff and three archive and five source hashes
against the locked dependency evidence. The review used source inspection and
did not produce implementation or runtime results.

### Proposed SPEC wording verification and second review (2026-11-20)

Source verification confirmed all four findings. The prototype selects a
requester on each Start and passes its identity to the SDK client. The SOCKS
broker parses address and port, while the existing native form path hands the
original POST and its redirects to Chromium. pURL saves viewer consent
separately from the worker, and an ordinary import's exact-byte authority lives
in its process-local retained object. [Requester selection](../../../tools/nym-prototype/native/src/lib.rs#L68) ·
[Broker](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L258) ·
[Native redirect test](../../../app/src/androidTest/java/crypto/crab/app/purl/utils/NativeFormForwardingTest.java#L427) ·
[Consent state](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L863) ·
[Snapshot authority](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L209)

Fresh-context independent reviewer `/root/p063_spec_proposal_round2` ran on
`gpt-6.2-astra` at high reasoning effort and returned **APPROVE FOR
PRESENTATION** on `b74af5c3813b8f1f34a3b9e1aca533abbf269de1`, proposal blob
`669f5623854be8419e03e4b380d091305e5b7b43`. It found all four issues
resolved in the proposed wording and no remaining blocker to presenting it:

- Each selected requester needs evidence covering public-address checks at
  the destination dial, including changed or mixed resolution results.
- The native capability gates require browser/provider URL and TLS evidence,
  including refusal of cleartext on port 443, invalid certificates and embedded
  URL user information on the applicable browser-handled paths.
- Configuration recreation retires both starting and ready generations and
  requires a fresh Start and Load. B-3 consent remains scoped to the same viewer.
- Exact-byte archive recovery uses retained authority. Loss of an ordinary
  import receipt uses Import again and kept Raw ownership follows B-4.

The optional editorial suggestion was to state same-viewer consent survival
in its own sentence. The proposal retains the exact wording Astra reviewed,
including its requirement to verify restored same-viewer consent. Astra checked
22 local references, the documentation diff and three locked crate archives
and five source files. The reviewer confirmed the relevant SPEC sections
match the canonical checkout. This verdict concerns the proposal. Adoption
requires the user's separate approval. Production requester, provider,
worker retirement and other integrated checks remain release requirements.

### User approval and SPEC adoption (2026-11-20)

The user approved the reviewed revision with “ok, astra approved lets move on
with this and approve it”. The adopted requirements come from
`b74af5c3813b8f1f34a3b9e1aca533abbf269de1`, proposal blob
`669f5623854be8419e03e4b380d091305e5b7b43`. The approved paragraphs were
inserted into B-1, B-2, B-3, B-4, B-5 and B-13, with the corresponding
updates to the route lists and archive choice. The proposal file preserves
the reviewed snapshot. [Adopted SPEC](../../SPEC.md#b-1-routing-choice)

The first implementation milestone is the ordinary-app
Nym visit using P-061's verified lifecycle baseline, with the listener and
parent-loss gates from the reviewed implementation plan.

### Implementation start and requester qualification

The user authorized starting P-063. The existing Nym worktree incorporates
canonical main `b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d` in merge `f433147`.
All 33 local evidence files match their recorded hashes. The 15 entries with
canonical hashes also match canonical main. The merged production tree matches
main. Nym remains an explicit per-visit choice for eligible destinations. The
in-app Open/Visit flow in both skins is the selection surface. Browser, About
and default-only callers retain their existing dispatch, so this milestone
requires no preference migration. The actual Clear/Zorro controls still need
their own previews and approval.

#### Requester deployment evidence

B-1 requires public-address enforcement at the actual destination dial for the
selected requester. P-061 discovered a candidate and connected to its exact
identity. Its successful HTTPS requests establish delivery. In the pinned
requester source, `allow_local_ips` comes from local configuration. The filter
checks the initial resolved addresses and returns a boolean. The proxy passes
the original destination string to `TcpStream::connect`. The exit-policy query
returns `enabled: true`, the upstream URL and the rule set. The tunnel manager installs
its firewall hook on the `FORWARD` path for WireGuard and TUN interfaces. To
use such controls as evidence for the requester, verify that they also constrain
TCP generated by the deployed requester process. The cited source describes
these code paths. Qualifying a live requester requires deployment evidence.

- [B-1](../../SPEC.md#L196)
- [P-061 requester selection](../../../tools/nym-prototype/native/src/lib.rs#L68)
- [P-061 delivery results](../../verification/P-061-slice4.md#corrected-run9-observations)
- [Nym requester configuration and filter](https://github.com/nymtech/nym/blob/815ce20a7937947cb0d0fba8528acff76dd0a1f6/service-providers/network-requester/src/request_filter/exit_policy/mod.rs#L43-L123)
- [Nym requester handoff](https://github.com/nymtech/nym/blob/815ce20a7937947cb0d0fba8528acff76dd0a1f6/service-providers/network-requester/src/core.rs#L481-L508)
- [Nym connection construction](https://github.com/nymtech/nym/blob/815ce20a7937947cb0d0fba8528acff76dd0a1f6/service-providers/network-requester/src/core.rs#L383-L390)
- [Nym requester TCP dial](https://github.com/nymtech/nym/blob/815ce20a7937947cb0d0fba8528acff76dd0a1f6/service-providers/network-requester/src/socks5/tcp.rs#L27-L33)
- [Nym requester policy query](https://github.com/nymtech/nym/blob/815ce20a7937947cb0d0fba8528acff76dd0a1f6/service-providers/network-requester/src/core.rs#L534-L543)
- [Nym tunnel-manager exit hooks](https://github.com/nymtech/nym/blob/815ce20a7937947cb0d0fba8528acff76dd0a1f6/scripts/nym-node-setup/network-tunnel-manager.sh#L1080-L1108)

The [Zingo shim](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/nym-proxy-ffi/src/lib.rs#L360)
uses the local SOCKS endpoint for its health check. [Stargate's proxy](https://github.com/zcat-app/stargate-v2/blob/main/proxy/src/main/java/app/zcat/stargate/proxy/ProxyServer.java#L412-L448)
passes an unresolved target to its configured SOCKS path. Those paths do not
qualify a Nym requester at the actual dial for pURL. The lifecycle and dispatch
patterns remain candidates for reuse.

Seek evidence for one existing public deployment first so pURL can keep the
SDK path proved in P-061. Record the exact recipient, or verifiable membership
of a class with common enforcement, and the deployed binary and effective
settings that carry the checked address through to connect. An independently
verified egress control on the requester process can also establish enforcement.
Record the covered address families, candidate and retry behavior, evidence
validity period or update signal, and the identity, binary, configuration or
policy changes that invalidate coverage. Require independent observation at
the actual dial in an authorized controlled fixture, with a public positive and
disallowed, changed and mixed answer cases. A code review of an upstream version
cannot bind those results to a deployment. The evidence record must establish
that connection to the exact deployed identity or verified class. pURL operates
no requester of its own.

Verify evidence at each Start. On loss of coverage, close admission on both
viewer paths and retire the generation before an explicit retry. A record
whose current coverage cannot be determined keeps the route unavailable.
The current pURL policy is an empty identity set, checked in the parent and
worker. Adding a recipient string alone would leave evidence invalidation
unimplemented. Keep the set empty until deployment evidence and the checks
that enforce current coverage are in place.
[Requester policy](../../../app/src/main/java/crypto/crab/app/purl/nym/NymRequesterPolicy.java#L8) ·
[Parent Start](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L77) ·
[Worker Start](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L102)

**Public evidence checked on 2026-11-20.** The `2026.21-hanoi` stable tag,
`2026.22-istanbul` prerelease tag and `develop` all have identical requester
filter and dial blobs (`61e15ca4382671e6a17d4a6c80b2779560aa235e` and
`4e9b0fea8b40e28071857f4ee19d5558a7d1092e`). Nym's developer guide describes
the common exit policy and how to pin a requester. The SDK's described-node
requester record has an address and `uses_exit_policy` flag. The SDK combines
that address with node identity, performance and country for selection. Those
inputs can identify a candidate and its policy family. Qualification still
needs evidence for the effective enforcement of a deployment.
[Stable source](https://github.com/nymtech/nym/blob/nym-binaries-v2026.21-hanoi/service-providers/network-requester/src/socks5/tcp.rs#L27-L33) ·
[Prerelease source](https://github.com/nymtech/nym/blob/nym-binaries-v2026.22-istanbul/service-providers/network-requester/src/socks5/tcp.rs#L27-L33) ·
[Exit guide](https://nym.com/docs/developers/exit-security) ·
[Requester record](https://docs.rs/crate/nym-api-requests/1.21.6/source/src/models/described/type_translation.rs) ·
[SDK selection](https://docs.rs/crate/nym-sdk/1.21.6/source/src/mixnet/socks5_discovery.rs)

**Next external dependency.** Obtain deployment evidence from Nym Developer
Relations or an operator. Draft for [Nym Developer Relations](https://nym.com/contact),
pending authorization to send:

> pURL is embedding Nym SOCKS5 for selected HTTPS visits inside its Android
> viewer. We can pin a Network Requester recipient. Is there a public
> requester, or a documented class of requesters, that enforces public IP
> destinations at the outbound TCP connection after DNS resolution? Could you
> share the exact recipient or how to verify class membership, the deployed
> configuration or requester-process egress controls, evidence for IPv4 and
> IPv6 as supported, and how clients would learn when that coverage changes?
> A source or deployment reference that we can verify would help us qualify
> the route.

**Next local slice.** Prepare Clear and Zorro previews for Home Visit and the
Cleaning editor's in-app Open action. Both currently enter `RequestUtils`
through Direct/Tor selection. Give the explicit Nym action its own fixed-route
entry. Show the exact URL and pre-Start disclosure required by B-1. Reuse the
I2P viewer's separation of Start and Load, with the Nym controller and its
original renderer lease as the owners behind those actions. The current empty
policy allows a real local acceptance check for Cancel and Start refusal before
worker binding or destination dispatch. Also verify that refusal causes no
Direct, Tor, I2P or external launch and no automatic retry. Show the resulting
previews for approval before independent UI review. Live Start, Load and Stop
need a qualified deployment and the production runtime checks. If deployment
evidence cannot be obtained, bring the two alternatives below to a separate
SPEC decision.
[Visit Open](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L256) ·
[Cleaning Open](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L1596) ·
[Fixed-route intent](../../../app/src/main/java/crypto/crab/app/purl/utils/RequestUtils.java#L95) ·
[I2P Start and Load](../../../app/src/main/java/crypto/crab/app/purl/i2p/I2pVisitActivity.java#L109)

**Viewer Load boundary.** B-1 requires Load after Start reaches readiness.
The controller can already return a ready renderer with a current OkHttp
client, and the worker currently uses listener readiness as its broker's
destination predicate. Keep those signals separate from permission to load.
The existing broker has separate lifetime and destination predicates for I2P.
Use that seam in the Nym worker. Let the original renderer's exact confirmed
URL authorize one Load command per generation. Grant adapter traffic and run
the pending navigation only on the original worker's authenticated reply.
Stop, renderer loss, parent loss or timeout invalidates the pending action.
Keep Nym's broker alive while its already bound SDK listener transitions from
starting to ready. The broker's periodic lifetime check runs independently of
that transition. Verify refusal and zero connector calls before Load, then
successful use of the same broker after the gate opens. The Android Binder and
viewer integration still need their own runtime checks.

#### App-only alternatives if deployment qualification remains unavailable

Compare the two options below before proposing any change to the approved
requester and resolution boundary. Both require separate SPEC approval before
adoption. Both need authenticated resolution over Nym, with the resolver and
its visibility of request metadata identified. Verify that every attempted
numeric dial uses a public address validated for the original hostname,
including retries, mixed answers and each supported address family. Observe
that destination lookups in the selected app path stay off the phone resolver
and that Android TLS still validates the original hostname. Account for B-2's
original worker, endpoint ownership and retirement on every admitted path.

- **smolmix through Nym's IP Packet Router.** The published 1.21.5-rc.3 example
  sends an A query over tunnel UDP to `1.1.1.1:53`, takes the first IPv4 answer
  and dials it numerically. The original hostname is passed to Rust TLS with
  WebPKI trust roots. Use this as evidence for the DNS-to-numeric-stream API
  path. The Android resolver, trust store and worker lifetime still need their
  own design and verification against the conditions above.
  [Published crate](https://static.crates.io/crates/nym-smolmix/nym-smolmix-1.21.5-rc.3.crate) ·
  [DNS code](https://github.com/nymtech/nym/blob/ed9405ce9436299964aaebf44aa74ddf85329e32/smolmix/core/examples/tcp_download.rs#L142-L164) ·
  [TCP and TLS code](https://github.com/nymtech/nym/blob/ed9405ce9436299964aaebf44aa74ddf85329e32/smolmix/core/examples/tcp_download.rs#L67-L83) ·
  [Nym exit selection](https://nym.com/docs/developers/exit-security)
- **Existing SOCKS SDK with a numeric upstream target.** Preserve the browser's
  hostname and resolve only inside the proposed pURL transport. The current
  broker admits hostnames and rejects browser-supplied IP literals. A validated
  numeric target would be internal to the broker's outbound path. The pinned
  1.21.6 SOCKS client reads both numeric frame types. Its IPv6 formatter emits
  an unbracketed address and the request appends the port with a colon. Verify
  or correct numeric serialization and then prove the actual remote dial for
  each supported family. A parsed frame establishes only SOCKS input support.
  [pURL broker](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L306) ·
  [pURL hostname policy](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java#L41) ·
  [Pinned SOCKS parser](https://github.com/nymtech/nym/blob/7151978829fe52f3730fb09ad2e2177aa4e201c1/common/socks5-client-core/src/socks/request.rs#L128-L168) ·
  [Pinned address formatter](https://github.com/nymtech/nym/blob/7151978829fe52f3730fb09ad2e2177aa4e201c1/common/socks5-client-core/src/socks/utils.rs#L4-L24)

**Numeric SOCKS source check.** A Rust 1.100.0 host harness used the exact
`address_string` method and included `utils.rs` from the locked 1.21.6 crate.
The only fixture types supplied the parsed address and port fields. The IPv4
result parsed back to the exact socket address. The IPv6 result failed the
numeric socket parser, while the typed `SocketAddr` format round-tripped the
exact IPv6 address and port. The harness opened no sockets. It verifies the
serialization issue and a candidate correction, without changing the pinned
build. The source and result are under
`.scratch/p063-implementation/numeric-socks-evidence/`. Verify the encoded
target and the corresponding dial in a controlled requester for each
enabled address family before selecting this transport on Android.

**Proposed B-1 decision for app-owned resolution.** If a qualified deployed
requester remains unavailable, evaluate the existing SDK's numeric SOCKS path
first. It retains the embedded SDK route measured in P-061 and the worker,
listener receipt, policy broker and renderer lease implemented in P-063. The
change is the resolver and outbound address validation inside the broker.
smolmix would also change the upstream transport from the Network Requester
to the IP Packet Router. Both paths need Android acceptance for this boundary.

Proposed coordinated B-1 and B-13 amendment, for separate user approval.
In B-1, add the following selection rule before the current
requester-resolution paragraph and begin that paragraph with “For
requester-managed destination resolution, pass permitted hostnames unresolved
to Nym.” Preserve the rest of that paragraph.

> Before Start, select one destination resolution mode and disclose it. Keep
> that mode and the selected public requester fixed for the generation.
> Require current evidence for the selected mode. Refuse Start if evidence is
> missing. Close admission if the evidence becomes invalid, without changing
> resolution mode or requester within that generation.

Add the following pURL-managed alternative after the current paragraph:

> This option applies only to the public HTTPS and WSS destinations already
> admitted by B-1. Onion addresses still require Tor, and I2P destinations
> still require I2P. For a Nym generation using pURL-managed destination
> resolution, send its destination queries through the same current Nym
> generation to an explicitly identified, authenticated resolver. Begin
> those queries only after explicit Load. Bootstrap the resolver through the
> same Nym generation at a separately validated public numeric address and
> authenticate its declared name. Disclose the resolver and its visibility of
> destination DNS queries before Start. Use no phone-side resolver for these
> destination queries. Keep the URL hostname and Android hostname and
> certificate verification for each HTTPS or WSS request.
>
> For each new connection attempt, including retries and redirects requiring
> a new connection, send only an exact validated numeric address and port
> for the request's canonical hostname, from a current authenticated answer.
> Refuse disallowed, mixed public and nonpublic, or otherwise unproved answers.
> Recheck authority before dispatch. End admission when the original worker,
> lease, or resolution authority becomes stale. Verify the exact encoded
> target and corresponding socket dial in a controlled requester for each
> enabled address family. The selected public requester is trusted to honor
> the numeric target. This mode does not attest the actual socket dial in
> the public deployment. Qualify the HTTP adapter and each enabled native
> capability separately under the existing URL and provider rules.

In B-13, replace “Show unavailable when requester qualification is missing
and blocked when worker termination or proxy retirement is unconfirmed” with:

> Show unavailable when qualification for the selected B-1 resolution mode
> is missing and blocked when worker termination or proxy retirement is
> unconfirmed. For pURL-managed resolution, identify the resolver and disclose
> that the public requester is trusted to honor the numeric target. Keep the
> existing DNS-hint and other platform-traffic limitations visible.

B-2's private-worker, original listener and matching lease checks still apply.
Keep the existing hostname-only user admission. Before enablement, verify the
exact proposal against the adapter and each admitted native capability using
authenticated public, public dual-stack, mixed public/nonpublic, changed
retry, and stale-after-Stop answer sets. Use independently observed dial
receipts for the controlled requester. Treat a local SOCKS acknowledgement
without a dial, or a dial to a different controlled address with the same
valid hostname certificate, as a failed positive. Verify no destination
queries before Load, missing-evidence Start refusal in each mode, and no
fallback after invalidation. A public page test separately verifies usable
delivery. Resolver selection and runtime admission remain open.

**Astra proposal review, 2026-11-20.** `/root/p063_b1_app_resolution_review`,
Astra 6.2 high, fresh context, base `f433147`, reviewed ticket SHA-256
`67a2d3f6bd784cd24002e48863f73bf9ac200d9dbaadc5a4805502967b649dff`.
Astra returned REWORK. Both findings were verified against the code.

- B-13 independently requires requester qualification. Parent Start rejects
  an unknown requester before binding and the worker independently rejects
  it before network startup. The proposal now defines the two fixed modes in
  B-1 and matches B-13 enablement/status to that choice.
  [B-13](../../SPEC.md#L1052) ·
  [Parent Start](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L83) ·
  [Worker Start](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L119)
- In the locked SOCKS client, `client.rs:486–506` acknowledges before
  `run_proxy`. At `client.rs:392–394` the proxy sends the target upstream.
  The public production dial is therefore a trust boundary even when the
  selected client sends an exact numeric address. The proposal calls for
  corroboration in a controlled requester, states the public trust assumption
  and distinguishes end-to-end TLS verification and a successful public visit
  from a socket receipt. The locked source extract is under
  `.scratch/p063-implementation/native-verified-inputs/`.

The user approved the revised B-1 and B-13 wording on 2026-11-20. It is
adopted in SPEC. The current admission code implements requester-managed
resolution only. The pURL-managed mode stays unavailable pending its
implementation and evidence.
[B-1](../../SPEC.md#b-1-routing-choice) · [B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

#### Original SDK listener readiness

The locked SOCKS crates independently confirm the local listener seam.
`nym-sdk:connect_to_mixnet_via_socks5` calls
`nym-socks5-client-core:start_socks5_listener` before returning the SDK client.
The actual `TcpListener::bind` occurs inside `NymSocksServer::serve` in the
spawned task. Prefer a minimal source-built hook at that actual listener. An
occupied-port failure, delayed bind and termination of that original listener
must discriminate bind authority from any peer answering on the port. This is
a selected engineering direction for the first milestone. It does not qualify
any public requester or replace the required original worker/Binder retirement
proof. No production route, phone test or live operation ran at this checkpoint.

### First milestone implementation — destination and transport foundation

The first component change adds the Nym syntax policy to ordinary production
sources and adapts the existing owned SOCKS connector and native policy broker.
It reuses the shared URL/hostname parser and SOCKS frame/timeout/socket ownership.
The Nym identity includes an opaque original owner epoch, generation and numeric
loopback upstream. Endpoint equality cannot merge it with Tor or a successor.
The ordinary runtime and legacy/fixed coordinator entries explicitly refuse this
new identity until authenticated Nym worker adoption is implemented. Archive
child admission also refuses it until that later milestone is wired.

The local policy accepts HTTPS/443 at eligible DNS hostnames and exposes the
corresponding WSS syntax check for later provider qualification. It rejects
credentials, IP literals and ambiguous IP forms, special/local names, single
labels, other schemes and ports. It preserves unresolved canonical hostnames
for the selected Nym SOCKS transport. Unicode authorities require explicit raw
port checking because Java URI.getPort() can report -1 for an explicit port on
an internationalized hostname. This syntax check grants no resolved-address,
requester, TLS, provider or listener-readiness guarantee.

Focused regressions cover the Unicode-port case, hostname canonicalization,
forbidden URLs/hosts, actual SOCKS name frames, broker denial before connector
invocation (including numeric SOCKS framing), opaque epoch/generation identity,
and refusal to acquire Tor/Direct authority through the new Nym identity. Existing
Direct/Tor/I2P broker/runtime/coordinator and archive-child regressions run with
these cases. The connector currently shares the existing five-second acquisition
deadline; shipping Nym timing remains subject to integrated measurements.

This component introduces no selectable viewer or new presentation. P-061
remains the source of scoped phone feasibility evidence. The first integrated
ordinary-page milestone still requires native build integration, SDK listener
proof, authenticated worker/controller ownership and parent death handling,
viewer/lease/client wiring, approved entry/status previews and integrated checks.
Production requester qualification remains required before live destination work.
Host validation results follow when available.

The offline host run passed all 95 focused JVM tests, assembled debug, and
completed debug lint with zero errors and 1,213 warnings. The equal-route refusal
test now expects the coordinator harness's actual `failed:STALE` callback label.
The earlier run failed before tests while building the existing Magic Wormhole
`liveDeliveryNative` dependency. The retained x86-64 linker error was
`error obtaining VCS status: exit status 128`. The subsequent retry with
`GIT_OPTIONAL_LOCKS=0` passed, but changing the lock setting did not explain the
failure. [App dependency](../../../app/build.gradle#L88) ·
[Go build task](../../../liveDeliveryNative/build.gradle#L20)

The pinned Go 1.26.9 source requires a `.git` directory when looking for a Git
root. The linked worktree has a `.git` file. During a sandboxed command, the
sandbox makes an empty `/tmp/.git` directory visible from the host. Go walks past
the worktree file, selects `/tmp`, and runs `git status --porcelain` there.
Git returns 128 with `fatal: not a git repository`. Go's nonverbose error path
drops that stderr. The original host build overlapped sandboxed commands and
recorded only the Go error. The exact host x86-64 build was reproduced with
verbose diagnostics. It passed before the sandboxed command, failed while
the temporary directory existed, and passed again after it disappeared.
The host control used the same source, toolchains and command in all three
runs. Repeating inside the sandbox with `GIT_OPTIONAL_LOCKS=0` still failed.
With `-buildvcs=false`, the sandboxed x86-64 link passed and produced the
same SHA-256 as the successful host build. A separate ordinary native
generation with no Git lock override passed on all four ABIs and matched
all four prior binary hashes. These checks explain the build failure path.
The host transition and sandbox command output are in
`.scratch/p063-implementation/vcs-investigation/`.
[Native link command](../../../liveDeliveryNative/tools/build.py#L183)

The ordinary native builder now sets `-buildvcs=false` alongside its other
fixed Go flags. The source inventory and provenance still verify the build
inputs. The updated generator ran with the temporary Git directory present
and the Git lock override unset. It generated the same Java/native bindings,
passed symbol and ELF checks on all four ABIs, and produced identical
library hashes and result JSON to the previous clean generation. The change
is confined to the build tool and its input and provenance records.
[Build flags](../../../liveDeliveryNative/tools/build.py#L150)

### Original SOCKS listener receipt

The native component retains P-061's locked official SDK and the same embedded
SOCKS protocol. The patched SDK exposes one receipt owned by the original
listener task. The task publishes the actual loopback address after its kernel
bind, and its exit closes the receipt. A port still answering after that closure
cannot restore authority. Nym can bind an ephemeral loopback port, so the
production adapter reads the actual port from the receipt. The adapter requires
an exact requester supplied by its worker, preserves the P-061 ephemeral client,
and never treats requester discovery as qualification.

The source preparation command assembles this component from the two exact
P-061 registry archives and the checked-in patches outside the sources.
It verifies each archive against the original lock and applies changes without
patch fuzz. The generated lock retains 783 registry package identities from
P-061 with the same checksums. The two patched crates become verified path inputs.
The prototype JNI-only dependencies are pruned for this component. Before adding
the Android binding, reuse the P-061 verifier initialization and Zingo's
outside-lock teardown pattern with authenticated original-worker identity.
Continue using the existing pURL broker/coordinator for renderer ownership
and carry the original unresolved hostname to the selected Nym transport.
The production worker still owes the parent-death and requester gates.

Host validation used Rust 1.100.0 and the P-061 ARM64 Android API30 compiler.
`cargo check --offline --locked --target aarch64-linux-android` passed for the
final prepared source, including the patched core, SDK and production adapter.
Repeated preparation reproduced the same lock and source, and a corrupted SDK
archive was refused before a Cargo manifest was written. The two listener
authority tests passed in a small host harness compiling the exact same
`listener.rs` with pinned Tokio 1.52.3. The loopback case required a host runner
with permission to bind a socket. It observes refusal after the receipt closes
while the test address still answers. The second case observes timeout while the
receipt remains pending. Both are component observations. SDK task and socket
retirement inside the Android worker and actual destination traffic remain to
be verified. No native Nym artifact was added to the assembled ordinary APK.

Host receipts for this worktree are in `.scratch/p063-implementation/`:
`host-final.log`, `native-final-check.log`, `native-bad-archive.log`,
and `listener-host-final.log`. Production worker and viewer integration,
resulting UI approval, and independent implementation review remain open.

### Private Android worker and native bindings

The started Rust adapter now exposes the four JNI calls used by
`NymWorkerService`: initialize the pinned Android verifier, attempt a start
for one exact requester, observe the currently bound port, and retire the
original transport. The Rust worker slot follows P-061's one-use generation
and Zingo's teardown pattern. A stop that wins during SDK startup prevents the
late transport from publishing. Taking the original transport from the slot
closes admission before the actual disconnect runs outside the mutex.
Failure reports use a port or an unavailable event without forwarding
dynamic SDK or verifier error details.

The ordinary manifest registers one non-exported `:nym_worker` process.
Its App branch exits before initializing Realm, Tor or other application
services. The worker links a parent death recipient before native startup,
gives abandoned bindings their own deadline, and closes on loss of the
captured validated unmetered default network. A ready broker uses the same
current listener for every native destination. The bounded STOP path
allows the SDK to disconnect before retiring the worker. The parent
must keep observing the original Binder through retirement even if the
worker can send a prior status. Death or timeout while starting retires
the process independently of a blocking JNI call. The controller still
needs to consume that original Binder and establish its own retirement and
renderer/proxy clear receipts before a successor.

The exact-requester table deliberately has zero entries at this checkpoint.
The service refuses an unqualified identity before loading the native
library. Source capabilities do not establish a public deployment's
address enforcement.

The optional offline ARM64 package build reuses the P-061 archive and lock
pins. It extracts the classes from the checksum-verified verifier AAR.
The archive declares its own app-wide Android network security XML with
HTTP exceptions for CA domains. The staged build keeps the existing pURL
network policy and leaves TLS compatibility on actual Android to be
measured. The prototype's successful verifier test used its own AAR policy.
Build inputs are local Gradle properties `purlNymRegistryArchives`,
`purlNymVerifierAar` and `purlNymRustBin`. Supply all three to source-build
the worker offline for ARM64. Builds with all three omitted assemble the
app without the Nym native binary or verifier classes.

The ordinary Java build passed 95 focused JVM tests, debug assembly and lint
with zero errors. Four host Rust tests using byte-identical worker-slot and
listener sources passed, covering late publication, one-use retirement,
pending readiness and a local port still answering after the receipt closes.
The ARM64 JNI source passed `cargo check --offline --locked`. These are
host observations. Android worker launch, actual parent-loss retirement and
steady-state traffic remain unverified.

The ARM64 release-profile Rust library linked using Rust 1.100.0 and NDK29.
The optional ordinary debug APK assembled and passed lint with zero errors.
APK inspection identified only one Nym library entry, on ARM64, with four
required JNI symbols and 16 KiB ELF segment alignment after AGP stripping.
The manifest service is non-exported and runs in `:nym_worker`. DEX contains
the Android certificate verifier and Kotlin runtime. The compiled pURL
network security XML and all four file-transfer libraries match the plain APK
byte for byte. The APK contains no verifier companion network XML. These
observations verify build and package contents. The authentication path under
pURL's existing network policy still needs Android runtime evidence.
The optional APK and receipts are retained under
`.scratch/p063-implementation/`.
A clean rebuild with the Nym build properties omitted again passed the 95
focused JVM tests. The fresh ordinary APK contains all four existing
file-transfer libraries plus the internal Java worker, with the Nym
JNI library and verifier classes excluded.

### Main-process worker and renderer ownership

The Java Nym controller reserves the existing process-wide proxy coordinator
before binding. The worker claims a fresh binding epoch, echoes that epoch with
its readiness event, and retires if another parent attempts to claim the same
worker. The controller checks the exact Binder, epoch, generation and sending
UID before adopting the worker's broker. A late ServiceConnection callback
after Stop cannot send Start. Parent command sends run on one worker executor.
The original Binder's death closes admission before main-thread cleanup.
A missing retirement receipt retains the coordinator reservation.

The proxy coordinator now shares the existing private-broker adoption path with
Nym and I2P. Nym binds the first accepted renderer to the generation and
revokes its lease when that renderer is destroyed. I2P retains its existing
configuration-gap behavior. Nym's scoped OkHttp client uses the same broker
endpoint as its renderer lease, disables automatic retries and redirects, and
rechecks the lease and URL before requests. Destination DNS is delegated to SOCKS,
with the client's local resolver refusing lookups. The viewer must still wire its
explicit Open, Start and Load actions and its existing request/response ownership.
The documented original worker retirement and renderer/proxy clear barriers
remain required before another generation is admitted.

The focused JVM test exercises original reservation adoption, refusal of a
second renderer, revocation on destruction and refusal to release before both
proxy clear and original worker retirement, through the shared coordinator.
This is a host lifecycle model. The authenticated Binder and Android worker
retirement require device evidence.

The HTTP-adapter fixture calls the production OkHttp factory on a numeric
loopback SOCKS server with the local DNS implementation refusing lookups.
The fixture observes the literal domain frame for `example.org:443`, returns
a deliberately refusing SOCKS reply, and observes a failed Call. A second test
checks stale-route and same-port cleartext refusal before transport. Both pass
on the pinned Gradle JVM classpath. The initial fixture expected a one-method
greeting, while the JVM offered two methods. Reading the advertised list now
matches the broker's protocol without relaxing the domain or port assertions.
These tests exercise local SOCKS framing and refusal. They send no public
traffic and establish no Android provider TLS or public exit behavior.

### Full host validation of the current routing foundation

The checked-in wrapper completed offline `:app:assembleDebug`,
`:app:lintDebug`, and the complete `:app:testDebugUnitTest` task without the
optional Nym build inputs. The XML reports contain 1,337 tests, with zero
failures, errors or skips. Debug lint completed with zero errors and 1,213
warnings. The log is `.scratch/p063-implementation/host-routing-validation.log`.

With the pinned Rust 1.100.0 toolchain and Nym build inputs, the offline ARM64
opt-in `:app:assembleDebug` and `:app:lintDebug` also passed. The initial opt-in
attempt selected the workstation's Rust 1.88.0 installation and failed the
script's version check. The successful retry used the pinned local toolchain.
The final APK SHA-256 is
`6f89d8a1d12ba8e60a7af922233e92e37ab98f87556511300fb7d154b4881dbb`.
Inspection found the four JNI entry points in the sole `libpurl_nym_native.so`
under `arm64-v8a`, four ELF load segments aligned to 16 KiB, and a non-exported
worker in `:nym_worker`. Opt-in lint reported zero errors and 1,213 warnings.
The log is `.scratch/p063-implementation/host-routing-arm64-final.log`.
These are host and APK results. The production viewer, Android runtime and
requester deployment gates remain open.

### Viewer Load boundary implementation

The Nym controller holds the exact destination from Start. An explicit Load
can arm the same renderer once, after its lease is current. The command and
reply are checked against the original Binder, UID, binding epoch and
generation. Only the authenticated receipt grants the adapter and the pending
navigation authority, and Stop drops that action. The original worker admits
broker destination traffic only after it accepts the command. Its broker
lifetime predicate permits the already-bound listener to transition into
READY without opening destination admission.
[Controller Load](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L254) ·
[Worker Load](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L93)

The ordinary offline debug assembly, lint, and all 1,337 JVM tests passed after
this change (zero lint errors and 1,213 warnings). The two loopback fixtures
observe pre-Load refusal in the adapter and broker, then pass the canonical
unresolved hostname after the gate opens. The log is
`.scratch/p063-implementation/host-load-admission.log`. This establishes the
local transport predicates. The next integration connects them to the explicit
viewer action and verifies Binder delivery and original retirement on Android.

**Shared viewer integration.** Add a fixed Nym branch beside the current
`WebActivity` I2P branch. At initial entry, use B-1's local destination policy.
At interception and every redirect, require the same armed renderer and
its exact controller client. At acquisition and destruction, use the Nym
controller's existing lease and retirement calls. Keep the native settings
blocked and scripts off for this milestone. Those provider capabilities have
separate qualification gates. Nym never enters automatic initial navigation,
Tor fallback, legacy retry or archive capture. Exercise adjacent routes in
the ordinary build and keep the fixed entry unavailable until both the
requester and Android runtime evidence exist.

The fixed, non-exported `NymVisitActivity` now takes the explicit Nym intent.
It uses the current displayed destination for confirmation, including after
recreation or a previous visit in the same viewer. The pending Load receipt
must still match that destination, the resumed Activity and its exact
WebView. On Stop or Activity stop, revoke the controller and destroy the
original renderer through the shared path. Configuration recreation retains
the address through `WebActivity` state and acquires no route authority.

For the first milestone, the fixed viewer disables scripts and browser-native
network loads. The intercepted adapter uses the controller as its sole client
source. Its per-hop guard rechecks the armed route and exact client. The
legacy Tor start, onion override, automatic navigation and legacy recovery
paths exclude this route. The Clear and Zorro viewer controls currently show
unavailable with the empty requester policy. Wiring the Home Visit and
Cleaning Open choices and the resulting previews are still required.

The focused Android entry test covers unavailable requester and onion refusal,
including recreation while the saved Tor default is on. It checks the fixed
Nym route, empty blocked renderer, disabled actions and absence of an observed
Tor transition or Nym worker service. The repository emulator preflight
refused to run because an ADB device was attached. No instrumentation ran or
installation took place on that device.

Offline debug assembly, Android test APK assembly, lint and the full JVM suite
passed on the final source. The JVM reports contain 1,337 tests with zero
failures, errors or skips. Lint reported zero errors and 1,213 warnings. The
assembled manifest declares `NymVisitActivity` non-exported. The log is
`.scratch/p063-implementation/host-fixed-viewer-final.log`. The earlier
overlapping lint run reported indentation locations while the source was
being edited and did not establish a final result. The fresh run used the
settled source. On-device entry refusal and the viewer's positive Start/Load
path are still unverified.

**Open and Visit choice.** B-1 defines Nym as a one-visit in-app choice. Add
an explicit Open with Nym action alongside the existing in-app path. In Visit,
place it under Open. In Clear Cleaning, place it inside the in-app Open
section. In Zorro Cleaning, place it below the cleaned link, so the existing
four-command dock keeps its layout in the compact and wide versions. These
placements preserve the existing two-way global or per-visit Direct/Tor
controls and the distinct Browser action. Use the exact current Visit field or
Cleaning output and the fixed Nym intent. The Nym viewer owns refusal of
unsupported destinations, missing requester evidence, and all Start/Load
admission. The action sets no default and opens no external Activity.

The entry controls are implemented in both layouts for each screen. The
Cleaning action shares the current edited result with the existing `Open`
command. Visit applies its ordinary field validation before either in-app
action. `NymVisitEntryDeviceTest` now also intercepts the actual four launches
from both screens and skins, asserting the explicit fixed Nym component,
literally matching URL and preserved global Tor preference. The final host
build assembled the ordinary app and Android test APKs. Debug lint reported
zero errors and 1,213 warnings. All 1,337 JVM tests passed. The build log is
`.scratch/p063-implementation/host-open-nym-final.log`. The focused Android class
still needs execution on the workstation emulator after the attached-device
preflight clears.

Host previews use the actual four entry layouts, with English fixture content
and the light appearance at 411 dp by 891 dp and 100% and 200% text. The
fixture checks the new controls' measured height against 48 dp and verifies
that the labels are unellipsized. The 200% Visit preview also records the
scrolled viewport exposing both Open actions. Clear Cleaning places the new
action after the existing Direct/Tor scope note. The source, images and
render log are in `.scratch/p063-implementation/entry-previews/`. These
previews cover entry placement. Device behavior, the connected Nym viewer
states and resulting UI approval remain open.

**Failure and retirement status.** B-2 and B-13 distinguish startup or Load
failure, requested Stop and unproved retirement. The controller currently sends
all of those through Stop and publishes the same terminal state. The Activity's
local refusal can also obscure the retirement state. Keep the first active
failure with the existing controller, using a closed set of reasons and no
network details. Show actual pending or unproved retirement first. After proof
of retirement, show the retained reason or the ordinary stopped status. The
status calculation reads the controller and its lease. Admission and retry
remain governed by their original owners. Exercise these cases in the host
presentation tests before claiming Android runtime evidence.

The controller retains the first active unavailable, Start deadline, Load
deadline or route-loss reason. It records a lease failure before notifying the
viewer, because the viewer can destroy the renderer and re-enter Stop in that
callback. The localized presentation gives pending and unproved retirement
priority over local refusal and retained failure. Completed retirement exposes
the retained reason. A requested Stop with no active failure reports stopped.
The renderer and coordinator still own retirement and admission.

Offline debug and Android test APK assembly and lint passed, with zero lint
errors and 1,213 warnings. The JVM reports contain 1,340 passing tests with zero
skips, including three focused cases for failure and retirement precedence,
the retained failure, and Ready requiring the current lease. The log is
`.scratch/p063-implementation/host-nym-failure-status-final.log`. Android
runtime and visual approval for the connected viewer remain open. The host's
ADB service still lists one attached USB-style or forwarded transport, so the
workstation emulator preflight remains closed.

**Entry revised after placement feedback.** Supersedes the earlier standalone
Open with Nym buttons and their previews. Visit puts Direct, Tor and Nym in one
single-choice group and dispatches only through the existing Open action. The
group stacks when the measured labels and icons would exceed the equal-width
slots. While Nym is selected, Visit shows its HTTPS requirement. Selecting
Direct or Tor restores the existing note for required hidden destinations.

Cleaning's existing Open action presents one per-visit route sheet in both
skins and widths. It offers Direct, Tor and Nym and names the selected route
at confirmation. The separate global Direct/Tor preference and the Browser
target retain their own options. A confirmed Nym choice passes the current
edited URL to the fixed viewer and writes no preference. Cancel starts no
route. Onion and I2P retain their existing destination-required routes in the
Cleaning sheet. The Android class now checks choice, Cancel, and explicit Open
from both screens and skins. The earlier standalone previews are superseded.
[Visit selection](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L63) ·
[Cleaning choice](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L533) ·
[Android entry test](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java)

The repository preflight passed on a temporary loopback-only ADB server with
USB and mDNS discovery disabled and zero visible devices. This server can run
the owned workstation emulator while the default ADB server still has its
existing device. The runner separately verifies the sole emulator serial and
sets `ANDROID_SERIAL` before Android test dispatch.
[ADB discovery controls](https://android.googlesource.com/platform/packages/modules/adb/+/436cea53d06c069b91ea4fcfaa3269700e826f83/client/main.cpp) ·
[Test runner](../../../scripts/test-local.sh#L767)

The Clear Nym segment now uses a mixnet glyph and the same checked badge
pattern as Direct and Tor. The Nym Open action uses the glyph in both skins,
including the Zorro route sheet. Zorro's option group retains its text-based
selection style. The earlier previews of the shared chooser without the glyph
are superseded. The updated host previews are under
`.scratch/p063-implementation/entry-previews/shared-chooser/`.

The host rendered the corrected Visit group and Cleaning route sheet at 100%
and 200% text for both skins. The 200% Clear Visit capture shows the stacked
group. The temporary ADB server's emulator discovery range was capped at the
runner's ADB port after the first scan found another workstation emulator.
With that cap, the runner accepted only its own `emulator-5556`. The first
owned boot hit a `com.android.systemui` startup ANR and the health gate stopped
the run before instrumentation. Its receipt is `.scratch/local-test-3c9nq9zN/`.

The updated icon build passed debug and test APK assembly, debug lint and all
1,340 JVM tests. The documented `3072x4` guest profile reached the launcher,
but the pretest health gate again recorded a `com.android.systemui` startup
ANR and refused instrumentation before any test ran. The receipt is
`.scratch/local-test-apMV0O6C/`. This run used only the workstation emulator.

### Required Tor and I2P destinations in the shared selector

Visit disables Nym for destinations classified as valid onion or I2P. If
the address changes while Nym is selected, Open and keyboard Go both refuse
until the user changes the choice or address. The required route description
uses existing strings in all four locales. Cleaning's forced-route sheet
already disabled the options. Its confirmation now explicitly excludes Nym
in that branch and shows only the applicable route description in place of
the Nym-specific explanation. The fixed viewer keeps its independent URL
policy and refuses both hidden destination kinds.
[Visit](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L244) ·
[Cleaning](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L550) ·
[Android assertions](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java#L49)

The workstation rendered the revised Visit and Cleaning states in Clear and
Zorro at 100% and 200% text. The resource fixtures and captures are under
`.scratch/p063-implementation/entry-previews/hidden-destinations/`. The
render receipt is `hidden-destinations-final.log` in the parent directory.
A focused Android test covers the address-edit and keyboard transitions,
Cleaning confirmation, and fixed-activity refusal without starting the
Tor, I2P or Nym worker. These are local fixture tests that make no public
destination request.

The source-matched ordinary debug assembly, test APK, lint and JVM suite
passed. The earlier API30 trial reached Android's health gate but produced
no test XML after the test engine reported `emulator-5556` missing. Its
receipt is `.scratch/local-test-qUXhEWIn/`. The dedicated API36 Google APIs
guest hit the boot deadline before instrumentation. Its receipt is
`.scratch/local-test-UELGP8xm/`. Both used disposable workstation guests
and loopback-only ADB servers with phone discovery disabled.

The pinned-loopback API30 retry built successfully. The emulator reported
boot complete and then exited by SIGABRT before instrumentation. The
receipt is `.scratch/local-test-bpWK68MP/`.

The documented Intel hardware renderer and port-pinned ADB wrapper reached
instrumentation on the disposable API30 x86_64 guest. The first four-case
run passed three refusal cases and stopped the chooser case at an invalid
`performClick()` return-value assertion. The pinned Material 1.14.0
implementation updates checked state before returning the superclass
listener result. The corrected test observes checked state directly.
Zorro also uses the same checked-state drawable on all three options.
The corrected four-case run passed with zero failures, errors or skips.
It covered the ordinary APK's Visit and Cleaning in both skins, both
hidden-destination refusals, unavailable-requester recreation and the
keyboard guard after editing. The run stopped its own emulator. The
receipts are `.scratch/local-test-m0PbJPX5/connected-results.xml` and
`.scratch/local-test-yw9iAiuQ/connected-results.xml`. The final build, lint,
and 1,340 JVM tests passed. The test made no public destination requests.

### Numeric address transport preparation

The native build now applies a minimal patch to the locked
`nym-socks5-client-core` 1.21.6 address serializer. It brackets the IPv6
literal before appending its port. IPv4 and domain formatting use the
existing behavior. The exact patched function and utility were extracted
into the same no-socket host harness. Both numeric cases round-tripped to
the original address and port, and the domain case stayed identical.
The offline ARM64 build passed and the JNI exports and 16 KiB ELF load
alignment were observed in the resulting library. See
`.scratch/p063-implementation/numeric-socks-arm64.log` and
`numeric-socks-evidence/patched-result.txt` in the same directory.
This check establishes serialization and native assembly. The
requester-managed mode still sends domains. The app-managed broker path is
verified separately below.
[Pinned patch](../../../app/src/main/nym/patches/numeric-socks-address.patch) ·
[Current connector](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteConnector.java#L70)

The broker is the shared request path for the existing OkHttp adapter and
WebView. Its worker starts the Load gate before destination traffic can
reach the connector. It owns one registered upstream per session, refuses
a second different stream, and closes the registered stream on retirement.
The resolver connection and subsequent destination connection must retain
that cancellation and deadline ownership. For dual-stack lookup, an
authenticated positive family and an unavailable second family are distinct
from an authenticated positive and a definitive empty answer. The app pins
OkHttp 5.5.0. Its DoH `lookup` returns only `InetAddress` values, and the
underlying public `Dns.Record.IpAddress` exposes hostname and address without a
record TTL or the raw DNS RDATA. Those interfaces alone do not establish the
original address family and answer expiry needed by the managed connector.
The production resolver choice remains open.
[Worker Load gate](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L149) ·
[Broker registration](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L563) ·
[OkHttp 5.5.0 lookup](https://github.com/square/okhttp/blob/parent-5.5.0/okhttp-dnsoverhttps/src/main/kotlin/okhttp3/dnsoverhttps/DnsOverHttps.kt#L69-L87) ·
[Address record](https://github.com/square/okhttp/blob/parent-5.5.0/okhttp/src/commonJvmAndroid/kotlin/okhttp3/Dns.kt#L133-L161)

### App-managed numeric broker and local dial evidence

The managed connector receives the canonical hostname from the shared
broker. Its resolver gets an owned connection to the exact configured
numeric bootstrap through the original loopback SDK listener. The
destination on the same broker session uses a new socket after the
resolver socket has closed. It takes a validated copy of the first address
only after checking every raw candidate, refuses a mismatched hostname or
expired result, and bounds the SOCKS greeting and request by the earlier of
DNS expiry and the acquisition deadline. It writes the address bytes and
port using SOCKS ATYP 1 or 4. Existing hostname-only admission to the
broker and requester-managed domain frames remain in place.
[Managed connector](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteConnector.java#L79) ·
[Broker factory](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L137)

The local address policy uses the IANA special-purpose and unicast
registries. It refuses the protocol-assignment blocks, RFC1918, shared
address space, loopback, link-local, documentation, benchmarking and
IPv4 multicast/reserved. For IPv6 it also refuses mapped and translation
addresses, 6to4, the returned 6bone allocation and the current documentation
blocks. Its scope is ordinary public unicast. Local classification can
neither prove Internet reachability nor observe a public requester's socket.
[Address policy](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java#L56) ·
[IANA IPv4](https://www.iana.org/assignments/iana-ipv4-special-registry/) ·
[IANA IPv6 special use](https://www.iana.org/assignments/iana-ipv6-special-registry/) ·
[IANA IPv6 allocation](https://www.iana.org/assignments/ipv6-address-space/)

The debug APK assembled, debug lint passed and all 1,345 JVM cases passed.
Focused cases observe exact IPv4 and IPv6 frames, an all-public dual-stack
answer, a fresh answer on a subsequent connection, mixed and stale
refusals, expiry during the greeting, and retirement of the original
resolver socket. The lookup callback uses a test fixture. Its bytes are
not evidence of DNS parsing or resolver authentication.
[Build receipt](../../../.scratch/p063-implementation/managed-numeric-full.log) ·
[Broker cases](../../../app/src/test/java/crypto/crab/app/purl/ui/web/NativeRouteBrokerTest.java#L88)

Two workstation probes used a fresh network namespace with only loopback
and no default route. A controlled requester fixture dialed the exact
public-shaped addresses received from the real broker. The resolver
bootstrap and both destination address families had independent receiving
socket receipts. The host HTTPS probe used the real pURL adapter with
fixture-only TLS trust and the original `example.org` hostname. IPv4 and
IPv6 dial receipts matched. A forced dial to another address carrying the
same certificate returned a valid HTTPS response but failed the independent
dial check. A local SOCKS acknowledgement with no outbound dial also failed.
The run used the ordinary Android dependency classpath on the JVM. OkHttp
reported an Android Log stub warning and continued with host TLS. A
separate probe without the Android stub stopped at library initialization.
[Numeric receipts](../../../.scratch/p063-implementation/controlled-numeric-dial/result.txt) ·
[HTTPS controls](../../../.scratch/p063-implementation/controlled-numeric-dial/tls-result.txt)

These probes establish the local broker, real controlled sockets and the
host adapter boundary. They do not use the Nym mixnet, a deployed requester,
the Android TLS provider, a public resolver or the Nokia. The worker still
uses requester-managed resolution and refuses Start without qualification.
The managed mode needs its selected authenticated resolver, worker wiring,
end-to-end Nym coverage and the remaining P-063 acceptance checks.

### Named DNS-over-HTTPS transport

The managed broker's acquisition now exposes an owned socket factory.
Only its current broker thread can obtain a socket, and its connect method
requires the exact validated numeric bootstrap and port 443. The TCP
connection goes to the original SDK listener and frames that numeric
target. The route's ordinary socket registration owns cancellation before
the connect. OkHttp uses the socket factory with a fixed numeric DNS
bootstrap and the configured resolver name for platform TLS and the
HTTPS request. Redirects, connection fallback and system lookup have no
authority on that path. The per-acquisition pool is closed before the
broker can register the destination socket.
[Owned socket factory](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteConnector.java#L50) ·
[Resolver transport](../../../app/src/main/java/crypto/crab/app/purl/nym/NymDohResolver.java#L42) ·
[Pinned OkHttp socket path](https://github.com/square/okhttp/blob/parent-5.5.0/okhttp/src/commonJvmAndroid/kotlin/okhttp3/internal/connection/ConnectPlan.kt#L249-L264)

The resolver reuses the app's OkHttp 5.5.0 and pins dnsjava 3.6.5 for wire
message handling. The Gradle artifact matched Maven Central's SHA-256
`d1208e39e4ba17ec643ac5832b8b17dcaf5e3ae28f8c65904a755e23523cd94a`.
The wire parser checks the echoed question and DNS status, binds address
RRs to the alias chain and preserves raw RDATA. It derives the earliest
positive or negative evidence expiry and accounts for HTTP Age. A failed
family cannot be replaced by an unproved empty answer. A fresh TTL-zero
answer is scoped to the same original acquisition. The transport keeps
no DNS cache or generally usable network factory.
[Wire message policy](../../../app/src/main/java/crypto/crab/app/purl/nym/NymDnsMessage.java#L24) ·
[dnsjava release](https://github.com/dnsjava/dnsjava/releases/tag/v3.6.5-1) ·
[DNS-over-HTTPS and cache age](https://www.rfc-editor.org/rfc/rfc8484#section-5.1) ·
[DNS empty answers and referrals](https://www.rfc-editor.org/rfc/rfc2308#section-2.2)

The focused workstation test passed with a local named TLS peer, real
DNS-over-HTTPS for A and AAAA, and the shared managed broker. The fixture
observed no bootstrap before Load, the exact bootstrap bytes, both DNS
queries with the original name, closure of the resolver socket and then
the exact numeric destination. It also observed no DNS request with a
trusted certificate for a different resolver name, and no destination
connection with a failed AAAA lookup or a mixed public and private result.
The raw parser tests include mapped IPv6 preservation, alias TTL and Age,
loop, referral, wrong question, truncation and trailing-byte refusals.
[Host test receipt](../../../.scratch/p063-implementation/doh-focused.log) ·
[Shared TLS fixture](../../../app/src/probeFixtures/java/crypto/crab/app/purl/nym/NymDohResolverTest.java#L43)

The fixture uses synthetic names and an owned SOCKS peer. Resolver
selection, qualification of the production worker profile, disclosure in
Start and route details, and public Nym/TLS acceptance remain open.

The same shared resolver fixture passed all three tests on the disposable
Android 11/API30 x86_64 workstation guest. The exact build assembled both
debug APKs, passed debug lint and passed 1,351 JVM tests. APK DEX inspection
showed the resolver implementation in the app and the two fixture classes
only in the test APK. The emulator used the port-pinned ADB server with
physical-phone discovery disabled.
[Android receipt](../../../.scratch/local-test-ObOjtVDJ/connected-results.xml) ·
[Build receipt](../../../.scratch/local-test-ObOjtVDJ/build.log)

#### Resolver HTTP failures and automatic retries

The page adapter already refuses response-driven retries before
OkHttp's follow-up interceptor. The managed DoH transport previously
checked its status after that interceptor. With OkHttp 5.5.0 and
connection-failure retry disabled, the named TLS fixture returned
HTTP 503 with `Retry-After: 0` for the AAAA query and received another
AAAA POST for the same name. The second POST reused the original
resolver connection. The pinned bytecode returns the original
request for this response.

The DoH transport now closes non-200 HTTP responses in its network
interceptor and raises a protocol failure before OkHttp can return
a follow-up. Body and DNS response validation still apply to HTTP 200.
The fixture now observes the resolver socket close after the original
A and AAAA requests. The broker refuses the destination connection.
All eight workstation resolver and DNS parser tests passed, including
successful named TLS, wrong-name refusal, mixed addresses, and an
unfinished response. The test uses a local owned TLS peer and the
production broker and resolver.
[B-2 no-replay requirement](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Page adapter guard](../../../app/src/main/java/crypto/crab/app/purl/utils/RedirectCookieUtils.java#L174) ·
[Resolver guard](../../../app/src/main/java/crypto/crab/app/purl/nym/NymDohResolver.java#L50) ·
[Regression fixture](../../../app/src/probeFixtures/java/crypto/crab/app/purl/nym/NymDohResolverTest.java#L62) ·
[Pinned retry bytecode](../../../.scratch/p063-implementation/nym-doh-okhttp-retry-bytecode.txt#L343) ·
[Repeated-query baseline](../../../.scratch/p063-implementation/nym-doh-no-replay/baseline-exact-query.log) ·
[Passing workstation results](../../../.scratch/p063-implementation/nym-doh-no-replay/host-fixed.log)

All five resolver cases passed on the owned Android 11 x86_64 emulator
with the ordinary debug app. The added test observes the A and AAAA
queries, then verifies that the resolver socket closes without another
POST and that no destination connection follows. Debug app and instrumentation assembly,
debug lint and all 1,375 JVM tests passed. The regression marker is in
the instrumentation APK only. The Android test uses the same synthetic
local TLS fixture.
[Android results](../../../.scratch/p063-implementation/nym-doh-no-replay/android-evidence/connected-results.xml) ·
[Build and lint](../../../.scratch/p063-implementation/nym-doh-no-replay/android-evidence/build.log) ·
[APK and source hashes](../../../.scratch/p063-implementation/nym-doh-no-replay/android-evidence/artifact-sha256.txt)

**Resolver preference to qualify.** The user prefers Quad9 as the default
and asked about a pURL-only resolver setting. Quad9 Secure publishes the
HTTPS endpoint `dns.quad9.net/dns-query` and numeric bootstrap
`9.9.9.9`. Quad9 announced withdrawal of service for users in France from
2026-11-24. The managed resolver's connection leaves through the selected
Nym requester, so applicability to pURL requires a test through that
requester. A provider setting can select a named, separately qualified
profile before Start and keep it fixed until retirement. Cloudflare's
standard service is a candidate second profile. The user would see the
selected resolver and can explicitly change it for a fresh Start.
[Quad9 endpoints](https://docs.quad9.net/services/) ·
[Quad9 announcement](https://quad9.net/news/blog/au-revoir-france/) ·
[Cloudflare endpoints](https://developers.cloudflare.com/1.1.1.1/infrastructure/network-operators/#available-endpoints)

### Resolver profile ownership

Quad9 Secure is the code default. A profile binds one resolver preset to
one exact requester and evidence ID. The viewer captures that profile when
it shows the Start confirmation and checks the same profile and destination
again at confirmation. The visit controller owns it for the visit and sends
the evidence ID through the existing Binder Start message. The worker looks
up the ID independently, uses its requester and constructs the managed
broker with that resolver's pinned bootstrap. The broker still requires the
separate explicit Load before a destination lookup. Route details use the
captured profile while the visit is active.
[Profile policy](../../../app/src/main/java/crypto/crab/app/purl/nym/NymRequesterPolicy.java#L27) ·
[Start disclosure](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java#L61) ·
[Controller admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L83) ·
[Worker admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L108)

The production registry is empty, so Start stays unavailable until a
profile qualifies. The viewer currently looks up the default only. The
proposed Settings chooser would persist a preset for the next visit and
offer an alternative after its own qualification. A lookup for an absent
preset cannot select another profile. Debug assembly and lint passed, and
all 1,354 JVM tests passed, including exact selection and worker evidence
lookup, duplicate refusal and immutable bootstrap bytes.
[Resolver profile tests](../../../app/src/test/java/crypto/crab/app/purl/nym/NymRequesterPolicyTest.java) ·
[Host receipt](../../../.scratch/p063-implementation/qualified-profile-full.log)

Four ordinary `NymVisitEntryDeviceTest` cases passed on the Android 11/API30
workstation guest. They cover both skins, onion and eepsite refusal under an
explicit Nym selection, and unavailable state across viewer recreation with
an empty profile registry. Physical-phone discovery was disabled.
[Viewer test receipt](../../../.scratch/local-test-2Ad2rZ51/connected-results.xml)

A separate workstation probe built the pinned SDK 1.21.6 with pURL's original
listener patches and used one public requester selected by the SDK for that
run. It joined the original listener to the production managed broker,
Quad9 Secure DoH resolver and Nym HTTP client. The client refused the request
before Load. After Load, the authenticated Quad9 lookup and original-host
TLS request reached `https://zecsite.org/` with HTTP 200. The elapsed time
for that request was 4,737 ms. The original listener owner returned its
graceful retirement receipt. Private scratch retains the exact requester
recipient. The probe used workstation TLS and emitted an Android Log stub
warning during OkHttp initialization, then continued successfully.
[Probe client](../../../.scratch/p063-implementation/quad9-public-probe/ProbeClient.java) ·
[Public request receipt](../../../.scratch/p063-implementation/quad9-public-probe/run-d2umha2g/http.log) ·
[SDK and retirement receipts](../../../.scratch/p063-implementation/quad9-public-probe/run-d2umha2g/)

This confirms one working Quad9/Nym pairing on the workstation. The
enabled Android viewer still needs the exact candidate profile exercised
through its production worker and explicit Start/Load, with authenticated
Android TLS and the required lifecycle and route-admission checks. Each
alternative preset needs its own qualification. The Settings chooser is
still a proposal.

### ARM64 Android viewer test prepared

`NymBrowsingDeviceTest` exercises the fixed pURL viewer, actual worker and
ordinary renderer with scripts and native network loads blocked. It checks
the disclosed destination and authenticated DNS name, cancellation before
worker creation, verified readiness with no page before Load, actual page
completion through the adapter, and explicit Stop with worker/proxy
retirement. The exact method requires an opt-in instrumentation argument
and the separate `crypto.crab.app.purl.nymacceptance` installation. Its
public destination is `https://zecsite.org/`. The method does not yet check
positive subresource delivery, native capability or loss recovery.
[Instrumented method](../../../app/src/androidTest/java/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L37)

The offline debug build assembled the ARM64 SDK and both APKs. The
disposable build substitutes the exact public requester from the workstation
receipt in the otherwise identical registry and changes only diagnostic
packaging. The APK check verified that the app contains this candidate and
the ARM64 Nym library, and that instrumentation is confined to its own test
APK. External entry activities and backup are disabled for the disposable
copy. The app requests INTERNET, ACCESS_NETWORK_STATE and the AndroidX
same-package signature permission. The test APK requests no permissions.
Ordinary pURL retains its empty production profile registry. Phone results
are pending separate approval of this package pair and exact test.
[Build receipt](../../../.scratch/p063-implementation/android-acceptance/build.log) ·
[APK identities and permissions](../../../.scratch/p063-implementation/android-acceptance/apk-receipt.json)

The authorized first Nokia run installed and removed only the two
disposable packages. Instrumentation reached the fixed Nym Activity and
its initial status, then stopped at an overstrict fixture assertion that
expected a WebView before Start. It never clicked Start. The fixture now
checks the Not Loaded status and zero requests before Start, then requires
the exact renderer and lease after readiness. It also observes the dialog
and controller after the asynchronous button callbacks run.
[First run](../../../.scratch/p063-implementation/android-acceptance/nokia-p85vfb5x/instrumentation.txt) ·
[Removal receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-p85vfb5x/cleanup.txt)

A second attempt reached the localized Not Loaded status and then failed
because the test compared the displayed label to the raw string resource.
The viewer strips the leading separator in `showPage`. The fixture now
checks the same viewer outcome tag used by the shared presentation. Neither
attempt initiated a Nym session, and the second run also removed both APKs.
[Second run](../../../.scratch/p063-implementation/android-acceptance/nokia-bad2hyzu/instrumentation.txt) ·
[Removal receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-bad2hyzu/cleanup.txt)

The third attempt verified the initial viewer outcome and zero requests.
Calling the Start view's listener produced no confirmation. A listener
return is insufficient to establish foreground or enabled state. The
original Activity refuses Start outside its foreground lifecycle and retires
the renderer on Stop. The run did not establish which guard refused the
action. The fixture now waits for an enabled, shown Start action in a focused
viewer before clicking. Both disposable packages were removed again.
[Third run](../../../.scratch/p063-implementation/android-acceptance/nokia-9e_bmj2f/instrumentation.txt) ·
[Removal receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-9e_bmj2f/cleanup.txt)

With the Nokia unlocked and the focused control checked, the identical app
APK passed confirmation cancellation and accepted explicit Start. Its
controller reported `UNAVAILABLE` before Load and both disposable packages
were removed. The production controller conflates invalid worker reply,
preparation conversion failure and early Binder loss in `UNAVAILABLE`.
The worker also uses a common refusal for network, verifier, native SDK
and local broker failures. The P-061 diagnostic reported more detail and
observed actual SDK startup failures with insufficient topology in an
earlier run. That history does not establish this run's cause.
[Fourth run](../../../.scratch/p063-implementation/android-acceptance/nokia-0m626a0o/instrumentation.txt) ·
[Removal receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-0m626a0o/cleanup.txt) ·
[P-061 comparison](../../verification/P-061-slice5.md)

The separate diagnostic APK can attach a fixed startup-stage label to an
authenticated failed reply and capture it in the same instrumentation
output. The stage does not grant authority and is bound to the original
worker, UID, epoch and generation. It carries no URL, requester identity,
system log or exception detail. The ordinary source set keeps the existing
production behavior.
[Disposable stage overlay](../../../.scratch/p063-implementation/android-acceptance/add-start-receipts.py)

The first stage receipt was `sdk-start`. The fixed native result category
then identified `sdk-directory`, which covers the SDK's missing-directory
or directory-query failures. The exact same requester still bound on the
workstation and delivered the approved Quad9-backed HTTPS request with
HTTP 200. Both Android attempts retired and removed the disposable packages.
The phone did not reach Load on either. The native result categories carry
no dynamic error, and Java's existing positive-port check still refuses all
failures.
[SDK Start receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-b90pzfl3/instrumentation.txt) ·
[SDK directory receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-bo9qqxkz/instrumentation.txt) ·
[Workstation control](../../../.scratch/p063-implementation/quad9-public-probe/run-bh1f5ruh/http.log)

The directory certificate chains observed from the workstation contain
HTTP certificate-revocation distribution points on `ye2.c.lencr.org`,
`ye.c.lencr.org`, `x1.c.lencr.org`, `x2.c.lencr.org` and
`crl.globalsign.com`. The verifier AAR includes these hosts in its scoped
CRL policy. P-061 merged that policy. P-063 imports only the verifier
classes and the ordinary pURL policy permits cleartext only for the
configured onion and I2P suffixes. This is an implementation difference
that can be tested without weakening TLS. It has not yet been established
as the cause of the Android directory failure.
[Observed certificate metadata](../../../.scratch/p063-implementation/android-acceptance/directory-certs/summary.txt) ·
[P-061 certificate finding](../../verification/P-061-slice1.md#failures-retained-and-correction) ·
[pURL network policy](../../../app/src/main/res/xml/viewer_network_security.xml)

The opt-in verifier observer on the Nokia then reported
`sdk-directory-certificate-revocation`. It recorded a fixed classification
from the verifier's warning during a failed directory request. It retained
no warning text and emitted no system logs. This confirms the failure is
in revocation verification and does not yet show which distribution point
or policy caused it. The intended behavior change in the comparison is
adding the five exact CRL hosts above to the disposable app's network policy. It retains
ordinary TLS and hostname verification, the exact requester, and the same
explicit Start/Load test. Phone execution requires separate approval for
that extra traffic. Both packages from the observation run were removed.
[Verifier classification](../../../.scratch/p063-implementation/android-acceptance/nokia-ambiuo3q/instrumentation.txt) ·
[Removal receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-ambiuo3q/cleanup.txt) ·
[Prepared test policy](../../../.scratch/p063-implementation/android-acceptance/crl-trial/res/xml/nym_acceptance_network_security.xml)

The comparison APK was built offline in a separate output directory.
Packaged manifest and resource inspection verified the five exact rules,
without subdomains. Its ARM64 JNI library is byte-identical to the failed
verifier control. The ordinary APK was separately rebuilt and checked for
exclusion of the candidate, observer and trial policy. App and test assembly,
debug lint and all 1,354 JVM tests passed. These APKs were used in the
separately approved phone experiment below. Ordinary routing authority
still requires the production acceptance gates.
[Comparison APK inspection](../../../.scratch/p063-implementation/android-acceptance/crl-trial/verification.txt) ·
[Ordinary exclusion and test count](../../../.scratch/p063-implementation/android-acceptance/ordinary-final-exclusion.txt)

### Approved Nokia revocation comparison

The approved run passed on the Nokia with Android 14/API34 and ARM64. The
fixed pURL viewer checked the disclosed Quad9 resolver, cancelled one
confirmation, confirmed a fresh Start and verified Ready with a matching
renderer lease and zero requests before Load. Explicit Load rendered
`https://zecsite.org/` with scripts and native browser network loads
blocked. Stop reached the tested controller's terminal state. The runner
removed both disposable packages and verified that they were absent.
[Instrumentation result](../../../.scratch/p063-implementation/android-acceptance/nokia-bfn2um8_/instrumentation.txt) ·
[Removal receipt](../../../.scratch/p063-implementation/android-acceptance/nokia-bfn2um8_/cleanup.txt) ·
[Exact APKs](../../../.scratch/p063-implementation/android-acceptance/nokia-bfn2um8_/apk-receipt.json)

The failed revocation control and the passing APK have byte-identical
ARM64 Nym JNI libraries. The disassembly matches for the Nym viewer,
controller, worker, requester policy, resolver, HTTP client, connector and
instrumentation class. The APKs were rebuilt separately and also differ
in some packaged DEX and unrelated raster libraries. The experiment tested
all five exact CRL hosts together. Individual host contact and necessity
were outside the observation.
[Artifact comparison](../../../.scratch/p063-implementation/android-acceptance/nokia-bfn2um8_/artifact-comparison.txt) ·
[Observed certificate distribution points](../../../.scratch/p063-implementation/android-acceptance/directory-certs/summary.txt)

The user separately approved carrying the five tested exact-domain
exceptions into the ordinary pURL configuration. This setting applies to
connections in pURL to those hosts. Nym's URL-aware page admission and
TLS verification still govern browsing. The Nokia result applies to the
paired artifacts and predates the later worker ownership and command
admission changes. Release qualification for the current sources remains open.
[Android network security configuration](https://developer.android.com/privacy-and-security/security-config) ·
[Nym destination policy](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java)

A clean ordinary debug build also passed app and test assembly, JVM tests
and debug lint. The 1,354 JVM tests had zero failures, errors or skips.
APK DEX/native inspection verified that the candidate ID
and requester, the instrumented method and the optional Nym JNI library
were absent from the normal APK built without the native opt-in.
[Ordinary build](../../../.scratch/p063-implementation/android-acceptance/ordinary-build.log) ·
[APK exclusion](../../../.scratch/p063-implementation/android-acceptance/ordinary-apk-exclusion.txt)

An incremental return to ordinary assembly retained the optional ARM64
library even though the application ID and DEX had reverted. A fresh
`:app:clean` and ordinary assembly removed it in that build.
[Clean restoration](../../../.scratch/p063-implementation/android-acceptance/ordinary-restored-exclusion.txt)

### Native build transition

The optional build task now owns the same JNI source directory and verifier
JAR in both modes. Native inputs still require all three explicit properties.
Without them the task replaces its previous outputs with an empty JNI
directory and empty verifier JAR. AGP sees the removal in the same inputs
when switching modes in an existing build directory.
[Gradle task](../../../gradle/nym-native.gradle)

The native-enabled debug and unsigned release APKs contained the ARM64 Nym
library and verifier class, with the diagnostic fixture excluded. The next
ordinary debug and unsigned release builds used the same tree without a
clean. APK inspection found neither the library nor the verifier class in
either ordinary artifact. The partial-property configuration was refused.
Debug lint and all 1,354 JVM tests passed. All four Rust listener and
worker-slot tests passed with loopback binding available. The initial
sandboxed run refused that binding and was retained.
[Native-enabled APKs](../../../.scratch/p063-implementation/native-packaging-transition/enabled.txt) ·
[Ordinary APKs and JVM count](../../../.scratch/p063-implementation/native-packaging-transition/disabled-without-clean.txt) ·
[Ordinary assembly and lint](../../../.scratch/p063-implementation/native-packaging-transition/disabled-without-clean.log) ·
[Rust tests](../../../.scratch/p063-implementation/native-packaging-transition/host-native-tests.log)

These are build and workstation results. The separate [Nokia comparison](#approved-nokia-revocation-comparison)
records the later phone result.

### Qualification expiry for an active generation

B-1 requires the selected requester and resolution mode to have current
evidence. Its earlier registry checked only the identity of a registered
profile. Each profile now requires an explicit validity window, inclusive
at its start and exclusive at its end. The controller starts only from the
exact profile instance it disclosed. The worker independently looks up the
evidence ID and refuses a missing or expired parent deadline.
[SPEC B-1](../../SPEC.md#b-1-routing-choice) ·
[Profile and expiry checks](../../../app/src/main/java/crypto/crab/app/purl/nym/NymRequesterPolicy.java#L28)

The app samples the local calendar clock for the evidence window and uses
Android's monotonic elapsed clock to cap the lifetime of a granted
generation. The existing Binder Start includes that same-boot deadline.
The worker may shorten it, including if the local wall time advances
before the worker accepts Start. A wall-clock rollback cannot extend the
grant. Once one owner observes expiry, it cannot reuse that grant on a
later clock reading. The worker checks before native startup, before
reporting readiness and at the original listener and broker. Its watchdog
also retires an expired worker during startup. The controller's renderer
and HTTP client predicate rechecks the cap before requests.
[Android clock contract](https://developer.android.com/reference/android/os/SystemClock#elapsedRealtime()) ·
[Controller deadline and admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L155) ·
[Worker admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L121)

The production registry is empty. This change supplies no production
validity dates or requester admission, and uses the local system clock
for a fresh Start. It does not supply remote evidence withdrawal or a
trusted-time service. The previously prepared phone comparison stays
paired to its original control APK so the certificate policy remains
the variable under test.

The deterministic clock tests cover both validity boundaries, refusal of
an unregistered profile, refusal of a missing parent deadline, a shorter
worker window and rollback during the accepted generation. The localhost
test established an admitted SOCKS connection, then saw expiry close the
broker and reject an HTTP adapter call before resolution. App and test
assembly, debug lint and all 1,359 JVM tests passed. The ordinary APK
contains the new gate and excludes the JNI and diagnostic requester.
[Build and APK results](../../../.scratch/p063-implementation/qualification-expiry/final-summary.txt) ·
[Clock fixtures](../../../app/src/test/java/crypto/crab/app/purl/nym/NymRequesterPolicyTest.java) ·
[Localhost expiry fixture](../../../app/src/test/java/crypto/crab/app/purl/nym/NymNativeRouteHttpTest.java#L79)

### Android worker expiry with a controlled local listener

Three instrumentation cases passed on the owned read-only Android 11/API30
x86_64 workstation emulator. The disposable `crypto.crab.app.purl.nymexpiry`
APK used the production `NymWorkerService` and managed broker, an explicit
fixture qualification and a loopback-only stand-in for the JNI client. The
stand-in writes an owned verifier witness and opens a local listener. It has
no SDK, DNS or remote transport. The Android test talks to the private
service over its actual Binder, with the same Start fields as the viewer.
[Test source](../../../.scratch/p063-implementation/android-expiry/test/crypto/crab/app/purl/nym/NymQualificationExpiryDeviceTest.java) ·
[Source and APK hashes](../../../.scratch/p063-implementation/android-expiry/artifact-sha256.txt)

- Missing and elapsed deadlines each returned authenticated `UNAVAILABLE`
  with no broker port and no verifier witness. The original Binder died
  and the captured own-UID process had a fresh kernel absence observation.
- A future deadline produced the original `READY` and explicit `LOAD_ARMED`
  replies. A local SOCKS greeting succeeded on the worker broker. Without
  an explicit Stop, expiry closed that connection and retired the original
  Binder and process within 2.5 seconds of the supplied deadline. The
  elapsed test time was 6.353 seconds for a six-second deadline.
[Three connected results](../../../.scratch/p063-implementation/android-expiry/connected-results.xml) ·
[Isolated runner](../../../.scratch/p063-implementation/android-expiry/emulator-run.log)

The earlier launch using NVIDIA Vulkan crashed before instrumentation.
The documented Intel profile boots with Vulkan disabled. The Android test
engine also dropped a custom environment variable for the private ADB
port. The client wrapper now reads that port locally and accepts only the
owned emulator serial. USB and network discovery were disabled.
[Earlier GPU attempt](../../../.scratch/local-test-p7dZtLa3/emulator.log) ·
[Earlier ADB attempt](../../../.scratch/local-test-iW3BTZKl/device-tests.log)

This covers the Android service, broker and process boundary under a
controlled local listener. The [Nokia comparison](#approved-nokia-revocation-comparison)
used the earlier ARM64 artifacts. Its scope excludes the ownership changes
exercised here.

After retaining the diagnostic APK pair, a clean ordinary debug and
instrumentation build passed. APK inspection verified the ordinary package
IDs and fixture exclusion, including the synthetic requester, verifier
witness and diagnostic test method.
[APK isolation check](../../../.scratch/p063-implementation/android-expiry/artifact-contents.txt)

### Finite HTTP response time

B-2 requires finite connection and response limits. The Nym broker already
limits physical sessions to 16, with a 5-second framing window, a 60-second
idle limit, and a 15-minute absolute connection lifetime. The Nym HTTP
adapter now also uses that existing 15-minute lifetime as an absolute
per-call cap, including the response body. Its 20-second connect timeout
and 45-second read and write timeouts still apply. A failed main-document
body uses the viewer's existing page failure state. The callback matches
the original renderer and navigation token so a stale response cannot mark
a later page as failed.
[SPEC B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Nym broker lifetime](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L128) ·
[HTTP client cap](../../../app/src/main/java/crypto/crab/app/purl/nym/NymHttpClient.java#L24) ·
[OkHttp 5.5.0 call timeout](https://github.com/square/okhttp/blob/parent-5.5.0/okhttp/src/commonJvmAndroid/kotlin/okhttp3/OkHttpClient.kt#L1012) ·
[Page failure ownership](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1751)

The controlled fixture uses the managed broker, authenticated resolver TLS
and original-host HTTPS to an owned SOCKS peer. The server sends HTTP 200
headers and one body byte, then holds the remaining byte. The test checks
the production 15-minute setting and shortens the single fixture call to
three seconds. It observes an incomplete-body failure and closure of the
peer connection. This check covers the HTTP adapter. Native browser WSS and
form admission still need their required provider evidence.
[Response deadline fixture](../../../app/src/probeFixtures/java/crypto/crab/app/purl/nym/NymDohResolverTest.java#L61)

The fixture passed on the JVM and on the owned Android 11/API30 x86_64
emulator. Debug app and instrumentation assembly, debug lint and all 1,360
JVM tests passed. The connected test exercised the HTTP client and broker.
The viewer's page failure state and live Nym traffic were outside that test.
[JVM and build results](../../../.scratch/p063-implementation/response-deadline/summary.txt) ·
[Android result](../../../.scratch/p063-implementation/response-deadline/connected-results.xml)

### Android worker retirement on owner loss

All three cases passed on the owned Android 11/API30 x86_64 guest. The
disposable package runs the production `NymWorkerService` and managed
broker with a local JNI stand-in and a fixture qualification. A separate
same-UID process owns the callback Binder supplied in Start. The observer
holds the original Android service binding through each measurement. It
does not send Stop. This isolates the worker watchdog and death-recipient
paths from ordinary teardown caused by the observer unbinding.
[Worker source](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L54) ·
[Fixture and process observations](../../../.scratch/p063-implementation/android-parent-loss/test/crypto/crab/app/purl/nym/NymWorkerOwnerLossDeviceTest.java) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-parent-loss/artifact-sha256.txt)

- With no Start submitted, the original unclaimed Binder and own-UID
  kernel process retired while the observer was still bound. No verifier
  witness was written. The whole case took 10.289 seconds.
- After the original worker entered held native startup, terminating the
  callback-owner process killed its original Binder. The worker's Binder
  died and the captured kernel process was absent while startup remained
  held. The worker emitted no READY. The whole case took 0.999 seconds.
- Once the ready worker confirmed ARM_LOAD and its broker completed a
  local SOCKS greeting, terminating the callback-owner process again
  retired the original worker Binder and kernel process. The open socket
  closed. The whole case took 0.476 seconds.
[Connected test results](../../../.scratch/p063-implementation/android-parent-loss/connected-results.xml)

Debug assembly, the focused `NymNativeRouteHttpTest` JVM class and debug
lint passed. The first emulator launch selected NVIDIA Vulkan and crashed
before instrumentation. The retry used Intel graphics with Vulkan
disabled and completed all three cases. Diagnostic APK inspection
identified the separate owner process and confirmed fixture packaging.
The next ordinary build must clean and verify fixture exclusion, per the
repository's diagnostic build procedure. The shared Gradle queue was
released to zCat after the connected run.
[Failed emulator launch](../../../.scratch/local-test-jfvNV5oV/emulator.log) ·
[Passing runner](../../../.scratch/p063-implementation/android-parent-loss/emulator-run.log) ·
[Diagnostic APK check](../../../.scratch/p063-implementation/android-parent-loss/diagnostic-apk-contents.txt)

The fixture has no upstream transport. These tests cover original Android
worker retirement and broker closure with a controlled listener. Native
SDK retirement under live traffic, fresh viewer recovery and predecessor
reconciliation have their own acceptance gates.

### Persisted worker ownership and fresh-parent admission

The preceding controller released its Nym reservation after original Binder
death and proxy cleanup. A fresh pURL process had no predecessor identity in
the process-local coordinator. B-2 requires original worker and resource
retirement before granting successor authority.
[SPEC B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Process-local coordinator](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeFormProxyCoordinator.java#L220)

The new implementation reuses I2P's process-start-ticks and signal-zero
retirement checks. A private no-backup record contains the current kernel
boot ID, a binding epoch and the claimed worker's PID and process start
ticks. Locking serializes reservation, claim and cancellation. A bounded
record is written through a forced staged file and atomic replacement.
The worker claims the exact epoch before returning its Binder. This places
the original process observation before verifier, SDK and broker effects.
An epoch that never claimed may be fenced or superseded. Its delayed binding
cannot claim or start native work. A same-boot bound predecessor requires
the original process to be absent. A different kernel boot excludes the
previous incarnation. Unknown records and inaccessible or reused same-boot
PIDs fail closed. The app never sends a terminating signal to a stored PID.
[Ownership transitions](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerOwnership.java) ·
[Worker claim](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L62) ·
[Own-UID process proof](../../../app/src/main/java/crypto/crab/app/purl/i2p/I2pProcessIdentity.java)

The controller checks or writes the record off the UI thread before binding.
A confirmed Start cancelled during that check cannot issue a delayed bind.
Once the bind was attempted, Stop requires a fenced unclaimed epoch or
proof of the claimed process's retirement. If the controller received a
Binder, its original death remains required too. The existing renderer and
proxy barriers still govern final release. A fresh session remains explicit.
[Controller admission and retirement](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java)

The affected Java sources compiled on the workstation with the pinned
Android and test dependencies outside the shared Gradle queue. Five focused
JVM cases passed, covering live and retired originals, delayed claims,
unclaimed cancellation, changed boot and unproved or malformed state. A
separate Linux process holding the record lock prevented reservation and
left the record absent. Releasing that lock allowed the same method to
write the pending epoch. The Android fixture and instrumentation sources
compiled separately before the connected run recorded below. The preceding
Android owner-loss results apply to the earlier worker code.
[JVM results](../../../.scratch/p063-implementation/worker-ownership/focused-junit.log) ·
[Process-lock observation](../../../.scratch/p063-implementation/worker-ownership/host-record-lock.log) ·
[Android fixture source](../../../.scratch/p063-implementation/android-worker-ownership/test/crypto/crab/app/purl/nym/NymWorkerOwnershipDeviceTest.java)

### Original Binder command admission

The earlier integrated controller marked Start sent as soon as it received
the service callback. Its command executor checked the state before reading
qualification and assembling the message. Stop could revoke between that
check and dispatch. P-061 already handles that order by claiming exactly
one Start after the external check on the original binding. The integrated
controller now uses the same ordering principle.
[Prototype Start boundary](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/PhoneStartBoundary.java#L6) ·
[SPEC B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor)

The executor rechecks the original app-default network and profile deadline,
builds the message and then takes the one-time Start or Load claim. Stop
and Binder death revoke both claims. If revocation wins before Start, no
Start is sent and the original binding is retired. If Start already claimed
authority, Stop goes through the same command executor after it. No IPC or
network query runs under the small admission monitor. Revoked readiness and
Load replies do not grant authority. This check samples the network before
dispatch. The service's original-network callback still owns worker-side
loss and replacement after Start.
[Claims](../../../app/src/main/java/crypto/crab/app/purl/nym/NymCommandAdmission.java) ·
[Controller dispatch](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L168) ·
[Worker network watch](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L190)

Three focused JVM tests passed for competing revocation, one claimed Start
and one Load. The five persisted-ownership cases also passed on the updated
sources. The Android instrumentation now has a held network-check case
through the actual controller and its original private Binder, paired with a
positive case using the same path. Both are covered in the connected run
below.
[Eight focused JVM results](../../../.scratch/p063-implementation/command-admission/focused-junit.log) ·
[Android controller cases](../../../.scratch/p063-implementation/android-worker-ownership/test/crypto/crab/app/purl/nym/NymWorkerOwnershipDeviceTest.java)

### Android validation of persisted ownership and command admission

Six cases passed on the owned Android 11/API30 x86_64 emulator. The
disposable package used the current production controller, admission
record, service and broker with the same loopback-only JNI stand-in.
The runner disabled USB discovery. No public Nym requester was used.
[Connected results](../../../.scratch/p063-implementation/android-worker-ownership/connected-results.xml) ·
[Source and APK hashes](../../../.scratch/p063-implementation/android-worker-ownership/artifact-sha256.txt) ·
[Diagnostic APK inspection](../../../.scratch/p063-implementation/android-worker-ownership/diagnostic-apk-contents.txt)

- The unclaimed binding still retired while bound. Death of the callback
  owner during held native startup and after Ready caused retirement of
  the original Binder and kernel process. The ready case closed the
  original open broker socket.
- A different Android process attempted to reserve a successor while the
  original was ready and was refused. It reserved successfully only after
  original Binder death and a fresh kernel absence observation. Binding
  the successor left the verifier witness unchanged. Explicit Start made
  the distinct successor ready and updated the witness to its PID.
- The integrated controller reached its post-bind network check on the
  command executor. Stop during the held check retired the original
  worker without entering the verifier. Releasing the check without Stop
  reached the verifier and Ready on the original worker. A later Stop
  retired it and released the controller.
[Instrumentation source](../../../.scratch/p063-implementation/android-worker-ownership/test/crypto/crab/app/purl/nym/NymWorkerOwnershipDeviceTest.java)

The diagnostic build and debug lint passed with the eleven selected JVM
cases. This run establishes the Android process and controller boundaries
under the controlled listener. Public Nym startup, actual viewer Load and
navigation recovery, and native SDK retirement require separate evidence.
[Isolated runner](../../../.scratch/p063-implementation/android-worker-ownership/emulator-run.log)

A clean ordinary rebuild then passed debug app and instrumentation assembly,
debug lint and all 1,368 JVM tests. APK inspection found the current
ownership and command-admission classes in ordinary pURL and verified that
the disposable processes, fixture profile, instrumented fixture class and
optional Nym JNI library were excluded.
[Ordinary build](../../../.scratch/p063-implementation/android-worker-ownership/ordinary-build.log) ·
[JVM counts](../../../.scratch/p063-implementation/android-worker-ownership/ordinary-jvm-count.txt) ·
[Ordinary APK check](../../../.scratch/p063-implementation/android-worker-ownership/ordinary-apk-contents.txt)

### Controlled Android viewer page and stylesheet

The Android 11/API30 x86_64 emulator ran the current pURL viewer using its
production controller, worker, managed broker, DNS-over-HTTPS resolver,
HTTP adapter and WebView. The disposable package replaced the SDK with a
worker-local SOCKS peer and used a separate fixture profile and trust
anchor. The peer served only its loopback listener and dispatched a closed
set of exact numeric SOCKS targets locally.
[Fixture peer](../../../.scratch/p063-implementation/android-controlled-browsing/java/crypto/crab/app/purl/nym/NymNative.java) ·
[Fixture instrumentation](../../../.scratch/p063-implementation/android-controlled-browsing/test/crypto/crab/app/purl/nym/NymControlledBrowsingDeviceTest.java) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-controlled-browsing/artifact-sha256.txt)

The test cancelled the initial Start confirmation and confirmed a
separate Start. With the original worker and matching renderer lease
ready, the peer still had no dial or request receipt. After explicit
Load, it verified A and AAAA queries over authenticated HTTPS for
`site.example` and `assets.example`. The original WebView rendered the
page title and the peer received both the HTTPS document and cross-host
stylesheet GET with their original Host headers. Stop removed the route,
retired the exact kernel worker and produced no additional request by
completion. Scripts and native browser network loads stayed blocked.
The first test reached the receipt assertion but used `String.lines()`,
which is unavailable on that Android version. Replacing it in the
fixture allowed the full test to pass. The runtime result establishes the
controlled viewer adapter journey and applies only to this cell. The
[Nokia comparison](#approved-nokia-revocation-comparison) supplies separate
public Nym evidence for the earlier ARM64 pair.
[First test result](../../../.scratch/p063-implementation/android-controlled-browsing/initial-connected-results.xml) ·
[Passing test result](../../../.scratch/p063-implementation/android-controlled-browsing/connected-results.xml) ·
[Diagnostic APK inspection](../../../.scratch/p063-implementation/android-controlled-browsing/diagnostic-apk-contents.txt)

The approved five-host policy is now in the ordinary app resource. After
the diagnostic, a clean debug app and instrumentation rebuild and debug
lint passed. Inspection of the manifest-selected policy verified the five
exact CRL domains with subdomain matching disabled and the original onion
and I2P rules. The ordinary APKs exclude the fixture CA, key, resolver
profile, worker stand-in and instrumentation class.
[Ordinary policy source](../../../app/src/main/res/xml/viewer_network_security.xml) ·
[Packaged policy](../../../.scratch/p063-implementation/android-controlled-browsing/ordinary-network-security.xml) ·
[Ordinary APK check](../../../.scratch/p063-implementation/android-controlled-browsing/ordinary-apk-contents.txt) ·
[Clean build and lint](../../../.scratch/p063-implementation/android-controlled-browsing/ordinary-build.log)

### Current ARM64 release acceptance preparation

B-13 requires release evidence. The successful Nokia package declares
`android:debuggable="true"`. A separate recipe now selects the
non-debuggable release build type and reuses pURL's existing local
instrumentation signing script. It substitutes the current requester
registry with the same exact Quad9 pairing as the previous successful
Nokia APK. That replacement is limited to the disposable acceptance package
and has a one-day test window. The updated recipe also supplies that
package's release-qualification override described below. Its current
worker, controller, browser and production five-host XML are ordinary
sources. The old diagnostic Start-stage observer and policy overlay are
absent from this recipe.
[SPEC B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status) ·
[Existing release instrumentation setup](../../../scripts/test-release.init.gradle) ·
[Disposable build recipe](../../../.scratch/p063-implementation/android-release-acceptance/build-release.sh) ·
[Variant source selection](../../../.scratch/p063-implementation/android-release-acceptance/acceptance.init.gradle)

The staged registry compiled against the pinned dependency classpath.
The package verifier checks the exact two package IDs and their permission
envelope, non-debuggable target, common test signing certificate, true
AArch64 Nym JNI and the managed worker classes. It also compares the
manifest-selected network policy with the current ordinary XML. The
existing restricted phone runner still uses the same exact Start/Load/Stop
test and disposable package names from the approved Nokia run.
The verifier refused that earlier debug pair at its non-debuggable target
check. SDK signature inspection confirmed the earlier app and test APKs
share one signer.
[Staging and compiled preflight](../../../.scratch/p063-implementation/android-release-acceptance/preflight.txt) ·
[APK verifier](../../../.scratch/p063-implementation/android-release-acceptance/verify-apks.py) ·
[Negative control](../../../.scratch/p063-implementation/android-release-acceptance/acceptance-negative-control.txt)

In the existing ordinary and successful Nokia debug APKs, every packaged
ARM64 shared library's load segments had at least 16 KiB ELF alignment,
including the actual Nym JNI in the latter. Both APKs passed the SDK's
16 KiB ZIP alignment check. These are packaging observations. They do
not identify the Nokia's actual process page size or establish a 16 KiB
Android runtime result. The current release result is recorded below.
[ELF alignment](../../../.scratch/p063-implementation/android-release-acceptance/arm64-elf-alignment.txt) ·
[APK alignment](../../../.scratch/p063-implementation/android-release-acceptance/arm64-zip-alignment.txt)

### Scoped cross-process logging test preparation

B-5 applies to routine Nym startup, request and failure paths in both
processes, in debug and release. The ordinary Direct/Tor instrumentation
captures Logcat for its main PID only. It cannot supply a Nym worker control.
The current Nym worker maps a caught runtime startup failure to its fixed
UNAVAILABLE reply. The native entry point maps the SDK's returned errors to
fixed integer categories. These source observations do not establish what
the entire installed verifier or native dependencies emit at runtime.
[SPEC B-5](../../SPEC.md#b-5-routine-network-logging) ·
[Existing capture implementation](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NetworkLoggingTest.java#L184) ·
[Nym worker failure handling](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L150) ·
[Native startup categories](../../../app/src/main/nym/src/lib.rs#L13)

A separate emulator-only fixture extends the passing controlled TLS and
viewer journey. The successful branch supplies a synthetic URL query and
HTML body. The failed branch throws a separately prepared synthetic
startup exception at the verifier boundary and checks receipt of the
existing terminal failure. Each capture filters to the exact main or
original worker PID. Independent control text from each process is
required before interpreting absence of the synthetic input in that
process's log. The same fixture source is selectable for debug and the
repository's locally signed release variant. Nokia logs are outside
this fixture.
[Fixture instrumentation](../../../.scratch/p063-implementation/android-nym-logging/test/crypto/crab/app/purl/nym/NymLoggingDeviceTest.java) ·
[Worker fixture](../../../.scratch/p063-implementation/android-nym-logging/java/crypto/crab/app/purl/nym/NymNative.java) ·
[Variant runner](../../../.scratch/p063-implementation/android-nym-logging/run-emulator.sh)

The app-side fixture and instrumentation sources compiled using the pinned
Android and dnsjava classpath with stand-in fixture resource IDs for the
standalone compile. The connected debug result is recorded below. Its
scope is the controlled Java startup, failure and HTTP adapter paths.
Actual Nym SDK, platform verifier and browser-wide log evidence remain
separate.
[Compile preflight](../../../.scratch/p063-implementation/android-nym-logging/preflight/compile.log)

### Captured network changes before worker Start

B-2 requires loss or replacement of the captured default network to close
admission. The earlier parent sampled the selected network at confirmation
and before dispatch. The worker registered its callback only after Binder
Start. Those two samples could both match when a reported loss and
recovery occurred during the parent's asynchronous preparation.
[SPEC B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[P-061 default-network watch](../../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/PhoneNetworkWatch.java#L23)

The parent now registers the captured-network callback and rechecks the
network before submitting the disk reservation or binding. The parent
and worker use the same original-network, capabilities and blocked-status
rules. A loss observation reaches the controller's existing revocation
and retirement path. A later availability observation grants no Start or
Load. The parent removes its observer on Stop. The worker still owns its
own watch and retirement path after parent loss. No network or VPN
settings are changed.
[Parent registration and recheck](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L113) ·
[Shared callback](../../../app/src/main/java/crypto/crab/app/purl/nym/NymDefaultNetworkWatch.java) ·
[Worker registration](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L136)

The current Java classes compiled and the eight focused command and
ownership JVM regressions passed. A separate Android fixture compiles
an added case that holds the production controller before binding,
delivers loss followed by availability through its original callback
while the guest network stays unchanged, and checks retirement with
zero attempted bindings or verifier work. That controlled runtime case
and the current ARM64 release acceptance remain pending the shared
window. The six earlier Android cases are preserved with their
original source and artifact hashes.
[JVM results](../../../.scratch/p063-implementation/parent-network-watch/focused-junit.log) ·
[New fixture](../../../.scratch/p063-implementation/android-network-watch/test/crypto/crab/app/purl/nym/NymWorkerOwnershipDeviceTest.java#L164)

### Release configuration check at Start and renderer admission

A qualified requester alone previously supplied the Start preflight.
B-13 separately requires a verified release configuration and unavailable
state on other configurations. The viewer now also requires an approved
Android API, process page size, WebView package and version code, with a
64-bit ARM64 non-debuggable app and a Nym native library on its class
loader's native search path. The worker and renderer still require their
original bind and lease evidence. The release registry is empty until
real results qualify a configuration.
[SPEC B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status) ·
[Release admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java)

The controller checks before allocating a reservation or binding. It
checks again before admitting the renderer's lease. Android can report
the prospective provider before WebView is loaded, and the actually loaded
provider afterwards. If the loaded provider differs from the verified
configuration, the controller refuses the lease and retires the worker
without page traffic. The viewer uses the existing unavailable message.
[Controller](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java) ·
[Viewer preflight](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java) ·
[Android WebView provider observation](https://developer.android.com/reference/android/webkit/WebView#getCurrentWebViewPackage())

The disposable release recipe keeps the ARM64, non-debuggable and library
checks and confines the temporary configuration override to the
acceptance package. The emulator logging and network-owner fixtures
each have a separate override restricted to their existing API30 x86_64
guest package. Earlier proof artifacts were preserved. No override is
added to ordinary sources.
[Release override staging](../../../.scratch/p063-implementation/android-release-acceptance/stage-profile.py)

The updated Java classes and three scoped fixture overrides compiled.
Thirteen focused JVM tests passed, including separate refusals for a
different API, page size, provider identity, provider version, missing
configuration, 32-bit process, different primary ABI and debuggable
variant. Actual library discovery, provider admission and release-mode
traffic still require Android runtime verification.
[Focused JVM results](../../../.scratch/p063-implementation/release-admission/focused-junit.log) ·
[Fixture compile](../../../.scratch/p063-implementation/release-admission/fixture-compile.log)

### Non-debuggable ARM64 Nokia release and configuration receipt

The source-matched disposable release app and its same-signed
instrumentation companion built offline. APK inspection verified the
non-debuggable target, exact permission set, original requester, pinned
ARM64 Nym JNI and the current ownership and Start code. Gradle's optimized
release resources rename the XML archive entry. The verifier now resolves
the manifest's resource ID through the APK's resource table and compares
the actual compiled XML with the ordinary five-host policy.
[Build](../../../.scratch/p063-implementation/android-release-acceptance/build.log) ·
[APK checks](../../../.scratch/p063-implementation/android-release-acceptance/verification.log) ·
[Source hashes](../../../.scratch/p063-implementation/android-release-acceptance/source-sha256.txt)

The same approved Start/Load/Stop test passed on the Nokia, reporting
API34 and ARM64. It cancelled the first confirmation, started a
fresh worker, observed an empty viewer before Load, rendered
`https://zecsite.org/` with Quad9 selected and scripts off, and saw the
current controller reach STOPPED after Stop. Both disposable packages
were removed and confirmed absent. This is positive release-mode
evidence with the current worker ownership and command fences.
[Instrumentation](../../../.scratch/p063-implementation/android-release-acceptance/nokia-r6h4wwsd/instrumentation.txt) ·
[APK identities](../../../.scratch/p063-implementation/android-release-acceptance/nokia-r6h4wwsd/apk-receipt.json) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-acceptance/nokia-r6h4wwsd/cleanup.txt)

The release APK also passed the 16 KiB ZIP alignment check. The packaged
Nym library has 16 KiB ELF load alignment. The separately approved
configuration receipt ran the same Start, Load and Stop test with the
byte-identical release app and a same-signed instrumentation companion
with no permissions. It passed and reported API 34, ARM64, 4,096-byte
process pages, and `com.google.android.webview` version code `810305003`
from Android's loaded provider. Both disposable packages were removed
and confirmed absent. Runtime evidence covers this 4 KiB configuration.
Ordinary release admission awaits the remaining B-13 evidence.
[Release alignment](../../../.scratch/p063-implementation/android-release-acceptance/release-alignment.txt) ·
[Receipt build](../../../.scratch/p063-implementation/android-release-configuration/build.log) ·
[Receipt instrumentation](../../../.scratch/p063-implementation/android-release-configuration/nokia-1983892t/instrumentation.txt) ·
[APK identities](../../../.scratch/p063-implementation/android-release-configuration/apk-receipt.json) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-configuration/nokia-1983892t/cleanup.txt)

### Android debug logging result for both pURL processes

Both scoped cases passed on the owned Android 11/API30 x86_64 emulator.
The controlled page and its stylesheet loaded after explicit Start and
Load. The other case threw the synthetic startup exception in the
original worker, exercised its terminal failure reply, and retired it.
Each case observed independent positive Logcat markers in the main app
and original worker PID. The synthetic query, body or startup token was
absent from both captured logs. Debug assembly, the focused JVM checks
and lint passed. The runner used the private emulator transport with USB
discovery disabled and stopped its emulator on completion.
[Connected results](../../../.scratch/p063-implementation/android-nym-logging/debug-evidence/connected-results.xml) ·
[Debug source and APK hashes](../../../.scratch/p063-implementation/android-nym-logging/debug-evidence/artifact-sha256.txt) ·
[Runner](../../../.scratch/p063-implementation/android-nym-logging/emulator-run-debug.log)

The debug result applies to the local TLS and startup stand-ins. Release
capture and logging evidence for the actual native SDK and verifier
remain open. The debug fixture is archived. Clean ordinary APK
restoration follows the remaining disposable emulator checks.

### Controlled viewer recovery after Stop and recreation

B-2 requires an explicit fresh Start and Load after Stop and recreation.
The local TLS fixture now has a separate test for this sequence through
the production viewer and controller. It checks an empty renderer before
Load, exact page and stylesheet deliveries after Load, retirement of the
original worker, and no replay following either Stop or recreation. It
also checks that a fresh renderer starts with a zero request count so the
display cannot report the preceding page's requests as its own.

The fixture and its API30 x86_64-only admission override passed Java
compile preflight. Its runner uses the owned emulator with USB discovery
disabled. The previous controlled browsing artifacts and the Nokia
release APK are preserved.
[SPEC B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Recovery test](../../../.scratch/p063-implementation/android-nym-recovery/test/crypto/crab/app/purl/nym/NymRecoveryDeviceTest.java)

The first emulator run loaded the initial page and stylesheet, stopped the
original worker, and exposed a stale request count on the next Start. The
empty second renderer displayed two requests from the first renderer. The
page state already belonged to the new renderer, while the counters and
page-completion flag belonged to the Activity and were only reset at Load.
The correction resets that bookkeeping only when Nym creates a new
renderer. Repeated readiness updates on an existing renderer preserve its
counts. The original failure and APK pair are archived. The Nokia
configuration receipt precedes this correction.
[First runtime result](../../../.scratch/p063-implementation/android-nym-recovery/first-run-evidence/connected-results.xml) ·
[First APK and source identities](../../../.scratch/p063-implementation/android-nym-recovery/first-run-evidence/artifact-sha256.txt) ·
[Renderer preparation](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L133)

The corrected API30 x86_64 run passed the full sequence. After the first
Stop, a fresh Start created a distinct worker and an empty renderer with
zero requests. Recreating that viewer retired its worker. The local TLS
fixture saw no replay while the viewer was empty. Only the subsequent
explicit Start and Load delivered the second page and stylesheet, and the
last Stop retired the third worker. The controlled fixture passed debug
assembly, focused JVM checks and lint. Its emulator stopped on completion.
This proves local viewer recovery with a controlled transport. Integrated
recovery through the public Nym requester after a real network change
remains open.
[Corrected runtime result](../../../.scratch/p063-implementation/android-nym-recovery/corrected-run-evidence/connected-results.xml) ·
[Corrected APK and source identities](../../../.scratch/p063-implementation/android-nym-recovery/corrected-run-evidence/artifact-sha256.txt) ·
[Runner cleanup](../../../.scratch/p063-implementation/android-nym-recovery/corrected-run-evidence/emulator-run.log)

A clean ordinary build after the recovery correction passed debug and
test APK assembly, lint, and all 1,370 JVM tests. APK inspection checked
the ordinary package IDs, excluded the controlled trust resources,
diagnostic tests and candidate registry, and checked all five exact CRL
hosts in the manifest-selected policy. The ordinary debug build without
the optional native SDK inputs contains no Nym JNI library. The
non-debuggable Nokia build above separately verified the actual ARM64
library.
[Ordinary build](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-build.log) ·
[JVM results](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-jvm-count.txt) ·
[APK contents](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-apk-contents.txt)

### Non-debuggable Android logging fixture

Both synthetic logging cases also passed on the API30 x86_64 emulator
using a non-debuggable, locally signed release APK. The main and original
worker logs each contained their positive markers. Neither log contained
the synthetic request or startup exception token. The fixture delivered
the page and stylesheet through its owned TLS transport, and the separate
startup-exception case retired the worker. Release assembly, focused JVM
checks and lint passed. The emulator stopped and both ordinary debug APKs
retained their verified hashes. These observations apply to the
controlled transport and synthetic startup failure. The actual SDK and
platform verifier have separate runtime logging evidence requirements.
[Release runtime results](../../../.scratch/p063-implementation/android-nym-logging/release-evidence/connected-results.xml) ·
[Release APK inspection](../../../.scratch/p063-implementation/android-nym-logging/release-evidence/app-badging.txt) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-nym-logging/release-evidence/artifact-sha256.txt) ·
[Runner cleanup](../../../.scratch/p063-implementation/android-nym-logging/release-evidence/emulator-run-release.log)

### Live Wi-Fi recovery check

The production viewer test adds a separately opt-in Wi-Fi case. It
reuses the existing Quad9 and zecsite.org Start, Load and Stop assertions.
It first establishes an actual loaded page, then requests a manual cycle
only after an observer is registered for pURL's captured app-default
Wi-Fi. It requires a positive loss observation and original route
retirement, waits for eligible Wi-Fi to return, and verifies that the
old route stays closed before a fresh Start and Load. The second
generation must have captured the restored network and delivered a new
page. This follows P-061's observed-loss and restored-network sequence
and exercises the public recovery page that timed out in that prototype.
The user approved the same disposable package IDs and instrumentation
output only. The separate release build leaves earlier receipts intact.
[P-061 actual-cycle result](../../verification/P-061-slice5.md#L323) ·
[Integrated recovery test](../../../app/src/androidTest/java/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java)

The offline build passed and the compiled test pair retained the approved
package IDs, exact permissions, private worker, aligned ARM64 Nym library
and the ordinary CRL policy. The Nokia loaded the first page with this
corrected release APK, and the runner reported `WIFI_CHANGE_READY`.
The test received no original-network loss in its 150-second window and
ended at that assertion. The restore and second-page stages remain
unmeasured. Both packages were removed and confirmed absent. A new
attempt needs a live user-operated Wi-Fi cycle after the ready signal.
[Build](../../../.scratch/p063-implementation/android-release-wifi-recovery/build.log) ·
[APK identities](../../../.scratch/p063-implementation/android-release-wifi-recovery/apk-receipt.json) ·
[Instrumented result](../../../.scratch/p063-implementation/android-release-wifi-recovery/nokia-owr1hpek/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-wifi-recovery/nokia-owr1hpek/cleanup.txt)

### Provider refusal before Nym worker preparation

The shared coordinator already checks native proxy support in
`reservePreparation` before publishing a reservation. The Nym controller
calls it before it schedules its ownership record, network observer or
worker bind. The fixed viewer catches a refused preparation and displays
the blocked result. The Android ownership fixture now exercises that
sequence from a confirmed Start with an unsupported proxy backend. It
requires the support check, an idle coordinator, no controller or worker,
no verifier initialization, an empty page and disabled Load. The fixture
and test code passed Java compile preflight. The device result is pending.
[Proxy preflight](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeFormProxyCoordinator.java#L75) ·
[Nym Start](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L96) ·
[Android refusal case](../../../.scratch/p063-implementation/android-network-watch/test/crypto/crab/app/purl/nym/NymWorkerOwnershipDeviceTest.java#L230)

For the later browser-native capability, B-1 needs evidence about URL
schemes and user information separately from SOCKS host and port admission.
Chromium 135's proxy selection maps both WebSocket schemes to one proxy
selection function. It also selects a direct connection if a per-scheme
configuration has no matching list. A WebView proxy scheme filter alone
therefore supplies neither a WebSocket scheme discriminator nor evidence of
refusal. This source observation does not identify the Nokia provider's
source revision or substitute for the required provider runtime cases.
[Chromium per-scheme fallback](https://chromium.googlesource.com/chromium/src/+/refs/tags/135.0.7043.0/net/proxy_resolution/proxy_config.cc#64) ·
[Chromium WebSocket selection](https://chromium.googlesource.com/chromium/src/+/refs/tags/135.0.7043.0/net/proxy_resolution/proxy_config.cc#167) ·
[SPEC B-1](../../SPEC.md#b-1-routing-choice)

### Debugger controls for the Nym HTTP adapter

The shared viewer already executes the request debugger before sending
and after receiving an adapter response. The first Nym milestone left
its switch disabled. The switch now requires the resumed viewer's
matching Nym renderer lease. Destroying that renderer closes its
request scope before clearing the debugger switch, so clearing the
switch cannot release a paused request from the retired renderer.
Recreation cannot restore hidden pausing. The change uses the existing
debugger and leaves Nym's browser-native network block in place.

The changed viewer and an isolated Android test compiled. The current
focused JVM run passed 30 debugger, Nym HTTP and command-admission tests.
The Android case covers STEP, DROP, RUN, reload, Stop during a paused
reload, and fresh Start with no replay, using the original controlled
TLS target. That runtime case and rendered approval remain open.
[Enablement](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L701) ·
[Retirement order](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L426) ·
[JVM results](../../../.scratch/p063-implementation/android-nym-recovery/debugger-focused-jvm.log) ·
[Controlled Android test](../../../.scratch/p063-implementation/android-nym-recovery/test/crypto/crab/app/purl/nym/NymRecoveryDeviceTest.java#L80)

### Network loss with an idle TLS connection

The identical Nokia release pair was retried after the manual window
expired. It loaded the first page and reported the ready stage. Android
then delivered `NymDefaultNetworkWatch.onLost` for the captured network.
The approved instrumentation output recorded a main-process crash. The
stack runs from `NymVisitController.stop` through OkHttp pool eviction
to Conscrypt writing a TLS close record and throwing
`NetworkOnMainThreadException`. Both disposable packages were removed.
The original worker and recovered page stages were not observed.
[Crash receipt](../../../.scratch/p063-implementation/android-release-wifi-recovery/nokia-vd5xbgdr/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-wifi-recovery/nokia-vd5xbgdr/cleanup.txt)

Stop now revokes admission and posts the original worker STOP before
disposing its own OkHttp client on the existing background command
executor. The main thread retains the reservation until that disposal
returns successfully, the original worker retires and the renderer and
proxy barriers complete. A disposal failure keeps the existing unproved
retirement behavior. This follows the existing I2P off-main client
disposal pattern. The new controlled Android case holds a real idle TLS
connection in the original pool, delivers loss through the original
watch, checks revocation and pool/worker retirement, and requires a fresh
Start and Load. The synthetic callback isolates cleanup from a phone
network change. A corrected public-network recovery run is still needed.
[Nym Stop and disposal](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L389) ·
[I2P disposal](../../../app/src/main/java/crypto/crab/app/purl/i2p/I2pController.java#L410) ·
[Controlled loss case](../../../.scratch/p063-implementation/android-nym-recovery/test/crypto/crab/app/purl/nym/NymRecoveryDeviceTest.java#L145)

On the API30 x86_64 emulator, the idle-TLS case passed with an actual
pooled connection before the original loss callback. Admission closed,
the original pool became empty, the worker retired, and the next
explicit Start and Load delivered a fresh page through the controlled
TLS target. The independent Stop/recreation case passed in the same
run. The debugger case stopped before its request checkpoints at an
incorrect test assertion about the switch's click return value. The
existing debugger test already checks the changed switch position for
this reason. The focused debugger rerun uses that assertion.
[Android results](../../../.scratch/p063-implementation/android-nym-recovery/idle-tls-debugger-run/connected-results.xml) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-nym-recovery/idle-tls-debugger-run/artifact-sha256.txt) ·
[Existing switch test](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/RequestDebuggerDeviceTest.java#L598)

The separate corrected release profile uses the API, page size and
WebView package/version measured by the approved Nokia configuration
receipt. Its test registry contains only that observed configuration
and is limited to the disposable package. This exercises the same
release matching code used by ordinary pURL. The ordinary release
registry remains empty.
[Configuration receipt](../../../.scratch/p063-implementation/android-release-configuration/nokia-1983892t/instrumentation.txt) ·
[Corrected profile staging](../../../.scratch/p063-implementation/android-release-wifi-retirement/stage-profile.py)

The corrected non-debuggable ARM64 pair built and passed package,
signature, permission, compiled CRL policy, native library and APK
alignment inspection. Its exact Wi-Fi test companion is byte-identical
to the previous Wi-Fi acceptance companion. The new app has the
off-main client disposal and the exact configuration check. The live
Nokia result below used this corrected pair.
[Corrected build](../../../.scratch/p063-implementation/android-release-wifi-retirement/build.log) ·
[Corrected APK identities](../../../.scratch/p063-implementation/android-release-wifi-retirement/apk-receipt.json) ·
[Corrected source inputs](../../../.scratch/p063-implementation/android-release-wifi-retirement/source-sha256.txt)

#### Corrected Nokia Wi-Fi recovery passed

The user confirmed the disposable viewer was visible and cycled Wi-Fi
after the first `zecsite.org` page loaded and the test emitted its ready
marker. The corrected non-debuggable ARM64 pair recorded original route
retirement and completed one passing recovery test. After Wi-Fi returned,
the test verified Load stayed disabled and the old renderer was absent.
It then confirmed a fresh Start, checked the new controller captured the
restored network, explicitly loaded the same public page via the
configured Quad9 route, and exercised Stop. The APK hashes matched the
corrected build receipt. Both approved disposable packages were confirmed
absent after cleanup. The evidence covers the app adapter on the
disposable release-profile pair for API34, ARM64, 4 KiB and Google
WebView version code 810305003. The worktree's live source comparison
matches the controller, Wi-Fi watch, worker, native build inputs and test
method in the retained receipt. It identifies later edits in WebActivity,
NymVisitActivity and NymReleaseAdmission. Qualification of a rebuilt
current source combination remains separate from this passing run.
[Source differences](../../../.scratch/p063-implementation/android-release-wifi-retirement/nokia-ggnamwc4/current-source-differences.txt) ·
[Instrumentation](../../../.scratch/p063-implementation/android-release-wifi-retirement/nokia-ggnamwc4/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-wifi-retirement/nokia-ggnamwc4/cleanup.txt) ·
[APK identities](../../../.scratch/p063-implementation/android-release-wifi-retirement/apk-receipt.json) ·
[Test assertions](../../../app/src/androidTest/java/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L80)

The focused debugger rerun passed with the byte-identical controlled
app APK from the idle-TLS run. STEP advanced both pre-send checkpoints,
RUN delivered the page and stylesheet, and DROP prevented a paused
reload from reaching the fixture. Stop canceled another paused reload,
cleared the debugger and retired the original worker. The next Start
stayed empty until explicit Load, then delivered a fresh page. The
runner retired the emulator. These observations cover the adapter,
with scripts and native browser traffic still blocked.
[Debugger runtime result](../../../.scratch/p063-implementation/android-nym-recovery/debugger-pass-evidence/connected-results.xml) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-nym-recovery/debugger-pass-evidence/artifact-sha256.txt)

### Current worker ownership and provider refusal

All eight controlled ownership cases passed on the API30 x86_64
emulator with the current Stop and debugger code. The unsupported-proxy
case rejected confirmed Start before worker or verifier activity. The
pre-bind network case delivered original loss and then availability
through the real parent callback while its reservation was held. It
recorded no bind, verifier invocation or Start replay. The remaining
cases covered unclaimed binding, parent death during Start and after
Ready, the open broker socket, fresh-parent reservation, and original
zero/one-Start dispatch. The private test emulator retired. The Nym SDK
was represented by the controlled fixture in these cases.
[Connected results](../../../.scratch/p063-implementation/android-network-watch/current-ownership-evidence/connected-results.xml) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-network-watch/current-ownership-evidence/artifact-sha256.txt)

### Ordinary APKs after the Nym Stop fix

A clean ordinary debug rebuild and test APK assembly passed with the
current disposal and debugger code. All 1,370 ordinary JVM tests and
debug lint passed. APK inspection verified the ordinary package names,
fixture exclusion and five exact CRL hosts.

A separate ordinary unsigned release built offline through
`:app:assembleRelease` with the pinned Nym native inputs and without a
diagnostic overlay. Its manifest preserves API 30 minimum, target API 36
and the private Nym worker and viewer. The DEX contains the platform
verifier, and the APK contains the ARM64 Nym library with 16 KiB ELF and
ZIP alignment. The other three existing app ABIs remain packaged.
Inspection excluded diagnostic code, test profiles and the test signer.
Its Nym ARM64 library has the same SHA-256 as the tested disposable
release library. The ordinary debug APK hashes were unchanged by this
release build. This records packaging evidence for the ordinary APK.
The [later live Wi-Fi run](#corrected-nokia-wi-fi-recovery-passed)
closed the recovery check for its disposable build. Production
admission remains open.
[Ordinary JVM results](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-after-client-disposal/ordinary-jvm-count.txt) ·
[Ordinary debug APK inspection](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-after-client-disposal/ordinary-apk-contents.txt) ·
[Ordinary release packaging](../../../.scratch/p063-implementation/ordinary-release-native/packaging.txt) ·
[Release source inputs](../../../.scratch/p063-implementation/ordinary-release-native/source-sha256.txt)

#### Current ordinary unsigned release

The current ordinary source tree rebuilt offline with
`:app:assembleRelease` and `:app:lintRelease`. Release lint reported
zero errors and 1,216 warnings. Inspection verified the ordinary
unsigned package, API 30 minimum, API 36 target, private viewer and
Nym worker, the compiled revocation policy and verifier, and the
existing four ABIs. The Nym library's ARM64 load segments and APK
alignment meet the 16 KiB packaging checks. Its bytes match the
Nokia Wi-Fi diagnostic's Nym library. GeckoView, the disposable lab
trust material, and the tested requester profile are absent from
this APK. The current build is packaging evidence. The Nokia
observation remains scoped to its earlier disposable APK pair.
[Build and lint](../../../.scratch/p063-implementation/ordinary-release-current/build.log) ·
[APK inspection](../../../.scratch/p063-implementation/ordinary-release-current/packaging.txt) ·
[Source inputs](../../../.scratch/p063-implementation/ordinary-release-current/source-sha256.txt) ·
[Nokia native library hash](../../../.scratch/p063-implementation/ordinary-release-current/wifi-test-native-sha256.txt)

### Nym archive capture and confirmed child entry

The shared capture gate now checks the exact resumed Nym renderer,
its native lease, its armed worker and its loaded page address. The
existing capture job repeats the gate at native dispatch and completion.
An in-progress capture retires with its original page. The existing
sealed export receipt remains usable for an explicit picker result
after that renderer and worker retire.
[Capture gate](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L87) ·
[Capture dispatch](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L480)

The API30 x86_64 controlled TLS run saved an actual WebView MHT before
the picker, retired the original Nym worker during recreation, copied
the sealed bytes after resume, and reopened the byte-identical file in
the ordinary offline renderer. Scripts and network loads stayed off in
the offline renderer. The source category described the public HTTPS
destination. One capture and one picker were observed, and the stale
picker result performed no second provider open.
[Capture runtime](../../../.scratch/p063-implementation/android-nym-archive/capture-evidence/connected-results.xml) ·
[Capture artifact hashes](../../../.scratch/p063-implementation/android-nym-archive/capture-evidence/artifact-sha256.txt)

The Open online dialog keeps the frozen Direct or Tor initial choice.
The eligible Nym option uses the existing layout and separately names
Start and Load. Choosing Nym uses the same parent retirement path and
the same bounded one-use entry registry as other archive links. The
registry binds Nym to the exact destination, child component and
route marker. A retained local entry can survive recreation without
retaining a worker or a pending request. Ordinary builds still require
an admitted Nym configuration and requester before offering the
option. The first Android grant test passed. Its viewer case selected
the dialog's system placeholder instead of the visible URL message and
stopped before launch. The corrected case follows the existing I2P
test's visible-message lookup.
[Dialog](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveLinksController.java) ·
[Entry grants](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveOnlineActivity.java#L51) ·
[First Android results](../../../.scratch/p063-implementation/android-nym-archive/child-first-evidence/connected-results.xml)

The corrected API30 x86_64 retest passed the exact grant and imported
archive cases. It opened the child after closing the original snapshot
reader and destroying its renderer. Explicit Start then Load delivered
the controlled page and stylesheet. Explicit Stop retired the
original Nym worker. The parent stayed blank until Display snapshot
and then recovered the same local bytes.

The Library Raw case in that run stopped at initial Library admission
before import. The fixture's application ID was
`crypto.crab.app.purl.nymcontrolled`. The original Library native guard
requires the exact process name `crypto.crab.app.purl` and checks it
before the Library client binds its worker. A separate read-only
emulator run with USB disabled uses that exact application ID and the
unchanged Library guards for the Raw case.
[Connected results](../../../.scratch/p063-implementation/android-nym-archive/child-second-evidence/connected-results.xml) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-nym-archive/child-second-evidence/artifact-sha256.txt) ·
[Library admission order](../../../app/src/main/java/crypto/crab/app/purl/model/OwnedLibraryClient.java#L74) ·
[Native role check](../../../app/src/main/cpp/owned_ui_guard.c#L14)

The exact-process-name Raw retest passed on the same API30 x86_64
emulator. It imported the fixture once, opened its Raw reader, and
retained the reader after canceling Open online. A confirmed Nym
destination retired the original Raw renderer before child entry.
Canceling Start left the child without a controller or worker. The
parent retained the same local session across recreation, and
Display snapshot restored a new renderer over the byte-identical
original without reopening the provider. The runner retired the
emulator. The imported-archive case separately demonstrates positive
network delivery through the controlled Nym listener.
[Raw connected result](../../../.scratch/p063-implementation/android-nym-archive/raw/pass-evidence/connected-results.xml) ·
[Raw artifact hashes](../../../.scratch/p063-implementation/android-nym-archive/raw/pass-evidence/artifact-sha256.txt)

The ordinary clean build exposed one obsolete coordinator test
assertion that still disallowed all Nym archive destinations.
The test keeps the coordinator's Direct and Tor authority refusals.
Archive destination decisions are exercised by ArchiveChildRouteTest
and the Nym entry-grant case. With that assertion removed, the
ordinary debug app and test APKs, all 1,372 JVM tests and debug lint
passed. Inspection verified that the controlled archive fixtures
are absent from both APKs.
[First ordinary JVM failure](../../../.scratch/p063-implementation/android-nym-recovery/archive-first-ordinary/TEST-crypto.crab.app.purl.ui.web.NativeRouteCoordinatorTest.xml) ·
[Ordinary JVM totals](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-after-archive/ordinary-jvm-count.txt) ·
[APK inspection](../../../.scratch/p063-implementation/android-nym-recovery/ordinary-after-archive/ordinary-apk-contents.txt)

### Native Chromium form admission

B-1 requires valid TLS and provider refusal of applicable native
downgrades, invalid certificates and embedded URL user information.
The worker's Nym broker sees the SOCKS destination name and port
before relaying the bytes. Chromium owns the original POST and its
redirects after the shared viewer hands it back. The app's initial
URL checks and the broker's port check cannot by themselves validate
that redirected request.
[SPEC B-1](../../SPEC.md#b-1-routing-choice) ·
[Broker admission](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L318) ·
[Shared POST handoff](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1457)

The Nym viewer now derives native-form availability from the measured
Android API, process page size and exact WebView provider/version,
with separate release and native-form evidence lists. The ordinary
lists remain empty. A renderer snapshots the capability after its
WebView is constructed. Consent uses the shared confirmation and
recreation state. Native loads stay blocked until that renderer has
consent, its own ready lease and an armed current Nym route. Both
checks before the native handoff require the current lease endpoint
and the current Nym route. The adjacent script controls remain gated
during this form investigation.
[Release admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java#L19) ·
[Consent and load block](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L2094)

The API30 x86_64 fixture delivered the original URL-encoded Chromium
POST after consent, observed no submission from granting consent,
and observed no POST in the independent no-consent case. The
cleartext-port-443 and wrong-certificate-hostname receiving fixtures
observed no redirected HTTP requests in their test windows. The
credential-bearing redirect failed the admission test. After a valid
TLS POST received an HTTP 307 containing URL user information, the
controlled TLS destination received the redirected request. This is
positive evidence that this provider cannot be qualified for native
forms under the current SPEC. Android documents that WebView
interception only sees the initial resource during a redirect and
that the navigation-override callback excludes POST requests. The
worker's numeric resolver/broker cannot inspect the encrypted
redirect URL.
[API30 connected results](../../../.scratch/p063-implementation/android-nym-native-forms/api30-evidence/connected-results.xml) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-nym-native-forms/api30-evidence/artifact-sha256.txt) ·
[Android WebView callbacks](https://developer.android.com/reference/android/webkit/WebViewClient#shouldInterceptRequest(android.webkit.WebView,android.webkit.WebResourceRequest))

The exact redirect failure also reproduced on API36 x86_64 with
`com.google.android.webview` version code `694313738`. Its receipt
records the original POST and the redirected TLS destination request.
Current Chromium source bypasses the app navigation override for
every method other than GET. AndroidX's navigation redirect listener
is a main-frame observation with a void callback. Its published
contract does not give the app an admission decision. Both measured
providers fail B-1 for this native form path. Leave the native-form
release list empty.
[API36 result](../../../.scratch/p063-implementation/android-nym-native-forms/api36-evidence/connected-results.xml) ·
[Provider and destination receipt](../../../.scratch/p063-implementation/android-nym-native-forms/api36-evidence/fixture-receipt.txt) ·
[Chromium override implementation](https://chromium.googlesource.com/chromium/src.git/+/refs/heads/main/android_webview/browser/aw_content_browser_client.cc#891) ·
[AndroidX navigation observer contract](https://developer.android.com/reference/androidx/webkit/NavigationListener#onNavigationRedirected(androidx.webkit.NavigationState,androidx.webkit.NavigationRedirectParameters))

The rechecked Zingo Android module starts a native handle and returns
its SOCKS endpoint. The rechecked Stargate Netty tunnel forwards an
unresolved address and port and leaves its deadline armed until it
gets destination data. Those paths address transport ownership and
setup. The failing pURL boundary is the native browser's HTTPS
redirect decision, above that transport.
[Zingo Android host](https://github.com/zingolabs/zingo-mobile/blob/dev/android/app/src/main/java/org/ZingoLabs/Zingo/NymTransportModule.kt#L132) ·
[Stargate connection path](https://github.com/zcat-app/stargate-v2/blob/main/proxy/src/main/java/app/zcat/stargate/proxy/ProxyServer.java#L412)

The ordinary APKs rebuilt with diagnostic sources excluded. All 1,372
JVM tests and debug lint passed. A separate ordinary build for the
API30 emulator passed the existing Direct viewer test for consented
original-byte submission, cookies and native 303 handling. Its APKs
have their own hashes and fixture-exclusion receipt.
[Ordinary JVM totals](../../../.scratch/p063-implementation/android-nym-native-forms/ordinary/jvm-results.txt) ·
[APK inspection](../../../.scratch/p063-implementation/android-nym-native-forms/ordinary/ordinary-apk-contents.txt) ·
[Direct runtime result](../../../.scratch/p063-implementation/android-nym-native-forms/ordinary/direct-form-results.xml) ·
[Direct APK inspection](../../../.scratch/p063-implementation/android-nym-native-forms/ordinary/direct-apk-contents.txt)

### JavaScript choice and native script traffic

The shared viewer now offers a scoped Nym script choice after checking
the exact WebView configuration and installing the existing
document-start WebRTC removal. A fresh Nym visit ignores the ordinary
JavaScript preference and starts with scripts off. Choice uses the
existing consent dialog structure and does not start a page load. A
document already loaded with scripts off stays off. An explicit load
can replace that document with a fresh one after the matching Nym
renderer lease and Load arm are current. Suspension blocks native
network access for Nym. Native form and script traffic evidence have
separate admission lists, both empty in the ordinary build.
[Shared viewer choice](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L2364) ·
[Document-start installation](../../../app/src/main/java/crypto/crab/app/purl/ui/web/TorBrowserContainment.java#L50) ·
[Exact configuration checks](../../../app/src/main/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java#L19)

On the API36 x86_64 fixture (Google WebView version code 694313738),
the sequential run loaded a page with scripts off despite the ordinary
preference being on. Consent left the current document scripts-off
and sent no requests. Explicit Reload fetched a second document.
The HTTP adapter sent the captured POST bytes, the page reported
`RTCPeerConnection` absent when its script ran, and the native WSS
endpoint returned 101 and the page reported its open event. The
simulated missing document-start check hid the action and kept
scripts and native network loading off.
[Sequential results](../../../.scratch/p063-implementation/android-nym-script-consent/sequential-evidence/connected-results.xml) ·
[Valid WebSocket receipt](../../../.scratch/p063-implementation/android-nym-script-consent/sequential-evidence/scriptConsentWaitsForANewDocumentAndUsesTheCurrentNymBroker.txt)

Embedded URL user information also failed the native WSS admission
gate. The first concurrent run received the prohibited WSS request
alongside a fixture connection-budget failure. The sequential
test's negative assertion initially passed because it exhausted the
fixture's total accepted-connection budget before completing that
attempt. The exact retest had sufficient fixture capacity and
required separate receipts that the page started and finished the
probe. The receiving fixture recorded the prohibited WSS target
between those receipts, with no fixture budget refusal. That positive
delivery keeps script networking unqualified for this provider under
B-1. The valid handshake and inspected POST are scoped functional
evidence for the candidate, pending the remaining browser policy and
release gates.
[Exact negative result](../../../.scratch/p063-implementation/android-nym-script-consent/userinfo-evidence/connected-results.xml) ·
[Destination receipts](../../../.scratch/p063-implementation/android-nym-script-consent/userinfo-evidence/fixture-receipt.txt) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-nym-script-consent/userinfo-evidence/artifact-sha256.txt)

GeckoView provides a potential browser-side check for a future
feasibility test. Its controller can install a WebExtension bundled
in the application APK. Mozilla's request listener can suspend and
cancel the channel, and its channel wrapper exposes a WebSocket URL
using the ws/wss scheme. A feasibility test would need to observe the
exact embedded URL user information before network dispatch for both
a native WSS request and a 307 form redirect, including startup
before the extension is ready. pURL's current body inspector and
MHT capture are coupled to Android WebView and would need equivalent
proof for any renderer change.
[Bundled extension](https://github.com/mozilla-firefox/firefox/blob/main/mobile/android/geckoview/src/main/java/org/mozilla/geckoview/WebExtensionController.java#L827) ·
[Blocking listener](https://github.com/mozilla-firefox/firefox/blob/main/toolkit/components/extensions/parent/ext-webRequest.js#L37) ·
[Channel cancellation](https://github.com/mozilla-firefox/firefox/blob/main/toolkit/components/extensions/webrequest/WebRequest.sys.mjs#L1034) ·
[Channel URL](https://github.com/mozilla-firefox/firefox/blob/main/toolkit/components/extensions/webrequest/ChannelWrapper.cpp#L588) ·
[pURL request inspector](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1311) ·
[pURL MHT capture](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L491)

The clean ordinary debug APK build, 1,372 JVM tests and debug lint
passed. Artifact inspection excluded the temporary script and WSS
fixtures from the ordinary app and instrumentation APKs.
[Ordinary JVM results](../../../.scratch/p063-implementation/android-nym-script-consent/ordinary/jvm-results.txt) ·
[APK inspection](../../../.scratch/p063-implementation/android-nym-script-consent/ordinary/ordinary-apk-contents.txt)

### Entry destination admission and default dispatch

B-1 keeps Saved, About and Browser on their existing dispatch.
Saved rows and bookmark Preview still pass the exact visible URL to
the default in-app dispatcher. Ordinary bookmark visits read the
existing Direct/Tor setting. Special hosts still use the required
viewer. Settings, startup and live transfer keep the same Direct/Tor
preference and representation. Nym selection adds no preference or
bookmark record field.
[SPEC B-1](../../SPEC.md#b-1-routing-choice) ·
[Saved row](../../../app/src/main/java/crypto/crab/app/purl/ui/addressbook/AddressRecycleAdapter.java#L290) ·
[Bookmark Preview](../../../app/src/main/java/crypto/crab/app/purl/ui/addressbook/AddressBookDetailActivity.java#L273) ·
[Default viewer](../../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java#L40) ·
[Live transfer setting](../../../app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibrarySession.java#L545)

Cleaning and Visit now apply the fixed Nym viewer's destination
policy before enabling its selector and again before launching it.
This closes the gap for ordinary HTTP, unsupported HTTPS ports,
literal addresses, local names and URL user information. Visit
keeps a previously selected Nym route when the address is edited
into a refusal. Both the Open button and keyboard Go refuse that
selection. Cleaning refuses an ineligible Nym choice even if a
checked ID is set behind its disabled option. An unknown ordinary
selector ID grants no Direct or Tor action. Required onion and I2P
routes still use their existing descriptions and dispatch.
[Visit admission](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L252) ·
[Cleaning admission](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L553)

The ordinary API30 x86_64 run passed all five entry tests. It
observed exact Nym component and URL in both skins, forced
destinations and ineligible URL refusals, unavailable-viewer
recreation, and the Browser and About click paths with Tor off.
The test intercepted outgoing intents and started no external
site or proxy. Debug APK assembly, ordinary fixture exclusion,
1,372 JVM tests and debug lint passed.
[Device results](../../../.scratch/p063-implementation/android-nym-entry-routing/ordinary-apk-evidence/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-entry-routing/ordinary-apk-evidence/artifact-sha256.txt) ·
[APK contents](../../../.scratch/p063-implementation/android-nym-entry-routing/ordinary-apk-evidence/apk-contents.txt)

The existing Saved editor's explicit Visit test also passed on API30
x86_64 after a clean ordinary rebuild. It observed the visible URL with
a blank, unsaved name and no bookmark write. This is a Saved dispatch
regression check with the outgoing intent captured.
[Saved device result](../../../.scratch/p063-implementation/android-nym-entry-routing/bookmark-evidence/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-entry-routing/bookmark-evidence/artifact-sha256.txt) ·
[APK contents](../../../.scratch/p063-implementation/android-nym-entry-routing/bookmark-evidence/apk-contents.txt)

The six-case ordinary API30 x86_64 rerun adds picker recreation in both
skins. The test starts with a saved Tor default, explicitly selects Nym,
edits the address to HTTP and changes the saved default to Direct before
recreation. Android restores the exact draft and disabled Nym choice
without launching a viewer. Keyboard Go still refuses HTTP. Editing the
draft back to HTTPS and pressing Go captures the exact Nym intent and
leaves the saved default on Direct. A new Visit selects that default.
The test intercepts the outgoing intent locally.

The first run reached the expected Nym intent, then failed because the
existing test helper always expected the saved default to be Tor. The
corrected helper checks the expected value for each case. No Visit
implementation change was required. Debug and test APK assembly, debug
lint, the focused JVM destination checks and all six Android entry cases
passed. The test marker is present only in the instrumentation APK.
[Visit state restoration](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L115) ·
[Recreation assertions](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java#L190) ·
[Passing Android results](../../../.scratch/p063-implementation/android-nym-route-recreation/passed-evidence/connected-results.xml) ·
[Initial result](../../../.scratch/p063-implementation/android-nym-route-recreation/initial-evidence/connected-results.xml) ·
[APK and source hashes](../../../.scratch/p063-implementation/android-nym-route-recreation/passed-evidence/artifact-sha256.txt)

### Native entry previews

The API30 x86_64 emulator captured the English portrait layouts at
1080 × 1920 in Clear Light and Zorro Light. At 200% text the first
viewport needs scrolling. The additional frames show the full HTTPS
requirement beside disabled Nym in Cleaning and Visit, and the
unavailable viewer's disabled Start, Load and Stop controls. Visit keeps
Nym selected after the address becomes ineligible. Cleaning shows
Direct as its current selection. This capture used synthetic URLs,
the ordinary unavailable state and no live Nym worker.

| Skin and text size | Cleaning | Visit | Unavailable viewer |
| --- | --- | --- | --- |
| Clear 100% | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-100-cleaning-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-100-visit-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-100-viewer-unavailable.png) |
| Clear 200% | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-200-cleaning-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-200-visit-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-200-viewer-unavailable.png) |
| Clear 200% scrolled | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-200-scrolled-cleaning-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-200-scrolled-visit-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/clear-200-scrolled-viewer-unavailable.png) |
| Zorro 100% | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-100-cleaning-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-100-visit-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-100-viewer-unavailable.png) |
| Zorro 200% | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-200-cleaning-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-200-visit-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-200-viewer-unavailable.png) |
| Zorro 200% scrolled | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-200-scrolled-cleaning-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-200-scrolled-visit-http-refused.png) | [View](../../../.scratch/p063-implementation/android-nym-entry-previews/images/zorro-200-scrolled-viewer-unavailable.png) |

Both capture runs passed. The scrolled capture used an isolated build
directory and preserved both ordinary APK hashes. The isolated app
APK's changed ZIP entries are the four raster libraries. These
previews cover the refusal and unavailable states. Ready, consent and
active viewing remain separate preview and approval requirements.
[Initial capture](../../../.scratch/p063-implementation/android-nym-entry-previews/render-evidence/connected-results.xml) ·
[Scrolled capture](../../../.scratch/p063-implementation/android-nym-entry-previews/scrolled-evidence/connected-results.xml) ·
[Scrolled APK hashes](../../../.scratch/p063-implementation/android-nym-entry-previews/scrolled-evidence/apk-sha256.txt) ·
[Scrolled image hashes](../../../.scratch/p063-implementation/android-nym-entry-previews/scrolled-evidence/images-sha256.txt) ·
[App APK comparison](../../../.scratch/p063-implementation/android-nym-entry-previews/scrolled-evidence/app-entry-differences.txt)

### Existing viewer-lab evidence relevant to native admission

pURL already has a separate optional GeckoView and CDP viewer lab.
P-018 measured native form body fidelity, SOCKS receipt and extension
removal in the pinned Gecko build. P-020 confirmed that explicit
extension removal released a held POST and that ordered session
closure with the extension retained stopped the tested held work.
P-021 inspected the pinned GeckoView 157 Android artifact and source
and found a gap for MHT save and reopen. The packaged JavaScript
blocking callback also has a rejected-Promise continuation path.
A GeckoView feasibility test for P-063 should reuse this lab and
treat controller loss, archive compatibility and URL admission as
separate requirements. The two specific WebView user-information
failures remain the P-063 evidence for why the native gate is open.
[P-018 comparison](../../verification/P-018-viewer-lab.md) ·
[P-020 loss observations](../../verification/P-020-gecko-gates.md) ·
[P-021 feature and source audit](../../verification/P-021-purl-fit.md) ·
[Existing lab backend](../../../viewerLab/src/main/java/crypto/crab/purl/lab/GeckoBackend.java)

### GeckoView URL observation in the excluded viewer lab

The lab rebuilt the same pinned GeckoView 157 AAR identified by P-021.
Its digest matched the prior receipt and Mozilla's Maven module metadata.
The packaged WebRequest module uses the channel's final URL in event
details and applies a returned cancellation to the channel. Mozilla's
ChannelWrapper implementation also maps the WebSocket HTTP channel
scheme back to WS/WSS for extension events. The lab uses the existing
blocking hook and fixture SOCKS relay.
[Prior artifact audit](../../verification/P-021-purl-fit.md#gecko-archive-gate-source-evidence-not-a-failed-runtime-test) ·
[Packaged WebRequest](../../../.scratch/p063-implementation/gecko-url-admission/packaged-WebRequest.sys.mjs#L772) ·
[ChannelWrapper](https://searchfox.org/firefox-main/source/toolkit/components/extensions/webrequest/ChannelWrapper.cpp#1801)

The non-debuggable API30 x86_64 lab observed a synthetic HTTP 307
redirect as a second held POST. The ordinary control reached the
destination through SOCKS with its original encoded bytes. The
credential-bearing redirect reached the pre-send hook with its exact
synthetic user information. The test dropped it and saw zero target
HTTP receipts at the drop checkpoint. This establishes URL visibility
for that form path. It used HTTP loopback and tested cancellation at
the request checkpoint. HTTPS/TLS and routing-lifetime proof remain
required. The combined runner selected only the POST method, so the
WebSocket method was launched separately on the same lab APK pair.
[POST assertions](../../../.scratch/p063-implementation/gecko-url-admission/post-evidence/GeckoFeasibilityTest.java#L212) ·
[POST device result](../../../.scratch/p063-implementation/gecko-url-admission/post-evidence/connected-results.xml) ·
[APK and source hashes](../../../.scratch/p063-implementation/gecko-url-admission/post-evidence/artifact-sha256.txt)

The WebSocket case also passed on the exact same APKs. The ordinary
control sent a native WebSocket Upgrade request through the fixture
SOCKS relay. The credential-bearing target arrived at the request hook
with its original WS scheme and synthetic user information. The test
dropped the request and observed zero target receipts at that checkpoint.
The control fixture recorded the Upgrade request and returned its ordinary
HTTP response. This test establishes hook timing and metadata for the
synthetic WS handshake. TLS, a successful WSS upgrade, longer cancellation
observation and checks for controller loss along that path remain open.
Ordinary app and instrumentation APK hashes stayed unchanged by the lab
build and runs.
[WebSocket assertions](../../../.scratch/p063-implementation/gecko-url-admission/post-evidence/GeckoFeasibilityTest.java#L234) ·
[WebSocket device result](../../../.scratch/p063-implementation/gecko-url-admission/websocket-evidence/connected-results.xml) ·
[Same APK and source verification](../../../.scratch/p063-implementation/gecko-url-admission/websocket-evidence/same-artifacts.txt)

### GeckoView secure URL hook result

The non-debuggable API30 x86_64 GeckoView 157 lab resolved synthetic
names through the local SOCKS fixture and served TLS for port 443.
The fixture CA was trusted only in the disposable Gecko profile.
The test first delivered an ordinary HTTPS 307 redirect with the
original POST bytes at the destination. A second redirect reached the
hook with its HTTPS scheme, POST method and embedded synthetic user
information intact. DROP produced a failure for the original channel.
The refused destination received zero HTTP requests before and after
that failure.

The valid WSS handshake reached the TLS fixture through SOCKS, got
HTTP 101, and fired the browser's open event. The credential-bearing
WSS URL reached the hook with its scheme and user information intact.
DROP produced the matching channel failure and the page's WSS error
event. The refused destination again received zero requests. A host
missing from the TLS certificate triggered Gecko's bad-certificate
error and produced zero HTTP requests. This is a browser hook result
using manually issued decisions in the lab. It leaves automatic policy
enforcement, downgrade handling, loss of the hook and archive
compatibility open for an integrated renderer.
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-admission/passed-evidence/GeckoFeasibilityTest.java#L212) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-admission/passed-evidence/connected-results.xml) ·
[HTTPS, certificate and WSS receipts](../../../.scratch/p063-implementation/gecko-tls-admission/passed-evidence/instrumentation-logcat.txt#L459) ·
[APK and source hashes](../../../.scratch/p063-implementation/gecko-tls-admission/passed-evidence/artifact-sha256.txt)

An initial disposable run stopped before loading a page at TLS
fixture initialization. The second reached the valid HTTPS POST
and timed out while reopening the form. The passing run uses the
in-memory key setup from the earlier Android fixture and waits for
the valid redirect page to commit before reopening the form.
[Fixture startup failure](../../../.scratch/p063-implementation/gecko-tls-admission/fixture-start-failure/connected-results.xml) ·
[Redirect sequencing failure](../../../.scratch/p063-implementation/gecko-tls-admission/first-https-control/connected-results.xml)

#### Same-port cleartext downgrade

The API30 x86_64 lab added an actual cleartext loopback endpoint
behind the fixture SOCKS relay at synthetic destination port 443.
The TLS origin sent an HTTPS form POST redirect to the same
cleartext URL in two separate sessions. With the lab policy off,
the endpoint received the original POST and the browser rendered
its response. With the policy on, the synchronous URL gate at
`onBeforeRequest` matched the exact cleartext redirect, cancelled
its channel and received the matching failure event. The endpoint
then had zero target requests. In that second session the gate
allowed the initial HTTPS form POST normally. The same port and
target hostname were eligible in the fixture policy, so the refusal
was caused by the cleartext scheme. The check covers this one
redirect path while the extension remains installed and active.
[Lab URL gate](../../../.scratch/p063-implementation/gecko-tls-downgrade/passed-evidence/background.js#L149) ·
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-downgrade/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-downgrade/passed-evidence/connected-results.xml) ·
[Control and refusal receipts](../../../.scratch/p063-implementation/gecko-tls-downgrade/passed-evidence/instrumentation-logcat.txt#L411) ·
[APK and source hashes](../../../.scratch/p063-implementation/gecko-tls-downgrade/passed-evidence/artifact-sha256.txt)

#### Secure held-request route loss

The first secure loss probe established a concrete failure mode in the
isolated Gecko lab. It paused an HTTPS 307 POST at the request hook, then
uninstalled the extension while leaving the profile SOCKS route available.
After the 250 ms lab reaction delay, the destination received the original
POST once, with its original bytes, through SOCKS. The fixture's profile
proxy is deliberately independent of the extension, so this demonstrates
that removing the request hook alone does not retire that route. It does not
claim that a production Nym route currently behaves this way.

A second API30 x86_64 run closed the fixture's SOCKS listener and raw relay
sockets synchronously in the actual extension-uninstall callback, before
closing the Gecko session. The same held HTTPS POST had zero target receipts
at the callback and after a further 500 ms. The Release app/test build, JVM
phase and lint passed; the focused device result was 1 test, 0 failures. The
entire route and both HTTPS origins were local synthetic fixtures; the APK
was the excluded `viewerLab` package. The two runs isolate the ordering
requirement: retire the egress transport when control is lost, before an
unblocked request can use it. They do not establish that Gecko reliably
delivers that callback for every extension-process crash, runtime loss or
process death.

The pinned Gecko 157 source makes that remaining limitation material.
`onUninstalling` and `onUninstalled` await extension export, then send
embedder notifications; `onExtensionProcessCrash` returns without notifying
while process spawning remains enabled and sends a notification only once
Gecko disables further spawning. The WebRequest dispatcher awaits an async
listener, but its error path continues processing and its explicit cancel
path runs only when the listener returns `{cancel: true}`. Therefore the
passing callback-order probe is not proof of a universal loss detector.
P-063 must still establish which production lifecycle signal pURL can rely
on and whether its selected native route can be synchronously fenced before
any resumed request reaches an egress-capable transport. Until then, do not
claim complete route containment from extension-hook loss handling.

[Delayed-loss test](../../../.scratch/p063-implementation/gecko-tls-hook-loss/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Delayed-loss receipt](../../../.scratch/p063-implementation/gecko-tls-hook-loss/passed-evidence/instrumentation-logcat.txt#L479) ·
[Immediate-fence test](../../../.scratch/p063-implementation/gecko-tls-hook-loss-immediate/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Immediate-fence receipt](../../../.scratch/p063-implementation/gecko-tls-hook-loss-immediate/passed-evidence/instrumentation-logcat.txt#L4) ·
[Immediate-fence APK and source hashes](../../../.scratch/p063-implementation/gecko-tls-hook-loss-immediate/passed-evidence/artifact-sha256.txt) ·
[Pinned Gecko extension lifecycle](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/GeckoViewWebExtension.sys.mjs#L802) ·
[Pinned Gecko WebRequest dispatch](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/WebRequest.sys.mjs#L995)

#### Select the working proxy only after a URL decision

The actual pURL viewer still uses Android WebView. The native POST redirect
and WSS failures above remain the release evidence for that viewer. Android
documents that URL override excludes POST and resource interception observes
only the original URL in a redirect. The AndroidX WebKit 1.18 release notes
list no added pre-send policy callback for these paths.
[WebViewClient API](https://developer.android.com/reference/android/webkit/WebViewClient) ·
[AndroidX WebKit release notes](https://developer.android.com/jetpack/androidx/releases/webkit#1.18.0)

The same pinned Gecko 157 lab checked a different design. Gecko's profile
default was a second, owned local SOCKS endpoint that closed each accepted
socket without forwarding. Only the extension's proxy filter could select the
working relay. The packed filter passes the channel's final URL to the
extension and retains the existing proxy choice when the handler returns
`undefined` or throws before setting a result.
[Filter URL](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/ProxyChannelFilter.sys.mjs#L320) ·
[Filter completion](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/ProxyChannelFilter.sys.mjs#L446) ·
[Lab filter](../../../.scratch/p063-implementation/gecko-tls-proxy-admission/passed-evidence/background.js#L181)

In the isolated non-debuggable API30 x86_64 run, a valid cross-origin HTTPS
POST redirect arrived through the relay with its original body and a valid
WSS connection opened. The proxy filter refused both credential-bearing URLs.
The WSS probe returned a browser error after the debugger allowed its request
checkpoint. Uninstalling the extension with the refused POST held produced
zero POST target receipts while the relay remained available and session
closure retained the previous 250 ms delay. The WSS fixture also received zero
target requests. The first emulator exited before instrumentation. The retry
passed one test with no failures. This run exercises the synthetic route and
these URLs only. Open cases include requests previously assigned the working
proxy, actual extension-process loss and redirect reuse of open connections.
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-proxy-admission/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Destination receipts](../../../.scratch/p063-implementation/gecko-tls-proxy-admission/passed-evidence/instrumentation-logcat.txt#L4) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-proxy-admission/passed-evidence/connected-results.xml) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-tls-proxy-admission/passed-evidence/artifact-sha256.txt)

In a second run with the same proxy policy, the eligible redirect had
already received the working proxy when the debugger paused its request.
The target still had zero receipts at that checkpoint. After extension
uninstall and the 250 ms reaction delay it received the POST once, with
the original body through the fixture relay. The instrumentation method
passed as a measurement. The architecture failed to preserve the pending
debugger decision. A default refusing proxy only helps a channel that has
yet to acquire the working proxy.
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-proxy-hold/observed-evidence/GeckoFeasibilityTest.java#L217) ·
[Destination receipt](../../../.scratch/p063-implementation/gecko-tls-proxy-hold/observed-evidence/instrumentation-logcat.txt#L4) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-tls-proxy-hold/observed-evidence/artifact-sha256.txt)

The third run moved the pre-send checkpoint into the proxy filter. The
filter waited for STEP before it returned the working relay. A STEP control
sent the HTTPS redirect POST exactly once and rendered the response. On
the second attempt at the same target, the test verified that the proxy
grant count and destination receipt count were both still one before
uninstall. Uninstall with the 250 ms delay added zero destination receipts.
The relay remained open throughout. This verifies the tested ordering for
one held HTTPS POST with explicit extension uninstall. It leaves native
cookie/inspection parity, connection reuse, actual process loss and active
connection retirement open, as well as B-4 archive preservation. P-021's
pinned artifact audit found no supported MHT export path. Existing WebView
archive export depends on `saveWebArchive`. Keep this candidate in the lab
while checking those separate requirements.
[Proxy decision](../../../.scratch/p063-implementation/gecko-tls-proxy-held-decision/passed-evidence/background.js#L181) ·
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-proxy-held-decision/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Destination receipt](../../../.scratch/p063-implementation/gecko-tls-proxy-held-decision/passed-evidence/instrumentation-logcat.txt#L4) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-proxy-held-decision/passed-evidence/connected-results.xml) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-tls-proxy-held-decision/passed-evidence/artifact-sha256.txt) ·
[P-021 MHT audit](../../verification/P-021-purl-fit.md#gecko-archive-gate-source-evidence-not-a-failed-runtime-test) ·
[Current MHT capture](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L491)

#### Fresh proxy decision on a reused TLS connection

The API30 x86_64 Gecko 157 lab kept a same-origin TLS connection open
across a form POST, its 307 redirect and a second form POST. The receiving
fixture assigned all three exchanges the same accepted socket ID. STEP
allowed one target request, with the original body, on that same socket.
The second redirect had its own held proxy decision. Before uninstall,
the test required the original socket to remain open, one working proxy
grant for the target and one target receipt. Uninstall followed by the
250 ms delay added zero target receipts. This covers one reused HTTP/1.1
TLS socket through the synthetic SOCKS relay.

The first emulator exited during boot. The next run reached the network
assertions and then failed teardown when the fixture tried to close a TLS
socket on Android's UI thread. With the fixture closed on the test thread,
the same check completed with one test and zero failures. The lab remains
separate from pURL's ordinary viewer and production release evidence.
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-proxy-reuse/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Socket and destination receipts](../../../.scratch/p063-implementation/gecko-tls-proxy-reuse/passed-evidence/instrumentation-logcat.txt#L4) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-proxy-reuse/passed-evidence/connected-results.xml) ·
[Initial teardown failure](../../../.scratch/p063-implementation/gecko-tls-proxy-reuse/cleanup-failure/connected-results.xml#L8) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-tls-proxy-reuse/passed-evidence/artifact-sha256.txt)

#### Identify the extension process before testing its loss

The profiler check found no child with the extension label with either the
main-thread filter or the broad thread filter. The broad report contained
separate web content processes. The lab then enabled Gecko's `Process` log
and checked only its own candidate processes. Gecko reported the `web`,
`webIsolated` and `prealloc` roles during the observation. Android listed
two same-UID tab children at the held decision and the instrument found
zero with an `extension` role receipt. The test refused to signal any PID.
This establishes a missing identity in the default lab profile at that
checkpoint. It does not establish an actual extension-process loss result.
Mozilla source defines `extensions.webextensions.remote` as the switch
between a separate extension child and the parent process. A separate lab
profile explicitly requests that switch for the next test.
[Broad profiler result](../../../.scratch/p063-implementation/gecko-tls-proxy-process-loss/broad-profile-refusal/instrumentation-logcat.txt#L4) ·
[Default role receipts](../../../.scratch/p063-implementation/gecko-tls-process-identity/default-evidence/owned-gecko-process-types.txt) ·
[Identity refusal](../../../.scratch/p063-implementation/gecko-tls-process-identity/default-evidence/connected-results.xml#L7) ·
[Mozilla process preference](https://github.com/mozilla-firefox/firefox/blob/main/modules/libpref/init/StaticPrefList.yaml#L6380-L6385) ·
[Mozilla process-role logging](https://github.com/mozilla-firefox/firefox/blob/main/dom/ipc/ContentChild.cpp#L2497-L2514)

The profile with `extensions.webextensions.remote=true` produced one
same-UID tab child with an exact `extension` role receipt. The owner PID
matched Gecko's assignment and Android's package/UID observation before
the instrument signalled it. The kernel-side observation confirmed exit
of that original PID. Gecko also started a replacement extension child.
The parent received native messaging loss, closed the original session,
and observed `NS_BINDING_ABORTED` for the held request. The target received
zero requests during the test's 500 ms observation window with the local
relay still open. The API30 x86_64 Release lab passed one test with zero
failures. This covers a forced exit of one identified extension child in
the explicit separate-process configuration. It leaves outstanding the
default configuration's lifecycle, already-active streams, broker/worker
retirement during engine loss and MHT export for any renderer change.
[Explicit lab preference](../../../.scratch/p063-implementation/gecko-tls-remote-process-loss/passed-evidence/GeckoBackend.java#L96) ·
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-remote-process-loss/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Child role, exit and replacement receipts](../../../.scratch/p063-implementation/gecko-tls-remote-process-loss/passed-evidence/role-and-exit.txt) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-remote-process-loss/passed-evidence/connected-results.xml) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-tls-remote-process-loss/passed-evidence/artifact-sha256.txt)

#### An active WSS stream after extension process exit

The same explicit separate-process lab opened one WSS stream through the
working SOCKS relay. The receiving fixture decoded the exact browser text
frame and matched the TLS socket's peer port to the relay's upstream socket.
It confirmed that the original relay was active before signalling the one
identified extension PID. The app received native messaging loss and closed
the Gecko session. The receiving socket then observed EOF, both original
relay copy directions returned, and no second WSS handshake arrived before
the test checked those receipts. The relay listener remained available
throughout. The API30 x86_64 Release lab passed one test with zero failures.
This exercises retirement of one already open WSS stream. The production
worker, other active stream types and actual Nym sockets remain separate
integration checks.
[Test assertions](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[Fixture retirement receipt code](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/LabFixture.java#L472) ·
[Process and stream receipts](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/role-and-stream.txt) ·
[Device result](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/connected-results.xml) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/artifact-sha256.txt)

#### Gecko archive inputs without a second request

Keep the existing WebView capture and offline reader as the accepted path.
The Nym WebView capture above already produced sealed, byte-identical MHT
and reopened it through the existing reader. Mozilla's separate MHTML export
and extension `pageCapture` issues remain open. SingleFile demonstrates a
Firefox/Android extension that exports standalone HTML. Its documented
output is a different format from the MHT export in B-4.
[Mozilla MHTML export](https://bugzilla.mozilla.org/show_bug.cgi?id=2030898) ·
[Mozilla extension capture](https://bugzilla.mozilla.org/show_bug.cgi?id=1261339) ·
[SingleFile output](https://github.com/gildas-lormeau/SingleFile#singlefile) ·
[Current pURL capture](#nym-archive-capture-and-confirmed-child-entry)

The pinned Gecko build does implement `webRequest.filterResponseData`.
In the excluded API30 x86_64 lab with page scripts disabled, the bundled
extension observed and passed through the original HTTPS document, CSS
and SVG image. The test compared byte lengths and SHA-256 digests against
the receiving fixture's known response bodies. The fixture observed one
request for each source through SOCKS and the expected page title, with
the fixture's own page script inactive. This proves one way to see the
original response bytes while rendering. It leaves rendered-document
capture, cache and frame coverage, bounded ownership and MHT serialization
as distinct requirements. No archive file was written in this probe.
[Pinned filter API](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/engine-source/child-ext-webRequest.js#L81) ·
[Lab stream handling](../../../.scratch/p063-implementation/gecko-archive-source-receipts/passed-evidence/background.js#L152) ·
[Response receipts](../../../.scratch/p063-implementation/gecko-archive-source-receipts/passed-evidence/instrumentation-logcat.txt#L4) ·
[Device result](../../../.scratch/p063-implementation/gecko-archive-source-receipts/passed-evidence/connected-results.xml) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-archive-source-receipts/passed-evidence/artifact-sha256.txt)

The exact multi-ABI lab APK is 527,202,383 bytes. Its ARM64 ELF entries
alone occupy 175,111,152 uncompressed bytes. The retained ordinary pURL
release APK is 141,764,183 bytes and has no GeckoView libraries. These are
measurements of the two APKs, with no estimate for future split delivery.
A production choice would need to account for GeckoView's additional size
and renderer maintenance alongside the separate archive producer decision.
[Lab APK hash](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/artifact-sha256.txt) ·
[Ordinary release contents](../../../.scratch/p063-implementation/ordinary-release-current/packaging.txt)

The follow-up ran the same response checks and asked the bundled extension
to inspect the current fixture tab. Its read verified the browser's parsed
head and body and the SVG element's decoded dimensions. Page JavaScript
remained disabled and the page's script did not change its title. Each
source still had one request. The routine returned a receipt instead of
writing an archive. The API30 x86_64 Release lab passed one test with zero
failures.
[DOM probe](../../../.scratch/p063-implementation/gecko-archive-dom-receipt/passed-evidence/background.js#L295) ·
[Test assertions](../../../.scratch/p063-implementation/gecko-archive-dom-receipt/passed-evidence/GeckoFeasibilityTest.java#L217) ·
[DOM and request receipts](../../../.scratch/p063-implementation/gecko-archive-dom-receipt/passed-evidence/instrumentation-logcat.txt#L4) ·
[Hash manifest](../../../.scratch/p063-implementation/gecko-archive-dom-receipt/passed-evidence/artifact-sha256.txt)

#### Proposed MHT compatibility experiment

P-021 calls for a separate decision before building a custom archive
producer. The proposed first experiment stays in the excluded lab.
Keep bounded in-memory copies of the fixture's three original responses
for that page only. On one explicit capture action, map the rendered
fixture document and its original CSS and SVG to an MHT file with the
original resource URLs. Validate the bytes with pURL's existing
`ArchiveDocument` parser. Reopen the same bytes in its existing offline
WebView with scripts and networking disabled. Require the loaded text and
image to survive, zero additional source requests, and no output after
cancellation, a stale page or a capture over the fixture byte limit.
The experiment selects no production renderer, dependency, capture cache
or change to B-4. Production ownership and full browser coverage remain
separate from a successful fixture round trip.
[P-021 decision boundary](P-021-purl-fit.md#decision-questions-and-stopping-rules) ·
[Current archive parser](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveDocument.java#L106) ·
[Existing offline reader contract](../../SPEC.md#b-4-url-and-archive-entry-modes)

### Nym proxy retirement after viewer recreation

The API30 x86_64 controlled viewer delivered the page and stylesheet with
the original worker and Android WebView proxy. The fixture injected a
failure when the coordinator tried to clear that proxy after Stop.
The original worker and renderer retired, while the coordinator retained
its quarantine even after the late clear callback. The baseline reopened
the viewer with Start enabled and omitted the retirement warning. An
attempt to start did not create another worker or deliver any requests.
[Baseline device result](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/before-evidence/connected-results.xml) ·
[Baseline receipts](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/before-evidence/receipts.txt)

The viewer now reads the shared coordinator state when it displays status
and admits Start. It refreshes the controls through the existing route
observer and rechecks the block at confirmation. The corrected test
observed the existing retirement warning and disabled Start in the
recreated viewer. A forced click opened no confirmation, and the worker
and destination receipts did not change. In the first corrected run, a
screenshot command failed after all behavioral assertions. The rerun
passed the exact device method and captured the blocked state in Clear
and Zorro in English/light at normal and 200% text size. At 200%,
scrolling revealed the disabled Start and Stop controls while the status
remained visible. This evidence covers an injected clear failure with a
synthetic requester and TLS destination. The owner rejected this
presentation because the Start and Stop flow is cumbersome and the
warnings take up the screen. These previews record the tested behavior.
The design needs a new proposal covering the full viewer flow in Clear
and Zorro before implementation or independent UI review.
[Start and status](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java#L118) ·
[Shared observer](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L857) ·
[Corrected receipts](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/scrolled-evidence/receipts.txt) ·
[Passing device result](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/scrolled-evidence/connected-results.xml) ·
[Native previews](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/scrolled-evidence/blocked-viewer-previews.png) ·
[APK and preview hashes](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/scrolled-evidence/artifact-sha256.txt) ·
[Screenshot failure](../../../.scratch/p063-implementation/android-nym-proxy-quarantine/preview-failure/connected-results.xml)

#### Ordinary release with the proxy retirement fix

The ordinary unsigned APK built offline with `:app:assembleRelease` and
`:app:lintRelease`. Lint reported zero errors and 1,216 warnings. DEX
inspection found the shared coordinator availability check in both Start
admission and status presentation, and the Nym-only control refresh in
the shared observer. The release excludes the injected clear failure
fixture, the disposable requester profile and the Gecko lab. Inspection
also verified the private viewer and worker, the compiled revocation
policy and verifier, and the existing four packaged app ABIs. The packaged
ARM64 Nym library is byte-identical to the previous ordinary release and
passes the 16 KiB ELF and APK alignment checks. The two release input
manifests differ at `NymVisitActivity.java` and `WebActivity.java`. This
APK was inspected on the workstation. The behavioral evidence above
comes from the controlled emulator build.
[Release build and lint](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/build.log) ·
[APK inspection](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/packaging.txt) ·
[Source inputs](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/source-sha256.txt) ·
[Source comparison](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/source-difference.txt) ·
[DEX check](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/retirement-dex.txt) ·
[Library comparison and lint totals](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/retirement-release-receipt.txt)

#### Ordinary shared-viewer regression check

The API30 x86_64 ordinary debug build, lint and 1,372 JVM tests passed.
The connected run completed the observer cancellation and offline import
case. Three Direct cases stopped at exact text assertions that expected
the old leading glyphs inside the label. Both the current code and the
worktree base use `ViewerPresentation.plain` for the route and page
labels and render their icons separately. The test expectations now
use that existing label formatter for these views.

The Tor preparing case stalled before reporting its result and emitted
21,063 repeated layout warnings for the route message view. The test
was stopped by force-stopping the disposable emulator app. The stage
layout listener invokes the shared presentation, whose message
decoration issues drawable and padding setters. The same code is in
the worktree base. The run did not isolate the cause or complete the
rest of the class. Tor regression coverage remains open on this build.
[Initial connected report](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/shared-viewer-before/connected-results.xml) ·
[Failure and observer receipts](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/shared-viewer-before/failure-receipts.txt) ·
[Label rendering](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L805)

The focused Direct rerun passed with the corrected label expectations.
It verified that cancelling during native route preparation sends no
request, and that one later explicit Load sends exactly one GET.
[Direct rerun](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/shared-viewer-direct/connected-results.xml) ·
[Exact test source](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/shared-viewer-direct/ViewerNetworkDisplayDeviceTest.java#L139)

Running only the Tor pending-lease method, with the corrected label
expectations, reproduced the stall before the test reported a result.
The emulator logged 3,033 repeated layout warnings for the same status
view before the disposable app was stopped. This rules out preceding
methods in the class as a required trigger. The worktree-base and
current `decorateBlocked` methods match byte for byte. The test uses a
controlled Tor fixture, and the repeated layout is a viewer observation.
It does not measure a live Tor connection or establish a specific
setter as the cause.
[Isolated reproduction](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/shared-viewer-tor-single/receipts.txt) ·
[Connected report](../../../.scratch/p063-implementation/ordinary-release-proxy-quarantine/shared-viewer-tor-single/connected-results.xml)

The follow-up disposable build skipped clearing text compound drawables
when both the absolute and relative drawable slots were empty. Android's
`TextView.setCompoundDrawables` requests layout even for a clear with
nothing to remove. The stage layout callback invokes the message
decoration again. It otherwise used the same viewer decoration and
instrumentation assertions as the isolated reproduction.

The same API30 x86_64 case passed in 2.2 seconds. It showed Preparing
until the held proxy completion, recorded no requests when Details
opened, and loaded the fixture page with one GET after the original
completion. The status-view layout warning count went from 3,033 in the
aborted original run to zero for the completed trial. The condition is
visible in the trial APK's DEX. This establishes a sufficient correction
for the reproduced stall. The change is confined to the trial build.
[Candidate diff](../../../.scratch/p063-implementation/tor-status-layout-trial/singleton-evidence/candidate.diff) ·
[Trial bytecode](../../../.scratch/p063-implementation/tor-status-layout-trial/singleton-evidence/candidate-dex.txt) ·
[Matching decoded test method](../../../.scratch/p063-implementation/tor-status-layout-trial/singleton-evidence/instrumentation-method-dex.txt) ·
[Trial APK comparison](../../../.scratch/p063-implementation/tor-status-layout-trial/singleton-evidence/package-differences.txt) ·
[Runtime receipts](../../../.scratch/p063-implementation/tor-status-layout-trial/singleton-evidence/receipts.txt) ·
[Passing result](../../../.scratch/p063-implementation/tor-status-layout-trial/singleton-evidence/connected-results.xml)

With that guard alone, a full-class run completed seven methods and
timed out in the Tor HTTP-error/recreation method. The fixture received
its expected initial GET. Recreation stalled with 7,791 layout warnings
for the same status view. The blocked branch still installs a new
compound drawable each time the stage lays out. Android's intrinsic
bounds helper delegates to the same layout-requesting setter. That
result motivated the next trial, which reapplies the existing decoration
only when the message enters or leaves the blocked state. Titles and
footnotes still update when the scene changes.
[Partial run](../../../.scratch/p063-implementation/tor-status-layout-trial/guarded-clear-class/summary.txt) ·
[Recreation warning receipts](../../../.scratch/p063-implementation/tor-status-layout-trial/guarded-clear-class/logcat-crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest-httpFailureKeepsHealthyTorReadyThroughFinishAndRecreationDoesNotReplay.txt) ·
[Second trial diff](../../../.scratch/p063-implementation/tor-status-layout-trial/candidate-transition.diff)

The second trial passed all eight ordinary shared-viewer methods on the
same API30 x86_64 guest. In the recreated Tor viewer, the original
retirement barrier reported BUSY with no replacement renderer and the
page remained Not loaded. Only the earlier GET was recorded. Explicit
Retry recovered to an empty ready viewer. There was one status-view
layout warning in that method and no repeating loop. Debug assembly,
lint and the five focused viewer JVM cases passed. The Tor exercises
use the controlled fixture. The correction remains an isolated debug
source replacement and does not select the final Nym design.
[Eight passing cases](../../../.scratch/p063-implementation/tor-status-layout-trial/transition-evidence/connected-results.xml) ·
[Retirement and layout receipts](../../../.scratch/p063-implementation/tor-status-layout-trial/transition-evidence/receipts.txt) ·
[Built DEX](../../../.scratch/p063-implementation/tor-status-layout-trial/transition-evidence/candidate-transition-dex.txt) ·
[Artifact hashes](../../../.scratch/p063-implementation/tor-status-layout-trial/transition-evidence/artifact-sha256.txt)

### Proposed Nym viewer flow after owner feedback

Keep the Clear status pills and Zorro masthead from the P-054 viewer
references. Replace the permanent stack with the action for the present
state. Connect opens the consent dialog. Confirming starts an empty
route with Cancel available. Ready offers Load page. After Load, give the
page the viewport and return to the ordinary Reload, Inspect and Details
actions. While a route is ready, Details offers Disconnect in its action
row. Closing the viewer still requests retirement.

Keep route and page status separate. An unproved retirement shows one
short reason and Details, with Back or Close available. Once retirement
is verified, a new attempt uses Connect and a separate Load. A page
failure can offer Reload while the route remains ready. Place the
request-body explanation in Inspector and keep the compact Scripts off
label on the viewer. Show the exact destination, selected resolver,
connection conditions and required privacy disclosures in the Connect
confirmation. Keep route limits and the passive observations in Details.
[Viewer references](../../design/P-054/option-b-clear-cards/DESIGN.md#viewer-23) ·
[Zorro viewer references](../../design/P-054/option-e-zorro/DESIGN.md) ·
[Start and Load contract](../../SPEC.md#b-1-routing-choice) ·
[Route presentation contract](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

The conversation preview is an English interaction proposal with a
fictional page visit. The browser check exercised consent dismissal,
Connect, cancellation, explicit Load, and Disconnect. It checked ten
viewer states at two widths, both text sizes, both skins and both
appearances. The example demonstrates layout and interaction for the
design decision. Android rendering and accessibility evidence require
the resulting native preview after this proposal is approved.

#### Revised entry from the existing route picker

The first proposal put an idle viewer with a Connect action between
Open with Nym and the required confirmation. The revised preview puts
the confirmation directly after the existing Open with Nym action.
Cancel returns to Visit with its destination and route selection
retained. Confirm opens an empty viewer and starts preparing Nym.
Load page appears only once the route is ready. A disconnected viewer
still requires a new explicit Connect and Load for recovery.

The comparison uses the existing Direct, Tor and Nym choices for a
public HTTPS address. The production Visit code already uses one
route selector, and dispatches the Nym choice to the fixed viewer.
An eligible Tor viewer asks the shared Tor controller to start when
the viewer opens. The example shows that entry without the Nym
confirmation. This proposal changes only the order of the Nym entry
screens. Approval of the revised design is pending.
[Current Visit dispatch](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L292) ·
[Tor start](../../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java#L61) ·
[Nym confirmation and explicit Load](../../SPEC.md#b-1-routing-choice)

The revised browser preview exercised both route selections, the
return from a cancelled Nym confirmation, confirmation, readiness,
explicit Load and Disconnect. It checked twelve states at two
widths, both text sizes, both skins and both appearances. Its Tor
and Direct screens illustrate the differing entry behavior using a
sample address. Native previews and phone behavior remain separate.

The next preview revision uses the app's own Direct, Tor and Nym
glyphs in the picker and viewer identity. A selection check sits
beside the icon so selecting a route leaves all three text labels
aligned. The preview selector uses the short label Disconnected.
Zorro's unavailable warning uses its existing alert artwork. Its
blocked and page-failure examples use the stop artwork and a short
speech bubble. The images are derived from the app's vector resources
with their light and dark colors. The browser check verified alignment
on each selection and loaded the Zorro artwork at both text sizes and
appearances. Native visual review remains pending.
[Zorro Tor glyph](../../../app/src/main/res/drawable/e_ic_tor.xml) ·
[Nym glyph](../../../app/src/main/res/drawable/ic_nym_mixnet.xml) ·
[Zorro alert](../../../app/src/main/res/drawable/e_mascot_alert.xml) ·
[Zorro stop](../../../app/src/main/res/drawable/e_mascot_stop.xml)

#### Revised selection and Zorro guidance

After owner feedback, the Clear selector uses the existing filled
primary-button colors on the chosen route and drops the extra check
mark. Its icons remain centered and the three controls retain radio
selection semantics. The existing Visit selector uses a surface with a
blue outline, and the ordinary selected segment uses a tonal fill with
a check. The Clear preview shows the filled treatment for this picker.
Zorro keeps its framed selection and moves the check to the corner,
away from the centered route icon.

Zorro introduces the selected route in a single bubble, using the calm
portrait and circular spot from the existing Guide. The unavailable
warning uses the alert portrait and burst. A blocked route and page
failure use the stop portrait and error octagon. The viewer places the
route and stage together on one line, then shows page and scripts as
aligned secondary facts. Narrow large-text layouts let the secondary
facts wrap and let the Visit content scroll to its Open action.

The local browser check exercised the consent, Load, Cancel and
Disconnect interactions. It checked selection and status alignment and
the Zorro artwork at three widths, 100% and 200% text, in both skins
and appearances. This revision is an Android design proposal awaiting
owner approval.
[Existing Visit selector](../../../app/src/main/res/color/b_visit_segment_bg.xml) ·
[Clear selected segment](../../../app/src/main/res/values/b_styles.xml#L222) ·
[Zorro Guide](../../../app/src/main/res/layout/e_guide_page_routes.xml#L3) ·
[Alert spotlight](../../../app/src/main/res/drawable/e_deco_spot_alert.xml) ·
[Error spotlight](../../../app/src/main/res/drawable/e_deco_spot_stop.xml)

### Integrated idle-data test preparation

P-061 measured prototype idle data in 120-second stopped windows
around a 180-second ready window. Its USB-attached run did not
estimate battery cost. For the integrated viewer, the new opt-in
instrumentation method reuses those windows and the positive Quad9
page check. It admits only the disposable acceptance package and
explicit method selector. It samples the target process's own UID
and checks the same eligible network and renderer generation. The
ready interval holds the viewer before Load, with zero observed
page requests and an unarmed route. After the interval it uses
explicit Load and verifies original route retirement at Stop before
starting the final baseline.

The result reports elapsed time and receive/transmit byte deltas
only. These counters include traffic charged to the app UID and
do not attribute bytes to individual SDK mechanisms or cover other
UIDs. The test records battery cost as unavailable in this data-only
run. Offline debug instrumentation assembly passed. The counters and
method marker were verified in the test APK and the markers were
absent from the app APK. Neither APK was run on a phone in this
pass. A current-source non-debuggable acceptance build and a separately
approved measurement are required for runtime evidence.
[P-061 measurement](../../verification/P-061-slice5.md) ·
[Integrated test](../../../app/src/androidTest/java/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L159) ·
[Build](../../../.scratch/p063-implementation/integrated-idle-data/build.log) ·
[Compiled sampler](../../../.scratch/p063-implementation/integrated-idle-data/uid-counter-dex.txt) ·
[APK hashes](../../../.scratch/p063-implementation/integrated-idle-data/artifact-sha256.txt)

The release target and its same-signed instrumentation companion now
also build offline. The target is non-debuggable and restricts the
temporary profile to the same disposable package and previously
recorded Nokia configuration. The app requests Internet and network
state access. Its companion declares no permissions. The UID sampler
and output fields are present in the companion only. The compiled
network security policy matches ordinary pURL, and the ARM64 Nym
library matches both the source-verified ordinary release and the
earlier phone APK. The ordinary release was checked separately for
exclusion of the idle-test and temporary-profile markers.

This is a packaging receipt. Neither package was installed in this
pass. No idle-data or battery measurement has been collected for this
build.
[Release build and test assembly](../../../.scratch/p063-implementation/android-release-idle-data/build.log) ·
[Artifact and permission receipt](../../../.scratch/p063-implementation/android-release-idle-data/apk-receipt.json) ·
[Compiled sampling scope](../../../.scratch/p063-implementation/android-release-idle-data/release-scope.txt) ·
[Ordinary release exclusion](../../../.scratch/p063-implementation/android-release-idle-data/ordinary-idle-exclusion.txt)

### Active Nym relay retirement

The workstation test for qualification expiry now completes a numeric
SOCKS CONNECT through the managed broker and exchanges one byte in each
direction. Earlier evidence for this test ended at the SOCKS greeting.
At the captured deadline, the test observes both original socket ends
close and waits for the relay tasks and session ownership to finish.
Rolling back the test clock leaves the expired generation invalid.
The Nym HTTP adapter refuses a new request from that grant.

A second case closes the managed broker while an independently
established relay is active. It observes both directions complete and
both socket ends close. These tests exercise the actual broker and
connector using a synthetic resolver and listener on loopback. The
separate Android and Nokia receipts cover the worker and controller
Stop paths. The new JVM results do not exercise a live mixnet,
browser traffic or new phone behavior.

All 50 focused JVM cases passed, including the Nym requester
qualification, worker ownership and Binder command-admission cases.
[Expiry test](../../../app/src/test/java/crypto/crab/app/purl/nym/NymNativeRouteHttpTest.java#L80) ·
[Active broker close](../../../app/src/test/java/crypto/crab/app/purl/ui/web/NativeRouteBrokerTest.java#L175) ·
[Focused results](../../../.scratch/p063-implementation/active-stream-expiry/totals.txt) ·
[Build log](../../../.scratch/p063-implementation/active-stream-expiry/final-build.log)

#### Android worker retirement during an unfinished TLS response

On the owned Android 11 x86_64 emulator, two cases used the production
Nym worker, managed broker, and HTTP adapter with a local stand-in for
the SDK and public requester. Each case armed the original worker,
read one byte of a two-byte HTTPS response and confirmed that the
server was holding the second byte. An authenticated Stop command and,
in a separate case, the captured qualification deadline interrupted
the original read with a protocol error before the call timed out.
Both cases verified original Binder death and process exit, retired the
original ownership record, observed that its broker endpoint no longer
accepted connections, and confirmed that the old client refused a new
request. The fixture saw exactly one GET per case.

The Binder death callback was observed 11 ms after the Stop send
timestamp and 17 ms after the qualification deadline. These are single
observations, not latency guarantees. The Stop fixture was configured
to hold SDK disconnect, but its entry marker was absent. Stop closes
the broker's lifetime predicate before scheduling native disconnect.
The broker can then invoke the worker's terminal callback independently
of that thread. The result establishes that this worker can retire
without a completed SDK disconnect. It does not identify which thread
terminated the worker or measure Rust SDK shutdown.

The first run reached the final assertions, where its receipt parser
failed because it used `String.lines()` on Android 11. The passing run
used `Files.readAllLines`. The disposable build passed debug assembly,
focused JVM tests, lint and both Android tests. Fixture DEX markers
were absent from the available ordinary debug APKs. This covers the
worker and HTTP adapter on this emulator. It does not add a renderer,
public-mixnet or phone result.
[B-2 retirement contract](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Worker Stop](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L231) ·
[Broker retirement callback](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L441) ·
[Android assertions](../../../.scratch/p063-implementation/android-active-body-retirement/passed-evidence/NymActiveBodyRetirementDeviceTest.java#L76) ·
[Passing cases](../../../.scratch/p063-implementation/android-active-body-retirement/passed-evidence/connected-results.xml) ·
[Timing receipts](../../../.scratch/p063-implementation/android-active-body-retirement/passed-evidence/receipts.txt) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-active-body-retirement/passed-evidence/artifact-sha256.txt) ·
[First run](../../../.scratch/p063-implementation/android-active-body-retirement/api30-parser-failure/connected-results.xml)

### Nym HTTP adapter redirect authority

B-1 requires the original URL's authority to pass the Nym policy on
every redirect. The manual redirect handler checked the original
spelling with the shared destination classifier, which accepts an
authority with one user-information separator. It then passed the
normalized OkHttp URL to the Nym admission callback. OkHttp removes
empty user information when serializing that URL. The JVM baseline
confirmed that such a redirect reached the next admission callback.
The test stopped the call at that callback before a second exchange.

The Nym viewer now selects a distinct manual redirect policy. It
applies the existing Nym destination rules to the resolved original
`Location` spelling and then keeps the canonical URL for the request.
It refuses a network-path reference with an empty authority, because
Java URI can treat it as an ordinary path while OkHttp interprets a
later segment as the authority, even when both report the same host.
The current renderer, workload and route still gate the canonical hop.
Direct, Tor and I2P retain their existing redirect policies.

The JVM regression covers both empty username and empty username plus
password separators. Both are refused before a second admission or DNS
lookup. The ordinary debug build and all 1,374 JVM tests passed, and
debug lint reported zero errors and 1,227 warnings. This is the HTTP
adapter path. Browser-owned forms and WSS remain subject to their
separate URL-admission evidence.
[B-1 URL rules](../../SPEC.md#b-1-routing-choice) ·
[Viewer policy selection](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L2828) ·
[Raw redirect check](../../../app/src/main/java/crypto/crab/app/purl/utils/RedirectCookieUtils.java#L312) ·
[JVM regression](../../../app/src/test/java/crypto/crab/app/purl/utils/RedirectAdmissionWireTest.java#L542) ·
[Baseline failure](../../../.scratch/p063-implementation/nym-redirect-baseline.xml) ·
[Ordinary build and lint](../../../.scratch/p063-implementation/nym-redirect-final-validation.log)

The first Android run used the ordinary release gate, which kept
Start unavailable on the x86_64 emulator. The corrected disposable
build reused the package-, API- and ABI-scoped gate from the earlier
controlled viewer. Its Android 11 test loaded a relative redirect and
the resulting page and stylesheet. In separate visits, it refused
empty user information and the ambiguous same-host form. Both refusals
set the page failure state while the route remained ready. The peer
observed the three initial requests and the allowed follow-ups only.
The test completed Stop for all three original visits and found no
replay. The ordinary debug APK contains the redirect policy and excludes
the fixture and instrumentation markers.
[First Android result](../../../.scratch/p063-implementation/android-nym-redirect/pre-admission-evidence/connected-results.xml) ·
[Passing Android result](../../../.scratch/p063-implementation/android-nym-redirect/passed-evidence/connected-results.xml) ·
[Runtime receipt](../../../.scratch/p063-implementation/android-nym-redirect/passed-evidence/receipts.txt) ·
[Source and artifact hashes](../../../.scratch/p063-implementation/android-nym-redirect/passed-evidence/artifact-sha256.txt)

#### Native Tor and Nym status alignment

The owner approved the browser alignment proposal for Tor and Nym in
Clear and Zorro. The Android viewer now aligns the route, page and
scripts text baselines within each row. Each label stays separate at
large text and can wrap to the next row. Clear uses compact padding and
text alone for the passive page-not-loaded and scripts-off statuses.
Tor and Nym use a short Preparing label in all four shipped locales.

The disposable Android 16 x86_64 capture used a 411 dp portrait viewport
in English and light appearance. The Tor header uses the production
presenter with a staged Preparing label. The rest of that scene can
show the fixture's blocked connection or Retry action. The Nym viewer
reached Ready with the controlled local requester before explicit Load.
The native layout checks saw all three labels in one row in all four
100% views. At 200% the labels stayed visible and shared a baseline
where they occupied the same row. Each screenshot followed a committed
Android frame. Build, lint, 14 focused JVM checks and the native capture
passed. The screenshots are for the owner's visual approval before
independent review.

[Presentation binding](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L383) ·
[Native baselines](../../../.scratch/p063-implementation/android-status-alignment/final-native-baselines.log) ·
[Capture result](../../../.scratch/p063-implementation/android-status-alignment/final-native-instrumentation.log) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-status-alignment/final-artifact-sha256.txt)

### Unexpected Nym WebView renderer loss

The shared viewer's renderer-loss callback used to record a shared
viewer error and then destroy the WebView. For Nym the after-destroy
hook requests ordinary Stop. The Nym presenter reads the controller's
failure, so this path could report Stopped after losing the renderer.
The callback now reports the loss to the Nym controller while the
original renderer is still current. The existing stop path closes
admission, cancels pending Load and requests retirement. The existing
after-destroy hook remains the only release of the original WebView's
lease. The existing route-lost message survives completed retirement.
[B-2 retirement](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[B-13 status](../../SPEC.md#b-13-shared-viewer-route-and-network-status) ·
[Renderer callback](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1717) ·
[Controller failure and Stop](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L380)

On the read-only Android 16 x86_64 emulator, the disposable package
loaded the controlled HTTPS page and cross-host stylesheet. The
instrumentation terminated the real WebView renderer. It observed the
original worker's kernel retirement, no page replay, the visible
route-lost reason and a disabled Load. A second explicit Start acquired
a different worker incarnation without sending another page request.
The separate Load delivered a second page and stylesheet. Stop retired
that worker. The emulator stopped after the run. Debug assembly,
focused JVM checks and lint passed. This qualifies the lifecycle case
with the controlled requester. The ordinary ARM64 release and public
requester remain separately gated.
[Capture assertions](../../../.scratch/p063-implementation/android-nym-renderer-loss/test/crypto/crab/app/purl/nym/NymControlledBrowsingDeviceTest.java#L151) ·
[Instrumentation](../../../.scratch/p063-implementation/android-nym-renderer-loss/passing-instrumentation.log) ·
[Build and lint](../../../.scratch/p063-implementation/android-nym-renderer-loss/passing-build.log) ·
[Source and artifact hashes](../../../.scratch/p063-implementation/android-nym-renderer-loss/artifact-sha256.txt)

### Current ARM64 idle-data acceptance pair

The earlier idle-data APK's recorded source hashes differ from the
current viewer, DoH resolver, activity and controller. A separate
offline build now packages the current sources, including the renderer
loss correction, and repeats the previous disposable package and exact
Nokia configuration checks. It retains the previously tested fixed
requester and Quad9 Secure under a temporary test profile. The current
non-debuggable target includes the byte-identical ARM64 Nym library
used by the earlier release acceptance APK and passes 16 KiB ZIP
alignment. The app has Internet, network state and its internal
receiver permission. The same-signed test APK declares no permissions.
No production qualification was added.

The prepared runner checks the two APK hashes, permission receipts,
profile window and explicit method. Its default mode checks the
workstation files only. The phone mode requires separate owner
approval. It pins the single approved USB device, queries only the
two disposable package IDs, runs the own-UID measurement and reads
only that instrumentation output. It requires both package IDs to be
absent before install and confirms their removal after the run. Its
result parser rejects a skipped test, a missing interval or a short
interval. No phone execution or idle-data measurement occurred here.

The measurement holds validated unmetered Wi-Fi without a VPN and the
same foreground viewer. The three windows are 120 seconds before
Start, 180 seconds Ready before Load and 120 seconds after verified
Stop. Explicit Load through Quad9 to zecsite.org follows the Ready
window. The result covers bytes charged to the app UID, and battery
cost is recorded as unavailable. The working public adapter test and
idle-data counts cannot qualify native browser capabilities. The
earlier synthetic logging results still do not supply actual SDK and
verifier logging evidence for the public release.
[B-13 evidence](../../SPEC.md#b-13-shared-viewer-route-and-network-status) ·
[Measurement assertions](../../../app/src/androidTest/java/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L159) ·
[Scoped runner](../../../.scratch/p063-implementation/android-release-idle-current/run-nokia-idle.py) ·
[Current source hashes](../../../.scratch/p063-implementation/android-release-idle-current/source-sha256.txt) ·
[APK receipt](../../../.scratch/p063-implementation/android-release-idle-current/apk-receipt.json) ·
[Build](../../../.scratch/p063-implementation/android-release-idle-current/build.log)

#### Logging evidence for the exact ARM64 acceptance APK

The native entry extracted from the current non-debuggable acceptance
APK is byte-identical to AGP's stripped output. Its executable
section matches the generated JNI library before stripping. The
packaged Java verifier was checked against the classes from the
checksum-pinned Rustls platform verifier Android helper. This check
uses the same app APK hash recorded for the pending idle-data run.

The locked ARM64 dependency tree includes tracing-subscriber via
nym-bin-common. The patched SDK calls its logging setup in the
standalone TCP proxy binaries. pURL embeds the SDK library and starts
its SOCKS client through the JNI entry. The generated library has
the log and tracing dispatcher state, and the no-op logger symbols.
The audit found no named setup/registration symbols for the examined
logging entry points in that library and no Android log or syslog
dynamic imports. These observations do not establish runtime silence.

The packaged Android verifier itself calls Android Log. The four
observed call sites contain a fixed missing-TrustManager message, a
TrustManager initialization exception, a system trust-anchor alias
and a fixed message for an EKU exception. Separate TLS validation
failures return a status and message to the Rust verifier; its source
can emit that message through the Rust logging facade. Consequently
the actual dependency must be included in any positive runtime
logging experiment even though the app's two existing Android logging
fixtures pass. The idle-data run reads instrumentation output only
and cannot supply this evidence. Actual SDK/verifier startup,
request and failure-path logging remains open for B-5 and B-13.

For a future capture, keep independent positive markers for the main
app and original worker and include the native startup or TLS
verification failure path. A query canary in the HTTPS request can
exercise the app adapter, but is not a substitute for the worker
check: the native broker connection carries the validated numeric
target and relays the encrypted HTTPS body. Any Nokia log capture
requires its own approved scope.
[B-5](../../SPEC.md#b-5-routine-network-logging) ·
[JNI entry](../../../app/src/main/nym/src/android.rs) ·
[SDK library startup](../../../app/src/main/nym/src/lib.rs) ·
[Artifact hashes](../../../.scratch/p063-implementation/arm64-release-logging-audit/artifact-sha256.txt) ·
[ARM64 dependency edges](../../../.scratch/p063-implementation/arm64-release-logging-audit/tracing-subscriber-dependencies.txt) ·
[Native dynamic symbols](../../../.scratch/p063-implementation/arm64-release-logging-audit/native-dynamic-symbols.txt) ·
[Packaged verifier logging instructions](../../../.scratch/p063-implementation/arm64-release-logging-audit/packaged-log-calls.txt)

#### Runtime check of the packaged Java verifier

The read-only Android 16 x86_64 emulator ran the unchanged
non-debuggable idle-data acceptance APK. A separate, same-signed
instrumentation companion had no permissions and did not define the
verifier class. Runtime loaded the original class from the target
APK. The companion invoked the exact private Android chain-verifier
method called by Rust, with the same authentication type and allowed
server EKU. It passed a synthetic untrusted leaf, the same leaf at an
explicitly expired time and malformed certificate bytes. The original
helper returned UnknownCert, Expired and InvalidEncoding respectively.
The exact target PID's log contained positive markers before and
after the calls and did not contain the synthetic certificate host.
No TLS connection, installed trust-root change or physical phone
access was required. The test and emulator cleanup completed.

This proves those Java helper paths on the emulator with the actual
packaged class. It does not exercise the ARM64 Rust caller, native
SDK runtime, successful trust validation or the original worker PID.
The actual cross-process logging acceptance remains open.
[Rust verifier JNI call](../../../.scratch/p063-implementation/cargo/registry/src/index.crates.io-1949cf8c6b5b557f/rustls-platform-verifier-0.7.1/src/verification/android.rs#L166) ·
[Companion assertions](../../../.scratch/p063-implementation/arm64-release-logging-audit/android-test/crypto/crab/app/purl/nym/NymPackagedVerifierLoggingTest.java#L33) ·
[Runtime receipt](../../../.scratch/p063-implementation/arm64-release-logging-audit/original-verifier-runtime.log) ·
[Runtime input hashes](../../../.scratch/p063-implementation/arm64-release-logging-audit/runtime-inputs-sha256.txt)

#### Nym archive child after actual parent-process loss

B-4 requires a separate case for ordinary archive receipt loss. The
read-only Android 16 x86_64 emulator used a disposable launcher
subclass of the production viewer and a counted local content
provider. The test imported the original bytes once, used the
production Links confirmation to select Nym and verified that the
parent's snapshot reader retired before the child opened. Start
remained separate and the child was left before starting Nym.

Android saved the suspended parent with an imported snapshot in task
8. The runner moved the task off screen, terminated the fixture's
original app process and independently confirmed its absence. Bringing
the task forward restored task 8 in a different process. The parent
had no retained object or snapshot reader, displayed the Import again
reason and action and omitted Display snapshot. The provider open
count remained one. The worker and request receipts remained absent.
This is the ordinary import case after process loss. The earlier
retained-import and kept Raw results cover their respective ownership
cases. The emulator stopped and the current release acceptance APK
excludes the diagnostic launcher and provider.

The initial run stopped on a fixture assertion about the return value
of the radio button click. The corrected run uses the selected state
as the existing archive child test does.
[B-4](../../SPEC.md#b-4-url-and-archive-entry-modes) ·
[Saved receipt check](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L215) ·
[Probe assertions](../../../.scratch/p063-implementation/android-nym-archive-process-loss/java/crypto/crab/app/purl/ui/web/ArchiveProcessLossProbeActivity.java) ·
[Actual process and task receipt](../../../.scratch/p063-implementation/android-nym-archive-process-loss/verified-process-loss.log) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-nym-archive-process-loss/artifact-sha256.txt)

#### Recreating a Nym viewer during startup and after Ready

B-2 requires both lifecycle cases and B-3 limits script consent to the
same logical viewer. The disposable Android 16 x86_64 fixture used the
production viewer, controller and private worker service with a local
SOCKS and TLS peer. Its replacement native entry could hold the exact
claimed worker in startup before creating a listener. The test saw
controller STARTING, disabled Load and no destination requests. It
recreated the Activity, waited for the original controller's terminal
state and independently checked retirement of PID 3012's process
identity. The replacement viewer had no inherited controller and
sent no traffic. A distinct worker started only after confirmation,
and explicit Load delivered the fixture page and its stylesheet.

The second case reached Ready and loaded once with scripts off even
though the global preference was on. It granted script consent for
the next document and verified zero requests from the consent itself.
After recreation, the original worker retired. No requests were
replayed, and the successor sent nothing before Load. The confirmed
Load used the retained same-viewer decision. The page reported WebRTC
absent, the fixture received the exact captured POST body, and the
controlled WSS upgrade opened. A separate new logical viewer with
the global preference still on explicitly started and loaded with
scripts off. It produced no additional script POST.

Both instrumentation methods, 14 focused JVM checks, debug assembly
and lint completed, and the emulator stopped. This uses Activity
recreation and the controlled provider gate for Google WebView version
code 694313738 on a 4 KiB emulator. It supplies scoped B-2 and B-3
lifecycle evidence. Public Nym SDK startup, ARM64 release admission,
native form consent and the previous Chromium URL-userinfo refusal
findings remain separate.
[B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[B-3](../../SPEC.md#b-3-viewer-controls) ·
[Saved viewer decisions](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L954) ·
[Probe assertions](../../../.scratch/p063-implementation/android-nym-recreation-consent/test/crypto/crab/app/purl/nym/NymRecreationDeviceTest.java) ·
[Instrumentation](../../../.scratch/p063-implementation/android-nym-recreation-consent/verified-instrumentation.log) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-nym-recreation-consent/artifact-sha256.txt)

#### Offline native refusal in the packaged ARM64 library

The same unchanged, non-debuggable ARM64 acceptance APK was installed
on the Android 16 x86_64 workstation emulator with ARM64 explicitly
selected. The SDK image provides ARM64 translation. The test companion
shares the target signer, contains no native library and requests no
permissions. Android launched it in the target's declared private Nym
process. The companion verified the target UID, process name, class
loader and ARM64 library path. The only Nym library in the target APK
is the recorded AArch64 ELF.

The packaged JNI initialized its Android certificate verifier. It then
passed a malformed requester string with a synthetic canary into the
original Rust startup entry. The pinned SDK's exact requester parser
rejected the string before its connection path. JNI returned the fixed
RequesterIdentity code (-2). The listener port remained zero before
and after the rejected Start and after Stop. The selected process's
log contained independent begin and end markers and no synthetic
requester canary. The emulator and its isolated ADB server stopped.
This inspection used no Nokia access or public Nym destination.

This supplies B-5 evidence for one native failure path in the packaged
release library under translation. Instrumentation invokes the
original JNI directly in the declared process, without binding the
worker service. A successful public session, runtime directory or
gateway TLS failure, and combined main/worker logging in an actual
ARM64 release session remain separate evidence.
[B-5](../../SPEC.md#b-5-routine-network-logging) ·
[Original JNI](../../../app/src/main/nym/src/android.rs#L25) ·
[Requester refusal before connect](../../../app/src/main/nym/src/lib.rs#L48) ·
[Instrumentation assertions](../../../.scratch/p063-implementation/arm64-native-start-logging/java/crypto/crab/app/purl/nymaudit/NativeStartLoggingAudit.java#L42) ·
[Runtime receipt](../../../.scratch/p063-implementation/arm64-native-start-logging/verified-instrumentation.log) ·
[APK and source hashes](../../../.scratch/p063-implementation/arm64-native-start-logging/artifact-sha256.txt)

#### Scoped logging for a live ARM64 acceptance run

An offline rehearsal on the unchanged translated ARM64 APK placed
instrumentation in both the main and original Nym worker processes.
The worker reported its own PID. The runner returned Process crashed
during the unbind and retirement case, before the main process
supplied a passing test result. This does not qualify the original
Stop and logging sequence.

The corrected disposable release pair uses the existing main-process
test runner. The target's only diagnostic worker source change adds a
startup log marker containing its PID and monotonic time. APK
inspection verified that this marker is packaged, the original ARM64
Nym library is byte-identical to the earlier Nokia candidate, and the
permissions, private worker, package IDs and common test signer match.
The companion declares no permissions. Both APKs built offline.

The prepared method reuses the earlier Start and Load assertions,
then confirms that the original worker remains current through a
Quad9-backed load of zecsite.org with a random synthetic query value
and that Stop reports retirement. It limits Logcat to the disposable pURL UID and
the exact two process IDs, checks current-window main and worker
markers and emits only PID and pass/fail receipts. Raw logs are not
saved. The workstation runner checks its APK hashes and the temporary
profile locally by default, with an explicit separate device mode for
owner approval. The receipt parser rejected missing, duplicate or
inconsistent test evidence in host checks. There was no Nokia run.
A runtime log finding for this public session remains outstanding
and distinct from the packaged offline refusal already measured.
[B-5](../../SPEC.md#b-5-routine-network-logging) ·
[Rehearsal result](../../../.scratch/p063-implementation/android-release-public-logging/exact-apk-two-process-rehearsal.log) ·
[Test-only worker diff](../../../.scratch/p063-implementation/android-release-public-logging/test-worker-diff.patch) ·
[Public logging assertions](../../../.scratch/p063-implementation/android-release-public-logging/test/crypto/crab/app/purl/nym/NymPublicLoggingDeviceTest.java) ·
[APK inspection](../../../.scratch/p063-implementation/android-release-public-logging/verification.log) ·
[Scoped runner](../../../.scratch/p063-implementation/android-release-public-logging/run-nokia-logging.py) ·
[Artifact hashes](../../../.scratch/p063-implementation/android-release-public-logging/artifact-sha256.txt)

The revised offline rehearsal installed the exact disposable logging
target on the Android 16 emulator with ARM64 translation. A minimal
same-signed companion ran in the main process and bound the original
private worker under the real ownership reservation. It sent no
START command. After unbinding, the test observed Binder death and the
ownership record's kernel retirement proof. The original process was
absent. The main runner still obtained both current-window markers
with Logcat constrained by the disposable app UID and the exact
process IDs. A separate synthetic main-process log control was
visible only in the main capture. It emitted a passing receipt and
the emulator stopped. This establishes the revised measurement
method after worker death. Live Nym logging and the Nokia measurement
remain separate.
[Rehearsal assertions](../../../.scratch/p063-implementation/arm64-logging-retirement/java/crypto/crab/app/purl/nymaudit/WorkerLogRetirementAudit.java) ·
[Passing rehearsal](../../../.scratch/p063-implementation/arm64-logging-retirement/verified-instrumentation.log) ·
[Exact rehearsal APKs](../../../.scratch/p063-implementation/arm64-logging-retirement/verified-apks-sha256.txt)

#### Effective network replacement when a VPN is added or removed

P-061 slice 5 observed successful requests while the Nokia already had
a manually connected VPN. P-063 separately observed actual Wi-Fi loss
and explicit recovery. B-2 also requires the embedded generation to
retire when its captured app-default network is replaced, and requires
an eligible VPN to receive the same checks as any other effective network.

The isolated Android 16 test reuses the excluded P-053 VPN fixture
with Android's real consent prompt and an allowlist containing only
the disposable pURL package. It establishes consent before opening
the viewer, then starts and stops the VPN while the viewer retains
focus. The three expected visits each require a fresh Start and Load,
use the exact Android-reported default network, and receive a fresh
synthetic HTTPS page and stylesheet from an owned local Nym fixture.
The intermediate checks require retirement of each original worker,
loss-of-route status, renderer removal and no destination replay.
The test source compiled against the previous fixture classes and
cached Android dependencies. Both disposable APKs then assembled
offline. The packaged VPN activity and service are private and scoped
to this emulator fixture. The test has no phone or public Nym path.
[B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[P-061 slice 5 VPN observation](../../verification/P-061-slice5.md#L121) ·
[P-053 VPN fixture](../../../app/src/dnsVpn/diagnostic/java/crypto/crab/app/purl/dnsvpn/DnsVpnTrialService.java#L34) ·
[Replacement assertions](../../../.scratch/p063-implementation/android-nym-effective-vpn/test/crypto/crab/app/purl/nym/NymEffectiveVpnDeviceTest.java) ·
[Compile receipt](../../../.scratch/p063-implementation/android-nym-effective-vpn/preflight-compile.log) ·
[APK assembly](../../../.scratch/p063-implementation/android-nym-effective-vpn/offline-assembly.log) ·
[Compiled manifest](../../../.scratch/p063-implementation/android-nym-effective-vpn/compiled-trial-components.txt) ·
[Source hashes](../../../.scratch/p063-implementation/android-nym-effective-vpn/source-sha256.txt)

The connected Android 16 run passed. Android published a different
effective network when the diagnostic VPN started and another transition
when it stopped. The viewer stayed focused. Both original Nym workers
reached their terminal state and were independently retired by process
identity. The retired views had no renderer and no Load authority.
The original traffic receipts were unchanged through both replacements
and both subsequent Starts. Each explicit Load produced one page,
including the stylesheet, on its newly selected network. The run stopped
the third worker, retired the original diagnostic TUN descriptor and
reader, and confirmed the VPN was absent. The emulator stopped normally.
This supplies the effective-network lifecycle evidence from a controlled
local transport. The real VPN/Nokia coexistence evidence remains the
separate P-061 result.
[Connected result](../../../.scratch/p063-implementation/android-nym-effective-vpn/verified-instrumentation.log) ·
[Emulator cleanup](../../../.scratch/p063-implementation/android-nym-effective-vpn/verified-emulator-summary.txt) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-effective-vpn/compiled-apks-sha256.txt)

#### In-place metering change

B-2 requires a validated, unmetered effective network at confirmed
Start and retirement when a required capability disappears. The
Nym controller checks these capabilities before reserving anything.
The parent and worker default-network callbacks also check them.

The isolated Wi-Fi policy trial first refused the emulator's two
policy rows. A diagnostic capture established that both rows named
AndroidWifi with the same override. A corrected trial selected the
connected Wi-Fi and accepted identical rows. On that run, the
foreground viewer reached Ready and loaded the synthetic page before
the test changed the emulator's saved metering policy. No callback
showed loss of NOT_METERED on the captured network within the test
window. The test requested restoration of the override and the emulator stopped.
This trial provided no same-network metering or retirement result.
[B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Confirmed Start admission](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L94) ·
[Default-network callback](../../../app/src/main/java/crypto/crab/app/purl/nym/NymDefaultNetworkWatch.java#L19) ·
[Wi-Fi fixture assertions](../../../.scratch/p063-implementation/android-nym-metered/test/crypto/crab/app/purl/nym/NymMeteredDeviceTest.java) ·
[Identical Wi-Fi policy rows](../../../.scratch/p063-implementation/android-nym-metered/initial-emulator-policy-rows.txt) ·
[Missing callback result](../../../.scratch/p063-implementation/android-nym-metered/wifi-capability-not-observed.log)

The separately prepared fixture uses the P-053 disposable VPN with
one test-only control to switch its underlying Android network. The
test requires one validated unmetered Wi-Fi and one validated metered
cellular network in the guest. It checks the same effective VPN
identity and its capabilities before and after each switch. It then
checks original worker retirement, confirmed Start refusal before a
new bind, and recovery only after explicit Start and Load. The APKs
assembled offline. The diagnostic network-state permission and VPN
control exist only in the disposable build.
[Fixture assertions](../../../.scratch/p063-implementation/android-nym-metered-vpn/test/crypto/crab/app/purl/nym/NymEffectiveVpnDeviceTest.java) ·
[Build](../../../.scratch/p063-implementation/android-nym-metered-vpn/offline-assembly.log) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-metered-vpn/compiled-apks-sha256.txt)


The corrected fixed-VPN run passed on Android 16 x86_64. Android
reported the same effective VPN while the test switched its underlay
from unmetered Wi-Fi to metered cellular and back. The original worker
retired with the viewer still focused. A confirmed Start on the
metered network showed refusal before allocating a new controller,
changing the worker receipt or sending requests. Regaining unmetered
access did not replay the page. Fresh Start and Load delivered a
second page and its stylesheet. The original TUN and the replacement
worker also retired, and the emulator stopped.

The first run verified the metering transition and original
retirement, then read the label immediately after the positive
button click. AppCompat queues that button callback. The correction
waits for the dialog to dismiss before asserting the confirmed
refusal. Neither run used public Nym or the Nokia.
[Initial timing assertion](../../../.scratch/p063-implementation/android-nym-metered-vpn/first-confirmation-timing-failure.log) ·
[AppCompat button bytecode](../../../.scratch/p063-implementation/android-nym-metered-vpn/appcompat-button-handler-current.txt) ·
[Passing instrumentation](../../../.scratch/p063-implementation/android-nym-metered-vpn/verified-instrumentation.log) ·
[Source and runtime hashes](../../../.scratch/p063-implementation/android-nym-metered-vpn/verified-source-and-runtime-sha256.txt)

#### Approved GeckoView fixture MHT round trip

The owner approved the isolated experiment. In the existing API30
x86_64 lab, the privileged extension held the original synthetic
document, CSS and SVG responses under one tab and document owner.
The positive capture used the rendered DOM with scripts disabled
and the retained original resource bytes. The fixture observed one
request per source across capture. Oversized and stale requests returned
no archive, and cancelling the in-flight request prevented publication.

The lab produced a 1,308-byte MHT. A separate instrumentation
method imported those exact bytes through the existing pURL offline
viewer in the same emulator. The production parser accepted three
parts and the original document location and text. The offline
renderer displayed the original title and embedded SVG pixels with
page scripts disabled and network loads blocked. The observed pURL
HTTP adapter received zero calls. Both exact tests passed, and the
emulator stopped. APK inspection confines GeckoView and its extension
to the lab. This is a bounded three-part fixture result. It does not
choose a pURL renderer or qualify general archive creation, frame/cache
coverage, resource retention or live Nym with GeckoView.
[Lab capture](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/gecko-capture.log) ·
[Exact-byte reopen](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/purl-reopen.log) ·
[MHT](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/fixture.mht) ·
[APK isolation](../../../.scratch/p063-implementation/gecko-archive-mht/apk-isolation.log)

An additional exact-byte reopen captured the existing offline WebView's
painted viewport. It visibly contains the original paragraph and blue
SVG. Independent image inspection counted the exact stylesheet color
on the rendered paragraph and the SVG fill color. The title, offline
settings and zero adapter calls also passed on the byte-identical
pURL target APK. A preceding accessibility lookup did not return the
paragraph, so the viewport evidence establishes visual rendering only.
[Original CSS and SVG bytes](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/mime-parts.txt) ·
[Native viewport](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/purl-snapshot.png) ·
[Pixel counts](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/painted-colors.txt) ·
[Reopen receipt](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/painted-reopen.log)

#### Renderer decision after the MHT fixture

The current Android WebView has positive integrated scripts-off Nym
delivery and the existing B-4 reader and capture path. Its measured
native form and WebSocket paths failed the B-1 URL-user-information
refusal. The form checks covered the recorded API30 and API36
providers, and the WebSocket check used the API36 provider. A separate provider needs its own positive and refusal
evidence. The SOCKS broker receives the target host and port after
the browser's URL decision, which leaves URL user information to
the browser-facing admission layer.
[Form results](#native-chromium-form-admission) ·
[WebSocket results](#javascript-choice-and-native-script-traffic) ·
[Native SOCKS target](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L315)

The pinned GeckoView 157 lab supplies a concrete candidate URL
decision using its proxy filter ahead of working SOCKS assignment.
It also supplies the recorded held POST cancellation, identified
extension-process loss, one active WSS retirement, and three-part MHT
round trip. These checks use different synthetic fixtures. They leave
open their composition with the production Nym broker and its generation
authority. The installed app's online rendering, body/cookie/redirect
controls, Safe Browsing and WebRTC settings, and archive ownership still
need explicit evidence for any renderer change.
[URL decision](#select-the-working-proxy-only-after-a-url-decision) ·
[Reused TLS connection](#fresh-proxy-decision-on-a-reused-tls-connection) ·
[Active stream](#an-active-wss-stream-after-extension-process-exit) ·
[MHT result](#approved-geckoview-fixture-mht-round-trip) ·
[Existing browser controls](../../SPEC.md#b-3-viewer-controls)

The exact tested lab APK measures 527,203,795 bytes. Its ARM64 native
ZIP entries occupy 175,111,152 bytes. The separate pURL target APK
used in the round trip measures 131,267,283 bytes and has 23,859,536
bytes of ARM64 native entries. The Gecko lab packages ARM64, ARMv7 and
x86_64 native libraries. The pURL target also packages x86. These are
artifact measurements. Startup cost, delivered download size and any
ABI split or product layout require separate measurement and decisions.
[Measured package entries](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/packaged-size.txt)

The smallest next decision is one excluded composition test using the
original Nym broker with controlled DNS and SOCKS peers. Keep the Gecko
lab's refusing default proxy and give a working endpoint only to its
current explicit Load and successful URL decision. Identify the owning
worker and generation at the endpoint. Use the broker fixture's
eligible synthetic `site.example` and `assets.example` hostnames on
port 443. The earlier Gecko fixture's `lab.invalid` suffix is
intentionally refused by the production destination policy. Require a
valid HTTPS resource, a valid native POST and WSS, and zero destination
requests for rejected credential URLs. Retire the original held request and active stream
when the working route is revoked. The reader can use the already
verified fixture MHT without a second fetch. This checks the seam where
two separately working pieces meet. If it passes, choose whether to fund
a Nym-only Gecko renderer and qualify the remaining parity, packaging and
release work. Changing all viewer routes, enabling a narrower release,
or adopting a production Gecko renderer calls for its own decision.
[Destination policy](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java#L10) ·
[Original managed broker](../../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java#L139) ·
[Original worker Load authority](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L99) ·
[Release contract](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

Include empty user-information delimiters in the proposed comparison.
The earlier Gecko filter checked the username and password returned
by JavaScript URL parsing. Its measured cases used nonempty user
information. The Android adapter's existing raw-authority policy also
refuses empty delimiters. A host check of the lab's parsing technique
showed that empty `@` and `:@` are normalized away, despite the
original authority containing the delimiter. The pinned Gecko filter
supplies its channel's final URL to the extension. The host check
establishes a gap in the current predicate, rather than a Gecko wire
delivery result. The proposed fixture must find where the original
authority remains observable and require zero destination requests for
both empty and nonempty forms, without relaxing the rule.
[Measured lab predicate](../../../.scratch/p063-implementation/gecko-tls-active-stream-loss/passed-evidence/background.js#L181) ·
[Pinned proxy-filter input](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/ProxyChannelFilter.sys.mjs#L319) ·
[Production authority policy](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java#L19) ·
[Host normalization receipt](../../../.scratch/p063-implementation/gecko-archive-mht/verified-roundtrip/userinfo-normalization-host.txt)

#### Exact GeckoView URL authority trace

The tested GeckoView AAR embeds Mercurial revision
`8eb25af4acf031ab1e06abf1a912275083c820ed`. Mozilla's public mapping
identifies Git commit `fdd757a2e09c9471cddf383e64e631e4ce178499`.
The retained proxy-filter module byte-matches the packaged extension
engine. The normalization trace below uses source from that exact Git
commit.
[Packaged revision and module hashes](../../../.scratch/p063-implementation/gecko-raw-authority/packaged-revision-receipt.txt) ·
[Mozilla revision mapping](https://lando.moz.tools/api/hg2git/firefox/8eb25af4acf031ab1e06abf1a912275083c820ed) ·
[Exact source receipts](../../../.scratch/p063-implementation/gecko-raw-authority/exact-source-receipt.txt)

The pinned URI dispatcher uses the standard URL parser for HTTPS and
WSS. Its authority parser finds the delimiter and reports missing or
zero-length user and password segments for the empty spellings. When
the standard URL code writes the normalized authority, it emits the
`@` only if either segment has a positive length. The extension's proxy
filter receives `channel.finalURL`, which is the parsed channel's
serialized URI. A guard on the raw string at that hook cannot recover
an empty delimiter that the engine has already removed.
[URI dispatch](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/netwerk/base/nsNetUtil.cpp#L1911-L1918) ·
[Authority parsing](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/netwerk/base/nsURLParsers.cpp#L449-L501) ·
[Normalized authority](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/netwerk/base/nsStandardURL.cpp#L683-L706) ·
[Channel URL serialization](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/toolkit/components/extensions/webrequest/ChannelWrapper.cpp#L1042-L1054)

For HTTP redirects, the raw Location value exists on the redirecting
response before the HTTP channel creates a URI. The packaged WebRequest
module exposes response headers to a blocking onHeadersReceived hook.
A candidate form-redirect check can validate the original header there,
then require an independent zero-destination receipt. That response
hook does not precede a page's initial WebSocket URL. The pinned
WebSocket client parses the constructor input and stores the resulting
serialized URI before opening its channel. The first proposed renderer
gate must therefore show refusal before the original delimiter is lost,
or direct provider refusal, for the initial WebSocket cases. This trace
establishes where the tested proxy callback loses the distinction. It
supplies no browser wire result or proof of coverage for raw frontend
inputs, service workers or independent native paths.
[Raw Location to URI](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/netwerk/protocol/http/nsHttpChannel.cpp#L6911-L6938) ·
[Packaged response hook](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/WebRequest.sys.mjs#L1223) ·
[Initial WebSocket parse](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/websocket/WebSocket.cpp#L2144-L2159) ·
[Stored WebSocket URL](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/websocket/WebSocket.cpp#L2233-L2238) ·
[Exact trace locations](../../../.scratch/p063-implementation/gecko-raw-authority/trace-locations.txt)

#### Ordinary unsigned release after viewer and lifecycle changes

The preceding ordinary APK's source hashes no longer matched the viewer
layouts, the Nym lifecycle and resolver, or the shared redirect code.
A fresh offline `:app:assembleRelease :app:lintRelease` with the existing
pinned optional ARM64 Nym inputs completed successfully. The 1,401
recorded source file hashes matched again after assembly. Release lint
reported 0 errors and 1,216 warnings. The ordinary unsigned,
non-debuggable APK is 141,780,511 bytes, with SHA-256
`185885e71d9a5ab7016c54d090f0fd416dbcdf621f753692e48509598396aac7`.

The decoded manifest matches the previous ordinary release, including
the app package, API 30 minimum, API 36 target and non-exported Nym
viewer and worker. The worker runs in the private `:nym_worker`
process. The verifier checked the compiled network policy against the
source, including the five approved exact revocation hosts, and checked
for acceptance, DNS/VPN, Nym logging and GeckoView fixture markers in
the manifest, archive entries and DEX as applicable. All four ordinary
ABIs remain present. The Nym JNI is ARM64-only and byte-matches the
disposable acceptance release (SHA-256
`9b2a16fb41a2a901fff12864bf3b14d5ad4d9d6a695aff02ea5d29ec5dc55b92`).
Its ELF load segments and the APK pass the static 16 KiB alignment
checks.

The packaged DEX initializes all three release capability sets and the
production requester list without entries. Nym remains unavailable in
the ordinary app. This host build supplied packaging evidence only.
The exact non-debuggable ARM64 runtime, renderer traffic and refusal,
cross-process logging and idle-data evidence are still tracked under
B-13.
[Build and lint](../../../.scratch/p063-implementation/ordinary-release-after-lifecycle/build.log) ·
[Source hashes](../../../.scratch/p063-implementation/ordinary-release-after-lifecycle/source-sha256.txt) ·
[APK inspection](../../../.scratch/p063-implementation/ordinary-release-after-lifecycle/packaging.txt) ·
[Capability DEX](../../../.scratch/p063-implementation/ordinary-release-after-lifecycle/NymReleaseAdmission.dex-init.txt) ·
[Requester DEX](../../../.scratch/p063-implementation/ordinary-release-after-lifecycle/NymRequesterPolicy.dex-init.txt)

#### Refuse local DNS aliases carried in the same resolver reply

The previous resolver applied the public-hostname policy before each DNS
POST. A CNAME without an address had to pass that policy before a
follow-up POST. When the authenticated reply included an address for the
CNAME target, the wire parser returned the address without reaching the
new-query check. The existing managed broker fixture reproduced the
difference. A synthetic local alias alone closed the resolver socket.
The same alias followed by an ordinary unicast AAAA record in the same
reply caused a second SOCKS connection attempt.

The wire parser now checks every CNAME target with the existing Nym
hostname policy before accepting addresses or returning a follow-up
name. Both forms of the test fixture closed the resolver socket without
another DNS query or SOCKS connection after the change. The existing
public-alias, expiry, and mixed-address checks passed. The full JVM
suite passed all 1,376 tests. Debug assembly, test APK assembly and
debug lint completed, with 0 lint errors and 1,216 warnings. DEX
inspection verified the alias policy check and refusal in the debug APK
and confined the fixture to the test APK. The preceding unsigned
release and disposable Nokia APKs predate this Java change.
[B-1](../../SPEC.md#b-1-routing-choice) ·
[Wire check](../../../app/src/main/java/crypto/crab/app/purl/nym/NymDnsMessage.java#L69) ·
[Broker fixture](../../../app/src/probeFixtures/java/crypto/crab/app/purl/nym/NymDohResolverTest.java#L63) ·
[Before result](../../../.scratch/p063-implementation/doh-alias-admission/before-result.xml) ·
[After result](../../../.scratch/p063-implementation/doh-alias-admission/after-doh-result.xml) ·
[APK check](../../../.scratch/p063-implementation/doh-alias-admission/packaging-receipt.txt) ·
[Build log](../../../.scratch/p063-implementation/doh-alias-admission/after.log)

#### Refreshed ARM64 idle-data and logging APKs

Both disposable release pairs now include the DNS alias fix. The two
offline builds completed and their recorded source hashes matched.
The workstation decoded the compiled alias-target check and refusal in
each app APK. Both packages retained their exact existing permission
sets, common app/companion test signer, private Nym worker, approved
network policy and non-debuggable app configuration. Both app APKs
passed the 16 KiB ZIP alignment check. Their packaged ARM64 Nym
library byte-matched the earlier disposable Nokia build.

The idle-data app has no scoped logging marker. The logging app has the
existing startup marker, and removing its two source lines makes the
worker source byte-identical to the production worker source. Each
runner's workstation-only mode confirmed the two APK hashes, permissions
and temporary requester profile validity. If the profile expires
before the approved measurement, rebuild the disposable pair and
repeat these checks. No device commands ran and this preparation
supplies no idle-data or runtime logging result.
[Pair inspection](../../../.scratch/p063-implementation/android-release-idle-alias-fix/paired-packaging-receipt.txt) ·
[APK hashes](../../../.scratch/p063-implementation/android-release-idle-alias-fix/paired-apk-sha256.txt) ·
[Idle-data permissions and package receipt](../../../.scratch/p063-implementation/android-release-idle-alias-fix/apk-receipt.json) ·
[Scoped logging permissions and package receipt](../../../.scratch/p063-implementation/android-release-public-logging-alias-fix/apk-receipt.json) ·
[Idle-data build](../../../.scratch/p063-implementation/android-release-idle-alias-fix/build.log) ·
[Logging build](../../../.scratch/p063-implementation/android-release-public-logging-alias-fix/build.log)

#### Android DNS alias regression

The retained ordinary debug app and same-build instrumentation APK
passed all six exact `NymDohResolverTest` cases on a read-only Android
11/API30 x86_64 workstation emulator. The run verified the source
and APK hashes before installing and recorded the same APK hashes at
test dispatch. Each case reported a passing Android instrumentation
status, including the two local alias shapes, positive named TLS,
wrong resolver certificate, failed or mixed address family, HTTP 503
without DNS replay, and incomplete response deadline. The emulator
stopped normally. The isolated ADB server disabled USB and mDNS
discovery and verified the only attached target was its emulator.
These are controlled loopback DNS, TLS and broker results. They do
not supply live mixnet or Nokia release evidence.
[Android run](../../../.scratch/p063-implementation/doh-alias-admission/android-run.log) ·
[Instrumentation results](../../../.scratch/local-test-vm8OW1Sd/device-tests.log) ·
[Android configuration](../../../.scratch/local-test-vm8OW1Sd/alias-cell.txt) ·
[APK hashes](../../../.scratch/local-test-vm8OW1Sd/apk-sha256.txt)

#### Ordinary unsigned release with the DNS alias fix

The offline ordinary build passed release assembly and lint (0 errors
and 1,216 warnings). Its recorded source hashes matched after assembly.
The unsigned, non-debuggable APK is 141,780,511 bytes with SHA-256
`24a6526db09b9d8a22652dbdb10d9665134afec46bebb8b898d890e9324c6c46`.
APK inspection verified the compiled CNAME target check and refusal,
ordinary manifest and ABI coverage, private worker, compiled network
security policy and checked diagnostic exclusions. The ARM64 Nym
library is byte-identical to that in the refreshed disposable pair
and passed the static 16 KiB alignment checks. The normal app still
has empty requester and release capability sets. The missing B-1 and
B-13 runtime evidence continues to gate enablement.
[Build and lint](../../../.scratch/p063-implementation/ordinary-release-alias-fix/build.log) ·
[APK inspection](../../../.scratch/p063-implementation/ordinary-release-alias-fix/packaging.txt) ·
[Source hashes](../../../.scratch/p063-implementation/ordinary-release-alias-fix/source-sha256.txt) ·
[Compiled alias check](../../../.scratch/p063-implementation/ordinary-release-alias-fix/packaged-alias-parser.txt)

#### Shared Tor viewer layout fix in ordinary sources

The retained ordinary Android 11/API30 x86_64 debug APK reproduced the
previous controlled Tor pending-lease stall. The test started but did
not finish within 35 seconds. The emulator captured 3,190 repeated
`requestLayout` warnings for `tor_connection_message` before cleanup.

The earlier passing trial's state-transition guard is now in the
ordinary viewer presenter. The stage layout callback can still update
the scene on each pass. The route-message drawable, colors and padding
are reapplied only when that view first receives decoration or moves
into or out of the blocked state. Existing assets, padding values and
scene-dependent heading, footnote and mascot logic are reused. The
current and baseline debug APKs have byte-identical manifests and all
1,483 packaged resource entries. The decoded Tor pending-lease test
method also matches between the two test APKs.

The corrected ordinary APK passed all eight Direct and controlled Tor
shared-viewer cases on the same Android 11 emulator. Both the original
Tor pending-lease case and the Tor HTTP-error/recreation case passed.
The full run recorded two layout warnings for the route message view.
The read-only emulator and its isolated ADB server stopped. Debug and
test APK assembly passed, as did 47 focused JVM tests. Debug lint
reported 0 errors and 1,216 warnings. The previously built unsigned
release and disposable Nokia APKs predate this presenter change. No
live Tor, live Nym or approval of revised UI is established by this run.
[Production guard](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L792) ·
[Baseline timeout and warning count](../../../.scratch/local-test-Ge0jO1iV/layout-receipt.txt) ·
[Passing Android instrumentation](../../../.scratch/local-test-9Cq8HlQp/device-tests.log) ·
[Passing run warning count](../../../.scratch/local-test-9Cq8HlQp/layout-receipt.txt) ·
[Resource comparison](../../../.scratch/p063-implementation/tor-status-production/packaging-comparison.txt) ·
[Identical Tor method disassembly](../../../.scratch/p063-implementation/tor-status-production/tor-method-comparison.txt) ·
[Build and lint](../../../.scratch/p063-implementation/tor-status-production/build.log)

#### Route conflict and fixed-entry regression checks

The production coordinator's JVM fixture now tests Nym followed by
I2P and I2P followed by Nym while reusing the same numeric broker
endpoint. The second private owner cannot reserve or adopt the
first owner's preparation. Direct and Tor fail with BUSY while that
private lease is current. Proved renderer destruction and proxy
clear alone still do not admit the other private owner. Only the
previous worker's retirement and release of its exact reservation
allow a fresh reservation, a separate proxy application and a lease
for the other policy. The original cohort remains stale. The existing
controlled backend supplies the retirement observations. All 42
coordinator and runtime JVM tests passed.

The ordinary debug app passed all six Nym entry tests on the read-only
API30 x86_64 emulator. They include wrong-network onion and eepsite
refusals, exact fixed-route launch in both skins, recreation and
preserved ordinary Browser and About dispatch. The first I2P pass
found one stale test assertion. It expected the warning glyph in the
text label after a naming refusal. The production presenter strips
that prefix and draws the icon separately. The test assertions now
expect the existing plain status and retain the existing combined
status case for Clear at large text.

The same ordinary app APK with the corrected same-signed test
companion passed all six selected I2P checks on API30 x86_64. The
previously interrupted case reached its final assertions. An I2P
visit with the saved Tor preference enabled and an unmapped address
showed the refusal without changing the preference, creating I2P
preparation or starting the actual native Tor service. This group
covers real Android entry and local refusal. It does not exercise
simultaneous live Nym and I2P engines or live destination traffic.
[B-1](../../SPEC.md#b-1-routing-choice) ·
[B-2](../../SPEC.md#b-2-no-direct-fallback-from-tor) ·
[Coordinator test](../../../app/src/test/java/crypto/crab/app/purl/ui/web/NativeRouteCoordinatorTest.java#L497) ·
[Coordinator XML](../../../.scratch/p063-implementation/route-exclusion/TEST-crypto.crab.app.purl.ui.web.NativeRouteCoordinatorTest.xml) ·
[Passing Nym Android results](../../../.scratch/local-test-wc002tlm/device-tests.log) ·
[Original I2P assertion](../../../.scratch/local-test-wc002tlm/i2p-entry-tests.log) ·
[Corrected I2P results](../../../.scratch/local-test-VgGpiZ5x/i2p-entry-tests.log) ·
[Corrected test and original app hashes](../../../.scratch/p063-implementation/route-exclusion/recheck-apk-sha256.txt)

#### Pinned GeckoView native form action trace

The previous trace followed the exact GeckoView 157 AAR hooks and its
HTTPS and WSS URI parser. The corresponding Mozilla Git revision also
shows where a native form loses access to the original action string.
After it collects the form entry list, Gecko selects the submitter's
`formaction` when present, otherwise the form's `action`. The nonempty
attribute getters call `GetURIAttr`, which parses the selected DOM
attribute against its base URL and serializes the resulting URI with
`GetSpec`. The helper reaches the same standard HTTPS URI parser in
the previous trace. For an empty credential delimiter, that parsed
URI can no longer distinguish the original spelling.
[Form action selection](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L1437-L1535) ·
[Submitter attribute getter](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/nsGenericHTMLElement.cpp#L3187-L3207) ·
[Attribute parsing and serialization](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/base/Element.cpp#L4407-L4470) ·
[URI helper](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/base/nsContentUtils.cpp#L4927-L4935)

The form submission carries the parsed action into the docshell load
state. The AAR's Android load delegate serializes the URI's
`displaySpec` when it sends an app callback. The AAR's proxy and
WebRequest hooks use the channel's serialized `finalURL`. These
values are downstream of the form action getters. Moving a raw syntax
check between these callbacks does not recover the empty delimiter.
[Form load state](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L867-L879) ·
[Submission dispatch](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L909-L915) ·
[Packaged Android delegate](../../../.scratch/p063-implementation/gecko-raw-authority/forms/LoadURIDelegate.sys.mjs#L28) ·
[Packaged WebRequest URL](../../../.scratch/p063-implementation/gecko-tls-hook-loss/engine-source/WebRequest.sys.mjs#L772)

An early submit event check also has an ordering problem. Gecko
dispatches its early chrome-only form event before the page's regular
submit event. It then dispatches the noncancelable `formdata` event
while it assembles the entry list, before `GetFromForm` selects the
action. A page handler can therefore change the raw target after the
earlier check. The direct DOM `submit()` method enters `DoSubmit`
directly. The later chrome-only notification in `SubmitSubmission`
already holds a parsed action URI.
[Early notification and submit event](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L282-L333) ·
[Entry list before action selection](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L750-L784) ·
[Formdata dispatch](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L1088-L1098) ·
[Action selection](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormSubmission.cpp#L817-L831) ·
[Late notification](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L797-L840)

Run the raw-URL check against the retained stock GeckoView lab before
spending time pairing it with the Nym broker. Keep working POST and WSS
controls and independent destination receipts. For form refusal, exercise
the form's action, the submitter override, direct DOM submission and a
`formdata` change made after Submit. For WSS, exercise the initial
constructor input. Include both empty delimiter forms. If the stock
engine delivers one of those requests, the existing downstream hooks
are insufficient for B-1. A candidate early check must bind the final
raw value to the same request and still pass the broker composition
and the remaining renderer qualification. This is a source-order
finding. No new form or WebSocket traffic was sent.
[B-1](../../SPEC.md#b-1-routing-choice) ·
[Exact trace input hashes](../../../.scratch/p063-implementation/gecko-raw-authority/forms/inputs-sha256.txt)

#### Stock GeckoView empty-authority test prepared

The separate lab branch of the previous fixture now contains one
targeted method. It sends unique synthetic URLs for both empty
credential spellings through the form action, submitter override,
direct DOM submit and `formdata` mutation, plus the initial WebSocket
constructor. Each form path has a clean positive control. WebSocket
and ordinary POST controls also run at the end. The receiving TLS
fixture records the request independently of the proxy callback.
The form case checks for accidental use of its fallback action.
The lab's existing proxy decision script is unchanged.

Both disposable release APKs built offline. The APK check found a
non-debuggable lab app and a same-signed instrumentation companion,
with the new method in the companion alone. The lab's `omni.ja`
byte-matches the pinned GeckoView 157 AAR, and its compiled extension
script matches the earlier passing lab. The workstation parser accepts
only the exact set of 17 observations, rejects missing cases,
duplicates and failed positive controls, and distinguishes actual
delivery, a synchronous WebSocket constructor error, and no receipt
within the observation window. Those parser checks used mock data.

The isolated workstation emulator run awaits approval. No emulator
or phone was used here. A positive delivery for any empty marker
would rule out the retained downstream hook for that path under B-1.
An observation window without a request and without a demonstrated
refusal is inconclusive. A working early check would still need
composition with pURL's existing Nym broker and the rest of B-13.
[Prepared instrumentation](../../../.scratch/p063-implementation/gecko-empty-authority/androidTest/crypto/crab/purl/lab/GeckoFeasibilityTest.java#L26) ·
[Build result](../../../.scratch/p063-implementation/gecko-empty-authority/build.log) ·
[Package receipts](../../../.scratch/p063-implementation/gecko-empty-authority/packaging-receipt.txt) ·
[APK hashes](../../../.scratch/p063-implementation/gecko-empty-authority/apk-sha256.txt)

#### Current unsigned release with the shared viewer fix

The ordinary unsigned release APK was rebuilt against the current
production sources. The preceding release fingerprint differed only
in `ViewerPresentation.java`. The rebuilt release passed lint with
0 errors and 1,216 warnings. All recorded source hashes matched
after assembly. Its SHA-256 is
`e55e9b9c7e2088c72ed0e21114bd3faff6f0356f6aa1bf35419f9c0dd5c0c002`.

The packaged DEX contains both the shared route-message decoration
guard and the CNAME target refusal. The release retains its manifest,
API bounds, all four app ABIs, private ARM64 Nym worker, five approved
revocation hosts, static 16 KiB alignment and checked diagnostic
exclusions. Its packaged ARM64 Nym JNI matches the disposable
acceptance build. The compiled requester list and all three release
capability sets are empty. This result verifies the ordinary build
and packages. B-1 renderer and B-13 runtime admission remain open.
[Build log](../../../.scratch/p063-implementation/ordinary-release-status-fix/build.log) ·
[Source fingerprint](../../../.scratch/p063-implementation/ordinary-release-status-fix/source-sha256.txt) ·
[APK inspection](../../../.scratch/p063-implementation/ordinary-release-status-fix/packaging.txt) ·
[Compiled decoration guard](../../../.scratch/p063-implementation/ordinary-release-status-fix/packaged-route-message-decoration.txt)

#### Stock GeckoView delivered all ten empty-authority requests

The owner approved the isolated test. The read-only Android 11/API30
x86_64 guest installed the non-debuggable lab and same-signed companion
whose hashes matched the prepared pair. The exact instrumentation
method completed all 17 cases in 6.79 seconds. The independent TLS
fixture recorded one proxied request for each of the seven clean
controls and each of the ten empty-credential cases. Both `@` and
`:@` were delivered through form action, submitter override, direct
DOM submission, `formdata` mutation and initial WSS. The POSTs kept the
expected form body, none used the fallback action, and the two WSS
connections opened. The extension reported an allow decision for all
ten empty-credential cases. The emulator stopped normally.

The instrumentation passed as a measurement. The tested GeckoView
157 engine with its downstream filter failed the B-1 refusal
requirement for every tested empty marker. The observed delivery
matches the pinned source trace that the original delimiters can
be lost before the extension sees the URL. The pURL broker only
receives the host and port and cannot add the missing refusal.
The earlier proposal to pair this exact hook with the Nym broker
is therefore superseded for renderer qualification. A new candidate
must show a route-scoped check of the original URL before the
browser discards it, or demonstrate independent provider refusal.
Repeat the same positive and negative controls before investing
in broker composition. This test used synthetic traffic on the
workstation only.
[Exact test](../../../.scratch/p063-implementation/gecko-empty-authority/androidTest/crypto/crab/purl/lab/GeckoFeasibilityTest.java#L28) ·
[Destination receipts](../../../.scratch/local-test-5ndYjQfq/fixture-receipts.log) ·
[Parsed observations](../../../.scratch/p063-implementation/gecko-empty-authority/observed-results.txt) ·
[Instrumentation result](../../../.scratch/local-test-5ndYjQfq/device-tests.log) ·
[Runtime APK hashes](../../../.scratch/local-test-5ndYjQfq/apk-sha256.txt) ·
[B-1](../../SPEC.md#b-1-routing-choice)

#### Candidate Nym-only browser policy after the stock GeckoView result

The pinned GeckoView public `contextId` is a storage partition ID. Its
Java key is initialization-only. The packaged navigation module sets a
privileged browser attribute, the native frame loader copies it into
origin attributes, and its ordinary child-frame path inherits the
parent's attributes. That supplies an engine-owned context to investigate
for a route-scoped policy. Setting the ID alone grants no URL refusal,
and its use for cookies and localStorage is a separate compatibility
concern. Windowless workers, opening a new browsing context and
restored documents need explicit ownership tests before relying on it.
[Session setting](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/mobile/android/geckoview/src/main/java/org/mozilla/geckoview/GeckoSessionSettings.java#L81-L99) ·
[Initialization-only key](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/mobile/android/geckoview/src/main/java/org/mozilla/geckoview/GeckoSessionSettings.java#L349-L356) ·
[Packaged navigation module](../../../.scratch/p063-implementation/gecko-raw-authority/forms/GeckoViewNavigation.sys.mjs#L89) ·
[Native context ID](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/base/nsFrameLoader.cpp#L3567-L3591) ·
[Child frame inheritance](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/base/nsFrameLoader.cpp#L3796-L3844)

There are native enforcement points for the tested cases. The form
path can check the effective raw action after `formdata`, at selection
of the form versus submitter attribute, before either URI getter.
`WebSocketImpl::Init` has both the initiating principal and the
original constructor argument before `ParseURL`. The window-backed
and windowless worker adapters both pass a principal into that
function. These are candidate locations. They supply no verified
policy or worker-scope inheritance outcome.
[Form action source](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/html/HTMLFormElement.cpp#L1455-L1493) ·
[WSS before parsing](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/websocket/WebSocket.cpp#L1682-L1700) ·
[Worker paths](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/websocket/WebSocket.cpp#L1153-L1181)

Fixing only those two call sites would leave other B-1 paths unproved.
In the same revision, Fetch uses the document or worker base URL,
parses the input, then checks the parsed URI's user/password value.
XHR also parses its input before applying the separate username and
password arguments. These are code-order findings, with no new
Fetch or XHR wire measurements. A renderer candidate must also account
for page navigation, frames, subresources and raw redirect values
before enablement. The generic URL normalizer takes a string and
encoding, so a rejection there alone would not express a per-session
policy. The experiment should compare the same marked and unmarked
session in one build and fail closed on a missing active lease;
a storage identifier must never substitute for the original lease.
[Fetch URL checks](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/fetch/Request.cpp#L75-L111) ·
[XHR URL processing](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/dom/xhr/XMLHttpRequestMainThread.cpp#L1592-L1636) ·
[URL normalizer signature](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/netwerk/base/nsStandardURL.cpp#L528) ·
[B-1](../../SPEC.md#b-1-routing-choice)

The recommended next experiment is an isolated native GeckoView
proof, with no ordinary pURL renderer replacement. Use the pinned
revision and existing TLS fixtures. Repeat the original 17 cases
with policy enabled, include nonempty credentials and harmless
`@` bytes outside the authority, and repeat clean controls for an
unmarked session. If that passes, extend the method to Fetch/XHR
and worker and frame scopes before a production proposal. A Gecko
C++ change requires a full native Mozilla build. The lab's ordinary
Gradle assembly consumes the packaged AAR, and Mozilla's fast
artifact mode reuses compiled native code. This is a new build and
maintenance scope. The source investigation changed no production
code, installed no APK and made no native build or runtime claim.
[Mozilla Android native build guide](https://firefox-source-docs.mozilla.org/mobile/android/index.html) ·
[Mozilla artifact build restrictions](https://firefox-source-docs.mozilla.org/contributing/build/artifact_builds.html) ·
[Lab Gradle dependency](../../../viewerLab/build.gradle#L27) ·
[Exact source hashes](../../../.scratch/p063-implementation/gecko-raw-authority/session-scope/inputs-sha256.txt)

#### Pinned native GeckoView build prerequisites checked

The Mozilla revision used by the lab selects Android NDK r29,
SDK platform 37.1, Build Tools 37.0.0 and JDK 17.0.18+8 in its
Android bootstrap. The checked workstation SDK already has r29
(29.0.14206865) and platform 37.1. It has no Build Tools 37.0.0
installation. The checked system and Gradle JDK locations did
not contain the pinned JDK 17 installation. The existing
P-063 Rust 1.100.0 toolchain exceeds Mozilla's stated Rust
1.90.0 minimum, but has Android standard libraries for ARM64
only. Mozilla's x86_64 Android config selects
`x86_64-linux-android`. The x86_64 Rust standard library and
the remaining Mozilla build toolchain still need provisioning or
verification before an emulator build. No compiler compatibility
or successful build follows from this inventory.
[Mozilla Android bootstrap pins](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/python/mozboot/mozboot/android.py#L30-L56) ·
[SDK requirements](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/build/moz.configure/android-sdk.configure#L152-L160) ·
[Rust minimum](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/python/mozboot/mozboot/util.py#L18) ·
[x86_64 release config](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/mobile/android/config/mozconfigs/android-x86_64/release)

If the lab is approved, keep the source, object directory and
downloaded toolchain under the current worktree's scratch path.
Mozilla's pinned no-system-changes bootstrap branch skips the
system package installation. Its standalone JDK-only helper can
still write the user's default Gradle properties. Use explicit
local JDK and Gradle configuration for the experiment. Provision
the exact SDK packages in a lab-local SDK directory and reuse the
existing emulator support for the one x86_64 cell. The current
ordinary pURL Gradle and Android inputs are already qualified to
build the current unsigned APK.
[Bootstrap system-package boundary](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/python/mozboot/mozboot/bootstrap.py#L474-L487) ·
[Default Gradle property path](https://github.com/mozilla-firefox/firefox/blob/fdd757a2e09c9471cddf383e64e631e4ce178499/python/mozboot/mozboot/android.py#L912-L939) ·
[Exact source hashes](../../../.scratch/p063-implementation/gecko-raw-authority/build-prerequisites/inputs-sha256.txt) ·
[Host inventory](../../../.scratch/p063-implementation/gecko-raw-authority/build-prerequisites/host-inventory.txt)

This preflight downloaded small public configuration files and read the
local tool inventory. It did not fetch the full source tree, provision
tools, change workstation settings or run an emulator.

#### Approved source-built GeckoView lab

The disposable lab uses Mozilla Git revision
`fdd757a2e09c9471cddf383e64e631e4ce178499` and the existing API 30
x86_64 workstation emulator. The source, object directory and additional
toolchain are under the same worktree's scratch directory. Mozilla
configure selected JDK 17.0.18+8, Android SDK 37.1, Build Tools 37.0.0,
Command-line Tools 21.0, NDK r29 and the x86_64 Android Rust target.
Gradle generated the GeckoView JNI and Android SDK bindings. Separately,
the disposable app and instrumentation compiled against the pinned stock
GeckoView API. That check established Java compatibility only.

The native lab adds a URL-authority refusal for form submissions and
secure WebSockets in one marked session before the parser normalizes the
authority. The measurement compares marked and unmarked sessions in
one build and checks both browser refusal and the local TLS destination's
receipts. The receipt checker passed synthetic checks for missing refusal
markers, unexpected delivery and incomplete output. The native build and
emulator measurement are recorded below. P-063's ordinary Nym admission
still requires the broader B-1 and B-13 qualification.
[Build configuration](../../../.scratch/p063-implementation/gecko-native-authority/mozconfig) ·
[Native build log](../../../.scratch/p063-implementation/gecko-native-authority/build.log) ·
[Lab Java compile log](../../../.scratch/p063-implementation/gecko-native-authority/lab/syntax-build.log) ·
[Receipt checker](../../../.scratch/p063-implementation/gecko-native-authority/lab/check-observations.py) ·
[B-1](../../SPEC.md#b-1-routing-choice) ·
[B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

The native build completed in 1 h 12 m and the approved workstation
emulator run measured the full matrix on 2026-11-21: 41 cases, 15
refusals with no wire receipt and 26 positive wire receipts, with
instrumentation `OK (1 test)`. All twelve marked-session form refusals
(`action`/`submitter`/`direct`/`formdata` × `@`, `:@`,
`fixture:synthetic@`) observed two native parser refusals each, and the
three marked secure-WebSocket refusals observed one each. Every
unmarked-session case delivered exactly one proxied receipt with no
native refusal, and in the marked session every clean control, both
`@`-in-path controls and both post-refusal `clean-after` controls also
delivered. The runner asserted SDK 30, x86_64 and the pre-built APK
hashes before the run; the disposable APK's `libxul.so` is
byte-identical to the packaged custom AAR
(SHA-256 `7cc10357626644455916da54ac84c6363e2052547f33f7352f8fef0e4e0ac2fb`),
with APK hashes `849282ebcbc1c6d41b9b9bd28c613abd329af5026adee07b36f3bd8e5171c039`
(app) and `f098a82cf0f5a244e58aa549d7eef1cbbcc99106528c79b6fd4901546143b2f8`
(androidTest). `rg` was absent from the packaging shell path, so the
same-signer companion check was re-verified manually: both APKs carry
V2 signer digest
`ff5ff9d3d2d8e6fd8f731ae9a76a57f8b63567cfe0381b47d5ace146c6ded016`.
The run stayed inside its resource scope (peak 5.39 GiB under the 6 GiB
cap, no OOM). This is one API 30 x86_64 workstation emulator cell with
synthetic loopback TLS fixtures and the two instrumented entry points
only; it establishes no Fetch/XHR/worker/frame coverage, no other ABI,
WebView provider or device, and no production or B-1/B-13 admission.
[Observation matrix](../../../.scratch/p063-implementation/gecko-native-authority/lab/emulator-result/observation-matrix.txt) ·
[Instrumentation result](../../../.scratch/p063-implementation/gecko-native-authority/lab/emulator-result/instrumentation-result.log) ·
[Destination receipts](../../../.scratch/p063-implementation/gecko-native-authority/lab/emulator-result/destination-receipts.log) ·
[Run APK hashes](../../../.scratch/p063-implementation/gecko-native-authority/lab/emulator-result/run-apk-sha256.txt) ·
[Packaged APK hashes](../../../.scratch/p063-implementation/gecko-native-authority/lab/apk-sha256.txt) ·
[Packaging receipt](../../../.scratch/p063-implementation/gecko-native-authority/lab/packaging-receipt.txt) ·
[Runner summary](../../../.scratch/p063-implementation/gecko-native-authority/lab/emulator-result/runner-summary.txt)

#### Continue with pURL's Android WebView

P-050 had already selected Android System WebView for screen capture
protection and ruled out a custom provider for that work. On
2026-11-21 the owner reaffirmed that pURL will use Android System
WebView for Nym.
[Earlier P-050 decision](P-050-screen-capture-protection.md#reassessment-on-current-main--2026-11-01)

The earlier disposable GeckoView build and emulator measurement are
retained as historical evidence. End work on that approach. A pURL-owned
browser patch would require carrying the patch forward, rebuilding
the Android libraries, validating the release and shipping browser
security updates. The earlier lab proposal did not spell out that
maintenance obligation.

Carry forward P-061's reviewed Nokia evidence for embedded SDK
delivery through native WebView and intercepted OkHttp, and for
original worker retirement and explicit recovery. P-063 already
integrates the Nym worker, authenticated Quad9 resolution and the
HTTP adapter with pURL's Android WebView. The disposable release
passed Start, Load and Stop with a real Wi-Fi interruption and
fresh Load. Treat the remaining issues as release qualification
for this integration. The exact WebView provider results keep
native forms and script network traffic gated. A release with
those features deferred needs an explicit product decision on
B-3 and B-13. Retain the existing B-1 destination policy.
[P-061 delivery and recovery](../../verification/P-061-slice5.md#background-and-request-timing) ·
[P-061 final review](../../verification/P-061-slice5.md#final-independent-review) ·
[P-063 Wi-Fi recovery](#corrected-nokia-wi-fi-recovery-passed) ·
[Android WebView results](#renderer-decision-after-the-mht-fixture) ·
[B-3](../../SPEC.md#b-3-viewer-controls) ·
[B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

One release option for the existing viewer is public HTTPS via the
pURL HTTP adapter, with scripts off and native network loads blocked.
`NymVisitActivity` already gates native forms and script traffic separately.
`WebActivity` blocks WebView network loads when both capabilities are absent
and uses the adapter for admitted requests. This option would defer
script-enabled pages, WebSockets and native form submission under Nym.
Keep the existing B-1 restrictions, explicit Start and Load, current
worker and renderer lease, Quad9 disclosure, no fallback, and the required
release and retirement evidence. The other routes keep their existing
behavior. This is a proposal for owner approval under B-3 and B-13.
[Capability gates](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java#L211) ·
[WebView network block](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L2124) ·
[Integrated adapter proof](#corrected-nokia-wi-fi-recovery-passed)

##### Current Android WebView adapter check

The first API 30 x86_64 run stopped before Start. The old disposable
profile supplied a test requester but still used the ordinary release
gate, so Start remained disabled. The corrected fixture permits only
the existing disposable package on API 30 x86_64. Its native form
and script network capability sets remain empty, matching the
ordinary source. The controller, worker, adapter and WebView are
the current pURL sources. The fixture uses the prior local SOCKS
peer and test resolver profile.

The corrected run passed one instrumentation method in 3.224 seconds.
It verified zero DNS or page requests before Load, a rendered HTTPS
page and cross-host stylesheet after Load, and A and AAAA receipts
for both names. WebView reported scripts disabled and its own
network loads blocked. Stop retired the original worker, disabled
Load and left the request receipt unchanged. The emulator stopped.
This verifies the current adapter on the controlled fixture.
P-061's reviewed transport proof and P-063's prior Nokia public
page and recovery results remain the live network evidence.
[Initial refusal](../../../.scratch/p063-implementation/android-webview-current/initial-run/connected-results.xml) ·
[Passing instrumentation](../../../.scratch/p063-implementation/android-webview-current/connected-results.xml) ·
[Fixture admission](../../../.scratch/p063-implementation/android-webview-current/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java) ·
[Tested APK hashes](../../../.scratch/p063-implementation/android-webview-current/tested-apk-sha256.txt) ·
[Fixture APK inspection](../../../.scratch/p063-implementation/android-webview-current/diagnostic-apk-contents.txt)

The ordinary debug app and instrumentation APKs were rebuilt from a
clean output directory, and debug lint completed. APK inspection
verified the ordinary package IDs, the manifest-selected five
certificate revocation hosts and exclusion of the controlled fixture.
The retained ordinary release fingerprint still matches the current
production sources.
[Clean build and lint](../../../.scratch/p063-implementation/android-webview-current/ordinary-build.log) ·
[Ordinary APK inspection](../../../.scratch/p063-implementation/android-webview-current/ordinary-apk-contents.txt)

##### Supported WebView API check

On 2026-11-21 the app pinned AndroidX WebKit 1.17.1. The linked
release notes list 1.18.0 stable and 1.19.0-alpha02. Their published
changes supply no URL-admission hook for native POST and secure
WebSocket traffic. Android's navigation override skips POST. The
resource interception callback sees the first URL of a browser
redirect chain, and Chromium's URL loader explicitly skips that
callback for redirected requests. AndroidX navigation listeners
observe main-frame events and return no admission decision.
[App dependency](../../../gradle/libs.versions.toml#L17) ·
[AndroidX releases](https://developer.android.com/jetpack/androidx/releases/webkit) ·
[Navigation override](https://developer.android.com/reference/android/webkit/WebViewClient#shouldOverrideUrlLoading(android.webkit.WebView,android.webkit.WebResourceRequest)) ·
[Chromium redirect interception](https://chromium.googlesource.com/chromium/src/+/refs/heads/main/android_webview/browser/network_service/aw_proxying_url_loader_factory.cc#750) ·
[Navigation listener](https://developer.android.com/reference/androidx/webkit/NavigationListener)

The reviewed Chromium WebView source has a feature-gated WebSocket
block that consults the WebView or worker network-block setting. It
can refuse a connection wholesale. The implementation offers no
Java URL-admission callback and does not establish that a particular
installed provider enables the feature. A provider-specific refusal
measurement would need an independent working control and the exact
app and provider configuration. This source check does not qualify
native forms, WebSockets or script-enabled browsing.
[Chromium WebSocket handling](https://chromium.googlesource.com/chromium/src/+/master/android_webview/browser/aw_content_browser_client.cc#1335) ·
[B-1](../../SPEC.md#b-1-routing-choice)

A WebKit dependency upgrade alone has no documented basis for enabling
the outstanding native capabilities. Continue to require the B-1
admission evidence and the B-13 release checks. The proposed
adapter-only first release remains a separate owner decision.

##### Current release inputs for idle data and two-process logging

The two previous disposable ARM64 pairs' recorded source hashes each
differed from the current checkout at `ViewerPresentation.java`.
The current process and route sources still matched those receipts.
Both suites now have offline release APKs built from current
inputs in separate scratch directories. The existing test manifests,
scope, and frozen temporary requester profile were reused. The
profile expires on 2026-11-22 at 13:58:14 Europe/Prague.

Post-build inspection verified the exact app and instrumentation
hashes, both non-debuggable targets, package IDs, original
permissions, same signer within each pair, private Nym worker,
compiled network policy and 16 KiB ZIP alignment. The ARM64 Nym JNI
bytes in each pair match the current ordinary release. This is
artifact evidence. No device runner was executed. Actual idle data
and cross-process log privacy during a live Nym visit remain open.
[Idle-data build](../../../.scratch/p063-implementation/android-release-idle-webview-current/build.log) ·
[Idle-data APK receipt](../../../.scratch/p063-implementation/android-release-idle-webview-current/apk-receipt.json) ·
[Logging build](../../../.scratch/p063-implementation/android-release-public-logging-webview-current/build.log) ·
[Logging APK receipt](../../../.scratch/p063-implementation/android-release-public-logging-webview-current/apk-receipt.json)

##### Approved B-1 wording for Clean, Continue and Cancel

The owner chose a three-action confirmation in Visit and Cleaning.
**Clean** removes the embedded sign-in information and **Continue**
keeps the original link. Both choices prepare a fixed Nym viewer.
**Cancel** returns to the current screen. Visit and Cleaning currently
disable Nym for these links, so an otherwise eligible link must be
selectable to reach the confirmation.
[Visit eligibility](../../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L259) ·
[Cleaning eligibility](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L553)

The owner approved the B-1 revision below. It replaces the previous
URL and native connection admission paragraphs in
[the SPEC](../../SPEC.md#b-1-routing-choice). The owner subsequently
authorized implementation in this worktree using standard Android
WebView and workstation-only verification.

> Admit HTTPS on port 443, including an omitted port, at ordinary public
> web hostnames. Secure WebSockets use the same hostname and port rules.
> At each URL-aware boundary check the scheme, authority, URL user
> information and port. Use the existing local parser and a Nym-specific
> policy for canonical DNS hostnames. Refuse IP literals, single-label
> names, recognized local/private names, and onion and I2P destinations.
> Ordinary credentials entered into a website remain subject to the
> viewer's existing controls.
>
> When the user explicitly selects Nym in Visit or Cleaning for an
> otherwise eligible URL with embedded sign-in information, show the
> canonical destination hostname and offer **Clean**, **Continue** and
> **Cancel**. Keep the embedded information out of the dialog. Recommend
> Clean. **Clean** removes the user information and its authority
> separator, preserves the rest of the URL, and opens a fixed Nym viewer.
> **Continue** opens a fixed Nym viewer with the exact original URL.
> **Cancel** or dismissal ends the opening. Bind the decision to the exact
> supplied URL, selected Nym route and originating screen. A change to
> the URL or route, or recreation of the originating screen, requires
> a fresh decision. Either opening action creates at most one viewer.
> Network work still requires the viewer's separate **Start** and **Load**
> actions. The decision applies only to that viewer's first explicit
> load. B-4 Archive Links and Raw Links keep their existing admission
> and confirmation rules.
>
> Refuse embedded user information wherever pURL receives the URL,
> including in adapter redirects and before a native POST handoff. The
> sole exception is the initial navigation for the exact original link
> confirmed with Continue. Its permission does not carry over to later
> navigations, redirects, subresources or forms. When Android WebView
> handles a native request without exposing its URL to pURL, the provider
> applies its normal URL authentication rules. The Nym form and
> JavaScript confirmations explain that WebView may use embedded sign-in
> information on those requests without another prompt.
>
> At the native policy proxy check the hostname and port and require the
> current Nym generation. For HTTPS and WSS require ordinary platform TLS
> hostname and certificate verification, including refusal of cleartext
> on port 443. Enable a native capability only on providers with evidence
> of valid TLS delivery and applicable same-port downgrade and
> invalid-certificate refusal. Preserve public-address admission, no
> direct fallback, B-13 qualification and B-3 and B-6 through B-8's
> distinction between adapter restrictions and consented native cookie
> and redirect handling.

Proposed dialog title **Open this link?**

> This link contains sign-in information. We recommend choosing
> **Clean** to remove it before opening **%1$s**. **Continue** opens the
> original link.

Use Clear's existing confirmation style and Zorro's warning portrait,
amber burst and speech bubble. The resulting Android previews require
approval in both skins at 100% and 200% before independent review.

Verify the exact viewer URL for both opening actions and exercise
Cancel, dismissal, URL and route changes, recreation, duplicate
activation and the separate Start and Load steps. Verify the archive
paths separately. Keep distinct evidence for app-visible URL refusal
and native redirect/WebSocket delivery on the current Nym route.
The additional measurement of whether WebView sends embedded credentials
is optional and does not block P-063. The existing POST and WebSocket
receipts establish delivery to the test destinations. The fixtures did
not check whether WebView sent an Authorization header. If measured
later, use synthetic credentials and record only whether they were sent.
The B-1, B-5 and B-13 checks still apply.
[POST receipt](#native-chromium-form-admission) ·
[WebSocket receipt](#javascript-choice-and-native-script-traffic)
[Current B-1](../../SPEC.md#b-1-routing-choice) ·
[Current open confirmation pattern](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L3044)

###### Independent proposal review

Fresh-context reviewer `/root/p063_confirm_dialog_proposal_review`
(Astra 6.2, high effort) returned **REWORK** on base
`f4331479e94579041bb7c2ffe44ed4395949640c` with proposal ticket SHA-256
`2da22f7ce87018dcb17d077c20c1a2776a2c7dca8703897ea4b762665723ffcb`.
The review was read-only and assessed the earlier two-action draft.
The approved wording above incorporates verified findings and the owner's later
choice to keep the original URL on Continue. The verdict applies to
the reviewed revision.

1. **High.** Name the B-1 clauses that change. Preserve refusal where
   pURL sees the full URL, including before a native POST handoff.
   Let WebView apply its normal authentication rules only where it owns
   the request and pURL lacks the original URL. Check this distinction
   in separate adapter, native redirect and WebSocket cases.
   [Current B-1](../../SPEC.md#b-1-routing-choice) ·
   [Interception](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1378) ·
   [Native handoff](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1471)
2. **High.** Explain in the existing form and script consent that
   WebView may contact a destination and use embedded sign-in
   information under its own rules without another prompt. The
   recorded destination receipts establish delivery. Use synthetic
   credentials to measure authentication behavior on each proposed
   release configuration and retain the other B-1, B-5 and B-13 checks.
   [Form receipt](#native-chromium-form-admission) ·
   [WebSocket receipt](#javascript-choice-and-native-script-traffic)
3. **High.** Name Visit and Cleaning as the dialog entry points.
   Preserve the archive and Raw Links index and exact destination
   ownership unless the owner selects a separate B-4 change. Test
   both entry screens and confirm the existing archive behavior.
   [Archive index](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveDocument.java#L448) ·
   [B-4](../../SPEC.md#b-4-url-and-archive-entry-modes)
4. **Medium.** Bind Continue to the exact URL, selected Nym route
   and originating screen. Revalidate and pass only the stripped
   URL to the viewer. Check address changes, dismissal, duplicate
   activation, recreation and the intent payload. Continue must
   create at most one viewer and no network work.
   [Cleaning launch](../../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L1605) ·
   [Viewer intent handling](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L544)

###### B-1 implementation evidence

Visit and Cleaning use the same confirmation owner. Clean removes only the
authority's embedded sign-in information. Continue carries the exact
original link into the fixed Nym viewer. The app binds that decision to
one viewer and its first explicit Load. The request handoff checks the
main-frame GET before using the exception, then restores the agreed target
for the Nym adapter. Following a redirect retires the exception and
validates the next URL under the ordinary policy. The standard WebView's
Nym forms and script confirmations disclose its native authentication
behavior.
[Open confirmation](../../../app/src/main/java/crypto/crab/app/purl/ui/NymOpenConfirmation.java) ·
[Fixed Nym viewer](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java) ·
[Request handoff](../../../app/src/main/java/crypto/crab/app/purl/ui/web/RedirectHandoffRegistry.java) ·
[Redirect admission](../../../app/src/main/java/crypto/crab/app/purl/utils/RedirectCookieUtils.java)

A disposable API 30 emulator test accepted the exact original link,
observed no page request from Start, received one page on explicit
Load, stopped the worker and refused Start with the reused launch
intent. That test used the controlled loopback worker before the final
dialog layout changes. It establishes behavior through the viewer and
adapter. Public mixnet release qualification remains subject to B-13.
[Controlled connected result](../../../.scratch/p063-implementation/android-nym-b1/controlled-connected-results.xml) ·
[Controlled APK hashes](../../../.scratch/p063-implementation/android-nym-b1/controlled-apks.sha256)

###### Native previews and ordinary app checks

The ordinary app debug build and lint passed, along with 58 focused JVM
tests. The two API 30 emulator methods passed. They exercised the exact
Clean and Continue intent URLs through Visit and Cleaning in both skins,
Cancel in Visit, and the native previews below. The 200% entry dialogs
keep all three actions in view while the warning scrolls. The additional
forms and JavaScript captures render the production consent components on
the emulator without enabling those networking capabilities.
[Ordinary connected results](../../../.scratch/p063-implementation/android-nym-b1-previews/connected-results.xml) ·
[Ordinary APK hashes](../../../.scratch/p063-implementation/android-nym-b1-previews/ordinary-apks.sha256)

| Screen | Clear 100% | Clear 200% | Zorro 100% | Zorro 200% |
|---|---|---|---|---|
| Visit | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-100-visit.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-visit.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-visit-scrolled.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-100-visit.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-visit.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-visit-scrolled.png) |
| Cleaning | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-100-cleaning.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-cleaning.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-cleaning-scrolled.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-100-cleaning.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-cleaning.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-cleaning-scrolled.png) |
| Forms consent | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-100-forms.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-forms.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-forms-scrolled.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-100-forms.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-forms.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-forms-scrolled.png) |
| JavaScript choice | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-100-js-choice.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-js-choice.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-js-choice-scrolled.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-100-js-choice.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-js-choice.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-js-choice-scrolled.png) |
| Enable JavaScript | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-100-script-explanation.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-script-explanation.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/clear-200-script-explanation-scrolled.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-100-script-explanation.png) | [Open preview](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-script-explanation.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-b1-previews/images/zorro-200-script-explanation-scrolled.png) |

Approval of these previews is pending. No independent implementation review has started.

###### Bold hostname and password notice previews

The Visit and Cleaning Nym confirmation displays the canonical destination
hostname in bold on its own line. A nonempty password in the address changes
the notice to “This link contains a password.” The dialog text contains
neither the username nor the password. The existing action behavior follows
approved B-1.
[Dialog message](../../../app/src/main/java/crypto/crab/app/purl/ui/NymOpenConfirmation.java#L68) ·
[Credential parsing](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java#L36)

Debug build and lint, 58 focused JVM tests and both ordinary API 30
emulator methods passed. The Android checks compare the rendered text and
bold span for password and username-only links and verify the exact Clean
and Continue intent URLs. At 200% all three actions stay visible while the
warning scrolls.
[Connected results](../../../.scratch/p063-implementation/android-nym-domain-previews/connected-results.xml) ·
[Password parsing JVM results](../../../.scratch/p063-implementation/android-nym-domain-previews/password-jvm-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-domain-previews/ordinary-apks.sha256)

| Entry | Clear 100% | Clear 200% | Zorro 100% | Zorro 200% |
|---|---|---|---|---|
| Visit | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/clear-100-visit.png) | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/clear-200-visit.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-domain-previews/images/clear-200-visit-scrolled.png) | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/zorro-100-visit.png) | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/zorro-200-visit.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-domain-previews/images/zorro-200-visit-scrolled.png) |
| Cleaning | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/clear-100-cleaning.png) | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/clear-200-cleaning.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-domain-previews/images/clear-200-cleaning-scrolled.png) | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/zorro-100-cleaning.png) | [Preview](../../../.scratch/p063-implementation/android-nym-domain-previews/images/zorro-200-cleaning.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-domain-previews/images/zorro-200-cleaning-scrolled.png) |

This revision awaits visual approval before independent review.

###### Independent B-1 implementation review

The owner approved the revised Clear and Zorro previews at 100% and
200% before review. Fresh-context Astra 6.2 at high effort, run
`/root/p063_b1_domain_implementation_review`, returned **REWORK** for
the B-1 confirmation and first-load implementation. The reviewed base was
`f4331479e94579041bb7c2ffe44ed4395949640c` and the 23-file manifest digest
was `6de91231719465e4435d6411abb580ed48619187ddb0ed1a4ade4c7972dce40a`.
The manifest matched before and after the review, before this ticket entry.
[Reviewed file hashes](../../../.scratch/p063-implementation/review-b1-domain/reviewed-files.sha256)

1. **High, verified in code.** The first-load handoff can claim a
   WebView callback that omits the link's user information. Page
   attribution then compares that callback address with the original
   pending address and refuses the load. The response path also uses
   the callback address for redirect detection. Use the confirmed
   address consistently after the one-use claim and check both
   callback forms through response delivery. The registry test stops
   at the claim and the earlier controlled emulator proof covers one
   provider path.
   [Handoff and attribution](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1399) ·
   [Pending address](../../../app/src/main/java/crypto/crab/app/purl/ui/web/RedirectCookieNoticeState.java#L45) ·
   [Redirect comparison](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1563) ·
   [Registry test](../../../app/src/test/java/crypto/crab/app/purl/ui/web/RedirectHandoffRegistryTest.java#L19)
2. **Medium, verified in code.** JavaScript Help in a Nym viewer
   displays “Only here · Tor” at widths up to 360 dp when that feature
   is qualified. The normal JavaScript choice uses the Nym label.
   Use the Nym route name in the explanation and check the visible
   and accessible scope in both skins at compact width.
   [Help entry](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L621) ·
   [Scope construction](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2761) ·
   [Compact rendering](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2885)
3. **Medium, verified coverage gap.** The saved entry and preview
   tests cover Clean, Continue, Visit Cancel and Back. Separate
   recreation coverage uses an address without embedded sign-in
   information. Add checks for an open credential confirmation
   during address change, route change and recreation, and for
   repeated activation. Check that invalidated decisions launch
   nothing, repeated activation launches once, and recreation
   requires a fresh decision.
   [Required checks](#approved-b-1-wording-for-clean-continue-and-cancel) ·
   [Entry coverage](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java#L194) ·
   [Separate recreation coverage](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java#L279)

The two ordinary API 30 entry and preview tests passed. In the earlier
controlled suite the first-load method passed and its separate preview
method could not launch Cleaning in that diagnostic package. The ordinary
suite subsequently rendered Cleaning. The three findings remain open.
This review did not implement corrections or decide B-13 release exposure.
[Controlled results](../../../.scratch/p063-implementation/android-nym-b1/controlled-connected-results.xml) ·
[Ordinary results](../../../.scratch/p063-implementation/android-nym-domain-previews/connected-results.xml)

###### Corrections after the B-1 implementation review

1. Page attribution and redirect comparison use the confirmed first-load
   address after the one-use handoff. WebView's reported URL still owns the
   visible page state. Two API 30 controlled-worker checks exercised the
   original and credential-free callback forms through the production
   request inspector, adapter, and rendered WebView. Each produced one
   HTML response, one destination request, Loaded state, and worker Stop.
   The disposable APK wraps client installation to supply the tested
   callback representations. This is controlled fixture evidence.
   [Attribution](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1422) ·
   [Redirect check](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1565) ·
   [Controlled results](../../../.scratch/p063-implementation/android-nym-b1-review-fix-load/connected-results.xml) ·
   [Controlled APK hashes](../../../.scratch/p063-implementation/android-nym-b1-review-fix-load/review-fix-apks.sha256)
2. Compact JavaScript Help now uses the Nym route name. The ordinary API 30
   check rendered the production Help component at 360 dp and validated its
   visible and accessibility labels in Clear and Zorro at 100% and 200%.
   [Scope label](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2762)
3. The ordinary Android test exercises a pending credential decision in
   Visit and Cleaning in both skins. Address changes, route changes, and
   recreation invalidate the old button. A fresh decision after recreation
   launches exactly one viewer when activated twice.
   [Lifecycle test](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java#L261)

The ordinary debug build, lint, 107 focused JVM tests and three ordinary
emulator methods passed. The controlled run's two emulator methods passed.
[Ordinary results](../../../.scratch/p063-implementation/android-nym-b1-review-fix-previews/connected-results.xml) ·
[Ordinary APK hashes](../../../.scratch/p063-implementation/android-nym-b1-review-fix-previews/review-fix-apks.sha256)

| Compact Help | 100% | 200% |
|---|---|---|
| Clear | [Preview](../../../.scratch/p063-implementation/android-nym-b1-review-fix-previews/images/clear-100-nym-help.png) | [Preview](../../../.scratch/p063-implementation/android-nym-b1-review-fix-previews/images/clear-200-nym-help.png) |
| Zorro | [Preview](../../../.scratch/p063-implementation/android-nym-b1-review-fix-previews/images/zorro-100-nym-help.png) | [Preview](../../../.scratch/p063-implementation/android-nym-b1-review-fix-previews/images/zorro-200-nym-help.png) |

The corrected Help previews await approval before independent re-review.

###### Clarified Nym JavaScript Help previews

Help shows that JavaScript is off for this page, recommends leaving it off,
and directs the user to the viewer's Enable JavaScript button if the site needs
it. Both skins use the same guidance. Clear shows its warning panel and
Zorro shows its warning portrait and speech bubble. Details keeps the full
disclosure and Close returns to the viewer. The separate enable confirmation
retains the Disable and Enable choices.
[Help presentation](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2739)

Debug assembly, lint, and 107 focused JVM tests passed. One Android 11
(API 30) emulator test exercised the actual Help presentation at 360 dp in
both skins at 100% and 200%. It verified the explanation and accessible text,
warning appearance, Details, and Close. The test used the Visit screen as its
host without starting a live Nym session.
[Emulator result](../../../.scratch/p063-implementation/android-nym-help-clarification/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-help-clarification/help-apks.sha256)

| Help | 100% | 200% |
|---|---|---|
| Clear | [Preview](../../../.scratch/p063-implementation/android-nym-help-clarification/images/clear-100-nym-help.png) | [Preview](../../../.scratch/p063-implementation/android-nym-help-clarification/images/clear-200-nym-help.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-help-clarification/images/clear-200-scrolled-nym-help.png) |
| Zorro | [Preview](../../../.scratch/p063-implementation/android-nym-help-clarification/images/zorro-100-nym-help.png) | [Preview](../../../.scratch/p063-implementation/android-nym-help-clarification/images/zorro-200-nym-help.png) · [Scrolled](../../../.scratch/p063-implementation/android-nym-help-clarification/images/zorro-200-scrolled-nym-help.png) |

These previews await approval before independent re-review.

###### Read-only JavaScript dialogs and Zorro portrait

The read-only JavaScript explanation uses a text-only OK button. Clear uses
its warning triangle, and Zorro uses its warning portrait. The shared
JavaScript Details dialog also uses the Zorro portrait in that theme.
The Enable JavaScript decision keeps its separate action and styling.
[Dialog presentation](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2706)

Debug assembly, lint, and 107 focused JVM tests passed. The focused Android 11
(API 30) test checked the production dialog components in Clear and Zorro
at 100% and 200% on a 360 dp viewport. It verified plain OK and dismissal
for Direct, Tor, and I2P Help and Nym Details, the Zorro portrait in Help
and Details, and the distinct Enable action. The test hosted the components
in Visit without starting a live route.
[Native previews](../../../.scratch/p063-implementation/android-nym-help-portraits/images/help-and-details-preview.png) ·
[Emulator result](../../../.scratch/p063-implementation/android-nym-help-portraits/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-help-portraits/help-apks.sha256)

These previews await approval before independent re-review.

###### Short Nym JavaScript Help and Zorro speech

The owner approved implementation of the mockup with shorter Help and Details
copy, everyday JavaScript examples, and the WebRTC video-call note. The
four app languages use the same structure. Zorro Help and Details use the
approved amber warning burst with a connected speech bubble. The existing
Enable confirmation keeps its B-1 sign-in warning. Route disclosure remains
in the Start confirmation and route Details.
[Help and Details presentation](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2756) ·
[Localized English copy](../../../app/src/main/res/values/nym_visit_strings.xml#L41)

Debug assembly, lint and 107 focused JVM tests passed. The Android 11
(API 30) emulator test rendered these production dialogs on a 360 dp
viewport in both themes and appearances at 100% and 200%. It checked the
text and accessibility nodes, speech-bubble layers, portrait placement,
pinned dismissal, scrolling and return from Details. The Zorro capture
pixels contain the approved amber. At 200%, the native bubble scrolls with
the portrait and dismissal visible. The test used the Visit screen as its
host and exercised dialog presentation.
[Emulator result](../../../.scratch/p063-implementation/android-nym-help-approved/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-help-approved/help-apks.sha256)

| Theme | Light | Dark |
|---|---|---|
| Clear | [100% and 200%](../../../.scratch/p063-implementation/android-nym-help-approved/images/clear-light-preview.png) | [100% and 200%](../../../.scratch/p063-implementation/android-nym-help-approved/images/clear-dark-preview.png) |
| Zorro | [100% and 200%](../../../.scratch/p063-implementation/android-nym-help-approved/images/zorro-light-preview.png) | [100% and 200%](../../../.scratch/p063-implementation/android-nym-help-approved/images/zorro-dark-preview.png) |

The native previews await approval before independent re-review.

###### Rebuilt ARM64 idle-data and logging candidates

The earlier disposable APK pairs passed local receipt checks. Their source
fingerprints differ from the current tree in nine idle-test inputs and
fourteen logging-test inputs, including the Nym viewer and HTTP client.
Both pairs were rebuilt offline with the current production inputs, the
existing scoped test overlays and the frozen temporary requester profile.
The new source fingerprints and host-only preflights pass. Both app APKs
package the same ARM64 JNI bytes as the previously inspected ordinary
release. APK inspection checked the two exact package IDs, permissions,
non-debuggable target, common test signer, private worker, network
security policy and alignment. This is build and packaging evidence.
The new pairs still require runtime observations for idle data and logging
under B-13. Phone approval is separate.
[Idle-data receipt](../../../.scratch/p063-implementation/android-release-idle-b1-help/apk-receipt.json) ·
[Idle-data source fingerprint](../../../.scratch/p063-implementation/android-release-idle-b1-help/source-sha256.txt) ·
[Logging receipt](../../../.scratch/p063-implementation/android-release-public-logging-b1-help/apk-receipt.json) ·
[Logging source fingerprint](../../../.scratch/p063-implementation/android-release-public-logging-b1-help/source-sha256.txt)

###### Ordinary release and full JVM regression evidence

The current ordinary unsigned APK built offline. Release lint reported
zero errors and 1,203 warnings. The verifier matched the ordinary
package and manifest, all four existing app ABIs, 16 KiB alignment,
the private ARM64 worker, compiled network policy and exclusion of
diagnostic classes and fixtures. It also verified the new Nym Help
resources and Zorro presentation in the APK. Both disposable candidates
have byte-identical ARM64 Nym JNI. The ordinary APK SHA-256 is
`86d49d037402fa81b42031ead2ba74fa0f01dfd73bddfeef2b1b7b8ec908a500`.
[Packaging receipt](../../../.scratch/p063-implementation/ordinary-release-b1-help/packaging.txt) ·
[Source fingerprint](../../../.scratch/p063-implementation/ordinary-release-b1-help/source-sha256.txt) ·
[Release lint](../../../.scratch/p063-implementation/ordinary-release-b1-help/app-build/reports/lint-results-release.txt)

This checkout exposes the documented debug JVM task. Its full run passed
1,380 tests in 126 suites, with zero skipped. The host test run and the
release packaging checks are separate evidence. The compiled release,
form, script and requester admission lists are still empty. The current
release configuration and public requester runtime checks remain open
under B-13.
[Full JVM receipt](../../../.scratch/p063-implementation/ordinary-release-b1-help/debug-jvm-receipt.txt) ·
[B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

###### Current controlled recovery and debugger check

The API 30 x86_64 workstation fixture passed all three recovery methods
on the source revision recorded by the ordinary release fingerprint.
The app used standard WebView and the production controller, renderer
lease and HTTP adapter with a worker-local SOCKS/TLS fixture. Stop and
recreation required fresh Start and Load. The debugger exercised STEP,
DROP, RUN and Stop of a paused reload. The fixture's network-loss
callback retired the owner and its idle TLS connection. The runner
stopped the isolated emulator. This is current controlled lifecycle
evidence. The physical Wi-Fi loss remains separately recorded above.
[Results](../../../.scratch/p063-implementation/android-webview-b1-help-recovery/connected-results.xml) ·
[Test fixture](../../../.scratch/p063-implementation/android-webview-b1-help-recovery/test/crypto/crab/app/purl/nym/NymRecoveryDeviceTest.java) ·
[APK hashes](../../../.scratch/p063-implementation/android-webview-b1-help-recovery/tested-apks.sha256)

###### Independent B-1 implementation re-review

The owner approved the rendered Clear and Zorro Help and Details before
the review. Fresh-context Astra 6.2 high, run
`/root/p063_b1_domain_round2`, returned **REWORK** on base
`f4331479e94579041bb7c2ffe44ed4395949640c` and the 25-file manifest
digest `984e64c5850a08cb70319c0432bd75a45cede8d6b1c5afa3d05927ca7774e4cb`.
The exact manifest matched before and after the review. The reviewer
confirmed the three prior fixes for attribution, compact Help and
decision invalidation.

The additional high finding is real. With the release-pinned Android
OkHttp artifact, a local source comparison found that one internationalized
hostname displayed as a distinct DNS name from the host used by the HTTP
adapter. The same local comparison also verified ordinary ASCII and a
second internationalized hostname. The correction keeps the existing
structural checks and requires the exact original and cleaned forms to
agree in the HTTP adapter's host and port. It also applies public-host
admission to the actual host and shows that value in the dialog. The
post-change local comparison establishes host agreement for both actions
and all three inputs without sending a request.
[Reviewed manifest](../../../.scratch/p063-implementation/review-b1-domain-round2/reviewed-files.sha256) ·
[Before](../../../.scratch/p063-implementation/review-b1-domain-round2/host-alignment-before.txt) ·
[After](../../../.scratch/p063-implementation/review-b1-domain-round2/host-alignment-after.txt) ·
[Correction](../../../app/src/main/java/crypto/crab/app/purl/utils/NymDestinationPolicy.java#L51)

###### Approved Nokia logging and idle-data checks

The approved API 34 ARM64 disposable logging pair passed its exact
Start/Load/Stop case through Quad9 and Nym to zecsite.org. The captured
main and original worker markers passed, and the synthetic query value
was absent from both scoped captures. The runner retained the test
receipt and checked that both packages were absent after cleanup. This
covers the measured interval and synthetic query value.
[Logging receipt](../../../.scratch/p063-implementation/android-release-public-logging-b1-help/nokia-logging-6e1iju47/logging-scope.json) ·
[Instrumentation](../../../.scratch/p063-implementation/android-release-public-logging-b1-help/nokia-logging-6e1iju47/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-public-logging-b1-help/nokia-logging-6e1iju47/cleanup.txt)

The first idle-data attempt stopped before its first sample. The test
required the pre-Start WebView field to be null. The viewer binds an
empty layout WebView on entry with scripts off and network loads
blocked. The corrected test keeps the zero-request and empty-view
checks, asserts no controller or renderer route before Start and
retains the null WebView check after Stop. Cleanup confirmed that both
first-attempt packages were removed.
[Failed assertion](../../../.scratch/p063-implementation/android-release-idle-b1-help/nokia-idle-z5n77nqc/instrumentation.txt#L18) ·
[Initial binding](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L508) ·
[Network block](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L424) ·
[Corrected test](../../../app/src/androidTest/java/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L185)

###### Native hostname-agreement verification

The full workstation JVM suite passed 1,381 tests, including the new
test tying the disclosed hostname to the adapter's built request for
Clean and Continue. The ordinary API 30 Android test checked the bold
ASCII hostname and both exact intent payloads in Visit and Cleaning
in both skins. A separate method captured these screens at 100% and
200% and checked all three actions remained reachable. It exercised
entry and confirmation without opening a public Nym route. The
corrected native previews await visual approval before re-review.
[JVM result](../../../.scratch/p063-implementation/android-nym-idn-previews/full-jvm-receipt.txt) ·
[Android results](../../../.scratch/p063-implementation/android-nym-idn-previews/connected-results.xml) ·
[Native previews](../../../.scratch/p063-implementation/android-nym-idn-previews/images/idn-preview.png) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-idn-previews/tested-apks.sha256)

###### Corrected Nokia idle-data result and ordinary release

The corrected idle-data method passed on the Nokia with the approved
disposable release pair. Its gate admitted API 34, ARM64, a 4 KiB
process page size and Google WebView version code 810305003. The original
Start, Load of zecsite.org through Quad9 and Nym, and Stop all completed.
The test recorded the following totals for the disposable app's UID.

| Window | Duration | Received | Sent |
|---|---:|---:|---:|
| Before Start | 120.007 s | 0 B | 0 B |
| Ready before Load | 180.003 s | 18,958,898 B | 25,729,308 B |
| After Stop | 120.004 s | 0 B | 0 B |

The Ready interval totals 44,688,206 bytes, about 44.7 MB. Battery cost
was unavailable in this data-only measurement. These observations are
one run on the recorded configuration. Both disposable packages were
absent after the test. The measured behavior is covered by the existing
Before Start and route Details idle-data disclosure.
[Measurement](../../../.scratch/p063-implementation/android-release-idle-b1-host/nokia-idle-yv3h7xju/measurement.json) ·
[Instrumentation](../../../.scratch/p063-implementation/android-release-idle-b1-host/nokia-idle-yv3h7xju/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-idle-b1-host/nokia-idle-yv3h7xju/cleanup.txt) ·
[Exact release cell](../../../.scratch/p063-implementation/android-release-idle-b1-host/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java#L20)

The ordinary unsigned release with the hostname correction passed
assembly, lint and packaging. Its SHA-256 is
`8e4e8bb356847a11994cf8dbde1a9e86aad9a6743550958e3ee0a11bcdd33ef8`.
The source fingerprints matched. The verifier again confirmed byte-identical
ARM64 Nym JNI with both tested disposable targets and empty ordinary
release, requester, native-form and script-network admission. The
measurements above do not authorize ordinary app enablement.
[Ordinary packaging](../../../.scratch/p063-implementation/ordinary-release-b1-host/packaging.txt) ·
[Ordinary source fingerprint](../../../.scratch/p063-implementation/ordinary-release-b1-host/source-sha256.txt) ·
[SPEC B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status)

###### Current native status-row verification

The current source passed the Android 16 x86_64 status fixture at 411 dp
portrait in English and light appearance. The fixture verified the three
labels were independently visible, occupied the available column and
aligned on a shared baseline when on the same row. Nym and Tor both
used one row in Clear and Zorro at 100%. At 200%, Nym used two rows in
both skins. Tor used three in Clear and two in Zorro. The Nym scene used
the controlled requester in Ready before Load. The Tor scene used the
production presenter with its staged Preparing label.

The first capture stopped after its four 100% frames while sending
screenshots over the instrumentation stream. A diagnostic retry saved
the same committed frames on the isolated emulator before transfer
and captured all eight, with one passing instrumentation method.
The app sources stayed identical to the ordinary release fingerprint.
[Nym captures](../../../.scratch/p063-implementation/android-status-verify-current/nym-status-verified.png) ·
[Measured baselines](../../../.scratch/p063-implementation/android-status-verify-current/native-baselines.log) ·
[Instrumentation](../../../.scratch/p063-implementation/android-status-verify-current/native-instrumentation.log) ·
[APK hashes](../../../.scratch/p063-implementation/android-status-verify-current/test-apks.sha256)

###### Current standard WebView native forms regression

On the current source, four controlled API 36 x86_64 methods passed
with Google WebView version code 694313738 and a 4 KiB process page
size. The disposable fixture enabled forms only for that configuration
and used a loopback SOCKS/TLS peer. Consent sent no request by itself.
A fresh native POST delivered its original body after consent. The
no-consent control and the cleartext and hostname-mismatch redirect
cases had no disallowed delivery in their bounded receipt windows.
The test used the existing original-worker retirement checks and the
runner stopped the isolated emulator.

The app sources still matched the ordinary release fingerprint. This
is current controlled WebView and native-form evidence for the emulator
cell. Qualification for the initial ARM64 release provider and script
networking remains separate under B-1 and B-13.
[Results](../../../.scratch/p063-implementation/android-native-forms-current-b1/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-native-forms-current-b1/tested-apks.sha256) ·
[Fixture gate](../../../.scratch/p063-implementation/android-native-forms-current-b1/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java)

###### Current secure WebSocket regression

Two current-source script tests passed on API 36 x86_64, 4 KiB and
Google WebView version code 694313738, using the controlled local
requester. Consent sent no traffic. An explicit new page load produced
the captured POST and a valid secure WebSocket upgrade. The document
observed WebRTC unavailable before its own scripts ran. The separate
missing-document-start control kept script networking unavailable.

On the consented page, the local requester observed a dial to the
TLS hostname-mismatch case. The page reported refusal and the peer
received no WebSocket upgrade request for that name. The same test
certificate covers the successful control's hostname. The cleartext
WebSocket attempt to port 443 reported refusal and produced no dial
to its distinct controlled destination. Both tests retired the
original worker. The emulator stopped, and the app sources still
matched the ordinary release fingerprint. This is controlled evidence
for the tested emulator configuration. The ARM64 release provider
and integrated public native traffic remain separate under B-1/B-13.
[Results](../../../.scratch/p063-implementation/android-wss-current-b1/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-wss-current-b1/tested-apks.sha256) ·
[Assertions](../../../.scratch/p063-implementation/android-wss-current-b1/test/crypto/crab/app/purl/nym/NymScriptDeviceTest.java)

###### Disposable ARM64 native-provider test preparation

The current forms and script fixtures each built as a non-debuggable,
same-signed ARM64-capable test pair. The app-only fixture gate checks
API 34, ARM64, 4 KiB and Google WebView version code 810305003, the
configuration recorded on the Nokia. The fixtures replace the transport
only inside the disposable package with a worker-local SOCKS/TLS peer.
The certificate trust is scoped to the disposable package. These runs
would test the phone's WebView behavior and the current broker, viewer
and consent paths. Public native traffic is a separate required
observation. The ordinary app fingerprint still matches the release
with its admission lists closed.

The first build was interrupted before packaging. During the retry,
APK inspection found the default test companion's REORDER_TASKS
permission. The existing acceptance test manifest overlay removed it.
The final APK checker verified both exact package IDs, shared signer,
non-debuggable app target, private worker, fixture network policy,
test marker exclusions and no requested permissions in either companion.
The default host-only runner verified both exact app and test hashes.
The user then approved both Nokia checks.
[Forms receipt](../../../.scratch/p063-implementation/arm64-b1-native-provider/forms/apk-receipt.json) ·
[Scripts receipt](../../../.scratch/p063-implementation/arm64-b1-native-provider/scripts/apk-receipt.json) ·
[Fixture fingerprints](../../../.scratch/p063-implementation/arm64-b1-native-provider/fixture-inputs.sha256) ·
[Scoped runner](../../../.scratch/p063-implementation/arm64-b1-native-provider/run-nokia.py)

###### Approved Nokia native forms and secure WebSocket checks

On Android API 34, ARM64, 4 KiB pages and Google WebView version
code 810305003, the forms fixture passed all four cases. Explicit
native-form consent sent the next exact POST body once. Without
consent the same submit produced no POST. Cleartext on port 443
and a certificate hostname mismatch produced no destination
HTTP delivery. The scripts fixture passed both cases. After
consent and an explicit reload, the current broker carried the
script POST and secure WebSocket upgrade. The test observed the
page-level WebRTC control and refusal of a mismatched TLS
certificate and cleartext. Without document-start support, the
script choice stayed unavailable and scripts stayed off.

The first forms attempt failed before Load in a copied emulator
helper. Its lookup of the worker through `/proc/<pid>` returned
ENOENT on the Nokia. The corrected diagnostic used the disposable
worker's own receipt and checked that the original production
controller reached STOPPED. That state requires worker Binder and
ownership retirement, client disposal and the native proxy release
receipt. Both target APK hashes were identical to their initial
versions. Only the instrumentation APKs changed. Both package IDs
were confirmed absent after each run.

This verifies the exercised standard WebView paths against a
controlled local TLS peer, with the production viewer, controller
and broker. Integrated native traffic through the public Nym
requester and ordinary release admission remain open under B-13.
[Forms result](../../../.scratch/p063-implementation/arm64-b1-native-provider/forms/nokia-x4lo87ww/instrumentation.txt) ·
[Scripts result](../../../.scratch/p063-implementation/arm64-b1-native-provider/scripts/nokia-a5ph_1qh/instrumentation.txt) ·
[Forms cleanup](../../../.scratch/p063-implementation/arm64-b1-native-provider/forms/nokia-x4lo87ww/cleanup.txt) ·
[Scripts cleanup](../../../.scratch/p063-implementation/arm64-b1-native-provider/scripts/nokia-a5ph_1qh/cleanup.txt) ·
[Initial failure](../../../.scratch/p063-implementation/arm64-b1-native-provider/forms/nokia-fmusfo9a/instrumentation.txt) ·
[Controller retirement checks](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L432)

###### Current B-4 capture and imported-archive child checks

Both focused Android API 30 x86_64 instrumentation runs passed on
the current source with the same controlled local Nym transport.
The real WebView capture sealed an MHT before the picker, kept
the exact bytes across original route retirement and recreation,
and reopened the export offline with scripts and network loads
off. The stale picker result did not reopen the export provider.

The imported-archive case preserved the parent's initial route
choice. Cancel kept the original offline view. Choosing Nym
retired the parent renderer before child entry. The controlled
page and stylesheet arrived after separate Start and Load.
Stop retired the original worker. Display snapshot recovered
the same bytes explicitly, without replaying the child visit.
These results retest retained archive ownership. The separate
Raw and process-loss cases keep their earlier evidence.
[Capture result](../../../.scratch/p063-implementation/android-archive-current-b1/capture-evidence/results.xml) ·
[Child result](../../../.scratch/p063-implementation/android-archive-current-b1/child-evidence/results.xml) ·
[Tested APK hashes](../../../.scratch/p063-implementation/android-archive-current-b1/capture-evidence/tested-apks.sha256)

###### Public HTTPS and native WebSocket on the same Nokia Nym generation

The approved non-debuggable acceptance copy passed on API 34, ARM64,
4 KiB pages and Google WebView version code 810305003. The APK used
the ordinary Nym SDK JNI bytes, worker, broker, proxy ownership, Android
WebView and compiled network policy, with the exact Quad9/requester test
profile and exact device configuration admitted in its disposable build.

Explicit Start established the original worker and renderer lease.
Explicit Load opened the documented Postman Echo GET while scripts
and native network loads were blocked. The user-consent path kept
those restrictions on the existing document until explicit Reload. The next document
returned the fresh HTTPS marker. The same admitted renderer and worker
then returned an independent marker via a native WebSocket to the
documented Postman Echo WSS endpoint. Stop retired the original route.
Instrumentation recorded all three results in that order in one test
completed in 23.084 seconds. Both disposable packages were absent after
the run. The default workstation ADB server saw no device. A separate
USB-enabled server using the native USB backend found the Nokia and
ran the same scoped diagnostic.

This closes the missing public HTTPS/native WebSocket composition
observation from the earlier controlled WebView checks for this exact
configuration. The earlier local TLS results separately cover native
forms, downgrades, hostname verification and missing document-start
support. The public run supplies destination echo and original-route
evidence. The actual socket dial at the public requester remains outside
the observation, as permitted by the selected B-1 mode. The ordinary APK
still needs admission, the remaining acceptance checks and independent
review. The test-only profile window does not establish a production
qualification period.
[Instrumented method](../../../.scratch/p063-implementation/android-release-public-wss/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L49) ·
[Run receipt](../../../.scratch/p063-implementation/android-release-public-wss/nokia-public-wss-n5yxmz0t/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-public-wss/nokia-public-wss-n5yxmz0t/cleanup.txt) ·
[APK receipt](../../../.scratch/p063-implementation/android-release-public-wss/nokia-public-wss-n5yxmz0t/apk-receipt.json) ·
[Source hashes](../../../.scratch/p063-implementation/android-release-public-wss/source-sha256.txt) ·
[Postman Echo endpoints](https://learning.postman.com/docs/reference/developer-resources/echo-api)

###### Controlled WebView service-worker fetch

The current production WebView, viewer and broker passed a focused
service-worker functional check on the API 36 x86_64 emulator with
the owned local SOCKS/TLS fixture. No worker requests reached the
fixture before script consent and explicit Reload. The fixture
received the service-worker script and its own HTTPS fetch, and the
page reported the expected response body after unregistering that
worker. Stop retired the original route. The earlier no-document-start
case independently observed an unavailable script choice. This result
covers a worker operating with the active lease in this emulator
configuration. Persistent registrations and public or ARM64 worker
traffic remain outside this observation.
[Connected result](../../../.scratch/p063-implementation/android-service-worker-current-b1/connected-results.xml) ·
[Fixture assertions](../../../.scratch/p063-implementation/android-service-worker-current-b1/test/crypto/crab/app/purl/nym/NymScriptDeviceTest.java) ·
[Tested APK hashes](../../../.scratch/p063-implementation/android-service-worker-current-b1/tested-apks.sha256)

###### Local integration preflight

The committed main tip is an ancestor of this worktree's base. The
local main checkout has two overlapping documentation edits, the
generated planning index and an older untracked P-061 draft.
The draft's superseded privacy question, preparation-only scope
and proposed stream fallback were replaced in the worktree ticket
by the user's scope clarification, authorized prototype slices and
their recorded results. The tracked planning index conflict is
inside its generated board. The canonical generator produced a
scratch reconciliation which includes P-060 once and gives P-061
and P-063 the statuses from their worktree tickets. The ordinary
worktree index was regenerated and now lists P-063 as in progress.
The main checkout was inspected read-only.
[Planning index](../README.md) ·
[Generated integration preview](../../../.scratch/p063-implementation/integration-preflight/merged-board/docs/plan/README.md)

###### Ordinary API 36 Direct and Tor viewer regressions

All eight ordinary tests in ViewerNetworkDisplayDeviceTest passed
on the read-only API 36 x86_64 emulator. They verify Direct's compact
checks and refusal, Tor's preparing/ready distinction, visible TLS
and HTTP failures, localized passive VPN observations, stale page
callback rejection, and no replay on cancellation or recreation.
The production viewer consumed controlled HTTP, Tor and proxy state.
The emulator stopped after the run. A first attempt selected the
whole isolated ownership class. The ordinary runner correctly
excluded it and reported zero cases. It supplied no test evidence.
[Passing cases](../../../.scratch/p063-implementation/ordinary-shared-viewer-api36/connected-results.xml) ·
[Excluded class result](../../../.scratch/p063-implementation/ordinary-shared-viewer-api36/excluded-class-result.xml) ·
[Tested APK hashes](../../../.scratch/p063-implementation/ordinary-shared-viewer-api36/tested-apks.sha256)

###### Ordinary release verifier and optional Nym inventory

The distribution verifier's old native inventory listed only Realm and
Tor across four ABIs. Its inventory check refused the current unsigned
APK, which also packages the ordinary owned-storage, I2P, raster and
Go/JNI libraries and the optional ARM64 Nym library. The verifier now
checks the exact 32-entry baseline by default. The explicit
`--with-nym-native` option requires the one additional ARM64 entry in
the expected inventory. It retains the existing ZIP, ELF, signature and
frozen APK checks.

All 22 verifier tests passed. The current unsigned releases with and
without the three optional Nym build inputs passed the selected
inventory and 16 KiB ZIP alignment checks. Each refused the other
inventory mode. The enabled-build APK contains the Nym certificate
verifier classes and the same ARM64 JNI bytes already tested on the
Nokia. Twenty-eight baseline entries byte-match between the APKs.
The four raster libraries differ only in their 20-byte GNU build IDs.
The artifact checks did not exercise distribution signing, phone
runtime or ordinary Nym admission.
[Release verifier](../../../scripts/release-verify.py) ·
[Release procedure](../../process/releasing.md) ·
[APK inventory receipt](../../../.scratch/p063-implementation/ordinary-release-baseline-verify/inventory-receipt.txt)

###### Wi-Fi recovery evidence continuity and production qualification

The original passing Nokia Wi-Fi receipt and the current Nokia
WebSocket receipt match their staged APK hashes. Both use identical
ARM64 Nym JNI bytes. Decoding both APKs matched 61 selected DEX
methods in the network watcher, worker, controller, Visit Activity
and renderer. The comparison ignored source line records and
resolved 19 generated lambda names to their identical constructor
and callback bodies. It covered network loss, Stop, the original
worker-retirement check, Load and renderer destruction. The same
network watcher and worker method bodies also match the ordinary
unsigned release APK.

Start entry and credential handling differ between the APKs. The
newer public run independently exercised Start, Load and Stop.
The Wi-Fi result and bytecode comparison support carrying forward
the tested retirement mechanism. They do not turn the two executions
into a Wi-Fi measurement of a future final APK.
[Original Wi-Fi receipt](../../../.scratch/p063-implementation/android-release-wifi-retirement/nokia-ggnamwc4/instrumentation.txt) ·
[Current public receipt](../../../.scratch/p063-implementation/android-release-public-wss/nokia-public-wss-n5yxmz0t/instrumentation.txt) ·
[Compiled method comparison](../../../.scratch/p063-implementation/wifi-recovery-carry-forward/method-receipt.txt)

The public WebSocket APK's test-only requester profile expires
2026-11-22 at 12:58:14 UTC. Ordinary pURL has no production profile or
admitted configuration. The current code requires exact profile
validity dates and a supported release configuration. A release
containing a bundled dated profile needs a new APK to renew or
replace it. B-1 requires current evidence but does not specify
the production interval or how to renew it. The diagnostic's
one-day window supplies no production renewal decision.
[Profile selection and expiry](../../../app/src/main/java/crypto/crab/app/purl/nym/NymRequesterPolicy.java#L27) ·
[Release configuration](../../../app/src/main/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java#L17) ·
[Diagnostic window](../../../.scratch/p063-implementation/android-release-public-wss/profile-window.json)

###### Production Nym availability decision

On 2026-11-22 the owner rejected a fixed expiration date in the production
app. The Nym release design must avoid a calendar cutoff baked into the APK
that disables the route. The one-day cutoff above belongs to the disposable
diagnostic. B-1 still requires current evidence for the selected requester
and resolution mode. The owner approved checking Nym's directory at Start
for the full address of the exact tested exit selected for that session.
The check can establish whether Nym still advertises the exit. The existing
B-1 controlled-dial evidence covers how pURL sends the target, and B-1
defines the trust placed in the public requester. The app uses the Nym
directory and needs no pURL server.

The owner agreed to pursue Entry and Exit preferences under Settings → Nym,
both defaulting to Automatic. Start shows the choices and offers an override
for the upcoming session. Each session keeps its selected entry and exit
until it stops, and edits to Settings apply to subsequent sessions.

Start with exit selection. Automatic and manual selection draw from the
same eligible exits for the selected resolver. The policy now accepts
multiple exact requester profiles per resolver. Start chooses one profile
and checks that same profile on acceptance. Entry selection follows using
the pinned SDK's gateway selection. Settings and the session override are
still to be implemented.
[Current requester policy](../../../app/src/main/java/crypto/crab/app/purl/nym/NymRequesterPolicy.java#L85) ·
[Exact requester startup](../../../app/src/main/nym/src/lib.rs#L49)

###### Inline Details for the B-1 sign-in confirmation

The approved inline Details design is implemented in the ordinary Visit and
Cleaning dialog. The collapsed view shows the canonical hostname, the sign-in
warning and the three actions. Expanding reveals the explanations under the
warning in the same dialog. At 200% text the content can scroll while all three
actions stay visible.

The ordinary debug build, JVM suite and lint passed. Three focused Android 11
emulator cases passed for native captures, exact Clean and Continue choices
after disclosure, and the existing decision lifetime and one-launch limit.
Captures cover English light mode at 100% and 200% for both themes and entry
screens. The owner explicitly approved the resulting implementation
previews before independent review.

[Native captures](../../../.scratch/p063-implementation/android-nym-action-previews/implemented-images/) ·
[Emulator results](../../../.scratch/p063-implementation/android-nym-action-previews/implemented-results.xml) ·
[Source hashes](../../../.scratch/p063-implementation/android-nym-action-previews/implemented-sources.sha256) ·
[APK hashes](../../../.scratch/p063-implementation/android-nym-action-previews/implemented-apks.sha256)

###### Independent inline Details review

Fresh-context Astra 6.2 high, run `/root/p063_inline_details_review`, returned
**APPROVE** for the bounded inline Details change on base
`f4331479e94579041bb7c2ffe44ed4395949640c` and source manifest SHA-256
`9f420cfb169ffc399c4e590778bcd5b55805b2e9bcf70e537094ef2434438add`.
All ten source and harness hashes and both APK hashes matched. The reviewer
verified the retained canonical-host agreement, exact Clean and Continue
dispatch, decision lifetime, duplicate activation, and the same-dialog
disclosure and action reachability in the three Android 11 cases. The
approval covers the implemented UI change and its recorded checks.

One optional documentation finding is verified. The shared Details helper
comment describes only the JavaScript dialog, while the sign-in confirmation
uses it to expand the text in place. The suggested correction is to document
that the caller supplies the click behavior. This comment is an optional
follow-up. The reviewed app source remains the same.
[Helper](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ViewerPresentation.java#L2658) ·
[Inline caller](../../../app/src/main/java/crypto/crab/app/purl/ui/NymOpenConfirmation.java#L157) ·
[Emulator results](../../../.scratch/p063-implementation/android-nym-action-previews/implemented-results.xml)

###### Exit selection and directory check implementation

Automatic Start now samples an eligible profile for the selected resolver
once per confirmation. The worker uses its original evidence ID and exact
requester. The approved directory check runs in native startup before the
SOCKS listener. It reuses the pinned SDK directory lookup and matches the
full requester address. It refuses an absent match without switching exits.
Production profile records have no calendar cutoff. Timed diagnostic
records still support reproducible evidence-rotation tests.

Fresh-context Astra 6.2 high run `/root/p063_exit_selection_review` returned
**REWORK** for the initial exit selector on base
`f4331479e94579041bb7c2ffe44ed4395949640c`, manifest SHA-256
`b636c85ec37ea9c7a684fb91ccce700c51d4d876cc2bac623fb9473a89d40125`.
Its medium finding was verified and corrected. Confirmation of an exit that
became ineligible already stopped startup. With another eligible exit
present, it now also reports the existing Start failure. The deterministic
Android 11 fixture passed the exact stale-confirmation sequence, including
the rendered refusal, no started controller or page load, and a fresh Start
confirmation while a second exit is eligible. The fixture supplies only a
controlled clock and two synthetic entries, and it never grants production
release admission.

The final offline debug build, lint, and all 35 focused Nym JVM tests passed.
The SDK test accepted only the exact listed requester and refused a different
requester with the same gateway. It used a scratch manifest with Tokio
test utilities enabled for the dependency's test build. The production
manifest and lock retain their pinned dependencies. The ordinary unsigned
ARM64-enabled release built offline. Its 33-library inventory and 16 KiB
ZIP alignment passed, and the packaged Nym bytes match Android's stripped
output. The APK excludes the test class and fixture clock.

The workstation example called the same SDK listing check against the
public Nym directory. The full requester address from the earlier Nokia
HTTPS/WSS acceptance result was still listed. The earlier Wi-Fi,
idle-data, and public HTTPS/WSS source overlays examined used the same
address. These results cover the one retained exit and workstation
lookup. A live Android Start using the new worker path, qualification
of another exit for the pool, and production release admission are
still open.
[Reviewer snapshot](../../../.scratch/p063-implementation/exit-selection/reviewed-files.sha256) ·
[Android regression](../../../.scratch/p063-implementation/exit-selection/android-confirmation/connected-results.xml) ·
[Final JVM results](../../../.scratch/p063-implementation/exit-selection/final-jvm/summary.txt) ·
[SDK test](../../../.scratch/p063-implementation/exit-selection/directory-rust-test-final.log) ·
[Final source hashes](../../../.scratch/p063-implementation/exit-selection/final-source-sha256.txt)
[Unsigned ARM64 build](../../../.scratch/p063-implementation/exit-selection/arm64-release-build.log) ·
[Release and JNI hashes](../../../.scratch/p063-implementation/exit-selection/release-apks.sha256) ·
[Workstation directory result](../../../.scratch/p063-implementation/exit-selection/directory-host-observation.txt)

Fresh-context Astra 6.2 high run `/root/p063_exit_directory_rereview`
returned **APPROVE** for this bounded change on the same base and final
manifest SHA-256
`4e47a2d820465e79d8cdbd10ec129ad12c37813d0f3eabc47bc3abc33796a31a`.
All 12 source hashes matched. It verified the exact selection, displayed
refusal, diagnostic-only clock windows, and directory match before SOCKS
listener creation. Its optional verification note is that the disposable
Android fixture retains the controller's production release gate, so the
fixture proves the displayed refusal and no controller or page. The source
proves the return before any controller start call. Ordinary admission,
current Android runtime coverage and Settings remain outside this approval.
[Early return](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java#L183) ·
[Directory before listener](../../../app/src/main/nym/src/lib.rs#L49)

The separately approved Nokia directory diagnostic passed on API 34 and
ARM64 in 13.434 seconds. The non-debuggable fixture admitted the previous
exact 4 KiB and WebView configuration and one retained Quad9 profile
without a calendar cutoff. Its ARM64 Nym library is byte-identical to the
ordinary unsigned release's packaged library. The actual viewer reached
Start readiness and separately loaded zecsite.org with scripts off, then
Stop retired the original route. The native implementation checks the
selected directory entry before SOCKS readiness. The runner verified
that both approved disposable packages were absent after cleanup.
[Instrumentation](../../../.scratch/p063-implementation/android-release-directory-start/nokia-directory-start-yw_lz286/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-directory-start/nokia-directory-start-yw_lz286/cleanup.txt) ·
[Exact APKs](../../../.scratch/p063-implementation/android-release-directory-start/apk-receipt.json)

The directory supplied a second candidate on a different gateway. Its
disposable acceptance pair passed offline manifest, permission, signer and
APK checks. The two pairs have identical instrumentation APKs and packaged
ARM64 Nym libraries. The only difference in their requester-policy source
is the exact exit and evidence ID. The separately approved second Nokia
test passed in 34.813 seconds on API 34 and ARM64. The viewer reached
Start readiness, loaded zecsite.org through Nym and Quad9 with scripts off,
and retired the route on Stop. The runner confirmed both disposable
packages were absent after cleanup. The two runs establish delivery for
two selected exits using their respective acceptance packages. Ordinary
release admission and Settings selection remain open.
[Second test APK receipt](../../../.scratch/p063-implementation/android-release-directory-start-second/apk-receipt.json) ·
[Instrumentation](../../../.scratch/p063-implementation/android-release-directory-start-second/nokia-directory-start-xw8v09dj/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-directory-start-second/nokia-directory-start-xw8v09dj/cleanup.txt)

###### Exit picker preview

An Android 11 emulator fixture rendered Settings and Start with two
example exits in Clear and Zorro at 100% and 200% text size. The fixture
saved example exit A in Settings and selected B for one session in Start
without changing the saved choice. One instrumentation test passed and
returned 20 native captures. At 200%, expanding even this short list
pushes most of the Start disclosure below the viewport. The owner raised
the potential for a much longer list. The short-list preview is design
evidence and grants no release admission, UI approval or reviewer gate.
[Preview instrumentation](../../../.scratch/p063-implementation/exit-picker-previews/connected-results.xml)

The next Android 11 preview uses one searchable full-screen picker with
Automatic and 36 synthetic exits. The Settings entry saves a default.
Change replaces the pending Start confirmation with the picker. Apply
returns to Start with the choice for that session, and Back returns with
the previous choice. The test scrolled to example exit 36 and saved it,
checked an empty search and a single match, applied example exit 27 to
Start and checked that the Settings default remained 36. It also checked
that the preview did not arm Load. The four English light-theme and text
size combinations passed and returned 20 captures. The active keyboard
and translated text were outside this preview run. Approval of the design
and the product implementation remain open.
[Long-list instrumentation](../../../.scratch/p063-implementation/exit-picker-previews/long-connected-results.xml)

###### Evidence carried forward after the directory check

The staged app and instrumentation APKs match the six recorded Nokia
receipts for Wi-Fi recovery, public WSS, logging, idle data and both exits.
The two exit-test APKs and the ordinary unsigned APK contain identical
ARM64 Nym library bytes. The four earlier runs share a different native
binary. Removing the new pre-connect listing check and its SDK patch from
the current inputs reproduces the earlier native source hashes. JNI
bindings, listener receipt, worker slot and numeric SOCKS patches match.

The public WSS and first exit builds also match 255 selected DEX methods
across the worker, network watcher, controller, HTTP adapter, DNS resolver,
renderer and native broker classes. The comparison resolves 63 generated
lambda pairs to matching method bodies. Requester configuration, Start
selection and the directory lookup have separate evidence from the two
new Start/Load/Stop runs. The earlier receipts still cover their measured
flows. They do not establish an ordinary release with its production
admission and picker in place, or provide a measured idle or logging
receipt for the added directory lookup.
[Audit script](../../../.scratch/p063-implementation/directory-release-continuity/audit.py) ·
[Audit result](../../../.scratch/p063-implementation/directory-release-continuity/receipt.txt)

###### Geographic exit grouping proposal

NymVPN Android groups gateways by country and can subdivide supported
countries by region. Its SDK gateway model supplies the city, region and
country. NymVPN core also has a SOCKS5 lookup that joins gateway locations
from its public VPN directory with network requester addresses from the
described-nodes directory by gateway identity. pURL's current pinned SOCKS5
discovery path consumes an optional operator-declared country from the
described-nodes directory. It does not supply a state or city.
[Android grouping](https://github.com/nymtech/nym-vpn-client/blob/74ce9ee4160ad75ccdb02e3856850b8bc6c9453d/nym-vpn-android/app/src/main/java/net/nymtech/nymvpn/ui/screens/server/ServerListBuilder.kt) ·
[SOCKS5 identity join](https://github.com/nymtech/nym-vpn-client/blob/74ce9ee4160ad75ccdb02e3856850b8bc6c9453d/nym-vpn-core/crates/nym-gateway-directory/src/gateway_client.rs#L376-L433) ·
[pURL discovery source](../../../.scratch/p063-implementation/exit-selection/native-directory.HRWLL0NN/source/nym-sdk-1.21.6/src/mixnet/socks5_discovery.rs#L128)

A workstation read of the public NymVPN directory matched both tested
Quad9 exits by gateway identity. It reported Sofia, Sofia-Capital,
Bulgaria for exit A and Lille, Hauts-de-France, France for exit B.
These are Nym's published gateway locations. The match serves a display
label and grants no routing or requester qualification. The current two
profiles can carry the verified labels locally as a proposed first version.
Each Start still checks the exact requester. The geographic mockup shows
Automatic followed by country and region headings, searchable exact exits,
and a Location unknown group if Nym supplies no matching location.
[Directory observation](../../../.scratch/p063-implementation/exit-picker-previews/nym-geography-observation.txt)

Before the grouping change, the keyboard-open preview passed in both themes
at 200% on the Android 11 emulator. A tap opened the keyboard, input filtered
to example exit 27, and the result and Apply were reachable above the
keyboard. Apply returned to Start and left Settings on exit 36.
[Keyboard instrumentation](../../../.scratch/p063-implementation/exit-picker-previews/keyboard-connected-results.xml)

The grouped Android 11 preview aligns the vertical centers of the title
and Back control in Clear and Zorro at both 100% and 200% text size.
The test measured their vertical centers within one pixel, searched by
country, region and exit label, and verified that the selected exit and
Apply were reachable above the open keyboard. Applying the session
choice returned to Start while retaining the saved default. It also
exercised the group for missing location metadata. The displayed names
and places in the preview are examples. The owner later approved the
implementation of this picker design.
[Grouped preview instrumentation](../../../.scratch/p063-implementation/exit-picker-previews/grouped-connected-results.xml)

###### Public directory refusal in the native transport

The earlier SDK unit test proved full-address matching in memory. A new
workstation check used the pinned, patched SDK and the ordinary native
transport sources against the public directory. Both tested full requester
addresses passed the lookup. A parseable variant on the first requester's
gateway with a different client identity returned NoGatewayAvailable.
Starting the ordinary transport with that variant returned NetworkDirectory
at the check preceding SOCKS client creation. The test exercised no web
destination. The production source snapshot, patched SDK sources and Cargo
lock matched a freshly prepared copy. The scratch manifest added rlib only
to link the workstation example. This verifies the native rejection path
on the workstation. The Android worker and its UI were outside this run.
[Native ordering](../../../app/src/main/nym/src/lib.rs#L49) ·
[Workstation example](../../../.scratch/p063-implementation/exit-selection/native-directory.HRWLL0NN/source/examples/check_unlisted_exit.rs) ·
[Observed result](../../../.scratch/p063-implementation/exit-selection/unlisted-exit-observation.txt)

The Android 16 emulator now verifies the same refusal through the actual
Settings picker and private worker. A disposable profile uses the exact
parseable but unlisted requester from the workstation check. A fresh
workstation lookup confirmed that the two real addresses are listed and
that the synthetic address is absent. The emulator APK contains the same
ARM64 Nym library as ordinary pURL.

The corrected test passed in 19.914 seconds. It saved the unlisted address
and confirmed Start, observed the original worker retire, and checked
Unavailable in the viewer and `sdk-directory` in the authenticated
diagnostic reply. Load stayed disabled and the WebView had no route
lease or page requests. An explicit fresh Start with the listed override
became Ready and stopped without Load. The saved choice remained the
unlisted test address. The first test incorrectly required the pre-Start
WebView object to be absent. The corrected test verifies its blocked
network state and lack of route authority. No production code changed.
No website was loaded, and the owned emulator stopped. This is also a
positive observation of the redacted failure receipt used in the staged
Nokia diagnostic.

[Directory preflight](../../../.scratch/p063-implementation/android-emulator-unlisted-exit/directory-preflight.txt) ·
[First test assertion](../../../.scratch/p063-implementation/android-emulator-unlisted-exit/first-results.xml) ·
[Passing Android test](../../../.scratch/p063-implementation/android-emulator-unlisted-exit/connected-results.xml) ·
[APK and test hashes](../../../.scratch/p063-implementation/android-emulator-unlisted-exit/apks-and-source.sha256)

###### Implemented exit picker

The owner approved implementation of the centered, searchable picker with
optional country and region headings. Settings saves an exact requester
or Automatic. Start's Change opens the same screen for the pending session.
Apply returns to the confirmation and preserves the Settings value. Back
preserves the pending choice. Leaving the viewer clears both pending windows
before dismissing them, so their callbacks cannot reopen a confirmation.
An unavailable saved exit disables confirmation until the user explicitly
chooses another exit or Automatic. Accepting Start still revalidates the
original exact profile and uses the existing directory lookup before SOCKS
startup. Country and region labels come from optional local profile metadata.
The picker sends no directory or destination traffic.
[Picker](../../../app/src/main/java/crypto/crab/app/purl/nym/NymExitPicker.java) ·
[Settings](../../../app/src/main/java/crypto/crab/app/purl/ui/SettingsActivity.java) ·
[Start selection](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java)

Debug assembly, focused JVM tests, lint and the Android 11 emulator test
passed for the preview fixture. The fixture uses the actual Settings,
picker and Start code with a disposable package, 36 example exits and
emulator-only admission. It verifies the centered title in both skins at
100% and 200%, country search and an active keyboard, Save, Apply, Back,
unavailable default recovery and leaving the viewer without starting a
worker or arming Load. The first run identified a conflict with the
framework message view ID when checking the disclosure. The corrected
layout gives the disclosure its own ID and the rerun verified Quad9 in
the actual text. The owner approved the resulting native screens in both
skins and text sizes before the fresh-context review started. The ordinary
requester and release registries remain empty.
[Instrumentation](../../../.scratch/p063-implementation/exit-picker-implemented/connected-results.xml) ·
[First attempt](../../../.scratch/p063-implementation/exit-picker-implemented/first-connected-results.xml) ·
[Source and fixture hashes](../../../.scratch/p063-implementation/exit-picker-implemented/source-sha256.txt) ·
[Preview APK hashes](../../../.scratch/p063-implementation/exit-picker-implemented/preview-apks.sha256)

Without the fixture, the ordinary debug APK built, Android instrumentation
compiled and all 43 focused Nym JVM tests passed. The installed-package
identity in the ordinary APK is crypto.crab.app.purl. Its DEX initializers
construct empty requester and release admission registries. The four shipped
locales supply matching format arguments for all 14 new strings. This run
does not add a production release profile or exercise destinations.
[Ordinary build](../../../.scratch/p063-implementation/exit-picker-implemented/ordinary-build.log) ·
[Ordinary package and admission](../../../.scratch/p063-implementation/exit-picker-implemented/ordinary-admission.txt)

###### Combined two-exit release candidate

A disposable, non-debuggable release candidate now packages the implemented
picker with both previously tested Quad9 requesters. Its profile overlay
uses the same full addresses and evidence IDs, with the verified published
Sofia and Lille labels. Its release overlay is limited to the previously
tested API 34, ARM64, 4 KiB and Google WebView configuration. Scripts and
native forms remain outside this acceptance method. The package checker
verified the two existing disposable IDs, permissions, signer, private
worker, profiles and ordinary network policy. The ARM64 Nym library bytes
match both earlier Nokia test APKs and the retained ordinary unsigned
release. All source checksums match. The ordinary source registries remain
empty and the independent review of the picker is still pending.

The candidate test saves the first exact exit in Settings, then verifies
its original controller profile and completes Start, Load of zecsite.org
and Stop. It selects the other exit with Change on a fresh Start and
exercises the same flow before checking the saved default again. Both
connections require explicit consent and Load. The prepared runner checks
only the two disposable packages and their instrumentation output before
removing those packages. Workstation checks did not access the phone.
[Candidate APK receipt](../../../.scratch/p063-implementation/android-release-picker-two-exits/apk-receipt.json) ·
[Candidate test](../../../.scratch/p063-implementation/android-release-picker-two-exits/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java) ·
[Candidate source hashes](../../../.scratch/p063-implementation/android-release-picker-two-exits/source-sha256.txt)

The first approved Nokia attempt failed before any route started. The test
used the class-only ActivityScenario launch, which resolved Settings in
the companion package. Both disposable packages were confirmed absent
after cleanup. The corrected companion supplies an explicit Intent built
from the target app context. The rebuilt app APK is byte-identical to the
first attempt. The companion hash changed while the package IDs and
permissions matched their first receipt. The corrected pair passed all
workstation package checks.
[First attempt](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-9m1l6_ls/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-9m1l6_ls/cleanup.txt)

The second approved attempt resolved the correct app package but still
failed before Start. Inspection of the packaged manifest showed Settings
was explicitly disabled by the acceptance overlay. Both packages were
absent after cleanup. The corrected diagnostic manifest enables Settings
inside the disposable app with exported=false. The verifier requires both
settings. The exact rebuilt release pair then passed its Android 11 x86_64
workstation preflight. It opened Settings in the non-debuggable target and
saved each exact exit through the real picker. Release admission refused
that emulator configuration as expected, so the preflight started no Nym
route. Both preflight APKs byte-match the staged phone test pair.
[Second attempt](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-_dmosoqt/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-_dmosoqt/cleanup.txt) ·
[Release Settings preflight](../../../.scratch/p063-implementation/android-release-picker-two-exits/settings-preflight-results.xml)

The third approved Nokia run passed Settings and reached an actual Nym
startup. The controller reported UNAVAILABLE, and the instrumentation
finished in 43.568 seconds. The method reused one helper for both exits
and recorded no per-exit marker. The controller's 100-second Start timer
reports START_TIMEOUT. The recorded UNAVAILABLE can also follow a local
ownership, binding, network, worker or coordinator failure, so the
receipt does not identify the exit or the failure source. Both disposable
packages were absent after cleanup.
The workstation recheck found both full addresses in Nym's public
directory. The revised disposable test emits separate progress receipts
for the saved exit and the session override. A diagnostic overlay carries
only a fixed failure-stage label in the authenticated worker reply and
reports it through the existing instrumentation. It adds no phone log or
file read and leaves production source untouched.
[Third attempt](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-q55ihqmt/instrumentation.txt) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-q55ihqmt/cleanup.txt) ·
[Workstation directory recheck](../../../.scratch/p063-implementation/android-release-picker-two-exits/workstation-directory-recheck.txt) ·
[Diagnostic overlay](../../../.scratch/p063-implementation/android-release-picker-two-exits/add-start-receipts.py)

Both exact exits passed a workstation-only startup and retirement check
using the production Rust transport source and patched SDK inputs. The
first returned its loopback listener in 1,347 ms and the second in 863 ms.
After Stop, the test could bind each original listener address again. The
check made no destination website request and provides no Android worker,
renderer, or page-load evidence.
[Workstation Start and Stop receipt](../../../.scratch/p063-implementation/android-release-picker-two-exits/workstation-two-exit-starts.txt)

A retained-APK comparison verified the hashes of the failed run and both
earlier passing single-exit runs. All three packaged the same ARM64 Nym
library and matched 168 selected DEX methods, including the controller,
private worker, network watcher, worker ownership, release admission and
local broker setup. The comparison matched 76 pairs of generated
callbacks. The combined profile overlay retains the same two exact
requester addresses and evidence IDs with Quad9, and the release
admission overlays are byte-identical. This rules out a change to the
matched startup methods or native library as the explanation for the
failure. The picker and Start UI changed, and the Android network,
directory and worker observations for the failed Start are still missing.
The retry identified each attempted exit before Start. Its stage report
would identify a worker refusal if the reply reached the controller.
[Comparison script](../../../.scratch/p063-implementation/android-release-picker-two-exits/audit-failed-start.py) ·
[Comparison receipt](../../../.scratch/p063-implementation/android-release-picker-two-exits/failed-start-comparison.txt) ·
[Controller failure paths](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L149)

A separate workstation Android test exercised Start and Stop for both
exits with no Load. The first APK offered x86_64 libraries but packaged
Nym only for ARM64, and the Android 16 emulator refused it at the
release admission assertion before Start. The corrected disposable APK
filters the packaged libraries to ARM64 for the emulator's native
bridge. The exact packaged Nym library bytes match the staged Nokia
APK. Requester policy, worker and controller sources, including the
redacted diagnostic overlay, match that candidate. The emulator has
its own exact Android 16, 4 KiB and Google WebView 694313738 admission
overlay.

The corrected test passed in 23.079 seconds. It saved the first exact
exit in Settings, started it and verified the original ready renderer
lease. Stop retired the original worker and renderer. It repeated the
sequence with the second exact exit selected for that session and
verified that the saved default remained the first. Both starts kept
the request counter at zero and the renderer unarmed, and neither
clicked Load. The runner stopped the owned emulator. USB discovery
was disabled. This proves the sequence on the disposable Android
emulator with Load left untouched.
[Initial refusal](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/first-results.xml) ·
[Passing instrumentation](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/connected-results.xml) ·
[Exact APKs](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/apk-receipt.txt)

A follow-up on the same Android 16 emulator passed the complete
two-exit Start, Load and Stop method in 34.945 seconds. The app APK is
byte-identical to the earlier Start and Stop build. The new companion
explicitly clicks Load for each selected exit. It requires the page at
`https://zecsite.org/` to report Loaded with a nonempty title, scripts
off, native WebView network loading blocked, and the matching Nym
renderer route admitting requests. It then verifies that Stop revokes
the route and reaches the retired controller state before starting the
other exit, and that the session override leaves the saved default
intact. The owned emulator stopped after the test. The run uses the
emulator-specific release gate described above.
[Full-flow instrumentation](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/load-connected-results.xml) ·
[Full-flow APKs](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/load-apk-receipt.txt)

###### Approved combined Nokia retry

The approved disposable build passed on API 34 ARM64 in 14.915
seconds. Its release check requires 4 KiB pages and Google WebView
version code 810305003. Instrumentation returned all four per-exit
receipts in order. It saved Sofia in Settings, started that exit,
loaded zecsite.org through Nym and Quad9, and retired the session.
Selecting Lille with Change repeated Start, Load and Stop for that
session, and the test verified Sofia remained the saved default.
Both loads used the scripts-off HTTP adapter. The runner read only
the two disposable packages' presence and instrumentation output,
then verified both packages were absent after cleanup. The earlier
Unavailable receipt still does not identify its cause. This pass
establishes the combined flow on the diagnostic configuration.

[Passing instrumentation](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-s9ecuacq/instrumentation.txt) ·
[Exact APK hashes](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-s9ecuacq/apk-receipt.json) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-picker-two-exits/nokia-picker-two-exits-s9ecuacq/cleanup.txt)

###### Public HTTPS and WebSocket through the session override

The owned Android 16 emulator passed a focused follow-up in 34.573
seconds. The disposable release overlay admits script networking for
its exact Google WebView 694313738 and 4 KiB configuration. The
production registry is unchanged. The tested app packages the same
ARM64 Nym library bytes as the current ordinary unsigned APK.

The test saves Sofia in Settings and selects Lille for the session.
It confirms Start and loads Postman Echo through the current adapter
with scripts off. After explicit JavaScript consent, scripts remain
disabled and native network loads blocked until explicit Reload.
The reloaded document verifies the fresh HTTPS marker, then checks
that the native WebSocket returns its separate marker while the
same original Nym worker and renderer lease remain current. Stop
revokes that route and proves retirement. The saved default stays
Sofia. The runner stops the USB-disabled emulator on completion.
This is a functional observation for the second exit and the exact
emulator provider. The public requester's actual dial and the Nokia
combined release result are outside this check.

[Passing instrumentation](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/public-wss-results.xml) ·
[APK and test hashes](../../../.scratch/p063-implementation/android-emulator-picker-two-exits/public-wss-apks-and-source.sha256)

###### Current ordinary release with the corrected exit picker

The ordinary unsigned package assembled offline and passed release lint
from the current worktree. The scratch Gradle init file only redirects
build output. Source hashes matched before and after the build. Offline
checks found the corrected picker and the exact 33-library inventory,
including all four existing app ABIs and Nym's ARM64 library. Its Nym
library is byte-identical to the staged Nokia diagnostic. ELF load and
APK ZIP alignment checks passed. The ordinary manifest and approved
network policy matched, the Nym worker remained private, and the
inspected diagnostic classes and receipt hooks were absent. No Android
device, signer or distribution workflow was used.

The compiled requester, B-13 release, native form and script-network
registries remain empty. B-1's controlled numeric dial, the separate
Nokia lifecycle, idle-data, logging and provider measurements, and the
combined emulator result retain their recorded scopes. This packaging
receipt establishes the ordinary artifact and its disabled admission.
It supplies no current ordinary ARM64 runtime receipt. B-13 allows
battery cost to be reported as unavailable, as in the existing Nokia
measurement.

[Packaging receipt](../../../.scratch/p063-implementation/ordinary-release-exit-picker/packaging.txt) ·
[Source hashes](../../../.scratch/p063-implementation/ordinary-release-exit-picker/source-sha256.txt) ·
[Build and lint](../../../.scratch/p063-implementation/ordinary-release-exit-picker/build.log)

The compiled-route comparison verified all three retained APK hashes
before inspection. The current ordinary APK matches 409 selected
method bodies from the passing emulator WebSocket APK and 410 from
the staged Nokia APK. Each comparison also matched 88 generated
callback class bodies. Matched code covers the exit picker and Visit,
Settings entry, WebView proxy installation and native network gating,
HTTP adapter, DNS resolver, native broker and worker retirement.
The differences in the compared methods are the configured test
profiles, release and script admission, the emulator ABI check, and
the diagnostic startup-stage reporting in the worker and controller.
All three APKs contain the same ARM64 Nym library. This establishes
which tested code is packaged in that ordinary build. The combined Nokia
retry exercised the disposable APK on the selected configuration.
That earlier ordinary APK kept B-13 release admission disabled.

[APK comparison](../../../.scratch/p063-implementation/ordinary-release-exit-picker/compiled-route-continuity.txt) ·
[Comparison script](../../../.scratch/p063-implementation/ordinary-release-exit-picker/compare-tested-route.py)

###### Retained Nokia renderer evidence for release admission

The combined adapter retry, earlier public WebSocket test, and the
controlled forms and script tests each use the same API 34, ARM64,
4 KiB and Google WebView 810305003 admission. The public WebSocket
test also uses the exact Quad9 requester now labeled Sofia.

The retained successful native-form and public WebSocket APKs each
match 29 selected method bodies and 13 generated callbacks from the
current ordinary unsigned APK. The comparison covers renderer
ownership, native load gating, form and script consent handlers,
the WebView SOCKS override, and the selected broker entry. It verified
the two phone APK pairs against their existing receipts before
inspection. This carries forward evidence for the measured controls
on that provider. The controlled form fixture, public WebSocket test
and two-exit retry enable different capability sets. They do not
establish a single ordinary APK with both capabilities admitted.

The current release record can use the proved two-exit adapter flow,
the separately scoped native provider results and the recorded
Wi-Fi, logging and idle-data runs. Keep the exact configuration
boundary. B-13 ordinary release admission and independent review of
the final picker remain open.

[Comparison script](../../../.scratch/p063-implementation/ordinary-release-exit-picker/compare-nokia-native-capabilities.py) ·
[Compiled method receipt](../../../.scratch/p063-implementation/ordinary-release-exit-picker/nokia-native-capability-continuity.txt) ·
[Controlled Nokia provider results](#approved-nokia-native-forms-and-secure-websocket-checks) ·
[Public Nokia WebSocket result](#public-https-and-native-websocket-on-the-same-nokia-nym-generation)

A follow-up used one Android 16 emulator APK with both native
capabilities available for Google WebView 694313738 and 4 KiB pages.
The native form cases and the script cases executed in separate
viewer sessions in the same instrumentation method. It passed in
41.286 seconds. Without form consent, the same native POST did not
reach the fixture. Form consent kept scripts off and delivered only
the freshly submitted exact body. The test refused cleartext and
mismatched-certificate form redirects. Script consent kept native
loads blocked until Reload, then the fixture observed the script
request and secure WebSocket upgrade. Missing document-start
support kept the script choice unavailable. Stop retired each
original generation.

The first fixture build used an outdated requester class and
failed to compile. The passing fixture uses the current policy
with a synthetic resolver profile and combines the existing test
endpoints. It has a local TLS and SOCKS substitute for native Nym.
The result covers control composition on one emulator APK.
The public network and ordinary ARM64 admission remain covered
only by their separately scoped evidence.

[Combined emulator result](../../../.scratch/p063-implementation/android-native-capabilities-together/connected-results.xml) ·
[Combined test](../../../.scratch/p063-implementation/android-native-capabilities-together/test/crypto/crab/app/purl/nym/NymCombinedCapabilitiesDeviceTest.java) ·
[APK hashes](../../../.scratch/p063-implementation/android-native-capabilities-together/apks.sha256)

###### Staged ordinary Nym admission candidate

An isolated unsigned build proposes the two exact Nokia-tested
Quad9 requester profiles and one ARM64 release configuration.
The three independent registries list API 34, 4 KiB and Google
WebView 810305003 for the adapter, consented native forms and
consented script networking. Each registry explicitly names that
configuration. A future browsing-only entry would grant neither
native capability. The two profiles use the approved Start-time
directory check and carry no calendar cutoff.

The candidate assembles and passes release lint and packaging for
the ordinary package name and manifest. The compiled registries,
both exact requester strings, the ARM64 Nym library, and all 33
native libraries passed offline verification. The Nym library
matches the Nokia diagnostic bytes. The scratch build overlays
only the two proposed admission classes and changes no runtime
transport, manifest or picker source. The patch applies cleanly
against the active pURL worktree. This unsigned candidate was
neither signed nor installed. The approved runtime results and
later source application are recorded below.

[Unapplied admission patch](../../../.scratch/p063-implementation/ordinary-nym-admission-candidate/candidate-admission.patch) ·
[Packaging receipt](../../../.scratch/p063-implementation/ordinary-nym-admission-candidate/packaging.txt) ·
[Source hashes](../../../.scratch/p063-implementation/ordinary-nym-admission-candidate/source-sha256.txt)

A locally test-signed copy of this candidate passed the unsupported
configuration check on the Android 16 x86_64 emulator. All shared APK
entries, including the manifest, DEX and native libraries, byte-match the
retained unsigned APK. The release JVM suite and lint passed. The
instrumented app had both requester profiles, displayed Nym as
Unavailable, disabled Start and Load, and kept the WebView blocked
and empty. The Visit screen still dispatched ordinary HTTPS to Direct
or Tor as selected and an eepsite to I2P. Instrumentation intercepted
those launches before any page request. The test runner stopped the
owned emulator. This is the B-13 unsupported-configuration observation
for this exact ART/WebView setup. Positive ordinary release operation
on the Nokia configuration is a separate check.

[Retained unsigned candidate](../../../.scratch/p063-implementation/ordinary-nym-admission-candidate/staged-unsigned.apk) ·
[Emulator result](../../../.scratch/p063-implementation/ordinary-nym-admission-candidate/emulator-check/connected-results.xml) ·
[Unsigned and test APK hashes](../../../.scratch/p063-implementation/ordinary-nym-admission-candidate/emulator-check/apks.sha256)

The supported-device test pair is staged for the same two disposable
package IDs. Its compiled requester policy, admission, picker, Visit,
native bridge, controller and worker match all 233 compared method
bodies in the unsigned ordinary candidate. The ARM64 library also
matches byte for byte. The test app uses the ordinary controller and
worker, without the earlier diagnostic startup-stage overlay.
The package verifier checks the two network permissions, the
non-debuggable target, private worker, shared test signer and the
ordinary network policy.

The focused method requires all three admission checks on the exact
Nokia configuration. It runs the two-exit Start, Load and Stop flow
with zecsite.org, opens and cancels the native form prompt, then
exercises explicit script consent, Reload, public HTTPS and WSS
echo, and original Stop. The runner accepts only all four per-exit
markers and four native-capability markers. It reads the two
disposable packages' presence and instrumentation output and
removes both. The approved result is recorded below.

[APKs and permissions](../../../.scratch/p063-implementation/android-release-admission-candidate/apk-receipt.json) ·
[Compiled-code comparison](../../../.scratch/p063-implementation/android-release-admission-candidate/admission-continuity.txt) ·
[Test method](../../../.scratch/p063-implementation/android-release-admission-candidate/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java) ·
[Scoped runner](../../../.scratch/p063-implementation/android-release-admission-candidate/run-nokia.py)

The workstation rehearsal passed that exact focused test method
on Android 16 in 104.678 seconds. The test companion DEX and the
packaged ARM64 Nym library byte-match the staged Nokia pair.
The emulator app changes the admission cell to API 36, 4 KiB and
Google WebView 694313738, and packages ARM64 for the x86_64
guest's native bridge. Both native capabilities are available in
the test. It loads zecsite.org through each selected exit, opens
and cancels the form prompt, and observes the HTTPS and WebSocket
echo markers after explicit script consent and Reload. It checks
original route retirement. The runner stopped the USB-disabled
emulator after the test.

[Rehearsal instrumentation](../../../.scratch/p063-implementation/android-emulator-admission-rehearsal/connected-results.xml) ·
[APK hashes](../../../.scratch/p063-implementation/android-emulator-admission-rehearsal/apks.sha256)

###### Approved supported-device release test

The separately approved Nokia test passed the exact staged pair in
76.381 seconds. The test requires release, native form and script
admission on API 34 ARM64, 4 KiB and Google WebView 810305003.
It returned all four per-exit and all four capability receipts.
Both exits loaded zecsite.org through their exact Nym and Quad9
sessions and then stopped. It opened and canceled the native form
confirmation. After explicit JavaScript consent and Reload, it
observed the HTTPS and native WSS echo markers and retired the
original route. The instrumented scope is form consent display
and cancellation. Actual form submission and refusal have the
separate controlled Nokia provider receipts above.

The verified app uses the proposed ordinary admission and the
ordinary worker and controller. It retains the disposable package
identity and manifest scope. Its 233 compared method bodies and
ARM64 library match the retained unsigned ordinary candidate.
The runner read only these packages' presence and instrumentation
output and confirmed they were absent after cleanup. This result
supplies the positive runtime check for the matched route on the
selected Nokia configuration. The final exit-label decision,
required preview approval, independent review and integration
remain open.

[Passing instrumentation](../../../.scratch/p063-implementation/android-release-admission-candidate/nokia-picker-two-exits-t0m68vkj/instrumentation.txt) ·
[Exact run APK hashes](../../../.scratch/p063-implementation/android-release-admission-candidate/nokia-picker-two-exits-t0m68vkj/apk-receipt.json) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-admission-candidate/nokia-picker-two-exits-t0m68vkj/cleanup.txt)

###### Ordinary Nym admission applied

The successful supported-device test made it possible to apply the
validated two-file admission patch in the existing P-063 worktree.
The source registers the exact Sofia and Lille Quad9 requesters
without a calendar cutoff. Browsing, native forms and script
networking each explicitly admit API 34 ARM64 with 4 KiB pages
and Google WebView 810305003. Nym still requires the packaged
native library and an eligible non-debuggable release. Other
configurations continue to show Nym as unavailable.

The ordinary unsigned build includes the admission from the ordinary
source tree with no test source overlay. It passed release lint,
35 focused Nym JVM cases, and the manifest, 33-library and native
alignment checks. Of 1,660 packaged entries, 1,656 byte-match the
staged unsigned candidate, including the compiled application code,
resources, manifest and ARM64 Nym library. The remaining four
raster libraries differ only in their GNU build IDs. The build is
unsigned. The picker label implementation and independent review
remain gated on the owner's decision and resulting previews.

[Ordinary APK packaging](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/packaging.txt) ·
[APK and JVM comparison](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/apk-continuity.txt) ·
[Source hashes](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/source-sha256.txt)

The updated unavailable-release regression also passed across
Activity recreation on the Android 16 x86_64 emulator. The test uses
the ordinary app with local test signing. Its shared ZIP entries
match the retained unsigned build byte for byte. It verified disabled
Start, Load and Stop, the blocked and empty WebView, and the same Tor
generation before and after the disallowed Nym visit. The emulator
stopped after the test.

[Recreation test](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/emulator-check/connected-results.xml) ·
[Test and unsigned APK hashes](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/emulator-check/apks.sha256)

The full ordinary JVM suite also passed with the applied admission
settings. Gradle reported 1384 tests, 0 failures, 0 errors, 0 skipped. The 22 release verifier tests
passed separately. These are workstation checks.

[Full JVM result](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/full-jvm-result.txt) ·
[Gradle log](../../../.scratch/p063-implementation/ordinary-nym-admission-applied/full-jvm.log)

###### Independent picker review

Fresh-context Astra 6.2 high, run `/root/p063_exit_picker_review`, returned
**REWORK** on base `f4331479e94579041bb7c2ffe44ed4395949640c` and manifest
SHA-256 `69f60c8f5687eda4a57b934677bb540ed78612898db08b44934c6e1d8e6f72b2`.
Its 22 source and fixture hashes and both preview APK hashes matched. It
verified pending consent, exact Start selection and worker admission. The
review covered the approved picker and Start UI. Ordinary release
enablement was outside this gate.

Both medium findings were reproduced from the code and fixture inputs.

- The four profiles without a place shared the first eight characters of
  their requester strings. The picker displayed and searched one identical
  label for all four and used it in the selected summary. The correction
  gives unnamed exits and duplicate city names a distinct number based on
  their place in the configured resolver pool. The number stays stable if
  a different exit becomes temporarily unavailable. Selection and saved
  preferences still use the full requester address.
- Android's checked-row template gives the row a fixed layout height, and
  ListView measures a positive height exactly. Changing the text's minimum
  and single-line flags did not change that layout parameter. The correction
  uses wrap-content height and retains the 52 dp minimum touch target.

The corrected emulator run passed the original picker flows in both skins
and text scales. On a 360 dp viewport at 200%, it found and read all four
unnamed exits separately, measured the last line of each long checked row
against its padded bounds after scrolling, and saved the exact request for
Exit 35. Start showed that saved label on the normal-width emulator. An
earlier emulator attempt required both long rows to fit at once, then a
later attempt stalled when opening the viewer at the temporary narrow
density after the row checks. The final test separates row geometry from
normal-width Start, so it does not claim a narrow-viewer launch result.
The corrected previews have been shown for owner approval before re-review.
[Corrected instrumentation](../../../.scratch/p063-implementation/exit-picker-implemented/rework-connected-results.xml) ·
[Corrected source hashes](../../../.scratch/p063-implementation/exit-picker-implemented/rework-source-sha256.txt) ·
[Corrected preview APK hashes](../../../.scratch/p063-implementation/exit-picker-implemented/rework-preview-apks.sha256)

###### Exit labels without order numbers

The owner questioned whether order numbers were useful. The existing
picker adds them to duplicate city names and unnamed exits. A disposable
Android 11 preview instead shows a short identifier on the second line
for these cases. The example keeps the same country and region grouping.
The identifiers are synthetic display examples. The current product
source and exact requester selection are outside this preview change.

One emulator case passed and produced eight native captures in English
light mode, covering duplicate and unnamed exits in Clear and Zorro at
100% and 200%. The test checked that a wrapped duplicate label ends with
its identifier, and that the row exposes the complete label to Android
accessibility. At 200%, the remaining results are reachable by scrolling
above Save. Implementation of the proposed labels awaits the owner's
decision.

[Native captures](../../../.scratch/p063-implementation/exit-picker-label-preview/images/) ·
[Emulator result](../../../.scratch/p063-implementation/exit-picker-label-preview/connected-results.xml)

###### Implemented short exit IDs

The owner approved replacing order numbers with short IDs on unnamed
exits and duplicate city names. The picker shows the ID below the name
and accepts it as a search term. Shared-name and unnamed summaries also
show the ID. Unique city names keep their existing label. Country and
region headings use the existing location metadata.

The display ID uses at least six uppercase hexadecimal characters from
the SHA-256 digest of the exact requester. It expands when a prefix
collides within the resolver's configured pool. The comparison includes
temporarily ineligible profiles, so an exit leaving the eligible list
does not shorten another exit's ID. Settings and the pending session
continue to use the full requester.
[Picker](../../../app/src/main/java/crypto/crab/app/purl/nym/NymExitPicker.java) ·
[Requester policy](../../../app/src/main/java/crypto/crab/app/purl/nym/NymRequesterPolicy.java) ·
[Collision regression](../../../app/src/test/java/crypto/crab/app/purl/nym/NymRequesterPolicyTest.java)

The ordinary debug build, lint and 36 focused Nym JVM cases passed. The
Android 11 preview used the production picker with a disposable pool of
38 examples. Its preview case passed in Clear and Zorro at 100% and
200% text. The first narrow-screen check expected the first long Zorro
row to be fully visible before scrolling. The focused retry scrolled
each row into view and confirmed complete IDs and a reachable Save at
200% and at most 360 dp, plus exact requester persistence and the
Settings and Start summaries. That correction was confined to the
fixture. The production source hashes matched across both runs.
Independent review awaits approval of the implemented previews.

[Native captures](../../../.scratch/p063-implementation/exit-picker-short-ids/images/) ·
[Preview results and initial narrow check](../../../.scratch/p063-implementation/exit-picker-short-ids/first-connected-results.xml) ·
[Passing narrow retry](../../../.scratch/p063-implementation/exit-picker-short-ids/narrow-connected-results.xml) ·
[Ordinary checks](../../../.scratch/p063-implementation/exit-picker-short-ids/ordinary-verification.log) ·
[Source hashes](../../../.scratch/p063-implementation/exit-picker-short-ids/source-sha256.txt)

###### Ordinary unsigned release with short exit IDs

The ordinary unsigned APK built offline from the same picker sources
shown in the native previews. Release lint, all 1,385 JVM tests and all
22 release-verifier tests passed. The APK contains the short-ID code and
the new string resources and excludes the preview's example exits and
test class. The compiled manifest byte-matches the preceding ordinary
release. The native inventory has the expected 33 entries. The ARM64
Nym JNI bytes also match the retained Nokia acceptance APK. The four
raster libraries differ from the preceding ordinary release only in
their GNU build IDs.

The compiled admission still lists API 34 ARM64, 4 KiB and Google
WebView 810305003 for the same three capabilities. The two Quad9
requester entries still have no calendar cutoff. These are workstation
build and packaging results. The Nokia runtime receipts above retain
their tested APK identities. The new unsigned APK was not installed
or distributed. The resulting short-ID previews still await owner
approval before independent review and local integration.

[Release build and lint](../../../.scratch/p063-implementation/ordinary-nym-short-ids/build.log) ·
[APK packaging and admission](../../../.scratch/p063-implementation/ordinary-nym-short-ids/packaging.txt) ·
[Source and APK continuity and JVM counts](../../../.scratch/p063-implementation/ordinary-nym-short-ids/release-comparison.txt) ·
[Verifier tests](../../../.scratch/p063-implementation/ordinary-nym-short-ids/verifier-unit-tests.txt) ·
[Source hashes](../../../.scratch/p063-implementation/ordinary-nym-short-ids/source-sha256.txt)

###### Local integration rehearsal after the short-ID change

The complete candidate snapshot before this record covers 203 pURL
paths, including new files. Applying it to committed main
`b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d` in a temporary Git index
produced the identical Git tree. The main checkout has uncommitted
overlap in only the P-061 draft and generated planning index. A scratch
board regenerated twice with identical output, preserved main's text
outside the generated section, and listed P-060, P-061 and P-063 once
each. The main checkout was read only. Its status remained identical.
The full snapshot's 30 whitespace diagnostics point to blank context
lines in the Nym dependency patches, including one final context line.

This rehearsal supplies application and overlap evidence. The short-ID
previews still require owner approval before independent review. Local
integration remains pending.

[Rehearsal receipt](../../../.scratch/p063-implementation/integration-preflight/short-ids-0atmwR/integration-receipt.txt) ·
[Reconciled board preview](../../../.scratch/p063-implementation/integration-preflight/short-ids-0atmwR/reconciled-board/docs/plan/README.md)

###### Approval of the implemented short-ID previews

The owner approved the implemented Clear and Zorro picker previews at
100% and 200% and requested independent Astra 6.2 high review. The
worktree's picker sources still match the preview and ordinary release
source receipts.

###### Independent short-ID picker re-review

Fresh-context Astra 6.2 high, run `/root/p063_short_id_review`,
returned **APPROVE** for the bounded picker revision. It verified all
23 source and fixture entries and three retained APKs on base
`f4331479e94579041bb7c2ffe44ed4395949640c`. The reviewed manifest
SHA-256 is `f963c57d43a813d19b1401fa48d1ad72c55973ee39b5f257833dceebe6c3c314`.

- **Indistinguishable rows resolved.** Eligible unnamed exits and
  duplicate city names have searchable IDs derived from the full
  requester. The collision case distinguishes both IDs after order or
  eligibility changes. In the device fixture, four distinct unnamed IDs
  found four exact rows with full accessibility text. Saving the example
  ID retained the full requester and the same label in Settings and Start.
  [Label and search](../../../app/src/main/java/crypto/crab/app/purl/nym/NymExitPicker.java#L94) ·
  [Collision case](../../../app/src/test/java/crypto/crab/app/purl/nym/NymRequesterPolicyTest.java#L98) ·
  [Device assertions](../../../.scratch/p063-implementation/exit-picker-short-ids/test/crypto/crab/app/purl/nym/NymExitPickerImplementationDeviceTest.java#L169)
- **Clipped long rows resolved.** The adapter sets wrap-content height
  and a 52 dp minimum on each bind. The passing retry scrolled each
  long row into full view at 200% and at most 360 dp in both skins, then
  checked the final ID, ellipsis, padded text bounds and Save visibility.
  [Row binding](../../../app/src/main/java/crypto/crab/app/purl/nym/NymExitPicker.java#L288) ·
  [Passing retry](../../../.scratch/p063-implementation/exit-picker-short-ids/narrow-connected-results.xml)

The reviewer found no remaining required picker check. It traced the full
requester from Settings and session choice through explicit Start
revalidation and the worker handoff. It independently counted the 1,385
passing JVM cases and checked the release DEX for the short-ID method and
fixture exclusion. Current runtime results cover the disposable Android
11 picker fixture. The unsigned APK has offline verification, and the
earlier Nokia results apply to their original APKs. Broader P-063 release
acceptance and local integration remain open.

[Reviewed source manifest](../../../.scratch/p063-implementation/exit-picker-short-ids/review/reviewed-source-sha256.txt) ·
[Retained APK checksums](../../../.scratch/p063-implementation/exit-picker-short-ids/review/retained-apks.sha256) ·
[Ordinary release comparison](../../../.scratch/p063-implementation/ordinary-nym-short-ids/release-comparison.txt)

###### Entry gateway picker proposal

The next proposal applies the approved exit-picker design to the entry
gateway. Settings presents Nym entry and Nym exit as separate rows.
Start shows both choices with separate Change actions. The picker shows
the scope of the change, puts Automatic first and selects it by default.
A Settings choice sets the default for new sessions. A Start choice
applies to the pending session. The planned route keeps both choices
fixed after Start. The sample list demonstrates location headings and
distinct short IDs for identical city labels.

The separate Android 11 preview package reuses the existing picker
layout, Settings row, and Start confirmation with synthetic gateway
data. One test passed and captured all three surfaces in Clear and
Zorro at 100% and 200%. It checked that both Settings labels align and
are visible, that Automatic is selected, and that Apply, Start and
Cancel remain fully visible. The first attempt hit an Android 11
screenshot-helper API mismatch. A subsequent passing capture showed
that the injected Settings row needed to follow Clear's existing
large-text icon rule. The final fixture does that and verifies the
alignment. The production source hashes match the previous release
and reviewed exit picker. This preview starts no worker and supplies
no entry-gateway traffic evidence. Implementation awaits approval.

[Native captures](../../../.scratch/p063-implementation/entry-picker-proposal/images/) ·
[Passing preview receipt](../../../.scratch/p063-implementation/entry-picker-proposal/connected-results.xml) ·
[Fixture](../../../.scratch/p063-implementation/entry-picker-proposal/test/crypto/crab/app/purl/nym/NymEntryPickerPreviewTest.java)

###### Entry gateway implementation evidence

The pinned SDK already has separate entry and exit inputs. pURL's
`Transport::start` first checks the selected exit's full requester
address against the directory, then calls `Socks5MixnetClient::connect_with`.
That helper resolves the requester, sets it in the SOCKS configuration,
and builds an ephemeral client. `MixnetClientBuilder::request_gateway`
sets a separate entry identity before building. The builder passes that
identity into the selection specification. Client core parses the full
base58 identity and reports an error when it is absent from the available
gateways. The connected SOCKS client's `nym_address` exposes the entry
identity, and its existing listener receipt provides separate bind proof.

The planned handoff carries an optional exact entry identity alongside
the exit evidence ID from pending Start through the existing private
worker and JNI. Automatic leaves the entry identity unset so the existing
SDK selection runs. Manual Start requests the exact identity and verifies
the connected identity before readiness. An invalid or unavailable manual
choice must use the existing failure and retirement path. Keep the
original listener and proxy lease requirements and the separate explicit
Load. Use the full identity for selection and the short ID for display.
Verification needs the automatic path, an exact manual success and an
unavailable manual choice, plus saved defaults, one-session override and
Stop. An existing exit receipt cannot establish a new entry selection.

The entry list source must use entry-capable candidates, rather than the
exit requester directory. SDK 1.21.6 already retrieves and filters entry
candidates in `gateways_for_init`. Its returned `RoutingNode` contains
entry capabilities and the full identity but carries no location.
The described-node schema supplies an optional two-letter country code.
The inspected schema supplies no state or city. The preview's country,
state and city examples show layout only. Use geographic labels only
where verified metadata is available. Select the list refresh and cache
behavior before wiring a new directory lookup into Settings or the
Start picker. This entry planning record changes no approved product
SPEC or production sources.

[Existing Start and exit directory check](../../../app/src/main/nym/src/lib.rs#L49) ·
[Parent Start message](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L231) ·
[Worker native handoff](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L152) ·
[SDK build and connected address](../../../.scratch/p063-implementation/ordinary-nym-short-ids/app-build/purlNymNative/nym-sdk-1.21.6/src/mixnet/socks5_client.rs#L140) ·
[SDK explicit entry selection](../../../.scratch/p063-implementation/ordinary-nym-short-ids/app-build/purlNymNative/nym-sdk-1.21.6/src/mixnet/client.rs#L238) ·
[Discovery and identity validation](../../../.scratch/p063-implementation/cargo/registry/src/index.crates.io-1949cf8c6b5b557f/nym-client-core-1.21.6/src/init/helpers.rs#L136) ·
[Location model](../../../.scratch/p063-implementation/cargo/registry/src/index.crates.io-1949cf8c6b5b557f/nym-api-requests-1.21.6/src/models/described/v3.rs#L252)

###### Release evidence to carry forward after Entry

The approved exit-picker source and current unsigned release fingerprints
still match the worktree. The following evidence is available before
adding Entry. Each result applies to its recorded artifact, environment
and assertions. Reuse it where the final diff and artifact comparison
preserve the measured path.

| Acceptance area | Verified evidence available now |
|---|---|
| Exact route and public delivery | The staged Nokia build on the admitted API 34 ARM64/4 KiB/Google WebView cell passed both exact exit selections, HTTPS Load and Stop. One session also exercised form-prompt cancellation, consented Reload and independent HTTPS and WSS echo receipts. [Nokia result](#approved-supported-device-release-test) |
| Resolver and public destination policy | The controlled socket checks proved numeric encoding and dial. The named resolver code and Android DNS alias checks exercise app-managed admission. The Nokia public delivery is through Quad9. The public requester remains trusted to honor the number under B-1. [Numeric dial](#app-managed-numeric-broker-and-local-dial-evidence) · [Alias refusal](#android-dns-alias-regression) |
| Worker ownership, no replay and recovery | Eight owned Android cases passed for no bind on pre-start network loss, original zero/one-Start, abandoned binding, parent death and original worker retirement. Three current controlled recovery/debugger cases passed. The approved physical Wi-Fi episode supplies the actual network-loss case and its receipt comparison identifies the measured code. [Worker cases](#current-worker-ownership-and-provider-refusal) · [Recovery cases](#current-controlled-recovery-and-debugger-check) · [Physical Wi-Fi continuity](#wi-fi-recovery-evidence-continuity-and-production-qualification) |
| Native and archive paths | Four controlled native-form cases, one service-worker fetch and both archive capture/child cases passed in their recorded cells. The separate controlled Nokia form and WebSocket evidence covers the selected handset's provider. [WebView forms](#current-standard-webview-native-forms-regression) · [Nokia forms](#approved-nokia-native-forms-and-secure-websocket-checks) · [Service worker](#controlled-webview-service-worker-fetch) · [Archive](#current-b-4-capture-and-imported-archive-child-checks) |
| Privacy and resource observations | The scoped Nokia logging run observed both process controls and omitted the synthetic request value. The idle-data receipt measures one ready window and reports battery cost as unavailable. The accepted B-13 disclosure retains the limits on DNS hints and platform services. [Logging](#approved-nokia-logging-and-idle-data-checks) · [Idle data](#corrected-nokia-idle-data-result-and-ordinary-release) · [B-13](../../SPEC.md#b-13-shared-viewer-route-and-network-status) |
| Existing routes and release package | The fixed-route and other-route regression cases, unsupported-release recreation test, unsigned package with 33 native entries, 1,385 JVM tests and 22 verifier tests supply baseline evidence. [Route regressions](#route-conflict-and-fixed-entry-regression-checks) · [Unsupported release](#ordinary-nym-admission-applied) · [Current packaging](#ordinary-unsigned-release-with-short-exit-ids) |

The Entry preview receipt establishes layout only. The changed Start
handoff needs focused evidence of preserved Automatic behavior, exact
manual gateway identity, unavailable manual choice refusal, persisted
default, session override and original Stop. Once implementation exists,
compare the affected worker, native library and app artifact with the
earlier receipts to identify which existing cases need repetition.
A distinct connected configuration needs its own B-13 qualification.
The final UI, complete independent review and local integration remain
pending. No checklist item is closed based on the preview.

###### Nested Nym Mixnet Settings proposal

The owner asked about grouping Entry and Exit under one Nym Mixnet
Settings destination, and requested the Zorro portrait with its
role-appropriate backdrop and speech bubble. This revision has a
single Settings row and a dedicated page with two saved defaults.
The introductory text explains where pURL joins Nym and where traffic
leaves it for the website. Clear shows the same explanation as app
text. Zorro uses the route guide's calm portrait, a round muted
parchment backdrop for neutral guidance, and the tip bubble. At
200% the portrait stacks above the message and the tail points up.
Both Entry and Exit show Automatic in the fresh preview.

The disposable Android 11 fixture passed and exported ten screenshots.
The Settings row and dedicated page were captured in both skins at
100% and 200%. The Zorro page was also captured in dark appearance at
both sizes. Both preference rows were fully visible with at least
48 dp touch targets in the tested page. The production release source
fingerprint still matches. This updates the proposal and awaits
approval before implementation.

[Native captures](../../../.scratch/p063-implementation/nym-mixnet-settings-proposal/images/) ·
[Preview test receipt](../../../.scratch/p063-implementation/nym-mixnet-settings-proposal/connected-results.xml) ·
[Existing guide portrait and bubble](../../../app/src/main/res/layout/e_guide_page_routes.xml#L3)

###### Clear styling for the Nym Mixnet Settings proposal

The owner requested a closer match to Clear. The revised dedicated
page uses the existing Clear card style and primary-soft color for
the neutral explanation, like the I2P Names guidance. Entry and Exit
use the existing Settings titles, secondary status text, and chevrons
in one outlined card with a divider. The information icon makes room
for the full text width at 200%.

The separate Android 11 preview case passed. It captured Clear in
light and dark appearance at 100% and 200%, checked the complete
explanation and both rows' visibility, and checked minimum 48 dp
touch targets. This revision covers the Clear page. The Zorro proposal
above supplies its counterpart. The production source fingerprint
still matches the previous release. Implementation awaits approval.

[Native Clear captures](../../../.scratch/p063-implementation/nym-mixnet-clear-proposal/images/) ·
[Preview receipt](../../../.scratch/p063-implementation/nym-mixnet-clear-proposal/connected-results.xml) ·
[Clear preview layout](../../../.scratch/p063-implementation/nym-mixnet-clear-proposal/res/layout/preview_nym_clear_card_page.xml)

###### Entry gateway and Nym Mixnet Settings implementation

The owner approved the revised nested Settings screens and selected
an entry-directory fetch when opening Entry. Settings now opens a
private Nym Mixnet activity. The approved Clear cards and Zorro
guidance introduce the Entry and Exit defaults. Both default to
Automatic. Start shows the two choices and supplies separate scoped
pickers for the pending session. Changing Entry preserves the chosen
exit and its resolver qualification.

Entry and Exit share the same themed selection, search, grouped
headings, checked rows and save/apply controls. Opening Entry starts
a bounded directory lookup. It reuses the pinned SDK's entry candidate
selection and joins any described country by the exact gateway
identity. A missing description leaves the candidate selectable under
Location unknown. Country is the available geographic field in the
pinned schema. The implemented entry rows use a short searchable ID
and the full saved gateway identity. Automatic is available while
loading or when directory fetch fails. Opening Settings and simply
opening Start do not trigger the picker lookup.

The confirmed gateway travels through the existing Start Binder
command to the private worker. Automatic uses the original native
Start path. Manual uses the SDK's exact gateway request and compares
the connected gateway before retaining a readiness witness. Missing
manual gateways fail and retire through the existing worker path.
The exact exit directory check, listener proof, and separate explicit
Load remain required.

The unsigned ordinary release compiled the updated ARM64 JNI and
both Entry JNI symbols. Release lint, all 1,387 JVM cases and all 22
release-verifier tests passed. The 33-library packaging check and
16 KiB ELF and archive alignment passed. The unexported Nym Mixnet
Settings Activity is the only manifest addition. The new artifact
has no live manual-gateway receipt. Earlier Nokia receipts retain
their original APK identities. No phone was accessed for this work.

[Settings owner](../../../app/src/main/java/crypto/crab/app/purl/nym/NymMixnetSettingsActivity.java) ·
[Entry picker](../../../app/src/main/java/crypto/crab/app/purl/nym/NymEntryPicker.java) ·
[Entry catalog](../../../app/src/main/java/crypto/crab/app/purl/nym/NymEntryCatalog.java) ·
[Start confirmation](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitActivity.java#L156) ·
[Worker handoff](../../../app/src/main/java/crypto/crab/app/purl/nym/NymWorkerService.java#L112) ·
[Native attestation](../../../app/src/main/nym/src/lib.rs#L54) ·
[Ordinary release build](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/build.log) ·
[Packaging receipt](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/packaging.txt)

The Android 11 preview fixture passed against the implemented
Settings screens, shared picker and confirmation. It captured
Settings, Mixnet, Entry and Start in Clear and Zorro at 100% and
200%. It observed no picker fetch on opening Settings, the Mixnet
page or Start. Opening Entry fetched the controlled list once. It
verified the exact saved manual identity, a session-only override
that preserved the saved default and exit, and Automatic being
selectable after a controlled directory failure. No worker started
from these picker actions. The initial fixture used an Android 31
future helper and the first device run read the confirmation before
the asynchronous dismissal callback. The passing fixture uses an
Android 11-compatible helper and waits for the callback. Both fixes
were limited to the fixture.

The previews use controlled gateway identities and emulator-only
release admission. Real Automatic and selected-gateway Start/Load/Stop
on the updated ARM64 release remain pending. The implemented previews
await visual approval before independent review.

[Implemented native captures](../../../.scratch/p063-implementation/entry-picker-implemented/images/) ·
[Device receipt](../../../.scratch/p063-implementation/entry-picker-implemented/connected-results.xml) ·
[Ordinary verification counts](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/verification-counts.txt) ·
[Ordinary source hashes](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/source-sha256.txt)

###### Zorro panel proposal for Nym Mixnet defaults

The owner flagged the flat Entry and Exit rows in the implemented
Zorro Settings page. The proposed layout groups both in one existing
Zorro panel with the same thin ink divider used in Settings. Both rows
keep their visible value, chevron and full touch target. The portrait
and guidance bubble remain above the panel.

The isolated Android 11 preview compared the panel with the current
implementation at 100% and 200% and captured the proposed layout in
dark appearance as well. The test verified both rows and the divider
were visible in each capture, both rows were clickable, and each
target measured at least 48 dp. The ordinary Entry release source
fingerprint still matches. The panel preview awaits approval for
implementation.

[Preview overlay](../../../.scratch/p063-implementation/nym-mixnet-zorro-panel-proposal/res/layout/e_nym_mixnet_settings_activity.xml) ·
[Native captures](../../../.scratch/p063-implementation/nym-mixnet-zorro-panel-proposal/images/) ·
[Preview receipt](../../../.scratch/p063-implementation/nym-mixnet-zorro-panel-proposal/connected-results.xml)

###### Prepared ARM64 Entry acceptance test

The disposable non-debuggable app and same-signed instrumentation
companion built offline from the current Entry sources. They use the
ordinary requester and release-admission code. Their app's ARM64 Nym
library byte-matches the retained unsigned ordinary release. Offline
checks confirmed the two intended package IDs, exact permissions,
the private worker, and the existing compiled network policy. The
runner's local receipt check passed.

The staged method exercises three ordered cases. Automatic uses a
fresh Start, explicit Load of zecsite.org through Quad9, and Stop. The
manual case opens the actual Entry picker, selects one listed gateway
for that session, and requires the full selected identity in the new
controller and the original worker's readiness before explicit Load
and Stop. The native manual path compares the connected gateway
before reporting readiness. The unavailable case first establishes
the locally generated public identity is absent from the observed
catalog, then requires the manual failure and retirement with Load
unarmed. The runner accepts only all three fixed receipts in order
and checks both disposable package IDs are absent after cleanup.

This is a prepared test pair. Neither APK was installed. A new
Nokia run needs specific approval for this pair and its use of Nym's
directory, Quad9 and zecsite.org. The Zorro panel has its separate
preview approval gate.

[Target and companion receipt](../../../.scratch/p063-implementation/android-release-entry-acceptance/apk-receipt.json) ·
[Source and fixture hashes](../../../.scratch/p063-implementation/android-release-entry-acceptance/source-sha256.txt) ·
[Acceptance method](../../../.scratch/p063-implementation/android-release-entry-acceptance/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L56) ·
[Offline build](../../../.scratch/p063-implementation/android-release-entry-acceptance/build.log)

###### Integration rehearsal with Entry

The rehearsal snapshot before this record includes 222 pURL paths,
19 more than the short-ID rehearsal. It includes the Entry code,
native catalog patch, and both Mixnet Settings layouts. Applying
the complete snapshot to committed main in a temporary Git index
produced the same tree. The main checkout status was byte-identical
before and after. The only overlaps are still the local P-061 draft
and the generated planning index. Git's 32 whitespace diagnostics
are confined to unified patch sources. The ordinary Entry source
fingerprint still matches. This is preparation for local integration.
The proposed Zorro frame and live ARM64 Entry acceptance remain open.

[Rehearsal receipt](../../../.scratch/p063-implementation/integration-preflight/entry-Ldqojx/integration-receipt.txt)

###### Zorro Entry and Exit selection comparison

The implemented pickers both use `NymNodePicker` and the same Zorro
layout and checked-row adapter. A focused Android 11 test opened
each picker from the Mixnet page, selected the first manual row and
captured the selected state at 100% and 200%. At each size it verified
equal search and Save geometry, row minimum height, text size and
checkmark tint. It also verified each selected row and Save were
fully visible. The Exit list scrolls to the remaining rows at 200%.

The Entry list in these captures uses controlled country and ID data.
The Exit list uses the configured Sofia and Lille profiles. This is
a current visual comparison. The Settings panel remains a separate
proposal. The production source fingerprint still matches.

[Shared picker](../../../app/src/main/java/crypto/crab/app/purl/nym/NymNodePicker.java#L54) ·
[Comparison screenshots](../../../.scratch/p063-implementation/entry-picker-implemented/picker-comparison/images/) ·
[Passing comparison test](../../../.scratch/p063-implementation/entry-picker-implemented/picker-comparison/connected-results.xml)

###### Unsupported Android 16 release check with Entry

The non-debuggable release passed the focused refusal test on the
isolated Android 16 x86_64 emulator. Before and after recreation,
Nym's Start, Load and Stop controls were disabled and the empty
WebView had network loads blocked. The test observed no Nym or I2P
worker and no change to Tor's state or generation. Release assembly,
JVM tests and lint passed before the emulator started. The runner
stopped the emulator after the single passing device case.

The locally signed test APK matches 1,663 of 1,667 unsigned release
payload entries byte for byte, including the manifest, DEX and Nym
JNI. The other four entries differ only in the 20-byte GNU build ID
of the raster libraries. This check covers refusal on the unsupported
emulator configuration. The live ARM64 Entry check is still pending.
No phone was accessed.

[Test method](../../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NymVisitEntryDeviceTest.java#L60) ·
[Device receipt](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/emulator-check/connected-results.xml) ·
[APK continuity](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/emulator-check/artifact-continuity.txt) ·
[APK hashes](../../../.scratch/p063-implementation/ordinary-nym-entry-implementation/emulator-check/apks.sha256)

###### Implemented Zorro Mixnet Settings frame

The owner approved implementing the framed rows. The Zorro layout
now uses its existing panel style and ink divider for Entry and Exit.
The Android 11 fixture renders the production layout without a
resource overlay. Its one case passed for Clear light and Zorro light
and dark, each at 100% and 200%. Both rows were fully visible and
clickable with targets of at least 48 dp. The Clear screenshots
matched its previous screen and the Zorro screenshots matched the
approved proposal pixel for pixel below the system status bar. The
resulting previews were presented for approval before review.

[Zorro layout](../../../app/src/main/res/layout/e_nym_mixnet_settings_activity.xml#L18) ·
[Native screenshots](../../../.scratch/p063-implementation/nym-mixnet-zorro-panel-implemented/images/) ·
[Device receipt](../../../.scratch/p063-implementation/nym-mixnet-zorro-panel-implemented/connected-results.xml)

The ordinary unsigned release built successfully with release lint
and debug JVM tests. Offline inspection confirmed the framed resource
and the Entry, divider and Exit order in the compiled APK. The source
fingerprints differ from the previous Entry release only at this
Zorro layout. The ARM64 Nym JNI bytes match both the previous ordinary
release and the first Entry acceptance app. The ordinary manifest and
compiled network policy match the previous Entry release.

[Release build log](../../../.scratch/p063-implementation/ordinary-nym-zorro-panel/build.log) ·
[APK inspection](../../../.scratch/p063-implementation/ordinary-nym-zorro-panel/packaging.txt) ·
[Current source hashes](../../../.scratch/p063-implementation/ordinary-nym-zorro-panel/source-sha256.txt)

###### First approved live Entry check

The approved non-debuggable test pair ran on the Nokia through an
isolated workstation ADB server after the default server could not
see the USB transport. Automatic completed Start, public HTTPS Load
of zecsite.org through Quad9 and Nym, and Stop. The manual case
selected a listed gateway and reached Ready with the selected full
identity, the same exit profile, and its new worker before Load. The
native worker reports readiness only after comparing its actual
gateway to the exact selected identity and observing the bound SOCKS
listener. The manual Load then failed with `web_request_error`.

The exception comes from the page assertion after the test checked
that the controller reported no route failure. The viewer uses the
same page error for several failures including unsupported response
status, request/transport exceptions and response-stream failure.
The receipt does not locate the failure more precisely, or establish
that the selected gateway caused it. The test stopped before the
unavailable-entry case. Both disposable packages were confirmed
absent after cleanup. No device logs or files were read.

[Phone test output](../../../.scratch/p063-implementation/android-release-entry-acceptance/nokia-entry-nm9c2p5r/instrumentation.txt) ·
[APK receipt](../../../.scratch/p063-implementation/android-release-entry-acceptance/nokia-entry-nm9c2p5r/apk-receipt.json) ·
[Cleanup receipt](../../../.scratch/p063-implementation/android-release-entry-acceptance/nokia-entry-nm9c2p5r/cleanup.txt) ·
[Manual assertion](../../../.scratch/p063-implementation/android-release-entry-acceptance/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L85) ·
[Native gateway check](../../../app/src/main/nym/src/lib.rs#L54) ·
[Viewer failure mapping](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1611)

###### Selected Entry and Exit from the implemented Settings page

An Android 11 emulator case opened each picker from the current
Mixnet Settings page and tapped a selectable row. The selected row
and Save were visible. Entry and Exit matched in search field height,
row minimum height, row font size, checked tint, and Save height and
position. The capture includes Clear light, Zorro light and Zorro
dark at 100% and 200%, plus the same build's parent Settings screens.
The Entry list is controlled preview data. Exit shows the two
configured profiles. Opening these pickers starts no Nym worker.

[Before-frame captures](../../../.scratch/p063-implementation/nym-mixnet-picker-implemented/before-framed-picker/images/) ·
[Device receipt](../../../.scratch/p063-implementation/nym-mixnet-picker-implemented/before-framed-picker/connected-results.xml)

###### Prepared focused live Entry recheck

The workstation built and verified a new disposable release pair
from the source that includes the framed Settings resource. Its
ARM64 Nym JNI matches the ordinary unsigned release. Package IDs,
permissions, the private process and the compiled network policy
were verified offline. The new test records manual Ready separately
from delivery, categorizes the page result from the viewer's existing
state, and requires retirement after each Load attempt. If the first
manual Start reaches Ready but Load fails, the test explicitly
selects one different directory-listed entry and starts afresh.
It checks unavailable-entry refusal after those attempts even when
neither Load succeeds. The host receipt checker passed both allowed
success sequences and rejected incomplete and failed sequences.
There is no production transport change or implicit retry. The new
pair has not been installed and needs approval for that run.

[New APK receipt](../../../.scratch/p063-implementation/android-release-entry-recheck/apk-receipt.json) ·
[Focused test method](../../../.scratch/p063-implementation/android-release-entry-recheck/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java#L56) ·
[Offline build](../../../.scratch/p063-implementation/android-release-entry-recheck/build.log)

###### Apply both Settings themes to the node picker lists

The owner directed that Entry and Exit use the same list treatment
as Nym Mixnet Settings in each theme. Clear uses the same `B.Card`
and the one-dp outline-variant separator. Zorro uses the same
`E.Purl.Panel` and the same 1.5-dp ink divider drawable. Each picker
shows one frame around its list. The existing country and region
headings and native single-choice controls remain inside it. Search
hides the frame when the list is empty and restores it when results
return. Save stays outside the scrolling list.

Both frames and separators were checked by the actual-tap fixture
on Android 11, in Clear and Zorro light and dark at 100% and 200%.
The final run passed debug assembly, JVM tests and lint and recorded
one connected case with zero failures and skips. At 200%, the case
selected the last option in both pickers, confirmed Save stayed
visible, and checked no-result search and selection restoration.
The resulting layouts were presented before independent review.
The owner deferred the prepared Nokia recheck until the design work
is addressed. That prepared test app precedes this picker style.

[Clear picker layout](../../../app/src/main/res/layout/b_nym_exit_picker.xml) ·
[Zorro picker layout](../../../app/src/main/res/layout/e_nym_exit_picker.xml) ·
[Shared row binding](../../../app/src/main/java/crypto/crab/app/purl/nym/NymNodePicker.java#L235) ·
[Final native captures](../../../.scratch/p063-implementation/nym-mixnet-picker-implemented/picker-comparison/images/) ·
[Final device receipt](../../../.scratch/p063-implementation/nym-mixnet-picker-implemented/picker-comparison/connected-results.xml) ·
[Production source hashes](../../../.scratch/p063-implementation/nym-mixnet-picker-implemented/framed-picker-source-sha256.txt)

A separate Android 11 case at 200% in both skins opened each framed
picker, tapped its last option, and tapped Back. Both settings stayed
Automatic. Tapping Save instead stored the exact gateway or requester
without changing the other setting. The recreated Settings page kept
both labels and each reopened picker checked the saved option. The
Entry list used fixture data and the production source hashes matched
the ordinary release.

[Save and Back case](../../../.scratch/p063-implementation/nym-mixnet-picker-implemented/picker-actions/connected-results.xml)

###### Ordinary release and disposable Entry pair with the framed pickers

The exact framed-picker revision built the ordinary unsigned APK
offline. Release lint and 1,387 debug JVM tests passed with no
failures or skips. The compiled Clear and Zorro layouts each use the
same Settings frame around a native single-choice list. The verifier
confirmed the private worker, compiled network policy, ordinary
package and runtime gates, and checked for excluded diagnostics. The
ARM64 Nym library byte-matches the previous release and first Entry
acceptance APK.

A fresh copy of the deferred Entry recheck built locally with the
same production source hashes as the ordinary release. Both picker
layouts, both divider drawables and the ARM64 Nym library byte-match
between the two APKs. The recheck's test source is identical to the
earlier prepared method. Local inspection confirmed the expected
two disposable package IDs, permissions and shared test signature.
The runner verified the pair's hashes without opening a device
connection. Neither package was installed.

Before this record, the 224-path candidate also applied to committed
main in an isolated Git index and reproduced the expected tree.
Main's checkout status was unchanged. The two local documentation
overlaps remain the P-061 draft and generated plan index.

[Ordinary build](../../../.scratch/p063-implementation/ordinary-nym-framed-pickers/build.log) ·
[Ordinary APK inspection](../../../.scratch/p063-implementation/ordinary-nym-framed-pickers/packaging.txt) ·
[Disposable pair receipt](../../../.scratch/p063-implementation/android-release-entry-framed-pickers/apk-receipt.json) ·
[Build continuity](../../../.scratch/p063-implementation/android-release-entry-framed-pickers/payload-continuity.txt) ·
[Integration rehearsal](../../../.scratch/p063-implementation/integration-preflight/framed-pickers-it6cqrj1/integration-receipt.txt)

The documentation overlaps were rehearsed separately. The generated
board for the future commit incorporates the current P-061 and P-063
tickets. The local-checkout version also retains the owner's handoff
notes and untracked P-060 row. Both versions regenerated twice with
identical results and preserved their non-generated text byte for
byte. The existing index and original P-061 draft were retained as
exact snapshots. Canonical checkout status remained identical.

[Documentation rehearsal receipt](../../../.scratch/p063-implementation/integration-preflight/preserve-main-notes-danwzuvf/receipt.txt)

###### Proposal for region and node hierarchy inside the picker cards

The owner asked for a separate treatment for subcategories and nodes.
The proposed Clear and Zorro cards keep the full-width country breaks.
Region headings use an inset tinted background with a small gap.
Sibling node rows use a shorter inset rule and retain the same native
radio control. Entry uses country and node levels where the directory
supplies only a country. The preview uses the same controlled profiles
on both sides of the Exit comparison to show the region and node rules.

The isolated Android 11 comparison passed at 100% and 200% in both
skins and captured the 200% scrolled state in light and dark. The
first run stopped in the preview's output reader before capture because
Android 11 lacked the selected Java overload. The corrected preview
uses the same byte-array decoding as the established fixture. The
ordinary release source fingerprint still matches. The proposal awaits
the owner's design decision.

[Native comparison captures](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-comparison/images/) ·
[Native comparison receipt](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-comparison/connected-results.xml)

###### Country and alternating-node preview with directory data

The owner questioned the extra province level and asked how to
alternate row treatment. The revised proposal shows a country heading
followed by its nodes. It tints the second, fourth and subsequent even
visible node rows in each country and restarts at the next country.
The existing full-width breaks, cards and native radios remain.

The Entry preview uses three Bulgaria and two France records from a
644-row public catalog observation. A workstation build of the pinned
SDK called pURL's same `entry_gateway_catalog()` function and received
the identities and optional country codes directly. The Exit preview
uses the ordinary configured Sofia and Lille profiles without injecting
rows. The native Android 11 comparison passed at 100% and 200% in both
skins, with a scrolled 200% Entry state in light and dark. This is
display evidence. The production source fingerprint still matches the
ordinary release before this proposal.

[Catalog receipt](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-country/catalog-sample-receipt.txt) ·
[Native captures](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-country/images/) ·
[Native preview test](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-country/connected-results.xml)

###### Implemented odd node stripes by country

The owner rejected the even-row tint and directed tinting the first,
third and subsequent odd visible node rows. The production picker now
shows country headings followed by nodes, restarts the tint at each
country, and keeps Automatic separate. Both configured Exit rows are
tinted because each is first in its country. Region metadata remains
available to search. Country dividers and single-choice radios remain.

The isolated Android 11 fixture compiled the production picker and
resources. Entry used the same five public-directory records as the
preview, and Exit used the ordinary configured profiles. Both skins
passed at 100% and 200%, with dark and scrolled captures at 200%.
The test checked odd row tint, cleared tint on a recycled even row,
country reset, filtered parity and restoration of the checked option.
Debug assembly, JVM tests and lint passed. The owner approved these
implemented previews for use after seeing both themes at 100% and 200%.

[Picker row binding](../../../app/src/main/java/crypto/crab/app/purl/nym/NymNodePicker.java#L199) ·
[Implemented native captures](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-odd-implemented/images/) ·
[Android 11 receipt](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-odd-implemented/connected-results.xml) ·
[Source hashes](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-odd-implemented/source-sha256.txt)

###### Independent review of the approved odd-row pickers

Fresh-context `gpt-6.2-astra` at `high` (`/root/p063_odd_picker_review`)
returned **APPROVE** for the bounded six-file picker diff. The review
diff SHA-256 is `64afcf7487e36ef2b00cbbdc0f9eef781563b3aea0e9f91104624db4e2bfe2a3`.
The reviewer checked the matching production source hashes, Android 11
evidence, region search, stripe resets, recycled rows, checked-option
restoration and the pending Start callback. It reported no required
correction for this UI revision.

An optional observation was verified in both 100% Exit captures. The
country divider under a tinted row is inset by 4 dp on each side
because it follows the inset stripe layer. Keep the approved rendered
appearance. The reviewer flagged the obsolete Nokia pair reference,
which now points to the exact current pair at the top of the ticket.
The live manual Entry Load remains outside this picker review.

[Reviewed production diff](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-odd-implemented/review-diff.patch) ·
[Clear Exit capture](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-odd-implemented/images/clear-100-exit.png) ·
[Zorro Exit capture](../../../.scratch/p063-implementation/nym-picker-hierarchy-proposal/picker-odd-implemented/images/zorro-100-exit.png)

###### Ordinary release and deferred Entry recheck with odd-row pickers

The approved revision built the ordinary unsigned release offline.
Release lint and the debug JVM suite passed. Offline inspection
confirmed the compiled picker layouts, stripe fills, country divider
layers, private worker, unchanged network policy and diagnostic
exclusion. The ARM64 Nym JNI bytes match the earlier normal release
and the first Entry acceptance APK.

The rebuilt disposable pair passed workstation-only inspection. Its
source inputs match the ordinary release and its nine compiled picker
resources and ARM64 Nym library match byte for byte. The test source
matches the previous prepared recheck. The app and companion have the
expected package IDs, permissions and shared test
signature. No phone connection was opened for this preparation.

The 229-path integration rehearsal with the odd-picker code again
reproduced the candidate against committed main in a separate index.
The canonical checkout status was unchanged. The local planning index
and P-061 draft remain the two documentation overlaps.

[Ordinary build](../../../.scratch/p063-implementation/ordinary-nym-odd-pickers/build.log) ·
[Ordinary APK inspection](../../../.scratch/p063-implementation/ordinary-nym-odd-pickers/packaging.txt) ·
[Disposable APK receipt](../../../.scratch/p063-implementation/android-release-entry-odd-pickers/apk-receipt.json) ·
[Payload continuity](../../../.scratch/p063-implementation/android-release-entry-odd-pickers/payload-continuity.txt) ·
[Integration rehearsal receipt](../../../.scratch/p063-implementation/integration-preflight/odd-pickers-8ab8ssrc/receipt.txt)

###### Approved Nokia Entry recheck with odd-row pickers

The owner approved the exact two disposable package build and Nokia
scope. The isolated ADB discovery attempt timed out before installing
anything. Host USB identified the Nokia, and the default ADB service
reported one usable USB target. The same approved pair ran on that
transport. The instrumented flow recorded `AUTOMATIC_START_LOAD_STOP`,
`MANUAL_1_READY` and `MANUAL_1_LOADED_AND_STOPPED` for zecsite.org
through the current listener and renderer lease using Quad9. The
manual case selected a live directory entry, verified its exact
identity in a distinct ready controller, loaded the page and stopped.
The combined test failed in the subsequent unavailable Entry case,
before it recorded refusal or final retirement proof. Both disposable
packages were confirmed absent after cleanup.

The failing assertion expected zero displayed requests and found two.
The production code retires the old renderer on Stop and resets the
displayed request count when a new renderer is prepared on Ready. An
unavailable attempt should never create that renderer, so the displayed
count cannot distinguish old requests from a new load by itself. A
focused companion test should seed the same viewer with an earlier
loaded page, record the renderer generation after Stop, then check
that unavailable Entry keeps Load disabled, never creates a renderer
and retires with `ENTRY_UNAVAILABLE` for the exact selected identity.

[Instrumentation receipt](../../../.scratch/p063-implementation/android-release-entry-odd-pickers/nokia-entry-_dvjuxst/instrumentation.txt) ·
[Cleanup receipt](../../../.scratch/p063-implementation/android-release-entry-odd-pickers/nokia-entry-_dvjuxst/cleanup.txt) ·
[Count reset and renderer retirement](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L144) ·
[Ready and refusal handler](../../../app/src/main/java/crypto/crab/app/purl/nym/NymVisitController.java#L260)

The focused follow-up companion built and passed offline APK
inspection. It uses the byte-identical app APK from the approved run.
The one new case loads and stops an Automatic session to seed the old
page in the same Activity. It then checks the unavailable selection
on a distinct controller while comparing renderer generation and
verifying that Load remains disabled. It does not repeat the manual
case that already passed. This pair has not been installed.

[Focused companion source](../../../.scratch/p063-implementation/android-release-entry-unavailable-odd-pickers/test/crypto/crab/app/purl/nym/NymBrowsingDeviceTest.java) ·
[Same app and revised companion proof](../../../.scratch/p063-implementation/android-release-entry-unavailable-odd-pickers/same-target-proof.txt)

###### Approved Debug viewer browser preview, 2026-11-23

The owner approved the revised interactive browser preview after checking
the distinct sheet and card backgrounds in Zorro's Network view. The
approved snapshot includes swipeable Preview and Debug Info, the fixed
Step / Drop / Run / Reload row, the current queue target, an expandable
Console with Find and phase presets, and Requests last in the horizontal
viewer status row. Tools offers Start Nym when stopped and Stop Nym while
active. Start leads to a separate Load. Zorro uses the calm portrait,
round parchment backdrop, and speech bubble in both Stopped and Ready.

The browser checks covered both skins, light and dark appearance, and
100% and 200% text for the connected viewer surfaces. The preview uses
simulated route, page, and log data. Approval applies to this design
snapshot. Android work stopped before source edits, and the rendered
Android revision will need its own approval before independent review.

[Approved browser preview](../../../.scratch/p063-implementation/nym-viewer-tools-proposal/approved-2026-11-23-debug-viewer.html)
SHA-256 `40898daf9ffe5e3a715c64395f77df8fbdf4b45fd344a31e5f72dea51fb5b3f7`.

###### Android implementation plan for the Nym viewer status row

The Nym viewer's status previously reused the other routes' wrapping
ConstraintLayout Flow. At large text, that Flow can add height to the
viewer or move into the notices scroller, and the request count can
appear on the Inspect command. Use a single fixed-order horizontal row
below the Nym address, with Requests last. A HorizontalScrollView needs
one LinearLayout for these four fixed items. Reuse the existing route,
page and script views so the script command, state announcements and
page outcome identity stay with their original owners. Format Requests
from the existing admitted-request counter. Keep blocking reasons and
page failures readable in the notices area without requiring sideways
scrolling. Apply the selected skin and the four shipped locales without
giving the row any route or request authority.

Implementation order is the Nym-only binding, normal state and counter
updates through the existing viewer presentation paths, then targeted
Android assembly, lint and an emulator check. The device check must
exercise Ready, Loaded, blocked and failed presentation, large-text row
overflow, last-item reachability, and a counter update in each skin.
Show the resulting native screens for approval before independent review.

###### Android implementation plan for the approved Nym viewer

The owner confirmed the whole approved viewer, including the status row.
The original Inspector is a sheet with different command placement in each
skin and a single latest request display. The proposal needs a page and
Debug Info navigator over that same Activity and WebView, plus a visible
distinction between the details being inspected and the next queue action.
Use the existing layouts' content and reparent the original Step, Drop,
Run and Reload commands into one pinned Nym bar. Give the Nym layout its
own presentation constraints while the two-page debugger is open. A swipe
or header tap only changes the visible pane. The controller, WebView,
pause queue, and pending reminder keep their owners. The original oldest
checkpoint order and phase-specific Drop consequence still apply.

The Tools menu uses the current Nym Start/Stop button's eligibility and
reaches the same guarded handlers. Ready shows the original explicit Load.
Use the Nym Mixnet Settings guidance treatment for Zorro's Stopped and
Ready messages. Network has independent connection, leak and address
disclosures using the original route, resolver, VPN and exact address
observations. Keep Save and ordinary Reload reachable outside debugging.

Record inspection details at the actual paused checkpoint. An inspection
choice may read a live checkpoint and carries no Step/Drop authority.
Carry the known before-send or response phase from the existing request
logging call sites into local console rows. The full console keeps the
same live rows, order, timestamps and explicit B-5a Copy command in
compact and full-screen modes. Find scans an immutable log snapshot off
the UI thread, highlights in place, and discards stale results when the
query, log or dialog changes. It can span whitespace within a message.

Implement the pane and command binding first, then the route and Network
presentation, then checkpoint detail and console find. Verify the normal
entry and existing lifecycle/retirement paths without replay. Exercise
both pane directions, the same Step/Drop target before and after changing
the inspected request, both phase presets and multiline Find, expansion
and Copy continuity, and actual native layouts in both skins at normal
and 200% text. Keep browser simulation, emulator fixtures, Nokia route
qualification, user approval of Android captures and independent review
as distinct evidence.

###### Native Android viewer revision, 2026-11-23

The Nym viewer now has a single horizontal status strip below the
address with Requests at the end. Its Preview and Debug Info panes
share one fixed row of Step, Drop, Run and Reload commands. The paused
queue identifies the oldest checkpoint. Request inspection can select
a different checkpoint while Step and Drop continue to act on the
oldest. The Console opens in the same viewer, expands to full screen
and supports multiline Find with before-send and response presets.
Copy still uses the original full log.

Tools exposes Start or Stop according to the existing route state.
Ready calls for a separate explicit Load. Zorro uses its portrait,
parchment backdrop and speech bubble in both Stopped and Ready.
Network has separate Connection, Leak checks and Page address
disclosures. Zorro has a distinct sheet face behind its outlined
cards. The browser compatibility warning expands to reveal the
existing scripts and inspection explanations. Route refusal and
page failure explanations remain available outside the horizontal row.

The first Android captures showed that compatibility text pushed the
Zorro guidance below the first viewport at 200% text. They also showed
a duplicate queue summary and Network subtitle. The revision puts the
portrait and bubble first, puts full compatibility text behind its
disclosure, and gives the paused queue one card with a count and Next
marker. Comparing the Android revision with the approved browser
design also restored path context in the normal-size address, grouped
Request and Response, limited the inline console to two excerpts,
moved the outlined Find and expand commands to the console toolbar,
and gave the expanded Network sections readable headings. The
complete address and log remain available in Page address and Console.

The final comparison restored Zorro’s console masthead, styled the
phase badges and centered Start and Load. At 200% the Network sheet
fills the space below the header. The Connection and Leak checks
values now fit inside the cards without clipping. The fixture checks
the visible width of every fact value.

The final API 30 portrait run passed both the Nym presentation
fixture and the existing Direct debugger’s oldest-request Step/Drop
test. It produced 116 native English captures across Clear and Zorro,
light and dark, and 100% and 200% text at 1080 × 1920 and 420 dpi.
The Nym fixture uses synthetic route states, log entries and paused
requests. It exercised the sideways status scroll, pane switching,
read-only request selection, unchanged Step targeting, both Console
phase presets, multiline Find, Console resize, and Network
disclosures. The rendered Android revision awaits owner approval
before independent review.

[Native captures](../../../.scratch/local-test-JaFgk0d5/status-previews) ·
[Device run](../../../.scratch/local-test-JaFgk0d5/device-tests.log) ·
[Capture fixture](../../../.scratch/p063-implementation/nym-viewer-tools-proposal/test/crypto/crab/app/purl/ui/web/NymViewerStatusPreviewDeviceTest.java)

Ordinary Debug assembly, Debug lint, and all 37 focused JVM checks
passed. The JVM selection covered the debugger queue, Console Find
and full-log Copy.

[Ordinary validation](../../../.scratch/p063-implementation/nym-native-status-preview/final-ordinary-validation.log)

###### Request caption and script information revision

The owner identified the Clear Preview caption as different from the
approved browser design and requested that unavailable scripts take
no space in the page layout. Preview now uses the approved emphasis
background and top rule, with the command label in bold and the
request in regular type. The caption still names the same oldest
checkpoint.

When scripts are unavailable, a 48 dp Info control appears to the
left of the centered Preview label. In ordinary Nym browsing it
floats above the lower-right edge of the page with a translucent
face. The control opens the exact compatibility and request-body
explanations in a Clear dialog or Zorro's illustrated speech bubble.
The warning no longer occupies a row in the page. Script consent
and the supported scripts states still use their original controls.

The API 30 emulator passed both focused device checks and produced
140 captures across the two skins, light and dark appearance, and
100% and 200% text. The fixture checks that the warning panel uses
no layout space, the floating target sits within the page viewport,
the Preview target opens the dialog, and opening it preserves the
paused queue. Debug assembly, lint, and 37 focused JVM checks passed.
The revised native screens await visual approval.

[Revised Android captures](../../../.scratch/local-test-zn469ZeM/status-previews) ·
[Device run](../../../.scratch/local-test-zn469ZeM/device-tests.log) ·
[Ordinary validation](../../../.scratch/p063-implementation/nym-native-status-preview/script-info-ordinary-validation.log)

###### Info glyph correction

The Preview and floating Info controls used a framed glyph inside
their themed button frame. Both placements now use the same plain
Info mark, with the Clear or Zorro button supplying the sole visible
boundary. The target remains 48 dp and opens the same dialog.

Both API 30 emulator tests passed. The corrected glyph was checked in
Preview and ordinary browsing in both skins. The capture set includes
light and dark appearance at 100% and 200% text. Ordinary Debug
assembly and lint passed. Visual approval of this revision is pending.

[Corrected captures](../../../.scratch/local-test-Skxg22tF/status-previews)

###### Smaller Clear Preview Info button

The owner requested a small reduction to the whole visible button
in Clear's Preview. The face is 34 dp across and the glyph scales with
it. The Android touch target is still 48 dp. The scoped API 30 check
verified the face and target sizes and opened the script explanation
in Clear light and dark at 100% and 200% text.

[Clear Preview captures](../../../.scratch/local-test-qmOCBkIE/status-previews)

Ordinary Debug assembly and lint passed. The revised Clear Preview
awaits visual approval before independent review.

The owner requested a further reduction to about 75% of that size.
The visible Clear Preview button is now 26 dp across, with a 15 dp
glyph box inside the 48 dp tap target. In the four API 30 captures, the
fully colored portion of the Info mark measured 26 px high and the
chevron measured 29 px. The focused device test passed.

[Smaller Clear Preview captures](../../../.scratch/local-test-dYxUcOWn/status-previews)

Ordinary Debug assembly and lint passed for this revision.

###### Empty space under Preview

Both themes retained 16 dp of notice padding and margin beneath the
Preview label when there was nothing to show. On a displayed page,
Preview now collapses the empty viewport and uses the skin's thin
divider at the page edge. The viewport still expands when a notice
becomes visible, and collapses when it clears.

The API 30 focused check verified these transitions in Clear and
Zorro, light and dark, at 100% and 200% text. Matched dark captures
show 42 px of vertical space recovered at 420 dpi in both skins.

[Updated Android captures](../../../.scratch/local-test-QVCfFaZl/status-previews)

Ordinary Debug assembly and lint passed. The revised previews await
visual approval before independent review.

###### Independent viewer review, round 1

The owner directed review of the current rendered revision. Fresh-context
Astra 6.2 at high reasoning effort, run
`/root/p063_viewer_review_round1`, returned **REWORK**. The reviewed
source-manifest SHA-256 was
`01c88fa4fcc0d0b36c59a903f892be00dac29c6c3b2756f0ed7ce26453611ef6`
on ancestor `f4331479e94579041bb7c2ffe44ed4395949640c`.
The packet separates the exact and new viewer files from older P-063
code in the shared Activity and presentation files.

- **P1. Wide Debug Info loses its contents.** At 600 dp and above,
  the second child of the sheet is the diagnostic scroller. The
  Nym layout treats that child as part of the heading and hides it
  along with the page stage. The phone layouts have an additional
  handle at the start and keep the scroller visible. The wide
  sheet also retains its 400 dp width. Bind heading views explicitly,
  set the wide pane constraints and verify both skins in a 600 dp
  or wider window through pane switching, request selection and
  opening Console.
- **P2. Some production Console rows have no phase.** The normal
  adapter path omits the phase on “Sending” and successful response
  completion. The fixture injects already-labelled rows and misses
  these sites. Verify a controlled successful adapter request through
  both presets, then exercise Copy after resizing the Console and
  compare the raw full log.
- **P2. Phase-only Find leaves unselected hits unmarked.** The badge
  binder applies the ordinary style to unselected hits. Before the
  first Next action, all matching badges look ordinary. Check two
  matches and one other phase, and verify the match and current-hit
  treatments after navigation and recycling.
- **P2. Find can publish an outdated result after append.** Appending
  marks the log dirty without invalidating the running scan's
  publication. A response from the earlier row snapshot can announce
  “No matches” before the follow-up scan corrects it. Hold a scan,
  append the first matching row and release the old scan to verify
  only a result containing the append is published.

The reviewer verified the manifest against the frozen snapshot and the
worktree. Ordinary Debug assembly and lint and all 37 focused JVM checks
passed. A supplemental exact-source API 30 run reported four passing
methods with no failures, errors or skips. The host emulator crashed
during cleanup and the runner could not export new captures. The earlier
exact-source notice and preview captures remain the visual evidence.
The supplied checks cover synthetic Nym UI states and controlled Direct
debugging. Current Android, installed TalkBack, real Nym transport and
an actual Console Copy action after resizing remain unverified here.

All four findings are open. Rework and independent re-review are required
before integration. Revisions that change the UI need fresh visual approval.

[Scoped input and evidence](../../../.scratch/p063-implementation/viewer-review-round1/scope.md) ·
[API 30 report](../../../.scratch/p063-implementation/viewer-review-round1/current-api30.xml)

###### Viewer review corrections

Debug Info binds the Network heading and handle by ID and shares the
full content width with Preview in the wide pager. The Debug Info scroll
area exposes pause, queue, Console and request details in both skins.
Long Console excerpts end with an ellipsis on one line.

The intercepted adapter tags Sending as Before sending and successful
completion as Response received. Phase-only Find highlights each hit
and gives the current hit a distinct fill and outline. If rows arrive
during a scan, Find discards its obsolete result and scans the updated
log before publishing a count.

The final API 30 emulator fixture passed with 29 native captures.
It exercised the narrow Clear Console and wide Debug Info and Console
in both skins at 100% light and 200% dark text. It checked request
selection while the oldest request still owned Step and Drop, phase
counts and recycled badge states, a held scan with an appended matching
row, single-line excerpts, and exact raw Copy after resizing. The
same run exercised the existing Direct oldest-request Step and Drop
regression. The Nym presentation used synthetic requests through the
viewer log binding. Live Nym adapter traffic remains outside this
device run.

Ordinary Debug assembly, lint and 37 focused JVM checks passed on the
corrected source. The revised captures await visual approval before
independent re-review.

[Android captures](../../../.scratch/local-test-7vjefsNg/status-previews) ·
[Device report](../../../.scratch/local-test-7vjefsNg/correction-result.xml) ·
[Ordinary validation](../../../.scratch/p063-implementation/viewer-review-fixes/final-ordinary-validation.log) ·
[Source hashes](../../../.scratch/p063-implementation/viewer-review-fixes/source-sha256.txt)

###### Independent viewer review, round 2

The owner directed re-review after seeing the revised Android captures.
Fresh-context Astra 6.2 at high reasoning effort, run
`/root/p063_viewer_review_round2`, returned **REWORK** for manifest SHA-256
`66866ad1bf318a370fc52d8dbff44252d7a3134edf8a1674e41930fff0e83472`
on ancestor `f4331479e94579041bb7c2ffe44ed4395949640c`. The reviewer verified
all 36 manifest entries in the worktree and frozen snapshot. Debug assembly,
lint, 37 focused JVM checks and one composite API 30 test passed. The run
produced 29 native captures.

The reviewer accepted the wide pane, phase-match highlighting, stale Find
publication guard, and full raw Copy after resizing as supported by the
current evidence. The original Sending and successful completion call sites
now carry their intended tags. Two findings remain open.

- **P2. Response received omits the rejected-response diagnostic.** A final
  HTTP 302 without Location reaches the viewer and is refused. The
  `Invalid HTTP code … dropping the response` row uses the phase-less
  overload at `WebActivity.java:1618`. A phase search excludes that row.
  Verify the correction using a controlled final 302 without Location.
  Check the diagnostic under Response received and the existing refusal.
- **P2. The required successful adapter phase check is still missing.**
  The Nym fixture supplies both the message and phase to the logger.
  The Direct fixture executes the adapter, where phase metadata is
  intentionally cleared. A controlled successful request through the
  Nym viewer adapter must produce the real Sending and completion rows.
  Check both presets and compare the entire clipboard text with the raw
  log after resizing. The success and rejected-response cases can use
  controlled local responses.

This verdict covers the viewer rework. Live Nym transport, current Android
and installed TalkBack remain outside this bounded evidence.

[Round 2 review packet](../../../.scratch/p063-implementation/viewer-review-round2/scope.md) ·
[API 30 report](../../../.scratch/local-test-7vjefsNg/correction-result.xml)

###### Review gate reassessment

The owner pointed to the review practice already used for pURL slices,
with Infochat as the reference. The two verdicts above remain the actual
review results. The second submission was premature. Round one explicitly
required an adapter-originated phase regression. The passing synthetic
Console fixture verified the UI with supplied tags, and the Direct fixture
verified queue controls. Neither exercised assignment of phase tags by the
Nym adapter. Comparing each prior finding with its decisive check would
have caught the missing evidence before dispatch.

Review the complete approved viewer change against its acceptance
criteria. Carry forward the approved screens and exact-source evidence
for the layout, badge, search and clipboard paths. Include the full
viewer scope and new files, the correction diff, the dispositions of
all earlier findings, and a check for omitted branches. A fresh reviewer
must report evidence for each acceptance item, plus spec, scope and test
integrity. For each blocker, preserve the reachable source path, the
counterexample or guard checked, the actual and expected behavior, the
exact correction and why it closes the issue, and the regression that
would fail without it. The primary validates the findings before changing
code or the plan. This follows the existing
[Activity review procedure](../../process/p054-activity-review.md#5-one-independent-review-with-falsification)
and the [P-063 finding verification precedent](../../verification/P-063-findings-verification.md).

For the remaining phase issue, a final 302 without Location passes through
the redirect interceptor as the original response.
`WebResponseUtils.isSupportedStatus` rejects 3xx in the viewer. The
invalid-status branch uses the phase-less logger after receiving the
response. Supply `WebConsoleItem.Phase.RESPONSE` at that call site and
retain the existing refusal. The adjacent generic exception handlers
can be reached before or after a response. The debugger's Drop feedback
already carries the paused checkpoint's phase.

The missing regression should execute the real Nym viewer adapter with
controlled successful and rejected responses. For the success, assert
the adapter emits the Send and completion rows under the two presets.
For the final 302 without Location, assert both the existing refusal and
the diagnostic under Response received. Compare raw clipboard text after
resizing. A fixture that directly emits the messages or assigns the tags
cannot establish that behavior. The existing UI and Direct checks retain
their original evidence scope. Submit a new candidate after closing this
check and completing the coverage handoff. This reassessment changes no
application code, design or product contract.

###### Adapter phase correction and complete review inputs

The invalid-status diagnostic now carries the Response received phase
from the existing response branch. A final 302 without Location still
returns the viewer's 502 refusal. The only production change after
round two is the phase argument on that logging call.

On API 30 the failed-before fixture exercised the installed WebView
callback and actual OkHttp adapter. The controlled 200 response verified
the Sending and successful-completion tags through their respective
presets. The controlled 302 response reached the refusal and showed the
diagnostic as untagged. The test failed at the exact row's phase assertion.
On the corrected source, one composite device test passed in Clear and
Zorro, checked both production success tags, found the rejected response
through its preset, and compared the full clipboard text after resizing
with the original log. The fixture verified unarmed refusal and observed
no connection to its owned loopback placeholder.

The fixture starts no Nym worker. It exercises the configured production
request callback, renderer lease, HTTP adapter, redirect decision,
response conversion and Console. HTTP responses come from a local
interceptor. Native routing and worker readiness are outside this test.
Ordinary Debug assembly, lint and all 49 focused JVM tests passed.

The complete review packet inventories the full approved viewer scope,
the prior findings, acceptance evidence, and the remaining limitations.
The source manifest SHA-256 is
`6ecb1bd0964936c60992664881389030d7440022cafa20eb96d69f50a06faee6`.
Only the adapter diagnostic can change the previously approved visual
states. The corrected rejected-response previews are shown for approval
before the independent review.

[Failed-before Android report](../../../.scratch/local-test-e8g0JbEt/adapter-baseline-result.xml) ·
[Corrected Android report](../../../.scratch/local-test-7KjR9i1J/adapter-result.xml) ·
[Clear and Zorro captures](../../../.scratch/local-test-7KjR9i1J/status-previews) ·
[Ordinary validation](../../../.scratch/p063-implementation/viewer-adapter-phase/ordinary-validation.log) ·
[Complete review packet](../../../.scratch/p063-implementation/viewer-review-complete/scope.md)

###### Second independent viewer reviewer

The owner added OpenCode GLM-5.4 to this viewer gate alongside fresh-context
Astra 6.2 at high effort. OpenCode v2.3.2 lists the connected model as
`zai-coding-plan/glm-5.4`. Both reviewers receive the same approved snapshot
and evidence in independent fresh sessions, including the accessibility
check of ordinary, matching and current Console Find states. Record each
verdict and verify all findings before disposition.

The Midnight contrast check measured 6.92:1 for the Find highlight and
unselected phase-only match, and 6.03:1 for the current phase-only match.
Both fall below the 7:1 enhanced criterion at normal text size.
The roster and coverage requirements are recorded in the
[complete review packet](../../../.scratch/p063-implementation/viewer-review-complete/scope.md#reviewer-roster-and-accessibility-coverage).
Reviewer dispatch awaits approval of the rendered revision.

###### Console Find contrast correction and accessibility review

Zorro Midnight uses a Console-specific warm ink for text highlights and
phase matches. The shared dark current-phase badge uses a deeper fill.
The measured pairs are 7.79:1 for Midnight text and phase matches, 7.79:1
for its current phase badge, and 7.39:1 for the Clear Dark current badge.
The latter had been 5.72:1 using the same previous fill. These pairs
meet the 7:1 threshold for normal-size text.

The Android 11 composite regression passed across six Console profiles.
It measured the actual bound badge and text-span colors in both skins
at 100% in light and dark and 200% in dark. It repeated the controlled
200/rejected 302 adapter and full-log Copy after resize checks in both
skins. Ordinary Debug assembly, lint and 49 focused JVM checks passed.
These checks establish the measured Console criterion, with broader
accessibility and live transport outside this device test.

Both Astra and OpenCode GLM-5.4 must report applicable AAA violations
as a named section of the independent review. For each verified
violation, report the criterion, real state and result, threshold or
expected behavior, repetition steps, exact fix and decisive regression
check. Report unverified criteria and evidence limitations separately.
The scope remains the full approved viewer and its connected surfaces.

The 37-path corrected candidate manifest SHA-256 is
`3deffd9d52ab3ca1f3fef9d8ecda6b8038dd23b332fa2477fd9d3660efd1fd11`.
Both reviews await approval of the updated rendered Console.

[Revised Android captures](../../../.scratch/local-test-eVv8SDnF/status-previews) ·
[Android result](../../../.scratch/local-test-eVv8SDnF/contrast-result.xml) ·
[Native pixel ratios](../../../.scratch/p063-implementation/viewer-console-contrast/native-pixel-contrast.tsv) ·
[Ordinary validation](../../../.scratch/p063-implementation/viewer-console-contrast/ordinary-validation.log) ·
[Current full review packet](../../../.scratch/p063-implementation/viewer-review-contrast/scope.md) ·
[Accessibility review assignment](../../../.scratch/p063-implementation/viewer-review-contrast/accessibility-review.md)

###### Reviewer roster for subsequent rounds

The owner directed future viewer rounds to use Astra 6.2 at high effort
plus OpenCode GLM-5.4 when available. If GLM is unavailable, record that
and use Astra alone. There is no fallback model for subsequent rounds.
The full viewer and AAA accessibility assignments still apply.

###### Contrast candidate review outcome

The owner approved the corrected Console captures. Fresh Astra 6.2 at
high effort, run `/root/p063_full_viewer_astra`, verified the 37-path
candidate and returned **REWORK** for source manifest SHA-256
`3deffd9d52ab3ca1f3fef9d8ecda6b8038dd23b332fa2477fd9d3660efd1fd11`
on ancestor `f4331479e94579041bb7c2ffe44ed4395949640c`. It confirmed
the corrected Console Find pairs pass 7:1 in all four palettes and
closed the earlier phase, adapter, Copy and wide-pane findings.

It reported three separate accessibility findings in the wider viewer.
The primary verified their relevant bindings against the frozen first
review and current source. The enabled Drop contrast was also checked
against caption pixels from the original native preview. These defects
were already present during round one.

- **P2, AAA SC 1.4.6.** The enabled Zorro Light Drop caption at normal
  text has 5.195:1 contrast. A dedicated caption ink such as
  `#8D270B` reaches 7.490:1 on the current dock. Check the enabled
  rendered caption in each pane with a paused request.
- **P2, AAA SC 2.4.13 and AA SC 2.4.7.** The Console command focus
  selector has insufficient pixel change, and selected Find/Full
  screen masks keyboard focus. Draw a distinct indicator independent
  of selection and press. Verify actual keyboard focus and contrast
  on the enabled controls in both skins and appearances.
- **P2, A SC 2.5.3.** The pager's accessible name names the opposite
  pane. English and Spanish Copy and Czech Reload omit the complete
  visible phrase in order. Use the visible label as the name, and
  give the pager a separate named click action. Verify names and
  action dispatch in all four locales. The physical rightward swipe
  remains part of the focused pager recheck.

OpenCode GLM-5.4 had provider HTTP 429 responses. Its recovered session
`ses_df73c84f0ffeW37F8iLyyK1xBU` read the packet but the initial run and
its continuation timed out without a verdict. The then-authorized
Luna 6 fallback ran at extra-high effort through the Codex CLI as
`01a208d3-c7db-7642-874e-8abb4d9ad0af`. It confirmed the corrected
Console color pairs. Its prompt requested a full viewer review, and
its last recorded commands traced unrelated Start and Load paths.
The owner clarified that this re-review should stay on the latest
change, and the Luna process was stopped without a verdict.

For subsequent rounds, review the latest correction and the directly
affected paths. Use earlier evidence for unaffected behavior and retain
the dispositions of confirmed findings. Use Astra plus GLM when GLM is
available, or Astra alone otherwise. AAA reporting remains required.
No application changes were made during this review.

[Astra findings and evidence](../../../.scratch/p063-implementation/viewer-review-contrast/astra-result.md) ·
[Contrast candidate packet](../../../.scratch/p063-implementation/viewer-review-contrast/scope.md)

###### Corrected controls and complete viewer review scope

The owner clarified that the next gate covers the full viewer slice. It may
omit a file only when a valid earlier review covered the file and its bytes
still match. The new packet retains all 37 source and fixture files and
the viewer section of this ticket. Its attribution ledger accounts for
every dirty or new path in the worktree against the pre-viewer source
manifest or earlier recorded changes. The packet includes the complete
slice sources, known limits of the shared ancestor, and the prior findings.

The enabled Zorro Light Drop caption now has 7.49:1 contrast against the
dock. Console commands draw a separate focus indicator while selected.
The pager exposes the current visible title as its accessible name and
names the destination on its click action. Copy and Czech Reload retain
the full visible words in their accessible names.

Ordinary Debug assembly, lint and 49 focused JVM cases passed. The isolated
API 30 fixture passed actual D-pad focus changes, selected/unfocused pixel
comparisons in all four palettes, enabled Drop in both panes, rightward
swipe with the same WebView and paused checkpoint, and pager, Copy and
Reload names across English, Czech, Spanish and Russian. It dispatched
the pager and Copy accessibility actions and checked the complete raw
clipboard payload. It checked the Reload name without requesting a page
through a live Nym route. The fixture used local synthetic data and did
not exercise installed TalkBack or live Nym transport.

The 37-path source manifest SHA-256 is
`89ff2e2606a1fd5f0043e526ee96aa982ac17e9613d5693a1d72f0d3edc95104`.
Astra 6.2 high and OpenCode GLM-5.4 receive the same packet after explicit
approval of the corrected native captures. If GLM is unavailable, Astra
reviews alone, with no fallback. Both report applicable AAA violations.

[Native captures](../../../.scratch/local-test-VbSBkhas/status-previews) ·
[API 30 report](../../../.scratch/local-test-VbSBkhas/accessibility-result.xml) ·
[Ordinary validation](../../../.scratch/p063-implementation/viewer-controls-accessibility/ordinary-validation.log) ·
[Scope and inputs](../../../.scratch/p063-implementation/viewer-controls-accessibility/scope.md) ·
[File attribution](../../../.scratch/p063-implementation/viewer-controls-accessibility/worktree-attribution.tsv)

###### Full viewer gate dispatch, 2026-11-23

The owner explicitly approved the corrected native previews and authorized
the full viewer gate. The worktree and capture manifests matched when the
review started. Fresh Astra 6.2 at high effort is reviewing the 37-path
candidate above in `/root/p063_viewer_complete_gate`.

OpenCode `zai-coding-plan/glm-5.4` session
`ses_df6ff6e72ffewFTIp5LaRTGzqs` returned HTTP 429 before accessing any
review inputs. The attempt stopped at that response and produced no
verdict. Astra continues independently with no fallback reviewer.

###### Full viewer gate result, 2026-11-23

Astra 6.2 at high effort in `/root/p063_viewer_complete_gate` returned
**REWORK** for the 37-path approved candidate above. It verified all
candidate paths, the viewer acceptance section and all ten corrected native
captures. The prior Drop contrast, selected Console focus and localized
action-name checks passed in their measured states.

- **P2.** Stop leaves the retired page's status, and may leave the scripts
  indicator or Cancel stale. Reset the Nym projection on Stop and controller
  loss, and verify Loaded, Failed and held Loading without replay.
- **P2.** Tools → Debug may stay on Network or exit debugging. Open Debug
  Info explicitly and verify the actual menu action and preserved ownership.
- **P2.** Leak checks lacks the approved Nym DNS-hint and platform-route
  disclosures even though Connection shows them. Bind them in Leak checks.
- **P2.** Console Find retains an unbounded result set and binds all row
  highlights. A host probe returned up to 131,072 matching results on each
  of the repeated-text and phase-only paths. Bound the work while preserving
  raw Copy and report partial results visibly if needed.
- **P2.** The visible paused-request count has no accessible equivalent.
  Expose and verify the localized count and its announcements.
- **P3.** Spanish queue guidance says “Descartar” while the button says
  “Anula”. Align the guidance with the visible command labels.

The actual visible Nym Reload accessibility action still needs its
two-pane controlled cancellation check. The current name check and the
older underlying-button regression do not exercise that action. There
were no application-source edits during the gate.

[Review report, evidence and regressions](../../../.scratch/p063-implementation/viewer-controls-accessibility/astra-result.md)

###### Viewer rework and native before/after captures, 2026-11-23

Nym renderer retirement clears the page outcome, effective script state
and last live status message while preserving the console history and the
request counter's lifetime. Tools → Debug opens Debug Info and focuses its
pager from browsing, either debug pane or Network. A separate Close Debug
entry preserves the original exit action. Leak checks shows the approved
Nym prototype DNS-hint and unverified platform-routing disclosures.

Console Find reads a bounded recent snapshot and caps the work per message,
per scan, and per highlighted row. It identifies partial results in all four
locales. Copy still uses the original unfiltered log. The queue heading
exposes and announces the paused count, and its guidance uses the currently
rendered Step and Drop labels.

Ordinary Debug assembly, lint and 53 focused JVM checks passed. Actual API 30
checks in Clear Light (Spanish, 100%) and Zorro Dark (English, 200%) passed
on the corrected candidate. They exercised Stop from Loaded, the visible
Tools actions, leak disclosures, the two-request heading and announcements
as the count changed to one and zero,
partial Find with an appended match, exact raw Copy, and the visible Reload
accessibility actions in both panes. The Reload fixture held old requests,
verified cancellation before the fresh main request and observed only the
new request reaching the controlled response source. The fixture uses an
owned local response source. Controller-loss/failed/held-loading Stop states,
installed TalkBack and current Android remain outside this run.

The gallery pairs the ten saved baseline PNGs with corrected PNGs, and links
two additional corrected Preview captures. A repeated baseline capture
was lost to a host graphics crash. The final corrected run passed. Source
manifest SHA-256 `6b238687edf36e1c99db93b4cc4bcaa725d9d87aff8fe3d0d1e44914f8e8d8a5`.
The corrected native screens are pending owner approval for the next gate.

[Before/after gallery](../../../.scratch/p063-implementation/viewer-controls-rework/screens.html) ·
[Baseline instrumentation](../../../.scratch/local-test-ynx9xODo/before-result.xml) ·
[Corrected instrumentation](../../../.scratch/local-test-wERXmF42/after-result.xml) ·
[Final ordinary validation](../../../.scratch/p063-implementation/viewer-controls-rework/final-ordinary-validation.log)

###### Network reflow, Debug entry and Console readability, 2026-11-23

The owner requested full-width Network at enlarged text, larger Find
navigation arrows, and Preview as the initial debugger pane. This Preview
decision supersedes the archived browser mockup's initial Debug Info entry.
Tools → Debug still dismisses Network and focuses the pager. When debugging
is already active it resumes the current pane.

Wide Network now fills the viewer at the existing large-text threshold.
Previous and Next use larger arrow icons within the original 48 dp targets.
Following the owner's tag feedback, Zorro uses borderless medium-weight
phase labels. A hollow marker indicates matching phase rows and a filled
marker indicates the current phase row. Clear retains its subtle pill.
Found phrases use softer amber with an underline on the current text match.

Ordinary Debug assembly, lint and 53 focused JVM checks passed. A controlled
API 30 run verified Network width, Preview-first entry and the arrow
geometry and actions in both skins at 100% and 200%. Its tested viewer files
were carried forward while the separate final Console run verified the
borderless labels, recycled states, match treatment and text contrast in
all four palettes. The lowest checked contrast is 7.110:1.

The final source manifest SHA-256 is
`330daeb242f715aecbd0852e76a96b906f4f0cb369f3fb759e197c17628dd8d2`.
The native previews are ready for owner approval.

[Before and after gallery](../../../.scratch/p063-implementation/viewer-polish/screens.html) ·
[Viewer instrumentation](../../../.scratch/local-test-Zl6OGFxi/viewer-result.xml) ·
[Final Console instrumentation](../../../.scratch/local-test-ItvuL4U9/console-result.xml) ·
[Contrast measurements](../../../.scratch/p063-implementation/viewer-polish/contrast.tsv) ·
[Ordinary validation](../../../.scratch/p063-implementation/viewer-polish/final-ordinary-validation.log)

###### Console phase filter, 2026-11-23

Choosing a Console phase shows only entries tagged with that phase in
Clear and Zorro. Find searches within the displayed rows. Copy uses those
same rows in their listed order. Choosing Any phase or closing Find restores
the complete log. The phase selection is restored when Find is reopened.

The API 30 Console run passed in both skins. It verified filter order, tagged
and untagged live appends, search navigation, replacement and empty states,
filtered and full clipboard contents, and the real adapter's rejected-response
phase. The filtered Zorro capture uses the same fixture as the saved baseline.
Ordinary Debug assembly, lint and 53 focused JVM tests passed. The optional
appearance host suite failed to compile in the Library fixture, which
references the missing `PrivateLibrarySession.opaqueSaved` field.
Source manifest SHA-256
`f4e9739c7809a9181f0b9979feeebefc1ffff45a3a5c36b8d7f09a992c77c1fd`.
The updated native screens are ready for owner approval.

[Zorro before](../../../.scratch/local-test-ItvuL4U9/status-previews/zorro-dark-console-100-response-phase.png) ·
[Zorro after](../../../.scratch/local-test-nK9LtDIo/status-previews/zorro-dark-console-100-response-phase.png) ·
[Clear after](../../../.scratch/local-test-nK9LtDIo/status-previews/clear-dark-console-200-response-phase.png) ·
[Instrumentation receipt](../../../.scratch/local-test-nK9LtDIo/phase-filter-result.xml) ·
[Ordinary validation](../../../.scratch/p063-implementation/viewer-phase-filter/ordinary-validation.log)

###### Approved viewer review gate, 2026-11-23

The owner approved the phase-filter revision and requested the gate.
The candidate contains 38 reviewed-slice paths. The previous full review
covered 22 byte-identical paths. This gate inspects the remaining 16 paths,
the viewer acceptance section, and the disposition of earlier findings.
The source and cited capture manifests matched at dispatch.

Fresh Astra 6.2 at high effort is running as
`/root/p063_phase_filter_gate_astra`. The first OpenCode GLM-5.4 session
`ses_df6a41f7dffe74NYxhBFPm9wPI` opened an older packet and was stopped.
The new session `ses_df6a321bbffe2mGkW6sgBKfEgg` opened the frozen current
packet and its diff. Both reviewers are assigned the same slice and
applicable AAA accessibility criteria.

[Gate packet and scope](../../../.scratch/p063-implementation/viewer-phase-filter/review-gate/scope.md) ·
[File coverage ledger](../../../.scratch/p063-implementation/viewer-phase-filter/review-gate/coverage.tsv) ·
[Diff since the last full review](../../../.scratch/p063-implementation/viewer-phase-filter/review-gate/since-last-full-review.diff)

###### Approved viewer gate result, 2026-11-23

Fresh Astra 6.2 at high effort returned **REWORK** for source manifest
`f4e9739c7809a9181f0b9979feeebefc1ffff45a3a5c36b8d7f09a992c77c1fd`.
The reviewer checked the 16 changed or newly included files, verified
earlier coverage for the other 22 and reconciled previous findings.
The corrected GLM-5.4 session read this candidate and its evidence.
It timed out before a verdict. A bounded completion request in the
same session also timed out. No fallback ran.

1. **P2.** Live appends can evict selected Find hits and leave the display
   reporting 2 of 1 or 2 of 0. Remap the selected row and text range to
   the current result or clear it when evicted.
2. **P2.** Choosing a phase walks the full log on the UI thread. Maintain
   ordered phase lists on append and replacement, and bind the existing
   list on phase selection.
3. **P2.** Stop with pausing enabled clears status and then restores it
   through the pause switch's listener. Reset presentation after the
   callback and retain the existing cancellation-before-release order.
4. **P2.** A Close Debug item retained across foreground route loss can
   reopen Debug. Use an explicit close command and dismiss stale Tools
   actions at retirement.
5. **P2.** Unselected text matches use color alone, an applicable WCAG
   2.2 SC 1.4.1 defect. Add a non-color cue to each hit and keep distinct
   current-hit emphasis. The measured enhanced text contrast minimum of
   7.110:1 still passes for its tested states.

The implementer's recheck reproduced both JVM probe outputs. Complete
the adverse retirement device cases for Stop and foreground controller
loss from Failed and held Loading and for foreground loss from Loaded.
Include pausing enabled and Tools open, and verify the route reason,
old page clearing, callback invalidation and no replay. The gate did
not alter the approved application source.

[Astra findings, corrections and checks](../../../.scratch/p063-implementation/viewer-phase-filter/review-gate/astra-result.md) ·
[GLM run status](../../../.scratch/p063-implementation/viewer-phase-filter/review-gate/glm-result.md)

###### Viewer gate corrections and native verification, 2026-11-23

Find remaps the selected row and exact text range when the bounded search
window advances. It clears the selection when its hit leaves the window.
The Console log owner maintains chronological lists for both phases during
append and replacement. The selector binds the existing list. Copy follows
the displayed rows. Every phrase match is bold, with a separate underline
on the current match.

Nym retirement resets the displayed status after the pause-switch
callback runs. The existing request-scope closure precedes unpausing.
Retirement dismisses Tools and uses the same idempotent Close Debug action
as the menu.

On the original reviewed snapshot, an API 30 emulator fixture reproduced
2 of 1 and 2 of 0. On the corrected snapshot, the controlled Console test
passed in Clear and Zorro. It observed 1 of 1 with the surviving hit still
underlined, then zero matches with navigation disabled. It verified
phase list identity, append and replacement, filtered and full Copy, the
real adapter's rejected response, and bold and underlined span behavior
through recycling and the four palettes. The focused runner's initial
combined selection returned only this test. Its separate result below
contains zero failures.

A separate API 30 method passed Stop and foreground controller-loss
cases from Loaded, Failed and held Loading. Each case held a request
with pausing enabled. The loss cases kept Tools open until retirement
and invoked the retained Close Debug action. The fixture checked an
empty old status, no old page reason or Cancel, scripts off, closure
of Tools and Debug, a reachable route-loss reason, old-renderer callback
refusal and zero sends of the held work. The fixture delivers the
foreground callback under a local controller and response source.

Ordinary Debug assembly, lint and all 65 focused JVM tests passed.
Source manifest SHA-256
`cbda4c8287cee98e607827c22f95d2700459ff840a23fab87f5028e8c435442b`.
The owner requested re-review after the fixes. The corrected native
previews require explicit owner approval before dispatch. The next gate
covers the eight revised paths and all previous findings, with source
identity required before reusing earlier file coverage.

[Original Find reproduction](../../../.scratch/p063-implementation/viewer-phase-filter/review-gate/native-finding-before-result.xml) ·
[Corrected Console receipt](../../../.scratch/p063-implementation/viewer-gate-rework/console-result.xml) ·
[Retirement receipt](../../../.scratch/p063-implementation/viewer-gate-rework/retirement-result.xml) ·
[Ordinary checks](../../../.scratch/p063-implementation/viewer-gate-rework/ordinary-validation.log) ·
[Corrected screenshots and source manifest](../../../.scratch/p063-implementation/viewer-gate-rework/)

###### Themed Nym route-loss notice, 2026-11-23

The owner reported that the route-loss capture displayed a plain line of
text. The shared Nym blocked-reason view now follows each skin. Zorro reuses
the approved Stopped and Ready illustration row with the portrait, round
backdrop and side or stacked speech bubble. Clear uses its rounded outlined
card, inset copy and standard foreground. The same component presents the
other Nym blocked reasons. It retains the localized reason, polite live
region, and placement in the notices or Debug Info viewport.

The controlled API 30 run passed the six prior retirement cases and
captured the route-loss state in both skins, both appearances, and at
100% and 200% text. It verified the role of the full localized message,
the themed widget, retained route reason, and no send of the held request.
The theme resource pairs have a minimum text contrast of 13.36:1.
Ordinary Debug assembly, lint and all 38 focused JVM tests passed.

Source manifest SHA-256
`6c19dd4697a2cbdea4053bd22dc5fa38fac5aee52f5209ca09eeec584ececfbb`.
The revised screens are ready for owner approval before the requested gate.

[Native captures](../../../.scratch/local-test-sbWDhqCH/status-previews/) ·
[Retirement and theme receipt](../../../.scratch/p063-implementation/viewer-route-loss-theme/route-loss-result.xml) ·
[Ordinary checks](../../../.scratch/p063-implementation/viewer-route-loss-theme/ordinary-validation.log)

###### Approved viewer re-review dispatch, 2026-11-23

The owner approved the corrected native route-loss previews. The gate uses
the 38-path candidate above and the viewer ticket section. Nine paths
differ from the last independent review. The other 29 match that reviewed
snapshot byte for byte. The five prior findings and the themed blocked
reason are in scope. Both the source and capture manifests matched.

Fresh Astra 6.2 high run `/root/p063_route_loss_gate_astra` and OpenCode
GLM-5.4 session `ses_df66bab69ffeQJJpfmrkqF0g5Z` received the bounded delta
and the prior dispositions. The roster has no fallback.

[Re-review packet](../../../.scratch/p063-implementation/viewer-route-loss-theme/review-gate/scope.md) ·
[Coverage ledger](../../../.scratch/p063-implementation/viewer-route-loss-theme/review-gate/coverage.tsv)

###### Approved viewer re-review result, 2026-11-23

Fresh Astra 6.2 high run `/root/p063_route_loss_gate_astra` returned
**APPROVE** for source manifest
`6c19dd4697a2cbdea4053bd22dc5fa38fac5aee52f5209ca09eeec584ececfbb`.
It verified all 38 source hashes, inspected the nine changed paths and
all eight native captures, and confirmed prior coverage for the other
29 paths. All five previous findings are closed, with no required
check open for this viewer gate. Independent rechecks passed the eight
ConsoleFindIndex JVM tests and verified phase switching on 131,072 rows
without reading the full source during the switch.

Astra found no applicable AAA violation in the changed states it
examined. The lowest measured text contrast for the route-loss notice
was 13.363:1. Scope and evidence limits are in the review report.

OpenCode GLM-5.4 session `ses_df66bab69ffeQJJpfmrkqF0g5Z` read the
approved delta and native captures. The run reached its ten-minute
limit without a verdict or a findings report. Per the approved roster,
Astra supplies the gate verdict.

[Astra review and dispositions](../../../.scratch/p063-implementation/viewer-route-loss-theme/review-gate/astra-result.md) ·
[GLM run record](../../../.scratch/p063-implementation/viewer-route-loss-theme/review-gate/glm-result.md)

###### Focused Nokia unavailable Entry result, 2026-11-23

The owner authorized the prepared app and revised instrumentation pair
for the single unavailable Entry method. The Nokia G60 5G matched API 34,
ARM64, 4 KiB, and active Google WebView version code 810305003. The app APK
was byte-identical to the earlier Automatic and manual Entry run.

JUnit ran one method, `unavailableEntryRetiresInPreviouslyLoadedViewer`,
and returned OK. An Automatic Start, Load, and Stop populated the prior
viewer state inside that method. The unavailable gateway then remained
selected, kept Load disabled, created no new renderer, and reached Stop
with `ENTRY_UNAVAILABLE`. The manual Entry test was skipped. Both
disposable packages were confirmed absent afterward.

The owner observed the old viewer during this check. The prepared app
APK predates the approved viewer redesign. This receipt applies to the
unavailable Entry behavior of that APK. The new viewer revision has
separate source and visual evidence.

[Instrumentation receipt](../../../.scratch/p063-implementation/android-release-entry-unavailable-odd-pickers/nokia-entry-83xid4ki/instrumentation.txt) ·
[APK identities](../../../.scratch/p063-implementation/android-release-entry-unavailable-odd-pickers/nokia-entry-83xid4ki/apk-receipt.json) ·
[Cleanup receipt](../../../.scratch/p063-implementation/android-release-entry-unavailable-odd-pickers/nokia-entry-83xid4ki/cleanup.txt)

###### Disposable Nokia pair with the approved viewer, 2026-11-23

A fresh offline release build packaged the source from the approved viewer
gate. APK inspection confirmed the redesigned viewer layout, horizontal
status strip, Console filter, themed route notice, and explicit Close Debug
action. The app remains a non-debuggable disposable package with the scoped
permissions, network policy and private worker. The ARM64 Nym JNI and
focused instrumentation APK match the pair used in the preceding check
byte for byte. The app APK has a new hash. The owner approved this
exact replacement pair for the [focused Nokia run](#focused-nokia-unavailable-entry-with-the-approved-viewer-2026-11-23).

[Replacement APK identities](../../../.scratch/p063-implementation/android-release-entry-approved-viewer/apk-receipt.json) ·
[Packaged viewer and JNI proof](../../../.scratch/p063-implementation/android-release-entry-approved-viewer/viewer-payload-proof.txt) ·
[Offline build log](../../../.scratch/p063-implementation/android-release-entry-approved-viewer/build.log)

###### Focused Nokia unavailable Entry with the approved viewer, 2026-11-23

The approved rebuilt app APK, SHA-256
`02fed8014e64dcc4c4a98112fe23a3f2b18c8fd3bd864b21f69bb537c53bbae5`,
ran with the verified focused companion on the Nokia G60 5G
(API 34, ARM64, 4 KiB, active Google WebView version code 810305003).
The APK receipt matched the rebuilt pair containing the approved viewer.

JUnit passed the single `unavailableEntryRetiresInPreviouslyLoadedViewer`
method. Its Automatic setup loaded and stopped a prior session in the
same viewer. The unavailable Entry stayed selected, kept Load disabled,
created no new renderer, and retired as `ENTRY_UNAVAILABLE`. The
instrumentation recorded `UNAVAILABLE_ENTRY_RETIRED_WITHOUT_LOAD`.
Both disposable packages were independently confirmed absent after cleanup.

[Instrumentation](../../../.scratch/p063-implementation/android-release-entry-approved-viewer/nokia-entry-23tpkqaf/instrumentation.txt) ·
[Exact APK receipt](../../../.scratch/p063-implementation/android-release-entry-approved-viewer/nokia-entry-23tpkqaf/apk-receipt.json) ·
[Cleanup](../../../.scratch/p063-implementation/android-release-entry-approved-viewer/nokia-entry-23tpkqaf/cleanup.txt)

### Combined local integration review and worker corrections, 2026-11-23

Fresh `gpt-6.2-astra` at high reasoning effort, run
`/root/p063_combined_main_gate_astra`, returned **REWORK** for candidate
tree `3fcb1a301c748d57a634c8507ce005b83183bd91` against
`b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`. It matched all 256 staged
paths and 38 prior viewer inputs. Both P2 findings are corrected in
the isolated integration candidate:

- Positive kernel retirement now durably fences the BOUND epoch
  under the ownership lock. The JVM regression reopens the record
  and models PID reuse after retirement without a second kernel
  probe. A separate parent in the API 30 guest could not reserve
  while the actual worker was live. After original worker
  retirement, it saw the durable fence and reserved a fresh epoch.
- The authenticated manual Entry failure now survives a Binder
  death observed before main dispatch. The callback can explain
  the original failure after generic worker disconnect and cannot
  authorize Ready or Load. The controlled API 30 guest held the
  main queue across real worker exit and covered the genuine
  queued failure, earlier generic loss, and explicit cancellation.
  It also covered terminal-reply-first with a controlled callback
  and rejected a stale epoch and post-death Ready and Load replies.

All five targeted Android 11 x86_64 cases passed with a local native
fixture in a disposable package. Ordinary unsigned assembly, release
lint, all 1,396 JVM cases and all 22 release-verifier cases passed.
Corrected ordinary APK SHA-256:
`6fe844b68156acb2a221f9b5b9587690b19f5bd7a86ad6598f0bfbde7fc804cf`.
Compared with the previous ordinary APK, only the primary DEX and
its baseline profile changed. The earlier focused Nokia run remains
scoped to its exact approved handset APK. No handset rerun follows
from the controlled worker verification.

The independent gate covers the full candidate against the integration
base. Reuse of a prior review requires both actual coverage and an
exact byte match for the file.

### Full combined review and correction plan, 2026-11-23

Fresh `gpt-6.2-astra` at high reasoning effort, run
`/root/p063_full_integration_coverage_astra`, returned **REWORK**
on candidate tree `3c0abf12491176f2a8288e6319be700a8480fc2b`
against `b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`. Its exact
256-file disposition ledger has SHA-256
`b315020eea9165a5d62cd21eab159ab7c2f1409e38668d9d488b1dbfacc922ef`.
It freshly reviewed 215 files, matched 41 previously reviewed
file hashes, and considered their integration effects. Both
preceding original-worker findings are closed.

- The native cleartext refusal receipt covered a hostname with
  ordinary platform cleartext denial. The app's five public CRL
  exceptions had no equivalent provider or broker proof. Preserve
  the SDK's approved CRL retrieval and platform TLS authentication.
  Check the TLS opening at the Nym destination relay before forwarding
  browser bytes. Keep the original broker custody and finite bounds.
- Android 11 reproduced an original Load acknowledgement in the
  STARTED Activity causing the current Ready owner to Stop. Separate
  the worker acknowledgement from renderer activation. Surface the
  same explicit Load action for the existing owner if pause
  interrupted delivery. Actual backgrounding still retires it.
- Synchronize the checked-in Android refusal and browsing assertions
  with the approved chip and explanation, the confirmation's actual
  exit, and visible Tools Stop. Update the architecture reference
  with the production screen, support and network policy facts.

#### Corrections and local evidence

A transient pause now suspends work while preserving the exact granted
Nym lease. The original worker acknowledgement can persist separately
from renderer destination authorization. An interrupted action does
not navigate on resume. The existing Load control permits a new
explicit action on the same current session. Two controlled API 30
x86_64 cases passed for acknowledgement during pause and after resume.
Both retained the exact original worker and renderer and verified
actual Stop, retirement, and absence of replay. The separate ordinary
API 30 entry class passed all eight cases, with no failures or skips.
The controlled Load cases exercised both qualified exits individually.

The Nym relay now checks the bounded client TLS opening before
forwarding application bytes. It retains the original session bounds
and platform certificate verification. A controlled API 36 x86_64
Google WebView 694313738 test passed both native consent flows and
the valid HTTPS/WSS, hostname mismatch, and same-port refusal
checks. An app-level cleartext exception for a local fixture name
reached the owned receiver socket, which observed EOF with no
application bytes from the Nym relay. Host tests also check a
fragmented opening and Stop before the opening is complete.
The production SDK's directory revocation policy is unchanged.

Ordinary assembly, release lint, 1,398 JVM tests, the ordinary Debug
instrumentation build and the 22 verifier tests passed. New ordinary
unsigned APK SHA-256:
`89f9804e6488a0cf1d143292fa1bf16eed17510aaadbe0833d9aeb6b5dcc839d`.
The controlled API 36 evidence applies to that emulator provider and
fixture. The earlier Nokia evidence retains its original APK scope.

### Integration rework and lifecycle reassessment, 2026-11-23

Fresh `gpt-6.2-astra` at high reasoning effort, run
`/root/p063_corrected_integration_final_astra`, returned **REWORK**
against tree `491304fa12a59e3caeb5f8ae2a95fb9f959c7508`. It
verified all 257 file dispositions against the full previous ledger,
carrying 246 exact reviewed files and inspecting 11 changed or
added files. It accepted the transient Load fix and the controlled
TLS exception evidence and identified two remaining requirements:

- A second confirmed Start whose Ready arrives while paused can
  finish without a renderer. The existing guard correctly defers
  renderer work while paused, but the resume path assumes a renderer
  already exists and has no reconciliation for that owner.
- The ordinary enabled API 34 ARM64 Google WebView configuration
  requires a focused changed-relay receipt. Current Android 16
  evidence confirms the guard with an equivalent controlled policy.
  The older Nokia evidence proves its own artifact and does not
  establish current native capability delivery by itself.

Across the three integration reworks, the failures arise at owner
transitions and at the boundary between a tested component and a
qualified release. The plan keeps the existing single-session
controller, launch controls, retirement barriers, and scoped renderer
lease. Preparing while paused would conflict with the viewer's
lifecycle guard. Instead, resume reconciles an already Ready controller
whose renderer is absent, using the same preparation entry point.
It grants no Load and does not replay. Test Ready while paused after
actual retirement in the same Activity, no replay or replacement
after real Stop, and the already passing two interrupted-Load
orderings. Separately qualify the TLS change on the enabled handset
configuration using the bounded synthetic native provider case with
explicit owner authorization. Earlier Automatic, manual and unavailable
Entry checks retain their existing scope.

The Android 11 reproducer confirmed the prior candidate remained at
Preparing on resume while the genuine Stop control passed. With
resume reconciliation, all four controlled Android 11 lifecycle
tests passed without failures or skips. They cover the corrected
Ready acknowledgement with no renderer, actual Stop during Start
with no resume preparation, and both existing-renderer Load
acknowledgement orderings. A user action was necessary to activate
the new renderer's Load, and the visible Tools Stop retired it.

The updated ordinary unsigned APK, release lint, Debug instrumentation
build, 1,398 JVM tests, and 22 verifier tests passed. The APK SHA-256
is `14b4dea3ab07e5dd4b9cf30645799309feb9d75b5c834509df7c03fbdad389e1`.
The configured release provider remains API 34 ARM64, 4 KiB, Google
WebView 810305003.

###### Approved viewer integration gate, 2026-11-23

The focused Nokia G60 5G check passed on the configured release
provider with disposable app SHA-256
`f38e35bf16412437953a6d4cb9e93190c552173a9ef3b470fb29bb0038f1698f`
and test SHA-256
`485126ab9824d22f5f153414dff843c5126a6f4192c1127a6b2a4dd2ec268d63`.
The single test exercised the viewer's Info entry points, both Debug
panes, the HTTPS adapter, consented original form submission, WSS,
the TLS refusals and original Stop. The controlled test endpoints
and Android emulator captures cover their own scopes. The runner
verified removal of both disposable packages.

Fresh Astra 6.2 high run `/root/p063_approved_viewer_full_gate_astra`
returned **REWORK** for tree `0b826fb250eceb739d30fc4b7394b0bdd65577c0`
against base `b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`. It verified
all 261 edited paths against ledger SHA-256
`25f09b485e2b1fa867985aa44018d03317d99bdf2c8d18caac9d8c50b52b3e42`.
Nine paths received fresh inspection and 252 matched actual prior
review dispositions. Both earlier blockers closed, covering Ready
during pause and the enabled handset's TLS qualification. The same
candidate passed ordinary native-enabled assembly, release lint and
1,398 JVM cases.

The three P2 findings concern a stale Retry forms action that can
disable forms, a scripts-on warning or stale Info action after
renderer retirement, and insufficient Info keyboard-focus contrast
under the applicable WCAG AAA criterion. GLM-5.4 through OpenCode
session `ses_df58f88e4ffetgYcTBT0Gbs4nS` returned no verdict at its
ten-minute bound.

The corrected Info dialog binds the form action to the operation it
shows and invalidates stale callbacks. Renderer retirement clears the
old scripts-on notice and offers an informational dialog without
renderer-dependent actions. The Info buttons have an explicit
keyboard-focus ring in Clear and Zorro.

The focused Android 16 run held Ready while Retry forms was open,
verified retained consent and no dispatch, and exercised Stop and
controlled foreground route loss from scripts-on and scripts-off
documents. The run measured all eight focus pairs in both appearances
and both placements. Each passed the 3:1 change and perimeter-area
check. Release assembly, lint and 1,398 ordinary JVM cases passed.
The owner approved the corrected native previews and authorized the
independent gate.

###### Corrected viewer independent gate

Fresh-context Astra 6.2 high run `/root/p063_astra_corrections_gate`
returned **APPROVE** for frozen tree
`c502f665b024688f5586192b28c2fc65c17e2965` against base
`b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`. It verified all 261 edited
paths against ledger SHA-256
`dcf628f186466ff06700fd399d41fec5dc012f24fde79e1dbce6769d6a4e7bcc`.
The viewer layout, WebActivity and ticket received fresh review.
The other 258 paths matched actual prior review dispositions.

The stale Retry, renderer retirement and AAA Info keyboard-focus
findings are closed. Astra independently recounted all eight focus
pairs and confirmed the tested contrast change and area. The scoped
Android 16 regression, native-enabled release build, lint and 1,398
JVM tests passed. The earlier Nokia result applies to its recorded APK.

The OpenCode GLM-5.4 session `ses_df571c12affe1zBq69LqNrc5mb` reached its ten-minute
limit without a verdict. Under the approved fallback, Astra supplies
the gate verdict.
