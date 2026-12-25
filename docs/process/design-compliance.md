# pURL design compliance engine

This is a reporting tool. Keep the [reviewer brief](design-reviewer.md),
manual checks, historical calibration and existing approvals. The engine
does not authorize a change, close a review round or certify a whole screen.

## Single source of truth and precedence

Exact numeric, geometry and color expectations live once in
[contracts.json](../design/contracts.json) (schema v2). Markdown documents
hold principles, qualitative guidance and decision rationale, referenced by
stable `doc#heading-anchor` links rather than brittle line numbers or
whole-file prose hashes. Token tables forbid indirect `$token:` chains.

Generate a human-readable Markdown summary directly from the catalogue:

    python3 scripts/design_compliance.py --render-reference

Rule and token precedence (highest to lowest):

1. **`exceptions`**: explicit owner-approved overrides with non-empty `scope`
   strictly contained inside the target rule's scope (preventing cross-skin,
   cross-mode or cross-state escape), valid `overrides`, `rationale` and
   `authority`. Partial overrides inherit sibling properties from the full
   effective component expectation during evaluation.
2. **`global.invariants`** (`locked: true`) and **`global.token_floors`**:
   app-wide non-negotiable rules (minimum 48 dp touch target, complete visible
   text, mandatory decision warnings, same-session return restoration). A theme
   rule or theme token cannot weaken a locked invariant or token floor;
   catalogue loading rejects it unless an explicit exception exists.
3. **`themes.<skin>.modes.<mode>`**: appearance-specific tokens and roles
   (e.g. `clear.light`, `zorro.dark`, or any number of themes and modes).
4. **`themes.<skin>`**: skin-level tokens and roles, overriding global defaults.
5. **`global.defaults`** (`global.tokens` and `global.roles`): baseline app
   rules inherited by every theme unless overridden.
6. **`principles`**: Markdown design rules and calibration docs.

Valid skins and modes are declared dynamically in `contracts.json` under
`themes`, not hardcoded in Python, so the same engine scales across multiple
themes and appearances without flat per-screen duplication.

## Runtime UI snapshots (XML and imperative Java)

Use [UiAuditSnapshot.java](../../app/src/androidTest/java/crypto/crab/app/purl/UiAuditSnapshot.java)
in instrumentation tests to capture live settled Views, painted drawables,
resolved text colors/baselines/overflow and enabled-state button selectors into
a single typed JSON format (`"format": "ui-audit-snapshot"`, integer
`"version": 1`). Because it inspects the rendered Android `View` hierarchy at
runtime, it works identically for XML layouts and imperative Java UI without
screen-specific regexes. Persist snapshots directly to files via
`UiAuditSnapshot.writeTo(file)` and `adb pull` the output directory rather than
emitting JSON through `Log.i`, because full-screen `interactiveTree()` captures
can exceed Android's 4 KiB logcat line limit and truncate.

Every snapshot binds `build`, `capture`, `session`, `transition`, `profile`,
`skin`, `mode`, `screen`, `state`, `density`, `fontScale`, `rtl` and `viewport`
on its root object. Sibling snapshots sharing one `capture` ID must report the
same observed `(density, fontScale, widthPx, heightPx, rtl)` display tuple even
when `profiles` is omitted from `inventory.json`. When `profiles` is declared
in `inventory.json`, every component's `profile` must exist in that map.
Component identity keys on `(capture, session, transition, instance, role)` so
one captured control can carry multiple applicable roles (for example
`return_capture`, `action_restore` and `action_paint_restore`) in one combined
packet while still rejecting duplicate or swapped-role observations.

Every emitted node carries an explicit `kind` and is validated **fail-closed**:

- **`measured`**: evaluated strictly from a hashed `UiAuditSnapshot` JSON file
  whose identity and node `kind` match the observation. Hand-typed `values` in
  `observations.json` are **ignored**. Missing required fields, wrong `kind`,
  hidden views or non-snapshot evidence produce `GAP` (or `FAIL` on
  contradiction), never `PASS`.
- **`legacy_log`**: thin read-only fallback for earlier single-line
  `FirstLineAlignment` and `SettingsGeometry` `.raw` logs, reported in its own
  provenance bucket.
- **`manual`**: qualitative, visual-focus or behavioral checks that require
  human/designer review rather than a static snapshot (including `visibleFocus`).
  Reported separately in `provenance_summary` so manual declarations never
  impersonate automated measurements.

Supported fail-closed evaluators for `measured` rules:

- `geometry` (`help_geometry`, `back_geometry`, `delete_action`) — `targetDp`,
  `faceDp`, `glyphDp` (with rounding allowances derived solely from full
  effective catalogue dimensions), `leadingInsetDp`, `titleGapDp`, `gapDp`,
  painted non-transparent `outlined`, `aboveSave`, and ancestor-verified
  `fixedFooter` (walking the live View hierarchy to ensure no scrollable
  ancestor exists).
- `spacing` (`spacing`) — View-measured `firstGapDp`, plus all-row
  `betweenGapsPx`, `horizontalInsetsPx` and `topInsetsPx` across every visible
  laid-out row.
- `first_line_alignment` (`first_line_cue`) — `within2Dp` and `fullyVisible`
  for any visible icon + non-empty `TextView` pair (`firstLineWidthPx > 0`
  required).
- `paint` (`paint`, `speech_bubble`, `header_icon`, `portrait_backdrop`) —
  normalized `#RRGGBB` / `#AARRGGBB` `fill`, `tail`, `ink`, `outline`, `edge`,
  `tint`, `backdrop`, `hasBackdrop`, `rounded`, `outlined`, `targetDp`, plus
  `iconGapDp` (requiring explicit `hasCompoundIcon: true`).
- `speech_padding` (`speech_bubble`) — `minClearStartDp` measured from the
  painted bubble body inner edge (`clearStartPx`, immune to side/top tails and
  rounded corners).
- `interactive` (`interactive`) — visible, unclipped `atLeast48Dp` and
  layout-verified `completeText` across the control and every visible
  descendant `TextView` when the target is a container. Use
  `UiAuditSnapshot.interactiveTree(root)` to walk any Activity or Dialog
  automatically, including `AdapterView` (`ListView`) rows whose clicks are
  owned by `OnItemClickListener` or `choiceMode` rather than `isClickable()`.
- `semantics` — `present` (visible non-zero integer bounds).
- `action_states` (`action_states`) — grouped `saveEnabled`, `visitEnabled`,
  `copyEnabled`, each requiring `shown: true` and positive integer bounds.
- `return_restore` (`action_restore`) — validates all three linked snapshots
  (`initial`, `changed`, `returned`) **before** emitting any linkage pass:
  identical display profile and session, `shown: true` and positive bounds on
  all three phases, structured 4-state selector arrays (`enabled`, `pressed`,
  `focused`, `disabled`), valid colors and integer `strokeWidthPx`, and a real
  visual/interactive state difference in `changed`.

### Measured error icons

Use `UiAuditSnapshot.firstLineCue(...)` with role `first_line_cue` on any screen
(or retain earlier single-line `FirstLineAlignment` `.raw` records under the
read-only `legacy_log` fallback).

### Settings measurements

Use `UiAuditSnapshot.helpGeometry(...)`, `headerBackGeometry(...)` and
`paint(...)` on Browsing/Settings states (or retain earlier `SettingsGeometry`
`.raw` records under the read-only `legacy_log` fallback).

## Trial checks

These proposed roles guide inspection. Each proposed property stays `GAP` with
`proposed_comparison` set to `match`, `mismatch` or `unknown`:

* **error_hierarchy** applies to Nym entry load failures. Compare icon
  alignment, frame, area and emphasis against Search and Automatic, and identify
  the recovery command.
* **viewer_hierarchy** applies to Zorro page failures beside Network details.
  Compare fill, frame, text weight and leading cues with the top status scrolled
  away.
* **dock_height** applies to Clear Cleaning with Visit and Parameters at matched
  scroll position, insets, API and font scale.
* **stacked_feedback** applies to competing field and edit messages within one
  Cleaning task. Check which leads, isolated icon rows, word breaks and first
  visible actions.
* **speech_padding** compares Zorro bubble inset and outline with the approved
  example for that role, orientation and scale.
* **empty_output_actions** applies to Clear edited output confirmed empty,
  comparing Share, Copy and Save emphasis against the populated state and actual
  action contract.

## Running checks

Freeze an expected component inventory before observing a build, then evaluate
the build against hashed snapshots or combined with a designer TSV report:

    python3 scripts/design_compliance.py inventory.json > checklist.json
    python3 scripts/design_compliance.py inventory.json observations.json > compliance.json
    python3 scripts/design_compliance.py inventory.json observations.json --review expected.txt review.tsv > combined.json

Unit tests (no emulator required):

    python3 -B -m unittest discover -s scripts -p 'test_design*.py'

Secondary XML-token sanity check (Zorro Guide XML layouts and dark neutral
speech tokens only; resolves expectations through `effective_expect` so
Guide-scoped exceptions apply, and does not cover imperative Java views or
runtime layout):

    python3 scripts/design-resource-audit.py > /tmp/purl-resources.json

## Migration note for archived v1 replays

Earlier exploratory scripts such as
`.scratch/click-repairs/audits/blind-contracts/replay.py` passed PNG-sampled
palette values in `observations.json`'s `values` map rather than a runtime
`UiAuditSnapshot` JSON file. Under schema v2 those `measured` properties
intentionally report `GAP` until replaced by runtime snapshots so hand-supplied
dictionaries cannot satisfy measured rules.

## Limits

The validator checks schema integrity, anchor existence, precedence locks,
scope containment, token floors, file hashes and raw-pixel/metric recomputation.
It cannot prove that an unlisted screen element is absent, replace whole-screen
visual judgment, or grant owner approval. Contradictions against approved rules
cap the affected review dimension at 9.2; exit `1` means unresolved checks
remain, exit `2` means invalid input, and exit `0` means only the submitted
checks passed. The report also emits `resolution_summary` (`fail`,
`approved_measured_gaps`, `pending_authority_gaps`, `manual_review_gaps`,
`review_problems`) and `approved_measured_unresolved`; pass
`--approved-measured-only` to exit `0` when all approved measured checks and
review checks pass while proposed-authority or missing manual-observation gaps
remain.
