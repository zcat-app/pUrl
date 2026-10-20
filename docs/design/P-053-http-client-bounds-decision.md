# P-053 debugger transport bounds: source-patch feasibility decision

Status: **user approved the host-only bounds trial** (2026-10-18).
The explicit reply was “Approve host-only bounds trial”. This authorizes the
source-pinned host experiment below, preserving both protocols. It does not
authorize a shipping dependency/fork change or I2P debugger activation.

## Concrete blocker

The [exact pinned-client evidence](../verification/P-053-debugger-resource-gate.md)
shows that the ordinary Android OkHttp5.5.0 reader retains additional response
HEADERS blocks while one exclusive, zero-idle-pool Call is paused. A bounded DATA
window and sixteen handles do not bound that metadata queue. The inspected
supported Builder API has no receive-window/metadata/control-queue admission
configuration. An interceptor/callback runs after admission to those reader-owned
queues and cannot prove the required bound. B-12 explicitly requires a selected,
enforceable per-Call/aggregate policy before this path is activated.

No protocol restriction, whole-body drain, timeout-based SEND/RUN, shared pause
clock or uncharged replacement Call solves this requirement. Existing I2P
generation/controller/request/renderer/native-broker owners remain authoritative.

## Recommended bounded next discriminator

Run the approved **host-only source-patch feasibility trial** against the exact
ordinary5.5.0 source, retaining HTTP/1.1 and HTTP/2. This is not permission to ship
a maintained fork or activate I2P debugging. Keep all trial artifacts under ignored
scratch paths; introduce no alternate transport, browser, gateway or framework.

The retrieved official source JAR is439,663 bytes with SHA256
`a6f0fb39a3af37cc6ef02126466fd03c59437d75e2b175598d9b733c1e31afbf`.
Build from pinned source with a hash-verified tool/dependency closure. Missing
compiler tools may be fetched only from their official distribution/Maven source,
with finite size/time/hash checks; no generated binary enters Git. Inspect the
actual compiler/runtime/ABI requirements before selecting a production build plan.

First patch only the actual HTTP/2 admission owners, with explicit opt-in policy
and unchanged default behavior. The proposed discriminator uses fixed finite
values:16KiB stream receive window, at most8 retained response header blocks and
at most256KiB aggregate retained decoded header characters per stream; finite
control-task admission and disabled unsolicited push allocation for this private
Call policy. Exact header-object/HPACK/control-frame retention and queue cleanup
must be accounted separately; character count is not heap bytes. These are trial
values for proving enforcement, not an approved complete production allowance.

Re-use the existing bounded hostile-wire fixture with a fixed overflow input.
Require actual original stream/connection counters, deterministic local refusal
at the selected limit, cancellation/peer EOF, original reader/caller/task cleanup,
zero private-pool survivors, and preserved ordinary-client behavior. Add fixed
DATA/control-frame cases only when they discriminate a concrete missing owner;
no heap-exhaustion run, throughput/load campaign or unchanged repeated experiment.

An opt-in per-connection policy must be selected before connection/Call allocation
and must not silently affect Direct/Tor/ineligible I2P clients. It grants no pause
authority, socket identity, epoch, readiness or cleanup refund. A source patch
that cannot enforce the exact original resource owner is rejected.

## Gates before any production choice

Even successful component enforcement does not establish the full B-12 policy.
Connection-attempt limits, TLS/platform allocations, client/pool objects, all
remaining HTTP/2 queues, streamed/decompressed body retention, sixteen globally
charged handles and actual pending cleanup require a complete finite ledger and
evidence. Worker-minted generation/socket/exchange/pause acknowledgements and
exact clock exclusions remain separate obligations. Keep the product path
unavailable until these are met.

A production source-maintenance choice needs an explicit account of patch size,
offline reproducibility, upstream license/notices, security-update burden,
default-client equivalence, ABI/build compatibility and source-matched Android
runtime checks. Present that concrete choice before adding a shipping fork or
new contract. Final independent Astra/high review still covers the complete goal.

## Alternative

An upstream supported resource-control API would avoid maintaining a patch, but
none exists in the inspected pinned API. Keeping the dependency unchanged leaves
this specific prerequisite unresolved; the original task is not complete merely
because the existing unavailable state remains accurate. Replacing the whole
HTTP transport brings inspector/body/redirect/form/TLS and compatibility costs
and is not selected by this proposal.


## Approved trial outcome

The [exact host result](../verification/P-053-http-client-bounds-trial.md) records
eight passing fixed cases after meaningful owner/cleanup corrections. It includes
a separate HPACK256-field cap because byte-only decoding did not bound empty
field objects. The source-owner approach is viable for those mechanisms; no
shipping fork or complete B-12 allowance is approved by that result. Continue the
remaining ledger/ownership and concrete production-maintenance decision gates.


The approved trial also compiled the complete173-source Android/common baseline,
then the same complete source plus four-owner patch/selector, and passed all8
fixed cases against those source-built classes without published OkHttp class
substitutes. [Exact scope and receipts](../verification/P-053-http-client-bounds-trial.md#complete-pinned-androidcommon-source-compilation-and-regression)
retain optional-provider/expect-actual owners and the actual upstream dependency
BOM. This uses the pinned trial compiler2.4.20, not upstream2.2.21 Gradle/AAR build
reproduction; platform/resource packaging, Android TLS/ALPN and complete finite
ledger/worker ACK/production source-maintenance approval remain open.

## Proposed emulator-only Android TLS/ALPN bounds trial

**Status: user approved the emulator-only Android trial on2026-10-19.**
The explicit reply was “Approve emulator-only Android trial”. The earlier approval
covered host-only work; this reply authorizes the diagnostic Android scope below.
It selects no shipping fork, SPEC amendment or production I2P debugger activation.
The original request says: “Request approval before changing the contract or
introducing a new architecture.” This experiment would load the source-built
client into an excluded Android diagnostic APK, which is beyond the host trial.

### Concrete blocker and exact inputs

The approved host experiment passed all8 fixed cases against the complete pinned
Android/common source, but used SDK_INT0/no-op Log host stubs and plaintext JDK25
H1/H2. It cannot establish actual Android provider selection, certificate/hostname
validation, TLS/ALPN negotiation, Android packaging or original I2P composition.
Those gaps must be measured before considering this resource-control approach.

Reuse exact OkHttp5.5.0 source JAR439663bytes, SHA256
`a6f0fb39a3af37cc6ef02126466fd03c59437d75e2b175598d9b733c1e31afbf`;
complete173-source Android/common baseline and the existing four-owner patch plus
selector. Original final patches: `trial-corrected.patch` SHA256
`7c53f59e7055db968dcf29e3e2107964c1ecd37c0b86db695e033c047a28a142`,
`hpack-trial.patch` SHA256
`c8a7ab333179190fc04ceacc77b08e45c54f709deafab902532680e060f975e6`.
Their exact source/input/case receipts remain under ignored
`.scratch/p053-http-bounds-trial/`; accepted complete artifact manifest SHA256
`eb2f933552ac16ea3179d01cd3c28ea126d3f59f48bceefed19ac928d1360cbc`.
No unreviewed owner patch expansion is selected by this trial proposal.

### Selected experimental scope

1. Recompile the complete source against the actual Android SDK with the already
   pinned trial K2 compiler2.4.20 and exact dependency receipts. Never reuse the
   host-stub-compiled classes, package host Android stubs or force a non-Android
   platform. This is explicitly not reproduction of upstream's2.2.21 Gradle/AAR
   toolchain. Preserve the exact upstream runtime data/service resources and
   Apache2.0 license/notices; source/data inputs and generated outputs are hashed.
2. Use an explicit excluded diagnostic init/profile to substitute source-built
   classes for the published OkHttp classes only in its debug/test artifact.
   Verify actual DEX/classpath contains the selected complete implementation with
   no mixed published-class substitutes, and that it selects the actual Android
   provider/SDK. Ordinary dependency/catalog/production behavior remains unchanged.
   Missing or ambiguous packaging/resource/platform ownership stops the trial.
3. Select the existing opt-in private-Call limits before allocation/connection;
   keep ordinary/default clients unselected. Measure the same8 fixed cases:
   HPACK256fields,8retained header blocks,256KiB retained decoded characters,
   16KiB DATA window,16active+pending control tasks, unsolicited push refusal,
   unchanged default H2 and exact HTTP/1.1 body. These are component limits,
   not a complete heap allowance; no draining bodies or protocol removal.
4. Run first against owned bounded TLS H1/H2 fixtures with real Android trust/
   hostname checks and ALPN, including intended-CA success and wrong-host/untrusted
   refusal. Fixture CA/port admission is diagnostic-only and cannot enter an
   ordinary APK. If that gate passes, compose selected valid/rejected TLS cases
   with the existing original I2P controller/private worker/broker/adapter using
   the already-owned synthetic I2P TLS fixtures. Keep actual explicit Start/Load/
   Stop, current route, original clocks/wire budgets and all retirement barriers.
5. Use only the existing owned read-only API30/36 x86_64/4KiB cells, one heavy job,
  8GiB host launch admission and unchanged5-6GiB/512MiB/CPU300% caps. No phone,
   root/sudo, PrivateDNS/global VPN setting change, forced renderer, wipe, benchmark,
   throughput/heap-exhaustion campaign, automatic retry/replay or unchanged rerun.
   Preserve all identity/names on failure. Require actual peer EOF, caller/reader/
   control-task/endpoint retirement and private-pool zero, not cancel/evict flags.
6. Preserve exact failed/positive source/artifact/runtime evidence, then clean and
   rebuild ordinary JVM/debug/test/lint and inspect actual DEX/manifest/resource
   exclusion. Unsupported public APIs or uncontrolled original resources stop;
   do not silently replace a provider, change trust or add another transport.

### What approval would and would not decide

Approval would authorize this emulator-only diagnostic source-substitution and
TLS/ALPN/I2P composition experiment. It would not approve a production fork,
maintenance strategy, new B-12 allowance, debugger activation or SPEC amendment.
The complete finite ledger (including transients/TLS/attempts/redirect history/
body/inspector/client/pool/global16handles), exact worker-minted socket/exchange/
pause ACK and clock exclusions, blocked cleanup/adverse cases, adjacent Direct/
Tor/Library/Wormhole behavior, production source-maintenance/license/update choice
and final fresh Astra/high acceptance still remain mandatory.


## Production implementation approval (2026-10-19)

The user explicitly approved “Approve source-client and worker implementation”.
The [approved production direction](P-053-production-client-worker.md) authorizes
the pinned source-built client and original worker/broker protocol changes. Earlier
trial-only boundaries above describe those historical approvals; they no longer
mean production implementation permission is pending. Full finite resource policy,
actual composed checks and final independent review still gate debugger activation.
No VPN, SPEC amendment or phone work is included.


## Subsequent approved published-client reassessment (2026-10-19)

The user subsequently requested stepping back from assuming a fork and explicitly
approved “Approve the proposed B-12 amendment”. The
[approved exact replacement](P-053-published-client-debugger-reassessment.md) is
applied to SPEC: normal shared client/pool, original running transport clocks,
actual remaining-time display and specific expiry feedback, preserved control/
epoch/limit/lifetime/no-replay behavior. The additional private-pool, exclusive
pause receipt, pause-clock exclusion and complete internal-library resource
admission promises are removed explicitly, not declared solved by timeouts.
Keep source patches and evidence as a justified future option; implement no
production fork from the earlier permission. No DNS/SPEC B-13/phone change follows.
