---
id: P-020
title: Measure Gecko cookie and controller-loss gates
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/viewer-lab.md"]
---

# P-020: Gecko cookie and controller-loss feasibility

The user selected a Gecko trial after P-019 showed that CDP Fetch filtering alone
cannot enforce the current cookie contract. This is an opt-in lab investigation,
not a production engine selection or policy change.

## Acceptance

- Compare native cookie behavior against opt-in request Cookie removal on changed
  origin and response Set-Cookie removal for changed-origin/resource responses.
  Check actual fixture receipts and the native cookie jar while paused and after
  continuation, including same-origin issuance, expiry, cross-host/port, return
  redirect, resource delivery/DROP, and native referrer policy.
- Preserve STEP/DROP/RUN and body observation. Native cookie RPC must operate while
  a response is held and remain confined to the separate synthetic lab application.
- Measure orderly stop (cancel extension holds, close session, uninstall), native
  messaging loss with extension retained, and actual extension uninstall followed
  by delayed session cleanup. Record which control boundary each result establishes.
- Confirm real uninstall completion. A loopback negative control may demonstrate
  released traffic independently of the removed proxy; label its proxy bypass.
- Preserve the existing 16 lab probes and ordinary default comparison behavior.
- Explicitly leave same-origin destination-only credential authority, full cookie
  provenance, TLS/SameSite/partition context, real Tor, workers/WebRTC/DNS/UDP,
  archive migration and process death outside this bounded evidence.

The filter is a hook-timing experiment, not full B-6 enforcement. Positive results
support a later design; negative observations remain valid investigation outcomes.
An extension Promise-resolution acknowledgement is not an engine cancellation ACK.

## Validation

Required: debug/release lab assembly, lint, prior 16 and six new non-debuggable
release checks, synthetic wire/jar observations, unchanged resource guards,
links/syntax/diff checks and independent fresh-context Astra/high review after
emulator cleanup. No production source, data, distribution signing or release.
See [verification](../../verification/P-020-gecko-gates.md).

## Outcome and review

Debug/release assembly, lint and all 22 release checks passed after correcting
page-origin test triggers. Gecko passed bounded cookie-hook gates; actual extension
loss remains a negative result. Full B-6, native Tor and architecture choice remain
outside this investigation.

Fresh-context `/root/p020_reviewer` (`gpt-6-astra`, high reasoning effort, no inherited
conversation) returned **APPROVE**, no blocking findings or missing required checks.
Reviewed base `f7074325259f92a8375f7814b19cf4501baa0e69` and complete 14-file patch
SHA256 `2787fa3b82c66561ac3e82c97c1cb5e6d634007bdf0018e60bfacc52e3465421`.
The reviewer checked all patch targets against working files, source/lifecycle,
build/device/lint evidence, raw wire/jar observations, resource guards, shell/JS
syntax, whitespace, links, and empty ADB inventory. Local evidence packet:
`.scratch/P-020-review/`. No heavy review build or emulator run.
Only completion/review documentation changed after approval; executable source
matches the tested/reviewed snapshot. Integrated locally; no push or distribution.
Unverified product gates remain explicit in verification and are not declared fixed.
