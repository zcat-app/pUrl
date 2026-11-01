<!-- Actual CLI model: claude-opus-5-5; effort: medium; fresh session: 600a27bb-84cc-4e42-a9d0-e128d521b422. -->
# P-054 layout round 2: independent design review (Opus 5.5, medium)

**Verdict: REWORK.** The whole app scores **B 7.3** against its 8.4 threshold and **E 7.0** against 8.3. Home, Clean and Settings now match or nearly match the originals. The viewer, Library/live transfer and I2P visit still fall well short of both templates, and those failures decide the score. This verdict grants no runtime or final implementation approval.

## 1. What I reviewed, and the limits

**Reports:**
- `layout-rounds/sonnet-round2.md` and `sonnet-round2-initial-handoff.md`
- the unchanged `opus-round1.md`
- `root-round2-correction-notes.md` and the layout-rounds `README.md`
- the `.scratch/P-054-layout-rounds/root-opus2-submission.json` index (Gradle logs not opened)

**Source I read:**
- `layout/parameter_layout.xml` (B switch)
- `layout/webview_activity.xml`, all of its structure
- `PurlActivity.java` around l.251–258 (route sheet binding) and l.627–635 (Kept/Dropped binding)
- `I2pVisitActivity.java` l.85 and l.394–408 (`applyNetworkSurface`)
- the dialog builders in `WebActivity.java` (l.1923, 1940, 2078, 2314, 2623)
- the HEAD viewer layout, to confirm the WebView-inside-ScrollView structure is older than this round
- the `layout-w600dp/` directory listing

**Actual-controller renders, viewed at full size:**
- `actual-appearance-renders/`: clear-light-en-0 and en-2 Purl; zorro-light-en-0 and en-1 Purl; clear-light-ru-3 and zorro-dark-ru-3 Purl (320x480 at 200%); zorro-light-en-0 Settings; zorro-light-cs-0 and clear-dark-es-0 Main
- `actual-secondary-renders/`: zorro-light-en-phone AddressBook, plus the `NOT-RENDERED.txt` entry for About
- `actual-library-renders/`: clear-light-en-phone receive-setup and library; zorro-light-en-phone live-offer

**Resource renders, viewed at full size:**
- `appearanceHost/build/renders/`: clear and zorro webview_activity (phone), clear webview_activity (tablet)
- zorro route_sheet, zorro i2p_visit_activity, clear and zorro address_book_activity

**Original references (read-only round 6):**
- B: `clean__phone-light`, `clean__tablet-light`, `browse`, `viewer`, `viewer_js_consent`, `send_receive`, `library`
- E: `clean__phone-light`, `clean__phone-font200-light`, `clean_route`, `settings`, `addressbook`, `viewer`, `i2p_visit`, `send_receive`

**Limits. None of these is excused:**
- **Coverage.** I opened about 30 images out of more than 2,000. I did not individually inspect every dark/wide/locale combination for every secondary screen.
- **Never rendered with bound content:**
  - the bound route sheet: the resource render shows no option selected, an empty default-from-Settings note and an "OK" confirm label
  - the bound viewer states
  - Library Select / Post / Raw / Opaque and the pending Keep/Delete decision
  - send setup, send live and receive opaque
  - archive online-child confirmation, I2P names add/replace/delete confirmations
  - Request and Response inspector populated content
  - the console with entries
  - About as a real Activity: it fails in the host with a Custom Tabs NPE. That is a host limitation: `initChromeTabs` needs a Custom Tabs provider. Nothing shows a production defect, but About is only resource-rendered.
- **Synthetic host states.** The viewer and I2P resource fixtures show every panel at once, including contradictory "Tor: Ready" and "Tor: Blocked". So they show components, not a reachable bound state. The actual Saved render reaches only the database-error state; a populated list appears only in the resource fixture.
- **B switch track.** In the actual Clean renders, the Kept row's B switch is drawn unchecked. Source (`PurlActivity.java:631`) calls `toggle.setChecked(kept)`, so this is probably a Robolectric drawable artifact, but it is not verified.
- **Nothing ran.** No device, ADB, lint, assembly or TalkBack. I ran no Gradle; root reports 35 host tests with 0 failures and 0 errors, which I did not re-run.

## 2. Scores

| Dimension | B Clear (whole app) | E Zorro (whole app) |
|---|---|---|
| Visual quality / modernity | 7.8 | 7.4 |
| Simplicity / UX | 7.1 | 6.9 |
| Accessibility | 7.3 | 7.1 |
| Adaptive layout | 7.5 | 7.0 |
| Craft | 7.1 | 6.8 |
| Feature completeness and fidelity | 6.9 | 6.7 |
| **Overall** | **7.3** | **7.0** |
| Threshold | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Core-only reference subscore (Home, Clean, Settings, not the gate):** B ≈ 8.5 and E ≈ 8.3. This is a real improvement from round 1's 7.0 and 6.5:
- B Clean at phone and wide is nearly a pixel match for `clean__phone-light` and `clean__tablet-light`, including the struck-through Original and the two-pane layout with the rail.
- E Clean at phone matches `clean__phone-light` grammar: Kept stamp with Drop, Dropped stamp with Keep, the "Undo · Reset · Original" toolbar and the dock with "Open via Direct".
- E Settings restores its rules and inline editorial text.
- B Home's field icon no longer overlaps the hint.

The whole-app gate is not met, because the remaining surfaces are recoloured component stacks rather than the designed compositions.

## 3. Findings

### A. Template fidelity (blocking)

1. **The viewer is not the compact viewer of either template (B, E). Blocking.**
   - **Source:** `webview_activity.xml` l.8 and l.42. All panels stack inside one `ScrollView`, and the WebView sits below them in a block with `minHeight=320dp`. The nesting already existed at HEAD, but this round was required to replace it.
   - **What the templates do:** B `viewer` and E `viewer` keep chrome to a header with pills or a status line and a single DNS strip, then give the page the rest of the screen. Consent appears as a modal sheet (B `viewer_js_consent`).
   - **What production shows** (`clear-light-en-phone-webview_activity.png`, `…tablet…`, `zorro-parchment-…`):
     - grey text pills built from glyphs ("✓ Tor: Ready"), not B's tonal icon pills or E's masthead status line
     - an empty card that is probably the progress slot
     - "! Tor: Blocked" as plain text
     - an inline JS/forms panel; the "Review JavaScript choice" dialogs are plain `AlertDialog` builders (`WebActivity.java:2078`, `:1923`), not the designed sheets
   - **E dock regression:**
     - Reload, Save and Network details are outlined pills, while "Advanced" is an unbordered LinearLayout.
     - This replaces E's circular icon dock and is inconsistent within the bar.
     - The label is "Advanced", not the designed "Inspect". B's bar shows the same Advanced and label-colour mismatch.
   - **Wide:** the tablet viewer puts warnings and details beside each other, not page beside details.
   - **Sonnet's own report** confirms the "scroll-of-panels" structure. That is a known deviation, not completeness.
   - **Fix:**
     - Make the page area the primary weighted pane, outside any ScrollView.
     - Move state into the header pills (B) or the masthead status line (E), keeping the single DNS strip.
     - Present JS, forms and onion consent, Network details and Inspect as skin-styled sheets or dialogs with the template's layout. Keep the full localized warning text.
     - Make the task bar uniform per skin: B icon over label; E circle icons with the "Inspect" label and request count.

2. **Library and live transfer are recoloured legacy stacks (B, E). Blocking.**
   - **Library:** `clear-light-en-phone-library.png` against B `library`. Production has:
     - two stacked note cards and a quota sentence
     - full-width outline "Receive live" and "Refresh / retry cleanup" pills
     - kept items as outline pill buttons ("Selected post · #7 · 12345 bytes")
   - B's Library instead has:
     - an icon note with a Limits disclosure
     - a pending-decision card ("Decide: keep or delete") with a Display action
     - an Import / Send / Receive tile row
     - list rows with icon, metadata and chevron
     - a pinned Keep/Delete bar
   - **Live transfer:** in `zorro-light-en-phone-live-offer.png` and `clear-light-en-phone-receive-setup.png`:
     - the route is a raw "Direct" label plus an unstyled "Tor" checkbox, with no Send/Receive segmented control and no route pill
     - the offer is plain text, without E's serif "Accept this file?" decision panel and its metadata box
     - no pinned decision bar (B)
   - The prompt specifically requires B's missing Receive setup and live confirmation to be built by extending B's component system. That has not been done.
   - The handoff admits that Select, Post, Raw and Opaque are unrendered and that there is no pinned Keep/Delete bar.
   - **Fix:** Build the template compositions in the programmatic row factory: decision card and pinned bar, tile actions, list rows, a segmented Send/Receive control with a route pill or line, and the decision panel. Then render Select, Post, Raw, Opaque and pending states.

3. **The I2P visit panel has lost E's state/action grammar (E, and B by analogy).**
   - **Evidence:** `zorro-parchment-en-phone-i2p_visit_activity.png` against E `i2p_visit`. Production has no status icon or heading ("I2P: Connecting"), no progress bar or elapsed line, no disabled-with-reason Load (dashed button with hourglass explanation), no "Limit" severity panel, and no Route details disclosure row.
   - **Runtime recolouring:** `I2pVisitActivity.applyNetworkSurface` (l.394–408) also repaints every non-button TextView in the network panel with `textColorPrimary` and the panel with `colorBackground`. That flattens the skin's pill and warning colours at runtime, a reachable defect that the resource render cannot show.
   - **Fix:** Rebuild the panel with the E/B status header, progress, disabled-reason and Limit components. Drop or skin-gate the recolouring.

4. **Smaller fidelity gaps:**
   - Saved has no topic group headers ("Privacy · 2"), no overflow menu and no type icon, and keeps the legacy "Topics:" label.
   - E Saved card titles use serif italic, while the template uses bold sans titles with serif section heads.
   - Visit and Saved two-pane layouts were not individually inspected.

### B. Missing app or design features

5. **The bound route sheet is unverified.**
   - The composition in the resource render matches `clean_route`.
   - The binding in `PurlActivity.java:251–258` sets the default-from-Settings note, the "(default)" suffix and "Open via X".
   - No render shows it bound. The forced onion and I2P variants are unrendered.

6. **These surfaces are not rendered with bound content:**
   - Request and Response inspectors populated
   - console with entries
   - save and info dialogs bound
   - archive online-child confirmation
   - I2P names confirmations
   - send setup and send live
   - receive opaque and expired

   Their fidelity is unscored, and that is part of why the whole app cannot pass.

7. **Non-localized labels inside the reskinned viewer:** "Status:", "Console Log", "URL:", "Proxy:", "User-Agent:", "HTTP:", "Date:", "Content Type:" and "Content Length:" are literal strings (`webview_activity.xml` l.44, 69, 74–84). They may predate this round, but they remain visible in cs/es/ru.

### C. Bound state and accessibility

8. **The compact 200% bars hide destinations and actions.**
   - In `clear-light-ru-3-PurlActivity.png` (320x480 at 200%), the B nav shows only "Очистка" and "Сохранённое" plus a clipped "П". The E dock (`zorro-dark-ru-3`) shows only Copy and Share; Save and Open are off-screen.
   - Both bars scroll horizontally. B gives only a clipped label as a hint; E's dock gives no visible hint at all.
   - In `zorro-light-en-1`, the fourth dock item shows only the word "Open", with its icon and route out of view.
   - The bars also take about 22% of the viewport.
   - This conflicts with "no missing 200% action". E's original font-200 render wraps "Open via / Tor" and keeps all four visible.
   - **Fix:** Use a two-row or wrapped dock, or icon-only items with the label on a second line, so every action stays visible. Or move the overflow into a visible "More" item rather than relying on hidden horizontal scroll.

9. **The B Kept switch draws as off** in every actual Clean render, although the source sets it checked. Confirm it with a `jumpDrawablesToCurrentState` render, or on a device, before claiming that state follows the template.

10. **E Clean layout at a 320-wide 200%:** Detail sits centred under a centred "Parameters" heading, and Undo, Reset and Original each take their own row. It works, but the composition is loose compared with the template's left-aligned toolbar.

## 4. Final design verdict

**REWORK. B 7.3 < 8.4 and E 7.0 < 8.3.**

The preservation and fidelity requirements are not met:
- **Viewer:** compact viewer missing, E dock grammar wrong, consent dialogs not built as the designed sheets
- **Library:** pending-decision card and pinned Keep/Delete bar missing
- **Live transfer:** Send/Receive segmented control and route pill missing; Receive setup and live confirmation not built in B's component system
- **I2P visit:** state/action grammar and severity panel missing, and the panel colours are repainted at runtime
- **Compact 200%:** some actions hidden in the B nav bar and E dock

Home, Clean and Settings now meet or nearly meet the originals, and the historical failures recorded in round 1 are fixed in the current renders. That does not offset the screens above.

Round 3 is the last allowed round. It should prioritise:
1. The viewer composition in both skins.
2. Library, live transfer and I2P compositions.
3. A compact bar that shows every action.
4. Bound renders of the route sheet, Library decision states, inspectors and confirmations.

Runtime and device acceptance and the final fresh Astra/high review remain outstanding.
