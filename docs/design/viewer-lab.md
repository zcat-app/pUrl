# Embedded viewer comparison lab

Current decision scope (user clarification, P-021): choose the simplest maintainable
way to preserve pURL's focused link viewer, request counts/inspection/STEP/DROP/RUN,
direct/Tor choices and existing MHT features. Do not pursue a full browser, general
engine benchmarks or speculative extra features. Existing evidence should be reused;
new experiments must answer an unresolved pURL decision and have a stopping rule.
Prototype line counts are not migration-cost multipliers.

Status: selected investigation, not an accepted production replacement. See
[P-018](../plan/tickets/P-018-viewer-lab.md).

A separate `viewerLab` application compares the current interception mechanism,
native WebView networking controlled through an app-local CDP socket, and GeckoView
controlled through a bundled WebExtension. One screen and fixture suite make STEP,
DROP and RUN comparable. Each pending request has an identity; response DROP cannot
undo a request already transmitted. Disconnect is deliberately observable rather
than masked by automatically stopping the browser.

The module is included only with `-PpurlViewerLab=true`. It uses a separate package
and native data directories, local synthetic HTTP pages, and an optional loopback
SOCKS relay. It has no Tor engine or production data. The lab release is explicitly
non-debuggable and signed with the local debug key for instrumentation only. CDP
intentionally enables WebView debugging in that build; this is not a recommendation
to enable it in a production release.

The adapter reconstructs responses and buffers at most 64 KiB of synthetic content.
CDP leaves networking, bodies and navigation with WebView. Its implementation depends
on provider-specific debugger access/protocol behavior. Gecko owns its networking
and supplies blocking extension hooks, but adds a bundled browser engine and a new
archive compatibility problem. Neither native alternative yet implements pURL's
conservative redirect-cookie policy. All three need further lifecycle and transport
coverage before any production decision.

The lab controls only synthetic routes, and its screens are English diagnostics.
Independent inspection of mechanism complexity is distinct from maintenance-cost
estimates; screenshots and automated interactions do not establish user preference.
Measurements and next decisions belong in the [result](../verification/P-018-viewer-lab.md).

API references: [CDP Fetch](https://chromedevtools.github.io/devtools-protocol/tot/Fetch/),
[WebExtension blocking requests](https://developer.mozilla.org/en-US/docs/Mozilla/Add-ons/WebExtensions/API/webRequest/onBeforeRequest),
[proxy settings and localhost exceptions](https://developer.mozilla.org/en-US/docs/Mozilla/Add-ons/WebExtensions/API/proxy/settings).
The pinned GeckoView version is `157.0.20260924084938`; actual provider compatibility
must come from device evidence, not protocol documentation alone.

Proxy-mode fixture URLs use the reserved hostname `lab.invalid`, mapped only by the
synthetic SOCKS server to its own loopback HTTP listener. Direct mode uses a literal
loopback URL. A separate negative observation checks Gecko's localhost proxy bypass;
this prevents interpreting that special case as ordinary remote proxy behavior.

P-019 adds opt-in ordered CDP teardown and native/filter cookie controls. Its
[measurements](../verification/P-019-cdp-gates.md) show Fetch header filtering is
too late for cookie storage and native request cookies defeat the attempted empty
header override. Ordered cancellation helps controlled shutdown; unexpected loss
still resumes a held request. CDP alone therefore fails these enforcement gates.
Next recommended experiment is Gecko cookie/control-loss feasibility, not a
production engine selection. The accepted cookie policy remains unchanged.

[P-020](../verification/P-020-gecko-gates.md) measured Gecko request-cookie removal
and response-cookie suppression before native storage, including resource DROP,
with positive native controls. Ordered stop and native messaging loss with session
closure prevented held POST release. Actual extension uninstall still released a
held POST in the loopback negative control. Gecko is the next feasibility candidate;
full cookie authority and enforcement surviving extension loss remain prerequisites
for a production choice. Hooks alone do not satisfy the complete product contract.


[P-021](../verification/P-021-purl-fit.md) supersedes the earlier “next candidate”
recommendations with the user's pURL-specific scope. The isolated original candidate
passed the same simple form/STEP/DROP cases as Gecko and saved/reopened an MHT with
its image offline. Gecko has no supported direct MHT path identified in the pinned
artifact. Keep the original production viewer while selecting focused repairs;
a Gecko migration currently adds unresolved archive and integration ownership.
This does not accept either candidate's remaining traffic-control gaps. Further
experiments must settle a required pURL control that could change this decision,
with a stopping rule; extra browser features do not justify more exploration.


[P-023](../plan/tickets/P-023-production-form-repair.md) adopts only the tested
unnamed-control repair into the original production viewer. The comparison module
and its negative baseline remain unchanged. This closes that specific defect, not
the broader HTTP adapter or Tor containment topics.
