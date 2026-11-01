# P-054 case: <Activity and connected UI>

Copy this template into the activity's evidence directory. Link existing records;
do not paste whole logs. The repository procedure is
`docs/process/p054-activity-review.md`. This template is a human-readable working
record, not a validator schema or an authorization.

## Authority and current state — Root

- Scope: Activity, connected fragments/dialogs/menus/states; exclusions with reasons.
- Exact user authorization reference; cycle started / cap; selected model/effort for
  implementer and reviewer; runtime boundary; independent pool/job IDs and states.
- Actual latest review decision and source identity. Current outcome: parked,
  implementing, ready for review, reviewing, host-ready, blocked or cap exhausted.
- Review/reassessment history: dated reports, which required rework (including the
  explicit classification of INCOMPLETE-only results), dated ticket reassessment,
  outcomes since it, and any unresolved classification.
- Original B/E target and rubric/reference; last candidate scores kept separately.

## Whole-activity coverage — implementer; Root cross-check; reviewer observations

| Surface/state and production owner | Preserved app capability / approved basis | B reference | E reference | Relevant branches/profiles | Final evidence | Reviewer actually inspected / gaps |
| --- | --- | --- | --- | --- | --- | --- |
| <main state or connected dialog/menu; not merely a source file> | <exact rule or feature> | <original or explained absence> | <original or explained absence> | <why these cases> | <source-matched image/assertion/trace> | <actual observation or unresolved> |

Record source-search/call-site cross-checks and any unmapped reachable surface.
An absent design image is not permission to omit the app capability.

## Findings, requirements and falsification

| ID / originating report | Expected behavior and authority | Claim and current source | Counterexample/control tried and actual outcome | Disposition and evidence | Remaining decision or check |
| --- | --- | --- | --- | --- | --- |
| <retain every prior finding> | <human / SPEC / design / app capability; distinguish interpretation> | <specific observation> | <not just “test passed”> | <reproduced / falsified / fixed / unresolved / decision candidate> | <owner; no implicit waiver> |

## Diagnosis and plan — implementer

Cause, competing explanation, discriminating check, chosen approach and why;
preserved behavior and risks. Stages: diagnosis → correction → affected checks →
final evidence. Record when evidence changes the plan, and Root's progress checkpoint
if work materially exceeds it. Link any required ticket reassessment.

## Final handoff — implementer; Root factual check

- Exact source snapshot/manifest and diff, build/test/toolchain and original-reference
  identities; actual paths/commands/results; source associated with each artifact.
- What was asserted versus merely measured; valid control preconditions; known gaps.
- Current original/candidate visual comparisons and nonvisual checks, by coverage row.
- Reused evidence and dependency justification; stale/superseded records kept separate.
- Required host checks passed/failed/unrun, known blockers, and device-only gates.
- Root's brief correction/identity check and ready/blocked/diagnostic-review status.

## Independent review and outcome — reviewer, then Root

Preserve the actual report. Record actual model/effort/session, inspected source,
opened evidence and uninspected areas, falsification attempts, surviving findings,
prior-finding dispositions, scoped scores, and actual decision/caveats. Root records
any evidence/verdict contradiction, final source identity, pending runtime gates and
whether the user was notified of target/cap. No field here grants another cycle.
