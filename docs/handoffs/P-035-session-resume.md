# P-035 session handoff — updated 2026-10-08

## Start here

Repository: `/home/ubuntu5/Projects/open/android/pUrl`.
Inspect Git state first. Read `AGENTS.md`, this handoff, the authoritative
[P-035 ticket](../plan/tickets/P-035-archive-online-links.md),
[verification](../verification/P-035-archive-online-links.md), then
`.scratch/journal/06-archive-safety/decisions.md` and
`.scratch/journal/08-emulator-gpu/decisions.md`.
Read [architecture](../ARCHITECTURE.md) and relevant SPEC before behavior changes.

**P-035 is complete and locally integrated.** Fresh Astra/high re-review2
returned APPROVE after214/214 ordinary device and220 JVM passes, assembly/lint0/267.
Integration commit `021ef3ee540a121d10a2189cd11870acabca24b2`; no push/release. This note preserves historical
trial/rework evidence; its final completion supersedes old stop/pending instructions.
The user authorized continued orchestration into compatibility (P036) and approved
the independently reviewed bookmark D2 amendment (P037 isolated implementation).

## Historical preserved Git state (before completion)

- Branch: `codex/archive-online-links`.
- HEAD and main: `d8f3b65e2b9a248b00f385c66c17ed7391774623`.
- Existing modified and untracked production, device/JVM test and documentation
  files belong to the ongoing P-035 work. Nothing is staged. Preserve everything;
  do not reset, stash, start over or create a replacement checkout for implementation.
- No P-035 commit, integration or push. Implementation Astra review1 returned REWORK; corrected-source re-review is pending.
- Historical update-trial source SHA256: `1514d3ac1e78639747eb4b884ec5deb3fada9e22f3fa6e4a770a3fb65a605a6c`.
  Identity algorithm: sorted repository-relative `app/src` file paths; hash each
  UTF-8 path + NUL + raw bytes + NUL. Source unchanged throughout update trials.
- Exact B-3/B-4 amendment was conditionally approved after independent proposal
  evaluation and verified corrections, and is already applied. SPEC SHA256:
  `3070b6dd0b9c39d9ba0f3c34fd7911028a944549ac5fc369d32b5da4b64d43ca`.
  **No further SPEC edits are authorized**, including accuracy fixes.

## User constraints and process

- Never use root, sudo, pkexec, administrator dialogs, driver/power/kernel changes
  or persistent network-permission changes. Per-command host execution means the
  ordinary UID 1000 user; it is not permission to obtain root.
- NVIDIA caused a laptop GPU/desktop failure earlier. The user authorized Intel
  hardware. Keep NVIDIA unused. No forced software rendering fallback.
- One Gradle/emulator job at a time through the official runner. Never edit
  `app/src` or invoke another Gradle command, especially `gradlew --stop`, while
  device work runs. Inspect actual XML counts, identities and timestamps yourself.
- User-approved admission floor is **6144 MiB**, superseding the old 8 GiB floor.
  MemoryHigh 5 GiB / MemoryMax 6 GiB / swap 512 MiB / CPU 300%; one worker,
  no-daemon; build heap 1536 MiB, connected heap 512 MiB. Wait below admission;
  do not bypass the guard or relax caps without authorization.
  The user authorized restoring the previous 5/6 GiB caps on 2026-10-07 after
  this handoff was written. Earlier P-035 evidence used the 4/5 GiB caps;
  no device retry under the restored caps has run. Reduced heaps and admission
  floor remain in place, and device retries still require direction.
  Bash syntax, Shellcheck and the 13 fake-SDK runner checks passed for this
  restoration; these are configuration checks, not device regression evidence.
- No separate pre-review agent. Do domain/causal analysis, alternatives, risks,
  ordered implementation and meaningful tests before substantive coding. A brief
  implementer correction check leads directly to the independent review gate.
- Reassess the original approach after three substantive REWORK rounds, sooner
  when evidence contradicts the premise. Do not repeatedly patch lower-level
  symptoms. P-035 implementation review count is currently **zero**.
- The user previously said: **“if this attempt fails stop, we need to talk.”**
  Latest attempt failed to produce a full result and was stopped. Report the
  evidence and a concrete next experiment before launching another device run.
  Handoff creation does not authorize another retry or a resource-policy change.

## Implementation already present

Imported MHT and standalone HTML use fixed local snapshot policy: scripts/DOM
storage off, embedded images on, bounded immutable owned staging. Refuse HTTP(S)
resources, unrelated local files/providers and in-page online navigation before
adapter/debugger admission. Local display does not wait for Tor readiness.

Native Links has uniform **Open online** semantics, including supported resolved
section URLs. Selection requires current destination/route confirmation and
shared-cookie/fresh-GET disclosure. Cancel, stale document/dialog callbacks and
duplicate activation cannot open a child. A non-exported `ArchiveOnlineActivity`
inherits ordinary browsing with a fixed Direct/Tor route and its own normal
JavaScript choice. Tor unready/conflict recovery never replays a refused visit.
Parent staging and route lease survive the child while the parent remains alive.

Key new files: `ArchiveDocument.java`, `ArchiveLinksController.java`,
`ArchiveOnlineActivity.java`, `ArchiveDocumentTest.java`,
`ArchiveSnapshotDeviceTest.java`, `ArchiveInterpretationTest.java`, and optional
`app/src/archiveAccessibility/`. Changes also cover import worker/ownership,
WebActivity/Tor route hooks, manifest/layout, four locales and documentation.
Parser budgets/format rules and limitations are in the ticket; do not claim
all-process offline isolation, isolated cookies or universal MIME support.

Recent test corrections address measured harness issues, not production rendering:

- Keyboard activation now waits for the actual dialog window focus.
- Large-font Cancel uses the real native scrollable button area.
- Short UI actions use `BoundedActivityAction`; shared opt-in `finishBeforeClose`
  requests normal Activity.finish before framework close's whole-app idle wait.
  ActivityScenario retains lifecycle tracking. Cleanup is scoped to living scenarios.
- Source-image positive waits for foreground/visual readiness and bounded pixels
  with the original color/count threshold, not a relaxed assertion.
- Temporary `P035FocusedSuite.java` was removed before ordinary full discovery.
  Its evidence copy exists; do not reintroduce duplicate suite discovery.

## Verification results and evidence

All evidence paths below are ignored local directories, not committed artifacts.
Do not overwrite old receipts or run historical wrappers that reuse output paths.

| Check | Actual result | Evidence |
| --- | --- | --- |
| JVM | 213 tests, no failures/errors/skips; unchanged tasks may be cached | Latest update evidence contains JVM XML |
| Assembly / lint | Passed; lint 0 errors / 267 warnings | Latest update evidence contains build log/lint XML |
| Five-class focused batch | 35/35: helper 4, Tor startup 6, archive capability 3, transfer 11, snapshot 11 | `.scratch/P-035-intel-regressions-2/`; XML 20:08:26Z, mtime 20:08:26.781363Z |
| Tor JavaScript consent | 13/13 | `.scratch/P-035-intel-consent-1/`; XML 19:23:27Z |
| Parser/render interpretation | 2/2 | `.scratch/P-035-interpretation-1/`; XML 16:33:11Z |
| Real installed TalkBack | 1/1; actual double taps, Cancel zero request, confirmed child GET; spoken audio quality unmeasured | `.scratch/P-035-talkback-3/`; XML 17:45:57Z; predates stale-Cancel guard, later negative checks cover guard |
| Earlier Tor/form class | 26 cases / 1 first-tap setup failure; affected Tor/archive case then passed alone | `.scratch/P-035-tor-link-1/`; isolated XML 17:59:33Z; aggregate current-source result still missing |
| New emulator smoke | 1/1 | `.scratch/P-035-emulator-update-smoke-evidence-1/`; run `local-test-9qNad4Rg`, XML 20:35:00Z, mtime 20:35:02.047089Z |
| New emulator archive graphics class | 3/3 | `.scratch/P-035-emulator-update-probe-evidence-1/`; run `local-test-mbIxudXk`, XML 20:37:55Z, mtime 20:38:10.387436Z |
| Latest full attempt | **Interrupted, no final XML, not a pass** | `.scratch/P-035-emulator-update-full-evidence-1/`; run `local-test-jAPwWs6m`, stopped exit 143 |

Earlier full attempts are failures/interrupted diagnostics, not regression passes.
In particular `.scratch/p029-full-4.log` from the old P-029 session has no result;
ignore it. P-029 later completed using its own authoritative results.

## Latest emulator update and failure

Installed stable emulator is **37.2.12/build 16428233**. It remains untouched.
User asked to try an update; official metadata supplied newer **37.3.3 preview /
build 16489710**, installed only at:

`.scratch/P-035-emulator-update-1/sdk/emulator/`

Other SDK components in this isolated SDK view link to the existing SDK. Metadata,
plan and archive-integrity receipt are in `.scratch/P-035-emulator-update-1/`.
Published archive size 353959232 bytes and SHA1
`ae4d823db841f6b527fe09115cc9defbfaf24a85` were verified.
Official sources: [release list](https://developer.android.com/studio/releases/fixed-bugs/emulator/37)
and [repository metadata](https://dl.google.com/android/repository/repository2-3.xml).
This is a preview trial, not a stable-channel upgrade or documented crash fix.
The earlier proposed 37.1.11 downgrade comparison was never run and is superseded.

Actual new-emulator logs confirm Intel Iris Xe/Mesa 25.2.8 hardware GLES 3.0,
Vulkan disabled. API 36 x86_64 guest, WebView 153.0.8010.36, JDK 25.
Requested guest RAM 2048 MiB is raised by the emulator to **2560 MiB**.

Latest full run started 20:38:21Z and cleanup finished 20:48:43Z. After 56
completed cases with no reported assertion failures, the active
`ArchivePolicyProbeTest.navigationProvenanceAcrossRealInputMethods` advanced
internal actions slowly, logged an Android system watchdog timeout, then a
bounded 5-second ADB pid query timed out. The isolated same class had passed 3/3;
the navigation case took 32.882 seconds there. Full attempt was deliberately stopped.
No final XML was produced. No debugger attached: the preliminary pid query failed.

Measured full-run resource evidence:

- Peak 4514054144 bytes; memory.high 162021 events; max/OOM zero.
- Scope swap reached its 512 MiB cap.
- Diagnostic memory PSI full avg60 = 20.49%; CPU full avg60 = 0%.
- Charged unevictable shared memory = 1269506048 bytes (about 1.18 GiB).
- No emulator SIGSEGV/GLES null-context error or new host GPU fault observed.

This establishes resource pressure during the slowdown. It does **not** identify
shared-memory ownership/leak or prove the watchdog's cause. Preserve that distinction.
The new emulator passed short checks but has not resolved full-run stability.

Contrast with the preceding stable Intel full run `local-test-Osjc3Awg`:
emulator process SIGSEGV/GLES null-context errors after 56 completed cases;
57-case XML included an interrupted empty failure. Evidence
`.scratch/P-035-intel-full-3/`. No host GPU fault/OOM there either. Earlier NVIDIA
host PCI/Xid79 incident is a separate failure, recorded in
`.scratch/P-035-gpu-incident-20261007/`.

Owned cleanup is complete. Rechecked for this handoff: ADB has no devices and no
emulator/Java test processes remain. No source edits occurred during any update run.

## Next step requiring discussion, then completion path

Do not blindly rerun the full suite, change production behavior, relax assertions,
raise caps or switch drivers. Recommended next analysis: one bounded reproduction
with normal-user measurements of charged shared-memory growth at class boundaries
and emulator mappings while alive. Compare baseline versus growth before choosing
an intervention. Current evidence suggests accumulation/pressure but does not prove it.

If accumulation is confirmed, evaluate full-suite batches with a fresh owned
emulator per batch, maintaining current caps and every assertion. First enumerate
all ordinary-suite test identities and exclusions, then verify complete fresh XML
coverage without gaps/duplicates. This is a proposal, not an executed or approved
replacement for required full regression. Obtain direction under the earlier
stop-on-failed-attempt instruction before another device experiment.

Once required regression evidence is valid:

1. Update ticket/results/architecture as needed; brief correction check.
2. Refresh `.scratch/p035-freeze-review.py` and
   `.scratch/P-035-review-validation.txt`: both are drafts and lack latest complete
   outcomes. `.scratch/P-035-review-1` does not exist; no review packet is frozen.
3. Freeze a fresh snapshot copy, including new files and exact-source evidence.
   Run fresh-context installed Codex CLI `gpt-6-astra`, reasoning `high`, read-only,
   following [reviewer procedure](../process/reviewer-prompt.md). No pre-review agent.
4. Record actual run/model/effort/diff/verdict. If model unsupported with a ChatGPT
   account, retry once, then ask the user. Proposal reviews cannot approve code.
5. Integrate **only APPROVE with required checks passed**: commit on current branch,
   fast-forward main, no push. No integration while full validation is missing.
6. Continue remaining topics: 07 device/ARM/16 KiB compatibility, 09 bookmark editing,
   11 layouts/accessibility, 12 cleaning explanations/undo, 13 offline transfer.
   Topic 07 read-only inventory exists at `.scratch/07-compatibility/`; no runtime pass.

Installed reviewer CLI:
`/home/ubuntu5/.nvm/versions/node/v22.17.0/bin/codex`.
Review uses a separate snapshot and stdin packet, not inherited session history.
Exact parser artifacts for the packet: `.scratch/P-034-dependencies/jsoup.jar`
(1.23.2), `jsoup-sources.jar`, `mime4j-0.8.15.jar`, `mime4j-0.8.15-sources.jar`.
The older `mime4j.jar` is 0.8.14 and is the wrong artifact.

Existing monitor scripts under `.scratch/P-035-emulator-update-{smoke,probe,full}-1/`
are historical wrappers with fixed output paths. Inspect them; **do not rerun them**.
Create fresh evidence paths for any later authorized experiment. All current jobs
are stopped, and no fresh-session work is queued automatically.

## Subsequent continuation — 2026-10-08

The user directed orchestration after restoring the5/6GiB caps. Monolithic run
osRk8X8H timed out after145 finished log cases, with one measured Espresso root
selection failure and no final XML; cleanup complete. Evidence is in
`.scratch/P-035-raised-memory-full-1/`. A test-only root-selection correction
preserves the negative/Cancel/provider-close/fresh-import assertions. Complete
regression validation is continuing in six opt-in fresh-emulator batches covering
all209 ordinary identities once; no batch pass or implementation review yet.
Continuous single-emulator stability remains unresolved. The old stop-on-failure
message concerned a specific2026-10-06 attempt; the current user explicitly
directed continuation. See the updated ticket for the current execution plan.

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

## Local completion — 2026-10-08

P035 integrated locally at `021ef3ee540a121d10a2189cd11870acabca24b2`; no push.
Finalsource1059f718072c546bd4f6fb20facd796a88a552e55971bbfa2c8dd2b4260cad36,
Astra/highAPPROVE thread01a118bb-9367-7180-bce4-0410b0e8d00b,214device/220JVM.
Continue authorized ordered orchestration; no routine permission stop.
