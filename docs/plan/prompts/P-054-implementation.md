# Full implementation prompt — P-054

```text
Finish P-054: B — Clear cards as pURL's default skin, and E — Zorro as its first
optional skin, with independently remembered fixed/system day/night per skin.

APPROVAL BOUNDARY
This prompt is prepared for approval. Do not start implementation until the human
user explicitly approves P-054 implementation. Do not run an emulator, operate
ADB/a phone, install an APK or change device settings until the user explicitly
authorizes the runtime phase. If implementation is approved while device checks
remain prohibited, complete the independent work and stop at that runtime gate.
Do not claim completion or request an APPROVE verdict with required checks missing.

Read AGENTS.md, docs/process/workflow.md, docs/ARCHITECTURE.md, P-054 and the
relevant current SPEC requirements. Follow the current accepted contract, including
the approved API30 minimum. Inspect current main; old design inventories and
historical API26 evidence do not establish current behavior/support.

GIT PREPARATION — AFTER APPROVAL
The canonical repository is /home/ubuntu5/Projects/open/android; pUrl is its
subdirectory. Never create a nested repository or parallel main.
Inspect branches, worktrees, staging and uncommitted changes. Preserve every
unfinished branch, edit, ignored recovery/design artifact and application datum.
Reuse a suitable P-054 worktree. Rebase its topic branch onto then-current local
main, or create codex/p054-selectable-skins from main in an isolated worktree if
none exists. Carry the approved ticket/prompt without losing untracked documents.
Preserve all P-048/P-051/P-053 integrations and other active worktrees. Resolve
shared-file conflicts by preserving both capabilities. Do not reset main or discard
unrelated work. Do not push or delete branches without authorization.

SCOPE AND DEFAULTS
Ship B as default for fresh installations and upgrades without a valid explicit
skin selection. Offer E as the first optional skin in Settings > Appearance.
Implement the selected designs' visual and layout identity in real app screens;
this is not just a palette replacement or a screenshot/demo activity.

Implement three appearance choices for EACH skin:
- Follow system: follows Android's effective day/night setting.
- Fixed light: stays light regardless of system day/night.
- Fixed dark: stays dark regardless of system day/night.
Remember each skin's choice separately. Switching skins restores its own mode.
Proposed first-use defaults are B Follow system and E Fixed dark (Midnight).
E light is Parchment. Persist through SharedPreferencesUtils and handle unknown
values and write failures deterministically without touching unrelated settings.

C — Route first and D — Comic Ninja belong to deferred P-055. Prepare a reusable
skin boundary, but do not implement or expose C/D in this topic. A, downloadable
skin packs, executable plugins and arbitrary user-supplied themes are out of scope.

PRODUCT CONTRACT AND DESIGN INPUTS
P-054 contains the proposed presentation contract for review. Present the concrete
SPEC amendment and navigation consequences for explicit approval before editing
SPEC. General implementation permission is not permission to rewrite the contract.
Do not adopt unrelated mockup proposals about route defaults, consent, clipboard
access, removed actions or security/storage behavior without explicit approval.

Read .scratch/design/README.md, BRIEF.md, FEATURES.md, both selected DESIGN.md files,
the B/E final-round renders, and both round6 reviewer reports. Use earlier rounds
to understand findings, not as a reason to discard later corrections blindly.
Preserve a portable tracked design/asset inventory and screen/action/state map;
production builds must not depend on ignored scratch paths or mock generators.
Design ratings are historical selection evidence, not runtime acceptance. Do not
run another score-chasing loop or substitute Opus/Sonnet for the required gate.

IMPLEMENTATION
Before substantive code, update P-054 with actual causal/domain analysis,
alternatives, risks, ordered changes and meaningful checks; summarize it to the user.

Use one shared implementation of cleaning, bookmarks, browsing, I2P/Tor, archives,
library and live transfer. Skins supply semantic colour/type/shape/icon/mascot
resources and explicit layout/navigation variants. Do not fork feature controllers
or duplicate network/storage authority. Keep existing Java/plain Activity/XML
conventions; a framework/language rewrite is not part of this task.

Map B's Clean/Saved/Visit/Library navigation and E's task home to the same current
operations. Preserve deep links, Share/text-selection routers, Back behavior,
editing and pending decisions. A new visual entry cannot start a router, access
the clipboard or send a request without the existing explicit action/consent.

Cover all app-owned screens, dynamic rows, menus, dialogs, sheets, window chrome
and system-bar icon contrast. Respect system-owned pickers/keyboards/external apps.
Do not force-dark or otherwise alter page-authored WebView content, offline archive
bytes or final native preview pixels to match app chrome.

Resolve relevant final-review findings, including missing Receive setup/live
confirmation/Response inspector, small-text or large-text truncated warnings,
buried editor controls, E state-versus-action icon ambiguity and brand/danger
distinction. Mockup omissions never justify removing current production features.
Use real loading/error/blocked/consent/paused/empty/completion states, not rendered
designer notes or static legends pretending to be working UI.

Preserve route/destination/capture labels and remembered opening setup, exact
readiness, scripts/forms consent, DNS limitations, screen protection, no-backup
storage, naming authority, bounded quotas and authentic retirement barriers.
Appearance preferences grant no privacy/network/content admission authority.

SAFE APPEARANCE APPLICATION
Trace both explicit skin/mode selection and automatic uiMode changes through
Activity/dialog contexts, adapters and existing retained owners before choosing
the application mechanism. Reconcile existing day/night action-bar differences.
No switch may erase a cleaning/bookmark draft, repeat import/scan/derivation,
lose a pending Keep/Delete decision, start/restart Tor/I2P, change an active route,
replay a page/form/transfer, bypass consent or simulate genuine app backgrounding.
Do not release/refund readers/workers merely because a themed View was replaced.
If immediate refresh cannot preserve those owners, visibly defer activation to a
safe boundary rather than forcing destructive recreation. Record/test that policy.

VALIDATION — RESPECT THE APPROVAL BOUNDARY
No benchmarks or performance campaign. Use focused functional regressions and
reuse valid evidence only when source and scope match.
Once implementation is authorized, perform appropriate JVM/source/resource checks,
host render inspection, debug/release assembly and lint. Record source/artifact
identity and actual results; do not manufacture or relabel old design evidence.

Do not start an emulator or touch a phone yet. Obtain explicit authorization for
the runtime phase first. Use the resource-aware local runner after that approval;
preserve other projects' build/emulator/ADB slots and do not bypass resource guards.
Phone data/settings stay intact; no SIM/cellular or other-app operation without
explicit authorization.

Required functional acceptance includes:
- Fresh/upgrade/invalid preference defaults and durable preference-write failures.
- Both skins in all three modes; independent remembered modes across restarts.
- Fixed modes during system toggles and Follow system during light/dark changes.
- Real navigation and every current screen/dialog/dynamic/error/consent state.
- Rotation, process restoration, keyboard/focus and safe switching/defer behavior.
- 200% text, compact and wide screens, light/dark and all en/cs/es/ru locales.
- Visible full privacy warnings, readable state/action distinctions, touch targets,
  contrast, accessibility names/states and meaningful focus/announcement behavior.
- Preservation of drafts, archive readers, library decisions, route generations,
  background rules, Stop/retirement and live-transfer cancellation/ownership.
- No network action or data replay caused by appearance changes.
- Actual API30/current Android checks for changed lifecycle/network flows, plus
  final production DEX/manifest/resource exclusion of diagnostics and mock fixtures.

Read each result. A successful build or Robolectric render is not device/runtime
verification. Keep failed, unavailable and unrun required checks explicit.

REVIEW AND INTEGRATION
After implementation and meaningful validation, perform a brief implementer
correction check, then go directly to the repository review gate. Spawn an
independent fresh-context Astra (gpt-6-astra), high reasoning effort, fork_turns=none,
following docs/process/reviewer-prompt.md. Include full diff/new files, acceptance,
approved SPEC and source-matched verification evidence. No separate pre-review
agent, no Luna rerun and no design-score loop.
Resolve findings and follow the three-substantive-round reassessment rule.
Required unrun checks prevent approval; do not mark done while waiting for device
permission or weaken acceptance to fit missing evidence.

After required checks pass and Astra APPROVE, integrate only the reviewed result
into local main as one focused P-054 squash commit, preserving unrelated changes.
Update architecture/agent documentation, ticket evidence and the generated status
board. Keep P-055 deferred. No push or branch cleanup without authorization.

Final report: delivered behavior/defaults, actual checks and limits, review verdict,
integration commit and any genuine remaining blocker. Do not claim this topic is
complete until its implementation, runtime acceptance, independent review and
reviewed integration are actually complete.
```
