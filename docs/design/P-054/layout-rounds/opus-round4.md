# P-054 layout round 4: independent whole-batch design review (Opus 5.5, medium, fresh context)

**Verdict: REWORK.** B Clear scores **7.9** against its 8.4 threshold and E Zorro scores **7.6** against 8.3. Round 4 fixes the main structural problem from round 3: blocked, recovery and I2P states now get the whole stage instead of a 45% cap next to an empty page. It also adds most of the missing design entries:
- B "Send a kept item"
- E Send/Receive selector and grouped "This session" card
- Saved overflow menu
- full I2P scenes and consent icon hierarchy

What still fails:
- **E compact Clean has regressed.** At 320×480 and 200% text, ru and cs show no link at all.
- **Compact viewer states show no usable content.** The 320×480/200% viewer frames show neither the state panel nor its actions.
- **Template fidelity is still low** in the blocked, I2P, archive-recovery and Saved screens.
- **Several key states rest on test fixtures that disagree with themselves or with production,** so they are not reliable evidence.

This verdict grants no runtime, final implementation or integration approval.

## 1. What I reviewed, and the limits

**Identity**
- Worktree: `codex/p054-selectable-skins`, baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. The changes under review are uncommitted.
- Digest `ab37637790ac7363951ddbd767b2899815dc905ddd9483d6da1435882bf0db72`, as recorded in `.scratch/P-054-layout-rounds/round4-final-input-digest.txt`.
- The render inventory (`round4-final-render-inventory.txt`) dates every current render directory to the final chain (02:16–02:21), except `renders-bound` (02:06).
- `round4-final-focused.log` ends with `BUILD SUCCESSFUL`. I did not re-run anything. The counts 40 focused / 4 resource / 1255 ordinary tests and 0 lint errors (940 warnings) are as reported by Sonnet.

**Documents read:**
- `sonnet-round4.md` (in full)
- `opus-round3.md`
- `round3-reassessment.md`
- `root-round4-correction-notes.md`
- the AGENTS.md behaviour section

**Source read:**
- `ViewerPresentation.java` (all of it)
- `webview_activity.xml` lines 20–37 (stage, online actions, archive panel, body, details sheet)
- `PurlActivity.java:106–108` and `e_clean_dock.xml` (Flow `chain` with `setMaxElementsWrap(2)`)
- `PrivateLibraryActivity.java:353–356` and `612–636` (raw Keep/Send/Display gating)
- `ActualViewerSceneHostTest.java:101–174` (scene binding)
- `ActualSavedPopulatedHostTest.java` (all of it)
- `AddressBookActivity` search, and grep results for the glyph-prefixed status strings in `values*/strings.xml`

**Current images, viewed at full size:**
- **Viewer, phone en:**
  - B (clear-light): `tor_blocked`, `page_ready_tor`, `i2p_connecting`, `archive_recovery`, `details_open_blocked`
  - E (zorro-light): `tor_blocked`, `i2p_connecting`
  - E (zorro-dark): `inspect_open`
- **Viewer, compact 320×480 at 200%:**
  - `zorro-dark-ru` `page_ready_tor`
  - `clear-light-cs` `tor_blocked`
  - `zorro-light-ru` `i2p_limit`
- **Viewer, wide:** `clear-light-en-wide-details_open_blocked`
- **Consent:** `clear-light-en-phone-js`
- **Library:**
  - B (clear-light-en-phone): `library`, `chooser-tile`, `raw`
  - E: `zorro-dark-en-phone-raw`, `zorro-light-en-phone-send-setup`
- **Saved:** populated `clear-light-en-phone` and `zorro-dark-en-phone`
- **Other screens:**
  - Secondary: `zorro-dark-en-phone-AboutActivity`, `clear-light-en-phone-VisitActivity`
  - Core: `clear-light-en-0-MainActivity`, `zorro-dark-en-0-SettingsActivity`
  - Clean: `zorro-dark-ru-3`, `zorro-dark-cs-3`, `clear-light-ru-3`, `zorro-light-en-3` and `zorro-light-es-1` (PurlActivity)
- **Route sheet:** `clear-light-en-0-default-tor`

**Original final references compared:**
- B round 6: `viewer`, `viewer_blocked`, `viewer_js_consent`, `i2p_visit`, `library`, `archive_recovery`, `addressbook`
- E round 6 light: `viewer_blocked`, `i2p_visit`, `send_setup`, `library_raw`

**Not verified:**
- **Images I did not open:** most of the roughly 4,300 images. That includes most dark-mode and es/cs variants, most wide frames, the E Light Parchment Library/Saved frames, Names add/replace/delete, the Guide, Sharing servers, Saved edit/transfer, Send/Receive progress, expiry, cancel and opaque, Library Select/Post, and the console/save/archive-child dialogs.
- **Runtime:** nothing ran. No WebActivity or I2pVisitActivity lifecycle, controller or native admission, real WebView, window insets, BottomSheet, TalkBack, device hyphenation or real dialog windows. The scene, consent, Library and Saved images are fixture or presenter renders.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.2 | 8.0 |
| Simplicity / UX | 7.9 | 7.6 |
| Accessibility | 7.6 | 7.4 |
| Adaptive layout | 7.5 | 6.9 |
| Craft | 7.8 | 7.5 |
| Feature completeness and fidelity | 7.9 | 7.7 |
| **Overall** | **7.9** | **7.6** |
| Threshold | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Change from round 3:** B 7.7 → 7.9 and E 7.4 → 7.6.
- At standard phone size the viewer, I2P and Library states are now coherent.
- The score is pulled down by:
  - compact and 200% layouts, including the E Clean regression
  - remaining template-fidelity gaps in the state screens
  - key states (Saved screen composition, Raw display, details-over-blocked) that are only shown by inconsistent or partial fixtures

## 3. Findings

### A. Round-3 findings, rechecked

**C1. Privacy warning and recovery content clipped: corrected at phone and wide sizes; still poor at compact.**
- **Source:** `ViewerPresentation.plan/apply` (l.38–66). In a state scene the scroller takes the whole stage and the body is hidden. With a page shown, the notices take at most 40% of the stage.
- **Images:** `clear-light-en-phone-tor_blocked` and `zorro-light-en-phone-tor_blocked` now show the whole DNS warning, the message, Retry and Close. There is no empty page pane.
- **Compact remains, see D1.**

**Item 1. B tonal pills and host title: partly corrected.**
- **Corrected:** the pills are tinted by severity (green Ready/Loaded, red Blocked) and the host title is shown.
- **Remaining:**
  - The state prefix is still a text glyph from the shared strings ("✓ Tor: Ready" at `values/strings.xml:658`, "!", "—", "◌"), not B's vector icon pills.
  - "Scripts off" is a neutral pill. In the template it is the "JavaScript off ›" control.
  - The DNS strip has no warning icon and no chevron.
  - The header shows a "Preview" overline. The template shows a host plus path line, the disclosure chevron and the overflow menu.

**Item 1, E masthead with separators: corrected at phone size.** At compact sizes the separators can start a wrapped line ("· Скрипты выключены" in `zorro-light-ru-compact…-i2p_limit`).

**Item 3. Consent hierarchy: corrected enough.** `clear-light-en-phone-js` has a warning icon, a tonal body and a filled recommended choice. It is still flatter than the template, which has a lead sentence, a secondary note and a separate warning panel, and its Cancel is outlined rather than a text button.

**Item 5, B "Start" shown enabled while disabled: corrected.** B's I2P Load is muted (`clear-light-en-phone-i2p_connecting`). The B route-sheet Tor radio now draws checked (`clear-light-en-0-default-tor`).

**B1. B Send tile: implemented.** `chooser-tile` uses real rows and its text says nothing is sent from the list. I accept the mapping onto `session.open(item)`.

**B2. E segmented selector and grouped "This session" card: implemented.** In `zorro-light-en-phone-send-setup`, however:
- The segments are two separate outlined boxes. The template's joined control with a tonal checked fill is not reproduced.
- The title "Send live" repeats the segment label.
- Four stacked panels (Receive hint, warning, TLS, servers) come before the item, so the screen is denser than E's `send_setup`.
- The disabled-with-reason treatment of Confirm (dashed button with an hourglass reason) is not shown in this state.

**Item 7. Saved overflow: functionally implemented, composition unverified.** See C2.

### B. New and remaining blocking findings

**D1. E compact Clean dock: regression, blocking.**
- **Source:** `PurlActivity.java:107–108` calls `setMaxElementsWrap(2)` on a Flow with `flow_wrapMode="chain"` and wrap-content items (`e_clean_dock.xml:28`). This only caps the number per row. Long localized 200% labels still wrap one or two items per row.
- **Images:**
  - `zorro-dark-ru-3-PurlActivity` (320×480 at 200%): the dock is four single rows and fills everything below the header. The cleaned link card is not visible at all, so the user cannot see the link that Copy, Share, Save and Open act on.
  - `zorro-dark-cs-3`: rows of 2+1+1. Only the card's title line is visible.
  - `zorro-light-es-1` (phone at 200%): rows of 2+1+1.
  - `zorro-light-en-3` does get 2×2. That is the counterexample showing the claimed 2×2 depends on locale.
- **Required fix:** a true fixed 2×2 grid (`aligned` mode or a GridLayout of equal columns, with the label beside or under the icon). Add a test that asserts, per locale, how much of the result card stays visible.

**D2. Compact viewer state scenes show no actionable content, blocking for adaptive scores.**
- `zorro-light-ru-compact320x480-font200-i2p_limit`:
  - The visible stage holds only the masthead status band.
  - The Limit panel, DNS warning, Cancel and Stop are all below the fold.
  - The two-row dock (Reload/Save/Inspect/Details, with three-line hyphenated labels) takes about 40% of the height.
- `clear-light-cs-…-tor_blocked`: Retry is not visible in the frame. The red route reason takes the stage, while the non-recovery dock is fully visible.
- `zorro-dark-ru-…-page_ready_tor`: about two status lines are visible. The DNS warning is entirely off-screen.
- **Host title:** it is middle-ellipsized to "exam…valid" in every compact frame. The destination host is the main identity cue, and it is unreadable while the "Просмотр/Náhled" overline takes a line of its own.
- **Reachability:** the tests prove scroll reachability, but the first frame of a blocked or limit state gives no clue of the state's action.
- **Required fix:**
  - In state scenes, pin the primary recovery action (Retry/Cancel/Stop) or the template's Retry/Close bar.
  - At compact sizes, drop the overline before ellipsizing the host.
  - Consider a denser compact dock for state scenes.

**D3. Template-fidelity gaps in state screens: major.**
- **B blocked** (against `viewer_blocked`):
  - no "Page blocked" heading
  - no red severity panel inside the card
  - no "Why it is blocked" checklist, and no Network-details card
  - Retry is an inline button rather than the pinned Retry/Close bar
- **E blocked:**
  - the message sits in a neutral card, not the red-outlined "⊘ Blocked" panel
  - no mascot, no button icons, and no "There is no direct fallback" footnote
- **B I2P connecting** (against `i2p_visit`):
  - the progress bar draws as blank space
  - no stage heading ("Connecting: Establishing tunnels"); the header reads "I2P visit" over "I2P: Connecting"
  - no pinned Cancel/Load bar; the Reload/Save/Inspect dock is shown instead
- **E I2P:** the Load button is solid rather than dashed with an hourglass, the Limit heading is missing on the warning, and the "Route details" row is missing.
- **Archive recovery** (against B `archive_recovery`):
  - the header says "Preview / synthetic-snapshot.mht", not "Saved page" with the Offline snapshot pill
  - there is no "Online visit cancelled" heading and no "Import again" action
- These do not remove features, since the controls exist. But they are the composition features of the selected designs.

### C. Fixture and evidence problems (the source guards I checked)

**C1. The `details_open_blocked` scene shows "Loading …" under "Page: Not loaded".**
- **Images:** `clear-light-en-phone-` and `-wide-details_open_blocked`.
- **Cause:** a fixture artifact. `ActualViewerSceneHostTest.java:131–132` hides `activity_web_view_loading` for TOR_BLOCKED but not for DETAILS_OPEN_BLOCKED. `plan()` sets `bodyVisible = sheetOpen` (l.41) because the sheet lives inside `viewer_body` (`webview_activity.xml:32`).
- **Production:** `WebActivity` hides `loadingView` on several paths (l.901–922, l.1041), so I am not reporting a production defect.
- **Consequence:** the scene does not establish what production shows. In the same render, Retry is cut by the fade at the 50% scroller edge.
- **Fix:** correct the fixture, then re-check reachability with the sheet open.

**C2. Saved populated: adapter-only render.**
- **Source:** `ActualSavedPopulatedHostTest.java:80–89` draws a bare RecyclerView inside a VisitActivity host.
- **Images:** the cards run edge to edge, with no Saved header, search, topic filter chips or bottom navigation.
- **Unverified:** the whole populated Saved screen composition, card margins, and the onion/I2P type-chip treatment (out of frame).
- **Visible issues:**
  - a blank line between the title and the URL when the description is empty
  - the topic is repeated on every card under its group header
  - B type chips are neutral with the globe outside the chip, rather than a tonal chip with the icon inside
  - E rows have no type icon
  - two 48dp circular buttons per row (overflow plus direct Delete), which crowds long titles in E

**C3. The Library Raw scene is not internally consistent.**
- `clear-light-en-phone-raw` and `zorro-dark-en-phone-raw` show:
  - "Pending: 0 bytes" while a 1,794,791-byte page is pending
  - Keep disabled while Send live is enabled
  - no "Display page" action
- **Source:** `PrivateLibraryActivity.java:622–623` adds the Display action only when `session.raw != null`. The host has no native engine.
- **Unverified as a result:** Raw display, final native presentation and the Keep readiness reason.
- **Missing reason:** a disabled Keep has no visible reason, which the designs require for disabled-with-reason.
- **Number formatting:** byte counts are unformatted ("1794791 bytes"). Both templates use locale grouping.

### D. Other observations
- **Archive recovery dock:** it keeps Reload/Save. This preserves existing commands and is not an authority issue. Because the message says nothing will be reloaded, it is confusing; label or disable Reload with a reason.
- **Visit:** the selected route segment has no check or route icon, which B's segmented-control rule requires.
- **Unchanged and good:** Home, About, Settings and Visit at phone size look appropriate. E About now renders.

## 4. Final design verdict

**REWORK.** B 7.9 < 8.4 and E 7.6 < 8.3. The whole-batch fidelity requirements are not supported. These are the blockers:
1. **E compact Clean** hides the result in ru and cs.
2. **Compact viewer state scenes** show no state action and an unreadable host.
3. **State-screen template fidelity:** the blocked, I2P and archive-recovery compositions, and the B icon pills.
4. **Evidence:** the Saved screen composition is unrendered, and the Raw and details-over-blocked fixtures are inconsistent, so those features cannot be scored as faithful.

No feature removal or authority change was found. Every new entry I checked maps onto existing commands. This design verdict grants no runtime, final implementation or integration approval. Device, TalkBack and system-UI acceptance and the fresh Astra/high review are still outstanding.