---
id: P-013
title: Render responses without an HTTP reason phrase
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: []
---

# P-013: Render responses without an HTTP reason phrase

## Problem and evidence

The public HTTPBingo cookie playground renders `Failed request` on its first page
in the unmodified viewer at 1af6520 (API36/WebView133). The in-app console captured
`reasonPhrase can't be empty` on that host's favicon request; the earlier main
request diagnostics were cleared by onPageStarted. A host request to the same
initial URL negotiated HTTP/2 and returned200. The Android cause is therefore
supported by a live exception and source, not a retained main-request exception.

WebActivity forwards OkHttp response.message() directly into WebResourceResponse.
HTTP/2 has no reason phrase; OkHttp supplies an empty string. Android rejects null,
trim-empty and non-ASCII reason phrases. HTTP/1.1 can also have an empty phrase.

## Approach and boundaries

Normalize only the reason phrase at the WebResourceResponse construction boundary.
Preserve a nonblank ASCII phrase verbatim; otherwise use the generic ASCII metadata
`HTTP response`. Do not infer success from this phrase: actual status, body, headers,
MIME/encoding, transport choice, cookies and request controls remain unchanged.
The phrase is protocol metadata, not a translated UI message.

Status-code policy, header flattening, response ownership, inbound cookies, final
URL/origin semantics, and native WebView traffic bypasses are separate work.
A successful playground test is not proof of general login compatibility or anonymity.

## Acceptance

- [x] Empty, null, whitespace-only and non-ASCII phrases have a platform-valid fallback;
      valid ASCII phrases retain their exact value.
- [x] Actual viewer renders successful and error bodies with empty reason phrases,
      without enabling JavaScript when disabled.
- [x] Viewer XHR retains the actual error status, response header and UTF-8 body;
      an empty phrase does not convert an error into a success response.
- [x] Existing cookie, routing, JavaScript, logging and lifecycle regressions pass.
- [x] Repeat and report the public playground outcome, including any remaining blocker.
      Do not make wider safety claims or change cookie policy to force a pass.

## Verification

Required: JVM boundary cases, debug/app-test assembly, lint, controlled device
viewer tests, existing regular device suite, and the opt-in live playground probe.
The controlled HTTP/2 responses use a synthetic application interceptor and test
conversion; they do not claim ALPN/wire HTTP/2 coverage. The public probe uses the
unchanged production client and real server. Resource-aware runner and cleanup
apply to every emulator run.

Executed on API36 x86_64/WebView133.0.6943.137, JDK25/Gradle9.8/AGP9.4.1:
- Full ordinary debug suite:56/56 device tests,52/52 JVM tests, zero failures,
  errors or skips; debug/app-test assembly and lint passed (zero errors,265warnings).
- Both new viewer methods passed:200/404 document rendering with scripts off;
  XHR retains404, fixture response header and exact UTF-8 body with scripts on.
- Live playground: the original HTTPBingo response now loads with expected JSON
  in the document, confirming progress beyond the baseline failure. Cookie
  acceptance is enabled, but the server-set dummy cookie remains absent even
  after waiting five seconds. The probe therefore fails at cookie persistence;
  the three subsequent public cookie/redirect steps remain unexecuted. This is
  not a passing playground or a proof of general browsing safety.
- All emulators stopped; no max/OOM events. Full run Bxg5f8Np peak5369872384bytes,
  high579,minhost6145MiB; final playground KK9XBErP peak5369503744bytes,
  high64,minhost6496MiB. Standard8GiB launch guard/6GiB scope/NVIDIA GLES with
  Vulkan disabled retained. Evidence `.scratch/p013-full-verified/` and
  `.scratch/p013-playground-verified/` (ignored).

The external probe is kept out of the deterministic checked-in suite. It uses
real production clients, preserves/restores preferences and deletes only its
synthetic cookie. No actual account/token is used. Main-body DOM evidence is
retained; the immediate screenshot preceded visible paint and is not visual-QA
proof. Server-cookie persistence is a separate follow-up; this ticket changes
only reason metadata.

## Review and completion

Independent fresh-context `/root/p013_reviewer`, `gpt-6-astra`, high effort,
returned **APPROVE** for seven-file packet SHA256
`a4984876a1b8a5ba7faad3a46d9a7a8c1ecd738a8ec9ba2c4ee5bb09415f6d4d`
against1af6520. All hashes matched; no blocking findings or missing required checks.
Reviewer verified the platform validation boundary and preserved controls, actual
56device/52JVM results, and the accurately bounded public-probe failure. Optional
follow-ups: inbound cookie persistence and wire HTTP/2 coverage if negotiation
changes. Approved code integrated locally with this completion record; no push or
release. The remaining public cookie failure is not marked fixed.
