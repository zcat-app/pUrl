# Home (MainActivity) and connected UI: cycle 4 independent review (Opus 5.5, medium)

## 1. Verdict: **REWORK**

- **Zorro (E): TARGET MET**, host level only. Nothing in E changed this cycle and nothing in E regressed.
- **Clear (B): TARGET NOT MET.**
  - Both mandatory cycle-4 fixes are resolved on current source and current images:
    - **N2:** the selected label is kept, including cs/ru and 320dp@200%.
    - **N1:** Settings can be reached in landscape, at 891x411 1× and 200%, without rotating.
  - I found one new blocking defect in Home's connected navigation, **B-1**. I derived it from source; I did not execute it.
    - After the user taps another destination, that radio stays checked on Home.
    - On the phone bar both items end up checked: two primary-coloured labels.
    - On the rail, Clean loses its checked state.
    - This breaks B DESIGN's "a RadioGroup, so the selected destination has a real checked state". It drops B state presentation below its fixed original score.
    - It is shared and was introduced before this cycle. The Editor reviews recorded it but no Home review did. Under this review's rules, neither fact excuses it.
- **Host limits.** All evidence is Robolectric/host renders, saved XML and logs. Nothing here establishes device, IME, TalkBack speech, real insets or fonts, real window clamping, native/provider behaviour or process death.

## 2. What I inspected

**Root-checked evidence (I did not recompute it)**
- The 16 input hashes and 15 changed or new `app/src` files, with 0 deleted.
- SPEC unchanged at `7ec1abf4…ac964`.
- CLI exit 0.

**Evidence I inspected myself**
- `summary.txt`: f1–f14 all exit 0, ending in ALLDONE.
- All 16 `TEST-*.xml` suite headers:
  - 2+2+35+3+1+2+1+10+1+4+1+1+1+6+10+1 = **81 tests, 0 failures, errors or skips**.
  - The f3 XML lists the 4 `barKeepsTheSelectedLabelForEverySelection*` and 4 `shortLandscapeWindowsKeepEveryRailDestinationReachable*` methods by name.
- I did not open the log bodies. Build, lint and androidTest compile are not runtime proof.

**Sources I read in full**
- `MainActivity.java` (291 lines).
- `AppearanceActivity.java` (354 lines):
  - `bindCommands` 158-180
  - `scrollShortRails` 213-228
  - `adaptDestinations` 247-331
  - `iconOnly` 342-352
- `layout/main_activity.xml` and `layout-w600dp/main_activity.xml`.
- `b_part_rail_clean.xml` and `b_part_bar_clean.xml`.
- `B.NavItem` (`b_styles.xml:304-322`), `color/b_nav_label.xml` (state_checked → primary) and `b_ic_bookmark_n.xml` (plain 56×32 vector with no pill).
- I grepped nav ids across `java` and `res`. Only the `b_part_*` layouts carry them, so Zorro is unaffected. `AddressBookDetailActivity:611-617` still finds a `RadioGroup` parent after the ScrollView wrap.

**Tests I read**
- `ActualHomeHostTest` 354-412 and 973-1292: the navigation, rail reachability, selected-label and landscape helpers.
- Notes from that harness: `nav/notes-en.txt`, `notes-es.txt`, and the ru entries at p0, p5 and p6.

**Design**
- B `DESIGN.md` lines 25-45, 225-305 and 321. The prior report `home-03-opus.md` and the handoff `home-04-sonnet.md`, both in full.

**Implementer-only claims (I did not verify them)**
- The history of run1-before through run5.
- That 13 inputs are byte-identical to cycle 3.
- The cycle-4 patch hash.
- That the lint warning count is unchanged.

**Images opened**

| Kind | Image | What it showed |
|---|---|---|
| B original | `round-6/home__phone-font200-light` | Four labels |
| B original | `round-6/home__tablet-light` | Rail with Settings pinned at the bottom |
| E original | `round-6-light/home__phone-font200-light` | — |
| Current bar strip | `nav/bar-light-ru-p1` (320@200%) | All four selections keep their whole selected label, including "Сохранённое" and "Библиотека" at the edge, unclipped |
| Current bar strip | `nav/bar-dark-cs-p1` | Same as ru |
| Current bar strip | `nav/bar-light-ru-p6` (130%) | Four labels, about 15dp apart |
| B Home | `clear-light-en-5-s0` | Four labels; matches the original |
| B Home | `clear-dark-cs-5-s3` | Selected "Čistit" only |
| B Home | `clear-light-ru-1-s0` | — |
| B Home | `clear-light-ru-3-s2` | Compact, focused hint "Ссылка" in the cutout, selected "Очистка", no blank band |
| B Home | `clear-light-ru-2-s0` | Wide 1×: whole labels, Settings pinned at the bottom (unchanged) |
| B Home | `clear-dark-cs-7-s2` | Wide 200%: whole "Nastavení" |
| Landscape | `top-light-ru-891x411-200` | Logo, Clean, Saved, Visit, part of Library, scrollbar |
| Landscape | `end-light-ru-891x411-200` | Visit, Library, Settings whole |
| Landscape | `top-dark-cs-891x411-100` | Settings gear partly visible, scrollbar |
| Landscape | `end-dark-es-891x411-200` | "Ajustes" whole |
| E | `zorro-light-ru-9-s0` | Landscape 200%: gear in the masthead, two panes |
| E | `zorro-light-ru-5-s0` | — |
| E | `zorro-light-cs-3-s1` | — |
| Dialog | `dialog-CLEAR-LIGHT-cs-p9` | Title, O aplikaci, Ukončit, Zrušit |

**Missing cells**
- I did not open en/es dialogs, tall (p4), dark Zorro, or the 891x363 and 640x360 landscape renders. The tests assert them.
- No original exists for 320, compact, wide 200%, landscape or the dialog. That is N/A for image comparison only; the DESIGN rules still apply.
- These gaps do not block on their own. B-1 does.

## 3. Preservation map and prior findings

**Preserved (source plus host tests)**
- Typed text goes to `URL_TYPED_ENTRY` exactly, through the button, Go and Enter (`MainActivity:36-50, 204-211`).
- 65,536-unit whole-edit refusal and exact-bound admission (`:183-188`).
- Clipboard is read only in `paste()` (`:162-175`). Empty clipboard and over-long text give truthful toasts.
- Tips fold and draft survive recreation; no preference writes.
- Archive entry carries no URL. `RECEIVE_LIVE` is the only extra on the Receive entry, and there is no Home Send dialog (`:97-99`).
- Overflow:
  - shows About, Exit (`finish()`) and Cancel through `ScreenCapturePolicy.showDialog`;
  - is dismissed in `onStop` and never replayed;
  - rows act only on the current dialog.
- Czech Exit stays "Ukončit".
- Locale recreate; `ScreenCapturePolicy.attachActivity`.
- Destination routes use `REORDER_TO_FRONT`; names, tooltips and stateDescription are kept.
- Zorro tile stacking.

**Prior findings**

| Finding | Status |
|---|---|
| BL1, N-a…N-i | Still resolved. The source of those paths is unchanged, and the f3/f4 methods pass. |
| N-j (IME/Binder) | Still NOT ESTABLISHED. |
| **N2** (selected label lost) | **Resolved.** See below. |
| **N-3** (cs 411@200% labels about 8dp apart) | **Resolved.** The 12dp gap rule (`:307-314`) sends cs/es/ru at 200% to the selected-label fallback; en keeps four labels. |
| **N1** (landscape Settings) | **Resolved at host level.** See below. |

**N2 detail**
- `adaptDestinations` 315-330 has no all-icons path; the old wide "icon-only" branch is gone (`:277-283`).
- The notes show, for example, es p1 at `[96,48,48,48]` with labelled 1, and ru p5 with labelled 1.
- The test deletes the ru exemption (`:1045-1049`).
- The images confirm whole labels on one line, without shrinking.

**N1 detail**
- `scrollShortRails` (`:213-228`) wraps the rail's `RadioGroup` in a fill-viewport ScrollView.
- Where the rail fits, Settings stays pinned (`clear-light-ru-2-s0`, plus assertion `:1113-1117`).
- 891x411 at 1× and 200% scrolls, and every item is reachable by scroll or focus. Settings starts `SettingsActivity`.
- This is host focus only; not hardware D-pad or TalkBack.

**New in this review:** B-1 (blocking); N-a′, N-b′, N-c′ (non-blocking).

## 4. Scores (original columns fixed from cycle 1)

| Dimension | B orig | B cur | E orig | E cur |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 5 |
| State presentation | 4 | **3** (B-1) | 4 | 4 |
| Complete visible / reachable content | 4 | 4 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |

- **B content stays at 4, not 5.** The cs/ru fallback now matches DESIGN, but at 891x411 the lower rail items are only partly visible until the rail is scrolled. That is reachable, not fully visible.
- **N/A for image comparison:** compact, 320, wide 200%, landscape and the dialog have no original.

## 5. Findings

### Blocking

**B-1. Tapping a navigation item leaves it checked on Home.** Source-derived from framework semantics; I did not execute a reproduction.

- **Where:** `AppearanceActivity.java:166-171` sets the checked state once at bind time. Its click listener only calls `startActivity`.
- **Why it happens:** the items are `RadioButton`s (`b_part_bar_clean.xml:5-8`, `b_part_rail_clean.xml:5-10`). `CompoundButton.performClick()` calls `toggle()` before the listener, so tapping Saved (or Visit, Library, or rail Settings) checks it.
- **Phone bar:**
  - The bar is a ConstraintLayout, not a RadioGroup, so Clean stays checked as well.
  - After Back (Home is not finished; the route uses REORDER_TO_FRONT), Home shows two primary labels: "Clean" and "Saved" (`color/b_nav_label.xml:3`).
  - The pill stays on Clean, because it is baked into `b_ic_clean_n_on`.
- **Rail:** the RadioGroup unchecks Clean, so Clean's label goes grey while Saved or Settings turns primary.
- **Nothing repairs it:** neither `onResume` in either class restores the state.
- **Recreation also restores the wrong state.** On a locale `recreate()` or a rotation into the rail, `CompoundButton` restores its saved checked state after `onCreate`'s binding.
- **Contract broken:** B DESIGN :27 ("a RadioGroup, so the selected destination has a real checked state") and :231-233 (selected = pill plus primary medium label).
- **Test gap:** `clearCommandsReachTheirOriginalOwners` (`:360-368`) taps Saved, Visit and Library and then checks only that `nav_clean.isChecked()`. It never checks that the other items stay unchecked.
- **History:** it was recorded as "shared, out of scope" in `editor-opus-falsification-and-fixes.md:212` and `editor-approved-d2-amendment-handoff.md:100`.
- **Suggestion for Sonnet:**
  - Make destination items non-toggling in `bindCommands`. For example, in the click listener (and in `onResume`), re-assert `radio.setChecked(selected)` for every destination. Where the parent is a `RadioGroup`, call `group.check(selectedId)` or `clearCheck()` when no destination is selected.
  - Also call `setSaveEnabled(false)` on nav items, so restored state cannot override the binding.
  - Add a host regression that taps nav_saved, nav_browse, nav_library and rail nav_settings, then pauses and resumes. It should assert:
    - only Clean is checked and selected, and the label colours match;
    - the same after `recreate()`;
    - both the phone bar and the wide rail are covered.
  - Re-run the shared caller batches.

### Non-blocking

- **N-a′. Stale Javadoc** at `AppearanceActivity.java:239-240`: "or every destination is an icon where not even that fits one row". That path no longer exists. Fix the comment to describe the padding-drop/Flow-wrap ladder.
- **N-b′. Tight fits.**
  - At 891x411@200% the rail grows to "Сохранённое" (`top-light-ru-891x411-200`). The word ends a few px before the rail's scrollbar track. It is whole, but tight.
  - In the compact bar the label sits 1dp under the pill (`:290`). It reads acceptably in `clear-light-ru-3-s2`.
- **N-c′. ru at 130% keeps all four labels**, with gaps of at least 12dp (`bar-light-ru-p6`). I read DESIGN :283's "large text" fallback as applying when labels do not fit. Root may want this interpretation confirmed. It is not an omission.
- **Unverified (host only):**
  - real D-pad/TalkBack traversal into the scrolled rail, and the scrollbar's visibility;
  - real IME Enter/composition;
  - the real window clamp of the overflow sheet;
  - sp-drawable scaling on real fonts. In both the original and the current renders the pill renders at about 60×32dp at 200%, so the scale is consistent, but the device result is not established.