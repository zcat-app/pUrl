# P-054 local integration — 2026-11-01

The commit containing this record integrates the reviewed P-054 topic
`61f1f20b9503040369b3551708c487ab2c52b387` into local main as one focused squash
commit over `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. It ships default Clear,
optional Zorro and separately remembered system/light/dark choices, using the
same original feature/authority owners. P-055 stays deferred. No push is performed.

## Source and review identity

All979 production files on the integration worktree match the reviewed
[production manifest](P-054/final-production-source-hashes.json), with no added,
removed or changed production file relative to that accepted snapshot. The
squash therefore introduces no new executable conflict-resolution behavior.
Only completion/integration documentation differs from the reviewed topic.
The20-Activity offline readiness map and subsequent bounded correction reviews
retain their exact scopes and qualifications. Final About, Why and Guide
Astra (`gpt-6-astra`), high, fresh-context reviews are APPROVE; see
[final UI follow-ups](P-054-final-ui-followups.md).

## Unfinished-work preservation and conflict disposition

Canonical main had unfinished browser changes overlapping P-054's manifest,
cleaning Activity and layout. Combining those unfinished paths into the reviewed
P-054 tree would change behavior that the UI review did not accept. The exact
15-file P-056 state is instead preserved in checkpoint
`0547aae62b6cdd09adc7e401e8d5a86712f768ac`, branch
`codex/p056-preserved-before-p054`, worktree
`.scratch/worktrees/p056-preserved-before-p054`. This is an unfinished preservation
checkpoint, not P-056 completion, rebase or runtime approval. All15 files were
independently byte-checked against the pre-integration snapshot and committed tree.
P-056's browser action/helper/manifest declarations, locale resources and tests
remain available there without changing P-054's existing opening commands.

All47 original tracked/untracked unfinished files were snapshotted before any
main change. Every unrelated original file remains in place and byte-identical.
Old untracked P-054/P-055 planning collisions are retained in the recovery snapshot;
main uses the reviewed/current P-054 documents. The unrelated planning preamble
is reapplied unstaged after the commit while retaining the current generated
status board. Other unfinished scanner/recovery, viewer-lab and sample-app work
is neither committed nor removed. Existing ignored evidence/data remain in place.
Machine-local manifests and recovery copies are in
`.scratch/p054-main-integration-20261101/`.

## Verification on canonical main

The offline canonical run used JDK25 and the pinned local Android/Go/NDK tools:

```sh
./gradlew --offline --no-daemon --max-workers=1 --no-parallel \
  :app:clean :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lint
```

Machine-specific tool paths and bounded JVM settings are retained only in local
logs. Actual results:1295 ordinary JVM tests,0 failures/errors/skips; debug and
unsigned-release assembly and lint passed. Both actual APKs were checked against
450 diagnostic/test/unmerged-P-056 descriptors, including nested classes, and
manifest markers:0 matches. Normal package identity and INTERNET permission were
restored. All979 production hashes were rechecked after the build without drift.
The extra local marker set does not add production code.

This source equality preserves the applicability of earlier scoped native evidence;
no new phone/emulator, TalkBack or network run is claimed for this integration.
The API30 app testcase passed with16 receipts/56 Guide visits; its runner still
exited1 for post-uninstall image retrieval and exact raw-font cleanup. Those
qualifications and earlier failures remain explicit in the final UI record.
C01 remains deferred; this completion is within the user-authorized offline scope,
not new online route/live-transfer verification or universal AAA coverage.
