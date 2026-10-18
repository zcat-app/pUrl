# Hidden networks and secure archive sharing

2026-10-08. Selected implementation scope; proposed product contracts. The user's
new goal selects onion browsing, self-contained I2P browsing, secure raw-archive and
selected-post sharing, and local malware scanning. Independently approved planning
requirements below do not imply production implementation or SPEC adoption.
Release signing, publication and push are outside this phase.

## Reviewed direction and sequence

Fresh-context `gpt-6-astra`/medium proposal review approved the corrected plan on
2026-10-08. [The actual report](../verification/hidden-network-proposal-review/report.md)
distinguishes source facts, planning requirements and unresolved decisions. A prior
broad proposal required rework: separate the exact approval unit, retain archive
bytes independently of renderer destruction, and cover every temporary byte class.
The corrected proposal resolves those at design level. Runtime verification and
fresh Astra/high implementation reviews remain required.

1. Investigate one policy-proxy discriminator; implement public v3 onion support
   through existing embedded Tor after explicit approval of the exact amendment.
   Preserve all request/body/redirect/consent controls and archive local recovery.
2. In parallel, pin reference Java I2P artifacts and component licenses, investigate
   an owned router plus Java streaming upstream leg, then measure Android startup,
   lifecycle and resource costs. Prepare a concrete contract before integration.
3. Evaluate local scanner packaging, coverage and resources separately from archive
   parsing. Choose its maintained definitions/update policy from measured evidence.
4. Define the selected-post codec, native preview, owned quarantine/library and
   delivery contract. Implement the complete capture/send/receive/Keep/Delete flow
   after exact amendments, then verify the integrated user actions.

Root owns integration and serializes heavy builds, emulator and scanner work under
the resource-aware runner. Source research can proceed concurrently. A failed seam
requires a bounded alternatives report, not an indefinite browser/router lab or
silent omission of a selected capability. Each implementation ticket owns analysis,
tests, verdict and status; a plan is not a passed check.

## Onion admission and archive ownership

The first exact amendment covers public v3 HTTP(S), required embedded Tor routing,
fixed viewer policy and archive session ownership. I2P remains a selected subsequent
integration; temporary refusal in this first slice does not omit it from the goal.
The [exact amendment](onion-routing-amendment.md) was **explicitly approved** by
the user on 2026-10-08 (“Approve exact amendment”) and adopted in SPEC. Production
implementation and its required evidence remain pending. Its compatibility consequences include
requiring a supported native proxy for every in-app online viewer, including Direct.

Local v3 checksum/version validation establishes an identifier, not reachability or
whether a service requires client authorization. An authorization-required service
fails without credentials or fallback. Onion HTTP uses onion transport protection;
HTTPS retains ordinary certificate and hostname validation. No general cleartext or
self-signed-certificate exemption is proposed.

`RequestUtils` currently chooses external launch from a global Tor boolean;
exported viewer entries also need classification. Existing `RedirectCookieUtils`
network interceptors run after connection acquisition. Proposed admission must
precede each adapter connection/redirect hop and native proxy upstream dial.
Page callbacks alone cannot enforce that boundary. Native compatible ownership
must include route generation/policy and retain destruction-before-release plus
failed-clear quarantine. Existing cookies, referrer limits, one-use retained GET
responses, inspector identity/body fidelity, debugger and script/form consent stay.

The proposed local session owner retains immutable archive bytes through renderer
destruction and Activity recreation while the process lives. Different-route child
navigation destroys the parent renderer before releasing its lease; failures and
cancellation still allow local recovery. A child never steals an incompatible
owner's route. Recovery does not restore online history or replay a visit.
[The transition table](archive-route-session-transitions.md) defines cancellation,
rotation, failed clear/acquisition/launch, child closure and process-death behavior.
No runtime transition result is claimed yet.

[P-041 measurements](../verification/P-041-tor-privacy-measurements.md) found direct
system-resolver DNS-prefetch requests, including static hints with scripts off,
and did not attribute Safe Browsing lookup transport. A route proxy does not prove
all-engine DNS/UDP/Safe Browsing containment. Special-suffix hints need their own
positive-controlled observations; no complete browser anonymity claim is made.

## Self-contained I2P gate

Use the reference Java router as a candidate, with one retained streaming session
behind a TCP-only policy broker; do not assume a ready-made Android SDK. Standard
base32 destinations and readable names explicitly mapped to a trusted Destination
are the proposed scope. No automatic address-helper, subscription or jump trust;
no clearnet outproxy. Bookmark strings/schema and local copy/save do not start a
router. Exact naming storage/fingerprint UI remains to be specified.

Exact dependency bytecode, API26 compatibility, component licensing, ABI/page-size
constraints, route readiness/outage, stop/restart, participating traffic, bandwidth,
metered and background behavior are gate outputs. Startup/steady/peak/battery costs
must be measured. Android app source or Maven availability alone proves none of
these. Do not port a whole external app, invent crypto, or silently select a sidecar.

## Selected posts, raw archives and ownership

A selected-post snapshot is explicitly reviewed text and already captured static
raster images, separate from raw MHT. Use native offline text/image preview with
no fresh platform visit or executable/remote references. Show source/author/date
choices and omissions before the exact immutable bytes are sent. Missing media,
interactive content and videos may be omitted. No automatic advertisement removal,
site-complete extraction or video fidelity is established. Raw archives keep their
separate label and existing fixed snapshot policy.

[The exact conditional post/library amendment](selected-post-library-amendment.md)
and [format proposal](selected-post-library-format-proposal.md) received fresh
Astra/medium APPROVE after one REWORK round; human SPEC adoption is pending.
They require original admission before candidates, exact part admission before any
platform raster decode, final admission, and worker reconciliation after owner-only
process death. Native live-capture write bounds and decoder retirement are material
runtime gates; no import-only substitute is selected.

Define versioned framing, UTF-8/record/text/raster/pixel limits, metadata removal,
accessible selection and hostile-input behavior before admission. New bytes use
generated IDs, bounded reservations and reader ownership. Keep explicitly publishes
an item; Delete and abandoning an uncommitted decision release owned bytes. Picker
cancel/failure returns to the decision screen. No automatic overwrite, extraction,
install or render of generic received bytes: only explicit opaque Downloads save.
Website downloads remain archives only.

The common temporary owner covers received packages, opaque files, capture originals,
derived posts, scanner scratch and intermediates. Startup cleanup touches only owned
abandoned stages and never replays an operation. Generation-tagged callbacks, blocked
worker admission and reader-aware deletion apply throughout. Kept items are protected
from silent eviction. Exact quotas/journal/crash behavior remain contract outputs;
scanner/database storage is separate from payload quotas. New private content must
be excluded from backup; no encryption-at-rest or secure-erasure claim is implied.

## Delivery remains an owner choice

Live simultaneous transfer and asynchronous later receipt remain unresolved. The
battery question selected neither. Live transfer requires the sender to remain
running until receipt; it does not inherently require an idle permanent listener.
Later receipt needs encrypted relay storage, retention and secret-capability policy.
Existing embedded Tor lifetime is separate from transfer lifetime.

William file-v1/gomobile is a provisional live candidate. Its unmodified source sends
transit metadata before returning the offer, tries direct first and uses background
accept/reject contexts. It needs maintained route/cancel/record bounds before use.
No library, endpoint/operator/TLS policy or Direct/Tor default has been selected.
Audit both directions and suppress IP/LAN/STUN advertisements/fallback in Tor sessions.
If this seam fails compare croc/Rust; if later receipt is selected evaluate an
encrypted-store protocol such as XFTP with a concrete retention/deletion contract.
No new cryptography or actual sends to friends are authorized by feature development.

## Optional local scanner — deferred 2026-10-17

The user approved preserving P-047 as deferred optional work and removing it as a
prerequisite for P-048/P-051. Current SPEC B-10/B-11/D-4 governs **Not scanned**
disclosure and unchanged validation, raster and retirement requirements. The
following research describes a possible future provider, not a current blocker.

A lightweight local scanner is a goal to test, not a verified product. No official
Android ClamAV Lite SDK has been established. libclamav-only removes tools/daemon;
it does not establish small full-definition memory. Termux demonstrates an Android
port, not pURL JNI, all-ABI/API26/page-size compatibility or affordable runtime.
Upstream standard-definition recommendations of 3 GiB RAM and 5 GiB disk concern
desktop/server applications and are not pURL measurements.

Full maintained ClamAV definitions and a curated subset make different coverage
commitments. Any narrower commitment must be explicit, including its maintainer.
Parser validation, native derivative construction and YARA rules alone are not full
antivirus. Scan decoded bounded content as appropriate, not only raw encoded bytes.
Display coverage and “No threat detected”; never equate that with safe content.

Pin engine/definitions/license, independently budget engine/load/update versus
payload, and test cancellation/crash/limit/error handling in an owned process.
Definition authentication, atomic replacement/previous generation, freshness and
old-result reuse need exact policy. Private bytes/hashes/URLs never fall back to a
cloud scanner. Update traffic must follow its selected routing policy; a separate
updater cannot be assumed to inherit pURL's OkHttp route. If a future scan is explicitly requested, failure blocks that requested action;
absence of a provider is **Not scanned**, not a successful scan or a feature-wide
mandatory dependency.

## Acceptance boundary

The goal finishes only when agreed behavior is implemented, meaningful positive and
negative/lifecycle/data/privacy checks support each claim, independent implementation
reviews pass, documentation matches, and local integration preserves existing owners.
Unresolved exact contracts stay visible; a prepared flow or discarded failed cell
cannot be counted as implementation. Release execution is not a completion condition.
