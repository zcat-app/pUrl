---
id: P-038
title: Make cleaning-editor controls identifiable and reachable
status: done
kind: defect
blocked_by: []
spec_refs:
  - ../../SPEC.md#c-1-local-processing
  - ../../SPEC.md#c-2-selection-policy
  - ../../SPEC.md#c-3-consistent-output
  - ../../SPEC.md#u-1-language-choice
design_refs: []
---

# P-038: Make cleaning-editor controls identifiable and reachable

## Problem and evidence

The selected topic 11 repair is bounded to the pURL cleaning editor. On the clean
`codex/cleaning-accessibility` branch based on `1ec51b3`, source inspection confirms
that Back is 46 dp, Reset and Guide are 22 dp, and Keep/Drop are 26 dp on ordinary
windows. The sw600dp dimensions enlarge these to 69/33/39 dp. Their listeners are
on these views; margins do not enlarge a clickable view, and this screen has no
TouchDelegate. Reset/Guide/Keep/Drop lack supplied accessible names. Persistent
Original URL/Edited URL headings are not associated with their fields. The Tor
switch has neither text nor an associated label; its effect is a preference for
future browsing, not a circuit-readiness indication.

The parameter rows show raw key/value text, red/green selection backgrounds, and
mutually visible Add/Remove icons. The code supplies no occurrence/location/state
semantics. The parameter-name, output, control-panel and Tor headings do not
constrain their width against neighboring controls. The three action buttons
share one horizontal row and ellipsize at one line. The screen nests bounded URL
ScrollViews inside its main ScrollView. These are source facts, not measured
overlap, input misses, focus loss, keyboard obstruction, or TalkBack speech.

Sources: `PurlActivity.java`, `purl_activity.xml`, `parameter_layout.xml`, and
`values{,-sw600dp}/dimens.xml`. The original checkout's ignored
`.scratch/11-cleaning-accessibility-analysis-1/report.md` supplies inspection leads;
its old artifact warnings and proposed runtime checks are not current proof.
The dated handoff records P-037 complete; its prior test results are not P-038
validation. Existing `CleaningActivityTest` checks output/state and uses
`performClick`, so it does not establish actual input targets or accessibility.

## Approach and boundaries

### Domain, cause and uncertainty

`PurlActivity` owns the source, parsed ordered occurrences, selection flags,
displayed output and detail visibility on the UI thread. Source changes/reset
parse fresh defaults. Individual Keep/Drop listeners capture a particular
`Parameter`, change only its selection, swap icons and rebuild without reparsing.
Duplicate names/values and same-name query/fragment parameters remain distinct
occurrences. Recreation saves the source/output/detail flag and selection array.
Manual entry enables the source, disables output editing and hides Reset;
external input disables the source, enables output editing and initially shows
details and Reset. Preserve both modes.

The app controls view geometry and semantic metadata; fixing these at their
owner avoids compensating with global dimensions or parser changes. Enlarging
targets alone could worsen the unconstrained neighboring labels. Hiding a focused
icon on Keep/Drop may affect focus, but actual keyboard/accessibility behavior
must be measured before choosing how to retain it. URL viewport/IME and action-bar
reflow repairs depend on reproducible layout evidence. A baseline with adequate
effective hit bounds, meaningful system-generated labels, or no overlap would
disprove the corresponding runtime hypothesis, but not missing app-supplied
field/occurrence/state associations.

### Options and choice

1. Use screen-local real views of at least 48 x 48 dp with padded icons, persistent
   localized names, explicit field-label associations, occurrence/location/state
   context, and constrained/wrapping adjacent text. This keeps the present effects
   and makes view/accessibility/hit geometry inspectable. Chosen first approach.
2. Expand invisible TouchDelegates. This can preserve visuals, but overlapping
   delegate regions, accessibility bounds and parent interception complicate
   verification. No source evidence requires that complexity.
3. Replace every row with a checkbox or row-wide toggle, or redesign navigation
   and all scroll containers. This changes interaction more broadly and is not
   selected. A stable action view retaining the existing Keep/Drop effect can be
   considered if baseline proves the current icon swap loses meaningful focus.
4. Change shared dimensions/themes. Rejected: many unrelated screens depend on
   them, and the repair is one screen. Screen-local action reflow/wrapping or URL
   scrolling adjustments must follow measured narrow/large-font failures.

### Risks and preserved controls

Enlarged controls can crowd translated headings; large fonts and the existing
600 dp scaling can clip labels or make actions hard to reach. A focus correction
must stay at the same occurrence rather than matching a key or reparsing.
Descriptions must identify the next Keep/Drop effect and current state, distinguish
query from fragment, and handle an empty key, flag, empty value and raw encoding.
Full URL/value content remains synthetic in diagnostics and is not logged by
production. UI-only semantics must not normalize URLs or alter exact rebuilding.
Disabled fields retain their existing mode-specific behavior and distinct names.
The Tor switch describes the preference without claiming connection readiness.
Warnings/info rows stay discoverable without becoming new actions.

Scope: the two cleaning layouts, `PurlActivity`, screen-local layout resources if
measured necessary, four shipped locale resources, and meaningful cleaner-device
regressions. Parsing/defaults, browsing/Tor/controller, bookmarks, preferences,
global themes and product specification are excluded. C-4 Undo remains outside
the approved slice. D-3 transfer belongs to separate root orchestration and receives
no implementation in P-038. No SPEC amendment is proposed.

## Implementation and test plan

1. Prepare an ignored opt-in diagnostic under `.scratch/p038-layout-probe/java`
   plus its init script. Root alone schedules builds/device jobs on the owned API36
   setup. Measure current view targets, clipped effective bounds, supplied and real
   accessibility-node metadata, field associations, text ellipsis/neighbor overlap,
   and focus/action transitions with a synthetic duplicate/query/fragment fixture.
   Run both editor modes, locales en/cs/es/ru and font 1x/2x, with window/IME/theme
   metadata. This records defects; it does not assert future fixes.
2. Wait for root to relay the baseline evidence before any production edits.
   Record observations and refine uncertain layout/focus decisions here.
3. Implement localized purpose/field/occurrence/state semantics and real 48 dp
   effective targets using screen-local dimensions. Preserve modes, ordering,
   manual output, defaults, icon effects and output semantics. Constrain neighboring
   text and repair only reproduced reachability/overlap failures. Retain meaningful
   focus at the same occurrence when its selection changes.
4. Add focused permanent device regressions after baseline: real touch and node/
   keyboard activation paired with exact output checks; target bounds and complete
   localized names; duplicate/query-fragment distinction; recreation; empty and
   long data; scroll/IME reachability and rendered overlap/ellipsis measurements.
   Intercept Preview/Share intents for explicit action checks without visiting or
   sending. Actual TalkBack testing is a separate claim requiring the installed
   service and measured gestures; UiAutomation alone proves nodes/actions only.
5. Root runs focused regressions, existing cleaning device tests, JVM parsing
   regressions, debug assembly and affected lint. Window/font/locale coverage
   includes narrow portrait/landscape and a 600 dp-class window; record any unavailable
   conditions rather than generalizing. Root serializes jobs and restores settings.
6. Brief implementer correction check against the ticket/evidence, then the required
   independent fresh-context Astra/high review under the reviewer procedure. Record
   actual findings/verdict, correct in-scope defects, and integrate only after gates.

### Focused implementation details prepared before baseline

The resumed orchestration keeps the same baseline handoff, rather than opening
another broad accessibility investigation. Start from the confirmed 22/26/46 dp
views and missing associations. Use screen-local target dimensions and icon
padding; actual clickable view bounds must grow, not just margins. Constrain each
adjacent heading to the remaining width and permit its text to wrap. Preserve the
existing Back/Reset/Guide and parameter-action listeners' effects. Reset remains
hidden in manual mode; Keep/Drop changes only the captured ordered occurrence.

Assign persistent source/output heading IDs and `labelFor` links to the existing
EditTexts. Reuse localized Back and Guide text where it accurately names the
action; add four-locale resources for restoring automatic defaults and the Use Tor
preference rather than borrowing connection-status wording. The Tor control must
expose its checked state without suggesting a circuit is ready. Mark the warning
icon decorative if its existing readable context carries the same information;
do not add a warning action or a new privacy claim.

For each parameter, compute display context from its list ordinal and existing
`inFragment` flag. Use localized query/fragment and empty-name terms, preserve the
raw key/value TextViews, and assign the visible action's next effect plus explicit
current kept/dropped state. An ordinal distinguishes even identical duplicates;
key matching must never become selection or focus identity. Prefer the existing
plain ImageView/XML approach. If baseline confirms icon replacement drops focus,
keep one stable action view at that occurrence and update its drawable/name/state
on toggle, preserving the same Keep/Drop interaction. Otherwise use the smallest
measured correction. AndroidX state metadata can support the minimum API without
a new dependency; verify actual service nodes rather than assuming announcement.

Focused tests will pair actual activation with exact rebuilt output for the first
and second identical occurrences and a fragment occurrence, then recreate with
manual output/all-dropped state. Measure at least one touch near an enlarged
control's outer interior as well as its center, so a decorative 48 dp box with
only the old small active icon cannot pass. Check adjacent controls do not change
on that touch. Repeated node/keyboard activation must remain at the occurrence.
For source/output fields verify actual node label relations in both modes rather
than equating an XML declaration with a service-visible name. Use localized
resource expectations and actual ellipsis/intersection measurements for headings
and actions, with explicit scroll into view before judging clipped hit bounds.
Root's baseline will decide any bounded action-bar wrapping/reflow and URL/IME
adjustment; no breakpoint, entire-screen scroll rewrite, or new navigation is
preselected. Remaining validation and the independent review gate stay as above.

### Focused permanent checks

Keep new coverage proportional to the screen repair:

- A label/target check launches the real editor in both modes and selects each of
  the four shipped app locales. It verifies actual node names/field associations,
  current-state/occurrence context and measured hit geometry after scrolling the
  control fully into view. It must expose missing labels or the old 22/26/46 dp
  targets rather than mirror string-assignment code.
- An interaction check uses identical query occurrences and a same-name fragment
  occurrence. Actual outer-interior touch, keyboard and accessibility node actions
  are paired with exact output transitions and checks that neighboring occurrences
  remain untouched. Repeat activation observes whether focus stays meaningful at
  the same occurrence, without asserting TalkBack speech from UiAutomation.
- A layout check uses the root-selected large-font/window configurations, real
  localized rendered text and keyboard-open scrolling. It checks intersections,
  ellipsis of action/heading text and whether the last row/actions can be reached.
  Screenshots support geometry/action evidence; they do not substitute for it.

Reuse the existing `CleaningActivityTest` for source changes, default resets,
flags/duplicates/raw rebuilding, query/fragment independence, external manual
output, all-dropped recreation, clipboard and explicit routing. Add a new
preservation case only if the actual UI change exposes an uncovered transition;
do not duplicate those tests as an accessibility implementation checklist.

## Acceptance

- [x] Back/Reset/Guide/Keep/Drop and the Tor preference have at least 48 x 48 dp
  effective, nonoverlapping hit targets and localized purpose, verified by real
  input as applicable rather than declaration or `performClick` alone.
- [x] Original URL and Edited URL remain distinctly associated with their fields;
the switch describes Use Tor preference, and Reset describes restoring defaults.
- [x] Parameter controls identify ordinal occurrence, query/fragment location,
  current kept/dropped state and next effect, including duplicate/empty/raw/long
  fixtures. Toggling retains meaningful focus at that occurrence and exact output.
- [x] Both editor modes, all four locales, font 1x/2x, narrow portrait/landscape and
  600 dp-class conditions retain readable headings/actions without overlap and
  reachable URL/parameter/action controls, including keyboard-open scrolling.
- [x] Manual keep/drop, all-dropped selection, external manual output, details and
  recreation remain consistent with C-1/C-2/C-3; no activation visits/shares/resets
  without the existing explicit user action.
- [x] Required validation and independent review pass with documented limits;
  architecture/agent references match any implemented UI changes and integration
  is recorded. SPEC is unchanged.

## Verification

As of 2026-10-08, root's four final-source API36 configurations pass: font2 narrow
portrait 12/12, font2 landscape 3/3, normal-font portrait 3/3 and font2 wider/tablet
3/3. Each uses unchanged production/test source
`9ac7d19cdc657a11aac04634c4af54c5e4832425a4017489ab5062eb22ccc084`;
each passes assembly, 222 JVM cases and lint (0 errors, 258 warnings). The detailed
receipts, actual dimensions and locale/mode coverage are below. Acceptance checks
above are supported by those focused results and the nine existing cleaner cases;
the independent review/integration gate remains unchecked.

No Gradle, JVM test, instrumentation, adb, emulator, install or device action was
run by this implementer. Root owns every heavy check, evidence snapshot and
integration action. The retained baseline and intervening failures remain causal
history, not substitutes for final-source results. The checks exercise actual
views/service nodes, keyboard and touch on representative emulator configurations;
they do not establish installed TalkBack speech, every device/API or arbitrary
font/window settings. SPEC is unchanged; independent fresh Astra/high review and
integration remain pending.

Root reported the first diagnostic execution on 2026-10-08: 1/1 passed on the
owned API36 guest, actual 2x font, Russian, both modes, with unchanged production
source. Peak scope memory was 5,202,378,752 bytes; high/max/OOM counters were zero,
and guest font was restored to 1x before cleanup. AGP uninstalled the target before
the post-run pull, deleting its external-files JSON/PNG evidence. Retained Logcat
contains FACTS paths only, without values. Consequently this is an execution and
fixture result, not retained proof of target geometry, node labels, overlap or
focus behavior. The repeat and retained measurements are recorded below.

## Review and completion

### Retained baseline and implementation decision

Root's second baseline passed 1/1, preserved production source, restored font and
completed cleanup. JSON/PNG was pulled during the run before AGP uninstallation;
evidence is in original-checkout ignored `.scratch/P-038-baseline-2/baseline-live/`
`api36-ru-font2-portrait/`. Actual API36 configuration: density 1.75, fontScale 2,
Russian, 411 dp portrait, manual and external input.

Measured view sizes are Reset/Guide 22.29 dp, parameter controls 26.29 dp, Back
46.29 dp, Tor 46.86 x 35.43 dp. Back's effective visible height is 38.86 dp because
it extends into the top system-bar area. Real service nodes lack supplied action
names, source/output label relations and parameter state/context. The external
Edited URL heading intersects Reset. Detail/Preview/Share have ellipsis counts
4/4/5. Long key/value rows have ellipsis counts 22 each, while real nodes retain
the complete text. Screenshots corroborate action truncation and heading overlap.
The external IME stages show that the last row and action region can be scrolled
into view; no whole-screen scroll replacement is justified.

Both first-occurrence observations record input-focus request false and
accessibility-focus request false, then successful node click changing base output
to `?a=1`, and a real touch returning it to base. This does not measure TalkBack
focus loss: an initial accessibility focus was never established. The current
action view is replaced on toggle and cannot accept the observed input-focus
request. Use one stable, keyboard-focusable per-occurrence ImageView, updating
icon/next-effect/state while preserving the captured parameter and output update.
This avoids focus identity replacement without adding a new interaction mode.

Implementation also handles screen-local system-bar/IME insets, constrains headings,
associates persistent URL labels, gives 48 dp actual controls and localized names,
and top-aligns text in the existing bounded URL viewports. Content-fit action-bar
stacking and multiline labels repair the measured truncation while retaining
Detail/Preview/Share order and effects. No arbitrary breakpoint or parser, preference,
viewer, bookmark, global-theme or SPEC change is needed. Baseline handshake is
complete; proceed with this focused repair and its meaningful device checks.

### Implementation prepared for root validation

The focused repair uses one stable ImageView for each ordered parameter, updates
the existing selection flag and shared rebuilt output, and retains red/green
backgrounds. Its generated ID stays stable while toggling; the parameter heading's
START_OF rule is updated to that generated ID rather than referring to the old
XML ID. Names/state identify ordinal, query/fragment and raw key; value descriptions
distinguish a flag from an empty value without changing visible/raw data.

Back/Reset/Guide/parameter controls have screen-local 48 dp actual view bounds and
icon padding; Tor has 48 dp minima. There is no alternative cleaner/parameter
layout under sw600dp: earlier 33/39 dp sizes came from shared dimension overrides.
The new cleaning target dimension has no override. This establishes resource
selection by source, not tablet runtime verification. The parameter-found icon
keeps a localized non-action status name. Source/output labels use `labelFor`;
Use Tor names the preference. Shorter mode-appropriate hints and top gravity keep
text in the existing bounded URL viewports; URI/multiline input disables IME
fullscreen extraction so the editor remains available in landscape.

System-bar/IME insets augment the screen's existing padding and its main scroll
region occupies remaining header space. Constrained headings and content-measured
action stacking/multiline buttons repair overlap/truncation without an arbitrary
breakpoint or a changed navigation action. Architecture describes the final slice.

New `CleaningAccessibilityTest` methods prepared (not run by implementer):

- `localizedControlsExposeLabelsStatesAndRealTargetsInBothModes`: actual field
  node relations/action names/state, 48 dp fully visible controls and nonoverlap,
  four locales x two modes, raw/long/empty/flag context and preserved source/output.
- `realTouchKeyboardAndNodeActionsKeepOccurrenceIdentity`: real outer-interior
  touch, repeated DPAD activation/TAB, retained action node, duplicate/fragment
  selection with exact outputs, Reset, and intercepted real Guide/Preview/Share
  intents. Interception prevents viewer/network/chooser work.
- `layoutAndImeKeepLocalizedActionsAndLastOccurrenceReachable`: root-selected
  font/window configurations, four locales x two modes, rendered text fit and
  heading/control bounds, IME visibility, real outer-scroll gestures to the last
  occurrence and reachable last value/actions. It does not change device settings.

The existing cleaner and JVM parsing cases remain preservation regressions.
Brief implementer correction check found and fixed the generated-ID heading anchor,
kept the parameter-found status named rather than silently decorative, and guarded
the test-only API34 cache operation for older APIs. Static checks passed: diff
whitespace, seven changed/new XML resources well formed, and all 15 localized
resource keys/format placeholders consistent across four languages. No compiler,
device, TalkBack, landscape or tablet pass is claimed from these checks.

Baseline handshake and implementation/test preparation are complete. Root now
owns focused/broader validation, evidence identity, independent review and
integration; those gates remain pending. This is a brief implementer correction
check, not another pre-review agent or full review.

### First focused run and first-tap correction

Root's API36 narrow portrait run used actual fontScale 2 and unchanged source
`fbc646cae0402b065a7ae626165a84a564e4372e88d7e775cfbf985d03dcb601`.
Retained device XML reports 12 methods: 11 passed, one failed. The label/target
and layout/IME methods each exercised four locales x two modes and passed; all
nine existing cleaner methods passed. The new interaction method's first outer
tap did not produce expected `?a=1` within five seconds, so subsequent keyboard/
node/intent checks in that method were not reached and are not passes. Assembly,
222 JVM cases and lint passed (0 errors, 257 warnings). Raw receipts/XML/logs are
under original-checkout `.scratch/P-038-focused-portrait-1/`, UTC XML timestamp
2026-10-08T01:24:07. Root reported high counter 382, max/OOM zero, minimum host
available 5087 MiB during admitted execution, font restored and cleanup complete.
Passing results apply to that source and configuration, not the correction below.

Diagnosis traces the failed first tap to the added touch-mode focus flag rather
than changing the target, hit point, or expected output. Local API36 SDK source
`/home/ubuntu5/Android/Sdk/sources/android-36/android/view/View.java` lines
18134-18164 sets `focusTaken` when ACTION_UP focuses an unfocused
`focusableInTouchMode` view and only schedules a click when `focusTaken` is false.
Its SHA-256 is
`ceb24df845d5304ba82422d828f0bd3af8f9da93c33ce898935850df875c7ac2`.
Our stable ImageView
had newly enabled this flag. It explains a first tap taking focus without clicking;
that exact dispatch/focus sequence is a source-supported runtime inference because
the failing log did not retain input coordinates or target event/focus facts.
The geometry-only passes do not prove effective click dispatch.

Owner correction: remove `focusableInTouchMode` from the parameter action, retain
ordinary `focusable=true`, and retain the same view/ID on selection changes. No
custom touch-handler compensation or extra tap is added. The keyboard test enters
hardware mode with a real TAB before requesting its initial keyboard target, then
keeps the real DPAD/repeat/TAB activation checks. The first touch remains one
DOWN/UP at the same 2 dp outer interior, outside the padded icon, paired with the
same exact output and adjacent-occurrence assertions. No center fallback,
`performClick` replacement, retry or double-tap masks the failure.

The existing focused interaction helper now temporarily installs a test-only
returning-false touch observer. Bounded `P038Touch` logs record planned global/local
coordinates, visible/frame/ancestor clip bounds, window/touch/input-focus state,
injected and target-received DOWN/UP timestamps/results and before/after output.
The observer leaves normal dispatch unchanged and is removed after injection;
production adds no Logcat or diagnostics. Root's next source-bound run must verify
the correction and the formerly unreached interaction assertions. Static XML/diff
checks pass; corrected runtime verification remains pending.

### Second focused run: confirmed touch correction and unsettled-scroll hypothesis

Root's portrait2 run retained exact source
`79035fe7ef2f42799d71ca1af5039464c02cf7a21b0814f1c2afb82a356ffd35`
before/after: 12 methods, 11 passed, one failed; 222 JVM/assembly/lint passed
(0 lint errors, 257 warnings). Cleanup/font restoration completed; high counter
133, max/OOM zero. Evidence: original `.scratch/P-038-focused-portrait-2/`, XML
UTC timestamp 2026-10-08T09:17:04.

The interaction method now passes all touch/keyboard/node/intent checks. Actual
single DOWN/UP reached the first 48 dp action at local (4,4), with touch-mode
focusability false, global/visible bounds equal and focused false, and output
changed to `?a=1`. This validates the first-tap correction at an outer point;
neither an extra tap nor a center replacement was used.

The distinct failure is full action-button visibility at line 238, after the
last-action assertion (232), last-value assertion (234) and a button `reveal()`
request. Only the first layout profile, English/manual, reached that point;
the other seven layout profiles in this run were not reached and are not passes.
The label/target method's four locales x two modes and all nine old cleaner
methods passed. Logs show IME shown at 11:16:50.573, three real upward swipes
ending at 11:16:51.578, and the failure about 450 ms later. The failing button's
ID/bounds/frame were not retained, so an unreachable layout is not disproven.

Current `reveal()` only waits for `!root.isLayoutRequested`, which cannot establish
that an existing gesture fling or IME geometry has settled. API36 SDK
`android/widget/ScrollView.java` immediate rectangle requests call `scrollBy`
(1683-1691, 1812-1818), while `computeScroll` can still use the active scroller
coordinates on later animation frames (1556-1601). Source SHA-256 is
`f7a7f08fc9bb234b0a2fac620a2bf57e835162f970304c0289eebce3d5a67cc6`.
That provides a plausible
cause: a genuine fling overwrites a subsequent immediate test rectangle request.
It is a source-supported hypothesis, not a runtime finding from missing bounds.

Discriminating plan before source edits: change only test measurement readiness,
observe bounded actual scroll/visible-frame/IME geometry quiescence across drawn
frames after a gesture and before one rectangle request, then observe the resulting
geometry before the unchanged full-target assertion. Add bounded assertion facts
(ID, full/global-visible/frame/scroll/window/IME) so a stable layout obstruction
will fail with concrete evidence. Do not repeatedly request until an assertion
passes, replace real gestures, weaken full visibility, or change production scroll
behavior. Root's next run must distinguish timing from an actual obstruction.

Test-only correction implements a five-second bounded animation-frame sampler,
requiring 200 ms of unchanged actual scroll/viewport/content height/padding,
visible frame/IME and target geometry without a pending layout. It observes after
real swipe release, before one rectangle request and after that request; the
gesture coordinates/dispatch and full-target assertion remain unchanged. The
sampler is cancelled and its callback removed on completion/timeout. A stable
off-screen target still fails with ID, full/visible bounds, frame, scroll Y,
viewport, padding and IME facts; quiescence does not wait for visibility or repeat
the rectangle request. No production code or target semantics changed. Static
diff checks pass; root's corrected portrait run and the planned font1/landscape/
wider runs remain pending. This correction remains a hypothesis check until runtime.

### Portrait3 pass and landscape1: measured fixed-header obstruction

Root's portrait3 run retained source
`cf8d7705702efadffc318a7fc880137cee07922ee59d01c7576eca2412c84813`
before/after and passed all 12 exact methods (three new and nine existing cleaner
cases), 222 JVM cases, assembly and lint (0 errors, 257 warnings). Evidence is
original `.scratch/P-038-focused-portrait-3/`, XML UTC 2026-10-08T09:34:03;
owned cleanup and font restoration completed. This supports the bounded geometry
readiness correction in that configuration; it does not establish other profiles.

Landscape1 used the same unchanged source, API36, fontScale 2, density 1.75,
actual 914 x 411 dp orientation 2. Exact three methods ran: labels/targets and
touch/keyboard/node actions passed; layout/IME failed in its first English/manual
profile. Other layout profiles were not reached. Evidence is original
`.scratch/P-038-focused-landscape-1/verified-result.json` and device XML/logs,
XML UTC 2026-10-08T09:38:16. JVM/assembly/lint also passed (222 JVM cases,
0 lint errors, 257 warnings).

The retained stable failure facts establish a physical viewport obstruction:
last parameter action id 54 is 84 px (48 dp) tall, but `cleaning_scroll` is only
79 px (45.14 dp) tall: viewport (18,166)-(1582,245). Window visible frame is
(0,42)-(1600,263), IME bottom inset 457 px, root padding (18,60,18,475), root
height 720 px, scroll Y 2502 and content height 3792. No layout was pending.
The actual root height minus correct top/bottom padding leaves 185 px; the
fixed header and its margins consume 106 px, leaving those 79 px. Frame bottom
263 equals 720 minus IME 457, supporting the existing IME inset ownership.
Even positioning the target perfectly cannot fully expose an 84 px control
inside a 79 px viewport. The unchanged full-visibility assertion correctly fails;
more swipes or a timing retry cannot resolve this inequality.

Selected smallest owner correction, recorded before coding and relayed by root:
make the existing `cleaning_scroll` the root's only content child. Its one vertical
wrapper contains the existing header followed by the existing padded editor body.
Keep every existing ID, header/body margins and padding, 48 dp target, font,
locale, system/IME inset calculation, handler and state behavior unchanged.
At scroll Y zero this preserves the header/body's initial positions; in the
measured configuration it gives the scroller the full remaining 185 px (105.71 dp)
instead of 79 px. This is a source-derived prediction pending the discriminating
landscape rerun. It uses the existing screen/scroller rather than introducing a
second scroll mechanism or navigation flow.

Alternatives rejected: shrinking targets/fonts would violate the selected slice;
hiding the keyboard would remove the tested user state; reducing IME padding
would place content behind it; removing a few header margins would barely fit
this control and retain the fixed-area constraint. The selected tradeoff is that
the existing Back/title header scrolls with the editor instead of remaining
pinned. Back's action is unchanged and its visible control is reached by scrolling
to the top. Nested bounded URL viewports remain unchanged. Reparenting can affect
scroll/focus behavior, so prior passing source results cannot verify this patch.

Ordered plan: (1) this causal/alternative/risk/test record; (2) XML-only reparenting;
(3) static XML and unchanged IDs/attributes/tests verification, then freeze;
(4) root's exact three-method font2 landscape rerun first, retaining all real
gestures, outer-point dispatch, full-target bounds and IME assertions; (5) final
source-bound portrait 12, normal-font portrait three and wider/tablet three as
selected by root; (6) brief implementer correction check and fresh independent
Astra/high review. The four-locale/two-mode checks and exact selection/output
assertions remain unchanged. No test adjustment, production scroll handler,
font/IME workaround, broad probe or SPEC amendment is included.

Root applied the exact proposed XML after ordinary approval review accepted the
direct human implementation-plan authorization evidence. The worker's earlier
production-write rejection had interpreted authorization as bookmark transfer
only; root supplied the user's broader plan instruction and topic 11 scope, with
the evidence pointer in original `.scratch/P-038-authorization-evidence.md`.
No workaround bypassed the rejection and no new SPEC permission was inferred.
Applied XML SHA-256 is
`3565d3028916e7bdbb719e4143f9ffb75bcbcc5999bd65a6e2f5e7176991ed99`.
Static comparison verified unchanged root/scroller attributes, all existing IDs/
attributes and complete header/body subtrees; only the unpadded vertical wrapper
and parentage changed. The header now scrolls with the existing editor.

### Landscape2: viewport correction confirmed; gesture protocol overshoots

Root's discriminating landscape2 run retained exact source
`6ee07e9acc8dc6f643f9f680fa90d08b1f572d7a3e126e952577beaae9e34df8`
before/after. Exact three methods ran: two passed, layout/IME failed in its first
English/manual profile; other layout profiles were not reached. Evidence is
original `.scratch/P-038-focused-landscape-2/verified-result.json` and device
XML/logs, XML UTC 2026-10-08T09:57:09. Assembly, 222 JVM cases and lint passed
(0 errors, 258 warnings); root reported owned cleanup complete.

The new measured viewport is (18,60)-(1582,245), 185 px/105.71 dp as predicted.
Root/system/IME padding and visible frame are unchanged. At failure last-action
id 54 is (1459,-98)-(1543,-14), 84 px/48 dp tall, above the viewport, and scroll Y
is 3713, exactly maximum content 3898 minus viewport 185. Geometry is settled.
This differs causally from landscape1's too-small viewport: the target can now
fit, but the test protocol does not position it there.

The fixed-position target's global bounds plus scroll Y give vertical coordinates
3615..3699. Full exposure requires scroll Y in 3454..3555, a 101 px interval.
Retained settled gesture logs jump from 3431 to 3638, skipping that interval.
The test only checks full visibility between fast upward gestures; it never
reverses or shortens after overshoot, reaches maximum 3713, then repeats upward
gestures without progress until its existing 40-gesture bound. Increasing that
bound would not solve the failure. This is measured protocol overshoot, rather
than another production viewport or unsettled-animation diagnosis.

Smallest selected test-only plan, before edits: retain genuine outer-margin touch
input and the existing maximum 40 gestures. After bounded geometry quiescence,
measure the target and the outer viewport intersected with the real visible frame;
choose direction from those bounds and cap drag travel by their center offset and
available touch span. Use a genuine drag with stationary MOVE samples before UP,
then observe bounded geometry quiescence and actual scroll progress/direction.
Fail with before/after bounds if progress stops; do not loop requests or raise the
bound. The full 48 dp target, whole visibility, active IME and unchanged selection/
output assertions remain acceptance conditions. No production/XML adjustment or
programmatic scroll substitute is included.

Compared alternative: one native rectangle reveal after a genuine gesture would
be smaller and exercise ordinary focus/reveal behavior, already used for fields
and action buttons, but would not directly establish gesture-only final positioning
for the last occurrence. Measured directional drags preserve that intended proof.
Risk: drag threshold and release velocity vary by configuration; measured capped
travel and the release pause avoid the current fixed fast-fling assumption, while
the unchanged bounded/full-target assertion still exposes an actual obstruction.
Record bounded target/viewport/frame/IME and before/after scroll facts so a failed
correction has discriminating evidence. Ordered validation remains root's exact
three-method font2 landscape first, then final-source portrait12/font1/tablet3,
brief implementer correction check and fresh independent Astra/high review.

Root relayed this concrete correction plan before the test edit. The implementation
replaces only the last-occurrence loop's gesture helper: quiescence precedes actual
target/visible-viewport measurement; travel is capped by center offset and usable
outer-margin span; direction follows the measured offset. Twelve MOVE samples
perform the drag and eight stationary MOVE samples pause before the single UP.
After quiescence, bounded before/after target/frame/IME/scroll facts are logged and
actual progress in the measured direction is required. The loop retains its 40
bound, final full-target/48 dp assertion, and now explicitly confirms the IME
remains visible after the genuine drags. The last target is never positioned by a
rectangle request or `scrollTo`. Existing field/button reveal, gesture activation,
occurrence identity/output and locale/mode assertions remain unchanged.

Brief implementer correction check: helper references match; no old upward-only
helper remains; target plans use the actual viewport intersected with the visible
frame, and fail immediately if it cannot contain the target or if genuine dragging
does not progress. Static diff whitespace check passed. Production XML SHA-256
remains `3565d3028916e7bdbb719e4143f9ffb75bcbcc5999bd65a6e2f5e7176991ed99`;
test SHA-256 is
`77d73fabe6dbfbea688029b51893716d0b56a0f63f5503fbeb9e9b14cfc43dcf`.
No production source changed for this correction. Source is frozen for root's
discriminating landscape run and the remaining final-source profiles; no corrected
runtime pass or independent review verdict is claimed from this static check.

### Landscape3: source-bound correction passes; remaining profiles pending

Root's landscape3 run retained final production/test source
`9ac7d19cdc657a11aac04634c4af54c5e4832425a4017489ab5062eb22ccc084`
before/after. All three exact new methods passed, as did assembly, 222 JVM cases
and lint (0 errors, 258 warnings). Evidence is original
`.scratch/P-038-focused-landscape-3/verified-result.json` and device XML/logs,
receipt UTC 2026-10-08T10:10:54, fresh XML UTC 2026-10-08T10:18:18. Root reported
owned cleanup complete, high counter 373, max/OOM zero and minimum host available
5161 MiB. No worker ran a heavy check.

The layout logs explicitly show every locale (`en`, `cs`, `es`, `ru`) in manual
and external modes at actual fontScale 2, 914 x 411 dp landscape. The retained
final Russian/external drag moves last action id 117 from global vertical bounds
281..365 to 150..234, fully visible inside viewport 60..245 with visible frame
42..263, while IME remains visible (bottom 457) and root padding stays unchanged.
That is actual gesture-only final positioning with the whole 84 px/48 dp target
inside the restored 185 px viewport; it validates the scoped header ownership and
measured real-drag corrections in this profile. The other passing methods cover
localized labels/state/targets and actual touch/keyboard/node occurrence identity;
it does not establish installed TalkBack speech or arbitrary device sizes.

Production and test source remain frozen. Final-source explicit 720 x 1600 font2
portrait (three new plus nine existing cleaner methods), normal-font portrait
three, and wider/tablet three are still pending. Earlier portrait passes belong
to earlier source and do not substitute for these final-source checks. The brief
final implementer correction check, independent fresh Astra/high verdict and
integration remain pending until root supplies those results. No remaining check
or review pass is claimed here.

### Final-source portrait results and brief correction check

The final source remains
`9ac7d19cdc657a11aac04634c4af54c5e4832425a4017489ab5062eb22ccc084`
before/after both additional root-owned runs:

| Profile | Exact device methods | Fresh XML UTC | Evidence in original `.scratch/` |
| --- | --- | --- | --- |
| Portrait fontScale 2, actual 411 x 914 dp, orientation 1 | 12/12 passed: three new plus nine existing cleaner cases | 2026-10-08T10:29:43 | `P-038-focused-portrait-4/` |
| Portrait fontScale 1, actual 411 x 914 dp, orientation 1 | 3/3 new methods passed | 2026-10-08T10:34:01 | `P-038-focused-font1-1/` |

Both receipts verify exact identities, unchanged production/test source, 222 JVM
cases passing, assembly passing and lint with 0 errors/258 warnings. Receipt starts
are UTC 10:25:58 and 10:30:40 respectively. Both layout logs explicitly record all
four locales in manual and external modes. Together with landscape3, these results
cover normal/large-font portrait and large-font landscape on this API36 emulator;
they are not tablet results or validation of arbitrary configurations.

Brief implementer correction check uses the existing causal findings and focused
results rather than another full review. The parameter action retains ordinary
keyboard focusability without the touch-mode focus flag, and the final interaction
method passes its single outer-interior DOWN/UP, exact output and duplicate/fragment
identity assertions. The layout retains correct system/IME padding and the shared
header/editor scroller, without reducing control/font sizes. The corrected test
measures real target/viewport geometry and real drag progress within the same 40
bound, retains full 48 dp visibility and active IME, and never uses a rectangle
request to position the last occurrence. Passing final-source portrait, normal-font
portrait and landscape evidence supports these specific corrections; nine existing
cleaner preservation cases also pass on final font2 portrait. No further owner
change is indicated by these results. Static whitespace and frozen XML/test hash
checks remain clean; no worker build/device/Git operation was performed.

At this intermediate receipt Tablet1 was running. Its outcome must be recorded before the
review packet treats the wider profile as verified. The required independent fresh
Astra/high verdict and integration are still pending. No P-039 merge or unrelated
source change is included in this frozen worktree, and no SPEC change is proposed.

### Wider/tablet final result and review handoff freeze

Root's wider/tablet1 run retained the same final source
`9ac7d19cdc657a11aac04634c4af54c5e4832425a4017489ab5062eb22ccc084`
before/after. Exact three new methods passed, with assembly, 222 JVM cases and
lint passing (0 errors, 258 warnings). Evidence is original
`.scratch/P-038-focused-tablet-1/verified-result.json` and device XML/logs,
receipt UTC 2026-10-08T10:35:13 and fresh XML UTC 2026-10-08T10:38:54. Actual
configuration is fontScale 2, 686 x 914 dp, smallest width 686 dp, orientation 1;
all four locales in both modes are explicitly recorded. This verifies selection
of the wider resource configuration in the scoped editor, beyond the earlier
static override check. Root reported owned cleanup complete, high counter 307,
max/OOM zero and minimum host available 4950 MiB.

All four selected profiles now pass on the same frozen production/test source:
font2 narrow portrait (12 exact methods), font2 landscape (three), normal-font
portrait (three), and font2 wider/tablet (three). The final brief implementer
correction check adds this actual wider result to the existing target/label/state,
outer-touch/keyboard/node identity, IME/scrolling and preservation evidence. It
finds no further correction indicated within the selected one-screen slice.
This is the implementer correction check, not an independent review or a new
investigation; representative emulator checks retain the stated hardware/API/
TalkBack limits.

Ticket status is `in-review`. Documentation, production and test source are frozen
for the required fresh independent Astra/high review packet. No independent verdict,
commit/integration result or completion claim is recorded yet. The review and
integration acceptance item remains open. SPEC and unrelated features are unchanged.


## Independent review and local completion — 2026-10-08

Fresh independent /root/cleaning_accessibility_review, configured gpt-6-astra at
high effort with no inherited conversation, returned APPROVE. There were no blocking
findings or missing required checks for the selected one-screen scope. The reviewer
verified all 358 source-manifest entries, the full patch hash, exact device method
coverage, actual locale/mode/configuration logs, 222 JVM passes and lint results.

Reviewed base: 1ec51b3d4b1c318e4a94ece3915daf86fb90da26.
Full patch: ef54536645f6aa29f2e7122e2f7c7fc3985373466883dc3f10522b16c8a154b8.
App source: 9ac7d19cdc657a11aac04634c4af54c5e4832425a4017489ab5062eb22ccc084.
Unchanged review SPEC: f7c369798cc72c957a810c5afbddc96d8b36632d8a6337dbfc0ec601d475124b.
The actual verdict/runtime and raw evidence remain in ignored .scratch/P-038-review-1;
no separate session UUID is exposed by the collaboration tool.

Local integration commit: 9cfaa7d398924037ba7f8b5c43a786c329d227e4. Original checkout
and local main preserve all previously integrated P-039 source and its approved D-3
amendment. The P-038 and P-039 source deltas are disjoint; every changed source file
matches its respective reviewed snapshot byte-for-byte. Architecture merged cleanly.
The combined app-source identity is
4418dd81958004de760da56890c6534c6d75f62a67925244acff78a832f13aef.

Post-integration debug and normal test-APK assembly, 229 JVM cases and lint passed
with zero errors / 263 warnings, under the existing resource scope with no emulator.
Source/catalog stayed unchanged. Evidence is ignored
.scratch/P-038-P-039-integration-build-1. This is compilation/JVM/lint evidence,
not another device run: actual device verification remains the four exact reviewed
profiles (12 + 3 + 3 + 3 methods) on identical feature sources.

Optional installed TalkBack interaction/speech, representative older-API and night
theme/IME checks remain unverified. They are not findings or new gates from this
review. Parsing, routing, persistence and product requirements are preserved.
Acceptance, required validation, independent review and local integration are complete.
No push, release or distribution signing.
