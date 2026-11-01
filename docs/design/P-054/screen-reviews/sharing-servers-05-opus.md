# Sharing servers (SharingServersActivity): review 05 (Opus 5.5, medium), cycle 5 of 5

## 1. Verdict: **PASS** for the host-checked scope. Target **MET on host**; runtime **NOT ESTABLISHED**

This covers SharingServersActivity and all of its connected UI, in both skins (B Clear and E Zorro).

- **The four approved extra-cycle-5 items are fixed.** I checked each in the source, the tests, the saved XML and the images:
  - C4-1: compact fields that start at one line and grow.
  - C4-2: the polite live region on `sharing_effective`.
  - N13: the port's original text key listener.
  - N15: selection kept when the display pieces are re-measured.
- **The rail clip (SR-1), found during this cycle, is fixed** (§0 of the handoff). I checked the source and the frames.
- I found no missing required app or design feature, no blocking defect and no unapproved product choice.
- **Host limits:** these are Robolectric/host renders and host property checks only. They do not show API 30 layout, real fonts, IME or hardware-keyboard behaviour, TalkBack speech, selection handles on a device, insets, the secure window, process death or other providers. A build or an Android-test compile is not runtime proof. No final Astra review or Git-integration approval follows from this.

## 2. What I inspected

**Root-checked (I did not re-run anything):**
- The 16 guarded hashes and the 15 changed or new `app/src` files against the unit's own baseline; nothing deleted.
- The SPEC hash `7ec1abf4…ac964`, unchanged.
- CLI exit 0.
- The assembly, lint and Android-test compile logs (`sharing-servers-05-root-evidence-check.json`).

**XML results I read myself:**
- `cycle5-scope-completion/logs/final-activity-result.xml`: 30 test cases, 0 failures, errors or skips. It includes the live-region, growth, port-key-listener and limits tests.
- `cycle5/logs/final-width-result.xml`: 6 tests, 0 failures. It includes `selectionSurvivesAMeasureThatChangesThePieces` and `hierarchyStateRestoreKeepsTheCanonicalTextAndItsPieces`.
- Reuse of the width-class result is justified only by the root's check that its inputs are unchanged. I did not compare the files myself.

**Sources I read in full:**
- Current `SharingServersActivity.java` (465 lines).
- `AddressTextView.java`.
- Both current layouts.
- `b_part_rail_settings.xml`.
- `AppearanceActivity` rail binding (`:157-178`).
- The original app's `SharingServersActivity.java` and `sharing_servers_activity.xml`.
- SPEC `:712-751`.

**Tests I read:** `ActualSharingServersHostTest.java:1040-1335` (limits, growth, live region, key path, paste, external bytes and hit-test, hints).

**Implementer-only claims, not checked by me:**
- Before-fail runs on the cycle-4 sources.
- `cmp` frame counts (758 identical, 82 changed).
- The rail widths in `metrics.txt` (192 / 201 / 227–355 px).
- The `EmojiKeyListener` explanation.

**Images I opened:**

| Profile / state | Original | Current (`cycle5-scope-completion/renders/…`) |
|---|---|---|
| B phone, form with error | `b/round-6/sharing_servers__phone-light` | `errors/clear-light-en-phone`, `custom/clear-light-en-phone`: boxes about 110 px, as in the original |
| B wide | `b/round-6/sharing_servers__tablet-light` | `errors/clear-light-es-wide`: single-line boxes, es rail whole |
| B wide at 200% | none | `official/clear-light-en-wide-font200`, `official/clear-light-ru-wide-font200`: all five rail labels whole, Settings selected |
| B long values | none | `custom-longhost/clear-light-en-phone`: three-line growth, nothing clipped |
| B pending, ru | none | `pending/clear-light-ru-phone`: hourglass and reason |
| B compact 320x480 at 200% | none | `errors/clear-light-cs-compact…` (top only); `custom-longhost/clear-light-cs-compact…-full` (downscaled ×6.2, proves order only); crop `cycle5/crops/clear-custom-longhost-ru-compact-a` (readable) |
| E form phone | `e/round-6-light/sharing_servers__phone-light` | `errors/zorro-light-en-phone`: boxes about 110 px, as in the original |
| E long values, ru | none | `custom-longhost/zorro-light-ru-phone`: growth, labels whole |
| E compact, cs | none | `custom-longhost/zorro-light-cs-compact…` (top only) |
| E save failure, es dark | none | `save_failed/zorro-dark-es-phone` |
| E saved phone | `e/round-6-light/sharing_servers_saved__phone-light` | `saved/zorro-light-en-phone` |
| E saved wide, es dark | `…saved__tablet-light` (structure only) | `saved/zorro-dark-es-wide` |
| E saved compact, ru long values | none | crop `cycle5/crops/zorro-saved-longhost-ru-compact-a`: onion wraps fully inside its box |

**Cells I did not open:**
- `load_failed` frames from this cycle.
- E form at 200% and E pending at full size.
- Most dark frames.
- The ru normal-wide 201 px rail frame.
- Readable middle sections of the compact frames beyond the two crops.
- Everything else in the 840-frame matrix.

These gaps rely on the assertions (0 `VIOLATIONS` as reported). They do not prevent host-scope acceptance, because nothing in these cycle-5 changes touches those state compositions apart from the field and rail changes I did inspect.

**Dialogs and menus:** there are no dialogs, menus or toasts in the source, the layouts or the designs. The only connected chrome is the Clear rail (shared binding in `AppearanceActivity`) and the system text-selection menu, which is covered by the Copy, Share and process-text tests.

## 3. Preservation map and earlier findings

**Original app features compared with the current source:**

| Original app feature | Current | Status |
|---|---|---|
| Back (48dp) | `sharing_back` ImageButton, finish | Preserved |
| Official and custom radios, mutual exclusion | Zorro: RadioGroup. Clear: Activity-owned exclusion plus CollectionInfo | Preserved |
| Official pair shown | Shown, now also selectable | Preserved (selection added) |
| Mailbox, host and port: maxLength 2050/257/2050, `textUri\|textMultiLine`, `maxLines=4`, `flagNoExtractUi`, `saveEnabled=false` | Same in both skins (B `:28-30`, E `:33/41/49`) | Preserved |
| `minLines=2` on mailbox and host | Removed | Approved; growth checked by test and image |
| Port `textNoSuggestions` + `setRawInputType(NUMBER)` | Same (B `:30`, E `:49`, Java `:123`) | Restored (N13) |
| `labelFor` on labels | Zorro keeps `labelFor`; Clear uses TextInputLayout hints | Preserved |
| `sharing_effective` with polite live region | B `:36`, E `:58` | Restored (C4-2) |
| `sharing_status` polite live region | On the status panel, both skins | Preserved |
| Field-specific localized errors | `showError` and `showFieldError` (TextInputLayout error or Zorro error row with its own live region) | Preserved |
| Save gate, Restore gate, pending, read failure, save failure, previous atomic record | Logic identical to the original, plus the presentation-only saved composition and `samePair` guard | Preserved |
| Matching, roles and privacy help | Present in both skins | Preserved |
| Draft recreation, locale, `ScreenCapturePolicy`, insets, no network | Unchanged | Preserved |

**Design features:**
- Clear's choice cards, centred radio, outlined fields with helper text, pinned Save bar with reason, tonal privacy card, warning card and wide rail are all present.
- Zorro's masthead, panel, labelled mono fields, error rows, Limit bubble, saved composition with Edit, and Restore are all present.

**Earlier findings:**
- **C4-1: resolved.** `minLines` is gone in both skins. `compactFieldsStart…` asserts one line at the single-line height, growth to 2–4 lines, shrinking back, and every character laid out at the 2050/257 cap. Images show about 110 px boxes in B and E, matching the originals, plus visible growth. The port stays one line and gained no minimum-lines setting.
- **C4-2: resolved.** The property is set in both layouts, and the test checks text updates while typing, on an invalid pair and on a mode change. This is not TalkBack speech.
- **N13: resolved.** The key listener is not a DigitsKeyListener, and a real `onKeyDown(KEYCODE_A)` puts "a" in the field and shows the original port error with Save locked. The test checks the key path, not just `setText`. It is not device proof.
- **N15: resolved.** `AddressTextView.show()` (`:64-71`) carries the selection over only when the canonical text is the same. No new state is persisted.
- **SR-1: resolved.** `widenRailForLargeText` (`:91-106`) walks from the button to its RadioGroup (width -1) to the 96dp column, and only ever widens. Labels are whole in the en and ru wide-200% frames.
- **R1 and R2** stay resolved. F1 stays withdrawn.
- **New regressions:** none found.

## 4. Scores (1–5); original columns fixed from cycle 1

| Dimension | B orig | B cur | E form orig | E form cur | E saved orig | E saved cur |
|---|---|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 | 5 | 5 |
| Complete visible / reachable content | 4 | 5 | 4 | 5 | 4 | 5 |
| 48dp targets | 5 | 5* | 5 | 5* | 5 | 5* |

\* From the `common(...)` assertions; I did not measure these myself.

- Components and spacing are back to 5 because the single-line boxes match the original frames: B phone about 110 px, E phone about 110 px, B wide single-line.
- The current wide-200% frames have no original to compare against. Their rail scores are judged against the DESIGN rule (whole labels), not an image.

## 5. Findings

### Blocking

None.

### Nonblocking

- **NB-1: Russian rail at normal wide text is about 100.5dp instead of 96dp** (`SharingServersActivity.java:96-104`; implementer-reported 201 px, frame not opened by me).
  - Without it, "Сохранённое" runs into the cell padding.
  - The canonical Settings helper behaves the same way, and nothing is lost.
  - I accept it as a faithful adaptation. The root may record it as a disclosed 4.5dp deviation.
- **NB-2 (N16): platform breaking in edit fields leaves orphan characters.**
  - Seen in `custom-longhost/clear-light-en-phone` ("example.or" / "g") and `custom-longhost/zorro-light-ru-phone` ("exampl" / "e.org").
  - The original app's EditText broke the same way. Adding spans to an editable field would put editing correctness at risk.
  - Optional: try `breakStrategy="high_quality"` on host and compare. This is not required.
- **NB-3 (N11): Russian prose at compact 320x480 at 200% breaks a long word without a hyphen.**
  - This is source/image-derived from earlier cycles; I did not re-open that frame this cycle.
  - No glyph is lost. The available alternative is `hyphenationFrequency="normal"` on the prose TextViews, since Android ships Russian patterns.
  - Suggestion for Sonnet: try it on the B/E body and secondary texts if this unit is extended. It is not required for this scope.
- **NB-4 (N14): touch hit-testing inside a display piece snaps to the piece edge** (`ActualSharingServersHostTest:1232-1254`, `metrics.txt`).
  - This does not lose an app feature: the original app's address texts were not selectable at all.
  - Whole and partial selection, Copy, Share, process-text text and accessibility text are byte-exact on the host.
  - API 30 handle placement is unverified.

### Unverified risks (host-only)

- Focus after Edit, Enter and IME behaviour in multi-line fields, and API 30 line breaking (N5, N6, N12).
- TalkBack announcing the effective-address live region on every keystroke; this matches the original app's behaviour.
- The rail width is measured only in `onCreate`, so it is not re-measured without recreation.
- **Shared, outside this review's ownership:** the rail destinations are RadioButtons inside a RadioGroup and use the click binding in `AppearanceActivity:157-178`. Whether tapping a destination briefly changes the checked state before navigating was not established on the host. I traced it only as entry plumbing.

No extra reviewer or further cycle was launched.