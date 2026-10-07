---
id: P-035
title: Open saved-page links online only after explicit confirmation
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md#b-4-url-and-archive-entry-modes]
design_refs: [../../design/archive-links-list-analysis.md, ../../design/archive-policy-B-amendment.md]
---

# P-035: Open saved-page links online only after explicit confirmation

## Selected outcome and approval

2026-10-07: the user selected **B** after confirming that an online-opening dialog
remains mandatory. Every action in the native Links list means Open online, with
the destination and fixed route displayed before any request. In-document section
navigation may remain local where supported, with no automatic network fallback.
No semantic classifier is needed to decide whether a listed URL refers to the
saved page: a supported resolved HTTP(S) destination is an online action regardless.

The user subsequently authorized independent evaluation of the linked exact B-3/B-4
proposal, verified corrections, and approval of the resulting proposal: “run
independentt agent to evaluate your proposal, then adjust verified points - then
it is approve”. The review below found a plan ambiguity, verified and corrected
without changing the proposed contract. The exact amendment is now approved and
applied to SPEC. It retains standalone HTML under the same snapshot restrictions,
including removal of scripts and sibling-file access. This does not approve the
previous stricter fragment-omission alternative or removal of HTML import.

Assessment identities: Astra/high CLI thread `01a116d0-ba69-7713-b79f-f975fab90518`
reviewed version1 at SHA256
`705fcca0e59e465098bbef532f263574c7703b025a84cbb72616249a18268ff7` and returned
REWORK for ambiguity, allowing either explicit policy. Local Claude Code session
`8d1a2f17-a1bb-46ab-aba4-b971534271e9`, requested/returned model `claude-opus-5-5`,
high effort, successfully recommended uniform online semantics; packet SHA256
`4f2c5d3672754d19686e78caba094cfcdf3e5aff109d54276b5ff2d538cd076b`.
The current B amendment reflects the user's subsequent selection and conditional
authorization. It is not an independently approved implementation.

## Evidence and causal analysis

P-032/P-033 did not establish an accessible, reliable WebView event rule separating
links from forms. P-034's test-only MIME/HTML parser and native UI produced confirmed
fixture requests using touch, keyboard and accessibility actions. It did not prove
production launch, minimum-API support, TalkBack, containment or parser/rendering
agreement. Do not copy the prototype into production and claim those checks passed.

The user-requested Astra proposal assessment returned REWORK for ambiguous section
navigation and explicitly allowed online reopening when labelled. The implementer
initially chose the stricter omission branch; that was a choice, not Astra requiring
all such destinations to be forbidden. A separately requested local Claude Code
consultation (`claude-opus-5-5`, high effort) recommended uniform online semantics
to avoid the classification problem. The user selected that alternative as B.
Raw assessment evidence is retained under ignored `.scratch/`; neither assessment
is an implementation APPROVE or approval to edit SPEC.

Alternatives considered: classify same-document equivalence (complex and can hide
valid links), drive local navigation from native rows (unproven, may reload), or
disable outbound links (capability loss). Uniform online semantics addresses user
intent at the native control, instead of inferring it from lower-level callbacks.

## Domain, ownership and failure boundaries

- `WebViewExportActivity` currently copies provider imports to owned `.mht` files,
  while file imports load their external URI directly. Parsing and display need
  one bounded, immutable staged document for both paths. Keep original files intact,
  choose a correct format/suffix from bytes, and retain staging until WebView no
  longer uses it. HTML cannot preserve unrestricted sibling-resource access under
  the proposed snapshot policy; disclose and test that change explicitly.
- `ArchiveTransferWorker` has one worker, no queue, cancellable operation identity
  and off-main stream ownership. Admission, copy, classification and extraction
  belong to that operation. Do not nest jobs or add workers when providers block.
  Bound copying before parsing/rendering, and reject stale completion after cancel,
  replacement, pause or destruction. Cancellation of arbitrary provider IO remains
  best effort; it must still prevent publication/navigation.
- `WebActivity.configureViewer` reapplies browsing preferences and inspector/native
  form settings. Archive policy must be a fixed document mode established before
  loading, kept through resume/recreation, not scattered exceptions to mutable
  browsing settings. Refusal precedes retained-response, adapter and native-form
  admissions. Check non-HTTP schemes, local files/providers, frames, refresh,
  popups/downloads and external intents as well as visible link callbacks.
- Link identity consists of document generation, immutable canonical URL, label and
  fixed route. Labels are untrusted. The selected URL is exactly the confirmed and
  launched URL, including query/fragment semantics; no automatic cleaning or title/
  favicon fetch. Reject unsupported schemes, credentials and ambiguous metadata.
  Deduplicate complete canonical destinations, not hosts or query-stripped URLs.
- A confirmation is not launch authority after its document is replaced/closed.
  Cancel dismisses without network, and repeated confirmation cannot open two viewers.
  Viewing/indexing failures must not become empty-success states or automatic opens.
  Ready, empty, partial/unsupported, limited, failed and cancelled states need truthful
  localized feedback. A parser result limit differs from format rejection.
- `TorActivity` currently rereads the global route for a new viewer. Prefer a
  non-exported internal browsing Activity inheriting WebActivity's ordinary controls,
  with a narrow route initialization hook. Public exported entry keeps its existing
  global-route policy; an external extra must not downgrade it. Validate saved-state
  behavior and required internal launch arguments. This is an implementation candidate,
  to verify against Activity initialization before coding that portion.
- Keep the parent's shared proxy lease until its WebView is destroyed, even while
  paused behind the child. Preserve no-direct-fallback and conflict handling; route
  readiness/recovery must not replay a refused destination. A second Activity shares
  ordinary cookies and is not an isolated browser profile. The fresh GET must not
  inherit an archive body, headers or referrer. Back works while the parent survives;
  process-death restoration is not promised by this scope.

## Ordered implementation and meaningful validation

1. **Contract and supported inputs.** Exact amendment approval is recorded below.
   Audit minimum-API/desugaring requirements for released
   jsoup/Mime4j and select measured production budgets using ordinary and adversarial
   synthetic inputs. P-034's tiny fixture limits are not production defaults. Define
   explicit HTML acceptance and MHT root/base/charset rules. Compare parser-selected
   main content against actual renderer content for supported fixtures; stable bytes
   alone do not establish equal interpretation. Reject imports that fail format
   acceptance, including unsupported or ambiguous format structures, before rendering.
   Only an independently accepted snapshot may remain viewable when link extraction
   is unavailable, limited or fails. Do not publish links when the parser's
   main-document interpretation cannot be reconciled with the renderer. Test an
   ambiguous-root/duplicate-ID MHT as import rejection, separately from an accepted
   document with unavailable indexing and one with unresolved relative links. Their
   UI states must differ; never invent an online base. Stop and reassess if this
   needs a new archive renderer.
2. **Owned document and extractor.** Implement typed immutable document/index results
   with cancellable bounded staging on the existing worker. Add JVM tests for root
   selection, encoding, conflicting metadata, flat/nested limits, charset handling,
   canonical URLs, hidden/image/duplicate anchors and hostile input. For B, include
   literal/relative/absolute section references when they resolve to an unambiguous
   HTTP(S) destination; omit unresolved targets. Test changed HTML bases and different
   queries. Do not retain the prototype's blanket literal-`#` omission as a security
   rule; it was a supported-subset choice, not required by B.
3. **Fixed snapshot policy.** Apply script/form/navigation/resource rules at one
   document-policy boundary and maintain them across settings/lifecycle transitions.
   Device-check visible embedded-image positives, missing-resource refusal and local
   file/provider controls with working observer positives. Test actual local section
   activation for zero traffic and separately record scrolling success or limitation.
   Do not inject scripts merely to repair fragment scrolling.
4. **Native list and confirmation.** Add reachable Links controls, plain labels and
   prominent URLs, online wording, route/cookie disclosure, and Open online/Cancel.
   Test real touch/keyboard/accessibility actions, destination announcements, font
   scaling, all four locales and TalkBack. Test replacement, duplicate delivered
   actions, cancel and empty/failure/limit states. Nothing contacts the destination
   while extracting, listing, selecting or cancelling.
5. **Trusted production child launch.** Implement the internal route-preserving entry
   and fresh GET through ordinary production browsing. Device-test direct and Tor
   fixture routes, changes to global preferences, unavailable Tor, conflicts,
   recovery without replay (confirm while unavailable, then make Tor ready without
   another user action and assert zero destination requests), cookie expectations
   and no archive-derived headers/body/
   referrer. Verify both viewers' ownership through pause, Back and destruction.
   Test external attempts to set a direct-route extra on the exported viewer.
6. **Complete regression and review.** Run JVM and focused archive/Tor device checks, then the full debug suite
   (including transfer/redirect/debugger regressions), assembly and lint sequentially through
   the guarded runner (Intel hardware authorized after the NVIDIA incident). Inspect fresh XML counts/timestamps and resource evidence.
   Confirm lint0/267 or explain actual differences without suppressing findings.
   Update architecture/guide/verification to describe measured behavior. Brief
   correction check, then fresh-context Astra/high CLI snapshot gate; only APPROVE
   permits branch commit and fast-forward main, no push. No routine pre-review agent.

## Acceptance

- [x] Exact product amendment approved before SPEC/production behavior changes.
- [x] Imported snapshots satisfy the accepted document policy and bounded ownership,
  with explicit supported-format/renderer limitations rather than universal claims.
- [x] Native list unambiguously means online; every launch requires its current
  destination/route confirmation; cancel/stale/duplicate actions obey the contract.
- [x] Actual production child viewer preserves route, ordinary controls and cookie
  behavior; no inherited archive body/headers/referrer or automatic retry occurs.
- [x] Applicable JVM/device/accessibility/lifecycle checks, full regression, lint and
  independent review support the implementation, with remaining limitations recorded.

## Independent proposal review and verified corrections

Fresh-context installed Codex CLI, `gpt-6-astra`, explicitly configured high effort,
read-only snapshot at base `d8f3b65e2b9a248b00f385c66c17ed7391774623`.
Run ID: `01a11724-aa10-71a0-be83-05f566d554a8`.
Reviewed proposal SHA256:
`152a2662e7da554e97125c6a7ec80406b8d53578769ad137719a29210ee5e57a`.
Reviewed plan SHA256:
`5b0f7f5dd5f6ac5a165d19d8b40d68f7b25adf86e847c794d06975e5acd4f60a`.
Actual verdict: **REWORK**, one medium plan clarification; B itself was coherent,
with no redesign or renewed A/B decision required. Raw verdict, events, identity
and file manifest are retained in ignored `.scratch/P-035-policy-review-1/`.

Verified finding: step 1 allowed ambiguous formats to render if indexing was
disabled, contradicting the proposal's mandatory rejection. The existing prototype
throws extraction exceptions for duplicate content IDs and unresolved roots, so
it does not already supply the required independent acceptance decision. Step 1
now distinguishes rejected imports from accepted snapshots with unavailable indexes
and requires separate tests. No amendment text needed changing.

Also verified the review's preservation note: `WebActivity.loadInitialPageIfReady`
can continue an initial ordinary navigation on readiness. Step 5 now explicitly
tests that a refused archive launch cannot silently resume when Tor becomes ready.
Other implementation obligations were already present and remain unverified.

All frozen source/document hashes matched before corrections. The user's conditional
approval is fulfilled by this independent evaluation and verified plan correction;
the review is recorded as REWORK, not relabelled APPROVE. These are documentation
corrections, not an implementation approval or integration gate. Production code
still requires its own validation and fresh independent review before integration.

## Current status

Approved B-3/B-4 text and production implementation are on the ticket branch.
No implementation review, commit or integration has occurred. Corrected archive/
transfer/Tor/helper batch passed35/35 on Intel; ordinary/archive script-consent13/13,
TalkBack1/1 and route-specific checks also passed. The next full suite was interrupted by an Intel emulator graphics crash after56
completed cases; required full validation remains unavailable.
Earlier interrupted suites and diagnostic failures are preserved below and are not
passes. The B product decision is settled. Full-suite success and fresh Astra/high
implementation review remain required before integration.

### Step 1 execution: discriminating checks

Before wiring production imports, compare WebView's displayed title with distinct
MHT main-part identities (first part, explicit first root, explicit later root),
UTF-8/meta and Windows-1252 MIME decoding, and HTML base resolution. Use a plain
script-disabled WebView with native network blocking and interception allowing only
the owned top-level file. This directly tests whether the proposed local-file gate
still renders embedded content. If root selection differs, constrain acceptance to
an unambiguous supported structure; do not silently show links from another part.
Keep this diagnostic separate from production-policy verification.

The released jsoup 1.23.2 documentation requires Android core-library desugaring
with the NIO specification ([jsoup download](https://jsoup.org/download),
[Android NIO support](https://developer.android.com/studio/write/java11-nio-support-table)).
Audit the actual dependency API paths and enable the documented configuration
before promoting the parsers to production. The existing API-36 prototype does not
establish minimum-API compatibility.

Step 1 device result: `ArchiveInterpretationTest` passed 2/2 on API 36 with the
NVIDIA runner (local run `local-test-I0I1N0zB`). The explicit-later-root counterexample
was observed: WebView displayed FIRST, while MIME `start` selected SECOND for the
prototype. Production acceptance will require the first part to be HTML and any
explicit `start` to name that same part; conflicts are rejected before display.
This fixes the interpretation premise rather than compensating in the Links UI.
UTF-8 standalone HTML/MHT and MIME Windows-1252 rendered matching synthetic titles.
The only-file main-frame interception gate allowed those displays. This is not yet
an embedded-image/local-file containment or production check. JVM 195 passed (cached);
lint remained 0 errors / 267 warnings. Device XML and logs retained in ignored
`.scratch/P-035-interpretation-1/`; emulator cleanup completed.

Candidate production ceilings for measurement: 16 MiB input copied with a hard
limit, 2 MiB decoded HTML per part, 256 flat MIME parts, 128 KiB aggregate headers,
32,768 HTML nodes / depth 128, and 512 anchors / 2,048-character URLs. Byte/MIME
acceptance failures reject imports. Valid documents exceeding index-specific node
or anchor limits remain viewable with an explicit unavailable/limited index, never
an empty-success result. Measure ordinary and limit-sized synthetic inputs before
settling these values; no claim of a hard CPU/heap deadline for third-party parsing.

### Regression migration for the approved contract

Existing tests that enabled imported HTML scripts or followed archive links inside
its WebView now have intentionally changed expectations: fixed scripts-off snapshots,
no iframe fetch after recovery/reimport, and confirmed launch in a separate viewer.
The Tor lifecycle tests using files merely as deterministic commit fixtures move to
ordinary browsing with test-only file access; their script-containment assertions
remain. The old debugger archive-link pause is no longer reachable because archive
network loads are refused before debugger admission; its regression now checks
that debug/Reload cannot authorize such a visit. Ordinary paused-request Reload
cancellation remains covered separately. Do not count a rewritten contract test as
preservation of the superseded script-enabled archive behavior.

### Implementation checks so far

Production staging, acceptance/indexing, fixed snapshot settings, native list and
confirmation, and the non-exported route-inheriting child are implemented locally.
The child also acquires a matching direct lease, so a conflicting Tor owner cannot
silently change a confirmed Direct visit. None of this is integrated or independently
approved yet.

The initial production UI run selected 5 tests (not the additional classes requested
in the comma-separated argument): 2 passed, 3 failed. The harness used `info_view`
instead of the existing dialog's `info_label`, required a ListView row to own keyboard
focus rather than its focused list/selected position, and matched transformed button
labels case-sensitively. Corrected those checks without changing activation behavior.
A second focused run selected 8 tests: 7 passed, including keyboard/accessibility,
duplicate delivered confirmations, stale dialogs, distinct import/index failures,
and missing network/local/provider resource refusal. The source-image positive in
the new saved-image check failed before archive import; this remains under diagnosis.
Do not claim that embedded-image production check passed. Current retained evidence:
`.scratch/P-035-focused-1/` and `.scratch/P-035-focused-2/`.

Budget experiment: an isolated host JVM with `-Xmx128m`, one-core quota and 512 MiB
host cap parsed repeated implicit `<p>` elements at 512 KiB, 1 MiB and 2 MiB. All
returned LIMITED without publishing links. Observed peak RSS was 74,116 / 88,636 /
131,220 KiB, elapsed parsing 1,218 / 1,481 / 1,724 ms. These single observations support
the proposed input/HTML ceilings; they are not universal memory or timing guarantees.
Raw receipt: `.scratch/P-035-budget-1.json`. Add the 2 MiB case to meaningful JVM
coverage and retain index limits independently of accepted-document display.

The third class run selected 8 tests and failed touch selection once and the live
image positive again. The image endpoint received both GETs and WebView reported
100% loaded, scripts/images enabled, but screenshot color count was zero. An
isolated run of the same image check passed its live positive, actual save, and
scripts-off production import with no refetch (1/1, XML 2026-10-07T17:24:06).
This is not yet evidence that the class-level interaction is resolved. Added
DOM/screenshot failure evidence and visual-state synchronization before UI actions;
no image-policy implementation was changed to satisfy the test.

The next production class run passed **10/10** (XML 2026-10-07T17:30:00,
mtime 17:30:01.494019Z; `local-test-50FGpXCO`). This includes actual wire cookies,
empty GET body/no archive referrer/origin/MIME metadata, changed global preference,
Direct route conflict followed by recovery without replay, replacement invalidation,
and actual HTML GET/POST form refusals. The saved-image check now also passed within
the class after foreground/visual-state synchronization. Local section activation
retained the snapshot URL and sent nothing; scrolling success remains unestablished.
JVM **213/0**, lint **0 errors / 267 warnings**. No memory max/OOM events; peak
4,296,060,928 bytes, minimum host availability 5,181 MiB after admission, cleanup
confirmed. Retained focused XML and local-section log are in `.scratch/P-035-focused-4/`.

The first opt-in TalkBack attempt stopped during compilation of the newly added
locale test due to Java's generic assertEquals overload inference. Assigned explicit
String results; no production code changed and no emulator started for that failure.
See [verification](../../verification/P-035-archive-online-links.md) for the current
coverage and remaining checks; no independent implementation verdict exists yet.

TalkBack setup diagnosis: initial device attempts failed before gesture verification
(focus request, then missing app control). The second run's captured screenshot
showed Accessibility Suite's first-run notification-permission dialog over the app;
Logcat confirmed GrantPermissionsActivity appeared after the app launched. This can
pause/cancel import and invalidate the foreground AX node. The opt-in test now
prepares/restores that emulator permission and waits for touch exploration readiness.
It also accepts an already accessibility-focused node. These are setup corrections,
not evidence of a production TalkBack failure or a completed gesture check.

TalkBack gesture check passed **1/1**, XML 2026-10-07T17:45:57, mtime
17:46:01.016533Z, local run `local-test-rm8heWeH`. Installed TalkBack 16.0.0.738667889
remained enabled with touch exploration during injected double-tap gestures on
native Links, destination, Cancel and Open online. Cancel sent nothing; confirmation
launched the actual child and produced one GET. Runtime notification permission and
accessibility settings were restored. No max/OOM events; emulator cleanup completed.
Raw evidence is retained in `.scratch/P-035-talkback-3/`. This verifies the gesture
path and available destination text, not spoken-audio quality on a headless emulator.

Correction check of test evidence found that in-page form/section refusals still
used AX ACTION_CLICK, whose delivery had been inconclusive in P033. Changed those
checks to physical pointer events at observed enabled-node bounds; full-suite
validation must confirm the revised path. Added a provider-open positive to prove
its counter works before the archive refusal observation. Native list/confirmation
AX checks remain supported by actual endpoint positives.

The first 26-test Tor/form class run was interrupted by a host emulator SIGSEGV.
Partial XML contains 12 cases with one empty interrupted failure; it is not a suite
pass. The emulator log ends in gfxstream GLES `error null ctx` calls, with no cgroup
max/OOM event. Preserved at `.scratch/P-035-native-1/`; coredumpctl is unavailable.
Retry uses the same guarded NVIDIA setup, without software rendering or guard changes.
The confirmed Tor child check now also enables the ordinary global script preference
and verifies the child requires its own script choice before any destination request.

The retry completed **26 tests with 1 failure** (XML 2026-10-07T17:56:39,
mtime 17:56:40.044540Z; `local-test-VusviRAT`). Twenty-five passed, including the
migrated ordinary lifecycle checks and public-extra/non-exported-entry check.
The remaining Tor archive case failed at native list-row lookup after its initial
tap did not open a dialog, before child launch. Applied the existing foreground/
visual-state synchronization and explicit scroll-to before tapping that control.
The GLX warning in this run occurred during shutdown after test completion; it is
not the test failure. Preserved XML/per-case log: `.scratch/P-035-native-2/`.

The isolated Tor archive case passed **1/1** (XML 2026-10-07T17:59:33,
mtime 17:59:33.797777Z; `local-test-bM03pqsD`). It exercises actual native selection,
unavailable-Tor confirmation/refusal, readiness without replay, changed global route,
separate child with its own JavaScript choice, SOCKS delivery and parent preservation.
The full official debug suite is now running on the complete candidate. A small
harness cleanup wraps the child in its owner before assertions so a future failed
consent assertion cannot leave a live child behind.

The first full candidate run (`local-test-SdiqlSjo`) reached the 15-minute device
limit (exit124) with no completed TEST XML. Retained per-case logs contain 135
finished cases, not a full result. Six obsolete TorJavaScriptChoice archive cases
failed because they still required import-time script consent. Replaced that block
with fixed-policy route/preference coverage, transfer cancellation/fresh selection,
resume/recreation behavior, and retained stale ordinary-browsing consent coverage.
Snapshot tests also lost two first taps and failed the source-image exact-color
positive. The captured screenshot actually shows the image; DOM reports decoded
160x160 pixels. Its white is RGB236 and fixture green is16/188/110 instead of
17/203/119, consistent with uniform screen dimming, not missing image bytes.
Test windows now request KEEP_SCREEN_ON before visual checks and native activation;
all Links actions share foreground/visual readiness, scroll-to and dialog observation.
No production image behavior or color assertion was relaxed. Focused verification
will check this diagnosis before another full attempt. The full run also spent
158s in ArchiveCapability and151s in a TorStartup lifecycle case; those timing
observations do not establish a production defect. Logs: `.scratch/P-035-full-1/`.

Brief correction check also found stale negative/Back dialog callbacks lacked the
source-identity guard already present on positive callbacks. Added that guard to
both native Links dialogs and a delayed-old-Cancel regression preserving a newer
confirmation. This small ownership correction remains subject to device validation
and the independent implementation gate. SPEC is unchanged from approved text.

### Reassessment of repeated UI-test failures

The next class run (`local-test-M7pgu8br`, XML18:28:16Z) completed11/5 failures.
Foreground/visual waits and KEEP_SCREEN_ON did not resolve first-touch loss, a
keyboard selection or the dimmed screenshot. Power inspection reports BRIGHT,
stay-on and a2147483647ms screen timeout; inactivity dimming is unsupported by this
counterevidence. Removed the speculative KEEP_SCREEN_ON change. The common
uncontrolled boundary is native window transitions: Espresso reports animations
enabled, and the runner never disabled them. Use AGP's instrumented-test-only
`testOptions.animationsDisabled=true`, the supported no-window-animation option,
then repeat the existing assertions unchanged. This tests environment readiness
before adding production input workarounds or widening color tolerance. Android's
[Espresso setup](https://developer.android.com/training/testing/espresso/setup)
recommends disabled system animations. The Russian2xfont Cancel also fails its
visible-area constraint; retain that as a possible layout defect, capture its actual
screen if repeated, and do not attribute it to animation without evidence.
The native Links/child design remains supported by actual positive route/input
checks; no archive-policy or rendering change follows from these harness failures.

The animation-disabled attempt (`local-test-GekySCEb`) passed its build but never
started instrumentation. The host GPU failed and the user rebooted. Previous-boot
kernel evidence at20:31–20:32CEST shows NVIDIA PCI resume timeouts, then Xid79
(GPU inaccessible) and Xid154(reset required); the display session subsequently
failed. No OOM event was recorded in that window. This is not another device-test
verdict and cannot validate the animation hypothesis. The earlier11/5 XML is stale
for this attempt. Runtime GPU power management is a candidate cause; no system
sleep event or definitive driver/firmware/hardware cause is established. After
reboot a bounded NVIDIA OpenGL context query succeeds without new Xid events.
Evidence and next-step recommendation: ignored
`.scratch/P-035-gpu-incident-20261007/findings.md`. No host settings changed and no
new emulator was started during diagnosis. Existing UI failures remain separate.

After reboot, the user prohibited root/sudo/admin prompts and rejected the proposed
power-setting experiment. No privileged change occurred. An ordinary-user monitored
smoke (`local-test-TAooPomU`) then passed **1/1**, XML2026-10-07T19:00:01Z,
mtime19:00:02.398371Z. Official runner, NVIDIA host GLES, Vulkan disabled, unchanged
resource guards; UID1000 and runtime power policy remained `auto`. No new kernel
GPU fault or cgroup max/OOM event appeared. The emulator logged startup color-buffer/
context warnings, but boot and the smoke succeeded. Emulator/process cleanup was
verified. JVM213/0 (cached where unchanged), lint0errors/267warnings. This establishes
one successful post-reboot smoke, not the crash cause or archive/full-suite success.
Evidence: `.scratch/P-035-gpu-smoke-unprivileged-20261007/` and source-bound
`.scratch/P-035-gpu-smoke-result-1/`. Next: focused archive failures under the
animation-disabled instrumentation setup, with read-only GPU monitoring.

Animation-disabled focused run (`local-test-Lxy3ftxm`) completed **11/2 failures**,
XML19:03:45Z; all three animation scales were read back as0. No new kernel GPU
fault, no cgroup max/OOM event, cleanup completed. Touch/image checks passed but
keyboard selection and Russian2xfont Cancel remained. Evidence: `.scratch/P-035-focused-6/`.
This does not establish animation as the sole cause of previous failures.

Checked the actual Android36 ListView/AbsListView source: a confirm-key down can
resurrect selection rather than call keyPressed; key-up only clicks when pressed.
The helper previously accepted focus/selectedPosition while still in touch mode.
Require non-touch keyboard mode before Enter and observe a new destination
confirmation before any Cancel/Open action. This also prevents a test accidentally
pressing Close on the old list and calling that confirmation cancellation.

Checked the shipped AppCompat1.8.0 AAR: its dialog buttonPanel is a ScrollView around
ButtonBarLayout. At2xfont Russian actions stack and Cancel requires scrolling.
The test now scrolls the real native button panel and requires Cancel completely
visible before its actual tap. This tests reachability; simultaneous visibility of
all actions was not an accepted requirement. No production layout/policy adjustment
is selected on this evidence. The failure screenshot's log payload was truncated;
the diagnosis relies on actual visible-area failure and shipped layout, not an
unreadable image. Re-run these unchanged behavioral assertions after harness correction.

The correction run (`local-test-QJ5uIdB3`) was interrupted after two reported cases
by emulator SIGSEGV, with repeated gfxstream GLES null-context errors. XML19:08:02Z
contains2cases/1empty interrupted failure and is not a completed class result.
No new kernel GPU fault or cgroup max/OOM event; host cleanup verified. The key/font
corrections remain unverified. No crashpad minidump or emulator Apport report was
available through ordinary-user inspection. Evidence: `.scratch/P-035-focused-7/`.

A read-only default OpenGL query confirms accelerated Intel Iris Xe/Mesa25.2.8,
OpenGL4.6/ES3.2, is available when NVIDIA offload variables are omitted. Recommend
one Intel hardware smoke comparison with Vulkan still disabled and unchanged
runner/resource controls. This is process-local hardware selection, requiring no
root or power/driver changes. The original user handoff requires the NVIDIA setup,
so this alternative awaits an explicit change of that constraint; no Intel emulator
run has been performed. Do not keep retrying the same crashing profile or count
interrupted XML as a pass.

User approved the Intel hardware comparison and continuation after a passing smoke.
The official smoke (`local-test-dbGAa4DP`) passed1/1, XML19:11:42Z,
mtime19:11:42.967436Z. Actual emulator renderer: Intel Iris Xe/Mesa25.2.8, Vulkan
disabled. No graphics ERROR line, new kernel GPU fault, cgroup max/OOM event or
remaining emulator was observed. No root or host-setting change. This is one
successful comparison, not a stability guarantee. Proceed to the archive class
on the same Intel setup. Source/evidence retained in `.scratch/P-035-intel-smoke-1/`.

Intel archive class completed11/1, XML19:13:48Z. All four locales at2xfont now
passed native-button scrolling/reachability, with all other non-keyboard cases.
Keyboard still fails the second selection. The non-touch condition was insufficient;
no production keyboard defect is established. Next discriminating check logs the
list window focus, row/selector state and received DOWN/UP events for the isolated
case, without consuming events. This distinguishes input sent before the dialog
window gains focus from selection/pressed-state behavior. No repeated key injection
or unconditional retry is added. Source/evidence: `.scratch/P-035-intel-archive-1/`.

Isolated Intel diagnostic (`local-test-Pa2yuEDR`, XML19:16:37Z, mtime19:16:38.625740Z)
failed1/1. Immediately before Enter, the ListView had local focus, selected row0,
non-touch mode and a nonempty selector, but **window=false**. Its non-consuming
key listener received no DOWN/UP events. This establishes premature input injection,
not a ListView click defect. Remove temporary trace/listener and wait for the current
dialog's window focus before keyboard/accessibility input. Preserve single Enter,
real focus traversal and the confirmation assertion. Validate isolated keyboard,
then the archive class. Diagnostic evidence: `.scratch/P-035-intel-keyboard-diagnostic-1/`.

The isolated keyboard correction passed1/1 (`local-test-V67EGq9C`, XML19:20:12Z,
mtime19:20:13.252072Z). It uses one Enter per action after native window-focus
readiness; no production keyboard workaround. Intel GPU monitoring saw no new
kernel fault, resource max/OOM counters remained0 and owned emulator cleanup
completed. Evidence: `.scratch/P-035-intel-keyboard-2/`. Proceed to the class and
ordinary/archive consent regressions, then the full suite.

Corrected Intel archive class passed **11/11**, XML19:21:52Z,
mtime19:21:53.756759Z (`local-test-L5WLkRJH`). Touch/keyboard/AX, four locales at2xfont,
actual form/section taps, image positives, direct-child metadata/cookies/route,
conflict recovery and stale/duplicate confirmation checks all passed. No skips,
errors, kernel GPU fault or cgroup max/OOM event; owned cleanup completed. JVM213/0
(cached), lint0errors/267warnings. Source digest
`a7d8c9e143dbf05c33e7e96aa817cf0144f2c53b9873458ed97a0dd4ff547f97`;
evidence `.scratch/P-035-intel-archive-2/`. Migrated consent class is next.

Migrated consent class passed **13/13**, XML19:23:27Z, mtime19:23:28.604689Z
(`local-test-JsyV7OY7`), no errors/skips or new GPU fault/max/OOM event. Fixed
archives import across both routes/preferences without script prompts; blocked
provider Cancel closes/discards, resume stays scriptless, recreation requires a
new selection. Ordinary script-consent/body/lifecycle checks remain green.
Evidence: `.scratch/P-035-intel-consent-1/`. Brief correction check removed stale
comments referring to deleted script-enabled archive deferral; no executable
change. Full official debug suite now runs on Intel with unchanged guards.

### Full-suite test synchronization reassessment

The Intel full run (`local-test-CZzSZVj0`) completed28 cases then stalled in
`TorStartupTest.connectionLossBlocksExistingViewerRequestsAndRecoveryDoesNotReplayThem`.
Read-only health: no ANR, input enabled/unfrozen, no new kernel GPU fault. A bounded
JDI suspend/read/resume snapshot found instrumentation in `settle()` line456,
`Instrumentation.waitForIdleSync`, after the adapter-refusal assertion. Main was
rendering; two gfxinfo samples2seconds apart increased19708→19831 frames. This
run includes debugger diagnostics and was deliberately stopped through its owned
supervisor; cleanup left no attached emulator. Interrupted XML is not a full pass.
Evidence: `.scratch/P-035-intel-full-1/`, including monitor/thread-snapshot.txt.

Diagnosis: the shared P-006 test helper incorrectly treats whole-app idle as a
completion condition for asynchronous request-state tests. Its preceding500ms
observation interval can become an unbounded idle wait, independent of HTTP state.
This is not evidence of a production Tor/network lock or an Intel GPU failure.
Options: lengthening the suite timeout preserves the wrong prerequisite; skipping
the test removes required coverage. Use the already validated P-029
`BoundedActivityAction` for short UI actions/assertions in this class, retaining
ActivityScenario synchronization for launch/close/recreate/lifecycle. Remove only
`settle()`'s global idle wait; its500ms negative-observation interval and all
request-count/controller/route/no-replay assertions remain. The helper bounds main
posting and cancels queued work on timeout; it does not hide a blocked UI.

Plan: apply that test-only synchronization correction; run the complete Tor startup
class under the same Intel runner; then rerun the full suite. Do not change production
rendering, add retries or relax traffic assertions. The known paused-request helper
regression remains available to check bounded-post cancellation semantics.

The focused Tor run reached the same case's teardown and stalled there
(`local-test-w10anHyL`, deliberately stopped;3 completed plus1 interrupted).
JDI now shows ActivityScenario.close→moveToState→waitForIdleSync, with main polling
normally. Synthetic counters are pageRequests2/directRequests0. This narrows the
remaining issue to the lifecycle helper's idle prerequisite; counters alone do not
prove every assertion completed. Shipped androidx.test:core1.7.0 bytecode confirms
moveToState waits for idle before even checking state. Keep ActivityScenario's
actual lifecycle tracking, but request normal Activity.finish via bounded main
posting in this test's finally block before close. This starts the intended teardown
without waiting for the rendering document to become idle first. Do not force
callbacks, hide/destroy WebView early, or change production rendering. A diagnostic
catch logs any original assertion before cleanup so teardown cannot conceal it.
Repeat the focused class; source/results retained in `.scratch/P-035-intel-startup-1/`.

Corrected Tor startup class passed **6/6** (`local-test-zHYUnywz`), XML19:40:20Z,
mtime19:40:21.398511Z. The previously stalled connection-loss case passed in1.722s;
class time12.052s. No assertion log, errors/skips, JDI intervention, new GPU fault or
cgroup max/OOM event in this pass. Evidence: `.scratch/P-035-intel-startup-2/`.
The full suite was started immediately on the same source and Intel profile.

During the next full run, legacy ArchiveCapabilityTest failed its source-image
positive before saving/importing (19:42:50Z). Other completed cases have not reported
a failure so far, and the new production snapshot class subsequently completed.
The old helper waits for title/progress, sleeps500ms and takes one screenshot;
production snapshot tests additionally wait for foreground/visual completion and
bound the actual positive observation. This exposes an unsupported test timing
assumption but does not prove the image failure's cause. After this run completes,
use foreground plus WebView visual-state readiness and a bounded image-positive
observation in that old helper, preserving its exact color/count threshold and
all matrix checks. If still missing, log focus/settings/image completion and the
screenshot's dominant colors; do not relax thresholds or change production policy.
Run that class, then the full required suite. No app-source edits during this run.

### Shared cleanup correction, not further isolated teardown patches

The second Intel full run reached73 completed cases, including the new snapshot
class, then waited in ArchiveTransferDeviceTest.fileExportCompletesWithoutRetainedPrivateCopy
teardown. JDI shows the same ActivityScenario.close→moveToState→waitForIdleSync
boundary (line149); main is rendering. Stopped the owned run, retained interrupted
results in `.scratch/P-035-intel-full-2/`. The image-positive failure remains separate.
This repeated boundary invalidates the earlier assumption that leaving framework
close untouched was sufficient. Do not patch each test body or production rendering.

Consolidate an opt-in finish-before-close resource in BoundedActivityAction: resolve
current Activity on main, request normal finish, preserve ActivityScenario's lifecycle
tracking and final close; already-destroyed scenarios are a no-op. Use it consistently
for the four affected archive/Tor classes (ArchiveCapability, ArchiveTransfer,
ArchiveSnapshot, TorStartup), replacing the bespoke finally. A queued action must
still time out/cancel, and checks/lifecycle transitions stay unchanged. Test the
helper with a deliberately busy queue that ceases when finish is requested, plus
already-destroyed cleanup and existing assertion/cancellation regressions. This
corrects test ownership at teardown; no production mutation or global idle override.
Run helper + those affected classes together with one runner invocation and verify
all selected class identities/counts, then full suite. Preserve the image threshold,
adding foreground/visual readiness and a bounded positive observation with diagnostics.

The first batch selected only BoundedActivityActionTest (comma-filter limitation),
4tests/1failure at20:03:06Z. The new regression caught a helper error: getState itself
calls waitForIdleSync and rejects the UI thread. Removed that unnecessary query;
the cleanup resource requests finish once on the current living Activity and repeat
close is a no-op. It is scoped to living scenarios; it does not promise cleanup of
an externally already-destroyed scenario. Lifecycle observation in its regression
uses the public lifecycle callback/latch with a deadline. No state reflection or
swallowed exception. Existing affected uses retain a living scenario until cleanup.
A temporary explicit JUnit suite selects all five classes for one runner job and
will be removed before the full suite; source retained in ignored evidence.

The explicit five-class batch passed **35/35**, XML20:08:26Z,
mtime20:08:26.781363Z (`local-test-xinKu5Ob`): helper4, Tor startup6,
archive capability3, transfer11, production snapshot11, no errors/skips.
Aggregate device time66.081s; capability16.747s, transfer5.664s. No JDI intervention,
new GPU fault or cgroup max/OOM event. The source image and all matrix positives
passed with the original pixel threshold after visual readiness. The cleanup helper
regression verifies normal DESTROYED callback under a busy queue and repeat-close
idempotence; existing cancellation/assertion tests passed. Evidence:
`.scratch/P-035-intel-regressions-2/`, including the temporary suite source/diff.
Removed exactly that temporary suite before the official full run, so ordinary test
discovery cannot duplicate its cases. No product code changed during these fixes.

### Current blocker: emulator graphics failure on Intel too

Third Intel full run (`local-test-Osjc3Awg`) ended with emulator SIGSEGV, not a
product assertion failure.56 completed cases reported no failures; XML20:14:39Z
(mtime20:14:40.018834Z) contains57 cases including one empty interrupted
ArchivePolicyProbeTest failure. gfxstream logs report failed EGL fence creation
and GLES null-context calls, matching the earlier NVIDIA emulator failure class.
No new kernel GPU fault or cgroup max/OOM event; memory.high had65373 events,
which records pressure but does not establish the crash cause. Owned cleanup
completed. JVM213/0 (cached), assembly passed, lint0errors/267warnings. Exact source
SHA256 `1514d3ac1e78639747eb4b884ec5deb3fada9e22f3fa6e4a770a3fb65a605a6c`;
evidence `.scratch/P-035-intel-full-3/`. The temporary batch selector is absent.

The35/35 focused batch remains valid. Do not restart the same full run or patch
application behavior to compensate for this host emulator failure. No Astra
implementation review or integration is claimed. Recommended next discriminating
experiment: install a separate user-owned copy of emulator37.1.11 (the preceding
stable series), retain Intel GLES/Vulkan-off and all runner resource limits, then
smoke plus a bounded repeat of the observed graphics workload before the full suite.
The [official release notes](https://developer.android.com/studio/releases/emulator)
list37.1.11 Stable; the [official archive](https://developer.android.com/studio/emulator_archive)
provides versioned packages. No documented Linux fix matching these logs was found;
this is a comparison, not a promised fix. Keep the installed SDK emulator and host
settings untouched. The user's earlier stop-on-failed-attempt instruction is a
reason to report this result and proposed next experiment before another run.

### User-requested newer emulator trial (2026-10-07)

User asked to try updating the failing emulator. Official repository metadata still
lists installed37.2.12/build16428233 as stable and37.3.3/build16489710 as the newer
preview. Select that newer preview in an isolated ignored SDK view, retaining the
installed SDK and the same API36 guest, Intel GLES/Vulkan-off,6144MiB admission and
runner caps. Package URL/checksums and unchanged-host plan are retained in
`.scratch/P-035-emulator-update-1/`. Verify the published archive size/SHA1, then
run guarded smoke, the ArchivePolicyProbeTest graphics workload, and only after
both pass the full suite. Kernel GPU monitoring and owned cleanup remain active.
A failure stops the experiment for a report; no same-profile repetition or product
patch to compensate. A preview pass would establish this workstation's tested
profile, not a documented fix or a claim of stable-channel support.

Newerpreview37.3.3 installed only in ignored isolated SDK view; archive size/SHA1
matches official metadata. Official smoke1/1 (XML20:35:00Z) and observed archive
policy graphics workload3/3 (XML20:37:55Z) passed, including the earlier interrupted
navigation case32.882s. Actual Intel hardware GLES3.0/Vulkan-off verified; no host
GPU fault/max/OOM in either run. Source hash remains1514d3ac1e78639747eb4b884ec5deb3fada9e22f3fa6e4a770a3fb65a605a6c.
Evidence `.scratch/P-035-emulator-update-{smoke,probe}-evidence-1/`.
Full suite now running with the same isolated candidate and official guards;
no full-suite pass or implementation approval is claimed yet.

Updated-emulator full run `local-test-jAPwWs6m` was deliberately stopped(exit143)
after56 completed cases with no reported assertion failures. There is no final
XML; do not count the interrupted run as a pass. The same archive navigation
probe advanced several internal actions very slowly, logged an Android system
watchdog, then a bounded5s ADB pid query timed out. No JDI attached, no emulator
SIGSEGV/null-context graphics error or host GPU fault observed. Cleanup completed;
ADB devices empty and no owned emulator/Java processes remain. Evidence:
`.scratch/P-035-emulator-update-full-evidence-1/`, including per-case logs, resource
snapshot, interruption record and actual monitor receipt. JVM213/0, lint0/267 remain.

Resource evidence is materially different from the short trial: peak4514054144B,
memory.high162021events, max/OOM0; swap reached its512MiB cap. At the diagnostic
snapshot, memory PSI full avg60=20.49% while CPU full avg60=0%; charged unevictable
shared memory1269506048B. The emulator raised requested2048MiB guest RAM to2560MiB.
These observations establish resource pressure during the slowdown, not the cause
of the watchdog or ownership/leak source of shared memory. The candidate update
has passed smoke/isolated workload but has not resolved full-run stability.

Stop here under the user's earlier failed-attempt instruction; no retry, code
patch, resource-limit relaxation, implementation review or integration. Recommended
next analysis: measure charged shared-memory growth at class boundaries and inspect
owned emulator mappings in one bounded reproduction, then choose full-suite batches
with a fresh emulator per batch if accumulation is confirmed. Keep every current
assertion, enumerate all required test identities, and retain the same resource caps.
Do not assume this is a product leak or promise batching fixes it without evidence.

### Authorized memory-limit restoration — 2026-10-07

After checking the earlier browser-coexistence measurements, the user instructed
"ok level it back up". Restore the earlier scope limits: MemoryHigh5GiB and
MemoryMax6GiB. Keep one worker, the reduced1536/512MiB build/device heaps,
512MiB swap,300%CPU and the approved6144MiB admission floor. This gives the
workload another1GiB before reclaim/throttling; it is not evidence that memory
pressure caused the latest watchdog or that a larger limit will resolve it.
Restoring the2GiB device heap would increase Gradle/emulator overlap unnecessarily;
changing the admission floor alone would not address scope throttling. Higher
caps allow greater host consumption, so retain all other bounds and cleanup.

Plan: update the scope properties, enforced hard-cap check and preflight summary;
update the existing fake-SDK assertions and current runner/handoff documentation;
run Bash syntax, Shellcheck and the fake-SDK refusal/cleanup checks. No actual
emulator, Gradle build or device retry is part of this configuration adjustment.
The earlier stop-on-failed-attempt instruction still applies to device work.

Validation: Bash syntax, Shellcheck and `git diff --check` passed. The existing
fake-SDK runner suite passed **13/13**, including actual cgroup high/hard limits,
heap/worker arguments, refusal paths and owned-process cleanup. The initial
sandboxed invocation could not access the user systemd bus/local sockets; the
ordinary-user host invocation passed in 18.818 seconds, with no root privileges,
real emulator or real Gradle build. A brief correction check confirmed the scope,
hard-cap verification, summary and current documentation agree. No device result
under the restored limits, implementation approval or integration is claimed.

### Authorized continuation with restored limits — 2026-10-07

The user instructed the orchestrator to continue, authorizing the next device run
after the discussed limit restoration. Run the ordinary full debug suite with the
existing isolated preview emulator and Intel GLES/Vulkan disabled, now at 5/6 GiB
soft/hard limits. Retain the smaller heaps, single worker, 6144 MiB admission,
512 MiB swap, CPU limits, all assertions and timeout/cleanup controls. No source
changes during the run. Preserve fresh source/runner identities and evidence;
record charged memory/shared-memory growth and emulator mappings at test-class
boundaries without attaching a debugger or altering guest behavior.

This compares the larger memory allowance against the prior pressured run; it
does not assume a memory leak or promise a fix. If it passes, inspect actual XML
identities/counts/timestamps, update evidence and proceed through the brief
correction check to fresh-context Astra/high review and approved local integration.
A failure stops this experiment for diagnosis; no repeated unchanged attempt or
further cap adjustment is implied.

### Focused test-window diagnosis during restored-limit run

The running full suite reports RootViewWithoutFocusException at
TorJavaScriptChoiceTest line326 in the blocked-provider cancellation test. Its
negative warning-title assertion uses Espresso's default Activity root while the
archive progress dialog owns focus. The provider is deliberately blocked until
Cancel/release; waiting longer for the obscured Activity cannot make that root
correct. The following Cancel action already selects the dialog root. This failure
is a test-window selection error, not an observed production script/policy defect.
Other warning-absence assertions in this class run without the import progress
dialog; do not change them indiscriminately.

After the current runner completes and cleanup is verified, select the actual
dialog root for this absence assertion. Preserve the negative warning check, real
Cancel action, provider-close/discard and subsequent fresh-import assertions. A
reflection-only dialog-field check would lose the real UI observation; increased
timeouts/retries would retain the wrong window. Run the full13-case consent class,
then the full ordinary suite on the corrected source, retaining all existing
limits and evidence. No app/src edit or second Gradle/emulator job during this run.

## Restored-limit result and complete batched validation — 2026-10-08

The user directed the orchestrator to continue after restoring 5/6 GiB soft/hard
limits. The monolithic run `local-test-osRk8X8H` reached its 15-minute connected
test timeout (exit124): 145 finished log cases, one reported Espresso root-focus
failure and one active BodyCaptureTest; no final XML. Source before/after remained
1514d3ac1e78639747eb4b884ec5deb3fada9e22f3fa6e4a770a3fb65a605a6c.
The previously stalled archive-navigation case finished in33.202 seconds.
Peak5378080768B, high1545698/max0/OOM0; minimum host available4844MiB,
swap near512MiB, final sampled memory PSI full avg60=12.57%. Charged shared memory
grew during the run (about2GiB at the end); ownership/leak cause remains unproven.
No host GPU fault or emulator SIGSEGV was observed. Owned cleanup completed.
Evidence: ignored `.scratch/P-035-raised-memory-full-1/`.

Correct the measured blocked-import negative assertion to select the focused
progress-dialog root; retain the real Cancel/provider-close/fresh-import checks.
The latest user instruction is to orchestrate continuation. The historical
"if this attempt fails stop" message was verified in history as a specific
2026-10-06 attempt, followed by subsequent continuation and completed P-029;
it is not a fresh requirement to ask after every routine correction.

Complete all209 ordinary identities in six sequential fresh-emulator batches:
40/40/40/40/40/9 cases, retaining the seven existing isolated-probe exclusions.
Each ordinary identity belongs to exactly one batch; all34 classes are included.
Local opt-in JUnit suite wrappers are supplied only by a diagnostic Gradle init
script, leaving ordinary discovery and production source sets unchanged. Diagnostic
runner copies preserve the official resource/admission/health/cleanup controls,
changing only root discovery, the local init script and smoke-class selector.
The first batch includes the complete13-case consent class and26-case native-form
class. Freeze source and suite identities across all batches, inspect fresh XML
identities/counts/failures/skips and verify the complete union before review.
This validates the complete ordinary regression set in batches; continuous
single-emulator full-suite stability remains explicitly unverified. No product
assertion, timeout or traffic expectation is weakened. No batch result is claimed
yet. Inventory and prepared selectors: `.scratch/P-035-batch-proposal-1/`.

### Verified active-document base correction — 2026-10-08

The brief implementer correction check found a reachable destination mismatch:
ArchiveDocument selects the first `base[href]` across jsoup's tree, including
template contents and foreign SVG elements. The actual compiled production reader
reproduction returns READY with https://template.invalid/x for a visible relative
anchor despite a subsequent active HTML base. Evidence is in ignored
`.scratch/P-035-base-diagnosis-1/`; the final reproduction uses the exact OkHttp5.5,
Okio3.18.1, jsoup1.23.2 and Mime4j0.8.15 artifacts. An initial standalone classpath
error was corrected and is not a product failure.

HTML's document-base algorithm uses the first descendant HTML base in the document
tree; template contents belong to a separate document fragment. Primary references:
https://html.spec.whatwg.org/multipage/urls-and-fetching.html#document-base-urls
and https://html.spec.whatwg.org/multipage/syntax.html#the-template-element-2.
jsoup represents template contents as descendants, so the index must explicitly
exclude them; foreign-namespace base elements must also be excluded. Existing
anchor selection already checks HTML namespace and excludes templates.

Choose the first active HTML base using those same document-membership guards.
Rejecting all documents containing templates would discard supported links without
addressing selection; changing the label/confirmation would still give the wrong
destination. Preserve first-active-base order, fallback saved location, canonical
URL/unsupported-base refusal and the existing inert/foreign-anchor exclusions.
The main risk is selecting a later base incorrectly or diverging from WebView.

Plan: add focused JVM regressions for inert-base fallback and foreign-base/first-
active-base selection, and one raw WebView interpretation case observing the real
scripts-off anchor destination before comparing the production index. Correct the
selector without changing SPEC. Run the meaningful regressions, assembly and lint
through the next guarded batch, then all210 ordinary identities on the corrected
source. The earlier two40-case batch passes remain valid for their earlier source;
they will not be called the final corrected-source union. Refresh the six-batch
inventory and freeze new suite/runner/source identities before further execution.
Independent implementation review count remains zero.

## Corrected-source regression continuation — 2026-10-08

The active-document-base correction passes all20 parser JVM cases; the guarded
build passes the complete216 JVM suite, assembly and lint0errors/267warnings.
The new scripts-off WebView interpretation case actually clicks two anchors and
observes https://active.invalid/x in both, agreeing with the production index.

The refreshed opt-in inventory includes all210 ordinary identities across34
classes, retaining seven isolated-probe exclusions. Six groups contain
40/40/40/40/39/11 cases. The earlier two40-case passes are prior-source baselines,
not part of this final union. Current source SHA256:
`203ba25b77ccc01169bae85f729dab9a978167a9adcfd0e42e57a2f7b75ef9a7`. Inventory: ignored
`.scratch/P-035-batch-proposal-2/`; raw receipts and XML:
`.scratch/P-035-regression-v2-batch-N/`. The queue verifies every fresh XML identity,
absence of failures/errors/skips/duplicates, and unchanged source before proceeding.
Batch5 passed39/39 (including all3 interpretation cases), with owned cleanup,
no GPU fault/max/OOM, peak5374885888B and minimum host available5945MiB.
Other corrected-source batches remain in progress; no final union or independent
implementation approval is claimed here. Continuous single-emulator stability
remains unresolved; these batches validate the complete ordinary assertions.

## Complete corrected-source validation — 2026-10-08

All210 ordinary device identities pass exactly once across the six sequential
fresh-emulator batches: no failures/errors/skips/missing/extra/duplicate cases,
fresh final XML, runner exit0 and unchanged before/after source for every batch.
Source SHA256 `203ba25b77ccc01169bae85f729dab9a978167a9adcfd0e42e57a2f7b75ef9a7`.
All216 JVM tests pass, assembly passes, lint0errors/267warnings. Bash syntax,
Shellcheck, changed-document link targets and `git diff --check` pass. SPEC retains
the approved SHA2563070b6dd0b9c39d9ba0f3c34fd7911028a944549ac5fc369d32b5da4b64d43ca.

| Batch | Exact device cases | XML timestamp UTC | Peak charged bytes | Minimum host available MiB |
| --- | --- | --- | --- | --- |
| 1 | 40/40 | 2026-10-07T22:42:03 | 5374844928 | 6192 |
| 2 | 40/40 | 2026-10-07T22:44:03 | 5374955520 | 6164 |
| 3 | 40/40 | 2026-10-07T22:36:34 | 5374869504 | 6359 |
| 4 | 40/40 | 2026-10-07T22:38:24 | 5374812160 | 6397 |
| 5 | 39/39 | 2026-10-07T22:34:58 | 5374885888 | 5945 |
| 6 | 11/11 | 2026-10-07T22:39:37 | 5374992384 | 6574 |

Every batch has max/OOM0 and no observed new kernel GPU fault; memory.high events
remain measurable. All owned emulators/Gradle jobs stop before review; final ADB
device list and emulator/Java process checks are empty. Source-bound receipts,
raw XML/per-case logs, actual renderer/resource samples and complete union are in
ignored `.scratch/P-035-regression-v2-batch-N/` and
`.scratch/P-035-batch-proposal-2/complete-result.json`. The optional installed
TalkBack1/1 result remains earlier focused evidence with its stated limitations.

This completes the ordinary regression assertions in batches. Continuous
single-emulator stability, pressure cause and shared-memory ownership are still
unresolved; no monolithic pass or universal privacy/minimum-API claim is made.
The brief implementer correction check caught and corrected the active-base
mismatch, then checked result/diff/document consistency. No separate pre-review
agent ran. Proceed to the first independent fresh-context Astra/high CLI review
on a frozen snapshot; no integration before its actual APPROVE.

## Independent implementation review 1 — REWORK, 2026-10-08

Fresh installed CLI thread `01a1188a-ed91-77f1-acef-87a67733be05`, actual
model `gpt-6-astra`, effort `high`, read-only snapshot. Base
d8f3b65e2b9a248b00f385c66c17ed7391774623; reviewed patch SHA256
748cd49eb6de01874329f68eb6f29bc209264c2ae5ee165921d46575bd61be27.
The reviewer independently verified346 manifest hashes, approved SPEC/source/patch
identities, device210 unique passes, JVM216 passes and lint0/267, and reproduced
two medium blocking destination defects with in-memory production compilation.
Raw verdict/events and actual runtime metadata: ignored `.scratch/P-035-review-1/`.

1. jsoup1.23.2 uses a deliberately nonstandard noscript island. Nested SVG base
   becomes HTML namespace and can replace the actual scripts-off document base.
   Removing noscript corrects the fixture; a legitimate HTML base inside noscript
   also remains significant, so simply ignoring those descendants is wrong.
2. Windows1252 query characters are passed to OkHttp's UTF8 URL resolution.
   The READY index contains caf%C3%A9 where a legacy-encoded hyperlink uses caf%E9.
   Title decoding tests and non-ASCII path coverage do not establish query identity.

Required: own reproduction and actual scripts-off click checks for these cases and
controls, correction, applicable validation and independent re-review. Continuous
emulator stability/minimumAPI are optional follow-ups, not these blockers. This is
substantive REWORK round1; proposal assessments are not implementation rounds.
No integration. SPEC is unchanged.

### Diagnosis and verification plan before correction

The remaining risk is interpretation authority: decoded text plus an HTML tree is
not necessarily the browser's active destination. The namespace fix alone cannot
repair jsoup's intentionally different noscript insertion mode. Its exact supplied
source exposes no scripting-mode switch; patching/forking the dependency or enabling
page scripts would add unsupported maintenance or violate the accepted snapshot
policy. An accepted snapshot may remain viewable with an unavailable index.

First reproduce using current production source and exact artifacts. Add bounded
raw scripts-off WebView observations for foreign-base/legitimate-base noscript and
Windows1252 raw/ASCII/already-percent-encoded queries, UTF8 controls and non-ASCII
paths. Preserve wrong-index observations as diagnosis, not a passing regression.
After observed renderer evidence, choose a compatible resolver or refuse affected
index/destination identities, preserving known safe anchors and clear feedback.
Do not merely hide noscript children and fall back to a different origin; a base
inside them can govern all other anchors. Do not transcode entire Windows1252 URLs
or double-encode percent escapes; paths and queries have different rules.

A minimal bounded option is unavailable indexing for noscript documents, with
continued snapshot display, and omitting unescaped non-ASCII legacy query references
(including unsafe HTML-base references). Full browser query encoding would need
unmappable-character/numeric-reference and scheme/base semantics; do not infer those
from a single café example. Compare actual rendering before selecting the option.
Then add meaningful JVM failures/controls and production native confirmation/wire
coverage for a safe already-encoded legacy query; re-run affected device classes,
complete JVM/build/lint and independent re-review. Preserve earlier full210
coverage as prior-source evidence; do not call it unchanged-source final coverage
after a correction. No SPEC amendment or provider/driver/limit change is selected.

### Verified renderer diagnosis and selected correction

Root's current-production standalone reproduction confirms both READY/wrong URLs.
A guarded5-case interpretation diagnostic (XML2026-10-07T22:57:18, exit0,
unchanged sourcec05137ed4d8f36aab5214cd34ebccc037e7cfadbba791635afa83236b4975a35)
actually activates both noscript fixtures and five charset/query/path controls.
Foreign-base noscript renders right.invalid/x while the index says wrong.invalid/x.
Legitimate HTML-base noscript renders/indexes legitimate.invalid/x. Windows1252
raw query renders caf%E9 while the index says caf%C3%A9. ASCII, percent-escaped
legacy, UTF8 query and legacy non-ASCII path controls match. These diagnostic
observations establish the defects; their pass is not corrected-product validation.
Evidence: ignored `.scratch/P-035-review-rework-1-diagnosis/`.

Select bounded refusal within B-4: snapshots containing noscript retain display but
return UNAVAILABLE without links; do not choose a false fallback base. Legacy
Windows1252 references containing unescaped non-ASCII query characters are omitted,
and unsafe HTML base references remove relative resolution rather than falling back
to saved origin. ASCII/percent-escaped queries, UTF8 queries and non-ASCII paths
retain established behavior. This sacrifices indexing of noscript snapshots and
unescaped legacy-query anchors rather than implementing unverified parser/encoder
semantics. Existing unavailable/omitted feedback explains the limitation.

Implement the noscript interpretation guard and encoding-aware query refusal at the
common reference resolution boundary. Add JVM negatives and safe-component/base
controls; upgrade the observed raw WebView diagnostics to actual corrected-index
assertions. Add production selection/confirmation with a percent-escaped legacy
query and assert one exact wire GET after consent. Validate complete parser/JVM,
assembly/lint and affected interpretation/snapshot device classes before re-review.
Retain the earlier210-case ordinary union as broad prior-source evidence; record
final-source affected checks explicitly. No SPEC change, page scripts, third-party
fork, request replay, traffic relaxation or resource-limit change.

Corrected standalone JVM coverage passes23/23 parser cases. Final device inventory
now contains213 ordinary identities (two interpretation regressions and one actual
legacy-query confirmation/wire regression added), with unchanged seven isolated
exclusions. Refresh complete ordinary coverage on the corrected parser in six
sequential batches40/40/40/40/38/15, rather than combine source identities. Start
with the interpretation batch, then imports/transfers, lifecycle, native/consent
and remaining regressions. All guards and assertions are preserved.

The first corrected-source interpretation batch passes38/38, including all5
renderer cases, and JVM219/lint0/267 pass. The next40-case batch reports39 passes
and one new wire-test setup failure before confirmation: its fixture row label
was Encoded, while selectOnlineDestination explicitly matches Visit plus exact URL.
The real list contained the correct percent-encoded URL. Correct only the fixture
label to the helper's established Visit convention; retain the exact destination,
zero-before-confirmation, one exact wire GET and no-UTF8-target assertions.
Raw failure/evidence: `.scratch/P-035-regression-v3-batch-3/`. Cleanup complete;
no source edit during the failed run. Freeze the test correction and refresh the
final complete213-case source identity in fresh evidence directories.

Primary interpretation references for the verified findings:
[HTML encoding-aware URL parsing](https://html.spec.whatwg.org/multipage/urls-and-fetching.html),
[URL query encoding](https://url.spec.whatwg.org/#query-state), and
[noscript semantics](https://html.spec.whatwg.org/dev/scripting.html#the-noscript-element).
The selected refusal avoids relying on unimplemented legacy encoding and jsoup's
explicit nonstandard noscript mode; actual provider observations remain the runtime
evidence for this work.

### Hostless absolute-reference diagnosis before further correction

The refreshed batches5/3 pass38/40 respectively on source
c3c994c8112b7b998f96fc9485b8879ef9d090c6c695b600cf44407fb0a27fac.
The actual production wire test now passes: one exact caf%E9 GET after native
confirmation, no UTF8 target. Queue was stopped before scheduling more batches
after a brief consistency check raised a separate reference-classification concern.
Current batch was allowed to finish/clean up unchanged.

The resolver treats every java.net.URI absolute reference as an independent
HTTP URL. An own offline probe shows https:target.invalid and https:/target.invalid
both publish https://target.invalid/. Browser special-scheme resolution can depend
on the saved base for these forms. Canonical https://target.invalid/ and //target.invalid/
are controls. Actual scripts-off activation is being compared through one local
opt-in probe, without app/src edits or a new production parser choice.

If confirmed, compare always delegating to base-aware OkHttp resolution against
rejecting hostless absolute references. The former still needs opaque-query legacy
encoding handling; a canonical absolute-authority guard excludes those uncertain
references and unsafe HTML bases while preserving ordinary relative/scheme-relative
and full HTTP(S) authority forms. Rejecting an unsafe base must not restore a saved
origin fallback. Add meaningful JVM/reference/base controls and an actual renderer
case before final validation/re-review; do not silently invent another host.

The first diagnostic preflight refused5984MiB available below the unchanged6144MiB
floor; no device/build ran and old copied XML is not diagnostic evidence. Host
read-only checks later confirmed9761MiB available and empty ADB after cleanup.
A fresh diagnostic directory was created; no threshold/process-kill/root/host
setting change. Evidence `.scratch/P-035-scheme-diagnosis-{1,2}/`.

The real scripts-off scheme probe passes1/1 with four actual activations,
XML2026-10-07T23:22:26, sourcec3c994c8112b7b998f96fc9485b8879ef9d090c6c695b600cf44407fb0a27fac
unchanged. Both hostless references render under saved.invalid (folder/root path
respectively) while the READY index chooses target.invalid. Full-authority and
scheme-relative controls match. Thus the wrong-origin concern is verified, not
a theoretical URL-standard disagreement. Choose a canonical absolute-authority
guard rather than reimplement special-scheme/opaque-query semantics; omit these
unsupported references and prevent unsafe-base fallback. Preserve canonical,
scheme-relative and ordinary relative behavior. Add one JVM regression with
reference/base/legacy-query controls and one actual interpretation case with all
four observed destinations; final inventory becomes214 device/220 JVM identities.
Only implementation review1 has run; this is a root correction-check finding,
not another substantive review round. No SPEC amendment.


## Final corrected-source verification — 2026-10-08

All214 ordinary device identities across34classes pass exactly once in six
sequential guarded fresh-emulator batches, with seven existing isolated exclusions.
Final XML is fresh; no failure/error/skip/missing/extra/duplicate case. Every runner
exits0 and before/after source hashes agree. Final app/src SHA256
`1059f718072c546bd4f6fb20facd796a88a552e55971bbfa2c8dd2b4260cad36`. All220 JVM tests pass; debug assembly passes and
lint reports0errors/267warnings. Standalone parser24/24, Bash syntax, Shellcheck
and git diff --check pass. SPEC retains the explicitly approved SHA256
3070b6dd0b9c39d9ba0f3c34fd7911028a944549ac5fc369d32b5da4b64d43ca.

| Batch | Exact device cases | XML timestamp UTC | Peak charged bytes | Minimum host available MiB |
| --- | --- | --- | --- | --- |
| 1 | 40/40 | 2026-10-07T23:35:30 | 5374255104 | 5038 |
| 2 | 40/40 | 2026-10-07T23:37:32 | 5374730240 | 5253 |
| 3 | 40/40 | 2026-10-07T23:29:45 | 5374873600 | 5436 |
| 4 | 40/40 | 2026-10-07T23:31:34 | 5374984192 | 5543 |
| 5 | 39/39 | 2026-10-07T23:28:11 | 5375094784 | 5074 |
| 6 | 15/15 | 2026-10-07T23:33:01 | 5374824448 | 5517 |

All batches retain MemoryHigh5GiB/MemoryMax6GiB,6144MiB admission, swap512MiB,
CPU300%, smaller heaps and owned-emulator cleanup. All have max/OOM0 and no
observed new kernel GPU fault; memory.high events remain measurable. Actual Intel
hardware GLES/preview37.3.3 is recorded per batch; installed stable emulator is
unchanged. No root/host-setting change. Continuous single-emulator stability and
shared-memory ownership remain unresolved; these results establish complete
ordinary assertion coverage in batches.

Final regressions cover noscript index refusal, legacy-query omission with exact
escaped-query wire confirmation, and hostless absolute-reference omission, plus
supported renderer/reference controls. Prior source210/213 results and diagnostic
wrong-index observations remain historical evidence. Source-bound receipts, XML,
resource samples and exact union: ignored .scratch/P-035-regression-v5-batch-N/
and .scratch/P-035-batch-proposal-5/complete-result.json. The earlier TalkBack1/1
remains focused evidence with its stated speech/source limitations. Runtime is
API36/x86_64 only; API26/ARM/16KiB compatibility remains separate work.

First implementation review returned REWORK; corrections are verified. The brief
implementer correction check verified source/result/spec/document consistency.
No separate pre-review agent ran. Status is in-review awaiting independent fresh
Astra/high re-review of this final snapshot; integration requires actual APPROVE.


## Independent re-review approval — 2026-10-08

Fresh read-only Astra/high CLI implementation review2 returned **APPROVE**, no
blocking findings and no missing required checks. Actual thread
`01a118bb-9367-7180-bce4-0410b0e8d00b`, turn
`01a118bb-9738-73c0-8d6c-27853e819989`; actual modelgpt-6-astra/efforthigh,
approvalnever/sandboxread-only. Reviewed base
`d8f3b65e2b9a248b00f385c66c17ed7391774623`, patch SHA256
`8df5757a0e725fa7b0430a5e59c3ef91d5c9125c33948eff170d54c5164141dd`;
diff since review1 SHA256
`5e4d0b3e2bb8dcd3c45f6ec842072aaf589a6c6ca118848324d82585db5e6376`.

Reviewer independently verified all346 file hashes,140 patch hunks, dependency
and approved SPEC/source identities; raw214 distinct ordinary device passes
across34classes, JVM220, assembly/lint0/267. Independently compiled and ran all24
parser tests using the supplied exact artifacts. Prior noscript and legacy-query
findings are resolved; the additional hostless-reference guard is supported by
JVM and actual renderer evidence. Ownership/confirmation/fixed routing/refusal
without replay/staging/ordinary controls meet the approved contract.

Optional follow-ups remain continuous single-emulator stability, minimum-API/other
provider coverage and TalkBack spoken output; no new claim is made for them.
No separate pre-review agent. Executable/SPEC snapshot unchanged after approval;
only this outcome/integration bookkeeping is added. Local branch commit and
fast-forward main follow; no push. Raw actual verdict/evidence is ignored
.scratch/P-035-review-2/.


## Local completion

Reviewed executable snapshot integrated on local main at `021ef3ee540a121d10a2189cd11870acabca24b2` after
fresh Astra/high APPROVE and all required checks. No push or release.
