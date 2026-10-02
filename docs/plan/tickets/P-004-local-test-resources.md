---
id: P-004
title: Bound local emulator test resource use
status: done
kind: defect
blocked_by: []
spec_refs: []
design_refs: []
---

# P-004: Bound local emulator test resource use

## Problem and evidence

On the 16 GB development workstation, the kernel recorded a global out-of-memory
kill of a Gradle daemon on 2026-10-03 at 00:38, with all 4 GB swap exhausted. The
emulator held about 3.3 GiB resident memory at that point. The previous launch forced
software graphics, requested eight guest cores (clamped to six), and overlapped
build/check work with a running emulator. These observations establish memory
exhaustion and inefficient settings, not the cause of every reported desktop crash.

## Approach and boundaries

Add a Linux/systemd local runner with three modes: read-only preflight (`--check`),
one WebView/device smoke test (`--smoke`), and the complete debug suite (`--full`).
Build APKs, run JVM tests and lint before starting the emulator. Limit Gradle to two
workers, disable daemon reuse, and lower scheduling priority. Run the entire workload
in a systemd scope with 5 GiB memory high watermark, 6 GiB hard RAM cap, 512 MiB swap
cap, 300% CPU quota, and grouped OOM handling. Refuse launch below 8 GiB available RAM
and when another ADB device is attached. These controls bound this workload; they do
not guarantee desktop stability against unrelated applications consuming memory.

The workstation AVD is adjusted to two cores, 2048 MiB RAM, 720x1600 / 280 dpi, GPU
auto. Its original configuration is backed up in ignored local evidence. The runner
uses emulator 36.1.9's `auto-no-window` selection to permit host GPU rendering when
headless, and terminates its own emulator after tests or failure. It records resource
samples and cgroup peaks/events in `.scratch/`. SDK paths, AVD data, and backups stay
out of Git. No system swap, drivers, user applications, or production app behavior
are changed. The script requires Linux, cgroup v2, a working systemd user manager,
JDK 21, installed SDK, and a pre-existing AVD.

## Acceptance

- [x] Preflight and insufficient-memory checks do not launch builds/emulators.
- [x] Builds precede emulator startup, run with bounded workers and a single-use daemon.
- [x] Emulator uses the lighter configuration with working acceleration.
- [x] One controlled smoke trial passes and captures resource measurements.
- [x] The owned emulator stops at completion; failure cleanup and resource limits
  are verified without stressing the host to OOM.
- [x] Future-agent instructions use the resource-aware runner for local device work.

## Verification

Planned: shell syntax, read-only preflight, intentionally unsatisfiable memory
threshold, a single actual `--smoke` run, cgroup/renderer/device evidence, and cleanup
checks. This is tooling validation, not a replacement for each app ticket's required
full device suite. Independent Astra/high fresh-context review required before local
integration.

Results on 2026-10-03:

- `bash -n scripts/test-local.sh` and ShellCheck passed.
- `--check` passed without build/emulator startup. An intentionally impossible
  `PURL_MIN_AVAILABLE_MIB=999999` check refused work. The actual guard also refused
  a trial at about 7.6 GiB available; the user freed memory before the real run.
- Five lightweight runner tests passed: low-memory refusal, build failure without
  emulator startup, live-port refusal, device failure cleanup, and success cleanup. They simulate SDK
  and build processes, not Android behavior. An attempt to run them during the real
  emulator trial encountered the occupied port; another retry encountered lingering
  TIME_WAIT sockets after shutdown. The port probe now uses SO_REUSEADDR to permit
  closed connections while rejecting a live listener. All five fixtures passed
  after that change; it does not alter emulator execution.
- An initial launch rejected an unsupported systemd property before doing work;
  the runner now uses the installed systemd 255's `OOMPolicy=kill`. The first build
  attempt exposed inherited JDK 25 incompatibility before any emulator launch;
  final code selects/checks JDK 21 and explicitly passes it to Gradle.
- One actual `--smoke` trial passed: debug/app-test assembly, all 14 JVM tests, lint
  (0 errors / 285 warnings), and the viewer JavaScript/POST-body device regression.
  The build was warm/cached; this is not a clean-build benchmark or full device suite.
- Actual limits: `memory.high=5368709120`, `memory.max=6442450944`,
  `memory.swap.max=536870912`, `memory.oom.group=1`, `cpu.max=300000 100000`.
- Combined cgroup peak: 5,371,146,240 bytes (~5.00 GiB). Emulator sampled peak RSS:
  3,078,944 KiB (~2.94 GiB). Host minimum sampled MemAvailable: 7,941 MiB (~7.75 GiB).
  Memory high-watermark throttling occurred; hard-limit hits and all OOM counters
  were zero. The quota trades speed for desktop headroom; these figures are not a
  controlled before/after performance comparison.
- Emulator 36.1.9, API 36, 720x1600 at 280 dpi. Automatic GPU selection warned of a
  possible driver bug and chose SwiftShader. Hardware rendering is therefore not
  claimed; a newer emulator is separately authorized follow-up work.
- The owned emulator stopped after testing; ADB and process checks found no remaining
  emulator. No system swap, driver, or unrelated application changes were made.

## Review and completion

Independent reviewer `/root/p004_reviewer`, model `gpt-6-astra`, effort `high`,
`fork_turns: none`: **APPROVE**, no blocking findings or required checks missing.
The reviewer independently reran all five fake-process tests, ShellCheck, syntax,
preflight and whitespace checks, and inspected the actual smoke evidence.

Reviewed base `a66d0bd`; diff SHA-256:
`06cbc20889ad5cc106454688d55ff289124d65f1b81d15f60ecc44f269e889fa`.
Only this review/completion record changed after approval.

Optional follow-ups: verify the systemd user manager/cgroup v2 during preflight, and
explicitly target the owned emulator in connected tests to also cover a device
attached after the current attachment check. Neither blocks the bounded workstation
setup; other platforms and concurrent device attachment are not validated here.

Integrated locally on `main` as `P-004: Bound local emulator test resource use`.
No push or release. Build-tool, emulator-version, and library upgrades are separately
authorized follow-up work.
