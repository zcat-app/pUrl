---
id: P-017
title: Measure redirect handoff compatibility before production adoption
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/navigation-lifecycle.md"]
---

# P-017: Measure redirect handoff compatibility before production adoption

## Problem and evidence

P015 established final-document identity and no duplicate fetch for a test-only
retained-response GET handoff, but measured lost DOM referrer. Its single expected-
target sentinel has no general navigation identity and did not test history/cache.
P016 now owns production intercepted work, but does not establish browser provenance.
Before integrating the handoff, measure whether ordinary reload/back/forward and
referrer behavior can be preserved and whether cancelled retained work is rejected.

## Approach and boundaries

Extend the opt-in isolated WebView experiment with controlled TLS receipts and
synthetic direct/SOCKS paths. Compare a test-only carrier Referer header against
the existing carrier; include privacy-policy controls. Record actual history,
callback, cache and network outcomes rather than asserting that navigation is correct
merely because it renders. Exercise a retained response held across cancellation
and replacement, without promoting URL equality to a document identity guarantee.

This is evidence gathering, not a production origin repair or an accepted change
to privacy/capabilities. Keep production code, dependencies and ordinary suites
unchanged. Real Tor controller/consent, service-worker/Safe Browsing interaction,
provider breadth, full marker expiry/replay protection and final non-GET/embedded
redirect policy remain separate gates unless explicitly measured here.

## Acceptance

- [x] Compare carrier referrer behavior with measured DOM and wire values, including
      a policy that suppresses referrer; explain whether the control is safe to adopt.
- [x] Record final-page reload/back/forward and LOAD_DEFAULT cache outcomes with
      actual history, interception and server receipts, including failed semantics.
- [x] Exercise held-carrier cancellation/replacement and report exact retained-body
      disposal, no unintended refetch and the remaining correlation limits.
- [x] Preserve original four prototype checks and synthetic routing/cookie/no-wire-
      marker assertions; distinguish direct/SOCKS from real Tor readiness.
- [x] Recommend the next bounded step from evidence, with independent Astra/high
      review; do not ship a handoff from incomplete compatibility evidence.

## Verification

Planned: guarded opt-in debug/test assembly, JVM/lint and the complete
RedirectHandoffProbeTest class using the P015 init script and ignored runner copy.
Keep 8 GiB launch floor, 6 GiB scope and one owned emulator. Preserve raw synthetic
observations, failed runs and executable source snapshots. The regular suite was
verified at the P016 base and is not required again for isolated test-only changes.
Fresh independent Astra/high review follows emulator cleanup. Record results in
[the verification record](../../verification/P-017-handoff-compatibility.md).

## Review and completion

Guarded opt-in run xg034VdX passed 7/7 device methods, debug/test assembly and lint
(0 errors / 265 warnings); unchanged JVM 83 passing results were UP-TO-DATE. Actual 24
observation records expose redirect referrer-policy loss, blocked reload/back and
stale carrier destruction of replacement work. Source/receipt controls and limits
are recorded in the verification record. Production source is unchanged; the
regular suite was not repeated. Emulator stopped with 0 OOM events and unchanged
resource guards. Independent fresh-context `/root/p017_reviewer`, `gpt-6-astra`, high reasoning
effort, returned **APPROVE** for the five-file packet SHA256
`ab0ca33cbc1d53585bc85951ba47ca90684c4fce6ec40f18f92acf0dae677d40`
against `fb4187944650ae81d08cc2b40ff4408de374d7b7`. All file/source hashes,
24 observations against raw logs, actual XML, runner isolation and resource evidence
were independently checked. No blocking findings or missing required checks.

Optional follow-up: test Back from an untouched successful final document separately
from the recorded reload-then-Back sequence. This does not invalidate the measured
sequence. No executable changes followed validation or review.

Approved investigation integrated locally with this completion record; no push or
release. Production handoff remains experimental; next recommended bounded fix is
redirect referrer-policy enforcement before further handoff-registry work.
