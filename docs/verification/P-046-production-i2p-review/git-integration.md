# Reviewed I2P integration into main

## Canonical repository and corrected topic history

The parent Android monorepo is now the single active Git owner of `pUrl/`.
The nested repository's complete metadata and all original branch refs are
archived locally for recovery. Existing old worktree folders and their ignored
files are preserved as snapshots; their legacy Git pointer files are archived.
The unfinished GPU branch remains active in a parent-repository worktree at
`.scratch/worktrees/p010-canonical/pUrl`,
with all180 source files and all four uncommitted changes preserved.

The complete P-046 topic is one commit, including the earlier offline I2P gate
and the reviewed production integration. P-047 scanner work stays separate;
the historical Android import and its published ancestors remain intact.
Eight clean old topic branches were confirmed complete using their integrated
source bytes, resource supersets and done tickets; their original refs remain
in the archived metadata/bundles. The completed parent import branch is removed.
The unfinished branch and unrelated current working edits are preserved.

The legacy commit IDs and two-repository steps below are historical receipts,
not current main heads. This correction changes Git ownership/history and this
documentation; the approved126 executable/resource inputs and product SPEC are
unchanged. No additional implementation/device run or remote push is claimed.

Date: 2026-10-17, Europe/Prague. User explicitly requested current I2P merged
into main and cleanup of finished branches already merged into main.

- Nested pURL implementation commit: `d0f5fcb4ef84dc4622143bd757a71de0a6f4846c`; local main advanced
  by fast-forward and became the active branch.
- Parent Android main implementation commit: `60c95d4b909e5f8c8af256326b9c5990325f442c`.
- Parent `main:pUrl` is exactly the nested main tree; other parent projects
  and root entries are unchanged. Both Git owners remain intact.
- The explicit source/dependency selection contains1167 files,947 changed paths.
  It includes the exact126 reviewed I2P inputs and existing ordinary-build
  prerequisites: shared viewer/admission code, closed owned storage/transfer
  components, native source module, pinned vendor artifacts and build tooling.
  Their inclusion does not declare unfinished sharing/scanning/screen-protection
  workflows complete or enable their missing user actions. Separate unselected
  opt-in experiments, draft edits and caches remain local.
- All126 approved source identities still match [round5](round-5.md). No
  executable or product-spec behavior changed for integration. The existing
  [final phone result](phone-final.md) and other scoped checks retain their
  exact artifact identities; no redundant build/device run was claimed.
- All1395 preexisting nonignored file contents match the captured prestate
  after integration. Both indexes were initially empty; only the explicit
  selected paths were staged. Existing pinned upstream sources/licenses keep
  their original whitespace. Scoped application/script whitespace checks pass.

## Branch cleanup

Deleted27 local branches whose exact tips are ancestors of main and whose
associated worktrees have no uncommitted changes. Every removed tip remains
reachable from main; a verified local bundle additionally preserves all original
branch refs. One clean bookmark-transfer worktree was detached at its unchanged
commit; its files and directory were preserved. No worktree was deleted.

Retained9 branches besides main: eight have unique commits outside main, and
`purl/P-010-emulator-gpu` has uncommitted worktree changes. These branches have
not been classified as safe merged-branch deletions. Remote branches were not
changed; this operation creates local commits and does not push.

Ignored audit/selection/bundle records: `.scratch/i2p-main-integration-2026-10-17/`.
`selected-files.json`, candidate index proof, integration receipts, before/after
refs and branch cleanup result record the exact operation. The final documentation
follow-up records these stable implementation commits without a self-hash cycle.
