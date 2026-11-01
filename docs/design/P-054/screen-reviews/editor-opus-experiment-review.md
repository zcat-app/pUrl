# Editor review: AddressBookDetailActivity (Add/Edit saved link), B Clear and E Zorro

## Verdict: **REWORK**, pending one user decision

I found no command, DAO, identity, privacy or lifecycle regression in the source, and the visual work is faithful to both original designs. I still can't support a PASS because one behaviour change conflicts with the D-2 sentence "Existing action availability is retained". I can't resolve that myself: it needs either a user ruling or a small rework (F1). The other findings don't block. No rework was performed. Per instructions, root should stop and report rather than start another design round.

## Evidence inspected

- **Guide and spec:** AGENTS.md; SPEC D-1, D-2 and U-3.
- **Activity:** the full current Activity and the baseline `AddressBookDetailActivity.java`.
- **Layouts:** the current and baseline B and E editor layouts, plus both new Delete dialog layouts.
- **Strings:** `editor_design_strings.xml` (en, ru).
- **Other sources:** the `UrlRecordDao.findAllTopics` read; `AppearanceActivity` navigation binding (`AppearanceActivity.java:157-178`); `ActualEditorHostTest` in full; the device `BookmarkEditingActivityTest` (relevant parts); `ActualSavedEditorTransferNamesHostTest`; and the `ActualViewerDialogsHostTest` references.
- **Not re-verified:** I accepted root's hash, run5 and build1 verification and did not repeat it.

| Images opened myself | B Clear | E Zorro |
|---|---|---|
| Original round 6 | edit phone-light; edit tablet-light; delete phone-light | edit phone-dark; edit_conflict phone-dark; delete phone-dark; round-6-light edit phone-light |
| Current: edit-invalid | light en phone; light cs compact200 (window); dark ru wide | dark en phone; light en phone |
| Current: conflict | light en phone; light cs compact200 (full form) | dark en phone |
| Current: add-required / unavailable | — | dark ru phone; light es phone (unavailable) |
| Current: Delete dialog (actual editor-owned dialog) | light en phone; dark ru compact200 (full) | dark en phone; light ru compact200 (window) |

**Coverage:**
- **Skins, modes, locales:** both skins in both modes and all four locales, across the hardest states (invalid URL, conflict, required fields, unavailable, Delete).
- **Profiles:** phone, compact 200% and wide.
- **Not opened:** the font200 phone renders and the save-failed / delete-failed / missing renders. For those I relied on test assertions.
- **Not verifiable here:** real Realm SAVED/CONFLICT/MISSING results, IME/insets, TalkBack, secure window and device fonts.

## Fidelity: original design vs current (scale 1–5 per dimension)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / composition | 5 | 5 | 5 | 5 |
| Components (fields, chips, buttons, banner) | 5 | 5 | 5 | 5 |
| Spacing | 5 | 4 (double-padded banner, F3) | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours, both modes | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 |
| States (error stroke/icon/reason, locked/waiting Save, chip check) | 5 | 5 | 5 | 5 |
| Complete reachable content | 4 (no conflict state drawn) | 5 (adds Open existing) | 4 (no D-2 destination) | 5 (adds destination row) |
| 48dp targets | 5 | 5 | 5 | 5 |

**Is current lower than original?** Not on any state the mocks cover. Pixel comparison of the same states (B edit-invalid phone/wide; E edit-invalid dark/light, conflict, Delete) shows the same composition, error treatment, waiting-Save look, chips and dialog structure.

**Differences that don't block:**
- B keeps the app's existing localized error sentence instead of the mock's wording.
- The timestamp uses the app's seconds format.
- The B dialog says "this device" where the mock says "this phone".

The one current-only spacing regression is F3.

## Feature preservation (source-traced against the baseline)

These are preserved unchanged:
- **Save:** `validate()`; `edit(originalUrl, draft)` / `create`; the SaveResult mapping; draft retention; topic trim; timestamp written only in the saved draft (`:225-249`).
- **Copy/Visit:** Edit mode and storage available only; URL-only validation; the exact visible URL; private/plain toast; `RequestUtils.viewerIntent` (`:261-287`).
- **Delete:** original key, finish on success, banner on failure, `onPause` dismissal, `ScreenCapturePolicy.showDialog` (`:362-420`). The stale-cancel guard at `:400-403` is a correct fix.
- **Recreation:** all original keys plus timestamp and conflictUrl.
- **Unchanged:** locale `attachBaseContext`, Back (finish without saving), and the read-failure path. That path still leaves the fields blank with an Edit title, as the baseline did.
- **Topic suggestions:** read-only through `findAllTopics`; blank/null topics filtered out; a read failure only hides them.
- **Open existing:** read-only navigation with `EDIT_EXISTING`; no write.
- **Wide rail:** other destinations use `FLAG_ACTIVITY_REORDER_TO_FRONT`, so the editor and its draft stay in the task.

## Findings

**F1 — BLOCKING (spec decision): Save, and in B also Visit/Copy, are disabled while a non-empty URL is invalid.**
- **Where:** `AddressBookDetailActivity.java:507-521` (`ButtonLook.apply` calls `setEnabled(false)`).
- **Images:** B edit-invalid en phone (locked Save, Visit and Copy link); E edit-invalid (waiting Save, Visit/Copy enabled).
- **Baseline:** Save was enabled whenever storage was available; Visit/Copy were enabled in Edit mode.
- **Spec:** D-2 says "Copy/Visit validate only the URL. Existing action availability is retained." In context, that reads most naturally as: validation does not change which actions are available.
- **Observable consequences:**
  - A touch, keyboard or TalkBack user can no longer press Save to get the name-required error while the URL is invalid.
  - B and E now differ in Visit/Copy availability for the same state.
- **Mitigation:** the outcome is still always a refusal, and the listeners still validate on `performClick`. Because of that, the device test at `BookmarkEditingActivityTest:479-488` will still pass even though users can't tap the buttons. It therefore doesn't test the gating.
- **The original designs do draw this disabled state**, so this is a genuine conflict between the design and the spec. Options:
  - **(a)** Keep every command enabled. Keep the field error, the reason row and, if wanted, the locked/waiting look as a visual hint only. This preserves availability exactly.
  - **(b)** Keep only E's behaviour (Save waits; Visit/Copy enabled) and re-enable B's Visit/Copy.
  - **(c)** The user explicitly rules that D-2 permits presentation-disabling a command that can only refuse. That is a ruling or amendment I can't assume.

**F2 — Non-blocking: B's Save reason is inaccurate in Add mode.**
- **Where:** `values/editor_design_strings.xml:21` ("Fix the link above to save, visit or copy it."), used at `:516-517` regardless of `editMode`.
- **Consequence:** in Add mode Visit/Copy don't exist, so the reason names actions that aren't there.
- **Fix:** an Add-mode variant ("…to save it.") in all four locales.

**F3 — Non-blocking: double padding in the B error banner.**
- **Where:** `address_book_detail_activity.xml:19` sets an inner `padding="16dp"` inside `B.Card.Error`, which already has `contentPadding=@dimen/b_card_pad` (`b_styles.xml:76`).
- **Images:** conflict-clear-light-en-phone shows about 32dp insets. In cs compact200 (full form) this narrows the text, and "Otevřít existující uložený odkaz" wraps to 4 lines.
- **Fix:** remove the inner padding or set `contentPadding` to 0.

**F4 — Non-blocking: the conflict banner and Open existing stay after the URL is edited.**
- **Where:** `:438-439`.
- **Consequence:** after a conflict, editing the URL to something else keeps "Open the existing saved link" pointing at the old conflicting URL. That's still accurate (it opens the record that conflicted), and the stale banner matches baseline behaviour. Note it as a nuance, not a defect. Each Open stacks a new editor.

**F5 — Non-blocking: the wide B rail's selected Saved item is clickable but does nothing.**
- **Where:** `:600-609` sets a null listener and `setClickable(true)`.
- **Consequence:** TalkBack may announce an activatable item with no action. Back still returns to Saved.
- **Options:** make it not clickable (keeping the selected state), or let it reorder Saved to the front as the shared convention does.

**F6 — Non-blocking: titles wrap to 3 lines on compact 200% in cs/ru.**
- **Image:** edit-invalid-clear-light-cs-compact200 (header takes about 130dp of 480dp).
- **Status:** the form still scrolls and B's footer moves into the form. Shorter localized titles are allowed under the "shortened if clear" rule.

**F7 — Non-blocking: test adequacy.**
- **Conflict and recreation scenes** enter through a synthetic saved-state bundle (`ActualEditorHostTest:357-392`), not a real DAO CONFLICT. The new title and Open-existing button on a real CONFLICT result have only been host-tested.
- **Host gating checks** use `performClick`, which bypasses `isEnabled`.
- **Global checks are sound:** inside-window, glyphs present, no ellipsis or clipping, 48dp targets with accessible names, and dialog panel bounds.
- **Read seams** grant no write authority. The save and delete failures are genuine host Realm failures.

**F8 — Non-blocking: regression risk in the unrun neighbouring tests.**
- `ActualSavedEditorTransferNamesHostTest:40-42` statically inflates the changed B layout. In its default state only Save shows, at ≥48dp, so the risk is low.
- That test and `ActualViewerDialogsHostTest:111,141` still render the now-unused legacy `address_book_dialog_remove`, labelled "saved-delete-confirm". That frame is **not** evidence for the editor's real dialog. Relabel it or switch it to `address_book_editor_delete_dialog`.

## Not established

- Real Realm commit, CONFLICT and MISSING results under the new UI.
- IME, insets and keyboard-open scrolling.
- TalkBack speech.
- Secure-window behaviour.
- Device fonts.
- The device runs of `BookmarkEditingActivityTest`.
- Final runtime, Astra and integration gates (withheld as instructed).