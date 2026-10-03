# P-018 viewer comparison

The prototypes demonstrate that in-app STEP/DROP/RUN inspection can be retained
with browser-owned networking. Neither alternative is ready to replace production:
both resumed a held POST when their inspection controller was actually removed.
The separate lab is an investigation, not a change to the product contract.

## Observed behavior

Environment: API 36 x86_64 emulator, Android build BP22.250325.006/13344233,
WebView `133.0.6943.137`, GeckoView `157.0.20260924084938`, request-inspector
`1.1.4`, OkHttp `5.5.0`. Tests require a non-debuggable, locally debug-key-signed
lab release. CDP connects from the application UID to its own abstract Unix socket;
no desktop debugger or ADB forwarding supplies inspection.

| Controlled observation | WebView + OkHttp | Native WebView + CDP | GeckoView + extension |
| --- | --- | --- | --- |
| Request hold, then STEP | Works | Works | Works |
| Response hold before rendering, then STEP | Works | Works | Works |
| GET DROP before receipt | No receipt | No receipt | No receipt |
| Response DROP after POST sent | POST received, response not rendered | Same | Same |
| Two concurrent fetches, then RUN | Both received | Both received | Both received |
| Actual HTML form body | **Altered:** `value=fixture-post&=` | Exact `value=fixture-post` | Exact `value=fixture-post` |
| Redirect's document `location.pathname` | **Old `/redirect`** | Final `/final` | Final `/final` |
| JavaScript off: GET request/response stepping | Works; page script remains off | Works; page script remains off | Works; extension background still controls traffic |
| Synthetic remote hostname through SOCKS | Fixture confirms proxy receipt | Fixture confirms proxy receipt | Fixture confirms proxy receipt |
| Same hostname, SOCKS unavailable | No fixture receipt in seven seconds | Same | Same |
| Inspector removed while POST held | Prototype cancels held request | **One POST resumes** | **One POST resumes** |

The adapter is a small mechanism reference. Its per-request coordination, bounded
body buffering and cancellation on disconnect are lab choices; cancellation is not
a claim about production's existing global 30-second debugger wait. The observed
unnamed submit-button body mutation remains in the baseline and is explicitly
asserted/logged as `BODY_FIDELITY=FAIL`; native engines must preserve exact bytes.
The dependency's embedded form recorder includes every `form.elements` entry.
This result is not a production fix or approval of the altered upload.

Gecko's extension proxy additionally bypassed literal localhost traffic, including
with the configured proxy unavailable. A separate negative test reproduces this.
Normal routing tests use reserved `lab.invalid`, which only the restricted fixture
SOCKS relay maps to its own HTTP listener. No real site is forwarded. Zero fixture
receipts do not establish absence of DNS, UDP or unrelated background traffic.

CDP disconnect is measured after explicit socket shutdown/close and confirmed
reader/writer exit. An earlier run which merely requested close showed zero receipts;
that result did **not** establish actual debugger detachment and is superseded.
Gecko uninstall removes its inspection **and proxy** hooks; the observed POST still
used its already selected synthetic proxy route. This does not establish protection
for subsequent traffic. Disconnect observations cover two seconds after removal,
not every controller failure mode or browser version.

## Complexity and UX

All three Activities share the same controls, pending-request selection and local
pages. Their basic stepping interaction is therefore similar. The native versions
avoid reconstructing the tested form body and retain the correct redirect document
identity. Pending rows and response-versus-request stages are explicit; response
DROP cannot undo an already-sent action. Detailed metadata scrolls within a compact
panel. This is a diagnostic interface, not a proposed production redesign or a
user preference study.

Approximate prototype source sizes (including comments/diagnostics, excluding shared
UI, fixture and tests): adapter 161 Java lines; CDP roughly 700 Java lines including
the custom Unix-socket/WebSocket transport; Gecko roughly 370 Java/JavaScript lines
plus its manifest. These are mechanism counts, not estimates of complete migration
cost. The adapter omits substantial production cookie/lifecycle code. CDP introduces
a provider/protocol compatibility responsibility; Gecko introduces engine packaging,
updates and extension lifecycle responsibilities.

The combined universal lab APK is about **503 MiB**, dominated by Gecko native
libraries for three ABIs: roughly 167 MiB arm64, 130 MiB armv7 and 185 MiB x86_64
inside this uncompressed-native-library APK. This is not a per-device download or
an isolated incremental release-size benchmark. ABI splits, shrinking and production
packaging were not measured. Startup speed, per-engine RAM and battery usage were
not benchmarked; all engines ran sequentially inside the same bounded test session.

## Validation

Reproduce with JDK 25 and `scripts/test-local.sh --viewer-lab`; use the workstation
GPU recipe in [local testing](../process/local-testing.md). The runner builds debug
and release, runs lint, then performs release instrumentation with unchanged 8 GiB
launch floor and 6 GiB cgroup cap. It stops its emulator and collects synthetic
logs/screenshots. No production suite or native Tor circuit is run by this mode.
The lab unit-test task is NO-SOURCE; there is no claim of JVM regression coverage.

Final executable snapshot: debug and release assembly passed; lint passed with zero
errors and 12 diagnostic/style warnings; **10 device tests passed, zero failed or
skipped**, including the explicitly negative comparison observations. Nineteen
screenshots were exported and the three checkpoint UIs were visually inspected.
The final run used 10,299 MiB available before emulator launch; cgroup peak
5,370,953,728 bytes, high-pressure events 1,651, max/OOM/OOM-kill events zero,
minimum observed host availability 6,871 MiB. The launch floor and caps were unchanged;
the owned emulator stopped. Fresh-context Astra/high review approved the bounded investigation; see the
[ticket](../plan/tickets/P-018-viewer-lab.md) for the reviewed packet and follow-up. Initial failed probes
were retained as evidence: socket setup order, body mutation, and screenshot export
loss on Gradle uninstall. The body mutation remains a negative comparison result;
the harness defects were corrected. Raw evidence is ignored under `.scratch`.

## Next decision

Keep both native options available for hands-on comparison. CDP is worth the next
bounded feasibility slice because it retains WebView and has a smaller integration
surface for existing WebView features; this is a recommendation, not an accepted
architecture. First define and implement loss-of-control cancellation, then test
conservative redirect-cookie policy without overriding native referrer semantics,
additional WebView providers, request bodies and lifecycle. Gecko remains a useful
alternative with supported extension hooks, particularly if CDP compatibility or
policy integration proves too fragile.

Before replacing production, independently verify real Tor startup/outage routing,
DNS/UDP/WebRTC and worker coverage, cookies/authentication, MHT import/export,
script-choice UX, frames, multipart/streamed uploads, cancellation and process death.
JavaScript-off POST bodies, real sites, TLS and long-lived requests were not tested
here. Back is only a short timing observation, Reload is available for manual use;
neither has a comprehensive history/replay check in this slice.

Ordinary `./gradlew projects` without the opt-in property passed and listed only
`:app`. Production application sources and manifest have no diff. Shell/JavaScript
syntax, local documentation links and whitespace checks passed.
