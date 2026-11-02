# P-050 evidence reconciliation — 2026-11-02

The earlier limitation amendment was approved; full-ticket acceptance was left
open. Later app-wide UI/copy verification is retained and reused. An unchecked
box alone is not evidence that another test is needed.

## Later work already covers

- P-054's20-Activity independent source reviews cover current screen/dialog
  composition and retained screen-protection attachment. Examples: Saved verifies
  both plain dialogs use the secure helper; Editor verifies every deletion window;
  Guide/Sharing servers verify initial attachment. Current source has initial hook
  chains for all20 manifest Activities and25 secure-dialog helper call sites.
  The only direct Dialog.show is inside that helper. No app PopupWindow bypass
  was found. This source proof is combined with current native policy checks;
  it is not labelled pixel coverage of every screen.
- P-057 checked all1,347 resource keys and107 focused host methods. Its final
  record explicitly says no device/network tests ran and excludes full P-050
  acceptance. Reuse its four-language warning and Settings layout/wording checks;
  do not redo the app-wide text pass.
- P-058/P-059 supplied later installed-TalkBack observations in both skins on
  Nokia/API34 at200%. Its isolated manual build changes package identity only;
  no source/dependency/App overlay. Production source matches current main.
  Fresh-package baseline, no capture-setting writes in the prep scripts and current
  inspection of the still-missing authority confirm the default-protected binding.
  Actual Nokia Settings Window attributes also contain SECURE. Reuse these human
  flows rather than repeating them.

The complete search includes ignored nested worktrees:263 matching result files,
mostly241 copies of Store JVM results. After excluding this completion work,21
native result files remain, including repeated copies and the November1
reassessment. Counts are files, not distinct executions. Policy/restart receipts
are dated October9; later reassessment covers viewer-body/picker measurements.
No later recording/Recents result was found before this completion work. P-050's November1
viewer-body/picker measurements remain separate: body pixels protected, internally
created HTML select picker exposed under the accepted narrow exception.

## Newly observed missing capture evidence

| Cell/check | Actual result |
| --- | --- |
| API30 current policy class | Seven methods pass: initial secure hooks/recreation, two retained task owners, dialog update/removal, rejected-save behavior, screenshot OFF/ON/reversal, native editor selection toolbar, localized keyboard/node actions. |
| API36 current policy class | Same seven methods pass; actual SDK guard and guest properties retained. |
| Cold default and actual process restart, API30/API36 | Each cell passes fresh-install default plus four separately selected rejected-save/process-restart phases (old false/true). Phase2 requires a different real PID and unchanged authority/unrelated preference. |
| API30 recording | Host decodes29 transition frames9.31s and7 ON-before frames3.36s. OFF green/blue positive controls; protected red absent. The enclosing old batch fails later at Recents admission and is not called a passing batch. |
| API30 Recents | Actual native launcher/task/card admitted. OFF marker2952, ON0, ON-after-recreation0. Original method fails only its unsupported demand for immediate new OFF thumbnail. That failure is preserved. U-2.4 expressly disclaims immediate replacement; corrected test retains every protected assertion. |
| API36 recording/Recents | Exact corrected native batch passes. Host decodes26 transition frames9.42s and8 ON-before frames3.58s with OFF positives/protected-red0. All Recents controls/ownership/crops pass; final disabled-state preview is observed, not required to update immediately. |

Counts above are cell observations, not distinct-method totals. Videos are finite
synthetic observations, not universal recording/casting/provider guarantees.
Analysis checks every decoded frame within actual marker bounds, with quarter-size
spatial sampling/tolerance25; raw MP4/hash/frame summaries retained. Exact native
XML, direct instrumentation phase logs and source qualifications remain local.

## Test corrections and preserved failures

The first preflight had a missing executable bit and did not build/start a guest.
API30 exposed a new fixture stream readNBytes call unavailable on that framework
subclass; a bounded portable read replaced it. Fragile shell-redirection exports
were removed in favour of bounded hashed Logcat evidence. The first transition
probe briefly exposed its red marker AFTER deliberately disabling protection;
source/timestamps confirm the legitimate OFF interval. The corrected probe paints
blue before disabling. No production leak was inferred from those fixture errors.

App-scoped HOME resolution returned the Settings resolver, and injected app-switch
keys left the editor in front. The fixture now uses actual system HOME metadata
and the public UiAutomation Recents action. Production browser-only queries stay
unchanged. Large optional diagnostic PNG chunks that were incomplete are explicitly
listed as incomplete and never accepted as valid images; critical metric text and
actual card crops have complete matching hashes.

## Remaining acceptance reconciliation

The live-update implementation iterates every registered nondestroyed Window;
there is no visibility or multi-window branch. Both native cells prove updates on
actual distinct task/Window owners without recreation or draft loss. This supports
the SPEC's request-to-all-live-windows contract. No simultaneous split-screen
observation is claimed. The old checklist's demand for an additional physical
split demonstration must be assessed against this source/runtime invariant in
final independent review; it is not silently labelled as a completed observation.

Installed TalkBack carry-forward is now bound to the unchanged isolated Nokia
APK389140de… and its never-written/default-on capture authority; actual Settings
Window has SECURE. No earlier magnification observation was found. Actual Nokia magnification is confirmed active at1.8957×; the user confirms
readable text and lower controls reachable by one-finger scrolling. Two-finger
panning was not established. All saved settings and app/data hashes were restored
and verified. No further device run is planned. Final fresh-context Astra/high review is **APPROVE**, with no blocking finding or
remaining required check for the adopted scope. See [the actual review](final-review.md).

Core Policy/Store hashes match the original reviewed implementation. Production
Java/layout/string files are unchanged by this completion work. Only the approved
U-2 documentation amendment and test/evidence corrections are composed on74da8ef.
C01 remains deferred. No network testing, push or release.
