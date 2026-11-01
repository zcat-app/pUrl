# P-054 reassessment after rounds 4, 5 and 6 — 2026-10-23 (Sonnet 5.5 implementer, before round 7)

Required by [the workflow](../../../process/workflow.md) ("Reassess after repeated failure"): rounds 4, 5 and 6 were three
consecutive substantive REWORK cycles after the round-3 reassessment ([round3-reassessment.md](round3-reassessment.md)). Passing
builds and a different reviewer do not reset the count. This is a change in reasoning, not a pre-review agent. No SPEC content is
edited; no runtime, emulator, phone or ADB work is involved.

## 1. Original problem, acceptance, diagnosis and plan

Deliver faithful B Clear cards (default, System mode) and selectable E Zorro (Dark/Midnight and Light Parchment), independent
remembered per-skin modes, safe pinned/deferred activation, with every app feature and every selected-design feature preserved.
Acceptance: independent design scores B >= 8.4 / E >= 8.3 on the original dimensions, meaningful host checks, then (separately
authorized) runtime, fresh Astra/high review and integration. Plan since round 3: explicit B/E compositions bound to the shared
owners (no forks), an explicit state-to-viewport contract (page / blocked / recovery / I2P scenes), and full-scene host bindings
built from the real presenters so that component-only fixtures cannot hide composition defects.

## 2. Evidence from all rounds

| Round | B / E | What the review found | Class |
| --- | --- | --- | --- |
| 1-3 | 7.0/6.5, 7.3/7.0, 7.7/7.4 | palette-only adaptation, clipped privacy/recovery content, wrapped navigation | composition |
| 4 | 7.9/7.6 | compact nav, inspector, consent, Saved/Library gaps | composition + fixture |
| 5 | 8.0/7.9 | nav wrap, inspector structure, consent, fixture hid the forms notice (F6) | **fixture honesty** |
| 6 | 8.1/8.0 | loaded-page viewer ~40% notices with half-drawn buttons (G1), inspector confined to the page body (G2), bound dialog renders contradict production (G3), E Send density (G4), ru/es strings (G5), non-atomic queue snapshot (G6) | **composition + fixture honesty** |

Gain per cycle is about +0.1 on each skin. Round 5 told the truth about the fixture (F6) and round 6 therefore exposed what
every earlier fixture had hidden. Assumptions that no longer hold:

1. "Reachable by scrolling" is an acceptable proxy for "usable". It is the same wrong assumption the round-3 reassessment
   recorded, and I re-introduced it in the reachability assertions (`ActualViewerSceneHostTest` l.352-358). Reachability and
   first-frame visibility of the primary action are different properties; only the first one matches the templates.
2. A percentage-capped scroller above the page is a sufficient container. It is correct as a safety bound, wrong as the layout:
   the cut falls wherever the percentage ends, i.e. through a button row.
3. Every notice, state panel and the inspector may share one stage. The inspector (`viewer_details_sheet`) is constrained inside
   `viewer_body`, which is whatever is left after the notice cap, so it can never cover the stage the way the templates' sheet or
   side pane do.
4. Mirrored fixture builders are harmless. `ProductionLayoutsTest` still builds `dialog@forms-consent` with a mirrored
   `setMessage`, so the bound renders contradict the production dialog (G3).

## 3. Causes traced across the component boundary

- **State -> layout.** `WebActivity.updateTorPanel` / `updateNativeFormsNotice` show the *full* legacy notices whenever their
  existing visibility rules hold (Tor/I2P DNS paragraph: `isTorEnabled && !isImport && entryAdmitted`; forms card: not import and
  scripts off). Those rules are correct and must not move. The viewer layout then places two full-height cards, three pills, and
  for E the masthead status band inside one 40% scroller. The skin adaptation changed the *chrome* of these notices but never their
  *information density*, which the templates reduce (one/two-line DNS banner, one-band forms notice, status in the fixed header).
- **Layout -> overlay.** The inspector was treated as part of the stage rather than an overlay owned by the root; the first-frame
  shows only its first row on phones and the lower half on wide.
- **Fixture -> evidence.** Fixtures that mirror builders (G3), set visibility independently (round 3) or run on an undrawable
  WebView hide or distort these. Counting 1,000+ frames does not substitute for asserting the first-frame facts.
- No ownership, lock, lifecycle or control-flow mistake lies behind these: route/consent/lease/reader/worker/charge/clock
  authorities were never touched by the failing items; all of G1-G7 are presentation-allocation or evidence defects.

## 4. Alternatives

| Option | Verdict |
| --- | --- |
| A. Keep patching spacing/typography inside the 40% scroller | Rejected: this is rounds 4-6; it cannot fix the cut through a button row or the confined inspector. |
| B. Replace the viewer composition with template shapes: fixed compact notice strip + page + root-level overlays, with first-frame assertions | **Chosen.** Matches both templates and keeps all ids, listeners and visibility rules. |
| C. Hide the DNS/forms notices behind details | Rejected: SPEC B-3 requires a visible limitation notice with an adjacent Enable JavaScript option; "complete localized warnings" (amended item 7) and the P-053 notice contract require explicit DNS/VPN wording. |
| D. Revert to the legacy single-page layout | Rejected: loses justified work and the approved skins. |
| E. Rewrite the viewer into Fragments/ViewModels | Rejected: outside conventions, unrelated to the cause. |

### DNS warning: requirement and a decision I do not take silently
Requirement text: SPEC B-3 ("visible accurate limitation notice", adjacent Enable JavaScript), amended item 7 ("complete localized
warnings"), P-053 item 4 / checked item ("visible Tor/I2P warnings explain the measured system-resolver hint path and unverified
session/VPN protection"; "make the existing notice explicit about DNS hints outside that selected route, scripts-off exposure and
the unverified external-VPN protection"). Template evidence: B `DESIGN.md` l.106/302 and E l.95/265 show a short phone form with the
full text behind a chevron, and B explicitly flags that progressive disclosure as something for reviewers to check; no recorded
human decision accepts it. A first-sentence-only persistent banner would keep the DNS fact but move the external-VPN and Safe
Browsing sentences behind a tap, which is weaker than today's permanently drawn paragraph.

**Round 7 choice (non-weakening, reversible):** keep the *complete existing string* always drawn and tied to the existing
visibility rule, but as a compact tinted band (small icon, 12sp, tight padding, no card chrome), placed *after* the forms notice
so the primary actions are never the item cut by the cap. No string is shortened. If the first-frame budget at 200% and 320x480@200%
still cannot show the full paragraph, that is reported as a limit, with this precise option for the human: allow, in the dense
profile only, a collapsed first-sentence form with an in-place expander whose collapsed content description and expanded text hold
the whole string. I will not implement that without the decision.

## 5. Revised direction and test plan

1. Viewer: compact forms notice (same text, same three controls, one row), compact full-text DNS band, E status band moved to the
   fixed `viewer_top`, a scene-aware cap (larger at fontScale >= 1.3). Add first-frame assertions: forms primary action and
   Enable JavaScript fully inside the visible scroller at phone / 200% / 320x480@200%, both skins, four locales (320x480@200% is
   scoped honestly if the profile cannot).
2. Inspector: re-parent `viewer_details_sheet` to the root `ConstraintLayout` between `viewer_top` and the task bar (ids and listeners
   unchanged); a full-height side pane on wide. Assertion: Step/Drop/Run and the first queue rows are inside the first frame on phone.
3. Evidence: the bound dialog renders use the production builders; one `queue()` snapshot feeds head, count and rows.
4. Remaining items: E Send de-boxing, ru/es/cs "Open via" per-route strings, Details wording, and the cheap G7 items (Saved search
   icon / title / timestamps / consent Cancel).
5. Images inspected by me in all affected groups, including the I2P, Library, live-transfer and Settings/Guide groups Opus6 did not reopen.
6. Host verification as in the round 6 chain, scoped to changes; all earlier packets (round 1-6e, failed round6d) stay distinct.

## 6. Preserved work

All source (round 6e manifest `bd55466661c14bf7206d7f1f6954cd67eb406f59be44ed248046193bd82a05bf`, snapshot
`.scratch/P-054-layout-rounds/round6e-final-source-snapshot.tar.gz`, diff `round6e-final-source.diff`), shared appearance/pinning,
skin resources, `ViewerPresentation`, scene hosts, all prior frozen frames, reports and logs. Nothing is discarded; only the viewer
stage composition and the named fixtures change. Caps: rounds 7-9 are authorized; this document counts as the required stop-and-reassess
for the 4-6 sequence. Post-round-7 outcomes are recorded against this plan.
