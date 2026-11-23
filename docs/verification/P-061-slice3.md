# P-061 slice 3: Start, Stop and recovery

## Scope and inputs

The user authorized slice3 in the existing worktree using the current SDK and
retaining the Nokia access restrictions. This is an excluded diagnostic inside
`crypto.crab.app.purl.nymprobe`, with INTERNET and ACCESS_NETWORK_STATE, no
Activity and one non-exported `:nymLifecycle` service. No production pURL route,
UI, backend, VPN, proxy setting, DNS setting or permission setting changed.
No peer app is needed for this slice. Deliberate cross-app use of the SDK's
NoAuth listener remains the recorded slice2 observation and optional admission
choice; this slice does not claim to prevent it.

Use the slice1 source/toolchain/dependency inputs, including official nym-sdk
1.21.6 and the normal Android TLS verifier. The Cargo lock and SDK source are
unchanged. The JNI bridge adds a read-only atomic startup stage, including a
separate failure stage, without acquiring the potentially blocked session lock.
Each private process retains the one-start-attempt guard and ephemeral identity.
No Zingo code or smolmix migration was introduced.

The Android caller closes its generation gate before cancelling an original
HTTP Call. It requires that caller thread to finish, the original Binder to die
and the numeric-loopback listener to refuse a connection before releasing the
slot. Unbinding precedes retirement so the binding cannot recreate the service.
Observed original Binder death closes admission before publishing its death witness.
No timeout or callback alone releases ownership. Ready clients attempt SDK
disconnect; startup abort and disconnect timeout use non-returning termination
of that same private process. This avoids cancelling an opaque Rust startup
future or dropping its runtime in a live process.

## Reproduction and phone boundary

Build and run using [the diagnostic README](../../tools/nym-prototype/README.md#slice-3-lifecycle-experiment).
The host preflights only the exact approved owner package, installs create-only
with `-R`, runs `.NymLifecycleProbe` with the agreed zecsite.org and api.ipify.org
HTTPS endpoints, then independently attempts force-stop, receipt collection and
uninstall. It reads only `no_backup/slice1-report.json`. Rejected or uncertain
installations are preserved. A600-second host ceiling bounds failed experiments;
startup and shutdown waits also have separate finite bounds.

The Nokia G60 5G is Android14/API34, ARM64. The4KiB page-size fact is the prior
slice1 observation of this same device. This slice adds no phone-wide queries,
logs, provider inspection, other-app access or file access beyond that report.
The instrumentation reads its own process/UID facts and TrafficStats counters
for its own UID. It does not enumerate apps or inspect phone files for traffic.

Ignored local evidence:

- `.scratch/p061-slice3-phone-1/`: initial three-generation diagnostic before the
  controlled refusal/deadline extension. It passed its original lifecycle gates.
- `.scratch/p061-slice3-phone-2/`: pre-review four-generation diagnostic, source
  hashes, APK/native hashes, instrumentation result and clean uninstall. It
  predates the round1 corrections and does not satisfy the revised classifier.
- `.scratch/p061-slice3-phone-3/`: corrected APK; original ABORT stage2 and
  retirement observed, then the first Nym IP request timed out at40010ms. The
  experiment failed, sent no replacement Load and uninstalled cleanly.
- `.scratch/p061-slice3-phone-4/`: corrected five-generation diagnostic rerun;
  source/artifact identities, runtime receipt and cleanup are retained locally.
- `.scratch/p061-slice3-ordinary.json`: ordinary artifact identity and exclusion.

Raw IP values and response bodies remain in ignored local evidence. The final
APK SHA256 is
`ed573ec44fa4a36dc7f53a1326b4b2e79dfda89cdbe0e87a61bd195c871e5d68`;
its ARM64 library SHA256 is
`82d3d295ffd6f4999197007d5e7b480b914beca1c5b5f35d2ea415d0a9d3cc89`.
Run1 APK/native hashes differ; run2 also uses a different APK. Do not treat
those preliminary runs as testing later corrections. Runs3/4 use the same APK.

## Final run observations

| Case | Observation |
| --- | --- |
| Stop during startup | Native stage2 (requester resolution) observed both in the earlier query and when the original service accepted ABORT; original Binder death and listener refusal in34ms. No page Load was admitted. |
| Active fetch | Positive Nym IP request first; website Call held at its actual OkHttp request-headers callback. Stop closed admission, cancelled the Call and joined its original worker. It failed with HTTP2 StreamResetException before an HTTP response was delivered; the barrier neither expired nor was interrupted and Stop owned cancellation. |
| Active client's SDK Stop | Normal disconnect event, original Binder death and listener refusal in67ms after caller cancellation/join, with no forced retirement. |
| Controlled refusal | After a real native connection, the service deliberately emitted the startup-failure callback. Readiness remained closed and automatic page Loads stayed0. This was a fixture, not a real provider refusal. |
| Controlled blocked disconnect | The same fixture deliberately withheld normal disconnect. The actual ten-second Stop deadline issued ABORT; original Binder death and listener refusal followed at10059ms. Normal SDK disconnect was correctly absent. |
| Ready-process death | A ready original service was deliberately killed without closing the caller gate first. Its death recipient closed admission before publishing the death witness. Both explicit Load and a separately constructed Call registration were refused before dispatch; the latter recorded no connect or DNS event. Replacement remained refused until the other original retirement witnesses were checked. |
| Recovery | A fresh private process and generation became ready. The prior generation's controlled late ready callback was rejected through the same admission method used by actual ready delivery. No automatic Load occurred; explicit IP and website Loads subsequently returned HTTP200 through SOCKS. |
| Idle Stop | Three-second own-UID sample before Stop:398560 TX bytes and267964 RX bytes. Normal disconnect, original Binder death and listener refusal in58ms, with no forced retirement. After a1.5-second settling interval, a3005ms sample recorded0 TX/0 RX bytes. |
| Unavailable route | Fresh SOCKS request after final retirement failed with SocketException in16ms, with no HTTP response. It did not retry direct. |
| Route controls | Direct-before/after IP observations stayed equal; both successful Nym IP observations differed from the direct value. Every tested SOCKS request recorded no local destination DNS callback. |
| Ownership and cleanup | Five distinct generations/private PIDs inside the same UID; replacement refused before each original retirement. All original caller threads joined. Host force-stop/report collection/uninstall completed with no cleanup errors. |

Ready-client startup took5385ms and4076ms for the two positive generations,
and2260ms for the generation used to test unexpected death. The positive IP
requests took2536ms and2177ms; the explicit recovery website took2106ms. The reported Stop timings measure the private-client retirement
phase; active Call cancellation/join precedes that timer and has a separate
five-second bound. These are single-device observations, not latency guarantees.

The headers barrier proves a live client request reached that callback after
establishing its connection. It does not prove request headers reached the
server, delay the server, or undo an already sent request. Failure/recovery
fixtures test the caller's actual failure and deadline paths. They do not prove
that all natural SDK hangs or requester/payment failures behave identically.

## Checks and interpretation

- Offline locked ARM64 native build passed with Rust1.100.0/NDK29.
- Diagnostic debug assembly, lint and eight JVM generation/barrier-policy tests passed.
  Lint retained only the diagnostic's two existing backup/icon warnings.
- All45 host regressions passed:13 slice1,14 slice2 and18 slice3. They cover
  missing retirement witnesses, stale/replayed work, native-start observation,
  normal versus forced Stop, quiet-window classification, HTTP-versus-connection
  refusal and create-only install ownership/cleanup after failure.
- The corrected Nokia rerun returned `LIFECYCLE_GATES_PASSED` and uninstalled its app.
- Ordinary clean debug build and actual manifest/eight-DEX/native-entry diagnostic
  exclusion passed. Ordinary APK SHA256:
  `68036cd1cd3f20a675ebfb6e7e5c96e6ef69c786fead01b6d9e23b0fa9e9c6de`.
  It is byte-identical to the previously verified ordinary artifact.

The measured idle bytes include SDK cover/control traffic and possible settling
of earlier traffic; they are not attributed packet by packet. The short quiet
window and Binder/listener observations do not establish kernel/netd retirement,
complete DNS isolation, battery cost, Android process-loss behavior or all-device
support. The old-callback and blocked-disconnect checks are explicitly controlled.
The gate retains ownership if retirement is not witnessed; a failed diagnostic
falls back to host cleanup and cannot start another generation.

Proceed to the separately authorized viewer slice using generation ownership,
explicit Load and no direct fallback. This result does not approve production
adoption or alter the product spec. OkHttp/native WebView composition, conflicting
viewers, background/resume, Wi-Fi loss, active-VPN coexistence, DNS observations
and sustained data/battery measurements remain slices4–5.

## Independent review

The implementer correction check compared the completed diff with the lifecycle
plan, checked registration/cancellation ordering and original retirement
witnesses, confirmed controlled versus measured claims and phone-access scope,
and checked the documented artifact/test identities. No UI or product-spec
content changed.

Round1 reviewer `/root/p061_slice3_review`, model gpt-6-astra/high with fresh
context, returned REWORK on staged tree49267a9914800d97dcb03b522e204b4aa14e2484.
It found four certification gaps: the earlier startup-stage sample could become
stale before ABORT; original Binder death did not close a ready gate; barrier
expiry could cancel the Call before Stop yet pass; and the host accepted an
active DIRECT receipt or forced retirement labelled as normal Stop. It reran40
host tests and verified saved hashes/exclusion/cleanup without phone access.

The correction implemented an original-service stage receipt at ABORT acceptance,
death-triggered gate invalidation without releasing ownership, explicit barrier
expiry/interruption failure, strict route/normal-Stop classification, regression
cases and a new real ready-process-death/dispatch-refusal case. Run4 of the corrected APK passed all five cases and clean uninstall. The
45 host and eight JVM regressions, assembly/lint and ordinary clean-build
exclusion passed. All25 recorded source/input hashes match the corrected files.
The repeated implementer correction check verified the original ABORT receipt,
death-before-dispatch ordering, separate cleanup/certification flags and updated
measured/controlled claims.

Round2 returned APPROVE from the same independent reviewer
`/root/p061_slice3_review`, gpt-6-astra/high, for staged
treee9f06e0fb06d921516a0614da68bc8a16c50877c. All four findings were resolved.
The reviewer reran45 host tests, checked eight JVM results and lint, matched25
source/input hashes and the diagnostic/native hashes, checked actual ordinary
artifact exclusion, and independently rejected the prior DIRECT/forced-Stop
counterexamples. It inspected only local evidence, with no phone or network
access. No required slice3 checks remain. Approval covers this excluded
lifecycle diagnostic; slices4–5 and product admission remain open.
