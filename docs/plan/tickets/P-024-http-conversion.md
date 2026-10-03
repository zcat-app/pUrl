---
id: P-024
title: Preserve HTTP methods and response metadata at the viewer boundary
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/browsing.md"]
---

# P-024: Preserve HTTP methods and response metadata

## Problem and evidence

The topic 05 closure audit at P-023 found four remaining conversion defects in
WebActivity. Creating a body for HEAD throws before OkHttp assigns the method;
the swallowed exception leaves its default GET. The numeric whitelist rejects
extension statuses and includes 3xx, which WebResourceResponse rejects. Every
adapter failure reports 200. Charset parsing assumes unquoted lowercase names,
can throw on an empty value, and invents UTF-8/text-html for missing metadata.
Finally, every repeated response field is joined with semicolons, changing its
meaning. These source paths are directly reachable through intercepted requests.

## Approach and boundaries

Keep the existing viewer and transport. Small pure helpers construct requests and
convert response metadata. GET and HEAD have no body; other captured bodies keep
the existing encoding. Construction failure cannot send a default GET. Match
Android's supported status ranges; conversion/transport/drop failures become a
localized UTF-8 text response with status 502 and Cache-Control: no-store.

Parse MIME and charset with the pinned media-type parser. Preserve a valid MIME
essence if its parameters are malformed; leave absent/unknown metadata unset.
Let OkHttp negotiate and decode its supported gzip format (identity for ranged
requests); reject residual/unsupported coding rather than hand encoded bytes to
WebView's raw stream reader. Strip already-consumed chunked framing metadata.
Supply MIME/charset once through the platform constructor, avoiding duplicate
Content-Type fields. Known list-valued response headers combine
with commas. Cookie fields are excluded from the renderer map: the existing
per-line, top-level, initial-origin cookie handler remains the storage authority.
Per [HTTP field combination rules](https://www.rfc-editor.org/rfc/rfc9110.html#section-5.3)
and [CSP policy-list syntax](https://w3c.github.io/webappsec-csp/#csp-header),
repeated singleton/unknown fields may collapse identical values but conflicting
values fail conversion rather than silently change meaning. This Map boundary
cannot represent arbitrary repeated extension fields losslessly.

Preserve request ownership, selected routing/readiness checks, cookie/referrer
policy, inspection checkpoints, JavaScript controls and MHT. This does not fix
redirect document identity, general inspector capture fidelity, native traffic
containment, or request-debugger concurrency.

## Acceptance

- HEAD reaches the controlled server once as HEAD, never GET, on both selected
  fixture transports; GET, captured POST/PUT and empty POST still work.
- Invalid construction fails without a substitute method; supported extension
  response codes survive, while terminal 3xx/transport failures produce non-2xx.
- Actual WebView handles quoted/case-varied charset, malformed charset parameters,
  binary and absent metadata without invented HTML/UTF-8 or changed bytes.
- Repeated list/security headers retain their semantics; response cookie handling
  remains individually scoped by B-6. Conflicting non-combinable fields fail clearly.
- Existing routing, cookie/referrer, form, JavaScript, ownership and log-privacy
  regressions pass, with no new direct fallback or replay.

## Verification

Planned: helper JVM regressions, actual WebActivity controlled wire/provider cases,
full guarded debug suite, assembly and lint; fresh-context Astra/high review after
emulator cleanup. Synthetic SOCKS is not native Tor isolation. No release-specific
path changes; no new broad browser-compatibility claim.

## First runtime findings

Initial guarded run passed assembly, 115 JVM tests, lint and 82/84 device methods.
Two new checks exposed duplicate Content-Type (constructor plus header map) and
an incorrect test expectation that the synthetic error exposed charset in its
header. Correct duplicate delivery and check the actual MIME/body behavior.
The response audit also identified content-coding negotiation as necessary for
WebView's raw stream boundary; add real-wire gzip/identity/chunked controls and
unsupported-coding rejection before final review. Earlier run evidence retained.

## Review and completion

Fresh-context `/root/p024_reviewer`, `gpt-6-astra`, high effort: **REWORK**, one P2.
The decoding check rejected valid bodyless 204 responses carrying representation
coding metadata. Reviewed patch SHA256
`01d88e98e1cfa1d68492570b4f40b1e4d945fcd35ccec02b42d7a36714ef3962`.
Correction preserves 204 metadata like HEAD; helper and actual PUT→204 gzip/br
regressions added, with legal wire framing. Focused guarded revalidation passed; independent re-review approved; locally integrated.

## Validation before independent review

2026-10-04 guarded full run passed: 124 JVM tests and 86 device methods, zero
failures/errors/skips; debug/test assembly and lint (zero errors, 265 existing
warnings). API36 x86_64, WebView133, JDK25, Gradle9.8/AGP9.4.1. Both selected
fixture transports preserve exact methods/bodies. Unsupported coding and unavailable
proxy responses fail without a retry/direct receipt. Cookie/referrer/ownership
and JavaScript regressions passed. No release-specific path changed.

The second run passed85/86; its remaining assertion assumed an unknown decoded
stream length would have no Content-Length header. This provider synthesizes0
from InputStream.available(), while delivering the complete decoded bytes. Final
checks distinguish that provider placeholder from the removed compressed wire
length; no whole-response buffering was added to invent a length. A HEAD response
keeps its representation Content-Encoding metadata because it has no body to decode;
new JVM and actual-wire HEAD-gzip checks pass. MIME parameters other than the
parsed MIME/charset are not independently represented by the platform constructor.

The launch guard saw9729MiB; peak scope4771000320bytes, no high/max/OOM events,
minimum host6302MiB. Guards unchanged, owned emulator stopped before review.
Local final evidence: `.scratch/local-test-2lcbnhKk/`, copied to
`.scratch/P-024-review/`; earlier failures retained in separate ignored folders.

## Review correction validation

2026-10-04, guarded run `sBD63mq3`: 125 JVM tests, assembly and lint passed;
all three `WebResponseEncodingTest` device methods passed on both fixture
transports, including actual PUT→204 with gzip and br representation metadata,
empty response and exactly one PUT. Content-bearing br/double-gzip/range-gzip
failures still pass. The ignored runner copy changes only its smoke class selector.
Although the selector listed three classes, the provider runner executed only
the first; the XML proves three encoding methods, not ten. The other conversion
classes remain covered by the previous successful full86-method run; their code
and assertions did not change for this narrow204 correction. No full-suite repeat
was needed for the isolated bodyless-response branch.

Launch9779MiB; peak5321318400bytes, high/max/OOM0, minimumhost6445MiB. Emulator
stopped before re-review. Revision-two evidence: `.scratch/P-024-review-r2/`;
initial reviewed packet retained at `.scratch/P-024-review/`.

Re-review: `/root/p024_reviewer`, fresh-context `gpt-6-astra`, high effort,
**APPROVE**, no remaining blockers or missing required checks. Reviewed patch
`853a87afc7c84cc926d2700c00cb5b61dc047192d63b9ef6cd01ccd02001cc5e`;
verified source `e42f902afa1df183a2ac86f882d6027030c9118b083bd26e39e97e05f2101592`.
The prior P2 is resolved.
