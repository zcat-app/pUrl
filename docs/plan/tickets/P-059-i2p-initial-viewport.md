---
id: P-059
title: Fix I2P compact causes and contextual action labels
status: done
kind: defect
blocked_by: []
spec_refs:
  - ../../SPEC.md#u-3-skins-and-appearance
design_refs: []
---

# P-059: Fix I2P compact causes and contextual action labels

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

This section records the initial investigation scope; implementation is now authorized below. Start offline; no router, live page or
network testing is needed. Schedule device observation separately if host evidence
is insufficient. C01 remains deferred; this is not URL performance work.

## Investigation findings, 2026-11-02

See the [combined investigation and proposed fixes](../../verification/P-058-P-059-investigation/findings.md).
Offline source/host investigation and proposed fixes are recorded. Fresh-context
Astra/high review `/root/p058_p059_investigation_review` approved the corrected
report/proposal after one verified scope correction. Physical keyboard/TalkBack
traversal remains unrun and is not claimed by the host geometry checks.
Implementation is not applied or approved by that review.
At the investigation checkpoint, no fix had been applied. The findings preserve the failed runs and
distinguish real presentation/copy defects from test expectations. C01 remains
deferred; no network, device, push or release operation was used.

## Authorized implementation, 2026-11-02

The user approved applying the combined fixes. Names uses candidate-scoped
initial layout/positioning before arming the retained reading state, with stale
navigation fencing and real pre-draw host frames. I2P waiting-only assertions
check the visible status plus complete scrollable guidance; a contrasting
specific-refusal regression protects compact-visible causes. Buttons use one
contextual action word in both designs and all four languages, including dialogs
and connected label references. Existing storage/route/consent owners remain.
Focused failing cases lead to build/lint/test-source checks and fresh Astra/high
implementation review. C01 stays deferred; no network, push or release.

The implementation regression also reproduced a specific-refusal visibility defect:
at large text, duplicate route/status content can displace the actual cause.
The fix promotes the existing cause card ahead of that content, retaining all
text, controls and notices. Dense I2P action bars stack only when a whole action
word does not fit; no additional text-size reduction is introduced.

Current implementation and validation: [combined evidence](../../verification/P-058-P-059-investigation/implementation.md).

Fresh implementation review `/root/p058_p059_fix_review` (`gpt-6-astra`, high,
fresh context) returned **BLOCKED** for V1: retained real Android input/frame and
TalkBack validation. No concrete changed-code defect was found. The actual report
and subsequent native evidence are recorded in the combined implementation
evidence. Keep this ticket in review; no completion or integration is claimed.

Review03 retained its original **REWORK** for a verified native-test setup defect:
the helper closed the keyboard before Replace. The correction keeps it open,
asserts that positive state, then requires the review heading and closed IME.
Test-source compilation passes; the reviewer independently verified the source
correction. Approval remains **BLOCKED** on final API30/current execution and
installed-TalkBack retry. See the combined implementation record and retained
review03 report for actual source identities, failures and scoped phone results.
No completion, main integration or universal accessibility claim is made.

Final connected-details copy check found the expanded footer still used
“Hide network details”. Its caption is now one contextual word in all four
languages; the title, complete details/warnings and toggle handler are unchanged.
Validate XML/one-word resources, assembly and actual expanded Nokia footer before
the final I2P TalkBack check. No route/consent or rendering behavior changes.

The actual expanded Nokia node also retained accessibility name “Network details”
while its visible action became “Hide”. Central details-sheet synchronization now
updates the spoken action from expanded/collapsed state, including close-button
paths. It changes accessibility metadata only; handlers, warning content and
network/consent rules stay unchanged. Verify matching expanded/collapsed nodes
and the real TalkBack toggle in both designs.

## Final verification and review, 2026-11-02

All required bounded checks are complete: relevant host regressions, assembly,
lint, test-source compilation, both selected native methods on API30/API36, and
Nokia/API34 installed-TalkBack observations at200% in both designs. Exact source,
artifact and manual-scope qualifications are in the [current evidence](../../verification/P-058-P-059-investigation/implementation.md).

Independent reviewer `/root/p058_p059_fix_review` (`gpt-6-astra`, high, initially
fresh context) returned final **APPROVE** after checking the actual final records
and narrow Viewer caption/metadata delta. [Actual report](../../verification/P-058-P-059-investigation/implementation-review-human-closure.md).
Earlier BLOCKED/REWORK text above records history, superseded by this disposition.
No required validation gate remains for this bounded fix. Status stays
`in-review` pending separately authorized integration. C01 remains deferred;
no network testing, push or release.

## Local main integration, 2026-11-02

The user authorized integration and completion. The approved checkpoint is
`29fe888`; its exact app source is integrated without source conflicts. Ordinary
app/test APK builds, test-source compilation, lint and 14 focused Names/I2P host
methods pass on the integration tree. See the [integration record](../../verification/P-058-P-059-local-integration.md)
for preservation checks and source/runtime qualifications. Earlier pending
integration statements above record history. This ticket is done within its
bounded scope. Both designs and all features remain. C01 stays deferred; no
network testing, push or release.
