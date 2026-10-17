# Production I2P rework status

Latest verdict: [round5 APPROVE](round-5.md), with no blocking findings or required
review checks missing. [Final reviewed-phone PASS295.843s](phone-final.md) completes
current ordinary installation, real page/background/fresh-Start/Stop verification
and exact saved identity/names preservation. Selected production I2P work is complete.
Earlier rounds/artifacts below are historical. SPEC remains unchanged:
`3bcd678c02dd29bd81b2d61049a0b9248ee398ec3549f3728e3860982a558d75`.

Ignored evidence root: `.scratch/i2p-production-integration-2026-10-16/`.

## Current ordinary implementation

- HTTP80 and HTTPS443 are enabled. The exact80/443 implementation exercised by
  the owned verification APK is now ordinary source. Standard platform trust,
  hostname checks, throwing destination DNS, exact native/renderer leases,
  resource clocks and no-retry/no-fallback rules remain. Other ports refuse before
  lookup/options/connect. Interim HTTPS-unavailable text is removed in all locales.
- I2P now explicitly selects admitted manual HTTP/HTTPS redirects in the shared
  helper. Executing/selected I2P clients keep automatic follow-up/retry disabled;
  Direct/Tor retain their selected-client policy. Every hop still requires current
  destination/generation/native-lease admission and final GET retained delivery.
  The corrected full phone flow and independent receipts pass below.
- Authenticated finite startup phases appear in strip and Details in all four
  locales. Unknown/stale observations confer no readiness. Actual current native
  lease remains required; elapsed is not live-announced and Cancel stays reachable.
- Returning after terminal retirement retains a read-only snapshot display and
  specific cause, with no run/route/load authority. Pending/blocked retirement
  cannot offer replacement Start. Cause-null closed-owner observations keep the
  original explicit-compatible-join path and clear the stale cached route. Actual
  multi-display shared-owner composition now passes in the scoped emulator cell below.

## Latest ordinary build and packaging

Current: clean ordinary debug/test, all1042 JVM methods, lint and unsigned release
PASS3m4s after the manual-redirect correction. Actual packaging checks pass in
`review/ordinary-redirect-final-packaging.json`; fixture trust/metadata/labels and
diagnostic definitions are excluded. Debug is `ac63fc...16485c`; unsigned release
is `0c83d9...096217`. Full hashes and scoped phone results are below.

Earlier ordinary builds retained for comparison:

- `review/ordinary-https-enabled-build.log`: clean debug/test, JVM/lint and unsigned
  release PASS3m7s after HTTPS activation.
- `review/ordinary-https-return-preservation-build.log`: final return-preservation
  source,1040 JVM methods (zero failures/errors/skips), debug/test, lint and unsigned
  release PASS2m3s.
- `review/ordinary-https-final-packaging.json`: actual DEX/resources/manifests exclude
  fixture CA/label/metadata, attach agent and diagnostic definitions; retain private
  I2P Activity/Service and four guard ABIs. Release is non-debuggable.
  Debug SHA256 `5f72df0e9713a125eab75d9bc7c27ce03fe9424ae53c073e779c6fa68c543616`;
  unsigned release `0efc62d76db10e10b57ce9308d94b2a5c38b15bdcb59ad9a0c03aad3725421b1`.
  Four-ABI packaging is not four-ABI runtime proof.

## Actual phone functionality

Nokia G60 5G: API34/arm64/4096-byte pages, WebView154.0.8037.106.

- `phone/owned-tls-7/result.txt`: full controlled TLS method PASS111.165s. Named
  and b32 adapter HTTPS, exact UTF-8 POST, named and b32 native WSS, wrong-host and
  untrusted-root refusal in both paths, zero native-path adapter calls, retained
  healthy route, original worker/native/writer retirement, identity preservation
  and naming/preference cleanup all pass.
- `phone/owned-tls-7/receipt-check.json` independently verifies five valid TLS
  handshakes, two main responses, exact16-byte body hash/echo and two upgrades.
  Each bad endpoint receives two attempts and zero HTTP/upgrade payloads. Original
  receipts, wrapper log and runtime facts are copied beside the result. This is
  explicit fixture-CA trust with normal chain/hostname checks, not a public
  default-trust .i2p certificate claim. Ordinary/release APKs exclude that CA.
- `phone/ordinary-https-integration/result.txt`:17 methods,16 pass/one stale local
  fixture fails. Both actual lifetime methods pass, including the full public-page
  background/return/new-generation-ready/empty-renderer/no-replay/final-Stop flow
  with original Binder/kernel/writer/naming/native barriers and unchanged identity.
  Both logging checks and unavailable-Tor/no-direct-fallback check pass.
- The failed local global-Tor fixture confirmed Start on a valid b32 destination
  but assumed naming must refuse. Correct production preparation became active.
  It now positively selects a name absent from the accepted bounded snapshot,
  without mutation, retaining all no-I2P-start/no-actual-Tor/recreation assertions.
  `review/local-entry-unmapped-fixture-build.log` compile/lint PASS43s;
  `phone/ordinary-https-local-fixed/result.txt` all12 local methods PASS12.616s,
  including HTTPS requiring explicit Start/Load, four-locale stages and Details.
- `phone/guard-main-2/` and `phone/guard-worker-2/`: actual original-incarnation
  process/thread/exec controls pass. Main creates/reaps native children and gets
  ENOENT for absent-path exec; worker NoNewPrivs1/seccomp2 rejects process clone,
  exec and thread-side clone with EPERM while ordinary native threads work. Android's
  own clone3 trap is isolated in the baseline child and not attributed to pURL.
- `phone/lifetime-1/unclaimed.txt` and later ordinary batch: actual10s unclaimed
  watchdog, Binder death/kernel retirement, no auto-recreation/router work and
  preserved identity pass. This is not active startup/session-deadline proof.

## Failed evidence retained and corrected causes

Earlier logs remain unchanged; green follow-ups do not erase them.

- TLS attempt1 reached real443 streams but failed before handshake, with its first
  exception hidden by close_notify. Attempt2 was keyguard-blocked. Attempt3 lost
  its owner amid recorded pointer input before TLS.
- Attempts4/5 proved adapter/body/named-WSS positives but falsely failed the next
  b32 WSS: old asynchronous callbacks overwrote a global result. Attempt5 reproduced
  before the longer60s endpoint timeout, disproving the initial timeout inference.
  Per-operation captured state/socket closure fixes this; attempt7's dual independent
  upgrades and complete controls pass. Attempt6 separately hit an I2P connect timeout
  before TLS against the live endpoint; attempt7 was a new explicit Start/Load.
- Background attempt1 reproduced lost cause text. Attempt2 exposed a helper reading
  the retired preparation before async fresh-Start admission; the helper now waits
  for a new real owner. Attempt3 exposed an incorrect zero-counter assumption;
  the counter stays cumulative through preparation. The revised unchanged-counter
  plus actual-empty-renderer and independent no-request assertions pass in the
  ordinary batch. A bounded JDI stack read is preserved in `phone/lifetime-3/`;
  selected threads were resumed and the exact temporary forward removed.
- Initial native main control failed on Android's clone3 TRAP; corrected controls
  above pass. Worker attempt1 had no worker and is not a pass.
- Endpoints2/3/4 had no successful exchange;5 lacked its host class after clean;
 6 exited93 without the old callback identifying its wire cause. Do not infer a
  byte-limit pass. Frozen host classes now survive app clean/profile builds.
- `review/runner-regressions-after-round-1-host.log`:57 mocked runner regressions
  pass after sandbox bus failure; this is not runtime evidence. A later real
  lifetime runner stopped during build for missing local Go path, with no emulator;
  explicit-path bounded builds then passed. Memory guard was not bypassed.
- The earlier42-method batch and12 unattributed NativeFormForwarding failures remain
  preserved; no all-green broad preservation suite is claimed.
  `review/broader-failure-triage.json` preserves all12 first failures and separates
  source-supported archive-lease/coordinator fixture mismatches from unresolved
  lifecycle/UI cases; this read-only triage is not a current runtime pass.

## Remaining acceptance and review

Reuse existing accepted fixtures/evidence; no benchmarks are selected.

- Actual composed DNS hints now have positive-controlled evidence in the scoped
  API36/x86_64/4KiB/WebView133 cell; see the latest result below. Unavailable and
  retired renderers execute no fabricated hints. Other DNS paths remain unverified.
- Parent-loss/independent active-deadline retirement with no replay. Actual
  shared visible-owner close/return/join/Stop now passes in the scoped cell below. Actual emulator network loss/replacement and
  screen-off retirement now pass in the scoped cell recorded below.
- One actual interrupted netDb write and production read-only refusal now pass,
  preserving authoritative identity/configuration/naming and the damaged cache.
  Other interruption types are unclaimed. Independent aggregate peer/reseed
  byte-fence/overshoot/retirement coupling remains required.
- Attribution of earlier mixed-batch failures remains scoped; current nine-method
  Direct/Tor/archive preservation and full I2P form/GET-redirect flow now pass.
  Do not claim all historical failures are repaired.
- Remove marked temporary host-only TLS/wire diagnostics at cleanup, verify clean
  ordinary artifacts, then fresh-context Astra/high review of the actual full diff.

## Current device and artifact state

The phone now has corrected ordinary APK `ac63fc...16485c`, installed with
install-r and no data clear. Full I2P TLS/body/native-form/redirect and nine-method
current preservation checks pass on its recorded cell. Existing identity, naming
and preferences are preserved. The phone is disconnected for disposable-emulator
checks. Only pURL is authorized; no physical
Wi-Fi/lock/global setting is changed.

Current outputs are clean ordinary debug/test and unsigned release artifacts after
the redirect correction. Actual DEX/resources/manifests exclude fixture trust,
metadata, labels and diagnostic definitions. Immutable latest ordinary main/test
APKs are in `ordinary-redirect-final/`; the completed fixture is retired. The
phone has this corrected ordinary build and its focused preservation suite passes;
data and identity are preserved.

## Functional-check implementation

- `I2pAdverseDeviceTest` and `--i2p-adverse` select exactly two disposable-emulator
  cases. Before global commands the test requires API36/x86_64/64-bit/4096/qemu,
  unsecured keyguard and initially enabled Wi-Fi. Both now pass as recorded below.
- `I2pOwnedTlsDeviceTest` selects one combined method: actual adapter/native TLS,
  wrong-host/untrusted-root refusals, viewer-specific scripts-off transition on
  the same generation, default/declined/accepted native form submission, exact
  endpoint body/count receipts and intercepted GET redirect without refetch.
  Existing TLS positives do not establish the unfinished form assertions.
- The host fixture requires all three current signed nonempty incoming LeaseSets
  before readiness and uses fresh synthetic destination/CA identities for a new
  batch. Local LeaseSet proof does not claim floodfill publication acknowledgement.
  Only positively validated public RouterInfos seed its owned cache; Android
  identity/naming/private data is never copied.
- Both runner modes retain the resource/device/health/cleanup guards and use a
  disposable read-only disk overlay and virtual-Ethernet capture. All60 earlier
  runner mocks pass200.495s; two later combined-TLS selection/refusal mocks pass.
  Mocks and builds are not Android runtime evidence.

## Next review packet scope

Include modified pre-existing `I2pRouteConnectorTest.java`, omitted from the first
executable manifest. Its exact pre-task baseline SHA256
`42ba06b5539a5d37c3de320d33b0fdcf1106f8e349611519661415723bfff4f5`
was recovered from matching preserved copies and added to task preimages. Preserve
unrelated staged-map differences. Include the actual rework diff since round1 and
its new source/resources/tests; original round1 inputs stay unchanged.


## Latest actual emulator progress (2026-10-17)

- User disconnected USB; no physical device is attached. `adverse-1/results` has
  exactly two passes, no failure/error/skip: actual Wi-Fi loss/replacement85.392s
  and screen-off65.277s. XML SHA256bf02d56c6c5c89bdcb81e02acd9ce2f4c9b3df4db8d3967abc7f5446b35b2076.
  Original process/native/writer/naming barriers, identity and no restart/replay
  are asserted. Actual provider133.0.6943.137; not the earlier phone154 cell.
  Build/JVM/lint PASS38s, connected PASS4m5s, runner exit0 and emulator stopped.
  This is screen-off/inactive coverage, not a secure-PIN experiment.
- `owned-forms-1/results`: TLS PASS109.877s, separate forms FAIL94.054s before
  loading its initial form. Original exception is SOCKS connect timeout; owned
  responder accepts a443 stream but no TLS/HTTP payload on that attempt. Failed
  XML/APKs/source and independent receipts are preserved. No consent/body result
  follows, and no production timeout/trust/transport change is made.
- Reassessment selects one combined method: validated TLS/WSS/negative controls,
  actual I2P viewer-specific scripts-off choice with unchanged cumulative counter
  and same generation/lease, then all original native form/redirect assertions.
  `review/owned-forms-combined-build-1.log` compile/lint PASS48s;
  `review/owned-forms-combined-runner.log` two focused selection/refusal mocks PASS.
  No new combined runtime success is claimed yet. The completed batch's owned
  endpoint was explicitly stopped (terminal143), and a fresh bounded responder
  is starting. Owned-TLS mode now requires exactly this one combined method and
  uses the disposable disk overlay/capture.

Remaining: composed DNS observations, parent loss/active deadlines, multi-visible
owners, interrupted upstream writes/admission, aggregate byte-fence coupling,
forms/redirect completion and final fresh independent review. Earlier remaining
lists are historical where superseded by the actual results above.

## Later combined TLS/forms attempts (2026-10-17)

- `owned-forms-combined-1`: FAIL95.027s before the initial page; same SOCKS
  connect timeout, no endpoint receipts. This contradicts the second-cold-
  generation-only hypothesis. Fresh endpoint identities and actual incoming-
  LeaseSet admission are selected as fixture corrections, without changing
  production timeouts, retry policy, certificate verification or route limits.
- `owned-fresh-1`: FAIL164.176s after all TLS/body/WSS/negative checks, at the
  first form touch. The helper accepted a stale page/title before actual form
  response. It now requires a distinct production page token, matching address,
  actual response/finish and LOADED outcome before input, then visual/layout
  completion and a target inside the real visible pURL window. Android's targeted
  UID input guard stays enabled.
- `owned-fresh-2`: FAIL158.828s after actual form delivery, at window focus.
  Saved final-windows and current-boot event logs show system/SystemUI ANR dialogs
  stealing focus; final-lastanr incorrectly says none. No native form submission
  assertion ran. These failures remain preserved, not relabeled as passes or
  attributed to a demonstrated production form defect. Do not repeat emulator
  tuning for this UI check; use the authorized unlocked phone. Focus is polled
  within the existing finite window, never bypassed or injected into another UID.

The independent review remains REWORK. No final form/redirect, DNS, parent-loss,
active-deadline, multi-owner, interrupted-write or aggregate-byte-fence acceptance
is inferred from the passing TLS/adverse component evidence.

## Phone native forms and redirect correction

- `phone/owned-forms-1`: full method FAIL284.091s at GET redirect completion.
  Actual prior TLS/body/WSS/certificate controls, default/declined refusal and
  consented native POST pass. Independent receipt verification accepts all those
  exact counts/bytes; its only error is the missing final response. The raw
  verifier remains accepted=false. Router identity hashes match before install,
  after install/test and ordinary restoration; data is not cleared.
- Source identifies the redirect mismatch: I2P's selected client disables engine
  follow-ups, and the shared helper interpreted those flags as disabling manual
  traversal too. The new explicit manual policy separates these decisions while
  keeping automatic redirects/retries and all existing admission guards disabled
  or enforced as appropriate. Existing Direct/Tor policy is unchanged.
- All21 `RedirectAdmissionWireTest` methods pass, including exactly two manually
  admitted exchanges with engine flags disabled, refused-hop zero DNS/wire and
  existing disabled-client behavior. Corrected fixture-profile app/test assembly
  and lint PASS1m18s. `phone/owned-forms-2` is the active full-flow rerun against
  the same confirmed-live finite endpoint, with a separate receipt baseline.
- `I2pDnsDeviceTest` and strict `--i2p-dns` are prepared, not runtime-proven.
  Corrected ordinary app/test assembly and lint PASS46s; both focused selection
  mocks pass8.470s after preserving their first one-case duplicate-mutation error.
  It requires actual I2P generations/current leases, effective scripts-off/on,
  synthetic exact-name hints, Direct engine controls and bracketing calibrations.
  Unavailable/retired renderers execute no fabricated cells. Actual terminal PCAP
  positives and clock attribution remain required; no containment claim follows.

## Corrected full phone flow and clean ordinary artifacts

- `phone/owned-forms-2/result.txt`: exact full method PASS231.961s. All TLS,
  UTF-8/native-form body, default/declined/accepted consent, GET redirect final
  address and original worker/native/writer retirement assertions pass.
- Its independent `receipt-check.json` is accepted=true: exactly one redirect and
  one final response (no display refetch), both exact POST bodies once, no
  unconsented/declined or bad-certificate application payload. Selected receipt
  SHA256 `a6f54a38cb5bec7304483d9b650024469e7e7755145592d57271a5235457666a`;
  the cumulative raw receipt file and explicit boundary are preserved separately.
  Exact phone identity hashes match before/after test and ordinary restoration;
  accepted naming/preferences cleanup is asserted. This remains fixture-CA TLS
  with normal verification, not a public default-root/all-device claim.
- `review/ordinary-manual-redirect-clean-build.log`: clean ordinary debug/test,
  all1042 JVM methods with zero failure/error/skip, lint and unsigned release
  PASS3m4s. `review/ordinary-redirect-final-packaging.json` checks actual exclusion,
  private service/activity, four native guard ABIs and non-debuggable release.
  Debug SHA256 `ac63fc7f6fffca28edf93ef378ebbc88bf65a64540dbf4b50aed8711de16485c`;
  unsigned release `0c83d9682c00e7cd6c6e9dea8595e44220c66b3ec408c0dcb19a2e4d9b096217`.
- The owned endpoint is explicitly stopped (terminal143). The existing exact
  nine-method `P052PreservationSuite` is now running on the corrected ordinary
  phone build; no success is inferred before every actual child result.

Forms/GET-redirect completion is now supported in this scoped phone cell. Actual
DNS packet attribution, parent loss/active deadlines, multi-owner UI, interrupted
upstream writes/recovery and aggregate byte-fence coupling still remain before
fresh independent review. No goal completion is claimed.

**Current ordinary preservation result.** phone/ordinary-redirect-preservation
passes all nine exact unique existing P052PreservationSuite children in16.588s
on the Nokia API34/arm64/4096/WebView154 cell. Raw result, selector and exact
case admission are preserved; identity hashes match. The corrected ordinary
ac63fc...16485c main/test are installed, without fixture trust/data clear. This
provides scoped current Direct/Tor/archive/JS/form/recovery/stale-client evidence;
it does not relabel the12 historical failures or establish a native circuit.
Phone unplug is requested for the remaining real-I2P DNS packet observation.

**Runner regression closure.** All64 existing/current mocked runner checks PASS
218.189s (`review/runner-regressions-dns-all.log`), including exact DNS selection,
read-only capture and refusal cases. No real emulator starts in these mocks.
All owned endpoints/build/test processes are terminal. The next runtime action
requires phone disconnection; the ordinary phone build remains installed.


## Actual DNS runtime and observer limitation

The phone is disconnected, with ordinary ac63fc...16485c preserved. Both actual
DNS methods pass: dns-1 in166.669s and dns-2 in139.850s, API36/x86_64/4096/WebView133.
Four document/settings/lease cells, real generations and retirement are supported.
Both virtual-Ethernet captures miss resolver calibrations and Direct controls;
DNS interpretation is inconclusive. The legacy WiFi option did not fix capture
and is removed. No containment or final acceptance follows. Both emulators have
stopped, with no owned endpoint remaining. The next narrow observer must prove
its controls before another actual run.


## Admitted actual DNS result and next functional check

`dns-6` exact method PASS286.738s, API36/x86_64/4096/WebView133. The independent
owned Netsim UDP53 send observer records all28 complete successful sends, with
both resolver calibrations and both Direct engine controls positive. All three
ordinary/onion/I2P hints produce A/AAAA in actual I2P scripts-off and scripts-on
cells. Clock attribution, healthy EOF, process ownership, source/APKs and original
retirement are admitted. See [the scoped evidence](dns-observations.md). Earlier
missed/failed captures remain preserved. This measures a DNS limitation and grants
no universal/session protection result. The localized persistent notice now states
the measured limitation and keeps this session untested; its resource build is
running. Phone ordinary ac63fc...16485c remains preserved and disconnected.

The shared-owner fixture compiles; its first build rejected an incorrect static
Android API call, corrected to the actual ActivityManager instance. Two focused
selection/refusal mocks pass9.426s. The actual attempt refuses preflight at5596MiB
against6144MiB, starting no emulator. Keep the guard; this is no runtime pass.
The next required work remains actual shared-owner composition, parent loss/active
deadlines, interrupted upstream writes/admission and aggregate byte-fence coupling,
then cleanup/final ordinary verification and fresh Astra/high independent review.


## Shared owners and actual interrupted-write completion

- `shared-owners-4`: exact actual multi-display case PASS82.072s; XML
  `dbeb84fa170aabf62ed539a4f487a9a6704f0b729694abdb05c575be72cdbbfd`.
  Two current renderers share one real generation, closing one owner preserves
  the other, return requires explicit join, and shared Stop proves original
  retirement with no replay. A temporary trusted display uses creation-only
  permission; ordinary app admission/work follows its immediate drop. Identity,
  naming and preferences are preserved. All1045 JVM checks/build/lint pass.
- `write-fault-3` proves the opened/truncated real upstream netDb descriptor and
  original worker retirement, then exposes a replacement writer barrier stuck
  BLOCKED because state admission preceded provenance acquisition. It remains a
  failed full check, including its cleanup-masked error. No authority is waived.
- The correction commits the internal writer provenance only after verified old
  retirement/root identity, then strictly admits content before Router creation.
  State refusal uses fixed advisory bytes followed by nonreturning retirement;
  original Binder/kernel/writer/native proof is still required. No identity,
  configuration, naming or cache reset/repair is introduced.
- `write-fault-4`: full method PASS77.022s; XML
  `7ab620b7bdc0e508168793d6ab066d2483a08c79abbb8cfc86312ff16c2eb5d7`.
  Exact original writer/thread/FD evidence precedes the diagnostic worker fault.
  Both generations retire completely; production refuses unsafe reuse with the
  specific localized saved-state explanation, preserving all authoritative bytes
  and the interrupted cache. This is one cache-write edge, not power-loss or all
  upstream-write coverage. All1046 JVM checks/build/lint pass. Current tested
  ordinary debug SHA256
  `a278896a7e0b7a533620d2f1ac5c10c5d6ed31284ca57567fee11953de9b5474`.

All owned emulator/observer jobs are terminal. The phone stays disconnected on
ordinary ac63fc...16485c, with data preserved. Natural30-minute expiry fixture
compiles but is not run. Parent-loss and resource-fence plans in ignored evidence
are not implementations or results. Final cleanup, ordinary release/packaging
checks and fresh independent Astra/high review remain open.


**Parent loss completed.** parent-loss-1: original parent and worker disappear343ms after the host acknowledgement of genuine ready-route identities; no replacement appears during the following three seconds. Raw expected parent crash remains separate from the exact passing cold-admission method79.347s. Kernel retirement, no automatic generation/page, retained identity/names/root and explicit cold Start/retirement pass on ordinary API36/x86_64/4096/WebView133. Runner/build/all1046 JVM/lint pass, no hard/OOM events, owned emulator stopped. Aggregate byte-fence coupling and natural session expiry remain pending, followed by final packaging/independent review.


**Aggregate byte-fence completed.** byte-fence-2 exact method PASS323.506s, XMLd82914cf3365b1fe79c4d2cf1133761c6885befc610d714d1ede4a723f410394. Independent actual input/output both134221824 bytes with matching hashes; combined268443648 is8192 over the unchanged256MiB ceiling. The same installed ordinary budget triggers nonreturning private retirement during the final write; authenticated BYTE_LIMIT and all original Binder/kernel/writer/naming/native preparation barriers pass. This scoped lease/kernel-I/O composition does not establish an all-concurrency overshoot maximum, NTCP encryption or reseed TLS. The actual overshoot is disclosed here; localized Details now explains possible in-flight overshoot. No benchmark. All1046 JVM/build/lint pass; emulator stopped, no hard/OOM events. Phone reconnection is requested for natural expiry; final clean artifacts/runner checks and fresh independent review remain.


## Current handoff state: phone requested; final ordinary artifacts ready

Clean ordinary debug/test/all1046 JVM/lint/unsigned release PASS3m25s; all73 runner regressions PASS261.172s. Actual DEX excludes237 nonproduction primary classes/nested classes, diagnostic prefixes and host JDI classes; fixture trust/assets are absent, private component manifests and four native guard ABIs pass. Final debug50eae5a52fa6a880bf5d8414be4f4380e061d8fecb06e1fae00dcd3c2e126077; unsigned release4e8cfe0c48ba7d586a781c15aa6f23f71c49b2972393bdea304fe5c46db41ff1. Raw results/source/APKs are pinned in final-rework-artifacts. Both settled temporary TLS logs are removed; scoped diff check passes; SPEC unchanged. No emulator/observer/build/mock job remains.

The phone is requested, but the latest ADB check is empty. Existing ordinary ac63fc...16485c/data remain on it. On reconnection, run the prepared ignored `run-phone-session-expiry.py`: explicit original serial, install-r only, actual API34/arm64/4096 checks, before/after identity+naming hashes and one exact natural30-minute method (including actual five/one-minute warnings). It changes no phone setting and loads no page. The phone's existing identity hash must remain0aa23792fe0eb2eb1b5133dafb41bba78e44c4fa2cb1180b2d9cf35d7c8b8033. The long method is compiled, not yet run; do not report its success.

Then update actual evidence/packet, perform the brief implementer correction check and spawn a **new** fresh-context Astra/high reviewer per reviewer-prompt.md (do not reuse round1 or add a pre-review agent). The original97-file reviewed snapshot was reconstructed from its exact patch/baselines and every hash verified. Current125-file executable/resource patch and the separate diff since round1 are prepared in ignored review/, but are not a second review result. Independent review1 remains REWORK; goal completion remains open.


**Phone natural expiry is now running.** ADB positively sees the original authorized phone. Install-r of final ordinary50eae5...26077 and test7e948101...72f7 succeeds; original identity0aa23792...8033 matches and before-install identity/naming digests are captured. The exact compiled natural-session method reaches full viewer readiness on actual API34/arm64-v8a/4096/WebView154.0.8037.106 and reports immutable expiry_elapsed_ms316342803. No page is loaded, no clock is shortened and no phone setting changes. Host session65818 remains live; evidence is phone/natural-session-1/. This is a running check, not a PASS.

Packet fidelity also verifies all125 current executable/resource hashes and unchanged reconstructed shared baselines. The actual29 DEX/native-library/AndroidManifest entry sets and bytes are identical between the latest actual a278896a...b5474 main and the final50eae5a5...26077 main; the intervening production delta is localized resource copy. review/final-runtime-artifact-comparison.json preserves the comparison. No fresh reviewer is dispatched until natural expiry/retirement and the brief implementer correction check complete.


## Natural expiry complete; independent review ready

phone/natural-session-1 exact method PASS1867.651s on final ordinary50eae5...26077, API34/arm64/4096/WebView154.0.8037.106. The actual30-minute wait and both warning labels pass. Original Binder/kernel retirement is observed91ms after fixed expiry316342803 while parent main cannot dispatch Stop, followed by every renderer/writer/naming/native barrier, specific limit message, explicit confirmation/Cancel without replay/replacement and unchanged identity/names/preferences. Raw result SHA2569bbf61407336066c61529ee56d44c44490ab076b7f3b324d75bd0f704a3bc7d3; host identity/naming hashes match before/after. Session65818 is terminal0. Phone use is released; no further device action is currently needed.

The brief implementer correction check is recorded in the ticket, with no new executable change. All125 source hashes and all29 actual DEX/native/manifest entries match their verified snapshots. The remaining step is a **new** fresh Astra/high independent review using the final packet; independent review1 remains REWORK until that new verdict.


## Independent round2 REWORK; first-use correction under verification

Fresh Astra/high `/root/i2p_review_round2` returns REWORK on frozen125-file
patch789f25ad...4760. Prior HTTPS/stage findings and supplied scoped evidence are
accepted. One P2 remains: first-use unchecked consent reaches RUN then has no
writer-v1 to retire, permanently retaining the shared native reservation. See
[round2](round-2.md). A read-only positive-absence observation now refuses before
any preparation/reservation with localized consent guidance. Private writer
barriers are unchanged. The focused two runner checks pass10.375s; actual
`--i2p-first-use` is building in local-test-TQ38u4hm. No runtime pass yet. The phone
is disconnected, ordinary50eae5...26077/data preserved; this correction has not
been installed there. Goal remains in progress pending runtime/final artifacts
and a new fresh independent review.


**Current:** first-use-2 PASS137.353s with original Direct/controlled-Tor native
leases, consented actual I2P Start/retirement and unchecked saved-identity reuse;
no Load/replay or names/preferences loss. Attempt1's missing fixture SOCKS proxy
remains a recorded failure. Clean ordinary final debug07a946d3...e9ba4/release
3c664abc...577c, all1046 JVM/lint, all75 runner regressions and actual packaging
exclusion pass; exact29 runtime code/native/manifest entries match the tested
main. Brief implementer correction check is recorded in the ticket. Review2
remains REWORK pending a new fresh Astra/high verdict. Phone reconnect requested
for final install-r and saved-identity verification; phone data are preserved.


## Round3 REWORK and mandatory reassessment

Fresh Astra/high `/root/i2p_review_round3` returns REWORK: first-use refusal is fixed,
but two visible confirmations can queue identity reads before either takes shared
naming admission, and the second callback can throw on main. Actual verdict is
[round3](round-3.md). Patching paused for the mandatory three-round reassessment,
recorded in the ticket before the next correction. Selected correction holds the
existing shared local-read admission synchronously across identity and naming,
removing the split Activity callbacks without a new lifetime/token protocol or
retirement relaxation. The extended real two-display test now holds original
executors with bounded test latches to exercise both local-read phases and joins
one active preparation before readiness, then retains existing lifecycle/Stop
coverage. Actual --i2p-shared-owners is building; no pass yet. Phone must stay
disconnected; the requested07a946d3...e9ba4 update is superseded and its ignored
wrapper disabled pending corrected final artifacts. No phone operation occurred.


## Current final unified-read snapshot: fresh review required

Both corrected actual methods PASS on unchanged sources/common APKs: extended
shared owner159.714s; first use144.612s. User-requested Luna6/high independently
verifies both XMLs/APKs/all126 source hashes and source fixes. Final clean ordinary
build/JVM/lint/unsigned release PASS3m42s, all1046 methods; existing75-method runner
PASS applies to byte-identical runner sources, not a new execution. Actual packaging
excludes238 diagnostic/test classes/trust fixtures. Final debug707cd41c...5813,
unsigned releasebd88532d...c5b0; both actual functional mains match all29 final
DEX/native/manifest entry sets/bytes. All jobs terminal; phone disconnected and
unchanged. Stop-between-read phases remains the documented untested read-only
caveat. Mandatory third-round reassessment and brief correction check are recorded.
A new fresh Astra/high review is the remaining gate; review3 remains REWORK.
