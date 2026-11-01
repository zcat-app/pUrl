I'm giving Home (MainActivity) and its connected UI a **PASS**: no blocking finding. The target is met at host level only, and I flag one landscape-phone risk on the shared rail that was never rendered.

# Home (MainActivity) and connected UI: cycle 3 independent review (Opus 5.5, medium, final cycle)

## (1) Verdict: PASS. TARGET MET (host level only). Device-level behaviour NOT ESTABLISHED.

- Cycle 3 resolves BL1 and N-a through N-i on the current source, tests and renders.
- No comparable dimension is lower than its fixed original score.
- Every original Home command and its intent contract is preserved in both skins.
- I found no blocking defect and no unapproved product choice.
- **One risk is not a waiver and needs routing (see N-1):** on a landscape phone, the shared Clear rail very likely clips Settings. I worked this out from source; it was not rendered. Landscape phone is not one of the required profiles and has no design original. The cause is in the accepted shared rail layout and was not introduced by Home.
- **Not established by this review:** real device, IME, TalkBack, insets, fonts, OS dialog window clamping, native or provider behaviour, process death.

## (2) What I inspected, and host limits

**Evidence types**
- **Root-checked:** 16 input hashes, the 15 changed or new `app/src` files with 0 deleted, and SPEC unchanged. I confirmed `home-cycle3-diff-from-baseline.json` lists 11 changed plus 4 new `app/src` files and 0 deleted. I did not recompute any hashes.
- **Reviewer-inspected:** everything listed below.
- **Implementer-reported only:**
  - the history of runs 1–8;
  - the deleted intermediate folder (I did not see it);
  - that `assembleDebug` and `lint` reused up-to-date outputs;
  - the shutdown of the idle CLI.

**Sources (reviewer-inspected)**
- Current `ui/MainActivity.java`, all 291 lines.
- Current `ui/AppearanceActivity.java`, all 303 lines, including `adaptDestinations`, `iconOnly` and `bindCommands`.
- `PrivateLibraryActivity.java` lines 80–179 and 527–556:
  - line 83: `receiveEntry` is set only on a fresh launch;
  - line 171: it is consumed at the first non-busy render;
  - line 538: the Send segment runs `leaveLive()`, then `showSendChooser()`.
- Pre-reskin originals in the read-only `app/src`:
  - `MainActivity.java`, which has 8 commands: manual, address, archive, `live_receive` with `RECEIVE_LIVE`, `private_library`, settings, about, and exit as `finish()`;
  - `main_activity.xml` lines 1–70 (fixed buttons anchored to the bottom);
  - `PrivateLibraryActivity` line 158 (the original rule: consume only at the first idle LIBRARY render).
- Layouts:
  - `layout/main_activity.xml` and `layout-w600dp/main_activity.xml`;
  - `layout/e_main_activity.xml`;
  - `b_part_rail_clean.xml` and `b_part_bar_clean.xml`;
  - `B.NavItem` (`b_styles.xml:304-322`);
  - the `b_ic_*_n` drawables (56sp×32sp);
  - `b_integers` with its w600dp variant.
- Strings: `home_about`, `home_too_long`, `home_clip_empty`, `way_receive_d`, `design_send_receive` in all 4 locales. I also scanned the es formal register; there are no hits.
- `ARCHITECTURE.md:1257-1265`.
- B `DESIGN.md:44-45`, `:257`, `:283-285`.
- SPEC: searched for orientation and landscape; there is no landscape contract.
- `PrivateLibraryDeviceTest.java:101-119`.
- lint entry 1627 (`design_send_receive` reported unused). It is a false positive: the string is used at `e_main_activity.xml:53`, but that layout is only selected at runtime through `getIdentifier`.

**Tests (reviewer-inspected)**
- I read all of `ActualHomeHostTest.java` (1,137 lines) and `ActualHomeLibraryEntryHostTest.java`.
- Final-v3 XML, per batch:

| Batch | Suite | Result |
|---|---|---|
| f1 | `ActualHomeHostTest` | 2/2 |
| f2 | `ActualHomeHostTest` | 2/2 |
| f3 | `ActualHomeHostTest` | 27/27 |
| f4 | `ActualHomeLibraryEntryHostTest` | 3/3 |
| f5 | `ActualCoreScreensHostTest` | 1/1 |
| f6 | `AppearanceSettingsHostTest` | 2/2 |
| f7 | `AppearanceChromeHostTest` | 1/1 |
| f8 | `ActualSavedPopulatedHostTest` | 10/10 |

  That is 48 methods with 0 failures, errors or skips. `summary.txt` shows every step exiting 0, ending in ALLDONE.
- Dialog `notes.txt`: 48 entries. Each has scroll range 0 at natural size, and the largest is ru p1/p3 at 669 px within a 960 px screen.
- **What the tests actually check:**
  - `visit()` now sends every clipping, ellipsis and mid-word break, rail included, to violations (line 245). There is no `sharedRail` exemption.
  - `navigation()` checks, for every profile:
    - measured whole labels, each on one line, with no vertical clipping;
    - 48 dp targets;
    - names and tooltips;
    - state descriptions;
    - routes with REORDER_TO_FRONT;
    - English keeps all labels at 411 dp/200% and at wide 200%;
    - the rail stays within 30% of the screen and is at least 96 dp wide.
  - The short-window dialog test clamps the real sheet `ScrollView` to 70% of its height, asserts a scroll range greater than 0, and scrolls the title, both rows and Cancel fully into view.
  - `bottomObstruction` is real now: it measures the overlap between the bars and the panes.
- None of this is runtime evidence. The Library harness sets synthetic presentation state; it does not exercise native, storage or transfer behaviour.

**Original images opened:** B round6 `home__phone-font200-light`; E round6-light `home__phone-font200-light`. For the other originals I relied on the fixed first-review columns.

**Current images opened (final-v3)**

| Profile | Clear (B) | Zorro (E) |
|---|---|---|
| 411 @200% | `clear-light-en-5-s0` (all 4 labels), `clear-dark-cs-5-s3` (all 4 labels, tight), `clear-light-ru-5-s2` (selected label only, collapsed hint "Ссылка" in the outline cutout) | `zorro-light-ru-5-s0` |
| 320 @200% | `clear-light-ru-1-s0` (all named icons) | — |
| Compact 320x480 @200% | `clear-light-ru-3-s2` (focused, collapsed hint), `clear-light-es-3-s3` (expanded hint "Enlace", selected label "Limpiar") | `zorro-light-cs-3-s1` (long link) |
| Wide @200% | `clear-light-ru-7-s0`, `clear-dark-cs-7-s2`, `clear-dark-es-7-s3` (whole rail labels) | `zorro-dark-ru-7-s0` |

| Dialog | Profile | Image |
|---|---|---|
| Clear overflow | Compact (p3) | `dialog-CLEAR-LIGHT-ru-p3` |
| Clear overflow | Wide @200% (p7) | `dialog-CLEAR-DARK-es-p7` |

**Not opened:** the tall (p4) and 130% (p6) renders, wide 1× (p2), the English dialogs and most dark renders. They were checked only structurally by the tests. No landscape-phone profile exists anywhere in the matrix.

**Host limits:** I cannot establish:
- a real dialog window clamp;
- IME newline or composition behaviour;
- real hint animation;
- TalkBack, focus or insets;
- real fonts;
- process death;
- native Library admission;
- the Binder or TransactionTooLarge margin.

## (3) App and design preservation; status of prior findings

**Preserved (source-derived, plus host tests where listed)**
- **Window and lifecycle:** locale base context, `ScreenCapturePolicy.attachActivity`, and the overflow shown through `ScreenCapturePolicy.showDialog`. The overflow is dismissed in `onStop` and never replayed. A row acts only if its dialog is the current, showing dialog and the Activity is safe.
- **Commands and intents:**
  - Exit is `finish()`; About opens `AboutActivity`; language change triggers `recreate()`.
  - The archive entry carries no URL.
  - The address book and Settings use their original targets.
- **Receive entry:** Clear's way row and Zorro's tile each send exactly `RECEIVE_LIVE`. The Zorro test checks it is the only extra.
- **Typed text:**
  - Sent as the exact `URL_TYPED_ENTRY`, never `URL_TO_PROCESS`.
  - Edits that would exceed 65,536 units are refused whole, with the old text and selection kept.
  - Exactly 65,536 units are admitted.
  - The saved-state Parcel stays under 400 KB.
- **Clipboard:** read only inside `paste()` (lines 162–175). Nothing reads it on create, resume or restore. No template or sample payload ships.
- **No preference writes; draft and tips fold survive recreation.**

**Prior findings**

| Finding | Status | Evidence |
|---|---|---|
| **BL1** | **Resolved** on Home's wide 900x700 profile | `AppearanceActivity.java:248-258` grows the rail to the widest measured label plus 2 dp, capped at 30%. The rail column (`b_part_rail_clean.xml:2`) has no side padding, so labels get exactly their measured width. Images show whole "Сохранённое", "Navštívit", "Guardados" and "Nastavení" at wide 200%. The tests assert it. |
| N-a | Resolved at host level | One scroller (`MainActivity.java:114-139`; the test counts exactly 1). The correct sheet `ScrollView` was clamped with a real range, and every target was reachable. The handoff text is corrected. No OS window clamp is established. |
| N-b | Resolved | The Library Send segment callback at `PrivateLibraryActivity.java:538` is guarded by `liveReceive && !liveRunning`, then `leaveLive()`, then `showSendChooser()` only when in LIBRARY. Nothing is selected, reviewed, granted or sent. Home's dialog, `SEND_KEPT` and `sendEntry` are gone (tests assert this). |
| N-c | Resolved | `:171` consumes at the first non-busy render whatever the state, and opens live only for LIBRARY. Fresh launch only (`:83`). Host test: the flag is consumed by UNAVAILABLE and a later LIBRARY render does not start Receive. No replay after recreation. |
| N-d | Resolved | Row text starts with the title in both dialog images; the test checks within 1 px. |
| N-e | Resolved | es uses tú throughout; destination capitalised; ru About is "О pURL". |
| N-f | Resolved, compiled only | `libraryEntry()` is skin-aware and picks the shown instance. |
| N-g | Resolved | `bottomObstruction` is a real measurement. |
| N-h | Resolved | `clear-light-en-5-s0` shows all four labels. |
| N-i | Preserved | cs "Ukončit" is asserted. Root must keep it when composing. |
| N-j | Open | Still NOT ESTABLISHED: IME and Binder behaviour. |

**New regressions:** none in the required profiles. See N-1 to N-3.

## (4) Score matrix, original → current (1–5)

The original columns are fixed from the first review. Current scores use comparable profiles only: phone, phone 200%, tablet and wide.

| Dimension | B orig | B cur | E orig | E cur |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 |
| State presentation | 4 | 4 | 4 | 4 |
| Complete visible / reachable content | 4 | 4 | 5 | 5 |
| 48 dp named targets | 5 | 5 | 5 | 5 |

**Not available for comparison (N/A)**
- Compact 320x480 @200%, 320 @200% and wide @200% have no original.
- The overflow dialog has no original.
- Landscape phone has no original and was not rendered.

**Notes on specific scores**
- **B content:** I kept 4 rather than raising it, because of the ru 320@200% named-icon row (N-2), even though English 411@200% now matches the original.
- **E state:** 4, unchanged. The floating "https://" label in the cutout (`zorro-light-cs-3-s1`) was carried from cycle 1.

## (5) Findings

### Blocking
None.

### Non-blocking and unverified risks

**N-1. Landscape phone: the shared Clear rail very likely clips Settings.** Source-derived; not rendered or reproduced.
- **Where:**
  - `b_part_rail_clean.xml:2-11`: the RadioGroup has height 0 and weight 1, and nothing scrolls.
  - `B.NavItem` sets a 72 dp minimum height.
  - The w600dp Home hides `design_settings` (`b_vis_phone`).
  - The overflow holds only About and Exit.
- **Arithmetic at 1×:**
  - The rail needs about 16 + 56 + 5×72 + 16 ≈ 448 dp.
  - A phone in landscape (for example 891×411) has about 411 dp minus the status and navigation insets, roughly 360–390 dp.
  - Settings would start at about 360 dp, below the RadioGroup's bottom. It would be clipped or a sliver only, and the bottom of Library would be cut too.
  - At 200% it is worse.
- **Consequence:** in Clear, Home's only Settings entry is not reachable until the phone is rotated to portrait. The same rail is used on the other Clear screens.
- **Contract:**
  - The manifest does not lock orientation.
  - Neither SPEC nor the B design defines landscape phones.
  - The required matrix's "wide" profile is 900x700, where the rail fits.
  - The original pre-reskin Home kept its buttons in a fixed block anchored to the bottom, so Settings was likely visible, though the original's landscape behaviour was never established either.
- **Why it does not block this unit:** it is outside the required profiles, pre-existing in the accepted, guarded shared layout, and cycle 3 does not make it worse.
- **Action:** route it to the shared rail owner before integration. Render 891x411 at 1× and 200% for every Clear screen, and make the rail's item column scrollable (or give Home's overflow a Settings row when wide). If root counts landscape phone as required, this becomes blocking and the unit must be parked or extended.

**N-2. ru 320 @200%: the selected label is lost.** Measured and asserted.
- `AppearanceActivity.java:277-288` together with the 56sp icon drawables means 69 dp icon cells. "Очистка" does not fit, so every destination becomes a named icon.
- B `DESIGN.md:283-284` says cs and ru must keep the selected item's label. Here only the pill and the `stateDescription` mark the current section.
- A blank band remains under the icons (`clear-light-ru-1-s0`, `clear-light-ru-3-s2`), costing about 30 dp in the 480 dp compact profile. This is caused by line 268, which sets the item's minimum height to include the label line.
- No original exists for this profile.
- **Suggestions:**
  - for icon-only cells, use 48 dp target cells with the icon drawn from its 24 dp glyph;
  - or let the selected label sit on a second line;
  - and drop the label-line minimum height when no item keeps a label.

**N-3. cs 411 @200%: all four labels fit, with only about 8 dp between them** (`clear-dark-cs-5-s3`, where the labels read almost as one run). This is measured and truthful, and more informative than the design's fallback to the selected label only. It is a readability nit; a minimum inter-label gap (say 16 dp) before keeping every label would help.

**N-4. Rows in the overflow dialog are plain text, with no icons or affordance** (`dialog-CLEAR-LIGHT-ru-p3`). They are acceptable as named 56 dp ripple targets. This is cosmetic only.

**N-5. Unverified (N-j, unchanged).** All NOT ESTABLISHED:
- how the soft IME commits Enter as Go;
- how the refusal filter behaves during composition, which may produce repeated toasts;
- the real Binder margin;
- the real OS clamp of dialog windows.

**TARGET MET** for Home and its connected UI at host level, in the required profiles. Device, IME, TalkBack and native behaviour, and the landscape-phone rail (N-1), are NOT ESTABLISHED.