# P-058/P-059 implementation and verification

2026-11-02. Base `9e708f1`; isolated branch `codex/p058-p059-investigation`.
**Independent review: APPROVE. Integrated into local main; both tickets done.**
The user authorized local integration and completion. C01 stays
deferred. No network testing, push or release. No product-SPEC amendment was made.

## Implemented changes

- Names positions each exact new review before retained reading can advance.
  Candidate/epoch fencing rejects stale callbacks. Its heading receives input
  focus, the editing keyboard closes, and installed TalkBack receives heading
  focus after layout. New candidates start unread; scrolling back retains reading.
- Both designs' compact/wide editing fields have bounded, scrollable viewports:
  name up to three lines; Destination/source note up to five, reduced to at least
  two whole lines in short windows. Full values, selection and admission remain.
  In-field scrolling hands over to the page at an edge. Fonts are not reduced.
- The reading gate measures full semantic content, excluding only decorative
  trailing well padding. Hidden data remains gated. Empty-source markers are
  keyboard-reachable and remain nonselectable. Cancel never waits for reading.
- Specific I2P refusal causes appear before duplicate status content. Waiting
  guidance remains completely scrollable. Action bars measure whole words at
  incoming widths in both designs and compact/wide layouts.
- Names and I2P actions use short contextual captions in all four languages.
  Expanded Details says and announces Hide; collapsed state announces Network
  details. Complete warning text, confirmation and routing controls remain.

Accepted mappings, persistence, exact decision ownership, route/consent controls
and all app capabilities remain. These are bounded presentation corrections.

## Verification

Raw commands, source/artifact hashes, JUnit, negative controls and phone records
remain under `.scratch/p058-p059-fix-20261102/` at the main project root.

| Check | Actual outcome and limits |
|---|---|
| Focused host regressions | Passing I2P scene/first-measure matrix, four-language captions and specific causes, Names initial focus/reading/reset/recreation, full bounded values, in-field scrolling and edge handoff. The content-boundary control fails before correction and passes afterward; data still below view remains gated. |
| Debug assembly, lint and test-source compilation | Passed for recorded snapshots. Final caption/metadata-only APK assembly and lint also passed. Ordinary JVM tasks in the final two native builds were UP-TO-DATE, not fresh full-suite execution. |
| API30 native | Both selected methods pass, zero failures/errors/skips; both designs at normal/200% text, IME-before/after, review entry, touch/keyboard/accessibility reading, retained reading/new-candidate reset/recreation, Cancel/no-write and offline I2P presentation. |
| API36 native | Both selected methods pass with zero failures/errors/skips. Production source matches API30; only test swipe coordinates differ to avoid the system Overview gesture. |
| Nokia/API34 installed TalkBack at200% | Names Replace heading is visible/announced and Cancel returns to editing in both designs. I2P notice/disabled controls and Details→Hide are clear/reachable; the I2P screen remains open in both designs. |
| Restoration | Personal app APK and synthetic accepted-store hashes unchanged. Original font1.15 and TalkBack-off restored. Other accessibility services and volume preserved; only the isolated test app stopped. |

Names human observations use APK `34025714…`. Final I2P uses `389140de…`.
Between them, only Viewer captions/accessibility metadata changed. The intermediate
resource-only artifact has identical DEX to Names' artifact; the final Java delta
changes classes4.dex by76 uncompressed bytes. Do not apply the intermediate DEX
comparison to the final artifact. Native API30/36 results precede that tiny final
Viewer delta; its validation consists of source review, final assembly/lint,
expanded/collapsed actual nodes and the targeted installed-TalkBack observations.

Clear's initial report of returning to Cleaning on an unidentified closing action
is preserved. Direct checks of Hide and Close details both retained the I2P
Activity. The named Hide human retry also retained it. The earlier control is
unknown; no collapse defect or particular earlier action is inferred.

## Independent review and qualifications

Reviewer `/root/p058_p059_fix_review`, fresh-context `gpt-6-astra`, high effort.
The [final report](implementation-review-human-closure.md) retains its earlier
BLOCKED chronology and appends the final overall **APPROVE**. V1 required runtime
and human evidence is closed; V2's test-masking defect is corrected and verified.
No concrete rework finding or required validation gate remains for this scope.

The [automated review](implementation-review-final-automated.md), reviews01–05
and [complete history](implementation-history.md) preserve failed controls and
corrections. These include the preclosed-IME masking error, native line-box versus
actual-glyph false positive, decorative-padding gate defect, uninstrumented fast
Cancel failure of unknown exact event cause, and system Overview test gesture.
No failed run is relabelled as a pass.

This does not establish a renewed app-wide text audit, universal AAA/all-device
accessibility, network/privacy containment or C01 performance resolution.
Local integration and preservation checks are in [the integration record](../P-058-P-059-local-integration.md).
