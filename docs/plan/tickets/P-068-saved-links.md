---
id: P-068
title: Bring the approved Saved links screens onto current main
status: done
kind: feature
blocked_by: []
spec_refs: [D-1, D-2, D-3]
design_refs: [Saved design decisions, Zorro Dark speech bubbles]
---

# P-068: Bring the approved Saved links screens onto current main

## Problem and evidence

Local main still has the earlier list, bookmark editor and transfer
presentation. The approved designs keep those tools in separate screens,
with a multi-select Topics dropdown, required editor fields before optional
details, and distinct Import and Export states. The preserved Saved port
contains the round-three corrections and an 86-path source pin against
`a7bb46b`. Its host evidence applies to that snapshot. See the canonical
local evidence under `.scratch/saved-native-20261115/review-round3/correction/`.

## Approach and boundaries

Port the pinned Saved Activities, resources and tests onto `edd229a`.
The historical snapshot includes an unrelated shared appearance-activation
change. Current main owns that lifecycle and navigation. Carry the Saved
changes with current main's shared appearance behavior and verify that
the Saved commands still reach their original destinations.

List queries use the existing database access and preserve exact topic
membership. The editor keeps original identity, draft, atomic
save/replace/delete and separate Copy/Visit ownership. The transfer
Activity presents stages from the existing coordinator, provider staging,
codec and transaction owners. The new theme rule applies the selected
light gray, dark ink and tan outline to neutral Zorro Dark Saved speech.
The Export Ready provider warning uses the Zorro warning palette and appears
below the File panel, as requested. The Saved list Topics dropdown uses a
solid theme surface on its window. The closed Clear Topics button uses that
surface in the phone and single-pane fallback layouts. Round four found
the missing tint in the two-pane resource. Keep approved artwork and exact copy.
The port changes no SPEC, schema, route, consent, provider or file-format
contract.

The earlier bookmark import selection worktree provides compact
reachability evidence and a source test. Its production layout has since
been composed into the Saved design. Reconcile the earlier assertions with
the current import view, including real first/last touch, selection counts,
exact subset import and cancellation before writes.

## Implementation and test plan

1. Verify the 86-path snapshot and inventory the chosen delta against main.
   Preserve current shared appearance and wide navigation. Reconcile historical
   tests with their latest applicable production entry points.
2. Use the existing Saved speech renderer for the neutral color update.
   Preserve semantic roles at list storage error, invalid editor feedback,
   active transfer failure, lost feedback and cloud-provider warnings.
3. Build the combined source. Run focused Saved, editor, codec and transfer
   checks plus debug lint. Capture actual Android views in both skins at
   100% and 200%, including import selection, export readiness, lost export,
   the filter and record menus, and Clear's editable Topic control.
4. Obtain approval of the resulting UI. Exercise touches, keyboard, editing,
   storage refusals and exact transfer results on the supported API 30 and
   current Android cells. Complete the pending installed TalkBack check on a
   suitable device. Collect results before consolidating corrections.
5. Perform the brief implementer check, submit the exact full candidate for
   the authorized independent review, and integrate locally after approval.

## Acceptance

- [x] Populated, empty, filtered and storage-failure lists preserve exact
  membership, focus, retry, sorting and existing actions in both skins.
- [x] Add/Edit preserves draft, validation, optional fields, conflicts and
  original-key operations. Copy and Visit use the exact visible URL.
- [x] Import shows all six classifications and the unknown-field count.
  First and last candidate rows, Apply and Cancel are reachable at 200%.
  Only the selected new rows commit. Cancellation and reanalysis never replay.
- [x] Export reports preparation, destination selection, success after a
  completed write, and honest delayed, failed and lost-result states.
- [x] Both skins and font scales have approved actual renders. Neutral Zorro
  Dark speech follows the selected colors. Existing failure and warning
  treatments, original geometry, artwork, wider navigation and readable
  48 dp targets are verified in their applicable states.
- [x] Required runtime and accessibility evidence, independent review and
  local integration are complete.

## Verification

The port is based on `edd229ac13b00f48e00a9867de1272920f7a9338`.
All 86 paths in the historical correction pin were verified. The port kept
current main's shared Appearance Activity and used the current design
rules. Eight locale resource files were restored from the same historical
worktree to resolve the Saved layout's string references.

Using JDK 25 and the local SDK 37.2 r02 overlay, debug assembly,
instrumentation APK assembly, debug lint and 19 focused host methods
passed on the preview candidate. The host checks cover the actual editor,
approved Saved states, bounded editor drag and the 50- and 100-row import
preview's scroll and selection behavior. The preceding version also passed
52 other selected host methods before the compact editor correction.

The render gallery compares 24 phone states with current main at 100%
and 200%, with a separate matrix of 748 native Android view renders.
Pixels verify the light-gray neutral Zorro Dark fill and the separate
warning treatment. The editor footer joins the form's scroll on short
large-text windows in both skins, so the fields and actions stay reachable.
The preview manifest, focused build logs and candidate source and APK pins
are retained with the gallery and worktree scratch evidence.

The prior APK pair passed eight offline Android instrumentation methods at
each of 100% and 200% on API 30 x86_64 with 4 KiB pages. The import traversal
covered both skins and four languages. The run also checked picker rotation,
transfer provider results, editor conflict and original-key delete, and
storage refusal. Its sealed artifacts and receipts are retained under
`.scratch/saved-port/before-followup-apks/` and `.scratch/local-test-TUZmWmIC/`.

The rebase confirmed that Saved already shared canonical local main
`edd229a`. The follow-up debug and instrumentation APKs assembled. The
two focused host render matrices passed in four languages, both skins,
both appearances, and both text scales. They checked the exact warning
palette and order, the scrolled 200% warning, and the solid Topics window
with its selected checkboxes. Debug lint completed with zero errors, and
the focused import-URL swipe regression passed. The revised gallery
contains 756 captures, including eight extra scrolled states. All
differences in the earlier captures are in Export Ready or Topics.
The full transfer geometry matrix passed in isolation, with 528 planned
cells and six tall import renders. Its earlier incorrect clipping
assertion now verifies the existing bounded scroll behavior for long
import URLs. See `.scratch/saved-port/host-geometry-only.log`.

The candidate before the Clear Topics button change passed 64 selected host
tests in three resource-limited batches. This includes the original Saved and transfer regression
selection, the presentation matrix, the editor checks and the import
selection scale checks. The per-batch XML is under
`.scratch/saved-port/final-host-{regressions,presentation,editor}/`.

The adjusted APK passed all eight offline instrumentation methods at both
100% and 200% on API 36 x86_64 with 4 KiB pages. Both import traversals
completed all eight skin and language cells. The run used the pinned app
and instrumentation APKs and retired the read-only emulator after
restoring display settings. See `.scratch/local-test-fEqxLTgL/`.

The adjusted API 30 run passed all eight instrumentation methods at both
font scales, including all eight localized imports per scale. The
read-only guest retired after cleanup. Its runner reported exit 1 because
Android exposed the default `1.0` after deleting an originally absent
font-scale setting. See `.scratch/local-test-wKuXG6ji/`.

Installed TalkBack 16.0.0.738667889 passed in Czech at 200%, in Clear
Light and Zorro Dark, on the same pinned app APK. The diagnostic
instrumentation confirmed 19 acknowledged physical single taps for
exploration and 14 hardware double taps for activation. It checked
Topics selection and dismissal, the Delete confirmation and Cancel,
and import checkbox selection and cancellation with the database
untouched. Focus returned to the original Topics and Delete controls in
both skins. The read-only guest restored accessibility and display
settings before retirement. See `.scratch/local-test-Hpvt3eW8/`.
The earlier automation-directed focus attempts and their observer
failures are retained in `.scratch/local-test-Y7kPMOor/` and
`.scratch/local-test-liRNTySp/`. C01 remains deferred.

The compact keyboard probe used the same pinned app APK at 320 × 480 dp
nominal size and Czech 200%. On API 36 both skins kept Save and Delete
reachable above the system keyboard. On API 30 Clear reached both
controls with the keyboard open. Zorro's open keyboard left 112 px of
editor viewport for the 173 px Delete control. Back dismissed the
keyboard and both complete touch targets then became reachable. Both
skins kept the typed draft and the original stored record. The probes
restored the display overrides before guest shutdown. The API 30
instrumentation passed and its runner repeated the exact font-setting
representation warning. See `.scratch/local-test-cPGN0df5/`,
`.scratch/local-test-DvIDyNRJ/`, and `.scratch/local-test-IxF4XVFr/`.

The closed Clear Topics button now uses the popup surface color in the
phone and single-pane fallback layouts. Debug and instrumentation APK assembly, lint
with zero errors, the list and editor render matrix, the original functional
multiselect and No topic regression, and the sort/state check passed on
the updated source. The Clear Light before/after renders at 100% and 200%
show the white fill and localize the pixel differences to the closed
button. The published list and open Topics renders were refreshed.
The device and TalkBack receipts above belong to the pre-tint APK.

## Review and completion

The historical grouped round-three review returned REWORK before the
preserved corrections. On 2026-11-28 the owner approved the updated
previews and authorized independent review round four.

### Round 4 · REWORK · 2026-11-28

Fresh-context Astra 6.2 (`gpt-6.2-astra`), high reasoning,
`/root/p068_round4`, reviewed base `edd229ac13b00f48e00a9867de1272920f7a9338`
and candidate tree `70e31397be10c978cb7ab4cc04a04ffcb360ca6a`.
The complete patch SHA-256 is
`269712f2cd5dd95fea6cc09e166c152ef7e26dbf62ce1892047b2cdcdbfe84a9`.
The report accounts for all 98 paths. It inspected 38 directly and
applied matching round-three evidence with current integration checks
for 60. The full report is in `.scratch/saved-port/review-round-four/report.md`,
with SHA-256 `2d6b535e58a39f7b08a0337f001c453f5aa701f9968e8bf7307b28d6a68ccb10`.

Round four reported four P2 findings.

1. The Clear `layout-w600dp/address_book_activity.xml` still inherits
   the page-colored Topics button. Verify the actual two-pane screen
   and the fallback in both appearances.
2. Deleting the final bookmark while Search is active leaves stale
   Topics choices. Verify empty and subsequently repopulated choices
   in both skins, including No topic and Search focus.
3. A second recreation loses the unknown-outcome warning after a
   missing transfer session. Verify the Import and Export messages
   through two recreations and explicit new action, with no replay.
4. The opt-in wide-list regression stops at assertions for the old
   chips and toolbar. Restore coverage through the current selection
   and commands, including exact clipboard, Visit, editor identity
   and Delete assertions.

Installed TalkBack evidence covers selection, activation and return
focus. Status-announcement evidence remains open for first and repeated
search misses, a return to a match and subsequent miss, and Zorro
storage-read failure. The review records this as missing evidence.
Correction and verification precede any separately authorized fifth
round. Local integration follows an approval verdict.

### Corrections after round 4

Clear now uses the opaque Topics surface in the retained two-pane list
as well as in the single-pane list. A successful empty topics read clears
the cached choices before the filtered list is rendered. The saved
transfer state carries the unknown-outcome notice through later
recreations of the idle replacement session. Explicit Import or Export
clears it.

The API 36 device checks passed last-bookmark deletion during Search,
hidden stale choices and a newly added topic in both skins. The
missing-owner fixture passed two recreations for each original
operation, including the visible and accessible warning, zero picker
or provider replay, and one picker after a new explicit action.
The fixture simulates an absent coordinator owner.

Installed TalkBack 16.0.0.738667889 at Czech 200% submitted the no-match
heading and skin-specific guidance on the first miss and the next miss
after a match in Clear Light and Zorro Dark. The intermediate unmatched
edit produced no repeat. Search retained input and TalkBack focus
through the match and miss sequence. On the Zorro read failure, TalkBack
submitted the heading and recovery guidance once and its focus moved
to Back when Search was hidden. The offline diagnostic TTS engine
recorded the utterance text submitted by TalkBack. Settings were
restored and the guest stopped. Device receipts are in
`.scratch/local-test-Q8n5OFEh/`.

The targeted host checks passed for Topics membership, both responsive
Clear layouts in light and dark, repeated search status, interrupted
transfer, and the live record menus. The wide Clear regression selects
a different record before checking exact Copy and Visit URLs, original
Edit identity, and the Delete confirmation and refusal path. At
900 × 800 dp, 200% uses the single-pane fallback. At 1200 × 800 dp,
both font scales retain two panes. The closed Topics fill and its
popup use white in Clear Light and #1B1C20 in Clear Dark. The preview
checksums and sampled pixels are recorded in
`.scratch/saved-port/round-four-corrections/wide-preview-manifest.json`.

### Round 5 · REWORK · 2026-11-28

The owner approved the corrected wide Clear previews and authorized round 5.
Fresh-context Astra 6.2 (`gpt-6.2-astra`), high reasoning,
`/root/p068_round5`, reviewed candidate tree
`3a11f9aaf7ab2311f6797035b00ff57f73a864b5` on base `edd229ac13b00f48e00a9867de1272920f7a9338`.
The full binary patch SHA-256 is
`17c74f57b1505960cf4fa1ebabda36576fffb415a2572fa82ae02fec75d976b6`.
The report accounts for all 98 paths: nine revised paths and 89
hash-matched paths with current interaction checks. The complete report is
`.scratch/saved-port/review-round-five/report.md`, SHA-256
`9902e432177b6977ad518dc945b46a1ec8adbd9c0ce4e84360726a69f834ebf9`.

The reviewer closed all four round-four findings and accepted the
installed TalkBack status-announcement and focus evidence. One P2
remains in `ActualSavedPopulatedHostTest.java`. Five discoverable tests
still expect the previous toolbar, topic chips or status copy. These
expectations cut off checks that still matter: Retry under persistent
storage failure and recovery, the live Add and Transfer entries after
recovery, the wide Zorro transfer-card click and the responsive fallback.
The five methods were inspected in source. Round 5 did not rerun them.
The corrected wide Clear record-action test has a separate passing receipt.

The product acceptance and earlier four corrections still apply. The
review traced the new blocker to test entry points on live production
flows. Retain the production behavior and update the affected tests to
use the displayed Retry, current Saved commands and Topics dropdown.
Use the actual wide Zorro card and the overflow on single-pane fallback.
Run all five affected methods and the full `ActualSavedPopulatedHostTest`
class to catch neighboring assertions for the same retired controls.
Corrections and any further independent round remain subject to the
owner's next authorization.

### Round 6 · APPROVE · 2026-11-28

The owner authorized the test-only correction, the full Saved list host
class and independent round six. Fresh-context Astra 6.2
(`gpt-6.2-astra`), high reasoning, `/root/p068_round6`, reviewed
tree `9030092d1bb3aad698b4de98f11314f33b6aaa26`
on base `edd229ac13b00f48e00a9867de1272920f7a9338`.
The full binary patch SHA-256 is
`3644b4ea2889d978bd8dd73a1e1482461586b1ac39ad9e19bdb5892eba0ab9a6`.
The review directly checked the host class and prior verdict entry and
carried forward applicable evidence with current interaction checks on
the other 96 paths. The full report is
`.scratch/saved-port/review-round-six/report.md`, SHA-256
`10544f46bd2309b100f1b99d8f7b84f652c1babfcdb9b6e205a2d2e159913601`.

The five affected tests now use the displayed Retry, Saved menu, Topics
checkboxes and wide Zorro transfer card. The full
`ActualSavedPopulatedHostTest` class passed all 11 methods with no
failures, errors or skips. The receipt is
`.scratch/saved-port/review-round-six/full-host.xml`, SHA-256
`6871f909e662529e9cf4175ad0cfba57086dc633527297550bcd344041a52b37`.
App source, resources and APK digests match the round-five candidate.

Round six closed the sole round-five P2. No review findings or required
review checks remain. At the time of the verdict, local integration was pending.

## Local integration

The owner authorized merging P-068 into local main on 2026-11-28.
This integration applies the round-six approved source and tests on
top of `edd229ac13b00f48e00a9867de1272920f7a9338`. The ticket records
completion and the planning index lists P-068 as completed.

The final Saved list host class passed all 11 tests. The reviewed
Android and installed TalkBack receipts apply to the source-matched
app artifacts at the scopes recorded above. The integration verifies
every app source, resource and test path against the approved review
tree. Integration receipts are in the Saved worktree's
`.scratch/saved-port/integration/`.
