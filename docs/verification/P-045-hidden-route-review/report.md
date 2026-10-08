# P-045 independent implementation review

**Verdict: APPROVE.** The submitted implementation and retained results support the bounded synthetic hostname-admission investigation. They do not establish production onion/I2P support, DNS containment, or complete viewer routing.

Reviewer: `/root/hidden_route_gate_review`, independent fresh-context Astra (`gpt-6-astra`), high reasoning effort, as required by the review invocation. Date: 2026-10-08. The parent owns recording the collaboration run ID and integration.

Reviewed base: `2ae72f51ae21ad8d4962913c155bbd43250d2c88`. Reviewed diff SHA-256: `b99489691f426694ed8ebb40e7cacfff0d9393758465adfc053d194b18a2131e`. Independently verified every byte count and SHA-256 in the 13-file `manifest.json`, and the diff hash. Reviewed the snapshot, including all newly added diagnostic sources and init script. Concurrent P-046/P-047/P-048 and design changes are outside this verdict.

## Findings and disposition

No blocking findings. No implementation correction is required for this bounded gate.

The fixed hostname/port policy precedes the sole numeric-loopback connector (`HiddenRouteBroker.java:141–153`). IPv4/IPv6 requests cannot match the admitted domain; unsupported commands and address forms return before connection. Closure and connector admission share the same lock. I checked the counterexample of closure racing parsed admission: closure either wins before the connector or follows an already admitted bounded connection and closes its sockets. The implementation does not resolve or connect to a page-supplied address.

Parser length/read deadlines, four-session admission, no-queue executors, relay byte budget and absolute session watchdog bound this fixture. Host tests exercise actual protocol bytes, positive forwarding, malformed/truncated frames, unsupported authentication/commands/address types, domain/port/IP refusal, saturation, cancellation and relay lifetime. The corrected lifetime discriminator keeps bidirectional traffic active; an idle timeout alone cannot explain its passing result. General TCP half-close and a production canonical-host classifier are explicitly outside this implementation.

The native test uses a diagnostic WebView without the production interceptor. Its HTTP/form, acknowledged WebSocket and image controls require successful received content; the form fixture verifies exact body bytes. Denied image and redirected target observations require broker denials with unchanged connector count, except for the single admitted redirect source (`HiddenRouteWebViewTest.java:73–90`). I checked the counterexample of Android cleartext refusal masquerading as broker refusal: both synthetic hosts are explicitly permitted and asserted, and the test waits for the broker's denial counter. Neither those observations nor the absence of IP-form requests proves that every browser traffic mechanism is contained; the ticket correctly avoids that claim.

Proxy installation completes before fixture loading, and successful cleanup destroys the WebView before clearing the process-wide override (`HiddenRouteWebViewTest.java:47–57, 105–117`; `HiddenRouteDiagnosticActivity.java:45–54`). Failed setup/destruction cannot produce a passing test or clear the route beneath an unconfirmed live renderer. The documented failure cleanup relies on stopping the isolated process; it is not claimed as production lease-transition coverage.

The init script adds the broker only to host/instrumentation test source sets and the diagnostic Activity/resource/manifest only to the explicitly requested debug build. Ordinary source sets do not reference them. The runner retains resource/locking/health/cleanup controls, applies the init script to both phases, selects the exact device method, and rejects missing, stale, substituted, duplicate, extra, or skipped device results. The added runner tests exercise these selection/refusal paths. No production source or SPEC change is included.

## Validation assessed

- Passing host XML: `.scratch/local-test-sDjwu3e0/host-results/TEST-crypto.crab.app.purl.hiddenroutes.HiddenRouteBrokerTest.xml`: 10 tests, zero failures/errors/skips. The earlier failed timeout-counter test is retained under `.scratch/local-test-sofk10NE/host-results/`; it was not treated as passing evidence.
- Passing device XML and Gradle log under `.scratch/local-test-sDjwu3e0/`: exactly `HiddenRouteWebViewTest#nativeHostnameAdmissionPrecedesLoopbackForwarding`, one test, zero failures/errors/skips. Aggregate log records API 36, x86_64/64-bit, WebView 153.0.8010.36, 11 domain requests, seven connector calls and four denials, with HTTP/POST/WebSocket/redirect positive observations.
- Opt-in debug/instrumentation compilation, host tests and lint completed successfully in the retained build log. The guarded runner summary records exit zero, 4,795,281,408-byte scope peak and zero high/max/OOM events. Resource limits and host-renderer receipt are retained. No emulator/build was started by this review.
- Ordinary debug and unsigned-release builds completed successfully. Independently reopened both current APKs, verified their SHA-256 against `normal-apk-exclusion.json`, and found no hidden-route class descriptors in any DEX and no diagnostic overlay resource. The diagnostic APK receipt provides a positive detection control.
- Reviewed the six focused fake-runner checks and the recorded final exact-selection rerun. These are harness evidence, not native-network evidence. Independently reran `bash -n` and `shellcheck` against the exact snapshot runner; both passed. Independently confirmed that the device fixture's literal onion label has a valid v3 checksum/version; that single fixture check is not hostname-classifier coverage.

Required validation still missing for **this investigation**: none. The ignored `runner-checks.md` contains older chronological “pending” entries; the later XML/build/summary evidence and submitted ticket establish the final outcome.

## Scope after approval

Before a production feature can rely on this approach, retain the ticket's separate canonicalization/checksum parity, adapter pre-connection redirect, complete archive-owner transition and real native onion-readiness gates. DNS hints, UDP, Safe Browsing routing, TLS, real Tor/I2P exchange and production body/cookie controls remain unverified by P-045. These are future product gates, not unresolved acceptance checks for this explicitly synthetic investigation. SPEC adoption still requires the user's explicit approval.

This review changed only this report. Integration and the final ticket review/status record remain with the parent.
