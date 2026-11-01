# P-056 offline runtime verification — 2026-11-01

Scope: `codex/p056-default-browser`, based on main `9735cf2`, with the current
uncommitted composition. Original pre-review runtime checks made no production
changes. The later verified permission-eligibility correction is recorded below.
C01 remains deferred. No network testing, phone operation, merge, push or release.

## Isolation and actual coverage

The resource-aware runner retains its memory/device ownership guards, build-before-
launch sequence, CPU/memory limits, read-only disposable guest and explicit serial.
An excluded init script gives the target a separate identity, removes INTERNET,
and adds an own-package browser alias. Two owned external receiver packages also
have no INTERNET permission; each displays the exact incoming URL without WebView.
Airplane mode is asserted. Preinstalled external browsers are disabled only in
this disposable guest and restored afterward. Only owned receivers are activated.
All viewer fallback creation is intercepted, so no router or website is started.

API30 final run (`api30-attempt6`) passed with runner exit0 and one fresh XML
method, zero failures/errors/skips. Actual Settings selected pURL as default;
an implicit HTTP(S) VIEW opened the cleaning editor with exact original URL bytes.
Both skins passed native touch -> explicit external chooser -> owned receiver,
with the exact current edited output, and Back cancellation without fallback or
self-router reentry. The eight cells cover en/light/100%/portrait,
es/dark/200%/portrait, cs/light/200%/landscape and ru/dark/100%/portrait per skin.
Native PackageManager cases passed external preferred default, sole browser and
no-browser discovery. Both skins' no-browser actions produced the exact fixed
Direct fallback Intent; actual viewer creation was blocked.

Twelve existing resolver/routing regression methods also passed on Android.
They use synthetic candidates and recorded dispatches for own-package/alias
exclusion, visibility, chooser breadth, exact URI preservation, failed launch,
Tor/onion/I2P classification and pinned Tor choice. These are not real network,
router readiness or third-party browser compatibility observations.

Current Android/API36 (`api36-attempt1`) passed the same cases with runner exit0
and one fresh XML method, zero failures/errors/skips. Across both actual Android
versions:16 native handoffs and16 chooser cancellations passed. All986 production
source hashes match the pre-run snapshots. Both disposable emulators stopped.

## Acceptance-to-evidence map

| Requirement | Evidence | Limit |
| --- | --- | --- |
| Generic HTTP/HTTPS role eligibility | Actual Settings role selection on API30/36; native manifest filter assertion for both schemes | Diagnostic package identity; ordinary manifest inspected separately |
| Exact editor-first incoming link | Actual implicit VIEW -> router -> editor on both APIs; exact source and one router creation | No fetch permitted by fixture permissions |
| Separate Browser action in both skins | 80 host geometry cells; native exact handoff and cancellation in 16 cells | Host geometry is not device speech evidence |
| External default / sole / multiple / absent | Native installed PackageManager observations; real chooser and owned receiver; absent-browser action in both skins | Default/sole target selection and fallback dispatch are recorded, not a website visit |
| No external loop, aliases, cancellation, failure | Actual incoming-router count, chooser cancellation; alias-filtered explicit targets; native synthetic aliases/launch-failure regressions | Third-party browser behavior is outside the owned receiver fixture |
| Current output, drafts, empty/recreation refusal | Host current-output/draft/recreation cases; actual edited-output receiver bytes | Host recreation is not OS process-kill proof |
| Existing in-app commands and per-visit routes | Host compact/wide Zorro opposite-global route and original Preview controls; native routing regression methods | Tor/onion/I2P/fallback viewer creation intercepted; no live route or network claims |
| Normal/200%, locales, compact/wide | Host 80-cell four-locale/light/dark matrix; native four-profile handoffs per skin/API | Native wide/IME/keyboard/node checks recorded below |
| Keyboard/accessibility | Native wide/IME/Tab/Enter and node checks passed in16 cells | No fresh installed-TalkBack speech claim |
| Ordinary artifact exclusion | Clean ordinary debug/release/test builds, lint and DEX/manifest scans | Diagnostic fixtures are excluded and not distributable |

## Native keyboard, IME and accessibility-node completion

The focused `P056OfflineDeviceProbe#offlineWideKeyboardAndAccessibility` method
passed on API30 and API36: one fresh XML method per API, zero failures/errors/skips.
Across both versions,16 cells cover both skins, compact360×800 and wide720×1100
at160dpi, normal/200% text, Czech labels, and a positively visible IME. Native Tab
traversal reached the Browser action; its complete target remained visible and
at least48dp high. The accessible node was enabled, clickable and focusable, with
the contextual Browser/route label. Native Enter opened the explicit chooser;
Back cancelled it without another launch. No owned receiver or viewer was opened
in this keyboard probe. This verifies Android nodes and input, not installed
TalkBack speech, every keyboard/IME, or all-device behavior.

API36's `api36-keyboard1` runner exited0. API30's `api30-keyboard1` app method and
all eight receipts passed, but its runner exited1 **afterward**: font cleanup
expected the originally absent setting (`null`), then observed `1.0` after deleting
it. The strict cleanup assertion was retained. The runner stopped the disposable
read-only guest; no personal device or persistent guest state is involved. This
cleanup qualification is not erased or reported as an aggregate passing run.
Raw original/restored font receipts remain in `local-test-rMqxa118/`.

## Preserved failures and their verified causes

All earlier attempts remain recorded as failures:

- Attempt1 stopped before guest launch: fixture APK filenames were guessed instead
  of read from actual build output. Runner paths corrected.
- Attempt2: injected touch used unsuitable source/timestamps/coordinates; corrected
  to actual touchscreen events and on-screen coordinates. Later real handoffs pass.
- Attempt3: Back synchronization failed after receiver launch; use bounded ordinary
  shell Back after observing the actual focused receiver/chooser window.
- Attempt4: route-sheet scroll requested before the target's first layout. Attempt5
  waits for measured layout and retries ordinary scroll-to-rectangle, retaining
  the full-target visibility requirement. Actual Zorro targets then passed all
  four profiles; no production layout change was justified.
- Attempt5: all eight handoffs/cancellations and default/sole-browser cases passed,
  but no-browser expected the original query after normal cleaning had removed it.
  The fixture now explicitly sets the edited output before dispatch, as the other
  handoff cases already did. No production behavior or assertion was weakened.

## Verified review finding: permission-protected browser handlers

The first fresh Astra/high review returned REWORK for one P2 eligibility issue.
The claim survived independent verification with installed Android resolver source
and an actual API30 reproduction (`api30-protected-before`): native discovery
returned both exported generic handlers requiring the ungranted signature
`android.permission.MANAGE_USERS`; the actual system chooser displayed “No apps
can perform this action.” The expected fixed fallback assertion failed. This is
a functional fallback defect, not permission bypass. The pre-fix failure is retained.

The correction filters handlers by accessible permission before default/sole/
chooser selection. A null permission, held permission or same-UID target remains
eligible; original exported/enabled/browser/self-package checks and the final
launch-exception fallback remain. No UI, URL, per-visit route or SPEC change.

`permission-host/` passed29 tests (the original25 plus4 focused permission methods),
zero failures/errors/skips, debug/release/test APK builds and test-source compilation.
Cases cover denied sole/multiple, denied preferred with a usable alternative,
granted preferred and same-UID permission allowance. Its host-profile lint passed;
1168 host-profile warnings are not an ordinary-baseline comparison. Actual ordinary
APK scans excluded443 diagnostic/test markers and retained the normal identity.

Post-fix native checks passed on API30 (`api30-protected-after5`) and API36
(`api36-protected-after1`): one fresh XML method per version, zero failures/errors/
skips, both runner exits0. Native discovery positively returned the two denied
handlers. Both skins then produced one fixed Direct fallback with the exact edited
URL, no chooser or receiver launch; Zorro's saved Tor-on preference stayed on after
its confirmed next-visit Direct choice. Actual viewer creation remained blocked.
All986 production hashes match the29-test host correction run. Both guests stopped.
`permission-native-results.json` seals the source-matched aggregate.

Three earlier API30 post-fix attempts stopped before launch at the unchanged RAM
floor; they provide no runtime evidence. `api30-protected-after4` passed Clear but
failed the Zorro Direct assertion: the sheet frame moved from top166 to24 during
touch setup. The probe now waits for the existing Material expanded state and
asserts the Direct radio is checked before confirming. Actual touchscreen input,
full-target visibility and expected route assertions remain. The unchanged app
then passed with frame top24 before touch. No app behavior, animation or sizing
was modified. Original failed XML/logcat is retained. Original pre-review handoff/
keyboard results above are not described as execution of the corrected filter.

## Evidence and remaining gates

Raw runner/build/device logs, fresh XML/logcat, diagnostic sources, fixtures,
permission receipts, source manifests and APK hashes are retained under
`.scratch/p056-offline-verification-20261101/`. This record does not replace those
original receipts. Diagnostic APKs must not be distributed.

After diagnostic use, `:app:clean`, ordinary debug/unsigned-release/test APK builds
and lint passed. Both ordinary shipping APKs have the normal identity and min30/
target36, contain the production dispatcher, and have zero matches against443
diagnostic/test DEX markers. Their manifests contain no offline identity, probe,
fixture or diagnostic alias. Lint remains0 errors/1212 warnings. Exact hashes and
inspection receipts are in `ordinary-inspection.json`; build output is in
`ordinary-restore.log` (after handoff) and `ordinary-final-restore.log` (after
keyboard checks). Both restore invocations exited0. The final ordinary APK
inspection repeated the443-marker exclusion and0-error/1212-warning lint result.

Original offline coverage reconciliation is complete within its recorded scope.
API30/API36 protected-handler checks now pass. Independent fresh-context
Astra/high run `/root/p056_astra_fix_review` returned **APPROVE** for snapshot
`42a1ccfecc65ae286329daa9c5768f72cbfbea8947b6d875fdb1714124d8b08d`,
closing the verified P2 with no further blockers or required checks for the
bounded offline change. The optional native four-receiver chooser expansion was
not selected as additional work. Following the successful native checks,
final corrected ordinary debug/release/test rebuilds and lint passed; inspection
again excluded443 diagnostic/test markers.
The corrected ordinary APK hashes match the permission-host builds. No emulator
is left running by this task.
P-054 checks and previous BLOCKED source reviews do not approve this P-056 tree.
P-056 subsequently completed [local integration](P-056-local-integration.md), with
reviewed source identity and unfinished-work preservation checks. No push, release
or live-network acceptance claim follows. C01 remains deferred. The full review
identity and disposition are recorded in the ticket.
