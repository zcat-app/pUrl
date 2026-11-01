# P-054 layout round 9: independent whole-batch design review (Opus 5.5, medium effort, fresh context, host-only, read-only)

**Verdict: REWORK.** B Clear scores **8.3** against its 8.4 floor, and E Zorro scores **8.3** against 8.3. E reaches its floor on the number, but the whole-batch fidelity requirement is not met in either skin.

Round 9 properly fixes the round-8 blockers J1 (page squeezed at large text) and J2 (inspector at large text), plus J3–J6 and J8. Inspecting the groups that were previously unverified turned up three things that still need fixing before a pass:
- B's own disabled-action rule is applied to one button only.
- B's large-text Settings arrangement is not implemented.
- There are smaller E craft defects.

Several dialog groups also still have no image evidence. This verdict grants no runtime, device, TalkBack, Astra/high, final-implementation or integration approval.

Because this is a REWORK, it is the third consecutive REWORK since the round-6 reassessment, so the workflow's mandatory reassessment applies before round 10. Its scope is narrow (§4).

## 1. What I reviewed, and the limits

**Identity (read from files; no hash recomputed)**
- Branch `codex/p054-selectable-skins`, baseline `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`.
- `round9-final-input-digest.txt` and `round9-final-post-input-digest.txt` both record `5c5077fde843d32b83306c015522340bbd555350c3c26295714489625a00bffb`. `round9-final-manifest-unchanged.txt` contains `0`.
- `round9-final-artifact-sha256.txt` lists:
  - debug `0155fab7…2b06`
  - unsigned release `2115b889…6f58`
  - androidTest `37f7aa43…94d56`

**Results I checked myself**
- All seven `round9-final-{focused,resource,ordinary,debug,release,lint,androidtest}.log` files end in `BUILD SUCCESSFUL`.
- The focused XML has 16 suites that add up to **41 tests with 0 failures, errors or skips**. `ActualViewerSceneHostTest` is a single test lasting 185.9 s.

**Reported by Sonnet, not re-tallied:** the 1,260 ordinary tests, the 4 resource tests, lint at 0 errors / 917 warnings, and the DEX check.

**Documents read**
- In full: `sonnet-round9.md` and `opus-round8.md`.
- SPEC U-3 l.1105–1139 and B-3 l.243–259.
- B `DESIGN.md` l.218–220 (Btn.Disabled).

**Source read**
- `ViewerPresentation.java`:
  - l.14–313: plan/`pageShare`, `apply`, notice order, `placeNetworkPanel`, `showPrivacy`, `detailsAction`, `arrangeStatusBand`, `arrangeFormsNotice`
  - l.540–658: `combineStatus`, `scriptsAction`, `showPage`
  - l.800–910: `arrangeInspectorCommands`, `arrangeInspectorSections`, `bindInspectorSections`, consent body
- `ShareScrollView.java` in full.
- `ActualViewerSceneHostTest.java` l.466–525.
- The `webview_activity.xml` live regions.
- The E Settings layout's string references, and the `enable_tor_description` / `settings_tor_short` strings.
- Grep for `Btn.Disabled` usage: it appears only in `b_styles.xml:164` and `I2pVisitPresentation.java:41,53`.

**Measurement files read:** `round9-final-large-text-first-frame.txt` (192 lines), `dense-320x480-font200-limits.txt` (64 lines) and `nav-icon-only-limits.txt`. `NOT-RENDERED.txt` is empty.

**Current images inspected (`round9-final-frozen/`, full size)**
- **Viewer, loaded page:**
  - `clear-light-{ru,en}-font200-page_ready_tor`, `clear-dark-cs-font150-page_ready_tor`
  - `zorro-dark-es-font200-page_ready_tor`, `zorro-light-en-font200-page_ready_tor`, `zorro-light-ru-font200-page_ready_direct`
  - `clear-light-ru-compact320x480-font200-page_ready_tor`, `clear-light-cs-wide-page_ready_tor`
- **Viewer, inspector:** `clear-light-ru-font200-inspect_paused`, `clear-light-en-phone-inspect_paused`, `zorro-light-ru-font200-inspect_paused`, `zorro-dark-ru-font200-inspect_paused`
- **Viewer, other states:** `clear-light-en-phone-js_choice`, `clear-light-ru-font200-js_choice`, `clear-light-es-phone-i2p_limit`, `zorro-light-cs-phone-archive_recovery`
- **Core:** `clear-light-ru-5-PurlActivity` (411dp at 200%), `clear-light-ru-2-MainActivity` (wide rail)
- **Settings:** `clear-light-{ru,en}-5-SettingsActivity`, `zorro-dark-ru-5-SettingsActivity`, `zorro-light-en-0-SettingsActivity`
- **Saved:** `clear-light-ru-font200` (populated list), `zorro-light-es-phone-saved-transfer`
- **Names:** `zorro-dark-cs-font200-names`
- **Library and live transfer:**
  - `zorro-light-{ru,en}-phone-send-setup`, `zorro-dark-en-phone-send-setup`, `clear-light-en-phone-send-setup`
  - `clear-dark-ru-phone-send-live`, `zorro-light-cs-phone-receive-expired`
  - `clear-light-ru-font200-raw`, `clear-light-en-phone-raw`, `zorro-light-cs-phone-raw`
- **Route sheet:** `clear-light-es-0-forced-onion`
- **Consent:** `clear-light-ru-compact320x480-font200-js`

**Originals compared**
- B round 6: `viewer_largetext__phone-font200-light`, `viewer_inspector__phone-light`, `viewer_inspector__phone-font200-light`, `viewer_js_consent__phone-font200-light`, `settings_largetext__phone-font200-light`
- E round 6: `viewer_largetext__phone-font200-dark`, `send_setup__phone-light`, `settings__phone-light`
- E round 6 light: `viewer_inspector__phone-font200-light`

**Not verified this round**
- **Viewer dialogs and entries:** the console pane, the save/archive dialog, and the archive-child Links confirmation/launch. No frozen frame exists for any of them.
- **Saved:** the overflow PopupMenu. It is not host-renderable, and I did not re-read its source this round.
- **Library and live transfer:** Select, Post and opaque in most cells; the live offer; Receive setup; the chooser.
- **Secondary:** About and the Guide.
- **Modes and locales:** most skin × mode × locale pairs.
- **Legacy renders:** the `renders-bound` set.
- **Runtime:** none. That covers the notices scrolling inside a window beside the WebView, the pill and route-line clicks, the details toggle, TalkBack, live regions, insets and native states.
- **Host renders:** the page area is blank in host frames, so every page percentage is geometry, not content.

## 2. Scores

| Dimension | B Clear | E Zorro |
|---|---|---|
| Visual quality / modernity | 8.7 | 8.6 |
| Simplicity / UX | 8.5 | 8.4 |
| Accessibility (presentation only) | 8.2 | 8.2 |
| Adaptive layout | 8.3 | 8.4 |
| Craft | 8.3 | 8.1 |
| Feature completeness / fidelity | 8.1 | 8.3 |
| **Overall** | **8.3** | **8.3** |
| Floor | 8.4 | 8.3 |
| **Result** | **REWORK** (below floor) | **Floor met numerically; batch REWORK** |

**Change from round 8:** B stays at 8.3 and E goes from 8.2 to 8.3.
- **Gains:** J1 and J2 are fixed, the type is restored and B's combined pill exists.
- **B is held back** by newly inspected misses of B's own rules (K1, K2).

## 3. Findings

### A. Round-8 findings, rechecked

| Round-8 finding | Status now | Evidence |
|---|---|---|
| **J1** Page squeezed at large text | **Corrected** | `PAGE_SHARE_LARGE` is now 0.60 (`ViewerPresentation.java:28,73`). The snap is in `ShareScrollView.java:47–51,61–89`. The page now gets 43% of the stage in `clear-light-ru-font200`, about 67% in en, 66% in `zorro-dark-es-font200` and 79% in `zorro-light-en-font200`. Both 200% templates keep about 50%. The type is restored: no 12sp overrides remain in `showPrivacy` (l.170–174 only tighten the padding). B's combined pill is at l.573–584, and the route keeps `accessibilityLiveRegion="polite"`. The test floor is 38% (`ActualViewerSceneHostTest.java:503`), while the handoff says 40%; the measured minimum is 41%. |
| **J2** Inspector commands and B sections | **Corrected** | At ≥ 1.3, `arrangeInspectorCommands` (l.813–841) moves the commands ahead of the queue. In `clear-light-ru-font200` and `zorro-*-ru-font200`, Step/Drop/Run come straight after the paused summary, as in the E 200% template. B's sections stack vertically and are whole, with the check kept (l.847–856). E's Drop now breaks as "Откло-нить" with a hyphen. |
| **J3** B inspector hierarchy / disabled Load | **Corrected where it was applied** | `clear-light-en-phone-inspect_paused` shows a filled Step, an outlined Drop with the trash icon and a text-style Run, which matches the B template. In `clear-light-es-phone-i2p_limit`, the disabled Load has a 2dp boundary and an hourglass. **The same rule is not applied elsewhere (K1).** |
| **J4** Wide rail clips "Сохранённое" | **Corrected** | `clear-light-ru-2-MainActivity` shows the label whole. |
| **J5** B large-text navigation | **Corrected** | `clear-light-ru-5-PurlActivity` keeps the selected "Очистка" label. The 320dp icon-only cells are a stated, measured limit. |
| **J6** Details label ignores toggle state | **Corrected per the source** | `detailsAction` (l.203–211) sets the label from the details visibility. The runtime toggle is unverified. |
| **J7** 320×480 at 200% | **Stated limit, slightly worse** | 6 of 8 leads are cut (B cs/es/ru, E cs/es/ru), against 5 of 8 in round 8. In `clear-light-ru-compact320x480`, "Предупреж/дение" also breaks mid-word **without a hyphen**, and the warning icon and chevron fall at the cut. The lead text lacks the hyphenation that the inspector and dock now use. |
| **J8** E "Cancel" as a blue outlined pill | **Corrected** | In `zorro-light-es-phone-saved-transfer`, Cancelar is now a plain link-coloured label. |

### B. The forms-notice trade-off, and whether a new human decision is needed

- **What is measured:** at 200%, the forms notice is wholly below the first frame in all 16 Tor loaded-page cells. It is reachable by scrolling the notices window, and the scrollbar is always drawn. Its visibility rule, commands and consent are unchanged.
- **Enable JavaScript stays reachable** through the drawn, clickable pill in both skins (asserted at test l.504–509).
- **SPEC check:**
  - B-3 (l.247, l.252) requires "a visible limitation notice" and "an adjacent option". The notice persists and remains adjacent to its own commands.
  - Neither SPEC nor U-3.7 defines first-frame placement.
  - Both 200% templates show no forms notice in their first frame.
- **My judgment:**
  - The current option (1) is consistent with the approved contract and the templates. It needs **no new SPEC amendment**.
  - Option (2), a compact forms presentation, *would* need explicit approval, because U-3.7 excludes the forms notice. I do not recommend it.
  - Option (3), a lower page floor of about 30%, is a design parameter rather than a SPEC change, but it gives up the J1 gain.
- **Remaining runtime gate:** whether the nested notices scroller beside the WebView scrolls reliably to a forms notice taller than its own window (for example, E en at 200%, where the window is about the DNS card's height).

### C. Findings that need correction (new from inspecting more groups)

**K1. B's disabled-action rule is applied to one control only (B fidelity and accessibility; E counterpart).**
- **Rule:** B `DESIGN.md:219–220` says Btn.Disabled has "own tokens, a 2dp boundary (≥ 3:1), a lock or other state icon inside, and a visible reason". `B.Btn.Disabled` exists (`b_styles.xml:164`) but is used only in `I2pVisitPresentation.java:53`.
- **B images:**
  - `clear-light-en-phone-raw` and `clear-light-ru-font200-raw`: Keep is a pale filled pill with no boundary or icon. Send live and "Links — open online" are thin grey outlines.
  - `clear-light-en-phone-send-setup`: Receive later is the same.
  - The reasons are visible, so no feature is lost. But the pale Keep fill on the pale bar is unlikely to meet the 3:1 boundary.
- **E counterpart:** the E template (`send_setup__phone-light`) uses a dashed outline with an hourglass. `zorro-light-cs-phone-raw` (Uchovat / Odeslat živě / Odkazy) and `zorro-*-send-setup` (Receive later) use a muted solid outline instead.
- **Needed:** apply each skin's disabled token to every disabled action that has a reason, with ids, enabled flags and listeners untouched. Assert the boundary and icon in the Library and Send host tests.

**K2. B's large-text Settings template is not implemented (B fidelity and adaptive layout).**
- **Template:** `settings_largetext__phone-font200-light` drops the 40dp leading icon tile, so the title and description use the full width, with the switch beside them.
- **Current:**
  - `clear-light-en-5-SettingsActivity` keeps the icon column, leaving about 50% of the width for text. "Viewer pages / go through Tor. / Slower, and some …" makes each row roughly twice the template's height.
  - `clear-light-ru-5` is worse: "Страницы в / просмотре / идут через Tor."
  - The handoff observed this and did not change it.
- **Needed:** at ≥ 1.5, hide the leading icon tiles (description and switch semantics unchanged) and keep the existing "Details" links, which are app features. Measure again in ru/cs.

**K3. E craft defects at 200%.**
- In `zorro-dark-ru-5-SettingsActivity`, the italic section heading breaks mid-word with no hyphen: "Конфиденци / альность и / сеть".
- In `zorro-light-ru-font200-page_ready_direct`, the "Утечка WebRTC: Не / проверено" check line wraps back under its icon, without a hanging indent. The Direct header is about 33% of the screen.
- In `zorro-dark-cs-font200-names`, an empty, bordered list container is drawn as a blank bar above "Žádné".
- At 200%, E's Drop loses the template's ✕ icon.

**K4. Minor fidelity and copy gaps (not blocking on their own).**
- **B js_choice panel:** the title "JavaScript with Tor" is drawn at body weight (`clear-light-en-phone-js_choice`). At 200%, its "Review JavaScript choice" button is below the fold. This is a stated limit.
- **B inspector sections:** at 200% they are a vertical full-width segmented stack. The template wraps them as chips. This is acceptable (whole labels and the check are kept) but less faithful.
- **E Settings JS description:** it uses the legacy `enable_tor_description`-family text. It omits the E template's "Tor and I2P viewers ask first, with off recommended", which B shows. Confirm the intended string.
- **B lead wrapping:** at 200% the B lead wraps short of the available width, because of the balanced break strategy (`clear-light-ru-font200`).

### D. Authority and feature check

Source read for this round found **no change** to any route, consent, lease, reader, worker, storage, clock or retirement owner:
- The round-9 code changes child order, orientation, weights, padding, visibility, text, descriptions, accessibility-action labels and `ShareScrollView` measurement only.
- The added clicks forward to the existing toggle.
- The scripts pill forwards to the existing guarded command (l.591–601).

The approved choices are intact in the frames I inspected:
- the neutral archive recovery plus Import again (`zorro-light-cs-phone-archive_recovery`);
- the compact warning, with the full text as its description;
- the pill as the JS entry;
- the I2P state order, Stop and Cancel/Load.

I found no feature removal in the inspected groups:
- Saved: topics, groups and per-item overflow.
- Live transfer: Send setup, route, consent, progress, Cancel and Expired/Close.
- Library: Raw Keep/Delete with its reason, Send/Links with their reasons, and limits.

The Saved overflow and confirmed Delete, the console, the save dialog and the archive-child confirmation still have no image evidence.

## 4. Final design verdict

**REWORK.** B 8.3 is below 8.4. E reaches 8.3, but the whole-batch fidelity requirement is not met because of K1 in both skins and the K3 craft defects. Round 9 genuinely fixes the large-text viewer and inspector, so the remaining work is narrow and presentation-only:
1. **K1:** apply each skin's disabled token to all disabled actions that have a reason.
2. **K2:** implement B's large-text Settings arrangement.
3. **K3:** add hyphenation, the hanging indent and empty-container handling for E (and for the dense B lead in J7).
4. **K4:** resolve the copy and title-weight items.
5. **Evidence:** provide frozen frames for the console, the save dialog, the archive-child confirmation and the Saved overflow (or a source-anchored composition of them), in both skins and modes and at 200%.

No new SPEC amendment is needed for the current forms-notice placement (§3B).

This is the third consecutive REWORK since the round-6 reassessment, so the workflow's mandatory reassessment applies before round 10. On the evidence, the reassessment should confirm that the approach is converging and that the remaining work is confined to K1–K4 and the missing evidence. This verdict grants no runtime, device, TalkBack, Astra/high, final-implementation or integration approval.