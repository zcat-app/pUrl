# Sharing servers (SharingServersActivity): review 04 (Opus 5.5, medium), cycle 4 of 4

## 1. Verdict: **REWORK**, target **NOT MET**

This covers SharingServersActivity and its connected UI only, in both skins (B Clear and E Zorro). This is the last authorised cycle, so the root should stop this unit and ask the human whether to park or extend it.

- **R1 is fixed.** I checked this in the source, the tests, the before-fix logs and the images. Long valid hosts now wrap inside their boxes with every character visible.
- **R2 is fixed for the protections that matter:** `maxLength` 2050/257/2050, `flagNoExtractUi` and `saveEnabled=false`.

Two blocking problems remain:

- **C4-1:** restoring `minLines=2` made the Mailbox and Host boxes taller than the original design in every comparable form state, in both skins. I don't think this is an unavoidable tradeoff (§5).
- **C4-2:** an app feature was silently lost and was missed in all earlier cycles. The original app's `sharing_effective` had `accessibilityLiveRegion="polite"`; it is missing in both current layouts.

## 2. What I inspected, and the host limits

**Source I read in full:**
- `SharingServersActivity.java` (443 lines)
- `utils/AddressWrap.java` and `utils/AddressTextView.java`
- Both layouts: `sharing_servers_activity.xml` and `e_sharing_servers_activity.xml`
- The original app layout `pUrl/app/src/main/res/layout/sharing_servers_activity.xml`, as the app baseline
- SPEC lines 710–764
- FEATURES §2.11
- The cycle-4 patch, the parts touching the E fields

**Tests I read:**
- `ActualSharingServersHostTest.java:940-1110`: the R1 and R2 tests and `assertExternalBytes`.
- `AddressWrapWidthHostTest.java:60-177`: the sweep, the re-measure, plain text, and the label wider than any box.

**Logs I read myself:**
- `logs/cycle3-source-before-fix-result.xml`: 5 failures, with the stated messages (2016>512, 1134>694, "one length filter 0", "clipped to the bound (2072)").
- `final-activity-result.xml` and `final-width-result.xml`: test cases, no failures.
- `root-preserved-final-width-attempt1.xml`: an NPE on `AccessibilityNodeInfo.getClassName()`.
- `metrics.txt`: the hit-test lines and the long-address lines.

**Checked by the root, not re-run by me:** the 15 source hashes, assembly, lint and the Android-test compile.

**The accessibility test correction is not node proof.** It now checks `View#getAccessibilityClassName()` (`WidthHostTest:147`). That is a view property, not an attached accessibility node, its text or its selection. No device accessibility node was checked. The external-bytes test does check the accessibility text and selection through the host.

**Images I opened:**

| Profile / state | Original | Current (`cycle4/renders/actual-sharing-renders/`) |
|---|---|---|
| B phone | `b/round-6/sharing_servers__phone-light` | `official/clear-light-en-phone`, and cycle-3 `official/clear-light-en-phone` |
| B font200 | `b/…__phone-font200-light` | `errors/clear-light-es-font200`, plus `-full` |
| B wide | `b/…__tablet-light` | `errors/clear-dark-es-wide` (dark, es) |
| E form phone | `e/round-6-light/sharing_servers__phone-light` | `official/zorro-light-en-phone` |
| E saved wide | `e/round-6-light/sharing_servers_saved__tablet-light` | `saved/zorro-dark-cs-wide` (normal values, port 4002) |
| E saved, long values | none | `saved/zorro-light-ru-phone` (long onion and 63-character label) |
| E form, long values, ru | none | `custom/zorro-light-ru-phone-full` (long-address scene) |
| B form, long values, ru | none | `custom/clear-light-ru-phone-full` (long-address scene) |
| E load_failed, ru | none | `load_failed/zorro-light-ru-phone` |
| E pending, ru compact 320 at 200% | none | `pending/zorro-light-ru-compact320x480-font200` (top only) |
| E saved, dark ru compact, long values | none | `saved/zorro-dark-ru-compact320x480-font200-full` |

**Not opened:**
- `save_failed` frames.
- E form font200 at full size.
- B pending.
- Normal (short-value) custom screens in en/ru: those files were overwritten by the long-address scenes.
- Any B saved frame. Clear has no saved composition; its saved state is the form with the Saved banner.

There are no dialogs, menus or toasts in the source or in the originals. Nothing here verifies API 30 layout, device selection handles, TalkBack, IME, insets, real fonts or the secure window.

## 3. Feature preservation and earlier findings

**What is preserved (in source, and in the inspected images):**
- The official and custom radios with mutual exclusion; Clear's CollectionInfo semantics and centred radio.
- The official pair, visible and selectable in both modes.
- Three explicit fields, each with its own localized error.
- The effective addresses before Save.
- Save with a stated reason whenever it is disabled.
- Restore behind the same gate, and the pending state.
- Read-failure and save-failure states, which keep the previous record (`:151-162`, `:433-435`).
- The local notice.
- The limit, roles and matching statements.
- Zorro's saved composition with Edit, and the `samePair` guard.
- Draft recreation (`:131-139`, `:169-176`).
- Locale, insets and `ScreenCapturePolicy`.
- No network operation.

**Earlier findings:**
- **R1: resolved.** `AddressTextView.onMeasure` re-fits the pieces to the measured width. `AddressWrap.chunks` cuts only a piece that cannot fit. The sweep has no exemption below the widest piece, and the cycle-3 control fails as it should.
  - The images show the onion and the 63-character label wrapping entirely inside the box.
  - Breaks inside a label happen only where the 56- or 63-character label cannot fit, which is a necessary break.
  - `wss://` is never separated from the host in the display views.
- **R2: protections resolved.** The test checks the length filters, `NO_EXTRACT_UI`, `saveEnabled=false` with hierarchy-state absence plus a positive control, and a real paste. Its before-fix failures are real. `minLines=2` is a separate matter (C4-1).
- **F1:** stays withdrawn. N9 and the B1 typography fixes remain in the source.

**New or missed:**
- C4-1 and C4-2 (blocking).
- N13 and N14 (nonblocking; see §5).

## 4. Original vs current scores (1–5)

The original columns are the fixed cycle-1 baseline.

| Dimension | B orig | B cur | E form orig | E form cur | E saved orig | E saved cur |
|---|---|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 | 5 | 5 |
| Components | 5 | **4** | 5 | **4** | 5 | 5 |
| Spacing | 5 | **4** | 5 | **4** | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 | 5 | 5 |
| Complete visible / reachable content | 4 | 5 | 4 | 5 | 4 | 5 |
| 48dp targets | 5 | 5* | 5 | 5* | 5 | 5* |

\* From the test assertions; I did not measure these myself.

Components and spacing drop because the original single-line field boxes are now two lines tall with a blank second line:
- B phone: about 148 px against 110 px.
- B wide: about 148 px against 85 px.
- E phone: about 130 px against 110 px.

Better content visibility does not offset that loss.

**TARGET NOT MET**, for three reasons:
- Components and spacing in B and the E form are now below the original.
- An app feature was silently lost (C4-2).
- There is no SPEC conflict that would justify either.

## 5. Findings

### Blocking

**C4-1: `minLines=2` makes the form boxes taller than the design.**
- **Where:** `sharing_servers_activity.xml:28-29` and `e_sharing_servers_activity.xml:33,41`.
- **What the images show:**
  - `official/clear-light-en-phone`: the Mailbox and Host boxes are about 148 px; the cycle-3 frame and the original B frame show about 110 px.
  - `errors/clear-dark-es-wide`: about 148 px against the original tablet's about 85 px.
  - `official/zorro-light-en-phone`: the Host box is two lines tall with one line of text.
- **Is it a genuine conflict? I think not.**
  - SPEC lines 717–748 require no minimum height; it asks only for "accessible, large-text controls".
  - In the original app, `minLines=2` only reserved blank height. What the app needed was that long values stay visible across several lines. `textMultiLine` plus `maxLines=4` already provide that, and the field grows when needed (`custom/*-ru-phone-full` shows 2–3 line growth).
  - The protections that R2 asked for are `maxLength`, `noExtractUi` and `saveEnabled`. `minLines=2` is a presentation attribute, not one of them.
- **Suggestion for Sonnet:**
  - Remove `minLines` from both skins (minimum 1). Keep `maxLines=4`, `textMultiLine`, `maxLength`, `noExtractUi` and `saveEnabled=false`.
  - Change the test at `:1049` to minimum ≤ 1 and maximum 4.
  - Add a test showing that a long value grows the box to several lines.
  - State the change openly in the handoff.
- If the human decides that the two-line minimum is itself a product feature, that is their call. Either way the current state does not meet the target.

**C4-2: the effective-address live region is lost.**
- **Where:** the original app layout `:41-42` has `sharing_effective … android:accessibilityLiveRegion="polite"`.
  - Current: B `:36` and E `:58` have no live region.
  - Nothing in `SharingServersActivity` sets it (I searched for `LiveRegion`).
- **Consequence:** in the original app, a TalkBack user heard the effective addresses update while typing or changing mode. That no longer happens.
  - The status panel's live region announces "Unsaved draft…", not the addresses.
  - SPEC lines 721-722 require showing every effective address before Save; the live region was how the app made those updates audible.
- **Compatibility:** this is invisible, so it fits both designs. B DESIGN.md lists live regions on status cards.
- **Suggestion for Sonnet:**
  - Restore `polite` on `sharing_effective` in both skins.
  - Add a host check of `getAccessibilityLiveRegion()`.
  - If announcing on every keystroke is a concern, report it as a choice for the human; don't drop the feature silently.

### Nonblocking

- **N13: the port field's key handling differs from the original app.**
  - **Where:** B `:30` and E `:49` use `inputType="number"`. That installs a `DigitsKeyListener`, and `setRawInputType(NUMBER)` at `:102` keeps it.
  - The original app used `textNoSuggestions` plus raw NUMBER, which kept a text key listener.
  - **Consequence:** letters typed on a hardware keyboard are silently dropped instead of reaching validation. That contradicts the comment at `:101`. Paste and IME input are unaffected.
  - The handoff's claim that the type is overridden "either way" is inaccurate.
  - **Suggestion:** restore `textNoSuggestions` in both skins. This is unverified on a device.
- **N10/N14: touch selection still snaps to whole pieces.**
  - On the phone, `metrics.txt:958-961` shows 74 of 75 Zorro saved-mailbox characters, 65 of 66 host characters and 90 of 139 official characters not resolving to themselves.
  - **What I can confirm:** the claim is right that handle drag on API 30 goes through the hidden `getOffsetAtCoordinate` → `Layout.getOffsetForHorizontal`, which treats a replacement run as one unit.
  - **What I can't confirm:** "not removable, only narrowed" overstates it. Spans could be applied only where the platform's own break would violate the rule: lay out without spans, find the bad lines, and span only those tokens. On API 30 that needs no text edit. A token that fits on its line (for example `transit.example.org:4002` at wide) would then select per character.
  - Also unverified: on API 30, `getPrimaryHorizontal` inside a replacement run may return the piece start. If so, the "highlight exact" claim holds only on the SDK 36 host.
  - This is not a lost feature of the app or the design. Full and piece-level selection and every byte path stay exact (`:1084-1110`).
- **N15: a selection can be lost after recreation with long values.** When the pieces at the measured width differ from the pieces offered at the initial unlimited width (`AddressTextView:48-64`), `show()` calls `setText`, which resets the restored selection. This happens only with oversize pieces.
- **N11, N16: awkward breaks in prose and fields.**
  - Russian prose at compact 320 at 200% still breaks words without a hyphen (`аутент`/`ифицированные`, visible in `saved/zorro-dark-ru-compact…-full`).
  - The edit fields use platform breaking: `…example.or`/`g` and a lone `wss://` line in `custom/clear-light-ru-phone-full`. These are input fields, not display addresses, but the orphan letter is avoidable.
- **N5, N6, N12:** still unverified (focus after Edit, IME and Enter in multi-line fields, API 30 line-breaker behaviour).

No extra reviewer or cycle was launched.