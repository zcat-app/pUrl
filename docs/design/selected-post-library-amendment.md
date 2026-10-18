# Selected-post and local-library amendment — unapproved

> **2026-10-17 policy update:** The user approved keeping P-047 deferred and
> removing mandatory malware scanning from P-048/P-051 dependencies. Current
> [SPEC B-10](../SPEC.md#b-10-explicit-selected-post-snapshots), B-11 and D-4 now
> govern optional future scanning, **Not scanned** disclosure and unchanged
> structural/raster/ownership gates. The historical proposal/accepted text below
> is preserved for its original review identity; its mandatory-scan clauses are
> superseded. This update enables no unfinished implementation.

2026-10-08. Candidate exact text for review and explicit human approval. This file
changes no product SPEC. New B-10 and D-4 numbers assume the separately proposed
B-9 onion amendment; adjust numbering only if that amendment changes. Delivery
protocol/operator, scanner engine/definitions/coverage and their exact policies
remain separate approval units. This contract supplies immutable content to those
flows and does not authorize their production exposure before their gates pass.

## Proposed B-10: Explicit selected-post snapshots

Provide “Select post content” for an accepted, app-owned immutable MHT/MHTML or
standalone HTML snapshot. Selection reads those saved bytes locally; it does not
run page scripts, inspect a live DOM, revisit the platform or fetch missing media.
A live viewer must first save a bounded immutable archive successfully before
selection becomes available. Every new live capture must have an enforceable
pending-byte cap and producer-retirement path; otherwise that capture entry fails
visibly, without claiming full live-post capture support. A failed, cancelled,
replaced or unsupported source
cannot publish candidates or silently switch to live content. Preserve B-4 for
ordinary archive import/display and online Links actions. B-4 format acceptance
alone is not malware admission. In this new selected-post flow, the exact immutable
original archive/HTML must complete the separately approved mandatory local scan
admission before publishing any text/media candidates or candidate preview. Its
coverage, engine/options/definition/policy generation and freshness requirements are
selected separately; detection, incomplete, unavailable, error, cancellation or a
stale result blocks candidate publication. Do not silently apply this new gate to
ordinary B-4 import/display or its Links list.

Bounded structural classification and MIME/data decoding needed to supply original
and decoded byte sets to the scanner may run in owned quarantine without UI
publication, scripts, fetching or platform raster decoding. Every original raster/
decoded part must also have applicable exact-byte admission before any platform
raster decoder call, including bounds-only probes and thumbnails. An original
admission result can cover a part only when the approved policy explicitly records
that part's identity and coverage; do not infer coverage from a benign selected
image or final package. Recheck exact identities, generation and required freshness
before candidate publication and each new decode/action. Invalidated work cannot
publish stale candidates or confirmations.

Provide native saved-text selection/editing and saved-image selection. Identify
this as a manually selected snapshot, not an authenticated original post or faithful
reconstruction of the platform. Candidates may include text hidden by saved CSS;
plain extraction can change whitespace and formatting. Do not automatically infer
post boundaries, author/date, authenticity or advertisement status. Script/style,
head, template, noscript and foreign-namespace content is not offered as text;
unsupported or ambiguous parsing is reported separately from no usable content.
Use explicit text ranges and image choices, native reorder/remove controls and a
visible selected-item count. Nothing is preselected.

Offer only image bytes unambiguously present in the same saved snapshot: supported
embedded MIME parts, or bounded inline data images. An HTTP(S) Content-Location or
image identifier can identify a saved part but never authorizes a request. Relative
identifiers require unambiguous saved base information; `cid` identifiers require a
unique matching part. Do not choose an alternative from srcset, CSS backgrounds or
neighboring files/providers when a selected source is missing. Explain omitted or
unsupported images and media. The initial supported source raster formats are
static PNG and JPEG. Animated PNG, GIF, WebP, SVG, videos, executable content and
interactive state are not included; do not replace them with a fetched image or
silently take one animation frame.

Allow optional source URL, author and date fields chosen or entered by the sender.
All three default to absent and are labeled unverified sender-supplied metadata.
Show their complete values in review. A nonempty source field must be a bounded
absolute HTTP(S) URL with a syntactically valid nonempty parsed host, no userinfo/
credentials and no whitespace or control characters. Validate locally without DNS,
route startup or navigation; it remains inert plain text. Include no archive origin, route,
filename, cookies, headers, account state, hidden HTML or machine identifier unless
it is explicitly represented in these fields or selected visible text. The app
cannot detect all sensitive details in selected text or pixels; disclose that limit.

Construct a distinct versioned selected-post package containing only these optional
fields and ordered plain-text/static-raster records. The documented version1 wire
format is `PURLPOST` magic, big-endian version/reserved/count fields, three
length-prefixed strict UTF-8 metadata strings, then bounded typed length-prefixed
records. Version1 accepts only text and canonical PNG records. No HTML, URLs as
active references, archive/ZIP extraction, general-purpose compressed container,
unknown fields/types, trailing bytes or unbounded lengths are accepted. A raster
record declares dimensions matching its PNG header; check dimensions and arithmetic
before pixel allocation. For every received text/metadata string, reject malformed
UTF-8, NUL, Unicode Cc characters other than LF/TAB, and separately reject
U+202A–U+202E and U+2066–U+2069. CR is rejected; the bidi ranges are not exceptions
to this predicate. Source URL additionally obeys its stricter URL rule above.
Sender extraction/editing converts CRLF/CR to LF and those bidi controls to visible
literal backslash-u escapes before encoding/review; received bytes are never
normalized, escaped or otherwise silently rewritten.

The complete package limit is 16 MiB. Allow 1–64 ordered records, at most8 images,
32 KiB UTF-8 per text record and 256 KiB aggregate text. Metadata limits are2048
UTF-8 bytes for source,1024 for author,128 for date. Source image encoded bytes
and each final PNG are limited to4 MiB, each dimension to4096, each image to4 million
pixels and aggregate image pixels to16 million. Source archive limits remain B-4's
16 MiB input/2 MiB root HTML/256 MIME parts; selection additionally limits decoded
candidate text to512 KiB, candidate count to512, tree nodes to32768 and depth below128.
Report limits visibly without truncating a selected item or silently discarding it.

Decode each admitted source raster locally and render its pixels into a fresh
bounded sRGB/ARGB raster, then encode a new static PNG. Never copy the original
compressed image into the outgoing record. The outgoing PNG contains only its
signature and valid IHDR, IDAT and IEND chunks, with bit depth8, RGB/RGBA and no
interlace; it contains no original EXIF, GPS, comments, filenames, thumbnails,
application chunks or embedded color profile. Conversion may change color or
orientation; preview the resulting pixels and permit removal. Test actual encoder
output and strip unsupported ancillary chunks; refuse an unproved output rather
than claim metadata removal. The package contains no original archive or raster
source bytes. This strips container metadata, not identifying information visible
inside pixels.

Finish derivation and the separately accepted local scan admission policy before
publishing the exact final-package preview. Preview decodes the immutable final
package, showing every ordered text/image record and all metadata natively, without
WebView, linkification, external intents, network clients or cookie access. Scrolling
or accessibility pagination must make all records reviewable; do not use a cropped
thumbnail as the only image review. Clearly distinguish “Selected post” from
“Raw saved page”. Re-editing creates a new generation and invalidates prior preview,
scan result and confirmation. A raw-page choice retains the whole bounded archive,
including sensitive hidden data, uses B-4 snapshot display and cannot be relabeled
or treated as a sanitized selected post.

An explicit Send action may hand only that reviewed immutable generation to a
separately approved delivery flow. Retries never re-extract content or fetch media;
a changed generation requires review again. Receipt classification, local scan
admission and strict package validation precede native selected-post preview.
Unavailable, failed, cancelled or limited mandatory admission blocks that action;
it does not fall back to cloud scanning or a fresh platform visit. “No threat
detected” is not a guarantee that text, images or raw archives are safe. This
amendment selects no scanner coverage, delivery endpoint or recipient discovery.

## Proposed D-4: Owned private content and explicit local library

Provide a native library distinguishing kept Selected posts and Raw saved pages.
New capture, receive, derivative and library bytes are app-private and excluded
from automatic backup, device transfer and cross-platform transfer. Keep payloads,
indexes, labels, journals, thumbnails, intermediates and operation metadata under
owned no-backup storage; verify applicable backup rules and transports. This is not
encryption at rest, secure erasure or protection from a compromised device. External
copies made by explicit export are outside this guarantee. Existing SavedWebArchives
exports and bookmarks are not silently migrated, deleted or relabeled as protected
library items; explicit bounded import can create a separate new item.

Capture and receipt initially create a pending decision, not a library entry.
Provide Keep and Delete on the exact admitted preview. Keep publishes one complete
immutable item with a generated identity only after all required writes/validation
succeed; failure leaves the preview decision available and creates no partial entry
or overwrite. Repeated Keep for the same decision cannot create duplicate entries.
No automatic overwrite, deduplication, silent eviction or publishing by timeout is
allowed. Cancelling an export/picker returns to the pending decision while its owner
remains alive. Explicitly abandoning it releases the pending bytes; rotation retains
that decision within the process without repeating import, scan, derivation or send.
Owner-process death invalidates uncommitted decisions and reports recovery; it
does not prove that separate decoder, scanner, capture or transfer workers have
retired. Never resume or publish their operations automatically. Establish the old
worker retirement boundary below before physically discarding their pending bytes.

Delete abandons an unkept decision. Deleting a kept item requires confirmation,
immediately removes its library visibility/admission and cancels owned active work
using it. Physical removal waits until readers/writers retire and reports a pending
or failed cleanup visibly; it cannot claim success while those bytes remain owned.
Deletion cannot retract bytes already delivered or external copies. Cancelled or
stale callbacks cannot republish a deleted item. A crash during Keep leaves either
one complete kept item or none; a crash during Delete leaves a hidden pending-delete
item whose cleanup is retried. Kept items are not removed by startup staging cleanup.

Maintain one serialized admission/publication owner, generated identifiers and a
crash-recoverable owned journal. Every byte-producing operation reserves its maximum
bounded disk budget before writing; count actual committed bytes plus outstanding
reservations without double counting. Pending content has a64 MiB aggregate cap;
the kept library has a256 MiB/128-item cap. Individual raw archives and selected-post
packages have a16 MiB cap. Thumbnail cache has an8 MiB cap within the pending budget.
Deletion-pending bytes continue to count until actually removed. Storage exhaustion
or failed reservation refuses new work visibly and never evicts kept items.
Scanner engine/definitions use a separately documented budget; private payload
scanner scratch remains charged to the pending-content cap.

The common pending owner accounts for all new content classes: receive framing/
plaintext/opaque bytes, immutable archive inputs, decoded MIME/data-image stages,
source rasters, derivatives, final packages, thumbnails, exports and transfer copies,
scanner payload scratch and other intermediates. Retain only the bytes needed by
active owned readers or the current decision. Cancellation stops publication and
requests I/O retirement; an uncooperative provider/native decoder cannot authorize
replacement workers, release its reservation early or create uncharged late files.
Use bounded worker ownership and a proven native-decoder deadline/retirement path.
Durably register the owner epoch, operation/generation and exact worker incarnation
before granting work or descriptor/path authority. Owner loss fences old epochs from
new work, UI publication and Keep/Send; old workers must retire. On restart, reconcile
all old workers and reservations before cleanup, quota release or replacements.
Owner death, PID reuse, a callback, unlinking a file or elapsed time alone is not
retirement evidence. Prove actual old-worker process death and descriptor retirement
or an equivalently verified authority/descriptor retirement boundary. If that proof
is unavailable, retain the old reservation, report recovery blocked and refuse
replacement work; do not assume an unlinked open file consumes no disk. This rule
applies equally to separate scanner and decoder processes and any surviving capture/
transfer producer. Whole-app termination is a distinct case requiring its own proof.
Cleanup touches only the app's generated owned paths, never original provider files,
external user documents, unrelated cache/files or kept items. Failed deletion stays
journaled and charged; startup retries owned abandoned-stage cleanup without replay.

Keep opaque received bytes distinct: no package/archive preview, extraction,
installation or library Keep. Only an explicit separately approved opaque Downloads
save may copy them to a user-selected new destination. A partial external write or
failed close is reported; private pending bytes remain owned until retirement or
an explicit discard. Website downloads continue to use the archive-only contract.
Generic delivery/framing/classification rules remain pending their own approval.
