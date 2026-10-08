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

I2P is a recognized special network but remains unsupported until its separately
approved integration. Explicit .i2p visits report that capability limitation and
never launch an external browser, direct destination lookup or Tor-to-clearnet
outproxy. Local save/copy/import of those URLs remains available.

Each in-app online viewer has a fixed Direct or Tor route for its lifetime and
recreation. Tor permits ordinary HTTP(S) and supported onion targets; Direct
permits ordinary HTTP(S) only. Refuse cross-network redirects, resources, forms
and in-document navigation before their app-controlled connection. Refusal does
not switch routes, start a separate visit or replay the action. A new explicit
app visit can instead authorize a separate viewer with the required confirmation.
Changing a URL while a viewer is open does not change that viewer's route.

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
its viewer session, independently of source metadata or any child route. Ordinary
destinations use that preference; supported onion destinations require Tor.
Unsupported I2P fails with a capability explanation and no request. Listing,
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

Explain that saving may omit content and state, viewing cannot restore unsaved
scripts or resources, and archives may retain sensitive information. Opening a
listed website sends a fresh request using the selected route and can send
ordinary browsing cookies. The URL fragment is not part of the HTTP request, but
may be available to scripts allowed in the browsing viewer. Confirmation is not
a safety or anonymity claim.

### B-5 Routine network logging

Routine diagnostics from pURL's HTTP clients and viewer must not write full URLs,
query values, request/response headers, cookies, bodies, or dynamic request-error
messages to system logs, in debug or release builds. Preserve the existing in-app
inspection surface; its retention/redaction policy is separate work.

This covers normal supported browsing and application request-failure paths. It is
not a guarantee of browser-wide log silence: page console output, WebView/OS
logging, and dependency diagnostics for malformed JavaScript bridge input remain
outside the verified boundary. See the [viewer design](design/browsing.md).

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
a bookmark name; Copy/Visit validate only the URL. Existing action availability
is retained. Save updates the existing last-save timestamp only on success.

Derive hidden-network Visit routing from the visible validated URL host without
changing its saved identity. Saving/importing/copying bookmark URLs remains local
and does not start a router. Preserve schema, transfer version, exact fields,
atomic edit/conflict semantics and unsupported saved URLs. Unsupported Visit fails
visibly without deleting or rewriting the record.

### D-3 Local bookmark export and import

The address book offers explicit Export all bookmarks and Import actions through
the system document picker, requesting locally available storage. pURL makes no
network requests, opens no bookmarked destinations, and adds no synchronization
service for these actions. A selected document provider remains outside pURL's
network control; this is not an all-process offline guarantee.

Export produces version-1 `purl-address-book` UTF-8 JSON containing every saved
record's exact URL, name, optional topic and description, and signed 64-bit
millisecond timestamp. It preserves Unicode, null versus empty optional values,
URL identity and timestamps without cleaning, normalization or silent truncation.
An unsupported or oversized full export fails before destination writing.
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

### U-1 Language choice

User-facing screens honor the selected supported language. User-facing text belongs
in resources; English, Czech, Spanish, and Russian are the current shipped locales.
New screens participate in the existing locale handling.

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
