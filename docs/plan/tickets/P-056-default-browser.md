---
id: P-056
title: Allow pURL as the default browser with editor-first entry and external handoff
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#c-1-local-processing
  - ../../SPEC.md#c-3-consistent-output
  - ../../SPEC.md#b-1-routing-choice
design_refs: []
---

# P-056: Default browser eligibility and external handoff

## Local main integration — 2026-11-01

The commit containing this record integrates the approved P-056 into local main
on top of `9735cf2`, as one focused squash. All986 production files and the reviewed
regression sources match the accepted snapshot. No executable conflict-resolution
change was needed. Clear/Zorro and all original opening/routing controls remain.

The isolated integration tree passed48 focused tests (original29 P-056 cases plus
appearance and URL-cleaning regressions),0 failures/errors/skips, debug and
unsigned-release builds, test APK/test-source compilation and ordinary lint.
Actual ordinary APKs exclude443 diagnostic/test markers; lint has0 errors and
1212 warnings. Main's actual source identity and preservation checks are recorded
in [the integration record](../../verification/P-056-local-integration.md).

Unrelated unfinished work stays unstaged and uncommitted. The README's historical
preamble is preserved separately from the committed generated board. The original
P-056 checkpoint and reviewed worktree remain available. Completion is local and
within the approved offline scope: C01 stays deferred; no network testing, push,
release, new phone/emulator or installed-TalkBack claim.

## Independent correction re-review: APPROVE — 2026-11-01

Fresh-context Astra (`gpt-6-astra`, high), run `/root/p056_astra_fix_review`,
returned **APPROVE** for all23 paths, including5 untracked, in snapshot
`42a1ccfecc65ae286329daa9c5768f72cbfbea8947b6d875fdb1714124d8b08d`
against main `9735cf2f45bc0440465a4c1e2e2d9be9fc44f423` (HEAD `8955a59`
plus the reviewed uncommitted composition). It independently checked the previous
P2, platform permission/resolver guards, denied/mixed/sole/granted/same-UID cases,
original failure, corrected29-test host XML, both native results, all986 production
hashes and ordinary APK/lint evidence. The P2 is closed; no other blocking finding
or required validation remains for the bounded offline change.

The first finding was verified by source and an actual failing-before native
reproduction before fixing it. The fresh re-review reported no additional finding
requiring correction. Its optional native four-receiver chooser expansion remains
an optional follow-up; existing native two-receiver and synthetic four-target
coverage remain recorded. No new feature or test round was started for that option.

Final validation:29 host methods passed; API30/API36 protected-handler native
methods passed in both skins, with runner exits0; ordinary debug/unsigned-release/
test APK builds, lint and test-source compilation passed. Actual ordinary APKs
exclude443 diagnostic/test markers; lint has0 errors/1212 warnings. Prior API30
keyboard font-cleanup failure remains explicitly qualified. Live networking,
viewer consent execution, installed TalkBack speech and universal third-party
browser compatibility are not established by recorded-intent/owned-fixture checks.

Only review/status documentation changed after the approved snapshot; executable
sources and tests remain identical. At this review boundary P-056 remained
**in-review** pending integration authorization. The subsequent authorized local
integration is recorded above. Both designs and existing controls/routing remain
preserved; C01 stays deferred and no network testing was performed.

## Resumed post-fix verification — 2026-11-01

After memory became available, API30 `api30-protected-after5` passed one fresh XML
method, zero failures/errors/skips, runner exit0. Native discovery still saw both
permission-protected handlers, while both Clear and Zorro dispatched exactly one
fixed Direct fallback with the exact edited URL and no external chooser. Zorro's
saved Tor-on preference remained on after its explicitly confirmed Direct choice.
All986 production hashes match the29-test host correction run. API36
`api36-protected-after1` passed the same method and both-skin assertions, also with
zero failures/errors/skips and runner exit0. Both guests stopped. Consolidated
receipts are in `permission-native-results.json`. Final ordinary debug/release/test
builds and lint passed after diagnostic cleanup. Both ordinary APKs retained
normal identity/min30/target36 and excluded443 diagnostic/test markers, with
0 lint errors/1212 warnings. The subsequent fresh Astra/high approval is recorded above.

The preceding `api30-protected-after4` attempt passed Clear but failed Zorro's
fixed-Direct assertion. Its measured sheet frame moved from top166 to24 during
touch setup. The probe now waits for the existing Material expanded state and
asserts the Direct radio is actually checked before confirmation; native touchscreen
input and full-target visibility requirements remain. The same production code
then passed, with measured frame top24 before touch. No app behavior, animation,
font, target size or expected route was changed to make the check pass.

## Fresh independent review and focused correction — 2026-11-01

The following records the first review and correction plan; completed resumed
results are recorded above.

Astra (`gpt-6-astra`, high, fresh context), run `/root/p056_astra_review`, returned
**REWORK**, one P2. It reviewed all23 paths in snapshot
`5e1b9f2cc04b5d9eb8068653c5bd59e9bde645533a9b3cfd9ce4206eecb285d3`
against main `9735cf2`. It found that exported/enabled generic handlers can still
require a permission pURL lacks. With two denied handlers, external dispatch
successfully starts Android's chooser and returns; the system filters both later,
so the existing synchronous launch-failure fallback cannot run. The reviewer
checked the sole-target exception guard and mixed-chooser counterexamples; neither
covers the all-denied multiple-target case. It reported no other blocker.

Verification before correction: inspect the installed platform's query/chooser
permission guards, then reproduce with two owned no-INTERNET receivers requiring
an ungranted signature permission. Keep pURL default and unrestricted browsers
disabled only in the disposable guest. Observe native discovery and actual empty
chooser before treating the finding as a confirmed app defect.

If confirmed, filter access at discovery before default/sole/chooser selection,
using public permission checks and preserving Android's same-UID allowance. Do not
remove all permission-declaring handlers: a granted permission is accessible.
Keep the final launch exception guard for removal/revocation races. A changed
helper must retain explicit targets, whole-package exclusion, exact URLs and
current route behavior. Do not change RequestUtils fallback semantics or either UI.

Alternatives: catch a direct protected launch (already works for one target) does
not detect an empty chooser; wait for chooser result would add unnecessary async
ownership and confuse cancellation with failure. Discovery filtering addresses
eligibility at its owner before building a chooser.

The pre-fix API30 probe confirmed both denied handlers were discoverable and
recorded the actual system text “No apps can perform this action.” Its intended
fallback assertion failed. The finding is confirmed, not accepted solely from the
review. The focused correction filters access before selection; both designs and
RequestUtils remain unchanged.

The correction's host run passed29 methods (original25 plus4 permission cases),
zero failures/errors/skips, debug/release/test builds and test-source compilation.
Three native post-fix API30 attempts stopped at the unchanged6144MiB memory guard;
At that point API30/API36 post-fix runtime and independent re-review were pending;
the resumed results above supersede that runtime status.
The normal debug/unsigned-release/test artifacts were cleaned/rebuilt after the
blocked diagnostic attempt; lint passed0 errors/1212 warnings, and both shipping
APKs excluded443 diagnostic/test descriptors. The final memory observation was
4965MiB available versus the required6144MiB. No guest was left running.

Validation: a failing-before/passing-after native protected-receiver case on
API30/current; host denied/mixed/sole/preferred/granted cases; preserve existing
25 focused regressions, compile sources/build/lint and ordinary APK exclusion.
Record all observed results and obtain fresh independent re-review of the actual
executable correction. No network tests, C01 work or merge.

## Authorized offline runtime verification — 2026-11-01

The user subsequently authorized offline emulator/device verification on API30
and current Android, covering both skins, browser-role selection and no-loop
handoff. This supersedes the earlier phase's emulator/ADB prohibition only.
C01 remains deferred; network testing and integration/merge remain prohibited.

Verification uses guarded disposable read-only guests and excluded no-INTERNET
app/receiver fixtures. It does not use a personal phone or load a website.
The runtime record distinguishes actual Settings/PackageManager/chooser/receiver
observations from recorded fallback/routing Intents whose viewer creation is
blocked. Earlier host-only statements below describe the completed host phase.
Runtime evidence: [P-056 offline verification](../../verification/P-056-offline-verification.md).
API30 and API36 guarded runs now pass:16 native handoffs and16 chooser
cancellations across both skins, plus actual Settings default-role selection,
implicit editor-first entry, preferred/sole-browser discovery and recorded fixed
fallback. All986 production hashes are unchanged. Ordinary debug/unsigned-release/
test builds and lint passed after diagnostic cleanup. Actual shipping APK scans exclude all443 diagnostic/test markers and
retain the normal package/min30/target36. Native compact/wide normal/200% IME,
Tab/Enter and accessibility-node cases passed on API30/36 (16 cells). The API30 app XML passed but its runner retained
a font-cleanup failure (null expected,1.0 observed); that disposable guest stopped.
The API36 runner exited0. See the offline record for exact scope and qualification.
Full review approval remains pending; the ticket remains in-review.

## Authorized host validation — 2026-11-01

In this preceding phase the user authorized builds, lint, focused host tests and
test-source compilation. The no-execution instructions farther below describe an
earlier phase. Emulator, phone, ADB and network tests were prohibited at this point;
C01 stayed deferred. No merge, release, push or done status was authorized.
Actual subsequent runtime results and the latest boundaries are recorded above.

Selected checks: compile ordinary/opt-in host and instrumentation test sources;
assemble debug/unsigned release/test APKs; lint; the P-056 Browser layout/route
matrix, synthetic external resolver/recorded dispatch/entry cases, adjacent fixed
viewer-intent checks and destination classification tests. All synthetic dispatches
record outgoing Intents without creating viewers/browsers or starting routers.
Results, failures and source identities will be recorded without reusing P-054
passes as evidence for the changed P-056 tree.

## Current host results — 2026-11-01

The authorized host phase passed after correcting a real compile defect in the
preserved implementation. Both debug and unsigned-release app builds, debug test
APK assembly, opt-in host/unit and instrumentation test-source compilation passed.
The final focused run passed **25 tests,0 failures/errors/skips**:

- `P056BrowserActionHostTest`:3 methods, including80 skin/mode/locale/font/width
  geometry cells,4 compact/wide Zorro opposite-global route/cancellation cells,
  and4 both-skin draft/recreation/empty-output cells.
- `ExternalBrowserHostTest`:10 synthetic resolver/entry/recorded dispatch methods.
- `ExplicitVisitIntentHostTest`:3 adjacent fixed-entry methods.
- `ViewerDestinationTest`:9 destination classification methods.

These are host SDK36/Robolectric or JVM observations, not actual Android role,
installed-browser, speech/touch or network results. Instrumentation sources were
compiled and packaged, never executed. Neither a real viewer/browser nor a native
router was launched by the recorded-intent fixtures.

Initial compilation failed because `ResolveInfo.handleAllWebDataURI` is hidden
`@SystemApi`, absent from the installed public SDK. The production helper and
regression fixtures now use public `GET_RESOLVED_FILTER`/`IntentFilter` members,
retaining the platform browser predicate (APP_BROWSER or browsable VIEW/web scheme
without data authorities), self-package exclusion and fail-closed missing-filter
handling. No reflection, broader site-app eligibility or weakened assertion was
introduced to make compilation pass. Earlier failed logs/source remain preserved.

Lint completed in both the opt-in host and ordinary configurations without errors.
Ordinary lint reports1212 warnings; comparison with the recorded main baseline
identifies one new warning, `UnusedResources` on `e_cleaning_open_link`. This is
reachable through both dynamic Zorro root variants and exercised by the matrix;
no suppression/deletion was used. The other added signatures in the opt-in profile
belong to unchanged historical host fixtures. No new reachable P-056 defect was
established from those warnings. This is not a warning-free lint claim.

Both actual shipping APKs contain the P-056 dispatcher and have zero matches
against441 diagnostic/test descriptors and diagnostic manifest markers; normal
package identity and min30/target36 remain. The test APK contains the instrumentation
regression class. All986 production hashes match the final pre-run identity.
Results and exact commands/source/APK identities are in
`.scratch/p056-host-validation-20261101/attempt3/` and `ordinary-lint*`.
See the [host validation record](../../verification/P-056-host-validation.md).

Still pending: actual API30/current default-role selection, implicit editor-first
entry, installed-browser/default/sole/multi/no-browser chooser and cancellation/
failure/fallback/no-loop behavior; adjacent routing/consent and actual keyboard/
accessibility checks across both skins/locales/normal and200%/compact and wide;
then fresh Astra/high review with current evidence. No emulator, phone, ADB or
network testing ran. C01 stays deferred. Main is unchanged; no merge, push,
release or done status. Older no-execution/source-only paragraphs below remain
historical phase records, not the current host result.

## Pre-host composition analysis — 2026-11-01

Current main is `9735cf2f45bc0440465a4c1e2e2d9be9fc44f423`, integrating
P-054. The exact previous P-056 checkpoint `0547aae62b6cdd09adc7e401e8d5a86712f768ac`
and its worktree remain unchanged. Work continues on `codex/p056-default-browser`
in `.scratch/worktrees/p056-default-browser`, rebased onto current main.
Earlier analysis/review below describes the pre-P-054 implementation and is
historical wherever it assumes the old editor layout or global-only Tor choice.

### Current domain, cause and chosen approach

Clear/Zorro now share `PurlActivity` under `AppearanceActivity`. Clear's result
card is shared by compact/wide layouts; Zorro's compact and wide result panes
use explicit skin layouts and the existing dock. Current Open/Preview commands
call the explicit in-app viewer; Zorro's compact Open sheet chooses a next-visit
route, and its wide selector can set `visitTor` without changing the global
preference. Existing confirmations, field grouping, draft/selection and appearance
owners remain authoritative. The old monolithic layout include and listener
cannot replace these files without destroying that work.

Port the hostless manifest/query declarations, unconditional editor-first router
and explicit non-self browser helper. Add a separately identified Browser section
with a short Open button and explanatory text, using existing Clear/Zorro semantic
styles. Put it in Clear's shared result card and both Zorro result panes; entry
mode continues to hide the result group. Preserve the existing in-app controls,
route choices, save/share/copy, error feedback and all original ids/listeners.
No framework, preference or retained owner is added.

The new action closes the current field group, rejects empty output, and uses the
current exact edited output plus `effectiveTor()`, not a stale/global-only value.
On compact Zorro it reuses the existing per-visit route sheet with an explicit
browser-dispatch target. Clear and wide Zorro use their applicable current choice.
Show the effective route and explain that ordinary Direct can use another browser;
Tor/onion/I2P remain in pURL and other browsers control their own privacy settings.
The original Open target stays the in-app viewer. Cancellation dispatches nothing.

`websiteVisitRequest` must preserve the supplied ordinary route in its in-app
fallback and Tor branch using the existing fixed-route `viewerIntent(url, tor)`.
Otherwise an explicit Direct override with global Tor on (or vice versa) could
silently use the global value when no browser launches. Actual-host classification
continues before external discovery; special destinations retain their original
entry and consent/admission owners. Every chooser target remains explicit and
outside the complete pURL package, including aliases. No incoming intent, render,
route change, recreation or choice cancellation may replay an outgoing action.

Alternatives rejected: restoring the old Activity/layout; changing an existing
in-app Open into external handoff; reading only global Tor; hiding the new command
in a skin-specific dock that is absent in other states. A dedicated scrollable
section preserves both designs' existing commands and gives concise labels context.

### Risks and ordered source work

1. Rebase and resolve each overlapping hunk against P-054; never restore old whole
   Activity/layout files. Preserve the checkpoint and unrelated working trees.
2. Adapt the separate Browser layouts and four-locale resources. Reuse existing
   type, surfaces, target sizes and responsive result containers; no font shrinking.
3. Bind explicit browser dispatch and existing route sheet as distinct command
   targets; preserve sheet lifecycle tracking, route scope and confirmations.
4. Pin ordinary fallback/Tor intents to the supplied route; retain special-network
   classification, no implicit self-target, chooser alternatives and failure behavior.
5. Update regression sources for both skins, compact/wide layouts, edited output,
   per-visit/global mismatches, existing in-app commands, cancellation, recreation,
   empty/invalid input, special hosts and self-alias exclusions.
6. Perform read-only source/diff checks only. No tests, Gradle/build/lint, emulator,
   ADB, phone or network operations. C01 stays deferred. Do not merge, push,
   release, mark done or reuse P-054 passes as P-056 validation.

### Deferred acceptance gates

Build/test compilation, ordinary focused tests and lint remain unrun. Later
API30/current validation must prove default-role eligibility and actual implicit
editor-first entry without fetch; external default/sole/multiple/no-browser choices,
chooser cancellation/failure/no-recursion; both skins/modes/locales at normal/200%
and compact/wide, keyboard/accessible reachability, exact current output, fixed
per-visit routes and no recreation replay. Tor/onion/I2P and consent/entry behavior
must remain covered without treating synthetic intent interception as live routing
proof. Full fresh Astra/high review remains pending after authorized validation;
the earlier source-only BLOCKED verdict is historical and is not current approval.

## Pre-host source disposition — 2026-11-01

Rebase onto `9735cf2` completed in the focused continuation worktree. The preserved
checkpoint/branch/worktree and canonical main's dirty/untracked work were not
modified. The three source conflicts retained P-054's current editor/root layout,
with only P-056's browser-role manifest declarations applied. The old monolithic
layout include was replaced by themed sections rather than restored into the
redesigned root.

Prepared source changes:
- `AndroidManifest.xml`: hostless HTTP(S) role filter and narrow browser queries.
- `OpenLinkActivity`: exact editor-first forwarding while retaining P-054 appearance
  and screen-protection base behavior; dormant alternate entry removed.
- `ExternalBrowserUtils` / `CustomTabsUtils`: preserved explicit non-self discovery,
  external default/chooser behavior and self-package warmup exclusion.
- `PurlActivity`: distinct Browser command/route-sheet target, current output and
  effective route, empty refusal and qualified route caption. Original in-app
  controls and save/share/copy/field/lifecycle ownership remain in place.
- `RequestUtils`: classification before discovery and fixed ordinary route on Tor
  and no-browser/launch-failure fallback, never a global-preference substitution.
- `cleaning_open_link` and `e_cleaning_open_link`: Clear/Zorro semantic styles,
  full-width short button, heading and explanation; no new mascot speech or icons.
  Clear's shared result card and both Zorro result panes include the section.
- Four `default_browser.xml` locale files: current explanation/heading/accessibility
  name; visible button reuses the existing localized single-word Open resource.
- `ExternalBrowserRoutingTest`: updated fixed-entry assertions, both skins/modes,
  current output, cancellation, recreation/empty refusal, opposite-global route
  fixtures and special/invalid dispatch source cases. Browser-dependent assumptions
  remain explicit; no-browser and installed-browser observations are separate gates.
- New opt-in `P056BrowserActionHostTest`: planned80 geometry cases across four
  locales, two skins/modes and five compact/wide/font profiles, plus production
  route-control cancellation/override cases. These are unrun source, not results.

Only a brief source/diff correction check was performed. No Gradle invocation,
test, build, lint, emulator, ADB, phone or network operation ran for this phase.
No rendering or actual large-text fit is claimed. Regression sources have not
been compiled. P-054's passing results are not evidence for P-056's changed tree.
The previous BLOCKED source-only reviews remain historical; no new independent
review or approval is claimed for the composed source. C01 remains deferred.

All acceptance checkboxes below stay open until authorized validation. Required
next gates: compile ordinary/test/opt-in host sources; debug/unsigned-release and
lint; focused helper/editor/layout regressions; actual API30/current browser-role
and implicit editor-first entry; installed-browser/default/sole/multi/no-browser,
chooser cancellation/removal/fallback/no-self-loop; exact edited output, per-visit
Direct/Tor against opposite global defaults; both designs, four locales, normal/
200%, compact/wide and real keyboard/accessibility reachability; adjacent invalid/
onion/I2P routing/consent preservation; then fresh Astra/high review of the full
current diff and actual evidence. Network testing remains prohibited and cannot
be silently used to close any gate. No merge to main, push, release or done status.

## Selection and boundaries — 2026-10-27

The user selected implementation alongside another session's cleaning/viewer UI
work, with the cleaning editor first and no loop when opening the cleaned URL in
another browser. **Do not run tests yet.** No Gradle tasks, emulator, ADB, phone
operations or runtime checks are part of this implementation phase. Add regression
sources for the later validation phase. Do not change SPEC, shared locale resource
files, appearance preferences or the other session's work. Keep the editor's new
explicit action hookup small and put its layout/strings in separate resources.

## Problem and evidence

`OpenLinkActivity` declares VIEW/DEFAULT/BROWSABLE and HTTP/HTTPS, but also a
wildcard host. Android's browser-role implementation queries a hostless HTTP
intent and requires `ResolveInfo.handleAllWebDataURI`; the wildcard declaration
is inappropriate for generic browser eligibility. This is source evidence, not a
device reproduction. Removing the host must still be checked on API30/current
Android in Settings > Apps > Default apps > Browser app.

`RequestUtils.websiteVisitRequest` already classifies destinations before dispatch:
invalid inputs are refused, I2P uses its fixed entry, Tor/onion uses the in-app
viewer, and ordinary Tor-off URLs use an unpinned Custom Tab VIEW intent. Once
pURL is default, that final implicit launch can resolve back to `OpenLinkActivity`.
`OpenLinkActivity` currently forwards to the editor; its unused whitelist stub
also leaves a dormant alternate viewer-entry branch.

## Approach and implementation analysis

Incoming links keep a short-lived router Activity that forwards the exact URL to
`PurlActivity` and finishes. No default selection, network fetch, Tor start,
cleaning policy, editor draft or viewer ownership is changed by receiving a link.
Remove the unused whitelist branch to make editor-first entry unconditional.

Make the manifest generic and declare narrow HTTP/HTTPS package-visibility queries
for Android11+. Discover enabled, exported, unrestricted browser handlers with
MATCH_ALL plus MATCH_DEFAULT_ONLY, excluding the calling app's whole package.
Construct Custom Tab VIEW intents pinned to each exact external component. Keep
the resolved default when it is an eligible external browser; open the sole
external browser directly; otherwise use Android's chooser with explicit primary
and alternate intents. Every target retains the same exact URL; no unpinned
VIEW target may enter that chooser. Use EXTRA_ALTERNATE_INTENTS rather than
EXTRA_INITIAL_INTENTS, whose two-entry limit would hide installed browsers.
If no external browser exists, or launching fails, retain the current explicit
in-app viewer fallback. Cancelling a chooser does not launch a fallback or replay.

An implicit chooser with exclusions depends on exclusions and may retain site-only
apps. Choosing the first installed browser would remove user choice. Explicit
browser components address recursion at the original external-dispatch boundary
without editor guards, URL markers, persistent browser preferences or new UI.
System default-browser settings already provide selection; an in-app role request
button is outside this bounded change and would overlap the UI session.

### Reachability correction during independent source review

The initial plan assumed the editor already exposed `websiteVisitRequest` as an
Open action and could therefore stay completely outside the UI files. Source review
found that `PurlActivity` exposes Detail/Preview/Share only: Preview deliberately
uses `viewerIntent` directly, while the existing shared external-dispatch method
is reached from About links. Hardening that method alone does not deliver a
reachable editor-to-external action. This is a pre-existing reachability gap,
not permission to change Preview's behavior or leave the user's goal incomplete.

Add a separate **Open link** button below the existing three-action row, with a
short explanation that ordinary Tor-off links use another browser when available,
while Tor and I2P stay in pURL. Use one layout include and a small listener in
`PurlActivity`: close the current field group, reject empty output using the
existing notice, then pass the exact current `resultUrl` and current Tor preference
to `websiteVisitRequest`. No automatic action on create/resume/recreation or
on incoming VIEW is added. A separate full-width row avoids changing the original
three-button fit logic. Put translations in new per-locale resource files.
Parallel integration now has two small shared-file hunks (Activity listener and
layout include); the UI session must retain the action ID/listener or carry the
same command into its new layout. The viewer Activity/layout remains untouched.

All discovery/intent construction is synchronous and local, on the existing calling
thread. There is no retained Activity, asynchronous callback, new worker, network
resource or persisted state. Package changes between discovery and launch can
still fail; the existing explicit fallback owns that failure. External browsers
retain their own network/privacy policy. Existing Tor/onion/I2P classification
must remain before external discovery. Source inspection cannot establish OEM
picker behavior, actual chooser presentation or a third-party browser's handling.

## Implementation and test plan

1. Add narrow browser visibility queries and remove the wildcard incoming host.
2. Make the incoming router always forward to the editor, preserving extra keys.
3. Add a shared explicit external-browser intent helper and use it only on the
   existing ordinary Tor-off path; prevent Custom Tab warmup from selecting pURL.
4. Add the explicit Open link action/include and four-locale strings; keep Preview
   intact. Add an editor-click instrumentation regression that intercepts outgoing
   launches, verifies the exact current edited URL, and refuses any pURL router target.
5. Add instrumented regression sources for manifest eligibility, self-package
   exclusion (including aliases), default/sole/multiple/no-browser cases, exact
   URL preservation, disabled/non-exported/site-only handlers, and launch failure.
   Reuse the existing CleaningActivityTest editor-entry regression later.
6. Inspect the focused diff and document deferred validation. No test execution.
   Once tests are authorized, assemble/lint, run focused regressions, then use the
   resource-aware runner for API30/current actual Settings/default-role selection,
   implicit incoming links, editor-first/no-fetch behavior, Open-to-external without
   recursion, chooser cancellation and no-external-browser fallback. Check adjacent
   Tor/onion/I2P paths before final review/integration.

## Acceptance

- [ ] Installed pURL is selectable in Android's default-browser settings, without
  a Play listing or domain association.
- [ ] Ordinary incoming HTTP(S) links open the cleaning editor first, preserving
  the exact input; no network action is triggered by entry.
- [ ] Explicit Open sends the exact cleaned URL only to an eligible external
  browser component, or uses the existing in-app fallback; it cannot resolve to
  any component in pURL's package.
- [ ] The separate editor Open link action uses current output and current Tor
  choice; Preview remains in-app, empty output is refused, and recreation never
  replays Open. The button and explanation are available in en/cs/es/ru.
- [ ] External default/sole/multiple/no-browser cases, launch failure and chooser
  cancellation work; more than three browsers remain available.
- [ ] Tor/onion/I2P/invalid-destination policy and UI work remain preserved.
- [ ] Required validation and independent Astra/high review are recorded before
  completion/integration.

## Verification

Pending by explicit user instruction: all builds, lint, JVM/device tests and actual
default-browser/chooser checks. Source regressions are prepared, not passing evidence.
Base: `ea1038b1363db0f9e6d0ee9bb45ca1c796b2399c`. Existing unrelated dirty/untracked
files were inspected and remain owned by their original sessions. No spec changes.

Primary references:
- [AOSP browser role eligibility](https://android.googlesource.com/platform/packages/modules/Permission/+/b9a93e0e9285e16b729294fee7005e64473edb68/PermissionController/src/com/android/permissioncontroller/role/model/BrowserRoleBehavior.java)
- [Package visibility declarations](https://developer.android.com/training/package-visibility/declaring)
- [Chooser alternate intents](https://developer.android.com/reference/android/content/Intent#EXTRA_ALTERNATE_INTENTS)

## Review and completion

Implementation and regression sources are prepared. The brief implementer correction
check traced all external targets (primary and alternate) to explicit non-pURL
components and kept the fallback outside the external-launch try/catch, so a failing
in-app fallback is not accidentally attempted twice. `git diff --check` passed;
this is whitespace inspection, not a build or test. Independent source review
identified the initial plan's editor-action reachability gap above; the minimal
editor hookup is now included in scope. Settings UI, existing shared strings,
viewer Activity/layout and product specification remain outside the change.

Round 1 source-only independent review: `/root/p056_reviewer`, model `gpt-6-astra`,
reasoning `high`, fresh context (`fork_turns: none`). Reviewed base above and selected
snapshot SHA-256 `280af863f7a58e3398c4608e003252df8266b23ca0be7c1f36375464a49cf2fe`.
Actual verdict: **BLOCKED**. The reviewer identified P2 unmet editor-to-external
acceptance: base `PurlActivity.showPreview()` uses `viewerIntent` directly and the
shared external helper was only reached from About. No additional blocking defect
was confirmed in the changed routing code. Required build/lint/device/default-role
validation remained unrun. Disposition: added the explicit Open link command,
separate layout include/four-locale resources and an instrumented editor-click
regression that intercepts launches, checks exact current output, preserves Preview,
refuses empty output and checks no recreation replay. These sources are unrun.

UI integration note: retain `R.id.action_open_link`, its listener in `initButtons`,
and the `@layout/cleaning_open_link` include when integrating the parallel UI work,
or carry their command/explanation into the redesigned screen. The helper API is
`RequestUtils.websiteVisitRequest(context, currentOutput, currentTorPreference)`;
`viewerIntent` deliberately remains the explicit in-app Preview command.

Round 2 source-only independent review: same `/root/p056_reviewer`, Astra/high,
reviewing corrected 15-file snapshot SHA-256
`2e582c5aa0962e0370838b3629c2b1a8c3c9927510ba1cb6dc4429eee4923958` against the
same base. Actual verdict: **BLOCKED — required validation remains deferred**.
The reviewer confirmed the original P2 reachability issue is resolved and found
no new blocking source defect. No builds, tests, lint or device operations ran.

Remaining gates: debug/test compilation and lint; focused regressions; actual
API30/current default selection and implicit links; external default/sole/multiple/
no-browser, cancellation/failure/no-recursion; current output/Tor choice; adjacent
Tor/onion/I2P/invalid paths and editor-first/no-fetch; all four locales, large-font/
keyboard scrolling and actual touch/keyboard action activation. The two helper
dispatch tests require an installed external browser and skip if none exists; the
editor regression permits the valid no-browser fallback and is not standalone
proof of installed-browser selection. Record the installed-browser prerequisite
and actual external dispatch separately during the deferred runtime phase.

Implementation phase is complete, with `git diff --check` passing. All required
executable verification and full review approval remain open by the user's explicit
no-tests instruction. No integration, commit, push or release is claimed.
