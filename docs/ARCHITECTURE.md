# Architecture reference

Detailed reference consolidated from the previous Claude guide and checked against
source during agent setup on 2026-10-01. Shared working instructions live in
[AGENTS.md](../AGENTS.md); read the relevant sections here for subsystem changes.
Behavior descriptions reflect the current implementation, not device verification.
On2026-10-19 the user selected P-053's DNS warning fallback: retain the stock
viewer and user's existing VPN, make the measured Tor/I2P DNS-hint limitation clear,
and keep B-13's passive VPN observation separate from DNS Not tested. No production
VPN, engine/isolation migration or active leak-test endpoint is selected. Ordinary
Direct DNS is expected network behavior; a hint outside the selected Tor/I2P route
is a separate exposure. The warning wording now explicitly allows possible external
VPN protection without claiming that this session was verified. Current four-locale
ordinary status/notice checks and the large-font/landscape layout check pass in
their recorded API30/36 cells; they establish presentation, not DNS/VPN protection.
Settings, Direct and Nym share the Web DNS picker. Tor and I2P warnings
retain the Android DNS-hint limitation without a provider shortcut because
their destinations are resolved within their own routes.
The VPN diagnostics below remain scoped historical investigation evidence.
The subsequent user-authorized narrow DNS-prefetch investigation is excluded in
`app/src/dnsPrefetch/` and adds no shipping response filter. Its bounded source-range
HTML patch removed ordinary static-hint queries in scoped API36 observations,
but DOM/write/innerHTML/srcdoc/Link-header hints still emitted outside DNS. Both
Android trials failed final fixture health after rejecting the Google Autofill
endpoint during controlled Tor form cases, including the unfiltered baseline.
All finite page/security assertions reached passing receipts, but neither trial
is an admitted privacy/compatibility pass. No endpoint forwarding or payload
observation is claimed. Keep the warning; see
the negative investigation record (local `verification/P-053-dns-prefetch-suppression.md`).
The excluded P-053 `dnsVpn` overlay is an explicitly approved disposable-emulator
feasibility trial, admitted only by `test-dns-vpn.init.gradle` and the `--dns-vpn`/
`--dns-vpn-i2p-admission`/`--dns-vpn-i2p-bootstrap` runner modes.
Its scoped Direct/resolver evidence (local `verification/P-053-dns-vpn-feasibility.md`)
does not enable a production VPN or establish all-DNS protection.
The separately approved excluded `dnsSeed`/`test-dns-seed.init.gradle` and
`--dns-vpn-i2p-seed` mode source-pin original Controller/Service/counted TLS copies.
One original authenticated worker/fetch capability resolves only the fixed seed on
its captured pre-TUN Network. Scoped fresh bootstrap/real-page/Stop passed on API30
and API36; the complete functional hint+bootstrap case passed only on API36/WebView133
(API30/WebView83 lacked a positive hint receipt). Actual query ownership/cleanup,
network loss/revoke/crash gaps and production VPN/B-13 approval remain open.
The separate explicit `PURL_DNS_SEED_OBSERVATION=1` option uses a bounded launch-owned
host tracer and independent outside controls. API30 captured original fresh seed
questions inside its worker window; the missing WebView83 hint receipt remains a
failed gate. API36 expanded-trace boot timed out before instrumentation. Original
host forwarding identities/retirement are distinct from guest UID/netd ownership;
component success or packet silence cannot complete production DNS acceptance.
The separate `archiveCapture` androidTest-only overlay measures native MHT output
ownership through `test-archive-capture.init.gradle`/`--archive-capture`; it does
not enable production I2P archiving.
It now exercises the production-source `ArchiveNativeCapture` pipe primitive.
For WebView providers reporting Chromium major version 151 or later (regardless
of provider package name, including Google WebView, AOSP WebView, Vanadium,
Mulch, Cromite and OEM Chromium builds), `WebViewExportActivity` selects
`ArchiveContentCapture` backed by the non-exported same-UID
`ArchiveOutputProvider` (`content://` URI opened `"wt"` via
`ProxyFileDescriptorCallback`), avoiding Chromium 151's `O_NOFOLLOW` rejection
of `/proc/self/fd` pathnames while preserving the frozen archive limit and writer
retirement barriers. Earlier Chromium versions continue using
`ArchiveNativeCapture`.
The approved minimum is now Android11/API30. The primitive configures its
already-owned descriptors with public Os.fcntlInt; the temporary API26 JNI pipe
adapter was removed. Descriptor lifetime stays with the original collector.
The Activity now captures and parses bounded bytes before opening the save picker,
retains only a sealed one-use receipt across recreation, and copies those bytes
on its result. Import and export staging share the finite ownership registry;
content exports publish the original immutable file only after transfer readers
close. In the earlier P-053 checks, the Direct/scripts-off capture/rotation/provider/export/offline-reopen
case and the full15-method ordinary archive-transfer/lifecycle class passed on
API30/x86_64/4KiB/WebView83. Held-callback failures are controlled fixtures. The
four-method actual native small/overflow/cancel/late-claim primitive trial also
passed on that cell with original descriptor/writer retirement and normal cleanup.
Shared capture now admits an I2P viewer only with its exact current renderer/native
lease/route; these checks repeat at native dispatch. The opt-in ordinary
`--i2p-archive` profile historically passed both real-network methods on that API30
cell. P-053 revalidation covered real-page capture of
98362 bytes, recreation/background retirement, sealed export and exact offline
reopening, plus a separate 144-byte local parent launching one real I2P child after
original renderer/reader retirement, full Stop and explicit same-byte recovery.
The captured MHT is not the child method's parent fixture. Earlier failed child
attempts remain recorded in scoped evidence (local `verification/P-053-i2p-archive.md`).
Full P-053 review and main integration remain open.
Actual DocumentsUI/all-provider and additional runtime coverage are not established.
The branch's archive-child handoff now distinguishes Direct/Tor/I2P explicitly
through ArchiveChildRoute and the original bounded ArchiveOnlineActivity grant
registry. I2P consumes an exact one-use component/destination entry ticket in the
existing I2pVisitActivity; only its process-local object survives recreation, and
Start/Load remain fresh explicit actions. Both ordinary snapshot and Raw parents
reuse their renderer/native retirement and local recovery flow. This child extension
has compiled and passed four JVM route cases and seven actual local grant/entry
cases on the Android11 emulator, including one use, tampering, controlled expiry,
shared capacity, recreation and cancelled/refused Start. See
scoped evidence (local `verification/P-053-archive-children.md`). Actual ordinary parent
WebView/reader retirement/native IDLE before the real child and exact offline
recovery after Stop/recreation passed on API30. The later7-case local adverse class
also passed pending Cancel/pause/recreate/close, controlled launch failure, actual
proxy-clear completion ordering and four locales. Full13-case ordinary Library UI
passed on that guest, including Raw->I2P local entry/cancelled Start, original Raw
reader retirement/explicit same-byte recovery and existing Raw->Direct/raster/
Keep/Delete checks, cold source labels and retired selection-row refusal. Current
API36 Library13 passes; current API30 full13 was interrupted and remains partial,
with both affected Raw label/child-reader singleton checks independently passing.
Current API36 failed-clear quarantine/late-callback/local-recovery also passes.
The independent current real capture/child cases also pass in their exact API30
scope above. Full P-053 acceptance still requires review and integration.
The selected P-053 debugger uses published OkHttp/shared pooling and both HTTP
protocols under the approved running-clock B-12 contract. Actual API30 owned-I2P
Stop, logical capacity, network loss, expiry warning/refusal, native form and
subresource epoch/off-on cases pass with their recorded sources/artifacts and
original retirement. Current paused-screen loss also passes, with a real
noninteractive power event, original retirement, fresh-Start requirement and no
replay. The current API36 real-I2P resource/epoch/Stop case also passes with
original TLS/body, targeted stylesheet DROP, off/on without re-pause/replay,
verified retirement and preserved identity/data. This is actual x86_64/4KiB with
WebView133; it is not an all-provider/ABI or I2P HTTP2 claim. Current ordinary debugger13 passes on both API30/WebView83
and API36/WebView133, with controlled adapters and actual WebViews. Those adjacent
checks do not establish native Tor/I2P transport. The host fixture can explicitly
reuse bounded public peer records through its existing initialized-netDb branch;
this copies no Android identity/state and changes no Android bootstrap policy.
See debugger evidence (local `verification/P-053-debugger-resource-gate.md`); full independent
review and local integration remain gates.
The [product specification](SPEC.md) defines intended behavior; design notes (local `design/README.md`)
describe proposed changes. Existing defects described here do not override that contract.

## URL cleaning (the core)

`ParseURLUtils.parseURLWithParams(url)` separates the base, ordered parameter
occurrences, and an opaque fragment suffix. `rebuildURL` is the shared reverse step.
Each `Parameter` retains raw key/value text, whether it came from the fragment, and
its own `shouldBeAdded` flag. Parameters default to dropped. `ParseURLUtils` uses
`FastCleanEnum` to identify essential keys (YouTube `v`, search `q`, etc.).
For duplicate keys it prefers the first nonempty value. On Google
`/maps/search` and `/maps/search/` it also selects the first literal `api=1`
and first nonempty `query` only when both exist. YouTube `v` remains opaque
and must be nonempty. On YouTube `/watch` with a video ID, `/playlist` with
a playlist ID, and `youtu.be/<id>`, the first valid `list` and `t` can also
be selected. Playlist and short-path IDs use ASCII letters, digits, hyphens
and underscores. Times use decimal seconds or ordered h/m/s components.
These new checks decode values once for validation only. Selection marks
original rows without rewriting their order, spelling or fragment.
`FastCleanEnum.forUrl` parses the authority with `URI`,
normalizes host case and a trailing DNS dot, and matches listed domains or their
dot-delimited subdomains. Country variants are bundled offline, never inferred
from a provider label or public suffix. Malformed/partial/non-HTTP input does not
activate a default; source syntax is not rewritten. See the
domain evidence and extension rules (local `design/cleaning.md#known-site-query-defaults-p-011`).

Ordinary fragments stay untouched. `FragmentQueryRules` explicitly recognizes flat
`#name=value&…` fragments on `novinky.cz` and its subdomains, matching the actual
HTTP(S) host. These occurrences can be toggled but always rebuild after `#`.
Unknown hosts and route-style fragments stay opaque. See
the cleaning design (local `design/cleaning.md`) for exact recognition and extension rules.

The editor and clipboard route both call the shared rebuilder. OpenLinkActivity
forwards to the editor; its unused duplicate fast-clean/rebuild methods were removed.
Editor keep/drop updates serialize the current occurrences without reparsing or
reapplying defaults. Source changes/reset create fresh defaults; saved Activity state
preserves selection, source, output edits, explanation provenance and detail visibility.
`CleaningSession` owns immutable ordered editing states and bounded Undo predecessors
on the UI thread. Default explanations follow the parser's actual first selected
occurrence for each key; explicit Keep/Drop stays manual even when returning to a default value.
Direct output edits carry a warning until source editing, Keep/Drop or Reset rebuilds.
The session has no View/Activity references and is retained through custom
nonconfiguration state. Only the current draft enters saved state: fresh process
restoration has empty history. Field changes group until focus/control/recreation;
Undo restores complete prior state and never calls outgoing actions. Deterministic
UTF-16/scalar snapshot payload is limited to 20 predecessors/256 KiB, including
active groups; whole-step eviction and visible oversized interruption retain the
current input without truncation. `CleaningDraftState` stores the current source,
an output delta using common UTF-16 prefix and suffix lengths, two bits per
occurrence and the current selections. The input fields do not save redundant
framework text snapshots. The decoder accepts earlier full-string and array
drafts. This reduces parcel size without imposing a size limit. Arbitrary
unrelated large source and output edits can still exceed Android transaction
budgets. See P-040 (local `plan/tickets/P-040-cleaning-explanations-undo.md`).

`CleaningRowsLayout` keeps the existing editor ScrollView, header and skin-specific
row layouts while constructing parameter rows near the viewport or as keyboard and
accessibility navigation reaches them. The complete session remains authoritative;
unvisited rows use estimated heights rather than placeholder Views. Each constructed
row stays attached until its source generation changes, preserving its native text
selection, focus and explanation controls. This bounds initial row construction, not
resident Views after visiting every occurrence: full traversal can still retain O(N)
rows. Exact generation/row ownership rejects retired actions and explanations.
Measured heights preserve a logical reading anchor through one coalesced scroll
adjustment owner; a newer scroll, source or detach invalidates pending work. Saved
view state records a logical row/offset and the outer pixel position, not the height
table or Views. The test-only `CleaningTestRows` navigator reaches logical occurrences
through the production focus path; attached-child ordinals are not a parameter index.
These ownership checks do not establish device gesture, TalkBack or frame-timing
acceptance, and do not resolve the separate long-URL native text-layout cost.


## Entry points (all declared in AndroidManifest.xml)

| Trigger | Activity | Behaviour |
| --- | --- | --- |
| Launcher | `ui.MainActivity` | Shared Home draft. Clean requires a nonblank link (refusing blank input inline on Home) and opens `PurlActivity` via an Activity Result contract so confirmed Clear returns to and clears only the originating Home when its draft still matches. Visit opens `VisitActivity` with the populated draft and its initial route. The Home Menu and navigation open their existing Activity owners. |
| Text selection ("pURL - cut") | `ui.preprocess.ClipboardActivity` | silent clean, result straight to clipboard + toast, no UI |
| Text selection ("pURL - edit") | `ui.preprocess.ContextActivity` | forwards to `PurlActivity` for manual editing |
| Share sheet (`ACTION_SEND`) | `ui.ShareActivity` | forwards the exact text and share action to `PurlActivity` |
| `ACTION_VIEW` http/https | `ui.preprocess.OpenLinkActivity` | always forwards the exact input to `PurlActivity`; no automatic visit |

The hostless VIEW/DEFAULT/BROWSABLE HTTP(S) filter declares generic browser handling
so pURL can be selected through Android's Default apps > Browser app settings.
This role is local to Android and requires no Play listing. The P-056 implementation
removes the previous wildcard host; offline API30/API36 Settings selection and
implicit-link entry passed with excluded no-INTERNET fixtures. Incoming links remain
editor-first regardless of the global Tor preference and grant no network action.

The preprocess/share activities are UI-less routers: they read the intent, put the URL in an extra
and `finish()`. Intent extra keys are public constants — `ViewUtils.URL_TO_PROCESS`,
`WebActivity.URL_TO_LOAD_IN_WEBVIEW`, `AddressBookDetailActivity.EDIT_URL_DETAIL` / `EDIT_URL_NAME`.

Only the share router forwards `ACTION_SEND`. The current editor retains the
original message with its ordered `RawSharedLinks` candidates across rotation.
A fresh owner derives candidates from the original Intent without replaying a
choice. A caption or multiple links start as literal text. Choose link opens
a transient sheet, with the original message below the links. A different
selection is one source edit. Copy and Share use the exact output, including
a whole message. The whole message cannot be saved as a link or visited.
The editor stays open when launching the chooser. Home and Cleaning reject
blank whole-draft pastes without trimming nonblank text. After shared-message
extraction, Cleaning validates one address locally with BookmarkUrlValidator.
Only its unpadded core goes to the parser. Defaults, toggles and Reset restore
the exact outer whitespace. This does not relax opening or Quick Clean admission.
Other text stays literal and editable with a localized explanation. Legacy draft
arrays retain their original automatic and manual choices across compact re-save
until Reset or a new source applies current defaults.

`PurlActivity` re-parses edited source text and renders one row per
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
| Home: link field, Paste, Clean, Visit, Settings and Menu | `MainActivity` with `HomeRoutePicker` |
| Home Menu: Saved, offline page, Library, Transfer, Guide, About, Exit and Close | `MainActivity` |
| Visit: link field, route controls and Open | `VisitActivity` |
| "pURL": Original URL + Edited URL + Control Panel (TOR status, DETAIL / PREVIEW / SHARE) over the parameter rows | `PurlActivity` |
| "Preview": URL bar, fixed route, Direct network checks / Tor stage, main-page state, Network details, Load/Retry/Cancel/Close, request count, `Advanced ▾`, Status line, WebView | `WebActivity` |
| Viewer Save sheet — Add to Address Book / Download MHT archive / Extract selected content / Close | `WebViewExportActivity.createSaveDialog` |
| Advanced panel: Enable Debug, STEP / DROP / RUN / RELOAD, Console Log, Request + Response info | `WebActivity.setAdvancedLayout` |
| "Address Book": topic filter chips ("All" + topics) over the record list, "+" to add | `AddressBookActivity` |
| "Add Address" / edit: Name*, Topic, URL*, Description, SAVE (+ visit / clipboard / remove when editing) | `AddressBookDetailActivity` |
| "Bookmark transfer": Import / Export all, counts, selected new rows and Apply | `BookmarkTransferActivity` |
| "Private library": import/selection/review, Keep/Delete, explicit Send live/Receive live, code/offer/Cancel and opaque warned Save | `PrivateLibraryActivity` |
| "Sharing servers": Official Magic Wormhole servers / Custom servers, mailbox WSS URL, file-relay host/port, canonical pair, Save / Restore | `SharingServersActivity` |
| "I2P trusted names": local names, Add / Replace / Delete / Clear address list and exact confirmations | `I2pNamesActivity` |
| "Mixnet Settings": saved Entry and Exit choices | `NymMixnetSettingsActivity` |
| Nym viewer: eligible Connect and open or separate Start and Load, Preview and Debug Info, Tools and Network | `NymVisitActivity` |
| "Settings": Connection, Size limits and App groups, Web archive limit and File transfer limit editors, focused Browsing, Appearance and Screen protection pages, Language and Help menu sheets, Sharing servers / I2P addresses / Mixnet Settings destinations | `SettingsActivity`, `SettingsPresentation`, `SizeLimitSettings` |

The Home Menu’s offline-page command opens `WebActivity` in import mode, showing an
offline file chooser. Archive export goes through the system file picker (Download
by default) with the auto-generated name
`website-<host>-v_<dd-MM-yyyy_HH-mm-ss>.mht`, and the success dialog reports the app-private copy
under `Android/data/crypto.crab.app.purl/files/SavedWebArchives/`. A dropped or failed adapter request returns a localized plain-text error with
HTTP status 502 and `Cache-Control: no-store`; it is not a site response.

On an eligible loaded page, **Extract selected content** uses the bounded native archive
collector to prepare a temporary, app-private snapshot. The Library composer reads
only the sealed snapshot. It starts with no selection and no inferred attribution.
This action skips the document picker and the SavedWebArchives export directory.
The existing preview, Keep and Send decisions remain separate.
Save belongs to the displayed renderer, address and capture generation. A same-origin
history update on a Direct, Tor or I2P document can change its Save address
without changing network or reload authority. During loading, an inline
`replaceState` can advance `getUrl()` before the original history callback.
For a non-reload callback on these routes, `ViewerPageState.originalEntry`
can record the current request token if navigation is in progress, the response
has been observed, the callback matches both the request and `getOriginalUrl()`,
and the displayed URL has the same scheme, host and port. The rewritten URL
still needs its own matching displayed history callback and finish. Errors,
replacement and route checks retain their existing effect. Nym keeps its exact
address check. Observed address changes retire both unsealed Save actions,
even on a round trip. A bookmark-only sheet may survive the same address
loading without gaining capture actions.
The single-use Library handoff requires the original live storage binding at
preparation, offer, claim and display. A recoverable late Preview or Edit failure
restores the charged selection from the same sealed source without recapture.
Native size, selectable text, page item count (including omissions) and structural
refusals use the existing failure dialogs. Library status 8 and local or aggregate
memory reservation limits use processing-limit feedback. Malformed input (7)
and storage capacity (5 outside memory reservation) retain separate notices.

## Browsing stack — three-level inheritance

P-049's approved onion contract is implemented. The reviewed foundation
(`ViewerDestination`, `NativeRouteBroker`, `NativeRouteConnector`,
`NativeRouteIdentity` and preconnection redirect admission) now has production
entry/viewer callers in the working tree. The coupled route/archive/UI change is
covered by the bounded independent integration review (local `verification/P-049-integration-review/report.md`),
including subsequent fresh-emulator evidence and minimum-API refusal checks.
Earlier contaminated runs remain historical failures in
P-049 (local `plan/tickets/P-049-public-onion-routing.md`). The review records source and
provider limits; it does not approve the unresolved P-050 popup capture gap or
establish DNS/Safe Browsing containment.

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
  security maintenance selects published 0.4.9.17. The AAR requires compile SDK
  37.2 and packages Tor for ARM64, ARMv7 and x86-64. The app uses those three
  ABIs. Static inspection preserves the public service and binder API. The native
  libraries require fresh runtime evidence. The existing service
  ownership and readiness/routing policy apply. See the P-036 ticket and verification.
- **TorActivity** subscribes only between `onStart` and `onStop`; state updates do
  not themselves navigate. The viewer retains its selected routing across
  recreation. Native Tor stays alive for the process lifetime: stopping/reopening
  an Activity does not unbind or restart it. This preserves the existing response
  to reported native restart failures without retaining Activity receivers.
  Turning Tor off for a new viewer does not stop the native service.
- **Viewer network display (P-052, B-13).** `ViewerNetworkDisplay` derives the
  compact Direct/Tor presentation from existing admission state. Tor Ready requires
  the current renderer member's exact native lease and verified current transport;
  controller READY alone shows viewer-route preparation. Direct has passive VPN,
  DNS leak Not tested and WebRTC leak Not tested without a routine bootstrap stage.
  Actual refusal remains compact beside the checks. The display does not acquire
  leases, start/retry Tor, change routes or authorize/replay requests.
  `DefaultNetworkVpnObserver` registers with the app-default network only between
  online viewer `onStart`/`onStop`, posts through the main Handler and uses
  `VpnObservation` registration/current-network identity fences. Unknown,
  no-default-network, VPN-reported and no-VPN-reported stay distinct. Network
  replacement discards old capabilities; delayed old callbacks cannot restore
  them. This creates no network traffic and establishes no VPN transport coverage.
  Local snapshot viewers do not subscribe. Details exposes observation scope,
  unavailable active tests, historical Tor/WebView privacy limits and service
  lifetime. Production I2P and active DNS/WebRTC tests remain separately gated.
  `ViewerPageState` owns a main-page UI observation separate from route readiness
  and request-debug text. Token-owned HTTP/TLS/request failures survive browser
  finish; adapter refusals do not report their synthetic HTTP 502 as a destination
  response. Actual intercepted HTTP error status takes precedence over provider
  status observations; subresource failures do not mark the page failed. Current renderer/work
  and existing cookie-page tokens fence intercepted results. Provider callbacks
  expose only renderer/URL, so arbitrary delayed callbacks for successive same-URL
  visits cannot be authenticated; no provider document ID is invented. Native form
  completion uses the provider's scoped observation, not adapter response proof.
  Not loaded/Loading/Loaded/Page failed is not an all-resource or byte-identity
  guarantee. Cancellation retires the existing pending page work without replay
  or engine shutdown. On Tor and I2P the original cancel action stays outside
  collapsible notices and reads Stop loading during page work. ViewerPageState
  tracks foreground wait time for each navigation. The initial request adopts
  the prepared wait, redirects retain it and a replacement starts a new wait.
  After 25 seconds of uninterrupted eligible waiting the same row changes its
  wording. Debugger and consent waits are excluded. This display grants no
  network authority and says nothing about bytes transferred or time remaining.
  `hasFinishedDocument()` permits revealing a finished current document even
  with an HTTP failure such as 503. The failure label survives reveal. The Tor
  dock labels a fresh page reload Reload, independently of connection retry.
  `ViewerWait` maps observed route stages to the initial `VisitProgressPanel`.
  Its elapsed clock is silent. The I2P one-minute notice retains cancellation.
  At two minutes a plain connection continues with manual Load guidance.
  For Connect and open the original confirmation deadline controls expiry.
  Only the automatic-to-manual transition makes the Load guidance a polite
  live update. Neither a timer nor the panel can dispatch a request.
  The Nym pre-Start shell (`nym_preparing_viewer`) has no connection panel.
  A starting worker and a ready worker awaiting a viewer lease
  (`nym_preparing`) can both show progress before page work.
  All new rows/actions are resource-backed in en/cs/es/ru,
  wrap vertically, and announce changed summaries politely without moving focus.
- **Entry and renderer routing (P-049).** `ViewerDestination` validates the raw
  destination before external dispatch or in-app navigation. Public valid v3 onion
  URLs require Tor; with the global choice off, the viewer's Open/Cancel decision
  precedes Tor startup and leaves the preference unchanged. I2P entries dispatch
  to the separate fixed `I2pVisitActivity`; unsupported syntax and invalid onion
  inputs refuse. Every online renderer acquires a fixed native route
  lease before loading, including Direct viewers. The coordinator owns the sole
  renderer-member registry and proxy configuration; `NativeRouteRuntime` owns one
  bounded broker lifecycle worker. Compatible renderers share a cohort, while a
  conflicting route cannot evict an existing owner. Tor identity includes the exact
  current controller generation, numeric SOCKS endpoint and selected client through
  `TorController.ReadyRoute`, captured before pending route acquisition so that
  transport loss destroys that owner before cancelling its callbacks.
  Native broker CONNECT and adapter redirect admission
  check destination/route before connection. Failure never authorizes Direct fallback.
  Providers without required native proxy support cannot open an online in-app
  viewer. The domain-only network-security configuration permits HTTP for onion
  and I2P with their applicable route policies. It also carries five exact public
  host exceptions for the Nym SDK's directory certificate-revocation lookups.
  These public exceptions exclude subdomains and leave the default Android policy
  in effect for other public hosts.
- **First connection (B-1).** `ViewerStartChoice` defaults to Connect and open
  only for eligible new I2P and Nym visits. Confirmation authorizes one initial
  GET for the exact address after readiness and before expiry, tied to that
  foreground attempt and its first admitted renderer. Advanced offers an
  unchecked, per-dialog choice that changes the action to Connect only.
  Plain Start, Connect only, shared joins and recovery all require explicit Load.
  Recreating or leaving the viewer never restores an unspent grant.
  A new I2P viewer checks local names even when another viewer owns a live
  preparation. A busy timeout leaves Refresh, and joining requires fresh
  confirmation. For a new generation `observeIdentity` checks local evidence
  before the dialog. `requirePublicEnrollment` checks the saved record and
  file shapes. Ambiguity blocks Start. First creation requires an unchecked
  consent box and Start rechecks authority. For either choice, PendingStart
  captures elapsed realtime and the original parent network token and revocable
  fence at confirmation. The local identity/address read shows elapsed time and
  Cancel. Its 60/120-second notices and ten-minute limit use the same origin
  as generation startup and the forty-minute ceiling. The thirty-minute session
  still begins at first full readiness. Losing the interval permanently denies
  handoff, even after restoration. Cancel, pause and timeout invalidate the
  pending action without pretending the physical reader has closed.
  After Stop, reconnect guidance separates Start from Load. A recreated viewer
  with deferredNames can use one explicit RecoveryStart after verified retirement
  to recheck the local list read-only and reach plain confirmation. Stale or busy
  observations require Refresh. Admission failures surface their own reason
  and require explicit retry. No callback joins another generation. `I2pStopDelivery` can retry a
  failed STOP transaction once against the same target. Successful delivery
  never establishes worker retirement or proxy clearing.
- **Nym viewer (P-063).** An explicit Visit or viewer route choice opens
  `NymVisitActivity` with one fixed Nym route. `NymVisitController` owns one
  confirmed Start and watches its original default network. A private
  `NymWorkerService` owns the embedded SDK and its proved listener and broker.
  An unarmed renderer holds no destination authority. Explicit Load or the
  confirmed one-use initial action activates the original route and matching renderer lease after the
  worker acknowledgement. A transient pause drops an interrupted navigation
  while the session remains Ready. Actual Stop, backgrounding, configuration
  recreation and network loss revoke admission and retire the original worker
  and renderer. A later visit requires explicit actions.
  The Nym destination relay accepts TLS openings on the admitted public
  host and port. WebView and OkHttp still verify the server name and certificate.
  SDK certificate-revocation fetches operate independently of the viewer broker.
  The release qualification record (local `verification/P-063-nym-release-qualification.md`)
  records the runtime admission rules, directly exercised cells and optional
  provider exclusions. `NymReleaseAdmission` admits ordinary non-debuggable
  Android 11+ (API 30+) builds across all supported app ABIs (`arm64-v8a`,
  `armeabi-v7a`, `x86_64` — 4 KiB pages on 32-bit and 4 KiB or 16 KiB pages on
  64-bit) that package `libpurl_nym_native` for the running process when the
  active Android WebView provider is not excluded and reports `PROXY_OVERRIDE`,
  caching provider capability checks per
  `(packageName, versionCode, lastUpdateTime)`. Consented scripts-off native
  Forms follow basic Nym admission (`PROXY_OVERRIDE`); consented script
  networking additionally requires a matching provider-keyed
  `DOCUMENT_START_SCRIPT` check for document-start WebRTC removal, while
  preserving each feature's separate renderer/route checks and user consent.
- **Renderer lifetime (P-049).** Each actual WebView owns fresh matcher, request
  scope, retained redirects, cookie notices, route lease and snapshot readers.
  Retirement cancels work and blocks/stops the view before actual destruction;
  only successful destruction releases readers and the native member. A failed
  destruction or unproved broker stop retains the barrier. Proxy clear must drain
  before a different cohort can start. Retry can create an empty replacement after
  successful retirement and recheck its route, but does not replay the prior GET or
  form. Archive-local renderers acquire no online route and do not start Tor.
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
  Copying uses the Web archive limit frozen for the operation (S2 and S6).
  `ArchiveDocument` accepts supported standalone HTML
  or flat MHT based on bytes, with bounded MIME structure and decoded HTML. The
  first MIME part must be HTML, and any explicit root must name that part, matching
  the measured WebView renderer. Unsupported/ambiguous format rejects the import;
  accepted snapshots can have unavailable or limited link indexes. P-049 separates
  snapshot ownership from renderer lifetime: `ArchiveSnapshotOwners` retains a
  committed immutable snapshot and index through a custom non-configuration object,
  with no Activity/WebView reference. A reader attaches before local loading, and a
  new candidate commits only after that load is issued; cancelling B retains A.
  Producers release in their actual completion path, readers after actual renderer
  destruction, and bounded cleanup runs off the UI thread. `ArchiveSnapshotNamespace`
  uses incarnation/session locks and owned markers; `App` schedules old-owner
  cleanup only after positively identifying the main process. Configuration
  recreation can display retained local bytes without reopening the provider;
  process death loses the receipt and requires Import again, without automatic
  restoration of WebView history. A picker result before resume may wait for resume;
  active transfer pause/cancel/destroy suppresses stale navigation and feedback.
  P-053 additionally supplies a distinct process-local sealed `Exported` receipt:
  it consumes Ready without a renderer load, retaining the same immutable snapshot
  and owner reservation. One transfer reader per export is prepared off main and
  claimed separately from renderer attachment; retirement waits for that reader's
  actual stream-finally release. Cancelled/untaken preparation is reclaimed by the
  same cleanup owner. This ownership API is covered by JVM tests; capture/picker
  integration and production I2P archive enablement remain unfinished.
  The registry uses a separately locked export namespace under private
  SavedWebArchives. A sealed file may move to that namespace's fixed parent
  only after the original transfer leases retire. Existing destinations are
  refused. Temporary cleanup never scans the parent's saved files.
  Provider I/O cancellation remains best effort. Export retains the existing
  30-second WebView capture wait and private SavedWebArchives copy after successful
  content destination copy/close; file exports keep only the chosen destination.
  P-053's label implementation adds only an immutable declared `sourceKind` to
  `ArchiveDocument` from its already-parsed main-part Content-Location. HTML base
  and outgoing anchors cannot supply the source; standalone HTML/missing origin
  stays Unknown. Ordinary/Raw opening displays that declared category separately
  from Offline snapshot. No payload, provider, parsing admission, route or journal
  changes are needed for this projection. Actual capture/reopen and UI evidence
  remain pending in the P-053 ticket.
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
  visit. `ArchiveOnlineActivity` is a non-exported WebActivity subclass with a fixed
  confirmed route; an onion destination requires Tor even from a Direct archive.
  A different-route child first destroys the parent's local renderer while retaining
  its snapshot/index, then waits for native availability. A bounded one-use
  process-local launch receipt binds the exact destination, route and current Tor
  transport. Stale/cancelled receipts refuse without replay. Both Direct and Tor
  children require a matching native lease. Child recreation preserves its fixed
  route and requires explicit Load; returning to a suspended parent offers local
  snapshot display. This coupled lifecycle remains under P-049 runtime verification.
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
  P-007's API 36/WebView 133 investigation (local `verification/P-007-tor-coverage.md`)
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
  are sent as `&#65533;`, matching that encoder's error handling (P-027 (local `plan/tickets/P-027-legacy-control-chars.md`)).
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
  P-026 (local `plan/tickets/P-026-body-capture.md`).
- **Tor viewer containment (P-028, P-049).** Every online Tor viewer holds a
  `NativeFormProxyCoordinator` fixed policy-broker lease before navigation. The
  broker admits native browser TCP such as WebSockets and workers to the current
  Tor endpoint after destination and route checks. Until the
  lease is ready the Tor panel shows a localized preparing/busy/unsupported/failed
  state; no network content loads and there is no direct fallback. A route failure or the
  10-second timeout cancels pending navigation; Retry reacquires the route without
  replay and loading remains an explicit Load. Repeated controller updates keep an
  acquisition in progress, and a failed route is retried only by Retry or resume.
  Archive rendering is local, always scriptless and neither waits for nor starts
  Tor. Its confirmed online action prepares a separate fixed-route child; that
  child requires a matching lease before navigation. Refusal and recovery never
  replay the action. The local parent's recovery restores only its owned snapshot.
  Ordinary browsing retains the script-choice rules below.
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
  readiness). Route invalidation now cancels navigation and retires the renderer;
  explicit Retry prepares an empty replacement, and a separate Load authorizes a
  fresh GET. The earlier outage observation of scripts remaining on belongs to the
  previous renderer lifecycle. Same-document (fragment) commits while scripts are
  off also mark the document scriptless.
  Every intercepted Tor request also requires this viewer's ready route, so a
  browsing request cannot bypass that gate. Archive resources remain blocked even
  after readiness. The override is process-wide, so every online viewer owns a
  compatible fixed policy/generation lease. A conflicting Direct/Tor or destination
  policy is refused as busy before online navigation; another viewer cannot
  incidentally inherit the active route. Failed clears retain quarantine.
  `TorBrowserContainment` installs a document-start script that removes WebRTC
  globals in each realm and arms same-origin child frames (insertion APIs,
  `contentWindow`/`contentDocument`, parser-inserted frames via a
  `MutationObserver`). Without document-start support, scripts stay off in Tor
  viewers with an explanation. On API 36/WebView 153.0.8010.36 the coverage
  investigation measured no direct TCP and 0 UDP on 11 WebRTC escape probes in a
  scripts-on Tor viewer; CSP `webrtc 'block'` was not enforced. WebRTC removal is a
  page-level control, not a UDP guarantee. The override uses `socks://` (SOCKS5 at
  the fixtures). P-041 (local `verification/P-041-tor-privacy-measurements.md`) measured
  successful native WebSocket and active service-worker exchanges through that
  route, and domain-address SOCKS delivery for the tested native destinations.
  Manual page DNS-prefetch nevertheless emitted direct system-resolver A/AAAA
  questions with Tor ready and unavailable. Static hints also leaked with scripts
  off; an off DNS-prefetch response header did not contain the measured static or
  dynamic hints. The P-049 special-suffix measurement (local `verification/P-049-special-suffix-dns.md`)
  on WebView 154 also observed ordinary resolver A/AAAA questions for synthetic
  onion and I2P static/dynamic hints with Tor selected, including scripts off.
  It used a controlled SOCKS route, not a native Tor circuit. Safe Browsing detected the official
  test threat on both routes; its Google/system-service lookup route remains
  unattributed. Other unmeasured native/DNS paths remain unverified, outside
  SPEC B-2's TCP requirement. See P-028 (local `plan/tickets/P-028-tor-containment.md`).
- **Scripts-off native forms (P-026, SPEC B-3).** No script can capture a body with
  JavaScript off, so after explicit per-viewer consent an uncaptured scripts-off POST
  is returned to WebView (`null`) and the browser sends the original body. The viewer
  shows a limitation notice, an adjacent viewer-only JavaScript choice and an
  explanation. `NativeFormProxyCoordinator` (main thread) owns the process-wide
  AndroidX `ProxyController` override and renderer membership. Both Direct and Tor
  online viewers hold fixed policy-broker leases; Tor's broker uses the exact ready
  SOCKS route without direct fallback. Conflicting routes report busy and failed
  clears quarantine configuration. Leases are released only after the WebView is
  blocked, stopped and destroyed. Unless forms
  are ready, scripts-off viewers set `blockNetworkLoads`. Interception still applies
  lifecycle/transport/route gates and STEP/DROP; response and redirect inspection is
  unavailable, and cookies/redirects follow browser rules. Consent and recovery never
  resend a form. Consented forms reuse that viewer's existing fixed route lease;
  consent does not create a separate proxy configuration. `configureViewer()` re-sets the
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

P-053's explicitly amended I2P debugger uses the published client with shared
HTTP1/HTTP2 connections. Each original Handle captures the enabled epoch before
its first checkpoint; later enablement cannot pause old admissions. A controller-
owned sixteen-slot logical budget spans renderers and old-generation app cleanup.
The original scope releases a charge only after producer exit, any later retained-
response body binding exits and actual owned Call cancellation/body closure;
uncertain or blocked disposal retains it. This
is app-owned request accounting, not a bound on shared OkHttp internals or proof
that a connection pool/task has retired.

Read-only worker connection observations travel in the existing authenticated
status receipt, bounded to sixteen rows and aged against elapsedRealtime. Actual
published public Call/Connection/socket events select the original accepted local
port and sticky worker incarnation. First binding requires a row strictly newer
than actual acquisition, preventing a cached old-port row from selecting time.
Shared traffic can refresh idle time; connection-active and existing session/
generation clocks continue running. A UI-only callback displays these actual
remaining intervals and the earliest observed limit, emphasizes the final15s and
updates an open long-wait prompt. Missing/stale timing stays unavailable; valid
applicable time is required before a response pause. A countdown never chooses a
debugger action. Actual body-read failure reports unavailable/possible expiry
without reconnecting or replaying; stale timing after STEP is not failure proof.
Native forms retain consent and pre-send-only inspection, with no invented native
connection/response observation. Direct/Tor behavior is unchanged.

The provisional I2P Controller now separates route revocation from actual WebView
destruction and client disposal. Successful destruction captures the original
client in an `I2pClientDisposals.Task`. One dedicated bounded worker performs
dispatcher cancellation and idle-pool eviction off main, separately from Stop
commands and kernel/writer observations. The scheduler scans the existing owned
renderer map, allowing one job/main completion at a time without an extra request
queue. Exact successful main-thread completion releases only that renderer's
member/session; worker failure/rejection, lost delivery or uncertain completion
retains ownership and blocks native retirement. Pending/blocked disposal never
claims proxy clear, native worker retirement or debugger-handle refund. This
correction has focused host evidence and actual original-worker API30 Stop,
network-loss, screen-off, expiry, capacity, form and resource/epoch checks. Exact
ordinary debugger13 and native-form26 classes pass on both API30 and API36 in
their recorded provider branches. The separately executed current API36 owned-I2P
TLS/resource/epoch/Stop case now passes97.310s with original process retirement,
retained stored identity/names and unchanged read-only base userdata. Its host uses
the closed owned passing server's normal identity/config and bounded public cache;
no Android data or transport clocks are substituted.

P-053 is locally squash-integrated into main. The current ordinary build
passes1240 JVM methods, lint and diagnostic exclusion. Actual API30/36 TLS
metadata/shared-H2 component checks retain their separate source/artifact scope.
Final independent round1 required corrected I2P Details capability text and
redirect-timing composition checks. Those corrections now have scoped API30/36
production-viewer TLS/debugger/retained-response and four-locale Details evidence;
controlled socket-bound timing tables are separate from actual worker-clock proof.
Production Java is unchanged since round1. Fresh-context Astra/high round2
approved all five selected areas, and local integration is verified. No push or
distribution admission is implied. See P-053 for the acceptance map and preserved failures.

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
The executing client's automatic redirect and retry engines are disabled. Ordinary
Direct/Tor calls retain the selected client's manual redirect policy; I2P explicitly
selects admitted HTTP/HTTPS traversal while keeping its selected client's automatic
follow-up flags disabled. Every followed destination still passes the same policy
and current-generation/native-lease checks before connection; final GET delivery
uses the existing one-use retained response without a display refetch.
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
See P-022 (local `plan/tickets/P-022-redirect-referrer.md`) for validation and limits.
See P-014 (local `plan/tickets/P-014-session-cookies.md`) for implementation evidence and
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

`RequestUtils.websiteVisitRequest(context, url, enabledTor)` classifies the actual
destination before opening it: invalid destinations are refused, I2P uses the fixed
`I2pVisitActivity` entry, valid onion keeps its original `WebActivity` entry, and
ordinary Tor uses the fixed-route `ExplicitVisitActivity`. Ordinary Direct visits
use `ExternalBrowserUtils`. Narrow HTTP(S) manifest queries make external browser
discovery available on Android11+. The helper excludes pURL's whole package and
non-browser/disabled/private handlers, preserves an eligible external default, and
otherwise opens the sole browser or an Android chooser of explicit browser components.
All targets retain the exact URL and Custom Tab extras where supported; none is an
implicit VIEW that can resolve back to pURL when pURL is default. The chooser uses
alternate intents so more than three browsers remain selectable. If no external
browser is available or launch fails, the existing explicit in-app viewer fallback
is used; cancelling a chooser starts no fallback. No external browser preference is persisted here.
See P-056 (local `plan/tickets/P-056-default-browser.md`) for scoped validation and remaining gates.
The Cleaning result groups **Web**, **Tor**, **Nym**, and **Browser** under
**Visit** in both Clear and Zorro. Each command uses the exact current edited
output. Web pins Direct in the in-app viewer, and Tor pins Tor. Nym uses the
fixed in-app Nym viewer for eligible addresses and retains its credential
decision and Start/Load gates. These commands apply to that visit and leave
the saved Tor preference intact.

For an ordinary address, Browser calls `RequestUtils.websiteVisitRequest` with
Direct selected. It can hand the address to another app even when the saved
Tor preference is on. The receiving app controls its own connection and
privacy settings. Unavailable or failed external dispatch uses the fixed
in-app Direct fallback. When local classification requires Tor for an onion
address or I2P for an eepsite, the Cleaning result shows only the required
command and uses its existing viewer, confirmation, and admission rules.
The shared dispatcher also classifies these destinations before any external
launch. Entry, rendering, and recreation grant no browser launch or request
authority. See P-067 (local `plan/tickets/P-067-cleaning-composition.md`).

P-056 is integrated into local main; see its
local integration record (local `verification/P-056-local-integration.md`). Builds, test-source compilation,
focused host tests and lint have passed within the
host validation scope (local `verification/P-056-host-validation.md`). Actual Android
browser-role/chooser/exact external handoff and cancellation checks passed on
API30/API36 with owned offline receivers; see the
offline record (local `verification/P-056-offline-verification.md`). Native compact/wide
normal/200% keyboard/IME/node checks also passed, with the
API30 disposable-guest font-cleanup qualification retained. The verified
permission-eligibility correction passed29 host cases and both API30/API36 native
protected-handler checks; fresh Astra/high review approved the bounded offline
change. Recorded Tor/I2P/fallback Intents do not establish live routing, consent UI execution or network behavior.
No SPEC or appearance preference contract changes are part of this composition.

The staged I2P transport integration uses `NativeRouteUpstream` for stream ownership
while retaining the existing Socket adapter for Direct/Tor. `I2pRouteConnector`
uses bounded internal-session lookup/connect and exact destination/port admission;
`I2pRoutePolicy` owns an immutable mapping snapshot. Pending acquisition remains
charged until its worker retires, including a revoked acquisition that returns late.
These classes alone do not enable I2P Visit or a router controller. The coupled
controller/private-worker/viewer integration and its scoped functional evidence are
tracked in the production acceptance index (local `verification/P-046-production-i2p-review/acceptance-evidence.md`).

`I2pOwnedSession` now owns the internal manager behind the connector factory. It
pins protocol/idle options, permits one initial connect, resets late streams and
requires every terminal callback to invoke non-returning private-process retirement
before upstream reconnect/destruction paths. `I2pProcessIdentity` supplies bounded
PID/start-time/UID retirement observations. The separate no-INTERNET diagnostic
proved real local-router rejection during a blocked connect, receipt validation
after Binder/kernel retirement, and natural owned cleanup on API36/x86_64/4KiB.
This accepts the terminal guard prerequisite only; its diagnostic adoption seam
does not prove a production controller, persistent reuse, resource enforcement
or viewer admission. `I2pGenerationDeadlines` is a reviewed single-owner timer
policy. The integrated controller and private Service apply its startup, session,
generation and configuration-reattachment deadlines.

The independently reviewed `I2pGenerationOwner` and
`I2pParentAdmissionFacts`/`AndroidI2pParentAdmission` components are now present in
ordinary sources. They model attempt ownership and collect Android lifecycle/default
network facts. `App` now installs `I2pController` in the main process before Activities;
the controller owns the collector and its exact network/visible-owner admission.
The non-exported `:i2p_prepare` Service owns the router, internal client and broker.
Its Application branch initializes the native FD/process guard before providers or
router state and avoids the main-process Realm/Tor/WebView graph. The guard caps
descriptors and installs an all-thread filter prohibiting child processes/exec while
allowing ordinary threads. Writer records use a distinct policy version; old or
ambiguous records refuse without reset. Current integration and guard changes have scoped functional device evidence in
the production acceptance index and await independent production review. This
does not establish all-device or all-provider browsing coverage.
Before preparation, the controller synchronously claims the existing shared
local-read admission, then observes the canonical owned router namespace and
accepted naming authority asynchronously under that same claim. There is no
Activity callback gap between those reads. Other visible confirmations receive
a recoverable conflict while that read is owned, or explicitly join an existing
compatible preparation. A stale/cancelled Activity completion cannot prepare a
router; an already-owned read-only naming observation can still finish before
local admission is released. Positive absence without explicit first-identity consent
shows a localized recoverable refusal before any native reservation, worker or
RUN writer responsibility. Observation errors refuse without treating missing
provenance as retirement. Existing state remains subject to the private worker's
unchanged claim/content admission; this preflight grants no writer authority.
Preparation construction remains subject to asynchronous network revocation.
If construction rejects the captured fence after naming-use acquisition, the
controller releases that untransferred use and returns a recoverable Start refusal.
This rollback precedes native reservation, active-owner publication and dispatch;
it does not replace any later writer/process/native retirement obligation.
Writer provenance and content admission are separate: after fixed-root and exact
old-writer retirement checks, the worker commits its own writer record, then
strictly admits saved content before constructing the router. A rejected Start
can update only that internal provenance; identity/configuration/naming/cache
bytes are not reset or repaired. This gives the rejected worker an observable
writer lifetime so its actual retirement can release the native reservation.
Post-claim saved-state refusal uses a precomputed private terminal frame, followed
by immediate self-retirement. The parent interprets that advisory only after
matched Binder/kernel retirement; writer and native barriers remain separate.
The router peer and owned reseed leases share one immutable256MiB channel-byte
budget. Counts are charged after actual I/O returns, before caller validation;
in-flight operations can exceed the ceiling. The scoped ordinary-budget/kernel-I/O
check observed8192 bytes of overshoot and actual limit-triggered retirement with
all preparation barriers. This is not an all-concurrency bound or IP-wire total;
Details discloses possible overshoot and counter snapshots remain observations.
`I2pNamingCodec`, `I2pNamingStore` and
`AndroidI2pNamingFiles` provide bounded immutable naming generations and atomic
app-owned storage with exclusive writer ownership. The local trusted-name screen
is `I2pNamesActivity`, reached explicitly from Settings and non-exported. Its shared
`I2pNamingSession`/Android adapter owns one worker/editor, immutable exact
Add/Replace/Delete/Clear-all confirmations (`Action.CLEAR_ALL` commits an atomic
empty list at `generation + 1` for non-empty `PRESENT` storage and respects
`ROUTE_BLOCKED`), and explicit empty first-use generation 1 only
for positively uninitialized storage. Visit checks local storage before offering
Start. Only a fresh explicit visit to a supported full b32 address may automatically
commit empty generation 1 through the same editor. A surviving or ambiguous router
namespace with no list blocks both automatic and manual first use, including
the first Add. The worker checks before offering setup and again before committing.
Both screens explain the missing list and possible router data. Refresh only
rechecks storage and never resets it. Manual setup requires exact acceptance.
Visit waits up to three seconds for writer release and never retries a write.
Refresh only reads. Setup grants no identity, trust, Start or Load permission.
The non-exported editor can receive the exact readable host as an untrusted Add
draft. Confirmation still requires current naming and route admission, with only
the B-1 first eligible one-use exception to separate Load.
The editor retains ownership through an
accepted write, active draft, and actual worker close, while releasing an idle
overview editor on Back/`onStop` (reopening on `onStart`) so immediate I2P Start
acquires the naming snapshot cleanly via atomic `tryOpenOrRetiring()`; idle
publication and close ownership use one atomic handoff. Mapping changes revoke
old route authority before mutation;
router callers still owe their separate authenticated retirement/admission gates.
The naming UI itself starts no router. Editor Preview and bookmark Visit dispatch
I2P to its fixed viewer, which requires a fresh confirmed Start and separate Load.
The ordinary destination allowlist admits HTTP80 and HTTPS443. Normal platform
certificate-chain and hostname validation apply in the adapter and native engine;
local name acceptance grants no certificate trust. The controlled TLS proof uses
an explicitly trusted debug fixture CA, which is excluded from ordinary/release
APKs, and includes both valid paths and wrong-host/untrusted-root refusal. Exact
device/provider scope and remaining composed acceptance gates are recorded in P-046.
Controlled actual-I2P renderer tests on API36/x86_64/4KiB/WebView133 observed
system-resolver DNS hints with scripts off and on, with positive Direct/resolver
controls. The localized persistent notice describes this measured limitation;
the current session's DNS status remains Not tested. This does not establish
containment or other-provider coverage. See
the scoped observation (local `verification/P-046-production-i2p-review/dns-observations.md`).
After a real stop closes its routing owner, the returning viewer retains only a
read-only reference to that generation's controller snapshot for the retirement
status and specific cause. Activity-local refresh stops with visibility or completed
retirement. It cannot join, RUN, acquire a renderer or Load; fresh confirmed Start
must obtain actual ownership. This preserves pending/blocked retirement instead of
discarding it as a generic owner-loss display. If other owners keep the generation
active, the closed owner is discarded and a fresh explicit Start can use the
controller's existing compatible-join checks. Runtime revalidation is recorded in P-046.
If independent private expiry wins before the main controller tick, the display
can show the positively observed startup/session ceiling after unclassified
process loss, without rewriting the cause latch or retirement proof. Earlier
cancelled clocks and specific authenticated terminal reasons retain precedence.
`I2pPreparationService` and `I2pController` authenticate peer processes using
synchronous two-way Binder transactions (`flags = 0`, which carry kernel-authenticated
`Binder.getCallingPid()` / `Binder.getCallingUid()` and surface refusals synchronously;
only `STOP` uses `FLAG_ONEWAY`, authenticated by the bound `IBinder` reference) plus
`ActivityManager.getRunningAppProcesses()` role checks and self-only `/proc/self/stat`
reads (`I2pProcessIdentity.readSelf()`), avoiding cross-process `/proc/<other_pid>`
reads that fail with `ENOENT` on non-debuggable release builds (`PR_SET_DUMPABLE=0` +
`hidepid=2`). The worker's start ticks are self-reported (`retained(callingPid, myUid, ticks)`);
parent-side identity rests on kernel `callingPid`/`callingUid`, the `IBinder` object,
AMS role, and `bootId`, while a misreported start tick fails the worker's own
`I2pWriterOwnership` lease check.
`I2pProcessIdentity` proves retirement via `Os.kill(pid, 0)` (`ESRCH` /
foreign-UID `EPERM`) paired with Binder obituary and AMS role verification (AMS absence
never overrides a live kernel `kill(pid, 0) == 0`), and cold writer recovery uses
`I2pWriterRecovery.KernelProcess.foreign(pid)` for positively observed non-writer PID
occupants. Pre-`IDENTITY` worker loss is verified via
`I2pGenerationOwner.serviceRetirementObserved` (after Binder obituary or unclaimed-window
expiry, unbind/stop, and positive AMS absence), allowing `I2pController.checkRetirement()`
to unblock without guessing. Its accepted physical process/Binder checks do not establish
router readiness or persistent upstream-state recovery. See P-046 for the exact component
evidence.

Ordinary builds now resolve four pinned, relocated I2P 2.13.0 artifacts from
`vendor/i2p/maven` through private coordinates, alongside the maintained full BC
provider. `gradle/i2p-vendor.gradle` checks exact artifact identity and normal variant
classpaths. Optional `-PpurlI2pVendorMaintenance=true :i2pRelocation:verifyReproduction`
reproduces the binary relocation without replacing vendor outputs. This is not an
upstream source build. The vendor README records incomplete corresponding-source
and notice coverage; no release/distribution admission follows from compilation.
The current private wire2 router includes the reviewed pinned outbound NTCP2
framing repair alongside the five existing maintained sources. Its six sources
produce 22 classes replacing 16 originals; the complete 1842-class closure is
unchanged. Exact source/output pins and two-directory reproduction remain required.
Focused Noise/state and real owned PQ4 host checks passed; Android readiness,
production Start/Visit and earlier intermittent data stress failures remain open.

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
  Manual notes admit whole replacements up to 2,048 UTF-8 bytes before mutation.
  Longer stored notes can remain unchanged or shrink over successive draft edits.
  A changed note must fit before Save. Transfer retains the 65,536-byte limit.
  Detail retains its original identity/mode, all draft fields and localized feedback
  across Activity recreation. The editor saves its draft, selection and initial field values,
  and packs larger snapshots losslessly within a bounded Binder budget. Values
  too large to transfer remain with the in-memory editor owner across rotation.
  No unsaved draft file is written. A stale export fingerprint keeps the editor
  locked with its changed-link explanation, independently of storage availability.
  List launches mark existing edits explicitly; viewer
  bookmark launches can intentionally prefill an add draft when the URL is absent.
  Copy/Visit remain edit-only and validate the visible URL without saving; Delete
  targets the original identity. `BookmarkUrlValidator` checks HTTP(S), host syntax
  and port locally, including Unicode DNS and IPv4/IPv6, while stored/copied/opened
  strings retain their entered form. Last-save timestamps change on successful Save.
  P-053 uses `DestinationLabels` over the existing `ViewerDestination.Kind` for
  bookmark rows, live URL drafts and native archive Links. Draft labels change
  locally with the actual parsed host and announce only a category change; they
  save/start nothing. Web remains Web even with Tor selected. Bookmark schema1,
  atomic edits and transfer fields remain unchanged. The ordinary viewer reuses
  its onion entry confirmation before the controller's first start even with the
  global Tor preference on; `TorController.hasStarted` is an existing-owner startup
  observation, not readiness or permission to restart. Current native lease and
  route checks still govern every request. Device verification is recorded in P-053.
  See [D-2](SPEC.md#d-2-bookmark-editing) and P-037 (local `plan/tickets/P-037-bookmark-editing.md`).
  The address-book transfer button launches non-exported `BookmarkTransferActivity`.
  `BookmarkTransferCoordinator` owns one no-queue background worker, application
  context, immutable bounded stage/DTOs, session token, selection and terminal state;
  the Activity polls while resumed and never lives inside the retained coordinator.
  Rotation reattaches by token without replay. Final departure cancels before
  transaction admission; an already admitted explicit import may finish afterwards.
  `BookmarkTransferCodec` strictly streams JSON v1 and `BookmarkTransferPreview`
  classifies every row. DAO export traverses unfiltered native-sorted managed results
  inside one worker read version. Oversized URLs alone can enter a review state.
  The coordinator gates the exact closed stage on one-time approval. Editing cancels
  the stage and resolves a bounded fingerprint against the current saved row.
  Import occupancy analysis retains equality/conflict markers
  for incoming identities rather than copying the book. Create-only batch import
  validates and checks every selected identity before inserting within one transaction.
  Schema remains 1 and manual edit timestamp behavior is unchanged. See
  [D-3](SPEC.md#d-3-local-bookmark-export-and-import),
  [format/bounds/provider limits](bookmark-transfer-format.md) and
  P-039 (local `plan/tickets/P-039-bookmark-transfer.md`).
- **Browsing and language** use one private `browsing-v1` record through
  `SharedPreferencesUtils`. On first use, migrate the legacy SharedPreferences values.
  A serial worker writes changes. Readers see the confirmed snapshot until the synced
  pending file is atomically installed. A failed write leaves the previous choices
  active. An unreadable record is left untouched, with changes disabled and an
  explanation in Settings. Temporary choices are Tor as the default route, scripts off,
  Safe Browsing on and a supported system language or English. Loading settings starts no visit.
  The screen-content setting uses the same access utility but a separate four-byte
  app-private file, `screen-capture-v1`, as its sole authority. A missing record
  defaults to protection enabled; an unreadable record keeps protection enabled and
  exposes localized feedback. One background worker writes/syncs/closes a fixed
  pending file and atomically installs it before changing the cached effective value.
  There is no non-atomic replacement or SharedPreferences mirror; rejected candidates
  cannot be persisted by an unrelated preference write. This covers ordinary restart,
  without claiming sudden-power-loss or forensic durability.

`SharingServerConfig` is an immutable local pair: WSS mailbox URL/socket host/port/path
and separate raw-TCP file-relay host/port, with explicit Official/Custom mode.
It reuses `ViewerDestination` host admission, canonicalizes ASCII DNS/IP authorities
and numeric ports, and locally refuses I2P and Direct onion starts. That preflight
provides no native lease, TLS, dial, transfer or scan authority. Official addresses
belong to Magic Wormhole. `SharingServersActivity` is non-exported, locale wrapped,
uses the screen-capture hook and a keyboard-inset scroll with full wrapping labels.
It edits only a bounded draft and shows the effective pair before explicit Save or
Restore; no settings action connects, starts Tor, creates a code or resumes an operation.
One per-Activity executor performs local file access; callbacks require a live safe
context. A process-wide `SharingServerSaveGate` admits one explicit Save/Restore;
only actual worker finally or refused submission releases its lease. Closing or
recreating a screen does not release it. Other screens can edit unsaved drafts and
show localized pending feedback with disabled Save/Restore until retirement;
weak, explicitly removed observers then re-enable those actions without replacing
or replaying drafts. Recreation restores draft fields, never replays a save. A
previously explicit local save may finish after its screen closes; no transfer
follows it. Text fields retain at most the parser limit plus two UTF16 units, so
clipped oversized input still reaches local validation as oversized. The port's
numeric IME hint does not strip invalid pasted characters before validation.

`SharedPreferencesUtils.getSharingServerConfig` / `setSharingServerConfig` serialize
access to one bounded canonical `sharing-servers-v1` private record through the
existing atomic-file setting pattern and synced/closed pending producer. There is
no SharedPreferences mirror or two-key partial pair. Only absence selects official
defaults without writing; corrupt/unreadable/noncanonical data produces visible
failure until explicit repair/restore. Pending bytes are never authority. Accepted
configuration snapshots cannot be changed by later settings edits. The bounded local
Settings change has fresh Astra/high approval, 61 affected ordinary JVM regressions,
API26/API36 fourteen-case UI/atomic-file checks and scoped four-language large-text
portrait/landscape observations. These do not establish installed TalkBack speech,
all-device or sudden-power-loss coverage, and do not enable B-11 delivery or its
required transport/storage/publication gates. Scanning is optional under SPEC B-10.

`live.LiveDeliveryPlan` and `LiveDeliveryOperation` are dormant production
prerequisites. A plan captures one complete server pair, content metadata and the
exact current Tor route object without acquiring content or network authority.
One process-local owner keeps detachable observers and separates transport outcome
from retirement. Cancellation/deadline observations fence late callbacks; core,
storage, entered callbacks and reserved dispatches must all retire before replacement.
Terminal actor facts avoid redundant retirement dispatches while a callback returns.
The owner is passive: no autonomous scheduler, native adapter, provider or UI is wired,
and public Start always refuses missing admission. Its fresh Astra/high approval and
22 model regressions do not establish actual Tor/native/storage/Android operation,
scanner admission or usable Send/Receive.

`ScreenCapturePolicy` applies `FLAG_SECURE` at explicit initial Activity hooks and
before app-controlled dialog displays, refreshes weakly tracked live
owners after acceptance/resume, and unregisters dismissed/destroyed owners. API 33+
Activity windows explicitly set recents screenshots to the inverse of the setting.
The Settings listener suppresses programmatic writes and shows pending/failure status.
Policy updates do not recreate viewers or perform navigation/transfer operations.
The two URL-copy feedback Toasts use generic localized status while protected; copied
bytes remain unchanged. Actual API36/Play WebView154 screenshot tests exposed text
from HTML-select dialogs both after a live OFF-to-ON change and when newly created
under ON. These provider-created windows are not enrolled by the current policy.
The user-approved 2026-11-01 U-2 amendment excepts only internally created native
HTML select picker windows without supported public pre-display control. The
four-locale Settings explanation warns that website selection menus may remain
visible in captures. Activity/page and app-controlled dialog protection remain
required. Full P-050 acceptance remains pending the
current evidence map (local `verification/P-050-acceptance-map.md`); Activity protection
does not establish native-picker coverage. Other recording/recents/accessibility checks retain their recorded
scopes and limitations. See the accepted
[U-2 contract](SPEC.md#u-2-screen-capture-protection) and
P-050 verification plan (local `plan/tickets/P-050-screen-capture-protection.md`).

`model.OwnedContentLedger`, `OwnedContentStore`, `OwnedContentJournal` and
`AndroidOwnedContentFiles` provide the shared owned store. The private-library
product layer below adds explicit preview/Keep/Delete authority; the separate
transfer prerequisites do not grant Send/Receive or scanner authority. `OwnedContentService` provides bounded byte-only
IPC in the non-exported `:owned_content` process. App takes an early lean branch
there, before Realm/Tor/WebView/archive initialization. The minimal native guard
sets hard/soft RLIMIT_NOFILE to1024 before owned file authority; normal main/Tor
limits are unchanged. Missing/lost admission refuses authority. This relies on
ordinary unprivileged app threads and no external privileged limit changes.
The ordinary application now also declares a non-exported `:live_transfer`
service. Its separate early App branch returns before preferences, Realm, Tor,
WebView and archive initialization. The bounded ordinary transfer-only/native-
module/v5 storage composition has independent prerequisite approval, including
scoped API36/x86_64/4KiB process/profile observations. This private-process lifetime
boundary is not a storage/network sandbox or general helper/descriptor proof.

The integrated Source IPC commands open one sealed byte-only reader on the
existing storage worker, serialize bounded reads/replays, and require complete
length/digest verification and physical close for a successful finish. The caller
can supply a reusable buffer through `OwnedContentStore.Reader.readInto`; its
thread, bounds, cancellation and integrity checks remain the reader's responsibility.
Service Source reads use `Reader.readFullyInto` to fill the admitted maximum or
remaining logical bytes across short physical reads on that same worker/buffer.
Every physical piece retains the primitive's identity and cancellation checks;
a later failure returns no successful prefix. Logical exhaustion does not grant
a physical EOF or finish receipt. Arbitrary admitted request sizes remain valid;
only a collector requesting full 32 KiB chunks obtains the corresponding reply-count bound.
First Source use reserves a permanent 64 KiB Service pool. Finish, cancellation,
deletion and rebinding do not release that pool or establish native-copy retirement.
After pool use, a drained store cannot claim CLEAN_CLOSE until the storage process
has actually retired. Complete cumulative Java/Binder/JNI/Go copy admission remains
a separate gate; no preview, Keep or Send is enabled by this IPC.

Journal version3 identifies the capped, non-delegating owner. Earlier main-process
version1 and uncapped-service version2 remain blocked with their accounting intact,
even for old CLEAN records. The namespace is not replaced to bypass those charges.
Current same-boot reconciliation requires actual old-PID ESRCH plus this confined
ownership domain; occupied/reused/unknown identity refuses. A positively changed
kernel boot is separate evidence. The pinned platform crash-handler scrub and
original-open cap exclude the previous high-descriptor helper counterexample;
ESRCH alone is not descriptor retirement. No outgoing FD/path/stream/mapping or
application fork/exec is admitted. Future decoder/scanner/transfer workers require
separate ownership and cannot inherit this retirement proof.

Two base metadata generations reserve82,192 logical bytes inside the common
pending cap; worker-record format4 reserves82,520 bytes and the current ordinary
transfer format5 reserves82,528 bytes. Payload
force/close precedes sealing; complete metadata force/close,
rename and directory force precede acknowledgment. A recovered successor is durable
before abandoned cleanup or replacement authority. Unknown files, changed identities,
uncertain commit/close and unresolved retirement remain charged and blocked. Kept
accounting groups survive restart; deletion releases each member only after actual
removal/barriers and durable accounting. A drained empty CLEAN generation with no
retained Source pool permits same-process reopen; old tokens remain terminal. Client death requests actual
same-worker handle closure and does not release quotas. IPC command receipts never
constitute product admission.

The transfer accounting API uses typed journal version5, reserving82,528
metadata bytes. Atomic admission pins the immutable source and reserves one native
copy plus Java-copy/working capacity under the same pending cap. Its separate
transfer action can cancel without deleting the original source. Deleting through
any retained group member fences a pinned transfer before group tombstones commit;
parent loss preserves its retiring identity and all charges. Version5 supports the
existing guarded CLEAN path only after workers, scopes and non-infrastructure bytes
drain. This original transfer-only acceptance used version5 and bounded
version3/4/5 recovery; the current incoming adapter below advances the journal
without relaxing unknown same-boot external-worker retirement. It retains a
real private transfer binding. The
storage worker durably reserves/registers the job before the native workspace
claim and exact witness can open its leased Source. Cancellation fences new work
and retains charges when helper/descriptor retirement is unproved. The 2 MiB
working allowance is policy, not complete platform/network evidence. The new
ordinary composition passed Java25 compilation,796 JVM tests and app/library
debug/release lint, one ordinary Binder caller-refusal check, one controlled
workspace/cancellation transaction and five changed-profile recovery methods
with seven observed private-storage native aborts. These cover metadata file
bounds, synthetic v3/v4 retained-byte migration/v5 restart and conservative
same-boot unknown-worker accounting; they do not prove external worker/helper
retirement or an actual kernel reboot. Fresh-context reviewer
`/root/ordinary_transfer_integration_review` (`gpt-6-astra`, high effort,
`fork_turns=none`) returned APPROVE for this bounded prerequisite scope. The exact
report, source identities, raw evidence and remaining gates are recorded in
P-051 (local `plan/tickets/P-051-live-transfer-feasibility.md#ordinary-transfer-only-integration-accepted--2026-10-15`).
That earlier prerequisite acceptance did not enable Send/Receive; the current
product composition is described under Live sharing below.

The earlier inbound Android adapter introduced typed journal version7 (82,632 metadata bytes)
and retains conservative version3/4/5/7 recovery. The unadopted version6 Android
pixel adapter is not admitted. Original incoming CONTROL preparation claims its
direction-bound native Receive workspace and one-use reverse witness. The storage
inlet adds98,304 fixed bytes before its frames/producers, for2,310,856 initial
charged bytes including control and metadata. ACCEPT durably reserves payload L
plus2W+1024N, with32KiB chunks, N=ceil(L/32768) and W=32768N. In that earlier
profile the maximum 16 MiB input charged 53,166,792 bytes within its pending cap.

Only the exact original Binder/PID/UID/job/incarnation/op/generation can use the
private inlet. Its finite local attempt allowance precedes Parcel/header/IPC and
buffer filling; authenticated ACCEPT adds the exact chunk allowance once.
The original Writer enforces exact chunks, physical force/close, seal, reopen,
length/SHA/EOF verification and closed receipt. Every physical completion checks
the nonblocking endpoint fence before acknowledging or exposing a receipt.
Successful drain preserves the pending local decision; explicit abort invalidates
it. Original actor closure does not release external worker/quota reservations.
Android reconcile now applies the existing workerless incoming-heap refusal
before mutation. The v7 classifier/codec/archive parser remains structural
quarantine support without scanner, preview, Keep or publication authority.

The inlet increment passed883 JVM methods, ordinary assemblies/lint and two
fresh API36/x86_64/4KiB/current155 diagnostic-package methods: exact32769-byte
receipt/drain/abort, and workerless reconcile plus held-file-force asynchronous
fence refusal. The latter injects the real endpoint fence from a Binder thread;
it does not prove naturally delivered main-client Binder death. Both original
roles were externally captured and retired, installations removed and guests
shut down normally. Socket-throttling notifications prevent quiet/performance
claims. These tests do not exercise Go/JNI payload delivery or file-v1 transport.
The ordinary private native bridge and package-private `OwnedReceiveAdapter`
retain the original Client, one-use workspace and full storage owner identity.
The excluded Direct file-v1 diagnostic exercises actual Go/JNI fixed-frame bytes,
original Binder/Writer physical receipt and separate transport ACK, native
constituent retirement and captured storage/transfer process retirement. The
exact scoped results are recorded in P-051. That earlier diagnostic alone established no received-local
user flow, Tor composition, scanner admission or production quota release.
After diagnostic source overlays, clean app outputs before ordinary rebuilding
and inspect actual APK DEX/manifest exclusion; incremental restoration previously
retained stale diagnostic classes despite correct sources.

### Private content library and selected-post preview (P-048)

`PrivateLibraryActivity` is a non-exported, localized native screen reached from
Main's Library button. `PrivateLibrarySession` retains one process-local owner,
original off-main storage binding and bounded worker through configuration changes.
An explicit SAF selection copies one bounded immutable HTML/MHT input; the URI is
never saved or reopened automatically. `SelectedPostSource` offers bounded saved
text and unambiguous PNG/JPEG candidates. `SelectedPostDraft` starts empty and owns
explicit native ranges, text edits, image choices, metadata and record ordering.
Every edit invalidates the prior generation. Optional metadata starts absent.
There is no live DOM, platform/account visit or missing-resource fetch.
Rows binds and selection-control callbacks require the Activity's exact current
adapter, current UI mode and original draft/count/edit shape. Retired layout binds
clear their holder without indexing a replacement draft; retained buttons cannot
remove or reorder that replacement. Ordinary text edits keep their current rows.
Non-selection controls match the existing operation generation and UI mode,
allowing an original Cancel through progress redraws while rejecting a replacement
operation; progress alone does not revoke that action.

`OwnedLibraryClient` uses typed byte-only commands on the original serialized
`OwnedContentService` owner. `OwnedLibrary` verifies complete immutable bytes before
minting a decision and validates every final raster through contained full-plane
decoding. Keep atomically sets the journal's publication bit with retained-item
accounting and is idempotent for that decision. Old accounting-only retained items
are never relabeled. Delete hides/fences first; cleanup stays charged until actual
readers/actors retire. Source and intermediate stages retire as soon as their last
owned user closes. The composer scrubs/closes its borrowed source copy after exact
storage completion and before native derivation; keeping that copy through decode
would exceed the common cap for the maximum image. Kept items are listed and reopened through fresh verified reads.

P-053's provisional Library rows append Offline snapshot and a separately declared
Web/Onion/I2P or Unknown source for Raw pages. `LibrarySourceProjection` retains
only a bounded enum/status map bound to exact item id/kind/length/digest; it has
no URL, durable index, historical settings or routing authority. The original
Library worker requests one item at a time. Exact Keep may seed its existing
parsed enum. A 128 KiB UI-memory reservation covers at most 128 old/new metadata
entries. The legacy whole-array path reserved 8 MiB plus five times the input
length under the 64 MiB cap. The v13 candidate uses the streamed label path in S3.
Known optional capacity refusal or parse failure displays Source unavailable,
distinct from successfully parsed Unknown. Storage/integrity/cleanup failures
remain refusals. Only explicit Reload retries unavailable entries; cancellation
refreshes metadata without new payload reads. Original reservations close after
actual resources retire, before the original client closes. Selected-post
attribution stays inert. In the P-053 checks, cold-list/locale/recreation/Reload
and the complete 13-case Library class passed on API30/x86_64/4KiB/WebView83. Broader source-label adverse,
other-provider and full adjacent acceptance remain open. The same13-method class
also passed on API36/x86_64/4KiB/WebView133 with the same ordinary APKs; this is
Library evidence, not an original-I2P TLS/debugger/DNS composition claim.

`AndroidOwnedRasterWorker` and isolated `OwnedRasterService` exchange bounded copied
frames with exact original job/generation/source/copy/output and Binder/PID/UID/
boot/incarnation identities. Before accepting payload, native TSYNC confinement in
the storage parent and raster child denies fork, non-thread clone, clone3 and exec.
Ordinary threads remain allowed. The child's native CLOCK_BOOTTIME watchdog kills
it without relying on Java/Binder/main locks after60 seconds. The original trusted
parent also owns an absolute elapsedRealtime60-second deadline and requests original
unbind even when every child thread is stopped; elapsed time itself never releases
quota. Its single control thread exits when original retirement begins. Source Reader closure
precedes the decode grant. API28+ software ImageDecoder explicitly refuses partial
images; no BitmapFactory fallback is admitted. JPEG additionally passes pinned
scalar libjpeg-turbo3.1.4.1 full entropy/scanline validation with every warning
refused, in the same original isolated job. The offline build verifies the official
source archive hash; no-backing-store native allocations are explicitly destroyed
before platform pixel conversion. JPEG reserves the32 MiB native phase ceiling.
Structural inspection keeps encoded SOF dimensions separately from EXIF-oriented
display dimensions; only bounded IFD0 inline orientation is read, with malformed
or ambiguous orientation refused. Native JPEG validation uses encoded dimensions;
ImageDecoder, selection, final framing and preview use display dimensions. EXIF
metadata is discarded by fresh canonical PNG encoding.
Source reservations include an
eight-byte-per-pixel original plus a four-byte fresh raster; canonical8-bit final
PNGs keep the strict four-byte original budget. Static PNG/JPEG decode produces a fresh sRGB/ARGB Bitmap
and a new strictly canonical PNG, never original compressed output. Final preview
uses exact final full pixels in native controls, all ordered text/metadata and
pagination/whole-image or actual-size scrolling. Original Binder death, kernel
absence, original unbind, cleared owned arenas and a synchronous original parent
callback precede worker quota release. Unsupported identity/native admission refuses
visibly; API26's observed unreadable boot identity is not a successful feature cell.
The private Library additionally requires API28's complete-image decoder before
irreversible main confinement; the application minimum is now30 under the approved P-053 change.

Journal v9 adds explicit foreign-main UI holders over v8 product-publication and
no-descendant provenance, preserving older format/recovery rules. Main installs the
same no-process-creation filter before copied library content, without lowering its
FD limit. UI buffers/bitmaps require precharged memory actors and explicit closure.
After process loss, native-copy actor recovery requires the recorded original main
process to be absent; a lost Raw renderer closure receipt conservatively requires a
positively different actual kernel boot. Unknown retirement stays charged, reports
recovery blocked and refuses replacements. No draft, provider, publication or online
visit resumes after process loss. A fresh Library launch carries an informational
notice from validated abandoned decisions or actual original-client death; only
explicit Refresh/import acknowledges it. Product library IPC v7 carries this status
without changing the journal or legacy source/transfer protocols.

Raw saved pages retain their exact original bytes. `RawSavedPage` indexes only
unambiguous saved parts, preserves original root bytes/charset and supplies them
through a fresh local virtual origin; `RawPageRenderer` uses fixed B-4 settings,
refuses unknown online/local/provider resources and in-page navigation, and bounds
stream concurrency and cumulative grants. Native Links confirms a frozen route,
destroys the actual parent renderer and observes native route retirement before a
one-use separate ordinary child. Returning requires explicit local Display recovery.
Raw rendering is not selected-post sanitization, an isolated cookie profile or an
all-process offline guarantee. Known buffers and renderer reservations stay owned
through actual WebView destruction and stream closure.

Payloads, labels, journal and all new operation data use the existing no-backup
root. Backup rules also exclude WebView profile/preferences; the backup agent
refuses private/profile restore paths and unselected iOS transfer while preserving
ordinary Android bookmark/settings backup. See the ticket for actual transport,
SDK/ABI/page-size, failure-path evidence and remaining verification gates.

There is no scanner implementation, definitions or fabricated successful receipt.
Both classes disclose **Not scanned** and their distinct sensitivity limits. Future
optional scanning has only a narrow interface, with no production provider.
P-047 remains deferred; live delivery is integrated separately under P-051.
See [SPEC D-4](SPEC.md#d-4-owned-private-content-and-explicit-local-library) and
P-048 (local `plan/tickets/P-048-selected-post-and-library.md`) for completion/review status.

### Archive storage profiles (S1)

The local A13 candidate is undergoing qualification. The following sections
describe its implementation. Earlier device and isolated-profile results retain
their original scope. Qualification, release and public integration remain open.

`ArchiveLimits.current()` selects journal v13 and a 64 MiB default for new
archives. An explicit Web archive limit choice in Settings can raise new intake
to 128 MiB (S6). Both choices use the same journal and support up to 256 MiB
across 128 kept items. Selected-post packages retain their 16 MiB cap.
No preference, Binder request, incoming filename or journal selects the v14
quota experiment.

| Journal | New Raw reservation | Kept Raw format ceiling | Kept quota |
|---|---:|---:|---:|
| v12 legacy | 16 MiB | 16 MiB | 256 MiB |
| v13 A13 candidate | 64 or 128 MiB | 128 MiB | 256 MiB |
| v14 quota experiment | 128 MiB | 128 MiB | 512 MiB |

In v12, Raw writers share the existing generic file write batching mechanism.
A durable intent covers at most 1 MiB across successive 32 KiB source frames.
The writer checks the original scope before each physical write. Closing settles
the exact tail count before sealing. An interrupted batch keeps the full
reservation charged until recovery verifies retirement and cleanup. The v12
journal format, 16 MiB item limit, 64 MiB pending budget and capture deadlines
remain unchanged. Earlier journal versions keep per-write Raw checkpoints.

v13 and v14 keep a separate 256 MiB temporary disk budget for Raw pages and
private archive stages within the existing overall ledger. Two 128 MiB copies
can overlap. Retire a copy stage before creating another full resource file.
The ordinary 64 MiB pending budget still covers other ordinary work, including
the journal and UI memory. A temporary archive has no library publication or
transfer authority. Space checks include outstanding file writes and 32 MiB of
headroom. Each batch reserves its maximum before physical writes, checkpoints
at most 1 MiB at a time and settles the actual final count before sealing.
An interrupted write retains its charge until recovery proves retirement and
removes the incomplete file. A successful space check cannot guarantee a write.

Use disposable stores for migration tests. A fresh candidate store starts at
v13. Opening an existing v12 store validates the current generation and original
files, records the recovered owner under v12 and retires hidden work before
committing v13. Recovery uses only the committed generation after interruption.
Once v13 is committed, a v12 writer must refuse OPEN, even if every item is
small. Lowering the Web archive limit does not downgrade the journal. Never
promote an orphan next generation, edit the version bytes or remove kept items
to make a downgrade work. Reopen with the matching writer or restore a separate,
complete pre-migration clone for comparison.

`ArchiveStorageFixture` is part of the opt-in recovery package. It publishes
synthetic storage receipts solely to test durability and cannot establish parser,
viewer or transfer support. The legacy whole-array helpers retain their own
bounds. Candidate browser and Library paths use streaming as described below.

### Browser archive streaming (S2)

Save MHT and browser import each freeze the current 64 or 128 MiB allowance
for that operation. The large-archive instrumentation wrapper delegates capture
to WebView and cannot supply an alternative limit.
The 30-second capture deadlines and both native destinations remain in place.
A pipe collector or proxy descriptor writer counts and hashes accepted bytes.
The collector waits for the original callback and writer retirement before
returning a receipt. Import and export also count and hash bytes, including
unknown-length inputs. Export uses the sealed document's length and digest.
A successful provider close confirms the write contract without making a claim
about later changes at an external destination.

`ArchiveDocument` hashes the encoded stream through EOF, including MIME
read-ahead and trailing bytes. File admission checks the expected count and
SHA-256. A separate adoption check verifies the stage before publication.
Browser display uses the original file. The link index uses the bounded first
HTML part. Browser import and new Raw validation check every decoded MIME
body, including bodies omitted from a derived resource file. Structural
limits still apply, including 256 parts and 2 MiB of root HTML.

Streaming validation, browser import and resource storage decode
quoted-printable with the same lookahead across input and MIME buffer boundaries.
A doubled equals followed by CRLF emits one equals and consumes that line ending.
Pending whitespace has a separate 2 MiB bound. Validation counts blanks without
retaining them. The earlier receipt counter and MIME4J materialization
remain in use for legacy callers. Legacy Raw responses carry a charset only
for HTML. New resource metadata retains declared charsets for
other types. New resource validation and storage reject non-root Content-Base
even for omitted parts. Browser admission keeps its existing non-root rule.

The streaming resource API writes selected resource types to one caller-owned
sink. It returns offsets and lengths, identity metadata for omitted parts and
SHA-256 hashes for consecutive 32 KiB chunks. The caller owns closure and must
discard failed output. Library rendering verifies the original receipt as
described under S3. Extraction remains subject to its own bounds.

`ArchiveDiskBudget` limits concurrent browser stages and retained snapshots
to 256 MiB across owner registries in the process. Preparation reserves the
full allowance before writing. Adoption reduces the charge to the sealed
length. Cancellation alone releases nothing. A charge leaves the budget
after cleanup or publication to the chosen retained destination. The free-space
check includes other outstanding writers and a 16 MiB margin. Available space
can still change after reservation.

Direct extraction reserves a Raw writer against the Library's 256 MiB temporary
disk budget and 128 KiB of workspace under the ordinary 64 MiB budget before
starting the native producer. The existing archive worker collects the pipe
or waits for the proxy descriptor writer. Both feed a single 32 KiB block in
`ArchiveHandoff`. The Library worker copies a full block or the final tail into
its own 32 KiB buffer and writes through its thread-affine client outside
the handoff lock. A full producer block waits for that consumer. No extra
archive file, archive-sized array or additional worker is created.

Cancellation and write failures fence new data and wake blocked writers.
The consumer waits through interruption for the original collector's callback
and descriptor retirement. It scrubs and detaches the buffers before releasing
the workspace. An unproved retirement or blocked Library write retains the
reservation. The consumer verifies receipt length and SHA-256 against its
stream and the sealed Library original before review. No document picker or
user-visible export participates. Only the original Library decision can
authorize review or Keep. `DirectExtractionDeadline` allows 30 seconds through
the verified capture receipt, followed by 60 seconds for local preparation.

### Library Raw streaming (S3)

The v13 candidate uses streaming for all new Raw inputs, including pages
within the legacy 16 MiB limit. New Library imports count against the
captured input allowance. Review and listing use the stored format ceiling,
so lowering intake to 64 MiB leaves a previously kept 128 MiB original
readable. Keep publishes only the original.

In storage, `OwnedRawPage` preflights the original with `VerifiedReader`, then
authenticates each chunk while walking the MIME structure. The receipt requires
actual EOF, length, digest, identity and physical close. A cold label reserves
8 MiB of working memory, including verification buffers, and returns only a
category after cleanup. The request names the exact kept identity. A refused
workspace reservation or unsupported format can yield an unavailable category
for that item alone. Integrity, cancellation and failed closure remain errors.
A refused actor acquisition releases its unused workspace. Neither review nor
listing requires a DOM.

The first archive journal checkpoint marks previously published Raw items from
v12 and earlier with `LEGACY_RAW`. Only sealed, published Raw originals within
16 MiB can carry it. Their streamed validation and display preserve the original
MIME decoding and header acceptance, including quoted-printable data and
non-root Content-Base. That header grants no resource base. New admissions
use the archive profile rules regardless of size. Migration keeps the same
original identity, digest and quota charge.

Display repeats verification against the reviewed decision and reserves 24 MiB
in storage and 24 MiB of renderer memory in the main process. These are working
reservations under the 64 MiB ordinary aggregate, not a measurement of Chromium
memory. The derived file reserves at most the original length under the separate
256 MiB temporary budget. One pending 128 MiB original and one 128 MiB file
can coexist. The writer seals and closes before serving anything. Only storage
holds the journaled temporary allocation and positioned reader. The file has no
client allocation ID, Keep, transfer or independent recovery path.

The existing ordered Library protocol carries a bounded index in 32 KiB blocks,
including up to 2 MiB of original root HTML, resource offsets, omitted aliases
and SHA-256 hashes. The client checks the original digest and length, reconstructs
native Links locally and rejects ambiguous aliases even across skipped parts.
Resource reads require the exact active decision. The owner checks file identity
before and after each positioned frame, fills short reads and verifies the whole
frame before returning bytes. The client verifies the frame again before using
the requested slice. Each of at most 32 streams can hold one cached frame and
one pending request. Cumulative grants remain limited to twice the input size
per renderer. A single worker serializes physical reads to preserve the original
thread-affine IPC and descriptor ownership. Its bounded queue also accommodates
the lifecycle command. Failed index transfer clears the partial metadata buffer.
For relative resource requests the renderer checks the exact synthetic HTTPS
authority before restoring the original origin. The 2,048-character limit
applies to the restored URL. Only the bounded host substitution may extend the
intermediate address.

Before destroying a WebView, revoke its generation and wake all blocked streams
without waiting for a worker or storage call. Old callbacks cannot publish into
another generation. The completion of a cancelled future does not imply physical
retirement. Actual descriptor closure and cleanup run on the same serialized
owner after the last in-flight read and after WebView destruction. A native
online child must wait for the storage worker to acknowledge `RAW_DRAIN` for
the same reviewed decision. Pause, replacement or a lost owner invalidates a
pending launch. Recreation and explicit local return reuse the sealed page with
fresh grants. The next frame reopens its reader under the original decision.
Back, Delete and transfer preparation retire the derived store.

A refused Binder transaction invalidates the session even if the endpoint
still responds to liveness checks. This fences the renderer before or after
readiness without releasing charges on the strength of the failed call.
After owner loss, the existing journal and UI renderer retirement requirements
still govern cleanup. Neither a pending decision nor the derived file is restored.

## Localization

The app forces its own locale rather than following the system: `LanguageUtils.updateBaseContextLocale`
wraps the context and user-facing Activities use or inherit `attachBaseContext` locale wrapping — new
Activities must preserve that behavior or they render in the system language. `App.onCreate()` seeds the
preference from the device locale, falling back to `en`. Shipped languages are `cs`, `en`, `es`, `ru`
(`values-*/strings.xml`); adding one means a new `values-XX`, a button in `SettingsActivity`
and matching admission in `SharedPreferencesUtils` and `BrowsingStore`. After a confirmed
language change, Settings, Home, Visit, Cleaning and Saved refresh stale screens on
return through their original recreation handoffs. This path never recreates a viewer.

Populated Home actions can resume the foremost live editor of that type in the same
task when its Home identity, original link and initial route still match. The edited
draft is retained and opening remains explicit. Empty Home Clean stays on Home with
the inline empty-input refusal instead of launching an empty editor; empty Home Visit
keeps its existing navigation. Home launches a new `PurlActivity` through an
`ActivityResultLauncher` with a per-Home saved-state token (`home.clearToken`).
Confirmed Clear in `PurlActivity` verifies the Android-authenticated calling
`MainActivity` (`getCallingActivity()`) and that the originating Home is still alive
in the task. Root editors are refused. Home supplies an immutable, empty
`createPendingResult` sender for a separate unused request code. Home cancels it
on finish. Android retains it across process loss. Only a successful send
after caller and creator checks allows the real `RESULT_OK` with token and original
typed draft. No history of finished Homes is stored. After a detour such as
`Home → Cleaning → Saved → Clean`, Cleaning brings Home forward even before
Android recreates its Java instance. If a different live Home is foremost,
Cleaning leaves the stack order intact. Only the originating Home clears its
field, and only if the draft still matches. External, standalone, forged or orphaned launches reset in
place to the unified empty entry panel without returning to Home. External entry
supplies no Home identity. Bookmark and sharing-server editors compare the editable
values with their baseline on Back. Only changed drafts ask for confirmation. No draft
file or new save authority is created.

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
contract. See design (local `design/viewer-lab.md`) and
P-018 evidence (local `verification/P-018-viewer-lab.md`) before drawing conclusions.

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

## Live sharing (P-051)

Home Menu → Transfer offers Send a file and Receive a file. The chosen direction
opens `PrivateLibraryActivity` with `SEND_LIVE` for the file/kept-item chooser or
`RECEIVE_LIVE` for code and mode setup. Library still offers both entries and
Send live from an exact P-048 Selected-post/Raw
review. The retained `PrivateLibrarySession` owns one operation and the existing private storage client.
Opening the screen does not start a transfer. Explicit consent plus confirmation
freezes the server pair, content class/length and Direct or exact current Tor route.
Tor is started only by its separate explicit action; started Activities observe
readiness without starting or retrying the engine. Receive later stays visibly
disabled. Codes remain process-local, with six cryptographically generated PGP words;
no code is saved, copied automatically, logged or reused. Rotation retains the same
owner; process loss requires a fresh explicit operation.

The original `:owned_content` service reserves the original registered transfer
worker/source or incoming CONTROL before the native workspace is granted. Bounded
live commands bind that exact job/incarnation to the original `:live_transfer`
service. The latter installs the same all-thread no-process-creation filter as the
owned UI/raster roles before authority, authenticates version10 provenance, and
runs the existing relay-only file-v1 Go/JNI transport. The public legacy
`LiveDeliveryOperation.start` remains a dormant prerequisite model; it is not the
UI execution path. Private sender/receiver factories consume the original claims.
No peer hint authorizes a destination, fallback, protocol mode or retry.

P-060 appends GENERIC_FILE without changing existing kind IDs and stages arbitrary
provider bytes once into a sealed snapshot. The private sender streams the original
source through one32 KiB buffer, verifying exact EOF/digest/close before ACK success.
The saved File transfer limit is 1–2047 MiB (recommended 128 MiB). Preparation
and confirmation capture it. Storage admission enforces that captured value and
available space before payload production. The2 GiB−1 native guard preserves
32-bit dependency fields; it is not a Wormhole protocol maximum.

P-060 source publication additionally requires bounded preflight of the complete
original owned allocation before native code or an external destination is created.
The storage source pool owns two32KiB frames, a maximum2MiB per-chunk SHA-256
manifest and fixed metadata backing. Its original action retains the verified
read/EOF/close receipt while a second owned read authenticates every chunk before
reply serialization. No failed/unknown close authorizes that second read; no
provider is reopened and no complete-file UI/native array is required. A private
SOURCE_VERIFY step consumes at most1MiB, and native Source.Verify steps precede
the protocol. Ordinary final digest/close/actor retirement remains necessary.

Journal v13 retains v12's separation of ordinary 64 MiB pending accounting
from an 8 GiB total including transfer staging, conservative copy/IPC charges
and 128 MiB working admission.
Earlier journal versions preserve their original limits during recovery. Java
source/control/Tor metadata has a64 MiB cumulative allowance within the128 MiB
native working owner. At most2048 controls precharged4 KiB each, plus one native
retirement command, cover the maximum two-hour operation at4-second observations.
These logical budgets do not allocate corresponding full-file or heap arrays.
Sender and receiver retain direction-specific finite relay-wire budgets derived
only from the consumed original workspace and small opposite-direction controls.
The v13 Raw limits follow S1–S3 and S5. Selected posts retain the 16 MiB
per-item limit for decoding and Keep.

Receive presents the authenticated but unverified display-safe filename/size as an
inert offer and requires Receive or Decline. Cancel uses an immediate one-way
capability-bound revoke path, independent of status polling. Native offer/inactivity/
absolute deadlines fence the same owner. The UI distinguishes ACK, local receipt,
format refusal, decline, cancellation, expiry and route loss. Late cancellation
cannot publish a preview. Exact main-route loss is relayed to the original native
lease; no newer Tor generation or Direct fallback substitutes for it.

Native success does not release storage or prove Keep. The original native actors,
Binder connection and actual kernel PID retire before original worker closure,
frame/arena scrubbing and transfer-only scratch cleanup. Journal v10 retains the
v9 framing/UI recovery rules and adds authenticated no-descendant transfer
provenance; only that new provenance may use original-process absence for transfer
retirement. Older unknown same-boot transfer records remain conservative. The
inbound actor observer checks only the original worker's pinned allocations and
writer/arena, preserving unrelated live P-048 UI memory actors.

Only the exact closed physical length/SHA/EOF receipt reaches local admission. General-file receive mode, captured before Connect, preserves that same quarantine without parsing, preview or Keep, including malformed specialized-looking bytes. Specialized mode separately sends the receipt to `ReceivedContentClassifier` and P-048 validation. A typed copy is separately reserved,
streamed, sealed and checked before original quarantine removal. Malformed identified
PURLPOST cannot fall back to opaque. Selected-post and Raw preview reuse the existing
full native/fixed-policy presentation and explicit Keep/Delete decision. An ACK never
creates a library entry. Opaque bytes retain their original quarantine with
Delete, explicit Send live or warned Save to Downloads: a user-selected tree receives a new
random-name document, no overwrite/open/install. Failed/canceled writes preserve the
pending decision and never report success; export uses bounded owned-reader chunks
through destination flush/close and scrubs copy buffers after closure.
Scanning remains optional/deferred (P-047), with **Not scanned** disclosed.

The P-060 implementation and validation status are recorded in
the slice record (local `slices/P-060-general-file-transfer.md`). Earlier independent review and runtime evidence are recorded in
P-051 (local `plan/tickets/P-051-live-transfer-feasibility.md`). The existing resource-aware
`--live-delivery` runner uses an explicit synthetic Linux counterpart built from the
same pinned file-v1 dependency, only during the selected ordinary-package UI tests.
Codes travel through private pipes and transient app-cache controls; only synthetic
length/digest/ACK/socket-retirement results are retained. It adds no product listener
or diagnostic source overlay. Cross-builds and earlier component approvals retain
their own scope and do not establish all-device/runtime support.

`SelectedPostSource` restores the storage-produced selection index for v13
and reads spooled rasters on demand. Unsupported media count toward the
512-entry limit even when omitted. Selection refuses ambiguous saved part
bases. The owned raster and immutable review layers retain separate authority
over decode and publication.

P-051 Receive carries the original UI Connect elapsedRealtime deadline into native
`ConnectBefore`. Its original watch uses local CLOCK_BOOTTIME (including suspend),
with a reusable timer capped at50ms before rechecking; UI/Binder/Gate completion is
not needed to request cancellation after resume. Local clock failure fails closed.
The existing Android sender/receiver policy clocks also read the same boot clock
for code-allocation, inactivity and offer limits, with fail-closed clock errors.
Both existing watches recheck within50ms of active CPU scheduling.
Native Cancel arbitrates with actual retired success under the original owner lock;
expiry cannot invalidate its already-retired local receipt.

### Size limits and admission feedback (S6)

Settings owns both editors. The Library shortcut shares `FileLimitEditor`
and `LiveFileSettings` with Settings. The Sharing servers screen edits only the saved
server pair. Settings loads limits and serializes writes off the main thread.
Back or Cancel discards a draft. Recreation restores an unsaved draft or
checks the result of an already submitted write without replaying it.

The Web archive limit and File transfer limit are independent. The latter
defaults to 128 MiB and accepts 1–2047 MiB. `ArchiveLimitSettings` reads
`archive-limit-v1` in private files. A missing record defaults to 64 MiB.
The only valid records are ASCII `64\n` and `128\n`.
The main process saves through `AtomicFile` and
checks the committed value. Readers open the committed file directly so
another process cannot disturb a pending replacement. An unreadable record
blocks new archive intake until the user saves a limit. The record grants
no authority to change journal version or stored-content support.

The browser import label refreshes on resume and is advisory. Save and Import
freeze a fresh snapshot on the preparation worker before creating a stage,
opening a provider or invoking native capture. Direct extraction and Library
import freeze theirs on the Library worker before reserving Raw storage.
The service independently checks the Raw request against its own snapshot.
Later changes do not resize a reservation, an active connection or a kept
item. Browser staging distinguishes the temporary budget, free disk space,
busy workers and unavailable storage. Typed Library refusals distinguish
space, policy and failed retirement without interpreting exception text.
An unproved cleanup retains the original ownership and accounting rules.

### Wormhole streaming admission and policy (S5)

Storage profiles and kept-content limits follow S1–S3 above. Preview receive
uses the Web archive limit selected under S6 together with the independent
File transfer limit. File only uses the File transfer limit alone.

At Start or Connect, `PrivateLibrarySession` freezes an `ArchiveLimits.Transfer`
from the reviewed File transfer limit, receive mode and archive allowance.
`OwnedLibraryClient` checks requests against that snapshot and sends the File
limit in bytes. For v13 preview receive only, the private
`LIVE_RESERVE` request includes a second long, the reviewed effective receive
capacity, before the server fields. `OwnedContentService` reads its own
`ArchiveLimitSettings.snapshot(context)`, computes capacity again and rejects
a mismatch before claiming the live owner. The extra field can only veto the
operation. Legacy v12, sends and File only retain the original request layout
and use the store's `admissionLimits()`.
`OwnedTransferService` checks the receiver deadline against the general
two-hour maximum without receiving the profile object.

Before reservation and code creation, sends must fit the File transfer limit.
Reviewed Raw pages must also fit the profile's stored format ceiling
(16 MiB in v12, 128 MiB in v13), so lowering intake alone does not exclude
larger kept pages. Selected-post v1 packages remain limited to 16 MiB.
`matchesSendStart` compares the persisted File transfer limit and supported ceiling.
For receives, `matchesStart` also compares effective capacity. A changed
File transfer limit or effective preview limit blocks the pending start. On refusal the
worker supplies the latest readings to the same setup screen, clears consent
and the deadline, and invalidates the old review. The user must confirm again.
Unreadable archive settings disable preview review while File only remains
available with a readable File transfer limit. Nothing reconnects automatically.

Preview capacity is `min(fileBytes, inputBytes)`. File-only receive uses
`fileBytes` without parsing, preview or Keep. The UI (`decideLive`) and
storage (`OwnedInboundStorageEndpoint` at `STORAGE_ACCEPT`) independently
reject oversized offers before payload acceptance or ACK.
`OwnedIncomingAdmission` also refuses an oversized receipt as `REFUSED` (-2).

Connect sets the absolute receiver deadline before offer size is known.
File-only receive or preview capacity above 16 MiB allows two hours.
Other preview receives allow five minutes. At code creation, native Go
(`send_operation.go`) selects five minutes for payloads through 16 MiB
and two hours above that size. Java checks the remaining sender window
against the corresponding `LiveFilePolicy.sendSessionMillis` ceiling.
The offer decision and idle I/O each allow at most 60 seconds within
the absolute deadline.

After transport retirement and local verification of physical length,
SHA-256, EOF and close, `OwnedIncomingAdmission` coordinates classification
and typed copying. `ReceivedContentClassifier` streams archive data and
uses a constant-memory MIME `HeaderScanner`. It still reads an entire
`PURLPOST` package into one array after checking the 16 MiB cap. In preview
mode, malformed specialized candidates return `REFUSED` (-2) without opaque
fallback. `OwnedContentStore` reserves 128 KiB of copy workspace
(`COPY_WORKSPACE_BYTES`) and the payload length for the target, checking
free space while quarantine still exists.

Binder cancellation uses the out-of-band `LIVE_REVOKE_TRANSACTION`.
Stream reads and copies check cancellation in frames of at most 32 KiB.
The header scanner also checks every 4096 bytes. Frame polling does not
extend into selected-post codec validation. If the final check observes
cancellation, admission discards the allocation. Publication is a separate
step after that check. Transport expiry after retirement cannot cancel
local admission.

`OwnedTransferService` writes total and offer expiry before publishing
volatile `liveOffer`, clears the offer before receive or decline and reads
the reference once per status snapshot to avoid dereferencing a cleared
offer. In `PrivateLibrarySession`, `decideLive` restores the absolute
deadline on Accept or records `DECLINED` on Decline. Both paths clear the
offer before publishing the decision. When `decisionPending` is true,
the poll worker does not overwrite `liveOffer` or `liveDeadline` with
returned values. Accept can interleave with that snapshot. Once the worker consumes Accept, its own
`offerAccepted` flag restores the absolute deadline and keeps the offer
cleared on subsequent polls.

## Selectable skins (P-054) presentation notes

P-054 uses one shared feature implementation with explicit
Clear resources and Zorro `e_<name>` layout variants selected by `skinLayout`.
`AppearanceSession` pins one effective skin/mode across the existing UI stack;
`AppearanceActivity` retains that context and displays deferred selection changes.
An accepted save on the focused Appearance page can activate an idle Settings task.
Its same-task stopped Home, when present, binds the selected appearance on native
recreation before Settings is recreated or a queued Back returns to Home. The
existing instance-state owners restore the draft, route choice and Settings page.
Other owners retain the pinned appearance until normal final closure. Configuration
handoffs keep their screen identity and cannot admit an unrelated appearance change.
The base draws a status-inset band (Zorro ink, Clear background) behind transparent
system bars. Appearance changes grant no route or content-processing authority.

The viewer header, body stage and task dock are separate layout regions. The
stage holds `ShareScrollView` notices and the existing weighted page/details body.
`ViewerPresentation` binds host/full-address disclosure, status severity, compact
dock arrangement and a page/state allocation plan. A state scene with no displayed
page gives the notices/recovery content the stage instead of reserving a blank
page; a displayed page retains body space and scrollable notices. Allocation is
relative to the stage between header and dock. The original WebView/renderer is
not moved or recreated. Network details and Inspect share a bottom sheet (side
pane at >=600dp), controlled by the existing Activity actions. Consent dialogs
retain real AlertDialog decisions with skin layouts and warning presentation.

`I2pVisitActivity` derives its existing readiness, enabled-action, observed time
and limit decisions from the original controller/owner. `I2pVisitPresentation`
only binds those values to views. It cannot Start, Load, Stop, grant readiness or
retire/refund work. `LibraryViews` builds Library/live components; Keep/Delete and
offer decisions stay pinned outside the RecyclerView. The kept-item Send entry
uses an explicit chooser and the original exact-item review; Send remains a later
explicit action on reviewed content. E's pre-start direction control navigates
existing flows or explains an unavailable choice, without changing a running
transfer or discarding its pending decision. B keeps its designed Tor checkbox.

Core navigation/docks use ConstraintLayout Flow where appropriate; the viewer
uses its production presenter to regroup existing dock views at large text.

Core presentation variants include Saved, the saved-link editor, Import/Export,
Settings, I2P trusted names, About, Guide, Sharing servers, Home and Visit. Clear
navigation at large text keeps every label that fits with readable gaps; otherwise only
the selected destination keeps its whole label beside named 48dp icon cells, and the
wide rail's item column scrolls in a short window. The Activity, not the last tap,
owns which Clear destination is checked: radio items follow their SELECTED state, and
a screen without a selected destination keeps none.

Home in both skins keeps one scrollable task column at phone and wide sizes. The
link field and explicit Paste feed both Clean and Visit. The Clean button and
keyboard Go send the exact draft to `PurlActivity`. The field admits up to 65,536
UTF-16 units and refuses an oversized paste or edit whole with feedback. The Clean
and Visit buttons sit beside each other when their labels fit and stack at large
text. Clear opens its Menu from the header and places Settings in the wide rail
or phone header. Zorro opens its Menu below the task scroll and keeps Settings
in the masthead. Both Menus scroll their command rows and keep Close outside that
scroll. Exit finishes Home.

`HomeRoutePicker` shows Direct, Tor and eligible Nym for ordinary web addresses,
with fixed Tor for onion and fixed I2P for I2P addresses. It uses the saved
Direct/Tor preference as the ordinary default. A Home choice belongs to the next
Visit. It survives edits and recreation until the field is emptied or Visit is
launched. Fixed destinations still take precedence. An unavailable Nym choice
blocks ordinary Visit until the user corrects the address or changes route.
The choice does not write the saved route preference. Home passes the
exact draft to `VisitActivity`, where the user still has to press Open. The
existing route owners retain their confirmation, readiness and load controls.
Editing, pasting or choosing a route in Home starts no request.

On Visit, the three destination rows share one `RowFlow` arrangement: all rows stack the text under the
icon (chevron kept at the end) as soon as a word would split in any row, otherwise all
sit beside. It depends only on row width and text paint and never changes a row's
command or target. These are presentation arrangements over existing owners.
Excluded host fixtures call these same presentation bindings with synthetic
inputs. They establish no native readiness, network, storage, WebView or Android
runtime behavior on their own. The final20-Activity offline coverage map combines
source-matched host checks with scoped API30/current-Android lifecycle, keyboard,
local-content and selected installed-TalkBack observations. The three final UI
follow-ups have independent bounded Astra/high APPROVE verdicts; their earlier
failed tests and review history remain recorded. No network testing or universal
AAA/all-device claim follows; C01 remains explicitly deferred.

The local integration record (local `verification/P-054-local-integration.md`) identifies
the reviewed source and canonical verification. Unfinished P-056 browser changes
are preserved byte-for-byte in a separate checkpoint/worktree; they are not part
of this P-054 production tree. Later P-056 integration must retain both skins and
their existing explicit in-app opening controls while composing its browser action.


## Approved Settings sections (P-065, review corrections)

`SettingsPresentation` composes focused pages inside the original `SettingsActivity`;
page/scroll and modal state are presentation state, separate from saved preferences.
Restored presentation state is data: it is applied once its surface has a real
viewport, anything the user does afterwards replaces it, and a save at any moment
restores the same page, positions and surface. A page's saved reading position is
applied when that page is next laid out; a hidden page has no scroll range yet, so
a position still waiting is saved as restored until the layout that applies it. A
restored modal, its reading position and a position restored into an open dialog are
held the same way, as state until the modal is open or the position is applied.
Native radio tables use the serial appearance writer, with immediate activation
only at the idle boundary above. `AppearanceActivity` owns global-banner visibility
on every refresh, including configuration callbacks from another Activity. Settings
keeps pending appearance feedback in the Appearance page's own status region. Other
Settings pages and sibling Activities use the global banner while a change is pending.
The original screen-protection owner still applies
its live window policy and failure/pending feedback. Complete localized protection
warnings remain next to the switch. `SettingsSurfaces` provides scoped theme
surfaces and protected dialogs/sheets; it has no feature or persistence authority.
Existing Clear wide navigation and approved Nym child screens are retained.

`SharingServersPresentation` reuses original bounded input controls, while
`SharingServersActivity` retains its draft, validation, atomic Save/Restore,
process-wide save gate and asynchronous reader/writer. The visible server selector
changes only that draft. A selector that was open before recreation returns after
the screen's own store read has settled; the open sheet shows the draft, and a tap
the screen cannot accept is undone rather than displayed. A surface opened
meanwhile replaces that waiting selector, which keeps its reading position
while it waits. The restored surface, its reading position and the page
position are saved as restored until each is in place. The selector sheet is
one single-choice collection for
accessibility. Provider/role/privacy warnings
remain in contextual Info; Save/Restore are still explicit local operations. The
successful Zorro summary follows the actual saved result, and Edit returns to the
same draft.

P-065's fidelity correction reparents Clear's original EditTexts with external
labels and the Activity's existing error-row callback path. It retains their
filters/key listeners; a scoped native accessibility delegate reports the current
invalid state and error instead of retaining the detached Material label delegate.
That detached Material field container still observes a reparented Clear field and
restores its original zero minimum height whenever the line count falls; the
screen's own text watcher, registered after it, re-applies the composition's
minimum height.
The server actions adapt to the measured available root height using the original
short-window criteria; moving them changes no save/draft authority. Landing status
captions remain within their own navigation rows, with one visible Zorro live-region
owner for appearance feedback. Native-host captures explicitly select the owned
Info scroller; their results do not establish installed TalkBack/device acceptance.
