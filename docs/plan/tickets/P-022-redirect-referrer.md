---
id: P-022
title: Enforce referrer limits before followed HTTP requests
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-7-redirect-referrer-privacy"]
design_refs: ["../../design/navigation-lifecycle.md"]
---

# P-022: Enforce referrer limits before followed HTTP requests

## Problem and evidence

[P-017](../../verification/P-017-handoff-compatibility.md) measured the original
adapter forwarding a full source Referer despite a redirect response declaring
`Referrer-Policy: no-referrer`, on direct and synthetic SOCKS transports. The user
selected retaining the original viewer with focused repairs after P-021. This
information-disclosure fix precedes further origin-handoff or form-repair work.

## Approach and boundaries

Keep the original viewer/OkHttp path. A per-call referrer state in the existing
per-hop interceptor applies redirect response policies before following requests.
The first intercepted request stays as supplied by WebView. Subsequent hops can
only retain, reduce or remove that referrer; never invent it from a destination URL
or restore information removed earlier in the chain. Recognize the eight policy
values and use the last valid token in repeated/comma-separated response headers.

WebView does not expose the originating document's effective policy. Until a valid
redirect policy is received, preserve existing referrer forwarding rather than
infer a new policy. This avoids an additional authentication compatibility change.
Under strict policies, treat HTTPS-to-HTTP as a downgrade, including local addresses.
Do not claim full browser referrer-context fidelity. Unknown/empty response policy
inherits the current rule. Invalid/ambiguous referrers on follow-ups are omitted once an explicit policy is known.

Selected transport, cookie authority/feedback, body/method behavior and request
ownership stay intact. No new UI setting/notice, renderer handoff, engine migration,
archive change or full traffic-isolation claim. Existing native bypasses and other
adapter limitations remain separate work.

## Acceptance

- Initial Referer remains unchanged. Response no-referrer prevents the next wire
  header; original absence remains absent even under a later permissive policy.
- Origin/same-origin/strict policies enforce scheme/host/effective-port comparisons
  against the referrer source; removed path/query/header cannot reappear later.
- Repeated/comma headers, invalid/absent values and multi-hop persistence are tested.
- Direct and synthetic SOCKS receipts establish actual enforcement in top-level
  and resource call paths; a real WebActivity submission establishes integration.
  Preserve exact tested POST bytes/methods and no extra requests.
- Existing cookie, lifecycle, body/settings and transport regressions pass.

## Verification

Meaningful JVM policy regressions, full guarded debug device suite (including new
TLS wire and viewer cases), debug assembly and lint. Preserve the 8 GiB launch
floor and resource caps; stop owned emulator before fresh-context Astra/high review.
Check docs, links and diff. No live account or external playground is needed.
Results and remaining limits will be recorded here before completion.

See [verification record](../../verification/P-022-redirect-referrer.md) for exact scope and results.


## Results

Final guarded full run passed 100 JVM and 77 device methods, debug/test assembly and
lint (0 errors, 265 existing warnings). The six new device methods include direct/
SOCKS controls and real WebActivity integration. Final source preserves exact
unknown-policy headers; explicit-policy restrictions and compatibility boundaries
are recorded in verification. Owned emulator stopped before independent review.


## Review and completion

Fresh-context `/root/p022_reviewer`, `gpt-6-astra`, high reasoning effort, returned
**APPROVE**, with no blockers or required missing checks. Reviewed base
`7a82963ab9e4af7baea3a96da6e10a40f92fb999`, complete patch SHA256
`098e1531deaa40746028069adf65fed8bd1ada4251282098046b1ae822b90568`.
Reviewer independently verified patch/working-tree and source-hash identity, pinned
OkHttp follow-up behavior and referrer algorithms, integration, exact test XML and
build/lint/resource evidence, whitespace/links and emulator cleanup. No heavy review
run. No optional changes were required within scope.

Only review/completion documentation changed after approval; production/test source
matches the tested/reviewed snapshot. Integrated locally; no push or release.
Broader routing, browser-origin and body-fidelity limitations remain separate work.
