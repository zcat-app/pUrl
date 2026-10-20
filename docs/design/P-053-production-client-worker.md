# P-053 production client and worker ownership decision

Status: **production implementation approved by the user on2026-10-19**.
Exact reply: “Approve source-client and worker implementation”.
**Current direction:** the user subsequently requested stepping back from assuming
the fork, then explicitly approved the replacement B-12 published-client contract.
Preserve this earlier approved option without implementing it; follow the
[approved published-client amendment](P-053-published-client-debugger-reassessment.md).
No production source-client module has been added.

Activation remains gated by the complete finite resource policy, actual composed
runtime evidence and final independent review. No VPN/SPEC/phone approval is included.
The host and emulator-only trial approvals remain diagnostic scope. This proposal
changes no SPEC and grants no production debugger activation before B-12's gates.

## Approved implementation choice

Maintain a source-built copy of the current OkHttp5.5.0 dependency with
explicit private-Call bounds/ownership hooks, and extend the existing I2P worker
and broker with bounded, one-use private connection grants and worker pause receipts.
Keep Direct/Tor and ineligible I2P on the default policy. Keep I2P debugging visibly
unavailable until its complete finite resource policy and actual ownership checks
are proved and the independent final review accepts the full feature.

This is a source-maintenance and worker-protocol choice. It adds responsibility for
reviewing/rebasing our changes on security updates; it is beyond substituting a
client only in a disposable emulator APK.

## Evidence and unresolved gate

The stock client's live HTTP/2 queues lack the required supported public controls.
The complete pinned173-source baseline/174-source trial compiles to405 classes.
The prototype patches contain98 added/8 removed lines across four original owners,
plus a diagnostic selector. They enforce the named HPACK/header/DATA/control/push
limits and preserve default H2/H1 in the fixed host cases. All10 TLS/ALPN/bounds/
trust/hostname cases pass on each owned API30/36 cell. This does not establish the
complete per-Call memory policy. Composed I2P TLS remains unverified: guest health
refused API36; the pinned host seed returned503 on API30 before instrumentation.
No alternate seed/operator/trust or unchanged automatic rerun is selected.

Trial16KiB DATA/8blocks/256KiB characters/256fields/16tasks are component limits,
not an approved whole-Call heap number. TLS/provider/transients, request-inspector
copies, attempts, redirect history, streaming/decompression, client/pool objects
and blocked cleanup still require a complete finite admission ledger before any
production activation. Additional original-owner enforcement may be necessary;
unsupported provider/resources must refuse specifically rather than invent a cap.

## Concrete implementation boundaries

1. One ordinary source-built dependency supplies a coherent client class set.
   Pin exact upstream source/tool/dependency/resource hashes in the version catalog
   and verification inputs. Preserve original runtime data, manifest/startup rules,
   licenses and applicable third-party notices. Build offline with the already
   demonstrated compiler/tool closure; commit source/patches/notices, no generated
   JAR/AAR/native binary, host path or synthetic CA. The demonstrated CLI compiler
   is2.4.20, not an upstream2.2.21 Gradle/AAR build reproduction.
2. Replace the prototype ThreadLocal selector with explicit immutable original-Call
   policy ownership before private client/pool/Call allocation. Derived clients in
   the existing redirect adapter retain that owner; a second Call or clone cannot
   share its pool or allowance. Unselected clients keep default behavior, normal
   Android TLS/trust/hostname checks and both protocols. Bound actual original
   reader/decoder/queue owners; callbacks/polling cannot stand in for admission.
3. Reuse the original authenticated parent/worker generation and broker. A private
   connection attempt gets a one-use worker grant/listener before connection. It
   binds the actual source-owned connection/exchange to the worker's original
   accepted socket/stream incarnation. Listener address or URL alone is no proof.
   Ordinary/native traffic keeps its existing endpoint. Private reservations share
   the original16 physical slots; they do not create another16-slot broker. At most
   16 private listeners plus the ordinary listener, with one bounded accept owner;
   choose/prove its exact event/descriptor retirement before refund. No custom TLS
   provider, SocketFactory, remote transport, hidden FD API or global authenticator.
4. The existing worker mints a finite acknowledgement for the current generation,
   actual socket incarnation, current source-owned final exchange and unique pause.
   It validates original binding and exclusive ownership; stale/duplicate/late/
   conflicting/retired identity refuses the affected response. A positive original
   connection/exchange release may establish detachment; content length or callback
   labels cannot. Native forms retain only their actual pre-send checkpoints.
5. Reserve at most16 eligible handles globally before private allocation/checkpoints.
   Include blocked and cleaning-up work. STEP/RUN/debug-off release exact claims;
   DROP/Stop/loss cancel them. Refund only after actual body/Call/reader/task/socket/
   listener ownership retirement. Never-by-time, no replay/fallback/protocol removal,
   existing rate/byte/session/generation walls and foreground/network admission hold.
   The worker excludes only its acknowledged intervals from that exact connection's
   idle/active clocks; real I/O times stay real, and unrelated streams get no relief.

## Validation and stopping conditions

Complete the finite ledger before activating the dependent path. Check real control
flow for epochs, main/subresource/redirect/response, exact private pool ownership,
capacity, stale/revoked pause races, clock intersections, Stop and blocked cleanup.
Prove source-default Direct/Tor behavior and adjacent archive/Library/Wormhole flows.
Require actual API30/36 TLS/I2P composition and ownership retirement, preserving
identity/names. Reuse valid evidence; no benchmark, protocol removal, whole-body
drain, provider/seed substitution, phone, VPN, minSdk increase or SPEC edit is
included. A concrete unsupported owner or architecture expansion returns for a
separate decision; no successful component test becomes a completed B-12 claim.

The mandatory independent fresh-context Astra/high review still covers all five
P-053 areas. No local integration/push or production enablement follows merely from
this design approval. DNS's unresolved production architecture is a separate gate.

## Alternatives

Keeping the published dependency leaves the measured reader-queue prerequisite
unresolved in its inspected public API. An upstream supported bounds/ownership API
could remove the maintenance burden if it becomes available. Replacing the HTTP
transport or browser adds broader body/form/archive/compatibility changes and is
not proposed. This choice preserves the original owners while allowing the missing
controls at their actual source, with honest refusal where proof remains absent.
