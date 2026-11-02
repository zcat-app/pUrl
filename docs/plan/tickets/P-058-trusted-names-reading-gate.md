---
id: P-058
title: Fix the trusted-name reading gate presentation race
status: done
kind: defect
blocked_by: []
spec_refs:
  - ../../SPEC.md#u-3-skins-and-appearance
design_refs: []
---

# P-058: Fix the trusted-name reading gate presentation race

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
device observation separately. This section records the initial investigation scope; implementation is now authorized below. C01 stays
deferred. The failed gate check remains open; P-057 copy approval does not approve
its correctness.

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

## Installed TalkBack follow-up

The Nokia API34 Clear check at 200% text did not pass: after activating Replace,
the user reported a long unclear screen and confirmed disabled Add/Replace at
the bottom. The app-only hierarchy shows the draft rather than the review start.
No accepted mapping was changed. Initial versus later focus/scroll ordering is
not yet distinguished; do not infer a new storage or acceptance failure.

Check accessibility focus at the transition, not just review visibility and
Accept state. The existing test performs a click and checks the confirmation's
existence but does not verify the service's focus moves from the old command.
Add a discriminating activation/focus regression, then move focus to the newly
laid-out review heading only for the exact current candidate. Keep full identities,
reading semantics, unchanged drafts, explicit acceptance and Cancel. Recheck the
real Nokia transition before claiming correction. This does not authorize hiding
identity data or replacing the full review with an abbreviated approval screen.

The first accessibility-only correction passed its host check but failed the
manual device retry. It is not accepted. An ordinary touch control also entered
the review with its heading off-screen. The current editor inputs have no maximum
line count in any main/wide layout. Fix the review's input-focus ownership as well
as accessibility focus, dismiss the editing keyboard when reviewing, and bound
editable field viewports without truncating text or reducing admitted sizes.
Check normal/large text, short/wide windows, selection/scrolling and Cancel with
no write. Full review identities remain unchanged.

Review03 retained its original **REWORK** for a verified native-test setup defect:
the helper closed the keyboard before Replace. The correction keeps it open,
asserts that positive state, then requires the review heading and closed IME.
Test-source compilation passes; the reviewer independently verified the source
correction. Approval remains **BLOCKED** on final API30/current execution and
installed-TalkBack retry. See the combined implementation record and retained
review03 report for actual source identities, failures and scoped phone results.
No completion, main integration or universal accessibility claim is made.

Bounded-input follow-up: a root-dispatched touch regression fails because the
page takes the drag rather than the inner text viewport. Verify with the same
gesture delivered directly to the field as a positive control. Preserve default
TextView editing/selection; give a scrollable input ownership of its in-field
drag, hand scrolling back to the page at its edges, and retain selection drags.
Recheck both designs and full-value retention before calling bounded editing done.

## Verified API30 keyboard boundary

Actual keyboard traces show a real presentation defect: after the last
provenance value is visible, the mapping container extends12px below the viewport
solely because of Zorro's decorative well padding. Accept stays disabled.
Control+End/Tab traces distinguish this from earlier incorrect key/focus test
assumptions. Compare the actual semantic content end, not decorative trailing
padding; verify that data still below view remains gated. The empty-source
marker must also be keyboard-reachable without becoming selectable mapping data.
This preserves full mappings, explicit acceptance and exact owner checks.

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
