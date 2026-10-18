# P-048 private-library workflow acceptance

Status: completed locally. Fresh independent Astra/high round2 returned
**APPROVE** after both round1 findings were resolved; no required checks remain
missing for this scope. The reviewed workflow is integrated as the single focused
local-main P-048 squash. No push or distribution is selected. See
[the actual review record](P-048-library-review/report.md).

## Delivered surface and contract

Main's Library entry opens a non-exported, localized native screen. The system
picker copies one explicitly selected immutable saved HTML/MHT snapshot into owned
storage. No live page, platform application, account or missing-media fetch occurs.
Native selection starts empty; users select/edit text ranges, select saved static
PNG/JPEG images, reorder/remove records, and review complete final text, optional
metadata and freshly converted final pixels. Preview pagination and actual-size
scrolling preserve complete content. Edits invalidate prior decisions. Keep is an
atomic idempotent publication of the exact decision; Delete hides first and waits
for owned resource retirement before physical cleanup/refund.

Kept Selected posts and separately labeled Raw saved pages reopen through exact
verified reads. Raw pages retain original bytes under the fixed B-4 snapshot
policy. Native Links requires explicit route/destination confirmation, actual parent
renderer destruction and retirement before an ordinary child. Recovery never
replays provider import, publication or an online visit.

The user-approved optional scanner policy applies. The screen discloses **Not
scanned**. No engine, definitions, updater or successful fallback is installed.
`LocalContentScanProvider` is an unimplemented exact-byte extension contract; its
reports grant no publication or decoder capability. P-047 remains deferred.

## Ownership and failure coverage

Journal v8 introduces product publication and no-descendant provenance; v9 adds
foreign main-process UI holders. Previous capped formats retain their accepted
migration/recovery constraints. Generated payload paths live under no-backup
storage. Reservations cover pending, kept and deletion-pending bytes. No exported
bookmark/archive is migrated or deleted.

The storage parent, isolated raster child and content-receiving main process enforce
the native no-fork/non-thread-clone/clone3/exec boundary before payload admission.
Ordinary threads remain available. Byte-only bounded frames carry exact original
job/generation/boot/process/source/copy/output identities. Source readers close
before decode. Sanitization uses API28+ software ImageDecoder with explicit partial-image refusal,
fresh sRGB/ARGB pixels and a newly canonical PNG. Source reservation includes a
possible RGBA_F16 original before conversion. JPEG additionally uses pinned scalar
libjpeg-turbo3.1.4.1 complete entropy/scanline validation, refusing every warning;
native allocations are destroyed before platform conversion and its32 MiB phase
is precharged. No BitmapFactory fallback is used.
Both the child's native watchdog and the original trusted parent's absolute
60-second deadline request retirement without refund authority. Release requires
original unbind, original Binder death, kernel absence, owned arena release and a
positive original-client Binder buffer barrier.

Uncommitted decisions invalidate on process loss. A fresh Library launch reports
recovery; only explicit Refresh/new import acknowledges that notice. Native-copy
recovery requires actual original-main absence. Lost Raw-renderer receipts remain
charged and refuse replacement on the same boot; positive kernel-boot change is
required for reconciliation. This conservative refusal is visible, not automatic
success or a retry.

## Functional evidence

All fixtures contain synthetic content. Host memory minimum remains 6144 MiB;
checks use the resource-aware local runner with KVM and host Intel graphics.
Main current-Android device cell: API36, x86_64, 4096-byte pages, WebView133,
720×1600 at 280dpi. This is scoped emulator evidence, not all-device support.

Completed checks retained for their exact scope:

- Ten native UI methods exercised explicit empty selection, ranges/edit/order/remove,
  complete text/final pixels, four locales, rotation, Keep/Delete/fresh reopen,
  provider cancellation without replay, stale confirmation callbacks, a four-megapixel
  full image, original Raw bytes/saved embedded SVG pixels, HTTP virtual origin and
  Raw Links cancel/one-shot confirmation/local recovery. Later affected source is
  being rechecked before review.
- Seven fixed raster recovery methods passed: fatal and nonfatal native signals on
  original Binder, main and new threads after fresh pixel creation; and native
  decoder/main stalls at the original deadline. The initial cancellation assertion
  incorrectly demanded deadline latency and was corrected to verify actual original
  death before quota release. The corrected cancellation method passed.
- The trusted parent's deadline retired an actual SIGSTOP-frozen child. The check
  observed original death, restored baseline accounting and a later valid decode.
- Actual main SIGKILL followed by exported Main restart and a fresh native Library
  launch passed: visible recovery notice, exact kept-item preservation, empty draft,
  old decision refusal, unchanged provider-open count and explicit notice acknowledgment.
  The attached observer owns its fresh Activity through ActivityScenario and reflects
  private state through the actual runtime class loader.
- Whole-app Raw renderer loss passed separately: original main/storage absence,
  same-boot visible refusal with the exact renderer charge/actor retained, then an
  actual owned-emulator kernel reboot, positive different boot UUID, exact kept-item
  preservation and retired abandoned Raw actors. No provider read was replayed.
- API26 four-method verification passed: actual local full-backup serialization,
  old private restore draining/ordinary-file preservation, compiled legacy rules,
  and actual unreadable boot identity refusing visibly before native main confinement,
  storage creation or changed NNP/seccomp state. Initial fixture-only calls unavailable
  on26 were replaced by bounded compatible reads/length checks; product source did
  not change for that correction.
- Three API36 local-framework backup checks passed: actual full-backup serialization
  with an ordinary-file positive control and private/no-backup/WebView exclusions;
  private restore draining without replacement plus ordinary restore; compiled
  cloud/device-transfer rule exclusions. Hidden test-only BackupAgent attachment was
  refused, then replaced by public protected-context attachment in a test subclass.

The four-method ordinary backend batch passed with strict JPEG validation, including
baseline/progressive controls and malformed source/final PNG and truncated JPEG
refusals. Final ordinary UI verification passed all ten actual success statuses,
with no failure/skip statuses. The focused four-million-pixel discriminator also
passed. The unchanged64 MiB cap is met by retiring the borrowed main copy before
derivation and reserving the immutable decoder-input copy at its proven exact length;
the full output and decoder budgets stay intact. All1103 JVM methods passed,
including near-cap admission and all three durable-charge cleanup failure cuts. The validator adds997320 stored bytes (about0.95 MiB)
across the four ABI raster libraries in the observed universal debug APK; its pinned
source archive is not packaged. This is artifact inspection, not a benchmark.

Final rechecks passed: all nine fixed native recovery cases; all four API26 backup/
early-refusal cases on the final classpath; exact13-method compatibility under the
main boundary; four ordinary backend methods after diagnostic cleanup; and exact
native Tor DisableNetwork/control proof. Every batch had zero failures/errors/skips.
The Native Tor check establishes local native operation, not a public circuit.
A failed driver attempt, timeout, assembly or parser test is never counted as runtime
success. All owned guests stopped normally; no OOM/kill or guard bypass occurred.

The final ordinary debug/test/unsigned-release assembly passed after clean. Actual
APK DEX/manifest/native inspection found no recovery/scanner/other diagnostic classes,
fixed fault logs or witness method; ordinary test DEX excludes compatibility/recovery
source-set extras. All four ABIs contain the owned guards and strict JPEG JNI entry;
libjpeg symbols are hidden. The private Activity/isolated non-exported Service and
backup-agent/fullBackupOnly declarations match. The source archive is not packaged;
license notices are included. Release remains unsigned and was not distributed.

## Portable commands and preserved evidence

Use JDK25, platform37.1, NDK29 and the pinned local Go1.26.9 SDK as described in
AGENTS.md. Ordinary checks use:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lint
PURL_TEST_CLASS=crypto.crab.app.purl.model.OwnedLibraryDeviceTest scripts/test-local.sh --full
PURL_TEST_CLASS=crypto.crab.app.purl.ui.web.PrivateLibraryDeviceTest scripts/test-local.sh --full
scripts/test-local.sh --compatibility
scripts/test-local.sh --tor-compatibility
```

Compatibility additionally selects `purlOwnedUiBoundary=true` and exact actual
SDK/ABI/page facts. Default compatibility behavior is unchanged. Fixed crash,
stall, backup and actual-process-loss checks reuse the existing owned-recovery
family in a disposable non-production package; they are not normal APK features.
After opt-in sources, clean before ordinary assembly and inspect actual APK DEX,
manifest and native symbols for diagnostic exclusion.

Local ignored evidence is preserved under `.scratch/P-048-resume-20261017/`:
runner logs, actual JUnit results, APKs, fixed diagnostic source and source hashes.
Failed attempts are retained alongside successful corrections. Nothing is pushed.

## Limits

API26's actual boot-identity access refusal is an unsupported library capability
cell, not a successful sanitizer cell. Admission must refuse visibly before native
main confinement or storage authority; it must never fabricate identity. The complete-decoder capability additionally requires API28; main app
minimum SDK remains26. No installed TalkBack, every ABI/page size/WebView provider,
manufacturer transfer service, cloud-account upload or compromised-device protection
is claimed. Local framework serialization and compiled transfer rules establish
only the stated backup scope. The API36.1 new restore callback is compiled and
explicitly drains private restores; an actual36.1 runtime is not available.

I2P and native Tor checks preserve bounded adjacent behavior; they do not establish
new real-network readiness or complete DNS isolation. Send/Receive remains P-051's
separate unfinished work. Screen-capture protection's existing broader acceptance
limits remain separate.

## Round1 correction validation

The existing excluded recovery family now proves storage-owner-only loss with an
exact registered source-bearing stopped raster still alive, using a diagnostic
keeper binding to the same Service/Binder without another handshake/job/input.
Fresh product binding refuses with a byte-identical durable journal and35,247,083
charged bytes. The arm then actually kills original main; the fresh observer
requires original main/storage/child absence before reconciliation, preserves the
exact kept item, refuses stale Keep and completes fresh valid derivation. This
controlled API36/x86_64/4KiB disposable-package result does not establish natural
Android retirement on all devices. Original final PNG branch is unchanged by the
subsequent JPEG-only native-dimension correction.

The JPEG correction separates encoded SOF and display dimensions. Bounded IFD0
orientation inspection reads only inline SHORT values; ambiguous/malformed EXIF
refuses. Native complete-entropy validation uses encoded dimensions, while selection,
ImageDecoder and final canonical framing use oriented dimensions. Original bytes
and digest remain exact; no metadata is copied to final PNG. Both endian orders
and all8 orientations plus invalid offsets/counts/types/duplicates are JVM-tested.

Clean ordinary assembly/lint and1105 JVM tests pass. On API36/x86_64/4KiB,
`PrivateLibraryDeviceTest#asymmetricExifJpegsSelectDerivePreviewKeepAndReopenWithCorrectPixels`
passes all4 baseline/progressive EXIF6/8 cases through actual picker import, empty
selection, native Prepare/full128-pixel preview, Keep, fresh binding/reopen and Delete.
Every output pixel is compared against the intended rotation of the asymmetric
synthetic reference (small JPEG color tolerance). Full11-method native UI and
4-method backend batches also pass, including4Mpx and incomplete-JPEG/corrupt-PNG
refusals. There are no failed/skipped statuses. Resource high-watermark throttling
was observed; no OOM/kill occurred and the owned guest stopped.

Focused ordinary-package reproduction uses the unchanged local runner:

```sh
PURL_TEST_CLASS=crypto.crab.app.purl.ui.web.PrivateLibraryDeviceTest#asymmetricExifJpegsSelectDerivePreviewKeepAndReopenWithCorrectPixels scripts/test-local.sh --full
```

The owner-loss pair belongs to the existing excluded recovery family:
`OwnedRasterOwnerLossDeviceTest#armOriginalSurvivingRasterKillStorageOwnerRefuseReplacementThenLoseMain`
intentionally crashes instrumentation after its armed status; the subsequent
`freshOwnerRequiresOriginalRetirementPreservesOnlyKeptAndRejectsStaleDecision`
requires the original durable fixture and passes naturally. An arm crash without
its exact armed status and the observer success is a failure. Diagnostic source,
APKs, logs and identities remain frozen in ignored local evidence.

Round2 ordinary debug/test/unsigned-release builds and actual APK DEX/manifest/
all4-ABI native inspections passed. No recovery fixture/control/witness appears
in production APKs, the ordinary test APK excludes the recovery/compatibility
classes, JPEG native symbols stay hidden, source tar is absent and license is
present. Private components and backup Agent/fullBackupOnly remain exact.
