## 1. Verdict: **REWORK**

This verdict covers SharingServersActivity and its connected UI only, in both skins (B Clear and E Zorro).

- Cycle 1's blocking findings F2 and F3 are fixed.
- Cycle 1's F1 was false as I stated it, and I withdraw it (§3).
- One finding still blocks. At 200% text, addresses break inside words and port numbers in both skins. The original renders at the same profile keep each word and port number whole, and the original design states a rule that forbids these breaks. That makes the current typography worse than the original in matching states, so **the target is not met**.

## 2. What I inspected and the host limits

**Source I read myself:**
- Current `SharingServersActivity.java`, all 436 lines.
- Both current layouts: `sharing_servers_activity.xml` and `e_sharing_servers_activity.xml`.
- The `sharing_*` strings in `values/`.
- The cycle-2 `before/` copy of the Activity, specifically `updateDraft`, `modeChecked`, `save` and the uses of `isChecked`.
- `ActualSharingServersHostTest.java`, lines 180–359 and 575–750.
- The original design's break policy: `design/option-e-zorro/tools/ui.py:100-116`, and the saved scene at `screens3.py:889`.

**Logs I read myself:**
- `cycle2/logs/final-host-result.xml`: 20 tests, 0 failures, 0 errors, 0 skipped.
- `cycle2/logs/f1-before-fix-result.xml`: 2 tests, 0 failures, run on the unmodified source.
- `cycle2/renders/metrics.txt`: the line-break records.

**Root-checked, not re-checked by me:** the 12 frozen source hashes match.

**Implementer-reported:** assembly, lint and Android-test compile succeeded (saved logs, not opened by me), and the frame assertions passed.

**Images I opened:**

| Profile / state | Original | Current (`cycle2/renders/`) |
|---|---|---|
| B phone, custom with error | `b/round-6/sharing_servers__phone-light` | `errors/clear-light-en-phone`, `pending/clear-light-en-phone` |
| B font200 | `b/round-6/sharing_servers__phone-font200-light` | `errors/clear-light-en-font200`, `saved/clear-light-en-font200-full` |
| B wide, cs, dark | tablet original not opened this cycle | `saved/clear-dark-cs-wide` |
| E form, phone | `e/round-6-light/sharing_servers__phone-light` | `custom/zorro-light-en-phone-full`, `save_failed/zorro-dark-en-phone` (top of screen only) |
| E saved, phone, light and dark | `e/round-6-light/sharing_servers_saved__phone-light` (cycle 1) and `__phone-dark` | `saved/zorro-light-en-phone`, `saved/zorro-dark-en-phone` |
| E saved, font200 | `e/round-6-light/sharing_servers_saved__phone-font200-light` | `saved/zorro-light-en-font200` |
| E compact 320 at 200% | no original | `load_failed/zorro-light-en-compact320x480-font200` (top only); official-address breaks read from `metrics.txt` |

**Gaps (none of them changes the verdict):**
- The B tablet and E tablet originals.
- The E form font200 original.
- The bottom of the save_failed frame, where the Problem bubble is.
- The es and ru frames, which I judged from `metrics.txt` only.

Dialogs, menus and toasts: there are none in the source or the originals.

**Host limits:** no device, TalkBack, IME, insets, real fonts, secure window or instrumentation. The F3 metadata is host `createAccessibilityNodeInfo()` output, not spoken output.

## 3. Feature preservation and earlier findings

| Item | Status |
|---|---|
| **F1** | **Withdrawn: false as I stated it.** In the cycle-2 `before/` source, `save()` at :350 calls `updateDraft()` again before it reads `candidate`, so it saved the correct mode. Both new click-order tests pass on that unmodified source (`f1-before-fix-result.xml`). The stale value existed only between listeners. Even then nothing visible differed: an Official click runs `setDraft(official)`, which fills the fields with the official values, so the stale and the fresh candidate show the same addresses. The current `customMode` (:59, :230, :241) is correct: `modeChecked` sets it from the clicked button, `checkMode` sets it before `setChecked`, and `controls`, `draftOrNull` and the saved state all read it. Owner, gate, store and validation are unchanged. |
| F2: official addresses | **Fixed.** A separate selectable view, `sharing_official_addresses`, shows the exact pair (B xml :19, E xml :30, Activity :109-111). The test at :632 checks it in Custom and load-failed states without changing the mode or draft, and `common()` checks it in every form frame. The images confirm it is visible in both skins. |
| F3: radio group semantics | **Fixed.** The Clear delegate (:357-376) reports CollectionInfo(2, 1, single) and each radio's CollectionItemInfo (index, selected = checked). Zorro's real RadioGroup has a TextView child, but the framework counts only RadioButtons, so the indices stay at 0 and 1. The test at :647 asserts this through real clicks. No arrow-key behaviour is claimed. |
| N1: read failure after recreation | **Fixed** (:151). A restored saved view is cleared when the read fails; the form shows the kept draft with the load-failed message and the Problem word. The test at :677 checks that the store bytes are untouched. |
| N3: repeated local notice | **Fixed** (:301). The test at :708 counts exactly one visible copy. |
| N4: Clear disabled Save icon | **Fixed** (:282). `pending/clear-light-en-phone` shows the hourglass; `errors/clear-light-en-phone` shows the check, as in the original. |
| E saved composition | **Fixed.** Labels sit above values, and the Saved word is on the icon row. It matches the original phone light and dark. Edit and the "Mailbox host and port" line are app content added on top. |
| B indent | **Fixed.** The text starts at 64dp. One difference remains: the radio sits on the title row, while the original centres it on the block. |
| Everything else | **Kept.** This covers the warnings, the TLS/onion/I2P statements, the Restore and pending gates, per-field localized errors, the save reason, insets, locale and ScreenCapturePolicy. |

No new feature loss.

The new tests for F2, F3, N1, N3 and N4 could not fail before the fix, because the ids and behaviour did not exist yet. Sonnet reports this correctly.

## 4. Original vs current scores (1–5)

The original columns are kept fixed from cycle 1.

| Dimension | B orig | B cur | E form orig | E form cur | E saved orig | E saved cur |
|---|---|---|---|---|---|---|
| Structure / hierarchy | 5 | 4 | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 | 5 | 5 |
| Typography | 5 | **3** | 5 | 5† | 5 | **3** |
| Colours | 5 | 5 | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 | 5 | 5 |
| Complete visible / reachable content | 4 | 5 | 4 | 5 | 4 | 5 |
| 48dp targets | 5 | 5* | 5 | 5* | 5 | 5* |

\* From the test's ≥48dp assertions; I didn't measure these myself.
† Phone only; I did not compare the E form at font200 against its original.

**B structure is 4** because the radio is top-aligned rather than centred on the block.

**B and E saved typography are 3:** see B1. The higher content scores do not offset this.

**TARGET NOT MET.**

## 5. Findings

### Blocking

**B1 (was N2): addresses break inside words and port numbers at 200% text, where the originals keep them whole.**

**What the current renders show:**
- **E saved, font200** (`saved/zorro-light-en-font200`): the relay shows `transit.example.org:4` / `002`.
- **B font200, official card** (`errors/clear-light-en-font200`): `File relay: transit.magic-w` / `ormhole.io:4001` (a break inside a word), and `wss://relay` / `.magic-wormhole.io:443` / `/v1` (breaks before `.` and `/`).
- **B font200, effective panel** (`saved/clear-light-en-font200-full`): `wss://wormhole.exampl` / `e.org:443/v1` and `transit.example.org:4` / `002`.
- **E compact 320 at 200%** (`metrics.txt`): `[.magic][-wormhole.io:][443/v1` — a line starts with `-`. There is no original for this profile, so it is a rule violation, not a regression.

**What the originals show at the same profile:**
- E saved font200: `transit.example.` / `org:4001` and `wss://wormhole.` / `example.org:443/v1`.
- B font200: `transit.` / `magic-wormhole.io:4001` and `wss://relay.` / `magic-wormhole.io:443/` / `v1`.

**The design rule** (`ui.py:100-104`): a line may break only after `/ ? & # = . - _`, never before `-`, and never inside a run of letters or digits. It adds: "Copied text is unchanged in the app: these are display spans there, characters only in this mock."

So Sonnet's claim that the split is inevitable is not supported. The originals avoid it at the same width and size. The only real constraint is that copied (and spoken) text must keep its exact bytes.

**Why it matters:** `transit.example.org:4` can be read as port 4, on a screen whose purpose is to show exact server identities. The port-only check also misses breaks inside words such as `magic-w/ormhole`.

**The affected views:**
- Clear: `sharing_official_addresses` (B xml :19) and `sharing_effective` (B xml :32).
- Zorro: `sharing_saved_mailbox`, `sharing_saved_mailbox_host` and `sharing_saved_relay` (E xml :18/:20/:22), plus `sharing_official_addresses` and `sharing_effective`.

**Suggestion for Sonnet:** Android has no standard span that adds a break opportunity, so this needs a display/copy split:
1. Render a display string that inserts U+200B after the allowed characters and U+2060 to protect digit runs, following `ui.py` `brk()`.
2. Keep the canonical string for every way text leaves the view: copy, share and the accessibility text. For example, use a small TextView subclass, or override `onTextContextMenuItem` and map the selection back to the canonical text. Expose the canonical text through the accessibility delegate.
3. Replace the test's ban on hidden characters with a check on the actual copied, shared and accessibility bytes. Add checks that no line starts with `-` and that no letter or digit run is split while a permitted break would fit.

If no faithful approach can keep the copied bytes exact, report that for a human decision. Do not accept the split silently.

### Non-blocking

- **N7, B structure:** the radio sits on the title row; the original centres it on the block (`errors/clear-light-en-phone` vs the original phone). This is cosmetic. Consider `gravity="center_vertical"` within a two-line row, without merging the addresses into the radio's name.
- **N8, B phone:** the added "Mailbox host and port:" label wraps onto its own line before the value. This is acceptable, since it is app content the original omits.
- **N9, unverified risk:** after recreation with a successful read, the saved view shows the restored draft, not the stored record (:136, :152). If another instance saved a different pair meanwhile, "Saved" would show stale values. The baseline behaved the same way. Consider comparing the result with the restored draft and leaving the saved view when they differ.
- **N5 and N6 (focus after Edit hides itself; multiline Enter/IME):** still unverified on the host. Unchanged, not defects.

**Missing coverage:** the B and E tablet originals, the E form font200 comparison, the bottom of the save_failed frame, and es/ru images (I used metrics only). None of these changes the verdict.