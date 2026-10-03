---
id: P-015
title: Validate a shared navigation lifecycle and redirect response handoff
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/navigation-lifecycle.md"]
---

# P-015: Validate a shared navigation lifecycle and redirect response handoff

## Problem and evidence

P014's real public viewer probe rendered a redirected destination while retaining
the initial document URL. A relative destination resource was requested from the
initial host. The current adapter returns OkHttp's final response to WebView's
original interception; WebResourceResponse cannot express a final URL or a 3xx.
Passing cookie tests does not establish correct document identity.

User selected a shared navigation/request-lifecycle design followed by a focused
prototype before choosing compatibility restrictions or a larger transport redesign.
This brings forward foundational analysis from request-debugger topic 10. It does
not authorize blanket blocking of forms, frames or script requests.

## Approach and boundaries

Define shared ownership for page attempts, requests, cancellation and responses.
Test a retained-response handoff: navigate to the final URL with a one-use marker
and satisfy that interception from already-fetched bytes, without a second call.
Use real WebView, the bundled inspector, controlled TLS destinations and synthetic
SOCKS transport. Keep the experiment in the test APK; production behavior remains
unchanged. Distinguish feasibility in the harness from production integration.

Final non-GET handling, embedded/cross-origin script redirects, browser-native
traffic and unsupported-provider behavior need explicit evidence and decisions.
The prototype must not silently choose a reduced product capability. This ticket
is complete when it produces reviewed findings and a concrete implementation
recommendation, not when the production origin defect is fixed.

## Acceptance

- [x] Shared design names page/request ownership, lifecycle and transport leases,
      cancellation and stream ownership, and how the debugger can reuse them.
- [x] Real-provider prototype records final document URL/origin/base URI and relative
      resource targets for same-origin and cross-origin redirected pages.
- [x] Server receipts establish no second fetch and retained cookie restrictions;
      direct and selected synthetic SOCKS behavior are distinguished.
- [x] Probe form-to-GET redirect handling, cancellation/missing handoff identity and
      unavailable transport; report failures and untested cases honestly.
- [x] Findings select a justified next implementation step, identify outstanding
      product choices and broader compatibility/security evidence still needed.

## Verification

Planned: guarded debug/test assembly, existing JVM/lint checks, focused device
prototype, source/diff review and fresh independent Astra/high review. The runner
retains its 8 GiB memory guard, 6 GiB scope and single-emulator cleanup. Synthetic
credentials only. No public identity provider or real account verification.

Source and reproduction steps are prepared in the
[verification record](../../verification/P-015-navigation-prototype.md).
Final guarded run 75r9Aw3h passed 4/4 device methods, debug/test assembly and lint
(zero errors, 265 warnings). The unchanged JVM suite was UP-TO-DATE with 69 passing
results. Exact cases, earlier failed attempts and resource evidence are in the
verification record. The regular device suite was not repeated for this test-only
investigation. Diff whitespace and local documentation links passed.

The prototype supports measured final-GET and form → 303 → GET handoff without duplicate
wire requests, but loses DOM referrer information. Next: implement shared request
ownership/cancellation and response cleanup; keep the handoff experimental pending
referrer/history/cache and production integration evidence. No browsing capability
restriction has been selected.

## Review and completion

Independent fresh-context `/root/p015_reviewer`, `gpt-6-astra`, high reasoning
effort, returned **APPROVE** for the eight-file packet SHA256
`d04443028befc6e4127b221119a13bc2611accf6b365dfe0a97d98b3f519cb20`
against `6d757d2e9c166fea0d8d7fcef728dd4da97d1f31`. All file hashes and
verified-run executable copies matched. No blocking findings or required checks
remain for this investigation. Review checked actual XML/logs, opt-in isolation,
resource guards, preserved negative evidence and explicitly limited conclusions.
No executable changes followed validation/review.

Approved investigation integrated locally with this completion record; no push or
release. Production handoff integration was not approved by this investigation;
the production origin defect remains open.
