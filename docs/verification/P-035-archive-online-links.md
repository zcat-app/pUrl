# P-035 archive snapshots and confirmed online links

Implementation validation is in progress; this is not an integration approval.
See [the ticket](../plan/tickets/P-035-archive-online-links.md) for the accepted
contract, implementation plan and independent review record.

## Environment and execution

API 36 x86_64 emulator, WebView 153.0.8010.36, JDK 25 and checked-in Gradle wrapper.
Runs use the official resource-aware runner with hardware GLES and Vulkan disabled,
6144 MiB admission and one job at a time. Earlier trials used 4 GiB high/5 GiB
hard; the current authorized profile uses 5 GiB high/6 GiB hard, retaining
1536/512 MiB build/device heaps, 512 MiB swap and CPU300%. Focused runner copies
change the class filter; complete batches additionally supply opt-in suite classes
through a local Gradle init script. Device XML timestamps/counts
are inspected independently of command exit status; emulators stop after each run.
The host's actual peak/minimum memory receipts are retained with each local run.
Earlier checks used NVIDIA; after a host GPU incident and a separate emulator
SIGSEGV, the user authorized Intel hardware. Intel Iris Xe/Mesa25.2.8 is verified
in the emulator log. The Intel smoke passed1/1; monitoring observed no new kernel
GPU fault during the smoke and subsequent completed archive run. No root, driver
or power-setting change occurred. These runs do not prove long-term GPU stability.

## Measured interpretation and bounds

- `ArchiveInterpretationTest`: 2/2. With an explicit later MIME root, WebView still
  displayed the first part. Acceptance therefore requires the first HTML part and
  any explicit root to agree. UTF-8 HTML/MHT and Windows-1252 MHT title controls
  matched. Other encodings can render but do not receive a trusted link index.
- Production JVM checks cover immutable results, root/header ambiguity, canonical
  HTTP(S) destinations, relative/base/fragment handling, omitted unsupported links,
  cancellation and finite byte/part/header/HTML/link limits.
- A separate 128 MiB-heap JVM processed repeated implicit HTML nodes at 512 KiB,
  1 MiB and 2 MiB. All returned LIMITED without links; observed parsing times were
  1218/1481/1724 ms, peak RSS 74116/88636/131220 KiB. These are observations, not
  universal allocation or deadline guarantees.
- jsoup's documented Android NIO desugaring is enabled using desugar_jdk_libs_nio
  2.1.5. Build/D8 succeeds with minSdk 26. Runtime testing here is API 36 only;
  an API 26 device and other WebView providers have not been exercised.

## Production focused device checks

The corrected eleven-test run with XML timestamp `2026-10-07T19:21:52` and mtime
`19:21:53.756759Z` passed without failures, errors or skips on Intel. It exercised
the real import path and actual ArchiveOnlineActivity:

- Touch, keyboard and accessibility actions select and confirm exact URLs. Cancel
  and selection send nothing. A changed global route does not change the parent's
  confirmed Direct route. Back retains the parent's snapshot.
- Duplicate delivered confirmation callbacks authorize only one GET. Pause and
  replacement invalidate old confirmations.
- The endpoint observes a fresh GET, empty body, no archive referrer/origin/MIME
  metadata, and the ordinary stored synthetic cookie. URL query duplicates survive;
  fragments stay in the viewer URL rather than the wire request.
- A conflicting native route prevents the Direct child from loading. Releasing
  that route and Retry send nothing; a separate explicit Load reaches the endpoint.
- Rejected format, accepted snapshot with unavailable index and accepted snapshot
  with unresolved links have distinct feedback.
- An actual WebView-saved image renders after import with global scripts off and
  no refetch. Missing HTTP images/styles/frames, unrelated file/provider resources,
  inline scripts, automatic refresh and actual GET/POST form activations produce no
  observed destination requests. Data-image pixels provide a rendering positive.
- A local section activation produced no network and retained the staged document
  URL. Successful scrolling was not established; no online fallback is attempted.

Earlier class runs failed UI lookup/keyboard-focus assumptions and an image positive
before import. The latter passed alone and then in the complete ten-test run after
waiting for the actual foreground/visual state. Do not attribute that failure to a
proven image-policy defect. Failure diagnostics remain in the test for recurrence.

## Remaining validation

Installed TalkBack 16.0.0.738667889 passed the opt-in real double-tap path (1/1,
XML `2026-10-07T17:45:57`): native Links, destination, Cancel, and Open online;
one actual child GET only after confirmation. Initial attempts were blocked by
first-run notification permission/foreground setup, corrected with temporary,
restored emulator permission and touch-exploration readiness. Available AX destination
text and gestures are checked; spoken-audio quality is not measured headlessly.

The Tor/form class completed 26 tests with one native-list tap/setup failure; the
other 25 passed, including public-route-extra rejection, non-exported child metadata,
scriptless archive lifecycle and the migrated ordinary Tor lifecycle checks. The
remaining archive case passed in isolation after foreground/visual synchronization
and scroll-to (`2026-10-07T17:59:33`). It verifies unavailable-Tor refusal, recovery
without replay, child-owned script consent, selected SOCKS delivery and Back.
An earlier partial run ended in a host emulator graphics SIGSEGV; it is not a pass.

The expanded eleven-test archive class completed10/11 on Intel. All four locales
at2x font passed with native scrolling to Cancel; actual in-page form/section touch,
image positives and stale Cancel protection passed. The remaining keyboard failure
was traced to Enter sent before the dialog gained window focus: the locally focused
list received no key event. Waiting for input-window focus then passed the isolated
case1/1 (XML19:20:12Z). The corrected whole class then passed11/11 (XML19:21:52Z).

The first full suite timed out without final XML; it is not a pass. It exposed
obsolete archive JavaScript-consent expectations, now migrated to the approved
fixed snapshot contract while preserving ordinary-browsing consent checks. The migrated consent class passed13/13 (XML19:23:27Z, mtime19:23:28.604689Z),
including blocked-provider cancellation, both routes/preferences, recreation and
ordinary browsing consent. The full transfer/debugger/redirect regression result
remains pending. The next Intel full run was stopped after28 completed cases
because TorStartupTest's `settle()` waited indefinitely for whole-app idle. JDI
showed `Instrumentation.waitForIdleSync`; UI frame counts continued increasing,
with no ANR or new GPU fault. The resulting29-case XML includes one interrupted
failure and is not a suite result. A test-only correction uses the existing bounded
UI dispatcher and retains all traffic/no-replay assertions. The focused Tor class then exposed the same idle prerequisite in ActivityScenario.close.
Normal Activity.finish is now requested through bounded dispatch before that case
closes; ActivityScenario still tracks destruction. The revised Tor class passed6/6
(XML19:40:20Z), with the connection-loss case finishing in1.722s. A later full run reached73 completed cases before the same framework-close wait
in archive export; it was stopped with74-case interrupted XML, including the old
source-image positive failure. Shared opt-in normal-finish cleanup now covers the
affected archive/Tor classes; an explicit five-class batch passed35/35
(XML20:08:26Z, mtime20:08:26.781363Z): helper4, Tor6, capability3, transfer11,
snapshot11. Capability16.747s, transfer5.664s. The helper test checks the normal
DESTROYED callback under a busy queue. The image threshold is unchanged; foreground/
visual readiness and a bounded positive observation replace the fixed delay.
Temporary batch selector was removed before the next full run. That full run crashed in the emulator's GLES engine after56 completed cases
without reported assertion failures. XML57cases includes one empty interrupted
case (mtime20:14:40.018834Z), so there is still no full-suite pass. No new host
kernel GPU fault or OOM/max event was recorded. High-memory-pressure events occurred;
the cause of the graphics crash is unproven. It resembles the NVIDIA emulator
null-context failure despite Intel selection. No further same-profile retry is
selected; compare an isolated preceding stable emulator version before another
full run. JVM213/0 and lint0errors/267warnings remain confirmed. Independent Astra implementation review has not run. Proposal-review corrections are recorded separately and cannot
serve as implementation approval.

## Limits

Synthetic endpoint observations do not establish native Tor circuit readiness,
all-process offline operation, DNS/Safe Browsing containment or cookie-profile
isolation. Standalone HTML no longer has neighboring-file access. Unsupported
MIME structures reject before display; supported snapshots may have limited or
unavailable indexes. The native list may include hidden anchors and omit unsupported,
unresolved, duplicate or unsaved links. Every listed destination means online,
even when it points to the saved page or one of its sections.

## Newer emulator trial — 2026-10-07

User requested an update after the stable emulator graphics crash. Installed
stable37.2.12 remains untouched. Official Google repository metadata supplies
newerpreview37.3.3/build16489710, downloaded to an isolated ignored SDK view;
archive353959232bytes, publishedSHA1ae4d823db841f6b527fe09115cc9defbfaf24a85 verified.
Intel hardware GLES/Vulkan-off and all official runner guards are unchanged.
No root, driver, power or production/test source changes were made for this trial.

- Official smoke:1/1, no failures/errors/skips, `local-test-9qNad4Rg`;
  XML20:35:00Z, mtime20:35:02.047089Z. Evidence
  `.scratch/P-035-emulator-update-smoke-evidence-1/`.
- ArchivePolicyProbeTest graphics workload:3/3, no failures/errors/skips,
  `local-test-mbIxudXk`; XML20:37:55Z, mtime20:38:10.387436Z.
  Previously interrupted navigation case completed32.882s. Evidence
  `.scratch/P-035-emulator-update-probe-evidence-1/`.
- Actual emulator logs confirm37.3.3, Google(Intel)/Mesa IrisXe GLES3.0;
  Vulkan disabled. Both runs have no new host GPU fault or cgroup max/OOM event.
  memory.high events1345/2046 record pressure; peaks4301467648/4301242368bytes.
- Source identity in both receipts is the unchanged
  `1514d3ac1e78639747eb4b884ec5deb3fada9e22f3fa6e4a770a3fb65a605a6c`.
  JVM213/0 and lint0errors/267warnings remain confirmed; assembly passed.

Full suite started after these passes. Preliminary passes do not establish full
regression success or prove the earlier crash's cause. Preview availability is
verified from Google's repository metadata; this is not a stable-channel upgrade.

The newer-preview full run `local-test-jAPwWs6m` was deliberately stopped(exit143),
56 completed log cases, no reported assertion failures, one active archive navigation
case and **no final XML**. It is not a full-suite pass. Detailed logs showed slow
internal-action progress followed by guest watchdog/5s ADB query timeout. No new
host GPU fault, emulator SIGSEGV or GLES null-context error was observed. No JDI
attachment occurred (the preliminary pid query timed out). Official cleanup finished,
no devices/owned emulator/Java processes remain. Evidence:
`.scratch/P-035-emulator-update-full-evidence-1/`.

Peak4514054144B; high162021events; max/OOM0; swap filled512MiB. Diagnostic memory
PSI full avg60=20.49%, CPU full avg60=0%, unevictable shared memory1269506048B.
Requested guest RAM2048MiB was raised by the emulator to2560MiB. Resource pressure
is measured; watchdog cause and shared-memory ownership/leak are not established.
The update did not supply a valid full result. No further run or review is started.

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

## Independent implementation review and verified rework — 2026-10-08

Fresh Astra/high CLI review1 returned REWORK for two medium destination defects,
after independently verifying the prior source manifest/SPEC/diff and device210,
JVM216/lint0/267 results. Thread01a1188a-ed91-77f1-acef-87a67733be05; reviewed
patch748cd49eb6de01874329f68eb6f29bc209264c2ae5ee165921d46575bd61be27.
No independent approval or integration occurred. See the ticket for exact findings
and before-coding alternatives/verification plan.

Own production reproduction and actual scripts-off activation confirm both.
Diagnostic interpretation5/5, XML2026-10-07T22:57:18, preserves wrong-index logs
and matching controls; it is not a corrected-product pass. A noscript SVG base
changed indexed right.invalid/x to wrong.invalid/x. Windows1252 raw query café
rendered caf%E9 but indexed caf%C3%A9. Legitimate-noscript base, ASCII, escaped
legacy query, UTF8 query and legacy non-ASCII path controls were observed separately.
Ignored evidence: `.scratch/P-035-review-rework-1-diagnosis/`.

Correction preserves display but makes noscript indexes unavailable, because jsoup
deliberately differs from browser parsing and a contained base can affect all anchors.
Legacy unescaped non-ASCII query references are omitted rather than re-encoded;
unsafe HTML bases prevent relative resolution rather than falling back to saved
origin. This is an explicit index capability limit. Already-escaped/ASCII queries,
UTF8 queries and non-ASCII paths retain established behavior. Current standalone
parser tests pass23/23. Renderer diagnostics now assert corrected refusal/matching
controls; production selection/confirmation/wire has an exact encoded-query regression.
Final213-case ordinary source-bound batches, JVM219/assembly/lint and independent
re-review are in progress. Earlier210 cases remain prior-source regression evidence.
No SPEC change, page-script enablement or new traffic/routing permission.


## Final reference-boundary correction and validation in progress

The brief implementer correction check also found hostless absolute HTTP(S)
references whose java.net.URI classification selected a different host from the
actual scripts-off browser. A fresh diagnostic1/1, XML2026-10-07T23:22:26, observed
four activations on unchanged sourcec3c994c8112b7b998f96fc9485b8879ef9d090c6c695b600cf44407fb0a27fac:
https:target.invalid and https:/target.invalid resolved under saved.invalid in the
browser while the index chose target.invalid. Canonical full-authority and
scheme-relative controls matched. The earlier diagnostic preflight refused below
the unchanged6144MiB floor; no build/device result came from that attempt.

The final resolver omits unsupported hostless absolute references and refuses
unsafe HTML-base fallback. One JVM and one renderer regression check those
negatives and canonical/relative/legacy-query controls. Standalone parser24/24
passes; the final inventory is214 ordinary device cases across34classes, with
the same seven isolated exclusions. Complete final-source guarded batches are
running before fresh independent re-review. Prior213/210 counts are historical
candidates, not the final-source result. SPEC remains unchanged.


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
