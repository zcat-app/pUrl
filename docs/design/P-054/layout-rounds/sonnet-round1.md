# P-054 layout round 1 (Sonnet 5.5, medium): partial implementation

Status: **partial.** Host resource work only. No emulator, ADB, device, installed app or
runtime test ran. This is not a design score, not final acceptance, and not a runtime result.
Opus 5.5/medium design scoring has not been requested yet.

## What changed

Resources and layouts
- `layout/main_activity.xml` is now **B's `screen_home`** (Clear). The previous file, which
  was E's home, moved to `layout/e_main_activity.xml`. B home keeps B's paste/type card, the
  "Clean links from other apps" ways card with a Hide control, the app bar with logo, help and
  settings, and the bottom bar or rail. It uses the real IDs `home_field`, `home_paste`,
  `manual`, `live_receive`, `tips_hide`, `tips_card`, `action_info` and `design_settings`.
- `layout/settings_activity.xml` is rebuilt in B's system: section headings, cards, tonal icon
  tiles (Tor and I2P use their route tints), `MaterialSwitch` rows, chevron rows, a Design
  segmented control (Clear cards / Zorro), a Theme segmented control (System / Light / Dark),
  language rows with a radio plus a selected row, a Help and info card, and an Exit text button.
  `layout/e_settings_activity.xml` is the E equivalent, with E panels, the E switch, the E toggle
  group with check icon, and E radios.
- `b_part_rail_{saved,browse,library,settings}.xml` and `b_part_bar_{saved,browse,library}.xml`
  were converted from B's `part_*` files, so every B tab has its own selected state.
- `e_purl_activity.xml`: Original URL moved out of the top into a panel below the toolbar,
  revealed by the Original chip. Route and Detail are now chips in the same toolbar, not loose
  buttons. The history notice uses E's small text. The Restore button may wrap.
- `e_parameter_layout.xml`: added IDs for the row, stamp and stamp icon, a real
  `parameter_why` button (48dp) and a text Keep/Drop button.
- New 4-locale string files: `b_home_strings`, `settings_design_strings`. New strings cover the home ways, settings
  summaries, short row explanations, short theme labels, and endonym language labels.

Java (presentation only)
- `AppearanceActivity.setContentView(int)` now resolves any `e_<name>` layout when Zorro is
  active, not only `purl_activity`. Clear owns the base resource. `nav_clean` counts as
  selected on `MainActivity`.
- `MainActivity`: no longer redirects Clear to `PurlActivity`. Bindings are null-safe because the
  two skins place different controls. IME Go and `manual` open the editor with the field text.
  Paste only fills the field. Hide folds the tips card for this visit only; nothing is stored.
- `PurlActivity`: removed the dead `alert_params` field. `updateParameterControl` now restyles
  the E stamp (kept/cut), icon, row panel and Keep/Drop button with E drawables.
- `SettingsActivity`: switches are `SwitchCompat` (needed for `MaterialSwitch`). The appearance
  controls are `MaterialButtonToggleGroup`. Language selection is a selected row plus a radio.
  Guide, About and Exit are bound. Details toggles show the complete original Tor, JavaScript and
  Safe Browsing text. The full screen-capture text stays visible beside the switch (SPEC U-2.1),
  using the id `screen_capture_description` that existing device tests read.
- Harness: xhdpi rendering, per-skin `e_` resolution, night qualifier ordering fix, synthetic
  labelled fixture for the Clean screen, and `purlRenderScreens` / `purlRenderHeight` properties.

## Features kept
Explicit Exit (Settings > Help and info, both skins; E home keeps its own), About and Guide,
clipboard read only on explicit Paste, Check parameters / IME Go, receive-live way, all four
languages, Tor/JS/Safe Browsing/screen-capture controls and statuses, Sharing servers and I2P
names rows, per-skin independent mode choice, deferred-appearance notice text.

## Host evidence
- `JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 ./gradlew --offline --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -PpurlAppearanceHost=true :appearanceHost:testDebugUnitTest`
  passed all three tests: every production and `e_`/`b_` layout inflates through the real
  AppCompat/Material inflater in all four skin/mode themes; 240 PNGs rendered; theme contrast.
  Output: `appearanceHost/build/renders/<skin-mode>-<locale>-<phone|font200|tablet>-<screen>.png`
  (not committed).
- `:app:compileDebugJavaWithJavac` with `-PpurlGoPath=.../toolchain/go` succeeded, so the Java
  bindings compile against the new resources.
- Not run: `:app:lint`, JVM unit suite, assembleDebug, any device test.
- I inspected these PNGs: B home, B Clean, B Settings (tall), E home, E Clean, E Settings (tall).
  Not individually inspected: other locales, font200 and tablet outputs, dark modes.

## Known defects and limits
- The harness Clean fixture does not run `PurlActivity`, so its rows show the layout default
  (kept stamp) for "Dropped". The binding fix is unverified by render.
- E Clean toolbar chips wrap one per line with the long production "Restore automatic parameter
  choices" label. B's reference uses a shorter "Restore defaults".
- Device test `CleaningAccessibilityTest` still references `R.id.label` on Clean; Settings tests
  that used RadioGroup appearance IDs need updating by root. Parameter state is no longer a
  RadioButton in the harness; nothing was run.
- `Hide` on B home is visit-local, not persisted. B's mock has no explicit manual-submit button on
  home; I added B's own "Check parameters" button from `screen_clean_empty` plus IME Go. Report
  this to the orchestrator as a small composition extension, not an incompatibility.
- No B/E equivalents exist for dynamic ancillary states I did not reach (below).

## Not done (still legacy composition, rejected by the user)
`about_activity`, `address_book_*` (list, item, topic item, detail, remove dialog),
`bookmark_transfer_activity`, `guide_*`, `sharing_servers_activity`, `i2p_names_activity`,
`i2p_visit_activity`, `private_library_activity` (including Receive setup, live confirmation),
`webview_activity` (viewer, Response inspector), `webview_import_activity`, console/info/save
dialogs, `visit_activity`, `info_layout`, `web_preview`, and `e_` variants of all of these.
Wide-pane (w600dp) variants, 200%/four-locale visual inspection of the new screens, and the
Receive setup / Response inspector components were not built. These need further rounds.

## Handoff to root
- No routing, storage or controller authority was touched. `WebActivity` and
  `PrivateLibraryActivity` were not edited.
- Root should update device tests that read removed IDs, and decide whether the visit-local Hide
  and the added Check parameters button are acceptable.
- Ready for an independent Opus 5.5/medium design review of the six inspected screens only; the
  historical B>=8.4 and E>=8.3 thresholds cannot be met on whole-app composition yet.
