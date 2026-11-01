# P-054 layout round 8: independent whole-batch design review (Opus 5.5, medium effort, fresh context)

**Verdict: REWORK.** B Clear scores **8.3** against its 8.4 floor, and E Zorro scores **8.2** against 8.3. Neither meets its floor, and whole-batch adaptive fidelity is not yet supported.

The approved compact warning is implemented faithfully at phone, 200% and wide sizes. Most round-7 findings (H2–H6) are corrected. What remains is in the large-text viewer and inspector:
- On the loaded page at 200%, very little of the page is left visible.
- B's large-text template features are missing.
- At large text, the inspector commands sit below the first frame.
- B's inspector section labels are truncated at 200%.

This design verdict grants no runtime, final implementation, Astra/high or integration approval.

## 1. What I reviewed, and the limits

**Identity**
- Branch `codex/p054-selectable-skins`, baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. The work is uncommitted.
- `round8d-approved-input-digest.txt` records `9c6c000fe37aa60a95627da812aa20701dc216c1fe93fa42b451116718c4c907`. `round8d-approved-manifest-unchanged.txt` contains `0`.
- `round8d-approved-artifact-sha256.txt` lists:
  - debug `b60a6a15…6a7`
  - unsigned release `78fdf6b3…bfe`
  - androidTest `37f7aa43…4d56`
- I did not recompute any hash. `round8d-approved-chain.out` is empty.

**Results I checked myself**
- All seven `round8d-approved-{focused,resource,ordinary,debug,release,lint,androidtest}.log` files contain `BUILD SUCCESSFUL`.
- The focused XML has 16 suites that add up to **41 tests with 0 failures, errors or skips**.

**Reported, not re-tallied:** the 1,260 ordinary tests, the 4 resource tests, lint at 0 errors / 918 warnings, and the DEX-string checks.

**Evidence limit:** Sonnet reports deleting the early `round8-scene*.log` files. Only their exit codes and Sonnet's notes remain. The round-8d iterations are said to be preserved; I did not open them.

**Documents read**
- In full: `sonnet-round8.md` and `opus-round7.md`.
- SPEC U-3 l.1105–1139, including the new clarification at l.1131–1139.
- B `DESIGN.md` l.205–324.

**Source read**
- `ViewerPresentation.java` l.14–308 and l.625–734: plan/apply, `arrangeNoticeOrder`, `showPrivacy`, `syncPrivacyDetails`, `arrangeStatusBand`, `trimSeparators`, `arrangeFormsNotice`, `bindHeader` and `arrangeTaskBar`.
- `ViewerPresentation.java` l.773–830: `bindInspectorSections` and the consent body.
- `WebActivity.java` l.420–434 (the details toggle) and l.879–904 (`updateTorPanel`).
- `I2pVisitActivity.java` l.95–116.
- The lead and full warning strings in all four locales. Each lead is an exact sentence prefix of its full warning.
- `ActualViewerSceneHostTest.java` l.395–594: the first-frame, compact-warning, inspector, separator and state-order assertions.
- The source diff at l.2275–2304 and l.3034–3043. The `updateTorPanel` visibility expressions are unchanged.
- The `E.Widget.Purl.Button.Text` style and `e_bookmark_transfer_activity.xml:22`.

**Current images inspected (`round8d-approved-frozen/`, full size)**
- **Viewer, loaded page:**
  - `clear-light-en-phone-page_ready_tor`, `zorro-dark-en-phone-page_ready_tor`
  - `clear-light-ru-font200-page_ready_tor`, `zorro-dark-es-font200-page_ready_tor`
  - `zorro-dark-ru-compact320x480-font200-page_ready_tor`, `zorro-light-ru-wide-page_ready_tor`
- **Viewer, details and states:**
  - `clear-light-en-phone-details_open_blocked`, `zorro-dark-en-font200-details_open_blocked`
  - `zorro-dark-en-phone-i2p_limit`, `clear-light-es-phone-i2p_limit`, `clear-dark-cs-phone-tor_blocked`
- **Viewer, inspector:** `zorro-dark-cs-phone-inspect_paused`, `clear-light-en-phone-inspect_paused`, `clear-light-ru-font200-inspect_paused`, `clear-dark-en-font200-inspect_paused`, `zorro-light-ru-font200-inspect_paused`
- **Library:** `zorro-light-cs-phone-{raw,opaque}`, `clear-light-ru-font200-post`, `clear-light-ru-phone-library-limits`
- **Saved:** `zorro-light-es-phone-{saved-transfer,saved-delete-confirm}`
- **Core:** `clear-light-ru-2-MainActivity` (wide), `clear-light-ru-2-PurlActivity` (wide), `zorro-dark-cs-1-MainActivity`
- **Consent:** `zorro-light-cs-phone-forms`
- **Measurements:** `dense-320x480-font200-limits.txt` (all 64 lines)

**Originals compared**
- B round 6: `viewer_largetext__phone-font200-light`, `viewer_inspector__phone-light`, `viewer_inspector__phone-font200-light`
- E round 6: `viewer_largetext__phone-font200-dark`
- E round 6 light: `viewer_inspector__phone-font200-light`

**Not verified this round**
- **Saved:** the Saved list and overflow, and the editor at 200%.
- **Names:** the I2P names list.
- **Library:** Select, the chooser and the empty state.
- **Live transfer:** Send, Receive, live offer, expiry and cancel.
- **Viewer:** the archive-recovery, archive-child, console and save dialogs; JS choice; Direct.
- **Secondary:** About, the Guide and Settings.
- **Route sheet:** all frames.
- **Modes and locales:** most dark/light × locale pairs.
- **Font scale 1.3–1.5:** this range has a separate code path (`arrangeTaskBar` 2×2 dock, `PAGE_SHARE_LARGE`), and no host profile renders it.
- **Runtime:** none. That covers the tap forwarding, the TalkBack reading of the content description, insets, dialogs and the WebView.
- **Legacy renders:** `renders-bound` frames were not used as evidence.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.6 | 8.5 |
| Simplicity / UX | 8.3 | 8.2 |
| Accessibility (presentation only) | 8.1 | 8.0 |
| Adaptive layout | 7.9 | 7.9 |
| Craft | 8.4 | 8.3 |
| Feature completeness / fidelity | 8.3 | 8.3 |
| **Overall** | **8.3** | **8.2** |
| Floor | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

**Change from round 7:** B stays at 8.3 and E goes from 8.1 to 8.2.
- **Gains** come from the template-form warning (phone and wide now match both templates), the I2P state order, E's large-text status band and inspector hierarchy, and the localization and craft fixes.
- **Both skins are held back** by the large-text trade-off: the page is squeezed off the loaded page, and the inspector commands are off-frame.
- **B is additionally held back** by its missing large-text arrangements and truncated inspector sections.

## 3. Findings

### A. Round-7 findings, rechecked

| Round-7 finding | Status now | Evidence |
|---|---|---|
| **H1** Warning / large text | **Warning corrected; a new viewport cost (J1)** | `showPrivacy` (`ViewerPresentation.java:158–188`) draws the lead and sets the complete string as the content description. A tap forwards to the existing toggle (`WebActivity.java:426–434`). `viewer_privacy_full` is synced to the notice's visibility (l.191–194). The `updateTorPanel` visibility rules are unchanged (diff l.3034–3043). Images: the lead is whole in `clear-light-ru-font200`, `zorro-dark-es-font200` and `zorro-light-ru-wide`, and the full warning heads Details in `clear-light-en-phone-details_open_blocked` and `zorro-dark-en-font200-details_open_blocked`. At 320×480 at 200% the lead is cut in 5 of 8 locale/skin cells (B cs/es/ru, E es/ru), as measured in the limits file. |
| **H2** I2P state order | **Corrected** | In `zorro-dark-en-phone-i2p_limit` and `clear-light-es-phone-i2p_limit`, the attempt/limit line, the limit warning and the Load reason come before the route checks. Cancel and Load stay pinned. |
| **H3a** E large-text status | **Corrected** | `zorro-dark-es-font200` shows a one-line "Tor: Listo ›" (l.204–238). The description and live region keep the full status. |
| **H3b** E inspector emphasis | **Corrected at phone size** | `zorro-dark-cs-phone-inspect_paused` shows a filled Step, a danger Drop and Run on its own full-width row. |
| **H4** JS-choice fixture | **Corrected per the source** | One effective-JS input drives both the pill and the forms notice. I did not re-image this scene. |
| **H5** es "Descargar" | **Corrected** | A guard is at test l.531–532. |
| **H6** Small gaps | **Corrected** | The separators, the B DNS icon, the dimmed forced-route radios and Decline now matched B's Delete. The route-sheet and offer frames were not re-imaged. |

### B. Blocking findings

**J1. On the loaded page at large text, the page is squeezed to a small strip (both skins; adaptive, UX, fidelity, accessibility).**
- **Images:**
  - `clear-light-ru-font200-page_ready_tor`: the page area runs from about y 1405 to y 1530 of a stage from y 112 to y 1530. That is roughly **9%**.
  - `zorro-dark-es-font200-page_ready_tor`: about **22%**.
  - Both templates (`viewer_largetext__phone-font200-*`) keep about **50%** of the stage for the page.
  - At 320×480 at 200%, no page is visible at all (`PAGE_SHARE_DENSE` 0.95).
- **Causes:**
  1. `PAGE_SHARE_LARGE` was raised to **0.92** (`ViewerPresentation.java:28,71`), so the forms commands could be asserted in the first frame (test l.460–487).
  2. B keeps three separately stacked pills at 200%. B `DESIGN.md` l.223–225 specifies a large-text viewer with "one combined route + page status pill". That arrangement is not implemented: `bindHeader` l.650–653 only reduces the pill text size.
  3. The text base sizes are cut at large text to compensate: the lead and forms status to **12sp** (l.166, l.273), the forms commands to 13sp, and the status to 13sp. This works against the user's chosen font scale. For B it also goes below B's own "Minimum text size 13sp everywhere" (`DESIGN.md` l.320).
- **Guards checked:**
  - No visibility rule, consent path or JS/forms capability changed.
  - The forms notice stays `!isImport && !effectiveJavaScriptEnabled`.
  - The approved clarification states that it "does not alter the scripts-off forms notice". A compact forms presentation would therefore need its own approval; I am not recommending one by assumption.
- **Needed:**
  - Implement B's combined route + page pill at fontScale ≥ 1.5. This saves about two rows.
  - Restore the original text base sizes, at least B's 13sp floor, and measure again.
  - Choose a cap that leaves a meaningful page area (for example ≥ 35–40% at 411dp at 200%). Assert both the page-area floor and the whole lead.
  - If the forms commands then fall below the first frame, report the measured trade-off to the human rather than shrinking the type. Enable JavaScript remains reachable through the pill.
  - Render the 1.3–1.5 font-scale range, which currently has no frame.

**J2. At large text, the inspector puts its commands below the first frame, and B's section control truncates (both skins; fidelity, accessibility).**
- **Commands:**
  - In `zorro-light-ru-font200-inspect_paused` and `clear-light-ru-font200-inspect_paused`, Step/Drop/Run are not visible. The queue rows come first, and the "Следующий" chip squeezes the URL into a narrow column of 5 lines.
  - The E 200% template (`round-6-light/viewer_inspector__phone-font200-light`) puts Step/Drop/Run directly after the summary, ahead of the queue.
  - B `DESIGN.md` l.221 specifies a pinned debugger bar with Step oldest as primary.
  - The test scopes this out as a stated limit (l.537–539).
- **B section control:** `clear-dark-en-font200-inspect_paused` shows "Debug…" / "Console" / "Reque…", even in English, and the selected check is gone. In ru all three labels truncate: "Отлад…", "Консо…", "Запро…". The B template wraps these sections as chips at 200%. The source is the `MaterialButtonToggleGroup` in `bindInspectorSections` (l.783).
- **Guard:** the request-debugger semantics (P-029) stay with the Activity. This is an order and presentation change only.
- **Needed:**
  - At large text, place the commands before the queue, or pin them.
  - Let B's sections wrap, or make them a chip Flow, with the check kept.
  - Assert that the commands are wholly drawn and that no section label ellipsizes at 200%.

### C. Minor findings

- **J3 (B fidelity):**
  - In `clear-light-en-phone-inspect_paused`, Step, Drop and Run are three identical outlined buttons. B `DESIGN.md` l.221 makes Step primary; the template uses an outlined Drop with a trash icon and a text-style Run.
  - In `clear-light-es-phone-i2p_limit`, the disabled "Cargar página" has a pale fill and an external-link icon. It lacks `Btn.Disabled`'s 2dp boundary and state icon (B l.219–220). Its reason is still visible above it.
- **J4 (craft / localization):** the B wide rail clips "Сохранённое" to "Сохранённо" in `clear-light-ru-2-MainActivity` and `clear-light-ru-2-PurlActivity`.
- **J5 (B large-text navigation):** in `clear-light-ru-font200-post` the bottom navigation is icon-only with no selected label. B `DESIGN.md` l.283–285 asks to keep the selected item's label in cs/ru at large text.
- **J6 (accessibility label):** the notice's click action is labelled "Network details" (l.183–185), but it forwards to a toggle that closes the details when they are already open (`WebActivity.java:428`). This can happen beside the wide side pane. The label should follow the toggle's state, or the tap should only open.
- **J7 (dense profile, stated limit):**
  - Measured cut leads: B cs/es/ru and E es/ru. No page is visible.
  - E keeps the scripts pill there (l.212–214), so JS stays reachable.
  - I accept this as an honestly measured physical limit, but it still costs adaptive points.
- **J8 (unconfirmed):** in `zorro-light-es-phone-saved-transfer`, Cancel (`E.Widget.Purl.Button.Text`) renders as a rounded blue outlined pill, which is off E's geometry. This may be a host raster effect; check it on a device.
- **Host fixture artefact:** the delete confirmation shows a raw "%1$s". This is composition-only placeholder text, not a product defect.

### D. Authority and feature check

Source read for this round found **no change** to any route, consent, lease, reader, worker, storage, clock or retirement owner:
- The round-8 code only changes text, content descriptions, sizes, orientation, child order and visibility.
- The added clicks forward to the existing details toggle.

The approved choices are intact:
- one Saved overflow with the confirmed Delete (not re-imaged this round);
- neutral archive recovery plus Import again (not re-imaged);
- the JS pill forwarding to the existing guarded dialog;
- the compact warning, which follows the approved U-3.7 text exactly.

I found no feature removal in the groups I inspected. The Library Raw/opaque decision bar with its Keep-gating reason, the I2P Stop, names and route checks, and Tor blocked Retry/Close are all present. Runtime behaviour remains unverified.

## 4. Final design verdict

**REWORK.** B 8.3 < 8.4 and E 8.2 < 8.3. Phone and wide frames are now close to both templates. The remaining shortfall is concentrated in the large-text viewer and inspector (J1 and J2), plus B's large-text arrangements (the combined pill and navigation label).

For round 9:
1. **J1:** implement B's combined pill, restore the type base sizes, and set a page-area floor on the loaded page. Report the forms trade-off to the human if it remains.
2. **J2:** put the inspector commands first or pin them at large text, and let B's sections wrap.
3. **J3–J6:** fix as listed.
4. **Re-imaging:** render the 1.3 font-scale profile. View the unverified groups (Saved list and overflow, names, Select, live transfer, archive child, About, Guide, Settings, route sheet) in both skins and modes.

This verdict grants no runtime, device, TalkBack, Astra/high, final implementation or integration approval.