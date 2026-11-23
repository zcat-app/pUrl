# P-061 embedded Nym phone probe

This opt-in module makes explicit HTTPS test requests using OkHttp and an
embedded official Nym SOCKS5 client. Its Android package is
`crypto.crab.app.purl.nymprobe`. Slices1–4 use instrumentation without an Activity. Slice5 adds a non-exported
status Activity for owned lifecycle and resource measurements.
The ordinary pURL build does not include the module.

## Source and build inputs

- Published `nym-sdk = 1.21.6`, authoritative crate SHA256
  `52a1041dd5fd7954818b87980c8b1d6a439e0607a07442602482b85241959735`.
  Its VCS metadata names commit `7151978829fe52f3730fb09ad2e2177aa4e201c1`
  and marks the publishing tree dirty. The crate checksum identifies the actual
  input, without treating that commit as byte-identical source.
- Rust 1.100.0 and the aarch64-linux-android standard library.
- NDK29.0.14206865, API30 compiler, two Cargo build jobs.
- The checked-in Cargo lock pins the resolved dependency closure. Seeded from
  the SDK's published lock, then resolved for the diagnostic crate.
- Rustls platform verifier0.7.1 and Android companion0.2.0 fix the no-OCSP
  Android validation failure tracked in upstream issue221. Download the AAR
  from the official archive commit1aa691352a5e0c215210dfc9a3c2f2078639dc91,
  path `android-release-support/maven/org/rustls/rustls-platform-verifier/0.2.0/rustls-platform-verifier-0.2.0.aar`,
  into `android/libs/`. The native and Gradle scripts require SHA256
  `aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b`.
- Android SDK37.1, JDK25 and the repository Gradle wrapper.

Prepare the named toolchain and dependency cache in directories chosen by the
operator. Set `RUSTUP_HOME`, `CARGO_HOME` and `PURL_NYM_NDK` explicitly.
Fetch the locked dependencies before the offline native build.

```bash
cargo +1.100.0 fetch --locked --manifest-path tools/nym-prototype/native/Cargo.toml
bash tools/nym-prototype/build-native.sh
./gradlew --offline --no-daemon --max-workers=2 \
  --init-script scripts/test-nym-prototype.init.gradle \
  :nymPrototype:assembleDebug :nymPrototype:lintDebug
```

The native build copies the generated library into an ignored JNI directory.
The verifier's Android helper merges its published network-security configuration.
It denies general cleartext traffic and admits the listed public CA revocation-list
hosts over HTTP. Preserve that configuration so revocation checking can function.
Release variants of the diagnostic module are disabled.

## Phone run

Use an explicitly selected physical ARM64/API30+ phone and HTTPS endpoints.
The website endpoint must return HTTP200 with at most16KiB. The IP endpoint must
return a JSON object containing a numeric `ip` field. TLS uses Android's ordinary
OkHttp certificate verification. Redirects and automatic request retries are
disabled. Each request gets a fresh ID in the query and header.

```bash
python3 tools/nym-prototype/run-phone.py \
  --adb /path/to/android-sdk/platform-tools/adb \
  --serial SELECTED_PHONE_SERIAL \
  --endpoint https://zecsite.org \
  --ip-endpoint 'https://api.ipify.org?format=json' \
  --output .scratch/p061-phone-run-1
```

The host refuses a pre-existing diagnostic installation. It installs its own APK,
with Package Manager's explicit create-only `-R` option,
records device facts and artifact hash, applies an absolute480-second ceiling,
force-stops its package, retrieves its receipt and uninstalls it. Run only after
the native library has been built and packaged. Forced cleanup is a diagnostic
fallback and supplies no natural-shutdown or production-lifecycle proof.
Cleanup attempts are independent so a force-stop, read or local write failure
still reaches uninstall. Any cleanup error fails the host run and is recorded
where local storage remains writable.

The native runtime permits one startup attempt per process. The SDK selects a
requester through its public directory, uses ephemeral keys and binds IPv4
loopback port31561. An occupied port refuses admission. This listener has no
app-specific authentication. Cross-app access is the separate slice2 question.
The probe also records destination lookups and connect events so the tested
OkHttp proxy configuration can be inspected.

The sequence is direct IP and website, native startup, Nym IP and website,
disconnect, fresh unavailable-proxy website request, direct website and IP.
SDK startup and shutdown run on the instrumentation thread. If they stall, the
host ceiling stops the package. Evidence is checkpointed before native startup
and around each request.

## Interpretation

Preserve failures and partial receipts. `REQUESTS_COMPLETED_REQUIRES_ATTRIBUTION`
means the HTTP/control sequence completed. Inspect both IP responses, direct
baseline stability, selected requester, SOCKS connect events and destination DNS
events before recording a routing result.
The host requires a connection exception and no HTTP status on the actual
stopped-proxy request. An HTTP error or response-body failure cannot count as
refusal. Run the host regressions with
`PYTHONDONTWRITEBYTECODE=1 python3 tools/nym-prototype/test_run_phone.py`.

The IP service reports the source of its own request. That observation supports
the tested client's route when combined with SDK configuration and failure
controls. It does not independently identify every mix hop or prove the same
source IP reached the separate website. Website edge logs and packet observations
are additional evidence where available. Keep report bodies and IPs in ignored
local evidence, and publish only sanitized conclusions.

The pinned SDK currently imports its full dependency tree, even for SOCKS5.
Measure the resulting native library/APK size before considering product adoption.
Record all build, runtime and independent-review results in the P-061 ticket.

## Slice 2 cross-app experiment

The same opt-in init script includes `nymPeer`, a separate application UID
without a Nym native library. Build both packages with
`:nymPrototype:assembleDebug :nymPrototype:lintDebug :nymPeer:assembleDebug :nymPeer:lintDebug`.
Obtain explicit phone approval for both packages, their INTERNET and
ACCESS_NETWORK_STATE permissions, and their own report files.

```bash
python3 tools/nym-prototype/run-slice2.py \
  --adb /path/to/android-sdk/platform-tools/adb \
  --serial SELECTED_PHONE_SERIAL \
  --endpoint https://zecsite.org \
  --ip-endpoint 'https://api.ipify.org?format=json' \
  --output .scratch/p061-slice2-phone-1
PYTHONDONTWRITEBYTECODE=1 python3 tools/nym-prototype/test_slice2.py
```

Both exact package IDs must initially be absent. The host owns only the
installations whose success it confirms. A rejection or indeterminate install
is preserved and requires explicit disposition before further device access.
The owner opens a verified Nym route and a120-second
window. The peer's direct/proxied/direct sequence runs inside that window.
The owner then supplies a positive after-window control, disconnects and runs
its unavailable-proxy control. Cleanup independently attempts both owned
packages. The only phone files read are the owner's
`no_backup/slice1-report.json` and peer's `no_backup/slice2-peer-report.json`.
No proxy, VPN, DNS or permission setting is changed.

`BORROWED_NYM_ROUTE` means different UIDs, matching Nym exit, coherent owner
controls and unchanged direct controls were observed. A timeout is inconclusive.
A connection failure records only that failure, and an HTTP error remains a
response, without claiming app isolation. The existing SDK listener uses no
authentication. Exclusive use is optional under the user's later clarification.
The required observation is that other apps keep their ordinary routing. See
[the recorded result](../../docs/verification/P-061-slice2.md).

## Slice 3 lifecycle experiment

Build the same owner module and its JVM policy tests. The additional non-exported
service runs in the owner's private `:nymLifecycle` process. It retains the
current SDK and one-start-attempt guard; each new generation gets a fresh process.
No VPN service, new permission, new diagnostic package or Activity is added.

```bash
./gradlew --offline --no-daemon --max-workers=2 \
  --init-script scripts/test-nym-prototype.init.gradle \
  :nymPrototype:assembleDebug :nymPrototype:lintDebug :nymPrototype:testDebugUnitTest
python3 tools/nym-prototype/run-slice3.py \
  --adb /path/to/android-sdk/platform-tools/adb \
  --serial SELECTED_PHONE_SERIAL \
  --endpoint https://zecsite.org \
  --ip-endpoint 'https://api.ipify.org?format=json' \
  --output .scratch/p061-slice3-phone-1
python3 -m unittest discover -s tools/nym-prototype -p 'test*.py'
```

The host uses create-only installation, a600-second instrumentation deadline,
and the existing force-stop/read-own-report/uninstall cleanup. It queries only
the exact owner package's installation status and reads only the previously
approved `no_backup/slice1-report.json`. Installation rejection or an uncertain
outcome never grants cleanup ownership. No phone logs, other apps, permission
settings or phone-wide network configuration are accessed.

The sequence stops actual JNI startup, requiring the original service's stage
receipt when it accepts ABORT, then cancels a live HTTPS Call held at its
OkHttp headers callback, injects a labelled refusal after native connection and
holds disconnect to exercise the ten-second ABORT fallback, then recovers to a
fresh ready client without automatic Load. A separate ready-process death closes
admission immediately; both explicit Load and Call registration are refused
before dispatch while the original slot remains occupied. A controlled old ready callback must
be rejected before explicit recovery requests. The held headers callback does
not prove that headers reached the server. The refusal and blocked disconnect
are fixtures, not observed upstream failures. Barrier expiry/interruption fails
the experiment, including if expiry occurs after Stop claims cancellation.

Every replacement requires the original Binder death, numeric-loopback listener
refusal and original caller-thread completion. Missing retirement evidence
retains the occupied slot. Startup abortion and timeout fallback terminate only
the probe's private process, without cancelling/dropping the in-progress SDK
future. Ready clients otherwise attempt normal disconnect first. The binding
wait is10 seconds, startup90 seconds, disconnect10 seconds and forced retirement
5 seconds. These waits are finite;
none of those elapsed deadlines alone releases the generation slot.

The final idle and post-retirement samples use only TrafficStats for the probe's
own UID. A quiet three-second sample is a bounded observation, not proof about
all packets, deferred kernel work, system DNS, battery life or other devices.
The sample contains SDK cover/control activity without separating them. Keep
raw IPs and report bodies in ignored local evidence. See the slice3 evidence
record for measured results and remaining viewer/phone gates.

## Slice 4 headless viewer experiment

The same opt-in owner now includes `.NymViewerProbe`. It creates no Activity or
visible window. A locally intercepted HTML fixture embeds distinct native and
OkHttp IP resources plus a second-host website resource. Scripts stay off;
WebView's public find API checks rendered IP text. Both transports capture the
same original slice3 Nym generation. A real zecsite HTTPS redirect is checked
through both the manual OkHttp path and native WebView.

```bash
./gradlew --offline --no-daemon --max-workers=2 \
  --init-script scripts/test-nym-prototype.init.gradle \
  :nymPrototype:assembleDebug :nymPrototype:lintDebug :nymPrototype:testDebugUnitTest \
  :nymPeer:assembleDebug :nymPeer:lintDebug
python3 tools/nym-prototype/run-slice4.py \
  --adb /path/to/android-sdk/platform-tools/adb \
  --serial SELECTED_PHONE_SERIAL \
  --endpoint https://zecsite.org \
  --ip-endpoint 'https://api.ipify.org?format=json' \
  --output .scratch/p061-slice4-phone-1
python3 -m unittest discover -s tools/nym-prototype -p 'test*.py'
```

The host uses only the approved owner/peer packages and their existing own-report
paths. It keeps the create-only installation and ownership/independent-cleanup
rules from slice2. It starts the existing peer during the owner's two-minute
window while the WebView override is active. A720-second install/instrumentation deadline follows preflight. Independent
cleanup has separate per-operation30-second timeouts; the final host-process
wait has a10-second timeout. Per-client, callback and retirement waits are also
finite. No phone logs, profile/provider files, other apps or settings are queried.
The user-agent comes from the probe's own WebView settings, not package discovery.

This diagnostic intentionally admits only zecsite.org and api.ipify.org over
HTTPS/443. The bounded local HTTP CONNECT adapter relays TLS through the exact
SDK SOCKS endpoint, sending hostnames as SOCKS5 ATYP3 without local destination
resolution. It never offers a direct connector. Its default framing and upstream
acquisition deadlines are absolute; it has four session/pump slots, fixed relay
buffers and a sixty-second original connection lifetime. This is a narrow test
policy, not a general public-domain or DNS-rebinding filter.

The interception adapter manually validates every redirect, disables automatic
redirects/retries and bounds response bytes to256KiB. It supplies already fetched
bytes as inert plain text to the fixture; it does not refetch them for display.
This tests composition, not the production viewer's headers, URL presentation,
forms, cookies or retained-response handoff. Safe Browsing and cookies are disabled
only inside this excluded disposable experiment to avoid admitting additional
platform destinations. No production privacy or threat-detection setting changes.

The diagnostic lease refuses a conflicting Direct viewer, invalidates before
Stop and waits for original HTTP work, broker retirement, successful WebView
`destroy()` and actual proxy-clear completion before another owner. Missing clear
completion quarantines the slot; cleanup cannot issue a second competing clear.
Controlled barriers exercise cancellation of an intercepted headers-stage Call
and a native TLS handshake. The latter belongs to the exact original Session;
Stop must win its first-close lock and close its sockets before it can certify
cancellation. An independently closed session cannot be claimed. Expiry/interruption cannot certify Stop cancellation.

An own-package loopback TCP canary accepts and immediately closes. It reads no
payload and stores nothing. Positive Direct WebView controls prove that it can
observe native TCP. A separately labelled engine-fault control then targets that
exact canary through a closed proxy endpoint with implicit loopback bypass removed.
Zero accepts, a browser error and subsequent positive controls support that bounded
no-fallback observation. This unfiltered control is separate from normal URL
admission. Other private/onion/I2P/unselected-host cases are refused by URL and raw
CONNECT checks before upstream work. None of these checks proves complete browser,
DNS or system-service containment. Keep failures and raw public IP responses in
ignored local evidence, and scope results to the recorded device/provider behavior.

The peer's deliberate borrowing result is recorded separately as borrowed,
connection failed, HTTP without attribution or inconclusive. Healthy owner and
peer Direct controls are required; success of deliberate borrowing is optional.
Actual intercepted connect callbacks must agree with SOCKS, and canary refusal
requires native `network:` errors rather than a locally generated HTTP denial.

## Slice5 phone cells

Build the same excluded owner module, then run `run-slice5.py` with `--adb`,
`--serial`, `--output` and one `--cell`: `preview`, `background`, `network`,
`dns`, `resource`, `vpn`, `ownership` or `binding`. Only the exact approved owner package and its
`no_backup/slice1-report.json` are accessed. No new permission, production
route, phone-wide VPN or backend is introduced. Normal and200% previews are
PNG draws of the owned native view, transported through that report.

The baseline cells require validated Wi-Fi with the user's VPN disconnected.
`network` prints `wifi-change-ready`; coordinate a user-operated Wi-Fi off/on
transition within the finite window, using Quick Settings and returning to the
probe. An earlier Activity Stop is a distinct lifecycle cause and invalidates
the network-only experiment. `vpn` requires the user to connect their existing
VPN first; the probe observes only its own effective Network transport.

`resource` starts instrumentation without a USB-bound wait. At `unplug-ready`,
ask the user to unplug USB while keeping the probe foreground. It measures
120s stopped baseline,180s Nym idle and120s stopped baseline, with a sampled64MiB
own-UID stop threshold per interval. This is not a hard traffic/billing cap. The
phone shows completion and asks for USB reconnection.
The host waits for the final owned receipt before cleanup. After the observed
100% gauge plateau, `--usb-attached-data-only` separately labels a resource run
that skips USB actions while measuring the same finite own-UID windows. It
establishes no battery cost. Keep the baseline on validated Wi-Fi without VPN.
Charging, unsupported
or regressing counters, full/unknown gauges and interrupted/truncated windows preclude a battery-cost
conclusion. These short gauge observations cannot predict daily battery life.

`dns` requires separate explicit approval of fresh names under
`dnsleak.dk-cph-conncheck-001.mullvad.net` and workstation retrieval through
`https://am.i.mullvad.net/dnsleak/{token}`. Never resolve these tokens from the
workstation. It compares Android resolver and remote SOCKS hostname controls
with Direct-before/Nym/Direct-after scripts-off WebView static hints. The SOCKS
control sends no HTTP or TLS payload after connection. DNS may occur even if
the destination refuses TCP; observer records establish whether it occurred.
Missing controls, resolver overlap or uncalibrated hint silence are inconclusive.
This is a bounded mechanism measurement, never proof of complete DNS isolation.
Raw observer addresses and traffic receipts stay in ignored local evidence.

`ownership` is the excluded correction regression: it backgrounds the owned
Activity at an original control's live header checkpoint, verifies cancellation
and three refused warm registrations while the SDK listener remains open, then
checks a labelled synthetic default-replacement callback on a fresh generation.
It changes no phone network setting and uses only the already approved IP-echo
endpoint. Captured defaults precede route admission in every network cell; a
replacement invalidates the original even without an old-network lost callback.

`binding` holds publication of the original ServiceConnection completion without
blocking the Android main callback. A controlled replacement revokes that owner
before release: the case requires zero SDK START messages and positive original
never-started service/Binder/reply-thread/caller retirement. A second matching
owner must dispatch exactly one START and receive its original start receipt,
then retire. A start receipt alone is not SDK readiness. No Wi-Fi/VPN setting
change or extra user action is needed. Unknown retirement retains the original
slot. All cells fence cancellation effects and pending producer permits before
they release an owned route; no readiness query or cancellation runs under a
helper monitor.
