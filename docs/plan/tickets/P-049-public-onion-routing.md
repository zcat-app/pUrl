---
id: P-049
title: Public v3 onion visits through embedded Tor with fixed destination admission
status: in-progress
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

- [ ] Public valid v3 onion HTTP(S) works through real embedded Tor, with no direct fallback.
- [ ] Canonical shared classification and pre-connection adapter/native admission reject invalid/wrong-network/stale requests.
- [ ] Fixed all-viewer native route ownership, compatibility, generation and lifecycle preserve existing controls.
- [ ] Explicit route override confirmation, localized refusal and accurate DNS/Safe Browsing limitations are reachable.
- [ ] Ordinary cleartext policy and TLS validation remain intact.
- [ ] Independent immutable archive session survives required renderer/configuration transitions and recovers locally without replay.
- [ ] Required positive/negative device evidence, fresh Astra/high review and local integration complete.

## Verification

Pending. Existing P-045/P-041 evidence informs the design but is not production
feature verification. SPEC adoption is authorized; no runtime claim follows from it.

## Review and completion

Pending full implementation review. This ticket remains in-progress and does not
mark the four-feature goal complete. No release signing, push or publication.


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
