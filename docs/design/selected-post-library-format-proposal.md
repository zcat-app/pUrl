# Concrete version1 framing and ownership design

2026-10-08. Proposed implementation details supporting candidate-amendment.md;
not accepted SPEC or working implementation. No archive, raster or received content
was read. All sizes below count bytes; MiB means1024×1024. Pixel caps use mathematical
integer counts and overflow-checked64-bit products/sums before any allocation.

## Selected-post format

All integer fields are unsigned big-endian. A reader never allocates from an
unchecked length; total stream bytes are capped during staging before parsing.

| Order | Field | Value/bound |
| --- | --- | --- |
| 1 | 8-byte magic | ASCII `PURLPOST` |
| 2 | u16 version | 1 |
| 3 | u16 reserved | 0 |
| 4 | u16 recordCount | 1..64 |
| 5 | u16 reserved | 0 |
| 6 | u32 sourceLength + bytes | strict UTF-8,0..2048; empty means absent; nonempty absolute HTTP(S), valid nonempty host, no userinfo/whitespace/control bytes |
| 7 | u32 authorLength + bytes | strict UTF-8,0..1024; empty means absent |
| 8 | u32 dateLength + bytes | strict UTF-8,0..128; empty means absent |
| 9 | recordCount records | u8 type, u8 reserved0, u16 reserved0, u32 payloadLength, payload |
| 10 | end of stream | no trailing bytes |

Type1 payload is strict UTF-8 text,1..32768 bytes. All text records combined
<=262144bytes. Type2 payload is u32width,u32height, followed by the complete
canonical PNG (no separate pngLength; payloadLength−8 gives it). At most8 type2
records; PNG bytes<=4194304 each, width/height1..4096, width×height<=4000000,
sum of image pixels<=16000000. Entire package<=16777216 including framing.
At least one record has actual content; metadata alone is not a post. Unknown
version/type/reserved bit, unsigned arithmetic overflow, zero text payload,
non-minimal/invalid UTF-8, truncated fields, mismatched PNG dimensions, invalid CRC,
invalid PNG ordering/length or trailing data rejects the complete package.

Receiver predicate for every text/metadata string: reject malformed/non-minimal
UTF-8, NUL, any Unicode Cc character other than LF/TAB, and separately any character
in U+202A..U+202E or U+2066..U+2069. CR is forbidden, not an exception; the bidi
ranges are forbidden independently of Unicode category. Preserve received bytes
unmodified and reject the whole package on violation. LF/TAB and literal ASCII
backslash-u escape text remain allowed within other field rules. Nonempty source
must additionally parse locally as an absolute HTTP(S) URL with a syntactically
valid nonempty host, no raw userinfo (even empty/percent-encoded credential forms),
no whitespace/control characters and a valid port if supplied. No DNS or route
admission/navigation is performed for this inert metadata.

Sender-only normalization: convert CRLF/CR to LF and render the listed bidi controls
as literal backslash-u escapes before encoding, with changed-text feedback and
final review. Other valid Unicode is preserved; byte limits cannot split code points.
Sender output must satisfy the receiver predicate; no silent receiver repair or
hidden metadata. UI chrome is outside the untrusted-content view,
with accessible field/record labels; none of the content is linkified.

Canonical PNG:8-byte standard signature; one IHDR first (length13; bitDepth8;
colorType2 or6; compression/filter0; interlace0); one or more contiguous IDAT chunks;
IEND last (length0); every CRC checked; no other chunks. Re-encoding may emit
ancillary chunks; a bounded envelope pass removes these from the fresh output,
never from the original compressed input. Header/pixel decode still must succeed
and meet limits. Encoded byte/pixel limits are not a guarantee against decoder flaws
or native hangs. Use platform decode and fresh sRGB ARGB raster, then PNG compression;
no hand-written PNG pixel/deflate codec or new dependency is selected.

## Original, part and final admission boundary

Stage immutable original archive/HTML bytes under a generation before inspecting
selected content. B-4 format acceptance is not scan admission. Bounded structural
classification/MIME transfer/data decoding can supply scanner byte sets in quarantine,
with all stages charged, but it cannot publish text/media candidates or invoke a
platform raster decoder. Original admission must complete under the separately
selected mandatory scanner policy before any candidate publication. Each original
raster/decoded part needs applicable exact-byte admission before platform bounds
probes, thumbnails or full decode. Reuse is permitted only if approved coverage
records that exact part identity and current engine/options/definitions/policy
requirements; a benign selected image does not admit the other source parts.
Detection/incomplete/unavailable/error/cancel/staleness blocks the boundary. Final
package separately needs current exact-generation admission before native preview
and each gated Send/Keep/export action. Recheck freshness/identity on new actions;
no original/part/final result substitution or stale-generation callback publication.
Ordinary B-4 display/Links remains outside this new selected-post gate.

Initial source formats: static PNG (reject acTL before decode) and JPEG. Source
format signature, MIME consistency, dimensions and4MiB body cap are checked before
native decode. Static/animated GIF and WebP, SVG and video are visibly unsupported.
Do not take their first frame. Direct img src can match a saved MIME Content-ID/
Content-Location or supported inline data; unique identities and saved base apply.
No fetch, filesystem/provider traversal, srcset guessing or CSS-image discovery.
Source thumbnails require both original-archive and applicable raster/decoded-part
admission; even platform bounds-only probes are downstream of those gates. Final
preview uses only the separately admitted immutable final package. Two simultaneous decoded4MP ARGB
rasters nominally consume32MB of pixel storage; decoder overhead is additional and
must be measured on API26. Preview virtualizes/recycles images and does not retain
all16MP pixels at once. BitmapFactory cancellation flags are ineffective on API24+;
one private-process decoder must prove deadline/cancel death before replacement.

## Common disk owner and transitions

Proposed layout under Context.getNoBackupFilesDir():
`purl-content/v1/pending/<generated-id>/`, `kept/<generated-id>/`, and
`deleting/<generated-id>/`. Generated IDs are128-bit random; filesystem names and
payload member names are app constants. Imported filenames/URLs never form paths.
The owner uses relative IDs/paths because noBackup absolute paths can change.
Reject symlinks/traversal and malformed owned metadata; never recurse outside root.
Payload hashes are byte identity/corruption checks, not sender authentication.

One serialized owner manages admission, reservations, states and publication;
blocking I/O/codec/scan happens outside its lock and off UI. Reader leases pin an
immutable generation and route callbacks to that owner; Activities hold handles,
not original provider URIs. Root's archive-session owner must expose the same reader
lease independently of renderer lifetime. Keep/Delete is local and requires no
HTTP client, WebView cookie store or Tor/I2P startup.

| State/action | Durable outcome / byte ownership |
| --- | --- |
| Reserve/import/capture/receive | Reserve complete maximum disk budget first; generated pending entry; one admitted producer, no queued replacement for blocked I/O |
| Structural classification/scan input | Original and bounded decoded byte sets stay in quarantine; no candidate UI or platform raster decode; same charged transaction |
| Original/part admission | Exact original complete admission before candidates; exact raster/part admission before bounds/thumbnail/full decoder; no benign-image/final-result substitute |
| Validate/derive/final admission | Same transaction tracks intermediate/final files; results tied to immutable byte/part identities + current scan policy generation; discard only after all readers/workers retire |
| Final preview | Freeze package; preview and send get read-only leases to those bytes; edit creates a new generation, invalidating old confirmations/results |
| Keep | Reserve library capacity; write/close/sync complete payload+bounded metadata in pending; atomic same-filesystem directory rename into kept is publication point; no overwrite/copy-on-publication |
| Keep failure | Before rename: no visible kept entry; preserve decision if valid; after rename: reconcile generated ID and return same item on repeated Keep |
| Process death at Keep | Startup only admits complete final directories with valid manifests; it never publishes a pending directory; outcome one valid kept item or none |
| Delete pending | Tombstone operation and invalidate callbacks; cancel producers; release/delete when leases retire; reservation remains charged meanwhile |
| Delete kept | Confirm; atomically rename kept entry to deleting to remove visibility; invalidate leases/cancel activity; physical deletion after retirement; journal retries deleting dirs at startup |
| Owner-process death | Invalidate old owner epoch/operations and decision visibility; separate workers may survive; keep reservations and files pinned pending retirement proof |
| Owner restart/reconcile | Fence old epochs and reconcile registered worker incarnations before cleanup/quota release/replacement; uncertainty blocks admission and stays charged; never resume old receives/scans/sends |
| Worker-only death | Prove exact worker incarnation died/retired, invalidate its job, reconcile descriptor/late-file ownership; incomplete admission, never clean |
| Whole-app termination | Independently prove all registered producer/worker incarnations retired; only then clean abandoned pending/deleting bytes and preserve kept inventory |
| Picker cancel | Pending owner survives return and presents same decision; no automatic Keep or delete |
| Finish/abandon | Cancel/retire and tombstone pending transaction; rotation alone retains it within process |

### Owner epoch and surviving-worker fence

Before spawning/granting any worker job or descriptor/path authority, journal and
sync an owner epoch, operation/generation, worker kind and fresh incarnation token.
Record exact worker process identity once established before granting byte authority;
PID alone is insufficient because it can be reused. In-progress spawn/registration
is also an outstanding reservation: restart cannot assume an unrecorded output
worker vanished. Source/callback/producer leases carry this epoch and token. Losing
the owner immediately invalidates UI/publication/admission for that epoch. Surviving
workers receive no new work, and the selected service/death protocol must request
retirement independently of the dead owner. No particular Android service API is
assumed to provide this behavior yet.

At startup enter reconciliation before any new capture/decoder/scanner/transfer
worker or cleanup. Enumerate the durable registrations and reconstruct charged
reservations, including deleted-but-open descriptors and old paths which may acquire
late files. Establish actual death of each exact old worker incarnation and resulting
descriptor retirement, or prove an equivalent closed-descriptor/no-authority boundary
with a meaningful controlled worker test. A Binder callback, stale PID check,
main-process death, file unlink or timeout alone cannot release charge. Incomplete
registration/identity/liveness evidence leaves recovery blocked and reservations
charged; do not spawn replacements or delete files while old write authority remains.
After proof, account/remove remaining owned files, then release charge and admit
new explicitly requested work. Never replay the old operation. Cleanup/deletion
success requires both retirement and actual removal. Scanner P-047 must meet this
same cross-process owner-loss boundary; a decoder-only acknowledgement is insufficient.

Implementation must establish durability ordering and real crash outcomes; rename
alone without syncing payload/manifest is not sufficient. A trusted bounded journal
records operation ID, state, reservations and generated paths; persisted free quota
is reconstructed against files and live reservation policy rather than trusted after
crash. Cleanup errors remain observable/charged and block excess admission. Unknown
files inside the owned root produce a storage-integrity error until accounted for;
they do not authorize an unrelated-files wipe. Interrupted external provider writes
are not transactionally reversible; failure UI can explain a partial exported document.

Accounting: pending64MiB includes all private payload originals/derived package/
image scratch/receive framing or plaintext/transfer or export copies/scanner scratch
and up to8MiB thumbnails. Kept256MiB/128items includes metadata and deleting kept
bytes until physical removal. Reservation moves between pools at atomic publication;
never release and reacquire a gap that admits excess work. Count actual bytes plus
reserved remaining capacity, not actual bytes twice. Engine/definition files use
P-047's independent budget; its per-payload temporary files remain in this owner.
Format/archive cap16MiB applies even if library has free capacity. A64MiB transaction
can hold a16MiB original,16MiB final,16MiB scan scratch and8MiB thumbnails (56MiB);
other intermediates must fit remaining capacity or refuse before writing. No promise
that an unchosen delivery protocol fits this budget. Its integration must declare
and reserve all private ciphertext/framing/plaintext copies without an exception.

Delete cannot retract transferred bytes; after tombstoning no new sender lease can
open the item, and current sending is cancelled under that flow's later approved
cancellation contract. Late callbacks and late writer files remain attached to their
charged tombstone. Keep's same-decision idempotency persists in its generated ID;
new imports remain separate items, not silent content-hash deduplication. Journal
and labels contain sensitive metadata and belong under the same no-backup boundary.

## Material live-capture boundary

Current WebView.saveWebArchive accepts a filename, boolean and completion callback.
It provides no size-limited OutputStream or cancellation parameter; current30s
callback wait and post-save validation do not bound writes. A periodic file monitor
or reserving16MiB is also not a hard producer limit. Before exposing new live capture,
prove bounded output/retirement with an oversized synthetic archive. If unavailable,
compare an explicitly staged already-imported-archive selection entry with a selected
bounded writer alternative, and report live capture still incomplete. Do not port a
browser or silently relax the all-pending quota. Existing legacy export is preserved
and is not made a protected library/capture operation by relabeling its stage.
