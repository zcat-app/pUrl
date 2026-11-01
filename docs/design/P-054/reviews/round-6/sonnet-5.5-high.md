# Round 6 review (Sonnet 5.5, high), options A to E

Scope and method. I looked at the png/round-6 renders (E also round-6-light) as images and read each DESIGN.md. I opened the home, clean, clean_explain, viewer, viewer_starting, viewer_inspector, archive, addressbook, library, send_receive and settings screens in one theme per option, plus the 200%, compact320 and tablet renders for clean and viewer. I also opened a sample of extra state screens (see the per-option notes). I spot-checked XML counts (headings, live regions, contentDescription, sp/dp, minHeight, lineSpacing) and read the contrast reports. All five contrast reports say every pair passes.

I did not open every one of the 55 to 80 screens per option. Unopened extra states are judged only from the contact sheets, the DESIGN.md capability maps and the layout file lists. The first batch of image reads for A and B failed (media limit), so I re-read those. Anything I could not see is not claimed below.

## Scores (0 to 10)

| Dimension | A violet refined | B clear cards | C route first | D comic ninja | E zorro |
|---|---|---|---|---|---|
| 1. Visual quality and modernity | 7.5 | 8.5 | 8.0 | 8.0 | 8.5 |
| 2. Simplicity and UX | 7.5 | 8.5 | 8.0 | 8.0 | 8.0 |
| 3. Accessibility | 8.0 | 8.0 | 8.0 | 7.5 | 8.0 |
| 4. Adaptive layout | 7.0 | 8.0 | 7.5 | 7.5 | 8.0 |
| 5. Consistency and craft | 7.5 | 8.5 | 8.0 | 8.0 | 8.5 |
| 6. Feature completeness | 9.0 | 9.0 | 8.5 | 8.5 | 9.0 |
| **Overall** | **7.7** | **8.4** | **8.0** | **7.9** | **8.3** |

## Option A: Violet refined (follows the current app)

Strengths
- It is clearly the evolution of the current app: the violet hero card on Home, the task list, and Original / Cleaned / Control panel / Parameters all survive. Chrome is cleaner than the original.
- It has the most complete state coverage after E and B (62 screens). I checked these extras in the PNGs: `i2p_names_confirm` (full 516-character old and new Destinations, Accept only after them), `viewer_network` (VPN / DNS / WebRTC "Not tested" chips and the plain scope text) and `i2p_stopping`. Honesty wording is preserved: no direct fallback, Not scanned, unverified provenance.
- Fail-closed viewer states pin Stop loading and a disabled Load page. The lock icon and the stated reason make the disabled state readable (viewer_starting).
- Kept and dropped use icon, word and tint (green check "Kept", red minus "Dropped"), so state is not colour alone. The Keep/Drop row buttons name their result.
- Tablet layouts are real two-pane layouts: clean (links and Control panel | parameters), viewer (page | "This viewer"), and the full DNS text in the side panel.

Defects
- The standing DNS warning is truncated by an ellipsis on the main viewer. At 100% it reads "DNS warning: page hints can use Android's res…" (viewer__phone-light). At 200% it is "DNS warning: pag… More" (viewer__phone-font200-light). It is the app's key honesty sentence, and for a user without TalkBack it is unreadable at the sizes where it matters most unless they tap More. Same on viewer_starting and i2p_stopping.
- The editor result card stacks four outlined buttons (Undo, Reset choices, Original link, Save to address book). At 320dp and 200% they form a tall column that pushes parameters off screen (clean__compact320-light shows one parameter row behind the dock). Parameters are the core task, and the DESIGN.md "3 rows above the fold" claim only holds at 100%.
- The dock mixes a filled "Share link" with two icon-over-label tiles, "Open (Tor)" and "Copy", at a much smaller visual weight (clean__phone-light). The route is only implied by a label suffix, so it is not clear that "Open" is a route-changing action.
- Every dropped row is a full pink-red fill with a red border. Five of them in a row is visually heavy, and the same red also means errors and Delete. Kept is a full green panel. Both lean on colour fill more than they need to.
- Inconsistent microcopy: "Occurrence 2 · query: Default: dropped. This does not classify it as tracking." (clean__phone-light) runs two colon-separated clauses together.
- Duplicated action on tablet: "Save to address book" appears in the result card and again in the Control panel (clean__tablet-light).
- The addressbook 200% render shows two topic chips checked (Privacy and No topic) while All is not. The 100% render shows All checked. It implies multi-select with no explanation, and the state differs between renders.
- Several `layout_height="40dp"` fixed heights exist (106 occurrences). I did not confirm which are interactive. The pills I checked at 32dp minHeight (i2p_inspector.xml:510 to 521) are non-interactive, so I do not count them as a defect.

Improvements to reach 9 or higher
1. Show the DNS warning in full (wrap, 2 to 4 lines) and keep More only for the extended text. Remove `maxLines`/ellipsize on that row.
2. Collapse the result card actions: keep Undo and Reset as one text-button row, move "Original link" into a header disclosure, and move Save into the dock overflow or the card header. At 320dp and 200% at least three parameter rows should be visible.
3. Make the dock consistent: put Share, "Open via Tor" and Copy in the same component, with the route named in text at every width.
4. Reduce kept/dropped fill. Use a neutral card with a coloured leading bar, the icon and the word.
5. Clean up the occurrence strings, drop the duplicate Save on tablet, and make the topic filter single-select or label it as multi-select.

## Option B: Clear cards

Strengths
- It has the most modern, calm and coherent look: warm paper, cobalt ink, small amber spark, rounded cards, a labelled four-tab bottom bar (Clean / Saved / Visit / Library) with a real selected state, and a rail on tablet (clean__tablet-light).
- The signature struck-through original link under the cleaned link (tablet) shows what changed without reading a table. The "Route: Tor" control is explicit, with "Route applies to all links. The viewer waits for Tor and never falls back to Direct." (clean__phone-light).
- Parameter rows are native switches (on = keep) plus a Kept/Dropped pill with icon. The switch, the pill and the word together are very clear, and the off switch has a visible boundary (clean__phone-dark).
- States are thorough. The 91 layouts include the Connecting steps list with check, hourglass and minus icons (viewer_starting), the debugger prompt with Keep waiting as the safe primary action (viewer_inspector), the Open online? route chooser (archive), and the transfer preview counts (addressbook_transfer).
- The settings text is concise and honest ("Its lookup route is not verified", the screen-protection limits panel).

Defects
- The 200% editor (clean__phone-font200-light) is almost entirely the result card: the title row, three pills, a four-line URL, Share/Copy/Save, Open via Tor and Route. Parameters start below the fold. The separate `clean_largetext` arrangement fixes this by collapsing the card. But that arrangement drops "Open via Tor", the route control and the original link from the screen. It leaves only Share, Copy and Save pinned (clean_largetext__phone-font200-light). So at 200% the most privacy-relevant action, opening via Tor, is not on the screen. The design relies on code choosing the variant at fontScale at or above 1.5.
- A green "Page loaded" pill with a check next to "Tor · Ready" (viewer__phone-light) could be read as a safety badge. The text says "Page loaded" and the DESIGN.md says page status covers the main page only. A neutral tone would be safer for a privacy app.
- At 200% the viewer header stacks three pills plus an amber strip over about half the screen (viewer__phone-font200-light).
- Home copy: "nothing is sent anywhere" (home__phone-light) is true for cleaning only. The app also visits, sends and receives. Scope it ("Cleaning stays on this phone").
- The bottom bar and a pinned decision bar stack on Library (library__phone-light): about 230px of fixed chrome at 100%, worse at 200%.
- The 28dp pill min-heights are fine for non-interactive pills. The interactive "Route: Tor" menu is a bare text button with no outline (clean__phone-light), so it does not read as a control.
- Several `minHeight=28dp` pills sit on rows that are tappable in tablet viewer ("37" request badge is part of Inspect, so that is fine).

Improvements to reach 9 or higher
1. Keep "Open via Tor" and a visible route label in the 200% layout (a pinned two-button bar: Share and Open via Tor, with Copy and Save in a menu).
2. Make Page loaded neutral (no green check), or add "main page only" in the pill text.
3. Collapse the 200% viewer header into one route line with a Details chip, as C and E do.
4. Give the Route control an outlined menu button, and scope the Home claim.
5. Combine the bottom bar and decision bar on Library, or put the decision in the card at large text.

## Option C: Route first

Strengths
- The route-first idea is expressed on every screen. "Tor selected · Change" on Home, "Opens via Tor (selected) ›" in the editor, and the Tor · Ready / Starting strip are always in words with an icon (home__phone-dark, viewer__phone-dark).
- The 3-step flow (Paste, Review, Act) with a clear lime primary and ink text is strong and simple. Parameter cards show "Dropped · query 1 of 5 · repeated name" with a leading coloured bar plus icon, and the Keep switch labelled "Keep" (clean__phone-dark). The Why? sheet is excellent, with a rule card, about-dropping, and a Keep/Drop segmented choice (clean_explain).
- The fail-closed state is very good: a step list (Connecting, Preparing, Load), a "No Direct fallback" panel, a "If Tor does not become ready" help, and a pinned Stop loading / locked Load page bar (viewer_starting).
- The honesty wording is the most careful of the set: "Not anonymous by itself", "Page DNS hints can use Android's resolver outside Tor, even with JavaScript off", "This confirmation does not promise safety or anonymity", and the library "excluded from backup · not encryption" lines.
- The I2P replace review gates Accept behind scrolling, with a visible reason (i2p_names).
- Contrast is the highest of the set (the lime on ink and white text pass AAA in the report). Light and dark are both complete, with a 1.5dp ink outline for the lime in light.

Defects
- Large-text, compact and tablet renders exist only in the dark theme (`phone-font200-dark`, `compact320-dark`, `tablet-dark`). Light is only verified at phone size. E and the others render 200% in the primary theme, but C's light theme at 200% is unseen.
- The expand-address icon buttons are `layout_height="40dp"` (18 layouts, for example screen_viewer_starting.xml, screen_viewer_requests.xml), below the 48dp target rule (BRIEF rule 9).
- "Step 2 of 3 · Review" with a progress bar also shows when the user arrives from Share (clean__phone-dark: "Arrived from Share · original is read-only"), where steps 1 and 3 never happened. The stepper is misleading in that entry.
- At 200% the viewer address is cut to "https:…ackers" (viewer__phone-font200-dark), and in the `largetext` variant the JavaScript and Network chips merge into a single "Details and JavaScript" chip. That hides the JavaScript state, which should always be in words on the surface (viewer_largetext__phone-font200-dark).
- Tablet viewer: the page area is a large grey rectangle with an unused lower half. The bottom bar is centred under the page only, not under the side panel (viewer__tablet-dark). The tablet editor leaves the lower-left empty.
- In light, the tonal "Copy" button is a pale lime that barely differs from the primary Share lime (clean__phone-light).
- Letter-spaced small-caps style labels ("Cleaned link", "Decide: keep or delete") are harder to read at small sizes.

Improvements to reach 9 or higher
1. Render the 200%, compact and tablet sets in light as well, and fix any failures found.
2. Raise the 40dp expand buttons to 48dp. Replace the stepper on Share entry with a one-line "From Share" label.
3. Keep the JavaScript chip separate at 200%, and show the host plus a Details chip rather than a truncated URL.
4. Tune the tablet viewer: bottom bar under both panes, and fill or remove the dead area.
5. Make light Copy a clear outlined/tonal neutral.

## Option D: Comic ninja

Strengths
- It is the most distinctive and friendly: a violet band with a yellow under-rule, an ink-outlined mascot, offset "print" shadows, and display italic only for headings (home__phone-light). The mascot poses carry meaning: calm tip (clean_empty), stop with a speech bubble (viewer_blocked).
- The content stays plain: monospace URLs, a plain body, and shipped wording. The status line "Tor: Ready · Scripts off · Page: Loaded · 37 requests" is one compact line (viewer__phone-light).
- Parameter rows are strong on state without colour. Each has a stamp with an icon (check "Kept", slash "Dropped") and an action button with a different glyph: "+ Keep" and "− Drop", never a check. That avoids confusing state and action (clean__phone-light).
- The decision panels are clear: "Keep or delete?" with Pending, quote, and Keep / Delete / Re-edit / Send live (library). The Receive offer panel with unverified filename and declared size is well structured (send_receive).
- The 320 and tablet layouts work. The tablet editor shows the full original, an inline Direct/Tor toggle and a dock aligned right (clean__tablet-light).
- The I2P review keeps the full 516-character Destination with Accept after it (i2p_review_add).

Defects
- At 200% the viewer status line is ellipsized: "Tor: Ready · Scripts off · …" and, in the starting state, "Tor: Connecting · Scripts…" (viewer__phone-font200-light, viewer_starting__phone-font200-light). The page-loaded state and request count are cut off. The design says the full text is spoken and repeated in Details, but the sighted large-text user loses the page state.
- Heavy display italic headings ("Clean a link", "Why was the second utm_source dropped?") reduce legibility at large sizes and for dyslexic users. The heavy black outlines and offset shadows compete with the content on dense screens (library, send_receive).
- viewer_starting omits the standing DNS warning that A, B and C keep in that state. The DNS limit is visible only after Tor is ready.
- At 200% the "Open via Tor" dock label wraps to two lines and the dock pushes against the bottom (clean__phone-font200-light). The "Tor: Connecting" label wraps beside "0:42 elapsed" in the progress card (viewer_starting__phone-font200-light), which is a little cramped.
- The address-book search renders as an empty box with a label above and no hint or icon (addressbook__phone-light).
- Fewer tablet adaptations: 9 w600 layouts, against B 14 and C 13.
- The mascot is on only some state screens, and "Roboto Black Italic" is a display face the app does not otherwise ship.

Improvements to reach 9 or higher
1. Let the viewer status line wrap to two or three lines at large text, instead of ellipsizing. Never hide page state.
2. Restore the DNS warning on viewer_starting and on every viewer state.
3. Replace display italic with upright bold for headings of more than one line, and soften the offset shadow on dense screens.
4. Fix the dock label wrap with a two-row dock at 200%, and add a search hint and icon.
5. Add w600 layouts for library, send_receive and the I2P screens.

## Option E: Zorro

Strengths
- It is the best-finished of the character options. The black band with a crimson and gold rule, gold actions, serif bold italic headings, and a Zorro mascot read as a coherent theme (home__phone-dark). The light Parchment theme is a complete companion and is rendered at 200%, compact and tablet in round-6-light (clean__phone-font200-light, clean__tablet-light).
- It fixed D's weak points. At 200% the viewer status line wraps to three lines instead of truncating, and the DNS strip wraps in full (viewer__phone-font200-dark). The compact and 200% renders are in both themes.
- Strong state coverage: 83 layouts, with extras such as `addressbook_edit_conflict`, `viewer_not_responding`, `viewer_ready_load`, `library_abandon`, `library_working` and `sharing_servers_saved`. viewer_not_responding disables Retry with a dashed outline, a lock icon and a reason ("Retry cannot help while the Tor service is not responding"), with Close viewer as the primary action.
- The I2P replace review pins a disabled dashed Accept with a stated reason above Cancel (i2p_names_replace). The pinned Keep / Delete bar for a pending library decision is clear (library).
- The honesty wording is kept, and the "Nothing was sent" claim is scoped to "No page request was sent".

Defects
- E reintroduced a check icon on the action buttons: a Dropped row shows "✓ Keep" next to its crimson "✂ Dropped" stamp, and a Kept row shows a "✓ Kept" stamp next to "⊖ Drop" (clean__phone-dark). The check now means both "this is kept" and "tap to keep". D deliberately avoided this ("never a check").
- At 200% the row layout breaks awkwardly. The "Drop" button drops under the "Kept · Query 1 of 5" line and sits alone on the left, away from the other row controls (clean__phone-font200-dark, clean__compact320-dark). The Undo / Reset / Original controls become a loose group of three different button styles.
- The Dropped stamp is white on crimson, and the design records a deliberate 2.25:1 to 2.6:1 "distinguishability" margin between danger red and the brand crimson stamp. That is not a WCAG failure, but the destructive "Drop oldest" and "Delete" use a near-identical red-orange to the brand crimson, so brand and danger are visually close (viewer_inspector, library).
- The dock puts a gold-filled "Copy" first and "Share" second. In every other option Share is the primary action. At 200% the "Open via Tor" label wraps to two lines (clean__phone-font200-dark).
- On tablet the viewer's bottom bar is centred across the whole width while the side panel sits above its left part, and the page area has a large empty dark block (viewer__tablet-dark).
- The Zorro mascot and serif italic may not suit every user, and a runtime Character switch is only described.

Improvements to reach 9 or higher
1. Use a different glyph for the Keep action (plus, or the word only) so a check always means state, as D does.
2. Keep Keep/Drop on the same row at 200% by moving the stamp and the action into a two-line header, or by using an icon-only 48dp action with a full spoken label.
3. Separate danger red from brand crimson.
4. Make Share the primary dock action, and rebalance the tablet viewer layout.

## Shared problems

1. **Warnings get truncated or hidden at large text.** A ellipsizes the DNS warning on the viewer, D ellipsizes the whole status line, and C and B merge or drop chips in their large-text variants. The BRIEF rule is "no clipped labels" at 200%; truncating the honesty text is worse than truncating a label.
2. **Large-text screens depend on code choosing a different layout** (B, C and E `*_largetext`). No resource qualifier exists for fontScale. Each design also drops features in that variant (B drops Open via Tor and Route). The designs should state which controls must survive in the large-text arrangement.
3. **Only a few screens get the 200% and compact320 renders.** The compact set is 4 to 7 screens per option. Library, address book, settings, the consent dialogs and the I2P screens at 320dp are unseen for most options. Czech and Russian string length is only checked on `stress_cs` for the editor.
4. **Editor action sets are crowded on phone.** Four or five actions (Share, Copy, Save, Open, Route, Undo, Reset, Original) compete in one card or dock in every option. B and C are best organised, A is the worst at 320dp.
5. **Pinned bars stack.** B stacks a bottom bar and a pinned decision bar (Library), A and D pin docks over scrolling content, and at 200% these consume a large share of the viewport.
6. **Tablet viewers are sparse.** The page placeholder leaves a large empty region in C, D and E. The side panel and the bottom action bar are not aligned in C and E.
7. **Light-mode and dark-mode checks are uneven.** C has dark-only 200%, compact and tablet. E has two sets. A, B and D have light 200% only. Dark at 200% and tablet was not rendered for those.
8. **Dependence on product decisions.** All options remove Exit, add a Theme setting, and rely on `stateDescription`, friendly rule names and display-time URL break insertion. These are flagged for the owner and are not counted against the designs.
9. **Not verifiable from renders:** TalkBack order, focus rings, live-region behaviour, indeterminate progress, and real WebView content. The mocks use a fixed progress bar and a placeholder page.

## Ranking

B (8.4), E (8.3), C (8.0), D (7.9), A (7.7). A is the closest to the current app and the most complete, but it is the most visibly improved-in-place, with the truncated DNS warning and the cramped 320dp editor. B is the most polished and simplest overall. E is the best of the character options. C is the clearest on routes, with the strongest contrast. D is charming but gives up legibility at 200%.
