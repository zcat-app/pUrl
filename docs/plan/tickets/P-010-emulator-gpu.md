---
id: P-010
title: Opt into host GPU rendering without weakening local test limits
status: done
kind: feature
blocked_by: []
spec_refs: []
design_refs: []
---

# P-010: Opt into host GPU rendering without weakening local test limits

## Problem and evidence

The local Android test runner hardcodes `-gpu auto`. On the Ubuntu 24.04/X11
Intel Iris Xe / NVIDIA RTX 4050 workstation, emulator 37.2.12 continued selecting
software rendering after a genuine `glxinfo` utility was made available through
a process-only PATH. An explicit host trial selected different Vulkan/GLES GPUs
and crashed before boot. This does not establish the crash's cause.

A temporary copy of the runner changed only `-gpu auto` to `-gpu host`. With
process-local NVIDIA PRIME offload variables, it selected the RTX 4050 for both
Vulkan and GLES and passed smoke 1/1 and full 23/23 on 2026-10-03. The smoke
still approached the 5 GiB memory high watermark. These observations do not prove
general stability, memory savings, or the cause of prior System UI failures.

Local evidence: `.scratch/journal/08-emulator-gpu/diagnosis.md` and `decisions.md`,
`.scratch/p010-nvidia-smoke/`, and `.scratch/p007-full-nvidia-verified/` (including
`launch.txt`, `runner.diff`, and device XML). These ignored artifacts are local
investigation evidence, not portable prerequisites or validation of this final
parameterized implementation.

A subsequent P-009 host run also crashed with aligned NVIDIA GLES/Vulkan.
A process-local `ANDROID_EMULATOR_FEATURES=-Vulkan` rerun completed all 32
checks without an emulator crash (30 passed; two popup checks required correction).
This is additional environment evidence, not final P-010 runtime validation.

## Approach and boundaries

Add `PURL_TEST_GPU=auto|host` to the existing runner, defaulting to `auto` only
when unset. Reject other values before preflight/build/launch. Report the requested
mode in preflight output and the run summary, while preserving actual renderer
evidence in `emulator.log`. Document the local opt-in NVIDIA recipe and its genuine
`glxinfo` prerequisite in [local testing](../../process/local-testing.md).

Keep all resource thresholds, cgroup limits, test assertions, serialized build and
device phases, owned-emulator cleanup, and timeouts. Do not change application
behavior, global environment, drivers, packages, SDK/AVD settings, or the default
GPU mode. Do not infer the actual GPU from a requested flag or environment variable.
Implementation was isolated from P-007; root coordinates runtime validation and
review after P-007 integration.

## Acceptance

- [x] Unset GPU setting passes `-gpu auto`; explicit `host` passes `-gpu host`
  through the resource-limited runner.
- [x] Invalid values, including empty strings, fail before build/emulator launch.
- [x] The requested GPU mode is reported separately from actual renderer evidence.
- [x] Document a process-only NVIDIA launch with genuine `glxinfo` on PATH and
  `__NV_PRIME_RENDER_OFFLOAD=1`, `__GLX_VENDOR_LIBRARY_NAME=nvidia`, and
  `__VK_LAYER_NV_optimus=NVIDIA_only`; resource and cleanup protections survive.
- [x] Verify the final integrated host profile with the documented bounded smoke
  run: intended renderer/feature configuration, passing selected device test, resource
  counters, and owned-emulator cleanup.
- [x] Record fresh-context Astra/high independent review and integrate the change.

## Verification

2026-10-03 source validation in the isolated P-010 worktree:

- Passed `shellcheck scripts/test-local.sh` and `bash -n scripts/test-local.sh`.
- Passed `python3 scripts/tests/test-local-runner.py`: 11 tests in 19.467 seconds.
  Tiny fake SDK/build processes run in real bounded systemd scopes. The new
  coverage observes default/host emulator arguments and reporting, rejects invalid
  GPU values before build/launch, and checks cleanup through the shared fixture.
  Existing refusal, failure, release, probe-selection and XML checks also passed.
- Root validation: final `PURL_TEST_GPU=host` runner smoke passed 1/1, with
  process-local NVIDIA variables and `ANDROID_EMULATOR_FEATURES=-Vulkan`.
  Actual NVIDIA GLES and disabled Vulkan are recorded in emulator logs. Debug
  assembly, existing 21 JVM tests and lint zero errors passed/up-to-date.
  Scope peak5,270,999,040bytes; high/max/OOM0, minimum host available7,795MiB;
  owned emulator stopped. Evidence `.scratch/p010-final-smoke/` and
  `.scratch/local-test-2oQTCzrV/`. No global configuration changed.
- Earlier temporary-runner smoke/full results above are supporting evidence only.

## Review and completion

APPROVE, no blocking findings or missing required validation. Reviewer
`/root/p010_reviewer`, fresh-context `gpt-6-astra`, high effort; base `36ccc21`,
five-file packet SHA256
`c1ea4d3ddd8ab00cd042d8be717c12acd3ed35b0c177dc9b362729c174b98e5e`.
Reviewer verified file/runner identity, smoke XML, renderer/resource/cleanup logs,
21 JVM results and lint; independent Shellcheck, Bash syntax, diff and all11fake
runner tests passed (19.838s). Optional documentation findings were corrected:
historical Vulkan-enabled trials distinguished from the current Vulkan-disabled
recipe, and stale runtime-pending text removed. Executable contents unchanged.
Locally integrated; no push or release. No general stability/memory-saving claim.
