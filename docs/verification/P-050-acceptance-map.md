# P-050 acceptance map — 2026-11-02

Base74da8ef. The user authorized completion, reconciliation, missing offline
checks, independent review and local integration. The approved narrow U-2
System WebView HTML-select-picker exception is adopted fromafbb874. Current
four-language app copy is retained from P-057; no older paragraphs are restored.
Production Java/layouts/resources are unchanged. Final independent Astra/high review is **APPROVE**.
C01 stays deferred. No network testing, push or release.

## Requirement-to-evidence reconciliation

| Contract | Evidence and current disposition |
| --- | --- |
| U-2.1 default-on/persistence/failure | Unchanged Store/Policy source; prior Store regressions retained. API30/API36 actual fresh-install defaults pass. Both old choices pass rejected-save, unrelated-preference persistence and actual distinct-process restart. Current native Settings failure/state checks pass. |
| U-2.2 initial app windows | All20 manifest Activities resolve initial hooks;25 secure-dialog helper call sites; central helper is the only actual Dialog.show. P-054's independent per-Activity composition reviews are reused. Current API30/API36 native initial-window/dialog/screenshot/editor-toolbar checks pass. This is source composition plus representative native pixel evidence, not screenshots of every screen. |
| U-2.3 live changes/no replay | Current native two-task/Window-owner checks pass in both cells without recreation or draft loss. Source refresh iterates every live registered Window without visibility/multi-window branches. Core code is unchanged and invokes no navigation/renderer/transfer command. Historical retained-viewer evidence keeps its original scope; no network case is repeated. No simultaneous physical split-screen observation is claimed. |
| U-2.4 recording/Recents | API30 and API36 finite recording frames show OFF controls and no protected marker, including capture started protected and protection enabled during capture. Actual native Recents has an OFF-positive owned card, absent protected marker and absent protected marker after recreation. Restore requests ordinary Window policy; cached thumbnail replacement is not required immediately, as the SPEC explicitly states. |
| U-2.5 honest boundary | Approved exception/provenance retained; current P-057 warning includes screenshots, recordings and sharing in all four languages/both designs. Prior failed native-picker measurements remain exposure evidence, not hidden-pixel passes. Current viewer-body observations and provider limits retain exact scope. |
| U-2.6 accessibility | Reuse P-054/P-057 layout/wording and later P-058/P-059 installed-TalkBack observations in both designs. Existing isolated Nokia APK/source match; current authority is still missing (default on), prep scripts contain no protection writes, and actual Settings Window has SECURE. Current native four-locale keyboard/node checks pass. Actual Nokia/API34 magnification is active at1.8957×; the user confirms readable text and reachable lower controls with one-finger scrolling. Two-finger panning was not established. |

The prior [November1 map](P-050-completion/prior-acceptance-map-20261101.md) and
[reconciliation](P-050-completion/evidence-reconciliation.md) preserve earlier
gates, old review scopes, actual failures and the disposition of over-strict test
expectations. No historical failure is relabelled as a clean run.

## Current results and limits

- API30 policy:7 native methods pass. API36 policy:7 pass.
- Fresh default and actual process restart: each cell has a fresh-default pass
  and4 old-false/old-true rejected-save/restart phase passes. These are phase
  invocations, not distinct-method counts.
- API30 recording:29 transition frames9.31s and7 ON-before frames3.36s; OFF
  controls positive, protected-red0. Its enclosing old batch fails later; only
  the independently verified component result is carried forward.
- API30 Recents: actual owned card/task has OFF2952 marker samples, ON0 and
  ON-after-recreation0. The original failed method's final immediate-new-OFF
  thumbnail demand was inconsistent with U-2.4 and remains preserved as a failure.
- API36 corrected recording/Recents batch passes. Host analysis decodes26
  transition frames9.42s and8 ON-before frames3.58s; OFF controls positive,
  protected-red0. All decoded frames are checked within actual marker bounds,
  with quarter-size spatial sampling/tolerance25; this is a finite observation.
- Ordinary debug/test assembly, lint and11 Store JVM methods pass. Normal app
  APK hash9be37714… is byte-identical to current-main P-058/P-059 integration.
  Checked test/diagnostic descriptors are absent from production DEX.

JDK25, pinned local tools, cached offline dependencies, one worker, shared lock
and guarded disposable read-only API30/API36 guests were used. No forced software
renderer or memory-guard bypass. No phone clipboard or network fixture is used.
Raw commands, XML, direct-phase logs, hashes and synthetic videos remain under
ignored `.scratch/p050-completion-20261102/`.

These observations establish bounded Android-request behavior in the selected
cells. No universal capture protection, all-device/AAA, casting receiver or
complete external-display claim follows. The platform may expose the accepted
native picker; protection does not erase earlier captures or stale previews.
The phone settings and original app/test-data hashes were restored and verified.
Final independent Astra/high review returned **APPROVE**. See the [actual report](P-050-completion/final-review.md) and [local integration](P-050-local-integration.md).
