# Viewer privacy, Tor, and request inspection

Status: proposed design, with accepted fixes recorded below. Contract: [B-1](../SPEC.md#b-1-routing-choice),
[B-2](../SPEC.md#b-2-no-direct-fallback-from-tor),
[B-3](../SPEC.md#b-3-viewer-controls),
[B-5](../SPEC.md#b-5-routine-network-logging).

## Current constraints and evidence

The implementation spans `TorActivity`, `TorUtils`, `WebViewExportActivity`, and
`WebActivity`. See [the architecture reference](../ARCHITECTURE.md#browsing-stack--three-level-inheritance).
Keep the process-lifetime Tor service strategy initially. Replacing it with
per-Activity native shutdown requires separate restart validation.

The 2026-10-01 review identified readiness inferred from service existence,
main-thread startup waiting, retained Activity references, receiver leaks, an assumed
SOCKS port, duplicate page loads, and routing state captured at viewer creation.
Its explanation of the reported native restart failure is a hypothesis; a device
trace is still needed.

That review also reported that the bundled inspector constructor re-enables
JavaScript after the preference is applied, while HTTP body logging is enabled
unconditionally. Recheck the exact bundled dependency when reproducing these issues.

## Measured native browser gaps (P-007)

[The verification record](../verification/P-007-tor-coverage.md) separates native
readiness from browser coverage. Both native versions passed controlled readiness
and DisableNetwork recovery on the recorded emulator. The candidate dependency is
0.4.9.13; broader compatibility remains separate work.

The local browser fixture found native WebSocket/worker direct TCP attempts and
WebRTC STUN outside the selected Tor transport, including controlled failure.
Native network-load blocks left WebSocket/STUN direct; a test-only browser SOCKS
override routed the measured native TCP attempts but still left STUN direct.
No production mitigation follows automatically from these investigation results.

The user selected **optional JavaScript with explicit informed choice in Tor mode**.
A popup recommends scripts off before they can execute; choosing scripts on must
explain the native bypass risk and show reduced protection. Ordinary browsing
retains its existing controls. P-009 implements this choice; a warning is not a
network enforcement mechanism. Native TCP routing still needs a coordinator and
lifecycle/worker/provider tests before production adoption. JavaScript-off alone
must not be described as browser-wide protection or anonymity. A mutable injected
JavaScript wrapper is not an accepted network security boundary.

## Proposed separation of responsibilities

| Owner | Responsibility |
| --- | --- |
| Application-owned Tor controller | Service binding, actual SOCKS endpoint, readiness, bounded asynchronous startup, failure/recovery state |
| Viewer/page session | Selected routing/settings policy, explicit page load, cancellation and rejection of stale callbacks |
| HTTP adapter | Supported methods/bodies, redirects/cookies, response conversion, stream ownership |
| Request debugger | Request identity, selected request, pause/continue/drop decisions, bounded console history |

Activities subscribe to state and unsubscribe when finished. Readiness and resume
events must not independently reload the same page. Preserve UI-thread dispatch
and lifecycle guards, including inside posted callbacks.

Apply viewer policy after client construction and before any page load. If disabling
JavaScript limits body inspection, disclose that capability limit rather than
enabling scripts. Proposed inspection policy: redact sensitive values and bound
retained content. Exact capture controls and the lifetime of captured data need a
decision; P-002 preserves the existing in-app inspection behavior.

## Accepted recovery policy (P-006)

The user selected explicit Retry with a clear error. Initial navigation waits for
verified readiness and loads once. After failure, Retry only rechecks the
connection; a separate Load page opens the address with a fresh GET. It must not
resend form data. Resume updates settings without navigation; recreation preserves
the address/routing choice and offers explicit loading.

Use an application-owned binding, independent main-thread deadlines, and at most
one occupied control worker until that worker actually returns. Cancelling a
Future is not sufficient: jtorctl may block in an uninterruptible monitor entry or
indefinite reply wait. Reject late results from obsolete attempts. A stuck worker
requires clear restart guidance, not a new worker on each Retry. Do not restart
native Tor per Activity. Validate circuit state and the advertised literal
loopback SOCKS endpoint; never resolve a proxy hostname or substitute a direct
client. Bounded native failure tests are separate from successful circuit evidence
and do not justify adopting a native upgrade.

## Accepted Tor JavaScript choice (P-009)

The user chose to keep JavaScript available for interactive sites, with an explicit
warning recommending off before scripts run in a Tor viewer. The warning states
that some connections can bypass Tor and reveal the IP address; accepting it is a
functionality/protection compromise, not technical isolation. JavaScript-off alone
does not guarantee anonymity. Native TCP/worker/proxy policy remains separate work.

An existing viewer's retained routing choice controls the warning, even if the
global Tor preference changes. Scripts stay off while the choice is pending. The
choice belongs to the viewer and its saved instance state; a new viewer prompts
again. It never changes the global JavaScript preference. Observing that preference
off revokes an earlier opt-in; a later change to on prompts again. Resume updates
settings before resuming the document and never reloads it.

The popup offers recommended off, explicit continuation with scripts, and Cancel.
Cancel/back dismissal keeps scripts off and requires a separate Load page action.
Pending dialogs are dismissed while stopped and re-presented on resume. A review
control lets the user change the viewer's decision without automatic navigation.
Tor viewers always show either the recommended-off limitation or the reduced-
protection notice. Ordinary viewers have neither the Tor popup nor its notice.

Construct the inspector at most once per WebView, after the initial pending choice
is resolved and before the first document loads. Apply the effective setting
immediately after its constructor, which enables JavaScript. This preserves the
single existing HTTP/body-inspection implementation and prevents an unapproved
document from running scripts. An archive selection arriving while consent is
pending waits for the choice; cancellation discards that pending selection. This
does not establish an archive offline policy.

## Accepted routine-logging fix (P-002)

Remove OkHttp's BODY logger from both client configurations and remove its dependency.
For inspector 1.0.12, return null directly for existing local fallback schemes and
pass a fixed redacted URL to the inherited page-start callback. The exact bundled
bytecode uses that callback argument only in its diagnostic and the platform no-op
callback; injection still operates on the actual WebView. Recheck this assumption
when upgrading the inspector. Application request-error logs use fixed messages
without exception values or stack traces. In-app status and request details remain.

[The ticket](../plan/tickets/P-002-private-network-logging.md) checks debug and
release Logcat using synthetic secrets, actual production client configurations,
and the viewer's enabled-script POST path. It does not claim all WebView traffic
is quiet: upstream `recordFormSubmission` logs an unsupported `enctype` value, and
malformed bridge input may produce runtime diagnostics. Hostile-page/bridge input,
page console output, and platform diagnostics require a separate audit before any
broader guarantee. Normal supported bridge operations emit fixed diagnostic text.

## Transport and debugger work

Repair the current adapter in focused tickets. The earlier review reported HEAD
falling back to GET, empty HTTP/2 reason phrases, unsuitable redirect conversion,
changed repeated-header semantics, lost cookies during followed redirects, and
responses left open on drop/failure. Build local-server reproductions for the
applicable cases and verify actual WebView navigation and rendering.

[P-012](../plan/tickets/P-012-redirect-cookie-scope.md) follows the accepted
conservative outgoing-cookie policy in [B-6](../SPEC.md#b-6-conservative-redirect-cookies-and-feedback):
preserve the first exchange; strip all cookies across scheme/host/port changes;
within the initial origin filter exact original occurrences against the target
browser cookie lookup, never adding destination credentials. A brief localized
notice explains potential sign-in loss after actual removal, once per observed
page navigation. The existing info row is transient (five-second base, accessibility
extension), with no dialog or cookie/URL values. Navigation tokens are established
before app loads/at main-frame interception, not reset by a later onPageStarted.
This selects no incoming-cookie, retention or third-party storage policy. It does
not fix final document URL/origin or full browser cookie-context semantics; the
inspector's lack of document IDs also limits attribution of very late resources.
Required wire/provider validation and independent review remain in the ticket.

Give each request an identity and page-session identity. Proposed debugger behavior:
STEP/DROP apply to the selected request; RUN releases all pending requests; reload
cancels old requests and prevents their updates entering the new page. Timeout
behavior requires an explicit decision. Synchronizing the existing `notifyAll()`
calls alone would leave the global-decision race and expose a UI-thread sleep.

An AndroidX WebView proxy override is an alternative to investigate, not an adopted
replacement for the adapter. P-026 adopts it only for consented scripts-off native
form forwarding (SPEC B-3); it does not route other native traffic as a design goal. Compare it with repairing the current OkHttp path using the same
traffic-coverage and request-body tests. App-wide effects, configuration timing,
unsupported WebView features, and archive isolation belong in that investigation.

## Verification and open decisions

Use a controlled destination and traffic observation to distinguish Tor-mediated
requests from direct traffic. Exercise startup delay/failure, network loss, occupied
proxy port, rotation, repeated open/close, preference changes, and recovery without
force-stopping. Record Android/WebView versions, device architecture, actual port,
state transitions, and a native backtrace when a crash occurs.

Test initial loads, redirects, subresources, subframes, service workers, WebSockets,
WebRTC, and DNS behavior before making a broad routing claim. Unsupported mechanisms
must have an explicit block/limitation decision; successful OkHttp tests alone are
insufficient. JavaScript-off must be checked with a page that visibly executes script.

Decide settings changes during active requests, debugger timeouts,
inspection retention, and transport replacement separately. A new controller does
not by itself prove safe native restart. Split this note into independently verifiable
tickets, with a final integration check across Tor, navigation, and inspection.

## Captured request fidelity — P-026

The exact inspector 1.1.4 script shared XHR state and its default matcher reused the
latest URL/substring record. The replacement retains the single inspector client,
uses its matcher extension point, and consumes per-request IDs correlated by exact
URL/method. Private-use language tags avoid a new CORS preflight and are removed
before wire construction. Caller language values remain intact; fallback never
replaces an unknown browser-generated Accept-Language value. GET/HEAD can proceed
without a body marker when no room remains. Text capture validates actual UTF-8
bytes independently of MIME labels; custom textual media types remain supported.

Forms observe native submission collection and ignore FormData constructor
observations during submit listeners; cancellation/replacement retires pending IDs.
No listener can be guaranteed to run last, so the body tracks the submission's entry
list through its only mutators until dispatch ends; unobserved changes fail capture.
The wrapper does not construct a second FormData event.
They register a pending ID synchronously, then finalize after page listeners; an
interception worker can wait at most 500ms for that selected record. Multiple matches,
retirement or timeout fail. Late completion cannot recreate a retired record.
Request body capture failures use fixed localized UI text; the bridge notification
contains no page URL, body, trace or dynamic error. This does not replace Tor traffic
containment, add arbitrary uploads, or amend B-6's cookie/credentials boundary.
