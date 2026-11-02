> Historical November1 record, retained for chronology. Relative links are adjusted for this archive directory; the original bytes remain at commit afbb874 and in local evidence. Pending gates below describe that checkpoint, not the current disposition.

# P-050 acceptance map — 2026-11-01

## Current decision and change

The user explicitly approved the narrow U-2 native-picker amendment and authorized
the clearer warning in all four languages/both designs, evidence reconciliation
and a fresh Astra/high review. The [approval record](../P-050-webview-popup-amendment/approval.json)
binds that instruction to the independently reviewed proposal snapshot. The
[adopted additions](../../design/P-050-webview-popup-scope-proposal.md) are now in
SPEC U-2.2, U-2.3 and U-2.5.

Only System WebView's internally created native HTML select picker windows without
supported public pre-display window control are excepted. Activity/page content
and pURL-controlled dialogs/popups remain covered. The exception also applies to
updating an already-open such picker. It does not exclude all WebView-related UI.

English notice: “Some website selection menus may remain visible in captures,
even when the page is protected.” Clear Czech, Spanish and Russian equivalents
are included in the existing shared Settings explanation. The phone/wider Clear
and Zorro layouts all reference that same resource. The rest of each explanation
is unchanged. No Java, layout, permission, dependency, capture policy, window,
navigation, selection, routing or storage implementation changed.

Base is canonical main `0e88e55`, including P-054/P-056. Exactly four of 986
production files differ: the four localized `strings.xml` files. Protection remains
default-on and reversible. Both designs and all existing app features remain.
C01 is deferred and does not block this ticket. No network testing is performed
for this amendment. No own WebView, hidden API, timed overlay or page-control
replacement is selected.

**Full-ticket acceptance is not established.** The provider limitation is now an
accepted scope boundary; the unrelated open gates below are not waived.

## Evidence identities and limits

Local evidence root is `.scratch/p050-reassessment-20261101/` in the original
pURL workspace; amendment checks are under `approved-amendment/`. Local historical
paths below are retained investigation artifacts, not portable commands or claims
that their files are release content.

- **Fresh amendment checks:** debug and unsigned release assembly, Android-test
  source compilation/assembly, focused JVM/host tests and debug lint passed using
  Gradle `--offline` with one worker. Robolectric uses the already cached API36
  SDK with offline resolution explicitly enabled. There was no device operation.
  `validation-command.json`, `validation.log`, JUnit XML, lint XML and `checks.json`
  retain the actual command/results. There are 13 passing JUnit methods: 11
  capture-store regressions plus two real-Settings presentation tests. Actual
  debug/release APK inspection confirms ordinary identity, minimum API30/target36
  and no matches for 444 diagnostic/test descriptors; ExternalBrowserUtils remains
  present. Lint records 0 errors and 1,168 warnings, not a warning-free result.
- **Presentation:** the real production Settings Activity was checked across all
  four locales, both skins, light/dark, normal/200% text and phone/compact/wider
  profiles. The complete-limits test covers 48 states; the whole-screen test covers
  80 states, including those same 48. These are not 128 distinct configurations.
  Complete resource text, glyphs, absence of ellipsizing/vertical clipping and
  existing control bounds/names are checked. Eighty full-content host renders are
  preserved with hashes. Full-content renders show scroll content expanded for
  measurement; they are not screenshots of a simultaneously visible phone screen.
  Host results do not establish installed TalkBack speech or real gesture behavior.
- **Unchanged core:** current ScreenCapturePolicy SHA256
  `d2d7e3a4552e781cfb392feaaa2ba57570f06869e5a09868a58c62f7f6e7efe1`
  and ScreenCaptureStore SHA256
  `5b3e7cafc850d3dd79c5d13db8824967e4ae8810de330c547219fa8b081e8222`
  match their original implementation source-map entries. This supports scoped
  component carry-forward, not acceptance of every later screen/dialog composition.
- **Historical restart:** `.scratch/P-050-capture-runtime-run-qpcdua48/` records
  four actual one-method API36/WebView154 invocations: rejected writes with old
  true/false, unrelated preference commits and real process restart. Raw XML and
  `root-verified-result.json` support those four passes. They are not API30 checks
  or a current-main full-suite pass.
- **Historical window/screenshot methods:** `woqt12a2` and `z91wysgx` raw primary
  XML each contains nine methods with one failure. Eight individual methods are
  recorded without failures, covering localized controls, editor pixels, bookmark
  dialog updates, Activity recreation, two live owners, rejected saves, native
  editor selection and retained renderer/no replay. Both wrapper receipts record
  connected exit143 and `xml_admitted=false`; these failed/interrupted runs are
  not admitted full-suite passes. In `woqt12a2` the failed method stopped at native
  select lookup; in `z91wysgx` it reached actual picker exposure (ON edges0.9492).
  Retain their exact scopes, not a retroactive “8/8” or current-main runtime claim.
- **Current-main body/picker measurements:** the [reassessment](../P-050-current-main-reassessment.md)
  separates actual current Clear/Zorro viewer bodies from an ordinary system-WebView
  inline control. Both page bodies had OFF/repeat1.0 and ON0.0 in the measured
  API36/WebView133 cell. The control's native picker retained ON0.9522031366691561
  with a secure Activity and a distinct native window. The older actual-viewer155
  capture independently shows the same popup-only separation. The failed capture
  assertions remain failures under the original test expectation. The revised
  contract accepts this specific limitation; it does not make those pixels hidden.
  The public-site measurement predates this amendment and used the user's then
  explicit zecsite.org permission; no site request was repeated now.
- **Supplemental preparation is not execution:** the supplemental runtime2 packet
  required a successful original primary9 admission and remained prepared pending
  that gate. Its prepared Recents/layout/copy checks and separate recording/
  accessibility plans do not establish
  a recording, Recents, installed speech, magnification or real split-window pass.

## Requirement-to-evidence map

| Requirement | Supported evidence | Remaining full-ticket gate |
| --- | --- | --- |
| U-2.1 default-on persistence and clear localized controls | Fresh 11-case store suite; historical four restart invocations; fresh shared four-locale warning and Settings host renders | API30/current-Android product evidence reconciliation for actual cold start, rejected save and visible failure; do not replace it with host filesystem claims |
| U-2.2 app-controlled windows protected before display | Current source has initial hooks or inherited hook chains for all 20 manifest Activities and explicit secure-dialog helper use; scoped old native/editor/dialog results; current-main viewer-body observations | Complete source-matched coverage for current app-controlled dialog/popup paths and API30/current runtime cells; static flags are not pixel proof |
| U-2.3 live changes without replay or state loss | Core unchanged; historical two-owner/dialog, rejected-save and retained-viewer methods, with failed-run limits above | Current composition of live windows, recreation and true multi-window; preserve drafts, requests and transfer state |
| U-2.1/.2/.4 capture, recording and new Recents | Scoped screenshot positives/protected bodies; existing source requests secure windows and inverse recents flag on API33+ | Actual finite recording with OFF positive and ON before/during capture; actual new Recents/task observations; current minimum API30 cell. No recording/casting pass is inferred |
| U-2.5 clear boundary, including native picker | Approved narrow amendment; all four localized notices; frozen exposure evidence retained; fresh host presentation checks | No missing documentation gate identified for this amendment. Continue to avoid absolute protection or all-device claims |
| U-2.6 accessibility and readable controls | Fresh host glyph/text/bounds checks; older node/keyboard observations; no accessibility behavior changed | Installed TalkBack, magnification and relevant real keyboard/scroll observations while protected; node access alone is not speech verification |

Historical API26 results are retained as historical facts. P-053 raised the current
minimum to API30; API26 does not satisfy that cell. General P-054 manual/device
accessibility results are not silently reassigned to a dedicated protected-window
or capture test. No external display/casting receiver was tested; retain the
Android-request wording and its limits.

The native-picker diagnostics already require a disposable package and carry the
ordinary-suite exclusion marker. Their strict historical assertions and failed
artifacts are retained. They are classified as excluded provider-limitation
observations for U-2, not as an app-controlled-window protection pass. No assertion
or capture threshold is weakened to obtain a green suite.

## Approval provenance and review

The original 2026-10-09 [approval receipt](../P-050-screen-capture-approval/manifest.json)
binds the exact original proposal SHA256
`bf58a2c02bfed36dc732b75a832e8c43c66c2dfe1e4f197e16243ba87f5d7412`.
Its [frozen approved proposal](../P-050-screen-capture-approval/approved-proposal.md)
and original design document were recovered byte-for-byte from preserved
P-050-only documents in the original workspace; the originals were not modified.
The receipt's proposal path identifies the historical source location; the frozen
approved-proposal file carries those exact bytes. Relative links inside that
frozen snapshot refer to its original design-document location.

Fresh Astra/medium feedback approved only the new proposal, SHA256
`98d6955e8506c3cae2c7cbc8aaad63cb81a25f29b5992cd6cc03dc47026d0bb3`.
It was not final product acceptance. The subsequent explicit user approval is
recorded separately. Fresh Astra/high review of the adopted change and reconciled
evidence returned [APPROVE for that bounded change](../P-050-webview-popup-amendment/review.md).
Full-ticket acceptance remains open. Later app-wide copy shortening is a separate
revision and is not covered by that original approval. No commit, merge, push, release or “done” status is selected
by this document.
