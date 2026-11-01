# P-054 reassessment after rounds 7, 8 and 9 — 2026-10-23 (Claude Code Sonnet 5.5 medium implementer, before round 10)

Required by [the workflow](../../../process/workflow.md) ("Reassess after repeated failure"): rounds 7, 8 and 9 were three consecutive
substantive REWORK cycles after [round6-reassessment](round6-reassessment.md) (B/E 8.3/8.1, 8.3/8.2, 8.3/8.3, all REWORK; verbatim
[opus-round7](opus-round7.md), [opus-round8](opus-round8.md), [opus-round9](opus-round9.md)). This is a change in reasoning, not a review or
pre-review agent. Host/read-only analysis: no build, render, runtime, emulator, phone or ADB ran for it. No SPEC, app, test, resource or
original-reference file was edited. No score is claimed.

## 1. Original problem, acceptance, diagnosis and approach (restated)

Deliver faithful B Clear (default, System) and selectable E Zorro (default Dark/Midnight, Light Parchment), independent remembered
System/Light/Dark modes, safe pinned/deferred activation, with **every** app feature and **every** selected-design feature preserved.
Acceptance: fresh independent whole-batch design score B >= 8.4 / E >= 8.3, with whole-batch feature/fidelity faithfulness, meaningful host
checks, then separately authorized runtime, Astra/high review and integration. Round-3 diagnosis: palette-only adaptation; round-6 diagnosis:
state-to-viewport allocation and fixture honesty. Approach since round 7: explicit template-shaped compositions bound to the unchanged shared
owners, full-scene host bindings from production builders, first-frame assertions. Budget: cap 11; rounds 10 and 11 remain; stop on a
supported pass; no threshold leniency.

## 2. Evidence across rounds 7–9, and the verification of the "converging" assumption

| Round | B / E | Class of what remained | Fixed in the next round |
| --- | --- | --- | --- |
| 7 | 8.3 / 8.1 | loaded-page at large text, I2P state order, E large-text variant, JS-choice fixture | H2–H6; H1 pending a human decision |
| 8 | 8.3 / 8.2 | large-text page area (J1), inspector commands/sections (J2), B hierarchy/disabled/nav/rail (J3–J6, J8) | J1–J6, J8 (confirmed by Opus9); J7 stays a measured limit |
| 9 | 8.3 / 8.3 | **K1** B/E disabled-action rule applied to one control, **K2** B large-text Settings template, **K3** E craft at 200%, K4 minor, missing dialog/overflow evidence | pending |

What the evidence supports:

- **Genuine convergence of a class.** The state-to-layout class (round 3–8: clipped notices, page squeezed, inspector confined, command order)
  is now closed on the host: J1/J2 are confirmed corrected and the approved compact warning/pill are faithful. No finding in rounds 8–9
  touches a route, consent, lease, reader, worker, storage, clock or retirement owner (Opus9 §3D; my own read of the round-9 diff agrees: order,
  weights, padding, text, descriptions, styles, `ShareScrollView` measurement only). The architecture, ids and listeners need no change.
- **No convergence of the number for B.** B has been **8.3 for three consecutive rounds** against an 8.4 floor; only E moved (8.1→8.3). Opus9
  itself says B is "held back by newly inspected misses of B's own rules". A claim that "the approach is converging" is therefore true for the
  composition class and **unproven for B's score**; I do not adopt it as a forecast of a pass in rounds 10–11.
- **The new finding class is different, and it is recurring.** K1/K2/K3 are not allocation errors; they are *a design-system rule applied at one
  site but not everywhere* (B `Btn.Disabled` used in `I2pVisitPresentation` only; B large-text Settings arrangement listed in `DESIGN.md` but
  never implemented; E hyphenation/hanging indent added to the viewer and inspector but not to Settings headings or the Direct check lines;
  the dense lead lacks the hyphenation that the dock and inspector received). The same shape produced J3 (B hierarchy only on one screen), J6, and
  J8 (a style inheritance defect found on one button, the same style affecting three more).
- **Each round has also widened the reviewer's inspected surface** (roughly 30 frames in round 8, about 50 in round 9, and still no console,
  save-dialog, archive-child, Saved-overflow, Select/Post/opaque, Receive-setup, About/Guide or most mode×locale evidence). The defects found are
  those the previous round never put in front of a reviewer. This predicts that rounds 10/11 will surface further rule-coverage misses unless the
  rule coverage is checked systematically *before* the review, not discovered from images one group at a time.

Assumptions that no longer hold or remain unproven:

1. *"Fix the findings listed and the batch passes."* Disproved by R8→R9 for B: all eight J-findings were fixed and B did not move because a new
   class of finding appeared in groups I (and the previous reviewer) had not examined. My round-9 image set (listed in
   [sonnet-round9 §4](sonnet-round9.md)) explicitly excluded the groups where K1/K2 live, and I noted the Clear Settings narrow-text column as
   "observed and not changed" instead of checking it against the B template. That was a judgement error, not a missing capability.
2. *"A per-screen visual pass finds design-rule violations."* Unproven and costly: it depends on which screens happen to be opened.
3. *"Counts and geometry assertions are fidelity."* Still false for craft items (hyphenless breaks, hanging indent, empty containers).
4. *Forms-notice placement as an open decision.* Resolved by Opus9 §3B: consistent with SPEC B-3 and both templates; no new amendment. Not
   reopened. The residual runtime gate (nested notices scroller beside a WebView) is runtime-only.

## 3. Cause traced across component boundaries

No ownership, lock, lifecycle or control-flow mistake lies behind K1–K4 (checked: the disabled buttons are enabled/disabled by
`PrivateLibraryActivity` lines ~380–383, 541, 593, 665, 677–678 from the session state — the state owner is correct and unchanged; the
presentation never needed to own it). The defect is at the **skin-token boundary**: skin identity is applied by per-site calls (e.g. the
I2P Load) rather than by a rule that every site with the same semantic role consumes. Corollary risk that I must design for: `setEnabled` is
dynamic (Raw Keep/Send flip when `rawReady` changes, line 677–678), so a one-time, per-site paint would show a stale disabled look after the
state becomes enabled. Any fix has to follow the enabled flag in both directions.

## 4. Alternatives

| Option | Verdict |
| --- | --- |
| A. Patch K1–K4 individually and resubmit (the round-4…9 pattern) | Rejected as the sole approach: it fixes what was named and leaves the same rule unaudited in the next unopened group; B has not moved in three rounds. |
| B. **Rule-level correction plus a systematic rule audit before submission** (chosen) | Apply each named rule through a shared skin helper or style so every semantic site consumes it; enumerate the B and E `DESIGN.md` component/large-text/disabled/hyphenation/empty-state rules and check each against all screens by source search and host assertions; open the unviewed groups myself. Does not change owners. |
| C. Revert to earlier composition or restructure viewer/settings | Rejected: closed class, would lose confirmed fixes (J1–J6, J8). |
| D. Ask the human to relax the floors or stop | Not mine to decide; no new incompatibility exists. Recorded as the only exit if rounds 10–11 do not support a pass. |
| E. Shrink type or compact the forms notice to gain score | Rejected (round-9 and SPEC-bound; the compaction approval excludes forms). |

## 5. Revised ordered plan (round 10; presentation-only, ids/listeners/visibility rules/owners untouched)

Written before any edit. Order is by score impact, then risk.

1. **Rule audit first (read-only, no edits).** Build a table "design rule → every site" for: disabled action (both skins), large-text
   arrangements (B: Settings icon tiles dropped, nav, combined pill; E equivalents), hyphenation of long localized headings/leads,
   hanging indent for icon+text lines, empty-container handling, button-hierarchy per DESIGN, copy-vs-template for Settings descriptions.
   Search source and layouts for every site; the table is recorded in the round-10 handoff, including sites found and *not* changed.
2. **K1 disabled actions.** A single `final` all-static presentation helper (existing utility style) that, given a button, its enabled flag, skin
   and a state icon (hourglass = later, lock = unavailable), applies: Clear — the existing `b_disabled_*` colours, 2dp `b_disabled_outline`
   stroke, state icon; Zorro — `e_bg_button_disabled` dashed outline, `e_disabled_text`, hourglass/lock. It restores the original
   background/stroke/icon/text colour when enabled and is re-applied next to every existing `setEnabled` in the reason-bearing sites (Library Keep,
   Send live, Links, Receive later, Raw Keep/Send, Send setup), including the `rawReady` flip. `I2pVisitPresentation` is refactored to use the same helper
   (behaviour identical). Pure move/paint: no listener, id or enabled-expression changes. Prev/next/move buttons (no reason) keep the platform
   disabled look unless the audit shows the rule applies; decision recorded.
3. **K2 B large-text Settings.** At fontScale >= 1.5 hide the decorative leading icon tiles in Clear's Settings rows (verify during the audit that they are
   non-interactive and `importantForAccessibility` is no) and keep titles, descriptions, switches, Details links and their semantics.
4. **K3 E craft.** Hyphenation on Zorro section headings (Settings), hanging indent for Direct check lines (icon + text in a row, not a wrapped
   compound drawable), hide the empty bordered list container in Names when empty (visibility only; text "Žádné" and all actions kept; verified not a
   data owner), restore Drop's ✕ icon at 200%, plus the dense-lead hyphenation for both skins (J7 residual). 
5. **K4.** JS-choice title weight (B); B lead break strategy at large text; the Settings JS description: add the E-template sentence ("Tor … ask first, off
   recommended") only for **routes whose behaviour is verified in code/AGENTS** (Tor viewers require the informed choice; I2P wording to be verified
   in `I2pVisit*`/ticket before writing — if unverified, Tor-only wording, recorded). Strings in all four locales. B inspector chips (vs. stacked
   segments) is recorded as an accepted deviation (whole labels and check retained) unless the audit finds a cheap faithful wrap.
6. **Evidence for unviewed groups, from production builders (not mirrored dialogs).** Frozen frames, both skins × modes and 200% where renderable, for
   the console pane, save dialog, archive-child Links confirmation/launch, Select/Post/opaque, live offer, Receive setup, chooser, About/Guide, and
   dense/Library; the Saved overflow PopupMenu is not host-renderable — it gets a source-anchored composition (menu resource, item count/labels and
   style), stated as such. I open every one myself and record what was inspected and what was not.
7. **Tests (host only).** Library/Send/Raw assertions that each reason-bearing disabled button has the skin boundary and icon, and that enabled →
   disabled → enabled restores the original look; Settings 1.5/2.0 assertion that icon tiles are hidden and text width >= 70% of the row in ru/cs;
   hyphenation/hanging-indent assertions for the named strings; Names empty-container assertion; existing assertions kept. 
8. **Chain.** Focused scene/core/library/settings host tests → resource → ordinary JVM → debug → release → lint → androidTest packaging, sequential
   with the same resource-bounded host settings; fresh source manifest/digest, DEX diagnostic-string check, `git diff --check`. Record failures
   as they occur; no deletion of earlier evidence (the early `round8-scene*.log` loss stays recorded as lost).

## 6. Remaining scope, limits and decisions

- **New human decisions: none.** The only new copy (K4) is a presentation string consistent with existing behaviour, not SPEC content; if the audit
  finds a *genuine incompatibility* (e.g., a template feature that requires a product-behaviour change) it will be reported before being decided.
  The forms notice remains uncompacted; no SPEC content is edited.
- **Not established by any host result:** runtime, Activity/lifecycle, TalkBack speech, insets, nested scroller behaviour, PopupMenu rendering, native/DAO/route states,
  real WebView content (host page area is blank, so page % is geometry), Astra/high review, integration.
- **Honest risk:** B is at 8.3 for three rounds with fidelity 8.1; two rounds remain. The plan is designed to find and correct the *class* of
  remaining findings, but it cannot promise a pass. If round 10 still fails for B, the reassessment record will say so and leave the decision about
  round 11 versus stopping to the human.
- **Preserved:** all source, review reports, round-9 final artifacts (digest `5c5077fd…bffb`, 1133 files), failed iterations, frozen frames and logs; no
  cleanup, no Git mutation. `.scratch/P-054-layout-rounds/` evidence is unchanged.

## 7. Validation targeted at the causes (not breadth)

(a) the rule-audit table (every site listed); (b) enabled-flag round-trip tests for the paint helper; (c) before/after frozen frames of exactly
the K1/K2/K3 groups plus the previously unopened dialog/Library groups; (d) a rerun of the existing 41 focused tests, 4 resource tests and 1260 ordinary
JVM tests to show no regression of J1–J6/J8; (e) DEX exclusion check. No runtime check is claimed.
