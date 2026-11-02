---
id: P-059
title: Investigate I2P status visibility at large text
status: pending
kind: investigation
blocked_by: []
spec_refs:
  - ../../SPEC.md#u-3-skins-and-appearance
design_refs: []
---

# P-059: Investigate I2P status visibility at large text

## Problem and evidence

The offline I2P scene matrix completes structural checks across 768 cells, then
fails 20 first-frame assertions in Connecting/Limit states. At 200% text, status,
elapsed-time or disabled-Load explanations begin below the visible notices area.
Most cases use Zorro; Spanish Connecting also affects Clear. The test does not
show a router failure or prove that text is missing or unreachable.

The only I2P scene copy changed by P-057 is the stopping note. It is GONE in every
failing state. The affected presenter, layout and visible wording are unchanged.
This is source evidence of a pre-existing presentation discrepancy; a separate
execution on the base has not yet been performed. A real responsive-layout issue
and an over-strict initial-visibility expectation still need to be distinguished.

Evidence: [P-057 validation](../../verification/P-057-mobile-copy/validation.md),
[20 named cells](../../verification/P-057-mobile-copy/baseline-checks.json), and
[verified findings](../../verification/P-057-mobile-copy/findings.md).
The source base is `afbb874f742e058b4c4f9a711ffc47bfd407cac3`.
Raw XML, commands and renders remain in ignored
`.scratch/p057-mobile-copy-20261102/resumed-diagnostic-junit/` and the associated
scene-render directory in the preserved worktree. No full I2P suite pass is claimed.

## Approach and boundaries

Run the same host method on the base and integrated source with identical SDK,
fonts, dimensions and fixture states. Compare the 20 cells. Check initial viewport,
scroll reachability, pinned controls, warning visibility and intended template
priority. Decide which information must be immediately visible and which may
require scrolling, using the existing design and SPEC rather than a new blanket rule.

Preserve both designs, normal/200% text, complete warnings, Start/Load/Stop and
route/consent/retirement controls. Prefer responsive composition over shrinking
text or dropping explanations. Do not weaken tests or approve a design exception
to obtain green results. A product-contract change needs explicit user approval.

## Investigation plan and acceptance

- [ ] Perform the exact base/current host comparison and classify all 20 cases.
- [ ] Establish whether each item is reachable and understandable with scrolling,
      keyboard and accessibility navigation; distinguish host limits from app behavior.
- [ ] Recommend a supported responsive-layout fix or justified test correction,
      with a regression that distinguishes them and preserves normal text behavior.
- [ ] Record remaining uncertainty and any product decision before implementation.

This ticket is created, not implemented. Start offline; no router, live page or
network testing is needed. Schedule device observation separately if host evidence
is insufficient. C01 remains deferred; this is not URL performance work.
