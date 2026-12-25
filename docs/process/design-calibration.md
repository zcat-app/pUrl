# Calibrating pURL design review

Use this brief for the designer and the person preparing the gallery. Read
[the interface rules](../design/ui-design-rules.md) first. The owner rejected
two click-repair galleries after high scores. Both remain rejected. Start
each review without earlier scores, pass labels or suggested marks.

## Before scoring

1. Identify the owner-approved reference for each skin and state. Label
   rejected iterations as diagnostic evidence only. If the approved reference
   is missing, record a gap. Do not silently substitute the last build.
   Check the specific decision and action before recommending a treatment.
   For example, a Network details warning does not establish how to present
   risk in a Tor consent dialog. Cite the applicable image and its approval
   record in the handoff. Mark an analogy as provisional.
2. Pair actual whole screens on the same API, viewport, density, font scale,
   locale, skin, mode, system navigation, input and scroll position. Record
   those settings and the build for each side. For a stateful control,
   capture the initial state, the changed state and the return transition
   in the same session. A populated screen alone cannot prove restoration.
   When changing control styling, compare the restored state selectors,
   enabled state, fill, ink and stroke. Equal pixels on one surface can
   conceal an opaque fill replacing a transparent one.
   When a dialog gets smaller inspect the newly visible background too.
   Different devices or APIs may supplement a matched pair. They cannot establish a visual improvement.
3. Inspect the first viewport before any close-ups. Say what happened, what
   the user can do next and which action they see first. Measure the height
   of pinned controls and the remaining usable area. List actions displaced
   below the fold and any new scrolling, line breaks or overlap. Treat an
   unapproved layout change or material loss of usable space as a failure.
   Scrolled evidence can prove reachability. It cannot repair the first view.
4. Compare the same roles side by side across connected screens within each
   skin at normal and 200% text. Include neutral speech, warnings, failures,
   ordinary cards, disabled actions and navigation where present. Check the
   actual fill, outline, tail, ink, icon alignment, spacing, hierarchy and
   prominence against approved examples. Explain any intentional difference.
   Never assume both skins should look alike.
5. Give the strongest specific reason the owner might reject each revision.
   Compare it with the cases below. A repeated defect, unexplained departure
   or unresolved material objection blocks a pass. Missing evidence is a gap.
   Record the affected states and the smallest correction within scope.

## Calibration cases from the rejected galleries

Before rating new work, the same designer must identify why the relevant
old examples failed, without seeing their scores. If the designer accepts
a known failure, discard that recommendation and report calibration failure
within the round limit. Do not retry to obtain a favorable score.

| Example | What the review must catch |
| --- | --- |
| Clear Cleaning at 200% | A balanced two-row dock can consume far too much height. The rejected pair shows a 177 px bar versus 442 px on 1600 px captures, excluding system navigation. The APIs also differ. Require matched evidence and account for the lost Visit and Parameters space. |
| Empty output | A taller field, extra icon and stacked notices can displace the actionable controls. Check the warning as a whole, the orphaned icon, awkward word breaks and the cost of showing two messages together. |
| Nym entry in both skins | A triangle centered on a multiline paragraph and another bordered or filled box can compete with Search and Automatic. Compare the approved error treatment, alignment, recovery text and visual weight across screens. |
| Zorro viewer, phone and wide | A dark notice with the same frame and fill as Network details loses its warning hierarchy. A matching gutter and a corrected DNS label cannot compensate. A generic yellow panel also needs an approved Zorro reference. |
| Zorro speech | Check neutral bodies and tails together across Cleaning and Library. Preserve the dedicated warning treatment. A color match alone cannot establish padding, placement or readability. |

## Correction handoff

For each failed state, the designer must give the implementer a testable
correction before looking at the next revision. Group identical causes only
when every affected capture ID is listed. Record all of the following.

1. **Observed defect.** Cite the whole screen, location, user consequence and
   measured baseline. Distinguish a synthetic setup from a real user flow.
2. **Proposed correction.** Identify the smallest concrete change and why it
   addresses the cause. State any tradeoff. Flag deviations for owner approval.
3. **What must stay intact.** Name adjacent controls, theme rules, risk text,
   action order, accessibility and previous fixes that could regress.
4. **Acceptance checks.** Specify the device profile and initial or scrolled
   position. Give observable pass conditions for the fix and its neighbors,
   including bounds or line counts where useful. For example, on Zorro empty
   output at 200%, check the full Nym reason and the warning consequence
   together before scrolling. A reachable Close alone proves neither.
5. **Regression check.** Compare against every relevant prior rejection.
   Explain how the proposal avoids moving the defect elsewhere. If the
   constraints conflict, identify the decision needed before implementation.

The implementer independently checks the proposal against the affected
layout and verifies every condition on actual renders before resubmission.
Record expected and observed results with evidence. Keep passing siblings
fixed and recheck them when shared code or visible context changes.
The designer checks the evidence again, including earlier failure modes.
If an unchanged screen receives a higher score, identify the new evidence
that resolves the original objection. Record a fixture correction or new
evidence separately from a visible improvement. Never award a visual fix
for a changed clock, progress indicator or a different test scenario.
Do not score an imagined fix. A missing reference calls for its provenance,
not a speculative redesign.

## Combined verification before design review

For normal product work, group authorized corrections by the flow they
affect. Separate experiments can diagnose a cause. Submit the combined
result for design review.

1. **Map interactions before editing.** In the existing
   [verification register](../../AGENTS.md#verification-register), list the
   affected capture IDs, shared controls, entry and exit states, prior
   failures and passing siblings at risk. Group changes that share space
   or state even when their source files differ. A shorter Tor dialog and
   the dock it reveals belong together.
2. **Implement and test the group.** Use focused checks while editing.
   Build the combined candidate and batch its affected captures by device
   profile. Reuse valid unchanged evidence. Reserve broad verification for
   the integrated candidate under the existing rerun rules. Do not start a
   full emulator suite for each correction.
3. **Verify the complete flow.** Compare matched whole screens before and
   after the change, at normal and 200% text in affected skins and modes.
   Include the initial view, relevant scroll positions, overlays, dismissal
   and return. For example, verify the Tor question and risks, the dock
   behind it and the dock after dismissal. For Clear, populate, clear and
   restore output in one editor. Compare button selectors and interaction
   states as well as images. Keep a forced failure separate from an actual
   request refusal on a loaded page.
4. **Record and resolve.** Attach expected and observed results to the
   register with the candidate identity and relevant evidence. Use the
   existing report fields. Mark a failed return transition or sibling
   regression as `family FAIL`, hidden required content as `viewport FAIL`
   and a newly exposed material defect as `objections FAIL`. Record missing
   proof as `GAP` in the relevant field. Preserve separate scores per screen.
   Fix confirmed in-scope regressions within the authorized iteration and
   recheck affected paths before submission. If blocked, report the exact
   unresolved check. Never combine isolated passes into a product pass.

This check belongs to the implementer. It adds no reviewer, approval step
or design round and does not reset the existing cap. The designer still
checks the combined result independently. Owner approval of the resulting
previews remains required before engineering review.

## Testing the review procedure

Use a separate trial for process changes. Freeze a hidden answer key with
approval provenance, rejected examples, defect locations, acceptable controls
and specific pass conditions before showing anonymous renders. Record the
unaided judgment first. Require the right reason for each failure. Count
unnecessary corrections on accepted controls separately. Disclose references
after that judgment. Supply the actual action-state contract and owner
objections for the second check. Treat a disagreement with an older
approved image separately from a departure from its approved role.
Keep synthetic stress tests distinct from reproduced
user flows and from controlled presentations. Record what each can prove.

For correction experiments freeze the first implementation and sibling set
for each independent cause before feedback. Count a cause once. Test it on
matched profiles with a fresh reviewer blind to earlier scores. Keep missing
evidence in the denominator. Report numerical success, full passes, false
passes, missed defects and sibling regressions separately. A retrospective
replay cannot establish first-attempt implementation success.

## Scoring anchors

| Dimension | Evidence for at least 9.3 | Material defect caps that dimension at 9.2 |
| --- | --- | --- |
| Clarity without guidance | Accurate first reading of the state, consequence, next action and recovery. Required risk visible at decision time. | Two plausible causes compete, a consequential condition is hidden or the first prominent action suggests the wrong outcome. |
| Theme consistency | Same skin, role and decision agree with the approved hierarchy, shapes, artwork, ink and emphasis. Explain deliberate differences. | An ordinary card swallows a warning, a role uses another action's treatment or neutral speech and warning styling are conflated. |
| Visual appeal | Whole-screen grouping, line breaks, margins, balance and usable area support the task at the tested size. | Competing frames, awkward isolated elements or a disproportionate dock visibly undermine hierarchy or displace essential content. |

Use 9.3 for a defensible pass with only minor polish left, 9.6 for a close reference match with negligible friction and 10 only when no scoped improvement is identifiable. Anchor 9.2 to a localized material problem and 8.0 or less to a misleading or obstructed primary task in the affected dimension. Cite evidence for each deduction. A gap does not prove a visible defect.

## Score and handoff

Score clarity without guidance, theme consistency and visual appeal separately
to one decimal. A 9.3 or higher means the reviewer can defend the screen
against the approved reference with no material defect in that dimension.
A visible regression belongs below 9.3. Reserve 10 for no identifiable
improvement within scope. Explain deductions with a visible location and
impact. Strong scores never override a failed check or missing evidence.

Use [the checker](../../scripts/check-design-review.py) with a frozen list of
expected capture IDs (one per line) and a tab-separated report. Its header is

    id  clarity  theme  appeal  reference  matched  viewport  family  objections  evidence

Use literal tabs. Each of the five checks takes PASS, FAIL or GAP. Evidence
must point to the paired renders and written findings. Include a whole-family
comparison for each affected skin in the evidence. Run from the project root.

    python3 scripts/check-design-review.py expected.txt review.tsv

Report the number meeting all three numerical thresholds separately from
the number passing every check. List visible defects and missing evidence
separately, flag overlaps and count each state once in the overall total.
A score cannot supply owner approval or close an evidence gap.

The checker validates records. The lead must inspect the same images, verify
the measurements and challenge the strongest objection before presenting a
pass. Resolve any contradiction between the score and visible result in favor
of the evidence. Check the assembled gallery for mixed revisions, scales and
missing states. Reopen affected siblings if a shared component changes. Keep
the three-round limit. At the cap report unresolved items and stop. Owner
rejection supersedes any advisory score and never authorizes another cycle.
