<!-- Actual CLI model: claude-sonnet-5-5; effort: medium. Host-only work: no emulator, ADB, device or runtime run. -->
# P-054 layout round 2 (Sonnet 5.5): rework + remaining screens

Not a design score and not acceptance. Host resource/JVM evidence only. Awaiting independent Opus 5.5/medium review 2.

## Opus findings corrected
- **B Clean toolbar**: one wrapping row "Undo · Restore defaults · Detail" (short labels; full a11y names kept). New `b_clean_result_card`, `b_clean_params_head`.
- **E toolbar**: "Undo · Reset · Original" chips only; Detail moved beside the serif "Parameters" heading; Route moved to E's sheet (phone) / inline "Open in viewer with" panel (wide).
- **Original disclosure**: read-only view with struck-through removed parts (display-only spans over a copy; source/copied text untouched), explicit "Edit original"/"Done" swaps in the real EditText; folded on phone, expanded on wide. Removed-note text.
- **Two-pane >=600dp**: `layout-w600dp/` for Clean and Settings in both skins (B rail kept; E dock kept).
- **Route**: `design_open_via` binds Open label (B button, E dock label + Tor/Direct/I2P glyph) to the effective route; onion forced Tor, .i2p forced I2P with notes. New B `route_sheet` / E `e_route_sheet` bottom sheets (default-from-Settings note, per-option descriptions, .i2p/.onion note, "Open via X" + Cancel). E per-visit; B edits the global default as before. Routing code untouched.
- **B pill state**: tint, ink and icon follow Kept/Dropped. E stamp/row follow state. Rows get B dividers.
- **Toggle clipping / nav wrapping**: E Original chip uses the designed short label; B nav items single-line autosize (no mid-word splits); E dock labels autosize.
- **E Settings**: rules restored, full text inline (no Details pills).
- **Root ledger**: stale `alert_params` removed; row ids no longer regenerated (rows `setSaveFromParentEnabled(false)`, so Flow refs stay valid and `parameter_name_add` is findable); counts refresh after per-occurrence toggles; `edit_result` focuses the output editor; home typed entry uses new `ViewUtils.URL_TYPED_ENTRY` (manual provenance, Share no longer finishes); Copy/Save refuse empty output with the existing feedback; Hide state survives rotation (`home.tipsHidden`).

## Remaining scope rebuilt (all ids preserved; checked against HEAD id sets for the viewer)
New B (base name) + `e_` layouts: about, visit, address book list/item/topic chip/remove dialog/detail, bookmark transfer, sharing servers, I2P names, I2P visit panel (viewer-embedded), library shell, guide shell + 3 pages, viewer (incl. Request/Response inspector, debugger, consent/notice panels, archive panel), console/info/save dialogs, console item, info rows. Dead layouts `webview_import_activity`, `web_preview` deleted. Settings/Clean wide variants. Saved list gains local search (`address_search`) and checkable topic chips (B.Chip / E chip).
Presentation-only Java: `AppearanceActivity.skinLayout/isZorro`; skin-resolved inflation for dialogs, rows, guide pages, I2P panel; `Purl.PlainDialog` transparent dialog theme; viewer advanced-icon; PrivateLibrary factory methods now build skin MaterialButtons/fields/panel rows (same ids/actions). No route, consent, session or lifecycle code touched.

## Evidence (host only)
- `:app:testDebugUnitTest -PpurlAppearanceHost=true --tests '*Appearance*' '*ArchiveChildRoute*' '*ActualCoreScreensHostTest*'` with Go 1.26.9: BUILD SUCCESSFUL, 28 tests (incl. root's 23 + real core render). First run had 2 failures from my changes (labelFor, Hide on recreate), fixed.
- `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true [-PpurlRenderHeight=2600]`: SUCCESSFUL. Synthetic fixture duplicate for Clean retired; remaining fixtures are labelled synthetic text in other production layouts.
- Renders: real core `app/build/actual-appearance-renders/{skin}-{mode}-{en,cs,es,ru}-{0 phone,1 compact 320dp @200%,2 wide}-{Main,Purl,Settings}Activity.png` (144); layouts `appearanceHost/build/renders/` (272, tall 2600). I inspected B/E Clean phone/wide/ru-200%, E Settings wide, About, Address book, viewer. Core renders show MaterialSwitch thumb not animated after a programmatic click (harness artifact; test should call `jumpDrawablesToCurrentState`).
- Not run: lint, assembleDebug, full JVM, any device. Robolectric prints "Invalid ID 0x0" noise from constraint helpers; renders unaffected.

## Limits / decisions to confirm
- E "Keep" action keeps the reference's check glyph (original E design shows "✓ Keep"); root ledger asked not to reuse the state check: conflict, left per the template.
- Viewer keeps the existing single-scroll panel structure in B/E components; the designed top bar/pills/bottom task bar and Saved/Library/I2P-names wide two-pane compositions are not built. Library is programmatic: only helper restyling, not rendered on host (needs native engines). Visit lacks the design's route selector / "more ways" rows. B Saved list not two-pane.
- Dock/nav at 320dp@200% in ru still tight (autosize min 10dp).
- Old device tests reading removed ids/types (e.g. `label` on Clean, RadioGroup appearance, `add_address` type, Button casts) need root updates.
- Route sheet, bottom-sheet theming and all runtime behavior unverified on device.
