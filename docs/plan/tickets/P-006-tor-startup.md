---
id: P-006
title: Keep Tor startup responsive and fail closed until verified ready
status: done
kind: defect
blocked_by: []
spec_refs: [../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-3-viewer-controls, ../../SPEC.md#b-5-routine-network-logging]
design_refs: [../../design/browsing.md]
---

# P-006: Keep Tor startup responsive and fail closed until verified ready

## Problem and evidence

P-005's attempted native Tor upgrade produced `ControlSocket open: Connection
refused`. `TorActivity.onServiceConnected` then waits indefinitely on the UI thread
for a control connection. It also reports ready after a failed `takeOwnership()`
and infers readiness from service existence. Activity-bound listeners are retained,
and resume/readiness callbacks can trigger duplicate page loads.

The failure is evidence of unsuccessful startup, not proof of its native cause or
that the retained library is healthy. Investigate exact library startup behavior
before changing native lifecycle or adopting the held upgrade.

## Approach and boundaries

Introduce application-owned, asynchronous, bounded Tor startup/readiness state.
Activities observe it only while active. Keep the process-lifetime service ownership
strategy, verify a usable control connection/circuit and discover the SOCKS endpoint
before marking ready. Requests governed by Tor remain blocked or use the Tor client;
none can fall back directly. Reject stale readiness callbacks and avoid replaying
navigation/forms from repeated state events.

The user selected a clear error with explicit Retry. Retry rechecks connectivity
without silently replaying a page or form. If a control call remains stuck, explain
that an app restart is required; do not accumulate workers or restart native Tor
per Activity. Startup deadlines and native recovery feasibility must be supported
by investigation and tests.

Broad WebView traffic coverage belongs to plan topic 02. HTTP adapter semantics,
request-debugger redesign, archive offline policy and schema changes are outside
this ticket. Native version adoption requires additional actual startup/recovery
validation; do not infer it from a successful mocked controller test.

## Acceptance

- [x] Delayed/failed Tor startup cannot block the Activity UI thread indefinitely.
- [x] Service existence or control errors cannot mark Tor ready; discovered endpoint
      and verified readiness govern the Tor client.
- [x] Activity recreation, resume, close/reopen and duplicate status events do not
      leak Activity listeners, silently reload a page, or replay a form.
- [x] Failure, timeout, unavailable endpoint and recovery preserve no-direct-fallback.
- [x] Accepted recovery behavior is visible and localized in all shipped languages.
- [x] Native upgrade is adopted only with required runtime evidence, or retained
      with a concrete unresolved finding and separately scoped follow-up.

## Verification

On Android 16/API 36 x86_64, emulator 37.2.12, with the existing bounded local
runner and JDK 25:

- Debug app/test APK assembly, all 21 JVM tests and lint passed (0 errors, 269
  warnings). Seven new JVM regressions cover endpoint grammar and worker leases.
- All 23 regular Android checks passed, including six controller/viewer regressions,
  the actual paused-XHR POST rejection, lifecycle/listener cleanup, explicit Retry
  without replay, JS/POST behavior, routine logging and real unavailable-proxy
  transport. These controlled controller tests do not establish public Tor routing.
- The opt-in native test is skipped by an assumption in the regular suite. This
  AGP exporter writes that assumption as one XML failure despite Gradle success;
  report 23 executed passes plus that deliberate skip, not 24 passes.
- The isolated real 0.4.8.12 probe passed: `DisableNetwork 1` produced bounded
  TIMEOUT at 92,227 ms including Activity startup; UI callbacks, recreation,
  close/reopen, the request gate and direct-client tripwire all passed. No earlier
  control-socket refusal was reproduced in this trial.
- The proposed native 0.4.9.13 isolated comparison also passed: bounded TIMEOUT
  at 92,186 ms, with the same lifecycle/gating checks and no observed control-socket
  refusal. The dependency was restored to 0.4.8.12; neither disabled-network run
  establishes successful public bootstrap. Both probes ran separately from the
  regular suite because native binding is retained for the process lifetime.

The native fixture runs alone in a fresh process with instrumentation arguments
`class=crypto.crab.app.purl.tor.TorNativeStartupTest` and `purlNativeProbe=true`.
The local trial uses a copy of `scripts/test-local.sh` with only those selection
arguments and bounded diagnostic capture changed; memory/CPU/time/cleanup guards
are unchanged. It restores the test torrc and preferences. No production signing,
push, distribution or release occurred.

Regular-suite scope peak was 5,370,138,624 bytes; no OOM/max/kill events occurred.
Each owned emulator is stopped before the next build or review. Device validation
is limited to this x86_64/API 36 environment, not ARM/minimum API/16 KiB coverage.

## Native upgrade follow-up

Retain 0.4.8.12. Disabled-network failure is not successful circuit readiness or
recovery evidence, and the old control-socket failure cause remains unproven.
[P-007](P-007-tor-traffic-coverage.md) explicitly owns network-enabled old/new native
comparison and browser traffic coverage before adopting 0.4.9.13 or expanding the
privacy claim. Broad WebView mechanisms, archive policy and debugger redesign
remain outside P-006.

## Review and completion

Fresh-context reviewer `/root/p006_reviewer`, `gpt-6-astra`, high effort, reviewed
base `366ab67` against complete packet SHA-256
`de3363cb00d1d4a273b933deaea20ee534fabfd1cc81845579d5a8d56f738e2b` and returned
**REWORK**: the first debugger pause preceded generation capture, so an old POST
could adopt the recovered connection. Capture now precedes every blocking
checkpoint; the actual viewer/XHR regression passed. The reviewer confirmed the
correction and found no additional executable blockers. Final re-review returned
**APPROVE** for the complete 23-file packet SHA-256
`84329f470d16d218e315878acfa649bc04e95f8ac63ea15700cb7d159aaa4c19`, including
all required bounded runtime evidence and the restored dependency. Only this
completion metadata was added after that reviewed packet. Local integration is
recorded by Git; this is not a release or a broader privacy guarantee.

Local evidence: `.scratch/p006-debug-verified/`, `.scratch/p006-native-old-verified/`,
`.scratch/p006-native-new-verified/`, `.scratch/local-test-mt0c867m/`,
`.scratch/local-test-23NHTzPX/`, and `.scratch/local-test-k7qi2354/`.
Orchestration and append-only decisions: `.scratch/implementation-plan.md` and
`.scratch/journal/01-tor-startup-recovery/decisions.md`.
