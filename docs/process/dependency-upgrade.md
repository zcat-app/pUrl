# Tor, Nym and Magic Wormhole dependency upgrades

pURL already builds and integrates all three dependencies. For a compatible
upgrade, refresh the pin or vendored sources, run the existing build and verify
the affected behavior. Integration changes are needed if the update breaks an
API, local patch or runtime contract pURL relies on.

Compare the exact upstream tag or commit with the source pURL uses. The pins
below describe the checkout on 2026-12-26. Recheck the linked files when planning
an update. Scope device checks to the affected paths and record which APK and
device configuration produced each result. See the [local testing guide](local-testing.md).

## Tor Android

pURL consumes Guardian Project's `info.guardianproject:tor-android` AAR. The
catalog pin is `0.4.9.18.1`. A compatible patch is normally a catalog change and a
rebuild. Check the publication and the `TorService` API used by pURL, including
the service binder and status handling, before changing the pin. Review ABI and
native library changes in the resulting APK. [Version catalog](../../gradle/libs.versions.toml) ·
[TorController](../../app/src/main/java/crypto/crab/app/purl/tor/TorController.java) ·
[Upstream Tor Android](https://github.com/guardianproject/tor-android)

Use `--tor-compatibility` for authenticated native service startup on the
selected test cell and `--tor-readiness` for real bootstrap and controlled
recovery. Check that the viewer uses the current SOCKS route and refuses requests
while Tor is unavailable. Include the focused native-Tor transfer checks if the
change affects the route or socket behavior used by Wormhole.

## Embedded Nym

pURL source-builds `nym-sdk` and `nym-client-core` at `4.0.0` with Tokio
`1.55.0`. The SDK now requires an explicit TLS provider when default features
are disabled. Select `tls-ring` to preserve the previous provider. Cargo
uses the checked-in lockfile. The preparation script verifies seven crate
archives and applies five patches covering the dependency versions,
bound-listener receipt, numeric SOCKS address, requester directory check and
Entry gateway catalog. [Cargo manifest](../../app/src/main/nym/Cargo.toml) ·
[Preparation script](../../app/src/main/nym/prepare.py) ·
[Cargo lockfile](../../app/src/main/nym/Cargo.lock) ·
[Upstream Nym SDK](https://crates.io/crates/nym-sdk)

1. Refresh the verified lockfile and archive inputs, and synchronize the Cargo
   paths and Gradle archive declarations. Reapply the source patches with zero
   fuzz. If upstream changes a patched area, adjust the affected patch and verify
   the behavior it provides before retiring or replacing it. Preserve the recorded
   P-061 provenance.
2. Build the ordinary APK with native Nym enabled. The app's `buildPurlNym`
   task builds and packages `libpurl_nym_native.so`, which Java calls through
   [NymNative](../../app/src/main/java/crypto/crab/app/purl/nym/NymNative.java). Configure
   `purlNymRegistryArchives`, `purlNymVerifierAar` and `purlNymRustBin` together in
   local Gradle configuration. The current build uses Rust/Cargo `1.100.1`, NDK
   `30.0.16248370`, a hash-verified verifier AAR and locked offline Cargo. Confirm
   the JNI libraries for all three app ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`)
   and verifier classes are present in the resulting release.
   [Gradle inputs](../../gradle/nym-native.gradle) ·
   [Native build script](../../app/src/main/nym/build-native.sh)
3. Use a representative non-debuggable configuration for affected release
   checks. Exercise the affected Entry selections, HTTPS relay and destination
   refusal, Stop and route loss. Include native forms or WebSocket when their
   transport path changes. Keep the qualification record updated with which
   Android, page-size and WebView cells were directly exercised and record any
   known-broken WebView builds in the optional provider exclusion denylist.
   [Release admission](../../app/src/main/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java) ·
   Release qualification record (local `../verification/P-063-nym-release-qualification.md`) ·
   P-063 evidence and test scope (local `../plan/tickets/P-063-nym-viewer-integration.md`)

## Magic Wormhole

pURL builds a local Go fork of `wormhole-william`, based on `v1.0.8` at
`795c9ff8954878efb6b0d5da0d477f84e57e782d`. `go.mod` points at `./core`, and
the offline build selects its exact vendored mirror. The app consumes the
`:liveDeliveryNative` Android library. Its `generatePurlNative` task produces
the JNI libraries and Java bindings during assembly. To pick up a newer
commit, apply the upstream change to the fork, refresh the vendor mirror,
and rebuild. If the update changes relay-only routing, sealed streaming or
ACK handling, preserve and retest the affected behavior.
[Go module](../../liveDeliveryNative/src/main/go/go.mod) ·
[Source origins](../../liveDeliveryNative/tools/source-origins.json) ·
[Upstream `v1.0.8`](https://github.com/psanford/wormhole-william/releases/tag/v1.0.8)

Refresh affected checksums, source inventories, provenance and license notices
with the vendor mirror. Check any changed runtime package closure or JNI
generator output against the build's existing checks. The current build uses
Go `1.27.5` via local `purlGoPath` and generates four Android ABI libraries.
[Native module build and contracts](../../liveDeliveryNative/README.md) ·
[Gradle library task](../../liveDeliveryNative/build.gradle) ·
[Build checks](../../liveDeliveryNative/tools/build.py)

Run the relevant native Go tests and assemble the APK. The portable transport
test is `go test -race -mod=vendor -p=1 ./deliverycore` from
`liveDeliveryNative/src/main/go` with the pinned local Go SDK. Use the focused
`--live-delivery` profiles for Direct and Tor as affected. Check byte and ACK
fidelity for transfer changes, cancellation and retirement for lifecycle changes,
and the independent Python peer option for protocol changes. P-060 test evidence (local `../slices/P-060-general-file-transfer.md`) ·
[Live-transfer profiles](local-testing.md#explicit-live-transfer-functional-checks)
