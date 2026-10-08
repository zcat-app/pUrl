---
id: P-045
title: Test native hostname admission before hidden-network forwarding
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-3-viewer-controls]
design_refs: [../../design/hidden-networks-and-archive-sharing.md]
---

# P-045: Test native hostname admission before hidden-network forwarding

## Problem and evidence

The selected onion feature needs hostname policy before any adapter or native
upstream connection. `RedirectCookieUtils` currently uses network interceptors,
which run after connection acquisition; they cannot provide that admission.
`NativeFormProxyCoordinator` owns a process-wide endpoint lease but does not enforce
destination policy. P-041 measured SOCKS domain delivery for ordinary native traffic;
that does not yet demonstrate a rejecting policy broker or special-suffix handling.
The reviewed onion amendment still needs explicit human SPEC approval. This ticket
is an opt-in synthetic investigation, not production feature implementation.

## Approach and boundaries

Use one app-owned loopback SOCKS5 test broker to distinguish whether native WebView
TCP supplies a hostname which can be admitted before upstream dialing. All accepted
bytes go only to an owned loopback HTTP/WebSocket fixture; no outside destination
is forwarded, resolved or visited. One fixed synthetic allow-list stands in for
the future canonical-host classifier. It does not verify v3 checksums or I2P naming.

The broker owns its listener, bounded workers, accepted sockets and relay sockets.
Parse only SOCKS5 no-auth CONNECT with bounded domain/IP/port framing and deadline.
Reject unsupported commands, malformed/truncated input, denied hosts and retired
generation before invoking the fixture connector. Record aggregate decisions and
connector invocations, never page URLs/bodies/private identifiers. Close invalidates
admission, closes sockets and listener and shuts down owned workers. No replacement
worker can escape the bound. Device WebViews own proxy configuration until normal
block/stop/destroy, then clear; cleanup must preserve the production lease rules.

Compare: callbacks cannot cover WebSockets/native redirects; an endpoint alone can
forward wrong-network traffic; a host-aware broker can admit native TCP independently
of page callbacks. The gate addresses only this boundary. No VPN, UDP/system DNS,
Safe Browsing containment, real native Tor/I2P readiness, cookie profile or TLS
guarantee is inferred. Existing P-041 DNS/Safe Browsing limitations remain.

Keep helper and fixture/device test sources under opt-in `app/src/hiddenRoutes/`
with an init script. Ordinary production/debug/release source sets are unchanged.
Reuse bounded test UI dispatch and existing local fixture patterns; do not build
another browser lab. No dependency installation, full matrix or resource-guard bypass.

## Implementation and test plan

1. Implement a small test-only broker with injectable loopback connector and counters.
   Host protocol tests must distinguish successful admitted forwarding from refusal;
   test malformed/unsupported/truncated inputs, denial and retirement/cancellation.
2. Add one opt-in device discriminator for a controlled valid synthetic onion host:
   successful native HTTP/form and WebSocket traffic through the broker, and a
   denied special-network redirect/resource with zero connector calls. Test-only
   cleartext exceptions must be confined to the diagnostic APK, never production.
3. Confirm normal APK exclusion and opt-in build/lint. Run the device discriminator
   under the existing memory guard, Intel host renderer and one heavy-job slot;
   retain exact observed host type and positive/negative counters. No public service.
   The minimal runner extension, if needed, must retain all limits, locking, health
   admission, selected XML validation and owned-emulator cleanup.
4. If native requests omit usable host identity or silently bypass the broker, stop
   this approach with the failure evidence and bounded alternatives. Do not infer a
   production fix from the test. Before substantive implementation, separately test
   actual canonicalization/checksum and pre-connection redirect semantics, then the
   complete archive owner transition and real native onion readiness gates.

## Acceptance

- [x] Successful native TCP controls demonstrably invoke only the owned connector.
- [x] Denied/unsupported/stale requests invoke no upstream connector.
- [x] Ownership, parser bounds and cancellation checks pass without surviving workers.
- [x] Opt-in diagnostic code/configuration is absent from ordinary APKs.
- [x] Repeatable commands/results and limitations recorded; fresh Astra/high review.

## Verification

Executed 2026-10-08 with JDK25/Gradle9.8/AGP9.4.1, API36 x86_64,
WebView153.0.8010.36, Intel Iris Xe/Mesa25.2.8 and Vulkan disabled. Commands use
the ordinary user, the existing6144MiB admission guard,5GiB high/6GiB hard memory
cap,512MiB swap,300% CPU,one Gradle worker and build-before-emulator order.

```bash
env -u __NV_PRIME_RENDER_OFFLOAD -u __GLX_VENDOR_LIBRARY_NAME -u __VK_LAYER_NV_optimus \
  PATH="$PWD/.scratch/gpu-tools/bin:$PATH" ANDROID_EMULATOR_FEATURES=-Vulkan \
  PURL_TEST_GPU=host scripts/test-local.sh --hidden-routes
```

The first run compiled target/device sources but failed1/10 host tests: an idle
relay socket timeout retired before the watchdog recorded its reason. No emulator
started. The correction uses one locked idempotent timeout transition and strengthens
the discriminator with continuing bidirectional traffic, so inactivity alone cannot
satisfy its absolute deadline. Cancellation still records zero timeouts.

The corrected run passed10/10 host tests, debug/instrumentation assembly and lint,
then1/1 device test with no failures/errors/skips. Native HTTP, exact POST body,
WebSocket acknowledgement and image controls succeeded. The broker saw11 domain
requests,7 connector calls and4 denials; denied image/redirect targets added zero
connector calls. IP-address requests were zero. This is fixed-host synthetic policy,
not validation of every canonical hostname, production lease or TLS path.

Scope peak was4795281408bytes; all high/max/OOM events were zero; minimum available
memory5861MiB during the run. Actual emulator peak RSS2948668KiB. The runner stopped
its owned emulator. A subsequent ordinary debug and unsigned release rebuild in
the same resource limits confirmed diagnostic class/resource absence, with the
opt-in target APK as the positive detection control. No distribution signing,
version update or publication occurred. Normal build peak1348399104bytes, no memory
events. Final `bash -n`, `shellcheck` and diff checks pass. Six focused fake-runner
checks passed, with exact profile selection repeated after final flag/log additions;
these check harness admission/cleanup, not WebView behavior.

Ignored evidence: `.scratch/local-test-sofk10NE/` retains the failed host XML;
`.scratch/local-test-sDjwu3e0/` holds passing host/device XML, aggregate logs,
renderer/limits/resource receipts and diagnostic APK identity;
`.scratch/P-045-root-1/` holds normal rebuild/exclusion and runner-check receipts.
Sandbox-only socket/KVM access failed; actual tests ran outside that sandbox as
the ordinary user. No privileged host settings changed.

Known diagnostic cleanup: an unconfirmed proxy callback/destruction fails without
clearing under a live renderer; its closed broker remains until the runner stops
the isolated test process. The fixture does not establish general TCP half-close.
Canonicalization/checksum parity, real onion/Tor/I2P exchange, special-suffix DNS
hints, UDP/Safe Browsing, production cookies/body inspection, TLS and full archive
owner transitions remain later gates. P-041 DNS limitations are unchanged.

## Review and completion

Fresh-context `gpt-6-astra`/high reviewer `/root/hidden_route_gate_review`
returned **APPROVE**, with no blockers or missing checks for this bounded gate.
[Actual report and reviewed manifest](../../verification/P-045-hidden-route-review/report.md)
identify base2ae72f51 and13-file diff SHA256
`b99489691f426694ed8ebb40e7cacfff0d9393758465adfc053d194b18a2131e`.
Only this ticket's review/completion metadata was updated after the reviewed snapshot;
executable sources are unchanged. Local integration is recorded in Git. This ticket
finishes the synthetic investigation, not the production feature or whole goal.
Proposal review APPROVE was Astra/medium and covers planning only. Root serializes heavy work and owns integration. Existing untracked
Python cache and unrelated worktree/parent owners must be preserved. Production
SPEC adoption and the complete feature implementation are later goal stages.
