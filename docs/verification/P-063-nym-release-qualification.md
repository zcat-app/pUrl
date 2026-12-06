# P-063 Nym release qualification

## Covered basic browsing class

| Attribute | Current qualification |
| --- | --- |
| Android | API 34 |
| Native process | 64-bit on aarch64 with 4 KiB process pages |
| Build | Ordinary non-debuggable release with the packaged `arm64-v8a` Nym worker library and Android verifier. The original worker verifies native initialization and its listener before route readiness. |
| WebView | The provider selected by Android. The viewer must initialize it and obtain a positive `PROXY_OVERRIDE` result. An update or package replacement is eligible for a fresh check. |
| Basic-browsing provider exclusions | None recorded for this release. The evidence record can exclude a known broken provider build before probing its capability. |

The provider observation is process-local and keyed by package, version code
and package update time. It grants no renderer lease, worker ownership or
destination authority. B-1 destination and requester qualification, the
explicit Start and Load decisions, and the original worker and proxy barriers
continue to apply. Native Forms and script networking retain their separate
provider evidence and consent requirements.

## Basis for reuse

- The [P-063 acceptance record](../plan/tickets/P-063-nym-viewer-integration.md#release-evidence-to-carry-forward-after-entry)
  records the measured native traffic, refusal, worker ownership and recovery,
  logging, DNS scope and idle-data cases. It records battery cost as unavailable.
  The [P-064 native dependency review](../plan/tickets/P-064-native-network-dependency-upgrade.md#nokia-verification)
  includes live verification of the upgraded SDK on the same platform.
- The WebView admission slice changes release qualification and observation.
  The renderer proxy lease, worker, destination dispatch, logging and recovery
  owners remain the same as in its base release. Evidence for those unchanged
  controls carries with its recorded scope. A live qualified-platform run
  checks the updated admission path through Start, explicit HTTPS Load and Stop.
- An Android 11 x86-64 emulator with a signed in-place Google WebView upgrade
  exercises provider initialization, the cache and a protected SOCKS request
  in the same pURL installation. It verifies provider-update behavior. The
  full native route is exercised on the qualified ARM64 platform.

Additional Android APIs, process ABIs and page sizes require evidence covering
their relevant native and platform behavior before this record includes them.
The current ARM64 library's 16 KiB package alignment supports testing a 16 KiB
process. Runtime support requires a corresponding load, traffic and retirement
result. Preserve the existing availability of the other routes.
