# Ordinary live-delivery native dependency

This Android library source-builds pURL's pinned relay-only Magic Wormhole file-v1
transport, immutable Source handoff and original-owner Receive sink. The application
composes these through its private transfer service and owned storage/library under
P-051. The module alone grants no preview, Keep, export or scanner authority.
Scanning is optional/deferred; the app discloses Not scanned.

Use JDK25, Android SDK37.1, Go1.26.9 and Android NDK29.0.14206865. Configure
`purlGoPath` as the local Go SDK root in untracked Gradle configuration;
`purlNdkPath` can select an existing NDK. No machine paths, SDKs, caches, generated
bindings or binaries are committed. Generation is offline, selects only vendored
sources, refuses toolchain downloads and fixes Go to one compiler worker/two threads.
Run builds through the repository resource controls.

`generatePurlNative` produces arm64-v8a, armeabi-v7a, x86_64 and x86 libraries at
native API26 with16KiB ELF LOAD alignment. Debug/release assembly depends on this
task. Linux and macOS hosts are supported; other hosts refuse. Cross-builds do not
establish runtime support on every ABI/API/page-size combination.

Source and origin manifests pin the selected package/platform/header/assembly/tool
leaves. `-mod=vendor` selects the complete local core mirror; validation refuses
missing, extra or differing build/license leaves. The pinned ordinary generator
produces27 raw files/14 public Java types. The private GetByteArrayRegion/Send/Receive
bridge transforms only the three selected Go/C/header implementation leaves. The
public legacy Start boundary stays closed; package-private application factories
consume the original registered workspace claims. No probe tags, synthetic
certificates/keys, test servers or downloaded binary enter the linked library.

One cumulative2MiB working owner includes a1MiB Java metadata slice. Directional
relay limits derive only from its consumed original Send or Receive workspace,
retain small opposite-direction control limits and admit standard16MiB framing.
No caller boolean or peer hint grants another destination, direction, claim, retry
or fallback. Original generation, system-trusted mailbox TLS, exact Direct/Tor route,
sole bounded file offer, ordered authenticated records, exact length/SHA and file-v1
ACK remain separate from actual local storage/process retirement.

The app authenticates the filtered original transfer process, waits for its actual
native/Binder/kernel retirement and passes only the exact closed physical receipt
to P-048 validation. Native success is not a saved-library or external-save receipt.
Unknown helper/descriptor/actor retirement remains charged and refuses replacement.
See `docs/plan/tickets/P-051-live-transfer-feasibility.md` and `docs/ARCHITECTURE.md`
for actual validation/review scope and platform limitations.

Upstream licenses, patents, copyright and dual-license attribution remain in source
and packaged notices. `source-origins.json` records the modified wormhole-william
commit and original/derived hashes. gospake2 permits MIT OR GPL3-or-later; both texts
and that statement remain. This inventory does not choose pURL's project license.

The production receiver calls `ReceiveOperation.ConnectBefore` with its original
Android elapsedRealtime cutoff. The existing native watch reads CLOCK_BOOTTIME
without foreign callbacks and rechecks within50ms of active CPU scheduling; device
suspend cannot restart the five-minute lifetime. Clock failure refuses/cancels,
and native atomic Cancel preserves an already-retired successful local receipt.
Android sender/receiver inactivity, code-allocation and offer policy clocks also
use this local boot clock; both existing watches recheck within50ms of active CPU
scheduling. The generic `Connect` remains available to existing component consumers.
