# Native POST forwarding with JavaScript off

2026-10-04. Topic 05 investigation associated with [P-026](../plan/tickets/P-026-body-capture.md).
The sections up to "Decision boundary" record the isolated diagnostic, which used a
test-only replacement client. The user then adopted the path; see "Production
integration" below and the approved SPEC B-3/B-6/B-8 amendment.

## Question and setup

Can WebView retain and transmit an original form POST through a browser-configured
SOCKS proxy while JavaScript remains disabled? Does that preserve the current
adapter's controls as well as its request bytes?

`NativePostProxyTest` first launches the production viewer with scripts off, then
replaces its client with a diagnostic `WebViewClient`. Interception returns null
after an optional bounded hold/drop gate. The tests never evaluate JavaScript or
temporarily enable it; the inspector registration from bootstrap remains inactive
with scripts disabled. The browser, rather than OkHttp, sends these requests.

`NativePostProxyFixture` has two loopback-port HTTPS origins, separate direct and
proxied collectors, and a bounded SOCKS relay restricted to those destinations.
The diagnostic client permits only the fixture's exact certificate at its known
endpoints, and clears the certificate decision before destroying the WebView.
This deliberately bypasses fixture-certificate trust; it does not verify production
TLS trust. Direct TCP is counted before any TLS challenge, so a certificate rejection
cannot hide an attempted direct connection.

The override has no direct fallback rule and removes implicit loopback bypasses.
Installation and cleanup wait for completion callbacks. The tests are annotated
`IsolatedTorProbe` and run alone in a fresh instrumentation process. They do not
start native Tor or change the production routing implementation.

## Results

Four methods passed, with zero failures, errors or skips on the local API 36 guest.
Debug assembly, 143 JVM tests and lint also passed; lint had zero errors and 265
warnings. The resource-guarded run stopped its owned emulator. Its memory cap and
8 GiB launch floor were retained; there were no maximum-memory or OOM events.

| Probe | Observed result |
| --- | --- |
| Native form POST followed by 303 | Exact UTF-8 URL-encoded bytes, including Unicode and duplicate fields, arrived once via SOCKS; final GET arrived once and rendered at its destination URL. JavaScript stayed off. No direct TCP arrived. |
| Initial request hold/drop | A callback gate held the native POST before network dispatch. Drop produced no POST or destination GET. A later explicit load and released submission completed once. This is a diagnostic gate, not integration with the app's debugger buttons. |
| Unavailable proxy and recovery | After a loaded form, switching to an unused loopback proxy port produced a native error with no direct connection, old successful tunnel, POST or destination request. Restoring the proxy produced no replay during a 1-second observation. Explicitly reloading the form and tapping Submit succeeded once. |
| Origin-changing redirect cookie | A 303 changed the destination port. Native WebView sent a pre-existing destination-path cookie, as well as the cookie issued by the redirecting response. The initial POST did not carry that destination-path cookie. This differs from B-6, which strips all cookies on an origin change. |

The successful callback traces contain the initial GET and POST, but no redirected
destination GET. Server receipts independently prove that destination GET happened.
Returning null also supplies no successful response body/header callback to the
existing OkHttp inspector. Correct request bytes therefore do not establish
preservation of response inspection, redirect request counting or custom cookie
and referrer handling.

Encrypted relay peer resets and native pre-HTTP certificate/speculative closures
are counted separately. They are not successful request evidence. HTTP header,
body and response-write errors remain fixture failures; exact completed receipts,
final document URL and renderer text are required independently.

## Evidence and reproduction

Passing local packet: `.scratch/P-026-native-pass/`; runner evidence:
`.scratch/local-test-7lrprscj/`. Base commit:
`4b3d172a12e44ee4d4adcaf82513567510e05c0a`. Tested `app/src` SHA256:
`2dd47ab1a07d1f765fb318ec7df34fb9314911fbf7aa17bd1e293f28af644236`.
The packet includes the full unintegrated candidate patch and result XML; it is not
a production approval.

The first native run had three harness failures: encrypted relay resets were
treated as fixture HTTP failures and one button geometry check ran before host
layout settled. Those results remain in `.scratch/P-026-native-first-failed/`.
The passing correction counts peer closures and waits for painted, visible button
geometry without executing scripts. An earlier capture-only run passed 18 methods
but did not select the native class; it is not native-forwarding evidence.

Use the resource-aware runner's same scope, memory/GPU guards, build order and
cleanup, with a temporary isolated selector for this class. The local checked copy
is `.scratch/test-native-post.sh --smoke`; its XML guard requires all four methods.
The instrumentation selector for an equivalent guarded environment is:

```text
-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.utils.NativePostProxyTest
```

Do not combine this probe with regular tests or count a missing class as a pass.

## Decision boundary

Native forwarding is feasible and preserves the tested body without script
capture. It is not equivalent to losing only body statistics: native cookie,
redirect and response handling replace adapter controls for that transaction.
Adoption required the user's explicit decision on these capability/policy changes.
The user chose clear notice with a confirmation button and approved the SPEC wording
on 2026-10-04. This diagnostic alone does not close topic 05.

This does not establish native Tor readiness, remote DNS, arbitrary uploads,
long-lived connections, multiple viewers, unsupported providers, delayed replay
beyond the measured window, or all browser traffic containment. Native traffic
containment remains topic 02; this experiment neither resolves nor declares it
impossible.

Primary API references: [WebView interception and redirects](https://developer.android.com/reference/android/webkit/WebViewClient)
and [WebView proxy configuration](https://developer.android.com/reference/androidx/webkit/ProxyController).

## Production integration (2026-10-04)

`NativeFormForwardingTest` exercises the production viewer, coordinator and
interceptor. A delegating wrapper adds only an exact URL plus DER pin for the
fixture certificate and records callbacks; `TorFixtureController` supplies controlled
readiness. Thirteen cases passed: default and declined consent, direct and SOCKS
forwarding, outage and real proxy closure, recovery without created or resent
requests, route conflict between two live viewers, cross-origin cookie exception,
consent across navigation/resume/recreation, STEP/DROP, scripts-on adapter use,
the viewer-local JavaScript choice, destruction while held, and frame submission.
The full guarded suite then passed with 135 device methods and 157 JVM tests.
See the [P-026 ticket](../plan/tickets/P-026-body-capture.md) for evidence paths and
the harness corrections made before these passes.

The same boundaries apply: no native Tor, remote DNS, WebRTC/worker containment,
arbitrary upload or anonymity verification.
