# P-058/P-059 local main integration

2026-11-02. The user authorized local integration, verification and completion.
Both tickets are done within their bounded Names/I2P presentation scope.
C01 remains deferred. No network testing, emulator/phone operation, push or
release was performed during integration.

## Source and review

Main was `9e708f1`. The reviewed checkpoint is `29fe888`, retained on
`codex/p058-p059-investigation`. Its exact app source is composed with completion
bookkeeping on `codex/p058-p059-local-integration`, then fast-forwarded into main.
The integration commit is the commit introducing this record. No source conflict
or new executable resolution was needed. All 1,437 tracked app source paths match
the approved checkpoint, including both designs and tests.

Independent fresh-context Astra/high reviewer `/root/p058_p059_fix_review`
returned final **APPROVE**. The [actual report](P-058-P-059-investigation/implementation-review-human-closure.md)
preserves earlier verdicts and closes all required gates for this scope.
See the [implementation evidence](P-058-P-059-investigation/implementation.md)
for fixes, discriminating regressions and failed controls.

## Verification

The integration tree passed ordinary debug app/test APK assembly, test-source
compilation, lintDebug and 14 focused Names/I2P host methods. JUnit: 14 tests,
zero failures/errors/skips. Lint: zero errors and 1167 warnings.
JDK25, cached offline Robolectric SDK36/native graphics, one worker, bounded
memory and the shared Gradle lock were used. This is focused integration coverage,
not a newly executed whole-app suite. Ordinary app/test identities and exclusion
of the checked test-fixture classes from the production APK were verified.
APK hashes were saved without duplicating large build artifacts.

The final main commit and working source were checked against the approved
manifest. Prior API30/API36 native and Nokia/API34 TalkBack results retain their
recorded scope. The final Viewer caption/metadata delta has its own source review,
assembly/lint, actual nodes and targeted human checks; older native runs are not
claimed as executions of that later artifact. Byte-identical integration needs
no new device campaign. No universal accessibility or network-containment claim
follows. C01 remains deferred.

## Unfinished work

All 29 unfinished files were backed up and hashed before integration. The only
overlap was the planning index: its generated board is updated while the original
unfinished preamble and suffix remain unstaged. The other 28 original files are
byte-identical. Nothing unrelated was staged; the main index is clean.
Other worktrees and checkpoint branches remain. Recovery, scanner, viewer-lab,
research and sample-app work was not incorporated or removed.

Raw commands, JUnit, hashes, manifests and recovery copies remain under ignored
`.scratch/p058-p059-integration-20261102/`. No network testing, push or release.
