# I2pVisitActivity review, cycle 1 (Opus 5.5, medium effort, host only)

## 1. Verdict: **REWORK**. Target **NOT MET**.

Two required features are missing (findings F1 and F2), so this cannot pass. There is also a contract mismatch in the Zorro Stop dialog text (F3), and some required cells were never inspected (§2). Even with F1–F3 fixed, the result would be NOT ESTABLISHED until those cells are covered.

Host limits: I read source files and viewed PNGs only. Nothing here shows real Activity, controller, native, IME, TalkBack, inset, font or provider behaviour. I did not find or read `i2p-visit-01-root-evidence-check.json`: the search across `.scratch` timed out and it is not in `cycle1/`. I took the root's "exec33669 exit0" statement as given and did not check it myself.

## 2. What I inspected

**Sources (current unit copy):**
- `I2pVisitActivity.java` (all of it)
- `I2pVisitPresentation.java`, `I2pVisitDialogs.java`, `I2pVisitDisplay.java`
- `i2p_visit_activity.xml`, `e_i2p_visit_activity.xml`, `values/i2p_visit_design_strings.xml`
- `ViewerPresentation.java:330-460` (`pinI2pActions`, `arrangeI2pFacts`, `arrangeStateBar`, `showChecklist`)
- `WebActivity.java:420-436` (details toggle)
- `I2pGenerationOwner.Snapshot` fields
- `ActualI2pVisitSceneHostTest.java:270-316` (fixture panels)
- Device-test contracts: `I2pVisitActivityTest:190-230`, `I2pSharedOwnersDeviceTest:215-226`

**Original app, read only:** `app/src/main/java/.../I2pVisitActivity.java:1-300` and `app/src/main/res/layout/i2p_visit_activity.xml`.

**Evidence folder** (`cycle1/`): the handoff, `changed-manifest.txt` and the file list. I did not open the logs, XML results or guard hashes, and I did not reproduce any run.

**Images I opened:**

| Kind | Clear (B) | Zorro (E) |
|---|---|---|
| Original panel | `round-6/i2p_visit__phone-light` (connecting) | `round-6-light/i2p_ready__phone-light` |
| Original Start dialog | `round-6/i2p_start__phone-light` | `round-6-light/i2p_start__phone-light` |
| Original Stop dialog | `round-6/i2p_stop__phone-light` | `round-6-light/i2p_stop__phone-light` |
| Original stopping | `round-6/i2p_stopping__phone-light` | `round-6-light/i2p_stopping__phone-light` |
| Current Start dialog | final `clear-light-en-phone-start` | r1 `zorro-light-en-phone-start` (old "I2P visit" title); final `zorro-dark-ru-compact320x480-font200-start` |
| Current Stop dialog | r1 `clear-light-en-phone-stop` | final `zorro-light-en-phone-stop` |
| Current scenes | final `clear-light-en-phone-i2p_stopping-full`; r1 `clear-light-en-phone-i2p_connecting-full`; r1 `clear-dark-ru-font200-i2p_limit-full` | final `zorro-light-en-phone-i2p_blocked-full`; r1 `zorro-light-en-wide-i2p_ready-full` |

**Cells I did not inspect.** Each of these prevents acceptance of the stated scope:
- cs and es in any state
- compact 320×480@200% for the panel, either skin
- wide@200%
- Clear dark dialogs
- final Zorro en Start dialog
- final Clear Stop dialog
- the pinned action bar as a rendered frame (only `-full` scroller renders exist)
- the network-details sheet with I2P details text
- B `i2p_details` and both large-text originals

The ru compact Start frame is cut off at its first viewport. It shows the title wrapping onto 4 lines plus a 5-line kicker before the URL, so I could not check that the full content is reachable or that the checkbox and buttons have 48dp targets.

**Implementer-only claims, not proven here:** "Stop message equals `i2p_visit_stop_shared`" is false for Zorro (F3). Final renders were not re-viewed after the last edits. 576 frames are asserted but not viewed.

## 3. Preservation map

| Original app / design feature | Current | Status |
|---|---|---|
| Start → confirm → `startConfirmed` (`startRefusal`, `I2pRunAdmission`, join, naming read, identity consent, `beginPreparation`, `run` only on PREPARED, no auto-Load) | Same code, `I2pVisitActivity.java:164-233,290` | Preserved |
| Cancel, Stop → `controller.stop`, Check → `checkRetirement`, Names → intent, Load → `loadPageExplicitly` | Same listeners, lines 95-113 | Preserved |
| Enable rules (Start/Cancel/Stop/Check/Load, progress) | Same expressions moved into `Panel` (lines 277-283) | Preserved |
| Disabled controls still shown | Cancel, Stop and Check now **hidden** when disabled (`I2pVisitPresentation.java:30-33`); Start and Load remain shown | Presentation change. Acceptable only if each state's reason stays visible; the Start reason in Blocked is not shown (see F5) |
| Lifecycle: `onStop` dismisses dialog, observer removal, `closeOwner` on non-config destroy, retained owner/archive entry, saved `i2p.localRefusal`, `displayOnly` retirement poll | Unchanged | Preserved |
| Leases, renderer ownership, `consumeLoad`, no direct fallback | Unchanged | Preserved |
| **Reason line always visible** (original `reason.setVisibility(VISIBLE)`), including Ready's "a ready route does not prove that the page is reachable or authentic" | `viewer_route_reason` is GONE (line 86). `i2p_visit_load_reason` is visible only when `!loadEnabled` (`Presentation:36`), so in Ready the text appears nowhere | **LOST (F1)** |
| Stage colour (ready / off / pending, original `status.setTextColor`) | Status pill colours by stage; the panel line is bold and uncoloured | Acceptable (pill carries it) |
| Live regions: stage (polite), notice (polite); elapsed not live | Kept, plus stage live region | Preserved |
| Heading | `accessibilityHeading` on the title; checklist title is a heading | Preserved |
| Selectable exact destination | `textIsSelectable`, canonical text | Preserved |
| Start dialog: destination + notice in `android.R.id.message`; checkbox id, unchecked by default | Clear: exact. Zorro: kicker + "\n" prepended | Contains-test OK |
| Stop dialog: message exactly `i2p_visit_stop_shared` (`I2pSharedOwnersDeviceTest:223` uses `assertEquals`) | Zorro prepends kicker (`I2pVisitDialogs.java:116-123`) | **Contract mismatch (F3)** |
| Names / Details as focusable controls with visible focus | Clear rows use `b_bg_row`. Zorro rows have **no background**, so there is no pressed or focus indication | **Regression (F2)** |
| Details row reflects expanded/collapsed | Row proxies `performClick` and exposes no state; the Zorro chevron stays "expand_more" | Nonblocking (F7) |
| Design: separate worker and native rows while stopping | One merged row. `Snapshot` exposes only `retirement` (per-barrier data is internal) | Merge is honest. Splitting would need a new observation, which is outside this unit |
| Design: "Limits and traffic" inline counters (B stopping) | Only behind the Details sheet | Nonblocking design gap (F6) |
| Design E: Blocked error card and Start-unavailable reason | Only a failed checklist row | Nonblocking design gap (F5) |
| Design: Zorro destination chip with "Destination · I2P · Eepsite" label; checkbox above notice; kicker info icon; side-by-side Stop/Cancel | Inline span, checkbox below notice, no icon, stacked buttons | Nonblocking fidelity loss (F4) |
| Design: Clear checkbox top-aligned, plain-text Cancel | Checkbox vertically centred on a 5-line label; Cancel outlined | Nonblocking (F4) |

**Prior findings from the implementer's list:**
- Checkbox order: unresolved.
- Chip: unresolved.
- Merged stop row: justified.
- Icon centring: unverified on device. Host renders show the icon at the far left edge on the B Stop button.
- "Start I2P" label: acceptable; it names the same command.

CommonViewer1 report: I did not see an attached file in this copy. The shared-chrome issues I observed apply here only as inherited presentation:
- Forms notice and "Enable JavaScript" stay visible while stopping or blocked.
- The stage text appears twice (pill and panel).

## 4. Scores (1–5)

Original columns are taken from the round-6 images listed in §2. Current scores use the frames listed there.

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure / hierarchy | 5 | 3 (stage duplicated in pill and panel; Stop sits in the panel rather than with the actions) | 5 | 3 |
| Components | 5 | 4 | 5 | 3 (no destination chip, rows without state) |
| Spacing | 5 | 4 | 5 | 4 |
| Typography | 5 | 4 | 5 | 3 (ru compact: 4-line title plus 5-line kicker before content) |
| Colours | 5 | 4 | 5 | 4 |
| Icons / illustration | 5 | 3 (r1 tiny "◌" glyph; Stop icon detached from its text in host renders) | 5 | 3 (no kicker icon) |
| State presentation | 5 | 3 (Ready disclaimer lost) | 5 | 2 (Ready disclaimer lost; no Blocked card) |
| Complete visible / reachable content | 5 | 3 (F1) | 5 | 2 (F1; compact frames unproven) |
| 48dp named targets | 5 | 4 (asserted, not seen in the bar) | 5 | 3 (F2: no focus indication) |

Every current column is below its original column.

## 5. Findings

**F1, BLOCKING (source-derived; also visible in the r1 Zorro Ready render).** `I2pVisitActivity.java:86` hides `viewer_route_reason`. `I2pVisitPresentation.java:36` shows `i2p_visit_load_reason` only when Load is disabled.
- Consequence: in Ready, `i2p_visit_ready_load` ("…a ready route does not prove that the page is reachable or authentic") is not shown anywhere. The original app always showed the reason line, and the E `i2p_ready` reference shows this text.
- Fix: always show the reason when the explanation is `ready_load`, or any time the explanation is not a pure "why disabled" line. Keep `viewer_route_reason` populated, since device tests read it.

**F2, BLOCKING (source-derived).** In `e_i2p_visit_activity.xml`, the `i2p_visit_names` and `i2p_visit_route_details` rows are `clickable`/`focusable` but have no `android:background`, so keyboard and D-pad focus and pressed state are invisible in Zorro.
- Fix: add the Zorro selectable-row background, matching Clear's `b_bg_row`.

**F3, BLOCKING contract (source-derived).** The Zorro Stop message is `kicker + "\n" + stop_shared`. `I2pSharedOwnersDeviceTest:223-224` asserts that the message equals `stop_shared`, so the test fails under the Zorro skin, and the implementer's claim is false.
- Fix: draw the kicker in a separate view (custom title or panel) and leave `android.R.id.message` as canonical text. Do the same for Start. That would also let the Zorro checkbox sit above the notice and the destination become a boxed, labelled chip. The device tests only read message text and the checkbox id, so their contract does not require the current arrangement.

**F4, nonblocking fidelity.**
- Clear checkbox is centred on its label instead of top-aligned.
- Destination highlight is a ragged per-line span, not the boxed chip.
- Clear Cancel is outlined instead of text.
- Zorro kicker has no info icon, and Stop/Cancel are stacked instead of side by side.

**F5, nonblocking.** Blocked state has no design error card. Start's disabled reason ("available after retirement and clearing are confirmed") is not shown; only the Load reason appears.

**F6, nonblocking.** B design's inline Limits-and-traffic counters are only reachable via Details.

**F7, nonblocking accessibility.** The Details row exposes no expanded/collapsed state.

**Unverified risks:**
- Real Activity flows were never executed.
- Device icon gravity is unknown.
- The ru, cs and es compact dialog layouts may not be fully reachable.
- The STOPPING/BLOCKED fixtures don't match production: the stopping reason is `stopped`, and blocked passes the stage text again as its reason.
- Shared chrome offers "Enable JavaScript" during stopping and blocked states.

**Next coverage needed after the fix:** the missing cells in §2, especially:
- final Zorro and Clear Start/Stop dialogs in en, cs, es and ru
- compact@200% panel and dialogs, scrolled through to the buttons
- the pinned bar in Ready, Blocked and Connecting
- a Details sheet render
