# Resource-aware local Android tests

See [focused verification](focused-verification.md) for behavior selection, serial device checks and the Direct transfer retry.

On this workstation, use the ordinary user account only. The user prohibits root,
`sudo`, administrator prompts and privileged GPU/power changes. Host execution
permission does not authorize elevation to root.

On a Linux development machine with systemd and cgroup v2, prefer:

```bash
scripts/test-local.sh --check  # preflight only; no build or emulator
scripts/test-local.sh --smoke  # build + all JVM/lint checks + one WebView device test
scripts/test-local.sh --i2p-browsing # ordinary app: explicit Start, real I2P page, Stop and same-identity restart
PURL_I2P_ARCHIVE_EXPECTED_SDK=30 scripts/test-local.sh --i2p-archive # ordinary app: actual capture, retirement, sealed export and offline reopen
PURL_DNS_VPN_EXPECTED_SDK=36 scripts/test-local.sh --dns-vpn # approved disposable DNS-VPN discriminator, never distribute
PURL_DNS_VPN_EXPECTED_SDK=36 scripts/test-local.sh --dns-vpn-i2p-admission # exact existing I2P admission before/guarded/after
PURL_CAPTURE_EXPECTED_SDK=36 scripts/test-local.sh --archive-capture # excluded native MHT output-owner discriminator
scripts/test-local.sh --full   # build + all JVM/lint checks + full debug device suite
scripts/test-local.sh --release # same limits; non-debuggable release device suite
scripts/test-local.sh --tor-readiness # isolated real Tor bootstrap/public diagnostic
scripts/test-local.sh --tor-coverage # isolated local browser/proxy traffic matrix
scripts/test-local.sh --hidden-routes # opt-in synthetic native hostname policy gate
PURL_I2P_EXPECTED_SDK=36 scripts/test-local.sh --i2p-feasibility # offline pinned-library discriminator
PURL_I2P_EXPECTED_SDK=36 scripts/test-local.sh --i2p-local-startup # real router, local connected streaming only
PURL_ONION_EXPECTED_SDK=36 scripts/test-local.sh --onion-classifier # local checksum/admission on actual SDK30 or36
PURL_SCANNER_EXPECTED_SDK=36 scripts/test-local.sh --scanner-isolation # synthetic isolated-process filesystem/network seam
```

The I2P browsing profile uses the ordinary application and public I2P network. It
requires the supported Android runtime, a usable unmetered network and an initially
free native route. Its fixture explicitly accepts the I2P project's published public
Destination in the runner-owned emulator, refuses a conflicting existing mapping,
and preserves persistent router identity through Stop/restart. It runs the ordinary integration suite: local entry and bookmark dispatch,
logging privacy, unavailable-Tor/native-form preservation, and the actual browsing
flow including trusted naming and recreation, within the existing fifteen-minute
device ceiling. It is not a benchmark.
This opt-in class carries the ordinary-suite exclusion marker. Source integration
and passing host tests do not establish that this device method passed.

The separate `--i2p-archive` selector uses the ordinary APK and exactly two explicit
real-network methods. The class selector avoids this AGP engine's comma-separated
method-argument truncation; fresh XML must contain exactly both required names
with no duplicate, missing, failure, error or skip. Require expected/actual SDK30 or36, x86_64/4KiB, the normal
2GiB/two-vCPU read-only guest, current-boot ANR/input health and fresh exact XML.
It preserves the real router identity/trusted names, confirms Start and Load, calls
actual native MHT capture once before the held picker, recreates, verifies original
I2P/background/Binder/kernel/native retirement, then exports the sealed original
bytes once after Resume. A separate explicit offline import checks exact bytes,
scripts/network refusal and source/Offline labels without new preparation or GET.
It models external-picker lifecycle explicitly; it does not certify DocumentsUI,
all providers or DNS isolation. The second method imports actual local bytes,
cancels an I2P link confirmation without starting a child, then confirms it. It checks
actual parent destruction, original reader release and native/proxy clearance before
the dedicated child launches. Explicit Start/Load reaches the real public I2P page;
Stop must retire the original generation before return/recreation and explicit
local recovery from the same committed bytes after deleting the original source.
The existing20minute device
ceiling bounds the real startup flow; failure is never converted to a skipped pass.
After a diagnostic overlay, clean ordinary outputs and inspect actual APK exclusion
before using this mode.

The smoke command is an actual controlled trial, not a simulated execution. It
checks enabled JavaScript and inspected POST bodies through the real viewer. Use
`--full` for a ticket requiring the full debug device suite. `--release` uses the
existing opt-in release init script with the local debug key;
its APKs are for testing only. Normal release signing is unchanged.

The excluded `--dns-vpn-i2p-bootstrap` profile is one separate negative
fresh-bootstrap discriminator under the already approved emulator-only trial.
Require `PURL_DNS_VPN_EXPECTED_SDK=30` or36; the owned read-only2GiB/two-vCPU
guest and8GiB host admission used for P-053 remain. It resolves the fixed seed
before guard creation with one bounded joined thread, then confirms fresh I2P
Start under the actual refusing TUN. Require its own real seed DNS receipt,
original https-fetch/worker retirement, identity/naming preservation and TUN
close/join. This tests a likely incompatibility; a passing negative discriminator
does not mean guarded bootstrap or DNS protection works. It supplies no alternate
resolver/seed/readiness/reset and never loads a page. Interrupted initial identity
is preserved, not deleted for an after-positive. Strict exact XML/actual guest and
current-boot health gates apply. Clean ordinary outputs and inspect actual DEX/
manifest diagnostic exclusion afterward. Do not distribute diagnostic APKs.

P-053's user-approved `--dns-vpn` mode adds only the explicit
`test-dns-vpn.init.gradle` diagnostic overlay. It requires a read-only disposable
emulator, no attached device, the existing memory/CPU limits and an expected SDK30
or36 x86_64/4KiB cell. It asks the actual Android VPN dialog first to deny, then
to consent, and refuses a preexisting VPN. One reader owns a nonblocking TUN for
at most120 seconds/512 packets; only synthetic DNS-server host routes exist,
with no default route, DNS forwarding or packet-to-SOCKS stack. It returns local
DNS refusals, captures bounded synthetic receipts and requires original reader/
descriptor retirement. A nonce-bound host numeric TCP echo supplies independent
ordinary-routing controls and actual listener cleanup.
Its180second control window starts at the first authenticated exchange and never
resets. The earlier20minute absolute listener wall matches the connected invocation;
Gradle setup does not consume that control window. Loopback/backlog1,4attempts and
2second socket timeout remain bounded.

The first discriminator compares actual Direct renderer/native leases with
static hints (scripts off/on), dynamic hints (on), bracketing system resolver
positives and explicit IPv4/IPv6 kernel/TUN controls. The bounded existing host
`sendto` observer additionally captures the actual original host forwarding
thread's UID, Tgid/start ticks, executable, network namespace and runner cgroup.
It does not infer a guest UID or cover sendmsg, connected UDP, TCP/encrypted DNS
or Safe Browsing. Cleanup evaluates current exact controls, TUN receipts, time
attribution, outside sends, observer EOF/health and peer retirement. Missing
positives, escaped guarded names or unhealthy observation cannot pass.

This is stage-one feasibility evidence only: actual I2P composition, revocation/
crash windows, other providers/devices and production lifetime/consent policy
remain separate gates. The approval does not amend SPEC B-13 or enable a product
VPN. After this overlay, clean ordinary artifacts, rebuild and inspect actual
APK DEX/manifest exclusion; source-set membership alone is insufficient.

The separately selected `PURL_DNS_VPN_CASE=guard-loss` with `--dns-vpn` is an
excluded API36-only interface-loss discriminator. Default/unset remains the exact
original component method; case, mode and runtime mismatches refuse before work.
It retains the same reader/FD, synthetic routes, outside observer, numeric TCP
control and all runner caps. A finite original-renderer hint emitter continues
while app-main processing is deliberately delayed (4500ms wait bound; evidence
requires the observed interval at most5000ms). Instrumentation closes only the
original TUN and records actual removal before checking the same renderer/lease.
Before/guarded/after controls and actual A/AAAA arrivals remain required.

The loss analyzer accepts only a positively observed original-frame DNS question
outside after interface removal and before main processing resumes, under the
independently calibrated clock envelope. That is a scoped counterexample which
rejects atomic containment; it is not a protected/privacy result. Missing controls,
wrong identities, incomplete cleanup or observation fail admission; empty or
unqualified capture is Inconclusive. This prepared case has no Android runtime
acceptance yet and must follow the current UID component's actual positive checks.
It introduces no product VPN, resolver/forwarder, I2P bootstrap, provider change or
Private DNS setting. Retire and restore ordinary artifacts as for the base profile.

The separate `--dns-vpn-i2p-admission` mode uses that same excluded overlay and
checks the actual ordinary I2P Start predicate before, during and after the guard.
It requires the explicit SDK30/36 argument and retains all ordinary admission
requirements. It does not initialize trusted names, start a router or establish
usable I2P routing. On API29+, the trial builder uses `setMetered(false)` to inherit
actual underlying-network metering: target-Q VPNs otherwise default to metered.
This flag grants no unmetered exception. The initial API36 observation correctly
refused a default-metered VPN; the corrected API36 inherited-metering admission
check passed on the owned Google APIs cell. This is not engine/bootstrap or DNS-containment verification;
see the exact scoped result (local `../verification/P-053-dns-vpn-feasibility.md`).

`--archive-capture` adds only `app/src/archiveCapture/java` to androidTest through
`test-archive-capture.init.gradle`; it adds no product manifest or source overlay.
It uses the ordinary Direct viewer/native lease with a fixed intercepted document,
a native regular-file capture control and fixed small/overflow/cancellation pipe
cases against the production ArchiveNativeCapture primitive, plus pre-invocation
cancellation/late-claim refusal with actual descriptor-number reuse. The original
collector limits retained bytes before writing; exact callback,
EOF, descriptor closure and a same-inode no-writer observation are required. An
unresolved original native capture keeps the single global diagnostic admission
charged; later cases must refuse rather than create replacement jobs. These
checks do not enable I2P archiving, establish a whole-native-heap bound, or replace
production snapshot/renderer ownership. Never distribute diagnostic test APKs.
The approved application minimum is Android11/API30. Public Os.fcntlInt configures
the original descriptors and selects/verifies one supported kernel page (4KiB or
16KiB); the temporary API26-only JNI adapter is removed. No new descriptor or
thread is created by configuration. Actual API30/current-Android runtime proof
remains required; historical API26 results do not establish that new minimum cell.

The DNS/I2P-admission mode and API36 native-output probe select the existing
3072MiB/four-vCPU guest. The API30 native-output probe uses the ordinary proven
2048MiB/two-vCPU cell after the larger guest caused host pressure. All record
`guest-request.txt`; host5/6GiB caps, CPU300%,512MiB swap and
the6144MiB memory floor are unchanged. They additionally read current-boot
`am_anr` events before instrumentation, because SystemUI startup ANRs were not
always present in the latest-ANR dump. An event or unrecognized event output
refuses the run. They do not dismiss the dialog or retry unchanged experiments.
The DNS and archive capture modes clean app outputs before their diagnostic build
to prevent stale overlay DEX. An ordinary clean rebuild and actual main/test
APK DEX/manifest exclusion check are still required after returning from them.

The separate P-053 narrow hint investigation uses `PURL_DNS_PREFETCH_TRIAL=1`
with the exact focused `--full` method documented in
its evidence record (local `../verification/P-053-dns-prefetch-suppression.md`).
It retains the8192MiB DNS observation admission floor, the owned read-only API30/36
cell, fixed limits, current-boot health and exact XML checks. Its test-only helper
adds no shipping source/manifest or VPN. The independent observer and artifact
hashes cannot turn an Android failure into a pass. Both current API36 methods
failed final fixture health after a refused Autofill-server connection, including
the unfiltered form baseline; no unchanged retry or endpoint allowance is selected.
Keep the warning and restore/verify ordinary DEX/manifest exclusion afterward.

The two Tor investigation modes are opt-in and use the same resource limits.
`--tor-readiness` needs public network access: it occupies port 9050, bootstraps Tor,
checks the discovered SOCKS endpoint and calls the fixed Tor Project diagnostic
through Tor only. It then disables/re-enables native networking, verifies gate
closure and explicit Retry recovery, and repeats the diagnostic. This controlled
recovery does not reproduce every OS connectivity failure. It does not log the
returned exit address. `--tor-coverage` uses
synthetic local fixtures and records proxied/direct/blocked observations; passing
fixture checks is not a claim that every mechanism is protected. The runner
excludes these isolated probes (and the P-006 native failure probe)
from `--full`/`--release` using their shared `IsolatedTorProbe` annotation. Raw
unfiltered Gradle runs skip them by assumption; the
current XML exporter may encode those assumptions as failures despite Gradle
success. Inspect individual outcomes and never count skipped probes as passes.

The runner checks memory before work and again before emulator launch. At least
6144 MiB of `MemAvailable` is required; `PURL_MIN_AVAILABLE_MIB` may raise that floor.
It refuses an already attached ADB device to avoid testing on an unintended phone
or emulator. Close/disconnect other test devices first; it never stops them for you.

For --live-delivery on the two owned API30/36 guests, the existing read-only
health check first waits up to45seconds for a responsive focused application
window before any input. These images expose their native modern responsiveness
facts without a probe. This avoids sending MENU while the launcher has no focused
window, as observed in the P-060 failed API30 startup. It adds a prerequisite;
it does not dismiss an ANR, relax the original classifier or establish a test pass.
After that precondition (or directly after boot for other profiles), a single
MENU input command has a45second startup bound; a failed
command still refuses instrumentation. This accommodates fresh-image Java/input
startup without injecting replacement commands. Then a read-only health gate waits at most45
seconds for enabled, unfrozen input dispatch and a responsive application window
focused on display0. The observed API30 wrapped-modern format additionally
requires the exact display/window/channel identities, native responsive=true,
visible/unpaused/key-capable focused window and drained original queues. It does
not fall back to legacy acknowledgement parsing. Any ANR recorded in the current boot refuses the run before
connected tests. Unavailable or unrecognized diagnostic output cannot pass. This
checks admission conditions, not future emulator stability or rendering readiness;
instrumentation still needs its own app-window and content checks. It neither
dismisses system dialogs nor changes resource limits to get a pass.

Build/JVM/lint work finishes before emulator startup. Both Gradle invocations use
one worker, no parallel project execution, low priority, and `--no-daemon` so an
existing unrestricted daemon cannot escape the run's resource limits. Gradle may
still create a single-use daemon; it exits when its invocation ends. Runner-local
JVM arguments cap the build heap at 1536 MiB and the connected-test heap at 512 MiB,
both with 384 MiB metaspace. The smaller second JVM shares RAM with the emulator;
ordinary builds outside this runner keep their existing settings.

The entire run uses a systemd user scope with:

- 5 GiB RAM high watermark, 6 GiB hard memory limit, and 512 MiB swap limit.
- CPU quota of 300% (three CPU cores' worth of time) and reduced CPU/I/O weights.
- `OOMPolicy=kill` so an OOM victim inside the scope causes the whole scope to stop.
- A 25-minute scope lifetime, a 10-minute build limit, a 15-minute full-suite test
  limit (10 minutes for other test profiles), and emulator cleanup on
  normal completion, failure, or handled interruption.

These bounds protect against this workload growing unchecked; other applications
can still exhaust the machine. The runner does not modify swap, terminate unrelated
applications, or disable the OS memory protection. A refused run waits for memory
availability; do not bypass the admission floor. The user authorized reduced
heaps/concurrency and a 4/5 GiB soft/hard cap on 2026-10-06 to allow ordinary
browser use alongside tests. On 2026-10-07 the user authorized restoring the
5/6 GiB soft/hard cap, retaining the reduced heaps/concurrency and 6144 MiB
admission floor. The higher cap allows more host consumption; it has not yet
been validated with the current Intel/preview-emulator full suite. See the earlier
measurements in
P-029 (local `../plan/tickets/P-029-request-debugger.md`).

On2026-10-09 the user additionally authorized raising emulator memory limits when
needed. P-049's scratch focused-four combined run selects6GiB high/8GiB hard and
requires8192MiB available before build and boot; its fresh Intel boot alone peaked
at4.85GiB. CPU300%,512MiB swap and serial build-before-boot remain. This selected
profile does not alter the checked-in runner's5/6GiB defaults or establish full-suite
validation. Record actual consumption/events and preserve browser headroom.

A later API36 Play-image cell recorded a pre-install SystemUI KeyguardService
ANR, with effective2560MiB guest RAM despite the2048MiB request. One authorized
scratch boot-only trial requested3072MiB/four-vCPU under unchanged5/6GiB host
caps/CPU300%/512MiB swap/6144MiB guard. Actual njdl662w passed120.383s health,
115.363s launcher continuity and owned retirement; peak host memory was
4,414,926,848bytes with zero recorded memory-cap/OOM events. The two guest changes
test usability and do not establish the ANR's cause or application verification.
Ordinary focused checks may select that same finite guest profile with
`PURL_TEST_GUEST_PROFILE=3072x4`; other nonempty values refuse before build/launch.
An explicit ordinary `PURL_TEST_CLASS` check may additionally select
`PURL_TEST_READ_ONLY=1` to use the emulator's disposable disk overlay without
changing the AVD userdata. Other values or an unfocused run refuse before launch.
This adds the same current-boot ANR gate, records the selection, and changes no
boot deadline, host limits, renderer selection or product build inputs. It does
not wipe or repair a failed guest. Unset ordinary runs retain their existing disk
mode; I2P/DNS diagnostic profiles keep their existing disposable capture behavior.
Three exact focused methods in `crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest`
are admitted separately despite the class's isolated marker:
`actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequest`
checks actual native Tor absence in a fresh process, and
`actualProviderCapabilityControlsOnlineAdmission` checks the actual provider and
production proxy/backend/lease path with explicit `purlExpectedSdk=30` or `36`.
The provider method requires --full, read-only mode and the matching owned API30/36
AVD. Supply `ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk`;
the runner validates and forwards that value explicitly to AGP before executing.
The third method,
`torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect`,
checks four-locale native warning reachability with scripts off/pending/on and
Direct hiding. It requires --full/read-only and explicit `purlExpectedSdk=36`
with `Purl_P053_API36_ReadOnly`, because its positive script-choice path requires
the capable current provider. The runner validates/forwards that exact SDK; this
controlled local test starts no native Tor or external DNS/VPN probe.
The separate exact
`ViewerNetworkDisplayDeviceTest#largeTextLandscapeKeepsLocalizedStatusAndControlsReachable`
requires the same --full/read-only/ownedSDK36 guard. The runner alone supplies
`purlNetworkLayoutProbe=true`, captures a null/decimal original emulator font
setting, selects/verifies1.6 before instrumentation, then restores and checks
that exact setting before retiring the emulator on success or failure. Failed
restoration prevents acceptance; no phone, root/sudo, persistent AVD edit or
Configuration injection is used. The method checks actual font>=1.6/landscape,
four-locale wrapping and keyboard/accessibility controls. Other isolated
methods/class/near-name requests remain excluded.
Ordinary suite/class and other method selectors still exclude isolated probes;
these exceptions do not admit the whole class or a generic isolation override.
It preserves the5/6GiB host caps/CPU300%/512MiB swap/6144MiB guard, records the
requested guest facts and additionally checks current-boot `am_anr` events.
The ordinary unset default remains2 cores/requested2048MiB. This selects a guest
configuration, not a device/provider capability or a bypass of admission checks.
Selected follow-on profiles must
record the actual guest settings and provider rather than reuse the old receipts
as proof of a new workload. See P-049's ticket and ignored execution evidence.

## Focused compatibility investigation

`--compatibility` explicitly selects one CompatibilitySuite, which filters to
exactly the 13 P-036 methods (environment, cleaner,
Realm, ordinary viewer, snapshots/Links and controlled unsupported-provider paths).
`--tor-compatibility` selects only positive native control proof under
DisableNetwork1, in a fresh isolated process. It does not bootstrap public circuits.
Both CompatibilityProbe fixtures also carry the historical IsolatedTorProbe
marker; ordinary modes retain that one exclusion, avoiding lossy comma-valued
AGP arguments. The Suite lives in `app/src/compatibility/java/`, added only by
`scripts/test-compatibility.init.gradle` for both compatibility assembly and
connected tests; ordinary source sets do not add its source. **After an opt-in
compatibility build, clean ordinary androidTest compilation is required before
using an ordinary test APK.** An actual no-init incremental packaging run retained
four Suite class descriptors because test compilation/dex outputs were up to date.
Do not infer absence from the source-set configuration or a successful assembly;
inspect the clean ordinary APK's defined DEX class descriptors. The stale artifact
and completed clean-build check for the identified ordinary APK are recorded in P-036 verification (local `../verification/P-036-device-compatibility.md`).
Exact XML preserves scope.
Unfiltered raw instrumentation fails missing required
matrix arguments. See P-036 (local `../plan/tickets/P-036-device-compatibility.md`) for exact
selectors, scope and the unavailable strict-mode boundary.

Guest page admission uses one valid `getconf PAGE_SIZE` result where available,
otherwise a bounded binary auxv observation with strict native32/64-bit AT_PAGESZ
parsing. Unknown/malformed/duplicate/timeout/mismatched receipts refuse the run;
the target process still independently asserts `Os.sysconf` and64-bit execution.
These are observed userspace interfaces. The x86_64 16KiB image emulates that
interface over4KiB backing; it does not establish native16KiB hardware or assistance
off. Physical ARM16KiB and strict assistance continuity remain separate evidence.

For a prepared API30/x86_64/4KiB AVD, apply the current Intel environment described below
and these arguments (replace the AVD with the actual prepared cell):

```bash
env PURL_TEST_AVD=Purl_Compat_API30_x64 \
  ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk=30 \
  ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedAbi=x86_64 \
  ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedPageSize=4096 \
  scripts/test-local.sh --compatibility
```

Use the same cell arguments with `--tor-compatibility` for isolated native proof.
Both preserve all build/resource/health/ownership guards and record the built APK
hash and guest/process/provider facts. AGP owns APK installation. The runner's
raw package dump occurs before AGP and may describe an absent package or prior
state; its package status explicitly records unknown/not-installed and unknown
assistance. It does not preinstall APKs. XML must be fresh and contain exactly the
selected methods, with no assumptions/skips/errors/failures or extra/duplicate
cases. These debug profiles are focused investigations, not a full suite or
release-variant result.

Strict 16 KiB classification is unavailable on this AGP engine. The compatibility
profiles refuse `purlRequireStrictPageMode=true` or a nonempty
`PURL_COMPATIBILITY_PRETEST` before building or launching the guest, with an
explicit installation-continuity reason. Pre/post observations cannot establish
that assistance stayed off across AGP-owned installation and instrumentation;
no runtime hook/JSON gate or privileged workaround is supplied. Ordinary modes
ignore that compatibility-hook environment variable. A successful non-strict run
records observed pages and makes no assistance-off claim. Physical ARM requires
a separate procedure; x86_64 results cannot fill its hardware cells.

For a single ordinary instrumentation class (optionally `Class#method`), use
`PURL_TEST_CLASS=crypto.crab.app.purl.model.OwnedLibraryDeviceTest scripts/test-local.sh --full`.
The runner passes an explicit Gradle `-Pandroid.testInstrumentationRunnerArguments.class`
and verifies fresh XML contains only that class/method, with no failures or skips.
This option also supports `--release`; dedicated diagnostic profiles keep their own
exact selection. Do not rely on an `ORG_GRADLE_PROJECT_...class` environment key to
select instrumentation: it did not constrain the observed AGP run. Resource,
assembly/lint, JVM and emulator ownership guards remain unchanged.

The isolated address-book classes `I2pNamesDeviceTest` and `I2pPresentationDeviceTest`
also accept an exact full class or method selector with `PURL_TEST_READ_ONLY=1`,
`PURL_I2P_NAMES_EXPECTED_SDK=30` or `36`, and `--full`. The runner selects the
disposable `.i2pnames` debug package and checks the actual guest SDK before
instrumentation. Both classes retain their ordinary-suite exclusion.
`I2pNamesDeviceTest` uses the 100% portrait profile. `I2pPresentationDeviceTest`
sets and restores its own test font scales.

## SDK and emulator setup

Provide JDK 25 via `PURL_TEST_JAVA_HOME` and the SDK via `ANDROID_HOME` (or
`ANDROID_SDK_ROOT`). The runner uses the explicitly configured JDK rather than
inheriting the shell; both
the launcher and Gradle daemon use that JDK. Defaults match the workstation JDK path
in AGENTS.md and `$HOME/Android/Sdk`. The selected AVD must already exist; default name is
`Medium_Phone_API_36.0`, overridable with `PURL_TEST_AVD`.

Ordinary app builds also generate the `liveDeliveryNative` dependency offline.
Configure local Go1.27.4 with untracked `purlGoPath` and NDK30.0.16248370 through
the SDK or untracked `purlNdkPath`, as described in [AGENTS.md](../../AGENTS.md).
Generated Java/JNI outputs are build artifacts. A successful cross-build supplies
no device, transfer, scanner or privacy-containment evidence.

The local workstation AVD was adjusted to 2 cores, 2048 MiB RAM, 720x1600 display,
280 dpi, and automatic graphics. Its previous configuration is backed up in ignored
`.scratch/p004-avd-config.before.ini`. Other machines should create/edit their AVD
with those settings through Device Manager; the runner does not rewrite AVD files.
The display size in particular comes from the selected AVD.

At launch the runner requests 2 cores/2048 MiB, headless operation, no snapshots,
no audio/cameras, and port 5556. `PURL_TEST_GPU` accepts only `auto` (the default)
or `host`; other values, including an explicitly empty value, fail before work.
Emulator 37.2.12 supports automatic GPU selection while headless. On the current
API 36 AVD it raises the requested guest RAM to 2560 MiB; the 6 GiB host scope cap
still applies. The requested GPU mode is reported during preflight and in the run
summary. The actual renderer and RAM adjustment are recorded in
`emulator.log`; automatic selection is not proof of hardware rendering. If a future
emulator rejects this mode, update and verify the runner instead of silently falling
back to software. KVM acceleration must be usable.

The app build needs SDK platform `android-37.2`. Install `android-37.1` for
modules still compiled against it. The P-053 minimum-cell work uses an additional
owned API30 Google APIs/x86_64 image revision16 and a
separate AVD; current-Android checks retain their actual API36 cell. Keep
generated AVD data and SDK paths out of Git. Tests run without a visible window; this does not replace
manual layout/accessibility checks or checks on other Android versions.

### Current Intel hardware profile

After the NVIDIA host GPU incident and a separate emulator graphics crash on
2026-10-07, the user authorized an Intel hardware comparison. On this workstation,
removing the NVIDIA offload variables selects accelerated Intel Iris Xe/Mesa25.2.8.
Use the verified `glxinfo` utility described below and keep Vulkan disabled:

```bash
env -u __NV_PRIME_RENDER_OFFLOAD -u __GLX_VENDOR_LIBRARY_NAME -u __VK_LAYER_NV_optimus \
  PATH="$PWD/.scratch/gpu-tools/bin:$PATH" timeout 10 glxinfo -B
env -u __NV_PRIME_RENDER_OFFLOAD -u __GLX_VENDOR_LIBRARY_NAME -u __VK_LAYER_NV_optimus \
  PATH="$PWD/.scratch/gpu-tools/bin:$PATH" ANDROID_EMULATOR_FEATURES=-Vulkan \
  PURL_TEST_GPU=host scripts/test-local.sh --smoke
```

The Intel smoke passed1/1, corrected archive class11/11, and the affected five-class
batch35/35. A subsequent full run ended in emulator SIGSEGV/GLES null-context errors
after56 completed cases. Intel therefore does not resolve every emulator failure. Inspect
`emulator.log` for the actual Intel renderer; these measurements do not establish
long-term stability or explain the NVIDIA fault. This process-local profile changes
no drivers, power settings or AVD configuration. It retains all runner limits and
cleanup. Do not automatically repeat the same failing full-run profile; investigate
the emulator version before further full runs. The NVIDIA recipe below is historical
and should not be retried automatically on this workstation.

### Opt-in NVIDIA host rendering

The Ubuntu/X11 hybrid Intel/NVIDIA workstation has a bounded, process-local
NVIDIA launch recipe. A genuine `glxinfo` utility must be available in the command's
`PATH`. The local evidence used the official Ubuntu `mesa-utils-bin` utility
unpacked under ignored `.scratch/gpu-tools/`, with `bin/glxinfo` pointing to it.
That directory is a local prerequisite, not a checked-in tool; use the location of
your verified utility. Run the probe in the same graphical session as the runner:

```bash
env PATH="$PWD/.scratch/gpu-tools/bin:$PATH" \
  __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia \
  __VK_LAYER_NV_optimus=NVIDIA_only timeout 10 glxinfo -B
```

Continue only if the probe succeeds and reports the intended NVIDIA renderer.
Use the same process-only environment for `--check`, then one `--smoke` run:

```bash
env PATH="$PWD/.scratch/gpu-tools/bin:$PATH" \
  __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia \
  __VK_LAYER_NV_optimus=NVIDIA_only ANDROID_EMULATOR_FEATURES=-Vulkan \
  PURL_TEST_GPU=host \
  scripts/test-local.sh --check
env PATH="$PWD/.scratch/gpu-tools/bin:$PATH" \
  __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia \
  __VK_LAYER_NV_optimus=NVIDIA_only ANDROID_EMULATOR_FEATURES=-Vulkan \
  PURL_TEST_GPU=host \
  scripts/test-local.sh --smoke
```

Verify the actual GLES device and Vulkan enabled/disabled state in `emulator.log`, the device-test
result, resource counters, and owned-emulator cleanup before using this profile
for a full suite. Keep runs serialized. These commands do not edit global driver,
environment, or AVD settings, and retain every runner resource/cleanup guard.
Omit `PURL_TEST_GPU` to return to automatic selection.

In the 2026-10-03 local investigation, auto still selected software after `glxinfo`
became available. A host trial without the aligned offload environment selected
different Vulkan/GLES GPUs and crashed before boot; that observation does not
establish the cause. A temporary host runner using the NVIDIA offload variables without
`ANDROID_EMULATOR_FEATURES=-Vulkan` selected
NVIDIA RTX 4050 for both and passed smoke 1/1 and full 23/23. Those runs establish
a working local recipe, not general stability, memory savings, or the cause of
earlier System UI failures. A subsequent P-009 run also crashed with aligned
NVIDIA rendering. A bounded rerun with process-only
`ANDROID_EMULATOR_FEATURES=-Vulkan` completed the suite without a host crash
(two application/test failures remained for correction). This disables guest
Vulkan while retaining NVIDIA GLES; it is a troubleshooting option, not a stability
guarantee. The emulator documents this environment variable in `-help-feature`;
Android documents disabling Vulkan for browser rendering problems in its
[troubleshooting guide](https://developer.android.com/studio/run/emulator-troubleshooting#cannot_open_webpage_correctly). The final checked-in host profile with Vulkan disabled passed its smoke1/1;
NVIDIA GLES was observed, with no high/max/OOM events and owned cleanup. See the
verification and review gates in P-010 (local `../plan/tickets/P-010-emulator-gpu.md`).

The runner's refusal and cleanup paths can be checked without a real emulator:

```bash
shellcheck scripts/test-local.sh
python3 scripts/tests/test-emulator-health.py
python3 scripts/tests/test-local-runner.py
```

These tests use tiny fake SDK/build processes in real systemd scopes and simulate
only their memory-availability reading. Run them while port 5556 is free; they check
low-memory refusal, live-port refusal, build failure, device failure, successful
cleanup, release-task/owned-device selection, isolated probe selection, and
diagnostic capture before cleanup after a probe failure.
They also check default/host GPU arguments and reporting, invalid GPU rejection
before build or emulator launch, and that a successful Gradle exit cannot hide a
failing XML result. Compatibility cases additionally cover argument admission,
exact selected XML identities (including hidden skips and stale reports), current
built APK/guest/page facts, strict/hook request refusal before build, AGP-owned
installation admission/failure, and ignored compatibility hooks in ordinary modes.
Health-helper checks cover transient focus, frozen/unresponsive input, missing
diagnostics, current-boot ANR rejection and bounded waiting. Fake-SDK integration
also checks that an ANR prevents connected Gradle and preserves evidence before
owned-emulator cleanup.

## Evidence and cleanup

The `--hidden-routes` profile applies `scripts/test-hidden-routes.init.gradle` to
both diagnostic assembly and connected testing, selects the10 protocol host tests
and one native WebView test, and requires a current exact passing XML result.
Its broker forwards only a fixed synthetic hostname/port to owned loopback HTTP/WS
fixtures; the diagnostic cleartext exceptions and Activity are absent from ordinary
APKs. Safe Browsing is disabled for this isolated synthetic control. It is not a
production onion/I2P implementation, real Tor test or DNS/UDP containment result.
Fixed aggregate logs are retained in `hidden-route-logcat.txt`. See
P-045 (local `../plan/tickets/P-045-hidden-route-feasibility.md`) for observed scope/failures.

The `--i2p-feasibility` profile applies `scripts/test-i2p-feasibility.init.gradle`
and `-PpurlI2pFeasibility=true` to both build phases. It requires
`PURL_I2P_EXPECTED_SDK>=26`, admits only that actual guest SDK, x86_64 and4KiB
pages, selects exactly one offline compatibility method, and rejects stale,
missing, wrong, extra or skipped results. The separate diagnostic package has a
plain Application, no INTERNET permission and one owned private-process probe.
It checks pinned classes/crypto/context/internal queues with dummy network/peer/
tunnel implementations; it does not run the router, connect a session, bootstrap,
resolve names or establish eepsite/native/TLS routing. Forced worker death is
diagnostic retirement, not product Stop evidence. Fixed diagnostics are retained
in `i2p-feasibility-logcat.txt`. See P-046 (local `../plan/tickets/P-046-embedded-i2p-feasibility.md`)
for actual outcomes and the remaining runtime gates. Ordinary builds omit this
source set and the four diagnostic jar dependencies. After an opt-in build, use
`:app:clean` before ordinary target/test assembly: incremental Android-test DEX
retained probe classes in the first P-046 exclusion check despite the normal source
graph. A normal test APK without a clean rebuild is not exclusion evidence.

Each execution writes ignored `.scratch/local-test-*` evidence: build/device logs,
renderer log, display information, sampled memory, actual cgroup limits, peak memory,
OOM events, and exit status. `--check` writes no run directory. A forced group OOM
or SIGKILL may prevent the summary from being written; systemd's scope still owns
the workload. Investigate nonzero exit status and never count a missing result as a
pass. CPU quota is a scheduling limit, not a promise about test duration.
`health.txt`, `health-lastanr.txt` and `health-input.txt` retain admission evidence.
On a failed run with a live owned emulator, bounded final captures preserve ANR,
input, window, relevant system Logcat and screenshot evidence before shutdown.
Those diagnostics may be incomplete if Android is unresponsive; capture failure
does not replace the original run failure or prevent owned-emulator cleanup.
The runner checks connected-test XML as well as Gradle's exit: missing results,
zero selected tests, failures, errors or skips fail the trial. Inspect individual
outcomes to distinguish product failures from unavailable or skipped checks.

Tor profiles also save `probe-logcat.txt` with fixed aggregate probe tags and fatal
runtime diagnostics, captured with a five-second bound before emulator shutdown.
Individual instrumentation results remain under `app/build/outputs/androidTest-results/`;
copy them into the ignored evidence directory before another run overwrites them.

Stop the emulator before independent review. The runner does so automatically,
including failed test commands, and never uses a broad process-name kill. This
workflow supplements the verification requirements in workflow.md (local `workflow.md`).

## P-065 Settings device checks

Run `scripts/test-p065-matrix.sh A` for the API 36 Sharing servers baseline and
the narrow Screen protection smoke. `scripts/test-p065-matrix.sh B` runs the
other approved API 30 and 36 cells. Add `--list` after the stage to print its
cells. To resume Stage B from a failed cell, set `PURL_P065_RESUME_AT` to its
`SDK/mode/case`, such as `30/sharing-servers/large-landscape`.
To repeat one cell, select the existing owned AVD with `ANDROID_AVD_HOME`
and `PURL_TEST_AVD` and use the matching `PURL_P065_SDK` and `PURL_P065_CASE`.

| Runner mode | `PURL_P065_CASE` |
| --- | --- |
| `--sharing-servers` | `baseline`, `large-portrait`, `large-landscape` |
| `--screen-capture` | `narrow1`, `narrow2`, `landscape2`, `wide2`, `supplemental`, `policy`, `restart-true`, `restart-false` |

Each cell builds a debug-only package and test APK, then clean-builds the ordinary
debug APK and checks its manifest and DEX for diagnostic exclusion. Tests run
offline on a read-only guest after the normal resource and input-health checks.
The runner measures SDK, ABI and page size, records the APK hashes and actual
display settings, and saves raw instrumentation output with XML for each exact
complete selection. Failures and skips fail the cell. Restart cases use one fresh installation for
the cold check and both separately invoked phases. The runner force-stops the
target before phase two, which checks the original PID and persisted bytes.
The guest restores its display settings and uninstalls the disposable packages
before shutdown.

The installed TalkBack check uses the same `--sharing-servers` mode with
`PURL_P065_CASE=talkback` and `PURL_P065_SDK=36`. It requires TalkBack to be
installed in the owned guest and records its version. The instrumentation
enables the service temporarily and uses stable native accessibility focus to
target each node and real emulator touchscreen double taps to activate it.
The P-065 ticket records the separate direct touch-exploration observation on
the same app APK. The host maps
screen positions to the owned touchscreen's reported absolute axes and records
the acknowledged gestures in both coordinate systems. The instrumentation
restores the service settings before the disposable guest shuts down.

## Opt-in viewer comparison lab

`scripts/test-local.sh --viewer-lab` includes the separate module with
`-PpurlViewerLab=true`, builds debug plus locally debug-key-signed non-debuggable
release APKs, runs lab lint, and executes `ViewerLabSuite` (the ten `ViewerLabTest`
comparisons, six `CdpFeasibilityTest`, six `GeckoFeasibilityTest` and three
`PurlFitTest` cases). XML must contain all four test classes.
It uses the same
memory floor, cgroup caps, lock, build-before-emulator order and cleanup as other
modes. Synthetic observations and screenshots are collected before shutdown.
This does not run the production suite or establish Tor isolation. See
P-018 (local `../plan/tickets/P-018-viewer-lab.md`) and
P-019 (local `../plan/tickets/P-019-cdp-gates.md`), and
P-020 (local `../plan/tickets/P-020-gecko-gates.md`), and
P-021 (local `../plan/tickets/P-021-purl-fit.md`). Do not distribute the lab APKs.

## Opt-in scanner isolation discriminator

`--scanner-isolation` applies `scripts/test-scanner-isolation.init.gradle` with
`-PpurlScannerIsolation=true` in both build and connected phases. Set
`PURL_SCANNER_EXPECTED_SDK=30` or `36`; guest admission requires that actual SDK,
x86_64 and4KiB pages. The separate `.scannerisolation` debug package uses plain
Application and no backup, retaining owner INTERNET for numeric loopback positive
controls. A non-exported isolated Service receives only synthetic file descriptors,
never sockets or a resource-opening broker. The exact single method measures
passed-descriptor access, private pathname/certificate/scratch operations and
IPv4/IPv6 TCP/UDP socket-creation refusal with independent owner-positive receipts.
Unexpected creation fails this selected hypothesis; later connect/send calls are
not measured. Descriptor EOF,
Binder death and PID disappearance precede owned-fixture deletion.

The runner rejects conflicting filters and missing/stale/extra/duplicate/skipped
XML results, saves `scanner-isolation-logcat.txt` before stopping its owned emulator,
and retains the ordinary memory guard, resource limits and build-first order.
This is a platform discriminator, not ClamAV/JNI, authenticated definitions,
archive scanning, scanner coverage or universal vendor isolation verification.
Never distribute its APK. After opt-in compilation, clean ordinary debug, test
and release assembly and inspect actual DEX/manifest/resource exclusion before
using normal APKs; source-set declarations alone cannot prove artifact exclusion.
See P-047 (local `../plan/tickets/P-047-local-archive-scanning-feasibility.md`).


### Hidden-network foundation checks

`--onion-classifier` uses the ordinary APK and runs exactly one local production
checksum/parser test. `PURL_ONION_EXPECTED_SDK` must be30 or36; the runner verifies
the actual guest SDK/ABI before instrumentation and requires one fresh matching XML
without skips. No viewer, Tor bootstrap or onion visit is performed. This does not
verify browsing. The paired minimum-API cell requires a prepared owned API30 AVD
via `PURL_TEST_AVD` and `ANDROID_AVD_HOME`, retaining the same memory guard.

`--i2p-local-startup` uses the same opt-in no-INTERNET I2P diagnostic APK and pinned
jars as `--i2p-feasibility`, but selects only the separate real-router local exchange
method and explicit command. The old offline discriminator remains separately
selectable. It disables transport sockets/reseed/SNTP/UPnP and exchanges bounded
bytes between two local Destinations with zero-hop fixture tunnels. This is real
local startup, not remote I2P readiness or anonymity. The private process has phase
and absolute retirement watchdogs; a first failed seam is terminal, with no new
worker or automatic replay. Exact SDK, fresh-single-method XML and owned-emulator
cleanup checks apply. Both profiles remain unexposed production capability gates.


For `--i2p-local-startup`, successful exact device XML is also checked against a
bounded whole-generation threadtime capture after worker retirement. The host
`i2p-startup-results.py` requires a unique attributed success/retirement and rejects
AndroidRuntime errors from that worker, including after RESULT. Missing/ambiguous
capture is incomplete. Logs and admission JSON stay in the run directory. This
prevents concurrent router-thread crashes from being mistaken for a passing gate;
it establishes no peer readiness or graceful production Stop. The real API36
observation that exposed the race is retained as a failed/incomplete gate.

## Owned I2P HTTPS functional profile

`--i2p-owned-tls` requires `PURL_I2P_TLS_PROFILE` to identify an explicitly
prepared local init script with synthetic destination metadata and a debug-only
fixture CA. It selects exactly
`I2pOwnedTlsDeviceTest#validAndRejectedTlsUseActualI2pAdapterAndNativeEngine`,
which includes positive/negative TLS, then the same viewer's script-off choice
and native form-consent/body/GET-redirect checks,
with `purlI2pOwnedTls=true`, focused signed-bootstrap JVM checks and debug lint.
It preserves the standard memory/device/health/serial/cleanup guards and uses a
15-minute connected deadline. Missing/stale/extra/skipped/failed device results
refuse the run. The host endpoint is independently bounded and must already be
ready. This profile also uses the disposable `-read-only` guest overlay and
owned virtual-Ethernet capture, so fixture trust does not persist in the AVD.
No benchmark or public/default-trust certificate claim follows.

Ordinary sources now admit HTTP80 and HTTPS443 following the scoped positive
phone TLS check. This local profile adds only synthetic metadata and debug fixture
trust; normal hostname and chain verification stay active. Never distribute this debug profile; clean and
inspect ordinary APKs afterward. See `app/src/i2pFunctional/README.md` for the
separate test-only confinement attach agent and its exact scope.

`--i2p-lifetime` selects exactly the two opt-in `I2pLifetimeDeviceTest` methods
with `purlI2pLifetime=true`, ordinary sources/trust, all ordinary JVM checks and
lint, and the same build-before-boot/resource/device/cleanup guards. Its connected
ceiling is20minutes within the unchanged25-minute scope. The methods check the
actual unclaimed private-service deadline and a real background/return/explicit
restart flow. Missing/stale/failed/skipped methods refuse the run. These fixtures
pass on the recorded API34/arm64/4096 phone; that is not an emulator or all-device
claim. See the P-046 rework status for exact evidence and remaining gates.


`--i2p-adverse` selects exactly the two `I2pAdverseDeviceTest` methods with
`purlI2pAdverse=true`, ordinary sources/trust and the standard resource/device,
health, build-before-boot and cleanup guards. This mode and owned-TLS add `-read-only`
(discard guest disk changes) and `-tcpdump` (owned virtual-Ethernet capture in the
run directory). Its device-wide screen/Wi-Fi commands refuse before action unless
the actual cell is API36/x86_64/64-bit/4096 with positive qemu identity, initially
enabled Wi-Fi and an unsecured keyguard. Restore occurs in finally; the disk
overlay is discarded on exit. Connected ceiling is20minutes within the unchanged
25-minute scope. It checks real ready-generation screen-off and network
loss/replacement retirement, original process/barriers, identity preservation and
no automatic restart/replay. Screen-off coverage is not a secure-PIN experiment.
Compilation and mocked runner tests do not establish actual runtime success.

### Actual I2P DNS hints

`--i2p-dns` runs only `I2pDnsDeviceTest#realI2pHintsHaveDirectEngineAndResolverControls`
with explicit `purlI2pDns=true`, the ordinary app, read-only emulator overlay and
`i2p-ethernet.pcap` capture. It keeps the normal resource/health/device/cleanup
guards. The selected cell is API36/x86_64/64-bit/4KiB. It brackets synthetic
ordinary/onion/I2P static/dynamic hints with resolver calibrations and ordinary
Direct renderer controls; I2P cells require actual private-router readiness and
matching current native/renderer leases. No destination fetch is permitted by
the synthetic documents. The Direct test client returns only the exact owned
control document without destination network I/O; it does not claim Direct TLS.
Pre-Start unavailable and post-Stop destroyed renderers execute no invented hint
cells. Instrumentation success alone does not establish DNS containment or even
a packet-observer positive: inspect exact-name questions, bracketing controls and
clock envelopes in the terminal capture. Preserve XML, APK/source hashes, raw
synthetic receipts and actual provider facts before another build.

The first default-Netsim and second legacy-option captures both missed resolver
calibrations despite passing actual-route instrumentation. Their packet results
are inconclusive. The ineffective backend override is removed; connectivity is
saved in `i2p-dns-network-before.txt`. Positive observer controls remain required.

The DNS mode also requires installed `strace` and filters successful explicit
UDP53 `sendto` calls from only its owned emulator descendants into `dns-sends.jsonl`.
Unrelated payloads are discarded before persistence; `dns-sends.health.json`
records bounds and terminal observer health. A private `ANDROID_TMP` namespace
keeps Netsim ownership within the run. The tracer and remaining traced children
retire during cleanup. Existing resource accounting uses the actual emulator PID.
This is a host-side send observation, without guest UID, `sendmsg`, connected-UDP,
TCP/encrypted DNS or universal containment attribution. Require bracketing
resolver and Direct engine controls before interpreting an I2P observation.

### Actual I2P shared visible owners

`scripts/test-local.sh --i2p-shared-owners` selects exactly
`I2pSharedOwnersDeviceTest#realVisibleOwnersShareRejoinAndStopWithoutReplay` with
`purlI2pSharedOwners=true`. It retains the same preflight/resource/health/cleanup
guards and disposable read-only disk. A trusted private pURL-owned Android display with
two bounded consumed image buffers supplies a second actual visible Activity;
there is no lifecycle injection, system-setting change or secure-window bypass.
Only on the positively identified API36/x86_64/ranchu emulator, the test adopts
`ADD_TRUSTED_DISPLAY` for display creation and drops it immediately. Actual app
launch, admission and I2P work then use ordinary identity. The app manifest grants
neither embedding nor this permission. The test requires post-drop launch admission.
It requires actual display launch admission, shared real I2P readiness, close/
return/explicit join without replay, shared Stop and original retirement. Refused
display admission is a failed/unavailable check, not a passing simulated owner.
This scoped multi-display check does not establish all split-screen/device cases.

### I2P interruption and parent loss

`--i2p-write-fault` runs the ordinary-package, explicitly selected API36/x86_64/4KiB interrupted-netDb-write check on a disposable read-only emulator. Its bounded host JDI observer must identify the original upstream writer and opened/truncated descriptor; both its receipt and the exact passing instrumentation method are required. No test agent or fixture trust is packaged into ordinary APKs. This is a functional fault check, not a performance measurement.

`--i2p-parent-loss` installs the ordinary APKs on the same disposable cell using an explicit serial. It deliberately crashes only its own instrumentation/main process after a host acknowledgement of both original process identities. The raw expected crash is preserved separately from independent retirement observations and a second, normally passing cold-admission method. It does not use AGP's post-test uninstall, and never runs on a connected phone. Existing memory, scope, boot and cleanup guards apply to both profiles.

`--i2p-byte-fence` uses the ordinary installed budget/controller on that disposable cell. Two owned numeric-loopback sockets carry a finite known payload through real peer/reseed leases with the unchanged256MiB ceiling; the host counts/hashes the actual bytes independently. Original private retirement, the authenticated byte-limit record and every preparation retirement barrier must pass separately. JDI suspension isolates this lease-level check from competing private traffic; it is not NTCP encryption, reseed TLS, an active renderer or a benchmark. Its host helper is never an Android build input; all mappings/sockets/debugger state are owned and bounded by the runner.


`--i2p-first-use` runs one exact ordinary-package first-use consent/recovery method
on the disposable API36/x86_64/4KiB emulator. It requires positively absent router
state and initializes only its fresh empty naming store. Default unchecked Open
must refuse before preparation, preserve names/preferences and leave the original
native coordinator usable by Direct and controlled-Tor leases. It also checks
malformed-root refusal without repair, separately consented real I2P readiness,
Stop and unchecked saved-identity reuse. Tor readiness is a fixture; proxy/broker
ownership/clearing are real. No page is loaded. Never run this fixture on a phone;
it requires ranchu and never deletes existing router authority. Existing resource,
exact-selection, stale-report and cleanup guards apply.

The same method injects a synthetic blocked-network callback at the actual naming
RouteUse insertion, after network admission and before preparation construction,
for both fresh and saved-identity Starts. A test-only map wrapper performs the
ordinary insertion then invokes the original callback on its registered network
thread. It requires the original current fence to revoke, recoverable Activity
refusal, zero remaining naming uses, no new preparation/service/native reservation,
unchanged authority/preferences and later explicit real readiness/Stop. The empty
original map and synthetic observation are restored; no production hook or OS
network setting changes. This checks exact ordering, not natural network loss.


The extended `--i2p-shared-owners` method also forces overlapping confirmed Starts
before identity completion and while actual naming is READING. Test-only bounded
jobs hold the original observation/naming executors; no production hook or fake
retirement is added. A second visible screen must receive the existing recoverable
conflict without preparation/Load, then join the same active preparation explicitly
before readiness. Both holds always release; the earlier close/return/rejoin/shared
Stop coverage remains in that exact method.

## Explicit live-transfer functional checks

`scripts/test-local.sh --live-delivery` builds the ordinary APK/test APK and a small
synthetic Linux counterpart before starting its owned emulator. Export
`ORG_GRADLE_PROJECT_purlGoPath` as the same pinned Go1.27.4 SDK root used by the native
build. The profile requires public network access to the official mailbox/transit
servers and real native Tor for its Tor cases. It selects exactly nine
`LiveDeliveryDeviceTest` methods and accepts no failure/error/skip. The expanded
matrix includes128 MiB document-picker sends, general receive/export and native-Tor
receive/resend, in addition to the original byte/preview/refusal/retirement and
five-minute deadline checks. It allows90 minutes for instrumentation and120 minutes
for the total build/boot/test scope and the original host peer. Recorded component
methods total48m19s before the original Tor route-loss method, and one repeated
Tor receive progressed only about45 MiB during the former10-minute fixture wait.
Large Tor fixture waits therefore allow35 minutes per transfer and their Go
counterpart40 minutes. Direct large-file waits remain10 minutes. These finite
test budgets do not change the product deadlines or establish a minimum public
Tor throughput. Component timings are not a combined-run pass. Each code retains
its separate30-second handoff bound; memory/CPU/lock/ANR guards stay intact.

For the two owned API30/36 AVDs, `PURL_TEST_READ_ONLY=1` selects the existing read-only
emulator flag in this profile. Foreign AVDs refuse the opt-in. Ordinary read-only
runs still require their focused method/class. API36 may use its explicit
`PURL_TEST_GUEST_PROFILE=3072x4`; this changes no host resource cap.

`PURL_LIVE_DIRECT_ONLY=1` selects exactly seven Direct methods through markers and
exact-name XML verification, omitting native-Tor methods before discovery.
It establishes only the selected scope. Adding `PURL_LIVE_GENERAL_ONLY=1` selects
exactly the two general-file Direct methods; that option requires Direct-only.
`PURL_LIVE_PYTHON_CLIENT` may identify an executable unmodified magic-wormhole0.24.0
client only for that exact general-only Direct selection. The runner verifies the
version and uses the independent-client adapter; no Python package becomes a
production dependency. Without it, the pinned Go counterpart remains in use.

`PURL_LIVE_TOR_ONLY=1` selects exactly two `NativeTorLiveCase` methods, including
128 MiB general receive/resend. It requires --live-delivery, read-only mode and an
owned API30/36 AVD, and conflicts with Direct-only. The profile owns/forwards its
SDK argument; tests verify actual SDK/64-bit ABI/page/hardware and the production
NativeBackend. Exact fresh XML must contain both required names and zero
failures/errors/skips. Default remains all nine methods. Go/peer/nonce, actual
native readiness, bytes/hash/ACK, original route/loss and retirement checks apply;
a passing subset establishes only that scope.

Add `PURL_LIVE_TOR_LIFECYCLE_ONLY=1` to that owned Tor-only selection for exactly
`torLossBeforeAndAfterReceiptRetiresAndPreservesOriginalDecision`. This opt-in uses
small offers and a small Selected-post receipt to check Tor loss before receipt,
explicit recovery without replay, and preservation of the exact item/digest after
receipt. It also rejects missing/coerced peer outcomes and unmatched socket closure.
It does not repeat the16/128MiB transfers. Its fresh XML must contain only that
method with no failures/errors/skips. The original two-method/default matrices
exclude its marker and retain their existing cases and exact-result guards.
Behavior-specific evidence on the same product APK can be combined; a failed
combined profile remains failed and is retained. Re-run affected cases or a
specific unresolved assertion, not the complete matrix after a fixture-only edit.

If native startup reaches its unchanged90-second TIMEOUT, the fixture records
that first failure and permits one actual tap on the existing visible Retry.
It verifies that the same backend, any already-published service, pending item and entered code remain,
with no transfer running or offer published, then requires actual READY before
proceeding. Other failures still fail immediately. This follows the existing
isolated native-readiness probe; it changes no product deadline, starts no hidden
transfer and makes no cold-bootstrap timing claim. Original byte/hash/route-loss
and retirement assertions remain required.

The temporary counterpart exists only during that run. Codes remain in private
pipes and transient app-cache controls; retained host results contain synthetic
length/SHA/ACK/admitted-socket-closure observations. Counterpart-local cancellation
is reported separately and never stands in for app retirement or peer notification.
The profile adds no diagnostic source overlay, product listener, scanner or automatic
retry. Preserve failed results; inspect a causal failure before another attempt.
Physical-device checks use the same ordinary APK/tests and equivalent bounded host
controls, selecting the exact authorized serial and preserving data/settings.


The separately user-approved P-053 `--dns-vpn-i2p-seed` mode uses
`test-dns-seed.init.gradle`, exact original source pins and excluded replacement
copies for the original controller/private fetch/TLS and diagnostic guard. It
captures the underlying Network before TUN, admits one exact private-worker seed
lookup within the unchanged original fetch watchdog, and requires a real WebView
seed hint to remain refused. It preserves fresh identity/names on a negative
result; no reset or automatic retry. Requires PURL_DNS_VPN_EXPECTED_SDK=30 or36,
owned read-only x86_64 guest and8GiB host admission. It is not a production VPN,
ordinary dependency change, all-DNS claim or B-13 amendment. Clean/rebuild and
inspect actual ordinary DEX/manifest exclusion after any run of this overlay.

Set `PURL_DNS_SEED_OBSERVATION=1` with `--dns-vpn-i2p-seed` to launch the
emulator under the existing bounded host DNS tracer and runs `dns-seed-results.py` after its original reader reaches EOF.
Only this explicit observation option opts into retaining the literal pinned seed alongside existing
synthetic controls. Both successful explicit UDP53 sendto/sendmsg are observed;
record syscall entry/return and live original host identities, not guest UID.
Before/after unique synthetic controls calibrate clock uncertainty without seeding
the real seed cache. Missing A/AAAA positives, ambiguous timing, stream/identity
failure or outside-lookup seed sends refuse the scoped gate. This is not connected
UDP/TCP/encrypted DNS, physical netd-query cancellation or production acceptance.

Without that option, the seed mode remains the separate functional component test;
there is no automatic fallback after trace failure. Invalid values or use with
another mode refuse before build. The observation-mode receipt is stored in the
run directory. Functional success cannot replace the required original ownership
observation before production acceptance. API36 expanded-trace boot timed out;
API30 captured original outside controls and worker-window seed A/AAAA questions,
but its missing hint TUN positive still refuses acceptance. See scoped P-053 DNS
feasibility evidence rather than treating either packet silence as containment.

### P-053 original Library memory-receipt timing probe

`PURL_LIBRARY_MEMORY_RECEIPT=1` is an explicit test-only timing investigation,
accepted only with `--full`, `PURL_TEST_READ_ONLY=1`, an owned
`Purl_P053_API30_ReadOnly` or `Purl_P053_API36_ReadOnly` AVD, and exactly
`PURL_TEST_CLASS=crypto.crab.app.purl.model.OwnedLibraryMemoryDeviceTest#cancellationAfterOriginalReservationPreservesItsExactRetirementReceipt`.
Use the existing actual launch floor `PURL_MIN_AVAILABLE_MIB=8192`; do not lower it.
The API36 guest additionally keeps its established explicit3072x4 profile.
Conflicting instrumentation selectors/nonce arguments are refused. The isolated
method is excluded from ordinary suites and receives a new runner-generated nonce.

The bounded host JDI observer runs inside the same resource scope. It validates
original storage PID/UID/startticks, holds only the original worker at the
128KiB UiMemory receipt boundary, and lets the real client cancellation executor
complete its original RPC. No production hook, payload, kept item, root, phone,
process kill, data reset or reservation refund is involved. The test requires the
same returned allocation id, actual original Memory END and restored pending
charge; cancellation ACK alone proves no cleanup. Host receipts also require
worker resume, JDI disposal and removal of the original ADB forward. Cleanup owns
the observer and emulator even when the deliberate baseline negative fails.
Source/observations decide whether the timing exists; no acceptance follows merely
from a successful debugger connection. This profile selects no production change.

The timing probe's ready record uses an atomic file in its fresh, nonce-bound
private test cache directory, shared with its existing armed/held/release/detached
handshake. The host reads only that exact bounded record through run-as and
validates its shape/nonce/path/runtime/PID/UID/startticks before JDI forwarding.
An unknown package or absent record is bounded installation/startup observation;
other errors refuse. UTP retains the exact method log. A duplicate global logcat
dump is deliberately not an admission/cleanup gate: the original API30 run
observed both5s and10s filtered dumps failing to return while UTP positively
captured the app's ready record. That run is an invalid observer-startup result,
not proof of a reservation race or original Memory END. Product/test deadlines
and the original worker/physical accounting requirements remain unchanged.


P-053's terminal proxy-clear failure test requires its exact isolated selector:
`PURL_TEST_CLASS=crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay`,
`PURL_TEST_READ_ONLY=1`, one owned `Purl_P053_API30_ReadOnly` or
`Purl_P053_API36_ReadOnly` AVD, and `--full`. The runner owns its admission argument
and excludes the class from ordinary suites with the existing `IsolatedTorProbe`
marker. Real proxy application precedes the injected clear exception. The original
coordinator remains quarantined through offline recovery and a late callback; no
singleton reset or successful clearing is used as test cleanup. The runner must
retire the original guest/process before any subsequent run. This is a controlled
terminal failure, not evidence of a naturally failing provider or DNS containment.


The approved P-053 published-client debugger composition uses the exact isolated
selector `PURL_TEST_CLASS=crypto.crab.app.purl.i2p.I2pDebuggerDeviceTest#actualWorkerTimesDriveVisibleControlsWithoutAutomaticSendAndStopRetires`,
`PURL_TEST_READ_ONLY=1`, an owned `Purl_P053_API30_ReadOnly` or
`Purl_P053_API36_ReadOnly` guest and `--full`. The runner owns the SDK/trial arguments,
omits the ordinary isolated-marker exclusion only for that exact method and
allows20 minutes for the existing10-minute startup ceiling plus the bounded real
page/countdown/Stop flow. It uses published OkHttp and the original router/worker,
not the diagnostic source-client profile. It preserves identity/names and refuses
conflicting existing trust. A failure does not select another seed, retry a page
or widen TLS policy. Runtime acceptance still requires actual exact results and
original emulator retirement; the runner's fake-SDK selector tests alone are not
Android or I2P evidence.

The separate owned-endpoint P-053 debugger check is
`I2pOwnedDebuggerDeviceTest#ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger`.
The wrapper defaults to `PURL_I2P_DEBUGGER_TERMINAL=stop`. Its six other exact,
separately selected cases are `network` for
`ownedTlsPausedRequestNetworkLossRetiresWithoutReplay` and `screen` for
`ownedTlsPausedRequestScreenOffRetiresWithoutReplay`, plus `expiry` for
`ownedTlsExpiryWarnsAndStepRefusesWithoutReplay`, and `resources` for
`ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay`, and `forms` for
`ownedTlsNativeFormConsentDropAndStepsForwardOnlyOriginalPost`, and `capacity` for
`ownedLogicalCapacityRefusesSeventeenthAndStopDisposesOriginalCallbacks`. Each run selects one method
and requires its own exact result/scope; the adverse/expiry cases do not substitute
for the original body-delivery/Stop case.
Unknown/combined terminal values, class-wide and multi-method selections refuse.
Use `scripts/probes/p053-owned-debugger.py ABSOLUTE_FRESH_OWNED_SCRATCH_DIRECTORY`
inside the existing shared5G/6G/512MiB/300%scope, with its matching `PURL_TEST_SCOPE`,
`PURL_MIN_AVAILABLE_MIB=8192`, `PURL_TEST_READ_ONLY=1` and an owned API30/36 AVD.
The wrapper freezes the ordinary published-client host classpath, prepares fresh
keys/CA/nonce, builds and inspects the diagnostic APKs, boots the guest alone,
then starts the original owned I2P peer. It has no client substitution. Do not
invoke the exact device selector without its fresh verified profile/peer handoff.
The runner owns the SDK/nonce instrumentation arguments and refuses conflicting
values. Debugger mode starts only its good-certificate endpoint and publishes the
exact `owned_debugger_i2p_session` receipt; ordinary TLS fixture mode retains its
three good/wrong-host/untrusted endpoints and distinct three-session receipt.
Neither marker proves independent delivery; the original Android method must do so.

The wrapper observes the unchanged8192MiB floor for at most30 seconds after its
build; it records samples and still requires the runner's normal final guard.
Optional `PURL_I2P_HOST_PEER_CACHE` names an absolute canonical directory under
owned `.scratch/` for the host fixture only. Freeze public routerInfo files from
an actually retired owned test router, with a version1 manifest containing only
`version` and the relative-name/SHA256 `files` map. Preserve the source and record
its provenance/manifest hash. Admission refuses symlinks, foreign names, duplicate
metadata, existing targets and inputs outside20..256 files/64KiB each/1MiB total.
Compare the staged manifest hash with the frozen input. The actual host library
must initialize at least20 peers or refuse before fetching; its original
`router/wrapper.log` records the count and fetch decision. This uses the fixture's
existing peer-cache branch. It copies no router identity, names, CA/private keys
or application data and changes no Android bootstrap, readiness or runtime gate.

The controlled response sends headers and holds its body under the fixture's finite bounds,
then an explicit same-route test request releases its original body. RUN must
deliver the exact page once. Page Loaded is not original response EOF/close;
the test follows that exact work through explicit new Load and requires its
actual disposal before checking the fresh paused reservation and original Stop.
The adverse variants instead retain that exact fresh unsent pause, verify the
owned emulator's original Wi-Fi/interactive/unsecured state, change only its Wi-Fi
or screen, and require original full worker/native retirement. Restoration must
leave no pause/charge, new generation, automatic Load or resend. Identity/names
remain preserved. Event restoration is also attempted on failure. These methods
are implemented/standalone-compiled, with host selector/profile/result controls;
they are not Android runtime acceptance until their exact device method passes.
The expiry case instead keeps the original response held, requires the actual
visible final15s warning and a fresh worker observation without that exact
connection, then explicitly STEP and checks specific refusal without replay.
Missing/stale timing alone cannot pass. It retains the logical charge until
actual original request disposal, releases only the separate host fixture holder
after the failed response, and ends with original Stop/identity preservation.
The host90s, worker60s and generation/runner limits remain unchanged; this case
also awaits actual Android execution.
The resources case uses a separately nonce-gated page with two fixed stylesheets.
It keeps the main epoch through both response checkpoints, drops only one original
stylesheet before send, then off/on revokes the other old admission. An8s test-only
network gate ensures its response arrives after the new epoch, with no response
pause or main reload. Every attempted stylesheet Call is counted, including one
rejected by the test gate. The wrapper additionally requires exactly one good-endpoint
stylesheet response receipt from the original host fixture; that receipt alone is
not Android delivery or retirement proof. Failure cleanup releases the test gate
before closing the Activity. The separate forms case checks default/declined
consent, a consented unsent DROP and a fresh native POST through two pre-send
STEP checkpoints. Its four fixed attempt tags distinguish an earlier leaked
submission from the final authorized body. It requires no adapter POST or invented
response pause and exactly one final-step digest/length receipt at the host,
in addition to its exact Android result and original retirement. It is prepared
but not runtime-admitted. The separate capacity case uses the original public
WebView request bridge on bounded owned callback threads under the real route:
after explicit new Load and actual old-work disposal, one real unsent main plus15
controlled subresources fill16 same-epoch first pauses/charges. Explicit17th
refusal and exact oldest-main DROP/producer disposal/expected page failure are
followed by one oldest-original-resource DROP. A real error-document favicon may
take the main's freed slot. At most two distinct controlled refills restore16:
the14 original survivors, refill17 and exactly one of refill18 or the exact owned
favicon. The unused refill must return explicit502. All18 distinct admitted
handles must dispose through the full Stop barriers, with zero final charge.
It requires no capacity Call creation/outbound adapter invocation and explicit
refused responses, plus positive original host headers/body/release without an
capacity or unknown path receipt. Exact owned favicon404 is separately classified
without changing its response bytes; it supplies no capacity-send evidence.
Host absence alone is not no-send proof. This checks
controlled interceptor concurrency, not native page scheduling of16 resources or
physical connection exhaustion. It is prepared and still needs actual execution.
The test preserves primary failures, reports bounded stage/barrier labels and
requires retirement before restoring names. Inspect the original XML/logcat,
source/APK hashes and original namespace/boot/PID/start-tick retirement; never
promote a successful prefix or host receipt to the full method's acceptance.
After this CA overlay, clean/rebuild ordinary APKs and run
`scripts/probes/p053-owned-debugger-verify.py ordinary OWNED_OUTPUT_DIRECTORY`
to verify actual CA/assets/DEX/manifest exclusion. Never distribute diagnostic APKs.

The owned debugger wrapper additionally requires10GiB of actual available host
disk before preparation and again before guest launch. A host ENOSPC incident
invalidates affected runtime evidence even if disk space later recovers; retire
and verify the original guest/peer before a fresh attempt. Preserve completed
source/artifact evidence; byte-identical immutable saved copies may be hard-linked
only after hash verification, never linked to mutable build/current worker files.

The live-transfer test coordinator keeps a generated code event in its original
per-nonce private cache file until the test consumer deletes it. It waits at most
30seconds, within the existing overall coordinator deadline, before reading the
next peer event. Failed, unknown or late ADB observations refuse the handoff;
a fast terminal event cannot overwrite an unconsumed code. This test-file protocol
supplies no product route, payload, transport ACK or resource-retirement authority.
`python3 scripts/tests/test-live-transfer-peer.py` exercises ordering, preallocation
failure, failed/unknown ADB observations and original peer retirement on cancellation
using fake local ADB/peer processes only. These checks establish no Android or
public relay result. Codes stay in the private pipe/cache and out of host evidence.
