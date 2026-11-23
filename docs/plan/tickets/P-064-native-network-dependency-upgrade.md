---
id: P-064
title: Update the Android Nym and Tor native dependencies
status: in-review
kind: defect
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-1-routing-choice
  - ../../SPEC.md#b-2-no-direct-fallback-from-tor
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
design_refs: []
---

# P-064 Android Nym and Tor dependency upgrade

## Problem and evidence

pURL's Android build resolves Nym SDK 1.21.6, Rustls 0.23.42 and Hickory
Resolver 0.26.1. Advisory fixes are available in newer dependency versions.
Nym 3.0.0 includes a SOCKS5 teardown correction and ships a reference lockfile
with updated Rustls and Hickory. The checked-in Nym preparation rejects two
3.0.0 source patch hunks and requires a new production lockfile.
Tor Android 0.4.9.17 requires compile SDK 37.2 and its AAR omits 32-bit x86.
The public Tor service/binder API and the three remaining native ABIs match
the current integration's requirements on those ABIs.

## Approach and boundaries

Reapply the source changes to the published Nym archives and pin a production
lockfile for the app. Leave the historical prototype pin in place. Keep the
existing Android JNI symbols and the exact requester, listener receipt,
Entry selection, numeric SOCKS destination, TLS and worker ownership contracts.
Use the existing SOCKS5 transport. Select the SDK SOCKS5 and credentials
features for the viewer’s ephemeral clients. Treat platform admission as
evidence tied to the actual release build.

Check the published Tor AAR against the compiled app and its current ABI
coverage. Preserve the application's minimum/target SDK and route refusal
behavior. The owner approved dropping 32-bit x86. Package the app for ARM64, ARMv7
and x86-64, the ABIs with a published 0.4.9.17 Tor native library.

## Acceptance and verification

- [x] Build the offline ARM64 dependency from published, verified archives and
  verify the Android dependency graph, Android native library, and APK package.
- [x] Check fixed Rustls, WebPKI, Hickory and Tokio versions in the resolved
  graph and record remaining advisories with their scope.
- [x] Run existing Nym regression checks and the focused disposable Nokia
  release checks for the affected paths. Verify package cleanup.
- [x] Verify updated Tor packaging, supported ABI coverage, native bootstrap
  and unavailable-route refusal on the changed build.
- [x] Record the independent review of the edited files.

## Host results

The ordinary Gradle build used the SDK 37.2 revision 2 platform, local Rust
1.100.0, Go 1.26.9 and NDK r29. Both APK variants, release lint and all 1,398
debug JVM tests passed. The unsigned release APK has SHA-256
`8be59d2a7e6feee3cc58d2aefdbfc2403e497113477a304cd2ce458a1527a237`.

The `aarch64-linux-android` normal dependency tree from the Gradle-prepared
manifest, with Cargo `--locked --offline`, selects SDK, client-core and SOCKS5
client-core 3.0.0, Rustls 0.23.46, WebPKI 0.103.16, Hickory resolver/net/proto
0.26.2, and Tokio 1.54.1. The production lockfile SHA-256 is
`e1299cf3af0676035a3919d1c4b784c4a69baa99039b8355860267e2fc795fe1`.
The current branches include the fixes for
[Rustls handshake handling](https://rustsec.org/advisories/RUSTSEC-2026-0285.html),
[WebPKI intermediate distrust](https://rustsec.org/advisories/RUSTSEC-2026-0382.html),
[Hickory retry bounds](https://rustsec.org/advisories/RUSTSEC-2026-0513.html)
and [Tokio descriptor ownership](https://rustsec.org/advisories/RUSTSEC-2026-0386.html).
OSV matched the following advisory IDs among the 610
registry package/version pairs in the resolved Android normal dependency
graph on 2026-11-24. Results include maintenance notices and aliases.
They describe version matches. Runtime feature and input reachability
remain unassessed. The Android WebView and OkHttp page paths are outside
this Rust dependency graph.

| Package | Version | Advisory IDs |
| --- | --- | --- |
| `bincode` | `1.3.3` | `RUSTSEC-2025-0141` |
| `block-buffer` | `0.12.0` | `GHSA-qwgh-2vcv-g2f7` |
| `crossbeam-epoch` | `0.9.18` | `RUSTSEC-2026-0204` |
| `crypto-bigint` | `0.5.5` | `RUSTSEC-2026-0387` |
| `crypto-bigint` | `0.7.5` | `RUSTSEC-2026-0387` |
| `ctutils` | `0.4.2` | `RUSTSEC-2026-0385` |
| `derivative` | `2.2.0` | `RUSTSEC-2024-0388` |
| `event-listener` | `5.4.1` | `RUSTSEC-2026-0221` |
| `h2` | `0.3.27` | `RUSTSEC-2026-0258` |
| `h2` | `0.4.14` | `RUSTSEC-2026-0258` |
| `humantime` | `2.3.0` | `RUSTSEC-2026-0542` |
| `libsqlite3-sys` | `0.30.1` | `RUSTSEC-2026-0459` |
| `paste` | `1.0.15` | `RUSTSEC-2024-0436` |
| `rsa` | `0.9.10` | `RUSTSEC-2023-0071` |
| `rustls` | `0.21.12` | `GHSA-c8m5-c952-6cm4`, `GHSA-h2v8-394m-p7vv`, `GHSA-w44r-93j7-qv28`, `RUSTSEC-2026-0346`, `RUSTSEC-2026-0349` |
| `rustls-pemfile` | `1.0.4` | `RUSTSEC-2025-0134` |
| `rustls-webpki` | `0.101.7` | `GHSA-82j2-j2ch-gfr8`, `GHSA-965h-392x-2mh5`, `GHSA-xgp8-3hg3-c2mh`, `RUSTSEC-2026-0098`, `RUSTSEC-2026-0099`, `RUSTSEC-2026-0104`, `RUSTSEC-2026-0382` |
| `unsafe-libyaml` | `0.2.11` | `RUSTSEC-2024-0449` |
| `url` | `2.5.8` | `RUSTSEC-2026-0592` |
| `zstd` | `0.13.3` | `RUSTSEC-2026-0391` |
| `zstd-safe` | `7.2.4` | `RUSTSEC-2026-0395`, `RUSTSEC-2026-0396`, `RUSTSEC-2026-0397`, `RUSTSEC-2026-0398`, `RUSTSEC-2026-0399`, `RUSTSEC-2026-0400`, `RUSTSEC-2026-0401`, `RUSTSEC-2026-0402`, `RUSTSEC-2026-0403`, `RUSTSEC-2026-0404`, `RUSTSEC-2026-0405`, `RUSTSEC-2026-0406` |
| `zstd-sys` | `2.0.16+zstd.1.5.7` | `RUSTSEC-2026-0410` |

The matches include both HTTP/2 dependency branches and WebPKI 0.101.7
under Rustls 0.21. WebPKI 0.103.16 contains the fix for the intermediate
distrust advisory in the 0.103 branch.

The packaged ARM64 Nym library byte-matches the stripped Gradle output
and exports all six existing JNI methods. The packaged Tor libraries
byte-match the published 0.4.9.17 AAR, with the build's strip step where
applicable, on ARM64, ARMv7 and x86-64. The APK has those three native
ABIs and passes the 16 KiB ZIP alignment check. Its minimum and target
remain 30 and 36 respectively.

## Nokia verification

The live test ran on the admitted Nokia G60 5G configuration, API 34,
ARM64, 4 KiB pages and Google WebView 810305003. The disposable release APK
and ordinary APK both contained the same packaged native SHA-256
`726d0d0205d64b4552ebc658c1e2fa910330e0913648eccaf33ab15b082d5e5d`.

The one selected `unavailableEntryRetiresInPreviouslyLoadedViewer` test
passed. It started the real Nym worker, loaded a public HTTPS page and retired
the original session on Stop. In that viewer it then tried the unavailable
Entry, observed retirement and confirmed that Load stayed disabled with no
new renderer. Both disposable packages were absent afterward.

The controlled `qualifiedProviderAcceptsTlsAndRefusesNonTlsForwarding`
test also passed on the same Nokia configuration. It used the existing
worker-local fixture and covered the HTTPS adapter, approved form and WSS
delivery, TLS refusal and Stop. The live test established SDK startup and
delivery separately. Both fixture packages were absent afterward.

Disposable APK and test SHA-256 values

| Check | App | Instrumentation |
| --- | --- | --- |
| Live Nym and unavailable Entry | `3da2536a23dff755ef5640ca6c99a3efe3e5c5ba4d38af47570d7325b688cc4f` | `6c3234f7deba360698df33cfa40df0854735aee1e5d6ac7af877a56f48d3b2b6` |
| Controlled TLS | `445ec4c6cd27290727d0a54a0e396476e58b609159b68b9bf24f03f97340de81` | `2906bc46d86ec5eb8b8684583b73036dee0420f76013b9474c19c99cca22da44` |


Both test APKs match the ordinary APK across 141 decoded viewer methods,
with resource identifiers normalized. Viewer Java and resources match
the merged P-063 source. The controlled test explicitly checked the
hidden inline notices, floating Info in the ordinary viewer, and
left-side Info in Debug Preview.

## Tor device verification

`TorNativeReadinessTest.networkEnabledReadinessUsesDiscoveredEndpointAndSurvivesViewerLifecycle`
passed on a disposable API 36 x86-64 emulator using the upgraded debug
APK. It bootstrapped real Tor, detected the assigned loopback SOCKS port,
reached the Tor Project check via that route, refused while native networking
was disabled and recovered through explicit Retry. The emulator stopped
and its isolated ADB server shut down.

The resource-aware runner built the APKs and booted its isolated emulator.
Its Gradle device test engine failed to find the emulator on the isolated ADB
server. The exact existing method then ran directly over targeted ADB using
those APKs in a fresh emulator under the same CPU and memory caps.


`TorNativeCompatibilityTest.disabledNetworkExecutesNativeTorAndAnswersControl`
passed with the same debug pair on a disposable API 30 x86-64 emulator with
4 KiB pages. The test authenticated native control, confirmed Tor 0.4.9.17
and zero circuits with networking disabled, and observed zero direct hits
while the request admission gate stayed closed.


## Release verifier correction

The old release inventory check refused the upgraded APK because it still
expected 32-bit x86. The verifier now expects 24 baseline libraries and the
optional ARM64 Nym library as the 25th entry. All 22 release-verifier tests
passed. The exact unsigned release artifact passed the native inventory and
ELF checks. The fixture rejects a retired x86 entry and a missing supported ABI.

## Native regression tests

The prepared Nym 3.0.0 sources passed the four existing Rust listener and
worker-slot tests on the Linux host. The rebased SDK patch's exact-recipient
directory test also passed with the SOCKS5 and credentials features enabled.
The test-only Cargo workspace used the same patched crate and pURL sources.

## Independent review

Fresh Astra 6.2 high run `p064_dependency_upgrade_astra` reviewed all
16 paths in candidate tree `b38f56ed227cf3aecc2a43a2083628ba84c93f8a`
and returned **REWORK**. It reproduced the old x86 release verifier
refusal and identified missing residual advisory and native Rust test
receipts. The verifier correction, advisory table and native tests above
address those findings. The app and APK remain identical to the device-tested
candidate.

Fresh Astra 6.2 high run `p064_dependency_corrections_astra` verified all
19 paths in candidate tree `e0d19178374b5e77d0319577b4939dd21ddd6a9f`.
It carried forward 15 unchanged prior paths and reviewed the four revised
or new paths. It closed all three prior findings and identified one
obsolete pre-signing four-ABI instruction in the release guide.

The guide now names all three supported ABIs throughout and links to the
current Nym build inputs. The same independent reviewer checked that
documentation-only delta and returned **APPROVE** for all 19 paths in
`7758fffb1daf71b733e05c9f485d71c1f729adcf`. It reverified the unchanged
APK hash and all 25 native library inventory and ELF checks.
