# PrivateLibraryActivity — Opus review, cycle 1 of 3

## 1. Verdict: **REWORK** — TARGET NOT MET

The whole Activity and its connected UI fail in both B Clear and E Zorro. Several concrete required features are missing, and some content can't be reached. Many connected states and dialogs were never rendered, so their fidelity is NOT ESTABLISHED.

**Host limits:** I only read source and opened host Robolectric PNGs. No device, IME, TalkBack, insets, fonts, provider, native, transfer, storage or process-death behaviour is established by anything below. The renders show only the visible window; nothing below the fold was captured.

## 2. What I inspected

**Sources (current copy):**
- `PrivateLibraryActivity.java` (all 748 lines) and `LibraryViews.java` (all).
- `private_library_activity.xml` and `e_private_library_activity.xml`, plus both `layout-w600dp` variants.
- `b_part_rail_library.xml`.
- From `AppearanceActivity.java`: lines 146-147 and 161-389 (navigation binding, rail scrolling, destination widths).
- `PrivateLibrarySession.openLive`, `leaveLive` and `startLive` (lines 459-495).
- `MainActivity.java:64` (Home's Receive entry).
- `library_design_strings.xml`, and the relevant `library_strings.xml` / `live_strings.xml` entries.
- `ActualHomeLibraryEntryHostTest` (full) and the assertion and fixture sections of `ActualLibraryStatesHostTest`.
- `PrivateLibraryActivity.patch`.

**Original app (read only):** `/pUrl/app/src/.../PrivateLibraryActivity.java`, lines 70-497.

**Design (read only):**
- E `DESIGN.md`, lines 135-310.
- B `DESIGN.md`, lines 20-69 and the Library section around lines 154-162, 251 and 311.

**Original PNGs opened:**
- B round-6: `library__phone-light`, `library__tablet-light`, `library_choice__phone-light`, `library_post__phone-light`, `send_setup__phone-font200-light`.
- E round-6: `library__phone-light`, `library__tablet-dark`, `library_choice__phone-light`, `receive_setup__phone-light`, `send_receive__phone-dark`, `library_raw__phone-light`.

**Current PNGs opened** (`app/build/actual-library-renders/`), by skin, mode, locale, profile and state:

| Skin/mode | Opened |
|---|---|
| clear-light | en-phone library, choice, post, raw · ru-font200 library, send-setup · ru-compact320x480-font200 library, post · cs-wide library |
| clear-dark | ru-font200 chooser-tile |
| zorro-light | en-phone library, choice, receive-setup · ru-font200 select · cs-phone chooser-receive-send |
| zorro-dark | en-phone live-offer · es-wide library · ru-compact320x480-font200 raw |

All four locales, all four rendered profiles and both modes are touched by at least one opened image. I did not view the full set of 1024.

**Root evidence vs implementer claims:**
- Root-verified: the hashes, the four unique test methods, the BUILD SUCCESSFUL logs, and the unchanged SPEC.
- Implementer-only: that source was frozen from final3 through assemble and lint, and the handoff's fix descriptions.
- Note: the render directory was not separately hash-tied to final3.

**Missing coverage** (each gap prevents acceptance of the states involved):
- **States never rendered:**
  - WORKING/OPENING (Preparing + Cancel), and the UNAVAILABLE / `showUnavailable` screen.
  - Notice and error rows: `library_info`, the FORMAT/STORAGE/lost notices, pending-cleanup tombstones.
  - RAW with a real document: Display page, the renderer, Links enabled, the Links dialog and child-route confirmation.
  - POST image record (Display image, Fit / Actual size) and POST page navigation.
  - SELECT candidate selection (the local copy/select-all action mode).
  - OPAQUE after saving.
  - Live: Tor checked (Start Tor / status), route unavailable, and the done states (ACK, declined, failed).
- **Dialogs never rendered:** abandon, delete-kept, the live confirmation, and the export warning.
- **Profiles never rendered:** wide200, landscape phone, and E round6-light font200/compact counterparts.

## 3. Preservation map

**Preserved** (source-verified):
- **Raw source projection:** exact-byte projection and the "Source unavailable" label (:363-366).
- **Byte length on every row:** `live_bytes` in the item rows.
- **Inputs:**
  - Edit filters: 4× maximum plus `acceptsEditLength`, refusing the whole edit rather than truncating (:266-274).
  - Live code field: VISIBLE_PASSWORD | NO_SUGGESTIONS, autofill off, no personalised learning (:583-585).
  - `setSaveEnabled(false)` text fields.
  - Read-only candidates with copy/select-all only (:279-286, :495-502).
- **Stale and duplicate action guards:**
  - Retired-binding refusal (`current()` / `actionCurrent()`).
  - Dialog generation, identity and route checks in `confirm` and `confirmLive`.
  - Chooser re-validation (:625-626).
- **Raw renderer and child route:**
  - Renderer destroyed before a child route (:705-706).
  - Explicit-policy child with Tor generation/readiness and coordinator availability barriers (:701-740).
  - `cancelChild` on stop.
- **Lifecycle:** session retained over recreation, LOST flag, Tor listener detached on stop, dialogs dismissed.
- **Back:** live → leave; busy → cancel unless committing; unkept → abandon confirmation.
- **Picker:** `EXTRA_LOCAL_ONLY` for import; tree picker for export.
- **Live start:** confirmation lists servers, route, bytes, Not scanned and kind; no Direct fallback; `startLive` runs only from the dialog.
- **Polite live regions:** `library_info` and the pinned-bar title.
- **Headings:** section and direction titles.
- **Limits disclosure:** state description present.
- **Home RECEIVE_LIVE entry:**
  - The flag is read only on a fresh launch (`state==null`, :83).
  - It is consumed by the first non-busy render whatever the state (:171).
  - `openLive(true)` only sets LIVE; no network starts (`PrivateLibrarySession.java:459-467`).
  - The sender is `MainActivity.java:64`, and nothing replays after recreation.
  - The tests cover only the negative and recreation cases; a positive "first idle LIBRARY opens Receive setup" test is missing.
- **Shared nav dependency (d687):** About3's N-1 problem does **not** trigger here.
  - Library's RadioGroup parent is the fixed 96dp LinearLayout (`b_part_rail_library.xml:8-14`).
  - `bindCommands` runs before `scrollShortRails` (`AppearanceActivity:146-147`), so the helper widens the right parent.
  - The cs-wide render shows a centred rail and checked Library.
  - wide200 is not rendered, so this is NOT ESTABLISHED there.

**Lost or regressed** (findings in §5):
- Not-scanned, private and quota notices on all LIVE screens.
- Phone Settings entry (Clear).
- Quota card / storage section.
- Reachable content at compact 200%.
- Per-state headers.
- Clear Send/Receive segments.
- Decision tint and Pending stamp.
- Two-pane wide layouts.
- Icon discs, distinct item glyphs and button icons.
- Zorro field label and helper text.
- The explicit Direct route line in Zorro setup.
- Button role on item rows and tiles.

**Handoff admissions, independently checked:**
- **Gear:** confirmed missing, and it is a normative B rule, not optional (see B2).
- **Counts** ("4 text blocks"): really unavailable from `Item` without decoding confined content. This needs a root/user decision; do not fake it.
- **Source facts:** available through the projection.
- **E "Live transfer" title:** confirmed missing; it is presentation only and no conflict.
- **Segment icon gutter:** confirmed. `ICON_GRAVITY_TEXT_START` with an icon set on both segments offsets the unselected label.

## 4. Scores (ORIGINAL fixed from the matching round-6 originals; 1-5)

| Dimension | B orig | B current | E orig | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 3 | 5 | 2 |
| Components | 5 | 3 | 5 | 3 |
| Spacing | 5 | 4 | 5 | 4 |
| Typography | 5 | 4 | 5 | 4 |
| Colours | 5 | 4 | 5 | 3 |
| Icons / illustration | 5 | 2 | 5 | 2 |
| State presentation | 5 | 3 | 5 | 3 |
| Complete visible / reachable content | 5 | 2 | 5 | 2 |
| 48dp named targets | 5 | 4 | 5 | 4 |

No compact320 or wide200 Library originals exist, so those columns are N/A; the rules still apply there.

## 5. Findings

### Blocking

**B1. Required warning lost on every LIVE screen (both skins).** Source-derived.
- `:445-446` drops the not-scanned / private notice and the quota whenever `mode==LIVE`.
- The original app shows them for every non-working state, including LIVE (`app/src/.../PrivateLibraryActivity.java:282-283`).
- E `send_receive` shows "Not scanned…" inside the offer card.
- Current `zorro-dark-en-phone-live-offer.png`: the receiver decides Receive/Decline with no Not-scanned warning on screen. It is only in the pre-start dialog.
- **Fix:** keep `limitsNote` (or the not-scanned line) in LIVE setup, running and offer states, and in E put it inside the offer card.

**B2. Clear phone: Settings unreachable from Library.**
- B DESIGN:27-28 requires a "gear in the app bar of every tab".
- The phone header has only close (`private_library_activity.xml:4-7`), and the 4-item bar has no Settings.
- Compare `clear-light-en-phone-library.png` with the original `library__phone-light.png`.
- **Fix:** add an `R.id.design_settings` ImageButton. `AppearanceActivity:186-187` already binds it, so no new authority is needed. Keep close or back as the app requires.

**B3. Quota card / storage section missing (both skins).**
- B DESIGN:157-158 calls for a quota card with progress bar and counts, with cleanup retry in its overflow. E tablet has a "Storage" section.
- Current shows only the plain `library_quota` line.
- All the data is real: `status.pending()`, `kept()`, `items()` and `tombstones()`.
- **Fix:** build the card and meter from those values only.

**B4. Compact 320×480 at 200%: the content viewport disappears.**
- `clear-light-ru-compact320x480-font200-post.png`: header, pinned bar and nav fill the whole screen, leaving **zero** list area. The POST records, metadata, warnings, Send and Edit can't be reached, yet Keep is enabled.
- `zorro-dark-ru-compact320x480-font200-raw.png`: about 65dp of list remains.
- **Fix:** on short screens or at large text, let the decision bar scroll with the content, or collapse it to a single row. Add a host assertion that the list viewport is at least a minimum height.

**B5. Avoidable mid-word breaks in the Clear "Send a kept item" chooser (ru, 200%).**
- `clear-dark-ru-font200-chooser-tile.png` breaks "публик|ация" and "со|хранённая".
- Cause: the 24dp column padding (:619), stacked on the dialog inset and the `itemRow` padding.
- The Cancel button isn't visible in that render (runtime-unverified risk).
- **Fix:** reduce the nested insets so rows use the full dialog width, and add a no-intra-word-break assertion for chooser rows.

**B6. Per-state headers and titles missing.**
- E uses "Imported file / Pending · choose what to keep", "Raw saved page / Pending · Offline snapshot" and "Live transfer". B uses back + "Selected post" / "Send live".
- Current always shows "Private library"; only the E live subtitle was added (:174).
- This is presentation only, with no SPEC conflict.

**B7. E field rule broken: the label must sit outside the box** (E DESIGN:250).
- The live code field is hint-only (:583), so its label disappears once text is entered.
- The design's "Wormhole code" label and the truthful "No suggestions or autofill are used for this field" helper are missing.

**B8. E decision colour role and Pending stamp missing.**
- E DESIGN:182: pending Keep/Delete decisions and offers use `surface_selected`, and the Pending stamp marks them.
- `decisionCard` uses cream `e_bg_panel` (`LibraryViews:158`).
- E CHOICE choices are list rows instead of a primary / outlined / danger button stack in the card.

**B9. Wide two-pane layouts missing.**
- B DESIGN:64-66 and E DESIGN:305-306 both specify a two-pane Library.
- Current is a single column with a two-column item grid.
- E wide is capped at 1120dp (`layout-w600dp/e_…:10`), well past the 640dp reading measure (`zorro-dark-es-wide-library.png`).

**B10. Icons and component content missing.**
- B tonal icon discs on tiles, rows and choices are missing; `LibraryViews.tile` and `itemRow` use bare compound drawables.
- E's distinct kept-item glyphs (image / cloud-off / text) are missing; everything uses `ic_file`, though `item.kind()` is available.
- Action buttons have no icons (`button()` :227-238): Keep ✓, Delete 🗑 (E DESIGN:183 requires "outline + icon + verb"), Send, Re-edit, Display page, Confirm, Cancel.
- B Send/Receive segmented control missing from Clear setup (`send_setup` original).
- B/E choice sub-descriptions missing.

### Should-fix / nonblocking

- **N1. E setup no longer states the route** (:530-535). The original app always showed "Direct"/"Tor" (`app/src` :354). A bare unchecked "Tor" checkbox does not state Direct; restore a route or status line in the session card.
- **N2. Rows and tiles lost their button role.** They are now clickable TextViews (`LibraryViews:201-250`); the original used Buttons. Give them a Button class name through an accessibility delegate. This is a TalkBack risk that host renders can't verify.
- **N3. `edit()` text size swallowed by a comment** (:262, pre-existing in the baseline): `e.setTextSize(16)` sits inside a `//` comment, so the fields fall back to default text size.
- **N4. Missing E running-state pieces:** the locked segment with "Finish or cancel…", the "Sharing servers" entry row, and in-card expiry styling.
- **N5. Design per-item facts** ("4 text blocks, 1 image") can't be produced from real local metadata. The root must get a user decision; do not fake them.
- **N6. Unselected E segment label offset** caused by the icon gutter: only set the icon on the checked segment.
- **N7. Tests:** the 1024-cell matrix did not catch B4 or B5. Add viewport and word-break assertions, the missing states and dialogs, wide200 and landscape cells, and a positive RECEIVE_LIVE first-idle test.

**Unverified risks (host can't establish):**
- Dialog button visibility at 200% on a real device.
- IME/inset interaction with the pinned bar.
- TalkBack announcements from the pinned-title live region re-firing on every render.
- Real provider, native and transfer behaviour.

These reflection-based fixtures confer no native, session, storage or transfer authority.