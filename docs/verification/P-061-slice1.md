# P-061 slice 1 phone evidence

## Tested outcome

On 2026-11-15 the isolated P-061 probe completed direct and Nym HTTPS GETs on
the user's Nokia G60 5G, Android14/API34, ARM64,4096-byte pages, over Wi-Fi.
The direct source IP stayed stable across the run. The Nym IP-echo response
reported a different source IP, which matched the host address of the selected
Network Requester in the official public Nym directory. zecsite.org also
returned HTTP200 through that same SDK client and explicit SOCKS configuration.

| Observation | Actual result |
| --- | --- |
| SDK startup | 2527ms |
| Direct IP echo before / after | HTTP200,399ms /260ms, identical source IP |
| Nym IP echo | HTTP200,1483ms, different IP matching directory host |
| Direct website before / after | HTTP200,213ms /274ms |
| Nym website | HTTP200,2224ms |
| Nym request connect events | Both SOCKS, destination addresses unresolved |
| Nym request local DNS callbacks | Zero for both measured requests |
| SDK disconnect | Returned in14ms |
| Local listener after disconnect | Connection refused |
| Fresh request through stopped proxy | SocketException in12ms, no successful response |
| Diagnostic package cleanup | Host force-stop and uninstall completed |

The IP observation pertains to the IP service's request. The separate website
has no edge-log correlation in this run. The evidence combines an explicit
SOCKS path, SDK-selected requester, matching public directory host, stable
direct baseline and unavailable-proxy failure. It establishes this tested
OkHttp path. WebView, cross-app access, DNS-prefetch and adverse lifecycle
cases belong to later slices.

## Exact inputs

- Official nym-sdk1.21.6. Published crate SHA256
  `52a1041dd5fd7954818b87980c8b1d6a439e0607a07442602482b85241959735`.
- Rust1.100.0, NDK29.0.14206865/API30, two build jobs.
- Rustls platform verifier0.7.1 and checksum-pinned Android helper0.2.0.
- Successful phone-run APK SHA256
  `3f7e18732e9a1367622a3b09955d28ed543f4210305be358b275d5c21f64bf6f`.
- Native library SHA256
  `e56e4309429d0c9e6f4bfe8492303e3b881069eb27ab90fa846e410ce85add3b`.
- Cargo.lock SHA256
  `891ee582b76db3534df651e4b6efc1f647f7517a95d0121235959c804439d5db`.

The ignored `.scratch/p061-phone-run-5/` contains the host/source hashes,
instrumentation output, checkpoint receipt, sanitized summary and selected
public directory entry. Retain raw IPs and response bodies locally. Reproduce
using [the probe instructions](../../tools/nym-prototype/README.md).

The final exact-package host runner repeated the same APK in run6. Startup
was5027ms, Nym IP echo2748ms, Nym website2935ms and disconnect13ms. Its direct
IP remained stable, its Nym IP differed and again matched the selected
requester's public directory host. Both Nym requests recorded SOCKS connect
events and zero local destination DNS callbacks. The stopped-proxy request
failed in11ms, and force-stop/uninstall completed. This is two scoped functional
runs, without a performance benchmark or all-device claim.

## Failures retained and correction

1. An initial native build compiled an obsolete bridge dependency graph during
   addition of Android verifier initialization. The subsequent locked build passed.
2. Phone run1 stopped before installation because the host treated an absent
   package's nonzero `pm path` result as an error. A package-list check first
   corrected admission for the successful run. The final runner queries only
   the exact package, handles expected absence and refuses device errors.
   Four mocked regressions cover those outcomes.
3. Phone run2 failed its direct baseline with UnknownHostException before Nym
   startup. Android reported no default network and airplane mode enabled.
   The user subsequently connected Wi-Fi.
4. Runs3 and4 reached native startup after both direct baselines returned200.
   Verifier0.7.0/Android helper0.1.1 rejected the Nym directory certificate.
   Bounded logging of this process's verifier warnings identified
   `CertPathValidatorException: Certificate does not specify OCSP responder`,
   misclassified as Revoked. The published verifier0.7.1/helper0.2.0 fix
   corrected the connection on run5 with certificate verification enabled.
   The helper's merged configuration permits HTTP only for its listed CA CRL
   hosts and denies general cleartext. See
   [upstream issue221](https://github.com/rustls/rustls-platform-verifier/issues/221).

The user explicitly approved installing/running/removing this diagnostic,
INTERNET and ACCESS_NETWORK_STATE, and access to its own report. Later phone
operations were confined to that scope.

## Build and exclusion checks

The final locked offline ARM64 native build and diagnostic debug assembly/lint
passed. Lint reported zero errors and two warnings. The ordinary Gradle project
list excludes nymPrototype.

An ordinary clean-build attempt terminated with SIGTERM at native generation.
Its retry completed debug assembly successfully using the required local
Go1.26.9 SDK. Ordinary APK SHA256
`68036cd1cd3f20a675ebfb6e7e5c96e6ef69c786fead01b6d9e23b0fa9e9c6de`.
Inspection of its manifest, every DEX and archive native-library paths found no
probe package, bridge class or Nym probe library.

Independent slice1 review passed after the host corrections below.
P-061's later slices remain planned.

## Independent review round 1 and host correction

Fresh-context Astra/high reviewer `/root/p061_slice1_review` returned REWORK
for staged tree `6db55378923ade90dc3f9e8c7a0c50e2c8f38030`.
It independently corroborated both phone results, source and APK hashes and
ordinary-artifact exclusion. Its blockers were host cleanup that could skip
uninstall after an earlier failure and acceptance of any IOException as the
stopped-proxy result, including an error after receiving an HTTP response.

The host now attempts force-stop, report collection and uninstall independently,
records cleanup errors and preserves the original run failure. It requires
exactly one stopped-proxy control, SOCKS policy, listener refusal, a connection
exception and no HTTP status. The Android APK is unchanged. Thirteen host
regressions pass, including full mocked main() runs with force-stop failure,
receipt timeout, local disk failure and an original instrumentation failure.
HTTP503 and failure after HTTP200 headers are rejected. The stricter classifier
passes both preserved real phone receipts5 and6.

The same independent fresh-context reviewer, `/root/p061_slice1_review`,
model `gpt-6-astra`, high reasoning effort, returned APPROVE on re-review of
staged tree `0b930bb6900e66ce23a80eed1545e03bd52725d1`. It reran all13
host tests, classified both saved phone receipts, checked their artifact/source
identity and found no required slice1 checks remaining. Re-review used saved
workspace evidence and made no phone or network calls. Its approval covers
the bounded diagnostic slice, with app-only access and WebView routing left
to subsequent slices. The reviewed work is retained on
`codex/p061-nym-slice1`; main integration remains separate.
