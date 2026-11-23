# P-063 independent plan review

## Verdict and scope

On2026-11-15 the fresh-context independent agent `/root/p063_plan_review`,
model `gpt-6-astra`, reasoning effort high, returned **REWORK** on plan readiness
at `d721d45fc24adb914e38d9613898eb18fa1aa79b` (base
`23126ea78656941a197c709998e9ed0e15a72f63`). The review covered the three-file
planning diff, surrounding executable code, pinned SDK sources and prior art.
It did not implement, edit files, run a build/device test or access the phone.

The reviewer recommends retaining integration with the existing pURL viewer and
proxy coordinator, subject to the five required corrections below. All five
were **unaddressed at the reviewed snapshot**. Recording this review does not
approve a design correction, product-spec amendment or implementation.

Source paths below are pURL-relative at the reviewed snapshot unless explicitly
identified as canonical main. Ticket line numbers refer to the reviewed commit,
not later appended review metadata. Dependency sources mean the exact locked
crate versions and checksums in the evidence appendix. These are source-backed
plan gaps, not observations of a new runtime incident or a Nym log disclosure.

## Required corrections

### R1 — High: prove original listener ownership before route admission

The plan's first milestone and route acceptance (reviewed ticket209–216,
249–254) require the original Nym owner, but do not identify how the adapter
obtains positive successful-listener provenance. In locked `nym-sdk1.21.6`,
`src/mixnet/client.rs:908–924` returns the client after launching the listener;
`nym-socks5-client-core1.21.6`, `src/lib.rs:147–155`, spawns `serve`, whose
`src/socks/server.rs:66–68` performs the fallible bind. SDK
`src/mixnet/socks5_client.rs:161–162` formats the configured address.

The prototype [native start](../../tools/nym-prototype/native/src/lib.rs#L70),
lines70–88, returns that address; [session readiness](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L128),
lines128–143, accepts the result/string and matching generation. A successful
SOCKS greeting, authenticated Binder or free-port precheck
([NymViewerProbe](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymViewerProbe.java#L90))
does not identify which worker owns the listening socket.

**Correction criterion:** identify positive successful bind evidence tied to the
original worker and the event that revokes that authority. Test current successful,
delayed, failed and stale binds, with separate adapter/native admission checks.
Missing, failed or late proof cannot admit traffic. Preserve this authority for
the original endpoint lifetime. This is distinct from the user's decision to
allow deliberate borrowing of an actual listener by another app; exclusive access
is not prescribed by this finding.

### R2 — High: specify worker-owned cleanup after parent death

The plan names parent loss (reviewed ticket231–235), but the prototype parent
[links to worker death](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L42),
lines42–50, in only that direction. The [worker](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L37),
lines37–49 and74–96, retains the caller, ignores reply failures and supplies
explicit Stop/Abort; it has no corresponding parent-death/service-destruction
retirement path. A dead parent cannot execute its cleanup.

Existing production [I2pPreparationService](../../app/src/main/java/crypto/crab/app/purl/i2p/I2pPreparationService.java#L102),
lines102–109 and301–306, provides a concrete opposite-direction Binder-death
fence and terminal destruction path to consider reusing.

**Correction criterion:** name the owner that retires unclaimed, starting and
ready workers after their parent disappears, including abandoned binding. Specify
how a fresh parent determines whether the predecessor still exists before
admitting a successor. On an authorized disposable test target, independently
observe original worker/endpoint retirement in starting/ready cases and ensure
reopening grants no replay or premature successor. This requirement does not
select an ordinary foreground/background sharing policy.

### R3 — High: make the first native-path test reachable under production consent

The first milestone requires scripts-off positive native-path delivery, while
the next milestone introduces native forms (reviewed ticket209–220). Production
[WebActivity](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1992),
lines1992–1994, blocks native network loads with scripts off until forms have
consent and a ready route. Its native POST release at line1373 is a concrete
native action; [NativeFormForwardingTest](../../app/src/androidTest/java/crypto/crab/app/purl/utils/NativeFormForwardingTest.java#L194)
observes the real native POST. The diagnostic [HeadlessViewer](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/HeadlessViewer.java#L110),
lines110 and226, instead enables native fixture loads and returns selected URLs
to Chromium. Ordinary HTML/images fetched by the adapter do not prove native
delivery.

**Correction options:** either bring the explicitly consented native positive
into milestone1, or prove blocked-negative behavior plus matching lease there
and stage positive delivery in milestone2. Require independent adapter/native
receipts. Include existing [provider fallback cases](../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/TorContainmentFallbackTest.java#L99),
lines99–127: missing proxy override blocks online loading; missing document-start
support keeps scripts off. At scripts-on acceptance adapt applicable
[TorCoverageTest](../../app/src/androidTest/java/crypto/crab/app/purl/tor/TorCoverageTest.java#L187),
lines187–201, WebSocket/worker/WebRTC cases for Nym. Reuse the production controls
rather than enabling the diagnostic's bypass to make the first milestone pass.

### R4 — Medium: map Browser and all affected legacy preference readers

The plan describes Browser as outside routing while leaving entry/default
behavior open (reviewed ticket150–165,225–230). Production
[PurlActivity](../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L1605),
lines602–612 and1595–1611, has distinct Viewer/Browser commands, but Browser
passes `effectiveTor()` into [RequestUtils](../../app/src/main/java/crypto/crab/app/purl/utils/RequestUtils.java#L42),
lines42–68. That dispatcher keeps Tor/onion and I2P inside pURL; only ordinary
Tor-off can launch externally, with in-app fallback. [AboutActivity](../../app/src/main/java/crypto/crab/app/purl/ui/AboutActivity.java#L460),
lines97–98 and460–461, through [TorActivity](../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java#L98),
lines98–99, also uses this dispatcher.

Canonical main `b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d` additionally has
`app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibrarySession.java:113`
reading the legacy boolean for Raw archive links and line545 reading it for
Direct/Tor live transfer. This file differs from the older prototype worktree;
do not use its local line numbers as canonical-main proof. The inspected canonical
file SHA256 is `96a662ca67cfad994b8bbcb035e5a30056d65ed30182838488013e0b44708ca2`.
Retrieve that exact source with:

```bash
git show b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d:pUrl/app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibrarySession.java
```

**Correction criterion:** record existing and proposed outcomes for every
affected entry, including open Nym Browser/About/default decisions. Test absent/
true/false legacy values, unknown new values, per-visit overrides and stale
defaults, both skin scopes, website actions and unchanged live-transfer routing.
A legacy `false` must not accidentally open an explicitly selected Nym visit
externally. This finding selects neither a new preference schema nor Nym live
transfer; it prevents migration from silently changing an unrelated consumer.

### R5 — Medium: add B-5 logging privacy across the process boundary

The plan has no B-5 implementation/test row. Prototype
[native error construction](../../tools/nym-prototype/native/src/lib.rs#L22),
lines22–35 and76–84, collects dynamic verifier warnings and includes them in
startup errors. The [service](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L46),
lines46–48 and74–86, forwards exception details. Existing
[NetworkLoggingTest](../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NetworkLoggingTest.java#L85),
lines85–111 and184–203, exercises Direct/Tor and filters its own PID. This is
a coverage gap, not a finding that those Nym details were observed in Logcat.

**Correction criterion:** add the B-5 preservation requirement and debug/release
synthetic request/failure markers with positive observation controls for main
and the Nym worker on an authorized disposable emulator. Preserve the separate
permitted in-app inspector behavior. This does not authorize Nokia logs or change
the phone-access restrictions.

## Code-backed improvement options

- Reuse the production I2P parent-death fence and the existing native-form/provider
  tests identified in R2/R3 instead of designing unrelated substitutes. Their
  scope still needs Nym-specific assertions and original ownership.
- Keep Zingo/Stargate comparisons. In pinned Zingo,
  [port selection](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/src/nym_proxy.rs#L435-L444)
  obtains a free port and drops its socket; [startup](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/src/nym_proxy.rs#L315-L332)
  later configures/returns that address. Its
  [FFI liveness check](https://github.com/zingolabs/zingolib/blob/bb4b42def2f9be982f4bed4e231b8dd1148b2cd3/zingo-netutils/nym-proxy-ffi/src/lib.rs#L360)
  uses SOCKS method selection. That prior art remains useful, but does not supply
  R1's original-listener provenance. Do not select a different port as the entire fix.

## Independently verified evidence and limits

The reviewer checked all three changed planning files,33 local source identities/
line counts,15 canonical production matches, seven external Git blob identities
and the historical P-061 evidence-document digest. The four dependency sources
below matched exact crate archives whose SHA256 values match Cargo.lock.
The implementer separately rechecked those archive/source-byte matches when
recording this result. No P-063 implementation or runtime gate is satisfied by
these source checks. Integration, compatibility, DNS/resource cost and recovery
on the integrated app remain unmeasured.

| Locked package | Crate archive SHA256 |
|---|---|
| nym-sdk1.21.6 | `52a1041dd5fd7954818b87980c8b1d6a439e0607a07442602482b85241959735` |
| nym-socks5-client-core1.21.6 | `ce677a263c3582c488787a84a229a0373c4350dec10c7d162b6b7d9289800038` |

| Source inside that archive | Full-file SHA256 |
|---|---|
| nym-sdk/src/mixnet/client.rs | `a4625b9e62f56e6d32c4be1dcff31ea4ffe0f1ca136dba3b64b939c6d8b128bc` |
| nym-sdk/src/mixnet/socks5_client.rs | `6a160739aa14f97ff36af8588000f3684d2d99fa1360fe74d226350d835397d5` |
| nym-socks5-client-core/src/lib.rs | `bbc65e11026449fee9bc24502fb70352e3e3dee25f824c96a913b295472c2636` |
| nym-socks5-client-core/src/socks/server.rs | `9b9496b48eefebbdf8fc89feb71db80850b9c27612e8e599809fbb60dec29b7a` |

No dependency source or artifact was changed. The selected four independent
routes, absence of a pURL backend and phone-wide-routing restriction remain
the requested scope. Correct the plan and record the explicit decisions before
implementation; obtain a new actual review verdict for a revised proposal.

## Subsequent implementer verification

At the user's next instruction, the implementer independently traced all five
findings against source and the locked SDK, checked the possible guards and
confirmed them as plan gaps with explicit runtime limits. The [verification and
disposition record](P-063-findings-verification.md) documents each proof chain
and the authorized ticket corrections. The first-round verdict above applies
to the original snapshot.

## Second independent review

On 2026-11-20, `/root/p063_plan_review_round2` returned **APPROVE for plan
readiness** on `777a8b868adbc8a1bd352c80f2420fc7b9c01e8d`. The reviewer ran
in fresh context on `gpt-6.2-astra` at high reasoning effort and compared the full
revised plan with the first-round snapshot `d721d45fc24adb914e38d9613898eb18fa1aa79b`.
It found no remaining blocking scope or sequencing defect.

| Finding | Disposition on the revised plan |
| --- | --- |
| R1 · Listener ownership | **Resolved.** In the locked SDK, `nym-sdk/src/mixnet/client.rs:908–924` returns a client after starting the listener task. `nym-socks5-client-core/src/socks/server.rs:66–68` binds inside that task. The [listener gate](../plan/tickets/P-063-nym-viewer-integration.md#engineering-gates-confirmed-by-source-verification) requires successful bind and current authority from the original worker before either traffic path opens. It distinguishes delayed, failed, occupied, stale and terminated listeners. |
| R2 · Parent loss | **Resolved.** The [prototype worker](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L23) retires on commands. The plan gives the worker responsibility for abandoned, starting and ready cases and requires a fresh parent to reconcile its predecessor. The [I2P watchdog and parent-death handling](../../app/src/main/java/crypto/crab/app/purl/i2p/I2pPreparationService.java#L65) supply a production pattern to evaluate. |
| R3 · Reachable native tests | **Resolved.** Milestone 1 checks intercepted delivery, current lease and native refusal with scripts and form consent off. Milestone 2 checks an explicitly consented original native POST with an independent destination receipt and zero adapter reconstruction. This follows the [production load block](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1992) and [POST handoff](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1390). |
| R4 · Entries and defaults | **Resolved.** The [entry inventory](../plan/tickets/P-063-nym-viewer-integration.md#entry-and-default-consumer-inventory) covers the [Browser dispatcher](../../app/src/main/java/crypto/crab/app/purl/utils/RequestUtils.java#L42), both Cleaning skins, About, Visit, bookmarks, Settings and initialization. It also distinguishes Raw links and Direct/Tor live transfer, which separately read the old preference in canonical `PrivateLibrarySession.java:113,545` at `b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`. Cases cover legacy, unknown, stale and overridden values through real dispatch. |
| R5 · Cross-process logging | **Resolved.** The [native failure string](../../tools/nym-prototype/native/src/lib.rs#L76) can include dynamic verifier text, while the [existing test](../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NetworkLoggingTest.java#L184) captures only its own PID. The plan requires debug and release checks with synthetic request, startup and failure data and independent capture controls in both the main process and original worker. |

The reviewer independently verified 47 local source entries, 26 canonical matches
and the separate canonical Library file. It checked three archive hashes against
`Cargo.lock`, the five dependency sources and the historical P-061 evidence digest.
The documentation diff passed `git diff --check` and topic-board regeneration in
memory produced identical content. The verdict covers plan readiness based on
source inspection. The integrated build and device checks remain pending.

The reviewer suggested using a stylesheet for milestone 1's scripts-off
subresource receipt. The [viewer disables automatic images in that state](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1875),
and the [existing coverage fixture](../../app/src/androidTest/java/crypto/crab/app/purl/tor/TorCoverageTest.java#L57)
already counts proxied stylesheets separately. This is an optional refinement.
Selection and migration, session lifetime, destination policy, identity and
resource limits, compatibility and the listener-proof mechanism remain explicit
decisions ahead of their dependent work.
