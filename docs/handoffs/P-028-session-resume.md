# Fresh orchestrator handoff — finish P-028 (topic 02 Tor containment)

Prepared 2026-10-05 at the user's request. Topic 05 is complete and integrated. Topic 02 is in
progress as **P-028, uncommitted, mid-rework, not approved**. Read `AGENTS.md`, check the Git state
and keep the existing edits. Then read the [P-028 ticket](../plan/tickets/P-028-tor-containment.md)
(authoritative state), SPEC B-2/B-3, [P-007](../verification/P-007-tor-coverage.md) and this note.

## Hard rules learned this session

- **Spec edits:** never touch `docs/SPEC.md` without the user's approval of the exact text, and
  that includes your own "accuracy fixes". The user called a violation of this rule twice. A
  persistent memory rule exists.
- **Independent review:** a fresh-context `gpt-6-astra` reviewer at high effort, following
  `docs/process/reviewer-prompt.md`. Claude Code cannot spawn Astra, but the Codex CLI can. The
  host's Codex bubblewrap sandbox fails (AppArmor userns), so:
  - Copy the repo (excluding `build/`, `.gradle/`, `app/release/`, `screens/`, `.scratch/`) plus
    the cited `.scratch` evidence into the scratchpad.
  - Run there:
    `codex exec -m gpt-6-astra -c model_reasoning_effort='"high"' -s danger-full-access -C <copy> --json -o <verdict> - < <prompt>`.
  - Build the prompt from the quoted block in `reviewer-prompt.md` plus a brief, with the repo
    path replaced by "the current working directory (an exact snapshot copy …)".
  - Hash `app/src`, `docs` and `AGENTS.md` before and after to prove the real repository was
    untouched.

  Brief and prompt examples are in `.scratch/P-028-review-brief.md` and
  `.scratch/P-026-astra-review/prompt-p028.md`.
- **Device runs:** one emulator at a time, using the official runner (`scripts/test-local.sh
  --full|--tor-coverage`) with the GPU environment from the P-026 handoff. The copy at
  `.scratch/test-native-forms.sh` accepts `PURL_TEST_CLASS` (one class or `Class#method`;
  `FULL` = regular suite), `PURL_TEST_LISTENER` and `PURL_TEST_TIMEOUT`. A comma-separated list
  runs only the first class. Always check that the XML timestamp is fresh.
- **Host memory:** the runner refuses to start below 8 GiB available. The user's Brave/ChatGPT
  apps often consume it; wait with
  `until [ $(free -m | awk 'NR==2{print $7}') -ge 8800 ]; do sleep 15; done`.
- **Known test hazard:** WebView drops an `evaluateJavascript` reply across a navigation commit,
  so polling helpers retry. Treat a lost reply as "not yet", never as a failure.

## Git state

- `main` = `60a90c3` (P-027), which follows `baa28c0` (P-026). Nothing is pushed.
- Current branch: `p028-tor-containment`, all changes uncommitted.
- New files: `TorBrowserContainment.java`, `TorContainmentFallbackTest.java`, the P-028 ticket
  and this handoff.
- Modified: `WebActivity`, `NativeFormProxyCoordinator` (test seam), four `strings.xml` files,
  `TorCoverageTest` and its fixture, `NativeFormForwardingTest`, `TorStartupTest`,
  `TorJavaScriptChoiceTest`, `docs/HANDOFF.md` and `docs/plan/README.md`.

## What P-028 does (user decision 2026-10-05)

The user asked for maximum privacy with in-app containment, each control measured first, and a
VPN design only if measured leaks remain.

- Every Tor viewer (now including archive viewers) holds the `NativeFormProxyCoordinator` SOCKS
  lease before it navigates, so all native browser TCP goes via Tor.
- A failed, busy, unsupported or timed-out route shows a localized panel error with Retry. Nothing
  loads, there is no direct fallback, and recovery requires an explicit Load.
- `TorBrowserContainment` removes WebRTC with a document-start script that arms every
  same-origin frame. If a provider lacks document-start scripts, scripts stay off in Tor viewers
  with an explanation.
- Measured on WebView 153.0.8010.36:
  - Tor scripts-on viewers make no direct TCP; WebSocket and worker traffic goes via SOCKS.
  - 0 UDP across all 11 WebRTC escape probes, which all leak in the direct baseline.
  - CSP `webrtc 'block'` is not enforced.
- Boundary: WebRTC removal is page-level. Only a VPN could guarantee no UDP. DNS and Safe
  Browsing remain unverified.

## Next steps, in order

1. Add a device regression for review finding 1: a Tor archive viewer with an imported synthetic
   MHT containing an HTTPS link.
   - The link must be refused until the route is ready, then load only via SOCKS.
   - Ordinary archive rendering must be preserved.
2. Run `NativeFormForwardingTest` and the full suite (`scripts/test-local.sh --full`) on the
   current source. The last full pass (139/139) predates the review fixes.
3. Update `docs/ARCHITECTURE.md`, whose Tor/native containment statements are stale; follow the
   P-026 wording style.
4. Get the user's approval of the SPEC wording. The verbatim B-2/B-3 proposal is in the ticket
   review brief (`.scratch/P-028-review-brief.md`). The reviewer noted that accepted B-3 says
   JavaScript stays enableable, while the no-document-start fallback keeps it off, and the
   proposal covers this. Apply only the exact approved text.
5. Freeze a packet (`python3 .scratch/make-review-packet.py NAME .scratch/local-test-RUN`). Then
   run a fresh Astra re-review with the diff since review 1 (snapshot:
   `<scratchpad>/review-copy-p028`) and integrate only an approved result: a commit on the branch,
   then fast-forward `main`, with no push.
6. Then continue the plan: debugger coordination (topic 10), archive safety, device/ARM/16 KB
   compatibility, bookmark editing, layouts/accessibility, cleaning explanations/undo, and
   offline bookmark transfer.

Evidence lives under `.scratch/P-028-measure/`, `.scratch/P-028-review/` and the
`.scratch/p028-*.log` runner logs. The decision journal is
`.scratch/journal/02-tor-traffic-coverage/decisions.md`.
