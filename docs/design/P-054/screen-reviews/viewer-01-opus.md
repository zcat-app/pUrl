# WebActivity and connected UI: P-054 cycle 1 review (B Clear and E Zorro, host only)

## 1. Verdict

**REWORK. TARGET NOT MET.**

Several required design and app features are missing in the actual current frames and source. One key state, the empty import entry, is not rendered faithfully by its host fixture. None of these items has been approved as an exception.

I only read sources and opened existing PNGs. I ran no build, test, emulator, device or ADB step, and no WebView, route, native Tor/I2P, file-picker (SAF), TalkBack, IME, insets, process-death or provider behaviour was observed. Nothing below establishes runtime behaviour. Executed host evidence comes only from root's verification (run16, run19, run20, assembly and lint); everything else in this report is source or image analysis.

## 2. What I inspected

**Instructions and handoff:** the guide (AGENTS/CLAUDE), `viewer-01-sonnet.md` in full, B `DESIGN.md` (lines 105–128, 210–255) and E `DESIGN.md` (lines 102–123, 203–233, 338–343).

**Production source (current copy):**
- `WebActivity.java`: 400–680 (onCreate, inspector and debugger wiring), 1190–1205, 2380–2440 (debug prompt), 2640–2800 (console, onion, archive commit and recovery).
- `ViewerPresentation.java`: 28–32, 60–305, 705–760, 840–962.
- `ArchiveLinksController.java` and `ConsoleCopy.java`: read in full.
- `layout/webview_activity.xml`: read in full. `e_webview_activity.xml`: grep only.

**Canonical app (read-only):** `app/src/main/res/layout/webview_activity.xml` (`web_url`, `add_address`) and `values/strings.xml`.

**Host test:** `ActualViewerSceneHostTest.java`, lines 30–53, 161–210, 348–500 and 819–843.

**Root-verified evidence (not mine):**
- run16: dialogs 640 frames, consent 560, ConsoleCopy 6/6, accessibility 2/2.
- run19: 1536 scene frames.
- run20: wide@200%, 256 frames, with 64 recorded open findings.
- Assembly and lint pass.

**Implementer-only claims, not verified by me:** the B button icon is a host-raster artifact; the E Cancel fill comes from a focus layer; wide@200% commands are reachable by scrolling; the consent/dialog fixtures mirror the production builders.

### Coverage

| Area | Original opened | Current opened |
|---|---|---|
| Page ready (Tor) | B `viewer__phone-light`; E `viewer__phone-dark`; E `viewer_largetext__phone-font200-dark` | `clear-light-en-phone-page_ready_tor`, `zorro-dark-en-phone-page_ready_tor`, `zorro-dark-es-font200-page_ready_tor` |
| Blocked | B `viewer_blocked__phone-light`, E `viewer_blocked__phone-dark` | `clear-light-en-phone-tor_blocked`, `zorro-dark-en-phone-tor_blocked`, `clear-light-cs-font200-tor_blocked`, `zorro-light-ru-compact320x480-font200-tor_blocked` |
| Inspect / debugger | B `viewer_debugger__phone-light`, E `viewer_inspector__phone-dark` | `clear-light-en-phone-inspect_paused`, `zorro-dark-en-phone-inspect_paused`, `clear-light-es-compact320x480-font200-inspect_paused`, wide200 `clear-light-ru…`, `zorro-dark-cs…` |
| Import entry | B and E `archive_empty__phone` | `clear-light-en-phone-archive_empty`, `zorro-dark-en-phone-archive_empty` |
| Open online? | E `archive_open_online__phone-dark` | `zorro-dark-en-phone-archive-confirm`, `clear-light-ru-compact320x480-font200-archive-confirm` |
| Debug prompt | E inline (inspector) | `zorro-dark-en-phone-debug-prompt` |
| Console | E `viewer_console__phone-dark` | `zorro-dark-en-phone-console` |
| JS consent | E `viewer_js_consent__phone-dark` | `zorro-dark-en-phone-js` |
| Save sheet | B `viewer_save__phone-light` | `clear-light-en-phone-save` |

**Gaps I did not open:**
- Dialogs: info/archiving result, archive-links list, legacy-unused-delete, forms, native-js, onion, i2p-js.
- B consent originals.
- Other views: Details sheet, `ARCHIVE_RECOVERY`, I2P scenes, the wide 100% profile, the B console.
- Locales and dark mode: readable cs/es dialogs and dark B.

These gaps do not change the verdict, because the blocking items below are proven independently of them. They must be covered before any PASS.

## 3. Preservation map

**Preserved (source-level):**
- Console Copy (SPEC B-5a): exactly the displayed `consoleLogItems`, whole-log refusal above 65,536 UTF-16 units, the sensitive flag on API 33+, an "unconfirmed" result with no retry, and the button disabled while empty (`ConsoleCopy.java:23–114`, `WebActivity.java:2679–2683`).
- Consent and route owners are unchanged.
- Archive-child route radios keep their ids, stale-token guards and one-use launch (`ArchiveLinksController.java:124–153`).
- The canonical confirmation text stays the selectable message.
- The debug prompt keeps its three answers and never decides by time (`WebActivity.java:2403–2418`).
- The Links button is disabled when no document is loaded (`ArchiveLinksController.java:39–40`).
- Live regions are back to 8/8 (implementer fix 4, accepted).
- The compact DNS warning plus full Details text, and the E 200% folded status band, both match the E large-text original.

**Not preserved or not established:**

| # | Item | Status |
|---|---|---|
| P1 | Full visited URL visible by default (canonical `web_url` is always shown, one line; B shows a path line; both originals show a ⌄ disclosure) | **Lost.** `web_url` is `gone` (`webview_activity.xml:3`) and only the host is shown. The tap target has no visible affordance; neither layout has a header chevron. |
| P2 | B debugger bar: a pinned row of Step oldest / Drop oldest / Run all / Reload (B DESIGN:115, 221) | **Lost.** Commands are an inline Flow (`webview_activity.xml:45–50`) and fall below the task bar at wide@200% (run20, 16 cells). |
| P3 | 60-second prompt inline at the top of the Debugger section, Keep waiting primary, bar hidden meanwhile (B DESIGN:116; E DESIGN:112 and image) | **Lost.** It is a modal AlertDialog (`WebActivity.java:2403`). The implementer's "kept modal" is not an approved exception. |
| P4 | Import-entry illustration (E DESIGN:214, 226: `mascot_calm` above the banner on empty states; B folder disc) | **Lost at the main phone profile in both skins.** `IMPORT_ILLUSTRATION_MINIMUM_DP = 500` (`ViewerPresentation.java:31, 135–136`) hides it on a 411×891 phone; see both `*-en-phone-archive_empty` frames. |
| P5 | Actual empty-import state rendering | **Not established.** The fixture contradicts production on three points (finding B4). |
| P6 | E blocked `mascot_stop` on its octagon spotlight; Retry glyph (E DESIGN:217) | **Lost in the current frame.** The mascot has no octagon, and "Retry connection" wraps without its icon. |
| P7 | Consent framing: the E "Your choice · This viewer only" label and the ✓ on Keep off | **Missing** (`zorro-dark-en-phone-js`). |
| P8 | Archive confirmation | Route icon row and the Open-online globe are missing; the label sits under the title; E Cancel draws a brown fill (implementer-admitted, undiagnosed). |

**Prior admissions:**
- Inspect commands below the fold at wide@200%: confirmed, unresolved (P2).
- I2P notices below the first frame: belong to the I2P unit; not assessed beyond the shared panel.
- E badge "37" over the Inspect glyph: confirmed at wide@200% **and** compact 320×480@200%, not only wide.
- Confirmation label order, missing route icon row and E Cancel fill: confirmed.
- Debug prompt kept modal: confirmed as a design-rule violation.
- B import note inside the card, and the missing B button icon (text sits off-centre with an empty slot): confirmed.

**New in this review:** P1, P4, P5, P6, P7, and the empty Console-log preview card (N1).

## 4. Scores (1–5; the original column is fixed from cycle 1)

| Dimension | B original | B current | E original | E current |
|---|---|---|---|---|
| Structure/hierarchy | 5 | 3 | 5 | 3 |
| Components | 5 | 4 | 5 | 4 |
| Spacing | 5 | 4 | 5 | 4 |
| Typography | 5 | 4 | 5 | 4 |
| Colours | 5 | 5 | 5 | 4 |
| Icons/illustration | 5 | 3 | 5 | 2 |
| State presentation | 5 | 3 | 5 | 3 |
| Complete visible/reachable content | 4 | 3 | 4 | 3 |
| 48dp named targets | 5 | 4 | 5 | 4 |

Notes on the scores:
- The original content scores are 4 because the designs omit some real app content, such as the route radios and the full checklist.
- The Save sheet, console, and B blocked/page-ready scenes are near-faithful. The low scores come from the header, debugger, import entry, blocked/consent decoration and badge.

## 5. Findings

### Blocking

**B1. The full URL is hidden and there is no disclosure affordance (both skins).**
- Source: `webview_activity.xml:3` (`web_url` gone); `ViewerPresentation.java:718–756`; no header chevron in either layout.
- Contract: the canonical layout shows `web_url` permanently, and both originals show a ⌄ (B also shows a monospace path line).
- Consequence: sighted users see only the host. Whether tracking parameters are still in the URL is invisible unless they discover an unmarked tap.
- Fix: draw the B path line by default with middle ellipsis, and add a ⌄/⌃ disclosure icon in both skins tied to the existing state description.

**B2. The B pinned debugger bar is missing, and wide@200% commands fall below the task bar.**
- Source: `webview_activity.xml:45–50`; `ViewerPresentation.java:866–904`.
- Image: wide200 `clear-light-ru-…-inspect_paused` (no Step visible).
- Rule: B DESIGN:115 and 221.
- Fix: move the existing Step/Drop/Run buttons (same ids and listeners) into a sheet-bottom bar with "oldest"-qualified labels plus Reload, so they stay in the first frame at every profile.

**B3. The debug prompt is modal instead of inline.**
- Source: `WebActivity.java:2394–2421`.
- Rule: B DESIGN:116 and the E inspector image.
- Fix: render the prompt as an inline "Still paused" panel at the top of the Debugger section, driven by the same `showDebugPrompt` owner. Keep Keep waiting primary, hide the bar meanwhile, and leave the snooze/cancel semantics unchanged. No SPEC change is needed.

**B4. The empty-import fixture is not production, and the real header is probably blank.**
- The test shows Save and asserts it visible (`ActualViewerSceneHostTest.java:484–491`); production hides it (`WebActivity.java:478`).
- The test forces `archive_source_category` visible (`:196`); production hides it while nothing is committed (`WebActivity.java:2774`).
- The test fakes the "Saved page" overline plus a filename (`:183`, `:200`); production would show "Preview" (`WebActivity.java:2778`) and an empty host title (`bindHeader`, `hostOf("")`).
- Both originals title this screen "Open a saved snapshot" / "Open snapshot".
- This is a source-derived conclusion; I did not execute anything.
- Fix: make the fixture follow `onCreate`'s import branch exactly, and give the empty-import state its designed title.

**B5. The import illustration is hidden on an ordinary phone.**
- Source: `ViewerPresentation.java:31, 133–136`.
- Images: `clear-light-en-phone-archive_empty`, `zorro-dark-en-phone-archive_empty`.
- Fix: base the threshold on actual free space after the command fits, not a fixed 500dp. Also diagnose the missing B button icon instead of assuming a host artifact: other B filled buttons draw their icons in the same raster.

**B6. E decoration losses.**
- Blocked mascot without its octagon, and Retry without its glyph (`zorro-dark-en-phone-tor_blocked`; E DESIGN:217).
- Badge "37" covering the Inspect glyph at 200% (wide200 and compact frames). This contradicts the comment at `ViewerPresentation.java:848`.
- Consent frames without the "Your choice" label and the ✓ on Keep off.

### Required minor rework

**N1. Empty "Console log" preview card.** The Inspector shows an empty card with no text (`webview_activity.xml:57`; both `*-phone-inspect_paused` frames). Reuse the console's existing empty text.

**N2. Archive confirmation details.**
- Put the label above the title, or draw it in a custom title view.
- Draw the route as an icon row separate from the canonical message; it can be a duplicate display row while the message text stays canonical.
- Diagnose the E Cancel fill: it currently reads as a selected or pressed state.

**N3. Smaller deviations.**
- B import note sits inside the card instead of outside it.
- Save uses a bookmark glyph where both designs use a save glyph. This is defensible, but should be stated.
- es 200% dock splits "Re-cargar" while the similar-length "Detalles" fits, so the split is possibly avoidable.

### Unverified risks (host scope)

- Consent and dialog frames come from fixtures that mirror production. Finding 2a shows they can diverge.
- Scroll reachability of the wide@200% commands is an implementer claim only.
- Live-region speech, focus order, IME, insets and `FLAG_SECURE` on the new dialog frames are untested.
- Nothing about device fonts or WebView providers follows from these host frames.
