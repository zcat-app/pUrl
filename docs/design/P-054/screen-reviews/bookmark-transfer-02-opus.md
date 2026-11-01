# BookmarkTransferActivity: independent Opus review, cycle 2 of 3 (B Clear + E Zorro)

## 1. Verdict: **PASS** (this Activity and its connected UI only; host evidence only)

All seven cycle-1 findings are fixed in the current source and in the final renders. I found no new blocking defect, no lost feature, and no SPEC choice the user hasn't approved.

One new non-blocking issue: the exact-ms line is now drawn at 72% of the row text size, not the "slightly smaller" size described (N1). Sonnet can fix it in one line if the root wants it, but it doesn't block a pass.

This is not runtime, TalkBack, Astra or integration acceptance.

## 2. What I inspected and host limits

### Source and tests I read myself
- **Activity, current, in full:** `BookmarkTransferActivity.java` (287 lines).
- **Presentation helper, current, in full:** `BookmarkTransferPresentation.java`.
- **Presentation helper, cycle-1 snapshot:** I grepped `cycle2/before/.../BookmarkTransferPresentation.java` and compared it with the current file.
- **Layouts:** phone and w600dp versions of `bookmark_transfer_activity.xml` and `e_bookmark_transfer_activity.xml`, plus both row layouts.
- **Strings:**
  - the new design strings in all 4 locales (`transfer_provider_note`, `transfer_label_ready`, `transfer_row_time`);
  - each locale's existing `transfer_notice`, `transfer_export_ready`, `transfer_export_legacy` and `transfer_counts`.
- **Cancel colour:** `res/color/b_btn_outlined_fg.xml` exists.
- **SPEC:** D-3 (`docs/SPEC.md:980-1007`).
- **Host test** `ActualBookmarkTransferHostTest.java`:
  - lines 60–500: fixtures, scenes, `expect`, `walk`, and the time-unit invariant;
  - lines 800–986: the six new tests.
- **Test results:** `test-result-run4.xml` shows 16 tests and 0 failures, errors or skips.

### Checked by the root, not re-checked by me
- The 16 input hashes.
- The assemble and lint logs.
- The six tests failing on the pre-fix source.
- The unchanged Android-test source.

I also did not re-read the coordinator, DAO or codec bodies. I relied on the root's hash check that they are unchanged, and on the session-field contract visible in the test fixtures.

### Synthetic states
- Export-ready, Preview, Applying and Complete are synthetic `Session` field states.
- Apply and Export reach the real DAO on the host. The DAO refuses with STORAGE, which says nothing about a successful Realm commit.
- The F2 export write goes to a Robolectric output stream, not a real SAF provider.

### Host limits
- No TalkBack speech, no live-region announcement, and no IME, insets, secure window, real fonts, SAF or device behaviour.
- Robolectric dispatched only a generic subtree event (handoff diagnostic 2c). So the F7 evidence is metadata only, not speech.
- There is no TextInputLayout or EditText, so the hint probe does not apply.
- There are no dialogs or menus. The only system UI is the two SAF pickers.

### Coverage table (PNGs I opened in this cycle)

| Profile / state | B original | B current | E original | E current |
|---|---|---|---|---|
| Phone preview | r6 `addressbook_transfer__phone-light`, `__phone-dark` | `clear-light-en-phone-preview`, `-preview-tall` | r6-light `addressbook_transfer__phone-light` | `zorro-light-en-phone-preview`, `-preview-tall` |
| Export ready | n/a (r6 `_status__phone-light` used for tone) | `clear-light-en-phone-export_ready`, `clear-dark-cs-font200-export_ready` | r6-light `_export__phone-light` | `zorro-light-en-phone-export_ready`, `zorro-dark-ru-phone-export_ready`, `zorro-light-ru-compact320x480-font200-export_ready` |
| Applying / error | r6 `_status__phone-light` | `clear-light-en-phone-applying`, `-storage` | (r6-light `_export__` working panel) | `zorro-light-en-phone-storage` |
| Idle | (r6 phone) | (idle covered by storage/done layout) | r6-light phone | `zorro-light-en-phone-idle` |
| Done | r6 `_status__` success row | `clear-light-en-phone-import_done` | r6-light `_done__phone-light` | `zorro-light-en-phone-import_done`, `zorro-dark-en-phone-import_done` |
| 200% font | r6 `__phone-font200-light` | `clear-dark-es-font200-preview`, `clear-dark-cs-font200-export_ready` | not opened | (compact ru font200) |
| 320×480 @200% | n/a | `clear-light-ru-compact320x480-font200-preview` | n/a | `zorro-light-ru-compact320x480-font200-export_ready` |
| Wide | r6 `__tablet-light` | `clear-light-en-wide-preview` (rail) | r6-light `__tablet-light` | `zorro-light-en-wide-preview` |

**Locales and modes:** I opened en, cs, es and ru across export-ready and preview, in both light and dark.

**Not opened:**
- B status dark and font200 originals.
- E font200 and tablet export/done originals.
- Current lost, busy, slow, format, provider, reconfirm, export_legacy and export_done renders.
- Roughly 510 other matrix PNGs.

The matrix `expect`/`walk` assertions in source cover those states for 48dp targets, ellipsis, clipping, word breaks, the time unit and the stale-line check. I inspected those assertions; they are not visual review. Cycle 1 opened slow, provider and font200 legacy. None of the gaps involves a changed code path that I haven't otherwise covered, so I don't consider them blocking.

## 3. Feature preservation and previous findings

### App behaviour (rechecked in source)
- **Commands:** all command ids and handlers are unchanged (`Activity:58-70`).
- **Pickers:** OPEN/CREATE_DOCUMENT with `application/json`, OPENABLE, LOCAL_ONLY, and the default title `purl-bookmarks.json` (`:100-112`).
- **Picker gating:** `onActivityResult` gating by picker kind (`:113-121`).
- **Recreation:** token and picker survive recreation; `lost` shows text with no replay; the session is cancelled on finishing.
- **Messages:** all four failure strings plus BUSY, slow, reconfirm, legacy and cancelled.
- **Apply:** enabled only when `preview && selected != 0 && !busy`, with a disabled reason.
- **Cancel:** shown when not idle; disabled during APPLYING, with a reason (`:138-142`).
- **Rows:**
  - only NEW rows can be selected;
  - the 256-character bound and the `(null)` marker are kept;
  - the exact `name\nurl\ntopic\ndescription` order is kept;
  - Integer tags are kept;
  - the time line keeps the localized date plus the exact signed ms.
- **Done button:** `finish()`, shown only on COMPLETE with no failure.
- **Wide rail:** Saved is checked and selected.

### Original design features (kept)
- **B:** cards, tonal pills, tinted tiles, the pinned filled Apply with text Cancel, the toned banner and the rail.
- **E:** outlined ink buttons, the destination panel with default name, dashed progress, × Cancel, 8 shadow tiles, the serif heading, mono URLs, the Done bubble with "Back to saved links", and the two-column wide layout.

### Previously accepted deviations (unchanged)
- "Import preview" instead of a mock filename.
- B shows "Ignored fields: N".
- "Done" instead of "Imported" as the E label.
- Production status words instead of the "Left out" pill.

### Cycle-1 findings

**F1 (stale "Selected" line in B): resolved.**
- `Activity:195-200`: whenever the state is not PREVIEW, the line is cleared and set to GONE, the head's stateDescription is cleared, and the adapter is released.
- `:221-223`: the adapter is rebuilt for a new preview object.
- The test `selectedCountNeverOutlivesThePreviewInTheSameActivity` (`:802-839`) drives one Activity through Preview → Cancel → Export → STORAGE → Import picker → cancel → reseeded preview (asserts 3 of 3) → Apply failure → Import, in both skins.
- The matrix `expect` (`:433`) also asserts that no line exists outside a preview.

**F2 (E export step lost its signifier and the provider note): resolved.**
- The hint is the default name plus `transfer_provider_note` (`Activity:137`).
- In all 4 locales, the note is a verbatim substring of that locale's existing `transfer_notice`. I compared en, cs, es and ru by eye, and the test asserts the same thing (`:853`).
- READY is used only in PICK_EXPORT when not legacy (`:156-159`). Legacy keeps the WARN tone and the full legacy warning.
- DONE and the `transfer_done` button appear only at COMPLETE. The en/light write test asserts there is no Done before the write, then Done afterwards.
- Images: B `clear-light-en-phone-export_ready` and E `zorro-light-en-phone-export_ready` / `zorro-dark-ru-phone-export_ready` show the note under the destination button.
- E shows a green check with "Ready to save". B READY falls back to the neutral info tone, which is acceptable because B has no original export-ready reference.
- Composition note: E splits the banner and the destination panel into two panels, where the original used one. The content is equivalent and the change is non-blocking.

**F3 (E Done tone): resolved.**
- `Presentation:51` uses `e_kept_text` for DONE and READY.
- `zorro-light-en-phone-import_done` and `zorro-dark-en-phone-import_done` show a green check and a green label, matching the original `_done__`.

**F4 (orphaned "ms)"): resolved functionally.**
- The time string is now `Time: <date>\n<n>\u00A0ms`, with the parentheses removed. Only the presentation changed; the data did not.
- The unit stays attached to the number in `clear-light-en-wide-preview` and `zorro-light-en-wide-preview`.
- The `walk` invariant (`:394-405`) runs over the whole matrix.
- See N1 for the size.

**F5 (E excluded rows used the block glyph): resolved.**
- `Activity:261-266`: Zorro keeps the disabled empty box and Clear uses `b_ic_block`.
- `zorro-light-en-phone-preview-tall` shows empty boxes on the excluded rows, matching the r6 tablet.
- The pixel-mask test `:910-935` covers both skins.

**F6 (B full-width buttons): resolved.**
- `layout/bookmark_transfer_activity.xml:19,24` are `wrap_content` tonal pills, start-aligned. The w600dp layout matches.
- `clear-light-en-phone-storage` and `-import_done` match the r6 pill composition.
- At cs font200 the label wraps inside the pill (`clear-dark-cs-font200-export_ready`), which is legible.

**F7 (lost count-summary live region): resolved as metadata.**
- `transfer_preview_head` is a polite live region in all four layouts.
- The stateDescription follows each toggle (2→1→0 selected), is cleared on Cancel, and `transfer_selected` is no longer a second live region.
- Not verified: actual speech, and whether TalkBack re-reads the whole tile subtree on each toggle. That needs a device.

**Spot-checked change: B Cancel during APPLYING.**
- Its text uses the `b_btn_outlined_fg` selector, and `clear-light-en-phone-applying` shows Cancel greyed out.
- The behaviour is unchanged: Cancel was already disabled during APPLYING (`:138-141`), so no command was lost. `expect:423-424` asserts that the colour matches the enabled state.

**New regressions:** none blocking. See N1.

## 4. Original vs current scores (1–5; cycle-1 original columns fixed)

**B Clear** (originals: r6 phone light/dark, font200, tablet, status)

| Dimension | Orig (fixed) | Curr |
|---|---|---|
| Structure / hierarchy | 4 | 4 |
| Components | 4 | 4 (pills restored; disabled pills are small chips) |
| Spacing | 4 | 4 |
| Typography | 4 | 4 (N1 is a secondary-line size issue, below the threshold for a lower score) |
| Colours | 4 | 4 |
| Icons | 4 | 4 |
| State presentation | 4 | 4 (F1 fixed; READY neutral; Cancel visibly disabled while applying) |
| Complete visible / reachable content | 3 | 4 |
| 48dp targets | 4 | 4 |

**B: TARGET MET.**

**E Zorro** (originals: r6-light phone, export, done, tablet)

| Dimension | Orig (fixed) | Curr |
|---|---|---|
| Structure | 4 | 4 |
| Components | 4 | 4 |
| Spacing | 4 | 4 |
| Typography | 4 | 4 |
| Colours | 4 | 4 (green Ready/Done in light and dark) |
| Icons | 4 | 4 (check restored; empty boxes for excluded rows) |
| State presentation | 4 | 4 |
| Complete visible content | 4 | 4 (provider note at the destination step) |
| 48dp targets | 4 | 4 |

**E: TARGET MET.** Every comparable dimension is no lower than the original, all features are kept, and there is no blocking defect or new SPEC choice.

## 5. Findings

### Blocking
None.

### Non-blocking

**N1. The exact-ms line is drawn at 72% of the row text size, not "a little smaller".**
- **Source:** `BookmarkTransferPresentation.java:128` applies `RelativeSizeSpan(0.85f)` to the whole time field, as cycle 1 already did (`before/...:126`). `:131` then adds a second `0.85f` span on the ms line.
- **Effect:** nested relative spans multiply, so the ms line is 0.7225× the row text. For B (`bookmark_transfer_row.xml:3`, 15sp) that is about 10.8sp at 100% scale.
- **Evidence:** the line is visibly small in `clear-light-en-wide-preview` and `zorro-light-en-wide-preview`. It is still legible.
- **Why it matters:** this line is the exact stored value (SPEC D-3 signed ms), and its comment and the handoff describe it as only slightly smaller. Separately, the handoff phrase "85% smaller" is wrong: the actual scale is 0.85 × 0.85.
- **Suggestion for Sonnet:** drop the nested span at `:131` so the whole time field stays at the cycle-1 0.85 (about 12.75sp), or document 0.7225 deliberately. Keep the nbsp invariant either way.

**N2. Compact baseline (320×480 @200%, ru) is cramped.**
- **Evidence:** `clear-light-ru-compact320x480-font200-preview` shows a two-line title and a very small scroll window above the two-line Apply and Cancel. `zorro-light-ru-compact320x480-font200-export_ready` is similar.
- **Status:** everything is reachable by scrolling, and this is the same baseline accepted in cycle 1. It is not a regression.

**N3. Live-region verbosity is unverified.**
- The polite region is a container, so on a device each checkbox toggle may re-announce the whole tile and heading subtree or the three-line summary.
- This needs a TalkBack check on a device, which the host cannot provide. It is a risk, not a defect.

### Baseline and nuance
- **B rail Saved:** it finishes the screen and cancels the session, the same as Back. This is existing behaviour.
- **es wide title:** at font200, "Transferir marcadores" in `clear-dark-es-font200-preview` runs close to the right edge. The `walk` containment assertion passes.
- **New strings:** `transfer_label_ready` in cs/es/ru has not been reviewed by a native speaker.

The root decides what happens next. I launched no rework, extra reviewer or third cycle.