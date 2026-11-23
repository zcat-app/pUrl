# P-063: verification of the five plan findings

On 2026-11-15 the implementer independently checked [Astra's report](P-063-plan-review.md)
against executable SDK/application/test source and the possible guards below.
Pre-correction snapshot: `c9b48d8`; original independently reviewed plan:
`d721d45fc24adb914e38d9613898eb18fa1aa79b`. Canonical production comparison:
`b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d`.

All five are **verified plan gaps**, with the limits stated below. This source
analysis establishes no new runtime failure. No SDK/application/test code,
product SPEC, UI or phone state changed. No build, Android test, system-log
collection or phone access was performed.

## R1 listener ownership verified

**Proof:** locked `nym-sdk1.21.6/src/mixnet/socks5_client.rs:138–151` sets the
bind address and calls `connect_to_mixnet_via_socks5()`. SDK
`src/mixnet/client.rs:908–924` calls `start_socks5_listener()`, then returns
`Ok(Socks5MixnetClient { ... })` without a bind result. Core1.21.6
`src/lib.rs:96–105,147–155` returns `()` after spawning `serve()`;
`nym-task1.21.6/src/spawn.rs:34–39` uses `tokio::spawn` on Android's non-wasm
branch. Core `src/socks/server.rs:66–68` performs the fallible async bind inside
that task. SDK `socks5_client.rs:161–162` only formats configuration.

Prototype [native start70–89](../../tools/nym-prototype/native/src/lib.rs#L70)
returns that address and reports stage4. [Session readiness123–143](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L123)
accepts the current event/string without a bind receipt. The spawned task can
execute after the caller returns or fail its bind; the return path contains
neither positive nor negative listener acknowledgement.

**Guards checked:** authenticated Binder/UID/generation proves the address sender,
not a successfully bound listener. The [port precheck90](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymViewerProbe.java#L90)
does not reserve the port until SDK bind. A SOCKS greeting establishes protocol
response, not provenance. No substituted listener or misrouted Nokia request
was observed or claimed. Deliberate borrowing of a valid listener remains a
separate product decision.

**Correction:** E19, the original-listener engineering gate, milestone1,
acceptance and verification require positive original-worker successful-bind/
lifetime proof, with delayed/failed/stale/occupied-endpoint cases. Both traffic
paths refuse without current proof. The actual source/API mechanism remains
an explicit engineering task; an existing suitable callback is not presumed.

## R2 worker cleanup after parent loss verified

**Proof:** the parent's [ServiceConnection42–50](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleSession.java#L42)
links to worker death. Reading the entire [Nym worker23–97](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L23)
finds explicit RETIRE_UNSTARTED/STOP/ABORT retirement only. START stores the
caller and launches native work. Reply failure at86 is ignored. There is no
parent-Binder death link, unclaimed watchdog, `onUnbind` retirement or
`onDestroy` cleanup hook. A dead parent cannot execute its own Stop code.

**Guards checked:** a non-exported bound service does not supply the missing
worker-owned SDK teardown in this source. Android may destroy or retain the
process; these files establish no finite retirement witness for that outcome.
This verifies the missing owner/test requirement, not an observed surviving orphan.

**Existing option:** [I2pPreparationService65–76,102–112,301–306](../../app/src/main/java/crypto/crab/app/purl/i2p/I2pPreparationService.java#L65)
has an independent unclaimed watchdog, parent-death fence and terminal destruction
path. Reuse the relevant pattern without importing unrelated I2P policy or its
process-file inspection assumptions.

**Correction:** E20, worker/parent engineering gate, milestone1, acceptance and
verification cover claim-before-SDK-work, abandoned binding and fresh-parent
reconciliation. Require independently observed unclaimed/starting/ready original
retirement, no premature successor and no replay. Normal background/sharing
policy remains open.

## R3 native-path milestone sequencing verified

**Proof:** [WebActivity1992–1994](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1992)
blocks native network loads with scripts off unless consent **and** native-route
readiness hold. [1373–1398](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1373)
releases an explicitly consented original POST to Chromium. The existing
[test189–198](../../app/src/androidTest/java/crypto/crab/app/purl/utils/NativeFormForwardingTest.java#L189)
requires native delivery and zero adapter POST reconstruction. The original plan
assigned forms to milestone2 but required a scripts-off native positive in1.

**Guards checked:** [HeadlessViewer110,226](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/HeadlessViewer.java#L110)
unblocks native fixture loads and returns selected URLs to Chromium. That
diagnostic behavior is not the production no-consent path. Adapter-fetched HTML/
images alone are not native-delivery proof.

**Correction:** milestone1 now verifies the ordinary intercepted page, current
native lease and no-consent native refusal. Milestone2 requires a consented
original native POST/destination positive and separate adapter evidence.
[Provider fallback99–127](../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/TorContainmentFallbackTest.java#L99)
and [ready/unavailable native coverage187–201](../../app/src/androidTest/java/crypto/crab/app/purl/tor/TorCoverageTest.java#L187)
are explicit adaptation inputs. Final functionality is preserved; no fixture
bypass is selected and no Nym result is inferred from those Tor tests.

## R4 entry and default consumers verified

**Proof:** [PurlActivity492–495,534–605,1595–1611](../../app/src/main/java/crypto/crab/app/purl/ui/PurlActivity.java#L492)
separates Viewer/Browser but passes `effectiveTor()` to Browser dispatch.
[RequestUtils42–68](../../app/src/main/java/crypto/crab/app/purl/utils/RequestUtils.java#L42)
keeps I2P/Tor/onion internal; ordinary Tor-off alone attempts an external launch
and has an internal fallback. The original blanket Browser description was
therefore inaccurate. [AboutActivity460–461](../../app/src/main/java/crypto/crab/app/purl/ui/AboutActivity.java#L460)
and [TorActivity98–99](../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java#L98)
use the same dispatcher.

Canonical-main `app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibrarySession.java:113,545`
separately reads the old boolean for Raw and live transfer. Its lines differ
from the older worktree; canonical SHA256 is
`96a662ca67cfad994b8bbcb035e5a30056d65ed30182838488013e0b44708ca2`.
Reproduce source and the call-site inventory with:

```bash
git show b358e34d6ba0deb7e8767b33e9c2c1431b6a6d7d:pUrl/app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibrarySession.java
rg -n 'isAppUseTor\(' app/src/main/java
rg -n 'websiteVisitRequest\(|viewerIntent\(' app/src/main/java/crypto/crab/app/purl/ui
```

**Guards checked:** an open migration decision did not enumerate these consumers
or correct Browser's baseline. Even next-visit-only Nym selection needs explicit
dispatch/status handling. Updating shared defaults must not alter the unrelated
Direct/Tor transfer contract. No new preference schema or Nym transfer is selected.

**Correction:** E22 and the entry/default inventory include Cleaning commands/
skin scopes, About, Visit, saved-link/editor entries, Settings/App and canonical
Library readers. Milestone3, acceptance and verification require legacy absent/
true/false, unknown new values, stale/recreated defaults and per-visit overrides,
with observed dispatch. Proposed Nym outcomes stay explicit decisions.

## R5 cross-process routine logging coverage verified

**Proof:** [native22–35,47–48,76–84](../../tools/nym-prototype/native/src/lib.rs#L22)
captures warnings in memory and formats a dynamic startup failure; [service48,74–86](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/NymLifecycleService.java#L48)
forwards details by Binder. [NetworkLoggingTest85–112](../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NetworkLoggingTest.java#L85)
checks Direct/Tor only. Its [capture184–203](../../app/src/androidTest/java/crypto/crab/app/purl/ui/web/NetworkLoggingTest.java#L184)
has a positive marker but filters the test process's own PID. The original plan
had no B-5 source reference or test row for Nym's new process boundary.

**Guards checked:** in-memory/Binder diagnostics alone do not establish a system-
log leak. A clean main-PID capture establishes no worker coverage. The verified
finding is the missing requirement/test, with no Nym disclosure observed.

**Correction:** B-5, E23, an engineering gate, milestone2, acceptance and the risk
matrix now cover separately controlled main/worker synthetic normal/start/failure
paths in debug/release on an authorized disposable emulator. Preserve the in-app
inspector and documented platform/page-console limits. Nokia logs remain outside
the authorization. These runtime checks are planned, not run.

## Evidence and disposition

The evidence manifest retains the original33 source identities and adds a separate
`findingVerification` section for added local/canonical code, exact locked
crate/archive/file hashes, spans and the guards checked. Dependency source bytes
were compared with archives whose SHA256 matches Cargo.lock. Link/hash checks
are documentation preparation, not acceptance-test executions.

Preparation checks passed:110 local document links/anchors,47 unchanged local
code hashes, the canonical Library identity, three locked crate archives and
their five cited source files, all five finding dispositions and unchanged
topic-board regeneration. `git diff --check` passed. Only documentation changed.

All five findings have corresponding authorized plan corrections. Astra's actual
**REWORK** on the original snapshot remains preserved. A new independent verdict
on this revision is still open. No implementation, SPEC/UI approval or runtime
success follows from this verification.
