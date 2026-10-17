# User-requested Luna verification of reported fixes

- Run `/root/i2p_luna_fix_verification`, `gpt-6-luna`, high, fresh context.
- Explicit user request: ask Luna6/high to verify reported issues fixed after implementation.
- Exact delta from round3:690ded649c73804092e170468a81c4c1c816a5340d0882ce51405306c01dceaf.
- All126 frozen source hashes matched working files; read-only, no device operations.
- Verdict: **Both reported defects appear fixed at source level.** Runtime checks
  remain pending; this is not the required final fresh Astra approval.

First-use absent identity without consent now returns a specific refusal while
holding only local-read admission; releases it without preparation/reservation/RUN.
The private worker still enforces consent before creating its root. Existing
regression covers no authority changes, Direct/controlled-Tor native acquisition,
separately consented first use/retirement and unchecked saved-identity reuse. The
last137.353s pass belongs to prior round3 source; current-source rerun is required.

Concurrent Starts synchronously claim the controller's shared namingRead before
async identity I/O. That same claim spans identity success to beginNamingRead,
without an Activity callback/main-loop gap. Only the current winning Activity's
completion can begin preparation. The updated genuine two-display regression
uses bounded original-executor holds during both read windows, specific conflict,
retry/no Load/no preparation, then one active preparation/explicit join, followed
by existing lifecycle/Stop/data preservation. At Luna review it was running; no
runtime pass was claimed.

Lifecycle caveat: stopping the initiating Activity advances its serial, so the
completion cannot prepare a router, but the controller can still finish its
read-only naming observation before delivering that stale result. This can hold
local admission temporarily after the screen leaves. It creates no route or RUN;
Luna suggests a lifecycle/cancellation regression or explicitly accepting this
read-only behavior. No other blocking source finding was reported.


## Follow-up after actual checks completed

Same Luna6/high run independently verifies both preserved exact XMLs/result
manifests, main/test APKs, and all126 current/frozen source hashes:

- Shared owners PASS159.714s, one test/zero failure/error/skip;
  XML00e427d1e4c35a4f2317a290bb1ce85845df63630b33cda4852fe47762a784cd.
- First use PASS144.612s, one test/zero failure/error/skip;
  XML1de51936110ed1c744307d01d3072508897c160b100da9ba8bd3f60505d56427.
- Both main e6342e8dfe051aea8fe43a674bb4b8d4e7b7bca8fb6c64a1c0d482602d3e2a52,
  test d9f40f68d7eb14715c444856967f186495f266b23558bc52550493d2858aa4fb.

Updated conclusion: both exact functional checks PASS on matching current
source/artifact identities, supporting the source FIXED findings. The read-only
stop-between-phases caveat remains; these checks do not exercise that precise
lifecycle timing. No device operations/project changes by Luna. Final artifacts
and the separate required independent Astra review remain pending at this check.
