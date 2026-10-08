# P-047 synthetic isolated-service discriminator

Diagnostic only, opt-in debug application ID `crypto.crab.app.purl.scannerisolation`.
Never distribute this APK. The normal source graph excludes this directory and
requires no added dependency. Its overlay uses plain `Application`, disables backup,
retains owner INTERNET for positive controls and declares a non-exported isolated
Service. An empty foreground Activity admits the explicit service start; the owner
binds with flags 0, never AUTO_CREATE, and never starts/rebinds a replacement.

The owner seeds and verifies English through the shared preference setter before
launching its diagnostic foreground anchor.

The single method is
`crypto.crab.app.purl.scannerisolation.ScannerIsolationTest#descriptorsPathsScratchAndNumericNetworkAreMeasured`.
Build through `scripts/test-scanner-isolation.init.gradle` with
`-PpurlScannerIsolation=true`, then use instrumentation arguments
`purlScannerIsolation=true` and `purlScannerIsolationExpectedSdk=26` (or `36` for the
second cell). The root resource-aware runner owns the actual Gradle/device invocation.
Log tag: `PurlScannerIsolation`. It emits status/errno/class/identity facts only,
never fixture bytes, pathname, network marker or URL. Host runner logs/XML retain
results and failures. This source set does not set or claim any scanner verdict.

One transaction receives three harmless tiny RO files, one distinct RW output,
the write end of a closure-witness pipe. A separate optional directory-FD message
precedes the sole baseline RUN on the same worker. Binder admission of the directory
must not veto the baseline descriptor/path/network observations. Acknowledged
delivery enables directory alias operations; send failure or missing ack records
unavailable admission and unmeasured aliases, never an assumed denial. The owner
opens the directory with public O_RDONLY and proves S_ISDIR with fstat. No socket is delegated
and there is no resource-opening broker. File content totals below 16KiB; result
Parcel is checked against 8KiB. Positive controls verify owner paths/sibling/listing/
scratch and numeric IPv4/IPv6 TCP/UDP receipts, supplied RO fstat/pread/dup/seek,
RO-write EBADF and separately delegated RW output observed by the owner. Each
absolute/proc-FD reopen, cert listing, sibling open, cache return/mkdir/create/reopen
and directory-FD alias is recorded separately. `File.list()` exposes no errno:
null is recorded as `failed-no-errno:-1`, never relabeled EACCES. Cache `File`
return alone is not a writable-scratch result.

The owner has a 10s complete-operation deadline after foreground admission. Main
thread dispatch and fixture socket operations are bounded. A missing result,
timeout, unavailable loopback fixture or missing operation fails/incompletes the
cell. Independent owner/isolated/unknown marker counts accompany actual isolated
socket errno. Network refusal requires positive owner receipts and EACCES/EPERM;
zero receipts alone cannot pass. These isolated cells measure exact native
`Os.socket` creation refusal. Unexpected successful creation closes the descriptor
and records connect/send as `not-attempted`, failing the selected hypothesis for
reassessment. This gate does not measure subsequent connection/send containment
or promise Android universally blocks every network path. No hidden flag/API,
reflection, JNI or suppression is used. Worker PID/UID/GID/SDK/ABI/page size/INTERNET and
SELinux label (or exact unavailability) are recorded.

The worker closes all delegated descriptors before its result. Parent pipe EOF
provides independent closure evidence. The owner observes a live PID, removes its
binding, explicitly requests worker self-retirement, then requires retirement ack,
Binder death and PID disappearance before deleting owned fixtures. A 12s service
emergency watchdog retires orphaned/unclaimed work; that timeout is not a passing
result. Failed retirement preserves owned fixture files. Normal close/finish calls
never wait for whole-app instrumentation idle and never launch a new worker.

A passing investigation may show that passed descriptors work while ordinary
private pathname/scratch operations fail. Unexpected pathname success is preserved
as an observation, not silently adopted. Neither outcome verifies ClamAV, official
definition authentication, JNI/native ABI compatibility, archive parser coverage,
feeds/freshness, full-generation resources, device-wide privacy or every vendor's
isolation. No production behavior or SPEC content is changed.
