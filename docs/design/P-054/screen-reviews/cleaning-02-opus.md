## Cleaning (`PurlActivity`) and connected UI: cycle 2 review (Opus 5.5, medium effort, host only)

### 1. Verdict: **REWORK**

- **B Clear: TARGET NOT MET.**
- **E Zorro: TARGET NOT MET.**
- **Host limits.** All evidence is source/resource reading, Robolectric host renders, and JUnit XML/log facts that root checked. Nothing establishes device IME, TalkBack speech, real insets or fonts, real touch, process death, the real task stack, provider, network or native behaviour.

Most cycle-1 findings (B1–B6, B8–B12) are fixed in source and in the images I opened; B7 is only partly fixed. The empty entry, the error and already-clean states, the editable cleaned-link field and the E tablet bar now closely match the original frames. The verdict is still REWORK because four blocking problems remain:

- **N-1:** the shared bottom bar and rail in this copy keep a wrong selected destination after a tap (B only).
- **N-2:** raw enum names such as YOUTUBE and DUCkDUCK are shown as user text. B DESIGN:93 forbids this explicitly, and cycle 2 added a second place that shows them (both skins).
- **N-3:** on E phones, the already-clean state hides the only Original toggle, so the source and "Edit original" can't be reached.
- **N-4:** a URL line can still start with a delimiter after a display span break, against both break rules. This is the B7 residual, and it is not an approved exception.

### 2. What I inspected

**Root evidence (accepted, not recomputed by me):**
- exec34721 exit 0;
- 36 changed/new `app/src` files against the unit's own baseline, 0 deleted;
- SPEC `7ec1abf4…` unchanged;
- before and after source manifests byte-identical;
- 31 unique methods with 0 failures, errors or skips (xml-final2 / s2);
- assembly, lint and androidTest compile BUILD SUCCESSFUL.

**Implementer-only claims (not verified by me):**
- 1282 renders, 1211 content-unique;
- lint 1078 warnings;
- the B10 before-fail log content;
- "shared rail byte-identical";
- `zorroTabletBarIsLabelled…` Save intent extras.

**Sources I read in full:**
- current `PurlActivity.java` (1247 lines) and the original `/app/src/.../PurlActivity.java`;
- layouts: `purl_activity` (phone and w600), `e_purl_activity` (phone and w600), `b_clean_entry`, `e_clean_entry`, `b_clean_result_card`, `e_clean_result_panel`, `e_clean_notes`, `e_clean_error`, `e_clean_dock` (phone and w600), `e_clean_route_panel`, `b/e_clean_params_head`, `e_clean_original_panel`, `parameter_layout`, `e_parameter_layout`, `notice_layout`, `e_notice_layout`, `clean_explain_sheet`, `e_clean_explain_sheet`, `b_part_bar_clean`, `b_part_rail_clean`;
- original layouts: `purl_activity`, `parameter_layout`;
- drawables: `b_bg_field_outline`, `e_bg_entry_field`;
- `UrlBreaks.java`, `FastCleanEnum.java`, the `CleaningSession` limits;
- `AppearanceActivity.bindCommands` / `compactDestination` (`:120-235`);
- en `cleaning_entry_strings`, en `cleaning_explain_strings`, the relevant base strings;
- B DESIGN capability map (`:70-96`) and accessibility/break rules (`:240-269`); E DESIGN `:240-264`;
- `cleaning-01-opus.md`, `cleaning-02-sonnet.md` and `home-05-opus.md`, all in full;
- the host-test harness: `ActualCleaningHostTest` (`:60-300`, `:460-550`) and `ActualCleaningCycle2HostTest`'s method list.

**Images opened:**

| Cell | Original | Current |
|---|---|---|
| B clean_empty, 411 | `b/round-6/clean_empty__phone-light` | `clear-light-en-0-empty` (faithful) |
| B empty, 411@200%, es | – | `clear-light-es-1-empty` |
| B empty, compact 320×480@200%, cs, dark | – | `clear-dark-cs-2-empty` |
| E clean_empty | `e/round-6-light/clean_empty__phone-light` | `zorro-light-en-0-empty` and `-scroll0` (faithful) |
| B error | `clean_errors__phone-light` | `clear-light-en-0-error` (stroke, icon and message present) |
| E error | `clean_error__phone-light` | `zorro-light-en-0-error-scroll0` (stop mascot and Error bubble) |
| B edited | `clean_edited__phone-light` | `clear-light-en-0-edited` |
| B no parameters | – | `clear-light-en-0-noparams` |
| E already clean | – | `zorro-light-en-0-noparams` |
| B original view | – | `clear-light-en-0-original-view` |
| B 411@200%, ru | – | `clear-light-ru-1-clean` |
| B compact, cs | `clean__compact320-light` | `clear-light-cs-2-clean` |
| E compact, ru | – | `zorro-light-ru-2-clean` |
| E wide | `e/round-6-light/clean__tablet-light` | – |
| E wide@200%, ru | – | `zorro-light-ru-4-clean` |
| B explain sheet, whole height, ru@200% | – | `clear-light-ru-1-why-rule-sheet-scroll` |

**Not opened by me this cycle, and what that means:**
- Route sheets at any profile, and B wide/wide@200%. B's wide rail selected state is not established.
- E explain sheets.
- Every dark image except `clear-dark-cs-2-empty`.
- The E copied toast (it is a toast; not drawn).
- The history notice.
- The non-http, onion and i2p states.

These gaps limit the confidence of the scores. They do not change the verdict, which rests on source-derived and opened-image findings. Window images show only the viewport; `-scroll` images prove order and content, not glyph fidelity at window scale.

### 3. Preservation map

**Original app features, preserved (source-checked):**
- **`CleaningSession` ownership:** edit, toggle, undo and reset; `closeField` before every command; retained instance plus bundle; caret capture.
- **B10 resolved:** manual Reset now calls `captureSelections()` (`:532`).
- **Occurrence order, duplicates and query/fragment location.**
- **Exact reason text** (`reasonText`), and P-038 Keep/Drop content and state descriptions (`:1143-1147`).
- **Commands and owners:** Copy writes only; Save goes to `AddressBookDetailActivity` in add mode; Open goes through `viewerIntent` with the per-visit E route; Share finishes on external entry.
- **Route:** B writes the global route through the setter, with failure feedback; E's choice is per visit. The forced onion/I2P lock, `ScreenCapturePolicy.showDialog` on both sheets, locale `attachBaseContext` and `ScreenCapturePolicy.attachActivity` are all kept.
- **The single entry field:** the entry state re-hosts the same `original_url` field and restores its background, padding, min height and hint on exit (`:616-645`).
- **Clipboard:** read only in `pasteFromClipboard`, on an explicit tap, plain `getText` only, bounded to `MAX_PAYLOAD/8`.
- **Provenance labels** come from the real extras (`:337-339`), so B8 is resolved.
- **The original Detail button** is kept.
- **The original back arrow:** E keeps it. B drops it in favour of system back and the bar, as the design specifies.

**Design features and prior findings:**

| # | Status |
|---|---|
| B1 clean_empty | **Resolved** in both skins (images match the originals). |
| B2 error | **Resolved.** B: 2dp error stroke, icon and message. E: stop mascot and Error bubble. |
| B3 already clean | **Resolved visually** in both skins, but it **introduces N-3 in E**. |
| B4 editable field | **Resolved** (outlined field with "Cleaned link (editable)" legend). Residual: at 200% the two-line legend masks the top-right outline (`clear-light-ru-1-clean`); non-blocking. |
| B5 word splits | **Resolved** for Copy/Save. ru and cs stack whole (`clear-light-ru-1-clean`). |
| B6 explain names | **Resolved.** Each name gives n of N, location and name; the whole E row opens the sheet. New accessibility risk: see R-1. |
| B7 URL breaks | **Partially resolved; N-4 remains.** |
| B8 provenance | Resolved. |
| B9 E wide | **Resolved:** labelled right-aligned bar and Save in the route panel (source; the w600 dock was not opened at 100%). |
| B10 Reset caret | Resolved. |
| B11 ARCHITECTURE | Implementer claim only; not re-read. |
| B12 sheets | The divider and heading hierarchy are resolved. The kept section uses real data, but it **shows raw enum names (N-2)**. |

**New regressions:** N-3 (E Original command unreachable when already clean) and the new raw-enum text in the kept section (part of N-2).

**Shared navigation (Home5 B-1) does apply to this Activity.** This copy's `AppearanceActivity.bindCommands` (`:164-171`) has no selection hold:
- The phone bar uses standalone RadioButtons.
- The rail uses a RadioGroup.
- Nothing reasserts the selection in `onResume`.
- `saveEnabled` is still on.

See N-1.

### 4. Scores (1–5; original columns fixed at 5 from cycle 1)

| Dimension | B original | B current | E original | E current | Basis |
|---|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 4 | E already-clean loses the Original disclosure (N-3) |
| Components | 5 | 4 | 5 | 5 | B legend masks the outline at 200%; link icon sits top-left, not centred |
| Spacing | 5 | 4 | 5 | 4 | Compact@200% shows only about 2 URL lines at first; E counts leave "0" alone on a line (ru wide@200%) |
| Typography | 5 | 4 | 5 | 4 | N-4 leading "-"; raw all-caps enum names |
| Colours | 5 | 5 | 5 | 4 | E "Changed directly" title still in plain ink (carried from cycle 1) |
| Icons / illustration | 5 | 5 | 5 | 5 | Mascots, Tip bulb, error icons and the 3-step badges are present |
| State presentation | 5 | 3 | 5 | 4 | B: stale nav selection (N-1) and missing selected label at compact. Both: sheets not restored |
| Complete visible / reachable content | 5 | 4 | 5 | 3 | Both: raw enum names instead of display names. E: Original and Edit original unreachable when already clean |
| 48dp named targets | 5 | 5 | 5 | 5 | Asserted in the host walk |

### 5. Findings

#### Blocking

**N-1. Clear navigation keeps a wrong selection after a tap or recreation (B only).** Source-derived; no host reproduction in this unit.

- **Where:** `AppearanceActivity.java:164-171` sets `setChecked(selected)` once at bind time. The click listener only calls `startActivity(… REORDER_TO_FRONT)`.
  - `b_part_bar_clean.xml:5-8`: standalone RadioButtons. Tapping Saved checks it and leaves Clean checked too.
  - `b_part_rail_clean.xml:4-10`: a RadioGroup. Tapping Saved, or Settings, moves the check away from Clean.
  - When Clean is brought back to the front, `onResume` (`PurlActivity:1237-1240`) does not reassert the selection. Saved instance state can also restore a stale checked state.
- **Consequence:** Clean shows Saved (or Settings) as selected while `stateDescription` still says "Selected" on Clean. This is the same defect Home5 found as B-1 with real `performClick` counterexamples. The corrected Home code is not in this frozen pass.
- **Related, seen in images:** at 320×480@200% the selected label ("Čistit") is missing and the bar shows an empty band under the icons (`clear-light-cs-2-clean`, `clear-dark-cs-2-empty`). At 411@200% the label does show ("Limpiar", "Очистка"). Cause not established.
- **Rules:** B DESIGN:249, "Not colour alone", and the selected-pill state; B DESIGN:92 / Known limits, "fall back to the selected label".
- **Suggestion for Sonnet:** compose the reviewed Home navigation correction once it is integrated, or apply an equivalent per-screen hold:
  - in the click owner, `check(selectedId)` or `setChecked(isSelected())` before `startActivity`;
  - reassert in `onResume`;
  - `setSaveEnabled(false)` on the nav items.
  - Assert the checked state after tap, pause/resume and recreate, on both the bar and the rail. Add a compact@200% assertion that the selected label is shown.
  - Do not rely on the Purl-local rail-width workaround as evidence of selected state.

**N-2. Raw enum names are shown as user text (both skins).** Seen in an image; cause confirmed in source.

- **Where:**
  - `keepsText` (`PurlActivity:1078`) uses `rule.name()`. This is new in cycle 2.
  - `reasonText` (`:973`) passes `occurrence.rule`. This is pre-existing.
- **Image:** `clear-light-ru-1-why-rule-sheet-scroll` reads "правилом YOUTUBE" and "встроенное правило YOUTUBE сохраняет «v»". Other hosts would show "DUCkDUCK", "QUANT", "NATE" (for daum.net) or "ALL_INTERNET", in every locale.
- **Rule:** B DESIGN:93: "Raw enum names (YOUTUBE, DUCkDUCK) are replaced by display names (needs a name map in code)." A shared or pre-existing cause doesn't waive this.
- **Suggestion:** add a localized display-name map: a resource-backed switch over `FastCleanEnum`, or name the matched host, e.g. "the built-in rule for duckduckgo.com keeps q". Use it in both the row reason and the sheet. Keep `occurrence.rule` as the internal identity, and add a JVM or host assertion that no shown text contains a `FastCleanEnum` constant name.

**N-3. E already-clean state hides the only Original control.** Source-derived; seen in an image.

- **Where:** `renderStates` (`:591`) hides `cleaning_head` when there are no parameters, no Undo and no direct edit. In E, `original_toggle` lives inside that head (`e_clean_params_head.xml:10`), and on phones `original_source` starts collapsed (`clean_original_expanded`=false).
- **Image:** `zorro-light-en-0-noparams` has no Original pill. The Original view and "Edit original" (the source-edit command) are unreachable. B keeps its toggle in the result card, so B is unaffected.
- **Rule:** preserve the Original disclosure and edit; this is a P-040 source-edit capability. Hiding irrelevant controls must not remove a command that still works.
- **Suggestion:** hide only Undo, Reset and Detail in this state, or move `original_toggle` outside `cleaning_head` in E. Add a host assertion that the Original toggle is shown, and Edit original reachable, in the no-parameters state for both skins.

**N-4. A URL line can still start with a delimiter (both skins).** Seen in an image; cause derived from source.

- **Image:** `clear-light-en-0-original-view` shows the line "-40412345?utm_source…" starting with "-".
- **Cause (source-derived):** each `UrlBreaks.Glyph` is a single-character `ReplacementSpan`. The line breaker treats it as an object-replacement character, which allows a break before it as well as after it.
- **Rules:**
  - B DESIGN:259-260: break **after** `/ ? & # = -`.
  - E DESIGN:253-254: "may break **after** … never before '-'".
- The implementer's admission that this remains is not an approved exception.
- **Suggestion:** don't put the opportunity on the delimiter itself.
  - One option: leave the delimiter plain and apply the span to the **following** character, joined to the delimiter. Glue the delimiter to the preceding character so no break can fall before it (e.g. a `MetricAffectingSpan`-free approach that suppresses that opportunity, or a custom `LineBreaker` strategy).
  - Another option: render the read-only view with a precomputed `StaticLayout` that chooses breaks only after delimiters.
  - Extend `urlBreakRulesHold…` to require **zero** lines starting with a delimiter. Keep the canonical text, selection and Copy assertions.

#### Non-blocking (fix if touched)

- **Hyphenation exemption is too broad and not approved.** `ActualCleaningHostTest:510-512` exempts every paragraph with hyphenation enabled, at every profile. Robolectric may not hyphenate, so the device output is unverified. Limit the exemption to a single word wider than the line (the ru "Отредактированный" at 320@200% case), and record that as a human-visible decision rather than a silent test bypass.
- **Sheets are not restored after recreation.** The explanation and route sheets are dismissed silently, and a route choice in progress is lost without replay. This is acceptable for privacy (no replay), but the state loss should be stated or the sheet restored from saved state.
- **B 200% legend masks the outline.** The two-line legend hides the field's top-right outline (`clear-light-ru-1-clean`, `clear-light-cs-2-clean`). The entry link icon sits under the legend instead of centred (`clear-light-es-1-empty`, `clear-dark-cs-2-empty`).
- **E count line orphans "0".** "оставлено:" / "0" (`zorro-light-ru-4-clean`); use a no-break space between the label and the number.
- **E "Changed directly" title colour.** It uses plain ink, not an amber label (carried from cycle 1).
- **Editable fields break before "." and "-".** Seen in `clear-light-ru-1-clean` and `zorro-light-ru-2-clean`. B's rule limits spans to non-editable views, so this is acceptable for B. E's "everywhere" policy is not met there either; note it as a limitation.
- **Purl-local wide rail widening.** It diverges from the shared `AppearanceActivity` baseline. It's acceptable presentation only, and must not be counted as canonical selected-state evidence.

#### Unverified risks (host can't establish these)

- **R-1. E row label may hide its contents from TalkBack.** `e_parameter_layout`'s root now has a contentDescription and is focusable (`:916-920`). TalkBack normally speaks only that description for the node, so the value, the state word and the reason text inside the row may no longer be read when the row is focused. They stay reachable through the Keep/Drop control state and the sheet.
  - **Suggestion:** drop the row contentDescription and add an `AccessibilityAction` labelled "Explain parameter n of N…" instead. Verify with the device `CleaningAccessibilityTest`.
- **Other device behaviour:** IME Enter in the multi-line entry field (no commit action, which matches the original app), real focus and keyboard on entry, live-region announcements, font fallback, process death, and the real task stack are all unverified.

**Restated:** REWORK. B TARGET NOT MET: N-1, N-2, N-4. E TARGET NOT MET: N-2, N-3, N-4. Cycle 3 is the last authorized cycle. Fixing N-1 depends on composing the shared navigation correction, which root should coordinate rather than letting this unit fork it again.
