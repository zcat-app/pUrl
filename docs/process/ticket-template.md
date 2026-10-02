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

Short analysis and proposed approach, or link a shared design note. Name controls
that must survive replacing a path. List unresolved decisions and dependencies.
Expected files are helpful, not a hard limit. State what is outside this ticket.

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
```
