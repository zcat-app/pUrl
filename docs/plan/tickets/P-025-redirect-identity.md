---
id: P-025
title: Deliver supported page redirects under their destination identity
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback", "../../SPEC.md#b-7-redirect-referrer-privacy"]
design_refs: ["../../design/navigation-lifecycle.md"]
---

# P-025: Deliver supported redirects under their destination identity

## Problem and evidence

P-014/P-015 measured final bytes rendered under the initial URL, with relative
resources requested from the wrong destination. P-015 proved a retained final-GET
response can establish the destination identity without another network fetch.
P-017 found the prototype's single sentinel blocked reload and let stale claims
consume replacement work. These are recorded results, not a production fix.

The user selected the bounded production repair on 2026-10-04: support ordinary
page redirects, including forms ending in GET, and clearly reject unsupported
cases rather than render under a wrong origin or resend a request. This may
interrupt redirected POST, frame or script-based sign-in flows. Retain the existing
viewer, inspection, MHT, JS choices, and routing policy.

## Approach and boundaries

Retain the already-fetched final response under its P-016 ownership handle. Issue
a one-use unpredictable header token for an internal navigation to the final URL.
Only an exact main-frame GET claim may receive those bytes; it creates no network
call and does not reapply response-cookie storage. Strip internal tokens before
any authorized network request. Validate current lifecycle and Tor generation at
retention, delivery and stream reads through existing ownership checks.

Keep lifetime target reservations so missing/old tokens never fall through to a
fresh fetch. Explicit app Load/Reload can authorize one fresh GET with a separate
token. Arbitrary page-driven re-visits to reserved targets may fail and show an
error; they cannot mint network authority. Bound tickets and target reservations,
fail at capacity, and expire/cancel retained responses without consuming newer work.
No browser-history feature or global navigation-provenance guarantee is introduced.

Reject changed-URL embedded/script responses and main-frame final non-GETs with
localized 502 feedback. Requests already sent before their final response was
classified are not undone; rejection never automatically resends them. DOM referrer
can remain empty on app-driven carrier navigation; existing B-7 wire policy remains
in force. Native service-worker/WebSocket/WebRTC containment remains topic 02.

## Acceptance

- Same- and cross-origin top-level redirects ending in GET render with destination
  URL/origin/base URI; relative resources use that destination.
- Real form POST→303→GET preserves exact body and performs each wire request once.
  Final 404/security metadata and selected direct/SOCKS transport remain intact.
- One-use claims, wrong/missing/expired/stale tokens and same-target replacements
  cannot consume another response or cause a network fallback. Lifecycle/transport
  invalidation closes retained work. Tokens do not appear in fixture wire requests.
- Explicit app Reload sends one fresh GET to the displayed final address; it does
  not repeat the original form. JavaScript-off redirects still display content.
- Unsupported redirects fail clearly without top-level frame promotion or delivery
  of destination content under an initiating origin. Nonredirect frames still work.
- Existing viewer, cookies/referrer, ownership, settings and logging checks pass.

## Verification

Planned: pure registry regressions, controlled real-viewer wire/provider checks,
full guarded debug suite, assembly/lint and fresh-context Astra/high review.
Current-provider evidence is not all-provider or native Tor isolation verification.

## Review and completion

Implementation, required validation and independent review complete; locally integrated.

## Validation

2026-10-04: 137 JVM tests passed, debug/test assembly and lint passed (zero errors,
265 warnings). The full guarded suite ran 92 methods: 87 passed; four new identity
checks compared JSON escaping instead of decoded strings, and one older referrer
check expected success for a now-rejected script redirect. Corrected assertions
preserve exact destination identity and wire method/body/referrer checks.

Further provider checks identified automatic GET /favicon.ico requests from empty
handoff/error documents, not repeated page/form requests. Synthetic diagnostic
receipts proved all extra requests and the canceled-icon body write failure were
that exact path. The fixture now returns a bodyless 204 for the default icon.
Tests validate every icon's method, empty body, selected transport and absence of
internal markers separately; every other path remains in exact endpoint counts.
No unknown request or fixture failure is ignored.

Final guarded affected-package run passed all 30 device methods, zero failures,
errors or skips, including all four production redirect identity methods over
both transports. The unchanged Activity lifecycle test and remaining full-suite
regressions passed in the original 92-method run. Actual POST302/303→GET and
POST307/308 rejection, JS-off display, destination origin/base, relative assets,
CSP, gzip/404, no-refetch stale/missing claims and explicit reload all pass.
No production correction was needed after the initial candidate; subsequent edits
were test representation/policy corrections and the demonstrated icon fixture case.

API36 x86_64/WebView133, JDK25 and checked-in Gradle9.8/AGP9.4.1. The ignored runner
copy changes only the smoke selector to the utils package; XML confirms30 methods.
Launch9839MiB; peak5369946112bytes, memory.high159, max/OOM0, minimumhost6455MiB.
The high-watermark throttling stayed within the configured limit. Guards unchanged;
owned emulator stopped before review. Final evidence `.scratch/local-test-CtJOhK2I/`;
earlier failures retained separately. Synthetic SOCKS is not native Tor containment.

## Independent review correction

Fresh-context `/root/p025_reviewer`, `gpt-6-astra`, high effort: **REWORK**, one P1.
Reviewed patch `104a0c11d2f9ba39d1ec1cd68a8e4091e2189ddaa6dd1b13bbd5d9d103f7608f`.
Renderer POSTs bypass shouldOverrideUrlLoading and previously shared a workload;
a delayed older form's handoff could therefore replace a newer form result.

Correction admits non-carrier main-frame requests through an atomic scope replacement,
paired with page notice attribution. The originating page token additionally rejects
obsolete retention, queued UI navigation and final delivery; it is only a rejection
signal, not authenticated browser provenance. Internal retained-response claims keep
their original scope. App navigation reservation and queued load issuance share the
admission lock so a newer admitted page cannot slip between the UI check and loadUrl.
Cancellation and body cleanup remain off the UI thread. New main-frame callbacks
first arriving after replacement remain subject to the documented provenance boundary.
The required supersession tests and revalidation passed; see the re-review below.

## Rework validation

2026-10-04 full guarded run passed: **138 JVM / 94 device methods**, zero failures,
errors or skips; assembly and lint passed (zero errors, 265 warnings). The two-form
wire regression holds the first POST before response headers, completes the second
form, and verifies that cancellation precedes release, with no stale final GET or
replay on either selected fixture transport. The Activity retention regression
admits a new main frame after a synthetic retained response, verifies closure once
off the UI thread, rejects its queued old handoff/claim and preserves a newer
same-target payload. The JVM regression covers atomic admission and old call/body
retirement. These complement the existing destination, form and lifecycle checks.

A preceding attempt failed when the emulator process segfaulted with gfxstream
null-context errors; it had no scope OOM events. That failed run is preserved and
is not counted as passing. An unchanged guarded retry produced the successful full
run above. Launch9754MiB; peak5369716736bytes, high52/max0/OOM0, minimumhost6103MiB.
No limits were weakened. Owned emulator stopped before re-review. Evidence
`.scratch/local-test-KN2YVocG/`, copied to `.scratch/P-025-review-r2/`; failed attempt
`.scratch/P-025-rework-emulator-crash/`. Independent re-review approved.

Re-review: `/root/p025_reviewer`, fresh-context `gpt-6-astra`, high effort,
**APPROVE**, prior P1 resolved; no remaining blockers or missing required checks.
Reviewed patch `a51fcb32b06d77e75cc68fa7748520f2e1421b3f1d648f59c4c5688c4993ee98`;
verified source `ec920ae352fc20658d244d7c8fe036ca19a22a32a2eb33a23ed2c9538eeb930b`.
