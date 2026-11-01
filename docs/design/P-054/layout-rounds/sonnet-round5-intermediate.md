> INTERMEDIATE PACKET (preserved before round5 completion; superseded by sonnet-round5.md). Evidence paths renamed round5-final-* -> round5-intermediate-*.

# P-054 layout round 5 (Sonnet 5.5, medium) — implementation handoff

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
| D3 template fidelity (blocked/I2P/archive) | missing composition features | **Blocked** (both skins): severity panel — Clear tonal red with error icon, Zorro red-outlined stop bubble; with no page, "Page blocked" heading and "There is no direct fallback. No page request was sent." footnote (new strings, 4 locales). **I2P (B)**: progress is now a Material `LinearProgressIndicator` (the style was applied to a plain `ProgressBar`, so the Material track never drew); disabled B outlined buttons are now muted (`b_btn_outlined_fg/stroke` state lists); pinned Cancel/Load bar. **Archive**: header overline "Saved page" (`WebActivity.archiveCommittedChanged`) | scene images; fixture asserts |
| C1 details-over-blocked fixture shows "Loading…" | fixture did not hide `activity_web_view_loading` for `DETAILS_OPEN_BLOCKED` | fixture fixed; Retry now pinned so the sheet cannot cut it | `clear-light-en-phone-details_open_blocked`, `…es-wide-…` |
| C2 Saved populated is adapter-only | bare RecyclerView | `ActualSavedPopulatedHostTest` inflates the **complete production layout** (header, search, transfer, topic chips, list, bottom navigation) and binds the production `AddressRecycleAdapter`/`AddressTopicRecycleAdapter` as `AddressBookActivity` does (synthetic unmanaged records). Production: empty description no longer reserves a blank line; the type icon sits **inside** the destination chip for B and now also for E (direction-explicit drawable) | 64 renders; assert header/search/topic filter laid out, chip icon exists and has size, 48dp row commands, overflow Open/Delete forwarding |
| C3 Library Raw inconsistent | fixture quota said "Pending: 0 bytes" with a 1.79 MB pending page; Keep disabled with no reason | fixture quota = sum of pending item lengths. Production: Raw shows "Keep and Send stay unavailable until the saved page has been displayed completely on this device." while not ready (new string, 4 locales); `library_quota`/`live_bytes` use locale grouping (`%,d`) | `clear-light-en-phone-raw`, `zorro-dark-ru-phone-raw` |
| Item: Send disabled looked enabled in B | `B.Btn.Outlined` colours were not state lists | `b_btn_outlined_fg`/`_stroke` | raw image |

Original owners untouched: route/lease/native, Tor/I2P controllers, consent, renderer/WebView, reader/worker/clock/retirement,
storage/Realm, cleaning, address-book DAO. Every moved or new control is a presentation mapping over an existing command.

## 2. Source / artifact / render identity and preserved round 4 paths

- Final source manifest (app/src, appearanceHost/src, app/build.gradle, appearanceHost/build.gradle, settings.gradle, libs.versions.toml; 1129 files):
  `.scratch/P-054-layout-rounds/round5-intermediate-source-manifest.sha256`; digest (sha256 of that file)
  `430068ad8148ecaf31ac5f54335bff06c36efce2ad39165f6fdfef274db9a357` (`round5-intermediate-input-digest.txt`). Recomputed after the chain: identical (no edit during it).
- Debug APK `7320808e54cbafd924a89e3d8f58729bef2490577c30ec3c7c2900575495ab13`; release-unsigned
  `2a65b01d6c3b1efe6e14a2fe40e6ffa74a4a39c96630c2c70831983c9a7b26e7`; androidTest APK (packaging only)
  `629f66f152fbfa51caa6d77209c3a9ecc0b7f377015adc63e0f7f71280b70875` (`round5-intermediate-artifact-sha256.txt`).
- Preserved round 4: `.scratch/P-054-layout-rounds/round4-frozen/` (all eight render directories copied BEFORE any edit — 896/64/192/1024/385/240/192/1344 files,
  `source-manifest.sha256`, `round4-worktree.diff`, `untracked.txt`, Opus report) plus the unchanged round4-final-* logs/XML/digest and sonnet-round4 reports.
- Frozen round 5 renders (same eight directories, final chain): `.scratch/P-054-layout-rounds/round5-intermediate-frozen/`; inventory `round5-intermediate-render-inventory.txt`.
  PNG-list digests (first 16 hex of sha256 of `ls`): scene `5cb1ec071a601eca`, Saved `97ff222dff5ee094`, Library `af3f19d100108923`.

## 3. Commands, logs, results (sequential, JDK 25, offline, `--no-daemon --max-workers=1 -Xmx2g`, Go 1.26.9 pin)

| Stage | Result | Log / XML |
| --- | --- | --- |
| Focused app host (`-PpurlAppearanceHost=true`, `*Appearance* *ArchiveChildRoute* *ExplicitVisitIntentHost* *Actual*HostTest*`) | exit 0, **40 tests / 15 classes, 0 failures/errors/skips** | `round5-intermediate-focused.log`, `-focused-xml/` |
| `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true` | exit 0, 4 tests, 0 failures | `round5-intermediate-resource.log`, `-resource-xml/` |
| Ordinary `:app:testDebugUnitTest` | exit 0, **1255 tests / 109 classes**, 0 failures/errors/skips | `round5-intermediate-ordinary.log`, `-ordinary-xml/` |
| `:app:assembleDebug`, `:app:assembleRelease` (unsigned) | exit 0, exit 0 | `round5-intermediate-debug.log`, `-release.log` |
| `:app:lint` | exit 0, **0 errors, 934 warnings** (was 940; none suppressed/baselined) | `round5-intermediate-lint.log`, `app/build/reports/lint-results-debug.xml` |
| `:app:assembleDebugAndroidTest` (packaging only, nothing executed) | exit 0 | `round5-intermediate-androidtest.log` |
| Exclusion | no `hiddenRoutes`/`i2pFeasibility`/`scannerIsolation`/`dnsPrefetch`/`dnsSeed` strings in any debug or release DEX; `git diff --check` clean | this run |

Failed/earlier attempts kept under distinct names: `round5-core1.log` (real failure: cs 320x480@200% link hidden by the 2x2 dock, 549+79 > 538px — drove the
icon-row dock), `round5-core2.log`, `round5-scene1…4.log` (real failures: `i2p_visit_names` did not fit the window; first-frame strip 112px < 72dp for the 3-button I2P
blocked bar — drove side-by-side compact bar and smaller status text), `round5-saved1…5.log` (compile error `selected` redefinition; type icon absent in host because a
relative compound drawable does not draw on a detached view — fixed direction-explicitly), `round5-lib1.log`, `round5-focused1.log`, and the first full chain
`round5-chain1-*` (all exit 0 on the previous source; superseded after two real defects found by viewing images: Clear dock badge clipped at the right edge, and the 2-line
compact bar label cut "подключение" to "подклю-"). Nothing was relabelled as passing.

## 4. Actual images inspected (final or immediately-preceding code; viewed at full size)

- Clean: `zorro-dark-ru-3`, `zorro-light-es-1` (PurlActivity, 2x2 and icon row), `zorro-light-cs-2` (wide); previous failing `zorro-dark-ru-3` compared.
- Viewer scenes: `clear-light-en-phone-{tor_blocked,i2p_connecting,details_open_blocked,archive_recovery}`, `zorro-light-en-phone-{tor_blocked,i2p_limit}`,
  `clear-light-cs-compact-tor_blocked`, `zorro-light-ru-compact-i2p_limit`, `zorro-dark-ru-compact-page_ready_tor`, `zorro-dark-cs-compact-tor_blocked`,
  `zorro-light-es-compact-tor_blocked`, `clear-dark-ru-compact-i2p_connecting`, `clear-light-es-wide-details_open_blocked`, `zorro-light-en-compact-i2p_idle`/`_connecting` (intermediate).
- Saved: `clear-light-en-phone`, `zorro-dark-en-phone`, `zorro-light-es-compact320x480-font200`. Library: `clear-light-en-phone-raw`, `zorro-dark-ru-phone-raw`.
- Originals compared: B round-6 `viewer_blocked` (phone, font200), `i2p_visit`; E round-6-light `viewer_blocked`.
- Locales seen: en, cs, es, ru. Dark: Zorro Saved/Raw/compact; B dark compact I2P. **Not opened:** most of the 2,800 images (most dark-mode es/cs, Names, Guide, Sharing,
  consent re-checks, Send/Receive progress, Select/Post). Asserts cover geometry for all scene renders; pixels were inspected only for the list above.

## 5. App / design feature map (changes only)

Retry connection, Load page, Close viewer, I2P Start/Cancel/Load/Check-stop, Reload/Save/Inspect/Details, Tor/I2P/archive notices, DNS warnings, Stop I2P/names/route
details, Keep/Delete/Send/Links, Saved search/topics/open/overflow/delete, Clean Copy/Share/Save/Open: all still present with their original ids/listeners. Dense
screens show the task bar and Clean dock as icon rows (a design trade-off for < 600dp tall + large text); content descriptions are unchanged and tooltips added.

## 6. Remaining issues, limits and one decision for the human (not hidden)

- **Decision (possible incompatibility):** B `viewer_blocked` shows a "Why it is blocked" checklist ("Tor service started ✓ / transport did not become ready ✗ / page not loaded")
  and a Network-details card. The app has no verified per-step facts for such a list at the viewer; rendering them would assert unverified state. I did **not** add
  them; the existing route-reason text and Details command remain. If the human wants the checklist, it needs an explicit decision on which controller facts it may read.
- Still not matched to the templates: B vector severity pills and chevron/overflow header ("✓ Tor: Ready" glyph strings remain), "JavaScript off ›" control, B stage heading
  "Connecting: Establishing tunnels", E mascot and button icons on Blocked, E I2P dashed/hourglass Load and "Route details" row, archive "Online visit cancelled"/"Import again",
  E segmented "joined" control look, B Saved overflow still shows two icon buttons per card, B Visit selected-segment check icon, archive recovery dock still offers Reload.
- Compact 320x480@200% remains tight: Zorro status band still takes three lines and the first frame shows the status plus only the first lines of the DNS/limit panels (the
  action is pinned; the rest scrolls). Zorro masthead lines can start with a "·" separator when wrapped (phone width). Saved/Library headers wrap to 2–3 lines at 200%.
- Fixtures: scene/consent/Library/Saved renders use production layouts and presenters with synthetic inputs; no WebView content, native engine, route, lease or network exists.
  Library Raw cannot show "Display page" (needs a native raw engine). The I2P progress frame is a **fixture-only determinate 40% track** (production is indeterminate);
  details-over-blocked shows an empty white page pane (no WebView). Consent builders are mirrored.
- Zorro wide dock is 720dp max centered by design; icon row only applies < 600dp wide.
- No runtime: WebActivity/I2pVisitActivity lifecycle, `syncScene` timing for the new bar, BottomSheet/insets, TalkBack, device hyphenation, real dialog windows, native Tor/I2P
  admission are unrun. Final Astra/high review, device acceptance and integration are unrun. Host checks do not supersede REWORK. No score is claimed.

Next: root sends this packet to a fresh Opus 5.5 medium (round 5). Round 6 remains available if needed.
