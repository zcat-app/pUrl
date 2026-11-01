# P-054: activity implementation and review

This is the current P-054 orchestration procedure. It replaces the audit-era scratch
workflow versions, not the [product SPEC](../SPEC.md), approved design decisions or
[repository workflow](workflow.md). The user controls the activity scope, model roles,
cycle cap and runtime authorization. Viewer and Cleaning remain parked unless the
user separately authorizes further work. Host-only means no emulator, phone or ADB.

The working record is one `case.md` per Activity, copied from the
[case template](p054-activity-case-template.md), with links to existing evidence.
Root maintains the case and the current-state index; the implementer supplies the
source analysis and evidence; the reviewer supplies its own observations and verdict.
Do not duplicate whole reports or logs into successive prompts. A case file helps
people locate evidence; its contents are not self-authenticating proof.

## 1. Establish the unit and authority

Root records the exact authorized Activity, all related fragments, dialogs, menus,
entry/error/recovery states, the cycle number/cap and selected model/effort for each
role. Cite the user's authorization and the approved requirements. Separate user
choices, SPEC/design rules, existing app capabilities and hypotheses or Root
interpretations. Preserve approved choices across the same authorized continuation;
do not invent requirements from labels or ask the same decision again.

The implementer traces production entry points and connected surfaces, then maps
each to B and E references and the app features that must survive. Root cross-checks
the inventory against actual call sites and the previous review's full finding list.
An unresolved inventory gap stays visible; a search is not proof that dynamic UI is
absent. Missing original imagery does not remove an app feature from scope.
Record the original numerical target and its actual rubric/reference, separately
from the last candidate's scores. Do not invent a new baseline or average away a
required defect.

Before another correction, Root resolves the applicable review/reassessment history.
After three consecutive substantive reviews requiring rework, apply the repository's
[ticket reassessment](workflow.md#reassess-after-repeated-failure) before patching or
submitting again. Read the actual reports: REWORK plus INCOMPLETE still requires
rework. For an INCOMPLETE-only result, explicitly record whether the actual report
requires rework: count it if it does; otherwise preserve the existing streak.
Within the same plan, only a substantive PASS resets that streak. A host failure is
not a design rejection; changing models or passing tests is not a reset. A dated,
substantive reassessment starts tracking outcomes against its revised plan. Unknown
history is a named prerequisite to resolve, not a reason to invent a count, repeat
a review, or authorize a parked activity.

## 2. Diagnose before adapting

For each previous blocker, the implementer first tries to falsify the claim on the
relevant source and approved requirement. Record the smallest decisive observation:
reproduced, falsified, unresolved, or a genuine product/design conflict. Include the
counterexample or control actually checked. Neither a reviewer assertion nor a test
name is proof. Correct a bad test premise instead of designing around it; preserve
its old evidence and explain the changed expectation.

Trace the cause across the owning UI/platform boundary. In particular, selection
controls must really be attached, focused and receiving the relevant input; a
programmatic selection or printed measurement does not establish gesture behavior.
A cost comparison must state the input, profile, lifecycle and actual measured
operation. Compare the original and candidate as designed for user-path impact;
use matched component controls when claiming a cause. Do not force identical
geometry where the approved designs differ, or infer device performance from host
timings. Keep all admitted inputs and capabilities; no slowdown or design waiver
follows from an inconvenient result.

The implementer declares a short stage plan: diagnosis, correction, affected checks,
final evidence. If evidence contradicts the diagnosis, reassess it before adding a
compensating workaround. If stages or reruns materially exceed that plan, Root
reports the cause and current status promptly. This is visibility and a reasoning
checkpoint, not an invented time budget or a new permission ceremony.

## 3. Implement and collect decisive evidence

Only the user-selected implementer changes activity/design source. Correct in-scope
issues within the authorized cycle. Report a genuine feature/design incompatibility
with measured examples, alternatives and a recommendation before choosing; do not
weaken the SPEC or silently remove a feature.

Maintain the case inventory as new reachable UI is discovered. For each visual
surface and skin, inspect the original reference and current host image together.
Cover the distinct layout branches and meaningful states, including both sides of
adaptive thresholds and relevant difficult locale/text/viewport combinations. Choose
these cases from the actual rules and changes, not a giant Cartesian product or one
supposedly hardest profile. Record precisely what was and was not inspected. For
nonvisual behavior use relevant assertions/source traces instead of invented mocks.

Run discriminating and affected checks first, then the applicable repository build,
lint and regression checks after the source settles. Do not repeat broad batches
without a change or unresolved concern. A passing test must assert the claimed
outcome and establish its control preconditions. Keep diagnostic measurements and
unavailable device behavior distinct from established host behavior.

## 4. Freeze and hand off once

The implementer supplies a final source snapshot/manifest, relevant build and test
inputs/toolchain identities, original-reference identities, commands with actual
exit/results, and the selected current evidence. Preserve superseded evidence under
its own source identity. Root checks those facts against the actual files/results,
checks that every prior finding and inventoried surface has a disposition, and does
a brief correction check. This is not another independent pre-review agent.

The reviewer must be able to reconstruct which source produced each claimed result.
If source changes after collection or during review, mark affected results stale;
revalidate only affected checks plus any required integration checks. Reuse requires
an explained dependency/identity relationship. Identical reviewed frames support
pixel reuse only; they do not establish new interaction or lifecycle behavior.
Do not promote a changed snapshot on an old review.

Dispatch each ready Activity to its own authorized fresh reviewer immediately when
that review slot is available; do not wait for other Activities to finish. Keep the
user-authorized implementer and reviewer pools separate. Only actual capacity or a
named shared-source dependency may delay dispatch; record that reason and current
job state rather than inventing a shared cap. A worker's exit and evidence status,
not silence or an old progress message, determines whether it is running. Root
monitors active jobs through completion and reports meaningful stops or decisions.
New unprocessed Activities may start only within already-authorized scope/caps.

## 5. One independent review, with falsification

Give the fresh reviewer the bounded case, original references, source/diff identity,
actual validation and prior findings, not the implementation conversation or an
argument for approval. It reviews the whole Activity and connected UI in both skins,
including preservation of app features, design fidelity and the validity of controls.
It must try to disprove each prospective finding against the relevant source,
requirement and plausible counterexamples before reporting it.

The report identifies the source it actually inspected, evidence it opened, coverage
gaps, dispositions of prior findings, and each surviving finding's expected behavior,
actual behavior, basis and repeatable check. A score describes only its supported
scope. An uninspected required surface cannot inherit a whole-Activity score from
other samples. Source access/Read/Grep receipts help resolve factual access disputes;
they are not evidence of comprehension and do not replace the report's observations.

A known blocker does not cancel a specifically authorized diagnostic review. Record
that review's limited purpose and actual verdict. A runtime-only deferral needs a
concrete reason and reviewer agreement; host-testable uncertainty cannot be hidden
there. No device evidence is acquired without the separate user approval.

The standard activity reviewer does not edit source. The user's exception allowing
one Astra reviewer to falsify and fix its own valid findings applies only to the
current audit/process case, as recorded in the P-054 ticket. It does not authorize
future self-review, another model session, or an app change.

## 6. Decide from evidence and stop at the cap

Root reads and quotes the report's actual decision and caveats directly, records its
model/session, final source identity and outcome, and reconciles contradictions
against the evidence. Never derive acceptance from a substring, numeric average,
metadata field, test exit code or packet checker. Keep the reviewer's original report
unchanged. If the verdict and evidence conflict, do not promote; report the precise
conflict and resolve it within authorized scope. Obtain user direction for a real
product choice or exhausted cap; do not launch a second review implicitly.

Host readiness requires the authorized whole-Activity target and all required host
checks/coverage, with no unresolved required defect. It is not runtime acceptance or
project completion. Keep runtime gates explicitly pending. Ping the user when the
target is reached or the cap is exhausted. A failed/interrupted worker consumes the
started attempt unless the user grants a replacement; it is not automatically a
substantive design REWORK. Preserve partial evidence, report the failure and use
mechanical packaging where possible. Root's recovery policy never grants an extra
model session or cycle. Continue a review already explicitly authorized only when
its inspectable evidence exists and its limitations can be honestly reported.

## Status of the old packet checker

The scratch `p054_cycle_check.py` and its regression tests are retained as historical
research. They are retired from the operational workflow: no activity must satisfy
their schema, and their output must not be used to dispatch, accept, reject or score
an activity. Preserve the fixes and historical results; do not turn maintaining that
helper into another P-054 acceptance gate. Ordinary file hashes, actual test results
and direct inspection remain useful evidence, with their real scope stated. This
procedure has not yet been validated by a newly authorized Activity cycle.
