---
id: P-047
title: Establish a bounded local scanner and definition policy for private archives
status: deferred
kind: investigation
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
design_refs: []
---

# P-047: Establish a bounded local scanner and definition policy for private archives


## Current decision — 2026-10-17: deferred optional scanner

The user confirmed that P-047 stays **deferred** and its existing work is preserved.
ClamAV/LibreAV integration, definition acquisition and further scanner runtime work
are not selected. Mandatory malware scanning is removed as a dependency of P-048,
P-051 and their supported content workflows under the approved optional-scanner
policy in SPEC B-10/B-11/D-4. This does not complete or enable those workflows;
format validation, bounded raster sanitization, actual worker retirement, storage,
routing, UI and independent implementation review remain required.

**Analysis and change plan.** The previous mandatory scanner gate blocked candidate
publication even for saved text. The investigation has not established full-engine
Android operation or an affordable full-definition memory footprint. Retaining that
gate would make unrelated delivery depend on the deferred port; removing all content
checks would discard necessary protections. The selected alternative is optional
future scanning, with an honest **Not scanned** state and the existing structural,
renderer and ownership controls retained. A future requested scan must report actual
coverage and exact-byte/engine/definition/policy identities; detection, incomplete,
unavailable, stale, error or cancelled results cannot become a successful scan or
silently continue the action requested with scanning. No always-successful provider,
cloud fallback, engine dependency or generic plugin framework is introduced now.

Order: preserve existing scanner work on `codex/p047-local-scanner-deferred`;
update SPEC and current P-048/P-051 planning, remove the P-048 front-matter blocker,
annotate historical proposals, then regenerate the board. Verify the bounded diff,
local links, preservation branch content, unchanged staging/unrelated sources and
absence of remaining active mandatory-scanner dependencies; obtain fresh Astra/high
review of this policy/documentation change. No Android build or device run is needed
for documentation only, and none is claimed. Raster runtime and other feature gates
remain open; this decision is not permission to bypass them.

The preservation branch snapshots the existing integrated source plus the current
P-047 ticket, compatibility research and scanner-options review. Ignored source,
prerequisite builds, failed runs and evidence remain in their original local scratch
paths; they are not Git-tracked by that branch. The separate P-051 worktree is retained.
All older scanner requirements/checkpoints below describe the deferred investigation
and its former mandatory dependency, superseded by this current decision and SPEC.

**Verification and independent review.** Documentation checks passed: diff
whitespace, new local links/anchors, board regeneration/idempotence, no remaining
P-047 front-matter blockers, exact preservation-branch content and unchanged
staging/unrelated-source guards. Fresh-context `gpt-6-astra/high` reviewer
`/root/p047_optional_policy_review` returned **APPROVE**, with no blockers or
missing documentation checks, for diff SHA256
`1993ca88b5cc4add53a61b0c8066a408f97cddd113f7e4ae538ac4da33841f83`.
The actual verdict is retained at
`.scratch/P-047-optional-scanner-policy-20261017/independent-review.md`.
Preservation commit: `2eea26623e2076f2bf72337bb135260652ca132b`.
This post-review record changes no reviewed policy; scanner status stays deferred.
No Android build/device execution or scanner/feature completion is claimed.

## Problem and evidence

The selected feature requires local malware scanning before received/captured
private content can be previewed, kept, shared or explicitly exported. A structural
archive validator and fixed scripts-off viewer policy do not fulfill that scan.
The user asked whether a lighter ClamAV is possible. This investigation must return
one concrete executable discriminator, actual resource/compatibility evidence and
the coverage decisions needed before integration. It does not authorize a reduced
rule set to be described as equivalent antivirus, or select the project license.

2026-10-08 source research identifies [ClamAV1.5.4](https://github.com/Cisco-Talos/clamav/releases/tag/clamav-1.5.4)
and [Termux's Android recipe](https://raw.githubusercontent.com/termux/termux-packages/master/packages/clamav/build.sh).
Freeze the proposed source to tag`clamav-1.5.4`, [commit
fa59fca15872bb8a914ba4c68188bcc8a502cbdf](https://github.com/Cisco-Talos/clamav/commit/fa59fca15872bb8a914ba4c68188bcc8a502cbdf),
official production tar`clamav-1.5.4.tar.gz`, expected SHA256
`1af1117a228f1b5bc7fa91a0dabc37848a99e7d25188e9be8043332ce721dfd3`.
The expected digest comes from the inspected Termux recipe, not a locally downloaded
and authenticated artifact. [Upstream GPLv2 source](https://raw.githubusercontent.com/Cisco-Talos/clamav/clamav-1.5.4/COPYING.txt)
and [embedding guidance](https://docs.clamav.net/manual/Development/libclamav.html)
require a separate distribution decision; no project-license change is selected.
The exact release identity, expected source digest, inspected build/API seams and
unavailable patch receipts are recorded in `.scratch/local-scanner-feasibility-2/source-receipt.md`.
The proposed candidate is **libclamav-only with its bytecode interpreter and the
unchanged full official main/daily/bytecode definitions**. It removes desktop apps,
daemon/update integration and LLVM JIT dependencies; it does not establish smaller
definition memory. No official Android Lite SDK, maintained pURL-ready JNI wrapper,
or authoritative signed small archive-only Talos feed was established.
The [tagged build options](https://raw.githubusercontent.com/Cisco-Talos/clamav/clamav-1.5.4/CMakeOptions.cmake)
and [CMake entry](https://raw.githubusercontent.com/Cisco-Talos/clamav/clamav-1.5.4/CMakeLists.txt)
expose the libclamav-only/interpreter seam and require CMake>=3.17 and Rust. Engine
dependencies include OpenSSL,zlib,bzip2,libxml2,PCRE2,Iconv and JSONC. Termux uses
additional Android patches, support libraries and a syncfs shim; full patch bodies
and an immutable recipe commit were initially unavailable through the source tool.
The follow-up below freezes them and verifies sequential source application.
There is still no established APK dependency closure from the recipe alone.

The current archive parser admits at most16MiB input,2MiB HTML,256parts and512links.
Existing B-4 archive behavior and privacy limitations remain authoritative. Current
app storage is not evidence of encryption at rest; pending content and new library
ownership must exclude both cloud and device-transfer backups. No transfer protocol
is selected by this ticket; live versus asynchronous delivery remains a separate
owner choice. No cloud scan of bytes, hashes, URLs or filenames is proposed.

## Approach and boundaries

### Alternatives and causal distinction

| Approach | Evidence and likely value | Unresolved cost or consequence |
| --- | --- | --- |
| libclamav-only, interpreter, official definitions | Tagged upstream build option and actual Termux Android recipe; preserves the intended standard signature/unpacker baseline | JNI/Android patches, full-definition memory/load latency, signed updates and GPL-compliant distribution remain gates |
| Same engine with fewer definitions/parsers | Can reduce rule/parser costs only if measured | Coverage changes; custom-rule-only loading can also remove bytecode unpackers and certificate rules; no supported small Talos profile established |
| YARA4.5.8 with a reviewed curated subset | Documented [embeddable C API](https://yara.readthedocs.io/en/stable/capi.html); [Signature Base](https://github.com/Neo23x0/signature-base) documents curated LOKI/THOR Lite rules | Targeted matching rather than full AV; no pinned archive-focused subset/feed established; external variables, modules, per-rule licensing and update ownership need selection |

YARA's engine is BSD3; Signature Base currently uses Detection Rule License1.1
with possible individual rule exceptions. Its required attribution also applies to
match messages. A proposed subset must list exact rules, licenses, supported inputs
and exclusions, rather than silently dropping unsupported external-variable rules.
This is a credible alternate path if full ClamAV fails the measured envelope, not
permission to replace requested malware scanning with MIME/HTML validation. Scan
bounded decoded archive parts as well as the original; plain raw YARA matching is
not a substitute for a MIME/archive decoder. Its API documentation currently labels
version4.4: verify the exact4.5.8 headers before implementation.

### Scanner ownership and result states

Plan a provider interface whose states distinguish unavailable/loading/ready,
complete-no-detection/detection/incomplete/error/cancelled. A native crash, limit,
unsupported inspection, timeout, encrypted uninspectable object, definition failure
or missing definition never becomes clean. Definition errors or stale results keep
quarantine and Delete only; an explicit update/rescan can recover. Do not auto-render
quarantined HTML/media, extract generic received files, open/install them, or write
remote names to public storage. Structural validation remains an additional gate.

The coordinator owns immutable bytes, read-only descriptors, exact byte digests,
generation IDs and admission actions. The scanner owns only a bounded per-job
temporary directory and supplied descriptors. Native errors return bounded enums
and sanitized detection IDs, never payload snippets or URLs in routine logs. Use
a separate, non-exported scanner process with no delegated network channel; verify
its actual UID/permissions and descriptor access. A remote `android:process` alone
does not remove INTERNET. An isolated-service design needs positive API26 descriptor,
definition and diagnostic-memory evidence before claiming network isolation.

One job/engine at a time avoids overlapping full-definition reload peaks. Load a
validated candidate only after quiescing/freeing the old engine; this intentionally
pauses admission. Do not substitute the old engine if its freshness has expired.
Owner-process death alone does not prove a separate scanner retired. Durably
register owner epochs, operation generations and worker incarnations before handing
out writable authority. Restart fences old publication and reconciles live workers;
uncertain retirement keeps bytes/reservations charged and prevents replacement.
Establish actual worker death/descriptor retirement before deleting pinned stages
or releasing quota. A bounded owner-only-death fixture must test a separate worker
holding an output descriptor, independently of whole-app and worker-only death.
No automatic resumed scan or publication follows recovery.

Cancellation invalidates the job token immediately, preventing preview/Keep/Send,
then aborts scanning where supported. New scanner callbacks abort; legacy pre-scan
CL_BREAK means skip/clean and must not be used as cancellation. Load/compile progress
callbacks cannot currently cancel. A watchdog ends the owned worker process if it
does not exit; start no replacement until process death is observed. Killing a worker
is incomplete, not clean. Cleanup must not remove a currently leased immutable file.
These callback distinctions come from the [exact1.5.4 public header](https://raw.githubusercontent.com/Cisco-Talos/clamav/clamav-1.5.4/libclamav/clamav.h),
not the older generic embedding examples.

### Exact generations, authentication and result reuse

Record each official main/daily/bytecode container and its matching external
signature: exact SHA256, authenticated version/build time, functionality level,
signature count and byte length; include engine/build/parser/options/trust-store
identities. No exact database generation was downloaded in this research. The
updater uses pURL's selected controlled route; stock Freshclam DNS/HTTP behavior is
not adopted. It fetches only known update endpoints, uses temporary no-backup owned
storage, authenticates before decompression/load, enforces compressed/expanded/disk
bounds and handles hostile headers/patches. Prefer complete signed CVD generations
for the first gate; CDIFF support is additional parsing/update work, not required
to establish feasibility. Require current external `.sign` verification with an
app-owned trust store, reject unsigned/legacy fallback, missing companion signatures,
incompatible functionality, partial files and rollback. A hash is integrity metadata,
not update authority. Trust-root rotation needs a reviewed app/update mechanism.
Exact1.5.4 source supplies `certs/clamav.crt`, PEM SHA256
60200e4b4b1b1b7257bb4550487aeb142034341f3300a8526e77a3134a940e9d and certificate
SHA256 fingerprint6B3D4E1B5E26318C0BB6A22FB1206D287FA3FB0C5FE34EEBBF8613954F8A64A7.
Lib-only does not install it; provision an exact owned trust directory explicitly.
The companion path is `<name>-<authenticated-CVD-version>.cvd.sign` beside the CVD.
`cl_cvdverify_ex(..., ownedCertDir, CL_DB_FIPS_LIMITS)` requires external verification
without legacy fallback. Applying that same flag to engine loading also disables
`.fp` and MD5/SHA1 trust methods; separate immutable-generation authentication from
the engine-load policy and test both. No definition/container companion was acquired
or authenticated in this source gate. See the [source closure report](../../verification/P-047-source-closure/report.md)
for exact source, root identity/validity, policy and memory limitations.
The [upstream1.5 signing explanation](https://blog.clamav.net/2025/10/clamav-150-released.html)
documents the new external-signature path and the legacy fallback when absent.

Publish an exact generation directory and a small journal atomically only after all
components authenticate, load, compile and pass sentinel controls. Crash at any step
leaves the last authenticated complete generation or unavailable. Store latest-seen
component versions to resist rollback, and prevent symlink/path traversal, unrelated
directory loading and writes to active generations. A high component version alone
does not prove a coherent generation. Network transport can withhold a newer release;
define freshness from the authenticated daily build time, not fetch time. Freshness
interval, clock-rollback handling and manual offline provisioning are owner decisions
after update feasibility; neither an arbitrary successful fetch nor a clock change
silently refreshes stale definitions.

A scan result is reusable only for the same immutable original/decoded-byte set,
engine/build/definition/trust generation, parser/limit policy and permitted action.
Recheck freshness at Preview/Keep/Send/Downloads admission. New definitions, changed
bytes, expired freshness, changed options/limits or errors invalidate reuse. A kept
archive is not deleted solely because a future rescan cannot complete; block newly
gated actions and offer explicit recovery/Delete. Definition/storage quotas and
pending cleanup exclude backups and must not evict user archives silently.

## Implementation and test plan

### Earlier isolation discriminator after prerequisite execution

The pinned NDKr29 and isolated Rust1.88/x86_64 Android target are now provisioned
only in ignored scratch. JSON-C0.19, zlib1.3.2, bzip2 1.0.8 and libiconv1.18 have
actual static-PIC API26 target builds and owned-prefix receipts. These are
prerequisites, not ClamAV/JNI or scanning results. The initial Snap CMake launcher
escaped the resource scope; retain that invalid resource measurement. A direct,
pinned installed CMake executable and per-compiler scope assertions corrected it;
the relevant builds then passed within the unchanged limits.

Before larger engine builds, test the process/filesystem premise. Exact1.5.4 public
`cl_load` and external authentication use paths, sibling signatures and a certificate
directory. Its HTML/MIME parsers create and reopen temporary files even with memory
input. Internal CVD descriptor streaming/`cli_dbio` are adaptation seams, not an
existing public descriptor-only loader. [API26 isolated-app policy](https://android.googlesource.com/platform/system/sepolicy/+/android-8.0.0_r1/private/isolated_app.te)
and [API36 policy](https://android.googlesource.com/platform/system/sepolicy/+/android16-release/private/isolated_app_all.te)
allow supplied app-data descriptor operations while forbidding file opening;
app-data create rules exclude isolated services. `Context.getCacheDir()` returns
package cache rather than proving isolated-UID writable scratch. These source facts
predict a mismatch; vendor/runtime results remain unmeasured.

Run one small diagnostic APK with plain Application, owner INTERNET permission and
one non-exported isolated Service, before proceeding with broad port work. Use only
owned synthetic no-backup fixtures below16KiB, bounded result8KiB, one transaction,
10-second owner deadline, no sockets/resource-opening broker delegated to the worker
and no public/private destination. Positive controls prove owner file operations,
exact supplied RO-descriptor reads and separate supplied RW-descriptor writes.
Independently record absolute/proc-FD definition reopen, sibling/certificate lookup,
cache/scratch mkdir/create/reopen and directory-FD-path attempts. Owned numeric
IPv4/IPv6 loopback TCP/UDP fixtures must establish owner-positive receipts beside
isolated native socket-creation errno. Require EACCES/EPERM at creation in this
selected gate; close and record an unexpectedly created socket, fail the hypothesis
and reassess rather than inferring later connect/send containment. Those later
calls are not measured. Unavailable IPv6 is not a negative pass.
Record SDK/ABI/page size/UID/domain where readable and bounded status/errno only.
Observe worker/Binder death and descriptor retirement before cleanup/replacement.
Run API26 and36, under the existing serialized memory guard; clean ordinary APKs
must exclude diagnostic code afterward. No production or SPEC change is selected.

If descriptor reads pass but required reopen/create paths fail, reassess the
unmodified public-API isolated-worker approach before further native builds. Compare
explicit FD/trust/unpacker-I/O adaptation against named targeted coverage; neither
moving hostile parsing into the network-permitted owner nor disabling unpackers
silently preserves the chosen contract. Unexpected access requires UID/domain/flag
investigation. This discriminator does not establish native scan or full-feed
resources, and its result cannot close the remaining acceptance boxes below.

1. Freeze all Termux Android patch bodies/commit and a verified official1.5.4 source
   tar, dependency/Rust lock/trust-store/license manifest. Establish usable pinned
   NDK and CMake without modifying production dependencies. Stop at an unsupported
   port seam; do not enter a broad port loop or use old engine binaries. Project
   license/distribution compatibility must be resolved before shipping integration.
2. Build one standalone native/JNI discriminator, outside the production app, with
   `ENABLE_LIBCLAMAV_ONLY=ON`, `BYTECODE_RUNTIME=interpreter`, no apps/Freshclam/JIT.
   Cross-target API26 arm64-v8a and x86_64 first. Verify all transitive ELF symbols,
   DT_NEEDED libraries, LOAD/RELRO alignment and actual APK ZIP alignment; then load
   and scan in an actual API26 x86_64 process. Runtime receipt states SDK, actual ABI,
   page size, dependency closure and build/source hashes. This separates Android
   port/packaging failure from full-definition resource failure. No prepared JNI or
   tiny-signature result counts as standard-definition feasibility.
3. In that same bounded harness, load/compile a tiny owned harmless positive rule,
   benign negative and official EICAR control; exercise descriptor replacement,
   nested/base64 MIME, archive limits and rejection. Use no real malware/private
   files. Then, only with the orchestrator's heavy slot, test one authenticated exact
   full generation and measure peak RSS/PSS, native/Java load and scan allocation,
   compressed/installed libraries, disk peak (active+candidate+scratch), cold/warm
   load/compile time, scan latency/bytes and CPU time. A synthetic detection checks
   wiring, not detection adequacy. Record all limit returns and actual decoded parts.
4. Provisional **experiment** envelope: one worker,512MiB scanner RSS stop,512MiB
   definitions-on-disk cap including candidate+active,128MiB scratch,60s load/compile,
   30s scan and2s cancellation grace before worker termination. Input16MiB archives
   and proposed64MiB generic payloads are separate cases. These are conservative
   discriminator limits, not accepted product defaults or promises. Measure total
   app+scanner PSS and archive decoder/raster/update peaks before a product budget;
   refuse the full-definition candidate if it exceeds the envelope rather than
   raising it silently or pruning rules. The host watchdog/runner must enforce the
   envelope; API limit options alone are not a complete allocation/CPU bound.
5. Test wrong/tampered/missing `.sign`, wrong trust root, unsupported flevel, stale
   time, rollback, mismatch, truncated/oversize downloads, update cancellation and
   crash at every publication step with small owned test generations. Compare
   cold/warm results and exact-generation reuse invalidation; verify no network
   from scan jobs and route-appropriate update DNS/HTTP with positive controls.
6. Complete the packaging matrix for existing advertised arm64-v8a/armeabi-v7a/x86/
   x86_64, API26/current SDK,4KiB and genuine16KiB arm64 where available. Alignment
   checks or emulated16KiB x86 results do not fill physical ARM cells. Use Android's
   [native page-size checks](https://developer.android.com/guide/practices/page-sizes).
   Explicitly report unavailable cells. A no-network scanner service's cancellation,
   forced crash/OOM, process death, recreation, owned cleanup, blocked replacement
   and UI responsiveness need runtime proof before integration.

**Next executable discriminator:** the earlier synthetic isolated-service gate
above, on API26 and36. Only after its filesystem/process premise is resolved may
steps1–2 and step3's tiny-rule scan proceed, capped to one source version and one
standalone harness. If that native gate fails the Android seam, report
the exact missing API/library/patch/toolchain and compare YARA before more port work.
If it passes, standard-generation load is the next independent resource discriminator.
If that fails, the owner must choose explicit targeted coverage versus a different
local engine/service arrangement; no full-scanner promise is satisfied by tiny rules.

## Acceptance

- [x] Exact engine candidate/release/license/build/API source receipts and local
      compiler/SDK inventory, with observed-versus-unmeasured distinctions.
- [x] One bounded Android port discriminator, subsequent full-definition resource
      gate and credible curated-rule alternative; no coverage-equivalence claim.
- [ ] Pinned Android patch/dependency/toolchain receipts and actual standalone
      API26 JNI scan/packaging result, including failure if unsupported.
- [ ] Authenticated exact full generation and measured load/scan/disk/cancel/crash
      bounds; fixed publication/freshness/reuse policy proven with synthetic failures.
- [ ] License/distribution, required threat coverage, freshness, offline recovery
      and final resource envelope accepted by the owner from concrete results.
- [ ] Exact behavior amendment reviewed and explicitly approved before production
      changes; meaningful integration/privacy/lifecycle tests and independent review.

## Verification

Source-only research performed2026-10-08. No Gradle/emulator/native build, dependency
installation, scanner execution, full database/rule download, cloud/private scan,
transfer, production or SPEC edit, staging or commit occurred in this stage.
Read-only receipt: `python3 .scratch/local-scanner-feasibility-2/inventory.py`;
output `.scratch/local-scanner-feasibility-2/inventory.json`. GCC13.3, Rust/Cargo1.88
and only host Rust target are installed. The configured SDK has no `ndk/` or `cmake/`;
PATH has no clang or ninja. `/snap/bin/cmake --version` exits1 because snap confinement
cannot initialize in this sandbox. These are actual tooling observations, not proof
that an Android port is impossible. That agent attempted no permission escalation.
Root subsequently ran the read-only `cmake --version` outside the sandbox as the
ordinary user: **CMake4.4.4 is available**. Snap confinement was a sandbox limitation,
not a missing host installation. Android NDK/Rust targets and frozen port dependency
closure remain unestablished; no scanner build or toolchain installation occurred.

Follow-up source-only closure froze Termux commit
12b5f6165976ce4e626aa4485820bb6787079654 and all nine patch bodies/recipe helpers.
The official63,702,396-byte ClamAV1.5.4 source tar was downloaded within128MiB/120s
bounds; calculated SHA256
1af1117a228f1b5bc7fa91a0dabc37848a99e7d25188e9be8043332ce721dfd3 matches the
immutable recipe. Nine patches apply sequentially in actual sorted recipe order to
a fresh selected-source copy, with offsets and three fuzz2 hunks recorded. Literal
path tokens remain unadopted; this is source-operation evidence, not a configured
Android build or independent source-signature proof. Cargo.lock pins291 packages,
with290 vendored manifests and highest declared MSRV1.87.0. Local host Rust1.88 is
above that metadata floor; no Android target is installed. Termux's NDKr29/API24/
CMake4.4.2/Rust1.97.1 context is not pURL API26 verification. Dependency recipes and
their hashes are frozen, but target sources/binaries/transitive ELF closure remain
unestablished. No installation, compile, scanner execution or full feed acquisition
ran. Durable [report](../../verification/P-047-source-closure/report.md) and
[manifest](../../verification/P-047-source-closure/manifest.json); raw receipts under
`.scratch/P-047-port-closure-1/`.

P-036's four-native-ABI and limited emulated16KiB records do not validate this new
engine. No Android library size, RAM, full-generation size, scan coverage/latency or
cancellation measurement is presently available. Runtime checks remain planned.

**At that source-only checkpoint:** the saved read-only inventory and documentation/link checks were executable.
**Planned next native experiment at that checkpoint, then unavailable locally:** the pinned
standalone API26x86_64 lib-only interpreter/JNI configure/link and target ELF/API/
dependency/alignment checks, then separately arm64 cross-link and actual API26 tiny
scan. It needs a pinned NDK, Android Rust targets, bounded target dependency builds
and the orchestrator's heavy slot. Force locked/offline Cargo, explicit target
library/feature/license receipts and documented cross-run assumptions; a recipe
`test_run_result=0` override is not runtime evidence. Stop at the first actual missing
API/library/patch rather than broaden a port loop. Host CMake works; missing Android
prerequisites were not bootstrapped. A compiler smoke is not engine feasibility.
The YARA alternative has documented source,
Android recipe and API evidence only; it is not a verified lightweight Android
scanner and no curated subset has passed a coverage or resource test. If the full
route proves infeasible, the concrete decision is to accept a named targeted threat
scope/rule set with stated exclusions and limits, or retain full-definition coverage
and choose different supported resource/device requirements. Reducing rules or
raising limits requires that decision; this ticket does neither automatically.

### Executed prerequisites and earlier platform gate, 2026-10-08

Scratch-only NDKr29 and isolated Rust1.88 Android x86_64 are provisioned. Four
static-PIC API26 prerequisite libraries completed; no ClamAV/JNI or official-feed
scan ran. Initial Snap CMake escaped its resource scope; that measurement is
invalid and preserved. Direct pinned installed CMake plus per-compiler cgroup
assertions corrected the applicable builds. No host SDK/global Rust change.

The new opt-in `--scanner-isolation` platform discriminator passed its exact single
method on API26 and36, actual x86_64/4KiB, without skips. Passed-descriptor
read/fstat/dup/seek and separate RW output worked. Private absolute reopen and named
scratch operations failed (EACCES on26, ENOENT on36); proc-FD reopen returned EACCES
on both. Cache File return was not writable scratch. Optional directory-FD send
failed independently with DeadObjectException; the same worker completed baseline
controls, so alias operations remain unmeasured, not denial proof. Native IPv4/IPv6
TCP/UDP creation returned EACCES in all four cells beside owner-positive receipts.
Connect/send after creation are not measured. Descriptor EOF, explicit worker
retirement ack, Binder death and PID disappearance preceded owned cleanup.

Actual debug/test assembly,239 JVM tests and lint passed. Earlier diagnostic
compile/public-SDK/minimum-API failures are preserved; API-version audit and real
API26 execution followed correction. Eleven runner fixture checks passed (five
scanner selection/result cases and six existing admission/cleanup/exclusion cases).
A host-GPU emulator startup crashed before instrumentation. Existing GPU auto then
selected SwiftShader on both passed cells; no hardware/battery/scanner performance
claim follows. Resource bounds/admission remained unchanged, no OOM occurred, and
the runner stopped its emulator after every cell. Fresh clean normal debug/test/
unsigned-release assembly and actual DEX/resource/APK-manifest exclusion passed.
No signing, publication, production source or SPEC change occurred.

The [runtime report](../../verification/P-047-isolation-discriminator/report.md)
and [manifest](../../verification/P-047-isolation-discriminator/manifest.json)
bind exact observations and evidence/artifact identities. Raw failed/passed logs
and compiler receipts remain ignored under `.scratch/P-047-isolation-root-1/` and
`.scratch/P-047-root-prereq-1/`. The unmodified public-ClamAV/private-directory
isolated-worker premise failed these two platform cells. Reassess explicit
FD/trust/unpacker-I/O adaptation versus a separately named targeted scanner before
remaining full-engine builds. No alternative or coverage reduction is adopted;
all remaining full-scanner acceptance boxes stay open.

## Review and completion

In progress. Fresh-context Astra/high `/root/scanner_source_closure_review`
**APPROVE** for the three-file source-only closure, reviewed diff SHA256
4bf84414cb64dcc38984843ec7358d7627302e7ebaa4426fb52fda41a7b43b85.
Actual [report](../../verification/P-047-source-closure-review/report.md) and
[manifest](../../verification/P-047-source-closure-review/manifest.json) preserve
the independent checks and verdict. No blockers or required missing checks for
that bounded source gate; all Android/scan/feed/resource/owner gates remain open.
This post-review record changes no reviewed source claim or acceptance checkbox.
Parent orchestrator selects the next bounded execution using its one heavy slot.
Proposal and final production review gates remain applicable. This stage does not
pick a transfer protocol, project license, targeted subset or product caps.


Fresh-context Astra/high `/root/scanner_isolation_gate_review` **APPROVE** for the
15-file synthetic isolated-service/runner/evidence gate, reviewed diff SHA256
02c0e3e6a7e58b8ac01d25d5a87e52dd6df01a8f5d9cbd448aff76fe932e7a64,
base52aba74535af9ddf2fbbb0e29b13e987104f114a. Actual
[review](../../verification/P-047-isolation-review/report.md) and
[manifest](../../verification/P-047-isolation-review/manifest.json) record verdict,
checks and file identities. No blockers or missing checks for the bounded gate.
Optional early-setup acquisition cleanup matters if this disposable diagnostic is
expanded; no executable correction was required or selected. All full scanner,
product approval and owner decisions remain open. Subsequent edits only record
this actual review; reviewed executable files are unchanged.
