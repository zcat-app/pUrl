# P-021: pURL feature preservation and maintenance

Runtime validation and fresh-context Astra/high independent review completed on
2026-10-03: APPROVE, no blockers or missing required checks.
See [ticket](../plan/tickets/P-021-purl-fit.md). This comparison answers pURL decisions,
not which engine has more browser features. No production migration is selected.

## Decision inputs

| pURL requirement | Original with focused fixes | Gecko integration |
| --- | --- | --- |
| Actual simple form submission plus request/response controls | An isolated candidate filters unnamed controls before the pinned recorder serializes them; no outgoing-byte edits. Both tested bodies and STEP/DROP controls passed. | Existing request/response controls and exact native form body measured in P-018/P-020; the same new form cases also passed. |
| Current MHT save/open | Existing platform path and production Android file UI are reusable; a real archive round trip is exercised here. | No supported direct MHT save/open path identified in exact Gecko 157 artifact/source; preserving it needs additional archive work. No substitute implementation built. |
| Request counts and metadata | Current production counters/console are reusable; they describe intercepted stages, not all browser traffic. | Extension IDs/events can feed counters/console; lifecycle/error/redirect counting needs integration, and complete coverage is not established. |
| Privacy-relevant redirects and body handling | Small form repair does not fix prior wrong document identity, redirect referrer disclosure or the remaining body-reconstruction limitations. | Prior tested native body/redirect identity and no-referrer behavior work without reconstructing responses. |
| Conservative cookies | Existing production policy/notice code is reusable; the small candidate intentionally does not copy it. | P-020 proves useful hooks; full original-occurrence authority and UI notices still need implementation. |
| Traffic control with Tor/scripts | Prior native WebSocket/worker TCP and WebRTC STUN bypass observations remain unresolved. | Prior limited SOCKS tests and cookie hooks are promising; native Tor and all traffic-path control remain unverified. Actual extension removal can release held work. |
| Maintenance responsibility | Retain existing integration; repair inspector coupling, redirect handling, request coordination and uncovered traffic paths. | Replace viewer integration, own engine/security updates, cookie authority, extension lifecycle and archive compatibility. |

No numeric 2x/3x effort multiplier is supported. Copied experimental backend code is
isolation plumbing, not newly required production code. Gecko removes some browser
network-reconstruction work but adds concrete pURL-specific responsibilities.

## Original candidate: narrow repair, explicit coupling

`OriginalFitFormRepair` uses inspector 1.1.4's public extra-script option to wrap
its recorder and omit unnamed DOM controls from the input snapshot. Named empty
values, original invocation context/arguments/return and page DOM are preserved.
The wrapper is a small helper; no dependency fork or new serialization framework
is introduced. It nevertheless depends on the **undocumented** recorder function
and input shape, so upgrades require inspection and actual form-byte regressions.
An upstream equivalent would skip unnamed controls in the recorder loop.

This is not full HTML-form fidelity. Disabled/submitter controls, name encoding,
files/multipart, streams, matching concurrent same-URL bodies and JavaScript-off
body forwarding retain the earlier limitations. A small repair to one reproduced
bug does not prove the complete original architecture is inexpensive to repair.

The candidate is separate from default `AdapterBackend`; production cookie/Tor/
ownership code is not replaced with this minimal lab copy. The lab menu exposes
“Original · focused repair candidate” beside the existing comparison Activities.
Its ordinary request controls use the same UI. Archive APIs are exercised through
instrumentation; no new product file UI is proposed.

## Gecko archive gate: source evidence, not a failed runtime test

Inspected exact `org.mozilla.geckoview:geckoview:157.0.20260924084938` AAR SHA256
`25de06a6204382c08e405adc36da7373098bdc230d6d768f17a6fe971f0dece0` and matching
[official source artifact](https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/157.0.20260924084938/geckoview-157.0.20260924084938-sources.jar)
(887,997 bytes). Packaged build metadata pins source revision
`8eb25af4acf031ab1e06abf1a912275083c820ed`.

The inspected public API exposes PDF saving and generic loading, not MHT archive
saving/opening; packaged extension schemas/JS provide no supported pageCapture or
saveAsMHTML route. Generic loadUri/data and page-content extraction do not establish
MIME archive serialization or rendering. Mozilla [MHTML save bug 40873](https://bugzilla.mozilla.org/show_bug.cgi?id=40873)
is open with WIP attachments; older [open bug 18764](https://bugzilla.mozilla.org/show_bug.cgi?id=18764)
is WONTFIX. Those records corroborate API inspection; they are not runtime results.

Missing work is exporting the live document and already-fetched resources, decoding
existing pURL/WebView MIME archives, and enforcing a safe import boundary. Keeping
WebView only for old archive import still leaves saving the live Gecko page unsolved.
PDF/HTML substitution, re-fetching a page in another engine or writing an archive
subsystem would change scope or introduce new ownership; none was selected or built.
The Gecko agent stopped at this boundary instead of creating a failing stub Activity.

## Failure handling: measured distinctions

App-controlled shutdown can close the page before uninstalling the Gecko controller;
P-020 demonstrated that ordering for held requests. Messaging loss with the extension
retained plus session closure also blocked the tested held POST. Deliberately removing
the extension while keeping the page alive for 250 ms released one POST. This proves
that uninstall is not a cancellation primitive, **not** that every normal crash
leaks or that an engine fork is inevitably required.

Exact packaged WebRequest JS has a rejected-listener Promise branch that reports an
error and continues, and the extension-process delegate does not report each crash
while respawning remains enabled. Crash-to-request/proxy timing remains unmeasured;
P-020 did not configure an isolated remote extension process. Neither architecture
gets a complete-control claim from these source facts or from controlled shutdown.

## Bounded validation

Three new cases: original repaired forms/control stages; the same forms/control
stages with Gecko; and WebView MHT save/reopen. Form fixtures include an unnamed
submit button, an unnamed text input and a named empty field. Both successful bodies
are checked on the wire, held requests have no receipt before STEP, held responses
are not rendered, request DROP prevents transmission and response DROP prevents
delivery. This is one simple form subset, not a general upload suite.

The archive fixture includes HTML, a visible SVG image and a script request. Saving
awaits the native callback and checks MIME parts. Import uses a fresh Activity and
fresh WebView after closing the original HTTP fixture; title and image pixels must
render with scripts/network disabled. This is a capability check of a trusted
synthetic archive, not an arbitrary-file import security audit or a production
archive-policy change.

The existing 22 probes remain in `ViewerLabSuite`; run
`scripts/test-local.sh --viewer-lab` using the documented resource/GPU recipe.
Source-only Gecko archive evidence is not counted as a device pass. No native Tor,
new traffic-coverage benchmark, general history behavior or fingerprinting test runs
in this slice.

### Recorded results (2026-10-03)

The guarded `--viewer-lab` run completed **25 tests, 0 failures/errors/skips**:
all prior 22 probes and the three new cases, on the API 36 Android 16 emulator in
a non-debuggable release lab build. Debug/release assembly and lab lint passed (0 errors, 14 warnings, including
diagnostic WebView/API configuration and deprecated file-access settings).

- Original and Gecko sent exactly `value=fixture-post` and
  `value=fixture-post&empty=`. Request STEP/DROP and response STEP/DROP passed;
  each fixture received two approved POSTs and no dropped third POST. All observed
  HTTP fixture receipts traversed the synthetic SOCKS relay.
- Original saved a 1,371-byte MHT with HTML and SVG parts. A new Activity/WebView
  rendered its title and green image after the original server closed, with
  JavaScript and network loads disabled and no new-fixture requests.
- Gecko archive support is a source/API gap; no fabricated archive implementation
  or failed runtime archive test is counted here.

The first trial had two failures: the wrapper lacked a separator after the upstream
script's trailing function-expression assignment, and the test used an Android-
unavailable `Files.readString`. A leading semicolon and `readAllBytes` corrected
these integration defects. The complete suite was rerun without weakening assertions.

The runner retained the 8 GiB launch floor, 6 GiB memory cap, 5 GiB high threshold,
512 MiB swap cap and 300% CPU cap. Launch availability was 9,122 MiB; measured group
peak was 5,369,901,056 bytes, with zero OOM/max events. Host availability reached
5,727 MiB during execution: the launch floor is not a host-memory reservation.
The owned emulator stopped before review; `adb devices` showed no attached device.

## Recommendation boundary

There is no demonstrated justification to replace pURL with Gecko merely to repair
the observed form bug. Under the existing MHT requirement it is not a drop-in
feature-preserving migration. Keep the original production viewer while selecting
focused repairs; retain Gecko evidence as an alternative if its concrete benefits
later justify the archive and integration cost.

This is **not approval of the original's remaining privacy gaps**. Complete traffic
control remains an unresolved requirement; neither current candidate satisfies it.
Do not prolong the comparison with browser features or small cosmetic refinements.
Any further architecture experiment must target a remaining required control that
could change the choice, with explicit cost and a stopping condition.
