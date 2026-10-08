# P-044 performance and design evidence

This record separates measured results, historical leads and planned work. Source
baseline: `e5a1b146e04ea554d55c3d0e8a2b4dc0fcc18995`. Date: 2026-10-08.
Root owns the resource queue; this agent has performed no build or emulator work.

## Evidence status

| Item | State | What it supports |
| --- | --- | --- |
| Fresh source inspection | Completed | Current control/layout structure and causal hypotheses |
| P-040 50,000-character unbroken word | Historical failure | Combined action exceeded 5 s; no proven main-thread cause |
| P-040 72,000-character structured URL | Historical focused pass | Separate source setText 1,384 ms/Detail 77 ms/replacement 9 ms, exact contents/history interruption; only that shape |
| P-041 inherited landscape consent | XML inspected | Continue with JavaScript action was <90% visible; screenshot at failure and causal geometry missing |
| Current physical-device inventory | Root host preflight reports none attached | No physical performance/accessibility cell available; sandbox listener failure is separate |
| Current installed/enabled TalkBack inventory | Package present; final exact check passes spoken-service/touch-exploration readiness, fails missing Visit node | Partial actual gesture evidence; no complete current archive task or speech quality claim |
| Fresh release responsiveness/screenshots | Baseline4 plus five valid additional profile cells inspected | Scoped scores and actual geometry; failed fixture assertions remain distinguished below |

Root preserved the clean ordinary build in
`.scratch/P-041-ordinary-exclusion-1/receipt.json`: ordinary debug/test/release
assembly exited 0 without optional init, no emulator and no distribution signing,
2026-10-08 13:21:49–13:23:02 UTC. Unsigned release size is 72,592,997 bytes and
SHA-256 is `b04464464612553fc80748c8304ed77ce1f73f8adb3d1af10edadc5ba3f5a21d`.
Before/after appsrc digest is
`1b0c60becd6071b84106b82ceaa0bfa0c318b4456764fc558551dbde20d66935`
(includes optional P-041 source; production HEAD unchanged). This is artifact
preparation, not installed non-debuggable/runtime measurement. Root reports all
four release DEX files exclude the optional privacy probe. The later measurement
APK's local test signature and runtime identity require a separate receipt.

A second final clean ordinary baseline is preserved in
`.scratch/P-041-ordinary-exclusion-2/receipt.json`, 2026-10-08
14:11:52–14:13:02 UTC, exit 0, no emulator or distribution signing.
Unsigned release size remains 72,592,997 bytes; SHA-256 is
`a8e88359c086cec9777387c303a0c9e1b6f1106638700bc5c63949228141916f`.
Before/after appsrc digest is
`07fdc455069fda20ec7b18a3b0f86736da1d917bcfdaab7f15429eab940d5386`.
Root verified all optional privacy/performance classes absent from the four
ordinary release DEX files. The earlier preparation remains historical evidence;
this latest unsigned APK is not the locally test-signed installed runtime artifact.

## Exact bounded runtime sequence

Run only after root schedules it. Every artifact/result directory is copied before
the next build overwrites it. Retain APK SHA-256, code/fixture hash, runtime package
flags, UTC window, selected methods and complete XML/no hidden skips. Use synthetic
URL/bookmark/page data. Restore changed guest profile/preferences and stop the
owned emulator before review.

### 1. Inventory and capability gate

Before guest launch, root captures `adb devices -l`; physical entries are inventory,
not authorization to install or change their settings. In the admitted guest,
capture `getprop ro.build.version.sdk`, ABI, `wm size`, `wm density`, actual
configuration/fontScale/locale/night state, IME, `dumpsys webviewupdate`, installed
package flags and TalkBack package/service/version presence. Verify pURL is
foreground and input dispatch healthy. Capture the actual renderer and cgroup
peak/high/max/OOM events through the existing runner.

Inspect supported `perfetto --help`, atrace categories and `dumpsys gfxinfo` output
on that guest. Choose a short sched/gfx/view/input/wm/am system trace only when
supported; record missing data as unavailable. Do not add production profiling
flags, request privileges or install profilers. A trace lacking app call stacks
cannot establish Java text-shaping versus parsing by itself. A bounded off-main
`Thread.getAllStackTraces` sampler in an admitted optional target instrumentation
fixture can capture Java main stacks during actions, with overhead recorded.

Interpretation references checked 2026-10-08: Android's
[dumpsys documentation](https://developer.android.com/tools/dumpsys) describes
version-dependent recent-frame output; keep raw headers/counts and do not assume
an entire gesture or test fits the frame buffer. AndroidX's
[Macrobenchmark launch implementation](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-benchmark-release/benchmark/benchmark-macro/src/main/java/androidx/benchmark/macro/MacrobenchmarkScope.kt)
also treats `am start -W` as insufficient proof of a rendered frame. Android's
[WebView memory guide](https://developer.android.com/topic/performance/memory/guide/webview-memory)
explains that package meminfo covers the app/browser process while the separate
renderer is accounted separately. Report renderer PSS only with a positive
Activity-service connection/PID association; do not aggregate arbitrary processes
whose names contain “webview”. No release profiling/debug flag is added.

### 2. External release startup baseline

Use the release locally signed for testing through the existing opt-in mechanism;
never distribute it. After successful connected instrumentation, AGP may have
uninstalled the target: reinstall only the immutable copied test-signed release
APK after green exact-method XML and a healthy guest. Verify its installed APK
SHA equals the preserved build, signature receipt, version and non-debuggable
flags. Root captures five `am force-stop` cycles with positive PID disappearance,
then five warm-process launches. All use
`am start -W -f 0x10008000 -n crypto.crab.app.purl/.ui.MainActivity`
(NEW_TASK|CLEAR_TASK), creating a fresh Main rather than delivering an intent to
an already-resumed screen. Warm samples require the same positive PID before/
after launch and changed Main window identity. Failure to prove these conditions
leaves that startup measurement incomplete. Use raw WaitTime/TotalTime/ThisTime only
when present, retain every observation, report median/range rather than an
unstable high percentile. A force-stopped process with warm disk/system caches is
not a cold-boot startup. Require welcome/menu foreground screenshot or hierarchy
and actual Manual URL activation after each launch; timing alone is insufficient.
Separate launcher readiness from Tor and first WebView provider startup.

### 3. Ordinary local editor and scroll batch

Narrow portrait, fontScale 1, English, keyboard initially hidden. Use exact input
`https://www.youtube.com/watch?v=clip&v=duplicate&utm_source=fixture&flag&empty=#section`.
Collect five independent repetitions of source paste, one append/delete edit,
Detail, first Keep/Drop, Undo and source/output viewport scrolling. Keep each real
UI action under the existing five-second dispatch bound. Measure dispatch-to-action
completion separately from the next rendered frame/visual state; retain pending
or timed-out states. Confirm exact raw output, first-occurrence state/reason,
Undo restoration and no outgoing network/share/copy side effects. Collect raw
`dumpsys gfxinfo <package> reset` / `framestats` around each action group, retaining
valid frame count, janky count and frame deadlines when available. Do not infer
frame statistics from “Skipped frames” alone. Record PSS/Java/native memory
snapshots with `dumpsys meminfo <package>` before and after one bounded 20-step
edit/Undo cycle; label renderer/process scope and do not claim a leak verdict.

Then compare 1, 50 and 200 ordered short parameter occurrences, Detail hidden/open,
same deterministic synthetic generator and lengths/counts logged. Confirm first
and last occurrence actual target drags/taps and output. This discriminates total
text work from row-count/render work without expanding to unbounded stress.

### 4. Giant-word discriminating batch

Fresh editor/process state. Start with one 1,000-character unbroken-word control,
then 50,000 unbroken `x` characters as the original shape. Source setText,
replacement and Undo are separate measured actions; capture the unchanged
five-second deadline result and attempt state before cleanup. One paired valid
URL with the same total length and slash-separated single dropped value keeps
short output. Compare Detail hidden/open and incoming-link output editing only if
the first pair leaves the guest healthy. Log lengths and exact hashes before/after;
no truncation, arbitrary cap, longer timeout or silent dropped edit is permitted.

Start raw frame capture and a ≤10-second supported system trace before the long
action. Use a bounded sampler while the action is pending to capture main-thread
stack observations; do not call an idle-wait API to obtain responsiveness evidence.
Classify latency against parsing/session copying, View inflation, text layout,
frame scheduling and host/renderer stalls only when the trace supports it. One
reproduction plus one discriminating pair is enough for this phase. Stop on guest
health failure/ANR; capture bounded diagnostics, do not pile more long inputs onto it.

### 5. Viewer batch

Use one controlled local static HTML fixture with visible title/colored marker,
text long enough to scroll and a known finite request count. Measure first viewer
opening, next viewer opening, request receipt, rendered marker and page scrolling
separately. Capture frame/memory observations around app Advanced open/close,
debugger enable/STEP/DROP/RUN and a native-form notice/choice. Use existing controlled
test clients/fixtures only when their routing scope is recorded. Ordinary direct
fixture throughput is not Tor readiness/privacy/performance evidence. Do not send
public benchmark traffic or repeat the already-completed Tor matrix.

### 6. Visual and reachability profiles

Five cells, root can combine capture with the batches above:

| Cell | Logical profile | Font | Purpose |
| --- | --- | --- | --- |
| N-P1 | Current narrow portrait, record actual dp | 1 | Ordinary hierarchy and task flow |
| N-L1 | Same narrow guest landscape; also reproduce inherited 1600×720 px/actual-density consent cell | 1 | Short-height menu/viewer/dialog reachability |
| N-P2 | Narrow portrait | 2 | Large text, translated labels, IME |
| N-L2 | Narrow landscape | 2 | Most constrained vertical state |
| W | Actual ≥800 dp wider profile, record portrait/landscape | 1, targeted 2 | Wide-space use and long-label overlap |

Capture Main, cleaner (manual/incoming), Settings, address list/edit, bookmark
transfer preview, archive import/Links destination and viewer (compact/Advanced,
Tor script consent). In baseline English capture the full flow; use Russian or
Spanish long-label profiles and any failed control in all shipped locales. Avoid
a full combinatorial suite when targeted observations establish the candidate.
Pair every screenshot with active-window/configuration/node bounds. On cleaner and
bookmark edit, show actual IME, scroll to final action, dismiss IME and verify task
state. On viewer/dialog, attempt real native scroll, keyboard focus/activation and
touch of both script choices, Cancel, Retry and explicit Load when applicable.
Capture failure before finishing Activity. Never bypass visibility constraints with
programmatic performClick to claim touch reachability.

## Critique rubric and preliminary candidates

Final ratings use 1–5: 1 blocks routine tasks, 2 frequent serious friction,
3 usable with material weaknesses, 4 coherent/reliable in examined cells,
5 polished and consistently accessible in those cells. Score each dimension
separately; ratings are evaluative judgements, not compliance certifications.
The table below preserves initial candidates; final supported scores and corrections appear in the fresh profile evidence section.

| Candidate | Source/observed basis | Priority if reproduced | Confidence now |
| --- | --- | --- | --- |
| Consent buttons on short-height screens | Actual P-041 <90%visibility failure; no foreground screenshot | High: informed choice must be operable | Medium for symptom, low for cause |
| Viewer controls consume first-viewport height | Baseline4 confirms outer header/page scrolling; fixed one-line ellipsized URL/status | Medium; high only if an essential action cannot be recovered | High for outer scroll owner; constrained profiles pending |
| Main short-height collision | 200 dp logo, 42 dp top margin, six bottom-aligned buttons; only intro scrolls | High if manual entry hidden/overlapped | Medium source, runtime pending |
| Cross-screen accessible names/targets | Cleaner has localized names and 48 dp controls; viewer/settings/bookmark Back containers are 46 dp with a glyph and no XML contentDescription; debug switch 24 dp | High for essential unnamed controls; medium for target refinement | High dimensions/source, actual node semantics pending |
| Settings text/switch overlap | Long localized label and switch independently aligned left/right without mutual constraint | Medium/high if meaning or state obscured | Medium source, runtime pending |
| Visual hierarchy consistency | Dark violet palette, several rounded/colored panels, bold labels/elevation; newer cleaner/transfer controls coexist with compact legacy glyph controls | Medium polish after reachability | Source-only judgement; screenshot pending |
| Mode discoverability | Manual input enables source and disables output; incoming link reverses that; direct-output warning/Undo explain state | Medium if users cannot find editable field/reset | Medium source; use task screenshots |
| Long-input responsiveness | P-040 original failed batch; UI-thread parse/render and optional all-row rebuilding | High if normal-sized edits stall; medium for rare huge paste | Historical failure certain; cause pending |

Positive evidence to preserve: local cleaning needs no server; ordered occurrence
and actual rule/manual reasons explain removal without falsely calling every
parameter tracking; stable localized Keep/Drop actions, bounded full-state Undo,
fixed snapshot policy and explicit consent/recovery protect user control. Do not
erase these explanations/warnings to produce an uncluttered score.

## Results and completion

Bounded runtime investigation and scored critique are complete, with retained
failed checks and explicit limits. Startup completes ten admitted samples; local
editing passes in portrait/wide cells; giant-word staged actions pass with positive
text-layout stack evidence; large-font landscape consent has clipped choices.
Current TalkBack task and some fixture assertions fail. See fresh profile and
giant-word sections for final supported results. Root owns independent review and
integration. No production fix, redesign or SPEC amendment is selected here.

### Prepared fixture and correction check

Root authorized the isolated class and init script after ordinary baseline
assembly. Prepared class:
`crypto.crab.app.purl.ui.web.PerformanceDesignProbeTest`; select these exact methods:

- `measureLocalEditingAndRows`: five ordinary paste/append/delete/Keep/Drop/Undo
  repetitions, 1/50/200-row rendering, genuine scroll, exact output, frames/memory.
- `measureGiantWordStages`: structured 50,000-character control first, then
  1,000/50,000-character unbroken inputs; separate actions, exact hashes/Undo and
  main-stack samples. This changes observation order so a failing giant word does
  not erase the paired control; it does not erase the historical combined failure.
- `captureDesignScreensAndIme`: Main/actual Manual entry, Settings, address list,
  bookmark draft/IME, transfer entry, both cleaner modes/IME/keyboard Undo, archive
  import entry. Transfer preview and loaded archive Links remain targeted follow-up
  captures; this entry-only fixture does not claim them.
- `measureControlledViewerAndFrames`: two controlled TLS viewer openings with GET,
  title and actual background-pixel positives, genuine page scroll, Advanced
  open/close, frames and memory. Debugger action timings/native-form consent remain
  targeted follow-up; the fixture does not yet claim them.
- `captureTorScriptConsentGeometry`: controlled readiness/controller and intercepted
  responses, actual three dialog choice gestures, measured dimensions/global-visible
  area fractions and actual resulting script state. No native Tor guarantee.

At assembly and connected testing use both `scripts/test-performance.init.gradle`
and the existing `scripts/test-release.init.gradle`. Required instrumentation
arguments: `purlPerformanceProbe=true`, `purlPerformanceProfile=<safe-cell-label>`,
`purlPerformanceOutputToken=<unique-root-owned-safe-token>`; optional `purlPerformanceLocale=en` (or another shipped locale). Fixture refuses a
debuggable target. Evidence is target external files `P044/<profile>/<method>/`:
foreground PNG, bounded all-window nodes, configuration/provider/TalkBack-package
inventory, raw gfxinfo/meminfo, observations and main-stack samples. Each method's
`@After` copies its owned evidence before AGP teardown to
`/data/local/tmp/purl-P044-<token>/<method>/` and requires an exact positive copy
exit marker. It executes a saved whitespace-free script path because UiAutomation
String commands use Runtime.exec tokenization. Root pulls this namespace, verifies
four positive copy receipts and actual PNG headers, and only then removes the
exact namespace. A failed pull retains it for recovery and fails evidence admission;
post-suite app external-file pulls alone cannot preserve these results. Do not infer
active TalkBack gestures from package/settings inventory: ordinary UiAutomation
can suppress accessibility services. Real speech remains unmeasured.

Root will schedule the existing opt-in `ArchiveTalkBackCheck` if the current guest
has TalkBack installed, using the locally test-signed non-debuggable variant and
restoring service/settings afterwards. A fresh pass supports that archive gesture
path only. Runtime nodes can support names/roles/state/label relationships,
focusability, declared live regions and bounds; screenshots and actual touch/key
actions support visual and keyboard reachability. They do not establish TalkBack
spoken order, speech quality or service gesture operation in other screens. No
additional cleaner service profile is selected without a material discriminating
question from the visual/node evidence.

First prepared/frozen hashes before compilation:
class `bbbd0b95590ff815638240f4e16b14789ad72e431907ccaf96c688fadb51dce1`,
init `13a32f9f4c693cb9e8512b608538fd5f433e77a3fab51a1081b3e7231d235df4`.
Brief implementer check corrected dialog Activity-focus assumptions, enabled
report-view-ID/interactive-window capture with restoration, made reveal gestures
directional and required actual viewer pixels. It distinguishes a partially
visible but operable script button from an unreachable choice. One subsequent
read-only finding remains: IME setup currently demands full EditText visibility,
which may reject intentional clipping inside the cleaner's 75 dp text viewport.
Root was notified. After the privacy run ended, the owned setup correction was
applied: reveal the bounded viewport, touch the actual visible editable field,
require focused/served/actual IME state, and issue one explicit Show only if touch
has not already opened the keyboard. Full-target requirements stay on action
buttons. Each Activity's actual configuration is now recorded. Screenshot
collection records individual screen failures and continues other screens, while
the final test still fails for any such result; a failed bounded Activity finish
stops further work and preserves the original failure. No unlimited idle-close is
entered on a main thread that remains stuck.

Root subsequently authorized two bounded live diagnostics at each controlled
viewer's positive rendered-marker stage: raw `dumpsys activity processes <package>`
and app-package `dumpsys meminfo`. The post-destruction snapshot remains separately
named. Renderer association/PSS still requires positive matching evidence.

Final prepared/frozen class SHA-256 is
`8734d1e335a2e2a72092ec77e5550b85a519ecd6365b66970f7b1f5a95b14b3c`;
init SHA-256 remains
`13a32f9f4c693cb9e8512b608538fd5f433e77a3fab51a1081b3e7231d235df4`.
Root owns subsequent compilation/runtime. No such pass is claimed here yet.


The root-owned scratch runner `.scratch/P-044-baseline-1/profile-runner.sh`
selects exactly the four healthy methods above excluding `measureGiantWordStages`.
The giant-word leaf remains a separate fresh-process follow-up. Runner SHA-256:
`3a6ad32f62151c8e51fdbd3a00f3c7a367579e7149da1246418798fc0e92bce8`;
external helper `.scratch/P-044-baseline-1/startup.py` SHA-256:
`12ea7d5d85e51737500156a727475bc87ce8cd4884ffe96894b19b1620573ee3`.
`bash -n`, shellcheck and Python compilation passed; no heavy launch or runtime
pass follows from those checks. The runner preserves the existing resource/GPU/
ownership guards, performs no privacy traffic capture, restores guest profile,
and admits startup only after fresh exact four-method successful XML and health.
A final read-only field/ID check confirmed both reflection names against production
and the referenced IDs against their actual layouts. Root holds launch ownership.


### Baseline1: preserved fixture failure, not a product action failure

Root receipt `.scratch/P-044-baseline-1/receipt.json` covers
14:20:01–14:21:45 UTC. Source digest stayed
`52375af70499a3ae2650923b0c87e7b22d85aa6baac07c211cb98d0b61ae267e`.
Build, 239 JVM tests and lint completed (266 warnings reported; this count alone
establishes no regression comparison). Connected runtime executed one fresh
`measureLocalEditingAndRows` and failed `No parameter action`; the required four
method identities did not pass. Startup was correctly skipped. Twenty-two owned
method evidence files, including the actual active screenshot and nodes, were
pulled successfully; `copy-receipt.txt` records `P044_EVIDENCE_COPY_EXIT:0`.

Inspected `runner-evidence/p044-files/measureLocalEditingAndRows/`:
API36, 720×1600 px, density280 (1.75), actual Activity411×914 dp, font1, English,
non-debuggable target; Gboard IME configured. TalkBack package is present, while
`enabled_accessibility_services` was null during UiAutomation. This does not prove
that TalkBack operated in this run. The focused app screenshot shows the original
and cleaned YouTube URL, Undo and Control Panel, and five ordered parameter cards.
The first card has the actual explanation for the kept first `v` occurrence; its
action node is clickable/enabled/visible, 84×84 px (48 dp), name “Drop parameter 1
of 5, query, v”, state “Kept”. The duplicate is separately labeled dropped. Real
Detail touch succeeded before the helper searched the wrong nesting depth.

One source/append/delete sample completed in 13/4/2 ms with actual draws at
14/18/15 ms respectively. These are partial instrumented observations, not the
planned five-sample distributions. Source raw gfxinfo has two rendered frames and
one deadline/janky frame; percentages from two frames are not a broad smoothness
score. First-card lookup failed because the clickable ImageView is inside the
row's `parameter_background` RelativeLayout, not directly inside its root
LinearLayout. Production changes its original resource ID to a generated ID.
The active screenshot/nodes establish this fixture error rather than an absent
or unreachable product action.

The focused helper correction now follows `parameter_background` and its clickable
ImageView, checks a positive generated identity, and retains genuine touch/full
bounds. Corrected frozen class SHA-256:
`1a7d53be70e61522e74cc96307fa8414fa9139cf954901aebff9046975c179af`.
Baseline2 runner at `.scratch/P-044-baseline-2/profile-runner.sh` selects the whole
class plus `notClass=<class>#measureGiantWordStages`, still requiring exactly four
fresh successful leaf identities and copied actual screenshots. SHA-256:
`4a66e3e07cc033047ace880c942b3323670175db8fe91db8f70d635ebb375aeb`.
Its startup helper is unchanged. bash syntax, shellcheck and Python compilation
passed; root holds heavy launch ownership.

Selection evidence is retained in baseline2 `selection-evidence/`: JDK25 javap of
the actual cached AndroidX runner1.7.0 classes.jar (SHA-256
`bec1e1be4f387386c44eaa2c71c35f7aa47ed08519eecea580c1de9231b9d9b5`).
Both class/notClass use the same tokenizer, and notTests method entries explicitly
route to `removeTestMethod`; exclusions precede inclusions. Current official
[ClassesArgTokenizer source](https://raw.githubusercontent.com/android/android-test/main/runner/android_junit_runner/java/androidx/test/internal/runner/ClassesArgTokenizer.java)
corroborates comma-separated class/method syntax but is not claimed as the exact
artifact version. The initial one-only pipeline cause remains unknown; no AGP
comma bug is claimed. A successful baseline2 must prove selection at runtime.


### Baseline2: local editing passed; three fixture discriminators preserved

Receipt window 14:27:31–14:29:28 UTC, source digest unchanged
`2a817ac9d907111db41e5ca0b1a66cb03ed74ae788a2e870f1e79d9fded0417d`.
Whole-class plus giant method exclusion ran exactly the four intended methods.
`measureLocalEditingAndRows` passed; the other three failed. All 221 evidence
files (about6 MiB) were preserved. This does not complete P-044. The five ordinary
repetitions confirmed exact Keep/Drop output and Undo restoration with real touches.
Source is hidden Detail only in the first repetition; later repetitions retain
Detail. These measurements include main-stack-sampler/instrumentation overhead:

| Action | Samples | Completion median/range ms | Next observed draw median/range ms |
| --- | --- | --- | --- |
| Ordinary source | 5 | 5 / 5–9 | 12 / 6–18 |
| One-character append | 5 | 6 / 3–8 | 10 / 7–19 |
| Delete appended character | 5 | 5 / 0–9 | 12 / 3–17 |
| Clear source | 5 | 2 / 1–2 | 9 / 2–11 |

Detail-open source rendering for1/50/200 rows completed in3/34/145 ms, observed
draws4/40/165 ms. Actual outer scroll moved0→1892px for50 rows and2420→4324px
for200; this does not claim the last row was reached. The200-row main samples
at45ms show `updateExplanation`→`initDetail`→`renderState`, and at88ms show
AppCompat/Material TextView creation and LayoutInflater→`createDynamicLayout`→
`initDetail`. Row/render work is positively observed; this does not diagnose the
unmeasured giant word. Real touch receipt durations deliberately include35ms press
and120ms observation plus injection/shell overhead; they are not control-response
latency estimates. Raw per-source frame captures contain only1–3 frames each,
with deadline flags; keep those facts rather than a whole-task smoothness score.

App-package PSS snapshot before/after the local batch was102,862/131,402 KiB,
Java heap PSS6,412/12,376 KiB and native heap PSS19,928/36,676 KiB. These cover the
instrumented app process, which had earlier viewer/controller work in this suite;
they are neither an isolated cold-cleaner memory baseline nor renderer memory.
No leak verdict follows from these two snapshots.

Main/Settings/address-list/transfer-entry/archive-import/cleaner/bookmark screenshots
were inspected, not merely counted. In this narrow portrait cell, Main has visible
menu actions with a large logo/onboarding area and equal visual weight for Manual,
Settings and Exit. Transfer uses full-width bright-violet text buttons, while the
address list and archive viewer use compact glyph controls; hierarchy and button
styles vary. Settings switches expose OFF state but have no text/contentDescription
on the switch node; their labels are separate siblings. Legacy Back/Add controls
show only glyph children, unlike cleaner's localized Back. These are supported
node/design observations; actual TalkBack naming remains a service test question.
The cleaner's ordered explanation/state metadata and clear Undo are strengths.

The three failed methods are diagnosed only as follows:

- Consent root-relative Rect(213,448–634,532) plus dialog-origin(18,474) exactly
  equals active-node screen Rect(231,922–652,1006). The dialog stayed focused at
  that position in before/failure nodes. This establishes a coordinate error in
  injection. Android's [View reference](https://developer.android.com/reference/android/view/View#getGlobalVisibleRect(android.graphics.Rect))
  defines the rectangle relative to the root view. It does not rule out the
  earlier P-041 landscape visibility failure.
- Viewer GET/title at256/257ms preceded visible finished content; the marker
  predicate asserted instead of polling hidden/empty state. Actual loading
  screenshot is preserved; no rendered-page pass is claimed.
- Main's real Manual navigation screenshot exists; cleanup encountered transient
  parent RESTARTED. Both cleaner Share-with-IME screenshots exist; the next focus
  assertion lacked the existing keyboard tests' TAB departure from touch mode.
  Bookmark Save is partly under the actual IME. Center swipes cross the nested
  Description ScrollView, so outer-form edge gestures are still required before
  attributing inability to scroll to the product.

The bounded fixture correction translates root coordinates, intersects the visible
window frame (including IME), requires two active-dialog node/View agreements,
returns not-ready for hidden/empty viewer content, uses real child Back plus parent
RESUMED, and uses TAB then real DPAD_CENTER for Undo. Target-ancestor edge gestures
record before/after ScrollView position; full action bounds remain mandatory.
Distinct failure screenshots and stack text preserve exact aggregate failure stages.
Frozen corrected class SHA:
`cef2ca532de1c1e47177503c9c50b6ad502bab27835431003621b8b11fedb0fc`.
Root owns its compilation/runtime gate; no corrected pass is invented.

Baseline3 scratch runner `.scratch/P-044-baseline-3/profile-runner.sh`, SHA
`291af637567133b00f556c41e358586172a9df7775c0f07ad58a73634ab1d93c`,
retains the exact four-result/evidence/resource gates, with shell syntax and
shellcheck passing. External startup is now independently measured by root from
baseline2's immutable test-signed APK SHA
`116e264928ad6366fa5a686d497e3b71f4e829e063608cf515c4a776f3c9e473`.
A first external attempt failed an unsupported dumpsys-window focus-field assumption;
that was fixture admission, not an observed startup failure. Root's second attempt
uses the current input/foreground health classifier. Runtime result remains pending.


### Independent external startup2: ten completed positive samples

Inspected `.scratch/P-044-startup-2/runner-evidence/startup/receipt.json`:
exactly five force-stopped-process/warm-disk and five same-process/new-Main samples
completed, all with actual Manual navigation/foreground proof. Installed APK SHA
matches the immutable built locally test-signed release
`116e264928ad6366fa5a686d497e3b71f4e829e063608cf515c4a776f3c9e473`;
versionCode9/versionName1.1.1; package flags omit DEBUGGABLE. Cold samples have
positive prior process disappearance; warm PID3922 is retained across distinct Main
window identities. All use NEW_TASK|CLEAR_TASK; these are fresh Activity launches.
Representative cold Main and warm Manual screenshots were inspected and show the
expected app screens, not merely successful command status. Root is verifying all
per-sample screenshots/foreground/health receipts separately.

| Startup state | TotalTime samples ms | Median/range ms |
| --- | --- | --- |
| Force-stopped process, warm disk/system caches | 887,452,387,359,201 | 387 / 201–887 |
| Warm process, fresh Main Activity | 46,50,54,34,43 | 46 / 34–54 |

These are raw am-start launch times followed by visual/task admission; they are
not a measured screenshot/render completion latency or cold-boot result. This
measurement does not include Tor readiness or first viewer/provider startup.
The overall startup-only harness exited1 only because it still required a missing
instrumentation evidence namespace despite running no instrumentation. Retain that
harness/cleanup error separately; the ten completed timing/proof samples are valid
and no repeated startup run is selected. It does not turn baseline2's three failed
instrumentation methods into passes.

Remaining performance limitations are explicit: baseline2 did not compare the full
hidden/open row matrix or reach last row200, run the planned20 edit/Undo loop,
measure actual debugger/native-form consent timing, or obtain live renderer PSS.
Its partial per-action frame rings cannot establish whole-task smoothness. Giant
word trace, controlled finished-viewer memory/frames, and profile adaptability
captures remain the meaningful next measurements; no generic lab expansion follows.


### Baseline3 admission and baseline4 supported outcomes

Baseline3 sandbox-only supervisor stopped before build/guest (exit8: unavailable
KVM/ADB listener capability). It is not a device or product result. Root admitted
baseline4 under the ordinary host user with the same frozen optional class.
Exactly four methods ran: consent and local editing passed; multi-screen design
and viewer reported failures, all copied and retained. Source stayed unchanged;
The retained239 JVM results pass; `testReleaseUnitTest` and lint were UP-TO-DATE
in baseline4 (retained266 warnings, no errors). Fresh device XML ran the four
selected methods. Resource high/max/OOM
events0, minimum host available5,310 MiB, owned cleanup completed. No further
fixture-patch cycle is selected for these observations.

All three script choices now have matching actual screen rectangles and1.0
visible-area fractions in this narrow portrait cell, 84px/48dp heights. Actual
touches dismiss the dialogs and the resulting enabled/off/cancel script states
match the selected choices. This establishes that cell, not the old landscape
failure or all configurations.

The controlled viewer has GET/title at203/204ms and actual marker pixels at716ms.
Its compact foreground PNG shows the heading and rows0–13; after the actual swipe,
the failure PNG shows rows19–43 with the viewer header scrolled out of view.
Therefore page content did scroll despite `WebView.getScrollY()` returning0.
`webview_activity.xml` wraps header+WebView in an outer ScrollView; that outer owner
moves the expanded content. The fixture asserted the wrong scroll owner. The
initial source-only unscrollable-header hypothesis is explicitly corrected; no
product page-scroll failure is claimed. Second viewer opening, Advanced timing and
post-close memory did not execute after this assertion, and remain missing.

Live viewer app meminfo gives PSS144,113 KiB, Java heap PSS15,136 KiB and native
heap PSS37,312 KiB. Positive raw service association links app PID3655's
ConnectionRecord for SandboxedProcessService0 with renderer PID3712's matching
ServiceRecord and client relation. Renderer identity is supported; renderer PSS
was not sampled and must not be substituted with the app PSS.

Distinct design failure stacks identify three UiAutomation key-event acknowledgement
assertions in `key()` (Main child Back, manual/incoming IME Back), before their
subsequent foreground/Undo predicates. These are fixture admission failures;
current keyboard Undo/Back behavior is not proved or disproved by them. Real Manual
entry and cleaner Share-with-IME captures remain positive observations. The existing
P-038/P-040 keyboard results remain historical evidence, scoped as previously stated.
Bookmark Save remains partly occluded by IME after14 target-scroll edge gestures,
each reporting form ScrollView0→0. Its nested/outer layout and actual screenshot
support a keyboard-open reachability weakness in this cell. Recovery by dismissing
IME remains a required observed task check; no production fix is selected here.

Root's `P-044-startup-2/root-runtime-verification.json` positively validates all10
samples,20 actual PNGs and exact installed artifact/non-debuggable identity. Its
independent startup result is complete despite the separately retained harness
namespace cleanup error. Planned targeted profile/giant/TalkBack results follow;
no pure20-Undo or full hidden/open row matrix expansion is selected.

### Fresh profile evidence and design ratings

Scores use the stated 1–5 rubric and assess the examined product, before any
follow-up change. They are judgments grounded in foreground pixels, nodes and
real actions; they are not accessibility certification or physical-device scores.

| Dimension | Rating | Confidence | Observed basis |
| --- | --- | --- | --- |
| Visual design | 3/5 | High within captured screens | Consistent teal/purple palette and clear field/section headings; dense gradients, competing bright/deep-purple action styles and low visual separation of primary versus secondary actions. Short landscape Main buttons overlap the decorative logo. Wide Main stretches six buttons across nearly the screen while a large logo/intro/empty region pushes them toward the bottom. |
| Accessibility | 2/5 | Medium | Cleaner occurrence/location/manual-reason text avoids color-only meaning; real Keep/Drop and Undo succeed in ordinary portrait, and Share is fully visible above IME at font2/Russian. Large-font landscape consent truncates the recommended action and clips Continue/omits Cancel from its visible action area. Legacy icon/switch nodes require further spoken-name checks; current whole-app TalkBack speech/focus order is unmeasured. |
| Usability/UX | 3/5 | Medium-high | Direct Manual entry, original/edited URLs, exact state explanations and restoring Undo make the central cleaning task understandable. Privacy choices are explicit. Long centered Settings paragraphs slow scanning, and Tor copy overstates protection. Narrow bookmark Save remains occluded with IME after bounded real scrolling; dismiss/Done recovery is unmeasured. |
| Adaptability | 2/5 | High for geometry, medium for task recovery | Russian font2 wraps menu/transfer/cleaner text and all six portrait Main actions fit; wide Settings fits font1 content without collision. At 914×411dp/font2/Russian the consent action stack exceeds the visible dialog. Landscape Main overlaps its logo; wide portrait mostly stretches the phone layout rather than using its space for task content. |

Actual valid cells, read from Activity configurations rather than intended runner
rotation, are N-P1 baseline4:411×914dp/font1/en; N-L1-2:914×411dp/font1/en;
N-P2-1:411×914dp/font2/ru; N-L2-1:914×411dp/font2/ru; W-P1-1 and
W-P2-1:914×1463dp/font1/en and font2/ru. All use280dpi synthetic emulator
bounds. W-P1/W-P2 are wide portrait cells; **wide landscape remains unmeasured**.
The original N-L1-1 retained its actual portrait configuration and cannot support
a landscape conclusion. The screenshots are genuine UI captures; filenames alone
are not evidence of a completed task.

N-P2-1 and both wide cells execute four exact methods: local editing and consent
pass, multi-screen design and viewer fail. N-L1-2 local/design/viewer fail and
consent passes. N-L2-1 fails all four. These are retained failures, not a green
matrix. Some failures are known harness admission/scroll-owner assertions:
UiAutomation key acknowledgements precede Back/keyboard-Undo state assertions;
viewer screenshots positively demonstrate page scrolling under the outer
ScrollView. Landscape cleaner reveal/focus failures do not establish that all
possible user scroll paths are blocked. Do not use aggregate XML failure counts
as four independent product defects.

N-L2-1 foreground consent shows its recommended button label ellipsized. Continue
has only45px of96px visible (fraction0.46875), and Cancel is outside the visible
action area. This is a supported action-geometry weakness; recovery by scrolling,
Back or another accessibility action was not measured. N-L1-2 settled dialogs
have all three actions visible and successful real taps. Old P-041's failed
landscape cell has the same1600×720px/density280, but no retained font/locale facts
or active dialog PNG; the fresh font1 pass does not erase that old failure.

Bookmark IME findings are cell-specific. Narrow portrait PNGs show Save partly
hidden or below the keyboard, with14 edge gestures and unchanged formScrollY.
Landscape PNGs show Gboard's fullscreen extracted editor and native Done: the
IME owns the display, so app-form scrolling is not a meaningful reachability test
there. W-P1's failure PNG shows Save entirely above the actual keyboard despite
the full-target fixture failing. That wide-cell assertion is insufficient to
claim product Save occlusion. Explicit Done/dismiss and subsequent Save activation
remain unmeasured in each of these failed task paths.

Candidate priorities, without selecting a redesign or changing the SPEC:

1. **P1, high confidence: truthful Tor copy.** `adjustment_tor_description` says
   all application traffic goes through Tor in en/cs/es/ru; Settings
   `enable_tor_description` says all traffic explicitly in cs/es/ru and broadly
   describes application traffic in en. The actual Russian Settings PNG repeats
   this promise. It conflicts with bounded intercepted/proxy coverage and measured
   DNS leakage; revise localized explanations in a separately selected change
   tied to P-041 evidence. Copy correction is not a network-containment fix.
2. **P1, high confidence: consent action geometry.** Keep every choice legible and
   reachable in short-height/font2 screens while preserving informed scripts-off
   choice and no automatic replay. Measure actual recovery before choosing the
   smallest layout correction; the current font1 portrait/landscape successes
   and font2 landscape failure form a useful regression pair.
3. **P2, medium-high confidence: keyboard-open bookmark task recovery.** Verify
   real narrow-portrait Done/dismiss/Save, then make the form scroll/inset behavior
   preserve a reachable Save path. Do not infer the same defect from wide cells
   whose actual Save is already visible, or from fullscreen IME ownership.
4. **P2, high visual confidence: hierarchy and responsive spacing.** Keep the
   consistent palette, shorten/de-emphasize onboarding and centered Settings
   prose, distinguish primary actions, avoid short-height logo overlap and bound
   wide content widths. These are proposals, not accepted product behavior.
5. **P2, medium confidence: targeted accessible names.** Cleaner localized
   state/occurrence controls are a strong model; verify legacy glyph/switch spoken
   names and focus order with installed TalkBack before editing labels. No
   numerical contrast ratio, speech quality or broad accessibility verdict is
   inferred from node/screenshot inspection.

Representative inspected paths are
`P-044-profile-N-L2-1/runner-evidence/p044-files/captureTorScriptConsentGeometry/failure-WebActivity.png`,
`P-044-profile-N-P2-1/runner-evidence/p044-files/captureDesignScreensAndIme/manual-share-ime-reachable.png`,
`P-044-profile-W-P1-1/runner-evidence/p044-files/captureDesignScreensAndIme/failure-AddressBookDetailActivity.png`
and Main/Settings/bookmark/transfer PNGs in each profile's copied method directory.
These live under ignored `.scratch/`, retained locally; docs do not commit
synthetic screenshots or APKs. TalkBack and giant-word exact checks follow below.

### Current installed TalkBack check

Root ran the existing optional
`ArchiveTalkBackCheck#talkBackDoubleTapOpensOnlyAfterConfirmation` against the
non-debuggable, local-test-key release at narrow portrait/font1/en. Receipt
`.scratch/P-044-talkback-1/receipt.json` spans15:15:14–15:16:55 UTC;
source/catalog stayed unchanged. Exact fresh XML contains one method, one failure,
no skips,15.310s. It failed at `activate` line120 because the expected
`Visit\nhttps://127.0.0.1:39975/confirmed` node was not found.

The fixture passed enabled spoken-TalkBack/touch-exploration readiness and injected
actual double taps after programmatic accessibility focus on Links. It did not
prove that those gestures opened the expected selection: the missing Visit node
has no retained active per-stage PNG/hierarchy. Cancel/Open/confirmed child GET
checks did not execute. The runner's final screenshot follows fixture cleanup
and cannot explain that failure. Report this as current partial gesture evidence
and a failed archive task check, not successful current archive accessibility or
a proved production navigation defect. No speech quality/focus-order recording
exists. Temporary service/preferences/client/permission cleanup is in the fixture;
root validates guest cleanup separately. Historical P-035's passing path remains
historical and does not substitute for the fresh failure. No new TalkBack fixture
or repeated run is selected by this critique agent.

### Giant-word discriminating result and performance limits

Root's final exact one-method run
`.scratch/P-044-giant-word-1/receipt.json` spans15:16:55–15:18:23 UTC,
exit0, source/catalog unchanged. XML reports one pass, zero failures/skips,
5.252s for the whole staged method. Actual configuration is411×914dp,
font1/en,280dpi. Fresh editors share the same process; this is not independent
cold-process benchmarking. Exact source/output lengths and SHA-256 values are
retained in observations, with real Undo taps and actual restored empty/structured
states. The inspected50k-word Undo PNG shows the expected empty editor/output.

| Input/action, one sample each | Completion ms | Next actual draw ms |
| --- | --- | --- |
| Structured50,000-character URL, Detail hidden | 332 | 332 |
| Structured replacement, Detail open | 2 | 3 |
| Unbroken1,000-character word, Detail hidden | 8 | 8 |
| 1,000-character word replacement | 1 | 13 |
| Unbroken50,000-character word, Detail hidden | 1,100 | 1,101 |
| 50,000-character word replacement | 2 | 17 |

The unchanged five-second action bound passed in these separated actions.
**The original combined P-040 timeout was not reproduced under these conditions**;
its history remains intact. This fresh measurement does establish a substantial
large-word display stall. Of27 main-stack observations at40–1,091ms,24 top frames
are native `LineBreaker.nComputeLineBreaks`, two native measured-text construction,
and one font-metrics work. Early stacks occur under original EditText `setText`;
later stacks occur under `PurlActivity.renderState` line220's output text update.
The structured control has seven line-break samples at40–289ms and one parked
sample at329ms. These are positive text-layout evidence for this fresh workload,
not a measured CPU-time allocation or proof of the historical combined timeout's
cause. Any selected optimization should discriminate original/output layout cost
while preserving exact text, local processing and grouped Undo; no parser rewrite
or production fix follows from this record alone.

Raw frame rings retain3 rendered frames/1 janky and deadline-missed frame for50k
word set, and2/1 for structured set. Tiny action rings and deliberate instrumentation
shell/sampling work do not establish whole-app smoothness or percentile scores.
Resource receipt has memory.high487, max/OOM0, peak5,374,742,528bytes and minimum
host available5,657MiB. Memory pressure/throttling and sampler/diagnostic overhead
limit comparison with physical devices or other runs; no repeat is selected just
to improve numbers. Large text remains a P2 responsiveness candidate with high
confidence in the observed layout cost and limited confidence in absolute timing.

The bounded investigation stops here. Remaining unavailable/incomplete outcomes
are explicit: wide landscape; physical devices; real keyboard Done/dismiss/Save
recovery; current complete TalkBack archive visit and spoken/focus quality; full
hidden/open row matrix and last-row200 activation; isolated20-edit/Undo memory
cycle; viewer Advanced/second opening/postclose frames-memory after the wrong-owner
assertion; live renderer PSS; actual debugger/native-form task timings; production
system trace/app-call-stack integration. Existing raw app PSS/frame observations
remain scoped snapshots, not leak or entire-app performance verdicts. Those limits
are not silently converted into successful checks or additional selected lab work.

### Review disposition and validation provenance

P-044 passed independent review as a bounded investigation with supported
results and explicit limits; actual verdict is recorded below. Completed acceptance concerns evidence quality and
scope, not a fully green instrumentation suite. Fresh device XML retains every
executed failure: consent geometry at font2/Russian landscape; multi-screen
fixture/key/reveal admissions; wrong viewer scroll-owner assertion; current
TalkBack missing Visit node. No production change or broader safety/quality
claim is justified by turning those failures into passes.

Validation freshness is distinct from copied result counts. Baseline1's build
log executes `:app:testReleaseUnitTest` and lint; baseline2's JVM task is
UP-TO-DATE and lint executes. Baseline4 and later profile receipts retain239
passing JVM results and266 lint warnings/zero errors while those Gradle tasks
are UP-TO-DATE. They are **not239 freshly re-executed tests in every cell**.
The selected connected release methods have fresh XML per admitted cell; retained
sandbox/preflight/harness failures do not count as device execution. All APKs here
use existing local test signing only, and no distribution signing/version change.

External startup's positive artifact proof identifies versionCode9/versionName1.1.1,
SDK36 target and non-debuggable installed flags, with built/installed APK SHA
`116e264928ad6366fa5a686d497e3b71f4e829e063608cf515c4a776f3c9e473`.
Baseline4's immutable target copy has that same SHA. Optional source hash changes
between earlier fixtures are documented independently; they do not silently
change the measured production base. The final optional class/init remain
`cef2ca532de1c1e47177503c9c50b6ad502bab27835431003621b8b11fedb0fc` /
`13a32f9f4c693cb9e8512b608538fd5f433e77a3fab51a1081b3e7231d235df4`.
Root owns the final ordinary-build/exclusion supplemental receipt and enclosing
independent verdict; neither is invented before its terminal evidence arrives.

### Exact-current ordinary packaging check

Root clean ordinary generation P-041-ordinary-exclusion-3 ran without either
optional init from 2026-10-08T15:23:13 to15:24:26 UTC, aggregate app/src identity
cb5f152059de710b05ef5e2c9d8b0f5addb5417705bef80c9f87236c955be041
unchanged. Debug, ordinary instrumentation and unsigned release assembled. All
DEX class definitions, ZIP entries and binary manifests were checked: no
PerformanceDesignProbe, TorPrivacy (including the new preflight class), diagnostic
Activity or fixture overlay. The unsigned release SHA-256 is
73596f5447c918632cdee965fb81cefb0ff7ea1600ad88366ce608ad94eb5990.
This is packaging/build evidence, not additional runtime or distribution signing.
Peak memory2,701,430,784bytes; high/max/OOM0; no emulator started. Exact receipts
and preserved APKs remain ignored.


### Actual independent review

Fresh-context Astra/high `/root/performance_design_review` returned **APPROVE**
on 2026-10-08 for this bounded investigation. It independently checked frozen
hashes, artifact exclusion, timings, stack samples, exact runtime outcomes and
representative screenshots. No required correction or additional heavy run
remains for that acceptance. Failed fixture/TalkBack results and incomplete
measurements above remain limitations. Actual report is retained at
`.scratch/P-044-review-1/actual-verdict.md`; frozen patch SHA-256
`913f17ba79d698ac2eaebbbfcd3946c5bece7b0dd28b8eea341627840cb622b7`.
