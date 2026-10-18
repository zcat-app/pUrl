---
id: P-048
title: Explicit saved-post selection and an owned no-backup content library
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#d-1-data-preservation
  - ../../SPEC.md#b-10-explicit-selected-post-snapshots
  - ../../SPEC.md#d-4-owned-private-content-and-explicit-local-library
design_refs:
  - ../../design/hidden-networks-and-archive-sharing.md
  - ../../design/archive-route-session-transitions.md
---

# P-048: Explicit saved-post selection and an owned no-backup content library

## Current checkpoint — 2026-10-18: completed and independently approved

The actual native workflow is implemented and verified: Main Library entry, explicit
immutable saved HTML/MHT import, empty initial selection, native ranges/edit/reorder/
remove, complete immutable final preview, exact atomic/idempotent Keep/Delete, and
kept Selected-post/Raw-page reopening. Raw display/Links retains B-4 ownership and
route confirmation. P-047 remains deferred under the approved optional policy;
**Not scanned** is disclosed and no scanner/definitions/fake receipt exists.

Final checks passed:1105 JVM tests; all eleven native UI methods plus the focused
four-million-pixel discriminator; four ordinary backend methods including baseline/
progressive JPEG, malformed PNG/JPEG/final-PNG refusal and I2P preservation; nine
native failure/deadline/cancel cases; final API26 backup/early-refusal four-method
batch; exact13-method adjacent compatibility and one positive native Tor control
under main confinement. Real main-only and whole-app Raw loss/reboot and API36
local-framework backup evidence retain their stated scope. All selected runtime
batches have zero failures/errors/skips, guests stopped and no OOM/kill. No elapsed
observation alone releases quotas. Quotas/format/pixel limits remain unchanged.

Clean ordinary debug/test/unsigned-release builds passed, followed by actual APK
DEX/manifest/native exclusion checks for every ABI. Documentation links and board
regeneration passed; pre-existing main files/staging and the separate P-051 worktree
remain preserved. See [the portable verification record](../../verification/P-048-library-workflow.md)
for commands, evidence scopes and limits. API26 is an unsupported Library capability
cell; private preview requires API28+, while the application minimum stays26.
No all-device, installed TalkBack, actual cloud/OEM transport or API36.1 callback
runtime coverage is claimed.

Round1 **REWORK** findings are corrected and their focused checks passed. The
exact original stopped raster survived actual storage-owner loss; a fresh owner
refused with its charged journal byte-identical, and fresh-process recovery waited
for original main/storage/child retirement. Asymmetric baseline/progressive EXIF6/8
JPEGs now preserve oriented selection dimensions and complete final pixels through
Keep/reopen; malformed orientation refuses before selection.

Fresh independent Astra/high round2 returned **APPROVE** for the complete97-file
workflow snapshot after both findings were resolved. No blocking findings or
required checks remain missing for the recorded scope. See the
[actual review record](../../verification/P-048-library-review/report.md).
Status is **done** with the single focused local-main P-048 integration. No push or
distribution is authorized.
All dated component-only/historical scanner blockers below retain their historical
scope and do not override this checkpoint or current SPEC.

## 2026-10-17: resumed full workflow — implementation analysis and plan

The original request is resumed on `codex/p048-selected-post-library`, an isolated
canonical-monorepo worktree based on local main `2cc34cf`. The approved current
SPEC/documentation is carried explicitly as worktree context; no historical source
candidate has been adopted. Main's unrelated edits/staging, the P-047 preservation
branch, P-051 worktree, ignored evidence and existing application data are preserved.

**Inventory and cause.** Main contains the reviewed structural extractor, strict
codec, v7 store/journal/ledger, copied Reader and byte-only derivation model. The
scratch candidate adds static-raster structural checks, bounded Parcel arenas,
isolated Bitmap derivation and final ARGB planes; its model/build/Parcel evidence
is scoped and the actual backend failed before image creation. There is no hidden
finished selection/editor/final-preview/library UI. P-047 is now optional and
therefore no longer the first blocked action. The remaining raster diagnostic
requires an installed handler mapping, but its public query can return ART's saved
action, or success without filling output. The initialization fix only makes that
case deterministic refusal; it cannot attest the executing chain. No unchanged
backend rerun, handler bypass or use of build/Parcel evidence as pixel proof is
selected.

**Alternatives and selected ownership direction.** Retaining an unproved public
query cannot admit the requested decoder. Decoding in the UI process would remove
the enforceable retirement boundary. An app-zygote parent adds an additional
content/descriptor lifetime and requires API29. Instead investigate the existing
byte-only isolated worker behind an all-thread no-process-creation filter before
accepting any payload: reuse the already implemented I2P TSYNC filter invariant
without changing I2P's code or process. Deny fork/vfork/non-thread clone/clone3/exec;
allow ordinary threads. No source file descriptor/path/provider capability enters
the isolated decoder; only bounded copied frames do. A native deadline and terminal
kill must work independently of Java/Binder locks. Exact original Binder death,
actual kernel absence, original binding retirement and closed parent arenas remain
required. This is a different authority/descriptor design permitted by D-4, not an
assertion that the previous handler-mapping failure was repaired. It must pass
actual Android normal/cancel/stall/fatal/nonfatal/owner-loss checks before product
admission. Unknown worker/helper/backing authority remains charged and blocks
replacement. If the filter cannot coexist with actual Bitmap execution, stop and
reassess; do not remove the filter or relax the gate.

**Additional ownership finding before library wiring.** Existing v7 recovery refuses
copied pixel/incoming heap backing after owner ESRCH, independently of payload FD
closure. Apply the same no-process-creation filter in the storage parent before
owned authority, not only in the child. A new v8 journal domain must distinguish
that stronger provenance; v3–v7 records keep their original conservative recovery
rules. Reserve a v8-only product-publication bit so historical retained accounting
cannot silently become a user-kept library item. Set that bit atomically with the
complete retained-item transition, never in a second publication commit. Validate
v7 preservation and v8 commit cuts/retirement/product visibility explicitly.

**Domain flow.** A native private-library entry explicitly imports a bounded saved
MHT/HTML through SAF; copy once off UI into the shared owned no-backup store, close
and verify it, then classify/extract only those immutable bytes. No live capture
is inferred from the unbounded filename-only WebView export API. Keep the existing
B-4 viewer/export unchanged and visibly refuse unsupported new live capture.
Nothing is preselected. Native text range/add/edit and image add actions construct
ordered records, with remove/reorder/count and optional absent-by-default inert
metadata. Validate each selected raster structurally before contained decode into
fresh sRGB/ARGB pixels and canonical PNG. Finish a complete immutable final package;
its native preview uses exact text/metadata and complete final pixels. Editing
invalidates the old decision and any pending callbacks. Show Not scanned, omissions,
unverified attribution and the sensitive-content limits without a scan receipt.

**Library and recovery.** Reuse one store/ledger/journal through its existing
private storage service; no second content namespace or quota owner. Add narrow
product callers for typed complete items, exact immutable decisions, idempotent
Keep, native listing and Delete. Keep validates the exact final identity and
publishes only a complete retained item; write/close/quota failure leaves the
decision usable where ownership is still known. Delete durably hides/admission-
fences first, cancels active users and waits for actual readers/workers before
physical cleanup/refund. Keep pending deletion accounted and visible as cleanup
status. Rotation retains only process-local owner/draft/decision, never import,
derivation or Keep replay. Process loss fences pending decisions and reconciles
old workers before cleanup; kept items survive. Old unknown journal provenance
and existing exports/bookmarks are never relabeled or reset.

**Shared files and risks.** P-051 owns a separate unfinished branch from the same
base. Its ordinary v7 storage/native leaves are the exact starting point; merge
only explicit reviewed deltas, never copy the older v6 scratch store over them.
If a new worker ownership domain needs a journal version, distinguish it explicitly
and preserve v3–v7 data/admission rules. Record the dependency for P-051 rather than
modifying its worktree. API26 atomic CLOEXEC needs a public native header accessor,
as already used in the separate I2P adapter; no numeric constant or open/fcntl race.
No policy, format, quota, Tor/I2P/Direct or B-4 weakening is authorized. Decoder
compromise, partial commits, stale completions and wrongly refunded deletion bytes
are the principal risks; native source identity alone is not runtime acceptance.

**Ordered changes and meaningful validation.** (1) Implement/test the bounded
selection/immutable-decision model and optional scanner state. (2) Reuse only the
needed static-raster/worker pieces; establish the selected no-fork/byte-only domain,
actual decoding/sanitization/full final pixels and exact retirement. (3) Add shared
storage publication/listing/read/delete callers with commit/fault/quota/idempotence
and held-reader/crash recovery regressions. (4) Connect the real native entry,
selection/editor/preview/library UI, all four locales and lifecycle. (5) Run focused
JVM regressions, ordinary assembly/lint and resource-aware actual Android checks:
selection with no defaults, text ranges/edit/reorder/remove, all final metadata/
images, rotation/process loss/cancel/stale callbacks, repeated Keep, cap/write/close
failures, Delete with active readers/restart, backup exclusions and adjacent archive/
Direct/Tor/I2P preservation. Use source-matching prior evidence without rerunning
unchanged suites; no benchmark, performance campaign or new diagnostic framework.
After a brief implementer correction check, obtain fresh-context Astra/high review;
apply the three-round reassessment rule and integrate completed P-048 into local
main as one focused squash. Do not mark done or push before those gates.

Resource check initially refused at2458MiB available against the unchanged6144MiB
floor. A later read-only host snapshot found about7204MiB available. Build/device
admission must still be rechecked at execution; no guard bypass or app termination
was performed. No new build/runtime result is claimed by this plan.

### UI ownership finding before connecting screens — 2026-10-18

The UI is another holder of copied private bytes and complete pixel planes. A
storage-parent ESRCH cannot retire a still-live main-process preview. Keeping only
storage-thread callback actors would lose this fact on storage-owner restart.
Moving every viewer into the storage process would introduce a second WebView data
directory and an unsupported API26 coexistence boundary; moving the canonical store
into main would disrupt the independently owned P-051 service. Neither is selected.

Keep the existing service owner. Before granting library payload to main, apply the
same all-thread no-process-creation invariant in that exact main role, without
lowering main's descriptor ceiling. Introduce an explicit v9 UI-memory actor carrying
its original boot/PID/start observation and fixed native-policy domain. Reserve its
bounded capacity before provider/parser/preview copies. Its ordinary close is a
cooperative original UI-resource retirement receipt, only after clearing/recycling
those resources. Binder death alone cannot close/refund it: require actual original
main PID absence (or positively different actual boot) under that no-descendant
policy. A storage restart with main still alive must remain recovery blocked. Keep
old journal actor encodings/recovery unchanged and precharge the larger v9 record
capacity. The v8 checkpoint is already exercised by an owned Android run, so do not reinterpret its persisted format; v9 preserves v8 decoding/recovery.
Native readiness is trusted fixed application code before input; reported
start ticks are not claimed as cross-UID kernel authentication or PID-reuse release.

For Raw-page display, investigate a fixed-policy in-memory WebView source over the
same accepted immutable archive: original root HTML/charset and only uniquely
identified saved parts, no delegated library pathname/FD or new unaccounted file.
Scripts/storage/forms/navigation remain disabled, embedded images enabled, every
unmatched resource refused and Links use the existing native confirmation/route
retirement rules. This is not a selected-post sanitization or faithful-platform
claim. Test actual MHT embedded parts, standalone HTML, charset/base handling,
network/local/provider refusals, native Links, renderer destruction/recreation and
resource lifetime before admitting this renderer. If public WebView APIs cannot
satisfy those constraints, preserve the work and reassess rather than silently
falling back to a temporary file or a text-only Raw preview.

Add UI-actor journal/retirement/owner-loss regressions, actual main/native admission
and adjacent viewer tests to the ordered plan. This finding does not turn the
currently passing selection/publication JVM tests or native compilation into UI,
raster or full-workflow acceptance.

### First ordinary Android discriminator — 2026-10-18

The v8 source checkpoint passed all1070 ordinary JVM methods, ordinary app/test
assembly, four-ABI native compilation and lint. An initial environment-only class
filter did not reach AGP; the unintended ordinary suite was stopped, with owned
emulator cleanup. The existing runner now has `PURL_TEST_CLASS`, an explicit Gradle
argument and fresh/exact result validation. A subsequent automatic-GPU run failed
boot with system ANRs after selecting software rendering; it ran no application
test. The documented process-local Intel profile was positively checked and used
without changing AVD/driver/global/resource settings.

That focused actual API36/x86_64/4KiB method failed before OPEN/content/raster:
`Content binding refused` at the five-second startup deadline. The original private
process had started cold ART initialization; no native crash/decoder success is
established. Source inspection also found the timeout path left its original
binding open, allowing a late connection to outlive the failed constructor.
Correct the constructor to close/fence every failed startup and report the exact
connection state. Select one15-second bounded cold-service startup allowance,
without changing native decoder/platform/retirement gates or replaying payload.
Preserve all failed results and check this changed path through the focused method.
No raster, UI or full-workflow acceptance is claimed. UI actor v9 work is preserved
separately while this v8 runtime prerequisite is checked.

The changed startup check then bound the original storage process successfully and
passed its native parent admission, original source write/seal and library control
calls. The focused method failed at DERIVE before any isolated raster spawn. Source
tracing found the product service passed a new action while the reviewed ledger
requires source/copy/output to share the original source operation/generation.
Use an original-source factory for this handoff and add a wrong-action-negative /
original-factory-positive regression. Preserve the ledger invariant and failed XML;
no actual decoder success is claimed. The runner-filter regression passed three
checks covering exact CLI selection, stale/wrong/hidden-failure refusal and invalid/
conflicting selection rejection.

The first v9 focused run exposed an ordering defect in metadata growth: the store
correctly attached the old-format recovery journal and cleaned retired hidden
stages first, but the ledger's old growth helper still required an unattached
journal. Correct the helper to require the attached serialized journal, zero live
actors/worker, charge the bounded growth, and checkpoint the new format. All155
focused JVM methods then passed, including old-full-budget preservation, checkpoint
failure, foreign UI lifetime, cancellation and complete inert projection checks.
Four-ABI native compilation, debug assembly and lint passed on that source. Evidence:
`.scratch/P-048-resume-20261017/ui-ownership-v9-validation.json`. No actual raster or
full user workflow acceptance is established by these checks.

The ordinary runner preflight caught three legacy migration regressions outside
that focused set, before emulator startup. Restore v3–v7's original growth-before-
attachment/cleanup rule and preserve its failure commit cuts. Only v8+ recovery uses
the new same-format-owner/hidden-cleanup/new-format ordering. The216 focused tests,
now including all existing worker/migration regressions, then passed with assembly,
four-ABI native compilation and lint (`ui-ownership-v9-build3.log`). The initial
v9 Android attempt ran no device method; its failed all-unit preflight is retained
under `.scratch/local-test-r0vwRUye` in the implementation worktree.

The corrected v9 source passed all1081 ordinary JVM methods plus app/test assembly
and lint, then the exact API36/x86_64/4KiB device method reached the original isolated
Service. It failed before decoding: actual process3811 was named
`crypto.crab.app.purl:post_raster:crypto.crab.app.purl.model.OwnedRasterService`, and
App rejected it as unknown. The source candidate expected the older bare declared
name. The retained historical exact-role investigation already documented this
platform distinction; reusing that finding avoids inventing another diagnostic.
Official Android16 `ActiveServices.getProcessNameForService` confirms the fixed
component suffix for this non-shared isolated service; API26 uses the declared
ServiceRecord process name. Admit only those two exact fixed spellings in Java and
native bootstrap, retaining isolated UID/capabilities/TSYNC/deadline and original
Binder/kernel/binding retirement checks. No prefix/suffix wildcard is admitted.
Add positive/near-match-negative role checks and preserve original test failures
when test cleanup also refuses. The failed XML/logcat, source hashes and AOSP model
are in `.scratch/P-048-resume-20261017/intel-v9-role-failure`; actual raster success
remains unproved. The historical investigation is
`.scratch/P-048-pixel-role-correction-source-1/report.md` and its evidence is scoped
rather than inherited as production runtime proof.

### UI composition refinement before screen implementation

The existing model materializes multiple complete PNG/package arrays, while the
product storage owner already has verified immutable derivatives and bounded
Reader/Writer protocols. Carrying every compressed raster through the main process
would consume the shared64MiB budget unnecessarily and complicate final-preview
retirement. Prefer streaming the documented header/text framing and exact closed-
Reader derivative chunks directly into one typed final-package Writer. Add narrow
codec framing helpers with independent wire-roundtrip/refusal checks and one client
source-to-writer copy using the existing bounded source protocol. No new container,
parser authority, format/cap change, provider capability or scanner receipt follows.
Strict final-package review, actual complete pixel validation and exact immutable
identity still precede preview/Keep. Keep the saved Raw-page identity for explicit
re-edit, retain only a process-local selection memento, and clear/scrub the old
extraction owner and editor Views before refunding that UI reservation. A partial
writer or failed close remains owned; cancellation cannot publish it or allocate a
replacement until actual closure/worker retirement. Test streaming equivalence,
wrong/stale source identity, cancellation, complete order/metadata and rollback.

### Borrowed Binder reply backing — actual runtime correction

With exact-role bootstrap corrected, all1082 JVM methods, assembly and lint passed.
The API36 method loaded the native isolated guard and reached actual image decoding,
then the original storage owner crashed with SIGSEGV/SEGV_ACCERR in native
`Parcel::writeInt32`, during post-worker cleanup. The adapter's “caller-owned Parcel”
assumption was false for its remote reply: Binder fills it with borrowed driver
mapping. Writing zeros from offset0 faults before any copy-on-growth path. This is
not a decoder admission failure or a reason to remove retirement/accounting gates.
The actual trace and official Android16 Parcel/IPCThreadState/BpBinder sources are
preserved in `.scratch/P-048-resume-20261017/intel-v9-borrowed-parcel-failure`.

Separate writable outgoing backing from borrowed incoming backing. Preallocate the
fixed writable capacity before payload so native1.5x auto-growth cannot exceed the
charged buffer model. Scrub only the caller-created outgoing request. Recycle the
borrowed reply on its original payload thread after original child Binder death,
kernel absence and unbind completion. Recycling queues BC_FREE_BUFFER; public
`Binder.flushPendingCommands` alone reports no success/failure, so do not treat its
return as positive release evidence. Capture the original remote main-client Binder
with the action, then require its actual positive synchronous kernel PING roundtrip
after recycle/flush. Native BpBinder.pingBinder calls transact(PING_TRANSACTION);
a positive result consumes preceding queued frees on that same thread. A missing,
local, dead or failed witness keeps the reservation charged. It grants no action,
scanner or payload replay. Cancelled action currentness must fence production, not
prevent same-original-thread cleanup after proven retirement. The existing focused
functional method must now reach exact pixel comparison/Keep/Delete; no new diagnostic
framework or unchanged retry is selected. Full raster and UI acceptance remain open.

Independent wiring also found that generic DELETE refuses an allocation while its
original Writer is still open. Add a product-only pending Abandon command that
closes that exact Writer/Reader before durable hiding and known-retired cleanup;
it refuses kept items. Never remove an uncertain producer or infer retirement from
the UI button. Client-close cleanup retries eligible tombstones after all original
handles retire. The focused device method now checks partial-write abandonment,
streamed framing plus closed original derivative-copy equivalence, and then the
same complete native pixels and atomic Keep/Delete path. These are functional
extensions of the existing method, not a new diagnostic framework.

The corrected buffer ownership/release path passed the existing focused device
method on API36/x86_64/4KiB: actual original native storage/main admission, isolated
PNG decoding, canonical derivative, streamed exact final package, complete native
ARGB rows matching all four expected pixels, full metadata/text projection, atomic
idempotent Keep, exact byte readback, Delete and partial Writer Abandon. All1083
ordinary JVM methods, assembly and lint passed first. Exact source/APK hashes, XML,
per-method logcat and runner output are preserved in
`.scratch/P-048-resume-20261017/intel-v9-raster-library-pass`. Runner resource events
were all zero and owned emulator cleanup completed. This proves this source/cell
and method; it does not prove API26/other ABIs/pages, JPEG, metadata removal, adverse
native lifetimes or any complete user UI. Those gates and final independent review
remain open. No ticket completion or integration is claimed.

The identical verified APK/source was checked on the existing API26/x86_64/4KiB
emulator. Its main-process64-bit/page assertions passed, but `boot_id` open failed
with EACCES in `OwnedUiBoundary.holder`, before service binding/private storage or
payload. SDK26 and x86_64 were separately observed from the owned guest; getconf is
absent there, so the actual process Os.sysconf assertion supplies page evidence.
The API26 raster path is therefore not admitted by this cell. Evidence:
`.scratch/P-048-resume-20261017/api26-v9-boot-identity-refusal`. Do not replace actual
kernel identity with Settings boot count, elapsed-time estimates or generated UUIDs:
none establishes the existing independent whole-kernel retirement contract. Preserve
recoverable capability refusal and existing older-Android baseline operation; full
UI must make that limitation visible. This is not scanner overhead and is not a
passing minimum-API decoder claim. The supported actual API36 path and independent
native UI work can continue; this limitation must reach final review/report.

### Native screen owner implementation and Raw renderer lifetime

Selection-source lifetime preparation passed220 focused JVM methods, debug assembly
and lint (`selection-ui-lifetime-build1.log`):18 draft tests include bounded borrowed
source scrubbing, wrong-generation refusal, explicit re-edit and retired quarantine;
27 source tests retain the existing extraction semantics. The newly connected
process-local screen owner is still work in progress and has not been compiled or
runtime-checked. It uses one original serialized client thread, native UI memory
reservations before copies, a retained in-process selection memento, strict streamed
final review and no URI/content saved state. A blocked original provider job admits
no replacement. Existing ArchiveTransferWorker bounded copying/retirement semantics
are reused; product pending Abandon closes the original private Writer before cleanup.

Raw pages require a distinct renderer lifetime. Keep whole original bytes as RAW;
prepare only the original main HTML/charset and exact uniquely identified embedded
saved resources for the fixed B-4 local renderer. Do not rewrite/sanitize/relabel Raw.
Disable scripts, storage, network loads, unrelated file/content access, downloads
and in-page navigation; serve only bounded saved GET resources and retain native
Links confirmations with real parent destruction and route retirement barriers.
Unknown resources never become provider/network fallback. This renderer remains
subject to B-4's explicit all-process-offline limitation.

A main-process ESRCH alone cannot establish retirement of WebView-held copies.
Add a separate durable UI resource policy for these renderer copies under the
existing v9 foreign-holder framing. Normal explicit closure requires actual WebView
destruction and closed original resource streams before release. After loss of that
process-local closure receipt, retain the renderer reservation until a positively
different actual kernel boot; do not promote ordinary filtered-main ESRCH into
renderer-helper proof. The new policy is conservative recovery, not a promise of
post-process-loss immediate availability. Rotation retains immutable bytes/index
while retiring the old renderer, and local recovery remains explicit. Test this
policy, stale readers, destroy-before-release, Raw embedded images/network/local/
provider refusal, Links cancellation/route startup, rotation and process loss. An
unproved renderer cannot be enabled by a successful selected-post fixture. These
remaining product/runtime checks and final independent review remain required.

### Raw source and backup implementation discriminator — 2026-10-18

The source implementation now supplies original main HTML bytes and MIME charset
through one explicit, one-use local main-resource intercept. Saved resources are
bounded original decoded parts with unique saved HTTP(S)/CID identities. No HTML
serialization, synthetic attribution, delegated archive path/FD, network or provider
fallback is introduced. Root and resource streams serialize with a generation fence;
actual WebView destruction precedes stream retirement and renderer-memory release.
The whole original RAW file remains the reviewed/kept identity. Native Links uses
the existing confirmation controller; the local renderer is destroyed before an
online child, and cancellation/recreation cannot replay that confirmation.

The baseline backup XML was permissive. Library files already use noBackupFilesDir,
but WebView has an independent ordinary app_webview profile. LOAD_NO_CACHE and
no-store responses alone do not establish transfer exclusion. Cloud/device/legacy
rules now exclude that profile and its preferences. A full-backup agent preserves
the platform's ordinary Android backup for other files, refuses the unselected iOS
cross-platform transport, and drains private/profile files from older restore
streams without writing or deleting existing data. No existing bookmarks, exports
or browsing profile are moved, deleted or relabeled. These backup/renderer source
changes require actual compiler/lint, focused stream/restore tests and Android UI/
backup observations before acceptance; source inspection is not a transport pass.

Current host resource blocker: after closing the browser and resetting only this
chat's unused JS kernels, available RAM remains below the unchanged 6144MiB local
test guard. No user application, other chat or host clamscan process was stopped.
New UI/Raw/backup source has not yet compiled; previous216/220/1083 evidence is
scoped to its recorded older source. Do not mark the workflow complete or squash.

### Capability-refusal ordering correction — 2026-10-18

Source inspection found that main UI confinement preceded boot/tick observation.
Thus the recorded API26 boot_id EACCES refused library content but had already
installed an irreversible main-process filter, an unnecessary adjacent-behavior
change on an unsupported device. Move these read-only identity observations before
native initialization; no private binding or bytes have been granted yet. Preserve
the same actual UUID/tick predicates and TSYNC filter, and keep the holder identity
bound to the same live process. Do not weaken API26 admission. Also distinguish
pre-binding capability failure from storage/recovery failure so the latter has
visible retained-quota/recovery feedback. Recheck API26 refusal and ordinary browsing,
then supported API36 binding/UI after compilation becomes available.

### Raw local-origin correction before runtime — 2026-10-18

A new HTTP-root local interceptor must not navigate the original web origin: it
could encounter existing WebView origin/service-worker state before proving the
owned root display. Select a fresh random synthetic .invalid origin for each raw
source owner, retaining the original root path/query and scheme. Translate only
that exact virtual origin's resource paths back to the original saved origin;
absolute saved identifiers and unique CID aliases retain their original identities.
Standalone relative references still have no original origin and are refused.
The original HTML is not rewritten. The Links index/confirmation stays tied to
original saved bytes and destinations, not synthetic display URLs. Scripts remain
off, no app HTTP adapter or archive path is provided, all unknown requests return
local refusal, and the existing B-4 all-process-offline limitation remains.

Also cap cumulative stream grants per renderer before returning a resource, not
only concurrent readers: closed streams cannot refund copied renderer bytes.
Reserve conservative parent/renderer-copy workspace before any source read;
new display generations reset grants only after the old WebView destruction and
original stream closure. Exhausted resource grants refuse the display/Keep and
report a visible limit; they never truncate the kept original or fetch a substitute.
Verify original/virtual relative URL mapping, duplicate aliases, whole-stream grant
refusal, old-reader fencing, actual main document and embedded pixels, and existing
origin noninterference. These source changes remain uncompiled/unverified.

### First connected native-screen run — 2026-10-18

After the app restart, the unchanged6144MiB guard passed. Current Java/resources,
four-ABI debug assembly, androidTest assembly and lint passed; focused JVM232
passed. The connected runner then passed1101 ordinary JVM methods and the same
build/lint preflight. Its actual API36 native-screen batch ran four methods:
main-menu/library reachability passed; three workflows stopped at the test's picker
monitor hit-count assertion before import/selection/Raw. Logcat shows the real
DocumentsUI was reached. The test filter declared OPEN_DOCUMENT and OPENABLE but
omitted a MIME type, so it could not intercept the app's */* intent. Add that exact
MIME type to the test monitor, preserving the actual picker result and remote
provider entry. No product guard is removed; no repeated unchanged run is selected.
Evidence: .scratch/P-048-resume-20261017/ui-first-picker-monitor-failure.

Raw structural display now has a separate MIME-retention mode so B-4 raw parts do
not inherit the4MiB selected-raster restriction. Added JVM regressions for the
original-versus-virtual resource identity, wrong scheme/port refusal, cumulative
whole-stream grants, old-generation closure and larger bounded Raw parts. Existing
selection bounds stay unchanged. Current source beyond this one-line test correction
has passed the1101-method ordinary JVM preflight; new UI flows still lack a runtime
pass. The guest was retired; the scope recorded no max/oom/oom_kill events.

### First complete ordinary native-screen functional pass — 2026-10-18

Correcting the picker monitor MIME type reached the real import path. The actual
API36/x86_64/4KiB four-method PrivateLibraryDeviceTest batch passed with zero
failures/errors/skips: main entry/non-exported library; explicit ranges, no
preselection, native field edits/reorder/remove, complete final metadata/text and
exact final PNG pixels, retained decision across recreation, Keep and confirmed
Delete; blocked remote provider cancellation with one original open and no replay;
and whole original Raw bytes, saved SVG pixels, fixed scripts/network/file/content/
storage/cache settings, recreation without another import, Keep and actual Delete.
The Raw payload was read back from the owned no-backup root and compared exactly
with the original fixture. This is not a backup-transport or real process-kill pass.

All1101 ordinary JVM tests, four-ABI debug assembly, androidTest assembly and lint
also passed. The original emulator retired, with no max/oom/oom_kill scope events.
Evidence: .scratch/P-048-resume-20261017/native-ui-first-pass. Remaining work includes
fresh-owner kept-item reopen, locales, original Raw Links/local recovery, actual
process-loss/decoder adverse cases, applicable backup checks and adjacent browsing
under the installed main boundary. Final independent review/integration are pending.

### Remaining functional checks and refusal feedback — 2026-10-18

The four native workflow methods pass, so preserve that source-matched evidence.
Add focused fresh-owner kept-item reopening and shipped-locale checks; extend the
existing fixed provider only for a fixed synthetic Raw anchor. Verify original
Links cancellation has no request, positive confirmation destroys the local renderer
before one child GET, duplicate confirmation has one effect, and return/recovery
uses retained bytes only on explicit action. These are normal functional tests,
not a new diagnostic framework or campaign.

Reuse the existing P-036 exact13-method regular and exact1-method native-Tor
compatibility batches for adjacent preservation. One explicit optional instrumentation
boolean installs the same OwnedUiBoundary after actual environment facts and before
WebView/native Tor. Default compatibility behavior is unchanged. This checks the
irreversible main filter in the process actually running cleaning/bookmark/Direct/
archive/Tor assertions; a separate fresh process without that filter would miss the
interaction. Keep all runner memory/GPU/scope/selection guards and actual reports.

Clarify local structural-source refusal versus provider versus storage failure and
zero usable candidates. Editing/range format feedback stays separate. Saved-state
loss must not hide a later concrete refusal. No scanner gate or product requirement
is changed. Continue actual JPEG/adverse/backup/process-loss verification; required
missing checks prevent final approval/completion.

### Eight native workflows pass; final caller ownership corrections — 2026-10-18

The expanded eight-method ordinary batch passed with zero failures/errors/skips.
In addition to the first four flows it verifies fresh-screen/storage-binding reopen
of a kept post; all four shipped locales through selection/final review; provider,
malformed source, empty candidates and ambiguous-source refusal/recovery; and Raw
Links cancellation, frozen Direct confirmation, duplicate callback consumption,
actual parent destruction, one header/body-free child GET, child destruction and
explicit local recovery without import or online replay. Build/lint and1101 JVM
methods passed. Evidence: native-ui-eight-pass under the ignored resume packet.

Source correction plan: the general Delete/abandon dialog has no local consumption
identity. Capture its original Session generation, require the exact still-current
showing dialog, consume before action, and dismiss on pause/render/destruction. A
cancelled dialog's queued positive callback must not delete a later/current item.
Extend the kept-item test with an actual cancelled old button callback, then a new
confirmed Delete; preserve required confirmation and exact immutable decisions.

The image caller currently reserves8*pixelCount before openPixels. The backend
simultaneously needs its contained decode workspace8*pixelCount and parent plane
4*pixelCount. At4M pixels those claims exceed the64MiB pending budget before a UI
bitmap even exists. The returned shape is tiny and covered by the base control
reservation. Select openPixels first, then reserve the same UI maximum immediately
before allocating Bitmap/row; close the exact backend plane if reservation fails.
No cap or bitmap budget is reduced. Verify a real4M-pixel single-image native final
preview, including its last pixel, then normal cleanup, plus the existing workflows.

### Ten UI methods pass; remaining functional admission checks — 2026-10-18

The ten-method ordinary UI batch passed (zero failures/errors/skips), with whole
JVM/build/lint checks. It includes real4M-pixel complete native preview under the
unchanged shared quota, cancelled Delete callback refusal, and saved HTTP resource
identifiers under the same fixed offline Raw policy. Evidence is the original
local-test-PTXOa8xo run; source-matched frozen evidence is retained locally.

Before review, add actual JPEG-to-canonical-PNG sanitization with an original
comment marker and complete final pixels. Reuse the existing owned-content recovery
opt-in and earlier fixed raster signal/stall fixtures for actual fatal/nonfatal,
independent native deadline and owner loss observations. Diagnostic-only hooks must
be excluded from ordinary DEX/native output; do not grant weaker production policy.
Use locally serialized synthetic backup/restore observations where supported, never
change transport/settings or upload application data. Missing required evidence
remains a review blocker. Existing guarded compatibility checks run with the actual
main UI boundary installed before adjacent Direct/archive/Tor behavior.

### Adjacent archive pixel-check diagnosis — 2026-10-18

The UI-boundary compatibility batch passed11/13 checks; two existing screenshot
pixel assertions failed. P-050's approved default screen protection is already in
the base, while ArchiveSnapshotDeviceTest never selects the app's screenshot
opt-out. Its whole-window screenshot cannot establish image pixels under FLAG_SECURE.
Correct the fixture to save the app setting, explicitly disable capture protection
for its screenshot observations and restore it afterwards. Do not clear Window flags
behind the product policy, alter system settings or weaken any pixel/network assertion.
Recheck this changed batch with the main boundary still installed. This is a test
admission correction; no archive renderer or screen-protection behavior is changed.

### Backup callback coverage correction — 2026-10-18

The public37.1 SDK contains an additional FullRestoreDataInput callback introduced
in36.1. The old callback alone does not establish that a future framework will call
our private-path refusal. Explicitly route the new callback through the same bounded
old callback; refuse the unselected iOS transfer by draining its exact declared bytes.
Keep ordinary Android restore and the original stream's ownership. The new signature
is dispatched only by a supporting framework; verify that the agent still loads and
serves its existing callbacks on the actual36 cell. This does not claim a36.1 runtime
pass. Official reference: Android BackupAgent onRestoreFile(FullRestoreDataInput).

### Failed-derivation ownership map correction — 2026-10-18

The first fatal batch reached the library owner, then failed during test cleanup;
subsequent fresh bindings were refused. The test discarded its old source identity
although failed derivation cancels that entire original operation and cleanupHidden
can already remove it. Preserve original/suppressed test failures and observe one
case with the fixed existing native controls before attributing a decoder defect.

The caller trace exposes a separate reachable bookkeeping defect: cleanupHidden can
remove a source/other allocation from the durable store while Coordinator.allocations
still retains that exact Java object. Later retire calls store.usage on it, treats
STALE as uncertain I/O, and permanently fences an otherwise drained owner. Select
pruning only identities positively absent from store.allocations after successful
owned cleanup (and before retire walks its bookkeeping map). This grants no quota
release or physical retirement: the store already performed both. Preserve all
writer closures, unknown live allocations and failure fencing. Add an ordinary
Android structurally-valid/invalid-zlib decode refusal followed by clean pending
accounting, same-client valid derivation and a fresh binding; run the original fatal
case before broadening the existing diagnostic batch. No policy/bounds are relaxed.
The pending-stage abandon protocol also acknowledges an id only after proving it
absent from the current store, so UI cleanup can remove its old process-local map
entry after a failed worker already cleaned it. It still refuses present unowned or
kept items; absence grants no read/preview/Keep authority. Verify repeated abandon
in the ordinary invalid-zlib regression and full UI cancellation coverage.

### Native failure results and local-backup API boundary — 2026-10-18

Actual API36/x86_64/4KiB synthetic fatal and handled nonfatal probes passed on
Binder, main and newly created threads. Native blocked decode plus blocked main
retired at60.8 seconds through the original native watchdog. Cancellation separately
passed with charged journal evidence while its worker lived and kernel ESRCH before
accepting refunded worker charges; it naturally retired around3 seconds after Cancel,
so the former test assumption that cancellation must wait60 seconds was wrong.
Seven prior outcomes plus the changed cancellation outcome are preserved separately;
no unchanged eight-case rerun is required.

Local backup setup refused hidden BackupAgent.attach before any backup or restore
observation. Use the public protected ContextWrapper attachment in a test subclass;
the component need not be final. The one-PFD FullBackupDataOutput constructor has
UnsupportedAppUsage in the pinned platform, unlike its blocked convenience/setup
methods. Test that permitted local serializer without any hidden-API exemptions;
if refused, record that limitation rather than bypass policy. Its flags are0, so
label it only local framework full-backup evidence. Inspect actual compiled
cloud/D2D exclusion rules separately and retain untested manufacturer and transport
limits; do not represent local serialization as a cloud upload or D2D-service run.
The public old restore callback can be tested through the same attached subclass.
No system settings, transports or user data are changed.

### Backup pass and focused adjacent preservation checks — 2026-10-18

The public-attachment fixture passed three API36 methods: real local framework
full-backup serialization excludes private/no-backup/profile markers and preserves
an ordinary-file positive; private restore consumes only its declared bytes without
overwriting originals while ordinary restore succeeds; and actual compiled cloud/
D2D rules contain the required identical exclusions. The one-PFD output constructor
worked without policy exemptions. This is local serialization/rule evidence, not
manufacturer/cloud/D2D service execution. The existing Realm test-transformer needed
only the plain backup component as a reference; the same narrow reference-JAR pattern
already used by navigation-probe is confined to the existing recovery opt-in.

Main loss armed and killed the original process, but the observer's no-restart
option requires an already live target. Reopen the original saved task before
attaching instrumentation and observe its actual resumed Activity; do not fabricate
a saved-state Bundle or recreate a review. The prior synthetic kept fixture is
removed only after its exact generated wire digest is verified. Complete the
separate whole-app Raw loss/new-boot check after this observer correction.

After diagnostic exclusion/ordinary clean rebuild, run the focused production
library batch including actual tagged JPEG sanitization, invalid-zlib failure and
fresh binding, and native I2P entry/naming checks after the main UI boundary was
admitted. The latter reuses the existing ordinary I2pVisitActivityTest assertions;
it establishes explicit Start/Load and naming preservation, not a new real-network
I2P readiness claim. Existing real I2P evidence retains its original scope. Recheck
legacy backup/refusal on the actual26 cell, and the corrected exact compatibility
batch plus isolated positive native Tor control on36. No unchanged native-failure
batch or general benchmark campaign is selected.

### Fresh-launch recovery notice and trusted deadline owner — 2026-10-18

The instrumentation crash path ends its Activity task; focusing that stopped test
task did not start a new process, and no-restart instrumentation correctly refused
an absent target. Test fresh-launch recovery separately from Android's ordinary
Bundle restoration: start the exported Main entry, attach to that live new process,
then enter Library in-app. Do not export the private screen or invent a Bundle.
The old pending review must refuse, only the exact kept item survive, and no provider
reopen occur. Saved-state-marker behavior remains separately covered by recreation.

Source tracing finds a product omission: fresh Library entry sets its loss notice
only from a saved Bundle, while store recovery/client-death cleanup can erase the
pending decision before returning an otherwise ordinary library list. Carry one
informational recovery notice from the original owner. Derive it from validated
v8/v9 unkept RAW_PAGE/SELECTED_POST journal entries before reconciliation, or from an
actually dead original client with such entries. Keep it through normal new bindings;
clear it only on explicit Refresh/import acknowledgment. This introduces no new
journal layout, pathname, payload authority or replay. Add a product-only status bit
and explicit acknowledgment using a new library IPC version; legacy P-051/source/
lease commands stay unchanged. Verify modeled recovery with/without pending content,
fresh-process visible notice, exact stale refusal and no replay.

A separate ownership correction is appropriate before final review: the decoder's
native watchdog is independent of Java locks but still resides inside the untrusted
worker. Keep it, and add an absolute elapsedRealtime deadline in the original trusted
parent binding, requesting only original unbind independently of payload Binder locks.
It never refunds or creates replacement authority. Exit its single control task on
original retirement; preserve the actual unbind/Binder-death/kernel/arena barriers.
Use the existing fixed recovery signal/stall fixture for a SIGSTOP case that stops
all child threads, proving the trusted parent deadline still retires it. This is a
caller ownership correction, not a queried-handler bypass or new diagnostic family.
Original normal/fatal/nonfatal result/retirement logic remains unchanged. Recheck the
affected focused model/Android/UI and ordinary artifact exclusion before review.

### Trusted parent deadline verified; attached observer correction — 2026-10-18

The actual API36/x86_64/4KiB fixed SIGSTOP case passed: all child threads stopped,
then the original trusted parent deadline requested original unbind; original
Binder/kernel death and arena retirement preceded charge release and admission of
a fresh valid worker. The resource runner reported one executed test, zero
failures/errors/skips, no OOM/kill, and stopped its owned emulator. The same source
passed all1102 JVM methods, debug/test assembly and lint (0 errors/292 warnings).
The focused pre-device build also passed, including the new modeled recovery notice
with pending-content and kept-only counterexamples.

The first real main-loss observer after exported Main relaunch reached Library but
failed with IllegalAccessError: no-restart instrumentation is attached through a
different runtime class loader and cannot access the package-private Session type
by ordinary package access. The arm/crash succeeded. Correct the observer to use
reflection through the actual Activity's class loader; do not make product state
public or modify retirement. Retain that failed result separately. The rerun keeps
actual crash, stale-decision refusal, visible fresh-launch recovery, provider-replay
and exact-kept-item assertions, followed by distinct Raw whole-app loss/real reboot.

### Actual main and whole-app recovery verified — 2026-10-18

The attached observer now uses a fresh ActivityScenario-owned Library launch in the
already restarted main process; it does not depend on callbacks for a previously
running Activity. The earlier missed-existing-Activity attempt is retained as a
harness failure. APK inspection found no duplicated product Activity/Session classes
in the test DEX. No product visibility or lifecycle guard was changed for the test.
Actual main SIGKILL/restart passed all recovery assertions: only the exact kept item,
no draft/review/original source, visible recovery notice, stale Keep refusal, no
provider replay, and explicit acknowledgment clearing the notice.

The distinct whole-app Raw case also passed: after force-stopping only the disposable
recovery package on the runner-owned emulator, both original main and storage PIDs
were kernel-absent. Same-boot reopen visibly refused and retained the exact renderer
allocation/charge and actor; the kept payload digest remained unchanged. After a
real owned-emulator reboot and positively different kernel boot UUID, reconciliation
preserved only that exact kept item and retired abandoned Raw actors without provider
replay. Arm methods intentionally crash/wait for host termination; the three positive
observer methods each executed and reported OK (1 test). The guest stopped normally,
with no OOM/kill. No general OS process-state Bundle restoration or cloud transport
execution is claimed by these tests.

### API26 backup and early capability refusal verified — 2026-10-18

The actual API26/x86_64/4KiB four-method batch passed (zero failures/errors/skips):
local full-backup serialization with ordinary positive/private exclusions, old
restore exact draining with original private bytes preserved and ordinary restoration,
compiled legacy exclusions, and actual boot-id EACCES refusing Library before any
native UI library mapping, NNP/seccomp change or owned-store creation. The native
screen visibly reports unsupported capability. This is a refusal cell, not API26
sanitizer success. The first attempt had two fixture-only NoSuchMethodErrors
(StringBuilder.isEmpty and the Android AutoCloseInputStream readAllBytes invocation);
bounded legacy-compatible reads/length checks corrected those tests without product
changes. That attempt and the final four passes are both retained. No OOM/kill.

Seven focused fake-SDK runner regressions also passed after the owned emulator was
stopped: exact ordinary class/method forwarding, wrong/stale/missing/hidden-failure
result refusal, invalid/conflicting selection refusal, explicit main-boundary argument
forwarding, invalid boolean refusal and compatibility admission guards. A sandbox-only
full fixture invocation could not reach user systemd; an early host fixture batch
collided with the live owned guest's reserved port and one mistyped test name. These
are not product failures or claimed passes; the corrected focused seven-method host
batch reported OK. Guard and guest resource limits remain unchanged.

### Partial decoder result: causal correction before review — 2026-10-18

The final ordinary APK passed actual2×2 exact pixels/Keep/Delete, JPEG comment
removal/full final pixels, and I2P entry/naming under the admitted main boundary.
The negative valid-envelope/invalid-zlib PNG test failed: BitmapFactory returned a
bitmap instead of refusing. Therefore a nonnull BitmapFactory result does not prove
complete PNG/JPEG decoding. Existing structural extraction intentionally does not
validate compressed pixel entropy, and the strict final package envelope likewise
cannot replace actual complete decoding. Do not weaken the negative test or mistake
transparent/partial synthesized pixels for a successful complete decode.

Options: write separate PNG inflater/Adam7/filter plus JPEG entropy validators;
retain BitmapFactory and document partial success; or use the platform's explicit
complete-image decoder. The first duplicates complex codecs and still owes Android
proof; the second contradicts the intended no-partial-success admission. Select
ImageDecoder (API28+) with software allocation, target sRGB, explicit refusal of
partial images, bounded original dimensions and the existing fresh ARGB/PNG output.
Check actual returned config/color/dimensions; no scaling or borrowed original output.
No BitmapFactory fallback is authorized. Before irreversible main confinement,
require the complete-decoder API after the existing boot/tick preflight. Main app
minimum remains26; its unverified private-library capability stays visibly refused
on26/27. The actual26 boot-identity EACCES refusal evidence is unchanged, not a new
supported raster claim. This is capability admission within B-10/D-4's existing
runtime gate; no SPEC amendment or engine/scanner change is made.

ImageDecoder's natural software source may use RGBA_F16. Reserve the source worker's
worst original8 bytes/pixel plus fresh4 bytes/pixel before decode, with existing
encoded/JNI/row/IPC budgets. The structural helper intentionally clones the
owned input; charge that retained worker-heap copy alongside original input and
possible JNI backing (three encoded lengths) in both source/final workers. Do not
assume garbage collection releases it before actual child death. Permit only ARGB_8888/RGBA_F16 source configs and convert
to the same fresh bounded ARGB_8888 output. Final canonical8-bit RGB/RGBA PNGs have
no embedded profile and retain their existing8 bytes/pixel original+fresh budget;
actual config must be ARGB_8888 there. If the aggregate reservation exceeds64 MiB,
refuse normally; never evict or undercharge. Preserve exact source closure, original
binding, identities, native filters, both watchdogs and actual retirement barriers.

Ordered checks: implement the decoder and preflight/budget correction; extend the
same negative device method with corrupt final-package decoding refusal and actual
new-binding recovery; run focused model/build/lint, the ordinary product batch and
full-image UI. Since native decode code changes, revalidate fixed recovery signal,
stall/deadline/cancellation cases through the existing family, not a new framework.
Keep prior process-loss/backup evidence scoped to unchanged ownership/backup code;
finish adjacent compatibility/native Tor and clean actual artifact exclusion before
fresh independent Astra/high review. Reference: official Android ImageDecoder API,
and pinned installed API36 framework source's onPartialImage throws unless a listener
explicitly accepts the partial image. No benchmark or unchanged backend retry.

### JPEG completion premise reassessed — 2026-10-18

The expanded exact ordinary negative test passed corrupt source/final-PNG refusal,
but failed on a structurally valid JPEG with only one entropy byte before EOI:
ImageDecoder still returned a bitmap. The earlier change corrected PNG's reported
partial failures; its public error callback is not proof that the underlying JPEG
codec treats every premature entropy marker as an error. This disproves the broader
complete-JPEG premise. Stop wrapper-only patching and reassess before another run.
The four-method ordinary backend batch had otherwise passed; the ten-method UI
follow-up did not execute because AGP removed its instrumentation package. Correct
that driver by explicit same-APK reinstall, without claiming UI success.

The original contract remains complete admitted decoding, fresh pixels, strict final
PNG, exact immutable preview and original-worker retirement. Retain the existing
source structure, ImageDecoder's PNG refusal, native ownership/deadlines, full-plane
proof and UI/accounting work. Compare: accepting partial JPEG would weaken the test;
dropping JPEG would withdraw planned common saved-image support; writing our own
baseline/progressive entropy codec adds substantial unproven complexity. Reusing
Go's image/jpeg would avoid another package but adds Go-runtime signal/lifetime and
progressive-coefficient heap coexistence to the raster worker, and touches P-051's
module. A small pinned scalar libjpeg-turbo decoder can instead validate full JPEG
entropy with warnings promoted to refusal, in the original existing isolated child.
Its explicit native destruction avoids relying on GC for phase-overlap bounds.

Choose the latter if the fixed valid/incomplete JPEG discriminator proves it. Pin
upstream stable-maintenance3.1.4.1, retain source/license/hash provenance and version
catalog entry, build only the scalar decompression closure with the existing
ndk-build (no TurboJPEG Java API, SIMD, tools, installer, downloaded binary, extra
process or diagnostic framework). The JNI validator receives bounded copied bytes,
checks exact8-bit dimensions/components/Huffman mode, refuses every codec warning,
consumes every scanline and requires successful finish. Default no-backing-store
memory manager and a32 MiB decoder ceiling must never create a temporary pathname.
Destroy every native allocation and source copy before the existing platform
pixel conversion. The original job owns both phases; no new receipt, callback,
quota refund, deadline reset, FD or replacement authority is introduced.

Keep the source's conservative3-pixel-plane and three-encoded-copy reservation,
and make the32 MiB native JPEG ceiling plus three encoded copies its JPEG minimum
workspace term (phases use max, never an unproved early refund):
worst progressive Huffman coefficients are bounded by the already validated sampling
factors/dimensions; scanline output is fixed-width, and native validation resources
are explicitly destroyed before platform bitmaps. Refuse any unproved memory case.
Verify the exact JNI valid/incomplete controls on Android, baseline/progressive
success, full UI/large-image budgets, malformed final PNG, original worker retirement,
all fixed failure scopes, artifact exclusion and actual added APK bytes. These are
functional/dependency checks, not benchmarks. P-047 stays deferred; no scanner or
P-051 transfer implementation is selected. Reassess again if warnings do not expose
this exact incomplete JPEG; do not retry unchanged or declare success from compilation.

### Strict JPEG proven; composer source-copy overlap — 2026-10-18

Pinned scalar libjpeg validation passed the actual controlled incomplete JPEG that
both Android wrappers accepted. The four ordinary backend methods passed, including
baseline/progressive16×16 JPEG with comments, every final pixel, strict corrupt
source/final PNG and incomplete-JPEG refusal, original cleanup/new binding, exact
Keep/Delete and I2P preservation. Nine native UI methods also passed. The four-million-
pixel case refused with LIMIT after the correct larger decoder reservation. This
is an ownership overlap, not permission to reduce the reservation or increase64 MiB.

Trace: previewSelected holds a4 MiB main borrowed-raster reservation while its
withSource callback both stores the immutable source and waits for full native
derivation. Meanwhile extraction, final-package writer, worker, copy and output
reservations coexist. The borrowed source array is needed only through exact Store
completion; keeping it through decode is unnecessary. Move derivation after
withSource returns (its finally scrubs that copy) and sourceMemory closes. Keep
Quarantine/editor ownership, record ordering, exact source identity and the fixed
final-package reservation. Track the created source before the callback's stale
check, check cancellation again after closure, and let existing failure cleanup
handle any already-removed source idempotently. Do not reopen a provider, relax
pixel limits or remove images. Run the exact maximum-image UI discriminator, then
recheck the affected native workflow and original decoder failure scopes. The
large-image failure is retained, not counted as a pass.

Build corrections were source/configuration only: generate upstream jversion.h
from its exact pinned template, include shared jcomapi support, and bound native
compilation to-j1. All four ABI libraries built. The universal APK's four raster
libraries gained997320 stored bytes in total (about0.95 MiB); no source tarball is
packaged. The first focused build log filename was inadvertently reused; independent
prior runner build logs and actual JUnit artifacts remain frozen. New build logs
have distinct names. No scanner/runtime completion is inferred from build or size.

### Exact reservation witness before another correction — 2026-10-18

Closing the borrowed source before derivation is the correct lifecycle boundary,
but the focused maximum-image method still reports SELECT/LIMIT. The arithmetic
estimate did not identify the full live reservation set. Do not guess another
smaller reservation or repeat that same run unchanged. Reuse the existing excluded
recovery Service copy for one fixed synthetic maximum-image case: capture the
original failing command/stack, current validated journal kinds/charges and actor
policies before failure cleanup. This observer reads bounded metadata only, grants
no new bytes, path, receipt or quota authority, and is excluded from normal APKs.
No new diagnostic framework, performance sweep, public traffic or app-data clearing
is selected. Use that actual charged-state witness to correct the owning phase.

### Witness identifies exact immutable input-copy maximum — 2026-10-18

The fixed witness reached original DERIVE command23 and failed at the output
reservation before worker creation. Current pending was63049265 bytes; another
4194304-byte output exceeded67108864 by134705 bytes. The original sealed source was
20007 bytes, while DECODED_PART reserved4194304. Workspace48600693, extraction4268299,
final writer4197548, wire524288 and the remaining original journal/UI/pool entries
were all visible in validated metadata. The borrowed source actor was already gone.
This distinguishes excess worst-case input-copy reservation from the full decoder
or output budgets. Keep the latter unchanged.

Both existing spawn admission and journal validation already require copy.charged
>= exact source length, not4 MiB. Reserve the copy at that known sealed immutable
length before spawning; it cannot grow and copied frames still require exactly that
length/digest. Keep4 MiB source admission/output maximum, every identity, reader-close,
retirement and arena barrier. Observe/reject empty or over-limit sources before any
reservation. No format/version change, journal weakening, cap increase, phase replay
or optimistic refund is required. Add a meaningful modeled near-full-budget test:
leave room for exactly this source copy plus the full output; old admission fails,
new admission succeeds only through existing proven-retirement checks.
The original three cleanup-failure cuts still require the exact copy to remain
durably charged and recovery blocked; their byte expectations now use the sealed
input length (and source+copy+full output total), instead of the obsolete4 MiB
copy constant. The first run found precisely that old expectation; no failure,
blockage, durable-entry, proof or no-retry assertion is removed. Then run the
exact maximum native UI method and the broader native workflow. The witness helper
is excluded and will be removed from the ordinary artifact/recovery failure packet.

### Final ordinary native workflow passes — 2026-10-18

The exact four-million-pixel UI discriminator passed after the sealed-length copy
reservation correction. The same ordinary APK then passed all ten native UI methods;
its transcript contains exactly ten successful method statuses and no failed/skipped
statuses, in addition to OK (10 tests). This includes the complete maximum image,
explicit empty selection/ranges/edit/reorder/remove, complete text/metadata/final
pixels, Keep/Delete/fresh reopen, rotation, provider/no-replacement cancellation,
stale confirmations, all four shipped locales, original Raw bytes/embedded pixels,
HTTP virtual origin and confirmed one-shot Raw Links/local recovery. Build, all1103
JVM methods and lint passed; the new near-cap test and the three exact durable-copy
cleanup failure cuts passed. No quota, pixel or completeness limit was weakened.

The current native raster code now includes strict warning-fatal JPEG validation;
recheck its existing nine fixed failure/deadline/cancel scopes and final API26
startup/refusal/classloading, then the exact adjacent compatibility/native Tor
checks. Process-loss and API36 backup observations retain their unchanged scoped
ownership/backup evidence. Required independent full-workflow review/integration
are still pending; status is not done from these passing component/runtime checks.

### Implementer correction check and full-review handoff — 2026-10-18

Brief correction check completed against the finished diff and actual results:
explicit Main entry/picker/selection/final-preview/Keep/Delete are reachable; no
preselection, provider/publication replay, scanner receipt or Send/Receive enablement
was added. The maximum-image correction changes the owning phases and known input
maximum; full output/native budgets and64 MiB cap stay intact. The near-cap model
and three failed-cleanup cuts check the new exact charge rather than hiding failures.
Strict JPEG validation's source pin/license/offline build and callback cleanup match
the tested baseline/progressive/truncated controls. No test-only logger/witness or
compatibility/recovery extra remains in final ordinary DEX/manifest/native libraries.

Final runtime rechecks passed: all nine native failure/deadline/cancel methods,
final API26 backup/early refusal four methods, exact13 adjacent compatibility methods
under main confinement, four final ordinary backend methods after diagnostic cleanup,
and the exact positive native Tor DisableNetwork/control method. Debug/test/unsigned
release assembly and artifact inspection passed. Native guards/JPEG JNI are present
for all four ABIs; libjpeg symbols are hidden. The unsigned release was not distributed.
All owned guests stopped normally, with no guard bypass or OOM/kill. Related local
Markdown targets and board regeneration are valid; main's55 preserved files/staging,
P-047 preservation ref and P-051's clean separate worktree remain unchanged.

Evidence limits remain explicit in the portable verification record: actual runtime
cell36/x86_64/4KiB;26 is a visible unsupported private-Library cell; other ABIs are
compiled, not runtime-certified. No installed TalkBack, cloud-account/OEM transfer,
API36.1 new-callback runtime or complete DNS/all-provider claim is made. The backup
checks are actual local framework serialization/restore plus compiled transport
rules; the real process-loss checks have their separately stated scope.

Proceed directly to the required fresh-context gpt-6-astra/high full-workflow review
using the complete diff/new-file manifest and frozen evidence. No separate pre-review
agent ran. No full P-048 verdict is claimed yet; local-main integration remains gated.

## Current policy — 2026-10-17: P-047 dependency removed

The user approved optional future malware scanning and keeping P-047 deferred.
P-048 no longer depends on P-047: candidate selection, preview and Keep/Delete must
meet the current SPEC B-10/D-4 format, bounds, raster sanitization, immutable-byte
and ownership contracts, with **Not scanned** disclosed when applicable. No engine,
definitions, updater or fabricated successful receipt is introduced. A future
explicitly requested scan retains exact-byte coverage/freshness and refusal rules.

Status remains **in-progress**. The handler initialization correction below is still
only bounded diagnostic evidence; actual raster execution/retirement, native
selection/editor/final preview and the private library remain unfinished. Removing
the scanner dependency does not pass those gates or enable a production UI.
Dated checkpoints and the ticket tail retain the former mandatory-scan contract as
historical evidence; this policy and current SPEC supersede that dependency.
The preservation/validation plan is recorded in P-047's 2026-10-17 decision.

## Diagnostic initialization follow-up — 2026-10-16

The exact Android16 ART source was retrieved from its official pinned commit and
scanned locally. It identifies a separate diagnostic defect: a successful signal
query may leave its output untouched. A staged one-line zero-initialization
correction passes a mocked original-negative/successor-positive host regression
and four NDK/API26 syntax checks. Evidence and explicit validation limitations:
`.scratch/P-048-handler-source-contract-1/report.md` and `ndk-syntax-result.json`.
Fresh-context `gpt-6-astra/high` reviewer
`/root/diagnostic_handler_initialization_review` returned **APPROVE**, with no
blocking findings, for this bounded correction and harness. Actual review:
`.scratch/P-048-handler-source-contract-1/independent-review.md`. The corrected
source is selected for the next existing-family diagnostic producer; no native
producer is relabeled or rebuilt by this record. Existing native producers retain
their original bytes; no corrected Android runtime or observed signal6 mapping
failure repair is claimed. Backend, retirement, scanner and preview gates remain
closed. SPEC and canonical implementation are unchanged.


## Current backend boundary — 2026-10-15

The corrected diagnostic producer passed compilation, full diagnostic lint,
native/APK inspection and ordinary restoration. Its actual backend run
`.scratch/P-048-backend11-saved-cell-a1ou7n91/` then failed the first original method
with `IOException: Installed handler ELF mapping unavailable signal=6`; ten
methods were not run. The public exception and matched Binder framing expose the
original refusal without changing admission. Failure occurs in the storage parent
before image generation or worker creation. The exact failed dladdr/filename
subcondition and executing ART/bionic handler-query contract remain unproved.

Stop the unchanged backend runtime approach on this cell; no handler installation,
admission relaxation or repeated run is selected. Read-only reassessment:
`.scratch/P-048-handler-mapping-reassessment-1/report.md`. This does not establish
real image sanitization, preview or retirement. Root verified 147 chained resource
observations, ordinary APK and SDK/AVD preservation, owned-installation cleanup and
normal guest shutdown. Protected counters stayed zero; 75 unattributed socket
throttling events prevent a quiet/performance claim. Failed result SHA256:
`86a5e9d4d33c6da8de8944651277e9218ea484e2e47ff04d9791f9e81c252230`.

## Current checkpoint — 2026-10-15

Reviewed storage and saved-source extraction components are integrated. The
current saved-image preview candidate passes all **238 JVM tests in the Android
Gradle build**, assembly, full debug/release lint and APK/native inspection.
The current-process test setup and guarded API29 preload declaration corrections
are verified in the candidate build. Ordinary full build/lint/restoration also
passed. Actual build receipt:
`.scratch/P-048-preview-current-android-preparation-1/run-URV2sW01/`.
Its whole result remains FAILED solely from the separate diagnostic lint phase;
the successful candidate and ordinary phase evidence is preserved separately.

All **six public Android Parcel checks passed** on API36/x86_64/4KiB with
WebView155, using the saved candidate pair without rebuilding. They cover logical
and physical frame lengths, padding/trailing refusal, bounds, reuse and clearing.
Root checked raw natural methods/deadlines, all206 resource records, source/output
preservation, package removal and normal guest shutdown. Protected memory/OOM/PID
counters were zero; socket1778 is unattributed. Evidence:
`.scratch/P-048-parcel6-saved-cell-0wp1id5v/`, result
`de3623560d74aef06c73a9a589cc08aec46c1b563c4dbad4a3a0a73bf3fc36ef`.
Fresh independent reviewer `/root/parcel6_current_independent_review`,
`gpt-6-astra/high` with no inherited context, returned **APPROVE** for this bounded
component and its PID/API29 declaration corrections. Report:
`.scratch/P-048-parcel-saved-runtime-1/review-report.md`.
No image-backend, API26 runtime or preview-UI approval follows from Parcel checks.

The diagnostic-only successor captured its complete XML/text/SARIF before cleanup.
Its two earlier corrections passed lint; the whole run remains FAILED on exactly
two API34 `HexFormat` declarations in private `observe()`. Ordinary debug/test/
unsigned-release assembly, full debug/release lint and artifact inspection passed;
root verified source/progress/staging preservation and current APK hashes.
Evidence: `.scratch/P-048-preview-diagnostic-lint-correction-1/run-9tjos66y/`.

Selected correction: repeat the diagnostic's existing SDK36 refusal at private
`observe()` entry before any native/hash observation. Its sole caller already
checks that cell, but lint does not propagate the caller fact. A real local guard
preserves refusal for future callers; an annotation or custom hex conversion adds
no stronger runtime boundary. Preserve standard Java25/HexFormat, all mapping/hash
checks and unconditional refusal of retirement authority. Change only that one
diagnostic reference, build/lint/inspect the diagnostic, then restore and inspect
ordinary outputs; do not repeat candidate238 or Parcel6. Exact causal analysis,
one-line diff and test plan:
`.scratch/P-048-preview-diagnostic-lint-correction-2/brief.md`.
The actual successor whole build now passed in
`.scratch/P-048-preview-diagnostic-lint-correction-2/run-ZhNiGXvY/`, result
`679bad94e7df4990acc9162bdb36c7657435469a806de21272b53a49d77ef44d`.
Diagnostic compilation/full debug lint/native/APK inspection and ordinary full
debug/release build/lint/restoration passed. Root verified exact saved pair bytes,
current ordinary APK hashes/ZIP integrity, source/progress/staging and resource
preservation. Exactly one diagnostic pair, 81,000,181 bytes, is retained for reuse;
candidate238 and Parcel6 were not repeated. No runtime follows from this build.
The first of eleven saved-image backend device checks subsequently ran and failed;
the remaining ten were not attempted. The failure is not an image-processing pass.
Production worker/parent/helper retirement, scanner admission, exact preview UI
and Keep/Delete library/sharing flows remain incomplete. Mandatory scanning is
explicitly deferred, and dependent publication features stay unavailable.

### Backend runtime setup ownership correction

The original fresh-install runner would refuse before tests because the latest
complete guest catalog retains this task's older runtime7 `ownedrecovery` target
and Android-deleted test registration. Do not launch a known-impossible absence
check or overwrite those identities. Reuse the existing runtime9 exact-pair
cleanup, with its immutable install/deletion evidence, target APK/path/UID/size/
hash authentication, no shared/reassigned UID, no live actors, test-first normal
uninstall and unrelated-catalog preservation. If both names are already absent,
positively verify complete package/old-UID/process absence without uninstalling.
Partial, changed or uncertain states refuse before mutation. This installation
cleanup never supplies decoder/helper retirement or resource-release authority.

Add one small pre-installation hook after healthy boot/current-provider admission,
then retain the original eleven methods/order, fresh data each time, 150-second
method bounds and ordinary preservation. Validate exact-present and already-absent
paths, plus partial/reassigned/stale/changed-catalog/live-process refusals using
existing helper controls, then the real eleven-method run. No diagnostic assertion
or publication/retirement gate is weakened. Source preparation is under
`.scratch/P-048-backend-runtime-preparation-2/`.

Actual runtime `.scratch/P-048-backend11-saved-cell-3wmbclpo/` authenticated and
removed the exact old pair, installed the new diagnostic pair, then failed the
first method at `assertNotNull` on its Binder facts. Its complete log records JNI
`ThrowNew` attempting hidden `AssertionError(String)` construction, denied by the
platform. The C refusal helper uses that constructor; which underlying handler
observation triggered refusal is not yet established. Do not weaken handler or
retirement admission to make this pass. A bounded diagnosis of public exception
reporting and the Binder error path is selected before another build.

The failed whole result is
`ad5482ba3fbf6a6259a4945a43ca99d68204a72991fcbc7bac488d6b681949c9`.
Root checked all 149 chained resource records, raw one-method failure, original
catalog cleanup and current ordinary APK preservation. Packages were removed and
the emulator powered off naturally with exit0 and no forced signals. Resource
counters were zero. These cleanup facts do not establish decoder/helper retirement.

Selected diagnostic correction after causal analysis: use public JNI
`IOException(String)` construction, preserve the same signal-query/SA_SIGINFO/
mapping refusal predicates while reporting bounded branch/signal/numeric facts,
and match Binder success/exception framing at both fixture and test. The existing
fixture wraps worker failures in a runtime exception, while its client reads the
exception header as an array length. Compute facts before writing a success
header; call `readException()` before the unchanged twenty-field assertions.
No handler installation, hidden-API exemption, new signal/syscall, admission
relaxation or production behavior change is selected. Exact local analysis and
three-file implementation diff:
`.scratch/P-048-backend-refusal-correction-1/ticket.md` and `source.diff`.
Build/lint/inspect the diagnostic, restore ordinary outputs, then use the original
ordered eleven-method fail-fast runtime. Any visible native refusal remains a
failed backend gate; inspect its actual cause before proposing further work.

The corrected diagnostic producer now passed in
`.scratch/P-048-backend-refusal-correction-1/run-KHdLZeZx/`, result
`d71e76e1289bff857b4378a4fc81e3d2c154db303cb29b58ae376aa77eeb5f4c`.
Actual four-ABI native source/export checks, Java25 target/test compilation, full
diagnostic lint/APK inspection and ordinary full debug/release restoration/lint
passed. Root verified preserved sources/progress/staging/resources and current
ordinary/saved-pair hashes and ZIP integrity. One pair of 81,000,177 bytes is
retained; no candidate238 or Parcel rerun. Corrected device execution remains
pending, and the earlier failed runtime remains failed.

### Earlier bounded worker evidence

The final synthetic worker diagnostic passes all six natural cases on API36/x86_64/4KiB. Actual logs distinguish the full 104-character public framework name from the truncated 98-character cmdline observation. The one smaller-guest trial requested 2048MiB and the emulator configured 2560MiB; build, lint, ordinary restoration, natural cleanup and every memory/PID/socket counter gate passed. Fresh independent Astra/high review APPROVED this exact bounded diagnostic (report SHA256 `2cf5ffd00c5f7923d8b6f11245ea7382fa24057aed0b75fce99c7fe39d92f8c6`). Earlier bootstrap and socket-pressure failures remain failures. This is target-identity/death evidence; self-reported start ticks do not become cross-UID kernel authentication, and production worker, owner-loss, descriptor/helper retirement and native decoding remain unapproved.

The new four-case Android Reader fixture compiled. Lint reported three API guards missing from diagnostic helpers; a narrow successor is prepared. Actual Reader runtime verification and independent review have not run. These diagnostics do not enable preview, Keep or Send, and scanning remains deferred.

## Scanner deferral dependency — 2026-10-10

Both ClamAV and LibreAV are explicitly deferred for a later decision. Their research
remains available; this does not provide a production scanner for B-10/D-4.

The user postponed ClamAV integration. Preserve the approved unexposed codec; full selected-post publication, raster decoding/preview and sharing remain gated by SPEC B-10's separately accepted mandatory local scan. No unscanned fallback is authorized. Work independent of scanner admission, including synthetic transport feasibility, may proceed. The user selected live transfer first, with Receive later visible but disabled; exact delivery rules remain separate and require their reviewed amendment.

## Problem and evidence

The selected goal requires manually choosing saved social-post text/images, reviewing
the exact bytes, then sharing without a fresh platform visit; recipients need native
preview and explicit Keep/Delete. Raw saved pages remain a distinct choice. pURL
currently has immutable bounded archive imports and a native online Links index,
but no post selection, image-resource index, structured post codec or content library.
A live DOM selector would run through a different source/ownership boundary and could
trigger scripts or missing-resource requests. Reusing the rendered page or original
provider URI would also lose the exact immutable authority.

Observed current source,2026-10-08:

- [ArchiveDocument](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveDocument.java)
  exposes only format and link Result. MIME parsing decodes HTML but does not expose
  image bodies. Limits are16MiB source,2MiB root HTML,256parts,512links; node/depth
  traversal follows parser allocation and is not a proved heap/CPU bound. Its
  UTF-8/windows-1252 and noscript limitations concern index interpretation, not a
  faithful visual/post extractor.
- [WebViewExportActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java)
  stages file/provider imports in immutable cache. The Activity owns importedFiles
  until WebView destruction, then deletes them. Export content destinations retain
  externalFiles/SavedWebArchives copies. A new capture consumer needs its own retained
  reader lease; an Activity callback or exported filename is not sufficient authority.
- [ArchiveTransferWorker](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveTransferWorker.java)
  gives one no-queue provider job and bounded streams. Cancellation is best effort;
  a blocked provider still occupies the worker. Preserve that admission instead of
  generating parallel replacements or releasing quota while late writes can occur.
- Current `saveWebArchive` gives WebView a filename and receives a completion
  callback, not a bounded output stream. Its30s callback wait is not a file-size
  or producer-retirement bound. The [official API](https://developer.android.com/reference/android/webkit/WebView#saveWebArchive(java.lang.String,%20boolean,%20android.webkit.ValueCallback%3Cjava.lang.String%3E))
  has no size/cancellation parameter. A reservation or checking size after completion
  cannot establish the proposed during-write quota for new live capture.
- [Manifest](../../../app/src/main/AndroidManifest.xml) permits backup, and referenced
  XML rules currently contain placeholders. Existing exports cannot be claimed as
  new no-backup library items. Bookmarks/legacy exports need no implicit migration.

[Android Context](https://developer.android.com/reference/android/content/Context#getNoBackupFilesDir())
supplies no-backup storage on API21+ and warns absolute paths can change.
[Backup docs](https://developer.android.com/identity/data/autobackup) distinguish
cloud, device and cross-platform transfer; allowBackup=false alone can leave D2D
transfer on some devices. [BitmapFactory.Options](https://developer.android.com/reference/android/graphics/BitmapFactory.Options)
has bounds-only decode but its cancellation flag has no effect on API24+. Preferred
color-space requests can fail to be honored. PNG compression exists on minSDK26;
its API does not promise removal of every ancillary metadata chunk. These are
source/API facts, not Android runtime verification.

## Approach and boundaries

### Source authority and native selection

Use the proposed retained archive-session owner from the route-transition design.
A capture handle pins the same immutable snapshot generation used for display;
renderer destruction or rotation must not remove it while capture has a reader.
The user first saves a live page to a bounded archive, then chooses saved content.
A separate bounded content index parses the root HTML and unambiguously owned
resource bytes off UI. It may share acceptance/charset/base logic with ArchiveDocument,
but must not weaken ordinary archive acceptance or break the Links index. Existing
B-4 structural acceptance/display is not malware detection. Validate exact immutable
source bytes and bounded structural MIME/data decoding in charged quarantine before
publishing candidates, without scripts, fetches or platform raster decoder calls.
Each raster/decoded part requires format/size/pixel and proven decoder-platform/
ownership admission before bounds-only probes, thumbnails or full decode. Preserve
all generation and stale-publication checks. Malware scanning is optional under
current SPEC B-10: show **Not scanned** when absent, and retain exact-byte coverage,
freshness and refusal rules for a future explicitly requested scan. Ordinary B-4
import/display/Links keeps its existing contract.

Provide native text ranges/editing and saved-image rows with nothing preselected.
Body text is plain extracted text, not visible-layout fidelity: saved CSS can hide
text and formatting may flatten. Exclude script/style/head/template/noscript/foreign
content, and report extraction unavailable/limited distinctly from empty. Manually
choose source/author/date fields (all absent by default), reorder/remove records,
and show omissions. No platform templates, automatic post-boundary heuristics,
advertisement removal or missing-media fetch is promised.

Images come only from uniquely identified saved MIME parts or bounded data images.
Resolve relative/cid/Content-Location using accepted saved-base authority; an HTTP
identifier is only a local lookup key. Do not follow file/content neighbors, guess
srcset or discover CSS backgrounds. Initial source formats are static PNG/JPEG;
animated PNG, GIF/WebP/SVG and videos are visibly omitted. Extending formats is a
concrete future choice, not an implicit first-frame extraction. Decode/reencode
selected pixels into fresh canonical static PNGs; validate/strip ancillary chunks
and check actual metadata outputs on API26. This removes EXIF/GPS/comment containers,
not sensitive information visible in text or pixels. Conversion may alter color or
orientation, so final pixels are authoritative in review.

### Exact package and preview

The [historical amendment](../../design/selected-post-library-amendment.md)
contains exact proposed B-10 and D-4 text and behavior consequences. Its
[format/ownership detail](../../design/selected-post-library-format-proposal.md)
freezes big-endian `PURLPOST` version1 framing: version/reserved/count, three
length-prefixed strict UTF-8 optional fields, ordered length-prefixed text/PNG
records. No unknown types/fields, trailing data, HTML, ZIP, active links or general
container compression. Validate every length/count/product before allocating.
Source metadata is inert, explicitly unverified and never authorizes navigation.
The concrete receiver predicate rejects NUL, Unicode Cc except LF/TAB, and separately
U+202A..U+202E/U+2066..U+2069; CR is forbidden. Sender normalization/escaping happens
before encoding/review; receivers do not repair bytes. Nonempty source must be an
absolute HTTP(S) URL with a syntactically valid nonempty parsed host, no userinfo,
whitespace/control characters and a valid optional port; validate without DNS.

Proposed caps are16MiB package,1–64records,8images,32KiB/256KiB record/aggregate
text; source/author/date2048/1024/128UTF-8 bytes. Source/final image4MiB, dimension
4096,4million pixels each and16million total. Selection keeps existing archive caps
and adds512KiB candidate text,512candidates,32768nodes/depth<128. These are product
choices awaiting review/approval, not measured necessity. No silent truncation or
item loss. PNG output allows IHDR/IDAT/IEND only,8bit RGB/RGBA/noninterlaced; input
metadata is never copied. Text normalization and visible bidi-control escaping happen
before review; a received package cannot be silently repaired to a different version.

Final preview decodes the frozen final package natively, not an earlier draft or
source image. It shows all text/images/metadata, supports full-image inspection and
accessible pagination, and never calls WebView, cookies, network clients or intents.
A byte hash/generation binds preview, any requested scan result and sender reader
handle; editing invalidates all three. Raw saved page confirmation explicitly includes the
whole archive and sensitivity/omission disclosure; its preview remains B-4's fixed
snapshot policy. It cannot be labeled a selected post. Scanning is optional and
P-047 remains deferred; this ticket chooses no engine/signatures/coverage. Show
**Not scanned** in final review. Required structural, raster-platform/sanitization,
immutable-byte and ownership validation precedes the affected actions. A future
requested scan requires identical bytes, recorded coverage and valid definition/
policy generation/freshness; unsuccessful scanning never creates a successful
receipt or silently continues the requested action.

### Owned library and all pending bytes

Use generated IDs/constant member names under an app-private noBackup content root;
never form paths from metadata or received filenames. Library kinds are Selected
post and Raw saved page. Preserve existing bookmarks/schema and external exports;
explicit import creates a separate new item. A raw item is bounded/format-validated;
it remains potentially sensitive HTML/MIME, not a sanitized PNG/text derivative.
Generic opaque received bytes cannot enter the renderer or library; their separate
explicit Downloads save awaits delivery/classification approval.

One serialized owner manages state, reservation and atomic publication; I/O, decode
and scan run off UI/outside locks. Generation-tagged reader leases outlive Activities
when required. Before every byte-producing job, reserve a finite worst-case budget.
Count originals, immutable source, decoded image/MIME stages, derivatives, final
packages, thumbnails, scanner payload scratch, receive framing/plaintext/opaque
bytes, transfer/export copies and late/deleting files. Scanner engine/definitions
have a separate budget; their payload scratch is still content-owner bytes.

Proposed pending cap64MiB, thumbnail subcap8MiB, kept cap256MiB/128items, item16MiB.
Reservations move atomically between pools; actual bytes plus remaining reservations
are counted without duplication. Tombstones remain charged until deletion succeeds.
No silent kept-item eviction, overwrite or deduplication. Delivery's eventual framing
and ciphertext copies must fit this accounting; no currently unchosen protocol is
assumed to fit. This is finite disk policy, not a proved process memory ceiling.

Pending decision has Keep/Delete. Keep writes/closes/syncs payload+metadata, then
same-filesystem directory publication makes exactly one generated ID visible.
Repeated Keep for that decision returns that ID. Before publication failure preserves
the decision; after a crash startup admits one complete kept item or none, never
publishes a pending directory. Keep needs library capacity before publication.
Deleting a kept item requires confirmation, hides/tombstones it immediately and
cancels owned work; actual bytes wait for reader/writer retirement. Failed cleanup
stays visible, journaled and charged. Deletion cannot retract already delivered or
external bytes. Startup fences/reconciles every old worker epoch/incarnation first.
Only after verified retirement can it remove generated abandoned pending/deleting
stages and release their reservations. It preserves kept items and never resumes
a receive/scan/derive/send. Uncertain worker identity/liveness keeps recovery blocked
and charged; file unlink or main-process death cannot establish descriptor retirement.

Picker cancellation returns to the live pending decision. Explicit abandonment
releases it after retirement; rotation retains it in-process without redoing work.
Owner-process death invalidates uncommitted draft visibility and reports recovery;
physical discard waits for separate-worker retirement proof. An active delivery
reader is owned by that later selected flow, with explicit cancellation/cleanup
contract; this proposal cannot promise its lifetime before selection. A blocked
provider/native decode cannot create replacement workers or release reservation
while late callbacks/files remain possible. Use one private decoder process and
prove deadline/cancel retirement; Java interruption is insufficient on minSDK26.
Durably register owner epoch, operation/generation, worker kind/incarnation before
spawning/granting byte authority; persist exact identity before handing descriptors.
A crashed registration is still unresolved ownership, not free quota. Fence old
callbacks/publication/new work on owner loss. The startup owner must prove exact
old-worker death/descriptor retirement or an equivalently verified closed-descriptor/
no-authority boundary before cleaning old stages or starting any replacement.
PID reuse, callbacks/timeouts, owner death and unlinked paths alone cannot pass.
This applies across decoder, scanner and any surviving capture/transfer producer;
service/owner-loss retirement APIs are a bounded feasibility gate, not implemented.
The root's heavy slot owns that device experiment. New live WebView capture also
needs a bounded-output/retirement gate; current filename-only API does not prove it.
Compare a verified bounded destination/producer seam versus explicitly limiting the
initial capture entry to already admitted immutable archives. The latter requires
owner acceptance of the staged capability; it does not complete live-post capture.
If neither satisfies the selected contract, report that material blocker rather
than call an after-save size check a hard quota or build a replacement browser.

New payload/index/journal/thumbnail/operation metadata all stay within no-backup
storage and applicable transfer exclusions. No encryption-at-rest, secure-erasure,
all-device backup or whole-process offline claim. Selected preview's no-platform
requests are a specific native path guarantee; raw WebView still has B-4's limited
controls and P-041's documented engine/system-service boundaries.

### Alternatives and material gates

A native picker from immutable saved bytes preserves snapshot/network authority
and makes manual omissions reviewable. Live DOM/site adapters would create scripts,
site-specific maintenance and a different trust contract; defer them. A raw-MHT-only
flow cannot satisfy selected-post exact native preview. Copying raster source files
would retain metadata and broader decoder/container content; choose derived PNG.
Broader raster support or higher quotas can be selected after a bounded measured
gate rather than silently adding them. An all-UI-process decoder is simpler but
cannot enforce API26 native cancellation; stop or choose a proven worker-process
retirement alternative if that seam fails. No new dependencies or production edits
are authorized by this proposal lane.

Actual integration choices needing approval: this exact capability/omission unit,
PNG/JPEG input policy, numeric limits/quotas, library Keep/Delete/process-death
semantics and new no-backup boundary. Delivery/operator remains a separate pending choice; any future optional scanner
coverage requires its own approval. Root requests fresh Astra/medium proposal evaluation then
explicit human SPEC approval; an analysis deliverable is not implementation.

## Implementation and test plan

1. Review the exact amendment and choose its contract. First discriminate native
   saveWebArchive writer bounds/retirement with synthetic oversized capture; a
   completion size check or periodic file poll alone cannot pass a hard write cap.
   Stop on this missing material seam with the bounded/import-first alternatives.
   Confirm retained archive reader seam; factor acceptance/indexing without changing B-4/Links behavior.
   Use synthetic flat MHT/standalone HTML with saved PNG/JPEG, duplicate cid/location,
   relative base, data image, noscript, CSS-hidden text and missing/unsupported media.
   Check no resource fetch/parser network API, no original-provider reread, no silent
   format fallback and source generation invalidation. Verify absent scanning is
   reported as **Not scanned** and never grants format, raster-platform or worker
   authority. Wrong-byte/stale validation must refuse publication/decode. Future
   scanner-provider controls belong to deferred P-047; an explicitly requested
   scan must not silently continue on unavailable/error/incomplete/stale results.
2. Implement bounded codec/derivative construction in owned stages. JVM meaningful
   hostile-input checks cover magic/version/reserved/types, UTF-8/control bytes,
   truncation/trailing/overflow, per-field/aggregate limits and PNG header/CRC/chunk
   rules. Specific receiver fixtures reject CR,U+202E,U+2066,credentialed and non-HTTP
   source URLs; LF/TAB and literal backslash-u text pass within other field limits,
   as does a valid inert HTTP(S) source. Compare roundtrip bytes and selected ordering, not merely serializer
   implementation. Run a root-scheduled API26/current-device PNG/JPEG metadata and
   color/orientation fixture gate; inspect outgoing chunks and pixels. No actual
   platform images or private archives. Prove blocked decoder cancellation/deadline,
   child-process death and absence of replacement until retirement. Kill only the
   owner process while separate controlled decoder workers hold an
   output descriptor or late-file authority. Restart owner and prove reconciliation
   keeps operations charged/unpublished, does not declare deletion success or admit
   replacement, and releases only after exact-worker retirement and actual cleanup.
   Include lost-registration/ambiguous PID identity plus worker-only death and
   whole-app termination as distinct controls.
3. Implement native picker/editor/final preview, exact immutable generation handles
   and explicit **Not scanned** disclosure. Device tests select/edit/reorder/remove actual
   ranges/images, inspect full pixels, cancel confirmations/pickers, rotate and
   finish. Set cookies for synthetic platform endpoints; test native preview with
   Direct/Tor/I2P unavailable and global scripts/images settings toggled. Assert no
   HTTP/DNS request, no cookie read/write/change or router startup from selection/
   metadata/preview/Keep/Delete. Positive-controlled fixture visits calibrate
   request/DNS observers separately; a preview with zero packets is not universal
   engine containment. Raw preview continues existing snapshot checks.
4. Implement serialized owned journal/quota/library publication. Fault injection
   tests reserve/write/flush/close/sync/rename failures, exhaustion, duplicate Keep,
   active reader Delete, stale callback/late files, deletion failure, blocked provider,
   renderer destruction and crash at each publication/tombstone boundary. Real
   process-restart tests reconstruct quotas including old worker reservations and
   deleted-but-open bytes, preserve kept entries, fence pending decisions without
   replay and physically discard only after verified worker retirement. Never
   delete outside-owned fixtures/original URIs.
   Verify all pending byte classes, including scanner/transfer callbacks when their
   chosen integration exists; a toy library-only cleanup test is insufficient.
5. Device tests verify library kind labels/native preview, raw B-4 display/Links,
   bookmark exact-string/schema preservation and explicit legacy archive import.
   Check default absence/complete metadata review and unsupported-format messages.
   Verify no-backup paths and applicable cloud/D2D/cross-platform rules on API26 and
   current profile; report untested manufacturer transports. Accessibility checks
   cover labeled counts/fields/images, keyboard and touch targets, large font,
   scrolling and image/remove/reorder controls; distinguish actual TalkBack evidence.
6. After approved delivery integration, test sender leases consume exactly
   reviewed package bytes, failed/cancelled send cleanup, receiver classification/
   admission/native preview/Keep/Delete, opaque Save-only and partial external write
   feedback. Relevant assembly/lint/device/full regressions and fresh Astra/high
   implementation review follow the measured scope; no release/publish/send-to-friend
   action is authorized by this ticket.

## Acceptance

- [x] Source-based causal analysis, alternatives and concrete unapproved amendment
  with capability consequences, framing, finite quotas and all pending-byte classes.
- [x] Fresh Astra/medium proposal verdict and explicit human SPEC adoption recorded.
- [ ] Actual native selection from immutable saved text/raster bytes and exact final
  preview, including omissions/metadata/edit invalidation; no fresh platform request.
- [ ] Supported source/part/final validation and proven raster/ownership admission
  precede affected actions; absent optional scanning shows **Not scanned**, without
  a successful scan claim or any change to ordinary B-4.
- [ ] Meaningful codec/metadata/pixel/runtime/cancellation gates pass on minSDK26,
  including consistent receiver controls/source URL rules and owner-only death
  with surviving decoder workers and startup reconciliation before replacement.
- [ ] Delivery integration preserves its required admission and the optional-scanner
  policy; sent bytes equal the reviewed generation. P-047 is not a prerequisite.
- [ ] Keep/Delete/crash/quota/reader/stale-callback/cleanup/no-backup checks pass;
  legacy exports/bookmarks/raw snapshot/Links remain compatible.
- [ ] Native accessible sender/recipient/library actions and actual independent
  implementation review pass with privacy/resource limitations recorded.

## Verification

2026-10-08: read production archive/transfer/manifest/backup sources and official
Android API docs. Drafts are in `.scratch/selected-post-contract-1/`; no private
archive, social-site content, heavy job, dependency, test/build or production/SPEC
change ran. Documentation links/diff are checked for this analysis. Runtime and
approval acceptance remain unchecked; numerical caps are proposals, not measurements.

## Review and completion

In progress. Fresh Astra/medium `/root/selected_post_proposal_review` returned
**REWORK** for original-source admission, owner-only death and receiver predicates.
The revised exact packet was independently re-reviewed by fresh Astra/medium
`/root/selected_post_proposal_review_r2`: **APPROVE** for presentation as conditional
requirements. [Actual round1](../../verification/P-048-proposal-review-1/report.md)
and [round2](../../verification/P-048-proposal-review-2/report.md) preserve both
verdicts and exact inputs. Only ticket links/review metadata changed after that
snapshot; amendment/format bytes are unchanged. Human SPEC adoption is recorded
below; all implementation/runtime acceptance remains pending. No import-only
reduction was selected.
One substantive rework round occurred, below the three-round reassessment threshold.
Before/after hashes and correction diff remain in ignored evidence.

Root owns integration scheduling. Missing retained reader/index API, native capture
write bounds, actual raster output/decode retirement and selected scanner/delivery
contracts remain bounded next gates. A stopped owner is not proof of retired
separate workers; all pending bytes and uncertain workers remain charged until
reconciled. No product SPEC, production feature, staging or release action was
performed by the proposal lane. The whole implementation goal remains active.

### 2026-10-10: conditional requirements adopted

The user answered the exact linked adoption question with
“i think yeas, what would you reccmmend>”. Root recommended the reviewed text/static
image first format, explained its privacy purpose and exclusions, and recorded the
affirmative reply as approval. The unchanged amendment SHA256 is
`bc761fdf3634cc2439976476fbd37c60eeaec9145fc2c0ecbe0b91f0b281b419`.
Exact body text is now SPEC B-10 and D-4; only heading hierarchy was adapted.
[Approval and adoption receipt](../../verification/P-048-selected-post-approval/manifest.json)
and [exact diff](../../verification/P-048-selected-post-approval/adoption.diff)
preserve that scope. This does not establish live capture, choose a delivery mode,
adopt an engine/license/scanning policy or authorize premature candidate publication.
All implementation gates remain outstanding.

### First implementation gate: unexposed version1 package envelope

The approved contract permits local bounded structural validation in quarantine;
it does not permit candidates, native raster decoding or preview before mandatory
scan admission. Start with the immutable package framing/text/PNG-envelope codec,
without UI, filesystem library publication, network, raster decoding or a fabricated
scan result. This is a component toward the complete feature, not a text-only or
import-only substitute for it.

The exact literal `PURLPOST` is eight ASCII bytes
(`50 55 52 4c 50 4f 53 54` in hexadecimal), as the reviewed design table states.
Use that exact marker with no invented terminator. Root initially miscounted it in
these implementation notes; the implementer caught the error before tests/builds
and the notes were corrected. The approved proposal and SPEC were never changed
by that erroneous count. Keep big-endian version/reserved/count fields, strict
length-prefixed UTF-8 and typed records as already specified.

Risks are unchecked unsigned lengths/aggregate arithmetic, malformed Unicode,
credentialed or hostless inert source URLs, mutable returned image arrays, ambiguous
PNG dimensions/chunks/CRC and overstating a structural envelope as safe image bytes.
PNG pixel validity/metadata-removing source derivation/native decoder lifetime remain
separate required gates. Do not introduce a handwritten pixel/deflate decoder.
An envelope result does not authorize rendering or mean malware admission.

Ordered implementation/tests:

1. Inspect existing URL-validation helpers and the exact framing design. Stage a
   focused Java11 immutable envelope/record codec with bounded parsing and encoding;
   retain received values exactly, enforce all per-field/count/text/image/pixel/
   package limits, reject unknown/reserved/trailing data and unsafe strings.
   Sender normalization is explicit and distinct from receiver rejection.
2. Validate the PNG signature, sole first IHDR, declared dimensions, supported
   static parameters, contiguous IDAT, final IEND and each CRC without platform
   raster decoding or stripping received chunks. Reject ancillary/unknown chunks.
3. Meaningful JVM fixtures cover independent wire bytes, exact ordered roundtrip,
   mutated input/output arrays, unsigned/truncated lengths, UTF-8 and CR/bidi
   predicates, source URL credentials/ports/whitespace, boundary aggregate counts,
   PNG CRC/order/dimensions and full-package trailing/size refusal. No encoder-only
   roundtrip is sufficient evidence of framing compatibility.
4. Root inspects the focused staged diff before publication, runs relevant JVM and
   assembly/lint checks, and follows the fresh Astra/high implementation gate.
   No source UI or B-4 behavior is changed; full capture/scan/preview/library/delivery
   acceptance remains open. Native raster and storage ownership changes later need
   their actual Android controls and coupling review.

### 2026-10-10: first codec component publication; validation guard stopped

Root inspected the complete staged codec and independent fixtures, verified both
hashes and previously absent live targets, and published only the two new files.
The component has no production caller, UI, persistence, raster decoder or scan
admission. Publication receipt remains in ignored local evidence.

Attempted normal-user guarded `:app:testDebugUnitTest :app:assembleDebug :app:lint`
with JDK25, one worker, 1536MiB JVM heap and the existing bounded host scope.
The runner stopped at its preflight memory guard: 5221MiB available, 6144MiB
required. No Gradle task executed; no JVM/build/lint PASS is claimed. The unrelated
scheduled ClamAV job was observed still running and was left alone, per the user's
explicit instruction. `git diff --check` passed. Test and independent Astra/high
review gates remain pending; this is neither component acceptance nor completion
of P-048. Source hashes: codec
`7b31e2e3cbe5d233c1bd955292921cde1761766cc592a2af286c2ec60b910c7c`,
JVM fixtures `6b16eb42af75595aee619b503e89a8dccd6c73429ed214c9fc1ce0156a8833ad`.

### 2026-10-10: envelope component verified and reviewed

External resource availability recovered above the unchanged6144MiB guard.
The existing guarded wrapper invocation then completed with exit0:
testDebugUnitTest, assembleDebug and lint. Preserved XML contains408 tests
(14 new independent codec cases), zero failures/errors/skips; lint has267
issues and zero Error/Fatal findings. Scope memory peaked at1,832,960,000bytes
with no high/max/OOM events. No emulator or raster/scanner/UI/transfer check ran.
The scheduled scan remained untouched.

Fresh-context Astra/high /root/selected_post_envelope_review returned APPROVE
for the exact two new unexposed source/test files, with no blockers or required
missing component checks. [Actual report](../../verification/P-048-envelope-review/report.md)
and [identity record](../../verification/P-048-envelope-review/manifest.json)
preserve the verdict and scope. Root accepted this component; no executable
change followed review. The whole ticket remains in-progress, including source
capture, mandatory scanning, platform image derivation/retirement, native exact
preview, owned library/quota/crash/backup handling and delivery.

### 2026-10-10 selected common content accounting prerequisite

Implementer source analysis in ignored P-048-owned-content-analysis-1 inspected codec, B4 ownership/cache workers, backup rules and SPEC B10/B11/D4. Existing B4 cache cleanup cannot supply the common durable quota or cross-process descriptor boundary. Select a separate noBackup store; preserve the codec, address-book Realm and existing exports. The first source increment is a pure bounded quota/ownership ledger with no production UI/publication or fake scanner authority. It must model one owner epoch, exact operation/generation tokens, pre-write reservations, actual bytes versus remaining reserved capacity without double counting,16MiB per payload64MiBcommonpending256MiB128kept8MiBthumbsubcap, stale callbacks/cancellation fences and charged pending deletion. Cancel/timeout/future completion/owner death alone cannot release quota. Unknown retirement/recovery stays blocked; future process/descriptor integration is required before those producers can enter.

Compare extending B4 cache (wrong authority), custom two-slot journal (additional crash protocol) and dedicated noBackup SQLite (standard atomic metadata transactions). Choose SQLite for later filesystem persistence, retaining explicit payload-write/close/force/commit ordering and bounded journal/WAL/metadata accounting; no database implementation or crash guarantee is claimed in the first pure ledger. Do not add an allow-all scanner or caller-built scan receipt. Ledger budget transitions are accounting, never Keep/admission authority. Ordered validation: meaningful JVM limit/overflow/race/stale epoch/lateactor/cancel/tombstone/failedcleanup tests, debug build/lint, brief correction then fresh Astra/high review; subsequent noBackup storage and actual crash/worker/descriptor/backup checks before exposure. Main-process cooperative fixtures are a prerequisite, not a substitute for the full library or transfer/decoder/scanner ownership.

The first accounting-only increment is two package-private model/test files (20 proposed JVM methods), with no production callers or user flow. Root source correction found no arithmetic/identity/ownership discrepancy. Selected actual checks are the focused ledger suite, debug assembly and lint under the existing guarded serialized Gradle scope; unrelated full JVM repetition is unnecessary for this pure new model. Durable storage, complete-item publication, native/process/descriptor retirement, backup transports and scanner admission remain separate required gates.

The exact two-file pure ledger passed 20 focused JVM methods (zero failures/errors/skips), debug assembly and lint (265 existing warnings, zero errors and no ledger findings). Actual guarded peak1511575552bytes, all memory events zero, sources unchanged and unit retired. First launch used a relative script path under systemd and ended127 before tests; absolute-path launch57654 ended0 without changing tests. Brief root correction checked arithmetic/identity/ownership and scoped claims against actual results. Fresh Astra/high/no-history /root/content_ledger_actual_review is reviewing this increment; full D-4 persistence and product acceptance remain outstanding.

Fresh independent /root/content_ledger_actual_review (gpt-6-astra/high/fork none) returned APPROVE for the exact two-file uncalled accounting prerequisite. Report e944441dc442aa138fc42b4fb96857f1e0c27730a92ed2fb1a0279dd4d0ee451 independently verifies current source/full diff and all actual validation artifacts, twenty test names, assembly and lint. No blockers or missing scoped checks; future persistence/process/descriptor/backup/scanner/publication requirements are expressly not waived. Root read the full report and confirmed its hash; the reviewed two files are integrated locally, while the full P-048 ticket remains in progress.

The next durable-store analysis selects a dedicated noBackup SQLite authority with
immutable generated member files and atomic grouped metadata transitions. Two
constraints must be resolved before its production implementation: a hard peak
database/rollback-journal envelope charged before open/recovery, and actual
cooperative file-owner retirement. SQLite max-page count alone does not bound
journal peaks; Android's default corruption handler can delete the database.
Select a focused source/native-envelope and same-process-only file-owner diagnostic,
with non-destructive corruption refusal and restart blocked when retirement proof
is unavailable. No generic journal framework, scanner substitute or user-facing
Keep/preview/Send is selected. Actual platform settings, durability barriers and
crash/descriptor/backup evidence remain required; source analysis proves none of
them. Root read the complete ignored analysis report, SHA
8066fa64ddf4e75f4a7cf3be0ed0638c1095f8fd6bfa009b47cf54af8fa66dcc.
The focused source investigation derives a conditional rollback-journal bound of
2232321bytes for a2MiB/512x4096-page control DB; the diagnostic reserves3MiB for
the journal. This requires the exact reviewed SQLite pager, default VFS, no spill,
memory temporary/statement journals and the restricted transaction shape. It does
not establish a portable vendor/VFS or power-loss guarantee. Select two opt-in
API36 methods: observe native identity/options and real cooperative writer/thread/
descriptor retirement first; before disk creation require the pinned native
identity, then exercise settings, repeated page updates and cap refusal. Unknown
identity fails the disk gate. Four focused existing-runner fixture checks cover
exact selection, build-before-start/cleanup and false-green XML/pre-build refusal.
Publish only the checked four test/runner files; serialize actual fixture and
device jobs after the Android sharing-core cell. No production store or scan/
preview/Keep/Send authority is selected, and API26/restart/backup/VFS evidence stays
unaccepted. Root read the complete original diagnostic and incremental fixture
diff, with immutable ignored source/provenance receipts retained.

The exact four-file opt-in diagnostic/runner patch is published locally with checked existing bases and preserved unrelated edits. The focused runner command `python3 scripts/tests/test-local-runner.py -k owned_storage` passed four methods in 34.956 seconds, including fifteen false-green/inexact XML cases and three conflicting-filter cases. These actual fixture executions use fake SDK/build/emulator processes in bounded scopes; they establish selection/refusal/cleanup behavior, not actual Android SQLite or durable-store acceptance. The accepted current API 36 cell invocation is being prepared before actual device checks; the old default emulator profile is not selected.

Actual platform verification selects the existing accepted API 36 owned cell with four CPUs/3072 MiB guest RAM, Intel host GLES/Vulkan disabled and 120-second boot/30-second terminal health. The ordinary runner cannot express that profile through environment alone; use a thin two-file invocation that imports its established Cell/ownership helpers directly, without new SDK/cache mirrors or a general framework. Build and runtime remain separate guarded phases with exact APK identity and actual two-method discovery. Preexisting selected app/test data is refused without mutation; cleanup owns only proven-new matching installations and the exact emulator session. Unknown SQLite identity remains a failed disk gate. After runtime cleanup, rebuild ordinary APKs and prove the opt-in diagnostic class is absent. Root read the complete invocation/report and checked their released hashes before selecting the build-only phase.

The initial invocation stopped before Gradle because its blanket symlink check rejected seven unchanged retained helper links; original failure evidence is preserved. A new finite correction pins the exact literal link and regular canonical target identity plus unchanged content hash, leaving other symlink refusals intact. Corrected build2373 passed debug/app-test assembly,20 focused ledger methods and lint (zero errors), with live peak1,363,169,280bytes/all memory events zero and inactive/dead build scope. Root rehashed the actual current/preserved APKs. The separately guarded exact two-method API36 runtime81729 is running; no platform storage acceptance or independent review is claimed yet.

Actual API36 runtime81729 entered exactly both diagnostic methods: cooperative file/thread/descriptor retirement and durability barriers passed; the pinned rollback method refused before disk creation because the actual platform is SQLite3.44.3, sourceID2024-03-24/d68fb8b5…, rather than reviewed3.44.4. Whole suite remains failed/unaccepted. Both newly admitted packages and the owned emulator retired, cleanup had no errors, peak4,962,672,640bytes/highmaxOOMzero (sock_throttled203). Preserve the raw identity/failure and conditional envelope; select finite matching primary-source analysis before any changed pin or further attempt. Ordinary artifact restoration is running separately after cleanup.

Ordinary restoration81441 passed app/test assembly and lint without the opt-in source. Root independently rehashed current/preserved APKs and checked both DEX inventories exclude the diagnostic class; restore peak2,411,745,280bytes/all memory events zero and scope inactive/dead. Root also rehashed actual installed-before and cleanup APK copies from the failed cell and verified exact owned cleanup. No storage gate is relabeled passing. Matching native-source analysis will reassess the built-in SQLite approach, including its unavailable compile-option diagnostics and binary/VFS portability boundary, before any further source or runtime change.

### 2026-10-10 — Durable store approach reassessment

The original SQLite choice aimed to get atomic metadata transactions without a custom crash protocol. Actual evidence disproves that its platform introspection can establish the selected hard byte envelope: the exact observed3.44.3 source matches the prior pager/VFS code, but Android omits compile-option diagnostics and source IDs do not attest patched binary/VFS/temp-journal configuration. Preserve conditional derivation and failed disk gate; do not retry per-image pins or weaken assertions. Compare strict platform refusal (leaves requested library unavailable), bundled pinned SQLite (native maintenance/ABI/bridge cost without solving payload ownership), and one application-owned bounded complete metadata generation protocol. Select the latter as the sole persistent authority behind the existing serialized ledger, with no parallel SQLite journal. This implementation choice preserves D4 and needs no product amendment. Root read the complete matching primary-source/reassessment report.

Plan the persistent store as one coherent source increment: derive the maximum complete journal encoding from existing256 allocation/scope and128 kept-item bounds and accepted fields; precharge every current/next/auxiliary file; register epoch/generation/worker identity durably before granting writable authority; force/close immutable payloads before seal; write/force/close complete next metadata, atomically replace current in the same directory and force that directory before durable acknowledgment. Never select an orphan next generation, fall back to convenient old state, or retry after an uncertain commit. Grouped Keep is idempotent; Delete first journals a hidden tombstone, retains charge through actor/descriptor retirement and physical removal, then durably releases it. Use generated private noBackup paths only, immutable in-memory metadata reads and no escaped metadata descriptors. Provide no scanner/admission substitute and do not expose new content flows.

The first store may grant file authority only to registered cooperative same-process actors; retain unknown old reservations and block startup cleanup/replacement when actual owner/worker/descriptor retirement cannot be proved. Whole-app-death and future delegated/native/provider/decoder/scanner producers still require their exact independent boundaries; PID reuse, new epochs or unlink are insufficient. Meaningful checks cover complete format/cap/overflow/corruption validation, short writes/ENOSPC/failed close/force/rename, cuts around every commit/Keep/Delete step, held readers and actors, grouped one-or-none/idempotent transitions, conservative recovery and stale callbacks. Use actual current-Android file/rename/directory-force and process-loss checks before acceptance, plus build/lint and fresh Astra/high review. Source preparation must establish concrete domain/state/field/accounting design before coding; root owns actual serial validation. No generic storage framework or piecemeal model substitutes for this store requirement.

### 2026-10-10 — Bounded file-store state and format before source implementation

The selected increment couples persistence to the existing ledger, rather than adding a second quota owner. A synchronous durable checkpoint must complete before a returned allocation, actor or write token can grant file authority; failed/uncertain metadata commits block the entire owner. Pure-ledger callers retain their existing no-I/O behavior. Grouped retained-accounting identities count one complete item across its immutable member allocations and are idempotent; they are not scanner, confirmation or product Keep authority. No preview, Send, library-list or user-facing caller is introduced. Persisted selected-post text/source/author/date remain in the already bounded package, not duplicated in journal fields. Other labels/index bytes remain separate charged allocations; do not introduce an arbitrary new product label limit.

Use one fixed owned noBackup namespace, current/next metadata files, and generated payload names derived only from minted allocation identities. One complete versioned generation contains a 72-byte header (magic/version, owner/process UUIDs, commit sequence, next minted identity, flags and two counts), at most256 fixed112-byte allocation records, at most256 fixed48-byte actor records, and a32-byte SHA-256 integrity trailer. Allocation records contain operation/generation, kind/flags, actual/charged bytes, retained-group identity, exact file device/inode identity, payload digest and in-flight-write maximum; actor records contain exact minted scope, allocation, operation/generation, role, thread identity and cancellation state. At most128 distinct retained-group identities satisfy the existing library item cap. Thus one complete maximum is104+256*112+256*48=41064bytes and both current/next capacities total82128bytes, reserved once as a non-releasable infrastructure allocation in common pending before either metadata file is created. The infrastructure allocation itself is included in the256-record bound. No appended journal, SQLite, metadata FD escape, unbounded names or extra scratch file exists. Validate all counts, references, flags, arithmetic, capacity sums and canonical generated names before accepting a record; checksums detect corruption, not malicious tampering protection.

A private same-process file adapter durably registers its writer scope before exclusive file creation, records exact opened file identity before payload writes, checks the reservation before each chunk, and retains all charge on partial/unknown writes. The adapter never returns a path, stream or descriptor. Only successful force and close of the exact handle, followed by its scope retirement, allow immutable sealing/digest persistence. Metadata writes use bounded next-file creation, force, close, same-directory atomic replacement and directory force before acknowledgment; any uncertain outcome blocks further mutation and cannot select an orphan next or convenient older/default state. Deletion first journals hidden tombstones for all grouped members, waits for all exact scopes to retire, verifies owned identities, unlinks and forces the directory, then releases charge in a later complete checkpoint. Removal failure retains charges; no replacement actor or guessed successful close is allowed.

Startup accepts no new admission from an existing namespace in this increment. A valid current snapshot can restore conservative accounting for recovery display, but old operation/worker/descriptor authority remains blocked. Missing/corrupt/unknown current metadata never initializes an empty replacement. Process/epoch UUIDs and thread IDs identify records, not death evidence. The cooperative adapter admits no native/provider/IPC FD delegation. Whole-app reconciliation later needs a verified exact process-incarnation death and no escaped-descriptor boundary (including real platform evidence); a FileLock, PID/new epoch, callback, unlink or timeout cannot provide it. Failure to establish that boundary remains recovery blocked, preserving the full D4 target.

Order source preparation: extend ledger checkpoints/group accounting and strict bounded journal codec; implement actual private noBackup file operations and the narrow store adapter; add meaningful JVM filesystem-fault/model tests and opt-in Android exact file/rename/held-handle/owner-loss checks; complete a brief source correction and immutable packet receipt. Root alone publishes and runs guarded focused JVM/build/lint/device checks, then the required fresh Astra/high review. Tests must distinguish pre-authority commit failure, short write/ENOSPC/failed close/force/rename, before/after-rename uncertainty, corruption/orphan-next refusal, held actors, grouped one-or-none/idempotence, stale cancellation and conservative deletion accounting. API26/current durability, whole-app death, delegated actors, actual backup transports and scanner/product admission remain explicit unaccepted seams; no test receipt fabricates them.

Before implementing the Android file adapter, refine the journal header to carry the kernel boot UUID, numeric owner PID and `/proc/self/stat` start-time ticks, in addition to the random logical process/owner incarnations. These32 extra bytes make the final fixed header104bytes, one maximum generation41096bytes and both capacities82192bytes. They are identity evidence only: this increment still refuses startup mutation. The future same-process-only reconciliation candidate must positively establish the recorded exact task is gone (or a different boot/task incarnation), independently prove no descriptor/path authority escaped to any other process, and reconcile every registered actor before cleanup. Inaccessible/ambiguous `/proc` identity or any delegation stays blocked. Persist these identities now rather than later discovering that old UUID-only records cannot be reconciled. API26/current availability of these reads remains an actual acceptance requirement; no success is assumed from source. This refinement changes no product limits and adds no recovery-unblock API.

The Android adapter additionally holds one zero-length namespace mutex file for the process lifetime and a same-process registry. This is only to prevent a second metadata reader/committer from holding an old unlinked generation while the first creates next; it is not retirement or recovery authority. Validate its generated fixed name, regular type, app UID, single link and zero length. It adds zero logical file bytes to the derived capacity, while filesystem allocation overhead remains outside a logical-length claim. No lock acquisition unblocks existing snapshots. Root-created synthetic diagnostics own fixture cleanup only after their actual private handles retire.


Source-completion clarification, before publication or validation: the final version1 format uses the refined104-byte header,112-byte allocation record,48-byte actor record and32-byte checksum:104+256*112+256*48+32=41096bytes per complete generation,82192bytes of permanently charged current/next capacity. The earlier72/41064/82128 calculation above records the initial design, not the released format. The kernel-incarnation refinement was appended before its adapter code; this paragraph makes the final constants unambiguous. Current source requires successful bounded boot-ID and self-stat reads even for a fresh namespace, before initialization; restricted platform access is an unmeasured refusal condition, not optional metadata or a fabricated death proof. Existing-namespace restoration stays blocked regardless of a matching identity. Exact kernel task identity plus independently established descriptor non-delegation is the concrete later reconciliation path; actual whole-app-death checks are not supplied by this component.

### 2026-10-10 — Root publication of the coherent bounded store, validation pending

Root read the final store, Android adapter, complete journal codec, ledger delta and all new test sources, checked relevant architecture/SPEC D4, exact target bases and immutable packet inventory, then published the exact six files in `.scratch/P-048-bounded-store-source-1/publication.json`. Five targets were absent and the ledger base matched; existing edits were preserved. This source publication is not acceptance: no build, JVM or Android result yet. The store remains uncalled, exposes no preview/Keep/Send/scanner authority, and restored namespaces remain recovery blocked. Prepare only the thin existing-runner delta selecting both exact20-method JVM sets and two new current-Android synthetic storage methods; old failed SQLite evidence/method selection remains unchanged. Mandatory scanning and full D4 restart/backup/product gates remain open.

### 2026-10-10 — Compiler failure and narrow public-API correction plan

Actual session18625 exited1 at `compileDebugJavaWithJavac`: public SDK37.1 exposes neither `Os.unlink(String)` nor `OsConstants.O_DIRECTORY`. No JVM/device tests ran. `.scratch/P-048-bounded-store-build-00sCJJUS/build.log` preserves the two errors; peak767053824 bytes and all high/max/OOM counters0. Scope `purl-bounded-store-1791664365-1075771.scope` retired inactive/dead with empty ControlGroup. Root inspected the actual public SDK `android.system.Os` signatures: `remove`, `open`, `lstat`, `fstat` and `fsync` exist. Correct only the Android adapter: use public `Os.remove` after existing exact generated regular-file identity/bound checks; open a previously validated owned directory read-only with CLOEXEC/NOFOLLOW, validate its opened descriptor is an owned directory matching the pre-open device/inode, then fsync and close. No numeric private constant/reflection or weaker retirement/removal rule. The private serialized namespace admits no outside actors, so this retains its existing same-process non-delegating path boundary. Rerun focused compile/JVM/lint because source changed; preserve original source/invocation/failure and pin corrected source in a thin invocation derivative. Actual Android still must test directory barriers and held file cleanup.

### 2026-10-10 — Focused JVM pass, API26 lint refusal and conservative correction

Actual corrected session1410 exited1 only at lintDebug. Assembly and both exact20-method JVM suites passed with no failures/errors/skips; original XML/log retained in `.scratch/P-048-bounded-store-build-fhwA2PTq`. All3 lint errors are the same API27-only public `O_CLOEXEC` field at payload/current/directory open. Peak1676955648 bytes; high/max/OOM0; scope `purl-bounded-store-1791664513-1076473.scope` retired inactive/dead/empty. Do not suppress the errors or replace atomic CLOEXEC with a racy open-then-fcntl operation. Root cannot establish an API26 public atomic equivalent from current local SDK evidence; bounded official-source retrieval attempts returned no usable source. Select a conservative SDK guard around the constant: below27 throw IOException before opening any private descriptor. This keeps the uncalled cooperative component unavailable on26 and makes that compatibility limitation explicit; it does not raise the app minSDK, change existing behavior, complete fullD4/min26 acceptance, or grant production authority. CurrentAPI36 synthetic checks may proceed; a provenAPI26 equivalent remains future work. All gates and tests retain their original requirements. Rerun focused build/JVM/lint for this actualsourcechange, then currentdevice and ordinaryrestore.

### 2026-10-10 — Corrected build and actual current-Android cooperative storage observations

Session94928 exited0: assembly, exact20ledger+20store JVM methods and lintDebug passed, with peak1300369408 and high/max/OOM0. `.scratch/P-048-bounded-store-build-JeQH4EyY/result.json` SHA256 `f8c0195155b78c38eae5c3a951730d55337ff5a1a4cf260d4ae5e51eca471e94`. Actual build scope `purl-bounded-store-1791664732-1077140.scope` was independently observed inactive/dead/empty. New Android adapter factory explicitly refuses SDK26 before namespace claim; this is a recorded compatibility gap, not app minSDK change or fullD4 completion.

Session35017 exited0: both exact selected OwnedContentStoreDeviceTest methods naturally started/finished/passed on API36/x86_64/4KiB. Actual57ms instrumentation observed kernel identity acquisition, private file force/close/rename/directory barriers, held payload descriptor and closure, grouped retained accounting/charged deletion, live owner-loss fencing and refused replacement. All APK bytes were checked before/after, exact target/test processes were absent before owned uninstall, emulator/session/collector retired, cleanup.errors=[] and Intel/-Vulkan rendering was verified. Peak4525133824, high/max/OOM0; sock_throttled463 retained. No active bounded-store scope remained. `.scratch/P-048-bounded-store-cell-bfshjrs9/result.json` SHA256 `340ddbdf1883dc7b7c021d9b7562c6c48e4df0a03d07add5e3756dc158324544`; cleanup `73bcb92ae7273b9eccc50f74846f16d1c474e0d57c3fba4183a5d4d8e5cca244`. Neither test kills/restarts a process or proves power-loss, backup transports, fullD4, delegated authority, scanning or content publication. Existing namespaces remain blocked. Session99384 ordinary artifact restoration is now live; independent review waits for actual exclusion/retirement receipt.


### 2026-10-10 — Ordinary restoration and independent bounded acceptance

Session99384 exited0. Ordinary app/test assembly and lint passed; both diagnostic descriptors are absent from both APKs. Restore receipt `.scratch/P-048-bounded-store-restore-hEcCWksS/result.json` SHA256 `a1f1d517cc0d1a0aa31ba5ca3bde852c52a7c349eb5165d642af308fc38e843b`; peak2328113152, memory events0 and owned scope retired. Root correction check verified current source/evidence, exact test discovery and cleanup before fresh no-history `gpt-6-astra`/high reviewer `/root/bounded_store_actual_review`. Actual verdict APPROVE for the bounded uncalled cooperative component, no blockers or missing scoped validation. Report `.scratch/P-048-bounded-store-review-1/report.md` SHA256 `ec5942b5c8633695d22b603c9ce3d2d4bc8f356dc01f38040d9cc657283010f8`. No further unchanged heavy checks requested. API26, actual owner death/restart reconciliation, delegated boundaries, scanning and full D4/product acceptance remain outstanding. No production caller or SPEC change.


### 2026-10-10 — Next actual-death discriminator selected before source

Root read the complete focused restart analysis `.scratch/P-048-restart-analysis-1/report.md` SHA256 `6c443d2ad3067cc21c22c29bbb69efa8bfae0abf471a0de34e656b77e3b1a958`. Current two cooperative tests cannot establish behavior after a real main-process death. Source-backed exit-history and PID/lock counterexamples reject those as descriptor barriers. Select exactly one two-stage opt-in diagnostic, preserving the unchanged reviewed store: arm a generated private fixture with a journaled open writer, exact identity/charges/hash and live signal0 receipt, then self-kill the actual main process; preserve expected instrumentation abort separately. A new ordinary app-UID process queries public Os.kill(oldPid,0), records exact ESRCH or refusal, and verifies unchanged blocked reopen, all old charges/actors and denied replacement/cleanup. No recovery-unblock or production caller, no release of charge, no SPEC/minSDK change. Root selects actual execution only after fullsource/invocation inspection. Descriptor non-delegation, process-death commit-cut/powerloss coverage and fullD4 remain separate; ESRCH alone cannot grant recovery. Reuse existing controlled Cell/serialized limits and exact APK/health/cleanup, with a narrow lifecycle adapter rather than pretending two natural JUnit passes. Failed/missing arm, ambiguous process absence, payload/journal drift or cleanup failure stops with evidence.


### 2026-10-10 — Published restart discriminator and assembly/lint

Root read complete diagnostic source/report/invocation delta, verified27 source/helper pins and seven exact links, and published only the absent opt-in OwnedContentRestartDeviceTest. Publication/current377-project-input hash record `.scratch/P-048-restart-diagnostic-1/root-publication.json`; reviewed production/store files unchanged. Staged source SHA256 `4245dab39cb0585e9975b0ba29f638fd6ebb385cea76b9ff7700f96c028cbd57`, report `631fe6cad851999427b94b0d0abc8d1dfc163d5c861e0517325a765117c95ae3`. Reflection only reads our private allocation identity for a real blocked cleanup call; no platform reflection/accessor/unblock.

Build5713 exited0: opt-in app/app-test assembly/lint, original40-JVM evidence explicitly reused without rerun. `.scratch/P-048-restart-build-EVilyQLN/result.json` SHA256 `5a267a6550e24d044c53015820a9cd4636cfa2a06a0db4a7c91e598bfebbb589`, peak1218711552/memory events0, owned build scope retired. Production app APK equals prior ordinary restored bytes; all3diagnostic markers appear only in test APK. Root rechecked377selected source inputs unchanged. Runtime6261 currently live at `.scratch/P-048-restart-cell-buzjrkeb`; this records dispatch only, not a death/restart result. Exact expected arm/abort and second natural pass are checked separately. Ordinary artifact restoration and fresh review follow actual terminal evidence.


### 2026-10-10 — Actual main-process death and conservative restoration

Runtime6261 exited0, one expected intentional abort and one natural observation pass, not two test passes. `.scratch/P-048-restart-cell-buzjrkeb/result.json` SHA256 `71e6bf3b8831247024eb1ad8857c64c24e75d2bb276d42009d6fa14c1206b069`; actual stage1 held a registered writer/descriptor and journaled90,384-byte charge before self-kill. Stage2 obtained real ordinary-app-UID ESRCH for the old PID, verified unchanged408-byte journal/4-byte payload/dev/inode and complete recorded actor/allocation fields, retained full charge and RECOVERY_BLOCKED operation/real cleanup/refused second claim. Exact raw abort and natural14ms pass were preserved separately. Cleanup `73bcb92ae7273b9eccc50f74846f16d1c474e0d57c3fba4183a5d4d8e5cca244`, errors[], all installed before/between/after/cleanup bytes equal, app/test process absence before uninstall, owned emulator/session/collector retired. Peak4386004992/high-max-OOM0; sock_throttled12 retained.377selected project source inputs unchanged. This is process-death preservation only, not delegated FD retirement, power loss or recovery authority.

Restore72322 exited0: ordinary assembly/app-test/lint, all3diagnostic markers absent bothAPKs; actual app/test hashes equal prior ordinary restored artifacts. `.scratch/P-048-restart-restore-qVayJr9W/result.json` SHA256 `a72c8a72041c25801a0c8991d4d49b878199765fd48e974529e78179392976bc`, peak2364846080/events0, owned scope retired. Root brief correction/source/evidence/cleanup/exclusion check completed, then fresh no-history `gpt-6-astra`/high `/root/restart_actual_review` dispatched for this diagnostic only. Verdict pending; no pre-review or production source/SPEC change.

### 2026-10-10 — Independent actual-death observation accepted

Fresh no-history `gpt-6-astra`/high `/root/restart_actual_review` returned APPROVE,
with no blockers or missing checks for the selected diagnostic. Root read the full
report and verified SHA256 `a93fdf4f4cfd48ecb12a18ea6e38a26d52c314be30d17b5f57d019ce98464f71`
at `.scratch/P-048-restart-actual-review-1/report.md`. The approval covers one
intentional abort followed by a naturally passing app-UID ESRCH/unchanged blocked
restoration observation, with charges retained. It does not approve delegated
descriptor retirement, recovery unblocking, full D4 or product publication. No
executable correction or repeated heavy check was requested. SPEC remains unchanged.


### 2026-10-10 — Usable recovery implementation selected before source

Root read the complete recovery convergence analysis
`.scratch/P-048-recovery-convergence-analysis-1/report.md`
(SHA256 `31d6011605df409f14bea4d60d7ee597c553ad5c305ed1126f410534bc650d0a`),
then directly inspected App initialization, the complete current store/journal,
Android descriptor and inventory operations, manifest and SPEC D4. The actual
death test preserves charges but cannot deliver a usable library. Main-process
Tor JNI leaves descriptor inheritance unproved; accepting ESRCH plus CLOEXEC
would assume the missing premise. A lean non-exported `:owned_content` service
with bounded byte-only Binder requests is selected over a whole-native audit or
permanently blocked recovery. Tor lifecycle remains unchanged. This is an
implementation of the accepted ownership contract, not a new product capability
or permission to publish unscanned content.

Prepare one coherent source increment: early App branch before Realm/capture/
archive/client initialization; exact service-process file admission; versioned
service-only journal domain that never reinterprets legacy main-process data;
bounded serialized epoch/client/request/chunk ownership with no descriptors,
paths, streams or mappings crossing Binder; actual old-owner retirement and
complete inventory validation; durable successor accounting, abandoned-stage
cleanup and preserved intact retained groups; explicit proven-drained empty
close/reopen. Unknown legacy/current bytes, PID reuse, corrupt/missing inventory,
uncertain commit/close, unaccounted files or actors remain charged and blocked.
Do not bypass existing reservations through a second namespace. Binder client
death requests fencing/handle closure and never authorizes early quota release.
No automatic retry or content operation replay.

Ordered validation will exercise new behavior: meaningful JVM recovery/commit-cut/
identity/group/cleanup and stale-request cases; relevant assembly/lint; actual
distinct-process initialization/dependency boundary, client death with held
writer, service death with successful reconciliation/cleanup and fresh write,
retained group preservation, and clean empty close/reopen. Main must hold no
payload descriptor. Refused ambiguous retirement and malformed FD-bearing IPC
remain negative cases. Root inspects source and owns actual guarded execution,
brief correction and fresh Astra/high review. API26 atomic descriptor semantics,
backup transports, independent producer ownership, scanning and product/UI
integration remain explicit later requirements, not waived acceptance. Preserve
prior reviewed source/results and draft this increment in scratch before publication.


Recovery preparation also distinguishes an unreadable/unknown boot identity from
a positively validated changed kernel boot: querying an old-boot PID in a new
boot would confuse an unrelated reused PID with the original owner. Root supplied
one bounded primary upstream source at
`.scratch/P-048-boot-source-evidence-1/linux-v6.6-random.c`, SHA256
`4527a60471782abb9a2b314864b620258147bdfd6e62184954c36a6c53b768ec`,
from [Linux v6.6 random.c](https://raw.githubusercontent.com/torvalds/linux/v6.6/drivers/char/random.c).
Its boot_id table uses a read-only, once-initialized kernel-static UUID. This
supports a separate changed-boot inference under the trusted-OS ownership model;
it is not an exact emulator-kernel-source or actual reboot-runtime claim. The
implementer must record the supported proof before code and retain an actual
kept-file reboot acceptance case; unknown identity and same-boot occupied PID
remain blocked. No code was executed by this 52,892-byte source retrieval.

### 2026-10-11 — Unpublished recovery premise contradicted; bounded reassessment

Root read the complete13-file service packet and1247-line diff, verified its
current/staged input identities, and selected missing main-process factory/FD
refusal, actual client death with a still-live storage process, and grouped-delete
commit-cut regressions before publication. Source remains scratch-only; those
tests do not grant recovery authority.

The finite primary-source report
`.scratch/P-048-platform-retirement-analysis-1/report.md`, SHA256
`d2f260872be5d677a491e5fbe71cc5553e448311f9b103887210430123b04d4c`,
contradicts the packet's same-boot retirement premise. Root read the entire report,
checked all21 artifact hashes, and directly inspected both pinned handler paths
and Android16 VM/trace ordering. Standard crash handlers copy a descriptor table,
scrub only numeric FDs0..1023, then spawn independent helpers. A payload/metadata
FD>=1024 can survive original-service ESRCH before helper exec; Android16 also
creates a non-exec stopped VM orphan. Nonfatal dumps can leave such copies alive
after original-handle closure or terminal CLEAN. This is a qualified source-backed
counterexample, not a measured current-device leak. Application-only confinement
and CLOEXEC do not exclude it; the packet lacks an original-open low-FD invariant.

Hold the service packet and preserve existing reviewed production. Do not treat
ESRCH, CLEAN, elapsed time, normal helper exec or lock acquisition as proof of
untracked copy retirement. Positively changed kernel boot remains a distinct
candidate boundary including old helpers; its actual implementation/runtime is
still unaccepted. Alternatives are conservative blocked same-boot restoration,
or a process-wide FD allocation bound enforced before any owned-file opening.
Select one finite source-only assessment of a minimal service-only native
RLIMIT_NOFILE bootstrap versus the conservative boundary. No generic runtime
audit, native framework, production/SPEC edit, dependency acquisition or repeated
unchanged test is selected. Full D4 and product admission remain incomplete.

The finite cap assessment is complete and root-read:
`.scratch/P-048-storage-fd-cap-analysis-1/report.md`, SHA256
`b55bf62d3505fc663452b9856eb21ba73264b2529619ff9b0fb332afd782c50c`.
Root independently inspected kernel allocation/dup/limit ordering and verified
the exact report/source receipts. A service-only hard+soft RLIMIT_NOFILE1024
before owned file authority conditionally excludes the high-FD crash-helper
counterexample across service threads. It does not validate earlier uncapped
generations or inherited/delegated payloads, independently prove retirement,
or grant recovery/CLEAN. Failure and EMFILE must retain charges; main/Tor must
remain unaffected. No runtime result exists.

Select only the smallest source preparation for that causal invariant: fixed
native bootstrap and Java admission utility, exact-private-process/no-reentry/
failure semantics, and bounded diagnostic methods for multi-thread limit checks,
high-target dup refusal, pre-cap high-FD negative control and EMFILE behavior.
Use existing pinned NDK/held diagnostic sources and accepted execution helpers;
do not add a JNI framework, new dependencies or another runner. Keep candidate
source in a new scratch packet, without modifying production or the held recovery
packet. Root will choose compilation/device invocation after full source reading;
fatal/nonfatal helper and descriptor-retirement verification remain required.
Uncapped journal provenance requires separate correction before any recovery
implementation can be selected. No SPEC or minimum-SDK change.

Root read the complete guard candidate and both insertion fragments in
`.scratch/P-048-service-fd-guard-source-1` (report SHA256
`c2eded7ef39f5aae58864995f351d5fa886822bfd2d95e1a5f4d9fd2f5c304dc`).
The source has fixed process identity and one irreversible 1024 hard/soft cap;
calling-thread privilege samples do not prove every thread is unprivileged.
No compilation or runtime evidence exists. The old recovery sources remain held.

The next discriminating check is a guard-only private-process diagnostic, without
opening an owned-content namespace. This separates the cap's actual kernel and
Java/native admission behavior from the unresolved journal and recovery design.
Prepare a disposable standalone diagnostic using the existing build/execution
boundary, fixed private process identity, existing/new thread limit tuples,
main-process before/after limits, native low duplicates and high-target refusal,
an explicitly pre-cap high `/dev/null` descriptor, wrong-process refusal and
repeated-initialization refusal in distinct one-shot launches. The negative
control must show that the cap does not retire an already open high descriptor.
Use the existing NDK for all-ABI compilation and exact ELF/JNI checks after root
source inspection. Runtime requires current Android and API26 evidence; a missing
API26 environment remains missing coverage. Do not select EMFILE/store fixtures,
recovery publication, crash-helper integration or a new runner framework here.
Fatal/nonfatal descriptor-retirement and uncapped-generation provenance remain
separate gates before recovery or product use. Any loader, identity, cap or
observation failure must fail this diagnostic rather than grant storage authority.

The finite guard-only packet is prepared and root-read at
`.scratch/P-048-fd-guard-diagnostic-source-1` (report SHA256
`aa1879dc98b27923fd547444c02c4fc73363ab447430b776b3973c50040e9eb2`,
packet manifest SHA256
`81ca8efefbd02c21bfa2f23da7bfa7cdc5738c2d7f184f944044ca13e5516f6a`).
Root inspected the complete service/test, reduced C/Java diagnostic delta,
manifest/Gradle configuration and exact compile/runtime instructions. All20
packet artifacts,18 source/harness pins,15 direct tool identities and nine
coordinate artifact identities match. The original guard C/Java are unchanged;
the diagnostic subset contains exactly seven JNI methods and no regular-file
enumeration, store, EMFILE or recovery path. Three single-method launches cover
the private cap/thread/high-control/dup checks, repeated initialization and
wrong-main-process refusal. Main before/after tuple equality is explicit.

No compiler, Java build/lint, ELF/APK check or runtime was executed. Full offline
resolution remains unverified. The existing6144MiB helper admission floor is
retained; current resource pressure prevents selecting its guarded build/device
invocation. Production, held recovery packets, old namespaces and SPEC remain
unchanged. This preparation grants no descriptor-retirement, recovery/CLEAN,
API26 adapter or fullD4 acceptance.

Select a finite native-source compilation separately from the pending Android
helper build/device phase. Two small C translation units can be compiled and
their ELF/JNI interfaces inspected without Gradle, an emulator, executing the
generated libraries or accessing owned content. Keeping this check behind the
emulator's memory admission would withhold useful compatibility evidence even
though its actual resource demand can be bounded independently. This does not
change the6144MiB admission for the prepared Android build/device or P-051 static
completion. No lower-memory emulator or altered Android runner is selected.

Use one serialized compiler-only scope: UID1000, at least1024MiB available before
and after acquiring the existing local-test lock, MemoryHigh384MiB/Max512MiB,
SwapMax0, CPU100%, TasksMax32, internal180s/outer195s. Compile the four exact
API26 ABI argument arrays sequentially into a new disposable output directory;
preserve the frozen source packet. Bound each compiler/ELF child and its log,
record natural exits and process-group retirement, source/tool/output hashes and
resource events. Any cap, timeout, warning/link error, JNI/ELF/API-note mismatch
or unresolved tool identity is a failed compiler gate; do not raise its cap or
rerun automatically. Inspect exact exported JNI inventory, architecture, Android
API26 note,16KiB LOAD congruence, hardening, allowed native dependencies and public
API26 unresolved-symbol definitions. This result can establish compilation only;
actual Java/APK/lint, current/API26 runtime, privilege/retirement/provenance and
fullD4 gates remain separate.

The first compiler-only invocation completed ARM64 C compilation/link and exact
ELF/JNI checks naturally, then failed its API26 unresolved-symbol boundary:
the output contains a WEAK undefined `memfd_create` absent from API26 stubs.
Whole result remains failed at
`.scratch/P-048-fd-guard-native-actual-n0mo2t10/result.json`, SHA256
`1c131dc09783425444b666ae847b30bb38b0638bce3ee98d4ece0c0b071d3e0f`.
The other three ABIs were not attempted. Four children exited0 with process
groups retired; peak257261568 bytes/all memory events0, owned compiler scope
inactive/dead with empty ControlGroup. No generated library/Android/Gradle ran.

Root saved complete symbol/disassembly evidence. The linked ARM64 C11 compare/
exchange operations use compiler-runtime outlined helpers; linked `aarch64.c`
supplies `init_have_lse_atomics` and CPU feature initialization. The unknown
weak reference is outside the guard's own C source. Its presence is not proof
of an actual API26 load failure or descriptor leak. Select a finite causal
analysis of the exact official r29 runtime/compiler sources and guards, comparing
baseline ARM64 `-mno-outline-atomics` with an explicitly justified weak-probe
boundary. Do not accept every weak import or relax the public-API predicate
without evidence. Removing unnecessary runtime startup helpers is preferable if
baseline C11 atomic semantics and API/ABI coverage remain intact. Preserve the
failed result; no automatic retry, cap increase or production/SPEC edit.

Root read and verified the finite atomics analysis packet (report SHA256
`65dfe8dafd48ffb8a447a2ef4ed6869bd41371257b20cc1d38daddf857c77fda`)
and its twelve input pins. Installed r29 runtime objects and pinned LLVM base
sources support the injected weak symbol as a null-checked CPU-feature sentinel,
not a direct call by the guard. Select exactly one ARM64-only discriminator:
insert `-mno-outline-atomics` after `-O2`, retaining C11 sequential consistency,
API26, sources, hardening, JNI inventory, strict public-stub checks and the
previously selected compiler-only resource limits. Leave all other ABI arguments
unchanged and preserve the original failed output/checker. Compared with admitting
that weak import, removing unused CPU startup reduces the guard's native boundary;
the tradeoff is exclusive-instruction retries on newer ARM64 processors too.

A new derivative check must save complete ARM64 symbols, disassembly, sections and
relocations. Require removal of outlined atomic/CPU-feature helpers and memfd
imports, baseline inline acquire/release exclusive loops without LSE instructions
or atomic-library substitutions, and unchanged public API/JNI/ELF predicates.
Only after those ARM64 checks pass may the unchanged other ABI compilations run.
Root will inspect actual operation lowering and init-array evidence separately;
an all-ABI compiler result still grants no Android loading, process-cap, service,
descriptor-retirement, recovery or product acceptance. Failure stops this finite
discriminator for reassessment rather than selecting more flags automatically.

The selected discriminator completed successfully for all four ABIs. Actual
result `.scratch/P-048-fd-guard-native-baseline-actual-ysx9i61f/result.json`
SHA256 `6a2a1d6276882935400cc3d4b4f56f16c9ab6c9fa21e5d2051b7b17fef528610`
records exact JNI exports, API26 stub coverage, architecture/Android note,
16KiB LOAD alignment and RELRO/NOW/non-executable stack. Root verified the sole
ARM64 argument change and unchanged other arguments/sources/tools. All18 children
exited0 naturally with retired groups; peak275054592 bytes, memory events all0,
owned scope inactive/dead with empty ControlGroup. The original failure remains.

Root inspected actual ARM64 operations: both strong compare/exchange sites and
the negative-control exchange use inline LDAXR/STLXR with conditional retry;
state observations/fences use LDAR/STLR. Outlined atomic, CPU-feature and weak
memfd symbols are absent, with no LSE atomic instruction or atomic dependency
substitution. The output has no init-array; ordinary CRT fini-array entries
remain. This is an actual output observation, not a general guarantee from the
flag. Root evidence SHA256
`b2f7848d56b38205018a195c88257808475f43c39ddcb4592cfd98adab809e0e`.

Select preparation of one derivative standalone Android helper packet consuming
these exact saved libraries without recompilation. Keep the original helper Java,
manifest/process/test behavior and all old packets unchanged. Pin source/library
identities and derive the existing guarded build/static and three fresh one-shot
runtime invocations, retaining the6144MiB Android admission floor. Preparation
and compilation are not Android loading/runtime or storage/recovery acceptance;
actual build/static, fresh-process runtime and independent actual review remain.

The reused P-047/Cell resource envelope has no recorded task-count bound. Treat
that as a provenance limitation, not an inherited numeric guarantee. Root selects
TasksMax96 for this new finite build/runtime packet, consistent with the inspected
P-051 native Android scope (`run.sh` and actual resource receipts); retain the
P-048 helper's other selected limits unchanged. Record and verify pids.max96 and
pids.events. Any task-limit event fails this attempt; no automatic cap increase.
This is an explicitly selected orchestration bound, not a historical P-047 claim.

The finite Android orchestration packet was released and root disk admission
passed (manifest `2d41031cdcd583edc40df0feb5b649639b220f862c34264e4adfb86f603f4452`;
33 packet-file and180 dependency pins). Original10 project files/two C files are
byte-identical; four saved native libraries are inputs. Root read the complete
new build/static/runtime/receipt mechanisms and retained Cell health path. No
Android build/static/runtime has run; the memory floor remains unmet.

Root correction check found one remaining retirement-reporting gap: the emulator
cleanup can send SIGTERM/SIGKILL before observing code0, without recording that
escalation. A handled signal could produce0; it cannot be classified as natural
completion from that result alone. Select one new derivative, preserving this
frozen packet, that records every forced emulator/owned-group signal and makes
any such escalation fail the gate while still completing owned cleanup. Retain
ordinary adb shutdown plus natural wait0/retired group as the success path and
keep intentional continuous Logcat shutdown separate. No new runtime case,
framework, capability, resource change or Android execution is selected. Verify
the exact small delta and all retained source/library/tool identities; actual
natural completion, failure cleanup and outer-scope release remain runtime gates.

### 2026-10-11 root Android build checkpoint

Root inspected the forced-retirement correction. Its copied shell literals still
named packet1, so the source was not executable as packet2. A minimal packet3
repairs exactly those two literals and execution argv; root read the full delta
and disk admission passed. Previous packets remain unchanged.

The human selected closing browser tabs; MemAvailable rose to7302500KiB and
the unchanged6144MiB guard passed. One actual packet3 offline build completed
74 Gradle tasks naturally in18seconds, including both APKs and lint. Static
admission then failed on target-class inventory: known Kotlin/AndroidX classes
are packaged outside the three helper-owned class families. Preserve this
failure in `.scratch/P-048-fd-guard-android-orchestration-3/root-build-actual-d12ZUJTG`.
No device executed. Peak1409114112bytes, memory/task events0; outer scope
inactive/dead/success with empty ControlGroup.

Select causal analysis of the actual dependency graph and finite inventory
contract before correction. Compare excluding unnecessary dependencies against
precise identity-backed library classification; do not blanket accept unknown
classes or rerun unchanged Gradle. A saved-build static completion may proceed
only after root inspects that focused diagnosis and revised predicates.

### 2026-10-11 runtime task-limit reassessment

Saved static completion passed separately, retaining original failure. Root
released composite original Gradle and five static-command/scope evidence and
selected the three exact methods. Actual
`.scratch/P-048-fd-guard-runtime-run-g7aor37u` failed before boot UUID or package
installation. Emulator log reports thread constructor failed/Resource temporarily
unavailable; pids.max96/pids.events max1, emulator exit-6. Memory peak187940864bytes
and all memory events0. Owned group retired; alias/SDK/protected metadata equal.
This disproves the root-selected96-task runtime envelope, not the Java/JNI test
behavior or workstation memory capacity. Static build96 remains sufficient.

Retaining96 cannot start this actual host/Intel renderer. Removing all task
bounds discards useful runaway protection. A tiny increment would guess the
remaining renderer/ADB thread demand. Root deliberately selects512 tasks for
this emulator runtime, giving bounded headroom across native driver/CPU/ADB
threads while unchanged5G/6G/512M memory, CPU300,15minute deadline and6GiB
admission remain the principal resource controls. This is a documented revised
runtime selection, not automatic cap increase or memory-guard bypass.

Prepare one thin runtime-profile/worker derivative with only selected512
admission/event checks and packet entry location changes; reuse all saved APK,
source, static evidence, methods and private-process checks. Any new task-limit
event still fails; capture actual pids.peak where supported. Preserve96 failure
and run one new finite operation after root reads the exact delta. No new APK
build, product/SPEC change, GPU mode, test case or unrelated-process control.

### 2026-10-11 complete runtime-boundary reassessment

Actual saved static completion passed; runtime512 booted healthily and installed
both APKs, but no guard method ran. The host required a `nativeLibraryDir` dump
field absent on this Android build. Its report instead provides the exact
codePath, legacyNativeLibraryDir=codePath/lib, extraction=true and x86_64 ABI.
The host rejected that text before reading the extracted library. Cleanup
incorrectly reused the native compatibility check as package ownership authority,
blocking uninstall. Parent emulator exit0 was followed by a recorded remaining
session SIGTERM, so natural retirement was not proved. All failures remain failed.
On the next owned boot root observed both packages absent without uninstall;
that does not retroactively establish prior cleanup. Runtime peak4652449792bytes,
pids.peak207/max512/events0; memory low/high/max/OOM0, sock_throttled4.

Root read the full options-only reassessment in
`.scratch/P-048-fd-guard-runtime-reassessment-1/report.md`. These are coupled host
observation/ownership errors, not evidence that JNI or the guard failed. Retaining
the old field assumption cannot reach the test; permissive path discovery or
name-only cleanup would remove identity checks. Changing Java to emit a directory
would require a new APK unnecessarily. Select one thin host-only correction:

1. Keep exact single installed APK/codePath/UID equality. Require the observed
   legacy root exactly codePath/lib, extraction=true, primary x86_64 and no
   secondary ABI. Read one derived lib/x86_64/libpurl_owned_fd_guard.so and require
   its frozen size/hash. Missing, conflicting or unexpected facts fail.
2. Separate per-package cleanup authority from native compatibility: prior absence,
   successful selected install and current exact base APK/UID permit removal of
   that package. Record unknown ownership and continue independently with the
   other proved package; native failure remains failure.
3. After ordinary adb shutdown and bounded parent wait0, allow a selected five-
   second no-signal drain, polling100ms and recording exact-session PID/state/
   PGID/session snapshots. An empty live set permits natural retirement. Expiry
   fails and permits only recorded owned cleanup signals. This is a session
   observation, not proof about helpers that leave it; Logcat teardown is separate.

Preserve source/APKs/libraries, all three exact methods, route-free private
process boundary, fresh-case and raw/log receipts, installed before/after checks,
health, existing memory/CPU/deadline/Tasks512 controls and all earlier failures.
Root will inspect the complete small delta before one actual unchanged three-
method run. No rebuild, new recovery mechanism, product or SPEC change is selected.
The actual read/load/native prerequisites and raw method formatting may still
fail; report that evidence and reassess rather than accepting absent observations.
An independent actual review follows only meaningful runtime proof. This gate
does not establish debuggerd retirement, safe store recovery, API26 device support
or production publication authority.

### 2026-10-11 actual guard-only method failure

Root inspected the complete three-boundary derivative and all9 packet/24 saved
input identities; the three-method phase and original checker are unchanged.
Actual run89625 used manifest
`d0fcfd4ae982e261bef56f477046e65e2f08b21d7cd3cec2a07b105fdb94bbd8`.
The boot was healthy, installed target/test APK and extracted x86_64 ELF byte
checks passed, and the first selected test actually ran. It failed at
GuardOnlyDeviceTest.java:184 because Binder.transact returned false; raw output
reports one test/one failure, not zero executions or a successful native receipt.
The other two methods did not run. Result
`.scratch/P-048-fd-guard-runtime-run-1x_9vcxz/result.json`, SHA256
`6a07c863abe1213d5c67b466a0e35393a1da7b88c677bf1009d4f0b199fbda63`.

Actual private-process log says the frozen native library loaded successfully.
ActivityManager records caller4912 Binder code1/flags2/error-74. The fixture
rejects every flags value other than0; this is a concrete candidate cause, not
proof of the returned49-long guard state or any kernel-cap assertion. Select
only a bounded primary-source explanation of injected flags and the endpoint's
other refusal predicates before any correction or new device run. Do not blanket
allow flags, suppress the failed assertion or grant storage authority. No next
APK, source patch or heavy run is selected at this checkpoint.

All three host-boundary corrections now have actual positive observations:
exact extracted native read, independently owned exact-byte package cleanup,
and natural session drain in0.881seconds with no forced emulator/group signals.
Both packages were uninstalled/confirmed absent; emulator returned0 with no live
selected session members. Protected metadata/configuration equal, cleanup errors
empty. Peak4263723008bytes, pids.peak208/max512/events0; memory low/high/max/OOM0
and sock_throttled603 retained. Root's post-exit user-systemd matching scope
query returned0 with no matching units. The outer scope name was not captured;
this is pattern-absence evidence, not an invented per-unit status receipt.
Cleanup SHA256
`ba697d48be75f03aa26b2cf764b3f51fd57f3affa8886459b5ae6ffc1597bdf1`.
Whole diagnostic remains FAILED. No actual substantive acceptance review is
requested on the failed method; API26, recovery and full product gates remain.

Root read the complete Binder/AppOps report in
`.scratch/P-048-binder-flags-analysis-1/report.md`, SHA256
`6d15dbfb4c79ef98dc15516d680a8a25587b5185e181946eb04317c1fa7cc24a`,
and directly checked official Android16 BinderProxy's synchronous flag injection.
Bit2 is framework AppOps bookkeeping, distinct from one-way/FD authority.
Native handler false maps to UNKNOWN_TRANSACTION/EBADMSG, matching observed-74.
The actual server's other predicate values were not logged. This source-backed
cause does not supply a successful native receipt or the exact emulator framework
bytes. Official release-tag sources were browsed; full upstream byte acquisition
failed DNS and that provenance limitation remains recorded.

The report also checked reply framing: BinderProxy does not insert/consume raw
success payload bytes; explicit writeNoException/readException must be paired.
Adding only readException would misinterpret length49/PID. Select preparation of
only the smallest diagnostic service change admitting exactly0 or2, with a named,
documented local compatibility value instead of hidden-API reflection/linking.
Keep same UID, no FD, empty payload, non-null reply, terminal state and exact
READ/STOP code checks. Unknown bits, one-way1/3 and clear-buffer32 remain refused.
No client/test/native/raw reply change is needed for this success-path correction.
Permissively accepting all flags would lose that boundary; a paired standard
framing conversion would add an unrelated wire change and is not selected.

Prepare a complete new service file and exact diff against the immutable source,
without another runner or touching held recovery/production. Root will inspect it
before selecting a rebuilt/static-checked APK and unchanged three-method actual
run. No new heavy run is selected now. Framework exception replies remain failed
receipts, not accepted data; full recovery, API26 and publication gates stay open.

Minimal source correction is prepared in
`.scratch/P-048-binder-flags-fix-source-1/GuardProbeService.java`, SHA256
`91ea984d03d16707ec59323daad6f718f97bebe72687595b04165fdd60de37f3`.
Root read the complete two-region diff, verified base/new/diff/README identities
and reconstructed exact original bytes by removing only the named constant and
restoring the flags predicate. All other service bytes and client/test/native/
held-recovery/production sources remain unchanged. This is source inspection
only: current saved APKs lack the correction; rebuild/static checks and the
three-method runtime remain pending. No new acceptance review or product
enablement follows from preparing it. All heavy scopes and source agents are
retired at this checkpoint; the goal remains incomplete, with two exact I2P/
shared-status human SPEC approvals still pending.

### 2026-10-11 next goal continuation: corrected diagnostic build/runtime

Previous turn is progress: actual native Tor scoped approval, actual guard method
failure/clean retirement, verified Binder causality and exact service correction.
Current Git remains dirty and is preserved; no heavy scope or agent is running.
Select application of that correction only to a fresh standalone diagnostic
build derivative, retaining old sources/results and all four frozen native
libraries without recompilation. Reuse the successful precise Kotlin/generated
class static classification and the corrected host-boundary runtime; do not
reintroduce the original verifier failures or create another general harness.
Compile/lint and fresh installed/static evidence must identify the new APKs;
old APK equality is not evidence that the new code is packaged.

One test uncertainty merits a meaningful regression addition: synchronous caller
flags0 may reach the server as0 or2 depending on framework sampling. A passing
unmodified call therefore need not exercise the repaired branch. Retain all three
method names and fresh-process/native assertions, adding an explicit synchronous
bit2 READ in the private CAP/REPEAT methods and requiring its complete validated
array to equal the ordinary flags0 READ. Include a descriptor-free synchronous
clear-buffer32 refusal and another ordinary READ equality check to prove the
refusal neither grants command authority nor changes the stored receipt. Avoid
one-way probes whose caller success is not a server acceptance receipt. Keep
test/client-only synthetic flag values out of production. The existing raw
one-test, value/log, unique-incarnation, UID, byte and retirement predicates remain;
no added test method or ownership/content/file/recovery authority.

This supersedes only the earlier choice to keep test source completely unchanged;
the service correction and reply protocol remain identical. Before code, root
selects one thin build/static/runtime preparation for this exact delta with
6144MiB floor, staticTasks96/runtimeTasks512 and existing memory/CPU/deadline
controls. Root inspects the complete source/tooling delta before serial actual
build/static and three-case runtime. Any actual source/loader/flag/native or
cleanup failure stays failed. No memory bypass, renderer fallback, platform
capability weakening, production integration or SPEC change. Actual API36 proof
still cannot substitute for missing API26/other-ABI/helper-retirement/recovery
gates. After meaningful checks and root brief correction, a fresh Astra/high
review evaluates this bounded component with missing full-product checks explicit.

Corrected standalone packet is released at `.scratch/P-048-fd-guard-binder-orchestration-1`, manifest `72918ed46baddece94c213ef125870823065617ddb6cf8c12d87a20c6110e817`. Root read the complete two-source/four-tooling diff and verified all frozen inputs. Actual offline build/static finished naturally with zero lint Error/Fatal, exact target class set and compiled flag-regression calls, four unchanged packaged native libraries, tasks96/events0 and 1,346,519,040-byte peak/all memory events0. Observed scope inactive/dead/empty and all five analyzer completions natural0; no unseen descendant census is claimed. New actual target/test APKs and root runtime-input release are recorded under `root-build-actual-A8sbCC6p`; prior APKs cannot qualify. The selected three-method runtime is active under the unchanged memory guard and selected tasks512. Runtime acceptance/review remain pending; production and held recovery remain unchanged.

The corrected actual runtime is FAILED, retained at `.scratch/P-048-fd-guard-runtime-run-1zfao5yr`: first private CAP method again returned false at its initial ordinary synchronous READ, before explicit bit2/clear-buffer32 assertions; other two methods did not run. This contradicts treating bookkeeping-bit rejection as the sole cause. Exact new APK/native installation, startup health and private native loading passed; no valid49-long native receipt or guard-method acceptance is inferred. Both owned packages were removed independently; natural emulator/session retirement had no forced signals and no remaining exact-session members. Peak4,394,094,592 bytes, pids.peak212/max512/events0; memory limit/OOM events0 with sock_throttled220. Root selects a whole-predicate/framework-contract causal reassessment before any additional source correction or rerun. No acceptance reviewer is selected for a failed required gate. The source-only reassessment may use pinned official source and saved evidence; it may not widen UID/FD/payload/flags requirements or change held recovery/product/SPEC.

Root read the complete `.scratch/P-048-binder-reassessment-2/report.md` (22920b6d09ac3343146f917cdf1092e11a8d4fe24a5641676068ae5c6320c1b0). Caller flags2 are not receiver flags; official current-main native code adds TF_ACCEPT_FDS0x10 and forwards flags, but release-tag native delivery and actual endpoint values remain unproven. The false transaction can result from multiple predicates. Select only finite source-only telemetry preparation: exact old admission remains unchanged; one synthetic first-READ client tuple and one synchronized endpoint tuple/complete refusal bitmask/return decision expose all predicate values together. No payload/path/descriptor data or new command; raw replies, tests' failure assertions, native binaries and held recovery remain unchanged. Prepare complete service/test source files and exact delta against the corrected immutable candidate, with identities. Root will inspect that delta before selecting a new build/single-failing-method observation via existing controls. No runtime is currently selected; no allowlist correction is authorized by comparison-source evidence alone. This is a deliberate diagnosis check, not a claimed guard pass or acceptance review.

Root inspected complete telemetry source.diff/README/receipt and all5manifest source hashes; packet manifest b9d82fb02b461cb559969524b31a97efb71e5447cb64273984d23c3e702a0219. Admission, raw replies, original STOP and failure assertions remain intact; one synchronized firstREAD tuple exposes the complete predicate mask and selected boolean result. Select one thin existing-runner derivative to compile/package these exact files without native recompilation or new harness. Reuse the previously passed precise target class inventory, static inputs and corrected host-boundary cleanup; updated source/artifacts must belong to the new packet. Keep staticTasks96/runtimeTasks512, memoryfloor6144MiB/high5G/max6G/swap512M, CPU300 and existing deadlines. Root will inspect that finite derivative before executing build/static and the original three-method sequence, which stops at the existing first failure. An observed failure with predicate telemetry is diagnosis evidence, not a guard PASS; no verifier expectations/assertions are weakened. Only after actual predicate observations may root choose a protocol correction.

Actual telemetry build/static PASS at `.scratch/P-048-fd-guard-telemetry-orchestration-1/root-build-actual-wnSGkcBM`:74tasks/20s, lintErrorFatal0, exactpackagednative/inventory/compiledcalls, staticpeak1,395,535,872 bytes/allmemoryPIDevents0 and observedinactive/dead/empty scope. Actual observation `.scratch/P-048-fd-guard-runtime-run-23kvclda` remains FAILED firstmethod, but now differentiates the cause: clientPID4813/UID10215/callerFlags0/size0/noFD; endpointPID4830 code1 actualFlags18 callingUID=ownUID10215 stoppingfalse sizeposition0 noFD replypresent receiptlength49 refusalMask32 selectedReturn0. Sole measured refusal is exactflags gate; no other predicate is masked. This corroborates nativeTF_ACCEPT_FDS0x10 plus frameworkAppOps0x2, without claiming exactreleasebinary/source provenance or a native49longreceipt. Packagesremoved/naturalsessiondrain/no forcingsignals; peak4,808,286,208 bytes/pids212/events0/memorylimitOOMevents0/sock798. No guard PASS.

Evidence-supported next choice before code: drop temporary telemetry from the acceptance derivative and start from immutable binder-orchestration-1 corrected service/test; normalize only documented nativeTF_ACCEPT_FDS0x10 from the received flags, then admit only semantic0/AppOps0x2. This admits exactly0/2/16/18, not unknown/oneway/clearbuffer bits. Keep sameUID, noFD, emptyrequest, reply, stopping and command predicates independent and unchanged; rawarray/int reply and nativecode unchanged. A transport willingness flag does not prove descriptor absence and cannot establish prevention of installation before handler; no ownedpayloadFD crosses this diagnostic. Existing explicitbit2/clearbuffer32/equality regressions and allthreefresh-native tests remain. Prepare finite source+existing-runner derivative, no extra framework or nativecompile; root inspects before newbuild/currentAndroidruntime and freshAstrahigh review. API26/otherABI/helperretirement/fullstorage/productgates stayopen.


### 2026-10-11 guard-only actual acceptance and independent review

The finite native-flags candidate source manifest is
`b6f6d6a4a22c09d716f98033e4dc76403bd11554108777e3a531d57bc1135aba`.
Its service normalizes only native transport bit0x10 before the unchanged semantic0/2
comparison. Three-method test source and four prebuilt native libraries remain exact;
no native recompilation or telemetry remains. Root inspected the complete delta.
Offline Android assembly/lint/static passed under
`.scratch/P-048-fd-guard-native-flags-orchestration-1/root-build-actual-Jp9JNIvJ`:
zero lint errors, exact classes/compiled flag controls/native packaging, five analyzer
commands natural0, 1,343,549,440-byte peak and all memory/PID events0. Root observed
outer static scope inactive/dead/empty; no unseen-descendant census claim.

Actual `.scratch/P-048-fd-guard-runtime-run-ng42u47m` passed all three exact fresh
methods on API36/x86_64/4KiB: private fixed limits/threads/native duplicate controls,
repeat-initialization terminal refusal and wrong-main-process unchanged limits.
CAP/REPEAT private PIDs4867/5050, main refusal PID5223; private limits changed from
32768 to1024, pre-cap FD1536 remained usable until explicitly closed, high duplication
and raising refused. Explicit synchronous2 and clear-buffer32/equality assertions
ran within the unchanged first two methods. Each raw method1pass/0failures/errors/
skips. Result SHA256
`673a59a7d40948f24311cc9f822b9a9d1de42c06089d27834c348b72bb9638c8`.

Both exact owned packages were uninstalled independently; emulator ended naturally0,
no forced signals, exact-session members empty and protected inputs equal. Peak
4,687,101,952 bytes, pids213/max512/events0, all recorded memory events0. Cleanup SHA
`017dd0991a1c32bbab54af88fc54f9a32cfff3582fca4bc2e2f496b1173544f1`.
Root post-exit matching user scopes were absent. Brief implementer correction check
recorded under `.scratch/P-048-fd-guard-actual-review-1`, then fresh-context
`/root/guard_actual_review` (actual gpt-6-astra/high) selected under the standard
procedure. Verdict pending. This is diagnostic evidence only: no owned regular
files/store/recovery/publication, no platform-helper retirement proof, API26/other
ABI runtime/16KiB checks still missing. The complete P-048 product remains incomplete.


Fresh-context `/root/guard_actual_review`, actual gpt-6-astra/high/forknone,
returned **APPROVE** for the exact API36/x86_64/4KiB guard-only component, no blockers
or missing checks inside that diagnostic scope. Root read the complete report:
`.scratch/P-048-fd-guard-actual-review-1/report.md`, SHA256
`0b7295b7c00f5746f0034ba50b4f42366abc4c45365579772d11db597f3bba0f`.
This scoped milestone is accepted and retained; no unchanged rerun is selected.
The reviewer verified complete source/36 inputs/261 dependency hashes, exact
build/installed native/APK identities, actual3passes and natural owned cleanup.
The excluded compatibility, helper-retirement/recovery/content/publication gates
remain open. Do not record this as full P-048 completion or enable product storage.

### 2026-10-11: select composed capped-service recovery

The previous goal turn completed the local ICE diagnostic and relay-policy review.
Relay approval is pending, but usable owned-store recovery is independently
authorized and can advance. Root inspected the current worktree, held recovery
source/reports, approved guard evidence, current D4 and the implementer plan
`.scratch/P-048-recovery-integration-resume-1/analysis.md` (SHA256
`8dc053a1b082221be63b9d874c74520bac43a4970a8c78de3850da34e73da2b2`).
All six held existing-file bases still match current files.

Select composition of the existing service/store and minimal FD guard, rather
than another guard-only diagnostic. Cap initialization must precede owned file
authority in the lean private process; main/Tor initialization stays intact.
Journal version3 records the capped, non-delegating ownership domain without
changing the bounded header envelope. Old version1/version2 ACTIVE or CLEAN
records cannot be relabeled, migrated, cleaned or replaced as capped records.
The real service needs the measured Binder semantic-flags handling; body, UID,
no-FD, binding/client/request identity and serialized admission remain required.

Reuse complete inventory/digest reconciliation, preserved retained groups,
charged partial deletion and genuine empty clean-close/reopen. Same-boot
recovery must combine actual old-owner death with the capped confinement
contract; changed-boot recovery remains distinct. Unknown retirement, uncertain
commit or changed inventory stays blocked and charged. Risks are pre-cap or
delegated descriptors, stale request authority, premature quota release and
accidental attribution of guard-only evidence to full storage recovery.

Prepare the complete source delta in a new packet, preserving the held sources.
Use a minimal source-built native target with fixed production/diagnostic process
identities and diagnostic hooks excluded from ordinary APKs. Root will inspect
before integration/build. Extend existing meaningful JVM domain/recovery/commit-
cut/grouped-delete regressions and the real composed-service fixture: client
death, actual fatal and nonfatal crash-handler paths with owned files, EMFILE
failure, retained-content preservation, cleanup/new writes, clean reopen and
changed-boot recovery. No unchanged guard-only rerun, scanner revival, SPEC
change or production content publication is selected. Use existing guarded
serial build/device workflow, then fresh Astra/high implementation review.

### 2026-10-11 composed recovery build verification

The first diagnostic compilation exposed an unreachable checked-exception catch around `Os.sysconf`; the page-size assertion remains after removing that catch. The second build ran all60 focused ledger/store/recovery JVM tests, then lint caught two newer-API accesses in the diagnostic legacy fixture. Its command entry now repeats the existing SDK28 refusal. The corrected build passes all60 fresh tests and lint. Normal debug/release packaging and actual device recovery remain pending. The receipt collector was corrected to acknowledge the unchanged instrumentation APK retained from the immediately prior successful package task; it is not claimed as freshly compiled. Failed build evidence is retained in ignored local packets.

The ordinary debug/release build and lint passed, with diagnostic Java/native fixtures excluded and all four native ABI artifacts inspected. The first actual API36 recovery method failed at the nonfatal debuggerd completion assertion before a recovery result; remaining methods did not run. Owned diagnostic packages and emulator retired cleanly. Do not interpret the passed60 JVM tests as device recovery verification. Raw output is preserved in the ignored `P-048-capped-recovery-cell-qza_g5w3` packet. Next: inspect the exact diagnostic command invocation/completion evidence before selecting a correction or rerun.

The nonfatal failure is a diagnostic invocation defect: official Android UiAutomation passes String commands to Runtime.exec whitespace tokenization, so shell operators in the old command are not executed. Select explicit `/system/bin/sh` with the public RW pipe API and a bounded stdin script; retain debuggerd exit0, exact PID/process, output bounds and worker retirement assertions. Capture bounded synthetic failure output to distinguish permission/command failures on the next run. Production recovery source is unchanged. Recompile/lint the diagnostic and rerun the same ordered actual chain, stopping at the first required failure.

The corrected shell diagnostic ran but its original assertion was masked by an IllegalAccessError in failure hashing. No-restart instrumentation uses a distinct runtime package/classloader. A complete test-reference audit found two Journal.sha256 calls and the main-process factory probe as the only runtime package-private crossings. Select standard test-local hashing and a narrow public opt-in helper that invokes the real package-private factory from the app classloader, returning only its actual refusal. Preserve all command, PID, process, quota and retirement assertions; record the original cause before bounded raw diagnostic output. No production visibility or security policy changes. Next actual run must resolve the still-unknown debuggerd assertion from its transcript.


### 2026-10-11: reassess nonfatal crash-handler test admission

The third actual run, `.scratch/P-048-capped-recovery-cell-wskhwjyp`, stopped at the first nonfatal method. The preserved 46-byte command transcript is exactly `debuggerd: root is required\n\nPURL_DUMP_EXIT:1\n`. The corrected test reports the original completion assertion without a classloader failure. No later recovery methods ran and no recovery pass is claimed. The explicit-shell and classloader corrections remain justified, but the premise that shell UID can invoke this debuggerd CLI on the selected stock API36 image is disproved.

Stop invocation patching and reassess supported owned-process nonfatal dump triggering against the pinned platform implementation. Compare a documented app-owned trigger exercising the actual crash_dump handler with declaring this gate unavailable on this image. Do not root the emulator, broaden production authority, substitute a signal without verified handler semantics, or relax actual handler/completion/retirement evidence. Delegate a bounded causal/options report before selecting another runtime change. Storage integration remains unaccepted; the independent I2P transport source work can continue.


Root read the complete nonfatal-trigger reassessment and independently verified the pinned CLI UID check and bionic reserved-signal declaration against official source. Select one diagnostic-only self-trigger experiment on the existing API36/x86_64/4KiB cell: public Os.kill to the fixture's own PID with the platform-specific debugger signal35, no arbitrary target, production hook, new permissions, replacement handler or root. This internal signal meaning is not a portable app API. Preserve explicit-shell/classloader fixes where still useful, but remove the unavailable CLI invocation from this method. Require an armed low writer, exact owner start/boot identity/cap/accounting before and after, and bounded actual log evidence from a distinct crash_dump helper identifying the target and native backtrace; delivery or libc request messages alone cannot pass. Observe actual formatting before finalizing predicates rather than inventing successful output. Preserve cleanup/reopen/new-write checks and actual fatal/client-death/reboot stages. If the first observation yields fallback-only, missing helper, owner death or ambiguous attribution, stop this candidate and report the gate unavailable. No further speculative trigger changes are selected.


Root inspected and applied the two-file diagnostic self-trigger correction, exact manifest339209d6a333c61ea3549223f369cc17328cec36a17273a14985a7f81af4c878, as capped-service packet6. Production/native source is unchanged. The host runtime revision3 now requires the new positive distinct owner/helper PID receipt; all other method/environment/cleanup gates remain unchanged. Its parser formerly expected bytes immediately after owner PID and would reject the added helper identity, so this bounded receipt update is required. Runtime3 source passed Python AST and shell syntax checks. Actual build and runtime still pending.

### 2026-10-11 capped-service actual recovery result

The final diagnostic passed seven natural methods plus one intentional main-process crash at `.scratch/P-048-capped-recovery-cell-j3hndhbn`. This includes attributable separate native dump helper evidence, EMFILE/fatal owner recovery, client death with the private service retained, a real cold reboot preserving retained bytes, and refusal of uncapped/unguarded storage. Both owned emulator boots retired naturally. Normal debug/instrumentation/unsigned-release assembly, lint and diagnostic/native exclusion passed at `.scratch/P-048-service-recovery-restore-9Q3HbR9F`; all 60 focused JVM methods ran fresh in the diagnostic build. Fresh Astra/high independent review is pending in `.scratch/P-048-capped-service-review-1`. Evidence is limited to API36/x86_64/4KiB; this does not complete library UI, scanning, transfer publication or compatibility. Earlier failures above remain part of the record.

Fresh Astra/high independent review returned **APPROVE** for this bounded component, with no blockers: `.scratch/P-048-capped-service-review-1/report.md` (SHA256 dd94511a6168d1953d3542a7df94458d1009c329eb454a3c02b8af263d9c5574). The optional old build-pointer clarification is resolved in `root-final-evidence-index.json`, preserving the frozen runtime receipt. Full P-048 remains incomplete.


### 2026-10-11: selected-source structural extraction accepted

Status remains **in-progress**. Fresh independent Astra/high review approved the
uncalled structural quarantine extractor after one verified image-identity defect
was corrected. The selected path now refuses unsupported per-part Content-Base
before registering any saved image identity; ordinary B-4 import/index acceptance
is preserved. The reviewer counterexample was independently reproduced before the
fix and correctly refused afterward. Four added regressions bring the exact suite
to 54 natural JVM methods, with successful debug assembly, lint with zero errors
and no memory/PID-limit events. Prior failed runs and the first REWORK are retained.
Corrected full diff SHA256:
`f03b99fa9c1595ef3fa60aaf4e5b17f7f7e9353e2573088bf3b4661984458e5e`;
review report SHA256:
`7bf2d409da1fbfaa58d534671c57155efe72c13316d840603d2941bc901bb96e`.

This accepts only inert structural parsing and defensive result copies. Sources
remain staged pending exact integration and ordinary checks. Device extraction,
owned-generation/quota/deadline/retirement composition, static raster validation
and derivation, approved mandatory exact-byte scanning, selection/final-preview
UI, Keep/Delete library and Send/publication remain open. ClamAV/LibreAV remain
deferred by user instruction; no dependent user-content action is enabled or
approved by this parser result. No specification change is made here.

### 2026-10-11 structural extractor locally integrated

Exact independently approved source7 `SelectedPostSource`, its27 JVM regressions and the explicit selected-source `ArchiveDocument` path now reside in ordinary app sources. Root guarded integration preserved the existing ordinary parser baseline and copied no diagnostic/generated files. Actual ordinary integration validation38446/run-hgtH920k passed148 focused JVM tests, including all27 selected-source and27 ordinary ArchiveDocument cases, debug/test/unsigned-release assembly and debug lint0errors/263warnings. Actual ordinary and unsigned-release APKs exclude diagnostic declarations; all resource events0. `.scratch/P-046-reviewed-components-local-integration-1/run-hgtH920k/root-validation.json` is authoritative. The extractor remains uncalled: no capture/decoder/scan/preview/library/Send flow is enabled. Mandatory scanner and downstream ownership/raster/UI/delivery gates remain open.

### 2026-10-12: independent reviewed-storage integration selected

Status remains **in-progress**. The exact five storage sources and two regression files have scoped fresh Astra/high approvals, including 129 natural JVM cases and a separate API36 Service observation. Root retires the completed Settings whole-worktree validation context to integrate these disjoint reviewed files while modern Settings checks await resources; the immutable Settings evidence remains preserved and its future execution requires a fresh context. No Settings source is accepted or applied. Guard current file hashes/absences, preserve staging and SPEC, apply only the selected bytes, and obtain current ordinary 129-method/build/lint evidence before recording integration. Unsupported worker/reader/native retirement, pixels, mandatory scanning, preview/Keep/Send/library gates remain closed. Detailed local source/ownership/check plan is retained in ignored evidence.

### 2026-10-12: reviewed storage prerequisites integrated and ordinarily verified

Applied only the exact five reviewed storage sources and two regression sources; Git staging and SPEC are preserved. Current ordinary validation ran 129 natural methods (Ledger 20, Store 20, Recovery 20, Reader 28, Worker 41), all passing with no skips; debug/test/unsigned-release assemblies and affected lint passed (263 warnings, zero errors). Compiler source inventories matched before/after, and all seven after-hashes match their scoped approved sources. The bounded compiler-only run recorded zero memory/PID/socket pressure events; raw peak was 3,059,286,016 bytes. Architecture now describes version 4, conservative migration, copied Reader receipts, worker pins and proof-gated completion. Scoped Astra/high approvals remain attached to their exact sources; this current integration check adds no new Android worker/reader/decoder or publication proof. Status remains **in-progress**: authenticated worker/descriptor/deadline retirement, pixels, mandatory scanning, preview, Keep/Delete library UI and Send remain open. Settings was not applied; its future modern validation needs the new live context.

### 2026-10-12: Android sealed Reader composition before-code plan

Implementation preparation only; root selection/execution is pending. The reviewed
Reader's causal gap is actual Android descriptor composition, not an observed model
defect. Reuse the existing recovery fixture's single owner thread and add four
independently selected synthetic methods: real bounded copied reads/full digest/
POSIX EOF/physical close (including empty source), held cancellation, same-length
actual byte mutation causing digest refusal, and named identity divergence while
the original descriptor remains held. Preserve historical v3 diagnostic predicates;
new observations target current v4, with no ordinary Service command or main/native
source changes. A byte receipt grants no scanner, worker, pixel or publication
authority.

The selected preparation compares ordinary IPC expansion, reflected/injected
adapter faults, descriptor-number manipulation and direct diagnostic owner-thread
composition; it recommends only the last. Each generated copy is reserved before
creation and remains charged through actual descriptor/actor retirement and
physical cleanup. Integrity failures retain blocked accounting and deny replacement;
cancellation retains its charge until actual close/removal, without claiming a
global storage block. Failure methods require separately owned fresh data contexts
and root-observed owner/package retirement. Actual Android read-I/O and uncertain
physical failed-close fault measurement remain explicit gaps; injected Java errors
or pre-closing a descriptor would not establish that physical boundary.

Ordered source/test/risk analysis is retained in
`.scratch/P-048-android-sealed-reader-preparation-1/report.md`. If the reserved
generated-sibling pathname divergence cannot be composed without an uncharged copy
or production seam, report that contradiction and use a separately selected real
length-change diagnostic instead. Root owns current compiler mapping, exact four
natural methods on API36/x86_64/4KiB, assembly/lint, ordinary restoration/exclusion,
resource cleanup and the subsequent fresh Astra/high review. No heavy validation
or implementation occurred during preparation. Scanner deferral and all dependent
product gates remain unchanged.

### 2026-10-12: synthetic isolated-worker gate accepted; Reader check pending

The six selected synthetic identity/target-death methods passed naturally on
API36/x86_64/4KiB at
`.scratch/P-048-pixel-small-guest-runtime-successor-1/run-lfc4lNCH`.
The exact public framework process-role predicate retains raw cmdline as a
separate observation; callback kernel identity, original Binder death and fresh
kernel absence remain required. Natural guest/package cleanup, ordinary artifact
restoration and all recorded resource counters passed. Fresh independent
Astra/high review returned **APPROVE** with no scoped blockers:
`.scratch/P-048-worker-identity-current-review-input-2/report.md`, SHA256
`2cf5ffd00c5f7923d8b6f11245ea7382fa24057aed0b75fce99c7fe39d92f8c6`.
This accepts only the diagnostic on that cell, not production worker authority,
descriptor/helper retirement, native decoding, scanning or publication.

The four-case Android sealed-Reader candidate compiled and assembled, but lint
refused three API27-only O_CLOEXEC helper calls. The original failed evidence and
successful ordinary restoration are retained at
`.scratch/P-048-android-sealed-reader-preparation-1/run-CjgmXJSg`.
The successor adds exactly three explicit SDK guards, with no suppression or
numeric fallback. Its compiler and actual Reader runtime checks remain pending;
no Android Reader acceptance is claimed. Full P-048 remains **in-progress**.

The corrected actual build at `run-fEbpC2sv` subsequently passed candidate
assembly, artifact admission, lint and ordinary restoration/source/resource checks.
The first device attempt stopped before boot on insufficient host disk space;
zero methods ran there. After preserving and consolidating duplicate artifacts,
the distinct actual run `.scratch/P-048-reader-cell-a268obv0` passed all four
natural methods in separate fresh owned-data contexts. Actual descriptor/actor
checks cover successful close, held cancellation, same-length byte mutation and
named-inode divergence; all charges/refusals matched. Natural package/guest
cleanup passed, with zero memory/PID/socket events and peak 4703301632 bytes.
Fresh independent Astra/high review is now in progress at
`.scratch/P-048-android-sealed-reader-current-review-1`.
Physical read-I/O and uncertain failed-close faults, external-worker/helper
retirement, native pixels, scanning and product publication remain unmeasured.

Fresh Astra/high review subsequently returned **APPROVE** for those exact four
API36/x86_64/4KiB Reader cases, with no blocking findings or missing scoped checks.
Report SHA256:
`4ab30f804a307e4167df0b2996a206f9421decd4a6ee62366758120d45140259`.
The reviewer independently verified the full two-file diff, real adapter/descriptor
reachability, raw natural results, source/artifact identities, cleanup/resources
and diagnostic exclusion in preserved ordinary APKs. This approval does not extend
to the explicitly unmeasured cases or full product acceptance.

The exact two reviewed diagnostic sources are now locally integrated. Before
copying, the untracked fixture baseline was preserved; staging and SPEC stayed
unchanged. Opt-in main104 and device92 source memberships/content exactly match
the already compiled and tested candidate, while ordinary main/native/resources
remain unchanged. The existing recovery init is explicit opt-in; each of the four
Reader methods requires a separate fresh installed-data context, not an unordered
shared-data suite. The completed scratch-only execution authority is retired
after integration; future runs require a current integrated mapping. This accepts
the diagnostic source integration and retains the recorded scope limitations.

### 2026-10-14: staged image-buffer and recovery checks

The staged native-preview backend now uses fixed input/output and row buffers
and retained Parcel objects, with bounded logical counts and padding. Its exact
Java closure compiles against the real SDK with JDK25. Five arena regressions and
fourteen pixel ownership, typed-journal and recovery regressions pass. The separate
strict codec/borrowed-image selection has eighteen passing JVM regressions. These
results cover Java helpers and modeled ownership; they do not verify actual Parcel,
Bitmap/native decoding, process/helper retirement or user-content preview. Android
assembly/lint and six public-Parcel plus coupled backend device cases remain pending.
Scanner and platform gates stay closed; preview/library publication remains unfinished.


### 2026-10-15: current saved-image preview Android preparation

Before-code plan: the authoritative full-model result
`.scratch/P-048-full-model-host-preparation-2/run-t_0vp67x/result.json`
passes all238 natural methods. Do not rerun that completed host gate. Compiler
preparation5 already selects the corrected saved-image Java closure and preserves
all original tests. Its protected context has drifted in the P046/P051 tickets,
the I2P vendor/version configuration, and seven newly added opt-in NTCP files;
the preview source/reference bytes have not drifted. This is stale execution
context, not evidence of a new preview implementation defect.

Choose a bounded metadata reconciliation and thin reference adapter over copying
sources, rebuilding a project/cache, or mutating production files. Preserve the
original compiler map, all source and test selections, candidate/diagnostic/ordinary
phase tasks, resource limits, common lock and unconditional ordinary restoration.
Only record explicitly enumerated source/dependency context changes; unknown further
drift must refuse. Progress tickets are snapshotted at root dispatch and preserved
before/after execution, rather than repeatedly frozen into preparation. SPEC and
architecture remain exact protected inputs. Pin the actual full238 receipt and
enumerate the existing six public
Parcel and eleven backend diagnostic methods without rewriting their bodies.

Ordered work: record current baseline differences; add a small read-only pin/source
check and reference adapter in a new ignored preparation packet; check exact
membership, unchanged model/device method identities, result/source correspondence
and Python syntax; provide root the existing guarded recipe and exact next gates.
Do not run Gradle, native builds, guests or downloads, or copy source/cache/APK data.
Preserve saved build9 ordinary outputs for the active viewer/controller checks.
The risk is treating a refreshed mapping or successful host result as Android,
Parcel, Bitmap, retirement or publication proof; none is established here. Root
must retire the conflicting output context before selecting assembly/lint and
subsequent actual device checks, then obtain the required independent review.
No received-content JNI work is selected. Scanner stays deferred; native source/
final-scan, platform/helper retirement, preview publication, Keep and Send remain
closed. No product-spec amendment or production-source change is made.


The current preparation is saved at
`.scratch/P-048-preview-current-android-preparation-1/handoff.md`.
Its read-only source check passes: all793 inherited references, all238 model method
identities and the six public-Parcel/eleven backend device methods are preserved.
The two changed configuration pins exactly match saved build9; eight vendor
JAR/POM identities and seven opt-in NTCP files are referenced without copying.
Progress tickets bind at dispatch, while source/dependency/SPEC identities stay
exact. No Android/native build or device run occurred; the new init shim remains
unexecuted. Root must finish the saved build9 consumers before replacing outputs.
Assembly/lint, actual Parcel/backend observations, production admission and fresh
independent review remain open; scanner and publication/Keep/Send remain closed.


### 2026-10-15: runnable preview compiler entry before-edit plan

The existing current source mapping is complete, but still requires root to bind
a historical NNP wrapper by hand. That is the remaining dispatch gap; do not repeat
the passing238 host suite or change preview implementation. Select a finite shell
entry using the existing compiler recipe's resource admission, lock, offline one-
worker flags, eight-minute phase clocks and unconditional ordinary restoration.
Use the exact compiler5 phase tasks and current init shim. The three selected
phases plus restoration fallback and bounded inspections require a45-minute
outer ceiling instead of the historical two-phase20-minute ceiling; hard memory,
PID and per-phase limits remain unchanged.

Add only the entry, its bounded in-place artifact inspector and an exact execution
freeze in the same ignored packet. Reuse the existing inert DEX parser and bounded
artifact command helper. Inspect actual compiler before/after rows, class69,
natural selected Gradle XML, lint source-provider roots/errors, decoded/merged
manifests, signing, DEX exclusion, actual native build models/dependencies and
JNI exports from the existing emitted stripped libraries. Never copy sources,
classes, caches, APKs or native binaries. Record text/JSON/XML receipts before
clean; candidate APKs are deliberately lost on subsequent clean/restoration,
so no device artifact availability or runtime PASS is inferred.

Progress tickets snapshot at dispatch and must remain unchanged through the run.
Unknown source/dependency/SPEC drift still refuses. Check source pins, Python AST,
shell syntax, exact selected argv, preserved guards and failure/restoration paths
without executing a JDK, Gradle, native tools or guest. Root reviews and serializes
actual dispatch after other build9 consumers and the selected parent-loss work.
A build failure, failed inspection or failed selected restoration remains a failure
even when fallback restores usable ordinary outputs. No production/source/native/
manifest change, received-content JNI work, scanner revival or publication gate
is selected.


The concrete root-only entry is now
`.scratch/P-048-preview-current-android-preparation-1/compile.sh`, with exact
command/freeze in its handoff. Its `--check` path, source-pin/argv/control checks,
Python AST and shell syntax pass. The45-minute outer-ceiling delta is recorded
prominently; existing memory/PID/lock/offline/one-worker/eight-minute phase bounds
are retained. The inspector uses actual in-place compiler/classes/lint/APK/native
outputs and reuses the existing DEX/parser command helpers. It records debug lint
and release vital lint as the real inherited task behavior, not invented full
release lint. Ordinary restoration runs once; fallback occurs only if its build
fails, and never upgrades the failed selected result. No source/native/manifest
bytes, binaries or JDK/Gradle/native/guest execution were introduced. Actual
assembly/inspection, Parcel/backend runtime and independent review remain pending.


### 2026-10-15: compiler init loading correction before dispatch

Root reported actual NTCP run43410/run-JtAcd63W failed before tests because task
actions registered through a dynamically evaluated GroovyShell init body have an
unknown classloader. The preview shim uses the same mechanism; source-only checks
cannot establish its Gradle admission. Stop that approach before preview dispatch.
Select one small normal Gradle init file materialized from the exact compiler5
adapter using context-checked substitutions. Preserve its actual source selection,
phase/task/Java/source receipt checks and current mapping reconciliation, moving
only the latter into the statically loaded script. Retain the previous small shim,
mapping and execution freeze as preparation history; record the complete init diff
and before/after pins. Root explicitly permits this small script materialization;
no source trees, native/manifest files, caches or binaries are copied.

Use normal `--init-script` loading only. Verify transformation inversion back to
the frozen compiler5 body, preserved exact phase task lists/actions, absence of
GroovyShell/evaluate dispatch, current mapping and script pins, Python AST and shell
syntax. No Gradle/JDK/native/guest execution is selected in preparation. Unknown
further actual Gradle failures remain failures for root to inspect; no success is
inferred from this correction. The passing host238 is retained without rerun.


The corrected normally loaded init now has a complete reversible three-substitution
transition to compiler5, preserved prior shim evidence, and refreshed exact mapping/
execution pins. The concrete entry's `--check`, inverse-source verification, exact
phase argv, Python AST and shell syntax pass; no JDK/build/native/guest ran.
Current execution freeze is
`9e640ae4b127e3bc5fd41405540922e90277a1d75b6a710dbc961952619bda62`.
The entry records the ordinary APK/output metadata present at actual dispatch;
it does not require historical build9 artifact equality. Runtime verification and
actual Gradle admission remain pending. Root owns serialized dispatch after the
current restoration/parent-loss work, with the full command in the packet handoff.


### 2026-10-15: retain intended preview device inputs before-edit plan

Root supersedes the earlier blanket APK-copy restriction for exactly four planned
runtime inputs: the debug target/Test pair from the successful candidate phase
for six public-Parcel methods and the corresponding diagnostic pair for eleven
backend methods. Discarding these immediately after inspection would force a
second expensive build solely to recreate the same intended device inputs.

Select a narrow retention delta after all existing phase inspections pass. Save
only those two pairs once per fresh run, using exclusive creation and exact
source-before/saved/source-after hash+size equality. Record phase, current mapping/
execution and actual compiler collection identities, artifact identities and exact
intended method lists. The terminal receipt reports actual total retained bytes,
including incomplete retained files if a copy fails; failure never grants runtime
artifact authority. Ordinary debug/test/release outputs remain inspected in place;
no ordinary/release APK, class tree, source tree or cache is copied. Preserve the
current small inspector/freeze/handoff as prior preparation evidence, all existing
checks, phase clocks, resource guards and unconditional ordinary restoration.

Validate the finite diff, exact four-file path/pair selection, exclusive creation,
source identities, reporting and Python/shell syntax without any build, Java,
native tool or guest. Runtime execution and its source/installed-artifact admission
remain separate root-owned gates. No source/native code or publication behavior
changes are selected.


The retention-only successor passes read-only pin/argv, Python AST, shell syntax
and finite diff controls. The shell executable body, resource/restoration paths
and native inspection function are unchanged. Successful phase receipts now
include the exact two intended debug APK inputs and their source/method identities;
terminal output records actual total retained bytes even if a copy is incomplete.
The previous no-retention recipe is preserved. New execution freeze:
`606f227c3e0b2420951e3bd2a081e5abbdd2b28ae0b78279d093b2b6d3478a7f`.
No APK was copied in preparation, and no JDK/build/native/guest ran. Ordinary and
release outputs remain in place; source, native and manifest bytes are unchanged.


### 2026-10-15: actual compiler failure — bounded PID and release-lint correction

Cause: run-H7OmpduZ failed compiling the selected unit test at ProcessHandle,
which the standalone Java25 host platform exposes but AGP Android platform does
not. No candidate238 test ran. Ordinary assembly succeeded; its inspection failed
because lintVitalReportRelease/lintVitalRelease were SKIPPED with :lint, leaving
no vital return-value/report. No diagnostic build or runtime APK retention occurred.

Options: changing Java/platform settings, reflection, fabricated PID or excluding
the test would either change scope or weaken evidence. Select a test-only kernel
/proc/self canonical basename (Long.parseLong, assert positive), retaining every
other assertion and all238 methods. Select explicit :app:lintRelease plus full
release XML/source-model inspection, not acceptance of skipped vital lint.

Ordered change: preserve prior small recipe and failed result; keep the original
test frozen and add exactly one corrected test source in this same preparation;
select it through a canonical-file exclusion plus one small source root and exact
compiler-row replacement; keep all other source/dependency/native pins. Add the
release task to candidate/ordinary and failure-only fallback. Inspect actual fresh
debug/release reports and their matching source models. Record reversible source
and recipe deltas. No production/native/manifest/spec edits or new framework.

Risk and validation: the test remains Linux-proc-dependent as before; canonical
lookup executes inside the JVM, not a child process or the observer parser. Source
checks must prove only the exact PID setup changed, original source and historical
host238 result stayed frozen, all238 names remained, and init/Python task/source
bindings agree. Python imports/AST, shell syntax and negative delta controls first;
root then runs the existing bounded actual Android compiler sequence. No standalone
host238 rerun or guest here. Historical host238 does not attest the corrected body;
its actual candidate Gradle238 gate remains mandatory. All resource/restoration,
four intended APK retention and closed publication/Keep/Send boundaries remain.

Correction preparation result: existing preparation updated in place with one
small corrected test overlay; original test/run and prior small recipe frozen.
Source-only check passes, including Python entry imports, shell syntax, exact
candidate/diagnostic unit compiler-row substitution, unchanged238 method identities,
793 original refs, inverse one-line source delta and rejected corrected-source
drift. Candidate/ordinary/fallback explicitly add lintRelease; inspector now
requires actual full release XML/source model with zero errors. No build, host-suite
rerun, guest or production/native/spec edit. Current runnable freeze SHA:
`abebb9e091bfdf7631adf5c28295198999464d4b72cb54c2670081616006dd5d`. Actual AGP overlay inclusion, corrected238 and full release
lint remain unverified until root runs the existing bounded compiler entry.


### 2026-10-15: actual candidate lint — scoped API29 preload declaration

Actual corrected run-dLvnAE8R passed all238 methods across11 suites with zero
failures/skips, then candidate lint found one NewApi error: OwnedRasterBirth
implements API29 ZygotePreload while the application minimum remains26. Ordinary
restoration and full debug/release lint inspection passed; no device APK retained.

Reachability: the manifest preload hook is the app-zygote framework entry. App's
external `Build.VERSION.SDK_INT >=29 && OwnedRasterBirth.isRasterProcess(this)`
short-circuit protects the class reference below29; the guard inside Birth alone
would not protect loading its unavailable interface. AndroidOwnedContentFiles
requires accepted platform before Worker construction; Worker repeats admission
before bind. Ordinary platform always refuses; the diagnostic gate admits only
actual SDK36/x86_64/4KiB. Worker retirement touches Birth only after retirement
authority, which both current platforms refuse. Other Service/native/diagnostic
calls follow admitted raster spawn/Application initialization. No API26 runtime
proof follows from this static reachability analysis.

Selected correction (root accepted): exactly class-scoped TargetApi(29) and a
short boundary comment, retaining the complete Birth body and all runtime guards.
RequiresApi would impose additional caller annotations/guards throughout existing
custom-admitted paths; neither minSdk change nor broad NewApi suppression is
selected. TargetApi records this guarded framework implementation's API context,
not permission to invoke the class on an unsupported platform.

Plan: preserve original source, failed results and prior small recipe; one small
annotation-only overlay, with exactly the candidate/diagnostic Birth reference
links explicitly rebound so actual compiler and lint share the same source root.
Keep the remaining791 refs unchanged and exact compiler source identities. Check
inverse delta, Python imports/shell syntax, link/source/task bindings and drift
refusal; root runs actual unchanged phase tasks including Gradle238/full lint.
No standalone host rerun, caller/gate/native/spec change, build or guest here.

API29 correction prepared in the existing packet. Source-only final check passed:
Python imports/AST and shell syntax, exact one annotation/comment inverse, all238
method identities,793 reference members with791 unchanged+2 explicit Birth link
replacements, correct actual compiler expectations and rejected original/overlay
source drift. Original source/run receipts preserved. Freeze SHA
`2f8eff58e7333f6c576062228c9d60f877aa4f5a86d101788b19b71c6b2f062f`; root command remains existing compile.sh with this SHA and
--compile. Actual lint/assembly and device gates remain pending; no API26 runtime
proof or publication/Keep/Send capability claimed.


### 2026-10-16: parallel selected-post delivery — existing-code adoption boundary

Scope: source selection, exact native final preview and local Keep/Delete only.
Git state was inspected before work; existing tracked, untracked and staged work
was preserved. No SPEC, production Java/XML, model, manifest, build, strings or
shared viewer edits were made in this branch.

**Domain and cause.** Ordinary `SelectedPostSource` already structurally extracts
ordered saved text and embedded-part identities from immutable quarantine bytes;
`SelectedPostCodec` already validates the final envelope. The current candidate
closure also contains native raster/complete-final-pixel ownership code. These
are deliberately not UI-publication or scan authority. `OwnedContentStore.Reader`
provides complete immutable length/digest/close receipts; `RetainedAccounting`
is only journal/quota transfer, not a user's Keep or library item. No existing
selected-post selection/preview/library Activity or layout was found in the
candidate authority or scratch source inventory. Thus this is not an adoption of
a hidden completed UI. The scanner gate is upstream of the first candidate, not
merely the image renderer: B-10 requires exact original admission before text or
media publication. P-047 explicitly defers both ClamAV and LibreAV and supplies
no accepted policy or production receipt issuer. Separately, staged
`OwnedRasterPlatform.requireAcceptedCell` and `OwnedRasterAdmission.source` /
`finalPng` unconditionally refuse. The backend11 failure precedes raster creation;
its recorded reassessment forbids unchanged retry or handler bypass.

**Alternatives and choice.** Reuse the byte/extraction/raster/store components
when their admission is implemented and accepted. A text-only editor still
requires the original scan, so it cannot produce the next authorized user action.
Displaying a disabled new screen supplies no selection/preview/library capability.
Inventing a caller-asserted scan flag or promoting retention accounting to Keep
would violate the accepted contract. Selected disposition: stop this dependent
branch at the exact prerequisites; add no compensating framework or dummy UI.
This is an implementation blocker, not a requested reduction of the product.

**Risks to preserve.** Original/decoded/final scan coverage, generation and freshness
must remain distinct; a framing receipt never grants pixel or scan authority.
A later selection owner must retain exact bytes/decision through rotation without
re-import/scan/derivation/send replay, invalidate every prior decision after edit,
and fence publication on cancellation/deletion/process loss. Keep needs atomic
one-decision publication; Delete hides immediately but retains charges until actual
reader/worker/helper retirement. Ordinary B-4 display and Links must not gain a
new mandatory scan gate incidentally.

**Ordered resume and meaningful tests.** (1) User selects resumption of the
mandatory scanner work and its concrete coverage/engine/options/definitions /
policy-generation/freshness and resource policy. No spec reduction is proposed.
(2) Implement/review that exact-byte issuer, original and decoded coverage, owned
scratch and scanner retirement; test unavailable/stale/detection/error/cancel and
wrong-byte receipts before any candidate can appear. (3) Resolve the existing
handler/runtime-chain source-contract gap, then obtain actual accepted raster
platform/retirement evidence without reusing backend11 as a pass. (4) Build the
native selection/editor, final immutable-byte review and Keep/Delete callers on
those actual capabilities. Test nothing preselected, range/edit/reorder/remove,
all inert metadata/records/full images, edit invalidation, rotation, process loss,
repeated Keep, quota/write/close failures and Delete while readers are active.
Root serializes Android build/lint/device checks and fresh Astra/high review.
The first step is currently deferred; no production code was added for steps 2–4.

Focused verification here was read-only source/candidate-closure inspection and
checking this report's local evidence paths. Historical candidate238 and Parcel6
are reused only as scoped prior evidence; neither is a preview/Keep/Delete pass.
No build, emulator, downloads, public network or backend rerun occurred.
Full exact evidence and disposition: `.scratch/parallel-selected-post-delivery-1/report.md`.


### Full workflow review round 1 — 2026-10-18: REWORK

Independent fresh-context Astra (`gpt-6-astra`, high), run
`/root/p048_workflow_review_round1`, reviewed the exact93-file diff SHA256
`5bf32e68c624843870d96da325448e8b2ae8ee51d84855e105c55bcb3fea81e3`.
Actual verdict: **REWORK**, with two findings; no integration occurred.

P1: required storage-owner-only death with an original surviving raster was not
covered by child-crash/deadline or text-only main-loss evidence. Extend only the
existing excluded recovery fixture with an exact stopped-original-child keeper
binding: actual storage ESRCH plus child survival, fresh-owner refusal with
byte-identical charged journal, then real main/child death before reconciliation,
exact kept preservation, stale Keep refusal and fresh derivation. Main's UI
receipts cannot be retired while main remains alive. No new diagnostic framework
or production hook. The first added test compilation failed on an unnecessary
checked ErrnoException catch around Os.sysconf; corrected before any guest run.

P2: source inspection and native JPEG completeness validate encoded SOF dimensions,
but ImageDecoder applies EXIF orientation. A non-square quarter-turn JPEG is offered
as supported and then refused by the displayed-dimension check. Removing that
check or forcing unrotated target size would permit wrong dimensions or distorted
pixels; stripping EXIF before decoding would lose intended orientation. Select
separate encoded and display dimensions in the existing structural result, with
a bounded TIFF IFD0 orientation read for JPEG EXIF. Preserve original bytes/digest,
validate native entropy against encoded dimensions, and let ImageDecoder produce
the intended display orientation under unchanged pixel/byte limits. Malformed,
duplicate or ambiguous EXIF orientation must refuse before candidate admission.
Other metadata is not copied to canonical output. PNG behavior stays unchanged.

Order: finish the separate owner-loss fixture; add pure structure/draft regressions
for both endian orders, all8 orientations and malformed/duplicate offsets; correct
the existing worker dimension boundary; add asymmetric baseline/progressive6/8
actual source-selection/derivation/full-pixel/Keep/reopen checks. Retain incomplete
JPEG and corrupt PNG refusals. Run relevant JVM/build/lint/device checks and clean
ordinary artifacts after excluded recovery. Make a brief correction check, freeze
round2 diff and request a new independent fresh-context Astra/high review. This is
one substantive REWORK round; no acceptance or SPEC change is selected.


### Round1 corrections verified — 2026-10-18

The existing excluded recovery family's paired owner-loss method passed on actual
API36/x86_64/4KiB: original storagePID2491 ESRCH, registered stopped rasterPID2592
still occupied with its original Binder alive, fresh binding refused, and the
whole durable journal (35,247,083 charged bytes) unchanged. Actual original main
PID2121 death released the diagnostic keeper and UI receipts. The fresh observer
required all three original PIDs absent, retained exact kept identity, rejected the
stale Keep decision, completed a fresh valid derivative and restored baseline.
This is controlled diagnostic survival, not a claim about natural Android binding
retirement or the production package. Only test fixture/driver changed; the later
JPEG-only encoded-dimension line is outside the exercised PNG branch.

The correction's clean ordinary build, lint and1105 JVM tests passed, including
all8 orientation/both-endian and malformed/ambiguous IFD0 cases. Focused real
Android EXIF6/8 baseline/progressive UI passed, followed by all11 native UI methods
(including maximum4Mpx) and all4 backend methods (strict incomplete-JPEG/corrupt
PNG refusal, full final pixels, Keep/Delete and I2P preservation). All actual
statuses passed without failed/skipped outcomes; emulator stopped, OOM/kill0.
Source and output bounds/reservations are unchanged; EXIF is absent from canonical
final PNG. Existing owner/child/backup/compatibility evidence is reused only for its
unchanged reachable paths, not claimed as newly executed after the JPEG correction.

Brief implementer correction check traced encoded SOF versus display dimensions
through selection, caller budgets, worker structure/native validation, ImageDecoder
and final canonical framing; rechecked malformed metadata refusal and unchanged
pixel limits. The review submission includes round1 actual findings, complete
round2 diff and SHA manifest plus a separate delta from the original reviewed tree.
No second pre-review agent, SPEC amendment or integration has occurred.

Round2 ordinary debug/test/unsigned-release builds and actual APK DEX/manifest/
all4-ABI native inspections passed. No recovery fixture/control/witness appears
in production APKs, the ordinary test APK excludes the recovery/compatibility
classes, JPEG native symbols stay hidden, source tar is absent and license is
present. Private components and backup Agent/fullBackupOnly remain exact.


### Full workflow review round2 and local integration — 2026-10-18

Independent fresh-context Astra (`gpt-6-astra`, high), run
`/root/p048_workflow_review_round2`, returned **APPROVE** for full97-file diff SHA256
`c3234152fd7da8a4e211fcc88549e04827f0b9007f5792d2c3ad09eaa8ffa5c9`
from base `2cc34cf5a99991a2521acaecd8cb775dbfaa2387`. It verified all97 file
hashes/sizes/modes and the delta/SPEC hashes again at completion. Actual verdict:
no new blocking defect or missing required validation, both round1 P1/P2 resolved.
See the portable report/manifest for the actual evidence, scope and optional stale
comment maintenance follow-up. No executable change follows approval.

Integrate as one focused local-main squash using explicit reviewed files and
closeout metadata, guarded original refs/indexes and saved main preimages. Preserve
all unrelated working edits, the P-047 deferred branch and the separate clean
P-051 worktree; retain main's pre-existing unrelated documentation overlays.
The committed board is regenerated from committed tickets, with P-048 done and
P-047 deferred. Main's working board additionally retains its uncommitted P-053
context. No push, signed release, user-data clearing or APK distribution is selected.
The resulting commit is identified by Git history and the completion response.
