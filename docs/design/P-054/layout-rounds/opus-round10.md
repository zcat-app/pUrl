# P-054 layout round 10: independent whole-batch design review

**Reviewer:** Opus 5.5 (`claude-opus-5-5`), medium effort, fresh context. Host-only and read-only (Read/Glob/Grep only).

**Verdict: REWORK.** B Clear scores **8.0** against its 8.4 floor and E Zorro scores **8.1** against its 8.3 floor.

This round fixes the round-9 items K1–K4 at the sites Sonnet named, and Console Copy is now built in both skins. Opening groups that earlier rounds had not covered turned up five new problems that need fixing:
- **Saved error state:** neither skin has the storage-error design. The disabled Add/transfer controls look enabled.
- **Route sheet:** E's Open confirm button always shows the Tor icon, even for Direct or forced I2P. Neither skin's sheet can scroll, so at large text the confirm buttons are probably out of reach.
- **Disabled-action rule:** B's text-button styles have no disabled colours, so a disabled Undo, Stop, Delete or Cancel looks enabled.
- **Large text:** B's inspector Step/Drop/Run and its wrapped I2P Load lose their icons. Labels and titles break mid-word without a hyphen.
- **Missing template features:** About Credits, the Guide's step layout and the archive-child destination box are not built.

This is a design verdict only. It grants no runtime, final-implementation, Astra/high or integration approval.

**About the lower scores than round 9:** they come from wider coverage. Most of these defects existed before and were simply never opened. The one change I could trace to round 10 is the large-text inspector icon loss. Round 10 now applies hyphenation and balanced line breaks to all three B commands (`ViewerPresentation.java:863-867`). Whether round 9 frames already lacked those icons is unverified.

## 1. Identity, sources and limits

**Identity (read from files, not recomputed)**
- Input and post-chain digests are both `229f0595…3ac1`; `round10g-final-manifest-unchanged.txt` contains `0`.
- `round10g-post-ccheck-input-digest.txt` gives the same digest.
- Artifacts: debug `f6099587…292f`, unsigned release `6b54f380…e383`, androidTest `37f7aa43…4d56`.
- All seven `round10g-final-*.log` files and `round10g-post-consolecopy.log` end in `BUILD SUCCESSFUL`.

**Reported by Sonnet, not re-tallied:** test counts (43/18, 1270/111, 16 Copy cases), lint 0 errors / 927 warnings, and the DEX check. I did not open the XML results.

**Documents read**
- `sonnet-round10.md`, all sections.
- `opus-round9.md` in full.
- `compatibility.md` l.30–89.
- B `DESIGN.md` Undo/Disabled/Saved lines (87, 150–152, 190, 219).
- E `DESIGN.md` type rules (l.55, 196–197).

**Source read**
- `PurlActivity.java` l.120–209 and 315–394 (pin/hide, route sheet).
- `AppearanceActivity.java` l.120–249 (nav compaction, segment stacking).
- `ViewerPresentation.java` l.360–397 and 825–901.
- `WebActivity.java` l.905–935 and 2605–2626.
- `ArchiveLinksController.java` l.96–150.
- `AddressBookActivity.java` l.160–211 and `AddressBookDetailActivity.java` l.140–180 and 309–312.
- `I2pNamesActivity.java` l.185–229.
- Every `setEnabled`/`DisabledActionStyle` call site (grep).
- Layouts `e_address_book_item.xml` and `e_route_sheet.xml`.
- `b_styles.xml` Btn styles, `e_styles.xml` l.1–38, the `res/color/b_*` list and the `b_primary` value.
- Host tests `ActualSavedPopulatedHostTest.java` (full) and `ActualRouteSheetHostTest.java` l.48–90.

**Limits**
- Synthetic host frames only. The WebView page area is blank.
- Not verified at all: PopupMenu, the populated Names list, native image preview, archive-child Start/Load/Stop, TalkBack speech, insets, real scrolling, BottomSheet behaviour on a device, and the device clipboard.
- I did not open every cell; the opened set is listed in §2.

## 2. Coverage table (current `round10g-final-frozen` images I opened)

**Image-name shorthand:** `skin-mode-locale-profile-state`. Profile `5` is 200% text, `0` is phone at 1.0, and `2` in the route-sheet set is the 900×600 wide frame.

| Group | Current images opened | Source / state checked | Compared with | Result and limits |
|---|---|---|---|---|
| **Home / Clean / parameters / Undo / editors** | `clear-light-{ru,es,en}-5/0-PurlActivity`, `clear-dark-cs-5-PurlActivity`, `zorro-dark-es-5-PurlActivity` | `pinActionsAtLargeText`, `hideDestinationsOnScroll` (`PurlActivity.java:141-189`), `undoAction.setEnabled` (481, 647), `B.Btn.Text` | B `clean_largetext` font200 | Share is pinned. **L4:** ru 200% Copy/Save break mid-word. **L5:** the disabled Undo look comes from source only. At 200% the first frame shows no parameters (stated). Real hide-on-scroll is runtime. |
| **Saved: list / groups / metadata / transfer / overflow / Delete / error** | `zorro-dark-ru-{font200,phone,compact320x480-font200}`, `clear-dark-ru-phone`, `clear-light-ru-{font200,compact320x480-font200}` (populated); secondary `{clear-light-ru-compact,zorro-light-ru-phone}-AddressBookActivity` (storage-error state); `zorro-light-en-phone-saved-delete` | `AddressBookActivity.showStorageFailure` (205-211), the populated fixture (inflates layout without `AppearanceActivity.setContentView`), `e_address_book_item.xml` | B/E `addressbook`, B/E `addressbook_error` | **L1:** error state. **L4:** title breaks. **L7:** naming and type. The populated fixture's 2×2 labelled nav is **not production** (bypasses `bindCommands`). Overflow PopupMenu is source-anchored, not rendered. |
| **Visit / route sheet / forced route** | `zorro-light-ru-font200-VisitActivity`; route sheet `zorro-light-cs-0-default-direct`, `zorro-light-cs-1-forced-i2p`, `zorro-dark-cs-2-forced-i2p`, `clear-dark-cs-0-forced-onion`, `clear-light-cs-2-default-tor` | `showRouteChoice` (317-373), `e_route_sheet.xml` (no ScrollView), `updateRoute` (387 dock icon), host profiles `{411x891@1, 320x480@2, 900x600@1}` | E `clean_route` | **L2.** No phone 1.3/1.5/2.0 route-sheet frame exists. The compact and wide frames show the sheet collapsed, while production sets `STATE_EXPANDED` in `onShow`, so they are not representative. |
| **Viewer online / blocked / recovery / I2P** | `clear-light-en-phone-tor_blocked`, `zorro-dark-ru-font200-page_ready_tor`, `clear-dark-ru-phone-i2p_limit`, `zorro-light-ru-phone-i2p_limit` | `WebActivity` 905-935 (Load gating), `DisabledActionStyle` on I2P Load | B `viewer_blocked` | B ru i2p_limit: disabled Load has its 2dp boundary but **no hourglass** (wrapped label) → **L3**. E keeps its hourglass. Approved compact warning present. |
| **Compact warning / Details / JS / forms / pill** | consent `clear-dark-es-phone-forms`, `zorro-light-ru-phone-forms`, `zorro-dark-ru-compact320x480-font200-js`; scene `page_ready_tor` above | — | resolved U-3.7/B-3 contract | Forms consent faithful. E 320 JS: the inner warning box is drawn past the dialog's bottom border (scroll clip; minor). The consent set has **no phone@200% profile**. |
| **Inspector: request / response / queue / Step-Drop-Run** | `clear-light-en-phone`, `clear-dark-en-phone`, `clear-light-cs-font150`, `clear-dark-cs-font150`, `clear-light-en-font200`, `zorro-light-es-font200`, `zorro-light-cs-compact320x480-font200` (`inspect_paused`); `zorro-dark-en-phone-inspect_open` | `arrangeInspectorCommands`/`dropFitsHalfRow` (834-886), `adjustButton` (2619) | B `viewer_inspector` font200 | E Drop ✕ fixed (full-width rows). **L3:** B loses Step/Drop/Run icons at ≥1.3. The Response card only appears at the frame bottom. Debug-off alpha comes from source; the fixture does not apply it. |
| **Console / save / archive dialogs** | `clear-light-en-phone-console`, `clear-dark-es-font200-console`, `zorro-dark-en-phone-console`, `zorro-dark-en-compact320x480-font200-console-empty`, `zorro-light-cs-phone-save-i2p` | Copy wiring per handoff §0 (approved B-5a) | B `viewer_console_full`, E `viewer_console` | Copy present and dimmed when empty, in both skins. Minor: the card fills the screen; a divider follows the last row; B's icons centre against a 4-line es title. |
| **Archive offline / recovery / Links / child launch** | `clear-light-en-phone-archive-confirm`, `clear-dark-ru-font200-archive-confirm`, `zorro-light-en-phone-archive-confirm` | `ArchiveLinksController.java:105-149` (route line updates with the radio: checked, no defect) | E `archive_open_online` | **L6:** plain AlertDialog; no destination box, "Your choice" label or icon button; px paddings. Child Start/Load/Stop is runtime and unverified. |
| **I2P trusted names** | `clear-light-en-phone-names` | `I2pNamesActivity` 201-216 | B `i2p_names` | **L6:** legacy form layout (Review Add/Replace/Delete, Refresh button) instead of the template's list, Add, selected row and per-row actions. Leftover gap where the hidden frame was. Populated list not host-renderable. E names not opened this round. |
| **Library** | `clear-light-es-font200-select`, `zorro-dark-ru-phone-post`, `clear-dark-ru-phone-raw`, `zorro-light-ru-font200-raw` | `setActionEnabled` (237, 383-386, 596, 668-681) | B/E Btn.Disabled | K1 confirmed: B 2dp boundary + hourglass; E dashed + hourglass. At 200% the Limits banner and decision bar take the first frame, so the disabled-Keep reason sits below it. B icon-only nav leaves an empty label band. |
| **Live Send / Receive** | `zorro-light-cs-phone-live-offer`, `clear-light-ru-font200-receive-setup` | same | E `send_receive` | Features present: route chip, code, offer, progress, Cancel, Accept/Reject. Expiry, cancel and refusal frames not opened this round. |
| **Settings** | `clear-light-ru-5-SettingsActivity`, `zorro-dark-ru-5-SettingsActivity`, `zorro-dark-en-0-SettingsActivity` | `e_settings_activity.xml` strings, `enable_tor_description` | B `settings_largetext`, E `settings` | K2 and the heading hyphenation are fixed. **L7:** E Tor copy says "TOR"; its legacy "traffic of the application" claim is broader than the route scope (also in the template); the JS text is longer than the template. |
| **About / Guide / nav / chrome** | `clear-light-en-phone-{About,UserGuide}Activity`, `zorro-light-ru-phone-{About,UserGuide}Activity`, `zorro-light-ru-compact320x480-font200-{PrivateLibrary,SharingServers,UserGuide}Activity` | `AppearanceActivity.compactDestination` | B/E `about`, `guide` | **L6:** Credits missing; Guide step layout and page indicator missing. **L7:** E ru About title "О сайте". Insets are runtime. |

**Originals opened:**
- B round 6: `viewer_console_full` phone and font200, `clean_largetext` font200, `viewer_blocked`, `viewer_inspector` font200, `about`, `guide`, `i2p_names`, `addressbook_error`.
- E round 6: `viewer_console` dark, `addressbook` dark, `addressbook_error`, `clean_route`, `settings` dark, `about`, `guide`, `archive_open_online`.

**Not opened:**
- Most mode × locale × profile cells.
- 1.3/1.5 frames outside the inspector.
- E names; Library chooser, opaque and limits; expiry and cancel; E archive recovery.
- All 1216 resource-bound frames.

## 3. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.4 | 8.5 |
| Simplicity / UX | 8.2 | 8.2 |
| Accessibility (presentation only) | 7.8 | 8.0 |
| Adaptive layout | 7.9 | 8.0 |
| Craft | 7.9 | 8.0 |
| Feature completeness / fidelity | 7.7 | 7.8 |
| **Overall** | **8.0** | **8.1** |
| Floor | 8.4 | 8.3 |
| **Result** | **REWORK** | **REWORK** |

## 4. Findings

### A. Round-9 findings rechecked

| Round-9 finding | Status now | Evidence |
|---|---|---|
| **K1** (disabled-action rule) | **Corrected at the named sites while their label stays on one line** | Library POST/Raw Keep, Send, Links and Receive later all show the token and icon (`clear-dark-ru-phone-raw`, `zorro-light-ru-font200-raw`). Other sites are not covered (L1, L3, L5). |
| **K2** (B Settings at large text) | **Corrected** | `clear-light-ru-5-SettingsActivity`: tiles gone, text uses the width, Details kept. |
| **K3** (E craft) | **Corrected where checked** | The heading now hyphenates ("Конфиденци-альность"). Drop keeps its ✕ in full-width rows (`zorro-light-es-font200-inspect_paused`). |
| **K4** (minor copy) | **Corrected where checked** | The E Settings JS sentence is present. |
| **Console Copy** | **Built in both skins** | E matches its template. B's header icon follows B's own icon-button style (approved B-5a). |

### B. New findings

**L1 — Saved storage-error state is missing its design in both skins; disabled controls look enabled (blocker).**
- **Requirement:**
  - B `DESIGN.md:150` says "storage error = error banner, Add disabled".
  - The B and E `addressbook_error` templates show an error card (E adds the mascot pose), Try again, and a disabled Add (E also Import) with a lock and a reason.
- **Current:**
  - `clear-light-ru-compact320x480-font200-AddressBookActivity` and `zorro-light-ru-phone-AddressBookActivity` show only plain text.
  - The header `+` (`add_address`, disabled at `AddressBookActivity.java:210`) and the transfer icon are drawn exactly like the enabled controls, with no reason line.
- **Same rule, also not applied:** the editor Save (`AddressBookDetailActivity.java:169`, reason shown via `showStorageFailure`) and the transfer rows excluded with a reason (`BookmarkTransferActivity.java:180`; B `DESIGN.md:151-152`).
- **Effect:** in a reachable persistent failure state, users see an Add that does nothing.
- **Fix:** each skin's error card plus the disabled token, icon and reason at these sites, keeping existing owners. The Try again command needs its existing reload owner identified, or a report if none exists. Add host frames and assertions for these states.

**L2 — Route sheet: wrong route icon (E), and confirm buttons probably unreachable at large text (both skins).**
- **(a) Wrong icon:**
  - `e_route_sheet.xml:13` fixes `app:icon="@drawable/e_ic_tor"`. `PurlActivity.java:339-355` changes only the label.
  - So `zorro-light-cs-0-default-direct` reads "Otevřít přímo" (Open directly) with the onion icon, and forced I2P keeps the onion too.
  - The E dock does update its icon (`updateRoute`, l.387), so the rule is applied at one of two sites.
  - The template pairs "Open via Tor" with the Tor icon.
  - **Effect:** a misleading route cue on a route decision.
- **(b) No scrolling:**
  - The sheet is a plain `LinearLayout` with no ScrollView. At 200%, the title, scope, two option descriptions, the note and the buttons add up to far more than 891dp, and the BottomSheet height is capped by its parent.
  - So OK/Cancel are probably clipped. E's phone Open always goes through this sheet (l.557).
  - The host test has no phone 1.3/1.5/2.0 profile, and its compact and wide frames show the sheet collapsed.
  - This is an inference from source; no frame shows it either way.
- **(c) Copy:** with a forced route, the scope line still says a change here applies (`clear-dark-cs-0-forced-onion`).
- **Fix:** bind the confirm icon to the effective route; add a scroll container (or equivalent) that keeps the pinned actions visible; render the expanded sheet at 1.3/1.5/2.0 and 320×480 in four locales and assert that the confirm button is inside the window.

**L3 — B command icons lost at large text, and the disabled-state icon lost when a label wraps.**
- **Inspector:** `clear-light-cs-font150`, `clear-dark-cs-font150` and `clear-light-en-font200` `inspect_paused` show Step, Drop and Run with **no icons**, oversized start-aligned pills, and Run on its own row. The B 200% template keeps all three icons.
  - **Cause:** `ViewerPresentation.java:863-867` applies balanced/hyphenated breaking to B as well. E got the full-width fix (846-861); B did not.
- **I2P Load:** in `clear-dark-ru-phone-i2p_limit` the disabled Load wraps and loses its hourglass, which the K1 rule requires.
- **Fix:** keep each glyph whenever the label wraps (layout or icon gravity) for every MaterialButton with an icon and a wrappable label, and assert the glyph in the host test at 1.3/1.5/2.0 in four locales.

**L4 — Words broken without a hyphen in labels and titles.**
- **B Clean pinned buttons:** "Копиров/ать" and "Сохрани/ть" in `clear-light-ru-5-PurlActivity`. `PurlActivity.java:156-158` gives equal halves with no fit check.
- **B Saved title:** "Сохранё/нное" at 320×480@200% ru.
- **E bar title:** "Адре/сная/книга". `E.Purl.Text.BarTitle` inherits `hyphenationFrequency none` (`e_styles.xml:14,26-32`), against E `DESIGN.md:197` ("fit 320dp and long cs/ru titles").
- **Fix:** a fit check or stacking for the pinned pair; hyphenation (or a fit-driven size) for screen and bar titles; a host assertion of "no line ends inside a word" across these sites.

**L5 — B text-button styles have no disabled colours.**
- `b_styles.xml:151-152` and `161-162` use the flat colours `b_primary` and `b_error`, so a disabled `B.Btn.Text`/`DangerText` looks exactly like an enabled one.
- **Sites:**
  - `action_undo`, toggled by `canUndo` (`PurlActivity.java:481,647`).
  - `i2p_names_delete` and `i2p_names_cancel` (`I2pNamesActivity.java:209,214`).
  - `transfer_cancel` (`BookmarkTransferActivity.java:116`).
  - `i2p_visit_stop`.
- The handoff's "they keep the platform disabled look" is contradicted by this source. No disabled-Undo frame was opened, so the evidence is source plus style only.
- **Fix:** colour selectors for the B text-button styles, and a host frame of disabled Undo.

**L6 — Selected-design features missing (template fidelity, not loss of an app feature).**
- **About:** the Credits row (B) and Credits section (E) are absent in both skins.
- **Guide:** the B step composition with "Page n of N" and progress dots, and E's numbered task cards, mascot and page subtitle, are not built. Production shows the legacy screenshot cards (compatibility row 46).
- **Archive-child online confirmation:** both skins lack the destination box, "Your choice · One fresh visit" label and icon button (`ArchiveLinksController.java:117-121` builds a raw TextView with px padding). E's Cancel renders with a grey fill.
- **B Names:** a legacy form layout instead of the template's list, Add, selected row and per-row actions.
- **Fix:** implement these using each skin's own components, with truthful localized copy. If any piece needs new factual content (licence list), report it rather than drop it.

**L7 — Minor copy and craft items.**
- **Naming:** the E Saved title "Address Book / Адресная книга" (legacy `purl_address_book`) differs from B "Saved" and E's "Saved links". The E About ru title reads "О сайте".
- **E card titles:** item names use the serif italic Title style; E `DESIGN.md:196` keeps serif for headings and the template uses bold sans for item names.
- **E Settings Tor text:** uses "TOR" (the template uses "Tor").
- **Console:** the card does not hug a short log, and a divider follows the last row.
- **B nav at 200%:** icon-only mode leaves an empty label band.
- **E 320 JS dialog:** the inner warning box is drawn past the outer border.

**Evidence gaps (beyond runtime)**
- The populated Saved fixture bypasses `AppearanceActivity` binding, so its nav is not production.
- There are no phone-200% frames for the route sheet or for the consent set.
- No frames exist for the disabled Undo, storage-error editor or transfer-excluded states.

### C. Authority check

The current source I read changes no route, consent, lease, reader, worker, storage, clock or retirement owner:
- Copy reads only the displayed list.
- The route line in the archive confirmation follows the chosen policy (`ArchiveLinksController.java:130-134`).
- Gating at I2P Load and the debugger is unchanged (`WebActivity.java:933, 2619-2625`).

## 5. Final verdict

**REWORK (and the coverage check is not passed).** Both skins are below their floors, and the whole-batch requirement fails on L1–L6.

Order of work:
1. L1 and L5 (disabled and error state across every rule site).
2. L2 (route-sheet icon, scrolling, and evidence at 1.3/1.5/2.0).
3. L3 and L4 (icon slots and word breaks).
4. L6 (Credits, Guide, archive-child box, B Names).
5. Fill the evidence gaps above with production-bound frames.

Round 11 is already authorized. This verdict grants no runtime, device, TalkBack, final-implementation, Astra/high or integration approval.