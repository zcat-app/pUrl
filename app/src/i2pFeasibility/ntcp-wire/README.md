# Maintained NTCP controlled runtime extension (not yet validated)

Causal plan before implementation: the existing local-startup cell deliberately disables NTCP and socket permission. Counter-only AF_UNIX tests therefore cannot execute the changed transport binding, accepted/outbound channels, pumper I/O or connection cleanup. Keep those completed suites unchanged. Add a focused fixture to the existing diagnostic source family, using two actual router processes because the maintained binding permits exactly one RouterContext per process.

Use private network ID3, fresh owned state, numeric-loopback addresses, no external interfaces/default network, no reseed/SNTP/UDP/UPnP, and independently counted loopback relays. Admit no production RUN. Exercise startup, each connection direction, real encrypted I2NP messages, queued traffic and disconnect. Then combine one counted local TLS exchange with the same target budget and continue real peer traffic through the unchanged256MiB ceiling. Preserve independent kernel/channel observations rather than treating router counters as independent evidence. Actual terminal owner must kill the private process without IPC/cleanup; a pre-mapped diagnostic receipt can identify the cause without adding a blocking terminal operation.

Diagnostic throughput may be higher to make the exact byte boundary finite. Such a run establishes only actual counter/retirement/burst behavior. It does not establish approved64KiB/s production-rate performance or the full production overshoot gate. Derive the diagnostic bound from actual peer count, bounded outstanding operations, measured socket buffers and independent relay counts; do not select an arbitrary passing tolerance. Existing6GiB build and8GiB runtime guards remain unchanged.

Implement in order: real single-peer engine helper; authenticated two-process fixture and independent relays; controlled owned TLS fixture; exact-method build/package selection; root schedules execution; inspect actual counts/retirement and seek fresh review. Never weaken admission to fit a failing fixture. This is a runtime test extension, not user-visible browsing or a new validation framework.


## Exact selection and current status

Written only; no compilation or runtime result exists yet. The existing
`scripts/test-i2p-feasibility.init.gradle` selects this branch only with both
`-PpurlI2pFeasibility=true -PpurlI2pNtcpWire=true`. Without the second property it
retains the original no-INTERNET manifest and original offline source roots.
Without that init script neither diagnostic is selected. Release sources are
unchanged. The additional counted TLS source is the exact existing staged file
SHA-256 `10202e89c8a20e560235b5bb9544ee89dcc552e607c5340b7fe5a37baa1ef35d`;
configuration refuses a missing/changed file or a conflicting adopted copy.
Maintained wire1 dependency verification remains enabled and unchanged.

Next bounded build selection, to be run by root inside the existing 6 GiB common-lock
compiler runner with normal restoration (not directly without the guard):

```
./gradlew --offline --no-daemon --max-workers=1 --init-script scripts/test-i2p-feasibility.init.gradle -PpurlI2pFeasibility=true -PpurlI2pNtcpWire=true :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

The instrumentation filter is exactly
`crypto.crab.app.purl.i2pfeasibility.I2pNtcpWireDeviceTest#realMaintainedNtcpAndCountedTlsCrossTheCombinedFence`.
Packaging/device execution still requires the unchanged 8 GiB runner admission and
actual detached API36/x86_64/4KiB emulator facts. No runtime launcher has been invoked.
No network-interface admission is relaxed to make a selected emulator pass.

## Bounded fixture corrections

Pinned original `InNetMessagePool` bytecode shows the default unhandled type branch
can stringify a DataMessage and emit a warning/stack trace. A diagnostic
HandlerJobBuilder now consumes only the exact-size message after actual parsing;
returning null marks it handled without an additional job, response, or retained
payload. This uses the public extension rather than replacing transport behavior.
Router logs use a pre-created 64 KiB / two-file rotation config, queue eight,
console eight, screen output off, and message history off. This is a diagnostic
workload sink, not application delivery or tunnel readiness evidence.

Counted TLS now registers an independent original-deadline process-retirement
watchdog before returning its fetch window. Only proved channel closure disarms it.
Replies require the actual same UID, epoch and established PID. Unclaimed services
retire after ten seconds. EOF is distinguished from generic pump I/O termination.

Independent relay totals are accompanied by exact sampled live socket/relay tuple
matching; a sampled bypass fails, never subtracts from accounting. This does not
prove that a transient unobserved connection never existed: handshake RouterInfo
exchange can advertise direct owned listener ports. The kernel-buffer interval
is therefore diagnostic evidence for the observed one-peer topology, not complete
all-flow or approved production overshoot proof. That production gate remains open.
