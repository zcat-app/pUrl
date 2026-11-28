---
id: P-067
title: Bring the approved Cleaning composition onto current main
status: done
kind: improvement
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-1-routing-choice
  - ../../SPEC.md#b-12-embedded-i2p-lifetime-resource-and-naming
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
  - ../../SPEC.md#c-1-local-processing
design_refs:
  - ../../design/cleaning.md
---

# P-067 — Approved Cleaning composition on current main

On 2026-11-27 the owner approved the Nym placement proposal in Clear and Zorro
at 100% and 200%, authorized the port to a dedicated worktree, and asked to see
actual resulting Android previews before review. The November 14 Cleaning
previews, color, navigation and connected interaction decisions still apply.
C01 remains deferred. Preserve product SPEC and existing feature owners.

## Port

Use the frozen 57-path Cleaning slice and the five-path correction identity
as the reviewed design source. The composed branch also carries unrelated
work. Extract the approved slice into `codex/purl-cleaning-nym` based on
`1595799`. Prefer the frozen source when a file in the composed checkout has
drifted. Use a three-way comparison with the recorded pre-slice source and
keep current main's shared Settings appearance behavior, original browser
resolver, and Nym consent/lifecycle.

The explicit actions are Web, Tor, Nym and Browser in that order. Use the
approved one-row arrangement where the labels fit and two rows at 200%.
An ordinary address ineligible for Nym has an unavailable action and an
accessible reason. Fixed onion or I2P still shows a single required route.
The Nym action binds the exact current output and delegates to
`NymOpenConfirmation`. It retains the existing Clean/Continue/Cancel
credential decision and still requires an actual Start and Load from the
viewer. Edits and Activity dismissal retire pending Nym decisions. Browser
remains the distinct explicit external command with the current fallback.

## Checks for the preview gate

- Verify ports against the pinned originals, current main and the approved
  opening proposal. Compile debug, lint and affected instrumentation.
- Exercise the real results at both text sizes and skins, including eligible
  Nym, ineligible Nym, fixed Tor and I2P, exact output and saved route,
  credential cancellation and no dispatch on edit/recreation. Use existing
  Cleaning and browser host fixtures and retain their meaningful assertions.
- Capture production Android widgets for both skins at 100% and 200%. Check
  visible button order, complete targets and localization-sensitive widths.
- Show resulting previews first. Device, installed TalkBack, and independent
  review gates remain separate from this preview turn.


## Preview evidence

The offline debug APK, instrumentation compilation, debug lint, and 56
focused JVM/host tests passed. The focused task excluded the pre-existing
`ActualLibraryStatesHostTest` fixture, which references the removed
`opaqueSaved` field. The approved Cleaning host matrix rendered 712 frames
across four locales, both skins and both appearances. A separate capture
asserted full visible 48 dp minimum touch targets and full labels on the
Czech 411 × 891 dp result at both text sizes. The result uses a synthetic
YouTube URL entered through the real Paste and Clean controls. The 100%
captures show one row and the 200% captures show Web/Tor above Nym/Browser.

The side-by-side previews use API 36 Robolectric native Android rendering.
The current-main frames and candidate frames use the same fixture and profile.
The worktree frames shown in the comparisons are pixel-identical to fresh
captures of the final artifact. The final debug APK SHA-256 is
`83a757c254a7fd0e7f7b971c79dce2f01e388a56d1f982cac60351b00669673b`.
Local evidence is under `.scratch/cleaning-port/`.

The owner approved the resulting Clear/Zorro previews and the fixed-I2P
screen, and authorized device checks followed by independent review.

## Device coverage

Use the ordinary APK on the owned read-only API 30 and 36 x86_64 emulators.
Run the Cleaning activity, accessibility, and undo classes at 100%. Repeat the
layout/IME case and both route checks at 200%.

| Entry and behavior | Device check |
| --- | --- |
| Editor and incoming link, exact cleaning, clipboard, selection, undo, reset and recreation | CleaningActivityTest, CleaningUndoTest |
| Real touch, hardware keys, service nodes, complete targets and localized IME-open reachability | CleaningAccessibilityTest |
| Clear and Zorro with an eligible HTTPS address | Reach the four route buttons and tap Nym. Capture the exact Nym viewer intent before route startup. |
| Clear and Zorro with a .i2p address | Require a single I2P control and no auto-open. Tap it and observe the actual I2P viewer, exact cleaned address, idle route state and disabled Load. Cancel the Start confirmation and return to the same draft with the saved Tor preference intact. |

These checks cover Cleaning dispatch and the viewer's start boundary. The I2P
router, live loading, TalkBack speech, and deferred C01 are outside that coverage.

## Device evidence before review

The ordinary debug app APK kept the exact approved preview SHA-256. On the
read-only x86_64, 4 KiB emulators, 28 Cleaning and adjacent dispatch cases
passed on API 30 and 28 passed on API 36. API 30 uses the owned Android 11
image at 1080 × 2280 and 440 dpi. API 36 uses a disposable AOSP image at
720 × 1600 and 280 dpi. The actual route tests passed in both skins and
at both 100% and 200%. The fixed I2P test performed a real tap in Cleaning,
checked the exact address in the actual viewer, observed the unloaded route,
cancelled the actual Start prompt and returned to the same draft. Nym was
checked through its exact intent. The adjacent checks exercised credential
approval and cancellation, stale decisions, and the Browser dispatch.

The API 30 result combines passing cases and targeted reruns. The app APK
was identical in every case. The instrumentation corrections updated old
captions and warning locations, checked the actual dialog, and separated the
entry keyboard closing from opening the editable field. The final 100%
keyboard check used an actual field tap when the IME closed after Edit and
required continuous IME visibility during the measured drags. The final
keyboard fixture changes affect its setup only. API 36 had already passed
both sizes with the settled IME open after Edit. Earlier failures and
platform ANR refusals are preserved in local evidence. The final debug
assembly, instrumentation assembly and debug lint passed.

The later I2P Addresses integration advanced main to `89f30de` with no changed
paths shared with this candidate. Review uses the approved and tested base
`1595799`. No merged-artifact test claim follows.

## Independent review round 1

**REWORK.** Fresh-context Astra 6.2, high reasoning effort, run
`01a21e9f-0097-7163-bcd1-81de4ffbed6a` (agent `/root/p067_review`).
Base `159579995c9e2599ffcc3f3e3b877bf18824d600`, frozen patch SHA-256
`4788c22097ad56b09c917c2dc7f7585b3891b026357cc2ca4a70d3004698615b`.
The reviewer accounted for all 66 changed paths and confirmed the submitted
28 device cases per API on the recorded APK. Independent host checks also
confirmed the 200% route arrangement across both skins and four locales.

| Finding | Disposition and verification |
| --- | --- |
| P2. The parameter explanation action lost its accessible action name. The localized Explain parameter label is assigned to the hidden control while the visible control speaks the reason and its click action has no label. | The visible reason control now exposes the localized Explain parameter click action and its full reason. The host regression invokes the exact duplicate query and fragment occurrences through their native accessibility actions. |
| P2. Two enrolled Cleaning host tests fail against the approved controls. The Zorro dock test casts to the retired GridLayout and the opening-section test fails on the retired Open label. | Both named selectors now exercise current controls. They check labelled Zorro dock geometry and restored visibility, plus the four Visit actions, complete targets, reading order, exact edited output and saved Tor preference at 100% and 200%. |
| P2. The architecture guide still describes the old route chooser and effective-route Browser dispatch. | The guide now documents the per-visit Web, Tor, Nym and Browser actions, the external Browser's own settings, the Direct fallback and fixed Tor/I2P routing. The Browser host checks include the saved Tor preference on and off. |

Round 1 review identity and receipts are under `.scratch/cleaning-port/review-01/`.

## Round 1 corrections

The corrected debug and instrumentation builds, debug lint and 49 focused
host tests passed. The focus includes the four-locale Visit section matrix,
Zorro dock checks, exact Address Book Save output, occurrence activation,
site-rule and manual explanation text, P-056 Browser and the approved
Cleaning matrix. The same unrelated library fixture remains excluded from
the opt-in appearance test compilation. The selector audit lists earlier
layout checkpoints that exercise the retired route chooser, round dock or
hidden explanation trigger. The current coverage uses the explicit buttons
and the visible reason control. The legacy selector inventory and raw
results are under `.scratch/cleaning-port/rework/`.

The exact `parameterExplanationActionsIdentifyAndOpenExactDuplicateOccurrences`
device selector passed at 100% and 200% on the owned API 30 and API 36
x86_64 emulators. In each run, Android's accessibility service nodes exposed
the expected action label in English, Czech, Spanish and Russian in both
skins. Activating the first and second duplicate query occurrences and the
duplicate fragment occurrence opened the corresponding reason sheets and
left the edited output and Undo state intact. The first API 30 attempt
caught an unsupported Java list method in the test fixture. The corrected
instrumentation APK passed all four cells against the same app APK
`7d75e593aef998fb089249811581337438cba87eec94bb4a7da6acea6ebb951e`.
The previous routing device evidence remains tied to the round 1 APK.

Fresh Clear Light and Zorro Dark Android widget captures at 100% and 200%
match the earlier parameter list, explanation sheet, result and fixed-I2P
pixels. The annotated previews identify the visible reason control and show
the accessibility action label outside the screen. On 2026-11-27 the owner
approved these 100% and 200% Clear and Zorro previews and requested re-review.

## Independent review round 2

**REWORK.** Fresh-context Astra 6.2 at high reasoning effort, run
`01a21eb9-ea27-7053-963c-083b20a0816e`. Base
`159579995c9e2599ffcc3f3e3b877bf18824d600`, frozen patch SHA-256
`45ae36fcaa7929e14b2df52c0589f46d8cd2aa931c396c5e1c85e4b90967874b`.
The reviewer accounted for all 70 paths. Seven were reviewed directly and
63 matched the prior reviewed hashes. The reviewer confirmed the three
round 1 fixes, the 49 focused host results, four corrected-build device
results, and 16 preview comparisons.

The remaining P2 concerns enrolled host coverage. The recreation test in
`ActualCleaningCycle3HostTest` still invokes the retired hidden explanation
control. The ownership test in `CleaningLazyBoundaryHostTest` stops at the
retired non-web warning tag before reaching the source replacement and
stale-row checks. Two selectors in `ActualCleaningCycle2HostTest` still
expect an already-clean Zorro heading and a two-action Clear layout.
The reviewer reproduced all four failures and passed both lifecycle tests
in temporary adaptations using the current controls. The defect is in the
verification fixtures.

### Reassessment

P-067 ports the approved Cleaning composition, including explicit routes
and fixed I2P, while preserving the editor's existing owners and lifecycle.
Round 1 corrected the real accessibility action and the two named host
failures. The initial selector audit grouped the remaining references by
retired control and missed the still-applicable behavior behind some of
them. The native action check covers explicit Done dismissal. Recreation,
source replacement, and stale-row refusal need their own enrolled checks.

Retain the approved production implementation and update the host
fixtures through the current explanation control and warning container.
Keep the original assertions for dismissal, draft retention, no replay,
and stale-row refusal. Bring the already-clean and compact 200% assertions
into line with the approved three-action composition, including label
fit, full targets, and link visibility. Sweep the enrolled Cleaning
selectors for surviving behavior assertions beyond the first obsolete
view, and run the affected selectors together. Use the matching APK and
preview receipts for the production behavior they cover. One additional
fresh independent round would follow the focused host verification, with
its own authorization. The two completed rounds and exact frozen
candidate remain recorded under `.scratch/cleaning-port/review-02/`.

## Round 2 corrections and round 3 submission

On 2026-11-27 the owner authorized host-test corrections and a third
independent review. The correction updates eight appearance host test
files. The lifecycle tests now open the visible explanation, confirm
dismissal on recreation or source replacement, verify the retained draft
and cover stale-row refusal. The already-clean and 200% checks exercise
the approved heading, Original disclosure and result action geometry.
The related fixtures cover explanation content, wrapping and Done
scroll reachability, Undo boundaries and the current exact-output commands.

All 91 focused host checks, debug and instrumentation assembly, and
debug lint passed. Both APKs match the round 2 device receipts. Sixteen
fresh parameter, explanation, result and fixed-I2P frames match the
approved pixels. The opt-in compilation uses the prior local exclusion
for the unrelated Library fixture. The observed selector audit and
complete Gradle XML are under `.scratch/cleaning-port/third-host/`.
The reviewed candidate and round-to-round hashes are under
`.scratch/cleaning-port/review-03/`.

## Independent review round 3

**REWORK.** Fresh-context Astra 6.2 at high reasoning effort, run
`01a21ecf-2658-73e3-bed1-225f7d21c9f5`. Base
`159579995c9e2599ffcc3f3e3b877bf18824d600`, frozen patch SHA-256
`7dcf48768b7d9feb27a1058f58bba1bd0ed6af7bff1818163d5ddfca4ad6f83c`.
The reviewer accounted for all 77 paths, with nine reviewed directly and
68 matched to round 2. All four round 2 selectors passed. The reviewer
independently reran both lifecycle tests and confirmed draft retention,
dismissal and stale-row refusal. The 91 focused host checks, both
APK hashes and 16 pixel comparisons were verified.

One P2 remains in five enrolled selectors.

| Selector | Remaining verification |
| --- | --- |
| `ActualCleaningCycle5HostTest.sheetBodiesShowAFadingEdgeAndAThumbWhenTheyScroll` | The retired route trigger stops the current explanation scroll assertions. Keep the fading edge, thumb and padding checks in the enrolled explanation test. A temporary adapted copy passed all eight original explanation cells, including seven with overflow. |
| `ActualCleaningCycle4HostTest.ruleNamesAreBrandTokensAndNoGenericEnglishDescriptorSurvives` | Verify full localized rule sentences through the accessible reason or sheet. The short Czech caption is the approved generic site-rule label. |
| `ActualCleaningCycle4HostTest.rowsShowOccurrenceAndLocationOnceAndZorroKeepsTheLabelBesideTheStamp` | Check the localized short caption and full spoken reason independently, then reach the occurrence and geometry assertions. |
| `CleaningResponsiveViewportHostTest.zorroParameterStatesRemainExplicitAndReadable` | Use the portrait checkbox's checked state and accessible labels, exercise both transitions and preserve the contrast checks. |
| `CleaningLazyConsumerHostTest.coreCommandInspectionReturnsToTheInitialViewport` | Check return to the initial viewport, exact output and field reachability. The exact output survives in all four measured cells. On the 320 × 480 dp Zorro host at 200%, the field starts below the viewport and returns there after traversal. |

### Reassessment after round 3

The port still needs enrolled proof that the approved presentation preserves
the original Cleaning behavior. The literal audit and the 91-selector run
confirmed the named lifecycle, geometry and route checks. They missed
assertions later in mixed historical fixtures and old expectations expressed
as text or geometry, outside the retired-control scan. The reviewer reproduced
those five failures against the frozen candidate. The adapted scroll test
supports using the current owner while retaining the substantive assertions.

Retain the approved implementation. Start with an inventory and discovery run
of the enrolled Cleaning host families, including responsive and lazy consumer
checks. Compare the failures with the pre-port baseline and identify each
still-applicable behavior before selecting corrections. Verify the short
viewport by measuring the initial and restored positions, scrolling the
field into view, and checking exact output. Bring any confirmed product
failure back for a separate decision. Run the reconciled selectors together
and keep the approved APK and preview identity checks. A further independent
round requires separate authorization. The exact review and evidence are
under `.scratch/cleaning-port/review-03/`.

## Host corrections after round 3

On 2026-11-28 the owner authorized the corrections. Eight appearance
host test files now exercise the current Cleaning controls. The five
review findings pass through the visible explanation, its scrollbar and
gutter, the localized short and spoken reasons, Zorro's checked portrait
and the before/after viewport. The explanation checks reached eight
cells, seven with overflow. The portrait check measures the actual
bound text and background in both appearances, exercises Keep and Drop,
and checks the resulting link. The short Zorro viewport check scrolls the
field into view and verifies its exact output.

The first discovery run entered a deferred cost probe and was stopped.
The subsequent explicit functional run covered 217 selectors, including
all five corrected review cases, with 190 passing and 27 failing. The
saved pre-port build passed the five original findings and the original
counts check. Fourteen additional discovery failures were corrected
through current result labels and counts, bounded field taps, and the
separate dock and Visit action groups. In the final run all 204 scoped
host cases, both APK assemblies and debug lint passed. Both APK hashes
match the device-tested artifacts. Sixteen fresh frames match the
approved previews pixel for pixel.

Twelve retained selectors in the discovery log assert retired
presentations, including the mixed gallery's pinned dock. The remaining
discovery failure is the pre-existing long Original selection fixture.
The saved pre-port build and current build both fail to reach its
off-screen target as written. A separate Clear wide host probe
revealed the word and then selected `campaign` instead of `needle`.
That probe preserves the failure for separate runtime investigation.
It establishes no device result.

The exact lists, Gradle XML, baseline results, hashes and selection
probe are recorded under `.scratch/cleaning-port/remaining-host/`.
The recorded round 3 verdict retains its original candidate identity.

## Independent review round 4

**REWORK.** On 2026-11-28 the owner authorized a test-only fourth round.
Fresh-context Astra 6.2 at high reasoning effort, run
`01a21f69-d103-7202-84a9-b0edbe941638`, reviewed base
`159579995c9e2599ffcc3f3e3b877bf18824d600` and frozen patch SHA-256
`be059336352685c04deaac5e178ff13d2cbd205d70d8ed07dff7b6d0c88f9958`.
The reviewer accounted for all 83 paths, with nine reviewed directly and
74 matched to round 3. All five round 3 findings are resolved. The reviewer
verified the 204 passing host checks, both APK hashes and all 16 preview
comparisons. The bounded Original-selection probe reproduced the same
wrong-word selection on the saved pre-port APK.

One test-only P2 remains. The enrolled
`ActualCoreScreensHostTest.realCoreBindingsRenderForBothSkinsAndModes`
stops at the obsolete Clear pinned-action assertion in the first English
200% cell. This blocks later Home navigation and Settings geometry
assertions. The gallery is the sole caller of
`SettingsPagesCoverage.assertSettingsRows`, and P-065 explicitly retained
the mixed matrix. The unchanged pre-port gallery passed all 336 cells.
A temporary candidate-side copy passed all 224 existing Home and Settings
cells when the Cleaning branch was isolated. The original selector,
temporary variant and patch evidence are recorded under
`.scratch/cleaning-port/review-04/`.

### Reassessment after round 4

The approved Cleaning controls and the 204 passing selectors remain valid.
The discovery audit classified the entire mixed gallery by its first
failure in Cleaning. It missed the required Home and Settings assertions
later in the same enrolled test. The pre-port and isolated candidate
results support retaining the matrix and correcting its Cleaning fixture.
Use the current result action group and Zorro dock, verify the cleaned
field and action reachability and retain the navigation checks. Re-run
the enrolled 336-cell matrix, including the existing Settings delegate,
and the affected Cleaning checks. The proposed corrective scope is host
tests. A further independent round requires its own authorization.

## Host correction after round 4

The owner authorized the correction on 2026-11-28. The enrolled mixed
gallery now checks the approved Clear result actions and Zorro dock,
full 48 dp action targets, the exact cleaned link, scroll reachability,
and the restored initial viewport. The large-text Clear scroll check
also verifies that Clean stays visible and selected. The Home navigation
checks and the Settings geometry delegate still run in the same matrix.

The enrolled test passed and produced 336 fresh captures, with 112 each
for Home, Cleaning and Settings. All five companion Cleaning viewport
and action tests passed. The sole source change since the round 4
candidate is the gallery host test. The device-tested APK hashes and
the 16 approved preview frames match. The exact selectors, Gradle
results and capture counts are in
`.scratch/cleaning-port/remaining-host/gallery-check/`.
The round 4 verdict remains recorded against its frozen patch.

## Independent review round 5

**APPROVE.** On 2026-11-28 the owner authorized a test-only fifth round.
Fresh-context Astra 6.2 at high reasoning effort, run
`01a21f7a-f397-7f00-9601-61f75de1accb`, reviewed base
`159579995c9e2599ffcc3f3e3b877bf18824d600` and frozen patch SHA-256
`f6facf253f84e120d1f9bc5d5f0aeb74b00976f1b51645372341cd32a2937cb1`.
The reviewer accounted for all 84 paths, with the gallery and ticket
reviewed directly and 82 paths matched to round 4. The round 4 P2 is
resolved and the scoped review gate is approved.

The enrolled gallery passed all 336 cells. All 224 Home and Settings
captures match the round 4 isolated captures byte for byte. The review
verified the current Cleaning action targets and reachability, exact
output, retained Home navigation assertions and existing Settings
delegate. The enrolled gallery adds one selector to the prior 204 passing
host selectors. Both device-tested APK hashes and all 16 approved preview
frames match. The frozen patch, verification and verdict are under
`.scratch/cleaning-port/review-05/`. The approved change awaits
integration.

## Local integration

The owner authorized merging P-067 into local main on 2026-11-28. This
commit applies the round 5 approved content on top of
`89f30dea2727ce1afbbdfcc8700db62a98314a7f`, which already includes the
approved I2P Addresses change. The production and test paths match the
approved inventory byte for byte. The ticket records the verdict and
integration, and the topic board reflects the completed status.

On the combined source, debug app assembly, debug instrumentation
assembly and debug lint passed. The 31 focused host methods passed,
including the 336-cell Home, Cleaning and Settings gallery. The 16
approved Cleaning frames matched pixel for pixel. The opt-in host run
used the previously recorded exclusion for the unrelated stale Library
fixture.

API 30 and API 36 x86_64/4 KiB emulators passed four methods at both 100%
and 200% Android font scale (16 device executions). They covered fixed
I2P entry with explicit Start still required, the exact cleaned URL for
Nym and Browser, and the explanation actions for exact duplicate
parameters. This run checks route entry and user consent without
starting live transport.

Debug app APK SHA-256
`a2f16cc3166c27c41ad1218c8eaf88d143d52c3f0d2b03cded24ff1cb06fe10a`.
Instrumentation APK SHA-256
`fec7f416c7560b8dace3297869b1885fcf41bcf7368a8c6f55482ad665345950`.
Integration receipts are in the Cleaning worktree's
`.scratch/cleaning-port/integration/`.
