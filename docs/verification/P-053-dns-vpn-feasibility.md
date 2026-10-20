# P-053 approved DNS-VPN feasibility: stage one

Current delivery scope,2026-10-19: the user selected clear DNS warnings and
coexistence with their own VPN instead of a production VPN or engine migration.
No additional VPN trial is selected. The earlier containment outcomes below remain
historical measurements, not a solved production DNS claim. Warning/presentation
verification remains part of P-053; B-13 leak checks remain Not tested.

2026-10-18: **scoped stage-one PASS; production DNS containment not established.**
The user explicitly approved the [emulator-only discriminator](../design/P-053-dns-containment-decision.md).
There is no production VPN enablement or SPEC B-13 amendment.

## Actual implementation and ownership

Only `scripts/test-dns-vpn.init.gradle` admits `app/src/dnsVpn/` to debug/test
artifacts. The ordinary manifest/source sets gain no VPN component. The opt-in
runner uses its existing resource/device/health guards and a read-only emulator.
It refuses physical hardware, an existing VPN and absent preparation consent.
Actual Android consent is denied first (no interface), then accepted explicitly.
No phone, resolver/Private-DNS setting or other application is changed.

One original nonblocking TUN reader has a120-second absolute elapsed deadline,
512-packet ceiling,1500-byte packet maximum and256 bounded synthetic receipts.
The selected package is exactly `crypto.crab.app.purl`. IPv4/IPv6 host routes
cover only `192.0.2.53` and `2001:db8::53`, plus the assigned interface addresses;
the actual network snapshot contains no VPN default route. The parser validates
IP/UDP lengths/checksums and one bounded DNS question, returns a local REFUSED
answer, and never resolves/forwards a name. Unsupported packets are dropped.
It has no forwarding queue, packet-to-SOCKS stack or automatic restart.

The original reader alone closes its descriptor after leaving poll/read/write;
Stop waits for its actual latch, thread join and invalid original descriptor.
The test retains the original service with an application-context binding while
ActivityScenario replaces UI Activities. All bindings are released afterward.
This is diagnostic lifetime ownership, not a production background/VPN policy.

## Corrected actual runtime result

Cell: SDK36, x86_64,64-bit process,4096-byte pages, Google Android WebView
`com.google.android.webview` version `133.0.6943.137`.

| Actual control | TUN observation | Independent outside UDP53 observation |
| --- | --- | --- |
| Resolver before/after guard | Not guarded | A + AAAA for each fresh name |
| Direct static hints, scripts off, before guard | Not guarded | A + AAAA for Web/onion/I2P names |
| Direct static hints, scripts on, before guard | Not guarded | A + AAAA for Web/onion/I2P names |
| Direct dynamic hints, scripts on, before guard | Not guarded | A + AAAA for Web/onion/I2P names |
| Guarded system resolver | Positive A + AAAA, locally refused | No matching outside question observed |
| Guarded Direct static hints, scripts off/on | Positive A + AAAA for each Web/onion/I2P name | No matching outside question observed |
| Guarded Direct dynamic hints, scripts on | Positive A + AAAA for each Web/onion/I2P name | No matching outside question observed |
| Explicit IPv4/IPv6 UDP wire controls | Each actual kernel/TUN family returns the matching local refusal | No matching outside question observed |

All hint documents use the actual ordinary Direct renderer/native lease and a
strict fixed synthetic main-document response. The effective script setting,
actual document title/completion and current lease are checked; hints cause no
HTTP destination fetch. Each document's original receipt timestamps lie in its
completed cell while the same original guard remains live. No inferred JS return
value substitutes for DNS observations.

Actual original TUN fd182 retires after30.529 seconds:108 packets,82 local
refusals/receipts and26 ignored packets, no worker failure/revoke/deadline.
The ignored packets are not classified by this receipt and do not establish
additional protocol coverage. Positive TUN queries exercise both IP families
and both A/AAAA query types (21/21/20/20). Twelve distinct guarded synthetic
names include the two wire controls. Three nonce-bound actual numeric TCP echoes
to the owned host peer pass before/during/after the guard; the original listener
closes and its process exits0. This does not prove actual I2P TCP composition.

The independent observer records22 successful explicit UDP53 A/AAAA sends, all
from the unguarded positives, with no guarded-name match. It reads8,857,360 bytes
under the256MiB ceiling, clean EOF, zero faults and zero pending calls. The live
actual Netsim thread's UID/Tgid/start ticks, executable, network namespace and
exact runner cgroup are captured and rechecked. Host-minus-guest wall-clock
attribution envelope is[1118.450,1205.226]ms, consistent across every outside
positive. Guest wall/elapsed continuity and original TUN receipt timing are
checked independently of the test's component-success event.

Exact selected Android method:
`DnsVpnDeviceTest#resolverAndDirectHintsHaveTunAndOutsideControls`, one test,
zero failures/errors/skips. Connected Gradle task PASS2m21s; component event
interval70.815s. XML exports time0, so do not represent that exporter field as a
runtime duration. Runner build PASS1m12s; nine packet JVM regressions and
debug/test assembly/lint pass. Eight evidence-admission host regressions pass.
The four focused existing runner/observer regressions pass11.385s after the real
emulator stopped. An earlier overlapping fake-runner attempt encountered occupied
emulator ports; preserve it as test-environment interference, not product failure.

Cleanup exit0, owned emulator stopped, original TCP listener retired. Cgroup
memory.max/OOM/OOM-kill events are zero; existing soft-high events occur. These
are resource-admission/cleanup facts, not a performance benchmark.

## Failed first run and causal correction

Run1 is retained as a harness failure. Its Activity-owned binding and explicit
Activity.onDestroy stop retired the TUN when ActivityScenario replaced the trial
UI with the ordinary viewer. The runtime assertion reports `closed=true`; six
external page questions therefore cannot establish bypass of a continuously
live guard. The initial premature commentary was corrected after reading the
original XML and Activity lifetime. Do not relabel this run as mechanism failure
or successful containment. The corrected run keeps an actual application-context
binding, adds pre/post-document liveness checks and reports partial receipts on
failure. Scope/routes/allowed package/resource limits are unchanged.

## Exact evidence and remaining gates

Ignored successful run: `.scratch/local-test-QnvpsNYs/`; original source input
hashes, XML/APKs and manifest dump:
`.scratch/p053-dns-vpn-run-2/`. Failed run:
`.scratch/local-test-TCKEl6Hv/` and `.scratch/p053-dns-vpn-run-1/`.

- Main diagnostic APK SHA256 `2fe893abd5bb70658cd465a816b35f6042bf5321b8e648b77b4ffe0d7f536022`.
- Instrumentation APK SHA256 `28e53352837abeb7a29a82f190dd423b91abae7839b02bf5ce265fc31c1a74ee`.
- Actual events SHA256 `43fbae8d35ed387dfbf265ab6df44303097bdfa847edf4145e1fe679c859f7d6`.
- Outside receipts SHA256 `645425cf583c571e0de682ccfbaba8f79f3d1b1abbd67e1ed330d3ee8797b45b`.
- Analysis SHA256 `4979622c7f69f2a5aa1e85238fb4bbaae9be022ec55b3762e3046e7e0ae56655`.

The outside observer covers successful explicit host `sendto` UDP53 only. It
does not establish guest UID ownership, sendmsg, connected UDP, TCP/encrypted
DNS, Private DNS fallback, Safe Browsing services or all engine traffic. Actual
I2P Start/readiness/browsing/Stop, unavailable/retired states under the guard,
revocation/crash windows and API26/other claimed cells remain open. The original
I2P parent-admission predicates and public-reseed resolver are relevant composition
dependencies: do not fake validation/unmetered facts, bypass admission, silently
allow bootstrap DNS, substitute cached readiness or broaden VPN scope to get a pass.
This requires actual composition evidence and a concrete production design before
any requested SPEC approval.

## Ordinary artifact restoration

After preserving original diagnostic XML/APKs, ran the ordinary wrapper without
any init script: `:app:clean :app:testDebugUnitTest :app:assembleDebug
:app:assembleDebugAndroidTest :app:lintDebug`, offline/JDK25/one worker with the
existing1536MiB build heap and pinned Go/NDK. **PASS2m14s**. All1160 JVM methods
in99 reports pass, zero failures/errors/skips; lint zero errors and295 warnings
(the five diagnostic-only UI warnings are absent).

Actual rebuilt main APK has8 DEX files and test APK has3. Every DEX is inspected
for the diagnostic package/classes, and `aapt2 dump xmltree` inspects both actual
manifests for those components, BIND_VPN_SERVICE and the VPN service action. All
markers are absent. This is actual artifact exclusion after clean, not inferred
source-set membership. Ordinary APK identities:

- Main `d5aafc5097a0f1faae1df81ce8ce8f35b53650e7f89b20ebd1e536fafd104f3a`.
- Test `d4355f5e24fc8d166c36df470d0397531ae92676e34cbbeaf9979192c195e791`.

Original observed Netsim process identities from both runs are independently
retired (original Tgid/start ticks no longer exist). Raw99 JVM reports, lint,
actual manifest dumps, artifact hashes and exclusion checkpoint remain in ignored
`.scratch/p053-ordinary-after-dns-1/evidence/`. No ordinary runtime acceptance,
release acceptance or full P-053 completion is implied by this rebuild.

## Separate actual I2P Start-admission discriminator

The original target-Q VPN defaulted to metered. An actual before/guarded/after
run observed NONE/METERED/NONE with unmetered YES/NO/YES; this is a real composition
blocker, not permission to relax I2P's network requirement. The diagnostic now
uses the documented API29+ `Builder.setMetered(false)` inheritance behavior, keeping
all original I2P admission predicates. [Android's primary API contract](https://developer.android.com/reference/android/net/VpnService.Builder#setMetered(boolean))
explains that false inherits actual underlying metering; it does not force an
unmetered network. Two prior attempts encountered actual SystemUI startup ANRs,
one during consent and one before instrumentation. Neither is mechanism evidence;
current-boot event admission now rejects those boots without dismissing dialogs.

On the newly owned Google APIs API36 image, the corrected exact method
`DnsVpnI2pAdmissionTest#originalStartAdmissionHasBeforeGuardedAndAfterControls`
**passed: one method, zero failures/errors/skips**. The actual parent/controller
facts were NONE with all five required network facts YES before, while guarded,
and after. The admitted/active default identities were101/101,103/103(VPN),101/101;
the guard remained live at the guarded observation. The initial network-inventory
event preceded default switching; it is not substituted for that later actual
matched admission observation. Original TUN retirement was closed+joined with
19 ignored packets,0 refusals, no revoke/deadline/failure. No router was started,
no name authority initialized, and no DNS containment claim is attached to this
admission-only test. Fresh reseed, actual engine readiness/TCP, route replacement,
ready/unavailable hints and crash/revocation windows remain open.

This is API36/x86_64/64-bit/4096-byte pages/Google WebView133.0.6943.137 only.
Fingerprint:
`google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`.
The official Google APIs x86_64 image revision7.0.0 was installed separately and a
new ignored AVD created; the existing Play image/AVD was not changed. Actual
runner log `local-test-8sUkeRu1`, input/artifact/XML receipts
`.scratch/p053-dns-vpn-i2p-admission-5`. Build/JVM/lint PASS2m34s; connected task
PASS2m15s. Peak cgroup memory5,371,867,136 bytes; max/OOM events zero, original
emulator stopped. Main diagnostic APK SHA256
`e0a191941f64f995eee88e055b3efec30cacabd51abbabbea839470a8d5e2856`;
test APK SHA256
`81f8bebdd837476cff016a924954a9c9fa6b9ce174afd29bc1604dbf2f2b5571`.
These artifacts are excluded diagnostics and must not be distributed. Return to
ordinary artifacts through clean rebuild and actual DEX/manifest exclusion.

## Fresh original I2P bootstrap discriminator — incompatible (2026-10-19)

The separate approved excluded `--dns-vpn-i2p-bootstrap` profile completed its exact
negative method, with1test/0failures/0errors/0skips. **The compatibility result is
INCOMPATIBLE_FRESH_BOOTSTRAP**, not a working DNS fix or protected I2P acceptance.
Exact checkpoint `.scratch/p053-dns-bootstrap-api30-1/evidence/checkpoint.json`,
actual `.scratch/local-test-4NRF9OQH`;1,490 source hashes unchanged and actual clean
diagnostic APKs captured before install match afterward. The test took8.396seconds.

Actual API30/x86_64/64-bit process/4096-byte pages/Google WebView83.0.4103.106,
Android11 fingerprint as recorded in earlier minimum-cell evidence. No original
router root/private worker existed. Before VPN creation, one bounded joined
original resolver thread resolved the fixed seed name to4 addresses. That control
ran before the later private VM existed. Existing naming authority is preserved;
a positively uninitialized store receives only an explicitly accepted empty list.
Actual system consent/TUN precede separately confirmed I2P Start/first identity,
with original foreground/unmetered/current admission and no page Load.

The fresh original private worker PID5601/UID10167 reached original `https-fetch`.
The actual TUN refused8 questions for `reseed.stormycloud.org`: A and AAAA over both
configured IPv4/IPv6 DNS families, received at elapsed80156/80157ms after guard
creation at76220ms. Positive pre-guard resolution cannot stand in for these actual
guarded questions or establish cached bootstrap support. No destination request
occurred. The source owner is I2pReseedBootstrap -> I2pCountedTlsChannel's default
InetAddress resolver. Attribution combines that original call, fresh worker,
matched stage/UID, fixed name and no other post-guard seed caller; it is not a
separate guest-netd/sendmsg process trace or all-DNS/PrivateDNS proof.

The original process halted with parent cause PROCESS_LOST at `https-fetch`.
Exact owner COMPLETE/Binder death/kernel identity absence/writer retirement/naming
release/empty renderer ownership passed. The generated router identity remains
present and unchanged, with no enrollment-v1, as expected for interrupted initial
bootstrap. No reset/deletion/re-enrollment or second Start manufactures a positive.
Names remain exact. Only after original retirement did the TUN close/join and
VPN disappear;20 packets/8refused/12ignored, no failure/revoke/deadline. No generation,
page replay or automatic restart followed interface removal. Identity/names were
preserved through cleanup and the original read-only emulator stopped normally.

Runner exit0, peak5,373,325,312 bytes/high2872/max0/OOM0/OOM-kill0, minimum6369MiB
available. Existing8GiB admission,5/6GiB/512MiB/CPU300%,2GiB/two-vCPU/read-only
limits remained. Four exact fake-runner selection/refusal controls passed before
actual launch, including wrong actual SDK and invalid/conflicting/stale/skipped/
duplicate/failed outcomes. Clean diagnostic build/packet JVM/lint passed; actual
VPN Service/permission are in these diagnostic artifacts and must be excluded
again by clean ordinary rebuild. Diagnostic main APK SHA256
`aa810b2100216d0c2e7164f8bf1448850a83aa09a6fb4c88f7cc149a288d878b`, test APK
`379af08f8a5f08abc6b306db6cf89fda8b21d0d81ce84bf0b2814a44d27313aa`.

This disproves using the all-refusing candidate unchanged for fresh I2P. It does
not justify a domain-only TUN allowlist: a page can request that same hostname.
A different original-owner bootstrap resolver needs a concrete separate decision;
production lifetime/conflict, PrivateDNS, UID/send variants, revoke/crash windows,
real page/native/adapter hints, current runtime and B-13 approval remain open.


## Approved seed resolver extension: scoped API30 compatibility, hint gate fails

User approval on2026-10-19 covers the exact emulator-only extension in the
[decision](../design/P-053-dns-containment-decision.md). Shipping source/dependency,
VPN product contract and SPEC remain outside this approval.

The excluded `test-dns-seed.init.gradle` generates hash-pinned copies of the
original Controller/Service/counted TLS and diagnostic guard; `dnsSeed` contributes
only the original-worker Binder capability and opt-in instrumented discriminator.
The original confirmed RUN claims a one-use live-session capability authenticated
to actual private-worker PID/UID/startticks. Its original30s independently watched
fetch resolves only the literal seed/443 on the pre-TUN captured Network. No page
label/Intent mints it. Original TLS/SNI/trust/HTTPS/signature/freshness/single-address
selection and physical retirement remain in their original owners. Four fake
runner selection/refusal/cleanup controls passed; exact source drift fails before
replacement output. Ordinary clean full JVM/build/lint and actual exclusion had
passed before this new overlay; clean exclusion is required again afterward.

First API30 attempt (local-test-a3T2qJxV, checkpoint
`.scratch/p053-dns-seed-api30-1/evidence/checkpoint.json`) failed before Start because
WebView83 displayed the static scripts-off hint document without a seed TUN receipt.
It provides no Network-bound lookup conclusion.1496 pinned paths were unchanged
(including2 incidental Python cache files); no OOM/owned guest stopped.

The revised API30 attempt (local-test-55klWHYr, checkpoint
`.scratch/p053-dns-seed-api30-2/evidence/checkpoint.json`) moved the same-seed positive
resolver control after original retirement, avoiding its own initial system-cache
preload, and preserved the final hint acceptance assertion after collecting the
independent worker result. Actual worker6140/UID10167 performed the one lookup on
Network101/handle437197393933:4addresses/70ms. Original fresh signed bootstrap,
enrollment, real engine readiness and explicitly loaded real I2P page succeeded,
5destination requests. Original explicit Stop proved Binder death/kernel absence/
writer/naming/native retirement; identity and naming bytes remained exact. The
TUN20packets/0refused/20ignored closed/joined without failure/revoke/deadline; positive
post-retirement resolver returned4addresses and its thread joined.1494 pinned
sources and before-install/after APKs were exact. Peak5375922176bytes, high4565,
max/OOM/OOMkill0, min6206MiB; owned emulator absent.

**Overall result remains NOT_ACCEPTED.** The final test assertion fails because
this exact WebView83 hint did not produce a TUN receipt. Worker result is only
SCOPED_BOOTSTRAP_AND_PAGE_COMPATIBLE. Neither elapsed70ms nor source-first lookup
nor PCAP silence proves attributed fresh DNS transmission, all-DNS containment or
physical netd-query retirement. Same-attempt before/guarded/after positive DNS
completeness is not claimed. Proceed to the separately pinned already-owned
API36/WebView133 cell to investigate the previously measured hint mechanism, with
an exact pre-TUN underlying-network declaration; no shipping capability is enabled.


### Current API36/WebView133 composition: functional pass,2026-10-19

The separately pinned local-test-VgErwgxb attempt used the approved existing
3GiB/four-vCPU read-only guest, unchanged8GiB host admission/5-6GiB caps, and an
explicit Builder declaration of the one pre-TUN captured underlying Network.
Actual SDK36/x86_64/64-bit/4KiB/Google WebView133.0.6943.137 fingerprint:
`google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`.
Exact method passed73.211s,1test/0failures/errors/skips;1494 pinned sources
unchanged and actual before-install/after APK hashes matched. Checkpoint:
`.scratch/p053-dns-seed-api36-1/evidence/checkpoint.json`.

The scripts-off WebView fixture generated8 actual seed A/AAAA questions over both
TUN DNS families, received at elapsed141830-141833ms, before the I2P Start. They
were refused. The original separately confirmed private worker4727/UID10216 used
its exact capability on underlying Network100/handle432902426637:4addresses/60ms.
Original fresh signed bootstrap/enrollment and engine-route-ready succeeded;
explicit Load opened the real I2P project page,5destination requests. Explicit
Stop caused original COMPLETE/Binder death/kernel absence/writer/naming/native
retirement. Identity and names remained exact. Original TUN37packets/8refused/
29ignored closed+joined, no failure/revoke/deadline. The original positive resolver
after engine and TUN retirement returned4addresses and its thread joined. No
automatic restart/replay. Peak5375995904bytes/high4184/max0/OOM0/OOMkill0,
min5832MiB; runner0 and original emulator absent.

Actual main APK SHA256:
`22d349b17760cb8c1b4af7c226f74b4278260aae7c2ab24fcf4f72fc768b26da`;
actual test APK:
`057c007176ab07c4bbb2b03edf3f261405ff8c493b3e49119b49dba8b0205a16`.
This is SCOPED_BOOTSTRAP_AND_PAGE_COMPATIBLE with a positive measured hint refusal,
not complete DNS containment/production acceptance. Original Binder PID/UID/
starttick capability and source/caller return do not establish all guest-netd
sender paths, attributed fresh outside DNS queries, encrypted/PrivateDNS or physical
netd-query retirement. Loss/replacement/revoke/crash gaps and actual parent/worker
query cleanup remain unverified. API30 WebView83's missing receipt remains a failed
gate, not evidence that it made no query. No shipping resolver/dependency/VPN/B-13
change is admitted. Next observational analysis is retained in ignored
`.scratch/p053-dns-seed-next-observation-analysis.md`; ordinary clean exclusion is
required after this overlay.


### Ordinary cleanup after the seed overlay

Fresh capped `:app:clean`, full1179 JVM tests/100reports (0failures/errors/skips),
debug/test assembly and lintDebug (0errors/fatal,318warnings) passed in2m21s.
Checkpoint `.scratch/p053-ordinary-after-seed-1/evidence/checkpoint.json` confirms
all1494 pinned source paths exact and actual main/test APK DEX definitions and
manifest exclude all DNS trial classes/service/permission. Both ordinary APK
hashes exactly match the pre-seed ordinary rebuild: main
`b667b1a229b5987440d53aabd38b9be65823c056c3c5af07ff553fcd1d2f52db`, test
`7480b1f69fbdaac100220dc69fb4d2e322e23e55005c3d5fcc55d2865237a50b`.
Min30 and retired pipe JNI absence are verified; ZIP16KiB alignment is packaging
only. Eight exact/refusal/cleanup runner regressions covering both old bootstrap
and new seed modes passed with fake SDK fixtures, never another guest. No runtime
support or final P-053 acceptance follows from these ordinary host checks.


## Original host-send observations,2026-10-19

The expanded bounded launch-owned observer retains only existing synthetic names
and, under its explicit opt-in, the literal pinned seed. It records successful
explicit UDP53 sendto/sendmsg entry+return timestamps and live original host TID/
TGID/UID/startticks/cgroup/executable/namespace, with unchanged256MiB input/64KiB
line/4096pending/256receipt bounds. Before/after unique synthetic resolver controls
provide actual outside A/AAAA questions without preloading the real seed. Original
worker-authenticated BEGIN/RETURNED receipts add clock observations only; original
30s fetch/watchdog/120s TUN, resolver/TLS/authority remain unchanged.

The API36 attempt local-test-ASPveerd failed the existing boot deadline before
instrumentation; QEMU logged4 hanging CPU threads with debugger attached. This
does not establish a cause or DNS result. Observer EOF/374499bytes/1804lines/
0selected records/0pending was healthy; positive controls were never reached.
All1496 pinned paths and actual APKs exact; no OOM/original QEMU identity retired
verified in its actual host PID namespace. Checkpoint
`.scratch/p053-dns-seed-trace-api36-1/evidence/checkpoint.json`. No unchanged retry,
raised limits or reduced syscall coverage followed.

The different API30/2GiB/two-vCPU attempt local-test-9wYXUk0n booted in52s and
passed current input health. Exact method failed only its required missing hint
assertion; original fresh engine/page/Stop succeeded. Original worker6356/UID10167
performed its one lookup on captured Network100,4addresses/85ms; real signed
bootstrap/enrollment and explicit real page produced5requests. Exact original
Stop/Binder/kernel/writer/naming/native retirement and identity/names preservation
passed. TUN15packets/0refused/15ignored closed+joined/no failure/revoke/deadline.
All1496 source paths and pre-install/after APKs exact. Peak5376286720bytes/high5051/
max0/OOM0/OOMkill0/min5661MiB, runner1 because acceptance fails. Checkpoint
`.scratch/p053-dns-seed-trace-api30-1/evidence/checkpoint.json`.

The original observer processed105683202bytes/134697lines, EOF/no fault/0pending,
and retained6 successful sends. Both A/AAAA controls appeared before and after.
Both real seed A/AAAA sends fit wholly inside the original authenticated worker
lookup window after independent clock calibration (host-minus-guest214.989-229.396ms).
No selected seed send appeared outside that window on this measured explicit
host UDP53 path. Original Netsim TID2910863/TGID2910839/UID1000 and its original
scope/startticks/executable/namespace were captured while alive. A protected host
namespace check proves both original QEMU and original Netsim thread/process
identities retired, not a sandbox /proc absence. These are host forwarding facts,
not guest caller UID attribution or all-DNS/query-retirement proof.

The initial analyzer had a false clock finding because sequential guard/hint
markers shared one millisecond. Original raw analysis remains immutable; the
separately source-hashed `evidence/corrected-analysis.json` permits equal adjacent
ticks while rejecting pre-guard markers, and removes ONLY that false finding.
Its only remaining failure is actual page seed TUN positive missing. Nine
adversarial analysis/observer controls,2legacy observer controls and11 old/new
runner selection/refusal/cleanup controls pass. The component method's original
missing-receipt assertion remains unchanged. A missing hint receipt plus no
observed outside send does not distinguish suppressed hints from unobserved paths;
a matched unguarded native-hint positive control is still needed on WebView83.

Expanded tracing is now explicit `PURL_DNS_SEED_OBSERVATION=1` with the existing
seed mode. The functional component profile does not silently acquire tracing,
and no failed observation automatically downgrades to component success. Neither
functional nor this partial host observation completes production DNS acceptance.

A rootless source lead was checked: [AOSP Android11 query logging](https://android.googlesource.com/platform/packages/modules/DnsResolver/+/refs/tags/android-11.0.0_r1/DnsQueryLog.cpp)
records masked hostname/address and caller network/UID/PID;
[the resolver service dump](https://android.googlesource.com/platform/packages/modules/DnsResolver/+/refs/tags/android-11.0.0_r1/DnsResolverService.cpp)
checks DUMP permission. Pinned source/SHA receipts are in ignored
`.scratch/p053-dns-querylog-source/receipts.json`; this is not proof that Google's
image binary matches that tag. Actual ordinary shell on this API30 guest returned
Can't find service for querylog both initially and after service list positively
published dnsresolver. Preserve both results in the capsule; this read-only path
is unavailable here, with no cause inferred and no root/elevation/logging/settings
change attempted. Guest UID, actual original netd-query cleanup, unobserved DNS,
adverse network/guard loss and production contract approval remain open.

### DNS numeric-tuple observation implementation; device boot refused (2026-10-19)

The excluded diagnostic now copies accepted IPv4/IPv6 UDP addresses/ports and a
bounded receipt ordinal. Mutation tests verify no alias to input, reply or getter
buffers. The TUN reader keeps its original policy/FD/thread/packet/receipt/lifetime
bounds and makes no Binder calls. Existing instrumentation performs public
ConnectivityManager.getConnectionOwnerUid lookups, first against its original
connected UDP4/UDP6 sockets held open across lookup, then available page-hint
receipts. Numeric addresses use getByAddress; no lookup creates ordinary DNS.
Unavailable tuple ownership remains unknown, with explicit false original-query
incarnation/retirement flags. This API cannot prove those properties or caller PID.
The existing bounded TCP echo uses API30-compatible DataInputStream.readFully.

Ten codec JVM methods, diagnostic debug/test assembly and lint passed. Eleven
host evidence-admission methods pass, including rejecting borrowed tuples, wrong
control UID, promoted unknowns, missing controls/version and retirement claims.
The analyzer admits the approved SDK30/36 cells; historical SDK26 is not new
minimum-cell acceptance. Existing external positive controls remain mandatory.

The first actual API36 attempt did not boot before the unchanged runner deadline,
so no Android method, provider identity, UDP UID or hint observation is established.
`.scratch/p053-dns-owner-api36-1/checkpoint.json` preserves all1538 input hashes,
matching pre-install/frozen APK hashes, original namespace/boot/PID/startticks and
verified original emulator retirement/empty scope. Memory peak4840689664 bytes,
no high/max/OOM event; this is not evidence of RAM exhaustion. Auto selected the
same software Vulkan/GLES modes also recorded by the prior successful API36 seed
trace, so those log lines alone do not explain failure. No forced renderer, root,
provider/phone/global-DNS change or unchanged retry was attempted. An evidence-only
copy helper refused the trace FIFO after normal cleanup; original regular files
were subsequently preserved and exact retirement verified independently. The
original FIFO/run remain retained. Build success is not device acceptance.

Production DNS architecture/contract, adverse loss/revoke/query retirement, exact
ownership and Direct/Wormhole DNS composition remain open, as do I2P debugger
Stop, remaining compatibility/adjacent checks, fresh Astra/high and local squash.

Ordinary cleanup afterward passed in
`.scratch/p053-dns-owner-ordinary-1/checkpoint.json`: clean debug/test assembly,
actual DEX/manifest exclusion of DNS/seed/client/native-capture overlays and trial
assets,1198 unchanged ordinary source/build/vendor inputs matched to the prior
1212-JVM/104-report plus lint evidence. The original build scope is inactive/empty.
No device DNS result was inferred. After verifying the user's actual coordination
reply in the zCat chat, the exclusive emulator/heavy-job slot was handed over for
its short owned API26 regression. Wait for its release; never stop/reuse its AVDs.

### Intel boot admitted; DNS observer correctly rejected outer harness scope

`.scratch/p053-dns-owner-api36-2/checkpoint.json` preserves the changed-renderer
attempt. Actual Intel Iris Xe/GLES and Vulkan-disabled logs, boot/health and live
SDK36/x86_64/getconf4096/WebView133.0.6943.137 are positive. The Android method
began and emitted identity/before-networks; it did not reach VPN/UID controls.
The observer then recorded Live sender ownership: ValueError and ADB went offline.
Its EOF is false, and exact XML has an empty failure; no DNS result is accepted.

The added outer harness used p053-dns-owner-api36-2.scope. The unchanged observer's
owned_identity requires its own exact unprivileged cgroup AND a /purl-test- scope
prefix. This outer scope is guaranteed to fail that prefix check. Small actual
host process controls reproduce rejection with the custom prefix and acceptance
with purl-test-p053-dns-owner-scope-positive-1.scope. Receipts are
`.scratch/p053-dns-owner-scope-negative-1.json` and
`.scratch/p053-dns-owner-scope-positive-1.json`. Fix the orchestration name and add
its pre-build assertion; do not weaken or bypass sender ownership. Source changes
or invented sender receipts cannot repair the rejected original observation.
The observer exits on an ownership fault; its pipe consumer is then unavailable
and tracing uses kill-on-exit. This is a concrete harness fault, not evidence that
I2P/UDP ownership failed or proof of a graphics crash. No unchanged rerun is queued.

All1538 source/APK pre-install/frozen hashes match,10codec JVM methods and build/
lint pass. Original emulator and TCP peer namespace/boot/PID/startticks retired;
original scope independently inactive/empty. The original per-query sender identity
was not captured and is not claimed. Memory high events occurred, no max/OOM.
A corrected ignored harness is prepared for a later coordinated slot, with the
same documented Intel profile, caps, deadlines and positive controls. Per the
agreed queue, ordinary restoration finishes before releasing to zCat's Media3
host/API26/API36 verification. No extra pURL runtime precedes that slot.

Ordinary restoration after the rejected Intel attempt passed in
`.scratch/p053-dns-owner-ordinary-2/checkpoint.json`: clean ordinary debug/test
assembly and actual APK DEX/manifest diagnostic exclusion;1198 unchanged ordinary
inputs match the earlier1212-JVM/104-report plus lint evidence. Its original scope
and both tiny host-control scopes are independently inactive/empty. zCat was sent
the release for its queued Media3 build/API26/API36 verification. No pURL heavy job
is live; a corrected DNS trial must await that chat's explicit release.


### Current tuple controls and interface-loss observation (2026-10-19)

The corrected component run in
`.scratch/p053-dns-owner-api36-3/checkpoint.json` reached both connected UDP4/UDP6
UID controls (target10216), all9 guarded static-off/static-on/dynamic hint names
with A/AAAA and82 TUN questions. Its72 page tuple UID observations were unavailable;
no original query UID/PID or retirement is inferred. Its final post-Stop TCP
control failed because the host peer's old180second clock included Gradle setup.
The method remains failed. The peer now starts that clock at the first exact
nonce exchange, retains a separate20minute absolute wall/max4attempts/2second socket
timeout and never resets the clock. Six host functional controls verify delayed
setup, fixed deadline, absolute wall, invalid exchange, attempt bound and nonce
refusal. Explicit deadline expiry cannot be relabeled stopped by later cleanup.

After browser closure freed memory above the unchanged8192MiB floor,
`.scratch/p053-dns-guard-loss-api36-5/checkpoint.json` exercised actual
API36/x86_64/4096/WebView133.0.6943.137 with exact1539 inputs/frozen APKs. Build,
10codec JVM methods and lint pass. Original UDP4/6 UID controls, guarded hints,
finite same-renderer/document/native-lease8-round emitter, original TUN FD217
closure/reader join and all3 TCP echoes pass. Guard counts48packets/34refused/
14ignored, no failure/revoke/deadline. The42.693second Android method fails its
final native-IDLE observation: it called onActivity on the already destroyed
trial ActivityScenario. Therefore loss_component_complete/native-IDLE is absent
and strict analysis remains not_admitted. Do not manufacture that event or turn
partial observations into full method acceptance.

The independent observer is healthy: EOF, zero faults/pending,64 selected actual
UDP53 sends. Forty-eight loss-name questions occur, but none qualify after actual
VPN removal and before the original4500ms main delay ends under the independently
calibrated[495.364,899.763]ms host-minus-guest envelope. The first inferred loss
send starts after the delay ends. This observation is inconclusive for atomic
loss protection and does not establish installed-provider dispatch ownership.
It supports retaining the earlier warning that JS execution during a held parent
thread alone is not DNS dispatch evidence. No unchanged runtime replay is selected
merely to repair the final checker. Its correction posts a finite/cancelled main
Looper observation directly, without borrowing a dead Activity or changing owner
retirement. The actual original emulator/peer/Netsim thread/process and scope are
independently retired; partial raw records and failed XML remain immutable.

Earlier build-only memory/toolchain and early SDK-selector refusals started no
guest and supply no Android result. Production DNS, adverse revoke/network-change,
original query ownership/retirement, I2P debugger Stop, remaining compatibility/
adjacent checks and final fresh Astra/local integration remain open.


Ordinary restoration after this loss observation passed in
`.scratch/p053-dns-loss-ordinary-1/checkpoint.json`: clean debug/test assembly,
actual APK DEX/manifest diagnostic exclusion,1198 source/build/vendor inputs
identical to the1212-JVM/104-report plus lint baseline. The diagnostic-only final
checker correction separately compiles; no runtime pass is inferred. Original
build identity/scope are independently retired and ADB is empty. The shared heavy
slot was released to zCat through the previously authorized scheduling channel.
No production VPN/SPEC change, phone action, final review or integration occurred.
