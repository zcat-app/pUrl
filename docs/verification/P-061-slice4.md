# P-061 slice 4: one scripts-off viewer

## Scope and ownership

The user authorized the next slice in the existing worktree, retaining the
phone-access restrictions. Two slices remained at its start: viewer composition
and broader phone/privacy measurements. This slice remains an opt-in diagnostic,
not a shipping Nym route, product-spec amendment or UI change. It adds no Activity
or visible window. Production Direct/Tor/I2P components are unchanged.

The reference is Tor's fixed generation/client selection and process-wide
WebView lease. The diagnostic retains official Nym SDK1.21.6 and the reviewed
slice3 private-process lifecycle. Its small Java lease and HTTPS CONNECT adapter
avoid extending production route enums/coordinators before product admission.
Both intercepted OkHttp and native WebView TLS capture the same original Nym
session. Native TLS is not decrypted by the adapter. The only upstream dial is
the original numeric SDK endpoint; the public hostname is sent through SOCKS5.

A locally intercepted, inert HTML fixture under an exact approved HTTPS URL
contains distinct native and intercepted IP resources plus a zecsite resource.
The native resource is not intercepted. The other IP and website are actually
fetched through OkHttp and supplied as bounded plain text, with no display
refetch. WebView's find API checks two occurrences of the Nym IP with scripts
off. The website response is rejected if it contains that IP, avoiding attribution
from the wrong frame. A real origin-generated308 redirect and its final title
are checked through both the intercepted and native paths. Each request has its
own nonce; a preserved query must retain that request's identity.

The native adapter and interception policy admit only zecsite.org and
api.ipify.org over HTTPS/443. This narrower allowlist rejects private/local,
onion, I2P, wrong-port and unselected hosts before upstream work. It does not
classify every public address or establish remote DNS/rebinding containment.
Cookies and Safe Browsing are disabled only in this excluded diagnostic to avoid
admitting additional platform destinations. This supplies no production cookie,
header, URL-presentation, threat-detection or complete browser-privacy evidence.

A conflicting Direct viewer is refused before creation. Renderer admission closes
before cancellation. Original app HTTP work and broker tasks must retire, WebView
`destroy()` must return successfully and the actual proxy-clear callback must
complete before another owner. A missing or failed clear quarantines the slot;
cleanup cannot issue a second competing clear. Controlled barriers distinguish
Stop from barrier expiry at intercepted headers and an in-flight native TLS
handshake. These are labelled test checkpoints, not delayed destination servers.

The own-package numeric-loopback TCP canary accepts and closes without reading
payload or storing bytes. Direct native controls establish its health. A labelled
engine fault control uses the closed proxy endpoint with implicit loopback bypass
removed, targeting that exact canary outside normal destination admission.
This distinguishes observed direct TCP from refusal for that controlled case;
it is not a universal packet, DNS or system-service observation.

## Reproduction and phone restrictions

Use the commands in [the diagnostic README](../../tools/nym-prototype/README.md#slice-4-headless-viewer-experiment).
The two disposable packages and permissions remain:

- `crypto.crab.app.purl.nymprobe`: INTERNET and ACCESS_NETWORK_STATE;
  read only `no_backup/slice1-report.json`.
- `crypto.crab.app.purl.nympeer`: INTERNET and ACCESS_NETWORK_STATE;
  read only `no_backup/slice2-peer-report.json`.

The host queries installation status only for these exact IDs, preserves existing
installations, uses create-only `-R` and cleans up only confirmed successful
installations. Force-stop, own-report collection and uninstall are independent.
The existing peer runs during the120-second owner window while the WebView
override is active. After preflight, a720-second deadline covers install/instrumentation.
Independent cleanup has separate30-second operation timeouts and a final
10-second host-process wait. Both APK manifests
were inspected on the workstation and declare only the approved permissions.
The host does not inspect phone logs, provider/profile files, other apps,
permission controls or network settings. WebView uses its normal private runtime
storage inside the disposable app; uninstall removes that app-owned profile. The WebView user-agent is obtained from its own settings.

The recorded phone is the same Nokia G60 5G, Android14/API34, ARM64. The4KiB
page-size fact is the earlier slice1 observation, not a fresh phone-wide query.
Headless platform WebView initialization is normal SDK use inside the probe;
no browser app is opened. Raw public IPs and response bodies stay in ignored
local evidence.

## Preserved attempts

- `.scratch/p061-slice4-phone-1/`: direct IP succeeded, Nym startup reached
  readiness, then the first Nym IP control timed out at40012ms before viewer
  construction. Both packages were uninstalled. The peer was not launched.
- `.scratch/p061-slice4-phone-2/`: Nym IP succeeded in1426ms. The initial
  loadDataWithBaseURL fixture hit a destination refusal before resource traffic.
  The own callback report showed no HTTP or native resource traces. Correction
  uses an exact locally intercepted HTTPS fixture URL and separates unknown
  refused URLs from failures of intended resources. Both packages were removed.
- `.scratch/p061-slice4-phone-3/`: both IP frames rendered, the real308 and final
  HTTP200 were received through OkHttp, all nine denied CONNECTs were refused
  without upstream attempts, and the peer sequence completed in the active
  WebView window. The native redirect also produced its final page callback,
  but the expected URL incorrectly retained the other request's nonce. The
  bounded wait failed at90 seconds. A request-specific equivalent-redirect
  helper/regression corrects preserved/dropped query handling. Both packages
  were removed. This was a caller expectation error, not evidence of native
  network failure or successful full acceptance.
- `.scratch/p061-slice4-phone-4/`: pre-review full sequence returned
  `VIEWER_GATES_PASSED`. Both packages were force-stopped, their own reports
  collected and uninstalled with no cleanup errors. This predates round1
  causal/classification corrections.
- `.scratch/p061-slice4-phone-5/`: corrected owner reached Nym readiness,
  then its first IP request timed out at40008ms before viewer construction.
  Both packages were removed cleanly.
- `.scratch/p061-slice4-phone-6/`: ADB timed out during the create-only peer
  install. The confirmed owner was cleaned; the unconfirmed peer was preserved
  without report access, force-stop or uninstall. Subsequent approved exact-ID
  status queries reported both packages absent, allowing fresh guarded admission.
  No instrumentation was launched.
- `.scratch/p061-slice4-phone-7/`: the same peer-install timeout repeated.
  The confirmed owner was removed, the uncertain peer preserved, and exact-ID
  admission checks subsequently confirmed both absent. The user was asked to
  check the Nokia for a pending installation confirmation; no other apps,
  settings, logs or files were inspected. At that point, corrected runtime
  validation awaited that phone-side check.

The user subsequently reported a Google Play Protect warning offering to send
an app to Google, and declined that submission. The next guarded attempt
(`.scratch/p061-slice4-phone-8-preflight.txt`) found the
peer already installed and preserved it. The user explicitly authorized removing
only that peer and retrying. Force-stop/uninstall both returned0; the local
receipt is `.scratch/p061-slice4-authorized-peer-removal.json`. Run9 used the same
corrected artifacts after that approved cleanup and returned VIEWER_GATES_PASSED.
Both approved packages were removed with no cleanup errors. No Play Protect setting or
other app was inspected or changed by the agent.

Source hashes and APK/native hashes are retained alongside each run. Different
APKs test different revisions. No earlier partial run establishes later cases.

## Validation and remaining boundaries

The implementation uses the existing Rust/native artifact unchanged. AndroidX
WebKit1.17.1 is the repository's pinned version. The initial offline build lacked
four transitive AndroidX artifacts; an official repository fetch populated the
workstation cache, and later builds ran offline. An initial lint error found an
API33-only readNBytes call; a bounded API30-compatible read loop replaced it.

Final focused validation passed:

- Owner and peer debug assembly/lint; final owner lint has0 errors and the same
  two diagnostic backup/icon warnings. Both APK manifests declare only INTERNET
  and ACCESS_NETWORK_STATE.
- Nineteen JVM cases, including the eight prior lifecycle/barrier cases, local
  destination/redirect/lease regressions, request-specific query preservation
  the real bounded partial-header socket test and both first-close orderings
  of the per-session TLS Stop checkpoint.
- All69 host regressions, including24 slice4 receipt/ownership cases. The suite
  rejects a Direct interception receipt, wrong generation or native destination,
  missing retirement/clear witness, expired cancellation barrier, unproven
  canary health, cross-app control mismatch and HTTP response after SDK Stop.
- Ordinary clean debug assembly and actual manifest/eight-DEX/native-entry
  diagnostic exclusion. Ordinary APK SHA256 remains
  `68036cd1cd3f20a675ebfb6e7e5c96e6ef69c786fead01b6d9e23b0fa9e9c6de`.
  `.scratch/p061-slice4-ordinary.json` retains that inspection.
- All40 run9 input hashes matched the corrected Android/runtime experiment.
  A subsequent host-only consistency correction changes run-slice4.py and
  test_slice4.py; the other38 inputs, both APKs and native library are unchanged.
  The original source map and post-review-host-reclassification.json retain
  both identities. The stricter classifier passes the unchanged run9 reports.
  Run4 captured38 earlier inputs and remains separate evidence.

The corrected run9 owner APK SHA256 is
`c499872cdcd3a28f55ec3c322e9a45f9b98edc8d6da35cde5e794141e9741d13`;
its unchanged ARM64 library SHA256 is
`82d3d295ffd6f4999197007d5e7b480b914beca1c5b5f35d2ea415d0a9d3cc89`.
The peer APK SHA256 is
`59fd823a0dcecf43f81bb7ed81d8f5a57a4a92940f8baef951860b645e32c262`;
it contains no native Nym client. The owning UIDs were10958 and10959.
The probe's own WebView user-agent reports Chrome156.0.8078.47. No installed
provider-package discovery was performed under the phone restrictions.

## Corrected run9 observations

| Case | Recorded result |
| --- | --- |
| Composite renderer | One scripts-off headless renderer found exactly two Nym IP occurrences: one native iframe and one intercepted iframe. The intercepted IP returned HTTP200 in1734ms. Its distinct native resource used the same SDK generation through the CONNECT adapter, with2647 outbound and4013 inbound TLS bytes. |
| Second host and redirects | The zecsite resource returned actual308 in1816ms and final HTTP200 in1797ms. The separate native WebView redirect reached its own nonce-preserving final URL and matched the actual final document title. Its Nym tunnel recorded2702 outbound/9755 inbound bytes, with no OkHttp interception for that viewer. |
| Wrong destinations | Nine raw CONNECT cases (private/local, onion, I2P, unselected host and wrong port) returned403. Each has a refusal trace with no upstream attempt. Six labelled controlled redirect locations were rejected by the same URL policy before transport. These are controlled negatives, not hostile origin responses. |
| Conflicting viewer | A real Direct-viewer construction attempt received BUSY before creation while the Nym renderer held the lease. No Tor service or separate browser app was started. |
| Intercepted Stop | The actual headers-stage Call was cancelled before HTTP response delivery (962ms total Call duration). Its barrier remained live; the original producer drained before destruction/clear. |
| Native Stop | A real native tunnel reached the first server TLS handshake record (byte22), then Stop won the first-close guard and closed that exact original Session (connectionId1). Its receipt has tlsCheckpoint=true, closedByStop=true and independentClose=false; the barrier did not expire. Its trace recorded1827 outbound/3273 inbound bytes. This precedes HTTP response delivery; it is not a server-side delayed HTTP response test. |
| Controlled native fallback | Direct canary controls yielded2 accepts before the fault. The unavailable-proxy control yielded a browser network error and no additional accepts; the count remained2 through clear and the next one-second observation. Subsequent positive Direct controls raised it to4. |
| Cleared route | A subsequent fixed Direct WebView found the stable direct IP exactly once, after actual previous proxy-clear completion. It did not inherit the prior Nym route. All seven original renderers recorded successful destruction, original app-call/broker retirement and proxy-clear completion. |
| Other app | The separate peer kept the same direct IP before/after its deliberate proxy request while the owner's WebView override was active. Its deliberate proxy request matched the live owner's exit (1857ms), with different UIDs and both owner Nym controls coherent. This repeats the observed optional cross-app borrowing result. Both apps reported no active VPN. |
| Original client Stop | Normal SDK disconnect, original Binder death and listener refusal completed in38ms without forced retirement. The fresh stopped-proxy OkHttp control failed with SocketException in10ms and no HTTP response. Direct-before/after controls stayed equal. |

The SDK ready wait was3606ms. The owner IP controls before/after the window
completed in1823ms/1608ms. These are measurements of this run, not performance
or availability guarantees; the earlier40-second timeout remains evidence.

No all-device, all-provider, resolver or kernel-retirement claim follows from
these diagnostics. A successful WebView destruction API call is not proof of
renderer-process/kernel teardown. Native engine retries remain distinct from
the manually disabled OkHttp retry/redirect engine. The canary observes TCP to
one owned destination, including a one-second post-clear window; it does not
prove absence of all external direct attempts or late jobs. The peer establishes
its tested requests, not every other app's behavior. Unattributed system DNS and
platform-service routes retain the existing warnings and require slice5 work.
The diagnostic's synthetic plain-text handoff is not production B-8 integration.

## Correction check and independent review

The implementer correction check compared the completed diff with the selected
scope, checked generation/slot/cancellation/clear ordering, distinguished native
TLS from intercepted HTTP checkpoints and controlled from origin-generated
redirects, and matched source/artifact/cleanup evidence. No shipping code, UI or
product-spec content changed.

Round1 reviewer `/root/p061_slice4_review`, fresh-context gpt-6-astra/high,
returned REWORK for staged tree9feb66df37539841522d841d94e156dba36c1668.
It verified hashes/cleanup and identified three gaps: a broker-global TLS barrier
could claim an independently closed tunnel; the host accepted contradictory
DIRECT connect observations or HTTP denial instead of the required network
error; and optional cross-app borrowing had become a mandatory success condition.
The correction binds cancellation/first-close ownership to the original session,
checks actual connect/error receipts, and separates borrowing/refusal/inconclusive
observations from ordinary-route acceptance. All19 JVM and67 host regressions pass, including both first-close orderings,
actual-DIRECT/HTTP-denial counterexamples and separate peer refusal/timeout
results. The corrected full run9 passes with the exact original tunnel receipt,
40 matching input hashes and clean removal of both packages. Re-review is pending. The deadline documentation is also
corrected to distinguish preflight, install/instrumentation and cleanup waits.

Round2 from the same Astra/high reviewer returned REWORK on
tree51a4c2489ef4ecd209de3fcd04164cffc603767d for one host consistency gap.
The checker combined the expected authority/TLS bytes from any trace with Stop
flags from a separately selected trace; absent IDs could also compare equal.
The host now requires a positive integer original ID and the expected authority,
upstream attempt, successful SOCKS connection, positive bidirectional bytes and
checkpoint/first-close outcome on that same unique trace. Two new regressions
cover a wrong-host selected trace and missing IDs. All69 host tests pass and the
unchanged run9 reports pass the stricter classifier. The reviewer explicitly
required no additional phone access for this host-only correction. The measured
Android and native artifacts remain unchanged.

Round3 returned APPROVE from `/root/p061_slice4_review`, model gpt-6-astra,
high reasoning effort, for staged treeed158ce7e6e2af7046bf0d50464a373ddc4ebd8b.
All previous findings are resolved. The reviewer reran all69 host tests, replayed
the unchanged run9 reports and confirmed separate BORROWED_NYM_ROUTE reporting.
It also rejected wrong-host, missing-ID, duplicate-ID and Boolean-ID counterexamples,
checked replacement host hashes and retained diagnostic/native/ordinary artifact
identities, and accepted the19 JVM/build/lint/exclusion/cleanup evidence. Review
used workstation evidence only, with no phone or network access. No required
slice4 validation remains. Approval covers the tested scripts-off diagnostic;
it grants no production Nym route or broader privacy/compatibility claim.

Slice5 remains the background/resume, network loss, active-VPN, DNS and sustained
resource-cost investigation. Production adoption requires a separate decision.
