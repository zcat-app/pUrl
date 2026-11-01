## (1) Verdict: **REWORK** for MainActivity and its connected UI, Clear (B) and Zorro (E). TARGET NOT MET.

Routing, intents, clipboard handling and privacy behaviour are preserved, and most of the presentation is faithful. Two things block PASS:
- One Zorro command label promises more than the command does (B1 below).
- One comparable dimension scored lower than the original: Clear spacing at 200% in Czech and Russian.

Several required coverage cells are also missing. No device, TalkBack, IME, insets or runtime claim follows from any of this.

## (2) What I inspected, and host limits

**Evidence types**
- **Reviewer-inspected:** what I read or opened myself.
- **Root-checked / implementer-reported:** claims I could not re-execute.

**Sources (reviewer-inspected)**
- Current `ui/MainActivity.java` (all 175 lines) and the pre-reskin `app/src/.../MainActivity.java`.
- `AppearanceActivity.java`: bindCommands, compactDestination, the inset band and session pinning.
- `PurlActivity.java` initialUrl (lines 205-209, 441), which distinguishes typed text from an external share.
- The `CleaningSession(String)` constructor.
- `PrivateLibraryActivity` RECEIVE_LIVE (lines 44, 83, 170) and `PrivateLibrarySession.openLive` (lines 459-467).
- `SettingsActivity` lines 56-58: About, and Exit as `finishAffinity()`.
- Layouts: `layout/` and `layout-w600dp/` versions of `main_activity.xml` and `e_main_activity.xml`, plus the pre-reskin `main_activity.xml`.
- Strings: `b_home_strings` in all 4 locales, the `design_*`, `appearance_*`, `cd_show_tips` and `saved_links_title` strings, and `purl_exit` in cs (current and baseline).
- Docs: P-054 ticket, `compatibility.md` §2-3, B DESIGN (capability map, Known limits) and E DESIGN (Home, Exit, Send or receive).

**Tests (reviewer-inspected)**
- I read all 14 methods of `ActualHomeHostTest`.
- `run4-after-test-result.xml`: 14 tests, 0 failures, 0 errors, 0 skipped. stderr contains only Robolectric "Invalid ID" noise.
- I confirmed BUILD SUCCESSFUL in the run4, run5 (assemble) and run6 (lint) logs.
- Lint findings for Home: the rail/bar DuplicateIncludedIds and DisableBaselineAlignment, both warnings only.

**Hashes**
- `after-final-hashes.txt` lists 10 files and `before-hashes.txt` lists 7; the difference matches the 3 new files.
- I cannot compute hashes or run Git with Read/Glob/Grep. Hash identity and "no other app-source differences against the baseline" are **root-checked, not reviewer-verified**.

**Original design images opened**
- B round6: `home__phone-light`, `phone-font200-light`, `compact320-light`, `tablet-light`.
- E round6-light: `home__phone-light`, `phone-font200-light`, `tablet-light`.

**Current renders opened** (from `run4-after-renders/`)

| Profile | Clear (B) | Zorro (E) |
|---|---|---|
| Phone 411 | `clear-light-en-0-s0` | `zorro-light-en-0-s0` |
| 411 @200% | `clear-light-en-5-s0`, `clear-light-ru-5-s0`, `clear-light-ru-5-s2` (focused) | `zorro-light-en-5-s0`, `zorro-dark-ru-5-s0` |
| 320 @200% | — | `zorro-light-cs-1-s0` |
| Compact 320x480 @200% | `clear-light-ru-3-s0`, `clear-light-cs-3-s2` | — |
| Wide 900x700 | `clear-light-en-2-s0` | `zorro-dark-ru-2-s0` |
| Tall 411x2400 | `clear-dark-es-4-s0` | `zorro-light-cs-4-s0` |

**Missing coverage**
- **No wide @200% profile exists at all** (profile 2 runs at font 1.0).
- I did not open es renders at 200% or compact for either skin.
- I did not open Zorro compact (p3) or a Clear 320 @200% (p1) render.
- In the compact s1/s2 states the field is below the fold, so there is no visual evidence of the field or hint there.
- There are no connected dialogs or menus. My independent inventory found none: no options menu, no Dialog, no fragment. Every command is a direct click owner.

**Host limits:** no IME commit paths, real focus/animation, status-bar inset (renders lack the band), TalkBack, real navigation or process death.

## (3) App and design preservation

**Preserved (source-derived)**
- **Launch and locale:** locale base context, `ScreenCapturePolicy.attachActivity`, and language-change `recreate()` in onResume.
- **Editor entry:**
  - `manual` opens PurlActivity with only `URL_TYPED_ENTRY`, carrying the exact text. An empty field gives `""`, which is the original manual mode.
  - The typed text is never `URL_TO_PROCESS`, so provenance stays manual (`PurlActivity.java:441`).
- **Other destinations:**
  - Address book: `AddressBookActivity`.
  - Archive: `WebActivity` with no URL extra, which selects import mode.
  - Library: `PrivateLibraryActivity`; Receive adds `RECEIVE_LIVE`.
  - Also Settings, About, Guide, and Exit (`finish()`) in E.
- **Clipboard:** it is read only inside the Paste click listener (`MainActivity.java:58-63`). Nothing reads it during create, resume or restore, and the test asserts this.
- **Persistence:** none. The field draft and tips fold live in view state only.
- **Clear navigation:** `nav_clean` is a no-op self-selection; the other tabs use REORDER_TO_FRONT. Both are shared code.

**Relocations judged equivalent**
- **Clear Archive** moves to the Visit tab.
- **Clear About/Exit** move to Settings, as allowed by compatibility §3: "keep them reachable in an appropriate overflow/About location".
- **But see N1:** the same section adds "B's new Clean landing needs the overflow entry as well", and Settings' Exit uses `finishAffinity()` rather than Home's `finish()`.

**Handoff residuals evaluated**
- **Folded tips hide the Receive row:** this is design behaviour, and Receive stays reachable from the Library tab. Not a lost feature.
- **Clear bar at 320 dp/200% is icon-only:** this is shared AppearanceActivity code following B DESIGN's "Known limits". The compact render shows all four destinations icon-only, with an empty ~45 dp band under the icons. That is a shared-component presentation issue, not something this unit introduced.
- **Clear's extra "Check parameters" button:** justified. Without it, Clear Home has no route into the editor except Go/Enter, because Clean is the selected tab. It preserves the original `manual` command.
- **Enter-as-Go:** only the key event is covered. Soft-IME commits that insert `\n` as text are unverified.
- **No prior findings exist** (this is the first review).

**New findings:** see B1, B2 and N1-N6.

## (4) Score matrix, original → current (1-5)

| Dimension | B orig | B cur | E orig | E cur |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 |
| Spacing | 5 | **4** (cs/ru 200% gap above field) | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 |
| State presentation | 4 | 4 | 4 | **3** (B1; cs/ru duplicate title/button) |
| Complete visible / reachable content | 4 | 4 | 5 | 5 |
| 48 dp named targets | 5 | 5 | 5 | 5 |

Comparisons not available: compact 320x480 @200% and wide @200% have no original for either skin, and no E compact-light original was opened.

## (5) Findings

### Blocking

**B1. The Zorro "Send or receive" tile only opens Receive.**
- **Where:** `e_main_activity.xml:49-55` and `layout-w600dp/e_main_activity.xml:53-59`, `MainActivity.java:73`. Seen in render `zorro-light-en-0-s0`.
- **What happens:** the tile starts `RECEIVE_LIVE`. That calls `openLive(true)`, and Send is impossible from the library state (`PrivateLibrarySession.java:461` requires POST/RAW plus a review).
- **Original rule:** E DESIGN line 73 says "Send or receive ─► Send setup … │ Receive setup".
- **Consequence:** a user who taps it to send lands in the Receive code-entry flow. The design's Send/Receive choice is missing and the label is untruthful. Clear labels the same command truthfully ("Receive live from a friend").
- **Fix:** label it as Receive (for example "Receive live" with a "With a code" caption), or route to the Library with a real Send/Receive choice using existing owners. Do not invent a Send entry with no item.
- **Evidence type:** source-derived; I did not reproduce it.

**B2. Clear spacing regresses at 200% in Czech and Russian.**
- **Where:** `main_activity.xml:8` `app:hintMaxLines="3"`. Seen in renders `clear-light-ru-5-s0` and `-s2`.
- **What happens:** about 55 dp of empty space sits between "Вставьте или введите ссылку" and the field box. English at 200% (`clear-light-en-5-s0`) and the original font200 have a normal gap.
- **Fix:** reserve less space. For example, use `hintMaxLines=2` for these locales, a shorter hint, or a placeholder/helper arrangement, then re-verify the drawn hint.

### Non-blocking and unverified risks

- **N1. Clear Home has no overflow entry.** Compatibility §3 explicitly says "B's new Clean landing needs the overflow entry as well". Exit is only reachable via Settings, and there it is `finishAffinity()` (closes the whole task) rather than `finish()`. The capability is reachable, but root should confirm this placement is acceptable or add a header overflow with About/Exit.
- **N2. The collapsed hint is not established by rendering.** In `clear-light-ru-5-s2` the field is focused and the outline cutout is open, but the hint is drawn large and blue at the expanded position, over the caret. This is probably a Robolectric animation that never advanced. The test only compares the `textToDrawCollapsed` string, not the drawn position or line count. A multi-line collapsed hint in an outlined box is a known overlap risk, so this is NOT ESTABLISHED.
- **N3. Russian and Czech Zorro show the same text twice.** The title and button read "Очистить ссылку" / "Очистить ссылку" and "Vyčistit odkaz" / "Vyčistit odkaz" (`values-ru/appearance_strings.xml:22` vs `values-ru/b_home_strings.xml:27`; cs likewise). The handoff's "×4" de-duplication claim only holds for en and es.
- **N4. Czech Zorro shows an English "Exit".** `values-cs/strings.xml:100` is "Exit" (render `zorro-light-cs-4-s0`). This is a pre-existing baseline translation, now visible on the screen.
- **N5. Very large pastes could crash.** A huge pasted or typed text now crosses Binder as an Intent extra (`MainActivity.java:110-112`), and the field has no length bound. This adds a startActivity TransactionTooLarge path on top of the editor's existing unbounded saved draft. Paste on an empty or non-text clipboard also gives no feedback. Unverified risk.
- **N6. Test-coverage gaps.**
  - `firstScroll` checks only the first ScrollView, so the right pane of wide Clear is not checked for clipping.
  - There is no wide @200% profile.
  - Compact field and hint states sit below the fold in every render.

**Verdict restated:** REWORK. TARGET NOT MET. Completeness beyond these findings is NOT ESTABLISHED for wide @200% and for device, IME and TalkBack behaviour.