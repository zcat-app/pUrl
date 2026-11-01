# P-054 selected presentation inputs

Approved implementation inputs for B Clear cards (default) and E Zorro (optional).
The copied documents/reviews/renders are historical design evidence from round6,
not acceptance of app behavior or runtime evidence. Production builds use only
`app/src/main/res` and never read this folder or the ignored `.scratch/design`.

Current status (2026-10-31): offline phone/emulator verification is authorized and
in progress; C01 is deferred and network testing is excluded. The latest bounded
fixes and their independent review outcomes are recorded in the
[P-054 ticket](../../plan/tickets/P-054-selectable-b-e-skins.md). The implementation
and review-loop descriptions below are historical checkpoints, not current
runtime prohibitions or full acceptance.

- [B design](option-b-clear-cards/DESIGN.md), with representative final light/dark
  renders in `option-b-clear-cards/reference/`.
- [E design](option-e-zorro/DESIGN.md), with final Midnight/Parchment renders in
  `option-e-zorro/reference/`.
- [Shared brief](BRIEF.md), [historical feature inventory](FEATURES.md),
  [historical selection](historical-index.md).
- [Opus round6](reviews/round-6/opus-5.5-high.md),
  [Sonnet round6](reviews/round-6/sonnet-5.5-high.md).
- [Current screen/action/state map](screen-map.md).

## Portable assets

Selected template resources are namespaced `b_*` / `B.*` and `e_*` / `E.*` in
production, including their original vectors, colours, typography and component
styles. Their per-template inventories record that mapping. No executable mock
generator or ignored reference path is a production build input.

B and E use explicit layout variants and shared feature owners. The base layouts
belong to B; `e_` variants supply E's compositions, with skin-resolved dynamic
rows/dialogs/panels. Appearance resources and the common Activity context boundary
pin one effective skin/mode for the existing UI stack. Desired choices persist
through SharedPreferencesUtils and activate at normal final closure; they confer
no feature, route or resource-retirement authority.

## Corrections to final-design findings

The required scope includes complete Receive setup/live confirmation, Request and
Response inspection, full localized privacy warnings, accessible real states and
actions, adaptive compositions and retained original feature ownership. E's Keep
check glyph follows the selected reference; state stamps, action styling, explicit
verbs and accessible names must make state versus action unambiguous. Mock samples
belong only to excluded host fixtures.

Historical host checkpoint: ten screens (Saved, saved-link editor, Import/Export, Settings,
I2P trusted names, About, Guide, Sharing servers, Home, Visit) are host-complete after
independent Opus review; Cleaning, Viewer, Private Library, I2P Visit, Explicit Visit
and Archive online are still in progress (6 of 16 UI Activities; the manifest has 20
Activities including 4 UI-less routers). Host-complete is not runtime, final review or
integration; the presentation notes are in
[ARCHITECTURE](../../ARCHITECTURE.md#selectable-skins-p-054-presentation-notes).

Implementation remains under the user-requested Sonnet/Opus layout gate; see
[actual round reports](layout-rounds/README.md) and
[host evidence and limits](../../verification/P-054/host-progress.md). The rejected
palette/legacy-layout attempt is not acceptance evidence. Large-text reachability,
actual native owners and all required device behavior remain unverified until the
user separately approves runtime testing.
