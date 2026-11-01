# P-054 layout round 5 (Sonnet 5.5, medium) — completed implementation handoff

**Completion pass.** The first round-5 packet is preserved unchanged in `sonnet-round5-intermediate.md` (evidence `round5-intermediate-*`, frozen
renders `round5-intermediate-frozen/`). This file now describes the final source. The earlier "possible incompatibility" was investigated:
the B checklist and Network details are **supported by existing observation and implemented**; three genuine choices remain for the human in
[round5-compatibility-proposal.md](round5-compatibility-proposal.md). Nothing below is a score.

Claude Code owned all design, implementation, correction and host validation. This is **not a score, not acceptance and not
runtime verification**. Host-only (JVM/Robolectric renders, assembly, lint, test-APK packaging). No emulator, phone, ADB, install,
connected/instrumentation run, `test-local.sh`, native Tor/I2P probe, commit, reset, checkout, stash, push, branch or worktree
change, SPEC edit or original-reference edit occurred. Thresholds for the independent review are unchanged: B >= 8.4, E >= 8.3.
Previous actual Opus round 4: **B 7.9 / E 7.6, REWORK** ([verbatim](opus-round4.md)). Round 6 remains available.

## 1. Correction map to Opus round 4

| Opus 4 finding | Cause found in source/pixels | Round 5 change | Evidence |
| --- | --- | --- | --- |
| D1 E compact Clean dock hides the result (ru/cs, es at 200%) | `Flow` chain + `setMaxElementsWrap(2)` only caps a row; wrap-content labels wrapped 1–2 per row | `e_clean_dock.xml`: `Flow` replaced by an equal-column `GridLayout` (`clean_dock_grid`, 4 columns, max 720dp). `PurlActivity`: fontScale >= 1.3 and width < 600dp -> true 2x2 with 40dp icons on a tall screen; on a short one (< 600dp tall) one row of 44dp icons whose labels remain content descriptions + tooltips | `ActualCoreScreensHostTest.assertResultVisible` (new): per locale/profile/skin, the cleaned link's first line is above the dock, grid column count (2 or 4), dock <= 45% (20% short), every dock item >= 48dp and on screen. Images: `zorro-dark-ru-3`, `zorro-light-es-1`, `zorro-light-cs-2` |
| D2 compact viewer states show no action, unreadable host | No pinned action; recovery buttons below the fold; two-row dock took ~40%; overline took a line so the host was middle-ellipsized | New `viewer_state_bar` (all four webview layouts) between stage and task bar. XML-moved `tor_retry`, `tor_load_page`, `viewer_close` into it; `ViewerPresentation.pinI2pActions` re-parents I2P Start/Cancel/Load/Check (parents only; ids, listeners, enabled flags and visibility owners unchanged; `I2pVisitPresentation.apply` now receives the viewer root). Side by side up to two actions (always when dense), stacked otherwise. "Dense" (fontScale >= 1.3 and < 600dp tall): task bar one row of 48dp icon targets (labels -> description/tooltip), no overline, 16sp host title wrapping before ellipsis, 13sp status lines, no dangling separators, compact 12sp/3-line bar buttons (complete label, no truncation), Zorro count badge on the corner | Scene test (896 renders): pinned bar between stage and task bar; each required action is a child of the bar, visible, >= 48dp, on screen, with a complete un-ellipsized label; state scroller keeps >= 72dp of content; unchanged bounds/reachability/dock label asserts. Images below |
| D3 template fidelity (blocked/I2P/archive) — see also §3a | missing composition features | **Blocked** (both skins): severity panel — Clear tonal red with error icon, Zorro red-outlined stop bubble; with no page, "Page blocked" heading and "There is no direct fallback. No page request was sent." footnote (new strings, 4 locales). **I2P (B)**: progress is now a Material `LinearProgressIndicator` (the style was applied to a plain `ProgressBar`, so the Material track never drew); disabled B outlined buttons are now muted (`b_btn_outlined_fg/stroke` state lists); pinned Cancel/Load bar. **Archive**: header overline "Saved page" (`WebActivity.archiveCommittedChanged`) | scene images; fixture asserts |
| C1 details-over-blocked fixture shows "Loading…" | fixture did not hide `activity_web_view_loading` for `DETAILS_OPEN_BLOCKED` | fixture fixed; Retry now pinned so the sheet cannot cut it | `clear-light-en-phone-details_open_blocked`, `…es-wide-…` |
| C2 Saved populated is adapter-only | bare RecyclerView | `ActualSavedPopulatedHostTest` inflates the **complete production layout** (header, search, transfer, topic chips, list, bottom navigation) and binds the production `AddressRecycleAdapter`/`AddressTopicRecycleAdapter` as `AddressBookActivity` does (synthetic unmanaged records). Production: empty description no longer reserves a blank line; the type icon sits **inside** the destination chip for B and now also for E (direction-explicit drawable) | 64 renders; assert header/search/topic filter laid out, chip icon exists and has size, 48dp row commands, overflow Open/Delete forwarding |
| C3 Library Raw inconsistent | fixture quota said "Pending: 0 bytes" with a 1.79 MB pending page; Keep disabled with no reason | fixture quota = sum of pending item lengths. Production: Raw shows "Keep and Send stay unavailable until the saved page has been displayed completely on this device." while not ready (new string, 4 locales); `library_quota`/`live_bytes` use locale grouping (`%,d`) | `clear-light-en-phone-raw`, `zorro-dark-ru-phone-raw` |
| Item: Send disabled looked enabled in B | `B.Btn.Outlined` colours were not state lists | `b_btn_outlined_fg`/`_stroke` | raw image |

Original owners untouched: route/lease/native, Tor/I2P controllers, consent, renderer/WebView, reader/worker/clock/retirement,
storage/Realm, cleaning, address-book DAO. Every moved or new control is a presentation mapping over an existing command.

## 2. Source / artifact / render identity (FINAL)

- Final source manifest (1132 files: app/src, appearanceHost/src, app/build.gradle, appearanceHost/build.gradle, settings.gradle, libs.versions.toml):
  `.scratch/P-054-layout-rounds/round5-final-source-manifest.sha256`; digest `bbd48b461849916b2658a7f3f9c5c7e807d67769426a43593854a6e78158ffb5`
  (`round5-final-input-digest.txt`). Recomputed after the chain: identical.
- Debug APK `52da07d0b20fafa437b37730009c0d5f99b0e255838bf195cb31b3cec3d0ea13`; release-unsigned `190284211e6b6d458f1f8ce123f80119c57e2e843169c7d166de15c012858bff`;
  androidTest (packaging only) `629f66f152fbfa51caa6d77209c3a9ecc0b7f377015adc63e0f7f71280b70875` (`round5-final-artifact-sha256.txt`).
- Frozen final renders: `.scratch/P-054-layout-rounds/round5-frozen/` (896 scene / 64 Saved / 192 consent / 1024 Library / 385 secondary / 240 core / 192 route-sheet / 1344 resource); inventory `round5-final-render-inventory.txt`.
- Preserved: round 4 (`round4-frozen/`, round4-final-* logs), intermediate round 5 (`round5-intermediate-*`, source digest `430068ad…ab13`, debug `7320808e…`), first-chain `round5-chain1-*`.

## 3. Commands, logs, results (sequential, JDK 25, offline, `--no-daemon --max-workers=1 -Xmx2g`, Go 1.26.9 pin)

| Stage | Result | Log / XML |
| --- | --- | --- |
| Focused app host (`-PpurlAppearanceHost=true`, `*Appearance* *ArchiveChildRoute* *ExplicitVisitIntentHost* *Actual*HostTest*`) | exit 0, **40 tests / 15 classes, 0 failures** | `round5-final-focused.log`, `-focused-xml/` |
| `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true` | exit 0, 4 tests, 0 failures | `round5-final-resource.log`, `-resource-xml/` |
| Ordinary `:app:testDebugUnitTest` | exit 0, **1260 tests / 110 classes**, 0 failures/errors/skips (+`ViewerChecklistTest` 5, +I2P step assertions) | `round5-final-ordinary.log`, `-ordinary-xml/` |
| `:app:assembleDebug`, `:app:assembleRelease` | exit 0, exit 0 | `round5-final-debug.log`, `-release.log` |
| `:app:lint` | exit 0, **0 errors, 924 warnings** (940 at round 4; none suppressed) | `round5-final-lint.log`, `app/build/reports/lint-results-debug.xml` |
| `:app:assembleDebugAndroidTest` (packaging only) | exit 0 | `round5-final-androidtest.log` |
| Exclusion | no diagnostic-source-set strings in any debug/release DEX; `git diff --check` clean | this run |

Failed/superseded attempts (all kept): everything listed in the intermediate packet, plus `round5b-scene1/2.log`, `round5b-actual1/2.log` (completion-pass iterations, all exit 0; they
drove the E "no-icon" checklist fix: `e_ic_none` is a blank glyph, replaced by `e_ic_remove`). No completion-pass attempt failed to compile; nothing was relabelled.

## 3a. Completion pass: what was added (all presentation/observation-restating; no authority change)

- **Route checks list (B and E):** `ViewerChecklist` (pure) restates the observations `WebActivity.updateNetworkDisplay` already reads (engine state, verified transport, matching lease, route
  failure, page outcome); unreached steps read "not checked". Drawn by `ViewerPresentation.showChecklist` with skin icons and a spoken state per row.
  **I2P:** `I2pVisitDisplay.step` (over the existing `phase`) -> six rows. Unknown/inactive stages draw nothing. JVM tests assert the mapping never marks an unreached step done.
- **Network details row** in the blocked/connecting panel forwards to the existing Details command.
- **B pills:** glyph prefixes stripped and replaced by severity icons (check/error/hourglass/globe/none, code icon on scripts). **E:** no dangling separator after a reasoned route line; mascot on a blocked page (not at dense size).
- **E I2P:** disabled Load is the dashed hourglass button (restored when enabled). **E Send/Receive:** joined segmented control with check icon (tap cannot flip the visual selection).
- **B Visit:** check icon on the selected route segment. **Saved:** tonal type chips (web/onion/I2P) with the icon inside, both skins.
- **Host fidelity:** the viewer scene fixture now attaches each scene to the host window so relative compound drawables (button icons) resolve like production.

## 4. Actual images inspected (final or immediately-preceding code; viewed at full size)

- Clean: `zorro-dark-ru-3`, `zorro-light-es-1` (PurlActivity, 2x2 and icon row), `zorro-light-cs-2` (wide); previous failing `zorro-dark-ru-3` compared.
- Viewer scenes: `clear-light-en-phone-{tor_blocked,i2p_connecting,details_open_blocked,archive_recovery}`, `zorro-light-en-phone-{tor_blocked,i2p_limit}`,
  `clear-light-cs-compact-tor_blocked`, `zorro-light-ru-compact-i2p_limit`, `zorro-dark-ru-compact-page_ready_tor`, `zorro-dark-cs-compact-tor_blocked`,
  `zorro-light-es-compact-tor_blocked`, `clear-dark-ru-compact-i2p_connecting`, `clear-light-es-wide-details_open_blocked`, `zorro-light-en-compact-i2p_idle`/`_connecting` (intermediate).
- Saved: `clear-light-en-phone`, `zorro-dark-en-phone`, `zorro-light-es-compact320x480-font200`. Library: `clear-light-en-phone-raw`, `zorro-dark-ru-phone-raw`.
- Originals compared: B round-6 `viewer_blocked` (phone, font200), `i2p_visit`; E round-6-light `viewer_blocked`.
- Locales seen: en, cs, es, ru. Dark: Zorro Saved/Raw/compact; B dark compact I2P. **Not opened:** most of the 2,800 images (most dark-mode es/cs, Names, Guide, Sharing,
  consent re-checks, Send/Receive progress, Select/Post). Asserts cover geometry for all scene renders; pixels were inspected only for the list above.

Completion-pass images also viewed: `clear-light-en-phone-{tor_blocked,tor_connecting,i2p_connecting}`, `zorro-light-en-phone-{tor_blocked,i2p_connecting}`, `zorro-dark-cs-phone-i2p_connecting`,
`zorro-light-ru-compact320x480-font200-tor_blocked`, `clear-dark-ru-compact-i2p_connecting`, Library `zorro-light-en-phone-send-setup`, Saved `clear-light-es-phone`, original B `archive_recovery`/`addressbook`, E `i2p_visit`.

## 5. App / design feature map (changes only)

Retry connection, Load page, Close viewer, I2P Start/Cancel/Load/Check-stop, Reload/Save/Inspect/Details, Tor/I2P/archive notices, DNS warnings, Stop I2P/names/route
details, Keep/Delete/Send/Links, Saved search/topics/open/overflow/delete, Clean Copy/Share/Save/Open: all still present with their original ids/listeners. Dense
screens show the task bar and Clean dock as icon rows (a design trade-off for < 600dp tall + large text); content descriptions are unchanged and tooltips added.

## 6. Remaining issues, limits and decisions

- **Human decisions (see round5-compatibility-proposal.md):** (1) Saved cards: single ⋮ as in the templates vs today's ⋮ + direct Delete (androidTest `address_remove` refs); (2) archive recovery
  "Online visit cancelled" heading / "Import again" (needs a cancelled fact or a neutral heading); (3) B "JavaScript off ›" chevron (no script-toggle command exists).
- Wording differences from the templates that follow from honest facts: a Tor timeout is `State.FAILED`, so the first check reads "Tor service not ready" and the next two "not checked"; the I2P
  bootstrap/cached-peers/peer-admission phases are one row.
- Still not matched: B header chevron/overflow/path line and stage heading "Connecting: <step>"; E button icons on Retry/Close (production buttons carry icons only where the layouts declare them); Saved topic repeated on
  every card; archive recovery dock still offers Reload; E wide/compact masthead wrap; compact 320x480@200% first frame is status-heavy (action pinned, rest scrolls); Saved/Library headers wrap to 2–3 lines at 200%.
- Fixtures: production layouts/presenters with synthetic inputs; no WebView content, native engine, route, lease or network. The checklist/progress inputs in scenes are fixture values (the progress frame is a fixed 40% track).
  Library Raw cannot show "Display page" (needs a native raw engine). Consent builders are mirrored. Host attach is a window, not a real system-inset/BottomSheet environment.
- No runtime: `syncScene`/`redrawChecklist` timing on a device, I2pVisitActivity step updates, lifecycle, TalkBack, device hyphenation, real dialogs, native Tor/I2P admission are unrun. Final Astra/high review,
  device acceptance and integration are unrun. Host checks do not supersede REWORK. No score is claimed.

Next: root sends this packet to a fresh Opus 5.5 medium (round 5 review) after relaying the three decisions to the human. Round 6 remains available.
