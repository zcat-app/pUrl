# Resource-aware local Android tests

On this workstation, use the ordinary user account only. The user prohibits root,
`sudo`, administrator prompts and privileged GPU/power changes. Host execution
permission does not authorize elevation to root.

On a Linux development machine with systemd and cgroup v2, prefer:

```bash
scripts/test-local.sh --check  # preflight only; no build or emulator
scripts/test-local.sh --smoke  # build + all JVM/lint checks + one WebView device test
scripts/test-local.sh --i2p-browsing # ordinary app: explicit Start, real I2P page, Stop and same-identity restart
scripts/test-local.sh --full   # build + all JVM/lint checks + full debug device suite
scripts/test-local.sh --release # same limits; non-debuggable release device suite
scripts/test-local.sh --tor-readiness # isolated real Tor bootstrap/public diagnostic
scripts/test-local.sh --tor-coverage # isolated local browser/proxy traffic matrix
scripts/test-local.sh --hidden-routes # opt-in synthetic native hostname policy gate
PURL_I2P_EXPECTED_SDK=36 scripts/test-local.sh --i2p-feasibility # offline pinned-library discriminator
PURL_I2P_EXPECTED_SDK=36 scripts/test-local.sh --i2p-local-startup # real router, local connected streaming only
PURL_ONION_EXPECTED_SDK=36 scripts/test-local.sh --onion-classifier # local checksum/admission on actual SDK26 or36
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

The smoke command is an actual controlled trial, not a simulated execution. It
checks enabled JavaScript and inspected POST bodies through the real viewer. Use
`--full` for a ticket requiring the full debug device suite. `--release` uses the
existing opt-in release init script with the local debug key;
its APKs are for testing only. Normal release signing is unchanged.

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

After boot and the existing unlock key, a read-only health gate waits at most 45
seconds for enabled, unfrozen input dispatch and a responsive application window
focused on display 0. Any ANR recorded in the current boot refuses the run before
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
[P-029](../plan/tickets/P-029-request-debugger.md).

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
The checked-in runner defaults remain unchanged; selected follow-on profiles must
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
and completed clean-build check for the identified ordinary APK are recorded in [P-036 verification](../verification/P-036-device-compatibility.md).
Exact XML preserves scope.
Unfiltered raw instrumentation fails missing required
matrix arguments. See [P-036](../plan/tickets/P-036-device-compatibility.md) for exact
selectors, scope and the unavailable strict-mode boundary.

Guest page admission uses one valid `getconf PAGE_SIZE` result where available,
otherwise a bounded binary auxv observation with strict native32/64-bit AT_PAGESZ
parsing. Unknown/malformed/duplicate/timeout/mismatched receipts refuse the run;
the target process still independently asserts `Os.sysconf` and64-bit execution.
These are observed userspace interfaces. The x86_64 16KiB image emulates that
interface over4KiB backing; it does not establish native16KiB hardware or assistance
off. Physical ARM16KiB and strict assistance continuity remain separate evidence.

For a prepared API26/x86_64/4KiB AVD, apply the current Intel environment described below
and these arguments (replace the AVD with the actual prepared cell):

```bash
env PURL_TEST_AVD=Purl_Compat_API26_x64 \
  ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk=26 \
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

## SDK and emulator setup

Provide JDK 25 via `PURL_TEST_JAVA_HOME` and the SDK via `ANDROID_HOME` (or
`ANDROID_SDK_ROOT`). The runner uses the explicitly configured JDK rather than
inheriting the shell; both
the launcher and Gradle daemon use that JDK. Defaults match the workstation JDK path
in AGENTS.md and `$HOME/Android/Sdk`. The selected AVD must already exist; default name is
`Medium_Phone_API_36.0`, overridable with `PURL_TEST_AVD`.

Ordinary app builds also generate the `liveDeliveryNative` dependency offline.
Configure local Go1.26.9 with untracked `purlGoPath` and NDK29.0.14206865 through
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

The upgraded build needs SDK platform `android-37.1`; the test guest remains API 36.
Keep generated AVD data and SDK paths out of Git. No additional system image is
installed by this setup. Tests run without a visible window; this does not replace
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
verification and review gates in [P-010](../plan/tickets/P-010-emulator-gpu.md).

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
[P-045](../plan/tickets/P-045-hidden-route-feasibility.md) for observed scope/failures.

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
in `i2p-feasibility-logcat.txt`. See [P-046](../plan/tickets/P-046-embedded-i2p-feasibility.md)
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
workflow supplements the verification requirements in [workflow.md](workflow.md).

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
[P-018](../plan/tickets/P-018-viewer-lab.md) and
[P-019](../plan/tickets/P-019-cdp-gates.md), and
[P-020](../plan/tickets/P-020-gecko-gates.md), and
[P-021](../plan/tickets/P-021-purl-fit.md). Do not distribute the lab APKs.

## Opt-in scanner isolation discriminator

`--scanner-isolation` applies `scripts/test-scanner-isolation.init.gradle` with
`-PpurlScannerIsolation=true` in both build and connected phases. Set
`PURL_SCANNER_EXPECTED_SDK=26` or `36`; guest admission requires that actual SDK,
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
See [P-047](../plan/tickets/P-047-local-archive-scanning-feasibility.md).


### Hidden-network foundation checks

`--onion-classifier` uses the ordinary APK and runs exactly one local production
checksum/parser test. `PURL_ONION_EXPECTED_SDK` must be26 or36; the runner verifies
the actual guest SDK/ABI before instrumentation and requires one fresh matching XML
without skips. No viewer, Tor bootstrap or onion visit is performed. This does not
verify browsing. The paired minimum-API cell can use the existing owned API26 AVD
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
`ORG_GRADLE_PROJECT_purlGoPath` as the same pinned Go1.26.9 SDK root used by the native
build. The profile requires public network access to the official mailbox/transit
servers and real native Tor for its Tor cases. It selects exactly the six
`LiveDeliveryDeviceTest` methods, excludes no failure/skip, and allows25 minutes for
the combined functional/deadline cases, including the actual five-minute held-main
case. Its total build/boot/test scope is35 minutes; memory/CPU/lock guards and
individual product deadlines remain unchanged.

The temporary counterpart exists only during that run. Codes remain in private
pipes and transient app-cache controls; retained host results contain synthetic
length/SHA/ACK/admitted-socket-closure observations. Counterpart-local cancellation
is reported separately and never stands in for app retirement or peer notification.
The profile adds no diagnostic source overlay, product listener, scanner or automatic
retry. Preserve failed results; inspect a causal failure before another attempt.
Physical-device checks use the same ordinary APK/tests and equivalent bounded host
controls, selecting the exact authorized serial and preserving data/settings.
