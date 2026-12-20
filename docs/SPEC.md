# pURL product specification

This is the baseline product contract for pURL: the behavior to preserve while
repairing and extending the app. It records existing product intent from the
shared guide and architecture reference. A requirement here is not evidence that
the current implementation satisfies it; verification belongs to the work that
implements or checks it.

## Purpose and scope

pURL helps people control what a URL contains before sharing or opening it. Its
current scope includes manual and automatic parameter cleaning, a local address
book, and an in-app viewer with optional Tor routing, JavaScript controls,
request inspection, and MHT import/export.

The minimum supported Android version is Android11 (API30). Android8–10 are
outside the supported runtime range. This platform floor does not waive any
feature's admission, routing, lifetime, resource or verification requirements.

The viewer is a focused way to open a link, display its content, and see/count/control
its requests; it is not intended to grow into a general-purpose browser. Architecture
changes are judged by preservation of these features and their UX, privacy/control,
and implementation/maintenance cost. Additional browser capabilities are not a
reason to migrate. A replacement must address traffic outside its selected routing
or inspection controls before claiming complete control; measured gaps remain
explicit until fixed or resolved through a product decision.

Cleaning and address-book operations are local. Browsing uses the network. There
is no pURL application backend. Adding one, changing the default cleaning policy,
or making a new privacy guarantee is a product decision requiring a spec change.

Search aggregation, fingerprint resistance, encrypted private bookmarks, and new
distribution channels remain proposals. Their appearance in a design note or
planning list does not make them requirements.

## Document responsibilities

| Document | Responsibility |
| --- | --- |
| [AGENTS.md](../AGENTS.md) | Shared engineering instructions and build conventions |
| This specification | Required product behavior and privacy boundaries |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Current code structure, entry points, and implementation limitations |
| [Design notes](design/README.md) | Proposed approaches, alternatives, unresolved decisions, and verification plans |
| [Planning index](plan/README.md) | Candidate improvements and their dependencies |
| [Workflow](process/workflow.md) and tickets | How selected work is scoped, verified, reviewed, and completed |

Change this specification when an accepted product commitment changes. Change a
design note when its implementation approach changes. A ticket references the
relevant requirement rather than copying its text. A conflict is resolved
explicitly; existing buggy behavior is not automatically the desired contract.

## Cleaning

### C-1 Local processing

Parsing, selecting, rebuilding, copying, and preparing a URL for sharing must not
fetch the destination. Opening a link is a separate action; external recipients
of a shared URL are outside pURL's control.

Clean processes one valid HTTP(S) URL. For plain text, multiple URLs, unsupported schemes or malformed addresses, show the detected problem and keep the draft editable without cleaning it. Preserve surrounding whitespace exactly, keep nested URLs intact and keep Choose link for shared messages. Explicit Copy and Share of raw text remain unchanged.

Sharing leaves the editor open, whether you cancel or choose a recipient. On return, keep the exact draft, text selections, parameter choices and any Undo history still available under C‑4. Back from the editor returns to the previous screen or app. Paste and Clean must not replace a draft with empty or whitespace-only text. Keep every character of nonblank input, including surrounding whitespace.

When text shared to pURL via ACTION_SEND contains an HTTP or HTTPS link with a caption, or two or more such links, offer Choose link. Show each link exactly as written, including repeats, in message order. Keep the original message available with this draft. Cancel or Back leaves the draft unchanged. Choosing a different link replaces the source as one edit under C‑2 and C‑4. Never fetch, open, copy or share a link automatically.

### C-2 Selection policy

Parameters default to dropped. Known-site rules retain parameters needed for the
target content, such as a video identifier or search query. The user can override
the selection, including deliberately keeping no parameters. Alternative cleaning
modes require an explicit product decision. Automatic defaults apply to each new
original input and to an explicit reset. On the same input, manual choices—including
an empty selection—survive output updates and Activity recreation. Changing the
original URL resets choices to defaults for the new input; it never reuses old
parameter values. An explicitly selected Undo action instead restores an earlier
complete editing state as defined in C-4.

For Google Maps search links keep api=1 and the nonempty query together. For YouTube video and playlist links keep the valid video ID, timestamp and playlist ID when present. For duplicate known keys prefer the first valid nonempty value. Leave other occurrences available for manual selection and preserve raw encoding and order.

### C-3 Consistent output

For the same input and selection, cleaning entry points must produce the same
result. Rebuilding must respect the distinction between a server query and a
fragment, including the intended support for parameter-like fragment content.
Selected parameter occurrences retain their input order, duplicates, raw encoding,
and distinction between a valueless flag and an empty value. Ordinary fragments
are preserved verbatim, including ones containing `?` or `=`. Only explicit
host-specific rules interpret fragment content as parameters; kept fragment
parameters remain after `#`, separate from any server query. The current Novinky.cz
exception and extension criteria are in the [cleaning design](design/cleaning.md).

### C-4 Cleaning explanations and Undo

Parameter explanations identify the actual bundled default or explicit user choice applied to each ordered occurrence, distinguishing query and recognized fragment occurrences. Default removal does not identify a parameter as tracking. Explanations reflect the occurrence actually retained by a bundled rule, including its first-occurrence policy. Directly changed Edited URL output carries an explanation that source-parameter choices may no longer describe that output. A subsequent source edit, Keep/Drop or Reset rebuilds the output under the existing selection policy.

The editor offers bounded Undo for source edits, parameter Keep/Drop, Reset and direct Edited URL edits wherever those actions are available. Typing, deletion and paste in one field form one step until focus leaves it, another editor control is used, or configuration recreation occurs. Another editor control first closes that field step; a changing Keep/Drop or Reset forms its own step. Undo during an active field step restores its starting state. No-op actions create no step, and elapsed time does not divide steps.

Only an explicit Undo action restores an earlier editing state: exact source and output, ordered occurrence identities and selections, and explanation provenance including the direct-output warning state. C-3's raw encoding, duplicate, location and flag/empty-value distinctions remain preserved. Undo does not change Tor settings, open, fetch, share, copy or save a URL, or reverse those actions.

Undo history is memory-only for the current editor session and survives configuration recreation while the process lives. Closing the editor or ending the process clears history; existing current-draft restoration remains intact, including the draft's explanation state. Retain at most 20 complete predecessor snapshots and 256 KiB of deterministically accounted snapshot payload, including an active field step's predecessor. Evict only complete oldest steps. If a required predecessor cannot be retained, clear older history and visibly explain the interruption; later recordable changes begin new history. The history limit does not truncate the current input or a restored snapshot. The first version provides Undo without Redo or a history browser.


## Browsing and privacy

### B-1 Routing choice

Ordinary HTTP(S) destinations retain the user's global Tor choice. With Tor on,
open the in-app Tor viewer. With Tor off, the existing external-browser/Custom Tab
path may be used, with an in-app direct fallback. The external browser controls
its own settings and networking.

An explicit app opening control may select Direct or Tor for the next ordinary
HTTP(S) visit, or Nym for an eligible visit, without changing the saved global
preference. Label whether a control changes the global default or only the next
visit. B's global route control retains
its stated scope; E's Open route sheet is a next-visit choice. A next-visit choice
creates a separate fixed-route viewer and cannot change an existing viewer's route.
It starts no route or request until the user completes the existing explicit Open
and applicable route/consent gates. Cancellation does not remember an unauthorized
opening, start a route or replay work. Public onion destinations still require Tor;
supported I2P destinations still require I2P and retain all original applicability,
naming, resource and Start/Load gates. Unsupported route/destination combinations
are visibly unavailable and never substitute Direct or an external browser.

Classify the actual parsed host locally before choosing an external launch or
connection. Public v3 onion HTTP(S) destinations always require the existing
embedded Tor and an in-app viewer, even if the global Tor preference is off.
When an explicit app visit overrides that ordinary preference, show the exact
destination and required Tor route with Open and Cancel before starting a new
route or destination request. Cancel sends no destination request and does not
start a new Tor service; an already-running service is not stopped by Cancel.
Do not change the global preference. Validate the v3 identity/checksum locally,
including supported ASCII subdomain labels; do not infer reachability from syntax.
Invalid/v2/private-client-auth-only onion destinations fail visibly. Malformed or
unsupported special-network hosts must not fall through to an external browser,
ordinary destination DNS or a public gateway in these app-controlled entry paths.

If an explicit onion visit requires starting Tor, require the destination/required
network Open/Cancel confirmation before that start even when the ordinary Tor
preference is already on. An already authorized ready engine may be reused through
current route admission. Cancel never starts or restarts an engine for that action;
it does not stop another authorized owner. An existing archive online confirmation
may carry the same disclosure, but grants no stale route or replacement authority.

Support self-contained I2P eepsite browsing through an embedded pURL-owned router,
without requiring another installed router application, public gateway or Tor
outproxy. Initially support HTTP on port 80 and HTTPS on port 443 at standard
52-character b32 `.b32.i2p` destinations and explicitly trusted local readable
`.i2p` mappings under B-12. Omitted ports use those defaults. Other ports,
encrypted/blinded/client-authorized destination forms and unsupported naming
forms fail visibly without external launch or ordinary destination DNS. Local
syntax admission does not imply destination reachability or content authenticity.

Before an explicit app visit starts a new I2P generation or requests its
destination, show the exact destination, required I2P route, active-network/resource
notice and Open/Cancel. Cancel starts neither for that visit and does not stop an
already authorized shared generation. Global Tor preferences remain unchanged.
I2P is selected by the actual validated URL host, including bookmark Visit;
ordinary URLs retain the ordinary Direct/Tor preference. The first I2P contract
does not offer clearnet over I2P or onion over I2P. Saving, copying, cleaning,
editing, exporting and importing bookmark URLs remain local and start no router.

Each in-app online viewer has a fixed Direct, Tor, I2P or Nym route for its lifetime
and recreation. Direct permits ordinary HTTP(S); Tor permits ordinary HTTP(S)
and supported onion targets; I2P permits only the supported I2P destinations,
schemes and ports. Nym permits the web destinations defined below. Refuse
wrong-network redirects, resources, forms and in-document navigation before
their app-controlled connection. Refusal never
switches routes, opens an external browser, starts another visit or replays the
action. A separate explicit app visit can authorize another fixed-route viewer.
Changing the address or global setting does not change an existing viewer's route.

Nym is an explicit choice for one in-app visit. Each online viewer has exactly
one fixed route, Direct, Tor, I2P or Nym. Selecting Nym keeps the existing
Direct/Tor default, ordinary Browser and About dispatch, bookmark records and
live-transfer route settings. Offer the Nym choice in the in-app Open/Visit
flow in both skins. Existing default-only entry points keep their current
dispatch. An explicit Nym choice always targets the in-app viewer.
Unsupported destinations require a separate user choice of another eligible
route. Preserve existing required Tor and I2P handling for their destinations.

Admit HTTPS on port 443, including an omitted port, at ordinary public
web hostnames. Secure WebSockets use the same hostname and port rules.
At each URL-aware boundary check the scheme, authority, URL user
information and port. Use the existing local parser and a Nym-specific
policy for canonical DNS hostnames. Refuse IP literals, single-label
names, recognized local/private names, and onion and I2P destinations.
Ordinary credentials entered into a website remain subject to the
viewer's existing controls.

When the user explicitly selects Nym in Visit or Cleaning for an
otherwise eligible URL with embedded sign-in information, show the
canonical destination hostname and offer **Clean**, **Continue** and
**Cancel**. Keep the embedded information out of the dialog. Recommend
Clean. **Clean** removes the user information and its authority
separator, preserves the rest of the URL, and opens a fixed Nym viewer.
**Continue** opens a fixed Nym viewer with the exact original URL.
**Cancel** or dismissal ends the opening. Bind the decision to the exact
supplied URL, selected Nym route and originating screen. A change to
the URL or route, or recreation of the originating screen, requires
a fresh decision. Either opening action creates at most one viewer.
Network work still requires the viewer's separate **Start** and **Load**
actions. The decision applies only to that viewer's first explicit
load. B-4 Archive Links and Raw Links keep their existing admission
and confirmation rules.

Refuse embedded user information wherever pURL receives the URL,
including in adapter redirects and before a native POST handoff. The
sole exception is the initial navigation for the exact original link
confirmed with Continue. Its permission does not carry over to later
navigations, redirects, subresources or forms. When Android WebView
handles a native request without exposing its URL to pURL, the provider
applies its normal URL authentication rules. The Nym form and
JavaScript confirmations explain that WebView may use embedded sign-in
information on those requests without another prompt.

At the native policy proxy check the hostname and port and require the
current Nym generation. For HTTPS and WSS require ordinary platform TLS
hostname and certificate verification, including refusal of cleartext
on port 443. Admit native capabilities under B-13 runtime capability checks
and provider exclusions, backed by representative evidence of valid TLS
delivery and applicable same-port downgrade and invalid-certificate refusal;
runtime capability checks do not verify TLS, downgrade or certificate
behavior on unexercised providers. Preserve public-address admission, no
direct fallback, B-13 qualification and B-3 and B-6 through B-8's
distinction between adapter restrictions and consented native cookie
and redirect handling.

Before Start, select one destination resolution mode and disclose it. Keep
that mode and the selected public requester fixed for the generation.
Require current evidence for the selected mode. Refuse Start if evidence is
missing. Close admission if the evidence becomes invalid, without changing
resolution mode or requester within that generation.

For requester-managed destination resolution, pass permitted hostnames
unresolved to Nym. Before admitting destination
traffic for each generation, verify that the selected requester is covered by
evidence of public-address enforcement at the actual destination dial after
resolution. The evidence may cover an individual requester or a class subject
to a verified common policy. A change in requester or invalidation of that
evidence closes admission until the selected requester qualifies. Verify
requester changes and disallowed resolved addresses, including changed and mixed
answers, without using phone-side destination DNS. Local syntax establishes
neither requester behavior nor reachability. If the required enforcement
cannot be established, the Nym route stays unavailable.

This option applies only to the public HTTPS and WSS destinations already
admitted by B-1. Onion addresses still require Tor, and I2P destinations still
require I2P. For a Nym generation using pURL-managed destination resolution,
send its destination queries through the same current Nym generation to an
explicitly identified, authenticated resolver. Begin those queries only after
explicit Load or the current one-use Connect and open authorization reaches the
ordinary Load activation boundary, after full readiness for the original worker
and matching renderer. Bootstrap the resolver through the same Nym generation
at a separately validated public numeric address and authenticate its declared
name. Disclose the resolver and its visibility of destination DNS queries
before Start. Use no phone-side resolver for these destination queries. Keep
the URL hostname and Android hostname and certificate verification for each
HTTPS or WSS request.

Use one DNS provider setting for every ordinary website lookup pURL performs, including Direct and Nym, HTTP requests, native web connections, redirects and online archive children. Open the same picker in Settings and from DNS warnings for Direct and Nym. Keep Tor and I2P warnings without a provider shortcut. Offer the original defaults and use them until the user chooses a provider (Android for Direct and Quad9 Secure for Nym). Offer Quad9 Secure, Cloudflare Standard and Google Public DNS for qualified routes. Explain domain visibility, logging, retention and filtering. Distinguish the Direct source address from the Nym exit and explain that browser hints may still use Android DNS. This does not change Android settings or assign Tor or I2P destinations to public DNS.

Only explicit Save updates the shared choice. Cancel or failed Save preserves the prior choice. Report failures. Opening or saving makes no connection, interrupts no visit and grants no network, Load or replay authority. Fix the resolver, connections and lookup results to the original visit. Distinguish the active provider from a change for future visits. Keep IP literals out of DNS and never send local or special-use names to public providers. Respect system proxy policy. If the selected resolver cannot be used, explain why and offer correction without fallback or automatic replay.

Direct needs no Nym exit. For Nym, require a currently qualified provider and exit pair. Automatic may choose a compatible exit. Explain incompatible or invalid choices and require explicit correction without fallback. Before accepting either Start action, redisplay any changed choice for fresh confirmation of the same destination. Revalidate the exact pair on acceptance and keep it fixed for that generation.

Under Advanced, allow one custom DNS-over-HTTPS address with a public hostname on port 443 and a public numeric bootstrap IP. Reject credentials, queries and fragments. Check locally. Retain the custom entry for explicit reselection when saving a preset. Explain that the provider sees queried names and its practices and compatibility are unverified. Only prior evidence for this custom pairing is waived. For Nym require an exit qualified with a managed preset. Preserve preset rules and known refusals. Validate and bind the exact endpoint and IP to the visit. Authenticate the provider through the chosen route. Keep all existing authorization, timing, authentication and address checks. On lookup failure refuse the affected request and offer Edit or a preset. Never switch or replay automatically.

For each new connection attempt, including retries and redirects requiring
a new connection, send only an exact validated numeric address and port
for the request's canonical hostname, from a current authenticated answer.
Refuse disallowed, mixed public and nonpublic, or otherwise unproved answers.
Recheck authority before dispatch. End admission when the original worker,
lease, or resolution authority becomes stale. Verify the exact encoded
target and corresponding socket dial in a controlled requester for each
enabled address family. The selected public requester is trusted to honor
the numeric target. This mode does not attest the actual socket dial in
the public deployment. Verify the HTTP adapter and each enabled native
capability on representative configurations, and gate runtime admission
under the existing URL and B-13 capability rules.

Before starting a Nym visit, show the exact destination, the fixed Nym route,
the foreground and unmetered conditions, and the DNS and data-use limitations.
Dismissing the confirmation before Start starts neither the worker nor a
destination request. Confirm the route explicitly before Start. After plain
Start establishes readiness, an explicit Load authorizes a fresh GET. An
eligible first attempt may instead use the explicitly confirmed Connect and
open choice defined below, before any destination lookup or request. Recovery
requires separate Start and Load.

**Connect and open.** For an eligible first Start confirmation of a new,
ordinary I2P or Nym viewer, show **Connect and open** as the default primary
action and **Cancel**. Show the exact destination, fixed route and all required
conditions and disclosures outside **Advanced**. Explain that only explicitly
confirming **Connect and open** authorizes one initial request after readiness
and before expiry. Both actions require separate, initially unchecked consent
outside **Advanced** before creating a first persistent I2P identity.

A single **Advanced** disclosure contains optional technical explanations and
an initially unchecked **Connect without opening the website** choice. Explain
that it lets the user check the connection before contacting the website.
Selecting it changes the primary action to **Connect only**, with the existing
plain **Start** semantics. It prepares an empty route and requires a separate
explicit **Load** to visit the website. Closing the disclosure does not change
the selection. Never remember the choice across confirmations. Toggling either
control grants no permission by itself. Keep **Cancel**
available during preparation. The combined choice is unavailable when joining
an existing I2P generation, after the viewer has accepted its first Start
confirmation, and on recreated or recovery entries, Archive Links or Raw Links
children, or Nym entries from the credential-link decision.

Only explicitly confirming **Connect and open** grants one initial GET of that exact address for the same
foreground viewer, route attempt and first admitted renderer. Dispatch it at
most once and only after full current route readiness, including the matching
native lease and applicable worker authorization. Destination connections and
controlled resolver queries require the same current authority. The request
uses the existing B-3 consent and B-6 through B-8 request and redirect rules.
This authorization never submits a form or changes script, form, route,
resolver or preference settings.

Consume the grant at dispatch. Discard any undelivered grant after
cancellation, departure from the resumed viewer, owner or renderer replacement,
recreation, route or network change, denial, failure, timeout or expiry. It
cannot transfer to another attempt or an already-running generation. A route
that remains usable after a discarded grant shows a separate explicit **Load**
action. Retry prepares only an empty route. Returning to the viewer,
reconnecting and restoring state do not resend a page or form.

### B-2 No direct fallback from Tor

A request governed by the Tor setting must wait or fail while Tor is unavailable;
it must not silently retry through a direct connection. Service existence alone
does not establish readiness. Traffic coverage must be measured before claiming
that all WebView traffic is protected.

For a viewer using Tor, the browser engine's own TCP connections that the HTTP adapter does not handle, such as WebSockets and service workers, must also use the Tor route, through the engine's proxy setting. A Tor viewer must not load network content until that route is configured; if it cannot be configured, the viewer loads no network content, shows a visible, recoverable error, and never falls back to a direct connection. A locally imported archive may still be displayed, but its links to network pages are refused until the route is ready; following one afterwards is a new user action. Because the engine's native proxy setting is process-wide, every in-app online
viewer must own a compatible fixed native route before loading. An incompatible
viewer reports a visible conflict and loads no online content; it does not silently
inherit or replace another viewer's transport. If a required proxy is unsupported
or cannot be configured, the in-app viewer fails visibly. Ordinary external-browser
visits remain available under B-1 and outside this ownership boundary. DNS resolution, Safe Browsing lookups made by system services, and other unmeasured paths are not covered by this requirement and remain unverified.

Enforce the fixed viewer destination policy before the HTTP adapter resolves or
connects each request and redirect hop, and before a native TCP connection presented
to the app's route proxy is forwarded upstream. Pass permitted onion hosts by name
to Tor, without ordinary destination DNS in those paths. Invalid or wrong-network
hosts, unsupported proxy commands and unavailable/stale route generations fail
without direct/gateway fallback. A page callback or a network interceptor running
after connection acquisition is insufficient admission control.

Route identity includes controller generation and policy, not only a loopback port.
Keep the native lease until its WebView is blocked, stopped and destroyed. Recovery
prepares the route; explicit Load starts a fresh GET after failure. It never replays
a page, form or refused navigation. Preserve the existing bounded Tor controller,
script consent, WebRTC removal, body inspection, native-form disclosure/consent,
redirect cookie/referrer controls and one-use final-response handoffs.

The guard covers app-controlled entries/HTTP adapter and native TCP supplied to
its proxy. It does not establish every engine/system-service DNS, UDP or Safe
Browsing path. P041 measured direct system-resolver DNS from manual page DNS-prefetch
with Tor selected, including static hints with scripts off. Special-suffix hints
need their own observations. Display an accurate limitation notice; do not label
Tor routing complete browser anonymity or all-process network isolation.

Tor startup must remain responsive and time-bounded. On failure, show a clear error
and explicit Retry that only rechecks the connection; it must not silently replay a
page or form. Once recovered, loading the address is a separate user action. Resume
must not reload pages; recreation offers explicit loading rather than resending
navigation or form data. A stuck native engine may require an explained app restart;
per-Activity native restart is not an accepted recovery strategy.

An I2P viewer requires its exact current embedded-router/client generation and a
matching native policy-proxy lease before network loading. Both the HTTP adapter
and native TCP presented to the owned proxy must admit host/network/port before
destination lookup or connection, and carry permitted I2P traffic only through
the owned I2P streaming client. There is no ordinary-DNS destination leg,
clearnet/onion outproxy, UDP proxy, external I2CP/SAM listener or direct fallback.
Router peer transport and approved HTTPS reseed traffic are distinct required
network activity; they are not eepsite destination connections.

Readiness requires a connected owned internal client and effective non-zero-hop
tunnels/transport, with time-bounded actual destination lookup/connect on each
request. A running service, open proxy port or bootstrap percentage is insufficient.
The native proxy remains process-wide: incompatible viewers report conflict,
failed clear/retirement stays quarantined, and leases release only after actual
WebView destruction. Generation loss fences new work, cancels captures/calls and
retained responses, and retires affected renderers. Retry only prepares an empty
usable route; explicit Load authorizes a fresh GET. Never resend a form or resume
an old visit on recovery, network change, recreation or process restart.

This required boundary needs actual I2P adapter/native validation before exposure.
Engine/system DNS hints, UDP, Safe Browsing service traffic, fingerprinting and
shared cookies remain separately measured limitations. Require positive-controlled
I2P DNS-hint/native-path observations and a visible accurate limitation notice.
Do not claim complete anonymity, all-process offline behavior, an isolated browser
profile or exceptional security. A failed required path blocks exposure; disclosure
alone cannot convert a failed routing requirement into success.

Use one embedded Nym generation in a private pURL worker for one foreground
viewer. Start requires a currently validated, unmetered app-default network.
If Android reports a VPN, apply the same eligibility and ownership checks
to the app's effective network. pURL leaves the user's VPN and system network
settings under their existing owners. An ephemeral identity belongs to the
generation. If a public requester or usable access is unavailable, show a
visible failure and allow an explicit retry after retirement.

Require the original worker's successful SOCKS listener bind and continuing
listener authority before sending destination traffic. Both the HTTP adapter
and native browser TCP presented to the policy proxy use that exact current
generation. The viewer also needs its matching native proxy lease. Close
admission when original authority is absent, stale or lost. A conflicting
viewer waits or fails visibly while the prior renderer and its lease retire.
Failed proxy clearing retains its quarantine. Refusal or failure cannot switch
routes, launch an external browser, or replay a request.

Stop Nym, startup cancellation, closing the viewer, genuine app backgrounding,
configuration recreation including rotation, loss or replacement of the
captured default network, loss of its required capabilities and owner loss
close admission and request retirement. An in-app dialog or transient Activity
pause by itself does not establish owner loss or backgrounding. Cancel the
original work and release its native lease only after renderer destruction.
The worker handles parent death, including
abandoned startup. Verify retirement of the original worker and resources
before admitting a successor. Startup and retirement are bounded and visibly
interruptible. Set and verify finite connection and response limits before
enabling the route. Explain failure or an unproved retirement and leave the
route unavailable. The recreated logical viewer can retain its URL and Nym
choice and its existing B-3 consent decisions. A new logical viewer requires
its own consents. No recreated viewer inherits authority from the retired Nym
generation. Reopening, returning to the foreground, regaining a network and
process restart never start Nym or load a page automatically. Recovery requires
an explicit new Start and Load. Verify recreation during startup and after
Ready, including restored same-viewer consent, a fresh viewer's consent and
the absence of replay.

### B-3 Viewer controls

The in-app viewer must honor the selected JavaScript and Safe Browsing settings.
Request-inspection features must not silently override those choices. Preserve
request-body support when changing the current interception path; any capability
tradeoff requires an explicit decision. The [viewer design](design/browsing.md)
records the JavaScript/inspection conflict and proposed resolutions.
Imported archives use B-4's script, image, form and navigation policy. The selected
Safe Browsing setting and B-2's routing requirements still apply.

With scripts off, form POSTs may use a separately confirmed native-forwarding
path. Before enabling it, explain that the browser sends the original body,
successful responses are unavailable to the inspector, redirected requests
are not counted, and cookies/redirects follow browser rules rather than the HTTP
adapter's additional restrictions. Keep a visible limitation notice. Confirmation
belongs to this viewer's Activity session, survives recreation, and is not repeated
for each request, navigation or resume; a new viewer requires a new choice.
Confirmation, proxy readiness and recovery never replay a blocked form.

After the user enables form forwarding and sees the limitations, allow them to
dismiss the standing Forms banner for that Direct or Tor visit. Keep the full
limitations reachable in Details and retain access to Page controls and the
JavaScript option. Preserve the dismissal through recreation of the same visit
and show the notice again on a new visit. The dismissal applies to limitations
only. Preparation failures and actionable recovery must remain visible.

Provide an adjacent option to enable JavaScript for this viewer, with an explanation
of supported body inspection and the risks of running site code. Preserve Tor's
informed choice before scripts execute and do not change the global preference.
Enabling scripts does not reload the page automatically. Scripts-on requests retain
the HTTP adapter. Native forwarding must preserve the selected routing, wait or
fail when that route is unavailable, and fail visibly if the required proxy is
unsupported or cannot be configured safely. This exception does not claim complete
browser containment.

For a viewer using Tor, an enabled JavaScript preference requires an informed
choice before page scripts execute. Recommend keeping scripts off and explain
that some page connections can bypass Tor and reveal the user's IP address.
JavaScript remains enableable by explicit choice, except as described below for engines that cannot remove WebRTC, with a persistent reduced-
protection notice. Turning it off does not promise anonymity. This viewer-specific
choice must not silently change ordinary browsing preferences. It survives that
viewer's recreation; a new viewer requires a new choice. Cancel keeps scripts off
without loading/replaying a page. Ordinary browsing retains its existing controls.

When scripts are enabled in a Tor viewer, WebRTC is removed before page scripts run, because Tor cannot carry its UDP traffic and it can reveal the user's IP address. This removal operates at the page level and covers the measured routes; it does not guarantee protection against every possible page technique. If the browser engine cannot remove WebRTC, JavaScript stays off in Tor viewers and the viewer explains why.

Preserve the existing body inspector, exact capture refusal, debugger, redirect
handoff, cookie/referrer and scripts-off native-form disclosure/consent requirements
on I2P. Enabling scripts in an I2P viewer requires an informed per-viewer choice,
recommending off; it leaves the global preference unchanged. Remove WebRTC before
page scripts using the supported document-start mechanism; without it scripts
stay off. Scripts wait for the current route and may never start in a document
committed with scripts off. Choice, route grant and consent do not reload or resend.
Safe Browsing retains the user's setting and an accurate unresolved-routing notice.

I2P HTTP gets a domain-scoped cleartext admission only for supported I2P targets,
without broadening ordinary HTTP policy. HTTPS remains end-to-end, with normal
platform trust and verification of the URL hostname, not a substituted Destination
hash or alias. Invalid certificates fail; no trust-all, hidden-network certificate
exception or trust derived from a local name mapping is allowed. If the supported
HTTPS path cannot be validated, it remains unavailable with visible explanation;
HTTP success must not be reported as completion of the full HTTP(S) goal.

Apply the existing B-3 controls and B-6 through B-8 request and redirect
rules to Nym. Begin with scripts off. Enabling scripts requires the same
informed per-viewer decision and document-start WebRTC removal required for
I2P. If removal is unavailable, keep scripts off and explain the reason.
Preserve the existing Safe Browsing setting, debugger, capture refusal,
request inspector, redirect controls and separately confirmed scripts-off
native forms. Native forms must use the current Nym generation and lease.
Starting the route, granting consent or retrying never reloads or resends.

### B-4 URL and archive entry modes

Opening the viewer with a URL selects browsing. Opening it without a URL selects
archive import. Support MHT/MHTML and standalone HTML import as document snapshots,
and preserve MHT export. Other import formats must be rejected visibly. Apply
the same byte-based format acceptance policy to file and content-provider imports;
filenames and declared MIME types alone are insufficient.

Imported archives are local document snapshots. Page JavaScript remains disabled
regardless of browsing preferences or previous consent. Enable supported embedded
images independently of browsing preferences. Missing content must not be fetched.
Block HTTP(S) network resource loads through both WebView and the application's
HTTP adapter. Embedded resources may use HTTP(S) identifiers without authorizing
network access. Archive content must not access unrelated local files or
content-provider documents, or launch external applications. Standalone HTML
must not load neighboring files merely because its original base directory
previously made them accessible. These document controls do not promise all-process
offline operation; B-2's unverified paths remain unverified.

Provide a native Links list of supported HTTP(S) anchor destinations extracted
from the saved main HTML document. Extract from the same app-owned snapshot bytes
used for display, without running page scripts or fetching resources. Resolve
supported relative links from unambiguous saved document and HTML base information;
omit destinations whose identity cannot be established. Do not list forms,
resource loads or automatic navigation as links. Explain that the list can include
hidden links and can omit duplicates, unsupported links or unsaved links. Distinguish
no supported links from unavailable, failed or limited extraction.

Every Links-list action means opening the live website online, not the saved copy.
Label that and show Open online? with the resolved exact URL, confirmed route,
Open online and Cancel. Freeze the archive's ordinary Direct/Tor preference from
its viewer session, independently of source metadata or any child route. An explicit
Open online? confirmation may select Direct or Tor for an ordinary HTTP(S)
destination, or Nym for an eligible destination, initially showing the parent's
frozen preference. The choice authorizes only a fresh separate online child with
that fixed route. It changes neither the
saved global preference, the offline parent's policy nor an existing child's route.
Required parent/renderer/reader retirement barriers complete before the selected
child launches. Opening or cancelling the chooser starts no router or request.
Preserve finite grants, consent, cancellation, retirement and exact-byte local
recovery. Supported onion destinations require Tor.
Supported I2P destinations require the separate fixed I2P viewer and B-12's
applicability gates. Until I2P archive-child route/renderer-retirement and local
snapshot recovery checks pass, I2P Links opening remains visibly unavailable,
without a request. Listing, selection and cancelling remain local. I2P online
archive capture/export also remains unavailable until its independent actual
capture, immutable-byte/reader ownership and offline roundtrip checks pass.
Other B-4 rules, ordinary Direct/Tor/onion capabilities and explicit online
confirmation remain unchanged. Importing any local snapshot never starts I2P.

Show an archive's source category as Web, Onion service or I2P · Eepsite separately
from Offline snapshot. For app capture, derive it from the actual captured page's
parsed destination hostname and retain/derive it for the exact saved item on reopen.
It describes the source, not historical transport: a Web page captured through Tor
is still Web. Imported/received source information remains declared/unverified;
absent or ambiguous source information shows Unknown source. Do not infer source
from a filename or an outgoing link. Category display never authorizes a connection.
Preserve exact archive bytes and existing formats; save no historical browsing
settings or consent for this feature and do not automatically Keep an export.

Show destination categories on native Links entries using each resolved URL's
actual parsed hostname. Web initially follows the frozen ordinary preference and
allows explicit Nym selection for an eligible link. Onion requires Tor and supported
I2P requires its fixed viewer. Before starting a required engine,
use B-1/B-12's confirmation and current admission, naming and consent flow.
Listing, selection, cancellation and offline reopening start no router or request.

Listing,
selection and cancelling never request the listed destination or bootstrap a new
route. Only a current one-use confirmation authorizes a fresh GET in a separate
in-app viewer with its own controls/consent. Do not forward archive headers or
bodies. Ordinary browsing cookies may apply; this is not an isolated profile.

The immutable imported snapshot has a local session owner independent of its parent
WebView. That owner retains it across parent renderer destruction and configuration
recreation while the process lives; it does not turn an ordinary import into a
kept library item. The owner closes only when the archive session closes and all
readers release it. This amendment promises no process-death snapshot restoration:
next startup cleans abandoned owned staging and offers visible import-again UI,
without displaying or visiting anything automatically.

For a child needing a different native route, suspend the parent's renderer:
block/stop/destroy its WebView and release its lease only after destruction. Keep
the local archive screen and owned snapshot. Pending child confirmation authority
is one-use; cancellation, parent recreation/closure or stale route generation before
launch invalidates it. Do not launch a delayed child after those events. A same-route
child can retain the current renderer and compatible lease. Unrelated incompatible
online viewers still cause a visible conflict.

If cancellation, route failure, proxy-clear failure or child-launch failure follows
suspension, expose the same local archive with a recoverable local display action;
no fresh online confirmation/request is implied. Rebuild the local renderer from
owned bytes using all B-4 fixed script/image/storage/resource/navigation controls,
without waiting for router readiness. While the child owns another route, parent
resume/recreation must not reacquire its prior online lease. It may show the native
local screen without a renderer. Back/child closure releases the child lease only
after child WebView destruction, then permits local parent reconstruction. If a
lease remains quarantined or another route still owns it, keep local recovery
available and refuse online actions without stealing the lease. Local reconstruction
never follows a link, restores online WebView history or replays a form. Link-list
selection is cleared when suspended/recreated; reopening/reconfirmation is explicit.

Refuse in-document navigation to network pages, archive forms, automatic redirects
or refreshes, and external application launches. Network content must not replace
the archive. Section navigation activated inside the snapshot may remain local
where supported without network access; failure must not fall back to an online
visit. The online Links list may include resolved HTTP(S) destinations pointing
back to the source page or one of its sections. Do not exclude such destinations
merely because they refer to that page. Omit destinations that cannot be resolved
unambiguously; never invent an online origin from a cache filename. Subsequent
browsing redirects follow the ordinary browsing policy.

Preserve B-2's Tor readiness, shared proxy ownership, route-conflict and
no-direct-fallback requirements. Local snapshot display does not require Tor
readiness. Refused navigation is not queued; recovery never follows it automatically.

Enforce a documented finite input limit during staging, before rendering, and
documented parsing limits before publishing link results, including decoded HTML,
MIME structure and link counts. Reject unsupported or ambiguous format structures
visibly. Keep import and extraction off the UI thread, support cancellation, and
prevent stale results or confirmations
from opening a destination after its archive has been replaced or closed.

*Approved conditional large-archive profile.* The current application retains
its 16 MiB dormant archive input ceiling. Only after qualification and
activation of each capacity (with no release authorization implied by this
amendment), new encoded MHT/MHTML intake (Save MHT, archive import, direct
extraction and new Library Raw inputs, counted by encoded archive bytes) may
use a 64 MiB recommended default once 64 MiB is qualified, and an explicit
128 MiB opt-in only after 128 MiB is separately qualified. This conditional
profile applies to encoded MHT only. Standalone HTML limits, the 2 MiB root HTML
bound, MIME structure (including 256 MIME body parts), link and parsing limits,
pixel and item limits and existing decoder limits remain unchanged. Ordinary
v12 archive import, display and Raw saved-page validation remain unchanged.
Under an activated profile, browser import and new Raw validation decode
and check every MIME body regardless of archive size. New Raw validation,
Raw storage and selection reject non-root Content-Base even on omitted parts.
Browser import rejects Content-Base on the outer message or root part and
retains existing non-root handling. Duplicate metadata rules remain unchanged.
Previously kept v12 Raw pages retain their legacy decoding and display rules. Lowering
the archive intake limit affects future intake only and never deletes,
hides or invalidates previously supported kept content.

Explain that saving may omit content and state, viewing cannot restore unsaved
scripts or resources, and archives may retain sensitive information. Opening a
listed website sends a fresh request using the selected route and can send
ordinary browsing cookies. The URL fragment is not part of the HTTP request, but
may be available to scripts allowed in the browsing viewer. Confirmation is not
a safety or anonymity claim.

An eligible web link in an offline archive, including a Raw saved page, may
select Nym explicitly in the existing Open online confirmation. The initial
choice follows the parent's frozen Direct/Tor preference. The exact destination
and chosen route authorize one separate child after the existing parent
retirement checks. The child still requires Nym Start and Load. Listing links,
opening or cancelling confirmation, importing or reopening the snapshot and
returning from the child are local operations. After child failure or retirement,
offer explicit local recovery of the exact original bytes while the parent
retains its snapshot authority. If an ordinary import lost its process-local
receipt, offer Import again under B-4. Preserve the existing ownership rules for
kept Raw items. Neither recovery path automatically reopens a provider, starts
Nym or replays the visit. Verify recovery with a retained receipt separately
from recovery after parent-process loss.

Saving a Nym page follows the existing B-4 capture and export rules. Capture
requires the original active page and route. Once local capture completes,
explicitly requested export uses the same owned bytes across document-picker
handoffs. Offline source categories continue to describe the destination.
Enable Nym capture/export and Nym archive-child visits only after their
respective ownership, retirement and offline roundtrip checks pass.

### B-5 Routine network logging

Routine diagnostics from pURL's HTTP clients and viewer must not write full URLs,
query values, request/response headers, cookies, bodies, or dynamic request-error
messages to system logs, in debug or release builds. Preserve the existing in-app
inspection surface; its retention/redaction policy is separate work.

This covers normal supported browsing and application request-failure paths. It is
not a guarantee of browser-wide log silence: page console output, WebView/OS
logging, and dependency diagnostics for malformed JavaScript bridge input remain
outside the verified boundary. See the [viewer design](design/browsing.md).

These diagnostic restrictions apply to routine Nym startup, request and
failure paths in both the main app and Nym worker in debug and release.
Preserve the existing in-app inspection surface.

### B-5a Console copy

*Approved amendment (user, 2026-10-23: "Approve Copy in both skins — shared app capability").*
The viewer's full console view offers one explicit **Copy console log** command in
both skins. When the user taps it, pURL builds one plain-text string from exactly the
rows listed in that console at that moment, in list order, and places it on the
system clipboard as a single clip. A row is `<timestamp> <message>` using the
displayed strings unchanged (message line breaks are kept; no header, no escaping,
nothing added or removed); rows are joined by one `\n` with no trailing newline. The
text is an Android `String`; pURL makes no claim about the byte encoding a receiving
application or the system applies.

The command never runs by itself, never reads the clipboard, writes nothing to the
console or any log, and does not change the log, debugger queue, request handling,
route, consent or viewer lifecycle. It does no network access.

- **Bound.** The text may be at most **65,536 UTF-16 code units** (`String.length()`,
  separators included). A larger log is refused: nothing is copied, a localized
  message says so, and nothing is truncated, sampled or summarised. The console
  history is neither shortened nor otherwise changed.
- **Eligibility.** The command is enabled only while the console view is open, the
  viewer context is valid, and at least one row exists; with no rows it is disabled
  and the console states that there are no messages.
- **Outcomes.** *Not attempted* (empty, over the bound, invalid context, or the clip
  could not be built before it was handed to the system): pURL made no clipboard
  call and says nothing was copied. *Handed to the system* (`setPrimaryClip`
  returned): pURL reports the log as copied and does not verify it. *Uncertain*
  (`setPrimaryClip` threw): pURL says it could not confirm the copy, that the
  clipboard may or may not have changed, and that it did not retry. pURL never
  retries automatically, never reads the clipboard back, and never reports a success
  it did not observe or a clipboard state it cannot know.
- **Privacy.** Console rows can contain full URLs and request outcomes, including from
  Tor and I2P viewers. Once copied, the text is outside pURL's control (other
  applications, keyboards and clipboard managers may read it). Where the platform
  supports it (Android 13+), the clip carries the sensitive-content hint, which only
  asks the system UI to obscure its preview and is not a privacy guarantee. B-5 is
  unchanged: the copied text is never written to system logs.

### B-6 Conservative redirect cookies and feedback

These adapter rules apply to requests handled by the HTTP adapter. The separately
confirmed scripts-off native form path in B-3 uses browser cookie/redirect handling
and visibly discloses that exception.

The viewer preserves the initial request's cookies. A change of scheme, host or
effective port removes all cookies on followed requests. Within the original
origin, follow-ups may send original occurrences still eligible for the target
and cookies accepted from that original site's responses during this call.
Pre-existing destination-only credentials and ambiguous serialization are not
forwarded. This deliberately restricts some shared-login redirects and does not
establish complete browser credentials, CORS or cookie-context handling.

New response-cookie storage is limited to top-level page requests and responses
from their initial origin. Respect Android cookie acceptance and response URL
scope, process individual Set-Cookie lines, and wait for bounded storage completion
off the UI thread before following redirects. This change does not enable cookie
storage from embedded resources/XHR or cross-origin responses. Newly issued
cookie authority is per call and scoped to the accepted server cookie; reading
the destination cookie store must not grant unrelated credentials.

When a cookie issued during the call is actually used on a same-origin redirect,
show once for that page: “Cookies set by this site were used during a redirect.”
This informational notice shares the timing, accessibility and lifecycle rules
below. The blocked-cookie notice takes priority if both events occur.

When filtering blocks cookies, show a brief localized notice once for the current
page navigation: “Some cookies were blocked during a redirect. You may need to sign
in again.” Empty headers or formatting changes alone do not trigger it. The notice
contains no cookie or URL values, requires no action, honors accessibility timing,
and is dismissed when the viewer leaves the foreground or starts another navigation.
Queued notices from an earlier navigation or lifecycle must not appear on a newer
page or after resumption.

### B-7 Redirect referrer privacy

The HTTP adapter must apply redirect response referrer limits before the followed
request is sent. Preserve the initial WebView-supplied header; never invent an
absent referrer or restore header/path/query information removed earlier in that
call. When the source policy is unavailable and no redirect policy is supplied,
preserve existing forwarding rather than infer an additional restriction.
This does not establish full browser policy inheritance or correct DOM referrer
behavior; bounded renderer-origin delivery is specified separately in B-8.

### B-8 Bounded redirect delivery

This delivery contract governs the HTTP adapter; the confirmed native form path
in B-3 delegates its document and redirect handling to WebView.

For intercepted top-level redirects ending in GET, deliver already-fetched content
under its destination URL and security origin without a second network request.
This includes forms redirected to GET. Preserve selected transport, cookie and
wire-referrer policies and response ownership. Do not render redirected content
under an initiating URL merely because its bytes were fetched successfully.

Redirected frame/script requests and top-level final non-GET responses which the
adapter cannot represent correctly must fail with localized feedback. A failure
must not automatically resend the request; following HTTP redirect hops before
classification is distinct from a retry after failure. This restriction can affect
some authentication flows and was explicitly selected by the user.

Internal response handoffs are one-use and bounded. Missing, expired or stale
claims cannot become fresh network requests. Explicit app Load/Reload can request
the displayed address with a fresh GET; it never repeats the original form body.
Ambiguous page-driven re-visits to a reserved handoff target may fail instead of
being treated as that explicit action. App-driven handoff may leave DOM referrer
empty; this does not change B-7's wire limits. These controls cover intercepted
requests, not the native traffic gaps recorded under B-2/topic 02.

### B-9 Onion HTTP and HTTPS

Permit cleartext HTTP only in the supported onion domain scope for this amendment,
and only after locally valid onion and required Tor-route admission. Retain the
ordinary destination cleartext policy. Genuine onion transport supplies its own
network encryption/authentication; HTTP onion must not be labeled HTTPS. HTTPS
retains ordinary certificate/hostname validation in adapter and native paths.
Invalid certificates fail; do not bypass TLS errors because the route is Tor.

### B-10 Explicit selected-post snapshots

Provide “Select post content” for an accepted, app-owned immutable MHT/MHTML or
standalone HTML snapshot. Selection reads those saved bytes locally; it does not
run page scripts, inspect a live DOM, revisit the platform or fetch missing media.
A live viewer must first save a bounded immutable archive successfully before
selection becomes available. Every new live capture must have an enforceable
pending-byte cap and producer-retirement path; otherwise that capture entry fails
visibly, without claiming full live-post capture support. Under the approved
conditional large-archive amendment (dormant until qualification and activation,
with no release authorization), direct extraction uses a 30-second capture
deadline through delivery of the sealed, verified archive receipt. A separate
60-second local preparation deadline starts at that receipt and includes the
final handoff to selection. A failed, cancelled,
replaced or unsupported source
cannot publish candidates or silently switch to live content. Preserve B-4 for
ordinary archive import/display and online Links actions. B-4 format acceptance
alone is not malware detection. Malware scanning is optional and is not a
prerequisite for candidate publication, decoding, preview, Keep or Send. No scanner
engine or definitions are included or selected by this contract; P-047 remains
deferred. Show **Not scanned** when no scan has completed, including in final review,
without claiming that validation or sanitization detected malware or made content
safe. Disclose that malicious content a scanner might detect can remain undetected.
Ordinary B-4 import/display and its Links list retain their contract.

Preserve a narrow extension point for a future separately approved local scanner,
without an always-successful implementation or fabricated scan receipts. A future
provider must report actual coverage of exact immutable original/decoded/final byte
identities, engine/options/definitions/policy generation and freshness. A result for
one part never implicitly covers other parts or the final package. If scanning is
explicitly requested for an action, detection, incomplete coverage, unavailable
engine, error, cancellation or stale results block that requested action; never
silently continue it unscanned. Changed bytes/generation invalidate the result.
Only a completed scan with no detection and the required coverage can report
“No threat detected”, with its coverage and without a safety guarantee. No cloud
scanning or private-content disclosure is authorized.

Bounded structural classification and MIME/data decoding run in owned quarantine
without UI publication, scripts, fetching or platform raster decoding. Every source
and decoded raster must pass its applicable format, encoded-size and pixel bounds
and proven decoder-platform/ownership admission before any platform raster decoder
call, including bounds-only probes and thumbnails. Scanner absence waives none of
those checks, raster sanitization or worker/deadline/retirement requirements. Recheck
exact byte identities and generation before publication and each new decode/action.
Invalidated work cannot publish stale candidates or confirmations.

Provide native saved-text selection/editing and saved-image selection. Identify
this as a manually selected snapshot, not an authenticated original post or faithful
reconstruction of the platform. Candidates may include text hidden by saved CSS;
plain extraction can change whitespace and formatting. Do not automatically infer
post boundaries, author/date, authenticity or advertisement status. Script/style,
head, template, noscript and foreign-namespace content is not offered as text;
unsupported or ambiguous parsing is reported separately from no usable content.
Use explicit text ranges and image choices, native reorder/remove controls and a
visible selected-item count. Nothing is preselected.

Offer only image bytes unambiguously present in the same saved snapshot: supported
embedded MIME parts, or bounded inline data images. An HTTP(S) Content-Location or
image identifier can identify a saved part but never authorizes a request. Relative
identifiers require unambiguous saved base information; `cid` identifiers require a
unique matching part. Do not choose an alternative from srcset, CSS backgrounds or
neighboring files/providers when a selected source is missing. Explain omitted or
unsupported images and media. The initial supported source raster formats are
static PNG and JPEG. Animated PNG, GIF, WebP, SVG, videos, executable content and
interactive state are not included; do not replace them with a fetched image or
silently take one animation frame.

Allow optional source URL, author and date fields chosen or entered by the sender.
All three default to absent and are labeled unverified sender-supplied metadata.
Show their complete values in review. A nonempty source field must be a bounded
absolute HTTP(S) URL with a syntactically valid nonempty parsed host, no userinfo/
credentials and no whitespace or control characters. Validate locally without DNS,
route startup or navigation; it remains inert plain text. Include no archive origin, route,
filename, cookies, headers, account state, hidden HTML or machine identifier unless
it is explicitly represented in these fields or selected visible text. The app
cannot detect all sensitive details in selected text or pixels; disclose that limit.

Construct a distinct versioned selected-post package containing only these optional
fields and ordered plain-text/static-raster records. The documented version1 wire
format is `PURLPOST` magic, big-endian version/reserved/count fields, three
length-prefixed strict UTF-8 metadata strings, then bounded typed length-prefixed
records. Version1 accepts only text and canonical PNG records. No HTML, URLs as
active references, archive/ZIP extraction, general-purpose compressed container,
unknown fields/types, trailing bytes or unbounded lengths are accepted. A raster
record declares dimensions matching its PNG header; check dimensions and arithmetic
before pixel allocation. For every received text/metadata string, reject malformed
UTF-8, NUL, Unicode Cc characters other than LF/TAB, and separately reject
U+202A–U+202E and U+2066–U+2069. CR is rejected; the bidi ranges are not exceptions
to this predicate. Source URL additionally obeys its stricter URL rule above.
Sender extraction/editing converts CRLF/CR to LF and those bidi controls to visible
literal backslash-u escapes before encoding/review; received bytes are never
normalized, escaped or otherwise silently rewritten.

The complete version-1 selected-post package limit remains 16 MiB. Allow 1–64 ordered records, at most 8 images,
32 KiB UTF-8 per text record and 256 KiB aggregate text. Metadata limits are 2048
UTF-8 bytes for source, 1024 for author, 128 for date. Source image encoded bytes
and each final PNG are limited to 4 MiB, each dimension to 4096, each image to 4 million
pixels and aggregate image pixels to 16 million. Source archive limits remain B-4's
16 MiB dormant input ceiling in the current application (2 MiB root HTML/256 MIME body parts),
and under B-4's approved conditional large-archive profile apply to encoded MHT up to
the 64 MiB recommended default after 64 MiB qualification and an explicit 128 MiB opt-in
only after separate 128 MiB qualification (keeping standalone HTML, 2 MiB root HTML,
256 MIME body parts, pixel, item, existing decoder limits and the 16 MiB v1 package limit
unchanged, with lowering affecting future intake only and granting no release authorization).
Selection additionally limits decoded candidate text to 512 KiB, candidate count to 512,
tree nodes to 32768 and depth below 128. Under an activated 64 MiB or
128 MiB profile, selected-post selection ignores unreferenced embedded PNG/JPEG
bodies over 4 MiB as image candidates, regardless of archive size. It still
counts and validates the entire archive and refuses selection if an eligible
image references such a body. This exception does not apply to Raw saved pages
or browser archive import or display.
Report limits visibly without truncating a selected item or silently discarding it.

Decode each admitted source raster locally and render its pixels into a fresh
bounded sRGB/ARGB raster, then encode a new static PNG. Never copy the original
compressed image into the outgoing record. The outgoing PNG contains only its
signature and valid IHDR, IDAT and IEND chunks, with bit depth8, RGB/RGBA and no
interlace; it contains no original EXIF, GPS, comments, filenames, thumbnails,
application chunks or embedded color profile. Conversion may change color or
orientation; preview the resulting pixels and permit removal. Test actual encoder
output and strip unsupported ancillary chunks; refuse an unproved output rather
than claim metadata removal. The package contains no original archive or raster
source bytes. This strips container metadata, not identifying information visible
inside pixels.

Finish derivation and strict final-package validation before publishing the exact
final-package preview. Apply the optional-scanner policy above when a scan is
requested. Preview decodes the immutable final package, showing every ordered
text/image record and all metadata natively, without
WebView, linkification, external intents, network clients or cookie access. Scrolling
or accessibility pagination must make all records reviewable; do not use a cropped
thumbnail as the only image review. Clearly distinguish “Selected post” from
“Raw saved page”. Re-editing creates a new generation and invalidates prior preview,
scan result and confirmation. A raw-page choice retains the whole bounded archive,
including sensitive hidden data, uses B-4 snapshot display and cannot be relabeled
or treated as a sanitized selected post.

An explicit Send action may hand only that reviewed immutable generation to a
separately approved delivery flow. Retries never re-extract content or fetch media;
a changed generation requires review again. Receipt classification, strict package
validation and proven decoder/ownership admission precede native selected-post
preview. Missing or failed required validation blocks the action without a fresh
platform visit. Apply the optional-scanner policy above and disclose **Not scanned**
when applicable. This amendment selects no scanner coverage, delivery endpoint or
recipient discovery.

### B-11 Explicit short live delivery

Label the entry actions for live transfers **Send a file** and **Receive a file**. Each transfer carries one bounded file between two simultaneously active peers. Support any single file through the system document picker and general-file receipt, alongside separately selected Selected-post and Raw-page preview flows. Selected posts can be reviewed locally without visiting the originating platform, loading its resources, invoking its application or accessing an account/cookie store. Their text, pixels and sender-supplied attribution remain unauthenticated. Raw saved pages retain their separate B-4 presentation and B-10 sensitivity warning. A visible, disabled **Receive later** action explains that later receipt is unavailable and both peers must remain active. Preserve later asynchronous delivery as a future choice; implement no relay-storage retention, polling or offline inbox in this flow.

**Starting and confirming.** Send live takes either the exact immutable generation explicitly reviewed and admitted under B-10/D-4 or any single document copied once into a sealed, length/digest-verified owned snapshot. General files require no archive conversion or library Keep. Use a safe bounded offered name, with `shared-file.bin` for missing or unsafe provider names. Confirm that exact name, byte count and route before code creation; provider metadata never supplies byte or path authority. Sending a raw saved page requires its separately labeled exact-byte review and required format/ownership admission, with scan status disclosed under B-10. The sender confirms content class, byte count and the chosen Direct or Tor route before creating a code. Changing bytes, selection, metadata or route invalidates the operation and requires fresh review and a new explicit start. Receive live starts only when the user enters a code, selects/confirms a route and presses Connect; opening the screen creates no network session. No contacts discovery, account, automatic code redemption, background autoaccept or idle transfer listener/daemon is introduced.

Use a fresh **numeric Wormhole nameplate followed by six generated PGP words**, separated by hyphens. The words use the existing cryptographically random generator, never a remembered/human-chosen password or a fixed test code; the nameplate is public and adds no secrecy. The six words provide 48 random password bits under the inspected generator, not a claimed security guarantee. The sender confirms that they are sharing the code privately with the intended friend; the receiver confirms that the entered code came from the intended sender. Any holder of the code may connect: it is not proof of a person's identity. No automatic posting, address-book transmission or default clipboard copy. Codes, plaintext, source URLs and filenames do not enter routine logs/analytics or persistent history. No code is reused after completion, rejection, failure, cancellation or expiry, and there is no automatic rejoin/retry under that code.

Require the existing PAKE/key confirmation before trusting session messages or proceeding with payload. A wrong code/key-confirmation failure ends the session; the app does not guess another password. One session admits one peer attempt; another attempt requires a fresh code and user start. Secret-code possession establishes this session, not real-world identity, source-platform authenticity or authorship. Do not label the peer as an authenticated sender. This flow requires no separate manual session-verifier comparison; an additional verifier is a future explicit choice, not implied by an available library callback. Two-word library defaults are not adopted implicitly.

**Offer and receipt.** Before accepting payload, show the peer's inert, bounded suggested filename and declared byte count as unverified offer information, with **Receive** and **Decline**. A filename, extension, MIME claim, source URL, author, date or metadata identifier never supplies a local path, content classification, provider authority, executable action or network destination. Store under generated app-owned identities. Decline sends the existing refusal where possible and retires the session; failure to notify the peer does not turn it into acceptance. Receive reserves the bounded owned budget before accepting. The offer screen is not content preview or scanner admission.

Use existing Magic Wormhole single-file file-v1 transport and cryptography, with explicit fixed mailbox/transit endpoints; no directory/ZIP mode, text-mode shortcut, replacement protocol or peer-selected relay is authorized. Admit a sole unambiguous file offer, declared integer size from zero through the captured effective local receive limit (the File limit for file-only receive, or `min(File limit, archive limit)` for specialized preview receive), and suggested filename at most 255 UTF-8 bytes with valid, display-safe text. Refuse malformed/ambiguous fields, conflicting offers, unsupported modes and over-limit values before acceptance/allocation. Enforce a 64 KiB mailbox frame ceiling, aggregate retained mailbox queues of 256 KiB/64 entries, at most eight transit abilities, 32 top-level hints and 32 hints per relay, bounded 255-byte hostnames/64-byte hint types and valid ports. No hint authorizes another destination. Transit records allow at most 64 KiB plaintext: the encrypted nonce-plus-authentication record length is 40–65,576 bytes, with a separate four-byte length prefix; validate before allocation, authenticate every record and enforce nonce order. Require exact announced payload length and authenticated ordered records on receipt. The receiver computes the transport bytes' SHA-256 and returns it in the existing file-v1 ACK; the sender must compare that digest with its own exact streamed bytes before reporting transport success. Premature termination, failed authentication, crossing-record surplus or invalid completion cannot create a successful receipt. No sender-announced source digest or final sender-to-receiver digest-success message is added; the receiver does not learn whether the sender accepted its ACK. File-v1 completes by acknowledgment, not by waiting for peer EOF; do not claim detection of every later record after the completion boundary. An empty transfer is transport-valid but cannot be a valid Selected-post package or raw archive.

Capture receive mode before connection. **Receive as a file, without preview** retains any exact bytes, including malformed specialized-looking data, as opaque after length/digest/close/retirement validation; it performs no parsing or preview. **Receive as a file, without preview** and sends use the captured local **File limit** (within supported formats and exact approved bytes for reviewed content). Specialized preview receive captures an effective capacity of `min(File limit, archive limit)` and applies the following strict classification: the current application retains its 16 MiB dormant archive ceiling, and under B-4's approved conditional large-archive profile (encoded MHT only, with no release authorization before qualification and activation of each level) the archive allowance may reach the 64 MiB recommended default after 64 MiB qualification and an explicit 128 MiB opt-in only after separate 128 MiB qualification. Selected-post v1 (`PURLPOST`) packages retain their strict 16 MiB ceiling, and standalone HTML, 2 MiB root HTML, pixel, item and existing decoder limits remain unchanged. Lowering the archive limit affects future intake and future connections only; it never changes an active transfer or deletes or hides previously supported kept content. Classify the exact received immutable bytes in owned quarantine, without launching a viewer, platform decoder, external application, archive extraction or network request. A `PURLPOST`-identified payload must pass every strict B-10 version/field/record/UTF-8/PNG/size/pixel limit; malformed, unsupported or ambiguous selected-post data is refused and cannot be relabeled opaque to bypass validation. A raw-page candidate must satisfy the supported B-4 archive/HTML bounds and required receipt admission. Filename/MIME hints alone cannot promote bytes into either class. Other bounded files remain **Opaque file**: no preview, extraction, installation, import or library Keep. Classification ambiguity and parser/admission failure are visible refusal states, not fallback to a website or looser parser.

**What completion means.** Distinguish “Transport acknowledged” from “Received locally”, “Admission complete” and “Kept”. Transport ACK confirms authenticated byte receipt at the transport boundary; it is not durable-storage proof, scanning success, user approval, Keep or permission to open content. The receiver reports Received locally only after exact immutable staging, verification of its staged length and SHA-256 against its own transport-byte receipt, and required successful close/commit writes have their owned receipt. This checks local byte preservation, rather than an unavailable peer-announced digest or proof that the sender accepted ACK. Later storage or admission failure is visible even if the sender has already received ACK. The sender's success text states that the peer acknowledged transport bytes and that this does not prove saving, scanning or Keep. This flow adds no invented scan/Keep acknowledgment to file-v1 and does not require scanning before its transport ACK.

Before native content preview, image decoding, Keep, Send or external publication,
require the applicable exact-byte format, bounds, immutable-storage and proven
renderer/worker-retirement validation. Malware scanning follows B-10's optional
policy; P-047/ClamAV/LibreAV remain deferred and do not block these workflows by their
absence. Show **Not scanned** when applicable. A future explicitly requested scan
cannot silently fail open or substitute a cloud service or platform revisit. This
policy removes only the mandatory antivirus dependency, not the other enablement gates.

After admission, show the complete native Selected-post preview or separate fixed-policy Raw-page preview, with **Keep** and **Delete** on that exact decision. Neither receiving nor ACK creates a library item. Keep follows D-4's complete, immutable, atomic, one-decision publication; Delete follows its invalidation and owned retirement/cleanup rules. No automatic opening/import, platform visit, URL linkification, external intent or timeout Keep occurs. Later deliberate Links actions remain subject to B-4 and the selected-post preview remains inert. Opaque bytes offer Delete, explicitly confirmed **Send live** of the same sealed bytes, and a separately explicit **Save to Downloads** action: after required byte-preservation/storage admission and an explicit warning when **Not scanned**, copy to a user-selected new destination, without overwrite or private-library Keep. Do not automatically open or install the external copy; another application may process malicious content if the user later opens it. Cancellation returns to the same owned pending decision; partial write/failed close is reported and never represented as a successful save.

**Lifetime and ownership.** Apply an absolute transport-session deadline as follows: for the sender, based on actual payload size starting at sender code creation, allow two hours when actual size is above 16 MiB and five minutes otherwise (16 MiB or less); for the receiver, selected at receiver Connect before the offer size is known, allow two hours for file-only receive or when captured specialized preview receive capacity is above 16 MiB, and five minutes otherwise (including specialized preview receive at or below 16 MiB, such as the current 16 MiB dormant ceiling). Preserve the 60-second no-progress I/O (idle) deadline and at most 60 seconds for the offer decision, all within the absolute deadline. Display expiry and Cancel throughout waiting/transfer; these are selected product limits, not inferred host timings. Expiry, Cancel, back/explicit exit, peer decline, route loss or connection failure fences publication, closes admitted connections and requests owned worker retirement without fallback, automatic retry, resend, platform capture or provider replay. Already delivered bytes cannot be retracted. Rotation retains only the same process-owned decision/operation; owner-process loss never resumes it automatically. After receipt, transport retires while the pending local decision remains governed by D-4; no transport connection waits for Keep or scanning.

Allow one active live operation, with all its stages/copies/scratch reserved and charged under D-4's no-backup owned journal and worker incarnation/generation authority. The persistent **File limit** is configurable from 1–2047 MiB, with 128 MiB recommended by default; it applies to the next source preparation or connection and never changes an existing operation. The current implementation guard is 2,147,483,647 bytes to preserve 32-bit dependency byte-count fields, not a Magic Wormhole protocol maximum. Refuse sends above the captured limit before code creation and payload acceptance above the effective receive limit. Show a clear over-limit offer explanation with Decline; changing limit/mode requires a new connection. Preserve a conservative disk-space check before source reservation/payload acceptance. Journal v12 uses an 8 GiB aggregate transfer accounting budget covering payload/copies/IPC and fixed 128 MiB native working allowance, including a 64 MiB Java metadata allowance; these are cumulative accounting budgets, not allocated heaps or measurements. Ordinary archive/package/preview work retains 16 MiB per item and 64 MiB ordinary pending aggregate accounting in the current dormant application; under the approved conditional large-archive profile (applicable to encoded MHT only, after qualification and activation of each level, with no release authorization), encoded MHT archive/preview work may reach the 64 MiB recommended default or 128 MiB explicit opt-in using D-4's separate 256 MiB temporary archive disk allowance inside existing overall limits, while Selected-post v1 packages remain 16 MiB and HTML, pixel, item and existing decoder limits remain unchanged. Old journal versions retain their original recovery bounds; recovery grants no replay or new transfer authority. D-4's 256 MiB/128-item kept library cap, 8 MiB thumbnail cache, lowering-affects-future-intake-only rule and deletion-pending accounting remain unchanged. Timeout, unlink, callback or owner death alone cannot release quotas or authorize replacement workers: require actual retirement/reconciliation or retain reservation, report recovery blocked and refuse replacement. Admission failure never silently evicts kept or pending decisions. No separate idle transfer service remains after retirement; the existing independently owned Tor service lifetime is unchanged.

**Routing and enablement.** Capture immutable route choice, endpoint policy and, for Tor, the exact ready native generation/lease for the whole operation. Route loss/disable/restart cancels that operation; retry requires explicit new confirmation. Both directions are relay-only: no interface discovery, direct listener, LAN/STUN/IP advertisement, peer-direct attempt or fallback; ignore/refuse foreign destinations. Tor operations use only the captured ready SOCKS route, passing approved hostnames without local resolution at that seam; unavailable Tor fails closed. Direct uses only explicitly approved fixed relay endpoints and does not imply anonymity. The server settings below supply the endpoint policy; trust, availability and all other enabling evidence still require verification. No pURL application backend is created. Do not promise an anonymous transfer or all-process DNS containment: Android/native Tor generation enforcement and resolver observations remain required, and existing Tor/WebView DNS measurements cannot be erased by this proposal.

**Sharing servers.** Use **Official Magic Wormhole servers** as the default relay configuration:
mailbox `wss://relay.magic-wormhole.io/v1` (port443) and file relay
`transit.magic-wormhole.io:4001`. Label their operator as Magic Wormhole; do not
imply that pURL operates, authenticates a friend's identity through, or guarantees
the availability/retention of those services. Keep the existing metadata/privacy
disclosure. Their use remains subject to the implementation gates below.

Provide an advanced **Sharing servers** setting with the official defaults and a
**Custom servers** choice. Custom configuration has two explicit fields: mailbox
WSS URL (including its optional port and absolute path), and file-relay host plus
port. Explain the different roles. A single generic “server” field must not
silently derive or substitute either address. Display every effective address
and port before Save and on the route/content confirmation for Send or Connect.
Offer an explicit Restore official defaults action.

For Custom servers, explain that sender and receiver must independently configure
the same mailbox and matching file relay before entering the code. The Wormhole
code contains no server settings. Never infer or automatically adopt configuration
from a code or peer message; mismatched configurations fail within the existing
deadlines and never trigger server discovery or fallback.

Validate locally before atomically saving the pair through SharedPreferencesUtils.
Opening settings, editing, Save and Restore create no network operation, DNS query,
router start or code. Invalid/partial configuration leaves the previous saved pair
unchanged and shows the field-specific error; there is no silent default fallback.
Use all shipped locales and accessible, large-text controls. These are network
configuration values, not bookmark records; saving them never edits saved URLs.

Mailbox URLs must be bounded to2048 UTF-8 bytes and use WSS, a syntactically valid
nonempty host, optional numeric port1–65535 and an absolute path (default `/v1`
when absent). Reject credentials/userinfo, query, fragment, whitespace/control
characters, ambiguous host syntax and IPv6 zone identifiers. File-relay hosts are
bounded to255 UTF-8 bytes with an explicit numeric port1–65535 and the same host
admission. Accept ordinary DNS names, valid IPv4/IPv6 literals, and valid public
v3 onion hosts under the existing route classifier; do not perform resolution or
claim a syntactically valid address is reachable. I2P addresses are unavailable
for this Direct/Tor delivery flow. An onion endpoint requires Tor and is refused
before connection on Direct. Show the actual parsed host/port, using an unambiguous
ASCII host representation, before saving and starting.

Both default and custom mailboxes require TLS1.2 or later with certificate chain,
validity and hostname verification against Android system trust, including disabled
system-anchor semantics. No user/custom/test CA, insecure verification, plaintext
WS downgrade or leaf/SPKI pin is introduced. Explain that self-hosting therefore
requires an appropriately trusted certificate; a self-signed certificate is not
implicitly accepted. The file relay remains raw TCP with the existing end-to-end
authenticated encrypted file protocol; disclose that it has no outer TLS or relay
certificate. No new protocol or replacement cryptography is selected.

At explicit Send/Connect, capture one immutable configuration containing BOTH
exact endpoints and the selected route/native lease, and confirm it to the user.
No endpoint from a peer's offer or hints can override it. Refuse redirects and
foreign destinations; retain all existing no-direct-fallback and cancellation
rules. Settings changes apply only to future explicit operations. A current
operation continues displaying/using its captured pair until it completes,
cancels or expires; editing settings never migrates, reconnects or replays it.
No automatic alternative relay, retry, discovery, connectivity probe or idle
listener is added. Coming back after process loss never resumes a transfer.

This amendment enables no user-content flow by itself. Android trust, public
service interoperability, actual Direct/Tor routing and lifetime/storage/resource
evidence and compatibility remain required. ClamAV/LibreAV are deferred optional
work under B-10. A missing required non-scanner gate keeps the affected flow visibly
unavailable; custom configuration supplies no validation bypass or safety guarantee.

Enable this flow only after the remaining Android Java/native/API30/current-Android/ABI/page-size and lifecycle/resource evidence; owned immutable source/staging/local receipt and provider retirement; route/TLS/operator/native Tor/DNS and outstanding adverse-transfer evidence; and required validation/publication admission. Scanning is optional under B-10. Host approvals are insufficient. A missing prerequisite leaves the affected new flow visibly unavailable; it does not replace the requested Selected-post capability with a weaker opaque-download-only feature.

### B-12 Embedded I2P lifetime, resource and naming

**Lifetime.** One generation owns one router, internal streaming manager/session
and broker in a non-exported private pURL process. This is a lifetime boundary,
not a storage/network sandbox. Start follows explicit confirmed Visit; no boot
receiver, idle listener, automatic restart or background service is introduced.
Initial operation is foreground-only and unmetered-only. System-reported loss of
unmetered usable connectivity, network replacement, user Stop, last I2P session
exit, or genuine app backgrounding closes admission and ends the generation.
Configuration recreation may retain the process-local session for at most ten
seconds to reattach; while unowned, no new destination work is admitted. Returning
after backgrounding, deadline expiry or owner loss requires fresh explicit Start
and Load. Multiple compatible visible owners share the generation; Stop explains
that all their I2P work will end. An incompatible native lease is refused before
starting a new generation for that visit.

Before Open, explain: “I2P uses network data and battery while connecting and browsing. This first version requires an unmetered network and stays active only while pURL is in the foreground. Leaving pURL, locking the device, losing the required network or changing networks ends the session. Coming back requires Start and then Load again.” Detect genuine application foreground ownership rather than treating an Activity pause, an in-app consent dialog or ordinary configuration change as backgrounding. Check conditions and incompatible lease conflicts before starting the router. If unavailable, explain the specific condition without starting or polling automatic recovery.

Stop interrupts active streams and peer participation by private worker
self-retirement. It does not promise graceful router shutdown or completion of
sent data. The parent never kills a remembered PID. Show Stopping until matched
Binder death and identity-specific process retirement are observed, and applicable
broker/proxy barriers finish. No replacement generation, cleanup or new route is
admitted from an acknowledgement alone. Missing/ambiguous retirement or failed
proxy clearing leaves I2P visibly blocked. Parent loss and independent deadlines
must fence/retire the worker without a retained auto-create binding or restart intent.

**Status.** Show an in-app I2P status strip with a symbol and text as well as color. Red with “I2P off” means the owned generation has actually retired and relevant route barriers have completed. Amber with “Connecting” means preparation is active; amber with “Stopping” means admission is closed but retirement or clearing is still pending. Green with “I2P route ready” requires this viewer's exact current router/client generation, supported effective transport/tunnels and a matching native lease. A router that is ready while this viewer lacks a lease is not green; show “Preparing viewer” or the specific conflict. Loss of readiness immediately revokes the usable status and admission.

Distinguish “Connection failed”, “Stopped: network changed”, “Stopped: app left foreground”, “Session limit reached” and “Recovery blocked” from ordinary Off. Never show Off or offer replacement Start while retirement is ambiguous. Stopping remains amber until proof arrives; on a retirement/clear failure show amber warning “Recovery blocked — stop not confirmed”, with the applicable recovery explanation. Acknowledgement, timeout or a closed screen alone is not proof of Stop.

Page loading and page errors are separate from route readiness. Green means the controlled route is usable, not that the destination resolved, responded, is authentic or that all browser traffic is anonymous. A failed site can leave the route ready and show “Page failed” beside it. Preserve the persistent accurate privacy limitation notice and per-viewer script/form consent.

Use accessible state names, distinct icons, adequate contrast and non-color cues; support large text and all shipped locales. Announce meaningful state changes without moving focus or announcing an elapsed counter every second. Controls remain reachable while waiting. Show detailed router state and remaining resource limits on demand. The strip is inside pURL, not a new persistent background service or operating-system notification requirement.

**Bounds.** **Responsive startup and deadlines.** Start returns control immediately. Show the current observed stage and elapsed attempt time, with Cancel always available. After 60 seconds without usable viewer readiness, add “I2P is still connecting. You can cancel at any time.” For an eligible confirmed I2P Connect and open action under B-1, the initial GET may dispatch only before 120 seconds have elapsed from accepting that confirmation and once this viewer has reached full current readiness. At 120 seconds discard any undelivered initial authorization. For either Start choice, after 120 seconds without usable readiness, explain “Connecting is taking longer. We’ll keep trying; when ready, choose Load to open the page.” The same authorized route attempt may continue preparing an empty route under its existing startup ceiling. A later successful preparation offers a separate explicit Load. Ten minutes from confirmed Start is the provisional hard startup ceiling, not an expected duration or ETA. Earlier definitive failure ends the attempt immediately. At the ceiling, close admission and show the timeout reason while retiring the generation. Cancel follows the same retirement barriers. Retry is available only after verified retirement and applicable proxy clearing; it prepares an empty route. A separate explicit Load authorizes a fresh GET. No timer, retry, return to the app or connectivity change resends a page or form.

While checking local identity and addresses before network startup, show Preparing I2P. At 60 seconds show Still preparing I2P and say the check is still running and can be cancelled. At 120 seconds explain that automatic opening has expired if applicable and that Load will be needed. Show connecting messages only once network startup begins. All deadlines still run from confirmation.

Display only observed stages, such as verifying bootstrap, connecting the client, establishing tunnels, or preparing this viewer's route. Use indeterminate activity when no measurable progress is available. Do not invent percentages, speed estimates or time remaining to readiness. The hard deadline may be shown explicitly as an attempt limit in details. Startup expiry covers the combined preparation needed for this viewer; independent stage deadlines must fit within it rather than accumulate beyond it.

The initial usable-session ceiling is thirty minutes from the first full viewer-route readiness, with a separate absolute generation ceiling of forty minutes from confirmed Start. Neither timer resets on loads, additional owners, readiness loss, or reconnect attempts. The earlier byte/resource/lifetime refusal still applies. Show the earlier applicable remaining session time, a notice five minutes before expiry and a final one-minute notice. At expiry close admission and retire; never restart or replay automatically. Stop remains available throughout.

Thirty-second lookup and connect limits, sixty seconds without stream progress, fifteen minutes of connection-active lifetime, sixteen occupied connection slots, 16 KiB relay buffers per direction, 64 KiB/s per router direction and a 256 MiB combined router/reseed traffic budget are provisional first-version resource policies. Connection-active lifetime is elapsed time since the broker accepted the connection; debugger inspection does not stop this clock. Report the specific limiting condition on refusal or cancellation; never imply the destination is unsafe or the whole route failed solely because one request expired. Pending or blocked acquisitions and paused connections count against the same bounded physical connection capacity. Resource refusal has no unbounded queue, automatic resend or fallback.

For I2P requests, debugger eligibility is fixed at request admission, before the first debugger checkpoint, for both main-frame navigations and subresources. Admission captures an immutable identity for the current enabled debugger epoch, or an ineligible state. Enabling debugging creates a new epoch and affects future admissions only: already-admitted ineligible requests continue without entering a later pre-send or response-side pause. Explain this behavior when enabling I2P debugging; enabling does not reload, open another viewer or replay a request. Debug-off and RUN revoke the current epoch and release its existing waits under the normal continuation rules, without replay. A later enable cannot revive an older request's eligibility. STEP continues the selected oldest pause while preserving that epoch's eligibility for later checkpoints; DROP cancels the selected paused work. Validate current epoch and work ownership atomically with pause admission. Redirects, body transfer and retained-response handoff retain the original request's identity; a response, destination change or callback cannot mint new eligibility. Direct and Tor debugger behavior is unchanged.

Debug-eligible intercepted I2P requests use the selected published OkHttp client with its ordinary shared connection pool and HTTP/1.1 and HTTP/2 negotiation. Eligibility and continuation follow the preceding admission-epoch rules. Debugging grants no route, readiness, additional consent or fallback authority. Native form forwarding retains its explicit consent and pre-send checkpoints; it gains no invented intercepted response. Direct/Tor behavior is unchanged.

Admit at most sixteen debug-eligible logical I2P request handles across the generation. Reserve before a held checkpoint or extra request-owned allocation. Include blocked and cleaning-up app-owned work; refuse at capacity without an unbounded queue. Retain each charge until its owned Calls, bodies, waits and required app-owned cleanup have actually disposed. Shared client/connection resources retain their original library ownership; releasing a logical handle does not claim their retirement. The unchanged sixteen physical connection slots, relay buffers, rate/byte and generation limits remain independent. This debugger uses ordinary published-client buffering and supplies no additional complete per-Call/aggregate internal-library or heap admission guarantee.

Inspection leaves the original connection inactivity/active clocks and all session/generation/lifetime limits running. It requires no private per-Call pool, exclusive stream/exchange pause receipt or pause-clock exemption. Show a warning and live remaining time from actual current worker connection deadlines and existing session/generation deadlines, including time elapsed before the pause. Label the earliest applicable pURL limit. Explain that other traffic can refresh shared connection inactivity, and the server/network can close earlier. Before connection acquisition show Not connected with session time. Never substitute a nominal full timeout for an unknown/stale/ambiguous remaining interval. Require valid applicable observations before an I2P response inspection pause; otherwise refuse that response with the specific unavailable-time explanation. Emphasize the final fifteen seconds with accessible localized feedback.

The debugger never sends/continues work merely because time elapsed. Actual transport failure/expiry or existing ownership/generation invalidation may cancel inspected work, with its visible reason. STEP after transport expiry may fail; it never reconnects or resends. STEP, DROP, RUN and debug off retain their explicit meanings, including that response-side DROP cannot undo an already-sent request. Preserve all Stop/network/foreground/parent-loss and full worker/native/proxy retirement barriers, with no automatic restart, route fallback, navigation/form replay or extension of existing generation walls.

Reading a displayed static page is not stream inactivity. These transport limits do not close a displayed page solely because the user is reading it. Admit at most sixteen simultaneous connections, with at most 16 KiB
relay buffers per direction per connection; blocked operations retain their
occupied slot. Select pure-Java crypto initially, TCP peer transport, no UDP/UPnP,
no floodfill and no transit participating tunnels. Require supported configuration
and effective runtime checks for these refusals. Propose 64 KiB/s inbound and
64 KiB/s outbound router bandwidth limits and a 256 MiB aggregate receive+send
generation budget, counting peer/reseed activity as well as application bytes.
These are proposed ceilings, not measured power/performance or anonymity guarantees.
Actual limited overshoot of an independently observed byte fence must be measured
and disclosed before accepting its implementation; it must not be presented as a
perfect instantaneous byte limit. If reliable observation/enforcement is unsupported,
keep the dependent flow unavailable and propose a revised explicit limit contract.
Metered/background modes and native acceleration are deferred separate choices.

**Bootstrap and state.** Adopt only frozen reviewed artifacts/assets, a supported
signed reseed importer, explicit trusted HTTPS reseed endpoint/signer policy and
normal TLS validation, with bounded owned staging. No HTTP/unsigned bootstrap,
automatic endpoint substitution, address subscription or auxiliary applications.
The initial endpoint/signer candidate is the exact StormyCloud pair proved by the
diagnostic; production freshness, maintenance/update and refusal checks remain
required. A stale, inaccessible or rejected bootstrap fails visibly with explicit
later Retry. It does not widen trust or silently select another operator.

App-owned router identity and configuration, trusted naming mappings and last
accepted naming generation are persistent authoritative state. Preserve them
through Stop/restart; never silently regenerate/delete them to recover. Netdb,
peer profiles and other upstream working caches may lose recent updates on
abrupt Stop, and may be rebuilt only after verified old-generation retirement
using supported cache-recovery behavior. A corrupt/ambiguous authoritative record
or unsafe cache shape blocks Start with visible recovery explanation; resetting
identity or trusted mappings requires a separate explicit user choice. Actual
interrupted upstream writes and restart/state admission must be verified before
persistent reuse; temporary diagnostic epoch deletion is not that evidence.

**Naming and bookmarks.** Standard b32 uses the supported bounded I2P session
lookup and requires equality with the locally decoded hash before connect.
Readable names require an app-owned explicitly accepted mapping to a full public
Destination; no ordinary DNS, jump service, address-helper or subscription trust.

On an explicit visit to a supported full .b32.i2p address, before the first Start confirmation, pURL automatically establishes empty naming generation 1 only when storage is positively NEVER_INITIALIZED. Only the still-current explicit visit may admit this automatic write. Manual setup in I2P addresses explains that the empty local list trusts no name and makes no connection, and requires explicit acceptance of that exact empty candidate. Cancellation or loss of the initiating owner before admission commits nothing. Both paths require authenticated retirement of any old I2P ownership before mutation. Under the exclusive writer, recheck NEVER_INITIALIZED and atomically commit only empty generation 1 once. Never reset, replace or delete existing or damaged state. Do not retry or rebase a stale or uncertain write automatically. Continue only after actual writer release and either durable commit or an explicit authoritative refresh proving current PRESENT state. Setup grants no identity, trust, connection or routing permission. Discard prior authorization and require fresh explicit confirmation under B-1, preserving all identity, network, timing, eligibility and Load rules. Recreation, process restart, background return and recovery never initiate setup or replay a visit. Closing after admission does not undo or repeat the write. Readable names still require individually accepted mappings.

Provide a local Add mapping screen showing exact ASCII name, full Destination,
derived standard b32/fingerprint and user-entered provenance. A pasted mapping is
unauthenticated input until explicitly accepted. Replace shows old/new identities
and requires explicit confirmation; delete is explicit. Use immutable mapping
generations and atomic bounded storage: at most 1,024 mappings, 8 KiB UTF-8 supplied
Destination text and 4 KiB provenance per entry, with strict supported Destination
decoding. Invalid/duplicate/conflicting input leaves the previous mapping intact.
No implicit subdomain inheritance or b32-looking-name override is allowed.
A readable name without an explicitly accepted local mapping fails locally before starting a router; an explicitly initialized empty generation supplies no readable-name trust. Mapping change invalidates
the old I2P route generation and requires fresh explicit loading. Bulk naming
subscription/import and private/extended destination support remain deferred.

Bookmark names/topics/descriptions are not naming trust. Bookmark URL strings,
schema 1, exact URL primary key, atomic edit/conflict handling and version-1 transfer
fields stay unchanged; route is derived from the visible host at Visit time.
Bookmark import does not import or replace naming mappings. An unknown/unsupported
I2P URL may still be saved/copied/exported under existing local validation; Visit
explains the missing capability or mapping without rewriting/deleting the record.

**Enablement.** Require actual composed production checks for b32 and trusted
readable names, HTTP and HTTPS, both adapter and native transport, refusal/no
fallback, lifetime/Stop/retirement and persistent recovery, ordinary Tor/Direct
preservation, localized UI/consent reachability and resource measurement. Prove
API30/current Android and actual supported ABIs/page sizes before claiming them;
diagnostic API36/x86_64/4KiB success is insufficient. Distribution separately
requires source/artifact/notice/license admission. Archive I2P extensions have
their own B-4 gates. Existing selected-post and live-delivery gates, plus any future explicitly requested
scanner admission, remain independent; this amendment does not enable them or waive their admission rules.

### B-13 Shared viewer route and network status

Every in-app online viewer names its fixed selected route — Direct, Tor, I2P or Nym — with accessible text and symbols. This is a status display, not a route switch: changing preferences does not mutate an existing viewer's route. Explain that a Direct viewer uses the app’s ordinary network route, which may include a system VPN. External-browser visits remain outside this viewer status and pURL's traffic controls.

**Direct / clearnet presentation.** The compact Direct display has three checks: **VPN**, **DNS leak**, and **WebRTC leak**, each with a short text result and distinct accessible symbol. VPN is a passive Android observation; DNS leak and WebRTC leak initially both show **Not tested**. Do not present a combined green “Protected” result or a shield implying that these checks establish safety or anonymity. The collapsed Direct UI has no routine connection/bootstrap steps or Preparing/Ready/Ending sequence. Details may explain existing route admission, without creating a new readiness state machine or a mandatory Prepare step for ordinary Direct visits.

Direct still requires the current viewer's matching native route lease and all existing admission conditions before loading. If that lease fails, is incompatible, stale or quarantined, show the actual blocking reason clearly in the compact display, beside the checks; the three check results never substitute for admission or conceal refusal. A VPN observation or a loaded page cannot authorize a request. No fallback, route change or replay follows from a status update or refusal.

**Tor / I2P presentation.** Connection/bootstrap preparation belongs primarily to these routes. Their compact display names the route and its actual observed stage or state, such as Connecting, Preparing viewer route, Ready, Stopping or Blocked, with the specific applicable reason. Use icon and text as well as optional color. Green Ready requires the current viewer's matching native lease and all route conditions: the exact current verified Tor generation, or the I2P router/internal-client generation and supported effective transport/tunnels. A ready router without this viewer's lease is not Ready. Show indeterminate activity where progress cannot be measured; do not invent percentages or an ETA.

Amber distinguishes preparation from retirement in progress. Blocked identifies refusal, failure or ambiguous retirement/clearing. Tor viewer closure does not imply its process-lifetime service stopped. I2P Off requires verified generation retirement and relevant proxy barriers under B-12; acknowledgement, timeout or screen closure alone is insufficient. The three network checks remain available in Details for Tor/I2P with their actual scope, without replacing route stages or claiming engine readiness proves leak containment.

**Page and controls.** Independently show Not loaded, Loading, Loaded or Page failed, with applicable HTTP/TLS/request errors. A destination failure does not alone mark a healthy route failed. Retain accurate privacy limitations and existing script/form consent beside controls. Direct retains Load and Details; offer Retry for an actual recoverable admission failure rather than imposing a routine connection wizard. Tor/I2P retain applicable Prepare/Retry, Load, Cancel and route-specific Stop controls in consistent reachable locations. Prepare/Retry makes only an empty route usable; explicit Load authorizes a fresh GET. The optional confirmed Connect and open action in B-1 applies only to its eligible first I2P or Nym attempt. Cancel never replays. Distinguish Stop loading/Close viewer from engine shutdown; I2P Stop explains that it ends all owners of the generation and remains pending until proved retirement.

Network callbacks and status transitions never start/restart a router, switch routes, replay a page/form or accept script consent. They consume existing authoritative admission/lifetime state. I2P's foreground/unmetered/network-replacement policy does not become a Tor or Direct lifetime rule. Use consistent symbol meanings and text hierarchy, adequate touch targets, all shipped locales and large-text layouts. Announce meaningful changes once without stealing focus, relying only on color or repeatedly reading elapsed time. Details expose observations, route-specific stages, limits and limitations; every actual blocking reason and page failure remains visible in compact mode.

**VPN check: passive observation.** When current app-default-network capabilities report VPN transport, the compact label says “VPN reported”; when complete current capabilities report none, it says “No VPN reported”. Details qualify both as “on pURL's default network”. With no default network, show “No default network”; pending, unavailable or stale information remains “VPN unknown”, never “VPN off”. pURL neither supplies nor controls a VPN.

Explain: “Android network observation only. This does not verify that every pURL connection uses the VPN, its split-tunnel rules, DNS handling, kill switch, other apps, or anonymity.” Do not infer Tor-over-VPN/I2P-over-VPN, a provider, country or exit address. Fence callbacks by the current network and lifecycle identity; network replacement invalidates old observations and delayed callbacks cannot restore them. The check creates no connection, grants no route readiness and relaxes no refusal rule.

**DNS leak and WebRTC leak checks.** Initially both remain “Not tested”, with Details explaining “Active leak tests are not available in this version”. Supported system-reported DNS/Private DNS configuration and page-level WebRTC controls may be shown separately as configuration/control observations. Missing information is Unknown, not Off or Safe. Preserve accurate historical DNS-hint and WebRTC limitations with their observed engine/path scope; they are not live tests of this device/session. A VPN badge, encrypted DNS, page success, route readiness, scripts off, removed WebRTC APIs, no ICE candidates or equality of reported addresses cannot promote a leak check to Passed or “No leaks”.

Active DNS or WebRTC tests are separate capabilities, unavailable until explicit agreement establishes operators/endpoints, data disclosed and retained, tested route and mechanisms, result interpretation, cancellation and mechanism feasibility. This presentation selects no endpoint, operator or probe. Any later approved test needs separate disclosure and explicit Run test; opening status/Details, starting a route or changing a VPN runs no active probe. No hidden-network destination is sent to ordinary DNS for testing. Do not enable page scripts, grant permissions or alter existing WebRTC/script consent to obtain a result.

A future result identifies only the actually exercised route/mechanism, timestamp and applicable route/network generation. Network/VPN/route change marks it stale. A blocked or unexercised mechanism, including a script-disabled or candidate-free WebRTC attempt, yields Inconclusive or Unavailable as applicable, not “No leaks”. Address equality or VPN presence alone does not identify DNS handling or WebRTC transport coverage. No result claims leak freedom for all pURL/WebView mechanisms, the VPN, other apps or the device.

**Enablement.** Require controlled presentation checks for Direct's three initial results and absence of routine stages, visible Direct lease refusal, truthful Tor/I2P observed stages, stale callbacks/network replacement, VPN/non-VPN/no-default/unknown states, absent test mechanisms, localized/large-text accessible controls, page failure with a ready route, I2P retirement ambiguity and Tor viewer closure while its service stays alive. The display consumes existing authoritative route/engine state; it cannot grant admission or own a second readiness state machine. UI checks establish no VPN traffic coverage, DNS containment or WebRTC leak guarantee. Active-test feasibility and validation remain separately gated.

Show Nym and its observed state using the existing route and separate page
status rules. Ready requires the present viewer's matching native lease and
original verified Nym generation.
Require explicit Load or the still-current, explicitly confirmed one-use
Connect and open grant in B-1 before destination queries or traffic. Both
require the original worker’s Load acknowledgement and activation on the
matching renderer. Plain Start requires a separate Load. The combined grant
expires if the original Nym startup or Load acknowledgement times out.
Show actual refusal and retirement state.
Show unavailable when qualification for the selected B-1 resolution mode
is missing and blocked when worker termination or proxy retirement is
unconfirmed. For pURL-managed resolution, identify the resolver and disclose
that the public requester is trusted to honor the numeric target. Keep the
existing DNS-hint and other platform-traffic limitations visible.
Closing the viewer requests retirement. Report completion after its resources
and required proxy barriers retire.

Before Start and in route details, explain that Nym can use data while a page
is idle, that browser DNS hints have used the system resolver in the prototype,
and that routing of Safe Browsing and other platform traffic has not been
established. Preserve the passive VPN observation and the Not tested status
for live DNS/WebRTC checks. A ready route or successful page does not establish
complete DNS containment or anonymity. pURL never changes other apps'
ordinary routing. The tested SDK's local listener permits deliberate use by
a peer app. Exclusive listener access is outside this first-release promise.

**Nym release qualification.** Admit Nym browsing on any supported Android 11+
(API 30+) configuration in an ordinary non-debuggable release that packages a
compatible Nym native library and its dependencies for the running process ABI
(all supported app ABIs: 64-bit `arm64-v8a` and `x86_64` on 4 KiB or 16 KiB
page sizes, and 32-bit `armeabi-v7a` on 4 KiB page sizes), subject to the
runtime WebView capability checks and optional provider exclusions below.
Record the directly exercised Android versions, devices or emulators, process
ABIs, page sizes, shipped native stack and any known exclusions in the release
qualification record. Preserve other eligible routes and explain why Nym is
unavailable when platform, packaged-library or provider requirements are not
met.

Qualify representative configurations for each shipped native implementation
with real Nym traffic, refusal, Stop and recovery, cross-process logging and
compatibility checks. Record which hardware and emulator cells were exercised
directly and note unexercised cells honestly. Carry forward evidence while the
relevant implementation, build inputs and platform behavior remain equivalent;
repeat affected checks when that basis changes. Exclude known incompatible
provider builds via the release denylist rather than gating supported Android
versions, page sizes or WebView builds behind hard-coded allowlists.

Qualify Android-selected WebView providers by runtime capability across updates
and package replacements. Verify update behavior with a signed, in-place
provider update on the same pURL installation. Emulator evidence may cover
viewer startup, capability rechecking and protected proxy traffic. Record full
Nym route evidence separately.

Before Start, require successful initialization of the Android-selected WebView
and a positive `PROXY_OVERRIDE` capability check. Apply the same process-local
provider-keyed check discipline to `DOCUMENT_START_SCRIPT` when evaluating Nym
script networking. Reuse each result in the current app process only for the
same provider package, version and update time. Discard it when the provider
changes or its identity becomes unavailable. Refuse an inconclusive check and
allow a fresh attempt. Apply known release exclusions even when the provider
reports support.

Start requires explicit confirmation, an eligible destination, current
requester and resolution authority, a foreground viewer on a validated,
unmetered and unsuspended default network, and an available worker and proxy
reservation. Report Ready only after verifying the current worker and listener,
successful proxy application, and the viewer’s matching renderer lease.
Before destination queries or traffic, require either explicit Load or B-1’s
still-current, explicitly confirmed one-use Connect and open grant. Both
require the original worker’s Load acknowledgement and activation on the
matching renderer. On failure, close
admission without fallback or replay and explain the reason.

Gate native Forms and script networking by runtime capability while preserving
their separate B-3 consent and renderer controls. Consented scripts-off native
Forms require basic Nym admission (`PROXY_OVERRIDE` and no provider exclusion).
Consented script networking additionally requires runtime `DOCUMENT_START_SCRIPT`
support for document-start WebRTC removal; without it, scripts stay off while
eligible basic browsing and consented scripts-off native Forms remain available.
Runtime capability checks do not establish TLS, downgrade or certificate
handling on unexercised providers; back them with representative verification
and exclude known incompatible builds via the denylist. Preserve existing
debugger and archive requirements and publish the scoped DNS, idle-data and
battery evidence.

## Saved data and presentation

### D-1 Data preservation

Schema changes must preserve existing saved links through a versioned, tested
migration. A schema mismatch must not silently erase the address book. Unsupported
databases remain intact with a visible failure; an unavailable database must not
be shown as an empty book or a successful save/delete. Failed saves preserve the
editable draft.

### D-2 Bookmark editing

Saving edits updates the original bookmark. Changing its URL replaces the old
URL and stores the edited fields in one atomic operation. If the destination URL
belongs to another bookmark, or a new bookmark uses an existing URL, saving makes
no changes and shows a conflict while preserving the editable draft. A missing
original bookmark is reported rather than silently recreated. The bookmark
editor's Copy and Visit actions use the validated visible URL without saving;
copying does not fetch it, and visiting requires a separate explicit opening
action. Draft fields and original edit identity survive Activity recreation.

URL validation requires an HTTP(S) destination with a host; entered URL identity
is preserved without automatic cleaning or normalization. Save still requires
a bookmark name; Copy/Visit validate only the URL. Existing mode and storage
action availability is retained, with one presentation exception: while the URL
is non-empty and rejected by the existing URL validation, Clear (B) disables
Save, Visit and Copy, and Zorro (E) disables Save while Visit and Copy remain
actionable and report the validation refusal. These disabled commands could only
refuse. Field errors and the reason for a disabled command stay readable and
accessible; Clear's Add-mode reason names only Save. An empty URL keeps the
press-time required-field errors, and a missing name alone never disables Copy or
Visit for a valid URL. While a non-empty invalid URL disables Save, name-required
feedback from a new Save activation may be deferred until the URL is valid and
Save is activated. Validation, URL identity, atomic storage, draft retention and
route ownership are unchanged. Save updates the existing last-save timestamp only
on success.

New or changed Saved URLs are limited to 2,048 UTF-8 bytes on Save only. At the limit, indicate the URL still fits. Above it, explain why Save is refused and retain the full draft. Preserve existing links, Copy, Visit and backup compatibility. Warn about a blocked backup only above D-3’s 16,384-byte URL limit.

Require a nonblank name on creation or name change. Limit new or changed names to 200 characters and topics to 60 characters, counting Unicode code points. Preserve longer saved names and topics behind bounded previews until explicitly replaced. Limit new or changed notes to 2,048 UTF‑8 bytes. Reject an edit or paste that would exceed the limit before replacing the current text. Explain the limit without truncating the draft. Preserve existing longer notes and allow shortening them in steps. Keep D‑3 backup and import compatibility unchanged. Refuse an invalid save without losing the draft. Preserve unchanged legacy fields and identify any that prevent full export.

Derive hidden-network Visit routing from the visible validated URL host without
changing its saved identity. Saving/importing/copying bookmark URLs remains local
and does not start a router. Preserve schema, transfer version, exact fields,
atomic edit/conflict semantics and unsupported saved URLs. Unsupported Visit fails
visibly without deleting or rewriting the record.

Show Web, Onion service or I2P · Eepsite from the bookmark's actual parsed URL
hostname; invalid or unsupported destinations remain visibly unsupported. Recompute
the label from the visible edited URL without network I/O. A hostname embedded in
display text, credentials, path, query or fragment cannot determine its category.
Web retains the ordinary selected Direct/Tor preference; Onion/I2P require their
dedicated route and applicable explicit startup confirmation under B-1/B-12.
Labels supply no consent, trusted naming mapping or route authority. This feature
adds no remembered setup, bookmark schema fields or transfer-format changes.

### D-3 Local bookmark export and import

The address book offers explicit Export all bookmarks and Import actions through
the system document picker, requesting locally available storage. pURL makes no
network requests, opens no bookmarked destinations, and adds no synchronization
service for these actions. A selected document provider remains outside pURL's
network control; this is not an all-process offline guarantee.

By default, export produces version-1 `purl-address-book` UTF-8 JSON containing every saved
record's exact URL, name, optional topic and description, and signed 64-bit
millisecond timestamp. It preserves Unicode, null versus empty optional values,
URL identity and timestamps without cleaning, normalization or silent truncation.
If any saved URLs exceed 16,384 UTF-8 bytes, identify those links and show
included and omitted counts before destination selection. Allow cancellation
without writing, or abandon export to edit an individually rechecked link.
Only explicit consent for this snapshot may omit those whole records, and only
when at least one record remains. Preserve originals, never remember consent,
and report included and omitted counts on success. Other unsupported or
oversized exports still fail before destination writing.
Legacy-invalid URL/name values may be exported unchanged with an explanation
that they cannot be admitted as new bookmarks. The export is readable JSON.

Import analyzes an owned snapshot and shows all result counts before any write.
Valid new HTTP(S) records with a host and required name may be selected; exact
identity follows D-2. The import adds the selected new records in one atomic
transaction, preserving supplied timestamps. It never overwrites, merges or
deletes existing records. Already-saved records and existing-URL conflicts are
excluded and explained. Identical repeated file records become one candidate;
same-URL file groups with differing or invalid alternatives are entirely
excluded. Individually invalid rows remain excluded, while other valid rows can
be confirmed. No empty selection is applied.

Malformed or unsupported files, invalid UTF-8/Unicode, duplicate JSON object
members and exceeded admission limits are rejected without database writes.
Version 1 permits bounded unknown fields with an explicit preview notice that
they are ignored and not retained. Files are limited to 8 MiB and 10,000 rows;
decoded URL/name/topic/description are limited to 16,384/4,096/4,096/65,536 UTF-8
bytes. JSON nesting is limited to 16 levels, objects to 32 members, and aggregate
ignored material to 1 MiB. Further parser/token bounds are documented with the
versioned format.

The transaction rechecks selected URL occupancy. A newly conflicting selected
URL or any write failure applies none of the selected batch and requires a new
explicit confirmation after reanalysis. Cancellation before application changes
no bookmarks. After explicit Apply begins the transaction, it may finish even
if the screen leaves; there is no automatic retry or replay after lifecycle
changes. Loss of success feedback is not evidence that an authorized transaction
did not commit. Storage unavailability is reported distinctly from an empty
book or successful transfer.

Provider I/O runs off the UI thread with bounded staging and owned cleanup;
cancellation is best effort for uncooperative providers. Export success requires
completed writing and stream close, but a failed provider export may leave an
incomplete new document. Database atomicity does not promise atomic provider
file delivery.

Derive hidden-network Visit routing from the visible validated URL host without
changing its saved identity. Saving/importing/copying bookmark URLs remains local
and does not start a router. Preserve schema, transfer version, exact fields,
atomic edit/conflict semantics and unsupported saved URLs. Unsupported Visit fails
visibly without deleting or rewriting the record.

### D-4 Owned private content and explicit local library

Provide a native library distinguishing kept Selected posts and Raw saved pages.
New capture, receive, derivative and library bytes are app-private and excluded
from automatic backup, device transfer and cross-platform transfer. Keep payloads,
indexes, labels, journals, thumbnails, intermediates and operation metadata under
owned no-backup storage; verify applicable backup rules and transports. This is not
encryption at rest, secure erasure or protection from a compromised device. External
copies made by explicit export are outside this guarantee. Existing SavedWebArchives
exports and bookmarks are not silently migrated, deleted or relabeled as protected
library items; explicit bounded import can create a separate new item.

Raw saved pages retain B-4's separate Offline snapshot and source-category display,
with destination labels and confirmations for their native online Links. The
category adds no historical browsing configuration or automatic source visit.
Selected-post source attribution remains inert under B-10; this change adds no
linkification or online action to its native preview. Preserve current immutable
items, bounded metadata/accounting and worker/renderer recovery when adding labels.

Capture and receipt initially create a pending decision, not a library entry.
Provide Keep and Delete on the exact admitted preview. Keep publishes one complete
immutable item with a generated identity only after all required writes/validation
succeed; failure leaves the preview decision available and creates no partial entry
or overwrite. Repeated Keep for the same decision cannot create duplicate entries.
No automatic overwrite, deduplication, silent eviction or publishing by timeout is
allowed. Cancelling an export/picker returns to the pending decision while its owner
remains alive. Explicitly abandoning it releases the pending bytes; rotation retains
that decision within the process without repeating import, scan, derivation or send.
Owner-process death invalidates uncommitted decisions and reports recovery; it
does not prove that separate decoder, scanner, capture or transfer workers have
retired. Never resume or publish their operations automatically. Establish the old
worker retirement boundary below before physically discarding their pending bytes.

Delete abandons an unkept decision. Deleting a kept item requires confirmation,
immediately removes its library visibility/admission and cancels owned active work
using it. Physical removal waits until readers/writers retire and reports a pending
or failed cleanup visibly; it cannot claim success while those bytes remain owned.
Deletion cannot retract bytes already delivered or external copies. Cancelled or
stale callbacks cannot republish a deleted item. A crash during Keep leaves either
one complete kept item or none; a crash during Delete leaves a hidden pending-delete
item whose cleanup is retried. Kept items are not removed by startup staging cleanup.

Maintain one serialized admission/publication owner, generated identifiers and a
crash-recoverable owned journal. Every byte-producing operation reserves its maximum
bounded disk budget before writing; count actual committed bytes plus outstanding
reservations without double counting. Ordinary pending content has a 64 MiB aggregate cap; B-11 transfer staging uses its separate versioned aggregate accounting profile and configurable per-file limit;
the kept library has a 256 MiB/128-item cap. Selected-post v1 packages have a 16 MiB cap. Individual raw archives remain at their 16 MiB dormant cap in the current application. Under the approved conditional large-archive profile (applicable to encoded MHT only, with no release authorization before qualification and activation of each level), new encoded MHT raw archive intake may use a 64 MiB recommended default once 64 MiB is qualified and an explicit 128 MiB opt-in only after 128 MiB is separately qualified, with a separate 256 MiB temporary archive disk allowance inside existing overall limits. Standalone HTML, 2 MiB root HTML, MIME/item, pixel and existing decoder limits, the 256 MiB/128-item kept library cap, and the 8 MiB thumbnail cache within the pending budget remain unchanged. Lowering the archive intake limit affects future intake only; it never deletes, hides or invalidates previously supported kept content (which remains readable, listable and deletable and continues counting against the kept library cap). Deletion-pending bytes continue to count until actually removed. Storage exhaustion
or failed reservation refuses new work visibly and never evicts kept items.
Any future optional scanner engine/definitions require a separately documented
budget; its private payload scratch remains charged to the pending-content cap.

The common pending owner accounts for all new content classes: receive framing/
plaintext/opaque bytes, immutable archive inputs, decoded MIME/data-image stages,
source rasters, derivatives, final packages, thumbnails, exports and transfer copies,
scanner payload scratch and other intermediates. Retain only the bytes needed by
active owned readers or the current decision. Cancellation stops publication and
requests I/O retirement; an uncooperative provider/native decoder cannot authorize
replacement workers, release its reservation early or create uncharged late files.
Use bounded worker ownership and a proven native-decoder deadline/retirement path.
Durably register the owner epoch, operation/generation and exact worker incarnation
before granting work or descriptor/path authority. Owner loss fences old epochs from
new work, UI publication and Keep/Send; old workers must retire. On restart, reconcile
all old workers and reservations before cleanup, quota release or replacements.
Owner death, PID reuse, a callback, unlinking a file or elapsed time alone is not
retirement evidence. Prove actual old-worker process death and descriptor retirement
or an equivalently verified authority/descriptor retirement boundary. If that proof
is unavailable, retain the old reservation, report recovery blocked and refuse
replacement work; do not assume an unlinked open file consumes no disk. This rule
applies equally to separate scanner and decoder processes and any surviving capture/
transfer producer. Whole-app termination is a distinct case requiring its own proof.
Cleanup touches only the app's generated owned paths, never original provider files,
external user documents, unrelated cache/files or kept items. Failed deletion stays
journaled and charged; startup retries owned abandoned-stage cleanup without replay.

Keep opaque received bytes distinct: no package/archive preview, extraction, installation or library Keep. B-11 permits explicitly confirmed Send live of the same sealed bytes and explicitly requested Save to Downloads into a user-selected new destination after required storage/byte validation and an explicit warning when **Not scanned**. Scanning follows B-10's optional policy; no preview, automatic opening or installation is authorized. A partial external write or failed close is reported; private pending bytes remain owned until retirement or an explicit discard. Website downloads continue to use the archive-only contract. B-11 governs this selected bounded live-delivery flow; later/asynchronous storage and other delivery/framing flows remain pending separate approval.

### U-1 Language choice

User-facing screens honor the selected supported language. User-facing text belongs
in resources; English, Czech, Spanish, and Russian are the current shipped locales.
New screens participate in the existing locale handling.

### U-2 Screen-capture protection

1. Provide a persistent local Settings switch named **Protect screen content**.
   When no saved preference exists, it is enabled, including after an upgrade.
   Explain its screenshot, recording, screen-sharing and accessibility tradeoffs
   next to the switch. Labels, state and explanation use the four shipped locales.
2. When enabled, request Android secure-window protection for every pURL-owned
   Activity window and every pURL-owned dialog or popup window before displaying
   pURL content. This includes the editor, bookmarks/transfer, Direct and Tor
   viewers, imported archives, online archive children, confirmations and request
   inspection. UI-less routers apply the policy to any window they display.
   Exception: native HTML select picker windows created internally by Android
   System WebView are outside this pre-display requirement when no supported
   public embedding API gives pURL control of their window before display. This
   exception does not cover the hosting Activity, the WebView page, or app-created
   dialogs and popups.
3. A successful setting change updates all existing pURL-owned Activity and
   dialog/popup windows, including other visible windows in multi-window mode.
   New, resumed and recreated windows use the current setting. Do not recreate a
   viewer, reload a page, replay a request, reset a draft or restart a transfer to
   change this display policy. If saving the preference fails, keep the previous
   setting and window policy and show a localized failure; do not report success.
   The same narrow System WebView native-picker exception in U-2.2 applies to
   updates of an already-open provider-created picker.
4. With protection enabled, ask Android not to make new content-bearing recent-task
   previews. On API 33+ explicitly disable Activity recents screenshots; on older
   supported Android use secure windows and verify the observed result. Blank or
   theme-only previews are acceptable. Disabling restores ordinary platform capture
   policy, without promising immediate replacement of an existing task preview.
5. This is a platform request with device-dependent enforcement, not a guarantee
   against all capture. It cannot stop a physical camera, a compromised OS, or
   erase earlier screenshots, recordings or task snapshots. It does not protect
   third-party browsers/Custom Tabs, the system share sheet, file pickers, keyboards
   or other applications, and does not prevent intentional copy/share/export.
   System WebView's internally created native HTML select pickers may not inherit
   this protection. Website option text and picker controls may remain visible in
   screenshots, recordings or screen sharing even when the hosting Activity and
   page are protected. Explain this limitation next to Protect screen content in
   all four shipped locales.
6. Preserve accessibility labels, focus, actions, TalkBack and magnification.
   Protection does not deny accessibility-node access or make accessible text
   confidential. Tools relying on screenshots/OCR may lose access to pixels;
   explain that turning protection off may be necessary for such tools. Do not
   disable accessibility services, add capture-detection permissions, or claim
   DRM, secure erasure, networking, storage or malware protection from this setting.

### U-3 Skins and appearance

1. **Clear cards (B)** is the default for fresh installations and upgrades without
   a valid skin selection. **Zorro (E)** is available in Settings → Appearance.
2. Each skin independently remembers **Follow system**, **Fixed light**, or
   **Fixed dark**. B initially follows the system; E initially uses fixed-dark
   **Midnight**, with **Parchment** as its light appearance. Switching skins
   restores the selected skin's remembered mode.
3. Missing preferences use those defaults. Invalid appearance selections fall
   back deterministically to B with system appearance. Failed preference writes
   retain the previous selection and display localized failure feedback without
   changing unrelated preferences.
4. B opens on its Clean landing screen; the explicit Clean action enters the
   editor. It provides **Clean / Saved / Visit / Library** navigation. E opens on
   its task home. Both expose the same existing capabilities,
   preserve drafts, external entry points and Back behavior, and retain Settings
   access. Visit enters the existing explicit opening flow; entering a destination
   does not itself authorize clipboard access, router startup or a network request.
   On the bookmark and sharing-server editors only, toolbar and Android Back ask
   **Discard changes?** for unsaved edits. **Keep editing** retains the draft and
   **Discard** leaves the editor. Unchanged and reverted drafts exit immediately.
   Modal dismissal and accepted saves keep their existing behavior.
5. All app-owned screens, dialogs, rows, menus and window chrome follow the selected
   appearance. Page-authored content, archive bytes and final native preview pixels
   retain their existing presentation policies.
6. Appearance changes preserve drafts, pending decisions, consent and active resource
   ownership without replaying work or simulating background loss. Where immediate
   application cannot preserve these, activation is visibly deferred to a safe boundary.
7. Both skins preserve complete localized warnings, accessible controls, route/status
   distinctions and screen protection. Appearance settings confer no network,
   storage or content-processing authority. C/D remain deferred to P-055.
   *Approved clarification (user, 2026-10-23):* the standing Tor/I2P DNS-hint warning
   may be presented in both skins at every text size as one complete, accurate
   localized lead sentence with a visible disclosure into the existing Network
   details view. That view also draws the complete unchanged localized warning, which
   is the notice's full accessibility description, so the VPN and Safe Browsing
   statements require one tap. The notice keeps its existing visibility conditions.
   This changes presentation only: it adds no protection claim, network, consent or
   routing policy and does not alter the scripts-off forms notice or the adjacent
   Enable JavaScript option.

   *Approved debugger clarification (user, 2026-11-13).* While the compact
   debugger is open on a visible Tor page, both skins may present the warning
   through a persistent, accessible caution button marked “!”. It opens the
   complete unchanged localized warning in a protected dialog with a reachable
   Close action. Its accessible name identifies the network warning. The
   ordinary viewer warning presentation resumes when the debugger closes,
   subject to the per-visit dismissal exception below.

   *Approved Tor dismissal exception (user, 2026-11-30).* The user may dismiss the
   standing DNS-hint banner for the current Tor visit, including recreation of the
   same viewer. Network details continues to draw the complete unchanged
   localized warning after dismissal. A new Tor visit shows the banner under the
   existing visibility conditions.

   *Approved compact Tor exception (user, 2026-12-03).* When the standing
   Tor DNS-hint lead would crowd out a loaded webpage, the banner may show a
   shorter localized lead on at most two lines, with an ellipsis at a word
   boundary. Tapping the warning brings the complete unchanged warning into
   view in Network details. The full warning remains its accessibility
   description, and Dismiss retains the current-visit behavior above.

   *Approved fixed warning row exception (user, 2026-12-03).* In the loaded
   viewer's fixed two-line horizontal warning row, Tor and I2P DNS warnings may
   show a short localized preview at any available height. Truncate only at a
   word boundary if an ellipsis is needed. Tapping the preview opens the full,
   unchanged localized DNS warning in the route's existing Details disclosure.
   The full warning remains its accessibility description. Tor Dismiss retains
   its current-visit behavior. This exception only changes presentation.

## Privacy boundaries and verification

Relevant inputs include externally supplied URLs and intents, remote pages and
responses, and imported archives. Sensitive data includes full URLs, query values,
request bodies, cookies, saved links, and archive contents. A chosen transport or
an interception callback does not by itself prove a complete privacy boundary.

pURL does not currently establish Tor Browser-equivalent anonymity, fingerprint
resistance, or protection against a compromised OS, WebView, or external browser.
The viewer design records coverage questions and logging boundaries and further safeguards.

Verify each affected requirement using the evidence appropriate to it: JVM
regressions for pure helpers, Android checks for framework behavior, and controlled
traffic observations for routing promises. Record what passed and what remains
unverified. Build success and the existing template tests are insufficient evidence
for product behavior; see the [workflow](process/workflow.md#verification).
