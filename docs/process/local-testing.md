# Resource-aware local Android tests

On a Linux development machine with systemd and cgroup v2, prefer:

```bash
scripts/test-local.sh --check  # preflight only; no build or emulator
scripts/test-local.sh --smoke  # build + all JVM/lint checks + one WebView device test
scripts/test-local.sh --full   # build + all JVM/lint checks + full debug device suite
scripts/test-local.sh --release # same limits; non-debuggable release device suite
scripts/test-local.sh --tor-readiness # isolated real Tor bootstrap/public diagnostic
scripts/test-local.sh --tor-coverage # isolated local browser/proxy traffic matrix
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
8192 MiB of `MemAvailable` is required; `PURL_MIN_AVAILABLE_MIB` may raise that floor.
It refuses an already attached ADB device to avoid testing on an unintended phone
or emulator. Close/disconnect other test devices first; it never stops them for you.

Build/JVM/lint work finishes before emulator startup. Both Gradle invocations use
two workers, no parallel project execution, low priority, and `--no-daemon` so an
existing unrestricted daemon cannot escape the run's resource limits. Gradle may
still create a single-use daemon; it exits when its invocation ends.

The entire run uses a systemd user scope with:

- 5 GiB RAM high watermark, 6 GiB hard memory limit, and 512 MiB swap limit.
- CPU quota of 300% (three CPU cores' worth of time) and reduced CPU/I/O weights.
- `OOMPolicy=kill` so an OOM victim inside the scope causes the whole scope to stop.
- A 25-minute scope lifetime, bounded build/test waits, and emulator cleanup on
  normal completion, failure, or handled interruption.

These bounds protect against this workload growing unchecked; other applications
can still exhaust the machine. The runner does not modify swap, terminate unrelated
applications, or disable the OS memory protection. A refused run means reduce other
workloads and retry, not lower the safety threshold.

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
no audio/cameras, and port 5556. Emulator 37.2.12 uses `-gpu auto` for
automatic GPU selection while headless. On the current API 36 AVD, emulator
37.2.12 raises the requested guest RAM to 2560 MiB; the 6 GiB host scope cap still
applies. The actual renderer and RAM adjustment are recorded in
`emulator.log`; automatic selection is not proof of hardware rendering. If a future
emulator rejects this mode, update and verify the runner instead of silently falling
back to software. KVM acceleration must be usable.

The upgraded build needs SDK platform `android-37.1`; the test guest remains API 36.
Keep generated AVD data and SDK paths out of Git. No additional system image is
installed by this setup. Tests run without a visible window; this does not replace
manual layout/accessibility checks or checks on other Android versions.

The runner's refusal and cleanup paths can be checked without a real emulator:

```bash
shellcheck scripts/test-local.sh
python3 scripts/tests/test-local-runner.py
```

These tests use tiny fake SDK/build processes in real systemd scopes and simulate
only their memory-availability reading. Run them while port 5556 is free; they check
low-memory refusal, live-port refusal, build failure, device failure, successful
cleanup, release-task/owned-device selection, isolated probe selection, and
diagnostic capture before cleanup after a probe failure.
They also check that a successful Gradle exit cannot hide a failing XML result.

## Evidence and cleanup

Each execution writes ignored `.scratch/local-test-*` evidence: build/device logs,
renderer log, display information, sampled memory, actual cgroup limits, peak memory,
OOM events, and exit status. `--check` writes no run directory. A forced group OOM
or SIGKILL may prevent the summary from being written; systemd's scope still owns
the workload. Investigate nonzero exit status and never count a missing result as a
pass. CPU quota is a scheduling limit, not a promise about test duration.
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
