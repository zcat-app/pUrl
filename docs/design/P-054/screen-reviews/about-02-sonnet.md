# About - cycle 2 implementer handoff (Sonnet 5.5 medium)

Scope: the whole `AboutActivity` and every connected UI (Clear B and Zorro E layouts, the apps dialog, the Clear credits dialog,
the new licence-notices dialog, the wide rail). Host only; no device/emulator/ADB, Git, SPEC or other-Activity change. No score or
PASS claim. The review-1 reports are unchanged; the review-1 source is snapshotted in `.scratch/P-054-about/cycle2/before/`.

## 1. Finding -> fix -> falsification evidence

"Before" = the same new test run against the review-1 source (`logs/test-before-review1-source.log`, `xml-before/`: 3 of 7 tests
failing, every category below reported with its first example). "After" = `xml-final/` (8/8 pass, 0 failures/errors/skips).

| Finding | Fix | Before (review-1 source) | After |
|---|---|---|---|
| B1 Zorro mascot | `e_about_activity.xml`: `E.Purl.Mascot`, `e_mascot_calm`, `e_deco_spot_calm`, `@dimen/e_mascot_large` (96dp), style padding 4dp, decorative. Legacy `zorro_mascot_calm` no longer named. | "mascot present" x40 (no id / no spot) | passes: pixels of drawable and spot equal the production resources, nonblank, 96dp, a11y no, layout source names the four resources |
| B2 per-app logos | `App` record gains `logo`; rows use `about_app_logo`; B 40dp tonal slot with a 36dp logo, E 44dp `e_bg_icon_badge` tile with a 36dp logo. Mapping below. Logos kept at every width; narrow/large-text rows stack instead (see N3). | logo missing x480 | each of 6 rows shows its own mipmap (pixel-equal), six pairwise distinct, >=32dp, decorative; 5 profiles x 4 locales x 2 skins x 2 modes |
| B3 ru User Guide split | `keepWordsWhole` (button layout listener): when the longest word does not fit beside the icon the icon moves above the text; if it still would not fit the side padding yields (floor 4dp). No font shrink, text and full-width target unchanged. | `пользо/вателя` (word 371 > text space 348, icon at start) | strict: no button ever ends a line inside a word; every word fits the button text space; no "word wider than available" exemption for buttons |
| Escore gaps | header margin 12->18dp, panel gaps 10->14dp, panel text 8->6dp, contact icons +2dp, 1.5dp `e_outline_soft` dividers with 2dp margins, credits text `E.Purl.Text.Small`, tagline Small + `e_ink_soft`; divider between credits text and other-apps removed as in the design (notices row added, see N5) | spacing/typography categories x40 each | asserted in all 40 Zorro cells |
| N1 wide dialogs | dialog matrix now runs profiles 0-4 (phone, 200%, compact@200%, wide, wide@200%) x 4 locales x 2 skins x 2 modes for apps, credits (Clear), notices; render + whole-window + 48dp/glyph/ellipsis checks | not rendered | 80 scenes, PNGs in `renders/actual-about-dialog-renders/` |
| N2 credits recreation / secure | new `anOpenCreditsOrNoticesDialogSurvivesRecreation...`: Clear credits and both skins' notices dialogs return after recreation, closed stays closed, no visit started. `FLAG_SECURE` asserted on the dialog window attributes in every dialog scene and restored dialogs | NPE (no notices entry) | passes; FLAG_SECURE is the host window flag only, not a device screenshot test |
| N3 cramped compact apps | rows are logo+title+open icon on one line and the description full width below when `fontScale>=1.3` or dialog <340dp; B row gaps 8/4dp below 330dp wide (`values/about_dimens.xml`, `values-w330dp`). All six logos, descriptions and actions kept. | 11.0 characters per line (x96) | >=14 characters per line asserted per description |
| N3 hyphenation | `hyphenateWhereAWordCannotFit`: hyphenation only where a word is wider than its laid-out column, otherwise none (was FULL on everything at >=1.3x) | `pa-rameters` etc. in wide columns (x276) | assertion "hyphenation is on only if some word is wider than the line" |
| N4 e-mail break | break mark only after `@` (host: after first dot); `CONTACT_EMAIL` and intents unchanged, display-only ZWSP | `zcat-app@tuta.\|io` x16 | wraps only after the first `@`/dot unless one piece is wider than the line |
| N5 credits/licences | truthful local notices: "Licence notices" (Clear: button in credits dialog; Zorro: row in Credits panel) opens an Activity-owned dialog listing exactly the files shipped as assets (`licenses/libjpeg-turbo.txt` and `purl-live-delivery-notices/**`, 23 files) and expands one at a time, read-only, bounded to 256 KiB, unreadable/empty states localized, no network, no new permission. Intro says the list is not exhaustive. | none | list equals the source folders; text equals bundled bytes for every file, both skins, 4 locales |
| N6 copy | About-owned `about_title` (ru "О приложении") and `about_user_guide` ("User guide"); shared `purl_about`/`purl_guide` untouched | missing resources x80 | asserted in every cell |
| N7 rail | not changed (shared `bindCommands`). Only About's own state asserted: Settings checked, others not, on wide | - | passes |

### App inventory (id / mipmap / name / URL constant / description)
`about_zcat_ad`/`zcat_round`/zCat/`ZCAT_URL`/`ad_zcat_desc`; `about_defi_ad`/`defi_round`/DeFi Overview/`DEFI_URL`/`ad_defi_overview_desc`;
`about_btc_maxi_ad`/`maxi_round`/BTC Maxi/`BTC_MAXI_URL`/`ad_btc_maxi_desc`; `about_taprot_ad`/`taprot_round`/Taprot/`TAPROT_URL`/`ad_taprot_desc`;
`about_witcher_ad`/`witcher_round`/Witcher Fan/`WITCHER_URL`/`ad_witcher_desc`; `about_symbol_ad`/`symbol_round`/Symbol Swap/`SYMBOL_SWAP_URL`/`ad_symbol_swap_desc`.
Mapping taken from the pre-reskin layout (`about_activity.xml` lines 345-712). Clicks still go through `visitLink` (tested Direct and fixed-Tor).

## 2. Preserved
Back, `visitLink`/`websiteVisitRequest` route owner, e-mail chooser extras, UserGuide intent, Chrome warm-up, locale, capture policy,
real PackageManager version with truthful fallback, dialog ownership/restoration/cancel/Close, no replay: all existing tests still pass.
No inputs/storage/authority existed or were added. Notices read only app assets.

## 3. Files, hashes, manifest
- Changed vs own baseline (3): `AboutActivity.java`, `about_activity.xml`, `e_about_activity.xml`.
- New (cycle 1 + 2): `ActualAboutHostTest.java`; layouts `about_app_row`, `about_apps_dialog`, `about_credits_dialog`, `about_notice_row`, `about_notices_dialog` and their `e_` variants (except credits); `values{,-cs,-es,-ru}/about_strings.xml`, `values/about_ids.xml`, `values/about_dimens.xml`, `values-w330dp/about_dimens.xml`; the two review-1 reports and this file.
- Deleted: none (`local.properties` appears only because the manifest walk skips it).
- `manifest-diff.txt`, `hashes-before.txt` (review-1), `hashes-after.txt` == `hashes-before-final-tests.txt` (inputs frozen during the final run), `AboutActivity.patch`, `wip-after/` (final copies).

## 4. Checks (canonical `parallel-host-gradle.sh`, own cwd, offline, 1 worker, flock)
| Run | Result |
|---|---|
| `test-before-review1-source.log` | 3/7 fail on the old source (categories above); test variant lacks only the notices subclasses (they need new hooks) |
| `test-run-a..j.log` | development runs; failures led to real fixes (button padding, listener re-layout, notice title wrapping, hyphenation necessity); not acceptance |
| `test-final.log` | `-PpurlAppearanceHost=true :app:testDebugUnitTest --tests ...ActualAboutHostTest`: 8 tests, 0 failures |
| `assemble-lint.log` | `:app:assembleDebug :app:lintDebug` BUILD SUCCESSFUL; About files only add warnings (UnusedResources for skin variants, UseCompoundDrawables on `e_about_notice_row`) |
No instrumentation, device, release or full suite was run.

## 5. Images opened (current + original, not downsized sheets)
Original E round6 `about__phone-light` beside current `zorro-light-en-phone-full` (top and bottom halves, 822px wide): mascot with yellow spot,
Small credits, 14dp panel gaps, row icons match. Current `zorro-dark-ru-compact320x480-font200-full` (header and button crops): icon above the
label, `Руководство пользователя` whole. Current `clear-light-ru-compact320x480-font200-apps` top crop: logo line + full-width hyphenated description.
`clear-dark-ru-wide-font200-apps` and `zorro-light-es-wide-apps` (840px, readable): six logos in tonal/badge frames. `clear-light-en-compact320x480-font200-notices` top.
Not opened this cycle: the original B frames (B layout only gained row-gap resources and labels), cs compact crops, wide notices/credits renders (asserted by the test only).

## 6. Limits and honest notes
- The orphan rule is the platform hyphenator's two-letter minimum per side. Where one word cannot fit a narrow column, the whole paragraph
  hyphenates and a fitting word can also be cut (`ры-ночные` in the compact ru apps dialog, seen in the render). My earlier 3-letter rule failed there; I did not find a way to hyphenate one word only.
- ru "О приложении" (About title) differs from the shared Settings entry "О сайте" (outside this unit).
- The notices dialog replaces the credits dialog; Close closes it (no return step).
- Layout listeners re-layout on a device through the view root; the host harness repeats passes until sizes settle (documented in the test).
- Host Robolectric only: no TalkBack, real fonts, insets, device FLAG_SECURE effect or process death.
- Implementer correction check (brief): re-read each review-1 finding against the final tests/PNGs; the missed items found and fixed were the stale-layout harness, hyphenation of wide columns, and the notice-title wrap; no score claimed.
