# Cleaning and Viewer: acceptance reassessment, 2026-10-27

## Authority and result

The user requested reassessment, verification of actual blockers and concrete fixes
that preserve both designs and all features. **No implementation round is authorized
by this record.** Cleaning remains parked after cycle 11/11 and Viewer after 10/10.
No app, test, original-design or SPEC changes; no emulator, phone, ADB, runtime,
integration or new Activity review. The user's later centering suggestion is an
option to evaluate, not an approved layout change.

The useful next work is not another wholesale redesign. Retain the demonstrated
fixes, resolve the URL-layout mechanism separately, and measure concise, faithful
Viewer compositions before another production patch. There is **no demonstrated
all-requirements solution yet** for the extreme selection delay or every compact
dialog. This reassessment proposes discriminating work, not a performance waiver
or a claim that a fix has already passed.

## Original acceptance and boundaries

P-054 supplies the original B Clear and E Zorro skins over the existing app, including
every connected dialog/menu/state. Preserve exact URLs and selection, all admitted
inputs, ordered parameter operations, Undo, drafts, clipboard/share/save, route choice,
consent, cancellation and lifecycle ownership. U-3 and B-3/B-4 remain authoritative.
No transport, permission, automatic retry/replay or persistence change is needed.

The original whole-design scores were B 8.4 and E 8.1/8.3 in the selected reviews;
recent per-component tables using original=5 are a different rubric. They cannot
establish or replace the original score target. Do not average away a defect or
invent a new numerical acceptance threshold. Whole-activity fidelity remains
unestablished where material coverage is missing.

Distinguish three outcomes: a confirmed host defect/design departure; a missing
host investigation; and a separately gated runtime check. Runtime checks remain
required for final product acceptance, but their absence is not a fresh host defect
or a reason to rerun implementation. These are host-JVM measurements and host
renders, not observed phone latency, TalkBack speech or Android hyphenation.

**Text profiles:** 320×480 dp at 200% is a small-screen accessibility stress case.
The 640×960 pixel image has density 2; displaying it full width magnifies its visual
impact. Normal 100% appearance and large-text operability must be judged separately.
Do not reduce the user's font setting or let a compact fallback replace the normal
layout without evidence.

## Evidence and identity

Evidence aliases (full local locations are in the ignored reassessment evidence
directory): **C** = Cleaning cycle11; **V** = Viewer cycle10; **R** = orchestration
`P-054-layout-rounds`; **D** = original `.scratch/design` B/E resources and renders.

Root rechecked both frozen candidates, all declared config hashes, and exact
`app/src` membership: C 1,239 source files, manifest
`d7fd154e05c47ccea0694a1dbeabe5bcbb094835f22c5fefeebc90a2a2e85bbf`;
V 1,212 source files, manifest
`334cf6a43000e5e6a0e631ca1c6ec0975b9d0105d105739b9e4ee158be26d37b`.
No mismatches. SPEC is unchanged in both candidates. These guards cover the
declared inputs, not every dependency or all workspace files.

Read: R `cleaning-08-opus.md`, `cleaning-09-opus.md`, Cleaning10/11 reviews;
Viewer8/9/10 reviews; current cases, handoffs and issue ledgers; approved selection
clarification; relevant SPEC/design/architecture; production code cited below;
actual C `p1-kinds` and `p8-launch-profile` XML, and V `d27`/`d30` diagnostics.
The historical ledgers carry earlier findings; they are not a fresh independent
reverification of every historical result. No benchmark or Gradle suite was rerun
for this documentation-only reassessment.

Opened full-size current B private-JS and E Open-online dialogs at normal phone
100% and compact 200%, and E's original phone200 Open-online frame. This confirms
the compact initial-viewport problems and the much less crowded normal layouts.
It does not compare a compact candidate to a compact original: that original is
not supplied. Exact image paths and hashes are recorded locally.

## What the repeated rounds actually taught us

| Evidence sequence | Consequence for the revised diagnosis |
| --- | --- |
| Cleaning8 compared roughly 10–11 s with a 5.85 s reconstructed original; Cleaning9 found inconsistent density/geometry. | Withdraw that regression ratio. A platform layout of long space-free text is expensive even in the original structure. |
| Cleaning9 fixed real mouse/keyboard/state defects; Cleaning10 fixed deferred reveal and header alignment; Cleaning11 fixed pointer lookup and past-line-end mapping. | Keep these scoped fixes. Another screen redesign would discard progress without addressing the remaining cost. |
| Cleaning10/11 selection still rebuilds the ordinary layout at interaction time. C11 matches one switch to one platform layout. | Repeated layout *within the press* is falsified. Re-entering selection after restoring design wrapping nevertheless pays again. |
| Viewer8 had clipped commands, incorrect E body composition, incomplete consent checks and residual anchoring. Viewer9 corrected much of that but introduced disabled-glyph state trouble and retained an unapproved 2×2 bar. | Changing layout alone was insufficient; shared styling/state and original references must be checked together. |
| Viewer10 fixed the stale hold, glyph state, route-icon sizing and E prose, but retained compact conflicts and found more icon/divider defects. | Preserve these fixes; stop treating an implementer's fallback as an approved design. Coverage cannot consist only of the previous defect list. |
| Cleaning10 called B wrapped labels a decision; Cleaning11 cites B's explicit allowance for up to three lines. | Correct the acceptance interpretation, rather than requesting a waiver for permitted behavior. |

Cleaning9–11 and Viewer8–10 are three substantive rework outcomes against their
respective prior plans. This dated reassessment records the replacement diagnosis;
it does not erase those outcomes, increase either cap, authorize a new cycle or
declare either Activity accepted.

## Cleaning: verified dispositions and concrete proposals

### C1 — Selection-entry layout cost: confirmed, unresolved

Trace: `UrlTextView`/`UrlEditText` pointer, focus, keyboard or accessibility entry
→ `UrlBreaks.setPlainDisplay` → remove design-unit spans from layout exposure
→ relayout on the UI thread → platform line breaking → selection and viewport
mapping. `setPlainDisplay` uses the existing text object; replacing it casually
previously destroyed framework selection/controller state.

C11 records 6.9–7.3 seconds for a 262,144-character space-free synthetic URL, with
one platform line-break episode matching the ordinary control's initial layout.
An already-laid-out control selects in about 2–4 ms. Restoring design wrapping
costs another 1.36–1.54 s and another press repeats the expensive ordinary layout.
This is an interaction-latency problem, even where some initial layout cost is
inherited. It is not proof of a device ANR or typical-link latency.

At 141 characters the repeated-press mean improved to about 2.2/2.4 ms after C11's
pointer fix. First-press samples vary. An 8 KB query press is about 24–34 ms; its
switch is roughly 12–13 ms. Do not label every extra millisecond a forbidden
regression: no numerical zero-overhead contract exists. Do not silently accept
the demonstrated multi-second stall; the user expressly left it unaccepted.

**Rejected or insufficient approaches:** break-strategy changes did not remove
the host cost; inserting spaces changes text and is only a diagnostic control;
the old PrecomputedText probe still paid substantial line layout and does not
prove a controller-safe replacement. Calling the entire mechanism on a worker
is not safe for a View. Merely moving the same cost to launch, weakening handle
precision, truncating inputs, or keeping design units during selection does not
meet the requested outcome.

**Recommended feasibility target, before another production fix:** retain the
ordinary framework selection owner/layout across idle/selection transitions and
render the design wrapping as an inert presentation, so an unchanged URL is not
relaid out on each press. Keep one accessible/editable owner, exact canonical
text, existing focus/IME/action-mode behavior, and no new user mode. Assess whether
this can be done with public APIs while maintaining design height and correct
hit-to-offset mapping; do not use reflective layout injection. This is a candidate
architecture, not a demonstrated solution. It may move initial cost or increase
memory; either result can reject it.

Discriminating experiment, only after authorization: a disposable two-presentation
component, not a rewritten Activity. Measure first display, first selection,
repeat selection, restoration, first edit and invalidation at the actual B/E
geometry. Require no new synchronous full-string layout in the unchanged press,
and no material startup/memory regression; record native layout counts. Cold
and warm runs must be separated. Test native character selection and exact copies,
RTL/combining/emoji/dictionary scripts, cancelled double taps, mouse, keyboard,
accessibility, resize, text replacement and detach. Reject the architecture if
it only hides the cost elsewhere or breaks the owner. Keep the current candidate
for comparison. If it fails, report that result before proposing a custom text
engine or any user-visible change; no all-features remedy is presently proven.

### C2 — Many parameter rows: investigation prerequisite, not a proven regression

`PurlActivity.initDetail` inflates all rows through `createDynamicLayout`; layout
then measures them. C11 `p8` XML actually samples **526 rows in an 8,192-character
input**, with about 6.46 s Clear/3.27 s Zorro in a sampled run; other fixtures use
264 rows at 8 KB. Thus URL length alone is not a meaningful row-cost comparison.
The reported 1.7 GB figure is not a GC-controlled live-heap measurement and is
not established by p8's stack samples. Neither a leak nor a P-054 regression follows.

First compare the same row count, characters, operation and lifecycle against
the real original implementation, at each implementation's intended geometry;
use matched components only for causal attribution. Separate inflation, parsing,
measure, selection and GC. If a material new or unacceptable cost is confirmed,
the concrete structural option is a recycled parameter list with exact occurrence
IDs and session-owned state. Keep all rows reachable, original B/E row appearance,
Keep/Drop, Explain, source/result, Undo, focus and scroll restoration. Do not
implement virtualization on the strength of the current unbaselined number.

### C3 — Russian Save: accessible-name correction, visible clarity needs care

The E route-panel button uses `В адресную книгу` for both visible and accessible
text (`e_clean_route_panel.xml`; ru `cleaning_entry_strings.xml`). It opens the
prefilled saved-link editor; it does not commit a saved record immediately.
The destination-only accessible name is needlessly ambiguous and width imposes
no constraint on it. Reuse the established action name `Добавить в адресную книгу`
for accessibility. This retains the visible phrase within the accessible name.
No product amendment is needed for that correction under the existing wording
authorization. The report's predicted TalkBack announcement is not a runtime test.

For the visible label, prefer trying `Добавить ссылку` (Add link) beside the existing
bookmark symbol, with `Добавить ссылку в адресную книгу` as its full accessible name;
compare it against `В адресную книгу` and the original Save treatment in both
normal and large type. This is an unmeasured wording proposal: do not assert it
is clear and fits in a route panel without checking. Keep the current candidate parked;
no two-line E exception is selected.

### C4 — Remove false blockers; retain smaller observations

B DESIGN explicitly allows up to three button lines and compact wrapping. The
reported complete two-line Czech/Russian labels are **not a design violation
solely because an English reference uses one line**. Verify complete words, three
lines maximum, targets and clarity; shortening is optional where those pass.
E's stricter labels and approved route-caption exception must be treated separately.

E wide already-clean circular dock, route sheet, Original/Edit and Save are retained;
C11's sampled host evidence supports that state-specific correction. Forced-route
radios were already falsified as a defect; do not re-open them without new evidence.
The struck-through explanation when nothing was removed is minor copy polish;
condition it on actual removals without changing the removal semantics. Existing
no-parameter/empty-output wording polish remains minor. Missing dark/cs/es/wide
and connected-sheet comparisons, the narrowed pointer-equivalence sample and weak
triple-click discrimination remain evidence limits, not demonstrated failures.

## Viewer: verified dispositions and concrete proposals

### V1 — B safety warning leaves the pinned actions: confirmed departure

`ViewerPresentation.PinnedColumn.onMeasure` moves the banner into the scrolling
body when actions plus banner exceed the available height minus its body reserve.
B's original round-5 change O4 explicitly pins the short warning directly above
confirmation at every text size. The compact200 image visibly offers Enable/Cancel
without the warning in view. This is a real design failure, not missing warning
text or evidence of changed consent logic.

The d27 figures show the measured composition fails (1,106–1,673 px panel against
a 960 px host window). The quarter-window/96dp body reservation is an implementation
policy, not a cited original-design law. Smaller chrome and a fixed-sentence
lower-bound calculation do not prove all concise formulations cannot fit.

**First proposed fix:** preserve B's centered heading, scrollable explanatory
body and pinned short warning/decisions. Measure shorter, complete warning and
action wording before moving anything: for Tor, a candidate is “JavaScript may
bypass Tor and expose your IP address.” Keep the original complete explanatory
warning available in the body and accessibility text, with all choices and the
recommended off state. I2P must retain its own network/identification/fingerprinting
meaning, not inherit the Tor sentence. Use actual four-locale text, all five
affected dialog variants, and the design's type/target sizes.

This is proposed consent wording, **not an applied amendment**. U-3.7's approved
compact standing DNS notice does not authorize compacting these consent warnings
or moving their facts behind a tap. If the complete recommended presentation
changes a required disclosure, present the exact old/new wording and consequences
for approval first. Ordinary clear label shortening is already authorized.
Do not promise this proposal fits until it is measured. If it still fails, report
one concrete compact exception; nested independently scrolling warning regions
and scroll-to-enable consent are not silently approved fallbacks.

### V2 — E Open online: verified poor initial view; overbroad full-fit test

The compact frame shows the choice label, heading and destination-kind caption,
then little more than `https://`, while Open/Cancel are pinned. Current normal100
shows the actual address, named route, explanatory text and route choices. The
current message and choices remain reachable by scrolling; it is incorrect to
call this lost destination/route capability or proven B-4 routing failure.

B-4 requires exact resolved URL and confirmed route. E permits scrolling bodies.
There is no cited rule that **every character of an arbitrarily long URL plus its
route must fit the first frame**. d30's full-destination-end test overstates that
requirement. Nevertheless the compact first view gives too little useful context;
keep it an unresolved informed-choice/compact-fidelity concern, not waived.

**First proposed fix:** keep the original order, serif title, destination well,
route line, prose below it and pinned actions. Try the shorter introductory label
“Your choice · Not opened yet”; retain the fresh-visit fact in the existing body
(which already says a fresh GET). Measure meaningful destination/route visibility
for ordinary URLs, and full scroll/selection reachability for long ones. Keep
Direct/Tor radio choices and forced onion/I2P policies; no scheme/host ambiguity,
silent ellipsis, URL shortening or removal of consent facts.

If faithful typography still hides the route, the concrete alternative is a compact
named-route summary before the complete scrolling URL inside the same well. That
changes E's original information order and requires the user's design decision;
it is not selected here. Showing only a route icon is insufficient as a substitute
for the named route. Arbitrarily long hosts also require honest scroll behavior;
no universal first-frame fit is promised.

### V3 — B debugger: fix the wording experiment before choosing structure

`arrangeInspectorBar` retains a 2×2 fallback when equal quarter-columns require
more than three lines. B's specific bar is a pinned row of four; the general
wrapping permission for button rows does not override it. The fallback remains
unapproved. The printed LABELS data show measured candidates keeping the target
meaning fit **six of nine** affected cells, contrary to the handoff's broad summary.
Fit is not proof of idiomatic translation (notably Russian “old” versus “oldest”).

Keep four icon-over-label commands. First measure clear translations identifying
the first/oldest pending request, Run all and Reload, with full accessible names.
Keep the existing Next queue marker and execution semantics, and synchronize
prompt vocabulary. Do not use bare verbs merely to pass width assertions or ask
again for permission to shorten wording the user already allowed. If needed,
measure non-equal column allocation within the same row, each at least 48dp;
check pill bounds and original spacing before claiming fidelity. Current evidence
has not ruled this out. If the row still cannot fit, report the exact unresolved
locale/profile and options rather than choosing 2×2 or smaller type.

R10-1 “Relo/ad” is a confirmed host-render legibility problem. It is not established
device hyphenation: the host character-level breaker is a limitation. Check the
actual column allocation and approved word/syllable-break policy; test for complete,
readable labels rather than making the test require the current fallback. A
literal invisible marker inserted into action strings is not a default fix.

### V4 — Small confirmed design corrections, not architectural blockers

`choiceLabel` uses a fixed 24dp info box although E inline icons scale with text.
Use the matching original label-icon token/size, not an arbitrary larger icon.
`actionsDivider` uses E ink with almost no button gap; the original uses the soft
divider colour and approximately 14dp spacing. Correct the shared helper, checking
every connected dialog using it in light/dark and normal/large text. These are
real fidelity defects, not reasons to redesign the screen.

The route-specific Open glyph versus the original globe is a separate unresolved
visual interpretation: the current glyph reflects the selected route and changes
no action. Compare with E's “one glyph, one meaning” rule and the named route;
do not silently remove useful route information or count it as a proven feature bug.

Keep N3's `releaseHold` lifecycle fix, stateful disabled glyph tints, scaled route
glyphs and restored E consent prose. N3 was reproduced/fixed in Clear; Zorro did
not exercise a positive hold in that fixture. Its shared code is not equivalent
to a reproduced Zorro test. D8-3's horizontal word movement and D8-4's up/down
movement on the displayed design lines follow the recorded selection behavior;
D8-5's RTL plain-prose case was source-reasoned unreachable through current
surfaces. D8-7 includes API30–33 accessibility rectangles (the older host jar is
absent), real handles and other runtime limits. U1–U7 cover TalkBack, device
hyphenation, TextClassifier, animation/insets, process death, sheet placement and
device execution of Android tests. These remain unverified, not newly failing.
Missing active-selection, dark/wide and connected-UI observations must stay named.

The review also flags the debugger's estimated width before layout and four
StaticLayout constructions per sync as uncertain risks. No failing resize or cost
case was shown; do not promote them to defects. A future changed-row check should
exercise settled width after recreation and profile only if it finds meaningful cost.

## Centering proposal

The user's suggestion is interpreted narrowly as heading/introductory-line alignment.
B's private-JS heading is already centered in both inspected sizes. Its long body
is left aligned. E's original and current Open-online title/intro are left aligned;
normal100 is balanced and legible in the inspected frame, while compact200 is
top-heavy. Centering may alter feel but cannot recover line height by itself.

Propose a comparison at 100%, an intermediate size and compact200: original E
alignment versus centered title plus introductory group. Keep URL, route facts
and long paragraphs left aligned. Do not automatically apply centering to every
dialog or reserve it to 200% without comparison. This is an optional design
adjustment requiring a concrete preview and user direction, not an acceptance
blocker and not permission to implement now.

## Revised work order if separately authorized

1. Resolve only the two uncertain mechanisms first: Cleaning's retained-layout
   feasibility and matched row-cost baseline; Viewer's actual concise compositions.
   These can proceed independently, but no production rewrite follows a failed
   probe. Preserve original and current candidates for comparison.
2. Use a short acceptance ledger: each item names its authoritative rule, observed
   failure, counterexample, correction and decisive check. Separate unresolved
   experiments, approved changes, design decisions and runtime-only gates. Do not
   carry “human decision needed” solely because a reviewer wrote it.
3. After an approved implementation pass, verify the changed mechanism and all
   affected helper call sites, retaining earlier regressions. Visually inspect each
   distinct Activity/dialog/menu/state branch in both skins; use representative
   normal/large, light/dark, locale and viewport cases chosen from the actual rules.
   Existing unchanged evidence may be reused with exact source/reference identity.
   Thousands of unviewed PNGs are not visual review. Do not silently remove surfaces
   from scope, or demand a full Cartesian product as a substitute for judgment.
4. Freeze source and submit once per Activity to its user-selected fresh reviewer
   when that activity is ready. Report actual missing coverage, not a whole-activity
   score from a few frames. A build/test count does not offset a failed requirement.
5. Stop at the authorized cap or an unresolved product decision. No further round,
   runtime testing, score acceptance or integration is authorized by this plan.

## Reassessment validation

Validation is read-only source/design/evidence inspection, candidate membership and
hash checks, document-link checks and a bounded documentation diff. No new app
test result is claimed. The prior 156 Cleaning and 1,396 Viewer passing host cases
remain historical evidence on their frozen candidates; their stated scope limits
and failed/superseded diagnostic runs remain preserved.
