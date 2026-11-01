# I2pNamesActivity: independent review, cycle 1 (Opus 5.5, medium)

## 1. Verdict

**REWORK.** This covers the whole Activity and its connected UI: the B and E skins, phone and `w600dp` layouts, row layouts, the review wells and dock, and every review, first-use and storage state. The Activity owns no dialog, menu or fragment.

The authority model is sound. The reading gate, the separate Old/New wells and the paste attribution are all implemented truthfully. The target is still **NOT MET**. The images show the main commit button drawn as disabled while it is enabled (Clear), and enabled buttons drawn with illegible text (Zorro light). Both are worse than the originals in states that can be compared directly.

## 2. What I inspected, and the limits

**Source I read in full:**
- `I2pNamesActivity.java` (1–518)
- `layout/i2p_names_activity.xml` and `layout/e_i2p_names_activity.xml`
- `values/i2p_names.xml`
- `DisabledActionStyle.java`
- `ActualI2pNamesHostTest.java` (100–722)
- The handoff (§6 first, then the rest)
- SPEC B-12 naming (lines 864–881) and B-13 item 4 (line 1170)
- FEATURES §2.12
- The original B `screen_i2p_names.xml` and B `nm_*` strings
- DESIGN entries for B, E and FEATURES

**Not read line by line:** the `w600dp` layout XML, the two row layouts, the two review-entry layouts, and the cs/es/ru string files. I judged these from the renders.

**Test result XML (I inspected it):** `run9-final-test-result.xml` reports 11 tests, 0 failures, 0 errors, 0 skipped. The root also checked this.

**Taken from other people, not checked by me:**
- assemble, lint and Android-test compile success are implementer-reported (saved logs).
- The source hashes were checked by the root.

**Original images I opened:**
- B round-6: `i2p_names__phone-light`, `_add__phone-light`, `_setup__phone-light`, `__tablet-light`
- E round-6-light: `i2p_names__phone-light`, `_replace__phone-light`, `_delete__phone-light`, `_setup__phone-light`

**Current images I opened (all under `.scratch/P-054-i2p-names/cycle1-scope-correction/renders/`):**

| State | Clear (B) | Zorro (E) |
|---|---|---|
| populated | light en phone and phone-full; light es wide | light en phone-full; dark cs phone-full |
| replace-review | light en phone-full | light en phone; dark es compact 320×480 at 200% |
| add-review | light en phone | — |
| delete-review | light en phone, phone-full, 200%; light ru phone-full; light en wide | light en phone-full |
| first-use-consent | light en phone | light en phone |
| corrupt | — | light ru phone-full |

**Coverage gaps:**
- The add, delete, first-use, consent, invalid, corrupt, loading and unavailable states exist only for en/ru in light mode. There are no dark or cs/es renders for any setup or delete state, so I can make no claim about them.
- There is no render of a phone-height Zorro Accept after the gate opens with the sticky dock. The delete `-full` render shows it only in a tall window.
- There is no render of the paste caption or of a derived-b32 hint for a pasted draft.
- I did not open the B first-use state without consent, or the invalid, loading or unavailable states.

**Host limits:** no device, IME, insets, TalkBack, real scrolling, Android file backend, fsync or process admission. `HostNamingOwner` is a plain-file stand-in, so its writes do not prove Android storage behaviour. `I2pNamesDeviceTest` was compiled (reported) but not run.

## 3. Feature preservation

**Kept and verified in source:**
- Every command id and enable rule.
- Accept requires all of: `previewVersion == draftVersion`, `shown != null`, `editor.view().confirmation == shown`, the gate open, and then `editor.accept(exact)` (`I2pNamesActivity.java:168-170`). The gate only decides whether Accept is offered; it can never replace the immutable confirmation.
- Cancel is never gated (`:276`).
- Delete reviews the selected stored record (`:163`).
- A draft edit, a row change or Copy-to-draft withdraws the review (`:124`, `:135-136`, `:326`, `:240-241`).
- Recreation rebinds the review with the gate closed again.
- First-use setup appears only for NEVER_INITIALIZED.
- The status message set is unchanged.
- No new intent, network or Visit action.

**Paste attribution is truthful:**
- It is set only when `SOURCE_CLIPBOARD` arrives inside the same insertion (`:100-101`, `:123`).
- It clears on a later edit or Copy-to-draft (`:325`), and it is tested (`:647-684`).
- The count is the real field length, not a literal 516.
- The app never reads the clipboard automatically.
- Small overclaim: pasting into the middle of typed text labels the whole Destination as "Pasted from the clipboard" (`:123`).

**Design features kept:**
- B: header refresh, lock notice, "Add a name", "Selected" pill and chevron, Copy / Replace… / Delete under the selection, delete review in error colours with a warning icon, the w600 rail with Visit selected, two panes.
- E: radio rows with provenance, "Draft" panel, review caption, kicker and serif title, gated Accept with hourglass reason, sticky dock that falls back inline, mascot on first use.
- New: separate Old/New wells with full Destination, standard b32 and unverified provenance; "None. The name is removed…" for Delete.

**Decisions for the human (I did not choose these):**
1. **What B's "Copy" means.** Production and FEATURES §2.12 have only "Copy selected mapping to draft". B's DESIGN (line 140) says only "Copy / Replace… / Delete…", and B's composition has no draft card at all, so a system-clipboard copy is a plausible reading. No SPEC text requires or forbids copying a Destination to the clipboard; it would be a new outward data flow.
   - Current behaviour: the label "Copy to draft" is truthful, and the selected-record well is `textIsSelectable` in B.
   - **Not established either way.** This is an open product decision, not an approved exception.
2. **Delete Accept wording.** B's original says "Delete this mapping" on a red filled button. E's original itself uses "Explicitly accept this change" in red outline. Using B's wording would not create a new trust phrase; it states the action more clearly. Recommended, but the human should decide. Whatever the wording, the destructive look must be restored (Finding 1).

## 4. Numeric comparison (1–5, matching original state and profile)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 4 | 4 | 4 | 4 |
| Components | 4 | **3** | 4 | **2** |
| Spacing | 4 | 4 | 4 | 4 |
| Typography | 4 | **3** | 4 | **3** |
| Colours | 4 | **2** | 4 | **2** |
| Icons | 4 | 4 | 4 | 4 |
| State presentation | 4 | **2** | 4 | **3** |
| Complete visible / reachable content | 3 | 5 | 4 | 5 |
| 48dp targets | 4 | 4 | 4 | 4 |

B's original content score is 3 because its add review shows a b32 in the "Full Destination" slot. The gains in content do not offset the losses in components, colours and state.

**TARGET: NOT MET.**

## 5. Findings

### Blocking

**1. Clear: the enabled Accept / Set up button is drawn as if disabled.**
- **Source:** `I2pNamesActivity.java:413-424` sends Accept through `DisabledActionStyle.apply` disable/restore. The restore path (`DisabledActionStyle.java:30-38`) calls `setBackground(original)` on a MaterialButton, which takes the background away from MaterialButton's own handling, so the restored button no longer gets its normal state colours.
- **Images:**
  - `add-review-clear-light-en-phone.png`: "Explicitly accept this change" in pale grey with white text.
  - `replace-review-clear-light-en-phone-full.png`, `delete-review-clear-light-en/ru-phone-full.png`: faded.
  - `first-use-consent-clear-light-en-phone.png`: "Set up" faded.
  - The tests assert this button is enabled (`ActualI2pNamesHostTest:641`, `assertGate`).
- **Original:** B add and setup use a solid primary button; B delete uses a red filled "Delete this mapping".
- **Consequence:** the only commit control reads as unavailable, and the destructive cue is lost. The handoff noticed the same symptom on Review Add and worked around it only for that button.
- **Fix for Sonnet:** give Accept fixed styles instead of disable/restore — Filled, Danger-filled for Delete, and the Zorro LATER look only while gated. Alternatively, make `DisabledActionStyle` restore tints without calling `setBackground` or `setBackgroundResource` on a MaterialButton. Add a render or pixel assertion that the enabled Accept container colour equals the skin's primary (or error for Delete).

**2. Zorro light: enabled outlined buttons render as a black fill with dark ink text, which is illegible.**
- **Source:** the same restore path, after first-render calls to `enable(...)` (`:270-272`) while the editor is still reading.
- **Image:** `populated-zorro-light-en-phone-full.png`. "Copy selected mapping to draft" and "Review Replace" are near-invisible, and "Review Delete" is black with red text. All are enabled (test `:350-351`). The dark-mode render `populated-zorro-dark-cs-phone-full.png` is readable only because the text happens to be light.
- **Original:** `round-6-light/i2p_names__phone-light` shows an outlined paper button with blue/ink text.
- **Fix for Sonnet:** as in Finding 1. Also check the Zorro delete Accept after the gate opens. In `delete-review-zorro-light-en-phone-full.png` it is a black filled button, but the original is a red-outlined destructive button with red text.

### Non-blocking (real defects)

3. **Disabled Clear entries look enabled.** `i2p_names_replace_entry` (`:264`) and `i2p_names_add_entry` (`:262`) get no disabled style. In `first-use-consent-clear-light-en-phone.png`, "Replace…" is full blue although it is disabled because nothing is selected. Apply the LATER style, or hide it when there is no selection.
4. **Avoidable splits in names and labels.**
   - The B selected-row b32 splits as ".b32.i / 2p" (`populated-clear-light-en-phone.png`). The original strings inserted zero-width break points (in `nm_*_zw`) so lines broke at the dots.
   - Titles and names break mid-word at 200% and in Zorro: "syntheti/c", "exa/mple", "exam/ple" (`delete-review-clear-light-en-font200.png`, `delete-review-zorro-light-en-phone-full.png`).
   - `layout-observations.txt` is empty only because `WORD_WRAPPED` excludes these views.
   - Fix: insert break points after `.` and `-` in displayed names and b32 values, and add these views to the check.
5. **Prose in a code font.** The derived-b32 hint sentence uses `B.Text.MonoSmall` / `E.Purl.Text.Mono` (B layout line 65, E layout line 49). Keep mono for the b32 value only.
6. **The Delete Accept loses its destructive look in both skins** (see Findings 1–2), plus the wording decision in §3.2.
7. **Partial-paste overclaim** (`:123`). Attribute a paste only when the paste supplied the whole field, or word the caption as "includes pasted text".
8. **Disabled reasons during storage errors.** Corrupt and unavailable states show Copy-to-draft with the hourglass ("turns on later") instead of the lock (`:272`). Review Add uses the plain Material disabled look (`corrupt-zorro-light-ru-phone-full.png`) and touches the provenance field above it.
9. **Composition nuance.** At 411dp, B's "Review Delete" wraps onto a line of its own; the original fits Copy · Replace… · Delete… on one row.

### Unverified risks, not defects

- The gate and dock with TalkBack, switch access or keyboard.
- Placement of the inline dock fallback on a real device.
- Fitting the ListView height on real devices.
- Behaviour of `I2pNamesDeviceTest` on a device.
- Dark-mode and cs/es rendering of the setup and delete states.

Before cycle 2, Sonnet should render the setup and delete states in dark and cs/es, plus a phone-height Zorro Accept after the gate opens, in both modes.