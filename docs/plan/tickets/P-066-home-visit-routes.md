---
id: P-066
title: Show address-dependent Visit routes on Home
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-1-routing-choice
  - ../../SPEC.md#b-12-embedded-i2p-lifetime-resource-and-naming
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
design_refs:
  - ../../design/P-054/README.md
---

# P-066 — Home Visit routes

## Approval and approach

On 2026-11-27 the owner approved the Clear/Zorro `home-route-comparison.html`
proposal containing the open Web chooser and the fixed Tor and I2P Home
states at 100% and 200%. The owner then requested implementation in a
worktree and actual Android previews before independent review.

The prepared Home scope is pinned by the November 14 Home capture's 31
production files. Its composed worktree has unrelated unfinished UI changes
and predates Nym. Carry its Home production scope into a dedicated Home
worktree based on canonical main `d38bcb9`, which already owns Nym in Visit.
Preserve the source checkout and capture receipts. No product-spec amendment.

Home classifies the exact bounded draft with the existing Visit URL rules, I2P
syntax parser, and Nym destination/device checks. Typing, pasting, restoring,
and choosing a route remain local. A changed draft clears the prior choice.
An available explicit choice applies to one opening of the existing Visit
screen. Hand it the exact URL and initial ordinary route. Only the existing
Visit Open and applicable downstream confirmation/Start/Load can start work.
The special routes are fixed and remain subject to the original routing,
I2P naming, confirmation, and readiness owners. Clean, Menu, and navigation
retain their established entry owners.

A split action and inline radio chooser make the route visible without a
second Visit owner. Invalid entries show a local reason, while a machine that
cannot use Nym presents a disabled choice and reason for an eligible address.
Keep 48dp actions and large-text reflow. Saved Direct/Tor preferences and
production Nym admission remain under their existing owners.

## Acceptance and verification

- Both skins show all three states with exact synthetic addresses at 100%
  and 200%, with native widgets and an explicitly controlled eligible Nym
  configuration. Also verify the real unsupported-host presentation and
  invalid or unsupported destination refusal.
- Verify local selection, edit and restoration, exact Visit draft and
  route handoff, original Visit dispatch, unchanged Clean action, and no
  automatic activity launch or preference writes.
- Check text, complete targets and responsive layout for EN, CS, ES, RU;
  compile the production APK. Show the resulting native previews before the
  independent review. Device and network acceptance are separate.

## Native-preview checkpoint — 2026-11-27

The first APK's native capture exposed a split row that expanded to the
available viewport height and deprived the chooser of space. The corrected
wrap-content row uses a divider that draws within the measured height.
A subsequent capture showed an incomplete 200% chooser. The final layout
arranges full-sized radio targets during measurement. Text stays full size
and the layout recovers room from margins and leading. Both Czech light
phone viewports contain the complete chooser at 100% and 200%.

`:app:assembleDebug` and `:app:lintDebug` passed on the final source. The
isolated API 36 Robolectric native-widget fixture passed three cases,
including the 96-frame matrix (both skins, appearances and text sizes,
four languages, three states), exact one-visit Nym handoff with no launch
on selection or recreation, and the real unavailable Nym and unsupported
address paths. Nym availability is controlled only in the positive host
fixture. The final APK and source hashes, logs, comparison gallery and
superseded failure frames are in the worktree's local
`.scratch/home-visit-routes/`. The worktree still matches main's base
`d38bcb9`.

Physical-device, installed TalkBack and network validation are separate.

On 2026-11-27 the owner explicitly approved the resulting Android Home
previews shown in the preceding message, covering Clear/Zorro at 100% and
200%, the open Web chooser, and the fixed Tor and I2P states. The approval
pins the final preview/APK evidence and opens independent review.

## Independent review round 1 — 2026-11-27

Fresh-context Astra 6.2 high reviewer `/root/p066_review` returned **REWORK**
on all 49 paths of snapshot `8ef1c38e81c5b2325dfb9b9650896da68d26b58414d4c0ec57d424249fd1d537`.
The reviewer verified all changed-path before/after hashes and the actual build, test,
APK and frame receipts. Local evidence is in the preview folder's `review-round1/`.

- Visit silently truncated a 6,033-unit Home URL to 5,000 units. The API 36
  native-widget probe reproduced this on the reviewed APK.
- A rejected Home edit kept the address but replaced a selected Tor route with
  the Direct preference. The API 36 probe independently reproduced this.
- The active command-owner checks need to reach their original commands through
  the now-approved Menu and masthead controls.

Correction scope: use Home's existing whole-edit bound for Visit fields seeded
from Home, preserve the route when the exact draft stays the same, and exercise
the current Menu entry points. The ordinary Visit-only entry retains its current
input configuration. Check exact Home → Visit → viewer intent and recreation at
the filter boundary, and compare every approved Home preview against the rebuild.

## Corrected behavior and additional preview gate — 2026-11-27

The Home and Visit fields share the Home draft bound on the Home handoff. The
API 36 Robolectric field and lifecycle check passes both skins at 5,000, 5,001
and 65,536 UTF-16 units, including exact saved restoration, whole oversized
edit refusal, and the explicit viewer intent. This check uses the host's
legacy graphics mode. An extreme unbroken URL exceeded the separate
native-rendering harness's deadline in Android line breaking. This run did
not establish device rendering performance for that input.

The API 36 native-widget checks cover unchanged/rejected edits retaining Tor,
distinct addresses clearing the selection, exact one-visit Nym handoff,
the real unavailable Nym case, and the 96-frame Home matrix. All 96 previously
approved phone frames matched byte-for-byte after the input corrections.
The active Home host tests now exercise the current Menu, localized guidance,
target bounds, scroll reachability and command owners.

The first review started with the rendered phone route-state approval. That
preview set did not contain the connected Menu surfaces or the wide layouts.
Supply these additional captures in both skins at 100% and 200%, compared
with the current main Home where applicable, before a second independent
review. The wide Clear rail owns Settings as on main. The wide preview
correction removes the duplicate Settings and app mark from the worktree
masthead, outside the previously approved phone preview profiles.

The owner identified the horizontal offset of the stacked Clean and Visit
labels in the wide 200% capture. The split arrow had reserved space on one
side of Visit, leaving its label and route caption 51 xhdpi pixels off
centre in the failing Clear check. The wide split adds matching leading
space so Visit is centred across the full action. Test both skins at 100%
and 200% with the real split and fixed-route inputs. The focused geometry
check passes within 1 dp and the 96 approved phone frames still match bytes.

### Candidate coverage

| Entry point | Expected result | Evidence |
| --- | --- | --- |
| Home field, Paste, and Clean or keyboard Go | Exact draft enters the cleaning editor and the clipboard is only read on Paste | ActualHome host checks |
| Home web chooser and draft edits | Direct, Tor or eligible Nym applies to the next Visit, refused edits keep the choice and a different draft clears it | HomeVisit route, refusal and recreation checks |
| Home web, onion and I2P labels | Web chooser or fixed Tor and I2P appears in the correct skin, locale and scale | Native 96-frame matrix, wide label geometry and phone hash comparison |
| Home Visit then explicit Open | Exact boundary URLs and eligible one-visit route reach the existing Visit owners without dispatch on choice | API 36 host lifecycle, draft and intent checks |
| Home Menu, Close, navigation and Settings | Localized targets fit and scroll, dismiss or reach their original owners, and wide Clear has one Settings entry | ActualHome command and geometry checks |
| Physical runtime and assistive technology | Candidate device rendering, installed TalkBack and real transport observations | Still open |

Main advanced to `f0b554e` during verification. The worktree fast-forwarded
to that commit. Its four changed process documents do not enter the Android
build and all candidate paths kept their base bytes. One independent review
completed. The default allowance leaves one re-review after the additional
visual approval and verification.

The packaged debug APK `11404478906a8e9c6db41f30cda08993fc04cd8b764d7832fba75f8eb0c3fa20`
passed debug assembly, debug lint, and all 40 focused and Home host checks
across the combined and targeted runs. The combined run passed 39 checks
and caught the alignment assertion's sub-dp rounding assumption. The same
APK passed that sole check after the assertion used a 1 dp tolerance.
All four Home locale fit reports and the connected Menu fit report are
empty of violations. Local logs, the signed-off phone frame comparison,
the before/after wide captures and the full path/hash packet are under
`.scratch/home-visit-routes/review-round2/`.

## Re-review submission — 2026-11-27

After seeing the corrected wide Home at 100% and 200% and the open Menu
comparisons for both skins, the owner responded “good,” requested the latest
main review workflow, and then directed the re-review to continue. This
completes the visual gate for the displayed candidate. The local frame
receipt was verified before submission. The APK and production paths match
the validated candidate. Submit the one re-review allowed by the updated
workflow, with the full reconstructed candidate, the original findings
and the changes since round 1.

## Independent review round 2 — 2026-11-27

Fresh-context Astra 6.2 high reviewer `/root/p066_rereview` returned
**REWORK** against patch
`07fce10630ce56483a1436b7a946372b95360ed1506e4fce8c678522803f43ef`.
The review reconstructed all 51 paths from `f0b554e`, directly checked the eight
paths changed since round 1 and accounted for the other 43 with matching prior
hashes and fresh inspection of affected owners. The APK and approved-frame
receipts matched. Local verdict, scope and rerunnable evidence are in
`.scratch/home-visit-routes/review-round2/`.

- **P1, open.** The opt-in `ActualHomeResponsiveHostTest` was omitted.
  Main passed all 17 methods. The candidate passed two and failed 15.
  Short landscape, narrow phone, recreation and Menu tests reach the
  former two-pane/Tips/inline Receive or AlertDialog structure.
- **P3, open.** The launcher map and Home layout description in
  `docs/ARCHITECTURE.md` still describe the former arrangement. They need
  to describe the current Home tasks, Menu ownership and scoped Visit handoff.

The reviewer independently verified the two round 1 corrections and the
wide label alignment. An offline check also passed the exact onion and I2P
handoff through explicit Visit Open in both skins with both saved Tor defaults.
The adapted Menu passed the 640×360 dp reachability check. The previously
recorded device, accessibility, live transport and unbroken-URL rendering
limits still apply.

### Reassessment after two REWORK verdicts

The accepted goal is an exact shared Home draft with a local route choice for
web links, fixed Tor and I2P for hidden destinations, and explicit dispatch by
Visit. The first round showed two ownership-boundary failures: Android truncated
the draft at Visit, and a refused edit cleared an explicit route in Home. The
boundary checks now support the corrections for both. The second round disproved
the assumption that the two updated host classes covered the Home contract.
The unchanged responsive suite is built by the opt-in Gradle profile and follows
now-removed views through the user command and lifecycle paths. The matched
main/candidate runs isolate the stale contract and identify which geometry,
recreation and command invariants still need direct coverage.

Retaining the approved Home and porting the responsive suite preserves the
reviewed routing and gives isolated coverage at the smallest and shortest
profiles. Consolidation into existing tests is possible if every affected
assertion has a demonstrated equivalent, but it makes the scope harder to
verify. Restoring the old layout would change the accepted Home and Menu
and require new previews. The recommendation is to keep the production UI
and port the active suite, starting with a behavior-to-assertion map across
all 17 methods. Exercise the real menu and Close path, the explicit Library
Receive intent, focus and scroll before and after recreation, short landscape
and narrow phone, and typography and target fit. Update both Home-specific
architecture references. Run the entire responsive class plus the two
already covered Home classes on one candidate, reconcile the full Home
inventory and verify the approved frames against that artifact. Treat any
behavioral failure exposed by those tests separately from a stale assertion.

The tested candidate and its frozen review packet are retained. This ticket
update records the finding, not a candidate code or test change. The default
allowance of one review and one re-review is used. Correction and another
fresh-context review are pending the owner's decision. Any additional
independent round requires explicit authorization.

### Authorized correction and third review

The owner authorized keeping the approved UI, correcting the responsive
tests and architecture, running all three Home classes, and one additional
independent review. The affected host assertions currently address controls
from the previous screen. Keep the same viewport and locale matrix, attach
the assertions to current command owners, and reuse the existing Menu audit
so named row targets, scrolling and the pinned Close command are measured
the same way in both suites.

| Existing responsive coverage | Approved Home assertion |
| --- | --- |
| Four short-landscape and four narrow-phone matrices | Audit the real single task scroller, typed drafts and visible command targets at the same sizes, modes and scales. Replace the old late-unfolded Tips state with a restored expanded route chooser at 200% in both skins. |
| Wide composition and large-text order tests | Check the shared task column and out-of-scroll Menu launcher, then verify ordered Clean, Visit and route rows and both ends of the task scroller. |
| Clear rail and text token tests | Keep rail geometry and ordinary-word checks. Read the current Home text resources. |
| Recreation test | Preserve the long draft through focus, scrolling and recreation. Verify the restored task reaches both ends and the actual Menu still opens the exact Library Receive entry without an early launch. |
| Four localized short-landscape Menu tests | Audit the production sheets in both skins, including complete named rows, scroll reachability, and Close without a launch. |

Update the launcher and screen maps, live sharing description and responsive
Home notes against the current Activity owners. Then run ActualHomeHostTest,
ActualHomeResponsiveHostTest and HomeVisitRoutesHostTest together against one
artifact. Compare production files and the rebuilt phone frames with the
approved candidate. Dispatch the single authorized third round with the full
base-path inventory, round 2 delta and consolidated results.

The call-site audit also found that `PrivateLibraryDeviceTest` expects Zorro's
Library command inline. Update that fixture to open the real Home Menu in
either skin and tap Library in the dialog, preserving the existing blocked
Intent monitor and no-import/no-route checks. Compile the instrumentation
tests as evidence for the fixture change. The runtime device cell stays open.

An adjacent navigation check passed on main and failed on the candidate.
Its synthetic no-selection setup cleared only the first Clean view. The
approved Home includes both the rail and bottom-bar copies, so the hidden
copy kept its bound selection. Clear the test setup in both navigation containers, then retain the
assertions over every copy after each tap and resume.

All three Home classes passed against the approved APK: ActualHomeHostTest
35/35, ActualHomeResponsiveHostTest 17/17, and HomeVisitRoutesHostTest 5/5.
The separate Gradle run passed the same 57 methods using
`:app:testDebugUnitTest -PpurlAppearanceHost=true` with the three class
filters and a temporary init script that excludes the unchanged
`ActualLibraryStatesHostTest` fixture. The unmodified Gradle invocation
stopped at that base fixture's obsolete `opaqueSaved` field assignments.
The focused fixture exclusion is local and leaves repository build wiring
intact. The responsive assertion accepts both the approved horizontal and
vertical arrangement of the chooser rows while checking reading order,
non-overlap, target bounds and scroll reachability.

The navigation, Home/editor and Library entry host classes also passed
14/14 against the approved APK. The exact Android instrumentation source
compiled with `:app:compileDebugAndroidTestJavaWithJavac`. Device execution
of the Library fixture remains open. Logs, Gradle XML results and repeatable
host commands are in `.scratch/home-visit-routes/review-round3/`.

All 48 production paths and the APK match the previously approved candidate.
The rerun reproduced all 96 phone PNGs byte-for-byte and produced 17 empty fit
reports. The 22 presentation receipts also match. Reuse the approved previews
and previous build and lint evidence. Submit the authorized third review with
the complete candidate and exact round-2-to-round-3 delta.

Local main advanced to `3854a90` with the approved Settings implementation.
The Home worktree fast-forwarded to that commit before submitting the third
review. The settings and Home architecture sections merged without conflict.
The upstream `AppearanceActivity` change keeps the shared pending notice's
default behavior for Home. Rebuild and validate the integrated base rather
than relying solely on the earlier `f0b554e` APK. The previous source and
verification receipts are retained under `review-round3/pre-settings-base/`.

On `3854a90`, debug assembly, lint, instrumentation compilation and the
focused Gradle invocation all passed. Gradle XML records 57/57 methods
across the three requested classes and 14/14 across the adjacent navigation,
Home/editor and Library entry classes. The 57 Home methods also passed
against the packaged debug APK
`2c89adce8bf85ead376c3829462603abe1cd923a8b42a0c38237371f30e54c9b`.
The APK changed with upstream Settings. All 48 production paths in the
Home change retain their approved bytes, and the rebuilt APK reproduced
96 phone frames, four wide frames and ten Menu frames byte-for-byte. All
17 fit reports are empty. The separate fixed-route proof passed again on
that packaged APK. See the post-rebase logs and approved-UI receipt in
`review-round3/`.

## Independent review round 3 — 2026-11-27

Fresh-context Astra 6.2 high reviewer `/root/p066_third_review` returned
**APPROVE** for the candidate based on `3854a90`, patch
`11585684af0a2edee82f51e4c8a8c1872070bbfc83b50c91480ac727254c6e5a`.
The reviewer reconstructed all 55 paths and directly checked the six
round-3 changes. The remaining 49 paths match applicable prior evidence.
Both round-2 findings are closed. Independent reruns passed fixed onion/I2P
dispatch, stacked route order, recreation through Library Receive and the
short Czech Menu. Debug assembly, lint, instrumentation compilation and
all 71 focused host checks passed. No check required by the scoped review
remains open. The reviewed snapshot, verdict and evidence are retained in
`.scratch/home-visit-routes/review-round3/`. The approved changes were integrated into local main on 2026-11-27.
