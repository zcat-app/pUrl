---
id: P-051
title: Integrate bounded Magic Wormhole live Send/Receive
status: done
kind: investigation
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-10-explicit-selected-post-snapshots
  - ../../SPEC.md#b-11-explicit-short-live-delivery
  - ../../SPEC.md#d-4-owned-private-content-and-explicit-local-library
design_refs:
  - ../../design/hidden-networks-and-archive-sharing.md
---

# P-051: Integrate bounded Magic Wormhole live Send/Receive

## Completed local-main integration — 2026-10-18

B-11 Send/Receive is complete for the recorded scope on top of merged P-048.
P-047 remains deferred; optional scanning is disclosed as Not scanned. Required
functional checks, independent Astra/high APPROVE and the single local-main squash
integration are recorded in this commit. No required completion gate remains.
See the [acceptance evidence](../../verification/P-051-live-delivery/acceptance-evidence.md)
for actual source/device scope and limitations.

## Independent completion review round 4 — 2026-10-18

The original fresh-context reviewer `/root/p051_independent_review`, actual model
`gpt-6-astra`, high reasoning effort, returned **APPROVE**, with no blocking findings
or required checks missing in the bounded scope. Reviewed base `a4b5bab`, tree
`2e9ed5d144ef98dd6ca262e87834483e1d34ddc7`, full staged patch SHA256
`466c5f7323ba68c398e6f3012d9d4c0439b3c34b257e8dcf8f117bb73947c9c1`.
The final evidence-only update preserved the reviewed round4 executable snapshot.
All previous findings were resolved; the required reassessment was accepted.

The reviewer independently verified132 ordinary +132 race/371 input hashes,
1,148 JVM methods/99 suites, debug/test/unsigned-release/lint, actual raw27/Java14/
four-ABI symbols and artifact chain/exclusion/alignment, all6 current live-transfer
phone methods and all11 current adjacent Library methods. Both actual suites ended
without a transfer process. No separate pre-review agent was used. Physical suspend
was not exercised; scoped boot-clock-jump regressions, current ARM phone runtime,
and separately labeled older API36/owner-loss evidence are the actual coverage.

This single focused local-main commit integrates the approved executable snapshot
and completion-status/board metadata. Unrelated edits, local evidence and app data
remain preserved. No push or distribution is performed.

## Completion implementation analysis — 2026-10-18

Rebased `codex/p051-wormhole-completion` onto local main `a4b5bab` after
P-048 integration. Main and other worktrees, dirty files/staging, ignored evidence
and application data remain preserved. Current B-10/B-11/D-4 make scanning optional;
P-047 remains deferred. No scanner revival or SPEC amendment is needed.

**Domain and ownership.** P-048 now owns native selection, exact immutable review,
final full-plane validation, Raw presentation, Keep/Delete and the no-backup v9
journal/UI actors. One retained main-screen session owns one off-main storage
client. P-051 owns explicit live admission, fixed endpoint/Direct-or-Tor confirmation,
original native transport, offer decisions, deadlines/cancellation and transport
retirement. Receiving must hand the exact closed physical receipt to the existing
library validation before preview; ACK alone grants no content/publication authority.
Opaque bytes remain separate and offer only Delete or explicit warned new-destination
export. No saved-state code/session or automatic provider/network replay is allowed.

**Diagnosis and uncertainty.** Main contains dormant backend components, not a
reachable live screen. The staged composition contains private Send and Tor Receive,
including the actual one-way Binder callback correction, but predates P-048's
shared service changes. The directional relay candidate fixes the concrete sender-only
66,604-byte ingress cap on Receive. Its portable ordinary/race tests and actual raw
API generation/four-ABI linking exist; the ticket's unrun labels are stale. Recheck
actual source/hash scope before reuse. Neither those results nor the old 32,769-byte
Android checks establish current 16 MiB or user-flow completion. Main's library,
UI confinement, raster retirement and v9 recovery must survive integration.

**Alternatives and choice.** Reuse the original native/storage bridge and P-048
preview/library owner, exposing narrow bounded live commands and receipt handoff.
Do not duplicate library/storage, replace file-v1, or revive the historical nested
repository/overlay execution pipeline. A disabled screen or diagnostic-only adoption
cannot satisfy acceptance. Reconcile shared changes against their actual main
preimages rather than replacing P-048 service bodies wholesale.

**Risks.** Preserve six-word cryptographic codes, exact current native Tor route,
Android system trust, fixed server pair, relay-only/no fallback/no retry, 16 MiB file
and common 64 MiB pending limits, pre-producer reservations, native/worker retirement
and existing deletion barriers. Native success, transport ACK, closed local receipt,
format admission and Keep remain distinct. Main/UI process confinement cannot be
relaxed for networking. Expiry/Cancel/route loss fence callbacks before cleanup;
rotation retains only the same process-owned operation. Unproved retirement retains
charges and blocks replacement. No secret/code/content/filename routine logging.

**Retirement integration detail.** The dormant Android transfer adapter currently
refuses same-boot external-worker retirement. Product replacement/preview cannot
pretend that Cancel or native Retired closes that gate. Reuse P-048's existing
all-thread no-fork/no-exec filter in the early fixed `:live_transfer` role before
native/owned authority, authenticate this policy during original Binder admission,
and record new v10 journal provenance with unchanged bounded framing. Only v10
transfer records may use actual original process ESRCH for retirement; v3-v9 unknown
transfer records remain conservative. No payload/FD/path is delegated outside the
original process graph. The storage owner must unbind the exact original worker,
observe actual process death, complete/retire its original token, scrub owned frame
copies and clean only transfer scratch before receipt preview/replacement.

**Finite UI control accounting.** The dormant sender consumed its entire512KiB
Java metadata slice at maximum input; adding uncharged polling or Tor metadata
would be invalid. The complete working cap stays2MiB. Repartition it with a1MiB
Java metadata slice, retaining source-call bounds and adding at most96 live control
calls plus one native retirement command, precharged4096 bytes each. The UI polls at4s through the same original worker
within30s preparation plus5min transport; protocol timers remain native and unchanged.
Receive record envelopes derive from the remaining original cumulative budget,
not a caller-provided larger relay cap. Rebuild/recheck affected native sources and
maximum-size runtime rather than reusing the earlier binary hashes.

**Cancellation and refusal handoff correction.** UI status polling is observation,
not a cancellation dispatcher. Add one revoke-only one-way path carrying the exact
original main owner capability/epoch/job and, to the native worker, its original
storage witness/job. Validate kernel UID, one-way flags, descriptor absence and full
bounded payload exhaustion; never demand the unavailable one-way sender PID or a
null receiver reply wrapper. Fence the original storage inlet and native owner
without waiting for a status poll. Existing serialized workers still own physical
close, actual native/process retirement and quota cleanup. A late Cancel cannot
publish a newly received preview. Malformed received formats must explicitly refuse
and clean only their retired owned quarantine, retaining an honest transport-ACK /
local-format-refusal distinction and permitting a later fresh operation.

**Actual composed refusal diagnosis.** The first app-connected UI attempt reached
real native guard/JNI initialization but refused before an offer. Source tracing
identified the CONTROL observer: `inboundActorsRetired` treated the whole ledger's
scope count as this receive worker's actor count. P-048 legitimately keeps main UI
memory actors alive, so the original native `verifyPrepared` could never observe
its required empty inbound actor state. Correct the ownership query to inspect only
this journal-issued inbound worker's pinned allocations, pending writes and original
writer/arena. Do not remove P-048 UI holders, fake the storage observation or relax
actual inbound retirement. A JVM regression keeps an unrelated live charged actor
through CONTROL, active writer and verified close, proving only the original
inbound actors drive this observation. Also use the actual offer operation ID for
Receive/Decline, preserving the native one-use offer decision guard.

**Pre-runtime correction check.** A started live screen needs an ordinary Tor
readiness observer so an explicitly started engine continues its existing probes
while the user enters/confirms a code. Add/remove the observer with Activity
start/stop; it never starts or retries Tor. Private code input also excludes autofill
and personalized IME learning. The reused provider-copy helper scrubs its actual
16KiB buffer in finally, including failure/cancellation/close paths.

**Ordered work and validation.**
1. Inventory actual staged source/evidence, reconcile source against current main,
   retain causal regressions and source-built four-ABI generation checks.
2. Connect bounded explicit commands to the existing original native owners; capture
   immutable endpoint/route/review identity, retire original connections/workers and
   hand verified received bytes to P-048. Preserve P-046 and its separate P-053 scope.
3. Add localized Send/Receive entry, route/content confirmation, private-code warning,
   code/offer controls, Cancel/expiry and accurate completion; reuse P-048 preview/
   Keep/Delete and warn before explicit opaque new-destination export.
4. Focused causal tests cover directional limits, wrong/stale authority, bounded
   offers, digest/length fidelity, empty/small/maximum files, wrong code, decline,
   cancellation, expiry, route loss, retirement and recreated/lost UI owners. Run
   appropriate ordinary JVM/debug assembly/lint, then actual UI Direct/Tor workflows
   with the resource-aware runner; reuse unchanged evidence without repeating it.
5. Brief implementer correction check, fresh-context Astra/high independent review
   under the repository procedure, resolve findings/reassess after three substantive
   rounds, regenerate board and squash only the completed approved work into local
   main. No push. Keep in-progress until all required acceptance passes.

## Independent completion review round 1 — 2026-10-18

Fresh-context reviewer `/root/p051_independent_review`, actual model `gpt-6-astra`,
high reasoning effort, returned **REWORK** on staged patch SHA256
`2d99a64d2c68f8ba27575c8f4a3d5abfb4c7d29705a8e5cd8bec31a90a6ad504`
against `a4b5bab`. Read-only source review found three reachable P2 defects:
non-atomic poll/decision consumption, stale ordinary cancellation in a new live
operation, and transport expiry invalidating a receipt during already-retired local
admission. No pre-review agent was used.

The correction uses an atomic decision exchange, resets cancellation only at a new
explicit live generation, and separates expiry-only revocation from explicit Cancel.
The original storage owner's transport/local phase arbitrates expiry against actual
retirement before classification/copy; expiry cannot cancel local admission, while
explicit Cancel still fences the decision. A pre-retirement revoke still prevents
admission and grants no retirement/refund. Tests cover both tap/poll orderings,
ordinary blocked-import Cancel followed by image-first and Raw Receive in the same
session, and held local admission versus expiry/explicit Cancel. Verification and
re-review of these executable changes are required before integration.

The full first phone matrix ran five methods: four passed (Direct boundary/Raw/max,
negative decisions, Tor receive/send/max and pre/post-receipt route loss, recreated
post Send/Receive). Export failed at the initial fixture URI permission check before
transfer; it is not an export pass. A provider-owned URI grant corrected the test
fixture, and its focused actual phone method then passed. No product URI admission
was relaxed. The native current-source regression initially found two old literal
wire-envelope expectations tied to the former512KiB partition; preserve that failure
and update the fixture to the current finite2687-record/16896468-byte envelope.
The actual16MiB wire/digest test and no-refund/resource guards remain unchanged.

Required remaining evidence includes final corrected functional/adjacent Library
checks, current-source native ordinary/race, actual composed absolute/no-progress
limits and owner-process loss, and independent re-review. These are pending gates,
not claims of completion.

## Independent completion review round 2 and deadline correction — 2026-10-18

The same independent Astra/high reviewer returned **REWORK** on full staged SHA256
`40ef064f6159cf1e0b0899bb6f26f91bc499dd33bb526150a7d6f8370d855a74`.
The three round1 defects were resolved; one bounded P2 remained: native Receive
starts its watch at native Connect, after original UI preparation. The Java Gate
refuses returned I/O after the original deadline, but cannot interrupt an already
entered read. With the UI Looper held, background cancellation can wait another
4–8 seconds of polling, or a later native deadline behind a blocked control reply.
This does not establish an indefinite orphan or publication bypass.

**Selected correction.** Reuse the original private-process Coordinator's main
Looper for one original-deadline callback, independent of UI and serialized native
work. A new Go/public binding API would broaden native generation and change an
otherwise valid protocol; a second controller/worker would duplicate ownership.
The private callback requests the original native operation's atomic Cancel only:
its native retired guard decides the race with completed transport. Do not use
an unconditional Java storage fence after a separate retired observation, which
could invalidate a successful local receipt. A one-way expired flag and volatile
operation publication close late-capture/Connect races; no deadline resets,
replacement, refund or retirement proof follows from the timer itself.

**Verification.** Preserve the current frozen run's five terminal phone passes
(Direct bounds/correction regressions, negative cases, Tor/max/route loss, opaque
export and recreated Selected-post send). Stop its unfinished sixth method before
repeating the stale deadline composition. On the corrected source, exercise actual
no-progress refusal and delayed preparation plus slowly progressing held transit,
with the main UI Looper spanning the original five-minute boundary. The synthetic
counterpart observes actual relay EOF/close while its partial file cannot finish;
this separates connection closure from a later UI/status observation. Require no
publication/replacement and actual original process retirement. The native Cancel
retired guard and existing storage phase tests preserve successful local receipt;
explicit Cancel remains effective. Run affected positive/adjacent Library checks,
JVM/build/lint/artifact checks and executable re-review. This is the second
substantive rework round; no third rework verdict has occurred.

## Independent completion review round 3 and required reassessment — 2026-10-18

The independent Astra/high reviewer `/root/p051_independent_review` returned
**REWORK** on full staged SHA256
`5208ef81e302777945b3855fc007392fddd9881a75ca7e895ccef3a11bd7687e`.
The P2 is a clock mismatch: Handler delays use uptime, excluding suspend, while
the original receiver deadline uses elapsedRealtime, including suspend. A blocked
connection can therefore remain open after resume until the old uptime remainder
expires. Gate refusal, polling, native deadlines and parent-loss fencing prevent
publication/orphans but do not give timely independent closure. Native atomic Cancel
and late-capture ownership were otherwise accepted. Three consecutive substantive
REWORK results require this diagnosis-and-alternatives reassessment before coding.

**Diagnosis.** The actual requirement is an immutable original absolute cutoff
inside the original transport owner, using the same suspend-inclusive clock. Moving
a UI-derived delay onto another Looper resolved UI blocking but retained a different
clock and left transport cancellation split across owners. The prior claim that a
binding change would unnecessarily broaden valid native protocol behavior was wrong:
the native start API currently cannot express the product's original deadline.
File-v1, endpoint/trust and cryptography need no changes.

**Alternatives.** A partial wake lock introduces energy/lifecycle obligations and
still lacks a reliable Doze guarantee. Wakeup alarms add Android scheduling/permission
and background-removal constraints. Rechecking via UI/polling retains the original
blocked-callback defect. Select a narrow `ConnectBefore` method on the existing
ReceiveOperation, carrying Android's original elapsedRealtime cutoff into its
existing native watch. Read Linux CLOCK_BOOTTIME locally (the same Android clock),
fail closed if unavailable, and cap a single reusable watch timer at50ms when this
cutoff is active. After CPU resume the remaining uptime delay is at most50ms,
independent of UI, Binder, Gate or network callbacks. No execution while the CPU
is physically suspended is promised. Existing native five-minute/no-progress/offer
limits remain additional bounds; no second worker/controller or quota authority.

The same clock inventory also identifies native no-progress/offer and sender
allocation deadlines. Configure the existing Android operation clock from the same
local boot clock, and cap both existing watches at50ms, so none waits an old
uptime remainder after resume. Generic host consumers retain their existing clock;
clock-read errors fail closed before producer admission. Add focused shared-policy
clock-jump tests rather than limiting the correction to receiver absolute expiry.

**Risks and ordering.** Validate positive remaining lifetime at most five minutes
before starting native work. Store the immutable original cutoff once, check it in
route/decision admission, and let only original atomic native Cancel arbitrate with
actual retired success. Keep explicit Cancel effective and never fence an already
retired receipt using a separate Java observation. Remove the incomplete Handler
path. Regenerate actual pinned raw bindings and audit the new method/four-ABI link;
no generated artifacts, dependency version or syscall fallback is admitted.

**Meaningful verification.** Reuse the original host fixtures with an injected
suspend-inclusive clock jump while monotonic time stays behind and original read or
admission is held. Require independent cancellation, no subsequent decision/read
admission, original retirement/slot ownership, refused past/overlong cutoff and
retired-success preservation. Run affected ordinary/race regressions, JVM/build/lint,
fresh binding/four-ABI/artifact checks, actual phone Direct/Tor/max/negative/export/
recreation workflows, original-deadline held-UI/slow-read test and adjacent Library
checks. Then brief implementer correction check and independent executable re-review.
The already completed phone held-UI test passed with actual peer close301426ms after
code and10s preparation delay; this is nonsuspend evidence only and does not resolve
the clock finding. No spec change or guard bypass is authorized or required.

### Reassessed clock correction checkpoint — 2026-10-18

The existing original native owners now carry `ConnectBefore` and read the local
boot clock on Android. Nine focused host methods passed ordinary and race: original
cutoff across held admission and blocked socket with monotonic clock unchanged,
past/overlong/restarted cutoff refusal, actual boot-clock read and clock failure,
actual authenticated successful receipt preserved by late Cancel, expired one-use
decision refusal, sender blocked-I/O inactivity and receiver offer expiry after a
boot-clock jump. The complete existing selection passed132 ordinary +132 race;
actual source hashes remained unchanged. This is scoped host clock/control proof,
not a physical device-suspend experiment. No phone system setting is changed.

Fresh raw generation retained27 files/14 Java types; exactly the ReceiveOperation
Java, Go wrapper and JNI C method leaves changed. The first audit incorrectly
expected a fourth header delta; its refusal is retained, and the unchanged callback
header was verified before updating the three actual hashes. Final ordinary
four-ABI build/JVM/lint, current phone workflows and adjacent Library checks remain
pending. The previous held-UI deadline phone test passed with peer close301426ms,
no ACK/publication and actual original retirement on its prior Handler APK; it is
not source-current proof of the new native clock implementation.

### Current ordinary build and complete phone matrix — 2026-10-18

The reassessed native clock implementation passed fresh ordinary generation/raw27/
Java14 and all four ABI links, including defined `connectBefore`. Debug/test and
unsigned-release assembly,1,148 JVM tests/99 suites with no failures/errors/skips,
and lint passed (zero errors/299 warnings). Actual debug/release DEX/manifest
exclusion, native original→merged→regenerated pinned strip→AGP strip→packaged bytes
and at least16KiB ELF LOAD alignment passed. Native132 ordinary +132 race retain
all371 exact source hashes. No generated artifact/machine path is committed.

The complete current ordinary-package phone suite passed all6 methods on actual
API34/arm64-v8a/4KiB (1,099.55s): Direct empty/small/max opaque and maximum valid
Selected-post/Raw Receive/Send, complete native pixels and fresh/race regressions;
six negative cases; real Tor post/max transfers and route loss before/after local
receipt; warned new-document opaque export including cancel/failure/actual close;
recreation; and original no-progress/absolute retirement. The independent partial
sender saw EOF301325ms after code (Connect344ms after code),13 actual delayed
payload writes, ACKfalse and both sockets closed.10s preparation and15s held-main
UI did not extend that closure; receiver completion317724ms includes the held UI.
The final original transfer process was absent. Earlier scoped API36/x86_64 and
actual owner-loss/launcher-no-replay evidence remain separately labeled.

Brief implementer correction check found no remaining correction: original owner
locks cover clock-error latching, original native atomic Cancel arbitrates actual
retired success, generated API/source pins match, four locales have identical key
sets and no SPEC/vendor drift exists. Canonical main remains `a4b5bab`, its index
is empty, and all43 pre-existing dirty/untracked file hashes remain unchanged.
All11 current adjacent Library methods also passed on the same phone/APKs
(70.71s), including complete image/4M-pixel limits, Raw, four locales, asymmetric
EXIF pixels and Keep/Delete/reopen. Independent final verdict/integration remain
pending; no completion status is set here.

## Product composition validation checkpoint — 2026-10-18

Ordinary-package API36/x86_64/4KiB Direct selected-post receive passed through
actual code entry, route/consent confirmation, inert offer, explicit Receive,
closed exact length/SHA receipt, original worker retirement and native preview.
The independent peer observed the file-v1 ACK and closure of all admitted sockets;
no Keep was automatic. The generated owned item was deleted and the original
Library owner/emulator retired normally. This is one scoped positive, not completion.
Local evidence: `.scratch/local-test-kaQgAlSJ` and `.scratch/direct-post-ui-pass`.

The expanded stable build passed all1144 JVM methods, zero failures/errors/skips,
debug/test assembly and lint. Its actual Direct/Tor/max/negative/export runtime
matrix is pending under `.scratch/local-test-GcoO0JOF`. A preceding expanded attempt
`.scratch/local-test-f9LwScCt` passed build/JVM/lint but its connected-task native
inventory correctly refused a README change made after the initial build; no
instrumentation ran. Native source/origin inventories are now reconciled with the
actual1MiB Java metadata partition and current source; no old native binary hash
is promoted. Earlier CONTROL/global-UI and fixture failures remain preserved.

Correction check identified one remaining deadline integration issue: receiver UI
absolute time was initialized at native Connect after preparation, rather than the
user's explicit Connect. Start that UI deadline at the original action and arrange
its main-thread one-way revoke independently of status polling; native protocol
deadlines remain unchanged. An elapsed-time observer cannot reset or extend it.
This executable correction waits for the current frozen runtime run to finish.

The expanded runtime actually acknowledged an empty file with exact SHA and both
peer sockets closed, then the app refused OPAQUE presentation. The production
`OwnedLibraryClient.item` decoder still required length>=1 for all kinds, although
its later read boundary already supported empty opaque bytes. Permit length0 only
for OPAQUE in that original item decoder; typed post/Raw still require positive
length. Add a focused actual-frame decoding regression and rerun the affected
UI/empty/max path. No transport, format, quota or publication gate is relaxed.

The corrected run passed actual empty/32769/16MiB opaque receive and peer ACK/closure,
then the valid16MiB Raw transport hit P-048's explicit `8MiB+5L` renderer admission
bound. Preserve that bound. Use a strict valid exactly16MiB Selected-post package
(four bounded complete PNGs plus bounded text) for the maximum sender check; Raw
positive uses a smaller supported snapshot. The failed fixture remains failed;
transport success is separate from preview admission.

This exposed a failure cleanup ownership gap: after the private service had already
returned its retired-local receipt, a later UI admission exception left `finished`
false and therefore retained the main control lease. Mark transport retirement at
that original returned fact, before local presentation. Pre-bind/capture failure
also needs the same original revoke/drain path: permit only original Cancel/Poll
while unbound, distinguish no-preparation/no-native-operation quiescence from native
Retired, and drain for at most30s on the original worker. No operation replacement,
quota release or successful native fact is fabricated. If drain cannot be proved,
unbind the original client to request retirement and retain conservative ownership.
Run actual early Cancel plus the independent existing negative cases and follow
with the bounded required whole gate.

The next frozen runtime actually passed exactly16MiB Selected-post receive and Send:
peer ACK/length/SHA and all sockets closed in both directions, with full native
four-image admission before the sender action. Small Raw receive reached readiness,
but its Send button remained disabled: the ready callback updated Keep only, while
the new Send button retained its initial false state. Update that same callback to
enable Send only with actual current readiness and no busy operation. The subsequent
missing consent control is a consequence of that disabled button, not a transport
failure. Preserve actual complete Raw readiness; never make Send unconditional.
Other independent cases continue against the frozen APK; rerun affected Raw UI and
the whole gate after this causal correction.

The current synthetic counterpart waits up to350s after receiver Cancel because
file-v1 offers do not guarantee immediate peer-side cancellation observation. App
retirement is a separate already observed fact; do not infer peer retirement from
it. Bound the negative fixture's own cancellation separately (10s early/Cancel,
90s expiry/wrong-code), label that local cancellation in its result, and preserve
native UI expiry/refusal assertions so peer fixture timeouts cannot manufacture them.

Received image-first posts also need the existing `picture()` initialization used
by local selection/reopen; do it after the same full validation and test first/last
final pixels on the maximum fixture. Finally, conservatively debit4KiB per live
control for the bounded cross-process framing/copy coexistence. Reduce main controls
to96 at4-second observations, with one extra native successful-retirement command97.
Precharge/check main and storage attempts before their producers; native's whole
1MiB metadata slice stays reserved inside the unchanged2MiB owner. Maximum Source,
Tor metadata and97 controls still fit. Native protocol deadlines and immediate
Cancel remain independent of polling; no file/quota/working cap is increased.
Check setup/absolute expiry before authorizing a late prepared Connect.

Phone API34/arm64-v8a/4KiB actual focused methods passed: one full Selected-post
Receive/Send/rotation/delete and one six-case early-Cancel/Decline/Cancel/offer-expiry/
malformed-content/wrong-code method. Peer ACK/length/SHA/closure and original transfer
absence were checked. The first phone UI attempt stopped before transfer because
NotificationShade held focus; collapsing that panel corrected the cause without
system-setting edits. Both successful am commands printed exact JUnit OK1, but the
host wrapper expected a raw final code absent from non-raw output. Preserve those
wrapper failures and separate static functional-completion records; future commands
use am `-r`. This is not a source/runtime retry for bookkeeping.

Final deadline correction: pass the receiver's original explicit-Connect elapsed
absolute deadline through the same bounded private controls into its existing
native currentness Gate. That Gate already closes native I/O through its watchdog,
so an unresponsive main Looper cannot extend the transport by preparation time.
Require a future deadline at most5min away for the one original receive start;
sender starts carry0 and keep their original code-allocation native timer. Reuse
the existing Gate, no new scheduler/native API/claim or timer extension. Add a pure
boundary regression and rerun the actual full functional gate on the final APK.

The Tor observer must also keep the visible Start/Retry action current. Updating
only at a full row render captured the prior failure state; later startup failure
could leave a Start callback that did nothing. Update just the existing button and
localized readiness row in place, reading current controller state at the explicit
tap. Do not rebuild typed-code rows on every probe, start automatically, or retry/
redeem a code from the observer. Test-only Activity keep-screen-on prevents physical
screen sleep during the deliberate expiry wait without changing system settings.

Required checks still include the actual expanded matrix, maximum source Send,
physical ARM where available, affected adjacent Library regressions, unsigned release
and exact artifact/source exclusion, correction check and fresh Astra/high review.
P-047 stays deferred/optional. This ticket remains in progress.

## Current policy — 2026-10-17: P-047 dependency removed

The user approved the optional-scanner policy in current SPEC B-10/B-11/D-4.
P-047 remains deferred and no longer blocks Send/Receive, supported previews,
Keep or explicit opaque Save to Downloads. Show **Not scanned** when applicable;
opaque files still have no preview/extraction/installation/library Keep, and external
save requires its explicit warning. Future requested scanning must preserve exact
byte coverage, generation/freshness and distinct failure outcomes.

All existing transport, route/TLS/DNS, immutable storage, parser/raster/retirement,
publication/UI and independent-review gates remain required. No feature or runtime
check is passed by this policy change. The separate `codex/p051-wormhole-completion`
branch/worktree and its shared native/storage sources are preserved; no source or
worktree update is made here. Older dated scanner-blocker claims below are
historical and superseded by this policy and current SPEC.

## Current checkpoint — 2026-10-16

- **Whole combined build passed:** the mechanical Android-test import correction now passed the complete915-method/71-suite JVM run, Java25 compiler membership, debug/test APK assembly, lint and actual DEX/manifest/native inspection. Receipt `.scratch/parallel-send-tor-execution-4/build-rjamprpq/build-result.json`, SHAaf493cf23675684645b4bdd3878d8e18b8b6ca7c04bd28b713bc70100ff35823. Source-built private486 libraries match the inspected four ABIs; public14/raw27 remain unchanged and ordinary native484 outputs are preserved. All resource-event counters zero. This is build evidence, not runtime: the next launcher stopped before creating an emulator because an old Python helper module was cached. Only that launcher import is being corrected; app sources/build results remain unchanged. Six corrected combined runtime methods, ordinary restoration and independent whole-composition review remain pending.
- **Corrected combined Java validation:** all915 actual JVM methods/71 suites passed (883 existing +22 Tor +8 cancellation regressions +2 Send). The main diagnostic APK assembled; Android-test compilation then stopped on a missing `Arrays` import in the new excluded sender test. The complete build remains failed pending that mechanical correction and assembly/lint/inspection. Actual71 XMLs and partial result are preserved at `.scratch/parallel-send-tor-execution-3/build-q2mcvo90/actual-unit-pass-partial-build.json` (SHA876961c48b2940b320c332b2a79602fbcdfb2f7ef13279872a478f721219abc1); all resource-limit counters zero. The prior new sender model setup underflow was corrected without changing production, and its complete19-method focused Java25 run passed before this full run. The production cancellation fix is staged: exact owner Binder capability/native+Tor generation and kernel UID replace the impossible one-way sender-PID check. Actual corrected Android held-CURRENT/PID0 proof and the remaining runtime batch are still pending; no Tor/Send completion is claimed.
- **Held CURRENT found a production callback defect:** the actual method failed its held-state assertion on API36/current155. Its one-way invalidation handler requires a sender PID, while Android explicitly supplies no PID for one-way Binder calls; a valid cancellation is therefore rejected. Remaining Tor execution is stopped pending a bounded owner-Binder capability plus exact native/Tor generation correction, retaining kernel UID, asynchronous dispatch and strict payload guards. Failed receipt `.scratch/parallel-receive-tor-validation-2/run-6uq0nhbs/runtime-result.json`, SHA883e881ea31b72d924bde5ff626991819b58af5e741d3a3736d642e1e746cfb1. Both diagnostic installations remain and must be authenticated/removed by the next runtime; no original-role retirement is claimed. Memory/PID0, socket63 unattributed; no performance claim. The ordinary guest exit was natural. Earlier successful controls remain their scoped passes, not whole-composition acceptance.
- **Tor control runtime progress:** corrected CURRENT false, thrown supported exception, explicitly serialized supported exception and nonempty reply now passed as four separate actual Android methods. Their original storage/transfer processes retired, packages were removed and guests exited naturally; all four had zero memory/PID-limit events. Actual receipt SHAs: `c0ab606b1c8e056b111f3ddb980dba3aa5b183f0a9fce4544522f78d03f275b7`, `564654d431afe73a6f1b4d76d0d72d5bf4bdbbcd524e77b6881b94942daa491c`, `bfbaadd3ab227daf81cabdbdc36c05c43f4e05e745b2d663710686c0171036f0`, `349316ead38ea9bdc2b68180728e9d7577331e0afa84118fdaf93c7f4b1a2fc2`. The failed old installation was authenticated and removed during the first corrected run; older retained-installation statements below are historical. The last two cases used the original eight-GiB resource profile. Four cases remain: held CURRENT ownership, retained backing/generation, pre-local route loss and maximum16MiB. Whole Tor implementation review/adoption remains pending; these control checks do not claim file bytes or sender ACK.
- **Sender integration prepared:** the private sender19-leaf author packet and explicit Tor+Send33-leaf staged composition now exist. Three shared leaves preserve both cancellation paths. Applicability checks passed; combined907 validation and actual sender885/Direct runtime are still required, not established by these preparations.
- **Completed locally:** ordinary native Receive backend and original authenticated incoming CONTROL preparation. Both have independent Astra/high approval; preparation is integrated as21 Java leaves plus2 documentation updates.
- **Storage inlet integrated and canonical verification passed:** exact14 implementation/test leaves and2 guide updates adopted after fresh Astra/high APPROVE (`.scratch/parallel-receive-storage-inlet-1/revision2/independent-final-review-2.md`, SHAea420a425169aa1a72c0f373d79a702462780c908aba8234b8874e825de2bb41). Prior883 JVM/69 suites, ordinary assemblies/lint, two fresh API36/x86_64/4KiB methods and clean restoration passed. Adoption receipt `.scratch/parallel-receive-storage-inlet-1/revision2/adoption/result.json`, SHA4cc2106041f7562cd022c0411fbe94aa269f40eb3a0a591d01a6f8a51635308c; exact preimages and staging preserved. The Android checks prove32769-byte receipt/drain/abort and recovery plus held-file-force asynchronous fence refusal; the fence is injected from a Binder thread, without natural client-death or performance claims. Fresh canonical validation also passed883 JVM methods/69 suites, debug/test/release assembly, lint0errors277warnings and actual APK exclusion/native checks; `.scratch/parallel-receive-storage-inlet-1/revision2/adoption/canonical-validation/result.json` SHA3f4940d50206be1f432103de57e511ac0a98c284613b0be6d2ea384905e243ae. This does not establish native payload transport or a usable Receive flow.
- **Private native bridge and Direct Android composition integrated:** fresh independent Astra/high review APPROVED the exact17-operation source/doc snapshot with no blockers; `.scratch/parallel-receive-coupled-review-1/independent-review.md`, SHA0515f3dc083cb490c4d71721f48d1fda5f43df3220078826de67a32de961e3ba. The actual API36/x86_64/4KiB/current155 method passed32769 bytes through original Go/JNI/Binder/Writer and the original physical length/SHA receipt, with separate peer ACK, native retirement and observed original storage/transfer process retirement. Both packages were removed and the guest exited normally; no helper/descriptor-wide or quota-release proof follows. Runtime `.scratch/parallel-receive-protocol-execution-1/run-1yh704y7/runtime-result.json`, SHA28a3b047008c386ee25006d222af9759b6a98bac8f2e17d948e89ebbe2157539. Earlier canonical-URL and expected-digest fixture errors remain recorded below.
- **Canonical484 verification complete:** ordinary source-built module generation reproduced the selected four native binaries and14 public Java/27 raw files. All883 JVM methods/69 suites, debug/test/release assembly, lint0errors277warnings, exact Java25 compiler membership, actual DEX/manifest/merged-stripped-packaged native checks and52 documentation links passed. Eight original storage leaves remain unchanged. Final result `.scratch/parallel-receive-canonical-inspection-2/inspection-n3bptplz/result.json`, SHA1cfa12645d9e5b0b6e074fe154427c0e9b13bc760d78765bc16bf9780f4ff17f; source adoption/retained preimages and completion are in `.scratch/parallel-receive-coupled-review-1/adoption/integration-result.json`. The initial inspector incorrectly rejected AGP's own disabled prebuild hook; installed AGP bytecode and eight refusal controls support the exact inspection-only correction. The successful build/tests were not rerun for it.
- **First actual Tor receive composition passed:** after905 JVM methods (all883 existing plus22 new), actual Java25 diagnostic assembly/lint/artifact inspection passed; build09d8904c. The API36/x86_64/4KiB/current155 method then received32769 bytes through real native Tor/original Client→JNI/Binder/Writer, verified exact physical length/SHA, drained/retired native transport and preserved local pending bytes after authenticated native DisableNetwork. Runtime `.scratch/parallel-receive-tor-validation-2/run-mk1rbb1s/runtime-result.json`, SHA7a497b335d1f9f744098d531a350564645ba981e258117b1feb13b8d99e33095; separate host ACK/core/socket retirement, actual original storage/transfer kernel retirement, package removal and natural guest exit0/no survivors. Memory/PID events zero, socket236 unattributed; no performance/helper/quota claim. Eight existing device methods remain (MAX16MiB, pre-local loss, five CURRENT faults and retained backing/generation), followed by ordinary restoration and independent implementation review. No Send/Receive UI is enabled.
- **Adverse Tor diagnostics remain failed, with source causes identified:** first run cf5c8d2e incorrectly required an Outcome callback after intentional route cancellation, where original native/Java event fencing suppresses it. The corrected diagnostic retained native retirement, zero-offer, route-fence and missing-completion checks. Its actual retry `.scratch/parallel-receive-tor-validation-2/run-zncd5zll/runtime-result.json` (SHA646f5d10adc32a3fc57c5c8d8feb223433fe959695518e35c87fa3d7c55a8f55) then failed stage103: it passed15000ms to the native AwaitRetired API whose maximum is10000ms. That run also recorded86 memory.high events and is resource-ineligible. The emulator exited naturally; the exact new diagnostic pair remains installed, UID10220/10221, for authenticated next-boot removal. The next diagnostic also corrects both thrown and explicitly serialized Binder exception cases to supported IllegalStateException; neither will claim RemoteException coverage. These are excluded fixture corrections only; no adverse case is accepted or production timer increased. First positive Tor transfer remains a separate pass.
- **Private Send source/link progress:** staged original-owner facade/JNI implementation passed118 ordinary plus118 race tests. Actual private API generation preserved all27 raw/14 public Java files and verified both Receive/Send cgo declarations. All four ABI/API26 native binaries then linked successfully with all23 required defined symbols, checked file hashes/ELF identities and zero memory/PID events (peak716410880B). Native result `.scratch/parallel-send-native-generation-1/api-zabwizb8/admission/native-build/private-send/result.json`, SHA3a100d04eec26fe626c0cd678dd48ebb2e501a8b673021b6d0d68f137a211ebe; root read-only inspection `.scratch/parallel-send-native-generation-1/api-zabwizb8/admission/native-link-inspection.json`, SHA00671c2a3750d834e2b703aa83fddb461c4b40a02bf4b58947b57c8ec1b2dc14. Outputs remain private; Java885/device sending, ordinary restoration, independent review and adoption have not passed.
- **Still open:** complete live Send/Receive and preview/library/publication. Scanning is optional and deferred; remaining required implementation/runtime gates still leave the UI unavailable. No whole-feature completion or release claim.

Older dated checkpoints below are historical evidence.

### Earlier diagnostic failures — 2026-10-16

- **Private native bridge approved in bounded scope:** cancellation/retirement races corrected with both exact-window regressions; actual114 ordinary+114 race tests and four-ABI/API26 source/native link checks passed. Fresh Astra/high APPROVE `.scratch/parallel-receive-native-bridge-4/independent-review-2.md`, SHA22c6daad066fb8bc0718a454d91ed414e1e6e947540af9fd17ca05b8d4e4b773. This does not establish Android byte/receipt delivery or production adoption.
- **Actual protocol diagnostic ran and failed before transfer:** the6GiB-capped/current155 emulator booted and executed the single method, which failed3.898s before role capture/Connect. The fixture incorrectly rejected the original Client's canonical mailbox URL with explicit default port443; its generic Binder error was96bytes, while the successful ten-long reply remains84. Exact source-chain debugging independently confirmed this unconditional guard. Three excluded diagnostic leaves are corrected; the original parser's offline vector passed (`.scratch/parallel-receive-protocol-execution-4/endpoint-p3x1442e/result.json`, SHA2fd0bbaa19b593e4b4f2c24e407eebbd383b67f328367a4613d58de32842cee9). No ACK/local payload/native retirement claim follows. Failed run `.scratch/parallel-receive-protocol-execution-1/run-m2mv28ga/runtime-result.json`, SHA3a46b8e3ee2d769ebae8eb549414232a36297430d1c0c8ece5e3e91be4445454; resource-high189/socket18 prevent resource/performance admission despite zero max/OOM events. Guest shut down normally; its exact two diagnostic installations remain for authenticated next-run cleanup. Ordinary app/native483 restoration and actual exclusion checks passed. The corrected diagnostic's Android run and original Tor route/lease composition remain pending.


## Current runtime setup checkpoint — 2026-10-15

The selected fixed-workspace method now passed naturally on API36/x86_64/4KiB,
WebView155. The run authenticated both original storage/transfer service identities
before ACK, observed their kernel retirement, removed the exact prior diagnostic
pair and the new installations, and shut down the guest normally. Raw method time
was6.712s. Candidate build/lint/inspection and ordinary restoration/inspection passed
(129 candidate tasks;149 ordinary tasks,2m37s). Root independently verified current
ordinary APK hashes/ZIPs,36 recipe rows,69 health resource records and70 exact
log-snapshot hashes/deadlines. No actual snapshot required pending-line completion;
the47 local collector controls supply that correction's negative/delay coverage.
Protected resource counters were zero; peak6,012,276,736 bytes.

Receipt: `.scratch/P-051-workspace-collector-completion-composition-2/`
`run-mgHfKTvU/result.json`, SHA256
`b30be37e52e21e0e62405f5756cccf28710802c9142d3a591c18a4f1ad3fb557`.
Fresh independent Astra/high review approved this exact bounded transaction and
Android composition, resolving the previous P1 original-role/retirement blocker.
Reviewer `/root/workspace_android_current_rereview` used fresh context and found no
new blockers or missing bounded checks. Actual report:
`.scratch/P-051-android-workspace-independent-review-1/review-report.md`, SHA256
`265c1c7e5bbc29fa3d68f87dd62a77603c474c366328700cad6098f912bae828`.
Root read the complete report and recorded its scope. This is one fixed workspace/native
assertion method and same-UID service/installation retirement evidence, not complete
helper/descriptor/quota retirement, production transfer, scanner or UI authority.
Other raster/backend and full-plan gates remain open. No feature is enabled by this
receipt. Historical failures below remain failures.

The ordinary transfer-only integration now has bounded independent approval.
Direct adoption of the layered candidate would also pull in unfinished
raster/received classes; this increment rebases only the transfer transaction onto
the ordinary storage/profile interfaces, preserving raster refusal. The approval
covers version-5 profile/recovery, Source/worker authentication, native-module and
private-process composition as prerequisites; activation and broader gates remain
open.
Implementation analysis: `.scratch/P-051-production-workspace-integration-2/ticket.md`.

The ordinary transfer-only source is now in the working tree, including the
source-built four-ABI native module and private service. Actual continuation
`P-051-production-workspace-integration-5/ordinary-build-3Yz7IZaQ` passed normal
Java25 compilation,796 JVM tests with no failures/skips, app and library
debug/release assembly and lint (app274 warnings per variant, no errors; library
no issues). It retained the successful source-identical native producer from the
earlier failed app compilation; that earlier whole result remains failed.
Root checked fresh app/compiler/test/lint/APK evidence separately and recorded
zero resource-event deltas. Actual artifact inspection now passes for both AARs
and all three APKs, including exact native/Java inventories, diagnostic exclusion,
policy XML and signing state. Finite checker corrections resolve actual compiled
resource identities/optimized paths and retain an exact reviewed positive pin for
the compiler's optimized release-ARM64 guard comparisons. The app/artifacts did
not change for those corrections; all three earlier inspections remain failed.
Receipt: the same run's `artifact-inspection-4/root-adoption.json`.
No Start/Accept, scanner, preview, Keep or Send entry is enabled.

### Ordinary transfer-only integration accepted — 2026-10-15

Fresh independent reviewer `/root/ordinary_transfer_integration_review`, model
`gpt-6-astra`, reasoning effort `high`, `fork_turns=none`, returned **APPROVE**
with no required code findings or unresolved validation for this bounded scope.
Root read the complete report and accepted the same prerequisite scope. Report:
`.scratch/P-051-ordinary-integration-review-1/review-report.md`, SHA256
`54ad60d5bbbe6a30141c7119ab96327eb88ba3433ff7df3807be7b51d8dd7094`;
reviewed input index SHA256
`c42a7488c40365c9bdf47566523fae9df721b9559ef4f9aae818067cc25b182a`.
The review includes the explicit staged module README/hash pair and the exact
505-target integration plus vendor/factory corrections; the 855-source selection
was independently rechecked. The later factual approval-status wording is a
documentation-only adoption, with the README's matching source-input hash.

Accepted recorded evidence includes the ordinary build above;81 natural native
host tests in each ordinary/race mode reused by exact source equivalence; the
single ordinary Binder caller-refusal method in `local-test-Kb9QY7w3`; and the
controlled ordinary-v5 workspace/cancellation transaction in
`P-051-transfer-profile-runtime-binding-1/run-hQKzYYrg`.
The changed-profile gate also passed in
`P-051-v5-profile-runtime-binding-1/run-gppygvvL`: five exact natural recovery
methods, seven matching private-storage native SIGABRT/ESRCH observations,
metadata41264/41265-byte file boundaries, synthetic v3/v4 retained-byte migration
and v5 restart, and unchanged charged same-boot unknown-worker refusal. Exact
raw method/native/installation/cleanup evidence is indexed in the reviewed packet.
Actual scope is API36/x86_64/4KiB, WebView155.0.8059.43; no actual kernel reboot
or external worker/helper retirement was proved. Guest shutdown was natural,
owned packages were removed and238-task ordinary restoration/helper6 completed.
The next serialized diagnostic replaced live outputs; no present-live-artifact
rehash is claimed. Restore and recheck ordinary artifacts before later use.

The three failed recovery support attempts and canceled broad ordinary selector
remain failed. Workspace277/recovery347 socket events remain unattributed;
protected memory/OOM/PID deltas were zero, without a performance claim. This
approval does not establish complete Java/Binder/JNI/Go memory or helper/descriptor
retirement, production source/classification, network/TLS/operator/route admission,
ARM/all-device runtime, raster/scanner, preview/Keep/Send/Receive or publication.
Optional unused trust-alternative cleanup is deferred. P-051 remains in progress;
all dependent activation gates stay closed.

### Earlier setup failures and corrections

The corrected live-binding diagnostic has now compiled with candidate lint and
artifact inspection passing. Its source keeps the original assertions/deadlines
and moves the rendezvous before normal binding release. The current-pair prestate
helper is bound to the exact retained target10216/test10219 with no actor/quota
claim. Configuration passed with all146 tasks skipped and12 unchanged ordinary
outputs. Source packet:
`.scratch/P-051-workspace-live-rendezvous-correction-1/`.

The subsequent actual run `run-5Xprf4Qm/` failed during boot health before
instrumentation or prestate cleanup: the live log reader rejected an incomplete
line. Its exact-size read can end mid-write; the failed prefix was not retained,
so the exact bytes remain unknown. The final4,493,107-byte complete log is not
retrospective evidence of that read. Do not infer a diagnostic-code failure or
runtime success. Selected correction is bounded full-prefix completion inside
existing deadlines, with no trimming or weakened integrity checks; causal report:
`.scratch/P-051-live-collector-partial-line-analysis-1/report.md`.

Ordinary restoration/inspection passed (149 tasks,2m39s), all168 recipe rows and
current ordinary APKs were root-verified, all four original candidate lint formats
were captured, and the guest retired normally. Resources stayed zero, peak
4,650,942,464 bytes. The prior diagnostic installations were untouched. Whole
FAILED result SHA256:
`1a520b352c4c72a51cdd6889585b579d75c70a75433e2acae4c39e5c21aa95fe`.
Actual original-role capture, natural method verdict, retirement and review remain
unverified. The earlier failure that motivated the live-binding correction follows.


The exact three-alias guard correction passed actual Gradle configuration-only
validation with all 146 task lines skipped and all 12 ordinary output files
unchanged. The full attempt at
`.scratch/P-051-workspace-alias-correction-1/run-M7opZjdT/` then passed native/Java
build, candidate lint and artifact inspection. Actual instrumentation started but
completed no method: external observation captured the storage process, then
`pidof` returned empty/status1 for the transfer role. The original whole result
remains FAILED, SHA256
`dddde789685190dfdcc406b88fcdf1ef44bdc3cb2a360f1e082d79d2719bb4b3`.

Saved logs show the transfer process started and deliberately retired before the
JUnit after-method rendezvous. The fixture releases its storage binding in finally
before that rendezvous, so original-role observation is too late. Analyze an earlier
rendezvous inside the existing binding scope; do not restart/rebind the retired role
or interpret missing pidof output as retirement authority. The separate late lint
capture also failed because its symlink resolved the evidence root to runtime9;
this is a recipe-context defect, not an actual lint error or permission to recreate
missing candidate evidence.

Ordinary restoration and artifact inspection passed (149 tasks, 1m27s), protected
source/context/staging stayed exact, and the guest powered off normally without
forced signals. Resource counters stayed zero; peak was 6,003,204,096 bytes. Both
new diagnostic installations remain intentionally preserved after incomplete role
capture; no actor/helper/descriptor/quota retirement acceptance follows. No APK
copies were retained. Source-lifetime reassessment precedes the next selected
correction; actual runtime acceptance and fresh independent review remain open.

## Current native integration checkpoint — 2026-10-14

The current platform-factory native module passed generation and linking for
arm64-v8a, armeabi-v7a, x86_64 and x86. All 20 bounded commands passed, including
the required factory symbol, ABI/API26/16KiB binary and diagnostic-exclusion checks.
Peak memory was 717,426,688 bytes with zero resource events. This is native build
evidence, not Android runtime or usable sharing verification.

The first actual attempt failed because Go's vendored build selected a stale
core copy missing the working-owner method and accounting helpers. The correction
aligns six vendor paths to their existing current core bytes and verifies the
complete 17-file core mirror (excluding only go.mod). No ownership call, protocol
requirement or source-validation guard was removed. Original failed inputs and
logs remain preserved. The corrected module has 479 pinned source/configuration
leaves; no source/vendor/toolchain/cache trees were duplicated.

Local receipt: `.scratch/P-051-production-platform-native-execution-2/`
`run-native-k0ioccnr/result.json`, SHA256
`61a028cba2f3a295ed98c5b440ec8b336606b708f1a14fdfc10502fac24d6186`.
The next build must compose this module with the current private-service,
application and raster sources. Earlier 468-leaf module compiler packets cannot
establish that integration. Full Android build/lint, runtime and independent
integration acceptance remain pending; scanner and publication gates stay closed.

Subsequent Android composition attempts reached Gradle configuration but failed
before building the candidate. Recorded causes were a Groovy variable shadow,
late native-path selection, a redundant versioned library-plugin request, and
generated Java/JNI Providers rejected by the current Android SourceSet API.
The supported DSL finalization and root-selected plugin corrections passed their
previously failing configuration steps. Generated-source wiring is being corrected
through the public variant API; the next attempt first checks the whole task graph
without executing build tasks. These are unresolved build-integration issues,
not successful Android verification. Compiler 5–7 ordinary restoration and artifact
inspection passed; each whole candidate receipt remains FAILED. Evidence is under
`.scratch/P-051-production-native-consumer-compiler-{5,6,7}/`.

The generated-source correction subsequently passed the configuration-only graph
check and real native generation, Java compilation and debug AAR assembly in
compiler 9. The whole app build then failed because the isolated settings file
resolved the vendor repository relative to its temporary settings directory.
Ordinary restoration and inspection passed. Compiler 10 corrected that repository
path, but its configuration-only check exposed ambiguous Android library artifacts
when the vendor verifier depended on raw configurations. No candidate tasks ran in
that check; all 12 recorded ordinary output hashes remain unchanged. Peak memory
was 945,639,424 bytes with zero memory events. The verifier's artifact selection
must be corrected before another full build. Evidence:
`.scratch/P-051-production-native-consumer-compiler-9/run-REwgA7Fs/` and
`.scratch/P-051-production-native-consumer-compiler-10/run-heN49h3L/`.

Compiler 11's strict public artifact views corrected the ambiguous selection while
retaining all four dependency closures and pinned/class checks. Its configuration
check passed, and the full build passed native generation, module compilation,
vendor verification and the 125-source app compilation. It then failed compiling
two JVM tests that referenced host-only JDK interfaces absent from Android's
compiler API surface. Ordinary restoration and artifact inspection passed, with
2,454,396,928 bytes peak and zero resource events. The bounded correction uses
reflection on the same real public host interfaces, preserves kernel/allocation
assertions, and selects both affected classes plus the original four tests (31
methods). Its Android/JUnit execution is pending. Evidence:
`.scratch/P-051-production-native-consumer-compiler-11/run-7ZAIko8H/` and
`.scratch/P-051-android-jvm-host-api-tests-1/`.

Compiler 12 then passed all 31 selected tests (4 source-receipt, 7 process-observer,
20 classifier; zero failures/errors/skips), both app compiler phases and Android
package assembly. Native-module lint passed. App lint blocked the whole result
on one API-level issue: `OwnedRasterBirth` implements the API29-only
`ZygotePreload` interface while the app minimum remains API26. Its loading and
caller boundaries require a focused correction; this is not permission to raise
the minimum or suppress the check. Ordinary restoration and artifact inspection
passed, with 3,738,906,624 bytes peak and zero resource events. Evidence:
`.scratch/P-051-production-native-consumer-compiler-12/run-tXOfanWv/`.

Compiler 13 isolates the API29 preload interface in a nested callback, leaving
the ordinary raster helper loadable without that interface. The actual candidate
Gradle build, APK assembly and app/native lint passed. The whole verification
result remains **FAILED**: AGP overwrote the requested JUnit report destination,
and the verification script found no retained XML before ordinary restoration
removed the default build directory. Therefore this run does not establish the
exact selected test counts or complete candidate artifact inspection. The prior
31-test compiler-12 result remains evidence for that earlier source selection
only. Ordinary restoration and artifact inspection passed; peak memory was
3,447,128,064 bytes with zero memory-limit or OOM events. Correct the report
destination through the supported unit-test configuration callback before the
next composed verification; do not infer missing results from Gradle success.
Evidence: `.scratch/P-051-production-native-consumer-compiler-13/run-2zVMT6g8/`.

Compiler 14 corrects report registration through the public unit-test callback and
asserts the final XML destination before execution. Configuration-only validation
passed. Its first full run was interrupted by the desktop restart after Gradle
success; all 31 XML method results were retained, but artifact/restoration/resource
completion was unavailable, so that interrupted run is not a whole pass. After
confirming no old build scope survived, the complete existing guarded check passed
in `run-5z9eXRD6`: all 31 exact methods, Java25 app/native compilation, APK/AAR
inspection, app/native lint, native initialization/factory and API29 helper-boundary
checks, and clean ordinary debug/test/unsigned-release restoration and inspection.
There were zero resource events; peak memory was 3,849,265,152 bytes. No extra
binaries were copied. This closes the composed build check, not Android runtime,
independent implementation acceptance, scanner admission or usable sharing.
Evidence: `.scratch/P-051-production-native-consumer-compiler-14/` configuration
`run-7dCfW013`, interrupted `run-DFt239C9`, and complete `run-5z9eXRD6`.

## 2026-10-15: real workspace ownership transaction

The composed private service could not pass its workspace prerequisite: storage
asked for a native owner before reserving/binding, but the owner could only exist
after that bind. A staged correction separates local pre-reservation eligibility
from authority. The real private worker claims its original native owner once for
the exact job/worker/action/generation/source/length, then storage requires the
matching authenticated witness before opening the source. A fence blocks new
OPEN/READ/FINISH while preserving the exact already-owned cancellation/close path;
failed requests retain sequence continuity so they cannot strand cancellation.
This adds no scan or publication receipt and does not implement the still-required
production selected-post producer.

The first actual native validation passed 81 methods in ordinary mode and the same
81 under the race detector: native40, core36, rendezvous4 and websocket1 per mode.
It retains all 78 inherited methods and adds three workspace cases. All eight
batches passed; source/spec/staging were preserved, temporary helper directories
were removed, resource events were zero and peak memory was 882,012,160 bytes.
Generated Android bindings, SDK compilation, current private-service execution,
full ownership/retirement checks and fresh independent review remain required.
Evidence: `.scratch/P-051-transfer-workspace-ownership-source-1/` and
`.scratch/P-051-transfer-workspace-host-preparation-1/run-eucp5mhy/result.json`.

## 2026-10-14 received-content implementation checkpoint

The staged receive transport and incoming storage components have independent
approval within their recorded scopes. The new received-content classifier is
implemented and passes 322 JVM tests: 280 existing storage/codec/raster tests,
15 classifier tests and 27 ordinary archive-parser tests. Its 33 main sources and
16 test sources compile with Java 25 against the actual Android SDK and selected
dependencies. The successful run used 463,466,496 bytes at peak, with no resource
events. Fresh Astra/high independent review returned **REWORK**: a quoted-printable
decoder can allocate beyond the reserved parser workspace before refusal, and
MIME-identifying fields after sniff limits can incorrectly produce opaque
classification. Both findings have executable counterexamples and were subsequently
corrected as recorded below; the original passing suite alone did not establish
component acceptance.

Classification uses the exact owned received bytes. Identified malformed post or
archive data is refused; unrelated bounded files remain opaque. This class result
does not grant scan admission, preview, Keep, Send or Downloads. The classifier's
source/workspace ownership remains retained; Android receive integration, native
producer accounting and actual retirement remain incomplete. ClamAV/LibreAV are
still deferred. These component results do not establish a usable sharing flow.

Local evidence: `.scratch/P-051-received-classification-sdk-host-preparation-3/`
`run-qpowi80x/` and the independent review packet
`.scratch/P-051-received-classification-independent-review-1/`. Earlier compiler,
test-classpath and accounting-expectation failures remain preserved in their
original runs. The corrected run selects the same full 322-test suite.

The subsequent correction now passes all **336 JVM tests**, retaining the earlier
322 and adding header-order, allocation, multipart, cancellation and decoder
compatibility coverage. The validation-only quoted-printable path counts decoded
length without the upstream growing blank/diagnostic buffers; identification scans
the complete bounded initial header section before strict parsing decides admission.
Ordinary archive decoding is unchanged. Java 25/SDK compilation covered 33 main and
18 test sources. Peak memory was 474,767,360 bytes, with zero resource events and
protected source/SPEC/staging preserved.

The first correction run failed two checks: whitespace before a soft line break
was incorrectly refused, and a new test incorrectly assumed malformed hexadecimal
escapes must be refused. The successor fixes the flush behavior and pins the actual
ordinary parser behavior while retaining all parity cases. Failed evidence remains
preserved. Final passing evidence is locally recorded in
`.scratch/P-051-received-classification-sdk-host-preparation-5/run-39dg5ngz/`;
the exact correction review packet is `revision-brief.md` in the existing independent
review directory. The initial re-review dispatch was blocked: both resuming the
original reviewer and starting a fresh Astra/high reviewer failed with
`agent thread limit reached`.
The next continuation successfully dispatched fresh Astra/high reviewer
`/root/received_classification_correction_review` against the same correction packet
and prior findings. The reviewer returned **APPROVE for the bounded local classifier correction**: both
original findings are resolved and no required local validation remains missing.
Its independent 50,000-case decoded-length/refusal comparison also passed. The
verdict and retained probe evidence are in `revision-report.md` and
`correction-probe/` beside the review brief. Android integration, native accounting
and retirement, scanning, preview/library and usable sharing remain unfinished;
this scoped approval does not activate them.

## 2026-10-12 current Settings verification checkpoint

Settings remains staged and unaccepted pending the final required checks and fresh
independent review. After the disjoint reviewed storage integration, the current
combined source ran 190 natural JVM cases (129 storage and 61 Settings/adjacent
regressions), all passing. Candidate debug/test assembly, lint, artifact admission,
and clean ordinary debug/test/unsigned-release assembly and lint restoration passed.
The compiler-only job recorded zero memory/PID/socket-limit events and a raw peak
of 2,902,020,096 bytes. It started no emulator and made no SPEC or live Settings
source change.

The corrected current Android 16 baseline then passed all 14 natural device cases;
the large-text portrait method passed its four-language checks. Both restored the
exact original five guest settings, preserved source, restored ordinary artifacts,
retired their emulators and recorded zero resource-limit events. Their raw peaks
were 5,624,152,064 and 6,068,191,232 bytes. Current landscape and minimum-API checks
and fresh Astra/high re-review remain pending. Earlier failed modern and historical
API26 observations retain their original scope; none is promoted to current proof.
These checks do not activate transfer, scanner, library, TLS or publication paths.

The current large-text landscape four-language method subsequently passed, with
exact guest-settings/source/ordinary restoration and natural emulator retirement;
raw peak was 5,604,659,200 bytes with zero resource-limit events. The current API26
baseline ran all14 natural cases but failed one: the feedback-race method's default
physical Save click was rejected before activation. Captured InputDispatcher names
the InputMethod window as the target, owned by UID10055 rather than the test app's
UID10077. The other13 cases passed. The failed job restored guest settings, source
and ordinary artifacts, retired its emulator and recorded zero resource events;
its result remains failed. Select only test setup closure of the keyboard before
scroll/physical click, preserving the actual click, held-gate/real-callback race and
original five-second settlement assertions. No application behavior change is
selected. Current minimum-API confirmation and independent review remain required.

The selected one-line test setup correction compiled and passed lint and ordinary
debug/test/unsigned-release/lint restoration, preserving the exact application and
JVM inputs from the passing190 run without repeating those tests. Corrected current
API26 and API36 baselines each passed all14 natural cases, including the physical
held-gate/real-callback race; guest settings/source/ordinary restoration and natural
emulator retirement passed. Raw peaks were 4,902,866,944 and 5,391,093,760 bytes,
with zero resource-limit events. The application APK is byte-identical to both
completed large-text profiles; their selected four-language method and helpers
are unchanged. Those profile results retain their original fixture scope rather
than claiming new executions. A fresh-context Astra/high re-review of the full20
app files and current architecture proposal is running. No live Settings source,
SPEC change, transfer or scanner activation is applied by these results.

### 2026-10-12 reviewed Settings integration selected

Fresh-context `/root/sharing_settings_current_independent_review`, requested
`gpt-6-astra` at high effort, returned APPROVE for the bounded20-file local Settings
change and architecture delta. Both prior P2 findings and required runtime checks
are resolved within that scope. Exact diff SHA256 is
`7ba6fd2ad9daae9d709ca75e43adad2350e08c9f784da3409547589bab038a48`;
report SHA256 is
`e5cc68e52831b9aac9c99c2c7ba7539d75f5c844f29bdb06907fc2620dec76b1`.
All diagnostic owners have retired. Integrate only approved bytes after checking
their captured existing bases/absences; preserve staging, SPEC, storage and native
routing. Then run the61 affected config/store/gate and adjacent JVM cases, ordinary
debug/test/unsigned-release assembly and lint and inspect package/component
exclusion. This deliberately retires completed producer input guards; future
I2P/pixel preparation must compose the newly integrated context. Source validation
and integration add no transfer/scanner/TLS/publication authority. The full ticket
remains in-progress.

### 2026-10-12 local Sharing Settings integrated

Exact20 reviewed app/source/test/resource files and the reviewed architecture
delta are now in ordinary sources. Staging and SPEC were preserved. Fresh ordinary
integration ran all61 affected JVM cases without failures/errors/skips; debug/test
and unsigned-release assembly, lint and actual package/component checks passed.
The normal non-exported SharingServersActivity and configuration classes are
present; the new opt-in instrumentation remains isolated from ordinary execution,
and worker/router diagnostic components are excluded. Raw compiler peak was
3,468,820,480 bytes with zero resource-limit events. Architecture's pending-review
wording now records the actual bounded approval and validation. No new ordinary
device run, broad accessibility/privacy/durability or transfer capability follows.

The local Settings component is complete; P-051 overall remains in-progress for
the public transport/Android trust/native route/storage/scanner/lifecycle and
delivery UI gates. Preserved profile receipts' generic fourteen-case scope wording
does not change their actual one-method four-language counts; the suite's old
thirteen-method comment is historical descriptive text, not result authority.

## Problem and evidence

On 2026-10-10 the user chose live transfer for the first version, with Receive later
visible but disabled and explained as unavailable. This selects investigation of
live delivery. The exact B-11/D-4 amendment was subsequently approved on 2026-10-10
(as recorded below); no relay operator is selected. ClamAV and LibreAV integration are deferred. New user-content publication still
requires the separately accepted scan gate; this investigation uses synthetic bytes
only and cannot enable a product send/preview/library entry point.

The prior transfer research identifies Magic Wormhole file-v1 via William v1.0.8
as a candidate. Official tag resolves to commit
795c9ff8954878efb6b0d5da0d477f84e57e782d. Root retrieved its 36-file source archive
into ignored `.scratch/remaining-transfer-gate-1/upstream/`; source receipt records
the observed archive/file identities. Official HTTPS retrieval is not an independently
published archive checksum or publisher signature.

Unmodified receive advertises transit hints before returning an offer and tries
direct connections first. Mailbox dialing lacks session injection, receive queues
are append-only, and accept/reject use background contexts. Transit record allocation
uses an unchecked peer length. These are concrete control seams, not proof that a
small maintained patch will satisfy the complete Android transfer contract.

## Approach and boundaries

First test a scratch-only copy of the pinned library on the host, using controlled
local fixtures or injected connections. Retain the original source unchanged.
Patch only existing transport/rendezvous/receive/send boundaries; retain upstream
PAKE, HKDF, secretbox and wire protocol. A per-session immutable relay-only policy
must remove interface discovery/listening/direct hints and ignore unapproved peer
relay hints on both directions. Inject mailbox/transit dialing; cancellation owns
and closes admitted connections. Bound records before allocation, mailbox frames
and queues, and announced/stored length. No peer-selected local filesystem paths,
archive extraction, process-global environment mutation, public relay session or
real-user bytes belong in this gate.

File-v1 completion is acknowledgment-based: requiring peer EOF before acknowledgment
can deadlock an honest sender. Distinguish exact authenticated stored payload and
crossing-record refusal from a promise to detect every later surplus record after
completion. Do not silently claim the latter. The diagnostic may use explicit
finite protocol limits; they are proposed maintenance policies, not accepted product
coverage or limits.

Alternatives: retain unmodified William (fails the stated controls); test a narrow
maintained patch (selected discriminator); compare croc/Rust if the patch expands
into a replacement transfer engine. Later encrypted relay storage remains deferred,
not an extension of this live test. No new cryptography or Android bridge is selected
until the host seams are supported.

## Implementation and test plan

1. Preserve original source/receipt and prepare an isolated patched copy and focused
   tests; inspect the full diff and selected socket/queue paths before execution.
2. Resolve only pinned Go modules with Go checksum verification in scratch-owned
   caches, toolchain auto-download disabled. Serialize the bounded job using the
   existing local test lock; retain logs and failure evidence.
3. Use independent malformed wire fixtures and cancellation controls: too-short/
   huge record lengths, ciphertext authentication failure, nonce ordering, early
   EOF and crossing the announced remaining count. Verify no oversized allocation,
   no accepted completion on cancellation and exact successful stored bytes.
4. Demonstrate sender and receiver never discover/listen/dial peer-direct endpoints,
   and injected routes see only fixed approved mailbox/relay destinations. Test
   hostile hints and stalled dial/read/accept/reject. Require finite socket/goroutine
   retirement; unresolved cancellation prevents acceptance.
5. Brief implementer correction check, then fresh Astra/high independent review of
   the exact bounded host result. Missing Android/API26/ABI/16 KiB, real SOCKS/Tor,
   Python-reference interoperability, relay TLS/operator policy, power/size and
   product UI checks remain named, not inferred from host tests.
6. Only supported feasibility outputs lead to the exact independently evaluated
   live-transfer amendment and explicit user SPEC approval before product wiring.

## Acceptance

- [ ] Narrow patch preserves upstream crypto and file-v1 protocol with explicit
      acknowledgment/remaining-record limits.
- [ ] Controlled positive and hostile/cancellation cases support relay-only,
      frame/queue/record bounds and owned retirement on both directions.
- [ ] Exact source, dependencies, commands, results and limitations are retained.
- [ ] Fresh Astra/high verdict is recorded for the bounded result.

## Verification and completion

Four bounded offline host runs compiled and exercised synthetic local transfers.
Two independent reviews returned REWORK; the exact corrected run4 component received
scoped APPROVE in round3. Controlled SOCKS/TLS and four cooperative Python CLI
interoperability positives subsequently passed and received scoped independent
APPROVE. Adversarial/reference and Android gates remain incomplete. No Android
transfer build or public relay operation has run. Host results
do not establish complete product feasibility acceptance.
No production delivery, release/signing, staging/commit/push or user-content send.
Conditional SPEC B-11/D-4 was approved and adopted on 2026-10-10; implementation
and its enabling gates remain incomplete.

## Root preparation checkpoint — 2026-10-10

The exact source report is `.scratch/remaining-transfer-feasibility-1/report.md`; its
record ceiling contains an arithmetic typo: 24-byte nonce + 16-byte authentication
overhead + 65,536-byte plaintext equals **65,576**, not 65,560. The implementer is
instructed to preserve that explicit 64 KiB plaintext policy and record the correction,
not silently adjust limits to pass tests. At this preparation checkpoint root had
acquired the complete official source; no Go module resolution or source execution
had run. An isolated implementer owned
only the separate patched scratch copy and focused synthetic tests.

## Actual host component results — 2026-10-10

Scratch-only patch modifies five pinned implementation files and adds two test files.
Root run1 passed 10 selected methods/20 subtests with race detection; peak442,781,696
bytes and no high/max/OOM events. Those source identities remain recorded separately.
Root then added only a full public SendFile/Receive composition test using synthetic
empty and 65,537-byte payloads, pinned upstream mailbox/transit fixtures bound to
numeric loopback, explicit route tripwires and bounded admission/fixture retirement.
The implementation source was unchanged. Run2 passed 11 methods/22 subtests with
race detection; exact source snapshot, diff, raw test stream and resource evidence
are retained in `.scratch/remaining-transfer-gate-1/` and `run-2/result.json`.

Root prepared only the exact pinned imported library/test module graph with checksum
verification and readonly unchanged go.mod/go.sum. Host Go1.26.9 was acquired into
scratch and verified against its official published SHA-256; the workstation Go
installation was not changed. The actual tests ran offline under the owned local
lock, MemoryHigh1GiB/Max2GiB/swap0/CPU2, 120s suite/180s process deadlines.

Brief correction check: original source/modules remain unchanged; patched files
match the frozen root run2 inventory. Only TestPURL methods execute; fixtures use
in-memory connections or owned loopback endpoints, with no public relay or user
content. Crypto primitives/protocol are unchanged; post-boundary surplus detection
is not claimed. Independent review is next; P-051 remains incomplete.

Missing: controlled SOCKS hostname/no-fallback and TLS/certificate/redirect fixtures,
full-client adversarial and stalled accept/reject/close retirement, Python reference
interoperability, native Tor/generation/DNS observations, Android ABI/page-size/AAR/
lifecycle/resource checks and exact endpoint/operator/product delivery approval.
No consumer scan/preview/library or actual product transfer was enabled.

## Independent review round 1 — 2026-10-10

Fresh-context agent `/root/live_transfer_host_component_review`, gpt-6-astra/high,
returned **REWORK** on the exact run2 snapshot. It reproduced three control defects:
HTTP Transport detaches the mailbox dial context, allowing cancelled sessions to
release admission while dial workers remain; Close's deadline cannot bound waiting
for a command mutex held by an unacknowledged message; unsupported readers execute
Seek before the in-memory guard. Exact identities and counterexamples are retained
in `.scratch/remaining-transfer-gate-1/review-round-1.md`. Passing synthetic transfer
results remain valid only for their exercised cases, not these omitted boundaries.

Correction plan: bind mailbox dialing and admission to the session's actual owned
workers, make terminal close wake command ownership before waiting for its mutex,
and perform reader type/nil admission before method invocation. Preserve protocol,
crypto, approved endpoint-only dialing, finite memory limits and scratch-only scope.
First add discriminating regressions for the review counterexamples; then correct
those existing ownership/admission seams, freeze a new source inventory, run the
bounded offline race suite and submit the diff since round1 for independent review.
No Android/product integration is selected by this correction. This is the first
substantive rework round; the complete feasibility acceptance remains unmet.

## Corrected host run3 — 2026-10-10

The corrected scratch source passed 14 selected methods/25 subtests/two packages
with race detection, under the same offline limits and pinned Go1.26.9. Root froze
all source files before execution and checked them afterward; run3 peak was
212,283,392 bytes with zero memory-limit/OOM events. The added tests distinguish
session cancellation from actual dial retirement and reject replacement admission
while retirement is held, exercise withheld ACK/concurrent Close and command exit,
and tripwire unsupported/nil reader invocation. Empty/65,537-byte full composition
positives remain included. No dependency pins, protocol or crypto primitives changed.

Root's brief correction check verified original/module preservation, unchanged
route/record/queue limits, actual guard placement, exact test selection and evidence
identity. Reviewed run2 is reconstructed/hash-verified separately to retain the
concrete diff since the first review. `run-3/result.json` and
`changes-since-round1.diff` record the exact result. Passing regressions do not
replace independent re-review or the remaining P-051 gates.

## Independent review round 2 and early reassessment — 2026-10-10

The same independent Astra/high reviewer returned **REWORK** after verifying the
exact run3 identities. All three round1 corrections are supported, but a public-API
counterexample closes an incoming message during a stalled relay handshake and then
starts a replacement Receive while the old Read/socket remains alive. Its cryptor
has not yet been assigned; the receiver connection is local to initialization,
transport.Close does not own it, and transit uses the original caller context.
Mailbox-only cancellation/retirement therefore cannot justify whole-session release.
Exact findings and reproduction are retained in
`.scratch/remaining-transfer-gate-1/review-round-2.md`. This is the second consecutive
substantive rework round. Reassessment occurs early because the same ownership class
crossed another component boundary, contradicting the narrow cancellation premise.

Original problem and acceptance remain: bounded relay-only single-file transport,
unchanged upstream crypto/protocol, no escaped work or replacement before retirement.
The initial patch treated mailbox dialing, rendezvous closure and IncomingMessage
closure as separately sufficient. Evidence now shows a mailbox child context and
an atomic admission flag cannot establish ownership of deferred receiver Read,
transit initialization and sockets. Component-local closes do not prove session
retirement. The successful wire/record tests and three corrected controls remain
useful; the patch as a whole is unapproved and not integrated.

Alternatives: adding another cryptor/socket-specific close could repair the observed
phase but leaves before-dial/initializing/read/reject transitions and shared state
without one lifetime rule. A session-owned cancellation context used by all admitted
paths, registered transit work/connections and synchronized IncomingMessage terminal
state addresses the cause but requires an explicit ownership map and discriminating
tests before further coding. Replacing the candidate (for example, a different
Wormhole implementation) would require new Android/route/interop evidence and is
not justified solely by these two findings. Process isolation could bound a later
Android worker, but does not itself repair this host protocol/admission contract.

Recommended next discriminator: map each session operation from admission through
offer, Read/Reject, relay dial/handshake, records, Close and replacement. Identify
the actual context, connection, worker and terminal-state owner for every transition.
Use the reviewer's public-API stalled-dial/handshake counterexample with race detection
to distinguish cancellation from proven retirement and closed-before/during-Read
state. Proceed with a focused session-ownership correction only if this map supports
a bounded change; otherwise compare the candidate rather than accumulating local
close hooks. No additional patch or runtime gate is selected by this reassessment
record. Preserve the exact failing snapshot, passing results and counterexamples;
do not relax acceptance or infer Android/product feasibility.

## Selected common session-ownership correction — 2026-10-10

The current goal continuation is progress from the previous turn's new, reproduced
ownership evidence and explicit scanner deferral, rather than an unchanged wait.
Root read the actual frozen code, second review and the implementer's phase-by-phase
causal map in `.scratch/remaining-transfer-gate-1/session-ownership-reassessment.md`.
That investigation supports correcting the original session boundary instead of
adding another receiver-socket close hook. The exact run3 source is preserved and
reconstructed/hash-verified separately before new edits.

Select the common private diagnostic session owner described in that report: one
child context across mailbox/transit, registered operations/actors/connections,
atomic sealing and retirement before replacement admission, and a synchronized
receiver terminal decision allowing Close to cancel an in-flight consumer without
waiting for its I/O lock. Keep non-waiting terminal request, operation exit and
bounded retirement observation separate to avoid an actor waiting for itself.
Subordinate mailbox goodbye must not terminate a successful payload session.
Late connections and cancellation callbacks remain accounted for through actual
close completion. Cleanup timeout retains admission and returns a truthful error.

Implementation remains scratch-only in existing lifetime/route/receive/send seams;
a small typed rendezvous actor-registration hook is permitted. No new protocol
actors, scheduler, retry engine, cryptography, public route or Android bridge is
selected. Stop and compare candidates if those boundaries cannot contain the fix.
Preserve original sources, reviewed snapshots/results, module pins and every existing
record/queue/metadata/payload bound and no-direct-fallback control.

Required tests exercise public SendFile/Receive and controlled received Close before
Read, during held relay dial/late connection, every handshake phase and record/ACK
blocking, plus Reject/Close and sender cancellation with delayed retirement. Use
explicit entered/closed/exited signals, race detection and numeric loopback/net.Pipe
fixtures; replacement refusal must precede proof of actual retirement. Keep all
previous malformed-wire/route/positive tests. Root owns bounded offline execution
after implementer freezes/releases source, then the brief correction check and
independent re-review. Two consecutive REWORK rounds remain counted; another
substantive REWORK requires renewed reassessment before further corrections.

## Released correction and host-only resource reassessment — 2026-10-10

The implementation agent released all mutations. Root verified the exact previous
run3 reconstruction: five existing implementation files changed and one new test
file was added; old test files and module pins are unchanged. Seven new public-API
regression methods are definitions only, not compiled/running evidence. Root's
brief correction check moved the final admission-flag store before retirement
notification, preventing a Close waiter from observing retirement before a fresh
transfer can acquire the now-free slot. No protocol/crypto/route bounds changed.

The corrected source snapshot is
`68af0764d1d0894d9b8ee5363fd6b5b5ea31751337d02fa460803559eac6b61b`;
full patch `da0473a718f679c58581767d39de9f278aedc078c324026a09b20718ad8064a7`;
since-round2 diff `9ebf1d8ef88d5e1b47bd1331376cb96b43dfe24ecb052cb24006e45677b0d278`.
The agent's pre-correction source/patch are separately preserved. Formatting
inspection passed; compilation/race results remain missing.

The prior goal turn was a verified wait on the same live implementation agent;
this continuation obtained its actual terminal handoff and froze the corrected
source. Heavy execution has seen4571,4585 and4938 MiB available, below the initially
selected6144 MiB floor. Inspection found no leftover owned Gradle/emulator/scanner
process to reclaim; the previous scheduled scan process is absent.

Causal resource reassessment: the host script copied the device runner's6 GiB
admission floor while independently enforcing a2 GiB cgroup cap. This job runs
only offline Go tests, no Android build/emulator/scanner; prior actual race-enabled
run3 peak was212283392 bytes. AGENTS.md's unchanged device-runner guard applies to
device work; that runner and the prepared Android build/runtime are not modified.
For this host-only job select a fresh runner with a4 GiB available-memory floor,
retaining MemoryHigh1 GiB/MemoryMax2 GiB/SwapMax0, CPUQuota200%, TasksMax96,
the exclusive local-test lock, offline pinned toolchain/modules,120-second suite
and180-second process deadlines, and exact frozen source verification. The floor
reserves at least2 GiB outside the job even if it reaches its full cap; cap/OOM
events or any nonzero test/race/process result fail rather than permit expansion.
This is a documented host resource policy, not a device-guard bypass.

Alternatives are waiting for6 GiB or moving the same host job to another machine;
neither improves its controlled resource envelope. Reducing/excluding regressions,
dropping race detection or launching uncapped is rejected. Ordered plan: preserve
the old runner, prepare/check the host-only4 GiB entry, execute under the existing
2 GiB systemd cap only when admitted, preserve terminal results/peak/events/source
identity, then independent same-ticket Astra/high re-review if checks pass. A third
substantive REWORK still requires reassessment; host success never proves Android
or full transfer/product feasibility.

## Actual corrected host run4 — 2026-10-10

The host-only4 GiB entry was admitted and ran under the requested existing2 GiB
systemd cap, with the cap asserted inside the runner. Actual command:

```bash
systemd-run --user --wait --pipe --unit=purl-p051-host-tests-4 \
  -p MemoryHigh=1G -p MemoryMax=2G -p MemorySwapMax=0 \
  -p CPUQuota=200% -p TasksMax=96 \
  bash .scratch/remaining-transfer-gate-1/run-host-tests-host-only.sh 4
```

Actual terminal exit0, observed session21840. Offline Go1.26.9 ran
`go test -mod=readonly -p=1 -race -count=1 -timeout=120s -run '^TestPURL' -json
./wormhole ./rendezvous` under a180-second process timeout. **21 methods,47
subtests and both packages PASS**, empty stderr, no failing event/race report.
Recorded cgroup peak232947712 bytes; all memory events including high/max/OOM0.
Frozen source remained identical after execution. The systemd terminal summary
reported1.5M after child exit; the retained cgroup peak file is the full recorded
job peak used here.

Evidence: `.scratch/remaining-transfer-gate-1/run-4/result.json` and raw JSON
stream SHA256 `573170d06c3339f3f09450894b334b2591a8bd3509b351905a21ef48f1b40fff`.
Fresh runner SHA256 `248b6e99eb009d3e317f00545d48cbc8a7bba9c5afbbf131abc785dda29edfc1`.
All seven new public-API lifetime methods actually compiled and passed, including
held cleanup/refused replacement, late socket closure, empty final ACK and parent
deadline. This is selected host-component evidence only. SOCKS/TLS/redirect,
complete adversarial retirement, Python reference interoperability, Tor/DNS,
Android ABI/page/lifecycle/resources and exact product delivery approval remain
incomplete. Two substantive REWORK rounds are still counted pending independent
same-ticket re-review; no whole P-051 or product acceptance is inferred.

## Independent round3 result and next controlled route gate — 2026-10-10

Same-ticket independent agent `/root/live_transfer_host_component_review`,
originally fresh-context gpt-6-astra/high, returned **APPROVE for the exact bounded
host component**. Report `.scratch/remaining-transfer-gate-1/review-round-3.md`
independently verifies all run4 identities and counts and replays the round2 public
Close-during-handshake counterexample: old Read retires before replacement admission.
All four prior findings are resolved. The replay is preserved locally under
`review-round-3-counterexamples/`, SHA256
`a49eb130c0f7f0199060b95d54a0a68406c71ee929a8844c467e456fe9d4084a`.
The two-REWORK sequence ends with this scoped approval; P-051 remains incomplete.

Select the already-required controlled SOCKS/TLS/redirect gate in a **separate
scratch copy** of the exact approved source. The reviewed implementation/module
pins/tests are immutable. Domain: both HTTP WebSocket mailbox and transit payload
reach the injected context dialer with fixed policy host:port; TLS is applied above
that connection by the mailbox HTTP transport. Current numeric-loopback tests prove
seam reachability but not domain-form SOCKS dispatch, route outage containment,
certificate validation or redirect refusal. No actual native Tor/DNS or production
Android route is inferred from the proposed fixtures.

Plan before coding: use only standard-library test support and the already pinned
mailbox/relay fixtures; no dependency/module changes. Own a numeric-loopback SOCKS5
fixture with explicit permitted domain-to-owned-endpoint mappings. A test-only
context-aware SOCKS adapter exercises the real library injection seam; this adapter
is not the selected Android route implementation. Preserve exact requested DOMAIN
addresses and own every accepted/forwarding socket and fixture actor through exit.
Public SendFile/Receive must transfer empty and65537-byte synthetic payloads through
that proxy, with fixed synthetic mailbox/relay domain names and no OS resolution in
the adapter. Report the narrow DNS evidence: observed domain-form proxy requests,
not an all-process DNS measurement or Tor anonymity guarantee.

Negative gates: unavailable/refusing selected proxy and stalled SOCKS handshake
cancel/retire without a direct retry; untrusted and wrong-host mailbox certificates
fail before mailbox HTTP admission; valid private-CA WSS full transfer is the
positive control; redirecting mailbox responses do not reach a distinct owned sink
or trigger an unapproved dial. Count actual backend admissions, proxy requests and
context/connection retirement, not only expected error strings. Do not change
process-global proxy environment or relax TLS validation. Use in-memory generated
synthetic certificate keys only. Bound all protocol reads/actor waits and preserve
independent cleanup even after assertion failure.

Alternatives: public proxy/Tor observations now would mix protocol and external
readiness failure; new general SOCKS dependencies or production bridge are not
needed to distinguish this injection seam. Standard-library test-only adapters
and controlled synthetic endpoints isolate the missing facts but still require
later native route/Android validation. Risks are fixture fragmentation/timing,
incorrect TLS hostname controls and test-only ownership leaks; public positive
transfers, independent wire receipts and entered/exited cleanup checks distinguish
those from product containment. If implementation changes are needed, stop and
report the exact failing control before altering the approved source.

Ordered work: prepare new test file/report in the separate copy; root checks source
and freezes the exact new snapshot; root runs all retained plus new TestPURL
regressions offline under the documented4 GiB/2 GiB host policy; root records exact
results and performs the brief correction check; same-ticket independent Astra/high
reviews the changed test/evidence scope. No new product/spec dependency or user-content
publication follows from host-only route success. Parallel reference-client work is
metadata/source/dependency analysis only until its distinct execution gate is selected.

## Actual controlled route run1 — 2026-10-10

Root added a same-origin redirect control before freezing: a foreign redirect alone
also encounters the fixed-host allowlist. The new test requires the permitted
mailbox host to receive exactly one HTTP request, isolating redirect refusal.
Only `wormhole/purl_route_test.go` is added; all39 approved files remain unchanged.

Actual session36631 exited0 under `purl-p051-route-tests-1.service`, with
MemoryHigh1G/MemoryMax2G/SwapMax0/CPU200%/Tasks96. Offline Go1.26.9 ran the
retained and new TestPURL suite with `-mod=readonly -p=1 -race -count=1
-timeout=120s`, wrapped in180 seconds. **29 methods,57 subtests and both packages
PASS**, empty stderr, no failed event/race report. Recorded cgroup peak297041920
bytes; every memory event zero. Exact40-file source remained equal after execution.

Evidence `.scratch/remaining-transfer-route-gate-1/run-1/result.json`; raw stream
SHA256 `21c67ff3042444211e0f383887cb8c6ae70b3d0b72ed063ab4608295c406547b`.
Snapshot SHA256 `006b4a8caf63841af9716a46b0952c4fd0986fb57218dd2961f734f183a3ab03`;
added-file diff SHA256 `525e7728aa0af4ceabe5fc94c996238c3b88fb15b98b6a167e770e572b088f28`.
These are controlled test-only adapter observations; native Tor/generation/DNS,
Python reference interoperability, Android and product gates remain missing.
Same-ticket independent review is next; no whole-ticket acceptance is inferred.

## Selected Python reference prerequisite — 2026-10-10

Read the completed bounded analysis at
`.scratch/P-051-python-interop-analysis-1/report.md`. Select one five-second
rootless user/network namespace prerequisite probe, after the actual route job
has retired. Run only `unshare --user --map-root-user --net` with an owned script
that enables its namespace's loopback and records namespace identity, links,
addresses and routes. Compare namespace inode with the host and require only
loopback/no non-loopback or default routes. No host network/security setting,
privileged workaround, client/dependency import, relay or socket is selected.
Use the existing exclusive test lock, the4 GiB host admission floor and a bounded
128 MiB/one-CPU process scope. A refusal is an actual unavailable prerequisite,
not a reason to disable AppArmor or repeat it unchanged.

If rootless isolation is unavailable, select the narrower trusted cooperative
loopback reference gate for the four first file-v1 cases, with explicit numeric
owned mailbox/transit, scrubbed child environment, `--no-listen` and bounded syscall
receipts. That gate can establish wire interoperability; it cannot establish
pre-connection containment of malicious reference hints or all-process DNS privacy.
Do not patch the Python comparator into a different protocol implementation.
Positive interoperability is a discriminator before expanding negative controls.

After recording the actual prerequisite, prepare only a scratch-owned wheelhouse
and complete hashed dependency lock for unmodified Python Magic Wormhole0.24.0
on the existing CPython3.13.11, using official PyPI wheel artifacts. No system
installation, source-build fallback or scanner work. Exact interpreter, tooling,
transitive artifact/ABI identities and bounded acquisition precede offline isolated
venv installation and client tests; missing wheels stop that preparation lane.
The existing approved Go implementation remains immutable.

Actual prerequisite result: rootless `unshare` exited1 with
`write failed /proc/self/uid_map: Operation not permitted`. The supervisor exited0
after recording that refusal, which is not namespace success. Receipt
`.scratch/P-051-python-namespace-probe-1/result.json`; systemd unit
`purl-p051-python-namespace-probe-1.service`, invocation
`d0f1b6968c274d869bf114f67ac74771`. No client or host setting changed.
Root selects the documented cooperative loopback scope and delegates only the
new wheelhouse/hashed-lock preparation and separate four-case Go test source.
Neither lane may execute a Wormhole client before root freezes the prepared
runtime and source. Broader hostile-peer/native privacy gates remain open.

## Independent controlled route approval — 2026-10-10

Same-ticket fresh-origin Astra/high reviewer
`/root/live_transfer_host_component_review` returned **APPROVE for the exact
controlled host fixture/evidence change**. Report
`.scratch/remaining-transfer-route-gate-1/review.md` independently recomputes
source/diff/raw-result identities, verifies unchanged39-file approved base,
29/57/two-package counts, finite ownership, SOCKS DOMAIN, TLS and both redirect
controls. No blockers or executable corrections. The reviewer inspected retained
results and did not claim a second execution. Whole-P051 native/privacy, Python,
Android, adversarial and product/mandatory-scan requirements remain incomplete.

## Actual Python reference preparation and offline installation — 2026-10-10

Bounded acquisition completed:30 runtime wheels totaling14657273 bytes, all
checked against official artifact metadata, compatible tags and complete active
marker/extra closure. Preparation frozen inventory SHA256
`27cb2f840a6496e762614b220783dac777713b8e04bf215562a9c295b3e76868`;
runtime lock SHA256 `cb0da2d3d5c1be34864b91537633482634807fb9799cc4f1e2e56e922cb96afd`.
Source comparisons match ten indexed exact-tag members; this is not a complete
audit/signature verification. Acquisition peak171565056 bytes, memory events0.

Root inspected the report and verified the preparation/interpreter hashes, then
created a fresh scratch-only venv using the existing interpreter/seed. Two
`--no-index --require-hashes --only-binary=:all: --no-compile` installs used
only those local wheels (same pip25.3 then full runtime lock), with isolated
Python and a scrubbed child environment. Actual session97874 exited0 under
`purl-p051-python-offline-install-1.service`, invocation
`623c9e0750954a2e931e16d52cb81746`; `pip check` reports no broken requirements.
Thirty runtime distributions plus pip are installed; full installed file
inventory retained at `.scratch/P-051-python-reference-runtime-1/`. No system
installation, source build, network resolution during install, reference client
import or transfer was performed. The four-case harness remains preparation-only
until root receives, checks and freezes it with this installed runtime.

## First actual Python CLI gate failure and fixture diagnosis — 2026-10-10

Actual session21773/unit `purl-p051-python-interop-1.service` exited1. All retained
21 methods/47 subtests passed; the first Python→Go empty-file case failed, and the
remaining three cases were not run. Python exited1 naturally, only the owned
mailbox was contacted, relay admissions0, all case ownership retired. Cgroup
peak308256768 bytes, every memory event0, empty host stderr/no race report.
Exact source and2577-file installed runtime remained unchanged. Raw failure and
receipts retained in runner run-1 and gate evidence-1; failed source preserved
under gate source-run1, alongside original frozen manifests/config/diff.

Concrete cause: pinned `rendezvousservertest` emits `WelcomeServerInfo.Error` as
`json:"error"` without omitempty, so its successful synthetic welcome contains
`"error":""`. Unmodified Python0.24 `_boss.py:261` treats the presence of any
welcome error key as a rejection. This matches its observed rejection/exit before
transit. Go's own fixture tests do not establish Python-compatible success welcome.

Select one test-support-only correction in this separate gate: construct the
fixture's success welcome with type/welcome.motd/server_tx and omit absent optional
error/version fields. Retain the existing send helper, mailbox behavior and all
protocol/crypto/client/module source. This explicitly replaces the blanket39-file
immutability statement only for `rendezvousservertest/rendezvousservertest.go`; the
approved core and failed copy stay unchanged. No production change, Python patch,
looser acceptance or timeout increase. Freeze the new source/diff/config, rerun
all retained TestPURL checks plus the same four CLI positives once. An actual new
failure gets a distinct diagnosis; no unbounded fixture/server rewrite is selected.

## Actual corrected Python CLI gate run2 — 2026-10-10

Actual session21735/unit `purl-p051-python-interop-2.service` exited0, invocation
`f2b8adc362024351bc2fd9df94427486`. All four unmodified Python0.24 CLI positives
PASS: each direction at0/65537 bytes. Full selected TestPURL suite:22 methods,
51 subtests and both packages PASS with race detection, empty stderr/no failures.
Each case records CLI exit0, exact stored bytes/hash, checked Go API terminal
outcome, two mailbox HTTP admissions, one two-peer relay pair, actual record/ACK
framing and nonce order, attributable syscall receipts and natural group/fixture
retirement; no force kill or trace/log overflow. Original failed run1 is preserved.

Evidence `.scratch/P-051-python-interop-runner-1/run-2/result.json` with per-case
receipt hashes and resource peak/events. Executing pre/post checks verified all
source,2577 installed-runtime files and frozen artifacts. Source snapshot SHA256
`eaaa3491d961098a49848197c582ee8a532a14911bf158eb20717885928b8099`;
full changed diff SHA256 `ba146fbd8595f780fabd68c924408e13b2dbf125c5a236a14e14b7a85745dfa6`.
Only the added harness and selected test-server success welcome differ from the
prior approved core; production transport/crypto/modules remain identical.

This establishes four cooperative loopback file-v1 cases only. Reference
`--no-listen` is not hostile-peer containment; syscall observation is not
pre-connection enforcement or DNS coverage. The Go receiver's host test persists
its synthetic file after complete in-memory Read/automatic ACK, so durable
consumer-storage-before-ACK and mandatory scan admission are not established.
Rejection/password/fault/cancellation/adversarial protocol cases, native Tor/route
generation/DNS, Android packaging/lifecycle/resources, endpoints/operator and
exact product amendment remain missing. Same-ticket independent Astra/high review
of this exact bounded source/evidence change is next.

## Independent Python positives approval and selected refusal gate — 2026-10-10

Same-ticket fresh-origin Astra/high reviewer
`/root/live_transfer_host_component_review` returned **APPROVE for the four
controlled Python CLI positives only**. Report
`.scratch/P-051-python-interop-gate-1/review.md` verifies the complete40-file
source,2577 installed runtime files,89 installed reference package files against
the exact released wheel, all per-case artifacts and retained22/51/two-package
race-enabled outcomes. No blockers or new executable corrections. This approval
does not establish adverse-peer cancellation, Android or product delivery.

Select the next four required adverse outcomes in a separate copy of the exact
approved40-file source: each direction at65537 synthetic bytes, with receiver
refusal or same-nameplate/mismatched password. Domain: file-v1 metadata and PAKE
precede payload. Positive composition alone cannot show that explicit refusal
or key mismatch stops payload and retires both public API/CLI sessions. Use real
Go Reject/SendFile/Receive and unmodified Python CLI; Python refusal supplies
controlled `n\n` stdin without `--accept-file`, rather than EOF or killing it.
Wrong-password controls change only password words, retaining the numeric
nameplate to exercise actual peer authentication instead of waiting on a
different mailbox. Exact synthetic metadata must be received before explicit
Go Reject; no Read/storage admission on that path.

Plan before coding: preserve approved transport/crypto/modules/test-server and
all prior tests. Add only negative-case test code and the minimum harness
parameter to supply child stdin, with default empty stdin retaining all four
positive cases. Give distinct new evidence roots per test invocation so the
exclusive-create guard remains valid when both suites run. Retain existing
process-group/trace/log caps, per-case deadlines and exact owned numeric
mailbox/transit policy. No dependency acquisition, new package or production
entry point. Exact snapshot/diff and a brief correction check precede execution.

Acceptance: public Go rejection/terminal error and Python nonzero protocol result
before context expiration, natural child/fixture/session retirement, no receiver
file/partial creation and no payload pair/records. Do not call deadline/forced
kill a protocol refusal. Count actual admissions and trace destinations; sender
relay allocation before refusal can be legitimate (the Go sender opens it before
offer), while the refusing receiver must not establish a transit payload route.
No success assertion may be inferred merely from absence of an output file.
Record actual synthetic inputs unchanged, no peer-selected paths, and require
all adverse outcomes fail without introducing fallback or a permanent listener.
If retirement fails, stop the batch before any replacement, preserve evidence
and compare the precise failure with the expected causal phase.

Alternatives: fake peer messages would avoid testing the real CLI rejection/PAKE
behavior; timeout-only controls would confuse waiting with a deliberate rejection.
The real bounded adverse peers are the selected discriminator. Risks include
interactive refusal arriving at the wrong stage and legitimate sender relay
setup being misclassified as payload; strict metadata/terminal/actual wire
receipts distinguish those. After actual adverse cases and retained positives
plus TestPURL regressions pass under4 GiB/2 GiB host policy, use the same-ticket
independent Astra/high gate. Corruption/truncation/ACK faults and cancellation
phases remain a later selected gate; native/Android/operator/storage/scan/product
requirements are not narrowed by this stage.

## Actual four refusal/key-mismatch cases — 2026-10-10

Separate source41 files and unchanged2577-file Python runtime frozen before execution.
Root source check kept39 approved files identical; only bounded stdin/evidence-suite
seams and one negative test differ. Actual root terminal72823 exit0, unit
purl-p051-python-refusal-1.service invocationbfdee21b0c92472587ea81342eff6efa.
Full TestPURL race run passed23 methods/55 subtests/two packages, including the
four retained CLI positives and all four adverse cases. Explicit Reject/interactive
n\n and same-nameplate PAKE mismatch produced natural CLI exit1 plus typed Go
terminal outcomes before deadline. No adverse receiver output/partial/payload pair
or payload record; only Go-sender refusal had one legitimate waiting relay allocation.
All sessions, trace pumps, process groups and fixtures retired; no force kill,
overflow, stderr/race finding or memory events. Cgroup peak338231296bytes.

Evidence `.scratch/P-051-python-refusal-runner-1/run-1/result.json` records actual
per-case artifacts verified against hashes, pre/post source/runtime inventories,
raw stream and limits. Frozen source SHA256
`d15a808af480e3c78ad083945bdf0c07dad44ef962d3241275920a7e4de1c1c8`;
diff since approved Python source SHA256
`49f791cc552377ab180cd142b67a88ea6d34d0f2066a1dc9f721d75b72088b6c`.
Same-ticket independent Astra/high review is next. This is cooperative host
rejection/authentication evidence, not hostile-hint, native/DNS, Android,
durable consumer storage, scan or production delivery acceptance. Other
cross-client fault/cancellation and product gates remain open.

## Independent refusal gate acceptance and Android prerequisite selection — 2026-10-10

Same-ticket independent fresh-origin Astra/high reviewer
/root/live_transfer_host_component_review returned APPROVE for the bounded refusal/
key-mismatch gate only. Report `.scratch/P-051-python-refusal-gate-1/review.md`
SHA256 `35a550a8985938bf3de3f6ad865a31abcafc5c2239dd411c0a931813f32bfd2b` verifies source/runtime identities, all eight case artifacts and
23/55 race-enabled results. No blockers or executable correction followed review.
Whole ticket remains in progress.

Completed source analysis `.scratch/P-051-android-bridge-analysis-1/report.md`
identifies a supported primitive/chunk-callback seam, exact x/mobile pin
v0.0.0-20260908204917-8b95e45f8d3e (Go1.26 compatible with owned1.26.9), no installed
NDK/gomobile/gobind in inspected paths, and unsupported exported core types.
Select prerequisite preparation followed by ONE single-x86_64 synthetic bridge
AAR/Java11 load gate. No core import/production dependency or MVS drift is allowed
in this initial load discriminator. Exports use primitives/returned byte chunks;
JNI copies and explicit callback retirement must be tested, not inferred.

Preparation plan: use official exact x/mobile module/sumdb identity and same-pin
both tools, complete resolved module hashes/licenses and a selected stable official
Linux NDK archive/revision supporting API26/x86_64/arm64 metadata. Stage owned
scratch caches/binaries/NDK; never unpinned gomobile init/latest or shared SDK
installation. Root checks acquisition packet and executes bounded scripts under
existing4GiB admission/2GiB host cap/exclusive lock. Refuse absent/hash-mismatched
archives or unsupported metadata, preserve failures. Later offline bind has no
network resolver fallback and single ABI, no core import, no sockets/user files.
Exact AAR/JNI/classes signatures, callback errors/chunk bounds/thread/retirement and
ELF/package alignment need actual checks before Android load under unchanged
6144MiB policy. API26/36 are separate runtime cells; physical ARM64/16KiB/native
Tor/DNS/file-stage/scan/product behavior remain missing.

Alternatives: directly bind current core fails supported-type contract and hides
selected x/sys changes; host-only callback mocks cannot verify JNI copying/load.
A primitive gate selects the binding mechanism without claiming the core ready.
Full preparation graph/NDK data are missing now; source report is not toolchain
compatibility proof. The in-memory diagnostic SendFile and pre-return final ACK
must be resolved at a later explicitly selected owned-file/consumer contract,
without inventing scan-before-transport-ACK or weakening mandatory publication scan.

### 2026-10-10: mobile ecosystem comparison before custom bridge acquisition

Human supplied the official ecosystem list, pavelsof/mobile-wormhole and newer
iyox-studios/iyox-Wormhole. No completed prior Android-wrapper comparison was
recorded. Root selected bounded pinned primary-source comparison of those clients,
William Mobile and Dart bindings before full NDK/tool acquisition or a custom
bridge. Preserve the independently approved Go/Python prototype. Compare actual
ownership/streaming/ACK/cancellation/routing seams, Java integration, licenses and
maintenance evidence; recent commit dates alone do not establish fit or privacy.
No product or SPEC change follows the source-only comparison.

### 2026-10-10: existing Android binding comparison completed

Pinned primary-source comparison in .scratch/P-051-mobile-ecosystem-comparison-1
is complete; report SHA01afd524259627d744850f4747be41afee832c498915731de6f61b705d022d6c.
Root checked actual Iyox API/send/receive/cancellation and William callbacks,
client/pending wrappers against the report. Iyox head2026-05-05/release2026-03-23
is newer than William Mobile2025-12-07 and Pavel2022-09-13. Recency does not change
observed bridge constraints. Select reuse of William MIT primitive/callback/offer
API patterns with existing Java UI and approved patched core; do not adopt its
v1.0.6 graph, path sinks or cancellation slot. Iyox Flutter-specific bridge has
ALL transit abilities, automatic receive acceptance and inaccessible dummy cancel.
No alternate engine incapability, native-load, performance or privacy result follows.

The existing small no-core JNI/callback/lifetime discriminator remains selected,
now based on these existing binding patterns. Stop at that mechanism gate before
any production integration. Tools/NDK exact source-only packet is prepared but
full acquisition remains unperformed; no product/SPEC/source graph is changed.

### 2026-10-10: primitive host ownership gate and proposal review

Released no-core stdlib callback/chunk/offer mechanism packet informed by the
existing William Mobile binding patterns. Actual root session39032 ended0 under
2GiB host cap/exclusive lock: seven methods/nine subtests passed with -race,
including held callbacks, bounded cancellation waits, refusal of replacement until
retirement, concurrent decisions and safe uninitialized exported objects. Frozen
source rechecked afterward. Cgroup peak364691456 bytes, memory events zero.
Generated Java/JNI signatures, native load, Android/ABI/page-size behavior, core
transport, storage and routing remain unperformed; no production claim follows.

Comparison hold lifted after completed primary-source mobile comparison. Pinned
Android tool dependency acquisition actual session85371 ended0; real offline graph
check selected next. Full NDK and bind/load gates remain missing. Root alone owns
heavy execution; preparation agents only produce source in fresh scratch packets.

Draft B-11/live delivery and exact D-4 opaque-export clarification were independently
reviewed by fresh Astra/medium /root/live_delivery_proposal_review. Initial REWORK
found ambiguous announced-hash wording: file-v1 offers only filename/size; receiver
hash travels in ACK and is checked by sender, with no reverse success message.
Root produced a two-sentence correction in a separate proposal revision and requested
text-only re-review. Six-word48-bit generator and ACK-before-staging semantics were
independently confirmed. Exact human approval remains required; SPEC unchanged.

### 2026-10-10: exact live-delivery SPEC amendment approved

Same independent fresh-context Astra/medium reviewer resolved the sole hash-wording
finding and returned APPROVE FOR PRESENTATION for proposal SHA256
9923b0ee97531cd852c5dd81fa128f5b79cdf6894c9f388772623ce7b2f4cf8e.
The user then answered “Approve exact reviewed amendment”. Root adopted B-11 and
only the D-4 final paragraph, preserving B-10 and all other D-4 obligations. Three
editorial phrases identify approved choices as selected rather than proposed;
capabilities, limits and conditions are unchanged. Durable accepted design record
is docs/design/live-delivery-amendment.md. Scanner/operator/storage/Android/native
and other enabling gates remain open; no user-content flow is enabled.

Actual module acquisition/check and offline gomobile/gobind build succeeded.
The pinned22-path graph imports only four tool modules; no transfer-core import.
Actual build-tools session91988 ended0, cgroup peak648097792bytes/events0 with
inside-cgroup2GiB/CPU200%/Tasks96/Swap0 controls verified. Initial post-exit
systemctl receipts observed garbage-collected unit defaults; those are not actual
measured caps. A separate thin root wrapper now records/verifies controls and
peak while the cgroup is alive, leaving the original frozen packet intact.
Official pinned NDK acquisition session29689 ended0, exact size/SHA1 verified;
extract/compiler checks and actual binding/native load remain unperformed.

### 2026-10-10: NDK distribution metadata correction verified

Original check-ndk session96356 ended1 after extraction because the packaged
ABI metadata adds min_os_version fields absent from its source tag. Platforms and
all existing ABI fields match. Preserve that failed check. Separate correction
requires the complete original metadata plus exact release additions21 for the
four original ABIs and37 for riscv64; it does not drop metadata validation.
Actual session30764 ended0 after independently comparing every9532 retained file
and symlink against the same exact-size/SHA1-verified official archive, rejecting
extra files and checking modes, paths and selected API26 executables. Host clang
version passed. Peak1074524160bytes/high3354/maxOOM0 under actual2GiB cap. Receipt
ndk-check.json now records this exact scope; no Android code compiled or loaded.
Shared SDK and licenses unchanged. Actual bind/load gate remains next.

### 2026-10-10: actual offline Android binding/signature/ELF gate passed

Root corrected two fixture patterns and the JDK input model before execution:
normal Debian runtime/configuration symlinks are exact-mapped public file inputs,
with documentation/source/unused management links explicitly omitted; source-tag
NDK/Go/cache containment remains intact. No original preparation phase ran.
Actual input-freeze44816 ended0. Actual bind83517 ended0, producing a single
x86_64/nativeAPI26 AAR. All expected actual generated methods matched before the
unchanged Java11 consumer compiled into three classes. Generated bytecode is
Java8-compatible, consumer major55. Every native PT_LOAD has16384 alignment.
All command groups retired naturally, original source/tool/JDK trees rechecked,
exact locked graph retained with no transfer-core import. Peak1074425856bytes,
high9656/maxOOM0, final task count equals baseline. Root rechecked artifact/process
receipt hashes; AAR SHA3bcb2174401ca73edde6e976421591b5fc66ddd4f3b5fad41d4e3651b65f775f.

This is actual binding/compiler/static ELF evidence, not APK ZIP alignment or
Android loading/callback/copying/lifetime behavior. Select a standalone no-INTERNET
plain-Java diagnostic APK and one currentAPI36 emulator cell next, retaining the
frozen primitive and consumer; source-only preparation first, root builds/runs under
unchanged6144MiB guard and exclusive lock. API26/ARM64/physical16KiB and core/routing/
storage/scanner checks remain separate. Fresh implementation review follows actual
selected device evidence; host acceptance does not fill those gaps.

### 2026-10-10: first standalone Android build stopped before compilation

Root actual session86783 ended1 in cache copying, before Gradle or Android code
execution. The generic command wrapper applied its32MiB RLIMIT_FSIZE to copied
dependency files as well as logs; cp ended with SIGXFSZ(-25), with natural group
retirement. Evidence remains in .scratch/P-051-mobile-primitive-android-build-vpdu1nkz.
This is a diagnostic-runner defect, not a JNI/native compatibility result. Select
a narrow source-only correction allowing bounded larger cached-file copies while
retaining32MiB logs, finite commands, exact inputs and6144MiB/6GiB test guards.
The unchanged frozen primitive/consumer still require actual APK/device evidence.

Separately, source-only six cross-client fault preparation was inspected and frozen
as e25bb85324ea6285e25956d8aab08ce475fc4a0027a6586743f83dee7df0b018.
Root selected actual focused execution session68242 under the exclusive lock;
its result and the unchanged baseline regression remain pending.

Focused session68242 subsequently ended1 at compile time: the new named-return
fault helper lacked its final return statement. No fault case executed. Actual
cgroup peak596611072bytes, all memory events zero, no owned-unit survivors and
source/runtime post-equality passed. Preserve the failed run; select only the
missing return correction in a separate frozen packet before another focused run.
Baseline regression remains unperformed.

The cache-copy correction reached Gradle in session26716 but still ended1 during
plugin instrumentation. Three generated plugin jars were exactly33554432bytes:
the same global file limit also restricted legitimate Gradle output. This disproves
the copy-only diagnosis. Reassess at the command wrapper: separate32MiB log
accounting from bounded larger builder-file writes, monitor logs/deadlines while
the process runs, preserve all other controls. No native/APK test ran. The failed
build-vfj9__7a evidence remains intact; select one focused wrapper correction.
The missing-return-only fault correction is frozen separately; actual focused
session5292 is now selected, with baseline regression still gated on its result.

Corrected focused session5292 ended0: exactly two methods/ten subtests/six CLI
cases passed with race detection. Root checked each retained receipt hash and
concrete outcome: payload MAC/decryption refusal, payload and ACK truncation,
ACK MAC/decryption refusal, Close during a held payload read, and sender cancel
while its ACK read was held. Close/cancel retired Go admission before fixture
release. Every reference process exited naturally, all actors retired and no
source/runtime change or memory event occurred; peak643911680bytes. ACK failures
left complete receiver bytes where expected, without equating sender acknowledgement
with scan/Keep. Root selected unchanged23-method/55-subtest baseline regression
session12164 next; independent review follows actual results and correction check.
This controlled loopback evidence does not verify Android, storage or routing.

Unchanged baseline regression session12164 ended0:23methods/55subtests/two packages
and eight reference-client receipts passed with race detection. All clients retired
naturally, source/runtime equality passed, no memory events/survivors; peak460972032.
Root rechecked all14 focused/regression receipt hashes and made the brief correction
check against the selected six cases and unchanged core/original test bodies.
Fresh Astra/high independent review of this bounded gate is next; product sharing,
Android/native Tor/DNS/storage/scanner acceptance remains open.

Wrapper correction2 session21600 reached real Android tasks with the separate
artifact/log bounds intact, then ended1 because AGP9 rejects controlling SDK levels
in a main manifest uses-sdk element. The exact frozen diagnostic manifest contains
that element. Select a main-manifest-only derivative removing it, with unchanged
min26/target36 already in Gradle and unchanged actual merged-APK SDK assertions.
Java consumers, primitive, AAR, permissions/components and product remain untouched.
Evidence build-ln0dd2ft records natural process retirement, no monitor failure and
1,337,403,366bytes observed owned build output. No Android runtime result follows.

Fresh independent Astra/high reviewer /root/python_fault_actual_review (no inherited
context) returned APPROVE for exactly the six-case/four-framing-subtest controlled
numeric-loopback host gate. Report SHA109d4871780534c6f79934f69b3071c2469c4f8fbaa618bb00177d944df57917
in .scratch/P-051-python-fault-actual-review-1/report.md independently binds all42
current/41baseline/2577runtime files,14case inventories, raw events, traces and
natural retirement. No blockers or missing scoped checks. The review expressly
does not approve whole P-051 or Android/storage/scanner/Tor/DNS/product enablement.

Manifest-only correction3 session83671 assembled both diagnostic APKs, then its
dependency-record task failed on ambiguous main-app self-component variants in
AndroidTestCompileClasspath. Existing Java/native consumers compiled unchanged;
this is dependency bookkeeping, not native-load evidence. Select supported external
module artifact recording and a minimal completion of these exact APKs if source,
cache, saved/current artifact equality and admission can be bound; otherwise retain
the failed run and perform the corrected build. No weaker dependency gate or
unverified APK is selected for runtime.

Actual dependency-only completion86071 ended1 after the Gradle bookkeeping task
passed; badging prints minSdkVersion26 rather than the expected sdkVersion token.
Static-only correction5 session37289 reused the identical APK pair and successful
dependency receipt without Gradle. It then ended1 on a second format mismatch:
aapt2 xmltree emits full Android namespace, while exported matching expects an
android alias. This also undermines the custom-Application predicate. Reassess
all static predicates against actual output together before any runtime; preserve
semantic assertions and both failed jobs. No Android native loading claim follows.

Correction6 reassessed all aapt2 predicates together and admits exact namespace-
scoped package/SDK26/36, plain Application/extraction, sole nonexported Activity,
runner/targetPackage and permission/provider controls. Three saved-output positive/
semantic-refusal methods passed. Actual static session36294 ended0 on the original
APK pair, with48 exact external artifacts, complete DEX/JNI identity, ZIP16KiB/ELF
alignment checks and no Gradle/assembly rerun. Receipt129cade06edb343b4ac95d13783178d74a73caa56022a149813e6dbf1876f139
in build-qi7mvti0. All memory events zero; peak117514240bytes. Earlier whole jobs
remain failed. Root selected runtime95931 using this exact receipt and unchanged
Java/native consumer. Actual Android loading/lifetime and independent review remain
pending; no core/network/storage/scanner capability is inferred.

Actual primitive runtime95931 ended0: API36/x86_64/4KiB, one exact method, eight
synthetic sessions, three refused default constructors,14 entered/exited callbacks.
JNI loads the unchanged bound library, caller/UI and native callback threads are
distinct, exact byte/copy/bound/error/cancel/held-callback/retirement assertions
passed. Receipt8177f61f6160a9ee42ac4db2b079be529aebd6daab022540f8350bd1e0ad7937
in android-cell-dd8m5uow. Exact installed APKs before/after, sourcepost equality,
owned package absence, emulator/collector retirement and protected metadata equal
passed. Cgrouppeak5369753600bytes; memory.high1032, max/OOM0 (high events are
retained, not reported as zero). Root made the brief correction check and sent
a fresh Astra/high/no-history review at .scratch/P-051-primitive-actual-review-1.
This proves this synthetic primitive seam only, not transfer-core, storage, Tor,
API26/ARM64/physical16KiB or production sharing.

Next-core source analysis found three MVS upgrades (x/crypto0.31→0.57,
x/sys0.28→0.48, x/term0.27→0.46); x/crypto enters actual core cryptography.
Select a separate candidate union modfile/cache freeze and retained actual host
regressions before Android core binding. Original42 core files and approved
mod/sum remain unchanged; no older forced replacements or new crypto. Graph
resolution/import/license/notice identities and meaningful failure-stop checks
precede a copied-core observation seam/adapter. Source-only preparation selected
while current primitive review runs; scanner mandatory/deferred gate is retained.

Fresh independent /root/primitive_actual_review gpt-6-astra/high/fork none returned
APPROVE for the exact API36 primitive/JNI discriminator. Report
.scratch/P-051-primitive-actual-review-1/report.md SHA
54ada9584cc1ad8399cc7362c15d158457ca5fa6fb76ba2772fc56c38fee7db3
independently binds all22067 current input hashes,18 packetfiles,10 primitive/eight
bind files, actual native/APK/installed identities, callbacks/thread/copy/default/
retirement guards and actual health/cleanup. No blockers or missing scoped checks.
It expressly retains broader API26/ARM64/core/route/storage/scanner limits.

### 2026-10-10: exact dependency acquisition stopped at extraction helper

Root read the complete bounded acquisition source/diff and checked the38eaa freeze. Actual session33967 ended1: first pinned module official lookup/info/archive downloaded and archive h1 checked, then generated nested module root mkdir lacked parent creation. No imports/module code ran; no complete source/notice closure follows. Three request children exited naturally, sockets and unit survivors absent, actual peak22274048bytes/all memory events0; protected source/cache inputs unchanged. Preserve run-1 as failed. Select a new narrow generated-parent correction and meaningful nested-module regression, unchanged exact12/caps/trust/retirement checks, then a fresh owned attempt; do not resume/accept partials.

Corrected acquisition99762 ended0 in fresh run-2: same12 pinned modules,522616 ZIP/1681165 expandedbytes; all36 requests naturally reaped, no sockets/survivors, actual peak25952256bytes/all memoryevents0. Root independently recomputed archive SHA/GoHashZip h1/modh1 and exact source/embedded-notice/receipt inventories. Old failed33967 unchanged; no partial reuse. Three actual temporary-directory regressions prove old nested-parent failure, corrected creation and existing-root refusal. This is source closure only; no dependency/module execution or final graph result. Select NEW complete candidate graph input freeze with unchanged42core/40route/Python2577, dynamic staged source count and explicit generated-stage parent fix; actual offline readonly resolution must precede retained host regressions. Additional actual nodes stop for new evidence.

NEW complete38 candidate freeze6bd3a006 root source/hash admission passed. Actual stage77990 ended0:38source trees/98metadata copied into a fresh owned cache, peak290398208bytes/all events0. Actual graph61059 ended1 before imports/tests: four generic module-lookup-disabled-by-GOPROXYoff errors, empty graph stdout. All children/pumps retired, source/mod/sum inputs unchanged, peak43155456bytes/events0. Candidate source closure is not actual MVS closure; no crypto-version regression/native result follows. Select read-only exact required-.mod/cache-layout diagnosis before any further acquisition or graph. Preserve packet and failed actual result; no fallback/network resolver/cache mutation.

Read-only diagnosis verified all98 staged metadata identities and no reachable .mod gap. Legacy unpruned Cobra/md2man/yaml chains predict four additional paths with missing .info: md2man2.0.4, blackfriday2.1.0, yaml3.0.1 and check.v1(20161208181325-20d25e280405). Approved sums have modh1 only, no archiveh1/source/notice closure. Source inference is not actual42 selection. Select a NEW bounded offline go-list-e observation retaining every Error and exact node identity before selecting further inputs; original graph stays failed and no imports/tests are authorized.

Actual offline observer19882 ended0: pinned Go returned42 selected dependency modules and exact four Error identities matching the prediction. This is error-bearing observation, not graph admission. Original/current copied modsum/cache/source inputs unchanged, pumps/actors retired, peak286642176bytes/all events0; no imports/tests. Select source-only preparation for native Go signed-sumdb-verified acquisition of these exactfour versions into NEW owned cache/module/sums with fixed official proxy/no VCS/insecure/fallback; retain newly verified archive checksum/source/notice provenance before a NEW complete42 graph freeze. Do not invent prior archive anchors or modify original approved sums.

Native acquisition58345 wholejob ended1 after its exactfour native download child ended0 (2.1s/no stderr), at a wrong expectation of8blank-module/go.sum lines. Go retains no sums for non-required modules in this blank build list; pinned primary keepSums source explains the actual empty file. Actual native JSON/archive/source/lookup/tile/latest outputs are complete but wholehelper remains failed. Allactors/pumps retired, protected inputs unchanged, peak34889728bytes/events0. Select new frozen STATIC-only full evidence completion with actual native0/argv/env/cache authority, exact JSON/native lookup and independent archive/source/notices checks; derive a clearly labeled8-anchor receipt from native results, never pretend nativego.sum contains it. No network/Go repetition or weakening signed validation. Missing/mutated complete artifacts stop completion.

### 2026-10-10 native acquisition evidence completion

The native exact-four download child exited successfully; its whole wrapper remains failed because the blank module retained no go.sum entries. The new static completion packet binds its full JSON, signed checksum cache and exact archives/source/notices without repeating downloads or claiming a native eight-line go.sum. Root independently checked all four archives, 128 source files and derived checksum anchors; the guarded static completion exited 0 with unchanged original inputs, no sockets/survivors/memory events and about 24 MiB peak. A separately frozen complete 42-node graph and affected host regressions are next; this supplies no Android core or product enablement. Detailed local receipts remain in ignored scratch evidence.

### 2026-10-10 merged mobile/core graph checks

The separately frozen 42-node graph passed readonly selection, Linux and Android imports and module verification. The existing affected host checks passed with race detection: 2 focused methods/10 subtests/6 Python-Go fault cases; 23 baseline methods/55 subtests/8 interoperability cases; and 8 local SOCKS/TLS/refusal methods/10 subtests. Original core/route/comparator and sums remain unchanged; the new union checksum file adds four verified transitive archive anchors. Root correction checks found no discrepancy, all guarded actors retired, and no memory events occurred (peak under 648 MiB). Fresh-context Astra/high actual review is running. This is a host dependency prerequisite, not Android core, storage, native Tor, scanner or sharing enablement.

### 2026-10-10 selected Android core-binding increment

Use the existing source analysis in ignored P-051-android-core-next-analysis-1 and the passed merged42 host graph, subject to its pending independent review. The public core returns outcomes before all actors retire, so result/channel completion cannot release admission. Compare inventing a new scheduler or timeout-based retirement with observing the existing private owner: select one additive PURLSessionActive observation in a byte-identical copied core, retaining original protocol/crypto/ACK and original approved sources. A small callback adapter reserves before launch and holds admission until core inactivity, every adapter worker and every entered callback has actually returned. Cancellation/await timeout cannot release a blocked actor.

Prepare only a separate scratch no-Internet core-import binding first: meaningful held-dial/cancel-before-launch/default-proxy/held-callback host checks; generated API/native/ABI inspection; Java11 consumer build; then actual bounded API36 and separate API26 cells. No public endpoint, storage provider, scanner bypass, production UI or new cryptography follows. Risks are result-versus-retirement confusion, callback reentrancy/deadlock, stale cancellation and module drift; checks must exercise these reachable states and exact natural retirement. Original core/modsum, merged graph and prior Android primitive evidence remain immutable. Source implementation may proceed while the graph review finishes; no binding or runtime starts before scoped approval.

Fresh independent /root/core_union_actual_review (Astra/high/fresh) APPROVE recorded for the exact42 merged host graph and retained regressions. Report a516b3c2779411ae9c758817d0b8d9a9512ce61bcc7eaa288a27132a2c9488bb independently binds 42 archives,6843 source files,58 notices,205 frozen artifacts, exact import versions and all33 methods/75 subtests/14 naturally retired Python cases. No blockers or missing scoped checks. The observer/Android-core adapter is a new source increment and retains its own host/bind/Java/device/review gates.

Actual core observer/adapter source freeze e20bba003fb5e624a0bbffc3844daa231f1036d26dab4a91520806b9cc1ee85b passed stage16714 and host22048, six race-checked methods/two packages. Real SendFile outcome and adapter worker return cannot release admission while the injected dial remains held; held terminal callback similarly retains admission after core inactivity. Defaults/prelaunch cancel/lease correspondence passed. Peak709013504bytes/no memory events, actors retired and inputs unchanged. Actual native binding/API/Java compilation session77806 is running; source checks do not establish Android runtime.

Actual binding session77806 ended1 at the fixed resource gate: all native/API/module/Java11 subprocesses ended0 and immutable inputs remained equal, but memory.peak1074778112bytes and memory.high9288 violate this helper’s no-high-event admission. No max/OOM event occurred; owned processes and pumps retired. Preserve run-bind-1 as failed and do not admit its AAR or run Android from it. Select read-only phase/resource diagnosis, then a separately frozen bounded correction with unchanged resource acceptance; avoid repeating unrelated passed host regressions without source changes.

One new inert inventory observation77216 ended1 exactly on its first resource event while hashing the complete NDK tree, before any compiler/dependency/native/Android execution. Live memory.stat at detection records1039589376file bytes (1039572992inactive-file),31289344anonymous bytes; high1/max0/OOM0, peak1074257920. Actors and owned unit retired. This demonstrates full immutable toolchain reads alone are sufficient to cross the helper's1GiB threshold; it does not retrospectively exclude a compiler peak in the prior bind. Both failed jobs stay failed and their AAR remains unadmitted. The next resource plan must account for full toolchain verification and preserve memory admission/resource controls and complete hash checks; use a justified finite workstation testing budget rather than infer app memory needs from toolchain file cache. No further bind or Android run has been selected yet.

### 2026-10-10 toolchain verification resource reassessment

The1GiB bind profile fails during inert full-toolchain hash reads: about992MiB file cache versus30MiB anonymous memory. This disconfirms treating its pressure event as app/native memory demand. Complete tool inputs comprise approximately2.35GB NDK,0.23GB Go and0.35GB JDK before module/source/cache/output reads. Compare dropping required tool hashes or reclaiming shared cache with a justified finite verification budget: select a NEW derivative under the established workstation6144MiB availability floor, high5GiB/max6GiB, swap0/CPU200%/tasks96, unchanged lock180s/195s bounds and zero-high/max/OOM pass predicate. This is a host verification budget, not a product/SPEC resource policy. The original failed packet/results remain immutable and unadmitted.

Copy exact source/Java/union/tool inputs, retain every correctness check and add per-interval live memory.stat/current/events observations. Fresh stage precedes bind; the previously passed six-method/race host receipt can supply the unchanged source prerequisite only through exact frozen source/union/receipt equality, without repeating passed tests merely for a larger toolchain budget. Any source drift or resource event still fails. Root reads the full derivative source/diff before actual guarded execution. Java/native/graph/bind passage still needs real Android execution and independent review; no APK follows automatically. Available-memory admission and serialized ownership remain mandatory.

The NEW read-aware derivative passed fresh stage80640 and complete bind43303 (all13 children zero). Actual livecgroup peak2885054464bytes/allmemoryevents0, inputs unchanged and owned actors/pumps retired. Exact unchanged host receipt was verified; no host regression repetition. AAR4a4ed553bda3f6682bedcfd84fcf1746e438ab3e416ea6f5872c71e7470a0c50/nativeb43272badb14413395c473bb3d825495dbf1e45fe469f34b8e785fb3c6b9adb4/classes697fe168e2641a0f363181d609083f6efa386a40f59edebc9a0faa0ea1c6e8b1 independently rehashed. Graph/import/API/default-constructor/ELF alignment/Java11 checks passed; no Android runtime follows from compilation. Root selected finalizing the held API36 diagnostic source/input freeze, retaining actual installed identity/permission/worker/callback/cleanup gates; build and runtime remain separate pending calls. Original failed jobs stay failed.
### 2026-10-10 actual Android core consumer and constructor reassessment

Fresh build71245 passed all66 diagnostic tasks and48 external artifact, manifest,
DEX/JNI, ELF/ZIP alignment and exact APK checks. Actual peak2535305216bytes,
all memory events0 and child groups naturally retired. Runtime36172 then failed
the consumer's default-client assertion (one entered method, one failure); there
is no passing return receipt. Owned packages/emulator/collector cleanup succeeded,
protected inputs remained equal, peak5369397248bytes/high2740/max0/OOM0. Preserve
the failed source/APKs/runtime as failed; no independent acceptance follows.

The generated constructor differs from the test's premise: actual Client() invokes
__NewClient, its JNI/Go proxy calls livecore.NewClient(), and the pinned generator
recognizes the initializing NewClient factory. It is not a fabricated Go zero
value. Offer() instead creates new(livecore.Offer), so its refusal requirement
remains. The runtime reached this failure after the earlier held-core, entered
callback and cancellation checks; that partial execution is not a whole pass.

Compare changing the Go factory/API solely to match the mistaken Java assumption
with testing the existing generated contract. Select a narrow NEW Java consumer
and Android packet: prove the real initializing Client constructor can reserve an
offer, cancel before launch and retire without workers/callbacks; retain every
held-core/Busy/entered-callback/cancel/replacement and fabricated Offer assertion.
Bind old-to-new consumer provenance explicitly; the old bind's Java compilation
does not cover changed Java. Fresh Java11 Android assembly/static identity checks
precede another actual runtime and fresh Astra/high review. Core/AAR/graph/source
are unchanged, so no native bind or passed host-test repetition is selected.
Keep all permission, scope, retirement and health predicates. No product source,
SPEC, public transfer, scanner or storage is enabled by this correction.

### 2026-10-10 — Corrected Android constructor diagnostic actual result

The corrected source produced fresh Java 11 bytecode and fresh target/test APKs. The exact one-method socket-free API 36/x86_64/4 KiB instrumentation passed with the actual core-consumer return receipt and caller/UI thread separation. Installed APK bytes matched before and after the test. The owned emulator retired naturally, protected configuration remained equal, and cleanup reported no errors. Live peak memory was 5,249,540,096 bytes; high/max/OOM events were zero (socket throttling was observed). The original default-Client assertion failure remains failed and preserved. This establishes only the native core-owner/callback-retirement diagnostic; positive transfer, provider/file ownership, storage, other runtime targets and the deferred scanner remain separate gates. A fresh independent Astra/high review is the next gate.

Fresh-context `/root/live_core_actual_review` (gpt-6-astra/high/fork none) returned APPROVE for the bounded socket-free API 36/x86_64/4 KiB core-owner/callback diagnostic. Root read the complete report and verified its exact identity; there are no blocking findings or missing scoped checks. The actual generated constructor chain, corrected Java11 compilation, core/bind sources, all built/installed APK identities, actual race/device discovery and natural cleanup were independently checked. No executable change followed review. Broader B-11/D-4 gates are preserved. The next selected preparation is source-only analysis of the smallest owned numeric-loopback positive transfer using the existing protocol peers and fixtures, with exact fixture/core/callback retirement. An optional stale explanatory comment in the frozen diagnostic may be corrected when that source is next revised; it does not affect this acceptance.

### 2026-10-10 — Selected next actual transfer prerequisite

The reviewed socket-free binding cannot test positive transfer. Root read the finite next-loopback causal analysis: wrapping the existing rendezvous NewServer leaves an unused listener and an unobserved mailbox-forwarding actor; rewriting a protocol server adds needless wire risk. Select a new copied derivative with the existing wire handler preserved, an owned handler-only factory and narrow handler/forwarder retirement hooks, plus extraction of the existing transit-pairing fixture. Seal registration, close tracked sockets before waiting, observe actual Serve/handler/forwarder/pump exits and retain admission through held actors/callbacks. Use the same actual core peers/crypto/ACK and exact42 dependency graph; no user files, scanner, native route or product authority. A separate bounded wrapper admits only synthetic0/65537-byte cases and generated six-word codes, with inert offer decisions and distinct sender ACK/receiver bytes/EOF. Ordered checks: focused host race/lifecycle/endpoint/short-write tests, then existing native binding/import/API/Java11/packaging guards and actual Android cell. Eight serial positive/decline/held-offer/callback-cancel/forwarder-retirement cases include both directions and preserve finite natural cleanup; original passing socket-free source/results stay immutable. The increment is diagnostic only, and API26/ARM64/actual16K/files/storage/scanning/routes/UI remain separate. Root will inspect source, execute serially and obtain a new actual independent review after meaningful checks.

The new numeric-loopback source packet is released: root read the seven added Go files, complete changed original fixture hunk, Java draft, report and finite stage/host helper delta. A pre-execution extraction return-signature error was corrected; its superseded source remains preserved and never ran. Root verified the released53-file inventory and sole copied-original delta. Select the actual guarded stage followed by exact five-method/eight-subtest race run; the Java draft remains ungenerated/uncompiled, and native binding/device/product acceptance is not claimed. The existing4GiB host admission and1G/2G cgroup profile, exclusive lock, finite deadlines and zero high/max/OOM acceptance are retained. No original dependency or tool inputs changed.

Actual new loopback staging49763 completed all42 copied inputs and unchanged pre/post identities, with no child code execution or survivors. It terminated1 because live peak1,074,266,112bytes crossed MemoryHigh1G (high1528; max/OOMzero). The terminal unit has an empty control group. Preserve this failed receipt; it is a resource-profile failure before host tests, not a protocol result. Select one read-aware invocation correction with6144MiB available/high2G/max3G/swap0 and unchanged source, exact discovery, caps, lock, deadlines, natural retirement and zero high/max/OOM acceptance. Capture actual memory.stat in the next receipt; file-cache contribution is an inference from hashing/staging, not a prior measured breakdown. No dependency or tool acquisition, protocol correction, binding or Android run follows this failed staging.

Corrected staging27185 passed all42 sources/unchanged inputs, peak540,528,640bytes/all eventszero, no children or survivors and inactive/dead empty unit. Final memory.stat measured mostly file cache. Actual host84548 then passed exactly five methods/eight named real-peer subtests in three packages under race detection, with exact42 selected graph, readonly unchanged source/modsum/cache, all four child jobs naturally0 and no pumps/survivors. Live peak553,889,792bytes/all eventszero; host unit inactive/dead/empty. Root independently read discovery and result hashes and made the brief scoped source/result correction check. Select the next finite existing binding invocation derivative for the actual new core, generated API/JNI/constructors and Java11 draft. Reuse the exact actual host-owned source/cache inputs, preserve original failures and zero-event/control/import/notice/ELF predicates, and do not repeat passed host/stage. No actual new binding/APK/device or product/scan/storage authority is claimed yet.

### 2026-10-10 — Actual positive-loopback binding failed its cache identity check

Root executed the released bind-only packet under the established serial lock, 6144 MiB availability admission, 5/6 GiB high/max, zero swap, CPU200%, tasks96 and 180/195-second deadlines. Session55052 ended1 after63.659 seconds; unit `purl-p051-loopback-bind-bind-1.service` is failed with an empty ControlGroup. All20 child jobs exited naturally0, including binding, generated API/constructor/JNI inspections, actual imports, Java11 consumer compilation and ELF16 KiB alignment. Actual peak3021873152 bytes; high/max/OOM events0, no owned survivors or stream failure. Nevertheless the whole result is **actual_failure**, not accepted: post-binding module-cache identity changed, and independent post-inventory verification refused the same drift. Result `.scratch/P-051-android-loopback-bind-1/run-bind-1/result.json`, SHA256 `a8254a243cf4f30e913135e862b458ecaee47b32f3c16db7a76233bd5e470784`. Frozen source/old failed evidence is preserved. The implementer is determining exact added/changed/missing cache entries before any correction or Android selection. No stage/host rerun, cache restoration, compiler retry or runtime claim is authorized by this receipt.

### 2026-10-10 — Supplemental immutable-input completion and next Android selection

Session59469 exited0 at the distinct static completion packet. Original bind failure remains failed/unchanged. The exact cache delta is one regular zero-byte UID1000/one-link `cache/lock`, with all7029 original files unchanged and no missing files. PinnedGo SideLock/lockedfile source explains persistent bookkeeping; root read that source and actual saved generated APIs. Supplemental validation rechecked full original source/module/notice/tool/SDK/host predicates, all20 saved natural0child/output hashes, generatedJava/JNI/Go source and checksums, compiledJava/AAR/ELF evidence, and acquired/released a read-only nonblocking lock on the exact inode. No dependency/compiler/network/device process ran. Peak2639183872, high/max/OOM0; supplemental unit inactive/dead/empty. `.scratch/P-051-android-loopback-static-completion-1/run-static-1/result.json` SHA256 `93e59aa346340c4dac006779e4e8985234d68230a046e5773230b496bd450c9f`. AAR SHA256 `0bb284b2d1b025c6ae4ae2498fea554ffaabd6fb7337aa35e7461fb847556270` is a candidate for currentAndroid diagnostic packaging; this is not ART/runtime/product acceptance.

Select a minimal derivative of the accepted socket-free plain diagnostic APK and Cell, using the already compiled Java consumer and actual generated APIs for eight synthetic numeric127.0.0.1 loopback cases. Domain boundary: reserve one owned probe case before start, run native/Java work offUI, hold entered callbacks and realforwarders until actual retirement, and prove all fixture/core/worker/receiver ownership retires beforereplacement. INTERNET is diagnostic-only for those localendpoints; no publicDNS/Tor/I2P/file/scan/realcontent scope. Reuse existing immutable bindings/toolchain/wrapper; do notpatchprotocol/repeatpassedhost/generator/introduceframework. The alternatives of productionintegration or livepublicrelay would confound AndroidJNI ownership with unaccepted route/storage/scanner gates, so defer them. Meaningful currentAndroid checks must cover exactempty/65537 bytes inbothdirections, six-word realcore/ACK, explicitdecline/offer/chunk cancellation, heldcallback/actualforwarder retirement, noUI blocking and exactownedcleanup; no transportACK is durable staging/scan/Keep. Prepare analysis and source before guardedbuild/runtime, then rootcorrectioncheck and freshAstra/high actualscope review.


### 2026-10-10 — Actual positive native Android loopback diagnostic

Root inspected the complete narrow diagnostic delta and immutable sources, finalized only the quiescent current Gradle lock record (root-freeze.json), final manifest `2d4777dad582f471c7b58e62f902d25ca113acce1f1c20363de38f1b904e694c`. Build63850 exited0: exact Java11/native/DEX/binary manifest/dependency/ZIP+ELF checks, receipt `.scratch/P-051-loopback-android-build-u5nfq6k7/build-check.json` SHA256 `5f8839896f6a542c1a6ab5a774b71ee3a22989da555e070d0d6d090724c481a3`. Peak2987749376/memory events0; build scope retired.

Runtime17798 exited0. One off-UI API36/x86_64/4KiB method naturally passed all eight synthetic real-peer cases (both directions, zero/65537 payloads, decline, offer cancellation, held partial callback cancellation, held terminal callback and actual mailbox forwarder retirement). Byte-identical consumer returned218ms; all replacement/cleanup assertions completed. Result `.scratch/P-051-loopback-android-cell-rw12c9lr/result.json` SHA256 `745c40fbf9941d7abae77fb11af2b5d4b750358174cf975529df99fee5abda76`; cleanup `9129e771411435e229503c5c96a8dcf5a310e59aec84006dc97831c04e5d215a`, errors[], exact installed-before/after APK hashes, protected metadata unchanged and owned emulator/session/collector retired. Peak5369233408, high1574, sock_throttled641, max/OOM0. Current inherited runtime policy checks hard-cap/OOM; preserve observed throttling rather than claiming all-zero events or broader resource robustness. Original bind whole failure remains failed; separate static completion and exact provenance remain distinct. This is synthetic numeric-loopback transport evidence, not durable storage/scanning/Keep/product or public/native route acceptance. Fresh independent Astra/high actual review follows root's brief correction check.


### 2026-10-10 — Fresh independent actual loopback review

Fresh-context `/root/loopback_android_actual_review`, `gpt-6-astra`/high/forknone, returned APPROVE with no blockers or missing scoped checks. Report `.scratch/P-051-android-loopback-actual-review-1/report.md` SHA256 `8f545bbdb47782d6f4ae45f58ee96dd7d5e89514ee8bb5a9b998735084e06270`. Root read the whole report and preserved its exact boundaries: two instances of the same core swapping roles, no heterogeneous peer interoperability claim; numeric-loopback only; observed high1574 remains recorded; original binding failure is not relabeled; transport ACK is not durable storage/scan/Keep. No executable correction or unchanged heavy rerun required. Optional outdated draft comments remain in the immutable evidence until a future source revision. Native/public routes, product lifecycle, API26/ARM64/physical/16KiB-runtime, file staging/scanning and publication remain separate gates.


### 2026-10-10 — Native Tor mailbox boundary selected before source

Root read full source analysis `.scratch/P-051-native-route-next-analysis-1/report.md` SHA256 `6d875a579a3a1357d8f20fc8c1799b8826955afe12efa78a39b2a0a0a8db82cd`, and directly checked current TorController/ReadyRoute/TorUtils and actual PublicOnionNativeTest control/addOnion seam. Passed numeric-loopback JNI/core sockets do not establish real native Tor routing. The corrected core already accepts a Go net.Conn dial closure, while ReadyRoute is current transport identity rather than a socket/worker lease. Compare narrow Go-owned SOCKS adaptation of reviewed host seam, existing x/net cancellation helper with no exact error-path retirement wait, and Java stream/viewer-broker bridging with extra blocking/native ownership. Select the narrow Go-owned adapter; preserve protocol/crypto/ACK/core/mod/sum and use copied actual controller/utils rather than fake private readiness.

Prepare only a standalone diagnostic derivative: an explicit setup-owned HTTP hold fixture and test-owned ephemeral v3 onion, real native Tor readiness/captured numeric SOCKS endpoint plus pure identity/currentness callback and admitted-operation/socket/worker owner. Fixed exact endpoint pair; refuse Direct onion/suffix/foreign target, unavailable/stale Tor and I2P before any operation dial. Emitted SOCKS DOMAIN fields and real owned-backend HTTP entry establish hostname handoff; hold before upgrade/welcome so no code/transit/payload/success receipt exists. DisableNetwork through the exact owned control connection; await actual control worker exit and observed controller generation loss, fence/cancel operation outside locks, retain busy until core/socket/cancellation/currentness callbacks and fixture actors really retire. No service restart/unbind as transfer cancellation, no replacement/replay on timeout. Delete only the created onion and restore only captured diagnostic configuration after retirement. No Realm/viewer/product/scanner or public operator policy.

Ordered meaningful checks: coherent new source and exact offline existing closure/interfaces first; fresh focused new route/ownership tests (no unchanged positive loopback rerun); one actual new API/JNI/Java11 binding/static packaging validation; one resource-guarded current Android native Tor pending-mailbox cancellation/refusal cell; exact natural actor/control/fixture/package cleanup and source/installed-byte equality; root brief correction and fresh Astra/high actual review. Keep startup/work/cleanup caps of established native diagnostics and serial6144MiB guard/high5G/max6G; stop at unsupported dependency/interface rather than acquiring/redesigning a framework. No calibrated DNS observer means DNS capture unperformed, not privacy success. Successful transit/direct named route/TLS/operator decisions, I2P pending SPEC approval, storage/scanning/user-content publication remain separate enabling requirements. Root owns actual selection/execution after complete source read.


### 2026-10-10 — New native-route source admitted for focused host checks

Root read all four final nativecore sources and full helper delta/commands,
checked released source/artifact hashes (57 files, all 53 prior files unchanged)
and selected stage followed by the exact five new race tests. Source freeze
`ec07f4913ac7a3ecdeb9bae7855461c60272e712ea28676177f67f9e9a6872ab`.
A stale initial 1/2GiB invocation profile was caught before execution; the new
invocation-only packet preserves that source and uses the previously passed
6144MiB/high2GiB/max3GiB read-aware profile. Corrected freeze
`3568e391298d20450b2519e840640477cfaf3f9bc1f2429fe154de428de453f8`
at `.scratch/P-051-native-route-budget-1`. Same lock, zero high/max/OOM,
180/195-second deadlines, exact offline42 graph, bounded output/disk/cache and
natural actor retirement remain required. Only stage/host is executable here;
actual binding and standalone native Tor Android packet remain pending. No test
result or native Tor/DNS coverage is claimed at dispatch.


### 2026-10-10 — Actual new route adapter host gate passed

Stage66239 and host62658 exited0 under corrected guarded invocation. Stage
receipt SHA256 `a25d70054c7eadac0d0ba780d5ff6e88cc1179b1fab55d017ff4417e6aa5b8c9`;
42 exact sources staged, peak1163882496 bytes and memory events0. Host receipt
`.scratch/P-051-native-route-budget-1/run-host-1/result.json` SHA256
`ec50a1be1388117ce090508b9e56673b7238de1c1fd86d8a5349d6679244e431`: all
five exact new methods naturally pass under race detection (one package1.069s,
zero subtests), four child jobs exit0, source/module/cache unchanged, no stream
failures or survivors. Peak1296986112 bytes, all memory events0. Root independently
observed both owned units inactive/dead with empty ControlGroup. These are
controlled adapter/HTTP-hold checks, not embedded Tor/Android/DNS acceptance.

Select a finite bind-only derivative for the new nativecore and actual generated
API/JNI/constructor/Java11/ELF checks; no passed host/stage rerun. To avoid the
previously explained Go side-lock identity drift, bind uses a fresh owned copy
of the exact admitted host module cache and seeds its known regular empty
cache/lock before its complete immutable pre-inventory. Every copied old byte
remains exact; host cache remains untouched; full new-cache before/after equality
is required, with no general bookkeeping exception. Copy and seed occur only
inside the guarded actual invocation, within disk/resource/deadline bounds.
The earlier failed bind and separate static completion retain their actual
verdicts. Source-only preparation freezes this policy; root inspects before
binding, then uses actual generated APIs for the standalone native Tor cell.


### 2026-10-10 — Actual new native binding metadata identity refusal

Session43226 exited1 after77.374s. All20 child jobs exited naturally0, including
actual generator/API/JNI/import/Java11/16KiB ELF checks. Whole receipt remains
**actual_failure**: private cache equality refused seven byte-identical `.info`
replacements (inode/ctime/mtime) and their seven parent timestamp changes. No
added/missing files, changed bytes/hash/mode/owner/linkcount, or lock drift. Root
read all five actual generated interfaces and measured the complete delta at
`.scratch/P-051-native-route-bind-1/root-actual-cache-delta.json`, SHA256
`30a1cfe54b0c2847f50d149d328bb1b43e078873fa5d42de6eac718f354dacce`. Result
SHA256 `e71bf11ec25c965fd3d7a6b1b5ff103135f56492639ccc1cafbe60fd831a9693`;
peak965111808 bytes/events0, no streams/survivors, source/runtime borrowed inputs
unchanged. Root independently verified failed unit and empty ControlGroup.

Select narrow pinned-Go source reassessment to explain these precise metadata
rewrites before choosing any separate read-only supplemental completion. Source
immutability and a private metadata inode policy are distinct predicates; keep
the failed original receipt and every actual input/API/core/notice/resource/lock
check. No compiler retry, generic cache-write exception or Android admission is
selected. Storage service recovery source preparation continues independently.


### 2026-10-10 — Narrow actual metadata completion passed

Root full-read the217-line checker, complete helper diff, source references and
execution freeze, independently checked30 artifact pins, then ran session92681.
Distinct supplemental receipt
`.scratch/P-051-native-route-cache-analysis-1/run-static-1/result.json` SHA256
`2b66c4af4a48783e82aafe80ce2a6e8679e26b36186a381603cb037f152a10eb`
passed. It retains the original failed bind unchanged and all saved20 natural
child successes, complete borrowed inputs/source/import/checksum/API/JNI/Java11/
ELF/notice/resource predicates, exact seven recorded byte-identical replacements
and full current AFTER cache identity/nonblocking empty lock. No compiler, child,
network or Android process ran. Peak3871686656 bytes/events0/no owned survivors;
root independently observed inactive/dead/empty successful unit.

Root inspected saved interfaces and actual Probe/Nativecore/Gate Java and JNI/Go
constructor/currentness mappings. Admit AAR
`e5f2d3c1967b85e5a1b3186e838cebb6ca5dbbf855640a1158214664926665fd`
only for the already-selected standalone native Tor pending-mailbox diagnostic.
Source preparation now uses these actual APIs and exact cached controller/Tor
closure. No Android/native Tor/DNS/content/product result is implied.
# 2026-10-11 — Selected native Android pending-mailbox diagnostic

Root read the released report, all new project sources and complete295-line
accepted-helper delta, then verified25 packet artifact identities and all four
byte-identical current Tor snapshots. The isolated packet is
`.scratch/P-051-native-route-android-source-1`, manifest SHA256
`7f7d6acaed188ac177784128c31f4abf3a8a2d103a3705fb0ff0be1b81142369`.
The new Java consumer needs fresh Java11 compilation; prior bind-consumer
compilation does not apply. Select exactly one guarded offline build, then only
after its actual static acceptance the single API36 native method. Missing
closure, compilation, manifest/native placement, resource or runtime predicates
stop with the original evidence; no automatic dependency acquisition or retry.

The method uses a captured ReadyRoute, one generated owned v3 onion and Go-held
pre-upgrade mailbox. It measures DOMAIN admission, DisableNetwork completion,
generation loss, off-UI Cancel, held Busy and actual resource retirement. Native
socket closure may precede Cancel; do not attribute it to Cancel without evidence.
Cleanup restores only captured configuration and deletes only the generated
onion. No viewer, public operator, code/content transfer or product admission.
DNS observation is explicitly unperformed. Resource-heavy execution remains
serial under the6144MiB guard and selected5G/6G/zero-swap/CPU200/tasks96 envelope.

Actual build3223 exited1 before Java compilation: cached lifecycle-runtime2.6.2
selects androidx.profileinstaller1.3.0, whose AAR is absent from the offline cache.
`.scratch/P-051-native-route-android-build-59nzzwf3/build-check.json` SHA256
`3b723ff08ddca0cde05d037fd5d4a89b60b3f3961a7b93df09cc1645236c5235`.
Gradle naturally exited1/group retired; peak1964433408, all memory events0,
owned scope no longer active. No APK/runtime acceptance or emulator execution.
Keep the failure and original packet unchanged.

Select one exact dependency correction, without version forcing or user-cache
mutation: root acquired the official Google Maven1.3.0 POM/module/AAR into a
private local repository. Acquisition24022 exited0; metadata-declared size and
SHA512/SHA256/SHA1 all match the47529-byte AAR (SHA256
`34e8b2bfc74e23c1525e3da903ae449b7f1b440aef45e18159ee470e91997f48`).
Bounded ZIP inspection found14entries/51094uncompressed bytes, no JNI or unsafe
paths/CRC failure. Exact manifest includes ProfileInstallReceiver; remove that
exact unused receiver via diagnostic overlays while preserving the no-receiver
admission predicate. Source-only correction pins the three official files and
exclusive local module; all Tor/consumer/resource behavior stays unchanged.
Inspect/release the finite delta before another build. No other acquisition,
runtime, product dependency or SPEC change is selected.

Corrected build74178 completed all66 Gradle tasks naturally, including fresh
Java11 consumer compilation and both APKs. Whole static admission still failed:
the verifier accepted only `0x2`/`2`, while pinned AAPT emits the exact expected
signature permission value as `0x00000002`. Original whole failure
`340f0b476c6e33b9b0ebf7f907aecb20c572a1e46ee5dbc3593704303c5181dc`
remains at `.scratch/P-051-native-route-android-build-tt3ncqd6/build-check.json`.
Peak2910154752/events0, Gradle group retired and no active owned scope.
Fresh consumer class SHA256
`138dc0acf480d3b0904f22c5c59b4d615e7b8d3523a16a7a0a7ec6ff836f580f`,
major55; no prior bind compilation substitution. No Android execution.

Root also used one bounded read-only AAPT dump of the saved test APK: it contains
the three standard AndroidX InstrumentationActivityInvoker helper Activities,
only REORDER_TASKS, no provider/receiver/service/custom Application. The new native
checker introduced a blanket test-Activity refusal absent from the accepted
loopback checker. Select a verifier-only correction for exact signature integer2
and the exact prior standard test helpers, confirmed against cached manifest and
accepted actual evidence; do not allow arbitrary Activities or change target
component admission. Complete all remaining static predicates on immutable saved
artifacts in a separate receipt. No Gradle/cache-copy/Java/Go/APK rebuild is needed;
preserve both failures and obtain actual static acceptance before runtime.

Root full-read the source-only saved-build completion packet
`.scratch/P-051-native-route-android-static-completion-1` (manifest SHA256
`14b394e91d5c2237b6edf7d64161ba9d3c98ddea7b8a68603bc87a3396f182a0`).
All27 publication artifacts match; all15872 prior input mappings, binding,
consumer, resource/profile metadata, links and SDK/cache inventory definitions
are retained. Original project sources and runtime adapter are byte-identical.
The packet pins78 saved files and five merged manifests. Root's exact saved AAPT
test-manifest dump is retained with SHA256
`6117c3a50883a8785e6fb2fb5487df50605c9db9f63810062b66d7aea3318dfb`.
This source check does not substitute for actual whole static completion.

One root static invocation on2026-10-11 exited1 at the existing6144MiB admission
guard before systemd scope, lock, full input hashing or static tool execution.
Recent MemAvailable was4375620KiB; read-only host inspection found unrelated
browser/app/ClamAV memory pressure. No process was stopped and no guard bypass
or threshold change was selected. This is an environmental admission refusal,
not an APK/native failure or a passed static completion. Original failed build
receipts remain unchanged; actual static completion and native runtime stay
pending until the same resource guard permits execution.

### 2026-10-11 saved-build static attempt after memory recovery

The human selected closing browser tabs, and the unchanged6144MiB guard passed.
One actual saved-build static attempt produced
`.scratch/P-051-native-route-android-static-hx1aq2i0/build-check.json`, SHA
`1ee5451d5d930b7804dcd314a7e828671b01d4df9e53faa2e93aab070173f423`.
Whole status remains FAILED: pinned dexdump returned0 and its owned group
retired, but strict whole-output UTF8 decoding failed on byte0xed. No Gradle
rerun or Android runtime occurred. Memory events were0 and peak2672484352bytes.

Focused causal analysis identifies DEX string constants containing encoded
surrogate pairs in AndroidX PatternsCompat. This does not establish corrupted
APK code; it contradicts the verifier's whole-tool-output text assumption.
Select one minimal derivative that preserves exact raw bytes and reads only
ASCII structural class-descriptor fields with explicit completeness checks.
Lossy decoding must not erase forbidden or required class evidence. Original
failure, source, APKs, runtime, tool and build identity remain preserved. Root
inspection and actual finite static completion still precede emulator work.

The first raw-byte correction passed root source inspection but a finite command
then refused before output creation: shared Gradle `modules-2.lock` identity had
changed after the independently successful P-048 offline build. Root compared
all15963 retained input bytes; exactly that17byte lock changed, with every
APK/source/tool/dependency input intact. The lock is mutable coordination state,
not executable dependency content. Preserve this refusal; it is not Android
runtime or an APK integrity failure.

For this serial attempt, select an exact observed-lock repin in a new derivative,
with gate/static/runtime/project byte-identical and no future mutation allowance
or broad lock exclusion. No further Gradle work is selected before completion.
This finite snapshot preserves all immutable content checks and is sufficient
to distinguish legitimate intervening cache coordination from source changes.
A general cache-provenance policy is separate from this diagnostic; do not build
another framework or expand the device/runtime case.

The next whole static attempt inspected six target DEX outputs, then failed
`Unexpected production source DEX`: exactly TorController-IA and TorProbeGate-IA.
Saved project DEX identifies both as D8 synthetic, with no fields/methods;
mergeProjectDexDebug/9/classes.dex is byte-identical to actual target classes5.
Select exact two target-only, single-occurrence generated class allowances
with pinned compiler-origin bytes, retaining all other required/forbidden
class/source checks. Inspect remaining saved target/test predicates together
before another finite command; no generic synthetic allowance or new build.

P048's actual same-Cell/Intel emulator then failed before boot at the newly
selected96-task host scope (thread constructor failure, pids event1, no memory
event). P051 uses the same emulator/renderer and96-task bound; that evidence
also contradicts its proposed runtime envelope. Root selects512 for runtime
only, retaining static96 and the complete6GiB admission/high5G/max6G/swap0/
CPU200/deadline controls. A conditional shell profile check distinguishes
static96/runtime512 and records actualtask events/peak. This remains finite
and cannot bypass memory admission or accept task-limit events. No APK, test
method, routing, source consumer or product/SPEC change is selected.

### 2026-10-11 actual embedded-Tor diagnostic checkpoint

The final saved-build static completion passed without rebuilding the APKs.
Actual `.scratch/P-051-native-route-android-static-9s3bba5c/build-check.json`,
SHA256 `c7affa6c780a0bf46a9feb3bce453d9a049902fc682c163fa24b49c395d34874`,
retains exact source, dependencies, manifest, Java11, DEX, native/header and
alignment checks. All16 tool processes returned0 with retired groups; peak
1881985024bytes and memory events0. All original failures remain preserved.

One actual API36/x86_64/4KiB real embedded-Tor method passed, including initial
and terminal OS health, installed APK/source equality and owned cleanup. Result
`.scratch/P-051-native-route-android-cell-b6_cq59r/result.json`, SHA256
`e7362886cf6b0ee21b5c5352730f67ba19fd84f99bafcafcc33e745843459a15`.
It observed nine route refusals, one exact-domain SOCKS dial, pending mailbox
cancellation during generation loss, busy admission retained until socket/work
retirement, four off-UI callbacks returned, zero residual workers and no code
allocated. Fixture/listener/controller-wrapper/observer and owned onion/control
restoration checks passed. Peak4820955136bytes, pids.peak189/max512, all memory/
PID events0; owned scope inactive with no remaining selected session members.
Host emulator cleanup permits recorded-boundary escalation without individual
signal receipts; root therefore does not claim its exit was natural. In-process
operation/callback retirement is separately observed.

Root's brief correction check retains diagnostic-only admission. DNS observation
is explicitly unperformed; this does not prove public mailbox/transit TLS,
peer-content transfer, scanner/store authority, API26/ARM runtime or production
sharing. Required fresh-context Astra/high actual review is running as
`/root/native_tor_actual_review`, using
`.scratch/P-051-native-route-actual-review-1/input.json`. Its verdict is pending;
the whole product gate remains incomplete.

Fresh actual review completed: **APPROVE**, no blockers or missing scoped checks.
Run `/root/native_tor_actual_review`, model gpt-6-astra, high effort, no inherited
conversation; report `.scratch/P-051-native-route-actual-review-1/report.md`,
SHA256 `0ae8b71d986deb9c11557920279e7b0048ba99867c58241ee2c45f08d4518c91`.
It independently matched source/artifact and installed-byte identities, all7204
DEX descriptors, the raw one-method receipt and86 saved health samples. Root read
the full verdict and limitations. Approval covers the frozen standalone diagnostic
only. DisableNetwork can close the socket before Cancel, so the measured outcome
does not isolate Cancel as the cause. Explicit fixture Stop remains part of the
test, and controller-idle/observer retirement does not mean the process-owned Tor
service was stopped. Host fixture absence does not prove natural emulator exit.
Keep DNS/public transfer/TLS/API26/ARM/16KiB/store/scanner/UI prerequisites open;
no unchanged heavy rerun or production integration follows from this approval.

### 2026-10-11: relay policy decision prepared

Root read the complete primary-source proposal and fresh independent Astra/medium
review. `/root/relay_policy_proposal_review` returned APPROVE FOR PRESENTATION,
no required corrections; report SHA256
`6916a23a9ee991aeeddd7a610d89d90ea038400bfcc379399ac74bb142df11f7`,
`.scratch/P-051-relay-policy-proposal-review-1/report.md`. Exact proposal SHA256
`305a29d141473167d30c9781b231ad1a775a57a537818e1996e170cabf6107ad`,
`.scratch/P-051-relay-policy-proposal-1/report.md`.

Human decision requested for the documented project default WSS mailbox and raw
TCP transit relay, system-only verified mailbox TLS, explicit absence of outer
transit TLS, end-to-end authenticated file encryption, best-effort availability,
unknown deployment retention and no automatic endpoint/direct fallback. The
short question includes the documented operator and unknown-retention caveat.
This fills B-11's expressly deferred policy choice and does not require a SPEC
amendment. It is not yet approved or implemented; no public protocol operation
ran. Android system-trust semantics (including disabled anchors), actual route/
TLS/DNS/adverse-transfer evidence, storage and mandatory scanner gates remain.
No further unchanged diagnostic rerun is selected while awaiting this decision.

### 2026-10-11: public defaults approved for testing only

After clarification that the proposed addresses are the official Magic Wormhole
file-transfer defaults rather than dedicated test servers, the user stated:
“ok so approve for tesing purposes”. This authorizes bounded synthetic testing
against mailbox `wss://relay.magic-wormhole.io/v1` and transit
`transit.magic-wormhole.io:4001`. It does not adopt production endpoint policy,
approve user-content publication, select a scanner or change SPEC. Preserve the
reviewed trust/route/deadline/metadata limits; no friends or real user files are
test participants. First establish Android system-root trust and certificate/
hostname/TLS failure behavior before allocating codes or transferring synthetic
payloads. Public-server availability and deployment retention remain unknown.

### 2026-10-11: sharing-server settings approved and applied

The human approved the exact reviewed sharing-server settings amendment with
“Approve settings amendment (Recommended)”. Fresh Astra/medium proposal review
returned APPROVE FOR PRESENTATION with no required corrections; report SHA256
`4b0e036f56d133e2adcc6d5691049bce20f3be93bdcd916193b60377c0cd5fc2`.
Root verified the optional peer-configuration clarification against the fixed
transit-hint implementation and included it in the approved revision. SPEC B-11
now records official Magic Wormhole defaults, separate custom mailbox/file-relay
fields, local atomic save through SharedPreferencesUtils, canonical effective
addresses, verified system-trust WSS, fixed per-operation configuration and no
peer-driven endpoint adoption. Old SPEC SHA256
`81b1a7e4c1356a99b8e512b5a7ca6d7987bf81a0162cae5f58fd9ba98b360f3c`;
new SHA256 `bbd3007cf0c0c2e20e4dd8316eeb8a67f43a3385e31f0830333cc6217a3c1899`.
B-10/B-12/D-4 remain byte-identical. Approval, exact revision and historical
context are retained in ignored local evidence. This supersedes the prior
testing-only restriction for the endpoint/settings product contract, while
actual public protocol tests and all implementation gates remain pending.

Configuration/UI implementation is in progress as a scratch candidate; no
settings integration, Android trust/transfer/scanner acceptance or user-content
enablement is claimed. Both peers must manually use matching configured services.
The defaults are official for Magic Wormhole, not operated by pURL.

### 2026-10-14: scoped transport regression pass

The staged private platform-trust transport successor passes seventy-eight natural
Go methods in both ordinary and race modes, preserving the public/record regressions
and adding bounded TLS, relay and mailbox controls. This does not admit the full
Android/JNI memory profile or user-facing sender. Fresh process-observation buffer
reuse and the actual storage Reader identity path are being corrected before that
profile is checked. Receiver staging, user flows, mandatory scanner admission and
remaining Android/runtime review gates are still incomplete.

### 2026-10-14: receive parser corrected and independently accepted

The bounded Go receive backend now passes97 natural methods in both ordinary and
race modes. A fresh Astra/high review found a noncanonical JSON offer-key bypass:
case-insensitive ordinary decoding could admit an offer that skipped the strict
schema. Authenticated-peer regressions reproduced seven bypass forms against the
old parser; the corrected parser refuses them before returning an offer, dialing
the payload relay or writing plaintext. Canonical transfer cases remain passing.

The same independent reviewer returned APPROVE for this bounded backend after
checking the correction and raw evidence. Its original REWORK remains recorded;
local revision evidence is in `.scratch/P-051-receive-backend-independent-review-1/revision-report.md`.
Incoming Android storage/worker ownership, JNI/Parcel accounting, device behavior,
classification, UI, mandatory scanning and publication remain incomplete. This
approval does not enable user transfers or complete P-051.

### 2026-10-14: bounded incoming storage reviewed

The staged format7 incoming journal, quota reservation and verified quarantine
writer passed280 natural JVM tests after correcting one independent-review finding:
both incoming allocation kinds now refuse generic writing/sealing even after the
worker finishes. The same Astra/high reviewer approved this bounded pure-storage
change. Actual Android assembly, adapter/JNI ownership, cancellation fencing,
scanner and user flows remain unaccepted; these helpers do not enable Receive.
Local evidence is in `.scratch/P-051-inbound-storage-independent-review-1/`.

### 2026-10-15: composed build and workspace ownership transaction

The existing compiler14 family passed its complete native/app check at
`.scratch/P-051-production-native-consumer-compiler-14/run-5z9eXRD6/result.json`:
31 selected JVM methods, four-ABI native linking, Java25 app/AAR/APK compilation,
lint, artifact inspection and ordinary-build restoration. Resource events were
zero. The earlier run interrupted by the desktop restart remains interrupted;
its partial success was not used as a whole-build result. This is build evidence,
not Android private-service or transfer runtime acceptance.

The next staged change resolves the circular workspace admission order: reserve
storage first, claim the actual private native client workspace once, authenticate
that exact job/generation/source claim, then admit source reads. A fenced operation
cannot open/read/finish, while its authenticated original Cancel can still close
its already-owned source. An acknowledgment alone cannot release storage charges
or stand in for helper/descriptor retirement. Sources and analysis are in
`.scratch/P-051-transfer-workspace-ownership-source-1/`; the source2 successor adds
the missing RemoteException import found by actual SDK compilation.

Actual evidence for this successor: 81 natural Go methods passed in each of
ordinary and race modes (`transfer-workspace-host-preparation-1/run-eucp5mhy`);
the real generated ClaimPlatformWorkspace API compiled under Java25
(`transfer-workspace-api-preparation-1/run-eeqgpiek`); and 341 natural JVM methods
plus the separate 36-source diagnostic target compiled/passed against that API
(`transfer-workspace-sdk-preparation-3/run-_wxxegx1`). These packet names are under
`.scratch/P-051-`. All three receipts report zero resource events and preserved
protected inputs. The SDK result's expected-count metadata still says336; the
executed method list and raw JUnit result are341. Preserve that discrepancy.

Fresh native linking/app composition, fixed-data Android runtime checks and an
independent implementation review remain required for this transaction. The
trusted selected-post producer, received-content Android integration, scanner,
publication and usable sharing flows remain incomplete; none is enabled by these
host/compiler results. Do not retry the earlier platform-filter-blocked receive
JNI task through a different agent or provider.

The subsequent composed compiler15 check passed in full at
`.scratch/P-051-production-native-consumer-compiler-15/run-W9EfeozY/result.json`:
54 selected natural JVM methods (zero failures/errors/skips), four native ABIs,
the real added Claim API/JNI/consumer call, app/test APKs, AAR, lint, artifact
inspection and verified ordinary-build restoration. Peak was3240087552 bytes;
all resource-event deltas were zero and no additional binary copies were retained.
The host-only corpus fixture is excluded from production selection. This closes
the missing composed build check for the workspace transaction, not its Android
runtime or independent-review gates. The existing fixed-data twelve-case runtime
successor remains in preparation; no user transfer or scanner is enabled.

### 2026-10-15: actual workspace method passed; external observation ordered too late

The actual API36/x86_64/4KiB diagnostic in
`.scratch/P-051-transfer-workspace-runtime-2/run-CWAFpx6z/` produced a genuine
one-method JUnit PASS for
`actualPrivatePlatformWorkspaceWitnessPrecedesSourceAndCancelRetainsUnprovedReservation`.
The whole runtime remains FAILED: the host looked up the private service PIDs
only after instrumentation returned. Whole-boot ActivityManager records show
Android force-stopped the target and killed both `:owned_content` and
`:live_transfer` because instrumentation finished. No original service identity
was independently captured; its retirement and the subsequent owned-package
cleanup were therefore not accepted. Both diagnostic package registrations were
retained. The emulator retired naturally; ordinary-build restoration passed and
all resource-event deltas were zero. This is scoped core-method evidence, not
whole runtime, helper/descriptor/quota retirement, usable transfer or scanner acceptance.

Causal correction: observe the original services while instrumentation is still
running, then let instrumentation finish and verify retirement of those exact
kernel identities. Reuse an existing bounded diagnostic rendezvous if available;
otherwise add only a test-only before-finish handshake with an attempt nonce and
strict timeout. A readiness marker is a prompt to independently read actual
PID/cmdline/UID/start ticks, never process authority. Release the test only after
that independent capture. Preserve original method assertions and fail closed on
unknown identities, timeout or cleanup failure. Do not restart services for proof,
trust a facts array as kernel identity, erase retained data blindly, remove the
retirement check, add a new exported component or change product lifecycle.
Use the existing serialized runner, resource/health bounds, installation journal
and unconditional ordinary restoration. The existing eleven raster methods remain
unchanged and unrun; this correction does not multiply them into per-change boots.

### 2026-10-15: retained diagnostic installation presence reassessment

Actual workspace runtime4 at
`.scratch/P-051-transfer-workspace-runtime-4/run-LzidCYmT/` refused before
instrumentation. Its `runtime-result.json` records tests0,
instrumentation_attempted=false and natural emulator retirement. The prior
installation phase's `failure-retained-ownership.json` records no mutation
attempts and no confirmed removals. Its separate retained journal remains
authoritative; the outer result's empty current-new-installation map does not
mean the historical target was removed. Its subsequently terminal whole result
remains FAILED: ordinary restoration passed, all resource-event counters were0
and peak was5996548096 bytes. No core-method execution or whole-pass claim follows.

The phase's saved complete package inventory contains251 rows, the positive
android/SystemUI anchors and final newline; the exact bounded query returned0
with empty stderr. Only the old `.ownedrecovery` target is registered, at its
runtime2-recorded path and UID10216. It is the only package using that UID.
`.ownedrecovery.test` is absent and no catalog package uses its recorded UID10219.
Whole-boot PackageManager messages at lines3029/3048 report a missing scanned
test package and skipped PackageSetting due to missing metadata; subsequent
messages likewise report it uninstalled/missing. These observations establish
the boot's registration state, not why the underlying metadata disappeared.
No uninstall or disappearance cause is attributed to NTCP, another run or Android.

The existing `installation_cleanup.py` phase rejects partial pair presence before
calling the inherited exact-identity or no-process checks. Thus this run did not
read back the remaining installed APK hash or establish complete current
process/UID absence. Earlier runtime2 installed readback is an ownership receipt,
not a replacement for those fresh observations. The causal premise to reassess
is the phase's all-or-none package-registration requirement: the two installations
were separately authenticated/journaled, and PackageManager registration does not
make them an atomic pair across boots. Partial presence alone neither invalidates
ownership of the matching remaining member nor authorizes removing it.

Compare retaining the refusal (leaves the independently owned target blocked),
reinstalling the missing member to recreate a pair (adds an unrelated installation
and cannot recover original identity), and a bounded partial-presence branch in
the existing installation phase. Recommend the third only for historical cleanup
with `allow_already_absent=true`; keep fresh current-pair cleanup strict. Retain
the exact two original package/path/UID/hash receipts and existing bounded query,
catalog, exact readback, no-process, uninstall journal and terminal-absence bodies.

Before any mutation, the partial branch must positively establish the missing
member's catalog absence and non-reassignment of its original UID; authenticate
every remaining member's exact package/path/UID and installed APK hash, including
exclusive UID ownership; and prove complete process/UID/name/suffix absence for
both original identities through the existing positive full process inventory
and name checks. No force-stop, kill or service restart supplies that admission.
Immediately before its at-most-one uninstall, recheck the unchanged unrelated
catalog, missing UID and remaining exact identity/process absence. Journal the
specific owned mutation before executing it. Uncertain command/hash/process facts
or unrelated changes retain ownership and refuse; never fall back to blind erase.

After a successful exact uninstall, require the original complete catalog minus
only the independently confirmed owned removal, both original package and UID
absence, complete process/name absence and the existing repeated terminal check.
Clear installation ownership only after those checks. Record the already-missing
member's disappearance cause as unknown. A resulting receipt proves only owned
installation absence; it does not establish the missing original service
incarnation, helpers, descriptors, quota release, scanner or product lifecycle.
Keep runtime4 sources/failure frozen and its core method unexecuted. This analysis
does not alter any product contract or required review/runtime gate.

The finite regression plan covers both present, either single remaining member,
both absent and strict-current refusal; changed path/UID/hash or shared/reassigned
UID; missing/malformed/ambiguous process evidence and role suffixes under another
UID; unrelated catalog changes; nonzero/uncertain uninstall; and partial mutation
journal preservation. Exercise the existing phase with bounded saved/synthetic
command receipts, not another live cleanup bootstrap or harness. A subsequent
actual serialized workspace run must independently repeat all admission, original
service-capture/retirement, health/resource and ordinary-restoration checks.

### 2026-10-15: fresh independent review blocked on host observer proof

Fresh-context `gpt-6-astra`/high agent
`/root/workspace_transaction_independent_review` returned **BLOCKED**. It found no
additional blocking production-code defect in the bounded workspace transaction
or historical-installation cleanup delta. It independently verified every reviewed
source-pair hash and98 referenced evidence hashes. The actual review is recorded
in `.scratch/P-051-workspace-independent-review-1/report.md`; diff SHA256
`6a7d5afc8a13be9a0f2e93c0a922dc9705bd37ca336d3ca7a5469af04811e2fb`, runtime5 cleanup
delta `fced042cb9c7abc2024d0a17643a2c1c668abc52cc9adbf68e1c3fcbd25c7b39`.

Actual runtime5 at run-VvHLQnmC successfully authenticated/removed the historical
partial installation and reached instrumentation. Host reads established the
storage-role PID5407, cmdline, UID10220 and start ticks, but `run-as ... kill -0`
returned Permission denied. The runner retained no complete role set, never sent
the acknowledgment and obtained no final test verdict. It retained the current
installation pair. Whole runtime is FAILED/tests0; ordinary restoration and natural
emulator retirement passed. Socket throttling increased26 with unattributed origin;
no quiet/performance claim is supported.

The review confirms that the required contract is independently established
original kernel identity and subsequent retirement; it does not mandate a
particular syscall. Successful same-UID proc reads do not imply signal permission,
and EPERM is never process absence. The selected signal observer's premise is
therefore disproved; do not retry the denied call under elevated permissions or
remove retirement proof. Reassess the entire original-role observation sequence
against available authoritative kernel data before a focused observer correction.
Keep the original successful transaction ordering and strict unknown-state/data
reservation behavior. All broader raster/helper/descriptor/quota/scanner and user
flows remain separately incomplete; no review approval or capability enablement
is inferred.

### 2026-10-15: observer causal reassessment and bounded replacement plan

Repeated fixture failures exposed assumptions in the host observer rather than a
new workspace-transaction defect: it first queried after framework teardown,
then assumed historical package registrations survive together, and now assumes
same-UID `run-as` implies signal permission. Actual matching proc identity reads
and EPERM disprove that last assumption. The independent review requires exact
original kernel identity and later retirement, not signal authority. Preserve the
transaction, its original assertions and uncertainty retention; simplify the host
observation to readable authoritative kernel identity instead of compensating with
permissions or another app/native helper.

Options: keep the denied signal gate (cannot complete here); elevate/change Android
policy (unselected); treat EPERM, Binder loss or silence as death (invalid); or use
correlated kernel proc identities and complete process inventories. Select the
last approach only if the existing saved queries and parsers support it. Do not
reinterpret the failed runtime or release storage charges from this observation.

Before acknowledgment, capture/recheck both original role identities from actual
PID/cmdline/start ticks/UID/nonterminal state and correlate complete kernel process
inventory rows. No `kill -0` success is required for liveness already positively
observed from those kernel reads. After ordinary retirement request, require the
original PID absent from complete inventories before and after an exact proc-stat
ENOENT observation, with positive same-UID query context, unchanged boot/installed
identity and bounded freshness. Existing or reused PID, permission/error/ambiguous
output, malformed inventory and query failure must refuse. Zombie/current original
process remains pending; it is not absence. Do not signal a replacement process.
Keep original bounded deadlines, both-role ordering and strict current-installation
cleanup. This establishes only those original role incarnations, not helpers,
descriptors, native-reader retirement or quota release.

Implement as a focused successor of the existing observer with existing proc and
inventory parsing, no new harness/process/export/library/root changes. Finite
controls must preserve the actual EPERM example as unknown rather than absence,
exercise full matching live identities and valid post-retirement absence, and
refuse reused/changed identities, stale/changed boot or UID, incomplete/malformed
inventories, hidden/error proc responses, live/zombie roles and early acknowledgment.
Then run the original focused actual method and all existing cleanup/ordinary
restoration/resource checks. A failed replacement observation triggers diagnosis,
not silent weakening. The actual runtime and fresh re-review remain required.


### 2026-10-15: retained PackageManager metadata invalidates fresh-install inference

Sharing observer6 run-fXt7L3oF refused before instrumentation: the unchanged
fresh-owned-namespace test returned1 with empty output/error. Saved complete-boot
log records PackageSettings skipping both old target/test due to missing metadata,
then PackageManager updating each exact prior code path with “Retain data and using
new”. Old and newly installed UIDs are identical. The default installed-only catalog
omitted those remembered records. A package absent from that catalog is therefore
not proof of fresh data. The explicit namespace guard correctly stopped the test.
Correct quoting and successful run-as equality checks do not support an argv-loss
explanation; no matching target Application process start is recorded before refusal.
The original quiet test does not identify the namespace type/owner; no deleted path
is inspected retroactively. Runtime6 subsequently verified owned uninstall of both
new installations; preserve those original receipts.

Before new installation, add a bounded all-known (`-u -f -U`) catalog plus exact
selected-package dumpsys absence admission, reusing the existing catalog parser and
command receipt constraints. Selected hidden/uninstalled metadata, unknown output,
nonzero/stderr/truncation or changed installed facts refuses before installation;
do not clear/delete data or infer authority from default-list absence. Retain the
existing namespace guard. On a future namespace failure, save only bounded current
UID/cwd/path stat metadata, with no content reads; observation failure cannot turn
the primary refusal into success. Preserve original test/native/retirement/cleanup,
provider155, resources, deadlines and mandatory ordinary restoration.

Reusing the default-list guard unchanged would repeat the false fresh-data premise;
blanket clearing would erase unknown ownership. Select stricter admission and actual
observations in the existing runtime family only. Regress the actual saved hidden-
record/Retain-data log and absence catalog together, plus known absent/retained,
malformed/error/changed/partial outputs. Then root runs the focused original method;
no guest/build/reviewer or product activation is performed during preparation.

### 2026-10-15: saved-command stdout contract correction before sharing retry

Runtime7 run-Dp8QmBhv reached instrumentation but refused original-role capture
with “Positive exact same-command UID context required”. Its saved role0 command
has returncode0, empty stderr and actual stdout containing UID10219 followed by
PID4715 proc stat (start ticks15983). The shared command deliberately returns an
empty string whenever `critical=False`; the caller incorrectly parsed that return
value instead of the saved output. This is an observed caller-contract mismatch,
not evidence that Android omitted the UID. The failed run has tests0, no admitted
role identities and retains its newly owned installation pair; preserve all facts.

Keep the shared command contract and fix only this observer caller in a small
by-reference successor. After command completion, read at most8193 stdout bytes
and1025 stderr bytes, refuse values exceeding the existing8192/1024 parser bounds,
decode strictly, and preserve exact UID, fresh query receipt, returncode and exact
ENOENT semantics. Changing the shared command would affect other callers;
`critical=True` would reject the expected nonzero ENOENT retirement observation.
Neither is needed. No product/native/API, device-test, signal-policy or namespace
change is selected. Invalid encoding, unknown errors, stale receipts and ambiguous
absence continue to refuse; no role/helper/descriptor/quota authority is inferred.

First exercise the actual existing shared command with harmless local commands
and the exact observer function body, including replay of the saved Android
stdout. Demonstrate the previous caller's refusal, corrected positive parse,
strict ENOENT handling, permission/nonzero/UID/size/encoding/freshness refusal,
and rerun existing observer/synchronization/cleanup/fresh-installation controls.
Then freeze the minimal successor with unchanged source/native projection trees,
original guards and resource/ordinary-restoration limits. Bind historical cleanup
to runtime7's actual current-installed-identities receipt; the existing phase must
reauthenticate that pair and full process absence on a later serialized run.
No retained installation is deleted during preparation. Actual Android execution,
both original service captures and retirement remain root's subsequent gate.

The unrun successor is `.scratch/P-051-transfer-workspace-runtime-8/` (context
SHA256 `e842ac3ebb0f3731eee963d963186f3a25060bd795021f56e03aaccdbdf9383c`).
Correction checks establish that only `proc_stat` and the historical receipt label
changed in runtime.py; existing health/cleanup/test bodies, source/native projections,
resource limits and ordinary restoration remain identical. The real shared-command
regression made20 harmless local invocations, reproduced the old failure, admitted
the actual saved UID10219/PID4715/start15983 output and real local UID/proc output,
and rejected17 invalid cases. Existing observer43, synchronization23, cleanup24
and fresh-installation17 controls passed. Shell syntax and full source/context/staging
pins passed. Exact command and finite receipts are in that packet. No Android/build
or cleanup mutation ran during preparation. Actual both-role observation and
retirement, Android ENOENT behavior and independent re-review remain unverified.
Runtime7's terminal whole result remains FAILED with ordinary restoration verified;
its retained pair is bound from the original current-installed-identities receipt.

### 2026-10-15: runtime8 held after recurring installed-APK persistence failure

Do not launch runtime8 unchanged. A later saved full catalog in
`.scratch/P-046-controller-composed7-metered-cell-0ud2hsy5/fresh-all-known-package-absence/before/all-known-packages.txt`
retains the original runtime7 target path/UID10219 but records
`package:null=crypto.crab.app.purl.ownedrecovery.test uid:10220`. The historical
cleanup's installed-only catalog cannot authorize treating that remembered test
record as a fresh namespace. The subsequent all-known guard would refuse; another
build followed by the same cleanup cannot resolve this environment state.

The first saved next-boot evidence now establishes the immediate cause of the
missing test registration. In
`.scratch/P-046-viewer-saved-cell-rz7z2g4t/whole-current-boot.log`, lines3090–3091
report “EOCD not found” and Invalid file for the exact original runtime7 test
`base.apk` path; lines3103–3105 record parse failure and PackageManager deleting
that invalid package. Lines3126/3149 then record missing scanned package and skipped
UID10220 metadata. The later null-path catalog follows this boot deletion; it is
not merely a successful installed package hidden from the default list.

Runtime7 had authenticated the full installed test APK SHA256 immediately after
install and again in `cell/live-capture-context/crypto.crab.app.purl.ownedrecovery.test-sha256.txt`.
That last successful command completed at monotonic220986.23225586, while
`cell/stop.txt.query.json` records `adb emu kill` starting220987.678358906,
1.446seconds later and6.108seconds after install completion. Actual instrumentation
loaded the same test APK. The exact install used `adb install --no-streaming -t`;
stdout says Performing Push Install/Success and stderr records652578 bytes pushed.
Installed local adb help defines this as push then separate PackageManager steps.
There is no selected-package incremental/fastdeploy or host-backed APK dependency
evidence; the boot IncFS inventory reports0 mounts. Ordinary host build cleanup
runs after the emulator has retired, not during the guest's SHA readback.

The next boot explicitly reports userdata was not cleanly shut down at line121,
then e2fsck at line124. Runtime7's emulator receipt proves exit0 without forced host
signals, but does not prove a clean Android/filesystem shutdown. Its exit sequence
uses `adb emu kill`; no guest sync/unmount/poweroff completion is captured. Both
runs use the same explicit persisted data directory and `-no-snapshot`; no snapshot
restore or wipe command explains the transition. The preceding runtime6 boot also
logged invalid ZIP deletion for ordinary pURL/test APKs, so the phenomenon is not
confined to this sharing test's registration.

The underlying corruption mechanism remains unproved: no retained corrupt APK
bytes, post-stop disk consistency receipt, detailed e2fsck output or guest flush
completion identifies whether guest writeback, image persistence or another
storage path lost the ZIP ending. Runtime7 also logs two install_sessions.xml
AtomicFile rename failures, but those do not establish the cause of APK corruption.
Full readback proves readable bytes at that moment; it is not a durable-write
receipt. Preserve this bounded conclusion and the original logs. Investigate the
installation/persisted-guest shutdown boundary before another sharing build/run;
changing cleanup or weakening namespace admission would not diagnose it. This
read-only investigation made no cleanup, installation, image, native, API or packet
changes and launched no build or guest.

### 2026-10-15: selected minimal graceful-shutdown persistence discriminator

Root selected source-only preparation of one bounded two-boot check. Reuse the
existing authenticated intact runtime7 target (UID10219/path/hash/owned inspection
size); preserve the test's null/UID10220 metadata. Introduce one small reusable
shutdown helper that requests normal `adb shell reboot -p`, waits at most60seconds
for the exact owned emulator/session retirement and records emergency termination
only as failure. Command rc0 or adbd disappearance alone never completes it. Keep
old frozen runners intact; share this helper by reference with later successors.

In one serialized existing resource/provider/health envelope, authenticate the
target and full all-known catalog, create a uniquely named synthetic run-as cache
marker using exclusive creation, retain its exact path/size/hash receipt, and
shutdown. One next boot must preserve APK/path/UID/size/hash and marker bytes,
record actual userdata/fsck evidence, then remove only the authenticated marker
and gracefully shutdown. Existing null test state is an explicit unchanged
baseline, not a fresh-install claim. No reinstall, build, uninstall, source/native
projection copy, image repair or application launch is selected.

The principal risks are confusing request acceptance with completed guest shutdown,
losing an owned marker on failure, treating unchanged catalogs as byte persistence,
or inferring clean filesystem state from missing logs. Exercise the real helper
with controlled process/command failure cases; check exact-state/marker bounds and
saved real APK/catalog evidence; preserve unknown-state/marker ownership on refusal.
Root alone launches the final frozen command. This is a shutdown/environment
observation, not sharing-method acceptance or proof of historical corruption cause.

### 2026-10-15: exact task-created runtime7 metadata cleanup successor

Root selected normal uninstall cleanup of this task's runtime7 diagnostic pair,
including the test registration whose original APK PackageManager deleted. The
saved successful push install, twice authenticated full APK hash, original
UID10220/path, and exact next-boot invalid-package deletion identify this specific
ownership; they do not prove current APK bytes or the corruption cause. The old
partial cleanup incorrectly saw only the active catalog and would remove the
intact target while leaving null-path test metadata, then fail fresh admission.

Prepare one source-only successor using the existing exact-two uninstall order and
process checks. Require the original identities, the pinned historical evidence,
current all-known test null/UID10220, no shared/reassigned UID or diagnostic process,
and current intact target path/UID/size/hash before either mutation. Remove test
metadata with normal uninstall, reauthenticate the target and unchanged unrelated
all-known catalog, then normal target uninstall and strict all-known/dumpsys absence.
Keep the current newly installed pair's original byte-authenticated cleanup intact.
Use the sole graceful shutdown helper by reference. No generic historical waiver,
reinstall, direct data deletion, product/native/test changes or build is selected
by this preparation. Alternatives were preserving the null registration indefinitely
(blocks fresh tests) or reinstalling to make cleanup easier (unnecessary mutation).
Local saved-evidence and command-transcript controls must reject wrong null UID,
foreign paths, shared UID, live diagnostic process, changed catalog, failed uninstall
and incomplete absence. Actual normal uninstall support remains a device result;
refusal preserves remaining ownership and cannot pass the runtime gate.


## Delivery continuation analysis — 2026-10-16

The canonical ordinary integration is a prerequisite, not working Send/Receive.
Its Go API exports dormant NewSend but no Start or Receive/Accept; private transfer
Service PREPARE only constructs that dormant source and is Direct-only. Inspection
also found the already reviewed receive backend, incoming storage and classifier
staged under the earlier P-051 packets. Those must be reused, not rewritten. The
2026-10-14 backend correction approval covers 97 natural ordinary/race methods;
it does not authorize the current ordinary composition or Android sink admission.

Selected increment: adopt the exact received backend (owned-source3 operation,
owned-source2 sink, source6 strict parser and source7 authenticated-peer tests)
into the ordinary native module. Rebase only original fixed-workspace admission:
a distinct receive control claim, with no not-yet-known source or payload length,
is captured before dormant NewReceive and consumed exactly once. A Send source/
length claim cannot become a Receive claim or vice versa. Cancel, sink refusal,
held producer return and retirement preserve that original claim and charge.

The real backend receives an authenticated inert offer, waits for an explicit
Receive/Decline action, reserves through its private sink before first payload
Read, streams authenticated exact bytes into a fixed coalescing arena and owned
sink, and verifies its local staged length/SHA/close/commit receipt independently
of file-v1's earlier transport ACK. The selected code retains five-minute absolute
and 60-second I/O/offer deadlines, relay-only fixed destinations, no direct listener,
no foreign-hint destination and no cryptography/protocol replacement. The sink's
positive Android owner factory remains absent: its default value refuses before
network work. This is an implemented native transport mechanism with a closed
Android storage inlet, not usable product Receive.

Alternatives: rewriting accepted backend/Source/store loses proven prerequisites;
a disabled sharing screen creates no working flow; exposing outgoing Start alone
bypasses scan and worker-admission obligations. The selected adoption is smaller
and preserves the accepted control flow. Main risks are accidental offer alias
regressions, a preclaim/direction/generation bypass, slot/charge release during a
held sink callback, confusing ACK with durable receipt, and accepting stale raw
binding hashes after adding the API. Scanning is not required before transport ACK
and does not prevent this receive mechanics work. Scanner selection still blocks
Send, native content preview, Keep and external publication.

Ordered implementation/test plan: (1) freeze exact source origins and a finite
applyable candidate patch while root preserves the canonical module; (2) adopt
reviewed Receive/offer/Accept/sink/parser leaves; (3) add the original receive
workspace claim with focused preclaim, wrong/foreign/consumed owner, sink failure
and held cancellation cases; (4) prepare finite build/API/source-pin updates;
(5) root serializes actual native ordinary/race preservation plus the four focused
workspace methods, fresh untagged Go/JNI generation, source/closure checks,
four-ABI native linking, app assembly/lint and applicable current integration;
(6) brief implementer check then fresh Astra/high independent review. New binding
hashes must come from actual generation; no old hash or invented receipt suffices.

Candidate packet: `.scratch/parallel-wormhole-delivery-1/`. Product/native and
build/API patches are separate; no canonical module/build/storage/manifest files
were edited by this worker. Exact actual execution and review remain pending.
The expected combined native selection is 104 natural top-level methods per mode
(existing ordinary81 + reviewed receive19 + new workspace4), subject to root's
exact discovery/identity checks; no passing count is asserted.

The next Android integration must reuse the reviewed incoming worker/journal
and classifier, implement/precharge the actual incoming JNI/Parcel producer graph,
then connect the exact storage sink/immutable decision and native Direct/Tor lease.
Mandatory scanner policy, operator/trust evidence and user-facing confirmation/
offer/retirement/decision UI remain unfinished. Official public relay addresses
are approved for testing only. The product decision still needed for publication
is a separately approved mandatory local scanner coverage/engine/options/
definitions/freshness policy and its implementation; no SPEC relaxation, arbitrary
override or opaque-only substitute is selected. Usable Send/Receive is unfinished.


### Current Receive/workspace actual validation — 2026-10-16

Root executed the finite current canonical+candidate overlay in an external-network
isolated bwrap namespace under the common lock,1GiB high/2GiB max,96 tasks,
CPU200%,12min ceiling. All104 selected top-level methods passed naturally in
ordinary mode and all104 in actual race mode, no skips/failures/stderr/resource
events; peak905945088 bytes. Two originally absent empty helper directories were
removed by recorded original inode; private Go cache removed after completion.
Canonical native sources and staging unchanged. Local evidence:
`.scratch/parallel-wormhole-delivery-1/native-validation/run-dh49vg_h/`, resultSHA
`eae2df28d08c883de6d21c9f795720f40bcd353d1eb16b0eac7b1976ad189b10`.

Fresh Astra/high review is MISSING: both root and dispatcher attempts returned
`agent thread limit reached`; no reviewer ran and no verdict exists. No substitute
self-review was accepted. Generated API/source integration, Android positive sink/
producer accounting/UI, scanner and publication gates remain open. Full P051 is
not finished and Send/Receive is not enabled.


### Actual Receive raw API generation — 2026-10-16

Current pinned gobind initially panicked in AnalyzePackages because Go overlay file
metadata and parsed syntax lengths differed. Preserve api-896ogkn0 as FAILED. The
existing physical per-leaf symlink projection approach then generated the exact
27 raw files from production-only canonical/candidate sources in api-7beno7mg,
without source copies, test/stub overlays or network access. Added Java types are
OwnedReceiveSink/ReceiveEvents/ReceiveOffer/ReceiveOperation; actual old SendOperation,
Source and Events raw hashes remain identical. All14 actual generated Java source
files compiled with JDK25/SDK37.1 into28 classfiles, each major69. Actual raw
inventory, full diff against the authenticated prior raw23, compiler results and
commands are retained. This is not native linking, private Android sink ownership
or usable Send/Receive. Canonical native module/raw pin files remain unchanged;
four-ABI/template/ordinary integration and independent review remain required.


### Fresh Receive core review and selected build adoption — 2026-10-16

Fresh-context Astra/high agent `/root/receive_workspace_independent_review` returned
APPROVE for exact7-leaf Go Receive/workspace patch f7cad2fc62ccc1d3cd2ba49a7009ab9cd9ba9fa098fb436b1a05feac0a37eefd.
The retained actual104 ordinary+104 race result and exact inputs were independently
verified. No required missing check within Go scope; generated/native/Android
integration explicitly excluded. Full local verdict: parallel-wormhole-delivery-1/
independent-go-review.md. The earlier thread-capacity block is resolved.

Root now adopts that reviewed source and prepares the already-planned additive
build integration, pinning actual27-file/14-Java generation rather than predicted
hashes. Preserve all3 private Source transforms, unchanged old public APIs,
source-drift/closure/ELF/symbol refusals and zero-sink pre-network refusal. Validate
build guards, fresh4-ABI source generation/link, Java/app debug+release assembly
and affected lint, followed by same independent reviewer for integration scope.
No positive Android sink, product execution command, scanner waiver or SPEC change.


### Actual ordinary Receive build adoption — 2026-10-16

Reviewed7 Go leaves adopted locally. Source inventory is exactly483 leaves
(previous479 plus4; summary estimate480/484 was wrong, no source was removed).
Actual27 raw/14Java pins are from api-7beno7mg; outgoing Source/Events/SendOperation
remain byte-identical. Root preserved the exact15 affected preimages in
parallel-wormhole-delivery-1/integration-adoption/before and adoption.json.

Actual offline Gradle build SUCCESSFUL in85seconds:232 tasks, fresh fourABIs,
app debug/test/release assembly, module release AAR, app/module debug+release lint.
All10 build guard tests passed. Module debugAAR required its separate assembleDebug
task; retained earlier debugAAR was detected stale and rejected, then rebuilt.
Packaging inspection follows actual native builder→merged→stripped→APK/AAR bytes,
checks all4 ABI entries and additive Receive classes in both AARs. Comparing
unstripped build libraries directly to stripped packages would be invalid.
Resource counters all0; peak2889117696 bytes. App lint277 warnings/0errors per
variant; native module clean. Receipt integration-adoption/result.json.

Same independent P051 reviewer is reviewing build adoption. Actual Android JNI/
zero-sink admission test is being prepared; not yet run. Positive storage sink,
producer accounting, scanner/publication and usable product UI remain absent.


### Android incoming PREPARE composition plan — 2026-10-16

SPEC B-11/D-4 require original operation/generation/worker authority and reservations before producers. Reviewed incoming storage Source1/3 and classifier Source1–5 provide typed v7 reservation, private writer, closed/reopened byte receipt and structural quarantine classification. Ordinary Android still exposes v5/TRANSFER-only/source>0 binding. The ordinary native Receive implementation has an original direction-specific fixed workspace claim, but no positive Android sink factory. Therefore this patch composes the real Android incoming identity + PREPARE path; it does not claim receipt of local bytes or expose payload/Connect/Receive execution. Rewriting reviewed storage behind another generic session would not close that missing authority boundary and is rejected.

## Ownership and producer accounting
Reuse OwnedTransferService's one private :live_transfer coordinator, one worker/queue, control admission semaphore, retained original Client, metadata debit and reverse Binder witness; reuse OwnedTransferBinding's exact storage/worker PID/UID/boot/start-ticks/job/incarnation proof and one-shot OwnedTransferWorkspaceGate. Distinct incoming IDENTIFY/PREPARE opcodes accept only source=0/length=0/zero digest; outgoing constructor and Source path retain source>0 and original frame. Direction participates in identity equality. No file/name/payload/descriptor is accepted in incoming PREPARE. The durable incoming control charge (2,129,920 = native2MiB + writer32KiB) precedes bind; original actual native fixed workspace is witnessed before any later sink authority. Fixed existing 524,288 Java metadata allowance is cumulative; control and reverse witness are debited as before. This policy is not proof of total Go/C/JNI/Parcel/kernel memory. There are zero incoming payload copies because this increment has no payload method or positive sink. Later positive admission must account the actual copy graph, with quota reserved before its first producer; the hypothetical native3L expression cannot authorize that.

## Alternatives and risks
A public callback-based Go sink could fabricate ownership, so remains unavailable. New standalone Service/process or generalized launcher is unnecessary. The reviewed v7/classifier has pixel-stage predecessors absent from ordinary Android; rebase only incoming/classifier additions onto current Store while retaining typed v7 journal/ledger representations and declining pixel-worker Android adapter exposure. Preserve old schema reader semantics and refuse unknown prior workers. Same-boot Binder/PID/operation completion cannot release external resources; existing Android retirement gate remains unchanged. Failure after an uncertain dispatch fences and retains original binding, workspace and reservation; no retry. No scanner, viewer, Keep, Send, Downloads, product UI or SPEC changes.

## Ordered plan
1. Pin accepted incoming/classifier inputs and current Android preimages; stage only finite effective Java leaves, not a source-tree/cache copy.
2. Extend exact existing Job/Binder/workspace handshake with direction-specific incoming identity and PREPARE-only native Client/ClaimPlatformReceiveWorkspace, no NewReceive/Connect.
3. Extend retained Android Files binding admission for durable INBOUND CONTROL and expose only incoming PREPARE to the existing storage owner worker; keep payload gate closed and all retirement proof rules.
4. Add device tests for exact incoming/outgoing frames, wrong-direction/malformed/bounds refusal and actual private service rejection of a forged main-process storage owner; preserve existing Source admission tests. Existing controlled recovery family is the future positive worker runtime; no new launcher here.
5. Parent serializes compile/device verification and independent Astra/high review. No heavy run by implementer.

## Meaningful validation plan
Compile staged incoming/classifier/storage plus Android worker leaves against actual SDK/JDK25 and generated14-class API. Retain existing280/336 storage/classifier regressions and existing workspace/source tests. New Android tests use real Parcel encoding to establish fixed identity shape and direction separation, reject source/length/digest substitution and trailing bytes, and bind actual nonexported private worker from main process to prove forged owner cannot initialize native state. Positive exact storage-process preparation requires the existing recovery fixture, original service namespace and actual native lib; stage its small diagnostic delta only after API/source composition is complete. No build/runtime result is claimed. Inspect source diff for no payload/Start/Connect/scan waiver or cancellation-as-retirement path.

## Concrete diagnostic reuse refinement (before fixture editing)
The existing ownedContentRecovery fixture already runs one capped worker in the authenticated :owned_content role. Add one fixed command16 to that excluded fixture, restricted to API36/x86_64/4KiB and the existing disposable package. It opens a positively empty v7 namespace, reserves incoming control, performs actual private-service authentication and PREPARE, waits up to5s only for the exact local reverse workspace witness, then cancels and asserts unchanged charges + actual same-boot retirement refusal. No payload, Receive operation, Gate/TLS, network or new launcher. The new device method calls this fixed command; host must keep the original package/Cell/resource/health/cleanup guards and fresh-data discipline. A local observation timeout is failure, never retirement proof.


### Actual Receive JNI admission and owned cleanup — 2026-10-16

Focused API36/x86_64/4KiB device case PASS at
P-051-live-core-android-cell-rwmox4ae/result.json, SHA256
9abd0b6c3cd2b3fca29481782928717fe40ff206bc0de198edadaeddbead9779.
Actual14 top-level generated types initialized. The original Receive workspace
claim is single-use/direction-bound; before-claim/active/retired reuse refuses.
Zero sink Connect produces exactly1 Failed Outcome, zero Gate/Trust/Offer/Progress,
and actual native AwaitRetired completes. Native segment34ms; natural1JUnit0.044sec.
This is negative sink admission only, not a positive storage/transport/user flow.

Actual target/test installed-before and installed-after hashes equal admitted APKs;
explicit no-INTERNET manifests, exact method discovery/receipt and native/DEX/ZIP
checks passed. Current155/Play provider, freshboot, API/ABI/page,120sec initial and
30sec terminal health retained. Owned packages uninstalled; emulator and collector
retired, no remaining exact members, protected SDK/profile metadata equal. Cleanup
SHA9129e771411435e229503c5c96a8dcf5a310e59aec84006dc97831c04e5d215a.

Runtime memory peak5369991168 bytes; memory.high395, sock_throttled194, max/OOM0.
This is not a quiet resource/performance measurement and not all-zero event proof.
Earlier probe attempts retain their real config/bind/lineage failures. No device
claim is inferred from them. Thin adapter fixed only supported pureJava25 config,
existing Android-test INTERNET removal, cached ordinary stdlib selection, metadata
output directory, exact empty generated moduleR admission and two actual priorboot
lineage fields required by updatedCell. No assertion/health gate was dropped.

No SDK/native/cache/project trees copied. Ordinary5 APK/AAR hashes remain unchanged
after this separately built diagnostic; no ordinary source-set switch occurred.
README/ARCH/provenance now describe the actual bounded facts; executable native
source unchanged. Final native/build/JNI independent review is pending. The next
separately staged work is actual Android incoming PREPARE/Binder authority; positive
sink, payload producer retirement, routing, scanning and user-facing flow remain open.

Final fresh-context Astra/high agent `/root/receive_workspace_independent_review`
returned **APPROVE** for the bounded locally adopted native/build/JNI increment.
Final15-file identity SHA2b720a8fa3d903a98d8e8d07104067fc57153c0170b3b520326e3b101a919bec;
full verdict in integration-adoption/independent-integration-review.md. No required
bounded missing checks. Earlier Go104+104,4ABI/app/AAR/lint/guard and actualJNI
evidence verified independently. Positive Android sink/producer/PREPARE wiring,
network transfer, UI/scanner/publication excluded; P051 stays in progress.


### Android incoming PREPARE staged increment — 2026-10-16

Packet `.scratch/parallel-receive-android-sink-1` contains14 finite Java leaves, exact current preimages, component.patch and source-map. Scope is actual direction-specific storage/worker Binder admission plus original native Receive workspace witness; claim remains unconsumed and no positive sink/payload/Connect/received-local path exists. Existing recovery fixture command16/device method is staged for original-role positive PREPARE plus cancellation retaining2,212,552 bytes and same-boot retirement refusal. Actual Android receipt, complete producer graph and scanning/publication remain open. No compiler/emulator/heavy job ran. Static whitespace diff and packet hashes checked; all canonical target preimages still match. Source-map SHA551b86d8bac30fd40cf93b6a7040f7fb30ea02c260a08d56062817745c4397cc; freeze SHAebc93c151a6ac8264d7c2fe73a77f09054e5c641a9f3f811466e9bc0c246f6de. Parent owns serialized compilation/device verification and independent Astra/high review.

Rebase limit: accepted Store incoming/classifier methods are preserved; absent concrete Android pixel adapter default/endpoint removed rather than adopting unrelated runtime. Historical SDK336 closure includes those unrelated pixel classes, so it is pinned as predecessor evidence and cannot be blindly overlaid on the current-app composition. Preserve applicable original incoming/classifier/ordinary regressions with current main sources; no336 result is claimed for this packet. Historical recovery commands1–15 remain unchanged with their historical journal assumptions; run only fresh-data command16 for this v7 observation.


### Finite incoming Android validation overlay — 2026-10-16

The frozen14 implementation leaves remain unchanged. `parallel-receive-android-sink-1/validation` adds exact-path source exclusions plus staged source roots, four source-linked reviewed missing JVM test classes (18 incoming/20 classifier/3 QP count/6 QP parity) and the explicit accepted Ledger/Store generic-kind regression delta. Every existing ordinary JVM/device source and test method is preserved; the Store correction adds one legacy-v1 kind refusal test (+48 natural methods total). No source-tree/cache/project copies, launcher or test filters. Pre-Javac assertions require all unchanged ordinary sources and staged replacements, and reject canonical originals. The existing recovery init remains responsible for diagnostic package/manifest and is applied before the overlay; only debug/test tasks for that profile. Commands/input manifest/diff are in validation/README.md, inputs.json and reviewed-test-adjustments.patch. No Gradle/compiler/device run. Validation freeze SHA4064fd384586b27c338c3166ce4d1dc042f9d181c73e0b6c7132b0c21b29095d; source-overlay SHA1f06f6383424d002a1622e2b73f829c2ce4e3e96b50fbc894f00d6c81800affe.


### Incoming classifier allocation-test compiler correction — 2026-10-16

Actual root Gradle build compiled the14 staged production leaves; added JVM tests could not compile because Android's --system image omits java.lang.management/com.sun.management. These are host-only allocation counters, not production APIs. Preserve Java25 and Android compiler isolation; use public reflection to exactly ManagementFactory.getThreadMXBean and com.sun.management.ThreadMXBean. Do not query implementation classes, use deep access/module opens, skip tests or substitute unsupported counters. Preserve20 warmups, same file/parser calls and exact8MiB assertion; require supported/enabled counters and nonnegative monotonic readings. Missing classes/methods/access/counters fail the test. Reflection lookup occurs before warmup/measurement; reflected sample-call overhead remains included in measured bytes, with no deduction or larger bound. Keep20 classifier methods and all48 added methods. Retain original accepted source via provenance and preserve validation v1 inputs/freeze; change only the classifier test link to a finite local portability leaf. Parent reruns the same build; no heavy run here.


### Incoming PREPARE existing-runtime adaptation plan — 2026-10-16

Reuse P-051-transfer-workspace-runtime-9 runtime body, strict installation cleanup/fresh all-known absence, original-role inventory/proc-stat observation and guest normal-poweroff helper. Reuse latest current P-050 capture Cell (now155 + mandatory latest_owned_boot_uuid/prior_capture_boot_uuid) with existing completed-line collector and rich current-provider validation adapted only to that exact current Cell source; never restore stale154 source/health. Preserve8192MiB guard,7G/8G/512MiB swap/CPU300%, common lock, exact package/Cell, source/native/APK ownership,150s instrumentation/30s host capture and45s test ack bounds. No source/cache/project copies or build/emulator execution.

Prerequisite: the frozen command16 test lacks existing ready/ack capture. Stage one excluded diagnostic-only derivative, preserving every original assertion and keeping its fixture connection bound through the existing exact nonce/path helper before unbind. A finite derivative of the existing source-overlay recipe substitutes only this test at a later serialized build boundary; current14leaf/activevalidation remain untouched. Ack is no test-success/native-retirement/scanner evidence; require original natural JUnit + independent exact process retirement + package cleanup + health/natural guest shutdown.

Select only the one command16 method. Ordinary forged-owner/Parcel admission tests remain separate ordinary-package profile because selecting them in this two-role recovery runtime would lack original authenticated storage-role authority; do not synthesize that role. Actual diagnostic APK build/inspection receipt is a required root-owned binding, not a guessed hash. Existing all-known retained packages refuse; this adaptation does not auto-delete historical metadata. Current new task-owned installation cleanup remains exact and mandatory.

Ordered work: stage test derivative + source-overlay diff; pin current Cell/collector/provider/runtime/helper + actual boot lineage; prepare finite in-memory runtime substitutions and guarded runtime-only entry + root build-receipt template. Static syntax/hash checks only. Root waits for ordinary build terminal, then builds with existing recovery init and derivative source overlay, inspects actual sources/native/APKs, binds receipt and serializes runtime. No Android sink/Connect/payload/product enablement or SPEC change.


### Actual current-app incoming PREPARE compilation/JVM validation — 2026-10-16

The unchanged fourteen-leaf candidate compiled against the real current app/native dependency. First attempt failed added host-allocation-test compilation because Android compile stubs omit JVM management APIs; preserved as validation/execution1, with no test execution claimed. The finite public-reflection correction retains the exact interface/counter,20warmups,8MiB bound and failures for unavailable/nonmonotonic counters; no skip/fallback/compiler weakening. Actual execution2 passed864 JVM methods in66suites with0failure/error/skip, debug/test/release APK assembly and current debug lint0errors/279warnings. Two added lint entries duplicate canonical and staged existing application-context singleton sites; the release lint XML is historical, not a new execution result. Peak2651504640bytes, all memory/pids events0. Exact result: `.scratch/parallel-receive-android-sink-1/validation/execution2/result.json`, SHA2bd1770393d9ba154ca9e8952693ddae632c83fdfb980f16027a1dd8157fc10b.

Root brief correction check found no positive sink/NewReceive/Connect/payload/UI/scanning waiver or cancellation-as-retirement path. Current compiler receipts require all ordinary unchanged sources and exact staged replacements; existing test methods retained plus48 natural new methods. This is not device proof or canonical Java adoption. Independent Astra/high substantive review has started in parallel with the required existing recovery-runtime adaptation. Command16 needs the existing ready/ack diagnostic rendezvous to capture both still-bound original process identities; that excluded test derivative will be separately pinned and checked. Ordinary two-method Parcel/forged-owner device regression remains required.


### Actual incoming PREPARE device failure and cause — 2026-10-16

The inspected recovery APK pair ran on actualAPI36/x86_64/4KiB/current155/IntelHW in runtime-preparation/run-g93y9tjn. Both Parcel/forged-main-owner admission methods naturally passed0.503s,0skip, on the diagnostic package (no production-package runtime claim). Positive command16 naturally failed1.008s before facts/rendezvous: expected92-byte long[11] reply, actual80-byte reply. Expected92 remains unchanged; this is not accepted evidence. Actual original roles were not captured; conservative cleanup retained only the new owned test pair UID10216/10219. Emulator normalexit0/no sessionmembers; max/OOM0, socketthrottling2881/unattributed, no quiet/performance claim. Original runtime-result stays FAILED.

Exact causal inspection found both product prepareIncoming and fixture incomingPreparation use Store.handoffWorker immediately after REGISTERED INBOUND CONTROL. That method delegates completingWorker, which correctly requires incoming STAGED/closed sealed output. It therefore deterministically refuses before prepareReceive; do not relax this completion gate. Selected correction: a narrowly typed original-current registered INBOUND CONTROL metadata accessor for the two preparation callers, preserving original token/owner/operation/current-state checks and all completion/source/payload refusal. Add causal regression and negative stale/wrong-kind/stage/cancelled cases, then repeat actual positive device check. Separate host wholeboot-event predicate must include the independently admitted preflight4 events plus main2, with strict missing/extra/reordered/failed/skipped controls. Existing exact remoteSHA/UID/path cleanup can remove this same new owned pair on a fresh guarded boot before requiring all-known absence; no historical or unrelated installation is selected. Fresh Astra/high review returned REWORK1 for actual-device/cleanup/restoration gaps; no canonical candidate adoption.


### Incoming PREPARE integrated locally after independent approval — 2026-10-16

Fresh Astra/high review round2 APPROVE covers exact21 Java leaves and2 documentation drafts; full report parallel-receive-android-sink-1/independent-review-2.md SHAac0454e352da33d7b857d4266129e2c380277c0bd55ccc7e246627410397a242. Actual diagnostic API36/x86_64/4KiB/current155 run-50bl0oyo passed natural2 admission +1 original-workspace/cancellation methods, retained original roles until external capture and independently verified their retirement. Exact package cleanup and normal emulator shutdown passed. This is not production quota-release authority. Clean ordinary restoration2 passed869 methods/67 suites, D/test/R, lint0errors/280warnings, and actual APK DEX/manifest diagnostic exclusion plus unchanged four-ABI native hashes. Its result SHA5f70dafcf8b9e1f2e4ccbcc1826e4abffb2ca3ef12198b33bbb63df0ff50020e. Earlier FAILED runtime and incremental-Dex-restoration receipts remain unchanged.

Root rechecked all source/preimage hashes and locally adopted only the exact approved21 Java leaves plus2 docs, preserving finite preimages. Adoption receipt revision2/adoption/adopted.json SHA76a501e3bea5488c7cd2e2f88348e711c77f1d6b0ebe8933539d1147f690b015. No staging/commit, SPEC edit or UI enablement. A normal-source validation without overlay then succeeded in1m22s, all869 tests retained and debug lint0errors/277warnings (staged overlay duplicates absent). Exact final artifact receipt is revision2/adoption/canonical-validation/result.json. The bounded incoming CONTROL PREPARE component is complete locally; P051 remains in progress.

Next concrete implementation is private received-byte inlet/closed receipt and Android reconcile correction, with separate parallel private native Go/JNI bridge. Actual payload producer accounting, native-to-storage device flow, external retirement, mandatory scanner and user-facing preview/Keep/Send remain unclosed.


### Concrete private byte-path candidates and actual validation start — 2026-10-16

Parallel implementation produced the frozen13-leaf Android storage inlet (8mainJava,6new ordinary methods,2focused device methods), plus the seven-leaf private native Go/JNI/facade bridge and8new portable tests preserving all104 methods per mode. These are staged candidates, not working Receive or publication. The first native launch refused before Go execution because3 recipe hashes still named the pre-adoption baseline; exact current approved source/overlay equivalence was verified and a separate host2 successor preserved that preflight failure. Host2 then actually failed its first package compilation: int64 length combined with int32 chunk limit. No test method or race result is claimed. A separate bridge2 sink revision converts the chunk constant once to int64 without changing bounds/profile; host3 is queued.

Root is now running exact Android ordinary overlay validation in parallel-receive-storage-inlet-1/ordinary-execution1 (expected875 natural methods, no filters), with the original project/cache and controlled6GiB scope. Actual outcome pending. Existing-family exact two fresh-package device runs are being prepared separately; private native generation/link/device byte-path proof remains unrun. No canonical storage/native bridge adoption or scanner/UI waiver.

### Incoming storage inlet review correction — 2026-10-16

Fresh Astra/high round1 returned REWORK with two source-established P1 findings
(report `.scratch/parallel-receive-storage-inlet-1/independent-review-1.md`,
SHA `e96d651ae331542cbb7e5ff49d8043c9a1240c30e6fdce783c0c1490a4d83630`).
Receiver metadata admission did not precede originating adapter observation/abort
Parcels/IPC; an asynchronous original-owner fence during physical FINISH could
precede a successful receipt because cancellation queued behind the same worker.
Rejected frozen13 and875-method evidence remain historical; no diagnostic run or
adoption is authorized from that snapshot.

Successor analysis is `.scratch/parallel-receive-storage-inlet-1/revision2/ANALYSIS.md`.
Add finite original-owner attempt admission before every allowed producer, grant
only exact N after authenticated ACCEPT ack, never refund failed attempts, and
cache true retirement only in the matching terminal phase. Recheck asynchronous
endpoint fencing after physical work and before ack/receipt exposure, retaining
same-worker physical cleanup and all external reservations. Keep fence nonblocking.
Meaningful ordinary phase/exhaustion tests and actual original-adapter Android
producer counts, held-force asynchronous fence/refusal/cleanup, plus an unfenced
positive control precede re-review. Reuse only the existing two fresh-installation
recovery runs and require both original roles for the new held-I/O second method.
Root owns serialized build/device/restoration validation. No native bridge,
scanner/preview/UI availability, transport receipt or quota-release gate changes.

## 2026-10-16 native bridge review round1 — cancellation handoff correction

Fresh Astra/high reviewer `/root/receive_private_native_review` returned REWORK for two source-confirmed races. Cancel publishes abort before the actual sink fence, allowing successful-drain retirement to release the owner first (P1). Separately, Cancel between retire's ready decision and deferred workerDone can leave zero workers with retiring=true and active admission stranded (P2). Root verified both against surrounding guards. Preserve the original single owner, nonblocking fence, success-drain/explicit-abort distinction and conservative external quota. Correct the original cancellation/final-retirement transition and add deterministic tests for both exact handoffs before rerunning affected native checks and review. No SPEC change or admission shortcut is selected. Report `.scratch/parallel-receive-native-bridge-3/independent-review-1.md`; actual four-ABI pass remains valid for its original bytes but does not approve this pending correction.

### Original Receive Tor composition draft plan — 2026-10-16

Focused analysis precedes implementation in `.scratch/parallel-receive-tor-composition-1/ANALYSIS.md`. Original receive v4 and transfer coordinator are Direct-only; main's exact TorController.ReadyRoute cannot be recreated in the separate transfer process. Stage a package-private main-owned one-use Binder lease, captured only after explicit route/start confirmation, forwarded unchanged through a distinct v5 Tor preparation and bound to the original incoming job plus actual transfer incarnation. Original Client retains storage generation and uses Tor mode/exact numeric proxy; its Gate separately verifies the same current ReadyRoute. Main owner/lease/route/parent death fences original adapter and exact original ReceiveOperation with no fallback/replay/quota release. No new Tor controller, public native factory, trust adapter or UI activation.

Fixed32KiB lease/lifetime plus1024-byte per-check debits precede BOTH-endpoint bounded control producers within original512KiB cumulative transfer metadata; exhaustion refuses before more producers, with conservative transfer-length usability limitations to measure. Direct/source2 receipt/accounting lifetimes remain. Planned ordinary checks distinguish immutable route/generation and finite exhaustion; root must compile/lint and exercise exact real-controller loss/death and original-service native/storage flow before fresh Astra/high review. Existing Direct protocol source/execution packets remain untouched; no heavy job, SPEC/AGENTS/ARCH/P046 edit, canonical source adoption or scanner/publication acceptance is included.

### Original Receive Tor composition source packet — 2026-10-16

`.scratch/parallel-receive-tor-composition-1` now contains8 finite changed/new Java leaves (7main/6new ordinary methods), focused supplier-relative diff, exact18-leaf source map (11main) and standalone strict source-membership overlay. Original v4Direct wire/profile and frozen Direct packet are untouched. New v5 forwards exact main-owned ReadyRoute lease+original owner token into originalCoordinator/Client; each check is debited before both endpoint producers, with nonallocating exhaustion refusal. Private facade retains the exact returned ReceiveOperation back in its original adapter for coordinator route/parent-death cancellation; adapter fence remains a volatile write. No new native API, Tor controller, trust substitution, worker, quota reservation/refund/release, UI or Connect activation.

Implementer correction check read the complete diff and checked selected dependency/supplier/canonical preimage hashes, static whitespace/delimiter balance and exclusion membership. No Java/Go compiler, Gradle, lint, network/device/native process ran. The existing metadata cap admits3561024-byte checks after ordinary controls/fixed claim in the new regression arrangement; longer/fragmented/full-size usability is unproved and exhaustion cancels. Cross-process original one-use identity/death, actual controller loss/restart and original-operation fence/bind races, real native Tor/storage bytes, trust/DNS and actual resource observations remain root-owned build/runtime gates before fresh Astra/high review. Main lease construction is fixed operation-control preparation; its inclusion in the32KiB BOTH-endpoint allowance must be assessed in that review. Route loss conservatively fences pending local access for the original worker lifetime, including after transport completion; any later separate local receipt ownership needs explicit implementation/testing. No product readiness or scanner/publication claim; canonical implementation remains unchanged.

### Tor composition fixed-backing correction and static freeze — 2026-10-16

Before final freeze, root required resolving maximum16MiB usability within the common metadata cap. The earlier per-check1024-byte approach is superseded: reserve fixed32KiB before constructing the original transfer consumer; retain one immutable20-byte CURRENT Parcel with32-byte capacity, serialize all synchronous checks through it, and receive only Binder's onTransact true/false status with null reply. Main still checks the exact original ReadyRoute on EVERY Gate call, writing no app reply payload. Caller verifies unchanged bytes/size/capacity before/after IPC. No new per-check app Parcel/array/string/backing, readiness cache/frequency reduction, common-cap increase or quota exemption. A held call retains explicit inFlight/original native callback ownership until actual return; fencing never recycles/replaces/releases it. Framework/kernel/JNI runtime allocations and actual status/null-reply behavior remain separate measurements.

Current packet has7 changed/new Java leaves (6main/8new ordinary methods), source map17 leaves/10main, source-map SHA531bf2619dde585652d63686903d6a7d8f3062679393e6f431145fda2dd843d1 and manifest SHA373fb4b941a55ba59402a3425b2133abb288dcbfcbb483120d3d944e67c3ae82. Parent adopted storage14 while drafting; only this new packet's canonical preimages/overlay were refreshed after exact supplier equivalence and adoption receipt4cc2106041f7562cd022c0411fbe94aa269f40eb3a0a591d01a6f8a51635308c. Earlier frozen packets were not edited. Static source/dependency/supplier/preimage/whitespace/delimiter checks now pass; first preimage check refusal is retained in the conversation rather than represented as a pass.

Eight unexecuted JVM methods include33,554,432 scalar current checks (two per one-byte fragment of16MiB) with one fixed debit, entered-call exclusivity, fence/actual-return separation and fixed-reservation refusal. Installed primary Android36 API sources document nullable reply/onTransact result and capacity semantics; hashes/read scope are in android-api-source-inspection.json. No compiler/Gradle/lint/device/network/native run occurred. Actual original cross-process true/false/nullreply/RemoteException/one-use identity/death, stable request backing across maximum-size callbacks, blocked CURRENT native ownership, actual controller generation loss/Tor bytes/DNS, build/restoration and fresh Astra/high review remain root-owned gates. No user-content/scanner/Keep/Send/publication availability claim.

### Tor local receipt lifetime correction plan — 2026-10-16

Root identified draft1's conservative route fence after actual transport retirement as inconsistent with approved B11/D4 pending-local lifetime. Finite successor `.scratch/parallel-receive-tor-composition-2/ANALYSIS.md` preserves draft1 and active Direct packets. Existing private facade must verify actual Retired on its exact original operation plus matching physical receipt/successful drain/actual storage actor retirement, then original adapter atomically hands captured route ACTIVE→LOCAL with no CURRENT entered. Route loss winning before handoff still fences; later route loss cannot invalidate pending local bytes. One-use main DETACH removes Tor observation/control without quota release. Original parent/main death and explicit local cancellation retain D4 ownership. No caller retirement boolean/native API/spec change or new controller/framework. Add before/after/inflight/race JVM coverage, then prepare existing excluded fixture crossprocess/real-Tor validation; root owns all execution and fresh review.

### Existing-family Tor validation preparation plan — 2026-10-16

Separate ignored `.scratch/parallel-receive-tor-validation-1/ANALYSIS.md` plans minimal excluded derivatives of existing Direct fixtures over corrected Torcomposition2. Reuse actual native3/native4, adopted storage14 and official endpoints. Actual main native Tor startup/ReadyRoute precedes one-use lease; storage forwards it before original Tor PREPARE. Finite64 crossprocess reuse, serialized exception refusal, held actual native Connect CURRENT/fence/actual-return, and original Tor32769-byte receipt plus post-retirement DisableNetwork loss distinguish control/lifecycle behavior. Existing ready/code/sender/role-capture/package-cleanup guards persist; held cancellation requires explicit expected-negative host outcome, not relabeling a failed positive peer. Bind latest actual Direct terminal/restoration only after completion, then actual new artifacts. Full16MiB Tor payload/profile is an additional exact runtime gate; no33million Binder loop, new controller/trust/API/framework or canonical/SPEC edit. Root owns all heavy execution.

### Original Tor precharge transition implementation plan — 2026-10-16

Composition3 focused analysis is `.scratch/parallel-receive-tor-composition-3/ANALYSIS.md`. Draft2's main capture precedes original CONTROL admission; later Remote debit cannot fund it retroactively. Split SAME original Tor IncomingIntent into v5 reserve-only (original durable CONTROL/job/worker plus original Coordinator metadata admission), opaque private control receipt, off-UI one-use capture admission, then main permit consumption and off-UI one-use completion on that same intent/binding. Immutable endpoints/route and original owner/epoch/job/incarnation remain exact. No Direct bootstrap, new budget/session/controller/native API, payload/UI or spec change. Main capture itself performs no synchronous Binder wait. Fixed route allowance64KiB remains within existing512KiB metadata/2MiB original control, with no new quota reservation/refund/release. Wrong identity/phase/replay/ambiguous dispatch or owner death fences original attempt; original cleanup/retirement stays conservative. Add capture/complete/cancel/race/refusal tests, retain existing12 tests, and prepare strict diagnostic-before-predicate JVM source overlay with actual native Java14. Root alone executes; latebind actual I2P/Direct restoration/APKs after current runtime terminal.

#### Original Tor precharge source3 implementation checkpoint — 2026-10-16

Staged finite implementation at `.scratch/parallel-receive-tor-composition-3/` with source-map SHA `937f4ab78f921c2c5b7c377a4b39abcc861bdf9b2dac105cb2f010ac652993e0`, nine Java leaves (seven main, two test), focused delta and original supplier/canonical preimages. Same original durable CONTROL/IncomingIntent/worker/binding now receives an actual fixed64KiB debit acknowledgement within the unchanged512KiB metadata cap before returning a private reserve control. That original control validates current identity and one-use CAPTURE before an opaque private permit permits main ReadyRoute/Binder/listener construction; one-use COMPLETE consumes the same original control before uncertain original prepareReceiveStorage dispatch. No second reservation, scalar admission constructor, Direct bootstrap, controller, UI/network activation, fallback or quota release was introduced. Retained CURRENT empty-reply exception fencing and actual retired+drained LOCAL receipt handoff from source2 are preserved. Source correction also closes an owner-death-before-listener-registration race and permits authenticated bounded CANCEL to fast-fence the original phase/storage even while CAPTURE/COMPLETE holds admission.

Static input/preimage/method inventory checks passed and the inert Python context binder parsed. Twenty-two new source methods comprise twelve route/lifetime methods and ten original-intent identity/phase/refusal/cancel/race methods; none was executed here. The root-owned unit-only producer has actual-vs-expected/missing/extra compiler diagnostics before the strict Java25 predicate and verifies3 receipt-bound APK slots before/after success/failure. Context remains unbound while root restoration/build owns those slots. Composition2 and failed JVM1255 evidence remain unchanged. No compile, Android Binder/native-Tor runtime, full16MiB usable-transfer, ordinary assembly/lint or independent-review pass is claimed. Exact commands/remaining gates are in the staged README and `jvm/README.md`; no SPEC amendment is needed for this in-scope control-flow correction.

Source3 JVM binder correction1: root's first bind refused before mutation because its status/role-relative schema was taken from a different historical restoration. Rechecked actual original producer `parallel-receive-protocol-execution-1/inspect-restoration.py` and terminal receipt `restoration-RMmTnACB/restoration.json` SHA `e024496612aaeb55de1940816cf64c875a0e30769a06ac6c4600a77dbbaa1e55`. The finite binder successor now requires that producer's exact `ORDINARY_PROJECT_DEPENDENCY_AND_NATIVE4_RESTORED` status, absolute debug/test/release slots and published byte/hash/package facts, terminal exit0 files, diagnostic exclusion/native483 facts, original context and seven native preimages; it only binds when all current APK bytes match. Failed binder preserved; `jvm/binder-correction-1.json` records changed binder/init and unchanged frozen Java map937f4…. Python parsed and actual receipt metadata checked, but active I2P build owns outputs, so no current APK read/bind or heavy job ran here. Next bind uses root's next actual terminal restoration receipt.

Source3 exact I2P-build APK provenance successor1: actual trace-build64323 root terminal0e2f8495… linked ordinary91a21c3f… PASS, but its test APKdfc13404… differs from old Direct restoratione024…. Kept old schema-specific binder unchanged and added a finite no-argument `jvm/bind-i2p-context-1.py` for that exact build/receipts. It verified actual dispatch→original ordinary-inspect producer/input/freeze, terminal exit0s, compiler receipts, exact role-relative published3APK byte/hash facts, all483 unchanged underlying ordinary-native source leaves plus7 native inputs, and unchanged actual Java14/native4/source3Java. Binding passed without a heavy job and wrote `jvm/context-i2p-1.json` SHAc8d6c8d7ee2e5e9d23e4c46bbb1d4c8aab8718b20a7013e79ec25f1fa64fff23. Its strict initializer and exact unit-only command/evidence are in `jvm/i2p-context-1.md`; frozen Java map937f4… remains unchanged. No Gradle/JVM/Binder/Tor runtime pass is claimed.

Source3 JVM init-only membership correction2: root attempt6154 actually refused before javac (10s); its diagnostic showed all7 staged main leaves missing, extra[], Java25. Traced exact cause to the overlay whitelist exclusion closure applying to package directories: directory paths are absent from the file-only exact set, so it pruned every staged tree. Added finite `jvm/i2p-context-2.init.gradle` (SHA2e28bd78ac686692fbf5c74b309e15b7886aa7590d78e5a43871a1d91f9224c7), allowing directory traversal before the unchanged file predicate and strict expected-membership/Java25 checks. New execution-i2p-2 evidence keeps failed1/init/context/logs intact. A finite actual-path model reproduced old main0/test0 and corrected main7/test2 with canonical/unselected file exclusion preserved; no Gradle pass is claimed. Java map937f4… and contextc8d6… remain frozen, no current APK read/rebind occurred while root Directbuild7 owns slots, and any reuse waits for actual restoration plus exact unchanged3APK guards. The separate earlier NDK-path configuration failure remains distinct evidence.

#### Original Tor Android validation successor2 plan — 2026-10-16

Actual source3 JVM18866 passed905 tests/71 suites (ordinary883+new22, exact Java25 membership, no failures/errors/skips, APK slots unchanged), receipt426df7b4…. Next finite staged packet `.scratch/parallel-receive-tor-validation-2/ANALYSIS.md` targets actual main real ReadyRoute→original OPEN/v5/reserve/opaque capture/one-use completion→same original Coordinator/Go Client/facade/JNI4/Binder/physical storage. Extend only excluded existing recovery probes/driver, preserve Java map937f4 and actual native4/Java14, fixed official endpoints/system trust, no alternate controller/fake readiness/native bypass. Actual positive32769 and16MiB gates use bounded explicit synthetic host sender. Separate actual cross-process CURRENT false/exception/nonempty/held-return tests preserve exact identity, and actual retired+drained handoff tests distinguish prior route loss from later pending-decision survival. Source preparation comes first; root owns assembly/lint/emulator/public protocol/role cleanup/restoration/review. No runtime claim follows from the JVM gate.

#### Frozen original Tor Android source/producer and actual import smoke — 2026-10-16

Finite `.scratch/parallel-receive-tor-validation-2/` now stages8 diagnostic Java leaves and9 exact Android methods over unchanged source3 seven-main Java bodies/map937f4…. Source map2f9c0bd483cd86dd024ec1ead4f9b3bd40f3224f9a5388bd15888d56cceb188e and manifestf3f508c4017bc5a2bb16371a36f4994736306362211dc263deaa1f7946c7efba are frozen. First gate uses the actual existing native TorController/ReadyRoute, original OPEN/reserve/capture/complete, original Go Client/facade/JNI4/Binder/storage and32769 bytes. Additional staged methods cover maximum16MiB, before/after actual retired+drained LOCAL handoff, exact retained CURRENT reuse/wrong generation, false/thrown/serialized exception/nonempty reply and held native callback return. Tests are source only, uncompiled/unexecuted here. The native Tor positive bypasses all excluded fault-forwarding Binder seams. Original physical receipt/hash/drain, actual native retirement and retained original quota remain separate assertions.

Actual canonical17 adoptiona550f9… and canonical484 PASS1cfa1264… justified only a finite preimage rebase (one adopted facade preimage; no main body edits) and exact ordinary Java14/raw27/JNI4 in-place checks. Final inert build context19b3c046b4cc2cf8d48fe6e657adb45e22908a992b9a5893f6eb8646c017dbd5 retains the original :liveDeliveryNative ProjectDependency/source-built generation484, with no binary substitution/copies/task disabling. Its bounded original build producer runs clean/diagnostic assembly/lint, does not restore ordinary APKs, and requires root's ordinary484 restoration/exclusion checks afterward before another preflight uses current canonical slots. No heavy job or canonical source mutation ran in this subagent.

Actual waiter import collision42470 motivated separate runtime-only `.scratch/parallel-receive-tor-import-smoke-1/`, preserving frozen build/source bytes. It reuses Direct execution2's import-smoke and inherited installation/provider correction. Original Cell/shared/admission (`accepted`, NAME, GPU_ENV), collector, approved source2 provider, installation/cleanup, private handoff and protocol parser closure resolved successfully:11 actual run imports/23 exact helper identities. Result SHA16fd6997f5e926ae4f63695166308dba047ffceb6e53531d3c2892b9c5b31685; checked freeze SHA3c7a0f45413f3eecd40af149f2e8753cccbaaf687364e353f36fdf35f01598a2. No Cell was constructed; no ADB/emulator/network/build/peer/cleanup operation ran. Unique own module names avoid generic admission/context shadowing. Root must still bind genuine latest guest/cleanup lineage and actual built APK/host artifacts; no guessed boot or controlled-waiter result was supplied. Android compilation/real Tor32769, required maximum/negative/race methods, complete original role/guest cleanup and fresh independent Astra/high review remain outstanding. Source3 actual JVM905 PASS426df7… is scoped JVM evidence, not proof of these Android behaviors. No SPEC amendment or product-flow activation.

#### First composed Tor runtime metadata plan — 2026-10-16

Root actual controlled-waiter85303 passed2 methods, result a292f7c4… on guest273c3a84-7a15-4424-8d6b-ac8b951ec0f8 with exact current installation absence and natural no-signal guest retirement. `.scratch/parallel-receive-tor-runtime-1/ANALYSIS.md` prepares only original-family metadata/dispatch for the first32769 Tor positive; canonical source/build19b and importsmoke1 stay frozen. Bind exact waiter schema/evidence now; bind actual Tor inspected APK/host outputs only when their genuine PASS receipts exist. Reuse original Cell/provider/live collector/role/package/wholeboot/shutdown/memory guards and finite actual original-source validation. Waiter scope remains controlled-waiter ONLY, not normal enrollment/worker retirement; its713 unattributed socket-throttle events retain existing classifier's completed-facts eligibility without a quiet/performance claim. Root actual Tor build59943 is live, so no output/artifact read or heavy operation runs here until its terminal receipt.

#### First actual composed Tor32769 runtime bound — 2026-10-16

Root actual build59943 passed original Tor diagnostic compile/assembly/lint,129 tasks1m50s, result09d8904ca7f9a9ecca6469f24b15d12e148cf4e50a74aa1ed099af1c34c5ba7e. Inspected current diagnostic D8914206d…/test24ad0ee4… and unchanged actual native63bb… are now bound, with no runtime claim. Existing controlled fixed32769 host9t8/receipt17237cce… is reused without compilation; its actual binary requires directory+nonce only and retains original140s internal deadline. Runtime-only adapter derives frozen Tor sender body with ONLY fourth public sizeargv removal, preserves exact first method, and corrects final Direct→Tor output label. Source/build/import frozen packets are unchanged.

`.scratch/parallel-receive-tor-runtime-1/` is frozen atd51c9d41037b2fd63afdcd456b8e4a3eff3f31c0403a3bdcc94de1882713c9c3. Actual full selected-dispatch import+input check passed0787edd4bf5bdccfe036f4ab2cfa0fbe91a52ada6c4920280b145883ae521836:11 run imports/23 exact original helper identities including uniquely named actual fixed-sender adapter, original shared/admission interface, provider, collector, installation/cleanup, role witness/shutdown, private handoff and original protocol event body. Python/shell syntax passed. No Cell/ADB/emulator/network/build/peer/cleanup was executed. Exact waiter2 actual lineage validator passed, preserving controlled-only and socket-throttling scopes. Two obsolete original-context native metadata pins alone now reference actual reviewed canonical484/build19b rows; all other original helper/history pins remain exact.

Materializer and subsequent selection preflight actually passed for `.scratch/parallel-receive-tor-validation-2/run-mk1rbb1s/runtime-selection.json` SHA6f6a6c3146ee4503a575267435a1ab4076f169ce45ff264dfa7bf82d95193a55. Concrete root command is recorded in runtime1/materialized.json. Original8192MiB floor/7GiB-high8GiB-max/512MiBswap/common lock retained. No runtime launch occurred here. First real nativeTor32769 and original physical receipt/independent senderACK/retirement/postLOCAL loss/wholeboot/roles/package/guest cleanup remain actual runtime gates, followed by ordinary484 restoration, required negatives/held/preLOCAL/MAX16MiB and independent Astra/high review. No scanner/publication/UI/quota/spec capability was added.

#### Remaining exact Tor8 methods preparation plan — 2026-10-16

Root actual first Tor39401 passed exact32769 method7a497b335d1f9f744098d531a350564645ba981e258117b1feb13b8d99e33095, original captured storage/transfer roles retired, same pending physical receipt preserved after actual retired+drained LOCAL/Tor loss, natural guest0e349470-fc83-4000-a1e3-78032816e846 and current installation absence. This scopes one composed file-v1 positive, not remaining faults/MAX or feature admission. `.scratch/parallel-receive-tor-runtime-2/ANALYSIS.md` plans exact remaining8 (six CURRENT control, preLOCALloss,16MiB) reusing SAME inspected build/APKs with a fresh install/cell per method and unchanged guards. Control runs omit sender phase rather than inventACK; file runs use actual frozen size-param host compile root now owns. Actual last Tor PASS/role/package/guest cleanup binds each next predecessor; failed gates stop. No APK/source rebuild/restore between methods, and ordinary484 restoration/exclusion once after terminal batch. No source/SPEC/framework changes or heavy work here.

Remaining Tor runtime2 passed actual all8 branch import/input preflight e9a96d6b… and materialized CURRENT-false run-2k72e0kt selectionb495a956… over unchanged build09d8 and actual prior Tor7a49/cleanup. Runtime2 freezea1baba4d… preserves source/build/runtime1 bytes and originalguards; six controls omit only senderphase, file2 use actual host7cf72826. Retained-backing control creates no ReceiveOperation, so its runtime metadata explicitly makes no native-operation retirement assertion. Root launched exact CURRENT-false77632; no outcome yet.

Ordinary restore causal plan `.scratch/parallel-receive-tor-restoration-1/ANALYSIS.md` reuses actual validated canonical484 recipe/inspector/context28249 (current snapshot verified equal), allowing adopted ordinary facade and adding precise Tor-only exclusions. Native task remains enabled/original ProjectDependency; UP-TO-DATE is legitimate restoration reuse only with unchanged actual27raw/Java14/native4 consumption proof. Original bounded6task clean/ordinary883/3APK/lint recipe and memory/lock guards remain. Prepare metadata only while runtime live; root restores once after final method/cleanup or a stopped failure, preserving its single separately retained reviewpair.

Ordinary484 restore metadata checkpoint: exact current source snapshot still matches authenticated canonical context28249, so new context31b__ju8/eb860b1e… changes only output+restoration provenance. `.scratch/parallel-receive-tor-restoration-1/` freeze663e5627d66400fe2de59c71733a1428fc5f2094abe74457ba43d233efcfdacd; Python/shell/projected inspector checks passed, actual original task graph and explicit nativeUPTODATE variant accept while4 disabled/cache/extra-skip refusal controls reject. Root command in materialized.json retains canonical6task clean+ordinary883+3APK+lint/resource/lock guards, full strict source/native/DEX/manifest checks, original ordinary facade positive presence and additional Tor-only exclusions. No restoration, Gradle/APK forensic or runtime operation ran here; invoke once after final matrix/cleanup or stopped failure. Root currentCURRENTfalse77632 remains active at this checkpoint; no method result is guessed.

#### CURRENT-false source-proven diagnostic contradiction and correction plan — 2026-10-16

Actual CURRENT-false77632 failed cf5c8d2e… before role-capture marker; there is no authenticated role-retirement/current-pair-absence proof. Its exact owned installed pair remains retained; latest boot3bd1e513… naturally retired, not filesystem-clean proof. Root confirmed saved identity/paths8914+24ad UID10216/10219; next cell must authenticate and normally clean only that exact disposable pair, preserving failed lineage rather than using the prior PASS chain.

Source proves frozen driver's positive outcome assertion contradicts expected original route-fence cancellation: Remote false→original Coordinator::fence→same captured native ReceiveOperation.Cancel→lease.cancelled before Gate return; run's deferred Outcome requires live/enter and therefore suppresses application event after cancellation. Generic fixed sentinel does not prove which other predicates passed. `.scratch/parallel-receive-tor-validation-3/ANALYSIS.md` stages only driver/support/device-test correction: require suppressed0 outcome, preserve every actual retirement/offers0/fenced/noinflight/receipt-refusal/callback/quota check, assert returned0, and expose bounded fixed predicate stages as failures. No production/native/source3/API/host changes; no unchanged retry or sentinel-to-pass. Root owns corrected build/runtime and exact failed-pair cleanup after its current sender portable job; if another source/runtime failure appears, inspect without relaxing.

Diagnostic3 now frozen source-map17cb5347…/freeze0e833b32… with exact3 Java leaf changes and unchanged7main+5diagnostic bodies. Source-causal/preimage/diff/method/stage checks passed; same original producer selection materialized build-js_lm81m/context5ffb2e45…. Root independently verified sourcecause and full delta, then launched corrected build26511 after senderportable118+118 passed. No corrected build/runtime pass guessed here.

`.scratch/parallel-receive-tor-runtime-3/ANALYSIS.md` binds actual FAILEDcf5c/3bd guest/retained exactpair before corrected runtime. It reuses original installation_phase (allow_already_absent=False), authenticating both exact saved UID/path/SHA and complete UID/suffix process absence before normal two-member removal/rechecks. No missingrole/currentabsence fact is promoted; on uncertain cleanup original ownership remains. Only then ordinary fresh-install/test/capture/role/currentpair/naturalguest flow. Actual new APK bindings await root terminal inspection; frozen runtime2/source3/native/host and old successful/failed receipts remain preserved.

Root corrected diagnostic26511 actually passed compile/assembly/lint inspection7ea4b01e… with current D8976ab92…/testd645b257…, unchanged native63bb and all resource events0. No production Java/native/API changes; exact3-leaf fixture diff remains selected. Actual new inputs were late-bound only after this receipt.

Runtime3 froze atd3a342e4b1ea37663f4a16235a311c2a149416ab8ef84936a8477484d46c4121. Actual all8 projected import/newAPK/native/host/failed-lineage preflight passed29780fca55a353b5deef1bd1284f6b95b20dc34e9c538fb2b2b34d031d44d73e, plus pure cleanup-order projections; no Cell/ADB/emulator/network/build/peer/cleanup executed. Reuses runtime2/firstvalidator bodies with exact2 APK literal substitutions and explicit actual build fields; sole added predecessor is exact failedcf5c with no role/absence promotion. Original installation_phase, allow_already_absent=False, will authenticate both old saved path/UID/SHA and complete UID/suffix process absence before normal two-member uninstall/rechecks. Only an actual cleanup receipt allows original fresh install; it is separately recorded as installation-only, never old role retirement.

Corrected CURRENTfalse selection run-isbba7vq SHA171d01a0999540f65c517089724911348147db2af0ff761bd1013e7bd7413c2f was actually materialized/verified. Concrete original-guard root command is in runtime3/materialized-next.json. Corrected negative outcome remains unrun here; do not infer PASS, oldpair cleanup or missing role observations. Remaining7/MAX, ordinary restoration/exclusion and independent review remain required after actual corrected negative.

#### Stage103 native observation-bound diagnosis and whole8 fixture check — 2026-10-16

Actual runtime16992 failed646f5d10… at fixed stage103. Source proves diagnostic awaitRetired15000 exceeds original native maximum10000 (ReceiveOperation delegates SendOperation observation_bounds); no native lifecycle failure is inferred. Correct to10000, retaining actual return/Retired checks. Outcome0 fix remains necessary but was not the first actual predicate. A brief whole8 source/API/Binder correction check also found mode3 Parcel.writeException(RemoteException) unsupported by primary Android36 Parcel getExceptionCode; use supported IllegalStateException for an actual serialized reply, leaving mode2 thrown RemoteException distinct. `.scratch/parallel-receive-tor-validation-4/ANALYSIS.md` scopes exact2 diagnostic leaf edits, all production/native/API/tests/other13 bodies unchanged, original resource and lifecycle gates preserved.

Latest failed boot0cb8d9f6… naturally retired13109ad4…; previous failedpair8914/24ad cleanup actually returned6f1d6558… but current8976/d645 pair remains UID10220/10221/recorded exact paths, without role capture/currentabsence. Finite6GiB profile high86/peak5906964480B/socket1696 makes this runtime RESOURCE INELIGIBLE; no waiver or passed-test claim. Prepare only failed-lineage/currentpair cleanup metadata, original8GiB guard where floor holds, corrected source/producer; root owns next build/runtime after its private sender API-generation job.

Pre-build whole8 correction check refinement: root required tracing mode2 through the SAME API36 Binder catch→default onUnhandledException→Parcel.writeException path. It also attempts unsupported RemoteException serialization; implementer missed that shared consequence initially. Diagnostic4 is frozen/unbuilt, not a validation pass. Finite diagnostic5 now preserves distinct supported paths: mode2 throws IllegalStateException for automatic Binder serialization; mode3 explicitly writes IllegalStateException then returns true. Neither is RemoteException transport-error coverage. Driver10000 observation correction remains. `.scratch/parallel-receive-tor-validation-5/ANALYSIS.md` reassesses complete native/public/Binder/phase/reply boundary inventory and scopes exactly2 diagnostic leaf changes against actual7ea4 baseline, all original lifecycle/resource/ownership checks intact. Root private sender link19214 is live; subagent prepares only sources/metadata.

Final pre-build diagnostic5 source mapc360751c…/whole8check808a9fb3…/sourcefreeze41126c15… references exact13 unchanged Java bodies plus2 corrected diagnostics. Original materializer rejected its deliberate frozen4Driver supplier path before creating output; preserved sourcefreeze/refusal, finite materializer2 checks exactly that known supplier or own5Support, no broad path predicate/copies. Actual strict contexta23894ca… over current7ea4 baseline passed, and root launched same original producer15662. No build pass guessed.

Latest16992 failed/ineligible metadata validator actually passed, failed-predecessor52a12791…: exact646f/stage103/test0/missing role/currentabsence/currentUID10220/10221/path/hash/ownershiptrue/natural13109/boot0cb8 plus recomputed FALSE resource classifier/high86/socket1696/peak5906964480. No resource waiver. `.scratch/parallel-receive-tor-runtime-4/ANALYSIS.md` prepares the same exact runtime3 case on original outer+inner8GiB guards, with new actual build fields only after terminal. Current retainedpair auth/normalcleanup uses unchanged original helper; former8914 cleanup6f1d stays separate installation-only history. Root owns first corrected CURRENTfalse launch and all future resource/device/review gates.

Diagnostic5 actual build15662 passed6c53ad0204e69e321c5112efd0c71e2e2cfc39b246ffdcc2d3485de3bc7953bf over contexta23894ca…, exact D3cc27cb1…/test082d853b… and unchanged ordinary native484, all buildresource0. Runtime4 actual newAPK/source/native/host/failed-lineage/import preflight passed66ceb12bdd4daeb41bfdac1863b1675235ac963b911a51f9e7bfd8f3748c5e74; freeze6c6c419371abf99403840a3ab601d5f68d4357424825139e8cd444a97d7972af. Both outer8192MiB predicates and inner8192*1024 predicate independently checked in all8 projections; high7G/max8G/swap512 remain original, parent finite6G profile only historical failed input. No Cell/ADB/cleanup/emulator/network/build executed here.

First corrected CURRENTfalse runtime run-z4v5_2ik selection71c39051aae4d0fd5d34e1746df5cee1de24cd521609fa27bc1a8750ac4c3260 was actually materialized/verified and delivered to root. It binds exact latest failed646f/resource-ineligible high86/currentUID10220/10221 retained pair and requires original helper authentication+normalcleanup before new corrected installation. No old role/currentabsence/resource/test fact is promoted. Actual firstnegative outcome, remaining7/MAX, ordinary restoration/exclusion and independent review remain pending; stage failures stop for inspection.

#### Exact retained diagnostic5 late-binding preparation — 2026-10-16

Repeated original8G innerfloor refusals created no new guest/Cell/installation; runtime4 selection71c… remains unused and latest actual guest still16992 until root's separate I2P work runs. Root retained exact corrected6c53 sourcebuilt inspected pair ONCE under build-tubowcm3/review-apks, receipt2f9bbce531b9d5a49538b9b6039501c9c3b69bad4e04916b94996c9dc1511495,3cc27/082d8,total123928263B/runtime_verifiedfalse. No subagent copies. `.scratch/parallel-receive-tor-retained-runtime-1/ANALYSIS.md` plans finite same-family runtime4 metadata path binding so ordinary restoration during unrelated I2P validation need not rebuild unchanged Tor APKs. Exact retained paths/bytes/package map replaces in-place path checks only; actual source/native/DEX/manifest/compiler/build proofs and current ordinary484/native facts remain. Historical mutable APK/lint descriptors are not asserted to describe new ordinary outputs. No new launcher/profile/runtime/controller/native substitution. Final latest-guest/ordinary bindings await root's actual next I2P receipts; old16992 Torpair ownership stays a separate exact cleanup domain, without fabricated role/resource/test facts.


#### Actual one-way receiver reply-wrapper correction plan — 2026-10-16

Actual combined heldCURRENT bqksu8g4 failed at the production invalidation fence assertion; this remains FAILED, not a runtime pass. Android36 framework Binder.execTransact unconditionally constructs a receiver-side reply Parcel, including one-way transactions. The callback policy still required the Java receiver reply object to be null, so it rejected real revocations before capability/generation parsing. The transfer-process diagnostic wrapper forwards that same framework object to the original local callback. Prior six malformed attempts cannot establish discriminating authentication refusal because blanket reply-object refusal also rejects them.

Use the kernel one-way flag, original callback node, same kernel UID, exact owner capability/native and Tor generations, bounded descriptor-free payload and full exhaustion as the authority boundary. Receiver-side reply object presence is observational only and grants no reply write or synchronous authority. Keeping the null requirement cannot work with this framework entry. Switching to synchronous IPC would block revocation and is rejected. No source/native generation, cap, transport, quota, readiness, UI/scanner/publication or SPEC change is selected.

Ordered focused change: stage the callback policy so incoming nonnull reply wrappers are permitted without writing to them; retain all other guards. Adjust the existing policy regression to admit both wrapper-presence values only with valid one-way framing and continue refusing synchronous/unknown flags, descriptors, bad code and bounds. Extend only the existing excluded callback probe to record every received PID/UID/flags, reply presence/size, payload size and original acceptance, including rejection; fetch the production seventh delivery before the route-fence assertion and include those fixed observations in assertion messages. Recheck the full changed callback/test/wrapper path, then run actual javac25/JUnit policy checks. Root owns one appropriate existing-family JVM/assembly/lint build and actual corrected heldCURRENT plus remaining original runtime gates, preserving all failed predecessors and exact pair ownership. No second pre-review or new executor is selected.


#### Maximum16MiB diagnostic discrimination plan — 2026-10-16

Actual corrected c92b7 heldCURRENT, retained-backing/generation and preLOCAL32769 methods passed their original runtime/cleanup gates; the maximum16MiB method then failed at aggregate boundary12. That boundary combines outcome, progress, thread and retirement observations and retains none on failure. Existing host evidence contains no ACK/result and no detailed failure output. There is no established production cause. The50,855,936-byte payload profile plus initial control fits the unchanged64MiB quota; collect already coalesces into fixed32KiB chunks. Raising caps, weakening16MiB acceptance or retrying unchanged would not diagnose this failure.

Selected finite diagnostic change is restricted to the existing protocol fixture, transfer driver and device test. Preserve original short-circuit/deadline/retirement ordering; on failure report fixed bounded ended/outcome/progress/thread/retirement values and passive pre-cancellation Java adapter/storage/route/metadata scalars. No new IPC, blocking lock, original-error text, secret code or URL is exposed. Reflection failure yields an explicit unknown scalar and never replaces the original stage12 failure. Driver/test validate the finite failure-array schema and display its fixed observations.

Validation reuses exact c92b7 production/JVM/native source bytes and actual915/71 result as scoped prior evidence; these unchanged tests/native sources will not be regenerated. Root owns existing-family diagnostic Debug/test assembly+lint with exact source/FileTree/DEX/manifest/native checks and an honest no-JVM-tests-in-this-job result, then one discriminating16MiB run bound to latest actual failed621 guest/pair. Old three method identities remain their original recorded scope. No product/native/SPEC behavior changes, cap raises or publication admission are selected.


#### Directional original relay-wire correction plan — 2026-10-16

The bounded maximum discriminator reported ended1/ReceiveFailed2/progress32768, accepted16MiB storage and an allowed unfenced Tor route. Source reachability confirms Client.dialWith wraps every platform relay in the old sender-only privateRelayWire. Its66,604-byte incoming cap admits only handshake+ACK, so actual Receive hits that cap after four16,368-byte plaintext records, before enough authenticated bytes exist for a second32KiB sink write. Small32769-byte transfers fit. The storage64MiB quota and Java metadata are not this limit. The legacy outbound allowance also assumed257 records, while pinned SendFile uses16,368 plaintext bytes per record and needs1,026 records at16MiB.

Selected fix captures direction only from the original platformWorkspaceClaim and its consumed send/receive factory identity before any dial. No caller boolean, public API, generic owner/session, alternate route or fresh claim grants direction. Keep the sender's incoming control bound and receiver's outgoing control bound small. Sender payload wire allowance derives from its original declared length and the pinned standard record size. Receiver payload wire allowance remains finite under the16MiB payload ceiling and the maximum possible authenticated record count permitted by the existing2MiB cumulative working owner and per-collect-read256-byte debit; other handshake debits can only reduce that count. Standard1,026-record16MiB transfers must fit; adversarial tiny-record streams may still be refused earlier by unchanged working/read admission. This is not a guarantee of arbitrary fragmentation or maxSend success through its separate Source metadata limits.

Alternatives rejected: a symmetric large allowance would relax the wrong direction; simply swapping legacy constants would retain the wrong257-record assumption; increasing payload/common quota or cumulative working caps would weaken the approved contract; a new public direction setter would sever original claim ownership. Risks are incorrect record-overhead arithmetic, admitting an unconsumed/wrong claim, fallback after uncertain admission and changing lifecycle/deadline semantics.

Ordered change: stage only existing native relay/dial/working leaves with strict original-claim direction admission and no reset/refund/retry; stage meaningful focused Go regressions. Prove the old66,604 cap reproduces the first32KiB truncation, then admit complete standard-framed16MiB with exact direction caps, reject overflow/wrong/unconsumed/changed claims before dial, preserve cancellation/deadlines/no fallback and original single relay attempt. Run focused actual Go tests first, then the complete existing portable ordinary/race suites plus new cases using pinned offline tooling. Root owns any four-ABI native build and final affected JVM/Android gates only after focused causal regression. No native build, source adoption, SPEC change or release is authorized by a test proposal alone.

Directional correction focused implementation/portable validation —2026-10-16:

- Staged four Go leaves plus existing source-origin/inventory metadata in `.scratch/parallel-relay-direction-1`; canonical source and SPEC remain untouched. Original consumed workspace direction determines captured wire ceilings before raw dial. Both source directions retain the original one-attempt latch; no public API/direction grant, payload/working/quota increase, deadline extension or fallback was introduced.
- Actual focused seven-method offline Go1.26.9 run passed: `.scratch/parallel-relay-direction-1/run-2bk1haa0/result.json`, SHA `ca84ec588eec58f2b14dc5b00a5833f7369af979092111f61fc40c20cfb289ce`. Authenticated synthetic standard1,026-record framing reproduces the old66,604-byte ingress failure after exactly32,768 completed plaintext bytes and then verifies all16MiB/digest through the corrected original Receive owner. This is an in-memory wire/coalescing regression, not Android/circuit/whole-protocol evidence.
- Actual preserved118+new5 portable methods passed in both ordinary and race modes: `.scratch/parallel-relay-direction-1/run-qfqnqhm4/result.json`, SHA `eaad9a119ec68d48aef0a181a18b2d25cd132a106c2a4b1726464c5260bc47fe`. All eight inventories matched exactly; no fail/skip, all memory/PID/socket events zero, peak977,272,832B. Both runs used the existing2GiB/CPU2/offline/shared-lock host family, and their temporary Go caches/empty helper directories were removed by its original cleanup.
- Brief implementer correction check: the consumed owner is inspected under its existing lock, released before currentness callbacks/raw I/O; immutable limits are captured per wire; rejection cannot reset the consumed relay attempt. The pinned actual SendFile source hash/16,368-byte record size is asserted.4735 remains only an upper record envelope under the unchanged cumulative256-byte collect-Read debit; other protocol work can refuse earlier. The two preserved positive tests now establish the required original consumed factory claim without changing their original boundary/one-attempt expectations. Maximum app Send remains unverified.
- Source freeze `ef0c356dbf0d52c0727dd5272d3d9d92537e254c564ef76bcf43b5b3b9c19b8a`; finite existing native-generation successor `.scratch/parallel-relay-native-generation-1` freeze `1edcf179e025d122ad1d538f33c9bc7d4a76ef289977d4368a3bf3442084a96c` is prepared but unrun. Its resolved inventory stays486, with7 production Go overlays and unchanged raw27/Java14 expectations. Actual generation/fourABI linking/Android assembly, a discriminating real16MiB Receive and final affected runtime composition/review remain pending. Earlier actual source5 three runtime passes retain their exact old-source scope.
