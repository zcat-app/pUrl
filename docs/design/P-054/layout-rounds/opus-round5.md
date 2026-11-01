# P-054 layout round 5: independent whole-batch design review (Opus 5.5, medium effort, fresh context)

**Verdict: REWORK.** B Clear scores **8.0** against its 8.4 threshold and E Zorro scores **7.9** against 8.3. Neither meets its floor. The whole-batch feature and fidelity requirements are not yet supported.

Round 5 fixed the main round-4 blockers:
- **E compact Clean dock:** the cleaned link is visible again.
- **Compact viewer states:** the recovery action is pinned and the host name is readable.
- **Blocked screens:** the severity panel and the route checks list are added.
- **Evidence:** the Saved screen is rendered whole, and the Raw fixture now agrees with itself.

What still fails:
- **New B compact blocker.** At 320×480 with 200% text, the B bottom navigation wraps to two rows and covers about 42% of the screen. On Clean, this hides both the cleaned link and its actions, in every locale.
- **The inspector is far from both templates.**
- **Archive recovery and the forms consent dialog still fall short of the templates.**
- **Pending human choice 3 rests on a wrong factual premise** (finding F3).

This design verdict grants no runtime, final implementation or integration approval.

## 1. What I reviewed, and the limits

**Identity**
- Worktree branch `codex/p054-selectable-skins`, baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. The changes under review are uncommitted.
- `round5-final-input-digest.txt` records `bbd48b461849916b2658a7f3f9c5c7e807d67769426a43593854a6e78158ffb5` for `round5-final-source-manifest.sha256`. I did not recompute any hashes.
- The render inventory matches the brief (896 / 64 / 192 / 1024 / 385 / 240 / 192 / 1344). I used only `round5-frozen/`.
- Each `round5-final-{focused,resource,ordinary,debug,release,lint,androidtest}.log` ends in `BUILD SUCCESSFUL`.
- The test counts (40 focused, 4 resource, 1,260 ordinary) and lint (0 errors, 924 warnings) are as reported by Sonnet. I did not re-tally the XML.
- The APK hashes are as reported, not recomputed.
- Assembly and packaging are not runtime evidence.

**Documents read**
- `opus-round4.md`, in full
- `sonnet-round5.md`, in full
- `round5-compatibility-proposal.md`
- the AGENTS.md behaviour section
- SPEC B-3, lines 233–270

**Source read**
- `ViewerChecklist.java`, all of it
- `WebActivity.java`:
  - l.958–966 and l.1013–1022: checklist inputs
  - l.1967–1979: `updateNativeFormsNotice`
  - l.1981–2024: forms consent and `showNativeScriptExplanation`
  - l.518: wiring of the `native_forms_javascript` button
  - l.2725–2746: archive recovery
- `webview_activity.xml` l.10–31
- `ActualViewerSceneHostTest.java` l.100–229
- `ActualConsentDialogsHostTest.java` l.44–52
- `AddressTopicRecycleAdapter.java`: selection logic
- `b_part_bar_clean.xml`
- `ActualCoreScreensHostTest.java` l.39–103

**Current frozen images, viewed at full size**
- **Viewer scenes:**
  - B (clear-light-en-phone): `tor_blocked`, `page_ready_tor`, `page_ready_direct`, `archive_recovery`, `i2p_connecting`, `details_open_blocked`, `inspect_open`
  - B compact: `clear-light-en-compact320x480-font200-tor_blocked`
  - E light: `zorro-light-en-phone-tor_blocked`, `zorro-light-en-phone-i2p_limit`, `zorro-light-ru-compact320x480-font200-i2p_limit`
  - E dark: `zorro-dark-en-phone-tor_blocked`, `zorro-dark-en-phone-inspect_open`
- **Consent:** `clear-light-en-phone-forms`
- **Saved:** `clear-light-en-phone`
- **Library:** `clear-light-en-phone-raw`, `zorro-light-en-phone-send-setup`
- **Core screens:**
  - Clean (PurlActivity): `zorro-dark-ru-3`, `clear-light-cs-1`, `clear-light-ru-3`, `clear-dark-en-3`
  - Home (MainActivity): `clear-light-ru-1`, `clear-light-ru-3`, `zorro-light-ru-3`
- **Secondary:** `clear-light-en-phone-SharingServersActivity`
- **Bound resource render:** `clear-light-en-phone-dialog-debug-prompt`

**Original references compared**
- B round 6 (phone-light): `viewer_blocked`, `viewer`, `archive_recovery`, `viewer_form_consent`, `viewer_enable_js`, `viewer_inspector`, `i2p_visit`, `addressbook`, `library_raw_display`
- B round 6: `home__compact320-light`
- E round 6 light (phone-light): `viewer_blocked`, `send_setup`

**Not verified**
- **Images not opened:** most of the 4,337 frozen images. That includes:
  - most es/cs and dark variants
  - all wide frames
  - E Light Parchment Library and Saved
  - Names add/replace/delete
  - Guide, About, Settings and Visit at this round
  - Saved edit, transfer and overflow menu
  - Library Select, Post, opaque, limits and the chooser
  - Send/Receive progress, offer, expiry and cancel
  - console and save dialogs, and the archive-child launch
  - E inspector Response
- **Missing scenes:**
  - The final native Raw display cannot be rendered on the host.
  - There is no scene for a populated paused debugger queue.
  - There are no scenes for the I2P Names, bookmark-editing or transfer activities in the secondary set.
- **Runtime:** nothing ran. No lifecycle, controller or native admission, WebView, insets, BottomSheet, TalkBack, device hyphenation, real dialogs or system UI.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.3 | 8.2 |
| Simplicity / UX | 7.9 | 7.8 |
| Accessibility (presentation only) | 7.8 | 7.8 |
| Adaptive layout | 7.3 | 8.1 |
| Craft | 8.0 | 7.8 |
| Feature completeness / fidelity | 7.9 | 7.8 |
| **Overall** | **8.0** | **7.9** |
| Threshold | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Change from round 4:** B 7.9 → 8.0 and E 7.6 → 7.9.
- **E** gains most: its compact Clean and compact viewer now work.
- **B's adaptive score drops** because of the compact navigation (F1).
- **Both fidelity scores are capped** by the inspector (F2) and by archive recovery and consent (F4, F5).

## 3. Findings

### A. Round-4 findings, rechecked

| Round-4 finding | Status now | Evidence |
|---|---|---|
| **D1** E compact Clean | **Corrected** | `zorro-dark-ru-3-PurlActivity` shows the card title, counts and four URL lines, with a single 4-icon dock (Copy highlighted). |
| **D2** Compact viewer actions and host | **Corrected** | `clear-light-en-compact…-tor_blocked` shows Retry/Close pinned above an icon dock, and the host "example.invalid" is readable. `zorro-light-ru-compact…-i2p_limit` pins Cancel plus a dashed Load. |
| **D3** B blocked composition | **Largely corrected** | Page blocked heading, red severity panel, Route checks, Network details row, footnote and pinned bar are all present. |
| **D3** E blocked composition | **Largely corrected** | Red-outlined panel, mascot and checklist are present. |
| **D3** B I2P | **Largely corrected** | The Material progress track draws; the muted Load is pinned. |
| **D3** Archive recovery | **Still open** | See F4. |
| **C1** details-over-blocked "Loading…" | **Corrected**, new layout issue | The "Loading…" text is gone, but see F7. |
| **C2** Saved adapter-only | **Corrected** | The full screen renders with header, search, topic chips, tonal chips with icons inside, and bottom navigation. |
| **C3** Raw fixture inconsistency | **Corrected** | "Pending: 1,843,002 bytes" with grouping, a visible Keep reason, and Send muted. |
| **Remaining from round 4** | **Partly open** | The B pills now use vector icons. The E masthead still uses text glyphs ("! Tor: Blocked", "— Page: Not loaded", "✓ Tor: Ready"). The header path line, chevron and overflow menu are still absent. |

### B. Blocking findings

**F1. B compact bottom navigation wraps and hides content in the Clean result (new, blocking for B adaptive).**
- **Source:** `b_part_bar_clean.xml:10` (and its siblings `b_part_bar_{saved,browse,library}.xml`) uses a `Flow` with `flow_wrapMode="chain"` and wrap-content `B.NavItem` labels. This is the same mechanism round 4 flagged as D1 for E.
- **Images:**
  - `clear-light-ru-3-PurlActivity` (320×480 at 200%): the navigation becomes 2×2 and covers y≈562–960 of a 960-pixel frame (about 42%). Only "Очищенная ссылка" and the two count pills are visible. The URL and its Share/Copy/Save/Open actions are below the fold.
  - `clear-dark-en-3-PurlActivity`: it wraps 3+1 even in English, and only "https://www" is visible.
  - `clear-light-ru-3-MainActivity`: same pattern.
  - At 320×891 at 200% it wraps in cs and ru as well (`clear-light-cs-1-PurlActivity`, `clear-light-ru-1-MainActivity`).
- **Counterexamples:**
  - E has no bottom navigation, and `zorro-light-ru-3-MainActivity` is fine.
  - The original B `home__compact320-light` is only at 100% text and shows a single row.
- **Why the test passed:** `assertResultVisible` in `ActualCoreScreensHostTest.java:89–103` checks only against the Clean dock. It does not check the B navigation bar, so it misses this.
- **Fix:**
  - Apply the viewer's existing "dense" rule to the B navigation: icons only, with labels kept as content description and tooltip, and the checked item kept tonal. Alternatively, use one row with a smaller label size that can never wrap.
  - Extend the host assertion so the navigation height is at most about 15% on short screens, and so the first URL line and the first result action are visible, per locale and per skin.

**F2. The inspector and debugger presentation is far from both templates (fidelity, major).**
- **Images:**
  - `clear-light-en-phone-inspect_open` and `zorro-dark-en-phone-inspect_open` show a sheet titled "Network details", even though it was opened from Inspect.
  - The sheet contains:
    - a legacy "Enable Debug:" switch with a trailing colon
    - three raw buttons, with Run filled as the primary action while debugging is off
    - an empty "Console log" box
    - a "Request" card with "Type:" and "URL:" labels
- **Template (B `viewer_inspector`):**
  - an "Inspector" title with a Requests/Console/Debugger segmented control
  - a paused-queue list with a "Next" marker and position numbers
  - Step / Drop oldest / Run all, debug off, with icons
  - a "Pause new requests" row explaining that time passing never sends or drops requests
  - the 60-second prompt shown inline
- **No existing feature is lost.** The debugger, console and request/response views exist, and the prompt dialog renders (`renders-bound/…dialog-debug-prompt`).
- **But the main debugger behaviour (P-029) is still wrapped in pre-skin presentation:**
  - A filled Run while debugging is off misstates which action is primary.
  - The never-by-time guarantee appears only in the dialog.
- **Fix:** restyle the existing controls into the template's structure without changing any command:
  - a correct sheet title for Inspect
  - a segmented section control over the existing panes
  - Pause as the switch row, with the explanation in the row
  - Step/Drop/Run as secondary actions with icons, and none emphasised while debugging is off
- **Add scenes for:** a populated paused queue and Response. Both are presentation-only, with fixture queue data.

**F3. Pending human choice 3 ("JavaScript off ›") is based on an incorrect premise.**
- **The premise:** the proposal says "No viewer command changes scripts after load (only the Tor consent dialog)" and offers either a new command plus a SPEC question, or a status-only pill.
- **What the source shows:**
  - `WebActivity.java:518` wires `native_forms_javascript` to `showNativeScriptExplanation(true)`.
  - `WebActivity.java:1999–2018` shows the "Enable JavaScript" dialog. Its explanation includes the Tor/I2P warning. On confirmation it sets `sessionJavaScriptEnabled`, suspends native forms, does not reload, and shows a "Reload to use scripts" message.
  - SPEC B-3 (l.252–255) already requires "an adjacent option to enable JavaScript for this viewer".
  - The original B `viewer_enable_js` template is exactly this dialog, opened from the "JavaScript off ›" pill.
- **Consequence:** the B pill can forward to this existing command under its existing guards (`resumed`, not an import, scripts not already effective), and keep the existing adjacent button. That needs no new authority and no SPEC amendment.
- **Remaining risk:** the WebRTC-incapable-engine rule ("JavaScript stays off") must apply exactly as it does for the existing button. Confirm that `configureViewer` enforces it for both entry points.
- **Request:** root should correct the premise of the pending question before the human decides. This review does not make the product decision.

**F4. Archive recovery still falls short of the template (fidelity; partly tied to pending choice 2).**
- **Image:** `clear-light-en-phone-archive_recovery`.
  - The card heading "Offline snapshot" is followed by a body paragraph.
  - The status line reads "Display local snapshot", directly above a filled button with the same label.
  - Then "Open a saved page to list its links." over "Links — open online".
  - There is no Offline snapshot pill and no JavaScript-off pill. Buttons have no icons, and the dock still offers Reload.
- **The duplicated label is production, not a fixture artifact:** `WebActivity.java:2736` sets `archive_recovery_status` to `R.string.archive_local_display`, the same string as the `archive_display_snapshot` button (`webview_activity.xml:26`).
- **The "Open a saved page to list its links." line is likely a fixture artifact:** the host never calls `archiveLinks.replace`.
- **Fix:**
  - Give the status line its own neutral explanatory string. Option A in the proposal does not require the word "cancelled".
  - Move the "Offline snapshot" source to the header pill row.
  - Add the template's icons.
  - Disable or explain Reload in this state (carried over from round 4).
  - Surfacing the existing `open_archive` command in the panel is ordinary presentation. The "cancelled" wording waits on human choice 2.

**F5. The forms consent dialog does not match the B template (fidelity).**
- **Image:** `clear-light-en-phone-forms` shows a left-aligned title with a warning icon, one 9-line paragraph in a yellow block, a filled Enable button and an outlined Cancel.
- **Template:** `viewer_form_consent` has a centred form icon and title, a one-line lead, three facts each with an icon (inspection / cookies-redirects / future-only), and a text-style Cancel.
- **Source:** `WebActivity.java:1984` passes `setMessage(R.string.native_forms_warning)`, so it is a single string.
- **Fix:** split the existing text into a lead line and three fact rows in all four locales. The meaning and consent behaviour stay the same. The same treatment applies to the JavaScript-enable dialog, which in production uses a `setMessage` concatenation.
- **Limitation:** the consent renders use a mirrored builder (`ActualConsentDialogsHostTest:44–52`), not the production dialog instance.

### C. Bound-state, evidence and craft findings

**F6. The Tor scene fixtures hide a notice production shows.**
- **Source:**
  - `ActualViewerSceneHostTest.java:117–118` hides `native_forms_notice`.
  - It shows it again only for PAGE_READY_DIRECT (l.151).
  - Production `updateNativeFormsNotice` (`WebActivity.java:1970`) shows it whenever the viewer is not an import and scripts are not effective. That includes Tor page-ready, connecting, blocked and I2P with scripts off.
- **Effect:**
  - The B and E Tor and I2P frames understate how full the production stage is.
  - The 40% notice cap and the compact first frame are not demonstrated with DNS warning + forms notice + pills together.
  - Unverified until fixed; there is no evidence yet that this is a production layout defect.
- **Fix:** mirror production visibility in the fixture, and recheck the cap and the first frame at phone, 200% and compact sizes.

**F7. With details open over a blocked page, the screen shows a blank band and duplicate titles.**
- **Image:** `clear-light-en-phone-details_open_blocked`.
  - The stage scroller stops at about 50%, cutting the severity panel mid-sentence.
  - Below it, a blank white body band about 200 px tall sits above the sheet.
  - The sheet title "Network details" repeats as the heading of its first card.
  - The VPN line still uses a "○" text glyph.
- **Fix:** collapse the empty body when the sheet is open over a state scene, and drop the duplicate inner heading.

**F8. Blocked screens show two different red explanations.**
- **Images:** B and E `tor_blocked`. The route band reads "Tor: Blocked / Preparing this viewer's native route timed out" while the panel says "Tor did not become ready in time" and the checklist says "Tor service not ready".
- **Source:** the fixture appends `viewer_route_timeout` (l.182) while passing `routeFailed=false` with a FAILED engine (l.176). This may be a fixture combination; I have not established that production produces both together.
- **Visible issue either way:** two separate red blocks give the reason twice. In the template, the band is only a pill.
- **Fix:** make the fixture inputs consistent. In B state scenes, reduce the route band to the pill, as in the template, and leave the explanation in the panel.

**F9. In Raw, Delete is the only emphasised action.**
- **Image:** `clear-light-en-phone-raw`. With Keep disabled, "Delete pending content" is the only filled button, in red.
- **Template:** `library_raw_display` uses a red text button for Delete.
- **Fix:** use the text or outlined destructive style, so the screen does not invite deletion while waiting for display.
- **Unverified:** the Display action and the final native presentation.

**F10. E Send setup is still denser than its template.**
- **Image:** `zorro-light-en-phone-send-setup`. The joined segmented control is now correct. Still present:
  - the "Send live" title repeats the segment label
  - an extra "Direct" badge
  - four stacked panels (Receive hint, warning, TLS, servers) before the item card
- **Template:** `send_setup` has the Sending card first, plain prose, the session card, and a disabled-with-reason Confirm.
- **Fix:** reorder so the item comes first. Turn the TLS and servers text into small footnotes, as in the template.

**F11. Smaller issues**
- **E masthead:** the "· —" double glyph ("I2P: Connecting · — Page: Not loaded").
- **E mascot:** larger than in the template.
- **Retry/Close icons:** absent in both skins; the B and E templates have them.
- **B I2P card:** still shows the "◌" glyph and repeats the header pill. The DNS warning comes before the card, where the template puts it after.
- **Saved:**
  - All topic chips appear checked at once. This is faithful to the existing multi-select behaviour in `AddressTopicRecycleAdapter` and is acceptable.
  - The search field has no search icon.
  - The topic is still repeated on each card.
  - Timestamps include seconds.
- **Sharing servers:** neither radio is visibly checked in `clear-light-en-phone-SharingServersActivity`. Check the bound selection state before calling it a defect.

### D. Authority check
Every new or moved control I examined forwards to an existing command, with its id and listener unchanged:
- pinned Retry/Load/Close and I2P Start/Cancel/Load
- the Network details row
- the checklist, which only reads state

`ViewerChecklist` never marks an unreached step as done (`ViewerChecklistTest`). I found no feature removal and no change to route, consent, lease, reader or storage authority.

## 4. Final design verdict

**REWORK.** B 8.0 < 8.4 and E 7.9 < 8.3.

Required before round 6:
1. **F1:** B compact navigation, with a host assertion that covers it.
2. **F2:** inspector and debugger structure.
3. **F4 and F5:** archive recovery and consent composition.
4. **F6:** a Tor fixture that matches production, then recheck the notice cap and compact first frames.
5. **F3:** correct the premise of pending choice 3 for the human. The existing per-viewer Enable JavaScript command and SPEC B-3 already support the template's pill.

Pending human choices 1 and 2 remain undecided, and nothing here assumes an answer. This verdict grants no runtime, device, TalkBack, final Astra/high review or integration approval.