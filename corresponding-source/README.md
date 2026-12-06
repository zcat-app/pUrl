# Corresponding source and dependency records

This index accompanies the pURL 2.0.0 source. The root [licence](../LICENSE) and
[licensing scope](../LICENSING.md) cover pURL-owned code. Third-party components
retain their original terms. Keep applicable upstream source, licence headers,
patches, build scripts and notices together with the distributed version.

| Component | Selected build source |
| --- | --- |
| I2P | Four upstream 2.14.1 modules, source commit `a1c317c73c9cbd0b25c210dd5bd7b6baa71197c7`, with pURL's `2.14.1-purl-bc213.1-wire2` replacements and BC relocation. [Pinned inputs, maintained patches and reproduction](../vendor/i2p/README.md) · [Current upstream notices](../licenses/I2P). |
| Tor Android | AAR `0.4.9.18.1`, SHA-256 `85083f2e4dcffdda46849b10cda81cbfaf7e484fb0fad3c23b91ee5f7c9ab061`. [Wrapper release commit](https://github.com/guardianproject/tor-android/commit/ddbcc4d3c4bb7b969df21f8d485a2212ffb3ffc6) · [Published AAR](https://repo.maven.apache.org/maven2/info/guardianproject/tor-android/0.4.9.18.1/tor-android-0.4.9.18.1.aar) · [Source and notice hashes](tor-sources.json). The AAR also includes the IPFire-derived GeoIP data and the Tor control client. |
| libjpeg-turbo | Upstream `3.2.1`, built from the pinned in-tree source archive with the scalar configuration. [Archive, version and notices](../vendor/libjpeg-turbo/README.md). |
| Magic Wormhole | Go `1.27.4`, checked-in vendored sources and pinned bindings generator. [Source inputs, tooling and notice inventory](../liveDeliveryNative/README.md). |
| Nym for ARM64 | Patched `nym-sdk` and `nym-socks5-client-core` `3.0.1`, Rust/Cargo `1.100.1`, the [locked dependency graph](../app/src/main/nym/Cargo.lock) and [ordinary native build](../app/src/main/nym/build-native.sh). The Android verifier uses the Rust crate `0.7.1` and the separate platform verifier AAR `0.2.0`, SHA-256 `aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b`. |

The [Maven source and notice index](maven-sources.json) records the seven exact
source JARs staged for the current Android dependency updates. The repository
provides the associated [notices](../licenses/Maven),
including WebKit and jsoup, whose notices are also in the distribution metadata.
OkHttp and OkHttp Android share the Apache licence and the Public Suffix List,
MPL and Unicode texts. Their source archives appear as separate records.

Use the [version catalog](../gradle/libs.versions.toml) and the resolved release
runtime and desugaring graphs to match the remaining Android and Java dependency
sources. The corresponding-source record for distribution needs the exact source
archives, the licence and notice inventory, and hashes for the shipped artifact.

The [Tor source inventory](tor-sources.json) identifies the seven commit-specific
source archives and the notice bytes selected from them. The original source
archives are staged with the release materials. The wrapper's prebuilt Gradle JAR
and the ELF cleaner's unrelated prebuilt files are recorded as exclusions from
the source archives.

The [ARM64 Nym notice summary](nym-notice-bundle.json) identifies the release
attachment `nym-arm64-notices.zip` by SHA-256. The archive contains the full
texts and the [640-package index](nym-arm64-notice-resolution.json). The
repository supplies the [Nym SDK licence](../licenses/Nym-ARM64/Nym-SDK-3.0.1-Apache-2.0.txt)
from source revision `46d99321940f056afd14ad9bd046b3d5519da527` and the complete
Android platform verifier [Apache licence](../licenses/Nym-ARM64/rustls-platform-verifier-0.2.0/LICENSE-APACHE)
and [MIT licence](../licenses/Nym-ARM64/rustls-platform-verifier-0.2.0/LICENSE-MIT).
The summary also records the original verifier reference files and their hashes.

The exact `ed25519-consensus` 2.1.0 manifest declares MIT OR Apache-2.0. Its
crate archive and recorded upstream commit have no standalone licence document.
That row retains the manifest and identifies the remaining notice documentation gap.

Before distribution, verify the current I2P derivative, Tor build inputs, and
the ARM64 Nym locked crates and platform verifier against the final APK. Collect
the remaining Android and Java corresponding source and notices for that build.
The [release checklist](../docs/process/releasing.md) records the artifact checks.

## Artwork and fonts

The app uses system fonts and custom Clear and Zorro art. The droplet artwork is
the project owner's confirmed z-image generation with a Canva export/edit in
its provenance. The two launcher PNGs retain the approved dimensions and
decoded pixels with their editorial metadata removed. The Guide retains its
two approved intro layouts, and the 38 excluded obsolete PNGs remain absent.

Some interface icons derive from Google Material Design icons. The repository
and licence archive carry the [attribution](../licenses/Material-Design-Icons.txt)
and [Apache 2.0 text](../licenses/Material-Design-Icons-LICENSE.txt) for those icons. [Pinned Material Design icon source](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7).
