# Settings reviewed-file promotion (file copy + host composition only)

Copies the 20 exact files from the isolated unit `.scratch/p054-settings-20261024` (fresh Opus3 PASS/TARGET MET; `settings-03-opus.md` immutable and byte-identical in source and canonical) into this worktree per `.scratch/P-054-layout-rounds/settings-reviewed-promotion-manifest.json`. Not a new review, design, score, runtime acceptance, Git integration or final Astra approval. No Git operations, SPEC change or source edit. Evidence: `.scratch/P-054-layout-rounds/settings-reviewed-promotion/`.

## Preconditions and copy
All 44 source and target-before hashes of this and the I2P Names promotion were verified before any copy: 0 mismatches, 44 unique paths, no conflicting duplicate. Settings: 20 files copied byte-identically (per-file source/before/after hashes in `promotion-hashes.tsv`, rows "settings"); after-copy and after-checks hashes equal the manifest (0 mismatches). The whole isolated tree was not copied. `settings-03-sonnet.md`/`settings-03-opus.md` were already canonical and identical (`reports.sha256`); nothing overwritten.

## Checks (host only, via `parallel-host-gradle.sh`, offline, 1 worker, 2 GiB, flock, 6-minute Test bound)
Batches b1–b5 all exit 0 with positive XML/logs preserved (`b*-xml`, `b*.log`, `b*.exit`). Settings: ActualSettingsHostTest 12, SettingsCycle3HostTest 9, SettingsReviewRegressionHostTest 8, AppearanceSettingsHostTest 2, ActualCoreScreensHostTest 1 = 32, 0 failures/errors/skips. Accepted units composed: ActualBookmarkTransferHostTest 16, ActualEditorHostTest 10, ActualEditorFalsificationHostTest 6, ActualSavedPopulatedHostTest 10 = 42, all passing. With the 24 Names methods: 98 unique methods actual (counted from XML), matching expected. `:app:assembleDebug :app:lint` BUILD SUCCESSFUL (`assemble-lint.log`).
After checks: SPEC.md hash unchanged (`spec-before.sha256`); the four accepted test classes unchanged (`accepted-tests-before-checks.sha256`).

## Limitations
Host Robolectric only: no emulator/device/ADB, no full JVM suite, release or whole-app render review. Known nonblocking review note kept unfixed: missing Language heading. Not runtime, TalkBack or Git-integration evidence.
