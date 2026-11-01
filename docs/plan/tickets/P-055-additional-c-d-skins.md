---
id: P-055
title: Add Route first and Comic Ninja as later selectable skins
status: deferred
kind: feature
blocked_by: [P-054]
spec_refs:
  - ../../SPEC.md#u-1-language-choice
design_refs: []
---

# P-055: Later Route first and Comic Ninja skins

## Selection and status — 2026-10-22

The user reserved C — Route first and D — Comic Ninja as a separate later topic.
This topic is **deferred**, not authorization to implement them alongside
[P-054's B default and E optional skin](P-054-selectable-b-e-skins.md).

## Problem and evidence

- [C design](../../../.scratch/design/option-c-route-first/DESIGN.md): dark-first
  lime/ink route-focused instrument presentation, with a light companion.
- [D design](../../../.scratch/design/option-d-comic-ninja/DESIGN.md): light Paper
  comic/ninja presentation with a dark Night mission companion.
- [Final design reviews](../../../.scratch/design/README.md#review-loop-and-scores)
  record remaining state/accessibility/layout findings. These are mockups, not
  functioning production skins or accepted new behavior.

## Approach and boundaries

After P-054 is complete and the user resumes this topic, extend its shared
presentation/action/state boundary. Keep B as default and E as the first optional
skin. C/D each receive an independently remembered Follow system/Fixed light/
Fixed dark mode. Reuse feature owners and do not fork business/network/storage
logic. Define C/D first-selection defaults and exact navigation mapping at
resumption; do not assume old mockup proposals are approved product behavior.

## Implementation and test plan

On resumption, inspect current P-054 integration, preserve/rebase the topic onto
current main, record causal/lifecycle analysis and a concrete plan, then implement
C/D resources/layout mappings and resolve relevant recorded findings. Extend
P-054's focused preference, large-text, locale, accessibility and real lifecycle
verification to C/D. Device work requires the then-current user authorization.
Complete the fresh-context Astra/high gate and one focused local-main squash
integration after required checks pass. No benchmarks or separate pre-review agent.

## Acceptance

- [ ] User resumes the deferred topic and approves any required contract amendment.
- [ ] C/D are fully usable selectable skins through P-054's shared implementation.
- [ ] Per-skin system/fixed modes persist without changing B/E defaults or modes.
- [ ] Current controls, privacy notices, intents, drafts and network/storage owners
  remain intact; no skin switch replays or starts work.
- [ ] Relevant functional/locale/layout/accessibility/device checks, independent
  Astra/high approval and reviewed integration are recorded.

## Verification and completion

Planning only; no implementation, builds, tests or devices run. Awaiting completion
of P-054 and explicit user selection for implementation. Remains deferred.
