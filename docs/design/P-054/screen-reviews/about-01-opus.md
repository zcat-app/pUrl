# About — cycle 1 independent review (Opus 5.5, medium effort, read-only, host only)

## (1) Verdict: **REWORK**

The verdict covers the whole AboutActivity and all of its connected UI: the Clear (B) and Zorro (E) layouts, the "More apps" dialog, the Clear credits dialog, Zorro's inline credits panel and the Clear wide rail.

**TARGET NOT MET.** Zorro falls below its original design in components, colours, icons/illustration and typography. One original app feature was dropped without being mentioned. One avoidable bare mid-word split appears in a primary action.

All commands, their owners, routes and privacy behaviour are preserved. No new network authority, permission or SPEC change was found.

## (2) What I inspected, coverage and host limits

**Source I read myself:**
- Current `AboutActivity.java:1-239`.
- The unit baseline in `.scratch/P-054-about/cycle1/before/` (`AboutActivity.java`, `about_activity.xml`, `e_about_activity.xml`).
- The pre-reskin READONLY `/app/src/main/java/.../AboutActivity.java` and `/app/src/main/res/layout/about_activity.xml`.
- Current layouts: `about_activity.xml`, `e_about_activity.xml`, `about_apps_dialog.xml`, `e_about_apps_dialog.xml`, `about_credits_dialog.xml`, `about_app_row.xml`, `e_about_app_row.xml`.
- `values{,-ru}/about_strings.xml` and the ru `purl_guide` / `purl_about` strings.
- Supporting code and resources: `TorActivity.java`, `AppearanceActivity.java`, `ScreenCapturePolicy.java:80-120`, `RequestUtils.java`, `b_part_rail_settings.xml`, `libs.versions.toml`, and the `liveDeliveryNative` NOTICE and source origins.
- Design XML: B `res/layout/screen_about.xml` and E `res/layout/screen_about.xml`.

**Test and evidence:**
- I read every assertion in `appearanceHostTest/.../ActualAboutHostTest.java`.
- `xml-run9-pass/TEST-…ActualAboutHostTest.xml` shows `tests=6 skipped=0 failures=0 errors=0`; I checked each of the six test names.
- I read `manifest-diff.txt` (3 changed, 12 new, 0 deleted) and the hash lists.
- The hash match against run9, assembly/lint success and the 14-file coverage are **root-checked**; I did not re-verify them.
- The handoff's "run1–3 stopped before Gradle" claim is wrong. Per the root correction, run1 contains Gradle output, and runs 1–8 are not acceptance evidence.

**Original images opened:**
- B round6: `about__phone-light`, `phone-dark`, `phone-font200-light`, `tablet-light`.
- E: round6-light `about__phone-light`, `phone-font200-light`, `tablet-light`; round6 `about__phone-dark`.

**Current images opened:**
- `clear-light-en-phone-full`, `zorro-light-en-phone-full`
- `zorro-dark-ru-compact320x480-font200(-full)`, `clear-light-ru-compact320x480-font200-full`, `zorro-light-cs-compact320x480-font200-full`
- `clear-light-ru-wide-font200`, `zorro-dark-es-wide`
- Dialogs: `clear-light-ru-compact320x480-font200-apps`, `zorro-light-ru-phone-apps`, `clear-dark-ru-font200-credits`

**Coverage table:**

| Cell | Clear | Zorro |
|---|---|---|
| phone en light/dark | opened (light) | opened (light) |
| 200% | original only | original only |
| compact 320x480 @200%, ru | opened | opened (dark, both crops) |
| compact @200%, cs | — | opened |
| wide @200%, ru | opened | — |
| wide, es dark | — | opened |
| apps dialog | compact ru opened | phone ru opened |
| credits dialog | 200% ru dark opened | N/A (inline credits; seen in compact ru/cs renders) |
| **wide / wide200 dialogs** | **not rendered by the test (profiles 0–2 only)** | **not rendered** |

**Host limits:** Robolectric native graphics only. No device, TalkBack, IME, insets, real fonts, real Custom Tabs or Tor, or process death. FLAG_SECURE on the dialog window is established from source only (`ScreenCapturePolicy.showDialog`); no test asserts it for About.

## (3) Preservation, and how the handoff's claims hold up

**Preserved (source-derived, and also checked by the host test where noted):**
- Back goes through the dispatcher to `finish()` (tested).
- Twitter and Website use `visitLink` → `websiteVisitRequest(context, url, isTorEnabled)`. The Direct route launches Custom Tabs; a fixed Tor route opens `WebActivity` with `URL_TO_LOAD_IN_WEBVIEW` (tested).
- E-mail uses the `ACTION_SEND` chooser with `plain/text`, `zcat-app@tuta.io`, subject `pURL` and empty text (tested).
- User Guide opens the explicit `UserGuideActivity` (tested).
- `initChromeTabs` warm-up, locale `attachBaseContext` and `ScreenCapturePolicy.attachActivity` are inherited unchanged.
- All six app links keep their original ids and URLs, now as dialog rows on the same `visitLink` owner (clicks tested on the Direct route; Tor route by the shared owner, source only).
- The screen has no inputs, IME, storage or validation, so nothing was lost there.

**Dialogs:**
- Each dialog is Activity-owned. It is shown through `ScreenCapturePolicy.showDialog` (`AboutActivity.java:224`).
- Close, outside-tap cancel and a stale-cancel guard are present (`:205-210`). Dialogs are dismissed in `onDestroy` (`:107-110`).
- **On the handoff conflict:** the dialogs *are* restored after recreation, through `STATE_DIALOG` (`:93-103`). The pre-code row 1.1 ("not persisted") is wrong; the final claim is right.
- Restoration starts no visit (tested for the apps dialog in both skins). A Zorro bundle naming the credits dialog is ignored safely because `credits == null` (`:96`).
- **Credits-dialog recreation is untested.**

**Version:** read from `PackageManager`, with a truthful "Version unavailable" fallback containing no digits (tested in 4 locales).

**Facts checked against the repo:**
- The credits copy matches `libs.versions.toml`, the vendored I2P and libjpeg-turbo, and the "modified wormhole-william" stated in `liveDeliveryNative`'s NOTICE.
- "On Google Play" is true: all six URLs are on play.google.com.
- Both summaries agree with AGENTS.md (no backend; private library; Direct/Tor/I2P).
- Leaving out the mock line "Mascot and comic art drawn for pURL" is a truthful omission.

**The handoff's E tagline/divider fix is confirmed** in `zorro-light-en-phone-full`: the tagline is plain soft text and the divider sits clear of the credits text.

**New or unreported problems:** B1–B3 and N1–N6 below.

## (4) Score matrix (original design / current, 1–5)

| Dimension | Clear orig | Clear cur | Zorro orig | Zorro cur |
|---|---|---|---|---|
| Structure/hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | **4** (mascot spot/style missing) |
| Spacing | 5 | 5 | 5 | **4** (panel gaps 10dp vs design 14dp; header top 12 vs 18dp) |
| Typography | 5 | 5 | 5 | **4** (credits body uses Body, design uses Small; bare split "пользо/вателя") |
| Colours | 5 | 5 | 5 | **4** (yellow spot accent missing in light and dark) |
| Icons/illustration | 5 | 5 | 5 | **3** (different mascot drawable, no spot) |
| State presentation | 5 | 5 | 5 | 5 |
| Complete visible/reachable content | 5 | 5 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |

The originals are the round6 design frames at phone, 200% and tablet sizes. Dialog cells have no original frame, so they are judged against the app's original contract (N/A as design columns). The pre-reskin app's six per-app logos are scored as an app-feature loss (B2), not as a design column.

## (5) Findings

### Blocking

**B1 — Zorro mascot is the wrong drawable and has lost its designed backdrop**
- Where: `e_about_activity.xml:12` uses `@drawable/zorro_mascot_calm` with no background.
- Original rule: design E `screen_about.xml:70-75` uses `style="@style/Purl.Mascot"`, `@drawable/mascot_calm` and `android:background="@drawable/deco_spot_calm"`. The production equivalents already exist: `e_mascot_calm.xml`, `e_deco_spot_calm.xml`, `E.Purl.Mascot`, `e_mascot_large` (96dp). Another screen already uses them correctly (`e_part_saved_state.xml:30`).
- Consequence: every Zorro About render (`zorro-light-en-phone-full`, `zorro-dark-es-wide`, `zorro-dark-ru-compact…`) shows the mascot without the yellow sun disc that every original E frame has. This is an omitted design feature, not the "approximation" the handoff calls it.
- Fix: use `style="@style/E.Purl.Mascot"`, `layout_width/height="@dimen/e_mascot_large"`, `src="@drawable/e_mascot_calm"` and `background="@drawable/e_deco_spot_calm"`. Keep `importantForAccessibility="no"`.

**B2 — Per-app identity logos dropped without mention**
- Where: `about_app_row.xml:2` and `e_about_app_row.xml:2` give all six apps the same generic `*_ic_library` glyph (see `zorro-light-ru-phone-apps.png`).
- Original contract: pre-reskin `/app/src/main/res/layout/about_activity.xml:355-362` and its five siblings show a distinct logo per app (`@mipmap/zcat_round`, `defi_round`, `maxi_round`, `taprot_round`, `witcher_round`, `symbol_round`). Those mipmaps still exist in production (`mipmap-xhdpi/*_round.png`).
- Consequence: users lose visual identification of each app. The handoff's inventory doesn't record this loss, and the dialog now has room for the logos.
- Fix: add a `logo` field to the `App` record (`AboutActivity.java:41-50`) and show each app's mipmap in the row's 40dp tonal frame (B) or 24–40dp slot (E), as a decorative image. If dropping the logos is meant to be a product choice, bring it to the user for approval instead.

**B3 — Avoidable bare mid-word split in Zorro's User Guide button (ru, compact @200%)**
- Where: `e_about_activity.xml:15` (outlined button with leading icon).
- Seen in: `zorro-dark-ru-compact320x480-font200-full.png`, where the label renders as "Руководство / пользо / вателя" with no hyphen.
- Why it's avoidable: Clear fits "пользователя" whole in the same profile (`clear-light-ru-compact320x480-font200-full.png`).
- Why the test passes anyway: `assertNoMidWordBreak` (`ActualAboutHostTest.java:207-223`) permits a cut when the word is wider than the available width. That width is reduced by the icon and padding, so the test doesn't catch it.
- Fix: at fontScale ≥ 1.3 on narrow widths, drop or stack the button icon (`setIconGravity(ICON_GRAVITY_TOP)`) or reduce horizontal padding until the longest word fits. Add a button-specific assertion that the longest word must fit.

### Non-blocking
- **N1 — Wide dialogs not covered.** `developerAppsAndCreditsDialogsAreComplete…` only runs profiles `{0,1,2}` (`ActualAboutHostTest.java:353`). Wide and wide@200% dialogs were never rendered or asserted, so that cell is **not established**. Add profiles 3 and 4.
- **N2 — Credits-dialog recreation untested.** Only the apps dialog is recreated in tests (`:382-402`). The source handles credits (`AboutActivity.java:96`), but this is unverified.
- **N3 — Very cramped apps dialog on compact Clear.** In `clear-light-ru-compact320x480-font200-apps.png` the text column holds about 8–10 characters per line, and the panel is 13,627px tall. It is complete and scrollable but very poor to read. At large text on narrow widths, consider hiding the 40dp leading icon frame and the trailing open icon, or stacking the icon above the text.
- **N4 — Zorro e-mail detail splits as "zcat / -app@tuta. / io"** on compact cs/ru. The orphaned "zcat" makes the address misleading. Use a no-hyphenation setting for the detail views or add an explicit break point after `@`.
- **N5 — "Credits and licences" opens text with no licence content.** The `liveDeliveryNative` NOTICE asset and upstream notices exist but aren't reachable from here. The copy doesn't claim to be exhaustive (Android-Request-Inspector-WebView and AndroidX/Material aren't named). It isn't false, but the "licences" label promises more than it delivers; consider linking the bundled notices later.
- **N6 — Minor copy/typography differences.** The E credits body uses `E.Purl.Text.Body` where the design uses Small. "User Guide" capitalisation comes from the existing string (design: "User guide"). The pre-existing ru `purl_about` reads "О сайте" ("About the site"), which is outside this unit.
- **N7 — Shared rail radio state (unverified, not About-specific).** Tapping a non-selected rail RadioButton may visibly re-check the group before navigating.

### Evidence classes
- **Source-derived proof:** routes and owners, dialog policy, lifecycle and restore, and the missing drawable (B1).
- **Executed host reproduction** (root-verified run9, 6 passing tests): command intents, version states, six rows with full descriptions, recreation without replay, and the glyph/ellipsis/48dp checks.
- **Render observation:** B1, B3, N3, N4.
- **Unverified on device:** TalkBack, FLAG_SECURE on the dialog window, real Custom Tabs and Tor, insets, fonts, process death.

**TARGET NOT MET** (B1–B3). Wide-dialog fidelity: **NOT ESTABLISHED** (N1).