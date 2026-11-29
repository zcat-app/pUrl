---
id: P-069
title: Port Visit, Info and the revised I2P sheets
status: done
kind: feature
blocked_by: []
spec_refs: [B-1, B-12, B-13, U-3]
design_refs: [Visit and Info approved comparison, I2P styled sheets revision]
---

# P-069: Port Visit, Info and the revised I2P sheets

## Scope and ownership

The approved Visit composition gives the draft a single Open action, contextual Info
and a Tools sheet for Offline archive and I2P addresses. Port the prepared Visit
resources and focused assertions onto main at `8bf22b5` in
`codex/purl-visit-info`. Use the approved I2P styled-sheets revision for the viewer,
with separate route check, privacy, network details and Stop surfaces.

Visit keeps the current Home draft and explicit Nym admission owners. Editing a
link can switch to a fixed Tor or I2P route without overwriting the ordinary
selection. Help and Tools preserve the literal draft and grant no network authority.

The I2P controller still owns preparation, route identity, consent and retirement.
The themed viewer and its sheets consume the original observations. Start and Load
are separate user commands. Cancel applies to the active visit, while Stop requires
its own confirmation for the shared generation. The existing JavaScript and forms
choices sit under the JavaScript entry in Options. The privacy sheet retains the
DNS test observations, their limits and the current JavaScript warning.

## Acceptance

- [x] Approve the implemented I2P Options and pre-Load Android previews in Clear and Zorro at 100% and 200%.
- [x] Check Visit routes, exact draft and selection retention, Info and Tools navigation.
- [x] Check I2P options, accurate status and route checks, privacy, pinned Cancel and
  Close, and shared Stop confirmation on API 30 and a current Android device.
- [x] Check TalkBack announcements and focus return on the affected surfaces.
- [x] Obtain an independent approval verdict on the exact candidate before integration.

## Preview evidence

Capture the production Android widgets using Robolectric API 36 at 411 × 891 dp
in Czech. Render Clear Light and Zorro Dark at the two requested font scales.
Entry and Start-confirmation captures use the Activity's normal navigation.
Connecting, ready and Stop captures use controlled display inputs. Required device
and TalkBack checks remain separate.

The original comparison is in the local preview folder `visit-info-main-vs-prepared`.
The final I2P design reference is `i2p-connection-revision/i2p-styled-sheets.html`.
The branch gallery is in `visit-info-port-android`.

The 2026-11-28 branch capture produced 68 frames. All four capture profiles
exercised the actual I2P activity, including the visible Start, Options and
Cancel controls, the pinned sheet footers, and the fixed I2P dispatch after
selecting Nym. The capture test, two focused Visit host tests and all five
Home Visit route host tests passed. Debug assembly and Android-test Java
compilation passed, along with `lintDebug`. Device execution, live I2P and TalkBack remain open.

The follow-up spacing correction adds an 11 dp gap before Options. The capture
check measured the gap after Open, while connecting and when ready in both skins
at both font scales. Debug assembly passed. The updated comparison is in
`visit-info-i2p-spacing-android`.

## Device checks

Use owned read-only API 30 and API 36 x86_64 guests with 4 KiB pages. At 100%
and 200%, run exact fixed-route, Nym, and I2P entry selections. Both skins also
exercise contextual Info, the two Tools targets and literal selection retention.
I2P coverage includes live checklist presentation using a controlled state,
start consent cancellation, privacy across the shipped locales and the shared
Stop confirmation. Installed TalkBack checks on API 36 cover the affected
surfaces at 200%. The offline fixtures do not provide live route or worker
retirement evidence.

The first run reproduced three stale assertions on both APIs: fixed destinations
after choosing Nym, the removed inline Details pane, and the old combined
route/page label at 200%. The checks were updated to require the approved
dispatch, themed sheet and separate route/page status. The first run passed
7/9 at 100% and 6/9 at 200% on each API.

The corrected selection completed 10/11 at both scales on both APIs, including
the original nine assertions and the physical Visit Info and Tools checks. The
remaining I2P sheet test depends on locating accessibility nodes during native
window transitions. API 30 reached Network details, then failed to find the
Route check row below the visible portion. API 36 failed to locate the initial
Options action in the accessibility tree. A focused touch retest measures actual
Android view bounds and scrolls within the sheet before tapping. The rebuilt
instrumentation changes leave the application APK at SHA-256
`b9e42a8ad5000a6c51cff3a17e2353ae5d606e96e6b5188f7f552badd1d9566a`.

The focused physical touch retest passed on API 30 at both scales. The
Google API 36 run timed out before Options could be tapped. The alternate
API 36 guest showed an enabled Options button with complete visible bounds
at both sizes, while Android reported no Activity window focus. A second
alternate-guest run injected a tap into those bounds. The Network details
row never appeared, so the Options-to-checklist and Stop flow for that API
remains unverified.

The initial TalkBack run stopped at service setup. The instrumentation
retest enabled installed TalkBack on the Google API 36 guest at 200%.
Visit Info and Tools sent title utterances to the speech observer and
returned accessibility focus to their opener in each skin. The I2P test
failed to reach Options. The run restored the guest's accessibility and
speech engine settings before stopping the emulator.

The full Visit host class passed 15/19 and the Home route host class passed
5/5. At 320 × 480 dp and 200%, Zorro breaks the Spanish and Russian Tools labels
mid-word. The three rendering matrices reproduce this with empty, long and
invalid drafts in light and dark. The Russian Clear error-reveal case also
clips the message after the caret at the end of a long invalid draft scrolls
back into view. The device runner and JUnit evidence remain under the local
P-069 evidence directory. The normal approval review is pending these results.

## Blocker corrections

At 320 × 480 dp and 200%, Zorro keeps the full Spanish and Russian Tools
labels and the existing chevron on one line. Clear gives the submitted
validation reason priority over the editor's deferred end-caret scroll.
The literal draft, caret or selection, focus, and route stay intact.

A direct launch and a separate launch from Visit → Open reproduced two
drawn windows for the I2P Activity on the alternate API 36 guest. The
focused modal prevented input to the viewer underneath it. The corrected
checks resolve the existing JavaScript prompt explicitly when it is
present and require foreground focus before dispatching a touch. The
sheet focus return waits for the Activity window to regain focus, and
is discarded when the Activity stops or an action opens another window.

The Google API 36 selection passed 12/12 at both 100% and 200% with
application APK SHA-256
`4aeb6b9f561925059ed0a0325f8ba98884621a15fd4c18675ca02ab0f3955493`.
The physical walkthrough opened Options, Network details and Route check
and cancelled Stop using the controlled display states. The added Cleaning
entry regression verifies the separate route and page facts and the
original Start cancellation. The fixture granted no I2P preparation or
traffic.

API 30 also passed all 12 instrumentation methods at both scales with
the same application APK. Its rerun waits for the focused Visit window
and visible Tools bounds after dismissal. The read-only runner returned
a cleanup warning when Android recreated the default font setting
as `1.0` after the temporary override was deleted. The emulator
stopped and both instrumentation receipts recorded success.

All 19 Visit host checks, all five Home route host checks, the
72-frame Android preview capture and `lintDebug` passed. The Tools regression checks equal rendered button
edges and full localized labels. The Clear regression checks the
complete error after the draw that previously followed the caret.

Installed TalkBack 16.0.0.738667889 on the Google API 36 guest at 200%
passed both instrumentation methods. The speech observer captured a title
between open and focus restoration for Info, Tools, Options, Route check
and I2P privacy in both skins. In this run TalkBack repeated Route check
in both skins and I2P privacy in Clear. The runner restored all of the
guest's changed accessibility and speech settings.

The corrected preview gallery is in `visit-info-blocker-fix-android`.
The compact captures show Spanish and Russian Zorro Tools and the
Russian Clear error at 320 × 480 dp and 200%.

## Clear sheet color revision

The user approved a neutral Visit Tools card and a red outline for the
Stop I2P confirmation action. The Tools card uses the Clear background
token. The Stop action uses the confirmation sheet surface inside its
existing red outline. Both skins retain Main's three route buttons in
the same order and use the same responsive reflow.

The implemented Android renders are in `visit-info-clear-neutral-applied`.
At 100% and 200% the four Clear captures match the approved color
previews pixel for pixel. The original route selector captures also
match the preceding Android gallery in both skins. The full Android
preview capture, all five Home route host checks, debug assembly and
`lintDebug` passed. The updated Debug APK SHA-256 is
`92ad8895af119c7dd2a7520da0d03785ca704720d9e4e2ea177ea174980ce567`.
The device and TalkBack results above belong to the preceding APK.

## Compact Visit route label

Visit uses the shared localized short labels for Direct. The labels are
Přímo, Direct, Directa and Напрямую. The default summary uses the same
label and the Czech Help names the button accordingly.

The responsive selector keeps three equal-width buttons in one row when the
localized labels, icons and padding fit. It stacks the buttons when the
measured pane is too narrow. The Czech Android renders show a row in both
skins at 411 dp and 100%, a stack in both at 320 dp and 200%, and a row in
both at 640 dp and 200%. At 411 dp and 200%, Clear stacks and Zorro fits
on one row. The route previews are in `visit-info-short-route`.

The Android host capture checked 48 profiles across four languages, three
widths, both text sizes and both skins. Every route label fit without
ellipsis and each layout stayed stable across the three selections.
The contextual Help and five Home route host checks, Debug assembly
and `lintDebug` passed.

## Zorro Visit guide

Approved reference: `visit-zorro-guide-approved-base`, using the original
November 28 Visit frames from the approved action-spacing gallery. The
entry screen uses the existing guide portrait and neutral speech bubble.
At 100% the portrait sits beside the message. At 200% and on compact
windows it sits above the bubble. The caption is localized in all four
shipped languages and the portrait is decorative for accessibility.

Actual Android previews are in `visit-zorro-guide-applied`. At both text
sizes, the heading, portrait and guide match the approved proposal pixel
for pixel. The Visit selector keeps Přímo and the existing width-based
rule. With Czech text, the three buttons fit one row at 411 dp at both
scales and stack at 320 dp and 200%. At 200%, selecting Nym can move
Tools below the first viewport. The form scrolls to it.

The Android capture checks cover 48 localized route profiles and 72
Visit and I2P frames. All 24 Clear route captures are pixel-identical
to the preceding revision. The updated host assertions check the localized
guide or introduction in its own skin and retain the route and intent
checks. The first run found the stale expectation for the plain Zorro
introduction. The corrected assertion and the short-route scope check
passed on rerun. All 19 Visit host methods, all five Home route checks,
Debug assembly and `lintDebug` passed across the runs.

## Approved guide device verification

The 2026-11-29 run verified the exact approved application APK with SHA-256
`8fe2f496fe331a48e36276e6cf8fa27f2a1de8daaa330329a6b1097eedc06ed4`
and instrumentation APK SHA-256
`619ffee8e128c70f5304c60385e62239fa72927c399f6192356f98d80f4f5759`.
The owned API 30 and API 36 x86_64, 4 KiB guests passed 12/12 methods at
100% and 12/12 at 200%. These checks cover exact Visit and Cleaning
dispatch, Nym selection across recreation, I2P Start cancellation,
Options, live presentation updates and Stop cancellation. They use
offline fixtures.

Installed TalkBack at 200% on API 36 passed two methods. The speech
observer received the new English Zorro guide when focused, and the
titles of Visit Info, Tools, I2P Options, Route check and Privacy at least
once per skin. Focus returned to each opener. TalkBack repeated Route
check in both skins, Options in Zorro and I2P privacy in Clear in this
run. The original accessibility and TTS settings were restored.

The API 30 instrumentation reports were successful. Its read-only guest
runner reported an exit status of 1 during cleanup because Android
recreated the effective default font scale `1.0` after the temporary
override was deleted. Both owned emulators stopped.

## Review

The user approved the 11 dp spacing preview on 2026-11-28 and requested the
device checks followed by independent review. The original candidate patch was reconstructed from main and matched every
candidate file hash. The user approved the implemented guide revision on 2026-11-29 and
authorized fresh device and installed TalkBack verification followed by
the first independent approval review of the exact candidate.


### Independent review, round 1

**REWORK**, recorded on 2026-11-29. Fresh-context Astra 6.2 at high
reasoning effort ran as `/root/p069_independent_review`. The reviewer
independently reconstructed and reviewed all 35 paths from
`8bf22b5e940a9df27abb57664b8eda8df1792cf3`, verified both APK hashes, and
reviewed cumulative patch SHA-256
`1daf490802ea7637ee23b1dae0c88a718e87c4e9aee17e5c95239a8f38723ed8`.
Coverage included production owners, layouts, drawables, all four locales,
host and instrumentation tests, and the planning records.

- **R1-1 · P1 · Inspect and the page state are hidden before Load.**
  The task-bar wrapper is hidden in NOT_LOADED, so the user cannot enable
  Inspect before the first GET. The independent page state is also hidden.
  Verify both in the unloaded viewer by touch or accessibility, with zero
  requests before Load. The existing test calls `performClick` on the
  hidden control. Source `I2pVisitActivity.java:260`.
- **R1-2 · P1 · The standing I2P DNS warning is hidden.**
  The Privacy row shows a topic label. U-3 requires an accurate localized
  lead and the complete accessible warning before activation. Verify both
  before opening Privacy and the full warning after one action in each
  skin. Sources `WebActivity.java:1152` and `I2pVisitSheets.java:92`.
- **R1-3 · P1 · Network details loses VPN qualifications and can show stale facts.**
  The sheet omits the app-default-network and VPN limitations and the
  explanation that active tests are unavailable. Keep the sheet open
  during controlled VPN and page changes to verify live facts and the
  retained B-13 qualifications. Sources `I2pVisitActivity.java:251`
  and `I2pVisitSheets.java:304`.
- **R1-4 · P1 · Forms can show a stale action and hides the active limitation.**
  The sheet copies the action once and later invokes whichever command
  is current. It hides the persistent body and response inspection,
  browser cookie and redirect limitations after consent. With a controlled
  scripts-off consented renderer, change readiness while the sheet stays
  open. Check the displayed state, exact command and visible limitation.
  Sources `I2pVisitSheets.java:289` and `WebActivity.java:2334`.
- **R1-5 · P2 · The I2P route label lacks contrast in Zorro Light.**
  The tint is applied to a TextView with no background drawable. The
  reviewer calculated 2.14:1 idle, 3.79:1 pending, 3.01:1 ready and
  2.88:1 off. Verify the painted contrast in all four masthead states and
  the corresponding Dark and sheet surfaces. Source
  `I2pVisitSheets.java:137`.

The 48 passing device checks and two passing TalkBack methods on the
reviewed build establish the exercised local paths. The reviewer found
the counterexamples above through source inspection. The speech observer
also recorded the repeated titles described in the device evidence.

### Round 1 corrections

- **R1-1.** Inspect and the separate page status are visible before Load.
  Reload and Save remain tied to page navigation, and Zorro's Inspect
  Reload reflects the disabled dock command. The device test reaches
  the real pause-new-requests switch by touch before Start, with zero
  requests and no preparation. Installed TalkBack exercises the same
  Inspect entry at 200%.
- **R1-2.** The I2P viewer includes a visible localized standing DNS
  warning and the original full warning in its accessibility description.
  Privacy presents the full warning and the current JavaScript notice.
  The device tests exercise both themes, all four locales and both Tor
  preferences.
- **R1-3.** The open Network details sheet shows the shared VPN scope,
  observation limits and active-test availability. It updates from the
  same page and VPN presentation callbacks as the viewer. Controlled
  observations exercise VPN and page changes while the same sheet stays open.
- **R1-4.** The Scripts sheet follows original Forms status and command
  changes, refuses activation of a retired command row, and shows the
  limitations in the viewer when Forms are consented with scripts off.
  The controlled readiness test uses the production presentation and
  command, without acquiring a renderer lease.
- **R1-5.** Zorro uses masthead-specific status ink for both appearances.
  The Light sheet's connecting label uses the existing Zorro route amber.
  The four Light masthead labels measure 10.83:1–12.37:1, and both Zorro
  appearances and sheet surfaces pass 4.5:1 at both scales.

The local gallery `p069-round1-corrected-android/index.html` renders the
production Android views with native Robolectric graphics on API 36.
Clear Light, Zorro Dark, and the additional Zorro Light masthead captures
are in Czech at 411 × 891 dp and 100% and 200% font scale. Route and
Forms readiness use controlled display inputs. The updated previews
await approval before a further independent review.

### Verification of the round 1 corrections

| Device run | API 30 at 100% and 200% | API 36 at 100% and 200% |
| --- | --- | --- |
| Full matrix after the five fixes | 13 per scale passed | 13 per scale passed |
| Shorter Czech warning, Forms live status and Zorro sheet contrast | 4 per scale passed | 4 per scale passed |
| Final pre-Load Inspect and Reload follow-up | 1 per scale passed | 1 per scale passed |

The final Debug APK SHA-256 is
`67c4e52a379afc79bd662a4c8d367434909524da87c0d4ec93ded85ef3ce0fa7`.
The API 30 retry uses that same app APK and an instrumentation-only wait
for the actual switch state after input. The earlier immediate assertion
failed once at 200%. On two API 30 runs, the runner returned a cleanup
mismatch because the guest reported its default font scale as `1.0` after
deleting the override. Instrumentation passed on the recorded cells and
the owned emulators stopped.

Installed TalkBack 16.0.0.738667889 passed both methods at 200% on the
final app and restored all ten opener focus targets. Inspect reached the
debugger switch before Load. The initial speech recording stopped before
the I2P utterances. The repeat captured the complete standing DNS warning
before opening Privacy in Clear and Zorro. The recordings contain some
repeated pane titles.

The 19 Visit host tests, both native rendering probes and Android
`lintDebug` passed. The device and speech receipts and APK manifests
are in the local `.scratch/p069-round1-fixes-20261129` evidence directory,
indexed by `verified-results.txt`.


### Approved pre-Load Options design

The owner approved the glyph-based proposal with Czech Network details
subtitle “Stav trasy, VPN a limity” for implementation. Before Load, the
themed Options sheet opens the existing Inspect pane and Network details.
The route label also opens Network details. Closing Inspect returns focus
to Options. Page navigation restores the ordinary viewer dock.

The Options glyphs follow the approved Visit Tools I2P Addresses command
and the viewer’s own JavaScript, Details and Inspect controls. Cancel stays
on the pinned themed surface after Open and during preparation. The approved
Visit, Info and Tools composition and the P-068 Zorro speech palette are
preserved. Route, page, scripts, DNS warning, live network facts and Forms
keep their existing owners.

The local `.scratch/p069-i2p-options-implemented/index.html` comparison
presents the resulting native-graphics Android host captures at 100% and
200%. All 25 affected frames match their approved design proposals pixel
for pixel. The 28 Visit, Info and Tools frames match the approved Android
baseline. Connecting and Ready use controlled display inputs.

The focused Android host capture, 24 Visit and Home route host tests,
debug assembly, Android-test Java compilation and `lintDebug` passed. The
Options revision debug APK SHA-256 is
`45f71341225aa08d12ed8b27f835575d40e98f2db63cc15292a2740e9f6551ab`.
The earlier device and installed TalkBack results apply to their recorded
APKs. The resulting previews require the owner’s approval before round 2.

### Horizontal Tor and I2P status strips

The owner approved the short I2P labels for implementation. Tor and I2P
now use a horizontal RecyclerView with the dot shapes, text and spacing
from the Nym viewer. Czech uses “I2P: Nespuštěno”, “I2P: Připojování”
and “I2P: Připraveno”. Route check retains the observed connection stage.
Page and scripts keep separate entries. Tor shows the request count,
and I2P shows it once navigation starts.

The comparison at `.scratch/p069-horizontal-status-implemented/index.html`
shows API 36 Android native-graphics host captures in Czech. It covers
Clear Light and Zorro Dark at 100% and 200%, with Nym on main, the
earlier approved P-069 I2P captures and the approved status proposals
alongside. Tor ready and the I2P connection stages use controlled inputs.
The host check verified each label’s measured width, scrolling to the last
item, the I2P Route check entry, request-count visibility and specific
failure text in the viewer notices. Debug assembly, Android-test Java
compilation and `lintDebug` passed.

The horizontal-strip revision debug APK SHA-256 is
`616a58741a347c068e7d022a64168f34e58337114126b7560bd03a064730f699`.
Device and installed TalkBack evidence above applies to the recorded APKs.
The owner approved the Clear and Zorro Android previews at both text sizes
and authorized independent round 2 on 2026-11-29.

### Round 2 verification

The 19 Visit and five Home route host tests passed on the approved app.
The separate Android host capture verified the compact labels and scrolling
in both skins at both text sizes. Debug and instrumentation assembly,
`lintDebug` and `git diff --check` passed.

The first device pass exposed an assertion still looking for the hidden
legacy page label. The corrected tests check the visible RecyclerView
route and page items and open Network details from the new route item.
The API 30 case at 200% also timed out after tapping Close in the Visit Tools
sheet. The repeat injects the tap only after the sheet has window focus
and Close is fully visible. Both corrections are instrumentation-only.

The full and focused receipts together cover 17 passing methods per
cell on owned API 30 and API 36 x86_64/4 KiB emulators at 100% and 200%.
Controlled Tor lease and local request fixtures cover pending and ready
route status, page error and recreation without replay. The I2P checks
exercise the actual offline viewer, sheets and entry paths. The API 30
intermediate retry reported the effective default font as `1.0` during
cleanup. Its tests completed and the runner stopped the emulator.

Installed TalkBack on API 36 passed both methods at 200%, restored
all ten opener focus targets and spoke the complete DNS warning in both
skins. TalkBack and the passing reused device evidence use the same
approved application APK. The instrumentation APK changed for the two
test corrections. Logs, APK hashes and consolidated receipts are in the
local `.scratch/p069-round2-review-20261129` evidence directory.

### Independent review, round 2

**REWORK**, recorded on 2026-11-29. Fresh-context Astra 6.2 at high
reasoning effort ran as `/root/p069_round2`. The cumulative patch SHA-256
was `6decce467163fc88f55b26cbf76a95609b7277940e0591434fe965a59720460c`
on base `8bf22b5e940a9df27abb57664b8eda8df1792cf3`. Reconstruction
from the base and from the round 1 patch plus delta produced tree
`26aefc3dfdab714efbc2862209ceb0ef38cef7f6`. The reviewer independently
matched all 41 hashes, rechecked 19 changed paths and accounted for 22
paths with matching round 1 evidence. That included tracing the new Stop
helper from the unchanged archive and shared-owner tests. The reviewer
verified the app and instrumentation hashes, device and TalkBack
receipts, host results, preview build and lint.

- **R2-1 · P1 · Forms state after granted I2P renderer loss.**
  On network loss or another owner's Stop, the invalidation handler clears
  readiness and retires the renderer without publishing the new Forms
  state. An open Scripts sheet can still show Enabled and Disable. The
  dispatch recheck rejects a stale action, but the test that explicitly
  calls the notice updater bypasses the missing notification. Verify
  production invalidation while the consented, scripts-off sheet is open.
  The same sheet must refresh, the old row must be inert and no request
  may be sent. See `I2pController.java:990`, `I2pVisitActivity.java:397`,
  `WebActivity.java:464` and `:2260`, `I2pVisitSheets.java:325`, and
  `P069VisitDeviceTest.java:280`.
- **R2-2 · P1 · JavaScript on providers without document-start WebRTC
  removal.** The replacement sheet falls back to the scripts pill after
  the original command is hidden. It can offer Enable and report success
  while the WebView guard correctly keeps JavaScript off. The unsupported
  provider test assumes the old notice is still visible. Verify both
  Options and strip entry, the actual disabled setting and reason, no
  success message, and any independently available Forms controls.
  See `I2pVisitSheets.java:305`, `WebActivity.java:2149`, `:2161`,
  `:2350` and `:2502`, and `I2pBrowsingDeviceTest.java:305`.
- **R2-3 · P2 · Open Privacy and Options show obsolete JavaScript state.**
  The sheets read the state only when they open. With prior consent, a
  lease can arrive while they are open and change the effective state.
  Verify both open sheets across a controlled lease grant before Load.
  Check visible and accessible wording against the viewer. See
  `I2pVisitSheets.java:243`, `:275` and `:357`, and `WebActivity.java:2241`.
- **R2-4 · P2 · Unconfirmed I2P retirement uses the verified-Off marker.**
  The strip maps Blocked and Off to the same red marker. B-12 requires
  amber for recovery blocked with stop unconfirmed. Compare the localized
  text and painted marker for retirement in progress, unconfirmed
  retirement and verified Off in both themes. See
  `PrivateViewerStatusStrip.java:119`, `ViewerNetworkDisplay.java:15`,
  `I2pVisitActivity.java:465` and `docs/SPEC.md:983`.
- **R2-5 · P2 · First Load can leave the body-inspection warning hidden.**
  Notice configuration precedes the transition to Loading, so the
  unloaded refresh hides the notice and navigation only restores the
  dock. Verify actual first Load with scripts off and no Forms consent,
  and the scripts-on case, through Loading and Loaded. See
  `I2pVisitActivity.java:290` and `WebActivity.java:2558` and `:2579`.
- **R2-6 · P2 · Ready I2P loses the destination qualification.**
  The original explanation of site reachability and authenticity is
  computed but excluded by the replacement renderer. Verify that the
  qualification is reachable when the route is ready and no page request
  has started. See `I2pVisitActivity.java:256`, `:305` and `:336`,
  `I2pVisitSheets.java:142`, and `PrivateViewerStatusStrip.java:129`.
- **R2-7 · P2 · Zorro Tor shortcut keeps an open-only accessibility label.**
  The 200% route shortcut toggles Details but its click action always
  says Network details. Verify the actual node's open and hide labels
  across two activations with zero new requests. See
  `WebActivity.java:542` and `:3354`, `PrivateViewerStatusStrip.java:123`
  and `:236`, and `ViewerPresentation.java:375`.

The reviewer found the pre-Load Inspect, standing DNS warning, live
network facts and masthead text-contrast corrections supported. Routing
and consent guards continued to reject unauthorized work in the traced
paths. The Forms correction needs coverage through the real invalidation
callback. An additional check for repeated TalkBack pane titles is
optional. Public network bootstrap and end-to-end routing are outside
this UI review. All seven findings remain open.

### Reassessment after round 2

P-069 gives Visit a single Open action with contextual Info and Tools.
The I2P work brings the themed sheets and a compact status strip to the
existing controller and renderer. Acceptance still requires honest route,
page, script and Forms states, explicit Start and Load, visible warnings
and accurate actions, with no new routing or consent authority.

Round 1 found that the new surface hid pre-Load Inspect and the standing
warning, and that live network and Forms facts did not follow the existing
owners. The round 1 corrections and round 2 checks support the Visit,
Inspect, warning, network-facts and contrast work. Round 2 shows that
the Forms test proved a direct presentation update, while production
renderer invalidation skipped that update. Similar gaps appear where
the new sheets copy script text or delegate to an old hidden action.
The captured idle, connecting and ready screens did not exercise these
callbacks, unsupported providers, or ambiguous retirement.

Keep the approved Visit composition, pre-Load Options and horizontal
strip. Repair the publication of script and Forms state at the existing
capability, lease and page transitions. Let the open sheets observe that
state and expose commands only when the original owner allows them.
Restore the first-Load warning and Ready qualification at their existing
presentation points, and derive the marker and shortcut label from the
same retirement and Details states as the original viewer. Local fixes
to individual sheet rows would leave the missed publication path in
place. Reverting the presentation would discard the exercised improvements
and still require verifying the old controls against the accepted scope.

Start with the granted-renderer invalidation and unsupported-provider
checks. Then verify same-sheet updates across lease grant, first Load,
the retirement color matrix and the Zorro Tor action label. Use controlled
entry points with request counts, confirm the remaining code follows the
original owners, and show any resulting UI changes in Clear and Zorro
at both text sizes. The authorized round count is exhausted. Corrections
and another independent full-path review await the owner's decision.

### Authorized round 2 corrections

The owner authorized fixes for all seven findings. The approved screen
structure and glyphs govern the corrections. Round 3 awaits approval of
the resulting Clear and Zorro renders at 100% and 200%.

Use the current renderer to derive JavaScript and Forms commands. Publish
the changes through renderer setup and retirement and observe them in
open sheets. Keep the admission and consent guards at dispatch. Use the
current page outcome for the existing body-inspection notice, restore
the Ready qualification in the existing guide, and carry unconfirmed
retirement as a distinct presentation state. Publish the Tor Details
action name from its actual expanded state. Verify renderer loss, lease
grant, unavailable script capability, first Load with both script
settings, the three retirement states, the Ready guide and both Tor
Details actions at their existing UI entry points.

#### Corrections and preview evidence

| Finding | Implemented correction and focused verification |
| --- | --- |
| R2-1 | The retiring renderer publishes the current JavaScript and Forms state. The real viewer invalidation callback leaves the open Scripts sheet in place, detaches the old Disable row, and shows Forms unavailable with Retry disabled until a renderer exists. The test invokes the old row and checks zero loads. |
| R2-2 | Both Options and the status strip open a reason-bearing Scripts sheet when document-start WebRTC removal is unavailable. The original enable action also checks that capability before opening and confirming. The host check verifies JavaScript stays off, no success toast is emitted and independent Forms consent remains reachable. |
| R2-3 | The Options script summary and Privacy script notice refresh in place from the viewer. The controlled lease callback updates both independently while the same sheet stays open and no Load is granted. |
| R2-4 | Ambiguous retirement is a distinct observed presentation state with an amber dot and the original recovery-blocked label. The mapped and painted states cover Stopping, Recovery blocked and verified Off and distinguish a local route refusal. |
| R2-5 | The original body-inspection notice follows the actual page outcome and current JavaScript setting. The production Load button dispatches one admitted fixture URL. The notice is visible for Loading and Loaded with scripts off and hidden in the corresponding scripts-on states. |
| R2-6 | The existing Ready guide displays the original qualification about destination reachability and authenticity before Load. The test verifies it with the current route ready and zero requests. |
| R2-7 | The 200% Zorro Tor shortcut exposes the current Details action and announces Hide network details while expanded. The viewer test checks the actual accessibility node through open and close, and zero new requests. |

The 11 focused host tests passed. Six native-graphics Android tests cover
all seven findings in four profiles and the five route-display JVM tests
check shared stage derivation. Android Debug assembly, instrumentation
assembly and `lintDebug` passed. The local gallery
`.scratch/p069-round3-corrections/index.html` contains 68 affected Android
captures in Czech on API 36 at 411 × 891 dp. It includes earlier approved
Ready and Options captures alongside the Clear Light and Zorro Dark
results at 100% and 200%. The host route, provider and page observations
are controlled. The tests exercise the Activity, renderer callback,
sheet actions and native widgets without starting a public route.

The corrected ordinary Debug APK SHA-256 is
`2353aca211963655e11b10a01235657a3b3acf5e20deb5447df5f26681daef0e`.
The 18 selected Android instrumentation methods passed at each size on
API 30. Both API 36 Play image runs passed all 18 at 100%, then the
guard stopped the runs before 200% after Android reported background
system-process ANRs. The separate API 36 AOSP run passed all 18 at 200%.
All runs used the same app and test APKs. The new physical device test
simulates a provider without document-start support, opens Scripts
from Options and the real horizontal strip in both skins, verifies
the reason and the disabled WebView setting, and reaches Forms consent
without preparing a route or sending a request.

Installed TalkBack passed both methods on the Play API 36 guest at 200%
on the separate retry. It restored all ten opener focus targets and the
complete DNS warning was recorded in both skins. The earlier attempt
timed out waiting for the TalkBack service in the Visit method and
passed the I2P method. Both attempts restored their settings. The local
corrections evidence directory includes the raw and consolidated receipts.

The owner approved the resulting Clear and Zorro Android previews at 100%
and 200% on 2026-11-29 and explicitly authorized independent round 3.

### Independent review, round 3

**APPROVE**, recorded on 2026-11-29. Fresh-context Astra 6.2 at high
reasoning effort ran as `/root/p069_round3`. The cumulative patch SHA-256
was `56f47394bef7696b1f5f22d92774f19f67db9cfa9575b8ef9dc2a8efc0207978`
on base `8bf22b5e940a9df27abb57664b8eda8df1792cf3`. Independent
reconstruction from the base and from round 2 plus the delta produced
tree `11dc14229daa2eaa555bbc4d7f405ee739f92f50`. The reviewer matched
all 44 candidate paths and all available base and round 2 hashes.
The coverage re-examined 16 paths and carried forward applicable
evidence for 28 matching paths, including tracing Stop and Inspect
through their callers. No paths were blocked.

The reviewer closed R2-1 through R2-7. The open Forms sheet refreshes
on renderer loss and cannot dispatch the old command. Both Scripts entry
points explain the unavailable JavaScript capability and preserve Forms
consent. Open Options and Privacy use the live state. Stopping and
unconfirmed retirement show amber and verified Off shows red. The
body-inspection notice follows the page state and current script setting.
The Ready guide preserves the destination qualification, and the 200%
Zorro Tor shortcut exposes the current open or hide Details action.
The reviewer also traced the original Visit entry, consent and route
owners, explicit Start and Load, Cancel, shared Stop, pre-Load Inspect,
the DNS warning and live Network details.

The reviewer matched both APK hashes, verified the 72 selected device
method results, 11 current focused host tests, both passing TalkBack
retry methods, and debug assembly, instrumentation assembly and lint.
The 19 Visit and five Home host checks apply to their matching sources.
The API 36 font cells used the Play guest at 100% and AOSP at 200%.
The separate Play TalkBack retry recorded both complete DNS warnings
and returned focus to all ten openers. Controlled host results establish
the exercised presentation and callbacks. Public I2P transport was
outside this review. No blocking findings or required checks remain.
The approval applies to the frozen candidate and this record follows
the verdict. Local integration was pending at the time of the verdict.

## Local integration

The owner authorized local integration on 2026-11-29. This squash applies
the round-3 approved candidate on top of
`8bf22b5e940a9df27abb57664b8eda8df1792cf3`. Completion updates this ticket
and the generated planning index.

The integration compares all 42 application, resource and test files
against the frozen review hashes. Debug and instrumentation assembly and
35 focused host tests passed in the source-matched Visit worktree, which
has the configured Android SDK. Both APKs retained the reviewed SHA-256
hashes. The 72 device method results, installed TalkBack and lint
evidence retain their recorded scope on those exact artifacts.

The committed planning index contains the P-069 row and updated count.
The working copy also retains the existing local planning edits.
The integration preserves all 37 unrelated local paths. Local evidence
is in `.scratch/p069-local-integration`.
