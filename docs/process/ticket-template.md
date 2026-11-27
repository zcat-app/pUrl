# Ticket template

Copy the fenced template to `docs/plan/tickets/P-NNN-short-name.md`, remove the
outer fence, and replace placeholders. Keep acceptance in the body as its single
source. Omit inapplicable detail rather than filling it with boilerplate.

```markdown
---
id: P-NNN
title: <concrete outcome>
status: pending
kind: defect # defect | feature | investigation
blocked_by: []
spec_refs: [] # Relative links to applicable requirement headings; may be empty for an investigation
design_refs: [] # Relative links to shared notes, when needed
---

# P-NNN: <concrete outcome>

## Problem and evidence

What happens, what should happen, and who is affected. Cite relevant source.
For defects: reproduction command/test or device steps, environment, and observed
result. Distinguish observed facts from a suspected cause. For an investigation:
state the question and evidence needed. For a feature: give an input/action example.

## Approach and boundaries

Before coding, document the relevant domain/current flow, states and ownership
(including lifecycle/thread/lock boundaries where relevant). Separate observed cause
from hypotheses; state uncertainties and what evidence would disprove the diagnosis.
Compare plausible approaches and explain the choice, including whether an earlier
control-flow/ownership correction avoids compensating changes at a lower level.
Name what can break, preserved controls, dependencies and out-of-scope behavior.

## Implementation and test plan

Before coding, map each changed behavior or existing contract at risk to its real
entry point, owner, expected result and check. For stateful behavior, include the
relevant timings, repeated lifecycle events, superseding user actions and failure
recovery. Identify affected existing checks and required host and device runs.
Give ordered implementation steps and a focused check that distinguishes the
suspected cause from alternatives. Summarize the diagnosis, risks and plan to the
user before coding. Update the map when the actual diff or evidence reveals a gap.

## Acceptance

- [ ] <Observable behavior or concrete investigation deliverable>
- [ ] <Applicable failure/edge behavior>

## Verification

Map acceptance to tests or repeatable steps, including required device checks.
Record commands/steps, environment, expected and actual results, and evidence when
run. Gather independent failures before correcting them. Record each failure's
cause or the blocked check, then link the correction, affected rechecks and any
passing evidence reused for the same relevant inputs. Use synthetic or sanitized
URLs, traffic, archives, and database fixtures.

## Review and completion

Record candidate identity, full path and behavior coverage, reviewer, completed
verdicts, findings and disposition, remaining limitations, and integration reference
when available. Keep review launches and interruptions separate from completed verdicts.
Do not mark done while required validation, review or integration is pending. For
deferred/abandoned work, record the reason and any replacement.

Record the review allowance and any user-specified stopping round. The default is
one independent review and one re-review. If that allowance is exhausted, preserve
the candidate and obtain explicit authorization for any further round. After a
second substantive REWORK, reassess the approach before more correction work and
present the revised scope and cost to the user. See the workflow for reassessment
and evidence requirements.
```
