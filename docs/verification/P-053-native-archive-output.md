# P-053 native archive output ownership investigation

2026-10-18: **approved API30 minimum, ordinary15-case archive-transfer suite and
four-case public-Os native primitive trial PASS; production I2P archive integration
has one scoped real-I2P API30 roundtrip PASS; named-FIFO approach rejected**.
This fixed-input diagnostic uses the existing public `WebView.saveWebArchive`
API, ordinary Direct renderer/native lease and isolated androidTest source set.
It does not replace snapshot ownership or establish I2P capture/child behavior.

## Approved API30 floor and ordinary archive roundtrip

The user subsequently approved minimum Android11/API30. The temporary API26 pipe
JNI adapter/library is removed; current production ArchiveNativeCapture configures
its original anonymous-pipe descriptors with public Os.fcntlInt. Historical
JNI-backed trial results below do not prove this replacement.

The current ordinary capture-before-picker path passed one actual API30/x86_64/
4KiB/WebView83.0.4103.106 device case, `sealedCaptureSurvivesRotationAndExportsOnceWithoutRecapture`.
It captures natively before the picker, parses/seals the owned bytes, retains that
exact receipt through rotation, copies once to the selected provider, closes its
streams/readers and publishes the same original file as the private saved copy.
A stale second result opens no provider. Separate explicit offline reopening
retains the exact bytes and declared Web category with scripts off; actual
capture/page-request/picker counts remain1. This is a Direct/scripts-off case,
not I2P/Tor/adverse/all-provider/ABI/16KiB or complete-goal acceptance.

Evidence `.scratch/p053-api30/archive-roundtrip-3/evidence/checkpoint.json`, actual
run `.scratch/local-test-VLIGzGYY`; all1,485 pre-launch hashes unchanged, exact
APKs/source bundle/fresh one-method XML/cell/log/resource receipts preserved.
The ordinary APK SHA256 is `5f626c508f7e98a7d33f0b6ef78532da20334b5f2b501838026349f0ed45bb00`;
actual minSdk30 and retired JNI/diagnostic class/library exclusion were verified
in the preceding clean build. That build passed1,175 JVM methods/99 reports,
assembly of both debug APKs and lint (zero errors/318 warnings), in2m56s.

Two prior attempts stopped before instrumentation: attempt1's initial5second Java
input startup timeout and attempt2's unrecognized API30 wrapped-modern diagnostic
schema. Their failure evidence is retained. The corrected runner allows one
bounded45second input command, then still requires actual ANR-clear/visible focused
key-capable window and its exact responsive/drained channel; no replacement input
or relaxed resource/health admission is used. Health/parser/runner controls are
recorded in the P-053 ticket. The successful run exited0 and stopped its own
emulator normally; peak5,370,347,520 bytes, high-watermark throttling1,120 events,
zero max/OOM/OOM-kill events and minimum5,147MiB host available during execution.
Admission memory/KVM/no-device checks and5/6GiB/512MiB/CPU300% caps were unchanged.
GPUauto chose software itself; no forced software flag was supplied.

The corrected complete15-method ArchiveTransferDeviceTest class then passed on
the same actual API30/x86_64/4KiB/WebView83 cell, with zero failures/errors/skips.
It covers existing content/file imports, file/content exports, actual native
capture positives, controlled held-callback failure/destruction and late output,
lost sealed receipts, actual cancelled sealed picker and stale accepted-result
refusal, rotation, offline reopen, and a blocked destination retaining its
original reader until actual stream closure. Held callbacks are controlled
fixtures; these do not replace actual-native overflow/Stop evidence.

Evidence `.scratch/p053-api30/archive-transfer-class-2/evidence/checkpoint.json`,
actual `.scratch/local-test-RSllQmuw`; all1,481 pinned inputs unchanged. The main
APK remains the same SHA256 above; test APK SHA256 is
`3ffa1f17b03168920230183340558518c2a798e7dd621a6ad86f5565ae7702ef`.
Both APKs again report minSdk30, exclude diagnostic/retired pipe class definitions
and the retired native library, and pass ZIP16KiB alignment. Lint remains zero
errors/318 warnings. Peak5,370,638,336 bytes, high1,835/max0/OOM0, minimum5,185MiB
host available during execution; the runner stopped its own emulator normally.

The preceding14-method class run was an overall failure (13 passes). Its nested
import/export ActivityScenario fixture had already destroyed the exporter before
normal-finish cleanup called onActivity on it. Per-method original-instance
lifecycle records establish that cause. The corrected fixture finishes/closes the
export viewer before separately importing the saved provider bytes; every output,
private-copy, feedback/path, offline-byte and script assertion remains. No product
or shared cleanup-helper behavior changed to suppress that failure. A new actual
sealed-picker-cancellation case closes the prior stale-result-only coverage gap.
Original failure receipts and logs remain preserved under
`.scratch/p053-api30/archive-transfer-class-1`.

The smaller2GiB/two-vCPU API30 native-output run passed all four exact methods,
including unchanged5second Activity cleanup, with zero failures/errors/skips and
normal emulator shutdown. Actual native small capture retained939 bytes; overflow
retained4096 and observed4097 bytes, draining1176 residual bytes; cancellation
retained4096 and drained1173 residual bytes. Every original callback/collector/
descriptor and same-inode no-writer retirement proof passed. Pre-invocation
cancellation positively reused the old descriptor number, refused its late claim
and preserved replacement I/O. This is actual public-Os production-primitive proof
on API30/x86_64/4KiB/WebView83, not I2P/Tor or other-provider evidence.

Evidence `.scratch/p053-api30/native-ownership-2/evidence/checkpoint.json`, actual
`.scratch/local-test-c5SUswN5`; all1,483 pinned inputs unchanged. Main APK SHA256
matches the ordinary APK above; diagnostic test APK SHA256 is
`25d1ade36526a60b5a4678ac8e6641160878e4ba2c19c697d9caebb5ad5f5eca`.
Peak5,371,355,136 bytes, high3,420/max0/OOM0/OOM-kill0, minimum5,089MiB available.
The preceding larger-guest failure remains preserved in `native-ownership-1`;
it is not relabelled. The initial evidence reader incorrectly used direct child
testcase nodes on the actual testsuites XML root; the corrected reader validates
all descendant cases and exact names. No test/source/artifact changed for that fix.

The branch now admits shared capture for an I2P viewer only through the existing
current renderer/native lease/destination/exact I2P route checks, repeated at native
dispatch. Unready Save creates no job or picker. The ordinary opt-in real-I2P
composition subsequently passed real capture, retirement, sealed export and
offline roundtrip on this API30 cell; see [its exact scope](P-053-i2p-archive.md).
Adverse composition, full review and main integration remain open.
Other network routes, current-Android providers/ABIs/page-size cells, I2P children
and final independent review remain separate gates.

## Historical extracted production primitive: observed device results


The next trial directly exercises ordinary-source `ArchiveNativeCapture`, rather
than a second pipe implementation in the fixture. Its caller retains the stage
and producer; the helper creates no thread and performs descriptor I/O only on
the caller's worker. A separate tiny `purl_archive_pipe` JNI library validates
the original FIFO descriptors and configures their flags/capacity using the
existing NDK. It creates/closes no descriptors and grants no admission or
retirement authority. This avoids the public `Os.fcntlInt` API30 restriction;
API26 runtime support remains unverified.

Actual instrumentation reported four methods, zero failures/ignored, on the
API36/x86_64/4096-byte/WebView133 cell above. Small capture retained939 bytes;
overflow stored4096 and observed byte4097, then drained1176 residual bytes;
explicit cancellation followed1173 bytes and drained4096 residual bytes. Each
native case reached the actual callback, original collector join, invalid
reader/anchor/probe/output descriptors and same-inode no-writer EOF. The fourth
case cancelled before invocation, positively reused the retired descriptor
number with independently owned replacement pipes, refused the late original
claim and preserved replacement control-byte I/O. Native positive controls and
no-refetch assertions remain in the three capture cases.

The582 pinned source/build inputs were rechecked unchanged after instrumentation.
Evidence is `.scratch/p053-native-primitive-2/evidence/pre-finalization.json`, with
original per-method Logcat, APKs and hashes. Main APK SHA256:
`32f7f8e64e47d27dfd1262c038aa985879e22e4b3f23ac3ac548a505d638b2aa`;
test APK SHA256:
`517d4d1d782d7fe71df680c8364dc82ccc958703c557a849b84f4f67094d350f`.
Runner `local-test-WAkgGi2T` subsequently failed with exit137. The crash buffer
records a test-package `ReferenceQueueDaemon` timeout targeting
`HardwareRenderer$DestroyContextRunnable` after the four methods finished, then
guest `DeadSystemException` failures. Gradle reported a disconnected storage
endpoint and missing Settings service during cleanup. The exact systemd scope
journal then confirms systemd-oomd killed the scope at21:26:40 CEST. The original
runner and emulator PIDs are absent. An attempted identity-checked orderly stop
found the emulator already gone and sent no signal. These observed method
results do not establish a clean overall device gate; final XML was not produced.
The bounded resource samples reached5,691,924,480 cgroup bytes with minimum2429MiB
host availability. Exact cgroup peak/event counters were unavailable after scope
removal; these samples do not establish a zero-OOM result or a cause for the
earlier graphics cleanup timeout. No resource limit was bypassed and no unchanged
trial was restarted. Terminal evidence is in `evidence/checkpoint.json`, with
scope journal, crash buffer, tested-source bundle and per-file SHA256 manifest.
The subsequent clean ordinary rebuild passed in2m23s:1164 JVM methods in99
reports, zero failures/errors/skips, debug and test assembly, and debug lint with
zero errors/fatal findings and300 warnings. Actual DEX class definitions and
binary manifests in both APKs exclude the archive-capture and DNS-VPN diagnostic
sources/components. The ordinary APK includes the intended production helper and
pipe adapter. Its four packaged pipe-library ABIs have16KiB-aligned ELF load
segments; both APKs pass16KiB native ZIP alignment. This is packaging evidence,
not an additional runtime/provider claim. APK minSdk remains26. The ordinary
main APK hash matches the exact diagnostic run's main APK; the ordinary test APK
hash is `73934ed53a0baa0dcbb098aa79158ff8b652beacaae63f438661b6d67da4b171`.
Results and manifests are in
`.scratch/p053-ordinary-after-primitive-1/evidence/checkpoint.json`. An initial
receipt checker expected hexadecimal minSdk output; corrected inspection accepts
aapt2's actual decimal26, without any APK/source change.
Activity/picker adoption, retained-copy publication, I2P composition and all
other runtime cells remain open; the helper alone enables no I2P archive action.

## Why the output owner matters

I2P retires when its viewer leaves the foreground. Capturing only after the
Android document picker returns therefore loses the original generation. The
capture must finish first, producing bounded immutable bytes that survive that
retirement. A native regular temporary file followed by a size check does not
enforce an output limit while the native producer runs. Cancellation, timeout,
file deletion or WebView destruction alone is not writer-retirement evidence.

Pinned official Chromium133.0.6943.137 sources show Android's native renderer
receiving a writable file descriptor and using sequential writes; final browser
footer/file closure precedes the Java callback. The public API exposes only a
pathname and completion callback, without an output-limit or writer handle.
The Java callback accepts native size zero as success. These are source facts,
not proof that an installed binary accepts an alternative descriptor type.
Sources and SHA256 receipts live under ignored
`.scratch/p053-archive-native-source-1/retrieval.json`.
The relevant primary sources are [browser generation](https://raw.githubusercontent.com/chromium/chromium/133.0.6943.137/content/browser/download/mhtml_generation_manager.cc)
and [renderer writer](https://raw.githubusercontent.com/chromium/chromium/133.0.6943.137/content/renderer/mhtml_handle_writer.cc).

## Actual named-FIFO discriminator

Exact cell: API36/x86_64/64-bit process/4096-byte pages, Google WebView
133.0.6943.137; Google APIs image fingerprint
`google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`.
The runner selects3072MiB/four-vCPU, unchanged5/6GiB host caps/CPU300%/
512MiB swap/6144MiB admission floor. Boot passed both input health and a separate
current-boot `am_anr` event check. No attached phone was used.

The corrected run's ordinary native regular-file controls produced valid939-byte
and9446-byte MHTs from the exact same fixed documents. Small named-FIFO capture
returned a null callback, zero bytes and closed original collector descriptors.
Both actual renderer `Chrome_ChildIOT` AVCs report write denial to the exact
`app_data_file:fifo_file` inode. Overflow then received neither bytes nor the
completion callback within its bound. Its slot remained charged, so cancellation
refused admission. All three selected methods failed; none is acceptance evidence.

The first run lacked regular-file controls and selected cancellation first; its
zero-byte failure alone did not locate the cross-process cause. It remains
preserved rather than being counted as evidence against all pipe mechanisms.

The corrected run is `.scratch/p053-native-capture-run-2`, actual runner logs
`local-test-qieXul2Y`; its `results/identity.json` pins exact XML, APKs and logs.
Main APK SHA256:
`62f749f6a56045319b95556449a5bba85d6d01d12064a345bb1dc0acb58645f7`.
Test APK SHA256:
`a4cde6c49423fb35ade20f0d390d8a3b927e0aa4cc387c4825ff29f56ec9652e`.
Clean build/JVM/lint passed1m47s; connected task failed2m27s. Peak cgroup memory
5,370,806,272 bytes, max/OOM events zero; original runner/emulator processes retired.
No passing heap bound, cancellation or native-writer receipt is claimed.

## Reassessment and next discriminator

Pinned AOSP Android16_r1 [app policy](https://android.googlesource.com/platform/system/sepolicy/+/refs/tags/android-16.0.0_r1/private/app.te)
allows application-domain pipe communication; [isolated app policy](https://android.googlesource.com/platform/system/sepolicy/+/refs/tags/android-16.0.0_r1/private/isolated_app_all.te)
allows transferred app-data regular files, while the actual named-FIFO transfer
was denied. The saved primary-source receipts are32610/5626 bytes with SHA256
`a50dfdd87f88aca3480a8c9d21cbf6d1243cab8b2beaafbc638bf3b94eed8fd6` /
`152e036fe483536fde753d8079bad2cfdf2142f870d9472e503d0cd3fe17b99f`.
This supports testing an ordinary anonymous pipe, rather than changing SELinux,
raising limits or repeating the denied named inode. A proxy file still requires
separate actual reopen/ownership proof; an unbounded regular file does not meet
the capture requirement.

The revised excluded discriminator retains one original anonymous writer as a
stable `/proc/self/fd/N` pathname identity until native completion. Collector
cancellation/deadline cannot release/reuse that descriptor number while a late
native open remains possible. The collector enforces the stored-byte bound before
writing and closes its reader on overflow/cancel. At actual callback it creates a
same-inode nonblocking probe before closing the stable writer. Require original
collector join, invalid original descriptors and probe EOF/no remaining writer
before refunding admission. Missing completion keeps original identity/slot charged
until process retirement. Fixed regular-file positives, small/overflow/cancel
cases and no-refetch checks remain. The public-API source compiled and ran in run4: small native capture passed with
939 exact bytes, successful callback, valid parsed MHT/source/anchor, actual EOF,
original collector/descriptors closed and same-inode no-writer proof. Overflow
retained4096 bytes and rejected byte4097 with a null native callback and closed
collector/descriptors. Its no-writer assertion mistook unread buffered bytes for
an open writer; it conservatively retained admission and the cancellation case
refused. Run4 therefore has one pass/two failures, not whole-component acceptance.
No named-FIFO AVC appeared for the anonymous descriptor. Exact input/APK/XML
receipts are retained in `.scratch/p053-native-capture-run-4/results`.

The correction drains no more than the original4096-byte kernel capacity at the
same-inode probe, then still requires actual read EOF. EAGAIN or excess residual
bytes refuse. This is finite pipe residue, not whole-body draining or a timeout
retirement claim. The unchanged fixed success/overflow/cancel inputs require a
new corrected run. An earlier compile-only run3 used non-public `Os.pipe2`; the
 source now uses public `ParcelFileDescriptor.createPipe` and public fcntl flags.

Even a passing output discriminator would cover one actual provider cell only.
Complete native/renderer retirement, capture-before-picker, immutable snapshot
ownership, recreation/cancellation/local reopen, I2P routing/child barriers, API26
and adjacent Direct/Tor/Library behavior remain production integration gates.


## Corrected actual output discriminator: scoped PASS

Run5 passed exactly three selected methods, zero failures/errors/skips on the
same measured API36/x86_64/64-bit/4096-byte/WebView133 cell. The original regular
native controls produced939/9446/9442-byte MHTs. Small capture retained939 bytes,
parsed the exact main/source/link, received successful native callback and actual
EOF, and performed no refetch. Overflow retained4096 bytes, rejected byte4097,
received native failure, drained1176 residual pipe bytes and reached actual EOF.
Explicit cancellation followed1173 actual producer bytes, retained1173 bytes,
received native failure, drained the fixed4096-byte residual capacity and reached
actual EOF. In every case the original collector joined, original reader/stable
writer/probe descriptors were invalid and same-inode no-writer proof completed
before the slot was refunded. No deadline or assertion failure was reclassified
as retirement.

Input hashes, exact APKs/XML/Logcat and SHA256 receipts live in ignored
`.scratch/p053-native-capture-run-5`; actual runner `local-test-vOTywTur`.
Main APK SHA256 remains
`62f749f6a56045319b95556449a5bba85d6d01d12064a345bb1dc0acb58645f7`;
test APK SHA256
`7dc39f41d5b3f6658f34a5ca095fe86a47b60ed6388f550f233abf7d514d9935`.
Build/JVM/lint passed1m48s; connected task passed2m19s. Peak cgroup memory
5,371,031,552 bytes, zero max/OOM events; original emulator retired. These are
functional output/cleanup controls, not a benchmark or all-native-heap bound.

This supports implementing the bounded output primitive within the existing
archive producer owner. It does not enable I2P archiving, cover the capture/picker
lifecycle, preserve a retained copy by itself, authorize an archive child, establish
other provider/API26 support, or satisfy final independent review. The ticket
records the required integration/ownership plan. Ordinary artifacts must be clean
rebuilt and inspected for diagnostic DEX/manifest exclusion after this overlay.
