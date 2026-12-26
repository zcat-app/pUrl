# pURL releases from zcat-app/pUrl

This is the prepared local procedure. No distribution APK has been signed or
published by P-042. Establish the signing identity and historical exposure
clearance before distribution. The first release with a new signing key
requires fresh-install verification. Later releases with the same key require
old-to-new installation verification.

Use one universal APK per stable release from the standalone pURL repository.
Keep the existing pURL tag and asset naming conventions:

| Item | Convention (example, not a selected version) |
| --- | --- |
| Repository | `https://github.com/zcat-app/pUrl` |
| Source directory | Repository root |
| Tag | `purl-v1.2.0` |
| Release title | `pURL 1.2.0` |
| APK | `purl-1.2.0.apk` |
| Additional public assets | `SHA256SUMS`, `verification.json`, public signing certificate, `purl-1.2.0-licences.zip` |

GitHub releases reference repository tags, and automatically generated source archives
include the tagged standalone tree. The release notes must identify the exact source commit, package, versionCode/versionName,
certificate SHA-256, APK checksum, validation and unresolved limits.
[GitHub documentation](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases).

## Prepare licences and credits

The About link opens [Licences and credits](../licensing.md) for the installed
version's release tag. Keep the matching notice archive alongside the APK
and source on the release page, and include it when distributing the APK
through another download channel. Build the archive from the exact selected
release commit, for example:

```bash
git archive --format=zip --output purl-1.2.0-licences.zip purl-v1.2.0 \
  LICENSE LICENSING.md docs/licensing.md licenses liveDeliveryNative/notices vendor/i2p/notices corresponding-source
```

Include the archive's checksum and link to it next to the APK. For 2.0.0 and 2.1.0,
also attach `nym-arm64-notices.zip` with the checksum recorded in the
[ARM64 notice summary](../../corresponding-source/nym-notice-bundle.json).
Use the [corresponding-source index](../../corresponding-source/README.md) to
prepare the matching public source archives and record their checksums. For
2.0.0 and 2.1.0, match the Android and Java source archives and POMs in the attachment
against the paths and hashes in the [dependency index](../../corresponding-source/android-java-sources.json).
Keep the original ARM64 notice attachment and include the crate-specific
licence supplement from the release tree in the general licence archive.

### Source companion for 2.1.0

From the selected tree, run `python3 scripts/release-source.py INPUT_ZIP I2P_TARBALL OUTPUT_DIR`.
Use the reviewed dependency archive with the matching Maven, Tor, Realm
and Nym inputs and the original I2P tarball identified in the vendor receipt.
The script checks the inputs and regenerates the source indexes and internal
checksums. Compare the output with the [attachment record](../../corresponding-source/attachment.json).
For dependency changes regenerate and review the record before freezing the
release. Stage the versioned ZIP alongside `licences.zip` and the Nym notices.
Check all three against the selected commit before signing.

## Establish the signing identity

Obtain a trusted previously distributed APK and inspect its signature with SDK
`apksigner verify --verbose --print-certs`. Compare its certificate SHA-256 with
the existing distribution keystore's public certificate. Enter the keystore
password locally into a private terminal or Android Studio, never chat, shell
arguments, checked-in properties, captured agent output or logs. A password manager
and secure local backup can hold the private material. Public X.509 certificates
and their SHA-256 digests are publishable; private keys and keystores are not.

Do not assume `purlKeystore.jks` is the correct or safe key merely because it exists.
Complete the historical-secret audit first. An exposed key needs a deliberate
identity/update decision; deleting history does not revoke the exposure. Do not
generate or replace keys as an automatic fallback. If the old APK or trustworthy
signer baseline is unavailable, record the missing baseline and ask the owner.
The candidate's certificate cannot establish its own trust.

Local inventory on 2026-10-08 found two previously signed AABs under `app/release/`
with the same certificate SHA-256
`90b5e94e6a3cd83188f863ed9b0975e6269b8efcb2d949a82f75d1d1237aa260`.
An AAB signer may be the upload key rather than the installed application's key;
this is a public provenance lead, not a confirmed APK update baseline. The existing
`purlKeystore.jks` reports PKCS12 and exposes no certificate chain with blank
password input. Its certificate match and secure unlock remain unresolved.

Matching certificates is necessary for the chosen single-signer update flow; it
does not prove data preservation. Rotation or multiple signers require a separate
reviewed procedure, across the supported API30-and-newer range.
[Android signing and update identity](https://developer.android.com/studio/publish/app-signing).

## Freeze and build the candidate

1. Finish the standalone source and publication checks before selecting a source
   commit or tag. Preserve the old/new commit mapping for earlier test evidence.
   Set versionName and a strictly increasing versionCode in `app/build.gradle`.
   Confirm the highest previously distributed code against its release evidence.
2. Record the clean full source commit, source-tree hash, dependency catalog and
   JDK/SDK/provider identities. Build from that source without concurrent edits.
   Run meaningful JVM, build, lint and release-variant device checks through the
   [resource-aware runner](local-testing.md); record the limitations of those checks. Its debug-key
   signed release instrumentation artifacts must stay in a separate evidence area.
3. Build a fresh **ordinary unsigned** release without any init script or probe
   property. From the repository root, use the wrapper and JDK 25 to clean and assemble `:app:assembleRelease` under the documented
   runner-equivalent resource limits. A candidate that includes Nym uses the
   three local [Nym native build inputs](../../gradle/nym-native.gradle).
   Prepare the [source-built Realm JNI artifact](../../tools/realm-native-rebuild/README.md)
   and supply its local Maven repository with `purlRealmMaven`.
   Check the ordinary test APK inventory after
   optional suites if that APK is included in validation evidence. Do not run an
   unbounded raw Gradle build alongside an emulator.
4. Stage the unsigned APK in a new ignored/local directory. Verify package
   `crypto.crab.app.purl`, selected versions, min SDK 30, target 36,
   `debuggable=false`, `testOnly=false`, no instrumentation manifest, and the
   three supported ABIs (ARM64, ARMv7 and x86-64). Confirm native-library
   dependency provenance and 64-bit ELF LOAD alignment. ZIP alignment verifies
   packaging alignment. Runtime compatibility requires the device checks above.
   Record its hash. A reused `app/build/outputs/apk/release/app-release.apk` may be
   the debug-key test artifact: that was observed during P-042 inventory.

## Sign and check the exact output

The operator runs these SDK operations on the frozen unsigned input in a private,
uncaptured terminal. Use the existing cleared distribution keystore and explicit
alias. Keep paths and key passwords outside Git. Replace metavariables locally;
these are instructions, not commands already executed.

```text
zipalign -P 16 4 UNSIGNED.apk ALIGNED.apk
apksigner sign --ks EXISTING.jks --ks-key-alias EXISTING_ALIAS --v4-signing-enabled false --out purl-VERSION.apk ALIGNED.apk
apksigner verify --verbose --print-certs -Werr purl-VERSION.apk
zipalign -c -P 16 4 purl-VERSION.apk
```

The signer prompts locally for passwords. Never use inline `pass:` arguments.
Avoid recording the terminal. This flow does not use a new key or signing lineage.
Alignment must precede signing; any later APK modification requires verification
again. SDK signing verification uses the APK's manifest API range; do not override
its minimum upward to hide a lower-API failure.
[SDK apksigner](https://developer.android.com/tools/apksigner),
[SDK zipalign](https://developer.android.com/tools/zipalign).

Record the final APK hash, then run the offline verifier from the repository root.
It requires Python 3.11 or newer (`hashlib.file_digest`) and trusted Android SDK
Build Tools providing `aapt2`, `apksigner` and `zipalign -P 16`.

```text
python3 scripts/release-verify.py --apk PATH/purl-VERSION.apk --build-tools SDK/build-tools/36.0.0 --version-code CODE --version-name VERSION --cert-sha256 TRUSTED_CERT_SHA256 --apk-sha256 FROZEN_APK_SHA256 --source-commit FULL_COMMIT --out-dir NEW_RECEIPT_DIRECTORY
```

It copies a bounded snapshot, checks identity, flags, signature, signer,
alignment and the exact native library inventory, and confirms the original
hash did not change. It expects 24 baseline libraries across ARM64, ARMv7
and x86-64. For a candidate that includes the Nym native libraries, pass
`--with-nym-native` to require `libpurl_nym_native.so` across all three
supported ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) for 27 libraries total.
This verifies
packaging. The Nym route's runtime qualification is recorded separately under
[SPEC B-13](../SPEC.md#b-13-shared-viewer-route-and-network-status).
It retains full manifest-range signature verification and independently checks
the authenticated API-30 signer using `--min-sdk-version 30 --max-sdk-version 30`.
Both must match the independently trusted certificate. This refuses rotated keys
that use one identity for API 30 and another for newer Android releases. Android
Debug subjects are refused in both checks even if passed as the expected digest. On success
the new explicit output directory contains a public `verification.json` and
`SHA256SUMS`. Supply the APK itself separately. The receipt records artifact checks,
not publication permission, reproducible-build proof or runtime/update results.
Use a trusted SDK; hashes of tool launchers in the receipt are identification aids,
not authentication of every Java/native SDK dependency.

Both the complete-range check and the API-30 projection use `-Werr`.
The API26-only v3-reference warning exception is retired with the old floor;
all minimum-cell warnings are refused.

On an owned test device or isolated emulator, install the trusted old APK, create
synthetic bookmarks and selected settings, then install the exact final APK as an
update without uninstalling or clearing data. Confirm package/signing compatibility,
bookmark field/timestamp preservation, settings, startup and representative
cleaning/viewer behavior. Do not replace a user's live installation without their
agreement. Record exact APK hashes and device/provider facts. Repeat the final
hash/signature checks before upload. A debug-key instrumentation run does not
substitute for this real distribution-signed update check.

For the first release with a new signing key, verify fresh installs of the
exact distribution-signed APK on owned Android 11 and current Android emulators.
Confirm startup and representative cleaning and viewer behavior on both.
Record the signer, APK hash and device facts. For pURL 2.0.0, the owner confirmed
this is the first release with the chosen distribution key.

## Obtainium and publication

In Obtainium add `https://github.com/zcat-app/pUrl` using the GitHub source:

- Release-title regular expression: `^pURL [0-9]+\.[0-9]+\.[0-9]+$`.
- APK regular expression: `^purl-[0-9]+\.[0-9]+\.[0-9]+\.apk$`.
- Disable prereleases for stable installs and sort the releases by date.

The title filter uses the release name, falling back to tag only when the name is
empty. Always provide the conventional title. The APK filter should yield exactly
one universal asset. Verify the
displayed signer digest against the published trusted fingerprint. These filters
were checked against current Obtainium source and documentation on 2026-10-08;
installed Obtainium selection/download/update is still a separate required manual
check. No generated import deep link is claimed tested.
[Obtainium source](https://github.com/ImranR98/Obtainium/blob/main/lib/app_sources/github.dart),
[Obtainium filtering documentation](https://wiki.obtainium.imranr.dev/sources/).

Prepare the exact source tag, release notes and asset list locally for the owner's
publication decision. After authorization, push the reviewed tag and create the
repository release with that existing tag. Upload the verified APK, licence
archive, reviewed public notice and corresponding-source archives, checksums,
public certificate and sanitized receipt. List the companion archives alongside
the APK in the release notes. Do not publish private validation data, test APKs,
keystores or unsigned APKs. Fetch the uploaded APK and companion archives,
verify their published checksums, and repeat the APK signature check. Use
tag-specific download links. Publish corrections under a new version.
