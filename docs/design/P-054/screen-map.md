# Production screen/action/state map

Current main baseline: `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`.
This inventory is based on actual production classes/resources, not mock counts.

| Owner | Resource layouts | Skin mapping |
| --- | --- | --- |
| `crypto/crab/app/purl/i2p/I2pVisitActivity.java` | `i2p_visit_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/tor/TorActivity.java` |  | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/AboutActivity.java` | `about_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/AppearanceActivity.java` |  | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/I2pNamesActivity.java` | `i2p_names_activity`, `simple_list_item_single_choice` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/MainActivity.java` | `main_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/PurlActivity.java` | `info_layout`, `parameter_layout`, `purl_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/SettingsActivity.java` | `settings_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/ShareActivity.java` |  | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/SharingServersActivity.java` | `sharing_servers_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/UserGuideActivity.java` | `guide_activity`, `guide_adjust`, `guide_dictionary`, `guide_trigger` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/VisitActivity.java` | `visit_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/addressbook/AddressBookActivity.java` | `address_book_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/addressbook/AddressBookDetailActivity.java` | `address_book_detail_activity`, `address_book_dialog_remove` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/addressbook/BookmarkTransferActivity.java` | `bookmark_transfer_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/preprocess/ClipboardActivity.java` |  | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/preprocess/ContextActivity.java` |  | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/preprocess/OpenLinkActivity.java` |  | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/web/PrivateLibraryActivity.java` | `private_library_activity` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/web/WebActivity.java` | `webview_activity`, `webview_console_dialog` | Shared original owner; B/E semantic presentation |
| `crypto/crab/app/purl/ui/web/WebViewExportActivity.java` | `webview_info_dialog`, `webview_save_dialog` | Shared original owner; B/E semantic presentation |

## Action and state preservation

| Flow | Existing actions and real state owner retained in both skins |
| --- | --- |
| Entry | Launcher: B local editor / E task home. Share, VIEW, selection cut/edit keep original routers and intent extras. No appearance handler reads clipboard. |
| Cleaning | Source/output fields; manual/rule decisions; occurrence order/fragment labels; full explanation; Reset, Undo, Detail, Preview, Share, Guide; original CleaningSession and draft restore. |
| Saved | Topic filters; list/error/empty; Add/Edit/Delete; Visit/Copy; original-key collision/missing refusal; import/export preview, selection, counts, apply, cancellation/results. |
| Visit | Inert URL draft; explicit Open dispatches through RequestUtils to original WebActivity/I2pVisitActivity. Existing route/consent/opening setup remains authoritative. |
| Viewer | URL/load/reload; route/status/details; DNS/VPN/capture notices; scripts/forms consent; request and response inspection; STEP/DROP/RUN; timeout prompt; console/save/archive; loading, blocked, paused, error and completion all remain actual WebActivity state. |
| I2P | Start identity/limits consent; preparing/readiness/explicit Load; expiry; Stop/retirement/recovery and naming setup/add/replace/delete remain original controller/service/session decisions. |
| Archives | Provider import, sealed capture/export, offline pixels, Links/explicit online child, retirement/local recovery remain original owners. Appearance code never changes WebSettings. |
| Library | Actual list/quota/cleanup; CHOICE/SELECT/POST/RAW; native final image display; range edits/order; Keep/Delete/abandon; reader/worker ownership and no-backup policy remain original PrivateLibrarySession. |
| Live | Send/Receive setup; code/consent/server/route confirmation; separate Tor readiness; offer Receive/Decline; progress/ACK/local receipt/error/expiry/cancel; opaque warned Save/Delete all retain original live owners. |
| Settings | Screen protection, Tor preference, JS, Safe Browsing, servers, trusted names, language; added Appearance selection only. About/guide/current external app actions retained. |

## Activation boundary

Existing Activity contexts, dialogs and adapters keep the stack's original effective
appearance. Explicit selection and automatic system mode changes display a pending
notice. Normal closure of the final screen permits activation on the next UI entry.
Configuration handoff keeps the presentation pin. Appearance never initiates
recreation, finish, pause, route restart, renderer retirement or resource refund.
A fresh process uses persisted preferences and the current system setting while
existing feature restoration follows its original contract.

Required device coverage is pending separate runtime approval; this map is not a
runtime acceptance record.

## Current round4 presentation bindings (unaccepted source)

The original owner/action inventory above remains the preservation checklist.
The current source introduces the following view-only seams so host fixtures
can exercise production composition without native authority. It is awaiting
final source-matched validation and the round4 independent design verdict.

| Area | Production composition/binding | Feature owner retained |
| --- | --- | --- |
| Viewer | B compact host/disclosed full URL and severity pills; E host/status band; header/stage/dock; `ViewerPresentation` and `ShareScrollView`; same page/details views | `WebActivity`, renderer/route/form/debugger/archive owners |
| I2P | Full viewer scene plus `I2pVisitPresentation.Panel` stage, enabled-action/reason/time/limit binding | `I2pVisitActivity` and original preparation/controller/generation owner |
| Consent | B/E dialog layouts, real decision buttons, warning icon/body binder | Original consent callbacks; presentation never grants consent |
| Library/live | Skin builders, exact item rows, Limits disclosure, pinned decisions; B explicit kept-item chooser/review; E pre-start direction navigation and grouped Tor/consent | `PrivateLibrarySession` and original review/live/reader/worker actors |
| Saved | Real grouped adapter rows, type icons/counts, direct actions and overflow | Detached record identity, original edit/delete/DAO/transfer paths |

New fixture states include populated Saved, full viewer/I2P scenes, consent,
expanded Limits, kept-item chooser and name replacement. Their source preparation
is not a passing render, device check or feature acceptance. Earlier scene2 images
exposed a clipped dock despite weak local-size assertions; the strengthened
visible-bounds tests and final renders must resolve that before submission.

## Round 5 additions (host presentation only)

- Viewer: `viewer_state_bar` (pinned, between `viewer_stage` and the task bar) holds the existing
  `tor_retry`/`tor_load_page`/`viewer_close` and, after `ViewerPresentation.pinI2pActions`, the I2P
  Start/Cancel/Load/Check buttons; `I2pVisitPresentation.apply` now receives the viewer root.
  Dense (large text, <600dp tall) task bar is one icon row (labels as descriptions/tooltips).
  Blocked route: severity panel + `viewer_state_title`/`viewer_state_footnote` when no page exists.
- Clean (Zorro): `clean_dock_grid` replaces the Flow dock.
- Saved: `ActualSavedPopulatedHostTest` renders the complete production layout with production adapters.

## Round 6 additions (host presentation only)

- B bottom navigation (`AppearanceActivity.compactDestination`): at fontScale >= 1.3 on phones the four destinations are one icon row; label = content description + tooltip.
- Inspector (B/E layouts): `enable_debug` row retitled "Pause new requests" with `debug_pause_hint`; Step/Drop/Run all outlined; B `inspector_sections` toggle jumps the one scroll to
  Debugger/Console/Requests (nothing hidden); duplicate inner "Network details" heading removed; sheet over a state scene hides the empty `viewer_page_pane`.
- `viewer_scripts_pill` forwards to `native_forms_javascript` (existing command) while `updateNativeFormsNotice` shows the notice; B chevron only then.
- Archive recovery: neutral `archive_recovery_not_shown`; `archive_import_again` forwards to the existing `open_archive` Import command.
- Consent: `ViewerPresentation.nativeFormsConsentView`/`consentFacts` (lead + icon facts, `R.id.consent_body` keeps the original sentence as its description).
- Library: B Delete is a red text button; E Send setup omits the repeated title/route badge and shows the item first.

## Round 6 final additions (human-approved)

- Saved rows: `address_remove` is gone from both item layouts; `AddressRecycleAdapter` keeps the confirmed-delete dialog as one Runnable reached only from the overflow (`address_more`) menu item; Open forwards to the row click.
- Inspector queue: `debug_queue` rows from `RequestDebugger.queue()` (read-only copy of the live pauses).
- E masthead: single severity icon; `viewer_scripts_pill` chevron under the existing-command guard.

## Round 7 additions (host presentation only; no SPEC edit)

- Viewer notices (both skins): `tor_privacy_notice` keeps the complete existing DNS string and its visibility rule, drawn as a compact band (13sp, no card chrome); `native_forms_status` is 14sp
  in a 12dp-padded card; the forms commands (`native_forms_enable`, `native_forms_javascript`, `native_forms_help`) stack only at fontScale >= 1.3 (`ViewerPresentation.arrangeFormsNotice`).
- Notice cap (`ViewerPresentation.pageShare`): 0.45 of the stage; 0.55 on a short (< 700dp) screen; 0.62 at fontScale >= 1.3; >= 0.68 beside an open wide pane. It is only a cap.
- Zorro: the masthead status band (`viewer_network_panel`) lives in `viewer_top`; on a short screen at large text (`ViewerPresentation.dense`) the whole panel is carried by the notices scroller instead
  (`placeNetworkPanel`; ids, children and the Activity's visibility ownership unchanged).
- Inspector: `viewer_details_sheet` is a child of the root constraint layout (phone: between `viewer_top` and `viewer_state_bar`; wide: a 400dp full-height pane at the end edge, the stage ends at its start).
  E Step/Drop/Run use 10/12dp padding and no minimum width so the three commands share one row at ordinary text.
- `refreshDebugControls` reads one `RequestDebugger.queue()` snapshot for head, count and rows.
- Clean: `design_open_via_direct|tor|i2p` (whole phrases, four locales) replace the "Open via %s" slot; ru `detail` = "Подробности".
- Library E Send setup (pre-start): the live notice, TLS text, servers and the Receive hint are unboxed prose/footnotes; the session card, Confirm and every string/control are unchanged.
- Saved E search field declares `e_ic_search` (B already did).
- Fixtures: `ProductionLayoutsTest` no longer renders the JavaScript/native-forms consent dialogs (production builders are only reachable from the app module; those renders are `ActualConsentDialogsHostTest`).

## Round 8 additions (host presentation only; no SPEC edit)

- State scenes: `ViewerPresentation.arrangeNoticeOrder` places the DNS warning and forms notice after the state's own panels (back to layout order over a page); `arrangeI2pFacts` puts Route checks after the disabled Load's reason.
- Zorro at fontScale >= 1.5 (`LARGEST_TEXT`): one-line route status with chevron to the existing Network details, whole status in the route line's description and polite live region; single icon-over-label dock; Inspect count on the disc corner. Separators that would dangle are invisible (`trimSeparators`).
- Zorro inspector: Step primary, Drop danger, Run full-width (phone); wide pane keeps one row. Library Select ordering is 2+1; hints use the muted ink. Forced route sheet: neither radio checked, dimmed labels. Clear's live-offer Decline is a red text button. es `drop` = "Descartar".
- Host fixtures: one effective-JS input for the pill and forms notice; the scripts pill is shown in Direct scenes as in production; declared TextView icons placed for the picture; new `ActualSavedEditorTransferNamesHostTest` (composition only).

## Round 8d additions (host presentation only; approved SPEC U-3.7 clarification)

- Viewer DNS notice (both skins, all sizes): lead sentence + chevron -> existing Network details; `viewer_privacy_full` in the details pane holds the complete warning; notice description = complete warning (`ViewerPresentation.showPrivacy`).
- Large text: compact forms notice (Enable JavaScript + help share a row), smaller scaled bases, single icon-over-label dock in both skins at >= 1.5, overline hidden, caps 0.92 (large) / 0.95 (320×480@200%); Zorro keeps the scripts pill only at 320×480@200%.

## Round 9 additions (host presentation only; no SPEC edit; supersedes the round 8d large-text bullet above)

- Viewer large text: the 12/13sp base-size cuts are removed (the lead keeps its layout 13sp, the forms status 14sp, the commands their style size; dense state-bar buttons are 13sp). The loaded-page notices window is capped at 0.60 of the stage at fontScale >= 1.3 (page >= 40%) and ends on a notice boundary (`ShareScrollView.setSnap`): a notice is wholly drawn or wholly below the fold, with no fade over its last line (the always-drawn scrollbar remains). Not applied on 320x480@200% (cap 0.95, a measured limit with the lead at the window's top).
- Where the forms notice falls below the fold at 200% (`large-text-first-frame.txt` per cell), its Enable JavaScript command stays one tap away through the scripts pill, which stays drawn in both skins (Zorro: beside the route line at >= 1.5). Forms-notice compaction is NOT done (the approved U-3.7 clarification does not alter it).
- Clear >= 1.5: one combined "route · page" pill while the route is a single phrase and the page outcome is loaded/not loaded (`ViewerPresentation.combineStatus`); a reason line, loading or failed page keeps its own pill.
- Inspector >= 1.3: Step/Drop/Run follow the paused summary and precede the queue rows; Zorro's Step/Drop pair weights 0.85/1.15 with hyphenation; Clear's sections stack vertically at >= 1.5 (labels whole, check kept). Clear's Step is the filled primary, Drop outlined with the trash icon, Run a text button; the disabled I2P Load has Btn.Disabled tokens (2dp boundary, hourglass).
- Details forwarders (DNS lead, Zorro route line): the accessibility action label follows the toggle ("Network details" / "Hide network details").
- Clear navigation at large text: all labels when each fits its quarter on one line, else only the selected label (width permitting; icon-only otherwise, stated at 320dp@200%); rail labels use a 4dp side padding. Zorro's `E.Widget.Purl.Button.Text` clears the inherited ink stroke (a text button is a link-coloured label).
- Host profiles added: viewer scenes 1.3 and 1.5; core screens 411dp@200% and 411dp@130%.

## Round 10 additions (host evidence only)

- Disabled actions with a reason (Library Keep/Send/Links/Receive later, I2P Load) use `ui/DisabledActionStyle`; it is applied after each owner's `setEnabled`.
- Settings (Clear) hides the decorative icon tiles at fontScale >= 1.5; Clean (Clear) pins Share/Copy/Save above the destinations at that size on phones.
- Viewer dialogs (console, save, info, Links list, online confirmation) are rendered by `ActualViewerDialogsHostTest`; plain `Dialog` windows use `Purl.PlainDialog` (Material3 parent). The richer `viewer_save`/`viewer_console` template details are not implemented (see the round 10 handoff §3).

## Round 10 completion additions (host evidence only)

- Save sheet and Console are the skins' `viewer_save` / `viewer_console` compositions (production layouts `webview_save_dialog`, `webview_console_dialog` and their `e_` variants); the Console carries an approved Copy console log command in both skins (SPEC B-5a).
- B Clean at fontScale >= 1.5 pins Share/Copy/Save and hides the destinations bar while scrolling down; segmented controls stack when a label would be cut; Zorro Step/Drop stack when Drop would wrap.

- Console Copy (SPEC B-5a): header icon button in both skins (`console_copy`), enabled while rows exist; `ConsoleCopy` builds/bounds the text and hands one clip to the clipboard.
