---
id: P-018
title: Compare three embedded viewer inspection mechanisms
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/viewer-lab.md"]
---

# P-018: Three embedded viewer prototypes

The user selected a small comparison of three Activities before choosing a viewer
redesign. Preserving in-app step-by-step inspection is a priority; the existing
implementation is not mandatory. External browsers are excluded.

## Acceptance

- An opt-in, separately packaged lab provides WebView/OkHttp, WebView/CDP and
  GeckoView/extension Activities with common STEP, DROP, RUN and navigation controls.
- Use identical synthetic local pages and actual browser form submission. Compare
  request pause before transmission, response pause before delivery, request DROP,
  concurrent RUN, redirects, and inspector loss. Record unsupported behavior and
  actual failures without converting them into claims of equivalence.
- Test a non-debuggable locally signed lab build, including app-local CDP access.
  Capture each UI and proxy receipt observations with available/unavailable SOCKS.
- Record complexity, measured UX affordances, package cost, and migration gaps.
  No engine selection or production behavior change follows automatically.
- Ordinary builds exclude the module and Mozilla repository. The lab has no app
  dependency or access to production preferences, address book or signing material.

## Boundaries

The lab uses HTTP loopback fixtures and a synthetic SOCKS relay, not a real Tor
circuit. It does not establish TLS, DNS/UDP containment, cookies/authentication,
archives, background-worker or arbitrary-site compatibility. Native engines use
native cookie policy; production B-6 is not silently redefined. The adapter is a
small mechanism reference with per-request controls, not an exact production copy.
Its intentional cancellation on inspector loss differs from the existing global
30-second debugger wait. English-only diagnostic UI and no production locale
preferences are deliberate for this separate test application.

## Validation and review

Required: optional-module debug assembly, non-debuggable release instrumentation,
lint, controlled fixture observations, resource-aware runner, production module
exclusion check, diff/link checks, and fresh-context Astra/high review. Device work
is sequential with the existing 8 GiB floor and cgroup limits. No distribution signing,
push or distribution is authorized. Results: [verification](../../verification/P-018-viewer-lab.md).


Final device snapshot: debug/release assembly and lint passed (0 errors,12 warnings),
10 controlled instrumentation checks passed with no skips. Negative mechanism
findings remain explicit in the verification table.19 screenshots exported; common
checkpoint screens visually inspected. No OOM or cap-max events; emulator stopped.
Fresh-context `/root/p018_reviewer` (`gpt-6-astra`, high effort, no inherited history)
returned **APPROVE**, with no blocking findings or missing required checks, for the
31-file staged packet SHA256
`392134b9bc2862a83a8703f48a2435e5d26a9dee6bfe1d0b22fe2056fade0827`
against `e2d9dca90029f3aaee1c5b5383ecec13868d38e1`. The reviewer checked the full diff,
recorded executable hashes, XML, logs, resource evidence and three screenshot UIs.
Only completion/review documentation changed after review; executable source stayed
identical to the verified snapshot. Integrated locally; no push or distribution.

Optional reviewer follow-up: if retained as a regression suite, assert expected
redirect/detach outcomes and expose Gecko uninstall completion explicitly. Current
observational probes/logs support this investigation snapshot, not automatic failure
on every future change in those outcomes. No engine selected for production.
Ordinary `./gradlew projects` passed with only `:app`; optional-module isolation,
local links, shell/JavaScript syntax and whitespace checks passed.
