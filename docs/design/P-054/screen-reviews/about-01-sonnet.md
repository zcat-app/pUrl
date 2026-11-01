# About - cycle 1 implementer handoff (Sonnet 5.5 medium)

Scope: the whole `AboutActivity` and every connected UI (B Clear and E Zorro layouts, the two new Activity-scoped dialogs,
rail, external-link rows). Host-only; no device/emulator/ADB. No Git mutation. No SPEC edit.

## 1. Pre-code inventory (written before any edit)

### 1.1 Production owners, commands and state (pre-reskin baseline `/app/src` == snapshot for these)
| Command / state | Owner (unchanged) |
|---|---|
| `back_arrow` | `getOnBackPressedDispatcher().onBackPressed()` -> `TorActivity` callback `finish()` |
| `twitter_button`, `web_button`, six `about_*_ad` | `TorActivity.visitLink(url)` -> `RequestUtils.websiteVisitRequest(context, url, isTorEnabled)` (route owner; Tor fixed per Activity lifetime, saved in `viewer.withTor`) |
| `email_button` | `ACTION_SEND` chooser, `plain/text`, `EXTRA_EMAIL zcat-app@tuta.io`, subject `pURL` |
| `user_guide` | explicit intent to `UserGuideActivity` |
| `initChromeTabs(context)` | Custom Tabs warm-up in `onCreate` |
| Inherited | locale `attachBaseContext`, `ScreenCapturePolicy.attachActivity`, Tor observation (start/stop), skin/mode + `setContentView` variant selection (`AppearanceActivity`), rail `nav_*` binding (`AppearanceActivity.bindCommands`) |
| Inputs / IME / filters / saveEnabled / validation / storage | none exist on this screen (no EditText, no persistence, no Realm). Nothing to lose; nothing added. |
| States | single populated state; no empty/error/disabled state. New: version-unavailable (PackageManager failure), dialogs open/closed (not persisted; dismissed in `onDestroy`), no replay. |

### 1.2 Original design features (B round6 `screen_about`, E round6 `screen_about`) -> production mapping
| Design feature | Before (snapshot) | Mapping |
|---|---|---|
| B: wide rail, Settings selected | missing | include `b_part_rail_settings` (gone on phones via `b_vis_wide`); existing shared `bindCommands`; Settings rail item reorders-to-front instead of stacking |
| B: logo decorative, name as heading, version pill | logo had CD, two TextViews, hardcoded `v1.1.1` | real `PackageInfo.versionName` via `about_version_format`; unavailable truthful state |
| B/E description | legacy `app_description` | design copy (true per AGENTS: no backend, local cleaning/address book) as new strings, 4 locales |
| B: Contact card Twitter/E-mail/Website | present, English hardcoded labels | resources; secondary lines derived from the real constants (`TWITTER_URL`, mail constant, `WEBSITE_URL`) |
| B: "More apps" single row | six rows inline | one row opening an Activity dialog listing ALL six apps with full existing descriptions; same `visitLink` owners |
| B: "Credits and licences" row (new) | missing | row opening a credits dialog (component names verified in repo, no licence claims beyond "own licences") |
| E: mascot header, tagline, What it does panel, User guide button, Contact panel, Credits panel, Our other apps | partially | e_ layout completed; same dialogs/owners |
| E: dark/light, 200 % text, compact | existing resources | verified in the host matrix |

### 1.3 Incompatibilities / decisions
None found requiring a human decision. Notes: (a) design mock's "More apps" opens one external link; the app has six distinct
links, so the row opens a dialog that keeps all six (no feature lost). (b) Credits copy names only components verifiable in the
repo (`libs.versions.toml`, `vendor/`, `liveDeliveryNative`); no licence names or support promises are asserted.

## 2. Changed files (whole-unit manifest vs `about-baseline-manifest.json`, `.scratch/P-054-about/cycle1/manifest-diff.txt`)
Changed (3): `AboutActivity.java`, `layout/about_activity.xml` (B), `layout/e_about_activity.xml` (E). Deleted: none.
New (12): `ActualAboutHostTest.java`; layouts `about_app_row`, `about_apps_dialog`, `about_credits_dialog`, `e_about_app_row`,
`e_about_apps_dialog`; `values{,-cs,-es,-ru}/about_strings.xml`; `values/about_ids.xml`; this handoff.
Before hashes: `cycle1/hashes-before.txt` (+ copies in `before/`); final hashes: `hashes-after-assemble-lint.txt`
(identical to `hashes-before-assemble-lint.txt`, source frozen during assemble/lint). No shared file, global style, SPEC, Git or
other Activity was touched. Shared authority change: none (rail binding and `skinLayout` reused as is).

### What changed in production
- `AboutActivity`: version from `PackageManager` (read-only seam `installedVersionName()`, null -> localized "Version unavailable");
  contact detail lines derived from `TWITTER_URL`/`WEBSITE_URL`/mail constant (zero-width break points after dots, display only);
  "More apps" and "Credits" dialogs (Activity-owned `Dialog` + `ScreenCapturePolicy.showDialog`, transparent skin panel, whole panel scrolls,
  Close, cancel guarded against late cancel, dismissed in `onDestroy`, reopened after recreation via instance state); rail Settings item
  reorders-to-front instead of stacking; rail widening and large-text hyphenation (Settings' proven pattern). All original commands and
  owners unchanged: back, `visitLink`->`websiteVisitRequest(context,url,isTorEnabled)`, `ACTION_SEND` chooser, `UserGuideActivity`, six app links
  (ids `about_*_ad` kept, now inside the dialog).
- B: rail, decorative logo, heading name, single localized version pill, design summary, Contact card, More-apps and Credits rows.
  E: mascot header with version and tagline, What-it-does panel with User guide, Contact panel (design order), inline Credits panel + Our other apps row.
- Copy: `about_summary_*`, credits, labels in en/cs/es/ru. Credits name only components verified in `libs.versions.toml`, `vendor/`,
  `liveDeliveryNative`; no licence names. Not carried: mock line "Mascot and comic art drawn for pURL" (unverifiable source; truthful omission).
  Legacy strings (`app_version`, `description`, `app_description`, `our_apps`) left in place, now unused by this screen.

## 3. Checks (all via `parallel-host-gradle.sh`, from own cwd, offline, 1 worker, 2 GiB)
| Run | Result | Artifact |
|---|---|---|
| run1/run2/run3 | aborted/terminated before Gradle started (no -PpurlAppearanceHost, SIGTERM, queued); preserved | `logs/test-run1-aborted-empty.log`, `test-run2-sigterm.log`, `test-run3.log` |
| run4 | FAILED: test compile (missing `AppearanceResources` import) | `logs/test-run4-compile-failure.log` |
| run5 | FAILED 2/6: unbreakable domain at 320x480@200 (real layout defect -> zero-width break points); checker treated hyphenated body text as mid-word | `logs/test-run5.log`, `xml-run5-failed/` |
| run6, run7 | FAILED 1/6: dialog description broke mid-word at 320x480@200 without hyphen (real defect -> hyphenation at large text) | `logs/test-run6-keep.log`, `test-run7-keep.log` |
| run8 | PASS 6/6 | `xml-run8-pass/` |
| run9 (final, after E tagline/divider visual fix found from PNG) | PASS 6/6, 0 failures/errors/skips | `logs/test-run9.log`, `xml-run9-pass/` |
| assembleDebug + lintDebug | BUILD SUCCESSFUL, exit 0 | `logs/assemble-lint.log`, `logs/lint-results-debug.sarif` |

Lint on About files: warnings only (NestedWeights/DisableBaselineAlignment/TooDeepLayout in B layout, E Overdraw, UnusedResources for E-variant
resources, which is the project's skin-variant pattern). 1022 repository-wide results are pre-existing and not triaged here.

`ActualAboutHostTest` (6 tests, real `AboutActivity`): whole-screen matrix en/cs/es/ru x Clear/Zorro x light/dark x phone411, 200%,
compact 320x480@200%, wide 900x600 and wide@200% (160 screen + full-content renders; global window bounds, no ellipsis, real glyphs,
no mid-word break for buttons/unhyphenated text, >=48dp named targets, version equals real package version, contact details, credits
placement per skin); version-unavailable state in 4 locales; every command's Intent (guide, e-mail chooser extras, Direct links via
Custom Tabs owner, fixed-Tor route -> `WebActivity` with `URL_TO_LOAD_IN_WEBVIEW`, six dialog links, Close, back finishes); wide rail
navigation and Settings reorder; apps/credits dialogs complete (all six full original descriptions, both skins, 4 locales, 3 profiles,
render + cancel + close); dialog survives recreation, closed stays closed, recreation starts no visit.
Renders: `cycle1/renders/actual-about-renders/`, `actual-about-dialog-renders/` (dialog dir also holds its matrix screen renders).

## 4. Images opened and compared with originals
Opened: current `clear-light-en-phone-full`, `zorro-light-en-phone` (before and after fix), `clear-light-en-wide`,
`clear-dark-ru-compact320x480-font200-full`, `zorro-dark-cs-font200-apps`; originals B/E round-6 `about__phone-light`, `phone-font200-light`,
B `tablet-light`. Findings: Clear matches the mock's order, logo/name/version pill, tonal User guide, Contact card, More-apps/Credits
card, rail with Settings selected on wide; differences: button reads the existing "User Guide" (capital G, existing string), More-apps
row opens a dialog and shows a chevron (mock: external-link icon) because the app has six links. Zorro matches mascot header, panels, outlined button,
inline credits; first render drew the tagline as an outlined stamp and the divider touched the credits text -> fixed to plain soft
text and spaced divider (checked again in the final PNG). Mock mascot size/crop and exact dark-ink offsets are host-font approximations.

## 5. Preservation / limits / unresolved
- Preserved: every command and owner, route/Tor fixed-per-Activity behaviour, screen-capture policy attachment, locale base context,
  Custom Tabs warm-up, skin/mode selection, no inputs/IME/storage existed. No SPEC edit, no new network action, permission or promise.
- No genuine app/design incompatibility needing a human decision was found. Design deviation to flag: More-apps is a dialog (not a
  single external link) so no app link is lost; credits text lists verified components only.
- Limits: host Robolectric native graphics only; no device/emulator/TalkBack/system-inset/real process-death evidence; Tor route covered
  only by selecting the Activity's fixed route (no native Tor); at 320x480@200% ru/cs the app-dialog and More-apps text column is narrow
  (words hyphenate, all text whole and reachable, no ellipsis) - cramped but complete; fonts differ from device Roboto/serif rendering.
- Implementer correction check (brief): compared each original feature row in 1.2 with the final screen/test; one visual defect
  (E tagline/divider) and two layout defects (domain wrap, narrow dialog hyphenation) were found and fixed from evidence. No self-score or
  independent PASS claim.
