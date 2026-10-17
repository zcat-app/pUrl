---
id: P-049
title: Public v3 onion visits through embedded Tor with fixed destination admission
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md#b-1-routing-choice, ../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-4-url-and-archive-entry-modes, ../../SPEC.md#b-9-onion-http-and-https, ../../SPEC.md#d-2-bookmark-editing]
design_refs: [../../design/onion-routing-amendment.md]
---

# P-049: Public v3 onion visits through embedded Tor

## Problem and evidence

The user explicitly approved the exact onion amendment on 2026-10-08 with
“Approve exact amendment”. The original approved document hash and SPEC adoption
are recorded in [the approval receipt](../../verification/P-049-onion-approval/manifest.json).
This selects the complete amendment, including archive ownership and compatibility
consequences, without approving separate I2P, scanner or selected-post contracts.

Today `RequestUtils.websiteVisitRequest` selects an external browser from a global
boolean, `TorActivity` snapshots that preference, and the native proxy coordinator
compares only endpoints. `RedirectCookieUtils` follows hops through a network
interceptor, after connection acquisition. Those flows cannot establish the newly
approved special-host policy. P-045 demonstrated native SOCKS hostname admission
against owned synthetic fixtures, not production onion support. P-041 demonstrated
manual DNS-prefetch leakage; this feature must preserve that disclosure.

## Approach and boundaries

An explicit Visit goes through local canonical destination classification before
external launch or router bootstrap. Local bookmark identity/save/copy remain
unchanged. Ordinary hosts retain their preference; a supported v3 onion requires
Tor, with exact-destination confirmation before bootstrap when overriding Direct.
Unsupported I2P and invalid special hosts are refused visibly. The same classifier
must govern adapter URLs and native SOCKS names, including case, trailing DNS dot,
ASCII subdomains, IDN/percent/backslash ambiguity, IPv4/IPv6 and deceptive authorities.
Checksum validation must work on API26 without implementing a new cryptographic
primitive; platform SHA3 availability is an open discriminator, and a maintained
lightweight implementation is the alternative. JVM availability alone is no proof.

A viewer snapshots a Direct/Tor policy independently of the mutable global setting.
All online viewers need compatible native leases. Identity includes policy and Tor
controller generation, so a reused port is insufficient. A bounded app-owned SOCKS
broker admits native names before forwarding; Direct connects only ordinary targets,
Tor sends admitted targets by name to its ready loopback endpoint. Unsupported commands,
retired generations, malformed framing and wrong-network names never dial upstream.
Bounded sockets/workers/watchdogs and shutdown own every relay; temporary fixture
thresholds are not automatically appropriate production limits. TCP admission does
not contain system DNS, Safe Browsing or all UDP.

Adapter redirects require an explicit pre-connection hop loop rather than a late
network interceptor. Preserve exact bodies, redirect method rules, cookie/referrer
limits, response closure, debugger/workload cancellation and one-use final GET
handoffs. A rejected hop sends no next request. Native TLS still belongs to WebView;
adapter TLS retains its ordinary validator. Add only an onion-scoped cleartext policy.

The imported immutable snapshot must outlive its renderer. A process-local session
owner owns staging, bounded parsing and reader release without retaining an Activity.
Configuration recreation reattaches; process death offers import-again and cleans
abandoned owned staging. A differently routed confirmed child blocks/stops/destroys
its parent WebView before lease release, retains snapshot/native screen, and consumes
one-use confirmation. Parent recreation while the child owns another route cannot
reacquire the prior lease. Recovery is local, explicit and never replays navigation.
Same-route children can retain the compatible renderer. Clear failures quarantine the
lease; unrelated owners cannot be displaced. Main-thread renderer/lease transitions
remain distinct from worker parsing/relay ownership.

Compare alternatives: suffix checks at a page callback miss native traffic and
canonical ambiguity; proxying to Tor alone admits unsupported networks and lacks
policy/generation identity; an external sidecar changes the selected self-contained
scope. Correct entry, connection and snapshot ownership together rather than adding
lower-level fallbacks. If an actual seam fails, preserve the failed cell and reassess;
do not silently weaken the approved contract. Native Tor test service availability,
special-suffix DNS behavior and archive release/recreation ordering remain runtime
uncertainties, not accepted successes.

## Implementation and test plan

1. Adopt only the exact approved SPEC amendment and record its identity. Implement
   one pure destination classifier/admission helper with shared URL/native-host
   behavior. Test known public v3 vectors, checksum/version mutations, deceptive
   authorities, Unicode/IDN ambiguity, subdomains, dots, invalid/v2 onion, I2P,
   ordinary IPs and preserved input identity. Verify SHA3 on the minimum device or
   select a maintained implementation before exposing onion visits.
2. Add fixed viewer policy/generation identity, bounded native admission broker and
   all-online-viewer leases. Test malformed framing, CONNECT versus unsupported
   commands, literal/domain targets, unavailable/stale generations, cancellation,
   resource retirement and zero connector calls for refusals. Preserve old owners
   and failed-clear quarantine; compatibility comparisons include policy/generation.
3. Refactor adapter redirect traversal for pre-connect admission while retaining
   B-6/B-7/B-8 semantics, exact captured/native bodies, retained responses and request
   scope/debugger cancellation. Controlled HTTP/TLS fixtures assert each wire hop,
   including forbidden redirects producing zero next-hop connections.
4. Wire every explicit entry and native navigation to visible local refusal or
   exact required-route confirmation. Add translated strings in en/cs/es/ru and
   an accurate privacy limitation. Verify Cancel causes no Tor bootstrap or request,
   global preference unchanged, fixed policy after edit/recreation and genuine
   invalid-TLS refusal. Add scoped onion cleartext without changing ordinary policy.
5. Introduce independent archive session ownership and renderer suspension/recovery.
   Test cancellation, clear failure, child launch failure, child close, renderer loss,
   configuration recreation, process death/import-again and stale confirmations;
   inspect reader/staging cleanup and ensure all fixed B-4 controls survive recovery.
6. Run meaningful JVM tests, debug assembly/lint, bounded API26/API36 device checks,
   real embedded-Tor owned HTTP/HTTPS onion positives, outage/TLS negatives and
   calibrated special-suffix DNS-hint observations. Document precise coverage and
   limitations. Root serializes heavy jobs through the guarded runner. After a brief
   implementer correction check, obtain fresh-context Astra/high independent review
   of the complete production diff, then integrate locally without push/release.

## Acceptance

- [x] Public valid v3 onion HTTP(S) works through real embedded Tor, with no direct fallback.
- [x] Canonical shared classification and pre-connection adapter/native admission reject invalid/wrong-network/stale requests.
- [x] Fixed all-viewer native route ownership, compatibility, generation and lifecycle preserve existing controls.
- [x] Explicit route override confirmation, localized refusal and accurate DNS/Safe Browsing limitations are reachable.
- [x] Ordinary cleartext policy and TLS validation remain intact.
- [x] Independent immutable archive session survives required renderer/configuration transitions and recovers locally without replay.
- [x] Required positive/negative device evidence, fresh Astra/high review and local integration complete.

## Verification

Completed within the source/provider scopes recorded in the independent
[integration review](../../verification/P-049-integration-review/report.md).
API36 recovery11, fallback6 and earlier native Tor HTTPS1, current-source API26
compatibility7, and their health/cleanup receipts passed. The reviewer checked the
intervening screen-policy coupling and accepted the earlier observations for
unchanged P-049 behavior; no current-hook API36 rerun is claimed. Clean ordinary
debug/test/unsigned-release assembly, JVM394 and lint passed on 2026-10-09.
Diagnostic code exclusion and all three preserved APK hashes were checked.
Measured DNS hints still leak; Safe Browsing lookup routing remains unattributed.

## Review and completion

Fresh-context Astra/high `/root/onion_integration_review_current` **APPROVE**,
base `cfeb8cbff5bd22f5ccbbc579692e847fc7efa3fe`, full44-file diff
`6e3fbf65c0879ff4f4fa8700f8ee6f829f0d1f027dae053175babbee2cd9c835`.
The [manifest](../../verification/P-049-integration-review/manifest.json) records
the exact packet, executable dependencies, actual verdict and evidence identities.
Prior R1–R4 are resolved; no blockers or required missing checks remain for this
bounded gate. Reviewed executable bytes remain locally integrated and unchanged;
subsequent shared viewer/helper changes require proportionate revalidation.
Architecture prose was reconciled as a documentation-only follow-up.

This completes P-049, not the full goal or whole working tree. P-050's measured
native HTML popup capture defect remains unresolved and outside this approval.
I2P, scanner, selected-post library and transfer remain incomplete. No release
signing, commit, push or publication occurred.


### Foundation choices before implementation

Android's documented digest list does not guarantee SHA3 on API26. Use the official
Bouncy Castle `bcprov-jdk15to18:1.86` lightweight `SHA3Digest`, without installing a
provider. The version-specific jar avoids the jdk18on multi-release package; preserve
its MIT redistribution notice. Measure actual APK size rather than assuming the
whole dependency is small. Primary sources: [Android MessageDigest](https://developer.android.com/reference/java/security/MessageDigest),
[BC distribution](https://www.bouncycastle.org/download/bouncy-castle-java/) and
[license](https://www.bouncycastle.org/about/license/). Runtime API26 remains required.

The initial production broker component is an unexposed helper until full route
integration passes. Its connector injection is the sole upstream operation, invoked
only after locked canonical host/port/command/generation admission. The connector
owns no destination inference and returns one bounded owned socket; lifecycle
retirement closes even a socket returned after cancellation. Production defaults
are at most16 sessions,5s framing/handshake,60s inactivity and15min absolute relay
lifetime, with bounded executor slots and per-direction16KiB buffers. Ordinary
numeric IPv4/IPv6 are admitted; a Tor connector still sends DNS/onion by domain,
while a Direct connector can resolve ordinary names only. Threshold expiration
closes an exchange without replay. Focused tests inject shorter bounds and owned
loopback peers to distinguish denial from actual successful forwarding, verify
both directions/half-close, active absolute deadline and cancellation/slot reuse.
No special suffix may reach an ordinary resolver even on failure. The old P-045
fixture's fixed allowlist/upstream/short limits are not production defaults.

### Adapter follow-up boundary

Pinned OkHttp5.5.0 can internally repeat503 Retry-After:0 and HTTP421 even with
ordinary retry/redirect settings disabled. The explicit hop adapter will refuse
those responses with a non-retryable ProtocolException before that internal engine
can issue another exchange. This keeps admission/no-replay stronger than returning
those uncommon error bodies. Avoid status shielding/restoration or disabling HTTP2.
Other terminal503 responses remain ordinary responses. Tests must establish actual
one-exchange counts for these cells and no hidden retry after refusal; original
legacy callers remain unchanged until the complete fixed-route integration.

### Upstream connector ownership

The production connector foundation registers a fresh raw socket before all
resolution/connect/handshake work, rechecks admission/generation after blocking
work and bounds the entire connect/SOCKS handshake to5s (resolver blocking can
outlive that deadline, but cannot create replacement workers or dial afterwards).
Direct admits only ordinary names/IPs; Tor dials only its validated numericloopback
endpoint and sends the canonical destination by SOCKS domain, never local onion
DNS. Validate full noauth reply framing under one absolute read deadline, close
all failed/stale sockets, and pass opaque bytes without TLS interception. Owned
fixtures must check actual destination-name delivery, successful Direct bytes,
unsupported/auth/malformed/deadline responses, cancellation and zero forbidden
upstream calls. Full UI/lease integration and real Tor runtime remain separate.


### Completed unexposed foundation gate (2026-10-09)

The classifier, broker, raw connector, explicit policy/generation coordinator
identity and additive preconnection redirect overload are implemented as unexposed
helpers. Current WebActivity entry, leases and redirect calls still use the legacy
paths. Full acceptance above remains unchecked; this is not usable onion support.

The latest ordinary scoped run passed294 JVM methods with zero failures/errors/
skips, debug and test APK assembly, and lint. Relevant counts: classifier9,
broker17, connector7, coordinator17 including old regressions, redirect-wire19.
The preceding run had one fixture outcome mismatch: a TAB inside a redirect port
makes pinned OkHttp return an unresolvable target and terminal302. Corrected the
expected outcome while retaining zero next DNS/admission/connections/wire, and
added a canonicalizable path-TAB case requiring protocol refusal. Preserve both
actual XML sets, not just the latest green result. Scope peak1702195200 bytes;
no OOM events. Local records: `.scratch/P-049-root-validation-{2,3}/`.

The unchanged ordinary production checksum device method passed API26 and36,
x86_64, one method each, no failures/errors/skips. Actual resource peaks were
4162437120 and5290553344 bytes with no OOM. These measure the classifier/digest,
not new connector/redirect Android runtime, complete native traffic or Tor.
Records: `.scratch/P-049-root-1/api26/` and `api36/`.

Fresh-context Astra/high `/root/onion_foundation_implementation_review` returned
**APPROVE** for the completed15-file unexposed foundation gate, diff SHA256
`255018b2627aba991978ec89bd50a278a93ae02efac56753726f089edfb48e8e`.
Actual [report](../../verification/P-049-foundation-review/report.md) and
[manifest](../../verification/P-049-foundation-review/manifest.json) preserve the
verdict, scope and inspected evidence. No bounded-gate blockers/missing checks;
no full-feature exposure/integration approval. Its optional endpoint-hardening
note is a concrete composition requirement: explicit identity callers must never
pass null, unresolved or nonlocal broker endpoints. Full viewer/renderer/archive,
real Tor/TLS, special-suffix observations and complete fresh review remain required.


After the separate I2P observation, a clean ordinary wrapper build passed294 JVM
methods, debug/test/unsigned-release assembly and lint. Actual DEX definitions,
resources and manifests for all three APKs exclude I2P/scanner/hidden-route diagnostic
packages, `net.i2p` classes and offline/local-startup assets; the production
Application/manifest is restored. Local receipts:
`.scratch/P-049-normal-root-1/normal-apk-exclusion.json`, build/test/resource records.
This artifact check prevents an opt-in diagnostic overlay from being mistaken for
an ordinary APK. Unsigned release assembly is validation only; no signing, version
bump, publication or distribution occurred.


### Next ownership stage: snapshot lifetime before renderer replacement

`WebViewExportActivity.importWebView` closes and parses an owned copy, then adds its
file to an Activity-owned list. `WebActivity` stores the current path/index in its
fields. Base `onDestroy` deletes that list after renderer destruction. Consequently
configuration recreation loses both ownership/index and display authority; merely
saving the path would wrongly treat process-death restoration as owned authority.
Changing the proxy under that live WebView would also leave native traffic active.

Select a process-local snapshot session with no Activity/View references. It owns
only exact files adopted beneath a dedicated private owned directory, immutable
metadata and current/retired snapshot entries. A reader lease covers every snapshot
loaded by its renderer until that renderer is destroyed. Releasing a renderer keeps
the current session snapshot; replacing a snapshot retires old bytes only after its
readers release; explicit session close prevents new readers and waits for all
outstanding leases. Failed file cleanup stays owned and observable for retry; do
not discard references or touch a caller-selected source/other private file.

First implement the pure ownership component and meaningful actual-file lifecycle
checks, staged independently before Activity wiring. Validate strict owned-child
paths/symlinks, replacement with active readers, session-close before reader-close,
duplicate/late release, failed cleanup/retry and unrelated-file preservation.
Then integrate import adoption, nonconfiguration handoff and renderer reader leases;
cancel in-flight transfer jobs rather than retaining an Activity or provider worker.
Process-death startup cleanup will use a new dedicated namespace and touch only
abandoned owned staging after proving no surviving producer/reader; no old arbitrary
cache files or saved library data are cleanup candidates. Process-death state offers
import again and no automatic display/visit.

This is the first part of the already approved archive contract, not its completion.
The later differently-routed child requires renderer block/stop/destroy before
lease release, clear completion and current one-use authorization, plus local
reconstruction and all refusal/recreation tests. No legacy viewer behavior is changed
until that composition can preserve B-4 and the existing native leases/consents.

### Archive and native-runtime composition choices before wiring

The import implementer traced a cancellation-to-UI race: adopting B into the
retained A session on the provider worker would replace current metadata before
UI acceptance, allowing cancelled B to reappear after recreation. Choose one
candidate owner per import, with a one-use ready result and UI commit. The last
committed owner remains unchanged until acceptance; every file actually touched
by a renderer retains its reader lease until that renderer is destroyed. Producer
stages remain owned until blocked provider and parser streams actually unwind.
Work uses application context and weak transient UI dispatch, not retained Activity
closures. Export retains its existing independent semantics.

Bound temporary ownership process-wide to 16 candidate/committed/retired/failed-
cleanup owners. This is an internal admission ceiling, not a kept-library quota;
never evict live files or forget cleanup failures to admit another import. Use
one bounded preparation slot and one coalesced cleanup slot, separate from the
existing single provider worker. A blocked deletion must not consume preparation
capacity; blocked work retains its slot and cannot spawn replacements. Logical
UI retirement happens immediately, filesystem work stays off main. Canonical
private staging uses a versioned dedicated namespace, generated incarnation and
session names, and an incarnation lock held for the process lifetime. Main-process
startup may clean only narrowly recognized abandoned entries after an exclusive
old-incarnation lock proves no live owner. Busy/ambiguous locks, symlinks, unknown
entries and unrelated caches/sources/library data remain untouched. Actual API26/36
locking/NIO, bounded enumeration and failure tests are required before exposure.

The native-runtime implementer found that a READY poll can replace Tor's selected
client/endpoint without a new controller generation. Capture one immutable ready
transport authority and compare controller, freshness, generation, endpoint and
exact client; tolerate refreshed READY snapshots of the same transport. Keep the
existing coordinator as the sole WebView member/proxy-operation authority. A
package-private broker-lifetime helper owns one bounded runtime incarnation and
no second member map. Replacement requires both actual broker termination and
successful proxy drain after all old WebViews are destroyed. Failed clear stays
quarantined; false termination retains blocked connectors and refuses replacement.
Callbacks and read-only availability observations cannot authorize navigation or
queued replacement. Prepare/retire work is bounded and off main. All production
viewer callers migrate together before exposure.

Meaningful checks cover candidate-ready-before-UI cancellation/recreation, exact
committed bytes/index and source preservation, blocked producer/cleanup ownership,
nonconfiguration handoff versus saved-state import-again, abandoned/live/unknown
namespace refusal, same-transport refresh versus replaced transport, compatible
cohorts, late factory results, blocked connector retirement, failed clear and stale
grants. These components remain unexposed until full viewer/renderer/entry routing
and approved archive suspension can preserve the existing contracts.

### Actual unexposed snapshot-owner checks (2026-10-09)

Published `ArchiveSnapshotSession` and19 actual-file JVM regressions, with no
Activity or renderer caller migration. The scoped ordinary wrapper run passed313
JVM tests, debug/test assembly and lint, zero failures/errors/skips. Two focused
file-ownership instrumentation methods passed on API26 and36/x86_64, two methods
each with zero failures/errors/skips, using the same production helper in a separate
scratch-only no-INTERNET diagnostic package/plain Application. They establish
canonical cache/NIO nonnull identity, exact bytes retained across readers and
replacement, symlink/borrowed-file refusal and owned cleanup; no UI, recreation,
process-death cleanup, route suspension or onion visit claim follows.

The first attempt mistakenly launched the broad regular suite due to ineffective
environment selection and was deliberately stopped (143), with logs preserved.
Its leftover installed app caused the next corrected exact-method attempt to fail
installation without XML. The separate diagnostic package preserved existing pURL
data. The API26 diagnostic boot's ADB transport stalled; one reconnect of that
same live transport allowed the original guarded run to finish, without changing
its limits/deadline. Actual peaks4044472320/API26 and4811522048/API36 bytes, no OOM.
Owned emulators stopped. Local full logs/results/source identities and scratch
profile differences: `.scratch/P-049-archive-owner-root-1/`. Clean ordinary artifact
restoration completed in `.scratch/P-049-archive-owner-normal-1/`:313 JVM tests
passed with zero failures/errors/skips, debug/test/unsigned-release assembly and
lint passed, peak3120447488 bytes with no OOM events. Actual manifests and DEX
definitions of all three APKs exclude the diagnostic overlays/classes/assets and
restore production Application/package configuration. Independent
implementation review and Activity/namespace/runtime integration remain pending.

### Unexposed runtime and namespace composition checks (2026-10-09)

Published the staged `NativeRouteRuntime`, coordinator/broker/controller composition,
immutable Tor ReadyRoute authority, namespace and bounded owner registry, plus their
focused regressions. Production viewer callers have not migrated. The first check
failed compilation because a test used a compound `var` declaration; split the two
declarations without changing assertions. Preserve both run records. The corrected
ordinary wrapper check passed369 JVM tests, zero failures/errors/skips, debug/test
assembly and lint, peak1337110528 bytes with no OOM events. Results:
`.scratch/P-049-composition-foundations-checks-2/`; failed compiler evidence:
`.scratch/P-049-composition-foundations-checks-1/`.

Actual namespace identity/FileLock and fixed-worker ownership instrumentation is
next; it is separate from full UI/renderer/configuration/route acceptance. The first
scratch namespace attempt omitted required manifest files and was deliberately
stopped143 before valid instrumentation; record `.scratch/local-test-cK41wQbw`.
No runtime pass is inferred. A corrected separate no-INTERNET/plain Application
package preserves existing app data. Full viewer wiring and fresh independent
implementation review remain pending; these helper checks do not complete P-049.

The corrected namespace profile passed its exact two methods on API36 and API26,
zero failures/errors/skips. Actual no-INTERNET/plain Application APK manifests,
source/profile identities, XML and complete run logs are saved under
`.scratch/P-049-archive-namespace-checks-1/api36/` and `api26/`. Unix durable
file identity, exclusive live lock, controlled old-lock abandonment cleanup,
symlink/substituted source preservation, real bounded workers, blocked cleanup
with independent preparation and reader retention were exercised. The controlled
lock close is not an OS process-death experiment. Actual peaks5371920384/API36
and4852551680/API26 bytes, zero OOM events; API36 had1312 soft high-watermark
events, with the existing cap enforced. Both owned emulators stopped. No UI,
renderer/configuration recreation, Tor or full offline claim follows.

### Selected coupled viewer integration plan (2026-10-09, before coding)

Entry tracing confirms public WebActivity is both browser and archive importer;
WebViewExportActivity owns the one provider worker, and non-exported
ArchiveOnlineActivity is the confirmed child. TorActivity currently starts Tor
before WebActivity's entry mode is enforced. The renderer's final request state
cannot be reused after retirement. A worker replacing current archive metadata
before UI acceptance would lose committed A when candidate B is canceled.

Select one private renderer aggregate inside WebActivity, with fresh matcher,
request scope, redirect handoffs/cookie notices, inspector and immutable route
authority per WebView. Central retirement revokes generation/actions, blocks and
destroys that exact renderer before releasing its readers/native member. A failed
destroy keeps ownership and prevents speculative replacement. Avoid reopening
closed request state or callback access to a replacement WebView. Keep existing
consent/debugger/body/retained-response controls and local snapshot B-4 settings.

Use one process-local owner registry, initialized once off main through the
existing bounded worker after positive main-process identification. Candidate
imports keep actual producer ownership until streams unwind, attach the reader
before local load, and commit immutable metadata only on current UI acceptance.
Retain only Committed through custom nonconfiguration handoff; no paths/jobs/
providers/callbacks/confirmation authority survive process death. Retire finished
owners asynchronously without deleting exported library or provider files.

Local archive import/display/reconstruction and canceled/unconfirmed/invalid
entry never bootstrap Tor or acquire an online route. Every online Direct/Tor
renderer migrates together to the new coordinator API, exact ReadyRoute client
and per-hop preconnection Admission/HopGuard. No mixed legacy-null Direct bypass
is exposed. Retry prepares only; explicit Load owns a fresh GET. Direct external
Custom Tabs remain available only for ordinary destinations. Scoped onion HTTP
XML must preserve ordinary cleartext and normal certificate/hostname validation.

Different-route child Open is a current one-use operation: suspend/destroy parent,
release only after destruction, require actual proxy-clear and broker-stop drain,
and refuse unrelated-owner conflict. Cancellation/pause/recreation/failure removes
the pending operation; local reconstruction never steals another route or waits
for Tor. Preserve the exact selected transport across Activity launch using a
narrow bounded16, one-use30-second monotonic receipt in ArchiveOnlineActivity,
holding only destination/policy/ReadyRoute. Primitive endpoint/generation extras
cannot detect same-generation replaced client. The receipt expires/refuses only,
never launches; absent/stale initial authority has no fallback/replay. Ordinary
child recreation preserves fixed route/address but requires explicit fresh Load.

Ordered implementation: reusable renderer/teardown; candidate import and retained
owner; initialized entry/bootstrap gate; all-viewer lease and redirect/form/script
gates; current archive confirmation/suspension/receipt/local recovery; entry
classification and domain-scoped HTTP; localized controls and actual UI checks.
The complete causal/options/risk analysis and source identities are in ignored
`.scratch/P-049-viewer-composition-1/`. No new product amendment is proposed.

Meaningful device gates cover actual two-viewer cohorts/conflicts, destroy before
release, stale callbacks/transport, Retry without replay, consented forms and
redirect/body/cookie preservation, A/B cancellation, exact retained bytes/index
after recreation, lost process authority/import again, parent suspension and local
recovery while child owns another route, canceled/stale Open with zero sends,
unsupported/hung/failed proxy behavior, and scoped HTTP/normal TLS on API26/36.
Real embedded Tor onion delivery/TLS and special-suffix transport observations
remain separate required evidence. Builds/helpers do not establish those claims.

For the real-native fixture, inspected pinned jtorctl supports explicit
NEW:ED25519-V3 ADD_ONION with DiscardPK and without Detach, returning onionAddress,
plus DEL_ONION. Select one isolated opt-in test with owned loopback synthetic HTTP
and exact-SAN self-signed TLS origins, borrowing the exact authenticated production
TorService connection without closing it/changing event subscription/lifetime.
Use real ReadyRoute client and native broker for generated v3 HTTP exact-byte
delivery, and require an actual certificate rejection plus positive TLS-attempt
counter and zero HTTP for the negative TLS cell. This cannot prove trusted HTTPS
success or renderer-native TLS. No test CA/pin or ordinary cleartext widening.

Keep one bounded control worker/no replacement ADD, finite origin workers/sockets,
one300-second total test budget including cleanup, and existing production five-
second native handshake bound. Unknown ADD outcome/failed DEL/worker timeout fails
the fixture and relies on the isolated test-owned process/emulator exit; never
delete unrelated services or close the borrowed service connection to rescue it.
Separate cold outcome from explicitly warmed descriptor setup; no failed cold
action is replayed as viewer navigation. Exact source/API/causal/risk/test analysis:
`.scratch/P-049-native-onion-fixture-1/`. Implementer prepares source only; root
runs the network cell after actual viewer/scoped-HTTP integration and records
remaining TLS/DNS/Safe Browsing/UDP gaps. No real-native result exists yet.


### Coupled source correction: archive raw authority and HTTP baseline

Implementation correction found that ArchiveDocument.destination validated URI
shape before HttpUrl canonicalization but did not use the shared raw-host
classifier. Percent-encoded host labels or Unicode special suffixes could become
a canonical onion Link before the selection controller saw them. Admission only
on the resulting Link cannot recover this ambiguity. Correct this at the original
Content-Location/base/anchor authority, before canonicalization. Absolute and
scheme-relative authorities must pass ViewerDestination; ordinary relative paths
inherit only an already admitted base. Preserve ordinary IDN/path/query/fragment
resolution and valid onion/I2P local indexing; unsupported I2P capability refusal
still belongs to the explicit visit controller, not local storage or parsing.
Reject INVALID raw authority and any material classifier/canonical-host mismatch.
Compare this with storing original unresolved links (which would complicate fixed
exact destination confirmation and base semantics); use the shared validation
seam instead of duplicating a classifier or trusting normalized input alone.

Ordered correction: stage the narrow ArchiveDocument change and meaningful JVM
regressions for absolute/scheme-relative raw host aliases, invalid base/origin,
valid onion, locally indexed I2P, ordinary IDN and encoded path/query preservation;
then publish with the coupled UI packet and run those plus the existing full
ArchiveDocument suite. No limits, archive display policy, route semantics or SPEC
content change is selected. UI implementer owns these two extra source/test paths.

Ordinary cleartext policy is separately characterized on the unchanged exact
API26/API36 manifest through an opt-in no-network policy-read device method.
The scoped XML and native/viewer tests must retain those measured ordinary defaults,
requiring an explicit baseline argument instead of assuming API26 equals API36.
Baseline method/profile source receipts are in
`.scratch/P-049-cleartext-baseline-checks-1/`; no passing result is assumed before receipt.


Unchanged-policy baseline measured: exact opt-in method passed API36 (ordinary
base/each fixed host false) and API26 (ordinary base/each fixed host true), one
fresh test per cell with no failure/error/skip. Actual manifests/APK hashes and
complete run/XML/Logcat receipts are retained under
`.scratch/P-049-cleartext-baseline-checks-1/{api26,api36}/`. These separated no-INTERNET
plain-Application packages retain target/min SDK and contain no explicit NSC or
cleartext flag. API36 peak5369446400/high666/OOM0; API26 peak4360450048/high0/OOM0.
Both emulators stopped. The differing defaults require domain-only onion XML;
a hardcoded false base-config would change API26 ordinary behavior. Tests of the
integrated XML must use baseline=true on API26 and false on API36. This records
policy reads, not actual wire traffic or a complete viewer acceptance pass.


### Remaining actual entry/render evidence, selected before test extension

The frozen native fixture proves real embedded-Tor adapter/broker bytes and strict
TLS rejection but deliberately never navigates its blocked WebView. Controlled
viewer fixtures are separate. Add an actual WebActivity stage against that same
owned v3 service after its existing native transport observations: emit one fixed
HTML title/body, retain exact wire assertions, launch with ordinary global Tor off,
observe exact Open/Cancel destination confirmation and zero owned-origin request
before Open, then explicitly Open and require the actual contained viewer's fixed
Tor lease/current ReadyRoute and rendered fixed title plus owned request receipt.
Destroy/finish the actual Activity before releasing manual cohort ownership, and
restore preferences/test lifecycle state. Keep the same one service, origin bounds,
ordinary TLS/no trusted CA, original overall300s and work/cleanup budgets, borrowed
control ownership and mandatory host teardown. No timeout extension or third-party
site is authorized. Failures retain exact stage; a renderer title without actual
owned request/current route does not pass. Native test implementer stages the full
corrected source/report/manifest; root publishes only after any current build ends.

Separately add a real UI cancellation method with global Tor off and no running
native service: actual supported onion entry shows confirmation; Cancel finishes
without service bootstrap, destination request or preference change. Use the same
bounded Activity action and existing local fixtures, with isolated-profile marker.
No fake pass replaces a missing provider or native-viewer result. These are missing
acceptance checks, not a production capability/SPEC expansion. Root continues to
own all build/device admission and independent implementation review.


Minimum-API provider evidence must follow the actual capability rather than an
assumed positive proxy cell. Add one actual-provider admission discriminator:
measure current provider/PROXY_OVERRIDE on the exact SDK; with support require the
real fixed lease and exact local origin render, without support require the actual
visible proxy refusal and zero origin requests/no fallback. Use production backend,
not injected unsupported fixture. This tests both branches of the approved contract
and emits fixed capability metadata; no assumption skip or positive-routing claim
from the unsupported branch. API26 can combine it with local archive/cancel/scoped
policy checks; native positive methods remain separately unavailable when unsupported.

### First coupled actual API36 runtime: failed, reassessment required

Exact17 selected methods ran:12 passed,5 failed, zero errors/skips. Full first
receipt `.scratch/P-049-viewer-runtime-root-1/api36-failed/` preserves XML/cases,
actual manifests/APK hashes/provider, run/resource logs and cleanup. Owned emulator
stopped; peak5369425920 bytes, high145, max/OOM0, minimum3050MiB. Actual provider
com.google.android.webview153.0.8010.36. This is a failed gate, not full acceptance.
Failures: Direct/Tor cohort tests act on a destroyed first Activity; held proxy
callback timeout visibility; same-port generation Retry recovery; confirmed
archive child fresh GET. Do not repeat unchanged or alter deadlines/contract.

Readonly caller tracing found AndroidX test-core1.7.0 startActivity forces
NEW_TASK|CLEAR_TASK; second ActivityScenario launch destroys the first same-task
viewer before conflict admission. This is a test ownership defect, not evidence
of production lease stealing. The Direct hung test demands the Tor-form resource
instead of the mapped Direct failure; its exception leaves the owned fake apply
held, preventing honest cleanup. These require fixture ownership correction,
retaining two live actual renderers, all conflict/zero-send assertions and actual
drain verification. Alternatives and exact source/log evidence are being recorded.

Separately, invalidation clears renderer/webView, while Retry calls refresh without
reconstructing a renderer; refresh returns when renderer is null, and Load requires
route readiness. The actual same-port test viewer remains alive/resumed yet cannot
reach explicit Load. This is a reachable production recovery hypothesis requiring
state/ownership analysis and a discriminator; no automatic navigation or request
replay may be added. Confirmed-child no-GET failure remains under investigation.
Root selected separate implementer causal reassessments, no extra pre-review agent.
No source correction is published until the revised plan identifies exact preserved
states, ownership and meaningful checks. SPEC remains unchanged.

### Revised focused correction plan before implementation

Retain the coupled renderer/runtime ownership approach and first failed receipts.
Select test-only MULTIPLE_TASK intents for cohort launches, verifying actual two
live distinct task/Activity/WebView owners and unchanged same-process membership;
AndroidX's forced CLEAR_TASK then cannot invalidate the fixture's premise. Keep
all shared identity, conflict/no-send, survivor fresh-GET and destruction checks.
Correct the exact hung Direct panel expectation to its existing localized mapping;
release only the fixture-owned held callback in finally before genuine drain
verification. Attempt all exact scenario cleanup and preserve failures. Do not
change production timeout, coordinator drain, unsupported-provider or route policy.

For real retired-renderer recovery, prepare a fresh aggregate only through current
explicit Retry (and any already-authorized resume preparation), after successful
old destruction; retain blocked old broker/proxy barriers until confirmed drain.
Do not reopen retired scope/matcher/handoffs or set startup navigation pending.
Retry must expose explicit Load with unchanged traffic; only a later Load sends.
Alternatives of showing Load before routing is ready, retaining the retired
WebView, or auto-replaying initial navigation violate preserved ownership/consent.
The existing same-port discriminator must capture state before/after Retry and
prove old lease/callback refusal, new exact transport, zero Retry sends and one
fresh explicit GET, within the unchanged bounds.

Child no-GET trace reaches actual request processing. Its synthetic application
interceptor expects a fragment-stripped HttpUrl, though application Request URLs
retain fragment metadata; wire request targets exclude it later. Record actual
synthetic metadata/failure before asserting exact full URL/method/body, and supply
an explicit Content-Type header matching the HTML response. Retain exact one-GET,
render, parent destroy/retention/local recovery and no-native-readiness claims.
Do not change production URL/fragment or response conversion to fit a fixture.

A separate source path conflates untouched initial navigation with current explicit
Load waiting for a lease. On ArchiveOnlineActivity recreation the startup grant is
consumed, so the old unconditional pending check can reject a later explicit Load.
Distinguish untouched startup authority from current human Load continuation using
existing explicit-wait/navigation state; preserve pause/failure cancellation, exact
fixed route/client, no history restore and no startup replay. Add an actual child
recreation regression: no automatic GET; explicit preparation still zero; current
Load exactly one new GET on its fixed route, with normal parent local retention.

Stage guarded scratch changes separately for production recovery and fixture/test
ownership. Root correction check precedes publication. Focused runtime discriminators
then complete the targeted API36/API26 matrix and separate real-native onion gate.
No test deletion, timeout widening, reduced assertion or SPEC change is selected.

### Minimum API local/provider gate and guarded recovery publication

Original coupled source exact7 selected API26 methods passed, zero failures/errors/
skips, actual provider unsupported branch/local recovery and unchanged ordinary HTTP
baseline=true. Full receipt `.scratch/P-049-viewer-runtime-root-1/api26-passed/`
from local-test-810CjaS0; peak4585549824 bytes, all memory events0, minimum3961MiB,
owned emulator stopped. This is local/entry/refusal evidence, not positive native
browsing support or all API36 method coverage on the old provider.

Root checked and published the staged three-hunk WebActivity-only recovery change,
old cb12c1a6 to new14697811, against the revised causal plan. Exact packet and root
receipt P049-viewer-recovery-correction-1/P049-viewer-root-1/recovery-publication.json.
No test-source correction is published yet; old failed packets remain. Native
fixture source/profile stayed unchanged; its original guard manifest is preserved
before updating exactly this one changed production source guard. Actual isolated
API36 native-owned-onion cell selected next; no result is claimed before terminal
fresh XML and owned service/process/package cleanup. Corrected18-method coupled
runtime matrix remains required separately after test publication.

### Remaining trusted HTTPS positive gate selected before preparation

Owned native fixture actual API36 method passed16.875s and complete receipt16939ms:
cold/native warmed exact HTTP, untrusted TLS certificate refusal with positive TLS
attempt/zero HTTP, wrong-network preconnect refusal, actual Cancel/no new sends,
confirmed warmed viewer render/current fixed Tor lease and destroy-before-release,
owned onion deletion/resources stopped. Original profile exit1 reflects its host
XML-wrapper parser; original receipt stays failed. Saved actual XML, complete logs,
APK identities and terminal host cleanup remain under P049-native-onion-runtime-1.
Post-export correction uses the saved pre-invocation argument timestamp and the
actual testsuites/single-testsuite/single-method schema, not a network repeat or
an inferred runtime success. Build-only earlier numeric-resource admission failure
and both original checkers/manifests remain preserved. Final independent review
must verify these scoped observations and corrected host checks.

A trusted HTTPS success is still required: self-signed rejection is not positive
TLS interoperability. Official DuckDuckGo help at
https://duckduckgo.com/duckduckgo-help-pages/privacy/no-tracking (retrieved2026-10-09)
links its public v3 service
https://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion/.
Select a bounded opt-in positive fixture against that publicly advertised endpoint,
using a fresh isolated app, real controller/current exact ReadyRoute and fixed native
broker. Keep normal trust/hostname validation; no test CA/pin/default trust changes.
Separate production intercepted HTTPS and broker-carried native TLS observations;
verify actual viewer completion on a bounded public resource without cookies/login,
scripts or Safe Browsing. A remote outage/changed redirect/certificate is a failed
or unavailable observation, never a skip or reason to disable validation. Keep one
finite common deadline/one control/lifecycle owner/no automatic visit replay, and
existing production handshake limits. Exact resource/body bounds and reachable
assertions will be frozen in the implementer's analysis before any source proposal.
Do not broaden to arbitrary public sites or claim DNS/Safe Browsing/UDP containment.

### Corrected coupled API36 run: second runtime reassessment

The exact18-method run (local-test-0jt5U4Yi) completed with14 passes,4 failures,
zero errors/skips. Debug/test assembly, current JVM task and lint passed before
the emulator. Full failed run/XML/provider/APK identities are preserved under
P049-viewer-runtime-root-2/api36-corrected before any new build. Peak5369769984
bytes, high2496, max/OOM0, minimum3844MiB; owned emulator stopped. Earlier17-method
failed evidence and minimum-API7-method evidence are retained separately.

Same-port generation Retry now passes its no-replay discriminator. The remaining
failures are both cohort survivor foreground checks, parent ActivityScenario
recreation with its actual child foreground, and the new visible Reload assertion
during child route acquisition. They are not treated as successful runtime checks.
The repeated foreground failures contradict the fixture's assumption that injected
RESUMED state is equivalent to Android task/window foreground ownership. Reassess
the task/ActivityScenario boundary and compare real own-task foreground operations
and lifecycle transitions before changing source or rerunning. Separately trace
Reload through the user's Advanced disclosure instead of invoking hidden controls.
Implementers own bounded causal reassessments before proposing any corrections;
no deadline widening, assertion removal, test skip or SPEC weakening is selected.

The native export-schema correction also passed21 offline synthetic admission
counterexamples: original singleton wrapper and plain suite accepted; stale/duplicate
results, root/child bad or absent counters, skipped/failed/error/wrong method,
post-receipt fatal, duplicate/missing cleanup receipt and elapsed deadline rejected.
These are host-classifier checks, not a repeat of native network verification.

### Trusted HTTPS fixture implementation choice

Root read the frozen trusted-HTTPS implementer analysis and selects its option C
with precise limits: use the unchanged production viewer, plus separate strictly
bounded adapter GET and broker-carried stock TLS/HEAD observations, against the
official advertised onion's exact /robots.txt. Do not add production admission or
stream-cap test seams merely to execute this compatibility check. The adapter's
65536-byte/strict-UTF8/200/text/plain check and native16384-byte header limit apply
only to those diagnostic transactions. The subsequent actual viewer has a finite
common time/process resource guard and real rendered-text/current-route/URL/UI
assertions; it has no new wire-byte cap or stricter-than-product redirect policy.

This is an observation of normal trusted HTTPS interoperability, not an adversarial
remote content isolation or sole-destination enforcement proof. A changed remote
response, redirect, certificate, oversized preflight or render failure fails the
cell and is preserved; no alternate public endpoint, trust bypass, retry, automatic
replay or product guard weakening is selected. A preflight cannot guarantee the
later response. No account/query/private content or ordinary cookie input is used;
scripts/images/Safe Browsing are off in the fresh isolated diagnostic profile.
Keep existing route/workload admission, normal TLS and actual destruction/drain
requirements. Stage only the opt-in test/profile in scratch after this selection;
root owns publication and the one resource-guarded API36 runtime attempt.

### Selected second fixture correction before source

Root read both frozen second reassessments and selects test-only corrections,
with no additional production change. For separate-task cohorts, select the exact
existing owner AppTask by captured task ID and move it to front; observe exact
candidate destruction before Scenario.close. Require actual window focus, unchanged
owner/renderer/cohort, current lease and the original-route survivor GET. Missing
tasks or denied foreground selection fail; do not substitute a new Activity.

For archive parent recreation, select ordinary child-started REORDER_TO_FRONT of
the same existing parent, verify exact identity/task and child renderer/member
still owned while paused, then use the framework Scenario.recreate on the actually
foreground parent. This tests recreation while another route remains owned;
it does not claim background-parent framework recreation. Keep custom snapshot
identity/bytes, unchanged controller generation, no lease stealing/child GET and
explicit local recovery before and after actual child destruction. This simpler
supported Scenario flow meets the contract without another replacement observer.

For child Reload, recreate with zero autoload, await current readiness and click
visible enabled Load for one fresh page. After that page enables Reload, retire a
later generation, Retry while holding one real delegated apply completion, open
actual Advanced and require shown/enabled Reload. Click it with zero sends while
held, then release only that completion and require exactly one further fresh GET
on the exact current fixed transport. The recreated child still has no startup
Grant, so this remains a discriminator for startup versus current explicit wait.
All18 methods, previous assertions and unchanged deadlines remain selected. New
staged packet preserves old source/evidence and the EOF fixture correction; root
checks publication before the one serialized corrected coupled runtime attempt.

### Selected preservation batch before preparation

Root read the preservation implementer plan (manifest7fd0c8f1): select its exact26
unchanged method identities on API36 as one grouped opt-in batch. Keep production
App/NSC and actual native backend in the isolated .onionpreserve package; all owned
network collectors are HTTPS, so no ordinary-cleartext or test-CA overlay is added
to the app. Existing narrowly pinned fixture trust seams remain documented.
The checks distinguish actual form/redirect/inspector wire observations from
terminal-interceptor debugger/JavaScript and minted-response lifecycle evidence.
Require fresh XML exact26 identities/no missing or skipped cases, actual provider/
APK identity, existing resource caps and finite10-minute connected outer ceiling.
Retain original method bounds; the outer ceiling does not make an idle-blocked
inner UI poll bounded. Root owns one serialized run after current composition
checks; preparation can proceed in scratch without editing old methods.

Four controlled-Tor native preservation methods remain required separately. Their
per-method fake-controller replacement conflicts with the process-bound coordinator,
and the old outage method observes a renderer now legitimately destroyed at
generation retirement. Source-level fixture alignment must be analyzed before
any test edits. Do not relax production exact-token/broker lifetime requirements,
discard those negatives or infer their pass from Direct/synthetic-SOCKS methods.
Minimum-API unsupported-provider boundaries remain the exact local/refusal checks;
this positive network batch makes no API26 provider-support claim.

### Third coupled result and contradictory emulator UI evidence

Packet6 guarded publication preserved production14697811 and helper27b9f9, exact18/
7 selectors and runner hashes. API36 local-test-fSIyRjrH again reports18 methods,
14 passes/4 failures, zero errors/skips. Full failed run/XML/APK/provider artifacts
are saved in P049-viewer-runtime-root-3/api36-tests6. Peak5369978880 bytes,
high1558/max/OOM0, minimum3329MiB; owned emulator stopped. No new source correction
or blind rerun is selected from this result.

Root then inspected the saved final screenshots and found System UI's not-responding
dialog in this run, and launcher/System UI dialogs in prior local-test-0jt5U4Yi.
The final window dumps confirm these system-owned ANR windows even though dumpsys
activity lastanr reports no ANR. Root had missed the screenshots when attributing
all previous failures to fixture prerequisites; that attribution was incomplete.
The original local-test-ZHePGXJU final screenshot has no such dialog.

Readonly chronology finds current SystemUI service ANR09:07:39/report09:07:48,
before viewer process09:08:34/WebView09:08:41. The prior corrected run similarly
has SystemUI ANR08:41:44/launcher08:41:57 before viewer08:42:34. Startup health
admitted each emulator before the service failure matured. Thus repeated lack of
window focus is contaminated by a current-boot system failure; it is not evidence
that the later test task transitions caused that ANR. Other failed prerequisites
still need discriminating healthy-environment evidence, not blanket exoneration.

All3 profiles retained a1600x720 wm override on physical720x1600; unchanged override
alone cannot explain differing outcomes. GPU auto actually selected software
SWANGLE/SwiftShader and Lavapipe/llvmpipe, and guest RAM rose2048->2560MiB. No hardware
rendering claim applies. Guest ANR CPU/IO/reclaim pressure plus high events make
resource saturation plausible, not uniquely proved. Stop viewer fixture patching
and dependent runtime gates for a bounded environment causal/options reassessment.
Preserve existing AVD/settings/source, avoid guard bypass/forced software/global
tuning and do not classify a healthy startup snapshot as healthy test generation.

### Selected environment discriminator before preparation

Root read the frozen environment reassessment (report7160c37e) and selects its
existing-AVD boot-only alternative first, to isolate late boot from connected
Gradle/install CPU overlap while retaining the exact provider/userdata/viewport.
Prepare one scratch-only guarded profile and offline health counterexamples.
No build, app install, instrumentation or pURL launch occurs during this cell;
no wipe, new image, settings/service alteration, Vulkan/GPU override or raised
resource cap is selected. Preserve the original AVD/config/data; prefer documented
read-only ephemeral boot if supported by the installed emulator, otherwise stop
preparation for the missing preservation seam rather than guess its semantics.

Use the same auto renderer,2cores/requested2048MiB, high5G/max6G/swap512MiB/CPU300%
and repository lock/preflight/owned process cleanup. Positively record actual
renderer/guest floor and exact boot identity. A finite120-second post-boot
observation requires continuous30-second responsive ordinary launcher/input/window
health plus current-boot event/system logs free of service/input ANRs or ANR
surfaces. Check current-boot logs through the terminal window, not only lastanr;
critical missing/truncated evidence fails. Collect scoped CPU/memory/pressure
samples to distinguish hypotheses; a boot-only pass does not establish causality
or product acceptance. First service ANR or absent clean window stops the cell
and dependent viewer/HTTPS checks. No full18 rerun follows automatically.

### First boot-only discriminator: incomplete, no app acceptance

Root inspected the frozen scratch profile (manifest ae56798d) and executed one
ordinary-user guarded cell, session16766, evidence P-049-boot-only-run-6xihyvs8.
The installed KVM preflight was positive. No Gradle/build/install/instrumentation
or pURL launch occurred. The first successful early shell capture returned uptime
and a blank line without the required boot UUID; return code0 and empty stderr do
not establish access denial. The diagnostic stopped on unknown identity schema,
before the selected post-boot health window. It neither reproduces nor clears the
prior SystemUI ANR hypothesis. No dependent viewer/HTTPS test is selected from it.

Subsequent bounded read-only inspection found the fixture's remote-shell quoting
defect: separate `adb shell sh -c` arguments did not quote the script for the
remote shell. The inner shell ran bare `cat`, while the outer shell emitted uptime
and the not-yet-set boot property. This explains the recorded stdout without
claiming a kernel permission problem. Do not reinterpret that early stop as a
system boot failure or rerun the old profile with only its identity check relaxed.

Read-only/no-snapshot execution preserved the three base QCOW2 inode/apparent-size
observations and small config hashes, but their modification times and allocated
blocks changed. The required ephemeral userdata descriptor was not observed.
Therefore the selected narrow preservation gate failed; no whole-file equality,
guest data loss or trustworthy discard semantics are inferred from metadata alone.
Do not reset metadata, hash multi-GiB images, wipe the old AVD or rerun this profile
to force a positive result. Scratch-only causal reassessment is the next step.

Original cleanup recorded emulator exit (-6), a remaining owned descendant and
unavailable terminal screenshot. A separate root post-scope /proc observation now
finds no members of owned emulator session635293. Preserve both observations;
later retirement does not convert the failed in-profile cleanup or health to pass.
Actual auto graphics selected Lavapipe/SWANGLE with SwiftShader, RAM floor2560MiB.
SPEC, production source and the frozen HTTPS packet remain unchanged.

### Selected disposable-copy environment boundary before preparation

Root read the bounded failure report a7cf9308. The identity failure is a diagnostic
quoting error; four opaque temporary QCOW2 descriptors were present, but the earlier
basename test could not identify the userdata drive. Neither observation rescues
the failed base-file preservation gate. Select one independent disposable copy of
the existing AVD's mutable raw/QCOW2 files and required configuration, with its own
alias/content directory under owned scratch. Keep the installed image, existing
guest data/provider/viewport, KVM, auto graphics and all resource caps. Do not
wipe the original, download another image, tune services or change production.

Before copying, inspect bounded QCOW2 headers/backing names and small configuration
references. Every mutable backing path in the disposable graph must resolve inside
that copy; an unknown/escaping chain stops preparation. Immutable SDK system files
may remain read-only inputs. Copy is a separate finite phase before boot, with
disk-space/source-file/no-symlink admission and exact target ownership. Prefer
supported reflinks; if unavailable, record the bounded ordinary copy's IO/cache
and time cost, then recheck the unchanged positive memory floor. No copy/build
overlap with boot, full-disk hashing or global cache manipulation is selected.

Fix remote command construction offline: use individually observed simple ADB
commands or one correctly bounded constant remote-shell command; test the actual
argument-joining behavior. Boot-property absence may wait only before the finite
boot deadline; no malformed established generation may pass. Preserve original
failed packets. The revised scratch profile must still require complete boot
events, current ANR/window/input health, 120 post-boot seconds and a terminal30s
responsive launcher window; actual renderer/RAM/SDK/provider and original-file
preservation observations remain required. Root owns one serialized copied-AVD
boot-only cell after inspection. First copy/backing/health failure stops dependent
viewer/HTTPS work; no automatic same-profile or full18 rerun follows.

Preparation may proceed independently for the exact four failed composition
methods: Direct cohort, Tor cohort, different-route archive parent recovery, and
actual archive child recreation/explicit Reload. Select them through a scratch-only
Suite with exact identity/result admission, retaining their current bodies,
assertions and deadlines. This prepares the discriminator recommended by the
environment reassessment; it does not authorize execution before a healthy copied
boot. Runtime integration must preserve complete current-boot logs through terminal
checks and capture synchronized input/windows at failed prerequisites. No other
selector or automatic full18 rerun is selected by this preparation.

The first copied-AVD profile invocation (run j62d0kl6) stopped after one tiny file
copy, before emulator startup: the user scope has no `io.stat` file. The failed
receipt and unchanged protected-original observation are retained; full copy
admission is unavailable. This is another diagnostic reporting fault, not evidence
about boot health. Root selects a narrow reporting correction before another
owned copied boot: explicitly label absent `io.stat` unavailable, keep non-missing
read errors terminal, and record per-copy child resource-usage deltas. Never report
missing accounting as zero I/O or claim the configured I/O weight is verified.
All memory/CPU guards, copying/backing ownership, finite deadlines and full health
requirements remain unchanged. Preserve the previous manifest/sources and first
result; no privileged controller changes or unrelated environment tuning.

### Copied boot outcome and user-selected fresh environment

The corrected copied boot (aanvyh1j) completed independent copying and admitted
the owned userdata descriptor, but stopped on a bounded full-process diagnostic
timeout before completing its post-boot health window. The recorded provider was
factory WebView133 and physical720x1600, unlike the previous provider153/landscape
environment. Original metadata/config observations remained equal for this copied
run; this does not establish logical guest preservation in the earlier read-only
run. No pURL install or launch occurred. Terminal diagnostics were incomplete;
absence of an observed ANR is not accepted health. Preserve original failed cleanup
and later separately verified process retirement receipts.

The user explicitly selected a fresh emulator on2026-10-09. Prepare one new owned
AVD from the already installed immutable API36 Google Play x86_64 system image,
with fresh userdata and no borrowed mutable disks, snapshots or old configuration.
Use a unique scratch alias/home; preserve the existing AVD. This removes accumulated
guest state as one variable without requiring a large download. It does not remove
Google services or prove the cause of the earlier SystemUI service timeouts.
Alternatives are a different system image or a physical phone; neither is needed
before this selected finite discriminator.

Keep2cores/requested2048MiB,720x1600/280dpi, KVM, auto graphics,6144MiB admission
and5/6GiB memory/512MiB swap/300%CPU scope limits, serialized repository lock and
owned-port/device checks. Observe the actual provider, viewport, renderer and RAM
floor rather than requiring prior persisted values. Full process listing is an
optional bounded diagnostic; its timeout must not substitute for or weaken the
critical current-boot ANR/input/window checks. Require a continuous30-second
responsive launcher window within120post-boot seconds, complete current-boot logs
through terminal checks, and confirmed owned-process retirement. Missing critical
evidence fails. No pURL build/install/test accompanies the boot-only cell. A healthy
fresh boot selects the next controlled viewer check, not automatic full18 execution
or an assertion that factory WebView meets the current-provider validation cell.

### Fresh creation and bounded initialization completion

First creation8kkbxrgb stopped before boot because the manually installed emulator
had no SDK package.xml registration. Root verified actual37.2.12/build16428233
and restored only that missing local registration from the retained exact official
repository record; no binary/image or old AVD change. Empty failed setup directories
were preserved. The unchanged frozen profile then created the new AVD successfully
and ran b_j4zegl. This boot stopped at its120-second deadline, with no app installed.
Its terminal log records an initial297-system-app scan completing at guest104.665s,
then beginning empty /data/app scanning. It had not reached AMS/launcher readiness.
This is measured ongoing first-boot initialization, not a reproduced SystemUI ANR.
Peak3671027712bytes; high/max/OOM counters0. Auto still uses software rendering and
raises guest RAM to2560MiB. Old protected metadata/config remained equal and exact
owned process session retirement passed. Screenshot timed out; health is not accepted.

Reassess the120-second boot bound against that concrete cold initialization work.
Select one initialization-completion boot of this newly created AVD, preserving
its actual creation receipt/config/homes and all original failure evidence. No
recreate, copy, wipe, provider update or old guest input. Allow300seconds for boot,
then retain120post-boot seconds/final30responsive launcher and all critical capture,
generation, ANR, ownership and resource checks. Scope lifetime10minutes covers
the ordered finite phases; memory/CPU limits and capture budgets are unchanged.
This is a separately recorded completion attempt, not retrospective acceptance of
the failed cell. First failure stops it; no further boot or app run follows blindly.

Before that completion ran, the user challenged the hardware/resource explanation.
Root compared the normal tool sandbox with ordinary-user host execution: the former
hides /dev/dri, while the latter exposes both render nodes and positively reports
accelerated Intel Iris Xe/Mesa25.2.8 on DISPLAY:1. Headless auto has nevertheless
selected software rendering. Do not equate that launch choice with inadequate
laptop hardware. The failed fresh boot used only about3.4GiB and hit no memory
limits; CPU throttling was observed under the deliberate300%quota.

Replace the unexecuted auto-completion selection with the already documented Intel
profile: explicit GPU host, process-local ANDROID_EMULATOR_FEATURES=-Vulkan and
the three NVIDIA offload variables removed. Preserve the unexecuted auto packet.
Keep exact fresh-AVD ownership/receipt,300s boot/120s observation/final30s health,
all memory/CPU/capture guards and cleanup. Actual emulator logs must positively show
Intel GLES and Vulkan disabled; software/unknown rendering fails this selected cell.
No driver, power, global environment, root or resource-limit changes are selected.
Host proof is retained at P049-fresh-intel-host-admission-1. This fixes the selected
launch profile; it does not yet prove emulator stability or the prior ANR cause.

The Intel completion zu91wyqg confirmed actual Intel GLES and Vulkan disabled, but
the checker stopped on exact `adb: device offline`/rc1 from lastanr at uptime23.64s.
Subsequent terminal log capture worked and records AMS ready22.491s and screen
enabled24.268s; there was no completed sys.boot_completed admission or sustained
health window. All earlier failures remain failures. Exact owned-session retirement
and old protected metadata equality passed. Startup speed is confounded by both
renderer and previous initialization state; do not attribute the difference solely
to GPU or infer app acceptance.

Reassess startup versus established UI semantics before another cell: the current
checker demanded WindowManager/Input/lastanr services and stable ADB before boot
completion. Select one corrected startup-wait cell using the exact same fresh AVD
and prior retirement receipt. Before positive sys.boot_completed1, use small bounded
identity/uptime/property observations, allowing only known transient ADB absence/
offline/timeout within the original fixed300s deadline. Recovered positive UUID
and uptime must match the same generation; malformed/unexpected output or changed
generation fails. Capture available complete boot logs and reject positive ANR/fatal
evidence; complete early-event coverage is mandatory once boot completes. No early
UI-service absence or transport reconnect may be promoted to healthy evidence.
After boot completion, retain strict120post-boot/final30responsive UI, unchanged
critical capture budgets, no-ANR rules, terminal evidence, resource and Intel-renderer
checks; subsequent transport loss fails. No recreation, wipe, new worker, deadline
extension, software fallback or app install. Preserve previous packets and test the
phase distinction/generation/ANR negative controls before this one root invocation.

The corrected Intel startup cell jnrm4_29 passed: actual boot UUID476780f6,
120.832s postboot observation/final117.682s responsive launcher, complete currentboot
and terminal health admitted, actual Intel GLES/Vulkan disabled and exact process
retirement positive. Root inspected the terminal screenshot: ordinary Launcher,
no ANR surface. Peak5210521600bytes (about4.85GiB); high/max/OOM counters0.
Old protected metadata/config observations remained equal. Actual baseline is
API36/x86_64/4KiB, factory WebView133.0.6943.137, physical720x1600/density280.
This supplies a usable fresh local-test baseline, not current-provider153 equivalence,
app acceptance or a uniquely proved prior ANR cause. No pURL was installed.

Select the prepared exact-four composition integration next with this accepted
receipt and the same Intel profile/actual provider/viewport. Rebuild before boot,
retain original methods/assertions/deadlines, strict exact XML, complete second-boot
and app/terminal ANR checks, bounded method/fixture-marker diagnostics and actual
renderer/backend ownership. Existing child Load has no exact pre-prerequisite log
marker; preserve that synchronization limit rather than claiming retrospective
screenshots are synchronous. No automatic18/full suite/public HTTPS/provider update
or unrelated native-form changes. Current source hashes must remain inspected.

The user explicitly authorized raising emulator memory limits when needed. The
fresh boot's4.85GiB peak plus the connected JVM's512MiB heap/384MiB metaspace
justifies additional combined-run headroom: select6GiB high/8GiB hard for this
scratch focused-four run, with an8192MiB positive available-memory gate before
build and boot. Keep CPU300%,512MiB swap, one worker/job, build-before-boot and
all ownership/runtime checks. Ordinary runner defaults and prior packets remain
unchanged. These are scope caps, not a claim that the app itself requires8GiB.

Root correction check also distinguishes non-atomic method-start/fixture-marker
observations from terminal health: a recognized transitional focus state is recorded
as waiting/unadmitted rather than failing an otherwise reachable test prerequisite.
Existing method foreground assertions/deadlines remain unchanged; positive ANR/fatal,
unrecognized/missing critical evidence and terminal nonresponsive/waiting state
still fail. A diagnostic snapshot cannot claim exact synchronous prerequisite state.
### 2026-10-09 focused-four build preflight outcome

Root session90319 used the user-authorized6GiB/8GiB caps and8192MiB availability
guard. Build/AndroidTest assembly/JVM task/lint completed successfully in36s
(`.scratch/P-049-focused4-build-n0UJMLjd`); the JVM task was up-to-date, so this is
not a fresh rerun of all JVM cases. Before emulator startup, compiled NSC checking
rejected the installed aapt2 representation: plain `true` attribute values and
single-quoted `'onion'` text. Saved actual XML remains exactly the approved
onion-only domain exception. No device methods ran. Select a narrow scratch-only
parser correction with this actual fixture and negative false/domain/tree cases;
preserve runner1 and failed build receipt, unchanged product NSC and test bodies.
### 2026-10-09 fresh Intel focused-four runtime outcome

Corrected scratch runner2 root session99853 completed build/preflight, then the
fresh API36/stock WebView133 health check (121.5s postboot) before the exact four.
`P-049-focused4-fresh-run-6kf7esum` retains current-boot logs, non-atomic marker
observations, screenshots, APK identity/policy and copied connected-result files.
Three cases passed: Direct and Tor cohort ownership, and different-route parent
suspension/current confirmed child/local recovery. Child recreation failed at
`ViewerArchiveRetentionDeviceTest:324`: its current-lease/reachable explicit Load
predicate never completed. Overall gate FAILED; preserve assertions and diagnose
the actual recreation/control transition before selecting a focused correction.
Failure capture raced teardown and shows launcher, not the prerequisite instant.

Scope peak5,835,051,008bytes (about5.43GiB), high/max/OOM events zero. No observed
current-boot SystemUI ANR/fatal; actual Intel rendering and responsive terminal
launcher were captured. Exact emulator and command/log sessions retired; protected
original AVD metadata/config remained equal. These facts resolve this environment
admission; they do not admit the failed app gate or latest-provider/native public
HTTPS/DNS/SafeBrowsing coverage. No automatic full18 repeat is selected.
### Selected deterministic recreation recovery check

Root read the causal report `P-049-child-recreation-causal-reassessment-1/report.md`
(`71ce749c3a03e56641977a5b4d5988568561c76d42e062a5bea7a49de95317da`)
and visually verified saved observation08: recreated child, blocked Requests0,
reachable Retry and no Load. Child remained RESUMED until cleanup; the timeout
does not establish hidden/private operand values. SPEC B-2 permits explicit Retry
preparation followed by a separate Load; it does not queue acquisitions across a
retirement barrier. The existing test omitted that legitimate recovery path.

Select a focused test-only correction: hold only completion delivery of actual
AndroidBackend.clear before real recreation; retain actual old destroy/revocation,
current fixed empty child/no startup receipt/count1; require held clearing and
visible enabled Retry/hidden Load. Release that owned callback, observe real
coordinator IDLE/members empty/runtime EMPTY, click exactly one actual Retry,
assert no GET/new Tor generation, then require the original current-lease/reachable
Load predicate and explicit Load count2. Preserve all later held-apply/Reload/count3
and parent recovery assertions/deadlines. Retain finite operand snapshots before
cleanup to distinguish a remaining product defect. No timeout/sleep weakening,
hidden-control click, fake provider/lease or repeated Retry. Delegate actual
provider operations and retire only owned callbacks. Root inspects a staged diff
and publishes only this selected test change before one focused runtime cell.

The observed BUSY message wrongly attributes same-route retirement to another
different-route viewer. Record a separate localized reason distinction before
final implementation review; do not introduce automatic recovery/navigation to
correct that text. No product/SPEC change is selected by this test-only step.
### Corrected focused-four runtime: recreation recovery proved, later Retry fails

Root runner4 session42732 built successfully32s, passed fresh Intel120.2s postboot
health, then ran exact4. Retained `P-049-focused4-fresh-run-8k58z1j1` and copied
connected results report4tests/1failure/0errors. First3 passed again. The child
method now proves actual held clear/destruction/revocation, visible Retry, honest
drain, one explicit Retry with no GET, current READY lease and reachable explicit
Load, followed by authorized count2. Its captured recreatedLoadReady state is
RESUMED/focused/current lease/native READY/runtime LIVE, no startup grant/replay.

The later original recovery sequence failed at line416: Retry not shown after
markUnavailable, honest old-generation drain and controlled recover. Before-cleanup
operand capture is valid: child RESUMED/focused, renderer absent, coordinator IDLE,
runtime EMPTY, native ready=false/failure=none/attemptAllowed=true/needsLoad=true,
initialPending=false/count2, Retry hidden. This narrows missing renderer recovery
versus posted UI timing; do not click hidden controls or weaken assertions. Select
bounded causal analysis of Tor callbacks/retirement/refresh/panel and the fixture's
thread order before deciding a focused production correction or timed predicate.

Overall gate remains FAILED. Scope peak4,366,921,728bytes, high/max/OOM zero; no
observed ANR/fatal, actual Intel renderer and exact session retirement preserved,
original metadata/config equal. The earlier4.85GiB boot and5.43GiB combined peak
remain genuine historical measurements. Resource admission is resolved for these
cells; native public HTTPS/current-provider/full18 and final review remain pending.

### Selected explicit recovery correction after transport revocation

The frozen causal report `P-049-post-revocation-recovery-reassessment-1/report.md`
(`5a082dde49ca950eb4c4494d0be3347d1fde5ba4772795b25e81e4047415fdf8`)
traces synchronous main-thread controller publication through stale transport
retirement. The renderer is actually destroyed and removed before its deferred
invalidated callback can set the connection failure. READY then sees no renderer
and failure0, hides Retry, and advertises preparation despite no pending work.
The valid pre-cleanup focused4 snapshot and synchronous listener ordering disprove
the posted-READY explanation. Advanced Reload remains an indirect recovery path;
this defect concerns the advertised connection panel, not every possible action.

Select the narrow causal correction: when `onTorStateChanged` detects a renderer's
stale transport, set the same failure and explicit-attempt flags as the existing
invalidated callback, then perform its existing real retirement. This avoids
listener-order dependence without changing generic retirement, local archives,
destruction-failure handling, broker barriers or missing-renderer classification.
The alternative of deriving all missing renderers as failed in `routeFailed`
would need additional import/suspension/destruction exclusions and is unnecessary.
Retry remains an explicit, foreground action that only prepares; no renderer,
request, form or startup grant is replayed through FAILED/READY or resume.

Also correct the existing four-locale BUSY text to describe a busy or closing
connection and the actual Retry action. BUSY includes same-route retirement and
incompatible live owners, so always blaming a different route and saying Load is
inaccurate. Retain the resource identifier and coordinator failure enum; do not
add new routing states to fix text. This is an implementation clarification of
approved B-2 recovery, with no SPEC amendment.

Ordered validation: publish only the stale-transport flags and four messages;
inspect the focused diff and unchanged test assertions/SPEC hash; build, JVM and
lint through the pinned focused runner; run the same exact four on admitted fresh
Intel API36 with 6/8GiB host limits and positive8GiB availability guard. Method4's
original visible Retry, held real apply, count2 silence, explicit Reload/count3,
fresh exact transport and retained parent/local recovery are the discriminating
regression. Preserve all assertions, timing and cleanup. Record outcomes before
broader remaining P-049 runtime checks and the independent Astra/high review.

### Explicit recovery correction verified on healthy fresh emulator

Runner5 root session39424 exited0. Build A90RRfmQ passed49s,381JVM/0fail/0error/
0skip, debug/test assembly and lint. Actual fresh Intel API36/provider133 run
0dspwjga passed120.9s postboot health and exact4device cases, zero failures/errors/
skips. Copied connected-results/hash receipts retain exact XML before another
build. The corrected child case reached heldReload after visible Retry, kept
count2 silent while actual apply completion was held, then completed explicit
Reload/count3/fresh transport and parent local recovery. No assertion or timing
was weakened for the product correction.

Scope peak4,746,559,488bytes (4.42GiB), high/max/OOM/socket-throttled zero. Current
boot/terminal observations contain no admitted ANR/fatal; root viewed responsive
terminal launcher screenshot. Exact emulator/session members retired, protected
original metadata/config equal. Overall P049 remains in-progress: these four
controlled fixtures do not establish public trusted HTTPS, current-provider,
remaining preservation/minimum-API coverage or final independent approval.

### Selected remaining current-source runtime sequence and native form alignment

Root read `P-049-remaining-runtime-selection-1/report.md`. Exact4 now passes on
healthy current source; next select the existing exact18 composition matrix, then
unchanged preservation26 core, with new guarded source/environment coupling to
fresh Intel6/8GiB/8192 admission. Preserve old ANR-contaminated results and old
frozen packets; do not count their14 passes as a current healthy18 receipt.
API26 exact7 and separately selected trusted public HTTPS remain required; no
current-provider claim follows from factory133. This sequence changes runners,
not the18/26 original test assertions or method bounds.

Root also read the frozen native-form fixture reassessment and inspected current
setup, four methods and NativeScenario. Select its narrow owned-Tor setup for
only the four reserved positive preservation methods: admit/drain the previous
coordinator before temporarily using a fresh production AndroidBackend bound to
the exact newly installed fake controller. Observe actual renderer destruction,
members empty, proxy clear and broker stop before restoring the inactive previous
coordinator/controller. Never reset a busy/quarantined owner, globally alter
useFakeTor, or inject successful proxy state. Existing conflict tests remain intact.

For the outage method, offer the real consented native form before revocation,
hold it through actual debugger controls with zero wire bytes, then revoke its
route and observe cancellation/destruction/drain. Recovery and Retry stay quiet;
separate visible Load requests the actually displayed /post as a bodyless GET.
Install a new pinned observer only on the newly prepared renderer, then preserve
the later real form POST/body/cookies/two destination GETs/zero direct and adapter
POST assertions. If the held callback never establishes /post, report that fact;
do not rewrite its address or substitute a synthetic form event. Retain original
5/10/15/20-second observations, no implicit replay or timeout widening.

Make selected NativeScenario closure tolerate an absent renderer, clear fixture
SSL decisions only on a current view, request normal finish with the established
bounded UI helper and observe actual destruction before framework close/drain.
Changing only test order cannot repair captured-controller or destroyed-document
ownership; sharing a class-wide fake adds unnecessary fixture state. Stage one
guarded test-only diff for root inspection while other runtime profiles use the
unchanged live class. Compile and execute exact reserved4 only after publication
and healthy provider admission; preserve first failure rather than cycling it.
These are fixture corrections for the approved fixed-route lifetime, not product
or SPEC changes or evidence of native Tor/public onion/privacy coverage.

### Selected current-source minimum-API refresh

Root read `P-049-api26-refresh-planning-1/report.md`. Reuse the existing owned
Purl_Compat_API26_x64 and installed API26 revision16 image, with no new AVD or
provider download. Keep the original seven identities, actual guest26/x86_64/4KiB,
ordinary baseline=true and observed unsupported-provider/refusal branch. Historical
labels in config do not establish the guest API; actual runtime must do so.

Derive a minimal guarded profile using process-local Intel host/Vulkan-off and
the same resource/lock/build-before-boot/finite cleanup discipline. Explicitly
handle the saved API26 input format (enabled/not frozen, exact focused visible
key-receiving window, NORMAL/nonmonitor/unblocked channel and empty queues).
API36's responsive=true schema is unavailable there; do not weaken these older
positive predicates or accept unknown/blocked/mismatched focus. Require complete
current-boot ANR/crash/channel evidence and actual renderer. A graphics or schema
failure stops that cell for classification, not an automatic software fallback or
new emulator lab. Stage before root execution; no source assertion/time changes.

### First preservation crash: selected nullable navigation-header handling

Root preservation26 session1212 exited1 in gn7n3j5h after healthy freshIntel120.6s
and successful APK/provider ownership admission. Only the first native-form method
started; no method finished and no complete XML is admitted. Actual app main-thread
FATAL is NullPointerException in hasRedirectMarker(WebActivity:1144), called from
real shouldOverrideUrlLoading via the unchanged pinned forwarding observer.
getRequestHeaders returned null. Last-ANR explicitly reports none; scope peak
5,666,574,336bytes, high/max/OOM0. Exact emulator/session retirement and owned26
package cleanup passed. Prior18 packages were already absent; none was removed.
Preserve the failed cell/partial results; this is an app callback crash, not a
resource/GPU failure or a passing preservation suite.

Select one focused correction: a missing navigation-header map contains no marker.
Return false from hasRedirectMarker for null, then retain its existing
case-insensitive scan. Destination/route admission runs before this call and the
separate reserved-target requiresFetchToken check still runs afterwards; interception
must still claim exact one-use authority or fail. Do not manufacture a token,
change route/URL admission, substitute headers in adapter requests, suppress native
navigation or catch exceptions broadly. Forcing a fixture header map would conceal
the reachable product defect; refusing every headerless navigation would incorrectly
block normal native form redirects. No SPEC amendment is needed.

Save before/after minimal source receipt, inspect these retained authority checks
and unchanged tests, then rebuild/JVM/lint and rerun the same selected26 once on
healthy freshIntel with existing guards. Its actual first native POST/body/cookies/
303 destination is the crash regression; remaining redirect/body/debugger methods
check preserved authority. No assertion, method or deadline changes. Classify the
next first failure instead of automatically cycling the suite. Final review must
include the observed nullable callback and exact correction.

Current-source exact18 composition completed PASS: root session64006/
P-049-composition18-fresh-run-t17gr0uv, exit0; build Hot4q6re passed28s, connected
1minute. FreshIntelAPI36/factory133 health121.6s, exact18/0fail/0error/0skip;
actual XML copied before future builds. Scope peak5,080,678,400bytes (4.73GiB),
high/max/OOM/socket-throttled0, root-viewed responsive terminal launcher, no
observed currentbootANR/fatal, exact sessions retired/protectedmetadataequal.
Result hashdbfcd5d384f8ed219d189f88fcce59dddd9e646ec3dbb9d711f616edf46a405a.
This closes the current controlled18 matrix; preservation26/native4/API26/
trustedHTTPS/provider/finalreview/ordinaryrestoration/integration remain pending.

Current-source preservation26 rerun passed: root session5383 /
P-049-preservation26-fresh-run-ip1w9d1_, exit0; buildFja29eBB43s,
exact26/0fail/0error/0skip. The actual nullable native navigation-header crash
regression now passes with unchanged original bodies. FreshIntelAPI36/factory133
postboot120.6s/terminalresponsive118.2s; root viewed normal terminal launcher.
105resource samples reached max sampled memory.current5,427,859,456bytes
(5.06GiB); this is sampled usage, not a continuous kernel peak measurement.
Final high/max/OOM/socket-throttled counters0. Exact owned sessions retired,
protectedmetadataequal and owned .onionpreserve/.test absence admitted;
no unrelated package mutation. Exact XML was copied before future clean builds.
ResultSHA292449029beedacb9ef3ed1cca5ef316a3d381b580ca531f411ba084bd84fec1;
XML7863136023503897f0055a7c66bf259113fb5c426f6bcc728890020df5c8c10a.
This establishes selected Direct native form/redirect/body/debugger preservation;
reservedcontrolledTor4/API26/trustedHTTPS/current-provider/finalreview remain.

ReservedcontrolledTor4 passed on current635 product/f2 nativefixture: root11198
exit0/P-049-native4-fresh-run-rmvg9j0d; build31oM4tvU70s including381JVM/lint.
Exact4/0fail/0error/0skip; offered nativePOST cancellation, actual renderer/lease
retirement, visible explicitRetry/Load, body/cookie/SOCKS/zero-direct/no-replay
assertions all execute. FreshIntelAPI36/factory133121.0s/118.5s positivehealth;
normal terminalLauncher root-viewed, exactsessionretirement/protectedmetadataequal
and ownedpackageabsence. Maxsampledmemory4,846,182,400bytes; finalhigh/max/OOM0.
SavedXML77540314f4ec451564b6c6261f75054ec833c546d56f79a14160185adc126ce7;
result eaf167ba5bc25085a22ccb95e5590432324f8335cf6d781abd4e640abce2e09d.
This is controlled nativeform preservation, not nativeTor/publicTLS/privacyproof.
API26 refresh nowselected; stock publicHTTPS separatelypending. Existing bounded
WebView153 inventory found genuine historical153runtimefacts but no proven
reusable official-origin signed APK receipt; factory133 acceptance remains distinct.

### User-directed validation priority change

User challenged getting stuck on obsolete backwardscompatibility. Root parks the
additional current-source API26refresh after firstfailedcell fvffcx4z/60731;
noappmethodsran. Existing minimumSDK26 and historical seven-pass evidence remain;
this is a validation priority decision, not a product/SPEC support-floor change.
NoAPI26profilefix or retry is selected. Preserve frozenprofile/failedreceipts.

Captured sample011 bootlog is640344bytes/rc0/stderrempty with SystemUI/AMSearly
markers. The classifier mistook a structured BroadcastQueue BOOT_COMPLETED
receiver permission warning for diagnostic capture denial; the capture was not
empty. Actual API26 WMS also lacks the synthetic isOnScreen field. Neither is an
app compatibility result or memory/ANR failure. Actualscope kernelpeak
2,796,310,528bytes/highmaxOOM0; exactownedemulatorretirement/protectedmetadataequal.
No correction was published. Focus now Android16/publicstockHTTPS/I2Pruntime,
then bounded independentreview with explicit remaining coverage limitations.

### Trusted HTTPS first result and selected diagnostic correction

Trusted3 root61267/vlfd_c5_ exited1 at viewer-real-render after18s. Actual
nativeREADY SDK36/Tor0.4.9.13 is recorded; reaching that phase entails completed
adapterGET and broker-carried stock TLSHEAD prerequisites. Overallcasefailed;
there is no admitted fulltrustedHTTPSpositive. Originalexception/location was
intentionally discarded by the safe outercatch, leaving the specific viewer
predicate unknown. FailurecapturesshowLauncher after normal testcleanup; renderer
code-1 followsActivityDESTROYED and clean exit, so does not diagnose firstcause.
No deterministic fieldtype/UIformat mismatch found on sourceinspection.
Actualfullboothealth/ownedretirement/protectedmetadata/packageabsence passed,
kernelpeak4,673,617,920bytes/highmaxOOM0; failedXML saved beforefuturebuilds.

Select a test-only discriminating correction: fixed literal phase identifiers
before individual existing viewer predicates and bounded primitive counter/boolean
observations at failure. Preserve every existing assertion, route/client identity,
stocktrust, site, FindListener, quiet/recovery semantics,300common/30render/420host
deadlines and one fixtureaction per run. Do not serialize exceptions, URLs,
headers, certs, remote bytes or controlreplies. No productchange is justified by
this opaque failure. Additional timeout, a relaxed predicate, hidden UI action or
fakedpage metadata cannot identify the firstcause. Sourcecompare/compile and one
rootselectednew attempt distinguish a fixture expectation from a productdefect;
classify its first result before another choice. No automatic retry/endpointsearch.

Diagnostic HTTPS run-1ifbwdmj/root session20273 exited1. Fixed observation before
cleanup identifies viewer-counters: ready/pageLoaded and100percent progress reached;
exact URL/controller/settings checks passed, request bucket2(two-or-more), response
bucket1, Find not issued. Exact1 request assertion failed. This identifies the
predicate, not cause or full viewer/HTTPS acceptance. Native-ready/adapterGET/raw
TLSHEAD phases again preceded this failure. No production/test expectation fix
is selected without tracing the extra request. Saved evidence is under the failed
cell, with exact owned retirement/protected metadata preservation. Root selects
bounded read-only request-counter causal analysis; no additional public retry.

## Selected callback discriminator, 2026-10-09

The public trusted HTTPS failure reached exact URL, controller/settings and
loaded/100-percent predicates, but counted at least two admitted callbacks and
one completion. Counts do not identify frame, method, address or wire delivery.
Existing asynchronously posted request details cannot associate the first
callbacks; replacing a client after Open misses initial work, and enabling the
debugger for a later explicit Load changes the workload. Relaxing the exact-one
assertion would hide the uncertainty.

Select the staged inactive private per-Activity Consumer plus immutable
method/URL/main-frame observation at the existing current-work counter increment.
Install it by the fixture's reflection before the original Open action. Retain
only the first eight fixed categories and a saturated count/overflow; clear before
normal finish and onDestroy. No raw addresses, headers, bodies, certificates or
exception text enter logs. The observer is passive and does not decide routing,
create/hold/replay a request, replace a client or change deadlines. It adds small
UI/reflection cost only when installed; stale work and changed registrations skip
observation. Categories identify counted callbacks, not network sends or engine
purpose, and do not justify changing the assertion by themselves.

Root read the full two-file diff and report. Ordered change: verify frozen source
reversal/identity controls, publish both files together, derive the existing
trusted-HTTPS runtime recipe with explicit new source identities, assemble/lint,
then execute one fixed public test with the original assertion. Preserve failure
evidence and choose the next action from actual categories. Use standard5G/6G
limits and6144MiB availability floor: prior actual HTTPS peak4.89GB and fresh
boot5.21GB fit this bounded budget; cap/health failure remains a visible failure,
with no automatic loosening. Shared runner/guard and all original deadlines stay.
No new SPEC behavior or separate pre-review is selected; final P049 independent
Astra/high review remains required.

## Shared ADB interruption reassessment before another runtime attempt

The two successive standard-budget cells (I2P7_14sr8p and onion observerhdhypisl)
both failed during postboot diagnostics, before app installation/test/public
request. Later captures recovered before normal harness shutdown. Host server
metadata/logs show the same SDK36.0.0 server PID11484 across successful earlier
cells and both failures, with transport EOF/reconnection at the failures; this
disproves a host server process restart, but not stale server state or a guest/
emulator transport interruption. Sample high/max/OOM0 does not establish memory
as the cause. Preserve failed health; no reconnect retry admits either cell.

Compare options: raising RAM lacks causal evidence; retrying public tests spends
work before their prerequisites; treating offline as healthy hides interruption.
Select a fresh idle host ADB server plus one boot-only controlled cell, with
transport-only trace and exact PID/startticks/executable receipts. Restart only
while device inventory is positively empty, no owned emulator remains and root
holds the test lock. Do not touch another attached device or borrowed app.
Keep the same fresh AVD/Intel/KVM/standard5G-high6G-max6144MiB floor and strict
300s startup/120s postboot/30s steady/critical-capture/retirement controls. No app
build, install, Tor or public request in this discriminator. Trace only current
controlled transport facts, no raw commands/content/auth keys. One failure stops
and is preserved; this is a diagnosis, not a product fix or accepted healthy cell
before execution. Agent stages a minimal derivative of the existing boot-only
recipe; root inspects and executes serially. Full goal remains incomplete.

## Selected special-suffix DNS observation preparation

P041 has calibrated ordinary-host UDP53 hint leakage, but no onion/I2P hint
result. P049 B2 acceptance needs that distinction; the observer cannot infer
silence from uncalibrated boot packets. Root read the bounded P049-special-suffix-
dns-plan-1 report and selects its optional twelve-cell discriminator for staging.
Reuse the actual P041 fixture, native viewer and owned Netsim radio capture: Direct
versus ready Tor, manual static scripts-off versus dynamic scripts-on, fresh
ordinary positive versus synthetic locally valid onion and unsupported I2P names.
No special name is explicitly resolved or navigated. Distinct hint-only admission
never adds I2P/onion forwarding authority. Fresh ordinary resolver calibrations
before/after and ordinary Direct hints make absent special UDP53 observations
interpretable only at that bounded scope. Keep unique exact names, finite cells,
actual body/route/script commitment and existing explicit script consent.

One optional method and two optional probe/fixture files, staged in scratch; root
inspects before publication. No production/SPEC change, new browser engine or
SafeBrowsing/outage/UDP/TCP-wide matrix. Reuse current fresh-API36 guarded runtime
and only existing Netsim ownership/capture hooks after the shared ADB boundary is
resolved. Never substitute synthetic packets for actual positives. First missing
control or malformed capture stops negative conclusions; a real suffix leak is a
result to disclose, not a check to make green. Raw PCAP stays ignored, published
summary contains only synthetic names. Cleanup/release actual route/view/fixture/
Netsim ownership before normal artifact restoration and final independent review.

## Actual observer attempt and environment reassessment, 2026-10-09

The passive admitted-callback observer and optional special-suffix DNS sources
are now published. Observer assembly/JVM/lint passed; optional DNS sources remain
uncompiled and runtime-unverified. The idle-server boot-only vwuwt55p cell passed
121.186s health/116.020s launcher readiness with owned retirement, but does not
prove the cause of prior ADB interruptions. The subsequent actual observer
attempt root13406/KtKniBUR/s_ge8fal failed before pURL installation: current-boot
log records SystemUI KeyguardService timeout/am_anr after20125ms. No callback
categories or onion app result were obtained. Memory cap/OOM events were zero;
root-cause attribution is unavailable without blocked-thread evidence.

Saved-evidence analysis is in
`.scratch/P-049-systemui-service-anr-reassessment-1/report.md`. Effective guest
RAM was2560MiB, despite the2048MiB request; the prior positive boot had the same
floor. Select one3072MiB/four-vCPU boot-only usability trial, retaining5/6GiB
host caps, CPU300%,6144MiB admission guard, Intel/KVM, owned unchanged config,
whole-boot log/120s health/30s ready continuity and retirement. Changing two guest
settings tests usability, not causation. First failure stops this approach for
reassessment. Hold app/DNS tests meanwhile. The user selected official Google
Play WebView update once the emulator is usable; any account sign-in is owner-handled.

## Official Play WebView update completed, 2026-10-09

Owner maintenance2 finished normally in actual session57827. Saved package-only
metadata records stable com.google.android.webview154.0.8037.106/803710608,
x86_64/target36, installer com.android.vending, replacing factory133. Root
captured no account credentials, sign-in screenshots, UI dumps or guest logs.
Explicit normal finish retired the owned emulator/session and preserved protected
metadata/config. Evidence: .scratch/P-049-webview-maintenance2-run-rt71ia0m/.
This closes the official-provider update prerequisite; app/network behavior on
154 still requires actual runtime checks. The previous factory133 results retain
their scope. No independent APK certificate comparison was claimed.

## Current WebView public HTTPS callback diagnosis, 2026-10-09

Actual root21582/policy0494 clean build/JVM381/lint passed1m21s. The current154
app cell9jqeei2m passed120.1s health. RealTor0.4.9.13 readiness was observed;
stock adapter/native TLS preceded the viewer. The exact test failed at
viewer-counters with loaded/progress100, request bucket2 and response bucket1.
Passive categories were exactly[1,4]: one main destination GET and one same-host
nonmain favicon GET, no overflow. This identifies an invalid exact-one-total
callback test assumption, not a duplicate main fetch or wire-level/favicon
containment result. Later status/MIME/Find/lease assertions were not reached.
First failure remains failed; owned package/session/emulator cleanup and protected
metadata equality passed. Root selects a narrowly bounded test-only correction
that requires exactly one main request and permits at most the measured favicon,
while rejecting other/duplicate callbacks and retaining later functional checks.
No product behavior or SPEC change is selected.

DNS optional build53655/F56UXHpG failed before emulator launch: manifest merger
requires explicit replacement of app networkSecurityConfig because P-049's main
viewer_network_security now exists. Root selects an optional-only tools namespace/
tools:replace attribute in torPrivacy manifest, preserving its pre-existing
p041_fixture_network_security configuration. No main manifest/resource/trust
change. Alternative removing fixture NSC loses controlled TLS tests; modifying
production NSC changes product behavior unnecessarily. Check merged optional
manifest/resource identity and first real source compilation/runtime; ordinary
source exclusion remains required at restoration. Prior failure is preserved.

Policy4/root56862/yunaplpv build/JVM/lintPASS1m23s and120.4s health.
Actualcallbacks remain one mainGET+onefavicon; correctedcountercheckpassed.
Test installedFindandobservedcompletedzero matches, then nextpollfailed viewer-media
with req2/resp2 because shared last-responseMIME is not per-main evidence.
Actualstockadapter/nativeTLS and route/client/leasechecks precedingFindwere reached;
renderedplaintextmatchremainsunproved. Rootviewedfailurecaptureaftercleanup:
launcher, notpagepixels. ExactXML/syntheticobservationspreserved; cleanupalltrue.
Rootselects causalreassessment of per-mainresponse/renderadmission beforefurther
patching; no faviconMIME or unverifiedFindsuccess relaxation.

## Main-response and render admission reassessment, 2026-10-09

The current WebView run reached Find installation after an earlier successful
shared 200/plain check. A later poll failed MIME after the favicon completed.
WebActivity.printResponse writes shared last-response UI fields, so those fields
are the wrong authority for a particular main response. Find completed with zero
matches at that moment; the test then aborted before its full render deadline.
The saved failure screenshot shows the launcher after viewer cleanup. Neither
transient layout nor a rendering defect is established by that evidence.

Root selects a private, instance-null passive observer of successfully constructed
main WebResourceResponse metadata, with immutable request identity, main-frame
flag, status, MIME and charset. Post through the existing requestUi lifetime and
observer-identity guards; clear on destruction and allocate/post nothing when
inactive. Do not consume or replace a stream, refetch, execute scripts, change
routing/trust, mutate response headers or log raw traffic. The test must admit
exactly one expected main response with 200/text/plain; missing, wrong or duplicate
metadata refuses. Its main request, optional measured favicon, route/client/lease
and positive rendered Find checks remain required.

Alternatives are suppressing the favicon or accepting its MIME (neither verifies
the main page), wrapping/replacing WebViewClient (changes the exercised dispatch),
or reading the body for evidence (changes stream consumption). The passive seam
provides the needed per-main association without those changes. Risks are late
observations and test-only observer lifetime; current-work/observer guards and
per-instance retirement address them. Pure counterexamples plus assembly/lint
and the actual bounded public test verify the change; a zero Find result remains
unresolved until the positive rendering condition is met. Stage only during the
current DNS job, then root inspects and publishes after its terminal retirement.
No SPEC or user-visible behavior change is selected.

## DNS runtime and capture admission, 2026-10-09

Actual root58930/ca06hnes passed the optional build, JVM tests and lint in1m23s,
then120.8s health and exactly one device method with no failures/errors/skips.
All twelve cells and two calibration invocations passed their runtime controls.
This used the controlled SOCKS route, not a native Tor circuit. Owned emulator,
Netsim and package cleanup and protected metadata equality passed.

The retained capture is a raw Wi-Fi PCAP, not the ZIP expected by the old
extractor. Root decoded the291690-byte IEEE802_11_RADIO file (SHA256
99e85e3cea26c22c252444de419f6208f37f8210e2da518d28f66a3f84d17d49).
It contains only management frames:182 probe requests,66 probe responses and
1766 beacons; no IP payloads or UDP53 calibration questions. Therefore every
DNS silence remains inconclusive; no containment or resolved-leak claim follows.
The installed emulator's own help confirms -tcpdump captures its virtual Ethernet
LAN. Root selects one follow-up using that owned path with unchanged cells and
positive-control admission, reusing the compiled APKs rather than repeating a
separate build. No host-wide capture or forced network/DNS setting is selected.

The virtual-LAN follow-up completed successfully (root43011, owned run
`.scratch/P-049-special-hint-run-3ujjg5s9`). Its exact device method, 120-second
health gate and owned retirement passed. The actual capture is Ethernet and
contains both calibration question pairs and Direct static/dynamic ordinary
question controls. Every one of the twelve cells emitted an A and an AAAA
question to the emulator's ordinary DNS resolver, including Tor-selected static
and dynamic onion/I2P hints. These are positive observations for exact fresh
synthetic names, not a claim of UID attribution or a live native Tor circuit.
Safe Browsing was disabled. There are no negative cells to admit; the guest and
capture clocks need separate alignment analysis. The root finding receipt is
`virtual-lan-analysis/root-positive-findings.json` in that owned run.
This confirms that the viewer's fixed SOCKS route does not contain these native
DNS hints on WebView 154; no DNS fix or universal anonymity claim follows.

After that run's terminal retirement, root published the exact inspected passive
main-response metadata observer and corrected HTTPS test (staged manifest
bd9ddcd42c202720091f9547943771ca064a5d4473ae3df1d0e2b3b9309ce3df).
Policy5 selects only those two source changes and retains the positive rendered
text requirement. The new build/runtime remains an actual pending check, not a
pass inferred from source inspection.

Fresh independent Astra/high run `/root/special_suffix_dns_review` returned
APPROVE for the optional DNS probe and measurement summary only. It verified
fixture confinement, actual runtime route/settings controls, build/APK receipts
and all question/window findings. The original follow-up XML was not preserved;
its exact admission receipt and connected/runtime results remain. No blocker or
required missing check was reported for that bounded scope. See
`docs/verification/P-049-special-suffix-dns.md`; this is not production onion
approval.

The subsequent trusted HTTPS policy5 run (root62760, `vi9ygqg9`) failed after
assembly/JVM/lint and fresh health passed. It observed exactly one main GET and
one non-main favicon GET, one returned main response classified as exact
destination/200/text/plain, and current route/settings controls. Find completed
with zero matches and the render deadline expired (`viewer-dispatch`). The
main-response observer corrected metadata attribution but did not establish
visible text. Original failure XML and fixed primitive observations were copied
into that owned run before another build. All cleanup checks passed. Do not
relax the positive rendering condition or claim this public viewer check passed.

Rendering reassessment: the test issues one Find operation after page-finished
and progress observations, then only polls that operation's latched result.
Android's WebViewClient documentation says page-finished does not guarantee the
next frame reflects the DOM; a completed zero is final for that particular
search. No dimensions or visual-state callback were recorded. This supports a
timing hypothesis, not a diagnosis or permission to call the check passed.
Other possibilities include plaintext rendering/layout, actual viewer-body
differences and stream delivery. Changing the remote endpoint or relaxing the
needle requirement would hide those distinctions.

Root selects one local production-viewer plaintext discriminator using the
existing finite injected response fixture. Record primitive geometry and the
original one-search result, then, only if zero, one same-needle search after an
actual visual-state callback within the same bounded observation deadline.
No public request, page script, product hook or navigation retry is needed.
The result will distinguish local Find/readiness behavior before any public
check is changed; it cannot prove the public response rendered. Stage one
test-only method/class and a thin exact-selector runner, preserve source and
route controls, run assembly/lint and that method, and reassess from its actual
result. Do not widen deadlines or replace positive rendered-text evidence.

The user supplied an additional HTTP onion test destination on 2026-10-09:
`http://shr6xwb55x7q4atmwjohlo4op6lxogpl5do26ptpoo2cf6hg3tsuqzad.onion/`.
Root locally verified its v3 version/checksum without DNS or a visit. Use it
as a separate HTTP test case; it cannot replace the existing HTTPS trust gate.
Reachability/content remain unmeasured. Receipt:
`.scratch/P-049-owner-test-addresses-1/targets.json`.

The local plaintext discriminator ran on the maintained WebView154 in owned
run `P-049-trusted-https-fresh-run-oawel7uv`. Its first search completed with
zero matches while the attached viewer had height/content-height zero and no
visible rectangle. After the actual visual-state callback, the same view had
height73/content-height42 and the same needle matched. Main/favicons were1/1,
unknown requests0, and Activity destruction, lease retirement and cleanup passed.
The method overall FAILED its line170 assertion that the initial height must
be positive; preserve that failure, not a reconstructed pass. This contradicts
the diagnostic's own prerequisite rather than the later positive observation.
Root selects a test-only correction: initial geometry is an observation; the
public HTTPS check performs its ONE same-needle Find only after actual visual
readiness and positive geometry within its unchanged30-second deadline. Preserve
stock TLS, exact returned-main metadata, route/settings and positive text checks;
no visit retry or endpoint substitution. This local finding does not prove the
public response rendered. Exact observations and XML are preserved in that run.

Trusted HTTPS policy6/root24924 PASSED in `9p8cry9v` after the visual-readiness
correction. Clean assembly,381 JVM tests and lint passed; fresh API36/WebView154
health120.138seconds/terminal115.905seconds passed. The exact one device method
had no failures/errors/skips. Stock adapter and broker TLS and positive viewer
plaintext evidence were admitted, with unchanged trust/response/route bounds.
Actual XML was copied before another clean; SHA256
a69c0e17d16169cc7fed9323d27d1841e52d459ffb889097c04e15d0ea9f05ec.
Owned package/emulator/session retirement and protected metadata equality passed.
This closes the tested public HTTPS gate; it does not prove native WebView TLS,
DNS containment, Safe Browsing routing or full feature acceptance. Prior failed
checks remain failed. Ordinary artifacts and fresh full integration review follow.

### Full integration review round1: REWORK and focused recovery plan

Fresh-context Astra/high `/root/onion_full_integration_review` returned REWORK
for43-file diff c071dda50f8e3ff6fe79be3af7c2550024b87353076d6d64508e07660f04e74a.
Actual report `.scratch/P-049-full-integration-review-1/report.md` has four P2
blockers: R1 pending-acquisition failure retains its renderer/member; R2 first-load
renderer loss hides recovery controls; R3 production Retry never rechecks a
completed blocked broker retirement; R4 required DNS/Safe Browsing disclosure is
absent in viewer UI. Existing passing evidence is accepted at its recorded scope.
Latest API26 runtime remains unverified/deferred under the user's Android16
priority; minimum SDK26 remains unchanged. This is one substantive rework round.

Causal model: a pending or granted renderer owner must be destroyed before lease
release. Pending failure callbacks currently do not make that transition. Renderer
loss makes it but does not publish a recoverable failure. A retained runtime can
be blocked after its first bounded stop observation; later true retirement is
never rechecked from production recovery. Failed-clear quarantine is a separate
barrier and must remain. These are recovery wiring defects, not proof of direct
fallback. The privacy disclosure already belongs to the approved contract.

Alternatives: removing retained members/quarantine would release live WebViews or
replace occupied workers; auto-navigation/restarting would replay interrupted
requests; requiring Activity/process restart would abandon offered in-place
recovery. Select one explicit state-transition correction, preserving broker,
fixed policy/generation, honest destruction/clear/stop and no-replay semantics.

Ordered plan: (1) stage pending-failure renderer retirement and actionable online
renderer-loss state; (2) wire explicit Retry to one bounded/coalesced honest
retirement observation before new acquisition, refusing actual blocked/failed
clear cases; (3) stage concise localized DNS/Safe Browsing notice in Tor viewers
and onion confirmation without changing network/consent behavior; (4) inspect
combined diff, publish only after root-owned I2P runtime retirement, run meaningful
JVM/build/lint and affected Android16 controlled cases; (5) fresh Astra/high
re-review executable changes and preserved controls. No SPEC amendment is needed.

Tests: one-time partial apply and broker-start/pending invalidation must destroy
old renderer before release, clear and stop, with zero Retry sends and one explicit
Load GET. Hold first response then terminate the actual renderer; Direct/Tor show
actionable recovery and no replay, while archive retains local recovery. Delayed
connector retirement must refuse replacement while busy, then allow explicit
recovery only after real stop; failed clear/still-blocked paths stay refused.
Notice must be reachable with scripts off/on, global Direct onion override and
archive-launched Tor child in en/cs/es/ru, without starting an unconfirmed route.
Do not count staged tests or synthetic state checks as actual device proof.

Recovery correction1 was published from manifest9401016397aac0eb543aaff034bf49f69a704ecf22621b1850a4a848a66800fd.
Root14344 build in `P-049-recovery-build-jSTNUk26` passed clean debug/test
assembly,383 JVM tests and lint; actual unit XML is preserved. The API36/WebView154
batch in `P-049-recovery-fresh-run-hemvn_zv` FAILED its pending Tor invalidation
case: old-owner destruction/visible Retry timed out, then fixture drain timed out.
The host interrupted the batch at the first failure; no complete device XML was
exported, so do not claim eleven passes. TestRunner observations include completed
broker-construction recovery and actual Direct renderer termination without a
reported failure before interruption. These are partial observations only.
Owned packages/emulator/session retirement and protected metadata checks passed.
Memory high reclaim events866 and peak5,374,758,912bytes were recorded, with
max/OOM counters zero; no causal memory-failure conclusion follows.

Source reassessment: pending owners have requestedIdentity but receive transport
only after grant. Activity Tor-state handling therefore misses their stale
transport. An unavailable readiness check can then suspend/cancel that pending
callback, increment its epoch and remove its timeout before the coordinator's
failure callback is delivered. Ownership remains retained. This is a reachable
cancellation/retirement gap consistent with the observed timeout; the run did not
record each internal operand. Alternatives are capturing the exact verified Tor
transport before acquisition, or explicitly checking the pending requested route
before cancelling callbacks. Select a minimal correction using the existing exact
owner destruction path, without duplicating or weakening route identity checks.
The failed fixture must also release its held provider completion in finally so
a primary assertion failure cannot conceal cleanup or leak its own barrier.

Stage and inspect the focused correction after precise source/guard analysis;
retain the failed run and all deadlines, traffic refusal and actual-destruction
assertions. Re-run the affected controlled batch only on the corrected identity.
Also reconcile legacy fallback tests with the approved explicit Retry contract
and local archive no-route policy; preserve healthy retained-view resume and all
native form/redirect/body controls. This runtime failure is not a second full
independent review round and does not justify dropping the requirement.

Root inspected and published focused correction2 from
manifest045f97892064c143bca0efef4b14e8e892fd61e55ada2ee00937a35dc20d9801:
two files only, exact ReadyRoute capture before acquisition and stale-owner
destruction before cancellation; fixture finally releases late completion while
preserving the primary failure. The existing lease/current-client guards,
destroy-before-release, Retry/Load traffic predicates and deadlines remain.
35 preparation checks passed; they do not establish device behavior. The same
eleven-case controlled batch must now verify the published source identity.

Recovery2/root71769 PASSED: build `P-049-recovery-build-1KKqQYGE` passed clean
debug/test assembly,383 JVM tests and lint. Owned API36/WebView154 run `pf9foe2g`
passed health120.003seconds and all eleven exact selected device methods, with
zero failures/errors/skips. Saved actual XML SHA256
3d7e7868c9f5ecd4ab18b2c9f6614bf95525a006ba5cc7ddb24cf24a14ca7a5e.
The previously failing pending Tor invalidation case passed on correction2.
Owned packages/emulator/group retired and protected metadata matched. This is
controlled recovery/disclosure evidence, not complete feature/privacy acceptance.
Legacy fallback alignment, ordinary-output restoration and fresh full independent
re-review remain; latest API26 evidence remains missing under the stated priority.

Legacy fallback test alignment retains six cases. An actual empty fixed-Direct
WebView owns the conflicting cohort until its real destruction; the failed Tor
candidate then requires Retry with zero sends and Load with one main GET. The
real10-second apply timeout likewise destroys its candidate before late completion
drains, followed by separate Retry/Load. The old local-archive route-timeout premise
is replaced with actual local MHT display/scripts-off/zero apply and requests under
unavailable Tor and unsupported proxy, unchanged after recovery/resume. Healthy
retained-view pending-Load cancellation, unsupported proxy and document-start
capability cases remain. Retaining automatic failed-renderer resurrection or a
fabricated archive lease would contradict B-2/B-4; dropping cases would lose useful
coverage. Owned fixture cleanup must destroy before release and drain before
restoring the old coordinator; it cannot reset an occupied cohort. The fixture
intercepts responses and proves UI/adapter intent, not real native Tor traffic.
Inspect the one-file stage, publish exact identity, then assembly/lint and all six
device methods; no production or SPEC change is part of this alignment.

First fallback build/root5232 FAILED before emulator startup: the test's new
BoundedActivityAction references lacked its cross-package import. Root added
only that import; actual sourceb5ea20329b3a11b42c2697f7690de2105171a4c887db358e245a493d35e90831,
mechanical diff/receipt in `P-049-fallback-import-correction-1`. Assertions,
methods and production bytes are unchanged. Preserve build `u5JvY5Iy`; run the
same six cases only through the new current-source identity.

Fallback2/root92608 PASSED: clean debug/test assembly and lintDebug in
`P-049-recovery-build-8S2gIHpI`, with actual target/test APK DEX/resource/manifest
exclusion of optional I2P/scanner/hidden-route diagnostics. Current API36/WebView154
run `P-049-fallback2-fresh-run-oiqgyqnh` passed health120.148seconds and exact six
methods with zero failures/errors/skips. Saved actual XML SHA256
8b1abe0cb551100d7beca83ddda778aa8b773b79c6dcaf006bc2d7777d775579.
Owned packages/emulator/group retired and protected metadata matched. This checks
the aligned simulated adapter/UI cases, including healthy pending-Load pause;
it does not prove native Tor traffic or complete product/privacy acceptance.
No unchanged JVM suite was repeated. Ordinary unsigned-release restoration and
fresh independent integration review remain, with latest API26 still missing.

## Bounded minimum-API gate reassessment after current-provider checks

Android16/current WebView154 recovery11, fallback6 and trusted HTTPS now have
actual passing receipts. The remaining required minimum-API check is seven
existing entry/cancel/archive/unsupported-provider refusal cases, not a positive
obsolete-provider browsing matrix. Prior refresh failed BEFORE app tests because
the host parser classified a captured structured BOOT_COMPLETED receiver warning
as failed diagnostic capture; API26 WMS also lacks the newer synthetic isOnScreen
field. Actual capture rc0/full bytes and no memory max/OOM event contradict an
app compatibility or resource diagnosis.

Reassess only these format boundaries against saved positive/negative fixtures.
If a precise source-supported parser adaptation preserves capture availability,
actual focus/visibility/key input/queue predicates and current-boot fatal/ANR
refusal, root may select one exact7 refresh after I2P's single heavy lane retires.
Do not rerun a pre-app failure unchanged, drop the minimum gate, fake readiness,
enable software fallback, expand suites or start an old-browser support lab.
Historical source evidence remains historical. A failed corrected refresh stops
for classification. SPEC/minimum SDK and all seven actual test assertions stay
unchanged.

The exact7 capability case has a newly identified stale test premise after the
reviewed R1 failure teardown: UNSUPPORTED calls web(activity).getSettings even
though production now destroys/removes the refused renderer. The measured old
provider selects this reachable branch, so an unchanged refresh would fail in
test code rather than validate product behavior. Select only replacing those two
settings reads with assertions that the current WebView/renderer is absent.
Keep visible localized refusal/Retry, no granted lease/coordinator member, zero
origin requests/connections, actual provider capability observation and the
supported positive branch unchanged. This strengthens the observable fail-closed
state; it does not remove any case, change deadlines or relax transport admission.
Stage and inspect the exact test-only diff before a clean build and the same7.


### Bounded API26 resource-profile selection, 2026-10-09

The inherited 6/8 GiB compatibility refresh profile refused before build at
7648 MiB available; no Android failure occurred. The previous actual API26
controlled run (local-test-810CjaS0) peaked at 4,585,549,824 bytes with zero
high/max/OOM events. Current resource-aware ordinary defaults are 5/6 GiB
with a 6144 MiB admission floor. Select that already authorized bounded host
profile for this two-GiB-guest, seven-method cell instead of requesting 8 GiB
headroom. Preserve the old refusal and frozen runner; create a tiny explicit
derivative with the smaller hard allocation and its unchanged canonical memory
guard, CPU/swap/deadlines/serial ownership/Intel-KVM/health/test selectors.
No floor bypass, other-process termination, GPU fallback or guest-memory change
is selected. Verify actual effective cgroup limits and stop on OOM/health/test
failure; do not retry automatically. Root remains the single heavy owner.


### API26 receipt-consumer correction selection, 2026-10-09

Root44502 runner3 clean assembly/lint passed; the actual owned API26 emulator
booted with Chrome69. The host adapter failed before health/app methods: its
inherited consumer reads accepted-completion.json, while authenticated API26
admission writes owned-api26-admission.json. No helper writes the former file.
This is a host protocol defect, not emulator resource/app compatibility evidence.
Actual scope peaked3560583168 bytes, high/max/OOM0, and owned cleanup passed.
Select one exact consumer-name alignment to the existing authenticated ownership
receipt; preserve provider/viewport comparisons, null prior-health metadata,
all runtime health/identity/deadline/resource/test guards and the failed result.
Do not synthesize an accepted health result or copy/rename a fake completion.
Root reads the tiny diff/admission before one corrected seven-method execution.
A further adapter failure requires reassessment rather than another blind retry.


### Canonical minimum-device runner reassessment

Runner4/root5841 clean assembly/lint passed, then the API26 host preflight
failed before app checks at missing getconf (rc127). Actual emulator cleanup
completed; no compatibility pass is claimed. Stop the ad-hoc API36-derived
wrapper approach. Read-only reassessment identifies the existing bounded
compatibility-page-size.py auxv fallback, but canonical13 selection does not
replace the required7. Select one explicit typed API26 composition profile
with existing exact7 Suite/ownership contract, canonical bounded page observer
and retained full-log/window/120s/30s health and exact cleanup. No raw source
substitution chain or fake API36 prior-health receipt. Current P050 source
admission must be captured if published before that profile runs. Full producer/
consumer inspection and saved-input refusals precede one serialized attempt.
A failure stops this approach for reassessment; no automatic retries.


Ordinary restoration5/root12016 completed EXIT0: clean debug/test/unsigned-release
assembly and lint passed, all-DEX/manifest/resource exclusion passed and all three
actual APKs were copied under the same exclusive build lock. Root independently
rehashed preserved copies; product APK bytes equal restoration3, while the test
APK reflects the published two capability assertions. Peak2962812928 bytes;
zero high/max/OOM events. This is packaging/build evidence only, not missing
API26 or screen-capture runtime verification and not a signed release.

### 2026-10-09: API26 null-focus correction selected

Typed canonical1 built successfully and completed healthy launcher admission, but
stopped the first method before a result because a transient app launch had null
focused-window fields. Actual WMS/Input contained the same owned AppWindowToken;
subsequent terminal observation had a focused owned viewer. This is not a seven-test
pass or an established production failure. Evidence:
`.scratch/P-049-api26-composition-run-8ia_yzmk/` and the read-only reassessment packet.
Root selected a narrow correction: only exact correlated owned null-focus launch
metadata becomes WAITING, never READY. Unknown/foreign/duplicate/mismatched tokens,
critical failures and strict terminal predicates remain unchanged. Twenty-five
focused host controls passed. Canonical2 is now the only heavy owner after the
screen-test cell retired. Required seven actual results remain pending.

### 2026-10-09: API26 protocol-only marker failure

Canonical3 passed clean debug/test assembly, lint, owned rendering and 120-second
boot health. All seven actual methods emitted finish logs without logged failures, but no
completed XML survived host retirement. The host terminated connected143 on the
seventh start marker because it could not parse an actual focused-window schema. This
is not accepted exact7/whole-cell verification: host health is incomplete, and
no capture-protection result is implied by the explicit protocol-only selector.
Saved record `.scratch/P-049-api26-composition-run-fo1dnwnu/root-checkpoint.json`;
read-only reassessment must distinguish transitional metadata from real UI failure
before selecting a correction or another run. Cleanup retired owned group/emulator
and preserved protected metadata. No product/source/minimum SDK change was selected.
P050 interactive-window test correction was published only after this retirement;
production onion/screen-protection code stayed unchanged.

API26 canonical4 compiled/linted and admitted exact APKs, but stopped before
emulator startup when available memory was5801MiB against the6144MiB floor.
This is not device acceptance or app failure. Build evidence
`.scratch/P-049-api26-build-tAM1JEKa/root-pre-emulator-stop.json`. Host ownership
inspection identified a ~1GiB scheduled ClamAV process in cron.service, outside
this task; the human explicitly selected letting it finish. Do not terminate it
or bypass the memory floor. A minimal resume of the already admitted actual build
is being prepared, retaining caps/locks/source/current-and-saved APK checks.
No emulator or heavy pURL job is currently live. The single-helper native-child
lookup correction remains staged until the current-source API26 run can retire.


### 2026-10-09: existing-build API26 resume completed

Available memory recovered above the unchanged 6144 MiB admission floor while the
unrelated scheduled ClamAV scan was left running, as the user requested. The
runtime-only resume reused the actual canonical4 clean-build/lint APK pair; it
performed no rebuild and retained source, installed APK, health and cleanup checks.
Root session 64831 exited 0. Actual saved XML reports seven tests with zero
failures/errors/skips (SHA256
`7cd8b118cca009b6abc81947a5ac267145a375138ae3c61e4ba6a430f9630c69`).
Evidence: `.scratch/P-049-api26-composition-run-_ju04d_z/root-checkpoint.json`.
Both owned packages were removed, emulator/group retired, protected metadata
remained equal, and memory high/max/OOM events were zero (peak 3793231872 bytes).
This is scoped protocol/viewer composition verification on API26, not U2 screen
capture or public native Tor HTTPS verification. After retirement, root published
only the selected bounded native-child lookup test helper and started capture
build7; production protection code and original pixel assertions remain unchanged.
