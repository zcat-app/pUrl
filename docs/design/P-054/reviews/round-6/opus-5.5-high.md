# Round 6 review: options A–E (Opus 5.5, high)

**Scope.**
- **Renders:** `png/round-6` for every option, plus `png/round-6-light` for E.
- **Docs:** BRIEF.md, FEATURES.md and each option's DESIGN.md (capability map).
- **XML and contrast:** spot greps of `res/` and each option's `contrast-report.txt`.
- **Not read:** CHANGES files and other reviews.

**How the renders were viewed.**
- **Full size:** the required screens in phone-light and phone-dark.
- **Large text and small/large screens:** the phone-font200 sets (E in both themes), all compact320 renders, and the tablet renders of the required screens plus most state screens.
- **Extra state screens:** each one at least once.
- **Overview sheets (1329 × 19–26k px):** illegible when downscaled, so I read them as 2400-px slices.

The defect list below names the PNG or the XML line it is based on. Render limits listed in BRIEF.md are not counted as defects. Neither are product changes the designers flagged for owner approval: Theme setting, Exit removal, per-visit route override, Visit tab.

## Scores

| Dimension | A violet-refined | B clear-cards | C route-first | D comic-ninja | E zorro |
| --- | --- | --- | --- | --- | --- |
| 1. Visual quality & modernity | 7.6 | 8.7 | 8.5 | 8.5 | 8.6 |
| 2. Simplicity & UX | 7.5 | 8.3 | 8.2 | 8.1 | 7.8 |
| 3. Accessibility | 8.0 | 8.4 | 8.5 | 8.3 | 7.8 |
| 4. Adaptive layout | 7.8 | 8.7 | 8.2 | 8.3 | 8.5 |
| 5. Consistency & craft | 7.5 | 8.5 | 8.1 | 8.3 | 8.0 |
| 6. Feature completeness | 8.3 | 7.9 | 7.7 | 8.3 | 8.4 |
| **Overall** | **7.8** | **8.4** | **8.2** | **8.3** | **8.1** |

No option is at 9 yet. Each has one or two core-flow gaps and a set of 200%/state slips; the per-option lists below say what they are.

---

## Option A: violet-refined (follows the current design)

### Strengths
- **Recognisably pURL.**
  - The violet hero card keeps the drop logo and "Get your browsing under control." (home__phone-dark).
  - Home is still a task list, and the tablet editor keeps a labelled "Control panel" (clean__tablet-light).
- **Editor parameter states are complete.**
  - Each row carries icon + word + tint + border ("Kept" ✓ / "Dropped" ⊖).
  - Keep and Drop name their result.
  - Duplicate chip "Duplicate: 2nd utm_source"; fragment rows "Occurrence 4 · fragment".
  - Flag and empty values (clean_edited), the direct-edit warning, the non-http warning (clean_noparams) and the history-cleared notice (clean_history).
  - Friendly rule names in the explain sheet ("Kept by the bundled YouTube rule"; clean_rule).
- **Viewer.**
  - Route pill with icon + word ("Tor: Ready", "Tor: Blocked", "Direct: Blocked", "I2P: Recovery blocked").
  - 48 dp JavaScript and Forms chips.
  - Fail-closed states with pinned Stop loading / Load page (locked, with a reason) or Close viewer / Retry connection.
  - Direct VPN / DNS leak / WebRTC leak chips.
  - The 60-second prompt is an inline banner with Keep waiting / Drop this request / Run all, debug off.
  - I2P timing lives in i2p_inspector.
- **Honest copy throughout.**
  - "A ready route does not prove the page is reachable or authentic"; "Not scanned"; no "Protected" badge.
  - The archive Open online? sheet keeps "This confirmation does not promise safety or anonymity" (overview slice 3).
- **Contrast and large text.**
  - All 66 contrast pairs pass in both themes.
  - No mid-word breaks or horizontal overflow at 200%; URLs break only at punctuation.

### Defects
1. **High — the editor has no route choice.** BRIEF screen_clean requires "route choice for opening", and the current Control Panel has a Use Tor switch. A shows only "Open (Tor)" plus "The route is the app-wide setting in Settings › Use Tor in the viewer" (clean__phone-light dock, clean__tablet-light). Changing the route needs a trip to Settings.
2. **Medium — the result card's actions flow raggedly.**
   - Undo / Reset choices / Original link / Save to address book wrap into three rows at 100% (clean__phone-light) and four rows at compact320 and 200%. That pushes the parameter list below the fold.
   - On tablet, "Save to address book" appears twice: in the result card and in the Control panel (clean__tablet-light).
3. **Medium — consent risk text scrolls away at 200%.** Only the pinned buttons stay visible:
   - The DNS warning is out of view in viewer_onion__phone-font200-light.
   - The Tor-bypass sentence is out of view in viewer_enable_js__phone-font200-light.
   - The identity checkbox is out of view in i2p_start__phone-font200-light. At 100% its text is cut mid-line at the scroll edge (i2p_start__phone-light).
4. **Medium — "legend" screens instead of real states.**
   - transfer_export "While saving", viewer_direct_blocked "Other page outcomes", viewer_notices, send_done "Other endings".
   - Designer notes leak into user copy ("Each outcome replaces 'Page loaded' in the header…").
5. **Medium — the DNS warning is always ellipsized on phone.** "DNS warning: page hints can use Android's res… More" (viewer__phone-light; the same on the I2P screens in overview slice 3). The honest sentence is cut mid-word. Wrap it to two lines instead.
6. **Medium — the tablet address book disagrees with itself.** The edit pane shows "Guardian – Android trackers" (topic News) while the list is filtered so News is hidden, and no row is selected (addressbook__tablet-light). The URL error depends on a nearly invisible missing ":".
7. **Low–medium — Czech at 200%.** The dock wraps "Kopírovat" to a second, left-aligned row (stress_cs__phone-font200-light).
8. **Low–medium — label-in-name (WCAG 2.5.3).**
   - Visible "Share link" is spoken as "Share cleaned link" (`res/layout/screen_clean.xml:571`).
   - Visible "Open (Tor)" is spoken as "Open in viewer via Tor…" (`screen_clean.xml:588`).
9. **Low — icon discs do not scale with text.** They are fixed at 40 dp with 22 dp icons (`screen_home.xml:172,179`), so 200% rows misalign (viewer_save__phone-font200-light).
10. **Low — tablet whitespace and alignment.**
    - Home leaves the bottom ~40% empty.
    - Settings uses about 870 of 1280 dp.
    - On the I2P expiry and stopping screens, the status band is left-aligned while the content is centred.
11. **Low — Accept on i2p_names_confirm** is reachable only after scrolling two full 516-character Destinations, with no cue that it is coming.
12. **Low — zero-width spaces are embedded in string resources** (`values/strings.xml:254` and others). Unless code strips them they end up in copied text. E does the same.

### To reach ≥ 9 (priority order)
1. Put a route control in the editor: a Direct | Tor segmented control in the Control panel, or a dock route chip that opens a sheet.
2. Rebuild the result card.
   - Undo and Reset as one icon+text row.
   - "Original link" as a full-width expander row.
   - Save in exactly one place.
   - Share / Open / Copy as a fixed dock that never wraps raggedly (verify it in cs and ru at 200%).
3. At 200%, pin a one-line risk summary and the I2P identity checkbox next to the buttons, or make those dialogs full-screen at large text. Fix the 100% checkbox clip.
4. Replace the legend screens with in-context state renders and remove the designer notes from strings.
5. Let the DNS row wrap. Fix label-in-name by starting each contentDescription with the visible text.
6. Fix the tablet address book: the selected row matches the edit pane, and the error message names its cause. Rebalance tablet Home and Settings and align the status bands.
7. Size the icon discs in sp or scale them with the text. Add contrast pairs for the progress track, the selected chip/segment boundaries, and the warning border on the status surface.

---

## Option B: clear-cards (light-first M3 with bottom navigation)

### Strengths
- **The most coherent, modern system in the set.** Warm paper, cobalt accent, 20 dp cards and pill buttons, and a true dark counterpart rather than an inversion (clean__phone-dark, viewer__phone-dark).
- **Information architecture.**
  - Clean is home, with four labelled tabs; Settings is behind a gear on phone and pinned in the rail on tablet.
  - The viewer is a full-screen task with a compact header (host + path, "Tor · Ready", "Page loaded", "JavaScript off ›").
  - A two-line DNS warning that is not truncated, and a labelled bar: Reload / Save / Inspect 37 / Details (viewer__phone-light). The page starts higher than in any other option.
- **State never relies on colour.**
  - Kept and Dropped pills sit next to a Keep switch; the route pills carry glyphs.
  - Disabled buttons show a lock plus a reason ("Load page becomes available when Tor is ready").
  - The pending library card has an amber outline, an hourglass and "Decide: keep or delete".
- **Debugger.** The 60-second prompt is inline with **Keep waiting** as the primary action, plus a response variant. The switch reads "Time passing never sends or drops them" — the only option that gets the neutral default exactly right.
- **Rule explanations use the shipped wording with human names** ("Kept by the DuckDuckGo rule", "Dropped by default: the DuckDuckGo rule keeps only the first…"). The tablet editor shows the original with dropped parts struck through (clean__tablet-light).
- **Tablet is genuinely adaptive.**
  - Rail navigation; result and parameters side by side.
  - A viewer "Route and page" side panel with the full DNS / VPN / Safe Browsing text; a Saved list with detail pane.
  - Two-column Settings, I2P names and Send/Receive; reading column ≤ 640 dp.
- **XML.**
  - All 189 clickable image controls have action-named descriptions.
  - 132 headings and 77 live regions; no textAllCaps; sp text.
  - The IconBtn style is 48 × 48 (`values/styles.xml:260`).
  - Nav is a RadioGroup with a real checked state (`part_bar_clean.xml:10-20`).
  - All 62 contrast pairs pass.

### Defects
1. **Medium — the Receive setup is not designed.**
   - There is no Wormhole-code entry field and no "I received this code privately from the intended sender" consent.
   - There is no "Confirm and connect".
   - `sr_code` exists only as a read-only label in screen_send_receive.xml:6-7.
   - The same applies to the Start Tor / Retry connection controls inside the live Tor block.
2. **Medium — the live confirmation dialog is missing** (servers, route, bytes, Not scanned, kind). send_setup goes straight to "Confirm and create code".
3. **Medium — the inspector has no Response card.** HTTP, Date, Content type and Content length are absent; no "Content type" string exists in `values/strings.xml`.
4. **Medium — the phone editor buries the parameters.** The result card takes about 45% of the viewport, so only two of five rows are visible (clean__phone-light). The duplicate and fragment occurrences appear only after scrolling or on tablet. The editor's core job is therefore below the fold.
5. **Low–medium — truncation at 200%.**
   - The hint "Cleaned link (editab…" ellipsizes in clean_errors__phone-font200-light.
   - The onion URL is cut at the dialog body edge in viewer_onion__phone-font200-light.
6. **Low–medium — nav semantics.** RadioButtons are announced as "radio button, 1 of 4", not as navigation tabs; DESIGN admits code is needed. The cs/ru 200% nav fallback is not rendered, and stress_cs keeps English nav labels.
7. **Low — DESIGN and render disagree.** DESIGN describes one "Section: Debugger ▾" picker; the render shows three chips that wrap to two rows at 200% (viewer_inspector__phone-font200-light).
8. **Low — phone library hides details.** The phone shows only the Kept quota. Pending / 64 MiB, the bar and the hidden-items count are tablet-only, and the no-backup / not-encryption line sits behind "Limits ▾" (overview slice 5).
9. **Low — inconsistent labels.** The prompt says "Step" while the bar says "Step oldest" / "Drop oldest". Reorder controls "Move up / Move down / Remove" do not name the item.
10. **Low — the pale progress track** (viewer_starting__phone-light) has no contrast pair, and neither does the unchecked switch track on tonal cards.
11. **Low — missing small states.**
    - The abandon-pending dialog is not rendered.
    - Add-mode address is not rendered (only Edit).
    - The "cookies were used" redirect notice is not rendered.
    - The archive Open online? now offers a Tor/Direct choice; this is a product change that is not on the approval list.
12. **Low — copy edge.** "Cleaning happens on this phone; nothing is sent anywhere" (home__phone-dark) is true for cleaning but reads as app-wide. Tie it to cleaning: "Cleaning sends nothing."

### To reach ≥ 9 (priority order)
1. Design Receive setup (code field, receive consent, Confirm and connect), the shared live confirmation sheet, and Start Tor / Retry inside the live Tor block.
2. Add the inspector Response card next to Request.
3. Compact the phone result card so three to four parameter rows show at 100%.
   - Merge Copy / Save / Open into one row or an overflow, and keep Share in a sticky bar, as clean_largetext already does.
   - Make the first screen show a duplicate or fragment row.
4. Fix the 200% truncations: a multi-line label instead of a hint; room for the onion URL or "Show full address".
5. Specify navigation semantics (tab role or stateDescription) and render the cs/ru 200% nav fallback.
6. Show Pending quota and the no-backup line on the phone library.
7. Align DESIGN with the renders, unify Step / Drop labels, name items in reorder descriptions, and add the progress and switch contrast pairs. Render the abandon dialog and Add mode, and flag the archive route choice for approval.

---

## Option C: route-first (dark-first privacy instrument)

### Strengths
- **The concept is delivered.** Every online screen carries a route strip with glyph + word + status icon ("Tor · Ready ✓", "Page loaded · 37 requests"). The DNS caveat sits inside the strip and survives at 200% and 320 dp (viewer__phone-dark, viewer_largetext).
  - Tor, I2P, Direct and Offline have distinct glyphs, and Offline adds a dashed border.
  - "Ready" uses the route colour, not the kept-green.
- **Editor framing.**
  - A stepper ("Step 2 of 3 · Review") and the headline "Removing 4 of 5 parameters".
  - "Arrived from Share · original is read-only"; labelled Undo and Reset choices.
  - One lime primary (Share), with Copy tonal and Open / Save outlined.
  - "Opens via Tor (selected)" sits in the cleaned-link card.
  - Rows read "Dropped · query 2 of 5 · repeated name" with Why? and a labelled Keep switch.
  - clean_rules uses the shipped DuckDuckGo wording, and the original is struck through on expand.
- **Fail-closed screens pin the decisive actions.** Stop loading next to a locked Load page with a reason; Close / Retry; Cancel / Load for I2P; Close viewer / Check again. The I2P identity checkbox is pinned next to Start.
- **Exact I2P confirmation.** Trusted-names Replace shows the full old and new Destination, b32 and provenance, and Accept stays locked until the user scrolls ("Scroll to the end of the new Destination to enable Accept"; overview slice 4).
- **Accessibility XML.**
  - 71 headings, 100 live regions and 407 content descriptions, specific ones such as "Keep utm_source, query 1 of 5".
  - sp text and icons; no caps; buttons ≥ 48/52 dp.
  - Disabled controls are hollow, with a lock and a reason.
  - Separate large-text layouts for home, clean and viewer; 140/140 contrast pairs pass, with body text at AAA.
- **Tablet.**
  - Two panes for home, clean, library, I2P names, I2P visit and settings.
  - A 380 dp viewer side panel, Inspect as a side panel, and sheets centred at about 640 dp.

### Defects
1. **Medium — the tablet viewer overclaims.** "pURL blocks the known paths but this is not a complete leak test" (`v_side_limits_body`, viewer__tablet-dark). DNS hints are a known path that is *not* blocked, so this breaks BRIEF rule 12.
2. **Medium — four editor states have no strings or renders.** Grep across `res/values/*.xml` finds none of:
   - "URL is not http or https";
   - the empty-output error;
   - "No parameters were found. The URL looks clean.";
   - flag and empty values ("no value (flag)" / "empty value").

   The capability map claims them.
3. **Medium — required dialogs are missing.**
   - The live Send/Receive confirmation (servers, route, bytes, Not scanned).
   - The library "abandon pending content" dialog.
   - The "Save to Downloads…" warning for opaque received files.
   - The OK-only "Why enable JavaScript?" help.
4. **Medium — send_setup has two route controls for one choice.** A route card with "Change" sits directly above a "Use Tor for this transfer" switch, and it is unclear which one wins.
5. **Medium — the light theme is weaker than the dark.**
   - Pale-lime secondary buttons are told apart from the lime primary mainly by saturation, with a 3.36:1 border.
   - The library decision card becomes mostly lime (library__phone-light).
   - In the light debugger the filled lime **Step** is the visual default on a paused POST (overview light slice 4), nudging the user to send.
6. **Low–medium — wrong copy on i2p_stopping.** It says "Load page becomes available when the I2P route is ready", but after a stop the user must Start again.
7. **Low — record pager order flips.** library_post stacks Next above a disabled Previous; library_image does the reverse. Both are full-width stacks.
8. **Low — field and sample slips.**
   - Single-line fields clip without a cue: the Wormhole code in receive_offer at 100% and 200%, and the Name field in addressbook_edit at 200%.
   - The i2p_debugger sample shows an earliest limit of 0:42 together with the "fifteen seconds or less" warning.
9. **Low — 200% chrome takes over the screen.**
   - Pinned bars grow to three-line labels ("Reload with a fresh GET", viewer_failed).
   - The route strip takes about half the viewport in the normal viewer at 200% and at compact320.
10. **Low — 200% headers wrap beside the action.** "Private / library" next to "Receive live", and a three-line Sharing servers header.
11. **Low — tablet use of space.**
    - The tablet address book is a single centred column.
    - The viewer bottom bar is centred on the whole screen, not on the page pane.
    - The selected "Inspect" item is shown only by a fill change.

### To reach ≥ 9 (priority order)
1. Fix the tablet "blocks the known paths" wording; it is an honesty bug.
2. Design the four missing editor states and the four missing dialogs.
3. Keep one route control in send_setup.
4. Light theme:
   - neutral secondary buttons with an outline ≥ 4.5:1;
   - lime reserved for the single primary;
   - in the debugger, make Keep waiting or a neutral row the default, never a filled Step.
5. Correct the i2p_stopping copy. Add an I2P Ready screen and slots for two or three common refusal reasons (unmetered network, left foreground, rate limited).
6. Use a side-by-side Previous | Next pager in both library screens. Make the code and name fields multi-line.
7. At 200%:
   - limit pinned-bar labels to two lines;
   - collapse the strip chips into a single "Details" chip in the normal viewer.
8. Tablet:
   - a list | edit address book;
   - an action bar aligned to the page pane;
   - a selection indicator beyond fill.
9. Add the missing contrast pairs: muted text on the warning, error and selected fills; the I2P and Direct glyph colours on surfaces.

---

## Option D: comic-ninja (character-led)

### Strengths
- **Distinct but disciplined.**
  - Ink outlines, an offset "print" shadow and a yellow rule under the title band.
  - Black-italic display type for headings only (`values/styles.xml:4-14`); body, URLs, controls and every warning stay plain.
  - The dark "night mission" theme is a real counterpart (home__phone-dark).
- **The mascot is controlled.**
  - At most one per screen, hidden from TalkBack, never in dialogs.
  - Each bubble carries an icon + word label (Tip / Limit / Blocked / Your choice / Done).
  - The tone stays plain, so warnings are not undermined.
  - Routine limits use plain banners (the viewer "⚠ Limit" card).
- **State coding.**
  - "✓ Kept" and slashed "Dropped" stamps with "⊖ Drop" / "+ Keep" verbs (clean__phone-light).
  - Selected chips get a check.
  - Disabled controls are dashed, with an hourglass or lock and a reason line (viewer_starting Load page, addressbook_error).
  - Errors carry an icon, the word "Error:" and a 3 dp outline.
  - Direct uses three distinct shapes (○ ◇ △).
- **200% text is the best of the set.**
  - Rows wrap and button rows stack, with no clipping or mid-word breaks.
  - Long dialogs pin a one-line safety summary above the primary action, e.g. "Sends a fresh GET; not a promise of safety or anonymity." (overview dark slice 3).
- **Broad, well-designed state coverage.**
  - Viewer: starting, blocked, failed, forms, onion, JavaScript and form consent, enable JavaScript.
  - Inspector: Tor and I2P "response still paused" cases.
  - Archive: empty, recovery, Open online with the route.
  - I2P: Start with the identity checkbox; Stopping with Check retirement again.
  - Transfer: all eight count tiles, export ready, slow provider, done.
  - Library and live flows, including Accept/Decline.
- **Tablet and contrast.**
  - Nine real two-pane tablet layouts; the tablet editor shows "Original · from Share · read-only" and an inline Direct | Tor segmented control (clean__tablet-light).
  - 55/55 contrast pairs pass, with body text at AAA.

### Defects
1. **Medium — no bundled site-rule case in the editor.** The only "bundled" strings are generic lines in clean_explain (`values/strings.xml:233,235`). The sample is novinky.cz with `id` "Kept by your explicit choice", so "Kept by the bundled … rule" and the duplicate rule "keeps only the first matching occurrence" never appear. Those explain pURL's core default.
2. **Medium — designer annotations drawn as UI.**
   - viewer_failed has an "Other page failures use the same panel…" card.
   - live_done has a pink "Other end states: Offer declined · Session expired…" box.
   - transfer_done has an "If it fails" box under a success bubble.

   Success and failure end up sharing one screen.
3. **Medium — the inspector is missing the scripts-off notice.** viewer_inspector is a scripts-off Tor viewer, but "Request bodies cannot be inspected while JavaScript is off." is not in strings.xml, even though the capability map lists it.
4. **Medium — Direct details and the leak-history copy are absent.**
   - viewer_details covers only Tor.
   - Not drawn: "VPN observation scope…", "Android network observation only…", the WebSocket / WebRTC STUN history paragraph, and "External-browser visits are outside…".
5. **Low–medium — no heading on the viewer.** None of `screen_viewer*.xml` sets `accessibilityHeading`; the host title is a plain label (BRIEF rule 1, on the most-used screen).
6. **Low–medium — the address-book search field has no accessible name.** `screen_addressbook.xml:78-96` has a TextInputLayout with `hintEnabled=false`, no hint and no `labelFor`, and no search icon.
7. **Low–medium — the viewer status line ellipsizes at 200%.** "Tor: Ready · Scripts off · …" with the host truncated in the middle. The full text is spoken, but low-vision sighted users lose page state at a glance.
8. **Low — viewer_starting says the same thing twice**: a "Waiting for Tor" banner and a "Tor: Connecting 0:42" card.
9. **Low — the phone hides "from Share · read-only"** behind "Original ▾"; the marker exists only on tablet.
10. **Low — sizing and wrapping at 200%.**
    - Viewer dock icons are fixed at 24 dp (`screen_viewer.xml:262`) and labels at 13 sp (`:270`), against DESIGN's "icons in sp".
    - The archive title band wraps the mono file name to three lines at 200% (about 20% of the viewport).
    - The Name field truncates ("Guardian – Android tracke") in addressbook_edit at 200%.
11. **Low — action stacks are heavy.**
    - library_select uses full-width Up / Down / Remove for every item.
    - The library has six full-width outlined buttons in one viewport.
    - The guide has 16 decorative mascots.
12. **Low — the storage-meter description mixes units** ("1.8 MB of 256 MiB", `strings.xml:425`).

### To reach ≥ 9 (priority order)
1. Use a rule-driven sample in clean and clean_explain: YouTube `v` "Kept by the bundled YouTube rule" plus a duplicate DuckDuckGo `q` dropped by the first-only rule, with human rule names. Show the "from Share · read-only" marker on phone.
2. Remove the annotation cards and render failure and end states as their own screens.
3. Add the scripts-off inspection notice and a Direct details sheet with the VPN-scope, leak-history and external-browser texts.
4. Fix the semantics: a heading on the viewer band, a label and hint on the search field, dock icons and labels in sp.
5. At 200%, wrap the viewer status line onto two lines (route · scripts / page · requests) instead of ellipsizing it.
6. Merge the duplicate starting banners. Lighten the library: reorder with icon buttons, and move Re-edit and Send live to secondary placement.
7. Draw the states that exist only on paper:
   - the hidden-items cleanup count;
   - the final-image pager controls;
   - forms Disable / Retry / Preparing;
   - the I2P archive refusal;
   - the I2P "Open online?" variant;
   - the names error statuses.

---

## Option E: zorro (character-led, independent layouts)

### Strengths
- **The most refined character option.**
  - A wanted-poster black band with a crimson and gold rule, serif-italic headings, and gold (Midnight) or ink (Parchment) primaries.
  - The mascot appears only in empty, blocked and guide states, never behind text, and is hidden from accessibility (`values/styles.xml:106-110`).
  - Both themes are complete, and **Parchment holds up fully at 200%, compact and tablet**: clean__phone-font200-light, library__phone-font200-light and settings__phone-font200-light are clean, with a pinned Keep / Delete bar.
- **The best viewer of the character options.**
  - One 48 dp status line with icon and words ("Tor: Ready · Scripts off · Page: Loaded · 37 requests") as a polite live region (`screen_viewer.xml:65`).
  - A one-row DNS limit that is not truncated, the page dominating the screen, and a labelled four-button dock (viewer__phone-dark).
  - A dedicated large-text variant (viewer_largetext).
- **Consent grammar.** A "Your choice · scope" header, title, an object well (destination, route), body, and pinned actions. Used consistently for JS, onion, archive Open online (web and I2P), I2P Start/Stop, send confirmation and the trusted-names Replace/Delete review (overview slices 5 and 8).
- **Widest state coverage** (83 screens).
  - Library working / cleanup with the hidden-items count.
  - The abandon-pending dialog — the only option that renders it.
  - Live-transfer confirmation with route, mailbox and relay.
  - Receive code entry with "No suggestions or autofill", the offer, the opaque file and the end states.
  - Edit conflict with "Open the existing saved link".
  - Transfer export at 30 s; I2P Stopping with a locked Start and its reason.
- **Danger separated from brand.** Destructive actions use vermilion outline + icon + verb; the Dropped stamp is crimson with scissors + word. The distinguishability report documents both.
- **Clean XML.**
  - sp type and sp inline icons (`values/dimens.xml:4-12,28-31`).
  - No caps; 48–52 dp minimum heights.
  - Action-named descriptions on every header and dock control (`screen_clean.xml:813-912`).
  - 138/138 contrast pairs pass.
- **Real two-pane tablets** for clean, viewer, inspector, transfer, library, live transfer, settings and I2P, with a ≈ 640 dp cap elsewhere.

### Defects
1. **Medium–high — no bundled site-rule case, and the honesty sentence is cut from rows.**
   - No "Kept by the bundled … rule" appears; clean_explain says only "No bundled rule for novinky.cz".
   - The duplicate uses invented wording, "Repeated name. Default: dropped."
   - Row explanations shorten the shipped "Default: dropped. This does not classify it as tracking." to "Default: dropped." (clean__phone-dark, clean__tablet-dark). The tracking disclaimer then exists only in the sheet.
2. **Medium — parameter-row semantics.** The whole row is a clickable LinearLayout whose contentDescription ("Why is id kept? Query 1 of 5…", `screen_clean.xml:176-180`) replaces its children, so "id = 40412345" is never spoken. It also nests a separate Drop/Keep button and a "?" icon, giving nested interactive targets.
3. **Medium — three polite live regions on viewer_starting** (status line, banner, progress; `screen_viewer_starting.xml:65,125,163`). A single update will be announced repeatedly.
4. **Medium — Step is the filled primary on a paused POST** (viewer_inspector__phone-font200-dark: gold "Step" next to an outlined "Drop"). Keep waiting is fifth. The 60-second prompt should not push the user toward sending.
5. **Medium — 200% sheet clipping.**
   - The Cancel button in the route sheet is cut at the bottom edge with no scroll cue (clean_route__phone-font200-dark).
   - The identity-checkbox text in i2p_start at 200% is cut mid-sentence, so the box can be ticked unread.
6. **Medium — locked pager buttons have no reason line** (library_post Previous, library_post_image Next). That breaks E's own rule (DESIGN.md:263-264); "unavailable here" really means "first/last record".
7. **Low–medium — Settings is reached twice from Home** (header gear and a "Settings" tile; home__phone-light). At compact320 the "Open snapshot" tile wraps and is cut at the fold.
8. **Low–medium — the shipped Tor description is kept verbatim in Settings.** It overclaims: "the traffic of the application is redirected through the Tor network" (settings__phone-font200-light). The viewer copy is honest, so this one should be too.
9. **Low — clean_warnings drops parameter rows 2–5** after a direct edit, which reads as data loss. Keep them, dimmed under the warning.
10. **Low — 200% dock crowding.** "Details" touches the right edge and "Open via Tor" wraps (clean__phone-font200-light, viewer__phone-font200-dark).
11. **Low — break policy violated.** Onion URLs break inside letter runs ("…cyac5a / w4gnv7…", archive and address book), against DESIGN.md:253-256. Strings use embedded U+2060/U+200B (`values/strings.xml`, e.g. `addressbook_http_stats_i2p`), which will travel into copied text unless stripped.
12. **Low — state and glyph slips.**
    - The dark switch "on" state has no check glyph; Parchment has one.
    - The segmented-control check stays tiny at 200% (send_setup).
    - The i2p_stop scrim in dark is so dense the parent context disappears (overview dark slice 5).
13. **Low — missing small states.** Receive-side byte progress; the trusted-names selected-mapping detail (it appears only inside reviews); a disabled Undo.

### To reach ≥ 9 (priority order)
1. Use a rule-driven editor sample: YouTube `v` "Kept by the bundled YouTube rule" and the shipped duplicate wording. Restore the full "This does not classify it as tracking." on each dropped row.
2. Make the parameter row non-clickable, with the stamp, name = value and explanation read in order, and two separate targets (Keep/Drop and Why?).
3. Use a single live region per screen (the status line), and audit the I2P screens for the same pattern.
4. In the debugger and the 60-second prompt, use neutral styling or Keep waiting as the default; no filled Step.
5. Every 200% sheet gets a visible scroll cue and a pinned action row. Show the full identity-checkbox text before Start is reachable.
6. Remove the duplicate Settings entry, fix the compact Home tiles, and keep all rows in clean_warnings.
7. Rewrite the Settings Tor description to the honest viewer wording ("Viewers use Tor; it does not guarantee anonymity…").
8. Give locked pager buttons a reason line (or hide them at the ends). Add a dark switch glyph and an sp-sized segmented check. Draw receive progress and the names detail.

---

## Problems shared across options

1. **The core cleaning concept is under-shown.**
   - D and E never show a bundled site rule in the editor; A shows it only in clean_rule.
   - Only B and C sample the shipped duplicate-rule wording.
   - Every option's hero sample is novinky with `id` "Kept by your explicit choice", which hides pURL's main behaviour: everything dropped except the first rule-matched essential parameter.
2. **Debugger default emphasis.** C (light) and E make a filled **Step** the visual primary on a paused POST. Only B makes **Keep waiting** the primary. Given "never by time" and "not sent until you decide", the safest default is neutral.
3. **Consent content hidden at 200%.** A and E (and C's tall pinned bars) let the risk sentence or the I2P identity checkbox scroll out of view while the action stays pinned. D's pinned one-line safety summary is the pattern to copy.
4. **Designer notes rendered as UI.** A (transfer_export, viewer_direct_blocked, send_done) and D (viewer_failed, live_done, transfer_done) show "other outcomes" legends inside product screens.
5. **The capability map claims more than the renders show.**
   - Missing everywhere except E: the abandon-pending library dialog.
   - Missing in B and C: the live confirmation sheet.
   - Missing in C: four editor states.
   - Missing in B: the inspector Response card.
   - Missing in D: Direct details.

   Each DESIGN.md should mark "drawn" vs "described only".
6. **Contrast coverage gaps.** No option pairs the progress indicator vs its track, the unchecked switch track/thumb on tonal surfaces, or selected-segment boundaries, and several lack muted-text-on-tinted-fill pairs. Pass counts are therefore not a full proof.
7. **Zero-width characters in string resources** (A, E). Line-break hints belong in code (`setBreakStrategy`, or a display-only transform), not in strings that get copied or translated.
8. **Legacy honesty debts carried over.** E keeps the old Tor "traffic is redirected" text verbatim, and C's tablet adds "blocks the known paths". Every option should run a final grep for overclaims ("protect", "blocks", "redirected", "anonymous") against BRIEF rule 12.
9. **Process: overview sheets are unreadable.** At 1329 × 19–26k px they downscale to about 100 px wide. Split them into pages of about 9 screens so reviewers can actually use them.
