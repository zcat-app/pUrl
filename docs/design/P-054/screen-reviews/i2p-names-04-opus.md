# I2pNamesActivity: independent review, cycle 4 (final authorized cycle; Opus 5.5, medium)

## 1. Verdict

**PASS** for I2pNamesActivity and its connected UI only, in both Clear (B) and Zorro (E), within host-phase scope.

- **Review-3 B1 is resolved.** Every selectable view now holds exactly the canonical text, in an ordinary, self-consistent `CharSequence`. The only addition is a one-character `ReplacementSpan` (`I2pNameBreaks.Glyph`) over a character that already exists. No character is added, removed or remapped.
- **No other feature regressed.** All prior fixes are intact.
- **Design scores:** the visual target stays met against the fixed original columns.
- **One visible change from cycle 3** (wrapping; see N-A) is a mild typographic step back from cycle 3. It does not fall below the original designs' own wrapping, so it does not block.

This PASS does not approve runtime behaviour, API30, a device, TalkBack, the whole project or final integration.

## 2. What I inspected, and the host limits

### Source I read myself

- **Current:**
  - `I2pNamesActivity.java` in full (1–561)
  - `I2pNameBreaks.java` in full (1–90)
  - the cycle-4 patch `changes-cycle4.patch` (Activity hunks :934–1028; layout hunks :1030–1105, which only swap the custom view type for `TextView`)
  - `changed-this-cycle.txt`
  - `textIsSelectable`, EditText, `labelFor`, `maxLength`, `inputType` and autofill attributes in all eight `*i2p_names*` layouts, by grep
- **Tests:**
  - `I2pNameBreaksHostTest` in full
  - `ActualI2pNamesHostTest` :1296–1435: outgoing paths, accessibility, structure, the selected record and review wells with U+200B and a surrogate pair in the provenance, and Edit details
- **Pre-reskin baseline** (read-only `app/src`):
  - `I2pNamesActivity.java` :84–133: listeners for Edit details, setup, Add/Replace/Delete, Accept/Cancel and the lifecycle
  - the EditText attributes in `layout/i2p_names_activity.xml`: `maxLength` 255/8194/4098, `textMultiLine|textNoSuggestions`, `flagNoFullscreen`, `ltr`, `importantForAutofill=no`
- **Framework, API36 only:** `AccessibilityNodeInfo.java` :3659–3745 (`setText` / `replaceReplacementSpan`).

### Framework paths I traced

| Path | Result |
|---|---|
| Accessibility node text | `replaceReplacementSpan` only changes spans whose `getContentDescription()` is non-null. `Glyph` returns null, so the node keeps the canonical characters. The parcel writes only `ParcelableSpan`s, so services get plain canonical text. |
| Copy / Share / Process-text, drag, Assist / ContentCapture | All read slices of `mText` / `mTransformed`. These are now ordinary `Spannable`s whose length and characters agree. |
| TextClassifier | Its `toString()` input is canonical. |
| Clipboard and drag-and-drop delivery | Both pass through system IPC, so the non-parcelable `Glyph` is dropped. Edit details copies `entry.*` strings, not spans. |

### Evidence I took from the root without re-checking

- 24 manifest hashes cover all 24 differences.
- SPEC is unchanged.
- Assemble, lint and androidTest compile reported BUILD SUCCESSFUL.

### Checked myself in the result XML

- `run-rest-1-result.xml`: 18 methods; `run-rest-1-breaks-result.xml`: 3; `run-matrix-2-result.xml`: 3.
- That makes 24 unique methods, with 0 failures, errors or skips.
- `before-run3-result.xml` shows the 3 new or changed methods failing on cycle-3 sources. One of those failures is the classifier receiving U+200B.

### Original images I opened

- **B round-6:** `i2p_names__phone-light`, `i2p_names__phone-font200-light`
- **E round-6-light:** `i2p_names_delete__phone-font200-light`
- I carry the B add/setup and E delete comparisons over from review 3.

### Current images I opened

All under `.scratch/P-054-i2p-names/cycle4/renders/`, with cycle-3 counterparts where noted.

| State | Clear (B) | Zorro (E) |
|---|---|---|
| Delete review, gate closed | dark **cs** phone (+ cycle 3) | dark **es** phone; dark **ru** compact 320×480 at 200% (full, + cycle 3); dark **ru** wide |
| Replace review | dark **ru** wide (+ cycle 3) | — |
| Accept open (gate passed) | — | delete, dark en phone (filled-error Delete, Cancel full width and stacked) |
| First-use consent | dark **es** phone | dark **cs** compact 320×480 at 200% |
| Populated, with Edit details | light en phone (+ cycle 3) | edit-details draft (`derived-copy-to-draft`), light en phone |
| Partial paste | dark en phone ("Includes text pasted from the clipboard"; Edit details / Replace… / Delete…) | — |

### Not opened by me

- Clear compact frames at full resolution
- empty-provenance and corrupt frames for this cycle (review 3 covered them; the source is unchanged)
- the remaining roughly 680 frames

None of these gaps blocks this scope: the cycle-4 change is limited to text assignment, and the frames I opened include the hardest wrapping states in all four locales, phone, compact and wide.

### Dialogs, menus and fragments

There are none in the Activity or its layouts. Edit fields still use inline status only.

### Host limits

- No device, IME, insets, TalkBack, selection handles, real drag, real Assist/ContentCapture services or a real TextClassifier.
- No API30 framework source, so whether API30's line breaker treats a replacement run as a break boundary is unverified.
- `HostNamingOwner` is not Android storage/fd/no-backup/process admission.
- `I2pNamesDeviceTest` was compiled only, never run.

## 3. Feature preservation and earlier findings

**Kept, checked in source:**
- **Accept:** requires the exact immutable `shown == editor.view().confirmation`, a matching draft version and the gate (:176). This is strictly tighter than the original :116.
- **Delete:** reviews the stored record (:171).
- **Cancel:** is never gated (:287).
- **Paste truth:** none, pure and partial, attributed only while the framework's clipboard insert is in flight (:107, :130–131). There is still no automatic clipboard read.
- **Edit details:** still runs `copySelectedToDraft` (:345–352), the original :94–99 behaviour plus a paste reset. It adds no clipboard action, and the labels match in all four locales (seen in en and es).
- **Owner enable rules, statuses and saved/retained state:** unchanged (:194–208, :275–318).
- **Input bounds, IME, autofill and direction:** identical to the original. Visible `labelFor` labels replace the original hints as accessible names.
- **No new authority:** no routing, writer or admission code was added.
- **Other Activities:** no other Activity's files were touched.

**Earlier findings:**

| # | Status | Evidence |
|---|---|---|
| B1 (review 3): inconsistent `CharSequence`, U+200B leaking to accessibility / Assist / classifier | **Resolved** | Custom class deleted. Activity :224–227, :381–384, :397, :401, :426, :539–542 use plain `TextView`s with canonical text. The framework trace is in §2. Tests cover 2 skins × phone/compact: node text and parcel, events, `ACTION_SET_SELECTION`, Assist/ContentCapture/Autofill structure, Copy plus the parceled clip, Share, `getSelectedText`, `getTransformedText`, and the classifier. These run through framework entry points; native gestures are not exercised. |
| Literal U+200B and surrogates | **Preserved** | Nothing is stripped. Test :1390 puts U+200B and 😀 in the provenance across all paths, and `I2pNameBreaksHostTest` :35 checks that the text equals the canonical value exactly. |
| R1 command-row gaps | **Resolved** (unchanged) | Visible in es consent, paste-partial and populated |
| R2 Zorro full width and stacked, phone **and** wide | **Resolved** | ru wide: hint, dashed hourglass Accept and full-width Cancel. en phone gate open: filled-error Delete above Cancel. Compact: stacked; 48dp test method passes. |
| R3 wrapping without lost or clipped characters | **Resolved, with the cosmetic shift in N-A** | No mid-word splits in hyphenated names. `.b32.i2p` is never split. No ellipsis or clipping in the frames I opened. |
| Empty provenance vs literal "None" | **Resolved** (:403–406) | Test method passes |
| ListView accessibility name; empty / first-use composition | **Resolved** (unchanged) | — |
| Clear short Accept/Cancel side by side | **Not a defect** (as review 3 found) | es consent: Configurar and Cancelar side by side |
| Android-test gate helper | **Source-only** (unchanged) | Compiled, not run |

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

**TARGET MET.** No current score is below its original. Typography stays at 4 because the original wraps long values at least as roughly (see N-A).

## 5. Findings

### Blocking

None.

### Non-blocking

**N-A. Wrapping shifted from cycle 3: line-initial hyphens, and the last hash letter carried onto the suffix line.**

This is source-derived and visible in the renders.
- **Cause:** a `ReplacementSpan` is an object boundary on both sides (`I2pNameBreaks.java:55`), and the default high-quality breaker sometimes picks the earlier side. The code comment at :53 intends the break after the hash character, but a break before it is also possible.
- **Seen in current renders:**
  - `populated-clear-light-en-phone`: `charlie-synthetic-example-with-a` / `-long-name.i2p`, and `…6o5lewl` / `q.b32.i2p`. Cycle 3 had `with-` / `a-long…` and `…lewlq` / `.b32.i2p`.
  - `delete-review-clear-dark-cs-phone` title: `…example-with` / `-a-long-name.i2p?`
  - `delete-review-zorro-dark-ru-compact…-full`: `iymlsb2dj` / `q.b32.i2p`
  - `replace-review-clear-dark-ru-wide`: `…qii` / `a.b32.i2p`
- **Why it doesn't block:**
  - No character is lost and no word is split.
  - `.b32.i2p` stays whole.
  - The original B round-6 `i2p_names__phone-light` / `-font200-light` itself wraps `…tq.b32.` / `i2p` and `r5eke7tq.` / `b32.i2p`, and starts a Destination line with `-2SheVH…`.
- **Suggestion, for any future cycle:**
  - `breakStrategy="simple"` on these views would remove most of the hash-letter carry-overs.
  - Line-initial hyphens can't be fully avoided without added characters. That is a tradeoff the human should explicitly accept or reject; so far only the implementer has accepted it.

**N-B. The Zorro compact cs first-use title splits a word** (`Nastavit` / `bez důvěr` / `yhodných`; `first-use-consent-zorro-dark-cs-compact320x480-font200`). This is plain resource text, unchanged this cycle. The word is wider than the 320dp@200% line, and the title uses `hyphenationFrequency="none"`, so the split is the framework's forced break. Enabling hyphenation on that title is optional.

**N1 / N2 (review 3), unchanged:**
- N1: the Clear first-use screen shows an empty "Accepted mappings" heading.
- N2: Zorro list rows ellipsize long provenance; the full value stays in the selected record.

### Unverified risks (not defects)

- **API30 line breaking:** whether a replacement run acts as a break boundary is documented for API28+ but not run on API30. If it doesn't, names fall back to the framework's default breaking with exact text, so nothing is lost.
- **Selection handles:** they snap to the edges of a one-character replaced hyphen or dot. The text either side is still selectable, and `ACTION_SET_SELECTION` reaches every offset.
- **Not observed:** real TalkBack, IME, insets, the 0.4-of-window dock threshold, and the device test (compiled only).