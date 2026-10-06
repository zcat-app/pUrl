# P-029 resume note — current state and historical handoff

Current state (2026-10-06): **P-029 complete, Astra APPROVE, locally integrated; no push**.
The [ticket](../plan/tickets/P-029-request-debugger.md) records authoritative evidence and
review identity. JVM171/171, full debug171/171, focused debugger13/13, lint0errors/267warnings.
The bounded test helper and smaller user-authorized runner profile are included. Timing
limitations and unrun optional profiles remain documented in the ticket. SPEC unchanged.

Fresh Astra/high CLI review thread `01a10e81-a7a5-7f53-92a4-519227e27a2a` approved patch
`4741db97045b9515345725738d5a95dc037e4728885994d00967884bfd263ba4`, no blockers or missing
required checks. Working repository unchanged during review. No pre-review agent.

Next: topic06 archive safety/reliability. Start with domain/ownership analysis and a bounded
plan; script/network policy requires explicit approval of exact SPEC text. Preparatory
read-only notes are in ignored local evidence. No archive implementation is included here.

## Historical handoff at preparation

Prepared 2026-10-05 at the user's request. Topic 02 is complete (P-028 `023fc72`, integrated, not
pushed). Topic 10 was **P-029, uncommitted, after one Astra REWORK, mid-fix** at preparation. Read
`AGENTS.md`, check Git state and keep the existing edits. Then read the
[P-029 ticket](../plan/tickets/P-029-request-debugger.md) (authoritative state) and this note.

## Hard rules (learned the hard way; also in persistent memory)

- **Planning and reassessment (2026-10-06 user decision):** follow the updated workflow's
  implementation analysis/plan and three-review-failure reassessment. Before further
  P-029 implementation, consolidate the accumulated findings into an approach
  reassessment and show the revised plan. This reassessment and discussion have occurred.
- **Failure/resumption:** the user required stopping after the prior attempt failed; that
  full-suite timeout was recorded and work stopped. The user subsequently said to proceed,
  run and orchestrate, asking for input when needed. Follow the resumed plan; do not repeat
  unchanged failing runs without new evidence or bypass resource guards. Memory refusal
  requires waiting for availability, not a test or application correction.
- **Spec:** never edit `docs/SPEC.md` without the user's approval of the exact text, including
  your own "accuracy fixes". P-029 needs no spec change.
- **Pre-check before Astra (latest user clarification):** make a brief correction check of the
  finished diff against the plan and test results, not another full adversarial review.
  Domain/state/transition analysis belongs before implementation and informs the tests.
  This supersedes the earlier exhaustive self-review requirement. The user removed Claude pre-review on 2026-10-05
  and confirmed on 2026-10-06 that no separate pre-review agent, of any model, should run.
  Treat each finding as a class. Prior Astra findings were: controls not reachable in the real UI
  (tests bypassing with `callOnClick()`), and wording that is untrue in some state.
- **Independent review:** fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot copy:
  copy the repo (exclude `build/`, `.gradle/`, `app/release/`, `screens/`, `.scratch/`) plus the
  packet into the scratchpad, then
  `codex exec -m gpt-6-astra -c model_reasoning_effort='"high"' -s danger-full-access -C <copy> --json -o <verdict> - < <prompt>`.
  The prompt is the quoted block of `docs/process/reviewer-prompt.md` (diff it) plus the brief.
  Hash `app/src docs AGENTS.md` before and after to prove the real repo was untouched. If Codex
  answers "model is not supported when using Codex with a ChatGPT account", retry once (it was
  transient on 2026-10-05); if it persists, ask the user to re-login Codex. Integrate only an
  APPROVE: commit on the branch, fast-forward `main`, no push.
- **Device runs:** strictly **one Gradle/emulator job at a time**. Never run `./gradlew` (and never
  `./gradlew --stop`) while `scripts/test-local.sh` or `.scratch/test-native-forms.sh` is running:
  on 2026-10-05 a concurrent `--stop` killed a full run mid device phase. Do not edit `app/src`
  while a device run is in progress. Use the official runner with the GPU environment:
  ```
  env PATH="$PWD/.scratch/gpu-tools/bin:$PATH" __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia \
    __VK_LAYER_NV_optimus=NVIDIA_only ANDROID_EMULATOR_FEATURES=-Vulkan PURL_TEST_GPU=host \
    "$PWD/scripts/test-local.sh" --full
  ```
  One class: same env with `PURL_TEST_CLASS=<Class or Class#method> "$PWD/.scratch/test-native-forms.sh" --smoke`.
  Wait for memory instead of bypassing the runner's admission guard (6144 MiB with
  the user-authorized smaller profile; formerly 8192 MiB).
  Check XML timestamps/counts yourself. Host-GPU emulator crashes (`eglMakeCurrent failed`,
  segfault) and runner timeouts are not test results; rerun. When checking for a running emulator,
  `pgrep -f qemu-system` matches its own shell — use `pgrep -x qemu-system-x86` or `ps`.
- **Packets:** `python3 .scratch/make-review-packet.py NAME .scratch/local-test-RUN` copies the
  device XML currently in `app/build/outputs/...`; if a coverage or single-class run happened after
  the full suite, replace `NAME/device/` with the saved full-suite XML.

## Historical Git state at handoff

- `main` = `023fc72` (P-028). Branch `p029-request-debugger`, all changes uncommitted.
- New: `RequestDebugger.java`, `RequestDebuggerTest.java` (JVM), `RequestDebuggerDeviceTest.java`,
  the P-029 ticket, this note. Modified: `WebActivity.java`, `webview_activity.xml` (new
  `debug_paused` line), four `strings.xml`, `AGENTS.md`, `docs/ARCHITECTURE.md`, `docs/plan/README.md`.
- A full suite (`.scratch/p029-full-4.log`) was stopped and produced no result. Ignore it; it
  supplies no validation evidence.

## User decisions (binding; journal `.scratch/journal/10-request-debugger/decisions.md`)

- A paused request is never sent or dropped by elapsed time. After 60 s paused, a popup names the
  waiting request: Keep waiting (asks again after another 60 s), Drop (that request), Run (release
  all, pausing off). Leaving/reloading/closing cancels paused requests; debug off releases them.
- Oldest-first queue: STEP/DROP act on the oldest paused request; panel shows "N paused".

## Historical work at handoff

- `RequestDebugger`: queue ordered by each request's first pause, per-pause decision, `Pause.live()`
  (undecided and still current), `sent` flag, no timed wait. `WebActivity`: `runOrDebug(work,
  label, sent)` (sent=true at the two checkpoints after `call.execute()`), `putDebugControls`,
  `refreshDebugControls` (enables Reload while anything is paused), prompt scheduling bound to the
  oldest live pause with snooze, `runAllAndStopPausing` (also unchecks the debug switch),
  `dropStatus`, cancellation on pause/destroy. Plurals for "N paused" in en/cs/es/ru (es needs
  `one`, `many`, `other`; lint warns otherwise).
- Tests: `RequestDebuggerTest` 10/10; `RequestDebuggerDeviceTest` 9/9 (2026-10-05T20:06:39Z) with
  real clicks on enabled, clickable, shown controls.
- Astra review 1 (thread `01a10da1-6b79-7d92-9f6d-cccb431eb674`): REWORK — (1) Reload unreachable
  while paused, (2) "not sent" wording false after `call.execute()`. Both addressed in the tree.

## Historical next steps (superseded by the ticket)

1. **Apply the two pending fixes from the latest pre-review (not yet in the source):**
   - The debug Reload must cancel paused work itself when anything is paused, because
     `loadPageExplicitly()`/`restCalls` return early in archive viewers (and Tor viewers awaiting
     the script choice or route). In the `action_reload` listener in `WebActivity`, when
     `debugger.pendingCount() > 0`: `synchronized (navigationAdmission) { requestScope.replaceWork(); }`
     then `wakeRequestWaiters()`, and only then `loadPageExplicitly()`. Make the console message
     accurate (cancelled vs reloading).
   - `onPageStarted` sets `buttonMap.put(actionReload, false)` (around line 853): use
     `debugger.pendingCount() > 0` instead, so Reload stays enabled while something is paused.
   - Notes to address: the prompt's "Run all" does not say it turns debugging off (consider
     `debug_prompt_run` = "Run all, debug off" in all four locales); STEP console text says
     "continues to its next checkpoint" (say "continues"); add a JVM assertion that `sent=true` is
     kept on the pause; consider a check of `dropStatus` text.
2. **Add a device test** in `RequestDebuggerDeviceTest`: archive viewer (no URL extra), import
   `crypto.crab.app.purl.tor.ArchiveFixtureProvider.linkUri("https://127.0.0.1:1/page")` via
   reflection on `WebViewExportActivity.handleImportArchiveFileResult` (see `deliverImport` in
   `NativeFormForwardingTest`), wait for title "Archive link fixture", turn debug on, tap the
   full-page link (touch at the WebView centre, as `tapForm` does), wait until the link request
   pauses, click Reload with the strict `click()` helper, assert the pause ends and `/page` was
   never sent. Also assert Reload is enabled after a page start while a pause exists, if a
   deterministic setup is found.
3. Update the ticket's Results, `docs/ARCHITECTURE.md` debug paragraph, and `AGENTS.md` only where
   behavior changed.
4. Run, in sequence: JVM tests, the debugger device class, the full suite (`--full`), and confirm
   lint 0 errors / 267 warnings (the P-028 baseline). Record runs and any failures honestly.
5. Historical requirement was self-review plus a read-only subagent pre-review. The user has
   since removed the Claude step; current flow is self-review, meaningful tests, then Astra.
6. Freeze `.scratch/P-029-review-2/` (base `023fc72`), include the diff since review 1, write the
   brief (review-1 verdict and fixes, validation table, not-run list), run Astra, record the
   verdict in the ticket. On APPROVE: set status done, commit on the branch, fast-forward `main`,
   no push; update `docs/HANDOFF.md`, the plan table (`.scratch/implementation-plan.md`) and the
   topic 10 journal.
7. Then continue the plan in order: archive safety (06), device/ARM/16 KB compatibility (07),
   bookmark editing (09), layouts/accessibility (11), cleaning explanations/undo (12), offline
   bookmark transfer (13). Ask the user only for genuine product decisions, in plain English with a
   recommendation.

## Evidence locations

`.scratch/P-029-review/` (first packet, logs, XML), `.scratch/p029-*.log`, scratchpad snapshot and
verdict from the previous session are not persistent — rebuild them.
