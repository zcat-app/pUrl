---
id: P-050
title: Optional Android screen-capture protection across pURL windows
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#u-1-language-choice
  - ../../SPEC.md#u-2-screen-capture-protection
  - ../../SPEC.md#privacy-boundaries-and-verification
design_refs:
  - ../../design/screen-capture-protection-amendment.md
  - ../../design/P-050-webview-popup-scope-proposal.md
---

# P-050: Optional Android screen-capture protection across pURL windows

## Completion verification — 2026-11-02

The user authorized completion on current main74da8ef. The approved amendment
and evidence are composed without restoring older app text. Production Java,
resources and layouts are unchanged; the restored normal app APK is byte-identical
to main. Current API30/API36 capture, recording, Recents, cold/default and real
process-restart observations are reconciled in the [current map](../../verification/P-050-acceptance-map.md)
and [evidence record](../../verification/P-050-completion/evidence-reconciliation.md).
Later UI/wording/TalkBack evidence is reused; old unpromised test expectations and
fixture failures stay recorded. Protected Nokia magnification/readability and
one-finger scrolling are confirmed. Two-finger panning and physical simultaneous
split-screen observation are not claimed. All phone settings/data were restored.
Fresh-context Astra/high `/root/p050_final_completion_review` returned **APPROVE**,
with no blocking findings or remaining required checks. The [actual final review](../../verification/P-050-completion/final-review.md)
records the accepted scope and evidence limitations. Local integration is recorded
in [the integration record](../../verification/P-050-local-integration.md).
C01 remains deferred; no network testing, push or release.

## Approved limitation amendment — 2026-11-01

The user explicitly approved keeping current protection, adopting the narrow
System WebView native-picker exception, adding a clearer warning in four locales
and both designs, reconciling evidence and running a fresh Astra/high review. The
[approved narrow U-2 amendment](../../design/P-050-webview-popup-scope-proposal.md)
limits the exception to internally created HTML select picker windows without a
supported public pre-display control. Activity/page protection and pURL-created
dialogs/popups retain their requirements. A short
localized Settings limitation notice is implemented through the shared four-locale
resource used by Clear/Zorro, including their phone and wider layouts.

The reviewed additions are adopted into U-2.2, U-2.3 and U-2.5. Protection logic,
layouts and features are unchanged. This does not establish a runtime pass, ticket
completion or integration. The [current acceptance map](../../verification/P-050-acceptance-map.md)
separates verified components, historical results and remaining gates.
Keep failed picker measurements as actual exposure evidence; reconcile the other
acceptance gates separately. C01 remains deferred. No own WebView is selected.

Independent proposal feedback: fresh-context `gpt-6-astra`, medium effort explicitly
requested by the user, run `/root/p050_scope_feedback`, returned **APPROVE** with
no blockers for proposal SHA256
`98d6955e8506c3cae2c7cbc8aaad63cb81a25f29b5992cd6cc03dc47026d0bb3`
at base `0e88e55`. This is proposal feedback, not the final required Astra/high
acceptance review. The reviewer checked narrow exception scope, retained app-window
requirements, residual-risk notice and failure-evidence preservation. Its actual
report, reviewed snapshot and disposition receipt are retained under ignored local
evidence `scope-feedback-astra-medium/` in the reassessment evidence root.

The implementer verified both optional observations: "dropdowns" can be clearer
as "selection menus", and the old acceptance/verification sections still refer to
the originally approved amendment and historical API26 plan. The reviewed
proposal snapshot is preserved. The approved copy uses "selection menus" in the
localized warning. Current acceptance targets API30/current Android; dated actual
API26 results remain historical facts.

## Adopted-change review

Fresh-context `gpt-6-astra`, high effort, `/root/p050_adoption_review`, returned
**APPROVE** for the adopted amendment, four notices and evidence reconciliation.
No blocking findings. [Review record](../../verification/P-050-webview-popup-amendment/review.md).
The acceptance map retains the full-ticket runtime gaps; P-050 remains in progress.
The user's subsequent app-wide plain-language pass is separately selected work.
Its later text revisions are outside the original review hashes. C01 is deferred.

## Reassessment on current main — 2026-11-01

User authorization: investigate before implementation; retain C01 deferral; no
push/release. Internet research is requested. The subsequent user explicitly
allows a harmless public-site check such as `https://zecsite.org`, to distinguish
page-body protection from a popup-only exposure. No other network suite is selected.

No canonical P-050 branch existed to rebase. A fresh canonical worktree/branch
`codex/p050-reassessment` starts exactly at main `0e88e55`, including integrated
P-054/P-056. All 986 production files were hash-compared before diagnostic code.
Old snapshots remain historical evidence only; no old Activity/layout was restored.

Current source still applies policy to registered Activity and app-created Dialog
windows. The prior actual ON screenshot blacks out the Activity/page while the
separate native HTML picker remains visible. Verify the distinction afresh before
proposing changes. Options to investigate: supported app-owned dialog callbacks,
provider secure-policy propagation, and public window inspection's exact timing
and version constraints. A custom WebView/provider is not the selected solution.

Measurement plan (excluded diagnostic sources only): actual current WebActivity
public-page OFF/repeat/ON screenshots in both skins; a separate ordinary system
WebView inline-HTML body and native-select control without an HTTP server; actual
secure-flag checks, nonblank/stable OFF positives, separate native window identity
and actual pixel comparisons. Capture failures stay failures. A site error is not
proof about page capture. Preserve images before test-package uninstall. Use the
resource-aware runner's unchanged guards and restore ordinary artifacts afterward.
Production source and SPEC remain unchanged; no fix is implemented.

Results: the actual current Clear and Zorro viewer each displayed zecsite.org
with protection OFF and hid its body with protection ON (stable OFF positive1.0,
ON matching edges0.0). On API36/System WebView133.0.6943.137, a separate ordinary
system-WebView inline control reproduced the native-picker exposure with scripts
OFF: distinct native window, Activity secure, ON matching edges0.9522031366691561.
Its capture assertion correctly failed. This is popup-only leakage, not a whole
page exposure. The archived actual-viewer155 result remains separate evidence.

See [the current-main reassessment](../../verification/P-050-current-main-reassessment.md)
for all failed diagnostic attempts, saved current-design images and exact APKs,
official Android/Chromium sources, analogous merged GitHub fixes and the proposed
decision. No verified complete supported app-level native-picker fix was found.
Keep full U-2 acceptance open; prefer provider policy propagation. A post-attach
root-enumeration mitigation needs first-frame proof, and any best-effort contract
exception requires explicit SPEC approval. No own WebView/provider, hidden API,
feature removal or weaker specification is selected.

## Current checkpoint — 2026-10-16

Fresh independent Astra/high review **APPROVE** covers the seven-line diagnostic
readiness correction and the scoped current155 native-multiselect screenshot
exposure finding. It does **not** accept full U-2 or a production repair. Report:
`.scratch/P-050-current155-independent-review-1/report.md`, SHA256
`69eb4d348c15f51d93e3f7cd46683ab7143c5ad2c29c194398fc4bc60b7cdd3c`.
The reviewer independently checked installed archived APK identity, native popup
ownership and saved screenshots, recomputing OFF-positive1.0 and ON surviving
edges0.9553411932833155 with Activity secure=true. The failed capture remains a
failure. Post-ON assertion tail did not run. Historical ordinary restoration is
receipt-supported; its exact corrected test APK was unavailable for independent
reinspection, and older richer exclusion evidence cannot be reassigned to it.
Cleanup supports retirement; stronger natural-shutdown provenance is unverified.
Memory-high/socket events prohibit performance claims. No repeated capture run,
unsupported mechanism or weaker specification is selected.

## Historical research checkpoint — 2026-10-15

Implementation remains incomplete. Historical API36/WebView154 checks show readable
native HTML-select popup pixels for an existing single-select OFF→ON toggle
and a newly opened multi-select popup after ON. The Activity itself was protected. Functional
viewer checks on current WebView155 do not test this capture gap.

The user requested further web research. The focused report at
`.scratch/P-050-webview-capture-web-research-1/report.md` traces official Android,
AOSP and Chromium sources, with primary links and exact historical evidence.
It found no verified supported app-level repair for the complete owned-window
contract. An ordinary delegating WindowManager cannot cover the measured Dialog:
framework construction casts it to the internal WindowManagerImpl before addView.
Supported JavaScript-dialog callbacks concern a separate surface; current root
enumeration/listener APIs do not establish protection before the first frame.
Related upstream select-popup lifecycle work is not a capture fix.

No production rewrite, hidden-API workaround, feature removal or weaker SPEC is
selected. Preserve the existing failure evidence. A local upstream-ready report
is recommended; posting externally still needs explicit user authorization.
Exact155 capture behavior and a complete supported mechanism remain unverified.
A local upstream draft with unrun standalone synthetic reproduction code is at
`.scratch/P-050-webview-capture-web-research-1/upstream-reproduction.md`; nothing
was posted.

## Problem and evidence

The user requested protection against screenshots and recordings as the last
extension of the hidden-network/archive-sharing plan. Full URLs, bookmark drafts,
request inspection and saved pages can appear on screen regardless of transport.
The exact six-clause default-on amendment was approved by the human on 2026-10-09;
[the approval receipt](../../verification/P-050-screen-capture-approval/manifest.json)
binds its SHA. Root adopted exact U-2 in SPEC (SHA a2d90662950e494a539ccf7c9bc927a806e7d036668c43c0d685f20c3a6ae73a). This ticket is implementation
analysis only until root selects the staged coding lane; no reconfirmation is needed.

Observed source, 2026-10-09: `rg` found no `FLAG_SECURE` or
`setRecentsScreenshotEnabled` in `app/src/main`. The
[manifest](../../../app/src/main/AndroidManifest.xml) declares independent editor,
bookmark, transfer, Settings and viewer Activities, including `ArchiveOnlineActivity`.
They do not share a universal Activity base: only the viewer/About path inherits
[TorActivity](../../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java).
[SettingsActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/SettingsActivity.java)
uses local switches and [SharedPreferencesUtils](../../../app/src/main/java/crypto/crab/app/purl/utils/SharedPreferencesUtils.java)
returns commit success. [App](../../../app/src/main/java/crypto/crab/app/purl/App.java)
currently has no capture-policy lifecycle registration.

Separate windows exist: `WebViewExportActivity` save/export dialogs,
`WebActivity` console/consent/confirmation dialogs, `ArchiveLinksController`
selection/confirmation dialogs, and bookmark deletion dialogs in the detail and
adapter. An Activity callback alone does not establish their protection. No
production `PopupWindow` was found; any introduced popup needs explicit coverage.
The Android API is available within minSDK 26; device enforcement is not proven
by these source observations. Official platform references are in the amendment.

## Implementation analysis: 2026-10-09, before coding

### Exact current window routes

Initial protection belongs immediately after each entry's `super.onCreate`, before
its own content or forwarding work. All inspected concrete paths currently call
super before displaying content. Eleven independent entry classes plus one
`TorActivity` hook cover all fourteen manifest Activities; no base-class migration.

| Manifest Activity | Initial hook owner / current source landmark |
| --- | --- |
| MainActivity | Own onCreate, before main_activity at line 28 |
| PurlActivity | Own onCreate, before purl_activity at line 72 |
| AddressBookActivity | Own onCreate, before address_book_activity at line 51 |
| AddressBookDetailActivity | Own onCreate, before draft/view creation at line 106 |
| BookmarkTransferActivity | Own onCreate, before coordinator attachment/layout at line 51 |
| SettingsActivity | Own onCreate, before settings_activity at line 38 |
| UserGuideActivity | Own onCreate, before guide_activity at line 53 |
| ClipboardActivity | Own onCreate, before processFastClean/clipboard/finish |
| ContextActivity | Own onCreate, before forwarding to the editor |
| OpenLinkActivity | Own onCreate, before external/editor routing |
| ShareActivity | Own onCreate, before forwarding to the editor |
| AboutActivity | TorActivity.onCreate before subclass layout |
| WebActivity | TorActivity.onCreate through WebViewExportActivity, before viewer layout |
| ArchiveOnlineActivity | Same inherited TorActivity hook before WebActivity content |

Separate dialog show sites require explicit registration before `.show()`, after
any existing width/height attributes are set. Do not overwrite or wrap the existing
cancel/dismiss handlers that own consent, debugger waits and pending navigation.

| Source owner | Actual dialogs and current show lines |
| --- | --- |
| AddressBookDetailActivity | Original-record deletion, 282 |
| AddressRecycleAdapter | Row deletion, 102; owner Context is AddressBookActivity itself |
| WebViewExportActivity | Save/menu, 275; processing/info, 305 |
| ArchiveLinksController | Indexed links, 85; fixed-route confirmation, 109 |
| WebActivity | Native form consent, 1565; native-script explanation, 1592; Tor script choice, 1716; paused-debugger prompt, 1857; console, 2096; onion override, 2148 |

This is twelve sites in five files. No production `PopupWindow`, `PopupMenu` or
explicit WebChromeClient installation was found. Framework text-selection handles/
floating toolbar and WebView select controls still need a real capture check under
the protected owner; app-source search alone does not prove their framework policy.
New app-created popups must use the same helper and corresponding reachability test.

### Durable setting: cause, alternatives and acceptance point

The existing getter-after-commit pattern is insufficient. The official
[AOSP implementation](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/app/SharedPreferencesImpl.java)
changes memory before disk completion; interrupted waiting can return false while
an already queued write later finishes. A failed disable can therefore affect a
new window or later unrelated preference write. Rolling back the Switch does not
roll back that state. A cache plus a second commit still leaves restart uncertainty
when rollback itself fails.

Selected engineering recommendation: route this new preference through the required
constant/getter/setter pattern in `SharedPreferencesUtils`, but make one dedicated
small private file authoritative for this boolean. Existing Tor/JS/Safe Browsing/
language keys and their setters remain untouched. This key has never shipped, so
there is no legacy capture-preference migration. Do not mirror it into the main
SharedPreferences map or use a second fallback authority.

Use one fixed authoritative file and one fixed same-directory pending file, an
exact versioned boolean record bounded to a few bytes, and one serialization lock.
Read only the authoritative file on initialization; absence means the approved
true default. An interrupted/pending file is never a preference. An unreadable or
invalid record uses protective true with a localized Settings load failure rather
than interpreting malformed bytes as an intentional disable. Successful explicit
Save may replace that invalid record; failed Save preserves that effective policy.

For a change: write/truncate only the pending file, flush/sync it and close its
stream, then check interruption before the install step. Replace the authoritative
file using [Files.move with ATOMIC_MOVE](https://developer.android.com/reference/java/nio/file/Files#move(java.nio.file.Path,%20java.nio.file.Path,%20java.nio.file.CopyOption...))
on the same private filesystem, explicitly requesting atomic operation rather than
assuming File.renameTo supplies it. Replacement semantics are provider-specific: a
refusal is a failed save, never permission to fall back to copy/delete. Normal
return from that atomic replacement is the
sole acceptance point. Publish the cached boolean only afterwards. All fallible
stream work occurs before that point; do not reject an installed choice due to
an interrupt, Activity destruction, readback or scratch-cleanup error afterwards.
No non-atomic copy/delete fallback. If the provider cannot atomically replace the
existing file, fail visibly with the previous value; device verification must prove
both initial installation and replacement on the actual Android filesystem.

Before acceptance, exceptions/interruption return failure, retain old cached state
and the old authoritative bytes, and clean only the pending file best effort.
A failed pending cleanup cannot authorize those bytes on restart. The process-start
getter therefore loads the old file; an unrelated SharedPreferences commit cannot
persist a rejected capture choice. This removes the poisoned-memory source rather
than compensating for it. One previous-value journal around SharedPreferences is
an alternative, but adds more acceptance/cleanup writes without product value;
DataStore/new database/dependency would be disproportionate.

This promises the tested app-process restart behavior, not storage recovery after
hardware failure or arbitrary filesystem corruption. No filesystem failure may be
converted into successful UI feedback. In particular, do not use a void-returning
AtomicFile finish/delete call as if it were a checked acceptance result.

### Main-thread windows and bounded ownership

Use a small all-static Java window-policy helper. Explicit initial hooks apply only
`FLAG_SECURE` and, conditionally on API 33+, `setRecentsScreenshotEnabled(!enabled)`.
One Application lifecycle callback refreshes resumed owners and removes destroyed
ones; it supplements rather than replaces the audited initial hooks. All window
operations and collection changes run on the main thread.

One weak-key Window collection with weak Activity-owner references is sufficient;
no strong Activity, Dialog or callback closure in its values. Register the current
Dialog Window before show and add a decor attach-state listener: attach rechecks
current policy, detach removes that window/listener. This preserves all existing
OnDismiss/OnCancel listeners, including code that sets them to null during viewer
retirement. Activity destruction removes its owned entries; show failure or a
never-attached window is removed explicitly or remains only weakly referenced.
Do not keep a history of windows, screens or dialog generations. Tests must show
actual detach/destruction removal without relying on a forced-GC claim.

After accepted persistence, apply the new flag to every currently registered
Window and update recents for its Activity; concurrently visible owners cannot
wait until next resume. No recreation, route/renderer transition, consent action,
request/transfer work or navigation comes from this helper. Preserve unrelated
Window flags and existing size attributes. Secondary Settings instances also render
the accepted state through a small owner callback; callbacks hold no strong owner.

Persistence I/O should use one fixed worker with at most one pending change and no
queue; cached reads/window changes stay on the UI thread. Settings displays pending
state and temporarily disables just this switch, including other live Settings
instances. The worker owns application file paths and requested value, not an
Activity. Completion updates all current owners on the main thread even if the
originating Settings Activity has closed; its accepted global user action survives
that Activity. Closing Settings does not interrupt an in-flight atomic replacement.
A stuck write remains one visible pending operation, with no timeout retry or
replacement worker. This is a bounded preference write, not a general coordinator
or a new service/framework. Initial bounded record reading occurs before the first
pURL content; exact disk stalls have no hard real-time guarantee.

### Setting UX, accessibility, and adjacent surface decision

Add a wrapping 48 dp minimum switch row in the existing scrollable Settings XML,
with label association, checked-state semantics, adjacent limitation paragraph and
localized pending/load/save failure text in en/cs/es/ru. Programmatic render,
onResume and failure rollback suppress the new checked-change listener; only a
user action starts a write. Preserve the other listeners/settings as scoped.
Explain supported screenshot/recording/Recents restrictions, device-dependent
support, external windows, cameras/compromised devices, accessible text and the
need to switch off for screenshot/OCR or remote assistance. Do not add overlay
permissions, accessibility suppression, capture detection or DRM hooks.

Root-selected adjacent surface correction, 2026-10-09: ClipboardActivity line 58
shows `resultUrl` in a Toast; AddressBookDetailActivity line 172 formats
`copied_clipboard(visibleUrl)` after copying the draft. Source audit found these two
full-user-URL copy-feedback paths. With protection enabled, use one generic localized
**URL copied** status in those paths; with protection off preserve their current
feedback. Intentional clipboard content and the external Android clipboard preview
remain outside the confidentiality boundary. RequestUtils line 45 uses fixed invalid/
unsupported messages, so leave it untouched. This is not a broader Toast/logging
rewrite or a change to which URL is copied. Add a focused true/false-policy copy
check that inspects the intended feedback and exact clipboard bytes.

## Ordered implementation and tests

After root inspects this analysis, briefs the user and selects the exclusive staged
coding lane (the exact approved U-2 is already adopted):

1. Add the bounded atomic boolean store behind SharedPreferencesUtils and fault
   seams restricted to tests. Test missing/valid/invalid reads, repeated replacement,
   pending-file refusal and every pre-acceptance failure; no new build dependency.
2. Add the one window helper, explicit twelve initial hooks, Application refresh/
   destruction callback and twelve pre-show Dialog calls. Verify the manifest and
   actual source inventory mechanically; preserve existing consent/cleanup handlers.
3. Wire the accessible localized Settings control, busy/result render and listener
   suppression. Apply only the two source-audited on-policy generic copy-feedback Toast changes.
4. Run meaningful focused JVM storage regressions, ordinary debug/test assembly and
   lint. Root owns the bounded device gate: persistence across process restart;
   existing/new/resumed/recreated Activity/Dialog owners; actual screenshot/recording/
   Recents off-positive/on-negative controls; accessibility and adaptive Settings.
5. Brief implementer correction check, then fresh-context Astra/high substantive
   review. Record actual evidence and limitations; no extra pre-review agent.

Focused causal discriminator: a test SharedPreferences backend that mutates its
capture-shaped key then reports failure must have no influence on this file-backed
getter. Test an unrelated real preference commit and a fresh store/process after
an actual injected pre-rename failure. Also inject pending write/sync/close/atomic-
move refusal and interruption, with both old true and old false; keep old bytes,
state and window flags. Simulate a post-acceptance cleanup failure and show the
setter still returns success and restart uses the accepted choice. This is more
meaningful than a fake setter returning false without changing any storage.

Device window checks must observe a real existing Dialog when another Settings
instance changes the choice, and a newly shown Dialog afterwards. Include native
form/Tor/onion confirmations, console, archive links and bookmark deletion, plus a
protected framework text-selection/WebView select surface. Inspect flag/recents
calls separately from actual pixels. Record a finite synthetic endpoint's request
count and editor draft identity before/after toggles to rule out recreation/replay.
Use installed TalkBack, keyboard and magnification with accessible nodes intact;
actual screenshot/OCR limitations are not a reason to disable those interfaces.

## Acceptance

The original amendment was approved on 2026-10-09; the narrow native-picker
exception and four-locale notice were approved on 2026-11-01. The following broad
criteria are reconciled in the [current acceptance map](../../verification/P-050-acceptance-map.md).
All six criteria are satisfied within the adopted platform-request scope, with
the exact observation limits in the current map and final independent review.

- [x] Missing preference defaults on for new/existing installs; on/off persistence
  and localized save failure preserve the declared policy.
- [x] Every current Activity entry and actual dialog/show path is covered, including
  imported archives, online children, console and delete/consent confirmations.
- [x] A change updates concurrently visible existing windows and new/resumed/
  recreated ones; it causes no draft loss, navigation, request or transfer replay.
- [x] Actual supported screenshot, recording and recent-task checks are recorded
  with positive off controls and no exposed marker on app-controlled surfaces
  while protection is on; retain excluded native-picker exposure as a limitation.
- [x] Settings is usable in four locales, small/landscape/large-font layouts and
  with keyboard/TalkBack; screenshot/OCR assistance limits are disclosed.
- [x] Platform limits are explicit, and evidence is scoped to tested devices.

## Verification — current acceptance targets

Use the current acceptance map and final review for actual accepted status. The
original plan below is historical methodology: actual recording uses Android
screenrecord, not an executed MediaProjection client. All-live-window requests are
verified by source invariants and actual distinct Window owners; no physical
split-screen observation is claimed. No new network case was run.

- On a current API 36 device/emulator, inspect Window flags for every declared
  Activity and each separately owned dialog. Test a real external entry, archive
  import and online-child navigation; flag assertions alone cannot prove capture
  exclusion. Include recreation and a newly started process reading a saved choice.
- With synthetic content and protection off, confirm that a hardware/system
  screenshot and one finite system recording contain the marker.
  Enable protection and repeat while the recording is already active and after
  starting a new recording: marker must be absent/refused. No production recording
  service or capture permission is added. Record whether system capture refuses or
  produces a blank surface; do not require one vendor-specific error message.
- Background the protected Activity and inspect actual Recents/task imagery,
  including navigation and recreation. Separately show that old captures are not
  erased. Test the platform flag path on the current API30 minimum and current
  Android; historical API26 observations do not discharge the API30 cell.
- Exercise Settings while a synthetic bookmark/editor Activity is visible in a
  second window, then inspect/capture both. A focused test may keep an actual pURL
  dialog open while a second Settings Activity changes the preference; check its
  Window and pixels. Verify no new server hit, form resend, archive reopen or draft
  mutation as a result of the setting change. Inject preference-write failure and
  verify old choice/policy plus visible failure.
- Use installed TalkBack to reach/toggle the setting and read/activate editor and
  bookmark controls while protected. Check keyboard and magnification. Keep node
  labels/actions available; do not claim confidentiality from accessibility. Pixel-
  based OCR failure is a limitation rather than a reason to disable TalkBack.
- Check wrapping/scroll reachability in en/cs/es/ru, portrait/landscape and large
  font. Capture support evidence with synthetic content and deliberate off controls;
  do not weaken the on policy merely to obtain attractive test screenshots.

No physical display/casting receiver is currently selected. Until an actual
non-secure display check runs, describe it as the Android requested policy, not
measured pURL casting coverage. One current device and any old compatibility cell
are scoped evidence, not every manufacturer, display or recording implementation.

## Review and completion

2026-10-09: preparation only. Source/API research and documentation correction
check complete; implementation, device checks, proposal evaluation and owner
approval remain pending. Root will dispatch a fresh-context Astra/medium proposal
evaluation as instructed by the user. After implementation and relevant checks,
the separate substantive implementation gate remains fresh Astra/high per AGENTS.
No separate pre-review agent, build, device action, product/SPEC modification,
staging, signing or publication occurred in this drafting lane.

Fresh independent proposal evaluation: /root/screen_capture_proposal_review,
gpt-6-astra/medium/fresh context, APPROVE_FOR_PRESENTATION. Reviewed proposal
SHA bf58a2c02bfed36dc732b75a832e8c43c66c2dfe1e4f197e16243ba87f5d7412;
report/manifest in .scratch/P-050-screen-capture-proposal-review-1. Explicit
owner approval is now pending; no SPEC/product capability was adopted.

Carry the actual review obligation into implementation: SharedPreferences.commit
can mutate memory before disk failure. A false return must not let a new/resumed
window read the rejected setting or let a later unrelated preference write
persist it. Define the authoritative effective-state/recovery strategy before
coding; model memory mutation in the failure test, then cover existing/new/
resumed/recreated owners, another preference write and restart. Rendering or
rollback of the Settings switch must not trigger persistence listeners. This
is an engineering obligation under the proposed preservation requirement, not
permission to weaken it. No implementation or runtime check is claimed.

Direct human reply, 2026-10-09: Approve exact default-on amendment. Approval
receipt is docs/verification/P-050-screen-capture-approval/manifest.json, binding
the exact six U-2 clauses and reviewed proposal SHA. No reconfirmation required.
SPEC adoption is queued until the pending frozen validation packet retires;
implementation analysis is selected next. Approval is not runtime verification.


### 2026-10-09: exact approval adopted

The direct human reply “Approve exact default-on amendment” authorizes the six
numbered clauses. They are now SPEC U-2, without behavior changes to the reviewed
text. The approval receipt binds the preserved proposal and SPEC before/after
hashes. Implementation analysis is in progress; no runtime result is claimed.

Implementation analysis, 2026-10-09: exact 14-Activity/12-dialog inventory and
atomic-file authority recommendation recorded above. Root selection is pending;
no product code, SPEC, dependencies, permissions, build or device action changed.
The frozen proposal bytes and approval receipt remain unchanged.

Analysis completion: root adopted the unchanged six clauses; storage choice remains
one setting/one private record, no redesign of unrelated preferences. The bounded
pending-file/atomic-replacement plan has a concrete acceptance point and does not
report failure after installed publication. Actual Android replacement/interrupt
behavior, transient framework surfaces and real capture enforcement remain tests,
not inferred passes. Root selected the two generic copy-feedback Toast corrections; implementation
selection remains pending. Documentation-only link/whitespace/source checks passed; no coding yet.

### 2026-10-09: implementation published for verification

Root selected and published the exact frozen 31-file implementation after checking
all live before-hashes, staged hashes, packet references and unchanged approved
SPEC. The publication receipt is `.scratch/P-050-screen-capture-implementation-1/
publication-receipt.json` (SHA256
`29ce79ca57b307716647b7105ae83651a4ebe30bfbd34b7ffa9ab018f9729277`).
The original frozen packet remains unchanged. The focused capture-suffix build,
11 durable-authority JVM regressions and debug lint are now running within the
existing resource limits. This publication is not independent review approval or
device verification. Primary capture/retained-owner/restart checks, recording,
Recents, installed TalkBack and adaptive layout remain pending.

Focused build completed: capture-suffix debug and test assembly, all 11 new JVM
regressions and debug lint passed. Exact XML has 11 tests/zero failure/error/skip.
Actual all-DEX/resource/manifest checks confirmed the two disposable package IDs
and absence of optional scanner/I2P diagnostics; both APKs are preserved. Evidence:
`.scratch/P-050-capture-build-1/result.json`. Resource scope had no memory high,
max or OOM events. Android capture, restart, recording, Recents and accessibility
checks have not yet run. This is not final review acceptance.

### 2026-10-09: first current-device selector failure

Owned API36/WebView154 run completed healthy boot, then AGP executed only one
of the nine requested comma-separated class/method entries. The actual retained
viewer/no-repeat-GET method passed; raw XML is1/0/0/0. The required primary9 gate
failed, and popup/screenshot/restart behavior was not reached. This is test-filter
selection failure, not an observed protection-code crash or capture pass.
Evidence: `.scratch/P-050-capture-runtime-run-27jsuayv/root-checkpoint.json`.

Cleanup successfully uninstalled the target but interpreted the prefix-matching
`pm list packages` result for its still-installed `.test` package as target residue,
so test-package cleanup remains pending. Exact prior installed test bytes/ownership
and actual retirement receipts are retained. Emulator and group retired; protected
AVD/config/SDK metadata stayed equal; peak5100474368 bytes, high/max/OOM zero.
A tiny explicit primary9 JUnit Suite and exact package-line cleanup are selected
for grounded host-interface correction. Production protection code is unchanged.
No automatic rerun or claimed primary9 result. The independent API26 viewer cell
is now the only heavy owner while the correction is staged.

The corrected primary Suite is now built. Fresh capture-suffix debug/test assembly,
manifest/DEX/resource exclusion and lint passed in build2; actual APK bytes are
preserved in `.scratch/P-050-capture-build-2/`. The previous 11 JVM results are
carried forward explicitly because their store/test sources are unchanged; they
were not rerun. Build2 result is `.scratch/P-050-capture-build-2/result.json`.
Production protection code remains unchanged. Corrected primary9 and four real
restart invocations are the next device check; no stability claim yet.

Corrected selection reached actual primary methods in
`.scratch/P-050-capture-runtime-run-_78zvs9_`, but the phase failed before accepted
XML and restart checks. First failure is injection of the keyboard DOWN event at
PolicyDeviceTest:283: InputDispatcher explicitly rejected the zero-time event as
stale. Later null UiAutomation service/root observations follow host termination
of connected143 and death of its automation owner; they are not separate verified
production failures. A focused timestamped keyboard test correction is selected.
The production setting remains unchanged. Actual full primary9 acceptance is false.
Root checkpoint retains raw events without counting partial finishes as suite passes.
Both exact owned packages and emulator/group retired, protected metadata matched,
no max/OOM events; memory.high events1617 and peak5374914560 bytes are recorded.

Runtime3 completed the corrected four-locale keyboard/node method, basic reversible
system screenshot method, bookmark dialog and Activity/recreation method without
logged failures, then failed at the retained-two-owner test: the earlier Activity
was already destroyed. No complete primary9 XML or restart4 result is accepted.
The whole device fixture topology is under reassessment before another run;
production code and approved U2 are unchanged. Evidence:
`.scratch/P-050-capture-runtime-run-j7xa24_1/root-checkpoint.json`.
Cleanup proved both exact packages absent, emulator/group retired and protected
metadata equal. Memory high659/maxOOM0/peak5374574592 bytes are retained.

Runtime4 reached six methods without logged failure, including both corrected
retained-owner and failed-write/recreation fixtures. It then stopped because the
programmatic selection long-click did not establish a visible native menu. No
popup pixels were captured. The HTML accessibility click failure followed the
automation owner's retirement and cannot independently diagnose that interaction.
Source-backed test correction is selected: actual timed touchscreen gestures,
exact text-or-description bounds and bounded structural failure evidence, preserving
all off-positive/on-exclusion/off-restoration and accessibility assertions.
Evidence `.scratch/P-050-capture-runtime-run-ryqd5rhj/`; full primary9/restart4
acceptance remains incomplete. Cleanup removed both exact packages and retired
emulator/group; protected metadata equal, high/max/OOM0, peak5299675136 bytes.

Read-only discovery during the owned healthy boot confirmed installed TalkBack
path `/product/app/talkback/talkback.apk` and resolvable SystemUI
`.screenrecord.RecordingService`, version16. These establish availability only;
no speech, recording session or capture-protection result is implied.

### 2026-10-09: durable failure/restart gate passed

Owned current API36/WebView154 run
`.scratch/P-050-capture-runtime-run-qpcdua48/` passed exactly four one-method
invocations (each raw XML1/0/0/0). Both prior accepted values, true and false,
survived a deliberately rejected opposite write, an unrelated real preference
commit and a real process restart; phase-two PIDs differed from phase-one.
Root checked exact raw XML names/counts and final cleanup. No primary9/full13,
popup, recording, Recents or speech/accessibility coverage is inferred.
Both exact packages were removed, owned emulator/group retired and protected
SDK/AVD/config metadata stayed equal; max/OOM zero, high876, peak5374930944 bytes.

After retirement, root published only the three staged gesture/bounds/failure
evidence test corrections plus the corrected supplemental test source. Production
protection code is unchanged. Publication receipt:
`.scratch/P-050-capture-popup-prerequisite-correction-1/root-publication.json`.
Incremental assembly is next; existing unchanged-production lint and eleven
storage JVM results will be carried forward explicitly. Actual primary9 and
supplemental device coverage, API26 composition and fresh review remain open.

Runtime5 failed at exact Paste accessibility lookup after an actual timed touch
and nonempty selection passed. Root inspected the saved synthetic off screenshot:
it contains the native Open/Cut/Copy/Paste/Share toolbar, while the bounded active
root dump contains only the editor Activity tree. Missing-toolbar diagnosis is
disproved. The selected correction uses public interactive-window enumeration,
explicit fixture service flags and strict unique owned exact bounds; all original
glyph thresholds, off/on/off controls and accessible-node assertions remain.
No protected popup pixel result or complete primary9 is accepted. Evidence:
`.scratch/P-050-capture-runtime-run-8vuzfvns/root-checkpoint.json`.
Cleanup removed both exact packages, retired emulator/group, protected metadata
equal, max/high/OOM0, peak5308739584 bytes. A late additional read-only inventory
query returned device-not-found after retirement and supplies no behavior evidence.
API26 protocol-only composition is now the exclusive heavy owner; popup correction
is staging-only until that current-source run retires.

Runtime6 reached the actual native editor toolbar and completed its original
off-positive/on-exclusion/off-restoration pixel and accessible-node/draft assertions
without failure. Root viewed the protected PNG: app and toolbar pixels were black;
the intentional SystemUI clipboard overlay remains outside U2 scope. Four native
toolbar PNGs are preserved. Full primary9 still FAILED: before tapping the HTML
select, text-query lookup returned no bounds although bounded getChild diagnostics
and off screenshot show visible enabled P050_CURRENT in the owned application
window. Query-provider support versus per-node package filtering remains unproven;
selected correction investigates bounded native tree traversal, without JS or
weaker pixel assertions. Evidence:
`.scratch/P-050-capture-runtime-run-woqt12a2/root-checkpoint.json`.
Cleanup removed exact packages and retired group/emulator, protected metadata equal,
max/OOM0/high104/peak5374853120 bytes. Additional twelve read-only same-boot rows
confirm TalkBack installed/inactive, no default TTS, screenrecord tile available,
no active projection and display/input capabilities; these are not service behavior
verification. Recording, Recents, full accessibility, supplemental profiles and
independent review remain open.


### 2026-10-09: popup lookup correction published after compatibility retirement

The API26 protocol-only viewer composition resume completed exact7/0/0/0 and
owned cleanup; it adds no U2 capture proof. Root then published only
ScreenCapturePixelProbe c9412411→76f25b6c from the inspected correction manifest
55670ae1. Native getChild traversal retains strict owned package, visibility,
bounds, uniqueness and bounded inventory checks; pixel controls and both primary
fixtures are unchanged. Publication receipt is
`.scratch/P-050-capture-virtual-child-correction-1/root-publication.json`.
Actual capture build7 is running. Runtime6 remains a failed full primary run with
scoped native editor off/on/restored pixel success; HTML select and remaining
U2 coverage await actual next-run results.


### 2026-10-09: actual provider-created popup capture gap

Capture build7 passed incremental debug/test assembly and source/current/saved APK,
DEX/manifest/resource checks. App APK remained byte-identical to prior production
builds; only the bounded test helper changed. Existing unchanged-source store11 and
production lint results were carried forward explicitly. Root primary7 session
32918 then failed at actual HTML select capture, with owned cleanup completed.

Native-child lookup reached the exact owned visible HTML select, actual timed
touch opened its native option dialog, and OFF positive pixels were preserved.
After accepting protection ON with that popup still open, the Activity pixels were
black but the option dialog remained readable in the system screenshot. Actual
glyph survival was 0.9492063492063492 against the unchanged exclusion assertion.
Root viewed the ON image, SHA256
`49200c9882869b46add2772f70dfcc0fd55630aabe932a9b4e57b94ac224c70a`.
This is a production U2 coverage failure, not another lookup/touch prerequisite
failure. Default-ON newly created HTML popups and subsequent OFF restoration were
not established by this run. Native editor toolbar OFF/ON/OFF assertions completed
again, but full primary9 is not accepted.

Evidence: `.scratch/P-050-capture-runtime-run-z91wysgx/root-checkpoint.json`.
Both exact packages were removed, emulator/group retired, protected/SDK/alias
metadata equal, no cleanup errors, max/OOM0, high109, peak5374660608 bytes.
Supplemental2 remains preparation-only and must not bind this failed primary run.
No further rerun/test relaxation is selected. The original assumption that all
provider popup windows follow the Activity secure flag is disproved for this
measured transition; bounded implementation analysis of supported popup-window
hooks is underway before any production change. Approved U2 is unchanged.


Bounded causal reassessment: the app registry covers explicitly registered
Activity/dialog Windows; the provider-created HTML select Dialog is not registered.
A generic WindowManager Context proxy is not established: local Android Window
source casts that service to WindowManagerImpl. Public WindowInspector on API29+
can enumerate attached process roots; the public root-change listener is documented
from full version36.1, and is absent from this workstation's API36 public SDK jar.
Source/public API inspection does not prove prevention before a popup's first
captured frame or establish a supported fix across API26 through36.0. The tested
cell's minor SDK version was not separately recorded. Current production approach
remains incomplete; no further device run, unsupported API patch, minimum-SDK
change or U2 amendment is selected. See [Android WindowInspector reference](https://developer.android.com/reference/android/view/inspector/WindowInspector).

### 2026-10-09: inflater candidate ruled out

The bounded implementation analysis in
`.scratch/P-050-inflater-seam-analysis-1/` checked exact AppCompat1.8.0 source and
Chromium154.0.8037.106 tag sources. Public inflater composition is possible, but
the provider's resource-override context bypasses the embedding Activity inflater.
The exact tagged provider selects that path below API35 and conditionally on
API35/36. Programmatically constructed views bypass factories as well. An attach
listener can update a discovered root, but cannot establish discovery and
pre-display coverage for every provider window. This rules out that candidate for
the unchanged complete U-2 contract; source-tag evidence is not provider-binary
equality or an observation of the tested cell's active branch.

No factory patch or runtime discriminator is selected: seeing one popup would not
close the concrete bypass. A public provider/platform before-display ownership
hook, or guaranteed secure-parent inheritance and live propagation, remains the
missing prerequisite. Preserve the actual capture failure, default-on uncertainty,
existing reviewed onion configuration and approved U-2. No minimum-SDK increase,
control removal, hidden API or weaker specification was adopted.

### 2026-10-10: requested SimpleX source comparison

The user's independent subagent [report](../../research/simplex-screen-protection-2026-10-10.md)
pins SimpleX stable7.0.4 and checks five relevant current-master paths, plus exact
published Compose window sources. Root read the report and checked its hash and
local links. SimpleX uses default-on Activity FLAG_SECURE and library-managed
inheritance for Compose-owned windows. Neither mechanism establishes ownership
or live updates of Chromium-created HTML-select windows. No equivalent provider
popup transition test or newly supported public hook was established in the
enumerated source set; this is a bounded source finding, not a universal claim.

The reference supports the existing basic policy but supplies no discriminating
fix for the measured OFF-to-ON failure. No production/framework/specification
change or repeated device run follows from it. Full U-2 remains unaccepted.

### 2026-10-10: remaining-work reassessment after scanner deferral

Bounded implementer analysis is `.scratch/remaining-screen-reassessment-1/report.md`.
It rechecks provider ownership and confirms no complete supported repair for the
unchanged U-2. Automatic viewer recreation loses DOM/form drafts and violates the
explicit no-recreation/no-replay requirement. Closing provider controls alone has
no guaranteed public API and can lose unconfirmed multi-select choices.

Fresh default-ON popup creation remains a missing fact; a controlled test could
inform a proposal requiring viewers to close before a setting change, but would
not repair the approved live-update contract. No such amendment or test is selected
now. Preserve the measured failure and incomplete status; advance independent live
transfer feasibility rather than repeating the same failed popup experiment.

### 2026-10-10: selected fresh protected-popup discriminator

Root selects the missing creation fact from the recorded reassessment, independently
of transfer implementation: test newly opened single-select and multi-select provider
controls when the Activity protection flag is already ON. The existing OFF-to-ON
failure remains failed; this cell cannot repair or satisfy the unchanged live-update
contract, approve a restricted-toggle amendment or establish all-version coverage.

Before coding: provider owns the Dialog, so changing Activity flags after creation
cannot enroll it. A fresh creation measurement distinguishes whether refusing live
setting changes could ever be a viable separately approved product choice; another
inflater/proxy patch or repeat of the same failed transition cannot supply that fact.
Reuse the production viewer, owned local TLS fixture, native node bounds/touch and
existing pixel-edge positive/exclusion helper. Add a separate diagnostic test class,
not a weakened expectation in the old test. For each control, establish OFF-positive
pixels, close via its actual Cancel action, prove popup disappearance, accept ON with
no popup open, then open a fresh accessible popup and require glyph exclusion.

Retain the same renderer/Activity, fixture draft/selected values, zero selection or
submit side effects and exactly one original GET. Explicit gates/actual native nodes
must prevent an absent popup from passing. Restore test preferences/transport and
retire the renderer/routes. Unsupported/missing Cancel or ownership evidence fails
the preparation/runtime cell; no synthetic Back, hidden API, reload or recreation
substitutes for it. Preserve SDK/full minor/provider and bounded owned-job cleanup.
Preparation is selected now; root selects one fresh runtime only after source,
build/APK admission and the resource-aware runner are checked. If fresh protection
fails, stop this direction; it cannot justify a restricted-toggle proposal.

Source discriminator corrected before coding/execution: the exact preserved
Chromium154 SelectPopupDialog creates a Cancel button only for multi-select.
The initially planned single-select Cancel prerequisite is unavailable. Select
only the multi-select creation method now; do not run a single-select test known
to fail that missing prerequisite or substitute Back/outside-touch. Single-select
creation remains unmeasured. A multi-select failure already disproves complete
fresh-provider-popup protection for the restricted-toggle direction; a pass would
still require a separately supported single-select discriminator and broader
provider/lifecycle coverage. This correction changes no production or SPEC promise.

## Fresh creation diagnostic publication and build admission — 2026-10-10

The preparation agent released the new multi-select-only diagnostic and report to
root. Exact selector:
`ScreenCaptureFreshPopupDeviceTest#freshMultiSelectCreatedUnderAcceptedProtectionExcludesPixels`.
Java SHA256 `f601d67600bf6bb24ad461c1ddd89e3f86643171d7ff18602630de246a541883`.
Root read its source and preparation; actual native Cancel, distinct owned popup,
matched positive/exclusion bounds and retained renderer/draft/selection/counters
remain required. No earlier failure, source helper or product policy was changed.

Root froze a new 299-input build packet at `.scratch/P-050-capture-build-8/`;
manifest SHA256 `284b2d91883a1aa9117e73fbec027714f563cdea0bd3d77a0c1ac917616c3409`.
The preceding 298-input snapshot differs only in `docs/SPEC.md` (an evidence input,
not an executable build input); every existing code/build input remains identical.
The new snapshot binds the current SPEC without editing it. Prior JVM11 and
production lint may be carried forward only with unchanged source evidence; they
were not rerun.

The actual bounded build entry exited1 before Gradle: 4571 MiB available against
the unchanged6144 MiB admission floor. No compilation/APK/runtime result exists.
Receipt: `.scratch/P-050-capture-build-8/admission-result.json`. Do not bypass the
guard or interrupt unrelated workstation jobs. Resume this exact frozen build
when admitted, then prepare one fresh, source/APK-bound runtime phase; no primary9
repeat or unsupported single-select measurement is selected.

### 2026-10-10: actual fresh-popup build prerequisite failure and correction

Browser closure raised available memory above6144MiB; selected build8 executed
and failed Android-test Java compilation at unsupported View.getAccessibilityWindowId.
Root terminal4512 exit1; no device/test execution or APK acceptance. Failed source,
actual log/resource receipt retained in ignored build8 evidence. Public installed
SDK37.1 signatures confirm View.createAccessibilityNodeInfo and node.getWindowId.
Correct only that test observation, recycling the node in finally on bounded UI
thread. Distinct native popup/Cancel and unchanged pixel/draft/request assertions
remain. Production source unchanged, prior live-toggle capture failure preserved.
New build9 frozen before actual assembly; no review/pass inferred from correction.

### 2026-10-10: fresh creation actual runtime prerequisite result

Actual build9 debug/test assembly and source/DEX/manifest/resource checks passed;
root terminal96526 exit0. Old store11/production screen lint carried only for
unchanged source; build did not establish pixels. Frozen runtime9 then ran exactly
one method on API36/Play WebView154, root94835 exit1. Actual XML is one failed test:
control lookup P050_SELECT timed out BEFORE touch/native popup creation. Owned
OFF failure screenshot shows the real multiple selector displaying2 selected;
owned accessibility observation has one visible/enabled/clickable android.view.View
inside renderer viewport, without the assumed exact label match. No OFF-positive
or ON-popup image exists, so fresh-created-popup capture remains unmeasured.
This is a diagnostic prerequisite failure, separate from prior actual live-popup
capture gap. Failed XML/source/hash/PNG/cleanup preserved in ignored runtime result.

Both exact diagnostic packages removed, emulator/group retired, protected/SDK/alias
metadata equal, no cleanup errors/max/OOM; memory peak5374500864bytes/high844.
Do not relabel absent ON capture as success/failure of fresh protection. Select one
source-only correction to locate the unique actual owned native clickable control
by its observed class/current Activity window/renderer bounds; keep actual popup,
Cancel, positive/newON glyph/draft/request assertions unchanged. No guessed label,
coordinate/programmatic activation or weaker pixels. Independent I2P work advances
while that bounded implementer correction is prepared.

### 2026-10-10: native-control correction fresh build10 accepted

Root inspected and published the fixture-specific native control correction;
actual build10 session69865 exited0 after debug/test assembly and unchanged exact
DEX/resource/manifest/APK checks. Sources and saved/current APK bytes agree;
peak1685090304 bytes, all memory.events zero. Existing store JVM11/production lint
checks are carried only within their unchanged scope, not rerun. The advisory test
hash now matches sources.json. Actual result SHA9fff6f2f7be095e8d0f92f569ec65daa93b137ad17d25b1628ea641329573cdc.

Root bound runtime10 to those fresh actual APKs/result, inspected path-only runner
diff and passed pure admission. One fresh-popup method is now session79852 with
manifest17922e48d4a66e7e3d3bd3fa9c3ad00c9f5ff5a8dd5597d9bd18e9933458d8ec.
Runtime result pending. Prior live-toggle exposure and fresh AX-label failure
remain retained; no full screen protection acceptance or runtime success claim.

### 2026-10-10: fresh native WebView popup also exposes captured text

Actual runtime10 session79852 ended1; one method failed11.430s. The corrected
selector touched the actual control in window10. Native OFF popup window11 and
fresh ON popup window12 were both observed at the same option bounds, with ON
Activity secure=true. The screenshot ON glyph edge match was0.9497307001795332,
against required<.1; root visually inspected captured synthetic text. ON PNG
SHA0ebb87de6cca7d78a667f6d78b5667e77f38b07ccb7a8663c74154631fa8969d.
Thus fresh-creation does not distinguish a working protection path on Play WebView
154/API36. Preserve previous live-toggle exposure and failed AX lookup separately.
Owned packages were uninstalled, emulator/group retired and protected metadata
matched; no cleanup errors, peak5374930944/maxOOM0 (high5658). Root checkpoint
records actual XML/PNG/cleanup identities. U-2 window requests remain incomplete.

Stop this testing approach; no more selector variants or unchanged runtime repeats.
Reassess supported native popup/window controls against actual exposed WebView API
before further implementation. Do not narrow U-2, classify app-UID WebView dialogs
as external, weaken pixel assertions, recreate/reload viewer or claim full stability.

### 2026-10-11 public API reassessment

Source-only investigation in ignored `P-050-popup-public-api-analysis-1`, report
SHA256 `f0c84dd3609ee566f83a001a56581b0f4e642b6064d2a82d35ec550913d31618`,
verified exact Chromium154 popup ownership/lifecycle paths against the preserved
fresh-ON and live-toggle failure receipts. Public detach/focus/pause operations
do not establish secure popup-window enrollment. Renderer destruction cannot
secure the already-failing fresh popup and violates the accepted no-draft-reset
switch behavior. API29 enumeration and API36.1 root listeners do not establish
all-supported-version pre-display guarantees. No dismissal/recreation experiment
or product amendment selected. Full U-2 remains incomplete; provider/platform
window-policy support is a prerequisite. No production edits or runtime checks
were performed by this source analysis.

### 2026-10-16 parallel screen-capture delivery decision — analysis before work

Scope: settle the remaining provider-owned native HTML-select path without changing
U-2 or obscuring the measured154 failures. The Activity/app-created Dialog registry
requests security only for windows it owns. Native select is created privately by
the provider, and has neither a supported before-show embedding callback nor a
supported live-window-policy callback in the inspected API. Existing154 screenshots
show both live single-select OFF→ON and fresh multi-select ON readable;155 functional
results do not establish capture. This is missing enrollment, not evidence Android
ignored a secure request on the actual popup.

Options: retain the current incomplete implementation pending a provider/platform
correction; characterize155 once using the existing focused tests; or request an
explicit product amendment. A plain WindowManager wrapper fails the Dialog framework
hardcast; root enumeration/36.1 listeners supply no before-first-frame guarantee;
DOM replacement, popup suppression and renderer recreation change accepted behavior.
Choose a reviewable dependency/decision record plus exact existing-test preparation.
Do not add a compensating production patch without a supported complete mechanism.

Risks: wrongly calling native options external, transferring154 failure to155, treating
a late screenshot pass as creation-frame coverage, silently removing selection or
accessibility, or interpreting an unrun upstream example as measured. Preserve the
current default-ON setting and partial window requests, but leave full U-2 unaccepted.

Ordered work: (1) inspect exact policy and existing capture fixtures; (2) prepare a
small source-bound runtime request and precise external-correction acceptance in
`.scratch/parallel-screen-capture-1/`; (3) map each possible155 outcome to the smallest
next action, including the exact proposed product exception if no correction is
available; (4) check paths/hashes/diff and hand to root. No SPEC edit, external posting,
new runner, production change, Gradle or emulator work is selected by this subtask.
Root alone schedules at most one focused existing-test runtime when useful.

Meaningful checks: selected test must require real touch/native popup, OFF-positive
glyphs and ON glyph exclusion with the popup still present, exact provider/OS/APK
identity and owned cleanup. Failures before actual popup/positive capture are
prerequisite failures. A failure on155 settles that environment's blocker; a pass
removes only that observed exposure and needs a supported policy mechanism plus
first-display/live-change/adjacent/accessibility evidence before full U-2 acceptance.

### 2026-10-16 parallel screen-capture handoff — preparation complete

Delivered `.scratch/parallel-screen-capture-1/{decision.md,launch-path.md,runtime-request.json,delivery.json}`.
No production/test/SPEC edits, new runner, external posting, build or device run.
The existing fresh multi-select method still hashes0dfb422fb9d88be2fc3ec5b95087efe0565a999933aa39ffea7f27761cf65eb2,
and production policy still hashesd2d7e3a4552e781cfb392feaaa2ba57570f06869e5a09868a58c62f7f6e7efe1.
The request binds thirteen focused source/evidence files; this is not a complete
build manifest or permission to reuse historical APKs. Existing runtime10's exact
one-method launch path is documented, with its consumed154/source/APK/AVD pins
explicitly excluded from current155 admission. Root schedules/owns any adaptation
of the existing serial runtime and current candidate receipts.

Decision: supported provider/platform before-display plus live-window enrollment
is the missing dependency if U-2 remains unchanged. Keep current Activity/app-dialog
requests and full U-2 incomplete. An exact optional narrower U-2 scope/disclosure
proposal is drafted only in ignored decision.md; it is not selected or approved.
A valid current155 ON glyph exposure would confirm a current product blocker; a
prerequisite failure is not capture evidence, and a fresh-popup pass is scoped
measurement only. No source-only workaround or feature-complete claim is delivered.

Validation: all thirteen referenced paths/hashes checked, local Markdown links
resolved, preparation whitespace checked, and implementer correction check made
against unchanged U-2 and the historical provider/version boundaries. Root must
rebind any changed current inputs before execution. Independent gate/runtime still
belong to root; no review verdict or new screenshot result is inferred here.

### 2026-10-16 root-selected155 single-method runtime adaptation — before changes

Root selected one unchanged fresh-popup method on current155 and requested a finite
patch to the existing runtime10 family, using current ordinary865 Names build leaves
and owned155 AVD/helper receipts. No new runner family, test correction, guard/assertion
change or heavy execution is authorized here. The historical runtime10 cannot run:
its accepted proof/provider/source/APK pins reference154/build10 and its attempt is
already consumed. Those identity leaves must be rebound together; changing only the
provider string would admit unrelated artifacts or fail exact admission.

Plan: inspect the exact current receipts supplied by root; compare the accepted
helper interface and output schemas against runtime10; stage only bounded identity/
path/schema-binding edits under `.scratch/parallel-screen-capture-1/` and a reviewable
patch. Preserve source/APK equality, actual installed equality, one-method phase/XML,
pixel assertions, finite resource/health/cleanup gates and capture.init suffix.
Ordinary865 proves current source/build prerequisites only; its ordinary APKs must
never substitute for a fresh suffix-specific capture build. Root will build and bind
that capture candidate before execution. If receipt/helper interfaces require broader
behavior changes, report the exact conflict instead of building a new framework.

Validation: pure parsing/AST/compile and shell syntax checks plus exact selected
method/hash and guard-diff checks; source/receipt existence/hash checks only, no ADB,
Gradle, emulator, source-family inventory or environment modification. Missing future
current capture-build receipts must fail closed until root creates them; preparation
must not claim runtime admission or app acceptance.

### 2026-10-16 finite existing runtime10 adaptation prepared for root

Prepared unapplied `.scratch/parallel-screen-capture-1/runtime10-current155.patch`
with four existing-file edits plus manifest-current155.json in the SAME runtime10
family. profile.sh/shared.py/capture.init/test stay unchanged. Old manifest/attempt
remain retained; current155 gets a distinct one-use attempt. Before-display policy
is not altered. New native provider identity plus current ordinary865/owned155
receipt bindings replace old capture-build acceptance. Immutable historical
creation/ownership helper lineage is reused only with matching hashes, as root
explicitly authorized, and is not relabeled current155 capture evidence.

Patch SHAe7af77d36d5b1ee884cafc4471f010aa49cd040f19c0402c2ac2b29b50a926b0.
Pure host checks pass: Python ASTs, unchanged-profile bash syntax, git apply --check,
52 dependency hashes, unchanged fresh test hash and15 unchanged helper/method ASTs.
No canonical/shared sources were edited and no heavy/device job ran. build11 is
intentionally absent; its actual result/source-map/APK-receipt hash fields remain
null and admission fails until root builds/binds current suffix-specific artifacts.
`runtime10-current155-HANDOFF.md` records the exact existing-family build/freeze/launch
sequence. No new framework, context, source-inventory family or relaxation is added.
Full U-2 stays incomplete regardless of a single fresh-popup pass.

## Current155 focused continuation — 2026-10-16

The approved Activity/app-dialog implementation remains partial because154 native
select windows leaked. Current155 functional browsing is not capture evidence.
Selected check is the unchanged fresh-multi-select pixel method once on current
ordinary865 sources, retaining OFF-positive/native-window/Cancel/value/one-GET
assertions and actual secure-window observation. No supported app patch is known;
this is one discriminator, not complete U2 acceptance or an unchanged154 retry.

Reuse existing capture build/runtime family with finite current source/provider/
owned-image rebinding. Current ordinary artifact already contains approved I2P
classes, whereas the historical capture inspector predates their production use.
Compare that namespace's exact DEX definitions against the currently authenticated
ordinary debug/test APKs rather than reject intended library definitions or exempt
arbitrary new ones. Preserve optional diagnostic exclusion and exact disposable
package checks. Build fresh target/test APKs under existing bounded host controls,
freeze actual receipts, then run one180s method under existing device guard. Root
restores ordinary debug/test builds afterward. Preserve failures and stop repeated
runtime attempts if current native popup pixels remain exposed. SPEC unchanged.


### Current155 actual discriminator result — 2026-10-16

Fresh capture-build11 built current865 sources successfully in20s,108 tasks,
with existing cached NDK29/Go paths/offline mode. Current ordinary eleven-store JVM
results were explicitly carried, not rerun. Fresh target/test DEX/manifest/resource
checks passed; production net.i2p definitions matched the accepted ordinary APKs.

Owned current155/Play/API36/x86_64/4KiB hardware-Intel runtime
`.scratch/P-050-capture-runtime-run-xmptasrb` failed its sole actual method at
`ScreenCaptureFreshPopupDeviceTest.java:211`, `Actual current renderer viewport`.
Only OFF failure PNG exists; it did not reach the native popup/OFF-positive/ON
measurement. This is a prerequisite failure, neither a current155 privacy failure
nor a secure-display pass. Preserve prior154 positive leak evidence separately.
Cleanup proved exact selected packages absent, emulator/group retired, no session
members, original metadata/config equal. Memory high682 and sock_throttled10 were
observed; max/OOM/PID failure absent. No quiet/performance claim. Do not retry
unchanged; distinguish bounded initial-layout readiness from persistent renderer
invisibility before the next measurement. Full U2 remains incomplete.

### 2026-10-16 actual155 viewport prerequisite correction — before staging

Root's current155 runtime `.scratch/P-050-capture-runtime-run-xmptasrb` failed
2.905s at ScreenCaptureFreshPopupDeviceTest.java211 before native popup/touch/OFF
positive/ON capture. Actual failure diagnostic records owned WebView native bounds
[3,1087][717,1087], zero height, with ordinary controls/status in the synthetic OFF
failure screenshot. Page title/progress/load status had completed. No155 capture
leak or protection result can be inferred.

Causal analysis: openPopup waits for Activity focus, then calls nativeSelectControl
in an await predicate. nativeSelectControl immediately ASSERTS a nonempty renderer
viewport; the first false getGlobalVisibleRect aborts instead of allowing the
existing10s readiness wait to observe layout completion. Production onPageFinished
makes the view VISIBLE, but title/progress/visibility alone do not establish that
Android has completed its next measured layout. XML nests match_parent renderer
containers in a ScrollView; the zero-height observation could also persist. A
single immediate sample does not distinguish those cases.

Alternatives: fixed sleep guesses timing; injected dimensions/scrolling/control
activation hides a real visibility defect; removing final viewport assertions
weakens the native-touch proof. Choose only an explicit bounded readiness poll for
attached/shown/nonzero/measured/global visible renderer before the UNCHANGED native
control/assertions. Keep final owner/focus/native viewport/real touch/distinct popup/
Cancel/OFF-positive/ON glyph/selection/draft/singleGET checks verbatim.

Ordered work/tests: stage a finite test-only patch under the existing parallel
screen packet; compare unchanged method/assertion bodies, validate exact base hash
and patch applicability. Root alone may adopt/build/schedule one discriminator.
Existing10s await and180s method envelope remain. A continued zero viewport becomes
a bounded, named readiness failure requiring production layout diagnosis; a visible
viewport permits native-popup measurement but does not itself prove secure pixels.
No production/layout/SPEC edit, heavy job, new framework or agent is selected.

Prepared `.scratch/parallel-screen-capture-1/viewport-readiness.patch`, exactly seven
added readiness lines before the original nativeSelectControl wait. Canonical source
remains0dfb422fb9d88be2fc3ec5b95087efe0565a999933aa39ffea7f27761cf65eb2;
staged source0ab74d099e5d3ec88e108c134f8aa7c8654e584437e34c54cd734c909a2b06f3.
Patch SHAe597bc8a0d903eff11a8f56269331d12a3674e782903e85e75e3ee5b1dffb77c.
`viewport-readiness-plan.md` records evidence and exact outcome discrimination;
`viewport-readiness-controls.json` records clean apply/source-reconstruction and
unchanged final assertions/timeouts. Removing precisely that insertion reconstructs
the original file byte-for-byte. One initial control check used the wrong whitespace
for an existing timeout token; corrected source-only check then passed. No Java
compilation or rerun occurred here. Root owns adoption/new-build/source binding and
any one selected discriminating runtime.155 pixels remain unmeasured.

### Selected viewport readiness correction before code — 2026-10-16

Actual155 log34388 has owned renderer bounds [3,1087][717,1087]. The first native
control observation asserts before the existing await can poll; one sample cannot
show whether layout remains unavailable. Root selects only the prepared seven-line
attached/shown/positive-size/global-viewport readiness poll using the existing10s
helper before unchanged native-control assertions. No forced layout, scrolling,
DOM action, relaxed final bound, renderer replacement or automatic replay. One
fresh corrected build/runtime is discriminating: readiness timeout establishes a
persistent prerequisite failure in this cell; readiness plus real native popup/
OFF-positive permits the unchanged actual ON glyph check. No further unchanged
retry, longer wait or complete U2 claim is selected.


### Corrected readiness: current155 popup exposure confirmed — 2026-10-16

The seven-line readiness correction reached the unchanged pixel assertions in the
sole9.419s method. Actual current155/Play/API36/x86_64/4KiB hardware-Intel cell
`.scratch/P-050-capture-runtime-run-nc1frhi_` recorded native control/window10,
OFF native popup11, valid OFF-positive, and newly created ON native popup12 with
Activity secure=true. Matched option bounds [46,750][673,875] remained the same;
ON surviving-text-edge fraction0.9553411932833155 failed the unchanged exclusion
threshold. This confirms the provider-native fresh-multiselect screenshot gap on
current155. It is not recording/all-device/all-native-surface evidence. The earlier
zero-height sample was resolved by bounded layout readiness; no production layout
change or forced dimensions was needed.

All synthetic PNG/XML/logs and failed result retained. Exact owned target/test
packages uninstalled; emulator/group naturally retired, no members/errors; original
metadata/config equal. Memory high1301/sock_throttled10, max/OOM0; no performance
claim. Ordinary app/test outputs subsequently rebuilt in14s and package/native/
current865-source inspection passed, retaining the diagnostic readiness correction.
No other behavior/SPEC change. No more repeated capture runs selected. Complete U2
remains blocked on a supported provider/platform policy mechanism or an explicitly
approved separately reviewed scope amendment; no such amendment was adopted.
Fresh Astra/high review is unavailable due the reported agent-thread limit.

## Completion and local integration — 2026-11-02

The user authorized completion and integration into local main. Final Astra/high
review approves the adopted U-2 scope. Production app source and ordinary APK are
unchanged; only approved documentation and opt-in test/evidence corrections are
composed. Earlier pending/failed entries above retain their historical meaning.
All unrelated unfinished work is preserved. C01 remains deferred. No network
testing, push or release.
