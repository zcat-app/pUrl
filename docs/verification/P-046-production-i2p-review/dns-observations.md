# Actual I2P DNS-hint observation (2026-10-17)

The ordinary pURL renderer produced system-resolver DNS questions with I2P
selected, including with JavaScript disabled. This is a measured limitation,
not DNS containment or an all-device/session result.

## Actual cell and controls

- API36, x86_64, 64-bit process, 4096-byte pages; Android System WebView
  `133.0.6943.137`. Main APK SHA256
  `ac63fc7f6fffca28edf93ef378ebbc88bf65a64540dbf4b50aed8711de16485c`.
- Exact `I2pDnsDeviceTest#realI2pHintsHaveDirectEngineAndResolverControls`
  PASS286.738s. Two real private-router generations, current matching I2P
  native/renderer leases, effective script settings, zero destination-adapter
  requests, identity preservation and original retirement are asserted.
- Owned resource-free HTML at the admitted b32 base creates three fresh hint
  names per cell. Direct controls use the actual Direct renderer/lease and a
  narrowly guarded synthetic test-client response, without destination I/O.
- `strace --seccomp-bpf` observes only `sendto` on this run's emulator descendants.
  A bounded pipe filter persists only complete successful explicit UDP53 A/AAAA
  questions for synthetic names. The actual Netsim slirp thread's Tgid, UID,
  start ticks, executable, private namespace and scope are independently recorded.
  The raw receipt field `pid` denotes strace's thread ID.

| Actual renderer | Hint creation | Ordinary name | Onion name | I2P name |
| --- | --- | --- | --- | --- |
| Direct, scripts off | Static markup | A + AAAA | A + AAAA | A + AAAA |
| Direct, scripts on | Dynamic DOM | A + AAAA | A + AAAA | A + AAAA |
| I2P, scripts off | Static markup | A + AAAA | A + AAAA | A + AAAA |
| I2P, scripts on | Dynamic DOM | A + AAAA | A + AAAA | A + AAAA |

Both bracketing resolver controls also produce A + AAAA. All28 sends have a
positive full-datagram syscall return. The common guest-wall/host-send offset
envelope is [-442.586,-340.334]ms; guest wall/elapsed drift is1ms. Every cell
question lies within its completed cell for the entire offset envelope.

Observer EOF is clean: zero faults/pending calls,18,960,091 input bytes below
the unchanged256MiB bound. This is not a resource/performance benchmark.

## Limits and evidence

Pre-Start unavailability and post-Stop renderer destruction are actually checked;
no fabricated hint document runs without an admitted renderer. This does not
measure guest UID attribution, `sendmsg`, connected UDP, TCP/encrypted DNS,
Safe Browsing service routing, all WebView paths or other providers/devices.
Native I2P HTTPS/WSS and adapter/form/redirect evidence is recorded separately.

Ignored evidence: `.scratch/i2p-production-integration-2026-10-16/dns-6/`.

- XML SHA256 `cb1179deb623ee4816484e63494ce201840027b31c9097d332215087d8b29c05`.
- Synthetic send receipts SHA256
  `e35f9efa6842109f87aada419745c3f2dd1365fc5142fe0e52ad0a0473fc6422`.
- `send-question-attribution.json`, observer health/process identity, original
  full logcat plus separately hashed synthetic-tag selection, pinned inputs,
  runner/build/resource logs and raw virtual-Ethernet capture are retained.
- Build/JVM/lint PASS37s; connected task PASS6m14s; runner exit0, emulator stopped,
  zero hard-limit/OOM events. Instrumentation success is distinct from the
  independently admitted DNS observation.

Earlier observations remain failed/inconclusive: default and legacy-option
virtual-Ethernet captures missed controls; unfiltered ptrace stalled boot; broad
network-send tracing exhausted its input bound. None is relabeled a success.

The localized notice now describes the measured DNS limitation and explicitly
leaves the current session untested. Other acceptance checks and fresh independent
review remain open; this record does not approve I2P enablement.
