# P-063 Nym release qualification

## Runtime admission scope

| Attribute | Current runtime admission |
| --- | --- |
| Android | Android 11+ (API 30+, matching `minSdk 30`) |
| Native process | All supported app ABIs (`arm64-v8a`, `x86_64` on 4 KiB or 16 KiB process pages; `armeabi-v7a` on 4 KiB process pages) |
| Build | Ordinary non-debuggable release with the packaged Nym worker library (`libpurl_nym_native.so`) for the running ABI and Android verifier. Debuggable builds remain refused (`PLATFORM_UNQUALIFIED`); builds without a packaged library for the running ABI return `WORKER_MISSING`. The original worker verifies native initialization and its listener before route readiness. |
| Shipped native stack | Nym SDK and client core 3.0.1, with the locked Rust dependencies and Android verifier from [the native source directory](../../app/src/main/nym/). |
| WebView (basic browsing & consented native Forms) | Any non-excluded provider selected by Android. The viewer must initialize it and obtain a positive `PROXY_OVERRIDE` result. An update or package replacement triggers a fresh check. |
| WebView (consented script networking) | Basic Nym admission plus a matching positive `DOCUMENT_START_SCRIPT` result for document-start WebRTC removal. |
| Provider exclusions (denylist) | None recorded for this release. Known broken WebView builds can be excluded by `(packageName, versionCode)` before probing capability. |

Each provider capability observation is process-local and keyed by package,
version code and package update time. It grants no renderer lease, worker
ownership or destination authority. B-1 destination and requester qualification,
the explicit Start and Load decisions, and the original worker and proxy
barriers continue to apply. Consented scripts-off native Forms and consented
script networking preserve their separate B-3 consent and renderer controls.
Runtime capability checks do not establish TLS, same-port downgrade or
invalid-certificate handling on unexercised WebView providers; those rely on
representative verification below and the optional provider denylist.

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

## Directly exercised vs. capability-admitted configurations

Directly exercised hardware and emulator evidence currently covers:
- **Nokia ARM64 phone (Android 14 / API 34, 64-bit `aarch64`, 4 KiB pages):**
  - Basic scripts-off Nym Start, explicit HTTPS Load, worker termination/recovery,
    malformed-requester refusal, scoped logging and Stop on Nym SDK 3.0.1 with
    Google WebView 158.0.8127.92.
  - Native forms and scripts/secure WebSocket TLS/downgrade/invalid-certificate
    checks on Google WebView version code `810305003` (recorded in P-063).
- **Android 11 (API 30) x86-64 emulator (4 KiB pages):**
  - Signed in-place Google WebView provider upgrade, process-local capability
    cache invalidation and protected SOCKS proxy traffic (without the ARM64 Nym
    worker binary).

Capability-admitted without direct live-traffic hardware evidence yet:
- Android 11–13 (API 30–33) and Android 15+ (API 35+) devices.
- 16 KiB page-size 64-bit devices (both `arm64-v8a` and `x86_64` libraries are
  verified for 16 KiB ELF `LOAD` alignment, but 16 KiB runtime
  load/traffic/retirement has not been directly executed on hardware or a strict
  16 KiB guest).
- `x86_64` and `armeabi-v7a` live Nym worker runtime (both targets cross-compile
  offline cleanly with Rust 1.100.1 + NDK r30 and pass ELF verification —
  16 KiB LOAD on `x86_64` and 4 KiB LOAD on `armeabi-v7a` — while live Nym
  network traffic has so far been exercised directly on Nokia ARM64 API 34).
- Non-Google WebView providers (e.g., GrapheneOS Vanadium, Mulch, Cromite, OEM
  WebViews) and newer Google WebView builds beyond those listed above.

If an incompatible Android version, page-size runtime issue or broken WebView
build is observed, exclude it explicitly via the provider denylist or platform
guard while preserving the other routes.

## Refusal presentation

Home explains why Nym cannot be selected and leaves Direct and Tor available
for eligible addresses. An initialized viewer reports a missing proxy
capability in its existing blocked-state notice. Android package identity and
probe outcomes continue to control admission. The explanation grants no route
authority. The viewer leaves Start disabled and Load unavailable for a
qualification refusal.
