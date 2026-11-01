## 1. Verdict: **REWORK** (Settings, cycle 1 of 3)

Most of the work is faithful and the names-count accessor is sound. Two defects block a PASS: the cs/ru Appearance card names the skins with labels that contradict each other and repeats its own heading, and the language rows tell accessibility services the wrong state. **TARGET NOT MET.**

## 2. What I inspected and host limits

**Source I read myself (frozen copy):**
- `SettingsActivity.java` (all of it).
- `AppearanceActivity.java` (all of it: layout selection, pending-appearance notice, `bindCommands`, segment stacking, compact navigation).
- `I2pNamingSession.java` lines 40–283.
- `layout/settings_activity.xml`, `layout/e_settings_activity.xml`, `layout/b_part_rail_settings.xml`; the ids and lines 1–16 of `layout-w600dp/settings_activity.xml`; the ids of `layout-w600dp/e_settings_activity.xml`.
- The four `settings_design_strings.xml` files, `appearance_strings.xml` in en/cs/es/ru, and the related `strings.xml` keys.
- `ActualSettingsHostTest.java` lines 184–275.
- SPEC U-2 and U-3 (lines 1118–1177).

**Originals:**
- B `screen_settings.xml` (phone).
- E `screen_settings.xml` (phone).

**Pre-reskin app baseline (`/app/src/main`):**
- `ui/SettingsActivity.java` (all of it).
- `layout/settings_activity.xml` lines 1–205, plus an id/text grep of the rest.
- Attributes checked: `minHeight` 48dp, `singleLine=false`, `ellipsize=none`, the `screen_capture_status` live region, `tor_connection_info` (gone and unreferenced, harmless), the switch listeners, `onResume` restore and `changeLanguage`.
- Not inspected: the baseline w600 layout and its strings.

**Result XMLs I read myself:** `count-final-ui.ActualSettingsHostTest.xml` 11/11, `AppearanceSettingsHostTest` 2/2, `I2pNamingSessionTest` 22/22, `I2pNamingStoreTest` 10/10, `I2pNamingCodecTest` 5/5. All have 0 failures, errors and skips. I did not read the assemble and lint logs; you reported those as checked.

**Images opened (all others not inspected):**

| | B Clear | E Zorro |
|---|---|---|
| Original | r6 phone-light, largetext font200-light, tablet-light | r6-light phone-light, phone-font200-light, tablet-light; r6 phone-dark |
| Current, main | light-en-phone-full, light-en-wide, light-ru-font200 | light-en-phone-full, light-en-wide, dark-en-phone, dark-ru-phone-full, light-ru-compact320 (viewport; full image too downscaled to read) |
| Current, state | capture-failed light-en-font200-full | — |

**Not opened:**
- No cs or es renders at all.
- No wide-font200 renders.
- No pending, unreadable, appearance-failed or names-count renders, and no B dark render.

The states are traced in source and in the test assertions, not by eye.

**Dialogs and menus:** none exist. The full Activity has no Dialog, PopupMenu or Fragment.

**Host limits:** no claims about device TalkBack, voice access, IME, insets, real fonts, real file locks, process death or recreation.

## 3. Feature preservation

**App features kept:**
- Tor, JavaScript and Safe Browsing switches still save through `SharedPreferencesUtils` and are restored in `onResume`.
- Screen-capture writer, pending, save-failed and load-failed states use the original `renderScreenCaptureSetting` unchanged.
- Explicit Intents to Sharing servers and I2P names.
- Four languages: preference saved, then restart with `reloadLocale` and `finish`.
- Back and the locale-aware `attachBaseContext`.

**Added:**
- Guide, About and Exit.
- Skin and mode choice with saving and failed status (SPEC U-3.3).
- Sharing summary read off the main thread, with a neutral fallback.

**Original design features:**
- B: icon tiles, Limits box (now the full localized description), language-first order, outlined selected row, two-pane wide layout with rail, large text without icon tiles.
- E: full wording, Paper/Night labels, language glosses, wide two-pane layout.
- Names count: the original "3 names" is a mock. It is now real and plural-aware, and shows the neutral text when the count is unknown.

**Names-count accessor (I checked this myself):** `observedAcceptedCount()` (`I2pNamingSession.java:82`) only reads `active`, `writerBlocked` and `authority`.
- It does no I/O, writes nothing, does not touch `revision`, and has no effect on routes or the Editor.
- It returns −1 whenever an Editor is active, the writer is blocked, or nothing has been accepted. Every place that clears accepted state (`:90`, `:182`, `:220`, `:224`, `:250`, `:268`) makes it −1. A NEVER_INITIALIZED list never becomes accepted (`:262`), so it shows as unknown, not 0.
- The Watch is opened in `onStart` and closed in `onStop`, and the UI update is guarded by `isSafeContext`.
- Precision note: it does take the session's own Java monitor briefly. "No-lock" is only true for file locks.

**New regressions:** see B1 and B2 below.

## 4. Original vs current scores (1–5)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 4 (ru/cs: 3, see B1) | 5 | 5 (ru/cs: 3, see B1) |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 4 | 5 | 4 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 |
| State presentation | 4 | 4 | 4 | 4 |
| Complete visible / reachable content | 4 (mock count) | 4 | 4 | 4 |
| 48dp targets | 5 | 5 | 5 | 5 |

Why the current B scores are lower:
- **Hierarchy:** the always-visible description repeats the short text above it, and the Details rows add length.
- **Spacing:** Details gaps; the wide right-column heading sits 12dp lower than the left one; dividers end 16dp short of the card edge.

Why the current E spacing is lower: there are extra dividers under each section title and between the Sharing and Names rows. The original has neither.

**TARGET NOT MET:** several current scores are lower than the original, and B1 and B2 are blocking.

## 5. Findings

### Blocking

**B1 – cs/ru Appearance card contradicts itself (both skins).**
- Where:
  - `values-ru/settings_design_strings.xml:6-7` and `values-cs/settings_design_strings.xml:6-7`.
  - Against `values-ru/appearance_strings.xml:2-4` and `values-cs/appearance_strings.xml:2-3`.
- Seen in: `zorro-dark-ru-phone-full`.
- What happens:
  - The section heading "Оформление" is followed by a sub-heading that is also "Оформление" (cs: "Vzhled" / "Vzhled").
  - The help text names "Чистые карточки или Zorro", but the buttons say "Чёткие карточки" and "Зорро". cs: "Čisté karty" vs "Přehledné karty".
- Consequence: the user is told about options that do not exist under those names, and the heading levels are lost.
- Comparison: en and es keep distinct Appearance / Design / Theme levels and matching names.
- Fix for Sonnet: give cs/ru a distinct skin sub-heading (for example "Стиль" / "Styl"). Make the help text use the exact button labels, ideally through `%1$s` arguments. Add a host assertion that the help text contains both button labels.

**B2 – language rows announce the wrong state.**
- Where: `SettingsActivity.java:325-326`.
- What happens: unselected rows get the state description `appearance_destination` ("Navigation destination" / "Раздел навигации" / "Cíl navigace" / "Destino de navegación").
- Contributing cause: the B radio is hidden from accessibility (`importantForAccessibility=no`), so the row is never exposed as a radio button.
- Consequence: TalkBack would read "Čeština, Navigation destination". That is wrong metadata in all four locales, for both skins. The pre-reskin baseline had no state description at all, so this was introduced by the reskin.
- Fix for Sonnet: use "Not selected" (a new string in four locales) or rely on checkable radio semantics, for example an `AccessibilityDelegate` with `className = RadioButton` and `checked` set. Assert this in the host test.

### Non-blocking

1. **B mode labels fail label-in-name.** In `layout/settings_activity.xml`, `mode_light`/`mode_dark` show "Light"/"Dark" but are named "Fixed light"/"Fixed dark". ru shows "Светлая" but is named "Всегда светлое". Voice-control commands like "tap Light" can fail. E was fixed; B was not, and the test checks only E (`ActualSettingsHostTest.java:250-255`). Use "Light, fixed light" style names or keep the visible text in the name.
2. **Details buttons are ambiguous to screen readers.** The three Details buttons all have the same accessible name and no expanded/collapsed state (`SettingsActivity.java:102-113`). Add a content description that names the setting, plus a state description.
3. **Details expansion is lost on rotation or recreation.** It is never saved. Either save it or document it as intentional.
4. **Wide B column headings are misaligned.** `layout-w600dp/settings_activity.xml:96` gives Appearance `marginTop=12dp` against the left column's 0dp (visible in `clear-light-en-wide`). The original aligns them.
5. **E has extra dividers.** `e_settings_activity.xml:13` adds a divider under the section title, and line 55 adds one between Sharing and Names. The original has neither.
6. **E palette naming needs a human decision.** SPEC U-3.2 names E's palettes **Midnight** and **Parchment**; the UI now says Paper/Night (taken from the original design). The SPEC does not mandate button labels, so this is not a violation. But it is a naming inconsistency the product owner should decide, not the implementer or me.
7. **Stated limit, accepted:** on a cold process the names count shows the neutral text, never 0.

**Not verified:** behaviour on a real device, real file locks, and all cs/es visuals.

**Missing coverage (does not block on its own):** cs/es images, wide-font200, and visual checks of the state images. The next cycle should open cs-compact, es-wide and ru-wide-font200.