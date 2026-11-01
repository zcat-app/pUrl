# Home (MainActivity) and connected UI: cycle 5 review (Opus 5.5, medium)

## 1. Verdict: **REWORK**

- **Clear (B): TARGET NOT MET.**
  - **B-1 is resolved at host level.** I checked it against a real framework reproduction, not a `setChecked`-only assertion.
  - **New blocking finding T-1.** I found it in the implementer's own executed host renders: Home's own text breaks inside words in Clear at 640x360 landscape, 200%.
    - es: the display heading reads "antes de co / mpartirlos" and the tips row reads "Compa / rtir con pURL".
    - ru: the tips row reads "Подели…".
  - This breaks B DESIGN:259-263, which says only an over-long onion/b32 label may break inside a token. The cause existed before this cycle (these images are byte-identical to cycle 4), but that does not excuse it.
- **Zorro (E): TARGET MET for the profiles that were rendered, at host level only.**
  - Nothing in E changed and nothing in E regressed.
  - E at 640x360 @200% was never rendered, so that cell is NOT ESTABLISHED.
- **Host limits.** All evidence is Robolectric: host renders, JUnit XML and source.
  - Nothing establishes device behaviour, IME composition, TalkBack speech, real insets or fonts, hardware D-pad, real task stack, process death or native/provider behaviour.
  - Assembly, lint and Android-test compilation are not runtime proof.

## 2. What I inspected

**Root-checked (not recomputed by me):**
- 17 guarded input hashes.
- 16 changed or new `app/src` files against `home-baseline-manifest`, with none deleted.
- SPEC unchanged at `7ec1abf4…`.
- 87 unique methods with 0 failures; exec exit 0.

**Evidence I inspected myself:**
- `final/summary.txt`: f1-f15, ending in ALLDONE.
- `final/xml-f15-nav-selection`: 6/6 pass.
- `run5-before-cycle4-source-corrected-test` XML: 6/6 fail, with the real `performClick` counterexamples:
  - "en bar p0 after tap nav_saved: nav_saved (shown) checked expected:<false> but was:<true>"
  - the same in cs p5, es p3 and ru p1
  - "Saved rail after tap nav_clean: nav_clean (shown) checked … true"
  - "nav_saved must not be checked after tapping nav_saved" (the no-selection case)
- That run3 was superseded, and run5's before-source identity, are implementer claims only.

**Sources I read in full:**
- `AppearanceActivity.java` (390 lines) and `MainActivity.java` (291 lines).
- The original `app/src/.../MainActivity.java`.
- `layout/main_activity.xml`, plus the id inventory of `layout-w600dp/main_activity.xml`.
- `b_part_rail_clean.xml` and `b_part_bar_clean.xml`.
- `AddressBookDetailActivity.markSavedDestination` (lines 609-622).
- I grepped every `b_part_*` include and nav id.
- `ActualNavigationSelectionHostTest` in full (196 lines), and the `ActualHomeHostTest` landscape harness (lines 1237-1247).
- `VisitActivity:32`, the Archive entry with no URL.
- B DESIGN lines 240-329.
- `home-04-opus.md`, `home-05-sonnet.md` and `home-01-opus.md`, all in full.

**Images opened:**

| Kind | Image | Notes |
|---|---|---|
| B original | `round-6/home__phone-font200-light` | |
| B original | `round-6/home__tablet-light` | |
| E original | `round-6-light/home__phone-font200-light` | |
| B 411@200% | `clear-light-en-5-s0` | Four labels; matches the original |
| B wide@200% | `clear-dark-cs-7-s2` | Whole labels, Settings pinned |
| B compact | `clear-light-ru-3-s2` | Focused "Ссылка" hint drawn in the cutout; "Очистка" whole |
| B nav strip | `nav/bar-light-ru-p1` (320@200%) | Each selection shows one pill and one primary label, all whole |
| B 891x411@200% | `clear-light-ru-9-s0`, `clear-light-es-9-s0` | Whole words |
| B landscape | `end-dark-ru-891x363-200` | Settings reachable |
| **B landscape** | **`top-light-ru-640x360-200`, `end-light-ru-640x360-200`, `top-light-es-640x360-200`, `top-dark-cs-640x360-200`, `top-light-en-640x360-200`** | **T-1: splits in es and ru; cs and en are whole in the visible part** |
| Dialog | `dialog-CLEAR-DARK-es-p3` | Compact dark es: "Más acciones", "Acerca de", "Salir", "Cancelar" all whole |
| E 411@200% | `zorro-dark-es-5-s0` | Masthead, Clean card, two-line "Revisar portapapeles" whole, stacked tool tiles |

**Missing cells:**
- 640x360 @200% renders show only the top of the window. Lower Home content there was never rendered: NOT ESTABLISHED.
- E 640x360 and 891x363 were never rendered.
- I did not reopen cs/ru dialogs, tall p4, or 130% Home renders this cycle. Cycle 4 opened some, and every image is byte-identical (implementer claim).
- No original exists for compact, 320, wide 200%, landscape or the dialog. That makes image comparison N/A, but DESIGN rules still apply.

## 3. Preservation map and findings

**Original app features, all preserved (source-checked):**

| Original command | Current |
|---|---|
| `manual` | `URL_TYPED_ENTRY` with exact text via button, IME Go and Enter (`MainActivity:36-50, 204-211`) |
| `address` | Saved destination (and E tile) |
| `archive` | E tile; Visit `WebActivity` with no URL in B |
| `live_receive` | `RECEIVE_LIVE` only |
| `private_library` | Library |
| `settings` | Header, rail or tile |
| `about` / `exit` | Overflow, `finish()`, `ScreenCapturePolicy.showDialog`, dismissed `onStop`, never replayed (`:102-159`) |

Also preserved:
- Locale `attachBaseContext` and language recreate in `onResume`.
- `ScreenCapturePolicy.attachActivity`.
- 65,536 UTF-16 whole-edit refusal (`:183-188`).
- Explicit-Paste-only clipboard with truthful toasts (`:162-175`).
- Tips fold through saved state; no preference writes.

**Original design features preserved:**
- Logo marks, B rail and bar, pill-in-icon selected state, tips card and receive chevron row.
- E masthead and serif titles.
- Headings via `accessibilityHeading`.
- Nav names, tooltips and stateDescription.
- 48dp targets.

**Prior findings:**

| Finding | Status |
|---|---|
| **B-1** | **Resolved (host).** Details below. |
| N-a′ | Resolved. The `adaptDestinations` Javadoc (`:269-282`) now describes the selected-label fallback, then the padding drop and Flow wrap. A residual stale comment remains in `b_part_bar_clean.xml:3` (see N-1). |
| N-b′, N-c′ | Unchanged and non-blocking. Resting images are identical to cycle 4. |
| N2 / N-3 / N1 (cs/ru selected label, 12dp gap, landscape reach) | Kept. `nav/bar-light-ru-p1` and `end-dark-ru-891x363-200` show it, and the f3 methods pass. |
| N-j (IME/Binder) | Still NOT ESTABLISHED. |

**B-1 details:**
- **The hold.** `holdNavigationSelection` (`:200-215`) runs inside both click owners before `startActivity` (`:174`, `:182`), and in `onResume` (`:80`).
  - In a RadioGroup it calls `check(selectedId)`. When nothing is selected it calls `clearCheck`, so nothing is forced to Clean.
  - On the phone bar's standalone buttons it sets `setChecked(isSelected())`.
  - `CompoundButton.performClick` toggles, then the listener immediately reasserts, so the wrong state never survives to a draw.
  - `setSaveEnabled(false)` on every nav item (`:172`, `:180`) stops a restored state from overriding the binding.
- **Settings.** `nav_settings` takes the layout's checked state (`:179`). That is correct for `b_part_rail_settings:33` (checked=true) and for every other rail (false).
- **Shared callers.** The Saved editor re-marks its own destination after binding (`AddressBookDetailActivity:613-618`); the hold respects that because it reads SELECTED.
- **What the test checks.** It asserts every copy, shown and hidden: checked, selected, stateDescription, label colour (`b_primary` vs `b_on_surface_variant`), icon instance, the group's own record, exactly one checked shown item, component and flags (REORDER_TO_FRONT; Settings 0), and no self-launch. It does this after taps, pause/resume, stop/start, and two recreates.
- **Limits.** Home's rail before-fail and the recreate-only half were not isolated, as the implementer honestly states. The Saved rail counterexample proves the same RadioGroup path.

**New finding: T-1 (blocking).** See section 5.

## 4. Scores (original columns fixed from cycle 1)

| Dimension | B orig | B cur | E orig | E cur |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | **4** (T-1: mid-word splits at 640x360@200% es/ru) | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons / illustration | 5 | 5 | 5 | 5 |
| State presentation | 4 | 4 (B-1 resolved) | 4 | 4 |
| Complete visible / reachable content | 4 | 4 | 5 | 5 |
| 48dp named targets | 5 | 5 | 5 | 5 |

- No original exists for landscape. The 4 for B typography comes from the normative line-break rule, not from an image comparison.
- E at 640x360 @200% has no score: it was never rendered.

## 5. Findings

### Blocking

**T-1. Clear Home breaks words in the middle at 640x360 landscape, 200%.** These are executed host renders that I opened; the cause below is derived from source.

- **Images:**
  - `landscape/top-light-es-640x360-200.png`: the display heading wraps "antes de co" / "mpartirlos", and the tips row title wraps "Compa" / "rtir con".
  - `top-light-ru-640x360-200.png` and `end-light-ru-640x360-200.png`: the tips row title shows "Подели" at the card edge, so "Поделиться" is split or clipped.
  - en and cs keep whole words in the visible part. At 891x411@200% es and ru are whole (`clear-light-es-9-s0`, `clear-light-ru-9-s0`).
- **Where:**
  - `layout-w600dp/main_activity.xml` keeps the two-pane layout at any width of 600dp or more.
  - At 200% the rail grows to the widest label (`AppearanceActivity:309-319`, up to 30% of the screen, so about 165-190dp at 640dp).
  - That leaves each pane about 200dp wide. The tips row gets about 100dp of text width after the card padding and the 56dp icon column, which is less than "Поделиться" or "Compartir" at 200%.
- **Rule:**
  - B DESIGN:259-263: "A single label longer than the line (onion and b32 labels) is the only case that still breaks inside a token."
  - B DESIGN:256: "Reflow: all heights wrap".
- **Scope:** the implementer's own harness (`ActualHomeHostTest:1238`) names 640x360 "a small phone" and requires it for rail reachability. It is a real Home window, but only the rail was asserted there, never the content.
- **Suggestions for Sonnet:**
  - At small wide windows with large text (for example a content width under about 2×280dp, or `fontScale ≥ 1.3` with a width under about 840dp), place the two panes in one column inside the existing scroller. Use the same views and ids, so the tips card follows the field card.
  - Alternatively, keep the rail at its 96dp with the selected-label fallback for those windows.
  - Add a host assertion that no visible Home TextView line ends inside a word. For each layout line, check that `getLineEnd` falls on whitespace or the end of the text. Run it for all four locales at 640x360, 891x363 and 891x411, at 1× and 2×, and render complete scrolled content, not only the top.
  - Render E at 640x360 @200% as well.

### Non-blocking

- **N-1. Stale layout comment.** `b_part_bar_clean.xml:3` says "at large text the Flow wraps to extra rows so every destination keeps its full label". The runtime behaviour is now the selected-label fallback. Check the other `b_part_bar_*` comments too.
- **N-2. The no-selection test is synthetic.** It manufactures the state with `setSelected(false)` and `clearCheck` on Home. I found no production Clear screen with a nav part and no own destination, so this is acceptable as logic coverage.
- **N-3. Brief toggle announcement (unverified).** A tap toggles the radio, then the hold reverts it in the same call. TalkBack may briefly announce a checked-state change; no device evidence exists.
- **Unverified (host only):** real D-pad/TalkBack traversal through the scrolled rail, IME Enter/composition, the real overflow window clamp, real font metrics for the sp drawables, real task-stack REORDER_TO_FRONT, and process death.

**Restated:** REWORK. B-1 is fixed with real before-fail and after-pass evidence. One Clear typography defect remains in Home's own content at 640x360 @200%, against B DESIGN's line-break rule. The extra review cycle has been used and no sixth cycle is authorized, so root asks the human whether to park or extend.
