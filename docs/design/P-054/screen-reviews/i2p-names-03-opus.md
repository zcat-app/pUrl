# I2pNamesActivity: independent review, cycle 3 (final; Opus 5.5, medium)

## 1. Verdict

**REWORK** for the whole I2pNamesActivity and its connected UI. Under the cap, the unit stops here; no fourth cycle is authorized.

- **Design side:** this cycle fixed everything cycle 2 asked for. Command rows now have real gaps, Zorro's buttons are full width and stacked, and long names break only at sensible points. On every frame I opened, both skins now match or exceed their original scores.
- **Why it still fails:** the R3 fix uses a custom `CharSequence`, and it fails a feature-preservation requirement. I can show this from the API36 framework source alone, without running anything:
  - It deliberately breaks the length rule for `subSequence`.
  - Its claim that "no break character reaches another app" is false.
  - Accessibility services, Assist/ContentCapture and TextClassifier still receive the displayed text, which includes the inserted U+200B break characters.
  - In ContentCapture/Assist, a caller that slices the text gets back text whose offsets no longer match.
  - Before the reskin, the accessibility node text was canonical. This is a regression on a path the brief told me to preserve.

## 2. What I inspected, and the host limits

**Source I read in full:**
- Current: `I2pNamesActivity.java` (1–569), `I2pCanonicalTextView.java`, `I2pNameBreaks.java`
- Layouts: `layout/i2p_names_activity.xml`, `layout/e_i2p_names_activity.xml`, `layout/e_i2p_names_review_entry.xml`
- I checked these by grep, for selectable values, the list `contentDescription`, glyphs and Edit details: the `layout-w600dp` pair, and the strings in `values{,-cs,-es,-ru}/i2p_names.xml`.

**Tests:**
- `ActualI2pNamesHostTest` :1182–1350: command-row reachability, the outgoing-text oracle, empty provenance.
- `I2pNamesDeviceTest`: `review()`/`physical()` at :343–379. It uses a real `swipeUp` while the hint is shown and Accept is disabled. This does not bypass the gate. It was compiled only, never run.

**Framework source:** only API36 is available locally (`~/Android/Sdk/sources/android-36`), so every API30 claim is unverified. I traced:
- `TextView.java`: :12312–12320 `getSelectedText`; :15288 `getTransformedText`; :14218–14269 node info; :15129–15136 `getTextForAccessibility`; :13919–13921 event text; :13977–14064 `onProvideStructure`
- `TextUtils.java`: :2323–2331 `trimToSize`; :804–808 `writeToParcel`
- `AccessibilityNodeInfo.java`: :3659–3685
- `SelectionActionModeHelper.java`: :1120, :1223–1231
- `Editor.java`: :4638

**Pre-reskin baseline:** I did not re-read it this cycle. I rely on the attribute and authority comparison in the cycle-2 report. The Activity's authority paths are unchanged in the current source I read: Accept guard at :176–179, enable rules at :281–293, status switch at :299–321, saved/retained keys at :194–208.

**Original images opened:**
- B round-6: `i2p_names_add__phone-light`, `i2p_names_setup__tablet-light`, `i2p_names_setup__phone-dark`
- E round-6-light: `i2p_names_delete__phone-light`

**Current images opened** (all under `.scratch/P-054-i2p-names/cycle3/renders/`):

| State | Clear (B) | Zorro (E) |
|---|---|---|
| delete review, gate closed | dark ru phone-full; light ru compact 320×480 at 200% (full) | light ru phone; light es **wide** |
| replace review | dark ru **wide** | — |
| first-use consent | dark **cs** phone | dark **es** phone (mascot, filled Configurar, full-width stack) |
| populated (with Edit details) | dark es phone-full | (in the paste frame) dark en phone |
| paste-partial | — | dark en phone ("Includes text pasted from the clipboard") |
| corrupt (empty composition, lock looks) | — | light en phone-full |

**Taken from the root, not re-checked by me:**
- the 23 hashes
- 22 of 22 host methods passing
- BUILD SUCCESSFUL for assemble, lint and androidTest compile

**Not opened by me:**
- an Accept-open (gate passed) frame for this cycle
- empty-provenance renders. I checked this through source and the test at :1323–1349 instead.
- Clear compact at full resolution. The compact frame is downscaled 9.7×, so I could only judge its structure.
- cs/es delete in dark

None of these gaps changes the verdict.

**Host limits:**
- No device, IME, insets, TalkBack, selection handles, drag, line breaker, or storage/fd/native.
- `HostNamingOwner` is not Android storage admission.

**Dialogs, menus and fragments:** I searched the Activity and its layouts and found none.

## 3. Feature preservation and earlier findings

**Kept, checked in source:**
- **Accept guard:** exact immutable `shown == editor.view().confirmation` plus `previewVersion == draftVersion` plus the gate (:176).
- **Delete** reviews the stored record (:171).
- **Cancel** is never gated (:293).
- **Paste truth:** none, pure and partial (:130–131).
- **No automatic clipboard read:** the receive-content listener only tags the clipboard as the source.
- **Edit details** still runs `copySelectedToDraft` (:351–358). It has no clipboard action, and the labels match in all four locales in both label resources.
- **Owner enable rules** are unchanged. The Activity adds no routing or writer authority.

**Earlier findings:**

| # | Status | Evidence |
|---|---|---|
| R1 spacing | **Resolved** | `paddingTop` on the Flow parents (B xml :33, :42, :53, :70). Gaps are visible in ru phone, cs consent, es populated and Zorro corrupt, and match the originals. |
| R2 Zorro full width / stack | **Resolved** | e xml :41, :54–57, :67–69. Full-width stacks are visible at phone (ru), **wide** (es) and in the consent state. The dashed, hourglass-gated Accept, the hint and Cancel are all visible. |
| R3 wrapping (visual) | **Resolved visually** | Breaks are at hyphens, with no stray characters: `charlie-synthetic-example-with-a-` / `long-name.i2p`. `.b32.i2p` stays whole in ru phone, compact and wide. |
| R3 canonical bytes on every outward path | **Unresolved / new regression** | See B1 |
| 4 empty provenance | **Resolved** | Activity :411–413. Separate italic marker text in all four locales; a literal "None" stays as data. |
| 5 list name | **Resolved** | `contentDescription` restored on all four ListViews |
| 6 empty composition | **Resolved** | :253; corrupt render |
| 7 Edit details glyph | **Resolved** | Pencil in both skins; Clear Replace now uses the swap glyph. Clear and consistent. |
| 8 device test | **Resolved as source** | Real swipe and gate; never executed |
| Clear Accept/Cancel side by side | **Not a defect** | The original B row wraps when it has to: stacked on phone because the Accept label is long (`add__phone-light`), side by side for short labels (`setup__phone-dark`, `setup__tablet-light`). The current chain Flow does the same. |

## 4. Matrix (1–5)

The original columns are fixed from cycle 1.

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 4 | 4 | 4 | 4 |
| Components | 4 | 4 | 4 | 4 |
| Spacing | 4 | 4 | 4 | 4 |
| Typography | 4 | 4 | 4 | 4 |
| Colours | 4 | 4 | 4 | 4 |
| Icons | 4 | 4 | 4 | 4 |
| State presentation | 4 | 4 | 4 | 4 |
| Complete visible / reachable content | 3 | 5 | 4 | 5 |
| 48dp targets | 4 | 4 | 4 | 4 |

**Visual target: MET** on the frames I opened.

**Overall: NOT MET**, because PASS also requires every feature to be preserved, and B1 breaks that.

## 5. Findings

### Blocking

**B1. The custom `CharSequence` sends U+200B to other consumers and gives inconsistent offsets.**

This is a source-derived defect based on API36. I did not reproduce it by running anything.

- **Where:** `I2pNameBreaks.java:59–75`. `subSequence` returns the canonical slice, which is shorter than `end - start`. `toString()` and `getChars` return the displayed text, which includes the inserted U+200B.
- **Paths that do not go through `subSequence`:**
  1. **Accessibility node text.** `TextView:14223` sets the node text from `getTextForAccessibility()`, which returns the `Text` object itself (:15136, below the parcel size limit). `AccessibilityNodeInfo:3662–3667` keeps a `Spanned` as is. `TextUtils.writeToParcel:806–808` then sends `cs.toString()`, the displayed text. Accessibility events do the same (:13919–13921). Accessibility services therefore receive U+200B in the node text, while `contentDescription` is canonical. Before the reskin, the node text was canonical.
  2. **ContentCapture/Assist.** For multi-line text that is partly scrolled off screen (the review wells and the selected record in a ScrollView), `TextView:14056` calls `text.subSequence(top, bottom)`. That returns the shorter canonical slice. Then :14062–14064 report selection offsets `selStart - expandedTopChar`, and :14070 reports line offsets, both in displayed coordinates. This is an actual framework caller that relies on the length contract and ends up with inconsistent offsets.
  3. **TextClassifier.** `SelectionActionModeHelper:1120` uses `text.toString()`, the displayed text. Classifier-generated toolbar actions, which can send text to other apps, receive U+200B.
- **Test gap:** the oracle (`ActualI2pNamesHostTest:1250`) checks `contentDescription`, not the node text. `getSelectedText` and `getTransformedText` are called by reflection.
- **What does work:** Copy, Share and drag do read canonical slices on API36: `getSelectedText` at :12319 and `getTransformedText` at :15289. Process-text uses the same `getSelectedText` path; its intent delivery was not traced.
- **Unverified:** API30 behaviour is not established in either direction.
- **Suggested fix:** keep `CharSequence` consistent: `length` and `charAt` must agree with `subSequence` and `toString`. Then do the canonical mapping explicitly:
  - override `onTextContextMenuItem` (copy, cut, share, process-text) and drag start
  - override `onInitializeAccessibilityNodeInfo` to set canonical text with mapped selection offsets, and handle `ACTION_SET_SELECTION`
  - override `onProvideStructure` / `onProvideContentCaptureStructure`
  - suppress classifier actions or map them
  - or fall back to the cycle-2 option: a non-selectable display-break view plus an adjacent selectable canonical value

### Non-blocking

- **N1. Clear first-use differs from the original setup composition.** In the original `setup__phone-dark`, the enabled "Add a name" sits below the card and there is no list heading. The current `first-use-consent-clear-dark-cs-phone` shows the "Accepted mappings" heading over an empty list and a disabled hourglass "Přidat název" (`enable(add_entry, available…)` at :281 is false while confirming). This keeps the owner rules, so it is presentation only. The human could decide whether to hide the heading when there are no rows.
- **N2. Zorro list rows ellipsize long provenance** (`…so that it…`). The full value stays reachable in the selected record. This matches the existing design.

### Unverified risks

- API30 framework variants of every text path.
- Real TalkBack behaviour, given the canonical `contentDescription` against the displayed node text.
- Device line breaking (the host Minikin offered breaks only at U+200B).
- The 0.4-of-window dock threshold with real insets and the IME.
- The device test is compiled only.