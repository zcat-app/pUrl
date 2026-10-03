---
id: P-009
title: Offer an informed JavaScript choice in Tor viewers
status: done
kind: feature
blocked_by: [P-007]
spec_refs: [../../SPEC.md#b-2-no-direct-fallback-from-tor, ../../SPEC.md#b-3-viewer-controls, ../../SPEC.md#u-1-language-choice]
design_refs: [../../design/browsing.md]
---

# P-009: Offer an informed JavaScript choice in Tor viewers

## Problem and evidence

P-007 measured native page connection paths that bypass the intercepted Tor client.
The user chose to retain optional JavaScript for working sites, with a clear warning
recommending off and explicit acknowledgment of reduced protection. Ordinary
browsing must retain its existing controls. A warning does not fix native routing.

## Approach and boundaries

Before page scripts execute in a Tor viewer with scripts requested, show a localized
choice explaining that some connections may bypass Tor and reveal the IP address.
Offer recommended off, explicit continuation, and safe cancellation. Keep a visible
off/limited-protection notice and a control to revisit the choice. Do not promise
anonymity with scripts off.

Persist the choice only in that viewer's saved instance state; new viewers prompt
again. Do not change the global JavaScript preference. An observed off preference
revokes previous consent. Use the retained viewer routing choice, not the current
global Tor switch. Preserve P-006 startup/recovery gating and no replay.

The existing inspector and HTTP implementation remain shared. Its first construction
waits until initial consent is resolved on an empty WebView, then applies effective
settings before loading. Subsequent decisions reuse the same inspector registration.
Native proxy/worker enforcement, new isolation architecture and archive offline
policy are outside this ticket.

## Acceptance

- [x] An initially enabled preference cannot run page scripts in a Tor viewer
      before an informed choice; recommended off and cancel remain safe.
- [x] Explicit continuation preserves scripts and request-body inspection with
      a persistent reduced-protection notice.
- [x] Resume/recreation/repeated decisions do not duplicate prompts unnecessarily,
      stack inspector registration, replay navigation, or resend a POST.
- [x] New viewers prompt again; an observed preference-off revokes consent, while
      ordinary browsing keeps its preference and has no Tor-specific prompt.
- [x] All feedback is localized in en/cs/es/ru and distinguishes warnings from
      technical enforcement or an anonymity guarantee.

## Verification

Added `TorJavaScriptChoiceTest` using real Activity/WebView lifecycle with controlled
HTTP responses: initial off/on/cancel, Back dismissal, recreation while pending,
recreation after consent, new viewer, retained routing and preference changes,
readiness gating, ordinary-browsing POST support, and repeated decisions without
duplicate inspection. Existing Tor startup tests explicitly choose through the
production popup when their fixture needs scripts.

2026-10-03: debug assembly, 21 JVM tests and lint (zero errors) passed. The final
regular device suite passed 32/32, zero failures/errors/skips, including nine choice
and locale regressions and the existing privacy/body/lifecycle/cleaner tests.
Twelve screenshots of dialog/on/off states were inspected in en/cs/es/ru at
720x1600, 280 dpi: new controls/text are readable. This is not large-font,
landscape/tablet or general page-layout validation.

Environment: API 36 x86_64, WebView 133.0.6943.137, emulator 37.2.12, native
0.4.9.13, Gradle 9.8/AGP 9.4.1/JDK25. The bounded temporary runner differed only
by host GPU selection; process-local NVIDIA offload and
`ANDROID_EMULATOR_FEATURES=-Vulkan` selected NVIDIA GLES with Vulkan disabled.
Final scope peak 5,369,348,096 bytes, high101/max0/OOM0; minimum host available
7,282 MiB; owned emulator stopped. Launch floor and resource limits were retained.

Earlier host+Vulkan run crashed in emulator graphics code (cause unproven), with
the suite incomplete. A Vulkan-disabled run completed 30/32; repeated popup tests
failed. Dialog resolution now clears the old handle synchronously and delayed
dismissal only clears its own dialog. Tests explicitly target dialog roots;
behavior/no-replay assertions are preserved. Subsequent full32/32 passed.

Ignored evidence: `.scratch/p009-full-verified/`, `.scratch/p009-visual/`, and
`.scratch/worktrees/p009/.scratch/local-test-9eOWFwoz/`; earlier failure records
remain available. P-007 coverage fixture now explicitly chooses scripts through
the real popup. Its controlled transport rerun passed 1/1 with all positive
controls: selected-client document/resources/frame/XHR-body/redirect behavior and
unavailable/retry behavior matched P-007. Native WebSocket/worker direct TCP and
WebRTC STUN gaps also remained, as disclosed. This is compatibility evidence,
not successful privacy enforcement. Evidence `.scratch/p009-coverage-verified/`,
runner `local-test-YC3ytttD`: peak5,369,835,520bytes, high261/max0/OOM0,
minimum host available7,535MiB; owned emulator stopped.

## Review and completion

Independent fresh-context Astra/high review (`/root/p009_reviewer`) returned REWORK:
required device coverage for deferred archive import was missing. The original
32-case and coverage results above apply to the earlier reviewed source. Five
archive/callback regressions were added. Earlier full suite: 34/37 passed; pending
archive stop/resume and stale-dialog cancellation tests failed to load the selected
archive, and one Back-dismissal test could not select a focused Espresso root.
The positive import and allowed-choice controls passed. That failed run prompted
the diagnostic and validation rework recorded below. Browser-wide routing
limitations remain despite consent.

### Archive rework validation

Five added device methods now exercise a fixed synthetic MHT through the real
content import-result callback: ordinary-viewer positive control, both allowed
choices, pending/cancel/back discard, pause/resume/recreation, and cancellation
from a dismissed dialog. All choice callbacks must belong to the current dialog;
a queued callback from an old popup cannot change a newer decision.

A diagnostic trace of the pause/resume failure showed the selected archive still
pending and no consent callback after Espresso's click; InputDispatcher reported
no touched window during the transition. The two affected post-resume test taps
now use public synchronous UiAutomation input, which waits for window/surface
animations. Back checks select the dialog root. These remain real UI input tests,
with rendering, JavaScript and no-replay assertions intact. Temporary production
tracing was removed. The focused run executed only one requested method (passed),
so the following full result is the completion evidence.

Final regular suite: **37/37 passed**, zero failures/errors/skips; JVM **21/21**,
debug/application-test assembly and lint **zero errors**. Same API36/WebView133
environment and bounded NVIDIA-GLES/Vulkan-disabled runner. Scope peak
4,875,902,976bytes, high/max/OOM0; minimum host available5,493MiB during the run,
with10,733MiB before emulator launch. Resource limits/launch floor unchanged;
owned emulator stopped. Evidence: ignored `.scratch/p009-final-verified/` and
`local-test-Qt9MQAdD`. The earlier coverage1/1 checks the same network/body path;
rework changed stale consent callback ownership and test input/archive coverage.
Independent re-review by `/root/p009_reviewer`, `gpt-6-astra`, high effort
(fresh context for this ticket), returned **APPROVE**: no blocking findings or
missing required checks. Full18-file packet SHA256
`0e382a06912d54cc42e5e5e45e014aae554bb66b8c7de4c69e7ea89c7b6c7690`;
delta `230efaea6a60e126a8378b1528d5caac729fb169245fd1d3146c8be82f66790e`.
The reviewer verified hashes,37device/21JVM outcomes,lint/build evidence and
stopped emulator, and accepted prior coverage for the unchanged network/body
path. The nonblocking request to label the earlier failed result historical was
addressed. Integrated locally after this approval; no release or push.
