# Slice 60: general-file live transfer

Worktree branch: `codex/p060-general-file-transfer`, based on `4c144fa`.
This is slice work; the ticket-status/board workflow is not being run.

## Scope and flow

Send and receive any single file's bytes, without archive conversion or a kept
library item. Preserve specialized pURL previews as a separate option. Work in
order: investigation and implementation analysis, implementation, meaningful
verification, independent fresh-context **Astra/high and Luna/high in parallel**,
primary-agent verification of every code-backed finding, corrections/affected
checks/re-review, then integration after the review gate passes. No pre-review agent.
The earlier plan-only review does not substitute for this implementation gate.

## Limits and their authority

The user requested any single file in both directions and a configurable limit
with a recommendation. The local File limit setting accepts **1–2047 MiB** and
initially recommends **128 MiB**. Saving changes no running operation; preparation
and confirmation capture the effective value, and storage checks it before payload
acceptance. The native representational guard is **2,147,483,647 bytes**; the UI's
whole-MiB maximum is **2,146,435,072 bytes**. This guard preserves the upstream Go
client's deprecated `int` byte-count fields on 32-bit Android. It is an implementation
boundary, not a maximum imposed by the Wormhole protocol. The full UI range is not
an assertion that every device, disk or link can complete a transfer at its ceiling.

The old 16 MiB ceiling was selected pURL policy, shared with archive decoding.
The old aggregate 64 MiB budget was likewise an explicit application accounting
policy, not an Android or Wormhole restriction. No historical evidence establishes
why exactly those numbers were necessary. The upstream
[file-transfer specification](https://magic-wormhole.readthedocs.io/en/latest/file-transfer-protocol.html)
uses an integer file size; the inspected Go offer uses `int64`. Records are separate
from whole-file size; pURL still bounds each plaintext transit record to64 KiB.

Ordinary archive/package parsing, preview and library admission retain **16 MiB
per item and 64 MiB aggregate pending accounting**. Configurable transfer staging
uses a new versioned **8 GiB aggregate accounting profile**, including conservative
copy/IPC charges, not merely physical disk use or live RSS. Receive charge is
`L + (2*32768+1024)*ceil(L/32768)` plus fixed owners; sender charge is
`L + max(1,L) + max(1,L) + 128 MiB` plus small original owners. Both remain below
8 GiB at the representational ceiling, but unrelated pending decisions can still
prevent admission. No quota is released by cancellation or unverified retirement.
`StatFs` also requires available storage for the chosen stage plus32 MiB reserve;
this is a conservative admission check, not a reservation against other apps.

Journal versions1–10 preserve their original16 MiB/64 MiB recovery rules.
Version11 preserves its historical20 MiB/64 MiB profile; **version12** records the
configurable transfer profile. Ordinary non-transfer allocations have their own
64 MiB sublimit within the8 GiB total. Fixed native working allowance128 MiB and
Java metadata allowance64 MiB are cumulative logical producer budgets, not heap
allocations or measured RSS. They remain bounded separately from file length.

Small send sessions and specialized preview receives retain a five-minute absolute
deadline. Sends above16 MiB and general-file receives allow up to two hours;
60-second I/O inactivity and offer-decision bounds remain. Time and available
resources can therefore refuse a transfer below the configured maximum.

## Implementation analysis

The shipping receive path is `OwnedContentService.liveControl` →
`OwnedContentStore.admitIncoming` → static content classification, then typed
copy/preview. Its refusal branch destroys quarantine. A general-file receive mode
must therefore be captured before this branch. It retains the exact physically
closed, length/digest-verified receipt only after original transfer retirement;
it performs no package/HTML/MHT parsing, content preview, extraction or Keep.
Specialized mode keeps its format refusal. Storage/digest/close/retirement failure
blocks both modes. General mode works for malformed specialized-looking bytes too.

Outgoing provider input is read once into sealed owned staging through bounded
chunks; actual bytes determine length/digest. Missing/unsafe display names become
`shared-file.bin`; the user confirms the exact inert wire name, size and route.
No provider pathname becomes authority and no automatic provider reopen occurs.
Source read/close failures prevent publication or code creation. The client/service
use explicit mode values rather than treating null specialized review as generic
Send. Generic source kind is appended at ordinal17, preserving old IDs. Journal
v12 admits configurable transfer sources while earlier decoding retains its old rules;
recovery restores charges and kept items, not old transfer authority or replay.

The native sender previously allocated the entire file before its core call.
Its private bridge now reads the already sealed owned snapshot through one32KiB
buffer. Source EOF/digest/verified close must succeed before the core consumes an
ACK and before sender success. The original generation, native route, callbacks,
physical source and process retirement still bound the operation. Public
relay-only `SendFile` still snapshots untrusted input and is not used as a streaming
shortcut. Export separately uses the original owned-reader chunk protocol through
destination flush/close; it no longer allocates a full-file array in the UI.
Cancel/failed write or close preserves the pending decision and reports no save.
Export retains the existing generated destination name and never opens or installs it.

## Additional boundaries found during runtime verification

Android's physical `AndroidOwnedContentFiles.createPayload` still passed the old
`PENDING_LIMIT` to `PrivateHandle`. Its `write` refused bytes beyond64 MiB even
when the v12 ledger had admitted128 MiB. Device counters reproduced refusal at
**offset67,108,864**, while a separate128 MiB Python-to-host-Go transfer passed.
The file adapter now receives and enforces the **exact journaled reservation**;
ordinary payloads consequently keep their own smaller reservation ceiling too.

A failed inbound write also exposed a journal invariant gap: `abandonWrite` marked
the output tombstoned while `validateInbound` required that tombstone to agree with
the worker's cancelled state. Abandoning the original inbound output now atomically
marks its original worker retiring/cancelled and tombstones its operation before
one checkpoint. It grants no new actor, early quota release or successful receipt.
Tests exercise old and v12 failure cleanup with the original physical actors.

Large-file staging previously forced two journal checkpoints per16–32 KiB physical
write. V12 general/quarantine writers now retain a pre-admitted **at-most1 MiB
write intent** across small physical calls. Buffers remain16–32 KiB. Every call
still checks the same scope; crash/unknown writes retain the full reservation and
pending intent as uncertain. Returned partial writes, batch-boundary splits,
final digest/close, and journal checkpoint counts have regressions.

The raw socket wrapper also had a six-minute lifetime independent of the new
operation deadline. Its upper guard now covers the two-hour operation plus setup;
a constructor-level regression proves that both short and two-hour captured
cutoffs reach the socket wrapper unchanged. Original inactivity and cancellation
ownership remain in force.

The source process observer also had a fixed548-attempt allowance (512 chunks for
16 MiB plus36 controls/refusals). Code inspection showed that a128 MiB source
needs4096 chunks. Its original observer now derives the finite allowance from the
sealed source length; a JVM regression completes4132 observations, then proves
that exhaustion opens no additional process files.

A separate device failure at the first non-empty source read was a cgo panic:
the new byte array was embedded in a reader that also held Go pointers. A native
host C-boundary regression reproduces the same panic on that old allocation and
passes with a separate pointer-free32 KiB byte allocation. Only test sources
import the C-boundary helper; it does not enter production deliverycore dependencies.

At the resource-limited API30 cell, corrected128 MiB sending progressed beyond
118 MiB and receiving beyond82 MiB before the old test-only240/180-second waits
expired. Neither was a size refusal or a stalled stream. Large-file waits now allow
up to ten minutes, and their synthetic Go peer allows fifteen; small/specialized
five-minute product-deadline checks keep their original waits and assertions.
Byte/hash/ACK/export and actual retirement checks are unchanged. A failed timed
send also completed Activity/transport cleanup before the next case.

## Verification evidence (in progress)

- Four-ABI pinned Go1.26.9 native source build, debug app/test assembly, lint and
  **1311 JVM tests passed**. The portable Go `-race` suite passed, including the
  actual C-boundary regression and streaming128 MiB with bounded allocation,
  exact bytes/digest/close, error/cancel/surplus refusals and deadline checks.
- **API30 independent-client interoperability passed**, two focused device methods,
  zero failures/errors/skips, in `.scratch/local-test-jHB0PaV6`. Unmodified Python
  magic-wormhole0.24.0 received empty and128 MiB files selected through the actual
  Android document-picker entry. It sent empty, malformed17-byte, valid58-byte,
  16 MiB+1 and128 MiB files into general receive. Exact bytes/hash, ACK, peer exit,
  export and original native/storage retirement passed. The over-limit offer was
  disabled/declined before payload admission. No review or Keep was granted.
- The128 MiB fixture SHA-256 was
  `e6c6c52c24cfd829d5e3c78668fcd4fa00c4232f9edf162279308f936b06b148`.
  Preserved result XML and runner summary are under
  `.scratch/p060/validation/api30-independent/`.
- That API30 run used the slice-owned writable first-boot baseline,2 GiB/two guest
  cores, automatic graphics, host memory.high5 GiB/memory.max6 GiB,512 MiB swap
  ceiling and300% CPU cap. Peak cgroup memory5,371,850,752 bytes, memory.high1560,
  memory.max/OOM0, peak emulator RSS4,090,632 KiB. These are emulator-cell results,
  not proof of resource use on every phone or successful2 GiB transfers.
- A later UI correction gives a staged/selected file above its captured File limit
  an explicit instruction to increase File limit. Aggregate storage refusal keeps
  its separate cleanup advice. The document-picker test now also exercises a
  1 MiB+1 file at a1 MiB setting before raising the limit. Build/JVM/lint passed;
  current device validation must cover this newer UI assertion.
- The independent Python client and pinned Go host peer separately completed a
  full128 MiB file with identical SHA-256 and ACK
  (`.scratch/p060/host-independent-128.json`).
- Two API36 Direct attempts (`.scratch/local-test-CuI5SZTI`, requested2 GiB/two
  cores; `.scratch/local-test-5pFxTlrR`, established3 GiB/four-core profile) failed
  before transfer assertions because SystemUI/launcher ANR dialogs took window
  focus. The second runner's initial health gate passed, but its current-boot
  events then recorded a launcher input-dispatch ANR before instrumentation.
  All seven methods failed the original-Activity-focus precondition. No functional
  success is attributed to either run; original logs/screens/window/event evidence
  remain in their run directories. Host memory/CPU and ANR guards were retained.
- API30's full seven-method Direct run `.scratch/local-test-UCwvbUZH` completed
  with six passes and one test-assertion failure. Exact7-test XML and runner summary
  are preserved in `.scratch/p060/validation/api30-direct-before-text-correction/`.
  Original Direct bytes/pURL/Raw, decline/cancel/expiry/malformed, general receive/
  export through128 MiB, export failure/cancellation, Selected-post preview, and
  original native inactivity/absolute deadline assertions passed. The picker test
  confirmed FILE_LIMIT, no source item and no running transfer, then compared the
  ordinary resource space in "1 MiB" with the rendered nonbreaking unit space.
  Its expected text now passes through the existing `DisplayBreaks.text` helper;
  the complete error/remedy string assertion remains. No product behavior was
  changed to satisfy the assertion. This is not recorded as an all-green run.
- The next API36 guest uses480x960 pixels at200dpi (384x768dp), read-only warmed
  userdata, the established3072x4 profile and automatic graphics. The lower display
  load is a test-environment adjustment, not proof of the ANRs' cause; host and
  ANR guards remain unchanged.
- API36's adjusted-guest run `.scratch/local-test-Hele5MSe` entered real transfers,
  passed the original Direct case and the corrected picker-limit/empty-send steps,
  then was deliberately stopped while the128 MiB picker send was active to correct
  an insufficient test-session ceiling. This interrupted run is not a passing cell.
  Measured API30 full Direct time excluding that send was20m40s, and the independent
  picker case took4m5s; installation makes the old25-minute instrumentation cap
  insufficient. An interim45-minute instrumentation/60-minute scope replaced that
  ceiling; measured correction runs later required the60/75-minute budgets below.
  Host resource/ANR guards remained unchanged.
  An earlier `.scratch/local-test-vpvayc3H` completed its corrected build/checks,
  then exited143 before emulator startup; no cause or device result is attributed.
- **API36 full Direct matrix passed**, seven tests, zero failures/errors/skips,
  in `.scratch/local-test-ZcYg6kwg`. This includes the corrected picker-limit
  assertion, empty/128 MiB picker sends, general receive/export through128 MiB,
  original pURL/Raw and opaque behavior, cancellation/decline/expiry/malformed
  refusal, export failure/cancel preservation, Selected-post preview and original
  native inactivity/absolute expiry. Instrumentation Gradle elapsed25m52s confirms
  the former25-minute harness ceiling was too short. Exact XML, result metadata
  and summary are preserved in `.scratch/p060/validation/api36-direct/`.
  Peak cgroup memory5,372,628,992 bytes, memory.high2008, memory.max/OOM0,
  peak emulator RSS4,366,416 KiB. This establishes the stated emulator cell only.
- The first native-Tor selection `.scratch/local-test-0pn7eJ8p` was refused by
  the startup guard before instrumentation: events record SystemUI failing to
  complete startup, followed by a system input-dispatch ANR. No Tor test or app
  transfer ran, and this is not a native-Tor functional result. No guard was waived.
- A second API36 native-Tor selection `.scratch/local-test-NXThIuUu` was also
  refused before instrumentation: the later current-boot event check caught a
  SystemUI startup ANR after the initial input-health check had passed. Native-Tor
  validation therefore moves to the established API30 guest, while retaining the
  all-green current-Android Direct matrix and both refused-boot records. This does
  not establish native-Tor success on API36; no ANR guard or assertion was removed.
- API30 native-Tor attempt `.scratch/local-test-VbXRSDQm` was also refused before
  tests: the launcher had no focused window and the input dump retained the
  runner's MENU82 events at the failure. The runner previously injected MENU
  immediately after `sys.boot_completed`, before its readiness check. For the two
  owned live-transfer guests it now first runs the same read-only responsive-window/
  ANR check (45-second bound) before that first input; the original post-input
  check and later current-boot ANR event guard remain. All23 existing health-parser
  regressions, shell syntax and diff checks passed. This addresses the demonstrated
  no-window input ordering; it does not claim to explain every SystemUI startup ANR.
- API30 native-Tor run `.scratch/local-test-yAc9SwJj` passed both startup health
  checks and the later event guard, then executed both required methods. Both
  failed before file transfer at actual NativeBackend readiness: FAILED/TIMEOUT,
  control observed, native service/control/SOCKS listener published, ownership
  taken, engineFailed=false, and the existing90,000ms circuit-readiness deadline.
  Exact XML/logs and summary are preserved in
  `.scratch/p060/validation/api30-tor-readiness-failure/`. No128 MiB Tor transfer
  or original Tor route-loss assertion is claimed as passing.
- The historical baseline already records the native LiveDelivery readiness
  timeout in `docs/verification/P-053-debugger-resource-gate.md` under "Next native
  Tor adjacent run: failure discrimination and peer ordering". `TorController.java`
  and the pinned Tor dependency are unchanged from the slice base. An isolated
  host Tor0.4.9.16 probe with its own temporary data/configuration reached100%
  bootstrap in16.1s and stopped; this is network diagnostic evidence, not Android
  native readiness. Its first attempt used a rejected/nonregular `/dev/null`
  configuration and is discarded as a configuration failure, not network evidence.
- At the first implementation review, native-Tor validation was unresolved and
  prevented full acceptance. Both independent reviewers received all passing and
  failed evidence. Later correction results are recorded below; the gate remains
  open until required checks and verified findings are resolved. Transfer codes
  are not committed. The earlier plan-only review is not an implementation gate.

Reproduction uses the pinned local Go SDK via `purlGoPath`, JDK25 and the configured
Android SDK/NDK. From `pUrl/`, the resource-aware runner builds native four-ABI
sources, assembles debug app/test APKs, runs `:app:testDebugUnitTest` and lint
before booting its owned guest. The native portable check, from
`liveDeliveryNative/src/main/go/`, is `go test -race -mod=vendor -p=1 ./deliverycore`
with `GOTOOLCHAIN=local`, `GOMAXPROCS=2`, `GOPROXY=off` and an isolated Go cache.
Direct selection is `PURL_LIVE_DIRECT_ONLY=1 scripts/test-local.sh --live-delivery`;
the two general methods additionally use `PURL_LIVE_GENERAL_ONLY=1`.
Independent-client validation additionally sets `PURL_LIVE_PYTHON_CLIENT` to the
recorded0.24.0 executable. Native Tor selection uses `PURL_LIVE_TOR_ONLY=1` and
`PURL_TEST_READ_ONLY=1`. `ANDROID_AVD_HOME` identifies the slice-owned test guests;
API36 uses `PURL_TEST_GUEST_PROFILE=3072x4`. These commands do not target a phone.

## Implementation review round 1 and correction work

The agreed independent gate ran in parallel, both with fresh context and high
reasoning effort: `p060_impl_astra` (`gpt-6-astra`) returned **REWORK**;
`p060_impl_luna` (`gpt-6-luna`) returned **BLOCKED** on missing native-Tor validation,
with no code defect identified in its reviewed paths. Both reviewed the complete
71-file snapshot, SHA-256
`35e4e29f3330949d061e8d6e3e3914f20f551c4016ea0752786c199e68528120`.
This is one implementation review round with two reviewers. The old plan reviewer
was not reused. Frozen inputs remain under ignored `.scratch/p060/reviews/round-1/`.

The primary verified all six Astra findings against the code and checked its two
standalone probes. The actual native reader emitted32,736/32,736 bytes before its
terminal close refusal; the Java name policy retained interior U+2028/U+2029.
The existing mutable byte-backed reader regression additionally proves that a
same-inode/same-length content change is detected only at full digest verification.
The correction work is:

- **Integrity:** complete bounded preflight, actual EOF/SHA/physical-close receipt
  and retained original generation before code or destination creation. A fixed
  maximum2 MiB chunk-hash manifest authenticates each later32 KiB chunk before
  returning it, including mutation between the verified close and owned re-open.
  Preflight uses at most1 MiB per private control/callback; the provider is not
  reopened. Unknown close blocks replacement. Final copy/close/retirement checks
  remain. Export takes a destination factory so preflight precedes document creation.
- **File limit cancellation:** the preference Save uses the existing noncancellable
  atomic commit pattern, preserves the prepared item, and blocks transfers when a
  save outcome cannot be confirmed. The prior generic cancellation path could
  clear the pending file from a Send screen. A held-write/Back device check is added.
- **Document URI:** `importFile` now applies the existing content-scheme,8192-character
  and state guards before querying, reserving or opening a source. A synthetic private
  file URI and oversized content URI exercise rejection without source/provider work.
- **Origin/save labels:** local source and saved state are bound to the current item
  identity. Picker items retain local-source wording before/after Send; actual
  receipts keep receive wording. A previous export cannot mark a new item Saved.
- **Peer lifetime:** the host counterpart takes the runner's finite75-minute scope
  budget, covering60-minute instrumentation. Each individual code still has its
  separate30-second consumption deadline. Four fake-clock regressions pass,
  including a new request after the former1500-second cutoff.
- **Name separators:** Java and native offer-name checks reject Unicode line and
  paragraph separators as well as the existing unsafe categories. File bytes are
  unaffected; unsafe provider names use the existing fallback.

Correction validation is in progress. The source/reader regression suite passed49
standalone JVM methods; the policy/receipt/state/observer/metadata suites passed28;
the pinned Go `-race` suite passed with bounded preflight prerequisites,128 MiB
streaming and the actual C boundary. Ten native build-guard tests and four peer
budget tests passed. These host/model results do not replace the pending full
app/device checks, native-Tor evidence or paired re-review. No integration occurred.


## Correction verification after round 1

- The final source/reader code passes **1319 JVM tests**, zero failures/errors/skips,
  along with four-ABI native generation, Debug APK/test APK assembly and lint.
  The source pool and canonical authentication chunks share one32 KiB constant;
  ordinary reader limits remain separate. The full JVM check caught and corrected
  an initial64 KiB/32 KiB fixture/service mismatch before device acceptance.
- API30 Direct run `.scratch/local-test-qzxeRN5p` completed six methods successfully,
  including128 MiB receive/export, pURL/Raw, negative export, cancellation and the
  original inactivity/absolute deadlines. The picker method failed because its
  test lookup searched the list for OPAQUE Send, whose actual container is the
  pinned/inline decision bar. This lookup was corrected without moving the action.
  The remaining local-source app-bar receive label was also corrected, and the
  origin check now verifies both the app bar and body.
- The corrected API30 independent-client run `.scratch/local-test-zpu7Q9cQ`
  **passed both general-file methods**, zero failures/errors/skips, using unmodified
  Python magic-wormhole0.24.0. It covers rejected non-content/overlong picker results
  before provider or reservation work, limit refusal, held settings Save/Back with
  pending identity/digest and persisted/effective limit agreement, source labels,
  empty and128 MiB sends, empty/malformed/specialized-looking/general receipts,
  and exact128 MiB export. Both peer ACK/process exit and original native/storage
  retirement are required. The128 MiB sender digest is
  `e6c6c52c24cfd829d5e3c78668fcd4fa00c4232f9edf162279308f936b06b148`.
  Device execution took18m23s; no cgroup hard-limit or OOM event occurred.
  Preserved evidence: `.scratch/p060/validation/r1-corrections-api30-independent/`.
- Native-Tor run `.scratch/local-test-9FQlKu6e` passed the **128 MiB receive/resend**
  method with exact length/digest and both ACKs. The original route-loss method
  stopped at the unchanged90-second initial readiness deadline (age90,050ms).
  A bounded read-only observation of the actual Android native control socket
  recorded networking enabled,54% `loading_descriptors` with no circuit, and later
  100% bootstrap/circuit establishment. It did not start/restart Tor, change its
  configuration, extend a deadline or substitute a host proxy. The observed late
  readiness does not establish the reason for descriptor-fetch latency.
  Evidence: `.scratch/p060/validation/r1-corrections-api30-tor-cold-timeout/`.
- The transfer fixture now follows the already existing visible Retry flow after
  a startup TIMEOUT, at most once. `PrivateLibraryActivity` dispatches that button
  to `TorController.retry()`, which rechecks the existing engine. The established
  `TorNativeReadinessTest` already uses this same bounded action. The fixture keeps
  the first failure observation, requires the same backend, any already-published service, pending item
  and entered code, proves no operation/offer started, and retains READY plus all
  original payload/route-loss/retirement assertions. This changes no production
  Tor code or90-second readiness policy and makes no first-attempt timing promise.
- Recorded successful component methods total48m19s before the original Tor
  route-loss case, exceeding the interim45-minute instrumentation ceiling.
  The harness therefore uses60 minutes for instrumentation and75 minutes for its
  complete resource-controlled run and original peer. Four fake-clock budget
  regressions pass, including late requests and the separate30-second handoff.
  These are test budgets; the product's5-minute/2-hour and60-second inactivity
  limits are unchanged. Component timings are not a combined-run pass.

- The next native-Tor cell `.scratch/local-test-oekUckWE` passed the original
  route-loss method (265.614s), including post receive/send,16 MiB receipt, loss
  before receipt, explicit recovery and preservation after receipt. Initial
  bootstrap completed inside90 seconds in this run; the newly added timeout-Retry
  branch was not taken. Its repeated128 MiB receive progressed to about45 MiB but
  hit the test's600-second wait; the cause of lower throughput is not established.
  The app's captured two-hour operation deadline was not that refusal. This cell
  therefore recorded one pass and one failure, not a full native-Tor pass.
  Evidence: `.scratch/p060/validation/r1-corrections-api30-tor-rerun/`.
- Both Tor runs used the same production APK, SHA-256
  `b8c9948d04fd4dfab9261affd40de0070b145d5887a37d805a0df91789f02e21`,
  built before either cell. Both build logs retain app assembly as up-to-date;
  only the Android test fixture and host budgets changed between runs. Thus each
  native-Tor method has a passing run for this app binary, alongside the cold-start
  and repeated-transfer failures described above. No all-green combined native-Tor
  or nine-method matrix is claimed.

These correction results were submitted to round two below. No integration
occurred. Historical failed checks remain in the record as failed checks.


## Implementation review round 2

Independent fresh-context `p060_impl_astra_r2` (`gpt-6-astra/high`) returned
**REWORK**; `p060_impl_luna_r2` (`gpt-6-luna/high`) returned **BLOCKED** for missing
current-Android runtime validation, with no changed code defect found in its
reviewed paths. Both matched the78-file snapshot and rework delta, snapshot SHA-256
`f8b88473cabb64997b1442790516791c4a7d3a7940b06c15bd8a14ffc7621497`.
This is the second substantive implementation review round, with two independent
reviewers. Frozen inputs remain in `.scratch/p060/reviews/round-2/`.

The primary verified both Astra findings:

- **Original handle closure after journal failure:** `Write.completed` consumes
  the batch grant before checkpointing, while `WriteBatch.finish` formerly cleared
  its reference only after checkpoint success. A final checkpoint failure left a
  stale grant, and generic/inbound close paths could exit before physically closing
  the known original payload. Four new regressions reproduced this with open
  handles at journal force/rename/directory cuts, inbound cancellation intent and
  partial-batch completion. Batch references now clear in `finally`; original
  physical closure is attempted independently of checkpoint outcome. The first
  failure and secondary failures remain reported; successful physical closure does
  not seal, publish a receipt or refund the blocked allocation. An actual uncertain
  physical close keeps its original handle/scope and receives no second attempt.
  A fifth regression covers combined journal/physical-close failure in both
  directions. All1324 JVM cases pass with the correction.
- **Incoming offer separators:** the strict incoming parser checked Cc/Cf while
  the new outgoing guard also rejected Zl/Zp. Incoming `Name` reaches `liveOffer`
  before display; the adjacent sanitized stored-name field did not protect that
  confirmation. The incoming predicate and vendored copy now reject both separator
  categories. The actual strict-parser regression refuses one-byte offers with
  U+2028/U+2029/newline and accepts a normal Unicode filename. A temporary overlay
  of the original parser fails the new regression. Pinned Go race tests pass for
  deliverycore and the actual vendored parser package. Source provenance/pins and
  the496-file native inventory match; the generated public interface is unchanged.

Both reviewers require current API36 runtime evidence under B-11 and the shared
API30/current-Android rule. The earlier API36 pass precedes source rework and is
not reused as current evidence. Luna accepted the individual Tor-method passes on
an identical app binary as qualified acceptance evidence; Astra requested a green
focused Tor profile after correction. The required next checks retain that stricter
focused-profile requirement.

The progressing Tor rerun also established that a10-minute test wait can expire
without reaching the product's two-hour limit or60-second inactivity refusal.
The large Tor fixture now permits35 minutes, its host counterpart40 minutes,
instrumentation90 minutes and the complete resource-controlled run/peer120 minutes.
Five fake-clock regressions cover late requests, including after one hour, the
original30-second code handoff and finite session expiry. Direct large-file waits
remain10 minutes. Production readiness/inactivity/absolute deadlines are unchanged.

Current correction builds pass four-ABI native generation, Debug APK/test APK
assembly,1324 JVM tests and lint. API36 attempt `.scratch/local-test-q6gHtGCZ`
was refused before instrumentation for SystemUI startup ANR. The writable-guest
attempt `.scratch/local-test-l7vNXU9A` passed preflight but developed a late SystemUI
Keyguard-service ANR; all seven methods stopped at Activity-focus checks before
transfer behavior. A default two-core retry `.scratch/local-test-RfuBrt4K` was
likewise blocked at Activity focus. The captured dialog and system log identify
SystemUI, with high guest CPU pressure; this does not establish its root cause.
No dialog was dismissed and no ANR/focus/resource guard was removed. A clean
stock AOSP API36 guest was created separately from these retained guests.

The first healthy stock AOSP API36 run (`.scratch/local-test-SQwBUTuh`) exercised
all seven Direct methods: six passed, including128MiB general send and receive/export,
provider/settings/origin assertions, specialized pURL/Raw compatibility and the
deadline/export-negative checks. The negative-offer method failed while waiting
for an offer; this is a failed cell, not a seven-method pass. Inspection identified a competing fixture timer: the synthetic
`send-expire` counterpart cancelled itself90 seconds after code allocation while
the fixture separately allowed90 seconds to establish an offer and then exercised
the app's60-second decision expiry. That counterpart now retains the existing
350-second outer deadline and lets the app cause the expiry. Deliberate
`send-cancel` still cancels after10 seconds. Case/state diagnostics identify the
specific failed negative scenario without changing its assertions or time bounds.

The host bridge also now reports a child that exits without a terminal receipt,
including its actual exit status. It does not fabricate an ACK or socket-close
evidence. A synthetic exit7 reproduces the old missing report and verifies the
new diagnostic. These are fixture/diagnostic changes; production deadlines and
transfer behavior are unchanged.

Reusing the AOSP guest reproduced startup ANR, including with boot animation
disabled. The current repeat uses an ignored copy of the ordinary runner with
`-no-boot-anim -wipe-data` for this disposable slice-owned AOSP guest. Its exact
diff is retained at `.scratch/p060/no-boot-animation-runner.diff`; ownership,
resource, health and exact-method guards remain in force. This repeat passed
startup health and is exercising the actual seven-method Direct profile.

The repeat completed successfully: **API36 Direct7/7,0 failures/errors/skips**,
including both128MiB directions and exact export, URI/settings/origin controls,
all negative-offer cases, specialized compatibility, export failures and original
deadline retirement. The actual stock AOSP guest reports SDK36/x86_64/4KiB pages.
Instrumentation took32m36s; the two general-file methods took395.692s and384.029s,
negative offers443.406s and deliberate deadline retirement401.601s. GPU selection
remained automatic; no OOM/max-memory event occurred. All26 counterpart reports
contain actual ACK and socket/close fields. Full XML, runner logs, guest identity,
APK hashes and JVM reports are retained in
`.scratch/p060/validation/r2-corrections-api36-direct/`.

The host diagnostic retains all five original black-box ordering/cancellation
tests and adds two regressions: exits0 and7 without a receipt report the real
process status without fabricated transfer evidence. The original successful
terminal-ordering case also checks that its complete receipt remains unchanged.
All seven tests pass. The five peer-budget fake-clock checks also pass.

The corrected API30 Tor profile (`.scratch/local-test-ZBbE93Tp`) completed with
**one pass and one failure**. The general128MiB receive/resend method passed in
1048.595s, checking both ACKs, exact length/digest and original retirement; each
counterpart reported two admitted/two closed sockets. The original route-loss
method failed in184.298s before payload: initial readiness and its one visible
Retry each exhausted the unchanged90-second deadline. Both methods exercised
the new fixture's explicit Retry branch. Read-only Android control queries showed
bootstrap30%/no circuit/networking enabled, then100%/circuit established. The
controller, dependency declarations and app build configuration match the base
byte-for-byte. Both APK hashes match the passing API36 cell. The complete failed
profile remains at
`.scratch/p060/validation/r2-corrections-api30-tor-cold-start/`; the successful
general method does not turn that profile into a green two-method run.

One bounded repeat of the same focused profile (`.scratch/local-test-oRoEvG9t`)
finished with **two failures,0 errors/skips**. Small Tor post receive and resend
both had actual ACKs and two admitted/two closed sockets. The subsequent16MiB
receive remained at zero reported payload progress and ended with `STORAGE`,
leaving the screen in LIVE instead of OPAQUE. That label is a pre-existing generic
unsuccessful-receipt mapping (`PrivateLibrarySession`), not proof of a disk error.
The counterpart reported no ACK and two closed sockets. No precise underlying
cause is established by the retained logs. The general128MiB receive then
completed with an ACK and two closed sockets; its resend ended FAILED with the
counterpart reporting15,271,344 bytes, no ACK and two closed sockets. The method
took855.914s; the first method took387.861s. Both APKs still match the successful
API36 cell and earlier successful128MiB Tor round trip. Full results and warning
logs are retained at
`.scratch/p060/validation/r2-corrections-api30-tor-repeat/`.

Code, product deadlines and lab guards were unchanged between the Tor profiles.
During the repeat, the user identified current Tor DDoS reports.
Tor's official [November13 release announcement](https://forum.torproject.org/t/security-release-0-4-9-17/22454)
confirms an ongoing network attack and a0.4.9.17 IPv6-related relay DoS-defense
fix. The app remains pinned to0.4.9.14; no dependency change is included in this
slice. This is an external network condition relevant to interpreting the runs,
not proof that the attack caused each observed local failure. A clean corrected
focused Tor profile remains unestablished. Successful and failed observations
are submitted together to the third paired review; no further whole-profile
repeats are planned merely to obtain green output. Additional testing must target
a specific evidenced gap. The emulator and task-owned Gradle daemons have stopped,
isolated ADB5038 has stopped, and the original SDK configuration is restored.
The shared build window has passed to zCat; later heavy work must coordinate its
existing exclusion locks. No integration has occurred. A third
substantive REWORK verdict would trigger the repository's mandatory reassessment
before additional patching.

## Third paired implementation review and reassessment

The fresh-context third pair reviewed the frozen83-file snapshot
`bb3124c198a3b9fd16f6641f6f5da5a0d73f722fe30ef517b47905f4cd506de3`:
`p060_impl_astra_r3` (gpt-6-astra/high) returned REWORK;
`p060_impl_luna_r3` (gpt-6-luna/high) returned BLOCKED. Both checked current
source/evidence; neither established an additional product-code defect.

The primary verified Astra's P2 harness finding: the optional host peer-exit
fallback publishes `done=true` without ACK/socket fields. The shared device
response helper returns it, while negative cases use `optBoolean("ack")`, whose
missing-field default is false. A missing receipt can therefore satisfy the
counterpart assertion. The host exit0/exit7 regressions produce precisely that
object. All26 peer reports in the passing API36 run have actual Boolean ACK and
matching admitted/closed counts, so that run remains valid.

Primary verification also challenged the whole-profile requirement. Both reviewers
clarified that behavior-specific evidence on identified APKs counts; Astra withdrew
its earlier single-green-profile request as stricter than the documented process.
The1048.595-second current-APK128MiB Tor round trip remains passing evidence. The
remaining gap is pre-receipt Tor loss fencing/retirement and post-receipt loss
preserving the exact local decision (B-11 lifetime/routing). The corrected runs
stopped before those assertions. No further large transfer is needed solely to
repeat the already verified capability; both failed profiles remain recorded.
### Reassessment after the third substantive REWORK

Original scope remains any single-file send/receive and a configurable limit,
with128MiB recommended. The old16MiB/64MiB values were application policy; the
current2,147,483,647-byte native guard preserves dependency integer fields. The
implementation uses bounded streaming, owned staging and receipts, a versioned
accounting profile, explicit general receive, and exact export. No Tor version
or product deadline change is authorized by this reassessment.

The three review rounds do not support discarding that product implementation.
R1 exposed lost source preverification, setting-commit cancellation, unchecked
provider URI admission, origin-label confusion, a finite peer-lifetime mismatch
and filename controls. R2 exposed consumed write grants preventing original
physical closure after journal failure and incoming Unicode separator admission.
Those corrections have code-backed regressions,1324 passing JVM cases, pinned Go
race/parser checks, a passing API36 Direct7, and one current-APK128MiB Tor round
trip with exact digests/ACK/socket closure. Original source, closure, privacy and
no-early-refund controls remain justified. The later Tor failures remain recorded
with unknown causes; neither generic STORAGE nor the current DDoS proves a cause.

The repeated mistake was in validation scope and evidence semantics. I reran
whole profiles with identical APKs to obtain green output after unrelated cases
failed. Both reviewers now confirm that neither SPEC B11:704/708/769/775 nor the
review procedure requires one uninterrupted all-green profile. The128MiB pass
counts. Current-source pre-receipt route-loss fencing/retirement and preservation
of an already received item remain unexercised because the existing method
stopped earlier at readiness or its16MiB prerequisite. Those exact assertions,
not another large transfer, need the remaining device evidence.

R3's new defect is an earlier protocol-boundary mistake: a process-exit diagnostic
was published as done=true without a transfer receipt. The device response helper
returns any object containing done, and negative assertions coerce missing ack to
false. Unknown outcome therefore becomes apparent negative-ACK evidence. This is
confirmed by the two real host exit fixtures, response helper:96, negative checks:
356/373/416 and Android JSONObject.optBoolean:431. All26 successful API36 peer
reports contain actual Boolean ACK and matching socket counts, so that run is
not invalidated. No additional product-code defect was established by either R3
reviewer. Astra REWORK; Luna BLOCKED, narrowed to current Tor route-loss evidence.

Options considered:
- Keep the optional process-exit diagnostic and introduce a strict shared terminal
  consumer. This can work, but expands a nonessential diagnostic change and its
  device-side protocol validation during an already overextended slice.
- Remove the new fallback and restore the prior no-receipt/no-terminal behavior,
  retaining the independently necessary finite peer-budget fix. A missing terminal
  then remains missing and cannot newly satisfy done/negative-ACK assertions.
- Rewrite the transfer/storage implementation or change Tor/timeouts. Existing
  positive and fault evidence does not justify either change.

Chosen direction: simplify the optional host change. Remove its new terminal
fallback; keep code-ordering controls and replace its exit-status tests with
exit0/exit7 regressions proving that no terminal receipt is fabricated. Preserve
the original five host tests. Keep the product and verified R1/R2 corrections.

Separate the still-needed Tor lifecycle assertions into one explicitly selected
small-fixture method. Keep the original two-method profile and all its assertions
intact. The targeted method must preserve native/device identity checks; prove
pre-receipt loss gives ROUTE_LOST, no item, no ACK, original retirement and genuine
peer closure; explicitly restore and confirm a fresh small transfer; then prove
post-receipt loss preserves the same item/digest without replay and permits Delete.
Its peer checks require actual Boolean done/ack and genuine retirement fields.
No16MiB or128MiB send is needed for this targeted case. Reuse existing product-APK
passes while clearly distinguishing the new test APK and retained failed profiles.

After lightweight regressions, coordinate one build/targeted-device window with
zCat under the existing shared exclusion locks. Do not preempt its active work or
repeat the full profiles. Re-review the final bounded change with fresh Astra/high
and Luna/high after the targeted result; integrate only after the applicable gate.
This is a revised evidence plan, not a waiver of route-loss or receipt controls.

The bounded correction is now implemented: the optional process-exit terminal
fallback is removed. Exit0/exit7 regressions failed against that fallback and
pass afterward, alongside all five original host-ordering/cancellation cases.
The shared device terminal consumer also requires Boolean `done=true`, an
explicit Boolean ACK and the appropriate genuine retirement fields; its existing
helper supplies those checks. All33 retained peer reports from the current API36
and both current Tor runs satisfy that stricter field contract, including the
recorded negative ACKs. This rechecks their metadata, not their runtime outcome.

One opt-in small-fixture Tor lifecycle method reuses the original loss assertions,
adds exact digest/route invalidation and no-replay checks, and embeds the missing-
receipt consumer regressions. The original full/Direct/Tor matrices retain their
existing cases and exclude the new opt-in marker. Eight checks against the actual
runner XML validator preserve those exact scopes and reject skipped/extra cases.
All57 reviewed product/native files still match the R3 hashes. Test-APK assembly
and this single device method await the next coordinated exclusive window after
zCat's current authorized work; no large-file retransfers are planned.


### Targeted lifecycle result after reassessment

The coordinated single-method API30 run `.scratch/local-test-ahSnCe8k` passed:
**1 test,0 failures/errors/skips**,400.117s. Runtime assertions establish the owned
API30/x86_64/64-bit/4KiB/ranchu native-backend cell. The device receipt-contract
checks rejected both missing-receipt process exits, false/coerced outcomes and
unmatched closure; a genuine negative receipt passed. Before receipt, deliberate
Tor loss produced ROUTE_LOST/no item and a real negative ACK with two admitted/two
closed peer sockets. After explicit recovery and a fresh small Selected-post
receipt, deliberate loss invalidated the captured route while preserving the
same item ID and cloned digest, with no restarted transfer; explicit Delete
completed. The second peer ACKed the exact58-byte fixture and closed both sockets.
No16MiB or128MiB transfer was repeated.

The product APK remains
`98b529811c53a5675c473b4149724fdad3a1d64fffa3b0e44740e03431be2042`,
identical to the API36 Direct and earlier128MiB Tor passes. The new test APK is
`41ab2228f483abd63b343613f6cb4387423d973d65307daff3330f3488acd3ff`.
Its build/JVM/lint phase passed in1m14s. All57 product/native files remain identical
to the third reviewed source; only fixture/runner/docs changes follow that review.
Full XML, runner logs, identities and resource retirement are retained in
`.scratch/p060/validation/r3-corrections-api30-tor-lifecycle/`.
The emulator and owned single-use Gradle daemons have stopped, original SDK
configuration is restored and isolated ADB5038 is stopped. The shared window was
returned to zCat. The final paired re-review remains pending; no integration has
occurred. Earlier failed profiles and their unknown causes remain recorded.

### Fourth review and host-fixture correction assessment

The fresh fourth pair reviewed84 files at
`c9339fa6351827ad5d275c852568f3d405d40201c5b831b85b99a09e3dece81a`:
`p060_impl_luna_r4` (gpt-6-luna/high) APPROVE;
`p060_impl_astra_r4` (gpt-6-astra/high) REWORK. Neither established an additional
product-code defect or a missing device assertion requiring another transfer.
Astra found two maintained host fixtures still encoding the old1-Tor/5-Direct/
6-default method lists. The primary reproduced both failures in0.097s, using no
Gradle or real emulator. The current runner correctly requires2-Tor/7-Direct/
9-default, plus the explicit2-general and1-lifecycle selections.

The revised evidence plan remains valid, but the implementer checked the new
selector with ignored standalone probes while missing the repository's existing
contract tests. The earlier assumption that those probes completed regression
coverage was wrong. The cause is a stale test-fixture boundary, not a transfer
failure or a reason to repeat device profiles. Leaving the documented host command
failing is unacceptable; reducing the real runner's requirements would weaken
acceptance. The bounded correction is to update the maintained fixtures to the
actual selections, preserve missing/duplicate/extra/skipped/wrong-class rejection,
and cover the opt-in marker and selector explicitly. Keep all product/native
files, APKs and existing runtime evidence unchanged. Run affected host regressions
and re-review the host-only correction; no network/device rerun follows from it.
The red log is `.scratch/p060/reviews/round-4/runner-fixtures-red.log`.

The maintained runner fixtures now cover9 default,7 Direct,2 general Direct,
2 ordinary Tor and1 opt-in lifecycle methods. Marker checks distinguish ordinary
Tor, opt-in lifecycle and general-file cases. Original missing/duplicate/extra/
skipped/wrong-class rejection remains, with corresponding general/lifecycle
rejections and explicit option/Go-preflight refusal coverage. All seven affected
maintained host tests pass in2.398s. The green log is
`.scratch/p060/reviews/round-4/runner-fixtures-green.log`. This correction changes
only those host regression fixtures and this record; product/native/test APKs,
runner behavior and all runtime evidence are unchanged. Final re-review is pending.


## Final implementation gate

The fresh fifth pair approved the85-file snapshot
`98dd53e1a41bb9a74b0850f8868916a6541675e18b2522cdd9bb29acd4fbb27c`:
`p060_impl_astra_r5` (gpt-6-astra/high) **APPROVE** and
`p060_impl_luna_r5` (gpt-6-luna/high) **APPROVE**. Both verified the frozen source
identity and found no outstanding changed defect or missing required slice check.
Astra independently reran all seven affected maintained host tests (2.554s) and
checked the archived device XML and35 counterpart reports. The85-file reviewed
result is preserved by its manifest; this final verdict record adds no executable
change. The combined Tor profiles remain1/2 and0/2 with unknown failure causes;
individual Direct, Tor transfer and Tor lifecycle behaviors are established on
the identified product APK. No combined-profile reliability claim is made.
Local integration follows this passed gate; no push, release or phone action is
part of this slice.
