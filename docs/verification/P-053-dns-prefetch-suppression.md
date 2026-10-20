# P-053 narrow DNS-prefetch suppression investigation

Status: negative feasibility finding; diagnostic-only. Ordinary artifacts restored;
fresh Astra/high review approved the bounded research disposition. No shipping
filter or DNS protection claim; both Android component gates remain failed.

The user requested a narrow DNS-prefetch suppression investigation, preservation
of the warning, and actual leak/website-compatibility checks. The current warning
fallback and B-13's DNS **Not tested** remain unchanged. No production VPN,
resolver, engine replacement, broad DOM wrapper or active end-user leak test is
selected. The earlier VPN trials are separate historical evidence.

## Discriminator

The excluded `app/src/dnsPrefetch/` helper uses the already pinned jsoup parser's
original source ranges to replace only actual HTML link `rel` attributes containing
the `dns-prefetch` token. Other relation tokens survive; the document is not
reserialized. All bytes outside those attributes survive unchanged. Finite strict
UTF-8 input, parse ambiguity, cancellation, node/patch/output limits and unsupported
input produce diagnostic refusal. These restrictions do not authorize new blanket
website refusal in the shipping viewer.

The opt-in Android test installs the helper only in a test HTTP-client interceptor
after an actual owned TLS response and before the existing WebActivity response
boundary. Ordinary app sources have no filter hook. Both ordinary Direct and a
controlled ready Tor/SOCKS route use the production renderer/native leases. This
is not real Tor-circuit or I2P composition evidence. No page names are resolved by
an added app resolver; the independent resolver calls are explicit synthetic
diagnostic positives on the owned emulator only.

The exact method compares unfiltered/filtered static hints with scripts off/on,
script-created DOM links, document.write, innerHTML, iframe srcdoc and Link-header
holdouts. Fresh documentation-domain names distinguish every case; no real onion
or I2P destination is disclosed to ordinary DNS by this trial. Independent successful
host UDP53 sends are observed by the existing bounded observer with live original
forwarding-process identities and bracketing resolver positives. This observer
does not cover connected guest sockets, TCP/encrypted DNS, all system services or
all providers. Empty capture, missing positives and unhealthy observation cannot
establish protection. Dynamic/header/frame holdouts are not silently rewritten or
counted as suppressed simply because the static case passes.

Paired controlled compatibility pages check original UTF-8 text, a mixed
stylesheet/hint relation, CSS, a real image, a frame, allowed hashed inline script,
rejected unapproved inline script, accepted valid SRI and rejected invalid SRI,
actual fetch/XHR POST bytes, anchor navigation and a real form POST. No security
policy is relaxed by filtering. These finite checks cannot establish compatibility
with every website or all original native-form paths.

## Commands and evidence

Run only in the resource-aware owned-emulator window:

```bash
PURL_DNS_PREFETCH_TRIAL=1 \
PURL_TEST_CLASS=crypto.crab.app.purl.ui.web.DnsPrefetchDeviceTest#staticFilteringAndDynamicHoldoutsHavePositiveDnsAndCompatibilityControls \
PURL_TEST_READ_ONLY=1 PURL_TEST_AVD=Purl_P053_API36_ReadOnly \
PURL_MIN_AVAILABLE_MIB=8192 scripts/test-local.sh --full
```

Retain the normal configured JDK/SDK/pinned Go toolchain and the documented owned
AVD, GPU and guest profile. The selector requires an owned API30/36 read-only cell,
owns its instrumentation arguments, adds only `test-dns-prefetch.init.gradle`,
cleans overlay outputs and preserves resource/device/health/exact-XML guards.
After the diagnostic, clean/rebuild ordinary APKs and verify actual DEX/manifest
exclusion. Never distribute diagnostic test APKs.

- Standalone 128MiB host JVM: **14 tests passed**, including exact source
  preservation, mixed relations, entities/unquoted attributes, raw script/JSON/CSS,
  CSP-protected script bytes, strict encoding, bounds, cancellation and the explicit
  unfiltered dynamic path. The first run found that jsoup String parsing treats a
  UTF-8 BOM differently from byte-stream decoding; the corrected helper accounts
  for the removed parser prefix while preserving original output bytes. Failed
  first result retained. Evidence: ignored `p053-dns-prefetch-host-1/2` capsules.
- Evidence-admission and early runner-selection checks: **10 tests passed**.
  Synthetic records exercise empty/missing controls, actual filtered escape,
  unhealthy observation, foreign sender/nonce, duplicate cases, wrong scripts,
  no-op filtering, missing compatibility/security checks and invalid selectors.
  These are analyzer tests, not simulated Android evidence.
- API36 first Android run: main/test assembly, all14 parser JVM tests and lint
  passed. The exact Android method executed146.148s on API36/x86_64/4KiB/
  WebView133.0.6943.137 and reached all28 hint cases, all four paired compatibility
  cases and the final resolver control. The independent observer completed with
  52 selected A/AAAA sends, EOF, zero faults and zero pending calls. No filtered
  ordinary static-hint name was observed; all five filtered holdout paths still
  emitted A/AAAA on both Direct and controlled Tor. These are **partial results**:
  the final SOCKS fixture health assertion failed after rejecting an unexpected
  destination, and no component-complete marker exists. Strict analysis correctly
  remains NOT ADMITTED. Inputs/APK identities, failed XML and the original
  emulator/launcher/forwarder retirement are preserved in the ignored first-run
  capsule. This is not a passing Android/privacy acceptance result.
- Next discriminator records the exact rejected SOCKS host/port and current
  synthetic case before the same original refusal. It does not admit or forward
  another destination, change the parser, ignore fixture health or synthesize a
  completion marker. This is a diagnostic change targeting the concrete failure,
  not an unchanged retry solely to obtain a green final assertion.
- A standalone64MiB localhost check of the added refusal observer passed: it
  receives the exact requested hostname/443, closes the requesting stream, creates
  no connection to the owned origin, and retains both the original `healthy()` and
  post-cleanup failure. Its first execution was refused by the network sandbox
  before a socket could be created; the ordinary-user host-permitted run passed.
  This verifies the diagnostic observer, not Android DNS or browser behavior.
- The changed API36 diagnostic repeated the28 hint/four compatibility cases and
  both resolver controls on the same recorded WebView133 cell. Actual installed
  main/test APK hashes matched the frozen build artifacts;1334 source/build inputs
  were unchanged throughout. All14 parser JVM checks and lint passed. Its exact
  Android method ran164.921s and failed the same final SOCKS fixture-health check.
  Strict analysis remains NOT ADMITTED; no completion marker was invented.
  The observer again completed with52 selected A/AAAA sends, EOF/zero faults/zero
  pending calls. Four filtered ordinary static-hint cases had zero selected sends;
  all ten filtered DOM/write/innerHTML/srcdoc/Link-header cases emitted A and AAAA.
  This is scoped partial evidence, not a passing privacy or compatibility gate.
- The new observer identified four refused requests for
  `content-autofill.googleapis.com:443`: two while the unfiltered Tor form fixture
  was active and two while the filtered Tor form fixture was active. None was
  forwarded. The exact133 Chromium source's
  [Autofill crowdsourcing manager](https://chromium.googlesource.com/chromium/src/+/133.0.6943.137/components/autofill/core/browser/crowdsourcing/autofill_crowdsourcing_manager.cc)
  identifies that hostname as its default server. This supports identification of
  the endpoint, not attribution of a particular app form/payload or proof that any
  form contents reached Google. No payload was inspected. No new Autofill policy,
  system setting or endpoint allowance was selected. This separate native-browser
  observation exists in the baseline and cannot be attributed to the filter.

## Result and next boundary

The ordinary static HTML mechanism is a plausible partial mitigation, but this
bounded UTF-8 parser is **not selected for production**. It demonstrably leaves
other measured DNS-prefetch triggers intact. Its diagnostic bounds/parse refusal
also preclude an all-websites compatibility claim. The finite page/resource/form
and CSP/SRI assertions reached their passing receipts in both failed Android runs;
this does not erase the final fixture failure or certify arbitrary sites.

Keep the warning and DNS Not tested, preserve external VPN coexistence, and keep
the native Autofill observation separate for follow-up. Do not disable Autofill,
accept/forward its endpoint, ignore fixture health or rerun unchanged merely to
obtain green. Broader DOM wrapping, rewriting embedded documents/headers and any
shipping response policy need their own concrete compatibility/coverage decision.
The narrow investigation does not complete the remaining P-053 work.

Clean ordinary debug/main-test assembly and all1212 ordinary JVM methods in104
reports passed after the diagnostic. Actual APK DEX/manifest inspection excludes
the new hint filter/test and the previous VPN/seed/bounds/capture overlays. The
ordinary build owner/scope and both original emulators/forwarders are retired.
Latest source-matched diagnostic lint passed; four focused fake-SDK runner and
DNS-observer regressions also passed. Brief implementer correction check confirmed
no shipping hook, no changed SPEC/VPN/security policy, preserved failures/unknown
payload scope, and the source/artifact/runtime distinctions above. Full P-053
acceptance and integration remain pending.

[Independent fresh-context Astra/high review](P-053-dns-prefetch-review/report.md)
returned **APPROVE — bounded diagnostic research packet only**, with no blocking
findings or missing checks for that disposition. This does not promote either
failed Android method, enable a production filter or complete full P-053. The
warning stays visible irrespective of static-only partial observations.
