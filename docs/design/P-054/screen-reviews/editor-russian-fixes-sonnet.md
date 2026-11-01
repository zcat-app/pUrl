# Editor Russian fixes and Material label host check (Sonnet 5.5 medium, one correction pass)

Isolated workspace `.scratch/p054-editor-opus-recovered-20261024`. Host checks only: no emulator, phone or ADB. Not promoted, canonical code/docs/SPEC untouched, no Git mutation. Evidence: `.scratch/P-054-editor-russian-fixes/`. The earlier `.scratch/P-054-editor-falsification/` logs and reports are untouched.

## Changed files (patch: `.scratch/P-054-editor-russian-fixes/correction.patch`; pre-fix copy in `pre-fix-copy/`)

| File | Before (sha256, 12) | After |
|---|---|---|
| `app/src/main/res/layout/address_book_detail_activity.xml` | abca7d76f4bd | 127502883442 |
| `app/src/main/res/values/editor_design_strings.xml` | c69e8877b404 | 774d1470f71a |
| `values-cs/editor_design_strings.xml` | 22142921af8e | 9a4ebd108aab |
| `values-es/editor_design_strings.xml` | a82a63c19262 | 2aa38e688f44 |
| `values-ru/editor_design_strings.xml` | 46884edf78a9 | 939f32caa907 |
| `app/src/appearanceHostTest/.../ActualEditorHostTest.java` | fd97683a98f8 | 873aebec3e67 |

The other 11 hashed inputs (Activity, E layouts, dialogs, chip layouts, colour, drawable, falsification and other host tests) are unchanged. See `pre-fix-copy.sha256` and `final-sources.sha256`.

Changes:
- **B layout, Description field:** hint is now `@string/editor_description_clear`, with `app:helperText="@string/editor_optional_clear"` and `helperTextEnabled`. New strings in all four locales:
  - en: "Description" / "Optional"
  - cs: "Popis" / "Nepovinný"
  - es: "Descripción" / "Opcional"
  - ru: "Описание" / "Необязательно"
- **Why helper text:** the original B design already uses Material helper text for field notes (Topic). It is always visible and is Material's own accessibility-connected text, so no new view, click or feature was added.
- **E:** unaffected. It still uses `editor_description` ("… (optional)") as a wrapping TextView, and that string is kept.
- **R2 string:** `editor_open_existing` in ru is now "Открыть уже сохранённую ссылку". The action, target and button are unchanged. en/cs/es are unchanged.
- **Shared by E:** this string is also E's button. E had the same break ("сущ / ествующую", found by the new check in zorro-light-ru-compact), so E improves too.
- **Production Java:** no change. **Test:** new Material label check and mid-word check in `ActualEditorHostTest`.

## Finding beyond the request
The new Material check showed the Description label was cut off in more than Russian. Before the fix it failed in B at compact 320×480 / 200% for **en** (expanded), **es** (expanded and collapsed) and **ru**, and for ru also at the 411dp phone with 200% text (20 label states in total). cs was whole. The helper-text split is applied to all four locales in B so the label is whole everywhere. This changes the visible en/cs/es B label from "Description (optional)" to "Description" with "Optional" under the field. If you want en/cs/es kept as before, say so; the new test would then fail there at compact 200%.

## R1: reproduction → fix → proof
- **Reproduction (before):** `facts`/logs `before3` and `before4` (`logs/before3-results`, `before4-results`). The new test `materialFieldLabelsAreWholeInEveryLocaleProfileAndState` fails with 20 labels, e.g. `ru-font200 [empty] … drawn 'Описание (необязатель…'` and `ru-compact … 'Описание (необя…'`, collapsed `'Описание (необяза…'`. The earlier `before1`/`before2` runs failed on the first label and are kept.
- **Fix:** the split above.
- **Proof (after):** `after2`: the same test passes. `facts-after2/labels.tsv` holds 384 label facts (4 locales × 4 profiles × 2 modes × 4 labels × empty/error/filled), all whole, 0 ellipsized lines.

### Measurement method and limits
- Test-only reflection pinned to Material 1.14.0 (`gradle/libs.versions.toml`), recorded in the test's Javadoc. It reads `TextInputLayout.collapsingTextHelper` and, in that helper, `collapsedBounds`, `expandedBounds`, `textToDraw`, `textToDrawCollapsed` and `textLayout`.
- Each hint-enabled field is drawn to an offscreen canvas of its own size first, so Material fills the helper from the real layout. The check then compares the string Material drew in the field's state (`hintExpanded` field) with the hint, requires zero ellipsized layout lines, and requires real room in the bounds.
- Any missing class or field, or an unreadable value, throws and fails the test. Production code has no reflection or test-only behaviour.
- Coverage:
  - B: Name, Topic, Link, Description.
  - States: empty (expanded), error (Save pressed with nothing typed), filled (collapsed).
  - Profiles: 411 phone, 411 at 200%, compact 320×480 at 200%, wide 900×600.
  - Locales: en, cs, es, ru. Modes: light, dark.
  - The test asserts exactly 4 labels in B and 0 in E, so it cannot pass vacuously. E labels are TextViews, checked by the existing `assertWindow` text checks.
- **Not covered:** the edit-with-error collapsed state on the Link field is covered only through the filled state. Real device fonts and TalkBack are not host facts.

## R2: reproduction → fix → proof
- **Reproduction:** `before4`: `conflict-clear-light-ru-compact320x480-font200: MaterialButton#address_open_existing … line 2 breaks inside a word ('существующу' / 'ю')`.
- **Detector:** `assertNoMidWordBreak`, called for every MaterialButton in `assertWindow`. It fails when a line ends with a letter and the next character is a letter (no whitespace or hyphen). It checks the real StaticLayout, not a copy of the implementation.
- **Fix:** shorter Russian text (above). The first fix attempt (B-only new string) was run as `after1`. The check then found E with the same break; `after1` is kept as a failed attempt and the string was made shared.
- **Proof:** `after2`. The conflict test passes in both skins, all locales and profiles. The button remains a full-width ≥48dp target and reachable by scrolling (existing checks).

## Runs (all through `parallel-host-gradle.sh` from the isolated cwd)
| Run | Scope | Result |
|---|---|---|
| before1/2/3 | new label test, pre-fix strings, progressively collecting | fail (kept) |
| before4 | label + conflict tests on pre-fix production inputs | both fail as above |
| after1 | both Editor classes, with the first (B-only) R2 string | 15 pass, 1 fail (E mid-word) |
| after2 | `ActualEditorHostTest` (10: 9 previous + 1 new) and `ActualEditorFalsificationHostTest` (6) | 16/16, 0 failures/errors/skips |
| final | `:app:assembleDebug :app:lintDebug` (`logs/final-assemble-lint.log`, `final-lint.sarif`) | BUILD SUCCESSFUL |

Sources were hash-identical for after2 and the final build (`final-sources.sha256`). No whole-JVM, release, device or cross-Activity batch was run. No background commands remain.

## PNGs opened
- After: `renders-after2/conflict-full/conflict-clear-light-ru-compact320x480-font200.png`, `…ru-font200.png`, `add-required-full/add-required-clear-light-ru-compact320x480-font200.png`.
  - "Описание" and "Необязательно" are both whole and the field stays outlined.
  - "Открыть уже / сохранённую / ссылку" wraps by whole words, three lines at compact.
- Original: `option-b-clear-cards/png/round-6/addressbook_edit__phone-font200-light.png`. Same card/field/chip structure and spacing. The original has no Description row or Russian image in view, so there is no like-for-like comparison. The helper-text row is the added line.

## Limits
Host only. No real Realm, device fonts, IME/insets, secure window or TalkBack. Screen-reader text for the helper is by Material's own mechanism but is unverified here.

## Implementer correction check
Both reported defects reproduce without the fix and are gone with it. The new tests failed on the true pre-fix label and string. Earlier behaviour tests (the 15 prior tests) still pass. Not an independent review; no score or PASS claim.
