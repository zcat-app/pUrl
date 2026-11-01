# Option B — Clear cards

Design-only exploration (2026-10-20). Android XML rendered to PNG with the shared Robolectric
renderer. No app code was changed, no emulator was used, and nothing here is runtime or
accessibility verification.

## Idea

A calm, light-first Material 3 app. The cleaning editor is the home screen. Every task sits on
rounded cards on warm "paper" (`#FAF8F4`), and each screen has one clear primary action.
Explanations are short and plain. The full legal or diagnostic wording is one tap away and is
never removed.

- **Brand:** cobalt ink (`#2644B0` light / `#B6C4FF` dark), with a small amber "clean" spark in
  the mark (`logo_mark`). The old violet is gone; cobalt reads as "link" without shouting.
- **Signature visual:** the original link is shown with every removed parameter **struck
  through**, directly under the cleaned link. The user sees what changed without reading a
  table.
- **State is always word + shape + colour.** "Kept" has a check-circle on a cobalt-tonal pill.
  "Dropped" has a minus-circle on a neutral pill. Routes show their name and an icon on their
  own tint: Tor (layers icon, lilac), I2P (hub icon, apricot), Web/Direct (globe, sage),
  Offline (cloud-off). Status pills read "Tor · Ready", "Tor · Connecting", "I2P · Not
  started", "Page blocked" and so on.

## Information architecture

Phone: a labelled bottom bar (a RadioGroup, so the selected destination has a real checked state) with four destinations, plus Settings as a gear in the app
bar of **every** tab (the single phone rule). Wide (w600dp+): a navigation rail with the same four destinations and Settings pinned
at the bottom.

| Destination | Contains |
| --- | --- |
| **Clean** (home) | Landing with a clipboard suggestion, paste field and "ways in" (`screen_home`), the editor (`screen_clean`), manual entry (`screen_clean_empty`) and the explanation sheet (`screen_clean_explain`) |
| **Saved** | Address book with search, topic filters and groups (`screen_addressbook`), empty state, edit (`screen_addressbook_edit`), import/export (`screen_addressbook_transfer`) |
| **Visit** (was Browse) | Open a link in the viewer with an explicit route, open a saved snapshot, I2P visit and I2P trusted names (`screen_browse`) |
| **Library** | Private library with Keep/Delete decisions and quota (`screen_library`), Send live / Receive live (`screen_send_receive`, `screen_send_live`) |
| **Settings** (gear / rail) | Privacy & network, Appearance, Help & info (`screen_settings`); Sharing servers, User guide, About |

The **viewer** and the **I2P visit** are full-screen tasks with no bottom bar. They have a
close button, the fixed route pill, the page, and a four-item labelled action bar (Reload,
Save, Inspect, Details). JavaScript state is a tappable pill ("JavaScript off ›") that opens
the per-viewer choice.

There are four tabs, not five, because labels must still fit at 200% text. "Settings" at
26sp does not fit a fifth of 411dp, while "Library" at 26sp fits a quarter.

## Screens rendered (`res/layout/screen_*`)

Required (22): home, clean, clean_empty, clean_explain, viewer, viewer_starting,
viewer_js_consent, viewer_form_consent, viewer_inspector, viewer_save, archive, i2p_visit,
i2p_names, addressbook, addressbook_edit, addressbook_transfer, library, send_receive,
sharing_servers, settings, guide, about.
Extra states (round 2):
- **Clean:** `clean_rule` (site-rule keep), `clean_edited` (direct edit warning).
- **Viewer:** `viewer_direct` (SPEC B-13 checks), `viewer_details`, `viewer_blocked`, `viewer_onion`, `viewer_enable_js`, `viewer_console`, `viewer_archiving`.
- **Archive:** `archive_empty`, `archive_recovery`.
- **I2P:** `i2p_start`, `i2p_stop`, `i2p_stopping`, `i2p_details`.
- **Saved:** `addressbook_delete`, `addressbook_empty`.
- **Library:** `library_choice`, `library_select`, `library_post`, `library_delete`, `receive_opaque`, `send_setup`, `send_live`.
- **Other:** `browse` (the Visit tab), `clean_largetext` and `viewer_largetext` (the fontScale ≥ 1.5 arrangements, rendered only at 200%), `stress_cs` (Czech length check).

Dialog parents that are not screens themselves are named `parent_*`.

Wide overrides in `layout-w600dp/`: home, clean (result | parameters), addressbook
(list | detail), library, settings, viewer (page capped at 720dp | "Route and page" side
panel), i2p_visit (status | warnings), addressbook_transfer (summary | rows). All other screens
use the rail plus a centred 640dp reading column. Dialogs (560dp) and sheets (640dp) are
centred.

## Capability map (FEATURES.md → where it lives)

### Entry points
| Capability | Home in option B |
| --- | --- |
| Launcher → home menu | Clean tab landing (`screen_home`): paste/type field and an **explicit "Paste from clipboard"** button. pURL never previews the clipboard on its own ("pURL reads your clipboard only when you tap Paste."). The Home "Exit" button is dropped (system back), and the menu is replaced by the bar |
| "pURL - cut" silent clean + Toasts | Unchanged (no UI). Explained on Home "Clean links from other apps" and in Guide p.1 |
| "pURL - edit", Share, ACTION_VIEW → editor (external mode) | `screen_clean` with "Original · from Share · read-only"; Reset is in the app bar |
| Manual entry mode | `screen_clean_empty` (focused field, paste chip, "Check parameters", 3-step explanation) |
| `.i2p` → I2P visit; onion → Tor confirmation | Browse note "…i2p links always use the separate I2P visit. .onion links always ask to use Tor"; dispatch unchanged |

### Editor (2.2)
| Capability | Where |
| --- | --- |
| Original URL (read-only in external mode, editable in manual mode) | Result card, below the cleaned link, dropped parts struck through; manual: field in `screen_clean_empty` |
| Edited/cleaned URL (editable in external mode) | `screen_clean_edited`: editable "Cleaned link (editable)" field with a warning banner "Edited directly…" |
| Parameters-found alert | "1 kept · 4 removed" pills on the result card; "5 parameters" heading |
| Undo (20 steps / 256 KiB), history-cleared notice | Labelled "Undo" button in the parameters heading; the history notice is a tonal banner in the same place |
| Reset to automatic choices | Labelled "Restore defaults" button in the parameters heading |
| Control panel: Use Tor switch | Inside the result card: "Open via Tor" plus a **"Route: Tor ▾"** state control (a Direct/Tor menu that writes the same global preference), with the note "Route applies to all links…". Tablet and Visit keep the Direct/Tor segmented control |
| Detail / Preview / Share | Parameters are always listed (no Detail step); Preview = "Open via …"; Share = primary filled button; plus Copy and Save (to Saved) |
| User Guide (info icon) | App-bar help icon |
| Per-occurrence Keep/Drop with spoken label | Each row has a `MaterialSwitch` (on = keep) with `contentDescription` "Keep parameter n of N, query/fragment, name"; state pill Kept/Dropped |
| Explanation lines (default, bundled rule, duplicate, explicit choice) | Row text in plain words; full reasoning in the explanation sheet (`screen_clean_explain`) via the info button. Raw enum names (YOUTUBE, DUCkDUCK) are replaced by display names (needs a name map in code) |
| Duplicates, fragment (#) parameters on novinky.cz | Rows 3 ("repeated name") and 4–5 ("After # · n of 5") in the sample |
| Empty state "No Parameters were found" / non-http warning / empty-output error | `screen_clean_noparams` (rendered); the non-http warning and empty-output error use the same warn banner / field error (described) |
| Draft survives rotation / process restore | Behaviour, unchanged |

### Viewer (2.3)
| Capability | Where |
| --- | --- |
| Fixed route with text + symbol, never a switch; no "Protected" badge | Route pill at top ("Tor · Ready" with layers icon), live region |
| Direct checks (VPN, DNS leak, WebRTC leak) | `screen_viewer_direct`: three neutral pills with icons ("VPN: No VPN reported", "DNS leak: Not tested", "WebRTC leak: Not tested"), never a green badge; `screen_viewer_details`: the full scope and limitation texts |
| Page summary (loading / loaded / failed + reason) | "Page loaded" / "Page blocked" pill; failure reasons as an error banner under the pills |
| Network details (route details, VPN scope, leak paragraphs, scope notes) | "Details" action → side panel (tablet) or sheet (phone); summary shown in `screen_viewer` w600 |
| Request counter | "37 requests" pill (opens Inspector › Requests) |
| Tor DNS privacy notice | Amber strip under the pills (phone, short form + "›" to full text); full text on the tablet side panel |
| Tor connection panel (connecting / timed out / unavailable / not responding / ready-load) | `screen_viewer_starting`: indeterminate progress and a 4-step status list; a sticky task bar with Stop and a disabled "Load page" plus its reason. `screen_viewer_blocked`: failure message, blocking reason, Retry connection / Close viewer (Retry appears only on failure) |
| Blocking reasons | Shown in the same status card as an error banner (never hidden in compact mode) |
| Cancel / Stop loading, Close viewer | "Stop" in the status card; close (×) in the top bar |
| Status line / console | Inspector › Console tab |
| JavaScript panel + "Review JavaScript choice" | "JavaScript off ›" pill → JS dialog; tablet side panel card |
| Redirect cookie / body-capture info rows | Tonal/error banner under the pills (not rendered) |
| Native forms notice + Enable/Disable/Retry forms, Enable JavaScript, "Why enable JavaScript?" | Banner "Scripts are off. Forms are blocked until you allow them for this viewer." + "Allow forms…" (`parent_viewer_forms`); dialog `screen_viewer_form_consent`; Enable-JavaScript dialog reuses the dialog pattern |
| Inspection notice (scripts off) | Inspector request card: "Request bodies can’t be inspected while JavaScript is off." |
| Advanced: debug switch, Step/Drop/Run/Reload, paused header, I2P timing texts | The inspector section is one labelled picker ("Section: Debugger ▾", a menu with Requests / Console / Debugger). Debugger: paused queue, "Pause new requests" switch and request card. The sticky footer holds Step / Drop oldest / Run all / Reload (`screen_viewer_console`). I2P timing is in `screen_i2p_details` |
| 60-second "Request still paused" prompt (never auto-decides) | Inline at the top of the Debugger section (`screen_viewer_inspector`, response variant `screen_viewer_inspector_response`). **Keep waiting is the primary action**, followed by Step / Drop oldest / Run all, debug off. The debugger bar (`screen_viewer_debugger`) is hidden while a prompt shows, so no action appears twice |
| Request/response cards, console log | Debugger "Next request" card; Requests and Console tabs |
| JS-with-Tor/I2P dialog | `screen_viewer_js_consent`: "Keep JavaScript off (recommended)" is primary, "Turn on JavaScript for this viewer" is secondary, plus Cancel |
| Onion override dialog | `screen_viewer_onion` |
| Save dialog (Add to Address Book, Download MHT, Close) | `screen_viewer_save` sheet, with the default file name shown |
| Archiving progress/result dialogs, busy/permission toasts | `screen_viewer_archiving`; results use the same dialog |

### Archive (2.4)
| Capability | Where |
| --- | --- |
| Import drop-zone | `screen_archive_empty` (from Browse › "Open a saved snapshot") |
| Offline badge, source category, fixed policy notice | `screen_archive`: "Offline snapshot" pill, "JavaScript off", notice + "Source: Web (declared by the saved page; unverified)" |
| Recovery panel / Display local snapshot | `screen_archive_recovery` |
| Links status + Links list + "Open online?" confirmation with route | Sticky "Links — open online" button → sheet with counts; the selected row **expands inline** into the confirmation with the destination, a Tor/Direct segmented route, the plain warning, and "Open online" / Cancel |
| In-page link tap Toast | Unchanged; summarised under the headline ("Links in the page don’t open…") |

### I2P (2.5, 2.12)
| Capability | Where |
| --- | --- |
| Start I2P dialog + identity checkbox | `screen_i2p_start` |
| Route summary + phases + elapsed | `screen_i2p_visit`: "I2P · Connecting" pill, phase heading, progress, a 6-step checklist, attempt line |
| Load / Cancel connecting / Stop I2P… / Check retirement again | Sticky task bar on `screen_i2p_visit`; `screen_i2p_stop` (dialog over the ready state); `screen_i2p_stopping` with "Check retirement again" |
| Privacy/DNS notice, resource rules, details/traffic | Amber warning, tonal rules banner, "Limits and traffic" row |
| Trusted names link | Row in the I2P visit; also Browse and Settings |
| Names list, selected detail, Add / Replace / Delete, exact confirmation | `screen_i2p_names`: the selected row (2dp outline + "Selected" pill), Copy / Replace… / Delete…, and an inline confirmation showing the **full 516-character Destination**, provenance and the new mapping before "Delete this mapping" |
| Storage/generation status, first-use setup | Status line "Local mappings · generation 7"; the first-use "Review setup with no trusted names" uses the same confirmation panel |

### Saved (2.6–2.8)
| Capability | Where |
| --- | --- |
| Topic filter (multi-select, All) | Filter chips with a check icon and tonal fill + outline (not fill only) |
| Cards: name, destination label, description, URL, topic, timestamp | Cards grouped under topic headings; destination pill (Web / Onion service / I2P · Eepsite) |
| Delete (with confirmation), Visit, Clipboard | Card "⋮" (named per card) → Visit / Copy link / Delete; `screen_addressbook_delete` |
| Add | "+" icon button labelled "Add link" in the app bar (no FAB covering content) |
| Empty / error states | `screen_addressbook_empty`; storage error = error banner, Add disabled |
| Add/Edit fields + validation + destination label | `screen_addressbook_edit`: Name, Topic (+ suggestion chips from existing topics — *new*), Link with error stroke + icon + message, Description, meta line "Destination: Web"; Visit, Copy link; sticky "Save changes", disabled while the link is invalid and shown with the reason; app-bar Delete |
| Bookmark transfer: export, import, counts, per-row selection, conflicts | `screen_addressbook_transfer`: export/import cards, count tiles, checkbox rows (excluded rows disabled with their reason), sticky "Import 4 new links" + Cancel |

### Library and live delivery (2.9–2.11)
| Capability | Where |
| --- | --- |
| Not-scanned / no-backup notice, quota, hidden items | Top tonal notice; quota card with a progress bar and the counts |
| Import saved HTML/MHT, Refresh/retry cleanup | "Import saved page" tile; cleanup retry sits in the quota card overflow |
| CHOICE / SELECT / POST / RAW modes, metadata, Keep/Delete, Display retained page, Links | `screen_library_choice`, `screen_library_select`, `screen_library_post`; the RAW pending card is on `screen_library` |
| Delete / abandon dialogs | `screen_library_delete` (abandon uses the same dialog) |
| Send live / Receive live setup, code, Tor checkbox/route, consent checkbox, confirmation | `screen_send_setup` (Tor checkbox + status, consent, "Confirm and create code", disabled "Receive later" with its reason); `screen_send_receive` (offer); `screen_send_live` (code, progress) |
| End states, opaque file "Save to Downloads…" | `screen_receive_opaque` |
| Sharing servers (official/custom radios, fields, errors, effective addresses, help, Save/Restore) | `screen_sharing_servers`: radio cards (selected = 2dp outline + radio), custom fields with an inline error, status banner (live), privacy card, sticky "Save server pair" |

### Settings, Guide, About (2.13–2.15)
| Capability | Where |
| --- | --- |
| Protect screen content (+ status texts) | Settings switch row; saving/error states as a banner under the row |
| Tor preference, JavaScript, Safe Browsing | Switch rows with plain explanations |
| Sharing servers, I2P trusted names | Chevron rows |
| Language (cs/en/es/ru) | Radio list with endonyms (Čeština, English, Español, Русский); selected = radio + outline + medium weight |
| Theme | System / Light / Dark segmented control. **New** (today the app follows the system only) |
| User Guide (3 pages) | `screen_guide`: page 1 "How cleaning works" with a before/after demo; pager with dots, "Previous" and "Next: the viewer". Content must be rewritten to cover the current app |
| About: version, description, contact, "Our apps" | `screen_about`; "Our apps" is collapsed to one row; Credits and licences row *(new)* |

## Tokens (light / dark)

| Token | Light | Dark | Use |
| --- | --- | --- | --- |
| bg | #FAF8F4 | #121316 | page |
| surface | #FFFFFF | #1B1C20 | cards |
| surface_low | #F5F2EC | #17181C | bars, sheets, dialogs |
| surface_container / high | #EFEBE3 / #E7E2D8 | #222329 / #2C2E35 | tonal cards, pills |
| on_bg / on_surface_variant | #1B1C1F / #46484F | #E5E3E8 / #C4C6CF | text |
| outline / outline_variant | #74767E / #DCD7CD | #999CA5 / #3B3D44 | control boundaries / decorative dividers |
| primary / on_primary | #2644B0 / #FFF | #B6C4FF / #0C2378 | brand, primary actions, selected nav pill |
| primary_container / on | #DDE3FF / #0E2270 | #2D4294 / #E0E6FF | result card, tonal buttons, selected segments and chips |
| primary_soft | #EEF1FF | #1E2440 | selected-row fill (always with a 2dp primary outline) |
| on_error | #FFFFFF | #690005 | danger button label |
| disabled_container / on_disabled / disabled_outline | #ECE8E1 / #5E6068 / #8A8C94 | #26272C / #A9ABB3 / #75777F | disabled actions, always shown with a visible reason |
| ok / warn / error (+ containers) | #1D6B3A / #7A4A00 / #B3261E | #8FD6A4 / #F3C46C / #FFB4AB | status |
| tor / i2p / direct containers | #ECE3F7 / #FBE3D6 / #DDEBE8 | #3A2A55 / #4D2A17 / #1D3833 | route pills (always with name + icon) |
| accent | #F2B33D | #F5C15F | logo spark only |

Contrast: `contrast-report.txt`. All pairs pass in both themes. Body and secondary text are
≥ 7:1, text buttons ≥ 4.5:1, and boundaries, icons, selected outline and nav pill ≥ 3:1.

## Type scale (system sans; mono for URLs and parameters)

Display 30sp medium · Headline 24sp medium · App title 22sp medium · Title 18sp medium ·
Title small 16sp medium · Body 16sp (line height ×1.35) · Secondary 14sp (×1.35) ·
Label 14sp medium · Section 14sp medium primary (heading) · Mono 15sp (×1.3), Mono small
14sp · Nav labels 13sp. Nothing is below 13sp. Text styles are **view** styles, so
`lineSpacingMultiplier` really applies.

## Components

- **Cards** (`Card`, `Card.Tonal`, `Card.Primary`): 20dp radius, 1dp `outline_variant` or
  tonal fill, no elevation.
- **Buttons**: pill shape, 48dp minimum, sentence case, max 3 lines. Filled = the one primary
  action; Tonal; Outlined; Text; Danger filled and text. Action rows use
  ConstraintLayout `Flow` so they **wrap** instead of squeezing at large text.
- **Segmented control** (`MaterialButtonToggleGroup`): the selected segment gets a tonal fill,
  a check icon and medium weight. **Route segments** always keep their route icon. The
  selected one adds a check badge, a surface fill, a 2dp primary outline and a bold label. The
  unselected one has no fill. Share stays the only filled control on the result card.
- **Chips**: pill-shaped checkable MaterialButtons (`Btn.Chip`) in a wrapping Flow. Selected =
  tonal fill + primary outline + check. Used for topic filters and topic suggestions.
- **Disabled actions** (`Btn.Disabled`): own tokens, a 2dp boundary (≥ 3:1), a lock or other
  state icon inside, and a visible reason next to them.
- **Debugger bar**: a pinned row of four labelled actions (icon pill over label), with Step oldest as primary.
- **Pane titles**: every sheet and dialog sets `accessibilityPaneTitle` to its own title.
- **Large-text arrangements** (fontScale ≥ 1.5, needs code): the bottom bar hides on scroll,
  Share is pinned on Clean, and the viewer shows the host on one line, a "Show full address"
  expander and one combined route + page status pill.
- **Sticky task bar**: while a route is not ready, the viewer's action bar is replaced by the
  task actions (Stop / Load page + reason, Retry / Close viewer, Check retirement again).
- **Pills**: 18dp icon + word on a tint; used for state, route and counts.
- **List rows**: 40dp tonal icon badge, title + description, trailing chevron / switch /
  external-link icon, 64dp minimum.
- **Bottom bar / rail**: a `RadioGroup` of `RadioButton`s (`NavItem` style): a real checked state in XML, sp labels that wrap to 2 lines, and a solid primary pill on `state_checked`.
  Selected = a solid primary pill behind the icon (≥ 3:1 against the bar), primary medium
  label, and `tag="selected"`. In code, the implementation must set `isSelected` and a
  `stateDescription`.
- **Sheets** (28dp top radius, handle, scrolling body, optional sticky footer) and **dialogs**
  (icon, centred headline, scrolling body with a fade edge, stacked full-width actions,
  primary on top).
- **Banners**: info / tonal / warn / error, icon + text, 12dp radius; live regions where
  status changes.

## Accessibility decisions

- Headings: `accessibilityHeading` on app titles, card titles, section labels and dialog
  titles.
- Every icon-only control has an action label ("Undo last change", "Restore automatic keep
  and drop choices", "Close viewer", "More actions for Tor Project blog", "Copy cleaned link").
  Decorative icons use `importantForAccessibility="no"`, and dialog parents behind the scrim
  use `noHideDescendants`.
- Not colour alone: Kept/Dropped pills with icon + word; route pills with name + icon; filter
  chips and segments with a check icon; selected rows and radio cards with a 2dp outline; field
  errors with a 2dp error stroke, an error icon and a message; the pending library item with
  an amber outline and an hourglass + "Decide: keep or delete".
- Live regions: route pill, status cards, paused queue, offer card, server status, I2P names
  status.
- Targets: buttons and rows ≥ 48dp; switches, chips and icon buttons have 48dp touch size.
- Reflow: all heights wrap; fields are multi-line, so nothing scrolls sideways; button and chip
  rows wrap with Flow; navigation labels fit at 200% in English (4 tabs). The viewer chrome is
  compact (one-line URL) and the task bar keeps Load / Stop / Retry visible.
- **Line-break rule** (`tools/zw.py`, display only; source strings stay clean and only non-editable views use the `*_zw` display copies): URLs break after `://`, between host labels
  and after `/ ? & # = -` in path, query and fragment. Wormhole codes break only at hyphens,
  file names after `-` and `_`. Copy, share and save must use the text without U+200B. A
  single label longer than the line (onion and b32 labels) is the only case that still breaks
  inside a token.
- Keyboard focus: clickable rows use `bg_row` (2dp primary ring + tint). `screen_clean_empty`
  shows field focus.
- Settings "Protect screen content" shows the full limits disclosure (rule 12).
- Honesty: "Cleaning happens on this phone"; "Dropping is a default, not a verdict"; "Keeping
  it off does not guarantee anonymity"; "This does not promise safety or anonymity"; DNS
  warnings for Tor and I2P are kept. There is no "Protected" or "Anonymous" badge anywhere.

## Adaptive rules

- < 600dp: bottom bar, 16dp gutters; the viewer is full screen with a 4-item action bar.
- ≥ 600dp: rail (96dp), 24dp gutters, reading column ≤ 640dp, two-pane screens up to 1120dp.
  The viewer page is capped at 720dp with a 400dp side panel. Dialogs are 560dp and sheets
  640dp wide (`dialog_w` / `sheet_w`, which are `-1px` = match_parent on phones).
- 320dp compact: the same layouts; titles and pills wrap.

## Known limits / items needing code

- The renders are static and taken at the top of each screen. The Clean screen's parameter
  rows start below the result card on phones (all five are visible on tablet).
- Nav labels: English fits at 200%. For cs/ru at large text the implementation must fall
  back to showing only the selected item's label (and keep stateDescription). This is not
  renderable here.
- **Visit (formerly Browse) is a new capability** (a free-entry URL opener that does not pass through the
  cleaner). Product decision: keep it, or route Browse → Clean review first.
- The phone viewer shows a one-line URL (middle ellipsis). The full URL is in its content
  description, on tap, in Details and in the tablet side panel.
- Nav selection, `stateDescription` ("Kept"/"Dropped", "Selected") and the switch
  `contentDescription` wording need runtime code; XML can't set them all.
- `TextInputLayout` error text can't be set from XML, so errors render as helper text in the
  error colour + icon + 2dp stroke. In code, use `setError`.
- Renderer quirks found: a TextView with weight placed directly in a horizontal row inside a
  scroll container lost its last line, so the kit wraps weighted text in a container. A
  ConstraintLayout wrap-height dialog under-measured its text, so dialogs and sheets are
  FrameLayout-hosted with a width dimen.
- New behaviour that needs product decisions: the Theme setting; topic suggestion chips;
  display names for site rules (instead of raw enum names); "Copy" and "Save" next to Share on
  the result card; the Clean route segment writing the global Tor preference; the
  explicit-paste-only clipboard; and the Browse tab.
- The phone viewer shows the short DNS warning; the full text (VPN note, Safe Browsing) is
  behind "›" and on the tablet side panel. Reviewers should check that this progressive
  disclosure is acceptable.
- The generator scripts in `tools/` produce all of `res/layout*` and the icons, and add the
  break points to strings: `kit.py`, `screens.py`, `screens_wide.py`, `nav.py`, `icons.py` and
  `zw.py`. Edit the scripts and rerun them rather than editing the XML.

## Round 3 additions
- Icons inside buttons, chips and pills are sized in sp (`icon_btn`, `icon_chip`, `icon_route`), so they grow with the text.
- Sticky decision bars (`decision_bar`) are used for pending library items, post review, received opaque files and live offers.
- Large-text arrangements are `clean_largetext`, `viewer_largetext` and `settings_largetext`.
- New tokens: `result_container` and `result_stroke` (dark result card).

## Round 5 additions (final)
- Phone result card: the struck-through original is behind an expander (expanded on tablet); the route is a "Route: Tor ▾" state control; Share is the only filled control.
- Dialog safety rule: a short warning banner is pinned directly above the confirm action (onion, JavaScript with Tor, Enable JavaScript).
- Green is reserved for Kept and Page loaded. Reduced-inspection states such as Forms enabled use the neutral info tone.
- Tor glyph: an onion. I2P glyph: a hub.
- Minimum text size 13sp everywhere.
- The selected nav icon and its pill are one sp-scaled drawable.
- Large-text arrangements (`*_largetext`) must be chosen at runtime from `Configuration.fontScale >= 1.5`; no resource qualifier exists for font scale.
- New rendered state: `screen_clean_noparams`.
- Round-6 states rendered from the reviewers' completeness lists:
  - Editor: `clean_errors` (non-http warning and empty-output error), `clean_noparams`.
  - Viewer: `viewer_failed` (TLS page failure, Reload), `viewer_direct_blocked`, `viewer_console_full`, `viewer_archive_result` / `viewer_archive_failed`.
  - Archive: `archive_links_error` (link-list error variants).
  - Library: `library_raw_display` (retained page shown inline), `library_cleanup` (working and cleanup-pending, Import disabled with its reason), `library_image` (image record with Fit / Actual size).
  - I2P: `i2p_names_add` (review Add with the full Destination).
  - Saved: `addressbook_transfer_status` (export done, slow provider, failed, import rows).
