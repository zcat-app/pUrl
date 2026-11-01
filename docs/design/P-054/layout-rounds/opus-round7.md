# P-054 layout round 7: independent whole-batch design review (Opus 5.5, medium effort, fresh context)

**Verdict: REWORK.** B Clear scores **8.3** against its 8.4 floor, and E Zorro scores **8.1** against 8.3. Neither meets its floor, and the whole-batch fidelity requirement is not yet supported.

Round 7 fixed the two blocking round-6 findings for ordinary phone text:
- **G1 (loaded page):** the DNS warning, the forms notice and all three forms commands are now fully drawn on a phone, in both skins.
- **G2 (inspector):** the inspector is now a root-level pane on phone and wide.

The other round-6 items (G3–G6) are also resolved. What remains:
- the loaded-page viewer at large text and 320×480 at 200%;
- the order of content in the I2P state scenes;
- E's large-text template features and inspector command emphasis;
- a new fixture contradiction in the JS-choice scene.

This design verdict grants no runtime, final implementation, Astra/high or integration approval.

## 1. What I reviewed, and the limits

**Identity**
- Branch `codex/p054-selectable-skins`, baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. The work under review is uncommitted.
- `round7e-final-input-digest.txt` records `2082c4bbe7742ee36197fbbe935483cc84c82040503a39596707ac61f4b0a235` for `round7e-final-source-manifest.sha256`.
- `round7e-final-artifact-sha256.txt` lists:
  - debug `ef4459aa…3cd8c`
  - unsigned release `e322aa21…e19e`
  - androidTest `37f7aa43…4d56`
- I did not recompute any hash.

**Results I checked myself**
- All seven `round7e-final-{focused,resource,ordinary,debug,release,lint,androidtest}.log` files contain `BUILD SUCCESSFUL`.
- The focused XML has 15 suites that add up to **40 tests with 0 failures, errors or skips**. The class counts are 1+1+4+1+1+3+6+1+1+4+1+8+2+1+5.

**Reported, not re-tallied:** the 1,260 ordinary tests, the 4 resource tests, lint at 0 errors / 915 warnings, and the DEX-string checks. Builds, packaging and host frames are not runtime evidence.

**Documents read**
- In full: `opus-round6.md`, `sonnet-round7.md` and `round6-reassessment.md`.
- SPEC: B-2 l.215–231, B-3 l.233–287, and U-3 l.1105–1130.
- P-053 ticket l.160–189 and l.4263–4269.
- `compatibility.md` round-7 record (l.117–123).
- B `DESIGN.md` l.102–106 and l.302–304; E `DESIGN.md` l.95, l.126 and l.261–267.

**Source read**
- `ViewerPresentation.java` l.14–183: the plan/apply logic, notice shares, `placeNetworkPanel`, `arrangeFormsNotice`, `pinI2pActions` and `arrangeStateBar`.
- `WebActivity.java`:
  - l.1780–1799: `effectiveJavaScriptEnabled`
  - l.985: the scripts pill text
  - l.2279–2307: the single-snapshot `refreshDebugControls`
- `ActualViewerSceneHostTest.java` l.150–267 (scene binding) and l.428–487 (first-frame assertions).
- `PurlActivity.java` l.238–337: route forcing.
- `PrivateLibraryActivity.java` l.480–484.
- The Step/Drop/Run buttons in `webview_activity.xml` and `e_webview_activity.xml`, both the phone and `w600dp` versions.
- es `drop`/`step`/`run` strings, plus a check of the round-7 diff for those strings.

**Current images inspected (`round7e-final-frozen/`, full size)**
- **Viewer:**
  - `clear-light-en-phone-page_ready_tor`, `zorro-dark-en-phone-page_ready_tor`
  - `clear-light-es-font200-page_ready_tor`, `zorro-dark-ru-font200-page_ready_tor`
  - `zorro-dark-cs-compact320x480-font200-page_ready_tor`
  - `clear-light-en-phone-inspect_paused`, `zorro-dark-en-phone-inspect_paused`, `zorro-light-es-wide-inspect_paused`
  - `zorro-dark-en-phone-i2p_connecting`, `zorro-dark-en-phone-i2p_limit`, `clear-light-en-phone-i2p_limit`
  - `zorro-light-en-phone-tor_blocked`, `clear-dark-en-phone-js_choice`, `clear-light-cs-phone-archive_recovery`
- **Library and live transfer:** `zorro-light-en-phone-{send-setup, select}`, `clear-light-ru-phone-select`, `clear-light-en-phone-live-offer`
- **Secondary and core:** `zorro-dark-en-phone-UserGuideActivity`, `zorro-light-es-0-MainActivity`, `zorro-light-cs-0-SettingsActivity`
- **Saved:** `clear-dark-en-wide`, `zorro-dark-en-compact320x480-font200`
- **Consent:** `zorro-dark-ru-compact320x480-font200-forms`, `zorro-dark-ru-phone-js`
- **Route sheet:** `zorro-light-ru-0-forced-i2p`

**Originals compared**
- B round 6: `viewer__phone-light`, `viewer__phone-font200-light`, `viewer_inspector__phone-light`, `viewer_inspector__tablet-light`
- E round 6: `viewer__phone-dark`, `viewer_forms__phone-dark`, `viewer__compact320-dark`, `viewer_largetext__phone-font200-dark`, `viewer_inspector__phone-dark`, `i2p_visit__phone-dark`
- E round 6 light: `library_select__phone-light`

**Not verified this round**
- **Saved:** edit, transfer and the overflow popup.
- **Names:** the I2P names list, beyond the earlier confirmation renders.
- **Library:** Post, Raw, opaque, limits and chooser.
- **Live transfer:** receive expiry and cancel.
- **Viewer:** the console/save/archive-child dialogs and most `details_open_blocked` frames.
- **Secondary:** About.
- **Modes and locales:** most cs/es dark frames, wide Library, and B Settings.
- **Runtime:** none. That covers dialogs, popups, sheets, the pill click, queue refresh, insets, TalkBack, the WebView, and native/controller/route state.
- **Host raster limits:** E button icons are declared but not drawn, and the page area is blank. Both are host limitations, not runtime facts.
- **Legacy renders:** `renders-bound` frames are labelled legacy and were not used as fidelity evidence.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.5 | 8.3 |
| Simplicity / UX | 8.2 | 8.0 |
| Accessibility (presentation only) | 8.2 | 7.9 |
| Adaptive layout | 7.9 | 7.7 |
| Craft | 8.4 | 8.2 |
| Feature completeness / fidelity | 8.3 | 8.0 |
| **Overall** | **8.3** | **8.1** |
| Floor | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Change from round 6:** B 8.1 → 8.3 and E 8.0 → 8.1.
- **Gains** come from the phone loaded page (G1) and the inspector pane (G2).
- **Both skins are held back** by the large-text and 320×480-at-200% loaded page (H1) and the I2P state order (H2).
- **E is additionally held back** by its unimplemented large-text variant and inspector action hierarchy (H3).

## 3. Findings

### A. Round-6 findings, rechecked

| Round-6 finding | Status now | Evidence |
|---|---|---|
| **G1** Loaded-page notices | **Corrected at phone, ordinary text** | `clear-light-en-phone-page_ready_tor` and `zorro-dark-en-phone-page_ready_tor` show the DNS band and the forms card with Enable forms, Enable JavaScript and help fully drawn; the page starts at about 38–42%. `assertPageFirstFrame` (l.441–453) asserts this strictly only when `!large && !dense`. Large text is still open; see H1. |
| **G1b** E status band | **Corrected except in the dense profile** | The band is in the black header on phone. `placeNetworkPanel` (`ViewerPresentation.java:102–116`) moves it into the scroller when the profile is dense; `zorro-dark-cs-compact320x480-font200` shows that. |
| **G2** Inspector container | **Corrected** | The pane runs from the header to the bar. Pause row, three queue rows and Step/Drop/Run are fully drawn on B and E phone. On wide es, Run sits below the frame; this is a stated scope (test l.480). |
| **G3** Mirrored dialog builders | **Resolved by removal/relabelling** | Consent evidence now comes from `actual-consent-renders`. |
| **G4** E Send setup | **Corrected** | `zorro-light-en-phone-send-setup` has unboxed prose, footnotes, one session card, Confirm, "Receive later" with its reason, and Close. |
| **G5** Open-via labels | **Corrected** | Whole per-route phrases are used (handoff evidence; I did not re-view `clear-light-ru-0`). |
| **G6** Queue snapshot | **Verified** | `WebActivity.java:2283–2299` uses one `queue()` snapshot for the head, the count and the rows. No decision, charge or clock change. |
| **G7** Small gaps | **Partly corrected; the rest left as stated** | The E search icon is now declared, and Sonnet listed the other gaps it left unchanged. |

### B. Blocking findings

**H1. At large text and 320×480 at 200%, the loaded-page viewer cuts the DNS warning mid-sentence and pushes the forms commands out of the first frame (both skins; adaptive, accessibility, fidelity).**
- **Images:**
  - `clear-light-es-font200-page_ready_tor`: the paragraph is cut at "…No se ha verificado la ruta de" under the fade. The forms notice and Enable forms are not in the first frame.
  - `zorro-dark-ru-font200-page_ready_tor`: cut at "Маршрут запросов…".
  - `zorro-dark-cs-compact320x480-font200-page_ready_tor`: only "Upozornění na DNS: pokyny stránky" is visible, under a three-line status block.
- **Templates:** B `viewer__phone-font200-light` and E `viewer_largetext__phone-font200-dark` both show a complete warning sentence with a chevron, followed by page content.
- **Counterexample checked:** Enable JavaScript stays one tap away at large text. The header scripts pill forwards to the existing guarded per-viewer dialog (the approved choice). B-3's adjacent-JS-option requirement is therefore met through the pill. The forms-forwarding command is the action that drops out of the first frame.
- **Key fact:** at large text the current design delivers neither reading of the warning requirement (see §3D):
  - The "complete string permanently drawn" reading Sonnet relies on is not what the user sees. The VPN and Safe Browsing sentences already need a scroll, and the first frame shows a half-sentence fragment.
  - The template's "complete first sentence" form is not shown either.
- **Needed:** a human decision on the warning presentation (§3D). Then add a large-text first-frame assertion that whatever is drawn ends on a sentence boundary, never a fade-cut fragment, and that Enable forms, or a stated equivalent, is visible.

**H2. In the I2P state scenes, the full DNS paragraph and the forms notice are placed ahead of the state's own facts (both skins; fidelity, UX).**
- **Images:**
  - `zorro-dark-en-phone-i2p_limit` and `clear-light-en-phone-i2p_limit` are nearly identical to `i2p_connecting`.
  - The defining "Attempt: 95 seconds elapsed; applicable limit…" line sits under the fade at the bottom. The Load-disabled reason, trusted names and Stop I2P… are not in the first frame.
  - The forms notice, with an enabled "Enable forms" while the state reads Page: Not loaded, takes the second slot.
- **Template:** E `i2p_visit__phone-dark` orders the content as:
  1. status
  2. attempt and limit
  3. "still connecting" text
  4. Cancel
  5. disabled Load with its reason
  6. the DNS Limit
  7. names, details, Stop
- **Source:** `ViewerPresentation.observe`/`apply` (l.45–95) give the scroller the whole stage in STATE scenes. The order comes from the notices' order in the layout, not from the scene.
- **Guards:**
  - The forms notice's visibility rule (`!isImport && !effectiveJavaScriptEnabled`) must stay unchanged.
  - Only the presentation order and emphasis may change. Cancel and Load stay pinned (`pinI2pActions`, l.148–160) with unchanged owners.
- **Needed:**
  - In state scenes, put the state panel (status, limit, reason) first, then the warning, then the forms notice. Alternatively, keep the order but compact the warning per the §3D decision.
  - Assert that the elapsed/limit line and the Load-disabled reason are fully drawn in the first frame for `i2p_limit` on phone in all locales.

**H3. E large-text variant and inspector emphasis are missing (E only; fidelity).**
- **Large text:**
  - E `DESIGN.md` l.266–267 specifies the `screen_viewer_largetext` variant. It shortens the status line to the route word, keeps the full status in the live region, and keeps a single-row icon dock.
  - Current `zorro-dark-ru-font200-page_ready_tor` instead shows a three-line status with dangling "·" separators and a 2×2 dock with hyphenated labels ("Переза-/грузить", "Подроб-/ности").
- **Inspector emphasis:**
  - E `viewer_inspector__phone-dark` gives Step a filled primary style, Drop an outlined danger style, and Run all its own full-width row.
  - Current E (`e_webview_activity.xml:36–38`) draws three identical outlined buttons. This loses the action hierarchy and the destructive-action distinction.
- **Needed:**
  - Implement the large-text status/dock variant, keeping the full status text in the live region and content description.
  - Apply the E primary/danger button styles to Step/Drop. Keep the ids and listeners.

### C. Major / evidence findings

**H4. The JS-choice fixture contradicts production (evidence integrity, the same class as F6 and G3).**
- **Fixture:** `ActualViewerSceneHostTest.java:169,262` passes "Scripts on" for `JS_CHOICE`, and l.165 still shows the forms notice. `clear-dark-en-phone-js_choice` therefore shows a "Scripts on" pill above a notice that says "Scripts are off".
- **Production:** `WebActivity.java:1791–1794` keeps `effectiveJavaScriptEnabled` false while `torJavaScriptChoice` is undecided. The pill then reads "Scripts off" (l.985).
- **Effect:** this is a fixture defect, not a production defect. The frame misstates the pending-choice distinction.
- **Fix:** derive the pill text from the same effective-JS input that drives the forms notice. Add an assertion that the pill state and the forms-notice visibility agree.

### D. The warning contract, checked against the source requirements

**What the requirements actually say**

| Source | Text |
|---|---|
| SPEC B-2 l.228 | "a visible accurate limitation notice" (I2P) |
| SPEC B-3 l.247 | "Keep a visible limitation notice" (forms path) |
| SPEC B-3 l.252 | "adjacent option to enable JavaScript" |
| SPEC U-3.7 l.1128 | "Both skins preserve complete localized warnings" |
| P-053 l.172 | "show the accurate Tor/I2P DNS-hint limitation beside controls" |
| P-053 l.181–184 | "make the existing notice explicit about DNS hints outside that selected route, scripts-off exposure and the unverified external-VPN protection… Keep… all locale/layout/visibility rules" |
| P-053 l.4266–4267 | "visible Tor/I2P warnings explain the measured system-resolver hint path and unverified session/VPN protection" |

**What the templates show**
- B `DESIGN.md` l.302–304 uses a short phone form, with the VPN and Safe Browsing sentences behind "›", and explicitly asks reviewers to check that this is acceptable.
- E `DESIGN.md` l.265 uses a "one-row Limit (full sentence, opens Details)".

**Reading**
- No requirement says "first frame" or "single permanently drawn paragraph".
- However, P-053's checked criterion says the *visible* warnings explain the VPN protection.
- U-3.7's "complete" can mean either "complete as drawn" or "complete and available in both skins".

So this is a genuine ambiguity that only the human can resolve. Neither implementer nor reviewer interpretation is approved. The current frozen implementation keeps the full string, which is the conservative reading, and I do not treat it as a defect at ordinary text. At large text it does not deliver that reading either (H1).

**Options for the human (none approved; I am not choosing)**

| Option | Change | Consequences |
|---|---|---|
| (A) | Accept the current form | Ordinary text is fine. At ≥1.3 font scale the warning is fade-cut mid-sentence and Enable forms needs a scroll. |
| (B) | At large text / dense only: a complete first-sentence lead plus an in-place expander | The full string is the collapsed content description and the expanded text; same visibility rule. The VPN and Safe Browsing sentences need one tap at large text. |
| (C) | Template form at all sizes: first sentence plus "›" to the existing Network details | Full text stays in the details and the description. This is closest to both templates, and is the weakest in permanent visibility of the VPN sentence. |
| (D) | Larger notice share at large text (for example 0.75) | Keeps the full text drawn, but leaves about 20% of the stage for the page. That departs from both templates. |

Every option must keep the existing localized string resources, the notice visibility rule (`isTorEnabled && !isImport && entryAdmitted`), the pill-to-guarded-dialog forwarding and the no-reload guarantee.

### E. Minor craft / localization findings

**H5. es "Drop" = "Descargar"** (`values-es/strings.xml:427–429`)
- In UI language this means "Download", which misstates a destructive action. It shows in `zorro-light-es-wide-inspect_paused`.
- The string is pre-existing (not in the round-7 diff). It is surfaced by the new inspector. Suggest "Descartar" (a string fix, no spec change).

**H6. Other small gaps**

*Library Select:*
- In E Library Select (`zorro-light-en-phone-select`), the second ordering button reads only "Move". Its string is "Move down" (`PrivateLibraryActivity.java:482`, three equal-weight buttons).
- The label is either wrapped under the pinned decision bar or clipped. This is not confirmed; check it at the scrolled position and give the row the template's 2+1 layout with icons.
- The field hints repeat the labels ("Author (optional, unverified)" appears twice) in both skins.

*Viewer and E status:*
- The B DNS band has no warning icon, while both templates use ⚠ plus a chevron.
- The E status band shows a dangling "·" at wrapped line ends (ru, already noted by Sonnet).

*Route sheet:*
- `zorro-light-ru-0-forced-i2p` draws disabled Tor/Direct radios. The labels are not dimmed, and Direct still shows as checked "(по умолчанию)" above the forced-I2P sentence.
- Source disables them (`PurlActivity.java:289–290`). This is a presentation distinction only: dim the labels, or hide the radios when the route is forced.

*Saved and cross-skin:*
- E title "Address Book" versus B "Saved".
- Seconds in timestamps.
- Forms-consent Cancel is outlined. The E design specifies an outlined Cancel, so this is a B-only nit.

*Live offer:*
- In `clear-light-en-phone-live-offer`, Receive (filled blue) and Decline (filled red) are both filled side by side.
- Cancel pending work is behind the fade. It is reachable, but the emphasis is heavy.

### F. Authority and feature check

Source read for this round found **no change** to any route, consent, lease, reader, worker, storage, clock, charge or retirement owner:
- `ViewerPresentation` only re-parents views and sets text size, padding and orientation.
- `refreshDebugControls` reads one existing observation.
- `PurlActivity` only changes label strings.

The approved choices are intact:
- one Saved overflow with the confirmed Delete;
- neutral archive recovery plus Import again;
- the JS pill forwarding to the existing guarded dialog.

I found no feature removal in the groups I inspected. Runtime behaviour remains unverified.

## 4. Final design verdict

**REWORK.** B 8.3 < 8.4 and E 8.1 < 8.3. Whole-batch fidelity is not yet supported, because of H1 (large-text loaded page), H2 (I2P state order) and H3 (E large-text variant and inspector hierarchy). H4 also leaves one fixture inconsistent.

Before round 8:
1. **Human decision:** get a decision on the §3D warning options. Do not shorten the warning without approval.
2. **H1:** whatever the decision, the large-text first frame must never show a fade-cut warning fragment, and must state how Enable forms is reached.
3. **H2:** put the state facts first in I2P/blocked state scenes, and assert the limit line and Load reason in the first frame.
4. **H3:** implement the E large-text status/dock variant and Step/Drop emphasis.
5. **H4:** make the JS-choice pill and forms notice come from one effective-JS input.
6. **H5/H6:** fix "Descargar" and check "Move down".

Then re-image all four locales, both skins and both modes, at phone, 200%, 320×480 at 200% and wide. Include the Saved edit/transfer/overflow screens, the Names list and the Library Post/Raw/opaque/limits states, which are still unviewed.

This verdict grants no runtime, device, TalkBack, Astra/high, final implementation or integration approval.