# P-058/P-059 implementation and verification

2026-11-02. Base: `9e708f1`. Branch: `codex/p058-p059-investigation`.
Implementation was authorized after the [investigation](findings.md).
C01 remains deferred. No network testing, push, release or main integration.

## Changes

- Names arms its remembered reading gate only after the exact new review has
  completed initial layout and positioning. Old editor offsets and stale Edit
  callbacks cannot count as reading. Scrolling back after reading remains valid.
  A different candidate starts unread. Cancel and explicit acceptance remain.
- I2P Connecting/Limit tests now distinguish the current visible state from
  complete waiting guidance reachable by scrolling at large text. Normal-text
  first-frame expectations remain. No actual refusal is exempted.
- Specific I2P causes appear ahead of duplicate status content, in the existing
  scroll window. Both layout hierarchies retain all original text and controls.
  Priority reverses when the specific cause clears. No route or readiness owner
  changes; no warning is discarded or moved behind Details.
- I2P actions and confirmations use one word in English, Czech, Spanish and
  Russian. Headings and introductions keep the context. The shared Load caption
  also updates its existing Tor/Guide/archive-child references. The independently
  approved Viewer dock Load/Carga resources are unchanged.
- An I2P action row stacks at full width if its complete words cannot fit side
  by side. The bar resolves incoming width during measurement and reconciles
  newly pinned children even when orientation is unchanged. All four main/wide
  Clear/Zorro layouts use this bar. No further font-size reduction is introduced.
- Names Setup, Create and Add captions are one word in all four languages. Setup
  has a dedicated caption resource; its longer existing status remains unchanged.
  Both main/wide layouts retain their existing actions and explicit confirmations.

## Evidence

Ignored raw commands, source hashes, JUnit XML and logs are retained in
`.scratch/p058-p059-fix-20261102/` at the main project root. Runs use the checked-in
wrapper, JDK25 and cached SDK36 Robolectric native graphics, with `--offline`,
one Gradle worker and one test process at a time.

- `first-regressions`: Names gate 3 and dialog 1 pass; refusal visibility test fails
  before the priority correction. Preserve this failing control.
- `targeted-corrected`: Names 3 and dialogs 1 pass; checks expose a Russian compact
  word break and a Czech compact cause displaced by the status band.
- `specific-reason-priority`: Clear cases pass; Russian compact Zorro still fails
  because its relocated status band sits outside the notice-card wrapper.
- `reason-both-skins`: both selected methods pass: all 768 I2P scene cells and
  192 specific-refusal cases. Scenes cover four locales, two skins/modes and
  normal/130%/150%/200%/compact/wide profiles. Refusal cases cover mapping missing,
  route conflict, connection failure and session limit at normal/200%/compact200%.

- `names-core-final`: all 4 selected regressions pass: exact owner writes,
  recreation, inherited offsets/stale callbacks and intermediate/short windows.
- `state-adjacent-final`: all 26 selected methods pass: priority reversal and
  idempotence, the unprioritized negative control, Guide copy, large-text Viewer
  scenes, and all 23 naming-session unit regressions.
- `final-validation`: assembly, instrumentation APK build, lint and unit-test
  compilation finished; the later test process ended with 143 without a final
  result. That run is incomplete, not counted as a test pass. Completed selected
  methods were rerun in smaller groups above and in the final copy/build run.

- `final-copy-build`: debug APK and test APK assembly, Android-test and JVM test
  source compilation, and lint pass (zero errors; 1,166 project warnings). All 3
  selected methods pass: Names add/delete/first-use/invalid-state matrix, Guide
  format/copy checks and the large-text Viewer scene matrix, after all eight
  explanatory Load references were corrected in the four languages.

- `names-navigation-final`: the race regression passes all 6 combinations of
  settled/unsettled Edit navigation and programmatic/keyboard/accessibility
  review scrolling. Android Page Down and accessibility scroll actions open the
  gate; inherited layout does not. JVM test sources compile successfully.

Implementer correction check: inspected the full production diff and connected
string references; verified explicit acceptance/cancellation and the existing
controller-derived route/consent flags remain. XML parsing, one-word captions in
all four locales and `git diff --check` pass. No SPEC content changed.
## Independent review and runtime closure

Fresh independent Astra/high reviewer `/root/p058_p059_fix_review` returned
**BLOCKED**, with no confirmed changed-code defect. [Actual report](implementation-review-01.md).
The retained gate is real Android frame/IME/keyboard and installed-TalkBack
traversal on the minimum/current cells. Host actions do not close that gate.

The focused native checks use an opt-in Android-test class excluded from ordinary
suites by the existing isolated-probe marker. Names uses a fresh temporary naming
namespace under no-backup storage, with the original Android backend and unused
owner restoration; reviews are cancelled without writes. The I2P check refuses an
unsupported port before any Start/Load and also draws controlled waiting inputs.
Neither starts a router or requests a page. Guests are read-only, with airplane
mode enabled and Wi-Fi/data disabled. The guarded runner keeps its original
resource/ownership/health/no-skips checks; a scratch copy only sets its absolute
worktree root, adds Gradle `--offline`, and forwards the two probe arguments for
the exact matching owned guest and class.

Native control runs remain preserved. The first attempt failed the canonical-path
artifact guard through a symlinked cache; the original cache is now used. The next
invocation was rejected for absent opt-in arguments. Neither is a runtime pass.
The measured run found a real Zorro normal-text Start wrap: 140px available versus
78.81272px text plus 64px compound padding (142.81272px needed). The existing
whole-word fit decision now covers all I2P bars, preserving two-up rows when they
fit and stacking only when necessary. No extra shrinking. The Names harness also
corrected a cache-group mismatch and an invalid ScrollTo on pinned Cancel;
production storage and control guards were unchanged.

`native-width-host-final` passes all 3 selected methods: 768 scene cells, 256
specific-refusal cells (now including 320×480 normal text and whole action words),
and reversible/idempotent priority with a negative control. Native runs and the
required independent verification of this correction are pending. Installed
TalkBack remains a manual gate.
Host geometry and synthetic owner fixtures do not establish physical TalkBack,
keyboard gestures, native router readiness, network behavior or all-device support.

The native Names method passed on API36 in `native-36-settled`: both skins at
normal/200% text, real IME, touch, injected keyboard events, native accessibility
scroll actions, retained reading, new review reset, recreation and unchanged
accepted bytes after Cancel. This remains distinct from installed TalkBack.
The ordinary JVM phase also passed 1,295 tests with no failures/errors/skips.

I2P's remaining width problem was traced to child ownership: `pinI2pActions` adds
horizontal weighted children even when the bar is already vertical; the old
orientation-equality return skipped their parameters. `vertical-child-control`
fails exactly with expected MATCH_PARENT(-1), actual 0. The helper now reconciles
each child's width/weight, conditionally, independently of orientation. Stable
children do not request a new layout. Final broader/native checks are pending.

## Current closure status

These later runs supersede the earlier pending statements only for their stated
source and scope. Earlier failures remain retained as controls.

- `final-caption-qualified`: all 3 selected host methods pass. Names command
  captions are checked in the four locales and both layout qualifiers; the
  specific-refusal method covers 320 cases, including unsupported URL, all four
  locales, normal/200% text, both designs and light/dark.
- `final-qualified-measure`: both selected methods pass: all 768 I2P scene cells
  and first-measure width changes in both compact/wide layouts and both designs.
- `final-responsive-host`: 6 selected methods pass at its recorded source snapshot,
  including reason priority, child parameters and adjacent large-text Viewer.
- `native-36-short-lead`: selected I2P native method passes for both designs at
  normal/200% text. This predates the final paragraph separation and Names captions.
- `native-30-space`: both selected methods fail. Clear's reason lead exceeds the
  viewport by 2px; the Names test's injected keyboard sequence fails to reach the
  end and the reading gate correctly remains closed. These are not passing results.
- `native-30-paragraph-down`: blocked before guest launch by the attached-phone
  ownership guard. The revised lead and keyboard traversal remain to be tested
  on API30 after the manual phone check and disconnection.
- Manual installed-TalkBack checking on an isolated Nokia API34 application is
  in progress. It uses synthetic mappings only and preserves the personal install.
- Independent review 02 is checking the current executable snapshot, including
  the new measurement widget and native test. Its actual verdict is pending.

The P-057 app-wide completion claim was overstated: this follow-up found missed
command captions and qualified layouts. These scoped fixes and checks do not
constitute a renewed app-wide audit or an all-device/accessibility certification.
No main integration, network test, push or release has occurred. C01 stays deferred.

### Manual Clear transition correction

The Nokia API34 installed-TalkBack check at 200% text did not pass: Replace
opened on the editing view, after which the user scrolled trying to find the
review. The user explicitly clarified that sequence. No mapping bytes changed.
The post-action dump alone showed the bottom draft; it did not establish the
initial scroll history without this clarification.

A new host regression activates Replace through its accessibility action with
the service enabled and the old command focused. `ax-review-focus-control` fails
because the review heading never receives accessibility focus. The correction
moves accessibility focus to the exact current candidate's heading after layout
and initial positioning, for active touch exploration only. It does not accept a
mapping, omit identities, or change the reading gate.

`ax-review-focus-corrected` passes both selected methods: the new transition
regression (both designs, normal/200% text) and the six retained navigation/race
cases. Corrected Nokia behavior, native min/current checks and independent
review of this executable correction remain pending. This is not yet a device fix
claim. TalkBack was paused while preparing the isolated update; the personal
installation and synthetic accepted-store hash remain unchanged.

### Corrected editor and review ownership

The accessibility-focus-only retry also failed on the Nokia. The user still saw
an editing field filling the screen, not a review heading. An ordinary-touch
control entered the review with its heading off-screen and the keyboard still
shown. These failures supersede any suggestion that the first focus correction
closed the device issue.

The current candidate's review heading now owns input focus before positioning,
and entering review dismisses the editing keyboard. Accessibility focus follows
only after that exact review has settled. Names input fields retain complete
text and admission bounds, with visible viewports capped at three lines for
name and five for Destination/source note. Short usable windows reduce the cap
to two or more whole lines; no text size is reduced. All four layout variants
are updated. Full old/new review identities remain unchanged.

`review-input-height-control` preserves the failing heading-ownership and
unbounded-field controls. Two subsequent assertion issues were checked against
the framework: manually measured host Activity.getCurrentFocus() can be null
while the heading's own focused flag is true; TextView's five-line height uses
layout.getLineTop(5) plus compound padding, including font padding omitted by
a naive five-times-line-height calculation. Neither adjustment permits an
unbounded field. The diagnostic failures and framework source reference remain
in ignored evidence.

`bounded-review-final-host`: all five selected methods pass, covering the new
heading/input/accessibility focus, full bounded-field values and end-caret,
retained reading/navigation, intermediate/short layouts and reversible wide
columns. `manual-bounded-review`: debug assembly, Android-test compilation and
lint pass. New native assertions explicitly require the initial review heading
visible/focused and the editing IME closed; final min/current execution is pending.

The independent Nokia ordinary-touch Clear checks at normal/200% text now show
`Replace synthetic.i2p?` and Old mapping in the initial viewport, with heading
focus and the keyboard closed. Cancel preserves the accepted-store hash.
Additional action/skin walks, installed-TalkBack retry, final native checks and
review03 remain in progress. These scoped results do not establish a renewed
app-wide audit.

### Review03 validation correction

Astra/high returned **REWORK** for one verified test defect: the native helper
closed the IME before clicking Replace, so the new post-review assertion could
not prove production dismissal. The same preparatory closure existed in the
first phone-walk helper. Those Clear phone results establish heading/focus and
Cancel/no-write, not app-driven keyboard dismissal. No additional production
defect was established by review03. Its actual report is retained alongside
review01.

The corrected native/phone tests keep the IME open and positively assert that
state immediately before activating Replace, then check the review heading and
closed keyboard. Final native execution remains pending.

The expanded Clear normal-text walk reached Add and Delete reviews with their
headings visible/focused and cancelled each without writes. Its first fast
Delete-scroll sequence overshot Cancel; controlled smaller gestures reached and
activated Cancel. The failed driver run and recovery are both retained.

The first intended Zorro walk was invalid: the stored skin changed while the
current AppearanceSession intentionally remained pinned to Clear. Its actual
view hierarchy established Clear, so it is excluded from Zorro coverage. The
corrected setup ends only the disposable app's session and checks its actual
design-specific hierarchy before proceeding. This is not an app appearance
regression or evidence of Zorro acceptance.


## Preserved pre-closeout evidence record, 2026-11-02

# P-058/P-059 implementation and verification

2026-11-02. Base `9e708f1`; isolated branch `codex/p058-p059-investigation`.
**In review, not approved or integrated.** API30 and API36 native checks pass.
Final Names and I2P installed-TalkBack checks pass in both designs. Independent evidence closure remains open. C01 is deferred. No network testing, push
or release. No product-SPEC amendment was made.

## Implemented changes

- Names positions each exact new review before its remembered reading state can
  advance. Candidate/epoch fencing rejects stale Edit callbacks. Reading remains
  valid after scrolling back; a new candidate starts unread.
- Entering a review gives its heading input focus and closes the editing keyboard.
  With touch exploration active, accessibility focus moves to that heading after
  layout. The old editor must not pull the viewport back.
- All four main/wide Clear/Zorro Names layouts bound the visible name field to
  three lines and Destination/source-note fields to five. Short usable windows
  lower the cap to at least two whole lines. Full text, selection and admission
  bounds remain; no font is reduced and no editable value is ellipsized.
- Scrollable draft fields keep their in-field touch gesture, pass scrolling to
  the page at an edge, and retain standard TextView editing/selection. This uses
  the existing cleaning editor's protocol without changing that screen.
- Names Setup/Create/Add and I2P actions/confirmations use short contextual
  captions in all four languages. Longer status text keeps its separate resource.
- Specific I2P refusal causes precede duplicate status content. Generic waiting
  guidance remains fully scrollable. All warnings and actions remain. I2P action
  bars measure whole words at incoming width and reconcile newly pinned children;
  all four compact/wide viewer layouts use the same measurement widget.

Accepted mapping/storage/route/consent owners and explicit confirmation remain
unchanged. Cancel never waits for reading. Full old/new review identities remain.

## Current evidence

Raw commands, exact source hashes, failed controls, JUnit and device records stay
under `.scratch/p058-p059-fix-20261102/` at the main project root.
The [history](implementation-history.md) retains the complete earlier sequence,
including failures and corrections. Earlier results apply only to their recorded
source, not automatically to the latest snapshot.

| Check | Actual result and scope |
|---|---|
| `final-qualified-measure` | Both selected methods pass: 768 I2P scene cells and incoming-width changes across both compact/wide variants and designs. |
| `final-caption-qualified` | Three selected methods pass, including four-language Names captions and 320 specific-refusal cases. |
| `bounded-review-final-host` | Five methods pass: heading/focus, full bounded values/end caret, retained reading/navigation, short/intermediate layouts and reversible wide columns. |
| `bounded-editing-touch-final` | Four selected methods pass after nested-touch ownership correction. |
| `bounded-touch-edge-final` | Both-design gesture test passes: direct-field positive control, root-dispatched inner scrolling, unchanged page position, page handoff at the edge and full-value retention. |
| `manual-scroll-final` | Final debug assembly, Android-test source compilation and lint pass. Local verification APK only. |
| Nokia ordinary-touch full walks | Add/Replace/Delete review headings and Cancel/no-write observed at normal/200% in both designs before the final touch-only delta. Clear normal-text Delete required controlled-scroll recovery after the driver flung past Cancel. |
| Nokia APK before keyboard-padding correction, 200% | Both designs pass Replace/Cancel, including IME positively open before activation, heading visible/focused afterward, keyboard closed and accepted hash unchanged. These short final-delta runs do not claim Add/Delete execution. |
| API30/current native checks | `native-30-stable-touch-final` passes both methods, zero failures/errors/skips: both designs at normal/200%, inner scrolling, positive IME-before/after, initial review, reading/navigation/recreation/no-write and offline I2P presentation. `native-36-inset-gesture-final` also passes both methods with zero failures/errors/skips. Production source matches the API30 pass; only test gesture coordinates differ. |
| Final installed TalkBack | Names review entry, traversal and Cancel pass in both designs at200% on Nokia/API34, final APK34025714…; accepted hash unchanged. Offline I2P notice/control traversal is being prepared. Earlier failed Clear retries are not accepted passes. |

Phone walks use only the isolated synthetic verification app. Its accepted-store
hash and the personal pURL APK hash remain unchanged. Original font 1.15 and
TalkBack-off settings were restored after the self-checks; volume was unchanged.

## Independent review

Reviewer `/root/p058_p059_fix_review`: fresh-context `gpt-6-astra`, high effort.
Actual source identities and verdicts remain in each report:

- [Review01](implementation-review-01.md): **BLOCKED**, required Android/TalkBack
  validation; no concrete changed-code defect found.
- [Review02](implementation-review-02.md): **BLOCKED**, final runtime/phone
  evidence pending; no new code defect.
- [Review03](implementation-review-03.md): original **REWORK** preserved. Its
  verified test defect closed the keyboard before Replace, masking dismissal.
  The corrected test requires an open IME immediately before activation and a
  closed IME afterward. Compilation passed; the reviewer verified the correction.
  Runtime closure remains blocked.
- [Review04](implementation-review-04.md): **BLOCKED**, no new defect in the
  touch-scrolling delta; final API30/current and TalkBack checks remain open.

The first purported Zorro walk was invalid because the existing appearance
session intentionally stayed Clear. It is excluded. Corrected setup restarts only
the disposable app session and verifies its actual design-specific hierarchy.
The original Clear helper pre-closed the keyboard: its heading/Cancel results
remain valid, but it does not prove app-driven IME dismissal. The corrected phone
and native tests contain the positive open-IME control.

The P-057 app-wide completion claim was overstated. These follow-up corrections
do not establish a renewed app-wide audit, universal AAA, all-device support or
network/privacy containment. Completion requires final runtime evidence and
independent verification, followed by separately authorized integration.

## API30 findings verified before correction

The I2P assertion used a line box ending at449 with a viewport ending at447.
Actual native glyph bounds end at431: all text is visible with16px remaining.
This is a test problem. The assertion now measures every first-sentence glyph
using the actual TextView baseline and paint; no product layout or fixed clipping
tolerance changed. The complete I2P native method passes on API30.

The Names keyboard result is a real presentation defect. Physical Ctrl+End/Tab
traces show the final provenance value read at the viewport end456, while the
well extends to468 because of12px decorative bottom padding. The reading gate
kept Accept disabled. The regression reproduces that failure. The correction
compares the full semantic content end, excluding only decorative trailing well
padding. Existing empty-source text is keyboard-focusable and remains
nonselectable. Data still3px below view stays gated in the negative control.
`mapping-content-boundary-final` passes all4 selected host methods, including
empty/full provenance and normal/200% text, retained navigation, heading focus
and touch/edge/full-value checks. Corrected native API30 and API36 validation subsequently passed, as recorded below; independent evidence closure remains pending. No accepted mapping or trust rule changed.

[Review05](implementation-review-05.md) found no new code defect in the semantic
reading boundary, empty-marker focus or native test corrections. Its actual
verdict remains **BLOCKED**. The API30 run passed I2P and progressed beyond the
previous normal-text keyboard failure, then failed Cancel readiness after the
200% touch-scroll phase. It is a failed run, not a method pass. The next test
uses slow page gestures, stable target coordinates and a non-consuming observer
that requires actual DOWN/UP delivery to Cancel. Production cancellation logic
is unchanged while this failure is classified.

`native-30-stable-touch-final` passed both selected native methods with no skipped
cases. The Cancel test now uses slow page gestures, stable coordinates and
requires observed DOWN/UP delivery to the actual button; the original failed
fast-gesture run remains retained. No production cancellation code changed.
This establishes the controlled touch path, without claiming proof of the exact
input event lost in the earlier uninstrumented attempt. API36 subsequently passed. Final selected-phone TalkBack was still pending at this checkpoint.

The first API36 run passed I2P but failed Names when the raw-bottom test swipe
opened system Overview. Logcat explicitly records the gesture monitor stealing
input and `LAUNCHER_OVERVIEW_GESTURE`. This is a fixture-coordinate defect; no
app crash or production change is established. The corrected test swipes only
within20–80% of the actual visible scroll viewport. The corrected API36 run subsequently passed, as recorded below. The
previous API30 pass uses the same production source; only test coordinates
changed for the gesture-navigation cell.

## Final automated outcome

Both selected native methods pass on API30 and API36 with no failures, errors or
skips. The API36 inset gesture version avoids system Overview; all production
Java/XML source matches the API30 successful run. The method-level records cover
both designs at normal/200% text, inner text swipes, open-IME entry, initial
review focus, touch/keyboard/accessibility reading, new-candidate reset, retained
reading, recreation and Cancel/no-write, plus complete offline I2P presentation.
Final Names installed-TalkBack checks subsequently passed in both designs, as recorded below. I2P notice/toggle human observations and final independent closure remain pending; no approval or integration is inferred from automated passes.

## Selected-phone closure

Final Names installed-TalkBack observations on Nokia/API34 at200% pass in both
designs: activating Replace shows and announces the correct review heading;
traversal/Cancel are clear and return to editing. The accepted-store hash stays
unchanged. Records retain the actual human answers and APK34025714….

The final connected I2P-details check caught one remaining visible multiword
caption, “Hide network details”. Only that resource key changed in each of the
four languages, to the same initial action word: Hide/Skrýt/Ocultar/Скрыть. Full
details, warnings, title and toggle handler are unchanged. Assembly/lint pass.
Final APK97cc3b91… has byte-identical DEX, native libraries and Names layouts to
the human-verified APK, so the Names observations remain applicable. I2P expanded
footer visibility and installed-TalkBack traversal are being checked on the
updated isolated APK. No new native rerun is claimed for this caption-only change.

The expanded footer also retained the collapsed accessibility name. The final
Viewer-only correction updates that name from the details-sheet state: expanded
“Hide”, collapsed “Network details”. Actual Clear nodes verify both states.
Assembly and lint pass for APK `389140de…`; only `classes4.dex` differs from the
caption-only artifact (+76 uncompressed bytes). Names code, layouts and resource
keys are unchanged by this correction. Earlier API30/36 results precede this
small Viewer caption/metadata delta; they are not claimed as reruns of it.

Clear I2P installed-TalkBack notice/control traversal at200% is complete. An
initial ambiguous “close returned to Cleaning” observation is preserved. Both
actual panel-close controls were then checked directly and retained the I2P
Activity. In the named-action human retry, TalkBack announced “Hide”; the user
confirmed that activation closes the panel while I2P remains. This resolves the
reported exit for that control without attributing the earlier unknown action.
Zorro I2P human traversal remains the last manual gate.

## Final selected-phone observations

Nokia/API34 at200% text passes the affected installed-TalkBack flows in both
designs. Names Replace shows and announces its review heading; Cancel returns
to editing with clear/reachable controls. I2P unsupported-URL notice and disabled
Start/Load are understandable and reachable; Details opens and the specifically
announced Hide closes while retaining the I2P screen. Clear’s initial ambiguous
closing action is retained with its successful named retry, not rewritten as
evidence of a defect or of a particular earlier control. Zorro’s final answer
was “yes” to the notice/control/toggle/retained-screen check.

Raw human records are `phone/final-talkback-{clear,zorro}.json` for Names and
`phone/final-talkback-i2p-{clear,zorro}.json` for I2P. Names observations use
APK34025714…; final I2P uses APK389140de…. The latter delta only changes Viewer
caption/accessibility metadata, with the earlier comparison explicitly scoped
to its preceding resource-only artifact. No universal accessibility claim follows.

The original personal app APK and the synthetic accepted-store hash are unchanged.
The phone’s font scale1.15 and TalkBack-off state were restored; other accessibility
services and volume were preserved. Only the isolated test app was stopped.
`phone/final-restored-baseline.json` records this restoration. No network testing
was performed. C01 remains deferred. Final independent disposition is pending.
