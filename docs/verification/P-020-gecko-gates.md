# P-020 Gecko cookie and controller-loss feasibility

Measured 2026-10-03; runtime validation complete. Independent fresh-context
Astra/high review returned APPROVE with no blockers or missing required checks.
See [ticket](../plan/tickets/P-020-gecko-gates.md). The separate viewer lab uses
GeckoView `157.0.20260924084938`, Android API 36 x86_64, synthetic HTTP and a local
SOCKS fixture. Production behavior and the B-6 contract are unchanged.

## Results

Gecko passed the measured cookie hook gates that standalone CDP failed in P-019.
Actual extension removal still released a held POST. This supports further Gecko
work, not production readiness or a complete privacy guarantee.

| Probe | Native control | Filter/protective mode |
| --- | --- | --- |
| Same-origin response paused | New cookies absent from jar | New cookies absent from jar |
| Same-origin response approved | Both Set-Cookie lines stored and sent on redirect | Same; original cookie also retained |
| Cross-host redirect | Destination cookie sent; response cookie stored after approval | No Cookie on wire; response cookie absent before and after approval |
| Return to initial origin | Original and newly issued initial-origin cookies sent | Same; no foreign cookie added |
| Cross-port redirect | Native jar cookies sent | No Cookie on wire |
| Expiry response paused / approved | Cookie remains until approval, then removed | Same |
| Resource response approved | Cookie stored after approval | Response delivered, cookie not stored |
| Resource response DROP | No cookie storage or response delivery | Same; DROP resolution observed |
| Referrer-Policy redirects | Source Referer present initially, absent on protected redirect hops | Same |
| Orderly stop with two held POSTs | Not a native-cookie comparison | Both cancelled; zero receipts after attempted RUN/load/reload |
| Stop at POST response | Not a native-cookie comparison | One prior receipt, no replay or rendered response |
| Messaging loss, extension retained, session closed | Not a native-cookie comparison | Zero held POST receipts |
| Actual extension uninstall, cleanup delayed 250 ms | Loopback failure injection | One held POST receipt with exact body; confirmed uninstall |

Cookie wire expectations and jar observations are asserted in both modes. Referrer
checks include same-origin, cross-host, return and cross-port hops with a no-referrer
response policy. The expiry route deliberately has no such policy; its final request
retains the source Referer. No general referrer compatibility claim follows.

## Scope and mechanism

Two opt-in modes compare native cookies against a hook-timing filter. The filter
removes Cookie at `onBeforeSendHeaders` after a scheme/host/effective-port change,
and removes Set-Cookie at `onHeadersReceived` for cross-origin and resource responses.
Per-request redirect identity retains the initial origin. Native Referer handling is
left untouched. A privileged fixture-only cookies RPC inspects HttpOnly cookies even
while the response is held; page scripts cannot access this RPC. Its fixture hosts,
operation count and result size are bounded. The lab application has separate data.

Same-origin destination-only credential authority is deliberately unimplemented:
`destOnly=secret` remains visible in the native and filtered final requests. Thus
this is not complete B-6 compliance even if every measured hook works.

Protective shutdown first resolves held extension promises as cancelled, then closes
the Gecko session before uninstalling the extension. The extension acknowledgement
is not a network-engine cancellation acknowledgement. Native messaging loss keeps
the extension/proxy installed and closes the session; actual extension removal is a
separate failure injection followed by a 250 ms delay before session cleanup.
The latter uses literal loopback to prevent proxy removal/DNS failure from masking
request resumption. It explicitly bypasses Gecko's proxy and establishes no Tor
routing guarantee. Default P-018 raw disconnect remains available.

## Validation boundaries

Run `scripts/test-local.sh --viewer-lab` with JDK 25 and the documented
[workstation GPU recipe](../process/local-testing.md). The explicit suite contains
22 cases: original ten comparisons, six CDP probes, six Gecko probes. The runner
requires all three classes in XML and rejects failures, errors and skipped tests.
Final corrected run: **22 tests passed, zero failures/errors/skips**. Debug/release
assembly passed; lint passed with zero errors and 12 diagnostic/style warnings.
Lab JVM task was NO-SOURCE. Shell/JavaScript syntax, local links and whitespace
checks passed. The runner launched with 9,234 MiB available; original 8 GiB launch
floor and 6 GiB cap were unchanged. Cgroup peak 5,370,712,064 bytes, 1,760 high-pressure
events, zero max/OOM/OOM-kill events. Host available memory reached 3,111 MiB during
the run; the workload cap does not reserve memory against other workstation use.
The owned emulator stopped before review. Raw synthetic evidence is retained locally
under `.scratch/local-test-LhQNUk2o` and in the ticket's review packet.
Only lab checks run; the production suite and real native Tor are outside this slice.

The initial trial had three harness failures: scripts evaluated through the extension
did not generate the intended page fetch checkpoints. The harness now clicks
page-owned buttons for resource and parallel POST requests. Cookie navigation clicks
source links and requires the source Referer on initial requests before accepting
its absence after `Referrer-Policy: no-referrer` redirects. This prevents a vacuous
referrer result. The failing trial is retained, not credited as complete coverage.

Unverified: TLS/downgrade, SameSite/partition context beyond these simple fixtures,
full cookie provenance and occurrence authority, iframes, concurrent cookie writers,
process death, native Tor, browser-wide DNS/UDP/WebRTC/worker routing, Safe Browsing
mapping, MHT archive migration, real accounts/sites and other Gecko versions. Session
close is synchronous API invocation, not proof that every browser worker has exited.
Cancellation cannot undo already-sent or concurrently approved requests.

Official API references: Mozilla's [request-header hook](https://developer.mozilla.org/en-US/docs/Mozilla/Add-ons/WebExtensions/API/webRequest/onBeforeSendHeaders)
and [response-header hook](https://developer.mozilla.org/en-US/docs/Mozilla/Add-ons/WebExtensions/API/webRequest/onHeadersReceived).
Documentation supports the experiment; device receipts and native jar observations
must establish the actual behavior of this packaged engine.

## Next recommendation

Keep Gecko as the leading candidate for further feasibility work. Before choosing
a migration, design how request/routing enforcement survives actual extension loss,
and implement/test complete per-navigation cookie authority without forwarding
destination-only credentials. A toast after a request escaped cannot enforce STEP
or privacy. Engine selection also needs a separate archive and UX compatibility
decision; no external browser or production replacement is introduced here.
