---
id: P-053
title: Complete I2P debugger, archives, destination labels, DNS and compatibility
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#b-12-embedded-i2p-lifetime-resource-and-naming
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
  - ../../SPEC.md#d-1-data-preservation
  - ../../SPEC.md#d-2-bookmark-editing
  - ../../SPEC.md#d-3-local-bookmark-export-and-import
  - ../../SPEC.md#d-4-owned-private-content-and-explicit-local-library
design_refs:
  - ../../design/hidden-networks-and-archive-sharing.md
  - ../../design/P-053-remembered-opening-setup-proposal.md
  - ../../design/P-053-dns-containment-decision.md
  - ../../design/P-053-http-client-bounds-decision.md
  - ../../design/P-053-published-client-debugger-reassessment.md
---

# P-053: I2P follow-ups and destination labels

## Problem and evidence

The user requested a separate topic for the remaining I2P work on 2026-10-17.
[P-046 core I2P browsing](P-046-embedded-i2p-feasibility.md) is complete, with
[reviewed production and device evidence](../../verification/P-046-production-i2p-review/acceptance-evidence.md).
The request debugger and archive extensions remain gated, system-resolver DNS
hint leakage remains unresolved, and additional device support is unverified.

This topic owns those follow-ups. [P-051](P-051-live-transfer-feasibility.md)
continues to track Magic Wormhole integration independently.

The selected 2026-10-18 request includes destination badges for bookmarks and saved
pages. The user subsequently clarified that only labels and destination-appropriate
connections are intended, superseding remembered opening configuration. They chose
confirmation before starting a required hidden-network service. All five areas
below remain required, with the later user-approved DNS warning scope below.
Component success alone does not finish the remaining feature/runtime gates.

## Preparation and contract decision — 2026-10-18

Canonical Git owner is the parent Android monorepo. Inspected branches, all four
existing worktrees, staging and local changes before writing. Staging was empty;
unrelated tracked/untracked edits, ignored evidence and application data remain in
their original locations. No P-053 branch existed. Created the isolated
`codex/p053-i2p-follow-ups` worktree from current local main
`b28a1c33e07b4569752765784c8054c2487751c1`, including integrated P-048 and P-051.
Copied the original untracked P-053 ticket without changing/deleting that original.
No branch was reset, rebased unnecessarily, archived or removed; no push occurred.

At the user's follow-up request, audited active branches, all 37 preserved legacy
branch heads and eight historical worktree snapshots. The
[existing-work audit](../../verification/P-053-existing-work-audit.md) records
exact component comparisons and reuse decisions. Existing debugger/archive/
bookmark/compatibility foundations are already in main. Three original-checkout
optional DNS-probe edits are useful uncommitted fixture work to reconcile/carry
explicitly; no separate missing P-053 production implementation was found.

**Approved scope correction:** after the recorded Astra proposal evaluation, the
user explicitly clarified: archive/source and link labels only, Web follows the
ordinary Tor preference, Onion/I2P use their dedicated network, and confirmation
is preferred before starting the service. The
[revised decision](../../design/P-053-remembered-opening-setup-proposal.md) replaces
historical configuration, schema-2/manual-setup proposals and saved-setup actions.
Applied only that approved label/startup amendment to B-1/B-4/D-2/D-4; schema1,
transfer formats, B-10 inert attribution and all independent enablement gates stay.
The exact initial proposal remains archived with its review input hash.

## Current debugger contract — approved 2026-10-19

The user explicitly approved the [published-client/visible-expiry B-12 amendment](../../design/P-053-published-client-debugger-reassessment.md).
Use normal shared pooling and both HTTP protocols; keep actual connection/session
clocks running, display current worker-derived remaining time and expiry warnings,
and preserve epochs/controls/sixteen logical handles plus physical limits/cleanup/
Stop/no replay. Private pools, exclusive pause receipts, pause-clock exclusions and
the additional internal-library heap admission guarantee are no longer required.
The buffering issue is not claimed solved. Earlier fork permission and the
historical analysis/trials below remain evidence, not the selected implementation.
No production fork module was added. All other P053 scope remains required.

## Current DNS scope — user clarification, 2026-10-19

### Authorized narrow DNS-prefetch investigation, 2026-10-19

The user subsequently requested: investigate narrow DNS-prefetch suppression,
retain the warning, and check actual leak prevention and website compatibility.
This authorizes an opt-in diagnostic investigation, not a claim of complete DNS
containment or a change to B-13. Keep the current warning, user's VPN, ordinary
routes, script consent and security policies unchanged. No new resolver, VPN,
external leak-test service, engine replacement or broad JavaScript API wrapping.

**Causal analysis.** The measured static hint reaches the engine's speculative
resolver after HTML enters WebView; normal request interception does not receive
that lookup. Suppressing the actual `dns-prefetch` relation before engine parsing
could remove this trigger. JavaScript-created links, document.write/innerHTML,
frames and response Link headers are separate entry paths. Static-only success
cannot establish that these paths are suppressed. An ineffective header control
was already measured; do not repeat it as the proposed solution.

**Alternatives and risks.** Keep warnings alone (accepted fallback); selectively
patch original HTML attributes (chosen discriminator); fully serialize a parsed
DOM (unnecessary changes to scripts/markup); or wrap DOM APIs (larger compatibility,
fingerprinting and bypass surface, not selected in this trial). Use the existing
pinned jsoup parser's original source positions to patch only actual link rel
attributes. Preserve every byte outside those patches and all other rel tokens.
The first diagnostic accepts only finite strict UTF-8 HTML, refuses ambiguous
positions/bounds, and never silently passes through an unsupported document as a
protected result. These diagnostic restrictions are not an acceptable new blanket
production website restriction. Parser/engine differences and scripts-created
markup remain explicit negative cases, not gaps to hide by modifying scripts.

**Ordered plan.** (1) Add an excluded helper and host regressions with source-byte,
mixed-relation, entity, malformed/raw-text and bound checks. (2) Exercise the helper
at the existing response boundary in an opt-in instrumentation interceptor; add no
shipping hook. (3) On an owned emulator after the shared slot is explicitly free,
compare fresh unique unfiltered/filtered static hints, scripts off/on, and dynamic
holdouts, with independent resolver positives before/after and an outside DNS
observer. Preserve exact source/APK/runtime/observer identities. (4) Compare normal
text/encoding, CSS/image/script, CSP hash/SRI refusal and acceptance, links/forms,
fetch/XHR and frame behavior against unfiltered controlled pages. No arbitrary
user sites/data are sent to a new operator. (5) Record actual results and limits;
keep diagnostic-only if privacy or compatibility acceptance is not met. Required
independent Astra/high review follows implementation/evidence and the brief
implementer correction check; no separate pre-review.

**Acceptance.** No qualified filtered static query with positive same-attempt
unfiltered/resolver controls and healthy observation; exact preservation outside
rel patches; unchanged normal fixture behavior/security refusals; dynamic/header/
frame results separately stated. Missing positive receipts or empty/unhealthy
capture is inconclusive. A counterexample prevents any general "stops the leaks"
claim. The shared slot was explicitly released by zCat and reserved for the two
owned API36 trials below. Existing warning fallback remains the delivery baseline.

**Actual negative result.** Both API36/x86_64/4KiB/WebView133 trials reached all28
hint and four paired compatibility receipts with bracketing resolver controls.
The healthy independent observer recorded52 A/AAAA sends per run: zero for the
four filtered ordinary static cases, and A/AAAA for every filtered DOM/write/
innerHTML/srcdoc/Link-header holdout on both routes. All finite page-function and
CSP/SRI assertions reached their passing receipts. Both Android methods nevertheless
failed final SOCKS fixture health and remain strictly NOT ADMITTED, with no
invented component-complete marker. The changed second diagnostic identified
refused `content-autofill.googleapis.com:443` connections during both baseline and
filtered Tor form fixtures; none was forwarded. Exact133 Chromium source identifies
the default Autofill server, not the contents of any attempted query. No payload
or actual Google transmission was established, and no new Autofill policy was
selected. Keep the filter excluded, retain warnings and preserve these negative
findings. See [bounded evidence and limits](../../verification/P-053-dns-prefetch-suppression.md).
No unchanged retry, endpoint allowance, ignored health failure or shipping hook
is selected. Ordinary clean main/test assembly, all1212 JVM methods and actual
diagnostic DEX/manifest exclusion passed; exact original processes/scopes retired.
Four focused runner/observer checks passed. Fresh-context `/root/p053_dns_prefetch_review`,
`gpt-6-astra`/high, returned **APPROVE — bounded diagnostic research packet only**
on packet `0de817811479cd20f054cae20f21639e6e620cde500600131769dbbd399e352d`,
with no blocking findings or missing checks for that disposition. See
[actual review](../../verification/P-053-dns-prefetch-review/report.md).
Both Android component gates stay failed; no production filter, full-P-053
completion or integration approval follows. Only review/completion metadata was
added after this bounded packet.

The user explicitly selected the fallback discussed in the investigation: if DNS
cannot be protected with the current supported in-app mechanisms without taking
the VPN slot, retain a clear warning and leave the user's VPN alone. This replaces
the original production-containment requirement for this ticket. It authorizes
neither a production VPN nor a browser-engine/isolation migration. Full P053
still requires the debugger/archive/labels/compatibility and final review gates.
The original goal text and investigation history below retain the earlier scope;
this later clarification controls implementation and acceptance.

Follow existing B-13: show the accurate Tor/I2P DNS-hint limitation beside controls,
keep passive VPN observation separate from DNS Not tested, and never promote VPN
presence/provider brand/route readiness to a leak-test pass. Direct DNS is normal
networking; do not label every Direct lookup a leak. A VPN may shield DNS on its
route but is not proof that hints stay inside Tor/I2P. An active leak-test service
like the referenced Mullvad website remains a separate B-13 capability requiring
its own operator/data/endpoint and consent decision; no automatic probe is selected.
No SPEC edit is required to retain this already specified disclosure behavior.

Warning wording plan: make the existing Tor/I2P notice explicit about DNS hints
outside that selected route, scripts-off exposure and the unverified external-VPN
protection. Keep normal request routing, DNS Not tested, separate privacy limits
and all locale/layout/visibility rules. Update only the two existing localized
notices and documentation. Check XML/locales/diff now; run appropriate assembly
and focused existing warning/presentation checks after zCat releases its exclusive
build/emulator window. Do not start new VPN trials. Preserve the unbuilt pending
extension in an ignored capsule and restore only its own unselected deltas.

**Presentation-contract clarification (user-approved 2026-10-23, P-054; presentation only).** The viewer
may show the Tor/I2P DNS-hint notice as one complete localized lead sentence with a direct disclosure
into the existing Network details view, where the complete unchanged warning (DNS hints outside the
route, scripts-off exposure, unverified external-VPN protection, Safe Browsing routing) is drawn and is
the notice's full accessibility description. It keeps the notice's visibility rule, adds no protection
claim, and changes no network, consent or routing behavior. See SPEC U-3 item 7.

## Complete selected scope

1. **I2P debugger:** real STEP/DROP/RUN and debug off/on controls; admission-time
   immutable epochs for main-frame/subresource/native-form work, response-side
   checkpoints, actual remaining-time warning/countdown and specific expiry feedback
   under the approved running-clock/shared-pool contract above. Preserve protocols,
   physical connection capacity, independent generation/session deadlines and
   generation-wide handle/resource ownership through actual cleanup. Enabling
   never reloads or replays; route loss, cancellation and Stop revoke waits.
2. **I2P archives:** actual online capture/export plus explicit archive children
   under B-4; immutable bounded bytes, reader ownership, local recovery,
   recreation/cancellation and same/different-route barriers. Imports remain
   offline and start neither Tor nor I2P. Preserve ordinary archives and Raw Library.
3. **Destination labels and confirmed connections:** consistent Web / Onion service /
   I2P · Eepsite categories from actual parsed hosts. Captured archives retain/derive
   their known source category on save/close/reopen and display Offline snapshot
   separately. Imported/received source is declared/unverified; absent/ambiguous
   origin stays Unknown source. Each bookmark/native archive Link follows its own
   actual destination: Web uses the ordinary Direct/Tor preference, Onion uses Tor,
   I2P uses its fixed viewer. Confirm before a required new engine start, preserve
   explicit I2P Start/Load and B-4 online confirmation/retirement, and never fall
   back or replay. Listing/saving/restoring starts no network. Preserve schema1,
   exact keys/Raw bytes and transfer formats. Selected-post metadata remains inert.
4. **DNS disclosure and external-VPN coexistence:** retain truthful, visible
   warnings for the measured WebView DNS-hint path outside Tor/I2P, including
   scripts-off behavior. Leave the VPN slot to the user. Keep passive VPN status
   and untested DNS results separate; no brand-derived protection or hidden active
   probe. Document the supported-WebView control gap and preserved investigation
   evidence. Production containment/new engine architecture is outside this
   clarified delivery scope.
5. **Compatibility:** actual API30 and each additionally claimed ABI/page-size/
   provider cell through composed routing, refusal, lifetime and retirement.
   Native packaging is separate evidence. The user approved minimum API30 on
   2026-10-18; no native-admission bypass, relaxed retirement proof or inference
   from historical API26/current cells is allowed.

## Approach and boundaries

Extend the existing generation, renderer and request owners under the accepted
B-4/B-12 rules. Preserve explicit Start/Load, verified Stop/retirement, bounded
resource ownership, no direct fallback, no automatic replay and offline imported
snapshots. Keep the accurate privacy limitation visible while DNS leakage remains.

Before implementation, trace each affected flow and record its causal analysis,
alternatives, risks and ordered changes here. In particular, identify which
resolver paths can actually be controlled before selecting a DNS fix. A proposed
contract change requires separate explicit user approval. This topic does not
select a Wormhole-over-I2P transport. No benchmarks.

## Initial causal analysis and ownership — historical integration-base findings

Source inspection is against the current integration base, not a historical
checkout. Relevant existing owners and confirmed gaps:

- `I2pVisitActivity` specializes `WebActivity`; `I2pController`/private
  `I2pPreparationService` own preparation, generation and exact renderer admission.
  `WebActivity.setAdvancedLayout` disables I2P debugging, and `runOrDebug` explicitly
  refuses a forced pause because no finite HTTP/2 resource policy is admitted.
  `RequestDebugger` uses current switch state at checkpoints; it is suitable for
  the preserved Direct/Tor behavior but cannot supply B-12's immutable admission
  eligibility simply by enabling the I2P switch.
- `ViewerRequestScope` owns Call cancellation and response disposal, with separate
  off-main cancellation/body-cleanup pumps. Its `finish` detaches work before
  cleanup actually completes. Therefore active handle count or interception return
  cannot refund the new generation-wide debugging reservation. Pause admission,
  epoch revocation and work invalidation need an atomic ownership decision; no
  blocking I/O, IPC, body close or callbacks may execute under those locks.
- `NativeRouteBroker.Session` owns physical slots, acquisition, stream progress and
  absolute deadlines; `I2pRouteConnector.Pending` registers before lookup and
  owns/resets even a late returned stream. There is no debugger acknowledgement
  authority in the inspected `StreamOwner` interface. A new pause binding must be
  minted from the private worker's exact actual final stream/exchange, not inferred
  from URL, endpoint, selected pool or a main-process callback. Registration must
  be bounded and revocation races must leave no surviving hold.
- `WebActivity.permitsOnlineArchiveExport` returns false for I2P;
  `WebViewExportActivity` enforces this before export. Existing capture uses
  `saveWebArchive` with a 30-second wait and cancellable job/stage cleanup.
  `ArchiveLinksController.confirm` currently admits Direct/Tor/onion only.
  `ArchiveSnapshotOwners`/session own committed bytes independently of renderer;
  native route coordinator/runtime own destruction, retirement and proxy clearing.
  Extend those owners, not a second archive session or router controller.
- Library Raw pages use `RawSavedPage`/`RawPageRenderer` and the original
  `PrivateLibrarySession`/`OwnedLibrary`/`OwnedContentStore` owners. Their fixed
  display policy and reader/renderer closure proofs remain required for source
  children. Keep Library's API28 decoder admission separate from application
  minSdk26 and I2P compatibility. Existing owned journal is v10 after P-051;
  never overwrite it with P-048/v9-era persistence code.
- Viewer bookmark creation currently sends only URL/title to
  `AddressBookDetailActivity`. `UrlRecord` has only URL/name/topic/description/
  timestamp; `AddressBookDatabase` uses schema 1 without a destructive fallback.
  `UrlRecordDao` performs atomic original-key edits and returns detached copies.
  Historical route/settings cannot be recovered from these fields and are no
  longer requested. Host-derived labels fit the existing schema1/no-network model.
  Onion confirmation currently covers an off-preference override; it also needs
  to guard a new Tor start when the ordinary preference is already on.
- `ViewerDestination` validates/parses host locally and distinguishes ordinary,
  onion and I2P without DNS; its legacy `UNSUPPORTED_I2P` enum name does not mean
  production I2P is absent. `I2pVisitDestination` supplies actual I2P admission.
  Badge projection must reuse these parsers without turning a display category
  into route permission. Host identity, route and provenance are separate facts.
- P-046's [DNS observations](../../verification/P-046-production-i2p-review/dns-observations.md)
  record 28 successful synthetic UDP53 sends with positive Direct/resolver controls,
  including I2P scripts off/on. Current `I2pDnsDeviceTest` asserts real route owners,
  injects an owned hint document and observes zero adapter destination requests.
  Its pre-Start/post-Stop assertions prove renderer unavailability, not an executed
  hint case in an unavailable renderer. It observes host Netsim sends, not every
  guest UID or sendmsg/TCP/encrypted DNS path. This points beyond adapter SOCKS
  hostname delivery; exact current provider/resolver ownership remains to be
  established before choosing containment.

### Alternatives and decision criteria

- **Debugger:** prefer extending existing request/generation/broker ownership with
  an I2P-only admission identity, per-Call exclusive zero-idle pool and actual
  worker pause receipt. Reusing a shared multiplexed pool cannot prove exclusive
  exemption; disabling HTTP/2, increasing idle timeouts, resetting activity clocks,
  draining complete bodies or auto-continuing on failed acknowledgement violates
  B-12. Before activation inspect pinned OkHttp 5.5.0 and prove finite per-Call and
  aggregate HTTP/2 buffering, connection attempts, client/pool and pending-cleanup
  bounds. Do not guess numbers or treat sixteen handles/16 KiB relays as a heap
  proof. If supported APIs cannot enforce the policy, record a concrete blocker;
  the required feature remains incomplete and visibly unavailable.
- **Labels/persistence:** derive bookmark and Link categories locally from the
  existing parsed host; no Realm migration or setup sidecar is needed. For saved
  pages, use the original capture observation or bounded unambiguous main-document
  source, never an outgoing link, filename or current preference. Cover the real
  MHT export/retained-copy/reopen path as well as Raw Library. Prefer derivation
  from existing immutable bytes; any necessary finite local category metadata
  belongs to original snapshot/item ownership and accounting, with preserved v10
  recovery/bytes/protocols. No parallel registry or automatic Library publication.
- **Opening:** use existing entry/readiness/consent and archive-child confirmation.
  Add the required onion start confirmation even with global Tor on; reuse existing
  disclosures without duplicate prompts where possible. A label never authorizes
  startup, changes global preferences, bypasses naming or changes an existing
  viewer's route. A ready authorized engine can be reused through current admission;
  pending/stale/blocked state cannot auto-restart. Selected-post source stays inert.
- **DNS:** first distinguish renderer speculative resolution from adapter, broker,
  private-router bootstrap and system-service activity using synthetic names and
  actual process/network receipts. Evaluate supported provider/platform controls
  against static and dynamic hints before selecting any mechanism. JS-only DOM
  rewriting cannot cover scripts-off markup; response headers, successful proxy
  loads and SOCKS hostname delivery already fail to establish containment. A
  VPN/new renderer/resolver framework is a separate architecture decision, not
  implicitly authorized by a containment objective.
- **Compatibility:** use existing composed production paths on actual measured
  cells. Packaging, host-only tests and diagnostic-package admission remain
  separate. Investigate specific native identity/provider refusal causes; never
  remove admission checks to force the approved minimum-API30 cell to pass. No extra ABI/page-size claim
  until that exact runtime cell is available and checked.

### Risks and preserved boundaries

Late HTTP/2/background cleanup may retain resources after UI completion; stale
pause claims may exempt the wrong exchange; shared generation Stop must cancel all
owners without refunding unretired capacity. These are principal debugger risks.
Archive cancellation can race save callbacks, reader release or child launch;
preserve staged producer ownership and one-use receipts through actual destruction.
Categories must not misrepresent imports, grant consent, corrupt an exact-key edit
or escape Library's no-backup/charged storage. Do not add metadata/configuration
machinery for facts already derivable from exact current URLs. Capture labels must
survive the actual export/retained-copy/reopen workflow without rewriting Raw bytes.
DNS observation gaps must not become a No leaks label. Compatibility refusal must
not become fallback or weakened retirement. Shipped en/cs/es/ru, accessibility and
large text apply to every new control. Preserve identity/names, explicit Start/Load,
foreground/unmetered policy, no restart/replay and P-051 live delivery. No benchmarks,
new endpoints, Wormhole-over-I2P or unrelated worktree/application cleanup.

## Initial ordered implementation and validation plan — superseded where amended above

Epoch implementation detail (before coding, 2026-10-18): extend the original
`RequestDebugger` mutex/queue with an immutable per-request Admission minted while
the switch's enabled epoch is observed. Its own identity keys all checkpoints;
future I2P integration must capture it at work admission before client allocation.
RUN/off revoke the epoch under the same queue mutex that registers a pause. STEP
keeps the epoch. Later enable cannot make old/ineligible work pause. Keep the old
checkpoint-based API for Direct/Tor unchanged. Admission eligibility is not a
resource reservation, transport acknowledgement or route permission, and originally
eligible work must keep its private-pool disposition even after the epoch is revoked.
Test admission-before-enable, off/on and RUN/re-enable, response ordering after STEP,
foreign tokens, stale work and revocation racing registration. Do not connect this
to I2P holds or enable controls until B-12 resource and worker-receipt proof exists.

Pinned client source investigation: official Maven Central okhttp-android5.5.0
source archive retrieved into ignored storage, SHA256
`a6f0fb39a3af37cc6ef02126466fd03c59437d75e2b175598d9b733c1e31afbf`.
Inspect real queue/window/control-task ownership rather than copying an older client.
The same original `RedirectCookieUtils` client uses one OkHttp Call with interceptors,
so its redirect identity need not be replaced by parallel per-hop Call owners.

Label/startup implementation detail (before coding, 2026-10-18): reuse
`ViewerDestination.Kind` for one resource-backed label projection; add the root
MHT source kind to `ArchiveDocument`'s immutable parse result without changing
index/Raw bytes or parser admission. Standalone HTML with no explicit main source
stays Unknown; an HTML base/outgoing link cannot supply capture origin. Show the
source separately from Offline snapshot in ordinary/Raw opening, and update
bookmark draft/list labels locally on URL changes. Library list category persistence
is not yet selected: do not add a registry or guess from filenames/route preferences.
The actual MHT capture/reopen source must still receive device proof. For onion
startup, expose the controller's existing started observation (not readiness) and
reuse the existing entry confirmation when an onion visit would make its first
start even with global Tor on. Existing ready/authorized owners still use exact
route checks; confirmation cannot grant those checks. Focused JVM source-origin
cases and actual bookmark/startup/cancellation/recreation device cases distinguish
these changes from simple string matching; debug build/test compile and lint follow.

1. Record the user's label/confirmed-start scope and amend only those agreed
   SPEC clauses (done; implementation unverified). Continue tracing before choosing the
   HTTP/2 resource policy or DNS mechanism; materially disproved premises require
   plan revision before coding. Build a source/artifact identity manifest to scope
   reusable evidence and later review.
   Use the existing-work audit to carry only necessary DNS fixture deltas from
   the original checkout, preserving originals and reconciling their reviewed
   source identities. Reuse already-integrated foundations; no blanket historical
   branch merge or replacement of newer P-048/P-051 owners.
2. Establish the B-12 resource prerequisite with exact dependency/API inspection
   and focused actual ownership/buffer/allocation evidence. Implement admission
   epochs and capacity before any private pool or checkpoint allocation; connect
   original cleanup completion and private stream acknowledgements. Exercise actual
   UI STEP/DROP/RUN/off/on, main/subresources, response pauses, HTTP/1.1/2 and native
   form checkpoints, revocation races, bounded exhaustion, route loss and Stop.
   Explicitly test enable while a previously ineligible response is outstanding.
3. Extend original archive capture and child-launch owners for I2P. Test actual
   produced immutable bytes/offline roundtrip, cancellation before/after capture,
   blocked/late callback cleanup, recreation, retained snapshot reader release,
   same/different-route children, stale confirmation, failed destroy/clear and
   explicit local recovery. Import/display must show no router start/destination
   request; missing process-local receipt requires Import again.
4. Add one host-category projection reused in bookmark list/edit and archive Links,
   plus bounded capture/source-category projection for ordinary/Raw offline pages.
   Preserve schema1/exact fields and v10 items/recovery. Verify save/close/reopen on
   the actual MHT export/retained-copy and Library paths, declared/unknown imports,
   no rewritten payloads/transfer formats and no automatic Keep. If category storage
   needs an internal format change, test data-preserving old-item handling explicitly.
5. Wire required-network confirmation through original routing/consent. Test
   Web-via-Tor versus Onion/I2P, deceptive path/query/userinfo suffixes, URL edits,
   invalid/unknown origins, ready versus new-start engines (including onion with
   global Tor on), unavailable routes/names, Cancel, fresh scripts/forms and
   recreation/stale confirmation. Fixed online viewers cannot silently switch route.
   Confirm Selected-post attribution remains inert. Count network/router admission
   during mere list/restore/save; require zero. Test shipped locales/large text.
6. Run a focused DNS reproduction/control baseline only when observation is ready;
   retain original-leak positive evidence for the exact current source/provider.
   Compare static hints scripts off/on and dynamic hints scripts on, ordinary/onion/
   I2P synthetic hostnames, current ready owners and unavailable/retired renderer
   refusal. Revoke readiness while an existing actual document is owned where
   reachable. Bracket with resolver/Direct controls, positive datagram receipts and
   observer health/time attribution; include other actual resolver paths if claimed.
   A no-document case is refusal evidence, never a negative executed-hint result.
   Prove the selected fix on production paths without hidden test-only suppression;
   retain visible limitations until proven. If not feasible, stop for the concrete
   architecture/contract decision rather than marking this acceptance complete.
7. Run API26 and current-Android composed admission/HTTP/HTTPS/refusal/no-fallback,
   lifecycle/Stop/original-process retirement plus actual provider observations.
   Extend claims only to additional available measured ABI/page-size/provider cells.
   Preserve app/library capability separation and document unavailable cells.
8. Run meaningful JVM regressions, debug/test assembly, affected lint and device
   workflows through `scripts/test-local.sh` after preflight. Adjacent checks cover
   Direct/Tor debugger and body/redirect/form ownership, ordinary archive children,
   P-048 Library Keep/Delete/Raw/reopen and P-051 explicit Send/Receive/cancellation/
   retirement. Reuse evidence only after affected source/artifact identity checks.
   Clean ordinary artifacts after diagnostic overlays and verify actual manifest/
   DEX exclusion. Request the physical phone only for necessary missing evidence;
   preserve its settings/data. No repeated unchanged runs or performance campaigns.
9. Make the brief implementer correction check, then one independent fresh-context
   `gpt-6-astra`/high review via the repository reviewer procedure covering all five
   areas, full new-file diff and actual evidence. No pre-review agent. Resolve
   findings; after three consecutive substantive rework rounds reassess the original
   diagnosis/options using all findings before further patches.
10. After approval and required verification, recheck intervening main/P-048/P-051
    changes and resolve shared owner dependencies explicitly. Integrate one focused
    squash commit into local main while preserving unrelated staging/edits and
    branches. Update architecture/AGENTS where behavior changed, regenerate the
    board and mark done only after integration. No push or distribution.

## Host cancellation composition follow-up, 2026-10-19

The last goal turn was a status-only response (no implementation progress). The
current source/evidence audit confirms that original-worker Stop is still unproved:
owned run8 reached navigation disposal but failed before Stop, and run9 failed at
the pinned bootstrap's HTTP429. Do not repeat that unchanged external failure or
substitute host cancellation for worker/process/native retirement.

The existing JVM tests separately cover debugger wake/revocation and request-owner
disposal using fake Calls. The next useful source-only check composes the actual
published OkHttp Call, a bounded owned loopback HTTP/1.1 origin, RequestDebugger,
ViewerRequestScope and I2pDebuggerCapacity. This distinguishes returning a cancel
acknowledgement from the original socket closing and producer actually exiting.
The shared heavy/emulator window remains reserved for zCat.

Add two host cases: cancellation during an actual blocked response read, and
cancellation while the original response is held at an admitted debugger checkpoint.
For each, observe one exact incoming request, original peer EOF/reset before fixture
cleanup, no response delivery/replay, waiter exit, and no capacity refund while the
original producer's final exit is deliberately held. Release that original exit,
require zero capacity, and join all owned threads. Exercise scope pause and permanent
close separately. Preserve normal shared published pooling/protocols; do not add a
product transport, timer, pause or retirement authority. This is preferable to more
fake-Call assertions or an unchanged bootstrap retry because it observes the real
socket and app-owner boundary without claiming Android/I2P composition. Bound socket
and thread waits; fixture teardown must not create the closure used for success.
Standalone compilation/JUnit with pinned dependencies and a128MiB heap is the
focused check while Gradle/emulators are reserved. The first compile passed but
runtime lacked Android Log and failed before any socket. The Android variant is
not a standalone JVM runtime; its normal AGP Log stubs also throw when a real client
is instantiated. Rather than introduce fake Android platform classes or alter the
app/unit-test dependency graph, keep this opt-in class in scripts/probes and use
the same published5.5.0 client's official JVM variant, located by the cached root
module metadata. Verify its published artifact metadata and record hashes. Android
TLS/worker checks remain independent. Record actual commands/results and limitations.
No product behavior/SPEC/dependency change is selected.

The final host probe passes both methods/four pause-close cases with actual sockets
and a FIFO test cleanup-drain sentinel. Removing only the producer-exit barrier in
copied source fails both methods at the exact premature refund assertion. Sources,
commands, variant comparison, failed earlier attempts and negative controls are
preserved in the [resource evidence](../../verification/P-053-debugger-resource-gate.md#host-socket-and-debugger-owner-cancellation-composition-2026-10-19).
This is new host app-owner evidence, not original-I2P Stop or Android acceptance.
zCat explicitly reported its API36/16KiB debug cell terminal and its release cell
running, with further matched/assistive checks still holding the reserved heavy
window. No pURL heavy job was started, and no final review/integration is claimed.

## Native Tor adjacent failure discriminator — 2026-10-19

The previous goal turn made progress: real published-JVM socket/app-owner positive
and early-refund negative controls, with exact preserved source/artifact evidence.
The heavy window remains reserved for zCat; its latest authoritative thread snapshot
reports an active release16KiB cell, not a release of the shared slot.

Source audit of the failed six-method LiveDelivery batch establishes only native
controller FAILED/TIMEOUT/generation2. Saved system log has no native bootstrap
stage, and the test assertion did not distinguish the30s missing-control deadline
from the90s circuit deadline. No cause (transport blocking, readiness, emulation or
product regression) is established. Do not lengthen deadlines, add automatic Retry,
change engine lifecycle or rerun the same opaque experiment.

Before the next required Tor run, enhance only that test's failure observation:
capture the original controller's fixed state/generation/failure, controlSeen,
binding/worker-alive flags, observed attempt age and actual configured deadline on
the main thread. Read the existing native backend's fixed initialization booleans
only. Do not bind, invoke control commands, suspend/modify threads, start a new
observer worker, inspect circuits/hosts/keys/payloads or change readiness authority.
Emit bounded instrumentation status and include it in the still-failing assertion;
observation failure must not promote readiness or hide the primary failure.

A second fixture ordering issue is visible in receive(): it allocates the external
synthetic sender/code before attempting Tor startup. The host peer's absolute350s
clock then includes up to90s unrelated Tor setup, reducing the time available for
the actual transfer. This is not the cause of the recorded controller timeout.
Move the existing visible Receive/route/start-Tor controls before peer allocation,
then enter its newly allocated code and use the same explicit transfer consent/Start.
This preserves product clocks, routes and transfer assertions; no peer deadline is
extended. Direct uses the same controls without any Tor startup. Compare exact
source deltas, compile the changed Android test against preserved published ordinary
main/test classpath with bounded standalone javac, and leave actual Android/Tor
acceptance pending the exclusive slot. No shipping behavior or SPEC change selected.

Implemented the fixed local failure observation and route-before-peer ordering.
Final standalone javac passes12 classes against119 unchanged frozen Android-test
sources and the preserved main/current cached AndroidX classpath. The initial
compile lacked AndroidX test dependencies; the final artifact is compile-3, with
exact dependency/source/command evidence in the [resource record](../../verification/P-053-debugger-resource-gate.md#next-native-tor-adjacent-run-failure-discrimination-and-peer-ordering).
A brief implementer correction check added diagnostics for a never-settled startup
and guarded instrumentation status failure so observation cannot hide the primary
readiness assertion. No Android/native execution, production change or timeout fix
is claimed; device, full-scope review and integration gates remain open.

## Paused debugger adverse-event coverage — selected test plan, 2026-10-19

Current requirements-to-source audit finds a concrete coverage gap: existing
I2pAdverseDeviceTest changes network/screen only after preparing an empty route.
Owned debugger run8 covers controls/body/navigation but not even explicit Stop;
there is no composed paused-request network/screen case. Published timing and the
host socket probe are useful components, not substitutes. Subresource, native-form
and actual expiry composition remain separately missing.

Extend the existing owned TLS debugger fixture test with two separately named
methods, sharing the original control/body/navigation prefix and ending instead
with actual Wi-Fi loss/replacement or screen-off/return while its fresh request
is paused unsent. Keep the original explicit-Stop method and default selection.
Before any global command require the existing exact owned API30/36 ranchu/x86_64/
4KiB profile, interactive/unsecured state and Wi-Fi facts. Record original network,
preparation, exact paused-work identity, identity/names and main-request count.
Observe original authenticated retirement without Activity dispatch while the
screen is off; reuse the existing original-process retirement assertion. Restore
only the exact test event, require the original cause, no pause/capacity, no new
generation/Load/send and preserved identity/names. Finally restore the event even
on failure; retain primary and cleanup failures. No physical phone, controller
replacement, cached/fake readiness, deadline change or automatic replay is selected.

The runner will allow only those three exact singleton method selections under
its existing owned-profile validation, result identity, memory and guest guards.
Add focused fake-SDK selection/refusal controls; compile Android source against
the preserved main/current cached test dependencies. No emulator/build overlaps
zCat. These are newly implemented tests, not runtime acceptance; the next owned
device runs still require qualified bootstrap and exclusive slot release.

Implemented both separate adverse methods with original worker/body/navigation
prefix, exact unsent-work identity, event preconditions, authenticated retirement,
restoration and no-replay assertions. The wrapper freezes a closed stop/network/
screen selector; runner and result checker require that exact singleton case.
Standalone compilation passes11 classes against119 unchanged test sources; all15
final host runner/profile/result controls pass. The first new multi-selection
negative check found that the existing generic selector guard refuses even earlier
than the test expected; only that expected diagnostic was corrected. The brief
implementer check moved the restoration-complete marker after actual recovered
network/screen observation so a failed restoration still reaches finally cleanup.
See the [scoped evidence](../../verification/P-053-debugger-resource-gate.md#paused-request-adverse-cases-prepared-device-gate-remains-open).
These methods have not run on Android; original Stop, actual expiry, subresources,
native forms and exhaustion composition remain required. No production source or
SPEC changed. zCat explicitly retained the window after its completed16KiB cells
because its real-offline baseline exposed an existing null-capabilities crash;
pURL has not taken the window or touched its devices.

## Held-response expiry coverage — selected test plan, 2026-10-19

The previous turn added/compiled paused-wait network/screen cases with15 passing
host admission controls; their Android gate remains open. The next missing B-12
case is the actual final warning/expiry/STEP refusal. The existing owned endpoint
already holds only headers for up to90s without reading/writing body traffic until
explicit release; the independent production broker inactivity limit is60s. Reuse
this fixture unchanged rather than adding a monitor, new endpoint or timer bypass.

Add a separate exact expiry method sharing the real original worker/admission/
DROP/two-STEP/timing prefix. Retain the original published Connection's numeric
local port, Call and authenticated worker incarnation. Require its initial fresh
row, the actual visible final15s warning and decreasing observed deadlines while
the same sent pause remains undecided. Then require a fresh original-worker timing
table without that exact connection while the same route/generation/session remain
usable. A missing/stale table is not closure proof and must not satisfy this check.
The row is observation only, not a resource-refund or final-retirement authority.
Never accept elapsed time alone, a nominal allowance or a different connection.

After this observation, explicitly choose Keep waiting if the normal60s prompt is
open, then STEP. Require a visible specific unavailable-time/possible-expiry refusal,
no delivered page, no second main request, exact old-work disposal and zero capacity
only through the original request cleanup. Use the existing separate release
request only after failure to retire the owned host holder (not to replay the page),
then explicit Stop with full original retirement and preserved identity/names. The
test proves the user-facing expiry path, not all possible failure attribution or
I2P byte/total-DNS containment. Keep independent host90s, worker60s, generation and
runner bounds unchanged. Add only the fourth closed singleton selector/result
scope; compile and validate its host controls while zCat retains the heavy window.
Runtime acceptance still requires the actual selected method and original devices.

The fourth exact method is implemented without changing the host fixture or any
product code/timer. Standalone javac passes11 classes against119 unchanged frozen
test inputs. All17 final host controls pass: six runner, five profile and six
exact-result/default/early-wrapper checks. The [resource evidence](../../verification/P-053-debugger-resource-gate.md#held-response-final-warningexpiry-case-prepared-not-runtime-acceptance)
records exact source/dependency hashes, compile logs and scope. The brief correction
check requires a visible warning, tolerates a transient unavailable sample only as
non-evidence, and accepts disappearance only from a fresh authenticated table for
the original connection. Neither row disappearance nor elapsed time refunds work
or proves final worker retirement. No real Android/expiry result is claimed; the
four original-I2P method gates and the full remaining P053 gates stay open.

## Subresource epoch/control coverage — selected test plan, 2026-10-19

Previous turn progress: separate expiry case compiled with17 passing host controls;
no Android result. Current owned fixture has no subresources, so main-frame and
host epoch tests cannot prove native WebView subresource composition. Add one
separate resources case. Keep the old document/fixture paths unchanged; only the
nonce-gated good endpoint gains a held document with two scripts-off stylesheets
and two fixed bounded CSS responses. Host checks cover exact bytes/metadata and
wrong-nonce/endpoint refusal. All original fixture/resource deadlines stay.

Install test observation/gating with the existing selected client before any Call,
preserving its pool/protocols/event factory. Release and STEP both main response
checkpoints without RUN, then require two actual subresource pauses with the
original enabled epoch and distinct work. STEP the oldest through Call creation,
DROP it before send and prove exact disposal/zero stylesheet sends. Off/on releases
the other old admission; a finite test-only network-interceptor gate ensures the
response arrives after the new epoch exists. Release that gate and require exactly
one resource delivery, no revived response pause, no main reload/replay, then full
original Stop/identity/naming preservation. The gate blocks only the original
request thread for at most8s, preserves running worker clocks and releases before
Activity cleanup; it grants no production pause/transport authority.

Keep exact singleton wrapper/runner/result selection, host fixture tests and bounded
standalone compilation. This new case is not native forms, sixteen-slot exhaustion,
all-provider or Android acceptance until executed. zCat still owns the heavy slot.

Implemented the separate resource page/CSS and fifth exact device case. Five host
fixture tests and20 runner/profile/result/receipt controls pass. The brief correction
check now counts every network-interceptor attempt before duplicate rejection;
that Android-only change passes standalone compilation (12classes/119 frozen test
inputs), and the unchanged host-admission/fixture source scope is explicitly audited.
See the [resource evidence](../../verification/P-053-debugger-resource-gate.md#native-subresource-epochstargeted-controls-prepared-not-runtime-acceptance).
No real Android/subresource/Stop result follows. A separate single pinned-URI host
status observation returned200 after the prior Android429; it imports no signed
payload and supplies no Android readiness. The next desired runtime is the corrected
original API30 explicit-Stop case, after zCat's explicit clean handoff. Existing
caps/guards, fresh bootstrap/identity and ordinary restoration remain required;
no alternative seed, trust or timer change is selected.

## Next original-worker Stop trial after explicit handoff — 2026-10-19

zCat explicitly released the shared window after retiring its API36 assistive
device. Independently verified ADB empty, no zCat/pURL test scopes, original host
namespace/boot,10640MiB available memory and32592MiB available disk. The documented
process-local Intel profile reports accelerated Iris Xe; actual emulator renderer
still must be recorded. Vulkan remains disabled and the owned API30 AVD stays
read-only. No global driver/device/network setting changes.

Run one fresh default-stop owned fixture attempt (api30-10) with current sources,
published client and all original source/APK/bootstrap/owner/retirement gates. The
single host200 observation changes the previous availability evidence; it is not
a signed/Android bootstrap bypass. Keep5/6GiB,512MiB swap,CPU300%,8192MiB floor and
10GiB disk guard. An outer20-minute diagnostic wall bounds this shared scheduling
window; an abort is incomplete harness evidence, never a product timeout or pass.
Freeze source files throughout the run. Preserve every original artifact/identity
and failure; retire original peer/guest/scoped workers before ordinary clean
restoration and actual diagnostic exclusion. Then explicitly hand the window back
to zCat for its requested API26 follow-up. No unchanged retry is authorized by a
failure, and no final P053 acceptance/review/integration follows from a single case.

Actual trial10 reached real bootstrap/readiness and unsent DROP/two pre-send STEP
controls, then failed its first owned HTTPS response wait (84.826s). An I2P port443
stream reached the host; no TLS/header success was recorded. Refusal events fall
inside the wrapper's post-failure peer retirement interval and do not attribute
the original generic HTTP failure. All1549 inputs stayed fixed, build/lint/1214JVM
passed; raw failure/source/APK/identity/timeline evidence is preserved. Original
peer/emulator retired and ordinary restoration7 passed1214JVM/lint/actual exclusion.
The shared window was explicitly returned to zCat. See the [scoped result](../../verification/P-053-debugger-resource-gate.md#original-api30-stop-trial10-readiness-passed-first-https-response-failed).
There is no Stop/body/complete-debugger pass, no unchanged retry and no production
change. The next diagnosis needs original client exception/phase observation before
Activity teardown; current evidence does not distinguish transport from page-status
failure. All remaining five-area acceptance/review/integration gates stay open.

## Original-call failure discriminator — selected plan, 2026-10-19

Trial10 proves route readiness and an accepted owned I2P stream, but its generic
page error does not identify the original HTTP failure. The current outer failure
report runs after Activity cleanup and therefore observes OWNER_LOST/cancellation.
The host refusal receipts also follow runner failure. Neither attributes the
initial error. A stale page-status callback from the preceding same-URL DROP is a
competing hypothesis to SOCKS/connect/TLS failure; neither is selected as a fix.

Use a test-only application interceptor installed before the first Call to attach
an additional published `Call.addEventListener` observer before connection work.
The pinned 5.5.0 RealCall atomically composes listeners; preserve the existing
event-listener factory, shared pool, protocols and authenticated timing observer.
An existing network interceptor alone is too late to observe connect/TLS failures.
Do not replace the production listener, change transport policy, suppress a page
failure, retry a visit or extend any deadline.

Record at most sixteen exact controlled-main-URL Call identities as local ordinal
numbers, fixed phase/counter labels, monotonic elapsed intervals, status codes,
and bounded exception class names (no messages, URLs, nonce, headers or payloads).
Include the current page state's fixed adapter/provider outcome flags and numeric
reason/status under its original monitor, without recording its address/token.
Snapshot immediately when the response-head wait fails, inside the live Activity
scope before teardown, and preserve that immutable snapshot independently of
later cleanup callbacks. This is observation only, never disposal/refund/retirement
authority. Extra listeners must remain short, nonthrowing local updates.

Ordered validation: add the observer as a shared test fixture, compose it with the
exact device test without changing its success/failure gates, and exercise the
same observer against a real owned loopback socket using the published JVM variant.
A stalled-header/read-timeout case must retain the original factory listener,
record the original failure before cleanup, observe socket closure and join owned
threads. A response case must report real status/connection progress; verify that
snapshots do not change after cancellation and that bounded output omits private
request/error text. Compile the Android test against the pinned dependencies.
An actual next device run still needs an explicit shared-window release, frozen
source/APKs and all existing admission/retirement/ordinary-restoration gates.

Implemented only in shared test fixtures, the original owned Android test and the
excluded host probe. All four real host socket methods pass: two added-listener
timeout/response cases and the two existing cancellation/ownership cases. The
original factory still receives its events, peer closure precedes fixture cleanup,
and a frozen pre-cleanup receipt survives later cancellation. A copied-source
negative control omitting only listener attachment fails exactly the two new
observation cases; existing cancellation cases pass. Standalone Android compilation
passes (14 generated classes, source inputs unchanged). The initial sandbox bind
refusal is preserved separately; these socket results used the ordinary host
namespace without any emulator or external traffic. This prepares a discriminator,
not a transport fix or original-worker runtime pass. Raw checkpoints:
ignored `.scratch/p053-debugger-failure-observer-checks-2/checkpoint.json` and
`.scratch/p053-debugger-failure-observer-negative-1/checkpoint.json`.
The final page-flag addition also compiles separately (14 classes); only the
Android test differs from that host packet. Exact-profile/result checks pass13/13.
The artifact verifier now additionally requires the shared observation fixture in
the test APK and excludes it from the main APK. This assertion still needs an
actual newly assembled artifact; the prior APK cannot prove a new fixture absent.

Next single runtime discriminator, after zCat's explicit release and independent
empty-ADB/scope/resource checks: run the unchanged exact Stop method once on the
owned API30 cell with these added observations. Preserve its failure as well as
the original client/page flags; do not reinterpret a generic page failure as a
successful response. Existing source freeze, 5/6GiB memory, CPU300%, 512MiB swap,
8192MiB available-memory and10GiB disk admission,20-minute outer diagnostic wall,
original peer/emulator retirement and clean ordinary restoration remain required.
No production code, clocks, seeds, retry behavior or readiness gates change.

## Original API30 trial11 and Stop barrier discriminator — 2026-10-19

After explicit final zCat release and independent empty-ADB/scope/resource checks,
one exact Stop method ran on API30/x86_64/4KiB/Google WebView83.0.4103.106 with the
new test observations. Diagnostic assembly/lint and1214 JVM tests passed; actual
APK inspection admits the observer only in the test APK. All1550 frozen inputs
remained unchanged. The actual method failed126.787s at explicit Stop retirement.

This attempt passed actual router/viewer readiness, unsent DROP, both pre-send
STEP checkpoints, response inspection and decreasing authenticated idle/active
clocks, explicit fixture release, RUN and exact page delivery with one counted
main send. It also reached a fresh admission epoch and exact original Call/body/
binding disposal (zero pending disposals/bindings, no disposal failure), with only
the new unsent work charged before Stop. There is no response failure snapshot:
the prior trial10 HTTPS failure was not reproduced, which does not establish its
cause or make that original failure a pass.

At Stop's30-second functional deadline the recorded cause is STOP; Binder death,
identity-specific process absence and writer retirement are positive, but
`nativeCleared=false`, retirement STOPPING and failed barriers empty. It remains
the same after the failed naming-restoration guard. Do not claim complete Stop,
post-Stop capacity release or final identity/names restoration. The test correctly
refused naming writes without full retirement. Raw XML, UTP logcat, original source,
APKs, host receipts and identities are preserved in ignored
`.scratch/p053-owned-debugger-api30-11/`. Original peer/emulator retirement was
independently verified in the captured host boot/namespace. Ordinary restoration8
passed clean assembly/lint/1214 JVM and actual CA/assets/main-observer exclusions;
its captured original process and scope retired, ADB/heavy scopes are empty and
the window was explicitly released. No phone/data or production transport change.

Source trace: Controller revokes the native cohort before notifying/destroying
renderers; only after actual WebView destruction does the registry remove members.
The registry separately waits for the retained private runtime retirement and
asynchronous proxy-clear completion before returning its exact reservation proof.
The owner flags do not identify which of those barriers is pending. Possibilities
include an unreleased member, incomplete runtime retirement, missing proxy-clear
callback or a consumed/mismatched reservation; none is established. A longer
deadline or unconditional nativeCleared would conceal this distinction and grant
unproved recovery authority, so neither is selected.

Next test-only plan: on the exact owned Stop wait failure, before Activity teardown,
capture bounded main-thread labels for the original registry state/availability,
member and Controller renderer counts, fixed/retired/proxyCleared flags, retained
runtime state/inFlight, reservation current/cohort finished and destruction-failure
flag. Retain the original assertion if observation fails; do not invoke retries,
clears, release methods or worker actions. Compile this diagnostic and preserve
its scope. Then use the actual barrier state to select a component reproduction
and correction; any runtime discriminator keeps the existing full retirement
gates and requires its own shared-window admission. No production fix is justified
by the current generic nativeCleared=false observation alone.

The fixed-label Stop observation is now implemented and compiles14 classes in
ignored `.scratch/p053-debugger-native-barrier-compile-1/checkpoint.json`; it performs
only local main-thread reads on failure, preserves the primary assertion and has
not executed on Android. Only this Android test differs from the trial11/restoration8
packet. zCat subsequently requested and received the next explicit exclusive
window for its user-authorized crash diagnosis/performance checks; pURL remains
source-only until their next explicit release.

### Native-coordinator ordering component discriminator

Before another device allocation, exercise the remaining normal barrier orderings
with the existing injected coordinator/runtime harness. The production Controller
can observe private-worker death before or after its first runtime stop probe; the
WebView owner can release before or after that probe, and the provider clear
callback can precede runtime completion. Existing tests cover some, but not all,
of these orders. A race in those state transitions would be a competing cause to
a missing actual provider callback or renderer release; no cause is selected yet.

Add a finite six-order test with the original coordinator/runtime, one exact
converted private cohort, one ready renderer, queued stop worker and independently
completed proxy callback. In each order require that an incomplete renderer,
private-worker or proxy barrier cannot return the reservation proof or admit a
different route; after all three complete require the exact one-use proof, one
apply/clear only, no parent broker construction and no route replay. A late true
worker observation checks only the retained object through the existing method;
it never creates a worker/router or bypasses a failed clear. Run the native route
coordinator/runtime/legacy coordinator JVM suites in a bounded128MiB host process
against frozen dependencies, with current main/test sources compiled explicitly.
This is component ordering evidence, not actual Android proxy/renderer/Stop proof.
If it passes, retain the device barrier diagnostic rather than invent a fix; if
it fails, preserve the exact failing order before correcting production code.

All55 native coordinator/runtime/legacy methods now pass, including the finite six
orders, in ignored `.scratch/p053-native-barrier-orders-host-2/checkpoint.json`.
The first sandbox run's existing real-loopback case timed out before broker LIVE;
a separate bind check confirmed EPERM. The ordinary host run passes with unchanged
sources and128MiB heap. No production correction is inferred from this component
pass; actual Stop still needs the prepared before-teardown native flags.

### Native-form debugger composition — selected plan before implementation

The remaining native-form gate differs from intercepted HTTP: scripts-off POST
without captured bytes follows explicit viewer consent, two pre-send checkpoints
and then Chromium's ORIGINAL request through the matching native route. It must
not reconstruct an adapter POST or invent a response-inspection checkpoint.
Logical admission/epoch/cleanup still belongs to the original intercepted handle;
native delivery belongs to the existing browser/broker. Existing original-I2P TLS
tests provide consent and real visible-form touch helpers but do not test this
debugger composition.

Prepare one separately selected `forms` method after the shared owned debugger
body/control prefix. Use fresh nonce-gated good-endpoint form/echo paths in the
existing host fixture, preserving all prior paths and host bounds. Require exact
URL-encoded POST bytes with separate fixed default/declined/drop/step attempt tags
before the fixture emits a success/body-hash receipt. The final receipt must be
the step digest; an earlier attempt cannot substitute for it. This also keeps
the final echo address distinct from the earlier dropped submission. A
wrong nonce, endpoint, method or body cannot produce that receipt. No script,
external origin, new service or transport substitute is introduced.

Reuse only the existing actual consent-dialog and targeted visible touch helpers.
With debugging off, default and declined consent each visibly refuse native POST.
Then explicitly consent, enable and DROP one native POST unsent, requiring exact
work disposal/zero logical charge and zero adapter POSTs. A fresh explicit form
navigation/admission must then STEP through both pre-send checkpoints under its
same immutable epoch; require session/native timing notice, original native echo
delivery, no response-side pause or adapter POST and no replay. The independent
host must record exactly one accepted body of the exact digest/length. Keep full
original Stop/identity/naming barriers, including the new Stop failure diagnostic.
Do not use this new case to substitute for the default Stop or adverse cases.

Install passive POST counters before any original Call while preserving listener
factory/pool/protocols. Extend only the closed exact selector/result map; require
the form-body host receipt in addition to that exact successful Android XML.
Validation: host fixture exact-body/wrong-body/nonce/endpoint/method cases, missing/
duplicate/foreign/incorrect-digest receipt rejection, exact fake-runner selection,
current Android compilation and a later owned runtime attempt under the normal
shared-window/frozen-source/retirement/restoration gates. Host and compilation
results alone do not establish native form/Stop runtime acceptance.

The native-form case is prepared and standalone Android compilation passes18
classes against current frozen inputs. Eight actual fixture JVM methods pass,
including distinct earlier-attempt receipts, wrong body/nonce/endpoint/method
refusal; eight fake-runner singleton/admission cases plus five profile and ten
result/receipt methods pass. Exact drop-attempt digest substitution is rejected.
Raw packets: ignored `.scratch/p053-debugger-forms-compile-1/checkpoint.json` and
`.scratch/p053-debugger-forms-host-1/checkpoint.json`. No native-form Android/I2P
result is claimed. Three existing TLS UI helper bodies are unchanged and now
package-visible for reuse. Production sources, transport, policies and SPEC did
not change in this preparation.

zCat explicitly released its completed comparison/soak window after original
retirement and empty ADB/scopes. Next eligible single device discriminator is the
default Stop method with the already-compiled native-barrier flags, not the new
forms case. Independently recheck host identity, empty ADB/heavy scopes, genuine
Intel hardware renderer and the existing8192MiB/10GiB guards before launch. Freeze
all inputs through runtime and ordinary restoration. Preserve either the original
native barrier state or a complete exact pass, retain trial11's failure regardless
of the new outcome, and require actual ordinary diagnostic exclusion plus exact
original retirement before release. No unchanged retry or production fix is
selected; the changed pre-teardown barrier evidence is the purpose of this attempt.

### Actual trial12: retained renderer/member precedes proxy clear

The exact API30 Stop method failed136.923s after repeating the actual TLS/body/
countdown/control/new-epoch/original-disposal prefix. At the original Stop wait
failure, before Activity teardown, it recorded: availability RETIRING, reservation
current, Controller renderers1, registry members1, nativeCleanupFailed false,
rendererDestructionFailed false, registry state RETIRED/fixedMode/fixedRetired true,
proxyCleared false, retained native runtime EMPTY/inFlight false, cohort unfinished.
Binder/kernel/writer retirement separately passed; owner nativeCleared remained
false and no failed barrier was recorded. This narrows the blocker to unreleased
renderer/member ownership before proxy clear, not a missing clear callback or
unretired native runtime. It does not identify the exact client exception.

All1550 inputs stayed fixed. Diagnostic assembly/lint and1218 JVM/104 reports
passed, as did actual APK admission. Raw artifacts/observations/source/APKs and
exact original identities are preserved in ignored
`.scratch/p053-owned-debugger-api30-12/`. Original peer/emulator retirement was
verified in the original boot/namespace. Ordinary restoration9 passed clean
assembly/lint/1218 JVM, actual CA/assets/main diagnostic exclusion and exact process/
scope retirement; ADB and heavy scopes were empty. zCat received the next explicit
exclusive reservation for its newly user-authorized recovery/network checks.
There is no Stop, native-form, other original-worker method or full P053 pass.

The source boundary now needing a reproduction is Controller renderer release:
`releaseRendererAfterDestroy` marks the route retired before `cancelAll/evictAll`
on the main thread, then removes the registry member/session/map entry. Published
pool eviction synchronously closes original idle sockets and can rethrow runtime
exceptions. The caller's refused callback can swallow a RuntimeException, and
later progress skips routes already marked retired. An exception before registry
release can therefore strand precisely these ownership records without setting
nativeCleanupFailed. The observed counts support investigating this path; they
do not establish NetworkOnMainThreadException or another specific exception. The
55-method native-coordinator batch directly models renderer release and does not
include this Controller/client-cleanup boundary.

Next correction analysis must separate admission revocation, actual WebView
destruction, client cleanup and final registry/session release. Investigate the
published Android TLS idle-pool close and reproduce throwing cleanup at the
ownership boundary before selecting a production correction. The likely required
implementation is bounded off-main client disposal with an exact original main-
thread completion receipt before member release; rejected/failed/stuck cleanup
must retain ownership and show failed/blocked retirement, never claim native clear.
Compare reuse with a coalesced single drain before adding an executor/queue; do not
occupy the worker-command or kernel/writer-observation lane with blocking socket
cleanup. Preserve actual-destroy ordering, recreation/other visible owners, no
new request/replay, logical charges and all independent worker/proxy barriers.
Choose meaningful throw/block/stale/duplicate/backpressure and actual TLS/Stop
checks with the concrete implementation plan before coding. No main-thread policy
relaxation, timeout extension, unconditional release or production change is made
by this diagnostic result.

### Renderer/client disposal correction — causal plan before implementation

Actual trial12 is the failing composed regression: a retired native runtime with
one unreleased Controller renderer/registry member. Source also exposes a direct
failure path: route revocation and client disposal share one `retired` flag, set
before synchronous main-thread dispatcher cancellation/idle-pool eviction. A runtime
exception before registry removal can be swallowed by the refused callback; future
progress then skips that route. Published5.5 pool eviction synchronously closes
the original idle socket and rethrows most runtime exceptions. The exact original
Android exception is still unobserved; NetworkOnMainThreadException is a hypothesis,
not a result. The correction must handle blocked/throwing disposal regardless.

Options considered: catching and finally releasing would grant unproved cleanup;
omitting pool cleanup would abandon original client ownership; relaxing main-thread
network policy would retain UI blocking; using the command or observation worker
could stall independent Stop or kernel/writer proof. Choose a separate single
bounded disposal worker, with no per-request work queue. The controller scans its
already-owned renderer records for a disposal-ready task and permits one worker
job/main completion at a time. Failed/rejected jobs are terminal retained records,
not automatic retries. This is implementation of existing disposal/retirement
requirements, with no network architecture, new service or SPEC change.

Separate immediate admission revocation from successful WebView destruction,
captured-original-client disposal, and final member/session removal. Only the
successful actual-destroy boundary creates that renderer's task. Snapshot its
original client then; cancellation and pool eviction both run off main, attempting
both operations even if one fails. The worker result is observation of its own
execution, not native retirement authority. The original main owner must validate
the exact task/renderer/preparation/map before releasing that member once. Keep
the existing private-worker, writer, proxy-clear and logical request-disposal
barriers independent. A stale/duplicate completion, worker rejection, failed main
delivery or thrown cleanup cannot release a member or admit a replacement route.
Keep failed records and report native-clear failure/blocked recovery rather than
silently skipping them. Do not create extra cleanup threads when one is stuck.

Recreation and compatible other owners retain their exact sessions/leases until
their own disposal; the scheduler coalesces existing records instead of retaining
an additional unbounded list of requests. No work starts a network/engine, restores
consent, retries a request or extends any clock. Direct/Tor cleanup remains on its
existing owners. Catching client failures never counts as successful disposal.

Ordered changes/checks: implement a small pure disposal-task/serial-drain component,
meaningful injected main/worker tests for throw/block/rejection/stale/duplicate/main-
delivery/reentrant ordering, then bind it at the Controller's successful destroy
boundary. Exercise actual published-client owned sockets with a forbidden-thread
close guard to reproduce the synchronous-eviction failure path and prove actual
peer closure plus retained ownership until the new main completion. This host
guard is not proof of the original Android exception. Compile current Android
sources, run JVM/build/lint and the exact real I2P Stop regression on the owned
API30 cell when the shared window is explicitly released. Keep raw failures and
actual source/APK/retirement scope; later adverse/forms/archive-child/recreation/
compatibility and full review gates remain required. A new contradictory result
must revise the diagnosis, not weaken the original Stop test.

Implemented `I2pClientDisposals` plus Controller binding: one job/main completion,
existing-renderer candidate scan, captured original client after actual destroy,
separate destroyed/revoked/task states, both cancellation and eviction attempted
off main, exact once-only successful main release and failed/ambiguous retention.
The completion covers those app-invoked operations; it does not supply an additional
complete library/heap or physical/native-worker retirement guarantee. Failure
records retain only a bounded exception class, never its message/traffic. The
original command, observation and request/body-disposal lanes remain separate.

Twelve pure lifecycle methods pass with owned threads: worker/main receipt order,
throwing cancellation/eviction, blocked disposal, duplicate/stale delivery, rejected
worker/main delivery, owner callback failure, late rejected job, main-thread
admission and empty-source behavior. A copied-source negative that promotes failed
jobs to successful releases is rejected by the required throw/rejection/main-
delivery tests. Current Controller/helper and Android test sources compile; this
is not APK/runtime proof. Raw packets: ignored
`.scratch/p053-client-disposal-host-2/checkpoint.json`,
`.scratch/p053-client-disposal-negative-1/checkpoint.json`,
`.scratch/p053-client-disposal-android-1/checkpoint.json`.

Two actual published-JVM/owned-socket methods also pass. The synthetic forbidden-
thread close makes synchronous pool eviction throw after removing its bookkeeping
while the original socket remains open; explicitly closing that exact socket on
the worker produces peer EOF. The production disposal component then closes the
original peer off main and retains membership until the exact main receipt, once,
without another request. This demonstrates the exposed failure path/ordering but
does not attribute the original Android exception or prove TLS/I2P/Stop. Packet:
`.scratch/p053-client-disposal-sockets-host-1/checkpoint.json`. The initial test
compile error (compound var declarations) is preserved in host1 and corrected;
neither that error nor the synthetic guard is product-runtime evidence.

zCat explicitly released its accepted API26 recovery cell. Next one corrected
original API30 Stop attempt (trial13), after independent empty ADB/scopes/original
host/resource/Intel checks, uses the original full method with the production
disposal correction. Keep all existing caps, deadlines, source/APK freeze, bootstrap,
timing, disposal, explicit Stop, identity/naming and ordinary-restoration gates.
The artifact verifier additionally requires the production helper/Task/Owner in
the main APK only and excludes both new JVM/probe test classes. Capture task states
on any original failure; neither a partial prefix nor helper completion alone
passes Stop. Return the next verified window to zCat afterward. There is no new
architecture/contract approval or production VPN change.

### Actual corrected API30 Stop trial13 PASS — 2026-10-20

The original exact Stop method passed80.770s on API30/ranchu/x86_64/4KiB/Google
WebView83.0.4103.106 with the production off-main client-disposal correction.
It verified original router/viewer readiness, unsent DROP, both pre-send STEP
checkpoints, held response/decreasing worker clocks, explicit release/RUN/exact
body, new epoch, exact old-work disposal, full explicit Stop/Binder/kernel/writer/
native/proxy barriers, zero debugger charges, original identity and guarded naming
restoration. All1553 inputs stayed fixed; terminal APK hashes match prelaunch.
Diagnostic assembly/lint and1230 JVM/105 reports passed; actual APK inspection
confirms the production helper only in main and both new host/JVM tests excluded.
Raw capsule: ignored `.scratch/p053-owned-debugger-api30-13/`, including source,
APKs, original results/receipts, cell/resource facts and exact process proof.
Original peer/emulator and their scope retired in the original host boot/namespace;
ADB is empty. This is one exact API30 method, not all original-worker/adverse/API36/
compatibility/full-P053 acceptance, and it does not establish the old exception type.

Ordinary restoration10 refused before Gradle at its unchanged6144MiB guard (later
checks5704/5651/5221MiB); no new job or ordinary exclusion pass exists. The passing
diagnostic APKs were hash-verified in the capsule before removing their two normal
output paths. The remaining generated app/build tree was then moved intact into
the capsule as `retired-diagnostic-build`; no evidence/data was deleted and no
diagnostic build tree remains in ordinary paths. A later guarded clean current-
source ordinary rebuild and actual DEX/manifest/CA/assets checks remain required.

With all original jobs/guard attempts terminal, end the original source freeze at
its recorded unchanged boundary (`source-freeze-end.json`). This permits independent
source work while RAM admission remains unavailable; immutable executed sources/
APKs/results keep their exact scope. Future verification records current source
hashes and deltas rather than pretending later test edits ran in trial13. The next
shared heavy reservation was explicitly returned to zCat for its requested cells;
pURL remains source/128MiB-host-only until a fresh release. The human headroom
question is pending; do not duplicate it or lower a guard.

### Logical-capacity interceptor composition — selected plan before coding

The remaining generation-wide16-handle gate needs actual production interception,
not direct counter manipulation. A single WebView provider need not schedule16
simultaneous callbacks, so use a bounded test driver to invoke its ORIGINAL
public WebViewClient/WebResourceRequest bridge on16 owned background threads,
under the real original I2P renderer/route after the existing successful body prefix.
Requests are controlled GET subresources at distinct owned URLs; no readiness,
lease, admission, timer, counter or debugger operation is mocked or replaced.
This establishes controlled interceptor concurrency, not native page scheduling
of16 resources or physical connection exhaustion.

Enable once, require16 distinct immutable same-epoch first pauses/logical charges
and no Call creation/outbound adapter invocation. A separately owned seventeenth
callback must return explicit502 promptly, show the localized capacity reason,
and leave16 pauses/charges without queueing or fallback. DROP the exact oldest
paused work, require its actual producer exit/disposal and15 charges, then admit
one fresh replacement to restore16 under the same enabled epoch. Stop with all16
still paused; require all original/new work disposal, callback/driver retirement,
zero charge, full original worker/native barriers and identity/naming preservation.
No STEP/RUN sends these controlled requests. The main body remains exactly one send.

Use fixed16+1 test executors (only one bounded replacement queue), finite waits,
bounded refusal reads and finally interrupt/join cleanup. Preserve actual full
Stop as the success gate; fixture cleanup cannot substitute for it. Count attempted
capacity Calls with a passive interceptor installed before the first Call. An
independent host receipt check additionally requires the existing positive owned
headers/body/release and rejects unexpected-path writes; absence alone is not
no-send proof. Extend only the closed exact `capacity` selector/result map.
Validate exact fake selection, successful-prefix/missing/extra/foreign receipt
rejection and current standalone Android compilation; actual original-worker
capacity execution still needs its own resource-admitted window. Keep default Stop
and the other cases distinct; all physical limits and full remaining gates stay open.

The exact capacity case and strict selector/receipt admission are now prepared.
Current standalone Android compilation passes21 classes; nine fake-runner cases,
five profile and twelve result/receipt methods pass (26 controls). Packets:
ignored `.scratch/p053-debugger-capacity-compile-2/checkpoint.json` and
`.scratch/p053-debugger-capacity-host-1/checkpoint.json`. Refusal bodies use the
existing API30-safe bounded reader; disposal-field reads acquire the original
scope monitor. The callback driver has finite16+1 worker pools and one bounded
replacement queue, and closes/joins all its threads. It also requires the capacity
reason to be visibly reachable and the original main page to remain loaded.
None of this is an Android capacity/Stop execution result.

Current source audit confirms all production main/native/vendor/build inputs are
unchanged from Stop13; only the declared test/orchestration/documentation delta is
new. The immutable runtime packet keeps its exact scope. A new ignored ordinary11
recipe is prepared (not launched) to snapshot current sources, reject undeclared
deltas from that packet, enforce the same6144MiB/10GiB/cgroup guards, freeze those
new build inputs and perform clean ordinary assembly/JVM/lint plus actual APK
exclusion. It does not reuse a stale whole-tree source assertion or treat changed
tests as executed. Actual headroom and the next explicit shared-window handoff
remain prerequisites; restoration10's refusal remains preserved.

### Current-source ordinary restoration11 PASS — 2026-10-20

After actual RAM admission recovered, the explicitly granted build-only window
completed a clean current-source debug/test APK assembly, all1230 JVM tests in105
reports (zero failures/errors/skips), lint and actual ordinary APK diagnostic
exclusion. All1553 snapshotted inputs remained unchanged during this build. The
eleven declared documentation/test/orchestration deltas from Stop13 are recorded;
production main/native/vendor/build inputs remain byte-identical. This compiles
the capacity case but does not execute it or extend the original Stop13 scope.

Ignored capsule `.scratch/p053-owned-debugger-ordinary-11/` retains source hashes/
bundle, build/lint/XML, both ordinary APKs, exclusion results and the original
process/scope retirement proof. The captured original PID/start identity is absent
in the same host boot/namespace; the scope is inactive/dead with empty ControlGroup
and ADB is empty. No emulator was started. Restoration10's guard refusal remains
unchanged historical evidence. The next heavy-work reservation was explicitly
returned to zCat; pURL awaits another explicit handoff before emulator work.

### Provider-cell selector correction — 2026-10-20

Current-source preparation found the existing actual provider-admission method
still permits only explicit26/36, despite the approved minimum30 and the runner's
current30-or-later compatibility contract. An actual API30 invocation would fail
this stale test prerequisite before observing the production controller/backend,
provider, renderer/lease, request count or refusal behavior. Correct only that
method's closed SDK choices to30/36 and its explanation; retain exact selected
versus actual SDK equality and every positive/refusal assertion. No product or
SPEC change is involved. Compile the updated test against current Android/main/
test dependencies; fresh real30/36 provider admission remains required. Earlier
runtime packets and ordinary11 retain their exact pre-edit source scope.

### Onion Open, stale choice and ready-engine reuse — test plan, 2026-10-20

The earlier four-locale native-backend Cancel check covers an unstarted engine;
it does not prove positive Open, recreation/stale buttons or preserving an already
authorized ready engine. Extend the existing ordinary `TorStartupTest`, whose
controlled backend and HTTP interceptor already distinguish controller admission
from native Tor/circuit evidence. Permit that fixture to answer one explicit
locally valid onion host instead of its ordinary fixture host; keep all other
hosts refused and preserve its default for existing tests. This adds no product
transport, resolver, native service or readiness substitution to production.

Add focused actual-viewer checks: fresh Open with the global preference off;
fresh Open with it on after recreation and a late old-dialog click; ready-engine
reuse with global Tor on; and Cancel with a ready engine/global preference off.
Require exact destination/disclosure and visible current Open/Cancel, no pre-Open
bind/probe/request, no stale-dialog authorization, one controlled destination GET
after current Open, zero Direct/POST requests, unchanged global preference and no
new binding/generation on reuse/Cancel. Keep actual viewer destruction and normal
fixture cleanup. Compile against current Android/main/test dependencies now;
execute the expanded class in a resource-admitted window. These checks supplement
the existing actual native negative case and pending native Tor integration; they
cannot establish native startup, circuit rotation or an onion-site connection.

### Capacity trial14: baseline failure before saturation — 2026-10-20

The exact capacity method failed95.209s on the owned API30/ranchu/x86_64/64-bit/
4KiB/WebView83.0.4103.106 cell. Its original TLS/body/control/decreasing-countdown
prefix reached the loaded page, but `head()==null && occupied()==0` never became
true within the existing10s baseline wait. No controlled capacity callback was
submitted; sixteen/seventeenth refusal, DROP/refill and explicit Stop are unproved.
The existing original-body label already says terminal/producerFinished/
debuggerRetired true, pendingDisposals/pendingBindings0 and disposalFailed false.
It therefore does not support assigning the failure to retained original body
cleanup. The counter, queue and other owned work were not captured at that point.
The host also recorded `other_path`; that receipt does not identify its target.
Do not assume a favicon, a leak, a leaked logical claim or a new retirement defect.

All1553 frozen inputs stayed fixed; diagnostic assembly/lint and1230 JVM/105
reports passed. Exact prelaunch/terminal APKs match. Capsule
`.scratch/p053-owned-debugger-api30-14/` preserves the failed XML/logcat/receipts,
source/APKs/cell facts and exact original emulator/peer retirement. Failure cleanup
reported completed Binder/kernel/writer/native retirement; it is not the unexecuted
explicit-Stop success gate. Ordinary restoration12 then passed clean assembly,
1230 JVM, lint and actual diagnostic exclusion; its original PID/scope retired in
the captured host boot/namespace, ADB empty. Freeze ended unchanged, and the next
shared heavy window was explicitly returned to zCat. No unchanged retry is queued.

Next discriminator: keep the baseline and full capacity/cleanup gates, and capture
bounded passive observations while the current Activity/owners still exist, before
framework teardown. Distinguish queue/pause state, occupied claims, exact original
claim flags and existing active-handle disposal fields; use the existing admitted
request test observer for a bounded classification of this owned fixture's requests.
Read under original locks with no cross-lock inversion; do not cancel, finish,
refund or fabricate work to establish a baseline. An unexplained nonzero state
must fail with those observations. Trace the identified original owner before
choosing a product or fixture correction. Neither increasing the wait, assuming
EOF means disposal, nor weakening the sixteen-handle policy resolves this result.

The bounded observer is now implemented only in the excluded Android test. On
baseline assertion failure it snapshots before ActivityScenario teardown, retains
the original assertion as cause and preserves any observation failure as a
suppressed exception. It reads debugger state before acquiring scope/claim locks;
then reads the exact body scope and at most20 existing active handles under their
original monitor, including actual attached/released claim flags. The existing
admitted-request seam supplies fixed counters (1024-observation ceiling/overflow
flag) for exact main/favicon/capacity/other/POST categories; it stores no raw URLs
or bodies. No request, cleanup, deadline, driver or fixture action changed.
Standalone compilation passes7 classes in
`.scratch/p053-capacity-baseline-compile-1/checkpoint.json`; actual compiled outer/
claim fields were checked. The source audit confirms production main/native/
vendor/build inputs byte-identical to failed trial14. This is preparation, not a
new Android pass or an established cause. Shared heavy work remains with zCat.

Refine the same discriminator to record one entry and one successful-baseline
snapshot too. Observing only timeout could produce an intermittent pass without
explaining whether another original owner was present or naturally finished.
These snapshots use the same fixed fields/counters/locks, do not change the
baseline or wait, and carry no release authority. A later pass is capacity-case
evidence, not by itself an explanation of the earlier baseline failure.
The refined version compiles7 classes in
`.scratch/p053-capacity-baseline-compile-2/checkpoint.json`; source audit2 again
confirms no production input delta from14. It has not executed on Android.

### Capacity setup through explicit Load — revised test plan, 2026-10-20

The zero-charge displayed-page baseline is not a product guarantee: WebView may
retain other completed-response owners until navigation, and charges must remain
until actual disposal. Trial14's missing owner observations still prevent naming
its cause. An observer-only rerun distinguishes owners, but can stop before
testing capacity again. Instead reuse the unchanged explicit-Load/new-epoch
prefix already passed in Stop13: actual app navigation retires prior page work,
and the fresh main request pauses before any Call. Require exact original body
disposal and exactly one occupied fresh-main charge before adding any driver work.
An orphan charge or incomplete old cleanup still fails this gate. Do not invoke
finish/cancel/refund directly from the test or assume navigation itself is proof.

Fill the other fifteen slots through the original bounded interceptor driver;
all sixteen main/subresource pauses must share the new immutable epoch, have no
Call and remain charged. Refuse the seventeenth without displacement. Oldest DROP
now targets the real main request: require its actual producer/disposal completion,
visible expected main-page failure, fifteen surviving paused subresources and no
driver completion. A new subresource restores sixteen; all driver work stays
unsent. Full Stop must retire the original generation and dispose every remaining
callback/claim; the earlier page still accounts for exactly one counted main send.
Record bounded before-Load/entry/ready/failure observations, preserving trial14
without calling its cause established. This is mixed real-main/controlled-resource
interception, not native scheduling of sixteen resources or physical saturation.

The host's generic `other_path` cannot distinguish a browser favicon from an
escaped capacity request. Keep its existing404 response bytes, but classify exact
GET `/favicon.ico` separately and nonce-bound good-endpoint capacity paths
separately. Unknown paths still refuse receipt admission; any capacity-path receipt
must refuse even if Android counters claim zero. This adds no destination,
forwarding, engine or successful response. Test the actual fixture's unchanged404,
closed nonce/endpoint classification and rejection of a nonzero capacity receipt.
Compile current Android tests and run bounded fixture/profile/result/selection
host checks before another resource-admitted exact trial. No product code or
capacity/cleanup/Stop limit changes are selected.

Preparation now passes all10 actual fixture JVM methods, including exact404 byte
equality and closed capacity/favicon classification. Current Android compilation
passes7 classes with an exact explicit-main label assertion. Nine fake-runner,
five profile and twelve receipt methods pass in the original host namespace;
the default sandbox's seven fake-runner failures and numeric socket-creation
EPERM are preserved separately, without relaxing a runner guard. Packets:
`.scratch/p053-capacity-navigation-host-1/` (fixture pass/partial controls failure),
`.scratch/p053-capacity-navigation-controls-2/` (26 controls pass), and
`.scratch/p053-capacity-navigation-compile-2/` (compile only). Production code
remains unchanged; neither these checks nor any future capacity pass assigns
trial14's unobserved other-path owner. zCat explicitly released the next bounded
trial15/restoration window after its original host build retirement; independent
resource/namespace/ADB/global-scope preflight still precedes launch.

### Actual capacity trial15:16/17 passed, oldest-main DROP conjunction failed

The exact method failed76.022s on30/ranchu/x64/64-bit/4KiB/WebView83.0.4103.106.
It reached explicit Load/old disposal and sixteen same-epoch first pauses without
Calls; seventeenth502/visible capacity reason and unchanged sixteen waits/charges
passed. After actual oldest-main DROP, the combined gate for disposed main,
fifteen charges/waits, zero driver completions and failed-page presentation did
not complete. That conjunction did not record its individual false term. Refill
and explicit Stop are unexecuted acceptance gates. Do not assign this to logical
refund, provider cancellation or page presentation without distinguishing evidence.

Before explicit Load the original body claim was already released, occupied1,
pending0, with one other active eligible Call/unfinished producer and one observed
favicon admission. Load then proved actual old cleanup and only the new unsent
main charge/pause. The count observation does not bind that active Call to the
favicon; trial14's exact unobserved owner stays unattributed. No forced refund or
extra main send was introduced. All1553 inputs/APKs stayed fixed; assembly/lint
and1232 JVM/105 reports passed. Exact source/APKs/XML/observations/cell and original
retirement are preserved in `.scratch/p053-owned-debugger-api30-15/`. All original
jobs/scope retired, ADB empty. Source freeze ended unchanged after preservation.

Next discriminator adds only bounded before-DROP/success/failure snapshots while
the Activity/owners exist: independent dropped-handle/claim state, occupied count,
pending queue, completed driver count, fixed UI page category and current renderer/
displayed page-model outcomes. Keep every existing gate and deadline. A snapshot
failure stays suppressed on the original assertion; teardown cannot erase the
last observation. Source trace confirms onPageStarted itself does not invalidate
these handles; neither automatic cancellation nor a display defect is yet proved.
This is a distinct reached stage, not an unchanged repeat or three-review-round
reset. Choose any product/fixture correction only after the failed term is known.
The selected DROP observation compiles7 classes in
`.scratch/p053-capacity-drop-compile-1/checkpoint.json`. It changes no product input
or gate. Critical counter/disposal/page terms come before the bounded owner list
to survive Logcat's line limit; the failure XML retains the whole bounded snapshot.

The human explicitly reserved shared heavy resources for pURL's full goal in the
zCat chat (verified actual message01a15679-e292-77d0-919c-7aa8285b4620). There is no
interim return window. Contiguous diagnostic trials may retain their labeled
outputs; clean ordinary rebuilding and actual diagnostic exclusion remain required
before ordinary runtime/release/integration. No normal-artifact pass is claimed
for the current diagnostic outputs. The earlier prepared restoration13 is not run.

### Capacity reassessment from actual trial16 — concurrent favicon admission

Trial16 failed46.655s but its new snapshot isolates the false expectation:
main producerFinished/debuggerRetired/claimReleased are true, pending disposal/
bindings0, no disposal failure, and the UI/displayed/renderer models all FAILED.
All15 controlled callbacks remain waiting. Occupied/pending are16 because observed
favicon admissions increased1→2 after the dropped main became an error document;
main-frame admissions remain3, controlled admissions remain16, other/POST0. There
are16 actual attached unreleased first-pause owners, with no Calls. This supports
correct disposal plus a legitimate new eligible browser admission, not a logical
refund or page-failure defect. Trial14 remains limited to its own missing snapshot.
The exact16/17 refusal prefix passed again. Raw immutable packet:
`.scratch/p053-owned-debugger-api30-16/`;1232 JVM/assembly/lint pass, all1553 inputs
fixed, original host peer/emulator/scope retired, current outputs still diagnostic.

The initial test assumed no old eligible work after page display; the revision
then assumed a main DROP cannot be followed by a new eligible resource. Neither
is a B-12 guarantee. Suppressing favicon admission would bypass the real pipeline;
switching to an inert all-subresource page would avoid the observed composition.
Instead keep the real main and its DROP, and account explicitly for the bounded
native request while retaining strict global16 and original cleanup barriers.

Revised closed sequence: after main DROP require its exact completed cleanup,
failed page and all15 original driver waits, allowing15–16 occupied/live waits.
Then DROP the next oldest original controlled resource; require its actual
producer/claim disposal and exactly one completed original driver, leaving14–15
waits. Submit at most two distinct replacement callbacks. Require the first's
actual paused checkpoint before submitting the second, avoiding driver scheduling
as an admission-order assumption. The first must pause;
the second either pauses or returns explicit502 if the browser favicon took the
other slot. At the final16-paused boundary, exact identity/label checks must show
the14 original survivors plus replacement17 and exactly one of replacement18 or
the exact owned favicon. Reject unknown extra work, mixed epochs, any Call,
counter/queue mismatch, or a completed first replacement. Track all18 distinct
admitted handles through full Stop; no claim is refunded by observation or time.
All initial16/17 refusal, both oldest DROPs, actual cleanup, bounded no-queue
refills, no-send, route/identity/naming and native retirement checks remain.

Extend only the fixture's existing forbidden-capacity-path classification to
bounded index18 (same404 bytes) and move its boundary negative to19. The host still
rejects any capacity receipt; this grants no route/forwarding/success response.
Compile the Android change and rerun the actual ten fixture methods; retain
unchanged selector/profile/receipt evidence by exact source identity. This is the
evidence-based correction to the fixture's concurrent-state model, not a relaxed
production bound, an unchanged retry or a new architecture choice.
The correction compiles7 classes and passes10 actual fixture JVM methods in
`.scratch/p053-capacity-favicon-compile-2/` and
`.scratch/p053-capacity-favicon-host-1/`. The26 selector/profile/receipt checks are
retained from controls2 by exact executable source identity. No Android result is
claimed before the next exact run.

### Capacity trial17: original stream timeout before the capacity case

Trial17 failed89.005s at the original response prerequisite, before any controlled
capacity callback. The live pre-teardown observation records one Call, one connect
attempt, no TLS start, no acquired connection/request/response, and a
`SocketTimeoutException` after30219ms. The owned host recorded its positive local
incoming lease readiness but no accepted I2P stream. Its `listener_refused` receipt
occurred during host shutdown after the Android failure; it does not establish an
earlier listener failure. No logical-capacity, refill or Stop acceptance follows.

The exact public-stream failure cause is not attributed. Local signed bootstrap
and incoming leases are prerequisites, not remote reachability proof. Earlier
successful deliveries do not establish this attempt's delivery. Do not lengthen
transport clocks, add retries, change production ownership or label the corrected
capacity test passed. Preserve this result and proceed with the separately selected
paused-network-loss case, which independently requires successful original delivery
before its actual event. A new capacity execution remains required after the
connectivity prerequisite is positively observed; no unchanged capacity retry is
selected here.

Ignored `.scratch/p053-owned-debugger-api30-17/` preserves original sources/APKs,
XML, pre-teardown observation, host receipts/logs, cell and retirement proof.
All1553 inputs stayed fixed; assembly/lint and1232 JVM methods/105 reports passed.
The original peer/emulator and scope retired in the original host boot/namespace,
ADB is empty, and source freeze ended after preservation. Current outputs remain
diagnostic; ordinary rebuilding/exclusion is still required before normal runtime.

### Network-loss trial18: response wait expired without an observed main Call

The exact method failed174.517s before its network event. Unlike trial17, the
pre-teardown main-Call observer reports calls0 and no page-failure observation;
the response checkpoint's120s wait expired. This is not evidence of another
connection timeout or a network-loss result. The fixed two-STEP prefix accepts
any unsent queue head and does not bind both actions to the intended main work.
Trial16's actual concurrent favicon makes that a relevant uncertainty, but18 did
not capture its live queue and therefore does not prove which request consumed
either STEP. Do not attribute the failure to public delivery, the main adapter,
or a favicon without further exact request/queue evidence. The post-teardown
OWNER_LOST/COMPLETE receipt is not explicit Stop or network-event acceptance.

Ignored `.scratch/p053-owned-debugger-api30-18/` retains the exact failed XML,
sources/APKs, bounded observation and original host/cell evidence. All1553 inputs
stayed fixed;1232 JVM methods/105 reports, assembly and lint passed. Original jobs
and scope retired with ADB empty; the source freeze ended after preservation.
No transport or debugger production behavior changed. Continue independent local
provider/adjacent checks while reassessing the prefix's request-identity assumption.

### Exact provider-check runner admission — analysis before coding

The current API30/36 provider-admission test is annotated through its containing
`ViewerRouteOwnershipDeviceTest` with `IsolatedTorProbe`. The ordinary focused
runner retains its default exclusion except for one exact onion-Cancel method;
the regular compatibility Suite does not include the provider method. Therefore
the prepared focused provider invocation would select no test rather than measure
the production AndroidX/backend/provider/lease path. This is a runner selection
defect, not a missing provider capability or production routing defect.

Extend only that existing closed exact-method exception to include
`actualProviderCapabilityControlsOnlineAdmission`. Keep whole-class, unrelated and
near-miss selections excluded, the fresh exact-single-method XML admission, all
resource/device/retirement guards, and the test's explicit actual SDK30/36 and
production backend assertions. A generic isolation override or raw runner bypass
would broaden authority unnecessarily. Extend the actual fake-runner regression
with both allowed identities and whole-class/foreign/near-miss negatives; then
perform ordinary clean rebuilding and actual diagnostic exclusion before running
the exact provider check. No product/SPEC change or provider runtime pass follows
from this selection correction.

The correction passes shell syntax and four focused actual fake-runner methods:
the six exact/whole-class/foreign/near-miss selections, ordinary singleton delivery,
nine stale/missing/extra/duplicate/hidden-failure/count XML negatives, and conflicting
profile/invalid identifier refusal. Packet: ignored
`.scratch/p053-provider-runner-controls-1/`. These are host admission controls,
not an Android/provider pass. Clean ordinary restoration13 is prepared against
trial18's preserved source closure; the only new deltas are declared runner/tests
and documentation, with production and Android test inputs unchanged.

### Ordinary restoration13 and first actual provider prerequisite result

Clean ordinary restoration13 passed debug/test assembly,1232 JVM methods/105
reports, lint and actual diagnostic DEX/CA/assets/manifest exclusion. Its1553
inputs stayed fixed and original build process/scope retired; ADB was empty.
The subsequent exact provider30 method executed but failed0.062s at its required
explicit expected-SDK assertion, before any provider branch. The launcher supplied
the environment project property30, but ordinary focused selection only forwarded
the class on the AGP command line; unlike compatibility mode it did not explicitly
forward the expected SDK. Actual independent original-emulator observations were
SDK30/x86_64/ranchu/qemu1/4096, so this is not an observed provider incompatibility.
Raw ignored packets: `.scratch/p053-owned-debugger-ordinary-13/` and
`.scratch/p053-provider-api30-1/`. Original provider wrapper/emulator/scope retired
with ADB empty, exact ordinary APKs and sources preserved. No provider pass follows.

Before another provider execution, make the exact focused provider selection own
its ordinary --full/read-only API30/36 admission. Require an explicit expected SDK
matching the selected owned AVD, reject absent/foreign/mismatched values before
build, and forward it explicitly through the same AGP argument form as compatibility
mode. Keep the actual-SDK assertion, production backend/provider/lease checks,
default isolated exclusion and exact fresh XML gates. Add positive30/36 forwarding
and missing/invalid/mismatched/foreign-profile fake-runner controls. Do not infer
the expected SDK from the installed device, broaden generic argument forwarding,
or remove the test prerequisite. This is the missing argument-transport correction;
it changes no product/SPEC behavior.

The explicit forwarding correction passes shell syntax and all six focused
fake-runner methods, including positive30/36 values, six prerequisite refusals,
the closed exclusion cases and exact singleton/XML negatives. Packet: ignored
`.scratch/p053-provider-runner-controls-2/`. APK-producing sources remain identical
to ordinary restoration13; current runner/test/documentation deltas are recorded
separately. Reuse its hash-matched ordinary APK/exclusion evidence, then let the
original resource-aware runner perform its normal build-before-boot checks for
the corrected exact provider execution. No Android pass is inferred from controls.

### Actual ordinary provider admission passed on30 and36

The corrected exact method passed1.704s on API30/x86_64/4KiB/WebView83.0.4103.106
and4.023s on API36/x86_64/4KiB/WebView133.0.6943.137. Independent observations of
each original live emulator also verified SDK, ABI, ranchu/qemu1 and4096-byte pages.
Each actual production AndroidX backend/provider supported PROXY_OVERRIDE, acquired
the current Direct route lease and delivered exactly one owned GET/title. Both
full runner invocations passed their build/JVM/lint and exact fresh method gates.
The current1553 source inputs stayed fixed; APK-producing inputs and both actual
APK hashes match clean ordinary restoration13. Declared later changes are only
runner/runner-test/documentation inputs, recorded separately from APK provenance.

Ignored packets `.scratch/p053-provider-api30-2/` and
`.scratch/p053-provider-api36-1/` preserve exact sources/APKs/XML, actual provider
and cell facts, source relationships and original process/scope retirement with
ADB empty. The first provider prerequisite failure remains preserved. These passes
establish those scoped ordinary provider/lease/admission/cleanup paths, not native
Tor or I2P readiness, complete P053 compatibility, another ABI/page/provider, or
the unfinished debugger/adjacent/review/integration gates. Current artifacts remain
ordinary; no diagnostic rebuild was needed for the non-APK runner correction.

### Common debugger prefix reassessment — actual request identity before controls

Trial16 proves that a main error can admit a new eligible favicon;18 proves that
the current generic two-STEP sequence can expire without observing the intended
main Call, but did not retain its live queue. Together they invalidate the test's
assumption that any unsent queue head belongs to its intended main page. They do
not prove a production debugger or another public-network failure. The debugger's
actual first-pause ordering is intentional and remains unchanged.

Keep the real initial main DROP and real main response rather than replacing the
page/renderer with an inert fixture. Bind both later pre-send STEP actions to the
same exact main work/admission/epoch and verify the held response belongs to that
work. Between those controls, explicitly DROP at most two distinct unsent exact
owned favicon requests through the real oldest-request control, requiring no Call
and original producer/disposal/claim completion. Refuse any other head, reused
favicon work, changed main identity or excess drain. This is bounded test-driver
input, not production timer-driven release, a generic queue drain or hidden RUN.

Replace intermediate global-empty assumptions after original main/native POST/
expiry disposal with stronger exact-original receipts: terminal producer finished,
zero pending disposals/bindings, no failure, retired debugger and attached released
claim with no retained Call/response. Other eligible browser work may exist then;
the original final full Stop still requires global empty queue/zero charge and all
worker/native barriers. Keep native POST's no-response-checkpoint assertion tied
to that original admission, with any remaining pause restricted to the owned
unsent favicon. Add bounded fixed-category queue/owner observations before controls
and response-wait failure while the original Activity is alive, without logging
URLs/bodies or holding the debugger and scope locks together.

This addresses the demonstrated test-model flaw without assigning18's unobserved
queue. Compile the exact Android test against current ordinary dependencies, check
the source delta and execute a newly instrumented original capacity case. Keep all
transport clocks, production sources, sixteen logical/physical limits, epoch,
consent, no-send/replay and exact final retirement gates. The separate17 stream
timeout remains a genuine failed prerequisite; do not label it a scheduling error.

The exact prefix correction compiles8 Android classes against current ordinary
dependencies. Packet `.scratch/p053-debugger-prefix-identity-compile-2/` includes
the brief correction that keeps the original Call failure observation even if
the optional queue snapshot fails. Three focused owned-debugger fake-runner
methods also pass after the separate provider argument correction (closed refusal,
default/profile-before-peer and capacity selection), in
`.scratch/p053-debugger-prefix-runner-controls-1/`. Production inputs remain
unchanged. The next new capacity19 trial is prepared but has no Android result yet.

### Current ordinary network-display preservation: eight methods passed

Capacity19's initial8192MiB preflight refused at7660MiB before any job/AVD launch.
The existing diagnostic guard was retained. Independent ordinary local validation
then passed all eight non-isolated `ViewerNetworkDisplayDeviceTest` methods on
actual30/x86_64/ranchu/4KiB. This includes all four locales, controlled passive VPN
statuses leaving DNS Not tested, zero automatic endpoint probes, observer Stop/
offline-import ownership, stale-result refusal, Direct refusal/TLS failure and
controlled Tor/page-status preservation. The isolated large-font method was not
selected; controlled observations do not establish a real VPN or DNS containment.

Packet `.scratch/p053-network-display-api30-1/` preserves fresh current-source
ordinary APK/JVM/lint and actual diagnostic exclusion, exact eight-method XML,
source/APK hashes and original live-cell/process/scope facts. All1553 inputs stayed
fixed;1232 JVM methods passed without failures/errors/skips. Original wrapper and
emulator retired, scope inactive/empty, ADB empty. The new debugger prefix compiled
in these ordinary APKs but was not selected. Current ordinary artifacts are restored.
The separately prepared capacity19 still requires actual resource admission and
its complete original I2P sequence; neither the earlier refusal nor these local
passes establishes that result.

### Capacity19 interrupted by confirmed host suspend; later reboot reconciled

The original wrapper is terminal, not a live wait. Its raw exact XML records one
failed method1250.427s with an empty failure element; no capacity/refill/Stop gate
passed. Before the interruption, fixed queue observations show both pre-send STEP
actions on the same main work (first without a Call, second with its registered
Call), followed by a separate unsent/no-Call favicon. The owned host then accepted
an I2P443 stream; no HTTP response/body was established. The later observation
records main connect failure and no page-failure observation, with queue0/charge1.
These are scoped prefix observations, not completion.

The independent host resource sampler has a1161s gap from00:48:54 to01:08:15 UTC.
The retained original-boot system journal positively records suspend starting at
00:48:54 and return at01:08:16 UTC. This is an externally interrupted run, classified
NOT_ADMITTED_HOST_SUSPEND for functional acceptance while retaining its failed XML.
Do not attribute that long gap to Android deadlock, leaked capacity or memory
exhaustion; recorded cgroup max/OOM/OOM-kill counts are zero. Host fixture exit93
is retained without inventing a more specific budget cause.

The host subsequently rebooted. Reconciliation preserves original source/APKs,
XML/logs/host receipts/journal/sampling gap and1232 passing JVM methods/assembly/
lint in ignored `.scratch/p053-owned-debugger-api30-19/`. All1553 source inputs and
prelaunch/terminal APK hashes still match. Original processes cannot survive that
boot boundary; the current scope/ADB are empty. This proves present retirement,
not graceful old-boot cleanup or Android Stop. Current outputs remain diagnostic;
ordinary restoration is required before normal runtime. A new resource-admitted
post-reboot capacity attempt may repeat the interrupted sequence without changing
product code, deadlines or acceptance; no unchanged functional-failure retry or
host power-setting change is selected.

### Post-reboot guard-only25 and independent startup-flow validation

The outer post-reboot25 preflight observed8673MiB, but the original runner's own
second check observed7388MiB and refused its unchanged8192MiB requirement before
any Gradle, host peer or emulator launch. All1553 inputs stayed fixed; original
launcher/scope retired in the current boot and ADB is empty. Ignored
`.scratch/p053-owned-debugger-api30-25/` records this guard-only result. It is not
another functional failure and changes no debugger diagnosis or resource guard.

Continue the already selected independent ordinary ten-method `TorStartupTest`
class on API30: six original controlled readiness/recovery/no-replay cases plus
the four new Onion confirmation/stale/reuse/Cancel cases. Its documented ordinary
6144MiB admission is separate from the dual-router diagnostic. Because current
outputs are still diagnostic19, first perform clean ordinary assembly/JVM/lint
and actual diagnostic exclusion within the same bounded run, then start the owned
emulator through the original runner. Record exact source/APK/actual-cell/retirement
evidence and all ten results; controlled readiness is not native Tor/circuit proof.
No host power setting, phone, product code or SPEC change is selected.

### Controlled startup30-1: fixture ownership and provider-capability reassessment

Actual ordinary startup30-1 executed all ten methods: two passed, eight failed,
zero errors/skips. Cancel with an already-ready engine and stuck-probe refusal
passed. The first JavaScript-positive helper failed before returning its scenario:
the captured real UI explicitly showed the localized WebRTC-removal-unavailable
notice and scripts off, with no consent dialog. SPEC B-3 requires that refusal;
the test's unconditional Espresso Continue click was invalid for this provider.
The helper also failed to track a scenario if that click threw during resource
initialization, so normal test-resource cleanup could be bypassed.

Separately, `NativeFormProxyCoordinator.getInstance(context)` intentionally
captures one process controller source. The old test replaces only the controller
for each method, closes it in teardown and retains the coordinator singleton.
After the first viewer, later fixtures can therefore retain a closed prior fake
controller. This explains a concrete stale fixture dependency; do not change the
production process-lifetime controller/source design to accommodate test-only
singleton replacement. The existing `TorJavaScriptChoiceTest` already demonstrates
the exact inactive-coordinator capture/swap/retire/restore pattern to reuse here.

Plan before coding: track each launched scenario before any helper action; finish/
destroy every owned Activity even after a partial launch failure. Capture the old
coordinator without constructing a source, replace only after complete original
inactivity, bind a fresh production AndroidX coordinator to the exact fake
controller, and require actual member/observation/proxy/runtime retirement before
restoring either original singleton. Failed cleanup must retain ownership and
fail closed, not overwrite unresolved owners. Use bounded main-thread dispatch.

Handle real script capability without overriding it or introducing skips. When
containment is supported, require current explicit Continue and preserve the
original exact inspected-POST/body/lifecycle checks. Otherwise require scripts off,
the localized explanation, no dialog/POST and the same no-replay lifecycle checks.
Use an explicitly authorized paused GET for the minimum-provider cancellation
case; retain its original paused POST on a capable provider. Record the branch
and require the positive POST branch on the additionally selected API36 cell before
closing preservation; an unsupported-provider pass cannot substitute for that.
Rename the mixed capability/lifecycle case to describe both paths. All ten methods,
real viewer/lease controls, no fallback/replay, original cleanup and full-goal gates
remain. No product code, feature override, deadline or SPEC change is selected.

Ignored `.scratch/p053-tor-startup-api30-1/` preserves the failed XML and hierarchy,
actual30/x64/4KiB facts, continuous host samples (largest gap2s), clean ordinary
assembly/1232 JVM/lint/exclusion, unchanged1553 sources/APKs and original current-
boot process/scope retirement with ADB empty. These failures are not erased by
subsequent corrected runs, and no native Tor/circuit result follows.

The fixture correction now compiles2 classes against the preserved current ordinary
dependencies: `.scratch/p053-startup-fixture-compile-2/`. The brief correction check
also accounts for the coordinator's legitimate transport observer in intermediate
listener counts, then requires zero listeners after all Activity/proxy/runtime
retirement and before controller close. No unresolved owner is cleared to restore
a singleton. The mixed method is now
`viewerCapabilitiesAndLifecycleDoNotReplayPageOrPost`; positive body inspection
remains required on the capable-provider run. Two fixed branch receipts distinguish
lifecycle and paused-request coverage; API36 acceptance additionally requires both
actual containment/document-start-positive branches, not merely green XML after
an unsupported-provider path. Current30/36 executions are still required.

Corrected startup30-2 passed eight of ten methods, including all four new Onion
cases. Both fixed script receipts positively record the actual unsupported
document-start/scripts-off branch on SDK30. The remaining two failures are test
NullPointerExceptions on the retired WebView: after recreation in the lifecycle
case, and after route loss in the old forced `webView.loadUrl` attempt. Current
`retireRenderer` intentionally destroys/removes the view and clears the field
only after that operation; keeping a stale renderer for these tests would weaken
the accepted P049 ownership design. The host's largest sampling gap was2s, so this
is not the prior suspend interruption. The raw ten-method packet,1232 JVM, ordinary
APK exclusion and original retirement remain in
`.scratch/p053-tor-startup-api30-2/`; no ten-method pass is claimed.

Next focused correction: preserve actual old-renderer retirement, then exercise
visible application Reload while unavailable (after enabling its debugger controls)
and verify refusal before request admission rather than invoking a destroyed view.
Turn that test's empty debugger off before explicit Retry/Load. After recreation,
accept only a ready fresh scripts-off renderer or visible explicit Retry; perform
that recovery if required, verify a different view with a current lease/Load control,
and retain exact unchanged page/POST counts until explicit Load. Never merely ignore
a null view or create one by test reflection. Record actual SDK/ABI/process/page/
hardware facts in setup so fast cases retain their own cell evidence even if host
observation misses their live window. Keep API36 positive-POST admission and all ten
methods; no product behavior or retirement gate changes are selected.

The lifecycle correction compiles2 classes in
`.scratch/p053-startup-lifecycle-compile-1/`. The brief check strengthens recovery
by waiting for the actual fresh lease and enabled Load control before checking
no replay, rather than treating engine READY/a fixed delay as native admission.
Failed UI waits now retain a bounded fixed-field snapshot before teardown; cell
observations are read-only and do not restrict the general tests to emulators.
The owned-run admission separately requires ten exact30/36/x64/4KiB cell receipts
and both script branch receipts, with positive contained POST branches on36.

Startup30-3 passed nine of ten, including the lifecycle/recreation correction and
all four Onion cases. It has ten exact actual30/x64/64-bit/ranchu/4KiB receipts,
both unsupported-script receipts,1232 passing JVM methods, ordinary exclusion and
original retirement; host gap maximum2s. The remaining failure is the newly added
Reload visibility conjunction at line289. Source re-trace establishes that
`setAdvancedLayout` deliberately starts the entire parent GONE, and that case
never invokes its Advanced toggle. Setting a hidden checkbox does not open it.

Reassessment after the accumulated fixture failures: production refusal,
capability gating and renderer retirement remain justified; cached-controller,
permanent-view and always-visible-controls assumptions belonged to this old test.
Retain the exact fixture/source/retirement corrections and actual provider
branches. Do not remove the real Reload attempt, loosen isShown/enabled or make
production controls permanently visible. Invoke the existing Advanced control
before using debugger widgets, in this case and the paused-request case, then
retain all original assertions with distinct messages. This is the earlier
user-control-flow correction, not another transport/ownership workaround or a
waived failure. Packet `.scratch/p053-tor-startup-api30-3/` retains the raw failure.

The real-Advanced-control correction compiles2 classes in
`.scratch/p053-startup-controls-compile-1/`; no production input changed. The next
ten-method run retains exact per-method cell/script admission and full cleanup.

### Startup30-4 partial device disconnect; current API36 continuation

The Advanced-controls correction compiled, but startup30-4 did not execute the
complete ten-method gate: four completed methods passed and the fifth has an
empty interrupted failure, followed by ADB offline. Preserve its checkpoint as
PARTIAL_DEVICE_DISCONNECT_NOT_ADMITTED_ORIGINAL_RETIRED, not a full pass or an
application assertion diagnosis. Original wrapper/emulator identities are gone,
the original scope is inactive/empty, ADB is empty, all1553 source inputs remain
fixed and ordinary APK exclusion/hashes and1232 zero-failure JVM tests agree.
The host sampling maximum gap is2s; no host suspend or cgroup OOM is recorded.
Emulator graphics messages alone do not establish the disconnect cause.

The next distinct required check is the same current ten-method suite on API36,
including both actual document-start/script-capable branches and exact POST/no
replay preservation. Keep the existing ordinary6144MiB admission, owned read-only
3072x4 cell, Intel accelerated graphics, process caps, source/artifact freeze and
original retirement checks. This does not replace the still-open full API30 gate
or real native Tor/I2P composition. No production source change is proposed.

### Current API36 startup/lifecycle and Onion controls: ten-method pass

Startup36-1 passed all ten current TorStartupTest methods, with no failures or
skips. Each method records actualSDK36/x86_64/64-bit/ranchu/4096-byte pages;
both lifecycle and paused-request cases positively record document-start support
and the script-capable branch. This includes actual inspected POST preservation,
renderer replacement after loss/recreation, visible Advanced/Reload, no automatic
replay, explicit Retry/Load, bounded stuck-probe recovery, listener retirement and
all four Onion confirmation/cancel/stale/reuse cases. Controlled Tor readiness is
not a native circuit or real onion destination claim.

The reconciled `.scratch/p053-tor-startup-api36-1/checkpoint.json` is
EXACT_METHOD_PASS_ORIGINAL_RETIRED. All1553 source inputs and both saved/current
ordinary APK hashes match;1232 JVM tests have zero failures/errors/skips,
assembly/lint and actual diagnostic exclusion pass. Original emulator/wrapper
start identities are gone, the original scope is inactive/empty and ADB is empty.
The runner records no cgroup OOM/kill. The complete API30 startup rerun remains
open after the separately preserved partial disconnect. The next owned I2P
capacity run retains its8192MiB guard and must use a fresh original identity;
these controlled startup passes cannot close its real router/Stop requirements.

### Current real-I2P logical capacity26: exact method passed

The owned capacity26 method passed in69.017s on actualAPI30/x86_64/64-bit/
4096-byte/ranchu/WebView83.0.4103.106 with accelerated Intel graphics. Its real
local-router/TLS prefix bound both pre-send STEPs to the same main work/admission,
classified and dropped the separate unsent owned favicon, held the original
response with decreasing clocks, and delivered its body only after explicit
release/RUN. The following new epoch reached16 actual production-interceptor
pauses, visibly refused the seventeenth without displacing them, disposed the
exact dropped main/resource handles before reuse, admitted only the bounded
controlled refill/owned favicon alternatives, and tracked18 admitted handles
through full Stop, driver retirement, zero logical occupancy and preserved
identity bytes. The capacity callbacks made zero Calls; exactly one original
main request was sent. This is logical admission/cleanup composition, not
physical saturation or an internal-library heap bound.

The reconciled `.scratch/p053-owned-debugger-api30-26/checkpoint.json` preserves
one passing XML method,1232 zero-failure/error/skip JVM methods, clean diagnostic
assembly/lint, all1553 unchanged source inputs and exact APK hashes. Host receipts
positively establish the original headers/release/body and no unexpected fixture
path; their absence alone is not the no-send proof. The Android exact counters
and full original Stop assertions supply that part. Original peer/emulator and
scope retired, ADB is empty; current build outputs remain diagnostic until clean
ordinary restoration/exclusion. Earlier failed/interrupted packets remain intact.

Continue the separately planned real paused network-loss case under the same
8192MiB guard, exact current source and fresh owned peer/emulator. Do not weaken
clocks, ownership or assertions, and do not treat this capacity pass as evidence
for the still-unexecuted network/screen/expiry/resources/forms cases.

### Current real-I2P paused network-loss27: exact method passed

Network-loss27 passed the single exact method in110.109s on actualAPI30/x86_64/
64-bit/ranchu/4KiB/WebView83.0.4103.106. After real local-router/TLS delivery,
original same-work pre-send controls, held-response running-clock observations,
explicit release/RUN and exact old-body disposal, it paused a fresh unsent request
in a new epoch. Actual emulator Wi-Fi disable changed the selected network while
that exact pause was current. Original retirement completed with NETWORK_CHANGED;
Wi-Fi restoration produced a replacement network without automatic route restart.
The exact unsent work retired, Load stayed disabled, a fresh Start became required,
logical occupancy and debugger queue reached zero, the original route was stale,
only the one authorized main request had been sent, identity bytes matched, and
the naming restoration guard completed. This is the emulator's actual network-loss
case, not the separately unexecuted screen/expiry/resources/forms cases.

The reconciled ignored `.scratch/p053-owned-debugger-api30-27/checkpoint.json`
records EXACT_METHOD_PASS_ORIGINAL_HOSTS_RETIRED_DIAGNOSTIC_OUTPUTS_RETAINED,
all1553 fixed source inputs/exact APK hashes,1232 JVM methods with zero failures/
errors/skips, diagnostic assembly/lint, and original peer/emulator/scope retirement
with ADB empty. No cgroup OOM/kill is recorded. Current outputs remain diagnostic;
clean ordinary restoration and actual exclusion remain required before ordinary
runtime/review/integration. Continue the already planned distinct screen-off
cancellation trial with fresh guards/identities and unchanged production source.

### Screen-off28 failed at bootstrap HTTP429; no screen event exercised

The exact screen-off28 XML fails in4.220s at original_start_and_ready, with
PROCESS_LOST and the positively recorded stage https-status-429. It has no
original preparation/request checkpoint, main delivery or screen-off event.
Do not count it as screen-cancellation acceptance or attribute an app crash to
that generic terminal cause. The production frozen-URI counted HTTPS parser
refuses non200 before payload admission; I2pVisitDisplay separately classifies
this exact stage/cause as RATE_LIMITED for existing localized UI feedback.
No fallback, endpoint substitution, retry loop or production change follows.

The ignored exact28 packet preserves raw failed XML, all1553 unchanged source
inputs/exact APK hashes,1232 JVM tests with zero failures/errors/skips, diagnostic
assembly/lint and verified original peer/emulator/scope retirement with ADB empty.
Current artifacts remain diagnostic. The prior capacity26 and network-loss27
passes retain their own real positive prefixes; this new endpoint refusal does
not replace or negate them. A current source comparison of selected passing
packets is retained in `.scratch/p053-current-passing-source-audit-1.json`;
it is source evidence, not another runtime pass.

Reassessment/next discriminator: repeated immediate fresh-router cases use the
same pinned external bootstrap and could repeat the429 without exercising the
intended event. Keep screen/expiry/resources/forms/API36 real composition gates
open. Instead perform the already required complete API30 controlled startup/
lifecycle suite after clean ordinary restoration and actual APK diagnostic
exclusion, using the unchanged6144MiB ordinary runner policy. That suite needs
no I2P bootstrap; it does not relax the diagnostic8192 guard. Revisit the distinct
owned I2P cases only with fresh admission and preserved predecessor retirement.

### Current API30 startup30-5: complete ten-method ordinary pass

After clean source-set restoration, startup30-5 passed all ten current methods
with zero failures/skips. All ten actual-cell receipts showSDK30/x86_64/64-bit/
ranchu/4KiB; both lifecycle and paused-request receipts positively identify the
provider's unsupported document-start branch, with scripts remaining off and
specific explanation instead of a fictitious Continue dialog. This complements
the separate API36 positive JavaScript/POST pass; no API30 script capability is
claimed. The Advanced/Reload route-loss case, all four Onion controls, listener/
recreation and bounded startup/Retry/no-replay regressions pass.

The ignored reconciled `.scratch/p053-tor-startup-api30-5/checkpoint.json` is
EXACT_METHOD_PASS_ORIGINAL_RETIRED. All1553 sources and saved/current ordinary APK
hashes agree; clean assembly,1232 JVM tests without failures/errors/skips, lint
and actual diagnostic class/CA/asset/manifest exclusion pass. Original emulator/
wrapper/scope retired and ADB is empty. Earlier partial30-4 remains preserved.
Ordinary artifacts are current again. Real I2P screen/expiry/resources/forms and
current API36 Stop remain open after the separately preserved bootstrap429.

### Warning reachability: bounded existing Tor-method admission plan

Domain: WebActivity.updateTorPanel binds the shared native notice to the admitted
Tor route and shows the I2P notice independently of the hidden Tor panel. The
current network-display pass checks passive Not-tested/VPN/status observations,
not the complete localized native limitation notice while script consent is
pending. The existing ViewerRouteOwnershipDeviceTest method exercises four
languages with scripts off/pending/on, viewport intersection, real proxy leases,
retirement and hidden notice for Direct, using only controlled local endpoints.
Its entire class is isolated; ordinary annotation exclusion currently selects
no method. Do not remove that class isolation or claim an empty suite as a pass.

Choice/alternatives: admit only that exact existing method as a third closed
runner exception, retaining --full/read-only and requiring explicit SDK36 with
its owned API36 AVD. SDK36 is required for the method's real positive script-choice
path; choosing API30 scripts-off would miss it. Keep all other isolated methods
excluded, including whole-class and near-name requests. Do not create a generic
annotation bypass, replace the production AndroidX backend, start native Tor or
probe an outside DNS/VPN endpoint. This is test selection, not product behavior.

Ordered plan: add the exact runner admission/explicit SDK forwarding; add actual
SDK assertion and fixed cell receipt at the selected Android method; extend fake
runner positive selection/argument forwarding and early negative mismatched/missing/
foreign/release/non-read-only guards. Check shell syntax and the affected host
controls, compile instrumentation, then run the singleton on the ownedAPI36 cell.
Require exact one-method XML, four-locale native viewport/control assertions,
positive script branch and frozen source/APKs/original retirement. A reachable
fixture/lifecycle failure is evidence to diagnose, not permission to weaken the
existing no-replay or ownership assertions. I2P notice reachability and large-text
coverage remain separate unless actually exercised. No production/SPEC change.

### Warning-runner admission implemented; eight host controls passed

The exact SDK36/read-only/owned-AVD singleton exception is now present, with
explicit AGP forwarding and an actual SDK/cell receipt inside the Android method.
Whole-class, unrelated and near-name requests retain ordinary isolated exclusion.
Shell syntax and eight focused fake-runner methods pass, including both provider
cells, the notice's positiveSDK36 selection, six early refusal variants, and
existing exact XML/missing/wrong/hidden-failure checks. Ignored
`.scratch/p053-privacy-runner-controls-1/checkpoint.json` preserves exact commands,
source hashes and logs; these are host controls, not warning runtime evidence.
A brief implementer correction check compared only this iteration to the prior
ordinary startup30-5 source bundle: runner guard/argument/closed exclusion,
Android SDK/fixed completion receipts, host controls and process documentation;
no product behavior, assertion weakening or generic bypass was added. The exact
focused patch is preserved in `.scratch/p053-privacy-focused-change-1.patch`.

Run the current singleton on API36 only after ordinary assembly/instrumentation
compilation/JVM/lint and actual diagnostic exclusion. Require one exact non-skipped
XML method, actual36/x64/4KiB cell and full four-locale/script/Direct completion
receipt; preserve raw failure if any assertion blocks it. The existing test's
real native coordinator/local SOCKS/lifecycle controls remain authoritative.

### Current API36 Tor warning: exact four-locale native-method pass

The current singleton passed with one test/zero failures/errors/skips on actual
SDK36/x86_64/64-bit/ranchu/4KiB/WebView133. The native warning method completed
en/cs/es/ru script-off, pending-choice and script-on assertions, native viewport
intersection/scroll requests, production AndroidX proxy leases/local controlled
SOCKS, lifecycle no-replay and Direct-hidden checks. The exact completion receipt
is `completed=en,cs,es,ru;scripts=off,pending,on;direct=hidden`; an unsupported
script branch, an assumption skip or an empty suite cannot satisfy this gate.
This is controlled native UI evidence, not actual native Tor/circuit/onion, I2P,
real VPN, DNS containment or all-modal-occlusion/accessibility coverage.

The ignored `.scratch/p053-tor-privacy-api36-1/checkpoint.json` reconciles
EXACT_METHOD_PASS_ORIGINAL_RETIRED, all1553 frozen source inputs, saved/current
ordinary APK hashes,1232 JVM tests without failures/errors/skips, instrumentation
assembly/lint/actual diagnostic exclusion, and original emulator/wrapper/scope
retirement with empty ADB. The capped runner records zero OOM/kill. No new product
or SPEC behavior was introduced; the closed runner admission and host controls
remain reviewable changes.

### Next warning discriminator: local I2P entry, no engine bootstrap

Domain/uncertainty: WebActivity.updateTorPanel always sets the I2P native notice
to i2p_visit_privacy_limits and hides the Tor panel. Existing local entry/recreation
and locale-resource tests establish no Start/Load and translated strings, but do
not establish this actual TextView's layout/reachability in all four locales.
Keep the exact Tor warning pass scoped; do not infer I2P visibility from it.

Chosen focused change: add one ordinary I2pVisitActivityTest method that launches
the real local entry for en/cs/es/ru with both global Tor preferences, confirms
the exact localized visible notice and actual nonempty viewport intersection
through scrolling, then checks zero request count, no preparation/native route
and the unchanged original controller owner. Finish each original Activity through
the existing bounded cleanup helper and restore language/defaultLocale/Tor prefs
in finally. Retain the class's existing JS-pref restoration. No Start, service,
network probe, fake page, provider substitution or production/SPEC edit is needed.
An inert string-only test would miss a hidden/clipped control; a real router run
would unnecessarily depend on the currently rate-limiting bootstrap endpoint.

Validation order: inspect surrounding entry ownership/helper cleanup, add the
bounded UI case and compile instrumentation; run the exact local entry class on
the owned minimumAPI30 cell with ordinary6144 guard/current ordinary exclusion,
exact expected12 unexcluded methods and zero skips, freeze source/APKs and verify
original retirement. The separate isolated native-Tor marker remains excluded.
This cannot close actual I2P DNS/engine or the explicitly selected large-font/
landscape layout method. The latter requires its real>=1.6 font profile and exact
opt-in; do not count its current assumption skip as a pass.

### I2P local notice case implemented; minimum-cell run prepared

Added privacyNoticeIsReachableInAllLocalesWithBothTorPreferences to the ordinary
I2pVisitActivityTest class. It uses eight real entries (four locales x two Tor
preferences), exact native resource text, no ellipsis and real viewport/scroll
intersection, zero request count/blocked scriptless renderer/no preparation or
route, and unchanged original Tor startup ownership. It records the initial Tor
ownership state instead of requiring an unrelated ordinary-suite order; this
focused runtime's outside validator requires the actual initial state false.
Activity cleanup uses the existing bounded finish-before-close helper; original
language/defaultLocale/Tor prefs restore in finally and JS uses existing teardown.
No product source was changed.

Brief correction check: the expected class set is twelve ordinary methods,
explicitly excluding the existing separately annotated actual native-Tor probe;
its annotation precedes @Test, so a naive @Test regex alone would incorrectly
expect thirteen. The prepared validator retains the exact exclusion/name set,
zero skips, one actual30/x64/64-bit/ranchu/4KiB/initial-Tor-false receipt and full
four-locale/both-preference completion receipt. Instrumentation compilation,
JVM/lint/ordinary exclusion run before the emulator, then frozen source/APKs and
original retirement determine acceptance. No fresh I2P bootstrap is required.

### Current API30 local I2P notice/entry: twelve-method pass

The current ordinary I2pVisitActivityTest class passed all twelve selected
methods, with zero failures/errors/skips. The new native warning case completed
eight real Activity entries for en/cs/es/ru and Tor preference off/on. Actual cell
isSDK30/x86_64/64-bit/ranchu/4KiB; initially unstarted Tor ownership stayed unchanged,
I2P preparation/renderer route stayed absent and page request count stayed zero.
Exact translated text, non-ellipsized layout and real viewport intersection/scroll
checks passed. Original preferences/default locale restore, existing consent/
recreation/naming/debugger/blocked-renderer checks and bounded Activity cleanup
also pass. The separate annotated actual native-Tor test remained excluded.
This is local entry/warning evidence, not real router, DNS/VPN or large-font proof.

The ignored `.scratch/p053-i2p-notice-api30-1/checkpoint.json` reconciles
EXACT_METHOD_PASS_ORIGINAL_RETIRED, all1553 fixed inputs/exact ordinary APK hashes,
1232 zero-failure/error/skip JVM methods, instrumentation assembly/lint/actual
diagnostic exclusion and original emulator/wrapper/scope retirement with ADB empty.
No cgroup OOM/kill is recorded. No production or SPEC behavior was changed.

### Large-text landscape discriminator: exact owned-profile plan

Domain: the existing isolated ViewerNetworkDisplayDeviceTest method already
checks actual>=1.6 font scale, four locales in landscape, wrapping, keyboard
Details/Retry/Load and accessibility Cancel/Close with no automatic replay. Its
current assumption flag and ordinary annotation exclusion make it unavailable
without an explicit profile; the normal eight-method display pass excludes it.
The app must see the real Android font configuration, not a fake model/resources
mutation. Global rotation is not required: the method owns each Activity's
orientation and restores it before finishing.

Choose a fourth exact singleton admission in --full with read-only mode,
explicitSDK36 and the owned API36 AVD. Before instrumentation, the runner captures
and validates the original emulator font setting (null or decimal), marks its
ownership, sets1.6 and verifies the setting. The existing actual Activity asserts
the applied scale. Runner cleanup restores/removes that exact original setting
and checks readback before killing its original emulator, on pass and failure.
Missing emulator/failed restoration prevents acceptance; disposable read-only
storage remains a further boundary. No phone, root/sudo, persistent AVD edit,
renderer substitution, memory-floor change or product/SPEC edit is included.

Alternatives: injecting a Configuration would not prove actual user font behavior;
a background ADB watcher could race instrumentation and cleanup; a generic hook
would expose more mutation authority than required. Keep setup/cleanup in the
existing original runner owner. It owns the new purlNetworkLayoutProbe flag and
explicit SDK forwarding; reject caller conflicts and keep class/near-name/other
isolated methods excluded. Strengthen the selected method to assert explicit
profile and actualSDK36/cell facts rather than accepting an assumption skip.

Plan/tests: implement exact gate, bounded settings capture/setup/restoration and
flag forwarding, with fixed cell/four-locale completion receipts. Fake SDK tests
must establish exact selection, six early guard failures plus conflicting flag,
set/readback/refusal, null-original restoration, cleanup on XML failure/skip,
restoration-failure refusal and original emulator retirement; preserve existing
provider/notice/exact-XML guards. Then compile/build/lint/ordinary exclusion and
run one actual method requiring actual font>=1.6/landscape receipts for all four
locales, exact source/APKs, settings restoration and original process retirement.
A layout/control failure must remain a failed result to diagnose.

### Exact large-layout profile implemented; fifteen host controls passed

The runner now owns only the exact SDK36/read-only/owned-AVD layout method. It
captures/validates null-or-decimal original font settings, claims restoration
before the first write, selects/verifies1.6, supplies its owned probe flag and
restores/readbacks the original setting before retiring the original emulator.
Failed restore changes the runner result to failure. The selected Android method
requires the explicit profile/actualSDK36 and records fixed cell/completion facts;
its original actual-font/landscape/wrapping/control/no-replay assertions remain.
No product source or general setup hook was added.

The first15-method host run had14 passes and one fixture-model failure: the fake
Gradle model returned unrelated default XML for the new class's near-name request,
so the isolation assertion was not reached. Corrected only fake viewer-class
selector modelling, keeping exact selection and annotation assertions unchanged.
The second15-method run and shell syntax pass. Positive/absent original settings,
seven early cell/foreign-flag refusals, failed/ignored font selection, invalid
original refusal before mutation, failed restore preventing pass, skipped XML
cleanup and prior provider/privacy/exact XML guards are preserved in ignored
`.scratch/p053-network-layout-runner-controls-1/` (failure) and `-2/` (pass).

Brief implementer correction check reviewed the focused289-line runner/fixture/
Android-test patch against the prior exact I2P-notice source bundle, including
cleanup failure paths and no mutation before exact admission. The prepared real
validator requires one exact non-skipped XML method, actual36/x64/4KiB cell,
four distinct locale>=1.6/landscape receipts, final control completion, original
font readback equal before, exact source/APKs and original retirement. The full
runtime result remains pending; host fixture success alone cannot close it.

### Large-layout36-1 failure: intentional hidden I2P row, font restored

The first real singleton failed at assertTextFits in the Direct Details child
loop. It positively reached actualSDK36/x64/64-bit/ranchu/4KiB, font1.6 and actual
English landscape914x411dp; the first Details prose wrapped, then a child had a
null text Layout. The XML's second child is i2p_visit_elapsed, defaultGONE; only
I2pVisitActivity.onCreate explicitly shows that row. The ordinary WebActivity
Direct path never does. Thus blindly requiring every shared Details child to
have a rendered layout contradicts the intended Direct UI (SPEC B-13), rather
than proving clipping or a not-yet-completed layout pass.

The ignored `.scratch/p053-network-layout-api36-1/checkpoint.json` preserves the
failed method, exact source/APKs/JVM/build/lint/exclusion and original retirement.
The runner selected actual font1.6 from1.0 and positively restored1.0 with PASS
before retiring the emulator; scope is inactive and ADB empty. No full locale/
control completion is claimed. This is not a resource or engine failure.

Reassessment/options: waiting longer cannot lay out a GONE row; showing the I2P
clock in Direct would violate the presentation contract; skipping all hidden
children could hide a real missing Details row. Choose the narrow fixture fix:
require exactly the known i2p_visit_elapsed child GONE, and require every other
Details child VISIBLE with all original no-ellipsis/line-width/full-height checks.
Add fixed ID/visibility context to the existing null-layout assertion. Keep font,
landscape, four locales, keyboard/accessibility, request counts, no replay and
original cleanup unchanged. No product/SPEC change, relaxed deadline or general
hidden-view allowance is needed. Compile and rerun the exact singleton; prior15
runner controls remain applicable because no runner/host fixture changed.

### Current large-text landscape36-2: all four locales/control checks passed

The corrected exact singleton passed one test with zero failures/errors/skips.
Actual cell isSDK36/x86_64/64-bit/ranchu/4KiB. Each of en/cs/es/ru records real
font1.6, landscape orientation2 and914x411dp; the complete method verifies visible
Direct text without ellipsis/line overflow/height clipping, wrapped Details,
keyboard Details/Retry/Load, accessibility Cancel/Close, stable focus, the exact
I2P-only clock hidden, correct explicit request counts, cancellation and no replay.
The successful completion receipt requires all four locales and actual controls;
no model-only/unsupported/assumption-skip result is accepted.

The runner captured original font1.0, selected/verifed1.6 and restored/readback1.0
with restorationPASS before retiring the original emulator. The ignored
`.scratch/p053-network-layout-api36-2/checkpoint.json` reconciles exact source/APKs,
1232 zero-failure/error/skip JVM tests, instrumentation assembly/lint/ordinary
actual diagnostic exclusion and original emulator/wrapper/scope retirement with
empty ADB. The prior36-1 failure remains preserved. No product/SPEC change was
needed; the test now explicitly preserves Direct's omitted I2P-only clock.

Current native warning/display evidence now includes ordinary network-display30
(eight methods), Tor notice36 (one four-locale script-state method), I2P notice/
entry30 (twelve methods including eight real notice entries), and this real
large-font/landscape36 singleton. These presentation checks do not establish
actual VPN coverage or DNS containment; Not-tested and the warning/research
scope remain unchanged. Full-scope independent review is still required.

Next: resume the separately approved exact real-I2P expiry/final15s warning/STEP
refusal case with fresh8192MiB admission and owned identities, after the now
completed independent local UI work. Preserve the earlier bootstrap429 and do
not introduce a new seed, retry loop or fallback. Screen/resources/forms/current
API36 Stop and affected archive/adjacent gates remain open.

### Expiry29 reached real warning/refusal; cleanup helper contradicted retained identity

The exact124.872s method failed in originalDisposed after its real local-I2P/TLS
response prefix, decreasing clocks, actual final15s warning, fresh worker receipt
for the exact expired connection and explicit STEP's visible no-resend failure.
The cleanup helper had already required terminal/producerFinished/debuggerRetired,
zero pending disposals/bindings and no disposal failure; then it asserted that
Handle.response was null. Actual response remained the original ResponseLease.
The ignored29 packet preserves raw XML, positive held-header host receipts,
all1553 fixed source/APKs,1232 JVM/build/lint and original peer/emulator/scope
retirement with ADB empty. No releaseFixture/final Stop acceptance is claimed;
later teardown PROCESS_LOST diagnostics are not attributed to the earlier expiry.

Causal trace: ViewerRequestScope.Handle.detachLocked intentionally retains the
response identity, clears Call, removes active work and queues cancellation/body
closure. ResponseLease.closed prevents duplicate closure; pendingDisposals reaches
zero only after close returns, and an exception sets disposalFailed and retains
the debugger charge. Thus response-null is appropriate for unsent/native work,
but incorrect for a held response. Stop13/capacity26 already recorded completed
body work retaining response=true with original claim released. Clearing production
response to satisfy the helper would remove its same-response duplicate guard.

Reassessment/choice: preserve production ownership, close receipts, clocks and
no replay. Capture the exact original response lease under its scope lock before
expiry. Add a helper overload that requires this same retained lease closed plus
all original producer/binding/disposal/error/Call/claim receipts and absence from
the active scope. Existing one-argument unsent/native callers continue requiring
response=null; do not generally allow arbitrary non-null responses. A closed flag
alone is insufficient because it is set before potentially blocking close.

Meaningful validation: add a JVM counterexample using a real counted body/manual
cleanup owner: finishing/duplicate registration before cleanup cannot refund or
close twice; after original close/refund, late registration of that same response
still closes once and creates no charge. That catches the rejected production
clear-reference alternative without asserting private field shape. Compile and
run the complete JVM/Android build/lint gate before a fresh exact expiry trial,
then require actual warning/expiry refusal, exact closed lease/refund and full
original Stop/native retirement. No production/SPEC change, timeout increase or
automatic retry/replay is selected. Preserve29 and use a new unique output.

### Retained-response assertion correction implemented; fresh expiry34 prepared

Only the Android test helper and JVM regression changed. Expiry captures the exact
original open response lease under the scope lock, then requires that same lease
closed after original terminal/producer/pending/error/debugger/claim receipts.
All helper paths now also require absence from the scope's active collection.
Unsent/native callers still invoke the one-argument helper and require no response.
The new JVM counterexample checks real counted-body close/call cancellation/refund
and late same-response registration before and after cleanup, without private-
field assertions. Clearing production identity would fail its exact-once result.

Brief correction check confirms no production source, clock, deadline, control,
retry or Stop assertion changed. The new unique34 trial preserves29 and requires
its original retirement plus fresh normal guards; all JVM tests and instrumentation
compile run before the emulator. Runtime acceptance still requires the real full
expiry/explicit STEP/refund/release/Stop sequence, not the earlier partial prefix.

### Current actual expiry34: final15s/refusal/disposal/full Stop passed

The fresh exact138.201s method passed the whole real-I2P/TLS case on actual
API30/x86_64/64-bit/ranchu/4KiB. It held the original response with running clocks,
showed the actual final15s warning, observed fresh worker absence of the exact
expired connection, kept the pause until explicit STEP, failed visibly without
resend, cancelled the original Call, proved exact retained response closure and
producer/binding/disposal/claim/scope retirement, then explicitly released the
separate fixture holder and completed original Stop/native retirement. One main
request was sent; router identity/names remained preserved. No clock reset,
automatic debugger action or replay was introduced. The earlier29 failure remains
preserved with its incorrect response-null helper.

The ignored34 checkpoint reconciles EXACT_METHOD_PASS_ORIGINAL_HOSTS_RETIRED_
DIAGNOSTIC_OUTPUTS_RETAINED, all1553 unchanged inputs/exact APK hashes,1233 JVM tests
without failures/errors/skips (including the counted synthetic ResponseBody late-
duplicate regression), assembly/lint and original peer/emulator/scope retirement
with ADB empty. Current outputs remain diagnostic. The original cell sidecar's
loaded_original-only detector missed this early-return branch; preserve it and
record supplementary `.scratch/p053-owned-debugger-api30-34-cell-proof.json` from
the exact passed app-entry guards, positive checkpoints and original runner SDK/
page receipts. The ignored reconciler now recognizes those checkpoints for future
cases; no historical packet is overwritten or inferred from ZIP alignment.

Next independent requirement is the current ordinary ArchiveI2pChildDeviceTest
seven-method suite: cancellation/pause/recreation/finish across pending original
boundaries, failed launch revocation/local recovery, held actual proxy clear and
four-locale destination confirmation. Its earlier pass predates common viewer/
I2P ownership changes. Preserve all existing assertions; add only fixed actual
SDK/ABI/process/page/hardware receipts in its before hook, then perform clean
ordinary restoration and actual diagnostic exclusion, exact7-method runtime on
API30, source/APK freeze and original retirement. No I2P Start/bootstrap or fake
readiness is involved. Real debugger resources/forms/screen/API36 Stop and archive
capture/grants/adjacent/current runtime gates remain open.

### Current archive adverse30: seven methods passed after ordinary restoration

The current ArchiveI2pChildDeviceTest class passed all seven methods with zero
failures/errors/skips. Each method records actualSDK30/x86_64/64-bit/ranchu/4KiB.
It covers cancelled/paused/recreated/finished pending I2P children, original
boundary release without delayed launch, failed actual launch revocation with
explicit local recovery, held actual proxy clear with stale confirmation refusal,
and four-locale I2P category/confirmation Cancel remaining local. No I2P Start,
bootstrap, fake readiness or parent request was added. Current affected native
proxy/reader/renderer ownership paths are exercised; real capture/child networking,
grants, quarantined failure and Library paths retain their separate gates.

The ignored `.scratch/p053-archive-adverse-current-api30-1/checkpoint.json`
reconciles EXACT_METHOD_PASS_ORIGINAL_RETIRED, all1553 fixed source inputs/exact
saved/current ordinary APKs, clean restoration,1233 JVM tests without failures/
errors/skips, instrumentation assembly/lint and actual diagnostic CA/asset/class/
manifest exclusion. Original emulator/wrapper/scope retired and ADB is empty.
The earlier historical adverse packet remains preserved with its own source.

Continue the separately planned real-I2P resources30 case: actual native WebView
stylesheet admissions in one epoch, targeted unsent DROP, off/on releasing the
original survivor without granting it eligibility in the new epoch, exact one
resource send/no main replay and full original Stop. The source/test has no new
change for this case; the standard fresh8192MiB guard, original identities and
source/APK freeze still apply. No periodic bootstrap retry or endpoint change.

### Resource30 refused initial bootstrapHTTP429; independent work continues

The exact2.994s resources method failed at original_start_and_ready with the
positively observed https-status-429 and PROCESS_LOST terminal display. No main
response, stylesheet request or epoch action occurred. The ignored30 packet
preserves failed XML, all1553 fixed source/APK inputs,1233 JVM tests without
failures/errors/skips, build/lint and original peer/emulator/scope retirement
with ADB empty. The later owned-listener shutdown refusal is not the bootstrap
cause. No product/resource-control failure or full scenario pass is inferred.
Current outputs remain diagnostic pending ordinary restoration.

Do not loop fresh startup requests or infer a provider cooldown policy from one
numeric status. Keep resources/forms/screen/currentAPI36 Stop open. Proceed with
independent current local grant/Library and native-Tor preservation work, using
ordinary restoration and original admission/retirement controls.

### Native-Tor Wormhole preservation: exact existing-method selection plan

The older full live batch's Tor method failed readiness after94.199s: expected
READY, observedFAILED, before transfer. Current test already records bounded
native controller/service/control/worker/deadline fields on failure and prepares
Tor before allocating the finite host peer. The five Direct methods separately
passed their actual transport/ACK/preview/expiry cases; their production transport
inputs remain unchanged (I2P controller and unrelated strings differ). Do not
claim that success closes native Tor.

Chosen test-only implementation: add PURL_LIVE_TOR_ONLY=1 only for --live-delivery,
read-only mode and the ownedAPI30/36 AVDs, mutually exclusive with Direct-only.
The existing profile still owns Go/native peer, nonce, class, caps, actual native
startup and original cleanup. Select only the existing NativeTorLiveCase marker;
validate one exact torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt
method and zero failures/errors/skips. Preserve default six and Direct-only five
matrices, no generic selector. Supply an owned SDK argument; the method records
actual cell facts and asserts the exact SDK/ABI/page/hardware when that argument
is present, without narrowing the unchanged full default.

Tests/order: early refusal for wrong mode/value/read-only/AVD/conflicting flags,
existing Go preflight and selection ownership; exact XML/discovery positive and
missing/extra/duplicate/foreign/skipped/ambiguous negatives for all three matrices.
Then ordinary compilation/JVM/lint/exclusion and the actual selected native Tor
method on the minimum cell, with original peer/APK/source/cell/retirement evidence.
The existing readiness, send/receive, exact digest/ACK, pre/post-local-receipt loss,
no replay and original control-connection lifecycle assertions remain. No native
service replacement, fake readiness, endpoint substitution, production/SPEC change
or repeat of an unchanged Direct matrix is selected. This is the discriminator
for the still-unattributed native startup failure, not a presumed fix.

Next local archive grant check: preserve its seven current receipt/entry/capacity/
tamper/revocation/recreation assertions; add only actual cell facts before each
method and run against clean ordinary current APKs onAPI30. This does not start an
I2P router or need the rate-limiting bootstrap. Current actual adverse7 remains
accepted in its exact scope; capture/network child/quarantine and Library remain
separate gates.

### Existing native-Tor subset support implemented; seven host controls passed

PURL_LIVE_TOR_ONLY now admits only --live-delivery/read-only/ownedAPI30 or36,
conflicts with Direct-only, owns its SDK argument and selects the existing one
NativeTorLiveCase. The Java method asserts the supplied actual SDK/x64/64-bit/4KiB/
ranchu/NativeBackend cell and logs fixed facts; the full default without the new
argument retains its prior behavior. Exact report verification preserves all six,
Direct-only five and native-only one as distinct matrices, refusing simultaneous
flags. No production transport/service behavior or test readiness/ACK/loss/
retirement assertion changed. Runner selection text no longer labels excluded
Tor as permanently unresolved.

Shell syntax and seven focused host controls pass: read-only/mode/AVD/value/
mutual-exclusion and owned-argument refusals, existing Go preflight, one marker's
exact discovery, full/Direct/native XML positives and missing/extra/duplicate/
foreign/skipped/ambiguous negatives, and existing ordinary selection/isolation.
The ignored `.scratch/p053-native-tor-subset-controls-1/checkpoint.json` preserves
commands/source hashes/logs. These are fake SDK/standalone XML controls; actual
annotation filtering/SDK forwarding/native startup/transfer remain runtime gates.
Brief correction check confirms unset flags keep prior defaults, exact class/
nonce/Go/caps remain owned, and the added SDK guard cannot authorize readiness.

Current grant suite prepared: unchanged seven functional methods, fixed actual
cell logger only; clean ordinary restoration/exclusion and instrumentation compile
also cover the newly added native-case guards. Actual native-Tor subset execution
will follow independent local work; no immediate fresh I2P seed loop is selected.

### Current archive grants30: all seven methods passed

The current ArchiveChildGrantDeviceTest class passed all seven methods with zero
failures/errors/skips. Each records actualSDK30/x86_64/64-bit/ranchu/4KiB. Exact
single use, target/destination tampering, wrong policy/revocation/controlled expiry,
shared capacity refusal, real local entry recreation/Cancel, changed-intent refusal
and revoked-entry finishing all pass without an I2P Start/bootstrap or request.
This is current grant/local-entry evidence; real capture/online child and failed
quarantined clear remain separate.

The ignored `.scratch/p053-archive-grants-current-api30-1/checkpoint.json`
reconciles EXACT_METHOD_PASS_ORIGINAL_RETIRED, clean ordinary restoration, actual
diagnostic exclusion,1233 JVM tests without failures/errors/skips, instrumentation
assembly/lint, all1553 frozen inputs/exact ordinary APKs and original emulator/
wrapper/scope retirement with ADB empty. Newly added native-Tor case guards compile
in this instrumentation APK; their runtime remains pending. Earlier grant evidence
is preserved in its historical scope.

Next actual native-Tor live-only runtime uses the existing live profile's8192MiB
floor,35-minute outer scope, fixed caps and owned read-onlyAPI30/two-core guest;
no resource/deadline relaxation. Capture exact source/ordinary APKs/JVM/exclusion,
original emulator/runner/peer identities, actual app cell and owned host digest/
ACK/socket-close outcomes. The exact method first requires actual NativeBackend
readiness, with bounded failure fields if it cannot become ready; this is not a
fake-route substitute or a claim that the failed old readiness issue is fixed.
Original scope/peer/emulator retirement and source/APK match remain required.

### Current actual native-Tor live-only30: full original method passed

The selected original native-Tor method passed in243.163s on actualSDK30/x86_64/
64-bit/ranchu/4KiB with the production NativeBackend. It established native Tor
readiness, received/reviewed/sent the Selected-post fixture with exact digest/ACK,
received/deleted the full16MiB opaque fixture, retired an original operation on
pre-local-receipt DisableNetwork loss without ACK/publishing, explicitly recovered
and received a fresh post, then preserved that exact local item after post-receipt
route loss. It retained original UI/native-control connection lifecycle assertions
and no automatic replay. Five original counterparts completed: four ACKs and one
expected pre-receipt no-ACK; all ten admitted host sockets closed.

The ignored `.scratch/p053-native-tor-live-api30-1/checkpoint.json` reconciles
EXACT_NATIVE_TOR_METHOD_PASS_ORIGINAL_HOSTS_RETIRED, all1553 frozen source inputs/
exact ordinary APK hashes,1233 zero-failure/error/skip JVM methods, assembly/lint/
actual diagnostic exclusion, positive actual app/independent guest facts, exact
Go-peer binary identity, and original peer-manager/runner/emulator/scope retirement
with empty ADB. The old94.199s FAILED readiness batch remains preserved and its
cause is not retroactively assigned. This current positive native method is not
a claim that the historical failure's cause was fixed, a combined all-six same-
process rerun, another runtime cell, or DNS containment. The separate Direct-five
pass retains its original unchanged-transport scope; full-scope review remains.

Continue the planned real-I2P native-form31 case with fresh8192MiB admission and
original identities: actual scripts-off form touch, default/declined refusal,
explicit consent, unsent DROP, two targeted STEPs, exact original native POST and
no reconstructed adapter response, final Stop/identity preservation. No I2P
startup loop ran during the local/native-Tor preservation work. The last429 stays
preserved; no seed substitution or new retry policy is selected.

### Native forms31: navigation prerequisite failed; current Library revalidation plan

`.scratch/p053-owned-debugger-api30-31/checkpoint.json` preserves the exact
186.997second native-form method failure, all1553 frozen inputs/APKs,1233 passing
JVM tests and original peer/emulator/scope retirement with empty ADB. Actual
API30/x86_64/64bit/4KiB/WebView83 recorded. The original main response and RUN
completed; the next helper-driven form navigation timed out. The host has no
`debugger_form_default` receipt. No actual form submission, consent/DROP/STEP or
native body claim follows. PROCESS_LOST was observed during failure teardown;
it does not identify the preceding navigation timeout as a native crash. No
ANR/OOM evidence appears in the captured runner controls. Keep this failed result.

The existing helper directly invokes WebView.loadUrl and then requires an exact
new page/token/title/response/finish outcome. The current missing receipt does
not distinguish dispatch/admission, interception failure or a blocked connection.
Before another forms trial, capture bounded original page/scope/route and request
observations at that boundary; do not extend deadlines or change production
routing to fit a test, and do not replay the unchanged method for a green result.

Independent current Library revalidation follows now. Library core owners match
the older13-case results, but shared viewer/controller/request-scope inputs have
changed. Reusing only old greens would miss Raw link/renderer/reader composition.
Keep all13 actual ordinary methods: native selection and final pixels, exact Raw
resources/source labels, four locales, Keep/reopen/delete, blocked provider
cancellation, recreation, explicit Links/child and same-byte recovery. Add only a
fixed actual SDK/ABI/64bit/page/hardware log in setup; never manufacture a support
cell or alter existing assertions. Run API30 then36 independently after each
original retirement. Clean diagnostic build artifacts before ordinary assembly,
JVM/lint and actual APK DEX/manifest/CA/assets exclusion. Freeze full source/APKs,
require exactly13 named methods and actual per-method cell receipts, and reconcile
original emulator/wrapper/scope retirement. These are ordinary preservation checks,
not live I2P transport, scanner completeness or DNS containment evidence. Their
main risks are stale artifact admission, silent skips and retained original owners;
the existing functional assertions, exact matrix, exclusion and retirement checks
remain mandatory. No product/spec/architecture change is selected.

### Current Library30 interrupted; frozen keep-alive fixture discriminator

Current `.scratch/p053-library-current-api30-1/checkpoint.json` is explicitly
PARTIAL_MATRIX_NOT_ADMITTED_ORIGINAL_RETIRED. Exact XML contains one5.005second
pass and a4.980second empty failure, two of13 required methods. Connected cleanup
reports ADB device offline; the original emulator log records a preempted GL
context/null-context graphics errors. No particular application crash is thereby
proved. Captured cgroup counters have no OOM/kill. All1553 inputs/APKs remained
fixed, ordinary clean assembly/JVM1233/lint/actual diagnostic exclusion passed,
and exact original wrapper/emulator/scope retirement and empty ADB were verified.
Keep the partial result and ordinary artifacts; do not rerun unchanged merely to
replace that failure or call this full Library coverage.

The forms investigation found an earlier fixture ownership error: after holding
and explicitly delivering its original body, the server advertises keep-alive but
reads one next byte and treats any non-EOF as an error. Published shared pools may
reuse that exact connection. Run31's holder-retired/stream-refused pair at the next
navigation is consistent with this path, but does not preserve the byte itself.
The finite no-network `.scratch/p053-fixture-keepalive-frozen-repro-1/` regression
runs the frozen run31 fixture classes: receives original keep-alive headers,
explicitly releases the original body, then writes a real next form GET through
the same input stream. It fails with the exact original IOException, Unexpected
bytes after owned debugger body, before a form response/receipt. This proves the
fixture defect independently; it is not an Android forms pass or complete run31
causal attribution.

Correct this at the server, not by disabling shared pooling or retrying client
requests. Preserve the original hold, deadline, EOF/idle observation and retirement.
Allow at most one follow-up request on its advertised connection, passing the
already-read first byte and original stream to the same bounded HTTP parser.
That follow-up returns Connection: close through the existing response method;
no loop, new thread, socket or arbitrary queue. Retain16KiB headers/64KiB body,
4MiB response/512receipt/64connection and independent lifetime bounds. A nested
hold still fails the existing one-holder admission. Add meaningful host regressions
for successful same-connection form dispatch, no third request processing and
malformed follow-up retirement. Existing EOF/release/wrong nonce/resource/body
controls stay mandatory. Keep the failing frozen repro and check the same harness
against corrected classes before another actual forms method. Also make the
existing navigation test helper fail promptly on a new exact page's real FAILED
outcome, retaining its actual localized summary/status rather than waiting120s;
this cannot make a failing navigation pass or replay it. Main risks are accidentally
unbounded reuse or hiding the original refusal; strict two-request/adverse tests
and unchanged Android assertions distinguish them. No production behavior/spec
change or new architecture is selected.

### Corrected fixture host controls pass; next exact forms35 discriminator

`.scratch/p053-fixture-keepalive-host-1/checkpoint.json` records all12 fixture JVM
methods passing, including the new sequential same-connection form GET, refusal
to consume a third queued request, and malformed follow-up with original holder
retirement. The identical finite standalone harness that failed the preserved
run31 classes now passes corrected classes and emits the actual form response/
receipt. All selected source copies remained fixed. These are actual parser/
stream controls with no sockets/router/Android; they do not close the forms gate.

The bounded accessible host journal for the Library interruption contains no
matching crash/OOM/GPU/suspend attribution for original emulator171396; the local
coredumpctl utility is unavailable. Preserve the actual GL-context errors/ADB
offline and avoid inventing a cause or changing GPU/memory guards. API30 Library
full13 remains open. Original ordinary artifact restoration did succeed.

Next run the separate new forms35 exact method with the corrected endpoint,
unchanged actual touch/consent/DROP/two-STEP/original-body/no-adapter checks and
original Stop/identity barriers. Fresh boot/memory/disk/GPU/empty-ADB admission,
clean diagnostic build/JVM/lint and frozen source/APKs precede runtime. Require
one exact native-body digest receipt plus original Android assertions and full
original process retirement; no green host check can substitute for those. This
is a discriminating fixture correction, not an unchanged replay of forms31 or
an automatic bootstrap retry. No production client change was made.

### Forms35 stopped at clock prerequisite; shared-idle assertion reassessment

`.scratch/p053-owned-debugger-api30-35/checkpoint.json` preserves exact86.435s
failure at held_original_clock_observation before body release or any form GET.
All1553 inputs/APKs, JVM1235/lint/build and actual30/x64/4KiB/WebView83 cell were
reconciled; original peer/emulator/scope retired, ADB empty. The compound assertion
required both idle and active values to decrease over2200ms and logged neither.
It does not establish which comparison failed, transport expiry, a frozen clock,
or a failure of the later corrected keep-alive path. That host correction remains
independently proved; Android forms remains open.

Reassess the assertion against the approved B-12 text: other traffic can refresh
shared connection inactivity. Existing actualRefreshMayExtendIdleWhileActiveOriginRemainsFixed
JVM coverage explicitly permits that transition. Requiring every pair of worker
snapshots to have decreasing idle time contradicts this contract and can reject
legitimate transport progress. Keep fresh CONNECTION observation, exact original
incarnation, one send and same paused request mandatory. Record all actual before/
after intervals before assertions; require independently decreasing positive active
and session times, plus positive idle<=60000. Do not demand monotonic idle across
new worker receipts or infer that run35 specifically refreshed idle. The separate
actual expiry34 still proves final15s idle warning, exact worker-row disappearance,
explicit failed STEP/no replay and original disposal; stale timing is not expiry.
No production time/limit/route/control changes, nominal timeout substitution or
retry are made. This correction narrows an invalid test premise while keeping
its running-clock claim enforceable and making a real active/session failure
observable. Next perform the already planned distinct API36 current Library13
ordinary restoration/checks before another I2P allocation; preserve API30's
interrupted partial matrix and all graphics/ADB observations.

### Current API36 Library/Raw13 pass with original observer recovery

`.scratch/p053-library-current-api36-1/recovered-checkpoint.json` admits all13
original methods, zero failures/errors/skips, actual36/x86_64/64bit/4KiB/ranchu
per-method receipts and WebView133.0.6943.137. Includes exact kept Raw/source labels
across cold locales/reload; saved HTTP resources without online lease; Raw I2P
child with original reader retirement and explicit same-byte recovery; ordinary
Links/confirmation/cancellation; recreation/Keep/reopen/Delete; full/asymmetric
JPEG/four-million-pixel final previews; bounded provider cancellation/refusals
and four locales. Clean ordinary assembly/JVM1235/lint/actual diagnostic exclusion,
all1553 source inputs/APKs unchanged and original process/scope retirement were
reconciled. This is current ordinary preservation, not real I2P capture or DNS
containment, and does not replace API30's interrupted two-of13 matrix.

Preserve the initial observer error: it required the qemu executable immediately
after emulator.pid publication, before exec finished. The original wrapper exited1.
Read-only host inspection positively found the same scope/runner and actual qemu
PID184260/start1390958 alive; no duplicate launch/rebuild/source mutation occurred.
A separate finite observer then followed those exact identities, retained actual
original XML/source/APKs and required all13 methods/cell receipts, runner terminal
Result0, original identities gone, scope inactive/empty and ADB empty before
admission. The original observer exit is not rewritten as success. A late bounded
read-only logcat request timed out near terminal cleanup; it did not restart or
change the job, and complete original runner-collected logs supplied the evidence.

Next perform the already planned exact owned API36 debugger Stop32 cell with
fresh unchanged8192MiB/disk/GPU/empty-ADB guards and original source/APK freeze.
Its current helper keeps shared-idle refresh legal while separately enforcing
running active/session walls and recording actual values. Original Stop/native/
client/request retirement, controls, exact one original main send and identity/
naming preservation remain mandatory. Forms/resources/screen and current live
archive composition still remain open; no production change is included here.

### API36 Stop32 guard refusal; next ordinary current quarantined-clear case

Stop32 preflight refused before build/emulator/peer: actual7965MiB available,
unchanged8192MiB required, empty ADB/heavy scopes,11,702,632,448bytes free. Preserve
`.scratch/p053-owned-debugger-api36-32-preflight.json`; no actual Stop32 result
exists. Continue independent work under the already documented ordinary6144MiB
profile, without changing the owned dual-router guard or requesting another
resource release while useful local gates remain.

Recheck exact ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay
on the owned API36 guest. This existing closed singleton runner exception supplies
purlTerminalProxyTrial and excludes other isolated probes. Preserve actual failed
clear/quarantine, late callback refusal, no child/start/request and explicit
same-byte recovery/recreation assertions. Add only an actual cell log after its
existing SDK/hardware/ABI/page guards. Source/APKs/exact one-method XML, current
ordinary build/JVM/lint/exclusion and original retirement remain required. Since
the preceding current Library run already cleaned diagnostic outputs and proved
ordinary APK exclusion, use a normal incremental ordinary build, then inspect
actual APK exclusion again. No router/bootstrap, phone or new architecture.

Correct the ignored local observation wrapper's pre-exec race: capture the initial
owned PID/start ticks in its exact cgroup, wait at most10s for that same process to
exec qemu, and refuse a replaced PID/incarnation. Do not treat executable transition
as death, admit a foreign process, relax actual-cell admission or duplicate a run.
This is evidence capture, not production or repository runner behavior.

### Current API36 quarantined-clear singleton passes

`.scratch/p053-quarantine-current-api36-1/checkpoint.json` records the exact
failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay method PASS, with actual
SDK36/x86_64/64bit/4KiB/ranchu guard receipt, current source/APKs, ordinary assembly/
JVM1235/lint/actual diagnostic exclusion and original emulator/wrapper/scope
retirement plus empty ADB. Actual failed clear remains quarantined, no child/Start/
request occurs, late original callback cannot replay, and explicit same-byte local
recovery/recreation passes. No router/bootstrap or DNS-containment claim follows.
The bounded same-PID exec observation completed normally; it did not admit another
process. This closes the affected current failed-clear composition separately from
current real I2P capture/child evidence, which still remains open.

After this independent current case, recheck fresh admission for a new unique
API36 Stop37 output. Preserve Stop32's original7965/8192 guard refusal and do not
overwrite or convert it into runtime evidence. All original owned-debugger8192MiB,
10GiB, GPU/boot/empty-ADB/retirement and source/APK constraints remain unchanged.

### API36 Stop37: real connect prerequisite refused before TLS

`.scratch/p053-owned-debugger-api36-37/checkpoint.json` preserves exact86.795s
failure at two_steps_to_original_response. Actual call observation: one original
Call, one connect, age30107ms, SocketTimeoutException, zero TLS starts/acquisitions/
request or response events. The host supplied incoming_leases_ready but no I2P
stream/TLS receipt. Ready local incoming leases are not proof of Android-to-host
public I2P delivery. No held response, clock interval, RUN/body or Stop assertion
was reached, so API36 Stop remains open. This is not evidence of an application
crash or a reason to extend production connect limits. Source1553/APKs, JVM1235/
assembly/lint and actual36/x64/4KiB cell were reconciled; original worker failure
teardown/host peer/emulator/scope retired and ADB empty. Preserve the exact failed
prerequisite rather than repeat the unchanged trial for a green result.

Current source audit `.scratch/p053-adjacent-source-scope-audit-2.json` confirms the
older ordinary debugger13 pass predates changed ViewerRequestScope/I2pController,
four common string files and added I2pClientDisposals. Run its full existing13
ordinary methods against current inputs: actual WebView with bounded controlled
adapter, oldest STEP/DROP, RUN/debug-off, prompt/no-by-time send, already-sent
response feedback, reload/recreation/pause/close cancellation and archive network
refusal. Keep all existing assertions. Add only fixed actual cell facts in setup.
Clean diagnostic outputs first, then ordinary assembly/JVM/lint/actual APK DEX/
manifest/CA/assets exclusion; require exactly13 non-skipped named methods,
per-method actual SDK/ABI/page/provider facts and original emulator/scope retirement.
Use the ordinary6144MiB/no-owned-peer profile. Controlled adapters do not prove
native Tor/I2P delivery or DNS containment. Test-only cell logging changes no
routing/persistence/spec behavior. The source audit is not runtime proof; current
real I2P capture/child and remaining owned debugger cases still require evidence.

### Current API30 ordinary debugger13 passes; affected minimum-cell Raw plan

`.scratch/p053-debugger-current-api30-1/checkpoint.json` admits all13 existing
ordinary debugger methods, zero failures/errors/skips, actual30/x86_64/64bit/4KiB/
ranchu per-method facts and WebView83. Current clean ordinary assembly/JVM1235/
lint/actual diagnostic exclusion, all1553 source inputs/APKs and original emulator/
wrapper/scope retirement plus empty ADB are reconciled. This covers actual WebView
with controlled adapter: oldest STEP/DROP, RUN/debug-off, no action by elapsed time,
response-side already-sent feedback, reload/recreation/pause/close cancellation and
archive resource refusal. It is not real I2P or native Tor circuit evidence.

The unchanged Library Activity/Session core and older API30 full13 results retain
their pixel/selection/provider scope. Current API36 all13 is complete. Current
API30 interrupted after2/13 with empty failure and offline/host GL errors; preserve
it and do not call it a full suite pass. Hash audit identifies shared WebActivity/
ViewerRequestScope/RequestDebugger/native broker/I2P ownership and I2P/debug UI
changes, while Library core/labels/projection/parser remain identical to the older
minimum-cell full suite. Thus revalidate the affected minimum-cell Raw boundaries
using two existing exact methods: rawSourceLabelsComeFromExactKeptBytesAcrossColdLocalesAndReload
and rawI2pLinkRetiresOriginalReaderAndRequiresExplicitLocalRecovery. The first
checks actual kept bytes, unknown/declared host categories, cold locale changes and
Reload; the second checks the actual original Raw reader/renderer, explicit
I2P-child confirmation and same-byte recovery. Retain every original assertion,
normal single-method runner selection, actual cell receipt, source/APK freeze,
ordinary build/JVM/lint/exclusion and original retirement. No new annotation,
generic runner override, replacement test or bootstrap is introduced. Run them
as separate existing --full singleton selections, each after original retirement,
with ordinary6144MiB policy. Reuse source-matched unaffected older pixel evidence
and the complete current API36 suite honestly; these two methods cannot turn the
interrupted current API30 full13 into a pass or prove online I2P capture/DNS.

### Both current minimum-cell Raw boundary methods pass

Ignored `.scratch/p053-raw-current-labels-api30-1/checkpoint.json` and
`.scratch/p053-raw-current-child-api30-1/checkpoint.json` each admit their exact
existing method with zero failures/errors/skips, actual30/x64/64bit/4KiB/ranchu
facts, current source/APKs, ordinary JVM1235/assembly/lint/actual diagnostic
exclusion and original emulator/wrapper/scope retirement plus empty ADB. Actual
kept bytes/source labels across all four cold locales/Reload and actual Raw I2P
child original-reader retirement/explicit same-byte recovery pass. They start no
I2P engine/bootstrap. These complement the current complete API36 Library13 and
source-matched older unaffected API30 pixel/selection/provider coverage; API30's
interrupted current full13 remains partial, not retrospectively passed.

Next revalidate the exact existing --i2p-archive two-method matrix on owned API30.
Use its documented ordinary2GiB/two-vCPU read-only guest and6144MiB/no-host-peer
profile, with unchanged original5G/6G/swap512M/CPU300% caps, expected actualSDK30/
x64/4KiB and WebView83. This is not the8192MiB owned dual-router debugger profile.
Current ordinary artifacts were already clean-restored/excluded, so use normal
incremental assembly/JVM/lint and inspect actual APK exclusion again. Freeze all
source/APKs and retain exact original process identities before runtime. The
existing20minute device ceiling fits a35minute capped outer scope including build/
boot/cleanup; no production/session/lookup/connect limit changes. No new source
set, dependency, resolver, endpoint, engine or test selection is introduced.

Require both exact names, no skips/errors/failures, the two actual cell JSON
receipts and original sealed_export_after_retirement/offline_roundtrip/
actual_child_stop_local_recovery receipts with their real counts/byte/category/
no-replay and original-reader/source-deletion facts. Preserve real Start/Load,
actual WebView MHT capture once, sealed original export after background worker/
Binder/kernel/native retirement, offline exact bytes/source category without new
preparation, and actual confirmed parent destruction/reader/native clearance before
I2P child Start/Load/Stop/explicit same-byte local recovery. Original identities/
trusted names and app data remain preserved. The held picker is controlled lifecycle
coverage, not real DocumentsUI/all-provider/DNS-containment evidence. No fake ready,
replacement document/client/router or manufactured retirement marker is acceptable.

### Archive-current1 invocation guard refusal before any emulator

`.scratch/p053-i2p-archive-current-api30-1/checkpoint.json` preserves the invalid
explicit PURL_TEST_READ_ONLY=1 invocation. The normal runner allows that flag only
for focused --full/--release; the built-in --i2p-archive mode supplies its own
-read-only. Ordinary build/JVM/lint/exclusion and frozen inputs/APKs passed, but
runner refused before boot/preparation/network/method execution. Original wrapper/
scope retired and ADB is empty. No Android result is claimed and no unchanged
network trial was replayed.

Correct only the ignored launch/run wrapper: omit the ordinary-focused flag for
this existing built-in mode, retain owned AVD/expected SDK and ordinary resource
caps, and positively capture the actual original qemu argv containing -read-only,
2cores/2048MiB/host GPU before admitting its process identity. Keep the first
refusal untouched and use a fresh archive-current2 directory. All exact XML,
cell/event/source/APK/retirement controls remain unchanged; no repository runner,
product policy or test assertion changes.

### Archive-current2 disk admission refusal; user freed space

The corrected invocation then refused its preflight before output directory/build/
emulator:10,709,233,664bytes free versus10GiB (10,737,418,240bytes), with8264MiB
RAM and empty ADB/heavy scopes. Preserve
`.scratch/p053-i2p-archive-current-api30-2-preflight.json`. Read-only audits of
SHA/metadata-identical public vendor snapshot duplicates made no filesystem
mutations. The user subsequently freed space. Recheck the same unchanged guards
and launch a fresh current3 output with the already corrected built-in read-only
profile; do not overwrite either preceding refusal or lower a guard.

### Current archive API30: capture passes; child page prerequisite fails

`.scratch/p053-i2p-archive-current-api30-3/checkpoint.json` reconciles both exact
methods, all1553 source inputs/APKs,1235 JVM tests/build/lint/ordinary diagnostic
exclusion and original emulator/wrapper/scope retirement with empty ADB. The
capture method passes77.343s: actual real-page native capture,98362 sealed bytes,
export after original retirement, exact offline roundtrip/source category and no
new router/scripts/online load. This revalidates current capture, not all-child
acceptance. The child method fails74.925s after explicit Start/Load at the real
public I2P page with localized generic HTTP-processing failure. Both actual cells
are30/x64/64-bit/4KiB/WebView83.0.4103.106. Parent retirement/entry/readiness reached;
the subsequent child Stop/local-recovery success event is absent. Existing logs
provide no original Call/connect/TLS cause, so do not attribute this to an app
crash, timer, remote host or transport regression. Preserve the failure and older
source-scoped child pass; no unchanged retry or production timeout change follows.

The next distinct discriminator is exact native forms38 on API30, using the
already documented/corrected shared-connection fixture and running-clock assertion.
It preserves actual consent, unsent DROP, two original pre-send STEP checkpoints,
exact native POST/body digest/no-adapter-response, Stop and original identity
barriers. The host12 controls prove only bounded server stream behavior; actual
Android form delivery remains required. Fresh8192MiB/10GiB/empty-ADB/GPU admission,
clean diagnostic build/JVM/lint, fixed source/APKs and original peer/emulator/scope
retirement are mandatory. Do not replay failed public child navigation or infer
forms from the capture pass. Remaining resources/screen/API36 Stop are distinct.

### Current native forms38 pass; next resources39 and child observation plan

`.scratch/p053-owned-debugger-api30-38/checkpoint.json` passes the exact native-form
method92.234s on30/x64/64-bit/4KiB/WebView83. Actual consent, unsent DROP, two
original pre-send STEPs and exactly one37-byte native POST/body digest/no adapter
POST response all pass, followed by original retirement/identity preservation.
The host receipt independently matches the exact body; it is not a transport ACK.
Actual held clocks idle58886->57721/active896514->894313/session1794854->1792653
remain running. All1553 inputs/APKs,1235 JVM/build/lint and original host peer/
emulator/scope retirement reconcile with empty ADB. Old forms31/35 failures remain
preserved; corrected endpoint behavior and the amended shared-idle premise now
have positive actual Android evidence. Current artifacts remain diagnostic.

The ignored current-production-source audit independently compares all334 main
inputs plus new-path membership against Stop13/capacity26/network27/expiry34:
zero changed or added main paths. This supports their original runtime scope,
not a new runtime/other-cell claim. Next exact resources39 retains actual native
subresource creation, original immutable epochs, targeted DROP, off/on survivor
continuation/no repause/no main replay, final body and Stop. Fresh8192MiB/10GiB/
empty-ADB/GPU admission and frozen source/APKs/original retirement stay mandatory.

For the separate current archive-child failure, add only an original-Call observer
to the existing child test before explicit Load. Its route/client still owns the
same pool, protocols, listener factory and timers; the observer is the existing
bounded16-call I2pDebuggerCallObservation, attached through one test-only application
interceptor. Record capped class-name/phase/count observations before original
assertion failure/timeout teardown, with no URL/name/message/identity/payload.
Use a separate test log tag, preserving exactly five functional archive events and
all parent retirement/Start/Load/Stop/recovery assertions. Production timer changes
and unchanged blind replays cannot distinguish the cause and are rejected. Main
risk is observer interference or disclosures: assert identical original pool,
protocols and listener factory; retain the original exception and assertions. This
is no transport/authority replacement or success receipt. The next archive trial
must still pass its original exact matrix and original cleanup; preserve mixed3.

### Resources39 pre-emulator guard refusal; bounded post-build headroom admission

`.scratch/p053-owned-debugger-api30-39/checkpoint.json` records successful diagnostic
build/1235 JVM/lint and observer compilation, then runner refusal at6605MiB against
8192MiB before healthy boot, peer or instrumentation. No emulator/host identity
was created. All1553 inputs/APKs match; original wrapper/scope retired, ADB empty.
This is no resource/epoch test failure or pass. Host memory subsequently recovered
to10197MiB without terminating user apps or changing guards. No sample of original
build children at the refusal was retained, so do not attribute it conclusively to
Gradle shutdown or external work.

The harness currently checks host headroom before build, then immediately starts
the normal runner after a clean build. A finite observation-only wait before this
handoff can admit recovered headroom without ever retrying an emulator or Android
method. Add at most30s/32 samples of actual MemAvailable to the owned diagnostic
harness, retaining8192MiB and every normal runner guard. Record actual samples;
continue only at the unchanged floor, otherwise fail with no guest/peer. No memory
allocation, cache dropping, process termination, guard lowering, spinning beyond
the outer trial deadline or runtime replay. The risk is hiding an indefinite wait;
finite sampling/explicit receipt and final existing runner guard prevent that.
Compare retaining immediate refusal (safe but wasteful after transient recovery)
with a bounded pre-guest observation (selected). Validate syntax and inspect the
receipt plus the next separately named resources42 invocation, keeping39 immutable.
Screen40 and other cases remain unexecuted. No product/spec/architecture change.

### Resources42 reaches native epochs/DROP; switch-click assertion reassessment

`.scratch/p053-owned-debugger-api30-42/checkpoint.json` preserves exact101.443s
failure at native_subresource_epochs_drop_off_on, line819's compound switch
assertions. Real main TLS/headers, running clocks, original body release, two
native stylesheet pauses/same epoch, exact first-work pre-send Call and targeted
DROP/original disposal/one remaining pause all reached. Host receipt confirms
300-byte original body; no stylesheet response/completed off-on or Stop acceptance
is claimed. All1553 inputs/APKs,1235 JVM/build/lint, actual30/x64/4KiB/WebView83 and
original peer/emulator/scope retirement reconcile; ADB empty. The post-build
observation admitted9960MiB, normal runner independently admitted9927MiB with the
unchanged8192 floor. It did not exercise the wait's low-memory branch. Original
host snapshot had empty cmdline; a separate same-PID/start-tick/boot/namespace/live
Java25 executable/exact-cgroup observation independently confirms original ownership.

Line819 combines initial checked-state, performClick's boolean return, and final
unchecked-state; raw failure does not identify which one failed. However, local
primary SDK CompoundButton.performClick toggles, then returns View.performClick's
click-listener handling result. Production WebActivity installs a checked-change
listener, not an OnClickListener. Thus requiring true is an invalid switch-success
premise: checked-state change is authoritative. The existing same-class click
helper already handles CompoundButton specially and verifies shown/enabled/clickable
and visible layout before dispatch. Reuse it for off and on in separate bounded UI
actions, retaining explicit initial/on/off checked-state assertions, new epoch,
original admission, survivor/no-repause/no-main-replay and all Stop/disposal checks.
Give state assertions specific messages. Do not add a production click listener,
change epoch controls, synthesize network success or widen the8s network gate.

Alternatives are keeping an invalid generic View return assertion, removing state
checks (rejected), or using the existing state-aware switch control (selected).
Risk is losing evidence of a real initial-state or epoch defect: keep each state
assertion and all original epoch/continuation assertions. Compile/JVM/lint through
a separately named exact resources44/API30 run; then original retirement/cell/
source/APK evidence. Preserve42 and guard-only39. This is a test-premise correction,
not a claim that42 proved its precise failing boolean or product correctness.

### Corrected resources44 blocked at authenticated bootstrap429

`.scratch/p053-owned-debugger-api30-44/checkpoint.json` preserves exact2.950s
failure before original ready/paused request: PROCESS_LOST with observed authenticated
https-status-429. The corrected switch path is not reached. Host incoming lease
readiness is independent and cannot establish Android bootstrap success. All1553
inputs/APKs,1235 JVM/build/lint and original peer/emulator/scope retirement reconcile
with empty ADB. Post-build admission10228MiB passed. No production or test-limit
change follows, and this is no resource/epoch correction pass. Preserve42's reached
partial path and44's distinct failed prerequisite.

Current counted production bootstrap deliberately refuses a non200 status before
reading remaining headers/body, so the actual Android attempt retained no
Retry-After value. This is expected fail-closed behavior, not an instruction to
retry. To distinguish a currently refused public endpoint from absent evidence,
perform at most one host-only normal-TLS exact-source HTTP request to the already
pinned bootstrap URI, retaining bounded numeric status/Date/Retry-After/public
certificate digest only, no body/redirect/retry, URL changes or private content.
This cannot prove Android readiness or diagnose server policy from a200. A429
may carry a concrete wait instruction; absent that, do not invent a cooldown.
No automatic repeated probe, provider switching, bootstrap fallback/cache bypass,
user-VPN change or weaker signed/freshness verification is selected. Remaining
screen/resource/API36/child actual gates stay open; ordinary source/evidence work
can proceed without repeated guest startup while this prerequisite is investigated.

### Pinned host429/Retry-After521; ordinary API36 debugger during cooldown

The single `.scratch/p053-pinned-bootstrap-status-2/checkpoint.json` host request
returned authenticated429 with Date2026-10-20T12:51:53Z and Retry-After521. Do not
make another pinned bootstrap request before13:00:34Z (15:00:34 Prague); this
interval does not promise the next request will succeed. Exact current request/
source hashes and public certificate digest are retained; no body/redirect/retry.
The production refusal preserves its current policy and no automatic retry.

Use this interval for the separately selected current ordinary API36 full13
RequestDebuggerDeviceTest class. Its controlled adapters/owned fixtures make no
I2P bootstrap; this checks the additional WebView/provider's adjacent controls,
recreation/cancellation/response behavior. Reuse the existing closed --full class
selection, documented6144MiB/3GiB-four-vCPU guest profile, capped scope and GPUhost.
Clean ordinary restoration/JVM/lint and actual diagnostic DEX/CA/assets/manifest
exclusion precede runtime. Freeze original source/APKs; require all13/no skips,
actual36/x64/64-bit/4KiB/provider receipt and original emulator/wrapper/scope
retirement. This is not real Tor/I2P routing or a substitute for missing I2P
resources/screen/API36/child checks. Preserve current30 debugger13 separately.

### Current ordinary debugger API36 all13 pass; next actual screen-off

`.scratch/p053-debugger-current-api36-1/checkpoint.json` passes all13 exact ordinary
RequestDebuggerDeviceTest methods with no failures/errors/skips. Actual36/x64/
64-bit/4KiB/ranchu/WebView133.0.6943.137 receipts,1553 frozen inputs/APKs and original
emulator/wrapper/scope retirement reconcile with empty ADB. Fresh clean ordinary
restoration/build/JVM1235/lint and actual diagnostic DEX/CA/assets/manifest exclusion
pass. Main APK is byte-identical to current archive3/capture positive; test APK
contains current child Call observer and switch-state correction, whose I2P paths
are not exercised here. Current ordinary30 debugger13 remains separately passed.
These establish controlled-adapter/native-WebView adjacent behavior, not real Tor/
I2P transport, DNS protection or the unexecuted corrected resource case.

After the authenticated server interval ends at13:00:34Z, execute the separately
planned screen40 exact native-TLS case on owned API30. Enforce that not-before time
in the ignored launcher before any new trial. Preserve a successful original held
body/real clocks/one send, explicit fresh unsent pause, actual screen-off event,
LOCKED/BACKGROUND cause, exact original Binder/kernel/writer/native/client/debugger
retirement, wake/no automatic Start or Load/replay and identity/names. Keep normal
8192MiB/10GiB/GPU/empty-ADB/capped scope and source/APK freeze. The existing earlier
screen28 failed bootstrap and never reached the event; no acceptance was inferred.
Server interval expiry allows this one explicit trial, not automatic repeated
bootstrap probes or retries, and promises no readiness. Resource44's429 and42's
partial switch assertion remain preserved; resources/API36-I2P/current child stay
open independently. No production code/spec change is made.

### Screen40 again bootstrap429; reuse existing host-only public peer-cache branch

`.scratch/p053-owned-debugger-api30-40/checkpoint.json` preserves exact3.023s
failure at original_start_and_ready/https-status-429 before screen-off. Its launch
honored the server's13:00:34Z not-before time. Source1553/APKs/JVM1235/build/lint and
original peer/emulator/scope retirement reconcile, ADB empty. Actual screen event
and corrected resource off/on remain unexecuted; no runtime retry is inferred.

The host fixture and Android each prepare an independent real router and can both
request the same pinned bootstrap. Two requests may contribute to rate limiting;
this causal contribution is plausible, not proved by two429s. Existing fixture
serve already skips its own bootstrap when its real initialized netDb contains
at least20 routers. Preserve that exact policy and use this existing branch for
the test server, while Android still performs the full original counted HTTPS/
signature/freshness bootstrap and normal Start/Load. No production cache, provider
switch, fake route, new I2P network, resolver, library fork or transport limit.

Snapshot only public routerInfo files from the exact retired passing forms38 host
router:61 files/60509 bytes, largest1372 bytes at audit. Preserve its original data.
Create a separate immutable ignored manifest/hash copy, never identity/private keys,
CA, names, config or application storage. Optional explicit harness cache input
must be inside owned scratch, canonical/no symlinks, exact version/files metadata,
20..256 admitted public relative filenames, <=64KiB each/1MiB aggregate and exact
SHA256 before any staging; refuse foreign names, tampering, existing target or
partial authority. Copy to the freshly prepared host fixture only, before its
process starts, and retain exact staged input hashes. Marker requires the real
I2P library's initialized netDb count>=20 or host startup refuses before a fresh
bootstrap; log that actual count and fetch decision. Marker cannot grant readiness
or substitute for actual incoming lease/TLS/HTTP evidence. No fallback to download
when the selected cache is unusable. Original15min/64connections/512receipts/body/
traffic bounds remain. This is host fixture input reuse, not Android bootstrap
coverage, a product architecture change or evidence of fresher signed seed bytes.

Compare waiting/continuing duplicate fresh server fetches (still subject to public
limits), changing production bootstrap (unjustified), and using the fixture's
already-supported initialized public cache (selected). Main risks are copying
private state, tampered/unbounded inputs or hiding insufficient peers: strict
metadata/path/hash/byte bounds, atomic prevalidation and actual library count
refusal distinguish them. Add focused real-filesystem Python controls for valid
staging, private-name/symlink/hash/count/byte/target refusal; compile the host fixture
and preserve its original JVM controls. Then select one distinct actual original
case with unchanged Android assertions and original retirement. Keep all429s and
partial42; no green host test closes any Android gate.

### Host public-cache controls/load accepted; one exact resources45 next

Ten filesystem tests pass exact copies/private-name/hash/symlink/count/per-file/
aggregate/target/duplicate refusal. Original12 host fixture JVM controls also pass.
`.scratch/p053-host-peer-cache-component-2/recovered-checkpoint.json` records the
real original I2P library loading53 peers and pinnedFetch=false from61 staged
public records. Its supervisor initially watched serve.log, but Router redirects
stdout into its original host/router/wrapper.log. The supervisor timed out60s,
stopped/waited its child and exited1; that failure remains. The narrow actual
initialized-count/no-fetch witness is recovered from the same original log, with
source hashes and original PID/start-ticks/boot/namespace/scope retirement, without
restart. It proves no incoming lease/TLS endpoint or Android result. Component1
stopped before compilation/network because its ignored inventory included
classpath.txt as a numbered dependency; component2 corrected that inventory.

Select exact resources45/API30 with the frozen public snapshot2 as the host-only
input and its recorded manifest hash. Require real initialized peers>=20 and no
host bootstrap fetch; unusable selected cache refuses, with no download fallback.
Keep Android bootstrap, normal source-built original peer, original incoming lease/
TLS/page, all corrected state/epoch/native stylesheet/drop/off-on/no-repause/no-replay/
Stop checks and original source/APK/actor retirement. Fresh8192MiB/10GiB/GPU/empty
ADB/capped admission remains. Host cache validation is no Android acceptance;
429s and42's partial failure remain preserved. No production source changed.

### Actual minimum-cell resources45 passes with original host-cache input

`.scratch/p053-owned-debugger-api30-45/checkpoint.json` passes exact81.037s
ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay on30/x64/64-bit/
4KiB/WebView83. Both actual native stylesheet admissions share the original epoch;
selected pre-send DROP disposes only its original Call, off/on creates a new epoch,
and the original survivor keeps its admission and completes exactly one stylesheet
response without a new pause or main replay. Original main body/TLS/worker clocks,
explicit Stop/COMPLETE authenticated retirement, all debugger disposal/zero capacity
and identity/naming preservation pass. The independent original host receipt
matches exactly stylesheet_b; it cannot alone establish Android acceptance.

All1554 frozen source inputs/APKs,1235 JVM/build/lint and original host peer/emulator/
scope retirement reconcile; ADB empty. The extra source is the new host-cache
filesystem test. host-peer-cache-verification.json ties staged61/60509 bytes to
component2's exact manifest and unchanged snapshot; the actual original library
loaded53 peers/pinnedFetch=false. Android bootstrap and real route remain the
unchanged production path. Preserve earlier42/44 failures and component observer
timeout; they are not converted to passes. Current artifacts remain diagnostic.

Next use distinct screen46 with the same explicit bounded host-only cache, fresh
8192MiB/10GiB/empty-ADB/GPU/capped admission and full source/APK freeze. Require
actual screen-off of the original unsent paused work, original LOCKED/BACKGROUND
retirement proofs, wake/no automatic Start/Load/replay and original identity/names.
The prepared launcher requires original45 retirement before starting;46 is not an
unchanged replay of40's failed bootstrap. Keep every existing assertion/time bound.
After that, distinct API36 resource/explicitStop47 and current archive-child
Call-discriminator/retirement remain required. No shipping changes are introduced.

### Screen46 bootstrap429 despite host cache; current scheduling evidence

`.scratch/p053-owned-debugger-api30-46/checkpoint.json` preserves exact2.930s
failure at original_start_and_ready/https-status-429. Actual screen-off and its
retirement assertions were not reached. Original host wrapper reports53 initialized
peers/pinnedFetch=false, so duplicate host reseeding is not the whole rate-limit
explanation. All1554 inputs/APKs/JVM1235/build/lint and original host/emulator/scope
retirement reconcile with empty ADB. Keep resource45's positive result separately.

Source inspection confirms production already reuses fresh signed NTCP2 peers
for an enrolled state (I2pRouterRuntime.reusablePeers), with network/signature/
24h freshness/future/self checks; no new production cache is needed or selected.
The test cells are cold disposable data copies. A normal returning-user baseline
would also require handling AGP's post-test app uninstall and non-replacement
install, even with its existing stable leaveApksInstalledAfterRun option. Do not
inject an enrollment/identity, change read-only diagnostic guards, copy private
application data or add a new baseline setup protocol to bypass this prerequisite.
No AVD definition/userdata was changed, backed up, replaced or deleted in this
audit; only public host cache inputs were copied in the earlier selected fixture.

The prior Retry-After was honored but is no longer current server guidance.
Make one separately recorded exact-source host status/header observation after46's
new refusal, under an absolute45s command/30s request bound, normal TLS, capped16KiB
headers, no body retention/redirect/HTTP retry. Retain numeric status/Date/Retry-After/
public cert and source/request digests only. This is a diagnostic scheduling
observation, not a leak test or Android readiness proof. Honor its actual not-before
if present; do not invent a provider cooldown or start a guest repeatedly to probe
it. Current API36 resource/Stop47, actual screen and archive-child remain open.

### Current host200; finite diagnostic spacing, no provider-limit inference

`.scratch/p053-pinned-bootstrap-status-3/checkpoint.json` records one source-pinned
normal-TLS host200 at server Date13:39:06Z with no Retry-After, under the declared
absolute command/request/header bounds. It is no Android readiness proof and can
itself consume provider capacity. Stop status probes. Choose a conservative
15-minute diagnostic scheduling gap from this observed request before the next
cold trial (not before13:54:06Z). This is a local traffic-reduction margin, not an
inferred provider quota, guaranteed recovery or production retry timer. Each test
still performs one explicit normal Start and retains any failure.

Schedule one distinct current API36 resource/explicitStop47 after that margin,
with the existing bounded host public-cache input, actual36/x64/4KiB/provider,
unchanged8192MiB/10GiB/3GiB-four-vCPU/caps/GPU/empty-ADB guards, original source/APK
freeze and full original retirement. Its launcher must require original46 retired
and validate component2/cache manifest. This additional provider case retains
native subresource epochs/targeted DROP/off-on/no-repause/no-main-replay and explicit
Stop/COMPLETE/zero logical capacity/identity proofs. It is not a retry loop for37's
connect failure or46's bootstrap failure. Preserve actual API30 resources45 and
all failed prerequisites. During the finite prelaunch wait, do only document/
source consistency work; create no emulator, peer or HTTP probe. At launch recheck
all guards; elapsed time grants no readiness. The scheduled process is one concrete
owned trial, not an automation or a product restart.

### Precompletion consistency and evidence inventory during finite wait

`.scratch/p053-precompletion-consistency-1.json` records a brief source/document
consistency check, not the final implementer correction or independent review.
All334 production main inputs match Stop13, with no added main paths; schema/model
sources and staging are unchanged. The three new resource files contain1/9/16 keys
with identical key/format-placeholder sets and nonempty values across all four
locales. Architecture/agent-guide stale pending statements were corrected to
current scoped presentation, capture-vs-child, Library36-vs-interrupted30, failed-clear
quarantine and debugger results. No spec or product behavior was changed.

`.scratch/p053-acceptance-inventory-2.json` inventories15 selected packets/56 actual
method outcomes, including the mixed current archive result. Exact raw XML hashes,
method/class names, preserved checkpoint statuses and current production/test
source relationships are recorded. Fourteen packets have exact current334 main
inputs; Direct live's earlier packet has333, with only the known I2P controller,
new I2pClientDisposals and four-locale I2P string deltas. This source audit is not
new runtime evidence, blanket preservation acceptance or a reason to hide changed
test snapshots. The inventory does not replace reading actual assertions and actor/
artifact evidence. Actual screen/API36-I2P/current child and final correction/full
fresh Astra review/local integration remain explicitly open.

### API36 resources47 refused bootstrap503; reassess cold-only fixture setup

`.scratch/p053-owned-debugger-api36-47/checkpoint.json` preserves exact3.092s
failure at original_start_and_ready/https-status-503, before resource controls.
The actual launch honored the15min local scheduling margin; host53 peers/no fresh
host fetch also held. All1554 inputs/APKs/JVM1235/build/lint and original peer/
emulator/scope retirement reconcile with empty ADB. Spacing and removing duplicate
host downloads did not establish cold Android availability. Preserve Stop37's
connect failure, rate refusals40/44/46, current47 and positive resources45 separately.
Public operator reseed documentation still lists the service online; it supplies
no explanation of these exact refusals or reliable per-client quota. Do not claim
global outage, VPN causation or a fix from a host200.

Reassess the initial cold-only test setup using all results: actual Android30
bootstrap/routing/resources works in45, but each disposable guest loses ordinary
enrolled/cache state, and subsequent cold attempts can be refused. Existing
production already validates/reuses enrolled fresh signed NTCP2 peers; changing
its bootstrap architecture/endpoint/trust is unnecessary for the feature tests.
Prior baseline audit was deferred because of APK uninstall/non-replacement install.
Exact installed AGP9.4.1/test-engine1.0.1 bytecode now establishes standard engine
configuration keys android-test.apk-install-options and android-test.uninstall-after-tests,
with ordinary empty options/true defaults. The stable leave-installed AGP option
maps to the latter. This makes an isolated normal test dataset feasible without
changing runner selection, read-only diagnostic guards or application source.

Compare more unchanged cold trials/spacings (insufficient evidence so far), product
seed/cache/provider changes (not selected), and one normal owned returning-user
dataset (selected). Configure only the two standard engine keys (-r and false)
through an ignored isolated Gradle-home init, preserving existing Gradle properties/
init/caches. Inspect actual task inputs before runtime; no class/annotation/runner/
permission/signing/network override. Android still enforces package signatures;
no -d/-g/clear-data/wipe/root/phone. Clean ordinary assembly/JVM/lint/actual diagnostic
exclusion precede the existing full --i2p-browsing suite, unchanged selectors and
strict complete-matrix verifier. Capture actual APK identity/SDK/provider/kernel facts.

Before writable setup on a specifically owned P053 emulator, verify all original
actors/ADB retired, freeze/hash an untouched sparse copy of its complete original
AVD data/config under ignored storage and retain it. The existing ordinary mode
already supports writable owned execution; debugger/other diagnostic runs keep
-read-only. Let actual ordinary Start/confirmed enrollment/page/Stop/restart create
state; never inject identity, enrollment, private cache or altered peer validation.
A baseline requires the original real browsing method and full expected suite to
pass, source/APKs/current cell and original Stop/Binder/kernel/native retirement,
then exact emulator shutdown and preserved original backup. Later read-only tests
may upgrade the ordinary debug APK with standard -r while keeping existing data;
base userdata hashes must stay unchanged. This is normal returning-user test input,
not a new product bootstrap path or proof of every fresh provider request.

Risks: setup mutates only the owned fixture's normal app data; preserve before/after
copies and never erase a failed setup. If setup fails, retain its changed state
separately and restore from a verified copy of the untouched original before any
baseline use. Do not promote partial/failed suites or swap providers to green a
check. Source pin the isolated init and record actual engine inputs; verify only
those two installation keys differ, normal TLS/privacy/route/SDK/source/retirement
controls remain. First do a host configuration check, then one ordinary setup run.
Any failing contract/test premise still needs its own diagnosis; this does not
waive actual screen/API36-debugger/current archive-child or final review/integration.

### Actual connected-task dataset configuration passes; ordinary baseline preparation

`.scratch/p053-owned-dataset-config-2/checkpoint.json` confirms actual
DeviceProviderInstrumentTestTask installOptions[]->[-r], keepInstalledApks false->true,
uninstallIncompatibleApks stays false, and unchanged instrumentation arguments.
The earlier config1 prototype addressed the separate unused newer-engine map API;
it failed before any device/install/data mutation and is preserved. Exact installed
connected-task bytecode/public provider properties corrected that mapping. The
isolated configuration/global-settings links are ignored, source-pinned inputs;
ordinary project/global configuration remains unchanged. This is a host check,
not an APK/Android/data-retention acceptance result.

Proceed once with the full existing --i2p-browsing integration suite on the owned
API36 fixture using clean ordinary APKs and the existing3GiB/four-vCPU profile,
6144MiB/no-host-peer floor and unchanged5G/6G/512MiB/300% caps. Full exact suite/no
skip/foreign method must pass; no focused selector/annotation changes. Preserve a
verified untouched complete sparse AVD backup before writable setup. This ordinary
mode's writable data setup is existing behavior; later debugger diagnostics remain
read-only. Capture actual SDK/ABI/kernel/provider, source/APKs, connected-task audit,
original real browse/Stop/restart/identity/name preservation and original emulator/
scope retirement. Retain the normal prepared state only after all required checks;
otherwise preserve its failed state and restore the verified original before use.
Do not infer a passing baseline from a valid install configuration or partial suite.

### Ordinary baseline1 refused cache alias; canonical snapshot verification passes

Baseline1 verified an untouched22-entry complete AVD backup, then clean build
refused BC at verifyI2pVendor before any guest boot. Its frozen1554 sources and
original/backup data hashes remain unchanged; original scope retired. Actual BC
size7177698/SHA256fc50334d...317cd81 matches the pin. The mismatch was the strict
canonical-path check against a symlinked isolated Gradle cache. Keep that check
and all expected hashes unchanged. No data restoration is needed because the
original AVD was not written.

Use Gradle9.8.1's documented copied read-only dependency cache: snapshot modules-2,
exclude lock/gc files, keep it physically canonical/read-only and set
GRADLE_RO_DEP_CACHE, with an actual separate writable cache in the isolated home.
Do not point the read-only reader at the live installation cache or copy app data.
The offline vendor/config host check passed the complete unchanged I2P closure and
actual provider-task replace/keep settings using this arrangement; no emulator.
The first cache alias and unused-engine prototype failures remain recorded.

Proceed with unique ordinary baseline2, unchanged complete integration suite and
normal app setup, and another verified original AVD/data-definition copy. Keep
all ordinary build/exclusion, exact full matrix/no skips, SDK/provider/actor/source/
artifact and retirement requirements. Observe retained package/router-file presence
when the completed browsing result is available, without reading keys. Missing
observation or any suite failure cannot publish a verified reusable dataset.
Preserve changed failed data and the untouched original rather than erasing it.

### Ordinary baseline2: complete matrix failure and fixture reassessment

Baseline2 ran the unchanged full44-method integration matrix on actual API36/
x86_64/4KiB/WebView133, with clean ordinary APKs,1235 passing JVM checks and lint.
The real179.560-second I2P browse/Stop/same-identity restart method passed. Twelve
NativeFormForwardingTest methods failed; the complete suite is not accepted and
its ordinary dataset is not promoted. Original wrapper/emulator/scope retirement,
source/APK identity and empty ADB were checked. The entire unpromoted guest state
was preserved separately before restoring the hash-verified original AVD. The
retained-file observation read metadata only. No keys, identities or accepted names
were injected or discarded. Ignored baseline2 retains exact XML and failed state.

The production coordinator intentionally captures one process-lifetime controller.
Several older methods replace only TorController, leaving that coordinator bound
to the prior controller; the existing four owned-positive methods already avoid
this with exact inactive-coordinator capture/swap/drain/restore. Other failures
assert obsolete archive routing: B-4 now grants imported snapshots no online lease
or automatic Tor preparation, whereas these methods await an archive Tor lease/
busy/retry panel. The recreation test installs its observer on a deliberately absent
renderer before explicit Load. Two scripted-lifecycle tests enter with file URLs,
which current ordinary URL admission refuses. These are separate premises, not
evidence to change production ownership, URL admission or offline policy. Later
runtime findings may still expose product defects and must be diagnosed separately.

Plan before coding: extend the existing owned actual-AndroidX coordinator fixture
to every controlled Tor method. For conflict cases establish its exact fake source
before either renderer exists, then select Direct/Tor preferences explicitly. Keep
actual renderer destruction, member/observation/proxy/broker retirement and original
singleton restoration checks, including failed/partial launches. Replace legacy
endpoint readiness observations with exact current fixed renderer leases. Update
archive assertions to require no online lease before/after controlled recovery,
no requests/replay, explicit online reconfirmation and exact local snapshot recovery.
Move recreated-renderer observer installation after explicit Load; assert retained
consent and no automatic renderer/navigation first. Serve deterministic script documents through the existing owned HTTPS fixture
with its exact TLS pin, instead of relaxing production file admission. The old
forced-local-commit-after-route-loss case becomes an exact original-renderer
retirement/no-replay/explicit-new-Load case: current B-2 forbids such a commit once
its route has gone. The independent in-flight script-choice case still proves a
real commit stays scriptless. Preserve actual pause, explicit-load, WebRTC and
no-direct-fallback checks.

Alternatives rejected: changing production controller capture, restoring archive
online leases or file admission would alter accepted controls to fit historical
tests; removing/skipping methods or promoting only the passing browse would hide
the failed full gate. Risks are fixture ownership leaks, accidental observer replay,
lost positive script coverage and replaced archive bytes. Validate compilation,
then focused discriminators for coordinator binding/archive/recreation/HTTP documents,
then the complete unchanged44-method matrix on API36. Require actual positive script
coverage there and explicit fail-closed capability coverage on the minimum cell;
no feature override or skipped branch. Only a full pass with original retirement
and data-retention proof can prepare a reusable ordinary baseline. No product,
SPEC, bootstrap trust, timing/resource guard or phone change is selected.

### Native-form36-1: positive Tor discriminator, offline observer error

The corrected blank-replacement/pause case passed8.786s; the ordinary native-cookie
redirect also passed. The third method stopped the instrumentation process because
the widened test-only destruction observer asserted native membership for an
offline snapshot renderer. Such a renderer deliberately never has a route lease.
This is an observer error: the production retirement path calls actual destroy,
then the observer, then member release; B-4 forbids acquiring a lease just to satisfy
the test. All26 methods were selected but only3 produced results, so neither a
class pass nor full integration result follows. Original actor/scope retirement,
1554 frozen sources/APKs,1235 JVM/lint and ordinary exclusion were reconciled.

Correct the observer by retaining the exact observed Renderer object for every
actual WebView. At its actual destruction boundary require the still-held member
when that original Renderer acquired a lease; require no member for the offline
reader. Continue tracking actual destruction for both and require complete original
coordinator inactivity/detachment before restoration. Keep the raw interrupted
matrix and process failure. Re-run the26-method class only after this correction;
the complete44-method baseline remains separately open. No production change.

### Native-form36-2: complete26 matrix, five remaining test failures

All26 methods executed:21 passed, five failed, no skips. The offline destruction
observer correction passes the previously interrupting archive-iframe case; actual
Tor scripts/WebRTC and HTTP in-flight choice now pass too. Source/APKs,1235 JVM,
lint, ordinary exclusion and original actor/scope retirement were reconciled.
Remaining failures are retained in ignored native-form36-2, not counted as green.

Reassess the fixture premises against the current source before another run.
Conflict preflight now reports viewer_route_conflict rather than the legacy
tor_route_busy string. Both conflict tests must assert that exact current reason,
no usable child lease and unchanged original-owner traffic. Recreation and real
route loss deliberately leave no renderer; retryRouteExplicitly prepares an empty
one, after which Load is separately authorized. The old immediate-Load assertions
must use those visible Retry/Load controls and prove zero requests during Retry.
The direct native-cookie test separately failed to see the consent dialog after a
coordinate-based Espresso click; it passed the original baseline and first focused
run, so neither a product defect nor a pointer-race cause is established. Make its
test action deterministic: scroll the real button into view, assert shown/enabled,
scripts off and consent absent, dispatch its actual click callback once, then require
the exact retained dialog and warning. Do not retry, toggle an existing choice,
force consent or call the private production handler. Use bounded Activity dispatch
for short observations in this helper, as the existing repository guide requires.

The selected production/controller ownership approach is supported by the passing
methods; changing production conflict/retirement controls or suppressing these
five results is not selected. Correct the test premises above, then repeat the
complete26-method matrix. Full44 baseline and minimum-provider handling remain
open; no scope, product, SPEC or timing/resource-guard change is authorized here.

### Native-form36-3: complete26 pass and original retirement

All26 current NativeFormForwardingTest methods pass on actual API36/x86_64/4KiB/
WebView133.0.6943.137, without errors/skips. This includes positive controlled-Tor
scripts/WebRTC, in-flight choice/blank cancellation, original stale-renderer
destruction and explicit Retry/Load, exact conflict refusal, native bodies/cookies/
redirects, archive no-lease/script/network refusal, explicit child consent and
same-snapshot return. The controlled synthetic controller is not a native Tor
circuit and does not put I2P over Tor. Frozen1554 sources/APKs,1235 JVM/lint,
ordinary diagnostic exclusion, original emulator/scope retirement and empty ADB
were reconciled in ignored native-form36-3. Earlier failed/interrupted runs remain.
The independent source audit finds all334 current production main files identical
to the original passing I2P Stop13 inputs; no production change follows from these
fixture corrections. That equality is not acceptance of unexecuted cases.

Proceed with distinct ordinary baseline3 and the complete44-method integration
suite, including the real public I2P browse/Stop/identity-restart case. Keep the
original writable3GiB/four-vCPU/6144MiB ordinary-runner policy, exact source/APK/
cell/matrix/engine audit and verified full original AVD/data-definition backup.
The existing standard replace/keep install configuration changes no test selector
or instrumentation arguments. Require a full pass, retained ordinary app-data
metadata and original retirement before dataset promotion; otherwise preserve
the failed state and restore the verified original. No partial baseline promotion,
key/data injection, production bootstrap change, phone or architecture amendment.

### Baseline3: host emulator segfault, not a complete runtime matrix

Baseline3 produced38 of44 results before the original host qemu process324683
segfaulted. The last testcase has an empty failure element; no test assertion or
Android application crash explains it. The real I2P browse was not reached. Host
emulator37.2.12/gfxstream/Intel Iris Xe, host GPU and Vulkan disabled are recorded;
its final log contains GLES null-context errors. These precede the crash but do
not prove its cause. No retained core report was found; coredumpctl is unavailable.
Cgroup memory peak5385920512 bytes, high3416, max0, oom0, oom_kill0: do not invent
an OOM diagnosis. The same native-proxy-refusal case passed in native-form36-3 and
the earlier full baseline2, so a deterministic application defect is not established.

Original actors/scope retired and ADB is empty;1554 sources/APKs and1235 JVM/lint/
ordinary exclusion reconcile. The entire unpromoted guest state was retained before
verified-original restoration. Preserve empty raw failure, partial count and host
log; no dataset promotion or real I2P acceptance follows. Make one subsequent
full-suite retry after independent source reconciliation/build work to distinguish
a transient host failure, with identical ordinary source/selection/GPU/resource
policy. A second host crash requires renewed host-engine investigation, not another
unchanged repeat, removed test, software renderer or relaxed guard.

### Preserved DNS probes: exact historical source reconciliation and carry plan

The three original-main optional DNS probe files listed by the existing-work audit
match their exact entries in the frozen P-049 build source-admission map. Its
SHA256efab8ccbfebf2456a600b735ab4df524a7ad1ff51d1fa8448d9a6e9d076cc1b7 also
matches that runtime's build-reuse receipt. Ignored preserved-dns-fixtures-1 retains
read-only exact copies, both metadata records, per-file hashes and the unchanged
main/old-branch comparison. The historical preserved APK files are now unavailable;
this is exact selected source identity, not fresh artifact/runtime revalidation or
a current-provider DNS claim. Existing P-049 evidence retains its recorded limits.

The original goal expressly selects reuse after this reconciliation. Carry those
three exact files into the P-053 worktree, leaving original-main files untouched.
This restores the already referenced optional calibrated ordinary/onion/I2P hint
probe, its bounded hint-only allowlist and manifest overlay; no new filter, VPN,
forwarding authority or production hook. Compare exact source before/after copy.
Compile/lint the opt-in Tor-privacy APK/test APK with the existing init script,
then clean and rebuild ordinary APKs/JVM/lint and verify actual DEX/manifest/CA
exclusion before further runtime. An opt-in compilation is not a new DNS result.
Keep this work distinct from the pending full44 baseline and remaining actual
I2P debugger/archive, minimum-provider, independent-review and integration gates.

The first host compile context refused both Gradle invocations before any task:
the copied isolated dataset Gradle home has a mandatory dataset-context init,
while this host-only compile correctly supplied no dataset flag. No APK/source/
device state was mutated; original scope retirement and unchanged prior ordinary
APKs were verified. Preserve compile1's refusal. Compile2 selects the normal
Gradle home with the same strict pinned inputs and copied read-only dependency
cache; it does not bypass or alter the dataset init. Original main/global settings
remain untouched. Opt-in compilation/restoration is still pending.

### Preserved DNS compile2 passes; ordinary artifacts restored

The reconciled three-file opt-in probe compiles into its actual diagnostic main/
test APKs and lint passes. The selected special-hint method is present in test
DEX, and the diagnostic Activity/security resource are present in the optional
APK. Clean ordinary assembly then passes1235 JVM/zero failures/errors/skips and
lint; actual ordinary APK DEX/manifest/CA exclusion passes, including explicit
absence of the P-041 Activity/test/fixture classes and security resource. Exact
source/APKs and original host PID/scope retirement reconcile; no emulator/DNS
runtime ran. Original main files remain identical to preserved historical hashes.
The ignored compile2 packet keeps both artifact sets; current outputs are ordinary.

Proceed once with baseline4, the previously selected full44 host-crash discriminator.
The existing verified AVD/data backup, standard replace/keep configuration and all
selection/retention/cell/retirement guards remain. Its immediately preceding job
already cleaned/restored ordinary artifacts: verify their hashes and unchanged
non-documentation source inputs before using normal Gradle assembly/JVM/lint/
exclusion tasks, rather than cleaning identical outputs again. A repeated host
segfault requires engine reassessment. No partial result publishes a dataset.

### Baseline4: complete44 pass, retained ordinary state accepted

The one selected retry passes the exact44-method matrix with no failures/errors/
skips on API36/x86_64/4KiB/WebView133. The actual255.273-second real I2P method
passes b32/named browsing, native socket observations, explicit Stop/restart,
same identity and naming preservation, recreation/no replay and unstarted HTTPS
entry refusal. The prior host crash does not recur; it remains an unattributed
host interruption, not a silently discarded application failure. Clean ordinary
restoration/build,1235 JVM/lint/exclusion,1554 source/APK identity, actual engine
replace[-r]/keep/no-incompatible-removal audit and unchanged arguments reconcile.
The post-browse package/router-key/netDb metadata observation succeeds without
reading keys. Original qemu/wrapper/scope retire; ADB is empty. The verified original
backup remains intact. Ignored baseline4 accepts this ordinarily enrolled owned
state for subsequent read-only checks; no private app data was injected.

Next, execute the exact API36 owned TLS/resource debugger case with the normal
published client, current original worker/broker and all existing DROP/off-on/
survivor-epoch/no-repause/no-replay/Stop/retirement assertions. Preserve the standard
8192MiB dual-router floor,3GiB/four-vCPU guest and5G/6G/512MiB/300% caps. Back up
the entire newly prepared AVD before use and verify it against baseline4's terminal
manifest. Keep -read-only/no-wipe and the original host-only public peer cache.
Use only the already verified isolated Gradle replace/keep configuration and
canonical copied read-only dependency cache, with a fresh actual connected-task
audit. Capture the original qemu arguments; verify base userdata/encryption images
unchanged after original retirement. Preserve both old and prepared backups.

Add a test-only boolean observation immediately after existing identity admission
and before any naming/start mutation: preexisting identity and netDb presence.
It reveals no key contents/hash/names. For this reuse run require both true from
the actual post-APK-install Android log, alongside the already existing final
same-identity assertion. This distinguishes ordinary retained data from accidental
re-enrollment after APK replacement. No new production cache, resolver, transport,
instrumentation selector/argument, ownership or resource exception is selected.
Full current I2P/adjacent acceptance and independent review remain separate.

### Resources48: retained data proved; original connection times out before TLS

The exact API36 case runs108.901s and fails at two_steps_to_original_response.
Its original Call observation records one connect, zero TLS starts/acquisitions/
HTTP requests/responses and java.net.SocketTimeoutException after30090ms. The
original host endpoint records a signed local incoming lease, but no accepted I2P
stream or TLS handshake. Its listener refusal and router shutdown records occur
only after test teardown/host termination. Android renderer/worker exits likewise
follow the primary failure; no earlier application crash/OOM is established.
This is not a successful debugger/resource case or evidence that buffering caused
the failure. Earlier API36 connect-timeout and separate bootstrap429/503 attempts
retain their distinct stages; current API30 resources45 remains a scoped pass.

Both pre-send checkpoints are reached. The actual post-APK-install boolean receipt
proves existing identity/netDb before Start; the existing final identity comparison
remains in the test. Actual qemu arguments require -read-only/no-wipe, standard
replace[-r]/keep and unchanged instrumentation arguments are audited, all base
userdata/encryption images remain byte-identical and the full prepared backup is
unchanged.1235 JVM/lint,1554 sources/APKs and original peer/emulator/scope retirement
reconcile. ADB is empty. The dataset supplement closes the retention experiment,
not the failed TLS/resource gate. Host peer actual53/no-fetch is observed. Current
host APKs remain diagnostic until clean ordinary restoration.

Next diagnosis must distinguish endpoint publication/reachability from the original
Android connection path, without altering transport timers or repeating the same
case blindly. The fixture already requires an active, correctly signed local
incoming LeaseSet with a live lease over60s; adding that check again is no fix.
Local publication intent is not a remote store acknowledgment. Pinned ordinary
library bytecode confirms RepublishLeaseSetJob.lastPublished is set immediately
after asynchronous sendStore, and the generic netDb.ackTime includes other stores;
neither proves acknowledgment for this exact owned destination. The relevant
callback/store classes are package-private. Do not invent an owned ACK from an
aggregate counter or introduce production reflection/forks to obtain one.

Prefer a bounded host-only observation using the existing pinned fixture/public
peer cache and its ordinary logging configuration: correlate the exact locally
generated destination/publication job with the library's actual store outcome,
retaining original job identity/retirement and finite log/lifetime bounds. This
adds no peer/destination substitution or extra Android request. Confirm logger
configuration semantics from the pinned implementation before running it. A new
warm-up request or fixed delay would change the test premise without proving
publication; those are not selected. Keep the API36 debugger gate open, preserve
all failures and continue independent minimum-provider/ordinary restoration work
when the network diagnosis needs a slot. No product or SPEC change is selected.

The selected host-only publication observation reuses the complete hash-verified
frozen48 classpath and the same public-cache manifest in a fresh owned host root.
Pinned LogManager resolves logger.config against the owned configuration directory;
its ordinary per-class logger.record settings enable only RepublishLeaseSetJob,
StoreJob, FloodfillStoreJob and FloodfillVerifyStoreJob DEBUG, with default WARN,
two64KiB rotations plus the current file,128 queued records,32 console records and one-second flush.
This is passive host-library logging, with possible wrapping/drop explicitly
retained as an evidence limitation. Observe at most240s until local readiness and
60s thereafter under the existing5G/6G/512M/300% scope and6144MiB host-only guard.
Capture/wait the exact original child and require empty ADB/source identity after
retirement. No Android actor, APK mutation, synthetic warm-up or production change
is included. Ignored recipe: .scratch/p053-host-publication-1.py.

The bounded host-only observation completes in113.327s; local ready is observed
at53.055s. Exact destination/hash correlation identifies publication job132,
store135 and follow-up verification179. The first store peer times out; a later
peer acknowledges the exact LeaseSet store at18:23:16, and the corresponding
verification subsequently fails at18:23:41 and requests another store. This is
stronger than aggregate acknowledgment counters and confirms that local readiness
and even one store ACK are insufficient evidence of remote availability. It does
not retrospectively attribute resources48 or prove an Android/debugger defect.
All original frozen inputs match;53 public peers/no-fetch, exact child wait143,
empty ADB and inactive original scope are reconciled. Three retained bounded log
files total135684bytes. Evidence: .scratch/p053-host-publication-1/checkpoint.json
and publication-analysis.json. Keep the real API36 debugger gate open. Do not add
a fixed wait, extend product clocks or call the host-only result a composed pass.

### Minimum-provider test ownership correction plan

Actual API30/WebView83 lacks document-start containment. Production already keeps
Tor/I2P scripts off and exposes the localized unavailable warning, but several
ordinary tests still demand the script-consent dialog or scripted WebSocket work
unconditionally. This confuses an unavailable capability with a routing failure.
Use the actual production containment outcome and actual provider feature facts;
assert scripts-off/unavailable/no consent dialog or Review control, preserved
global preference and no automatic replay. Keep supported-provider dialog/actions
and positive scripted lifecycle cases intact. The unsupported branch must execute
real route/page/lifecycle checks and record its scope, not skip or override a
provider feature. For real I2P browsing, omit only the impossible script-driven
socket probe when scripts are refused; retain explicit Start/Load, named browsing,
Stop/retirement and identity preservation. Archive-child script-off choices must
also accept the actual unavailable warning while retaining the child visit checks.
No production/SPEC change or new capability claim is selected. Verify ordinary
assembly/JVM/lint and diagnostic exclusion, then current API30 native-form suite
and the composed browsing cell as resources permit; retain API36 positive evidence
with its exact source delta and revalidate affected supported actions as needed.

The current minimum-provider correction passes all26 exact ordinary native-form
methods on API30/x86_64/4KiB/WebView83.0.4103.106, with zero failures/errors/skips.
Seven distinct actual containable=false/documentStart=false receipts cover the
six unavailable scripted cases and the archive child's scripts-off entry. The six
cases run real scripts-off route-loss/renderer retirement/no-replay/explicit-Load
checks; they do not establish scripted/WebRTC coverage on this provider. Existing
Direct/scripted form, native TLS/SOCKS bytes/cookies/redirects, consent, debugger
and offline archive methods also pass.1235 JVM tests/lint, actual ordinary P053
and preserved P041 DEX/resource exclusion,1554 source/APK identity and exact
original emulator/wrapper/scope retirement reconcile; ADB is empty. No production
source changes occur. Evidence: .scratch/p053-native-form-current-api30-1/checkpoint.json
and script-capability-analysis.json. The corrected I2pBrowsing choice helper is
compiled here but actual composed I2P minimum-provider execution remains open.
Recheck the supported branches on API36 with this exact test revision next.

The same revised source also passes all26 exact native-form methods on
API36/x86_64/4KiB/WebView133.0.6943.137. All seven actual capability receipts are
containable=true/documentStart=true, including six original positive scripted
cases and the child's own consent. There are zero failures/errors/skips;1235 JVM,
lint, ordinary P053/P041 diagnostic exclusion, exact sources/APKs and original
emulator/wrapper/scope retirement reconcile. ADB is empty. Evidence:
.scratch/p053-native-form-current-api36-4/checkpoint.json and
script-capability-analysis.json. This closes the adjacent native-form revision
check on both selected providers; it does not close the real-I2P open gates.

Next run the standard complete44 --i2p-browsing suite on the owned read-only API30
cell with no selector/argument override. Reuse the retired current ordinary build
only after exact non-documentation source/APK identity checks; run the ordinary
Gradle tasks again without cleaning an already ordinary tree. Require all44 actual
methods, actual provider/SDK/ABI/page facts, actual I2P refusal/Start/Load/Stop and
identity/naming checks, real unsupported-script receipts and original actor
retirement. No Android private-data injection, phone, new endpoint, product/SPEC
change or timer increase is selected. Recipes are ignored
.scratch/p053-i2p-browsing-current-{launch,run,reconcile}.py.

The first API30 integration wrapper is refused before emulator launch because
PURL_TEST_READ_ONLY is admitted only for ordinary focused --full/--release checks.
The standard --i2p-browsing profile owns its selection and does not accept that
combination. No method runs;16s ordinary build/JVM/lint/exclusion, original wrapper/
scope retirement,1554 source/APK identity and empty ADB reconcile in
.scratch/p053-i2p-browsing-current-api30-1/checkpoint.json. This is a harness profile
mistake, not an app/test failure. Do not bypass the runner guard or add argument
substitution to hide it.

Use the same supported ordinary writable full-suite enrollment procedure already
validated on API36, now for the owned API30 AVD. Before any guest starts, preserve
the complete AVD plus definition and verify every backup hash/mode/link; standard
AGP replace[-r]/keep options retain ordinary data and leave instrumentation args
unchanged. Require all44 exact methods and observed retained identity/netDb metadata
before accepting the newly enrolled dataset. On any failure, preserve the entire
changed AVD as unpromoted evidence and restore the verified original. Never inject
Android data/keys or discard identities/names. Existing6144MiB/5G/6G/512M/300% and
3072x4/GPU-host limits remain. Recipes:
.scratch/p053-owned-baseline-api30-1-{launch,run}.py and
.scratch/p053-owned-baseline-api30-reconcile.py. This supersedes only the invalid
read-only integration invocation above; ordinary read-only focused regressions
remain the selected mode for subsequent diagnostics.

### Minimum-provider ordinary I2P integration accepted; next exact API36 trace

The supported ordinary API30 integration run passes all44 expected methods with
zero failure/error/skip. Real I2P ordinaryStartLoadStopAndSameIdentityRestart passes
181.978s, including b32/named browsing, explicit Start/Load, native route/readiness,
full Stop/restart, identity/naming preservation, recreation without replay,
unstarted HTTPS and no native Tor startup despite the global preference. Actual
API30/x86_64/4KiB/WebView83.0.4103.106 produces three scoped I2P script receipts:
initial b32 off, named scripts requested, unstarted HTTPS off; all show actual
containable=false/documentStart=false. The impossible scripted socket probe is not
claimed as positive native-socket coverage. Its unsupported behavior remains a
real scripts-off/refusal path, while native forwarding is independently covered.
The standard unchanged suite arguments and AGP replace[-r]/keep are audited;
1235 JVM/lint, ordinary P053/P041 DEX/resource exclusion,1554 sources/APKs and all
original actor/scope retirement reconcile. Retained identity/netDb metadata is
observed after the method; only after the full pass is the normally enrolled API30
state accepted. The complete original AVD and definition remain hash-verified;
no Android key/data injection occurs. Evidence:
.scratch/p053-owned-baseline-api30-1/checkpoint.json and minimum-provider-analysis.json.
This closes current minimum-provider ordinary I2P integration, not the debugger
screen-off, API36 composed debugger or current real archive-child gates.

Next API36 resources49 repeats the exact original resources/epochs/Stop method
with a discriminating observation: the same finite passive host-library logging
already admitted/executed by host-publication1. The ignored wrapper configures
only logger.config during the existing owned-host profile creation, before the
normal build/boot/host launch. Main probe/fixture code, endpoints, readiness gate,
Android requests, user controls, timers and published dependency remain unchanged.
Correlate the exact destination/store/verification records with original Android
Call phase timestamps. Retained log absence alone proves nothing because logs may
wrap/drop; one store ACK is not a successful availability verification. No extra
warm-up request, delay or manufactured acknowledgment is allowed. Require actual
retained Android identity/netDb after standard APK replace, read-only/no-wipe
original qemu, unchanged enrolled base userdata and verified full AVD backup,
current source/APKs, exact method receipts and original host/guest retirement.
Recent read-only checks may update emulator metadata; they must not change the
prepared userdata/definition. Preserve the received full state in a new backup,
without overwriting the original prepared backup. Scope/guards remain unchanged.
Recipes: .scratch/p053-owned-debugger-api36-49-{launch,supervise}.py and
.scratch/p053-owned-debugger-publication-entry.py. This is diagnostic observation
only and introduces no product/SPEC architecture change.

### Resources49 rejects a publication-only diagnosis; independent screen50 next

The exact API36 resources49 method fails88.416s at the same pre-TLS stage. The
original Call records one connect, zero TLS/acquisition/HTTP and SocketTimeoutException
after30071ms. Both pre-send checkpoints were reached. Unlike resources48, the
original owned server accepts one port443 I2P stream7393ms after the Call began;
its stream/listener refusal follows later teardown. Exact owned-hash correlation
also records four store acknowledgments and three failed follow-up verifications.
The server stream arrival disproves explaining this attempt solely as an
unpublished/unreachable destination. Neither the ACKs nor this accepted server
stream prove delivery of the connection handshake response or completed TLS.
Do not increase clocks, add a warm-up/delay, gate on a manufactured publication
success, or patch the client/library around an unproved cause. Before another
API36 repeat, trace the original stream/handshake boundary. Distinguish actual
packet observations from library job/message labels.

Current source1554/APKs,1235 JVM/lint, retained identity/netDb after standard APK
replace, original read-only/no-wipe qemu, unchanged enrolled base userdata, full
prepared backup2 and original host/guest/scope retirement all reconcile; ADB is
empty. The old prepared backup1 is preserved. Outputs remain diagnostic until a
clean ordinary restoration. Evidence: .scratch/p053-owned-debugger-api36-49/checkpoint.json,
publication-analysis.json and dataset-terminal.json. This is not a composed pass.

Proceed independently with the exact API30 paused-screen case50. Its earlier40/46
attempts failed before the screen event during cold bootstrap; now the actual
full44 ordinary enrollment is verified and preserved. Use that normal returning
state under the existing read-only/no-wipe profile and standard APK replace/keep,
with a fresh fully verified backup of the received AVD; no private-data injection.
Keep original controls, stream/session clocks, screen-off event, current-generation
retirement, naming/identity comparisons and wake/cleanup untouched. The same
bounded passive host publication logs improve failure attribution without adding
requests or changing readiness. Require the actual event and original retirement;
another setup failure does not count as screen evidence. Recipes:
.scratch/p053-owned-debugger-api30-50-{launch,supervise}.py. No product, dependency,
SPEC or new approval decision is introduced. In parallel with the live case,
inspect pinned streaming-library trace semantics read-only for the API36 diagnosis;
source/APK inputs stay frozen.

Screen50 stops before build, emulator, peer or instrumentation: the unchanged
8192MiB guard observes7880MiB after preparing/verifying the owned AVD backup.
No screen event or product failure is established. Exact source1554, unchanged
resources49 diagnostic APKs, complete received API30 AVD plus fresh backup and
original wrapper/scope/empty ADB reconcile in
.scratch/p053-owned-debugger-api30-50/checkpoint.json. Do not lower the guard,
ask for an architecture decision, delete state or restart an unverified actor.

Proceed with current archive API30 attempt4 using the established single-emulator
2048MiB/two-core/6144MiB profile; the host peer stays off. The existing observer on
the exact child Call is now compiled and will distinguish any repeated public-page
prerequisite failure before teardown. Keep both actual original capture/export and
child/Stop/same-local-byte recovery methods; no method selector override. Use the
standard already validated AGP replace[-r]/keep and unchanged instrumentation args
on the read-only owned dataset; preserve its accepted base plus complete backup.
No Android private files/keys are injected, no URL/endpoint is substituted and no
product timers, waits or controls change. Clean the diagnostic build tree before
the ordinary build and verify actual diagnostic exclusion. Require original XML,
all five finite functional events, source/APKs/cell, original retirement and
unchanged base data. The diagnostic outputs of resources49 stay preserved in its
packet. Recipe: .scratch/p053-i2p-archive-current-api30-4-launch.py with the existing
archive run/reconciliation helpers. This is independent functional acceptance,
not a repeat of the API36 pre-TLS failure.

### Current archive composition accepted; two runtime gates remain

Current archive API30 attempt4 passes both exact methods: capture38.949s and
child34.756s, zero failures/errors/skips. Real-page capture preserves98362 bytes
through sealing, picker/background retirement, export and exact offline reopening
with I2P source label/scripts off/network blocked/no router start. The separate
144-byte local-parent fixture launches one real I2P child only after original
parent renderer/reader retirement, observes four child requests, full Stop,
preserved identity/names and explicit exact-local-byte recovery after provider
source deletion. All five original functional events and two actual API30/x86_64/
4KiB/WebView83 cell receipts are present. Standard unchanged instrumentation args,
AGP replace[-r]/keep,1235 JVM/lint, ordinary P053/P041 actual exclusion,1554 source/
APK identity and original emulator/wrapper/scope retirement reconcile; ADB empty.
Base userdata/encryption/AVD definition and complete verified backup remain
unchanged. No private data/key injection or extra URL/network/timer is introduced.
Evidence: .scratch/p053-i2p-archive-current-api30-4/checkpoint.json and
archive-acceptance-analysis.json; verification documents now separate both flows
and retain the older mixed failure. This closes the selected current archive gate.

Only two selected runtime gates remain: API30 paused-screen debugger retirement,
and API36 composed debugger/TLS/resources/Stop. Before another API36 attempt, the
pinned streaming2.13 wire2 bytecode was inspected. Connection.waitForConnect requires
both stream IDs and a live connected state; server accept is not client-handshake
completion. PacketQueue distinguishes accepted/success/soft/hard-failure status
callbacks; none should be promoted into a TLS or application-delivery receipt.
The existing host logging mechanism can observe Connection, ConnectionPacketHandler
and PacketQueue at DEBUG under the same finite log/queue/lifetime bounds. No source
library patch, Android-private logger injection, Binder interface or timer change
is selected. Prepared ignored entry:
.scratch/p053-owned-debugger-streaming-entry.py. Library method/status bytecode
receipts are .scratch/p053-streaming-handshake-bytecode-1.txt and
p053-streaming-message-status-constants-1.txt.

Run the required API30 screen case51 as the first such host-trace observation and
possible positive comparator. It uses the accepted full44 ordinary dataset and
unchanged screen event/controls; prior50 never reached an actor because of memory.
Read-only archive work may update emulator metadata, so require unchanged accepted
userdata/definition, then back up the complete received state separately. After
backup, observe the unchanged8192MiB floor for at most30s to let transient dirty
page-cache pressure settle; the original runner still independently admits or
refuses. Do not lower/bypass the floor, release other applications or spin repeated
runtime retries. Require actual screen event/retirement and exact source/APKs/
original actors/base-data reconciliation. Recipes:
.scratch/p053-owned-debugger-api30-51-{launch,supervise}.py. A failure remains failed;
all prior51-independent positive evidence retains its scope. No new approval or
product/SPEC change is involved.

### API30 paused-screen accepted; final selected runtime is API36 composition

The exact current API30 screen51 method passes66.658s with actual original TLS
headers/body inspection, targeted controls, exact old-body disposal, a fresh
unsent pause, explicit noninteractive power event, full original generation/
Binder/kernel/native retirement, wake requiring fresh Start, no replay and
preserved identity. Successful method assertions accept the actual first cause
LOCKED or BACKGROUND; this packet does not independently preserve an exact fixed
cause emission. Host receipts independently show two TLS handshakes, one held
original response,130-byte original body, release, original peer EOF and holder
retirement. Actual30/x86_64/4KiB/WebView83,1554 source/APKs,1235 JVM/lint, original
host/guest/scope retirement and empty ADB reconcile. Actual retained identity/netDb
after standard APK replacement, read-only/no wipe, unchanged accepted base
userdata/definition and complete fresh backup2 reconcile. No Android-private
config/data injection occurs. Ignored evidence:
.scratch/p053-owned-debugger-api30-51/checkpoint.json and screen-acceptance-analysis.json.
Outputs remain diagnostic until ordinary restoration. The selected paused-screen
gate is closed; earlier cold-bootstrap and resource preflight refusals remain.

The passive Connection/PacketQueue/ConnectionPacketHandler logger settings actually
execute and retain the host's original SYN/ACK metadata and subsequent acknowledged
stream state in this successful TLS/application case. Library send/status labels
alone remain weaker than that end-to-end result. This provides a scoped passing
comparator for the failed resources49 boundary, without altering a request,
handshake, deadline or readiness condition.

Run the final selected runtime discriminator, exact API36 resources52, with those
same bounded host streaming/publication settings and original full resources/
epochs/Stop case. Preserve accepted API36 userdata/definition and a separate full
received-state backup3; prior read-only metadata changes do not authorize any
userdata change. Observe the unchanged8192MiB floor for at most30s after backup,
then retain the original independent runner guard. No extra Android warm-up,
new endpoint, library patch, timer increase, Android-private logger config or
production/spec change is selected. Correlate original server stream/SYN/ACK trace
with original Android Call/TLS/HTTP receipts; a missing/wrapped log or queue-send
status cannot be called remote delivery. Recipes:
.scratch/p053-owned-debugger-api36-52-{launch,supervise}.py, using the already executed
streaming entry. Preserve any failure and reassess before another repeat. After
this functional gate, ordinary clean restoration, final evidence/correction check,
fresh-context Astra/high review of all five areas and local focused squash remain.

### Resources52 reassessment and transport-only counterfactual plan

Resources52 fails84.575s at two_steps_to_original_response. The original Call
records one connect, zero TLS/acquisition/HTTP, and SocketException after30126ms.
The owned host records local signed leases and later listener shutdown but no
accepted stream or completed TLS. Passive streaming logs contain no original
connection trace; absence is not packet-level proof. Resources49 did record an
accepted stream before its30s failure, so the traces do not establish one common
remote-publication cause. PROCESS_LOST in the outer failure report follows
ActivityScenario resource cleanup and is not proof of an earlier app crash.
Original worker/host/guest/scope retirement, source1554/APKs,1235 JVM/lint,
post-replace retained data, unchanged base userdata and full backup3 reconcile;
ADB is empty. Outputs remain diagnostic. Evidence:
.scratch/p053-owned-debugger-api36-52/checkpoint.json and dataset-terminal.json.

Reassessment: current API30 real resource/epochs/Stop and screen51 cases pass,
as do ordinary API36 public I2P browsing and local debugger controls. The remaining
API36 case fails its connection prerequisite before any TLS/HTTP/resource test.
It is unproved whether debugger pausing contributes to that failure. Inspected
RendererRoute builds ordinary published OkHttp over the fixed SOCKS endpoint;
TLS begins after the SOCKS connection. Do not change debugger epochs, pools,
transport clocks, host publication readiness or production I2P transport from this
evidence. Repeating resources with more logging alone has not resolved the cause.

Chosen discriminator: add one explicitly gated test-only TRANSPORT case to the
existing owned debugger diagnostic profile. Use the same single fresh owned TLS
endpoint/CA, healthy-boot/host-ready order, original Start/Load path, published
client/listeners/shared pool, stored normal data, renderer/native ownership,
connection/session clocks and full Stop/identity/naming restoration. Keep the
viewer debugger switch off and require no pauses or debug capacity charge. Request
the fixture's existing normal root page (no held response, resource or release
request), require actual HTTPS title/response and original Call TLS/HTTP evidence,
then full original retirement. Capture any failure before Activity teardown using
the existing bounded original Call observer. No extra request is inserted into
the final resources case, no endpoint trust fallback or library patch is added,
and the control must never satisfy the resource-case verifier. A passing control
shows that one ordinary owned HTTPS flow works in the actual cell; it alone does
not attribute past failures to debugging or public-network variability.

Alternatives considered: another identical resources run cannot isolate the
cause; the older bounds harness would reactivate the superseded client and is
rejected; the existing broad three-destination/scripted TLS suite changes more
setup factors than necessary. Keep the one-endpoint diagnostic and explicit exact
selector rather than replacing the final acceptance case or creating a production
mode. Risks: accidentally enabling debug, reusing a warmed connection inside the
acceptance case, losing original listener ownership, or admitting a control as a
resource pass. Guard them with explicit off/no-pause checks, a separate fresh
profile/run, original listener/pool comparisons, existing original actor checks,
and the exact-case verifier's cross-case/foreign/fail/skip refusal controls.

Ordered changes: add the Android test branch; admit its single selector and
transport token in the existing runner/verifier; run focused Python profile/
result/runner controls and ordinary build/JVM/lint/actual exclusion; then execute
one exact API36 transport control with passive host streaming logs and retained
read-only data. The implementation snapshot/acceptance identity remains separate
from successful API30 screen/archive cases, whose production inputs are unchanged.
Record the result and re-evaluate the original connection boundary before any
further resources attempt. No product behavior, SPEC, dependency, Android-private
logging config, timer or architecture change is selected; no approval is required.

The transport-only branch and exact gated selector are implemented solely in
Android tests and diagnostic runner/result infrastructure. Five profile controls,
twelve exact-result/cross-case refusal controls and ten exact/negative fake-runner
controls pass, with Bash syntax/diff checks. The transport result has its own
explicit control-only status and cannot substitute for resources. Ignored packet:
.scratch/p053-transport-control-host-1/checkpoint.json. A prior broad fake-runner
invocation in the restricted PID namespace failed user-bus access before its
intended work; its145-test failures are not app or runner behavior evidence.
The affected controls pass in the original workstation namespace; no real emulator
is used by those synthetic CLI tests. No production/main/vendor/native/build input
changes. Before the real control run, clean ordinary assembly/JVM/lint and actual
P053/P041 DEX/resource/trust exclusion are scheduled in
.scratch/p053-transport-control-ordinary-1, with exact allowed test/infrastructure
source delta from resources52 and normal capped/guarded no-emulator execution.

The clean ordinary control build passes1235 JVM tests, assembly and lint, with
actual P053/P041 DEX/resource/trust exclusion, exact source/APKs and original
no-emulator scope retirement. Evidence:
.scratch/p053-transport-control-ordinary-1/checkpoint.json. Its main APK is not
binary-identical to archive4: the only decompressed-entry difference is classes6.dex,
with two data bytes swapping the same two desugared InputStream interface entries
on BC JKSKeyStoreSpi$ErasableByteStream, plus DEX checksum/signature. All other
APK bytes and all method/code bytes match. The precise comparison is recorded in
main-apk-payload-comparison.json; do not claim whole-APK identity.

One further test-only observer improvement labels connect exceptions as fixed
TIMEOUT/SOCKS_UNREACHABLE/SOCKS_REFUSED/SOCKS_OTHER/SOCKET_CLOSED/SOCKET_RESET/OTHER
values. It processes at most256 characters internally and emits no raw message,
URL, endpoint or payload; this is a reported-message category, not a wire code or
transport authority. Existing class/counter/cause observations are retained.
Actual published-Call callback checks verify three privacy/classification cases
and foreign-Call refusal without execute/DNS/socket activity. The pinned client
reports/catches an Android unit-test logging warning and falls back; this is not
Android TLS evidence. Frozen source/probe/classes and result are preserved in
.scratch/p053-connect-kind-host-2; previous component1 evidence stays preserved.
The diagnostic build will compile/JVM/lint this final observer delta before any
device request; production networking, dependencies and clocks remain unchanged.

Next exact API36 transport control53 uses the standard one-endpoint profile,
unchanged healthy-boot/host-ready sequence, published shared client/CA and original
Start/Load/Stop. No debugger action or extra request is added to resources. Preserve
normal stored data, read-only/no-wipe/base userdata/definition and full received
backup4, with the same guards and bounded headroom observation. Original Call
success/failure must be captured before teardown; a transport pass cannot close
resources/epochs/Stop acceptance. Recipes:
.scratch/p053-owned-debugger-api36-53-{launch,supervise}.py. A failure is a diagnostic
result and must be evaluated before choosing another resource trial. No new
production or SPEC change and no further user approval is requested.

### Transport53 result; fixed owned-service identity discriminator

The exact debugger-off API36 transport53 control fails106.339s before TLS. Its
original Call times out after30223ms: one connect, TLS/acquisition/request/response
counts zero, fixed reported category TIMEOUT. The host records local incoming
leases and terminal listener shutdown, with no accepted stream. This failure does
not require debugger pauses, held bodies or resource epochs; it does not prove an
external-network cause. Original actors/source1554/APKs/1235 JVM/lint, retained
post-replace data, unchanged base userdata and complete backup4 reconcile. Evidence:
.scratch/p053-owned-debugger-api36-53/checkpoint.json and transport-analysis.json.
The final API36 resources/Stop acceptance gate remains open.

Causal comparison: every previous owned run generated a new service Destination
and host router identity. The passing API30 screen51 host is now closed and its
original process incarnation is independently retired. Reuse only that owned test
service/certificate and host-router identity in a fresh host preparation for one
API36 transport-only control54. This removes arbitrary identity selection while
preserving the normal API36 app, stored Android data, named HTTPS URL, port443,
published client, fixed clocks, CA policy, healthy-boot/host-ready ordering and
existing public-peer cache. Historical success is not current reachability proof.
A control pass still cannot close the original resource/epochs/Stop case.

Alternatives: repeating fresh-identity resources changes no discriminating factor;
increasing deadlines/adding warm-ups masks the boundary; changing crypto/library
or production transport is unjustified before this comparison. Reusing complete
old router working data would introduce unnecessary state, so copy only the eight
finite Destination/certificate/index inputs plus router.keys.dat. Preserve fresh
unused generated fixture inputs separately. Keep fresh config/working directories,
nonce, readiness files and logs; never copy prior live PIDs/readiness/receipts or
Android private files/keys. Do not boot duplicate server identities concurrently.

Ordered plan and checks: verify original51 and53 host/guest incarnations retired,
empty ADB and capped scopes; validate fixed-source packet/profile/certificate hashes,
regular files/no symlinks, each<=32KiB and finite total. Before profile construction,
copy only the allowlisted fixture files with hashes and restrictive modes and
verify original source remains unchanged. Build/JVM/lint the diagnostic normally,
then execute the unchanged exact transport-only selector using the received full
AVD backup5 and original read-only/no-wipe/install[-r]/keep/argument guards. Keep
8192MiB floor and normal finite post-backup observation. Reconcile exact source,
APKs, XML, before-teardown connection observation, host logs, original retirement,
accepted userdata/definition and full backup. No phone, production/SPEC behavior,
new endpoint operator, resolver, library patch or approval decision is introduced.
Recipes: .scratch/p053-owned-debugger-api36-54-{launch,supervise}.py and
.scratch/p053-owned-debugger-stable-identity-entry.py. Preserve failure and reassess
before selecting any further runtime; successful control does not replace the
required composed case.

### Stable-identity54 refused before Android test; ordinary restoration

The fixed-source identity admission executes: all nine finite allowlisted server
inputs total9559 bytes, original51 source remains unchanged, fresh unused inputs
are retained, and current profile has a fresh nonce with the exact original CA and
Destination. Clean diagnostic build,1235 JVM tests and lint pass. The owned guest
passes its initial foreground/current-boot health check, and the original host
later obtains one signed incoming lease. Before installation/instrumentation,
the existing runner correctly rejects a current-boot am_anr event for
com.google.android.dialer, No response to onStartJob. No Android method/XML, APK
installation audit, I2P page request, TLS or debugger result is available. Do not
attribute this event to pURL or accept the control from the host's ready receipt.

The capped scope records memory.high events but zero OOM/oom_kill; that is not a
proved cause of the Dialer ANR. Original host/guest/scope retirement and empty ADB,
all1554 frozen inputs/APKs, accepted userdata/definition and the complete new
backup5 reconcile. The earlier51 service identity files remain unchanged. Evidence:
.scratch/p053-owned-debugger-api36-54/checkpoint.json and evidence/runner/
pretest-am-anr.txt. The supervisor's missing engine-inputs.json error follows this
pre-install refusal; it is not loss of an Android result. A dedicated original-
incarnation/source/artifact/full-backup reconciler records the actual refusal.
No guard is disabled and no system app, production code, timeout or consent changes.

The host's bounded warnings before readiness include tunnel-selection/connection
failures; this does not prove packet loss or an Android fault. Control54 supplies
no replacement for the remaining API36 composed TLS/resource/Stop gate. Before a
further device selection, clean ordinary artifacts and correct stale architecture/
guide/evidence text for the now-passing API30 screen and archive-child checks.
The current evidence inventory records31 packets/256 raw outcomes with all334
current production sources identical to original Stop13; repeats are not256 unique
methods. The DEBUGOFF53 failure and pre-install54 refusal stay separate. Final
ordinary restoration is .scratch/p053-final-ordinary-restoration-1; exact current
executable/build/test/dependency inputs must match54 and actual P053/P041 DEX,
resource and trust overlays must be absent. No emulator or phone is used.

### Ordinary restoration1 accepted; returning-server resource comparison

Clean ordinary restoration1 passes main/test assembly,1235 JVM methods and lint;
actual APK DEX/resource/trust inspection excludes both P053 and preserved P041
diagnostics. Exact executable/build/test/dependency inputs match54; only the
recorded documentation corrections differ. Original build/scope retirement and
empty ADB reconcile. Evidence .scratch/p053-final-ordinary-restoration-1/checkpoint.json.
The current source334 remains identical to the accepted original Stop13 runtime.

Pinned ConnectChecker bytecode resolves54's host warning ambiguity. Constants17
and4 mean advertised NTCPv4+SSU2v4 and NTCPv6 masks. canConnect(Hash,Hash) tests their
bitwise intersection and emits Cannot connect on an empty intersection without
calling a socket connection. These warnings are peer-hop compatibility refusals,
not proof of failed TCP attempts, network loss or Android failure. Read-only
bytecode/hash/log-category evidence is .scratch/p053-host-connection-mask-analysis-1.

Selected next functional comparison: exact API36 resources55 with a normally
returning owned test server.54 reused the passing51 identity but regenerated its
mutable NTCP transport identity/port/config and used the older common public cache;
it never reached Android. Keep the already retired passing51 service/CA/router
identity and additionally its exact closed normal router.config and public netDb
snapshot. This retains the existing NTCP port/key pair and four updated public
peer records rather than inventing a warmed request or changing transport clocks.
There are56 signed-public-record input files totaling52563 bytes, within the
original20..256/1MiB cache staging bounds. No Android data, keys, naming, bootstrap
operator or resolver is substituted. A public cache input is not current route
readiness or remote-delivery evidence; original signed incoming-lease admission
and actual Android delivery still have to pass.

Why choose the original full resources case:53 already demonstrated a pre-TLS
failure with debugging off;54 has no Android outcome. The remaining requested
capability requires the real stylesheet/epoch/off-on/Stop controls, so another
ordinary page success would still leave that gate. Preserve the exact original
resource selector/assertions and require every original receipt; no extra warm-up,
lookup or HTTP request is inserted. Do not infer a causal fix from a single pass.

Preparation/risks/checks: independently verify51/54 original host/guest retirement
and empty capped scopes/ADB; require source51 immutable fixture/config hashes,
canonical bounded file paths and complete finite peer manifest. Preserve generated
unused host config separately; copy only source51 config with no absolute path
and unchanged fixed policy, keeping a fresh working directory/nonce/readiness/logs.
Do not copy old processes, ready files, Android private data or peer profiles.
Keep the same56-file public snapshot in a new immutable cache3 with explicit origin
receipt and let the original loader initialize/verify it. Preserve actual API36
base userdata/definition and complete received backup6, standard replace[-r]/keep/
unchanged arguments, read-only/no wipe, original8192MiB guard and bounded headroom
observation. Any current-boot ANR still refuses; no package/guard is disabled. Run
normal build/JVM/lint, exact resources and peer receipt verification, then reconcile
source/APKs/cell/actors/base data/full backup. On success, ordinary restoration2,
final correction check, fresh Astra/high all-five-area review and local squash
remain. On failure, retain the exact boundary and reassess. This is reversible
owned-host diagnostic preparation, not a production architecture/SPEC change.
Recipes .scratch/p053-owned-debugger-api36-55-{launch,supervise}.py and
.scratch/p053-owned-debugger-returning-server-entry.py.

### Returning55 preparation refusal corrected and validated offline

Returning55 stops before diagnostic build/emulator/peer: the new preparation
parser decodes the entire normal config as ASCII, but the upstream UTF8 comment
contains a Unicode arrow. No Android method or network result follows. The
ordinary host classpath task passes; all1554 inputs and ordinary restoration1
APKs remain unchanged. Complete received AVD/definition and backup6, original
wrapper/scope retirement and empty ADB reconcile. Evidence:
.scratch/p053-owned-debugger-api36-55/checkpoint.json. This is an implementer-owned
host-preparation mistake, not an I2P or application failure.

Correct only the parser: decode strict UTF8, permit non-ASCII in comments, and
require every actual property line ASCII/bounded/unique. The offline positive
control prepares the real frozen host fixture, copies the exact closed normal
configuration/identities, constructs the real fresh profile and proves unchanged
fixed policy/source/CA and new nonce. It also rejects non-ASCII property keys,
duplicates, malformed UTF8 comments and oversized lines. No peer, socket, emulator
or build starts in that control. Evidence:
.scratch/p053-returning-profile-host-control-1/checkpoint.json. Only its fixed
output-path guard differs from the device entry; next-recipe-relationship.json
records the subsequent55-to56 path change, with all validation logic identical.

Continue the same already selected actual API36 resources/epochs/Stop comparison
as56 after this pre-actor correction. Keep backup7, the full original assertions,
all resource/ANR guards and previous refused attempts. No test expectation,
production/source dependency, clock, URL, route or readiness behavior changes.
Recipes .scratch/p053-owned-debugger-api36-56-{launch,supervise}.py. A pre-actor
preparation refusal supplies no test result;56 must earn its own exact result and
original source/APK/data/retirement reconciliation before further acceptance.

### Resources56 prelaunch memory refusal; no runtime result

The corrected returning-host profile has a local positive and four refusal
controls. Before any scope/output/build/emulator/peer for56, the existing launcher
observes6102MiB available versus8192MiB and refuses. A later original-host read
observes4422832KiB available; no pURL heavy scope or ADB device is running. Do not
claim a live test, change the guard or attribute a product failure. The immutable
preflight receipt is .scratch/p053-owned-debugger-api36-56-memory-refusal.json. A later
resource change must be independently observed before the same prepared56 can
start; no Android experiment has executed under this number. No new approval is
pending. The ordinary APKs from restoration1 remain current; only documentation
and ignored host-preparation recipes changed afterward. Functional API36 TLS/
resources/Stop, final independent review and local integration remain incomplete.

### Current API36 real TLS/resources/epochs/Stop accepted

After the user frees RAM, the unchanged8192MiB guard admits the same prepared56.
The original exact resources method passes97.310s with zero failures/errors/skips
on actual API36/x86_64/64-bit/4KiB/WebView133.0.6943.137. It reaches actual original
TLS/body/response checkpoints and running active/session clocks, two native
stylesheet admissions carrying the original epoch, targeted unsent stylesheet
DROP, actual off/on creating a new epoch, the old survivor completing without a
new pause or main replay, then full Stop/invalid route/zero logical occupancy and
preserved identity. Original naming/preferences restore in the method's finally.
The independent host receipts include two TLS handshakes,300-byte held body,
release/reuse and exactly one completed stylesheetB; stylesheetA is never sent.

The source51 returning server normal-config/public-cache preparation executes:
56 original public records initialize, no host pinned fetch occurs. This is actual
current delivery under that preparation, not proof of an external cause or a
causal fix for earlier pre-TLS failures. All1554 sources/APKs,1235 JVM/lint, standard
replace[-r]/keep/unchanged arguments, retained original data after replacement,
unchanged base userdata/definition and full backup7 reconcile. Original host,
emulator and capped scope retire; ADB is empty. Evidence:
.scratch/p053-owned-debugger-api36-56/checkpoint.json and
resource-acceptance-analysis.json. Current artifacts remain diagnostic until the
next clean ordinary restoration. All earlier failed/refused cases remain intact.
No clocks, requests, route permission, production dependency or guards were changed.

This closes the final selected runtime gate; it does not establish all-device,
all-provider, additional ABI/page sizes, I2P HTTP2 composition or internal heap
bounds. Final verification now includes the entire changed fake-SDK runner class
and emulator-health host controls in the actual user-bus namespace. The earlier
broad restricted-namespace failure is not a result of this batch; its targeted
controls alone did not certify every changed runner branch. These controls run
once with no real emulator/peer and cannot replace Android evidence. Then update
the final evidence map/current docs, clean ordinary assembly/JVM/lint and actual
P053/P041 APK exclusions, make the brief final correction check, and submit all
five areas to the required fresh-context Astra/high independent reviewer. No
independent full-scope approval or main integration is yet claimed.

### Complete host runner/health controls accepted; final ordinary2

The entire current fake-SDK runner suite passes146 tests, and the separate
emulator-health suite passes23, in the original workstation/user-bus namespace.
No real emulator, peer or application instrumentation runs in these controls.
Original wrapper/child/fake scopes retire; no pURL test scope or ADB device remains.
The four exact runner/health sources and diagnostic56 APKs remain unchanged.
Evidence .scratch/p053-final-host-controls-1/checkpoint.json, original logs and
source/evidence hashes. This supersedes only the missing full actual-host control
coverage, not any failed historical Android result or the old restricted-bus
invocation. No repeated Android experiment or production change is introduced.

Proceed with .scratch/p053-final-ordinary-restoration-2: require accepted56 and
original retirement, exact unchanged executable/build/test/dependency inputs,
only documented Markdown/guide updates, the existing6144MiB/10GiB ordinary guard,
normal clean main/test assembly,1235 JVM/lint and actual P053/P041 APK DEX/resource/
trust exclusions. This runs with no emulator or peer. Retain the56 APKs/XML/cell
and all earlier failures. After the actual result and final brief correction,
refresh the complete review packet and submit once to the required fresh-context
Astra/high reviewer across all five areas. No independent verdict or local main
integration is yet claimed.

### Final ordinary2 accepted; independent review submission

Final clean ordinary2 passes main/test assembly, all1235 JVM tests with zero
failures/errors/skips, and lint. Actual main/test APK DEX/resource/trust inspection
excludes P053 diagnostic overlays and the preserved P041 diagnostic classes/trust
resource. Exact executable/build/test/dependency inputs match accepted56; only
recorded documentation updates differ. Original build process/capped scope retire,
ADB is empty, and normal APKs are current. Evidence:
.scratch/p053-final-ordinary-restoration-2/checkpoint.json. Full actual-host146
runner plus23 health controls and the exact API36 real resource/epoch/Stop pass
remain separately scoped; a build is not substituted for any runtime result.

The final brief implementer correction checks the finished delta against the
accepted five-area plan and amendments, existing owner/data/schema/transfer
preservation, complete changed/new file inclusion, source/artifact evidence
relationships, ordinary diagnostic exclusion and honest device/provider scope.
No executable change follows the accepted runtime sources. Every selected raw
case and older failure/refusal stays in the inventory; this is not a self-issued
independent verdict. Local documentation targets and diff whitespace are checked.
The fresh independent reviewer receives the full tracked diff plus all new files,
current SPEC/guide/ticket and the final source/APK/XML/cell/retirement inventory.
Astra/high/fresh review and disposition, then one local focused main squash,
remain required. No push or full completion is claimed before those gates.

## Current acceptance evidence map — 2026-10-20

The current map and final independent verdict below supersede the historical
open/pending trial states recorded earlier in this ticket. Earlier refusals and
failed hypotheses remain chronological evidence; they are not current acceptance
claims. Local integration is recorded separately after it occurs.

This map uses the later approved minimum30, published-client/running-clock B-12
and warning/external-VPN DNS decisions above. It does not reactivate historical
API26, fork, exclusive-pause or production-VPN requirements. The raw XML audit in
ignored `.scratch/p053-acceptance-evidence-audit-1.json` independently records exact
method names/counts/hashes for15 selected runtime packets and current source
deltas. Historical results retain their recorded source/device scope; compilation
or an unrelated green method cannot close the remaining composed checks.

| Requirement | Inspected evidence | Remaining acceptance |
| --- | --- | --- |
| I2P immutable epochs, two pre-send checkpoints, response inspection, real clocks, DROP/STEP/RUN and full Stop | Stop13: exact1 pass on30/x64/4KiB/WebView83; production inputs match current. Published timing:2 passes each30/36, historical component scope. | Current expiry34 passes actual final15s/expired STEP refusal/exact lease disposal/full Stop on30. Current forms38 passes actual consent/DROP/two-STEP/exact native body and retirement on30. Current resources45 passes actual native stylesheet epochs/DROP/off-on/no-repause/no-main-replay/Stop on30. Current paused-screen51 passes actual noninteractive event/original retirement/fresh-Start/no-replay on30; current network-loss27 passes actual Wi-Fi loss/NETWORK_CHANGED/original retirement/no replay on30; Current API36 resources56 passes97.310s with original TLS/body/stylesheet epochs/DROP/off-on/no-repause/no-main-replay/Stop and original actor/data/source reconciliation. Final ordinary2 verification passes; independent review remains. |
| Sixteen eligible logical handles, capacity refusal, cleanup before reuse; independent physical slots | Current1235 JVM suite includes scope/ownership/broker checks. Trials15/16 reached16 pauses and17th refusal; trial16 proves exact main DROP cleanup plus concurrent favicon admission. Trial17 failed at the original stream prerequisite before capacity. Current capacity26 passes the complete corrected two-DROP/refill/full Stop sequence on30 with18 exact admitted handles and zero capacity Calls. | Current additional API36 resources56 checks two stylesheet ownership paths and full Stop; it does not repeat all16 saturation assertions on36. Preserve trial14's unattributed owner and trial17's failed prerequisite. Existing physical broker bounds remain separate; a logical test cannot prove physical saturation or internal heap bounds. |
| Actual I2P capture/export/offline reopen and parent-to-I2P child | Current archive30-4: exact2 passes (capture38.949s/98362 bytes; separate local144-byte parent with real child34.756s), all5 events/current source/APKs/cell/original retirement and unchanged base data verified. Older mixed30-3 failure stays preserved. | Selected current API30 real capture/child composition closed; retain exact bytes/source category, no import engine start/no replay. Final independent full-scope review remains; no API36 archive/all-provider inference. |
| Snapshot/reader/grant lifetime, cancellation/recreation/failed clear/local recovery | Current grants30 and adverse children30 each pass all7 against current inputs after clean ordinary restoration. Current quarantined clear36 exact singleton also passes with source/APK/cell/original retirement proof; historical result remains separately scoped. | Current local grants/adverse/quarantined-clear paths are revalidated; keep failed/late clear refusal, one-use child authorization and explicit exact-local-byte recovery. Actual network capture/child composition remains separate. |
| Actual-host bookmark/Link/source labels; Offline snapshot separate; local schema1/data/Raw/B-10 preservation | Bookmark labels36:1 four-locale method; Current Library36:13 passes with actual cell/source/APK/original-retirement proof; historical Library30:13 remains scoped, current30 interrupted after2. Current pure source/parsing regressions pass. | Current API30 Raw label/cold-locale/Reload and I2P-child reader/recovery singleton checks pass; current Library36 all13 passes. Preserve import declared/unknown semantics, exact keys/bytes, transfer and inert attribution contracts; real capture/category composition remains separate. |
| Web selected route, dedicated Onion/I2P with current confirmation/admission/consent, no fallback/replay | Onion Cancel36:1 actual native-backend method; earlier child/grant/visit checks. Current startup36-1 passes all ten methods, including four Onion Open/stale/reuse/Cancel cases and positive JavaScript POST/lifecycle controls. | Current startup30-5 and36-1 each pass all ten methods with actual provider-specific script branches; current native-Tor live30 passes its original five-counterpart method; no independent real onion destination, all-provider or other-cell claim follows. Controlled readiness alone is not native Tor/onion evidence. |
| DNS warning/external-VPN coexistence and bounded suppression research | Later warning decision recorded; public-API audit and actual negative suppression measurements preserved; fresh Astra/high approves only the bounded research disposition. Current ordinary network-display30 passes8 methods, including four-locale passive VPN/Not-tested/no-probe and observer/lifecycle checks; actual ordinary APKs exclude VPN diagnostics. | Current Tor warning36 passes the exact four-locale native method with scripts off/pending/on and Direct hiding. Current I2P notice30 passes four locales/both Tor preferences through real local entry. Current large-layout36-2 passes all four locales at actual font1.6/landscape with keyboard/accessibility controls and verified font restoration. Full-scope review remains open; presentation evidence is not actual VPN/DNS containment. Controlled VPN presentation is not real VPN/DNS protection; no production filter or DNS-protection claim; earlier failed diagnostic gates stay failed. |
| Minimum30 and each additional claimed runtime cell | Actual30/x64/64-bit/4KiB/WebView83 Stop13; current exact production provider/lease admission passes on30/WebView83 and36/WebView133, both actualx64/4KiB. Earlier36 component/Library results retain their scopes. | Current API36 real TLS/resource/epoch/Stop56 now passes with original retirement; ordinary I2P44 and native-form26 classes pass in both claimed cells. No additional ABI/page/provider inference from ZIP alignment, compile success or older phone/API26 results. |
| Adjacent Direct/Tor debugger, Library and Wormhole preservation | Current ordinary debugger30 and36 each pass all13 with source/APK/cell/original retirement; current Library36:all13 passes; older Library30:13 and Direct Wormhole30:5 retain their historical APK scopes. Older six-method live batch has5 preserved failures, including corrected fixture/API defects and historical unattributed native startup failure. Current native-Tor-only30 passes its full original method with five counterparts, actual native readiness/transfer/loss and original retirement. | Affected current ordinary debugger13 both30/36, native-form26 both30/36 and minimum30 Raw singleton checks pass in their exact scope; fresh full-scope round2 review is APPROVE. Current Library36 all13 pass. Current native-Tor discriminator passed its complete original case; do not infer a combined all-six or other-cell rerun. The five Direct passes do not close Tor. |
| Review and integration | Current correction build: debug/test assembly,1240 JVM/0fail/error/skip, lint0errors, actual diagnostic exclusion; three correction methods each30/36 and original retirement. Original scoped runtime/host146+23 evidence is retained. | Fresh-context Astra/high round2 APPROVE for all five selected areas; both round1 findings resolved. Local main squash verified against the exact approved branch tree. Completion-only documentation/status board amended into that one local commit, unrelated work preserved, no push. |

## Acceptance

- [x] I2P request debugging satisfies amended B-12 admission/epoch, bounded logical
  ownership/actual cleanup, STEP/DROP/RUN, current worker-derived expiry warning/
  countdown and clear failure with running timers/shared pooling and no replay.
- [x] Online I2P archiving and archive-child visits satisfy B-4 confirmation,
  snapshot ownership, renderer retirement and proxy barriers; offline imports
  retain their fixed policy.
- [x] Bookmarks/native Links show actual-host destination categories. Ordinary/Raw
  snapshots show Offline snapshot separately from original source category; actual
  captured category survives save/close/reopen, imports stay declared/unknown.
- [x] Web follows the ordinary chosen route; Onion/I2P use dedicated networks with
  required confirmation before new service start, current capability/network/naming/
  readiness/consent and no fallback/replay. Cover onion with global Tor already on,
  ready-engine reuse, Cancel and stale/recreated confirmations.
- [x] Display/save/restore starts no network. Schema1/exact bookmark keys, atomic
  edits, existing library items/Raw bytes, v10 recovery and all transfer contracts
  remain preserved. URL edits update labels locally; Selected-post sources stay inert.
- [x] Under the user's later DNS clarification, visible Tor/I2P warnings explain
  the measured system-resolver hint path and unverified session/VPN protection.
  VPN presence never promotes DNS Not tested; no pURL VPN or active endpoint probe
  is introduced. Existing user VPNs remain usable. Recorded diagnostic outcomes
  remain scoped evidence, not production containment claims.
- [x] Actual API30 and any additional claimed ABI/page-size/WebView-provider
  support have focused composed evidence. Existing API34/arm64 and
  API36/x86_64/4KiB results do not establish those additional cells.
- [x] Required functional verification, independent review and integration are
  complete, with remaining unsupported capabilities recorded explicitly.

## Verification

The following dated entries are the chronological investigation record. Their
intermediate open/approval/pending states are superseded by the current evidence
map, final independent verdict and verified local completion record.

2026-10-18 DNS mechanism revalidation: the prior public-API audit's WebKit classes
are byte-identical to current pinned1.17.1 (SHA256
`ffaed65de4e54658cd2833f19827d165a5f9d70c126f74bcbf1d4bb91eba7e6f`).
Rechecked public proxy/speculative-loading documentation and current Chromium
hint/ResolveHost source. No supported resolver deny/route hook was identified;
moving engine source is not installed-provider/guest-UID attribution. Existing
positive-controlled P-046/P-041/P-049 measurements retain their actual scope.
The [DNS architecture discriminator proposal](../../design/P-053-dns-containment-decision.md)
requests an explicitly opted-in disposable-emulator app-only DNS-VPN trial. It
documents consent/single-slot conflicts, actual route/positive-control/retirement
gates and failure/revoke limits. No VPN service, interface, new forwarding code,
permission or production SPEC amendment has been introduced. Approval is required
by the original request's architecture boundary and B-13; independent work continues.

2026-10-18 first label/startup implementation chunk (not full acceptance):
`DestinationLabels` now projects the existing parsed kind into four-locale native
bookmark rows/drafts and archive Links. Draft updates preserve exact URL/DB state
and announce only changed categories. `ArchiveDocument.sourceKind` preserves the
bounded main MHT source kind; ordinary/Raw opening shows Offline snapshot plus
declared source, without guessing from a virtual origin, outgoing link or base.
The viewer now uses its existing onion confirmation before the controller's first
start with either global Tor preference; existing authorized engines retain the
original readiness/lease checks. No bookmark migration, payload change or new
route owner was introduced.

Actual bounded offline build command: JDK25, existing Go1.26.9/NDK29, one worker,
1536 MiB JVM heap/384 MiB metaspace, ten-minute ceiling, no daemon/parallel build:
`./gradlew --offline --no-daemon --max-workers=1 :app:testDebugUnitTest
:app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` (with the stated
local JVM/Go properties). **PASS3m43s**,142 executed tasks. All **1152 JVM methods
in99 reports pass**, zero failures/errors/skips, including the new source-kind and
Raw virtual-origin/payload-preservation regressions. Debug and test APKs assembled;
lint has zero errors and295 warnings, none in the new label helper/resource files.
Raw log: ignored `.scratch/p053-label-build-1.log` in this worktree. Existing JNI
dependency was actually regenerated offline, not treated as runtime proof.

New/expanded device checks compile but have **not run**: bookmark unsaved URL
labels/recreation/no-viewer-opening across en/cs/es/ru, and actual onion confirmation/
Cancel without native startup for both global preferences in those locales.
Resource-aware `--check` refused before any device action:3760 MiB during the live
build; after actual build completion5773 MiB, below6144 MiB. No memory guard was
lowered, device disconnected, APK installed or emulator started. Runtime, actual
capture/save/reopen, Library list categories and full flow acceptance remain open.

Next archive ownership discriminator: current online capture runs *after* the SAF
picker returns, whereas I2P generation/renderer admission is foreground-bound.
Trace actual picker/background retirement and original saveWebArchive callback/
late-writer ownership before enabling I2P export; simply removing its unavailable
guard is insufficient. Preserve pending retained imports and all original barriers.

2026-10-18 debugger prerequisite investigation:
[exact-artifact resource record](../../verification/P-053-debugger-resource-gate.md).
The pinned Android OkHttp5.5.0 has finite per-header-list and DATA-window checks,
but its actual reader retains32 additional response HEADERS blocks while one
zero-idle-pool Call is held at responseHeadersEnd. The owned loopback host fixture
passes with33,312 retained header characters/zero DATA frames, then actual peer
EOF, both thread retirements and zero pool connections. This is hostile-input
queue evidence, not a heap benchmark or Android/I2P runtime proof. Initial host
platform failure and corrected SDK0/log-stub result are preserved. The resource
policy is not yet satisfied; production debugger remains gated. Investigate
reader-owned metadata/control/body bounds before activation; other scope continues.

Product label/startup implementation and scoped build/JVM evidence exist as above;
there is no new Android runtime acceptance yet. The bounded host-only discriminator
is functional dependency evidence. P-046 final Astra/high
round5 APPROVE and final phone
PASS295.843s were read. Their API34/arm64-v8a/4KiB/WebView154 and
API36/x86_64/4KiB/WebView133 scope does not establish any P-053 extension. P-048
and P-051 are integrated at this base; old review/diagnostic evidence keeps its
original identity and cannot be relabeled as current composed verification.

2026-10-18 preflight: `env JAVA_HOME=<JDK25> scripts/test-local.sh --check` first
failed inside the restricted sandbox (ADB listener denied/KVM hidden). The same
authorized host check passed its memory threshold (8992 MiB available/6144 MiB
minimum) then exited 1 because an ADB device was already attached. No emulator,
build, instrumentation, device disconnection, installation or data/settings change
was performed. This is an infrastructure preflight refusal, not a product failure.
Do not disconnect the existing device automatically or bypass the runner guard.

Pending: executable implementation, JVM/build/lint/runtime validation, resource/DNS
investigation, compatibility cells and independent acceptance review/integration.

## Review and completion

2026-10-18 user explicitly approved “Approve emulator-only DNS-VPN trial” in
response to the concrete architecture discriminator. This authorizes only an
opt-in disposable-emulator diagnostic/consent; production VPN, phone settings and
SPEC B-13 changes remain unapproved. Implement one bounded non-forwarding TUN
reader with synthetic IPv4/IPv6 DNS-only routes and actual closure receipts. First
discriminate resolver/Direct static-off/static-on/dynamic-on interception with
bracketing external positives and ordinary TCP preservation; proceed to actual
I2P composition only if this prerequisite works. A missing positive, alternate
DNS escape, lost original worker or inconclusive observer cannot pass. Use the
existing runner's device/memory/observer guards. Test denial, explicit Stop and
revocation separately; no automatic restart. Pure IPv4/IPv6 parsing/refusal tests
must verify actual response checksums, lengths, malformed-input refusal and
finite boundaries before any emulator execution. No packet forwarding stack or
new production route authority is introduced.

The focused epoch command passed in1m3s: all22 RequestDebuggerTest methods,
debug assembly and lintDebug; zero JVM failures/errors/skips. This is immutable
admission-token component evidence, not production I2P debugger/resource approval.

The approved DNS-VPN discriminator is now implemented only under `app/src/dnsVpn`
and `scripts/test-dns-vpn.init.gradle`, selected by runner `--dns-vpn`. The first
bounded build passed all9 actual packet/refusal/checksum JVM cases but lint found
three StringBuilder API35 uses; replaced by API26 length checks. Corrected build
PASS1m5s, all9 JVM cases, debug/test APK assembly and lintDebug (zero errors,
300 warnings; five new SetTextI18n warnings are the excluded fixed-English
diagnostic UI). Eight host evidence-admission regressions pass: absent positives,
escaped names, missing original reader/peer retirement, lost observer identity,
wrong receipt timing and clock jumps cannot produce scoped acceptance. No Android
execution or DNS-containment result is claimed yet. Source/result/APK identities
are retained in ignored `.scratch/p053-dns-vpn-build-2/evidence/`.

The latest post-build preflight has9858 MiB available and refuses because the
Nokia G60 5G is attached over USB. It was identified read-only and left untouched.
The user answered “I’ll disconnect the phone”; recheck actual device absence
before attempting the emulator. No APK or VPN was installed/started on that phone.

First approved trial executed after actual phone absence: runner build PASS57s,
actual SDK36/x86_64/4KiB/WebView133.0.6943.137. Runtime failed at guarded static-off
with “Original reader still active” (assertFalse(closed)); trial ActivityScenario
was already destroyed when a second ActivityScenario launched the ordinary viewer.
The Activity-owned binding/explicit onDestroy stop retired the TUN before hints.
Therefore six actual external A/AAAA questions for that page are **not** evidence
of a live-guard bypass. Initial premature commentary attributing them to mechanism
failure was corrected after reading the original XML. Keep this run as a harness
failure, not containment success or architecture rejection. Two actual host TCP
echoes passed, the external observer has clean EOF/zero faults/26 questions with
live original Netsim identity, and runner cleanup has zero max/OOM events.
Ignored run `.scratch/local-test-TCKEl6Hv/`; input hashes in
`.scratch/p053-dns-vpn-run-1/`. No phone, production or SPEC change occurred.

Correct the causal ownership error before repeating: retain one application-context
binding in the instrumentation owner across actual viewer launches, keep the same
original service/session, and release it only after original TUN closure/join.
Activity destruction unbinds its own reference; the Service stops its worker when
the last actual binding is destroyed, not when one UI reference goes away. Add
guard-liveness observations around the actual document lifetime and partial
receipt/cleanup reporting on failed runs. Preserve all limits and exact traffic
controls; do not broaden allowed applications or VPN routes.

Corrected diagnostic **stage-one PASS** on the actual SDK36/x86_64/4KiB/
WebView133 cell. [Full scoped record](../../verification/P-053-dns-vpn-feasibility.md)
pins original artifacts, exact method, current source hashes, controls, original
guard/TCP/observer retirement and the failed first run. The same live guard has
82 positive TUN refusals across resolver/static-off/static-on/dynamic-on and both
IP families/query types; zero matching guarded questions in the healthy bounded
outside explicit-UDP53 observer, with22 actual bracketing/unguarded positives.
Actual numeric TCP works before/during/after. No guest-UID/all-DNS, actual I2P,
revoke/crash-window, other-cell or production privacy claim is made. The original
parent-network predicates and fresh public-reseed resolver need actual composition
checks without fake admission or silently changed DNS policy. Ordinary clean
rebuild/exclusion verification is running after preserving original diagnostic
XML/APKs. P-053 remains in progress; no acceptance/integration gate is complete.

Post-trial ordinary clean rebuild now **PASS2m14s**, all1160 JVM methods/99 reports
with zero failures/errors/skips, debug/test assembly and lintDebug (zero errors,
295 original warnings). Both actual rebuilt APKs' DEX files and aapt2 manifest
dumps exclude the diagnostic package/classes, VPN service action and permission.
Original observed Netsim process identities from both trials are retired. Exact
ordinary artifact/checkpoint hashes are in the scoped DNS record. This restores
ordinary build artifacts, not runtime acceptance for the remaining five-area goal.

Next approved-trial discriminator (before more router/browser networking): measure
actual ordinary I2P Start admission before, during and after the same DNS-only
guard. Source requires a validated, unmetered default-network observation; the
stage-one VPN capabilities did not yet show these facts. The guard also refuses
the public-reseed resolver, so Direct hint success cannot establish fresh I2P
composition. Use an excluded SDK36 test with the existing120-second guard and
application-context binding, actual script choice, exact parent facts/current
default-network observations, and positive before/after admission controls. Do not
change metering/validation, initialize router/naming authority, broaden routes,
forward DNS or start a router while admission refuses. Record the actual reason;
a non-NONE guarded refusal fails composition even though refusal itself is safe.
Only successful unchanged admission can justify the later longer actual startup
trial. This avoids silently modifying production network policy to fit the VPN.

Admission discriminator first compilation caught an overbroad checked-exception
declaration in the shared test emitter; narrowed it to its actual JSONException.
No emulator started in that failed build. The corrected run builds successfully
and records real unguarded NONE/validated/unmetered/network100 admission, then
fails to reach the VPN consent dialog. Original screenshot shows the System UI
ANR dialog; original event log records KeyguardService executing-service ANR
(20,111ms), even though dumpsys lastanr reports none. No guarded observation or
I2P/VPN mechanism verdict exists. Both failures and exact APK/XML are preserved.

Use the already-authorized, documented3072MiB/four-vCPU guest profile for this
specific follow-up, retaining5/6GiB host caps, CPU300%,512MiB swap and6144MiB
floor. This is a controlled functional retry with changed guest admission, not
an unchanged experiment or a benchmark. Add a read-only current-boot am_anr event
check before the focused connected task; unknown output/recorded events refuse,
never dismiss the system dialog or stretch consent timing. Record actual guest
configuration. Other runner profiles keep their existing guest settings.

Changed-guest run now reaches the actual guarded observation: before NONE on
validated/unmetered Wi-Fi100; guarded METERED on live VPN102 (validated YES,
unmetered NO, other required signals YES); after original TUN closure/join NONE
again on Wi-Fi100. Router never starts. This is a concrete composition refusal,
distinct from the earlier SystemUI failure. Android's official
[Builder.setMetered documentation](https://developer.android.com/reference/android/net/VpnService.Builder#setMetered(boolean))
specifies that Q+ targets default to metered; false requests inheritance from
the actual underlying networks. Refine only the excluded diagnostic Builder with
that API29-guarded inheritance request. Do not force capability observations or
modify any parent/private I2P predicate. The next source-changed check must retain
actual positive before/after controls, live-guard facts and original cleanup.
Underlying replacement and actual fresh reseed/Start remain later composition
gates; this metadata correction cannot claim them solved.

Archive native-source investigation found a concrete bounded-output discriminator.
Pinned official Chromium133 Java/native/browser/renderer sources are retained with
hashes in ignored `.scratch/p053-archive-native-source-1/`. Android writes the
provided pathname via sequential file writes; renderer Finish closes before its
callback, browser finalization closes before its callback, and the Java path
callback accepts nonnegative reported size. The seek code in these inspected
writers is Fuchsia-only. This motivates an owned FIFO feeding a finite collector
into the existing immutable archive stage; it does not establish installed-provider
behavior or a production ownership guarantee. The ordinary public save API alone
does not supply a byte-limit argument. A proxy-file alternative is unsuitable
without more proof: inspected API26/36 FuseAppLoop rejects reopening an already
opened callback inode, while saveWebArchive opens its pathname itself.

Before changing export ownership, add an excluded local native-capture discriminator
using the production Direct viewer/lease and fixed resource-free synthetic pages.
Use one finite FIFO reader/anchor, explicit kernel pipe capacity and bounded owned
stage bytes, no provider, external destination or user-file path. Fixed cases:
small actual MHT/callback/original EOF plus production parsing;4096-byte output
limit against one fixed larger page, with original writer failure and no excess
stored bytes; cancellation only after positive first bytes, with actual callback,
thread/FD closure and same-inode writer absence. No load/heap campaign. A timeout,
missing native callback or forced diagnostic-process retirement cannot pass.
Keep early-cancel/missing-callback ownership and provider/picker/recreation/I2P
composition as later gates. Production must extend ArchiveSnapshotOwners and the
existing worker; this fixture grants no parallel owner framework or I2P capture
enablement. The original capture-before-picker/background diagnosis remains.

Native capture prototype compiles/lints after correcting the fixture's category
constant to existing Kind.ORDINARY. The host-only fixed POSIX discriminator passes
small sequential FIFO writes/EOF/GetLength0 and exact4096-byte storage refusal
with EPIPE, original producer join and same-inode writer absence; this is not
Android evidence. Installed only official API36 Google APIs x86_64 revision7,
without updating tools/other packages; created a separate project-owned ignored
AVD under `.scratch/p053-runtime-cells/avds/`, preserving the original Play AVD.
Its first actual capture run uses SDK36/4KiB/WebView133, fingerprint recorded in
raw events, and reaches all three methods without recorded ANR. Cancellation is
selected first by JUnit and fails to receive first bytes in8s; no successful
native callback/retirement is proven. The global capture slot stays charged and
both remaining methods correctly refuse instead of creating more native jobs.
This is no native FIFO acceptance and no proof of FIFO impossibility. Original
run `.scratch/local-test-b3l6ds0l/`, source inputs `.scratch/p053-native-capture-run-1/`.

Correct the discriminator before another native attempt: require a successful
actual regular-file capture of the same owned document, run the small FIFO case
first with explicit method ordering, and preserve callback/collector/FD/error
state on failure. Keep the4096-byte output boundary but use one fixed8KiB page
for overflow/cancellation (still larger than the pipe plus its first read), not
an input-size campaign. Unknown cleanup never refunds capacity. No product export
guard or ownership policy changes while this functional prerequisite is unresolved.

User-requested proposal evaluation: fresh-context `/root/p053_proposal_evaluation`,
actual `gpt-6-astra`/high, returned **REVISE — proposal only** on 2026-10-18.
The [recorded report](../../verification/P-053-proposal-review.md) pins the exact
input hashes and findings: mandatory observed-evidence recording including the
existing external/retained capture-reopen path, and explicit Selected-post versus
ordinary-archive/Raw source-action coverage under B-10. The later user decision
supersedes historical setup entirely: retain/derive only actual capture category
on the real MHT/Raw paths, and keep Selected-post source inert. The initial proposal
is archived; the review verdict/hash is unchanged and does not approve revised
implementation. This requested evaluation adds no implementation pre-review gate.
Product implementation has not reached the independent acceptance gate.

No completed-feature commit or integration exists. Keep status in-progress and
regenerate the status board from this ticket.

### Native output reassessment after actual SELinux refusal

The corrected second fixed-input run (`.scratch/p053-native-capture-run-2`, actual
`local-test-qieXul2Y`) disproved the named-FIFO premise. The regular-file native
controls succeeded with939/9446-byte MHTs. Small FIFO capture returned null with
zero bytes; overflow capture had no bytes/callback within its bound. Actual
`Chrome_ChildIOT` AVCs identify `isolated_app` write refusal to the exact
`app_data_file:fifo_file` inode. Cancellation then correctly refused the unresolved
global slot. Three methods failed; this is not archive acceptance. Build/JVM/lint
passed; memory peak5,370,806,272 bytes, no max/OOM events; emulator retired. Exact
APKs, XML, original input hashes and logs are retained. Main APK remains
`62f749f6a56045319b95556449a5bba85d6d01d12064a345bb1dc0acb58645f7`;
corrected test APK is
`a4cde6c49423fb35ade20f0d390d8a3b927e0aa4cc387c4825ff29f56ec9652e`.

Re-traced the actual cross-process descriptor boundary before another experiment.
Pinned AOSP Android16_r1 `private/app.te` permits appdomain-to-appdomain anonymous
FIFO communication, while `isolated_app_all.te` permits transferred app-data
**regular files**, not the named app-data FIFO. Official source/hash receipts live
beside the Chromium source in `.scratch/p053-archive-native-source-1`.
Do not modify SELinux, enable privileged mode, raise limits or retry the same FIFO.
The alternatives are: (a) a bounded anonymous pipe through the same public native
save API, whose descriptor has the permitted application-domain type; (b) a proxy
file requiring proven reopen/descriptor ownership; (c) an unbounded temporary file,
which fails the selected capture requirement. Select one excluded anonymous-pipe
discriminator to distinguish(a) from the observed named-inode denial.

Keep the original writer descriptor as the stable `/proc/self/fd/N` pathname
identity until the actual native callback; neither collector deadline nor cancel
may close/reuse that identifier while a late open remains possible. Closing only
the original reader after positive bytes enforces output refusal with EPIPE.
At callback, open a nonblocking same-inode probe before retiring the stable writer;
require collector join, actual native callback, original descriptor closure and
probe EOF/no writer before refunding the diagnostic slot. A missing callback keeps
the stable identity and slot charged until original process retirement. Preserve
fixed regular-file positives, small/overflow/cancel inputs and hard stored-byte
bounds; no new production archive path or privacy guarantee follows from this
component experiment. Runtime refusal or missing identities rejects the approach.

The [native output investigation](../../verification/P-053-native-archive-output.md)
records the exact failed controls, actual SELinux cause and anonymous-pipe
ownership reassessment. This is a diagnostic gate, not production acceptance.

### Corrected actual VPN/I2P Start admission — scoped PASS

The corrected inherited-metering trial on the new owned API36 Google APIs cell
passed the exact one selected method. Actual admitted/active default networks
matched101/101 before,103/103(VPN) guarded,101/101 afterward, with NONE and all five
required network facts YES throughout. Original TUN closed+joined;19 ignored,
zero refused packets; no engine was started. `.scratch/p053-dns-vpn-i2p-admission-5`
preserves input/APK/XML hashes; actual `local-test-8sUkeRu1` exited0 and retired the
emulator without max/OOM events. The [DNS evidence](../../verification/P-053-dns-vpn-feasibility.md)
records exact scope and prior ANR/metering failures. This clears only that
admission blocker; bootstrap/TCP/routing/hints/revoke/crash and production approval
remain. No B-13 amendment, product VPN or I2P debugger/archive enablement follows.

Anonymous-pipe run3 stopped at compilation: `Os.pipe2` is not in Android's public
SDK. No emulator started and no runtime result exists. Corrected the fixture to
public `ParcelFileDescriptor.createPipe` plus public `Os.fcntlInt` nonblocking
flags; no reflection, JNI helper or hidden API. Preserve run3 as a compile failure.


### Anonymous-pipe actual small capture PASS; overflow assertion correction

Run4 (`local-test-URIdikXX`) passed actual939-byte small capture: native callback
success, valid MHT/source/anchor bytes, no refetch, actual EOF, original collector
join/descriptors closed and same-inode no-writer proof. Overflow correctly retained
4096 bytes and refused byte4097, with native callback null and collector/descriptor
closure. The no-writer assertion incorrectly expected EOF before consuming the
pipe's residual buffered bytes; one residual byte is not evidence of an open
writer. That test failure conservatively kept the slot charged and cancellation
refused; two failures/one pass, not complete archive acceptance. No SELinux FIFO
AVC appeared for anonymous descriptors. Exact artifacts/input hashes are retained
in `.scratch/p053-native-capture-run-4/results`; build PASS1m46s, connected FAILED
2m13s; peak5,373,149,184 bytes, zero max/OOM events, emulator retired.

Correct only that kernel observation: after original native callback and descriptor
retirement, drain at most the original4096-byte kernel capacity, then require an
actual zero read. Extra bytes or EAGAIN refuse; elapsed time never proves closure.
Count residual bytes separately from retained archive bytes. Preserve the same
fixed success/overflow/cancel inputs and original global slot/late-open identity.

### API26 public-observation investigation, before changing admission

Current production refuses below29 in both `I2pRunAdmission` and the private
service, while parent facts mark blocked observation absent below29 and suspension
observation absent below28. These checks must not merely be lowered. Pinned AOSP
Android8.0_r1 source shows public `ConnectivityManager.getNetworkInfo(Network)`
passing the caller's actual UID with `ignoreBlocked=false`; ConnectivityService
queries that exact network, applies VPN/UID network-policy filtering and reports
DetailedState.BLOCKED. Thus lack of the newer callback does not prove that a public
instantaneous UID-filtered query is impossible. However, its UID-rule listener
contains a TODO instead of notifying callbacks, and suspension callbacks are hidden
in that SDK. Data Saver's public broadcast alone does not cover every block cause.
A positive one-time query cannot replace continuous admission/revocation evidence.

Retrieved only the three official framework source files under ignored
`.scratch/p053-api26-network-source/`, with finite2MiB/time checks and exact hashes:
ConnectivityService234027 bytes/SHA256
`b733e3b4467335ddfa98ad50587f167b11095e15db51cb6349e4906ac86975fc`;
ConnectivityManager157041 bytes/
`03d257c7a81a502840135a01a01a22dee5a06291ea0068e6b65cc0b7a633649c`;
NetworkInfo16912 bytes/
`e3e4ebfad0b4ae049ccbb0a8d97a9a0f844fc41fd5a6459f7ae5d84e581e4e42`.
The primary paths are `platform/frameworks/base/+/android-8.0.0_r1/` with
`services/core/java/com/android/server/ConnectivityService.java` and
`core/java/android/net/{ConnectivityManager,NetworkInfo}.java`.

Next inspect an actual API26 provider/native-admission cell before selecting a
legacy implementation. A possible bounded query on the existing observation owner
would require exact network/UID/generation identity, finite freshness, original
worker ownership during blocked Binder calls, independent fail-closed expiry and
actual blocked/suspended/network-replacement/Stop tests in main and private owners.
It must use public APIs only and preserve API29+ callback authority. No legacy
observer, hidden callback, relaxed positive fact or SDK threshold change is applied.

### Production archive integration plan after the output discriminator

If the corrected output cases pass, move the proven primitive into the existing
archive producer flow, not a second archive/session service. The existing single
`ARCHIVE_WORKER` can collect synchronously off-main; native save is posted once to
the exact current renderer on main. Use application context/weak UI delivery so an
unresolved producer retains no Activity/WebView closure. Reserve/prepare through
`ArchiveSnapshotOwners`; cancellation retires UI authority immediately but releases
its Producer only after actual original writer/collector/stream closure. A missing
callback keeps the stable descriptor and original slot/producer charged; elapsed
failure reporting does not admit replacement work. Parse/seal only bounded complete
bytes. The diagnostic's finite pipe residue observation grants no native heap bound.

Capture must precede both SAF and any legacy permission UI that backgrounds I2P.
SAF document grants are available at minSdk26; investigate removal of the obsolete
WRITE_EXTERNAL_STORAGE prerequisite for this owned-stage/document-picker operation
rather than moving the capture after another backgrounding dialog. The picker
result may export only the original immutable receipt, never recapture from a
new/offline renderer or replay a page. Provider cancellation/stalls retain their
actual worker/read ownership. Preserve the successful retained-copy/reopen path,
process-loss refusal, bounded original stages and explicit recreation outcomes.

`ArchiveSnapshotOwners.Ready.commit` currently requires an attached **renderer**
reader; do not fake that attachment to authorize export. Extend this same owner
with an explicit sealed-export/transfer read claim, retaining exact immutable
snapshot bytes and closing transfer readers only after actual streams close.
Separate that claim from an installed local renderer's Committed receipt. Compose
any retained export receipt with I2pVisitActivity's existing RetainedOwner rather
than overwriting its generation owner or base-class archive retention. Decide and
test exact retained-copy accounting before enabling the changed capture action.

For I2P Links, extend the existing one-use ArchiveOnlineActivity grant to an
explicit route kind, exact destination and I2P target; do not launch a raw bypass
Intent. The old boolean Tor preference cannot represent I2P. Preserve same/different
route renderer destruction, native retirement/clear barriers and local recovery
on ordinary snapshots and Raw Library. Grant validation must precede child entry;
configuration retains the original process-local receipt, while process loss or
missing/stale claims refuse and require Import again. A grant authorizes only that
confirmed child entry: I2P still requires its existing fresh explicit Start/Load,
current names/admission/readiness and applicable consent. Ordinary Web retains the
frozen current preference; source category does not select historical setup.
No production capture, child grant or retirement gate has yet been changed.


### Host-only HTTP client bounds trial explicitly approved

The user replied “Approve host-only bounds trial” to the concrete source-pinned
HTTP/2 queue/control ownership discriminator. Execute only that bounded host
experiment from the [approved decision](../../design/P-053-http-client-bounds-decision.md),
retaining HTTP/1.1 and HTTP/2. No shipping fork/dependency change, I2P debugger
activation or production architecture decision is implied. Preserve source/tool
hashes, original resource-owner counters and actual reader/caller/task cleanup;
no benchmark, exhaustion run or unchanged repeated experiment.


Corrected anonymous-pipe run5 passed all three fixed output cases with original
callback/collector/descriptor and finite-residue EOF/no-writer proof. Small939-byte
MHT passed parsing/no-refetch; overflow stored4096/refused byte4097; explicit cancel
followed1173 bytes. No whole-native-heap, production I2P archive or extra-provider
claim follows. Exact [output evidence](../../verification/P-053-native-archive-output.md)
pins source/APKs/XML and prior failures. Build/JVM/lint PASS1m48s; connected PASS
2m19s; peak5,371,031,552 bytes, zero max/OOM events; emulator retired. Proceed with
the existing-owner production integration plan only after preserving artifacts
and returning to clean ordinary APKs.


Clean ordinary return after both diagnostics passed1160 JVM methods/99 reports,
zero failures/errors/skips and debug/test assembly/lint (zero errors) in2m52s.
Actual main/test DEX class definitions and aapt2 manifests exclude DNS service/
permission/classes, I2P admission fixture and ArchiveNativeCaptureTest. The exact
checkpoint is `.scratch/p053-ordinary-after-native-1/evidence/checkpoint.json`.
Lint warnings increased295→300 solely because five ASM dependencies now advertise
9.11.1 instead of9.9; the exact issue comparison shows no removed/other new issue.
No dependency was updated. Main APK SHA256 remains62f749f6…; test73934ed5….
This is build/exclusion evidence, not the still-outstanding label/confirmation
runtime or production I2P implementation gate.

### Approved host trial implementation analysis

The official Kotlin2.4.20 compiler closure is now downloaded in ignored scratch,
checked against Maven's actually published SHA1 sidecars and pinned with SHA256
receipts (three transitive strong hashes also match the official SPDX metadata).
Maven has no SHA256 sidecars for this compiler version; the failed initial request
is preserved, not represented as verification. Exact original Http2Connection,
Http2Stream and TaskQueue sources compile against the pinned Android classes.jar
using its actual `okhttp` module identity and upstream internal-API opt-in. The
first omitted-opt-in compilation failed; corrected baseline compiled without any
source patch. No generated class enters the product.

Apply opt-in controls at those three actual owners only. A host-only thread-local
scope selected before synchronous Call creation supplies one immutable connection
policy; absent scope keeps default behavior. This diagnostic selection is not a
production per-Call integration API. Set the advertised stream window16KiB;
reject unsolicited push before retained push/stream/task allocation; cap retained
header blocks8/aggregate decoded characters256KiB before queue/trailer admission;
cap actual active+pending tasks16 per original HTTP/2 queue before insertion.
Record original stream/queue peak/refusal facts. Header/body/control refusal closes
only affected original work; callbacks/close operations must run outside owner
locks. Never auto-release the held user checkpoint or infer cleanup from timeout.

The queue cap counts original active/future tasks, including recurring ownership;
cleanup idle-latch admission cannot bypass it. No global TaskRunner default policy
changes. Test the fixed32-header overflow first, ordinary default-client behavior
and preserved HTTP/1.1; then add fixed DATA/control/push cases only for distinct
owners. Require original peer EOF, caller/reader/tasks retirement and private-pool
zero, with finite fixture deadlines and explicit held-caller release in cleanup.
This does not cover TLS/attempt/client/global-handle/native-worker ownership or
complete B-12 allowance; no product activation follows from component success.


Prototype correction before any wire result: an overflow callback can originate
while the caller holds a different HTTP/2 owner lock. It must not synchronously
close transport there even after leaving TaskRunner's lock. One original
per-connection terminal task queue is allocated only for the opted-in policy;
an atomic one-use flag admits at most one failure task, whose close runs off-lock.
This fixed extra queue/task belongs in the resource ledger. Preserve the actual
original reader queue for task-retirement observation. Count explicit active-task
rescheduling in admission; normal recurrence transfers its existing active
reservation into future ownership. Recompiled prototype success alone is not a
resource-policy or runtime proof.


A further source audit found a distinct pre-queue owner: HPACK addHeader counts
name/value bytes without field overhead and inserts before checking that byte
limit. Empty name/value literals consume zero byte allowance. The prior seven
fixed wire cases passed their named scopes; they did not prove a complete decoder
object bound. Add an opt-in256-field limit before list insertion in the original
HPACK reader and refuse a fixed257-empty-field block (under1KiB wire input), not
an exhaustion run. Preserve default decoding and both protocols; compile this
original fourth owner with the pinned sources, record peaks/refusal/cleared-list
and original task/transport retirement, then rerun the affected source composition.
This is within the approved HPACK/object-retention trial, not product activation.


The approved [host bounds trial](../../verification/P-053-http-client-bounds-trial.md)
now passes eight composed fixed cases against the final source overlay: header
block/character caps, HPACK field count, positive DATA-window/refusal, actual
control queue capacity/transport closure, no push allocation, default HTTP/2 and
HTTP/1.1. Original peer EOF, caller/peer joins, actual reader/control-task retirement
and zero private-pool ownership are required. Sources/tools/generated classes and
outputs are hash-pinned under `.scratch/p053-http-bounds-trial`. No shipping patch,
complete heap/resource policy, native pause ACK or product activation follows.
No user architecture decision is currently pending for this completed host-only
experiment; a production fork remains a later concrete decision.


For the pending ordinary label/onion-confirmation device checks, expose only the
already authorized3072MiB/four-vCPU guest configuration as optional
`PURL_TEST_GUEST_PROFILE=3072x4`. Defaults and host memory/CPU/swap/admission limits
remain unchanged; unknown profiles refuse before build/launch and the selected
profile includes the current-boot ANR event gate. Check exact spawned arguments,
unchanged host limits and unknown-profile refusal with the existing fake runner
before any real device run. No forced rendering or memory-floor reduction.


The optional guest-profile host checks passed4/4 in3.638s: actual4/3072 emulator
arguments, unchanged host caps and current-boot event capture; unknown-profile
refusal, memory admission and owned cleanup. The ordinary new bookmark-label
method is now running through --full's exact-method selector on the owned API36
AVD; it is not yet recorded as a runtime pass. Complete the matching onion
confirmation test next and preserve exact XML/APK/source receipts.

### Ordinary label device attempt: boot refusal, not product evidence

The attempt above terminated before instrumentation: `.scratch/p053-label-device-1/`
and original runner `.scratch/local-test-OZDxiZK5/` record boot deadline refusal.
Build passed; no app assertion ran. The final input dump has DispatchEnabled=false
and no focused window, although a launcher surface exists. The gray screenshot and
filtered system log do not establish the cause. Peak5,349,720,064 bytes, no memory
high/max/OOM events; the original emulator retired. This was the new AVD's first
writable ordinary boot, whereas the passing diagnostics used read-only overlays;
that is a distinguishing condition, not a proven diagnosis. Preserve its partial
userdata and evidence; do not wipe, extend the deadline or retry unchanged.

### Sealed export ownership implementation analysis

Proceed independently with the existing-owner archive plan. Currently Ready can
publish only after a renderer attaches. Export must instead preserve sealed bytes
through the picker without inventing a renderer or retaining a live I2P route.
Add a distinct process-local Exported receipt to ArchiveSnapshotOwners. Consuming
Ready for export releases its unused renderer reader, retains the exact immutable
session/index and counts the same owner against the existing16-owner ceiling.
It cannot also commit as a renderer. No path/Bundle/process-death restoration or
automatic Library Keep is introduced. Retained SavedWebArchives publication and
the Activity/picker flow remain subsequent integration steps; this receipt alone
does not authorize or enable I2P capture.

Prepare transfer readers on the existing finite preparation slot. Distinguish
their claim from renderer attachment and admit at most one transfer reader per
export owner, including a released reader whose actual lease cleanup is pending.
Retiring/cancelling suppresses new authority immediately; a claimed transfer holds
the original bytes until its provider finally closes all streams and releases the
reader. Untaken/cancelled late preparation is reclaimed without an Activity callback.
Use the existing cleanup worker, manifest identity checks and conservative failure
accounting. Separate receipts are preferable to weakening Ready.commit or faking
renderer attachment; copying bytes into a parallel export registry would duplicate
ownership and is rejected.

Implement the receipt and reader distinction first, sharing current preparation
and cleanup. Verify actual files and held input streams across retirement, no
renderer/transfer authority substitution, one-use Ready consumption, cancelled
late preparation, sequential retry only after original reader cleanup, foreign/
retired receipt refusal and unchanged renderer behavior. Run focused JVM ownership
regressions plus ordinary assembly/lint. Then integrate bounded native capture and
the actual picker/recreation flow before any runtime capability claim.

The sealed-export ownership implementation passed37 focused JVM methods
(18 ArchiveSnapshotOwnersTest,19 ArchiveSnapshotSessionTest), ordinary debug
assembly and lint (zero errors/300 existing warnings),50s. Four new regressions
exercise actual file/stream lifetime, distinct authority, late cancellation and
retry/foreign receipt refusal. Exact sources/XML/APK/lint hashes are preserved in
`.scratch/p053-export-owner-1/evidence/checkpoint.json`. No production capture or
picker flow is enabled by this component result.

For a discriminating next label UI attempt, add an explicit ordinary focused-only
`PURL_TEST_READ_ONLY=1` runner option. Invalid/unfocused values refuse before build;
the disk selection keeps the original deadline, host caps, auto GPU and health
guards and adds current-boot ANR evidence. Three fake-SDK runner checks passed in
4.573s, including selector preservation/refusal/cleanup. Create a fresh owned AVD
with the installed identical image/hardware settings, preserving and hashing the
failed guest's original userdata. Use the disposable overlay to avoid persisting
another partial first boot. This changes a known runtime condition and does not
claim a diagnosis, repair the old AVD or relax a test/product gate. If it fails,
retain evidence and reassess before another device attempt.

The disposable ordinary label check passed its exact method,18.078s, in the real
API36/x86_64 guest (kernel page size4096, installed WebView133.0.6943.137). It covered
four actual locales, draft-host category changes, recreation/original-record
preservation and no monitored viewer launch. It did not exercise WebView transport
or prove broad DNS silence. Build/full1164 JVM methods/99 reports/lint passed1m15s;
connected passed1m59s. Source identity stayed unchanged. Exact XML/APK/input/runtime
receipts are in `.scratch/p053-label-device-2/evidence/checkpoint.json`, original
runner `.scratch/local-test-MQDwMUOT`. Peak5,369,589,760 bytes,1997 high-watermark
events, zero max/OOM events, minimum available2775MiB; preserve that pressure scope.
The original emulator stopped. A late bounded extra TestRunner log read overlapped
retirement and timed out waiting for a device; no result depends on it. Read-only
success does not establish the cause of the earlier writable boot failure.

The pending onion confirmation method has the IsolatedTorProbe marker because its
real native-service absence requires a fresh process. Ordinary --full deliberately
excludes that marker even with PURL_TEST_CLASS; running unchanged would select zero
tests. Permit only this exact known method through that exclusion, keeping the
ordinary default and all other isolated probes excluded. It must remain one exact
method in a separate owned emulator run with fresh app admission, positive result
XML and existing cleanup guards. Test the resulting exact arguments before the
device check; no annotation-wide or class-wide opt-out is selected.

The exact isolated onion method now passed33.176s on API36/x86_64/kernel4KiB/
WebView133, all four actual locales and both ordinary route preferences. Actual
production native backend/controller stayed unstarted, service absent, destination
fixture requests/connections zero and coordinator idle through dialog and Cancel;
the actual viewer was destroyed and preferences preserved. This proves the named
negative flow, not a positive bootstrap/circuit/page visit. Connected2m36s;
peak5,372,461,056 bytes,11182 memory-high events, zero max/OOM events, minimum
available2978MiB. Emulator retired. Exact inputs/APKs/XML/runtime facts and unchanged
failed-AVD userdata identity/hashes:
`.scratch/p053-onion-confirmation-1/evidence/checkpoint.json`, original runner
`.scratch/local-test-VI2Mf67Z`. The first fake selector regression correctly failed
on its old fixture.Test XML generator; corrected fixture plus existing wrong/stale/
hidden-failure checks passed2/2 in24.664s. No zero-test device run was attempted.
See [destination-label evidence](../../verification/P-053-destination-labels.md).

Next production archive work must connect the sealed-export receipt to bounded
native capture **before** launching the picker, keep sealed bytes independently
of the retired I2P renderer, and export only those bytes on the original one-use
picker result. The existing base retention object must compose with I2pVisitActivity's
RetainedOwner; it cannot replace generation ownership. In-flight capture/copy is
cancelled on recreation, with actual original I/O still charged; a sealed pending
picker receipt can retain process-local authority without rerunning capture or
restoring router consent. Process loss refuses without reopening a provider.
Preserve the current successful private SavedWebArchives copy and explicit offline
reopen behavior with owned finite staging/publication; do not silently discard that
behavior or automatically Keep an item in Library to simplify accounting. I2P
capture and child enablement remain gated pending the real composed workflow.

### Native capture primitive extraction and integration order

Move the measured anonymous-pipe primitive out of the diagnostic into a package-
private ArchiveNativeCapture used on the existing finite archive worker. The
pathname is the original stable writer FD; native invocation is claimed once on
main, and the native callback only publishes its result. Original pipe/probe I/O
and finite-residue EOF verification run on the collecting worker. Refusal before
invocation revokes that exact pathname claim before descriptors close. After
invocation, cancellation/overflow/deadline cannot refund the worker or producer
until the actual callback, same-inode no-writer EOF and original FD closure. Keep
the last reader until either actual native bytes arrive or the callback, so a late
native open is not stranded without a reader. Missing callback/unproved retirement
keeps that original worker occupied; no timeout becomes a replacement worker.

The alternative of copying the diagnostic's per-capture Thread into production is
rejected: ARCHIVE_WORKER already supplies the sole collector. Do not perform
descriptor operations in the UI callback or expose Activity/WebView references in
the primitive. Keep the16MiB output ceiling and4KiB kernel pipe; this does not bound
the engine's internal heap. Extract and verify the actual production primitive in
the three changed native output cases first, including original descriptor/EOF
facts. Then connect it to the sealed receipt and picker ordering in the Activity,
preserving the retained-copy publication path. Component extraction does not enable
I2P archiving and does not replace the still-required full integration checks.

First extraction build compiled Java/test APKs but lint refused six public
Os.fcntlInt calls (added API30),1m57s, before any emulator launch. Original evidence
`.scratch/p053-native-primitive-1` / `.scratch/local-test-Tv9qcXdg` is preserved.
An attempted pre-device stop found no live runner because lint had already ended
it; no process was stopped. The initial discovery receipt checker also included
the XML classname/name keys as methods; corrected discovery/source pinning occurred
during build, before instrumentation, with no source change. No runtime pass is
claimed for this attempt.

The installed SDK API database and [official Os reference](https://developer.android.com/reference/android/system/Os#fcntlInt(java.io.FileDescriptor,int,int))
confirm no older public fcntl entry point; fcntlVoid/pipe2 in framework sources are
hidden, not an acceptable compatibility path. Keep the existing pipe/worker/owner
design and add a small pipe-only JNI adapter to the existing NDK build, in its own
purl_archive_pipe library. It only validates original numeric descriptors with
fstat64, sets nonblocking/close-on-exec flags and selects/verifies one kernel page
of capacity (4096 or16384, with existing Java read buffers4096). It creates/closes
no descriptor, thread, network or storage owner and supplies no native admission
or retirement authority. Keep existing guard libraries restricted to their roles;
no hidden API, new framework, minSdk increase or resource-default guess is used.
Build all four packaged ABIs with existing16KiB ELF alignment; actual API26 and
additional page/ABI runtime admission still require their separate checks.

Also retain the original stage output descriptor and require actual invalidation
after stream finally before collect returns; an IOException/closed flag alone
cannot refund a still-valid descriptor. Expand the focused primitive device checks
to include pre-invocation cancellation followed by positive actual FD-number reuse:
a late main dispatch must refuse while the independently owned replacement pipe
still carries its control byte. Preserve the three actual native output cases,
off-main descriptor I/O, bounded residue and original worker retirement.

The corrected production-primitive trial (`local-test-WAkgGi2T`) has now reported
all four actual instrumentation methods passing on API36/x86_64/4096-byte/
WebView133. It additionally verifies the original output FD closure and positive
FD-number reuse before refusing a late claim. All582 pre-launch source/build
hashes remain unchanged; per-method raw results and exact APKs are preserved in
`.scratch/p053-native-primitive-2/evidence/checkpoint.json`. The overall runner
subsequently failed with exit137: the test-package graphics finalizer watchdog
timed out after the four cases, guest system failures interrupted Gradle cleanup,
and the exact systemd journal confirms systemd-oomd killed its resource scope.
No final XML or clean device gate is claimed. Original runner/emulator PIDs are
absent; the identity-checked stop attempt found the emulator already gone and
sent no signal. Keep the captured method results distinct from this overall
failure. No unchanged trial was restarted or resource cap bypassed. The ordinary
clean rebuild/full JVM/lint is now running separately without an emulator after
the repository preflight passed7910MiB and no attached-device conflict. Actual
diagnostic exclusion and the production Activity/picker integration remain due.
The clean ordinary follow-up subsequently passed in2m23s:1164 JVM methods/99
reports, zero failures/errors/skips, both debug APKs and debug lint (zero errors,
300 warnings). Actual DEX/manifest checks exclude archive-capture/DNS-VPN
diagnostics from both ordinary APKs and retain the intended production helper.
All four pipe-library ABIs have16KiB ELF load alignment and APK ZIP alignment
passes; no additional runtime support follows from those checks. Binary manifest
minSdk remains26. Receipt:
`.scratch/p053-ordinary-after-primitive-1/evidence/checkpoint.json`. The topic
status board was regenerated and P-053 remains in progress. The API30 discussion
is not approval to raise minSdk or amend the API26 contract.

### Capture location and retained-copy publication analysis

Current content export writes its native output directly under private external
SavedWebArchives and retains that file after provider success. The earlier plan
put capture under the cache snapshot owner, then contemplated another external
copy/manifest. That creates a cross-filesystem second producer solely because
capture was admitted in the wrong namespace. Instead reuse the existing namespace,
session and global owner registry: import candidates use the cache namespace;
export candidates use a separately locked namespace inside SavedWebArchives.
Both consume the same16 registry reservations and the same preparation/cleanup
workers, with no second registry, provider worker, route or ownership service.
Existing saved files remain untouched. This is a storage-location extension of
the existing owner protocol, not a new product storage format or Library Keep.

The native bounded collector writes only its minted export stage. After capture
and parsing close, seal the original snapshot before SAF. The one-use picker
result copies exactly the sealed bytes. Content-provider stream closure must
precede permanent publication; file destinations retire the temporary snapshot
without a private copy, preserving their current behavior. For a retained copy,
release the exact transfer reader after actual stream finally, wait for original
reader cleanup, then move the same immutable file to a unique .mht name in that
namespace's fixed SavedWebArchives parent. This stays on one filesystem and
avoids a second output producer. Validate original file/root identity and refuse
publication while any producer/reader is live. A publication claim must be made
before cancellation/retirement; cleanup cannot race its I/O. Failed/missing
retirement keeps the original registry slot, never a replacement worker.

The alternatives of an untracked external copy, a parallel copy-owner service,
renaming a cache file across filesystems or silently dropping the successful
private copy are rejected. No saved format/consent restoration or spec change is
selected. Namespace startup cleanup remains exact-identity/manifest/old-lock
based and must not inspect/delete ordinary saved files outside its namespace.
An unavailable export namespace must not break cache imports.

Implement and test session publication first (actual bytes, live-reader refusal,
unknown/existing destination refusal and old snapshot behavior); extend the same
registry to select/clean both namespaces with a shared ceiling and exact receipt.
Then wire capture-before-picker, process-local sealed retention composed with
I2pVisitActivity's preparation owner, one-use result consumption and stream-finally
retirement. Verify actual ordinary and I2P save/close/offline reopen, cancellation,
recreation/process-loss refusal and adjacent routes before enabling I2P export.

The first retained-publication batch passed53 focused session/namespace/registry
JVM methods, assembly and debug lint (zero errors/300 warnings) in55s; evidence
`.scratch/p053-retained-publication-1/evidence/checkpoint.json`. Its source bundle
was captured during lint with no edits since launch, not pre-launch. The brief
correction check then found a real session admission race: a reader could be
admitted after publication checked reader count but before its filesystem move.
Reserve a session-wide publication admission flag under the same lock; refuse
new stages, adoption, readers and second publication until original move I/O
returns. Add a deterministic held actual move regression to exercise those
concurrent admissions, then rerun the affected ownership batch/build/lint. This
is a correction of the new component, not an independent review verdict or an
Activity/I2P enablement claim.

The corrected retained-publication batch passed54 methods (23 session,9 namespace,
22 registry), zero failures/errors/skips, both debug APK assemblies and debug lint
(zero errors/300 warnings) in54s. All543 pre-launch source/build hashes remained
unchanged. Evidence and exact APKs/XML/lint/source bundle are preserved under
`.scratch/p053-retained-publication-2`. The held actual move test verifies that
publication excludes new reader/stage/second-publication admission; actual
filesystem identity/bytes survive publication and later namespace abandonment
cleanup. Other cases verify original lease cleanup, existing file/changed bytes/
retirement refusal, shared16 reservations and retained failed-cleanup ownership.
These are local JVM filesystem checks; Android external storage, SAF, Activity
recreation, I2P capture/children and all other P-053 gates remain open.

Next wire the existing archive worker to reserve the export namespace, invoke the
bounded primitive on the exact current renderer and seal its parsed original bytes
before opening SAF. Retain only the sealed one-use picker receipt across
configuration recreation, composing the base retention payload with I2pVisitActivity's
preparation owner. In-flight capture/copy cancellation retains original physical
ownership until actual finally/acknowledged native retirement. Copy on the exact
current picker result, release the transfer reader only after streams close, then
publish the same original file for content exports or retire it for file exports.
No router/service permission or consent is restored by that receipt. Bootstrap an
unavailable export namespace independently of cache import availability. Preserve
legacy private saved files, make no automatic Library Keep, and verify the complete
ordinary/I2P offline roundtrip before lifting the I2P export gate.

### Approved Android11/API30 minimum,2026-10-18

The user explicitly approved "ok upgrade to30" after the recommendation explained
that this drops Android8–10, removes the API26 legacy-observer investigation and
API26 pipe shim, preserves the Android14 phone, and still requires real API30/
current-Android proof plus the full remaining P-053 work. This supersedes the
original no-minSdk-increase/API26 completion clause. It does not authorize any
privacy/resource/retirement waiver, production VPN or shipping HTTP-client fork.

Apply the narrow contract amendment: minimum supported Android11/API30; B-11/B-12
minimum-cell proof moves from26 to30, with actual current Android/ABI/page/provider
and lifecycle/ownership evidence still required. Update app minSdk and current
agent/testing guidance and runner admissions. Preserve historical API26 results
as historical evidence, not API30 proof. The independent viewerLab module and
unrelated dependency minimums do not define pURL's supported floor.

Use public API30 Os.fcntlInt for the already-owned anonymous pipe's nonblocking/
close-on-exec flags and exact one-page capacity. Preserve original FIFO identity,
role/closure/no-writer proofs and the existing archive worker; remove only the new
API26-only archive-pipe JNI adapter/library. Clean ordinary artifacts and inspect
actual APK minSdk, DEX/manifest diagnostic exclusion and absence of that retired
library on all packaged ABIs. Run meaningful JVM/runner checks, assembly/lint and
actual API30/current-device capture/routing/lifecycle checks. Raising the minimum
does not itself prove any unsupported runtime cell or finish DNS/debugger/archive
integration. All other full-goal acceptance and final Astra/high review remain.


Minimum-floor consistency check found that the offline release verifier still
requires minSdk26 and a separate API26 signing projection with a v3-reference
warning exception. Update its supported-floor assertion and independent signer
projection to30; both full-range and minimum-cell signature checks use -Werr,
with no warning exception. Preserve trusted certificate, single identity, debug-key
refusal, hash/alignment/native inventory and no-publication controls. Update pure
refusal/control tests to accept30, reject26/other SDK contracts, retain different
signer refusal, and reject the retired projection warning. No release is built,
signed or published by this mechanical platform-contract update. Native inventory
and distribution-signed update evidence remain their existing release gates.


The first clean API30 ordinary checkpoint passed1,175 JVM methods across99 reports
with no failures/errors/skips, both debug APK assemblies and debug lint (zero
errors,318 warnings), in2m56s. All1,483 pre-launch input hashes were unchanged at
artifact verification. Evidence/source bundle/APKs/XML are under
`.scratch/p053-api30/ordinary-1`; actual badging reports minSdk30 on both APKs.
Actual DEX class definitions exclude both diagnostic overlays and ArchivePipeNative;
all APK entries exclude libpurl_archive_pipe.so. The production ArchiveNativeCapture
class remains. ZIP16KiB alignment passes; this is packaging, not runtime evidence.
The evidence checker initially used the wrong aapt2 field name sdkVersion; the
actual field is minSdkVersion. Correcting the checker required no source/APK change;
its failed output is preserved. The later documentation/release-verifier-only
platform consistency edits are separately checked by21 passing pure verifier tests;
these do not establish real cryptographic signing or release/update readiness.

The sandbox runner-test attempt failed because host systemd/socket access was
unavailable, before the intended fixtures; this is not application evidence. The
host preflight passed the unchanged6GiB memory/KVM/no-attached-device admission.
The equivalent host fake-runner suite is in progress. The official pinned Google
API30/x86_64 image revision16 is being installed for a separate owned minimum-cell
AVD; no existing AVD or attached phone is changed. New public-fcntl capture and
capture-before-picker lifecycle/SAF/offline roundtrip runtime checks remain pending.


API30 runtime attempt1 (`.scratch/p053-api30/archive-roundtrip-1`, actual
`.scratch/local-test-JhmhuGIA`) failed before instrumentation with exit124 at the
single initial5-second `adb shell input keyevent82`. Actual boot completed and
SDK30/fingerprint/WebView83.0.4103.106 were read; final diagnostic input had no
focused window during launcher/setup transition, no ANR, and later screenshot
showed launcher. The runner retired its emulator. Scope peak3,638,104,064 bytes,
no cgroup OOM events and minimum7,177MiB available. All1,484 pre-launch hashes were
unchanged. No app/native capture result was produced. Preserve this failure.

The boot-completed property does not establish Java input-command startup or
focused-window readiness. Keep one MENU input command (no retries or replacement
commands), but bound it by45seconds instead of5 before the existing independent
45second ANR/focused-responsive-channel gate. This changes only cold-boot startup
patience; the exact health predicates, method/XML admission, host resource caps,
owned-emulator cleanup and no-attached-device guards remain. A nonzero/timeout
still stops before instrumentation. Test an actual fake command lasting6seconds,
its failure cleanup, and existing recorded-ANR refusal; then run the same exact
API30 case against this changed runner, not an unchanged retry.

The changed initial-input runner passed three focused host controls: actual6second
input completion, nonzero-input refusal/owned-emulator retirement, and recorded
ANR refusal before device instrumentation. The previous full85-method host runner
batch passed before this focused change;21 pure release-verifier checks passed.


API30 attempt2 passed the now-bounded single input command, but the unchanged
health parser refused the actual API30 modern window wrapper for45seconds and
correctly stopped before instrumentation. Actual `.scratch/local-test-xMrTZFrJ`,
evidence `.scratch/p053-api30/archive-roundtrip-2`; all1,484 pre-launch inputs
unchanged. No ANR; scope peak4,920,459,264 bytes, no OOM events, minimum6,623MiB
available; original emulator stopped. This is not an app/public-fcntl result.

The recorded dump contains `FocusedWindows` with `Window{hex u0 package/activity}`,
per-display exact matching focused/visible/unpaused/key-capable window metadata,
and normalized `hex package/activity (server)` channel/windowName with
status NORMAL/monitor false/responsive true and empty original queues. The current
modern parser admits only the newer unwrapped name; falling back to the API26
legacy parser would lose the native responsive fact and is rejected. Add a distinct
exact wrapped-modern branch, confined to one dispatcher/display0/focus/window/
channel; preserve modern boolean flags, native responsiveness, actual queue
emptiness, shared terminal ANR semantics and unknown-schema refusal. Duplicate or
contradictory identities/flags/queues refuse. Keep the existing newer-modern and
historical legacy handling unchanged. Derive a fixture from the recorded owned
emulator dump, with positive exact matching and meaningful mutations for false/
missing/wrong/duplicate ownership, responsiveness and queues, then test the helper
and runner before the next changed-runner API30 trial. No health/resource guard
is disabled and no window is manufactured by a probe.

The wrapped-modern helper passed23 health methods, including the original owned
API30 dump and adverse identity/flag/channel/queue mutations, existing newer
modern/legacy handling and terminal ANR cases. Four focused host runner methods
also passed: real wrapped-format fixture through exact device selection, normal
cleanup, ANR refusal and explicit ordinary method admission. Runtime attempt3
will use this changed parser; no product source or resource profile is changed.


API30 attempt3 passed the exact ordinary archive roundtrip method with fresh1/1
XML/no skips/failures/errors. Actual SDK30/x86_64/4KiB, Google revision16 fingerprint
and WebView83.0.4103.106 were recorded; all1,485 pre-launch hashes remained unchanged.
Evidence `.scratch/p053-api30/archive-roundtrip-3/evidence/checkpoint.json` and
[the native output record](../../verification/P-053-native-archive-output.md) state
exact coverage and limitations. The same ordinary APK is minSdk30 with no retired
pipe JNI library or diagnostic classes. Actual capture-before-picker, original
sealed receipt across rotation, one-use provider copy/private publication,
stale-result refusal and separate exact-byte offline reopening with Web category/
scripts off passed, with capture/request/picker counts1. No I2P/Tor/whole-provider/
ABI/16KiB or complete-P053 claim. Scope peak5,370,347,520 bytes, high-watermark
throttling1,120 events, zero max/OOM events, minimum5,147MiB host available during
execution, owned emulator normally stopped. All admission/resource caps remained.

Next run the complete14-method ArchiveTransferDeviceTest class on that actual
minimum cell to check existing file/content imports and the new failure/cancel/
late-callback/lost-receipt/held-provider ownership cases. These discriminate the
new Activity/owner wiring beyond the positive roundtrip and are not an unchanged
repetition of the one-method case. Current Android/public-API primitive and I2P
composition, remaining labels/debugger/DNS/compatibility/adjacent gates, fresh
independent Astra/high review and local single-squash integration still remain.


The complete API30 archive class attempt1 ran14 methods:13 passed, one failed;
this is an overall failure, preserved in
`.scratch/p053-api30/archive-transfer-class-1/evidence/checkpoint.json`, actual
`.scratch/local-test-D0oPSf07`. All1,481 pinned inputs unchanged, zero assumptions/
errors; peak5,370,847,232 bytes/high1,963/max0/OOM0, minimum5,225MiB host available,
original emulator stopped normally. Capture failure, destruction/late controlled
capture, lost sealed receipt, blocked output-reader ownership, existing imports,
file export and rotation/offline positive cases passed.

The failing export/provider roundtrip fixture nests an import ActivityScenario
inside the still-owned exporter scenario. Per-method lifecycle logs show exact
exporter WebActivity@912d730 destroyed while the new importer is active; after
import assertions and inner closure, the outer normal-finish helper calls onActivity
on that destroyed scenario and throws. The earlier sequential positive roundtrip
passed. Correct the fixture to finish/close export before separately launching
import, retaining every provider-closure, immutable/private byte, feedback/path,
actual offline title/bytes/script assertion. Do not weaken the shared cleanup
helper, suppress the exception or alter product behavior to fit a nested fixture.
Also close the meaningful new-flow gap: the old cancelledPickerIsQuiet test has
no pending sealed capture. Add actual native capture -> cancelled picker -> exact
original file/owner retirement, no provider open and no recapture/visit, followed
by stale accepted-result refusal. Rebuild the test APK and run the affected/full
15-method class; no unrelated product edit is needed for these checks.


The corrected minimum-cell archive class passed15/15 methods with no failures,
errors or skips. Evidence `.scratch/p053-api30/archive-transfer-class-2/evidence/checkpoint.json`,
actual `.scratch/local-test-RSllQmuw`; all1,481 pre-launch input hashes unchanged.
Actual SDK30/x86_64/4KiB/WebView83 recorded, exact fresh methods/source/APKs/logs
preserved. Main APK SHA256 remains5f626c508f7e98a7d33f0b6ef78532da20334b5f2b501838026349f0ed45bb00;
test APK3ffa1f17b03168920230183340558518c2a798e7dd621a6ad86f5565ae7702ef.
Actual APK minSdk30, diagnostic/ArchivePipeNative class-definition exclusion,
retired pipe-library absence and ZIP16KiB alignment passed on both artifacts.
Lint zero errors/318 warnings; scope peak5,370,638,336 bytes, high1,835/max0/OOM0,
minimum5,185MiB host available during execution, own emulator stopped normally.
The unchanged caps/admission and GPUauto policy remained. Packaging does not prove
16KiB runtime support. The new sealed-cancel case observes actual original file
retirement, quiet cancellation, no provider opening and stale-result refusal;
existing meaningful assertions remain after sequential roundtrip-fixture correction.

The approved minimum-floor change is now implemented with clean1,175-method JVM/
assembly/lint and actual ordinary archive runtime evidence. This is a full-goal
progress checkpoint, not full P-053 acceptance or local-main integration. Public
primitive actual-native overflow/cancellation on the new floor/current Android,
I2P archive capture/children, remaining labels, debugger resource/worker-ACK work,
DNS ownership/production decision/composition, compatibility/adjacent checks,
fresh independent Astra/high review and the final local one-squash/no-push step
remain. No production VPN, shipping HTTP fork or I2P debugger/export gate is
activated by this checkpoint; the user approved only the narrow platform floor.


### Next I2P archive composition,2026-10-18

Previous goal turn is progress: approved API30 floor and full15-method ordinary
archive-transfer runtime checks changed authoritative code/evidence. Current
production I2P capture and archive children remain gated; no new blocker audit is
satisfied. Rechecked current SPEC B-4/B-12, actual renderer/native-route checks,
I2pVisitActivity retention and current runner/fixture code before continuing.

The shared capture pipeline now owns exact current-renderer admission, generation
invalidation, a single original capture worker/producer, immutable publication,
sealed picker receipts and transfer readers independently of router lifetime.
I2P already exposes its exact current RendererRoute/native lease to canCaptureArchive.
Its Activity now composes retained archive bytes with its retained preparation;
no route, consent, provider URI or renderer is restored by a sealed receipt.
The remaining product gates must be verified without substituting a synthetic
ready flag, direct network, router restart, copied identity or alternate transport.

First run the existing four-case excluded native-output probe on the actual
API30 cell using the public-Os primitive: real small positive, fixed overflow,
explicit cancellation and original descriptor reuse/late-claim refusal. The old
JNI-backed API36 extracted cases/overall OOM failure do not establish this new
implementation. Use the unchanged --archive-capture profile (its existing3GiB/
four-vCPU guest, read-only/no-snapshot cell and5/6GiB/512MiB/CPU300% host caps), exact
fresh four-case XML and original physical-retirement receipts. No exhaustion or
benchmark campaign. Preserve terminal failures instead of an unchanged retry.
After any diagnostic overlay, clean ordinary outputs and verify actual APK class/
manifest exclusion before ordinary/I2P runtime claims.

Then wire the verified shared capture path to I2P in this isolated branch and
exercise actual confirmed Start, exact current generation/renderer/native lease,
explicit Load, native capture, immutable export, cancellation/recreation, actual
Stop/retirement and offline reopen. Reuse the current controller and existing
owned archive worker/registry; no second router, capture queue, grant service or
persistence schema. Public-page availability is an external dependency and a
lookup failure must not become a fake archive or an automatic fallback/replay.
Only final reviewed/verified integration may make the extension available in main.
Archive-child I2P routing/local recovery and all other P-053 areas remain required.


The public-Os native-output probe on API30 produced original actual receipts for
all three native cases and descriptor reuse, but failed overall: three method
passes and one overflow-method failure in its unchanged5second normal Activity
cleanup, under severe host memory/swap pressure. Small939 bytes; overflow retained
4096/observed4097/drained1176; explicit cancel retained4096/drained1173. All three
actual callbacks/collectors/original descriptors/same-inode no-writer proofs were
verified before host stop. Source1,481 hashes unchanged. This is not an overall
pass or I2P enablement. Evidence `.scratch/p053-api30/native-ownership-1/evidence/checkpoint.json`,
actual `.scratch/local-test-esAXhpSw`, original partial method XML/logs/APKs retained.

The3GiB/four-vCPU diagnostic guest reached scope5,578,911,744 bytes, swap near512MiB,
107,580 high events and1,342MiB host available (max/OOM events zero). To protect the
host, attempted identity-checked owned-emulator ADB stop (5s timeout), then sent
SIGTERM only to its exact live-owned systemd scope. Original emulator/launcher
are absent and scope inactive/dead; session ended1. No user process, existing AVD,
phone or production data was touched. Python lacked os.pidfd_open, so that first
unavailable cleanup attempt sent no signal; the supported ADB/scope path was used.
Do not relabel cancellation or missing aggregate XML as green.

The API36 diagnostic's3GiB/four-vCPU choice need not be imposed on the new minimum
cell: the same API30 image has already passed the complete15-case production
archive class with2GiB/two-vCPU. Select that proven smaller guest only for
--archive-capture/expectedSDK30; retain existingAPI36/DNS choices and explicit
3072x4 behavior. This is a finite functional check with a source-recorded changed
resource profile, not an unchanged retry/benchmark. Preserve exact4-method
selection, negative XML refusal, native/FD assertions,5s UI actions,45s health,
pretest ANR events, read-only/no-snapshot ownership and all5/6GiB/512MiB/CPU300% caps.
Add fake-runner controls forAPI30 small profile,API36 retained profile, exact source
hook/filter and missing/skipped/extra/failing receipts, then rerun only after those
controls and real resource admission pass. Ordinary clean/artifact exclusion and
I2P capture/child composition remain subsequent required steps.


The smaller-API30 native profile passed four fake-runner methods (18.612s),
including retainedAPI36 profile/explicit override, source hook/exact4-case selection,
missing/skipped/extra/duplicate/hidden-failure/stale rejection, invalid cell refusal
and unchanged host caps. Real next launch now additionally requires8GiB available
(PURL_MIN_AVAILABLE_MIB=8192); its first read-only check refused at6,790MiB. Do not
lower that chosen trial floor or start another emulator while it is unmet. The
previous run/session/scope are confirmed terminal. Continue host-side preparation.

#### I2P capture integration analysis and test plan

The save picker is an external Activity. Genuine backgrounding can retire the
foreground-only I2P generation before its result returns. Capture-after-picker
therefore asks a retired renderer for bytes; keeping/restarting the router or
replaying the URL would violate B-12. The new shared pipeline solves that causal
ordering: actual native capture/parser/physical producer retirement precede SAF,
then only an immutable one-use local receipt is retained. No route is needed to
copy those already-sealed bytes. A callback before Resume must wait before opening
a provider; returning never restarts a router or recaptures a page.

Prepare an ordinary androidTest-only opt-in I2pArchiveDeviceTest and one small
cross-package test observer for the existing actual-native/picker seams (no
synthetic route, capture result or producer). Share the existing test provider URI
rather than invent a second provider. The normal product gate stays closed during
this host-only preparation/native-probe check. Once that prerequisite is green,
remove the obsolete I2P capability gate in this isolated implementation branch and
retain the authoritative canCaptureArchive/current route/native lease checks at
both admission and dispatch. Update the old unavailable-capability test to assert
actual unready capture refusal, preserving its network/script/request assertions.
Main integration and shipping still require all composed B-4 checks and final review.

The integration test requires the runner-owned ordinary package, expected actual
SDK30/36/x86_64/4KiB and real I2pRunAdmission. Initialize only a positively pristine
local naming store, or preserve accepted entries; use the existing exact published
I2P-project Destination asset, refuse conflicting trusted mappings, and preserve
router identity/names. Use the existing confirmed Start/Load/Stop/retirement helpers,
actual renderer/current native route and real public page response. No fake-ready
flag, source replacement, direct client, auxiliary router, retry timer or alternate
site. A public-site lookup failure remains explicit; at most one separately
recorded explicit Load may check normal recovery, never silent resending.

Observe one actual saveWebArchive invocation, seal before picker, exact MHT bytes/
I2P source category and current preparation. Recreate with the same sealed receipt
and same preparation without a request or restored page. Stop/background the
Activity, require original BACKGROUND/Binder/kernel/writer/native retirement and
identity preservation, then deliver the provider result in STARTED before Resume:
no provider open until Resume. Copy exactly once after Resume while that original
I2P generation remains terminal; stale result cannot recapture/open again. Finish
that viewer before a separate explicit ordinary offline import. Assert exact
saved/provider/staged bytes, separate Offline snapshot/declared Eepsite label,
scripts off/network blocked and no new I2P generation/Tor start/HTTP request.
Record real cell, bounded phases and exact source/artifact/receipt scope. Missing
real readiness/page/native/retirement is failure, not an assumption or substitute.

Use a dedicated --i2p-archive runner selector for this ordinary test, exact method
and explicit expectedSDK, normal2GiB/two-vCPU guest, read-only/no-snapshot ownership,
pretest ANR events and the existing host/build/deadline limits. Refuse conflicting
filters, invalid/wrong cells, stale/empty/extra/skipped/failed XML. Host compile/
JVM/lint and fake selector controls are preliminary only; the actual I2P run,
current Android/adverse extensions/children and full acceptance remain required.

#### API30 public-Os native gate and I2P composition preparation

After the user freed RAM,8GiB admission passed at9,665MiB; actual native launch
rechecked9,753MiB. The changed2GiB/two-vCPU native profile passed all4 exact methods,
zero failures/errors/skips, normal5s Activity cleanup and clean emulator stop.
Actual small939 bytes; overflow4096/4097/drain1176; cancel4096/drain1173. Original
callbacks, collectors, descriptors, same-inode no-writer proofs and actual old-FD
number reuse/late-claim refusal passed. Peak5,371,355,136 bytes; high3,420/max0/OOM0;
minimum5,089MiB available. All1,483 pinned inputs unchanged. Exact source/APKs/XML/
logs/resources in `.scratch/p053-api30/native-ownership-2/evidence/checkpoint.json`;
prior larger-guest failure remains retained. Initial post-run evidence reader used
child testcase nodes on a testsuites root; descendant iteration corrected only the
reader, without changing tests/source/artifacts.

The new ordinary I2pArchiveDeviceTest compiled, and all4 new fake-runner methods
passed(16.638s): exact ordinary selection/profile/cleanup, missing/wrong/skipped/
extra/stale/hidden-failure refusal, wrong actual cell pre-instrumentation refusal,
and invalid/conflicting selection pre-work refusal. Those are host-only checks.
As planned, removed only WebActivity's obsolete all-I2P capture prohibition; its
existing exact current renderer/native lease/destination/I2P route admission and
native-dispatch checks remain. Updated unready I2P entry test to activate actual
Save and require no capture job/picker/request. Clean ordinary JVM/build/lint/APK
exclusion and actual real-I2P capture/retirement/export/offline run are next. No
claim of I2P capture acceptance, children, DNS/debugger/full P-053 completion or
main integration follows from this component result.

The clean ordinary post-admission build passed(2m24s), all1,175 JVM methods/99
reports, debug/test assembly and lint0errors/318warnings. All1,483 inputs unchanged;
actual both APKs report min30, exclude retired JNI and diagnostic class/component
content and pass ZIP16KiB packaging alignment. Evidence
`.scratch/p053-i2p-archive-host-2/evidence/checkpoint.json`. This is host evidence.
The first actual --i2p-archive invocation reached its verified API30/x86_64/4KiB/
WebView83 cell but failed before naming setup/Start: the new test used
InputStream.readNBytes, unavailable on that runtime. The real I2P archive flow did
not run. Original one-method failure XML/source/APKs/logs preserved in
`.scratch/p053-i2p-archive-api30-1/evidence/checkpoint.json`; all1,483 input hashes
unchanged, normal emulator stop, no OOM/max events.

Correction: use a finite ordinary InputStream.read loop in the reused test-only
I2pLifetimeDeviceTest helper. It retains at most the original limit, observes only
one excess byte, refuses zero progress/overflow, and keeps closure with each
original caller. Apply it to actual identity, published-name and archive/provider
reads in the new flow; no production transport/capture/ownership assertion changes.
Production I2P sources contain none of these unsupported stream convenience calls.
Compile/rebuild the changed ordinary test APK, recheck exact APK/source identities,
then rerun the changed test. This is a diagnosed fixture correction, not a hidden
retry of unchanged failures or archive acceptance.

#### Actual API30 real-I2P archive composition PASS

The corrected ordinary one-method run passed(89.203s method; runner exit0), actual
Android11/API30/x86_64/4KiB/WebView83. It explicitly prepared/loaded a real I2P
project page, captured98,362 actual MHT bytes once before the held picker, retained
the original sealed receipt/preparation through recreation, proved original
BACKGROUND/Binder/kernel/writer/naming/native retirement, deferred pre-Resume
provider I/O, exported/published the exact original inode/bytes once after Resume,
refused stale results and separately reopened exact bytes offline with source/
Offline labels, scripts off/network blocked and no new router/Tor/page/recapture.
Identity/names preserved; actual emulator stopped normally; no max/OOM events.
All1,483 pinned inputs unchanged, exact source/APKs/XML/receipts in
`.scratch/p053-i2p-archive-api30-2/evidence/checkpoint.json`. Detailed result and
actual picker/provider/adverse/runtime limits: `docs/verification/P-053-i2p-archive.md`.
The attempted read-only screenshot after completion found the emulator already
stopped; no UI interaction or signal occurred and no image is treated as evidence.

This establishes one actual I2P archive flow at the approved minimum, not complete
B-4/P-053 acceptance. Next verify ordinary unready-entry/Save refusal on this cell,
then finish I2P archive-child grant/renderer retirement/local recovery, adverse
composition and current-runtime/adjacent checks. Debugger finite ownership/pause
ACK, DNS production decision/evidence, remaining labels, fresh Astra/high and local
one-squash/no-push integration remain required. No additional architecture approval
or production capability claim is inferred from this result.

The ordinary I2pVisitActivityTest class then passed exact11 unexcluded methods on
API30, including actual unready Save with no job/picker/lease/request and retained
script/network blocking, local dispatch/HTTPS entry, cancelled Start, naming
refusal, recreation, four-locale progress strings and visible debugger refusal.
One separately IsolatedTorProbe-marked native method was intentionally excluded,
not skipped/counted green. Source1,484 hashes unchanged, exact same ordinary main/
test APKs as the real I2P archive run; normal emulator stop, no OOM/max events.
Evidence `.scratch/p053-i2p-entry-api30-1/evidence/checkpoint.json`, actual
`.scratch/local-test-tqp2coyj`. No emulator or Gradle process from these runs remains.
P-053 remains active; no final review, integration commit or push has occurred.

#### I2P archive-child implementation analysis and ordered plan

Domain/observed cause: native Links already labels parsed I2P destinations, but
ArchiveLinksController rejects them through ordinary .permits(tor); WebActivity
and Raw PrivateLibraryActivity hold boolean-Tor children. ArchiveOnlineActivity
owns the only16-entry/30-second expiring process-local launch grant map. Direct/Tor
children already use current confirmation, parent renderer destruction, availability
observation, proxy-clear/retirement barriers and local byte recovery. I2pVisitActivity
already supplies fixed-route Start/naming/identity/script/Load/Stop/lifecycle owners
and never performs initial navigation. The gap is route classification and entry
handoff, not missing I2P engine/readiness infrastructure. A raw I2P Intent would
skip the existing one-use archive handoff; a new router/registry would duplicate
ownership. Actual minimal-cell capture/retirement/reopen evidence now exists.

Choice: reuse that original grant map, extending its explicit policy to Direct,
Tor and I2P. Keep existing Direct/Tor Intent keys/overloads/startup semantics.
A shared pure local ArchiveChildRoute classifier distinguishes category from route:
ordinary Web follows frozen preference, onion requires Tor, supported I2P requires
its exact I2pVisitDestination/port policy and ignores global Tor. Invalid/unsupported
I2P syntax refuses locally. No label grants routing/readiness. Links confirmation
for I2P says it opens its dedicated local screen, with explicit Start/Load later;
append existing privacy/start choice wording for onion when Tor has not started.

Mint I2P's exact destination/token/component-bound one-use entry ticket only after
the parent's original renderer destroy and coordinator retirement/clear barriers.
Consume it in the existing I2pVisitActivity before initial-entry admission. Compose
that opaque process-local entry ticket into the existing RetainedOwner alongside
preparation/archive for configuration recreation. A lost/forged/revoked/reused/
expired/mismatched ticket cannot admit the child; process loss restores no ticket,
Start, naming authority, scripts decision or GET. Keep rejected-entry lifecycle
initialization safe and refuse Start again at its actual action boundary. Existing
explicit I2P confirmations and current owner/admission checks remain authoritative.
Offline parent selection/confirmation starts no I2P engine or Tor for an I2P link.

Extend both existing parent paths to the explicit policy. I2P always differs from
an ordinary offline parent's frozen Direct/Tor policy, so preserve immutable bytes
while suspending/destroying its renderer. Raw retains its original retirement path.
Missing/blocked/quarantined/failed clearing cancels with local recovery; no native
lease is stolen. Another online owner's conflict is still refused by existing
I2P Start admission. Pending confirmation cancels on parent pause/recreation/close,
source replacement, user cancel and stale Tor generation, without delayed launch.

Alternatives: a second I2P grant registry adds an unauthorized admission owner;
a new Activity subclass adds manifest/retention plumbing without new authority;
extracting/rebuilding all Direct/Tor registry machinery widens an already-working
path. Extend the existing owner and reuse existing enum policy, rather than those
options. This is authorized B-4/B-12 implementation, not a production VPN/fork/new
product contract. No spec amendment is proposed.

Risks: accidentally inheriting globalTor for I2P; stale ticket surviving process
loss or destination mutation; dropping composite archive/preparation retention;
starting an engine from offline confirmation; launch before actual destruction or
proxy clearing; Raw renderer/readers surviving; changed Direct/Tor startup grants;
misleading GET/start wording. If a grant cannot be consumed safely before initial
entry, or actual barriers cannot be proved, keep that path gated and investigate
its original owner instead of inventing readiness/cleanup substitutes.

Order/checks: (1) pure route helper plus meaningful destination/preference/invalid
matrix; (2) extend original grant owner and I2P ticket/retention/action admission;
(3) parent/Raw policy and localized confirmation; (4) compile/JVM/build/lint, then
exact device grant tests (single use, wrong target/policy/destination, expiry,
revocation/capacity, recreation/process-loss refusal), no-start/GET UI and actual
parent destruction/retirement/pending-clear/cancel/local recovery tests. Reuse
existing Direct/Tor/onion ownership/retention suites and Raw owner coverage.
Then an actual real-I2P child Start/Load/Stop and explicit parent offline recovery
must compose with current native ownership on API30/current Android. Component
host tests do not remove any B-4 gate or establish full P-053 acceptance; adverse
capture, remaining labels/debugger/DNS/compatibility and final Astra/high remain.

The explicit archive-child policy helper and original-registry/I2P entry/retention
integration compile, and all4 focused JVM route cases pass(0.147s), including frozen
Web preference, published valid onion, supported exact I2P independent of globalTor,
and invalid aliases/ports/targets. Initial host command also compiled existing
androidTests(27s build). No child runtime claim follows. The new ordinary
ArchiveChildGrantDeviceTest adds actual single-use/exact binding, tampering,
wrong-policy/revocation/controlled-expiry, shared16-capacity, actual local entry/
recreation/cancelled Start, mutated-Intent action refusal and revoked-entry Activity
checks. It supplies no ready route/router and does not claim actual OS process loss.
Prepare a pinned complete JVM/build/lint checkpoint and run that exact class on the
owned API30 cell before parent/Raw/native and real-I2P child composition.

The complete JVM suite passed1,179 methods, but the first child-grant host command
stopped at new androidTest compilation: its cross-package test called package-private
I2pController.get(). This is a fixture visibility mistake, not a production admission
failure. Original source pins unchanged and failure/JVM evidence retained under
`.scratch/p053-archive-child-host-2`. Correct only the test observer to reflect the
existing package-private getter; do not widen controller visibility or mint authority.
Rebuild ordinary APKs and complete lint; retain the passed JVM result for unchanged
production/helper sources with explicit provenance.

First actual grant class:7methods,5passes/2failures, normal emulator stop/no OOM;
original source/APKs/XML in `.scratch/p053-archive-grants-api30-1/evidence/checkpoint.json`,
all1,487 source pins unchanged. Both failures stopped at the same newly invented
initialNavigationPending=false assertion, before their recreation/mutation checks.
That generic field is not I2P navigation authority: WebActivity.loadInitialPageIfReady
explicitly excludes isI2pViewer(), I2pVisitActivity.initialNavigationAllowed always
returns false, and refreshI2pRoute discards the generic pending flag when acquiring
a prepared route. The prior actual real-I2P test proves zero page requests until
explicit Load. Do not change production simply to match a non-authoritative flag.

Correct the new test to assert the actual I2P initial-navigation hook is false,
invoke the real automatic-loading entry and retain no preparation/current controller
change/disabled Load/script-network refusal/zero request checks. No existing product
or test assertion is weakened to conceal an observed request; no request occurred.
Rebuild only the changed test APK, preserve main/JVM/lint provenance, then rerun the
changed exact class. Five passes include actual revoked Activity entry finishing
without preparation/request, plus one-use/bindings/tamper/expiry/capacity tests;
none alone establishes parent/native or real-I2P child composition.

The corrected actual grant/entry class passed all7 exact methods on the Android11
emulator, runner0/normal original emulator stop, no max/OOM events. Source1,487
hashes and exact production/test APKs verified; main remains byte-identical across
the assertion correction. Single-use/bindings/tamper/revocation/controlled expiry/
shared capacity, actual ticket retention/recreation, cancelled Start, changed-Intent
Start refusal and revoked Activity/no-request checks passed. Evidence
`.scratch/p053-archive-grants-api30-2/evidence/checkpoint.json`, actual
`.scratch/local-test-0l1Cn0K4`; detailed scope/limitations in
`docs/verification/P-053-archive-children.md`. This local fixture reports no extended
provider/page-size or OS process-kill claim. Complete-source test/APK provenance is
recorded in host-4; unchanged JVM1179/lint from host-2/3 are not called freshly rerun.

Next implement actual offline parent -> fixed I2P child -> real Start/Load/Stop ->
explicit local recovery using the real coordinator and original renderer/readers,
plus controlled adverse/Raw/Direct/Tor adjacency. A bounded concrete test outline
is retained in `.scratch/p053-archive-child-real-test-plan.md`; no substitute route,
page, callback or router readiness may produce acceptance. The previous goal turn
and this continuation both made authoritative implementation/evidence progress;
no blocked audit applies. Main is unchanged and full P-053 remains active.

#### Real archive-child composition test sequence

Continue from the verified shared grant/entry implementation. Add one second exact
ordinary opt-in I2pArchiveDeviceTest method alongside the actual capture regression;
--i2p-archive must require both fresh methods, not merely accept a selected class or
count. Retain the20minute aggregate device/25minute scope ceilings, actual expected
SDK30/36/x86_64/4KiB/provider facts, read-only2GiB/two-vCPU guest and raised8GiB host
admission. Method order must not matter: preserve identity/names, refuse existing
live workers, initialize only pristine accepted names and require current admission.

Use one actual standalone local snapshot with an exact public I2P-project anchor.
Assert its bytes/index/Unknown source (an outgoing I2P link is not source origin),
fixed offline settings and zero admitted requests. Listing/selection/cancellation
must start no engine/child. Delete its original source after import. Existing test
seams only observe original WebView destruction and child launch; record facts in
observers instead of throwing before resource release. Require the original reader
live at post-destroy notification then released before launch, no parent renderer,
same committed bytes and real coordinator IDLE. Supply no replacement coordinator,
route, renderer, callback, page or I2P readiness.

Use the actual monitor-returned child, bounded main observations/actions and its
ordinary Start/identity confirmation, real readiness/native lease, separate Load,
real loaded page, explicit Stop and original STOP/Binder/kernel/writer/naming/native
retirement. Do not open a second ActivityScenario as a substitute child. Finish
that exact child; the retained parent stays suspended through return/recreation.
Only explicit local display reconstructs the exact owned bytes/index with fixed
settings and no new generation/Tor/admitted HTTP replay. Original capture test keeps
its exact BACKGROUND cause assertions; use an expected-cause overload for STOP.

Retain observer ownership, preferences and cleanup of only proven test-owned
Activities/source files. Compile and validate the updated exact runner/failure
controls before real launch. A failure is not skipped or replaced with another
site/route/automatic retry. Actual DocumentsUI, adverse/Raw/adjacent/current-runtime
extensions and DNS/debugger/final acceptance remain separately required.


The previous short clarification/acknowledgement turn made no implementation
progress. This continuation revalidated the worktree and advanced the actual child
composition test and strict runner controls. Host-5 compiled the new real-parent/
child test APK with unchanged production APK and complete1,488-input source closure.
Its first fake-runner control correctly rejected a comma-separated method selector:
this AGP/installation engine serializes arguments with commas and drops the second
method. Preserve that failed control log. Select the existing class containing
exactly the two explicit methods; the independent fresh-XML verifier still requires
the exact two names/count, no duplicate/missing/skip/error/stale outcome. This is a
runner encoding correction, no replacement of the actual functional checks or new
suite/route/test readiness. Rerun the changed controls before real launch. JVM1179
and lint0errors/318warnings retain their earlier unchanged-production provenance.


#### Actual two-method API30 archive/child composition passed

The corrected runner's four focused controls passed, including first-only and
replacement-duplicate XML refusal. Ordinary test APK compiled with host-5 actual
minSdk30/diagnostic/retired-JNI/ZIP16KiB inspection, unchanged production main APK.
Then --i2p-archive passed both exact fresh ordinary methods on actual Android11/
API30/x86_64/64-bit/4KiB/Google WebView83.0.4103.106. Original capture regression
again exported98362 sealed bytes after BACKGROUND retirement/offline reopen.
The new actual parent child flow passed: native Links Cancel makes no visit;
original WebView destroy then original reader release before one child launch;
actual coordinator IDLE and same immutable committed bytes. Monitor-returned
I2pVisitActivity had no preparation/request until explicit Start, real readiness
and separate Load. Actual public I2P page loaded,4 admitted child requests/scripts
off. Explicit Stop verified original STOP/COMPLETE, Binder death/kernel identity
absence/writer+naming release/empty renderer owners and preserved identity/names.
Exact child finish returned to suspended parent; actual parent recreation still
had no renderer. Explicit display recovered144 exact bytes/index/title after
original source deletion, fixed offline settings/Unknown source and parent0
requests, child4 unchanged, launches1, no new generation/Tor/replay.

Evidence `.scratch/p053-i2p-archive-api30-3/evidence/checkpoint.json`, actual
`.scratch/local-test-deZmw1PW`;2tests/0failures/0errors/0skips,1,488 source hashes
unchanged, exact APKs/logs/events/resource/health/PCAP retained. Runner0, normal
original emulator stop/PID2853186 absent, peak5,371,199,488/high2203/max0/OOM0,
minimum6885MiB available. Existing caps/read-only2GiB/two-vCPU guest, admission
above8192MiB retained. Main f8f2bf9a489d12c306970aa53dd6670d93a85eb335e20ddce1d3f6a4ab22f094;
test7d006cdca4a479d74db6918520a107975a1fa9461e1102afda450decbe0a4ecb.
JVM1179/lint0errors318warnings retain earlier unchanged-source provenance; runner
phase1 passed with relevant up-to-date tasks. This is not an all-provider/cell,
actual DocumentsUI, DNS-isolation, debugger or full P-053 acceptance claim.

Next use existing ViewerArchiveRetentionDeviceTest adverse/Direct/Tor/onion cases
and PrivateLibraryDeviceTest Raw link case rather than duplicating proven owners;
add I2P-specific pending/clear/cancel/recreate/launch-failure/Raw ownership checks
where route policy differs. Concrete causal/ownership outline retained in ignored
`.scratch/p053-i2p-child-adverse-next-analysis.md`. Library list category projection,
complete debugger resource/worker ACK proof, DNS production decision/composition,
current runtime/adjacent checks and final fresh Astra/high/local squash remain.
This continuation made implementation and actual runtime-evidence progress; no
blocked audit applies. No staging/commit/main integration/push occurred.


#### Complete-source HTTP bounds build discriminator

After actual archive/child runtime and verified original emulator retirement,
continue the already approved host-only source-pinned HTTP trial. The earlier8
fixed cases compiled four modified original owners against the exact published
classes; that does not establish a maintainable complete-source build. Inventory
already identifies173 Kotlin sources (commonJvmAndroid154/androidMain19), actual/
expect pairs, SDK37.1 Android APIs, annotations/Startup and optional JSSE providers.

Build the complete baseline from the official5.5.0 source JAR with verified tool/
dependency closure, preserving its platform implementations and optional provider
classes; do not omit them or substitute published OkHttp classes as output owners.
Retrieve exact upstream release catalog/build metadata from the official project
and missing optional compile dependencies only from official Maven distributions,
with finite byte/time limits and SHA receipts. Existing SDK/cached Startup/
annotations/Okio inputs have inventory hashes. Compile under bounded512MiB heap/
192MiB metadata in the same host caps, no emulator/heavy concurrent job. A missing
API, multiplatform compiler error or version conflict is a discriminator, not
permission to drop platform code. Then apply the already trial-proven four-owner
patch to the same full source and repeat the fixed hostile/control/cleanup cases
if complete-source output permits it. No throughput/heap-exhaustion campaign.

All inputs/output/scripts remain ignored scratch, no shipping dependency/fork,
debugger enablement, alternate transport or new production architecture. This
trial prepares the concrete maintenance/license/source/update/runtime choice
required before production approval; successful host build is not Android TLS,
ABI or full finite resource/worker-ACK policy proof.


The complete-source HTTP discriminator passed. Actual official source173 Kotlin
files (154common/19Android) compiled without published OkHttp classes/friend paths,
then the exact original4-owner patch+selector compiled all174 sources/405classes.
All8 unchanged fixed wire/control/cleanup cases passed using only that source
output (no published OkHttp classes on runtime classpath). Original fixture and
patch SHA256 pins match the earlier accepted trial; source/input/class/result
hashes and1204 artifacts are pinned in full-source-accepted-input-artifact-sha256.
Exact `.scratch/p053-http-bounds-trial/full-source-checkpoint.json` and updated
HTTP trial evidence record commands, scope, warnings and all receipts.

Official release metadata resolves exact optional-provider compile dependencies.
Initial util/TLS1.85.2 lookups404 are retained; the actual BouncyCastle BOM pins
bcprov1.85.2/util1.85.1/TLS1.85. Official SHA256 sidecars verified these plus
Conscrypt2.6.2 and animal-sniffer1.27. Existing pinned K2compiler2.4.20 is retained;
upstream2.2.21 Gradle/AAR/resources reproduction is not claimed. All original
Android/optional-provider/expect-actual sources remain. The host's SDK_INT0/no-op
Log stubs are unchanged and grant no Android TLS/ALPN/native/finite aggregate
policy evidence. Commands terminal0, no emulator/heavy concurrency, existing caps.
No shipping fork/dependency change or debugger activation is approved by this.
Complete ledger/TLS/connection/disposal/native pause ACK work, explicit concrete
production-maintenance decision and all remaining full-goal gates still apply.

#### I2P archive-child adverse implementation sequence

The previous goal turn made authoritative progress: exact real capture/child
composition and complete-source HTTP host results are retained, all handles
terminal. Revalidated branch/source state before this continuation; no blocker.

Add an ordinary, local-only ArchiveI2pChildDeviceTest. Existing Tor retention tests
already exercise their route/transport generations; retain those adjacent checks.
The I2P policy must independently invalidate its pending operation after Cancel,
real pause/resume, recreation or parent finish. Hold only the final launch using
the existing deferChildLaunchForTests flag, after actual old WebView destruction
and original reader release. Capture the original PendingChild object and invoke
its real progress method after invalidation; stale authority must make no child,
router/Tor or request. Explicit local display recovers identical bytes/index after
the source file is deleted. Separate exact methods identify each failure path.

A launch-failure case throws only a controlled ActivityNotFoundException at the
existing real before-launch seam, after actual parent retirement. Preserve exact
intent, require revoked one-use I2P grant, one attempt/no queued replay and same
committed bytes available only through explicit local recovery.

For real proxy-clear ordering, wrap the original Android backend without replacing
its apply/clear effect. Install a test-owned coordinator only after original IDLE;
create one explicit test-owned WebView and real Direct fixed-route lease, destroy
it and release only after destroy. Hold the original provider-clear completion
once. While actual coordinator remains CLEARING, confirm the I2P archive link and
require pending/no child; Cancel or recreate invalidates it. Release that original
completion, await actual IDLE/native runtime EMPTY, then invoke stale progress and
require no delayed launch/request. This is controlled completion delivery with
real Android proxy and native broker retirement, not I2P readiness or a naturally
hung provider. Restore the previous idle coordinator and release held callbacks
before cleanup; never replace an active unrelated owner.

Four-locale displayed Links/category/exact I2P startup/Load confirmation checks
remain local and Cancel leaves the current renderer. Use the existing language
preference/localized Activity context, not fabricated resources. Keep bounded main
actions, source/observer ownership and test-owned-file cleanup; no production
behavior/source change is planned unless these checks reveal a reachable defect.
Compile/build, then run exact local class on owned API30 under the8GiB admission
floor and existing caps. Follow with existing adjacent/Raw and actual current
runtime work; a local-only class does not repeat the proven real engine test.


The first adverse test APK compiled (host-1), with unchanged production bytes.
Before real execution, tighten its cleanup: restoring the original coordinator
must itself require current IDLE, even after a preceding cleanup wait fails.
Never hide/orphan an active test coordinator merely to continue teardown. Rebuild
this meaningful test-only correction before launch. Also add the Raw I2P fixture/
method through existing provider and Library helpers: original Not scanned/Raw
storage decision, exact immutable MHT/source-Web versus outgoing-I2P category,
Cancel stays local; confirmed dedicated entry has no preparation/GET, original
Raw renderer/readers retired, cancelled Start starts no engine, and return/recreate
retains original Raw/review/physical bytes with only explicit local redisplay and
no provider replay. Delete only this test's pending decision. Reuse existing
Direct Raw method separately; do not substitute its controlled HTTP page for I2P.


#### Minimum-cell I2P adverse and full Library UI results (2026-10-19)

Host-2 compiled the tightened teardown and new Raw I2P fixture/method. Actual APK
minSdk30/DEX-manifest diagnostic exclusion/retired JNI/ZIP16KiB checks pass, unchanged
production APK/JVM1179/lint0errors318warnings provenance. No production code changed.
Exact ordinary ArchiveI2pChildDeviceTest passed7methods on the read-only API30
emulator: pending Cancel, actual pause/resume, recreate and close; stale original
progress makes no child/engine/request. Original renderer/reader destruction and
same-byte explicit recovery after original source deletion pass. Controlled real
launch failure revokes the grant/consumes one attempt. Delegated actual Android
Direct proxy/native broker clear with one held original completion blocks I2P
launch; Cancel/recreate then original clear/IDLE/EMPTY cannot revive authorization.
Four actual locales show Eepsite/exact Start/Load confirmation and cancel locally.

Then full PrivateLibraryDeviceTest passed12methods including new Raw->I2P exact
entry/cancelled Start/reader retirement/return+recreation/explicit same-byte recovery,
original review/storage bytes and once-only provider/child. Source Web versus
outgoing I2P remains distinct. Other methods preserve Direct child GET/body/header
rules, actual complete4M pixels and EXIF6/8 baseline/progressive JPEG cases,
selection/edit/Keep/Delete/reopen, four locales, provider cancellation/refusals.
No fake engine or I2P readiness supplied; Direct uses its existing controlled HTTP
adapter. Only test-owned pending data/files/Activities changed and were cleaned.

Exact checkpoints `.scratch/p053-archive-adverse-api30-1/evidence/checkpoint.json`
and `.scratch/p053-library-adjacent-api30-1/evidence/checkpoint.json`, actual
local-test-M7GrfHs9/local-test-iOvaFIpD. Both1,489 hashes unchanged, exact7/12method
sets/0failures/errors/skips, runner0/normal original emulator absence/no OOM.
Guest SDK30/x86_64/getconf4096/fingerprint/WebView83 independently observed; these
local classes do not separately assert process64-bit/page facts. Adverse peak
5,370,658,816/high2323/min5796MiB; Library5,374,857,216/high2616/min6067MiB. Original
8GiB admission and5/6GiB/512MiB/CPU300%/2GiB-two-vCPU/read-only caps retained.
Full scope/limitations/artifact hashes in updated archive-child evidence. One
initial --check invocation correctly refused full-run-only class selectors;
correct standalone --check passed before real launch, no device/build started by
that refusal. All live command handles are terminal; no unchanged retry.

Continue failed/quarantined/further Raw adverse and broader Direct/Tor/onion/
Wormhole/current-runtime gates. The approved DNS trial's next original-owner
bootstrap discriminator is in ignored p053-dns-i2p-composition-next-analysis.md:
actual source pins InetAddress reseed DNS, so the all-refusing guard may prevent
fresh bootstrap; prove it rather than cache/override/bypass it. Prepare required
concrete production architecture decision after actual evidence. Library-list
projection analysis in ignored p053-library-category-projection-next-analysis.md
traces original worker/digest/88MiB Raw reservation and overlapping Keep ownership;
finish that analysis before implementation. Debugger finite ledger/worker ACK and
shipping-maintenance decision remain, along with final fresh Astra/high/local squash.
Current goal turn made implementation and19 actual device-case progress; no blocked
threshold applies. Goal active; no staging/commit/main integration/push.

#### Actual fresh I2P bootstrap under the approved DNS guard

The previous goal turn made implementation and19-device-case progress, with both
owned emulators and all handles terminal. Revalidate source and preserve those
results; goal active, no blocked audit. This continuation targets the DNS critical
path rather than substituting more local labels for the unresolved mechanism.

Source cause: I2pReseedBootstrap.fetchCounted calls the original counted TLS
channel whose default resolver is InetAddress::getAllByName. Fresh initializing
I2pRouterRuntime requires that pinned stormycloud reseed. The diagnostic guard
refuses all selected-app DNS, not only page hints; its current receipt filter
records synthetic names only. A fresh blocked seed lookup is a likely real
compatibility failure of the candidate, not permission to forward/bypass it.
I2pRouterState enrols only after successful bootstrap/tunnel establishment; an
interrupted first identity is intentionally preserved/refused on later Start.
Therefore do not reset it or use a second fake-fresh Start to manufacture a
positive after the guard. Existing same-source ordinary fresh I2P successes are
baseline evidence with their exact scope, not guarded success.

Add one separate excluded --dns-vpn-i2p-bootstrap method/profile, retaining
120second TUN lifetime/512 packets/256 receipts and existing runner ceilings,
2GiB/two-vCPU read-only minimum cell,8GiB host admission, exact fresh XML and no
phone/production VPN. Add only the fixed original reseed hostname to diagnostic
receipt observation (no forwarding or packet-policy change; no arbitrary names).
Before VPN, one bounded original resolver thread must positively resolve that
exact public seed name and actually retire. It cannot preload the later fresh
private VM's Java cache; in all cases require that original worker's real seed
question reaches and is refused by TUN, so a cached/bypassed lookup cannot pass.

Require a positively absent router root/no existing private worker, current
ordinary admission/native readiness capability, and positively uninitialized
empty naming setup or preserved existing naming authority. Establish actual VPN
consent/interface before separately confirmed fresh Start/first-identity checkbox.
No Load/page, resolver replacement, alternate seed, injected state or readiness.
Require original preparation/worker/stage=https-fetch, positive A/AAAA seed TUN
receipt and actual terminal retirement, Binder/kernel/writer/naming/native barriers.
Record original terminal cause/phase, zero destination requests and exact remaining
identity/enrolment facts, preserving identity/names/files unchanged thereafter.
The discrimination is negative compatibility evidence, not containment acceptance.
If it unexpectedly reaches readiness, expires guard, never reaches seed or fails
other admission, record inconclusive failure; do not convert it to a skipped/pass.

Stop original TUN only after I2P retirement; require close+join/interface removal,
no automatic generation or page replay and preserved newly created authority.
Restore preferences/own UI/bindings only, never delete identity/names. Check exact
runner selection/refusal controls before real execution. Diagnostic build must be
followed by clean ordinary rebuild and actual DEX/manifest exclusion. Use the
actual result to prepare the required concrete production architecture decision;
no new shipping VPN, DNS forwarder, engine or B-13 amendment is authorized here.

#### Actual DNS/I2P negative result and next decision

The new diagnostic compiled and all4 exact runner controls passed. Actual owned
API30/x86_64/64-bit/4KiB/WebView83 trial completed1method/0failures/errors/skips,
8.396s, source1,490 hashes unchanged, original emulator absence/runner0/no OOM.
The result is INCOMPATIBLE_FRESH_BOOTSTRAP: before-guard seed resolution returned4
addresses; fresh original private worker reached https-fetch and its actual seed
A/AAAA questions were refused8times in the TUN. It retired PROCESS_LOST/COMPLETE,
Binder/kernel/writer/naming/native barriers intact, identity present/unenrolled/
unchanged, names exact. TUN20packets/8refused/12ignored closed+joined after engine
retirement, no failure/revoke/deadline/restart/page. Exact checkpoint and original
source/APK/receipts `.scratch/p053-dns-bootstrap-api30-1/evidence/checkpoint.json`,
actual local-test-4NRF9OQH. The result is not working DNS containment or permission
to allow a hostname-based packet bypass. Original source/worker/stage attribution
is scoped separately from missing guest-netd syscall traces and encrypted DNS.

Prepare the concrete emulator-only extension in the existing DNS decision: retain
the original worker/fetch/TLS/seed owner but test public Network-bound resolution
for that fixed original bootstrap only, under exact preparation/network/window
capability, with all page/TUN hints still refused. No new raw DNS implementation/
server/forwarder/protected-socket stack is selected. API docs support the direction
but do not establish VPN permission, retirement or privacy. This requires separate
approval because it extends the refusing-only trial's architecture; production VPN
and B-13 remain unapproved. Finish the reviewable proposal, ask via existing user
input flow, and continue independent ordinary clean/exclusion/full-JVM checks.
Other labels/debugger/runtime/adjacent/final-review/integration work stays active.


#### Approved network-bound bootstrap extension — implementation analysis

The user explicitly answered “Approve emulator-only extension” on2026-10-19.
This approves the exact scoped design in the DNS decision only, with no production
VPN/SPEC/phone/forwarder authority. The completed clean ordinary rebuild after the
negative probe passed1179 JVM tests/100reports, assembly/test assembly/lintDebug
(error0/fatal0/warning318). All1490 pinned inputs stayed exact; both actual APKs
exclude DNS diagnostic class definitions, manifest service and VPN permission.
The actual APK hashes differ from the preceding build; preserve the new artifacts
rather than carrying prior runtime hashes forward. Checkpoint:
`.scratch/p053-ordinary-after-bootstrap-1/evidence/checkpoint.json`.

Original ownership: the parent controller authenticates a private incarnation
before its one RUN, carrying epoch/nonce/boot/PID/startticks and exact VPN network.
The Service installs the original fetch window in the independently watched slot
before DNS/TLS work. Adapt those original owners only in an explicit source-pinned
excluded overlay. Guard.begin captures the actual non-VPN default Network before
TUN establishment. Its one live Session owns a single-use Binder capability,
claimed by the original controller at authenticated RUN for that exact private
incarnation and guard network. The worker must authenticate to that capability
with its actual Binder PID/UID; parent/worker/kernel identity and underlying/VPN
capabilities remain current. No arbitrary network or host comes from UI/Intent.

Choice: retain Network.getAllByName inside the original fetch thread, with checks
of the original fetch window and remote capability before/after the synchronous
call. This avoids a resolver queue, helper thread, packet forwarder or new timer.
Patch only copied Controller/Service/counted TLS owners in an opt-in init script;
check entire original file hashes and exact replacement count, archive the deltas
and artifact receipt. Ordinary files/dependencies remain unchanged. A generic DNS
permit or hostname packet allowlist would grant pages the same escape and is
rejected. DnsResolver asynchronous cancellation remains an alternative only if
this smaller public path is unsupported; do not silently substitute it.

The capability is one-use, fixed seed/443, one original RUN/fetch, and binds the
live original TUN and exact captured non-VPN network. Loss/refusal/deadline never
retries or chooses another network. Successful synchronous return proves caller
completion, not every netd query's physical cancellation; record that limitation.
The unchanged independent watchdog bounds blocked Binder/Android resolver/TLS and
retires the original process. Source changes must not expand the30s window or
change HTTPS/trust/SNI/signature/freshness/address selection/budgets/retirement.

Ordered validation: exact source-generation/refusal controls and compile first;
then one fresh owned read-only API30 guest under unchanged memory/CPU ceilings.
Require real bootstrap/query result or explicit unsupported/error evidence, with
no partial identity reset. In the positive case require original signed bootstrap,
engine readiness and explicit Load/real page, seed page-hint refusal, original
Stop/Binder/kernel/writer/naming/native/caller retirement, TUN close/join and no
replay. In all outcomes preserve authority and source/artifact/result scope, then
clean ordinary rebuild and actual DEX/manifest exclusion. No positive compilation
or cached seed is accepted as engine or DNS containment evidence.


#### First extension attempt: missing hint prerequisite, no resolver conclusion

The four new fake runner controls passed after correcting a fixture text-join
syntax error (first failed fixture log preserved); exact original-source drift
refused before any replacement output. The excluded overlay/test compiled. The
actual owned API30/x86_64/64-bit/4KiB/WebView83 run local-test-a3T2qJxV built
cleanly/lint/packet JVM passed but instrumentation failed before I2P Start: actual
scripts-off hint document/title/progress loaded, yet the fixed-seed TUN receipt
never appeared. Checkpoint `.scratch/p053-dns-seed-api30-1/evidence/checkpoint.json`.
All1496 pinned paths stayed unchanged (1494 source files plus2 incidental Python
bytecode cache files, retained in the immutable evidence, removed afterward).
Actual pre-install/after APK hashes matched, no OOM, normal owned emulator stop.
No worker/Start/Network-bound lookup was reached; do not call this Android resolver
refusal or I2P incompatibility. The original before-guard resolver did return4
addresses, but that also preloads the underlying system cache. Packet capture
alone did not observe the seed and lacks attributed host/guest tracing; silence
is not containment or proof of no lookup.

Reassess the fixture assumption: measured random-name hints on WebView133 do not
establish fixed-name scripts-off prefetch on WebView83. The new mechanism must
remain observable independently. Change only diagnostic ordering: record the hint
observation without aborting before original Start; still require it at the final
acceptance assertion after original retirement and evidence publication. Missing
hint continues to FAIL acceptance. Move the explicit same-seed positive resolver
control to after guard/worker retirement, avoiding its own before-guard cache load
in the fresh guest. Prior unguarded baseline remains separately scoped; do not
claim same-attempt before/guard/after positive DNS completeness. Preserve30s fetch/
120s TUN and all identity/ownership limits. This is a changed discriminator, not
an unchanged retry, a relaxed pass or a provider/settings change. Require actual
query trace in a later accepted positive cell before concluding DNS feasibility.


#### API30 original resolver/bootstrap/page compatibility observed, hint acceptance fails

The revised source-pinned local-test-55klWHYr trial exercised the original private
worker PID6140/UID10167. Its one exact capability resolved the pinned seed on
captured underlying Network101 (handle437197393933),4addresses/70ms, then real
fresh engine-route-ready/enrollment and explicit Load/real I2P page succeeded
(5destination requests). Exact Stop caused COMPLETE/Binder/kernel/writer/naming/
native retirement. Identity/names remained exact; TUN20packets/0refused/20ignored,
close/join/no failure/revoke/deadline. After retirement, original unguarded resolver
returned4addresses and joined. All1494 source hashes unchanged, pre-install and
after actual APKs exact, no OOM/owned emulator absent. Checkpoint
`.scratch/p053-dns-seed-api30-2/evidence/checkpoint.json`. The test intentionally
FAILS the final missing page-hint receipt assertion; overall NOT_ACCEPTED despite
SCOPED_BOOTSTRAP_AND_PAGE_COMPATIBLE. No attributed fresh DNS query or all-DNS/
netd cleanup claim follows from70ms/caller return/packet silence.

Next within the approved scope: test the already-owned API36/WebView133 cell,
where the earlier synthetic hint mechanisms have positive evidence. This checks
a materially different provider/runtime, not an unchanged retry or provider swap.
Keep the exact fixed-seed fixture and original30s fetch/120s guard. Before that
trial correct the diagnostic guard's underlying declaration: Builder must name
exactly the captured Network with setUnderlyingNetworks, so it cannot silently
inherit a different default while the old still-valid network remains available.
The permit's original pre/post live-capability checks remain; this adds no DNS
forwarding, resolver worker, protect/bypass option or automatic network selection.
Pin the copied guard delta and actual artifact change; no ordinary-source change.
Actual network-loss/revocation/cancellation/attributed query retirement remain
future gates, regardless of positive stable-cell compatibility.


#### Approved current-cell extension functional pass; cleanup and remaining work

The API36/WebView133 original bootstrap+page-hint+Stop composition passed the exact
73.211s method/1test/0failures/errors/skips, actual local-test-VgErwgxb. Before
Start,8actual fixed-seed A/AAAA questions over both TUN DNS families were refused.
Actual original worker4727/UID10216 resolved4addresses/60ms on captured Network100;
original fresh signed bootstrap/enrollment/engine ready and explicit real page
(5requests) succeeded. Exact Stop/Binder/kernel/writer/naming/native retirement,
identity/names preservation and TUN37/8/29 close/join/no fault/revoke/deadline passed.
All1494 source hashes and pre-install/after APKs exact, no OOM, owned emulator absent.
Checkpoint `.scratch/p053-dns-seed-api36-1/evidence/checkpoint.json`, detailed scoped
result in DNS feasibility evidence. API30 failed hint acceptance remains preserved.

This is functional feasibility, not production DNS acceptance or a SPEC amendment.
Keep original guest/netd attribution/query cleanup, outside positive controls,
adverse replacement/loss/revoke/crash and all remaining production decisions open.
Ignored next-observation analysis compares the existing bounded launch-owned host
tracer with missing guest UID attribution; silence/caller return/cache are never
containment or retirement proof. Stop/report unsupported public APIs; Network path
itself is now positively compatible, so do not select a raw/protected forwarder.
Finish ordinary clean full JVM/assembly/lint and actual DEX/manifest exclusion next.
Library-list source projection has further original-parser/digest/cancel/64MiB
analysis in its ignored next-analysis file; no implementation yet. Debugger full
finite ledger/worker pause ACK and production maintenance decision, adverse/current
runtime/adjacent Wormhole evidence, final fresh Astra/high acceptance and one local
squash/no push remain. Goal active; no staging/commit/main integration/push.


Ordinary cleanup after seed overlay completed: fresh clean full1179 JVM tests/
100reports (all pass/no skip), debug/test assembly and lintDebug0error/fatal,
318warnings,2m21s. Exact1494 pinned paths and actual DEX/manifest diagnostic
exclusion verified; ordinary main/test APKs byte-identical to pre-seed clean
artifacts (b667b1a.../7480b1f...). Checkpoint
`.scratch/p053-ordinary-after-seed-1/evidence/checkpoint.json`. All8 old-bootstrap/
new-seed fake runner regressions pass. All original emulator and host jobs terminal;
no phone operations, source drift, staging/commit/integration/push. Goal remains
active with substantive implementation and real compatibility progress, not blocked
or complete. Continue original ownership/cleanup DNS observation and remaining
Library labels/debugger/runtime/adjacent/final-review/local-squash work.

#### Original DNS-send observation — implementation analysis before code

Previous goal turn was progress: scoped API36 hint+fresh original I2P bootstrap/
page/Stop passed, API30 bootstrap/page passed but its missing hint receipt remained
a failing gate, and clean ordinary APK byte identity/exclusion/full JVM/lint passed.
Revalidated current Git/source/evidence; all original jobs are terminal. Goal active.
The approved min30 supersedes stale API26/no-min-increase goal text.

Current uncertainty: QEMU ethernet PCAP alone did not observe the actual seed;
source/capability/caller completion cannot attribute every real DNS send. The
existing bounded launch-owned strace observer already proves explicit successful
host UDP53 sends with original live PID/TID/startticks/UID/cgroup/namespace, but
its retained allowlist omits the seed and its runner path omits seed mode. Correct
that original observation path; do not add a resolver/forwarder, attach unrelated
processes, root, swap providers, alter PrivateDNS or change production/SPEC.

Plan: add an explicit pinned-seed-only observer flag (default retains old policy),
preserve all input/line/pending/receipt bounds, and include successful sendmsg as
well as sendto in this seed trace. Preserve syscall entry AND return timestamps,
including resumed calls; do not infer exact send time from entry alone. Reuse the
same launch-owned tracer/reader cleanup and EOF/health controls in seed mode;
require live original host sender ownership. This is host forwarding ownership,
not guest UID/netd attribution; connected UDP, TCP/DoH/PrivateDNS and physical
query cancellation remain unproved.

Add original-parent BEGIN/RETURNED elapsed+wall observations to its existing
worker-authenticated lookup receipt (no new IPC, queue, worker, permission, lookup
or deadline). Add unique existing-style synthetic resolver controls before/after
guard to provide positive outside A/AAAA questions without seeding the real seed's
cache. Keep actual fixed-seed page hints and fresh original worker lookup; record
hint boundaries and one original worker window. Interpret outside seed questions
against those original windows with clock uncertainty derived from BOTH external
positive controls. Missing families, cache-only evidence, ambiguous windows,
clock discontinuity, duplicate/missing identity, stream fault/unfinished pending,
unknown sender or hint escape must refuse the scoped observation gate. No packet
silence or timing alone establishes full containment or netd query retirement.

Alternatives: more PCAP-only silence cannot resolve original ownership; kernel/
guest-root tracing exceeds this scope; another DNS stack changes architecture and
is unapproved. Existing launch-owned bounded tracing is the narrowest discriminator.
Risk: tracer overhead or lost/unsupported sends can make evidence inconclusive;
do not increase finite caps or retry unchanged. Preserve failed results/identities.

Validation: observer parsing/refusal controls and analyzer adversarial clock/escape/
identity/health/cache cases; exact old/new runner selection/cleanup/refusal controls;
compile, then one changed source-pinned owned read-only API36 trial under the same
8GiB admission/5-6GiB caps. If it yields actionable facts, investigate API30's missing
receipt with the same original source scope rather than assuming no hint occurred.
Preserve source/APK hashes, original host observations and actual test/runtime facts.
After diagnostics clean ordinary full JVM/assembly/lint and actual DEX/manifest
exclusion. Keep all other P-053 implementation/review/integration requirements open.

The expanded trace compiled;8 adversarial analyzer/observer controls,2 legacy
observer controls and5 exact new runner/refusal/cleanup controls pass. Actual
API36 expanded-trace attempt local-test-ASPveerd never reached instrumentation:
original boot deadline expired. Emulator log reports all4 QEMU CPU threads hanging
(~19.7s), explicitly with debugger attached; it does not prove that tracing caused
the hang. Preserve the negative environment result, not a DNS verdict. Observer
EOF healthy/374499input bytes/1804lines/0selected sends/0pending, no OOM, source1496
unchanged, actual pre-install/after APKs exact. Actual host PID namespace capture
and exact original QEMU startticks/retirement verified; checkpoint
`.scratch/p053-dns-seed-trace-api36-1/evidence/checkpoint.json`.

Reassess before next attempt: silently dropping sendmsg to obtain a green gate
would narrow evidence, and disabling seccomp tracing would intercept every KVM
syscall with potentially worse resource cost. Increasing time/memory or changing
renderers is not selected. One different already-owned API30/2GiB/two-vCPU cell
uses the same complete observer/source to test whether the problem also appears
there and investigate its original missing hint receipt. This is a different
runtime discriminator, no unchanged retry. If both cells cannot boot with this
observation, stop this instrumentation approach and retain missing ownership as
unproved; continue independent P-053 implementation while selecting a rootless
observational alternative. No claim from clean EOF/zero selected questions.

#### Actual API30 host sends: original-query positive; hint still unresolved

The different lighter same-source complete trace booted in52s and passed current
input health, then original fresh worker6356/UID10167 looked up4addresses/85ms,
bootstrapped/enrolled and explicitly loaded the real I2P page(5requests), followed
by exact Stop/Binder/kernel/writer/naming/native retirement and identity/names
preservation. TUN15packets/0refused/15ignored closed+joined/no fault/revoke/deadline.
Original outside controls produced both A/AAAA before and after; host observer
105683202bytes/134697lines/6selected sends/EOF healthy/no pending. Original live
host sender was Netsim TID2910863/TGID2910839/UID1000, original cgroup/startticks/
namespace/executable captured. Protected actual-host verification proves original
QEMU AND sender thread/process identities retired (same live-captured PID namespace),
not merely a sandbox /proc absence. All1496 source paths unchanged; exact pre-install/
after APKs preserved. Checkpoint `.scratch/p053-dns-seed-trace-api30-1/evidence/checkpoint.json`.

The independent controls narrow host-minus-guest offset to214.989-229.396ms.
Both fresh outside seed A/AAAA sends fit wholly inside the original worker window;
none were observed outside it on this explicit host UDP53 path. That does not prove
no other DNS/guest sender, suppressing behavior, query retirement or containment.
The actual hint receipt remained absent; the exact device test still fails its
final assertion and observation stays not_admitted. No skipped/weakened acceptance.

Analyzer correction before further use: start/hint log events legitimately share
one elapsed millisecond; sequential source ownership does not require a positive
clock tick. Replace only guard-start<hint-start by <=, add equal-tick positive and
pre-guard negative controls, preserve original raw analysis and separately identify
corrected reanalysis. This removes a false clock finding, never the missing-hint
failure. No Android rerun is needed to reanalyze those unchanged original records.

Reassessed profile composition: expanded tracing perturbs the environment and
prevented API36 boot, so it must not become a hidden prerequisite for all functional
adverse/lifecycle checks. Preserve --dns-vpn-i2p-seed as the original component
profile and request the SAME full trace explicitly with PURL_DNS_SEED_OBSERVATION=1.
Validate this option strictly before build; no automatic fallback, syscall removal,
resource/deadline change or claim that component success substitutes for required
ownership evidence. New mode's scope/trace-enable receipt stays explicit. Add
separate no-trace/trace/observer-rejection/invalid-option runner controls. All full
DNS gates remain mandatory before production acceptance.

Read-only rootless alternative: official Android11 AOSP DnsQueryLog/Service/
DnsProxyListener sources were fetched with SHA receipts in ignored
`.scratch/p053-dns-querylog-source`. They describe a bounded masked query log with
netId/UID/PID and logging of cache-missing query completion behind DUMP permission.
This is a source lead, not Google image binary equivalence. On this actual guest,
ordinary shell dumpsys dnsresolver querylog said Can't find service both before
and after service list positively published dnsresolver. Preserve both facts;
rootless dump is unavailable here, do not elevate/root/change settings or infer
cause/UID from source. Further guest UID/physical query ownership remains open.


Post-capture correction is complete: separately hashed corrected analysis retains
only actual page-seed TUN positive missing, with both original seed questions
inside the original lookup window and no ambiguous/outside-window selected sends.
Original raw analyzer output is preserved. All9 analysis/observer,2legacy observer
and11 old/new component/explicit-trace/refusal runner controls pass. Observation
option is strictly unset or1 and only seed mode; defaults preserve functional
profile, explicit observation does not downgrade on failure. Source/cardinality/
query-retirement/privacy claims remain scoped. Read-only querylog is unavailable
on the tested API30 shell even with service name visible; no privilege/network/
logging setting changed. Original source+artifact+host namespace retirement facts
are preserved. Clean ordinary full JVM/assembly/lint/exclusion next. Then continue
Library source labels with completed original token/parser/digest/memory analysis,
remaining debugger/production decisions/runtime/adjacent/final review/local squash.
No goal completion/block status, staging/commit/integration/push.

The ordinary clean after trace passed2m22s:1179JVM/100reports with0failure/error/
skip, debug/test assembly and lintDebug0error/fatal/318warnings. Actual DEX/manifest
excludes DNS diagnostic classes/service/permission;1496 pinned paths unchanged.
Checkpoint `.scratch/p053-ordinary-after-seed-trace-1/evidence/checkpoint.json`.
Ordinary main APK is byte-identical to pre-trial b667b1a...; the actual new ordinary
test APK has SHA2569c80cba35a836ab0773129a314abce54419a470e4ed6e5317790395e23bee103,
not the prior7480b1f... . Its differing DEX entry has the same string set; no broader
binary-equivalence/runtime claim is made. All real/fake/host job handles terminal.

Next debugger decision is now concrete in the existing HTTP bounds design:
proposed emulator-only complete source-built Android TLS/ALPN/owned-I2P trial,
with exact already-approved host input/patch hashes and eight fixed component
cases. Previous permission was host-only, so request explicit authorization before
loading that source-built dependency into a diagnostic Android artifact. This
selects no shipping fork/SPEC/debugger activation and does not substitute component
limits for the remaining complete ledger/worker ACK/production decision. Continue
independent Library-list labels while that architecture question is pending.

#### Library-list source labels — selected implementation analysis/plan

Previous goal turn was progress (actual original host-send evidence, preserved
failed hint/boot gates, clean ordinary verification and concrete debugger trial
proposal). Revalidated worktree; all jobs terminal. Android bounds approval is
pending; no dependent source-substitution work is started. The approved min30
supersedes the goal's stale API26/no-min-increase text.

Library rows currently show only kind/id/length, although Raw preview already
parses immutable bytes and derives ArchiveDocument.sourceKind. B-4/D-4 require
Offline snapshot separately from Web/Onion/I2P/Unknown source; no historical
configuration, URL/filename/outgoing-link inference, routing authority or schema
change is needed. Selected-post attribution remains inert.

Use the existing single Library worker/client. Build a <=128-entry immutable
projection only for RAW_PAGE; each entry binds id/kind/length and cloned32-byte
digest with content equality. Reuse only exact matching bytes; drop removed/
changed entries. Keep may seed the exact current Raw document's enum, avoiding a
second retained large parse. Store only enum/status and key metadata, never URL,
bytes, document, settings, sidecar/journal fields or a renderer. Publish with the
existing worker->main finish boundary. UI appends Offline and the existing declared/
Unknown text; Source unavailable is a separate new four-locale status.

Reserve a fixed128KiB through the original client's existing UI memory mechanism
for bounded retained+transient metadata (both old/new maps and digest copies).
This conservative charge replaces the earlier tentative64KiB estimate; no existing
maximum is raised. Defer until RAW items exist. If a known capacity LIMIT denies
this optional label reservation with client still alive/current, skip scans/cache
and show Source unavailable, preserving usable Library. Retry only on explicit
Reload/new session. Explicitly clear/close the original metadata reservation on
the original worker before client.close; client.close only closes baseMemory.
Unproved close keeps original session/charges under existing refusal behavior.

For a new exact Raw entry, use existing conservative8MiB+5*length reservation,
existing64MiB refusal and original client.read (SOURCE_OPEN/READ/FINISH and actual
length/SHA). Parse through the SAME ArchiveDocument.read used by RawSavedPage.
Scrub workspace and close its original memory only after read/parser completion.
Known capacity refusal or parse failure can be Source unavailable; storage/read/
integrity/owner/recovery or cleanup failures must propagate, never become Unknown.
Malformed/missing/ambiguous declared origins parsed successfully are Unknown.

Capture generation for each refresh, check before/after reads/parser, and propagate
cancellation during scanning to original action cleanup. Cancellation cleanup and
closing never start another payload scan; they reuse exact retained categories or
Unavailable. Constructor cold-list scan cancellation needs the same no-rescan
return to Library when the original client remains usable, while failed physical
memory cleanup remains UNAVAILABLE. Keep all reader/render barriers and URI rules.

Rejected alternatives: UI parsing blocks interaction; lazy visible-row queues add
new lifetime/queue owners; durable category indexes require migration/recovery;
filename or outgoing-link classification gives a different source. Cold scanning
may read the existing<=256MiB/128-item kept set sequentially, but checks cancellation
between bounded entries and retains no payload. No throughput/load benchmark.

Ordered checks: pure exact-key/cache/bounds/RAW-only/unavailable/Unknown/cancellation
regressions plus real parser categories; full ordinary JVM/assembly/lint; actual
owned API30 cold Keep/reopen/reload/list labels/bytes and recreation, no provider
replay/engine Start, original metadata memory closure and existing adjacent full
Library class. Preserve existing data; fixture cleanup deletes only its own IDs.
Update scoped evidence/architecture/agent/ticket/board; final full P-053 Astra/high
review and local squash still wait for all five areas.

#### Original Library memory receipt cancellation investigation

Host source inspection identifies a specific unproved timing: LIBRARY_MEMORY_BEGIN
reserves/stores an original UiMemory, writes its id/capacity, then the common
post-work cancellation fence can replace that receipt with error1. The client
registers Memory only after a successful reply. Unlike END/Keep/Delete, BEGIN is
currently cancelable. This can leave an intentionally conservative server charge
without a client handle; it is a hypothesis until an actual original-endpoint
race is reproduced. No charge may be refunded merely because Cancel returned.
The new cold source scan adds BEGIN opportunities, so resolve this adjacent gate
before accepting the labels. Current ordinary memory-limit/cleanup behavior stays.

Use an opt-in isolated ordinary-package instrumentation method, owned read-only
API30/36 guest and a bounded host JDI observer in the same capped runner scope.
The observer validates original owned_content PID/UID/startticks, then suspends
only the original worker at UiMemory.maximum after allocation/map insertion and
before the common fence. A nonce-bound, test-only handshake requests real
client.cancelCurrent; a sentinel on its original single cancellation executor
proves the RPC completed before releasing that exact worker. Record actual
allocation id and post-cancel original request fields. No production test hook,
service injection, process kill, root, data reset or release/accounting bypass.
Require debugger disposal/forward removal and original endpoint Memory END for
a positive result; a cancellation ACK alone proves no retirement. The baseline
negative must preserve its raw result and charges; disposable guest retirement
contains an unexposed test-only charge. The probe creates no payload/kept item.

If the actual race reproduces, compare preserving the original BEGIN receipt
(the same structural noncancelable transaction policy already used for END)
with server-side rollback of an unpublished reservation. Prefer preserving the
receipt: main action generation still fences parsing/publication; its caller
can close that exact reservation after actual resources retire. Rollback adds
new proof about unexposed receipts/actors and is unnecessary. Reassess if the
observed path differs. Verify the baseline negative first, then the one-owner
correction and exact positive; compile/lint plus normal focused/full Library
checks remain required. No product/SPEC/new transport architecture is selected.

Library-label host preparation is complete: new7 focused JVM cases and full1186/
101 reports pass0failure/error/skip; ordinary debug/test assembly, lintDebug and
actual APK diagnostic-exclusion/min30/zipalignment checks pass. The first host
receipt archives1498 exact inputs and both then-current artifacts; no runtime
claim. New cold exact-byte/Keep/reopen/four-locale/cache/recreation/Memory END
method is compiled but unrun. Real preflight refused6093MiB<8192MiB, no guest/phone
started; a later host read after builds was6492MiB, still below admission.

The explicit original MEMORY_BEGIN timing probe is now compiled/linted, with
bounded host JDI/Python observer, exact nonce/PID/UID/startticks, event-thread-only
hold, original real cancel executor sentinel, exact receipt/Memory END/pending
restoration assertions and original observer cleanup. New5 fake controls and9
adjacent controls pass. All host JDI/Python/shell syntax checks pass. Preserve the
initial sandboxed fake-test bus refusal and an initial adjacent fake DNS analyzer-
marker failure; separately captured diagnostics reached intended analyzer refusal,
then all9 adjacent controls passed with improved failure diagnostics. Cause of
the intermittent fixture failure is unproved. No actual race baseline/positive
result and no production service correction is claimed. No unknown charge refund.

Final current source/APK preparation is pinned separately under
`.scratch/p053-library-label-runtime-ready-1`; this includes the later isolated
probe in the test APK. Production/JVM inputs match the1186-case host run; new
Android test/runner/docs receive their own build/lint/fake-control scope. Once
admitted, run actual new Library method, exact original timing baseline and,
if reproduced, the minimal original-owner correction/positive and full13-method
Library class. Keep original failures and no unchanged real retry. Remaining
HTTP Android trial approval is pending; do not start dependent substitution.
Production DNS/debugger/runtime/adjacent/final-review/local-squash gates remain.
All spawned host/fake/build job handles are terminal; no staging/commit/integration/
push. Goal remains active, not complete/blocked; API30 approval supersedes its
stale API26/no-min-increase wording.

#### HPACK transient resource ledger — host-only next discriminator

Previous goal turn made substantive production-label/test/runner/evidence progress;
no real guest started. Revalidated1501-input source/APK preparation and ordinary
Git state. Actual host6799MiB remains below unchanged8192MiB guest admission, no
attached ADB devices. HTTP Android substitution approval remains pending. Keep
API30/min30 authorization ahead of stale goal wording; no dependent activation.

Independent source tracing now refines the original HPACK uncertainty. Exact
pinned upstream HEADER_LIMIT is256KiB. Reader.readByteString checks accumulated
header-list bytes plus declared compressed/uncompressed length before reading its
payload, and readInt itself limits integer continuation. Huffman output occurs
before addHeader's decoded-byte validation; a new-name literal can retain one
large decoded name while decoding its value, neither yet included in the prior
list byte count. Thus the trial's256KiB queued characters cannot be used as the
transient decoder allowance. This is a concrete composition question, not a
claim of unbounded strings: the original compressed limit and actual Huffman
code lengths may provide a finite larger ceiling. Original reader dynamic table
is independently fixed to4096 by Http2Reader; inspect/count actual header/array
owners and update refusal rather than infer a peer-selected table limit.

Within the already approved host-only source trial, run fixed small component
cases against the exact complete compiled classes/unchanged four-owner patch:
length-over-limit (raw/Huffman, including Int.MAX_VALUE) must refuse before any
payload-source read; actual maximum-expansion two-string literal must report its
real retained decoded bytes/refusal, without heap/throughput campaigns; actual
4096-byte dynamic table saturation and4097 update refusal must bound original
arrays/counts. Reflect the actual Huffman code table and trace its decoder to
justify the finite expansion coefficient. Use bounded source/sinks/inputs and
original explicit clear/close; no transport or Android/heap/TLS retirement claim.
Pin old accepted manifests/all loaded class hashes and new fixture/results in a
new ignored directory; preserve failures and existing eight-case evidence.

If finite upstream bounds suffice, document/charge the larger coexisting decoder
allowance instead of extending the patch merely to match queued characters. If
actual checks contradict the premise, reassess before changing any owner. No
production dependency/architecture, Android substitution, shipping fork, protocol
restriction, B-12 activation or SPEC amendment is authorized by this component
investigation. Full per-Call/aggregate/redirect/TLS/attempt/cleanup and worker-ACK
proof still precede implementation/activation.

HPACK discriminator completed: all3 fixed host cases pass against unchanged405
complete trial classes; all1204 accepted manifest artifacts still match. Excess
raw/Huffman declared lengths refuse before payload reads; maximum permitted
Huffman pair actually retains838860 decoded bytes before original aggregate
refusal; original table4096/128-entry/128-slot bounds and4097 refusal are observed.
No source-owner patch expansion was needed. Detailed source/logic/output/limits
are recorded in P-053 HTTP trial/resource evidence; new ignored receipts under
`.scratch/p053-hpack-transient-1`. This advances the finite ledger but does not
select/prove total heap/Android TLS/attempt/cleanup/worker ownership or activate
B-12. Host job74660 exited0/terminal; no emulator/phone/production dependency was
changed. Guest memory admission and pending Android source-trial approval remain;
continue any independent work before a blocked decision. No final review, staging,
commit, squash/integration or push.

#### Connection-attempt owner refinement — selected host-only discriminator

Previous turn was progress: three exact HPACK owner cases, actual larger transient
and unchanged accepted source/class/artifact receipts. Current actual host7167MiB
still fails unchanged8192MiB guest admission; no ADB device. Source/ordinary APKs
remain unchanged except documented evidence/ticket edits. Android trial approval
is still pending. Do not turn resource waiting into an unchanged real retry.

Trace the current I2P selected client (explicit numeric-loopback SOCKS proxy,
destination DNS refusal, retry false, redirects off) through the exact source.
RouteSelector tries only an explicit proxy and makes one unresolved SOCKS route;
this avoids the ordinary address fan-out without changing protocols. FastFallback
still creates an original connect task, so callback counts alone are not cleanup.
ConnectPlan's TLS fallback normally consults retry false, but ECH retry is checked
before that flag and is separately bounded by the existing echRetryPlan marker.
Android10Platform returns no ECH plan below API37; do not extend API30/36/source
facts to a future tested-provider claim or assume the retry flag controls all
branches. Production RedirectCookieUtils separately refuses421/503-zero follow-up
seams; the fixed component checks do not replace that existing adapter.

Within the approved host-only exact-source trial, use two fixed loopback SOCKS5
fixtures: explicit connect refusal; and successful SOCKS admission followed by
one actual ClientHello and fixed fatal TLS alert. Preserve default H2/H1 protocol
list and observe actual wire ALPN where present, current hostname/port sent as a
SOCKS domain, zero destination DNS calls, actual Call/connect/failure counts and
terminal plans/results/deferred queues. Require original peer EOF, joined caller/
peer and original connect-task retirement/private pool0; no callback/cancel/pool-
eviction request alone proves this. The single numeric loopback fixture is no
public I2P/SOCKS authority, Android TLS/provider proof or complete heap policy.

Compare source-derived route/attempt boundaries with actual original Call/plan
owners. Do not add a source patch, force a protocol, silently disable fast fallback
or invent an Android certificate/provider override to make a probe pass. Capture
unexpected paths before revising the diagnosis. Use pinned unchanged405 classes/
1204 accepted artifacts, bounded JDK25 JVM128MiB fixed inputs/timeouts under the
same host cap and repository lock; new ignored source/results never overwrite
old failures. There is no Android substitution/production implementation here.
Remaining TLS/handshake/native memory, redirects, physical cleanup, global16
handles and exact worker ACK still gate selection/activation.

Attempt discriminator completed: corrected2-case fixture passes exact SOCKS
refusal and actual TLS ClientHello/fatal alert, preserving default fast fallback
and H2/H1 ALPN. One actual unresolved route/proxy/connection, zero destination DNS,
peer EOF before cleanup, joined original threads, original Call/connecting/result/
deferred owner emptiness, task retirement and pool0 before eviction are checked.
Original1204 artifacts/405 classes and four-owner patch unchanged. Preserve first
fixture's wrong Kotlin-vs-Java deque cast failure in attempts-1; actual accepted
outputs/inputs in `.scratch/p053-http-attempts-2`. Jobs24244(failed fixture) and
90247(corrected cases) are terminal. No original-client bug or Android/native/
full-heap acceptance is inferred. The retry-flag/ECH/API37 source distinction is
now explicit in the resource/trial evidence. No source-fork or production change.

#### Continuation blocker audit after independent host progress

The same unchanged actual8192MiB emulator admission condition has now recurred in
three consecutive goal turns: initial6093MiB (later6492),6799/7163, then7167.
No real emulator launched or phone attached in these turns. Each turn made
independent progress (labels/ownership probe, HPACK owner cases, connection owner
cases), which is preserved. All live job handles from those actions are terminal;
this is not a wait on a running emulator/build/observer. Do not invent a retry,
lower the floor or terminate unrelated applications to obtain admission.

Remaining-authority audit: labels/archive code is provisional and requires actual
cold-list/cancellation/full13-Library and further composed route/adverse/runtime
checks; do not patch the unproved original memory receipt timing before its exact
baseline. Debugger's full enforceable finite policy remains a B-12 explicit
preimplementation prerequisite; actual Android TLS/provider/cleanup evidence and
the proposed excluded Android source-client trial await the earlier explicit
architecture approval (previous permission host-only). Host source/count refinements
are scoped and cannot substitute for those observations or authorize worker-ACK/
production activation. DNS production architecture/SPEC B-13 is unselected; approved
emulator-only refusing/seed trials establish no production fix or guest UID/netd
retirement. More runtime/positive/adverse/adjacent checks require the owned emulator
and eventual concrete architecture decisions. Min30 is already explicitly approved;
API26/no-min-increase goal text is superseded. Final full-goal Astra/high acceptance
and local squash correctly wait for all implementation/verification gates.

At this point no remaining substantive next step is executable with current
resources/authorization; further unchanged host rechecks or status edits would
not advance the full objective. Preserve incomplete scope and all unrelated state.
Report the repeated blocker and set the goal blocked if the final authoritative
memory/handle/source audit still confirms it. Resume when memory admits the owned
guest and/or the pending Android source-client trial approval arrives; do not mark
complete, pause on our own, stage/commit/integrate/push or shrink acceptance.

#### User resumed: actual Library run and Android trial approval, 2026-10-19

The user instructed us to run. Actual host10301MiB/noADBdevice, then preflight
10359MiB, admitted the existing floor with no cap change. API30 focused Library
source-label run `.scratch/local-test-8pbmH7hh` built/JVM/linted successfully14s,
booted/passed health and executed1 actual method. It FAILED at line282: the new
UI assertion called existing i2pPreparation(), which itself posts mainAction and
waits5s. Calling that off-main helper from inside BoundedActivityAction's main
callback makes the main thread wait on itself. Actual helper implementation and
exact5s UI failure support this test-harness diagnosis. Move only that observation
after the UI callback, retaining the original off-main helper/main-thread read,
all assertions and5s bound. No product timeout/cap/control needs changing. Preserve
failed source/APKs/XML/logcat/guest facts/namespace-matched original emulator
retirement in `.scratch/p053-library-label-api30-1/evidence/checkpoint.json` before
editing; do not call the run green. Test time13.165s, peak5370011648bytes,
high1549/max0/OOM0, minimum available5893MiB; original guest retired normally.

The user separately answered “Approve emulator-only Android trial” to the explicit
patched-OkHttp diagnostic API30/36/TLS/HTTP2/I2P scope question. This supersedes the
pending-approval blocker for that trial; no production dependency/SPEC/debugger
activation is approved. Approval receipt is archived alongside the Library run;
the existing HTTP bounds design records it. Complete the focused test correction/
verification, then the original memory timing and full13 Library checks as needed;
prepare/run the now-authorized excluded Android source-client trial with exact
source/resource/license/DEX and ordinary-exclusion scope. No phone, lowered guard,
unchanged retry, staging/commit/integration/push. The previously marked blocked
goal is explicitly resumed; any later blocked audit starts fresh.

Corrected actual Library label method now passes1/0failure/error/skip,13.510s on
API30/x86_64/4KiB/WV83. Cold four-locale labels/Keep/reopen/unchanged bytes/cache/
recreation/original memory-END/no provider replay/engine-start assertions all pass.
Exact1501 inputs/current APKs/XML/host namespace retirement in
`.scratch/p053-library-label-api30-2/evidence/checkpoint.json`; initial self-wait
failure is preserved separately. No product change/deadline extension was needed.
Build43s, peak5373874176/high1651/max0/OOM0/minavailable5636MiB and original owned
emulator retirement recorded. Next run the original memory-reservation timing
baseline with the already compiled isolated exact method, then resolve only its
actual findings/full13 Library. The now-approved Android source-client trial
follows; no further approval is needed for that selected diagnostic scope.

#### Original timing observer startup correction

Actual baseline `.scratch/local-test-VyS3pVx6` is INVALID, not a reproduced race.
Original method reached its ready record (UTP captured exact original PID5250/
UID10167/ticks7884/main5108/SDK30/x64/process64/page4096), but the host's first
filtered `adb logcat -d` timed out5s before it armed anything. A separately bounded
read-only10s dump also did not return before guest retirement; no cause/provider
inference follows. Test failed after30s waiting armed, so no128KiB timing allocation
or cancellation result exists. Source/APKs unchanged, actual retirement in the
matching live host namespace and all raw XML/logs preserved under
`.scratch/p053-library-memory-baseline-api30-1/evidence/checkpoint.json`.

Correct the original readiness path instead of increasing product/test deadlines:
the test atomically publishes the same bounded ready JSON into its already-owned,
fresh nonce-bound private cache directory, and the host polls only that exact
record with run-as. The original armed/held/release/detached markers and PID/UID/
startticks/worker-only break/cancel/actual Memory END gates are unchanged. Strict
nonce/path/shape/size/runtime/incarnation checks precede forwarding/JDI. Unknown
package/missing record is bounded startup observation only; malformed/foreign/
non-debuggable/identity error refuses. Keep5s owned commands and30s test waits.

Remove the redundant timing-profile cleanup logcat dump: it can itself hang and
UTP already owns/captures the exact selected method log. Retain that raw UTP log,
atomic readiness/observer files, exact selected XML and actual retirement as the
mandatory evidence, not an unavailable duplicate global reader. No production
hook, payload/route/receipt authority, cancellation behavior or refund is changed.
Add host controls for original ready-file admission/refusal/missing-startup and
forward disposal, run existing runner controls/Java compile/Android-test assembly/
lint, then a source-changed baseline on the same owned guest if admission passes.
This uses the existing diagnostic marker channel, not new product architecture.

Ready-file correction passes7 bounded host controls (exact admission/disposal,
only unknown-package/missing-record startup wait, foreign nonce/path/UID/fields
and non-debuggable refusal) and the5 existing exact opt-in/observer/scope/exclusion/
floor runner controls. Shell/Python syntax checks pass; Android assemble/lint job
75872 is still live until its handle confirms terminal. No production cancellation
change. New host test is ordinary tooling only, no actual JDI/Android acceptance.
The next baseline must use the atomically published ready file; preserve the
invalid global-log observer run and its exact known stopped guest.

The changed ready-file baseline is also INVALID before arming. Actual read-only
controls on its exact owned guest disproved a shell-argument hypothesis (both
compound/direct echo work) and established the actual cause: `adb exec-out` returns
exit0 and merges a missing-file error into stdout; `adb shell` reports exit1 and
stderr for the identical query. Thus the host tried to parse startup error text
as JSON. Original app reached atomic ready and failed its unchanged30s armed wait,
no128KiB timing/cancel result. Preserve1502 exact inputs/APKs/XML/logs/host-namespace
retirement and actual comparison receipts in
`.scratch/p053-library-memory-baseline-api30-2/evidence/checkpoint.json`.

Correct only this observer read to status-aware `adb shell run-as ... cat` on the
fixed nonce path. Missing file/unknown package is the same bounded startup wait;
non-debuggable/foreign/malformed/identity errors still refuse. Direct cat also
removes unnecessary compound-shell parsing. Retain command/test deadlines and
all original workers/receipt/Memory END requirements. The JDI compound release
check is positively supported by the actual shell-argument control and stays
unchanged. Upgrade host fixtures to require framed readiness reads and actual
missing-file errno/status behavior, run the7+5 controls/Python syntax, then rerun
the source-changed baseline. No Android Java/build change since the passing43s
assemble/lint checkpoint; no production owner correction before actual evidence.

#### Timing-probe reassessment after three invalid observer runs

The third run `.scratch/local-test-5Mga2Zt2` successfully passed framed readiness,
original PID/UID/startticks and reached UiMemory.maximum on the actual worker,
reading its131072-byte allocation and actual Coordinator command/request. ART
then rejected StackFrame.getArgumentValues with InconsistentDebugInfoException;
no held marker/cancel was published. The method failed its30s held wait. Preserve
`.scratch/p053-library-memory-baseline-api30-3/evidence/checkpoint.json` and all
source/APK/ready/UTP/JDI/host-retirement evidence. No actual cancellation baseline
or product correction is established. This is not an independent review round,
but three harness failures warrant reassessment rather than deadline escalation.

The original product suspicion is unchanged/unproven; failed observers did not
exercise cancellation. Options: a copied Service/source-injected test latch would
change the measured owner/build and add hooks; a source-only model would not
exercise Binder/worker ownership. Existing JDI event-thread hold already observes
the original allocation and owner fields successfully. Keep that approach but
use domain authority instead of optional argument debug metadata: require current
Coordinator/client binding equality, request==last+1, command31, matching original
UiMemory/client holder PID/startticks, and publish that parent PID. The original
Android client independently checks the held request against its actual volatile
inFlight and the holder parent against Process.myPid BEFORE Cancel. Those are the
actual endpoint's serialized request/holder owners; argument metadata was only a
redundant observer cross-check, not the protocol authority. No unsupported API
fallback, fabricated id, deadline extension or weaker cancellation/Memory END gate.

Also correct test cleanup for this newly observed failure point: retain the
original submitted Future and, on its same serialized worker, close only a Memory
actually returned by that original Future if no local handle was consumed yet.
A refused Future grants no handle/refund; an unreturned server charge remains
conservative. The held-no-marker run otherwise returned a genuine Memory to its
Future which the fixture never consumed before failing. Never enumerate/synthesize
server IDs or claim missing handles prove cleanup. Compile the changed test/JDI,
run unchanged host protocol/runner controls, then a changed-source baseline. Only
a completed original hold/cancel/receipt observation can authorize the product fix.


#### Reachability correction from the actual fourth memory probe

The fourth probe reached the original allocation9/request3, then failed the test's
inFlight>0 assertion before Cancel. Exact source/APKs/XML/held record and actual
retirement are preserved in `.scratch/p053-library-memory-baseline-api30-4/evidence/checkpoint.json`.
Source recheck disproves the presumed production path: OwnedLibraryClient.rpc
sets inFlight only for DERIVE, REVIEW and PIXELS_OPEN. MEMORY_BEGIN is structural;
cancelCurrent cannot target it. The serialized client does not start another
request while waiting for this receipt. No lost-receipt race was reproduced, and
no product owner correction is justified. This causal check should have preceded
the timing probe; do not continue building a product fix around the false premise.

Retain the useful original endpoint check with its correct contract: while JDI
holds the actual reservation, assert inFlight==0, independently match sequence to
the actual dispatched request, call the original cancelCurrent, and require its
server cancellation fence to stay below this request. The original Future must
return the exact held Memory; close that real handle and require actual END plus
baseline pending restoration. No fabricated Binder cancellation, new production
hook, unknown refund or deadline increase. This is a diagnostic correction, not
a spec change. Then move on to the already approved Android client trial.

For that trial, select an init-scoped private Maven AAR rather than a new ordinary
module or catalog change. Recompile all174 exact patched sources against the
actual SDK; preserve the published AAR's manifest/startup metadata, public-suffix
asset and ProGuard rules, generated Kotlin metadata and upstream Apache2 license
(notice path positively checked absent). The init substitutes only debug/test
OkHttp root/android/JVM coordinates, validates the resolved graph and artifacts,
and disables release tasks. The normal source/dependency graph remains intact.
Use an excluded Android test source set for fixed TLS H1/H2 cases, actual Android
platform/ALPN/trust/hostname checks and original peer/caller/task/pool retirement.
Risks are mixed implementations, missing resources and accidentally packaged
fixtures; reject ambiguity, inspect actual artifacts, then clean/rebuild ordinary
artifacts and prove exclusion. Do not expand the four-owner patch or treat these
component results as the complete B-12 finite ledger.


The corrected actual structural-receipt check PASSED1/0failure/error/skip in2.926s
on API30/x86_64/4KiB/WV83. Held original allocation9/request3 had cancelledRequest0;
actual returned Memory.END restored baseline pending. Original worker resumed,
JDWP disposed/forward removed and original emulator incarnation retired. Exact
1502 inputs/APKs/UTP/JDI/runtime/cgroup evidence:
`.scratch/p053-library-memory-separation-api30-1/evidence/checkpoint.json`.
This closes the suspected reachable memory-cancellation issue without a product
change. Preserve all four invalid hypotheses/observer runs; do not call them
successful cancellations. The new client diagnostic uses10 methods: eight fixed
bounds/default cases over TLS plus wrong-host and untrusted-chain refusals, with
no bypass verifier. The init/runner checks exact read-only cells, no conflicting
filters, floor/caps, source-built graph, actual DEX/resource admission before boot,
and exact method-set outcomes. These controls do not themselves establish runtime.


Android trial first build recompiled all174 sources against actual SDK37.1 with
all405 class bytes matching the accepted complete build; no host stubs. It stopped
before any emulator or APK assembly because the init's nested repository DSL
resolved maven on ExclusiveContentRepositorySpec. Preserve exact1507 inputs and
raw build under `.scratch/p053-http-android-api30-1/evidence/checkpoint.json`.
Correct only repository construction to the explicit settings RepositoryHandler
and forRepositories(existing). This is build plumbing, with no patch expansion,
shipping change or Android runtime acceptance.


Second client build stopped before boot because the original mandatory I2P vendor
verifier also authenticates release dependency configurations. Disabling release
variants removed those configurations. Preserve
`.scratch/p053-http-android-api30-2/evidence/checkpoint.json`. Keep the original
variants/configuration checks and reject release execution in the explicit
diagnostic task graph instead. Only debug configurations substitute the trial;
release retains the original published client and is never executed. No owner
patch, weakened vendor check or Android runtime result.


After three pre-boot build-plumbing failures, reassess the whole init strategy
before another actual run. The exact capped dry-run identified the only guarded
release-named task: `:app:externalNativeBuildCleanRelease`, an original child of
`:app:clean`. It builds/packages nothing. Keep the source-pinned private AAR
approach: compilation/resources already succeeded, original release configuration
verification is preserved, and the remaining guard conflict is exact cleanup.
Compared file-only injection (would need hand-maintained transitives/removal) and
a new ordinary module (unneeded architecture/dependency surface), the selected
init remains smaller and scoped. Allow only this exact native cleanup task; keep
every release build/package task refused. Preserve the failed run and dry-run
under `.scratch/p053-http-android-api30-3/`. This is not a review round or a client
owner patch. No emulator/runtime result yet.


The fourth build passed cleanup but refused the diagnostic graph receipt's raw
artifact view: the existing local project dependency has multiple matching output
variants. Preserve `.scratch/p053-http-android-api30-4/evidence/checkpoint.json`.
Use an external ModuleComponentIdentifier-filtered artifact view, following the
original vendor verifier's existing pattern. All resolved modules are still checked
for mixed/pinned client coordinates; final actual DEX checks cover the whole APK,
including project dependencies. No dependency/variant ambiguity is accepted and
no original checker is removed. No emulator/runtime yet.


Fifth client build PASSED2m33s, debug/test APK assembly,1186 JVM tests/101reports
with zero failure/error/skip and lint. The pre-boot artifact verifier falsely
rejected all android/os and android/util definitions. Actual ordinary b8375a56
APK and diagnostic APK each contain the same20 compatibility definitions; none
were added by the trial. The complete405 source classes were already present and
known host Build/Build.VERSION/Log stubs absent. Preserve exact1507 inputs/APKs/
JVM/lint/graph/raw logs in `.scratch/p053-http-android-api30-5/evidence/`.
Correct admission to compare that exact hash-pinned ordinary framework set and
explicitly reject the known host stubs and main-APK diagnostic fixture classes.
Corrected actual artifact admission PASSED, including all405 definitions, no
client definitions in test DEX, license/marker/public-suffix assets and four
exclusive source-client dependency graphs. This is still pre-runtime evidence.

Avoid rebuilding unchanged native/Java artifacts merely to rerun this verifier:
the runner now skips clean only if its existing actual APK/graph/resources pass
this same exact diagnostic admission. The diagnostic source-set/dependency
profile is then unchanged; Gradle still checks/rebuilds changed inputs, reruns
required checks and repeats artifact admission after the build. Normal-to-trial
transitions fail admission and clean; trial-to-ordinary still requires explicit
clean and ordinary exclusion inspection. No APK/runtime result is accepted from
preflight alone. No product/client patch, timeout, resource floor or cap changed.


First actual client trial executed10 methods on API30/x64/4KiB, all failed in
@Before because InputStream.readNBytes is absent on this runtime. No TLS or queue
operation ran. Preserve exact1507 inputs/APKs/UTP/runtime/same-host-boot original
retirement in `.scratch/p053-http-android-api30-6/evidence/checkpoint.json`.
Replace fixture asset reads with bounded API1 read loops, frame reads with bounded
DataInputStream.readFully, ByteArrayOutputStream.writeBytes with ordinary bounded
write and String.repeat with an explicitly sized byte array/fill. These are fixed
fixture I/O equivalents, not a provider/transport substitute or an owner patch.
Retain all original byte/case/time limits, normal TLS trust/hostname validation,
actual Android platform and exact runtime gates. No changed production source.


Second actual TLS batch admitted the actual API30 Android10Platform and assets.
Wrong-host (SSLPeerUnverifiedException) and untrusted-chain (SSLHandshakeException)
PASSED with original peer joins/private pool0. Eight positive cases failed before
response checkpoints (H1 EOF, seven bounded8s waits). Preserve exact1507 inputs/
APKs/all10 UTP outcomes/same-host-boot emulator retirement in
`.scratch/p053-http-android-api30-7/evidence/checkpoint.json`. No H2 resource-owner
result or positive TLS acceptance follows. The fixture swallowed peer/caller
exceptions in atomics; add exact synthetic-only diagnostic capture rather than
infer the failure from timeouts.

Official Android11_r48 SSLServerSocket source only transfers cipher/protocol/client
auth settings in its public setSSLParameters; the per-socket Conscrypt Platform
setter explicitly transfers ALPN. Source receipts are under this run's alpn-source
directory (not a claim of exact image/source identity). The current fixture set
ALPN only on the listening SSLServerSocket. Configure the original accepted
SSLSocket with the same public SSLParameters before its handshake, assert the
actual configured list and negotiated ALPN, and record inherited-versus-configured
values. This is the original Android provider/socket, same intended CA/hostname,
not provider substitution, trust bypass, hidden API or client patch expansion.
Keep all8 positive gates and2 negatives. If supported public socket configuration
fails, stop that trial path rather than removing negotiation/verification gates.


The accepted-socket correction PASSED all10 actual API30/x64/4KiB TLS methods.
Observed inherited ALPN=[] confirms the fixture diagnosis; configured/negotiated
h2/http1, all8 resource/default cases,2 negative TLS, original EOF/thread/task/pool
retirement pass. Exact1507 inputs/APKs/XML/runtime/host-boot retirement in
`.scratch/p053-http-android-api30-8/evidence/checkpoint.json`; shared verification
doc records exact scope/limits. No client owner patch expansion, production memory
fix or shipping dependency change. Continue unchanged client on the other approved
API36/x64/4KiB cell, then original I2P integration and ordinary cleanup/remaining
P053 gates. This does not satisfy the complete B12 finite ledger/worker ACK.


The identical client/APKs also PASSED all10 actual API36/x64/4KiB TLS methods.
Exact1507 inputs/current APKs/XML/runtime/same-host-boot original retirement:
`.scratch/p053-http-android-api36-1/evidence/checkpoint.json`. Shared HTTP trial
doc records the second cell. Approved Android TLS component gate now passes both
API30 and36 without owner patch expansion. Next selected valid/rejected private
Call TLS cases must use the original live I2P route/client/controller/worker/broker,
explicit Start/Load/Stop and preserved identity/names. Use existing synthetic I2P
TLS host fixture and debug-only CA metadata, not new transport/provider hooks.
The ordinary current client contains a route-admission interceptor and fixed
SOCKS endpoint; cloning it into each diagnostic Call's own zero-idle pool and
selecting the existing prototype before client/Call creation can exercise the
original adapter without changing production owners. Keep scripts off on old
providers; do not force JavaScript/provider replacement to make the test pass.
These cases are protocol/TLS composition, not production epoch/pause authority.

#### Original-I2P TLS composition implementation plan

The20 passing socket-component methods do not exercise the production embedded
router/broker/client. Use a new excluded test in the existing i2p package, with
no production hooks: accept only the three owned public fixture Destinations,
merge/restore exact original naming values, keep scripts off, explicitly confirm
Start, await the actual current renderer route, explicitly Load the good HTTPS
page, then clone that exact route.client separately for each diagnostic Call.
Begin the existing prototype selection before allocating its private zero-idle
pool/client/Call. Check both default protocols remain offered, actual fixed SOCKS
endpoint and DNS0, intended named/b32 GET bytes, and wrong-host/untrusted refusal.
Require original socket closure and private pool0 before eviction for successful
Calls. Stop the original generation through the UI, require original worker/native/
proxy barriers and preserve identity/names. This is component composition, not a
production epoch or worker pause receipt, and does not enable Debug.

Reuse I2pOwnedTlsFixture prepare/serve and its existing fifteen-minute/64connection/
4MiB aggregate bounds. Generate a fresh synthetic CA/public destination profile;
old ephemeral credentials are expired reference data. Preserve debug-only network
security override and normal chain/hostname checks. No new transport, hidden API,
provider replacement, root, phone, VPN or spec change. Keep the single heavy job:
a capped parent scope can call the existing runner with the exact inherited
PURL_TEST_SCOPE; the runner verifies the actual6GiB cap and scope membership and
retains memory/device/health/lock/serial/cleanup guards. Prepare/build before boot,
freeze the current host fixture classpath before app clean, start the original
host fixture only after build and wait boundedly for its actual ready record.
The wrapper owns its direct Popen child and must bound TERM/kill/wait; no remembered
PID or production worker killing. Release its preparation lock before the runner
acquires the same repository lock; if another owner wins, refuse/retire our fixture.
No unchanged automatic retry, timeout/cap increase or alternate bootstrap.

The ordinary-to-CA transition must clean, then actual APK admission must verify
source classes, no mixed client, CA/public metadata hashes and test-only classes.
Exact-case XML plus actual router/identity/naming/retirement and host receipts are
mandatory; missing/failed/late/stale outputs refuse. After the approved trial,
clean/rebuild ordinary artifacts and inspect diagnostic/CA exclusion. Maintain
all full P053 production/debug/DNS/adjacent/final Astra/local integration gates.

Also replace the diagnostic packager's one hardcoded cache-home path with
GRADLE_USER_HOME/Path.home. Preserve immutable android-built-1 and use a fresh
android-built-2 with complete class/resource byte-equivalence receipts. No source
owner patch changes are selected by this portability cleanup.

First I2P composition wrapper was refused at --check before build, host fixture or
emulator: that existing preflight deliberately rejects execution-only focused/
read-only/HTTP-selection flags. Preserve1510 exact inputs/cap files/preflight in
`.scratch/p053-http-i2p-api36-1-inputs/` and matching output directory. Supply the
normal --check environment without those three execution selectors; retain all
exact selectors/owned read-only cell/caps for actual --full. This removes an
invalid mode combination, not a resource/device guard or runtime assertion.

Second wrapper stopped before credentials, host server or emulator while freezing
host inputs: the original Gradle runtime classpath includes a missing empty
liveDeliveryNative processDebugJavaRes directory. Portable source-client build2
successfully recompiled all405 identical class bytes and proved every runtime
AAR/class/resource entry equal build1; only private publication coordinates changed.
Preserve1510 exact inputs/classpath log/partial frozen inputs under
`.scratch/p053-http-i2p-api36-2-inputs/` and matching output. Fix the original
classpath producer task: depend on the complete testDebugUnitTest graph (not only
Java compilation), then omit only exact missing Java-resource output directories
whose original producing task actually reports NO-SOURCE. Record that task/state;
unknown missing jars/classes still refuse. This also guarantees runtime app jars
were produced before freezing. Do not invent files or silently drop dependencies.

The third wrapper completed fresh preparation, full build1186 JVM/lint/artifact
checks and the host's three signed incoming-lease conditions, but the owned API36
emulator timed out before health/instrumentation. No device tests or I2P TLS result.
Preserve1510 inputs/APKs/host ready receipts/boot diagnostics/same-host-boot actual
host+emulator retirement in `.scratch/p053-http-i2p-api36-3/evidence/checkpoint.json`.
Peak5370527744 bytes, max/OOM0; final window mSystemBooted=true/displayEnabled=false,
no current-boot ANR. A single owned host thread dump showed its normal post-ready
lifetime loop, disproving a suspected host initialization deadlock; do not modify
the original router/reseed flow on that hypothesis.

Reassess orchestration after these three failed wrapper starts: mode incompatibility
and actual classpath producers are now fixed; the host itself became ready. The
remaining observation is guest boot failure while another router was starting/
running in the same CPU-capped job. Avoid competing startup by letting the original
runner boot and pass its unchanged health gate first, then emit a nonce-bound local
orchestration marker. The wrapper starts its same original endpoint then; the
runner waits for the actual three-session ready file before instrumentation.
Keep all original boot/health/host/product clocks, caps and renderer selection.
This changes startup order, not transport or authority; the marker grants no
production route, resource refund or pause receipt. A host failure still retires
owned children and refuses the run. Fake-runner controls require no device producer
before this post-boot host-ready handoff.

Also correct an independent fixture ownership issue before executing it: newBuilder
inherits the viewer's Dispatcher. Give every private test client a fresh Dispatcher
and assert it differs from the original, so its cleanup never shuts down the
original viewer's executor. The failed boot executed none of the prior helper.
No production code, source-owner patch, protocol or TLS-verification change.

Fourth wrapper booted API36 with the endpoint stopped, passed the original health
gate, then reached all three host incoming lease conditions. The independent
pre-instrumentation current-boot event check subsequently found SystemUI service
and Google-services startup ANRs and correctly refused. No device methods ran.
Preserve1510 inputs/APKs/actual36/x64/4KiB/provider/boot/ANR/cap and original host+
emulator retirement in `.scratch/p053-http-i2p-api36-4/evidence/checkpoint.json`.
No OOM/max event; no assertion that startup ordering proves the underlying ANR
cause. Do not bypass/reclassify these events or retry an unchanged API36 setup.

The valid build/host preparation is established; the remaining failure is this
runtime's boot/service health, not demonstrated app TLS or broker failure.
Continue the separately required API30/2core/2GiB cell with the same corrected
source and existing startup/ANR/ownership gates. This is a different approved
runtime cell, not an unchanged retry or throughput/heap campaign. Revisit the
API36 composed runtime gate from actual health evidence after functional delivery
is exercised; its standalone20-component evidence remains independently scoped.

API30 composition passed boot/health but its host's original pinned HTTPS seed
returned503. Router wrapper.log (System.out had been redirected there) records
https-fetch/framing/status-503 and ProtocolException https-status-refused; no
incoming lease receipts. The fixture's main thread died while non-daemon router
threads kept the JVM alive, so the supervisor saw a live process until its bounded
ready wait expired. This disproves a guessed initialization/resource deadlock;
do not change the production bootstrap/router on that guess. Preserve1510 inputs/
APKs/healthy30 handoff/bootstrap refusal and actual host+emulator retirement in
`.scratch/p053-http-i2p-api30-1/evidence/checkpoint.json`. No instrumentation or I2P
TLS composition result, no alternate operator/trust/protocol or unchanged retry.

Fix only the original host fixture terminal owner: catch a definitive serve failure,
write its bounded exception-class marker and self-retire95 in finally, following
its existing92/93/94 diagnostic self-retirement pattern. Main failure cannot leave
router participants alive and be mistaken for merely slow readiness. This is not
a production retirement change or permission/refund grant. Compile/check this
fixture and continue independent required work: clean ordinary artifacts, verify
source-client/CA/diagnostic exclusion and run full13 PrivateLibraryDeviceTest on
API30. I2P composition remains pending the pinned bootstrap path/valid host readiness;
its absence must not be relabeled successful. Complete finite B12 ownership policy,
production DNS decision/evidence, adjacent checks/final Astra/local squash remain.

### Library adjacent crash — original row ownership (2026-10-19)

Ordinary clean/build/lint and all1186 JVM cases passed; actual source-client/CA/
diagnostic DEX/manifest/assets were excluded. The first full13 API30 Library run
then crashed the application after real Move-up then Remove: Rows.selection indexed
2 into the now2-entry draft. Five methods were reported before instrumentation
termination (one crash, not a13-method pass). Exact unchanged1510 inputs/APKs/XML/
crash/healthy guest and original emulator retirement are preserved in
`.scratch/p053-library-full-api30-1/evidence/checkpoint.json`.

Causal boundary: Rows captures mode/selected/candidate counts but binds mutable
session data later. A retired or structurally superseded adapter must neither
index that changed draft nor let retained controls edit its replacement. The
observed stack proves the stale count/data mismatch; it does not establish an
Android provider/GC/memory cause. Avoid blanket exception catches, index clamping,
removing the test, changing selection ordering or reloading/importing again.

Plan: bind/control execution requires the Activity's exact current Rows instance,
matching current UI mode and original SELECT draft/count/text-edit shape. An old
binding clears its holder and returns without indexing replacement content. Wrap
Rows buttons/text changes with that same current-owner predicate; preserve the
existing synchronous view destruction, text editing and session/storage owners.
This adds no observer/model/framework, transport or product contract. Do not add
a per-keystroke draft-generation guard: ordinary text edits intentionally do not
replace Rows and must remain editable/scrollable.

Risk: an overbroad currentness check could disable working/cancel/live controls or
lose live text during ordinary rebind. Keep mode selection identical to existing
Rows, check SELECT shape only in SELECT, and retain live text for the current
adapter. Add a deterministic late-bind/old-button check to the existing actual
Move/Remove/edited-text/recreation/final-pixels/Keep/Delete method. It must retain
the actual old adapter/control, remove through the real UI, then reject stale
binding/edit authority and preserve the exact surviving selection. Rerun the
complete13-method Library class with build/JVM/lint and unchanged host/guest gates;
no unchanged failed experiment is repeated. Final Astra review includes this fix.

The exact original Rows/mode/draft-shape guard and stale bind/button regression
compiled and passed all13 actual Library methods on API30/x86_64/4KiB/WebView83,
with1186 JVM/101 reports, debug/test/lint and ordinary diagnostic exclusion.
Preserved1510 unchanged inputs/APKs/XML and same-boot original emulator retirement:
`.scratch/p053-library-full-api30-2/evidence/checkpoint.json`. No failed-method
omission, timeout change or unverified all-runtime acceptance. Architecture/guide
record the original-row guard. Current API36 Library remains to be checked.

Separately, the host fixture terminal fix has one actual deterministic invalid-
policy child-JVM check before runRouter/bootstrap: IOException marker, self-exit95,
original wait/absence, no parent signal. Evidence
`.scratch/p053-host-terminal-1/checkpoint.json`. This verifies the failing main owner
retires instead of leaving non-daemon participants alive; it does not establish
host bootstrap recovery or a positive original-I2P TLS composition result.

The corrected ordinary Library class now also passes all13 exact methods on
API36/x86_64/4KiB/WebView133 with the same main/test APKs, unchanged1510 inputs and
actual original emulator retirement; evidence
`.scratch/p053-library-full-api36-1/evidence/checkpoint.json`. Original runner
health/admission/caps held; no concurrent host fixture. Do not attribute the
previous composed-run ANRs to a proven cause from this separate passing class.
Continue adjacent ordinary debugger and live-delivery/Direct/Tor checks, keeping
full B12/DNS/remaining archive adverse/final independent review/local integration
open. No production fork, VPN or debugger activation decision is implied.

### Adjacent debugger recreation affordance (2026-10-19)

The complete13-method ordinary RequestDebuggerDeviceTest executed on the owned
API30 cell:12pass/1failure, no errors/skips. The recreation case timed out waiting
for visible/enabled Load; the other controls, response checkpoints and never-by-
time cases passed. Preserve1510 unchanged inputs, exact ordinary APKs/XML/logcat/
platform facts and original emulator retirement in
`.scratch/p053-debugger-adjacent-api30-1/evidence/checkpoint.json`.

Current source reacquires a fresh native Direct lease after recreation; acquisition
may visibly refuse BUSY while the original destroyed renderer's cohort retires.
P-049's existing explicit Retry prepares an empty route through actual retirement,
then a separate Load authorizes GET. The older debugger regression assumes Load
alone immediately follows recreation and records no actual refusal reason. Its
failure does not yet prove a send/epoch bug or this hypothesized BUSY branch.

Change only that actual test: await visible/enabled Load or Retry, and permit one
explicit Retry only if the actual retained production failure equals BUSY. Observe
original coordinator IDLE before that action; assert page/a/b counts unchanged
through recreation and Retry. Then click real Load once and retain exact +1 page/
subresource counts and no hidden pauses. Record which route affordance occurred.
Unexpected timeout/config/quarantine/refusal still fails; there is no generic
retry loop, timer increase, production route change, forced readiness or replay.
Run the complete13-method class after this concrete test correction; if the
observed branch contradicts BUSY, preserve it and reassess instead of broadening
allowed errors. Other caller/UI failures remain real failures.

The corrected ordinary debugger13-method class now passes on API30/x86_64/4KiB/
WebView83, zero failures/errors/skips, unchanged1510 inputs and original emulator
retirement. Evidence `.scratch/p053-debugger-adjacent-api30-2/evidence/checkpoint.json`.
Actual method log records recreation_explicit_busy_retry=true, and its exact
retained production failure assertion proves BUSY. Original coordinator reached
IDLE, one explicit Retry sent no page/a/b requests, and separate Load sent exactly
one of each with debug still off/hidden. No production behavior was changed to
satisfy the older test assumption; underlying B12/private-resource/worker-ACK gate
is unchanged.

Next adjacent check is the existing6-method --live-delivery functional matrix,
which exercises the changed Library row controls and actual Direct/native-Tor
Send/Receive, cancellation, exact bytes, receipts and product deadlines. The runner
currently accepts read-only guests only with ordinary focused selectors, while
--live-delivery owns its exact6-method selector and forbids PURL_TEST_CLASS. Permit
that existing mode's read-only flag only for the two owned P053 AVDs, retaining
all guards/caps/nonce/Go peer/deadlines/6-method admission. Keep ordinary unfocused
read-only refusal and all other default behavior. This is test selection/plumbing,
not a new product path or production architecture. Verify owned vs foreign AVD and
ordinary-refusal controls plus the actual functional run; do not relax the memory
floor, turn on software rendering or write to the base AVD to avoid the guard.

### Actual API30 live matrix and focused correction (2026-10-19)

All6 original live methods ran:1pass/5fail, no errors/skips. The fixed receiver
absolute/no-progress case passed, including its existing held-main deadline
observations. Three positive methods failed in the test's received-digest check
with NoClassDefFoundError java.util.HexFormat. Static search also finds that newer
API in LiveExportProvider and I2pParentLossDeviceTest, but not production main code.
Early cancellation timed out; its cause is not established from a click log alone.
Real native Tor failed its existing readiness gate. One read-only JDI observation
of the same original controller recorded FAILED/TIMEOUT/generation2; no VM/thread
suspension, app method invocation, field write, Retry or new native startup. JDI
was disposed and its owned forward removed. A later TLS-owner read never attached
because the guest had already stopped; it supplies no ownership evidence.

Preserved1510 unchanged inputs, ordinary APKs/6-method XML/actual platform/peer
results, failed logs/typed Tor observation and actual original emulator+host peer
retirement with empty original cgroup:
`.scratch/p053-live-adjacent-api30-1/evidence/checkpoint.json`. This is not a passing
live matrix or an Android/Tor incompatibility verdict. Do not re-run unchanged
native Tor for a green result, alter its deadline, or infer native heap bounds.

Reassess the prior Rows fix: exact adapter identity is necessary for SELECT indices
and stale Remove/Move, but LIVE progress redraws keep the same original operation
while replacing Rows. Requiring adapter identity for every button risks discarding
a valid Cancel between those redraws. Use existing session.actionGeneration and
current UI mode for non-SELECT callbacks, preserving exact adapter/draft/count
binding for SELECT. Reject a replacement operation's generation; ordinary progress
alone must not revoke the same operation's action. Do not claim this caused the
failed cancellation until actual controls verify it. Add an immediate assertion
that the existing real early-Cancel tap sets liveCancel before waiting for native
retirement, keeping its timing/deadline unchanged.

Use one test-only strict32-byte lowercase SHA256 formatter for the five discovered
Android-test references; ordinary Go/provider exact-byte/hash comparisons validate
it independently. No new dependency, product digest or transfer-format change.
Run build/JVM/lint, actual ordinary/diagnostic/helper exclusion and relevant Library
regressions after production row changes. For live re-verification, add a constrained
Direct-only5-method opt-in to the existing runner/class, excluding only a method
marked as its actual native-Tor case. Default remains exact6. Both profiles require
their exact method sets/zero failures/errors/skips; do not hide a failed Tor case as
a skip or claim full6 acceptance. Verify selection and malformed/missing/duplicate/
wrong-set XML controls, then execute the5 changed Direct paths with original peers,
real payload/receipt/cleanup checks and unchanged product deadlines. Source-matched
passing evidence may be reused; no unchanged Tor rerun or resource campaign.

The refined same-operation/non-SELECT actions and exact SELECT bind/action guard
pass all13 Library methods on API30/x86_64/4KiB/WebView83, zero failures/errors/
skips, with1186 JVM results/build/lint and actual ordinary diagnostic/CA/profile
exclusion. Both new test helpers are absent from the main APK and present only in
androidTest. Evidence `.scratch/p053-library-full-api30-3/evidence/checkpoint.json`,
unchanged1512 inputs and original emulator retirement. Mainff1800f1…/test1f07e6cd…
are newer than the previous API36 Library checkpoint; that previous result does
not certify this latest action-guard refinement on API36. Direct5 live verification
is next; full6/Tor acceptance remains failed, not silently waived by the subset.


### Isolated terminal proxy-clear archive-child check (2026-10-19)

P-053 remaining archive-child negative: original proxy clear failure

Domain/cause: imported WebActivity snapshot acquires no online route. Explicit I2P link confirmation destroys original local renderer/readers, then PendingChild observes the same process-wide NativeFormProxyCoordinator. Availability QUARANTINED cancels PendingChild; only explicit offline display is permitted. Existing held-clear tests prove ordering but not terminal synchronous clear failure. beginClear catches original backend RuntimeException and keeps CLEAR_FAILED, no IDLE/refund.

Choice: a single isolated Android test, excluded by existing IsolatedTorProbe marker. Wrap only the original Android backend clear entry with one synchronous controlled exception before invoking it, after original broker and real Android proxy were applied and old renderer actually destroyed. Retain the original clear callback only to deliver it once late after the synchronous exception; it must be ignored and cannot refund quarantine. This leaves actual proxy state unproved and coordinator quarantined. No fake IDLE, release receipt, successful clear callback, recovery/reset of singleton or app restart inside test. Existing controller/preparation owners and actual broker retire normally; explicit offline snapshot recovery/recreation verifies no route acquisition, launch, I2P Start/Tor bootstrap or network request. Confirm the actual I2P native Link after quarantine, prove immediate pending-child invalidation/no launch and explicit same-byte local recovery. A late original clear callback cannot change quarantine or replay; another explicit confirmation while quarantined still refuses.

Alternatives: throwing after an actual successful clear callback does not model failed clear; a pure fake backend proves only local branching; widening ordinary-suite cleanup to clear quarantine hides lifetime authority. Use one exact method on the two existing owned read-only P053 AVDs via the original focused runner, append an explicit test admission argument, refuse other modes/AVDs/non-read-only selections. Existing IsolatedTorProbe default exclusion remains. Entire original guest/process retirement ends the unproved proxy lifetime, captured from host identity.

Risks: ordinary suite contamination, accidental fake cleanup, irreversible clear quarantine, snapshot/provider reopen, copied grant reuse and silent child startup. Exclude class from ordinary; test asserts explicit class/method/admission before effects, records real proxy application + original clear throw + runtime EMPTY but coordinator QUARANTINED. Tear down only actual renderers/files/hooks/monitors/preferences; keep original quarantined coordinator registered. Runner must terminate original emulator and capture same-boot PID/startticks absence before any later guest/test. A failed assertion remains failure.

Order: preserve terminal current Direct5 inputs/APKs/XML/ownership retirement first. Append this analysis to P053 ticket and summarize. Add isolated test using existing package test helpers, constrained exact focused selector and positive/adverse runner controls. Build/JVM/lint, exact method on API30 with real WebView/proxy/native broker, preserve exact APK/source/XML/cell and original emulator retirement. A supported source-matched API36 check follows current Library refinement runtime check; no claim from compile or fake plumbing. No production behavior, API contract, settings, VPN, phone or architecture change.


### Live peer terminal-before-code diagnosis (2026-10-19)

The Direct5 batch passed its exact-byte first method and opaque-export method.
The negative method passed its immediate early-Cancel flag and original drain,
then reached the malformed17-byte sender. Its original host receipt at11:35:28Z
records done=true/ack=false with sockets=closed=0 and no allocated code. The test
waited350s for code despite that terminal receipt; the original SendFile error is
not retained by the synthetic peer. This proves failure before an offer, not an
app malformed-content defect or exact external-network cause. Retain that failure.

Correct the test helper at its original control boundary: after original peer
retirement, publish a nonsecret finite setup-error kind/code-allocation fact; never
expose the connection code, raw error/URL or payload in retained host logs. The
Android response waiter must fail immediately if done arrives before its expected
field. Preserve original wait ceilings, no retry, no replacement peer, actual
retirement/zero sockets and app negative expectations. Alternatives of extending
the timeout or inferring a transfer defect from missing code do not address a
terminal producer. Validate the fixed decision with host-side controlled no-
network input and build the actual Android test. Do not rerun unchanged public
network cases merely to obtain a green batch; the negative cases still need their
real successful admission and malformed/refusal evidence later.


The actual Direct5 batch ended3pass/2fail, no errors/skips. Both failed methods
waited for a synthetic peer code that never arrived; the final receiver method
did not establish its held-UI five-minute case in this batch. The exact-byte,
opaque export and Selected-post receive/preview methods passed. Preserve1512
unchanged inputs,1186 JVM results, ordinary APKs, exact5 XML, original emulator
and host-peer retirement and empty original cgroup in
`.scratch/p053-live-direct-api30-1/evidence/checkpoint.json`. No full5/6 or native
Tor acceptance, malformed-content failure diagnosis or dependency approval follows
from those partial results.

Separately, the user explicitly approved production source-client and original
worker/broker implementation on2026-10-19. See the approved
[direction](../../design/P-053-production-client-worker.md). No activation is
authorized before the complete finite policy, composed ownership/runtime evidence
and final review. Production DNS/VPN and SPEC/phone changes remain unapproved.

Implementation sequence for that approved direction: first make the exact complete
client source/tool/resource/notices closure clone-relative and reproducible offline,
with one coherent implementation and unchanged default policy; then replace the
prototype ThreadLocal with explicit immutable original-Call policy propagated through
real connection/HTTP2/decoder owners. Add exact original worker grants and source-
owned exchange/pause binding using the existing broker capacity, controllers and
retirement rather than endpoint/URL guesses. Complete the resource ledger and
finite attempts/cleanup/refund before viewer activation. Verify source-default
Direct/Tor plus hostile wire/actual TLS and original I2P composition, sixteen
charged handles/physical capacity, stale/late/refused ACK and exact clock/Stop
controls. Unknown TLS/provider/inspector/redirect/transient owners remain explicit
gates; successful queue caps cannot stand in for that full proof.


### User-directed debugger reassessment and expiry UI (2026-10-19)

The user supplied a read-only reassessment separating existing controls, app-owned
connection clocks and the stricter internal-buffer admission requirement, and
asked to step back from assuming a fork. The user then said expiration may be
acceptable if warning shows how much time remains. No production source-client
module was added; published OkHttp remains selected. Implementation permission
for a fork is historical authorization, not the current implementation choice.

The [published-client reassessment](../../design/P-053-published-client-debugger-reassessment.md)
compares three options and proposes exact B-12 replacement text for the recommended
ordinary shared-pool/running-clock approach with actual deadline observations,
warning/countdown, preserved epochs/controls/lifetime/Stop and no replay. It
explicitly removes private-pool/exclusive pause receipt/clock exclusion and extra
internal-library heap admission promises; it does not pretend stock timeouts
solve the measured buffering issue. This is a proposal requiring explicit SPEC
approval. Do not implement weaker behavior or edit SPEC merely from the earlier
fork permission or the user's in-principle openness to expiration.

Meanwhile latest Library13 passes on API36/x86_64/4KiB/WebView133, ordinary build/
lint/1186 JVM, unchanged inputs and actual original emulator/scope retirement:
`.scratch/p053-library-full-api36-2/evidence/checkpoint.json`. This covers the
current action-guard production source; terminal proxy-quarantine test only
compiled in this batch and still requires its own actual isolated method.


The user explicitly approved “Approve the proposed B-12 amendment”. Applied only
the exact four-paragraph replacement in the published-client reassessment;
SPEC's preceding admission-epoch paragraph and following physical connection/
router/generation/lifetime requirements are preserved. Existing min30 and all
other user-approved SPEC edits are untouched. Published OkHttp/shared pooling is
now the selected baseline. No source-client module or production fork was added.

Implement the approved five-step plan in that reassessment: original request
admission/handles and cleanup; bounded original-worker timer observations with
actual public client connection identity/currentness; localized warning/countdown
and no UI-thread waits; real I2P epochs/controls/response/expiry/reuse/loss/Stop and
adjacent checks; final fresh Astra review across all five P053 areas. The debugger
remains unavailable during implementation. The removed heap admission guarantee
is not claimed solved, and no automatic send/replay or timer extension is allowed.

The Bounds paragraph's obsolete reference to excluded acknowledged pauses was
also replaced with the approved running-clock behavior. Otherwise retaining that
reference would contradict the exact approved replacement. It adds no behavior
beyond the user-approved running timers; other physical/router limits remain.


### First countdown component: original broker observations

The accepted socket's original Session owns final active deadline and volatile
lastActivity; existing pumps update the latter only on real I/O. Add an immutable
read-only observation under the original broker lock, only for an admitted I2P
relay session selected by its actual accepted client source port and a lazy
positive incarnation. Subsequent observations require that exact incarnation.
No socket/stream/thread is created, no clock is reset, no progress is synthesized,
and no readiness/continuation/pause/retirement/refund authority is returned.

A stale/missing/nonrelay/retired/invalid identity returns unavailable. Lazy positive
incarnation allocation saturates to unavailable on overflow without changing
ordinary route admission. Do not call remote generation suppliers or perform I/O
under the observation lock; future service/controller checks independently retain
authenticated generation and current client Connection ownership. The public
observation is not that future IPC or client binding proof.

Risks are accidentally refreshing idle time on polls, replacing active origin,
leaking another session's timing or treating a read-only snapshot as a lease.
Validate on controlled real numeric sockets: pre-relay refusal, elapsed time
subtracted, unchanged absolute idle/active origins across observation, actual I/O
refreshes only idle, stale incarnation refuses another connection, original
close/retirement removes observation, and repeated observations cannot prevent
actual idle EOF. Run the full existing broker JVM class, debug build and lint.
Then wire bounded original-worker observations and public client identity with
separate actual Android evidence; keep production debugger disabled meanwhile.


The first read-only timer component passes all26 existing/new broker JVM methods,
debug assembly and lintDebug (0errors/318warnings). Exact code inputs, XML/log/
lint and main APK are in `.scratch/p053-timer-component-1/checkpoint.json`. Real
controlled sockets prove elapsed-before-observation, no polling clock reset, I/O-
only idle refresh, unchanged active origin, stale/replacement/closed refusal and
actual idle EOF despite polling. This is not worker IPC/client binding/UI/native
I2P runtime proof. The debugger remains disabled while those gates are implemented.


### Bounded timer status composition (before coding,2026-10-19)

The original router loop already calls wireSnapshot every25ms and the service
publishes its authenticated STAGE status at most once per second, including idle
periods. Reuse that publication: retain the original broker reference through
the same Generation callback, append at most16 relay timer rows to STAGE, and
validate/decode them only after existing exact worker/generation authentication.
No extra thread, polling IPC command, pending request queue or pause-control
protocol is needed. Original watchdog, STOP/RUN fence, clocks and readiness remain.

A fixed immutable timing table validates unique source ports/incarnations, all
parallel-array lengths<=16, nonnegative bounded remaining times, no future clock
and freshness<=2s. Copy into immutable entries; unknown/stale data becomes absent
and never a nominal full timeout. Anchor remaining values conservatively to the
worker elapsed time captured BEFORE broker snapshot collection, then subtract
delivery/display delay. Source nano clocks never become parent absolute clocks.

Snapshots are observations only: a parent countdown reaching zero does not prove
the worker actually closed the socket, and can never select a debugger decision.
Real traffic can refresh idle before a later status arrives. Missing/invalid data
cannot grant readiness, change limits, restart work, mint eligibility or retire
resources. Exact current public client Connection/socket binding remains a
separate gate before response pauses are enabled.

Test immutable/malformed/duplicate/oversized/stale/future/elapsed tables on JVM,
plus original broker batch rows and source incarnation/retirement regressions.
Build debug/test APKs and lint. Then actual source-matched Android status and
public client binding tests must prove the composition before viewer activation.


Timer status composition passes1194 JVM methods/102reports, ordinary debug/test
assembly and lint (0errors/318warnings), unchanged1517 inputs and actual diagnostic
DEX/CA/profile/manifest exclusion. `.scratch/p053-timer-status-1/checkpoint.json`.
No actual worker IPC or original-I2P countdown proof is claimed from this build.

### Published-client connection observation binding (before coding)

The existing I2P renderer creates a fresh client with default EventListener.NONE.
Add a factory there: untagged/ineligible Calls retain NONE; an eligible original
request may carry one route-created timing observation tag. RedirectCookieUtils
already derives that selected client and traverses redirects in the same Call, so
the factory/tag survives without private pools or replacement Calls. Bind the
actual first Call in the factory; tag reuse by another Call/clone refuses before
execute. Listener callbacks only record actual Connection acquire/release/failure,
with no I/O, external callbacks or route/worker mutation under the observer lock.

On a timing read, independently check current renderer/native route and the
actual Connection's SOCKS Proxy address, public Socket open/connected state and
actual numeric loopback local port. SOCKS Socket.getPort may describe destination
port, so it is not the broker endpoint. Match the source port only within the
authenticated current worker table; retain that accepted-socket incarnation for
this acquisition. Recheck exact acquired Connection object and route after reading.
A released old Call cannot borrow another Call's reused connection. Public release
is a presentation observation, not a heap/transport-retirement or cleanup refund.

Missing table, wrong proxy/socket, stale incarnation, invalidation or changed
acquisition yields unavailable. A valid release shows no active connection, with
remaining session time. Failed original Call reports failure. No observation
resets clocks, sends/cancels a Call, grants readiness, replays or enables debugging.

Use actual published OkHttp/real owned SOCKS broker+HTTP fixtures on JVM to check
local-port binding, actual acquire/release and shared connection reuse, exact
response bytes, missing timing refusal, terminal failure and reused-tag refusal.
These host checks do not prove Android SOCKS/TLS metadata or production worker
composition; actual emulator/original-I2P checks remain before UI activation.


Published-client binding passes1196 JVM methods/103reports, debug/test assembly
and lint (0errors/318warnings), unchanged1519 inputs. Actual host Call events and
SOCKS source port match the original worker-style broker incarnation; two actual
HTTP responses reuse one physical connection, while the released first Call
remains released. Tag reuse refuses before a second Call executes; missing timing,
route invalidation and actual SOCKS failure are observed. Evidence:
`.scratch/p053-timer-binding-1/checkpoint.json`. Android Socket/TLS and real worker
composition remain unverified; no debugger controls have been enabled.

### Eligible handle ownership through original cleanup (before coding)

ViewerRequestScope removes active work before asynchronous cancellation/body
closure. That is UI validity, not resource retirement. Extend that original owner
with an optional logical-capacity claim, a producer-finished barrier and counted
actual disposal completions. Attach before any Call/body allocation. Claim refund
requires terminal ownership, the original request producer's final exit, all its
Call-cancel/body-close operations returned, and no uncertain cleanup exception.
A cancel acknowledgement alone, activeCount zero, EOF/close enqueue, callback or
interception return cannot refund. Late response disposal registered before the
producer exits remains charged. Failure keeps the claim; no automatic retry/refund.

One controller-owned sixteen-slot budget spans renderers and retained old-generation
main-process cleanup. A new private worker cannot mint sixteen more while old
main-process cleanup is blocked. The capacity object grants no route or request
authority. Unattached allocation can be released; once attached only original
scope cleanup can release it. No queue/extra worker is introduced. Ineligible
Direct/Tor cleanup retains its existing path without retaining extra scope owners.

Keep actual blocking cancel/close and budget completion outside scope locks.
Retain the existing independent cancellation/body pumps and executor-rejection
fallback; preserve completion ownership when tasks move to a process pump. Add
meaningful scope regressions for cross-scope16 capacity, late response/producer
ordering, transferred body EOF/close, blocked closure with independent cancellation,
uncertain close/cancel and duplicate/stale attachment. Re-run original scope tests
and full JVM/build/lint before later viewer admission/producer-finally wiring.


Cleanup ownership now passes1202 JVM methods, debug/test assembly and lint with
unchanged1520 source inputs in `.scratch/p053-debugger-cleanup-1/checkpoint.json`.
Six new scope regressions prove16 shared slots through actual cancel/body close,
producer/late-response ordering, transferred EOF, held closure with independent
cancel, uncertainty and duplicate/late attachment. Viewer wiring remains next.

### Viewer integration and live time presentation (before coding)

Capture immutable admission on the original scope Handle under navigation
admission before any checkpoint/client/Call. Eligible work reserves/attaches the
controller's shared slot before allocating the timing tag or Call; ineligible
work uses the ordinary path. Original Handle retains identity/timing across the
existing retained-response handoff; no new logical request or refetch is minted.
All producer exits after reservation use finally to report producer completion;
pre-reservation refusal holds no capacity. Tag only the original built request;
existing redirect client/Call derivation carries it normally.

Response checkpoint waits at most2s on its request thread for valid current
connection/release observations. Make observation refusal atomic with epoch
admission in RequestDebugger: a revoked/ineligible epoch continues normally before
checking the observation bit, so debug off cannot accidentally turn a stale
observation into refusal or revive an old request. No I/O/callback is added under
the debugger mutex. No observation means a specific refused response, no fallback.

Expose notice plus one UI-only countdown callback for the oldest paused work;
show actual idle/active/session time, not a new full timeout. Pre-send no-app-Call
state and positive release are distinct; native form forwarding reports its
unobserved native connection time rather than inventing an app Call. Missing
time is unavailable. A countdown reaching zero never decides work. Show the
warning in a visible long-wait prompt as well as the panel; emphasize <=15s and
announce threshold/state changes, not every second. Use all four locales. Cancel
the UI callback with Activity stop/destruction and re-evaluate actual head after
STEP/DROP/RUN/off; no stale pause/prompt may regain authority.

Enable wiring in the local worktree only after these code gates are complete;
normal default is still debug off. Local/runtime verification and final review
remain required before integration. Update the old local I2P unavailable-control
expectation to the explicitly approved visible notice/future-admission behavior,
without starting a router. Then run actual source-matched Direct/Tor and I2P
control/expiry/Stop flows; component/JVM success is not runtime acceptance.

Viewer correction check found a first-binding ambiguity: a recent cached row could
precede the actual public connectionAcquired event and use a recycled local port.
Require a worker observation strictly after that event for the initial incarnation
binding. Later observations must keep the exact incarnation. This is a bounded
read-only timing refusal, not a new transport or pause protocol. Add a cached-row
regression using the actual shared-client fixture, including same-ms refusal.

Viewer wiring first check passed1205 JVM methods, debug/test assembly and lint
0errors/318warnings with1524 unchanged inputs in
`.scratch/p053-debugger-viewer-1/checkpoint.json`. This is compilation/component
evidence, not Android/I2P acceptance. Correction: a stale timer after STEP is not
proof of response failure. Keep timer availability as admission to a new response
pause only. Surface actual transferred-body read failure through one optional
original-handle callback, called once outside the scope lock and fenced by the
original workload. Clear it on disposal. Cancellation/retirement must not report
a synthetic expiry or mint a replay. Test both read overloads, invalidation and
callback failure preserving actual cancellation/cleanup.

Next actual component check: stock published client on owned Android API30/36,
with a local TLS peer through the actual broker and public Connection/socket
metadata. Exercise HTTP1 reuse and simultaneous shared HTTP2 calls, actual idle
refresh while another response is held, exact bodies and original caller/peer
closure. This establishes Android metadata/ALPN behavior only, not an original
private-worker I2P route or its authenticated timing IPC; that remains a separate
composed viewer check. No diagnostic fork, shipping CA or new product dependency.

### Actual published Android timing and original archive quarantine (2026-10-19)

The corrected viewer/stream ownership source passes1207 JVM methods, debug/test
assembly and lint0errors/318warnings. The same1525 source inputs and ordinary APKs
pass both Android TLS timing methods on API30/x86_64/4KiB/WV83 and
API36/x86_64/4KiB/WV133. HTTP1 reuses one actual connection for distinct Calls;
shared HTTP2 transfers an exact second response while the first is held, refreshes
its observed idle time and never resets active lifetime. Original peer/broker
closure and exact emulator incarnation retirement passed. No source-client classes,
diagnostic profile or fixture CA is in either ordinary APK. Evidence:
`.scratch/p053-published-timing-api30-1/evidence/checkpoint.json` and
`.scratch/p053-published-timing-api36-1/evidence/checkpoint.json`.
These are real Android socket/ALPN component results, not private-worker IPC,
original I2P, debugger UI, DNS or complete P053 acceptance.

The previously compiled isolated archive quarantine method also passes on actual
API36/x86_64/4KiB/WV133 using those unchanged sources/APKs. Real proxy application
precedes the controlled clear exception; the original coordinator remains
quarantined through two same-byte offline recoveries, recreation and late callback.
No child launch, I2P preparation, Tor start or automatic navigation occurred.
No coordinator reset or successful-clear cleanup is used; original guest/process
retirement is verified. Evidence:
`.scratch/p053-archive-quarantine-api36-1/evidence/checkpoint.json`.
This closes that controlled archive negative case only, not natural provider
failure, API30 coverage or DNS containment.

### Original I2P debugger composition plan (before coding)

Add one exact opt-in emulator-only method with the ordinary published client.
Use the original production I2P controller, worker, native route and viewer; no
fixture ready state, replacement socket, timer override, fork or CA. Reuse the
published I2P project Destination and existing naming transaction/foreground/
Start/Load/retirement helpers, preserving accepted names and identity. A network
interceptor observes only the original exact main URL, preserving the selected
client factory, pool and protocols. It is not a DNS or total-byte observation.

Require a visible switch/notice, pre-send DROP with zero main-URL sends and actual
logical cleanup, two explicit pre-send STEPs, then original authenticated-worker
connection time at the response pause. Observe unchanged pause/sends while real
idle/active clocks elapse; require the live final15-second warning. RUN releases
the existing response without another main-URL request. A new enabled epoch and
explicit Load pause before send; Stop must invalidate it and prove original
worker/native/proxy retirement, cleanup and retained identity. No bootstrap/page
retry or alternative seed follows a failure. A modal long-wait prompt, if present,
uses its real RUN action rather than clicking a covered control.

The runner owns an exact --full/read-only method selector, two API30/36 owned AVDs,
positive SDK/ABI/page-size admission and its private instrumentation arguments.
The existing isolated marker excludes the method from ordinary suites. Extend
only its explicit discovery exception and finite20-minute runtime (10-minute
existing startup ceiling plus composed page/countdown/retirement). Add runner
positive/adverse selector coverage before actual runtime. This validates the
actual path; remaining subresource/epoch/loss/native-form/expiry cases and full
P053 DNS/adjacent/review/integration gates remain explicit.

The new exact I2P debugger runner selector and adjacent admission/cleanup controls
pass five focused fake-SDK runner tests in
`.scratch/p053-i2p-debugger-runner-controls.log`, including class-only/non-read-only/
foreign-AVD/filter conflicts refusing before build. No emulator was used for those
five controls; the real composed method remains unrun at this point.

### API30 fixture-read correction from the first original debugger run

The first composed method failed before Start/naming commit at its new asset read:
`InputStream.readNBytes(int)` is absent on actual API30. The result is
`.scratch/p053-i2p-debugger-api30-1/evidence/checkpoint.json`: one failure, unchanged
1526 inputs/APKs,1207 passing JVM methods and actual original emulator retirement.
This is a test compatibility defect, not I2P acceptance or an engine failure.
The attempted late ADB progress read found the already-retired guest; its bounded
logcat read timed out and provides no worker observation. Kernel retirement is
established separately from the original host identity, not that ADB absence.

A focused source audit finds the same unsupported InputStream methods in the
existing browsing, adverse and owned-TLS fixture asset reads. Production sources
contain no such call in this search; Files.readAllBytes is a separate supported
NIO API. Replace only those four asset reads with one Android-test-only bounded
read helper using supported read(byte[],off,len). Preserve caller-owned closure,
exact8192/16384/32768 limits, refusal on excess/zero progress and every original
runtime assertion. Do not raise SDK again, change bytes or skip assertions.
Then rebuild and rerun the changed exact method; this is not an unchanged retry.

### Second original-I2P debugger result: scoped prefix, destination429

The API30 fixture read is fixed. The exact second method fails at the post-RUN
page-success assertion with the real destination's HTTP429. Preserve
`.scratch/p053-i2p-debugger-api30-2/evidence/checkpoint.json` and
`partial-assertions.json`,1527 unchanged inputs, exact ordinary APKs,1207 passing
JVM methods and original host emulator retirement. No public-site retry or
alternate endpoint is selected.

The source-matched executed prefix passed actual foreground/unmetered Start/full
route readiness, visible notice/switch, pre-send DROP with zero original-URL sends
and actual claim cleanup, two pre-send STEPs, original authenticated worker table
plus bound actual public Connection, elapsed idle/active/session observations,
unchanged paused head/one original-URL request while clocks run, and the actual
final15-second warning. RUN was invoked. These are scoped prefix assertions before
the failure, not a passing full method. Successful page delivery, post-RUN count,
next epoch/Load and explicit Stop assertions were not reached. The normal finally
requires original controller retirement and exact naming-value restoration; the
independent host identity also confirms original guest retirement. Captured live
worker PID5829/startticks11392 is an observation, not a retirement receipt itself.

Keep the original success check intact. Remaining successful-body/explicit-Stop
checks need an owned endpoint rather than another unchanged public-site request.
Reuse the existing owned-I2P host fixture and bounded diagnostic profile without
fork selection/production trust changes; plan that exact composition before
coding. Meanwhile actual local I2pVisit controls and ordinary debugger regressions
can proceed with the current ordinary APK, preserving this incomplete result.

### Actual local I2P entry/debug controls on API30

Eleven ordinary-selected I2pVisitActivity methods pass on actual API30/x86_64/
4KiB/WebView83,1207 JVM methods, exact source/APKs and original emulator retirement:
`.scratch/p053-i2p-visit-controls-api30-1/evidence/checkpoint.json`.
The updated debugger switch arms future admissions without Start/replay and
recreation remains off. The source includes twelve methods: the separately marked
`globalTorPreferenceCannotStartActualTorThroughI2pEntryConsentOrRecreation` is
excluded by the normal IsolatedTorProbe filter, not counted as a pass. The initial
receipt script counted all twelve and stopped; its immutable initial copy and
`verification-correction.json` preserve that bookkeeping correction. The corrected
receipt requires the exact source marker/unchanged runner exclusion and exact
eleven actual cases; no runtime rerun or assertion was changed.

### Ordinary debugger preservation and retained binding correction analysis

All13 current ordinary RequestDebuggerDeviceTest methods pass on actual
API30/x86_64/4KiB/WV83 with1207 JVM methods, exact source/APKs and original guest
retirement: `.scratch/p053-debugger-adjacent-api30-3/evidence/checkpoint.json`.
This preserves controls, prompt semantics, reload, recreation and lifecycle
cancellation in the ordinary route. It is not original I2P or native-Tor proof.

A focused correction check identifies a second producer lifetime in retained
redirects: the original adapter reports producerFinished when retaining its
response; a later destination callback binds the already-owned body. transferBody
checks under the scope lock, then calls body.byteStream outside it. Cancellation
can close the original Call/body and refund its claim while that external binding
is still executing. The first producer barrier alone cannot cover this consumer.
The claim must remain until this actual binding exits too. Keeping arbitrary
callbacks under the lock would risk blocked UI/cancellation and is rejected.

First reproduce with the original scope: attach one claim and real file-backed
body, finish the original producer, hold its later source-binding callback, cancel
and drain original Call/body cleanup. Assert the physical file channel is closed,
yet the logical charge is retained until the actual binding exits. Join the original
thread, verify one closure/refund and refused stale reads. This distinguishes
completed disposal from the still-running consumer and requires no network.

Then count eligible in-progress body bindings under the original scope lock before
calling the body outside it. Include zero bindings in claim-retirement conditions;
finally decrement and re-evaluate outside the lock on every return/exception. One
transfer remains the existing maximum; no queue/thread/pool or new authority is
introduced. Direct/Tor handles without a debugger claim retain their path. Preserve
retained-response bytes, exact identities, asynchronous independent cleanup pumps,
actual-close and uncertainty barriers. Run the discriminator before/after, then
full JVM/build/lint. This fixes the approved app-owned cleanup contract, not the
removed complete library/heap guarantee or a new architecture.

The focused original-source regression reproduced the exact early refund:
physical file closure and Call cancellation returned, but the still-held later
body binding saw its original budget already0 instead of1. Preserved source/XML/
failure in `.scratch/p053-retained-binding-repro-1/checkpoint.json`. The original
consumer joined in finally; no emulator/network was used. Add pendingBindings to
the existing handle only for claimed work, increment before external byteStream
binding and decrement in finally; actual retirement now also requires zero bindings.
All callbacks/blocking I/O remain outside scope locks. Full verification follows.

The retained binding correction passes1208 JVM methods/103 reports, ordinary debug/
test assembly and lint0errors/318warnings with1527 unchanged inputs. Actual DEX/
manifest/CA checks still exclude all diagnostic client/DNS/archive/profile classes
and trust. The new file-backed regression proves the original charge remains1
through actual file/Call disposal and refunds only after the retained consumer joins;
stale reads refuse. Evidence:
`.scratch/p053-retained-binding-fix-1/checkpoint.json`.
The scoped Android timing/UI/quarantine results above precede this narrow claimed-
only binding change; do not present them as latest-source full P053 runtime proof.
No original public-site retry, source fork, production VPN, phone change, staging,
commit, review or integration followed. The owned fixture composition draft is in
ignored `.scratch/p053-owned-debugger-next-plan.md` and must be finalized in this
ticket before its implementation.

### Owned response/Stop composition: selected implementation plan


Preserve the public success method and its HTTP429 failure/passed-prefix capsule.
Do not rerun that public URL, accept429 as successful delivery or weaken its check.
Use the existing I2pOwnedTlsFixture host router/keys/pinned signed bootstrap/TLS
and actual Android controller/worker/native route. No production dependency/fork,
new operator, TLS bypass, synthetic ready state or phone. Existing fixture paths
and cert negatives remain; its Connection:close response cannot provide a live
worker timer after it closes, so a debugger-only held response is necessary.

Before code copy this complete implementation plan into P053, including risks and
focused checks. No approval is needed for routine owned-fixture verification within
the already authorized emulator scope; production VPN/B13 remains unapproved.

Minimal first extension: owned positive TLS endpoint `/debugger` sends200 headers
with exact bounded Content-Length/HTML title and keeps its original I2P/TLS stream
open while awaiting an explicit one-use release. First keepalive body must not
finish/close during response inspection. A separately bounded `/debugger-release`
request on the same original current route releases the original body. It is test
coordination, not a replacement product request/ready receipt. Preserve actual
original timeout clocks and sixteen physical slots; the helper's extra request
counts normally and must retire. End with actual body/claim disposal, a new epoch/
explicit Load held pre-send, explicit Stop, original retirement and identity/names.

The test helper request preserves original client/factory/pool/protocols and is
untagged explicit test coordination; no product debugger admission is bypassed.
The server request/response bytes, waits, thread pool, outstanding holders and
connection receipts must retain finite original bounds. Existing host fixture has
15min independent lifetime; do not quietly increase it or change product walls.
Keep exact original first-body/worker/descriptor ownership and no replay. A natural
expiry path can intentionally omit release and verify actual read failure plus
visible may-expire feedback and no resend in a separate explicitly bounded case.

Create a new exact-owned method/profile rather than changing the public result.
A fresh per-run nonce/CA/profile manifest pins every diagnostic asset; the original
naming transaction accepts only exact owned Destination mappings and restores
prior values after verified retirement. Diagnostic debug CA only, no shipping CA.
Reuse original healthy-boot-before-host-start handoff to avoid the previous
simultaneous host-router/guest boot health failure. Host256MiB, original overall
5G/6G/512M/300% cap, no extra daemon, VM or phone; fixture and guest retire by
original captured namespace/boot/PID/startticks and direct-child wait.

Reuse scripts/probes/p053-http-i2p.py freeze/incarnation helpers where possible,
but DO NOT run test-http-bounds.init.gradle or dependency substitution. New small
ordinary-classpath init task should use the actual testDebugUnitTest classpath,
retain explicit NO-SOURCE omission receipts and source-freeze it before launch.
New profile init validates exact kind/nonce/file hashes/owned scratch paths and
adds only debug fixture CA + androidTest assets. The runner exact new selector
controls profile inputs/SDK, clean source-overlay transition, diagnostic DEX/CA
admission, host readiness after healthy boot, and finite instrumentation deadline.
Positive/adverse selector/profile tests before actual launch. Ordinary clean +
DEX/manifest/CA exclusion after the diagnostic is mandatory.

HTTP1 original I2P observed through final15 already in HTTP429-prefix run; full
successful delivery/explicit Stop remains required. Android published TLS/shared
HTTP2 component2eachAPI30/36 already passes. Do not call it original-I2P H2 proof.
If a composed H2 endpoint is required, extend this same bounded owned fixture's
TLS ALPN/H2 peer using existing fixed-frame test helpers, not a client fork or a
new production stack. Do not repurpose its wrong-host/untrusted cert endpoints.


The first owned positive method holds for two seconds to prove elapsed original
connection/session time, then explicitly releases the body through a bounded
same-route fixture-control request before RUN. The separately preserved public
method already reached its actual final15 assertion before HTTP429; neither that
check nor failure is changed. This owned method supplies successful exact bytes,
post-RUN main-URL count, new epoch/Load and explicit Stop evidence. It does not
claim an original-I2P H2 or natural-expiry result from this HTTP1 fixture.

One host hold at a time, a90s independent hold ceiling, the existing four-thread/
sixteen-queue/64-connection/4MiB response/512-receipt bounds and15min host lifetime
remain. A fresh32-hex nonce gates both debugger-only URLs, with one-use release;
unknown/missing/duplicate holders refuse. Header/body writes, waits and closures
stay outside the hold lock. After successful body write, retain the original
connection until original EOF or the existing finite60s read timeout. This timeout
is fixture cleanup, not app retirement proof. Original app and host retirement
are verified separately. Existing ordinary fixture paths/negative certs stay fixed.

Use the current test task's published-client classpath for host compilation; no
source-client substitution/init/module. Generated profile assets and fresh CA are
bounded/hash-checked before build and checked in actual APKs. Boot guest alone,
then start its original owned host peer, then instrument only after peer readiness.
Runner fake-SDK controls cover exact selector/read-only/ownedAVD/conflicting fields
and profile misuse. Host protocol helper tests cover one-holder/release/nonce/bounds
without an Android or alternate transport claim. Run actual API30 first; inspect
failure before any changed-input follow-up. Preserve original PID namespace/boot/
PID/startticks/direct-child waits; ordinary clean/DEX/manifest/CA exclusion follows.

Owned fixture nonce/holder/release controls pass three new JVM methods alongside
all1211 tests/104reports; ordinary assembly/lint0errors/318warnings and published
classpath capture pass in `.scratch/p053-owned-debugger-host-controls-1/checkpoint.json`.
Four focused fake-SDK runner controls and five profile-shape/hash/source-member
adversarial controls pass. The first fake positive caught artifact validation
inserted before run_dir initialization; that original log is retained. Moving it
after the actual build fixes the ordering; no real emulator ran for that failure.
The positive fake now proves instrumentation waits until the host-ready record
is published after the original healthy-boot receipt. These are plumbing evidence,
not I2P or Android acceptance.

The new bounded wrapper and profile verifier use the ordinary published classpath,
exact fresh CA/nonce/resources, original shared6GiB scope, one owned guest and one
256MiB host JVM. No source-client init/substitution is used. Actual APKs must admit
the expected diagnostic CA/Test source and exclude all old fork/DNS/archive probes.
The new fixture preserves its actual existing512-receipt bound (the draft's128
was a transcription error),64connections/four workers/queue16/4MiB responses and
15min independent host wall. Runtime, source/APK matching and both original host
and guest retirement remain required; ordinary clean/exclusion follows the trial.


Owned trial1 stopped at the unchanged8192MiB preflight (6477available), before
build/peer/VM. After the user closed the browser, preflight9476MiB passed.
Trial2 clean diagnostic assembly,1211JVM/104reports and lint passed; artifact
admission stopped before VM/peer because the verifier matched both aapt2's
resource declaration and its filename. The original failure/APKs/source closure
are preserved in `.scratch/p053-owned-debugger-api30-2/checkpoint.json`.
The parser now matches only the exact anchored resource declaration; the same
actual APKs pass certificate/hash/DEX/manifest admission, including the compiled
network-security reference to the exact raw resource ID. No APK/runtime assertion
was relaxed. A fresh nonce/profile trial follows with the corrected verifier.


Owned trial3 reached the actual API30/WebView83 original-worker response: host
receipts show TLS, held headers, explicit release,130body bytes, original peerEOF
and holder retirement. The exact method FAILS at final naming-restoration guard:
“Original retirement before naming restoration”. This finally assertion masks the
primary failure, so no claim of page/title, fresh epoch or explicit Stop follows
from those host receipts. Original source1536inputs unchanged, APKs/results/logcat
and original host+emulator absence are saved under
`.scratch/p053-owned-debugger-api30-3/`. No OOM/max event; hard6GiB guard held.

Next discriminating correction is test evidence only: preserve the primary
Throwable, attach cleanup failure as suppressed, and emit bounded synthetic stage
plus original generation retirement/barrier fields on failure. Preserve exact
success assertions,30s retirement guard, names-only-after-retirement and no replay.
Renderer crash/termination appears in current logcat near teardown; it is not yet
attributed as cause rather than cleanup. Do not patch production retirement,
raise deadlines or rerun unchanged hoping for green. Compile the correction with
mandatory ordinary clean/exclusion; a changed-evidence owned trial can then expose
the first failed transition and which original barriers remain unresolved.

Ordinary cleanup/corrected-test compilation passes1211JVM/104reports, debug and
test APK assembly, lint and actual ordinary certificate/assets/DEX/manifest
exclusion, source1536inputs unchanged:
`.scratch/p053-owned-debugger-ordinary-1/checkpoint.json`.
A fresh exact-owned diagnostic now carries primary-failure preservation/stage
and original barrier evidence. Existing assertions/time limits remain unchanged.


The changed-evidence trial4 build passed; its initial runtime admission7586MiB
stopped before VM/peer. An unused-prepared-artifact run also stopped at7667MiB.
Both are preserved. After actual memory recovery, an ignored bounded prepared
runtime wrapper rechecked all1536source hashes, every frozen host member, the
unused nonce/profile and actual APK hashes, retained the original8GiB guard and
5G/6G/512M/300%scope, booted the original guest before starting the original peer.
Its artifact check ran in a separate process; no source/build/cert was changed.

`.scratch/p053-owned-debugger-api30-4/runtime-2/checkpoint.json` FAILS with the
preserved primary error: actual_body_disposal did not reach zero within10seconds.
The exact real page/title and main request count1 PASS before this assertion;
new epoch and explicit Stop were never reached. Original host/guest retired and
all source inputs matched. After Activity teardown original generation reported
PROCESS_LOST, Binder/process/writer complete and native clear pending; final names
restoration refused. This is not a successful Stop or full debugger acceptance.

Reassessment of this test: Loaded is a renderer observation, not original stream
EOF/close authority. ViewerRequestScope deliberately keeps the charge until its
original consumer EOF/close/invalidation and actual cleanup completion. WebView may
consume the exact content length without another EOF read/close. The current test
therefore conflates page completion with required disposal and never reaches the
explicit lifecycle action that should close the old stream. Actual ownership
leak/blocked cleanup remains an alternative and must be distinguished, not excused.

Next test correction: add a focused JVM case reading exact complete bytes without
EOF, prove the original stream stays charged, then explicit navigation invalidation
and actual closure/cancel refund. In the device case retain the exact response
work identity, record its bounded ownership fields, keep loaded/title/count checks,
then explicit new epoch/Load. Require that exact old work's debuggerRetired barrier
completes (not merely a total counter dropping); fresh paused work must remain
charged1. Keep existing original Stop/retirement and final zero/identity/name checks.
Fail on uncertain disposal. This replaces the unsupported page-loaded=>closed test
premise with explicit original disposal evidence; no product/spec/timer relaxation.
Run ordinary clean/build/JVM/lint/exclusion, then one changed exact owned method.

The exact-length/no-EOF ownership regression passes with all1212JVM/104reports,
ordinary assembly/lint and actual diagnostic exclusion:
`.scratch/p053-owned-debugger-ordinary-2/checkpoint.json`.
The app APK is byte-identical to ordinary1; only test behavior changed. Device
ownership observations acquire the original scope lock before reading monotonic
cleanup fields; they mint no route or disposal authority. Next clean diagnostic
compilation includes this test observation fence and unchanged production sources.


Trial5 clean build/JVM/lint/artifacts pass and API30 guest boot is healthy, but
host readiness expires at the original240s before instrumentation: two of three
shared TLS sessions became ready; the third certificate-negative endpoint did not.
Both captured original host+guest are retired; source1536inputs unchanged.
`.scratch/p053-owned-debugger-api30-5/checkpoint.json` claims no debugger result.

Fixture analysis/correction: this debugger method uses only purl-good.i2p; waiting
for wrong-host and untrusted endpoints adds two irrelevant network dependencies.
Select one original good endpoint only when the existing fresh32hex debugger nonce
activates the debugger-only mode. Ordinary TLS mode keeps all three unchanged.
Use a distinct exact `owned_debugger_i2p_session` readiness receipt; runner chooses
it only for the exact owned-debugger selector, legacy keeps its three-session
receipt. Wrapper must require the same new exact marker. No fresh readiness may be
inferred from one old receipt or cached state. Keep healthy guest-before-peer,
all existing caps/deadlines, independent body-holder ceiling and negative certificate
coverage in their original profile. Focused fake-SDK controls check both markers
and no premature instrumentation; ordinary build/JVM/lint/exclusion follows.

Four focused runner controls pass after the one-endpoint change, including exact
boot-before-peer/nonce selection, legacy-marker refusal before instrumentation,
and unchanged original three-endpoint TLS selection:
`.scratch/p053-owned-debugger-one-endpoint-runner-controls-1.log`.
These are fake-SDK/runner evidence, not Android/I2P acceptance. Ordinary cleanup
and final compilation of the corrected diagnostic follow before another actual
trial. Production sources remain unchanged by these fixture/test corrections.

Final ordinary cleanup passes1212JVM/104reports, assembly/lint and actual diagnostic
CA/assets/DEX/manifest exclusion at
`.scratch/p053-owned-debugger-ordinary-3/checkpoint.json`;1536sourceinputs match.
Shipping app hash8437834f05659259bcbeb37c8810a564af317ca7f2a1155eeaf165f8795eddd2
is unchanged by these test/fixture corrections. No live heavy job remains.
Next actual run uses the new exact single-endpoint marker and fresh nonce/profile;
its navigation/disposal/Stop assertions remain runtime-unverified. P053 remains
in-progress, no independent acceptance review or integration is claimed.


Trial6 single-endpoint peer achieved its exact readiness marker, so the unused
negative-endpoint dependency is removed. Actual instrumentation was invalidated
by host ENOSPC: tools/resource-monitor writes failed and the guest stopped answering
bounded shell queries despite ADB transport reporting device. No debugger runtime
assertions are claimed. After disk space returned, the original wrapper was asked
to run its cleanup. Its20s observation expired; the same original launcher then
exited, and exact emulator/peer namespace/boot/PID/startticks plus empty original
scope were independently verified. No replacement was launched from a timeout.
All1536source inputs matched. Preserve
`.scratch/p053-owned-debugger-api30-6/checkpoint.json` and its raw logs.

Completed immutable evidence was preserved: two exact app APK copies and identical
frozen host members from finished trials were hash-checked and hard-linked, retaining
every path/content (445567213bytes reclaimed). Later filesystem availability rose
to42GiB, beyond this deduplication; no attribution is inferred. Original current
trial inputs/identities/names were not deleted or linked while live.

Add a simple10GiB available-disk check to the owned diagnostic wrapper before
classpath/build preparation and again before guest launch; use actual statvfs
available-to-user bytes, retain all memory/CPU/guest guards, no new worker/monitor,
no product architecture or timeout change. This prevents starting this bounded
fixture near a full host filesystem; it cannot guarantee other processes will not
consume space later. Mandatory ordinary clean/JVM/build/lint/exclusion follows.
A fresh run after verified retirement and restored disk headroom is a changed
environmental attempt, not an unchanged debugger-failure retry.

Ordinary4 passes1212JVM/104reports, assembly/lint and actual CA/assets/DEX/manifest
exclusion,1536inputs unchanged. Trial7 will use a fresh unused nonce/profile after
restored host disk and exact old scope retirement, with the new10GiB preflights.
No production source/contract, existing memory floor or timeout changed.

Trial7 stopped at7347MiB memory preflight before build/VM/peer; disk preflight
passed. Later actual host MemAvailable9230576KiB permits a new guarded admission
check. Preserve trial7; no runtime result was produced.
Read-only DNS alternative source investigation saved pinned Android11r48 official
WebViewFactory/UpdateService/SystemService hashes in
`.scratch/p053-dns-isolated-host-source-1/receipts.json`. UpdateService explicitly
publishes its Binder with allowIsolated=true, so Binder service availability alone
cannot rule out an isolated WebView host. Actual storage/services/child startup,
DNS ownership/refusal and feature preservation remain unknown. Surface embedding
provides no network-confinement proof. No new architecture implemented/selected.


Trial8 full build passes but its first runtime admission8124MiB<8192 stops before
VM/peer. Its unused profile, every1536source hash, frozen host members and actual
APKs were rechecked without rebuilding; prepared runtime1 passes both memory
admissions10664/10544MiB and disk headroom, healthy boot, original one endpoint.
`.scratch/p053-owned-debugger-api30-8/runtime-1/checkpoint.json` reaches the exact
loaded page/count1, new epoch/explicitLoad and exact original work disposal barrier.
Its next assertion FAILS on a test error: capacity() calls main-only controller.get
from the instrumentation thread. The real work log is terminal/producerFinished/
debuggerRetired true, pendingDisposals/pendingBindings0, disposalFailed false.
No product cleanup weakening is justified. After normal Activity-exit cleanup,
retirement COMPLETE/OWNER_LOST and Binder/process/writer/native alltrue with no
failed barriers; names restored. Original host/emulator actually retired. Explicit
Stop was not reached, so it remains an open required assertion.

Correction: run the one fresh-capacity assertion in BoundedActivityAction like all
other calls to capacity in this method. Check all call sites before the next run;
no controller threading rule, product source, timeout or assertion changed.
Reuse existing1212JVM source evidence; clean ordinary assembly/test-assembly and
actual exclusion are required after this diagnostic. Full lint/JVM need not be
repeated for this one test-thread change; actual next diagnostic compiles it.

Ordinary5 assembly/test-assembly and actual diagnostic exclusion pass with1536
inputs unchanged;941production/JVM/resource/build inputs are exactly identical
to valid trial8 JVM/lint evidence1212pass. No production source changed.

Brief test correction check also identifies a scheduling assumption in the same
assertion: a late old subresource can still be cleaning up after the main response
has retired and the fresh head exists. B-12 intentionally permits such charged
old cleanup alongside the new request (within16), rather than requiring an
instantaneous refund. Require the unchanged exact count1 on the Activity thread
within the existing10s disposal deadline, retaining the exact old-work barrier;
do not substitute head/UI completion for resource disposal. This both fixes the
main-thread error and tests actual all-old cleanup completion before Stop.


Trial9 full build/JVM/lint/actual artifacts and resource/disk admissions pass.
The exact API30 method stops before route readiness in6.238s: original pinned
bootstrap reports https-status-429; no application destination stream reached the
owned peer and no debugger assertions ran. Current explicit navigation/Stop test
correction remains runtime-unverified. Original host/emulator retired and1536
source inputs match; actual XML/logcat/artifacts preserved in
`.scratch/p053-owned-debugger-api30-9/checkpoint.json`. No alternate operator,
trust widening or unchanged seed retry. Preserve this visible fail-closed outcome
and continue other authorized gates while this external condition is unresolved.
Ordinary cleanup assembly/exclusion will reuse valid matching1212JVM/lint evidence
from trial9; only test-thread waiting changed since earlier actual run.


Adjacent Wormhole harness investigation (no public retry): live-transfer-peer.py
publishes code and terminal JSON to the same per-nonce app cache file without
consumer acknowledgement. LiveDeliveryDeviceTest.response deletes that file only
after consuming its requested field. A fast terminal row can therefore overwrite
an unconsumed code. Existing failed runs did not retain the lost code/early error,
so this is a concrete competing diagnosis, not yet attribution of both failures.

Plan: reproduce with the actual coordinator, a fake local ADB/cache and a peer
emitting code+terminal back-to-back. Require the first code event remain owned
until consumer deletion, then exact terminal publication; separately test terminal
before allocation and cancellation while waiting. If reproduced, add only a finite
acknowledgement wait for that original code file before reading/publishing the
next row. Use explicit successful present/absent receipts; an ADB error/timeout
is not consumption. No queue, extra worker, new transport, public endpoint retry,
production source or product timeout change. Preserve code privacy, exact nonce
paths and original subprocess retirement. Focused host controls before device
checks; preserve the original failing reproduction and unproven public cause.

The actual coordinator overwrite reproducer FAILS before the fix (1/2 methods),
preserved with original source hash in
`.scratch/p053-live-code-handoff-repro-1.json` and `.log`. The finite exact-code-file
handoff fixes that reproduced protocol defect. Five host controls now pass:
code-before-terminal ordering, preallocation terminal without code fabrication,
failed and unknown ADB observations, and cancellation retiring the exact original
fake peer. Controls and new source hashes are recorded in
`.scratch/p053-live-code-handoff-controls-3.log` and
`.scratch/p053-live-code-handoff-checkpoint.json`. A late
observation also refuses after the fixed handoff deadline. No new worker/queue,
public request, product code or product timeout was added; this does not attribute
the original two missing-code failures or establish their Android resolution.

Ordinary6 assembly/test-assembly and actual diagnostic exclusion pass, source1536
inputs unchanged at that checkpoint; valid1212JVM/lint evidence is reused for941
unchanged production/JVM/resource/build inputs. Subsequent changes are host test
coordinator/tests and documentation only. Next meaningful adjacent check is the
existing exact five-method Direct-only live-delivery profile with this changed
coordinator, preserving original public endpoints, no retry and actual bytes/ACK/
closure/retirement assertions. Do not repeat I2P bootstrap unchanged after its429.
Keep native Tor, composed I2P debugger Stop, DNS production decision/evidence,
compatibility and full-scope independent review/integration gates open.

### Direct adjacent preservation accepted for the scoped API30 cell (2026-10-19)

`.scratch/p053-live-direct-api30-2/runtime-1/checkpoint.json` proves exact5/5
Direct-only Android methods with0failures/errors/skips,1212JVM/104reports, successful
ordinary build/lint and actual diagnostic exclusion. All1537source hashes and both
actual APK hashes match frozen prelaunch copies.18peer receipts have matching
socket/closure counts. Maximum16MiB opaque/post/raw, exact digests/ACKs, native
review/Keep/Delete, selected-post entry, consent/rotation, cancellation/decline/
expiry/malformed/wrong-code/export and real absolute/no-progress receiver deadlines
(including the deliberate main-Looper hold) pass. Actual SDK30/device ABIx86_64,
getconf4096 and Google WebView83.0.4103.106 are recorded. Original emulator and
host coordinator namespace/boot/PID/startticks are independently absent and the
original scope is empty. Resource cap held, no max/OOM events. The earlier3pass/
2fail run and initial local launch-helper parse failure remain preserved separately.
This is no native Tor, I2P debugger Stop, all-provider/ABI or full P053 acceptance.

### DNS owner observation: analysis and bounded plan

The current TUN diagnostic records accepted/refused synthetic names but not their
numeric socket tuples. Rootless system resolver tracing has not established all
original owners or query retirement. Android's public API29+
ConnectivityManager.getConnectionOwnerUid can observe TCP/UDP ownership for an
active VPN, returning unavailable when no observable connection exists; it does
not identify an original query incarnation or caller PID. Add only this read-only
observation in the already-approved excluded emulator diagnostic, with no resolver,
forwarder, production VPN/contract or new worker/queue.

Preserve the original packet parser/refusal policy, one reader,512packet/256receipt
bounds,120s independent lifetime and reader-owned FD closure. Extend already-valid
packet replies/selected receipts with copied numeric source/destination addresses,
ports and receipt ordinal; do not retain the reusable input buffer or whole packet.
Defensive getters and IPv4/IPv6 buffer-reuse tests protect observation identity.
Do Binder UID queries only on the existing instrumentation thread outside reader/
receipt locks. Keep known connected UDP4/UDP6 control sockets open across their
lookup and require actual target-app UID as positive controls. Probe captured page
hint tuples while the same guard/document remain active; unavailable/negative UID,
permission failure or stale guard stays explicit unknown, never closed/contained.
Record current tuple lookup only, not original DNS retirement or per-process proof.

An earlier isolated-host source check remains unselected. Android documents
VpnService.onRevoke after interface deactivation, so active-guard hint refusal is
not an atomic loss-window guarantee. Guard loss/revoke/query cleanup, actual UID
paths, Direct/Wormhole DNS compatibility and production architecture/B-13 decisions
remain separate gates. No phone/root/provider/global-DNS change is authorized here.

Use the existing API36/provider133 positive-hint cell first, preserving API30's
missing-hint failure. Add meaningful codec metadata tests, diagnostic assembly and
focused existing method through the runner with outside observer; inspect all
results and exact original retirement, then ordinary clean/exclusion. Replace the
diagnostic TCP echo readNBytes call with DataInputStream.readFully over the same
bounded expected buffer/socket timeout, preserving exact-read semantics on API30.

### DNS numeric-tuple observation implementation; device boot refused (2026-10-19)

The excluded diagnostic now copies accepted IPv4/IPv6 UDP addresses/ports and a
bounded receipt ordinal. Mutation tests verify no alias to input, reply or getter
buffers. The TUN reader keeps its original policy/FD/thread/packet/receipt/lifetime
bounds and makes no Binder calls. Existing instrumentation performs public
ConnectivityManager.getConnectionOwnerUid lookups, first against its original
connected UDP4/UDP6 sockets held open across lookup, then available page-hint
receipts. Numeric addresses use getByAddress; no lookup creates ordinary DNS.
Unavailable tuple ownership remains unknown, with explicit false original-query
incarnation/retirement flags. This API cannot prove those properties or caller PID.
The existing bounded TCP echo uses API30-compatible DataInputStream.readFully.

Ten codec JVM methods, diagnostic debug/test assembly and lint passed. Eleven
host evidence-admission methods pass, including rejecting borrowed tuples, wrong
control UID, promoted unknowns, missing controls/version and retirement claims.
The analyzer admits the approved SDK30/36 cells; historical SDK26 is not new
minimum-cell acceptance. Existing external positive controls remain mandatory.

The first actual API36 attempt did not boot before the unchanged runner deadline,
so no Android method, provider identity, UDP UID or hint observation is established.
`.scratch/p053-dns-owner-api36-1/checkpoint.json` preserves all1538 input hashes,
matching pre-install/frozen APK hashes, original namespace/boot/PID/startticks and
verified original emulator retirement/empty scope. Memory peak4840689664 bytes,
no high/max/OOM event; this is not evidence of RAM exhaustion. Auto selected the
same software Vulkan/GLES modes also recorded by the prior successful API36 seed
trace, so those log lines alone do not explain failure. No forced renderer, root,
provider/phone/global-DNS change or unchanged retry was attempted. An evidence-only
copy helper refused the trace FIFO after normal cleanup; original regular files
were subsequently preserved and exact retirement verified independently. The
original FIFO/run remain retained. Build success is not device acceptance.

Production DNS architecture/contract, adverse loss/revoke/query retirement, exact
ownership and Direct/Wormhole DNS composition remain open, as do I2P debugger
Stop, remaining compatibility/adjacent checks, fresh Astra/high and local squash.

Ordinary cleanup afterward passed in
`.scratch/p053-dns-owner-ordinary-1/checkpoint.json`: clean debug/test assembly,
actual DEX/manifest exclusion of DNS/seed/client/native-capture overlays and trial
assets,1198 unchanged ordinary source/build/vendor inputs matched to the prior
1212-JVM/104-report plus lint evidence. The original build scope is inactive/empty.
No device DNS result was inferred. After verifying the user's actual coordination
reply in the zCat chat, the exclusive emulator/heavy-job slot was handed over for
its short owned API26 regression. Wait for its release; never stop/reuse its AVDs.

### Changed renderer for the DNS diagnostic, after shared-slot release

zCat released its short owned regression slot with original cleanup confirmed.
The existing repository Intel process-local profile is selected for one fresh DNS
attempt: unset offload, DRI and Vulkan ICD overrides, use PURL_TEST_GPU=host and
ANDROID_EMULATOR_FEATURES=-Vulkan. The exact bounded glxinfo probe reports Intel
Iris Xe/Mesa25.2.8, Accelerated yes, without stderr; receipt is
`.scratch/p053-dns-owner-intel-probe-1/probe.json`. An earlier probe using zCat's
DRI_PRIME=0 suggestion reported that value invalid; it is omitted. zCat's separate
Vulkan-enabled success is a lead, not our selected profile or proof of cause.

Preserve the auto-renderer boot failure. This changes the renderer, not deadlines,
resource/admission/health gates, AVD/provider/source, DNS policy or positive controls.
Inspect actual emulator GLES/Vulkan selection and original retirement; no negative
result becomes a pass and no unchanged retry. No root/system-driver/power/global
setting/phone change. Evidence copying now explicitly omits nonregular FIFO/socket
entries while retaining all regular files and the complete original run directory.

### Intel boot admitted; DNS observer correctly rejected outer harness scope

`.scratch/p053-dns-owner-api36-2/checkpoint.json` preserves the changed-renderer
attempt. Actual Intel Iris Xe/GLES and Vulkan-disabled logs, boot/health and live
SDK36/x86_64/getconf4096/WebView133.0.6943.137 are positive. The Android method
began and emitted identity/before-networks; it did not reach VPN/UID controls.
The observer then recorded Live sender ownership: ValueError and ADB went offline.
Its EOF is false, and exact XML has an empty failure; no DNS result is accepted.

The added outer harness used p053-dns-owner-api36-2.scope. The unchanged observer's
owned_identity requires its own exact unprivileged cgroup AND a /purl-test- scope
prefix. This outer scope is guaranteed to fail that prefix check. Small actual
host process controls reproduce rejection with the custom prefix and acceptance
with purl-test-p053-dns-owner-scope-positive-1.scope. Receipts are
`.scratch/p053-dns-owner-scope-negative-1.json` and
`.scratch/p053-dns-owner-scope-positive-1.json`. Fix the orchestration name and add
its pre-build assertion; do not weaken or bypass sender ownership. Source changes
or invented sender receipts cannot repair the rejected original observation.
The observer exits on an ownership fault; its pipe consumer is then unavailable
and tracing uses kill-on-exit. This is a concrete harness fault, not evidence that
I2P/UDP ownership failed or proof of a graphics crash. No unchanged rerun is queued.

All1538 source/APK pre-install/frozen hashes match,10codec JVM methods and build/
lint pass. Original emulator and TCP peer namespace/boot/PID/startticks retired;
original scope independently inactive/empty. The original per-query sender identity
was not captured and is not claimed. Memory high events occurred, no max/OOM.
A corrected ignored harness is prepared for a later coordinated slot, with the
same documented Intel profile, caps, deadlines and positive controls. Per the
agreed queue, ordinary restoration finishes before releasing to zCat's Media3
host/API26/API36 verification. No extra pURL runtime precedes that slot.

Ordinary restoration after the rejected Intel attempt passed in
`.scratch/p053-dns-owner-ordinary-2/checkpoint.json`: clean ordinary debug/test
assembly and actual APK DEX/manifest diagnostic exclusion;1198 unchanged ordinary
inputs match the earlier1212-JVM/104-report plus lint evidence. Its original scope
and both tiny host-control scopes are independently inactive/empty. zCat was sent
the release for its queued Media3 build/API26/API36 verification. No pURL heavy job
is live; a corrected DNS trial must await that chat's explicit release.

### Current source/evidence reuse audit while the shared slot is occupied

The component-byte audit and frozen-source comparisons are retained in
`.scratch/p053-current-component-source-audit-1.md`/`.json` and
`.scratch/p053-source-audit-details-1/`. Library/label/archive-owner components
match their recorded cells; broader common viewer dependencies changed, so these
remain scoped component evidence. Published timing components match both cells.
The only common-owner delta from timing/ordinary-debugger/local-I2P checkpoints
is the I2P-claim-only pendingBindings fix. Direct/Tor never acquire this claim;
do not queue an unchanged ordinary13 rerun solely for that delta. Current
production debugger/owner/timing sources also match owned run8's actual successful
body/control/disposal prefix. Its test-thread failure still leaves explicit Stop
unverified. Current exact5 Direct/Wormhole proof remains scoped. No completion,
new architecture, SPEC change or independent-review verdict is inferred.

### Guard/interface-loss discriminator: analysis and ordered implementation plan

Approved DNS trial step6 already includes interface loss/revoke/teardown. Active
TUN refusals and the public post-deactivation onRevoke callback do not establish
an atomic fail-closed loss boundary. Prepare the smallest additional excluded
case while zCat owns the heavy slot; do not execute it or a new architecture yet.
The corrected current UID component remains the next pURL runtime discriminator.

Use the same diagnostic service, one original bounded TUN reader, synthetic DNS
routes, original close/join and existing Direct viewer/native lease/intercepted
owned document. A new explicit guard-loss case selector must not change the
current component's exact method/default or silently downgrade its evidence.
No forwarder/resolver, provider/engine swap, service, public endpoint or production
VPN/contract is added. No I2P bootstrap is needed to discriminate this boundary.

Require unguarded before/after hint and resolver positives, all three synthetic
suffix categories, numeric TCP echoes and the same bounded outside host observer.
Inside the guard require actual UDP4/UDP6 controls and page A/AAAA TUN arrivals.
After creating the guarded viewer, preserve that exact Activity/WebView/document/
native lease through loss. Schedule a finite eight-round hint emitter in that
renderer (three synthetic names/round, maximum24 names/48 A/AAAA questions). Hold
only app main processing for at most4500ms, always releasing/removing the original
callback in finally. On instrumentation, stop only the original reader, require
actual FD closure/join and observed VPN removal; delay no reader or system thread.
Record original FD/session, actual hold/closure/emission times, same document/
lease and unchanged HTTP-adapter count. Verify emitted rounds after main release.
The delay is a controlled callback-loss window, not a product grace period.

Risks: renderer timer throttling, late guard removal, clock discontinuity, missing
outside control, observer failure, unexpected HTTP fetch, stale/replaced renderer,
failed original cleanup or unexpected ANR invalidate the experiment. Finite JS
count alone does not prove outside observation; require actual synthetic-name
sends and independent ownership/EOF. A qualified escaped query disproves atomic
containment for that scope. No observed escape is inconclusive, never protection.
Do not infer PrivateDNS/TCP/encrypted DNS/all-provider or original query retirement.

Ordered work: add excluded exact Android case and shared diagnostic-only helpers;
add a separate strict evidence analyzer/host fixtures for loss, stale boundaries,
wrong owner, missing positives/closure and empty capture; add an opt-in selector
and exact XML gate to the existing runner without changing limits/defaults; test
host admission/refusal behavior first. Compile with the diagnostic overlay after
the coordinated slot is released, then run only after the existing corrected UID
case supplies its required positive controls. Keep source/artifacts frozen during
runs and clean/rebuild/inspect ordinary exclusion afterward. The outcome informs
the production architecture decision; it does not enable a product VPN.

Guard-loss implementation is prepared in excluded DnsVpnGuardLossDeviceTest,
with only package-visible shared diagnostic helpers. The existing --dns-vpn mode
now has an explicit guard-loss case; default component remains exact and separate.
Host evidence checks reject borrowed UID/FD/tuple, stale/replaced renderer,
missing positives/closure, clock discontinuity, bad observer/peer and missing
nonce/cardinality. Empty or late/uncertain capture stays inconclusive. Seven
analyzer methods and four actual runner-option/XML-gate methods pass; the existing
component's11 evidence methods remain green, and shell syntax passes. No real
emulator/build is started by those option/XML controls. Android compilation and
runtime are pending the shared slot; no production or mechanism acceptance is
claimed. The main callback waits4500ms, with measured admissible hold<=5000ms;
ordinary health gates and independent guard/reader lifetime stay unchanged.

Generated Python __pycache__ output from the added host diagnostic tools is now
ignored through pURL's existing .gitignore; local cache files/evidence are retained.
Actual git check-ignore confirms both script/test locations. This is artifact
hygiene, not a source or privacy capability claim.

Guard-loss causal caveat: blocking app-main may also delay browser/native hint
dispatch. JS rounds alone cannot prove DNS ran in that window. The current generic
Chromium handler source is only a lead, not installed133 thread attribution.
`.scratch/p053-dns-loss-dispatch-caveat-1.json` records this uncertainty. The
prepared analyzer already requires an actual qualified outside question and
keeps empty/late capture inconclusive. No new routing/drop/forwarding policy or
production architecture was introduced to compensate for that uncertainty.

### Corrected UID trial: actual controls/hints, final TCP peer lifetime defect

`.scratch/p053-dns-owner-api36-3/checkpoint.json` reconciles exact current source/
APKs and original emulator/peer/host-forwarding-thread retirement. The corrected
scope passed outside ownership: observer EOF healthy, no faults,22 selected sends.
Actual SDK36/x86_64/getconf4096/provider133 recorded. Known connected UDP4/UDP6
controls both returned target UID10216. All9 guarded script-off/on/dynamic hint
names supplied actual A/AAAA TUN receipts;82 questions,106 packets,82 refusals,
24 ignored. All72 page-hint tuple lookups were explicitly unavailable (not found/
not observable); they establish no original query UID/PID or retirement. Original
TUN closure/reader join and after-Stop resolver positive passed. No guarded name
appeared in the selected outside sendto observer. Full completion is NOT accepted.

The exact method then failed its post-Stop numeric TCP connect: original host
peer expired naturally (2echoes, listener closed, stopped=false). Its180second wall
started before Gradle's connected setup; startup plus the46second actual method
outlasted that fixture window. This is a concrete orchestration clock-origin bug,
not DNS/TCP route evidence or permission to omit the required final echo. Preserve
the failed method, raw not-admitted analysis and all original receipts.

Before another emulator, reassess the full DNS harness timeline: build/boot first,
then listener and bounded connected invocation; actual method starts later. Keep
all application/TUN/deadline/health/ownership/attempt/socket/cancellation bounds.
Make the host-only listener's existing180second control wall begin at its first
successfully authenticated nonce exchange; retain an independent20minute absolute
wall matching the existing connected invocation, taking the earlier deadline (no
additive20minutes+180seconds and no auth reset). Keep loopback-only, backlog1,
maximum4 attempts and2second per-socket timeout; refuse a late/invalid exchange.
No product or architecture/endpoint change. Add real local-socket/fake-monotonic
host regressions demonstrating a startup longer than180seconds, non-resetting
active expiry, absolute wall, invalid nonce and explicit Stop/closure. Prove the
old source fails the delayed-start case, then fix and test before a fresh device
run. No unchanged retry or fabricated component_complete marker.

Host clock correction is verified by6 actual-localhost tests with controlled
monotonic time in `.scratch/p053-dns-peer-clock-controls-1/checkpoint.json`. The
preserved old source matches run3's frozen input and fails delayed-start
regression; an initial sandbox attempt had no listener and is explicitly excluded
as a clock repro. Late expiry accepts kernel EOF/refusal/reset as closure but
still requires exact deadline reason/no echoed late work. Source tests preserve
the original4-attempt limit and invalid-nonce refusal. Both analyzers now reject
an explicitly expired peer even if a later cleanup signal arrives. Their18
methods plus4 profile/XML methods pass (28 host methods including peer6).

The next fresh runtime is the new guard-loss case, not an unchanged replay of
all completed UID/static/dynamic checkpoints. Run3 already supplied the actual
known UDP4/UDP6 UID and9-name A/AAAA positives; this new case rechecks its own
known controls and required before/guarded/after TCP echoes using the fixed
listener. Its packet window is still unproven and can be inconclusive. Run3's
full method remains failed, with no synthetic completion marker or claim that
its missing final echo passed. Preserve that distinction in final acceptance.

### First interface-loss attempt: baseline setup mismatch, no loss result

`.scratch/p053-dns-guard-loss-api36-1/checkpoint.json` preserves17.806s exact
method failure at the first UDP receive. Guard publication was observed;13packets
were ignored and none refused. Original reader/FD closed, observer EOF healthy,
all original emulator/peer/sender identities retired and scope empty. Fixed peer
cleanup worked (oneecho then stopped/reason stopped). No interface loss or held
renderer was exercised. The ignored packets were not retained/classified; do not
invent a checksum, routing or platform failure explanation.

Compared current source to the successful run3 setup: the new case omitted the
baseline guarded-network snapshot and1000ms pre-control settling interval.
Extract that exact bounded setup into one diagnostic helper and call it from both
cases. This restores parity, not a readiness/protection guarantee. Keep original
kernel UDP controls, parser/checksums,3000ms receive timeout,120second TUN wall and
all caps unchanged. Actual UDP success remains mandatory. If this corrected case
still cannot supply the control, stop and trace that boundary instead of repeating
it or weakening packet admission. No production/contract change.


### Guard-loss run after memory release: partial observation and test cleanup correction

Closing the browser restored the unchanged8192MiB admission floor. Earlier
build-only memory/toolchain and early selector refusals started no emulator;
retain those separately. Actual corrected run
`.scratch/p053-dns-guard-loss-api36-5/checkpoint.json` compiled/booted and
exercised the same original renderer through actual guard closure. Both kernel
UDP4/6 controls returned target UID10216; guarded A/AAAA hints and before/guarded/
after TCP controls passed. Original FD217 reader closed/joined,48packets/34refused/
14ignored, no failure/revoke/deadline. Same renderer/document/native lease emitted
all8 finite rounds during the original4500ms main delay. Original scope, emulator,
TCP peer and captured Netsim process/thread identities are independently retired.

The42.693second method then failed its final native-IDLE check because that check
used the original trial ActivityScenario after Android had destroyed its Activity.
Application/service ownership remains separate from that obsolete screen. Correct
only this observation: post a short FutureTask directly to the existing main
Looper, use a finite wait and cancel/remove it in finally. Do not retain/relaunch
an Activity, change owner retirement, invent a completion event or weaken the
strict analyzer. Compile the corrected excluded test, then clean/rebuild ordinary
APKs and inspect actual DEX/manifests for diagnostic exclusion.

The healthy independent observer retained64 selected UDP53 sends,48 for loss
names. Before/after positives establish a host-minus-guest envelope of
[495.364,899.763]ms. No loss question qualifies within the held-main window;
the earliest inferred send begins after that delay ends. This matches the earlier
dispatch caveat but does not establish installed-provider thread ownership or a
safe loss barrier. The strict analysis remains not_admitted because final native
cleanup/completion is missing. Preserve the failed method and partial receipts;
no synthetic marker, no production containment claim and no unchanged runtime
retry merely to obtain its final check. A further discriminator must distinguish
actual DNS dispatch from delayed renderer-to-browser handling. Production DNS,
I2P debugger Stop, remaining adjacent/compatibility gates and final Astra/local
integration remain open.


Ordinary restoration after this loss observation passed in
`.scratch/p053-dns-loss-ordinary-1/checkpoint.json`: clean debug/test assembly,
actual APK DEX/manifest diagnostic exclusion,1198 source/build/vendor inputs
identical to the1212-JVM/104-report plus lint baseline. The diagnostic-only final
checker correction separately compiles; no runtime pass is inferred. Original
build identity/scope are independently retired and ADB is empty. The shared heavy
slot was released to zCat through the previously authorized scheduling channel.
No production VPN/SPEC change, phone action, final review or integration occurred.


### Pending-query loss discriminator: causal reassessment and bounded plan

The previous main-thread-delay test did not prove late Activity destruction caused
DNS leakage. Its Activity error was a later test observation defect. Actual loss
questions were observed only after main resumed; delaying the same browser/UI
work may have prevented dispatch during the purported vulnerable window. The
next discriminator must start from actual TUN arrival rather than JS execution.

Primary-source capsules `.scratch/p053-dns-dispatch-source-{1,2,3,4}/` now include
the exact Chromium133.0.6943.137 speculative ResolveHost implementation and provider
Looper initialization. The request is self-owned and checks the frame at Start;
this file supplies no later frame-retirement cancellation handle. Other layers
may still cancel; no installed-binary/cancellation conclusion follows. Pinned
Android11 res_send/resolv_private sources show connected UDP query sockets and
UID tagging/fchown. This motivates a live tuple lookup before replying, without
claiming API36 binary identity, caller PID or complete query retirement.

Keep the earlier loss test/evidence intact. Add one separate pending-loss SDK36
case within the already approved step6 interface-loss trial. Use the existing
single TUN reader, allowed package, routes,512packet/256receipt/120second walls,
existing synthetic fixed document and numeric TCP/outside controls. Before the
interface is created, select exactly one fresh32hex-nonce example.com synthetic
hostname. A diagnostic-only immutable policy withholds at most8 matching A/AAAA
refusals by dropping those packets locally; no forwarding, raw-packet retention,
queue, worker, remote resolver or product policy is added. Other questions keep
the normal refusing path. Record actual withheld versus written receipts.

Require the actual page query to arrive in the original TUN before removing it.
Perform public tuple UID observations while that original query is outstanding;
unknown stays unknown and cannot become query incarnation/retirement authority.
Then close/join the original TUN, observe actual VPN removal and destroy the same
original WebView normally, without blocking app-main. Capture its actual destroy
callback and require native lease invalidation/coordinator IDLE. Observe a fixed
finite post-loss interval plus before/after positive DNS and all3 TCP controls.
Only a qualified outside send for that original pending name proves an escape;
record separately whether it occurred after actual renderer/native retirement.
Silence is inconclusive. No fabricated cleanup/completion, all-provider protection,
production VPN/B-13 or phone change is authorized by this diagnostic.

Implement in this order: bounded pure policy + adverse JVM controls; excluded
service/UI and separate Android method; exact opt-in runner/analyzer with hostile
host admission tests; compile and verify before requesting the coordinated runtime
slot. Preserve old case selectors/defaults and ordinary exclusions. After runtime,
freeze inputs/APKs/cell/original process+thread retirement and restore ordinary
artifacts. Risks are dispatch-vs-query confusion, interpreting a tuple UID as a
PID/query lifetime, or accepting missing controls as protection; the analyzer must
reject those claims. This is controlled diagnostic packet loss under approved
step6, not a new production architecture or a changed privacy contract.


## Final independent review round 1 — corrections selected

Fresh-context agent `/root/p053_final_acceptance`, actual `gpt-6-astra` at high
reasoning effort, returned **REWORK** for the complete five-area snapshot at base
`b28a1c33e07b4569752765784c8054c2487751c1`. The immutable local input packet
contains all 1,554 source inputs and modes, tracked patch `93f2942a1242…`, new-file
patch `86812e4f56ce…`, source manifest `cf463af442c7f…`; full local identities and
actual verdict are retained in the ignored final-review-1 packet. The reviewer
verified source equality, indexed runtime outcomes, 1,235 JVM results, lint and
ordinary APK/diagnostic exclusion, and independently passed 23 health controls.
No additional blocker was found in the inspected ownership, archives, labels or
DNS warning. This is REWORK, not acceptance.

Two corrections are required:

1. P2: `i2p_visit_details_text` still describes archive children and online capture
   as unavailable. It is rendered by the shared Details control and contradicts
   the implemented/tested capabilities. Correct all four locales, retaining route,
   DNS, lifetime, rate, byte and connection qualifications.
2. Required validation: timing-component reuse/H2 tests and separate real-I2P
   redirect navigation do not prove timing through the production manual redirect
   adapter and retained-response handoff. No current failure of that implementation
   has been established. Add a discriminating real-exchange regression before
   changing production timing logic.

### Causal analysis, alternatives and ordered verification

Each original Call carries a single timing observer. The production redirect
adapter repeatedly proceeds with that Call, closes prior responses, and may reuse
or replace its connection. Acquisition/release events must therefore select only
the current broker connection and its incarnation. The viewer pauses on the final
response, then retains its original handle/response for a one-use destination load.
A replacement must not leave the earlier hop countdown bound; cancellation during
the transition must not send the next hop or revive the old observation. Existing
separate green tests do not establish this composition.

Retain the published client and current ownership. Adding a timer workaround before
a failing observation would obscure this uncertainty. First add bounded controlled
SOCKS/HTTP exchanges through the actual redirect adapter for same-connection reuse,
replacement and transition cancellation; verify original Call/tag, connection
incarnation, body/response and peer/socket retirement. Then check actual Android
viewer response inspection and final-address retained delivery with exact wire
counters and no refetch. Controlled fixture evidence must remain distinct from
private-worker/native-I2P evidence. Extend the reachable Details check across all
four locales; assemble normal APKs, run meaningful JVM cases and lint, then focused
API30/36 Android checks. Preserve all previous source-matched results and state
which new inputs changed. If the regression exposes a production defect, record
its observed cause before making a focused fix. Finally run the brief correction
check and fresh Astra/high re-review with this verdict and the explicit delta.
No product-spec amendment, dependency fork or additional permission is selected.


### Round-1 correction fixture refinement

The local regression initially used generic SOCKS broker `observeConnections`,
which intentionally returns no table outside I2P mode. That fixture failed before
its first HTTP exchange; it was not a production timing failure. The corrected
fixture supplies known finite timing-table rows associated with the actual acquired
Call sockets. Distinct incarnation/allowance values distinguish a stale earlier
hop from the final connection. This tests the production observer's rebinding
and currentness; it does not replace real worker-clock evidence. All exchanges,
Call events, redirect traversal and Android retained delivery remain real.

An initial build omitted the existing Go SDK setting and stopped before test
compilation; another fixture compile used the wrong debugger method name. Both
original logs remain. The next run corrected two fixture assumptions: published
OkHttp retains one acquisition across same-connection redirect hops, and may retain
the earlier connection until the next connection-selection step despite closing
the earlier body. There is no debugger response pause in that transition. The
checks now require exact actual acquisition counts, final-hop incarnation, unchanged
original Call/tag/admission, final-response inspection and no next-hop send after
cancellation/revocation. Four focused regressions then passed. A fifth success-
admission regression and three Android methods (including four-locale Details)
are selected for the complete correction build and runtime checks. These changes
add test sources and four resource sentences; production Java is unchanged.

The first ordinary correction build was deliberately stopped before emulator
startup when source inspection found the generic fixture HTTP origin conflicts
with production cleartext policy (only onion/I2P are allowed). It produced no
Android result. The fixture now uses a newly generated owned CA/leaf and normal
hostname validation through a fixture-only trusted client. No shipping trust or
network-security policy changes. The exact test scope retired and ADB was empty.


### Round-1 corrections verified; fresh re-review required

Both review findings are corrected and verified. The four Details resources now
describe explicit online I2P archive saving and confirmed I2P links in a separate
online viewer, while the saved snapshot remains offline. Existing route, DNS,
WebRTC, lifetime, resource and byte-accounting qualifications are retained.

Five new JVM cases exercise the production manual redirect adapter with actual
published-client TLS/SOCKS exchanges: same-connection reuse, connection replacement,
Call/tag preservation and final timing, transition cancellation, original eligible
debugger admission across both successful paths, and debug-off/on epoch revocation
without final-hop send. Known finite table rows are tied to the actual acquired
socket ports/incarnations; they test rebinding without simulating worker readiness.
The final snapshot is compared with the final actual network-interceptor checkpoint,
not the earlier hop. Original broker/peer/Call resources retire after each case.

`RedirectTimingHandoffDeviceTest` passes all three exact methods on actual API30
and API36 x86_64/64-bit/4KiB emulators. Two exercise the production ordinary viewer,
manual redirect loop, original debugger request identity, actual TLS response
inspection (200), final socket timing and one-use retained response delivery at
the destination URL. Independent wire counters require exactly `/start` and
`/final`, one original Call, and exactly one/two TLS connections for reuse/replacement.
The body is held until the explicit debugger action. The third opens actual I2P
Details in en/cs/es/ru and checks new archive/confirmation wording, layout and
resource qualifications. It starts no router. These controlled Direct-viewer
checks do not claim actual I2P redirect/worker-clock composition; existing original
I2P redirect and actual worker-timing evidence retain their separate scope.

Ignored original capsules: review-correction-api30-3 and review-correction-api36-1.
Both pin the same 1,559 inputs and byte-identical ordinary main/test APKs, exact XML
and cell observations, clean source boundaries and original actor/scope retirement
with empty ADB. Full JVM: **1,240 passed, zero failures/errors/skips**; debug main/test
assembly, lint and ordinary diagnostic exclusion passed. The API36 build reused
unchanged Gradle inputs instead of another clean rebuild. Its three Android methods
completed in4.912s; prior API30 and all earlier runtime capsules retain original
individual durations. A test-helper arity compile refusal before emulator startup
is preserved as review-correction-api30-2; it produced no Android result.

The only production changes since independent round1 are the four resource
sentences; production Java, dependencies, spec and original ownership/transport
behavior are unchanged. Five new test/helper files add the missing regression.
The next gate is fresh-context Astra/high review of the full five-area delta and
these corrections, followed by the authorized focused local squash. No approval
or integration is inferred from these test results.


## Final independent acceptance — round 2

Fresh-context `/root/p053_final_acceptance_round2`, actual `gpt-6-astra` at high
reasoning effort, returned **APPROVE** for the complete five-area P-053 change.
Reviewed base: `b28a1c33e07b4569752765784c8054c2487751c1`; immutable packet manifest
SHA256: `a65f3456bd2c93418b91e69cc0a3695dd6bdd72bc504fd97a6e43792e48dff81`.
All 1,559 source hashes and packet hashes matched, including the final reviewer
source recheck. Full review1 and exact12-file correction identities/verdicts are
retained in the ignored review packets.

Both round1 findings are resolved: accurate archive capability Details in all four
locales and production redirect timing/handoff coverage. The reviewer found no
remaining blocking defect or missing required check in the selected scope. It
independently checked all32 indexed checkpoint/XML hashes, the1,240 JVM outcomes
with zero failures/errors/skips, ordinary build, lint (zero errors;319 warnings),
APKs, actual DEX/manifest exclusion, six correction Android passes and original
retirement; it independently reran23 emulator-health controls successfully.
No project/Git mutation or live build/emulator/server was performed by the reviewer.

Approval covers all five selected areas under the explicitly approved API30
minimum, published shared client/running transport clocks and DNS-warning fallback.
Actual established cells remain API30/API36 x86_64/64-bit/4KiB with their recorded
WebView/provider capability branches. Broader ABI/provider/page-size coverage,
native-I2P HTTP/2 composition, complete DNS containment and distribution admission
are outside established claims. The optional historical-prose clarification is
applied at the current evidence map; chronological failed/open entries are retained.

The next operation is the user-authorized one focused local squash into main,
with unrelated work preserved and no push. Until that operation is verified,
status remains in-review.


## Verified local completion — 2026-10-20

P-053 is complete in its full selected and explicitly amended scope. After actual
round2 Astra/high APPROVE, the reviewed worktree was checkpointed and squash-
integrated into current local main. Before the initial local commit, the staged
whole-repository tree was verified equal to that checkpoint tree; its sole parent
was the original main base. This completion record and generated board status are
documentation-only amendments to the same focused local commit. No push or release.

All43 pre-existing local files were checked before integration. Only the exact
five overlapping paths were placed in a retained recoverable stash plus the
existing byte/mode backup. The three identical DNS fixture edits are integrated;
the original short untracked P-053 ticket remains in recovery storage. Unrelated
planning-board preamble/suffix edits are restored on the completed generated board;
all other unrelated edits/untracked files and other branches/worktrees are preserved.
No application data, identities, names, keystores, devices or AVDs are removed.

Completion claims the established API30/API36 x86_64/64-bit/4KiB/provider cells,
not broader device admission. Production uses published shared OkHttp with running
clocks and explicit debugger decisions. WebView DNS-hint containment remains
unestablished; truthful localized warnings and passive external-VPN coexistence
are the selected outcome, with no pURL VPN or hidden active probe. Historical DNS
research, transport failures and refusal evidence remain available with original scope.
