# Names and I2P: investigation and proposed fixes

2026-11-02. Source: local main `9e708f1`. Investigation-phase report: no app or test fix
was applied at that checkpoint. All temporary probes were removed. C01 stays deferred. No device,
network, push or release operation was used. The two tickets share this one report.

## Names: a real presentation race and a wrong test expectation

The app enables Accept during `ScrollView.onLayout`, before the new review has
been presented at its intended starting position. It reuses the old editor's
scroll offset. Layout clamps that offset to the end of the shorter review, calls
`onScrollChanged`, and `updateGate` marks the mappings read. The queued review
positioning then moves back upward, but the read state remains true.

The trace records this in all 16 normal-phone/wide failing cases, across four
languages and both Zorro modes. Example: scroll Y1744, viewport1290, new mapping
bottom2763; the scroll's layout is still requested when the gate latches. The
caller is Android's `ScrollView.onLayout`, not a user scroll through the review.
This remains true when typing is finished and Replace is brought fully on screen
before clicking: all 64 tested command targets were fully visible.

A causal control changes only the old offset to zero immediately before opening
the review. The original 64-cell test then passes. This is a counterfactual input
control, not a usable product fix: the programmatic Replace click can occur after
its button has been scrolled away. It isolates inherited position as the cause.
No gate condition or assertion was weakened.

There is also a test error: after a valid read, scrolling upward should not disable
Accept. The existing assertion compares only the current viewport. Both defects
must be addressed. Tall full-content screenshot captures can legitimately open
the gate too; their trace events must not be confused with the 16 initial failures.

This is a production presentation invariant failure reproduced with real Activity
code and Android framework layout in a host using a synthetic naming owner.
A physical phone has not been tested.
Explicit Accept and storage/confirmation checks remain; no automatic write or
bypass of those checks was demonstrated.

### Proposed Names fix

1. Give each confirmation a presentation epoch. Reset its reading state and keep
   the gate unarmed while its new layout and initial position are being established.
2. Complete initial review positioning against the newly laid-out content before
   arming the gate. Do not let an inherited layout-clamp event count as reading.
   Use layout/pre-draw sequencing, not a delay or an assumption about post order.
3. Ignore queued draft/review navigation callbacks whose epoch or screen mode is
   stale. An old Edit callback must not scroll a newly opened confirmation.
4. Once armed, retain the read state for that exact candidate when scrolling back.
   Support touch, keyboard and accessibility scrolling. Keep Clear's inline review,
   always-available Cancel and all exact-candidate/storage/route guards.
5. Replace the instantaneous test expectation with independently recorded viewport
   history for the current confirmation. Test the initial frame, real scrolling,
   scrolling back, a new candidate, stale callbacks and keyboard-open transitions.
   Keep functional tests independent of tall screenshot captures.

A lone `isLayoutRequested` guard is insufficient: an older recorded probe also
latched from a delayed draft-scroll callback after layout. Fix presentation ownership
and ordering, not just one observed callback.

## I2P: over-strict first-view assertions; no lost text demonstrated

The original and current resources produce the same 20 named first-frame failures
with the identical scene fixture. Each run completes all 768 cells. The comparison
substitutes all 89 changed value-resource files from base `afbb874`; affected
presenters and layouts are unchanged. The old failures remain failures.

The test demands that repeated panel status, elapsed time and the Load explanation
begin inside the first viewport at 200% text. But the current status is already in
the visible top strip. `arrangeI2pFacts` deliberately promotes the time-limit notice
ahead of the repeated panel status at large text. The latter demand conflicts with
that ordering and the finite window, especially at 320×480.

The scroller-relative probe records 224 fact checks in the two 200% profiles, all
reachable after requesting their rectangles. In 32 cases a fact is taller than the
window; that means it must be read through scrolling, not all at once. A further
probe verifies first and last portions, complete laid-out text without ellipses,
content bounds and the visible status strip. Those assertions pass. Cancel/Load
and their existing ownership/geometry checks remain unchanged.

This I2P fixture inflates production layouts and calls production presenters; it
does not execute the I2pVisitActivity controller or establish an actual route.
The stress fixture uses 37 requests and an annotated synthetic destination.
Replacing them with a fresh viewer's zero requests and its exact URL does not
remove the 20 failures. Thus artificial input length is not their demonstrated
cause. This is not a router/network defect. No mandatory missing text or unreachable
control was established by these failures. It is not proof of installed TalkBack
speech or every device's behavior.

### Proposed I2P test correction

- Restrict this correction to the measured Connecting/Limit waiting cases. Require
  their current state in the visible strip or panel; do not demand its duplicate
  in the first window too. Elapsed details and generic `i2p_visit_load_unavailable`
  preparation guidance may be reached by scrolling. Keep the time-sensitive
  session-expiry notice's priority and normal-text checks where content fits.
- Do not generalize this to every Load explanation. `I2pVisitActivity.render`
  assigns the same field actual `localRefusal` and terminal `causeReason` values.
  The strip does not generally repeat those specifics. Admission refusal, deadline,
  failure, uncertain retirement/proxy clearing and page-failure reasons must retain
  a specific compact-visible explanation with Details closed, as SPEC requires.
  `View.VISIBLE` or a generic Blocked/Stopping status is not sufficient evidence.
- Add a discriminating regression: generic Connecting guidance can be scrollable;
  an actual refused/terminal state must fail if only its generic strip is visible
  while the specific reason is absent. If that check finds hidden specific reasons,
  fix the responsive app presentation; do not relax it as a test exception. These
  20 failures do not themselves demonstrate such a refusal defect.
- Keep complete text, first/last and continuous scrolling-range checks for oversized
  secondary content. Preserve pinned action, mandatory warning, no-ellipsis,
  accessibility-node and route/consent checks. Separate realistic inputs from stress
  fixtures. Actual keyboard/TalkBack traversal remains implementation validation;
  the current probes establish geometry, not installed speech or physical input.

No responsive redesign or SPEC relaxation is justified solely to satisfy these
20 checks. A blanket deletion of the assertions would also be wrong.

## Confirmed missed copy issue: buttons

The I2P panel and Start/Stop confirmations still use multiword labels. P-057 missed
these. They repeat the context and cause avoidable wrapping in the inspected
Spanish and Russian large-text frames. This is a real copy/layout problem, separate
from the 20 first-frame assertions. No shortening has yet been implemented.

Proposed button labels in both designs and their connected dialogs:

| Action | English | Czech | Spanish | Russian |
| --- | --- | --- | --- | --- |
| Start | Start | Spustit | Iniciar | Запустить |
| Cancel | Cancel | Zrušit | Cancelar | Отмена |
| Load | Load | Načíst | Cargar | Загрузить |
| Stop | Stop | Zastavit | Detener | Остановить |
| Check | Check | Ověřit | Comprobar | Проверить |

Titles and introductory text retain I2P, scope, consequences and warnings. Check
still means checking stop completion, not restarting a router. Remove ellipses
from buttons. Keep descriptive dialog titles: Zorro currently reuses its Stop
button resource as a title, so bind that title to the existing title resource.
Audit shared `load_page` consumers in Tor waiting UI, Guide and archive-child
confirmation; update references to the actual short labels without losing meaning.
Keep the separately user-approved Viewer dock wording; do not globally replace
unrelated Load/reload resources. If a translated word still does not fit, use a
responsive centered/full-width arrangement, not smaller text or a broken word.

The follow-up implementation should therefore be one small combined batch: Names
presentation sequencing plus tests, I2P test correction, and these scoped button
labels/context references. There is no need for two separate design loops.

## Evidence and limits

Ignored evidence root: `.scratch/p058-p059-investigation-20261102/`.

- `diagnostic-current`: original dispatch trace. Its first global-visible-rectangle
  reachability probe was invalid because the manually measured host root's parent
  was not laid out. That probe failure is discarded, not attributed to the app.
- `diagnostic-settled-input`: complete 64 Names cells and 768 I2P cells; the original
  16/20 failure groups remain, plus successful relative reachability checks.
- `diagnostic-baseline-i2p`: same 20 outcomes with original resources, 768 cells.
- `diagnostic-causal-controls`: Names64 passes after the offset control; I2P768
  retains the same20 while endpoint/text/status checks pass with fresh-viewer inputs.
- `causal-sources/` and `causal-compiled-scene-source.java`: reconstructed source
  matching the recorded causal-run input SHA-256
  `fbb2b988f4aed29dc9d0e56bc58c1064553891d43d045b6d2a93c6898e8fd271`.
  The compiled run used eight scenes; a later two-scene diagnostic edit was not
  part of that run. Counts here use the actual XML and stdout, not that later file.
- `restored-no-fixes`: ordinary debug/test APK assembly, lint and test-source
  compilation pass after exact source restoration and overlay removal.

Main and the investigation worktree's 1,435 source/test files match the integrated
P-057 source. The earlier concern about a diagnostic edit in main was a worktree
identification error; hash checks confirm main stayed unchanged. No actual fix is
implemented. Implementation and device confirmation remain future work.

## Independent review

Fresh-context Astra/high review `/root/p058_p059_investigation_review` returned
REWORK for one proposal overgeneralization: treating every Load explanation as
secondary would include actual refusal causes. The source branches at
`I2pVisitActivity.render`/`causeReason` and SPEC compact-reason requirements confirm
the finding. The proposal above is now limited to measured waiting cases and adds
a negative refusal/terminal regression. No app/test fix was made. The same independent Astra/high reviewer rechecked
the correction and returned **APPROVE for the investigation report and proposal**.
This does not approve unimplemented fixes, physical input or runtime behavior.
