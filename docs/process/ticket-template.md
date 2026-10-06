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

Ordered implementation steps, expected affected components and risk-to-test mapping.
Include a focused check that distinguishes the suspected cause from alternatives,
applicable failure cases and real user actions, then broader validation. Summarize
the diagnosis, approach, risks and plan to the user before coding. Update this plan
when evidence changes the understanding; expected files are not a hard limit.

## Acceptance

- [ ] <Observable behavior or concrete investigation deliverable>
- [ ] <Applicable failure/edge behavior>

## Verification

Map acceptance to tests or repeatable steps, including required device checks.
Record commands/steps, environment, expected and actual results, and evidence when
run. Distinguish planned, passed, failed, and unavailable checks. Use synthetic or
sanitized URLs, traffic, archives, and database fixtures.

## Review and completion

Record reviewer, findings and disposition, remaining limitations, and integration
reference when available. Do not mark done while required validation or integration
is pending. For deferred/abandoned work, record the reason and any replacement.

After three consecutive substantive review rounds requiring rework, stop patching
and add an approach reassessment before another correction/review. Compare all
findings with the original diagnosis/plan, revisit root causes across component
boundaries, evaluate alternatives and record the evidence for the revised direction
and test plan. Reassess sooner if the premise is contradicted. See the workflow;
an infrastructure failure alone is not evidence against the design.
```
