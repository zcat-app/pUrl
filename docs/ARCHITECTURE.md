# Architecture reference

Detailed reference consolidated from the previous Claude guide and checked against
source during agent setup on 2026-10-01. Shared working instructions live in
[AGENTS.md](../AGENTS.md); read the relevant sections here for subsystem changes.
Behavior descriptions reflect the current implementation, not device verification.
The [product specification](SPEC.md) defines intended behavior; [design notes](design/README.md)
describe proposed changes. Existing defects described here do not override that contract.

## URL cleaning (the core)

`ParseURLUtils.parseURLWithParams(url)` separates the base, ordered parameter
occurrences, and an opaque fragment suffix. `rebuildURL` is the shared reverse step.
Each `Parameter` retains raw key/value text, whether it came from the fragment, and
its own `shouldBeAdded` flag. Parameters default to dropped; `FastCleanEnum` keeps
the first matching essential parameter for an explicit HTTP(S) host rule (YouTube
`v`, search `q`, etc.). `FastCleanEnum.forUrl` parses the authority with `URI`,
normalizes host case and a trailing DNS dot, and matches listed domains or their
dot-delimited subdomains. Country variants are bundled offline, never inferred
from a provider label or public suffix. Malformed/partial/non-HTTP input does not
activate a default; source syntax is not rewritten. See the
[domain evidence and extension rules](design/cleaning.md#known-site-query-defaults-p-011).

Ordinary fragments stay untouched. `FragmentQueryRules` explicitly recognizes flat
`#name=value&…` fragments on `novinky.cz` and its subdomains, matching the actual
HTTP(S) host. These occurrences can be toggled but always rebuild after `#`.
Unknown hosts and route-style fragments stay opaque. See
[the cleaning design](design/cleaning.md) for exact recognition and extension rules.

The editor and clipboard route both call the shared rebuilder. OpenLinkActivity
forwards to the editor; its unused duplicate fast-clean/rebuild methods were removed.
Editor keep/drop updates serialize the current occurrences without reparsing or
reapplying defaults. Source changes/reset create fresh defaults; saved Activity state
preserves selection, source, output edits, explanation provenance and detail visibility.
`CleaningSession` owns immutable ordered editing states and bounded Undo predecessors
on the UI thread. Default explanations follow the parser's actual first selected
occurrence; explicit Keep/Drop stays manual even when returning to a default value.
Direct output edits carry a warning until source editing, Keep/Drop or Reset rebuilds.
The session has no View/Activity references and is retained through custom
nonconfiguration state. Only the current draft enters saved state: fresh process
restoration has empty history. Field changes group until focus/control/recreation;
Undo restores complete prior state and never calls outgoing actions. Deterministic
UTF-16/scalar snapshot payload is limited to 20 predecessors/256 KiB, including
active groups; whole-step eviction and visible oversized interruption retain the
current input without truncation. See [P-040](plan/tickets/P-040-cleaning-explanations-undo.md).

## Entry points (all declared in AndroidManifest.xml)

| Trigger | Activity | Behaviour |
| --- | --- | --- |
| Launcher | `ui.MainActivity` | menu → Purl / AddressBook / archive viewer / Settings / About |
| Text selection ("pURL - cut") | `ui.preprocess.ClipboardActivity` | silent clean, result straight to clipboard + toast, no UI |
| Text selection ("pURL - edit") | `ui.preprocess.ContextActivity` | forwards to `PurlActivity` for manual editing |
| Share sheet (`ACTION_SEND`) | `ui.ShareActivity` | forwards to `PurlActivity` |
| `ACTION_VIEW` http/https | `ui.preprocess.OpenLinkActivity` | forwards to `PurlActivity` (the `isWhitelist` fast path is a stub returning false) |

Deep linking via `ACTION_VIEW` is knowingly incomplete: the manifest comment reports
it working only on older Android versions. The browser-registration explanation and
the proposed host-filter fix in the handoff require device verification.

The preprocess/share activities are UI-less routers: they read the intent, put the URL in an extra
and `finish()`. Intent extra keys are public constants — `ViewUtils.URL_TO_PROCESS`,
`WebActivity.URL_TO_LOAD_IN_WEBVIEW`, `AddressBookDetailActivity.EDIT_URL_DETAIL` / `EDIT_URL_NAME`.

`PurlActivity` is the editor screen: it re-parses on every keystroke and renders one row per
parameter into a `LinearLayout` (`R.id.dynamicLayout`), green = kept, red = dropped, toggled by
one stable keep/drop icon per occurrence. That control updates its icon and localized
next-effect/current-state semantics without replacing the view or reparsing selections.
The editor associates source/output labels with the existing mode-specific fields,
names its controls (including the Use Tor preference), and uses screen-local 48 dp
targets and system-bar/IME insets. Its Detail/Preview/Share row stacks when the
translated labels do not fit equal horizontal slots; text can wrap. The bounded
URL viewports remain independent of the main scroll region. The existing header
and editor share that outer scroll region so the header can scroll away when the
keyboard leaves little vertical space. A separate wrapping 48 dp Undo button and
output/history notices share that scroll region; row explanations include ordered
location and actual rule/manual provenance. Result can be shared,
or previewed in `WebActivity`.

## Screen map (UI label → class)

Useful when a bug report names a screen. Layouts are in `res/layout/`. The previous
guide records screenshots in `screens/` and `screens/1.1.0/`; these are **gitignored**
and may be absent in a fresh clone. The product-background links illustrate the flows.

| On screen | Class |
| --- | --- |
| Home: "Welcome to pURL!" + MANUAL URL / ADDRESS BOOK / OPEN ARCHIVE / SETTINGS / ABOUT / EXIT | `MainActivity` |
| "pURL": Original URL + Edited URL + Control Panel (TOR status, DETAIL / PREVIEW / SHARE) over the parameter rows | `PurlActivity` |
| "Preview": URL bar, TOR dot, `Requests: N`, `Advanced ▾`, Status line, WebView | `WebActivity` |
| Preview "+" menu: ADD TO ADDRESS BOOK / DOWNLOAD MHT ARCHIVE / CLOSE | `WebViewExportActivity.createSaveDialog` |
| Advanced panel: Enable Debug, STEP / DROP / RUN / RELOAD, Console Log, Request + Response info | `WebActivity.setAdvancedLayout` |
| "Address Book": topic filter chips ("All" + topics) over the record list, "+" to add | `AddressBookActivity` |
| "Add Address" / edit: Name*, Topic, URL*, Description, SAVE (+ visit / clipboard / remove when editing) | `AddressBookDetailActivity` |
| "Bookmark transfer": Import / Export all, counts, selected new rows and Apply | `BookmarkTransferActivity` |
| "Settings": TOR / JavaScript / Safe Browsing switches + four language flags | `SettingsActivity` |

Notes the screenshots make concrete: `MainActivity`'s OPEN ARCHIVE launches the *same* `WebActivity`
in import mode, showing an upload drop-zone instead of a page. Archive export goes through the
system file picker (Download by default) with the auto-generated name
`website-<host>-v_<dd-MM-yyyy_HH-mm-ss>.mht`, and the success dialog reports the app-private copy
under `Android/data/crypto.crab.app.purl/files/SavedWebArchives/`. A dropped or failed adapter request returns a localized plain-text error with
HTTP status 502 and `Cache-Control: no-store`; it is not a site response.

## Browsing stack — three-level inheritance

P-049's approved onion contract is under implementation. `ViewerDestination`,
`NativeRouteBroker`, `NativeRouteConnector`, `NativeRouteIdentity`, explicit
coordinator overloads and an additive preconnection redirect overload form reviewed
**unexposed foundations**. Existing viewer/entry callers still use the older paths
below. These helpers do not establish usable onion support, all-viewer fixed leases,
archive suspension/recreation or a DNS/Safe Browsing guarantee. Full integration
and its runtime/review gate remain required; see [P-049](plan/tickets/P-049-public-onion-routing.md).

`tor.TorActivity` (abstract) → `ui.web.WebViewExportActivity` (abstract) → `ui.web.WebActivity`

- **TorController** owns the application-context service binding for the process
  lifetime. Blocking ownership/control probes run off the main thread; independent
  deadlines keep the UI responsive. Readiness requires circuit verification and an
  advertised literal loopback SOCKS endpoint. One occupied probe slot prevents
  repeated Retry from accumulating blocked workers; stale results cannot reopen
  the request gate. The controller checks health while Activities observe it and
  refuses requests when readiness is stale or failed.
  P-036 selects published tor-android 0.4.9.13.2 to replace its control-socket
  observer's API-29 File constructor with the API-1 String constructor. Native
  libraries were rebuilt and require fresh runtime evidence; the existing service
  ownership and readiness/routing policy apply. See the P-036 ticket and verification.
- **TorActivity** subscribes only between `onStart` and `onStop`; state updates do
  not themselves navigate. The viewer retains its selected routing across
  recreation. Native Tor stays alive for the process lifetime: stopping/reopening
  an Activity does not unbind or restart it. This preserves the existing response
  to reported native restart failures without retaining Activity receivers.
  Turning Tor off for a new viewer does not stop the native service.
- **WebActivity** performs its initial navigation once after readiness. Failure
  cancels that pending navigation. Retry rechecks connectivity, then Load page
  explicitly opens the address with a fresh GET. Resume reapplies settings without
  reloading. Recreation preserves the address/routing choice and asks for explicit
  loading instead of restoring WebView history, which could replay navigation/forms.
  A Tor viewer also requires an informed JavaScript choice when the global script
  preference is on. This choice survives only that viewer's saved instance state,
  not a new viewer launch, and never rewrites the global preference. Pending or
  declined scripts remain off; explicit continuation displays a persistent warning
  about connections that can bypass Tor. Observing the preference off revokes the
  opt-in. The inspector is constructed once, after the initial choice and before
  document loading, with effective settings immediately applied. Consent changes
  and resume do not replay pages/forms. Native containment is described under
  P-028 below.
- **WebViewExportActivity** owns archive transfer through SAF and file URIs. One
  process-wide cancellable worker copies, classifies and indexes imports off main,
  with no queue and no additional worker for a blocked provider. Both file and
  content imports become immutable owned cache snapshots; originals are untouched.
  Copying is limited to 16 MiB. `ArchiveDocument` accepts supported standalone HTML
  or flat MHT based on bytes, with bounded MIME structure and decoded HTML. The
  first MIME part must be HTML, and any explicit root must name that part, matching
  the measured WebView renderer. Unsupported/ambiguous format rejects the import;
  accepted snapshots can have unavailable or limited link indexes. Staging lives
  until WebView destruction. A picker result before resume may wait for resume;
  active transfer pause/cancel/destroy suppresses stale navigation and feedback.
  Provider I/O cancellation remains best effort. Export retains the existing
  30-second WebView capture wait and private SavedWebArchives copy after successful
  content destination copy/close; file exports keep only the chosen destination.
- **Archive document policy (P-035).** Imported pages always have scripts and DOM
  storage off, images enabled independently of browsing preferences, native network
  loads blocked, and file/content subresources refused. Interception permits only
  the owned top-level snapshot GET before the normal debugger/adapter path. No
  native form permission is offered in archive mode. Native Links lists supported
  resolved HTTP(S) anchors; every row means online, including same-page fragments.
  Resolution uses the first active HTML base; inert HTML-template contents and
  foreign-namespace base/anchor elements do not define index destinations.
  jsoup's nonstandard `noscript` interpretation makes those snapshot indexes
  unavailable while display remains accepted. Windows-1252 references with
  unescaped non-ASCII query characters are omitted; unsafe HTML bases prevent
  relative resolution. ASCII/percent-escaped queries and established UTF-8/path
  handling retain their behavior. Hostless absolute references are omitted rather
  than choosing an origin through unverified special-scheme/base semantics.
  Selection shows the exact destination, fixed route, shared-cookie and fresh-GET
  disclosure. Cancel, stale dialogs and repeated confirmation cannot authorize a
  visit. `ArchiveOnlineActivity` is a non-exported WebActivity subclass inheriting
  the archive's route, while the public entry still uses the global setting. Both
  Direct and Tor children require a matching process-wide route lease. The parent
  remains alive behind the child and retains its stage/lease until destroyed.
  This is document-load control, not a claim of process-wide offline operation.
- **WebActivity** is the browser screen. Remote page requests are intended to pass through
  `RequestInspectorWebViewClient.shouldInterceptRequest`, which re-issues intercepted requests through
  the direct client from `TorUtils` or the verified proxy client from
  `TorController.requireReadyClient()`, and hands back a hand-built
  `WebResourceResponse` through the focused `WebRequestUtils`/`WebResponseUtils`
  conversion helpers. GET/HEAD have no body; failed construction never becomes GET.
  MIME and declared charset are parsed without inventing HTML/UTF-8 for missing
  metadata and are supplied once to avoid duplicate Content-Type. OkHttp negotiates
  and decodes gzip; ranged requests use identity. Unsupported/residual content
  codings fail explicitly, and consumed chunked framing metadata is omitted.
  Known list headers combine with commas; cookie fields stay out of the
  renderer map because the separate scoped cookie handler owns their storage.
  Conflicting repeated singleton/unknown fields and unsupported terminal 3xx fail
  with 502; arbitrary repeated extension fields are not losslessly representable. That
  indirection is what makes SOCKS/Tor routing and the request inspector possible.
  Requests using `context://` or `file://` return null for platform local/archive handling,
  bypassing the parent client's request logger.
  This design is not proof that every kind of WebView traffic is intercepted.
  [P-007's API 36/WebView 133 investigation](verification/P-007-tor-coverage.md)
  observed proxied document/resources/frame/XHR/redirect traffic, but native
  WebSocket and worker-registration direct TCP attempts and direct WebRTC STUN,
  including after controlled Tor failure. A test-only browser SOCKS override
  routed the measured native TCP attempts but left STUN direct.
  Client construction precedes final user settings and loading, because the bundled
  inspector enables JavaScript/DOM storage in its constructor. Inspector 1.1.4
  registers a document-start script on supported WebViews, with an `onPageStarted`
  fallback on older implementations. With JavaScript off, scripts remain disabled,
  fallback injection is skipped, and the viewer shows a body-inspection limitation
  notice. With scripts on, request-body inspection remains available.
  `InspectorRequestCompat` replaces the P-023 snapshot wrapper through the single
  inspector's extra-script option. XHR state is per instance; fetch uses the effective
  Request and captures supported text. `AppRequestMatcher` consumes exact URL/method/
  random-ID records rather than selecting a stale URL substring. IDs travel in a
  safelisted language-list member, removed before transport without changing authored
  values; bodyless GET/HEAD do not require marker space, and browser-generated
  preflights remain bodyless. Capture uses actual bytes rather than a MIME allowlist.
  UTF-8 bytes are preserved
  independently of a caller's charset label. XHR strings use native USVString
  replacement semantics, including lone surrogates and preserved BOM.
  Forms observe native submission collection after submit listeners, excluding
  constructor-created FormData observations during those listeners. Pending IDs allow
  at most 500ms for later formdata listeners to complete, off the UI thread; ambiguity,
  cancellation, retirement and timeout reject instead of borrowing another body.
  Native successful controls preserve submitters, named empty values and duplicates.
  The captured body is the entry list as it stands when `formdata` dispatch ends (the
  browser's clone): wrapped `FormData` `append`/`set`/`delete` calls during dispatch
  update it, later edits do not, and a change through an unobserved route fails capture.
  UTF-16 documents and labels submit UTF-8, as HTML requires. Under ISO-2022-JP, ESC/SO/SI
  are sent as `&#65533;`, matching that encoder's error handling ([P-027](plan/tickets/P-027-legacy-control-chars.md)).
  The candidate preserves UTF-8 URL-encoded/text/plain and byte-identical ASCII
  legacy forms, including charset-list selection. General non-ASCII legacy/file
  preservation remains unverified; this description does not approve a capability
  reduction or close the ticket.
  Captures expire at 30 seconds, are bounded at 256, and clear on page/workload retirement
  and script disablement. Missing/unsupported capture cannot create an empty substitute
  request. A localized info row explains the failure and retires with the workload.
  This uses inspector 1.1.4's native backups and recorder hooks; upgrades require
  source and real-wire checks. It is request fidelity, not a network security boundary
  against native mechanisms or hostile script bypass. See
  [P-026](plan/tickets/P-026-body-capture.md).
- **Tor viewer containment (P-028).** Every Tor viewer, including an archive viewer,
  holds the `NativeFormProxyCoordinator` SOCKS lease (below) before online navigation, so
  native browser TCP such as WebSockets and workers uses the Tor endpoint. Until the
  lease is ready the Tor panel shows a localized preparing/busy/unsupported/failed
  state; no network content loads and there is no direct fallback. A route failure or the
  10-second timeout cancels pending navigation; Retry reacquires the route without
  replay and loading remains an explicit Load. Repeated controller updates keep an
  acquisition in progress, and a failed route is retried only by Retry or resume.
  Archive rendering is local, always scriptless and does not wait for Tor. Its
  native confirmed online action is refused until Tor and its route are ready;
  recovery cannot replay a refused action. The archive's panel offers Retry but
  never a page Load. Ordinary browsing retains the script-choice rules below.
  Tor scripts also require the ready route, and never start in a document committed
  while the viewer's scripts were not chosen on: such a document never ran the
  WebRTC removal (measured: `RTCPeerConnection` stayed available after Review).
  Review keeps it scriptless; the next explicit Load or file open first replaces it
  with `about:blank` while scripts are off, then loads with scripts. Pausing during
  that step cancels it and leaves an explicit Load. Any main-frame commit while a Tor
  viewer's scripts are off (choice, pause, missing route) marks the document
  scriptless (`doUpdateVisitedHistory`), and Tor viewers stop loading on pause. A
  pause while a load is in progress also marks the remaining document scriptless and
  leaves an explicit Load; the `about:blank` continuation runs only while resumed.
  Where scripts can switch on for an existing document (route grant, script choice,
  the native-forms script option), a navigation still in flight with scripts off
  marks its document scriptless first, so a commit racing its callback cannot gain
  scripts. Scripts otherwise switch on only in `configureViewer` before a new load.
  An explicit browsing Load waiting for the
  route is cancelled by a pause (the untouched startup still continues after
  readiness). Known limits: a route lost while the viewer stays in the foreground
  leaves the already-contained document's scripts on (native traffic stays on the
  SOCKS endpoint, as measured in the outage phase); same-document (fragment)
  commits while scripts are off also mark the document scriptless.
  Every intercepted Tor request also requires this viewer's ready route, so a
  browsing request cannot bypass that gate. Archive resources remain blocked even
  after readiness. Because the override is process-wide, other open viewers' native traffic also uses Tor while a Tor viewer
  holds it, and a direct viewer asking for native forms sees "busy".
  `TorBrowserContainment` installs a document-start script that removes WebRTC
  globals in each realm and arms same-origin child frames (insertion APIs,
  `contentWindow`/`contentDocument`, parser-inserted frames via a
  `MutationObserver`). Without document-start support, scripts stay off in Tor
  viewers with an explanation. On API 36/WebView 153.0.8010.36 the coverage
  investigation measured no direct TCP and 0 UDP on 11 WebRTC escape probes in a
  scripts-on Tor viewer; CSP `webrtc 'block'` was not enforced. WebRTC removal is a
  page-level control, not a UDP guarantee. The override uses `socks://` (SOCKS5 at
  the fixtures). [P-041](verification/P-041-tor-privacy-measurements.md) measured
  successful native WebSocket and active service-worker exchanges through that
  route, and domain-address SOCKS delivery for the tested native destinations.
  Manual page DNS-prefetch nevertheless emitted direct system-resolver A/AAAA
  questions with Tor ready and unavailable. Static hints also leaked with scripts
  off; an off DNS-prefetch response header did not contain the measured static or
  dynamic hints. Safe Browsing detected the official
  test threat on both routes; its Google/system-service lookup route remains
  unattributed. Other unmeasured native/DNS paths remain unverified, outside
  SPEC B-2's TCP requirement. See [P-028](plan/tickets/P-028-tor-containment.md).
- **Scripts-off native forms (P-026, SPEC B-3).** No script can capture a body with
  JavaScript off, so after explicit per-viewer consent an uncaptured scripts-off POST
  is returned to WebView (`null`) and the browser sends the original body. The viewer
  shows a limitation notice, an adjacent viewer-only JavaScript choice and an
  explanation. `NativeFormProxyCoordinator` (main thread) leases one process-wide
  AndroidX `ProxyController` override per WebView owner: Tor uses the ready loopback
  SOCKS endpoint with no direct/implicit bypass rule, direct clears the override,
  conflicting routes report busy and failed clears quarantine configuration. Leases
  are released only after the WebView is blocked, stopped and destroyed. Unless forms
  are ready, scripts-off viewers set `blockNetworkLoads`. Interception still applies
  lifecycle/transport/route gates and STEP/DROP; response and redirect inspection is
  unavailable, and cookies/redirects follow browser rules. Consent and recovery never
  resend a form. A Tor viewer reuses its P-028 containment lease for forms; only
  direct viewers acquire one for consented forms. `configureViewer()` re-sets the
  production client, which tests that wrap the client must account for.
  With no `URL_TO_LOAD_IN_WEBVIEW` extra, the same activity starts in "import" mode for opening a
  saved archive.

  The third-party `Android-Request-Inspector-WebView` is there for a specific reason: the stock
  `WebViewClient` does not expose request bodies, so POST/PUT requests could not be replayed through
  the Tor-proxied OkHttp client. The previous guide records iframe limitations.
  Inspector 1.1.4's callbacks do not categorically exclude frames; P-007 observed
  a proxied same-origin frame and its script message. Cross-origin/frame body
  fidelity remains unverified.

  The debug panel builds on this (P-029): when the debug switch is on, `runOrDebug(work, label, sent)`
  pauses the request thread in `RequestDebugger`, one queue of paused checkpoints ordered by each
  request's first pause. STEP/DROP act on the oldest live paused request (STEP lets it continue;
  at its next checkpoint it regains its place; DROP throws `WebActivity.DropException`). RUN
  (which also turns the debug switch off) or debug off releases all and stops pausing, and
  reload/pause/close invalidation wakes and cancels paused work. Debug Reload stays reachable while
  paused (including page start) and retires captures/cancels work before the load path, even when archive mode,
  a script choice or route readiness prevents a fresh load. Nothing is released by time:
  after 60 s paused at a checkpoint, a prompt names the oldest pause and offers Keep waiting /
  Drop / Run; a visible prompt keeps its pause until answered or ended. Checkpoints after
  `call.execute()` are marked as sent: their prompt and DROP feedback say only the response is
  discarded. The last 20 DROP confirmations, with request labels and original timestamps,
  survive page-start console resets in this Activity; recreation does not retain them. STEP/DROP/RUN are enabled while something is paused; a dedicated line shows the
  count and next request. Recreation starts with debugging off, so an explicit Load cannot stall
  behind a collapsed Advanced panel. Cancelling Reload resets the old workload's request counters,
  including in archive mode. Request processing calls `processStatus()`, which feeds the console log
  (preview capped at 20 rows, full list in a dialog); the in-app console is verbose with no levels
  or scopes.

  Rendering limits are expected, not bugs to chase: some sites (Twitter/X is the author's example)
  refuse to load in a WebView at all, Tor traffic is slow and sometimes blocked outright, and
  disabling JavaScript breaks many pages.

- All this touches UI from background request threads, hence the `ViewUtils.isSafeContext(context)`
  guard + `runOnUiThread` pattern repeated everywhere. Keep it when adding code to these classes.

## Networking

`ViewerRequestScope` owns intercepted calls and acquired responses for one viewer
workload. App-directed navigation/reload, admitted renderer main-frame requests,
pause, destruction, renderer loss and
observed Tor state/generation invalidation retire existing handles. Resume opens
admission without replaying cancelled work. Registering a call or acquiring a
response after invalidation disposes of it. Successful response streams remain
owned until EOF/close; status rejection, conversion failure and debugger DROP close
acquired bodies. Reads check workload validity before and after receiving bytes.

Two process-wide fixed workers drain cancellation and body-closure queues separately;
an unread body's potentially blocking close cannot delay cancellation of another
call. Each pump schedules at most one drain; resource queues are proportional to
owned calls/bodies awaiting disposal, rather than capped queues that discard cleanup.
Cleanup runs outside scope locks and off the UI thread. Cancellation cannot undo a
request already sent or a cookie-store write already submitted.

Request-specific inspection, status, counters and cookie feedback recheck the captured
handle on the UI thread. Obsolete debugger waiters are woken and rejected before
execution/delivery. Debugger selection and timeout semantics are P-029's queue and prompt.
Workload handles are not authenticated browser document identities: late callbacks
admitted after replacement and page-start/finish provenance remain outside this
boundary. Local archive handling still follows its existing path.

The response adapter preserves a nonblank ASCII reason phrase and substitutes
`HTTP response` when it is absent, blank or non-ASCII. HTTP/2 supplies no reason
phrase, while Android WebResourceResponse requires one. The fallback changes only
this metadata; actual status, headers and body remain unchanged.

`TorUtils` constructs clients synchronously without DNS or network I/O. Production
Tor browsing uses the actual controller-discovered loopback endpoint; the legacy
fixed `127.0.0.1:9050` client remains for transport-only compatibility checks and
is not a readiness signal. Requests are gated when created and again after any
debugger pause before execution, rejecting obsolete connection generations.
Viewer calls pass through `RedirectCookieUtils`, which derives a client sharing
the selected client's transport resources and adds a per-hop network interceptor.
The first exchange retains its Cookie headers. Following exchanges strip cookies
across the initial scheme/host/effective-port boundary. Within that origin they
retain eligible original pairs; top-level page calls may additionally send cookies
accepted from that original site's responses during the same call. CookieManager
is an eligibility check, not authority to add pre-existing destination credentials.
Top-level response Set-Cookie lines from the initial origin are stored individually
with bounded callback confirmation; subresource/XHR and cross-origin storage are
not enabled by this path. Failure must not replay a call or choose direct transport.
The original selected client remains the identity used by the Tor generation gate.
`RedirectReferrerPolicy` also tracks referrer limits per call in both interceptor
paths. The first exchange preserves WebView's supplied header; redirect response
policies constrain subsequent headers without restoring information already removed.
Until an explicit redirect policy is known, follow-ups preserve existing forwarding;
the source document policy is unavailable and no additional default is inferred. This changes wire headers, not the renderer's URL/origin or DOM referrer.
See [P-022](plan/tickets/P-022-redirect-referrer.md) for validation and limits.
See [P-014](plan/tickets/P-014-session-cookies.md) for implementation evidence and
cookie-store timeout/replacement limits (one already-submitted native write can
finish after timeout; no request replay follows). URL matching is not full browser SameSite,
partitioned, third-party or fetch-credentials policy.

RedirectCookieNoticeState gives intercepted requests a page token and lifecycle
epoch. App navigation reserves its token before loadUrl, main-frame interception
adopts it, and renderer-initiated main requests (including POST) start their own
token. Resources arriving while a different explicit load awaits its main request
cannot spend that new page's notice. onPageStarted does not reset this state:
the interception/notice may precede that callback. Actual cookie removal posts a
main-thread claim, once per current token, for a transient info_layout row.
Its base duration is five seconds, extended by the accessibility timeout API on
API29+; its text is a polite live region. Pause, destruction and a new navigation
dismiss it. Old request tokens/lifecycle epochs cannot redisplay it after resume. An
issued-cookie-use notice has its own once-per-page claim; blocking can replace it,
and a blocked page never downgrades to the informational issued-cookie notice.

The inspector exposes main-frame/redirect flags but no document/navigation ID.
Already captured requests can be rejected as stale; an old-document resource whose
first interception arrives only after the new main request cannot always be
distinguished from that new document's resources. This token model does not claim
complete provenance attribution for that provider boundary. See P-012's prepared
ordering/lifecycle/provider checks before treating the UI behavior as verified.
Neither client installs
an HTTP logging interceptor. Viewer callbacks suppress the bundled inspector's
routine URL/local-request logs and use fixed application error diagnostics; in-app
inspection details remain available. This does not suppress page console output,
platform logging, or malformed-input bridge diagnostics; see
[the logging boundary](SPEC.md#b-5-routine-network-logging).

`RequestUtils.websiteVisitRequest(context, url, enabledTor)` is the single decision point for
opening a link: Tor on → in-app `WebActivity`; Tor off → Chrome Custom Tab, falling back to
`WebActivity` if no browser resolves.

## Persistence

- **Realm** (legacy `io.realm` 10.19.0) for the address book. One entity, `model.UrlRecord`
  (`@PrimaryKey url`, `@Index topic`), accessed only through the static `model.UrlRecordDao`, which
  opens and closes a `Realm` instance per call and returns detached `copyFromRealm` copies.
  `App.onCreate()` installs the shared `AddressBookDatabase` configuration, retaining
  schema version 1 and UI-thread writes. It has no destructive migration fallback
  or automatic startup compaction. Unsupported versions/shapes fail without a reset;
  future supported schema changes require explicit, tested migrations.
  Every DAO operation closes its Realm and reports a fixed-message
  `AddressBookException` on storage failure, without exposing Realm diagnostics.
  The list displays an unavailable message instead of an empty book; detail loads
  disable Save after failure. Failed saves keep drafts and failed deletes keep
  records visible with localized feedback. New record drafts may be entered, but
  a failed write never closes the screen as if saved.
  Bookmark create/edit saves check exact destination occupancy inside the mutation
  transaction. An edit supplies its original key: same-key saves update it; a rename
  inserts the edited destination and removes the source atomically. Collision and
  missing-source results remain distinct from storage failure. Schema stays at 1.
  Detail retains its original identity/mode, all draft fields and localized feedback
  across Activity recreation. List launches mark existing edits explicitly; viewer
  bookmark launches can intentionally prefill an add draft when the URL is absent.
  Copy/Visit remain edit-only and validate the visible URL without saving; Delete
  targets the original identity. `BookmarkUrlValidator` checks HTTP(S), host syntax
  and port locally, including Unicode DNS and IPv4/IPv6, while stored/copied/opened
  strings retain their entered form. Last-save timestamps change on successful Save.
  See [D-2](SPEC.md#d-2-bookmark-editing) and [P-037](plan/tickets/P-037-bookmark-editing.md).
  The address-book transfer button launches non-exported `BookmarkTransferActivity`.
  `BookmarkTransferCoordinator` owns one no-queue background worker, application
  context, immutable bounded stage/DTOs, session token, selection and terminal state;
  the Activity polls while resumed and never lives inside the retained coordinator.
  Rotation reattaches by token without replay. Final departure cancels before
  transaction admission; an already admitted explicit import may finish afterwards.
  `BookmarkTransferCodec` strictly streams JSON v1 and `BookmarkTransferPreview`
  classifies every row. DAO export traverses unfiltered native-sorted managed results
  inside one worker read version; occupancy analysis retains equality/conflict markers
  for incoming identities rather than copying the book. Create-only batch import
  validates and checks every selected identity before inserting within one transaction.
  Schema remains 1 and manual edit timestamp behavior is unchanged. See
  [D-3](SPEC.md#d-3-local-bookmark-export-and-import),
  [format/bounds/provider limits](bookmark-transfer-format.md) and
  [P-039](plan/tickets/P-039-bookmark-transfer.md).
- **SharedPreferences** via `utils.SharedPreferencesUtils` only (Tor on/off, JavaScript, Safe
  Browsing, language). Add new settings as a constant + getter/setter pair there; the file is the
  de-facto settings schema.

## Localization

The app forces its own locale rather than following the system: `LanguageUtils.updateBaseContextLocale`
wraps the context and user-facing Activities use or inherit `attachBaseContext` locale wrapping — new
Activities must preserve that behavior or they render in the system language. `App.onCreate()` seeds the
preference from the device locale, falling back to `en`. Shipped languages are `cs`, `en`, `es`, `ru`
(`values-*/strings.xml`); adding one means a new `values-XX`, a button in `SettingsActivity`
(`onCreate` + the `onResume` switch), and the `Set.of(...)` in `App.onCreate()`. Language changes are
applied by relaunching the activity (`recreate()` / restart intent).

## Product background

The previous guide records pURL as the author's solo learning/hobby project,
published on Google Play, with pragmatic Activity-based code. It also records
unimplemented ideas: biometric/PIN protection, an encrypted second Realm for secret
records, and non-Latin URL checks. These are ideas rather than accepted requirements.

The author's posts are retained as optional background links from the previous
guide; their contents were not fetched again during this setup. The guide notes
that the API exposes article text inside a `<pre>` block:

- [Original pURL overview](https://free2z.cash/api/zpage/purl-clean-the-url-from-tracking-query-parameters)
- [Version 1.1.0 overview](https://free2z.cash/api/zpage/purl-the-newest-version-v110-was-released)

## Optional viewer experiment

The separately packaged `viewerLab` module is included only with
`-PpurlViewerLab=true`. It compares adapter, app-local CDP and bundled GeckoView
inspection against synthetic loopback fixtures; it is not used by any production
screen. Its diagnostic controls and native cookie policies do not amend the product
contract. See [design](design/viewer-lab.md) and
[P-018 evidence](verification/P-018-viewer-lab.md) before drawing conclusions.

## Bounded redirect delivery (P-025)

`RedirectHandoffRegistry` retains final GET responses for top-level redirects under
the original request handle. A one-use header token delivers the response at its
destination URL without another fetch or cookie write. Lifecycle and transport
checks guard delivery; cancellation/30-second expiry retire retained bodies.
Reserved target URLs survive ticket consumption until WebView destruction, so
missing/stale markers fail instead of fetching. Explicit app Load/Reload authorizes
a fresh GET; arbitrary page revisits can fail. Active tickets and lifetime targets
are bounded at 16/256. Internal headers are removed before network construction.
Frames/script redirects and final non-GET redirects fail with localized 502
feedback, without an extra retry. Nonredirect frames stay embedded. App-driven
response delivery can leave DOM referrer empty; B-7 wire limits remain intact.
This is an intercepted-response control, not native traffic containment.

Renderer main-frame admission pairs notice attribution and atomic request-scope
replacement under `navigationAdmission`; form POSTs do not depend on the override
callback. Retained internal claims keep the original handle instead of replacing
it. Handoffs also carry the originating notice token as an obsolete-page rejection
signal. Queued load issuance shares the admission lock; provider work remains
asynchronous and cleanup remains off the UI thread. This prevents a delayed earlier
form from actively navigating over a newer admitted page.
