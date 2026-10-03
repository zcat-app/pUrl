---
id: P-019
title: Measure CDP shutdown and cookie policy feasibility
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/viewer-lab.md"]
---

# P-019: CDP shutdown and cookie policy gates

The user selected the next CDP feasibility slice after P-018. The original adapter
is WebView/OkHttp; it is deprioritized, not proven unfixable. CDP and Gecko are the
leading alternatives. This ticket does not choose a production engine or relax B-6.

## Acceptance

- Add opt-in CDP protective shutdown: deny held requests with acknowledgements,
  stop/destroy the viewer before detaching, and disallow replay after stop.
- Distinguish orderly shutdown from unexpected transport loss. Measure held POST
  receipts after confirmed transport closure and delayed UI reaction (250 ms); a
  negative result is an investigation finding, not a fail-closed guarantee.
- Compare native control, request-header filtering with Referer copied, and filtering
  with Referer omitted. Measure wire Cookie/Referer and native cookie storage before
  response decisions and after attempted Set-Cookie removal or response DROP.
- Use synthetic same-origin, cross-host, cross-port and resource responses. Preserve
  P-018 default behavior and its existing controlled comparisons.
- State whether the measured hooks can enforce B-6; explicitly retain missing
  provenance, TLS, SameSite/partition, provider and full Tor limitations.

The candidate filter is deliberately incomplete: same-origin native cookies retain
unimplemented initial-occurrence/destination-only authority. It probes hook timing,
not a replacement cookie jar or permission to change product policy. Store/send
failures may falsify this approach without being fixed by a new privacy policy.

## Validation

Required: debug/release assembly, lab lint, existing ten P-018 checks plus new release
feasibility checks, receipt/storage observations, unchanged resource guards, and
fresh-context Astra/high review after emulator cleanup. HTTP synthetic SOCKS only;
no accounts, production code or application data. See
[verification](../../verification/P-019-cdp-gates.md).

## Outcome and review

Six new release checks and the ten original lab comparisons passed, including
explicit negative control-loss and cookie-storage observations. CDP header filtering
alone fails the measured policy gates; see verification for exact scope and limits.
Debug/release assembly and lint passed. Production sources/spec unchanged.
Fresh-context `/root/p019_reviewer` (`gpt-6-astra`, high reasoning effort, no inherited
conversation) returned **APPROVE**, with no blocking findings or missing required
checks. Reviewed base `241ad7bbe1d18adc82cd158759c56468b8728b12`, full 13-file patch
including five new files, SHA256
`7614e1efb1257f7e5b0bd425be57d38fc264e6f9e44810ee5a5970c0cd8c4a9a`.
The reviewer checked patch consistency, source, build/device XML and logs, resource
limits, shell syntax and whitespace; `adb devices` was empty. Local evidence packet
is `.scratch/P-019-review/`. Only completion/review documentation changed afterward;
executable sources match the tested/reviewed snapshot. Integrated locally; no push,
distribution or production architecture selected.

Optional reviewer follow-up: if this investigation becomes lasting regression
coverage, assert the currently logged Cookie/Referer wire outcomes in every mode
and explicitly await response-DROP acknowledgement before checking non-delivery.
The reviewed receipts support this snapshot; those logged observations do not yet
make every future change fail automatically.
