# P-053 published-client debugger and visible expiry reassessment

Status: **exact B-12 amendment approved by the user on2026-10-19 and applied**.
Exact reply: “Approve the proposed B-12 amendment”. Implementation and selected
API30/36 runtime checks now have scoped positive evidence in the P-053 worktree;
final ordinary verification passes; independent review and local integration remain.
This approval did not itself activate the debugger. The diagnosis/options below
record the2026-10-19 reassessment; use the ticket's current evidence map for status.
The user asked to step back from assuming a fork, then said expiration may be
acceptable if the user is warned and can see how much time remains. The subsequent explicit approval authorizes the exact replacement text below. Published OkHttp remains
the current dependency; no production source-client module has been added.

## Diagnosis and options

The viewer already has pre-send/response checkpoints and STEP/DROP/RUN. The
current I2P path explicitly disables them while B-12's additional resource and
worker-acknowledgement gates are unmet. RequestDebugger has tested admission-epoch
support, but that is not yet production I2P wiring. The private worker's original
NativeRouteBroker owns its connection idle/active clocks. Neither existing
controls nor changing those app-owned clocks intrinsically requires a client fork.

The source-client experiment addressed a different requirement: enforcement at
OkHttp's internal HTTP/2 queues. Its positive component tests remain useful. The
measured repeated-header retention is a library-level issue, not an I2P-exclusive
mechanism. Keeping published OkHttp does not solve that issue on any route.
A normal timeout is not an internal-buffer admission guarantee.

| Option | User behavior and cost | Contract consequence |
| --- | --- | --- |
| Published client, normal shared pool and running timers; live expiry display | Existing controls with ordinary connection reuse and both protocols; an inspected response can expire | Recommended simpler baseline. Replace exclusive/private ownership, acknowledged pause-clock exclusion and complete per-Call internal-resource admission promises as specified below |
| Published client plus pause-aware worker protocol | Could preserve longer inspection if exact binding and clock exclusions are actually proved through supported public APIs | Separate investigation; public callbacks alone do not prove the current strict worker/exchange ownership contract. Internal-buffer gate remains unresolved |
| Maintained source client and strict original B-12 | Allows controls at internal allocation owners; requires complete resource policy, actual worker binding, maintenance and runtime proof | Earlier implementation permission remains historical authority, not selection of this option over the user's reassessment. Trials do not establish full completion |

Recommend the first option. Keep stricter cross-route client buffering hardening
as a separately justified option. Do not replace it with a claim that timeouts or
sixteen logical requests establish a heap bound.

## Exactly what changes for the user

Preserve admission epochs, oldest-first STEP/DROP, RUN/debug-off release, future-
request enablement, no reload/replay, pre-send/response checkpoints, native-form
consent and pre-send-only handling, cancellation/route-loss/Stop, and ordinary
Direct/Tor behavior. Preserve all existing generation, network, byte/rate and
physical-connection limits. Retain the sixteen eligible logical-request ceiling.

Use the selected published client and ordinary shared connection pool for eligible
I2P requests. This allows normal reuse/multiplexing and avoids creating an exclusive
pool solely for inspection. It removes the promise of a private per-Call connection
and of proving every library-owned transport task retired before a logical handle
can be released. App-owned Calls, bodies, waits and cleanup still need explicit
ownership and actual disposal; shared client resources are not falsely refunded.

Inspection does not stop connection or session clocks. A response may become
unusable while the user inspects it; STEP can consequently report expiry/failure.
Actual underlying failure may cancel the held work with an explanation. Expiry
never automatically selects STEP/CONTINUE/RUN, sends a paused request, retries or
replays it. A UI timer alone is not a debugger decision. Pre-send inspection with
no opened connection has no invented connection-expiry countdown.

## Visible time remaining: evidence, not a promise

At pause entry, show the applicable current pURL limits and a live countdown to
the earliest one. For an active connection, use the original worker's actual
remaining inactivity and connection-active deadlines, plus the existing usable-
session/absolute-generation deadlines. Label the governing limit. Example:

> Connection may expire in 00:42 if no further traffic.
> I2P session ends in 12:07. The server or network can close sooner.

The current nominal connection limits remain sixty seconds without progress and
fifteen minutes of active connection lifetime. They are not fresh sixty-second/
fifteen-minute promises at pause entry: subtract all already elapsed time.
Shared HTTP/2 traffic may refresh the real idle deadline; update the display when
that occurs and explain why an idle countdown can increase. It never extends the
connection-active or generation walls. Do not freeze/reset a clock to simplify UI.

Before connection acquisition, show “Not connected” and current session time.
After positive connection release, do not keep displaying that old connection's
countdown. A missing/stale/ambiguous timer observation must say time unavailable;
it cannot display an invented countdown or claim a fresh full allowance. Require
valid applicable timer observations before offering an I2P response inspection
pause; inability to establish them refuses that affected response specifically.
Keep a visible warning from pause entry and emphasize the final fifteen seconds.
Use accessible text/symbols and all locales; announce threshold/state changes,
not speech every second. An expired response gets an explicit reason and no replay.

An actual deadline lookup must refer to the current original connection and
worker generation. The published public EventListener connectionAcquired/
connectionReleased callbacks and Connection.socket() offer a source-identified
observation lead, not an established runtime binding or pause authority. Reuse
original authenticated parent/worker IPC and accepted-socket incarnation; prove
lookup/currentness, reuse, redirects and shared HTTP/2 behavior. Observations
must not grant permission to alter clocks, hold a worker, refund resources or
continue work. A page URL/endpoint label alone cannot select a timer.

## Approved B-12 replacement text

Keep the existing request-admission/epoch paragraph. Replace the next four
paragraphs, beginning “Only debug-eligible intercepted I2P Calls use a private
connection pool” and ending immediately before “Reading a displayed static page”,
with the following approved text. The preceding Bounds paragraph’s obsolete
reference to excluded debugger-pause intervals is also aligned with the approved
running-clock behavior: “Connection-active lifetime is elapsed time since the
broker accepted the connection; debugger inspection does not stop this clock.”
This consistency correction introduces no behavior beyond the approved running
timers. No other SPEC content is changed by this amendment.

> Debug-eligible intercepted I2P requests use the selected published OkHttp client
> with its ordinary shared connection pool and HTTP/1.1 and HTTP/2 negotiation.
> Eligibility and continuation follow the preceding admission-epoch rules.
> Debugging grants no route, readiness, additional consent or fallback authority.
> Native form forwarding retains its explicit consent and pre-send checkpoints;
> it gains no invented intercepted response. Direct/Tor behavior is unchanged.
>
> Admit at most sixteen debug-eligible logical I2P request handles across the
> generation. Reserve before a held checkpoint or extra request-owned allocation.
> Include blocked and cleaning-up app-owned work; refuse at capacity without an
> unbounded queue. Retain each charge until its owned Calls, bodies, waits and
> required app-owned cleanup have actually disposed. Shared client/connection
> resources retain their original library ownership; releasing a logical handle
> does not claim their retirement. The unchanged sixteen physical connection
> slots, relay buffers, rate/byte and generation limits remain independent. This
> debugger uses ordinary published-client buffering and supplies no additional
> complete per-Call/aggregate internal-library or heap admission guarantee.
>
> Inspection leaves the original connection inactivity/active clocks and all
> session/generation/lifetime limits running. It requires no private per-Call pool,
> exclusive stream/exchange pause receipt or pause-clock exemption. Show a warning
> and live remaining time from actual current worker connection deadlines and
> existing session/generation deadlines, including time elapsed before the pause.
> Label the earliest applicable pURL limit. Explain that other traffic can refresh
> shared connection inactivity, and the server/network can close earlier. Before
> connection acquisition show Not connected with session time. Never substitute a
> nominal full timeout for an unknown/stale/ambiguous remaining interval. Require
> valid applicable observations before an I2P response inspection pause; otherwise
> refuse that response with the specific unavailable-time explanation. Emphasize
> the final fifteen seconds with accessible localized feedback.
>
> The debugger never sends/continues work merely because time elapsed. Actual
> transport failure/expiry or existing ownership/generation invalidation may
> cancel inspected work, with its visible reason. STEP after transport expiry may
> fail; it never reconnects or resends. STEP, DROP, RUN and debug off retain their
> explicit meanings, including that response-side DROP cannot undo an already-sent
> request. Preserve all Stop/network/foreground/parent-loss and full
> worker/native/proxy retirement barriers, with no automatic restart, route fallback,
> navigation/form replay or extension of existing generation walls.

## Implementation and acceptance plan

1. Wire existing admission identities through original ViewerRequestScope work,
   redirects and retained responses; bound eligible logical ownership across the
   generation and actual app-owned cancellation/body cleanup. Do not activate yet.
2. Add bounded read-only observations of original broker connection timers through
   existing worker IPC. Bind actual public client connection observations to the
   original accepted socket/generation. Stale/reused/retired identity never selects
   another connection. Keep timers, shared pool and published dependency unchanged.
3. Integrate warning/countdown and precise failure feedback in four locales. The
   UI thread never waits for a debugger decision or network/worker observation.
4. Prove original real I2P main/subresource and response controls, enable epochs,
   shared HTTP/2/reuse/redirects, zero-length/released connection, accurate elapsed-
   before-pause/idle-refresh/earliest-limit display, timer-unavailable refusal,
   expiry before STEP, prompt/STEP/DROP/RUN/debug-off, cancellation/loss/Stop,
   blocked cleanup/capacity and never automatic replay. Check API30/current cells
   and adjacent Direct/Tor behavior. No internal heap guarantee from those checks.
5. Preserve independent archive/labels/DNS/compatibility scope and mandatory final
   fresh-context Astra/high review. Neither this proposal nor a passing Library
   batch is full P-053 acceptance. Keep fork trial evidence for comparison.
