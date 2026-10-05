---
id: P-026
title: Correlate and consume captured viewer request bodies
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls", "../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-6-conservative-redirect-cookies-and-feedback", "../../SPEC.md#b-8-bounded-redirect-delivery"]
design_refs: ["../../design/browsing.md"]
---

# P-026: Correlate and consume captured viewer request bodies

## Problem and evidence

Pinned inspector 1.1.4 stores XHR open/header state globally; interleaved requests
can use another request's address/body and the next send can throw. Its default
matcher picks the last exact/substring URL without consuming or checking method,
so stale or concurrent bodies can be sent. Request-object fetch records a stream
object rather than its text and ignores init overrides. Its form serializer also
includes unsuccessful controls and mis-encodes names. These ordinary body defects
are part of topic 05 and are repaired here.

## Approach

Keep the single inspector registration and its public matcher extension point.
Use native-backed per-XHR state and effective Request construction for fetch.
Resolve relative addresses against the document, capture supported text, and use
one-use per-request IDs carried in a CORS-safelisted language-list member. Remove
the owned member before transport; preserve caller language values and avoid
introducing a preflight. Exact URL/method/ID matching replaces URL substring or
last-record guessing. Expired, canceled, missing and ambiguous captures fail before
creating a network call. Bound pending records and clear them at workload retirement
and JavaScript disablement.

Forms use native successful-control collection and proper URL/text encoding,
including submitter controls, named empty values, duplicate order and encoded names.
They consume only a unique exact URL/method capture; canceled submissions retire
their record. The adapter never supplies a guessed empty body for an uncaptured
non-GET/HEAD request. Show a localized body-capture failure. JavaScript-off GET
browsing remains available; unsupported captures fail rather than send altered data.
This does not add arbitrary binary/file uploads, native browser traffic containment,
full cookie-context/CORS credentials semantics, or a new browser engine.

### Scripts-off forms (SPEC B-3 amendment, approved 2026-10-04)

With JavaScript off, no script can capture a body: Android's interception callback
has no request body, and our injected script runs only when scripts are enabled.
The user approved an explicit native-forwarding path with clear notice and a
confirmation button, then approved the B-3/B-6/B-8 wording on 2026-10-04.

- The viewer shows a scripts-off notice with "Enable forms", an adjacent viewer-only
  "Enable JavaScript" choice and an explanation button. Consent belongs to the viewer
  Activity session, survives recreation, navigation and resume, and is asked again
  by a new viewer. Neither consent, proxy readiness nor recovery resends a form.
- `NativeFormProxyCoordinator` leases one process-wide `ProxyController` override to
  WebView owners: Tor uses the ready controller's loopback SOCKS endpoint with no
  direct or implicit bypass rule; the direct route clears any override. Same-route
  viewers share it; a different route fails visibly as busy; unsupported, failed or
  quarantined configuration keeps forms blocked. Leases are released only after the
  owning WebView is blocked, stopped and destroyed. Unless forms are ready, scripts-off viewers
  set `blockNetworkLoads`, so only intercepted (adapter) requests can load.
- For an uncaptured scripts-off POST with consent, interception checks lifecycle,
  transport and route gates, honors STEP/DROP, shows limited request metadata and
  returns null so WebView sends the original body. In practice that means a form
  submission, including in frames. Response/redirect inspection is unavailable and
  cookies/redirects follow browser rules, which the notice and dialog disclose.
  Cookies the browser stores this way remain in the shared store and later adapter
  requests use them under B-6. Scripts-on requests keep the adapter.
- Enabling JavaScript here is viewer-local, keeps Tor's informed-choice warning,
  does not change the global preference and requires an explicit reload.

## Acceptance

- Concurrent and sequential text XHRs, including repeated URLs and differing methods,
  reach the fixture with their own exact body and headers once; GET/HEAD cannot reuse
  earlier body state.
- Plain text fetch and Request/init overrides preserve effective URL/method/body;
  relative requests resolve against the document and supported frame capture works.
- A simple cross-origin text POST introduces no OPTIONS request or wire marker;
  existing language values survive, including the alternate field path.
- Ordinary forms preserve successful controls, submitter, empty values, duplicate
  order and encoding. Canceling submission cannot lend its body to a future request.
- Unsupported/uncaptured bodies fail visibly without network dispatch or direct
  fallback; lifecycle and settings changes retire captures.
- Existing settings, body/form, redirects, cookie/referrer, response and ownership
  regressions pass. Request inspection remains available with scripts enabled.

- Scripts-off forms without consent fail visibly and send nothing. With consent they
  send exact bytes once natively on the selected route (direct, or controlled SOCKS
  with zero direct connections), with no replay after outage, recovery, lifecycle
  changes or viewer destruction. A conflicting route stays blocked.

## Verification

Synthetic SOCKS does not prove native Tor isolation, remote DNS or browser-wide
containment. Host-script checks alone are not Android verification.

2026-10-04 production-integration results (API 36 guest, resource-guarded runner):

- `NativeFormForwardingTest` 13/13 (`.scratch/P-026-native-forms-13of13/`). The
  first runs exposed harness defects that were corrected: the fixture client's
  `Proxy.NO_PROXY` hit a viewer null dereference (hardened in `WebActivity`),
  `ActivityScenario.launch` clears its task so the route-conflict case never had
  two viewers (now started from the first viewer), `configureViewer()` restores the
  production client so the pinning wrapper is reinstalled, `SwitchCompat.performClick`
  returns false, and explicit Load correctly requests the displayed `/post` address
  with a bodyless GET per B-2/B-8. The recovery case now requires every post-recovery
  receipt to match a request already offered before recovery.
- Full guarded suite on source `d8af72e5…`: 157 JVM, assembly/lint and 135/135 device
  methods passed (`.scratch/P-026-full-135of135/`).
- The preceding full run (`.scratch/P-026-full-133of135/`) found a B-5 regression:
  `AppRequestMatcher` read cookies for `context://` URLs and Chromium's
  `CookieManager` logged the full URL. Cookies are now read only for HTTP(S);
  `NetworkLoggingTest` passed afterwards.
- That run also had one `BodyCaptureTest.scriptsOffNativeFormShowsLocalized…` failure
  (proxied iteration, localized text absent from the WebView tree). The class then
  passed 18/18 twice in isolation and in the next full run. Cause unknown, not
  dismissed: a failure diagnostic now records URL/title/receipts if it recurs.
- `AddressBookPreservationTest.failedDetail…` passed in both full runs. Its earlier
  failure (no error row, Activity not finishing) means the Yes handler never ran;
  the test now invokes the button directly instead of a coordinate tap.

## Review and completion

First independent review: fresh-context `/root/p026_reviewer`,
`gpt-6-astra`, high reasoning effort: **REWORK**. Baseline
`4b3d172a12e44ee4d4adcaf82513567510e05c0a`; reviewed patch SHA256
`942a3b616aee1d014664007e2449f567f741fa31fa17c67f26aeaf98d1c3cc0b`,
source SHA256 `55bc7758f6b6416a855954bb638a17520607a6b23329b57c98b5d13455bd7a2f`.
The reviewer found four P2 defects: custom-MIME text rejection, constructor-created
FormData observations poisoning submission/cancellation records, rejection of
previously correct ASCII legacy forms, and marker capacity breaking GET/HEAD.
Current full-suite and native scripts-off submission evidence are also missing.
Corrections and their wire regressions are in progress; re-review is required.

First full candidate run: 143 JVM tests passed; 115 device methods with three
failures. Revised focused run: 14 body-capture methods, 13 passed and one failed
before JS-off native input could be performed. Assembly/lint passed, with zero lint
errors and 265 warnings. These are incomplete results, not completion evidence.
Local frozen review evidence: `.scratch/P-026-analysis-review/`; earlier failed
full source/evidence: `.scratch/P-026-first-full-failed/`.

The original SPEC B-3 preservation requirement governs this work. The only
approved change is the 2026-10-04 B-3/B-6/B-8 native-forwarding amendment above;
no other body support limit has been approved. The reviewed result was integrated
locally after the fifth review's approval.

Second independent review: fresh-context `gpt-6-astra`, high effort, run by root through
Codex CLI 0.160.0 (`codex exec`; thread `01a108fc-de47-76a1-a7df-7689b5b0d7e6`) on a
read-only-instructed snapshot copy, because Codex's bubblewrap sandbox cannot start on
this host. An earlier attempt (thread `01a108fa-…`) returned BLOCKED solely because
that sandbox failure prevented reading files. Reviewed patch SHA256 `a1b38336…`, source
`02860d2b…`. Verdict: **REWORK**, two P2 findings, both reproduced against desktop
Chromium bytes and accepted:

1. Delayed form capture read the live `event.formData` in a timer, so an edit queued
   after dispatch (for example a microtask after script `click()`) replaced the bytes
   the browser sent. Fixed: capture snapshots the entry list in listeners appended
   during pURL's capture-phase handler (form target phase and window bubble phase),
   which run after every page listener and the browser's per-listener microtask
   checkpoints. If a page stops immediate propagation first, capture fails visibly.
2. UTF-16 documents without `accept-charset` used the raw document encoding and
   rejected non-ASCII forms. Fixed: UTF-16 labels and document encodings both map to
   UTF-8, as HTML form submission requires.

Regressions: `BodyCaptureTest.formBodyIsTheEntryListFinalizedWhenFormDataDispatchEnds`
(sync, timer and microtask edits for user tap, script `click()` and `requestSubmit()`;
stopPropagation; stopImmediatePropagation failing without wire traffic) and
`utf16DocumentFormsSubmitUtf8BodiesWithoutAcceptCharset` (UTF-16LE/BE), on direct and
proxied routes. The reviewer's desktop probe, extended to 14 cases, matched native bytes.
The first full rerun exposed a harness classification gap: the SOCKS fixture treated a
client reset during the SOCKS handshake (no destination requested) as a failure; it is
now counted like pre-HTTP abandonment. Full guarded suite on source `cabfe037…`:
157 JVM, assembly, lint (0 errors, 267 warnings) and 137/137 device methods
(`.scratch/P-026-review-final2/`).

Third independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a
snapshot copy (thread `01a10918-0f99-77f1-ad3b-10d4b2115309`), patch `701b1c5b…`, source
`cabfe037…`. Verdict: **REWORK**, one P2 finding, reproduced and accepted: the
listener-based snapshot could be taken before an ancestor listener edited the entries
and stopped propagation (also a window listener added during dispatch), sending an
intermediate value. No listener position can be guaranteed last, so capture now observes
the entry list's only mutators instead: wrapped `FormData` `append`/`set`/`delete` record
the submission's list after each call, and calls made while the `formdata` event is
still dispatching define the sent clone. Edits through an unobserved route (for example
another frame's native mutator) leave the live list different from the mirror, and
capture fails visibly. `stopImmediatePropagation` cases now capture exactly instead of
failing. Regressions add ancestor stop, dynamic window listener and immediate-stop cases
for user tap, script `click()` and `requestSubmit()`, plus the foreign-mutator failure,
on direct and proxied routes; `BodyCaptureTest` passed 20/20. The extended desktop probe
(20 cases) matched native bytes or failed closed.

Intermittent device stalls ("JavaScript callback timed out", and indefinite waits in
`ActivityScenario.onActivity`) appeared in `RedirectIdentityTest` and `BodyCaptureTest`, in
isolation and in full runs, with both the previous and current wrappers and under both host
and software GPU rendering. A timeout probe showed the cause: when the test polled
`evaluateJavascript` across a navigation commit, WebView dropped the pending reply, while an
immediate second call answered in 2 ms. The renderer stayed responsive, so this is a
test-harness race and not a product defect. Form capture's bounded pending wait probably made
the race more frequent. The polling helpers in those classes and `WebResponseTest` now treat a
lost reply as "not yet" and retry until their own deadline. Value-reading helpers fail clearly
on a lost reply, and side-effecting scripts are never re-sent. An earlier memory-pressure
explanation was a correlation and is withdrawn. The indefinite form has not recurred since
the fix (two full runs passed 137/137, each absorbing one lost reply). It is attributed to the
same race by inference, not proof. `HangDumpListener` is an opt-in test listener
(instrumentation argument `listener`) that logs thread and main-queue dumps for a test
exceeding 90 seconds; ordinary runs do not use it. Evidence: `.scratch/P-026-stall-dump/`.

Fourth independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a
snapshot copy (thread `01a10945-4f22-7eb1-b4fc-7681365bb3b7`), patch `dc7d0137…`, source
`d7bb029d…`. Verdict: **REWORK**, one P2 finding, reproduced and accepted: after a script
`click()`, a later `new FormData(form)` observation (synchronously or in a microtask, before
the deferred flush) replaced the already-collected submission, sending edited fields
instead of the native body. Fixed: the first `formdata` event after submit is the
submission, and later events for that pending submission are ignored as observations.
Regressions add both post-click observation cases on direct and proxied routes;
`BodyCaptureTest` passed 20/20, and the desktop probe (now 23 cases) matched native bytes or
failed closed. Final guarded suite (`scripts/test-local.sh --full`) on this source: 157 JVM,
assembly, lint and 137/137 device methods (`.scratch/P-026-review-final4/`).
Fifth independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a
snapshot copy (thread `01a1098e-9926-75b0-9118-3c86151c45d7`), patch `bf6aa987…`, source
`a5fe96da…`. Verdict: **APPROVE**, with no blocking finding and no missing required check. The
reviewer reran all 23 desktop probe cases. It noted one optional, pre-existing P3: legacy
form encodings are assumed to keep ASCII byte-identical, but ISO-2022-JP encodes U+001B/U+000E
differently. This predates P-026 and is fixed separately in
[P-027](P-027-legacy-control-chars.md) as topic-05 work, not deferred.

## Topic 05 closure checks

The original HTTP adapter audit is closed by actual implementation, not a moved
backlog: redirect cookie scope/session persistence (P-012/P-014), reason phrase
(P-013), response/call lifetime (P-016), redirect referrer limits (P-022), unnamed
form repair (P-023, incorporated here), method/status/MIME/header/compression
conversion (P-024), destination identity and unsupported redirect rejection
(P-025), and ordinary request-body association/fidelity (this change).

Native browser traffic containment is topic 02; debugger concurrency is topic 10
from the original implementation plan. These boundaries do not transfer any of
the above HTTP conversion/body/redirect defects to those topics. Unsupported
captures must fail clearly; passing synthetic transport tests does not establish
complete browser privacy or arbitrary upload support.
