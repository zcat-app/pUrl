# P-054 layout round 4 (Sonnet 5.5, medium) - intermediate SOURCE-ONLY handoff 2

Not a score, not the final report, not acceptance. This stretch had no shell: edits made after the last executed command
are **uncompiled and unrun**. Last executed (earlier, with Bash): `round4-compile1.log` exit 0, `round4-focused1.log` exit 0,
`round4-scene2.log` exit 0 (the draft scene test, since superseded below). Earlier failed probes: the original scene1 output is only in
transcripts (it was overwritten); its first failure was the compile error `offsetDescendantRectToMyCoords`, the second an
archive-scene dock assertion (hidden online-only items). Nothing here claims render or test success for the new edits.

## Production changes in this stretch (all unexecuted)

- `ViewerPresentation.arrangeTaskBar`: at fontScale >= 1.3 and width < 600dp the four dock items regroup into two rows of
  icon-beside-label chips (about half the old height). Wide screens keep the single row.
- `CustomTabsUtils.initChromeTabs`: null-guards `resolveInfo.activityInfo` (the probable About host NPE; all About ids exist in both layouts).
- `PrivateLibraryActivity`: kept-item chooser rows now carry `R.id.library_item` (so the host test counts real rows).

(Earlier in round 4, already compiled: `ShareScrollView` + `viewer_stage` allocation inside the real header/dock bounds, no absolute
guideline; `ViewerPresentation`/`I2pVisitPresentation` shared presenters used by `WebActivity`/`I2pVisitActivity`; B host-title + full-URL
disclosure; E ink status band with "." separators; `viewer_close` only offered in state scenes; skinned consent icon/body binder; real
`showSendChooser()` opening `session.open(item)`; E Send segment reusing it; E grouped Tor/consent card.)

## Test preparation (uncompiled)

- `ActualViewerSceneHostTest` corrected per the root note: required controls are listed PER SCENE (`requiredInScroller`) and a missing one
  fails; the dock hides Inspect/Details only in `ARCHIVE_RECOVERY` (asserted GONE there, asserted VISIBLE everywhere else); every button must be
  wholly inside the scroller window at some scroll position; the tautological label assertion is gone, replaced by: laid out, line count
  <= max lines, no ellipsis, no line wider than the box, and any continued line must end at whitespace/hyphen/soft-hyphen.
  Risk to read first: Robolectric may lack hyphenation dictionaries, so the "no mid-word break" assertion can fail for long Russian words; that
  would be genuine evidence to act on, not a reason to relax it.
- `ActualLibraryStatesHostTest`: new scenarios `library-limits` (clicks the real Limits toggle), `chooser-tile` (B tile -> real chooser dialog,
  counts real rows), `chooser-receive-send` (E Receive setup -> Send segment -> chooser), `chooser-empty` (real empty reason).
- `ActualSavedPopulatedHostTest` (new, `ui.addressbook`): the REAL `AddressRecycleAdapter` with six synthetic unmanaged records
  (Privacy 2 / Tor 2 incl. onion + i2p / untitled / Reading), group headers with counts, >=48dp overflow and delete targets, overflow menu
  forwards Delete to the existing confirmation (cancelled; nothing removed), 4 locales x 4 profiles x both skins/modes.
- `ActualConsentDialogsHostTest` (new): Tor-JS, I2P-JS, forms and onion consent through the skin dialogs, with the PRODUCTION
  `warnIcon`/`warnBody` binder. Honest limit: builder arguments mirror `WebActivity`'s (those builders live inside native-dependent methods).
- `ActualSecondaryScreensHostTest`: now FAILS if Visit/About/Guide/Sharing/Saved are recorded as unavailable (About NPE must be gone).
- `ProductionLayoutsTest`: added `names@confirm-replace`; the obsolete resource-only geometry test was removed (it assumed the old guideline layout and
  bypassed the presenter; replaced by `ActualViewerSceneHostTest`). `BOUND_STATES` now has 21 entries, the existing count assertion follows `.length`.

## Required host checks (root, sequential, after the slot returns; same flags as before, distinct `round4-*` names, keep every failure)

1. `:app:compileDebugJavaWithJavac -PpurlAppearanceHost=true`, then focused app host
   `--tests '*Appearance*' '*ArchiveChildRoute*' '*ExplicitVisitIntentHost*' '*Actual*HostTest*'` (includes the three new classes and the changed ones).
2. `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true`.
3. Read renders: `app/build/actual-viewer-scene-renders`, `actual-saved-populated-renders`, `actual-consent-renders`, `actual-library-renders`
   (chooser/limits), `actual-secondary-renders` (About), `appearanceHost/build/renders-bound` (names replace); compare 320x480@200% and wide.
4. Ordinary `:app:testDebugUnitTest` (no host flag), `:app:assembleDebug`, `:app:assembleRelease`, `:app:lint`, `:app:assembleDebugAndroidTest`.
5. Whitespace: 21 whitespace-only XML lines remain (list: `grep -rnE '[ \t]+$' app/src/main/res --include=*.xml`); strip with
   `sed -i 's/[ \t]*$//'`. I could not edit them safely without a shell.

## Remaining / honest limits

- Everything above is unverified until those runs; fix failures at the cause, never by weakening asserts.
- The viewer scenes drive the production presenters but not WebActivity itself (native route/leases/WebView absent); Java-only paths such as
  `syncScene()` triggers and the layout-change listener are exercised only indirectly. `I2pVisitActivity.render` mapping to `Panel` is compile-checked only.
- Possible residual design gaps to look for in images: E status band alignment in the scroller, B pill spacing, dock chip proportions, empty
  Saved/Names states, and any dialog title wrapping in cs/ru. No device, TalkBack, WebView or system-inset verification exists.
- Trailing-whitespace cleanup, final `sonnet-round4.md` (full template mapping and logs) and all evidence copying into `.scratch/P-054-layout-rounds/round4-*` are still to do.

No spec or original-owner incompatibility was found; the Send chooser and E direction selector are navigation mappings over `session.open(item)`/`leaveLive`.
