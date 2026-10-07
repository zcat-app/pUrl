---
id: P-032
title: Measure archive network refusal and hyperlink provenance
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#b-4-url-and-archive-entry-modes]
design_refs: [../../design/archive-snapshot-policy.md]
---

# P-032: Measure archive network refusal and hyperlink provenance

## Problem and evidence

The user authorized focused probing before deciding the proposed archive policy.
P-030 already reopened real MHT with scripts off, images on, WebView network blocking
and HTTP interception refusal together. Its image-positive result is useful, but
its in-process adapter did not observe native connections. The proposal assessment
overstated that combined settings were unmeasured; the missing evidence is actual
transport observation and missing-resource/activation coverage.

Android's navigation callback omits POST and does not establish anchor identity.
`getHitTestResult` reports the current cursor node; `requestFocusNodeHref` explicitly
uses the last tapped point. These may help pointer activation while being stale for
keyboard/accessibility. Do not build a navigation security decision on that premise
without measuring it.

## Approach and boundaries

Use test-only WebViews on a plain MainActivity host, unique synthetic files and a
bounded loopback TLS fixture. No production settings, transport, code or SPEC edits.
The fixture records accepted TCP connections and completed HTTP requests; a native
WebView positive control and an OkHttp adapter positive control prove observers work.
TLS exception is restricted to the fixture origin and certificate in test code.
The adapter model answers through OkHttp only in designated positive controls and
refuses before making a call in policy cells. It models the boundary, not production
integration. Keep page scripts disabled throughout; do not use JS to click elements.

Save a real WebView MHT with an embedded visible image and unavailable references.
Reopen at a fresh URI with both barriers and assert image pixels plus zero fixture
connections. Compare HTML controls to avoid interpreting native MHT sandbox behavior
as proof that pURL's settings alone provide isolation. Record missing resources and
HTTP-looking embedded identifiers separately.

Trace anchor/image/blank-link taps, keyboard and accessibility actions, GET/POST
forms, automatic refresh and frames. Record method, main-frame/gesture/redirect flags,
hit-test and asynchronous href results. Explicitly distinguish a callback absent
because the engine refused navigation from an unproven test action. Compare HTML
controls. No absence of evidence becomes a guarantee across providers.

Alternatives: rely on callbacks alone (unsupported), add a pointer-only hit-test gate
(potential accessibility/staleness failure), or app-mediated link selection. This
investigation chooses among them before production implementation. If provenance
cannot be established, return that finding rather than adding lower-level hacks.

Risks: cached resource positives, stale node identity, UI actions hitting the wrong
target, network negatives from broken observers, fixture threads outliving WebViews,
and overclaiming TLS/HTTP observations as DNS/UDP/Tor/all-process isolation. Use fresh
URIs, visible controls, bounded UI waits, fixture health checks and owned cleanup.

## Implementation and test plan

1. Add bounded test-only TLS fixture and device probe class; reuse existing visual
   pixel and bounded Activity dispatch patterns. Save aggregate synthetic records.
2. Run official resource-guarded runner with focused class selection and log capture;
   JVM, assembly and lint precede the emulator. Preserve all resource/GPU guards.
3. Inspect XML counts/timestamps and raw records, classify positives/negatives and
   unsupported/inconclusive cases. Correct the test only for demonstrated harness
   defects; preserve adverse product-capability observations.
4. Update proposal and verification record from results. Brief correction check and
   fresh Astra/high CLI snapshot review before integrating retained probe code.

## Acceptance

- [x] Positive native and adapter network controls observed; combined refusal and
  embedded rendering measured with explicit scope/limits.
- [x] Actual activation variants and callback/node evidence recorded, including
  absent/inconclusive cases and a concrete provenance recommendation.
- [x] Production/SPEC unchanged; results independently reviewed before integration.

## Verification

Planned: focused device class, assembly, JVM and lint via guarded local runner.
No full product suite required for test-only investigation unless integration
changes production behavior. Tor readiness, UDP/DNS, other WebView providers and
complete format validation remain outside these two probes.

## Review and completion

Independent review APPROVE recorded below. Prior unapproved proposal edits are
preserved on `codex/archive-policy-proposal`; no SPEC approval is inferred.

Current disposition: bounded investigation and runner health gate approved for local
integration. No production archive-policy implementation is included. The
[verification record](../../verification/P-032-archive-policy-probes.md) includes the
complete current-source pass, earlier failures and inconclusive activation cells.
Recommendation: do not implement native callback/node-based hyperlink authorization
from these results. Accessible activation provenance is not established; investigate
accessible-node identity or app-mediated link selection before selecting that design.
The investigation acceptance explicitly includes absent/inconclusive cases; review
must assess whether the reported conclusions and retained probes are supported.

### First run and bounded harness correction

`local-test-6DEeKqpz`: XML 3/0/0/0, timestamp 2026-10-07T10:50:07,
mtime 10:50:10.416172Z. Native positive: 8 accepted TCP connections, 4 HTTP
requests; adapter positive: 4 calls/requests with native networking blocked.
Both-barrier HTML: no image/no connection; MHT: 4822 green pixels/no connection.
Touch and keyboard link callbacks observed; HTML GET form shares navigation flags
and URL with the anchor. MHT forms produced no callbacks on this provider.

Accessibility text-search dispatched no action; those cells and the stale-node
trial are explicitly inconclusive, despite the instrumentation class passing.
Retain first source/XML/observations in `.scratch/P-032-probe-1`. Change only the
harness: traverse the accessible node tree with bounded depth/count, expose node
metadata if it still cannot act, and retain serialized MIME for inspecting omitted
references. Do not alter product behavior or classify missing actions as safety.

### Second run: system UI failure, not capability evidence

`local-test-iteylCw8`: XML 3 tests / 3 failures, timestamp
2026-10-07T10:57:19, mtime 10:57:23.206383Z. Device Logcat identifies the actual
occluding window: `Application Not Responding: com.android.systemui`, uid1000;
touch injection targeted pURL uid10217. Source-image visibility also failed under
that window. No OOM/max events; memory-high pressure occurred. Emulator cleanup
completed. Preserve source/XML and per-test logs in `.scratch/P-032-probe-2`.
One unchanged retry is justified by this concrete infrastructure failure. Do not
alter assertions, resource guards, app code or inject through the system dialog.
If that retry cannot complete, stop device retries and report the missing evidence.

### Authorized System UI diagnosis (2026-10-07)

User authorized diagnosis after device retries stopped. The preserved per-test logs
begin with instrumentation; they prove the occluding System UI ANR but contain no
original ANR reason/trace. Accessibility flags changed between the initially passing
source and the failed repeats, while boot time also increased. Neither is causal proof.

First discriminating run: keep app/test source, resource/GPU guards and AVD unchanged;
select only the automatic-navigation/stale-node method. Extend the ignored official
runner copy with bounded read-only snapshots before instrumentation and at cleanup:
input/window state, ActivityManager last ANR, system-app ANR DropBox trace, screenshot,
and relevant event/system logs. Capture boot and runner unlock timing. This answers
whether the ANR predates the test and may identify its blocked thread/event. Snapshot
commands themselves add some startup time, so a pass alone cannot establish causation.
Do not dismiss the dialog, disable protections, wipe AVD data, change global settings
or patch archive behavior. Choose a minimal controlled comparison only after this
new evidence is read. A test-method failure can still yield useful diagnostic evidence.


### Diagnostic result and next step

`local-test-4lEXjl7s` passed the unchanged automatic-navigation/stale-node method:
XML 1/0/0/0, timestamp 2026-10-07T12:11:57Z, mtime 12:11:57.776399Z.
No ANR since boot in either pre-instrumentation or cleanup snapshots. The recovered
historical DropBox records establish System UI KeyguardService execution timeouts
about 85 and 54 seconds before the two failed runs' first tests. This excludes the
probe's accessibility configuration as their trigger. Severe guest CPU/I/O pressure
supports startup contention as the leading explanation, but missing/timed-out stack
dumps prevent identifying the exact blocking call. Do not infer a RAM/CPU/GPU fix
from this evidence alone.

The existing runner admits an ADB-connected, boot-completed emulator without an ANR
or foreground-window health check. Recommend a bounded health gate and diagnostic
preservation before resuming remaining probes, retaining resource limits and real
input ownership checks. No production workaround, arbitrary wait, ANR dismissal or
resource-floor increase is warranted. The single passing method's accessibility
ACTION_CLICK returned true without a navigation callback: provenance is still
inconclusive. At this diagnostic stage, current source had not passed the complete class; no review/integration.
See the verification record for timestamps, scope, resource observations and raw
artifact locations. App/test source and SPEC were unchanged during diagnosis.

### Authorized health-gate trial plan

The user authorized trying the recommended health gate and reporting findings.
The causal defect addressed here is test admission: boot_completed does not mean
Android has a responsive foreground input window. This is distinct from fixing
System UI's startup service timeout. Preserve the existing boot/unlock operation,
resource limits, serial ownership and cleanup. Add a host-side bounded check after
unlock, before connected Gradle: require the explicit no-ANR-since-boot response,
enabled/unfrozen dispatch, and an application component with a normal responsive
focused input channel on display 0. Poll only transient/unavailable state for up to
45 seconds; a recorded current-boot ANR fails immediately. Unknown dump formats
must not pass. Keep snapshots and diagnostic commands bounded before cleanup.

Alternatives rejected: arbitrary fixed sleep does not identify readiness; dismissing
ANR hides a failed environment; increasing RAM or changing CPU limits is unsupported
by causal evidence. Risk: Android dump formats vary, readiness can change after the
check, and a responsive input channel does not prove all services/rendering healthy.
This gate is an admission observation, not an emulator stability guarantee.

Ordered changes/checks: add a small parser/polling helper and runner hook; exercise
healthy, ANR, missing focus, frozen/unresponsive and unavailable dump states plus
bounded timeout; extend fake-SDK runner checks to prove ANR prevents connected Gradle
and still captures diagnostics/stops the owned emulator; run existing runner tests
and shellcheck. Then one guarded full P032 class run with unchanged app/test source,
retain XML/source/logs, inspect actual timestamps/counts, renderer and ANR/focus state.
Report remaining inconclusive cells as such. No production/SPEC change or integration
is part of this trial; independent review remains required before retaining/merging.


### Health-gate trial results

Implemented the bounded read-only admission helper and failure diagnostics, with
6 helper regressions and 13 fake-SDK runner tests passing; shellcheck passed.
The fake ANR prevented connected Gradle and retained diagnostics/owned cleanup.
One real guarded trial, local-test-jzM5pRY2, passed the complete unchanged P032 class
3/0/0/0. XML 2026-10-07T12:37:35Z, mtime 12:37:36.788979Z. Admission and final
snapshots show no ANR; NVIDIA GLES/Vulkan-off verified, memory guard preserved.
JVM181 and lint0/267 were up-to-date; no full product suite or independent review.

Scoped image/network observations repeat successfully. Serialized image-fixture MHT
is now retained and inspected: missing-image URL survives without an image part;
failed CSS/frame loads have saved parts. Accessibility action success still yields
no navigation callbacks, so metadata provenance remains inconclusive despite the
class pass. Preserve this limitation rather than implementing a gate around it.
See the verification record and .scratch/P-032-health-trial-1 for evidence. The
health gate detects startup problems but is not proof of fixing their cause.
At the end of the trial, independent review was pending; SPEC remained unchanged.


### Independent review submission

Submitted the complete diff, including proposal documentation, test-only probes,
runner health gate and validation evidence, to fresh-context Astra/high on a snapshot.
The exact SPEC proposal remains unapproved; review approval of this investigation
cannot authorize its implementation. No callback-based hyperlink policy is proposed
for production by this change. Accessibility cells remain explicitly inconclusive.
Brief correction check: verified source matches the passing run, XML totals and
mtime, retained MIME scope, resource/ANR claims, unchanged SPEC hash and no live
emulator/Gradle. Updated stale current-status prose before freezing; no pre-review agent.
Actual review identity, verdict and disposition will be appended after completion.


### Independent verdict and completion

Fresh-context Codex CLI reviewer: `gpt-6-astra`, high effort, thread
`01a11667-221b-78c2-8daa-4446caa5a140`. Snapshot `/tmp/p032-astra-2dw_j9vz`,
base `6be43f8c26342e2fa2e6842a50a11cfe71d59a12`, reviewed patch SHA-256
`fa61e2c68a118d3b1f1d37fa89fdc528b198d5e8bd154946ef008959e4dfdeac`.
Actual verdict: **APPROVE — no blocking findings**, for this bounded investigation
and runner tooling. The reviewer explicitly did not approve the proposed archive
policy and found no missing required checks for retaining this scope.

Reviewer independently reran six helper tests, shellcheck, diff and local-link checks;
it verified all 323 snapshot manifest entries, passing-run source identity, raw
callbacks/MIME and supplied validation evidence. Original working files matched
the pre-review SHA-256 manifest after review. Evidence/prompt/events/verdict:
ignored `.scratch/P-032-review-1`. No pre-review agent was used.

All executable changes are exactly the reviewed result. Post-review edits only
record verdict/completion. Local integration uses a branch commit and fast-forward
of main; no push. Topic 06 continues separately: accessible activation, MHT form
serialization/engine behavior, broader resource coverage, format acceptance and
exact user approval of any SPEC amendment remain outstanding. Completion here is
not approval or verification of a new product archive policy.
