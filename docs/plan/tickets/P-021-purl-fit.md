---
id: P-021
title: Compare pURL feature preservation and repair costs
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-4-url-and-archive-entry-modes"]
design_refs: ["../../design/viewer-lab.md"]
---

# P-021: pURL fit, not general browser capability

The user clarified that pURL is a small privacy-focused link viewer, not a full
browser. Preserve visible request counts/metadata and STEP/DROP/RUN, optional direct
or Tor browsing, existing script choices and archives. Select an engine for these
needs and maintainability, not for additional browser features. No 2x/3x cost ratio
has been established by prototype source counts.

## Decision questions and stopping rules

- Is the observed original form-body defect repairable with a small generic change,
  and what dependency coupling remains? Exercise actual page submissions, not
  fabricated request bytes. Preserve empty named values while excluding unnamed
  controls. Do not expand into a replacement upload framework.
- Can the current MHT save/open feature survive a Gecko migration using a supported
  direct path? Inspect the exact dependency and compare with a bounded real WebView
  archive round trip. PDF/HTML substitution, re-fetching in a second renderer,
  custom archive engines and browser forks require a separate decision; stop at
  that boundary rather than implementing them speculatively.
- Inventory required new/forked components for each approach against the same pURL
  features. Reuse prior traffic-control findings, distinguish measured/source-only/
  unknown evidence and app-controlled teardown from actual failure scenarios.
  Do not claim complete Tor isolation from these tests.

## Acceptance and scope

Keep the original lab baseline and production code untouched. Candidate code has
separate Activity/backend ownership. Both agents may implement only a bounded,
credible path; an evidenced missing API is a valid result, not a reason to build a
fake equivalent. Parent owns common fixtures, tests, registration and validation.
A WebView round trip must save a nonempty MHT with page/resource content and reopen
with scripts/network disabled; it is not an audit of arbitrary imported archives.
Request controls and simple form-body fidelity must remain observable in the
candidate. All prior 22 lab probes remain selected.

No history manager, tabs, downloads UI, engine performance contest, fingerprinting
project, broad browser conformance suite or production engine migration. Existing
traffic-control and full cookie-policy gaps remain decision inputs.

## Validation

For executable additions: debug/release lab assembly, lint, focused release device
checks plus prior comparisons under unchanged local resource guards, syntax/diff/
link checks and fresh-context Astra/high review after emulator cleanup. Exact source
inspection can establish an unavailable API without inventing a runtime result.
See [comparison](../../verification/P-021-purl-fit.md).


## Result

Three pURL-specific cases and all prior 22 probes passed (25 total, no failures or
skips). Lab debug/release assembly and lint passed; guarded emulator stopped before
review. Original candidate preserves the tested form bodies and MHT round trip.
Gecko passed the same form controls; exact-artifact source inspection identified no
supported direct MHT path. Production code is unchanged. The comparison records
remaining privacy/body limitations and recommends focused original repairs under
the current archive requirement, without claiming complete traffic control.

Fresh-context `/root/p021_reviewer` (`gpt-6-astra`, high reasoning effort, no inherited
conversation) returned **APPROVE**, with no blocking findings, required missing
checks or optional in-scope follow-ups. Reviewed base
`0084843498681229019dd8c7e359dd2fc686467b` and complete patch SHA256
`ead7e7baa89d58420eed6e4910625e723f361cadbf01fa02a8be19551a33955e`.
The reviewer independently checked patch/working-tree identity, exact inspector and
Gecko artifacts, source and test controls, build/lint/device evidence, resource guards,
whitespace and shell syntax. Evidence packet: `.scratch/P-021-review/`.
Only completion/review documentation changed afterward; executable source matches
the tested/reviewed snapshot. Integrated locally; no push or distribution.
Production adoption and unresolved traffic-control gaps remain separate work.
