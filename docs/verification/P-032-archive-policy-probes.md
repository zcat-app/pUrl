# P-032: Archive network and navigation probes — partial results

2026-10-07. API 36 x86_64, WebView `153.0.8010.36`. Synthetic test-only WebViews
on a MainActivity host; **production viewer and SPEC unchanged**. These are
capability measurements, not implementation approval or general archive isolation.

## Supported first-run observations

The original probe source passed three instrumentation methods in
`local-test-6DEeKqpz`. XML: 3 tests, 0 failures/errors/skips, timestamp
2026-10-07T10:50:07, mtime 10:50:10.416172Z. Its accessibility cases did not
dispatch actions, so a green class result did not establish all investigation goals.
That exact source, XML and decoded records are preserved in `.scratch/P-032-probe-1`.

| Cell | Observation |
| --- | --- |
| Native WebView positive control, scripts off | 8 loopback TLS connections and 4 HTTP requests: embedded image, missing image, missing stylesheet and missing frame. Source image visibly rendered. |
| Test OkHttp adapter positive, native network blocked | 4 adapter calls and 4 HTTP requests. WebView's network setting did not block application-owned requests. |
| HTML with native blocking and adapter refusal | 0 additional fixture connections/requests, 0 admitted adapter calls, 4 denied callbacks, 0 green image pixels. |
| Fresh real MHT with both controls | 4822 green image pixels, 0 additional fixture connections/requests, 0 admitted adapter calls; no HTTP callback was observed. |
| HTML and MHT text/image/`_blank` link taps | Main-frame GET, gesture=true, redirect=false. Text link hit type7 returned destination; image link hit type8 returned image source, while asynchronous href lookup returned the link destination. |
| HTML and MHT keyboard anchor activation | Main-frame GET with gesture and matching anchor/href metadata. |
| HTML GET form tap | Same destination, method, main-frame/gesture/redirect flags as the anchor; hit type0 and no href. Query contained the synthetic field value. |
| HTML POST form tap | Interception callback with POST; no navigation override callback. |
| Saved MHT GET/POST form taps | No request callback observed. Do not infer a stable app-enforced form policy: serialization and engine restrictions were not separated. |
| HTML automatic refresh / frame | Refresh: main-frame GET, gesture=false. Frame: subresource interception, gesture=false. |
| Saved MHT automatic cases | Refresh produced no callback; frame produced a `cid:` subframe callback. The probe refuses navigation callbacks, including `cid:`; this is not a test of embedded-frame preservation. |
| Accessibility and stale-node experiment | Text lookup dispatched no action. Inconclusive; unchanged last-tapped href is not proof of a stale-node exploit when the second action never occurred. |

The archive was produced by real `saveWebArchive`, with a visible source image and
an image MIME part checked. It was reopened at a unique URI to avoid P-030's observed
URI reuse dependence. The original run did not retain its serialized MIME; absence
of callbacks cannot establish exactly which missing references/forms survived saving.

All network claims above concern the fixed loopback TLS fixture and its observation
window. Native and app HTTP positive controls worked. This does not cover DNS,
UDP, system services, other origins/providers, unrelated local-resource access,
Tor routing, production interception, format validation or all-process offline use.

## Harness correction and failed repeat

The second source replaced accessibility text search with bounded node traversal,
enabled transient UiAutomation view-reporting flags, and added synthetic MIME logging.
`local-test-iteylCw8` failed 3/3: XML timestamp 2026-10-07T10:57:19, mtime
10:57:23.206383Z. InputDispatcher identifies the blocking window as
`Application Not Responding: com.android.systemui`, owned by uid1000, while
injection targeted pURL uid10217. Source-image visibility also failed.

One unchanged retry, `local-test-QwhAUqtz`, also failed 3/3, XML timestamp
2026-10-07T11:02:36, mtime 11:02:36.883679Z. Its Logcat identifies the same
System UI ANR window. Both emulators were cleaned up by the runner. No further
device retries were made before the user authorized diagnosis below. Source/XML/per-test evidence is preserved separately as
`.scratch/P-032-probe-2` and `.scratch/P-032-probe-3`.

Both failed runs had memory-high pressure but zero memory-max/OOM events. Admission
checks passed. Minimum available memory during the final run was 6079 MiB; the
6144 MiB admission guard was not bypassed. The later diagnostic below identifies
the service timeout and excludes the test accessibility setup as its trigger;
the precise blocking call remains unknown.

Build/assembly succeeded. JVM 181/0/0/0 was up-to-date for unchanged JVM sources;
lint stayed at 0 errors / 267 warnings. At that point the current source had no successful
complete device run. The subsequent health-gate trial below now supplies one.

## Authorized System UI diagnosis

After retries stopped, the user authorized diagnosis. One unchanged-source method,
`automaticNavigationAndStaleLastTappedNode`, ran through an ignored copy of the
same guarded runner, with bounded input/window/ANR/DropBox/screenshot captures before
instrumentation and at cleanup. No production, test source, resource limit, GPU
setting or AVD setting changed. Diagnostic commands add startup time; a pass alone
would not establish causation.

Persisted Android DropBox reports recovered the original failures:

| Failed run | Keyguard ANR (CEST) | First test start (CEST) | Finding |
| --- | --- | --- | --- |
| `local-test-iteylCw8` | 12:54:51.673 | 12:56:16.556 | System UI `KeyguardService` execution timed out after 20120 ms, about 85 seconds before the test. |
| `local-test-QwhAUqtz` | 13:01:16.774 | 13:02:10.314 | Same service timed out after 20092 ms, about 54 seconds before the test. |

This excludes the probe's accessibility setup as the trigger for these two hangs.
Both reports show severe guest startup contention: CPU pressure `some avg10`
86.20/86.58%, total CPU utilization 100/99%, and I/O pressure `some avg10`
20.51/18.62%. Other stock Android apps also recorded startup ANRs. The System UI
stack dump itself timed out in `tombstoned`, so the exact blocking call or lock
cannot be identified. Startup resource contention is the leading explanation;
these observations do not isolate host RAM, CPU quota, GPU or a particular service
as the underlying cause. No OOM kill was recorded.

The runner checks ADB and `sys.boot_completed`, then sends unlock keyevent 82;
it does not check for an ANR or a usable foreground window before instrumentation.
That lets an unhealthy boot become misleading test failures. It is a test admission
weakness, not proof that the runner caused the service hang.

Diagnostic run `local-test-4lEXjl7s`: XML **1 test / 0 failures / 0 errors / 0 skipped**,
timestamp 2026-10-07T12:11:57Z, mtime 12:11:57.776399Z. Both pre-test and final
ActivityManager snapshots report no ANR since boot. Actual renderer was NVIDIA
host OpenGL ES, Vulkan disabled. Memory admission was 9350 MiB, minimum during the
run 5873 MiB; memory-high events occurred but memory-max/OOM remained zero. The
6144 MiB admission guard was preserved. Emulator cleanup completed.

This validates only the selected method on the current source, not the full class.
The stale-node accessibility action now returned `true`, but produced no navigation
callback. It therefore still does not prove a form submission or stale-node exploit.
The initial source's three-method pass does not cover this changed accessibility
harness. At this diagnostic stage, full navigation provenance remained incomplete.

Evidence: `.scratch/local-test-4lEXjl7s` contains original snapshots and logs;
`.scratch/P-032-ui-diagnostic-1` contains XML, ANR summary and separately extracted
historical System UI records identified by PID 918 and 915. Both test source files
were byte-compared with the preserved third-run source and were unchanged.

## Decision supported now

Script-disabled MHT image viewing with network refusal remains a plausible approach
on this provider. Callback flags alone cannot identify hyperlinks. Touch/keyboard
node metadata is promising, but accessibility and stale metadata remain unresolved.
Do not adopt an anchor-only production gate or claim universal form isolation from
these results. The proposed SPEC amendment remains unapproved.

The health-gate trial below completes the next infrastructure step. Further product
analysis should focus on accessible-node identity and actual activation, rather than
changing accessibility flags to fix startup hangs. Preserve resource guards and
input-window ownership checks; do not dismiss/hide ANRs or weaken positives. A separate
usable link-selection design remains the alternative if native metadata proves
insufficient; production implementation should wait for that evidence.


## Health-gate trial and full current-source probe run

User authorized trying the bounded health gate and reporting findings. The runner
now calls `scripts/emulator-health.py` after its existing unlock key. The helper
requires explicit no-ANR-since-boot state, enabled/unfrozen dispatch, an application
component focused on display 0 and its normal responsive input channel. It polls
transient/unknown states for at most 45 seconds; recorded ANR fails immediately.
Failures retain bounded ANR/input/window/system-log/screenshot diagnostics before
owned-emulator shutdown. No dialog dismissal, AVD reset, resource-limit change or
app/test-source change was used. This observes admission readiness only; an ANR
could still occur later and a responsive channel does not prove visible content.

Validation before device work: six helper tests passed (healthy, ANR, malformed or
missing data, transient focus, unresponsive/frozen dispatch and bounded timeout),
13 fake-SDK runner tests passed, and shellcheck passed. The simulated ANR prevented
connected Gradle, preserved diagnostics and stopped the owned fake emulator.
This is controlled refusal evidence, not a new real-device reproduction of an ANR.

`local-test-jzM5pRY2` passed the **unchanged complete P032 class: 3/0/0/0**.
XML timestamp 2026-10-07T12:37:35Z; filesystem mtime 12:37:36.788979Z.
At 12:35:00Z the gate observed the responsive Nexus Launcher window and no current-
boot ANR; final ActivityManager snapshot also recorded no ANR. Actual NVIDIA GLES
and disabled Vulkan were verified. Pre-emulator memory admission 8910 MiB; minimum
during the run 5001 MiB, with memory-high events but zero memory-max/OOM events.
The 6144 MiB floor is an admission check, not a continuous host-memory guarantee.
The runner cleaned up the emulator; no Gradle/emulator process remained.

Assembly/build passed. JVM 181/0/0/0 and lint 0 errors / 267 warnings were up-to-date
for unchanged app sources. The full product device suite was not run for this trial.
Source/XML/per-test logs/decoded records and serialized image-fixture MHT are retained
in `.scratch/P-032-health-trial-1`; the runner directory contains health/resource logs.

Observed capability results:

- Native positive: 8 TCP connections / 4 HTTP requests; adapter positive: 4 calls /
  4 HTTP requests despite native blocking. Both-barrier HTML: zero green pixels,
  four refused HTTP callbacks, no new connection or admitted adapter call.
- Both-barrier MHT: 4839 green pixels, zero new fixture connections/HTTP requests,
  zero adapter calls. The `cid:` frame callback was refused by the test as before.
- The retained 2829-byte MIME confirms embedded SVG bytes and an HTTP-looking image
  identifier. The missing-image URL survives without an image part. The failed CSS
  and frame loads have serialized parts; they are not evidence of unsaved live
  resources. This narrows the missing-resource observation to what survived saving.
- Touch text/image/blank links and keyboard links generated expected navigation
  callbacks in HTML and MHT. HTML GET forms still share link callback flags/URL,
  while HTML POST appears only in interception. MHT form taps produced no callback.
- Accessibility anchor actions returned true in HTML and MHT, and HTML form action
  returned true, but none produced a navigation callback. MHT form action returned
  false. The stale-node action likewise returned true without a callback. Matching
  href/node metadata in these cells is not proof of successful activation or a safe
  hyperlink/form distinction; accessible-node identity and action delivery remain
  unvalidated. Do not count the green class as resolving those questions.

Finding: the admission check works in controlled refusal tests and admitted this
healthy real boot. It does not establish that startup contention is fixed. Embedded
snapshot images plus scoped network refusal remain supported on this provider;
universal or accessible hyperlink provenance is still unproven. Recommend keeping
the bounded health gate for future tests, subject to independent review before
integration, and resolving the accessibility evidence before committing to a native
link-identification policy. No product/SPEC amendment, commit, merge or push occurred.


## Independent review

Fresh-context Astra (`gpt-6-astra`, high effort), Codex CLI thread
`01a11667-221b-78c2-8daa-4446caa5a140`, returned **APPROVE**, no blocking findings,
for the complete bounded investigation and health-gate patch
`fa61e2c68a118d3b1f1d37fa89fdc528b198d5e8bd154946ef008959e4dfdeac`.
It confirmed the raw evidence supports the stated conclusions and unresolved cases;
no required check was missing for this scope. Six helper tests, shellcheck, diff and
local-link checks were independently rerun. It did not rerun Android/Gradle work.
This verdict does not approve the archive-policy proposal. Original working files
matched all 323 pre-review manifest entries after review. Full review evidence is
retained in `.scratch/P-032-review-1`; no executable changes followed the verdict.
