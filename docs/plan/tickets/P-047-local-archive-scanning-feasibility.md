---
id: P-047
title: Establish a bounded local scanner and definition policy for private archives
status: in-progress
kind: investigation
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
design_refs: []
---

# P-047: Establish a bounded local scanner and definition policy for private archives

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
and an immutable recipe commit were unavailable through the source tool. There is
no established APK dependency closure from this source recipe alone.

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

**First executable discriminator:** steps1–2 and step3's tiny-rule scan, capped to
one source version and one standalone harness. If it fails the Android seam, report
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

Existing P-036 documentation identifies the shipped four native ABIs and accurately
limits emulated16KiB evidence. It does not validate this new engine. Expected digests
in the source receipt have not been calculated locally; Termux master patch bodies
and commit remain unfrozen because the source-tool fetch failed. No Android library
size, memory, full-generation size, scan coverage/latency or cancellation measurement
is presently available. Planned checks above remain planned.

**Executable now:** the saved read-only inventory and documentation/link checks.
**Next native executable experiment, currently unavailable locally:** the pinned
standalone API26 JNI tiny-rule load/scan from steps1–3. It needs an Android NDK,
Android Rust targets, frozen port patches/dependencies and the owner's heavy-job
slot. Host CMake was verified above; the missing prerequisites were not bootstrapped.
The YARA alternative has documented source,
Android recipe and API evidence only; it is not a verified lightweight Android
scanner and no curated subset has passed a coverage or resource test. If the full
route proves infeasible, the concrete decision is to accept a named targeted threat
scope/rule set with stated exclusions and limits, or retain full-definition coverage
and choose different supported resource/device requirements. Reducing rules or
raising limits requires that decision; this ticket does neither automatically.

## Review and completion

In progress. Parent orchestrator integrates the ticket and selects the next bounded
execution using its one heavy slot. No reviewer verdict has been generated for this
ticket; proposal and final implementation review gates remain applicable. This stage
does not pick a transfer protocol, project license, targeted subset or product caps.
