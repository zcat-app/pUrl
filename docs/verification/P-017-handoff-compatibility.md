# P-017 redirect handoff compatibility

Status: measured and independently approved investigation. Production behavior is unchanged.
See [the ticket](../plan/tickets/P-017-handoff-compatibility.md) and
[shared design](../design/navigation-lifecycle.md).

Extends the [P015 opt-in prototype](P-015-navigation-prototype.md), using its same
init script, guarded runner and synthetic TLS/SOCKS fixture. No production change.
The observations below describe this prototype, not a production compatibility guarantee.

## Interpretation and evidence boundaries

The [Referrer Policy specification](https://w3c.github.io/webappsec-referrer-policy/#set-requests-referrer-policy-on-redirect)
updates policy from redirect responses before the next request. Therefore copying
an original Referer header is not, by itself, correct redirect referrer handling.
The probe compares DOM values with actual server receipts and includes suppression
controls. Any test-only carrier header is a diagnostic intervention, not a fix.

[WebViewCompat.navigate](https://developer.android.com/reference/androidx/webkit/WebViewCompat#navigate(android.webkit.WebView,java.lang.String,androidx.webkit.NavigationParameters))
is experimental and requires runtime feature support. The installed dependency
exposes the API; that does not establish provider support or make interception a
trusted navigation identity. This investigation records feature availability only.
No dependency upgrade or alternate navigation implementation is selected here.

The TLS fixture sends `Cache-Control: no-store`. A test-only change to headers
handed to the renderer can examine browser behavior under a cacheable-response
control; it cannot prove server-cache behavior, general offline replay, or service-
worker coverage. Retain that distinction in each recorded result.


## Reproduction and results

Run the complete `RedirectHandoffProbeTest` class using the opt-in init script and
resource-aware runner procedure in [P015](P-015-navigation-prototype.md#reproduction).
No extra test selector, production source set or dependency is needed. The ignored
runner copy still differs from the checked-in runner only by init-script inclusion
and selection of this whole class.

2026-10-03, API 36 x86_64 AVD, WebView 133.0.6943.137, JDK 25 / Gradle 9.8 / AGP 9.4.1:
guarded run `xg034VdX` passed **7/7 device methods**, zero failures/errors/skips.
These include the original four checks plus three observation methods containing
12 referrer cases, two history paths and two replacement paths. Passing assertions
confirm the observations and fixture controls; several observations demonstrate
incorrect browser semantics. All new paths ran over direct and synthetic SOCKS
transports. There were no destination-only cookie additions, wire handoff markers,
or direct fixture connections in SOCKS cases. This is not real Tor readiness.

### Referrer intervention

The new control supplies the captured initial request Referer as an additional
header on the internal final-GET carrier. It does not modify JavaScript properties.
Results agreed between direct and SOCKS. `source` below means the synthetic form's
full URL; `origin` means its scheme/host/port with a trailing slash.

| Policy control | Final wire Referer | Same-origin DOM referrer | Cross-origin DOM referrer |
| --- | --- | --- | --- |
| Source `unsafe-url` | full source | full source | source origin |
| Source `no-referrer` | absent | empty | empty |
| Source `unsafe-url`, redirect response `no-referrer` | full source | full source | source origin |

The source no-referrer control proves suppression reaches the inspector. But the
redirect-response no-referrer policy is not applied by the existing OkHttp adapter:
the redirected wire request still carries the full source. The carrier cannot undo
that disclosure. Copying the header repairs the earlier empty DOM value only in
some cases and does not reproduce the source policy across origins. Therefore this
control is not suitable for production adoption. Each case retained one real form
POST with `value=fixture-post`, one final GET with an empty body, and the form/asset
requests: exactly four wire receipts. Destination-only credentials remained excluded.

### History and cache observations

The test replaces Cache-Control only on network responses handed to WebView with
`public, max-age=600` and uses LOAD_DEFAULT; fixture wire responses remain no-store.
Explicit failed carrier responses remain no-store. There is no OkHttp disk cache.
The sequence below occurred identically on both transports:

| Step | History index / entries | Total wire receipts | Interceptions / carrier rejections | Displayed result |
| --- | --- | --- | --- | --- |
| Redirect completes | 0 / final | 2 | 2 / 0 | final page |
| Reload final page | 0 / final | 2 | 3 / 1 | blocked page |
| Load side page | 1 / final, side | 3 | 4 / 1 | side page |
| Back to final entry | 0 / final, side | 3 | 5 / 2 | blocked page |
| Forward to side | 1 / final, side | 4 | 6 / 2 | side page fetched again |

The original redirect URL did not create an extra history entry in this sequence.
The sentinel instead mistakes a legitimate final-URL reload for a spent carrier,
and Back revisits that already-blocked entry and is rejected again. The successful
side-page Forward navigation fetched again despite the cacheability intervention.
This does not establish a general WebView cache rule, true HTTP-cache reuse, or
service-worker behavior. Each action waits for a new finish and settled URL/title/
progress; the observations do not authenticate callback provenance for concurrent
production navigation.

### Held same-URL replacement

The probe holds the first carrier after both network hops, explicitly discards its
retained response, and starts a second identical-URL navigation. It then delivers
the obsolete carrier before the replacement carrier. On both transports the old
nonce causes `pending.getAndSet(null)` to remove and close the newer retained
response before the nonce mismatch is rejected. The replacement then also fails.
Both retained responses close, neither is consumed, and only the four authorized
original/replacement hops reach the wire. No carrier refetch occurs. This is a
repeatable flaw in the experimental sentinel, not a flaw newly introduced into
production by P016. It proves that rejecting stale work must not consume current
work. It does not test Activity pause/destruction or a real Tor generation change.

### Environment and limits

The runtime reports both WEBVIEW_NAVIGATE_EXPERIMENTAL_V1 and NAVIGATION_LISTENER
unsupported. Their presence in the installed WebKit dependency is insufficient for
this provider; no alternative navigate implementation was exercised.

Debug/test assembly and lint passed (zero errors, 265 warnings). The unchanged JVM
suite was UP-TO-DATE with 83 passing XML results. Regular 71-method device regression
suite was not rerun for opt-in test-only work; it passed at the P016 base. There was
one P017 runtime attempt, with no build/test failures. Raw 24 observation records,
per-method Logcat, actual XML, source/init/runner snapshots and resource evidence are
in ignored `.scratch/p017-probe-verified/`.

The launch guard saw 10550 MiB before emulator start. Peak scope memory 5370155008 bytes,
high 201 / max 0 / OOM 0, minimum host availability 7161 MiB. The 8 GiB launch floor and 6 GiB scope
were unchanged; NVIDIA GLES/Vulkan-disabled settings were retained. The owned
emulator stopped and ADB listed no devices before independent review.

Unmeasured: service workers, Safe Browsing, other providers/architectures, true cache
hits, marker expiry/replay registry, compression/CSP, actual transport-generation and
consent/notice integration, final non-GET/embedded/script redirect policy. No release
or real-account test ran. Production origin correction remains open.

## Recommended next step

Keep the handoff experimental. First select a focused redirect-referrer policy fix
with initial/redirect-policy controls and direct/SOCKS wire regressions. This closes
a measured information-disclosure path independently of browser-origin integration.
Do not blindly copy the original Referer onto a production carrier.

Then replace the prototype's single pending-target sentinel with a bounded one-use
handoff registry whose stale/mismatched claims cannot consume a newer response;
separate explicit user reload/back from internal carrier claims and test both.
P016 ownership can support cleanup, but is not browser navigation authentication.
Production adoption still requires the remaining provider/lifecycle/transport and
browser compatibility gates. No capability restriction or renderer replacement is
selected by this investigation.
