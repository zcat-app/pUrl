---
id: P-046
title: Prove an owned Java I2P router behind the viewer policy broker
status: in-progress
kind: investigation
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-1-routing-choice
  - ../../SPEC.md#b-2-no-direct-fallback-from-tor
  - ../../SPEC.md#b-3-viewer-controls
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#d-2-bookmark-editing
  - ../../SPEC.md#d-3-local-bookmark-export-and-import
design_refs:
  - ../../design/hidden-networks-and-archive-sharing.md
---

# P-046: Prove an owned Java I2P router behind the viewer policy broker

## Problem and evidence

The selected goal includes self-contained I2P eepsites: both standard b32 destinations
and readable `.i2p` names with explicit trusted mappings. Current pURL has embedded
Tor and a Direct/Tor viewer boolean; it has no I2P router, destination lookup or
naming trust owner. A readable name is a local mapping to an I2P Destination, not
an ordinary DNS record. A missing mapping or unavailable router must cause a visible
refusal. Copying, cleaning, saving or exporting a URL remains local and must not start
networking. This investigation does not approve the product contract or change SPEC.

2026-10-08 exact public-source/package inspection produced these facts:

- Java release `2.13.0` tag object `3dce17b4ff55f8d7674d25eb3c742b9c84e2581e`
  resolves to commit `9134f808337b401e8e53c73734c81fab04280c9d`. GitHub reports a
  valid tag signature; local signer-key authentication was not performed.
- Official downloads advertises Android `2.13.0`. Actual Android mirror HEAD
  `e73282fcdbccdebb5d0822f7a6e71da98a8e89fb` still declares Android `2.12.0`
  and router `2.12.0-1`. APK/source correspondence remains unresolved. Do not
  import that app as the 2.13 embedding baseline.
- Four actual Central jars were downloaded and inspected without execution.
  Their locally computed SHA-1 matches every Central descriptor. All manifests
  report `2.13.0-0`, the exact core commit above, and Java1.7 source/target.
  All class majors are 51 or 49. Android/API26 runtime compatibility is unproven.
- No license/copying/notice entry appears in those jar inventories. Their POM
  Public Domain label omits actual bundled licensed components. Full release
  license inventory, POMs, manifests, class lists and hashes are retained as
  ignored sanitized evidence in `.scratch/hidden-network-feasibility-2/`.

| Frozen module | Bytes | Local SHA-256 |
| --- | ---: | --- |
| `net.i2p:i2p:2.13.0` | 1305266 | `d76b3c4c4fa7043c2a3553ab3209954e63151dfd1a90f7c020fbc58b33c89896` |
| `net.i2p:router:2.13.0` | 2416314 | `703b1e0af5a7695a85558d19fe936958e0834c34912d5ea1786575d0209011f4` |
| `net.i2p.client:mstreaming:2.13.0` | 101119 | `367ed811081c3bbf574cafe245d94b1dc7bc7838c390934a2f9674651a611758` |
| `net.i2p.client:streaming:2.13.0` | 171744 | `59122ef6b81d77a36d2d94031803ef0a3877ada0e26655bd942c9e7c96883f77` |

Primary receipts: [exact release source](https://github.com/i2p/i2p.i2p/tree/9134f808337b401e8e53c73734c81fab04280c9d),
[Central router](https://repo.maven.apache.org/maven2/net/i2p/router/2.13.0/),
[core](https://repo.maven.apache.org/maven2/net/i2p/i2p/2.13.0/),
[ministreaming](https://repo.maven.apache.org/maven2/net/i2p/client/mstreaming/2.13.0/),
[streaming](https://repo.maven.apache.org/maven2/net/i2p/client/streaming/2.13.0/),
[Android HEAD properties](https://github.com/i2p/i2p.android.base/blob/e73282fcdbccdebb5d0822f7a6e71da98a8e89fb/gradle.properties),
[official download metadata](https://i2p.net/en/downloads/).

## Approach and boundaries

### Causal ownership and chosen seam

The host classifier must choose I2P before any ordinary resolver/dial, including
exported viewer entry, adapter redirects and native proxy upstream requests. Current
network interceptors act after connection acquisition; page callbacks cannot enforce
all native traffic. Reuse the policy SOCKS broker investigated for onion/native
routing and provide a direct Java streaming upstream leg. One app-owned router and
one client manager/session belong to a retained generation, not to a request or
Activity. A fixed viewer lease includes route kind, policy identity and generation;
retain it through renderer destruction and quarantine failed proxy clearing. A
router/session outage invalidates pending work without replay or Direct fallback.
Mixed onion/I2P/Direct route changes use explicit new-viewer/session transition,
not substitution of the current global proxy under a live renderer.

The candidate broker accepts only TCP domain CONNECT for admitted I2P hosts and
ports. It rejects BIND, UDP_ASSOCIATE, IP literals, clearnet and onion targets before
lookup; it has no outproxy plugin, SAM bridge or ordinary upstream socket leg.
HTTP adapter and page-native transport must both use this broker. It forwards opaque
streams, preserving HTTP bodies, Host and end-to-end TLS validation. Scope plaintext
HTTP policy to admitted I2P HTTP URLs; do not add a general cleartext or certificate
exception. Per-request redirect admission still preserves bounded retained-response
GET delivery, cookies/referrer rules, body capture and debugger controls.

[Exact socket factory](https://github.com/i2p/i2p.i2p/blob/9134f808337b401e8e53c73734c81fab04280c9d/apps/ministreaming/java/src/net/i2p/client/streaming/I2PSocketManagerFactory.java)
exposes `createDisconnectedManager(null, host, port, properties,
IncomingConnectionFilter.DENY)`. In router context, host/port are ignored and the
session connects in-JVM; the factory obtains global context and merges unspecified
System properties. The gate must prove initialization order rather than assume it.
Call `Router(Properties).setKillVMOnEnd(false)` before `runRouter()`, in a private
app process to contain upstream global timezone/System-property effects. Supply
owned base/config directories; set `i2cp.disableInterface=true` and keep the internal
client manager enabled. Verify no external I2CP listener. One off-UI owner calls
`session.connect()`; `isRunning()` alone is insufficient readiness evidence.
`session.lookupDest(name/hash,maxWait)` and `manager.connect(Destination,options)`
expose bounded destination lookup and connect/read/write timeouts plus destination
port. Manager destruction is an API, not measured retirement of blocked workers.

### Naming, artifacts and alternatives

The default `net.i2p.router.naming.BlockfileNamingService` is absent from these four
jars; exact NamingService catches absence and falls back to HostsTxtNamingService.
For the isolated gate explicitly configure `i2p.naming.impl` as
`net.i2p.client.naming.DummyNamingService` and keep an immutable test-owned
`readable.i2p → full public Destination` map at broker admission. Resolve standard
b32 destinations through the bounded session API. This proves both requested host
forms without silently trusting subscription lists. Product naming must later show
full mapping/fingerprint and provenance, accept explicit add/import, and reject or
explicitly confirm replacement; no automatic address-helper, jump or subscription
trust. Use a dedicated mapping store when needed, preserving bookmark schema1 and
its exact URL strings. Persistent naming atomicity is not proved by a mock map.

Stop the off-the-shelf I2PTunnel search at its material boundary:
`net.i2p:i2ptunnel:2.13.0` Central directory returned HTTP404. Android builds it from
source. Its exact SOCKS5 handler includes active outproxy and UDP paths; empty proxy
settings are not a structural refusal. Options are:

1. **Preferred bounded gate:** four pinned jars plus the app-owned broker's Java
   streaming leg and explicit mapping store; no external app, new crypto or SAM.
2. Build a narrowly selected exact I2PTunnel source subset behind the same broker,
   inventorying its extra packaging and GPL obligations; do this only if direct
   streaming's actual API fails and the root selects this alternative.
3. Report the precise unavailable package/API and stop I2P exposure. Do not port the
   whole upstream Android app or silently choose a router sidecar.

The router manifest references addressbook/Jetty, while its POM depends only on
core. The four modules contain router/streaming classes but are not a complete
router installation. The next gate must explicitly freeze minimal base assets,
reseed certificate trust, empty/disabled client-app configuration and optional
service startup. Stop at the first required missing Android/API/asset seam and
name its smallest alternative; do not grow this into a browser or external-app port.

### Android and license limits

Actual Android app/client build declares minSdk21 and Java8/desugaring. Its JNI tree
and native build support ARM32/ARM64 only; no x86/x86_64 accelerated binaries are
present. `NativeBigInteger` has Java fallback. Test the four modules with no bundled
jbigi first; all four pURL ABIs remain runtime targets, while pure-Java performance
is unknown. The native build selects static GMP6.2.1 and a 16KiB alignment flag;
no corresponding ELF alignment or actual source/license verdict was established.
Do not invent four-ABI acceleration or run the native build as this investigation.

| Actual candidate boundary | Upstream component inventory / retained limits |
| --- | --- |
| core i2p.jar | Public domain plus ElGamal/DSA, Cryptix, BSD, SNTP, HashCash/InstallCert notices; GNU PRNG/gettext/getopt LGPL2.1 classes actually present; Apache2 SipHash/hostname verifier; CC0 EdDSA; Noise; MiniDNS1.1.1 with offered license choices |
| router.jar | GPLv2 UPnP and CyberLink classes actually present; LGPL2.1 GeoIP1.3.1; Apache2 GeoIP2-java2.12.0/Maxmind-DB-Reader-java1.2.2/SparseArray; Noise; Bouncy Castle1.84 ML-KEM classes |
| mstreaming / streaming | BSD ministreaming; public-domain streaming upstream inventory; no packaged notices |
| optional addressbook | MIT-style addressbook notice plus BSD3-style BlockFile; not a generic GPL addressbook obligation |
| optional I2PTunnel | GPLv2-or-later exception only for proprietary Java implementations; it does not permit arbitrary app linking |
| optional jbigi/GMP | JNI public domain; freeze actual GMP6.2.1 source/license choice and static-link obligations if selected |

[Exact license inventory](https://github.com/i2p/i2p.i2p/blob/9134f808337b401e8e53c73734c81fab04280c9d/LICENSE.txt),
[I2PTunnel exception](https://github.com/i2p/i2p.i2p/blob/9134f808337b401e8e53c73734c81fab04280c9d/licenses/LICENSE-I2PTunnel.txt),
[Android native script](https://github.com/i2p/i2p.android.base/blob/e73282fcdbccdebb5d0822f7a6e71da98a8e89fb/lib/client/src/main/jniLibs/build.sh).
A private isolated prototype needs no automatic app-license/publication decision.
Before adopting or distributing bundled components, the owner must decide how to
meet actual retained notices and GPL/LGPL/source/relink obligations. Choosing direct
streaming removes I2PTunnel, not those router/core components. Do not assume the POM
label or Java-runtime exception resolves pURL licensing.

### Exact guarantee and resource choices

This gate targets admitted I2P destination dials from the adapter and native policy
proxy, plus separately observed special-host DNS hints. It does not prove all-process
network containment. [P-041](../../verification/P-041-tor-privacy-measurements.md)
measured system-resolver DNS hints with Tor ready/unavailable and scripts off, and
did not attribute Safe Browsing lookup transport. Broker admission does not contain
engine hints, UDP or system services. Positive-controlled special-suffix observations
must precede exposure; a leak/unsupported native proxy is a concrete failure report,
not an invisibly weakened guarantee. VPN containment remains an untested alternative
only if the exact selected target cannot otherwise be met; do not impose it globally
without that evidence.

Product decisions still needed after measurements: explicit naming trust UX;
router participation/bandwidth limits; metered-network consent; foreground-only
shutdown versus process-retained reuse versus foreground-service background mode;
Stop behavior and preservation of router identity/netdb. Compare options using
measured startup, steady/peak memory, CPU, network bytes and battery/thermal data.
No per-bookmark route schema is needed. A private-process probe initially uses
explicit Start/Stop and no automatic background restart; it does not preselect the
production lifecycle or imply that relaying peer traffic is free.

## Implementation and test plan

Only package inspection ran. The next executable gate requires the root's resource
slot, a chosen API26/current-provider device profile, and operator-owned synthetic
I2P server Destinations plus approved reseed/peer traffic. No hidden-site content,
user router state, credentials or production dependency changes are needed.

1. Preserve the pins and notices; freeze minimum assets and optional-app disabling
   against the same core commit. Build only an isolated diagnostic source set/app
   with these jars, private process and pure-Java crypto. No pURL preference/database
   dependency. Compile first; stop with exact missing API/asset if unsupported.
2. Instrument one generation's router, in-JVM session and broker owner. Establish
   bounded explicit readiness by an actual synthetic destination exchange, not only
   bootstrap percentage/isRunning. Initial diagnostic limits: one start worker,
   at most16 active broker connections, 16KiB relay buffers per direction, 30s
   destination/connect deadlines and a 10min total bootstrap deadline. These are
   proposed probe caps, not accepted product tuning. Cancellation retires work;
   stuck teardown blocks replacement startup and produces a stop report.
3. Prove named and standard b32 HTTP GET/POST exchange through both OkHttp adapter
   and a real native WebView form/WebSocket path. Record opaque body bytes, request
   identity, destination port and native proxy CONNECT hostname. Validate HTTPS
   with a diagnostic fixture CA/trust configuration and hostname match; invalid
   chain/hostname must fail. No production certificate exception follows from the
   diagnostic CA. Disable incoming application streams and verify no I2CP TCP port.
4. Exercise unknown/conflicting readable names, invalid b32, IP/SOCKS command/wrong
   route rejection, cross-route redirect/subresource refusal, DNS-resolution trap
   and unavailable router/session/broker. Prove zero ordinary resolver/dial for
   rejected adapter/broker targets, no outproxy and no automatic resend on Retry.
   Separately observe special-suffix static/dynamic DNS hints with a clearnet positive
   DNS control and ready/unavailable/scripts-off cases. Keep native negative controls
   capable of demonstrating direct bypass; absence of packets alone is not proof.
5. Exercise viewer destruction, route-generation invalidation, failed proxy clear,
   cancellation, process death and explicit restart. Prove no surviving old stream
   or stale worker starts a second router; process death terminates the private
   owner. Reopen/Retry requires an explicit new visit. Exercise archive snapshot
   online refusal, confirmed Links child with required I2P route, parent local-byte
   recovery, bookmark save/copy/export locality and unchanged URL/schema roundtrip.
6. After the first discriminator passes, measure cold/warm startup and bounded
   steady/stop windows under the resource-aware runner. Record RSS/PSS/heap peaks,
   worker count, CPU/time, received/sent/participating bytes and foreground/background
   transitions. Battery/thermal evidence requires a suitable real device; emulator
   CPU/RSS is not battery proof. Schedule four-ABI/API26/current-platform coverage
   one profile at a time, including an accelerated ARM alternative only if selected.
   Stop at a failed material seam; do not repeatedly widen implementation to chase
   a passing result. Root consolidates evidence and actual product choices before
   a concrete I2P SPEC amendment and independent implementation review.

## Acceptance

- [x] Freeze exact core/Maven identity, actual binary hashes/majors, Android mismatch,
  component license inventory and the absent I2PTunnel/naming boundaries.
- [x] Identify a bounded direct-streaming embedding seam with readable/b32 naming,
  fail-closed policy ownership and explicit alternatives.
- [ ] Compile and run the isolated candidate on API26; prove owned router/session,
  actual named/b32 adapter and native success, TLS preservation and no external app.
- [ ] Prove unavailable/refused paths, no direct special-host resolver/dial on the
  targeted seams, and positive-controlled special-host DNS-hint observations.
- [ ] Prove generation/Stop cleanup and existing form/redirect/archive/bookmark
  compatibility using synthetic data and actual user actions.
- [ ] Measure mobile resource/lifetime alternatives and record remaining four-ABI,
  battery, optional native licensing and provider limitations without broad claims.
- [ ] Record owner decisions needed for integration, exact approval unit and the
  required independent reviewer verdict before completion.

## Verification

Passed 2026-10-08: public HTTPS metadata/source retrieval and read-only Python ZIP,
class-header/hash inspection. Exact jar SHA-1/256, class-major counts, manifests and
entries are retained in the ignored receipt directory. No downloaded code executed.
No Gradle, emulator, router, SOCKS, network-enabled hidden-site visit or resource
measurement ran. No runtime acceptance checkbox is passed. Documentation links and
`git diff --check` are the proportional checks for this ticket update; execution
steps above are planned, not a verification report.

## Review and completion

In progress. The parent records the fresh proposal review separately; it does not
replace this gate or an Astra/high implementation review. Runtime evidence, minimum
asset closure, operator fixtures, resource slot and production naming/lifetime
choices remain outstanding. No production dependencies, SPEC, bookmarks or release
configuration changed. This ticket selects an investigation seam, not a distribution
license or an accepted I2P product capability.
