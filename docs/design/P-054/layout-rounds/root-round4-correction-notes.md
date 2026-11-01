# Root round4 implementation correction notes

These are a brief implementer check during the unfinished adjustment, not another
independent review or scored round. The user authorized three additional whole-
batch rounds4–6. Sonnet's source-only continuation was solely a shared-host-slot
measure; that slot is now explicitly RELEASED. Finish round4 implementation and
source-matched checks before submitting to Opus4.

## Entry mapping still needs an actual selection command

Current `Rows.sendKeptGuide()` merely shows a Toast and scrolls position1. This is
not the assigned explicit kept-item selection/review entry. The original
`PrivateLibrarySession.open(selected)` accepts an explicitly chosen kept item
from LIBRARY and performs the real review into POST/RAW; the unchanged reviewed
screen then offers Send. Use a real explicit chooser/navigation through those
existing commands, preserving actual item identity and admission. Never auto-
select/send, bypass review/raw readiness or clear an unrelated pending decision.
Empty state must have its real reason. E Receive-setup -> Send navigation likewise
currently leaves to LIBRARY and shows a hint; it can reuse the explicit selection
entry. A disabled opposite direction with the real pending-review reason remains
acceptable where a safe navigation cannot preserve that decision.

## Body allocation must be relative to available space and actual state

The current provisional `syncBodyBudget()` still changes an absolute screen
Guideline between45% and78%, based on WebView visibility. The notices are bounded
by that guide, while the taskbar is independently bottom-pinned. At480dp height
and a roughly200dp two-row dock, a78% guide can extend below the dock's top. Moving
pills inside the scroller helps but does not prove non-overlap or usable page/body
space. `isImport` also always chooses45%, including reader/recovery states.

Complete the reassessed state/viewport contract before calling this corrected:
respect the real available body between header and dock, distinguish ready-page
from blocked/recovery/I2P content, make full warnings/recovery visibly scrollable,
and preserve the exact original WebView and authority callbacks. A changed
percentage without full-scene production-bound geometry evidence is the same
unproven assumption as round3. Check320x480/200% in all locales, full I2P, blocked,
archive recovery and page-ready. Test actual bounds/scroll reachability against the
dock and body, not just screenshot counts or component text fit. Prefer a shared
production presenter/binder if the native Activity cannot start on the host;
fixtures must exercise that same binding, never grant native readiness.

## Evidence before final handoff

The previous5 XML trailing-whitespace lines were still present at source freeze;
resolve formatting in the authorized adjustment. Complete all previous Opus3
findings, including source/actual render gaps, consent hierarchy, actual severity
pills/host title/status grammar, populated Saved/overflow, full I2P and Limits/
Names replace. Preserve tests' real privacy/action assertions. No runtime,
emulator, phone, ADB, final Astra or integration is authorized by this note.

## Final harness correction check to retain before submission

The draft `ActualViewerSceneHostTest` currently skips every non-visible dock item
with a comment about local snapshots. Make that exception explicit to the
ARCHIVE_RECOVERY scenario and its actual online-only commands; other scenarios
should fail if required dock commands disappear. Also remove the tautological
label assertion `lineWidth <= width || shown.length() > 0`: a nonempty clipped
line must not pass. Assert genuine text layout/ellipsis/scroll reachability.
For recovery actions, verify that scrolling can expose the whole usable target
inside the scroller/dock bounds, rather than only that its un-clipped local size
is48dp. These are test-correction requirements, not permission to remove controls
or weaken a failure. This note is an implementer correction, not another scored
review. Preserve failed probe evidence under distinct filenames; don't overwrite
all attempts as scene1.

## Intermediate scene2 pixels expose a missing bounds assertion

Root viewed the actual intermediate scene2 files (not final acceptance):
- `app/build/actual-viewer-scene-renders/clear-light-en-phone-tor_blocked.png`
  draws only a thin bottom-bar strip; all four dock controls are absent from the
  pixels, despite the test's local-size checks passing. Check the bar wrapper's
  measured/drawn height and every dock descendant's global vertical bounds/clipping.
  Local target width/height and `item.getRight() <= w` cannot prove actual visible
  controls. Assert the complete dock target is contained by its actual ancestors
  and viewport, not merely measured large outside a clipping parent. Diagnose the
  real layout/draw cause before changing a test; do not hide/remove the dock or
  label a broken fixture as corrected production.
- `zorro-light-ru-compact320x480-font200-page_ready_tor.png` still has an Inspect
  badge covering the icon and severely broken compact task labels. The previously
  assigned badge/full-label problem remains visible; hyphenation alone is not
  evidence of the intended compact composition. Compare against the actual
  original E final design and preserve full usable labels/destination/warnings.

The full-scene test pass is therefore functional geometry evidence in its exact
current scope, not proof that these designs are visually accepted. New source
edits after scene2 will require fresh host/render evidence after the shared-host
slot returns. Keep these intermediate images/reports for comparison.

## Root host-label assertion correction during the second slot

The source-only handoff2 adds a raw-source-character check for automatic
hyphenation. That check is invalid: the current Russian compact PNG visibly
draws a hyphen in `Перезагрузить`, while the localized source string contains
none. Android layout-generated hyphens are not inserted into `getText()`, so
`getLineEnd()` indexing the source cannot prove their presence. The pinned
SDK37.1 public Layout API also exposes no per-line end-hyphen query.

Root replaced that false-positive test with actual complete-text coverage,
maximum-line, vertical glyph-bounds, no-ellipsis and horizontal-bounds assertions.
No production layout/style changed, and the full dock/scroll target tests remain
strict. Natural-language hyphen quality and badge overlap still require the
independent review of final current pixels; they are not waived or declared
fixed. This test-only edit is uncompiled/unrun until the shared slot returns.
Root also cleaned21 whitespace-only XML lines; XML parsing and diff whitespace
checks pass, with no content/layout semantics changed.

Further pixel counterexamples to locate that dock problem: the same scene2
`clear-light-en-phone-page_ready_tor.png` draws all four dock controls, while
`clear-light-en-phone-tor_blocked.png` draws only the thin strip. The compact
Russian B blocked scene does draw its two-row dock. Diagnose the state/measurement/
ancestor-clipping difference, including whether the detached host root has
finished the required layout passes; do not infer from a local child size that
those pixels are present. A genuine fixture settlement correction is acceptable
with the strict visible-bounds and actual image comparison retained.
