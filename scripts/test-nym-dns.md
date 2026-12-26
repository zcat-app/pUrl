# Nym DNS pair checks

These are qualification inputs. No result or permission to contact a public service is implied.
Use JDK 25, Android SDK 37.2 and 37.1, NDK 30.0.16248370, Go 1.27.5
(`purlGoPath`) and populated offline Gradle caches. Follow the project approval
and device resource rules before running anything.

## Local checks

```sh
./gradlew --offline :app:testDebugUnitTest \
  --tests crypto.crab.app.purl.ui.web.DirectDnsVisitTest \
  --tests crypto.crab.app.purl.nym.NymCustomDnsTest \
  --tests crypto.crab.app.purl.nym.NymDnsPreferencesTest \
  --tests crypto.crab.app.purl.nym.NymRequesterPolicyTest \
  --tests crypto.crab.app.purl.nym.NymDohResolverTest
```

The JVM tests exercise the four requester/provider combinations as isolated data.
The local SOCKS fixture independently checks each provider's numeric bootstrap,
named TLS, DNS messages and destination admission using synthetic answers for
`site.example`. It never contacts the numeric targets. It cannot verify the public
requester or the real resolver certificate. Keep controlled native requester
target/dial evidence separate.

## Disposable Direct build and public check

The controlled Direct test uses a loopback destination and synthetic resolver
to check an HTTP redirect, a native SOCKS request, refusal and literal handling.
It runs with the other local checks above. The separate public check uses the
production broker, named DoH and an HTTPS client. It makes no WebView coverage
claim. Both disposable build profiles add an exception for **exactly**
`example.org` in the generated copy of `WebDnsNames`. Production refuses that
special-use name, its subdomains and the other example domains. This exception
does not relax public-address, alias, certificate, proxy or deadline checks.

Choose one of `quad9`, `cloudflare` or `google`. No Nym build inputs are
required for Direct. Apply the same disposable installation, tooling,
verification and cleanup rules below. The package is
`crypto.crab.app.purl.directdnscheck` and the test package has suffix `.test`.

```sh
provider=quad9
./gradlew --offline --no-configuration-cache --no-build-cache \
  -I scripts/test-nym-dns.init.gradle -PpurlDirectDnsCandidate="$provider" \
  :app:assembleRelease :app:assembleReleaseAndroidTest
out=".scratch/direct-dns/$provider/build/outputs/apk"
```

Only after separate public authorization for the provider and device, use
a fresh disposable install and no configured system proxy. The provider may
see the Direct source address. This test permits one fixed HTTPS GET, a
45-second call deadline, no redirects and no automatic retries. It does not
render or load page resources.

```sh
adb -s "${serial:?}" shell am instrument -w -r \
  -e class 'crypto.crab.app.purl.ui.web.DirectDnsQualificationTest#singleProviderHttps' \
  -e purlDirectDnsPublic "${provider:?}" \
  crypto.crab.app.purl.directdnscheck.test/androidx.test.runner.AndroidJUnitRunner
```

Require one executed passing test and the matching `direct_dns_candidate`
and `SINGLE_HTTPS_200_AND_BROKER_RETIRED` receipt. Preserve failures, remove
the disposable installation and verify ordinary package and DEX exclusion
of the diagnostic markers and the Direct qualification class. No test
automatically qualifies a provider.

## Isolated Nym build

Choose **one** of `cloudflare-sofia`, `cloudflare-lille`, `google-sofia`,
`google-lille`. Configure the three ordinary offline native inputs
`purlNymRegistryArchives`, `purlNymVerifierAar` and `purlNymRustBin`
as in [the native task](../gradle/nym-native.gradle). Use a clean disposable
checkout with no concurrent build and no other init script.

```sh
pair=cloudflare-sofia
./gradlew --offline --no-configuration-cache --no-build-cache \
  -I scripts/test-nym-dns.init.gradle -PpurlNymDnsCandidate="$pair" \
  :app:assembleRelease :app:assembleReleaseAndroidTest
out=".scratch/nym-dns/$pair/build/outputs/apk"
```

The init script changes the app output directory, substitutes a generated
one-pair policy only for release Java compilation and uses debug signing.
Never publish or distribute these APKs. Check the target package
`crypto.crab.app.purl.nymdnscheck`, its test package with suffix `.test`,
the non-debuggable target, signing identity, selected ABI and native hashes
against the ordinary release. Record commit, toolchain, generated source and APK
hashes. Use a fresh disposable installation per pair. Refuse existing packages,
mismatched paths or ambiguous devices. Install only the verified target from
`$out/release/` and instrumentation from `$out/androidTest/release/`.
Installation alone grants no permission to run a public check.

## Public traffic only with separate authorization for this pair and device

Set `serial` to the authorized disposable device. Record API, ABI, page size and
WebView package/version. Require a supported WebView with proxy override,
a validated unmetered unsuspended network and an unlocked foreground viewer.
The single check starts Nym, sends managed DNS queries to the selected provider
through the selected requester and explicitly loads `https://example.org/`.
Platform and SDK traffic may also occur. No personal URL or arbitrary target
is accepted. Do not run this as a suite.

```sh
adb -s "${serial:?}" shell am instrument -w -r \
  -e class 'crypto.crab.app.purl.nym.NymBrowsingDeviceTest#candidateDnsRequiresExactPairAndExplicitStartLoadStop' \
  -e purlNymDnsPublic "${pair:?}" \
  crypto.crab.app.purl.nymdnscheck.test/androidx.test.runner.AndroidJUnitRunner
```

Require one executed passing test and both stage receipts for the requested
pair, `READY_NO_LOAD` and `EXPLICIT_HTTPS_LOAD_AND_RETIREMENT`. A skipped test,
timeout, HTTP/DNS/TLS failure, missing receipt or uncertain retirement is
insufficient. Retain failed attempts and bounded status evidence without raw
logs. Verify retirement and remove only the disposable packages before the
next authorized case. Do not retry automatically.

This check covers plain Start, explicit Load and Stop. It does not cover worker
loss, Connect and open, global DNS containment or other providers/devices.
Keep those checks and API 30/current-Android coverage separate. Before ordinary
use, clean and rebuild without the init script and verify the ordinary package,
native library hashes and absence of the diagnostic policy marker `dns-check-`
in the target DEX. No successful test modifies the shipping list.
