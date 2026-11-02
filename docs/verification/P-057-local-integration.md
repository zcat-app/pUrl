# P-057 local main integration

2026-11-02. The user authorized local integration, verification and completion,
plus separate investigation tickets. P-057 is done within its copy scope.
No network testing, phone/emulator operation, push or release was performed.
C01 remains deferred.

## Source and scope

The reviewed topic is preserved at `83b12d6` on `codex/p057-mobile-copy`, based on
P-050 checkpoint `afbb874`. Its P-057-only delta was composed onto local main
`0e88e55`, on `codex/p057-local-integration`, then fast-forwarded to main.
The integration commit is the commit introducing this record.

Only four translation files conflicted at the screen-protection explanation.
They were resolved to the exact reviewed P-057 contents. All 1,435 tracked files
under `app/src` match the approved candidate byte-for-byte, including tests.
The final source diff fingerprint and three independent Astra/high approvals are
in the [copy validation record](P-057-mobile-copy/validation.md).
No new executable conflict-resolution behavior was introduced.

P-050's SPEC/architecture amendment, proposals, ticket and separate evidence were
not bundled into this integration. That approved checkpoint remains preserved at
`afbb874` on `codex/p050-reassessment`; P-050's full completion remains open.
P-057 keeps the reviewed truthful warning without changing capture behavior.

## Verification

The exact integration tree passed ordinary debug APK and Android-test APK builds,
test-source compilation, lintDebug and 19 focused host methods: Settings13,
Core1 and ViewerDialogs5. There were no test failures/errors in that integration
batch. Lint reports no errors and retains 1,166 warnings. JDK25, cached offline
Robolectric SDK36/native graphics, one Gradle worker and the shared resource lock
were used. This repeats selected checks from the earlier 107-method copy coverage;
it does not add 19 distinct methods to that count or establish device behavior.

The final main commit and its working files were checked against the reviewed
source hashes. The separate Names/I2P failures remain recorded, not marked green.
No SPEC, routing, storage, selection or responsive-layout change was needed.

## Separate investigations

- [P-058](../plan/tickets/P-058-trusted-names-reading-gate.md): determine whether the
  Names gate has a real premature transition or a fixture/history expectation problem.
- [P-059](../plan/tickets/P-059-i2p-initial-viewport.md): compare base/current I2P
  initial visibility at large text, then distinguish app layout from test expectations.

Both tickets are pending investigations. Their evidence includes all 16 Names and
20 I2P observations in [the preserved record](P-057-mobile-copy/baseline-checks.json).
No implementation or product exception is authorized by creating those tickets.

## Unfinished work and evidence

Before changing main, 29 unfinished tracked/untracked files were copied and hashed.
The only overlapping file is the planning README: the generated board is updated,
while its original historical preamble remains as the same unstaged change.
The other 28 original files remain byte-identical. Nothing unrelated was staged.
The main index is clean after integration. Other branches/worktrees are retained.

Raw commands, JUnit XML, before/after manifests and recovery copies remain under
ignored `.scratch/p057-integration-20261102/`; original review/control evidence and
renders remain under `.scratch/p057-mobile-copy-20261102/` and the retained build
worktree. Main's unfinished recovery/scanner/viewer-lab/research/sample-app work
was not incorporated or removed. See the P-057 ticket for bounded acceptance;
this is no claim that all application tests or P-050 runtime gates pass.
