# P-056 local integration — 2026-11-01

This record accompanies local integration of the approved default-browser change
on top of main `9735cf2f45bc0440465a4c1e2e2d9be9fc44f423`. It retains Clear and
Zorro, editor-first incoming links, explicit separate Browser actions, original
in-app opening commands, fixed per-visit routes and exact edited output.
C01 remains deferred. No network testing, push or release is performed.

## Accepted source and independent review

Fresh-context Astra (`gpt-6-astra`, high), run `/root/p056_astra_fix_review`,
returned **APPROVE** for the23-path snapshot
`42a1ccfecc65ae286329daa9c5768f72cbfbea8947b6d875fdb1714124d8b08d`.
The previous permission-eligibility finding was reproduced before fixing and
closed by source-matched host and API30/API36 native checks. No blocking finding
remains for the bounded offline scope. See the [ticket](../plan/tickets/P-056-default-browser.md)
and [offline evidence record](P-056-offline-verification.md).

All986 production files match the accepted
[source manifest](P-056/approved-production-source-hashes.json), without additions,
removals or changed contents relative to that approved source. Regression source
contents also match the reviewed snapshot. Only integration/completion records
and the generated topic board change after review. There is no new executable
conflict-resolution behavior and no SPEC amendment.

## Unfinished-work preservation

Before touching main,29 tracked/untracked unfinished files were snapshotted.
The only overlap is the planning README: the accepted board change is committed,
while the unrelated historical preamble remains unstaged. All28 other unrelated
files remain byte-identical, including scanner/recovery, viewer-lab, research
and sample-app work. Ignored work/evidence remain in place. The original P-056
checkpoint `0547aae62b6cdd09adc7e401e8d5a86712f768ac` and its preserved worktree
remain unchanged. The reviewed continuation worktree is also retained.

Machine-local recovery copies, before/after manifests and original command/log/XML
receipts are under `.scratch/p056-main-integration-20261101/`.

## Integration verification

The isolated canonical-repository integration worktree passed **48 focused host/
JVM methods,0 failures/errors/skips**: the29 P-056 methods plus6 appearance and13
URL-cleaning methods. Checks used JDK25, pinned local Go/NDK tools, cached offline
Robolectric dependencies, one Gradle worker and bounded JVM heaps. The wrapper ran
debug/unsigned-release/test APK assembly, test-source compilation and lint with
`-PpurlAppearanceHost=true`; ordinary `:app:lint` then passed separately. No network
or socket-fixture suite was selected. These are focused checks, not a full-suite
claim.

Both ordinary APKs retain normal identity/min30/target36 and the production browser
dispatcher. DEX/manifest inspection excludes443 diagnostic/test descriptors and
the offline fixture/alias identities. Ordinary lint has0 errors/1212 warnings.
All986 source hashes were rechecked after verification without drift.

The local-main fast-forward contains the same verified production/regression
source, checked independently against both commit contents and working files.
The main index is clean afterward; unrelated work remains unstaged. The planning
README's remaining diff contains only its original historical preamble. The
integration worktree's native/layout source identity preserves the applicability
of the accepted API30/API36 evidence; the tests above ran on the isolated exact
integration tree, not on unrelated unfinished sources.

Scoped API30/API36 evidence remains applicable through exact production-source
identity; no new phone/emulator, TalkBack or live-network run is claimed here.
The earlier API30 keyboard method passed but its runner's raw-font restoration
failure remains explicitly qualified. Recorded routing Intents are not live
viewer consent, Tor/I2P/network or all-browser compatibility proof.
