# P-053 approved host-only HTTP client bounds trial

2026-10-18: **eight fixed host cases PASS against both the initial owner overlay
and complete source-built classes; complete B-12 policy remains open**.
The user explicitly approved the [source-patch feasibility trial](../design/P-053-http-client-bounds-decision.md).
No shipping dependency/fork or production I2P debugger is enabled.

## Source and compiler identity

The exact official OkHttp Android5.5.0 source JAR is439663 bytes, SHA256
`a6f0fb39a3af37cc6ef02126466fd03c59437d75e2b175598d9b733c1e31afbf`.
The original Android classes.jar is SHA256
`fe81821b0df9ebf0c5bf5235a6b17b8311c5d0189bdb8b82ef7275cb6969364d`;
okio3.18.1 and kotlin-stdlib2.4.20 match the [prior exact-artifact evidence](P-053-debugger-resource-gate.md).
The initial trial compiled only four original HTTP/2/HPACK/task-queue source
owners and one diagnostic selector as an ignored host classpath overlay; its
other HTTP/Call/platform bytes remained the original Android artifact. That
initial evidence is not a full source build. The subsequent complete-source
compilation and eight-case regression are recorded below; neither changes the
shipping dependency or establishes Android/TLS/ALPN integration.

Official Maven Kotlin compiler2.4.20 is58593245 bytes, SHA256
`cf97161430683fb9af96dc6a7017ffae1fe8737b80d12eee11f2fe3e76f8ded8`.
Its POM fixes the build-tools API, stdlib, script runtime, reflect1.6.10, daemon
and coroutines1.8.0 closure; annotation13.0 is included. Maven publishes SHA1
sidecars for these artifacts, not SHA256 sidecars. Downloads were checked against
those actual published checksums and independently pinned with SHA256 receipts;
reflect/coroutines/annotation strong hashes also match the official compiler SPDX
metadata. Initial SHA256-sidecar lookup404 and missing-internal-opt-in compile
failures are preserved. Exact unpatched queue-owner source baseline then compiled
with upstream internal-API opt-in, module `okhttp`, JDK25 and JVM target1.8.
Every actual trial run rechecks tool/source SHA256 pins. Compiler and wire runs
use finite memory/CPU/time scopes; no tool binary or generated class enters Git.

## Actual opt-in owners

One host-only thread-local scope is selected before synchronous Call allocation.
It supplies the original connection's immutable experimental policy; absent scope
preserves default receive-window/header/queue behavior. This selector is not an
approved production per-Call API or admission/acknowledgement authority.

The original stream owner limits retained queue/trailer blocks to8 and aggregate
decoded header characters to262144 before admission. Its actual maximum/refusal
counters are observed. The original HPACK reader separately caps decoded fields
at256 before list insertion. This extra owner was necessary: the original byte
counter excludes object overhead and empty literals add zero bytes, so its byte
limit alone did not bound field-list objects. The field-count refusal clears that
list before propagating failure. Header characters are not heap bytes.

The actual client advertises stream window16384 and disables unsolicited push;
push is rejected before retained push/stream/task admission. Each of the original
three HTTP/2 queues caps actual active+pending tasks at16; idle-latch admission
cannot bypass it and ordinary recurring ownership is transferred, not refunded.
Overflow posts at most one original terminal task on one fixed additional queue.
That task closes transport outside the originating owner locks. No close/socket
callback runs under TaskRunner's lock. The original reader queue is retained for
actual task-retirement observations. This fixed extra queue/task remains part of
any future resource ledger.

## Actual fixed wire results

| Case | Actual evidence |
| --- | --- |
| Header blocks |32×1024-character blocks sent; peak8 blocks/8328 characters, one refusal, queued headers cleared |
| Header characters |5×60000-character blocks, fragmented into legal HTTP/2 frames; peak4 blocks/240068 characters, one refusal |
| HPACK fields |One sub1KiB block with257 empty literals; peak256 fields, one refusal, zero retained refused fields |
| DATA |Two16384-byte DATA frames against the16384 window; positive exact16384 read-buffer bytes and FLOW_CONTROL_ERROR |
| Control tasks |24 fixed PING frames while one original writer task is held; peak16 actual active+queued tasks,9 refusals; original transport closed before fixture cancellation |
| Push |One PUSH_PROMISE; zero retained push requests and zero admitted push tasks, original connection closes |
| Default HTTP/2 |Scope absent: original16777216 stream window and32 retained repeated headers, no experimental refusal |
| HTTP/1.1 |Explicit actual HTTP/1.1 response, exact OK bytes and original peer/pool cleanup |

Every final HTTP/2 case requires actual original peer EOF, caller/peer joins,
zero private-pool connections and original reader/control/terminal queue tasks
inactive with no queued work. The default case explicitly captures its actual
reader from the original TaskRunner; null policy is not treated as reader cleanup.
The fixture's response checkpoint releases only by explicit test cleanup, which
cancels its original Call; deadlines fail the test and do not authorize SEND/RUN.
Global shared TaskRunner daemon threads may remain idle until the host JVM exits;
this is original task retirement, not a claim that all shared threads joined.

The initial seven-case run passed, then four observations were strengthened to
capture the default reader, assert positive exact DATA/refusal, require pre-cancel
control closure and zero push-task admission. Those four passed. The later HPACK
source change required a new composed eight-case run: **all eight passed**, each
JVM exit0. This is changed-source/meaningful-assertion verification, not a load,
heap-exhaustion or performance campaign. Inputs and original-source semantics
remain fixed and finite.

Exact ignored root: `.scratch/p053-http-bounds-trial/`. `cases-3/` contains the
final eight logs, compiler command/logs and source/tool receipts are alongside;
`accepted-input-artifact-sha256.json` pins all selected sources, generated classes,
fixtures, final outputs and compiler closure. Original source, failed hypotheses,
prior fixture versions and patch diffs remain preserved. No emulator or phone is
used by this trial, and the shipping dependency is unchanged.

## Complete pinned Android/common source compilation and regression

The approved host trial next compiled all173 Kotlin sources from that exact
source JAR (154 commonJvmAndroid,19 androidMain) with its generated IDN/version
sources and expect/actual platform implementations retained. Unpatched baseline
compiled successfully. The same full source then compiled with the exact earlier
four-owner patch and diagnostic selector (174sources,405 class files). Neither
compilation used published OkHttp classes on its classpath or friend paths. No
platform implementation or optional-provider class was removed to make it compile.
This is CLI class compilation, not a reproduced upstream Gradle/AAR/resources build.

Official upstream release build/catalog inputs were retrieved from
[the5.5.0 release catalog](https://github.com/square/okhttp/blob/parent-5.5.0/gradle/libs.versions.toml)
and [module build](https://github.com/square/okhttp/blob/parent-5.5.0/okhttp/build.gradle.kts),
with byte limits/finite timeouts/SHA256 receipts. Their hashes are respectively
`6455add3fb4fa1bf60d63691970a9fe4351efd132a20cbd90c3a3c9f19914903` and
`fa77f46acbe192c1bf0169b5f2f31b92ba82673e4ef2df3ca24e75b311e688be`.
Compile inputs include the hash-recorded Android37.1 SDK JAR, cached annotation1.10.0,
Startup1.2.0 classes, exact Okio3.18.1 and the existing pinned compiler/stdlib2.4.20.
The upstream catalog uses Kotlin2.2.21; this trial does not claim reproduction of
that different toolchain. Compile warnings remain in full logs, including Kotlin
future null-receiver checks; no upstream source was weakened to remove warnings.

Optional compile-only JSSE dependencies follow the actual upstream BOM and official
Maven Central SHA256 sidecars: bcprov-jdk15to181.85.2, bcutil1.85.1, bctls1.85,
Conscrypt-openjdk-uber2.6.2 and animal-sniffer-annotations1.27. Initial direct
lookups incorrectly assumed all BOM members used1.85.2 and returned404 for util/TLS;
those failures remain. Reading the original BOM resolved its distinct versions;
no arbitrary replacement was selected. These are host compile inputs, not new
app dependencies/native providers. All receipts and extracted Startup input hashes
are retained under `upstream-build-1`, `full-source-deps-1/2` and full build inputs.

The same exact Java wire fixture/patch inputs match their earlier accepted SHA256
receipts. All eight cases passed again with only full source-built OkHttp classes
on the runtime classpath (no original published OkHttp classes):
HPACK256-field refusal/clear,8header-block refusal, decoded-character refusal,
default opt-out ordinary HTTP/2, exact-body HTTP/1.1,16KiB DATA cap,16-control-task
cap/refusal and unsolicited-push refusal. Original peer EOF, caller/peer join,
original reader/control/terminal-task retirement and zero private-pool connections
passed where applicable. The same host SDK_INT0/no-op Android Log stubs as the
initial trial select JDK behavior; they are not Android platform/TLS proof.

Exact evidence `.scratch/p053-http-bounds-trial/full-source-checkpoint.json`;
`full-baseline-1`, `full-patched-1`, `full-source-cases-1` retain commands, input/
source/class hashes and all logs. The full accepted manifest pins1204 artifacts,
including scripts, original metadata/compile inputs/generated classes/fixed-case
results. Both compiles and the eight-case command exited0 and are terminal. One
heavy host job at a time followed actual emulator retirement; compiler512MiB/
192MiB metadata, fixed-case JVM128MiB/96MiB and original5/6GiB/512MiB/CPU300% scopes
remain. No heap-exhaustion, throughput or unchanged repeated experiment occurred.

## Remaining gates

This establishes enforcement at the exercised queues/decoder/window, not a solved
per-Call/aggregate heap allowance. Transient decoding/HPACK tables and body-buffer
composition, TLS/platform ownership, connection attempts, Call/client/pool objects,
request/body inspector retention, sixteen globally charged handles, pending cleanup
and exact disposal still need the complete finite ledger. Never refund capacity
from interception return, cancel acknowledgement or a pool-eviction request alone.

Worker-minted generation/socket-incarnation/exchange/pause acknowledgement and
exact idle/connection-active clock exclusions remain unimplemented. Generation
and session walls remain independent; Direct/Tor behavior is preserved by shipping
no patch. A concrete offline source-maintenance/ABI/license/update plan and explicit
production fork decision are required before any shipping dependency change.
Android/TLS/ALPN/I2P runtime/UI/Stop and final fresh Astra/high gates remain open.

## Exact HPACK transient refinement — three fixed host cases, 2026-10-19

All three new cases pass against the **unchanged** complete405-class source-built
trial, with runtime CodeSource checks for the actual Reader/Huffman/Header/selector.
The accepted full manifest (`eb2f9335…`) still matches all1204 artifacts before
and after; the four-owner patch and shipping dependency have not changed.
Receipts/fixture/commands/class/input hashes/logs:
`.scratch/p053-hpack-transient-1/checkpoint.json` and its adjacent files.

| Fixed case | Actual observation |
| --- | --- |
| Length prefix |Declared262145 and Int.MAX_VALUE, both raw and Huffman, refuse at the original256KiB length guard; only4/6 prefix bytes consumed and **zero payload-source reads**; no decoded header retained |
| Maximum expansion pair |Actual256-symbol table has minimum5/maximum30 code bits. Two262144-byte encoded strings decode to419430-byte name and419430-byte value; one524297-byte literal input is refused by the original decoded-byte guard only after **838860 decoded bytes coexist in its retained Header**; original explicit header-list reset clears that list |
| Dynamic table |129 empty incremental literals admit128 current entries/4096 bytes in128 array slots with eviction; original size0 update clears entries while the128-slot array remains;4097 update refuses before table growth (fresh array8 slots, zero entries/bytes) |

These are fixed component inputs, not a heap-exhaustion/load/performance campaign.
The existing length guard acts **before** payload allocation for an excessive
declared length; the current trial256-field guard does not pretend to replace it.
Original Http2Reader constructs its Reader with4096; invalid table-update metadata
is terminally refused, never permission to grow a peer-selected table. No tighter
patch was needed to establish these particular finite source-owner facts.

The actual Huffman decoder resets to its code-tree root for each emitted symbol;
every complete symbol consumes at least5 input bits in that exact code table.
Thus a single permitted encoded string has at most floor(8*262144/5)=419430 decoded
bytes. A new-name literal retains the decoded name while decoding the value;
neither is in headerListByteCount until addHeader. This is why the trial256KiB
**queued character** allowance cannot represent the decoder's transient allowance.
Prior accepted header bytes further reduce the declared length available to each
new string; the observed zero-prior-list case reaches the larger838860-byte pair.
Keep a conservative composition allowance for the current literal, prior list,
encoded/decoded segment/snapshot owners, table, UTF-8/String/header conversion and
object/reference overhead until that complete ledger is selected/proved. These
logical byte/count facts are not an Android object-layout or total heap ceiling.

Each fixture explicitly resets/closes its original component Buffer/Source owners;
there is no socket/Call/private-pool/native worker in this component test. No GC,
physical heap retirement, Android provider/TLS/ALPN, original transport disposal
or complete B-12 allowance is inferred. JVM128MiB/96MiB metadata, bounded compiler,
existing5/6GiB/512MiB/CPU300% host scope and single repository lock were used; all
commands exited0. Android trial approval, complete per-Call/aggregate attempts/
TLS/body/inspector/redirect/cleanup policy, worker ACK and production decisions
remain open. The original eight transport cases retain their earlier exact scope.

## Exact SOCKS/failed-handshake attempt owners — 2026-10-19

Two new fixed cases pass against the unchanged complete405 source-built classes,
with the exact earlier SDK_INT0/Log host stubs and Jdk9Platform. All1204 accepted
artifact hashes match before/after. Runtime CodeSource checks retain the source-
built client/Call/selector/TaskRunner; no published OkHttp classes or provider
substitution is added. No shipping dependency or four-owner patch changed.

| Fixed case | Actual original observations |
| --- | --- |
| SOCKS CONNECT refusal |One proxy/one unresolved `demo.i2p:80` route; one accepted socket/connect start/failure, SocketException; zero DNS calls, TLS starts, acquired connections and request-header transmissions |
| TLS fatal alert |One unresolved `demo.i2p:443` route and one socket/connect/TLS start/failure; actual ClientHello ALPN is `[h2, http/1.1]`; fixed fatal alert yields SSLHandshakeException; zero destination DNS calls/acquired connections/request headers |

Both require peer EOF **before fixture cleanup**, joined caller/peer, empty original
Call connection/exchange/plan owners, drained original FastFallback connecting-
plan/result/deferred collections, no active original TaskRunner queues and private
pool0 **before** any eviction request. Fast fallback remains its actual default
true; protocols are not forced or restricted. Counts alone are not the retirement
proof. Shared idle TaskRunner daemon threads can remain until JVM exit; this is
actual task/transport disposal for these failure cases, not thread-heap disposal.

The first fixture failed its inspection after earlier transport assertions because
it cast the actual Kotlin ArrayDeque to Java's concrete ArrayDeque. Preserve
`.scratch/p053-http-attempts-1` and its ClassCastException; it is not an accepted
client failure result. Correcting the observation to Collection, with original
client/inputs unchanged, gave the two passing cases under
`.scratch/p053-http-attempts-2/checkpoint.json`. Commands, complete class/input/
fixture hashes and raw outputs are adjacent. No unchanged real-emulator retry
occurred; no emulator/phone/external endpoint was involved. Compile/case JVMs are
bounded, existing host5/6GiB/512MiB/CPU300% caps/repository lock retained, all jobs
terminal. No heap-exhaustion/load/throughput measurement occurred.

### Source-derived limits and remaining uncertainty

The production selected I2P client uses an explicit SOCKS proxy and refuses ordinary
destination DNS. Original RouteSelector tries only that explicit proxy and returns
one unresolved SOCKS Route, avoiding ordinary address fan-out. The component
observations above exercise that same selection shape on the host, not the native
I2P worker. Existing RedirectCookieUtils separately refuses421 and503/Retry-After0
follow-up seams and retains its bounded admitted redirects; those Android adapter
semantics are not replaced by this fixture.

Do not equate retryOnConnectionFailure(false) with a universal one-attempt guarantee.
ConnectPlan.nextConnectionSpec checks an ECH retry before that flag; an existing
ECH retry marker prevents a second ECH retry. Exact Android10Platform returns null
below API37 and otherwise handles the platform mismatch exception. This branch
cannot execute in the claimed30/36 source branch or this JDK platform, but future
cells need their own actual evidence and finite allowance; this is not an API37
support claim or permission to add a fallback. The source also creates an original
FastFallback connect task even with the single route. Full TLS/native/provider
memory, successful/blocked/late cleanup, redirect-retained attempts/resources,
aggregate global16 handles and worker-issued stream/exchange/pause authority are
still unproved. Neither these cases nor callback counts select the production
per-Call/aggregate policy. Android trial approval and production gates remain open.


## Actual Android TLS/ALPN component gate — API30 (2026-10-19)

**PASS, scoped:**10 actual methods, zero failure/error/skip, complete source-built
client on API30/x86_64/64-bit process/4KiB, real Android10Platform and
com.android.org.conscrypt.Java8EngineSocket. Real TLS negotiates h2 for the seven
H2 cases and http/1.1 for the H1 case. Normal intended-CA/hostname validation stays
active. Wrong hostname yields SSLPeerUnverifiedException; untrusted chain yields
SSLHandshakeException. This is synthetic private-CA proof, not public-CA or native
I2P composition, full memory admission or debugger activation.

| Fixed actual TLS case | Observed original owner |
| --- | --- |
| HPACK fields | peak256; overflow refused; retained list cleared; original transport closed |
| Retained header blocks | peak8; additional block refused |
| Retained decoded characters | peak240068 over4blocks; fifth60000-value block refused under262144 cap |
| DATA | advertised window16384; original16384 read buffer; overflow FLOW_CONTROL_ERROR |
| Control tasks | peak16 active+pending; refusal and original transport close before fixture cancellation |
| Unsolicited push | no retained push request or admitted push task |
| Unselected default H2 | normal16777216 window; all32 fixed blocks retained |
| H1 | actual HTTP_1_1 and exact OK body; original peer joined/private pool0 |

Every H2 method requires actual peer EOF, joined original caller/peer and original
reader/control task retirement plus private pool0. Negative TLS peers also retire
and pool0 is checked before eviction. These are exact owner/component observations,
not whole-provider/TLS heap bounds, worker receipts or cleanup authority for other
Calls. The fixture intentionally cancels/releases its fixed checkpoint in cleanup;
that cancellation does not itself supply the retirement proof.

Exact evidence: ignored `.scratch/p053-http-android-api30-8/evidence/checkpoint.json`,
1507 source inputs unchanged, both actual APKs/UTP XML/logcat/runtime/host-boot
identity and original emulator retirement. Main APK SHA256
`7f7bda6ed1db108714da32d5e309b84d136ecbce8cab166765a8b9402ebd163f`;
test APK `22b0b907569990a9b5e0c1382a3fa6aa1dad62893b69b1998aa4f3317851b6d9`.
All174 exact sources were recompiled against actual SDK37.1 using the pinned K2
2.4.20 experiment; all405 class bytes match the accepted full-source compile.
Actual DEX contains all405, no mixed published client coordinates or client copies
in test DEX, no known host Build/Build.VERSION/Log stubs or main-APK fixture classes.
Original Android manifest/startup, public-suffix asset, ProGuard metadata and source
license are preserved; actual license/suffix/marker assets are independently read.
The20 Android namespace compatibility definitions equal the source-pinned ordinary
APK exactly; treating the entire namespace as a host-stub signature was incorrect.

Failed build/fixture runs1–7 remain separately preserved, not relabeled passing:
repository DSL, release configuration/cleanup guard, project artifact-view selection,
over-broad namespace admission, API30 InputStream fixture calls and listener-only
ALPN configuration. The last failure did yield two real negative TLS passes but
no positive resource result. The corrected accepted socket's inherited ALPN was
actually empty; public per-socket SSLParameters configuration and negotiated ALPN
are now both asserted. No provider swap, hidden API, relaxed verifier, deadline/
resource-floor change or expansion of the original four-owner patch was used.

The source client remains an excluded init-scoped local AAR, not a shipping fork.
The1186 JVM suite passed and debug/test assembly/lint passed; ordinary clean build/
exclusion checks, API36, original I2P composition, complete finite TLS/transient/
body/attempt/redirect/inspector/global16 ownership policy and worker pause ACK are
still required. No production debugger or source-maintenance decision follows.


### Second actual Android cell — API36

**PASS:** the identical main/test APKs and complete405 client class bytes passed
all10 fixed methods on API36/x86_64/64-bit process/4KiB with actual
Android10Platform and the same explicit per-accepted-socket TLS/ALPN checks.
H2 queue/window/task/push refusals, unchanged default H2, exact H1 body and both
trust/hostname refusals passed. Each original peer/caller/reader/control-task/pool
retirement requirement is unchanged. The image's WV133.0.6943.137 is recorded as
a runtime fact; these socket-component methods do not exercise WebView traffic.

Exact1507 unchanged inputs, actual APKs/XML/logcat/runtime/host-boot incarnation/
retirement and cgroup record are retained in
`.scratch/p053-http-android-api36-1/evidence/checkpoint.json`. No max/OOM events;
the job retained its original6GiB/512MiB/CPU300% cap and8GiB launch floor.
This establishes the approved two-cell TLS component gate, not native I2P
composition or full P053 acceptance. No shipping client/fork was selected.
