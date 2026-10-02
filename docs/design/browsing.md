# Viewer privacy, Tor, and request inspection

Status: proposed design. Contract: [B-1](../SPEC.md#b-1-routing-choice),
[B-2](../SPEC.md#b-2-no-direct-fallback-from-tor),
[B-3](../SPEC.md#b-3-viewer-controls).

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
enabling scripts. Proposed logging policy: disable routine production body capture;
explicit inspection redacts sensitive values and bounds retained content. Exact
capture controls and the lifetime of captured data need a decision.

## Transport and debugger work

Repair the current adapter in focused tickets. The earlier review reported HEAD
falling back to GET, empty HTTP/2 reason phrases, unsuitable redirect conversion,
changed repeated-header semantics, lost cookies during followed redirects, and
responses left open on drop/failure. Build local-server reproductions for the
applicable cases and verify actual WebView navigation and rendering.

Give each request an identity and page-session identity. Proposed debugger behavior:
STEP/DROP apply to the selected request; RUN releases all pending requests; reload
cancels old requests and prevents their updates entering the new page. Timeout
behavior requires an explicit decision. Synchronizing the existing `notifyAll()`
calls alone would leave the global-decision race and expose a UI-thread sleep.

An AndroidX WebView proxy override is an alternative to investigate, not an adopted
replacement. Compare it with repairing the current OkHttp path using the same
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

Decide recovery policy, settings changes during active requests, debugger timeouts,
inspection retention, and transport replacement separately. A new controller does
not by itself prove safe native restart. Split this note into independently verifiable
tickets, with a final integration check across Tor, navigation, and inspection.
