I found one blocking defect: on wide screens at 200% text, Home's Clear rail labels are cut off. Writing the report now.

---

# Home (MainActivity) and connected UI — cycle 2 independent review (Opus 5.5, medium)

## (1) Verdict: **REWORK. TARGET NOT MET.**

**What cycle 2 fixed.** It resolves every Home-owned finding from cycle 1 (B1, B2, N1–N6). Routing, clipboard and privacy behaviour are preserved. On the phone, compact and comparable profiles, no dimension scores lower than the original.

**What blocks PASS.** One defect is visible on this Activity in a required profile. In Clear at wide 200%, every rail destination label is clipped and cut off mid-word ("Settin", "Очистк", "Knihov").
- The host test does not count these as failures. It moves them into notes, so its own bar is lowered.
- The defect is in a shared component (`b_part_rail_clean` / `AppearanceActivity.compactDestination`), not Home's own code. Even so, Home cannot be accepted while it shows this.
- If root fixes the shared rail and re-runs the wide-200% matrix with the exemption removed, I would expect Home itself to need no further rework. That is NOT ESTABLISHED until it actually runs.

Nothing here says anything about device, TalkBack, IME, insets, fonts or process-death behaviour.

## (2) What I inspected, and host limits

**Evidence types**
- **Reviewer-inspected:** everything listed below, read or opened by me.
- **Root-checked:** the 13 frozen hashes (`final/frozen-hashes-after-checks.txt`, which I read but could not recompute), the baseline diff manifest (10 changed, 6 new), and the claim that SPEC is unchanged.
- **Implementer-reported:** that the run8 "before" bytes were restored, and the per-run history.

**Sources (reviewer-inspected)**
- Current `ui/MainActivity.java`, all 318 lines.
- Pre-reskin `app/src/.../MainActivity.java` and pre-reskin `main_activity.xml`: original commands are manual, address, archive, private_library, live_receive, settings, about and exit.
- The `cycle2.patch` in full, covering all 13 files.
- `PrivateLibraryActivity`: lines 44–47, 83–177, 527–554 and 602–639 (`showSendChooser`).
- `PrivateLibrarySession`: lines 48–176, i.e. the initial state OPENING/busy, then `refresh()` fills items before `finish(LIBRARY)`.
- `ScreenCapturePolicy.showDialog`.
- Both skin dialog layouts: `b_alert_dialog.xml` and `e_alert_dialog.xml`.
- `AppearanceActivity.compactDestination` (lines 212–232) and `Appearance.defaults()`, which returns CLEAR.
- Strings: `b_home_strings` in all 4 locales, plus `live_*`, `library_send_kept*`, `design_send_receive`, `address_more_actions`, `way_receive_*`, and `purl_exit` in cs.
- B DESIGN "Known limits": "English fits at 200%".
- The androidTest `PrivateLibraryDeviceTest`, lines 101–111.

**Tests (reviewer-inspected)**
- `final-home-host-test-result.xml`: 25 tests, 0 failures, 0 errors, 0 skipped.
- `run8-before-final-tests/test-result.xml`: 13 meaningful failures against the cycle-1 code:
  - missing `home_overflow`;
  - the tile launching directly;
  - a 65,537-character paste replacing the draft;
  - wide tiles not stacking;
  - missing strings.

  This confirms the new tests can tell broken code from fixed code.
- I read every new test method in the patch.
- The `violations-*.txt` files are empty.
- I inspected `notes-ru.txt` and `notes-en.txt` for the rail entries.
- I inspected `dialogs/notes.txt`, including the TALL entries.
- The assemble, lint, host-test and androidTest-compile logs all end in BUILD SUCCESSFUL. None of this is runtime evidence.

**Original images opened**
- B round6: `home__phone-font200-light`.
- E round6-light: `home__phone-light`, `send_receive__phone-light`.
- I did not re-open B tablet/compact320 or E compact/tablet. I relied on the fixed first-review original columns for those.

**Current images opened**

| Profile | Clear (B) | Zorro (E) |
|---|---|---|
| 411 @200% | `clear-light-en-5-s0`, `clear-light-ru-5-s0` | — |
| 320 @200% | — | `zorro-light-ru-1-s0` |
| Compact 320x480 @200% | `clear-light-ru-3-s2` (focused, collapsed hint), `clear-light-ru-3-s3` (scrolled, expanded) | `zorro-dark-es-3-s2` (focused) |
| Wide @200% | `clear-light-ru-7-s0`, `clear-dark-cs-7-s3` | `zorro-light-ru-7-s0`, `zorro-light-cs-7-s3` |

| Dialog | Profile | Image |
|---|---|---|
| Zorro Send-or-receive | 411 (p0) | `dialog-ZORRO-LIGHT-ru-p0` |
| Zorro Send-or-receive | Compact (p3) | `dialog-ZORRO-LIGHT-ru-p3` |
| Zorro Send-or-receive | Wide @200% (p7) | `dialog-ZORRO-DARK-es-p7` |
| Clear overflow | Compact (p3) | `dialog-CLEAR-DARK-ru-p3` |

**Not opened:** the tall (p4) and 130% (p6) renders, Clear es renders, the Zorro dark phone screen, and the English dialogs. These were checked only structurally, by the host test.

**Host limits:** I cannot establish any of the following from the host:
- a real window clamp for dialogs;
- the IME (soft-keyboard newline commit, composition behaviour against the input filter);
- real hint animation timing;
- TalkBack, focus rings, insets or the status band;
- real fonts;
- the Library's real native storage admission;
- process death.

## (3) App and design preservation

**Preserved (source-derived)**
- **Locale and secure window:** locale base context, `ScreenCapturePolicy.attachActivity`, and language-change `recreate()` are unchanged. Both new dialogs go through `ScreenCapturePolicy.showDialog`.
- **Typed text:**
  - Only `URL_TYPED_ENTRY` is sent, carrying the exact text, never `URL_TO_PROCESS` (asserted).
  - The 65,536-character bound refuses the whole edit and never truncates.
  - Exactly 65,536 characters are admitted unchanged.
  - Replacement edits and selection-replace edits are refused with the old text kept, and a toast says so.
  - The saved-state Parcel stays under 400 KB (asserted).
  - No SPEC clause bounds Home input, so this is a technical bound rather than a reduced capability. Ordinary shares into the editor stay unbounded, as before.
- **Clipboard:** it is read only inside `paste()`. An empty or URI-only clip gives a localized toast and keeps the draft. Nothing reads the clipboard on create, resume or restore. There are no template or sample payloads.
- **Persistence:** none.
- **Commands:**
  - Every original command is reachable in both skins.
  - In Clear, About and Exit are now in the overflow, and Exit is `finish()`, matching the original.
- **Dialogs:**
  - Both are dismissed in `onStop` and never replayed.
  - A row only acts if its dialog is still the current, showing dialog and the Activity is safe.
  - Theming is per skin, confirmed in both modes by the images.

**Send entry into the Library**
- `SEND_KEPT` is navigation only.
- It is honoured only on a fresh launch (`state==null`), and only when the session is idle and in LIBRARY. It then opens the existing `showSendChooser()`.
- That chooser has its own guards. A chosen row runs `session.open(item)`, and Send stays behind the reviewed screen's raw-readiness check and confirmation.
- Nothing is selected, reviewed or sent from Home. Items are loaded before the first idle LIBRARY render.

**Prior findings**

| Finding | Status | Evidence |
|---|---|---|
| B1 | Resolved | Truthful two-row choice; Receive is the unchanged `RECEIVE_LIVE`. See N-b for a caveat. |
| B2 | Resolved | `hintMaxLines` removed and the label shortened. `clear-light-ru-5-s0` shows a normal gap. The compact focused render shows the collapsed label in the outline cutout above the caret. |
| N1 | Resolved | Overflow with About, Exit and Cancel. |
| N2 | Resolved at host level | The test now checks the settled expansion fraction, line count, `currentBounds` and that the label sits above the caret. Real animation is still unverified. |
| N3 | Resolved | Title and button differ in all 4 locales (asserted). |
| N4 | Resolved | cs "Ukončit". This is a shared string, so Settings changes too; canonical composition must keep it. |
| N5 | Resolved | See "Typed text" above. |
| N6 | Mostly resolved | All scrolling panes are checked, a wide @200% profile exists, and revealed-field states exist. The rail exemption weakens it (BL1). |

**New regressions:** BL1 is new evidence rather than a new Home regression. The wide @200% profile did not exist in cycle 1.

## (4) Score matrix, original → current (1–5)

The original columns are fixed from the first review. Current scores use only comparable profiles: phone, 200%, compact and tablet.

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

**Not available for comparison (N/A):**
- Wide @200% and compact 320x480 @200% have no original. At wide @200%, B has a blocking defect (BL1).
- The Home choice and overflow dialogs have no original screen.

**Notes on specific scores**
- **B content:** I kept 4 with the same 411@200% bottom bar the first review accepted. The current bar shows only the selected label; see N-h.
- **E state presentation:** 4. The focused field floats "https://" into the cutout as a label. This was already the case in cycle 1, so it is not a regression.

## (5) Findings

### Blocking

**BL1. Shared Clear rail at wide @200% clips and breaks every destination label on Home.**
- **Where:**
  - `b_part_rail_clean`, through `AppearanceActivity.java:215-218`. The wide branch only reduces padding.
  - The test exempts it at `ActualHomeHostTest` (patch lines 612–615, the `sharedRail` rule sending these violations to notes).
- **Seen in:**
  - Images `clear-light-ru-7-s0` ("Очистк / Сохран / Перейт / Библи / Настр") and `clear-dark-cs-7-s3` ("Uložen / Navštív / Knihov / Nastav").
  - `notes-ru.txt:229-238`: "glyphs clipped vertically (257 > 199)" and mid-word breaks.
  - `notes-en.txt:217`: "Settings" clipped.
- **Rule broken:** full glyphs, with no clipping or mid-word breaks. B DESIGN requires labels to fit, or a documented selected-label fallback.
- **Consequence:** at a wide 200% configuration, the primary navigation on Home shows truncated names in every locale.
- **Evidence type:** host-render evidence. The test files the clipping as notes, not failures, so its pass does not cover it.
- **Fix:** in shared code, apply the existing phone large-text fallback to the wide rail. That means icon plus selected-only label, with the content description and tooltip carrying the full name. Alternatives are a wider rail or 2-line labels that break between words.
  - Then remove the test exemption and re-verify every Clear rail screen.
  - Root owns this decision because it touches already-accepted units.

### Non-blocking and unverified risks

- **N-a. The tall dialog's Cancel is not "pinned", contrary to the handoff.**
  - Both skin dialog layouts wrap the whole sheet in a ScrollView (`e_alert_dialog.xml:4`, `b_alert_dialog.xml:4`). The buttons sit inside it (lines 25–28).
  - Home's own ScrollView (`MainActivity.java:163`) is therefore nested and measured unbounded. Notes show "decor 960, scrollport 1266 = content".
  - In `dialog-ZORRO-LIGHT-ru-p3` the sheet is cut off mid-caption with no Receive row or Cancel visible.
  - On a device, Cancel should still be reachable by scrolling the outer sheet (source-derived, standard behaviour of the window height limit). The host does not establish this.
  - **Fix:** assert that the outer ScrollView's scroll range reaches Cancel's bottom, or measure with a clamped decor. Consider dropping the inner ScrollView. Correct the handoff text.
- **N-b. The B1 premise overlooked an existing Send/Receive choice.**
  - The Zorro Library live pre-start screen already has the design's joined Send|Receive control (`PrivateLibraryActivity.java:537-548`). The cycle-1 `RECEIVE_LIVE` entry reached it.
  - The new Home dialog is truthful and grants no new authority. But it adds a step that is not in the E `send_receive` composition, and the Receive path now presents the choice twice.
  - Acceptable as is. Root may keep it, or revert to a direct entry relying on the segmented control.
- **N-c. `sendEntry` can fire late.**
  - It persists until the first idle LIBRARY render (`PrivateLibraryActivity.java:176`). If the first idle state is not LIBRARY, the chooser can pop up later, for example on returning from a review.
  - It is also lost if the Activity is recreated before first idle.
  - `receiveEntry` has the same pattern.
  - **Fix:** clear both flags at the first non-busy render regardless of state.
- **N-d. Dialog rows are indented more than the title and Cancel.**
  - Rows add 24 dp horizontal padding (`MainActivity.java:151`) inside the dialog's own 24 or 20 dp panel padding. They start at 48 or 44 dp, while the title and Cancel start at 24 or 20 dp.
  - Seen in `dialog-ZORRO-LIGHT-ru-p0` and `dialog-CLEAR-DARK-ru-p3`.
  - **Fix:** remove the horizontal row padding, or inset the ripple instead.
- **N-e. Copy inconsistencies.**
  - The new es strings use the formal *usted* ("Elija", "Escriba", "Su texto"), while Home uses the informal *tú* ("tocas", "Pega o escribe").
  - "biblioteca / библиотеке / knihovně" are lower-case, while Home's `way_receive_d` capitalises the destination name.
- **N-f. An existing device test will fail on the default skin (compile-only evidence).**
  - `PrivateLibraryDeviceTest.java:105` requires `R.id.private_library`, which exists only in Zorro. The default skin is CLEAR (`Appearance.java:7`).
  - This was carried from cycle 1. It must be made skin-aware (Clear's entry is `nav_library`) before integration.
- **N-g.** `bottomObstruction` in the test always returns 0, although its comment says it measures something. It is a dead stub and should be removed or implemented.
- **N-h. Shared bottom bar at 411@200% in English.** It shows only the selected label. The original font200 render shows all four labels, and B DESIGN says English fits at 200%. This is shared code, carried from cycle 1 and accepted by the first review, so I did not lower the score. Root should route it to the shared owner.
- **N-i. Shared Czech Exit string.** The cs `purl_exit` change also changes Settings. The canonical composition must keep this translation.
- **N-j. Unverified input risks.**
  - How a soft keyboard commits a newline, and how the refusal filter behaves during IME composition (it may show repeated toasts).
  - The real Binder and TransactionTooLarge margin across the whole task, with about 131 KB of typed-text extra and the saved state.
  - The ARCHITECTURE note is documentation, not a SPEC change.

**TARGET NOT MET.** Device, IME and TalkBack behaviour, and real dialog window clamping, are NOT ESTABLISHED.