---
id: P-007
title: Measure Tor traffic coverage and network-enabled native readiness
status: done
kind: investigation
blocked_by: [P-006]
spec_refs: [../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-3-viewer-controls]
design_refs: [../../design/browsing.md]
---

# P-007: Measure Tor traffic coverage and network-enabled native readiness

## Problem and scope

P-006 validates bounded startup failure, controller/viewer gating and explicit
recovery without replay. Its real native fixture disables networking, so it cannot
establish successful public circuit bootstrap or complete browser traffic coverage.
Native 0.4.9.13 remains held until network-enabled readiness and recovery evidence
supports adoption. The earlier control-socket refusal remains an observed failure
with an unproven cause; a successful disabled-network trial does not resolve it.

This is the next investigation in the user-authorized implementation plan. Compare
the retained and proposed native versions in isolated bounded runs, with actual
circuit state, discovered SOCKS endpoint, lifecycle and recovery evidence. Measure
navigation, redirects, subresources, frames, service workers, WebSockets, WebRTC
and DNS using controlled destinations/proxy observations and positive controls.
Classify each case as proxied, blocked, direct or unverified; distinguish a browser
feature blocked independently of Tor from one safely routed through Tor.

## Acceptance and decision boundary

- [x] Reproducible native baseline and old/new comparison record configuration,
      Android/WebView/native versions, endpoint, state transitions and limitations.
- [x] Traffic matrix includes Tor on/off, unavailable/recovered Tor and relevant
      JavaScript settings, with positive controls proving observation works.
- [x] Any direct path governed by Tor gets a bounded fix or a concrete product
      decision with a plain-English recommendation and functionality tradeoff.
- [x] Native upgrade is adopted only with supported readiness/recovery evidence;
      otherwise retain the dependency and record a concrete unresolved finding.
- [x] No expanded privacy guarantee is claimed from mocked clients or assembly.

Do not silently disable accepted JavaScript/body-inspection controls, redesign
native restart, replace the viewer, or alter archive policy to make the matrix
pass. Bring any necessary product choice to the user with observed evidence.
HTTP adapter repair remains its own topic; coordinate reproductions with it.

## Verification and review

One resource-bounded emulator/build session at a time. Preserve the launch memory
floor, owned-process cleanup and existing privacy/JavaScript regressions. Required
checks depend on the selected fixes; an investigation result must still receive
independent fresh-context Astra/high review before completion.

## Findings and current boundary

Investigation baseline: integrated P-006 (`ffd0c6f`). See the
[portable verification record](../../verification/P-007-tor-coverage.md) for
environment, reproduction, measured matrix and limits.

- Real-native 0.4.8.12 and 0.4.9.13 each passed network-enabled readiness,
  nondefault SOCKS selection, Tor-recognized requests, controlled DisableNetwork
  recovery and viewer recreation/reopen. The candidate retains 0.4.9.13 for review.
- Browser investigation reproduced direct native WebSocket/worker TCP attempts and
  WebRTC STUN despite Tor selection and controller failure. Ordinary tested
  intercepted traffic used the selected proxy, including synthetic POST body.
- Test-only browser SOCKS routing moved the observed native TCP attempts to the
  proxy, but STUN remained direct. Native resource blocking also left WS/STUN gaps.
  These experiments did not change production viewer policy.
- User choice: retain optional JavaScript in Tor mode, with an explicit warning
  popup recommending off and a visible reduced-protection notice after opting in.
  Tor-specific warnings apply only when Tor is selected; ordinary browsing keeps
  its controls. This is recorded for P-009 implementation, not a claim that warning
  text closes native bypasses. Native routing enforcement remains follow-up work.

Regular regression passed: 23 device tests, 21 JVM tests, debug assembly and lint
(no errors), with the bounded NVIDIA host-renderer configuration documented in the
verification record. Shellcheck and nine runner tests passed. Independent review approved the candidate. No broader privacy guarantee or completed mitigation is claimed.


## Independent review

APPROVE, no blocking findings or missing required checks. Reviewer
`/root/p007_reviewer`, `gpt-6-astra`, high effort, fresh context; base `ffd0c6f`,
final candidate SHA256
`121ad56e8e0dd248649ab0d7e74f7ad57ebc0f9ecbd613de67771c57625b3b82`.
The reviewer verified all 14 file hashes, native/coverage evidence, regression XML,
temporary renderer diff, resource/cleanup evidence and preserved earlier failures;
independent diff, Bash syntax and ShellCheck checks passed. Browser-wide Tor
protection is not established. P-009 disclosure, native routing enforcement and
P-010 renderer support remain separate follow-ups. Locally integrated; not released.
