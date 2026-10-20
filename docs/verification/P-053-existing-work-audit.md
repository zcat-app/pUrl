# P-053 existing branch/work audit — 2026-10-18

Read-only audit requested by the user during preparation. Integration base:
`b28a1c33e07b4569752765784c8054c2487751c1`. No older source was restored, branch
merged/deleted, application changed or device disconnected.

## Active canonical branches

| Branch | Existing work and disposition |
| --- | --- |
| `main`, `codex/p051-wormhole-completion` | Same exact commit/tree. P-051 live sharing already integrated; preserve its original storage/transfer owners and v10 journal. P-051 worktree clean. |
| `codex/p048-selected-post-library` | Integrated P-048 commit `a4b5bab`, ancestor of main; worktree clean. Existing native Library/Raw renderer and child-retirement work is reusable through current main, including later P-051 changes. |
| `codex/p047-local-scanner-deferred` | Only unique commit `2eea266`: scanner ticket, research and review records (four documentation files). No missing P-053 implementation. Preserve deferred work. |
| `purl/P-010-emulator-gpu` | Older runner branch with uncommitted local-testing/runner/test changes and untracked ticket. No additional I2P/debugger/archive/setup application work. Preserve it; do not replace the newer runner with this snapshot. |
| `codex/p053-i2p-follow-ups` | Created in this session from main. Preparation documents only; no pre-existing P-053 branch was found. |

Checked actual branch tips, unique commits, current worktree changes and relevant
source differences. Ancestry alone was not used to infer feature completion.

## Archived branches and worktree snapshots

Inspected all 37 branch heads in the preserved
`.scratch/i2p-main-integration-2026-10-17/branches-before.bundle` using a separate
temporary bare audit object store. This is a historical snapshot predating final
production I2P integration, not a new pURL repository or an active branch owner.
Read the later canonicalization/integration record as well.

| Historical branch/work | Content result against current main | Reuse for P-053 |
| --- | --- | --- |
| `p029-request-debugger` | `RequestDebugger.java` and `ViewerRequestScope.java` blobs are exactly identical to main (`d7b571c8…`, `15302222…`). | Reuse existing Direct/Tor queue, cancellation and response ownership. It has no I2P epoch/worker-acknowledgement implementation. |
| `codex/archive-online-links`, archive policy/links/accessibility and P-031 transfer branches | Historical Direct/Tor archive work; current main has newer immutable-owner and renderer-retirement integration. For example, `ArchiveSnapshotOwners.java` is absent from the bundled online-links tip but exists in main. | Extend current B-4 owners rather than restoring the old viewer. Current I2P archive gate is still explicit. |
| `codex/bookmark-editing`, `codex/bookmark-transfer`, `purl/P-008-preserve-address-book` | Current `UrlRecord.java` and `AddressBookDatabase.java` exactly match the bookmark-editing tip; only original fields/schema 1. Atomic editing and transfer foundations already exist in main. | Reuse DAO/transactions/version-1 codec. No remembered opening metadata was found. |
| `codex/device-compatibility` | Current `DeviceCompatibilityTest` preserves its checks and adds only P-048's opt-in owned-UI admission block. Main also has later dependencies, runner and production gates. | Reuse exact SDK/ABI/page-size/provider observation infrastructure. Historical Tor/API26 checks do not establish composed I2P/API26 support. |
| P-041 DNS/privacy work | Canonical commit `c0d0a05` includes fixtures, optional measurements and records. | Reuse measurements and positive controls, not as containment proof. |

Compared relevant tracked source/docs/scripts and extra application-source files in
eight preserved old worktree folders against their actual archived branch tips:
P-008/009/010/011/012, bookmark-editing (actual cleaning-undo tip), bookmark-transfer
and device-compatibility. All relevant files were present. Seven matched their
archived tips; P-010 had only its three known modified runner/documentation files.
No extra untracked application source was found in those eight snapshots. This
comparison did not classify every ignored build/evidence file as redundant or
authorize any cleanup.

## Useful work outside branch commits

The original main checkout has three modified optional DNS-probe files:

- `app/src/torPrivacy/AndroidManifest.xml`
- `app/src/torPrivacy/java/crypto/crab/app/purl/tor/TorPrivacyDnsSafeBrowsingTest.java`
- `app/src/torPrivacy/java/crypto/crab/app/purl/tor/coverage/HttpPrivacyFixture.java`

They contain `investigateSpecialSuffixDnsHintsWithCalibratedControls`, exact
ordinary/onion/I2P hint allowlists, twelve Direct/controlled-Tor static/dynamic
cells and resolver controls. The committed
[WebView154 observation](P-049-special-suffix-dns.md) references that method and
records actual leakage plus evidence limitations. These edits are preserved in
place and are not in the clean P-053 base. They are a candidate explicit fixture
dependency to carry, with source/artifact identity reconciliation before claiming
reuse of their earlier runtime evidence. Current three-file binary diff SHA256:
`0c2b90e60b9130b1af0577d1f091de75934b2c14b5ef4da1841a2e2756d93afa`.
This hash is not asserted equal to the historical review's differently based patch.

On2026-10-20, all three files were reconciled against the exact dependency entries
in the P-049 optional build's frozen source-admission record, whose SHA256
`efab8ccbfebf2456a600b735ab4df524a7ad1ff51d1fa8448d9a6e9d076cc1b7` also matches
its original runtime build-reuse receipt. The selected file hashes are:

| Optional fixture file | Reconciled SHA256 |
| --- | --- |
| `app/src/torPrivacy/AndroidManifest.xml` | `053a0b30a144aa67b1a93df85e961c8e3020f766fe440c9ebb5c41e8c4e5846b` |
| `TorPrivacyDnsSafeBrowsingTest.java` | `bceaf394ab23f5f0a11317fc1fc1b9da9e7d1cfc32b22d30e0f6aa33b72667fb` |
| `coverage/HttpPrivacyFixture.java` | `afc68d3e820189bbbdeda4b53d69220d8c097a538e66a1baa4ef17801a5f43fd` |

These exact files are now carried into the P-053 worktree; originals remain
unchanged in main. Their opt-in main/test APK compilation and lint passed. A
subsequent clean ordinary main/test rebuild passed1235 JVM tests and lint, plus
actual P-041/P-053 diagnostic DEX/resource/manifest exclusion. Original host scope
retired with source/APK identity checked; no emulator or DNS probe ran. The ignored
`p053-preserved-dns-compile-2` packet records this build-only scope.
The historical preserved APK paths no longer contain the binaries. Selected-source
equality therefore establishes no fresh artifact, runtime or current-provider DNS
result. P-049's measurement and original-XML preservation limitations still apply;
P-053's later approved warning/external-VPN scope adds no production filter or VPN.

P-046's current production `I2pDnsDeviceTest` and
[DNS observations](P-046-production-i2p-review/dns-observations.md) are already
integrated. They add actual I2P generations, route/renderer observations, positive
Direct/resolver controls and measured leakage. Neither this work nor the optional
Tor probe implements containment.

## Disposition

There is substantial existing work to reuse. The examined branches/snapshots did
not reveal a separate unintegrated implementation of I2P debugger acknowledgements,
I2P archive enablement, remembered opening setup or DNS containment. Current main
already contains their supporting owners and checks. P-053 should extend that
current integration and explicitly reuse the preserved DNS fixture work, avoiding
duplicate implementations and blanket historical cherry-picks. All required new
production runtime and independent-review gates remain open.
