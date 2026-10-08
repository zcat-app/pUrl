# Resource-aware local Android tests

On this workstation, use the ordinary user account only. The user prohibits root,
`sudo`, administrator prompts and privileged GPU/power changes. Host execution
permission does not authorize elevation to root.

On a Linux development machine with systemd and cgroup v2, prefer:

```bash
scripts/test-local.sh --check  # preflight only; no build or emulator
scripts/test-local.sh --smoke  # build + all JVM/lint checks + one WebView device test
scripts/test-local.sh --full   # build + all JVM/lint checks + full debug device suite
scripts/test-local.sh --release # same limits; non-debuggable release device suite
scripts/test-local.sh --tor-readiness # isolated real Tor bootstrap/public diagnostic
scripts/test-local.sh --tor-coverage # isolated local browser/proxy traffic matrix
scripts/test-local.sh --hidden-routes # opt-in synthetic native hostname policy gate
PURL_SCANNER_EXPECTED_SDK=36 scripts/test-local.sh --scanner-isolation # synthetic isolated-process filesystem/network seam
```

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

## SDK and emulator setup

Provide JDK 25 via `PURL_TEST_JAVA_HOME` and the SDK via `ANDROID_HOME` (or
`ANDROID_SDK_ROOT`). The runner uses the explicitly configured JDK rather than
inheriting the shell; both
the launcher and Gradle daemon use that JDK. Defaults match the workstation JDK path
in AGENTS.md and `$HOME/Android/Sdk`. The selected AVD must already exist; default name is
`Medium_Phone_API_36.0`, overridable with `PURL_TEST_AVD`.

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
