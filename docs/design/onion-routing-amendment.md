# Proposed first amendment: public onion visits and guarded route ownership

2026-10-08. APPROVED by the user: “Approve exact amendment”. This is the first implementable product-contract slice of
the selected onion/I2P/archive-sharing work, not a reduction of its final scope.
It proposes no I2P production router, native post format, scanner, transfer-service
choice, library quota or licensing decision. Those outputs remain separate selected
investigations and require concrete amendments before their production integration.
It adds onion support using existing embedded Tor; it does not fix P041 DNS hints.

## Exact replacement: B-1 Routing choice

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

## Exact B-2 coexistence replacement and addition

Replace the existing sentence beginning 'Because the engine's proxy setting is
process-wide' with:

Because the engine's native proxy setting is process-wide, every in-app online
viewer must own a compatible fixed native route before loading. An incompatible
viewer reports a visible conflict and loads no online content; it does not silently
inherit or replace another viewer's transport. If a required proxy is unsupported
or cannot be configured, the in-app viewer fails visibly. Ordinary external-browser
visits remain available under B-1 and outside this ownership boundary.

Add after the existing native routing requirements:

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

## Exact new B-9: Onion HTTP and HTTPS

Permit cleartext HTTP only in the supported onion domain scope for this amendment,
and only after locally valid onion and required Tor-route admission. Retain the
ordinary destination cleartext policy. Genuine onion transport supplies its own
network encryption/authentication; HTTP onion must not be labeled HTTPS. HTTPS
retains ordinary certificate/hostname validation in adapter and native paths.
Invalid certificates fail; do not bypass TLS errors because the route is Tor.

## Exact replacement: B-4 online-confirmation/child paragraph

Replace the B-4 paragraph beginning 'Every Links-list action means opening the live
website online' through 'not an isolated browser profile' with:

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

## Exact addition: D-2 and D-3

Derive hidden-network Visit routing from the visible validated URL host without
changing its saved identity. Saving/importing/copying bookmark URLs remains local
and does not start a router. Preserve schema, transfer version, exact fields,
atomic edit/conflict semantics and unsupported saved URLs. Unsupported Visit fails
visibly without deleting or rewriting the record.

## Visible consequences and required implementation evidence

This adds public v3 onion browsing, scoped onion HTTP, host-derived Tor confirmation,
stricter native route ownership and cross-network refusal. Older providers lacking
required proxy support lose in-app direct browsing capability; ordinary external
Custom Tabs remain available. Existing bookmarks need no schema/JSON version change.
I2P is refused safely pending its integration, not claimed implemented.

Before exposure, required positive/refusal evidence includes real embedded-Tor
HTTP/HTTPS onion exchanges, invalid TLS and unavailable-Tor failures; actual native
proxy hostname delivery/wrong-host refusal; calibrated special-suffix DNS-hint
observations distinct from adapter/proxy promises; entry/deceptive-host/classifier
parity, explicit per-hop redirects preserving B-6/B-7/B-8 and form bodies; same/different
proxy generations, failed clear/cancel/recreation; and every archive transition
in the accompanying state table. Build/lint are not runtime proof. Use controlled
synthetic/owned fixtures, the resource-aware runner and fresh Astra/high review.
One failed routing feasibility gate reports the failed seam and alternatives;
no implicit external sidecar or universal no-DNS guarantee is selected.
