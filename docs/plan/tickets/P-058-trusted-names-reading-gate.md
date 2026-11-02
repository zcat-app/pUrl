---
id: P-058
title: Determine whether the trusted-name reading gate opens too early
status: pending
kind: investigation
blocked_by: []
spec_refs:
  - ../../SPEC.md#u-3-skins-and-appearance
design_refs: []
---

# P-058: Determine whether the trusted-name reading gate opens too early

## Problem and evidence

The Names replacement host matrix reports 16 cases where Zorro's Accept button
is enabled but the mapping ends are outside the current viewport. All 64 cells
complete their copy, identity, target and geometry checks. Repeating the same
matrix with the original four-language Names resources reproduces the exact
same 16 failures. P-057 does not introduce the observed difference.

Production remembers that the mapping ends were reached; scrolling back does not
reset that state. The test instead checks the current position. That expectation
is mismatched, but it does not establish whether an earlier layout or automatic
scroll incorrectly enabled Accept before a user could read the mapping.
No production trust bypass or real-user premature enablement is demonstrated.

Evidence: [P-057 validation](../../verification/P-057-mobile-copy/validation.md),
[named failures](../../verification/P-057-mobile-copy/baseline-checks.json), and
[verified findings](../../verification/P-057-mobile-copy/findings.md).
The original source base is `afbb874f742e058b4c4f9a711ffc47bfd407cac3`.
Raw control XML, commands, overlays and comparison are preserved in ignored
`.scratch/p057-mobile-copy-20261102/`, including `names-baseline-comparison.json`,
`final-ordinary/` and `baseline-names-full-control/`.

## Approach and boundaries

Trace `I2pNamesActivity.bindReview`, `updateGate`, queued reveal/layout callbacks,
scroll position and the exact confirmation identity. Record the first transition
to enabled against valid geometry and viewport history. Compare realistic input
turns with immediate host dispatch. Distinguish a correct remembered reading
state, a fixture-order problem and a real premature transition before fixing one.

Preserve both designs, full identities, unverified source notes, explicit Accept,
always-available Cancel, exact decision ownership and all storage/route barriers.
Do not simply relock Accept whenever the user scrolls upward. Do not delete or
weaken the failing assertion without a replacement that checks the intended
history. No specification amendment is authorized by this ticket.

## Investigation plan and acceptance

- [ ] Reproduce and classify all 16 outcomes using scroll/layout history.
- [ ] Establish whether realistic user input can expose premature enablement.
- [ ] Propose the smallest supported app or test correction with a discriminating
      regression, including scroll back, replacement of the candidate, keyboard
      and accessibility interaction in both designs.
- [ ] Record evidence, uncertainty and a separate implementation recommendation.

Start with offline host checks; no network testing is needed. Schedule any required
device observation separately. This ticket is created, not implemented. C01 stays
deferred. The failed gate check remains open; P-057 copy approval does not approve
its correctness.
