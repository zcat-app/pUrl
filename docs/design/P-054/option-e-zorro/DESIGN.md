# Option E: Zorro

Status: design mock (Android XML rendered to PNG on the JVM). Nothing here was checked against app
code, on a device or with TalkBack.

- **Renders:** `png/round-6/` is current (primary Midnight theme). `png/round-6-light/` is the same set rendered with Parchment as primary, so font200, compact320 and tablet exist for the light theme too. Earlier rounds are history.
- **Themes:** **Midnight** (dark) is primary; **Parchment** (light) is the companion. Both are
  complete.
- **Change logs:** `CHANGES-round-2-review.md`, `CHANGES-round-3.md`, `CHANGES-round-4.md` and `CHANGES-round-5.md`.

## Origin: forked from Option D at D round 3

E started as a resource skin over Option D ("Comic Ninja") and kept D's layouts byte-identical
through round 3. For round 4, **E is a fork**. D is frozen, so E fixes layout and UX findings
itself, and **E's layouts and strings now diverge from D**.

- `tools/` holds E's copies of D's generators (`gen_layouts.py`, `screens2.py`, `screens3.py`,
  `ui.py`, `gen_drawables.py`, `extract_strings.py`), now owned and edited by E.
- `tools/base/` holds E's fork of D's round-3 `styles.xml` and `dimens.xml`.
- `tools/sync_from_d.sh` is kept for history only. It refuses to run, because it would overwrite
  E's layouts with D's. It runs only with `FORCE_SYNC_FROM_D=1`.

**Build:** `tools/build.sh`. It runs these steps in order:

1. Base icons (`gen_drawables.py`).
2. Layouts (`gen_layouts.py` with `screens2.py` and `screens3.py`).
3. Literal-to-`strings.xml` extraction (`extract_strings.py`).
4. The Zorro skin (`skin/tools/gen_skin.py`).
5. An overlay of `skin/res/` onto `res/`.

```
option-e-zorro/
├─ tools/            build.sh, layout + icon generators (forked from D), base/ styles+dimens,
│                    distinct.py (role-distinguishability report), sync_from_d.sh (retired)
├─ skin/res/         colours (hand-written), colour selectors, generated skin drawables + styles/dimens
├─ skin/tools/       gen_skin.py (mascots, spotlights, textures, containers, STYLE_OVERRIDES), preview.py
└─ res/              OUTPUT of tools/build.sh - never edit by hand
```

**Skin and character switch:** the visual identity still lives entirely in `skin/`. That covers
tokens, the display face, corner radii, the five mascot poses, spotlights, textures, containers
and `ic_cut`. A Settings "Character" choice (Ninja / Zorro) would still work: put the skin
resources behind theme attributes (`?attr/mascotCalm`, `?attr/colorBrand` and so on), with one
theme overlay per character. A runtime switch needs that `?attr/` indirection in layouts, which is
a one-time change. Day or night stays a separate axis.

## Concept

pURL as a masked hero in a **wanted poster at night**. Cleaning a link is cutting its parameters
away.

- **Midnight:** warm black page, black title band with a crimson-and-gold rule, gold action
  buttons.
- **Parchment:** cream page, the same black band and rule, ink-black action buttons.
- **Type:** in-content headings use a serif bold italic; bar titles use condensed sans bold; body
  text, URLs and controls stay plain Roboto and monospace.
- **Playfulness** stays in decoration: the mascot, the serif headings and the
  Home tile motif.
- **Wording:** every status, limit, block and consent sentence is the shipped (FEATURES.md)
  wording. Nothing says "invisible", "untraceable", "anonymous" or "protected". Tor and I2P keep
  saying they do **not** guarantee anonymity, and "Nothing was sent" is scoped to "No page request
  was sent".

## Information architecture

Same as D, with no bottom navigation, because Material navigation labels do not grow at 200%.

```
Home ─ Clean a link (field, Clean link, Check clipboard) ─► Clean link editor ─► Explain sheet · Route sheet
     ├ Saved links ─► Edit · Delete · Bookmark transfer · (storage error)
     ├ Open snapshot ─► Offline snapshot ─► Links ─► Open online? ─► Viewer / I2P visit
     ├ Private library ─► CHOICE ─► SELECT ─► POST │ RAW ; working ; Keep/Delete
     ├ Send or receive ─► Send setup ─► confirm ─► Send live │ Receive setup ─► offer ─► opaque/end states
     ├ Guide (4 pages) · About
     └ Settings ─► Sharing servers · I2P trusted names (setup · list+draft · Replace · Delete review)
Viewer ─ status line ─► Details sheet ─► Review JavaScript (consent) ; Save / Archiving ; Inspector (Tor, I2P) ; Console
```

## Screens (render order, 83)

Every rendered screen, in `render.properties` order.

| Screen | What it shows |
| --- | --- |
| `screen_home` | Clean a link (field, **Clean link**, Check clipboard), tool tiles incl. a labelled **Settings** tile, About row. No mascot tip (it duplicated the panel). |
| `screen_clean` | Result card → **Parameters** + toolbar (Undo · Reset · Original, 48dp) → compact rows: **Kept / Dropped** stamp + position, neutral **Keep / Drop** button, `name = value`, reason. Pinned dock: **Copy · Share · Save · Open via Tor**. Tablet: two panes with inline Direct/Tor + Save. |
| `screen_clean_route` | Open in viewer: route preselected from Settings ("Tor (default)"); a change applies **to this visit only**; Open via Tor / Cancel. |
| `screen_clean_empty` | Mascot above a Tip, link field, Clean link, Check clipboard, other ways in. |
| `screen_clean_explain` | Why `utm_source` was dropped (same novinky link), Keep / Drop segment, Done. |
| `screen_clean_warnings` | Edited directly + "Changed directly" Limit + "Undo history" Tip. |
| `screen_clean_nonhttp` | Non-http source: Limit only. |
| `screen_clean_error` | Empty output: Error (nothing is opened). |
| `screen_clean_clean` | Already clean: Tip. |
| `screen_clean_copied` | "URL copied" Toast (protected-screen variant). |
| `screen_viewer` | Host heading (one line), status line (48dp), one-row DNS Limit, page, dock. Tablet: side panel + 640dp page. |
| `screen_viewer_largetext` | fontScale ≥ 1.5: status shortened to the route word (renders at 200%/tablet; the 320dp renderer skips it). |
| `screen_viewer_details` | Tor Network and JavaScript sheet. |
| `screen_viewer_direct` | Direct checks: VPN reported glyph + shared "Not tested" glyph. |
| `screen_viewer_details_direct` | Direct Network details with the full scope text. |
| `screen_viewer_starting` | Waiting for Tor, indeterminate progress, Stop / Close, dashed Load page + reason. |
| `screen_viewer_ready_load` | Tor ready after a wait: explicit Load page. |
| `screen_viewer_blocked` | Stop mascot above the Blocked banner, Retry, Close. |
| `screen_viewer_not_responding` | Tor not responding (Force stop advice), Retry locked with reason. |
| `screen_viewer_failed` | Page failed: HTTP 502, explicit Reload. |
| `screen_viewer_js_consent` | JavaScript with Tor consent. |
| `screen_viewer_form_consent` | Native form consent. |
| `screen_viewer_forms` | Form status: blocked (Enable forms / Enable JavaScript / Why) + redirect-cookie row. |
| `screen_viewer_forms_enabled` | Forms enabled (neutral, limited inspection stated) + Disable forms + body-capture refusal. |
| `screen_viewer_forms_error` | Forms preparing, then unavailable + Retry forms. |
| `screen_viewer_enable_js` | Enable JavaScript dialog with the Tor warning. |
| `screen_viewer_onion` | Onion override consent. |
| `screen_viewer_inspector` | Debugger: paused POST, Still paused, Step / Drop / Run all, debug off / Reload / Keep waiting; Request = the paused POST. |
| `screen_viewer_inspector_i2p` | Paused response wording + I2P timing lines. |
| `screen_viewer_console` | Full console log. |
| `screen_viewer_save` | Save sheet: address book or MHT. |
| `screen_viewer_save_i2p` | I2P viewer Save: archive refused (shipped wording), address book allowed. |
| `screen_viewer_archiving` | Archiving, indeterminate progress, Cancel. |
| `screen_viewer_archive_done` | Archived (file location), Open snapshot. |
| `screen_viewer_archive_failed` | Not saved; nothing is retried. |
| `screen_archive` | Offline snapshot: bar file name (middle ellipsis), Snapshot limits, page, Links. |
| `screen_archive_empty` | Import tip + Choose snapshot file. |
| `screen_archive_cannot_open` | Import refused with the limits. |
| `screen_archive_recovery` | Online visit cancelled → Display local snapshot. |
| `screen_archive_open_online` | Open online? (Web, route Tor). |
| `screen_archive_open_i2p` | Open online? for an I2P destination (opens the I2P viewer; no connection before Start). |
| `screen_i2p_visit` | Connecting, indeterminate progress, Load locked by reason, DNS Limit, names / details / Stop. |
| `screen_i2p_start` | Start I2P consent; identity checkbox above the paragraph, top-aligned. |
| `screen_i2p_ready` | I2P ready + Load + **session-expiry warning**. |
| `screen_i2p_stop` | Stop I2P consent. |
| `screen_i2p_stopping` | Stopping not confirmed, Start waits. |
| `screen_i2p_names` | Accepted list (radio aligned to the name) + draft + Review Add / Replace / Delete. |
| `screen_i2p_names_replace` | Exact Replace review; **pinned** Accept (waits for scroll) / Cancel bar. |
| `screen_i2p_names_delete` | Exact Delete review; **pinned** destructive Accept / Cancel bar. |
| `screen_i2p_names_setup` | First use (empty list, no network). |
| `screen_addressbook` | Search, topic chips, grouped saved links. Tablet: filters + list. |
| `screen_addressbook_empty` | Empty state. |
| `screen_addressbook_error` | Storage error alone; Add / Import locked. |
| `screen_addressbook_delete` | Delete confirmation. |
| `screen_addressbook_edit` | Edit with URL validation error; Save waits. |
| `screen_addressbook_edit_conflict` | Save refused: duplicate URL; edits kept. |
| `screen_addressbook_transfer` | Import preview: counts + per-row status, Import 2. |
| `screen_addressbook_transfer_export` | Export ready → Choose export destination; Working… + 30 s notice + Cancel. |
| `screen_addressbook_transfer_done` | Imported N. |
| `screen_library` | Not scanned, pending item, kept list, quota + cleanup; **pinned Keep / Delete bar**. |
| `screen_library_choice` | CHOICE after import. |
| `screen_library_select` | SELECT: Move up / Move down / Remove, metadata, candidates. |
| `screen_library_post` | POST text record, Keep / Delete / Re-edit / Send live. |
| `screen_library_post_image` | POST image record: **Display final image**, Fit / Actual size. |
| `screen_library_raw` | RAW review. Tablet: snapshot | links. |
| `screen_library_working` | Preparing… + Cancel; Import waits. |
| `screen_library_abandon` | Abandon pending content. |
| `screen_library_delete` | Delete kept item. |
| `screen_send_setup` | Send setup; **route-unavailable** error; Confirm waits for consent + route. |
| `screen_send_confirm` | Send confirmation with servers, route and TLS/relay sentence. |
| `screen_send_live` | Code, progress, acknowledgement scope. |
| `screen_receive_setup` | Receive setup. |
| `screen_send_receive` | Receive: offer acceptance. Tablet: session | offer. |
| `screen_receive_opaque` | Opaque file + Save to Downloads. |
| `screen_live_done` | End states. |
| `screen_sharing_servers` | Official / custom, field validation, scope notice. |
| `screen_sharing_servers_saved` | Saved (scope). |
| `screen_settings` | Shipped setting descriptions; Safe Browsing shown **off** (switch off state). |
| `screen_guide` | Guide page 1 (Next only). |
| `screen_guide_2` | Guide page 2. |
| `screen_guide_3` | Guide page 3. |
| `screen_guide_4` | Guide page 4 (Done). |
| `screen_about` | About. |

## Colour roles and tokens

Each colour has one job. Red-family **text** always means danger.

| Role | Tokens | Parchment | Midnight | Used for |
| --- | --- | --- | --- | --- |
| Action | `primary` / `on_primary` | ink `#1C1517` / `#FFF8EA` | gold `#E8B84A` / `#141012` | filled buttons **only** |
| Selected | `selected_fill`, `selected_stroke`, check icon | `#E5D7B4`, ink | `#3D3328`, ivory `#F7EEDC` | toggles, chips and radios: tint + strong outline + check |
| Switch on | `switch_on`, `switch_thumb_on` | ink / ivory | ivory `#E9DFC8` / black | neutral, never the action gold |
| Link | `primary_text` | azulejo `#1D5C8C` | light azulejo `#8EC5F0` | links, text buttons, "?" |
| Badge | `signal` / `on_signal` | gold `#E2A82E` / ink | dark brass `#4A3A1C` / gold text `#F2C866` | the Pending stamp only |
| Neutral label | `bg_stamp_neutral`, `deco_caption` | outlined, no fill | outlined, no fill | GET, the About caption (never button-like) |
| Brand | `cut`, `header_rule`, `rule_gold`, art | wine `#5E0D20` | crimson `#C92A44` | the Dropped stamp, the band rule, the mascot |
| Decision | `surface_selected` | blue tint `#E3ECF3` | blue-black `#1B2631` | pending Keep/Delete, offers, I2P reviews (never red) |
| Danger | `cut_text`=`error`, `danger_*`, `stop_border`, `label_stop`, `route_blocked` | vermilion `#B8320C` | light vermilion `#FFAE90` | errors, Blocked, **Delete / Drop / Stop / Delete pending** (outline + icon + verb) |
| Done | `kept`, `kept_text` | agave `#1E6B45` | `#6CCB9F` / `#8AD9B3` | Kept stamp, done lines |
| Focus | `focus_ring`, `focus_ring_band` | `#1D5C8C` / `#7DB8E8` | `#7DB8E8` | never red or gold |
| Disabled | `disabled_stroke` (dashed), `disabled_text` | `#8F7D6D` / `#6B5D51` | `#7A6C5C` / `#9C8E79` | dashed outline + hourglass (later) or lock (unavailable) + reason |
| Surfaces | `paper` / `surface` / `surface_alt`, `outline` | `#F6EEDC` / `#FFFCF5` / `#EEE3CA`, ink | `#141012` / `#261F22` / `#1D1719`, `#B4A387` | Midnight panels carry a 2dp tan outline (≥ 3:1 against the page) |

Drop on a parameter row is an ordinary choice, so it is a **neutral** outlined button. Vocabulary follows the product strings: **Kept / Dropped**, "Default: dropped".
Vermilion is reserved for destructive actions.

## Type

| Style | Face | Notes |
| --- | --- | --- |
| Display / Title / Section | serif bold italic (Noto Serif) | in-content headings only; Display has a 3px print shadow (gold on Parchment, black on Midnight) |
| Bar titles | sans-serif-condensed bold | fit 320dp and long cs/ru titles |
| Body / Small / Label / Mono / buttons | Roboto / monospace | the mock web page is sans and framed as "Web page", so it never looks like pURL's chrome |

Icons inside text (`icon_inline`, `icon_small`, `icon_row`) are sized in `sp`, so they scale with
the text.

## Mascot and severity

Five hand-authored vector poses: one 2.4 line weight, a charcoal costume with sheen, a 1.14× head.
They are decorative (`importantForAccessibility="no"`); the message is always the banner or bubble
text with an icon and a word label.

Round 4 removed the mascot from dialogs (a 48dp tile was illegible) and from each guide panel. Each
guide page now has one mascot at the top.

| Pose | Spotlight shape (= severity) | Used for |
| --- | --- | --- |
| `mascot_calm`: arms crossed, smiling under the mask | round moon | tips, empty states, guide, About |
| `mascot_cut`: rapier raised after slashing the mark | round moon | guide "Parameters get cut" |
| `mascot_alert`: pointing at a "!" | 8-point burst (calmer since round 3) | guide limits |
| `mascot_stop`: palm raised, sword lowered | octagon | blocked states (above the banner) |
| `mascot_serious`: holding a sealed charter, no smile | rounded square | consent dialogs, decisions |

**Density rules (round 3):**

- At most one mascot per screen.
- Repeated limits use a mascot-free **banner**: Waiting for Tor, the I2P DNS limit, the
  server-metadata limit and the opaque-file limit.
- Side mascots are 48dp.
- Empty and blocking states put the mascot **above** a full-width banner, so the text keeps its
  measure at 200%.

**Cut motif:**

- `ic_cut` is scissors: Clean link, the Dropped stamp and "pURL - cut".
- The slash streak on dropped rows was removed in round 5 (it read as a rendering glitch).
- The "Z" mark appears only inside `mascot_cut`. Building with `PURL_ZMARK=0` draws three plain
  slashes instead (see Known limits: trademark).

**Textures:** the Californian tile motif appears only in the Home title band, never behind text.

## Components and patterns

- **Sheet vs dialog:** bottom sheets hold choices about the current page or link (Save, Network
  details, Route, Explain). Centred dialogs hold consent and destructive confirmations.

- **Buttons wrap, never break.** `BtnFlow` (a ChipGroup flow) keeps buttons side by side while they
  fit and wraps whole buttons onto the next line at 200%, 320dp or with long translations. Labels
  are `maxLines=1`. Long single actions stack full width.
- **Parameter row:** a ConstraintLayout `Flow` with `wrapMode=chain`. The stamp sits at the start
  and the action at the end, and the action wraps below the stamp when it doesn't fit.
- **Dialogs:** a ConstraintLayout chain. The body grows to the window minus 16dp before it scrolls,
  and the actions are pinned below it.
- **Fields:** one style everywhere. The label sits outside the box in the UI face. An error field
  draws a 3dp vermilion box in **every** state, with "Error:" + icon below. Search is the only
  placeholder-style field.
- **Break policy (one rule, everywhere):** URLs, hosts, codes and file names may break **after**
  `/ ? & # = . - _`, never before "-", never inside `https:`, and never inside a letter or digit run.
  Number groups and units use no-break spaces ("1 794 791 bytes"). The mock uses ZWSP and word
  joiners; the app must use display-only spans, so copied text stays byte-exact.
- **Status line:** 48dp tall. Its live region speaks only the status. "Open details" is an
  accessibility action label (code), so a status change is not re-announced with the hint.
- **Progress:** indeterminate (dashed track + "No time estimate") for Tor, I2P, archiving and
  library work, because no estimate exists.
- **One glyph, one meaning (round 4):** dashed outline + **hourglass** = disabled, turns on later;
  dashed + **lock** = not available here; **dots-in-circle** = in progress (Waiting for Tor,
  Preparing…, Saving…); **X** = cancelled or declined outcome; **timer-off** = expired. Disabled
  controls always have a reason line.
- **Standing notices:** the Tor DNS warning is a one-row Limit (full sentence, opens Details), not a
  labelled card. The `screen_viewer_largetext` variant (fontScale ≥ 1.5) shortens the status line to
  the route word; its live region still speaks the full status.
- **Cancel:** one style everywhere, an outlined rectangle. Two short dialog actions sit side by side.
- **Checkboxes:** multi-line labels keep the box at the top (`Check`).
- **Bar hosts and file names:** one line with middle ellipsis; the full value is in the expander or
  the spoken description.
- **Direct checks:** "VPN reported / not reported" uses a ring-with-dot glyph. Both "Not tested"
  checks share one dashed-ring glyph, so there is no hazard triangle.
- **Distinct icons:** `ic_route` (fork) for the viewer route, `ic_swap` (vertical) for bookmark
  import/export, `ic_swap_horiz` for Send or receive, `ic_restore` (wand) for Reset vs `ic_undo`.

## Accessibility notes

- `contrast-pairs.txt` → `contrast-report.txt` contains **WCAG targets only**: text 4.5 (body 7) and
  UI, focus and indicators 3. All pairs pass in both themes, and the report has no FAIL lines.
- Role separation (danger vs brand, enabled vs disabled) is a different measure, and it is
  **informational only**. It lives in `distinguishability.txt` → `distinguishability-report.txt`
  (`tools/distinct.py`). Selection is carried by the outline and check, not by fill lightness, so
  selection is not listed there. Every such pair also differs by hue and a
  non-colour cue.
- No state relies on colour alone:
  - Kept/Dropped: word + icon + fill, and the action's spoken label includes "Currently
    dropped".
  - Selection: tint + outline + check.
  - Errors: "Error:" + icon + box.
  - Disabled: dash + icon + reason.
- Real headings (`accessibilityHeading`) are set explicitly on every display, section and bar title.
  Mascots and textures are not focusable.
- Targets: buttons ≥ 52dp (toolbar 44dp + spacing), icon buttons and the status line 48dp, chips use
  `ensureMinTouchTargetSize`.
- Parchment (light) has its own full render set in `png/round-6-light/`, including font200,
  compact320 and tablet.
- Targets: editor toolbar buttons are 48dp (round 4); each whole parameter row is the target that
  opens its explanation.
- Headings: the viewer's host line is the screen heading.

## Adaptive rules

- Phones use one column, and buttons flow and wrap.
- `layout-w600dp` gives two panes for Home, Editor, Viewer (status panel + page), Saved links,
  Inspector, Transfer, Library, I2P visit and Settings.
- Tablet text columns are capped at the 640dp reading measure (`column_max`, round 5); two-pane
  screens use a 1100–1180dp container. Dialogs are at most 560dp and sheets at most 640dp.
- Long decisions keep their actions pinned: library Keep / Delete, I2P name Accept / Cancel.

## Capability map (FEATURES.md → where it lives)

| Capability | Lives in |
| --- | --- |
| Home menu (Exit removed, back exits) | `screen_home` |
| "pURL - cut" silent clean + Toasts | No UI (Toast copy unchanged); explained in `screen_clean_empty` and Guide p1 |
| "pURL - edit", Share, ACTION_VIEW → editor | `screen_clean` |
| Manual URL entry | Home field, `screen_clean_empty` |
| Edited URL, direct edit + "changed directly" warning | `screen_clean` (Edit), `screen_clean_warnings` |
| Reset to automatic choices | `screen_clean` toolbar **Reset** |
| Undo (20 steps) + history-cleared notice | toolbar **Undo**; notice in `screen_clean_warnings` |
| Global Tor switch in editor | Global preference stays in Settings; dock **Open via Tor** → `screen_clean_route` confirms it with a one-off override for this visit (tablet: inline toggle). The one-off override is a product proposal. |
| Detail / Preview / Share (+ Copy, Save to address book) | Rows always shown; dock Copy · Share · Save · Open via Tor (phone and tablet) |
| Per-occurrence keep/drop, duplicates, fragment params, explanations | `screen_clean`, `screen_clean_explain` |
| Empty-URL error, non-http warning, "looks clean" | `screen_clean_error`, `screen_clean_nonhttp`, `screen_clean_clean` (one state each) |
| Copy feedback ("URL copied" under screen protection) | `screen_clean_copied` (Toast) |
| Guide link from editor | bar Guide icon |
| Viewer URL, fixed route, page status, request count | viewer bar (host + full-address expander + status line) |
| Direct checks (VPN, DNS leak, WebRTC leak) | `screen_viewer_direct` |
| Network details (Tor), Tor DNS notice | `screen_viewer_details`; one-row Limit in `screen_viewer`; large text `screen_viewer_largetext` |
| Network details (Direct, full VPN / leak-test / historical / external-browser / native-form scope) | `screen_viewer_details_direct` |
| Tor connection panel, Retry, Load page, blocking reasons | `screen_viewer_starting`, `screen_viewer_ready_load`, `screen_viewer_blocked`, `screen_viewer_not_responding`. Preparing / Retiring route use the starting panel; Direct: Blocked uses the blocked panel |
| Page failed / HTTP error / TLS / dropped | `screen_viewer_failed` |
| Stop loading, Close viewer | `screen_viewer_starting`; bar back = Close viewer |
| JavaScript panel + Review | `screen_viewer_details` → `screen_viewer_js_consent` |
| Redirect cookie / body-capture rows | `screen_viewer_forms` |
| Native forms notice, Enable/Disable/Retry forms, preparing, enabled, errors, Enable JavaScript, Why | `screen_viewer_forms`, `screen_viewer_forms_enabled`, `screen_viewer_forms_error`, `screen_viewer_form_consent`, `screen_viewer_enable_js` |
| Debugger, paused header, Step/Drop/Run/Reload, 60-second prompt | `screen_viewer_inspector` |
| Response pauses + I2P debugger timing | `screen_viewer_inspector_i2p` |
| Request / Response cards, Console log | `screen_viewer_inspector`, `screen_viewer_console` |
| Onion override | `screen_viewer_onion` |
| Save sheet, archiving, results (success / failed; interrupted uses the same banner), I2P archive refusal | `screen_viewer_save`, `screen_viewer_save_i2p`, `screen_viewer_archiving`, `screen_viewer_archive_done`, `screen_viewer_archive_failed` |
| Archive import, cannot-open refusal, panel, recovery, Links + Open online? | `screen_archive_empty`, `screen_archive_cannot_open`, `screen_archive`, `screen_archive_recovery`, `screen_archive_open_online`, `screen_archive_open_i2p` (I2P variant) |
| I2P visit Start / Cancel / Ready+Load / session-expiry warning / Stop / Check retirement / details | `screen_i2p_visit`, `screen_i2p_start`, `screen_i2p_ready`, `screen_i2p_stop`, `screen_i2p_stopping` (other reasons share the status panel) |
| I2P trusted names: setup, list + draft, Review Replace / Delete | `screen_i2p_names_setup`, `screen_i2p_names`, `screen_i2p_names_replace`, `screen_i2p_names_delete` |
| Address book list, topics, empty, **storage error**, delete | `screen_addressbook`, `_empty`, `_error`, `_delete` |
| Add/Edit, validation error, storage refusals (duplicate URL; missing original uses the same banner), Visit, Copy, Delete | `screen_addressbook_edit`, `screen_addressbook_edit_conflict` |
| Bookmark transfer: preview, export ready / Working / 30 s notice, results (Imported N drawn; changed-meanwhile / exported / cancelled use the same result banner) | `screen_addressbook_transfer`, `screen_addressbook_transfer_export`, `screen_addressbook_transfer_done` |
| Library: notices, working, quota, hidden-cleanup count, Refresh / retry cleanup, kept, Import | `screen_library`, `screen_library_working` |
| Library CHOICE / SELECT / POST (text + image record with Display final image) / RAW / delete / abandon | `screen_library_choice`, `_select`, `_post`, `_post_image`, `_raw`, `_delete`, `_abandon` |
| Send setup (route-unavailable error) + confirmation (TLS/relay sentence) | `screen_send_setup`, `screen_send_confirm` |
| Receive setup, running, offer | `screen_receive_setup`, `screen_send_receive`, `screen_send_live` |
| Live **end states**, OPAQUE + Save to Downloads | `screen_live_done`, `screen_receive_opaque` |
| Sharing servers (+ scope notice, saved status; failures use the same banner) | `screen_sharing_servers`, `screen_sharing_servers_saved` |
| Settings (Tor, JavaScript, Safe Browsing, Protect screen + save status, Language, Theme) | `screen_settings` (shipped descriptions; Safe Browsing shown off; the save status replaces the description while saving, polite live region; Theme is a proposal needing a product decision); Home has a labelled Settings tile |
| User guide | `screen_guide` … `screen_guide_4` |
| About | `screen_about` |

## Known limits and items needing code

- **Trademark.** The masked-swordsman character and the "Z" follow the agreed creative direction.
  A shipped app should use an **original** character name and avoid a trademark-like mark.
  `PURL_ZMARK=0` removes the "Z" from the art. The hat, mask and cape are generic swashbuckler
  elements, but a legal check is still needed before release.
- `View.setStateDescription("Kept"/"Dropped")`, `setSelected`, the status-line accessibility action
  label and the fontScale-driven variants must be set in code; XML cannot express them. The mock
  folds the state into each action's spoken label.
- The indeterminate progress is one static frame here; the app animates it.
- Break characters (ZWSP, word joiner, no-break spaces) are a mock device. The app uses display
  spans, so copied text is unchanged.
- The large-text viewer (`screen_viewer_largetext`) is drawn, but switching to it at fontScale ≥ 1.5
  is code.
- Dialog bodies at 200% scroll inside the window with a thin overlay thumb (no permanent track;
  text is padded clear of it, so nothing is clipped) and a fading edge.
- compact320 renders five screens (Home, Clean, Viewer, Archive, Starting) in each theme; the
  renderer does not produce `screen_viewer_largetext` at 320dp.
- Not verified on device: TalkBack order, focus rings on filled controls, RTL bubble mirroring,
  cs/ru lengths (the button flow handles them by wrapping) and the real MaterialSwitch at 200%.
- Product proposals, not accepted behaviour: the Theme setting, Home "Exit" removal, and the one-off
  route override in the Open sheet (the global Tor preference itself is unchanged).
