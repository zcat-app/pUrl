---
id: P-007
title: Measure Tor traffic coverage and network-enabled native readiness
status: pending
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

- [ ] Reproducible native baseline and old/new comparison record configuration,
      Android/WebView/native versions, endpoint, state transitions and limitations.
- [ ] Traffic matrix includes Tor on/off, unavailable/recovered Tor and relevant
      JavaScript settings, with positive controls proving observation works.
- [ ] Any direct path governed by Tor gets a bounded fix or a concrete product
      decision with a plain-English recommendation and functionality tradeoff.
- [ ] Native upgrade is adopted only with supported readiness/recovery evidence;
      otherwise retain the dependency and record a concrete unresolved finding.
- [ ] No expanded privacy guarantee is claimed from mocked clients or assembly.

Do not silently disable accepted JavaScript/body-inspection controls, redesign
native restart, replace the viewer, or alter archive policy to make the matrix
pass. Bring any necessary product choice to the user with observed evidence.
HTTP adapter repair remains its own topic; coordinate reproductions with it.

## Verification and review

One resource-bounded emulator/build session at a time. Preserve the launch memory
floor, owned-process cleanup and existing privacy/JavaScript regressions. Required
checks depend on the selected fixes; an investigation result must still receive
independent fresh-context Astra/high review before completion.

Status: prepared; P-006 must be integrated before starting implementation.
