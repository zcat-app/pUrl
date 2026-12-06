# P-063 Nym release qualification

## Covered basic browsing class

| Attribute | Current qualification |
| --- | --- |
| Android | API 34 |
| Native process | 64-bit on aarch64 with 4 KiB process pages |
| Build | Ordinary non-debuggable release with the packaged `arm64-v8a` Nym worker library and Android verifier. The original worker verifies native initialization and its listener before route readiness. |
| Shipped native stack | Nym SDK and client core 3.0.1, with the locked Rust dependencies and Android verifier from [the native source directory](../../app/src/main/nym/). |
| WebView | The provider selected by Android. The viewer must initialize it and obtain a positive `PROXY_OVERRIDE` result. An update or package replacement is eligible for a fresh check. |
| Basic-browsing provider exclusions | None recorded for this release. The evidence record can exclude a known broken provider build before probing its capability. |

The provider observation is process-local and keyed by package, version code
and package update time. It grants no renderer lease, worker ownership or
destination authority. B-1 destination and requester qualification, the
explicit Start and Load decisions, and the original worker and proxy barriers
continue to apply. Native Forms and script networking retain their separate
provider evidence and consent requirements.

## Current qualification and prior evidence

- The [P-063 acceptance record](../plan/tickets/P-063-nym-viewer-integration.md#release-evidence-to-carry-forward-after-entry)
  contains prior results, including the scoped DNS and idle-data observations.
  It records battery cost as unavailable. The [P-064 native dependency review](../plan/tickets/P-064-native-network-dependency-upgrade.md#nokia-verification)
  tested SDK 3.0.0 on the same platform. The shipped 3.0.1 worker and its build
  inputs differ. The earlier native refusal, recovery and logging results
  describe their measured builds.
- The current 3.0.1 native build has a separate Nokia API 34 ARM64, 4 KiB
  Start, explicit HTTPS Load and Stop result with Google WebView 158. The first
  attempt reached Ready and failed to load that public page with an unspecific
  error. A repeat with the same APKs and provider completed.
- An Android 11 x86-64 emulator with a signed in-place Google WebView upgrade
  exercises provider initialization, the cache and a protected SOCKS request
  in the same pURL installation. It verifies provider-update behavior. The
  full native route is exercised on the qualified ARM64 platform.

## Native 3.0.1 verification for the refusal correction

The Nokia API 34 ARM64, 4 KiB tests used Google's Android WebView
158.0.8127.92. All nine ARM64 native libraries in the ordinary and isolated
test installations have identical bytes. The SDK 3.0.1 worker library
has SHA-256 `7a8ee350d02c7bc4fe08313f37697b6e7394f6f71aee37b82b5c9857d107e502`.
The isolated build adds a worker log control and uses a separate package.

- The original JNI refused a malformed synthetic requester with code -2
  and reported a zero listener port before and after the attempt and Stop.
  The scoped log control was present and the malformed value was absent.
- In the live HTTPS case, the original worker and matching renderer loaded
  the page. Terminating that exact disposable worker retired the renderer
  and left the old route unable to send requests. The replacement worker
  required a fresh, confirmed Start and a separate Load. The page loaded
  through the replacement and Stop retired it.
- A per-PID and per-UID check observed its positive log controls in the
  viewer and both workers. The synthetic HTTPS query value was absent
  during the observed window. No raw device logs were retained.
## Automatic exit exclusion

Quad9 disabled service for queries it identifies as originating in France on
November 24, 2026. A fresh Lille worker on the Nokia reached Ready, then
Quad9 returned DNS `REFUSED` for both `example.org` and `zecsite.org`.
The original and replacement Sofia workers loaded both sites. The Lille
failures occurred before a destination connection. See the
[Quad9 withdrawal announcement](https://quad9.net/news/blog/quad9-service-deactivation-in-france/).

Automatic excludes the exact Lille requester with Quad9. An explicit Lille
selection remains available and can still fail at DNS with Quad9. Restoring
that pair to Automatic requires a successful live lookup and explicit Load
after recovery through that pair. The exclusion follows the tested requester
and resolver pair. The displayed city and the phone's location grant no
admission authority.

Additional Android APIs, process ABIs and page sizes require evidence covering
their relevant native and platform behavior before this record includes them.
The current ARM64 library's 16 KiB package alignment supports testing a 16 KiB
process. Runtime support requires a corresponding load, traffic and retirement
result. Preserve the existing availability of the other routes.

## Refusal presentation

Home explains why Nym cannot be selected and leaves Direct and Tor available
for eligible addresses. An initialized viewer reports a missing proxy
capability in its existing blocked-state notice. Android package identity and
probe outcomes continue to control admission. The explanation grants no route
authority. The viewer leaves Start disabled and Load unavailable for a
qualification refusal.
