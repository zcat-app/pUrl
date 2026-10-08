---
id: P-044
title: Measure responsiveness and critique reachable screen design
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#c-1-local-processing, ../../SPEC.md#c-4-cleaning-explanations-and-undo, ../../SPEC.md#b-3-viewer-controls]
design_refs: []
---

# P-044: Measure responsiveness and critique reachable screen design

## Problem and evidence

The user requested performance measurements and a fresh design critique after the
Tor traffic investigation. Assess visual design, accessibility, task usability and
adaptability, with observed examples, priorities and confidence. This investigation
does not select a redesign or change the product contract.

Baseline source is `e5a1b146e04ea554d55c3d0e8a2b4dc0fcc18995`. Preserve the
parallel P-041/P-042/P-043 work. Root owns the single heavy-work queue. No emulator,
Gradle, SDK installation, signing or production edits are authorized to this agent.
The initial phase is documentation and read-only inspection; root must schedule
any optional measurement fixture after its ordinary-artifact source freeze ends.

Two concrete leads require reproduction:

- [P-040](P-040-cleaning-explanations-undo.md#first-focused-device-run-and-discriminating-correction)
  records a batch of changes to a 50,000-character unbroken word exceeding the
  unchanged five-second UI-action bound, approximately 5.1 seconds and 305 skipped
  frames. No main-thread stack identified the cause. The later 72,000-character
  slash-separated valid URL, short default output, separate actions and 1,384 ms
  source `setText` do not resolve the original giant-word symptom.
- P-041 baseline `.scratch/P-041-baseline-coverage-1` has a fresh failing
  `TorCoverageTest#investigateControlledBrowserTraffic` XML: the consent action
  `android:id/button2`, “Continue with JavaScript”, was visible/enabled/window-focused
  and not layout-requested, but less than 90% visible to Espresso on the inherited
  1600×720 landscape profile. The final screenshot is the launcher after cleanup;
  it does not establish the dialog geometry or the cause. A later portrait pass
  establishes that cell only. Keep this as a real reachability candidate.

Historical [P-035](../../verification/P-035-archive-online-links.md#remaining-validation)
records installed TalkBack 16.0.0.738667889 double-tap activation of archive Links,
Cancel and Open online, with one child GET after confirmation. It measures no
spoken-audio quality and does not establish cleaner or whole-app accessibility.
[P-038](P-038-cleaning-accessibility.md) and P-040 cover actual cleaner targets,
localized state, keyboard/touch activation and IME scrolling in bounded profiles.
Those results are useful evidence, not measurements of all screens or this run.

## Approach and boundaries

### Domain, ownership and causal model

`MainActivity` presents the entry menu. `PurlActivity` edits local URLs. A source
TextWatcher captures selections, calls UI-thread `CleaningSession.edit`, parses and
rebuilds immutable state, then `renderState` updates text and, when Detail is open,
removes/reinflates every parameter row. Keep/Drop updates the existing row and
output; Undo restores a complete snapshot and renders again. The session owns no
Views and its bounded predecessor payload does not bound current input or row
count. The fields' independent 75 dp viewports and outer screen scroll have
different gesture ownership. Source parsing, copying, view allocation, text
shaping/layout and drawing can therefore contribute independently to latency.

`WebActivity` has a vertical header with request/Tor status, conditional routing,
script and native-form notices, the advanced debugger panel and the remaining
WebView. Route/service latency, HTTP receipt, page commit, first rendered content
and app-control latency are separate measurements. Do not turn Tor/network delay
into an app startup score. Preserve scripts-off, explicit consent, no direct
fallback, debugger waits and no replay. Do not omit notices to improve timings.

Main's welcome/logo and bottom-aligned six-button block and Settings' independent
label/switch RelativeLayout placements create plausible short-height or large-font
failures. The initial assumption of an unscrollable viewer header was corrected by
baseline4: an outer ScrollView owns header and expanded page scrolling. Its large
notices affect first-viewport content and controls scroll out of view with the page. Layout dimensions alone are not
proof: record visible bounds, active window and a real attempted action.

### Hypotheses and discriminators

1. **Long-word text work:** slow even with Detail hidden and few/no occurrences;
   supported only if stacks/system trace locate text measurement/layout work.
   Structured and unbroken inputs of equal length distinguish wrap opportunities;
   manual mode's duplicated source/output and incoming-link mode distinguish fields.
2. **Row recreation:** cost grows with occurrence count and Detail visibility, while
   comparable character count with one occurrence stays lower. UI/main-stack,
   allocation or frame evidence must show row/render work before blaming the parser.
3. **Undo copying:** session stage grows with predecessor payload independent of
   rendering. Exact restored contents and grouped-history semantics must still hold.
4. **Host/emulator contention:** guest stalls coincide with system/renderer or host
   memory events. Capture environment and health; fail/stop a sick guest rather than
   ascribe every slow event to app code.
5. **Consent geometry:** failure persists in a focused settled dialog, whose action
   intersects only part of the safe display or another view. Screenshot, node/window
   bounds and genuine scrolling/focus/tap establish whether it is recoverably
   off-screen, overlapped, clipped or merely a test synchronization error.

Prefer a baseline measurement and narrow follow-up over premature debouncing,
input truncation, virtualized rows, smaller warnings or a general browser lab. A
future fix belongs in its own causal plan when evidence identifies the owner.
No production/SPEC/version change is part of P-044.

### Risks and limits

Instrumentation contributes overhead. Report observed distributions/sample count,
input shapes, process state and separate instrumented versus external startup
results. Emulator figures are a reproducible development baseline, not physical
device performance. A frame receipt is stronger than a queued action but does not
prove TalkBack speech or complete WebView content correctness. Heap/PSS snapshots
are point observations; do not claim absence of leaks from a short loop.

## Implementation and test plan

1. Root first freezes/copies/hash-identifies ordinary debug/test and unsigned release
   APKs. Record source and optional-fixture hashes separately. Inspect runtime
   installed package identity and non-debuggable flag for the measured release.
2. Root authorized the bounded optional fixture after the clean ordinary baseline:
   one `app/src/performanceProbe/` test class and `scripts/test-performance.init.gradle`,
   adding it only to androidTest; no production source or manifest changes. It
   reuses `BoundedActivityAction`, current UI and the existing controlled TLS server.
   Exclude the fixture from ordinary APKs through a clean ordinary build/DEX check.
3. Read-only inventory: attached physical devices, API/ABI/page facts and installed
   enabled TalkBack packages/services. No phone operation or TalkBack setup is
   inferred from inventory. Capture guest dimensions/density/font scale, actual
   orientation, IME, app locale, night mode, WebView provider and renderer per run.
4. Execute the exact sequence in the [verification record](../../verification/P-044-performance-design.md).
   Ordinary-UID resource guards, Intel/Vulkan-disabled host profile, build-before-
   emulator, 6144 MiB admission, 5/6 GiB caps, one worker and owned cleanup remain.
5. Investigate the giant-word case in separate actions with raw frame data and
   main-stack/system-trace evidence before proposing any fix. Preserve the original
   combined batch as a historical failure; a staged pass does not erase it.
6. Inspect foreground screenshots and actual control activation across narrow/wide,
   portrait/landscape, font 1/2 and IME cases. Critique the task flow, not an isolated
   attractive screenshot. Score each requested dimension on a stated 1–5 scale,
   with confidence and observed examples. Scope scores to the examined cells.
7. Record priorities, causal evidence, unsupported measurements and physical/
   TalkBack limits; run doc/link/diff checks. Root integrates the critique and
   any required independent review in the enclosing task.

## Acceptance

Checked items below mean the bounded investigation produced an auditable
measurement or explicit disposition, not that every device method passed.
The multi-screen design, viewer scroll-owner assertions and current TalkBack
task remain failed; large-font landscape consent is a reproduced product
geometry weakness. Missing task recovery, wide landscape, renderer PSS and
other explicitly listed measurements remain limits. No further lab expansion
or production fix is selected before independent review.

- [x] Non-debuggable baseline has exact artifact/runtime identity and environment.
- [x] Startup, ordinary edit, Keep/Drop, Undo, large input, scrolling and controlled
  viewer results include sample counts, timings, frame/memory observations and limits.
- [x] Original giant-word failure is reproduced or explicitly unreproduced under
  stated conditions; trace/stack evidence precedes a causal fix recommendation.
- [x] Landscape script consent is reproduced/ruled out with foreground geometry
  and actual control actions, preserving the earlier failed cell.
- [x] Visual design/accessibility/usability/adaptability ratings cite observed
  examples with priority and confidence; unmeasured cells remain explicit.
- [x] Physical-device and installed-TalkBack inventory/results are distinguished
  from unavailable checks; no speech or all-device claim is inferred.
- [x] No production/SPEC/redesign/version change; unaffected parallel edits preserved.

## Verification

Preparation completed by fresh critique agent: source/guide/spec/workflow read,
historical P-035/P-038/P-040 and actual P-041 baseline XML inspected. Read-only ADB
inventory in the sandbox could not start its localhost listener (`Operation not
permitted`); this context established no device inventory. Root's admitted host
preflight subsequently reported no physical devices attached. Fresh guest TalkBack
package inventory is positive; the final service/gesture result is recorded below. Root preserved
the ordinary unsigned release/build receipts, then built and ran two P-044 focused
baselines. Baseline1 exposed a fixture row lookup error; baseline2 ran exactly four
methods and passed ordinary editing/rows, preserving the other three diagnosed
fixture/reachability discriminators. Both failure records remain intact.
Root's independent immutable-APK startup2 completed five force-stopped-process and
five same-process/new-Main samples with runtime identity/foreground/manual proof.
The fixture's focused coordinate/readiness/lifecycle/keyboard/scroll corrections
are frozen for baseline3, retaining actual full targets and five-second bounds.
No heavy job was launched by this subagent. Baseline4 and five additional valid
profile cells support scored visual3/5, accessibility2/5, usability3/5 and
adaptability2/5 judgments with scoped confidence. Font2/Russian landscape consent
has a genuinely clipped action stack; other failed fixture acknowledgements and
scroll-owner assertions are retained as limits. Fresh installed TalkBack reaches
service readiness and Links double taps but fails to find Visit, leaving the
confirmed task incomplete. Giant-word staged actions pass with1,100ms50k-word set
and positive text-layout
stacks; the original combined timeout remains unreproduced. Measurements and
explicit uncompleted checks are in the verification record.

## Review and completion

Bounded investigation and scored critique are complete, including staged giant-word
measurements and retained failed task/fixture checks. Fresh-context Astra/high `/root/performance_design_review` returned **APPROVE**
on 2026-10-08 for the bounded investigation, with no blocking findings. Root
verified the four owned file hashes against the frozen manifest before recording
this verdict and integrating the focused change. The review does not approve
production fixes or broad accessibility/performance/privacy claims. Actual report:
`.scratch/P-044-review-1/actual-verdict.md`; frozen base `6fe19ec`, patch SHA-256
`913f17ba79d698ac2eaebbbfcd3946c5bece7b0dd28b8eea341627840cb622b7`.


### First runtime fixture correction

Root-run `.scratch/P-044-baseline-1` exited 1 after one fresh selected method.
The active failure screenshot and nodes show Detail rendered five parameter rows;
the first action is clickable, enabled, visible and 84×84 px. `firstAction` searched
only direct children of the row, while production XML nests the action ImageView
inside `parameter_background`. Production assigns a generated action ID, so a
lookup by original `parameter_name_add` cannot resolve it after inflation.
This is an investigation-fixture lookup error, not a product reachability failure.

Correct only the helper to locate each row's stable `parameter_background` then
its clickable ImageView; retain full visibility and real touch. Recursive arbitrary
clickable search or original-resource-ID lookup are weaker alternatives because
they either obscure the known hierarchy or conflict with generated identities.
The correction check must compare the exact XML hierarchy and production ID change.
Root then reruns the bounded baseline, requiring exact restored output, real action,
four fresh selected XML identities and owned evidence; no timeout relaxation.

The runner selected only one method, so baseline completeness is independently
failed. AndroidX 1.7.0's cached bytecode confirms comma-separated method parsing and
per-class inclusion sets; the omission's pipeline cause is not proven. Prefer a
single whole-class selector with explicit `notClass=<class>#measureGiantWordStages`
(the same parser plus method exclusion), retaining the exact four-result gate.
Separate leaf invocations remain a bounded fallback with additional AGP teardown/
install overhead. No giant-word method may run early by default class ordering.


### Baseline2 discriminators before further changes

The exact four methods ran; local editing/rows passed. Preserve three failures.
Consent button screen-node bounds differ from View global-visible bounds by the
exact dialog-root origin (18,474), establishing a coordinate-space error rather
than proving unstable placement. Convert root-relative visible rectangles to
screen coordinates; require stable dialog/node agreement across two frame periods
inside the existing five-second deadline before genuine touch. Do not relax full
visibility or dismiss the historical landscape failure.

The viewer received GET/title before its loading WebView became visible. A polling
predicate asserted visibility immediately, preventing its existing deadline from
observing eventual rendered pixels. Return not-ready for a currently hidden/empty
WebView, preserving actual marker pixels and unchanged five-second limit.

Main's actual child navigation succeeded, but parent ActivityScenario was briefly
RESTARTED at cleanup. Use real Back to close the child and require parent RESUMED
before bounded parent cleanup; do not call onActivity during that transient state.
Cleaner Share-with-IME captures exist; the next unlabeled assertion requests Undo
focus while in touch mode. Reuse the existing cleaner keyboard test's real TAB to
leave touch mode, then bounded focus and actual key activation with labels.

Bookmark Save is partly occluded by IME. Center swipes cross the nested multiline
Description scroller, so they do not prove outer-form gesture reachability. Use the
target's nearest ScrollView visible edge outside the nested text field, record its
before/after scroll position and maintain full-button visibility. If this genuine
edge gesture still fails, keep the reachability failure and explicit IME-dismissal
recovery as runtime evidence; no product patch is selected. Add bounded failure
stack text so future setup failures identify their exact stage instead of losing it
inside a multi-screen aggregate. Root separately measures external startup from the
immutable baseline2 APK; instrumentation failure remains visible.
