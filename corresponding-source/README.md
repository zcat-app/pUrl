# Corresponding source and dependency records

This index accompanies the pURL 2.1.0 source. The root [licence](../LICENSE) and
[licensing scope](../LICENSING.md) cover pURL-owned code. Third-party components
retain their original terms. Keep applicable upstream source, licence headers,
patches, build scripts and notices together with the distributed version.

| Component | Selected build source |
| --- | --- |
| I2P | Four upstream 2.14.1 modules, source commit `a1c317c73c9cbd0b25c210dd5bd7b6baa71197c7`, with pURL's `2.14.1-purl-bc213.1-wire2` replacements and BC relocation. [Pinned inputs, maintained patches and reproduction](../vendor/i2p/README.md) · [Current upstream notices](../licenses/I2P). |
| Tor Android | AAR `0.4.9.18.1`, SHA-256 `85083f2e4dcffdda46849b10cda81cbfaf7e484fb0fad3c23b91ee5f7c9ab061`. [Wrapper release commit](https://github.com/guardianproject/tor-android/commit/ddbcc4d3c4bb7b969df21f8d485a2212ffb3ffc6) · [Published AAR](https://repo.maven.apache.org/maven2/info/guardianproject/tor-android/0.4.9.18.1/tor-android-0.4.9.18.1.aar) · [Source and notice hashes](tor-sources.json). The AAR also includes the IPFire-derived GeoIP data and the Tor control client. |
| libjpeg-turbo | Upstream `3.2.2`, built from the pinned in-tree source archive with the scalar configuration. [Archive, version and notices](../vendor/libjpeg-turbo/README.md). |
| Magic Wormhole | Go `1.27.5`, checked-in vendored sources and pinned bindings generator. [Source inputs, tooling and notice inventory](../liveDeliveryNative/README.md). |
| Nym | Patched `nym-sdk` and `nym-socks5-client-core` `4.0.0`, Rust/Cargo `1.100.1`, the [locked dependency graph](../app/src/main/nym/Cargo.lock) and [ordinary native build](../app/src/main/nym/build-native.sh). The Android verifier uses the Rust crate `0.7.1` and the separate platform verifier AAR `0.2.0`, SHA-256 `aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b`. |

The [Android and Java dependency index](android-java-sources.json) records the
exact release runtime and desugaring inputs, their licence declarations, source
archives and notice hashes. The corresponding-source attachment supplies the
matching source JARs, original Maven POMs and commit-pinned OpenJDK and R8
desugaring sources. The [Maven source and notice index](maven-sources.json)
retains the verification records for the earlier Android dependency updates.

The repository carries the [Android and Java notices](../licenses/Maven).
OkHttp retains the Apache licence and the Public Suffix List, MPL and Unicode
texts. The release dependency resolution records inputs before shrinking, so
the index can include build metadata and code omitted from the final APK.

The [Realm native source index](realm-sources.json) records the exact Realm Java
10.19.0 JNI and Realm Core 13.26.0 source pins, native dependency archives and
the ABI-verified local replacement using OpenSSL 3.5.10. The original Realm Java
classes and resources are preserved.

The [Tor source inventory](tor-sources.json) identifies the seven commit-specific
source archives and the notice bytes selected from them. The original source
archives are staged with the release materials. The wrapper's prebuilt Gradle JAR
and the ELF cleaner's unrelated prebuilt files are recorded as exclusions from
the source archives.

The [Nym notice summary](nym-notice-bundle.json) identifies the release
attachment `nym-arm64-notices.zip` by SHA-256. The archive contains the full
texts and the [633-package index](nym-arm64-notice-resolution.json). The
repository supplies the [Nym SDK licence](../licenses/Nym-ARM64/Nym-SDK-4.0.0-Apache-2.0.txt)
from source revision `fae2c2a0bb856f4be52d314dd1851ae4c50f92ae` and the complete
Android platform verifier [Apache licence](../licenses/Nym-ARM64/rustls-platform-verifier-0.2.0/LICENSE-APACHE)
and [MIT licence](../licenses/Nym-ARM64/rustls-platform-verifier-0.2.0/LICENSE-MIT).
The summary also records the original verifier reference files and their hashes.

The published `ed25519-consensus` 2.1.0 manifest declares MIT OR Apache-2.0.
The licence companion provides the [Apache-2.0 option and original declaration](../licenses/Nym-ARM64/ed25519-consensus-2.1.0/README.md).
The unchanged crate remains in the corresponding-source attachment.

The [attachment record](attachment.json) pins the separate corresponding-source
ZIP. Its I2P subset includes the upstream core, router, streaming and
ministreaming sources, build files and licences. The tagged pURL tree supplies
the derivative patches and relocation procedure. The Android dependency
index retains the 2.0.0 unsigned digest as historical evidence. The release
ledger records the actual 2.1.0 APK digest separately.

Before distribution, verify the I2P derivative, Tor build inputs, Nym
locked crates and Android and Java archives against the final APK and the
release checksums. The [release checklist](../docs/process/releasing.md)
records the artifact checks.

## Artwork and fonts

The app uses system fonts and custom Clear and Zorro art. The Linked p launcher
uses an original [vector foreground](../app/src/main/res/drawable/purl_linked_p_foreground.xml)
and a cobalt [adaptive icon background](../app/src/main/res/mipmap-anydpi/purl_round.xml).
The project owner's former droplet artwork was generated with z-image and
edited in Canva. The Guide retains its two approved intro layouts, and the 38
excluded obsolete PNGs remain absent.

Some interface icons derive from Google Material Design icons. The repository
and licence archive carry the [attribution](../licenses/Material-Design-Icons.txt)
and [Apache 2.0 text](../licenses/Material-Design-Icons-LICENSE.txt) for those icons. [Pinned Material Design icon source](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7).
