# P-061 slice 2 cross-app access investigation

## User clarification after the investigation

On 2026-11-15 the user clarified that other apps must retain their ordinary
routing, while preventing deliberate use of pURL's proxy may be unnecessary.
The agent had introduced exclusive app access as an additional requirement.
That assumption made the measured result appear to block the prototype.

The cross-UID result and direct controls below stand. Exclusive proxy access
is an optional, undecided design choice. It does not require a stream-transport
rewrite before the planned lifecycle and viewer work. Retain the current
embedded SDK for the next slice and verify that Nym remains opt-in for pURL's
selected requests. Active-VPN coexistence still needs its planned observation.

## Observed result

On 2026-11-15 the Nokia G60 5G/API34/ARM64/4KiB test demonstrated
cross-app use of the embedded SDK's loopback SOCKS listener.
The owner UID was10939 and the separate peer UID was10940. Both were
disposable packages with INTERNET and ACCESS_NETWORK_STATE and no shared UID.
They used the workstation's debug signing key. A single different-UID
counterexample establishes that this listener is accessible beyond its owner.

The peer carried no native Nym library. Given127.0.0.1:31561, it completed
HTTPS IP echo in1325ms and observed the owner's Nym exit IP. That IP also
matched the selected requester in the retained official public directory
snapshot. Peer direct controls before and after returned the original direct
IP in295ms and245ms. The owner's direct controls before and after agreed.

The owner established its route before the peer and successfully queried the
same exit after its120-second hold window in1396ms. The peer interval was
entirely inside that window. After owner disconnect, the SDK listener refused
connection and its fresh proxied request failed without an HTTP response.
Both force-stop and uninstall operations completed without cleanup errors.

The result proves that another app can explicitly borrow the current SDK
listener. Its ordinary requests kept their direct route in this cell. Both
diagnostics reported Wi-Fi and no active VPN. Active-VPN coexistence, existing
third-party apps and other Android/WebView cells were not exercised.

## Reproduction and artifacts

Use [the diagnostic instructions](../../tools/nym-prototype/README.md) after
obtaining approval for both disposable apps and their own report files.
The approved packages were `crypto.crab.app.purl.nymprobe` and
`crypto.crab.app.purl.nympeer`. Device operations queried only those packages,
ran their instrumentations, read their own no-backup reports and removed them.
Neither diagnostic has an Activity or launcher UI.

Successful run3 is retained under `.scratch/p061-slice2-phone-3/`.
It includes both reports, APK hashes, source hashes, instrumentation output,
cleanup records, a sanitized summary and selected public requester metadata.
The peer experiment ID and device monotonic timestamps are correlated with
the owner's window. Raw IPs and bodies stay in ignored local evidence.

- Owner APK SHA256 `2df60829c79dc35f60579345f95bfa99211f48b204feeaa6b864a37242fa1648`.
- Peer APK SHA256 `bf1444d982316ee4897f52f96e09898e9d26d3369c73afc0c43680dde0b73ac5`.
- Native library SHA256 `e56e4309429d0c9e6f4bfe8492303e3b881069eb27ab90fa846e410ce85add3b`,
  unchanged from slice1.

Both debug assemblies and lints passed, with zero errors, two owner metadata
warnings and three peer metadata/target warnings. All27 host tests passed
(13 existing and14 cross-app tests). Checks include equal-UID refusal, stale
window/session refusal, changed direct-route refusal, timeout as inconclusive,
HTTP error as a response rather than confinement, and cleanup of the second
package after a failure cleaning the first. The shared OkHttp helper was
checked against the reviewed slice1 implementation after extraction.
The measured APKs are unchanged after the host-only review corrections below,
and the current classifier accepts run3.

The ordinary clean APK rebuild passed. Manifest, every DEX and archive
native-library paths exclude both diagnostics and the shared probe class.
Ordinary APK SHA256 remains
`68036cd1cd3f20a675ebfb6e7e5c96e6ef69c786fead01b6d9e23b0fa9e9c6de`.

## Failed attempts retained

- Run1 stopped during readiness polling before a peer request. ADB exec-out
  returned a missing-checkpoint message with status0. Polling now treats the
  exact not-yet-created own report as pending while rejecting malformed JSON.
  A regression covers that distinction. Both packages were removed.
- Run2's owner selected a requester whose first Nym IP-echo request timed out
  after120013ms. Direct controls were200 and SDK startup2344ms. The peer was
  never launched. Both packages were removed. This is an unavailable positive
  control, with no cross-app isolation conclusion. Run3 used a fresh normal
  SDK selection and completed the measurement.

## Source investigation and proposed next step

The pinned `nym-socks5-client-core1.21.6` starts its listener with
`AuthenticationMethods::NoAuth` and an empty allowed-user list. Although
internal username/password handling exists, the public `Socks5` configuration
exposes no authentication fields. The measured result agrees with this source.
See [listener construction](https://docs.rs/crate/nym-socks5-client-core/1.21.6/source/src/lib.rs)
and [configuration](https://docs.rs/crate/nym-socks5-client-core/1.21.6/source/src/config/mod.rs).

| Option | Consequence for the next experiment |
| --- | --- |
| Expose authenticated-only admission in the SDK/core | Requires maintaining a dependency change, an app-private credential path, checks for omitted/wrong credentials and refusal of any alternate unauthenticated protocol. The shipped high-level API does not configure this today. |
| Official smolmix streams behind a pURL-owned JNI adapter | Avoids this SDK TCP listener by exposing app-owned stream handles. It requires explicit read/write/close/cancellation and hostname-resolution integration. pURL already has a StreamConnector seam. |
| Add a front proxy while retaining the original open SDK listener | The measured peer can still bypass the front proxy and use31561. This alone would leave the observed access path open. |

These are optional alternatives if exclusive proxy access is later selected.
The agent's earlier recommendation to require a smolmix experiment before
viewer work is superseded by the user clarification above. The existing
[StreamConnector](../../app/src/main/java/crypto/crab/app/purl/ui/web/NativeRouteBroker.java)
is an integration option, and the official TCP stream API is documented in
[Nym's smolmix guide](https://nym.com/docs/developers/smolmix).
This is a proposed transport revision, not a measured confinement result.
Ordinary routing of a separate app should also be observed during viewer integration.

Independent slice2 review passed after the host corrections below.
The original listener permits deliberate cross-app use. Restricting that use
remains an optional decision.

## Independent review round 1

Fresh-context reviewer `/root/p061_slice2_review`, gpt-6-astra/high, returned
REWORK for staged tree082b86347770d22ceba6cc1de30c21d3d7e4f3e8.
It independently confirmed the actual cross-UID result, existing host tests,
both cleanup receipts and ordinary APK hash. Its blocking finding reproduced
a definitive INSTALL_FAILED_ALREADY_EXISTS race where pre-install ownership
bookkeeping could remove another run's peer package.

The host now claims cleanup ownership only after confirmed install success.
Definitively rejected installations are preserved. Indeterminate timeouts are
recorded locally and preserved for explicit disposition, without force-stop,
report access or uninstall of the unconfirmed package. Mocked actual main()
tests cover both collision and timeout, cleaning only the confirmed owner.
All27 host tests pass. Re-review is pending. No additional phone run is needed
for this host-only correction.

## Round 2 reassessment and correction

The same Astra/high reviewer returned REWORK on staged
tree9a837d7d7359b30d104a9369f02d966b9f725e66. Package Manager defaults can
replace an existing same-signed installation even without lowercase-r, so
return0 did not establish a new installation as the revised ownership model
had assumed. The original preflight is separated from installation by a race.

An explicit create-only install fixes admission at that boundary. A host lock
alone would cover only cooperating callers. Both diagnostic runners now pass
uppercase `-R`, preserve rejected or indeterminate outcomes and claim cleanup
only after successful create-only installation. Host regressions assert that
option on both actual slice2 install commands and the slice1 runner. All27
tests pass. Android14's implementation confirms that `-R` disables replacement.
See [Package Manager's install parser](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/services/core/java/com/android/server/pm/PackageManagerShellCommand.java).
This changes host admission only. The saved Android artifacts and measurement
remain unchanged.

Round3 returned APPROVE from the same fresh-context reviewer
`/root/p061_slice2_review`, model `gpt-6-astra`, high reasoning effort, for
staged tree2bae0dbf2ab3a67a337c550f44a9038ac35232e9. It reran all27 host
tests, checked the actual create-only command assertions and verified the
patch identity. It found no required checks remaining for this bounded
investigation. Re-review used saved evidence and made no phone or network
calls. Approval covers the measurement and host harness. At that review,
app-private transport admission and active-VPN coexistence were listed as open.
The later clarification above makes exclusive admission optional, while
active-VPN coexistence remains unverified.

The4KiB page-size fact above comes from slice1's observation of this same
Nokia. Slice2 did not read a WebView provider and performed no WebView work.
