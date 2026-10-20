# P-053 DNS containment: bounded architecture decision

Current direction (2026-10-19): **user selected truthful DNS warnings and
coexistence with their existing VPN** when supported in-app containment without
occupying the VPN slot is unavailable. Retain B-13's passive VPN observation and
DNS Not tested; do not enable a production VPN or select a replacement engine.
Further VPN-trial extensions are no longer selected. The unbuilt pending-query
extension is preserved in `.scratch/p053-unselected-pending-dns-1/`; only its own
deltas were removed, keeping all measured diagnostics and the compiled final-checker
correction. A fresh exact1.17.1 public-API audit found no DNS policy hook in the
inspected classes; that is not proof of every provider/API being impossible.
The earlier “warning alone cannot finish” statements below are historical scope,
superseded by this explicit later user decision. Active leak checks remain a
separate B-13 capability; merely mentioning Mullvad's website selects no endpoint.

Historical approval: **emulator-only feasibility trial** (2026-10-18).
The explicit reply was “Approve emulator-only DNS-VPN trial”. This authorizes the
disposable-emulator diagnostic described here, including its VPN consent. It does
not authorize production VPN enablement, phone changes or a SPEC amendment.
The excluded diagnostic is implemented. The corrected first Direct/resolver stage
has [scoped actual runtime evidence](../verification/P-053-dns-vpn-feasibility.md)
on API36/x86_64/4KiB/WebView133. This is neither actual I2P composition nor
production containment acceptance; all later gates below remain.

## Concrete current boundary

The measured defect is page-generated static/dynamic DNS hints reaching the system
resolver with I2P/Tor selected, including scripts-off static hints. The actual
P-046 experiment had positive Direct/resolver controls and zero destination-adapter
requests. SOCKS hostname delivery does not intercept this independently exercised
path. The exact peer/renderer/controller and scope remain in the
[P-046 DNS record](../verification/P-046-production-i2p-review/dns-observations.md).

The earlier local public-API audit used the same WebKit1.17.1 classes as this
worktree: SHA256 `ffaed65de4e54658cd2833f19827d165a5f9d70c126f74bcbf1d4bb91eba7e6f`.
Current public [proxy API](https://developer.android.com/reference/androidx/webkit/ProxyController)
documents a process proxy. The experimental
[speculative-loading setting](https://developer.android.com/reference/androidx/webkit/WebSettingsCompat#setSpeculativeLoadingStatus(android.webkit.WebSettings,int))
does not document a DNS deny/route callback. No supported resolver-policy hook was
identified in the inspected exact API surface. This is a bounded finding, not proof
that every technique or future provider API is impossible.

Current inspected Chromium
[network-hints source](https://raw.githubusercontent.com/chromium/chromium/main/components/network_hints/browser/simple_network_hints_handler_impl.cc)
marks the lookup speculative and calls the storage partition's NetworkContext
ResolveHost, separately from preconnection. This supports the causal distinction,
but is not the installed provider's exact binary/source identity. Retrieval of the
older133.0.6943.137 tagged file was unavailable. Actual current guest-process/
resolver ownership still needs controlled observation; do not invent UID attribution.

The existing notice remains accurate. Updating it alone cannot finish P-053 DNS.
Repeated header/script/proxy-only experiments without a new mechanism are not useful.

## Recommended next discriminator: app-only DNS-VPN feasibility

**Approved scope: disposable-emulator feasibility check.** Retain the existing
renderer/adapter/broker/Tor/I2P transport owners.
Add no alternative browser, gateway, remote resolver, packet-to-SOCKS stack or
third-party application. The diagnostic would ask Android to direct the selected
test application's resolver traffic to owned synthetic DNS addresses and consume/
refuse those packets locally. It must not forward hidden-network names elsewhere.

[VpnService.Builder](https://developer.android.com/reference/android/net/VpnService.Builder)
supports application selection, explicit DNS servers and IP routes. Those primitives
motivate a DNS-only-route experiment with both address families; they do not prove
containment. Avoid an ordinary default-route VPN in this first discriminator:
that introduces a TCP packet stack and embedded-Tor socket-protection dependencies.
Prove actual TCP route preservation and reject this candidate if DNS policy falls
back, private/encrypted DNS bypasses it or relevant engine traffic escapes it.

Tradeoff: Android's [VPN guide](https://developer.android.com/develop/connectivity/vpn)
requires user preparation/consent and permits only one active VPN per user/profile.
Even a DNS-only VPN uses that slot and can conflict with an existing VPN. No
physical-phone VPN, global resolver, Private DNS, account or user network setting
will be changed for this proposed check. A disposable test environment must have
no conflicting VPN; never replace another configured/active VPN automatically.

### Focused test and admission plan

1. Use an explicitly opted-in diagnostic component excluded from ordinary APKs,
   with bounded buffers, one TUN reader, no forwarding worker/queue, an absolute
   test deadline and original descriptor/worker closure checks. Run through the
   resource-aware runner; do not lower memory or emulator admission guards.
2. Record actual SDK/ABI/page size/provider, allowed-app UID policy, network/VPN/
   resolver configuration and owned TUN identity. Preparation itself authorizes
   neither I2P Start nor a destination. Establish VPN configuration *before* a
   separately confirmed fresh I2P Start: a network change cannot preserve old
   generation authority or trigger automatic restart.
3. Reuse existing synthetic hint documents and observer receipts. Require current
   unguarded resolver and Direct renderer positives that detect the original leak,
   with clear time/name attribution and a healthy bounded independent observer.
4. Check static hints with scripts off/on and dynamic hints with scripts on, actual
   admitted I2P and its unavailable/retired cases. No executed document is invented
   before route admission. Capture owned TUN queries and external resolver sends;
   positive DNS arrival at the guard plus attributable external absence is stronger
   than an empty capture. A missing positive control is inconclusive, never pass.
5. Require actual I2P TCP page/native/adapter controls, current native leases,
   no fallback, original Stop and independent capture cleanup. Trace actual DNS
   ownership/configuration; packet absence or selected-app configuration alone
   cannot establish coverage. Add the approved API30/current-Android evidence before any claim; retain older
   API26 observations only as historical evidence.
6. Check denial, cancellation, revoke/interface loss, network replacement and
   teardown. Interface removal restores ordinary networking; no claim of a safe
   crash/revoke window without evidence. This can disqualify the DNS-only candidate
   or require a stronger architecture decision. Do not label other system services
   or all DNS mechanisms protected from the limited experiment.
7. Stop after the discriminating evidence. If the candidate works, present a
   concrete production lifetime/consent/conflict/refusal design and SPEC amendment
   before enabling it. If it fails, preserve the negative result and reconsider
   the mechanism; no repeated unchanged probes, silent broad VPN or provider swap.

## Alternative direction

An engine-owned resolver/hint admission control could preserve the user's existing
VPN slot, but no supported stock-WebView hook has been identified. A maintained
provider/engine change has separate security-update, distribution, inspector/body/
form/MHT and compatibility obligations. Existing P-018–P-021 evidence must guide
that decision; an external browser or a generic engine swap does not satisfy this
goal's preserved in-app features. An upstream supported API would also be a viable
dependency, but is not currently available to this worktree.

The full goal is unchanged. If the user declines VPN work, investigate an approved
engine-level direction or report the precise unresolved dependency; do not mark
DNS complete by preserving a warning or shrinking P-053 to labels.

## Why this requires a decision

The original request requires approval before a new architecture/contract change.
SPEC B-13 currently says pURL neither supplies nor controls a VPN. Therefore the
proposed diagnostic is explicitly opt-in and cannot become production enablement
or a changed privacy promise by implication. The remaining debugger/archive/
compatibility work is already authorized and can continue while this is decided.

## Actual fresh-bootstrap blocker (2026-10-19)

[The original-owner discriminator](../verification/P-053-dns-vpn-feasibility.md#fresh-original-i2p-bootstrap-discriminator--incompatible-2026-10-19)
completed and confirms the all-refusing guard breaks fresh I2P: unguarded seed
resolution returns4 addresses, but the fresh private worker's original A/AAAA
seed queries reach/refuse in TUN, startup stops at https-fetch, original worker/
writer/naming/native ownership retires, and unenrolled identity is preserved.
The negative test passes; guarded bootstrap is incompatible. Do not ship this
candidate unchanged, weaken the bootstrap policy, reuse caches as proof, or allow
TUN packets merely because their domain equals the seed.

## Proposed emulator-only network-bound seed resolver extension

**Status: approved for the emulator-only extension, 2026-10-19.**
The user answered “Approve emulator-only extension” to the exact scope below.
The approved experiment refuses DNS and introduced no bypass/forwarding path.
The approved extension changes the legitimate engine resolver's network binding;
this approval satisfies the original architecture gate for this experiment only. This is not a
production VPN or B-13 amendment proposal and authorizes no phone/system-VPN work.

Prefer the smallest original-owner change: keep Android's resolver and the original
private counted TLS/fetch owner, but resolve only the one fixed bootstrap hostname
on an exact, captured, still-current underlying Network. Android documents
[Network.getAllByName](https://developer.android.com/reference/android/net/Network#getAllByName(java.lang.String))
as resolving on that Network, and
[DnsResolver's network argument](https://developer.android.com/reference/android/net/DnsResolver)
as selecting a query network. These contracts motivate an emulator discriminator;
they do not prove VPN bypass permission, original query retirement or containment.
No new raw DNS implementation, DNS server, gateway, TCP stack or provider swap is
selected. If these public APIs cannot work with unchanged VPN policy, stop and
report that result; do not silently add protected sockets or a generic forwarder.

The exact approved scope is:

1. Capture the owned underlying network identity/capabilities before creating the
   trial TUN. Retain the same actual unmetered/validated admission requirements.
   Establish guard before a fresh separately confirmed I2P Start. Bind any trial
   resolver permission to that actual preparation, original worker/generation,
   one original fetch slot/window and captured network. A hostname/label, Intent,
   renderer boolean or saved setting cannot mint this capability.
2. In the excluded, source-pinned diagnostic only, adapt the original counted TLS
   resolver for the literal existing seed host/port. Preserve HTTPS URL/SNI,
   standard platform trust/hostname checks, signed/fresh SU3, original selected
   address/no racing/retry/fallback, byte controls and physical retirement. Keep
   the existing30second fetch window/independent watchdog; add no worker/queue or
   automatic timeout continuation. Lost/stale network/guard/preparation refuses.
   No arbitrary host resolver API or reusable per-page bypass is introduced.
3. Keep TUN's page/native/system hint policy refusing, even for a manual page hint
   naming that same seed. Use positive before/guarded/after resolver observations
   and actual DNS ownership/network facts. Require real fresh engine readiness,
   explicit Load, original adapter/native route/page controls, then original Stop,
   Binder/kernel/writer/naming/native and resolver retirement with no replay.
   Cached seed/peer state cannot stand in for fresh bootstrap.
4. Preserve identity/names and all finite bounds, using new owned read-only
   API30/current-Android cells one heavy job at a time under existing8GiB/5-6GiB/
   CPU300% caps. Do not reset partial initial authority if an attempt fails. Refuse
   an existing VPN and ask actual emulator consent. Never touch the phone, user
   PrivateDNS/global network settings, production dependency or ordinary APK.
5. Keep this prototype excluded via explicit init script, pin original source/
   one resolver-adapter delta and actual artifacts. Clean/rebuild/inspect ordinary
   exclusion afterward. Stop on unsupported APIs, missing ownership or negative
   evidence; no unchanged retry, load/heap benchmark or implicit next architecture.

Success would establish only that this scoped legitimate bootstrap path can
compose with refusal of the measured hint mechanisms. Production VPN consent/
single-slot/conflicts/lifetime, all actual DNS sender paths, encrypted/PrivateDNS,
revocation/crash gaps, finite original query cleanup and final independent review
still require evidence and a separate concrete production contract decision.
Declining this extension leaves DNS unresolved; continue other authorized P-053
work and assess an explicitly approved engine-owned alternative without calling
warning-only behavior completion.


### Approved extension outcome to date

The public Network path worked in the original fresh I2P worker on the scoped
API30 and API36 cells: signed bootstrap, explicit real page and original Stop/
retirement succeeded. API30 WebView83 did not supply the required page-hint TUN
receipt and its combined test fails. API36 WebView133 supplied8 seed-hint A/AAAA
refusals while the separate original worker resolved the same seed on its exact
captured underlying Network and reached the real page; that functional method
passes. [Exact evidence](../verification/P-053-dns-vpn-feasibility.md) preserves
both results/artifacts/source closures. This narrows the compatibility blocker;
it does not grant production VPN/B-13 approval. Attributed original outside DNS
observations/query cleanup, adverse network/guard loss, revocation/crash and the
other existing production gates still need evidence and a concrete later decision.

### Read-only check of isolated-host prerequisites (unselected, 2026-10-19)

A separate display process alone is not a DNS mechanism. Android's
[SurfaceControlViewHost](https://developer.android.com/reference/android/view/SurfaceControlViewHost)
API30 supports embedding a view and forwarding input across processes; it does not
establish network confinement. P-047's isolated numeric-socket component evidence
does not establish that a complete WebView host can initialize there or that its
resolver/child/service paths are contained.

Pinned Android11r48
[WebViewUpdateService](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-11.0.0_r48/services/core/java/com/android/server/webkit/WebViewUpdateService.java)
explicitly publishes its Binder with isolated callers allowed. Therefore a blanket
Binder-unavailability objection would be incorrect. Provider startup, filesystem,
other services and child-process capabilities still require separate evidence.
The pinned83
[AwBrowserProcess](https://chromium.googlesource.com/chromium/src/+/refs/tags/83.0.4103.106/android_webview/java/src/org/chromium/android_webview/AwBrowserProcess.java)
and [PathUtils](https://chromium.googlesource.com/chromium/src/+/refs/tags/83.0.4103.106/base/android/java/src/org/chromium/base/PathUtils.java)
initialize app-private data/cache directories and take a data-directory lock.
Changing a suffix does not grant an isolated UID access to those paths.
Current [ProcessGlobalConfig documentation](https://developer.android.com/reference/androidx/webkit/ProcessGlobalConfig)
requires usable directory permissions and startup-feature support for custom base
paths; its API is not evidence that the old installed provider supports that flow.

These are source prerequisites and an inference about what a feasibility check
would need, not installed-binary identity or a successful isolated-host/DNS result.
Pinned receipts and bounded source observations are retained under
`.scratch/p053-dns-isolated-host-source-1/`. One133 source request returned503 and
was not retried or substituted. No isolated WebView architecture, provider switch,
new production VPN contract or implementation is selected by this read-only work.
