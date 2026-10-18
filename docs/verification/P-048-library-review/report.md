# P-048 independent full-workflow review

## Round1 — REWORK, 2026-10-18

Run `/root/p048_workflow_review_round1`; model `gpt-6-astra`, reasoning `high`,
`fork_turns: none`. Reviewer was read-only and inspected the full93-file snapshot
from base `2cc34cf5a99991a2521acaecd8cb775dbfaa2387`, diff SHA256
`5bf32e68c624843870d96da325448e8b2ae8ee51d84855e105c55bcb3fea81e3`.
Actual verdict: **REWORK**.

- P1: required storage-owner-only death with an original surviving decoder was
  missing. The nine recovery cases kill/stall/cancel the child; their “main” means
  the child's main thread. Text-only app-main loss and whole-app Raw loss are
  different policies. Require original registration/source receipt, actual storage
  death plus original child survival, unchanged charged refusal, then actual
  original retirement before startup reconciliation, exact kept preservation,
  stale Keep refusal and fresh derivation.
- P2: non-square EXIF6/8 JPEGs are offered using encoded SOF dimensions, but
  ImageDecoder applies orientation. Header and final-pixel dimension checks then
  refuse valid images. The reviewer checked the structural production inspector
  using a synthetic16×8 EXIF6 fixture and inspected the full dimension chain and
  AOSP ImageDecoder implementation; it did not run this Android reproduction.
  Require separate encoded/display dimensions and asymmetric baseline/progressive
  EXIF6/8 source-selection/derivation/full-preview/Keep/reopen checks.

The reviewer verified snapshot identities and the supplied1103 JVM successes and
focused device/exclusion counts. Those passes did not cover these two findings.
Neither finding authorizes changing the product spec. No integration followed
this verdict. Corrections and their validation require another independent review.

## Implementer disposition

P1: existing excluded recovery fixture now passes actual original storage SIGKILL
with its registered, source-bearing SIGSTOPped decoder kept alive by a diagnostic
second binding to the same Service/Binder. No second HELLO/job/input occurs. A
fresh product binding refuses and the durable journal remains byte-identical,
including35,247,083 charged bytes. Original main death releases its foreign UI
receipts/keeper; a fresh process verifies all original PIDs absent before recovery,
preserves the exact kept item, refuses stale Keep and admits fresh raster work.
Evidence is scoped to the disposable recovery package, API36/x86_64/4KiB; this
controlled survivor is distinct from natural Android binding retirement.

P2: correction separates encoded SOF dimensions from display dimensions in the
existing structural result. A bounded endian-aware IFD0 inline SHORT orientation
reader handles all8 EXIF orientations and refuses ambiguous/malformed orientation.
The original source digest is unchanged. Native JPEG completion validates encoded
dimensions; ImageDecoder and final framing use oriented display dimensions.
Clean ordinary build/lint and1105 JVM regressions pass. Actual EXIF6/8 baseline/
progressive cases pass source selection, full final pixel preview, Keep and fresh
reopen. All11 UI and4 backend methods pass, retaining incomplete-image refusal.
Round2 independent verdict: **APPROVE**, recorded below.

## Round2 — APPROVE, 2026-10-18

Actual verdict: **APPROVE**. Run `/root/p048_workflow_review_round2`, model
`gpt-6-astra`, reasoning `high`, fresh context (`fork_turns: none`). Reviewed base
`2cc34cf5a99991a2521acaecd8cb775dbfaa2387`, full97-file snapshot SHA256
`c3234152fd7da8a4e211fcc88549e04827f0b9007f5792d2c3ad09eaa8ffa5c9`;
delta SHA256 `81bce575a34bea2dffffe03bd9dfef7312253015a3e08f0780dbdec8e7cfd276`.
All97 file hashes/sizes/modes, approved SPEC and delta hashes matched at completion.
The reviewer made no project/Git changes.

Both round1 findings are resolved; no new blocking defect or missing required
validation was found. The reviewer independently checked the owner-loss fixture's
original registered/source-bearing child survival, storage-only death, byte-identical
charged refusal and retirement before recovery. It confirmed separate encoded/
display JPEG dimensions, actual4-case EXIF6/8 source/native-preview/Keep/reopen
coverage, all128 output pixels, both-endian/all8 structural cases, malformed
orientation refusal, canonical metadata-free output and incomplete-JPEG refusal.

Checked evidence:1105 JVM tests without failures/errors/skips,11 native UI and4
backend successful methods, clean ordinary debug/test assembly/lint/unsigned
release and actual APK hashes. Reused scoped9 native retirement/deadline,4 API26
backup/refusal,13 compatibility and1 Tor native-control cases remain supported
by unchanged reachable source. Actual app-main and whole-app Raw loss observers,
same-boot charged refusal/different-boot recovery, diffcheck and all4 locale key/
placeholder sets were checked. No required validation remains missing for this
reviewed scope.

Approval does not establish all-device/all-ABI runtime behavior, installed TalkBack,
cloud/OEM transports, API36.1 restore-callback runtime behavior, complete DNS
isolation, malware scanning or P-051 delivery.

Optional maintenance follow-up: introductory comments in `OwnedFinalPixels.java`
and `OwnedRasterDerivation.java` describe their earlier diagnostic-only stage.
The reviewer explicitly found no guard/approval impact. These comments are retained
in the exact reviewed source; no executable source changed after this approval.

Closeout changes are limited to review records, ticket/status board, handoff and
verification/design-index metadata. Local integration uses the single focused
P-048 squash commit; unrelated main overlays and P-047/P-051 work are preserved.
No push or distribution is selected.
