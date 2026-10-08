# P-047: Android isolated-service platform discriminator

On 2026-10-08 the synthetic diagnostic completed on API26 and36, x86_64,
4KiB pages. Supplied descriptors worked; reopening private files and creating
named scratch did not. The proposed unmodified public-ClamAV/private-directory
worker does not satisfy this filesystem premise on these two cells. This is a
platform result, not a failed native-engine build or proof that adaptation is
impossible. Full scanner acceptance remains open.

## Measured observations

| Operation | API26 | API36 |
| --- | --- | --- |
| Exact supplied definition/signature/certificate reads, fstat, dup/seek | Passed | Passed |
| Supplied RO descriptor write | EBADF | EBADF |
| Separate supplied RW output, verified by owner | Passed | Passed |
| Absolute definition/signature/certificate open | EACCES | ENOENT; owner paths existed |
| `/proc/self/fd` definition stat / reopen | Stat passed / EACCES | Stat passed / EACCES |
| Certificate directory enumeration | Null, no errno available | Null, no errno available |
| Cache File returned | Yes | Yes |
| Actual cache and supplied scratch mkdir/create/reopen | EACCES | ENOENT |
| Optional directory-descriptor admission | Send failed: DeadObjectException | Send failed: DeadObjectException |
| Directory-alias operations | Unmeasured admission; not denial evidence | Unmeasured admission; not denial evidence |
| Native IPv4/IPv6 TCP/UDP socket creation | Four EACCES results | Four EACCES results |
| Owner loopback positive controls | Four distinct receipts | Four distinct receipts |
| Isolated/unknown marker receipts | Zero | Zero |
| Isolated UID/GID / INTERNET | 99000 / denied | 99000 / denied |
| Observed SELinux domain | isolated_app | isolated_app |
| Descriptor EOF, retirement ack, Binder death, PID disappearance | Passed | Passed |

The optional directory transaction failed independently. The same worker then
completed the baseline transaction: the Java exception name is not proof that
the worker died. No alias operation is relabeled an EACCES result. Absolute
ENOENT likewise is recorded as returned, not attributed to a particular mount
or SELinux mechanism. Supplied descriptor access is a credible adaptation seam.

The network discriminator requires actual EACCES/EPERM at native socket creation
beside owner-positive receipts. Unexpected creation closes the socket and fails
the selected hypothesis. Subsequent connect/send calls are not attempted; this
does not verify every syscall, vendor, inherited/delegated socket or IPC path.
No network socket or resource-opening broker was delegated.

## Validation and scope

The exact single method
`ScannerIsolationTest#descriptorsPathsScratchAndNumericNetworkAreMeasured`
passed once per cell, without failures/errors/skips: 0.538s on26 and1.715s on36.
Synthetic fixture bytes were149 before the transaction; result parcels were5596
and5600 bytes before final service fields, with the owner independently requiring
the complete reply<=8KiB. The owner had a10s complete-operation deadline and
required worker/descriptor retirement before deleting fixtures. This does not
verify owner-only crash recovery or native scanner cancellation.

Debug/test assembly,239 JVM tests and lint passed. Focused runner fixture results
are recorded in the ticket. Fresh clean ordinary debug, androidTest and unsigned
release assembly passed; actual defined DEX classes, packaged resources and APK
manifests exclude scanner, I2P and hidden-route diagnostics. Normal Application
was restored. No release signing, publication or SPEC change occurred.

Commands, with the repository's existing SDK/JDK and owned AVD configured:

```bash
scripts/test-local.sh --check
PURL_SCANNER_EXPECTED_SDK=36 scripts/test-local.sh --scanner-isolation
PURL_SCANNER_EXPECTED_SDK=26 scripts/test-local.sh --scanner-isolation
# Select the actual API26 AVD through PURL_TEST_AVD / ANDROID_AVD_HOME.
# Afterwards, clean and assemble ordinary debug, androidTest and unsigned release
# without the diagnostic init script, within the documented resource limits.
```

The runner kept the6144MiB admission floor,5/6GiB scope bounds,512MiB swap limit,
one Gradle worker and existing CPU policy. Scope peaks were5142564864 bytes
on36 and4657778688 on26; no memory-high/max/OOM events occurred. These include
host builds/emulator/instrumentation, not scanner RSS. Automatic GPU selection
used Google SwiftShader; no hardware rendering, battery or native performance
claim follows. A prior host-GPU startup crashed before instrumentation. Earlier
diagnostic builds caught hidden/public-SDK and minimum-API mistakes; those failures
were preserved, corrected and followed by actual API26/runtime verification.

## Prerequisites and remaining work

Scratch-only NDKr29 and isolated Rust1.88/x86_64 Android target provisioning, plus
four static-PIC API26 prerequisites (JSON-C0.19,zlib1.3.2,bzip2 1.0.8,libiconv1.18)
completed with exact archive receipts. They establish neither full transitive
closure nor Android runtime scanning. Initial Snap CMake escaped its resource
scope, invalidating that build's resource measurement. Direct pinned installed
CMake and compiler-level cgroup assertions corrected the relevant builds under
the unchanged limits. Original failures and checks remain in ignored evidence.

Before more full-engine compilation, reassess explicit FD/trust/unpacker-I/O
adaptation against a separately named targeted scanner, using the existing
[ticket alternatives](../../plan/tickets/P-047-local-archive-scanning-feasibility.md).
Internal CVD descriptor streaming/dbio are source seams, not a supported public
loader or implemented adapter. Moving hostile parsing into the network-permitted
owner, disabling unpackers or pruning signatures does not silently preserve the
selected coverage and isolation contract. No alternative is adopted here.

ClamAV/JNI execution, actual authenticated official definitions, full-generation
memory/disk/load resources, coverage, update/freshness policy, licensing and
physical ARM/latest-platform cells remain unverified. The exact portable
[manifest](manifest.json) binds observations and artifact/evidence hashes; raw
machine logs remain ignored under `.scratch/P-047-isolation-root-1/`.
