# I2pNamesActivity: independent review, cycle 2 (Opus 5.5, medium)

## 1. Verdict

**REWORK** for the whole I2pNamesActivity and its connected UI.

Most of the cycle-1 work holds up in source and in the renders. The authority model is unchanged and the button paint is fixed. The Edit details label is correct in all four languages.

The target is still **NOT MET**, for three reasons:
- **Spacing has collapsed in both skins.** Every command row that is built as a `Flow` row sits on the content above it. This includes the Accept/Set up row.
- **Zorro's dock and selection buttons no longer match the original.** They are narrow, left-aligned buttons instead of the original full-width stacked buttons.
- **Long names split mid-word in the review wells and the selected record.** In both skins at 411dp and 200%, the selectable name values show splits such as `…-lon|g-name.i2p` and `…-nam|e.i2p`.

## 2. What I inspected, and the host limits

**Source I read in full:**
- `I2pNamesActivity.java` (1–560), `I2pNamesButtons.java`, `I2pNameBreaks.java`
- All 8 layouts: `layout/{,e_}i2p_names_activity.xml`, `layout-w600dp/{,e_}i2p_names_activity.xml`, `{,e_}i2p_names_entry_row.xml`, `{,e_}i2p_names_review_entry.xml`
- `values/i2p_names.xml` and `edit-details-label.patch`, which covers the cs/es/ru label lines

**Tests I read (in part):**
- `ActualI2pNamesHostTest.java`: the observation lines, the selectable-text checks around :926 and :1000, the probes, and the label assertions added by the patch
- `I2pNamesDeviceTest.java` :61–389. I traced it as a contract; it was **not executed**.

**Pre-reskin app baseline (read-only):** `/home/ubuntu5/Projects/open/android/pUrl/app/src/main/res/layout/i2p_names_activity.xml`, `values/i2p_names.xml` and `ui/I2pNamesActivity.java`. Attributes I compared:
- `maxLength` 255 / 8194 / 4098
- `inputType="textMultiLine|textNoSuggestions"`, `imeOptions="flagNoFullscreen"`
- `importantForAutofill="no"`, `textDirection="ltr"`, `gravity="top"`
- The `android:hint` on each field
- The ListView: `choiceMode`, `contentDescription`, fixed 192dp height
- `textIsSelectable` / `ltr` on `i2p_names_selected` and `i2p_names_confirmation`
- All enable rules, the Retained/saved-state keys, the accept/cancel/refresh/delete handlers, and the status switch

**Taken from the root, not re-checked by me:** the 17 source hashes, BUILD SUCCESSFUL for assemble, lint and androidTest compile, and run19 at 17/17. Two of those 17 tests are probes that record observations and assert nothing. I did read the observation file `renders-edit-details/layout-observations.txt` myself.

**Original images I opened:**
- B round-6: `i2p_names__phone-light`, `_add__phone-dark`, `_setup__phone-dark`, `_setup__phone-light`
- E round-6-light: `_delete__phone-light`, `__phone-light`, `_setup__phone-font200-light`

**Current images I opened (all under `cycle2/renders-edit-details/`):**

| State | Clear (B) | Zorro (E) |
|---|---|---|
| populated | light en phone | light en phone-full |
| add-review | light en phone-full; Accept open, dark en phone | — |
| delete-review | dark en phone-full | gate closed, dark en phone; Accept open, light en phone |
| first-use-consent | light en phone; dark es phone-full | dark cs phone; dark es compact 320×480 at 200% |
| replace-review | light cs compact 320×480 at 200% (full; too small to judge detail) | dark es compact 320×480 at 200% |
| paste-partial | light en phone | — |
| corrupt | — | light en phone-full |

**Not opened by me:**
- wide renders in any state
- Russian in either skin
- E light first-use
- B loading and unavailable states
- E paste caption
- the stacked "Selected" pill at 320dp
- cycle-1 image histories

My matrix scores for wide and Russian are therefore NOT ESTABLISHED by me. That gap does not change the verdict.

**Host limits:**
- No device, IME, insets, TalkBack, real scrolling, fd/fsync or native work.
- `HostNamingOwner` is not Android storage admission.
- Device line breaking is not established either way.

**Dialogs, menus and fragments:** I found none in the source: no `Dialog`, `PopupMenu`, `onCreateOptionsMenu` or fragment.

## 3. Feature preservation

**App capabilities kept (verified in source):**
- **Authority:** Accept requires `previewVersion == draftVersion`, `shown == editor.view().confirmation` and the gate, then `editor.accept(exact)` (`I2pNamesActivity.java:175-179`). This is stricter than the baseline's `accept(editor.view().confirmation)`.
- **Delete** reviews the selected stored record (:166-172).
- **Cancel** is never gated (:287).
- **Withdrawal:** a draft edit, a row change or Edit details withdraws the review (:131, :142-143, :350).
- **Recreation:** the Retained object and saved state are a superset of the baseline, plus `names.paste`.
- **Status:** the message switch is identical to the baseline; the generation is now shown in a separate view.
- **Field bounds:** all field input bounds and IME/autofill/direction attributes match the baseline in all four Activity layouts.
- **Selectability:** the selected record is selectable and `ltr` in both skins.
- **No new data flows:** no clipboard read or write, network, intent or Visit was added.

**Differences from the app baseline:**
- **a. Field hints are gone.** Each field now has a visible label with `labelFor`. This is equivalent, not a loss.
- **b. The ListView lost its list name.** The baseline set `contentDescription="@string/i2p_names_list"`; neither skin's list has it now. A heading sits above the list. Minor accessibility loss, non-blocking.
- **c. The review text is no longer one selectable block.** The baseline confirmation view (`textIsSelectable`, `ltr`) held the full Old/New identity. The identities now live in separate selectable value views, so this capability survives in a better form. The warning text itself is no longer selectable, which is minor.
- **d. Empty provenance displays as "None" inside a selectable well** (`:404`). Copying it gives "None", which cannot be told apart from a provenance that really is the text "None". This contradicts the handoff claim that Copy gives the exact provenance. Non-blocking.
- **e. The device test fits Clear only.** `physical(id)` and the confirm step use `scrollTo()`, and `review()` waits for Accept to be enabled. In Zorro the dock sits outside the ScrollView and Accept is gated by reading, so these steps would fail. This is a test-coverage gap for Zorro, not a defect in the app.

**Edit details label (user-approved):**
- Clear uses `i2p_names_copy_short` and Zorro uses `i2p_names_edit_selected`. Both read: en Edit details, cs Upravit údaje, es Editar detalles, ru Изменить данные.
- The accessible name is the visible text.
- Images confirm en (B and E, enabled and disabled) and es (B, disabled with hourglass).
- The handler is still `copySelectedToDraft`.
- Nit: it still uses the copy glyph, which suggests the clipboard copy the user explicitly does not want. Non-blocking question for the human.

**Design features:** the B and E features listed in handoff §5 are present.

**Cycle-1 findings:**

| # | Finding | Status | Evidence |
|---|---|---|---|
| 1 | Clear Accept/Set up drawn faded | **Resolved** | filled primary in `add-review-clear-light-en-phone-full`, `first-use-consent-clear-light-en-phone` |
| 2 | Zorro black fill / dark ink | **Resolved** | readable in `populated-zorro-light-en-phone-full` |
| 3 | Disabled Clear entries drawn enabled | **Resolved** | hourglass outlines |
| 4 | Splits in names and `.b32.i2p` | **Partly resolved** | Views that use display break points are clean. Selectable name values still split mid-word (finding R3). |
| 5 | Prose in code font | **Resolved** | prose sentence with a mono b32 value |
| 6 | Delete Accept lost destructive look | **Resolved** | Clear filled error; Zorro red outline with trash |
| 7 | Partial-paste overclaim | **Resolved** | `paste-partial-clear-light-en-phone`: "Includes text pasted from the clipboard" |
| 8 | Disabled reasons / storage-error proximity | **Reasons resolved; proximity not** | lock vs hourglass is correct in `corrupt-zorro-light-en-phone-full`, but Review Add's dashed boundary touches the provenance field there |
| 9 | B selection row composition | **Resolved** | Edit details · Replace… · Delete… on one row at 411dp |

## 4. Numeric comparison (1–5)

The original columns are fixed from cycle 1. Current scores come only from the evidence above.

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 4 | 4 | 4 | 4 |
| Components | 4 | 4 | 4 | **3** |
| Spacing | 4 | **3** | 4 | **3** |
| Typography | 4 | **3** | 4 | **3** |
| Colours | 4 | 4 | 4 | 4 |
| Icons | 4 | 4 | 4 | 4 |
| State presentation | 4 | 4 | 4 | 4 |
| Complete visible / reachable content | 3 | 5 | 4 | 5 |
| 48dp targets | 4 | 4 | 4 | 4 |

- **Comparable states:** B setup and B add against first-use-consent and add-review; B phone list against populated; E delete, setup and list against Accept open, first-use-consent and populated.
- **Wide and Russian:** NOT ESTABLISHED by my own viewing.
- The gains in content do not offset the losses in spacing, typography and components.

**TARGET: NOT MET.**

## 5. Findings

### Blocking (for PASS)

**R1. Command rows sit on the content above them, in both skins.**
- **Source:** every `MaterialButton` placed by a `constraintlayout.helper.widget.Flow` relies on `android:layout_marginTop` for its gap. In the renders, that gap is not there.
  - Clear: `i2p_names_activity.xml:34-36` (Accept/Cancel), :53-56 (selection row), :69-71 (Review Add/Replace). The `w600dp` layout repeats these.
  - Zorro: `e_i2p_names_activity.xml:53-56`, :67-69. The `w600dp` layout repeats these.
  - The margins have no visible effect in the renders. The containing ConstraintLayout and the dock have no top padding of their own.
- **Images:**
  - `first-use-consent-clear-light-en-phone.png`: "Set up" touches the last consent line, about 4px apart against roughly 30px in the original `i2p_names_setup__phone-light`. Review Add touches the provenance field. The Edit details row touches the "None" well.
  - `first-use-consent-clear-dark-es-phone-full.png`: same pattern.
  - `corrupt-zorro-light-en-phone-full.png`: Review Add's dashed boundary touches the provenance well.
  - `populated-zorro-light-en-phone-full.png`: Review Add touches the provenance field.
- **Consequence:**
  - The main commit button reads as part of the warning text.
  - The cycle-1 proximity part of finding 8 is not fixed, although the handoff says it is.
- **Fix for Sonnet:** put the gap on something the Flow respects:
  - `android:paddingTop="12dp"` on each Flow's parent ConstraintLayout (or the dock); or
  - a `layout_marginTop` on that ConstraintLayout; or
  - `flow_verticalGap` together with a top margin on the ConstraintLayout.

  Add a host assertion that each command row's top is at least 8dp below the bottom of the view above it.

**R2. Zorro's dock and selection buttons are narrow and left-aligned, not full-width.**
- **Source:** in `e_i2p_names_activity.xml:67-69`, Confirm and Cancel are `wrap_content` in a packed, left-biased Flow. At :40, Edit details is `wrap_content`. The `w600dp` file repeats this.
- **Images:**
  - `accept-open-delete-zorro-light-en-phone.png` and `gate-closed-delete-zorro-dark-en-phone.png`: two narrow left-aligned buttons with empty space on the right.
  - `first-use-consent-zorro-dark-cs-phone.png`: Nastavit and Zrušit sit side by side.
  - `populated-zorro-light-en-phone-full.png`: a narrow "Edit details" button.
- **Original:**
  - `round-6-light/i2p_names_delete__phone-light`: full-width stacked "Explicitly accept this change" and "Cancel this decision".
  - `_setup__phone-font200-light`: full-width "Set up" and Cancel.
  - `i2p_names__phone-light`: a full-width outlined selection button.
- **Consequence:** a visible loss in component fidelity in the comparable delete, setup and list states (E components 4 → 3).
- **Fix for Sonnet:**
  - Make Confirm and Cancel `0dp`/`match_parent`, stacked vertically, with a 12dp gap, in both Zorro layouts. Use a LinearLayout instead of the Flow, or `flow_wrapMode="aligned"` with `flow_maxElementsWrap="1"` and a `0dp` width.
  - Make Edit details `match_parent` in Zorro.
  - Keep the existing Accept looks: filled, outlined error and dashed.

**R3. Long names split mid-word in the selectable name views, in both skins.**
- **Source:** the selectable name value views have no break opportunities:
  - `i2p_names_review_entry.xml:3`, `e_i2p_names_review_entry.xml:3` (review name value)
  - `i2p_names_activity.xml:51`, `e_i2p_names_activity.xml:39` (selected record)

  Only views that use display break points (`I2pNameBreaks`) are covered by the failing assertion (`ActualI2pNamesHostTest:362-364`). Splits in selectable views are only recorded (:365).
- **Images:**
  - `delete-review-clear-dark-en-phone-full.png`: `charlie-synthetic-example-with-a-lon` / `g-name.i2p` in the Old well. The selected record shows `…-nam` / `e.i2p`.
  - `gate-closed-delete-zorro-dark-en-phone.png`: `…-long-nam` / `e.i2p`.
  - `layout-observations.txt` lines 1, 17, 82, 98 and 100–118 record the same splits at 411dp and 200%, including `charlie-synthetic-ex|ample-…`.
- **Rule:** word wrap must not create avoidable orphan letters. The name value is exactly the identity the user verifies before accepting.
- **What is and is not shown:** no bytes are lost. Whether a device line breaker breaks after `-` is **not established**, and host evidence cannot be excused by assuming the device fixes it.
- **Fix for Sonnet:** keep canonical bytes and use real break opportunities. Two options:
  - Render the name value with `I2pNameBreaks.display()` in a TextView subclass. It would override `onTextContextMenuItem` (copy, cut, share, process-text) and drag start to supply `I2pNameBreaks.canonical()` of the selection, and set the exact canonical text as `contentDescription`.
  - Show the name as the non-selectable display-break text and add an adjacent selectable canonical copy.

  Either way, extend the failing assertion to `i2p_names_entry_name` and `i2p_names_selected_name`. `selected_name` already uses display break points but is not in the failing set. If neither option is acceptable, raise it with the human as a decision rather than recording it as an observation.

### Non-blocking (real defects or questions)

4. **Empty provenance shows as a selectable "None"** (`I2pNamesActivity.java:404`). Copying it does not give the exact value, and it reads the same as a literal "None". Show an empty value plus a separate non-selectable "(none)" marker, or move the marker into the label.
5. **The ListView lost its list name** (baseline `contentDescription="@string/i2p_names_list"`). Restore it on `i2p_names_entries` in both skins, or confirm that the heading is the intended replacement.
6. **The Clear first-use state shows an empty selection row.** It shows the "None" well and three hourglass buttons for a list that has no rows. The original B setup has no selection row, and the hourglass ("turns on later") reason is weak when the list is empty. Consider hiding the selection row while the list is empty, which is presentation only and keeps the enable rules.
7. **Edit details still uses the copy glyph** (`b_ic_copy` / `e_ic_copy`), which suggests clipboard copying. Ask the human whether the glyph should change. The pencil is already used by Replace….
8. **The Zorro device path is not covered.** `I2pNamesDeviceTest` cannot drive Zorro's gated, docked Accept (see §3e). This is a coverage gap, not a defect claim.

### Unverified risks (not defects)

- Device line breaking for names in the canonical selectable views.
- The Zorro dock-height threshold (`placeDock`, 0.4 of the window) on real devices with insets and the IME. In the compact es render the dock takes about 35% of the window and the consent text sits off-screen above an enabled "Configurar".
- TalkBack and keyboard use of the reading gate.
- Every device and native storage path.