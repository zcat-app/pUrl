---
id: P-023
title: Preserve named form fields without adding unnamed controls
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-3-viewer-controls"]
design_refs: ["../../design/viewer-lab.md"]
---

# P-023: Adopt the P-021 form repair in production

## Problem and evidence

P-018 observed the original adapter changing `value=fixture-post` into
`value=fixture-post&=` by serializing an unnamed button. P-021's isolated candidate
repaired this defect and passed actual form/STEP/DROP cases. The user selected its
production adoption, followed by a fresh-session handoff to topic 02 Tor containment.
P-021 remains a completed investigation; this is its separate production follow-up.

## Approach and boundaries

Install the same small wrapper through inspector 1.1.4's extra-script option at the
existing single WebView client construction. Exclude unnamed controls from the input
snapshot before serialization; preserve named empty fields, order and duplicates,
the original invocation and page DOM. Keep the separator required at the upstream
script concatenation boundary. No body-string editing, dependency fork or new serializer.

The hook uses an undocumented recorder name/input shape; recheck pinned dependency
internals and actual form-byte tests before upgrading. Do not claim general form
fidelity: disabled/submitter controls, file/multipart uploads, name encoding,
concurrent same-URL matching and JavaScript-off body forwarding remain separate.
Selected client, cookies/referrer policy, debugger/lifecycle and JS consent/settings
are unchanged. Preserve the lab baseline and comparison evidence.

## Acceptance

- Actual production WebActivity requestSubmit and programmatic submit omit unnamed
  fields while keeping named empty fields and duplicate occurrence order.
- Server receipts show the expected POST bytes, one submission and the selected
  direct/synthetic SOCKS transport; the response renders and source DOM is intact.
- Existing JS-off, enabled-script XHR, Tor consent, lifecycle, cookie/referrer and
  request-ownership regressions pass; registration remains once per WebView.
- A current handoff assigns the fresh orchestrator to topic 02 with explicit scope,
  accepted choices, prior evidence, resource/review rules and a concrete first step.

## Verification

Guarded full debug suite including new real-viewer TLS form checks, JVM regressions,
debug/test assembly and lint. No production Tor routing change; synthetic SOCKS is
not native readiness or browser-wide isolation. Exact P-021 wrapper parity, local
doc links/whitespace and fresh-context Astra/high review after emulator cleanup.
Release-specific behavior and general debugger semantics are not changed here.


## Runtime results

Guarded run on 2026-10-03 passed debug/test assembly, 100 JVM tests, lint (0 errors,
265 existing warnings), and all 79 device methods (77 prior plus two form methods,
each direct and synthetic SOCKS). Exact named-empty/duplicate bodies, unchanged
DOM and submission event semantics, one POST and rendered response passed.
API36 emulator; unchanged resource guards; owned emulator stopped before review.
The production wrapper matches P-021 exactly apart from its package/class name.
Independent fresh-context review approved. Topic 05's broader gaps are not closed
by this ticket; WebRTC containment belongs to topic 02 in the handoff.


## Review and completion

Fresh-context `/root/p023_reviewer`, `gpt-6-astra`, high effort: **APPROVE**, no
blocking findings or missing required checks. Reviewed base
`5423905eec39cce5d1f3c23a2a516589342668d3`, full patch SHA256
`38744111ff1a025e174d4f5999a4b5b98f047691b88c57ecf8f575447477efb5`.
Reviewer verified exact dependency injection, P-021 wrapper parity, unchanged
settings/transport/ownership, all XML/build/lint evidence, source hash, links and
emulator cleanup. Local evidence: `.scratch/P-023-review/`. No heavy review run.
Only completion records changed after approval; tested/reviewed application source
is unchanged. Integrated locally; no push or release. Broader form fidelity and
older-provider compatibility remain outside this repair.
