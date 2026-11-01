# SharingServersActivity review, cycle 1 of 3: Opus 5.5 medium

## 1. Verdict: **REWORK**

This verdict covers this Activity and its connected UI only, in both skins (B Clear and E Zorro).

Three blocking problems:
- **Zorro selects the wrong mode.** Choosing Custom leaves Official as the pair that Save would install.
- **The official addresses are lost.** They are gone from Zorro's form and can no longer be selected for copying in Clear.
- **Clear's two radios lost their group semantics for assistive technology.**

The target is not met.

## 2. What I inspected and what the host can't show

**Source I read:**
- Current `SharingServersActivity.java` (all of it).
- Both current layouts, `sharing_servers_activity.xml` and `e_sharing_servers_activity.xml`.
- The baseline copies of the Activity and both layouts in `.scratch/P-054-sharing-servers/cycle1/before/`.
- The `values/` strings for `sharing_*`.
- `DisabledActionStyle` (only the `Kind` and `apply` signature).
- `ActualSharingServersHostTest.java`, lines 264–265, 311–635.
- `run2-final-host-result.xml`: 13 tests, 0 failures, 0 errors, 0 skips. I looked at it myself.
- The implementer handoff `sharing-servers-01-sonnet.md` and `final-sha256.txt`.

**Root-checked, not re-checked by me:** hash match, debug assembly, lint, androidTest compilation.

**Implementer-reported only:** the 288 frame assertions.

**Image coverage:**

| Profile / state | Original | Current (correction/renders) | Inspected |
|---|---|---|---|
| B phone, custom with error | `b/round-6/sharing_servers__phone-light` | `errors/clear-light-en-phone` | yes |
| B font200 | `b/round-6/sharing_servers__phone-font200-light` | `load_failed/clear-dark-es-font200` | yes |
| B compact 320×480 at 200% | none | `saved/clear-light-ru-compact320x480-font200` (+ `-full`) | yes, but `-full` is unreadable at the downscaled size |
| E form, error, phone | `e/round-6-light/sharing_servers__phone-light` | `errors/zorro-light-en-phone`, `custom/zorro-light-en-phone-full` | yes |
| E saved, phone | `e/round-6-light/sharing_servers_saved__phone-light` | `saved/zorro-light-en-phone-full` | yes |
| E saved, font200, dark, ru | `round-6` font200-dark (not opened) | `saved/zorro-dark-ru-font200` | current only |
| Wide/tablet, cs locale, pending, save_failed, E dark originals, Clear saved | not opened | not opened | **gap** |

None of the gaps changes the REWORK verdict. They must be covered before any PASS.

Dialogs, menus and toasts: the source has none and neither do the originals.

**Host limits:** No TalkBack, IME, insets, focus, D-pad, secure window, real fonts or device. No instrumentation ran, and the device tests are compile-only.

## 3. Feature preservation

| Feature (app or design) | Status |
|---|---|
| Back, title, locale, `ScreenCapturePolicy`, insets | kept |
| Official ↔ Custom exclusion, Clear | kept: manual uncheck runs before `updateDraft` (`:214`) |
| Official ↔ Custom exclusion and candidate, **Zorro** | **regressed**: F1 |
| Official addresses always visible and selectable (baseline `sharing_official_addresses`, `textIsSelectable`) | **lost**: Zorro shows them nowhere in Custom or load-failed state; Clear shows them only inside the radio label, which can't be selected. F2 |
| Radio group semantics, Clear | **lost**: F3 |
| Three fields, per-field localized errors, Save gate/worker/store/validation | kept; the save path is unchanged against the baseline (`:348-378` vs baseline `:180-209`) |
| Corrupt record kept and recoverable, failed save keeps the draft, pending gate | kept (tests at lines 388, 506, 521) |
| E saved composition only after a confirmed save; failure/pending stay in the form; recreation writes nothing; Edit returns to the form; Restore from the composition | kept (`:369`, `:357`; test at line 437) |
| Restore and status views moved to new parents, same handlers | kept (`moveTo`, same view instances) |
| TLS/onion/I2P/no-fallback and operator-visibility statements | kept in both skins, including the saved view |
| Mailbox host and port line in the effective pair | kept (adds content beyond the E design) |
| B custom card enclosing radio, caption and 3 fields | kept visually |
| Send/Receive link into this screen | not here; that link belongs to `PrivateLibraryActivity`, outside this unit |

This is the first review cycle, so there are no previous findings.

## 4. Original vs current scores (1–5)

| Dimension | B orig | B cur | E form orig | E form cur | E saved orig | E saved cur |
|---|---|---|---|---|---|---|
| Structure / hierarchy | 5 | 4 | 5 | 5 | 5 | 4 |
| Components | 5 | 4 | 5 | 5 | 5 | 5 |
| Spacing | 5 | 4 | 5 | 5 | 5 | 4 |
| Typography | 5 | 4 | 5 | 5 | 5 | 4 |
| Colours | 5 | 5 | 5 | 5 | 5 | 5 |
| Icons | 5 | 4 | 5 | 5 | 5 | 5 |
| State presentation | 5 | 4 | 5 | **3** | 5 | 5 |
| Complete visible / reachable content | 4 | **3** | 4 | **3** | 4 | 4 |
| 48dp targets | 5 | 5* | 5 | 5* | 5 | 5* |

\* From implementer-reported assertions; I didn't measure these myself.

**Notes on the scores:**
- **B structure and spacing:** the radio sits at about 64px and the title at 120px, against 88 and 160 in the original. The official row's lines are tighter.
- **B icons:** a disabled Save shows an hourglass, where the original shows a check.
- **B typography:** at font200 the port breaks mid-number, `…io:44` / `3` (`load_failed/clear-dark-es-font200`).
- **E saved structure, spacing and typography:** the saved text is indented under the icon. Labels sit inline rather than on their own line above the value.

**TARGET NOT MET.** Content and state scores are lower than the originals in both skins. A feature is lost (official addresses, group semantics), and a mode/identity defect exists.

## 5. Findings

### Blocking

**F1. Zorro: choosing Custom keeps Official as the candidate.**
- **Where:** `SharingServersActivity.java:211-218`, with the Zorro `RadioGroup` at `e_sharing_servers_activity.xml:25`.
- **Cause:** I traced this from source, not runtime. Android's `CompoundButton.setChecked` calls the public `OnCheckedChangeListener` before the `RadioGroup`'s internal listener. So `modeChecked(custom, true)` runs while `official` is still checked. Line 214 skips the manual uncheck when the parent is a `RadioGroup`, and `updateDraft()` at `:186` then sets `candidate = official()`. The later `official` uncheck returns early at `:212`.
- **What the user sees:** Official→Custom shows Custom selected with editable fields. Pressing Save without typing installs `Mode.OFFICIAL`, not `CUSTOM`. In the baseline, the `RadioGroup` listener ran after the state change, so the same steps installed CUSTOM.
- **Tests:** none of them cover a Zorro Official→Custom click followed by Save.
- **Fix:** in `modeChecked`, always uncheck `other` before computing (use `checkMode(button == custom)` under `rendering`). Alternatively, compute the mode from `button` rather than `official.isChecked()`. Add a host test for both skins: Official→Custom→Save asserts `stored().mode()==CUSTOM`.

**F2. The official addresses are lost or no longer selectable.**
- **Baseline:** `before/...e_sharing_servers_activity.xml:14` and the B layout at `:16` had an always-visible, selectable `sharing_official_addresses`.
- **Zorro now:** shows the official pair only in the effective panel, and only when Official is chosen. In Custom (`custom/zorro-light-en-phone-full`) and in load-failed state, the official addresses appear nowhere. Meanwhile `sharing_official_help` still says "official services shown below", which is now false in the shipped text.
- **Clear now:** the addresses sit inside the `RadioButton` label (`:103-105`), which can't be selected for copying.
- **Note:** the E design does omit the addresses, but app features must survive the design.
- **Fix:** in Zorro, add a selectable small mono official-pair text inside the mode panel under the Official radio. In Clear, add a separate selectable `TextView`, keeping the radio's accessibility name. Test that it's visible and selectable in Custom and load-failed states, in both skins.

**F3. Clear lost the radio group's accessibility semantics.**
- **Where:** `sharing_servers_activity.xml:16-18`; the baseline had `RadioGroup sharing_mode`.
- **What's lost:** with `minSdk` 30, `RadioGroup` exposes `CollectionInfo` and each child `RadioButton` exposes `CollectionItemInfo`; that's the "1 of 2, in group" metadata. That metadata is now gone. This is a real lost feature, not an approved exception.
- **Arrow keys:** I couldn't support the implementer's "arrow-key group navigation" loss. Android's `RadioGroup` adds no arrow-key selection, and D-pad focus order (official → custom → fields) is unchanged from the baseline. That part of the limitation is overstated. I didn't verify it on a device.
- **Fix:** wrap the official row and the custom card in a container. Use `ViewCompat.setAccessibilityDelegate` to give the container `CollectionInfo(2,1,false, SELECTION_MODE_SINGLE)` and each radio a `CollectionItemInfo` with its row index and selected state. Assert this in a host test via `createAccessibilityNodeInfo()`.

### Non-blocking

**N1. Saved view hides a read failure after recreation.** After recreation with `SAVED_VIEW` set, a failed store read still shows "Saved": `savedView` takes precedence over `result == null` at `:146-147`, and `updateDraft` is suppressed by `!savedView`. The load-failed message is lost. **Fix:** when `result == null`, call `showSaved(false)` and show `sharing_load_failed`.

**N2. Port numbers split mid-number at 200% text.** Examples: `…io:44` / `3` in `load_failed/clear-dark-es-font200`, and `…org:4` / `002` in `saved/zorro-dark-ru-font200`. Long unbroken URLs also wrapped in the baseline, so this is partly a baseline issue, but splitting a port number risks misreading it. **Fix:** consider putting each label on its own line, as the E saved original does, and check whether the split goes away.

**N3. Zorro form repeats the local notice.** At load, the status shows `sharing_local_notice` (`:147`), the same text as the top notice (`custom/zorro-light-en-phone-full`). **Fix:** use the draft notice, or hide the duplicate.

**N4. Disabled Save in Clear shows the wrong icon.** It uses the hourglass (`Kind.LATER`) even when the reason is invalid input; the original shows a check. This is cosmetic.

**N5. Behaviour not covered by evidence.** Focus after Edit hides itself (`sharing_edit` goes `GONE`) and the multiline newline/IME behaviour are unverified. Neither is a demonstrated defect.

**N6. Fields are multiline.** Enter inserts a newline, which validation rejects. The baseline was single-line `textUri`, so this changes the Enter key's behaviour. I can't establish the real IME effect from the host, so it isn't counted as a defect.

**Coverage to add before any PASS:** wide/tablet and cs-locale images, pending and save_failed images, and the E dark originals.

The implementer's `TextInputLayout` hint test inspects the real collapsing-text helper's expanded and collapsed bounds (lines 583–635). I accept that as adequate for hint fit on the host; it says nothing about device fonts.