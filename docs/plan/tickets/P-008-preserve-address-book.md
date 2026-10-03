---
id: P-008
title: Preserve the address book when storage cannot be opened or written
status: done
kind: defect
blocked_by: []
spec_refs: [../../SPEC.md#d-1-data-preservation, ../../SPEC.md#u-1-language-choice]
design_refs: [../../design/data-and-archives.md]
---

# P-008: Preserve the address book when storage cannot be opened or written

## Problem and evidence

Production `App` configured Realm schema 1 with `deleteRealmIfMigrationNeeded()`.
An incompatible schema could therefore erase saved links. The existing legacy
fixture regression used a separate safe configuration and did not cover this
production policy. Address-book load/save/delete call sites did not handle open
or transaction failures, and several reads did not close Realm on exceptions.
These are source findings; no failing device result is claimed before execution.

## Approach and boundaries

Centralize the actual production schema-1 configuration and remove destructive
fallback and startup compaction. There is no entity change or invented migration.
Unsupported versions/shapes fail visibly without deleting or resetting data.
DAO operations close their instances, return detached records, and distinguish
storage failure from missing records. UI failures preserve drafts/records and use
localized messages without dynamic Realm diagnostics.

Keep nullable historical fields displayable. Bookmark identity/rename/collision
behavior, export/reset recovery tools, backup policy, archives and future schema
changes remain separate work. Unsupported historical schemas are not silently
accepted and may require a separately evidenced migration.

## Acceptance

- [x] Real legacy records retain every field through the production configuration,
      detached DAO reads, writes and reopening.
- [x] Higher-version and incompatible-shape databases are rejected; reopening with
      their matching configuration demonstrates retained data.
- [x] Every DAO operation reports storage failure rather than false empty/success.
- [x] List/detail failures remain visible; failed saves retain drafts and failed
      deletes retain records without closing the screen as a success.
- [x] Error feedback exists in English, Czech, Spanish and Russian without saved
      values, paths or dynamic exception text in application logs.

## Verification

Added `AddressBookPreservationTest` for production-policy legacy preservation,
detached copies, unsupported version/shape preservation, list/detail load failure,
Realm-rejected save failure, and both delete surfaces. `RealmUpgradeTest` now uses the
production configuration factory rather than a parallel test-only policy.

Root-run checks passed: `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lint`,
Android-test assembly and the full ordinary device suite. Results: **44/44 device**,
**21/21 JVM**, zero failures/errors/skips; lint zero errors. This includes seven
new preservation methods, the existing legacy upgrade check and integrated P009
viewer/lifecycle/cleaner/privacy regressions. Source/XML/whitespace checks passed.

The initial run completed38/44. Four preservation assertions incorrectly read
managed proxy fields from untransformed test code; their exact-URL queries still
found the records. The assertion helper now inspects actual detached copies, as
the existing upgrade test does, retaining every value/count assertion. One modal
interaction selected the base Activity root; delete-dialog checks now explicitly
select the dialog. One existing P009 preference/resume test lost a tap during a
window transition (InputDispatcher: no touched window); its two consent choices
now use the already-tested synchronous UiAutomation input helper. No production
implementation was changed for these test corrections. Final44-case rerun passed.

Environment: API36 x86_64/WebView133.0.6943.137, emulator37.2.12, native0.4.9.13,
JDK25/Gradle9.8/AGP9.4.1. Standard bounded runner with NVIDIA GLES/Vulkan disabled;
8GiB launch floor/6GiB scope/300%CPU unchanged. Final peak4,869,709,824bytes,
high/max/OOM0, minimum host available5,514MiB (8,446MiB before emulator launch).
Owned emulator stopped. Evidence: ignored `.scratch/p008-final-verified/`,
worktree `local-test-T0ljwujC`; initial failure evidence `.scratch/p008-first-failed/`.
Transaction-failure fixtures use Realm's real UI-write prohibition, not an OS
disk-full simulation; unknown schema content is checked by compatible/dynamic reopening.

## Review and completion

Independent fresh-context `/root/p008_reviewer`, `gpt-6-astra`, high effort,
returned **APPROVE** for22-file packet SHA256
`fd4b4e4bf10ff1fc324af2a3c7a51c049f519b059dca91a124f86d1c7fd2101b` against450bdb1.
No blocking findings or missing required checks. The reviewer verified hashes,
44device/21JVM results,build/lint,XML and field-preservation paths. Physical
disk-full/power-loss simulation remains outside this bounded validation.
Integrated locally after approval; no release or push.
