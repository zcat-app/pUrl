# P-036 device compatibility verification

Status: completed locally; fresh-context Astra/high APPROVE and local integration
are recorded below. Application/test sources are frozen at
SHA256`8f38c7203cb3ad11d22d6666381b1ee5d2cedc72458986a55533e852526ccb55`
after the authorized clipboard fixture acquisition correction. Earlier receipts
retain their own source identities; they are not relabeled to this snapshot.
The catalog now pins tor-android 0.4.9.13.2 at SHA256
`8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`;
its API26, simulated16KiB and current-API36 readiness results are recorded below;
clean candidate packaging and the controlled Tor normal-profile retry are recorded
below; independent review and local integration are complete.
This record separates infrastructure/static evidence, actual runtime failures,
unavailable hardware/strict-policy evidence. Chronological sections retain their
at-the-time pending statements; the final candidate packaging/controlled13
sections and current matrix give the final available outcomes.

## Validated infrastructure

Root owns the single heavy-job queue. Current installation/refusal runner SHA256
`bc41bff4cac18a6e11869a5bade17047534966dca353c12a2f7416d6fe10b0d6`
has root-reported Bash syntax/Shellcheck passes and30/30 fake-runner passes in
71.361s, retained in `.scratch/P-036-runner-regression-5.log`. The unchanged
page-size helper12/12 and health helper18/18 passes remain recorded in
`.scratch/P-036-page-size-tests-1.log` and `.scratch/P-036-health-tests-4.log`.
No additional helper change requires those outcomes to be relabeled.

The current fake runner covers AGP-owned installation admission and failure,
absence of redundant preinstall, strict/hook refusal before build, ordinary-mode
hook ignoring, exact XML identity/count/freshness/no-skip admission and bounded
resource/ownership/cleanup controls. Page parsing includes observed getconf and
bounded native32/64-bit auxv decoding, corrupt/duplicate/termination/deadline/
expected-mismatch refusal. These synthetic passes do not execute the real Java
Suite or prove native/guest compatibility.

The prior31/31 result in90.202s belongs to the older hook-validator snapshot.
Its retained `.scratch/P-036-runner-regression-4-complete-tail.log` is a completed-
output tail, not a full transcript; root separately retained the first header.
Preserve that historical receipt, but use regression5 for the corrected runner.

## Preserved ordinary unsigned release artifact before the Tor correction

Root's `.scratch/P-036-release-package-1/receipt.json` records ordinary packaging
exit0, no emulator/distribution signing, and identical frozen app/src identity
before/after. Its unsigned artifact is:

| Property | Observed value |
|---|---|
| Path | `app/build/outputs/apk/release/app-release-unsigned.apk` in the compatibility checkout |
| Bytes | 72514361 |
| SHA256 | `8188318b6291d556aa0c273fc5c54ee48bb0e3964ff021ca083fcdc233acfdb5` |
| Native entries | Eight, uncompressed, all ZIP data offsets divisible by16384 |
| 64-bit Realm/Tor LOAD alignments |16384 on arm64-v8a and x86_64 |
| 32-bit information | Realm16384; Tor4096, recorded separately |
| SDK Build Tools36.0.0 zipalign | `-c -P 16 -v 4` exit0, Verification successful |
| Optional Suite defined classes | Absent across all four production DEX files |

Read-only artifact evidence is in integration-checkout
`.scratch/07-compatibility-release-1/`: copied packaging receipt, static inventory,
summary and zipalign output. Hashes were independently rechecked against the
receipt. The64-bit RELRO ends have nonzero16KiB remainders, previously inspected
without overlap into separate writable data LOADs; no runtime defect follows
from the remainder alone. Signature-layout inspection finds no v1 signature
entries or APK signing-block magic; this is not an apksigner verification.
Normal distribution signing, AAB/generated APK compatibility and release-runtime
validation are not claimed. The October3 release and earlier debug inventory are
historical and cannot substitute for this artifact.

## Ordinary test Suite exclusion: historical failed incremental artifact

The no-init ordinary packaging run produced test APK1032894 bytes, SHA256
`e26c3f75f000da505af2f61798158df32bda75f588924e2072e7e458bdbbc89b`, matching
its root receipt. Across all three DEX files, actual class_def -> type_id ->
string_id descriptor parsing finds:

```
Lcrypto/crab/app/purl/CompatibilitySuite;
Lcrypto/crab/app/purl/CompatibilitySuite$FocusedRunner;
Lcrypto/crab/app/purl/CompatibilitySuite$FocusedRunner$1;
Lcrypto/crab/app/purl/CompatibilitySuite$$ExternalSyntheticBackport0;
```

Therefore ordinary Suite absence **failed for this exact incremental artifact**.
The build log records test javac/dex/merge UP-TO-DATE, despite no compatibility init
script. The normal source set's omission is insufficient to establish the APK's
contents. Root will preserve the unsigned receipt and run clean ordinary
androidTest compilation after the compatibility profiles, then bind a new DEX
inventory to that artifact. Do not run or accept this stale APK as an ordinary
Suite-isolation check. No broad AGP investigation or automatic cleanup framework
is selected; see [the runner guide](../process/local-testing.md).

## Focused runtime matrix

| Cell/check | Current disposition | Limit |
|---|---|---|
| API26/x86_64/4KiB regular1 | Refused before instrumentation: exit127, missing getconf | Copied prior connected XML is not this run's runtime evidence |
| API26/x86_64/4KiB regular2 | Failed before instrumentation: INSTALL_FAILED_ALREADY_EXISTS | Runner preinstall collided with AGP-owned install; initial auxv=4096 succeeded, no13-method pass |
| API26/x86_64/4KiB regular3 | Exact13 executed:10 passed,3 failed; no errors/skips | Clipboard fixture service construction, Safe Browsing setting mismatch, confirmed archive-child GET timeout; assistance unknown |
| API26/x86_64 native Tor3 | Exact1 executed/1 failed | Production dependency FileObserver(File) constructor requires API29; no positive authenticated control proof |
| 0.4.9.13 API36/x86_64 emulated16KiB regular3 | Exact13 passed | Userspace simulation over4KiB x86 base backing; assistance unknown, not physical ARM16KiB |
| 0.4.9.13 API36/x86_64 emulated16KiB native3 | Exact1 passed | Authenticated version0.4.9.13, DisableNetwork1/circuit0/request gate closed; no network readiness claim |
| 0.4.9.13.2 API26 regular4 | Exact13 executed:11 passed,2 failed; no errors/skips | Clipboard/OpenLink passed; Safe Browsing mismatch and confirmed archive-child GET timeout remain |
| 0.4.9.13.2 API26 native4 | Exact1 passed | Fresh995d0a... APK; authenticated native0.4.9.13, DisableNetwork1/circuit0/request gate closed |
| 0.4.9.13.2 simulated16KiB regular4 | Exact13 passed | APK995d0a..., actual64-bit x86_64/sysconf16384; assistance unknown |
| 0.4.9.13.2 simulated16KiB native4 | Exact1 passed | Authenticated native0.4.9.13, DisableNetwork1/circuit0/gate closed; userspace simulation |
| Candidate readiness1 | Environment failure before instrumentation | P036 isolated SDK lacked the normal AVD image; no fresh XML/runtime verdict |
| Candidate current-API36 readiness2 | Exact1 passed | Actual READY, discovered endpoint, Tor checks/recovery and lifecycle; WebView153 environment |
| Candidate controlled startup/transport/containment13 attempt1 | Exact13 executed:11 passed,2 failed | Real consent-button clicks failed the90% visibility precondition on inherited1400x560 display override; later assertions unreached |
| Candidate controlled13 normal-profile attempt2 | Exact13 passed | Actual720x1600/font1/411x914dp portrait; profile-only correction, no assertion/source change |
| Strict16KiB assistance OFF | Unavailable on current AGP installation engine | Strict/hook requests refused before build; pre/post observations cannot prove OFF continuity through instrumentation |
| Physical ARM/ARM64, including real16KiB | Unavailable | Advertised translated ARM ABI on x86_64 cannot fill physical cells |
| API26 enabled JavaScript inspected POST | Observed failure retained | Separate from the focused13 scripts-off matrix; no production repair selected |

Pending rows may be updated only from fresh final XML, exact selected identities,
app Os.sysconf/process/provider facts, artifact identities and cleanup receipts.
No zero/partial/skipped/stale/failed batch becomes a pass from Gradle exit0.
Root uses Intel-only hardware rendering and the existing guarded 5/6GiB memory,
512MiB swap, 6144MiB admission, reduced heaps/one worker and CPU300% limits.
Missing/failed cells remain explicit; completing the bounded investigation does
not claim universal device compatibility or authorize endless diagnostic repair.

## Old-dependency simulated16KiB regular3/native3 passes

Root evidence `.scratch/P-036-16k-regular-3/verified-result.json` records exact13
passes, XML UTC2026-10-08T09:26:27; native3 counterpart records exact1 pass at
09:28:43. Both retain app/src8f38c720... unchanged and debug APK SHA256
`1b3510c627b585c5128a63dedb533cf78d3caa8b574a1e6787778e2774b0ce46`,
using old dependency0.4.9.13. Guest fingerprint is
`google/sdk_gphone16k_x86_64/emu64xa16k:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`.
Guest getconf and target Os.sysconf both report16384; the actual process is64-bit
x86_64. Provider `com.google.android.webview`133.0.6943.137/code694313738 reports
all four observed features true. Assistance remains unknown on the emulated
userspace page-size interface; these are not strict or physical ARM16KiB passes.

Native log records authenticated0.4.9.13(git-8aa9ce2e4e3332ef), DisableNetwork1,
circuitEstablished0, requestGateClosed=true, directHits0 and controller STARTING.
This positive local-native proof does not establish network/circuit readiness.
Both runner exits0 and root reports owned cleanup/Intel rendering. Regular peak
5374947328 bytes, high counter1439, max/OOM/oom_kill0, minimum host5249MiB; native
peak5314478080, high/max/OOM/oom_kill0, minimum host5652MiB. Record the regular high-
water events rather than claiming none; no OOM follows from these counters.
The newly pinned maintenance release must be reverified with fresh artifact-bound
runs because its native bytes differ.

## API26 regular2 installation failure and bounded correction

`.scratch/P-036-api26-regular-2/runner-evidence/device-tests.log` lines 95–97
record AndroidTestRunner install refusal: `INSTALL_FAILED_ALREADY_EXISTS` after
the runner's successful preinstall. No instrumentation or13-method pass occurred.
Its initial page-interface JSON records missing getconf (127) and a successful
304-byte/64-bit auxv observation of4096. That shell-process interface receipt
does not fill the unexecuted app-process/page/provider assertions.

The scoped correction removes redundant preinstall, preserves the built APK
hash/environment/page gates and lets AGP install. The pre-AGP package dump is raw
prior/absent state, explicitly recorded as unknown/not-installed; assistance stays
unknown. Strict/hook requests now refuse before build because AGP installation
prevents this runner proving assistance-OFF continuity during instrumentation.
The unused runtime hook/JSON validator is removed. No install-hook workaround,
production manifest or assertion relaxation is selected. Root sequentially checks
the corrected runner/fake snapshot before another batch.

## API26 regular3: exact coverage, three explicit failures

Root's `.scratch/P-036-api26-regular-3/` records app/src SHA256
`124f3455bb6df553292f5ed0a59cc393aed90195b2ce0faa31ee6f2ce175b842`
before/after. Fresh XML timestamp `2026-10-08T01:29:34` records exactly13 selected
methods,10 passes,3 failures,0 errors and0 skips. Runner exit1 correctly refuses
a batch pass. The environment method passed with SDK26, actual64-bit x86_64
process and app sysconf4096, plus named provider `com.android.chrome` version
`69.0.3497.100` (349710067). PROXY_OVERRIDE and DOCUMENT_START_SCRIPT were false;
START_SAFE_BROWSING and SERVICE_WORKER_BASIC_USAGE were true. The latter are
feature support observations, not proofs that all related settings/behavior work.

The three failures have distinct bounded evidence:

- `CleaningActivityTest#clipboardAndOpenLinkRoutesAgreeWithEditorDefaults` failed
  at line170 before Activity launch/clipboard routing. `getSystemService` on the
  instrumentation thread constructed ClipboardManager's Handler without a Looper.
  Production ClipboardActivity acquires that service from its onCreate path on
  the UI thread. A proposed test-only correction acquires the same service using
  `instrumentation.runOnMainSync` and retains existing UI-thread reads/writes,
  restoration, exact URL assertions and deadlines. Root authorized that correction
  after this run; regular4 subsequently passed the unchanged clipboard/OpenLink
  assertions with the new acquisition ownership. Regular3 retains its historical
  failure/source identity; the clipboard route remains unmeasured in that receipt.
- `WebActivityJavaScriptTest#javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation`
  failed at line162 on Safe Browsing preference=true versus actual
  `WebSettings.getSafeBrowsingEnabled()`=false. The initial blocked-title load,
  JavaScript=false and DOM-storage=false assertions had passed. This was before
  reload/recreation, not a JavaScript toggle failure. Production configureViewer
  calls setSafeBrowsingEnabled with that preference; START_SAFE_BROWSING support
  alone does not explain the mismatch. Actual provider implementation cause and
  later lifecycle behavior remain unestablished; no assertion is weakened.
- `ArchiveSnapshotDeviceTest#touchCancelThenConfirmOpensExactUrlAndBackKeepsSnapshot`
  reached the actual separate child launch but timed out waiting for exact
  `GET /chosen?q=1&q=2` at line162. Selection/cancel no-connection checks and Direct
  confirmation succeeded. Later rendered-title, cookie, JavaScript and parent/back
  assertions were not reached. ArchiveOnlineActivity requires a fixed native route
  even for Direct; the coordinator refuses unsupported PROXY_OVERRIDE and its
  failure callback cancels pending navigation without automatic replay. Actual
  provider PROXY_OVERRIDE=false is a source-supported fail-closed explanation,
  but this receipt does not directly assert the child's route-failure reason.
  The GET fixture remains failed, with no production repair or pass substitution.

The10 actual passes include the environment, three other cleaner methods, both
Realm preservation/roundtrip methods, the two imported-snapshot resource/image
methods, and both controlled unsupported-provider paths. Their individual XML
passes do not rescue the three failed methods or make minimum-API viewer coverage
complete. Root reports owned cleanup, peak4599664640 bytes, memory high/max/OOM
counters0, and minimum host available5852MiB during the admitted run. There is no
OOM diagnosis from those observations. Strict assistance and physical ARM remain
unavailable. No additional provider/injection experiment or production repair is
selected.

## API26 enabled-script POST failure remains explicit

Earlier `.scratch/P-036-api26-js-diagnostic-1` recorded one executed method and
one failure, `javascriptOnExecutesScriptsAndPreservesPostBodyInspection`:
"Inspected POST did not reach the adapter". Its receipt records source identity
`1fc357eef45ead0ac630738a6e5906e4647f1eecd99d375e05fa728099b98aff`
before/after; it is retained historical runtime evidence, not a new pass under the
later frozen test sources. Actual Chrome69.0.3497.100 reported
DOCUMENT_START_SCRIPT=false and PROXY_OVERRIDE=false. GET/title/script execution
observations did not rescue the POST assertion. The diagnostic found the bridge
object/recordXhr function but upstream _open/_setRequestHeader/_send undefined
and app wrapper signatures false. Its same original send call returned; after the
original15s window XHR was sent/readyState4/status502/load=true and POST arrival
remained false. Callback receipts were present.

This locates a leading capture-installation problem before send-time body
correlation, but does not distinguish combined-script parse failure, upstream
early runtime failure or fallback injection lost on document replacement. A502
alone does not identify the production refusal branch. Provider age and missing
fetch-only Object.fromEntries are not demonstrated causes. Production repair,
provider replacement and further broad diagnostics are not selected. Preserve the
failure when closing P-036; there is no passing minimum-API enabled-script POST
claim.

## API26 native3: reachable dependency startup failure

Root's `.scratch/P-036-api26-native-3/verified-result.json` records exact1 native
method/1 failure, source8f38c720... unchanged and XML2026-10-08T09:23:43.
`NoSuchMethodError` identifies FileObserver(File) at dependency TorService line267.
Exact cached0.4.9.13 bytecode matches this direct call. The [official Android API](https://developer.android.com/reference/android/os/FileObserver)
adds File constructor at29; ordinary production binding reaches the same startup
worker on API26. AAR min24 does not provide the method. Preserve this real failure;
it is not a control/circuit readiness pass. Root reports cleanup, peak4258070528,
no high/max/OOM counter increments and minimum host6560MiB.

Exact published0.4.9.13.2 source/bytecode uses the API1 String constructor. Its
manifest and transitive versions match, but all four native library hashes differ.
Embedded Tor version remains0.4.9.13 and64-bit LOAD alignment remains16KiB;
these static facts do not establish candidate native/runtime compatibility.
Root authorized the bounded maintenance correction and the catalog now selects
0.4.9.13.2. The ticket records required native/controller/packaging checks. API26 native4 below is actual new evidence;
other candidate outcomes remain pending. Detailed read-only
JSON/source provenance is in `.scratch/07-tor-api26-analysis-1/`. Historical native3/simulated16KiB3 results retain the old dependency attribution;
the following native4 receipt is a separate candidate result.

## Maintenance release API26 native4: positive local control proof

Root's `.scratch/P-036-api26-native-4/verified-result.json` records exact1 selected
method/1 pass, no bad cases, runner exit0, XML UTC2026-10-08T09:45:31. Source
`8f38c7203cb3ad11d22d6666381b1ee5d2cedc72458986a55533e852526ccb55`
and catalog
`8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`
match before/after. Resolved Gradle cache AAR0.4.9.13.2 independently hashes to
`40be745450a8ecfaac8558950bf046f596d7ef6e88107f69334a8c4b6e7d14be`,
matching the previously inspected published candidate. The runtime debug APK is
SHA256`995d0a1237b6fed1b3ac8a02ba417ab43311b6a7c8e91cf3c91dff9e6b9a7e2f`.

Actual app SDK26/64-bit x86_64/sysconf4096 and Chrome69.0.3497.100 match this cell;
PROXY_OVERRIDE/DOCUMENT_START_SCRIPT remain false and START_SAFE_BROWSING/service-
worker features true. Native log records authenticated version0.4.9.13
(git-8aa9ce2e4e3332ef), DisableNetwork1, circuitEstablished0, requestGateClosed=true,
directHits0, controller STARTING and542ms. This positive control proof after the
constructor correction replaces no old failure receipt and does not establish
network/circuit readiness, old-provider support or strict/physical compatibility.

Root's build/JVM/lint checks passed (222 JVM tests/no bad cases;267 lint warnings).
Root reports Intel/owned cleanup; summary peak4813942784 bytes, high/max/OOM/
oom_kill0, minimum host6067MiB. Candidate simulated16KiB regular/native, current-API36 real readiness and controlled startup/gating, plus fresh
packaging and clean ordinary all-DEX Suite absence remain queued.

## Maintenance release API26 regular4:11 passes,2 retained failures

Root's `.scratch/P-036-api26-regular-4/verified-result.json` and fresh XML record
exactly13 selected methods at UTC2026-10-08T09:48:17:11 passes,2 failures,0 errors
and0 skips. `clipboardAndOpenLinkRoutesAgreeWithEditorDefaults` now passes with
the UI-thread service acquisition correction; regular3's historical fixture failure
remains separately recorded. Runner exit1 refuses overall batch acceptance.

The two actual failures remain unchanged: WebActivityJavaScriptTest line162 compares
Safe Browsing preference=true to WebSettings=false before reload/recreation, and
ArchiveSnapshotDeviceTest line162 times out on the confirmed child's exact GET
before later rendering/cookie/JavaScript/parent-back assertions. They remain failures
and unreached behavior; no provider repair, new diagnosis or assertion change is
selected. The independent earlier enabled-script POST failure also remains explicit.

Source8f38c720... and catalog8493ef... match before/after, with runtime debug APK
`995d0a1237b6fed1b3ac8a02ba417ab43311b6a7c8e91cf3c91dff9e6b9a7e2f`,
API26 x86_64/4096, same guest fingerprint and Chrome69 cell as native4. Build/JVM/
lint passed (222 JVM/no bad cases;267 lint warnings). Root reports Intel/owned
cleanup; summary peak3679539200 bytes, high/max/OOM/oom_kill0, minimum host5626MiB.
Candidate simulated16KiB regular/native, current-API36 readiness/controlled13 and
fresh packaging/clean ordinary Suite absence remain pending.

## Maintenance release simulated16KiB regular4/native4 passes

Root's `.scratch/P-036-16k-regular-4/verified-result.json` records exact13 passes,
no bad cases, runner exit0, XML UTC2026-10-08T10:42:53 after start10:39:58.673184.
The native4 counterpart records exact1 pass at10:45:13 after start10:43:22.884042.
Both preserve app/src8f38c720..., catalog8493ef... and runnerbc41bff4... identities;
receipts match before/after and runtime debug APK SHA256 is
`995d0a1237b6fed1b3ac8a02ba417ab43311b6a7c8e91cf3c91dff9e6b9a7e2f`.

Actual SDK36/64-bit x86_64 process sysconf16384 matches the cell. Guest/kernel
architecture is x86_64; fingerprint remains
`google/sdk_gphone16k_x86_64/emu64xa16k:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`.
Provider `com.google.android.webview`133.0.6943.137/code694313738 reports proxy,
document-start, Safe Browsing and service-worker features true. Assistance remains
unknown: these passes measure the emulated userspace interface over x86 backing,
not strict assistance OFF, hardware16KiB or physical ARM compatibility.

Native log records authenticated0.4.9.13(git-8aa9ce2e4e3332ef), DisableNetwork1,
circuitEstablished0, requestGateClosed=true, directHits0, controller STARTING and
1525ms. This is positive local execution/control proof with the maintenance
release; network-enabled controller/circuit readiness remains a distinct pending
check. Historical old-dependency passes remain separately attributed.

Both build/JVM/lint checks passed:222 JVM/no bad cases,267 lint warnings. Root
reports Intel/owned cleanup. Regular peak4721168384 bytes, high/max/OOM/oom_kill0,
minimum host5438MiB; native peak4573560832, same zero counters, minimum host5818MiB.
Current-API36 readiness1, controlled Tor13 and clean ordinary release/test APK
inventory remain pending. API26's two remaining failures and historical inspected-
POST failure are unchanged; this simulated cell does not rescue that provider.

## Maintenance release current-API36 native readiness2

Root's `.scratch/P-036-candidate-readiness-2/verified-result.json` records exact1
selected readiness method/1 pass, no bad cases, runner exit0, XML UTC2026-10-08T10:58:20
after start10:55:48.342139. Source8f38c720..., catalog8493ef... and runnerbc41bff4...
remain frozen; source/catalog receipts match before/after. This is the actual
network-enabled readiness fixture, separate from DisableNetwork1 local-control
compatibility proof and from the simulated16KiB environment.

`runner-evidence/probe-logcat.txt` records initialState=READY in12676ms, verified
literal discovered SOCKS port44927, SDK36/x86_64, WebView153.0.8010.36 and recognized
Tor-check response. Controlled DisableNetwork blocks requests; explicit Retry
recovers and the recovered Tor check succeeds. Viewer lifecycle=true, total22645ms.
These are measured controller/recovery/lifecycle outcomes, not every network-path,
anonymity or physical/page-policy guarantee. Build/JVM/lint passed (222 JVM/no bad
cases;267 warnings). Root reports Intel/owned cleanup; peak4944003072 bytes,
high/max/OOM/oom_kill0 and minimum host7382MiB.

Earlier `.scratch/P-036-candidate-readiness-1/runner-evidence/emulator.log` identifies
an invalid normal-image directory under the isolated P036 SDK and a broken AVD
system path. That attempt exited before instrumentation, with no fresh XML and no
runtime verdict. Any copied prior results are excluded. Root changed only ignored
readiness2 and the unused controlled supervisor's SDK view to the existing
`.scratch/P-035-emulator-update-1/sdk`, using `Medium_Phone_API_36.0`; production
source/catalog/runner and caps were unchanged. That environment change does not
relabel the separate simulated16KiB cells. Controlled Tor13, clean ordinary
release/test APK inventory and independent review remain pending. Original-main
P038/P039 combined validation belongs to its own source snapshot, not this frozen
compatibility checkout's222-test evidence.

## Current candidate APK preservation before remaining jobs/clean

Root's `.scratch/P-036-candidate-artifacts-before-clean-1/receipt.json` captures
current APK bytes at UTC2026-10-08T10:11:26.804084, with source8f38c720... and
catalog8493ef.... Preserved debug app:91791708 bytes, SHA256
`995d0a1237b6fed1b3ac8a02ba417ab43311b6a7c8e91cf3c91dff9e6b9a7e2f`.
Preserved compatibility test APK:1420953 bytes, SHA256
`71f40a59dcfd661e683a2c2b145b397781e53e006d36c58580250fa63a7a56f3`.
The original mtimes are retained in that receipt; the test APK mtime predates the
maintenance-release app build. This is contemporaneous preservation of current
artifacts after API26 regular4, not a retroactive observed test-APK hash for prior
runtime receipts. Do not infer the missing per-run hash observation from matching
source/catalog or unchanged build outputs. Earlier run/build evidence remains
separate; the later clean ordinary compilation/inventory is recorded below.

## Bounded completion requirements

Bind each remaining root-run regular/native cell to its own APK hashes, before/after
app/src identity, guest/image fingerprint and page model, SDK/ABI/process sysconf,
provider/features, exact selected XML and resource/renderer/cleanup receipt.
Regular cells require exactly13 actual methods; native requires exactly1 positive
authenticated version/DisableNetwork1/circuit0 method. Report every failure/skip/
unavailable result without inferring circuit readiness or filling physical ARM.
API26 regular4 records the clipboard correction's actual effect. It cannot
replace regular3's historical failure or erase the Safe Browsing, archive-child
and separate enabled-script POST limits.

After the compatibility profiles, root preserves the original unsigned-release
receipt/inventory, preserves a contemporaneous compatibility test-APK hash and
build/source/catalog provenance, then performs clean ordinary assembleRelease
and debug androidTest compilation with no compatibility init script. The retained
compatibility test-APK hash is a current observation, never a retroactive per-run
hash for earlier receipts. Keep that new build's log and fresh test APK size/SHA256
with source before/after. The no-init source configuration or successful assembly
alone cannot prove Suite absence. Inspect every classes*.dex definition by
class_defs -> type_ids -> string_ids and require no descriptor starting
`Lcrypto/crab/app/purl/CompatibilitySuite`, including nested/synthetic classes.
Record zero matches and the number/identity of inspected DEX files against the
exact fresh ordinary APK. Do not overwrite the earlier failing incremental APK
inventory or reuse its receipt to describe changed artifact bytes. This remains
artifact inspection, not ordinary instrumentation or release runtime verification.

The retained ignored `.scratch/07-compatibility-release-1/inventory.py` provides
that existing bounded DEX decoder. Its receipt currently points to older APK bytes,
so an ordinary clean-build inventory must use a fresh ignored evidence directory
and new receipt bound to the clean test APK, preserving the old evidence. Root
owns the build; the artifact reader performs no build/device/test operation. No
cleanup framework, AGP experiment or new dependency is needed.

## Candidate controlled13 attempt1: retained display-profile failure

Root's `.scratch/P-036-candidate-tor-regression-1/verified-result.json` records
exact13 selected methods,11 passed/2 failed, fresh XML UTC2026-10-08T11:01:42
(start10:58:43), unchanged source8f38c720.../catalog8493ef...,222 JVM/no bad cases
and267 lint warnings. Both failures occur in `TorStartupTest.launchViewer` line403
before later replay/recovery assertions: the real Espresso click on
`android.R.id.button2` (Continue with JavaScript) refuses its90% global-visible
rectangle precondition. The retained target is enabled/clickable/visible with
width560px, height96px and x272/y103; the click was not dispatched. This is an
observed consent-layout/click failure on that profile, not a passed Tor assertion.
The two affected methods are
`readyViewerDoesNotReplayPageOrInspectedPostAcrossResumeAndRecreation` and
`requestPausedBeforeCreationCannotCrossFailureAndRetry`.

Its `runner-evidence/device.txt` records physical720x1600, override1400x560,
density280. The P038 portrait4, font1-1 and tablet1 `window-restore.txt` receipts
also restore that1400x560 override; their wrappers preserve the prior override,
rather than establishing physical defaults. Portrait4/font1-1/tablet1 restore
font_scale1.0, but controlled1 does not capture its actual font_scale or rotation;
those values and the original creator of the override remain unknown. These
receipts support inherited nondefault display state, not a normal-phone verdict.
The root-owned selected-suite execution copy has SHA256
`03cd752ef63fa489eb117756ae417a83b8cfdb6f4f13441e05394011b6b1a94f`, distinct from
canonical runnerbc41bff4.... Root reports Intel/owned cleanup, peak5373517824 bytes,
high116/max/OOM0 and minimum host7380MiB. A separately retained normal-profile
retry sets720x1600/font1 and restores prior settings; assertions and production
source stay frozen. It cannot erase this failed receipt or establish accessibility
at every display size. The separate terminal result follows.

## Clean candidate unsigned release and ordinary test APK

Root's `.scratch/P-036-clean-package-3/receipt.json` records clean ordinary
packaging exit0 as UID1000, no emulator/distribution signing, and unchanged
source8f38c720.../catalog8493ef... before/after, UTC11:04:06–11:05:47.
Root reports peak2402537472 bytes and high/max/OOM0. Earlier package2 failed
before build with `Failed to connect to bus: Operation not permitted`; its existing
output files are not fresh package2 results. Package3 has its own receipt.

Read-only inspection uses only the preserved copies in integration-checkout
`.scratch/07-compatibility-release-2/`, not changing build-output paths:

| Artifact | Bytes | SHA256 | Defined-DEX Suite outcome |
|---|---:|---|---|
| app-release-unsigned.apk |72532409|`d95f277d37eafc5e2bd7a009c746049c37de0997ac169701f033bd5f57559021`|Absent across four DEX files/10888 class definitions|
| ordinary app-debug-androidTest.apk |1031598|`54f922a517f6a48af01ce170998d359dea7a7392565feb88b9847ed9e63bc2b6`|Absent across three DEX files/3236 class definitions|

Copy hashes independently match the packaging receipt and retained inventory.
Every DEX class_def descriptor was inspected, including nested/synthetic Suite
prefixes. The clean ordinary absence now passes for this exact APK; the historical
incremental absence failure remains above. Neither APK was runtime-tested by this
artifact inspection. SDK Build Tools36.0.0 aapt2 records release package
crypto.crab.app.purl/versionCode9/versionName1.1.1, minimum26/target36 and manifest
compile37; normal test package crypto.crab.app.purl.test also minimum26/target36.
The release contains arm64-v8a/armeabi-v7a/x86/x86_64 libraries, eight uncompressed
entries, all ZIP data offsets divisible by16384. `zipalign -c -P 16 -v 4` exits0
with Verification successful. All four64-bit Realm/Tor LOAD alignments are16384;
32-bit Realm LOAD alignment16384 and Tor4096 remain separately recorded. Nonzero
RELRO end remainders do not establish a runtime defect or strict-policy pass.

Each of the four release Tor native entries exactly matches the resolved
0.4.9.13.2 AAR SHA256
`40be745450a8ecfaac8558950bf046f596d7ef6e88107f69334a8c4b6e7d14be`; each Realm
entry matches resolved10.19.0 AAR SHA256
`2a54afec5cdf79240037707accbf1b964ee06290b83fc1ed1748352d3faebc58`.
The release has no v1 signature entries or APK signing-block magic; the normal
test APK has signing-block magic. These are static layout observations, not
apksigner verification or distribution-signing approval. Full badging, zipalign,
ELF/ZIP/DEX/native-provenance facts and saved-copy paths are retained in
`release-badging.txt`, `normal-test-badging.txt`, `release-zipalign.txt`,
`artifact-inventory.json` and `summary.json`. This artifact evidence does not fill
release runtime, AAB/generated APK, strict assistance-OFF or physical ARM cells.

## Candidate controlled13 attempt2: explicit normal-profile pass

Root's `.scratch/P-036-candidate-tor-regression-2/verified-result.json` records
exact13/13 passes, fresh XML UTC2026-10-08T11:09:47 after start11:06:13.839737,
unchanged source8f38c720.../catalog8493ef...,222 JVM/no bad cases and build/lint
passes with267 warnings. The selected methods are TorStartupTest6,
TorTransportTest1 and TorContainmentFallbackTest6. Actual `profile-test.txt`
records720x1600, density280, font_scale1.0,411x914dp portrait/API36/x86_64. The
root-owned profile/selector execution copy SHA256 is
`a59e0f09f96b551f101bb5f4e7fec5ccf9eba33578a38c53ae98dcd03603d818`, distinct from
canonicalbc41bff4... and attempt1 selector03cd752e.... Source, dependency,
assertions and resource caps are unchanged; no production or test-click bypass
was applied. This is the bounded controlled readiness/retry/gating/transport
regression pass under that normal profile.

`profile-before.txt` and `profile-restore.txt` both record override1400x560 and
font_scale2.0. They establish attempt2's actual preservation, not attempt1's
uncaptured font value or who originally created that profile. Attempt1 remains
11 passes/2 real consent-button failures. Root reports Google(Intel)/Mesa IrisXe
rendering and owned stopped-emulator/settings restoration, peak5373894656 bytes,
high33/max/OOM0 and minimum host6834MiB. Controlled tests do not establish all
network-path privacy, release runtime, strict16KiB assistance OFF or physical ARM
compatibility. API26's two viewer failures and inspected-POST failure remain.

## Review and completion

All selected root runtime/build/artifact checks now have terminal outcomes.
The bounded implementer correction check confirmed that artifact identities,
selected outcomes and unsupported claims remain separated, with executable
freezes unchanged. Fresh-context Astra/high review and integration remain
completion steps.
Fresh clean release/ordinary test-APK inspection is recorded above. Keep
failures/unavailable strict/hardware cells in the final record.
This work includes the explicitly authorized catalog maintenance correction to
tor-android0.4.9.13.2 and the scoped test/runner fixes. Production Java, SPEC,
schema, ABI/minimum-API policy and release version were not changed.


## Independent review and local integration

Fresh `/root/compatibility_implementation_review` ran Astra/high without inherited
conversation and returned APPROVE, no blockers or unresolved required checks.
It verified the full reviewed patch9f1f3df9...,361 source-manifest and33 evidence
entries, raw exact XML identities, preserved APK hashes and actual defined-class
Suite absence. Its read-only helper checks passed12 page-size and18 health cases
plus Bash syntax. Physical/strict/release-runtime gaps and real API26 failures
remain explicit outcomes, not passes.

Local squash `d532a45` preserves all reviewed source/configuration/script bytes
and prior P038/P039 changes. The combined14ab4ac2... source/catalog8493ef... build
passed debug/ordinary-test assembly,229 JVM tests and lint0errors/262warnings.
Build validation is not new runtime evidence. No push or distribution signing.
