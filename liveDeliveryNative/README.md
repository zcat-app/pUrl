# Ordinary live-delivery native dependency

This Android library source-builds pURL's pinned relay-only Magic Wormhole file-v1
transport, sealed Source reader handoff and original-owner Receive sink. The application
composes these through its private transfer service and owned storage/library under
P-051. The module alone grants no preview, Keep, export or scanner authority.
Scanning is optional/deferred; the app discloses Not scanned.

Use JDK25, Android SDK37.1, Go1.27.4 and Android NDK30.0.16248370. Configure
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

One cumulative128MiB working owner includes a64MiB Java metadata slice. Directional
relay limits derive only from its consumed original Send or Receive workspace,
retain small opposite-direction control limits and admit standard framing within the signed 32-bit file-size boundary.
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
and [licence notices](notices/). `source-origins.json` records the modified wormhole-william
commit and original/derived hashes. gospake2 permits MIT OR GPL3-or-later; both texts
and that statement remain. This inventory does not choose pURL's project license.

The production receiver calls `ReceiveOperation.ConnectBefore` with its original
Android elapsedRealtime cutoff. The existing native watch reads CLOCK_BOOTTIME
without foreign callbacks and rechecks within50ms of active CPU scheduling; device
suspend cannot restart the captured lifetime (five minutes for small/specialized
operations, up to two hours for large/general files). Clock failure refuses/cancels,
and native atomic Cancel preserves an already-retired successful local receipt.
Android sender/receiver inactivity, code-allocation and offer policy clocks also
use this local boot clock; both existing watches recheck within50ms of active CPU
scheduling. The generic `Connect` remains available to existing component consumers.

P-060 streams the original sealed source through a fixed32KiB collector buffer.
The app file limit is configurable (recommended128MiB, range1–2047MiB), distinct from16MiB archive/package admission.
The source EOF/digest/verified close precedes ACK consumption and sender success;
original storage/callback/route/process retirement remains required. The size guard
preserves 32-bit dependency fields; it is not a Magic Wormhole protocol maximum.

The P-060 publication path first verifies the complete original owned source in
at-most1MiB storage steps, including EOF, SHA-256 and physical read-handle close,
before native code creation or external destination creation. Its private Source
interface has one bounded Verify callback per step. The same allocation/action
then supplies authenticated32KiB chunks: a process-owned maximum2MiB chunk-hash
manifest rejects changed bytes before they cross the source reply/output boundary.
The manifest and two32KiB frames have a separate fixed storage-pool reservation;
no complete-file UI/native array or provider reopen is introduced. Final read,
output close and original actor/route/native retirement checks still apply.
