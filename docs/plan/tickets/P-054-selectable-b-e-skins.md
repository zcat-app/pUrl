---
id: P-054
title: Ship Clear cards by default and a selectable Zorro skin with per-skin appearance
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#c-4-cleaning-explanations-and-undo
  - ../../SPEC.md#b-3-viewer-controls
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#b-11-explicit-short-live-delivery
  - ../../SPEC.md#b-12-embedded-i2p-lifetime-resource-and-naming
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
  - ../../SPEC.md#d-1-data-preservation
  - ../../SPEC.md#u-1-language-choice
  - ../../SPEC.md#u-2-screen-capture-protection
  - ../../SPEC.md#u-3-skins-and-appearance
design_refs:
  - ../../design/P-054/README.md
  - ../../design/P-054/layout-rounds/opus-round3.md
  - ../../design/P-054/layout-rounds/round3-reassessment.md
---

# P-054: Clear cards default and optional Zorro skin

## Current P-054 disposition — 2026-11-01

All20 Activity scopes have offline readiness records, including the final three
user-reported follow-ups. About's fixed Close passed the representative human
checks in both designs. Why now draws at24dp within its48dp target. The Guide
is current in all four languages with themed examples; its compact speech-panel
clipping was reproduced and corrected without shrinking type. Final independent
Astra/high verdicts for all three follow-ups are **APPROVE**.

Actual current-source API30 app checks passed all16 locale/design/mode cases
at200% text, including56 Guide page visits. Runner exit1 remains qualified for
post-uninstall image retrieval and raw guest-font null→1.0 cleanup; it is not
relabeled as a clean runner pass. Clean ordinary debug/unsigned-release/lint and
438-descriptor/manifest exclusion checks passed afterwards, with979 production
hashes unchanged. Earlier failed results and review history remain preserved.

C01 remains explicitly deferred. No network testing ran, and offline observations
do not establish online route/live-transfer behavior or universal AAA coverage.
This commit integrates the reviewed P-054 result into local main. Unfinished P-056
work is preserved byte-for-byte in its own branch/worktree rather than included
in the P-054 commit. See the [local integration record](../../verification/P-054-local-integration.md)
for source identity, verification and preservation details.

Evidence: [final UI follow-ups](../../verification/P-054-final-ui-followups.md); machine-local final reviews and qualified runtime evidence are in
`.scratch/p054-final-polish-20261101/`.

## Manual Trusted names correction — 2026-11-01

The human check exposed confusing duplicate Clear Replace controls and literal
ellipsis labels. The bounded correction preserves Edit details, Add/Replace/Delete
review and exact acceptance, and distinguishes unchanged-mapping refusal from
invalid input. Source, actual Nokia reproductions, focused host/device evidence
and remaining manual/review gates are recorded in
[Trusted names correction](../../verification/P-054-trusted-names-controls.md).
The bounded final Astra/high review is **APPROVE**, with Clear’s longer-label
human check paired with automated final short-label coverage; Zorro’s final-label
human check passed. Normal artifacts are restored and verified. This supersedes
the older automated-only “no unresolved app failure” completion
wording for this newly surfaced scope; it does not invalidate unrelated evidence
or claim full P-054 completion. C01 remains deferred; no network testing.

## Current verification boundary — 2026-10-31

The user has authorized offline device/emulator verification and the subsequent
bounded fixes recorded below. Earlier host-only prohibitions and exhausted
design-round caps in this dated history are superseded by the later explicit
approvals. C01 is deferred. Network testing remains prohibited.

The Saved menu, Library responsive layouts, appearance handling, Viewer local
pause/recovery, loaded-snapshot presentation and responsive Viewer follow-up
have separate bounded independent approvals. These are not full P-054 acceptance.
The remaining work is to reconcile current source/evidence against the acceptance
items, close outstanding offline dialog/interaction checks, record any genuinely
missing runtime/manual coverage, and complete final independent review and local
integration. Unknown or untested cells are not failures by themselves, and the
smallest 320x480/200% profile may use readable, reachable scrolling.

The current machine-local coverage map is
`.scratch/p054-device-verification/OFFLINE-COVERAGE-MAP.md`; the current offline
completion run is `.scratch/p054-offline-completion-20261031/`.

## Selection and approval boundary — 2026-10-22

The user selected **B — Clear cards as the default** and **E — Zorro as the first
optional skin**, with fixed or system-controlled day/night appearance per skin.
C — Route first and D — Comic Ninja are reserved for [P-055](P-055-additional-c-d-skins.md).

The user subsequently approved implementation and the concrete U-3/B-1/B-4
amendments, as recorded below. Host implementation/checks ran in the isolated
topic worktree. **Runtime remains explicitly prohibited: no emulator, phone or ADB
until separate authorization.** The user-requested three-round layout loop ended
with REWORK (B7.7/E7.4), so implementation is incomplete and further layout
iteration is stopped at that explicit limit. No final Astra approval or integration
has occurred. See the final reassessment and source-matched host evidence.

The complete execution prompt is [P-054 implementation prompt](../prompts/P-054-implementation.md).

## Problem and evidence

The app currently has a MaterialComponents DayNight theme with direct colour/layout
references and no selectable skin contract. The day theme uses NoActionBar while
the night theme uses DarkActionBar; integration must inspect and reconcile window
chrome rather than inheriting a different action bar by accident. Settings uses
the existing plain Activity/XML approach and SharedPreferencesUtils.

The local design exploration supplies Android XML mockups, not working app skins:

- [Design index](../../design/P-054/README.md), final round6 renders and reviews.
- [B design](../../design/P-054/option-b-clear-cards/DESIGN.md): cobalt,
  calm cards, Clean/Saved/Visit/Library navigation, light and dark palettes.
- [E design](../../design/P-054/option-e-zorro/DESIGN.md): masked-hero
  visual identity, task home, independent layouts, Midnight/Parchment palettes.
- [Opus final findings](../../design/P-054/reviews/round-6/opus-5.5-high.md)
  and [Sonnet final findings](../../design/P-054/reviews/round-6/sonnet-5.5-high.md).

B scored8.4 from both final reviewers; E scored8.1/8.3. Neither reached9 from
both. Those scores select design starting points; they are not runtime acceptance.
Known omissions include B's Receive setup/confirmation and response inspector,
large-text truncation/missing controls, E's state/action glyph ambiguity, warning
visibility and incomplete state renders. The current app/SPEC remains the feature
inventory authority; mocks cannot remove implemented controls or invent behavior.

Local .scratch references may be unavailable in another checkout. Before coding,
retain a portable tracked design/asset inventory and capability map sufficient to
implement/review the selected designs without a production dependency on scratch.

## Proposed presentation contract for approval (not adopted into SPEC)

1. New installations and upgrades without a valid skin choice use B. E is the
   first optional skin in Settings > Appearance; no A/C/D choice is shipped here.
2. Each skin remembers its own appearance: **Follow system**, **Fixed light** or
   **Fixed dark**. Fixed modes stay unchanged when Android switches day/night.
3. Proposed initial defaults: B follows the system; E uses fixed dark Midnight
   on first selection. E fixed light is Parchment. Switching back restores that
   skin's last mode. Unknown persisted choices fall back deterministically to B
   with system appearance, without affecting unrelated preferences/data.
4. B's four destinations and E's task home are presentations of shared commands
   and state. Map them explicitly to existing capabilities and entry points;
   preserve Back, external intents and the current selected work/draft. A Visit
   entry reuses the existing explicit routing flow and grants no new authority.
5. All app-owned screens, dialogs, rows, menus and relevant system-bar/icon
   appearance follow the chosen skin/mode. System pickers, keyboards, external
   apps and page-authored WebView content remain under their own owners.
6. Applying appearance cannot send/replay a URL/form/transfer, restart a router,
   change route or consent, discard a draft/pending decision, or fake background
   loss. If immediate refresh cannot preserve active ownership, visibly defer it
   to a safe boundary instead of forcing destructive recreation.
7. Required privacy notices, destination/capture labels, remembered opening setup,
   screen protection, localized text and accessible control/state semantics remain
   equivalent across skins. Theme preferences grant no network/scan/route authority.

Present the concrete U-section amendment and any navigation consequences for
explicit user approval before editing SPEC. Approval of this plan must not be
expanded to unrelated mockup proposals such as changing route policy, removing
actions, altering clipboard behavior or changing security/transfer contracts.

## Approach and implementation analysis

**Domain and causal flow.** Trace skin selection through durable preferences,
effective light/dark resolution, Activity/dialog themed contexts, layout inflation,
adapters and window chrome. Trace system uiMode changes and recreation through
cleaning drafts, bookmark edits, imported snapshot readers, live delivery owners
and I2P foreground/configuration ownership. Theme application can recreate windows;
the same callbacks currently own privacy-critical cleanup and must not be replayed
or mistaken for genuine background/exit.

**Options.** Independent application/feature copies would duplicate network and
storage decisions. Colour-only overlays would fail to implement the selected
layouts and navigation. Use shared action/state owners with explicit skin tokens,
styles/drawables and bounded layout variants where required. Keep Java/plain
Activity/XML conventions; do not introduce a framework rewrite incidentally.

**Uncertainty and risks.** Verify the actual resource/binding surface and safe
application policy before selecting implementation details. Risks include missing
IDs/actions, stale adapter callbacks, theme context leaks, double initialization,
forced dark altering offline pixels, route-generation loss on recreation, hidden
large-text warnings, accessibility contrast/state regressions and preference
writes reporting a choice that was not durably saved. Record the actual diagnosis,
alternatives and refined owner/state plan here before coding.

**Scope.** Ship built-in B and E only, with a reusable skin boundary for P-055.
Downloaded skin packs, executable plugins, arbitrary skins, benchmark campaigns,
changing browser engines or business/network/storage policy are out of scope.

## Ordered implementation and validation plan (not executed)

1. After approval, reuse/create a canonical P-054 worktree and rebase its topic
   branch onto then-current local main; preserve all other branches/edits.
2. Approve and adopt the exact presentation SPEC amendment; snapshot selected
   B/E design inputs and map every current screen/action/state to both skins.
3. Implement centralized preferences/effective mode and shared presentation tokens,
   with source-level/JVM checks for defaults, invalid values, independent modes,
   persistence failures and uiMode changes. Do not fork feature controllers.
4. Integrate B and E across real screens, navigation, dialogs and dynamic rows.
   Correct relevant final-review findings and preserve all current capabilities.
5. Implement safe application/recreation/defer behavior tied to original owners.
   Map each lifecycle risk above to meaningful focused regressions.
6. Once implementation is authorized, run focused host/JVM checks, assembly/lint
   and source/resource/render inspection as appropriate. No benchmarks. Required
   emulator/phone checks remain pending until explicit runtime approval.
7. After that approval, use the resource-aware runner for the accepted API30/current
   cells and focused real workflows: both skins in all three modes, system toggles,
   rotation/process restoration, 200% text, compact/wide screens and en/cs/es/ru.
   Include keyboard/focus/accessibility checks and real route/archive/transfer
   ownership checks where the presentation/lifecycle changed. Preserve actual
   phone data/settings; no SIM/cellular or other-app interaction without approval.
8. Correct the implementation, then run the fresh-context Astra/high review gate
   with complete diff/new files, source-matched evidence and missing checks stated.
   No pre-review agent; no repeated design-score loop. Reassess after three
   substantive rework rounds under the repository workflow.
9. Only after required checks and APPROVE, integrate the reviewed result as one
   focused P-054 squash commit on local main, update architecture/agent docs and
   regenerate the board. No push or branch deletion without authorization.

## Acceptance

- [ ] Approved presentation contract is adopted in SPEC without unrelated changes.
- [ ] B is the default on fresh/upgrade/invalid-choice paths; E is selectable as the
  first optional skin, with both real layouts and complete feature coverage.
- [ ] Follow system/Fixed light/Fixed dark work and persist independently per skin;
  fixed modes ignore system day/night changes, and switching back restores mode.
- [ ] All app-owned screens/dialogs/dynamic rows are coherent, including actual
  loading, empty, error, blocked, consent, debugger and transfer states.
- [ ] Switching/system changes preserve drafts, decisions, route/renderer/reader
  ownership and screen protection with no network or action replay.
- [ ] Web content and immutable archive/preview pixels retain their existing
  presentation contract; skin selection does not enable scripts or force-dark them.
- [ ] Large text, compact/wide layouts, all shipped locales, navigation/focus,
  contrast, visible warnings and semantic states are functionally checked.
- [ ] Relevant actual API30/current runtime checks pass after explicit approval;
  unavailable required checks prevent completion/reviewer approval.
- [ ] Fresh independent Astra/high APPROVE and reviewed local-main integration
  are recorded; C/D remain separate in P-055.

## Verification and review

Planning only. This session performs documentation/path/diff/board consistency
checks. No app code, SPEC, preferences, build, test, emulator or phone change is
authorized or claimed. Implementation and runtime phases await user approval.

## Implementation authorization and source inspection — 2026-10-22

The user explicitly approved implementation and the concrete seven-clause U-3
amendment in this chat. Host checks are authorized. Emulator, phone, ADB and device
settings remain prohibited until separate runtime approval. No runtime or final
Astra approval may be claimed while those checks are unrun.

Canonical main inspected at `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`, which already
integrates P-048, P-051 and P-053. The new `codex/p054-selectable-skins` branch starts
there. Original main edits/untracked documents and all other worktrees are preserved.
The selected inputs, final reviews and representative final renders are now copied
into `docs/design/P-054/`; these are historical design evidence only.

### Actual domain trace and application policy

`App` distinguishes private processes before installing main-process owners.
Ordinary screens derive directly from AppCompatActivity or TorActivity, apply
locale contexts in attachBaseContext, inflate XML, and create dialogs/adapters with
the Activity context. Older resources hard-code violet/white/gradients; newer Library
rows use programmatic views. Day/night currently disagrees on ActionBar presence.
`PurlActivity` retains CleaningSession through configuration changes. Bookmark drafts
save instance fields. PrivateLibraryActivity retains its original session but
onStop dismisses confirmations/cancels pending archive children. WebActivity.onPause
retires captures, waits and scripts; onDestroy retires the actual renderer.
I2pVisitActivity.onStop handles real foreground loss. Therefore a theme-driven
recreate/pause is observably destructive even where some draft data survives.

Chosen policy: a shared presentation-only base pins skin and effective light/dark
for the whole existing Activity stack. It handles uiMode without recreation; no
AppCompat global night-mode mutation is used. Explicit selections save immediately,
but changes to skin/mode or effective system night visibly defer while existing
screens are open. Close those screens normally; the next UI session uses the saved
choice and current system appearance. Configuration handoff must not create a false
empty-stack boundary. Fixed modes ignore system changes. Genuine Back/background,
route, reader, transfer and process-restoration rules retain their original owners.
This conservative boundary costs immediate refresh but avoids replay and ownership
changes. A visible notice and explicit return/close instructions are mandatory.

Alternatives rejected: global setDefaultNightMode/recreate triggers the lifecycle
above; retinting arbitrary old Views cannot reliably update all nested dialogs,
adapters, typography and layouts; duplicating feature Activities forks authority.
Use semantic theme attributes and shared layouts with bounded skin-specific headers,
shapes/type and navigation. B launcher dispatch is local editor entry; E retains a
task home. Visit is an inert URL draft until explicit opening via RequestUtils.

Preference writes go through SharedPreferencesUtils. Follow the existing durable
single-record store pattern used by screen protection/sharing servers: atomic
installation before publishing cached state, bounded/versioned input, missing/invalid
defaults and injected leaf write failures. A rejected SharedPreferences commit can
already mutate process memory, so it cannot be the acceptance authority.

### Ordered changes and meaningful checks

1. Adopt approved U-3; preserve portable inputs and map production screen/action/state
   coverage against current XML/Activity/menus, including Receive and Response.
2. Add pure skin/mode resolution, bounded durable record and independent mode tests:
   defaults/upgrade/invalid/truncated/type values, roundtrip/restart, failed writes
   before install and unrelated file preservation.
3. Add presentation session and themed context/window boundary; test effective
   system/fixed modes, pending switch, retained stack/configuration handoff and
   process restoration. Never call recreation, router or storage/network actions
   from appearance code.
4. Integrate semantic resources, B navigation/editor cards, E task home/mascot/type,
   shared dialogs/dynamic rows. Preserve IDs/action callbacks and every warning.
   Theme only app chrome; no WebSettings or image/archive byte transformation.
5. Add localized appearance Settings, honest pending/error state and host render
   checks using actual production layouts in all four locales/large text/widths.
6. Run focused/full JVM, debug/release assembly and lint; inspect final APK resources,
   DEX/manifest diagnostic exclusion and record identities. Fix host findings.
7. Stop at runtime gate with required device matrix unrun; no final approval review
   or integration until runtime evidence and independent Astra/high APPROVE exist.

Risks to check: theme context leaks; stale dynamic row colours; hidden/tiny action
labels; system-bar contrast; large-text warnings/dialog clipping; false empty-stack
activation on configuration changes; dirty-memory write acceptance; unintended
clipboard/network activation from new entries; locale and accessibility semantics.

## User correction and required reassessment — 2026-10-22

The user rejected the first screen renders as an unfaithful adaptation of the old
UI and clarified that all app features and all B/E design features must remain.
The first palette/legacy-layout approach is rejected, not a completed skin.
The preference/session work and tests remain provisional components; passing host
checks do not admit the presentation. Preserve the attempt for comparison.

Follow [the explicit compatibility map](../../design/P-054/compatibility.md).
Start from the selected design compositions and bind shared feature owners. Report
real incompatibilities and resolve them with the user before choosing/removing
behavior. Route scope and archive route choice need explicit contract decisions;
keep old Exit/other-app capabilities reachable in the new design, not the old stack.
No further app-code changes were made during this compatibility reassessment.
Runtime testing remains prohibited until separate approval.

## Approved compatibility expansion and layout delegation — 2026-10-22

The user explicitly approved the proposed B-1/B-4 routing amendments in this chat.
They are now adopted into SPEC: global versus next-visit scope is labelled, a new
ordinary HTTP(S) visit can have a selected fixed Direct/Tor route without changing
the global default, and ordinary archive online confirmation can select its fresh
child route. Mandatory onion/I2P route, consent, finite grants and original retirement
barriers remain unchanged. No current viewer is rerouted. ExplicitVisitActivity is
non-exported and refuses missing-route or nonordinary entries; RequestUtils leaves
special destinations on their existing required-route/consent path. Archive selection
freezes a policy into the existing foreground confirmation callback and checks it
again before the original child-owner flow. Required actual runtime checks remain
unrun, not waived.

The user additionally directed Claude Code Sonnet5.5/medium for layout adjustments
and independent Opus5.5/medium design scoring, with at most3 adaptation/review rounds
and no regression below original scores. This later user instruction authorizes
that bounded design loop and supersedes the initial prompt's no-design-loop clause.
It does not replace final Astra/high implementation acceptance. The layout procedure,
original baselines and actual reports are recorded under
`docs/design/P-054/layout-rounds/`. Sonnet owns layouts/presentation binding and root
owns route/controller work; no concurrent edits to the same owned files are intended.
The actual CLI init event confirms `claude-sonnet-5-5`; medium effort was explicitly
selected. No other model is silently substituted.

## Round2 findings and final layout plan — 2026-10-22

Actual fresh Opus5.5/medium review2 returned REWORK: B7.3/E7.0, while the
Home/Clean/Settings subset reached roughly8.5/8.3. This disproves the assumption
that reskinning the remaining legacy panel stacks and row factories would retain
the templates' compositions. The viewer still buries its page beneath panels;
Library/live lacks decision composition/pinned actions; I2P runtime recolouring
flattens semantic states; horizontally scrolling compact bars hide actions.
These are implementation defects, not approved feature omissions or new spec
conflicts. The exact review and source-matched host results remain preserved.

The final authorized round3 therefore changes structure: make the WebView the
primary weighted pane, use actual skin consent/inspection surfaces, compose
Library/live decision/list/action surfaces with pinned decisions, restore I2P
state/action/limit grammar, and wrap compact navigation so all actions remain
visible at full text scale. Bind/render the previously missing real presentation
states without bypassing native admission or changing original feature owners.
Preserve the passing core composition. Fix all169 lint errors and the newly
confirmed Zorro Light status-inset contrast failure; suppressing checks or
shrinking labels cannot establish acceptance. Keep all original app/design
features and report genuine new incompatibilities before deciding.

Current checks:35 focused host cases and1255 ordinary JVM cases passed; debug and
unsigned release assembly passed; actual artifact exclusion checks passed in their
recorded scope. Lint and the separate status-inset regression failed. Their source,
artifact identities and unrun gates are in `docs/verification/P-054/host-progress.md`.
Use fresh Sonnet5.5/medium for final adjustment, then fresh Opus5.5/medium review3.
If that third substantive verdict still requires rework, stop this bounded design
loop and reassess with the exact remaining evidence; no fourth scored submission
or quiet feature removal. Runtime, final Astra/high and integration remain later
gates requiring the separately withheld runtime authorization and actual evidence.

## Third REWORK and mandatory reassessment — 2026-10-23

Final actual fresh Opus5.5/medium returned **B7.7/E7.4, REWORK**, below the required
B8.4/E8.3. The three consecutive outcomes were B7.0/E6.5, B7.3/E7.0 and B7.7/E7.4.
The user's three-round cap is reached; no fourth correction/submission ran.

The original whole-app fidelity requirement still applies. The accumulated
evidence disproves the assumption that wrapped controls and a percentage-capped
viewer notices scroller preserve usable space for all states. Unbounded chrome,
full I2P controls inside the cap and blocked states retaining page space hide
privacy/recovery content at compact/large text sizes. Missing design navigation
is not established as a backend conflict. Component-only fixtures also fail to
prove real presenter-driven compositions.

Retain the justified appearance/session/core work and shared owners. Replace the
faulty space allocation with explicit ready/blocked/I2P scenes, simplify duplicate
chrome, and complete missing entries through existing review/consent paths.
The discriminating next check is full-scene bound rendering with explicit
destination/warning/action/body visibility at320x480/200%, phone and wide profiles
in all locales. This is a recommended plan, not authorization for a fourth round.
See the [full reassessment](../../design/P-054/layout-rounds/round3-reassessment.md)
for alternatives, causal trace, retained changes and evidence.

The final frozen source passes37 focused host tests,1255 ordinary JVM cases,
debug/unsigned-release assembly, lint (0 errors/929 warnings) and instrumentation
packaging. Five trailing-whitespace findings remain. Host success does not
supersede design REWORK. Status remains in-progress; work/evidence are preserved.
Runtime is prohibited pending separate approval. Final Astra/high and integration
remain unrun. Further layout work requires the user to extend the explicit cap.

## User-approved extension — 2026-10-23

After the recorded three-round REWORK and reassessment, the user approved
**three more runs**, covering the whole P-054 batch. This authorizes rounds4–6:
Claude Code Sonnet5.5/medium adjustment followed by fresh Opus5.5/medium design
review, with the same B8.4/E8.3 thresholds and all-feature preservation. The
historical three-round stop above is superseded only by this bounded extension.
Use the revised state/viewport approach; preserve prior results and actual
verdicts. Stop on acceptance or after round6; do not invent an extra round.
Host checks only; emulator, phone, ADB and runtime remain explicitly prohibited.
Final Astra/high implementation review and integration remain separate gates.

## Round 4 verdict and round 5 adaptation — 2026-10-23

Actual fresh Opus5.5/medium round4 (`851a01a4-4186-452f-8782-c2298511c812`) returned
**REWORK: B7.9 versus8.4; E7.6 versus8.3** ([verbatim](../../design/P-054/layout-rounds/opus-round4.md)).
It accepted the round4 state/viewport structure but found the E compact Clean dock hiding
the result, compact viewer states with no visible action, template-fidelity gaps in the
blocked/I2P/archive/Saved screens and inconsistent Saved/Raw/details fixtures.

Round5 (Claude Code Sonnet5.5/medium; [handoff](../../design/P-054/layout-rounds/sonnet-round5.md))
changed presentation only: a true equal-column Zorro Clean dock (2x2 with labels on tall large-text
screens, one icon row on short ones); a pinned viewer action bar between stage and dock that
receives the existing Tor Retry/Load/Close and I2P Start/Cancel/Load/Check buttons (parents change,
ids/listeners/enabled flags/visibility owners do not); severity panels and "Page blocked"
heading/footnote for a blocked route; a dense (large text, <600dp tall) icon-only task bar and
smaller host title; "Saved page" overline; the whole Saved screen fixture with in-chip type icons;
Library Raw fixture/quota consistency, grouped byte counts and a stated Keep/Send reason; B outlined
disabled state; B I2P progress as a Material indicator. Host results, exact limits and the
unrun runtime/review gates are in the handoff. **No round5 score or acceptance exists.**

Round5 completion (2026-10-23): investigation showed the B blocked checklist, I2P step list and Network-details row are supported by existing
observation; they were implemented read-only. Three choices (Saved single overflow, archive "cancelled"/"Import again", script-state chevron) await the human:
[proposal](../../design/P-054/layout-rounds/round5-compatibility-proposal.md). Final handoff: [Sonnet round 5](../../design/P-054/layout-rounds/sonnet-round5.md);
intermediate packet preserved as `sonnet-round5-intermediate.md`. No score, acceptance or runtime exists.

## Round 5 verdict and round 6 adaptation — 2026-10-23

Actual fresh Opus5.5/medium round5 (`243a0b51-2b5c-4b1e-856f-f57214c51326`) returned **REWORK: B8.0 versus8.4; E7.9 versus8.3**
([verbatim](../../design/P-054/layout-rounds/opus-round5.md)). Round6 (Claude Code Sonnet5.5/medium; [handoff](../../design/P-054/layout-rounds/sonnet-round6.md))
corrected, in presentation only: B compact bottom navigation (one icon row at large text, labels kept as description/tooltip) with a host assertion
for navigation height and the first result line/action; the Inspector (section control, "Pause new requests" row with the never-by-time sentence,
no emphasised Run, Inspect title, a paused-queue scene); the "JavaScript off" pill mapped to the existing guarded Enable JavaScript command;
neutral archive recovery text with the existing Import command surfaced; structured forms/JavaScript consent; Tor-scene fixtures mirroring production's forms
notice; consistent blocked fixtures; the details sheet floating on the stage; red-text Raw Delete; Send setup led by its item. The round-5 wrong premise
about script control was corrected transparently ([correction](../../design/P-054/layout-rounds/round6-compatibility-correction.md)). Two human choices
(Saved single overflow; archive neutral wording) were **approved by the human on 2026-10-23** and applied in the final round6 source (direct Saved Delete removed; Delete only inside the overflow with its confirmation). **No round6 score, acceptance
or runtime exists**; Opus6 is the last authorized scored cycle and waits for the packet and those choices.

Human decisions and cap — 2026-10-23: Saved one overflow with confirmed Delete (direct shortcut removed); archive recovery neutral wording + existing Import again (no cancelled state);
JavaScript pill = existing Enable JavaScript command. The human also approved three more rounds: rounds 7–9 after round 6, each Sonnet→fresh Opus, stopping early on supported success, same floors.
Opus6 is the next review; no score exists for round 6.

## Round 6 verdict and mandatory reassessment — 2026-10-23

Actual fresh Opus5.5/medium round6 (`686cb0bf-3539-4043-a729-087c29639564`) returned **REWORK: B8.1 versus8.4; E8.0 versus8.3**
([verbatim](../../design/P-054/layout-rounds/opus-round6.md)); main blockers were the loaded-page viewer's notice density with half-drawn
buttons (G1) and the inspector confined to the page body (G2). Rounds4-6 were three consecutive REWORK cycles, so the workflow's reassessment
was written before round 7: [round6-reassessment](../../design/P-054/layout-rounds/round6-reassessment.md). It keeps the shared owners, skins and
scene hosts, replaces the percentage-capped notice composition with template-shaped compact notices plus a root-level inspector overlay, adds
first-frame (not only reachability) assertions, binds fixtures to production builders, and records the DNS-warning requirement (SPEC B-3,
amended item 7, P-053) with the non-weakening choice (full existing string kept, compact styling) and the one option for the human if the
200% budget cannot be met. Rounds7-9 are the user-approved remaining cycles. No SPEC edit, runtime, Astra/high review or integration.

## Round 7 adaptation — 2026-10-23

After the reassessment (see above), round 7 (Claude Code Sonnet5.5/medium; [handoff](../../design/P-054/layout-rounds/sonnet-round7.md)) corrected, in presentation only: the loaded-page viewer notices
(compact complete DNS band, compact forms notice, scene-aware cap, Zorro status band in the fixed header), the Inspector as a root-level pane (full-height on wide), one queue snapshot, per-route
"Open" labels and ru "Подробности", E Send setup prose, Saved E search icon, and fixture honesty (first-frame assertions; no mirrored consent dialogs in the resource-bound set). One requirement is recorded for
the human rather than decided: the DNS warning is kept complete and permanently drawn (SPEC B-3, amended item 7, P-053); a collapsed lead with an expander at large text would conflict with that unless the human accepts it
([compatibility](../../design/P-054/compatibility.md)). **No round 7 score, acceptance, runtime or integration exists.** Rounds 8 and 9 remain available.

## Round 8 adaptation — 2026-10-23

Opus7 (fresh Opus5.5/medium; [verbatim](../../design/P-054/layout-rounds/opus-round7.md)) scored B 8.3 / E 8.1, REWORK. Round 8 (Claude Code Sonnet5.5/medium; [handoff](../../design/P-054/layout-rounds/sonnet-round8.md)) corrected, in presentation
only: I2P/blocked state order (state facts before the DNS warning and forms notice; Route checks after the Load reason), Zorro's large-text status line and one-row dock, Zorro's inspector action hierarchy (Step primary, Drop danger, Run full width), the JS-choice and
Direct-pill fixture inputs, es "Descartar", Library Select 2+1 ordering, dangling separators, forced route sheet radios, Clear's Decline emphasis, and a host composition test for the Saved editor/transfer, I2P names and delete-confirm layouts. **H1 (the large-text loaded-page warning presentation) is
pending the human's decision among the three options recorded in [compatibility](../../design/P-054/compatibility.md); nothing was shortened, collapsed or moved and no SPEC content was written.** No round 8 score, acceptance, runtime or integration exists. Round 9 is the last authorized cycle.

### Round 8 approval and completion — 2026-10-23

The human approved the compact warning at all sizes and the narrow SPEC U-3 item 7 clarification (recorded in SPEC and the P-053 ticket) and two more cycles (cap 11). H1 is implemented ([handoff §A](../../design/P-054/layout-rounds/sonnet-round8.md)): lead sentence + chevron into Network details, which holds the complete unchanged warning; large-text compaction keeps the forms commands in the first frame except at 320×480@200% (measured limit, listed). Host results: 41 focused / 4 resource / 1260 ordinary, lint 0 errors / 918 warnings, debug/release/androidTest packaging pass. No round 8 score exists; R7 8.3/8.1 REWORK remains the latest actual result.

## Round 9 analysis and plan — 2026-10-23 (Claude Code Sonnet 5.5, medium; written before edits)

Opus8 (verbatim [opus-round8](../../design/P-054/layout-rounds/opus-round8.md)): **B 8.3 / E 8.2, REWORK** (history R1 7.0/6.5 … R7 8.3/8.1, R8 8.3/8.2). Post-reassessment outcomes: R7, R8 (two). Cap 11 (round 9 now; 10/11 only if needed; a third consecutive post-reassessment REWORK
requires a reassessment before round 10). Preserved input identity before editing: 1133 files, digest `9c6c000f…c907` (= `round9-pre-source-manifest.sha256`, identical to round8d-approved).

**Causes (traced).** J1: round 8 bought the "forms commands in the first frame" assertion by raising the notice cap to 0.92 and cutting the base sizes (lead/forms status 12sp, commands 13sp, pills 13sp). The notices scroller cuts wherever the percentage ends and
leaves ~9–22% for the page at 200%; B also stacks three pills where its DESIGN asks for one combined route+page pill at fontScale ≥ 1.5. The forms notice is a SPEC-required visible limitation (B-3; the approved U-3.7 clarification expressly does not alter it) so its compaction is not an
available lever. Lever set: restore the original base sizes (B floor 13sp), implement B's combined pill, make the cap leave a real page area, and make the cut fall on a notice boundary (a whole notice is drawn or wholly below the fold; never a half-drawn button row). The honest consequence — at 200% on a phone
the forms notice (Enable forms) is normally below the first frame and reached by scrolling the notices window, with Enable JavaScript still one tap away through the scripts pill — is reported as a trade-off, not hidden by a smaller type size. J2: inspector commands sit below the queue and
B's `MaterialButtonToggleGroup` gives each of three labels 1/3 of the width at 200%. J3–J6/J8: B button hierarchy, B disabled state, wide rail width, B large-text nav label, details-toggle label that ignores state, E transfer Cancel style.

**Alternatives.** (a) keep cap 0.92 and shrink type (rejected by Opus8, below B's 13sp floor); (b) compact forms presentation (needs separate human approval — not requested); (c) hide the forms notice behind the scripts pill (changes a SPEC visibility rule — rejected); (d) chosen: lower cap with boundary snap + combined pill + restored sizes, forms commands reached by scroll with the pill (both skins) kept as the Enable JavaScript entry.

**Change plan (presentation only; ids, listeners, visibility rules, owners unchanged).**
1. `ViewerPresentation`: remove the 12/13sp overrides; cap at large text ≈ 0.60 with a notice-boundary snap in `ShareScrollView`; Clear combined route+page pill at ≥ 1.5; Zorro keeps the scripts pill at ≥ 1.5 beside the route line (route + pill share a row) so Enable JavaScript is one tap away when the forms notice is below the fold.
2. Inspector at ≥ 1.3: Step/Drop/Run before the queue; B sections wrap (vertical-safe) with the check kept and no ellipsis.
3. J3 B inspector hierarchy (Step filled, Drop outlined with trash icon, Run text) and B disabled Load boundary/icon; J4 rail; J5 nav label; J6 details label follows toggle state; J8 inspect E Cancel style.
4. Host tests: page-area floor ≥ 35% of the stage at 411dp@200% and 1.3/1.5, whole lead asserted, forms notice whole-or-wholly-below, JS entry reachable; inspector commands whole at large text; no section ellipsis. New 1.3 and 1.5 profiles rendered.
5. Images opened in all unverified groups; honest limits recorded in `sonnet-round9.md`.

### Round 8 verdict and round 9 adaptation — 2026-10-23

Actual fresh Opus5.5/medium round8 (`f1a42be0-089f-41be-ad18-d327653b5d16`) returned **REWORK: B8.3 versus8.4; E8.2 versus8.3** ([verbatim](../../design/P-054/layout-rounds/opus-round8.md)); the approved compact warning is faithfully implemented, the large-text viewer page area (J1), inspector command order and B sections (J2) and B craft items
(J3–J6, J8) remain; J7 (320×480@200% leads) was accepted as a measured limit. Post-reassessment outcomes: R7 and R8 (two); cap 11. Round 9 (Claude Code Sonnet5.5/medium; [handoff](../../design/P-054/layout-rounds/sonnet-round9.md)), presentation only:
type base sizes restored (no 12/13sp cuts); large-text notices window capped at 0.60 with a notice-boundary snap (page ≥ 40% of the stage, no half-drawn button, no fade over the last line); Clear combined route·page pill at ≥ 1.5; Zorro/Clear scripts pill kept as the guarded Enable JavaScript entry; inspector commands before the queue at ≥ 1.3, Clear sections stacked at ≥ 1.5,
B Step filled/Drop trash outlined/Run text, B disabled Load tokens; selected navigation label kept at large text (icon-only where a 320dp row cannot hold it, stated), rail labels whole; details-forwarder accessibility label follows the toggle; Zorro text buttons no longer inherit the ink stroke; new 1.3/1.5 viewer and 411dp@200%/130% core host profiles.
Final host identity 1133 files, digest `5c5077fd…bffb`; 41 focused / 4 resource / 1260 ordinary, lint 0 errors / 917 warnings, debug/release/androidTest-packaging pass. **Measured trade-off for the human:** the forms notice (not compacted: the U-3.7 clarification does not alter it) is wholly below the fold in all 16 Tor loaded-page cells at 200% (4/16 whole at 150%, 14/16 at 130%).
No round 9 score, acceptance, runtime or integration exists; a third consecutive post-reassessment REWORK would require a reassessment before round 10.

### Round 9 verdict and mandatory reassessment — 2026-10-23

Actual fresh Opus5.5/medium round9 (`0bebfa21-83d1-4c1f-a351-cbd40e349788`) returned **REWORK: B8.3 versus8.4; E8.3 versus8.3** ([verbatim](../../design/P-054/layout-rounds/opus-round9.md)):
J1–J6/J8 corrected; new K1 (disabled-action rule at one control), K2 (B large-text Settings), K3 (E craft), K4 minor, and missing console/save/archive-child/Saved-overflow evidence. The forms-notice placement
needs no new SPEC amendment (Opus9 §3B). Rounds 7–9 were three consecutive REWORK cycles, so the reassessment [round9-reassessment](../../design/P-054/layout-rounds/round9-reassessment.md) precedes round 10: the composition class is closed but B has been 8.3 for three rounds and the
remaining findings are design rules applied at one site only; the revised plan applies rules through shared skin helpers, audits every site before submission, and renders the unviewed groups from production builders. No new human decision, no SPEC edit, host only. Cap 11; rounds 10 and 11 remain.

### Round 10 implementation — 2026-10-23 (Claude Code Sonnet 5.5, medium; same implementer after the reassessment)

Rule audit first ([handoff §1](../../design/P-054/layout-rounds/sonnet-round10.md)), then presentation-only corrections of Opus9 K1–K4 and the missing-evidence groups: one shared `DisabledActionStyle` for every reason-bearing disabled action (Library Keep/Send/Links/Receive later, I2P Load) with enabled round-trip tests; B Settings drops its decorative icon tiles at fontScale >= 1.5 and B Clean pins Share/Copy/Save at that size; E headings and the DNS lead hyphenate, Direct check lines hang their continuation, the empty Names frame is hidden, the E Settings JS description gains the code-verified "Tor and I2P viewers ask first" sentence; the JS-choice fixture now uses the production panel text. New `ActualViewerDialogsHostTest` renders the console, save and info dialogs and the real Links/online-confirmation dialogs (320 frames); it exposed and fixed the plain-Dialog theme (grey E outlined buttons), the E panel border and a Save dialog squeezed at 320×480@200%.
Results (host only): source 1136 files digest `0bd21096…77af`; 43 focused / 4 resource / 1260 ordinary pass; lint 0 errors / 917 warnings; debug/release/androidTest-packaging pass; DEX exclusion clean.
**Not fixed or not decided (reported, not chosen):** E Drop ✕ icon at 200% (undiagnosed), B Clean hide-on-scroll (not implemented), and the richer `viewer_save`/`viewer_console` template details (subtitles, Limit line, console Copy and subtitle) which would need new localized copy and a local Copy action (options in handoff §3). No SPEC edit, runtime, final Astra/high review or integration. Actual latest score remains R9 B 8.3 / E 8.3 REWORK; cap 11, round 11 already authorized.

### Round 10 completion — 2026-10-23 (same implementer, same unreviewed round 10)

Closed the original-design gaps and coverage the first round-10 packet had reported: E Drop ✕ at 200% (cause diagnosed with a host probe: a wrapped two-line label loses the glyph; Step/Drop now stack when the label would not fit its half row), B Clean pinned actions plus hide-on-scroll destinations bar, faithful Save sheets (B/E, E I2P refusal; suggested file name shared with the export) and full-screen Consoles (B/E, route/order line, empty state) with 4-locale strings, segmented controls that never ellipsize (found: Visit cs@200%), scrollable Save/Saved-delete/info dialogs and the Material3 plain-dialog theme verified on all five users. 13-group coverage table, source-anchored items and the final identity are in [sonnet-round10 §A–§H](../../design/P-054/layout-rounds/sonnet-round10.md): source 1140 files digest `b1f933b3…98aa9`; 43 focused / 4 resource / 1260 ordinary pass; lint 0 errors / 925 warnings; debug/release/androidTest-packaging pass; DEX exclusion clean.
**Pending human decision:** Console **Copy** is a new clipboard capability (E template only) and is not built; narrow proposed amendment: [proposed-console-copy-amendment](../../design/P-054/proposed-console-copy-amendment.md). No SPEC edit, runtime, final Astra/high review or integration. Actual latest score remains R9 B 8.3 / E 8.3 REWORK; cap 11; Opus10 not yet run.

### Console Copy approved and implemented (both skins) — 2026-10-24

Human approval 2026-10-23: **Copy in both skins — shared app capability**. Recorded as SPEC B-5a ([proposal v2, status approved](../../design/P-054/proposed-console-copy-amendment.md)). Implemented in `ConsoleCopy` (65,536-unit bound with full-log-or-refusal, three honest outcomes, sensitive hint on API 33+, no read-back/retry/logging) with the E template's header icon and a B header icon in B's own grammar; 4 locales; 16 host tests (`ConsoleCopyTest`, `ConsoleCopyHostTest`) plus console frames. Final chain `round10g-final`: source 1143 files digest `229f0595…83ac1`; focused 43 / resource 4 / ordinary 1270 pass; lint 0 errors / 927 warnings; debug/release/androidTest-packaging pass; DEX clean. See [sonnet-round10 §0](../../design/P-054/layout-rounds/sonnet-round10.md). Opus10 not yet run; actual latest score R9 B 8.3 / E 8.3 REWORK; cap 11. No runtime, Astra/high or integration.

## Audit workflow reassessment after three REWORK reviews — 2026-10-27

**Scope and trigger.** Independent audit-04, audit-05 and audit-06 Opus 5.5 medium reviews each returned substantive REWORK on the failure analysis and orchestration workflow, not an Activity verdict. This meets the repository's three-round reassessment trigger. Viewer8 and Cleaning9 remain parked and unpromoted; no further Activity pass, runtime phase or SPEC amendment follows. User authorization for the current audit requests verifying each finding before addressing valid ones.

**Original problem and acceptance.** Root had allowed repeated Activity redesign passes to miss connected screens, carry invalid controls and conflate partial evidence with whole-scope scores. The intended outcome is an auditable, practical host-only workflow that preserves B/E design and app capabilities, respects one chosen implementer and fresh reviewer per authorized Activity cycle, and stops at the user-set cap. The proposed helper must never issue acceptance, fabricate approval, or claim that synthetic fixtures prove design fidelity, complete coverage or prospective success.

**Evidence and failed assumptions.** Audit-04 identified invalid attribution/controls, omitted Grep receipts, unclear state and requirements, and a missing recorded per-Activity reassessment. Audit-05 found that the first helper falsely treated missing reviews and self-declared deferrals as consistent, and that Root's review/version records were stale. Root added a richer structured packet and synthetic checks. Audit-06 now identifies a deeper boundary error: a report can legitimately contain the word PASS while its actual verdict is REWORK, so substring matching can misbind both the current result and prior streak. It also flags mixed verdicts, missing review source/cycle binding, incompletely guarded build inputs, interpretation-only blockers and misleading error classifications. These are reviewer claims to verify individually; passing synthetic cases has not established compatibility with real historical report formats or trusted user authorization. The helper's declarations cannot establish truth or completeness.

**Cross-boundary diagnosis.** Root expanded an advisory evidence helper into a pseudo-gate without first specifying how actual independent-review reports and their associated source identities enter the packet, or distinguishing genuine policy blockers from bad/missing inputs. A self-declared hash binds bytes but not a verdict or authority; test fixtures can validate the implementation's assumptions instead of the real workflow. The downstream issue is Root's orchestration and evidence interpretation, not proof that the design reviewers or the app itself failed this audit. No runtime conclusion follows.

**Alternatives.** (1) Keep adding broad automatic rules: rejected as the default because they can encode invented requirements or imply authenticity they cannot prove. (2) Remove the helper and use a purely manual evidence checklist: possible and preserves user control, but loses useful mechanical drift/contradiction checks. (3) Retain the helper only as an explicitly non-authoritative optional consistency aid, simplify and define its actual report boundary, and reproduce each concrete finding against both realistic report excerpts and adversarial packets: chosen for this bounded correction. If a proposed check cannot be tied to actual records or would require unsupported product decisions, document the limit or reject it rather than automating it. Preserve the pre-correction checker/tests as historical evidence.

**Revised plan and discriminating checks.** First reproduce audit-06 F1–F7 and verify source/report citations. Require a precise explicitly located verdict statement rather than a substring anywhere in the report; handle an actual `REWORK and INCOMPLETE` outcome without resetting consecutive substantive REWORK. Bind the declared review metadata to its actual unit/cycle/source and distinct prior report, while clearly retaining the unauthenticated-declaration limitation. Check actual relevant build inputs and unknown nested manifest keys; verify whether other proposed hard blocks overreach. Use host-only negative tests with realistic current and prior reviewer report excerpts, including genuine PASS plus incidental REWORK, mixed outcomes, missing authority, changed source and precise error reasons. Follow the user's instruction to verify each finding; record accepted, qualified or rejected recommendations and why. No new model review, Activity source change, device/emulator/ADB or product-spec edit is implied. The correction remains unproven prospectively and any subsequent review outcomes must be recorded against this revised plan.

## Audit workflow redesign — 2026-10-27 (Astra)

The user authorized Astra to check the reported issues, redesign the flow if needed, then run exactly one fresh Astra reviewer. For this case only, that reviewer must try to falsify each potential finding and may directly fix findings that survive. This overrides the ordinary read-only-reviewer rule only for this bounded audit/process change; it grants no Activity, product-SPEC or runtime work. Viewer8 and Cleaning9 remain parked at their caps.

**Diagnosis and acceptance.** The audit-06 fixes have regression coverage (41 host-only helper tests pass), but the process still devotes substantial effort to validating a self-authored packet. Its guards cannot establish the real design inventory, the validity of a platform control, complete human authorization or what the reviewer actually inspected. No real Activity packet has been prospectively accepted through this helper. The core task is reliable evidence and decisions for one Activity and every connected surface. Acceptance for this redesign is a single usable procedure that preserves all established constraints and substantive safeguards, assigns actual owners and stopping rules, supports the user's parallel handoffs, and exposes uncertainty without inventing product requirements or another review loop.

**Options and choice.** Continuing to grow the packet parser would perpetuate a second software project and its own reviews. Removing all structure would repeat missing-dialog and stale-evidence failures. Choose a simpler evidence-led procedure: one per-Activity case file with scope, references, claims, final evidence and actual review; direct reading of the review's decision; identity checks bound to the actual candidate; a short Root handoff check; one independent review. Retain the corrected parser and its tests as historical, non-operational evidence rather than making their output a gate. Preserve original reports, their qualifications, the real numerical targets and the approved product decisions. This changes orchestration, not acceptance or product behavior.

**Risks and boundaries.** Human/agent inspection can still miss a surface or accept a bad control. The procedure must require actual original/current visual comparison, explicit control preconditions, honest coverage and source identity, rather than imply a file format prevents error. Unknown history is resolved before future authorized corrections; this redesign does not reopen or silently extend a parked activity. The single Astra reviewer's authorized self-fixes will be identified separately from its independent inspection; no second reviewer will be spawned for this case.

**Ordered work and validation.** Preserve the before-state; write the canonical P-054 procedure and an activity case template; map the established audit fixes to retained controls; retire the helper from the active path and reconcile current-state pointers. Check local links, templates, exact parked source/SPEC guards and a bounded retrospective walkthrough of the documented failure modes. These are process checks, not a prospective Activity trial. Then submit the exact bounded snapshot and validation to one fresh-context Astra/high reviewer. The reviewer falsifies its own proposed findings before reporting or correcting them, validates any correction within this scope, and reports unresolved issues. Root records the actual outcome and verifies scope/guard facts without a second review session. No app assembly, emulator, phone, ADB, Git mutation or product-SPEC edit is needed.
### Audit-07 outcome — 2026-10-27

Exactly one fresh-context `gpt-6-astra` high reviewer (`/root/audit07_astra_review`) completed the bounded process review with **APPROVE**. Its initial inspection found one P2 ambiguity that survived attempted falsification: the shortened procedure omitted the explicit INCOMPLETE-only review classification and preservation of the existing rework streak. Under the user’s exception, the reviewer restored that rule in `docs/process/p054-activity-review.md` and its classification field in `docs/process/p054-activity-case-template.md`. These exact corrections were authored and self-validated by the reviewer; they did not receive a second independent review. No additional reviewer session was run.

Actual report and finding dispositions: `.scratch/P-054-layout-rounds/audit-07-astra-review.md`; structured outcome: `audit-07-astra-review-result.json`; exact reviewer edits: `audit-07-astra-corrections.diff`. The reviewer passed all 41 historical-helper tests and checked seven procedural history examples, links, immutable input and parked guards. Root subsequently verified the recorded hashes, scope and links mechanically; `audit-07-final-guards.json` records Viewer’s 1210 source + 8 other manifest entries, Cleaning’s 1236 + 11, and unchanged SPEC files. Those guards cover the declared files, not the entire build dependency graph.

The simplified process is accepted for this bounded documentation change. No prospective Activity trial or runtime success is claimed. Viewer8 and Cleaning9 remain parked and unpromoted at their existing caps; their historical reassessment classification remains a prerequisite to future authorized correction. No application/design/test/SPEC edits, emulator, phone, ADB, Gradle execution or Git mutation occurred in this case. Final outcome metadata is bookkeeping after review, not a changed process submission.

## Cleaning11 / Viewer10 acceptance reassessment — 2026-10-27

The user authorized reassessment and concrete proposals, explicitly **no new
implementation round** and host checks only. Current parked caps are Cleaning11/11
and Viewer10/10; the older audit-07 status above is historical. Cleaning9–11 and
Viewer8–10 were three substantive rework outcomes under their respective prior plans.
This is the required dated reassessment, not an additional cycle or acceptance.

The original objective remains faithful B/E presentation of each Activity and all
connected UI, preserving every app/design capability, exact URL selection, admitted
input range, drafts, routes and consent. The prior approach accumulated display-span
selection repairs and adaptive layout fallbacks. Evidence now isolates the residual
Cleaning interaction cost to the ordinary platform layout, rather than repeated
layout within one press. Viewer compact failures remain, but “no faithful solution”
was inferred too broadly from fixed wording and a few chrome changes. Invalid
original-app cost baselines, tests accepting their own fallbacks, incomplete visual
inspection and late discovery of shared-style defects prevented convergence.

The [full reassessment](../../design/P-054/cleaning-viewer-reassessment-2026-10-27.md)
traces these causes across owners, compares retaining/simplifying/replacing the
current approaches, and supplies concrete correction/validation proposals:

- **Cleaning:** keep fixed selection/lifecycle behavior and the restored E dock.
  Investigate retaining the ordinary selection layout beneath inert design rendering
  before any production rewrite; reject it if it only moves the stall to startup,
  increases memory unacceptably or damages selection. The extreme selection delay
  remains unaccepted. Baseline the all-row inflation cost before calling it a
  regression or choosing virtualization. Correct the Russian Save accessible name;
  measure a clear verb-bearing visible label. B's permitted complete multiline
  labels are not blockers merely because an English reference is single-line.
- **Viewer:** retain the proven hold/glyph/prose corrections. Measure concise,
  meaning-preserving warning, introductory and debugger text before choosing a
  new layout. Keep B's four-command row and pinned safety warning; keep E's well,
  scrolling exact destination, named route and all decisions. Reordering route/URL
  or changing required consent disclosure remains a reported design/product choice.
  Correct icon scaling and divider tokens; distinguish host-only Reload hyphenation
  from demonstrated device behavior. Full arbitrary URLs need not fit one frame.
- **Coverage and presentation:** preserve prior evidence with exact source identity;
  inspect distinct connected UI branches rather than counting unviewed images.
  Keep missing host observations separate from runtime gates. Evaluate the user's
  heading/intro centering suggestion at normal and large font, without applying it.

Root verified both frozen source memberships and declared hashes against the actual
files (Cleaning1,239; Viewer1,212), read the key diagnostic XML and production paths,
and opened normal/compact dialog images plus the relevant original. No app/SPEC/test
or original-design file changed; no Gradle, runtime or new Activity review ran.
Local detailed evidence and guards are under
`.scratch/P-054-layout-rounds/reassessment-20261027/`. The proposed feasibility
experiments and corrections remain unrun. Neither a new score nor a solution to
every conflict is claimed. Further implementation and runtime still require the
user's separate authorization.

### 2026-10-29: Clear compact parameter action alignment

The compact Clear parameter-action header centers each action row; the `w600dp`
header preserves the previous left alignment. Button IDs, labels, styles and
bindings remain unchanged. This is a bounded layout correction, not full P-054
acceptance. The earlier runtime-authorization statement above is historical;
the user later authorized offline device verification and deferred C01.

Offline isolated Nokia G60/API 34 checks passed at its original 115% font and
at 200% for English, Czech, Spanish and Russian. They measured row alignment,
visibility, focusability, clickability, target dimensions and ellipsis; they did
not activate all actions. The original font was restored and isolated packages
removed. Offline debug assembly and lint passed. The first two device runs timed
out during cleanup and remain recorded; reruns with a longer timeout completed.
Wide-window behavior was checked against its unchanged source and packaged
resource, not dynamically on a wide device. Network checks were not run.

Independent bounded review: agent `/root/clear_action_review`, `gpt-6-astra`,
high effort, fresh context, **APPROVE**, no blocking findings. Reviewed HEAD
`ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`; compact header SHA-256
`90121bb8a04f5c6c040aba731f1c1eeeb03b53e51c9e4927c54eaf49713d7744`,
wide header SHA-256
`41bdd4d63655731e9cb4fa00291d315e1b56faf39ec3b4e403a3b190e991f3b1`.
The broader P-054 review and integration remain open; this review does not close
those gates or C01.

### 2026-10-29: offline Guide and system appearance follow-up

The isolated Nokia/API34 Guide probe passed in both skins and all four supported
languages at 115% and 200% text. It checked navigation, indicators, recreation,
named/focusable action targets and clipping. It used programmatic activation;
it is not installed TalkBack or physical-touch coverage. Offline synthetic
fixtures omitted INTERNET and disabled Tor. The phone's text scale was restored.

Actual system light-to-dark switching initially exposed a missing pending
appearance notice in both skins while a draft remained open. The bounded fix in
`AppearanceActivity` observes the application configuration while retaining the
pinned window. The Nokia tests passed light-to-dark, dark-to-light, fixed-light
and fixed-dark controls, draft/selection preservation, recreation and next-window
activation. Additional lifecycle checks observed the same resumed Activity and
no pause/stop/destroy during the toggle in both skins. The phone's system mode
was restored, and isolated packages were removed. Focused `AppearanceTest`
(six tests), offline assembly and lint passed. The early Nokia failure and all
subsequent checks remain recorded in ignored local device evidence.

Fresh-context independent reviewer `/root/appearance_system_review`,
`gpt-6-astra` high, reviewed HEAD `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`,
`AppearanceActivity.java` SHA-256
`758fb1c01d0b7e60c43b263087aca8845c67c907d0c580b6874e3fc7a6635de0`, and
bounded diff SHA-256
`2761909d1ebf11b227e35734ba1c39fbc5b9b23c5e7e0f1186d5563bf5b66194`.
Verdict **BLOCKED**: no code defect identified, but API30/current-Android system
switch checks and the no-lifecycle-transition control were missing at review
time. The latter Nokia control subsequently passed; the two Android API cells
remain open. This bounded verdict is not full P-054 review or integration.
The user directed that the narrowly observed synthetic Undo keyboard-transition
timing is not a blocker without evidence of a real-use failure. C01 is deferred.

The same independent reviewer subsequently examined the missing evidence with
the reviewed production file unchanged. Offline API30 and API36 emulator runs
each passed four focused system-appearance tests (both skins; system changes in
both directions; fixed light/dark; draft and selection; recreation and next
window). A same-Activity, zero pause/stop/destroy control passed on the Nokia,
API30 and API36 for the light-to-dark toggle. Target and test APKs lacked
INTERNET and Tor was disabled. The emulators stopped. The reviewer updated the
bounded verdict to **APPROVE**, with no blocking findings. Reverse-direction
lifecycle counts, broader P-054 lifecycle, TalkBack and live network/owner
verification are not established by these checks; the full candidate review and
integration remain open. No network tests ran.

Further offline Guide checks passed on API30 and API36 compact x86_64 emulators
at normal and 200% text, both skins and all four supported locales. They cover
page navigation/indicator, recreation, target visibility after scrolling,
focusability, 48dp minimum targets and ellipsis; activation was programmatic.
The first API30 large-text probe incorrectly required a below-fold action to be
visible without scrolling and failed twice. Those failures are retained; a
scroll-aware probe subsequently brought it into view and passed. This does not
establish installed TalkBack, real touch or every screen/dialog.

Additional offline API30 and API36 checks passed for all three appearance
modes in both skins, editor draft/selection recreation, and a skin change
deferred until a subsequent editor session. Each cell ran two focused tests;
no INTERNET permission or Tor was enabled. These checks do not establish all
screen, accessibility or owner-lifecycle behavior.

### 2026-10-30: Nokia offline Cleaning accessibility controls

The isolated no-INTERNET Nokia/API34 package passed the existing real touch,
hardware-keyboard and accessibility-node action test in both skins at the
phone's 115% text setting. Its outgoing viewer and chooser intents were
intercepted. The localized label, state and target test passed in both skins,
all four locales and both entry modes. These tests do not establish installed
TalkBack speech.

At 200%, Zorro passed the existing keyboard-open reachability test. Clear's
original test failed because a single programmatic rectangle request left Detail
off-screen. A separate diagnostic, retaining that original failure, used real
injected touch scrolling and passed the full four-locale/two-entry-mode check;
the action became fully visible. A further Czech-only diagnostic entered
keyboard navigation with Tab, then requested focus on Detail and observed it
come fully into view. This is not full keyboard traversal or TalkBack coverage;
the original programmatic rectangle behavior remains recorded. The Nokia's
115% setting was restored and the isolated packages removed. No network tests.

### 2026-10-30: offline consent and About dialog checks

A scoped API 36 compact emulator check exercised the actual JavaScript consent
presentation factory at normal and 200% text in both skins, all four locales,
and Tor/I2P warning variants. The localized recommendation appeared in the
intro, the original full warning was available through Details, and the Disable
callback fired after returning. These were synthetic listeners on a local host
Activity, not live Viewer route/renderer ownership or full visual and TalkBack
verification. Two initial attempts checked an asynchronous Android button
callback too early; their failures and the corrected passing evidence are kept
under `.scratch/p054-device-verification/viewer-consent/`.

A separate API 30/API 36 compact emulator matrix passed at normal and 200% text,
both skins and all four locales. About's Apps and Notices dialogs, plus Clear's
Credits dialog and its Notices entry, restored across Activity recreation. The
close controls exposed names, focusability, clickability and at least 48 dp
measured targets. This was programmatic UI activation and accessibility-node
inspection, not installed TalkBack, complete traversal, all-screen visual
review or external-link testing. Results and scripts are preserved under
`.scratch/p054-device-verification/about-offline/`.

The test APKs lacked INTERNET and Tor was disabled; no network tests ran. The
emulators stopped, and a clean ordinary offline debug build succeeded afterward
with diagnostic classes excluded. C01 remains deferred. Full P-054 runtime
coverage, independent review and integration remain open.

At 200% text on API 30 and API 36 compact emulators, a separate Settings probe
passed in both skins and all four locales. Clear's Tor, JavaScript and Safe
Browsing explanations exposed their localized expanded/collapsed states and
retained expansion on recreation; Zorro's full explanations remained visible.
The underlying three preferences stayed unchanged. This was programmatic UI and
accessibility-node inspection, not an installed TalkBack walkthrough or a full
scroll, contrast or route-ownership check. Evidence is under
`.scratch/p054-device-verification/settings-offline/`. No network test ran.

The current offline coverage inventory is in
`.scratch/p054-device-verification/OFFLINE-COVERAGE-MAP.md` in the primary pURL
workspace. It enumerates all 20 manifest Activities, principal connected
surfaces, supporting evidence and remaining gaps; it does not treat screen
opening as full state, accessibility or lifecycle coverage. An API 36 compact
200% Home check subsequently passed programmatic draft/stop/recreation in both
skins and four locales, plus Clear's tips restoration and overflow close-on-stop
and row semantics; see `.scratch/p054-device-verification/home-offline/`.

An additional Nokia offline check exercised an actual local archive Viewer in
both skins. A real foreground transition to Guide stopped the Viewer; on return,
the same committed snapshot remained and the open console was dismissed. An
actual Activity recreation retained the snapshot with a new renderer, scripts
off, and no console replay. This was one device, English/light and local HTML;
it is not online route, process-death or full Viewer accessibility evidence.
The first framework-driven stop attempt timed out waiting for idle and is kept
separately from the passing real-transition result in
`.scratch/p054-device-verification/viewer-lifecycle/`.

On the Nokia, the user navigated with installed TalkBack to the Guide's Next
control and activated it in each skin. This verifies one transition per skin,
not full screen-reader traversal or speech. The initial inconclusive Zorro
attempt and the passing retry are recorded in
`.scratch/p054-device-verification/guide-talkback/`. No network tests ran.

A Nokia offline Visit check passed in both skins and all four locales: invalid
URL feedback, local Tor choice and the draft/error across recreation, clearing
the error on editing, and exactly one intercepted explicit Open with the exact
synthetic URL and chosen route. The global Tor default stayed off. This used
programmatic actions at the phone's 115% text setting, not a live route or full
TalkBack/keyboard/layout coverage. Evidence is in
`.scratch/p054-device-verification/visit-offline/`; no network test ran.

An isolated Nokia check of the Saved editor delete confirmation passed in both
skins and all four locales at 115% text. With a synthetic saved record and
unsaved draft, the dialog named the saved URL, Cancel left the record intact,
and recreation closed the confirmation while preserving the draft. Yes/No
controls were named, focusable, clickable and measured at least 48 dp. This
was programmatic activation and node inspection, not a TalkBack, 200% or real
delete test. Evidence is under
`.scratch/p054-device-verification/saved-confirm/`; no network test ran.

An isolated Nokia check of the Saved list menu passed both skins and all four
locales at 115% text: the four actual popup actions were focusable and clickable
with at least 48 dp height, and Cancel in the Delete confirmation retained the
synthetic record through recreation. This is not a real TalkBack, delete, visit,
clipboard or large-screen check. Evidence is under
`.scratch/p054-device-verification/saved-confirm/list-*`; no network test ran.

A Nokia offline Sharing Servers check passed at 200% text in both skins and all
four locales. A synthetic unsaved long-address draft survived recreation, its
canonical effective addresses and field labels were present, and Save was fully
visible after programmatic scrolling. The test did not save or connect. The
initial probe incorrectly compared the raw mailbox input to the canonical
address with explicit default port; those failures and the corrected pass are
retained in `.scratch/p054-device-verification/sharing-large/`. This is not a
real TalkBack or full keyboard traversal check. The phone's font was restored.

At 200% text, the isolated Nokia trusted-name first-use check passed in both
skins and all four locales. It exercised review, cancellation and recreation
without enrollment, plus explicit acceptance and reopen of a temporary empty
store. The first run used a baseline probe that still asserted 115% text; its
failures and the corrected 200% results are retained under
`.scratch/p054-device-verification/names-large/`. The phone's font was restored;
no I2P Start or network test ran. This does not establish a full TalkBack or
process-death check.
At the same 200% setting, the English add/replace/cancel/delete confirmation
flow also passed in both skins against a disposable store, including recreation.
This does not establish the action flow in every language or on wide screens.

A Nokia offline I2P Visit pre-start check passed in both skins at the phone's
115% text setting (English). Initial state and recreation, cancelling the start
confirmation, a scriptless network-blocked renderer with no route, and refusal
of archive capture while unready were exercised. It did not accept Start or
create a router/network session. The checked-in test's status expectation still
includes a decorative leading symbol deliberately removed by the current
presentation; a disposable copy with that one expectation updated passed.
The initial failure and corrected results are in
`.scratch/p054-device-verification/i2p-visit-offline/`. Reconcile the stale
checked-in assertion before final integration; this is not full I2P route,
TalkBack, locale or device-matrix coverage.
The checked-in `I2pVisitActivityTest` assertion was subsequently updated to
expect the status without the intentional decorative prefix. The actual
checked-in pre-start, cancel and unready-renderer tests then passed in both
skins on the same isolated Nokia setup. This test-only correction remains part
of the candidate for the final independent review.
The same checked-in cases passed at 200% in both skins after the assertion was
also corrected for Clear's intentional combined route-and-page status. The
initial large-text mismatch and the passing result are preserved in
`.scratch/p054-device-verification/i2p-visit-offline/`. This remains scoped to
English, the pre-start UI and a single Nokia; no Start or network test ran.

The Nokia start-consent cancellation check also passed at 200% text in both
skins and English, Czech, Spanish and Russian. Each actual activity reported the
requested language and font scale; the localized notice and exact destination
were checked, cancel left I2P unstarted, and reopening reset the consent. The
check used programmatic actions and isolated no-INTERNET packages; it does not
verify visual fit, TalkBack or a real I2P connection. Evidence is in
`.scratch/p054-device-verification/i2p-visit-offline/locale-*`.

With the Nokia set to 200% text, the Saved-list menu check also passed in
both skins and all four languages. The actual popup exposed four focusable,
clickable rows at least 48 dp high; the synthetic record remained after
canceling its delete confirmation and recreating the activity. These are
programmatic checks, not a visual-fit or real TalkBack traversal assessment;
no visit, copy or deletion was performed. Logs and isolated APK hashes are in
`.scratch/p054-device-verification/saved-confirm/large/`.

An additional Nokia offline Viewer lifecycle check passed in both skins using
a local synthetic snapshot. Its native link confirmation closed when Viewer
was stopped and did not reopen after recreation; the committed snapshot was
retained in a new scriptless renderer. The link was not opened. This is scoped
to English at 115% text, not online or full accessibility coverage. Evidence
is in `.scratch/p054-device-verification/viewer-lifecycle/link/`, including
the initial test-assumption failures.

Offline Nokia keyboard checks used injected keys in English at 115% text. In
both skins, Visit’s URL, Direct, Tor and Open controls received focus through
Tab or arrow keys; Settings’ four privacy switches, Sharing Servers, Trusted
Names and four language rows received Tab focus. The Saved item menu opened
with Enter after its overflow control was focused, and Tab reached all four
menu rows in both skins at the phone’s 200% setting. These checks did not
activate online actions or change the tested settings; they are not a full
keyboard or TalkBack audit. Logs are in `.scratch/p054-device-verification/`
under `visit-offline/keyboard/`, `visit-offline/settings-keyboard/` and
`saved-confirm/keyboard/`.

Offline archive-child grant checks on the Nokia passed in both skins: single
use, tampering, revocation, controlled expiry, capacity, changed child intent
and revoked child entry were exercised without I2P preparation or a request.
This does not cover actual online children or all owner lifecycle states; see
`.scratch/p054-device-verification/viewer-lifecycle/child/`.

At 200% text, the Nokia local-snapshot link confirmation check passed in both
skins and all four languages: the exact synthetic destination was shown, both
actions had fully visible bounds of at least 48 dp, and Cancel retained the
snapshot across recreation. This used programmatic actions, not real TalkBack
or an online link. Logs are in `viewer-lifecycle/link-large/` under the
P-054 device-verification scratch directory.

**Open offline verification blocker (Nokia G60, landscape, 200% text):** the
Saved item popup opens below a low-positioned anchor, leaving a scroll viewport
shorter than one action in both skins. At density 2.5, Clear exposes at most
118 px of a 153 px row and Zorro 89 px of a 150 px row; requesting each row
into view cannot show it completely. All four actions remain present. The
portrait 200% check passed, so this finding is scoped to the measured landscape
state and anchor position. Exact bounds, failed reachability check and
non-destructive scope probe are retained under
`.scratch/p054-device-verification/keyboard-200/landscape/saved-list-*`.
Responsive popup placement/sizing and retesting are required before this
state can be accepted; no product fix has been made.

Follow-up, 2026-10-30: the Saved actions now use a bounded dialog positioned
below or above the anchor when it fits, and centered with a scrollable viewport
when neither side fits. The previous clipping report above remains historical.
Nokia checks at 200% passed for portrait and landscape, both skins and four
languages, including full action bounds and Delete/Cancel; landscape keyboard
traversal, rebind/background dismissal, and protected/unprotected screenshot
behavior (including live preference changes) also passed. A synthetic 350%
centered-anchor stress case reached all rows by scrolling in both skins; it is
not evidence of a naturally occurring layout. Logs and APK hashes are under
`.scratch/p054-device-verification/keyboard-200/` and `landscape/`, using
`saved-final-*`, `saved-secure-lifecycle-retry-*`, and `saved-capped-350-*`.
The prior popup exposed content when screen protection was enabled; the dialog
uses the existing screen-capture policy before showing. The bounded fix awaits
its fresh independent review; TalkBack and remaining P-054 acceptance are open.
C01 remains deferred and no network testing was performed in these checks.

The fresh independent Astra/high review of this bounded Saved change returned
**APPROVE**, finding no actionable regression. It checked the source, placement,
secure-window and lifecycle evidence, and the existing action dispatch. It does
not establish installed TalkBack speech, all-window/device behavior, or full
P-054 approval. The final ordinary offline host run passed 1,294 JVM tests,
`lintDebug`, and `assembleDebug` (`saved-popup-final-ordinary-host.log`).
Review run `/root/saved_dialog_final_review` used `gpt-6-astra` high, fresh
context, against base `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c` and the
uncommitted bounded change. Reviewed SHA-256 identities: adapter
`1ab23937bc982f20de869993a3fa6b709b2ca556f4ccaf5ef7a0f6b7739b621a`,
activity `f57f3a9f27d711050f2d48ee9ad0d82d835eab08956cd09be411855490b248a5`,
placement `af20faccfa064f12e2c2b87fbe01b1bc32c7298d366afd5b61a8f01410f8f857`,
responsive device test `3d9f0e909d2d4f034bb2d8009466ec49480f54a29d1ce820fe07a99444a20c73`,
protection device test `6ca1dd489724b32bb2dc2c040c601e6c055d1a6162ea598c10b8baa93f615693`,
and placement unit test `d7db8eb2a717d1912ada592e975e523e818504a89e5d33a6da775b5478f4d52f`.
There were no actionable findings; remaining coverage limits are stated above.

Library responsive follow-up, 2026-10-31: at 320×640 and 200% text,
Clear's pinned decisions left a 74 dp list viewport while the Spanish Add
selection button was 113 dp tall. The layout now moves decisions into the
scrolling content when the measured viewport cannot accommodate its controls,
without rebuilding the draft or reducing text size. Add, Preview and Discard
use short localized visible labels with their original full accessibility
names. Inline actions are rebuilt when their row is rebound, so recycling does
not erase their labels. Rebinding a Raw row reattaches its original renderer
only when it owns the same page; the local failure or limit status remains
visible, and no new renderer or retry is started. No product SPEC was edited.

Offline API36 compact and wide 200% checks exercised both skins, four locales,
selection/preview, warning, local provider failures, inline action recycling,
actual IME open/close and a synthetic zero-height viewport. The local Raw
fixture exercised actual row rebinding, displayed pixels, recreation and
Keep/Delete; the diagnostic overlay disables backup, so its adapted assertion
is not production-backup evidence. API30 local transition and Raw recreation
checks also passed. Controlled error/limit callbacks reproduced the prior Raw
status loss, then the checked-in regression passed for both skins with Keep and
Send disabled. Evidence is under `.scratch/p054-offline-emulator/`, including
`library-responsive-passing-results`, `library-transition-final-results`,
`library-transition-api30-results`, `library-checked-fixture-results` and
`library-failure-checked-results`; the candidate runner logs are
`local-test-q5vNn5kl`, `local-test-WVAuOg5R`, `local-test-4ukf1ZVx`,
`local-test-JVZODHoO` and `local-test-9gghimpf`. Earlier failure evidence is
retained. The emulator itself logged a failed automatic update check at startup;
the app and test APKs had no INTERNET permission, and no network test was run.

Fresh independent review `/root/library_responsive_final2_review`, model
`gpt-6-astra` high, returned **APPROVE** for this bounded change after the
prior review's Raw failure-status REWORK was verified and corrected. Reviewed
source SHA-256: `PrivateLibraryActivity.java`
`8b689e1998130ddb5cb27b3a44915cc65554d7b296c8fd2872bc1e7d0b8143d4`,
`RawPageRenderer.java`
`9cbd196eed8c4293216cb32179a39c5835f94ef8aa5ce5782218a80697f21256`,
`PrivateLibraryDeviceTest.java`
`b501c8bd3083cb4bd29d2c43dee7db8ec90706f10e006af6ff599b20c92bc3bc`.
The review noted that the `9gghimpf` run lacks an independently sealed pre-run
source/APK digest. This bounded approval does not establish full P-054, device
or installed TalkBack coverage. C01 remains deferred.

A subsequent API30 compact/200% check found Clear's Russian choice card was
309 dp high in a 252 dp viewport, even after moving the pinned decisions. The
Russian title and explanation were shortened without reducing text size; the
card then measured 205 dp and was wholly visible. The corrected API30 focused
selection check passed both skins/four locales; the combined selection, local
Raw and controlled error/limit checks passed 2/2. Evidence: candidate runners
`local-test-S3Xthvun`, `local-test-rHT8vsj8`, `local-test-ZLxT37mm`; root
scratch `library-api30-choice-diag.log`, `library-api30-choice-short.log` and
`library-api30-combined-final/`. The diagnostic Raw test's backup assertion is
adapted only for its no-backup overlay, not production backup verification.

Fresh independent review `/root/library_responsive_final3_review`,
`gpt-6-astra` high, returned **APPROVE** for the final bounded Library change,
including the Russian wording. The final Russian resource SHA-256 identities
are `67ab64234d33a8418a158015e1315e62e34fadc945e5769c360028aede153df0`
(`library_strings.xml`) and
`bfa43e483762e4ad6e0e0026b6037de0661ecb5629a1b460f8b7950bc2e36cd8`;
the second resource's exact current digest is recorded in
`library-api30-final-hashes.sha256`. The reviewer noted no independently sealed
pre-run source/APK manifest. Full P-054 review, broader offline/manual
accessibility and C01 remain open.

Additional offline coverage: the API30 and API36 disposable guests passed a synthetic
PROCESS_TEXT clipboard check in both skins and four locales. Valid input removed
query parameters and retained its fragment; invalid input left a synthetic
sentinel unchanged, the router finished, and an interception guard saw no
editor or Viewer launch. This did not touch the user's clipboard and does not
verify toast presentation or other SDKs. Evidence is in
`.scratch/p054-offline-emulator/clipboard-api{30,36}-results/` and candidate
`local-test-Zl1W4wgt` and `local-test-X1gaz9SE` runner logs.

Retrospective implementation analysis: the pre-change 560 dp height rule did
not account for the actual height of large-text decisions; the 200% Spanish
control was taller than the remaining list viewport. The implemented response
measures available content and actionable controls, transferring decisions into
the existing scrolling presentation only when needed. The alternative of
shrinking text or targets was rejected; shortening clear wording and retaining
accessible names reduces clutter without replacing the responsive fallback.
The key risks were lost editor state, stale posted transitions, recycled action
labels and Raw renderer ownership. The checks and independent reviews above
address those within their recorded cells; installed TalkBack and additional
layouts remain open. This analysis was recorded after implementation rather
than before it, a deviation from the repository's ticket workflow.
The same clipboard probe additionally passed known-site duplicate and
fragment-query fixtures on API30/36 in both skins/four locales. The known-site
default keeps its first matching occurrence; an initial test expectation that
both were kept was corrected, with the failed result retained. Manual selection
of duplicate occurrences is a separate capability and is not tested by this
silent-router check. Evidence: `clipboard-api30-extended-corrected.log`,
`clipboard-api36-extended.log`, and candidate runners `local-test-aOiMhXcG`
and `local-test-dRFotFFq`.

### Offline Viewer local recovery interruption — 2026-10-31

A retained local snapshot could remain visibly blank when its recovery load was
interrupted while the Tor preference was enabled. Controlled API36 evidence
showed a blank page in Zorro; Clear failed the same title and recovery-state
check on API30/36. The no-Tor comparison and an interruption after the page had
loaded passed. The child delay and fast timing were controlled; their frequency
in ordinary use is not established. No route or network was started.

The bounded fix preserves the online pause/route rules while allowing the
scriptless, network-blocked imported snapshot to finish loading, and retries an
interrupted local-reader request only for the same retained snapshot. API30/36
focused recovery checks passed both skins while the WebView was loading; local
Viewer lifecycle and pending-child pause/recreation controls passed on both
APIs. The earlier forced stopped-reader recreation passed API36 wide/200%.
Host JVM/lint and the offline ordinary clean debug assembly passed. A full
archive-child class run did not pass: the local-broker case failed BROKER_START
before archive-parent creation, with cause unproved; the two unreached no-broker
lifecycle cases were run separately and passed. No claim about proxy-clear or
network behavior follows. Detailed machine-local evidence is in
`.scratch/p054-viewer-pause-fix/` and `.scratch/p054-device-verification/OFFLINE-COVERAGE-MAP.md`.

Fresh independent `/root/viewer_pause_review`, `gpt-6-astra` high, reviewed the
bounded WebActivity and ArchiveI2pChildDeviceTest changes against base
`ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`: **APPROVE** with no blocking
findings. Reviewed diff SHA-256 values were
`fbe273a77c8d62c552714a5a484568f1259db4f89ca7ff9ae5cc3c448f4d61d1` and
`5827bf30a2d1448a48a457f526b1b233d9311d09dfe4f1498b200482cde78f7e`.
The reviewer recommended a deterministic pending-reader timing gate as an
optional follow-up; current evidence observes the pending-reader sequence but
does not guarantee that every future run exercises it. This is a bounded fix
approval, not full P-054 acceptance. Remaining automated coverage, installed
TalkBack and full-candidate review stay open; C01 remains deferred.

### Loaded snapshot presentation and focused review — 2026-10-31

The user approved the compact loaded-snapshot direction: the page is no longer
covered by the import entry; replacement remains available through Open, and
Details provides the full offline notice and link-extraction status. Clear keeps
its short safety summary visible. The user verified the summary and Details and
Links with TalkBack on the Nokia; both skins' dialogs were reported clear.
The loaded Links and Details actions use consistent icon treatment. A compact
Open tooltip and the Links icon after snapshot replacement were corrected after
independent review identified their state-transition defects.

Focused host tests and lint passed, and an isolated no-INTERNET Nokia API34
check passed both skins, light/dark, four locales and 200% text, including
replacement, recreation, picker cancellation, action visibility and measured
Links contrast. API30 exercised the preceding snapshot layout in the same
skin/mode/locale matrix but predates the final tooltip and icon corrections.
The ordinary clean debug assembly and lint passed. The broad responsive host
suite also reported online/I2P/inspector failures; those were not counted as a
pass or resolved by this bounded snapshot review. Evidence is retained under
`.scratch/p054-snapshot-layout-20261031/` and the offline coverage map. No
network testing was performed; C01 remains deferred.

Fresh independent `/root/snapshot_fix_review`, `gpt-6-astra` high, reviewed the
bounded source and test diff SHA-256
`f08fd782b70e472768955d44f0c118f441116872706076d0a08bf1e4be7910d6`:
**APPROVE**, no blocking findings. It confirmed that the API30 evidence predates
the two corrections and judged a repeat unnecessary for this bounded change;
the current correction was tested on API34. Its optional follow-up is updating
the import-entry Javadoc describing the former overlay. This is not a full
P-054 review or acceptance.

### Responsive Viewer follow-up — 2026-10-31

The reported broad host failures were investigated by distinct cause. The old
Run/Spanish Drop assertions and a rigid one-row threshold reflected superseded
wording or failed to account for a word that would not fit. They are now checked
against the current localized labels, full spoken action descriptions, and actual
word fit. The compact Zorro I2P card can place its repeated status below the fold;
the test now verifies the identical status in its visible fixed header and keeps
scroll-reachability checks for the card.

A real notice-scroller issue let snapping shrink its window below the stated
minimum; it now considers complete nested rows and retains the minimum when no
suitable boundary fits. A separate confirmed issue was that reparenting the
forms Help control discarded its original 48dp target; both skins retain a
48×48dp target. At large text the I2P time warning precedes the card header;
the complete warning, elapsed text, Load explanation and all controls remain.
At 320×480dp and 200% the warning extends into the fade and is reached fully by
scrolling. No text was shrunk and no network, routing or consent behavior changed.

Host evidence covers eight affected scenes, seven size/text profiles, four
locales, and both skins/modes; all passed across the preserved matrix and the
compact/wide rerun. Seven additional focused host tests passed. Two isolated
no-INTERNET Nokia API34 tests passed, checking actual Android measurement and
production forms/I2P presenters, with explicit skin, locale and 200% view-context
checks. API30 has not exercised this final follow-up. The clean ordinary debug
assembly and lint passed; the checked diagnostic markers were absent from the
ordinary APK. Exact logs, filters, earlier failures and screenshots are retained in
`.scratch/p054-responsive-investigation-20261031/WORKING-NOTES.md`. C01 remains
deferred; no network testing was performed.

Fresh independent `/root/responsive_final_review`, `gpt-6-astra` high, reviewed
bounded diff SHA-256
`25ce1c11ed735e677dc1f97f0dba8999ea9b6bfb5271058d345c9281248f17a5`:
**APPROVE**, no blocking findings. Its two valid device-fixture findings were
corrected: the test's global font-scale assumption and its default-theme overlay.
This is a bounded approval; full P-054 acceptance and its broader API30/current,
interaction, TalkBack and network gates are not established by these checks.

### Offline completion pass — 2026-10-31

The current-source Viewer dialog matrix passed 5 test methods covering 21 dialog
states across four locales, both skins/modes and five profiles, plus the compact
archive confirmation case. JavaScript-choice coverage passed 17 methods and
Console Copy host coverage passed 6 methods. These are host composition/contract
results, not proof of live network/route behavior.

A guest-only console clipboard probe then passed on actual disposable API30 and
API36 guests, both skins and all four verified Activity locales. The real console
Copy binding handed over exactly the displayed synthetic rows, including embedded
newline and Unicode. API36 included the sensitive hint; empty, oversized and
closed-dialog stale actions preserved a synthetic clipboard sentinel. No phone
clipboard or network operation was used. Initial fixture-only intent/opt-in setup
failures are retained separately; neither reached clipboard access. The final
probe is ignored local verification material, not a production capability change.

After retiring both guests and cleaning the test overlay, all 1,294 ordinary JVM
tests passed with zero failures/errors/skips. Debug and unsigned release assembly
and debug lint passed. The debug/release DEX scans found none of 116 supplied
scratch/test class markers, and checked test manifest markers were absent.
Evidence: `.scratch/p054-offline-completion-20261031/` (logs, exact XML,
probe/APK hashes, runner resources, and remaining checklist). No new product code
was changed by this pass. Current source/evidence still needs the final P-054
independent review and reviewed integration; any required unverified owner/manual
or network-dependent gate remains explicit. C01 stays deferred, and no network
testing was performed.

### Final activity review: approved Home clarification

During the final independent Home review, U-3.4's direct-editor wording conflicted
with the selected B Clean landing and current implementation. The user explicitly
approved the proposed clarification: B opens its Clean landing and the explicit
Clean action enters the editor; Clean/Saved/Visit/Library navigation stays, and E
opens its task home. U-3.4 was updated accordingly. No production code changed.
The final activity-by-activity Astra/high review evidence is retained in
`.scratch/p054-final-review-20261031/`; findings must be independently verified
before corrections and executable corrections require re-review.

### Final review corrections and resumed verification — 2026-11-01

The initial independent Astra/high sweep has inspected all 20 Activity scopes,
including their connected menus and dialogs. It returned six approvals; the
other scopes require verified corrections or specific evidence. This is not full
P-054 approval. The root verified each reported issue before editing: the claimed
Saved topic-grouping defect was falsified by the existing constructor sort and
retracted, without a product change.

Confirmed corrections cover actual Saved Chip activation, Clear keyboard-focus
visibility, Cleaning Original/span/Undo boundaries, Settings replacement-state
feedback, finite transfer-preview recycling, canonical Library code Copy and
bounded Links content, Viewer action descriptions/export filename ordering,
archive-child captions, and retained Visit locale/default disclosures. Two stale
device-test contracts were corrected separately. No feature was removed, no
unapproved SPEC change was made, and C01 remains deferred.

Current focused host evidence is 56 passing methods in a 57-method run, followed
by a passing rerun of the one failed Saved method after repairing its obsolete
layout expectation. At 200% the supported reading-measure fallback replaces the
fixed side column; the repaired test checks actual topic reachability and the
retained transfer command instead of requiring the absent duplicate card. Both
original failures and the corrected result remain recorded. The initial failed
repair assumed a horizontal manager; source inspection established the actual
bounded vertical topic flow, and the successful check follows that owner.

The first focused API30 correction batch passed four of 12 methods (Settings
recreation/completion, wide Cleaning entry/spans, actual Viewer Wait/Run prompts,
and initial export filename). Eight failures remain distinct from those passes.
Root investigation established fixture faults in caller-task clearing, missing
synthetic naming-store lock, retained hidden empty-list adapter, destroyed-Activity
cleanup and an invalid one-scroll-to-end assumption. About window selection and
transfer gesture constraints were narrowed for rerun. I2P warning reachability
still needs measured diagnosis; no production cause is asserted yet.

On resumption, the instrumented diagnostic compiled and lint passed, but its
post-build memory guard stopped the emulator launch (6,111 MiB available versus
6,144 MiB required). No runtime result is claimed for that attempt. Current-API
confirmation, remaining focused native checks, the required final manual
TalkBack cases, final ordinary artifact checks and evidence reconciliation remain
open. Independent correction reports retain their actual BLOCKED/REWORK verdicts;
source fixes and host passes do not override missing runtime evidence.

Exact reports, source/diff identities, root repros, failed and passing XML,
diagnostic APK hashes and runner logs are retained under
`.scratch/p054-final-review-20261031/`. The diagnostic has no INTERNET permission
and the runner requires disabled guest radios. No network testing was performed.

The subsequent clean ordinary rebuild on the unchanged 967-file production
snapshot passed all 1,294 JVM tests (zero failures/errors/skips), debug and unsigned
release assembly, and the configured lint task (debug report: zero errors;
existing warnings retained). Scans found none of 423 supplied diagnostic/test
class descriptors in either APK and no checked diagnostic manifest markers.
Exact results and APK hashes: `ordinary-current-results/` under the final-review
evidence root. This closes the ordinary-artifact gate for this snapshot, not the
remaining correction-device/manual or independent acceptance gates. Diagnostic
runs may rebuild the isolated APK afterward; their results remain separate.

#### Measured compact Viewer starvation — 2026-11-01

The isolated API30 diagnostic reached the original failure in Clear/Czech,
320×616dp available window at200%: header261px, primary state controls138px,
and labelled task dock383px leave `viewer_stage`/`viewer_notices` at0×0. The
localized warning then measures at zero width and cannot be scrolled into view.
This confirms a presentation defect, independent of the prior stale assertion.

Cause: measured dock fitting falls from two columns to four vertically stacked
commands when one localized word exceeds half the width. The existing compact
icon row is selected only by an unrelated short-window threshold, missing this
actual measured overflow. Enlarging the viewport/test deadline or shrinking all
text would not repair reachable warning content. Moving primary actions into
content would weaken their pinned availability; a horizontally scrolling toolbar
would hide commands. The focused correction will reuse the existing compact
four-icon row when measured labels would otherwise require one column, retaining
all four original targets/listeners, full localized accessible names and tooltips.
Wider layouts restore original labels and minimum heights. Font sizes, routing,
warning visibility policy, consent and controller ownership remain unchanged.

Verification plan: host reproduce the pinned-dock height with all four locales,
both skins and200%; assert positive stage room with the measured header/state
budget, original48dp targets and full descriptions; verify labels return after
widening. Then rerun the actual no-INTERNET API30 warning/Details/no-start case
and the current API cell. Independent Astra/high correction review remains
required. Exact failing geometry: final-review evidence
`device/api30-notice-diagnostic-settled-results/`.

The next actual API30 batch passed10/13 checks. The width-only dock correction
fixed every Clear warning case but left Zorro/Czech with16px of content space:
198px header +196px primary controls +206px two-row dock. The revised bound must
therefore use the measured vertical budget as well as label width. It reserves
the existing96dp notice minimum, retains the last measured labelled-dock height
to avoid alternating layouts, and restores labels when header/state/width room
returns. The initial Astra correction review also verified a compact-snapshot
regression: direct Save→Open label refitting could undo an already selected dense
icon row. Root reproduced it with the native-font host method; dense policy now
remains authoritative on that path. Other outstanding failures are fixture/read
and post-input observation gates, not established new product defects.


### Final offline automated reconciliation — 2026-11-01

This supersedes the earlier pending automated-correction items above. All 967
production files still match the frozen v4 manifest; this resumed verification
made no application-source or product-contract change. Failed attempts and prior
review verdicts remain retained; they have not been relabelled as clean runs.

The exact-v4 ordinary suite passed 1,294 JVM tests with zero failures/errors/skips.
After the excluded diagnostics, a clean ordinary debug/unsigned-release rebuild
and lint passed. Both final APKs are byte-identical to the full-v4 unit-build
artifacts. DEX scans found none of 434 supplied exact/nested test/diagnostic
markers, and checked diagnostic manifest markers were absent. Normal application
identity/permissions are restored. Evidence is `ordinary-v4-results/` and
`ordinary-v4-final-artifacts-results/` under the final-review evidence root.

Source-matched API30/current native observations now close the focused automated
correction gates, including actual Chip input, full-control keyboard focus,
Settings/Visit replacement state, bounded Library/transfer interactions, debugger
Wait/Run/Drop semantics, filename ordering, and complete warning disclosure.
The final API36 pair passed 2/2, including the full Cleaning touch/Undo flow and
actual 1280dp/200% two-pane transfer. Six independently scoped API30 Cleaning
cases passed 6/6. Other relevant passing methods remain in separately preserved
batches; this is not a claim of one all-project clean device run.

The final API30 runner exits1 solely for its raw font-key cleanup check: before
`null`, observed after deletion `1.0`. Its six app cases all pass, the read-only
owned guest stopped, and there was no OOM. This operational FAIL remains recorded;
no guard was weakened. The earlier equivalent retry qualification is retained too.

Independent fresh-context Astra (`gpt-6-astra`), high-effort evidence follow-ups
record bounded APPROVE for Saved, Editor, Settings, Transfer, Library, shared
Viewer, Sharing, Visit and archive child. Run IDs are respectively
`/root/saved_evidence_closure`, `/root/editor_evidence_closure`,
`/root/settings_evidence_closure`, `/root/transfer_evidence_closure`,
`/root/library_evidence_closure`, `/root/viewer_evidence_closure`,
`/root/sharing_evidence_closure`, `/root/visit_evidence_closure` and
`/root/archive_child_evidence_closure`. The shared v4 dock has APPROVE from
`/root/dock_starvation_review`. Shared-owner approval closes the explicit-entry
Save and I2P warning findings without fabricating new Activity verdicts.
`/root/cleaning_evidence_closure` accepts the automated Cleaning gates and final
ordinary restoration; its overall BLOCKED verdict now concerns only the original
manual TalkBack traversal. Trusted names/About likewise retain their accepted
automated gates and representative manual requirements.

Remaining acceptance: installed TalkBack on both skins for Cleaning's initially
unrealized later occurrence -> Why/facts/toggle/return, trusted-name selected
mapping/full identity/review/Cancel, and representative About licence
header/body/exit. Full P-054 acceptance and local integration are not claimed
before these manual gates. C01 remains deferred; no network testing occurred.

The C4/source checks explicitly dismiss IME while retaining field focus, and the
wide checks assert an actual wide Activity composition. They do not claim the
640x320dp/200% IME-open stress cell passed: it exposed a 36dp scroll body for a 53dp
Check target. Previous Nokia keyboard/selection checks retain their exact scope;
no universal first-frame-fit or AAA/all-device certification is added. Runtime
profile/source-locator/input-fixture failures and their corrections are recorded
in the evidence and reusable pitfalls notes, without changing either design or
removing features.

Exact source archives, XML, APK digests, source/marker inventories, actual reviews
and root dispositions: `.scratch/p054-final-review-20261031/verification-summary.txt`,
`automated-evidence-index.json`, `findings.json`, and the per-Activity
`corrections/*/evidence-followup.md` files. The v3/v4 shared-dock history remains
in `dock-starvation-review/`. The reusable mistakes record is
`.scratch/ui-ux-pitfalls-for-zcat.txt`.
