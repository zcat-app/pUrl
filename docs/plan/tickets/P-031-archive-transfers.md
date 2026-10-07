---
id: P-031
title: Own archive transfers across worker, picker and viewer lifetimes
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-4-url-and-archive-entry-modes", "../../SPEC.md#b-2-no-direct-fallback-from-tor"]
---

# P-031: Archive transfer ownership

## Domain, diagnosis and bounded scope

P-030 measurements establish file/content import behavior and capture limits. This
repair preserves current document policy, ordinary image/script settings, Tor leases
and private successful export copies. No SPEC amendment is required for resource
ownership, UI responsiveness, truthful errors and quiet picker cancellation.
The separately agreed new browsing screen for confirmed links is subsequent work;
do not combine its navigation state changes with stream ownership.

The pre-change defects were visible in `WebViewExportActivity`: content import copies on main
and leaks input; export opens output before asynchronous save and never closes it;
copy input leaks; metadata cursor can leak on errors; provider names choose paths;
cancelled picker results show a permission error; file exports lack callback feedback.
`WebActivity.onDestroy` destroys its WebView before its base class, providing the
point after which imported staging files may be deleted. `loadLocalFile` may defer
for script consent or route readiness, so staging ownership cannot end at page finish.

The causal correction is one owned operation from picker result through terminal
completion, not isolated close calls. Arbitrary provider methods can block indefinitely;
interruption is best effort. No promise to roll back an external document is possible.

## Selected design and alternatives

Use one process-wide worker with one thread and no work queue. A stuck provider
occupies that worker and new transfer admission fails visibly; it never creates more
workers. One Activity operation object binds progress, result and pending UI work.
Blocking copy/metadata/close work belongs to the worker. WebView save calls and UI
updates remain on main. The worker waits with a bounded deadline for the save callback.

An operation selected while paused for the picker may await the immediate resume.
Once foreground work has begun, another pause/cancel/destroy invalidates it; resume
never delivers a cancelled load. On destruction, wake callback waits and discard late
completion. Stream close belongs to the worker. Cancellation never closes arbitrary
provider streams on the UI thread.

Content imports copy to unique owned `.mht` cache paths and load normalized file URIs.
File imports retain direct loading from the selected URI: moving them would change the
base path for relative resources even if their suffix were preserved. Provider display names are
labels only; metadata failure falls back to a safe label. Successfully handed-off
import files stay owned until WebView destruction, including deferred consent/route
states. External selected files are never deleted.

Exports save to a unique app-owned path before opening the provider destination.
Use explicit truncation for the destination; unsupported/open/null/read/write/flush/
close failures report failure. Content exports preserve the successful private SavedWebArchives copy,
now under a unique generated name; do not overwrite or delete existing private copies.
File exports use temporary cache staging, removed after transfer, without adding a
retained private copy that the old file-export path did not create.
Failed/cancelled new staging files are cleaned up; late callbacks clean their own
staging path. No source metadata chooses a filesystem path. Success requires both copy
and close completion, not merely successful WebView capture.

Alternatives rejected: a per-Activity thread can accumulate stuck provider jobs across
recreation; an unbounded single-thread queue accumulates jobs behind a stuck provider;
WorkManager introduces persistence/replay not requested; foreground provider close or
await can recreate the UI freeze; saving directly to a destination leaves no consistent
ownership or completion model across file and content exports.

## Failure/lifecycle table

| Transition | Required behavior |
| --- | --- |
| Picker cancelled | Quiet; no transfer, error or replay |
| Picker result before resume | Current operation may finish setup; UI/WebView work waits for immediate resume |
| Busy worker | Visible busy feedback, no queued operation |
| Import provider blocked | Main remains responsive; cancel/back remains reachable |
| Pause/cancel while copying | Invalidate current operation; discard late bytes/results; no load on resume |
| Destroy before save dispatch | Do not call destroyed WebView; wake bounded waiter |
| Destroy during save | No old-Activity feedback or destination copy; late callback cleans owned file |
| Save null/throw/deadline | Failure feedback if current; no destination opened |
| Destination copy/close fails | Failure, never success; destination may be incomplete |
| Import waiting for Tor/script choice | Owned file retained until viewer destruction; existing gating preserved |
| Metadata query fails/malicious label | No path control or cursor leak; use fallback display label |
| Successful export | Destination closed, content-export private copy retained, file-export staging removed, accurate feedback |

## Ordered implementation and meaningful checks

1. Add a small Android-independent transfer primitive for cancellation-aware copying,
   close/error propagation and worker admission. JVM tests use blocking/throwing streams
   and latches to check cancellation and no second worker while the first is blocked.
2. Replace base Activity's scattered import/export code with operation ownership,
   deferred-main dispatch and cleanup; use existing localized failure text plus clear
   busy/cancel labels in all four locales. Preserve permission routing.
3. Add a test-only provider with a controllable open gate and call-based state (provider
   and instrumentation may be separate processes). Test UI heartbeat/real cancel,
   stale completion, quiet picker cancellation, provider failure and complete roundtrip.
   Exercise production callbacks and actual WebView capture; do not infer capture from
   a mock filename. Bound fixture release/cleanup so no blocked provider call outlives the test.
4. Run JVM/build/lint, scoped device ownership tests, affected import/Tor/debugger cases,
   then full debug suite using one guarded runner job at a time. Verify XML timestamps
   and counts, not Gradle exit alone. Expected existing lint baseline:0errors/267warnings.
5. Brief correction check, fresh Astra/high CLI snapshot review, record actual verdict.
   Integrate only APPROVE; branch commit then fast-forward main, no push.

## Uncertainties to test

Native save callback timing after WebView destruction; provider close failure;
copy completion racing pause/resume; whether a provider can ignore both interruption
and close (bounded worker admission must still hold). Cancellation guarantees UI/data
ownership, not instantaneous termination or atomic rollback of arbitrary provider I/O.

## Implementation correction and validation

The first focused run passed 5 device checks (XML timestamp 2026-10-07T09:18:59),
180 JVM checks, and lint 0 errors / 267 warnings. Before broad validation, a scope
check caught that copying file imports changes relative-resource resolution; suffix
preservation alone is insufficient. Keep the existing file URI, since it owns no
Java copy stream requiring repair. Also retain the existing distinction that only
content exports retain a private copy. Add file-base-path and retention regressions,
plus pause/destroy tests against blocked content imports. This narrows the repair to
resource ownership without changing document semantics.

Final focused validation: 11 device tests passed (XML timestamp
2026-10-07T09:30:48, file mtime 09:30:50 UTC), including null capture failure and a
controlled capture callback delivered after destruction. Actual save/copy bytes are
verified separately by the real WebView export roundtrip and file export. The earlier
expanded selection ran 9 transfer cases only; the intended companion capability class
was absent from its XML and is not counted as verified by that run.

JVM: 181 tests, 0 failures/errors/skips; the 10 new worker tests executed at
2026-10-07T09:28:39.697Z. They cover byte preservation, input/destination opening,
read/write/flush/output-close failures, cancellation before destination open and after
read, null streams and rejection behind a worker that ignores interruption.

Limits: controlled callback tests verify app ownership after a late callback, not
the native engine's exact callback schedule. A native engine that writes a file and
never calls back after cancellation, process death, or an OS deletion failure can
leave a staging file; there is no process-death cache sweep in this ticket. Arbitrary
providers can remain blocked and destinations can be partially written. No new
archive script/network policy, content validation, size cap, or provider compatibility
guarantee is claimed.

## Reassessment: selection ownership must precede asynchronous copy

The first full suite exposed failures in existing Tor archive-choice tests. An import
now returns before the copy finishes, but `WebActivity` still owns only the later
`pendingArchivePath`. Cancelling the script choice while copying clears no transfer;
its late handoff can therefore navigate after the selection was discarded. Starting
progress over the unresolved consent dialog also introduces competing dialogs. The
initial analysis stopped ownership too late, at transfer setup, and missed the
selection-to-consent boundary. Direct transfer tests did not exercise that boundary.

Correct the earlier control flow: deliver selected URIs to a viewer hook before
starting work. While Tor script consent is unresolved, the viewer owns one pending
URI and starts no copy/progress dialog. Allowing the choice consumes that URI into
the transfer; Cancel/Back clears it and invalidates any current import. A pause while
waiting for consent retains the selection as before, while an active copy still
cancels on pause. Recreation discards both. Existing final-path deferral remains for
consent changes during a copy and route readiness remains a separate gate.

Rejected alternatives: waiting in the UI reintroduces the freeze; merely making tests
wait would hide the real cancellation race; inserting delays or teaching the worker
about Tor would leave consent/selection ownership split across layers. The viewer
already owns the consent decision, so it must own pending selection before transfer.

Verification: retain the existing TorJavaScriptChoiceTest Cancel/Back, positive
choices, pending lifecycle, recreation and stale-dialog tests unchanged. Add a blocked
provider case proving that unresolved consent never opens the source and cancellation
cannot later start it. Then repeat affected checks and the full suite. No review has
been submitted; this is a correction of the domain plan from integration evidence.

The same run also exposed a pre-existing synchronization error in
`RequestDebuggerDeviceTest.pageStartKeepsReloadReachableWhilePaused`: after its second
Reload cancels the queue, the test immediately clicks RUN while it is correctly
disabled until a new request pauses. The failure is the helper's enabled-control
assertion, after the Reload-reachability assertion already passed. Keep production
debugger code unchanged and wait for the new paused request and enabled RUN before
clicking; retain all reachability assertions. This fixes test sequencing rather than
weakening the UI requirement.

The first full run reached the runner's 10-minute device deadline (exit 124) while
still progressing; no final XML was produced, so it is incomplete, not a suite result.
Test-runner observations recorded the two archive-choice failures, the debugger
sequencing failure, and two initial Tor scripted-import failures. The full profile
now allows 15 minutes for device tests within the existing 25-minute overall scope;
other profile/build deadlines, memory floor and resource caps are unchanged.

The revised consent ownership passed all 15 TorJavaScriptChoiceTest cases, including
the unchanged existing regressions and the new no-provider-before-consent test. A
fresh selection must also replace the held URI if a preference change bypasses the
choice; clear that held state on every new selection and cover the off/on preference
transition before the complete run.

Full run 2 ended in a host emulator graphics crash, not a complete pass: partial XML
at 2026-10-07T10:01:16 (mtime 10:01:16.929940 UTC) contains 176 cases, 175 passes and
one empty failure for the test interrupted by device loss. The emulator log records
`eglMakeCurrent`/NULL draw-context failures, `GLXBadContextTag`, and the runner records
an emulator segmentation fault. No cgroup max/OOM/OOM-kill events occurred. The
completed classes include archive transfer 11, capability 3, Tor consent 16, debugger
13 and native forms 25, all passing. Preserve this as incomplete infrastructure
failure; it is not a full-suite result. One unchanged retry is selected before
considering a different validation arrangement; do not patch app code for this crash.

## Final verification and review gate

The unchanged full retry completed: **187 device tests, 0 failures/errors/skips**.
XML timestamp 2026-10-07T10:15:52, file mtime 10:15:53.854580 UTC. It includes transfer
11, capability 3, consent 16, debugger 13, native forms 25, and all remaining ordinary
classes. Official isolated native probes remain excluded. Debug/test assembly passed;
JVM results are **181/0/0/0** (executed on the final source in the preceding build,
up-to-date on the unchanged retry); lint is **0 errors / 267 warnings**.

Environment: API36 x86_64, WebView 153.0.8010.36, NVIDIA host GLES with Vulkan disabled,
JDK25. Runner kept the 6144-MiB startup floor and existing resource caps; the completed
run had no memory high/max/OOM events and stopped its emulator. Full run command:
`scripts/test-local.sh --full` with the documented host-GPU environment. Focused runs
used a local copy of that runner with only class/listener selection changed. Raw logs,
XML and failed-run evidence are in the frozen local review packet. No release, ARM,
minimum-API or additional provider claim follows from these checks.

Brief implementer correction check: the diff matches the revised selection/transfer
ownership plan; source/provider labels cannot select owned paths; file URI origins
and successful export-retention behavior are preserved; UI text is localized; the
debugger change only corrects test sequencing; runner deadline remains bounded.
SPEC is unchanged. Independent review and local integration are recorded below.

## Independent review and integration

Fresh-context `gpt-6-astra`, high effort, through the Codex CLI on an isolated snapshot:
review thread `01a115df-3a35-7980-907f-6266d7c39893`, base
`bfd1675655665f4e9470407496de51f060e0efdb`, reviewed patch SHA-256
`d8c448242f67f80f21676c05600a9d45459bea341071891023bb69b8160d4d0b`.
Actual verdict: **APPROVE**. No blocking findings or missing required checks.
The reviewer independently checked the patch, 316 file hashes, reverse-patch
consistency, shell syntax and supplied XML/lint/build evidence. No Android tests
were rerun by the reviewer. Root files still matched the snapshot before recording
this result. There was no separate implementation pre-review agent.

Optional follow-ups: additional providers/release/minimum-API coverage and cleanup
after process death. They remain outside this bounded acceptance; no broader archive
policy was approved by this review. Commit on the ticket branch and fast-forward
local main; no push or release.
