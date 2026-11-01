# P-054 layout round 4 (Sonnet 5.5, medium) - intermediate SOURCE-ONLY handoff

Not a score, not the final report, not acceptance. Bash was unavailable for this stretch: **nothing was compiled, built,
rendered or run**. Every change below is unexecuted source and may contain compile or layout errors. No Git mutation,
no SPEC edit, no original-reference edit. The final `sonnet-round4.md` (mapping, results, render locations) is still to be
written after root's host run.

## State/viewport contract (opus-round3 C1) - done in source

- **Viewer, B and E, narrow and `layout-w600dp`** (`webview_activity.xml`, `e_webview_activity.xml`): `viewer_top` now holds
  only the header (close/title/URL). The route / page / scripts pills (`viewer_network_panel`, all ids kept), direct-check
  pills and every notice sit inside the one bounded `viewer_notices` scroller. That scroller gets a visible, always-drawn
  scrollbar and fading edge, so the cut-off warning is visibly scrollable.
  - E: pill text colours changed from masthead-light to ink, because the panel is no longer on the ink band.
  - Removed: the unbounded pills block above the cap.
- **State-driven allocation** (`WebActivity.syncBodyBudget`, called from `syncDetailsSheet` and `updatePageDisplay`): while the
  WebView is not displayed (connecting, blocked, Load pending, I2P controls) and no details sheet is open, the cap guideline moves
  45% -> 78%, so the primary recovery/I2P body gets the space instead of a blank page pane. It returns to 45% once the page is shown
  or for local snapshots. Only the guideline percent changes; the WebView, its parent and all owners are untouched.
- **Status/Close duplication**: the free-form "Status:" row is hidden until it has text (it duplicates the pills). `viewer_close`
  and `R.id.status` are kept unchanged because device tests and code use them; a header-placed Close is NOT done (see remaining).
- **Compact task bar** (`WebActivity.arrangeTaskBar`): labels use balanced breaking with syllable hyphenation instead of
  mid-word breaks. At fontScale >= 1.3 the same four views regroup into two rows of two (ids/listeners unchanged).
- **Clean dock (E)**: `e_clean_dock.xml` Flow got `@+id/clean_dock_flow`; `PurlActivity` sets `maxElementsWrap=2` at
  fontScale >= 1.3, an intentional 2x2 instead of the 3-row dock.

## Checklist status

| # | Item | Source status |
|---|------|---------------|
| 1 | Viewer allocation, tonal B pills, remove duplicate chrome | allocation, bounded scroller, B page/scripts tonal pills (`stylePagePills`, Java severity), status row hidden: done. **Not done:** B compact-host/full-URL disclosure, E host-title + "·" separators, Close moved to header, skinned consent icon/warning hierarchy |
| 2 | Compact E dock, mid-word labels | done in source (above); needs render check |
| 3 | I2P | stage heading `i2p_visit_stage` (live region), per-Load reason `i2p_visit_load_reason` when Load is disabled, Stop scope sentence (`i2p_visit_stop_shared`), Cancel/Check shown only when their existing enable flag is true, disabled B filled/tonal buttons now drawn muted (`b_btn_*` state-list colours). Enable logic untouched. **Not done:** a separate full-screen I2P scene (panel still lives in the viewer scroller, now with a 78% budget while no page); Route-details disclosure is still the existing button |
| 4 | B Send-kept tile | B tile `library_send_kept` (2x2 grid, stacked at large text). It only explains the review-first path (Toast, scrolls to the first kept item); no send, no auto-selection, review/raw/confirm untouched. Strings in 4 locales. **Not done:** expanded Limits render |
| 5 | E Send/Receive selector + grouped Tor/consent | segmented `live_direction_send/receive` (E, pre-start only): current segment `selected`; Send from Receive = existing `leaveLive` + hint; Receive is disabled with a stated reason in Send setup (needs LIBRARY state). Tor checkbox, readiness button/status and consent are grouped in one card "This session". B keeps its flat list with the Tor checkbox |
| 6 | Saved | overflow `address_more` (Open / Delete, both forward to existing handlers; direct Delete kept) in B and E. **Not done:** populated actual-adapter render fixture |
| 7 | Coverage | **Not done** except the new geometry test below; populated Saved, names-replace, expanded Limits, About NPE fixture work remain |
| 8 | Route sheet | `jumpDrawablesToCurrentState` for the radios; `b_radio_tint/text`, `e_control_tint` (disabled first) and `e_radio_text` so disabled mandatory options are muted |

## New/changed files (all under the worktree)

Java: `WebActivity`, `I2pVisitActivity`, `PurlActivity`, `PrivateLibraryActivity`, `AddressRecycleAdapter`.
Layouts: `webview_activity`, `e_webview_activity` (+ both `layout-w600dp`), `i2p_visit_activity`, `e_i2p_visit_activity`,
`e_clean_dock`, `address_book_item`, `e_address_book_item`, `route_sheet`.
Values/colors: `b_styles`, `e_styles`, `library_ids`, `library_strings` (4 locales), `appearance_strings` (4 locales),
new `color/b_btn_filled_{bg,fg}`, `b_btn_tonal_{bg,fg}`, `b_radio_{tint,text}`, `e_radio_text`; `e_control_tint` rewritten.
Test: `ProductionLayoutsTest.boundedNoticesKeepPrivacyAndRecoveryContentReachable` (4 locales x 320x480@200% / 411x891 /
900x600 land x 4 themes x 4 viewer states): pills inside the scroller, scroller height >= min(content, 96dp) and <= cap, last notice
reachable, task bar on screen, body height > 0, every task item >= 48dp.
**Honest limit:** that test uses the resource fixture, so the Java-only parts (`syncBodyBudget`, `arrangeTaskBar`, tint, I2P render)
are NOT exercised by it. It may well fail at 320x480@200% because the fixture does not run the 2-row regrouping; if so, that is real
evidence to act on, not a reason to relax it.

## Required host commands (root; sequential; JDK25 / ANDROID_HOME / Go as in the prompt, `--offline --no-daemon --max-workers=1`)

1. `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true` (compiles resources, runs the new test; view
   `appearanceHost/build/renders-bound`).
2. Focused app host: `:app:testDebugUnitTest -PpurlAppearanceHost=true --tests '*Appearance*' --tests '*ArchiveChildRoute*' --tests '*ExplicitVisitIntentHost*' --tests '*Actual*HostTest*'`.
   Expect possible updates: library tile count (`ActualLibraryStatesHostTest`), segmented/Tor grouping in live states.
3. Ordinary `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`, `:app:lint`, `:app:assembleDebugAndroidTest`.
4. Trailing whitespace: whitespace-only lines remain in `layout*/{b_part_bar_*,e_clean_dock,e_parameter_layout,visit_activity,e_visit_activity,guide*,about*,sharing_servers*,i2p_names*,bookmark_transfer*}.xml`
   (find with `grep -rnE '[ \t]+$' app/src/main/res --include=*.xml`; strip with `sed -i 's/[ \t]*$//'`); I could not edit them safely without a shell.

Likely compile/lint risks to check first: `Guideline.setGuidelinePercent` use, `Toast`/`Consumer` usage in `PrivateLibraryActivity`,
`LineBreaker` constants in `arrangeTaskBar`, unused-resource lint on any string I added, `MissingTranslation` (all four locales were added).

## Remaining work for the next stretch (needs the shell for renders)

- Full-scene I2P/viewer fixture and Java-tint rendering through a reusable presenter (not done); populated Saved render with a synthetic detached fixture;
  names-Replace and expanded Limits states; About NPE provider fix in the host test.
- B viewer compact host/full-URL disclosure and E host-title with "·" separators; Close in header; skinned consent dialog icon/hierarchy.
- Re-render and inspect images at 320x480@200%, 411x891, 900x700 in en/cs/es/ru for both skins; confirm the 78% budget and 2x2 dock visually.
- Device behaviour (BottomSheet, WebView, TalkBack, real system insets) stays an unrun runtime gate.

No incompatibility with the spec or the original owners was found in this stretch: the Send tile and E selector are navigation mappings, as the root notes state.
