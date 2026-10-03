# P-007 Tor verification record

Status: investigation complete and independently approved; no browser-wide privacy claim.
Recorded 2026-10-03. Baseline application: P-006 (`ffd0c6f`).

## Environment and reproduction

Android API 36 x86_64 emulator; WebView 133.0.6943.137; emulator 37.2.12;
Gradle 9.8.0, AGP 9.4.1, JDK 25. One resource-limited session at a time,
using [the local runner](../process/local-testing.md). This is one provider/device
combination, not ARM, minimum-SDK or browser-wide compatibility coverage.

- `scripts/test-local.sh --tor-readiness`: actual native controller and SOCKS
  client, occupied default port, public bootstrap and fixed Tor Project diagnostic.
- `scripts/test-local.sh --tor-coverage`: local TLS destinations, recording SOCKS
  proxy and STUN collector; controlled controller state with real socket transport.
- Both profiles assemble the app/test APK, run JVM checks and lint before booting.
  They stop the owned emulator after success or failure.

The diagnostic response is consumed without logging its exit address or body.
Coverage logs contain fixed labels, Boolean flags and counters. Raw local build,
device and resource evidence stays ignored under `.scratch/`.

## Native readiness and controlled recovery

The probe starts the real production controller, forces SOCKS auto-port selection
by occupying 9050, and requires a circuit, discovered loopback endpoint and Tor-
recognized diagnostic request. It sends native `DisableNetwork=1`, observes gate
closure, restores `DisableNetwork=0`, requires explicit Retry, and makes a fresh
Tor-recognized request. Recreation and closing/reopening the viewer retain service
ownership. No browsing destination is loaded or replayed by this archive-entry probe.

| Native dependency | Initial readiness | Controlled recovery | Viewer lifecycle | Outcome |
| --- | --- | --- | --- | --- |
| 0.4.8.12 | READY at 12,684 ms; nondefault SOCKS port; diagnostic recognized Tor | Gate closed; explicit Retry recovered; fresh diagnostic recognized Tor | Recreation and reopen passed | 1/1 passed |
| 0.4.9.13 | READY at 15,615 ms; nondefault SOCKS port; diagnostic recognized Tor | Gate closed; explicit Retry recovered; fresh diagnostic recognized Tor | Recreation and reopen passed | 1/1 passed |

This control deliberately resets native circuit-established state. It does not
reproduce generic OS link loss. A circuit-established flag and SOCKS greeting are
not fresh end-to-end reachability proof for every subsequent destination. The older
reported control-socket refusal was not reproduced here; its cause remains unknown.
The separate P-006 disabled-network startup probes validate bounded failure, not
successful bootstrap or recovery.

## Browser observations

The baseline fixture completed 1/1 with all positive controls and no capacity or
outside-destination rejection. A passing investigation means observations completed;
it does **not** mean all tested traffic was private. Tor state is controlled in this
matrix; the selected OkHttp SOCKS transport and observed sockets are real.

| Mechanism | Tor on, JS on | Tor unavailable, JS on | Tor off, JS on |
| --- | --- | --- | --- |
| Initial document, CSS, script, image, same-origin frame | Proxied; script and frame execution confirmed | Not reloaded by this outage probe | Direct; execution confirmed |
| XHR POST | Proxied; exact synthetic body received | No destination request observed | Direct; body received |
| XHR followed redirect | Both hops proxied | Not measured | Both hops direct |
| Native WebSocket | Direct TCP attempt; TLS failed | Direct TCP attempt; TLS failed | Direct TCP attempt; TLS failed |
| WebRTC data-channel STUN | Direct UDP/STUN packet | Direct UDP/STUN packet | Direct UDP/STUN packet |
| Service-worker registration | Direct TCP attempt; TLS failed, no active worker | Direct TCP attempt; TLS failed, no active worker | Direct TCP attempt; TLS failed, no active worker |
| Retry then explicit Load page | Retry made no destination request; separate Load reached proxy | Recovery state controlled | Not applicable |

With JavaScript off, the document, CSS and frame used the selected direct/proxied
path; no image or script request was observed. The existing app disables automatic
images together with scripts. Script-only probes were not invoked in those cells.
This is not proof that every script-related or native feature is safely disabled.

The unavailable-Tor XHR received the app's synthetic failed response and fired its
load callback; no fixture HTTP request arrived. That callback is not evidence of
successful server delivery. Response/error semantics belong to the HTTP adapter work.

A reserved-domain positive control reached the SOCKS domain-address path with zero
OkHttp DNS callbacks. This establishes only that tested client's remote-DNS path.
Browser-wide DNS, speculative requests, Safe Browsing, successful worker fetches,
established WebSockets across outage, cross-origin frames and arbitrary POST bodies
remain unverified.

The local fixture maps SOCKS requests to a separate TLS listener and counts direct
TCP before TLS validation. Client-only trust allows intercepted OkHttp requests;
native WebView trust is unchanged. A direct TCP attempt can therefore be observed
without a successful TLS, WebSocket or service-worker exchange. Absent events in a
bounded observation window are unverified, not proof of blocking. Literal-address
browser fixtures do not establish browser-wide DNS privacy.

## Candidate controls

The extended investigation passed 1/1 and reproduced the baseline bypasses. It
then applied the following test-only controls after a loaded page recovered; these
are not startup-policy or established-connection tests.

| Test-only candidate | XHR body through existing inspector | Native WebSocket | WebRTC STUN | Worker registration |
| --- | --- | --- | --- | --- |
| Block WebView and worker network loads | Preserved through proxy | Direct TCP attempt remained | Direct UDP remained | No TCP observed; registration failed |
| Native SOCKS override, implicit loopback bypass removed | Preserved through proxy | Proxy TCP attempt, no direct TCP observed | Direct UDP remained | Proxy TCP attempt, no direct TCP observed |

Native TLS still rejected the fixture certificate; full WSS/worker functionality
remains unverified. Worker blocking was measured together with document blocking,
so this does not isolate which setting blocked the observed registration attempt.
The tests restore both block settings and wait for proxy cleanup before Tor-off
rows. They contain no production policy change. A supported SOCKS override is a
useful TCP candidate, but the observed UDP bypass prevents treating it as complete
Tor protection. Configuration races, unsupported providers, existing connections,
worker persistence and browser-wide DNS require separate enforcement tests.

Proxy installation and cleanup wait for completion callbacks. See the official [proxy configuration API](https://developer.android.com/reference/androidx/webkit/ProxyConfig.Builder)
and [proxy controller](https://developer.android.com/reference/androidx/webkit/ProxyController).

## Decisions and remaining checks

The native comparison supports retaining 0.4.9.13 for review. The measured native
bypasses remain production limitations; this investigation has not fixed them.
The user selected optional JavaScript in Tor mode with an explicit warning popup
recommending scripts off. Choosing scripts on must clearly disclose that some
connections can bypass Tor and show reduced protection. Extra Tor warnings apply
to Tor-selected browsing; ordinary browsing retains its existing controls.
This disclosure does not technically close the bypasses or establish anonymity
with scripts off. The bounded follow-up P-009 implements informed choice; native
TCP policy still needs lifecycle/worker/provider enforcement work before adoption.
Ordinary regression passed as recorded below. Fresh-context Astra/high review approved the candidate; see the ticket for its identity.
See [P-007](../plan/tickets/P-007-tor-traffic-coverage.md).


## Regression and local renderer limits

The final bounded full run passed 23/23 regular device tests (zero failures, errors
or skips), 21 JVM tests, debug assembly and lint with zero errors. Shellcheck and
nine runner tests passed, including rejection of failed XML despite Gradle success.
The three opt-in probes are excluded using their shared annotation; their separate
outcomes above are not counted in the regular suite.

Earlier runs remain part of the evidence: the first selected 23 passing regular
tests plus two skipped opt-in assumptions exported as failures. The runner filter
and XML outcome checks were corrected. Two subsequent runs selected the correct
23 tests but each failed the existing clipboard/editor focus assertion (22/23).
During the second, window snapshots showed a System UI not-responding dialog owning
focus. Assertions were preserved. This does not establish a graphics root cause.

The final run used the identical application/tests and a temporary runner copy
whose sole change was `-gpu auto` to `-gpu host`, with process-local NVIDIA settings:
`__NV_PRIME_RENDER_OFFLOAD=1`, `__GLX_VENDOR_LIBRARY_NAME=nvidia`, and
`__VK_LAYER_NV_optimus=NVIDIA_only`. A locally extracted official Ubuntu
mesa-utils-bin 9.0.0-2 supplied `glxinfo` in that process's PATH. Actual emulator
GLES and Vulkan selected NVIDIA RTX 4050. The default checked-in runner remains
`auto`; no global driver, environment, SDK or AVD setting changed.

Restoring `glxinfo` alone left auto on software rendering. A host trial without
aligned offload selected Intel GLES and NVIDIA Vulkan and crashed before boot;
the cause is unproven. Aligned NVIDIA smoke (1/1) and this full run passed.
These results support this local configuration, not general host stability or a
memory-saving claim. The full run peaked at 5,119,418,368 cgroup bytes, with zero
high/max/OOM events and minimum host available memory 7,466 MiB. The 8 GiB launch
floor, 6 GiB scope, CPU limit and cleanup remained active; the owned emulator stopped.

Ignored evidence preserves the exact temporary runner, its one-line diff, launch
command and XML under `.scratch/p007-full-nvidia-verified/`, and resource logs under
`.scratch/local-test-R29UHoCa/`. Reusable opt-in runner support is a separate P-010
follow-up. Renderer configuration does not alter the privacy findings above.
