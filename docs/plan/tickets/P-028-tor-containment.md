---
id: P-028
title: Contain native browser traffic in scripts-on Tor viewers
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls"]
design_refs: ["../../design/browsing.md", "../../verification/P-007-tor-coverage.md"]
---

# P-028: Contain native browser traffic in scripts-on Tor viewers

## Problem and evidence

[P-007](../../verification/P-007-tor-coverage.md) measured three native paths that bypass the
app's Tor-routed HTTP adapter when JavaScript is enabled in a Tor viewer:

- WebSocket TCP connects directly.
- Service-worker TCP connects directly.
- WebRTC data-channel STUN sends a direct UDP packet.

These leaks also occur while Tor is unavailable. With scripts off, none of these mechanisms
can start. Scripts-on Tor browsing is an informed opt-in (P-009) whose warning discloses the
risk, but the user selected in-app containment to protect privacy as much as possible
(decision 2026-10-05).

## Measurements (test-only, `TorCoverageTest`, API 36, WebView 153.0.8010.36)

All phases use the controlled loopback fixture; counters are fixture observations.

| Control | Probe | Without control | With control |
| --- | --- | --- | --- |
| WebView SOCKS proxy override (no DIRECT, implicit bypass removed) | WebSocket, worker | direct TCP | proxied TCP, no direct TCP (P-007) |
| Document-start WebRTC removal script | main frame | 1 STUN | 0 |
| (same) | fresh `about:blank` iframe (`contentWindow`) | 1 STUN | 0 |
| (same) | `window[n]` after `appendChild` | 1 STUN | 0 |
| (same) | iframe from `insertAdjacentHTML` | 1 STUN | 0 |
| (same) | grandchild frame created through the child's DOM | 1 STUN | 0 |
| (same) | `srcdoc` frame | 1 STUN | 0 |
| (same) | `blob:` frame | 1 STUN | 0 |
| (same) | parser-inserted blank frame used by the next inline script | 1 STUN | 0 |
| (same) | parser-inserted frame in a declarative shadow root | 1 STUN | 0 |
| — | `data:` frame, `window.open` | no execution / no window in this WebView | — |
| CSP `webrtc 'block'` header | main frame | — | **not enforced** (1 STUN) |

The removal script deletes the WebRTC globals in each realm and runs itself in every same-origin
child frame created through DOM insertion APIs, `contentWindow`/`contentDocument` access or a
document `MutationObserver`. An earlier version without the observer leaked through the
parser-inserted frame. Evidence: `.scratch/P-028-measure/`.

**Boundary.** The WebRTC control runs at the page-script level, not as a browser setting. It
closes every route measured, but a hostile page may find an untested route. Only an OS-level
design (VPN) could guarantee that no UDP leaves. Tor cannot carry UDP, so removing WebRTC loses
no function that works over Tor. Browser-wide DNS, Safe Browsing (served by Google Play
services) and other unmeasured native paths remain unverified.

## Approach and boundaries

- Every Tor viewer holds a `NativeFormProxyCoordinator` lease for the ready Tor SOCKS endpoint
  before its first navigation. If the lease cannot be established (unsupported provider,
  failed or quarantined configuration, conflicting route), the viewer does not load and shows
  a visible, recoverable error. There is no direct fallback. Native form forwarding in a Tor
  viewer reuses the same lease.
- While any Tor viewer holds the lease, WebView's native traffic is process-wide, so direct
  viewers' native traffic also goes through Tor. A direct viewer requesting native form
  forwarding sees the existing "busy" error.
- Scripts-on Tor viewers install the WebRTC removal script at document start, before any page
  script. If the provider lacks document-start support, scripts stay off in Tor viewers and the
  viewer explains why.
- Speculative loading stays at WebView's default (disabled); pURL never enables it. Its AndroidX
  setter is experimental (opt-in API), so it is not called.
- Existing controls are preserved: informed JavaScript choice, request inspection, body capture,
  STEP/DROP, no automatic replay, MHT and the direct-viewer path.

Spec wording (B-2/B-3) will be proposed to the user verbatim and applied only after approval.

## Acceptance

- [x] Scripts-on Tor viewers route WebSocket and service-worker TCP through the Tor SOCKS route,
  with no direct TCP, in the coverage investigation using production code paths.
- [x] Scripts-on Tor viewers send no WebRTC UDP on all measured escape routes using the
  production script.
- [x] A Tor viewer without an established lease does not navigate and shows a localized,
  recoverable error; there is no direct fallback and no automatic replay after recovery.
- [x] Existing regressions pass (full suite), including native forms, consent, capture and Tor
  lifecycle.

## Verification

`--tor-coverage` with production controls enabled (no test-only overrides), new device
regressions for lease gating and failure, the full guarded suite, and a fresh-context
Astra/high review.

## Results (API 36 guest, WebView 153.0.8010.36, resource-guarded runner)

- `--tor-coverage` with production controls only (the former test-only proxy candidate was
  removed because it would have fought the production lease). In the scripts-on Tor viewer:
  - Page, XHR, WebSocket and service-worker traffic went through SOCKS, with `direct_tcp=0`.
  - All 11 WebRTC probes sent 0 UDP.

  In the scripts-on direct viewer, every probe that can run leaked, which confirms the probes
  work. During the controlled Tor outage, the app blocked XHR, and native WebSocket/worker
  attempts still went only to the Tor SOCKS endpoint, never direct. Whether Tor forwards them is
  up to Tor; this harness keeps the fixture's SOCKS listener alive. Retry sent nothing, and only
  an explicit Load fetched. Evidence: `.scratch/P-028-measure/coverage-prod-3.txt`.
- An apparent request during the outage in an earlier run came from the test's own page reload
  finishing inside the observation window. A settle delay removed it, and the outage XHR shows no
  destination request, as in P-007.
- Device regressions in `NativeFormForwardingTest` (15/15):
  - A Tor viewer whose route is held by another viewer shows the localized "busy" error and
    sends nothing.
  - Retry offers an explicit Load without replay, and that Load uses SOCKS only.
  - A scripts-on Tor viewer has no `RTCPeerConnection`, including in a fresh blank iframe; the
    direct viewer keeps it.
  - The P-026 route-conflict test now expects the earlier block.
- `TorStartupTest` and `TorJavaScriptChoiceTest` fakes now give the Tor client a SOCKS proxy
  like production's (interceptors still answer in-process). Without one there is no Tor route to
  lease, and P-028 correctly refuses to load.
- Full guarded suite: 157 JVM tests, assembly, lint and 139/139 device methods. One earlier
  attempt was cut off at 94 methods by an emulator host-GPU renderer crash (`eglMakeCurrent
  failed`). It was not a test result.

SPEC B-2/B-3 wording: approved by the user on 2026-10-05 after an independent fresh-context
subagent review of the proposal (verdict "approve with changes"), and applied verbatim.

WebView correction: the coverage logs show pURL loading WebView 153.0.8010.36 (PID-matched
`WebViewFactory`); earlier text naming 133 was carried over from P-007 and is wrong for these runs.

## Review and rework (in progress)

First independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot copy
(thread `01a10b40-7f9e-7cb0-8cac-1048ee97b178`), patch `c2f87e5c…`, source `67a44a7c…`. Verdict:
**REWORK**.

1. High: archive-entry Tor viewers were excluded from the route lease, while links from archives
   could open network pages. Fixed in source:
   - Tor archive viewers now hold the lease.
   - Network links are refused, with a localized toast, until the Tor route is ready.

   **Not yet verified on device** (needs a synthetic MHT link regression).
2. Medium: a route failure or timeout left navigation pending, so a later resume could load
   without user action. Fixed: route failures cancel pending navigation and require an explicit
   Load.
3. Medium: the WebView version was wrong (corrected above).
4. Required: exercise the unsupported `PROXY_OVERRIDE` and `DOCUMENT_START_SCRIPT` paths. Added
   test seams `NativeFormProxyCoordinator.setInstanceForTests` and
   `TorBrowserContainment.documentStartUnsupportedForTests`, plus `TorContainmentFallbackTest`
   with four cases.

`TorContainmentFallbackTest` exposed a further defect, shared with P-026: every Tor controller
update restarted the route acquisition, so the 10-second route timeout never fired and a failed
route silently returned to "preparing". Fixed: an acquisition already in progress is kept, and
after a failure only an explicit Retry or a resume tries again. `TorContainmentFallbackTest`
then passed 4/4.

Follow-up after review 1 (2026-10-05):
- Archive regression `NativeFormForwardingTest#torArchiveLinkWaitsForRouteLeaseThenLoadsOnlyViaSocks`:
  the archive renders while Tor is unavailable; its HTTPS link is refused, with no navigation and
  no request; recovery alone sends nothing; the archive viewer then holds the SOCKS lease, and a new
  tap loads the link once, only via SOCKS, with no direct connection. Passed 1/1.
- Full suite on that source: 143/144. `acceptedScriptsOffPostUsesVerifiedControllerSocksWithoutDirectConnections`
  rendered the SOCKS destination, but its text did not reach the accessibility tree within 5 s; the
  class then passed 16/16 in a rerun (timing flake, recorded as such).
- The spec-wording review found that archive viewers had no visible route error or Retry (the Tor
  panel returned early for imports) and that the refusal toast always said "failed". Fixed: archive
  viewers show localized route states (preparing, failed, busy, unsupported, restart required) with
  Retry for failures and never a page Load; the toast uses the same message. Covered by
  `TorContainmentFallbackTest#archiveRouteTimeoutShowsVisibleErrorAndRetryRecoversWithoutLoading`
  and new panel assertions in the archive regression.
- `docs/ARCHITECTURE.md` and `AGENTS.md` updated.
- Measurement follow-up (not a P-028 blocker): no production coverage phase sends a hostname
  through the native SOCKS override (`socks_fixture_domain=0`), so whether WebView resolves
  hostnames remotely is unmeasured. SPEC B-2 records DNS as unverified.

Second independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot
copy (thread `01a10ba0-4b22-7781-b362-3833e12d6eed`), patch `4d64ecba…`, source `2dd179bc…`.
Verdict: **BLOCKED**. Review-1 findings were confirmed resolved and no runtime defect was
reproduced, but two required checks were missing:

1. Scripts-on Tor archive viewers loaded imported content before the route lease, and imports
   accept any file type (`file:` URIs load without the `.mht` copy). Fixed: with effective scripts,
   a Tor viewer refuses an import until its route is ready (localized toast, import button kept,
   nothing queued). Regression
   `NativeFormForwardingTest#scriptsOnTorImportsWaitForRouteLeaseAndNativeSocketsUseOnlySocks`
   (1/1): with Tor unavailable, an MHT and a `file:` HTML probe are both refused with no SOCKS or
   direct connection; recovery opens nothing; reopening the HTML runs its script and its WebSocket
   reaches only the SOCKS endpoint. Observation on WebView 153.0.8010.36: the MHT probe's inline
   script did not run (title unchanged, no connection). Evidence: `.scratch/P-028-review-3/`.
2. Production `--tor-coverage` predated the route rework. Rerun on the current source
   (WebView 153.0.8010.36, 1/1, 2026-10-05T10:45:41Z): scripts-on Tor viewer 0 direct TCP,
   15 SOCKS connections, 0 UDP/STUN across 16 probes; controlled outage 0 direct; recovery 0 direct;
   scripts-on direct baseline 15 direct TCP and 9 STUN packets (the probes work). Evidence:
   `.scratch/P-028-review-3/coverage-prod-4.txt`.

Full suite on the current source: 146/146 (2026-10-05T11:01:50Z), with 157 JVM tests and lint
0 errors / 267 warnings. The preceding full run was 145/146:
`BodyCaptureTest#scriptsOffNativeFormShowsLocalizedFailureWithoutSendingAnEmptyPost` missed its
10 s accessibility-text window while the emulator logged `eglMakeCurrent` errors; the class
rerun passed 20/20 (timing flake, recorded as such).

Third independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot
copy (thread `01a10bbb-1954-7f42-a134-7985dde2ad92`), patch `d0c50da6…`, source `9f161526…`.
Verdict: **BLOCKED**. Review-2 requirements were accepted as closed; one transition was unverified:
enabling scripts (Review) for a file already opened scripts-off, before the route exists, because
`configureViewer` enabled scripts without checking the route.

Investigation found a broader confirmed defect: a Tor page loaded with scripts off kept
`RTCPeerConnection` after Review enabled scripts (`"function"`, also with a ready route), because
the document-start WebRTC removal never ran in that document. Evidence:
`.scratch/P-028-review-4/review-enable-before-fix.xml`. Fix:
- Tor scripts require the ready route; a lease granted later re-applies the viewer settings.
- A document committed while the viewer's scripts were not chosen on stays scriptless. Review
  shows a localized notice (`tor_javascript_next_document`); the next explicit Load or file open
  first replaces the document with `about:blank` while scripts are off, then loads with scripts.
  An interrupted replacement is not resumed (explicit Load).
- Incidental fix on the same path: a `file:` import no longer leaves the non-cancelable
  "processing" dialog open (the content-URI path already dismissed it).

Regressions: `NativeFormForwardingTest#scriptsEnabledLaterStartOnlyWithANewDocumentWithoutWebRtc`
and `#scriptsOffImportThenReviewEnableNeverConnectsBeforeANewContainedDocument` (the reviewer's
check: no handler run or connection before the route or after recovery; reopening gives a
contained document whose click WebSocket uses SOCKS only). Class 19/19.

`TorJavaScriptChoiceTest#changedPreferenceRequiresConsentUsingRetainedTorRouteWithoutReplay`
expected scripts to start in a page loaded with the preference off (the defect above); it now
expects the next-document notice with scripts off. Full suite before that update: 147/148 (that
expectation only). Full suite on the current source: 148/148 (2026-10-05T11:34:06Z), 157 JVM
tests, lint 0 errors / 267 warnings. Production `--tor-coverage` on the current source (1/1,
11:37:52Z, WebView 153.0.8010.36): scripts-on Tor 0 direct TCP, 15 SOCKS, 0 UDP/STUN over 16
probes; outage and recovery 0 direct; direct scripts-on baseline 15 direct TCP, 9 STUN. Evidence:
`.scratch/P-028-review-4/`.

Fourth independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot
copy (thread `01a10bdc-3bf8-76f0-8c6d-40a84f3f1c97`), patch `54fc9264…`, source `e2958bcf…`.
Verdict: **REWORK**.

1. Medium: with the Tor controller READY but the viewer's route busy or preparing, a scripts-off
   imported page's HTTPS iframe was fetched (through the Tor client, not directly), against B-2's
   "no network content before the route". Fixed: `checkRequestTransport` also requires this
   viewer's ready route. Regression
   `NativeFormForwardingTest#busyRouteBlocksImportedIframeUntilAFreshOpenUsesSocks`: busy route,
   no fetch; recovery, no refetch; a fresh open loads the iframe once via SOCKS only.
2. Validation gap: a local document committing while paused (scripts off) could regain scripts
   without containment. Fixed: any main-frame commit while a Tor viewer's scripts are off marks the
   document scriptless, and Tor viewers stop loading on pause. Observation: WebView deferred a load
   issued while the Activity was stopped until resume. Regression
   `#documentCommittedWhilePausedNeverRegainsScriptsWithoutContainment`: a contained document
   regains scripts after pause/resume without WebRTC; a commit with scripts off (pause, then the
   route lost) stays scriptless after recovery and its handler never runs; reopening gives a
   contained document. Mutation check: with the marking line disabled the regression fails
   ("A document committed with scripts off stays scriptless"). Evidence: `.scratch/P-028-review-5/`.

Full suite on the current source: 150/150 (2026-10-05T12:01:41Z), 157 JVM tests, lint 0 errors /
267 warnings. Production `--tor-coverage` on the current source (1/1, 12:05:42Z, WebView
153.0.8010.36): scripts-on Tor 0 direct TCP, 15 SOCKS, 0 UDP/STUN over 16 probes; outage and
recovery 0 direct; direct scripts-on baseline 15 direct TCP, 9 STUN.

Fifth independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot
copy (thread `01a10bf5-717a-73b2-9cdf-5caa36276ff4`), patch `c5d26b11…`, source `bfcb028f…`.
Verdict: **BLOCKED**; no runtime defect confirmed. Required lifecycle checks:
1. A navigation in flight when the viewer pauses (ordering of the history callback against
   scripts being re-enabled by route acquisition was unverified). Made deterministic in code: a
   Tor viewer that pauses while a load is in progress marks the remaining document scriptless and
   leaves an explicit Load, so scripts never re-enable on a document of uncertain containment.
   Regression `NativeFormForwardingTest#navigationInFlightAtPauseIsNotReplayedAndScriptsWaitForANewDocument`
   starts the load and pauses in one main-thread step (asserted progress < 100), then checks no
   replay after resume, scripts off with the next-document notice, and an explicit Load giving a
   contained page without WebRTC.
2. Pause during the `about:blank` replacement. The continuation also requires `resumed`.
   Regression `#pauseDuringBlankReplacementCancelsTheScriptedLoad`: resume loads nothing; a new
   explicit Load performs the replacement and loads a contained page.
Class run 23/23 (2026-10-05T12:15:35Z). Evidence: `.scratch/P-028-review-6/`.

Self-review before the sixth review (after the user pointed out repeated review failures):
every script-enable site and every interception path that returns a request to WebView was
enumerated. Scripts switch on only in `configureViewer`; the inspector constructor runs in the same
task. Interception returns requests to WebView only for local `file:`/`context:` loads and the
consented native-forms path (its own route check); retained redirects deliver already-fetched
bytes and are invalidated on pause and Tor changes. One residual race was closed: where scripts
can switch on for an existing document (route grant, Tor script choice, native-forms script
option), a navigation still in flight with scripts off now marks its document scriptless first.
The pause marking and this guard ignore a WebView that has never loaded anything. Regression
`#scriptsChosenDuringAnInFlightNavigationWaitForANewDocument` (navigation and choice in one
main-thread step); it checks the conservative guard, as the commit-before-callback race itself
cannot be produced on demand. All 12 new strings exist in all four locales.

Adversarial pre-review (fresh-context Claude subagent, read-only) before the sixth review:
1. Blocking, introduced by the review-2 import gate: a scripts-on import through the real picker
   was always refused, because the result arrives after the picker's pause and before resume,
   while the lease is suspended (tests had delivered results while resumed). Fixed: such an import
   waits as one pending import and opens when the route is granted while resumed; Tor/route
   failure, timeout or a later pause drops it with feedback (Retry never opens it). Regression
   `NativeFormForwardingTest#scriptsOnPickerResultBeforeResumeWaitsForRouteThenOpensContained`
   (STARTED → result → RESUMED, the system order).
2. An explicit Load waiting for the route survived a pause and loaded by itself on a later resume.
   Fixed: a pause cancels it into an explicit Load (the untouched startup still continues).
   Regression `TorContainmentFallbackTest#explicitLoadWaitingForTheRouteIsCancelledByPause`.
3. The about:blank continuation was not cleared on Tor/route failure. Fixed.
Notes recorded, not changed: a route lost in the foreground leaves a contained document's scripts
on (native traffic stays on SOCKS, measured outage phase); a SOCKS endpoint change would leave the
viewer BUSY until closed (native Tor lives for the process, so not expected); fragment-only
commits while scripts are off also mark the document scriptless (safe, conservative); leaving the
viewer while an import waits drops it without a visible message (a toast during pause is not seen).

Full suite on the current source: 155/155 (2026-10-05T13:21:54Z), 157 JVM tests, lint 0 errors /
267 warnings. A preceding full run (before the pre-review fixes) had one failure in
`defaultAndDeclinedConsentReturnBlockedResponseWithoutSendingPost` (direct viewer; the local
fixture reported "Connection reset" at teardown); it did not recur. Production `--tor-coverage`
on the current source (1/1, 13:26:18Z, WebView 153.0.8010.36): scripts-on Tor 0 direct TCP,
15 SOCKS, 0 UDP/STUN over 16 probes; outage and recovery 0 direct; direct baseline 15 direct TCP,
9 STUN.

Sixth independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot copy
(thread `01a10c3f-5d3d-7303-bc2e-59838b43dd5c`), patch `39c4cace…`, source `7b41534e…`. Verdict:
**APPROVE**: both review-5 checks resolved, no blocking defect, no required check missing for
this bounded acceptance. Not established: real-Tor readiness, release-variant and physical-device
runs; DNS, Safe Browsing and unmeasured WebRTC techniques. Its optional low-severity follow-up
(obsolete "no queued load" wording in `docs/ARCHITECTURE.md`) was applied after the review as a
documentation-only correction; no source changed after approval.
