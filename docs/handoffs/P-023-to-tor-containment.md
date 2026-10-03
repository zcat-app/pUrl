# Fresh-session handoff: orchestrate topic 02 Tor traffic containment

Prepared 2026-10-03, updated 2026-10-04 at the user's request. P-023 passed 100 JVM/79 device tests and independent Astra/high review, and was
integrated locally. Topic 05 completion must be checked separately from that ticket.

## Your role and authorization

Act as the orchestrator for the existing implementation plan. The user explicitly
selected: finish production adoption of the P-021 form repair, then start topic 02
Tor traffic containment in a fresh session. Do not restart the viewer-engine contest.
Continue authorized local implementation/testing/review/integration without asking
again for routine steps. No push, publication, distribution signing or release is
authorized. Product/capability tradeoffs still need a plain-English recommendation
and the user's decision; silence does not approve one.

Read AGENTS.md first, inspect Git state, then read relevant SPEC/ARCHITECTURE sections
and this handoff. Preserve unrelated edits/staging. Use the lightweight workflow and
numbered tickets. P-023 is the form follow-up; next unused ticket is expected to be
P-024 before further topic 05 work; check the directory before allocating it. Do not reopen completed
investigation tickets to imply their measured defects were fixed.

## Current direction and product constraints

pURL is a small privacy-focused link viewer, not a full browser. Preserve displaying
websites, request counts/metadata, step-by-step inspection and STEP/DROP/RUN, direct
and Tor choices, JavaScript choice and MHT import/export. Maintainability and actual
user experience matter; browser history/features not requested by the user do not
justify migration. The user excludes external-browser delegation as the solution
for controlled private viewing. The existing ordinary open-link path is unchanged.

Retain the original WebView/OkHttp integration and apply focused fixes. P-018–P-021
already compared CDP/Gecko with bounded experiments. Neither contender established
complete traffic control; Gecko additionally lacked a supported direct MHT path in
the inspected pinned artifact. Do not repeat generic benchmarks, chase optional
engine capabilities or invent numeric maintenance-cost multipliers.

JavaScript must remain enableable. In Tor mode the user accepted an informed warning,
recommended scripts-off choice and persistent reduced-protection notice; ordinary
browsing keeps its normal preference. Consent is not containment, and scripts-off
is not proof of anonymity. If containment needs feature restrictions or an Android
VPN permission/architecture change, explain the concrete consequence and recommended
choice before implementing that product change.

P-022 honors explicit redirect Referrer-Policy instructions and preserves exact
headers until one is known. This scope was narrowed after the user's authentication
concern. Do not reintroduce a blanket inferred referrer restriction. Destination
tokens and existing cookie policy are separate. P-023's repair is only unnamed-form
serialization; full HTTP adapter completion is not claimed.

## Read these concrete records

- [SPEC](../SPEC.md), especially B-2, B-3, B-4, B-6 and B-7.
- [Architecture](../ARCHITECTURE.md), browsing/networking and ownership sections.
- [P-007 coverage](../verification/P-007-tor-coverage.md): actual native readiness
  versus controlled browser traffic observations and test-only controls.
- [P-009 choice](../plan/tickets/P-009-tor-javascript-choice.md): accepted script UX.
- [P-016 ownership](../plan/tickets/P-016-request-ownership.md): cancellation already
  implemented; workload identity is not browser document authentication.
- [P-021 comparison](../verification/P-021-purl-fit.md),
  [P-022 referrer fix](../verification/P-022-redirect-referrer.md), and
  [P-023 form adoption](../plan/tickets/P-023-production-form-repair.md).
- [Browsing design](../design/browsing.md) and
  [local test runner](../process/local-testing.md).

Local orchestration state: `.scratch/implementation-plan.md`; append decisions to
`.scratch/journal/02-tor-traffic-coverage/decisions.md`, cross-linking topic 05 when
shared viewer behavior changes. Journal user decisions, agent ownership, evidence,
rejected approaches and actual review results. These files are ignored local state;
portable accepted behavior/design/evidence stays under docs.

## Known containment evidence — reuse, do not overclaim

P-007/P-009 on API36/WebView133 observed intercepted document/resource/frame/XHR/
redirect traffic using the selected client. Native WebSocket and worker-registration
TCP attempts, plus WebRTC STUN UDP, bypassed it with Tor selected, including controlled
unavailable-Tor state. Native TLS failed against the synthetic fixture: TCP attempts
are evidence, not completed WSS/worker functionality.

Test-only WebView SOCKS override routed the measured native TCP attempts, but STUN
remained direct. Blocking WebView/worker network loads did not contain all paths.
No production browser-wide proxy/UDP containment was installed. WebRTC containment
is unresolved, not proved impossible: a failed proxy experiment establishes only
that tested control's limitation. WebRTC belongs to topic 02, not HTTP adapter topic 05. Proxy installation
and cleanup races, unsupported providers, existing sockets, worker persistence,
DNS/speculative traffic and Safe Browsing remain important unverified boundaries.
A ready Tor controller proves neither WebView-wide routing nor anonymity.

## First bounded task for the fresh session

1. Verify P-023 is approved/integrated and inspect current production hooks plus
   `TorCoverageTest` and its `LoopbackCoverageFixture`. Reuse their positive controls
   and observation distinctions; do not start with a new broad lab.
2. Create one bounded containment ticket. First map where enforcement can actually
   apply before page execution and through startup, outage, recovery and close.
   Compare the smallest credible original-viewer enforcement options against the
   already measured TCP/UDP gap. A proxy-only change cannot be called complete.
3. Define a decisive acceptance matrix: permitted traffic takes the selected path;
   rejected traffic produces zero direct TCP/UDP/DNS observations within the tested
   boundary; include positive controls, Tor-unavailable state and lifecycle changes.
   Retain inspection, POST contents, JS choice and no automatic page/form replay.
4. If a safe fix fits accepted behavior, implement and verify it. If the only credible
   route requires a product tradeoff, prepare a concrete decision in plain English
   and recommend one option. Do not silently disable user-selected features or claim
   a post-notification stop prevents bytes already sent.

Do not silently make app-wide proxy settings per-Activity, shut down the process-
lifetime Tor service per viewer, or introduce routing loops between a containment
layer and Tor itself. Do not claim a complete browser network sandbox from a bounded
fixture pass. Fingerprint resistance remains a separate unselected research feature.

## Scheduling, testing and review

Only one heavy build/emulator session across agents. Delegate only bounded work with
exclusive file ownership or isolated worktrees; root owns shared edits, scheduling,
evidence and integration. Preserve the 8 GiB launch guard, 6 GiB cgroup cap, 5 GiB
high watermark, 512 MiB swap and CPU limits. Stop the owned emulator before review.
Do not weaken guards or silently return to forced software rendering.

Use JDK25 and the checked-in wrapper/runner. On this workstation the previously
verified GPU recipe is (recheck glxinfo per local-testing.md if environment changed):

```bash
scripts/test-local.sh --check
env PATH="$PWD/.scratch/gpu-tools/bin:$PATH" \
  __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia \
  __VK_LAYER_NV_optimus=NVIDIA_only ANDROID_EMULATOR_FEATURES=-Vulkan \
  PURL_TEST_GPU=host "$PWD/scripts/test-local.sh" --tor-coverage
```

Choose `--full` for affected production regressions; `--tor-readiness` performs real
native/public-network readiness checks when needed. Coverage is isolated from the
ordinary suite. Inspect actual XML names/counts: a successful command or expected
negative investigation is not evidence every path is safe. No concurrent emulator.

Every substantive change requires a new independent fresh-context reviewer:
`fork_turns: "none"`, `model: "gpt-6-astra"`, `reasoning_effort: "high"`.
Follow [reviewer procedure](../process/reviewer-prompt.md): concrete ticket/spec/base/
full patch/new files/evidence only, no implementation conversation or scratch analysis.
Record actual verdict and resolve blockers; integrate only tested/reviewed source.

## Remaining plan after this handoff

Priority now: topic 02 containment. Topic 05 still has renderer-origin/redirect,
broader body/method/header fidelity issues; topic 10 debugger coordination is queued.
Topics 06 archive safety, 07 device/ARM/16KB compatibility, 09 bookmark editing,
11 layouts/accessibility, 12 cleaning explanations/undo and 13 offline bookmark
transfer remain queued. Native startup/recovery, saved-data preservation, known-site
matching and bounded emulator acceleration completed their selected slices.
