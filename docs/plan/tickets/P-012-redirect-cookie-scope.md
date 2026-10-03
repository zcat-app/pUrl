---
id: P-012
title: Keep redirected viewer cookies within the destination's scope
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback"]
design_refs: ["../../design/browsing.md"]
---

# P-012: Keep redirected viewer cookies within the destination's scope

## Problem and evidence

On baseline `d754b73`, the bundled inspector 1.1.4 reads the original URL's cookies
from Android CookieManager and puts them into the request headers. WebActivity
copies those headers into an OkHttp request. OkHttp 5.5.0 follows redirects with
its default NO_COOKIES jar; its redirect builder removes cross-origin Authorization
but retains an explicitly supplied Cookie header. Therefore redirects can carry
host-only cookies to another host, Path cookies outside their path, and Secure
cookies onto HTTP. Source/bytecode establishes the path; wire reproduction was prepared before source changes and has now passed as recorded below.

Before production edits, acceptance and a deterministic baseline reproduction
were specified here: seed a synthetic Secure host-only cookie for
`a.purl.invalid/private`, send its header to a local HTTPS fixture, redirect to
`b.purl.invalid`, `/public`, or HTTP, and record the received Cookie headers.
The baseline control deliberately uses the production client's unwrapped call
with the same inspector-shaped header; it must reproduce the leak. Corrected
calls must retain positive first-hop/same-scope cookies and omit ineligible ones.

## Approach and boundaries

Wrap only viewer calls using a helper derived from the already selected client.
The first network exchange keeps its Cookie headers. Subsequent exchanges strip
all cookies across scheme/host/effective-port changes. Within the initial origin,
CookieManager.getCookie(actualUrl) is only an allow-list: keep the ordered multiset
intersection of exact original name/value occurrences and target occurrences.
Never add a target-only cookie, replace an original value, collapse same-name
duplicates into a map, or decode/rewrite a value. A return to the exact starting URL
is also rechecked. Reject ambiguous serialization as a whole; no raw fallback.
A lookup failure aborts through the existing path. Clients share transport resources.

The user accepted this conservative direction and requested a toast-like notice.
Use one transient existing info_layout row, with the localized wording in B-6,
after actual removal of original cookie occurrences; empty headers/formatting alone
do not qualify. The five-second base duration honors the API29+ accessibility
timeout and polite live-region semantics. Reserve a page token before app loads,
adopt/create it at main-frame interception, and capture it at each request's entry.
The main-thread display atomically claims the current token once. onPageStarted
never resets it, regardless of whether interception already emitted the event.
New navigation, pause and destruction dismiss/suppress stale notice callbacks.

Keep original request cookies, method/body, Authorization behavior, routing,
Tor readiness/generation checks, JavaScript choice and log privacy. This changes
neither incoming Set-Cookie persistence nor cookie/third-party acceptance,
retention, session isolation, redirects themselves, or browser storage settings.
No product choice remains for this accepted policy and message. Cross-subdomain,
port and scheme shared-login flows can lose signed-in state, even where ordinary
browser Domain matching would permit the cookie. This tradeoff is intentional.

This is not a complete SameSite, partitioned-cookie, fetch-credentials, CORS, or
redirect-origin fix: a URL cookie lookup lacks the full browser request context.
Intermediate Set-Cookie remains unsaved, and final URL/response/header/stream
adapter issues remain separate bounded work. Native browser bypasses measured in
P-007 are not repaired here.
The inspector has no document ID: a resource callback first delivered only after
the new main request cannot always be attributed to the old document. Captured
stale tokens are suppressed; this does not promise impossible provider provenance.

## Acceptance

- [x] Baseline controlled exchanges reproduce copied cookies crossing host and Path
  boundaries; positive controls establish original cookie delivery. Real browser
  matching and the hop transformation check Secure-to-HTTP removal without relaxing
  Android's existing cleartext prohibition or claiming a measured HTTP leak.
- [x] Corrected direct and SOCKS exchanges remove all cookies across origins
  (including shared Domain cookies); same-origin hops retain only exact original
  target-eligible occurrences. Original absence remains absent even when the target
  has stored credentials. Returns recheck eligibility; duplicate counts/order and
  malformed strings have focused regressions.
- [x] The viewer uses the helper, and a real WebView/inspector XHR redirect has the
  expected wire cookies while retaining the exact POST body for 307/308.
- [x] The original URL retains its supplied Cookie headers, including their absence;
  no cookie-policy/persistence setting or response cookie save is introduced.
- [x] Selected proxy and Tor gates remain; unavailable proxy never falls back to a
  direct fixture listener. No request values are added to routine logs.
- [x] Actual removal produces the brief English/Czech/Spanish/Russian notice, with
  no notice for unchanged/absent cookies. Concurrent requests and late page-start
  callbacks do not reset the once-per-navigation claim. A new navigation may show
  a fresh notice; old/background/destroyed callbacks cannot display it.
- [x] The info row is accessible, transient, and dismissed on navigation/pause.
  Callback-order/provider limitations are recorded without a broad attribution claim.

## Verification

Prepared tests: `RedirectCookieUtilsTest` (JVM policy/unchanged fields/failure) and
`RedirectCookieTest` (bounded local TLS/SOCKS exchanges, actual CookieManager,
baseline control, viewer XHR, unavailable proxy). The fixture rejects all destinations
outside its reserved hosts/ports. Tokens are synthetic. Tests restore settings and
remove their synthetic cookies, without clearing the user's whole cookie store.
RedirectCookieNoticeStateTest covers concurrent page claims and lifecycle epochs;
RedirectCookieNoticeTest exercises actual viewer row dispatch, an explicitly late
page-start callback, fresh navigation and background/destroyed suppression.

Required checks passed: debug assembly, JVM tests, lint, full regular debug
instrumentation including existing JavaScript/body and Tor no-fallback/no-replay
regressions; routine network logging checks in debug and locally test-signed release. Use the
resource-aware runner in `docs/process/local-testing.md`, with one heavy session
owned by the root agent. This source-only preparation does not authorize a parallel
Gradle/emulator run. Observed results and environment follow below.
Select whole instrumentation classes or the ordinary full suite: this workstation's
runner/Gradle combination has executed only the first comma-separated class#method
selection. Verify actual XML test names/counts before claiming coverage.

## Review and completion

Independent fresh-context `/root/p012_reviewer`, `gpt-6-astra`, high effort,
returned **APPROVE** for the18-file packet SHA256
`66b69828ab3da5a9d2307a75d767b9f376578d98e947209ae5f53744e9c037f3` against450bdb1.
No blocking findings or missing required checks. The reviewer verified all hashes,
47debug/2release device outcomes,38JVM per variant,lint0/build evidence and
selected-client/consent preservation. Optional follow-up: observe natural timeout
and an extended accessibility duration on device (current tests dispatch dismissal
directly; API scheduling/timeout use was inspected). Integrated locally after approval; no release or push.
Local candidate checkpoint7eb307a is based on approved P009450bdb1. No push,
signing for distribution or release. Static whitespace, XML and local document
links were checked separately from runtime evidence.

### Executed validation (2026-10-03)

- Full debug: **47/47 device**, **38/38 JVM**, zero failures/errors/skips; application
  and test assembly passed; lint zero errors,264warnings. This includes all37
  integrated P009/previous regressions plus10cookie/notice methods.
- Local test-signed, non-debuggable release: **2/2 NetworkLoggingTest device
  methods**, **38/38 JVM**, release/application-test assembly and lint passed.
  This is targeted logging validation, not a full release device suite.
- Baseline unwrapped direct/SOCKS calls reproduced host/Path cookie propagation.
  Corrected calls stripped cross-origin credentials (including shared Domain
  cookies and a different port), kept permitted original same-origin occurrences,
  and never acquired destination-only stored cookies.307/308 viewer XHR retained
  exact UTF-8 POST bytes and one original/one followed delivery. The fixture
  confirmed actual notice text/visibility, suppression after first notice and a
  fresh notice on explicit new navigation. Lifecycle/order/locale regressions passed.
- Secure-to-HTTP checks prove CookieManager eligibility and helper removal without
  relaxing platform cleartext policy; no HTTP wire-leak claim. No CORS, complete
  SameSite/partition policy or native routing guarantee follows from these results.

Environment: API36 x86_64, WebView133.0.6943.137, emulator37.2.12, native0.4.9.13,
JDK25/Gradle9.8/AGP9.4.1. NVIDIA GLES, Vulkan disabled process-locally; unchanged
8GiB launch floor/6GiB scope/300%CPU, one owned emulator at a time. Debug run
peak5,369,720,832bytes, high926/max0/OOM0, minimum host available7,424MiB. Both
runners completed successfully and stopped their emulators. Ignored evidence:
`.scratch/p012-debug-verified/`, `.scratch/p012-release-verified/`; worktree runs
`local-test-kUMzq1qZ` and `local-test-X8LAkvPh`. The release runner copy changes
only the selected device class, retaining the checked-in guards and test-signing
init script. Actual XML counts/names, not exit status alone, were inspected.
