# I2pNamesActivity reviewed-file promotion (file copy + host composition only)

Copies the 24 exact files from `.scratch/p054-i2p-names-20261024` (fresh Opus4 PASS/TARGET MET; `i2p-names-04-opus.md` already canonical verbatim, not rewritten) per `.scratch/P-054-layout-rounds/i2p-names-reviewed-promotion-manifest.json`. Not a new review, design change, runtime acceptance, Git integration or final approval. No Git operations, SPEC change or source edit. Shared evidence: `.scratch/P-054-layout-rounds/settings-reviewed-promotion/`.

## Preconditions and copy
Verified together with the Settings unit before any copy: all 44 source/target-before hashes matched, no conflicting duplicate path. 24 files copied byte-identically (rows "names" in `promotion-hashes.tsv`); after-copy and after-checks hashes equal the manifest. `I2pCanonicalTextView` was isolated-cycle3 only, so no canonical deletion; Edit details labels remain all 4.

## Checks
Batch b3-names (exit 0): ActualI2pNamesHostTest 21 + I2pNameBreaksHostTest 3 = 24 passing, 0 failures/errors/skips. Composed run totals 98 unique methods (42 accepted + 32 Settings + 24 Names), all passing; assembleDebug and lint succeeded (see `settings-reviewed-promotion.md`). SPEC and accepted units unchanged.

## Limitations
Host-only; no device/emulator/runtime, full-suite or release checks; not final integration approval.
