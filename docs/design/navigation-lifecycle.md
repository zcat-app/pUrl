# Shared navigation and request lifecycle

Status: proposed implementation design for [P-015](../plan/tickets/P-015-navigation-foundation.md).
The user selected investigation and a prototype, not reduced browsing capabilities.
Contracts: [B-2](../SPEC.md#b-2-no-direct-fallback-from-tor),
[B-3](../SPEC.md#b-3-viewer-controls), [B-6](../SPEC.md#b-6-conservative-redirect-cookies-and-feedback).

## Why this precedes the redirect repair

The current adapter follows redirects in OkHttp and supplies destination bytes
under the original WebView request. P014's public probe observed the original
document address and an incorrectly targeted relative resource. Changing the
visible address alone does not repair the document's security origin.

The adapter and future debugger both need ownership of concurrent requests,
cancellation and responses. WebActivity currently retains no registry of its
OkHttp Calls; stopping WebView does not explicitly cancel those calls. Response
rejection, conversion exceptions and debugger DROP can leave acquired bodies
unclosed. Global debugger flags/counters and posted UI updates lack request/page
ownership. These are source findings, not newly validated runtime fixes.

## Shared ownership model

These are proposed responsibilities, not six required new classes. Keep the
implementation small and within the existing Java Activity architecture.

| Concept | Responsibility |
| --- | --- |
| Navigation token | Opaque identity created for a navigation attempt, bound to its WebView instance. Independent of its URL; internal redirect handoffs retain it. |
| Request handle | Unique operation ID, navigation association when established, selected transport lease, cancellation and exactly one terminal outcome. |
| Transport lease | Selected client and, for Tor, controller generation. Recheck before sending, retaining and consuming a response. Invalidation never automatically replays. |
| Response lease | One owner: fetcher, retained handoff, renderer stream or closed. Explicit transfer once; cleanup on all unsuccessful exits. |
| Handoff ticket | Unpredictable one-use marker bound to request/navigation, target, method, frame, lifecycle epoch, transport and deadline. Rejection never becomes a fresh fetch. |
| Request event | Immutable identity plus checkpoint/outcome for UI, counters and later STEP/DROP/RUN controls. |

Cancellation wins races with call registration: a call registered after its owner
is cancelled is cancelled immediately. Keep state transitions synchronized and
small; cancel calls, close streams and invoke callbacks outside locks. Posted UI
work must not close unread network bodies: OkHttp may drain a socket while closing.
Schedule such cleanup on a bounded worker and observe its completion. Posted UI
work rechecks its owner when it executes. Resume updates settings without reviving
cancelled requests. Destroy/recreation never transfers active work to a new viewer.

The response moves `fetcher → renderer` or `fetcher → retained → renderer`, then
closes. Any pre-transfer failure closes it. After transfer, a stream wrapper owns
closure and supports cancellation; response completion and stream completion are
different events. Retained responses have bounded lifetime and are invalidated on
replacement, lifecycle/transport change and renderer loss.

## Browser identity is not supplied by this model

An operation ID identifies our intercepted work; it does not prove which document
caused a browser callback. URL, main-frame and redirect flags are evidence, not
identity. The existing cookie-notice pending-address match cannot distinguish
replacement of the same URL. Late resource and main-frame callbacks can appear
after another navigation starts. Page-start/finish callbacks carry no app token.

Do not promote the notice token into a security boundary or label ambiguous browser
events as belonging to the current page merely because they arrived now. Such
events cannot claim retained responses or authorize sensitive transitions. Notice
state should eventually consume established navigation identity while preserving
its priority/lifecycle behavior. Its migration requires dedicated integration tests.

## Prototype: final-URL response handoff

For a top-level redirect ending in GET, retain the already-fetched response and
initiate a navigation to its final URL with a private random header. At interception,
claim the response only with matching ticket evidence; do not construct another
network call or adopt destination-only cookies. The original interception receives
an empty response, never destination bytes under the old origin. Delivery excludes
Set-Cookie because authorized storage already belongs to P014's cookie policy.

The [WebView loadUrl API](https://developer.android.com/reference/android/webkit/WebView)
accepts additional headers. The bundled inspector preserves platform headers in its
request representation. This makes the approach testable; it does not prove that
every provider/cache/service-worker path reaches the callback or retains the marker.
The [WebViewClient contract](https://developer.android.com/reference/android/webkit/WebViewClient)
describes interception and its limitations. A callback returning null permits
platform handling, so a rejected carrier must return an explicit failure.

Same-origin directory changes matter as well as cross-origin changes. POST → 303 →
GET is a candidate because both wire operations have already happened exactly once.
Final POST and other methods cannot be faithfully represented by a GET carrier.
Frames and script-fetch redirects cannot be promoted to top-level navigation.
Their production policy remains open. No blanket restriction is accepted here.

## Evidence gates and fallback decision

First establish actual final URL/origin/base URI, relative resources, request counts,
cookie exclusion and selected direct/SOCKS receipts on the current provider.
Probe form redirects and cancellation/missing marker. A failed prerequisite is a
useful negative result; do not weaken it to call the approach successful.

Before any production adoption, extend evidence to marker loss/duplicates/expiry,
same-URL replacement, racing and streaming cancellation, transport-generation
changes, response status/encoding/compression/CSP, notice continuity, and cache,
service-worker, Safe Browsing, back/reload/provider behavior. A synthetic SOCKS
endpoint proves selected transport receipts, not actual Tor readiness or lifecycle.

If reliable correlation or no-refetch cannot be established, stop this approach
and compare explicit unsupported-case errors with a broader transport redesign.
Explain any capability change before implementation. A top-level origin repair
does not fix the native networking gaps measured by P007.

## Effect on remaining work

- Topic 05 uses the shared model for adapter ownership and redirects.
- Topic 10 reuses request identities/cancellation later; debugger UX and timeout
  policy remain separate decisions.
- Topic 06 keeps archive import/local handling distinct and tests lifecycle overlap.
- Topic 07 validates the selected implementation across providers/devices; topic
  11 polishes the resulting viewer feedback afterwards.
- Bookmark and cleaner features remain largely independent.

No production class or product commitment changes merely by accepting this design
investigation. Record measured prototype outcomes in the P015 verification record.

## First prototype outcome

The [P015 verification record](../verification/P-015-navigation-prototype.md) records
four passing device methods on the current provider, including real form → 303 → GET bodies,
no extra wire fetch, cookie exclusions and injected failure cases. It also records
DOM referrer loss. One earlier cancellation crash established that unread-body
cleanup must run off the UI thread; the corrected full probe passed.

Continue with shared ownership/cancellation and response cleanup first. Retain the
handoff as an experiment until referrer/history/cache and production integration
questions are resolved. This recommendation does not accept new capability limits.

## Selected ownership implementation (P-016)

The user selected the next ownership/cleanup slice. `ViewerRequestScope` implements
activity-workload handles, late-registration rejection and single response/stream
ownership. It deliberately does not infer browser document identity. Two fixed
cleanup pumps separate call cancellation from body closure so a blocked close does
not delay later cancellations. Requests and queued request UI updates are retired
on the app's navigation/lifecycle/transport boundaries without automatic replay.
See [P016](../plan/tickets/P-016-request-ownership.md) for validation status. The
experimental redirect handoff and browser compatibility decisions remain separate.


## Compatibility investigation (P-017)

[P017 measurements](../verification/P-017-handoff-compatibility.md) show that copying
a captured Referer onto the carrier does not implement redirect referrer policy;
the wire adapter ignores a redirect's no-referrer directive. The prototype also
blocks legitimate final-page reload/back, and a stale carrier can discard a newer
pending response. These are reasons to keep it experimental. Fix per-hop referrer
policy first; then test a one-use registry whose failed claims cannot consume newer
work and whose internal carriers are distinct from user navigation. Neither this
investigation nor P016 establishes browser document provenance. The measured
provider does not support the newer experimental navigate/navigation-listener APIs.


## Redirect referrer enforcement (P-022)

The user selected focused original-viewer repairs after the P-021 comparison.
P-022 adds per-call referrer state beside the existing cookie interceptor, covering
both top-level and resource calls. This precedes further renderer-origin work.
The initial captured header stays unchanged; a followed request can only retain,
reduce or remove the previously sent referrer. A later permissive response cannot
restore removed header/path/query information. Cookie authority, selected transport,
request bodies and cancellation ownership are unchanged.

The [Referrer Policy algorithm](https://w3c.github.io/webappsec-referrer-policy/#set-requests-referrer-policy-on-redirect)
updates policy from redirect responses before the next request. Recognize the eight
policy tokens, taking the last recognized value across repeated/comma-separated
headers; absent or unrecognized values leave policy unchanged. The implementation
compares source-referrer and target origins, not initial-request and target origins.

The inspector does not provide the document's effective policy. Before an explicit
redirect policy is received, preserve existing forwarding. The user's authentication
compatibility concern narrowed this slice: do not infer an extra default restriction.
Under strict policies, HTTPS-to-HTTP is conservatively a downgrade even for local addresses. Once an explicit policy is known, followed headers exclude credentials/fragments;
invalid or multiple referrers (including conservatively rejected literal commas)
are omitted. No DOM referrer correction, authenticated
document identity, full browser policy inheritance or native traffic coverage is
claimed. Wire and real-viewer checks belong to
[P-022](../plan/tickets/P-022-redirect-referrer.md).

## Accepted bounded delivery — P-025

On 2026-10-04 the user selected production delivery for intercepted top-level
redirects ending in GET, including POST→GET, with clear errors for unsupported
redirects instead of wrong-origin rendering or automatic resend. B-8 owns this
contract. This supersedes the earlier proposal to leave production identity
unchanged while comparing engines.

The registry uses unpredictable one-use header tokens, exact target/main-frame/GET
claims and the existing response ownership handle. Ticket disposal retires the
handle outside registry locks. Missing tokens to lifetime-reserved targets fail;
explicit app Load/Reload issues a separate one-use fetch authorization. A registry
epoch check after request admission closes the claim-to-lifecycle-replacement race.
Queued UI loads recheck current ownership/transport and token validity. A single
UI deadline callback expires abandoned tickets; limits fail closed without evicting
target reservations that old provider callbacks might revisit.

The supported display transition preserves final status/security metadata and
avoids another network fetch/cookie write. Frame/script redirects and final non-GET
page responses fail with localized 502 feedback after any already-followed hops.
DOM referrer may be empty for the app-driven navigation. It neither introduces a
browser-history feature nor claims to authenticate all browser callback provenance.
Native network mechanisms remain topic 02; registry tests prove only its intercepted
request boundary.

Independent P-025 review found that renderer POSTs bypass the ordinary override
callback and could leave earlier handoff work current. Admission now atomically
replaces the workload for each non-carrier main frame, paired with page attribution.
The retained payload additionally checks its originating page token; this token is
only a rejection signal. Queued load issuance and admission serialize, while owned
cancellation/closure stays asynchronous. Regression coverage must include delayed
form responses and replacement after retention but before a carrier claim.
