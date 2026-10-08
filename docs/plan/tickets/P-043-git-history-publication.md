---
id: P-043
title: Publish only selected Android projects with preserved and audited history
status: done
kind: investigation
blocked_by: []
spec_refs: []
design_refs: []
---

# P-043: Publish only selected Android projects with preserved and audited history

## Problem and evidence

The parent `/home/ubuntu5/Projects/open/android` repository has origin
`git@github.com:zcat-app/android.git`, two commits, and 91 tracked files. Its
`main` and `origin/main` both initially identify
`f309e8e1ce0596c9e0d0ec7115e5bfeaecc230f5`. It tracks README and
`zCatAndroidSamples/`. It lacks a root ignore allowlist, so unrelated local
project directories appear untracked. Those directories are outside this audit;
their contents are neither inspected nor imported.

`pUrl/` is a nested independent repository with worktrees and no remote. Its
initial integration HEAD/main is
`e5a1b146e04ea554d55c3d0e8a2b4dc0fcc18995`. Adding the nested directory directly
risks recording a gitlink rather than the actual project files. Destructive
conversion would also disturb worktrees and the only current local history.
The user selected only pURL and samples for publication, requested a history
secret audit, and chose the existing identity
`ubuntu5 <zcat-app@tuta.io>` for their and Codex author/committer history.

The read-only audit is broader than the proposed publication: all extant blob,
commit and tag objects, every reachable ref and reflog, deleted historical paths,
and ZIP members up to 16 MiB. It scanned 2,914 pURL objects (78 commit objects,
15,760,004 bytes of blob/commit/tag data) and 138 parent objects (two commit
objects, 266,083 bytes). All 65 pURL commits reachable through the initial refs,
and both parent commits, already have the selected identity. One unreachable
pURL commit object uses the earlier project email; it is outside selected main
ancestry. No third-party historical author was found.

Seven pURL findings are synthetic credentials in URL admission, referrer,
archive extraction and network-log tests. Their test classes/methods and
placeholder semantics were checked. No actual credential, JKS binary, private
key marker, recognized service token, signing file path, or secret-bearing
archive entry was found. The ignored `purlKeystore.jks` was not opened. Both
repositories passed `git fsck --full --no-reflogs`; dangling local development
objects are retained. The scanner and sanitized reports live under ignored
`.scratch/P-043-audit-1/`. No matched secret values are recorded.

Pattern scanning cannot establish the absence of every possible proprietary
credential format or obfuscated secret. A suspicious unclassified finding must
be referred to the user; rewriting does not revoke an exposed credential.

## Approach and boundaries

The parent Git database owns the public projects and already-published sample
history. The nested pURL Git database owns local implementation ancestry,
checkpoint refs, worktrees and ignored signing material. These owners must stay
separate during preparation. Publication preparation operates in a new isolated
repository; no original ref, index, worktree, remote or Git setting is mutated.

Options:

1. Import only a pURL source snapshot. This is simple but loses the requested
   useful commit history; reject as the primary approach.
2. Make pURL a submodule. This keeps independent history but requires another
   public repository and additional release/source browsing friction; it does
   not match the chosen monorepo arrangement.
3. Prefix the selected pURL main history with `pUrl/` in isolation, then merge
   it with unchanged parent history. This preserves commit content, dates,
   messages and useful ancestry, yields actual files in one repository, and
   avoids changing parent commit IDs. Choose this approach.

Path-prefixing necessarily changes pURL commit IDs. Record an explicit old/new
mapping. Normalize author and committer only if a selected commit differs from
the authorized identity; currently selected history requires no identity edit.
Keep author/committer dates and exact messages. Do not rewrite already-published
parent commits unnecessarily and do not import development branches, Codex refs,
reflogs or orphan objects. If secrets are subsequently discovered, remove them
from the candidate history and ask about credential revocation/key continuity
before publication.

The ignored private keystore, passwords, machine paths, local screenshots,
`.scratch`, build output and unrelated projects never enter the candidate. The
current nested repository and its linked worktrees remain usable. Root README
and allowlist changes were candidate-only during preparation; their later reviewed
working-file application and pending history/index integration are recorded below. This
investigation does not publish, fetch, force-push, delete local secrets, sign an
APK, or change product SPEC.

## Implementation and test plan

1. Record initial heads, refs, Git status, identities and source hash. Scan all
   extant objects with sanitized findings and independently classify hits.
2. Prepare a new candidate after orchestration authorization. Copy only the
   selected parent ancestry and selected pURL main ancestry using explicit refs;
   do not clone every development ref or copy ignored working files.
3. Rebuild pURL trees under `pUrl/` and record old/new commit mapping. Preserve
   selected graph parent order, exact messages/dates and authorized identities.
   Prove `pUrl/` file modes/blob IDs match original commit trees for every commit.
4. Merge rewritten pURL main into unchanged parent main. Add a root ignore policy
   permitting only selected project directories, necessary root repository files
   and explicitly reviewed GitHub workflow files; retain each project's ignores.
   Update root README project links and monorepo release guidance.
5. Compare parent samples/README history, candidate project tree and production
   source hash. Check no gitlink modes, sensitive paths, package/build artifacts,
   unwanted root project directories, foreign identities or private development
   refs can reach the proposed publication ref. Re-scan the complete candidate.
6. Exercise the ignore policy in a disposable copy with unrelated-directory,
   selected-project source, build, keystore, `.scratch` and workflow examples.
   Review the full candidate diff and sanitized evidence with fresh Astra/high.
7. Root integrates or publishes only the concrete reviewed candidate according
   to existing user authorization; revalidate if source changes after audit.
   Retain original repositories and local evidence until migration is complete.

## Acceptance

- [x] Original repositories, reachable/reflog/deleted history and all extant
      object payloads receive a sanitized, scoped secret/identity audit.
- [x] All findings are classified or escalated without exposing private values;
      local ignored signing material is never imported or opened by the audit.
- [x] Candidate contains only pURL, samples and intended root files, preserves
      original parent history and documents exact rewritten pURL commit mapping.
- [x] Candidate selected authors/committers use the authorized identity with
      exact original dates/messages, unless specifically approved redaction.
- [x] Candidate source and file modes/blob IDs match the selected original source;
      ignore policy excludes other local projects, secrets and build artifacts.
- [x] Fresh independent review and root integration are recorded before done.

## Verification

Read-only commands: `git status --short`, `git for-each-ref`, `git rev-list
--all --reflog`, `git cat-file --batch-all-objects`, `git ls-tree`, and
`git fsck --full --no-reflogs`. Sanitized scanner:
`.scratch/P-043-audit-1/audit.py`; reports `pUrl-audit.json` and
`android-audit.json`. Production app/source hash at audit is
`3d85587b1bc743d7d5cd0721f241fbbd5911f6741d21f5782c901702357a4016`
(sorted app/src repo-relative paths + NUL + bytes + NUL).
No builds/emulators/network/publication actions ran for this audit.
Candidate `.scratch/P-043-candidate-1/android` at
`7acc1b332cb0a51fdd1612754fbf14cc09b28f29` passed all 47 per-commit subtree,
metadata, exact date/message and parent-order comparisons, `git fsck`, and
21 positive/negative ignore cases. It has only `refs/heads/main`, no remote,
no gitlinks, no sensitive filename/build artifacts and no unselected roots.
The parent main remains an exact ancestor and its samples subtree is unchanged.
The complete candidate scan found six already-classified synthetic test fixture
matches, zero actual exposed secrets. Its 52 commit objects all use the selected
identity. Root project source hash remains exact `3d85587...` above.

Root `.gitignore` rejects every other root directory and local IDE/build/signing
material in both selected projects. Generic `.key` and `.pem` containers are
ignored by default; publicly reviewed certificate data can use `.crt`/`.cer`,
and an intentional synthetic fixture needs explicit review before force-add.
Ignore checks use `git check-ignore --no-index` without creating fixture files.
Parent untracked samples/androidTest files remain untouched and are excluded
from the candidate. Checks/scripts/mapping/classified audit are retained under
`.scratch/P-043-candidate-1/`. No builds or device tests were needed for this
isolated Git preparation. Independent baseline review passed; final-source
refresh/review and integration remain pending.

## Review and completion

Root reviewed and authorized the preparation plan before candidate creation.
Brief implementer correction caught a nonexistent pURL README target; the root
link now targets the pURL directory and the agent-guide link resolves. The ignore
fixture initially allowed generic `.key`; preparation corrected the default and
added a rejecting regression, with no tracked source changes. Original repositories,
settings, refs, indexes, worktrees, files and remotes are untouched by preparation.
The candidate uses baseline `e5a1b14`; later reviewed next-phase commits must be
incorporated and rechecked before integration/publication. A final migration must
explicitly preserve nested Git/worktree ownership; this candidate is not installed
into the original checkout. Fresh Astra/high baseline review passed as recorded below. This record
is an investigation/engineering plan, not product-spec content or a release.


## Actual independent review — 2026-10-08

Fresh `/root/history_publication_review`, gpt-6-astra/high/fresh context, returned
APPROVE for frozen candidate7acc1b332cb0a51fdd1612754fbf14cc09b28f29 and bundle
944754b10d9d7cff28d8cbda1e28d8f571443bafbeb9fdc128d4843a10817b7d. No blockers
or missing candidate checks. Reviewer independently verified all47 exact mappings,
parent/samples preservation, all52 identities, entire historical allowlist/no gitlinks,
all21 ignore cases, packet hashes and bounded object/fixture classification scans.
Actual report: ignored .scratch/P-043-review-1/actual-verdict.md. Final-source refresh,
rescan/proof and monorepo integration remain required; publication has not occurred.

## Partial local integration and guarded migration preparation — 2026-10-08

Root applied exactly the reviewed root README and `.gitignore` to the original
parent working directory. Parent main/HEAD remains
`f309e8e1ce0596c9e0d0ec7115e5bfeaecc230f5`, its index is unstaged, and
`zCatAndroidSamples/app/src/androidTest/` remains untracked. Other local projects
are now hidden by the allowlist, without inspecting or modifying their contents.
This is root-policy application only: pURL history is not imported into the
parent, and no publication has occurred.

Nested P-042 is now independently approved/integrated at
`a3937cf3c6d29864ab997d1eff4e31ba1604cde1`. P-041/P-044 are ongoing. The approved
P-043 candidate still represents `e5a1b14`, so final selected nested source must
be refreshed, rescanned, graph/tree-proven and reviewed before parent import.
The first review remains frozen and applies only to its original candidate.

A disposable migration rehearsal passed at
`/tmp/p043-migration-ii9f5kwb/android` using the approved baseline bundle. It kept
nested `.git` and eight linked worktrees in place, proved live candidate file
bytes/modes, prepared a temporary index using `read-tree` without `-u`, and used
a guarded main update plus atomic index replacement. Untracked sample files,
synthetic ignored signing/build files and an unrelated ignored fixture remained
byte-identical; nested HEAD/refs/index and all nine worktree entries were unchanged.
An injected failure immediately after ref update restored old main/index, and
successful-integration rollback also restored exact old state. No original Git
state was modified by this rehearsal.

The index/ref install is intentionally serialized: there is no atomic Git
transaction spanning both resources. Root must pause other Git writers, acquire
an exclusive index lock, retain an exact old-index backup, recheck old main/index
and source immediately before the guarded ref update, and recover the recorded
phase if interrupted. No checkout/reset/clean, recursive add, Git directory move,
network fetch or force push is required. The final local bundle import command
and exact guarded install/rollback sequence are recorded in ignored
`.scratch/P-043-migration-1/procedure.md`; executable rehearsal and sanitized
receipt sit alongside it. Root must inspect the concrete final OIDs/manifest and
execute integration after final review.

Keeping nested Git preserves active worktree ownership; commands inside `pUrl/`
still target the nested repository. Public monorepo Git operations must explicitly
use the parent path. Nested commits do not automatically enter parent history.
A later retirement/relocation must preserve owners and ignored evidence first;
no such destructive cleanup is part of this operation. Acceptance remains pending
final refresh/review and actual guarded parent integration.

## Final-refresh implementation plan — 2026-10-08

The reviewed candidate is frozen at `7acc1b3`; nested main now includes approved
P-042 and P-041 at `6fe19ecb5823030c78b88c4df8319f73a2ea7595`. P-044 remains
uncommitted work. Treating working files as final source would admit unreviewed
content and break the original graph proof. Rebuilding the complete import could
also needlessly replace reviewed infrastructure commits and mapping evidence.

Preserve the reviewed candidate graph and all 47 baseline mappings. In a new
isolated candidate, copy only committed source tree/blob objects, construct
prefixed trees, and append mappings for explicitly selected approved descendants.
Preserve raw messages, dates, ordered parents and other metadata; require the
authorized identity rather than silently altering unexpected attribution. Append
one controlled merge with the reviewed root policy and unchanged samples tree.
This method keeps the baseline proof useful while making the exact new input
reviewable. Candidate-only writes cannot disturb the nested Git owner, its nine
worktree entries, or the parent index/ref.

The reusable procedure accepts a full source OID and a new output directory;
reject stale/unrelated source, output reuse, a changed baseline bundle/map, or
unclassified attribution. Prove each mapped subtree, metadata and ordered parent
list; prove every historical publication tree has approved roots and no gitlink
or sensitive/build path; compare current app/source object hashes and root policy.
Run the known ignore cases, candidate fsck and exact bundle object-set comparison.
Prepare a sanitized whole-object auditor and final packet manifest, but defer the
final original/candidate rescans, classification and independent Astra/high
review until the selected final commit including approved P-044 and this
preparation record is supplied. No builds, device work,
parent import, migration or publication run in this preparation. Current-source
preview evidence cannot satisfy final acceptance.

Refresh preparation is retained under ignored `.scratch/P-043-refresh-1/`.
`prepare_refresh.py`, `audit_objects.py`, `freeze_packet.py` and `procedure.md`
accept exact final input paths/OIDs and refuse evidence overwrite. The preview
at `current-preview-2/` maps current `6fe19ec` to candidate
`07d5bb5015c8c8048dea3d00948eead207ac1af8`, preserving the entire reviewed
baseline candidate and all 47 mappings, adding two approved source mappings.
All 49 subtree/raw-metadata/ordered-parent comparisons, all 55 historical tree
and identity checks, 21 ignore cases, fsck and bundle object-set proof passed.
Committed app/source hash is
`04f799cbda0b2a1df8bc7daf523143ed49c49d9f448394d770d00b7b0ed047f9`.
Original parent/nested refs, HEAD/main, exact index hashes and nine worktree
entries were identical before/after. Stale source and existing evidence outputs
were rejected without mutation. A first trial exposed an implicit clone default
branch dependency; the corrected script explicitly selects `main`, and the
failed isolated trial is retained. Three scripts passed syntax checks.

This is a brief implementer correction/preparation check, not an independent
review or final rescan. Final required input is the exact selected main OID after
approved P-044 integration and this in-review preparation record are committed,
plus actual source-review evidence. It must equal nested HEAD/main and descend
from P-041. The final candidate OID and post-import completion receipt stay in
ignored evidence or a separate status-only documentation follow-up, avoiding a
self-referential source/candidate hash loop. Root then freezes Git writers,
builds a new candidate, scans all original/candidate objects, explicitly classifies
every finding, freezes hashes and obtains fresh Astra/high review. Parent import,
guarded migration, final acceptance and publication have not occurred.


### Selected-source preparation checkpoint

P-041 and P-042 are integrated; fresh Astra/high approved P-044 and root
integrated it at `31061e102b801d412905f641ce4ff783474c81be`. This pure
documentation record is committed next so the selected publication source
contains the history plan. Final candidate, final audit/review and guarded
parent integration remain pending. No remote publication is authorized by
this checkpoint. New onion/I2P/archive-sharing/screenshot ideas are planning
only and are excluded from this committed publication source.


## Final audit, review and local integration completion

The final selected source was `ff210373f770b187ccf46b4b42917de833ad717b`,
including approved P-041/P-042/P-044 and this preparation record. The frozen
candidate `a0bda806eb928a5fe7d06308738bd52b87f923bd` preserves all51 exact
pURL mappings (47baseline unchanged), all57 historical tree/identity checks,
unchanged parent/Samples history and all21 ignore cases. Its public history uses
`ubuntu5 <zcat-app@tuta.io>`. Final complete object scans found only the same
seven original and six candidate synthetic fixture objects, zero parent findings,
no sensitive tracked paths, skipped ZIP members or malformed archives. The
original unreachable earlier-identity commit remains local, outside publication.
Pattern/obfuscation limits still apply; no universal secret-absence claim is made.

Fresh Astra/high `/root/history_final_publication_review` returned **APPROVE**
for the exact candidate and bundle SHA-256
`cbddeea2a4618aad69a8e05f6ff4b3efa20349d8de0edb8b217a457c40da6069`.
Actual report and24-file frozen packet are retained under ignored
`.scratch/P-043-final-review-1/`.

The first live migration preflight stopped before mutation on the existing
Samples `gradlew.bat` checkout's CRLF bytes versus its unchanged LF Git blob.
The file was not rewritten. A narrowly scoped operation correction initially
assumed mode100644; fresh Astra/high `/root/history_migration_review` returned
**REWORK** because both approved trees and the live file use100755. Root corrected
that exact guard and verified the complete497-entry read-only preflight plus
rejection of another path/mode/old blob or non-CRLF content change. Fresh
Astra/high `/root/history_migration_review_r2` returned **APPROVE** for executable
SHA-256 `01982502d728019b9f996eb0d61f0c24c8ce75c2b9b73b3c23cf53018c140546`.
Both actual operation reports and failed/corrected generations remain preserved.

Root executed the approved guarded operation successfully: explicit local bundle
import, prepared index without checkout, exclusive lock, old-index backup and
expected-old main update. Parent main advanced to the exact reviewed candidate;
all497 tracked live entries passed with only the proven existing CRLF conversion.
Post-install checks passed: parent tracked index/worktree clean, nested HEAD/refs/
index and all nine worktrees unchanged, Samples untracked files preserved, batch
raw bytes/metadata and keystore metadata unchanged, no gitlinks/private paths,
expected parent refs only and fsck successful. Actual completion/phase receipt:
ignored `.scratch/P-043-final-migration-2/phase.json`. No original working file
was replaced by the migration.

This status-only documentation follow-up records the completed bounded acceptance;
it does not change source executables or root policy. Its ordinary commits in
both retained Git owners are distinct from migration preservation checks. Future
monorepo commands must still explicitly target the parent, because nested Git
is deliberately retained. No remote push, release tag, distribution signature
or publication has occurred. New networking/sharing/screenshot ideas remain
ignored candidate analysis and are not accepted product behavior.
