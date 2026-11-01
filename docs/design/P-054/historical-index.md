# pURL redesign options (design exploration)

Status: **design-only exploration**, 2026-10-20 → 2026-10-21. Android XML mocks rendered to PNG on
the JVM (Robolectric native graphics). No emulator, no app code, no spec change; nothing in `app/`
was modified. Brief: `BRIEF.md` (goals, zecsite accessibility rules, renderer contract).
Feature inventory every option maps: `FEATURES.md`. Current app reference renders: `current/png/round-0/`.

| Option | Folder | Idea | Primary theme | Screens (final) |
| --- | --- | --- | --- | --- |
| A — Violet refined | option-a-violet-refined (`option-a-violet-refined/DESIGN.md`, original scratch path) | Follows today's pURL: violet identity, Home → task screens, editor "Control panel" | Light | 61 |
| B — Clear cards | option-b-clear-cards (`option-b-clear-cards/DESIGN.md`, original scratch path) | Calm Material 3 cards, cobalt brand, bottom nav (Clean · Saved · Visit · Library), editor as home | Light | 74 |
| C — Route first | option-c-route-first (`option-c-route-first/DESIGN.md`, original scratch path) | Dark "privacy instrument": route (Direct/Tor/I2P) and what is dropped always visible; lime on ink | Dark | 65 |
| D — Comic Ninja | option-d-comic-ninja (`option-d-comic-ninja/DESIGN.md`, original scratch path) | Comic-book look; ninja mascot poses encode severity (tip / limit "!" / stop / serious consent) in real-text speech bubbles | Light "Paper" | 67 |
| E — Zorro | option-e-zorro (`option-e-zorro/DESIGN.md`, original scratch path) | Started as a skin over D, forked at D round 3; masked-hero mascot, gold/crimson/vermilion roles | Dark "Midnight" (+ `png/round-N-light/`) | 83 |

Each option folder: `res/` (the XML design), `DESIGN.md` (concept, IA, capability map, tokens,
accessibility, limits), `contrast-pairs.txt` + `contrast-report.txt` (all pairs pass in every option),
`CHANGES-round-N.md` (finding → change), and `png/round-N/` renders. **Final renders: `png/round-6/`.**

## Render matrix

`phone-light`, `phone-dark` (411×891dp), `phone-font200-<primary>` (200% text),
`compact320-<primary>` (320×640dp, selected screens), `tablet-<primary>` (1280×800dp), and
`overview__phone-*` contact sheets. `_largetext` screens render only at 200% (the app would pick them
at runtime by font scale). Regenerate: `./render.sh optionA <round> [screen-substring]` (lock-serialised,
offline). Limits: software render (no shadows, no animation — indeterminate progress shows as an empty
track), simulated status bar, viewport only, sample data.

## Review loop and scores

Two independent fresh-context reviewers per round — Opus 5.5 (high) and Sonnet 5.5 (high) — scoring
0–10 on visual quality, simplicity/UX, accessibility, adaptive layout, craft and feature completeness.
Target ≥ 9 from both (raised from 8 after round 1). Three rounds, then +2 rounds at the user's request.
Reviews: `reviews/round-N/`; history: `reviews/LOG.md`. Overall (Opus / Sonnet):

| Round | A | B | C | D | E |
| --- | --- | --- | --- | --- | --- |
| 1 | 7.5 / 7.7 | 7.1 / 8.2 | 7.0 / 8.1 | 6.8 / 6.9 | — |
| 2 | 8.5 / 7.7 | 8.4 / 8.4 | 8.4 / 8.1 | 8.2 / 7.6 | 7.7 / 7.6 |
| 3 | 8.0 / 8.4 | 7.6 / 8.7 | 7.7 / 8.4 | 7.3 / 7.9 | 7.2 / 7.9 |
| 4 | — | — | — | — | 8.1 / 8.5 |
| 5 | 7.6 / 8.0 | 8.2 / 8.5 | 8.3 / 8.3 | 7.9 / 8.1 | 7.2 / 8.6 |
| **6 (final)** | **7.8 / 7.7** | **8.4 / 8.4** | **8.2 / 8.0** | **8.3 / 7.9** | **8.1 / 8.3** |

No option reached 9 from both reviewers. From round 3 the reviewers were required to open every extra
state screen at full size, which is why some scores dropped after round 2. **B** is the most consistent
across reviewers and rounds; **C** and **D** follow closely; **E** has the strongest visuals by Sonnet
but splits the reviewers on craft; **A** stays recognisable as today's pURL but scores lowest on
visual modernity and simplicity.

## Open items that need a product decision (not design defects)

- New **Theme** setting (System / Light / Dark) — A, C, D, E add it; B too.
- Removing the Home **Exit** button and collapsing "Our apps" — A, C (and D demotes them).
- B's **Visit** tab (open a link without cleaning) and topic suggestion chips.
- Clipboard: all options now read it only on an explicit Paste/Check action (no automatic preview).
- E: **Zorro is a trademarked character** — legal check or rename before any release (a no-"Z" build option exists).
- Per-visit route override in the editor's Open sheet (E) vs. the app-wide route setting.

## Shared implementation notes (from DESIGN.md files and reviews)

- Kept/Dropped and selected states need `stateDescription` / `setSelected` in code (no XML attribute).
- Large-text layouts need runtime selection by font scale (no resource qualifier).
- URL line-break points are display-only (zero-width breaks); copied/shared text must stay unchanged.
  Very long onion/b32 labels can still break inside the label.
- Not verified: TalkBack, Switch Access, keyboard order, Czech/Russian beyond the `stress_cs` screens (A, B, C).
