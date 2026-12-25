# Proposed pURL design review

Draft for consultation. The [standing guide](../../AGENTS.md) and
[design calibration](design-calibration.md) still govern. This draft grants
no approval for UI changes, new exceptions or further design rounds.

## Separate compliance from judgment

1. The owner approves reusable roles and variants. The implementer maps each
   screen element to a purpose, state and interaction. The implementer records
   the mapping and affected transitions in the existing verification register.
2. Before designer submission, generate a checklist from the screen inventory
   and approved rules. Verify the combined build. Run focused checks together.
   A known violation goes back to implementation. Missing or conflicting
   authority goes to the owner with the specific decision needed.
3. One fresh Astra 6.3 High designer assesses the whole screen using the
   brief below. The lead checks the gallery and reconciles the results.
4. Present previews, scores and outstanding issues together. Explicit owner
   approval of the resulting revision still precedes engineering review or
   integration. Interaction and SPEC permissions remain separate.

## Proposed contract inventory

Use a versioned, machine-readable catalogue. Share semantic roles and define
Clear and Zorro variants separately, including light and dark. Reference
Android resources for implementation. Pin independently approved values or
snapshots with provenance so changing a resource cannot change the expectation.
Every rule needs an ID, scope, expected result, units, measurement method,
applicable profiles, approval record and failure example. Record density
rounding and any tolerance explicitly. No guessed defaults.

| Family | What a screen checklist must cover |
| --- | --- |
| Spacing and layout | Parent insets, exterior margins, internal padding, baseline, pairwise gaps by neighboring roles, section rhythm, alignment, width limits, scrolling, usable viewport and reflow at large text. Measure actual edge distances including compounded margins. |
| Header and navigation | Presence of Back, Up, Home or Close by route, leading edge relative to the safe content column, vertical anchor, icon and hit bounds, title gap, trailing controls, bottom navigation height, active destination, return behavior and preserved draft. |
| Buttons | Identify role and priority separately from state. Primary, secondary, destructive, confirmation, navigation and icon-only actions each specify placement, order, shape, border, fill, ink, icon, label wrapping and targets. Verify pressed, focused, selected, loading, disabled and actionable refusal separately. |
| Content widgets | Map content and interaction to a permitted control. Distinguish read-only value, editable field, single choice, toggle, destination row, expandable details, status and actionable card. Specify label, value, supporting text, affordance, validation, focus, selection, grouping and state semantics. |
| Messages and dialogs | Select field validation, information, caution, failure, success or confirmation, then the permitted presentation. Specify text hierarchy, icon and alignment, surface, dismissal and recovery, risk before action, button order and behavior. Severity alone cannot authorize dismissal. |
| Zorro illustrations | Per role and presentation specify required, optional or forbidden portrait, exact asset and expression, backdrop shape and color, crop, size, bubble fill, ink, outline, tail attachment and direction, gap, stacking breakpoint and whether a second symbol is allowed. Check body and tail together. |
| Shared properties | Resolve typography, line height, wrapping, colors, contrast, strokes, corners, elevation, touch targets, accessibility names, focus order and content visibility for each applicable state. |

Use the [interface rules](../design/ui-design-rules.md) as the starting
authority. Existing layouts are evidence of implementation. They cannot
approve themselves. The Settings header in each skin is a candidate for
measuring Back placement. Do not copy its dimensions to every screen.

## Checklist and evidence

Map XML, dynamic views and visible overlays to stable screen and component
IDs. Reconcile the expected inventory against the rendered hierarchy and
visual layers. Flag missing, unexpected and unclassified elements. Validate
the selected role against the action contract. Check source tokens, resolved
runtime values, measured layout and actual renders separately. Include
initial, changed, dismissed and restored states as applicable, and compare
newly exposed content behind dialogs. Verify selectors as well as pixels.
Preserve the warning's cause, consequence, scope and recovery in every
affected locale. Have a reader check the meaning when wording changes.

Record one row per applicable rule and instance with capture ID, build,
profile, rule version, expected and observed result, evidence and status.
PASS requires proof. FAIL means contradiction. GAP means missing proof or
authority. Both block a pass. A scoped owner exception must identify the
exact screen, role, action, state, skin, mode, profiles, rationale, approval,
replacement expectation and revalidation trigger. Check the replacement.
Unresolved conflicts stay GAP. A reviewer cannot grant exceptions.

## How checks reach the review report

Freeze expected rows before inspecting the candidate. Key each row by
capture ID, transition and session, component instance, rule ID and version,
and profile. Derive these from approved flows and the baseline inventory,
including deliberate additions and removals. A disappearing view must not
remove its own check. Reject duplicate keys or mixed builds. Preserve every
failure and evidence gap even when both occur for one capture.

| Existing report field | Evidence feeding the field |
| --- | --- |
| reference | Approved role, variant, resource expectation and exception authority |
| matched | Identity, profile, build and capture pairing |
| viewport | Bounds, targets, clipping, reflow and content visible before action |
| family | Siblings, overlays, shared state and same-session restoration |
| objections | Other contradictions, wrong role, lost meaning and unresolved objections |

Join by capture ID. Missing rows, unclassified instances and missing authority
produce GAP. Contradictions produce FAIL. For each field retain FAIL before
GAP before PASS, link the complete rule results and retain manual objections.
A pass requires both the complete rule report and the existing checker,
plus lead inspection. Until automation exists, perform this reconciliation
in the verification register. An empty checklist cannot pass.

## Worked examples

* **Cleaning.** Measure 14 dp before the first parameter row and 12 dp
  between subsequent rows. Check the Help face, glyph and touch target
  independently at 28, 18 and 48 dp. See the [approved rules](../design/ui-design-rules.md).
* **Back.** Measure the touch rectangle from the header pane's leading
  edge after insets and rail placement. Measure the painted glyph and title
  gap separately. In SettingsSurfaces.header the observed inset is 12 dp,
  target 48 dp and title gap 10 dp. The XML Settings headers differ. Clear
  can add a variable-width rail at 600 dp. These are implementation facts.
  Record an authority gap until the owner selects or distinguishes variants.
* **Saved topics.** The filter requires bounded, scrollable multiselect
  with All and subsets. Clear's editable Topic allows free typing and
  suggestions inside one outline with a single dropdown action. A perfect
  color match cannot make a single-choice filter compliant.
* **Zorro.** Neutral Night speech uses #E4E2DF body and tail, #1C1517 ink
  and #A8977E outline. The portrait is a separate rule. The neutral backdrop
  direction specifies round #C7B790. A Nym drawable resolving to #8C7A57
  at night cannot establish a Guide exception. Obtain a decision on the
  conflicting artwork before treating it as approved.

## Designer assignment

Use the [short reviewer brief](design-reviewer.md). Preserve its matched
whole-screen and family checks at 100% and 200%. Freeze the unaided reading
and provisional marks before disclosing the proposed correction. Keep final
scores and contextual objections separately traceable. Retain the prior
rejection checks, owner approval and existing round count. No automatic retry.

## Transition

Start with message roles, Zorro art, button restoration and header placement.
Run each new check in reporting mode against a frozen set of independently
approved controls, known rejected examples and missing-data cases. Record
expected reason and location before execution. Promote only after detecting
every relevant defect for the correct reason, accepting every applicable
control, identifying missing inputs as gaps and obtaining owner approval
of the rule. Resolve outdated controls explicitly. A missed regression or
false pass restores the manual check until revalidated.

Keep per-round calibration active until an explicit workflow change.
Only covered exercises can then move to periodic calibration. Human judgment
of meaning, hierarchy and the complete screen remains required. The current
[checker](../../scripts/check-design-review.py) validates records only.
It cannot measure an Android screen or enforce this proposed catalogue.
