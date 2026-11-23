# P-061 slice 5: phone behavior, DNS and resource observations

The user authorized slice5 in the existing worktree, keeping all phone restrictions.
This remains an excluded feasibility diagnostic using official Nym SDK1.21.6,
not a shipping route, backend, product-spec amendment or phone-wide VPN.
Only the approved disposable owner package is needed for these cells. The
previous peer observations belong to slices2/4 and are not silently repeated.

## Scope and reproduction

See [the diagnostic operator flow](../../tools/nym-prototype/README.md#slice5-phone-cells).
The Nokia G60 5G reports Android14/API34 through the probe. Earlier ARM64/4KiB
observations remain historical facts; no new phone-wide inventory was taken.
The APK declares only INTERNET and ACCESS_NETWORK_STATE. Host commands query
only the exact diagnostic package, install create-only with `-R`, read only its
`no_backup/slice1-report.json`, then force-stop and uninstall confirmed ownership.
Rejected/uncertain installations are preserved. No logs, provider files, other
apps, permission controls or network settings are inspected. Normal framework
private WebView storage belongs to this disposable app and is removed on uninstall.

A non-exported Activity holds its original lifecycle owner. Background/Destroy
and loss of the captured default Network close the captured Nym generation;
callbacks never find a replacement session, Start or Load. Fresh explicit
recovery waits for original request/broker retirement, renderer destruction,
actual proxy-clear completion, original Binder death and SDK-listener refusal.
Network and Activity loss are distinct experimental causes. Old Activity callbacks
are also invoked as labelled controlled checks against a fresh owner.

Native100%/200% status previews are own-View PNG draws transported in the same
approved report; no phone screenshot is used. The user explicitly approved
`.scratch/p061-slice5-preview-2/` previews before independent review. The longest
Wi-Fi waiting message fits the measured Nokia viewport. This is temporary English
diagnostic UI, not production theme/localization/accessibility admission.

## Recorded observations

### Background and request timing

`.scratch/p061-slice5-background-1/` completed. Actual Activity Stop closed the
original route and owned cancellation of the original held-header request before
its finite barrier expired. Actual resume performed zero automatic Loads/control
requests. Explicit recovery created a fresh generation; an old Activity callback
could not revoke it. The recovered scripts-off viewer rendered the same Nym exit
through native WebView and intercepted OkHttp resources. Both original processes,
callers, adapters, renderers and proxy leases retired; the disposable app was removed.

Nym startup observations were2274/2792ms and Stop55/47ms. Small IP-echo HTTPS
requests were352/319ms Direct,1529ms first Nym request,1390/1219/1580ms subsequent
Nym requests,2021ms after explicit recovery. These are single-device samples,
not guarantees. Each request deliberately uses a fresh HTTP connection/no cache;
"warm" refers to an already-ready SDK, not reused TLS or page/cache performance.
The diagnostic itself initiates explicit recovery; this does not admit automatic
production recovery or replay of a user's page/form.

### DNS

The user explicitly approved fresh names under
`dnsleak.dk-cph-conncheck-001.mullvad.net` and workstation retrieval of matching
Mullvad public connection-check records. The workstation never resolves phone
tokens. Each of five fresh tokens had observer404 before the phone experiment,
then200 records afterwards. The initial independent workstation calibration is
stored separately and uses its own token. There is no resolver reconfiguration,
STUN, capture VPN, packet capture or pURL server.

`.scratch/p061-slice5-dns-2/` completed. An explicit Android `DnsResolver` query
returned addresses; the SOCKS control sent an unresolved literal hostname to the
original SDK listener, with no HTTP/TLS payload. The authoritative observer saw
separate resolver IP sets for those controls. Static scripts-off WebView hints
before Nym, with Nym ready, and after Stop all produced matching observations.
**The Nym-ready WebView hint overlapped the Android resolver control, while the
Nym SOCKS control used a different resolver.** This is positive evidence of that
sampled system-resolver bypass, despite successful Nym TCP routing. A successful
page or empty OkHttp DNS callbacks does not establish WebView DNS containment.

Raw names, public resolver/exit IPs and responses stay in ignored local evidence;
committed text records only relationships/counts. This observer establishes the
sampled recursive resolver relationship, not packet-level attribution, all DNS
mechanisms, netd query retirement, every provider or every network. Missing
controls, overlapping resolver sets or absent Direct hint controls must remain
inconclusive; host regressions exercise these cases. The Android query uses the
API29-compatible callback overload and a fresh name with NO_RETRY, not newer
HTTPS-record APIs. [Android's DnsResolver reference](https://developer.android.com/reference/android/net/DnsResolver)
documents that API. Mullvad's [connection-check announcement](https://mullvad.net/en/blog/check-out-our-new-connection-check)
identifies the public service; the actual observer protocol is calibrated runtime
evidence rather than an assumed contractual API.

The first DNS attempt (`.scratch/p061-slice5-dns-1/`) failed at a nested main-thread
wait before completing the controls. It is preserved and supplies no DNS conclusion.
The corrected driver retrieves the owned container on main and performs attachment
from its worker. `ProbeMain` now refuses main-thread reentry immediately. Cleanup
removed that failed attempt's package as well.

### Remaining runtime cells

`.scratch/p061-slice5-network-1/` completed after the user cycled Wi-Fi.
The original default Network was lost; the first cause was NETWORK_LOST,
not Activity Stop. The original renderer refused a new Load, retired and cleared
before recovery. Validated Wi-Fi restoration performed zero automatic Loads or
control calls. Explicit recovery used a new Nym generation and rendered both
native/intercepted exit controls. Both original sessions retired and cleanup
removed the package. Restoration took longer than an immediate reconnect;
only the actual validated-network observation authorized the explicit test action.

The first resource attempt (`.scratch/p061-slice5-resource-1/`) expired before
observing USB unplugging. It measured no interval and cleanup removed the owner
without errors. Late physical-action replies were reconciled explicitly: the user
reconnected USB, a fresh create-only run was prepared, and the user confirmed
unplugging during that new ready window.

`.scratch/p061-slice5-resource-2/` completed only the stopped baseline:120862ms,
zero own-UID bytes. The first Nym HTTPS control then timed out at its40s bound,
before any Nym idle window. The Activity closed during failure cleanup; after the
user reconnected USB the host retrieved FAILED and independently removed the app.
The original Nym process/listener/callers/renderer/proxy retired. There is no valid
Nym-versus-baseline cost comparison from that attempt.

Its charge gauge stayed at4373000µAh/100% while discharge current was negative.
That plateau must not become a zero-battery-cost result. The corrected sampler
marks full/unknown gauges unusable independently of USB charging, retains the
failed startup/control counter samples and records network events even on failure.
The user then confirmed VPN connection manually. `.scratch/p061-slice5-vpn-1/`
completed with VPN transport observed on the probe's own effective Network at both
endpoints. Direct requests remained on that ordinary VPN route, while the Nym
IP control and both scripts-off viewer paths rendered a different exit. The route
retired and cleanup removed the app. This is coexistence on that selected VPN/
Nokia combination, not inspection of its app/configuration or universal VPN support.
Nym startup was3663ms; sampled Nym HTTPS calls were1639/2154/3239/1410ms.

After the user manually disconnected VPN, an explicitly labelled USB-attached
data-only run was started. It retains the same finite Wi-Fi/no-VPN own-UID
windows and HTTPS positive gate. It supplies no battery-cost estimate. That data
window completed in `.scratch/p061-slice5-resource-3/`:

| Interval | Elapsed | Own-UID bytes | Battery comparable |
|---|---:|---:|---|
| Nym stopped, before |120.864s|0|No|
| Nym ready, idle |180.061s|44,264,542|No|
| Nym stopped, after |120.903s|0|No|

The Nym interval averaged14.75 decimal MB/minute (about1.97Mbit/s) in this sample.
No website load was initiated during that interval. These counters include the
SDK's cover/control/maintenance activity and platform traffic charged to this UID;
they cannot identify every packet's role or include system-resolver/other-UID data.
Do not promise an hourly rate or generalize to every SDK/network/profile.
From pre-start to readiness the UID accrued1,423,303 bytes over4059ms; the first
HTTPS control added426,783 bytes over the next1978ms. Those pre-window amounts
mix startup, cover/control and the request; they are not website payload sizes.

Wi-Fi was observed before/after without VPN and the original network-loss latch
remained untriggered. The SDK supplied a normal Disconnect receipt at explicit
Stop; original Binder death, listener refusal, caller/adapter retirement, renderer
destruction and proxy clear were all observed. An earlier SDK death/forced
retirement cannot certify this interval. The following stopped window observed
zero own-UID bytes. Cleanup removed the app without errors. Charging/full-gauge
conditions remain excluded from any battery estimate; neither zero drain nor a
daily battery-life projection is established.

## Checks and review

Initial candidate: focused debug assembly/lint pass (the existing missing diagnostic icon and backup
metadata warnings remain). There are25 passing JVM cases; focused host negative checks cover observer and
retirement/cleanup/identity refusal (92 passing host cases).
The ordinary clean debug build passed. All eight DEX files, the actual manifest
and native entries contain no diagnostic markers (ASCII or UTF16). Its SHA256
`68036cd1cd3f20a675ebfb6e7e5c96e6ef69c786fead01b6d9e23b0fa9e9c6de`
is byte-identical to the slice4 ordinary artifact. The implementer correction check covered original callback capture, fixed route/
renderer retirement, exact phone access, partial/failed observation refusal,
no-replay counters and the full-gauge exclusion. Approved native UI source/strings
are byte-identical to preview2. Independent fresh Astra/high review is pending;
no final review verdict is claimed.

## Recommendation under evaluation

The measured SDK path supports continuing with a small pURL-owned adapter over
its official embedded client, using prior art as lifecycle guidance rather than
requiring a Zingo or Stargate dependency. Rewriting the transport has no measured
benefit in these completed cells. Current evidence supports real routed requests,
fixed original ownership and explicit recovery on this Nokia, while preserving
the earlier native-disconnect failure and private-process retirement boundary.
Production integration remains a separate decision with its own UI/spec approval
and route/lifecycle/form/archive checks. Credential-free success in these runs is
not a guarantee of future free bandwidth or network availability.

A future route must retain the measured DNS warning and no-direct-fallback/lease
boundaries. This experiment supplies no complete-DNS guarantee, production VPN,
new isolation from deliberate other-app proxy use, general browser parity or
all-device/16KiB assurance. The measured default SDK idle data use is substantial for a phone. Proceed only
with a separately selected, explicit opt-in integration plan that addresses data/
power expectations, Start/Stop ownership and the measured DNS bypass. Do not
silently enable a persistent mixnet client or claim VPN-equivalent privacy from
these results. Battery cost still needs a suitable unplugged, non-full, calibrated
gauge interval if the product decision depends on a numerical estimate.

## Artifact identity

All rows below retain exact source-file SHA256 maps, native hash, run identity,
raw own-app report and independent host cleanup facts in their ignored directories.
Earlier cells are not relabelled as executions of a later APK. Resource3 records
the measured resource revision; the later corrected ownership APK is listed
separately. Current stricter host validators also accept the completed earlier
receipts. No native code/dependency changed.

| Local run suffix | Owner APK SHA256 |
|---|---|
|preview-2|`3f7636be7758cb86a2363e5d787917c4d2a3da966a0a24c0e5f1c2e60ecd961f`|
|background-1|`3f7636be7758cb86a2363e5d787917c4d2a3da966a0a24c0e5f1c2e60ecd961f`|
|dns-2|`0acb1897ae4c7c49db0f812ceaf8ad1c93a04de67d93cd986f93ceb08db35ef4`|
|network-1|`0acb1897ae4c7c49db0f812ceaf8ad1c93a04de67d93cd986f93ceb08db35ef4`|
|vpn-1|`85fcf23bafd3f98c660a1161f0f378a0e5edbea34edaf7a724badcc7c4e51117`|
|resource-3|`2330f8038d7e6c2f5ae26ff023e3373427671596e4c32193f0232cf1ce3f07e6`|

The unchanged ARM64 native library SHA256 is
`82d3d295ffd6f4999197007d5e7b480b914beca1c5b5f35d2ea415d0a9d3cc89`.
The final ordinary APK's eight DEX files, manifest and native entries were inspected
after its required clean rebuild: no diagnostic ASCII/UTF16 markers were present.
Only INTERNET and ACCESS_NETWORK_STATE appear in the diagnostic APK permissions.

## Independent review and ownership corrections

Round1: fresh Astra/high agent `/root/p061_slice5_review` returned **REWORK** on
`b264fd202b8aedbe2a1bdb0cc75b11cbad122a2c`. Its read-only checks independently
confirmed the historical measurements/artifacts and92 host/25 JVM results.
It found default replacement without old-network loss and unowned standalone
SOCKS controls. Those findings do not invalidate the saved stable-network data
or DNS observations, but prevent approval of the adverse ownership paths.

The corrected observer captures the original default before admitting a route.
A distinct default revokes that episode even without lost(original), records
NETWORK_REPLACED and never starts a client/load. A pure callback policy covers
handover, disconnection, registration race and closed/old-owner cases. The host
rejects resource/DNS intervals with a different-default event, including the
reviewer's synthetic counterexample. Actual recorded disconnection/restoration
remains a distinct accepted sequence.

Standalone Nym controls now register one-use permits against the original route.
Registration and revocation share the captured owner lock; revocation closes the
original generation before cancelling its registered Calls/sockets. Later warm
controls refuse before execute/connection. Caller retirement is required before
private-process slot release. The exact-name DNS socket uses the same owner.
Callback code does not resolve a later route. Real JVM HTTP cancellation tests
exercise both orderings, not just fake listener state.

`.scratch/p061-slice5-ownership-1/` completed on the corrected APK. Actual Activity
Stop cancelled the original held-header HTTPS control while its checkpoint was
live. The SDK listener was still open, yet all three later warm registrations
refused with zero connection/DNS events and no HTTP response. The first owner's
permit counts were2 registered/3 refused/1 cancelled, zero active at retirement.
A new explicit generation then completed HTTPS. A separately labelled controlled
default-replacement injection revoked it while the actual phone default stayed
unchanged; its late control refused. That second owner recorded1 registered/
1 refused/0 cancelled and zero active. This is a controlled callback-policy
integration check, not a claim that Android performed a real handover in this run.
Both original generations retired, and cleanup removed the package.

`.scratch/p061-slice5-background-2/` re-exercised actual Stop, original pending
viewer cancellation, explicit recovery/readiness and old-callback refusal, then
its recovery HTTPS control timed out. `background-3/` was refused during startup
because the SDK reported insufficient topology/valid mixing nodes. Both FAILED
runs are preserved and removed cleanly; neither is relabelled as full success.
They qualify network availability, not a direct fallback or production recovery.

Corrected focused assembly/lint and31 JVM cases pass;102 host cases pass.
The ordinary clean rebuild again passed with the same SHA256 and clean manifest/
eight-DEX/native exclusion. The approved Activity/strings remain unchanged.
`.scratch/p061-slice5-background-4/` subsequently completed actual background,
original pending-call cancellation, resume without automatic loads, explicit
recovery, old-callback refusal and both rendered Nym paths on the corrected APK.
`.scratch/p061-slice5-dns-3/` completed its app protocol with the owned socket,
but the independent observer and host assessments were INCONCLUSIVE_CONTROLS:
the remote DNS control stayed404 despite SOCKS connection success. It is not a
positive replication. DNS2 remains the supported original positive. All corrected
Android/native input hashes match the current files for ownership1, DNS3 and
background4. All confirmed installations were removed without cleanup errors.
The initial classifier replay accepted the app receipts but omitted DNS observer
classification. `.scratch/p061-slice5-rework-validation.json` preserves that earlier
app-only replay; it supplies no positive DNS3 assessment. Later observer-aware
replay must preserve both DNS2's positive and DNS3's inconclusive result. This does not turn the failed attempts into
successes or the earlier resource APK into a corrected-ownership execution.
Round2 independent review is pending.

Corrected `ownership-1` APK SHA256: `9579d0ed890a29074f89c64a5e0fc4c869b4a9eebf3352d050db2cd536f5c058`.

Corrected `dns-3` APK SHA256: `9579d0ed890a29074f89c64a5e0fc4c869b4a9eebf3352d050db2cd536f5c058`.

Corrected `background-4` APK SHA256: `9579d0ed890a29074f89c64a5e0fc4c869b4a9eebf3352d050db2cd536f5c058`.


Round2: the reviewer returned **REWORK** on
`9eb72dd772eaa347130fd8ef8dcd97c5917a1462`, confirming both first-round fixes and
102 host/31 JVM results. It identified the erroneous DNS3 replication statement
(corrected above) and a selected-recovery gap: observing validated Wi-Fi B did not
prevent later capture/use of C before the recovery owner was constructed.

The next correction carries immutable selected identity/Wi-Fi/VPN/validation
conditions into owner admission, checks them again immediately before SDK Start
and control registration, and checks them during sampling and DNS fixture entry.
Recovery receipts require that admission, the fresh owner's expected default and
the final default all match restored B. Older network1 observations remain historical
actual-disconnect/explicit-recovery evidence; their old schema cannot prove this
new selected-recovery gate. Controlled B->C refusal and B->B acceptance are exercised below; a new actual
network run records matching selected admission but an HTTPS timeout. A bounded five-second no-payload socket hold
provides the observer a longer positive-control opportunity, but never substitutes
SOCKS connection success for independent DNS records.


Selected-network correction checks: focused build/lint and34 JVM cases pass;
108 host cases pass. `.scratch/p061-slice5-ownership-2/` completed on APK
`e3f372219e6d483d8bf8770c72f9ebdea24c921e6fab677ce7e6d5e66aab3657`.
It retained both prior adverse-ordering checks and added a deliberately mismatched
selected identity. The matching selected identity admitted the second explicit
SDK/control; the mismatch was rejected at before-ui-and-sdk with no added route
or control calls. The three recorded admission outcomes were true/true/false.
This is a labelled controlled identity check, not a real cellular handover.

`.scratch/p061-slice5-network-2/` timed out before observing a user-operated
network loss; cleanup removed it. No new actual Wi-Fi recovery result is claimed.
That expired window was followed by the actual cycle described below. No new
positive DNS replication is claimed. Observer-aware replay explicitly returns the original
DNS2 positive and DNS3 INCONCLUSIVE_CONTROLS. The old application-only replay is
retained, not overwritten. Final review remains pending.


`.scratch/p061-slice5-network-3/` captured the user's actual Wi-Fi cycle. Original
loss revoked the first route; restoration caused zero automatic Loads/controls.
The recovery admission recorded exactly the restored selected Network, Wi-Fi true,
VPN false and validated true. SDK Start and control registration passed their
matching-selection guards. The recovery HTTPS request then timed out, so the app
correctly recorded FAILED and did not render a recovered page or perform a direct
fallback. Cleanup removed the package. This is positive evidence of actual loss/
selected-admission wiring, not a successful end-to-end recovered page. Matching
selected-network SDK/HTTPS admission is separately supported by ownership2's
second explicit generation; the mismatched identity refused before any added
SDK/control. Full successful actual-cycle delivery on this latest APK remains
unestablished, and public-network availability remains a material limitation.

`.scratch/p061-slice5-dns-4/` completed its app protocol and the five-second
no-payload hold. Its independent observer returned
**INCONCLUSIVE_UNATTRIBUTED_RESOLVER**: both explicit controls were observed, but
the hint resolver set did not overlap either observed control set. This is not
positive replication and is not proof of containment. Resolver-pool variation
is a possible explanation, not an established attribution. Observer-aware replay
preserves DNS2=SYSTEM_RESOLVER_OBSERVED_WITH_NYM,
DNS3=INCONCLUSIVE_CONTROLS and DNS4=INCONCLUSIVE_UNATTRIBUTED_RESOLVER.

`.scratch/p061-slice5-round3-validation.json` seals those observer/app results and
the actual matching recovery admission separately. The historical network1
original-disconnect event sequence still passes its sequence check; its old schema
fails the new full selected-recovery classifier because it cannot establish that
admission. No historical receipt is silently upgraded to a new producer guarantee.
The current ordinary clean artifact again matches its recorded SHA256 and has no
diagnostic markers. No phone manual actions remain requested. Round3 review pending.

## Reassessment after round3

The third substantive REWORK triggers the mandatory reassessment recorded in the
ticket, including renewed source comparison with Zingo/Stargate. No further local
flag patch was accepted as a substitute. The pre-change local overlap regression
failed with an identified monitor cycle; the revised overlap finishes. Queries,
cancellation and resource teardown now occur outside helper monitors, with an
original-epoch admission check and a retirement-completion fence.

Owned preparation stores the actual session and installs revocation before any
Binder wait. SDK START has an explicit post-binding/selected-network/one-use-epoch
boundary. A never-started bound service has its own receipt/retirement proof, not
fabricated listener/disconnect facts. The initial exact-package preflight found
USB unavailable and performed no package/file action. After the user reconnected
USB, the reassessed candidate passed42 JVM cases,112 host cases and focused
assembly/lint. Independent re-review remains open. The earlier measurements
remain historical; no new APK is substituted for their identities.

### Reassessed candidate verification

The final diagnostic APK SHA256 is
`48146060e1ba05c325ef5782f64433e55a754b48d4fa29090f643727ee637e5b`.
The following Nokia runs all use that artifact and have source/native input
hashes matching the reassessed candidate:

- `.scratch/p061-slice5-binding-2/`: BINDING_CELL_COMPLETED. Holding publication
  of Binder completion, then revoking the original epoch, produced zero SDK
  START messages. An authenticated original never-started service receipt,
  original Binder death and reply-thread/caller joins established retirement.
  The matching-owner case dispatched exactly one START and received the original
  service's start receipt before bounded retirement. This does not claim SDK
  readiness from a start receipt or listener refusal from an unstarted service.
- `.scratch/p061-slice5-ownership-4/`: OWNERSHIP_CELL_COMPLETED. Active control
  revocation completed before the held-header checkpoint was released; later warm
  registrations refused. Original resources and producer permits reached zero.
  Matching selected-network SDK/HTTPS admission passed; deliberately mismatched
  selection refused before UI/SDK admission. The earlier ownership3 attempt's
  HTTPS timeout remains preserved, with no success claim.
- `.scratch/p061-slice5-background-5/`: BACKGROUND_CELL_COMPLETED. Actual Activity
  Stop cancelled the original pending viewer work; resume performed no automatic
  requests. Explicit recovery rendered the native/intercepted controls and
  rejected predecessor callbacks. Both original sessions retired.

All three runs recorded successful owner uninstall and no cleanup errors.
`.scratch/p061-slice5-reassessed-validation.json` seals the report/APK/classifier
hashes, input matches and the unchanged independent DNS2/3/4 classifications.
These runs add no successful latest-code actual Wi-Fi-cycle page delivery or
battery measurement. The earlier network3 timeout and inconclusive DNS3/4 remain.

The overlap regression now also holds a readiness query pending outside the
control monitor: retirement waits for that original producer to finish even
before it has registered a Call. Cancellation effects run outside monitors and
have their own completion fence. START admission follows owned preparation,
post-Binder selection validation and a one-use original epoch claim. The brief
implementer correction check found those boundaries consistent with the revised
plan, with no source/UI/spec/native dependency change outside the diagnostic.

The unchanged approved Activity and string sources match preview2. A clean ordinary
`:app:assembleDebug` passed; its APK remains
`68036cd1cd3f20a675ebfb6e7e5c96e6ef69c786fead01b6d9e23b0fa9e9c6de`.
Actual manifest, all eight DEX files and native entries contain no diagnostic
markers. The diagnostic manifest still declares only the two approved permissions.
The native adapter remains
`82d3d295ffd6f4999197007d5e7b480b914beca1c5b5f35d2ea415d0a9d3cc89`.

### Final independent review

Round4 reviewer `/root/p061_slice5_review` (`gpt-6-astra`, high, fresh origin)
returned **APPROVE** on `c5219f9438e53c5be7552285d2d74a6931f91dd1` for this
excluded investigation. Both round3 blocking findings are resolved. The reviewer
reran112 host tests and eight focused JVM regressions, verified42 recorded passing
JVM results, matched all three final phone receipts/source/APK hashes and checked
ordinary artifact exclusion plus approved UI identity. It independently replayed
DNS2/3/4 and retained the historical data/battery/network limitations. No required
review check remains open for the investigation; production admission and local
integration are separate. The earlier pending-review statements above describe
their historical checkpoints, not the final verdict.
