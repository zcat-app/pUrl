# P-019 CDP shutdown and cookie feasibility

Measured 2026-10-03 in the separate non-debuggable viewer lab, Android API 36 x86_64,
WebView 133.0.6943.137. Production code and the B-6 contract are unchanged.
See [ticket](../plan/tickets/P-019-cdp-gates.md).

## Result

CDP Fetch header filtering alone did **not** enforce the existing cookie policy.
Ordered shutdown worked for the held-request cases, but cleanup after unexpected
controller loss did not keep the held request blocked. These are negative feasibility
findings, not failures hidden by a passing investigation test suite.

| Probe | Observation | Consequence |
| --- | --- | --- |
| Ordered stop, two held POSTs | Fail-request acknowledgements, page stop, viewer destruction and transport closure; zero POST receipts after attempted RUN/load/reload | Bounded orderly cancellation works |
| Ordered stop at POST response | One already-sent POST; no rendered response or replay | Cancellation cannot undo prior transmission |
| Actual socket loss, UI cleanup delayed 250 ms | Held POST reached the fixture once before cleanup completed | Post-notification cleanup is not a fail-closed barrier |
| Same-origin redirect issuance | Both issued cookies already in native jar at response pause; sent on redirect | The debugger pauses after native cookie storage |
| Cross-host request, explicit empty Cookie override | Fixture still received destination jar cookie `foreign=credential` | Native networking populated Cookie after the override |
| Cross-port request, explicit empty Cookie override | Fixture still received original-host jar cookies | The override did not enforce the origin boundary |
| Cross-host response, Set-Cookie stripped at continuation | `crossIssued=blocked` already stored at pause and remained after continuation | Removing the response header is too late |
| Resource response DROP | `resourceIssued=blocked` stored before DROP and remained afterward; response not delivered | DROP does not undo cookie storage |

Cookie cases compared native continuation, filtering with explicit Referer copied,
and filtering with Referer omitted. All three had the above cookie observations.
For the fixture's `Referrer-Policy: no-referrer` redirects, final same-origin,
cross-host, return and cross-port receipts had **no Referer** in all three modes.
This particular control did not demonstrate a referrer leak or prove general
referrer compatibility. Initial navigations from the source page did carry Referer.
The same-origin final receipt also included seeded destination-only `destOnly=secret`;
initial-occurrence authority is explicitly unimplemented in this diagnostic helper.

The helper uses actual main-frame identity and tracks initial scheme/host/port across
Fetch redirect identities. It changes headers only; it is not a replacement cookie
jar. The default CDP Activity retains P-018's raw disconnect comparison. P-019's
protective stop and three cookie modes are opt-in intent settings used by its tests.
No production preference or accepted behavior changed.

## Source corroboration

Version-matched Chromium source orders native cookie storage before the response
notification consumed by DevTools, and adds eligible native cookies during the
network transaction after the Fetch header override. See
[URLRequestHttpJob](https://chromium.googlesource.com/chromium/src/+/refs/tags/133.0.6943.137/net/url_request/url_request_http_job.cc)
and [DevTools interception](https://chromium.googlesource.com/chromium/src/+/refs/tags/133.0.6943.137/content/browser/devtools/devtools_url_loader_interceptor.cc).
The latter also treats explicit Referer overrides specially; the bounded redirect
observations above take precedence over assuming that every such override leaks.
Deleting cookies afterward would not reverse transient availability or overwrites
and is not proposed as enforcement.

## Validation and limits

Run `scripts/test-local.sh --viewer-lab` with JDK 25 and the documented workstation
[GPU recipe](../process/local-testing.md). `ViewerLabSuite` selects both the original
10 comparison tests and six CDP feasibility tests. The runner now verifies both
classes appear in exported XML, in addition to rejecting failures, errors and skips.
An initial run selected only the original ten despite attempting a combined selector;
that run was not credited with P-019 coverage. The corrected explicit suite executed
**16 tests: zero failures, errors or skips**. Expected negative observations are
asserted or recorded as such, not represented as policy compliance.

Debug/release assembly and lab lint passed (zero errors, 12 diagnostic/style warnings).
The lab unit-test task remains NO-SOURCE. The final guarded run launched with 10,049
MiB available, retained the 8 GiB launch floor and 6 GiB cgroup cap, peaked at
5,370,773,504 bytes with 575 high-pressure events and zero max/OOM/OOM-kill events.
Minimum observed host availability was 6,629 MiB. The owned emulator stopped before
review. Fresh-context Astra/high review returned APPROVE with no blocking findings
or missing required checks. Raw synthetic receipts, XML, build/lint and resource logs are retained in
ignored local evidence; the ticket identifies the review packet.

This is one provider, synthetic HTTP and local SOCKS, not native Tor or complete
browser isolation. TLS/downgrade, expiry, SameSite/partition context, cookie provenance,
iframes, concurrent cookie writers, process death and other provider versions remain
unverified. The 250 ms delay makes the loss window observable; it is not a timing
benchmark or a claim that every immediate cleanup sends the request. Ordered stop
cannot cancel traffic already sent or approved concurrently with stop.

## Recommended next investigation

Deprioritize CDP as a standalone enforcement mechanism under the current contract.
Keep it as a useful inspection comparator. Test Gecko's request-cookie removal,
pre-storage response-cookie removal and control-loss behavior next, before any
production selection. Mozilla's [upstream response-cookie test](https://github.com/mozilla-firefox/firefox/blob/d0f18859d99ecb16f4c5d641b35a5f3bdb7b4f36/toolkit/components/extensions/test/xpcshell/test_ext_webRequest_set_cookie.js)
supports trying that hook, but is not a GeckoView device result. Gecko's P-018
extension-uninstall test also released a held POST; cookie success alone would not
resolve that independent blocker. The original adapter remains the production
baseline, with the body/redirect defects measured in P-018; it is not proven
unfixable. No replacement or relaxed privacy policy is selected here.
