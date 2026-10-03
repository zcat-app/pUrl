---
id: P-014
title: Preserve site-issued cookies for same-origin page redirects
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: []
---

# P-014: Preserve site-issued cookies for same-origin page redirects

## Problem and evidence

After P013, the live HTTPBingo cookie-setting page loads but its synthetic cookie
is absent from CookieManager even after five seconds with cookie acceptance on.
The viewer supplies intercepted response headers but has no explicit Set-Cookie
storage. Ordinary browser session establishment is therefore not verified.
Separately, the accepted P012 removal-only rule prevents even a cookie newly issued
by the original site from accompanying its own immediate redirect.

User accepted allowing newly issued same-origin cookies and requested a notice.
The original HTTPBingo run is recorded in the P013 ticket; local controlled
fixtures must establish storage and actual outgoing headers before completion.

## Approach and boundaries

For top-level page requests, process individual Set-Cookie lines only from responses
whose scheme/host/effective port match that request's initial origin. Respect
CookieManager acceptance and actual response URL scope. Skip ambiguous duplicate
attributes and Partitioned cookies rather than guessing their context. Await bounded completion
before following redirects; keep network waits off the main thread. Do not add
storage for embedded resources/XHR in this bounded change, or accept cookies from
cross-origin responses. Preserve destination-only credential exclusion.

Within that call, same-origin follow-ups may carry exact original eligible cookies
plus cookies accepted from that original site's responses during this call. New
cookie authority must be tied to accepted Set-Cookie metadata and destination scope,
not a wholesale refresh of CookieManager. Deletion/replacement/path/domain/expiry
must be respected. Because original Cookie headers omit scope, accepting a
same-name cookie whose scope covers the initial URL conservatively retires those
original name occurrences; this may withhold another same-name cookie whose scope
cannot be established. Top-level follow-ups preserve the browser store ordering
after authority filtering. Every cross-origin hop still strips all cookies. Errors/timeouts
must fail without direct fallback or replay. A whole response's cookie batch has
one three-second deadline and one process-wide submitted-write slot. A busy writer
fails closed. Unstarted queued writes are cancelled on timeout. An already-submitted
native write cannot be undone and may finish after failure; its slot stays occupied
until callback, and the failed call gains no authority and is not retried. This is
not transactional rollback of previously accepted cookies.

Show a brief localized notice once per page when a newly issued cookie is actually
sent on a same-origin follow-up: “Cookies set by this site were used during a
redirect.” No cookie or URL values. Retain the existing blocked-cookie notice;
blocking takes priority if both happen on the same page. Preserve navigation and
lifecycle suppression, accessibility timeout and ordinary/Tor applicability.

Incoming cookies from subresources/XHR, cross-origin login flows, full SameSite/
partition/credentials handling, redirect document-origin correctness and native
WebView bypasses remain separate work. This is not a general browser safety claim.

## Acceptance

- [x] A top-level response's eligible cookies are stored individually, including
      multiple headers; later fresh visits send them. Cookie acceptance off prevents storage.
- [x] Original-site newly issued/replaced cookies support same-origin redirects;
      path/domain/Secure/expiry/deletion and the original-cookie protections hold.
- [x] Cross-origin responses do not establish cookies and cross-origin follow-ups
      send no cookies; destination-only stored
      credentials stay excluded, and cookie-store failure does not replay/fallback.
- [x] The localized used-cookie notice appears only after actual use, once per page;
      a blocked-cookie event has priority, and stale/lifecycle callbacks stay suppressed.
- [x] Existing regression suite and the direct HTTPBingo playground passes its four original steps plus a
      server-issued-cookie redirect with the new notice,
      or a remaining independent blocker is explicitly reported without claiming safety.

## Verification

Required: focused JVM policy/state cases, controlled TLS/direct/SOCKS and real viewer
checks, debug/app-test assembly, JVM suite, lint, regular device suite, live public
probe. Emulator resource guards and independent fresh Astra/high review required.
Results on API36 x86_64/WebView133.0.6943.137, JDK25/Gradle9.8/AGP9.4.1:

- Full regular debug suite:65/65 device and69/69 JVM tests, zero failures/errors/skips.
  Debug/app-test assembly passed; lint zero errors,265warnings.
- Seven new device methods cover direct and synthetic SOCKS storage/redirect
  receipts, multiple headers, strict/non-top-level and acceptance-off controls,
  replacement/deletion/scope/expiry, cross-origin storage and sending exclusions,
  unavailable-proxy no-direct-fallback, and a viewer session redirect whose server
  returns401 unless the newly issued cookie arrives. The viewer showed the notice.
- New JVM cases cover exact authority/browser ordering, A→A→B cookie removal,
  malformed metadata, callback rejection/timeout, queued cancellation, one submitted
  slot retained until late completion, batch deadline and UI-thread rejection.
- Public production-viewer probe passed all five sequential steps: store dummy
  cookie, echo it on a fresh visit, retain it through same-origin redirect, show
  blocked-cookie notice on cross-origin redirect to example.com, and accept/use a
  newly issued HttpOnly/Secure cookie through HTTPBingo's own redirect with the new
  notice. One instrumentation method contains these five asserted steps. Both
  final body and issued-cookie notice were visually inspected in the saved screenshot.
- First public run reached cross-origin success but failed an obsolete expected
  body string (Example Domain); the destination's current explanatory text was
  verified independently and the ignored probe assertion updated. No production
  code or cookie assertion changed. Evidence preserved separately.

Full run QDMXoqM7: peak5368643584bytes,high/max/OOM0,minhost6264MiB. Successful
public run b6p5dhUO: peak5369982976bytes,high155/max0/OOM0,minhost6559MiB. All owned
emulators stopped. Standard8GiB launch guard/6GiB scope/NVIDIA GLES with Vulkan
disabled retained. Ignored evidence: `.scratch/p014-full-verified/`,
`.scratch/p014-playground-verified/`; first public probe `.scratch/p014-playground-first/`.
No production release/push.

These checks do not verify a real authentication provider or complete browser
safety. The public run also retains the pre-existing redirect-origin limitation:
WebView's document URL remains the original URL while OkHttp follows redirects.
Incoming embedded/XHR cookies and native WebView Tor bypasses remain outside scope.

## Review and completion

Independent fresh-context `/root/p014_reviewer`, `gpt-6-astra`, high effort,
returned **APPROVE** for the 18-file packet SHA256
`469187cb7afe3d462a8b7f4e914b12622702b157bfe5a233c758fbb75ff7a9b5`
against `77f4eaa82bede881b17f31988f3df452c5e37f56`. All hashes matched. No blocking
findings or missing required checks. The reviewer verified the exact inspector
main-frame flag and OkHttp non-retryable ProtocolException contracts, all recorded
results, cookie authority boundaries, timeout limits, and notice behavior.
Optional follow-up: transport-level storage-failure request-count coverage beyond
the writer failure tests and verified retry contract.

Approved code integrated locally with this completion record; no push or release.
Broader redirect-origin and native WebView gaps remain open and prevent a general
browser-safety claim.
