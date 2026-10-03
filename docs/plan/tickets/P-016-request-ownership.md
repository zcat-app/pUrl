---
id: P-016
title: Own and cancel viewer requests and response streams
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/navigation-lifecycle.md"]
---

# P-016: Own and cancel viewer requests and response streams

## Problem and evidence

WebActivity keeps Calls in local variables. Stopping WebView on destroy or Tor
failure does not explicitly cancel them. Responses rejected by status validation,
conversion exceptions or debugger DROP lack cleanup. Request callbacks can update
inspection panels after app navigation/reload. P015 also demonstrated that closing
an unread response on the UI thread can perform network I/O and crash.

## Approach and boundaries

Add a small activity-workload scope with opaque request handles, cancellation and
single response/stream ownership. Register before execution, adopt acquired responses,
transfer streams once and close on every failure, EOF or renderer close. Two fixed
workers handle cancellation and unread bodies separately, off the UI thread.

App-directed navigation/reload, pause, destruction and observed Tor invalidation
invalidate existing handles. Resume permits new work without replaying cancelled
requests. Recheck Tor's client/generation before execution and response delivery.
Queued request-specific inspection/status/counter updates check their captured
handle when they execute. Wake obsolete debugger waiters without changing timeout
or request-selection policy. Keep cookie policy, notices, response conversion,
request-body support and archive entry handling.

This scope identifies work already admitted by the adapter, not the browser document
that caused a callback. Late browser callbacks arriving after replacement remain
unattributed. Do not infer identity from URL or claim page-start/finish provenance.
Redirect handoff, final-origin correction, full debugger redesign, native WebView
routing gaps and new browsing restrictions are outside this ticket.

## Acceptance

- [x] Replacing or suspending a workload cancels registered calls; cancellation
      wins late registration/response arrival races without automatic replay.
- [x] Every acquired response closes exactly once on failure or after stream
      consumption; successful streams remain readable until EOF/close/cancellation.
- [x] Cleanup does not perform unread-body I/O on the UI thread or hold scope locks
      while invoking external cleanup; a fixed worker drains owned resources.
- [x] Obsolete request-specific UI callbacks are suppressed and debugger waiters
      cannot continue sending after workload invalidation.
- [x] Real viewer lifecycle/reload/conversion tests and existing privacy/settings/
      cookie regression checks pass, with independent review and documented limits.

## Verification

Planned: meaningful JVM ownership/race tests, real viewer device checks, debug/test
assembly, JVM suite, lint and regular debug device suite through the guarded runner.
Keep one heavy run, 8 GiB launch guard and 6 GiB scope; emulator off for fresh
independent Astra/high review. No release or real account verification.

## Review and completion

Guarded full run k4KAQ9Oe passed debug/test assembly and the regular device suite:
71 methods, zero failures/errors/skips, including all six new viewer lifecycle
methods. All 83 JVM methods passed (fourteen new ownership methods); the final
rerun retained UP-TO-DATE JVM results from the preceding identical source run.
Lint passed with zero errors and 265 warnings. Diff whitespace and local links
were checked. The runner retained the 8 GiB launch floor and 6 GiB scope, reported
zero OOM events, and stopped its emulator before review.

Earlier full run Yhl6j7zY passed the six new device methods but failed two existing
checks. The Tor debugger test expected an obsolete status update: it now asserts
ownership invalidation and suppression while retaining exact no-POST/no-direct-
request receipts. A consent-dialog check timed out selecting the default application
root after recreation; it now targets the dialog root, retaining warning, scripts-off
and no-replay assertions. Both pass in the full rerun. Failed-run evidence is retained.

Validation uses synthetic fixtures and actual viewer/OkHttp ownership paths. It does
not establish browser-wide Tor isolation or fix redirect document identity. Native
Tor probes, opt-in redirect handoff, release instrumentation and real accounts were
not exercised for this slice.

Independent fresh-context `/root/p016_reviewer`, `gpt-6-astra`, high reasoning
effort, returned **APPROVE** for the complete fourteen-file packet SHA256
`f17660a11ad9eba9c79885edd7c8edc176f5b435a6e83f1b551c87709810c603`
against `9bdaf3d5196f9ca2866719514743eb54e61ddb6a`. The reviewer verified all
candidate file hashes, validated executable-source identity, actual XML totals,
lint and resource evidence, and both existing test corrections. No blocking
findings or required checks remain for this slice. No executable changes followed
validation or review.

Approved implementation integrated locally with this completion record; no push or
release. Browser document provenance and redirect-origin repair remain open.
