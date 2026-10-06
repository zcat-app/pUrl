---
id: P-029
title: Make the request debugger target, release and cancel paused requests deterministically
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor"]
design_refs: ["../../design/browsing.md", "../../design/navigation-lifecycle.md"]
---

# P-029: Make the request debugger target, release and cancel paused requests deterministically

Current checkpoint (2026-10-06): required debug validation passed and fresh Astra re-review
returned APPROVE. The final Results and review sections supersede older run/status records.

## Problem and evidence

The viewer's request debugger (Advanced → debug switch, STEP/DROP/RUN/Reload) paused intercepted
requests in `WebActivity.runOrDebug` (base `023fc72`):

- Every paused request waited on one shared `lock`; STEP/DROP/RUN called `lock.notify()`, which
  wakes an arbitrary waiter, so with concurrent requests the button acted on an unpredictable one.
- DROP set a global `shouldDrop` flag; any request that checked it could be dropped.
- `lock.wait(30_000)` returned after 30 s and the request continued: a paused request was sent
  without the user's decision.

Topic 10 of the implementation plan; the design notes call for request identities, a selected
request, RUN releasing all pending requests, reload cancelling stale work, and an explicit timeout
decision.

## User decisions (2026-10-05)

- A paused request is never sent or dropped by elapsed time. After 60 s paused, a popup names the
  waiting request and offers Keep waiting (asks again after another 60 s), Drop (that request) and
  Run (releases all and turns pausing off). Leaving, reloading or closing the viewer still cancels
  paused requests; turning debugging off releases them.
- Oldest-first queue: STEP/DROP act on the oldest paused request; the panel shows "N paused".

## Approach and boundaries

- `RequestDebugger` (new, JVM-testable) keeps one queue of paused checkpoints ordered by each
  request's first pause (the request is identified by its `ViewerRequestScope.Handle`); a request
  regains its place in that order at each later checkpoint. Each pause has its own decision; a
  waiter ends only on a decision or when its work stops being current (`wake()` from every existing
  invalidation path through `wakeRequestWaiters`). No timed wait remains; waiting happens on
  request threads, never the UI thread.
- `WebActivity` uses it in `runOrDebug(work, label, sent)`; STEP/DROP/RUN are enabled exactly while a
  request is paused; a dedicated line shows "N paused · next: <method> <address>"; a prompt bound to
  one specific pause appears after 60 s (`debugPromptDelayMs`, a test seam) and never outlives the
  viewer visit (dismissed on pause/destroy; a prompt for an ended pause cannot drop another).
- Preserved: Tor gating, P-028 route/script containment, capture/native-form paths, redirect
  handoffs, request-scope cancellation, no replay. Debug console messages stay English as before;
  new user-facing text is localized (en, cs, es, ru).
- Accepted tradeoff: held requests occupy WebView's interception threads, so other page loads may
  stall while debugging.
- Outside this ticket: a request list UI, persisting debugger state across recreation, per-request
  response inspection redesign.

## Approach reassessment — 2026-10-06 (analysis only)

The user requested reassessment using the new workflow, then domain understanding before
selecting further implementation. This section describes source inspection and existing evidence;
it is not a new test result or an approval. Application sources remain at `f07a9fd6…`.

### Review count and accumulated findings

The ticket records **seven review passes**, not seven independent Astra rejections:

| Pass | Review | Recorded outcome |
| --- | --- | --- |
| 1 | Initial Claude pre-review | Prompt identity/scheduling and persistent paused indicator corrections |
| 2 | Second Claude pre-review | No code should-fix; wording/test-name corrections |
| 3 | Independent Astra review | REWORK: unreachable Reload and incorrect not-sent claim |
| 4 | Focused pre-review recorded at handoff | Archive Reload no-op and page-start disabling Reload |
| 5 | First resumed Claude pre-review | Hidden restored debug state; stale handoff; optional counter/test notes |
| 6 | Second resumed Claude pre-review | Main-page DROP feedback erased; stale result descriptions |
| 7 | Third resumed Claude pre-review | No code should-fix; evidence packaging correction |

Pass 4 has findings recorded in the ticket/handoff, without a run ID here. The failed Astra
model-start attempt, implementation checks and test invocations are not additional review rounds.
The recurring findings justify reassessment regardless of formal reviewer verdict terminology.
No further pre-review agent will run.

### Established causes and the missing domain model

At base `023fc72`, `WebActivity.tryLock/tryUnlock/runOrDebug` used one global DROP flag,
an arbitrary `notify()` waiter and a timed `wait(30_000)` without a per-request decision.
Changing only `notify` to `notifyAll`, or removing only the timeout, cannot implement the
agreed targeted STEP/DROP and RUN semantics. Per-request decisions address an established cause.

The initial analysis was nevertheless too narrow: it treated the queue as the whole feature.
The repeated findings concern the relationship between debugger state, request phase, viewer
lifecycle and navigation. In particular, cancellation is a user action even when navigation
cannot proceed; page-loading callbacks do not own debugger availability; a paused response is
already sent; a new Activity does not inherit the old queue merely because a switch restores.
Console feedback also has a different lifetime from the error-page load it describes.

The existing ownership boundaries, traced in current source, are:

| Owner | Responsibility and boundary |
| --- | --- |
| `ViewerRequestScope` | Handle validity, epoch replacement, call cancellation and response disposal. Resume admits new work without replay. Cleanup runs outside its lock. |
| `RequestDebugger` | Per-checkpoint decisions and first-pause ordering, keyed by the existing handle. It neither sends requests nor owns response cleanup. Invalidation is observed through handle validity. |
| `WebActivity` interception | Two adapter checkpoints before execute and two after; two native-form checkpoints before browser forwarding. It rechecks scope/transport after pauses and retains existing cleanup paths. |
| `WebActivity` UI/lifecycle | Controls, named prompt, phase-accurate feedback, cancellation before optional reload, and explicit lifecycle retirement. Queue state, rather than request counters or page completion, determines paused controls. |
| Capture/redirect/route components | Existing body identity, retained-response handoffs, script consent and route leases. Retirement must remain consistent with workload replacement; debugger actions must not bypass these controls. |

Source anchors: `WebActivity.java` Reload at 391, lifecycle at 472/521, interception at 687,
load admission at 573/1379, debugger bridge/UI at 1514, and navigation retirement at 1666;
`ViewerRequestScope.java` admission/invalidation at 52–106; `RequestDebugger.java` queue/decisions.
Line numbers refer to this uncommitted snapshot, not a stable API.

The current callback reaches debugger waits after capture matching and navigation admission
have returned. The inspected inspector 1.1.4 callback does not hold an outer matcher monitor
around the application callback. Debugger validity reads acquire the scope lock; inspected
scope invalidation releases that lock before the caller wakes debugger waiters. These facts
do not establish a runtime deadlock-free guarantee, but provide no evidence for replacing
capture processing or network cleanup to solve a debugger symptom.

### What could break, and what the evidence actually covers

| Risk | Required observation / existing evidence |
| --- | --- |
| Wrong request continues or drops | JVM identity/order/stale-target cases; device concurrent frame counts. Panel selects oldest at the decision; modal Drop selects its named pause. |
| A timer or RUN leaves hidden pauses | JVM untimed wait/RUN/debug-off cases; device prompt decisions and recreation. The production prompt delay remains 60 seconds. |
| Reload only works when a new page can load | Device ordinary reload and archive-link cancellation; late page-start callback seam; archive capture-token retirement seam. Cancellation must precede early returns. |
| DROP promises to undo a send or loses its feedback | Sent-phase JVM assertion; response prompt and main-page pre/post-send feedback checks. Labels/timestamps distinguish retained confirmations from current-page status. |
| Lifecycle blocks UI, replays work or leaks owned resources | Existing scope/lifecycle tests and debugger pause/close case. The 307-second execution remains unresolved despite its passing assertions. |
| Debugging weakens body, route or redirect controls | Preserve matcher/scope/transport guards and run existing full-suite regressions on the final source. Current debugger fixture counts an in-process interceptor, not real network traffic or native Tor. |

The device helper's guarded `performClick` checks enabled/shown/layout/viewport and the debugger
modal; only the archive link uses pointer injection. These are not comprehensive physical-input
or accessibility checks. The page-start and capture probes are explicitly controlled seams.
Older-owner requeue during an open modal is not reproduced on device. Current-source full-suite
validation is missing; earlier full passes cannot fill that gap.

### Failure-path exploration — 2026-10-06 (source analysis, no new runtime result)

Model these state dimensions separately: Activity foreground/paused/destroyed; debugging
off/on; no pause/pre-send pause/post-send pause; ordinary/archive/retained-response navigation;
route and script consent; and current/dismissed dialog. They are not all independent or
reachable combinations. Tests should exercise transitions between owners, not every Cartesian
combination or just the happy path of each button.

| Transition | Failure to prevent | Current mechanism / limit |
| --- | --- | --- |
| Enable debugging while a request is in flight | Treating the next response checkpoint as an unsent request | Each checkpoint supplies its phase; enabling does not replay or rewind a request. |
| STEP then another checkpoint | Another request consumes the decision, or the old request loses its place | Decision belongs to a Pause; order belongs to its handle. The temporarily absent request is not a selectable pause. |
| DROP before/after execute | Sending the dropped request, claiming server undo, or leaking the response | `runOrDebug` throws only after deciding its own pause; the existing request `finally` calls `work.finish()` on unsuccessful delivery. |
| RUN/debug off racing retirement | A CONTINUE decision revives invalid work | `await` and its caller recheck validity. Invalidation before continuation wins; it cannot undo a request already dispatched. |
| Reload with an archive or blocked load | Tying cancellation to whether navigation succeeds | Reload retires captures/work and wakes first; `loadPageExplicitly` may then return without loading. |
| Late page start/finish | Page callbacks disable debugger actions despite another paused request | Debug controls derive from pending pauses. These callbacks are not trustworthy request identities. |
| Pause/resume or destruction | UI waits for a blocked request, or resume revives it | Scope invalidation/wake precedes `webView.onPause()`/destruction. Resume opens admission without replay; provider/instrumentation latency still needs diagnosis. |
| Recreation | Restored switch enables an invisible debugger with no old queue | View-state saving is disabled for the switch; the new debugger is off and navigation remains explicit. |
| Prompt/Keep waiting/Back | Time acts as authorization, or the wrong pause is dropped | Timer only asks; snooze and modal Drop carry the pause identity. Queued dialog actions require the additional investigation below. |
| Tor generation/route loss during pause | Continuing through direct transport after release | Tor invalidation retires scope; transport is rechecked after checkpoints. Native forwarding also checks consent/route before returning control to the browser. |
| Redirect while debugging | An unrelated deadline drops a debugger pause, or final bytes are fetched twice | Handoff ticket creation follows the final response checkpoint; retained delivery uses the same handle, with no new debugger checkpoint/fetch. |
| Cancellation after browser/native forwarding | Promising to retract traffic outside app ownership | The debugger's native-form checkpoints are before forwarding. Do not extend pre-send guarantees to work already handed to the browser. |

Lock/callback implications: debugger waits release the debugger monitor; they occur outside
navigation admission and matcher synchronization. Queue listeners run outside the debugger
monitor. Scope cleanup and registry disposal run outside their respective locks. Do not fix a
race by holding any of these locks over network I/O, WebView calls that wait, or UI dispatch.
The existing `ViewerRequestScopeTest` exercises late registration, late response arrival,
single disposal, off-caller cleanup and blocked-body isolation; these controls must survive.

**Newly identified risks and evidence gaps (not automatically new defects):**

- **Queued dialog actions:** `showDebugPrompt` callbacks (WebActivity 1607–1618) ignore the
  source dialog and clear the current dialog reference unconditionally. `debugger.drop(pause)`
  protects request selection, but that does not protect a replacement dialog's UI state.
  Compare the explicit source check in `resolveTorJavaScript` (1484). A callback delivered
  after retirement might clear later prompt ownership or change debug mode. The missing
  guard is a source fact; a reachable harmful event ordering has not been reproduced. Check
  actual queued button dispatch plus lifecycle/navigation retirement before selecting a fix;
  do not manufacture evidence by clicking controls behind an open modal.
- **Decision versus invalidation:** queue tests currently use a BooleanSupplier independently
  of scope tests. A combined, latch-controlled check should establish cancellation between
  a STEP/RUN decision and waiter continuation, and ensure later work remains independent.
  The current validity checks counter the suspected failure; no lost wakeup was established.
- **Response disposal:** debugger device checks establish phase wording, pause completion
  and send counts. They do not directly observe response-body close/thread. Existing scope
  tests and `ViewerRequestLifecycleTest` cover disposal generally; a focused response-DROP
  observation can verify this particular integration without redesigning cleanup.
- **Identity versus labels:** production uses object identity; current queue examples use
  distinct labels. Two requests with the same method/URL are a useful regression against
  accidentally turning display text into targeting identity. This is a coverage gap, not an
  observed URL-matching defect.
- **Test reachability and liveness:** the helper checks its debugger modal, not all possible
  consent/console dialogs. New interaction tests must identify the actual topmost dialog.
  `onActivity` waits for UI idleness before running an assertion, so it cannot itself serve
  as a bounded UI responsiveness probe while intentionally holding browser work.

Boundaries on further work: deliberate Advanced collapse, the detailed request panel showing
the latest inspection rather than a selected-request history, physical-device/accessibility
coverage and broader archive policy do not become P-029 redesign requirements. Existing network
timeouts, server disconnects and browser resource limits also do not promise that an indefinitely
held response will remain usable. The debugger must not automatically authorize send/drop as a
workaround. No current source evidence ties these limitations to the 307-second delay.

### Options reassessed

1. **Patch the original shared flag/monitor:** reject; it still lacks the target identity and
   decision ownership needed by acceptance. A correct version would reintroduce those concepts.
2. **Retain the per-request queue and existing workload owner:** currently best supported.
   Reachability, sent phase, atomic selection and lifecycle/capture retirement corrections have
   specific causes and checks. No additional production correction is selected by this analysis.
3. **Merge debugger ownership into the request scope or replace blocking interception:** not
   currently justified. It expands changes into proven response/cancellation and transport paths
   without evidence that those paths cause the remaining symptom. Revisit only with evidence.
4. **Replace the UI integration wholesale:** potentially centralizes state but broadens the
   change. The findings require correct ownership/derived state, not a new UI architecture.

Keeping the queue is provisional on evidence, not on time already invested. Bounded DROP
confirmation retention solves an identified feedback-lifetime problem; it does not authorize
a persistent request history or broader console redesign. Existing corrections remain available
for comparison if investigation contradicts this approach.

### Unresolved cause and investigation before further implementation

The lifecycle test took 307.178 seconds. Existing logs show RESUMED at 00:02:54.168 and the next
PAUSED at 00:07:55.010; they do not identify which call stalled. Its `await` helper checks a
15-second deadline only after `ActivityScenario.onActivity` returns. Inspection of the installed
AndroidX test 1.7.0 bytecode confirms that call waits for UI idleness and then runs on the main
thread. Thus the helper deadline does not bound a stall inside that call. This is a diagnostic
gap, not proof that it caused the observed delay. No application/harness/host cause is established.

The next investigation should use the unchanged lifecycle method with the existing opt-in
`HangDumpListener` (90-second Java thread/main-queue dump), capturing Logcat during the guarded
run before emulator cleanup. Compare instrumentation, UI and request-thread stacks if the
delay recurs. Do not increase sleeps, change lock ownership or weaken assertions speculatively.
Use the official runner's existing class/listener helper and NVIDIA/Vulkan setup, one job at a
time, after sufficient memory headroom; the 8 GiB guard stays intact. No diagnostic run occurred
during this reassessment.

Only after that evidence should further implementation be selected: a proven application
ownership defect calls for a correction at its owning layer; a proven test synchronization
defect calls for a bounded test-harness correction; a host failure calls for host remediation.
If it does not reproduce, record the uncertainty rather than inventing a cause or entering an
unbounded retry loop. Finalize the concrete change list, affected components and regression
expectations from that result. The later validation sequence is affected focused checks, the
debugger class if changed, required full-suite/lint evidence, brief correction check, then Astra.
The initial reassessment did not restart implementation or validation. The subsequent
authorized continuation and its diagnostic status are recorded below.

### Ordered plan emerging from the analysis

1. **Resolve the evidence gap first.** Run only the existing lifecycle case with the existing
   dump listener and preserved Logcat when device investigation resumes. If it stalls, use
   stacks/main-queue state to distinguish instrumentation idle waiting, a blocked UI operation,
   request-lock dependency and host/provider failure. A normal rerun does not prove a cause;
   record it and avoid repeating unchanged runs without a new hypothesis.
2. **Use small discriminating checks for the integration risks.** Prioritize queued prompt
   retirement and decision/invalidation ordering; add identical-label coverage and one observed
   response-DROP disposal case using existing fixture patterns. Do not duplicate all scope,
   transport or body-capture suites. New checks must have explicit expected outcomes, bounded
   observation and real control availability; test orchestration must not rely on global UI
   idleness when that is the condition under investigation.
3. **Select corrections from results.** If prompt ownership fails, bind callbacks to the
   active dialog/visit using the existing Tor-dialog pattern. If only test idle synchronization
   fails, correct that helper without altering production waiting. If application ownership
   fails, change the owning transition and verify its adjacent paths. A queue/capture/transport
   rewrite has no evidence-based justification at present. List exact files and acceptance
   effects before making the selected correction; no speculative timeout increases.
4. **Validate the settled source once through the required gates.** Run affected focused checks,
   the debugger class for instrumentation changes, and the complete required JVM/device/lint
   evidence in sequence, followed by a brief correction check and fresh Astra review. Preserve
   source identities and XML counts/timestamps; do not use earlier full passes for new code.

This is the investigation and conditional implementation sequence, not a claim that all proposed
code changes are necessary or that a new implementation was started. The ownership model and
affected behaviors are understood well enough to choose focused questions; runtime evidence is
still needed to choose a correction for the delay and confirm the queued-callback risk.

### Official contracts and concrete next checks — 2026-10-06

The user authorized continuing the investigation and consulting official Android documentation.
The following contracts narrow the plan:

- [Instrumentation.waitForIdleSync](https://developer.android.com/reference/android/app/Instrumentation#waitForIdleSync())
  waits synchronously for application idleness. AndroidX
  [ActivityScenario source](https://github.com/android/android-test/blob/main/core/java/androidx/test/core/app/ActivityScenario.java)
  calls it before dispatching an `onActivity` action from the instrumentation thread; installed
  core 1.7.0 bytecode agrees. A deadline outside that call cannot bound the call itself.
- [ActivityScenario](https://developer.android.com/reference/androidx/test/core/app/ActivityScenario)
  actions use the current Activity; a test must not retain an Activity across recreation.
  Any proposed bounded observation helper must preserve this ownership constraint.
- [WebViewClient](https://developer.android.com/reference/android/webkit/WebViewClient)
  interception executes off the UI thread. Waiting there is compatible with the callback's
  threading contract, but does not establish that instrumentation's whole-app idle wait finishes.
- [AndroidX AlertController](https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/app/AlertController.java)
  queues a button listener and then dismissal. Installed appcompat 1.8.0 bytecode confirms this.
  This supports investigating delayed callbacks, not a conclusion that they overwrite a newer
  prompt. In this viewer, replacement prompts also use the main Handler; ordering and existing
  identity checks must be considered before claiming a reachable defect.

| Check / likely file | Distinguishing observation and scope |
| --- | --- |
| Existing lifecycle method, unchanged `RequestDebuggerDeviceTest`, opt-in `HangDumpListener` | If the delay recurs, retain the instrumentation/main/request stacks and main queue before emulator cleanup. Distinguish idle waiting from a blocked lifecycle operation or request lock. A quick pass leaves the previous cause unknown. |
| Decision followed by invalidation, `RequestDebuggerTest` | Hold the request at the existing queue-change listener before it resumes; issue STEP or RUN, retire its real scope handle, then release the listener. Expect DROP/cancellation and an independent subsequent handle. Use bounded latches, not scheduling sleeps or production-lock changes. |
| Identical display labels, `RequestDebuggerTest` | Two distinct owners share the same method/URL; STEP/DROP affects only the selected owner. This is an acceptance regression, not evidence of a current defect. |
| Response DROP, `RequestDebuggerDeviceTest` | Reuse the tracked-body pattern from `ViewerRequestLifecycleTest`; DROP a real response checkpoint and observe one body close off the UI thread, with no extra send. Avoid duplicating general response-lease tests. |
| Queued prompt retirement, existing device fixture | Use a visible dialog button and an actual retirement transition. Observe named-pause targeting and prompt ownership after dispatch. Direct invocation of a stale listener or clicks behind a modal are insufficient evidence. No production correction is selected unless a harmful reachable order is established. |

Production changes, if justified by these observations, belong in `WebActivity` for UI/lifecycle
ownership or its device-test helper for test synchronization. `RequestDebugger` changes require
evidence that its decision semantics fail. `ViewerRequestScope`, capture matching and transport
are preservation boundaries, not planned rewrite targets. The optional diagnostic tooling lives
under ignored `.scratch`; it does not change the shipped app or the specification.

The unchanged-source lifecycle diagnostic completed using the existing class/listener runner
helper, host GPU offload and Vulkan disabled. It waited for two available-memory readings of
at least 8,800 MiB; the runner independently enforced its 8,192 MiB minimum. Available memory
recovered from about 6.4 GiB to 9,510 MiB before launch; no guard was changed. Results:

- **1/1 passed**, zero failures/errors/skips, lifecycle method **7.166 seconds**. XML timestamp
  `2026-10-05T23:07:18`, mtime `2026-10-05T23:07:18.936178Z`, checked directly.
- Runner `.scratch/local-test-GDAxKMDC`, copied evidence and filtered Logcat under
  `.scratch/P-029-lifecycle-diagnostic-1/`. Source before/after remained `f07a9fd6…`.
- The 90-second watchdog was not reached. The earlier 307-second delay remains unexplained;
  this pass neither identifies a cause nor proves the idle-wait hypothesis. Do not repeat the
  unchanged probe automatically or select a production timeout/lock fix from this result.
- Peak scope memory 5,369,483,264 bytes (about 5.0 GiB), emulator peak RSS 3,149,540 KiB,
  minimum host available memory 6,175 MiB; high-watermark events 896, max/OOM events zero.
  Emulator cleanup and no attached devices were verified. This is a single-case result,
  not the still-missing current-source full-suite result.

The user challenged requiring browser closure to fit tests. The runner's 8 GiB admission floor
is not actual allocation: its high watermark is 5 GiB and hard cap 6 GiB, while the emulator
raises requested guest RAM from 2,048 to 2,560 MiB. Both this probe and the earlier debugger
class reached roughly 5 GiB total. Recommendation: investigate a smaller measured test profile
before revising admission limits; do not simply lower the guard or make closing the browser
the normal development workflow. No runner/resource-policy change was made during that probe.

### Authorized resource adjustment and continuation — 2026-10-06

The user then instructed "adjust and continue". The selected change reduces the workload,
not only the memory admission threshold: `scripts/test-local.sh` uses one Gradle worker,
1536 MiB build heap and 512 MiB connected-test heap (384 MiB metaspace each). The connected
phase was previously allowed the same 2 GiB heap as the build while also running the roughly
3 GiB emulator. Build remains before emulator launch; the guest, GPU and test selection are
unchanged. The whole job now has a 4 GiB high watermark, 5 GiB hard cap, unchanged 512 MiB swap
cap and a 6144 MiB minimum-available guard. This supersedes the user's earlier 8 GiB floor.

Risks are increased GC/longer tasks or insufficient heap, rather than altered app behavior.
Retain existing timeouts and failure reporting. Verify shell syntax/static checks and the
runner's fake-SDK refusal/cleanup tests, including actual applied caps and both heap arguments;
then measure a real smoke run before further device work. A successful small run is not proof
that all full/release/lab builds fit. Record full-suite resource evidence as P-029 proceeds.
Do not automatically increase limits or rerun after a failed attempt; stop for discussion.
`gradle.properties`, app sources and SPEC are outside this runner adjustment.

Shellcheck and all 12 fake-SDK runner checks passed. Real smoke `local-test-2hYJWdzh` passed
1/1, XML `2026-10-05T23:11:17`, mtime `23:11:17.850949Z`; peak scope memory 4,296,224,768
bytes (about 4.0 GiB, versus about 5.0 previously), host minimum 6,196 MiB, high events 2211,
max/OOM events zero. Connected Gradle took 31 seconds; emulator cleanup was verified.
The lower soft limit causes reclaim/throttling; the result is not a promise of zero memory
pressure or proof that larger profiles fit. Evidence is copied to `.scratch/P-029-compact-smoke-1/`.

Continuation added three JVM acceptance regressions (identical labels and real-scope retirement
after STEP/RUN before continuation). The existing response-side device case now observes the
held response source closing once off the UI thread after modal DROP, using the existing
tracked-body pattern. No further production debugger change was selected. JVM passed 171/171
(debugger 14/14), XML `2026-10-05T23:13:08`–`23:13:10`, written at `23:13:11Z`; lint remains
0 errors/267 warnings. Guarded debugger-class and full-suite evidence follows in Results.

## Acceptance

- [x] With concurrent paused requests, STEP and DROP act on the oldest paused request only; a
  request dropped before sending is never sent, and dropping after sending discards only its
  response (the prompt and feedback say so); STEP lets the selected request continue.
- [x] RUN (and debug off) releases every paused request and stops further pauses.
- [x] Reload (reachable in the UI while requests are paused), viewer pause and close cancel paused
  work; work paused before sending is never sent.
- [x] No paused request is sent or dropped by elapsed time; after the prompt delay the user is
  asked, Keep waiting re-asks later, Drop ends only the named request, Run releases all.
- [x] Existing regressions pass (full suite).

## Verification

- JVM: `RequestDebuggerTest` (queue order, targeted STEP/DROP, STEP keeping the request's place,
  RUN, debug off, invalidation, prompt-targeted drop, no time-based release).
- Device: `RequestDebuggerDeviceTest` on the production viewer with an in-process client and two
  concurrent frame requests (oldest-first DROP/STEP with sent counts, RUN, reload cancellation,
  prompt with a shortened delay).
- Full guarded suite; fresh-context Astra/high review after a brief implementer correction check and
  meaningful regression checks. The user removed the Claude pre-review step on 2026-10-05
  and confirmed on 2026-10-06 that no separate pre-review agent should run, regardless of model.

## Historical initial results

- `RequestDebuggerTest` 9/9 (JVM).
- `RequestDebuggerDeviceTest` 4/4 (API 36 guest, WebView 153.0.8010.36), 2026-10-05T19:10:36Z.
  Two earlier runs failed on test defects: cumulative path counts included the initial page load,
  and the prompt test expected an empty queue although the failure page's own request also pauses
  in debug mode (now checks the named request ended).

## Pre-review and rework

Adversarial pre-review (fresh-context Claude subagent, read-only): no blocking issue. Reworked:
- Should-fix: the prompt could be lost or name a request that was no longer the oldest after STEP
  re-queued an older request while another prompt was open. Now a prompt is shown only for the
  oldest live pause at the time it fires; a visible prompt keeps naming its own pause until that
  pause is answered or ends (Drop targets only that pause); afterwards the current oldest pause is
  scheduled. Keep waiting (or Back/outside tap) snoozes that pause by identity; a skipped prompt
  re-evaluates only while resumed with no prompt visible. The 60 s counts per checkpoint, so a
  stepped request's timer restarts; only the oldest pause is prompted, so a newer one waits behind
  it. Not exercised on device: an older request re-queued while another's prompt is open (needs a
  slow fixture between checkpoints); covered by code review and the scheduling rule above.
- Should-fix: "N paused" shared the status line and was never cleared. Now a dedicated
  `debug_paused` line, hidden when nothing is paused.
- Notes: invalidated pauses no longer count as live STEP/DROP targets (`Pause.live()`); the class
  comment no longer claims STEP strictly follows one request between checkpoints; RUN (panel or
  prompt) also turns the debug switch off; tests added for prompt text/target, prompt Run, the
  prompt following the current oldest pause, viewer pause/close cancellation and debug off.
- Process error during this work: a JVM test command ended with `gradlew --stop` while the guarded
  full suite was running, which stopped its Gradle daemon mid device phase (`p029-full-1.log`);
  not a test result. Gradle now runs strictly one at a time.

Results after rework: `RequestDebuggerTest` 10/10 (JVM); `RequestDebuggerDeviceTest` 8/8,
2026-10-05T19:20:33Z.

Second pre-review of the rework (fresh Claude subagent): nothing blocking, no code should-fix;
ticket wording and one overclaiming test name corrected at that review to
`promptForAnEndedPauseIsDismissedAndTheNextNamesTheOldest`. It was later replaced by the
reachable modal-flow test `promptDropEndsItsNamedPauseAndTheNextNamesTheOldest`.

Full suite: 163/163 (2026-10-05T19:36:58Z), 167 JVM tests. Lint then showed one new warning from
this change (`PluralsCandidate` for "N paused"); converted to plurals in all four locales. The
Spanish `many` quantity was briefly omitted and restored after lint's `MissingQuantity`; the final
source differs from the device-tested source only by that one Spanish plural item. Final source:
debug assembly, 167 JVM tests, lint 0 errors / 267 warnings (the P-028 baseline).

## Independent review 1 and rework

First independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot
copy (thread `01a10da1-6b79-7d92-9f6d-cccb431eb674`; a first attempt failed before starting with
"The 'gpt-6-astra' model is not supported when using Codex with a ChatGPT account", and the retry
ran), patch `760d0ea3…`, source `c188e07f…`. Verdict: **REWORK**.

1. Medium: Reload (which cancels paused work) was disabled while loads were held, so the
   acceptance was not reachable in the UI; the test bypassed it with `callOnClick()`.
2. Medium: the prompt and DROP feedback said the request "is not sent until you decide" although
   the two checkpoints after `call.execute()` pause requests already sent.

Fixes: pauses carry a `sent` flag (true after `call.execute()`); the prompt (`debug_prompt_message_sent`),
the panel line (`debug_paused_response`) and DROP feedback say only the response is discarded and
the server may already have acted. Reload stays enabled while anything is paused, including at page
start, and the debug Reload first cancels paused work itself (archive viewers and other states
whose reload path returns early previously left the pause in place). Tests click only enabled,
clickable, shown controls with `performClick()`; new `responseSidePromptSaysTheRequestWasAlreadySent`
and an archive-viewer Reload cancellation test. A focused pre-review (reachability and wording)
found the archive Reload no-op and the page-start Reload reset; both fixed.

## Review and completion

Resume on 2026-10-05: the archive Reload and page-start changes described above were still
pending in source at handoff; they have now been applied. Reload cancels the workload before
entering the load path, and page start preserves Reload while a pause exists. The prompt's Run
button states that debugging turns off in all four locales; STEP feedback says "continues".
Added a retained `sent=true` JVM assertion, a real-touch archive-link cancellation test, a
production page-start callback check during an actual pause, and response-side DROP console
feedback verification. RUN's device test now holds two frames before releasing both.

The stopped `p029-full-4` run produced no result and supplies no evidence. Resume validation:
168/168 JVM tests (including debugger 11/11), XML 2026-10-05T20:17:02Z. First debugger-class attempt:
9/11 passed; two test assertions were defective (dialog clicks dispatch their callbacks later,
and a failed archive navigation can pause an ancillary request). Corrected to inspect recorded
console feedback and the specific cancelled link pause, while preserving the no-send/no-replay
assertions. Second attempt failed compilation due to a missing test reflection helper, corrected
before emulator launch. Neither is a passing validation result.

Subsequent debugger attempts exposed the same empty-queue assumption in the older lifecycle test
and console feedback erased by a main-page error callback. The lifecycle check now requires the
named pause to end, no held-page replay and unchanged send counts. The response-side test uses a
frame response and verifies actual console feedback without that main-page reset. Attempt 3:
9/11; attempt 4: 10/11; attempt 5: 11/11 (XML 2026-10-05T20:32:15). No production changes followed
these test failures.

Adversarial self-review then found another instance of UI reachability bypass: an existing test
clicked panel STEP behind a modal prompt. Replaced with modal Drop followed by the next oldest
request's prompt and modal Run. The click helpers now reject panel actions behind a prompt and
check enabled/clickable/shown controls and modal buttons; RUN uses the dialog while it covers the
panel. That final test revision requires its own class and full-suite results.

Intermediate debugger class (before subsequent Claude corrections): **11/11**, no failures/errors/skips, XML 2026-10-05T20:38:49,
API 36 / WebView 153.0.8010.36, guarded NVIDIA GLES / Vulkan-disabled profile. The stricter
helper's first run (attempt 6) rejected successful switch toggles because `CompoundButton`
can return false from `performClick()` without an OnClickListener; corrected to require the
checked state actually change, retaining all reachability guards. Attempt 7 passed every test.
Debug assembly/JVM/lint also passed in that guarded run.

Intermediate full guarded suite: **166/166**, no failures/errors/skips, XML 2026-10-05T20:49:19
(file modified 20:49:20 UTC). Final debugger class and full suite used the same `app/src` source.
The official full runner finished successfully, stopped its owned emulator, and recorded no
cgroup high/max/OOM events. NVIDIA GLES / Vulkan disabled was observed. A GLXBadContextTag error
was printed during requested emulator shutdown, after the completed Gradle/device XML result;
this was not an interrupted test run. No GPU stability guarantee is claimed.

That source’s debug assembly, all **168 JVM tests** (debugger **11/11**), and lint **0 errors / 267 warnings**
passed. JVM XML is timestamped 20:17:02–20:17:04 UTC; those sources have not changed since the
standalone JVM run, and subsequent guarded builds reuse its result. Lint reused a valid report
from the unchanged production source/resources. Physical devices, release variant and a new
native-Tor debugger-specific run were not run. Existing routing/native-form regressions ran in
the full suite; the new debugger fixtures use the direct in-process client.

At that historical stage: Claude pre-review and Astra/high re-review were pending.


## Resume Claude pre-review and further correction

Fresh-context, read-only Claude subagent (`claude-opus-5-5`, session
`f2a36d4d-52a5-4031-8a9d-bc413fa438b1`, 26 turns), on a snapshot of patch `c3e130ba…`,
source `575d898a…`: **no blocker, two should-fix findings**, plus optional notes. It ran no
build/device checks and made no changes; real `app/src`, `docs` and `AGENTS.md` hashes match
before/after. This is a pre-review, not independent integration approval.

- Recreation could restore the checked debug switch while Advanced remained collapsed, hiding
  pauses after explicit Load. Disabled switch view-state saving: recreation starts debugging off.
  Added a device regression using recreation and the actual explicit Load button.
- The committed resume note and current handoff retained superseded instructions/counts. Marked
  the original state/steps historical and made current pointers defer to the ticket.
- Optional notes addressed: cancelling Reload resets request counters even if no fresh page load
  follows (archive mode), with a balance check; prompt text assertions inspect `promptedPause`,
  rather than assuming it is still the head; the click helper comment specifies the debugger
  modal guard it actually checks.
- Optional displayed-pause targeting suggestion was not adopted: the binding user decision
  requires STEP/DROP to target the oldest currently paused request, not a formerly displayed
  pause. The queue may change between a posted UI refresh and a click; selection is atomic at the
  click, while a modal Drop targets its explicitly named pause. This distinction is preserved.

The 11/166 device results above precede these further changes and are not final-source validation.
At that stage, fresh JVM/class/full/lint checks, self-review, Claude pre-review and Astra
re-review were pending. The later user decision below supersedes the Claude requirement. No spec amendment is needed or made.


Adversarial self-review of that optional selection note found a narrower in-scope race: panel
DROP read `head()` and then decided that pause under a second lock acquisition. An older request
could re-queue between them. Panel DROP now selects and decides under one lock and returns the
exact dropped pause for sent/unsent feedback; a JVM assertion verifies that identity/phase.
It still selects the oldest at the decision, never a cached displayed pause.


## Second resume Claude pre-review and feedback correction

Fresh read-only Claude subagent (`claude-opus-5-5`, session
`fbfe29a4-a1ed-43c3-8c25-92aa96334608`, 23 turns), snapshot patch `eb445b13…`,
source `d59dd1d6…`: **no blockers; two should-fix findings**. No builds/device checks or edits;
real source/docs/guide hashes matched before/after. This is not integration approval.

- A main-frame DROP's error-page start erased its confirmation too quickly. Both panel and modal
  DROP now retain the last 20 confirmations across page-start console resets in this Activity,
  with request labels and original timestamps. They are not persisted across recreation. A new
  device test checks pre-send and post-send main-frame DROP after the failure page finishes and
  debug is turned off, preserving no-send/no-resend counts. The frame-response test remains.
- Early results and a superseded test name read as current. Marked them as historical and linked
  the current modal-flow test name.
- Optional test notes addressed: modal target captures use the bound pause, both frame counts
  are checked around modal Drop/Run, and click helpers scroll controls into view and require a
  visible viewport rectangle in addition to enabled/clickable/shown and modal guards.
- Deliberately collapsing Advanced with debug on and archive error-page presentation remain
  optional UI/archive follow-ups; neither changes the accepted debugger decisions.

Fresh JVM before this feedback correction: 168/168, XML 21:02:27–21:02:29 UTC. Host memory is
below the guarded device-launch floor; no pending-source device/full result is claimed. Required
checks and self-review precede Astra under the updated user decision below. No integration or spec change has occurred.


Third fresh read-only Claude pre-review (`claude-opus-5-5`, session
`04c584e7-5255-4d1f-9534-71321e3b6f77`, 32 turns), patch `04129896…`, source `1fa6dc7a…`:
**no blockers or should-fix code defects**. One should-fix evidence issue: old runner logs had
not all been labelled as earlier-source evidence; the final packet must contain current-source
logs/XML with source identities, or explicitly labelled historical material. Real source/docs/guide
hashes matched before/after; no checks or edits by Claude.

Optional response-prompt test timing note addressed: increased that test’s delay margin and
asserted the modal’s bound label and sent phase before Drop. Historical DROP confirmations remain
bounded, labelled and timestamped for the Activity; clearing them on normal page completion would
also erase the main-frame failure confirmation this correction preserves. They are not a claim
about a later page. No production change followed this pre-review.


## Current review flow (user decision, 2026-10-05)

The user removed Claude pre-review from the flow, and confirmed on 2026-10-06 that this removes
any separate pre-review agent regardless of model. The latest clarification limits the implementer
check to a brief correction check against the plan and results, not another full review. Required gates remain
meaningful regressions and fresh-context Astra/high independent approval. The Claude runs above
are historical evidence and add no future gate. Current source awaits the guarded debugger
class/full-suite checks and lint before freezing the Astra packet; no integration is claimed.


Final-source debugger attempt 1 after these corrections: **0/13 passed**, XML 21:43:19 UTC,
all failures at the new viewport assertion immediately after Advanced expansion. The helper
clicked a child in the same UI callback before Android laid it out. Changed the helper to wait
for layout and scroll visibility before its strict click checks, preserving enabled/shown/modal
and viewport guards. Build/JVM/lint passed (0 errors/267 warnings); no device pass is claimed.
The owned emulator stopped; memory high events occurred, with no hard-limit/OOM events. Required
class/full checks will be rerun sequentially. Production source unchanged by this test correction.


Debugger class after the layout-wait correction: **13/13**, no failures/errors/skips, XML
2026-10-05T21:50:14 (modified 21:50:16 UTC), API 36 / WebView 153.0.8010.36. Current `app/src`
identity `a139996c…`. The guarded NVIDIA GLES / Vulkan-disabled run completed, stopped its owned
emulator, and recorded no cgroup high/max/OOM events. Build/JVM/lint passed; lint 0 errors /
267 warnings. The full guarded suite is now running sequentially on the same source. No source
edits or concurrent Gradle jobs occur during it; Astra/integration remain pending.


Full attempt after that class pass was interrupted by host graphics failure during device work
(`eglMakeCurrent failed`, then device offline). XML 21:58:39 UTC contains only 99 entries, with an
empty failure marker at the interruption; it is not a complete-suite result or an observed body
assertion failure. No cgroup high/max/OOM events. The owned emulator is stopped; rerun required.

Final self-review found the debug Reload’s new early-return cancellation path retired request
handles but omitted body-capture retirement. It now clears captures under the same navigation
admission lock before replacing work, as other workload-retirement paths do. The archive Reload
regression enables scripts, seeds a synthetic unrelated bridge capture after the link pauses,
then checks the production matcher rejects that stale token/body after the real Reload click.
This is a capture-state seam, not a new body wire-fidelity claim. No spec change. Fresh JVM,
debugger class/full/lint checks are required on this correction before Astra.


Fresh JVM after capture-retirement correction: **168/168**, debugger **11/11**, XML
22:00:53–22:00:56 UTC. Debugger class: **13/13**, XML 22:08:37 UTC, no failures/errors/skips.
Important limitation: the first lifecycle case took **307.178 s**, other cases about 1–9 s.
Its long delay is unexplained; it must not be represented as clean responsiveness evidence.
The runner finished successfully and stopped its emulator; cgroup high events occurred (992),
with no hard-limit/OOM events. A diagnostic SIGQUIT requested a thread dump, but the trace was
not retrievable without root; no root or renderer changes were made. This does not establish
whether the delay was application, instrumentation or environment-related. Required full-suite
validation and independent review remain pending; no further fixes have followed this class run.
The user requires stopping for discussion if the current validation cycle fails, without retry.

Full attempt on that source stopped before emulator startup: the guarded runner admitted the
build with 8,416 MiB available, then its second memory check found 7,935 MiB, below the required
8,192 MiB. Exit 1; debug assembly, JVM and lint tasks completed successfully (existing current-source
results reused), but no full-suite device run or new device XML was produced. The remaining XML
is the 13-test class result at 22:08:37 UTC, not full-suite evidence. No emulator was started and
no Gradle/emulator job remains. In accordance with the user's instruction, work stopped without
retry, further fixes, Astra re-review or integration. All P-029 edits remain uncommitted on the
branch; SPEC is unchanged. Discussion is required before another attempt.

## Current results — 2026-10-06, stopped after full-suite timeout

The user authorized the smaller runner and continuation after reassessment. Current app-source
identity is `c1e2753574362ec6528cafd929d7918a4fb1bae66435e3ed62420bd6f8f1e080`.
Production debugger code did not change during this continuation; the three JVM regressions
and response-disposal instrumentation described above were added.

- Runner: shellcheck and 12 refusal/cleanup/resource checks passed; real smoke **1/1**.
- JVM: **171/171**, including debugger **14/14**; XML written `2026-10-05T23:13:11Z`.
- Debugger device class: **13/13**, zero failures/errors/skips; XML `2026-10-05T23:14:49`,
  mtime `23:14:49.614622Z`. Lifecycle case **6.407 s**. Evidence saved separately in
  `.scratch/P-029-compact-debugger-1/`; peak memory about 4 GiB, no hard-limit/OOM events.
- Lint: **0 errors / 267 warnings**, current Gradle tasks reused the valid report.
- Full suite: **no result**. Official runner `local-test-MQnxxq5I` exited **124** at the
  unchanged ten-minute connected-test deadline. No connected-test XML exists after this run;
  the earlier saved 13-case class XML cannot substitute for it. Evidence saved under
  `.scratch/P-029-compact-full-1/`.

The last observed test was
`RedirectIdentityTest.xhrFrameAndFinalPostRedirectsFailClearlyWithoutRenderingOrReplayingFinalBody`,
started at local `01:22:18.229`. Before timeout, a JDWP thread snapshot observed the
instrumentation thread in `Instrumentation$Idler.waitForIdle` → `waitForIdleSync` →
`ActivityScenario.onActivity` → `RedirectIdentityTest.evaluate:370` → `awaitTrue:383` →
the test at line 256 (waiting for the unsupported final-POST feedback). Its five-second
JavaScript-reply wait and outer ten-second poll deadline had not bounded the preceding
`onActivity` call. The main thread was in `MessageQueue.nativePollOnce`, not a debugger wait.
This establishes the stalled call and the test-helper liveness gap; it does **not** establish
why idle notification did not arrive or prove the cause of the older debugger-case delay.

Diagnostic intervention: the debug process was briefly suspended/resumed by `jdb` to read
thread stacks; a second bounded attachment attempted main-queue field inspection but returned
name-resolution errors, so it supplies no queue-content evidence. Both attachments resumed
all threads and removed their owned ADB forwards. `debuggerd -j` refused without root; root
was not enabled. These interventions must accompany any account of this interrupted run.

Full-run peak scope memory was 4,295,983,104 bytes (about 4 GiB), high events 2615, max/OOM
events zero; minimum host available memory fell to **1,393 MiB** during the run. The smaller
job remained bounded, but these results do not establish comfortable host responsiveness or
exclude environment pressure as a contributor. Do not attribute the idle stall to heap sizing
or another application without evidence.

Cleanup verified: no attached emulator/device, no owned ADB forwards and no Gradle/emulator
job left running. Source identity and SPEC hash remained unchanged during device runs.
Per the user's stop-on-failure instruction, there is **no retry, further fix, new Astra review,
commit, merge or push**. All work remains on `p029-request-debugger`.

Recommended next discussion: reproduce this specific idle-wait failure and give test UI
dispatch a real bound while preserving current-Activity/lifecycle ownership, then observe the
underlying page condition. Do not increase the suite timeout or alter production request locks
based on this evidence alone. The complete suite and independent approval remain required.

## Resumed investigation and implementation plan — 2026-10-06

The user authorized proceeding and orchestration after the timeout discussion. The captured
stack identifies a test synchronization problem worth fixing independently of the still-unknown
reason that idle notification did not arrive. `evaluate` cannot reach either its JavaScript
callback timeout or the outer polling deadline while `onActivity` waits globally for idleness.
Increasing the suite timeout would preserve that unbounded dependency. Changing request locks
is unsupported by the captured main-thread stack.

Selected approach: a test-only `BoundedActivityAction` posts a short action on the ordinary main
Handler and calls `ActivityScenario.onActivity` there. AndroidX core 1.7.0's inspected bytecode
and official source use a different main-thread path without `Instrumentation.waitForIdleSync`;
ActivityScenario still resolves and checks its current Activity at execution time. The caller
waits on a Future with a five-second limit. Timeout/interruption cancels and removes an action
that has not started; assertion failures propagate to the test. An action already running cannot
be forcibly stopped safely, so actions must remain short and nonblocking. No Activity is cached,
no async-handler barrier bypass is added, and no production behavior or test assertion is removed.

Implementation and checks:

1. Add the helper and device regressions using MainActivity: a continuously busy UI queue
   stalls legacy idle synchronization while the new dispatch succeeds; an intentionally blocked
   main queue causes a bounded timeout and the cancelled callback never executes later;
   after recreation the current Activity is used and assertion failures are preserved.
2. Apply the helper to UI actions/observations in `RedirectIdentityTest` and
   `RequestDebuggerDeviceTest`, the two classes implicated by observed delays. Preserve
   ActivityScenario launch/recreation/lifecycle/close semantics; those APIs retain their own
   synchronization and are not claimed to have a new bound. Avoid a suite-wide mechanical rewrite.
3. Run helper, redirect and debugger classes together with diagnostic logging under the smaller
   official runner; inspect actual XML/time/counts. If page assertions now fail within the bound,
   investigate the page failure rather than masking it. Then run the full suite, check current
   JVM/lint evidence, make the brief correction check and seek independent Astra approval.

The synthetic busy-queue test discriminates idle waiting from a blocked UI thread; it does not
claim to recreate Chromium's exact scheduling state in the interrupted full run. Risks are
changed observation timing, late callbacks after timeout and stale Activity use. Those drive
the tests above. A successful focused run cannot replace full-suite evidence.

Focused helper outcome: **3/3 passed**, XML `2026-10-05T23:35:00`, mtime
`23:35:01.013616Z`, runner `local-test-ULank3rS`. The requested comma-separated class
selector executed only the helper class, so no redirect/debugger result is claimed from it.
The synthetic test observed legacy `waitForIdleSync` blocked while bounded dispatch completed;
queued-action cancellation and current-Activity/assertion propagation checks passed. Evidence
is saved under `.scratch/P-029-bounded-helper-1/`. Peak memory 4,296,302,592 bytes,
high1596, max/OOM0, host minimum2863MiB; owned cleanup verified.

A separate redirect-class attempt (`local-test-eZpmB9EZ`) built successfully but was refused
before emulator launch: the second check read6097MiB against the6144MiB floor. Exit1, no
redirect test ran. The prior helper XML remains its own result. The continuation now waits
for two >=6656MiB readings before a single separate redirect run, then the debugger class.
No floor/timeout/production change accompanies this wait. App-source identity is
`1faa6698e476dd839503d70cd00e625780afb874106869ba9264f371a5a3bb31`.

After memory recovered, the separate redirect class passed **4/4**, zero failures/errors/skips,
XML `2026-10-05T23:40:54`, mtime `23:40:55.127861Z`; the formerly stalled final-POST case took
**7.693 s**. Runner `local-test-8a8VUEuU`, saved evidence `.scratch/P-029-bounded-redirect-2/`.
All existing wire counts, final identity, error rendering and no-replay assertions remained.
No watchdog dump was triggered. This supports the bounded-dispatch correction, not a claim
that the original missing idle notification or older 307-second delay is fully explained.
The debugger class and full suite are still required on this source.

The separate debugger class then passed **13/13**, XML `2026-10-05T23:43:33`, mtime
`23:43:34.496318Z`, lifecycle case **11.280 s**. Runner `local-test-7mnpr7Iv`, evidence
`.scratch/P-029-bounded-debugger-1/`; peak about 4 GiB, high1885, max/OOM0, host minimum
2020MiB. Helper3 + redirect4 + debugger13 establish 20 focused cases across three executions,
not one combined invocation. Full validation now runs sequentially on the same source under
the official runner with the unchanged ten-minute deadline and no application edits during it.

## Results for independent re-review — 2026-10-06

- Current app-source SHA256: `1faa6698e476dd839503d70cd00e625780afb874106869ba9264f371a5a3bb31`.
  No app-source edits occurred during the focused or full device runs. SPEC is unchanged.
- All JVM tests **171/171**, debugger **14/14**; fresh XML written `2026-10-05T23:13:11Z`,
  subsequently reused by successful Gradle up-to-date checks (no JVM/production changes).
- Focused device checks: helper **3/3**, redirects **4/4**, debugger **13/13**, as recorded above.
- Full debug suite **171/171** across 27 classes, zero failures/errors/skips. XML timestamp
  `2026-10-05T23:54:25`, mtime `23:54:25.897804Z`, independently counted actual testcase elements.
  Runner `local-test-cDGcrUjb`; connected Gradle completed in9m7s within the unchanged10m bound.
- Lint **0 errors /267 warnings**; debug and instrumentation APK assembly passed.
- Smaller runner: shellcheck and12 harness checks passed; actual full-run limits4GiB high,
  5GiB hard,512MiB swap,300%CPU, one Gradle worker. Peak RAM4,296,015,872bytes, high2465,
  max/OOM0, minimum host available2068MiB. NVIDIA GLES/Vulkan disabled verified in renderer log.
  Owned emulator cleanup and no remaining ADB forwards verified.

Limitations: unmodified `TorStartupTest.connectionLossBlocksExistingViewerRequestsAndRecoveryDoesNotReplayThem`
passed in90.671s; its cause remains unknown. A brief JDI suspend/read/resume intended to investigate
that delay occurred after it had completed and captured a later debugger Activity teardown. The
main thread was removing the WebView, instrumentation waited for scenario close, and a queued
sync barrier was observed transiently. Subsequent completion supplies no evidence of a persistent
barrier or the Tor delay's cause. The attachment was removed and all threads resumed. The packet
includes that diagnostic and the full log; timing must not be represented as uninstrumented.
The separate focused passes did not use JDWP. The old307s delay also remains unexplained.

No release, physical-device, cold-build or viewer-lab run was added for this change. New debugger
fixtures count in-process client sends; they do not establish complete native-Tor/browser traffic
coverage. The full suite excludes the existing isolated probes. Runner limits were measured on
the debug workloads above, not all larger optional profiles. These are evidence limits, not
permission to claim unrun checks. No new pre-review agent was used.

Brief correction check completed: diff/whitespace and unchanged SPEC checked; current evidence
identities/counts separated from historical/partial runs; test-helper changes preserve assertions
and current-Activity ownership; runner settings and documentation agree. Fresh independent Astra
review remains the integration gate. No commit, merge or push has occurred.

## Independent re-review and completion — 2026-10-06

Fresh-context Codex CLI reviewer `gpt-6-astra`, reasoning effort `high`, thread
`01a10e81-a7a5-7f53-92a4-519227e27a2a`: **APPROVE**, no blocking findings and no missing
required checks for this scope. Review ran against an isolated repository snapshot.
Base `023fc72b3f8d883d0a6c47ec842a4b0321d7f2f2`; reviewed patch SHA256
`4741db97045b9515345725738d5a95dc037e4728885994d00967884bfd263ba4`;
app-source SHA256 `1faa6698e476dd839503d70cd00e625780afb874106869ba9264f371a5a3bb31`.
The real repository's app/src, docs, scripts and AGENTS.md hash remained unchanged during review.

Reviewer verified Reload cancellation before archive/other load-path early returns and
real enabled-control tests, and response-side DROP wording/one off-UI body close without
an extra send. Both prior medium findings are resolved. Independently counted JVM171,
full device171/27classes, focused3+4+13, runner12 and lint0/267. No additional Gradle or
emulator was launched by review. Actual verdict and event log are in ignored local evidence.

Optional follow-ups: unexplained timing delays and reduced runner measurement on larger
optional workloads. They do not expand this approval to release, physical devices, real
native Tor or complete browser traffic coverage. Full-run diagnostic limitations above
remain applicable. Completion is integrated by the enclosing branch commit and local
fast-forward of main; no push. Only completion records changed after review.
