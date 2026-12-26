# P-046 first offline cell

Opt-in offline diagnostic, prepared2026-10-08. Actual build/runtime outcomes and
remaining gates are recorded in P-046 (local `../../../docs/plan/tickets/P-046-embedded-i2p-feasibility.md`).
Ignored `.scratch/P-046-runtime-1/source-and-jar-receipts.json` records the source
packet and four binary receipts. Jar inventories were read as ZIP/class bytes;
javap was used only for public API signatures. No public bootstrap or hidden-site
access is part of this cell.

The root's guarded runner command is `scripts/test-local.sh --i2p-feasibility` with
`PURL_I2P_EXPECTED_SDK` set to the actual selected guest SDK (minimum 26). It must use
the init script/property in build and connected phases, exact method
`crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest#pinnedClassesCryptoAndInternalManagerRemainOffline`,
and arguments `purlI2pFeasibility=true`, `purlI2pExpectedSdk=<actual SDK>`.
Target is `crypto.crab.app.purl.i2pfeasibility`, child process `:i2pOfflineProbe`,
tag `PurlI2pProbe`. Plain Application/removed INTERNET/package and actual SDK/x86_64
are assertions, not assumptions. Root also checks actual merged manifest before
device execution and ordinary APK/source exclusion afterward.
After opt-in testing, run ordinary `:app:clean` before assembling target/test APKs;
the incremental test DEX can retain probe classes from the prior source set. Check
actual clean APKs, not only configured source directories, for exclusion.

The fixed 327-byte router config plus empty hosts/clients files are sufficient only
for the dummy context cell. Real startup, reseed trust, public bootstrap, named/b32
destination connect, native proxy, TLS, 4-ABI, resource/lifetime and privacy acceptance
remain unproved. The cell uses real Java Ed25519, a real in-JVM client-facade
GetDate/SetDate exchange and disconnected streaming-manager construction/destruction.
It never calls runRouter, session.connect, lookupDest, ping or a destination connect.

An explicit service start precedes one RUN. A separate 10s admission watchdog bounds
the unowned pre-RUN gap; a separate 30s RUN watchdog and Binder owner loss force
diagnostic process retirement. Bind flags0 prevent auto-create/rebind. Duplicate RUN
is processed before querying the actual Router-construction count. Test requires
result, Binder death and child PID disappearance; only then removes generated epoch
files. If no result reveals a PID, the root's isolated-package force-stop/clear cleanup
must handle leftover synthetic state. This is not measured graceful product Stop or
an actual parent-process-death experiment.

## Prepared local connected-startup gate

The separate explicit service command `RUN_LOCAL_STARTUP` selects
`I2pLocalStartupProbe`; it does not replace or rerun the completed offline cell.
The selected device method is
`crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest#realRouterLocalDestinationsExchangeWithoutNetwork`.
It additionally requires `purlI2pLocalStartup=true`; the root's guarded runner profile
is `scripts/test-local.sh --i2p-local-startup` with the same required expected SDK.
Source preparation alone is not compilation or runtime evidence. Stop at the first
unsupported class/API/asset or failed frozen control; do not enable sockets,
add optional modules, substitute versions or increase the limits to force a pass.

`assets/i2p-local-startup/` freezes empty hosts/client-app installation files,
router.config and separate session.properties. Only the three installation files
are staged to a fresh owned no-backup epoch. Real `Router.runRouter()` owns initAll
and client startup. The probe requires actual real netdb/peer/tunnel/comm/client
components, a valid generated router identity, connected distinct local Destinations,
actual zero-hop pools/LeaseSets and one exact binary duplex stream with I2P ports.
The fixture accepts only its owned client Destination; the client denies incoming
streams. No native TCP server, proxy, lookup or browser is involved. New socket
descriptors relative to the private process's pre-router `/proc/self/fd` inventory,
transport addresses, foreign netdb peers or active connections cause failure.

Both target and service assert no INTERNET/plain Application before local helper
execution. Real socket transports, UPnP, public reseeding, SNTP and GeoIP lookups are
disabled; client-only LeaseSets and private network ID3 remain fixture controls.
The Android-only missing DomainClientListenerRunner warning is already understood;
the optional module is not added and external TCP/SSL I2CP remains disabled.
No reseed trust, peer records, console/addressbook/I2PTunnel/SAM assets or JNI are
needed for this local path. It is neither anonymous routing nor peer readiness.

Local RUN has its own independent absolute120s watchdog, startup60s, each
manager/session15s, exchange10s and cleanup10s phase deadlines. Moving to a later
phase checks the previous deadline; phase work cannot extend the absolute deadline.
Deadlines and unexpected session disconnection terminate the private process,
without waiting for a blocked worker or Binder/service cleanup. The one admission
flag spans both commands, so no replacement is possible. Original RUN retains30s.
The parent observes the actual admitted PID before waiting, requires an exact
result, duplicate-command construction count1, Binder death and PID absence before
deleting only its epoch. Blocked cleanup is bounded forced retirement, not a
production graceful Stop measurement; raw SDK/x86_64/64-bit/4KiB admission is required.
Public networking, two-router transport, naming/b32 resolution, native routing/TLS,
privacy/resource tuning and product lifecycle remain separate unproved gates.

## Portable jar retrieval (commands to run only with an approved execution slot)

The init script never downloads or substitutes artifacts. On a fresh checkout, use
the public Central URLs below; download into a temporary file, verify the table's
SHA-256, then move to `.scratch/hidden-network-feasibility-2/<artifact>-2.13.0.jar`.
Example (from repo root):

```bash
mkdir -p .scratch/hidden-network-feasibility-2
curl --fail --location --max-time 60 \
  https://repo.maven.apache.org/maven2/net/i2p/i2p/2.13.0/i2p-2.13.0.jar \
  -o .scratch/hidden-network-feasibility-2/i2p-2.13.0.jar.tmp
sha256sum .scratch/hidden-network-feasibility-2/i2p-2.13.0.jar.tmp
# Require the exact digest below before moving this temporary file to its final name.
```

| Artifact | Public URL | SHA-256 |
| --- | --- | --- |
| i2p | https://repo.maven.apache.org/maven2/net/i2p/i2p/2.13.0/i2p-2.13.0.jar | d76b3c4c4fa7043c2a3553ab3209954e63151dfd1a90f7c020fbc58b33c89896 |
| router | https://repo.maven.apache.org/maven2/net/i2p/router/2.13.0/router-2.13.0.jar | 703b1e0af5a7695a85558d19fe936958e0834c34912d5ea1786575d0209011f4 |
| mstreaming | https://repo.maven.apache.org/maven2/net/i2p/client/mstreaming/2.13.0/mstreaming-2.13.0.jar | 367ed811081c3bbf574cafe245d94b1dc7bc7838c390934a2f9674651a611758 |
| streaming | https://repo.maven.apache.org/maven2/net/i2p/client/streaming/2.13.0/streaming-2.13.0.jar | 59122ef6b81d77a36d2d94031803ef0a3877ada0e26655bd942c9e7c96883f77 |

If class/API/asset compilation or runtime fails, preserve the first exact stage and
exception classes and stop. Small alternatives require a new decision: a narrowly
identified Android compatibility adapter/source subset against this pin, or a
separately frozen upstream Android-compatible module version with the 2.13/2.12
metadata discrepancy retained. Do not automatically grant INTERNET, add a listener,
port the upstream app, bootstrap, switch versions or claim real-router readiness.


The diagnostic router jar includes its pinned Bouncy Castle subset. The init script
excludes P-049's extra full bcprov1.87 from debug classpaths only, preventing duplicate
classes without rewriting any pinned jar. Diagnostic checksum calls consequently
use the router's bundled digest; ordinary/release use their production1.87 module.
Production I2P/onion dependency coexistence remains unverified, not solved here.
