# Proposed SPEC amendment for P-063

20 November 2026, revision 2. Proposed wording for user approval. It uses the
recommended first-release choices in [P-063](../plan/tickets/P-063-nym-viewer-integration.md).
Approval of the integration plan and approval of this product contract are
separate decisions.

## B-1 routing choice

In the next-visit paragraph, extend the existing Direct or Tor choices with an
explicit Nym choice for eligible destinations. In the fixed-route paragraph,
add Nym to the existing Direct, Tor and I2P list and add the Nym destination
policy below. Append these paragraphs to B-1.

> Nym is an explicit choice for one in-app visit. Each online viewer has exactly
> one fixed route, Direct, Tor, I2P or Nym. Selecting Nym keeps the existing
> Direct/Tor default, ordinary Browser and About dispatch, bookmark records and
> live-transfer route settings. Offer the Nym choice in the in-app Open/Visit
> flow in both skins. Existing default-only entry points keep their current
> dispatch. An explicit Nym choice always targets the in-app viewer.
> Unsupported destinations require a separate user choice of another eligible
> route. Preserve existing required Tor and I2P handling for their destinations.
>
> Admit HTTPS on port 443, including an omitted port, at ordinary public web
> hostnames. Secure WebSockets use the same hostname and port rules. At
> URL-aware boundaries check scheme, authority, URL user information and port
> before the request proceeds. Apply these checks to the initial URL and all
> supported navigation, redirects, subresources and forms. Use the existing
> local parser and a Nym-specific policy for canonical DNS hostnames. Refuse IP
> literals, URLs with embedded user information, single-label names, recognized
> local/private names, and onion and I2P destinations. Ordinary page credentials
> entered into a website remain subject to the viewer's existing controls.
>
> Check hostname and port again for native TCP supplied to the policy proxy.
> The SOCKS proxy has only the destination address and port. Require a URL-aware
> browser admission check or verified provider refusal for disallowed schemes
> and embedded URL user information on native paths, including browser-handled
> redirects. For HTTPS and WSS require ordinary platform TLS hostname and
> certificate verification, and refuse cleartext even on port 443. Enable a
> native capability only on providers where valid TLS and applicable same-port
> downgrade, invalid-certificate and URL-userinfo refusal checks establish these
> boundaries. Keep the affected capability unavailable if a boundary is unproved.
> Preserve B-3 and B-6 through B-8's existing distinction between adapter
> restrictions and consented native cookie and redirect handling.
>
> Pass permitted hostnames unresolved to Nym. Before admitting destination
> traffic for each generation, verify that the selected requester is covered by
> evidence of public-address enforcement at the actual destination dial after
> resolution. The evidence may cover an individual requester or a class subject
> to a verified common policy. A change in requester or invalidation of that
> evidence closes admission until the selected requester qualifies. Verify
> requester changes and disallowed resolved addresses, including changed and mixed
> answers, without using phone-side destination DNS. Local syntax establishes
> neither requester behavior nor reachability. If the required enforcement
> cannot be established, the Nym route stays unavailable.
>
> Before starting a Nym visit, show the exact destination, the fixed Nym route,
> the foreground and unmetered conditions, and the DNS and data-use limitations.
> Dismissing the confirmation before Start starts neither the worker nor a
> destination request. Confirm the route explicitly before Start. After Start
> establishes readiness, an explicit Load authorizes a fresh GET. Preserve this
> distinction on retry.

## B-2 transport, lifetime and recovery

Append the following Nym-specific paragraphs to B-2.

> Use one embedded Nym generation in a private pURL worker for one foreground
> viewer. Start requires a currently validated, unmetered app-default network.
> If Android reports a VPN, apply the same eligibility and ownership checks
> to the app's effective network. pURL leaves the user's VPN and system network
> settings under their existing owners. An ephemeral identity belongs to the
> generation. If a public requester or usable access is unavailable, show a
> visible failure and allow an explicit retry after retirement.
>
> Require the original worker's successful SOCKS listener bind and continuing
> listener authority before sending destination traffic. Both the HTTP adapter
> and native browser TCP presented to the policy proxy use that exact current
> generation. The viewer also needs its matching native proxy lease. Close
> admission when original authority is absent, stale or lost. A conflicting
> viewer waits or fails visibly while the prior renderer and its lease retire.
> Failed proxy clearing retains its quarantine. Refusal or failure cannot switch
> routes, launch an external browser, or replay a request.
>
> Stop Nym, startup cancellation, closing the viewer, genuine app backgrounding,
> configuration recreation including rotation, loss or replacement of the
> captured default network, loss of its required capabilities and owner loss
> close admission and request retirement. An in-app dialog or transient Activity
> pause by itself does not establish owner loss or backgrounding. Cancel the
> original work and release its native lease only after renderer destruction.
> The worker handles parent death, including
> abandoned startup. Verify retirement of the original worker and resources
> before admitting a successor. Startup and retirement are bounded and visibly
> interruptible. Set and verify finite connection and response limits before
> enabling the route. Explain failure or an unproved retirement and leave the
> route unavailable. The recreated logical viewer can retain its URL and Nym
> choice and its existing B-3 consent decisions. A new logical viewer requires
> its own consents. No recreated viewer inherits authority from the retired Nym
> generation. Reopening, returning to the foreground, regaining a network and
> process restart never start Nym or load a page automatically. Recovery requires
> an explicit new Start and Load. Verify recreation during startup and after
> Ready, including restored same-viewer consent, a fresh viewer's consent and
> the absence of replay.

## B-3 controls and B-5 logging

Append to B-3.

> Apply the existing B-3 controls and B-6 through B-8 request and redirect
> rules to Nym. Begin with scripts off. Enabling scripts requires the same
> informed per-viewer decision and document-start WebRTC removal required for
> I2P. If removal is unavailable, keep scripts off and explain the reason.
> Preserve the existing Safe Browsing setting, debugger, capture refusal,
> request inspector, redirect controls and separately confirmed scripts-off
> native forms. Native forms must use the current Nym generation and lease.
> Starting the route, granting consent or retrying never reloads or resends.

Append to B-5.

> These diagnostic restrictions apply to routine Nym startup, request and
> failure paths in both the main app and Nym worker in debug and release.
> Preserve the existing in-app inspection surface.

## B-4 archive capture and online links

Extend the existing Open online confirmation choices and archive-child rules
with the following Nym-specific paragraphs.

> An eligible web link in an offline archive, including a Raw saved page, may
> select Nym explicitly in the existing Open online confirmation. The initial
> choice follows the parent's frozen Direct/Tor preference. The exact destination
> and chosen route authorize one separate child after the existing parent
> retirement checks. The child still requires Nym Start and Load. Listing links,
> opening or cancelling confirmation, importing or reopening the snapshot and
> returning from the child are local operations. After child failure or retirement,
> offer explicit local recovery of the exact original bytes while the parent
> retains its snapshot authority. If an ordinary import lost its process-local
> receipt, offer Import again under B-4. Preserve the existing ownership rules for
> kept Raw items. Neither recovery path automatically reopens a provider, starts
> Nym or replays the visit. Verify recovery with a retained receipt separately
> from recovery after parent-process loss.
>
> Saving a Nym page follows the existing B-4 capture and export rules. Capture
> requires the original active page and route. Once local capture completes,
> explicitly requested export uses the same owned bytes across document-picker
> handoffs. Offline source categories continue to describe the destination.
> Enable Nym capture/export and Nym archive-child visits only after their
> respective ownership, retirement and offline roundtrip checks pass.

## B-13 viewer status and release enablement

In the fixed-route list, add Nym. Update the Direct explanation to cover all
three embedded routes. Extend the current viewer status rules as follows.

> Show Nym and its observed state using the existing route and separate page
> status rules. Ready requires the present viewer's matching native lease and
> original verified Nym generation. Show actual refusal and retirement state.
> Show unavailable when requester qualification is missing and blocked when
> worker termination or proxy retirement is unconfirmed.
> Closing the viewer requests retirement. Report completion after its resources
> and required proxy barriers retire.
>
> Before Start and in route details, explain that Nym can use data while a page
> is idle, that browser DNS hints have used the system resolver in the prototype,
> and that routing of Safe Browsing and other platform traffic has not been
> established. Preserve the passive VPN observation and the Not tested status
> for live DNS/WebRTC checks. A ready route or successful page does not establish
> complete DNS containment or anonymity. pURL never changes other apps'
> ordinary routing. The tested SDK's local listener permits deliberate use by
> a peer app. Exclusive listener access is outside this first-release promise.
>
> Enable Nym initially on verified ARM64 release configurations. Preserve pURL's
> current minimum Android version and ABI support for the other routes and local
> features. On unverified configurations, show Nym as unavailable and keep all
> other eligible routes available. Qualify the ordinary release build on the
> selected Android, page-size and WebView configurations before enabling Nym
> there. Require integrated adapter/native traffic, refusal, stop/recovery,
> cross-process logging and compatibility evidence. Preserve the accepted
> scripts, forms, debugger and archive behavior at their respective milestones.
> Publish scoped DNS and idle-data observations and the measured battery cost
> or its unavailability. Missing required route evidence prevents exposure.

## Evidence for the proposed choices

- The existing next-visit selector already reads the default and sends a
  fixed viewer intent. The default is a boolean with other consumers.
  [Visit entry](../../app/src/main/java/crypto/crab/app/purl/ui/VisitActivity.java#L61) ·
  [Preferences](../../app/src/main/java/crypto/crab/app/purl/utils/SharedPreferencesUtils.java#L20) ·
  [Consumer inventory](../plan/tickets/P-063-nym-viewer-integration.md#entry-and-default-consumer-inventory)
- P-061 already proved cancellation, recovery and the Binder race. The SDK
  source still needs an original-listener bind signal and the prototype
  worker lacks reverse parent-death handling. The production I2P worker
  already observes validation, metering and parent death.
  [Slice 3](../verification/P-061-slice3.md#final-run-observations) ·
  [Slice 5](../verification/P-061-slice5.md#reassessed-candidate-verification) ·
  [Verified source gaps](../verification/P-063-findings-verification.md#r1-listener-ownership-verified) ·
  [Android network checks](../../app/src/main/java/crypto/crab/app/purl/i2p/AndroidI2pParentAdmission.java#L150)
- The diagnostic tested two HTTPS/443 hosts with ephemeral identity. The
  production URL parser is broader and the native connector sees host and port.
  The prototype discovers its requester at each Start. A bound SDK listener
  and evidence from one requester do not establish enforcement for a new
  requester. Browser-handled native form redirects also need their own
  provider checks.
  [Diagnostic policy](../../tools/nym-prototype/android/src/main/java/crypto/crab/app/purl/nymprobe/ViewerPolicy.java#L10) ·
  [Native start](../../tools/nym-prototype/native/src/lib.rs#L66) ·
  [Native connector](../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteConnector.java#L34) ·
  [Native form redirect test](../../app/src/androidTest/java/crypto/crab/app/purl/utils/NativeFormForwardingTest.java#L427)
- The existing viewer saves consent separately from the renderer and route.
  I2P explicitly retains an owner on configuration change, so retirement on
  rotation must be stated for Nym. An ordinary imported snapshot retains its
  original bytes only through its process-local owner. The lost-authority path
  offers Import again.
  [Saved viewer state](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L863) ·
  [I2P owner retention](../../app/src/main/java/crypto/crab/app/purl/i2p/I2pVisitActivity.java#L150) ·
  [Snapshot retention](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java#L209) ·
  [Import-again path](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L560)
- The app and diagnostic build configurations differ. Existing code enforces the
  native-load block and the user's Safe Browsing choice. The prototype observed
  a DNS hint bypass, approximately 44.3 MB in three idle minutes and deliberate
  listener use by a peer with unchanged ordinary routing.
  [App ABIs](../../app/build.gradle#L39) ·
  [Diagnostic build](../../tools/nym-prototype/android/build.gradle#L9) ·
  [Viewer settings](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java#L1874) ·
  [DNS result](../verification/P-061-slice5.md#dns) ·
  [Resource result](../verification/P-061-slice5.md#L129) ·
  [Peer observation](../verification/P-061-slice4.md#L185)
