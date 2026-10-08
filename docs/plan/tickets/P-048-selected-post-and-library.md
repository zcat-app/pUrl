---
id: P-048
title: Explicit saved-post selection and an owned no-backup content library
status: in-progress
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#d-1-data-preservation
design_refs:
  - ../../design/hidden-networks-and-archive-sharing.md
  - ../../design/archive-route-session-transitions.md
---

# P-048: Explicit saved-post selection and an owned no-backup content library

## Problem and evidence

The selected goal requires manually choosing saved social-post text/images, reviewing
the exact bytes, then sharing without a fresh platform visit; recipients need native
preview and explicit Keep/Delete. Raw saved pages remain a distinct choice. pURL
currently has immutable bounded archive imports and a native online Links index,
but no post selection, image-resource index, structured post codec or content library.
A live DOM selector would run through a different source/ownership boundary and could
trigger scripts or missing-resource requests. Reusing the rendered page or original
provider URI would also lose the exact immutable authority.

Observed current source,2026-10-08:

- [ArchiveDocument](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveDocument.java)
  exposes only format and link Result. MIME parsing decodes HTML but does not expose
  image bodies. Limits are16MiB source,2MiB root HTML,256parts,512links; node/depth
  traversal follows parser allocation and is not a proved heap/CPU bound. Its
  UTF-8/windows-1252 and noscript limitations concern index interpretation, not a
  faithful visual/post extractor.
- [WebViewExportActivity](../../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java)
  stages file/provider imports in immutable cache. The Activity owns importedFiles
  until WebView destruction, then deletes them. Export content destinations retain
  externalFiles/SavedWebArchives copies. A new capture consumer needs its own retained
  reader lease; an Activity callback or exported filename is not sufficient authority.
- [ArchiveTransferWorker](../../../app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveTransferWorker.java)
  gives one no-queue provider job and bounded streams. Cancellation is best effort;
  a blocked provider still occupies the worker. Preserve that admission instead of
  generating parallel replacements or releasing quota while late writes can occur.
- Current `saveWebArchive` gives WebView a filename and receives a completion
  callback, not a bounded output stream. Its30s callback wait is not a file-size
  or producer-retirement bound. The [official API](https://developer.android.com/reference/android/webkit/WebView#saveWebArchive(java.lang.String,%20boolean,%20android.webkit.ValueCallback%3Cjava.lang.String%3E))
  has no size/cancellation parameter. A reservation or checking size after completion
  cannot establish the proposed during-write quota for new live capture.
- [Manifest](../../../app/src/main/AndroidManifest.xml) permits backup, and referenced
  XML rules currently contain placeholders. Existing exports cannot be claimed as
  new no-backup library items. Bookmarks/legacy exports need no implicit migration.

[Android Context](https://developer.android.com/reference/android/content/Context#getNoBackupFilesDir())
supplies no-backup storage on API21+ and warns absolute paths can change.
[Backup docs](https://developer.android.com/identity/data/autobackup) distinguish
cloud, device and cross-platform transfer; allowBackup=false alone can leave D2D
transfer on some devices. [BitmapFactory.Options](https://developer.android.com/reference/android/graphics/BitmapFactory.Options)
has bounds-only decode but its cancellation flag has no effect on API24+. Preferred
color-space requests can fail to be honored. PNG compression exists on minSDK26;
its API does not promise removal of every ancillary metadata chunk. These are
source/API facts, not Android runtime verification.

## Approach and boundaries

### Source authority and native selection

Use the proposed retained archive-session owner from the route-transition design.
A capture handle pins the same immutable snapshot generation used for display;
renderer destruction or rotation must not remove it while capture has a reader.
The user first saves a live page to a bounded archive, then chooses saved content.
A separate bounded content index parses the root HTML and unambiguously owned
resource bytes off UI. It may share acceptance/charset/base logic with ArchiveDocument,
but must not weaken ordinary archive acceptance or break the Links index. Existing
B-4 structural acceptance/display is not scan admission. This new selected-post flow
must admit the exact immutable original archive/HTML under the separately selected
mandatory scanner policy before publishing any text/media candidates. Bounded
structural MIME/data decoding needed to supply scanner byte sets can run in charged
quarantine without UI publication, scripts, fetches or platform raster decoder calls.
Each raster/decoded part needs applicable exact-byte admission before platform
bounds-only probes, thumbnails or full decode. An original result covers a part only
if the approved policy explicitly records its identity/coverage; a benign chosen
image/final package never admits other source parts. Required generation/freshness
checks occur before each new publication/decode/action; incomplete, unavailable,
detection, error, cancelled/stale results block those boundaries. Ordinary B-4
import/display/Links keeps its current contract; do not silently retrofit the new
flow's scanner requirement to legacy use.

Provide native text ranges/editing and saved-image rows with nothing preselected.
Body text is plain extracted text, not visible-layout fidelity: saved CSS can hide
text and formatting may flatten. Exclude script/style/head/template/noscript/foreign
content, and report extraction unavailable/limited distinctly from empty. Manually
choose source/author/date fields (all absent by default), reorder/remove records,
and show omissions. No platform templates, automatic post-boundary heuristics,
advertisement removal or missing-media fetch is promised.

Images come only from uniquely identified saved MIME parts or bounded data images.
Resolve relative/cid/Content-Location using accepted saved-base authority; an HTTP
identifier is only a local lookup key. Do not follow file/content neighbors, guess
srcset or discover CSS backgrounds. Initial source formats are static PNG/JPEG;
animated PNG, GIF/WebP/SVG and videos are visibly omitted. Extending formats is a
concrete future choice, not an implicit first-frame extraction. Decode/reencode
selected pixels into fresh canonical static PNGs; validate/strip ancillary chunks
and check actual metadata outputs on API26. This removes EXIF/GPS/comment containers,
not sensitive information visible in text or pixels. Conversion may alter color or
orientation, so final pixels are authoritative in review.

### Exact package and preview

The [unapproved amendment](../../design/selected-post-library-amendment.md)
contains exact proposed B-10 and D-4 text and behavior consequences. Its
[format/ownership detail](../../design/selected-post-library-format-proposal.md)
freezes big-endian `PURLPOST` version1 framing: version/reserved/count, three
length-prefixed strict UTF-8 optional fields, ordered length-prefixed text/PNG
records. No unknown types/fields, trailing data, HTML, ZIP, active links or general
container compression. Validate every length/count/product before allocating.
Source metadata is inert, explicitly unverified and never authorizes navigation.
The concrete receiver predicate rejects NUL, Unicode Cc except LF/TAB, and separately
U+202A..U+202E/U+2066..U+2069; CR is forbidden. Sender normalization/escaping happens
before encoding/review; receivers do not repair bytes. Nonempty source must be an
absolute HTTP(S) URL with a syntactically valid nonempty parsed host, no userinfo,
whitespace/control characters and a valid optional port; validate without DNS.

Proposed caps are16MiB package,1–64records,8images,32KiB/256KiB record/aggregate
text; source/author/date2048/1024/128UTF-8 bytes. Source/final image4MiB, dimension
4096,4million pixels each and16million total. Selection keeps existing archive caps
and adds512KiB candidate text,512candidates,32768nodes/depth<128. These are product
choices awaiting review/approval, not measured necessity. No silent truncation or
item loss. PNG output allows IHDR/IDAT/IEND only,8bit RGB/RGBA/noninterlaced; input
metadata is never copied. Text normalization and visible bidi-control escaping happen
before review; a received package cannot be silently repaired to a different version.

Final preview decodes the frozen final package natively, not an earlier draft or
source image. It shows all text/images/metadata, supports full-image inspection and
accessible pagination, and never calls WebView, cookies, network clients or intents.
A byte hash/generation binds preview, scan admission and sender reader handle;
editing invalidates all three. Raw saved page confirmation explicitly includes the
whole archive and sensitivity/omission disclosure; its preview remains B-4's fixed
snapshot policy. It cannot be labeled a selected post. Scanning is local under the
separately accepted P-047 policy; this ticket chooses no engine/signatures/coverage.
Mandatory admission unavailable/failure blocks dependent new actions. Scanner
result reuse requires identical immutable bytes and approved definition/policy
generation. Original-archive admission precedes all candidate publication;
original-raster/decoded-part admission precedes every platform decoder call, including
bounds/thumbnails; separate final-package admission precedes final preview/send/Keep.
Do not substitute a selected-image or final-result pass for original admission,
cloud scans or parser checks for the selected policy.

### Owned library and all pending bytes

Use generated IDs/constant member names under an app-private noBackup content root;
never form paths from metadata or received filenames. Library kinds are Selected
post and Raw saved page. Preserve existing bookmarks/schema and external exports;
explicit import creates a separate new item. A raw item is bounded/format-validated;
it remains potentially sensitive HTML/MIME, not a sanitized PNG/text derivative.
Generic opaque received bytes cannot enter the renderer or library; their separate
explicit Downloads save awaits delivery/classification approval.

One serialized owner manages state, reservation and atomic publication; I/O, decode
and scan run off UI/outside locks. Generation-tagged reader leases outlive Activities
when required. Before every byte-producing job, reserve a finite worst-case budget.
Count originals, immutable source, decoded image/MIME stages, derivatives, final
packages, thumbnails, scanner payload scratch, receive framing/plaintext/opaque
bytes, transfer/export copies and late/deleting files. Scanner engine/definitions
have a separate budget; their payload scratch is still content-owner bytes.

Proposed pending cap64MiB, thumbnail subcap8MiB, kept cap256MiB/128items, item16MiB.
Reservations move atomically between pools; actual bytes plus remaining reservations
are counted without duplication. Tombstones remain charged until deletion succeeds.
No silent kept-item eviction, overwrite or deduplication. Delivery's eventual framing
and ciphertext copies must fit this accounting; no currently unchosen protocol is
assumed to fit. This is finite disk policy, not a proved process memory ceiling.

Pending decision has Keep/Delete. Keep writes/closes/syncs payload+metadata, then
same-filesystem directory publication makes exactly one generated ID visible.
Repeated Keep for that decision returns that ID. Before publication failure preserves
the decision; after a crash startup admits one complete kept item or none, never
publishes a pending directory. Keep needs library capacity before publication.
Deleting a kept item requires confirmation, hides/tombstones it immediately and
cancels owned work; actual bytes wait for reader/writer retirement. Failed cleanup
stays visible, journaled and charged. Deletion cannot retract already delivered or
external bytes. Startup fences/reconciles every old worker epoch/incarnation first.
Only after verified retirement can it remove generated abandoned pending/deleting
stages and release their reservations. It preserves kept items and never resumes
a receive/scan/derive/send. Uncertain worker identity/liveness keeps recovery blocked
and charged; file unlink or main-process death cannot establish descriptor retirement.

Picker cancellation returns to the live pending decision. Explicit abandonment
releases it after retirement; rotation retains it in-process without redoing work.
Owner-process death invalidates uncommitted draft visibility and reports recovery;
physical discard waits for separate-worker retirement proof. An active delivery
reader is owned by that later selected flow, with explicit cancellation/cleanup
contract; this proposal cannot promise its lifetime before selection. A blocked
provider/native decode cannot create replacement workers or release reservation
while late callbacks/files remain possible. Use one private decoder process and
prove deadline/cancel retirement; Java interruption is insufficient on minSDK26.
Durably register owner epoch, operation/generation, worker kind/incarnation before
spawning/granting byte authority; persist exact identity before handing descriptors.
A crashed registration is still unresolved ownership, not free quota. Fence old
callbacks/publication/new work on owner loss. The startup owner must prove exact
old-worker death/descriptor retirement or an equivalently verified closed-descriptor/
no-authority boundary before cleaning old stages or starting any replacement.
PID reuse, callbacks/timeouts, owner death and unlinked paths alone cannot pass.
This applies across decoder, scanner and any surviving capture/transfer producer;
service/owner-loss retirement APIs are a bounded feasibility gate, not implemented.
The root's heavy slot owns that device experiment. New live WebView capture also
needs a bounded-output/retirement gate; current filename-only API does not prove it.
Compare a verified bounded destination/producer seam versus explicitly limiting the
initial capture entry to already admitted immutable archives. The latter requires
owner acceptance of the staged capability; it does not complete live-post capture.
If neither satisfies the selected contract, report that material blocker rather
than call an after-save size check a hard quota or build a replacement browser.

New payload/index/journal/thumbnail/operation metadata all stay within no-backup
storage and applicable transfer exclusions. No encryption-at-rest, secure-erasure,
all-device backup or whole-process offline claim. Selected preview's no-platform
requests are a specific native path guarantee; raw WebView still has B-4's limited
controls and P-041's documented engine/system-service boundaries.

### Alternatives and material gates

A native picker from immutable saved bytes preserves snapshot/network authority
and makes manual omissions reviewable. Live DOM/site adapters would create scripts,
site-specific maintenance and a different trust contract; defer them. A raw-MHT-only
flow cannot satisfy selected-post exact native preview. Copying raster source files
would retain metadata and broader decoder/container content; choose derived PNG.
Broader raster support or higher quotas can be selected after a bounded measured
gate rather than silently adding them. An all-UI-process decoder is simpler but
cannot enforce API26 native cancellation; stop or choose a proven worker-process
retirement alternative if that seam fails. No new dependencies or production edits
are authorized by this proposal lane.

Actual integration choices needing approval: this exact capability/omission unit,
PNG/JPEG input policy, numeric limits/quotas, library Keep/Delete/process-death
semantics and new no-backup boundary. Delivery/operator and scanner coverage remain
separate pending choices. Root requests fresh Astra/medium proposal evaluation then
explicit human SPEC approval; an analysis deliverable is not implementation.

## Implementation and test plan

1. Review the exact amendment and choose its contract. First discriminate native
   saveWebArchive writer bounds/retirement with synthetic oversized capture; a
   completion size check or periodic file poll alone cannot pass a hard write cap.
   Stop on this missing material seam with the bounded/import-first alternatives.
   Confirm retained archive reader seam; factor acceptance/indexing without changing B-4/Links behavior.
   Use synthetic flat MHT/standalone HTML with saved PNG/JPEG, duplicate cid/location,
   relative base, data image, noscript, CSS-hidden text and missing/unsupported media.
   Check no resource fetch/parser network API, no original-provider reread, no silent
   format fallback and source generation invalidation. Scanner-boundary discriminator:
   synthetic original with a benign candidate PNG and harmless detection sentinel
   in another part. Detection/incomplete/unavailable/cancel/stale original results
   must yield zero candidate text/media publication and zero platform decoder calls
   (including bounds), even if raster/final-package fixture results would pass.
   Add original admitted+part admitted+final admitted positive controls and verify
   wrong-generation/freshness invalidation at each boundary. No scanner coverage
   choice is inferred from these sentinel-interface controls.
2. Implement bounded codec/derivative construction in owned stages. JVM meaningful
   hostile-input checks cover magic/version/reserved/types, UTF-8/control bytes,
   truncation/trailing/overflow, per-field/aggregate limits and PNG header/CRC/chunk
   rules. Specific receiver fixtures reject CR,U+202E,U+2066,credentialed and non-HTTP
   source URLs; LF/TAB and literal backslash-u text pass within other field limits,
   as does a valid inert HTTP(S) source. Compare roundtrip bytes and selected ordering, not merely serializer
   implementation. Run a root-scheduled API26/current-device PNG/JPEG metadata and
   color/orientation fixture gate; inspect outgoing chunks and pixels. No actual
   platform images or private archives. Prove blocked decoder cancellation/deadline,
   child-process death and absence of replacement until retirement. Kill only the
   owner process while separate controlled decoder and scanner workers hold an
   output descriptor or late-file authority. Restart owner and prove reconciliation
   keeps operations charged/unpublished, does not declare deletion success or admit
   replacement, and releases only after exact-worker retirement and actual cleanup.
   Include lost-registration/ambiguous PID identity plus worker-only death and
   whole-app termination as distinct controls.
3. Implement native picker/editor/final preview, exact immutable generation handles
   and scanner-policy integration. Device tests select/edit/reorder/remove actual
   ranges/images, inspect full pixels, cancel confirmations/pickers, rotate and
   finish. Set cookies for synthetic platform endpoints; test native preview with
   Direct/Tor/I2P unavailable and global scripts/images settings toggled. Assert no
   HTTP/DNS request, no cookie read/write/change or router startup from selection/
   metadata/preview/Keep/Delete. Positive-controlled fixture visits calibrate
   request/DNS observers separately; a preview with zero packets is not universal
   engine containment. Raw preview continues existing snapshot checks.
4. Implement serialized owned journal/quota/library publication. Fault injection
   tests reserve/write/flush/close/sync/rename failures, exhaustion, duplicate Keep,
   active reader Delete, stale callback/late files, deletion failure, blocked provider,
   renderer destruction and crash at each publication/tombstone boundary. Real
   process-restart tests reconstruct quotas including old worker reservations and
   deleted-but-open bytes, preserve kept entries, fence pending decisions without
   replay and physically discard only after verified worker retirement. Never
   delete outside-owned fixtures/original URIs.
   Verify all pending byte classes, including scanner/transfer callbacks when their
   chosen integration exists; a toy library-only cleanup test is insufficient.
5. Device tests verify library kind labels/native preview, raw B-4 display/Links,
   bookmark exact-string/schema preservation and explicit legacy archive import.
   Check default absence/complete metadata review and unsupported-format messages.
   Verify no-backup paths and applicable cloud/D2D/cross-platform rules on API26 and
   current profile; report untested manufacturer transports. Accessibility checks
   cover labeled counts/fields/images, keyboard and touch targets, large font,
   scrolling and image/remove/reorder controls; distinguish actual TalkBack evidence.
6. After approved delivery/scanner integration, test sender leases consume exactly
   reviewed package bytes, failed/cancelled send cleanup, receiver classification/
   admission/native preview/Keep/Delete, opaque Save-only and partial external write
   feedback. Relevant assembly/lint/device/full regressions and fresh Astra/high
   implementation review follow the measured scope; no release/publish/send-to-friend
   action is authorized by this ticket.

## Acceptance

- [x] Source-based causal analysis, alternatives and concrete unapproved amendment
  with capability consequences, framing, finite quotas and all pending-byte classes.
- [ ] Fresh Astra/medium proposal verdict and explicit human SPEC adoption recorded.
- [ ] Actual native selection from immutable saved text/raster bytes and exact final
  preview, including omissions/metadata/edit invalidation; no fresh platform request.
- [ ] Original/part/final scan admission is exact-byte/generation scoped, preceding
  candidates/bounds/thumbnails/final preview respectively, without changing B-4.
- [ ] Meaningful codec/metadata/pixel/runtime/cancellation gates pass on minSDK26,
  including consistent receiver controls/source URL rules and owner-only death
  with surviving scanner/decoder workers and startup reconciliation before replacement.
- [ ] Scanner/delivery choices are integrated without changing their commitments or
  weakening blocked admission; sent bytes equal reviewed generation.
- [ ] Keep/Delete/crash/quota/reader/stale-callback/cleanup/no-backup checks pass;
  legacy exports/bookmarks/raw snapshot/Links remain compatible.
- [ ] Native accessible sender/recipient/library actions and actual independent
  implementation review pass with privacy/resource limitations recorded.

## Verification

2026-10-08: read production archive/transfer/manifest/backup sources and official
Android API docs. Drafts are in `.scratch/selected-post-contract-1/`; no private
archive, social-site content, heavy job, dependency, test/build or production/SPEC
change ran. Documentation links/diff are checked for this analysis. Runtime and
approval acceptance remain unchecked; numerical caps are proposals, not measurements.

## Review and completion

In progress. Fresh Astra/medium `/root/selected_post_proposal_review` returned
**REWORK** for original-source admission, owner-only death and receiver predicates.
The revised exact packet was independently re-reviewed by fresh Astra/medium
`/root/selected_post_proposal_review_r2`: **APPROVE** for presentation as conditional
requirements. [Actual round1](../../verification/P-048-proposal-review-1/report.md)
and [round2](../../verification/P-048-proposal-review-2/report.md) preserve both
verdicts and exact inputs. Only ticket links/review metadata changed after that
snapshot; amendment/format bytes are unchanged. Human SPEC adoption and all
implementation/runtime acceptance remain pending; no import-only reduction selected.
One substantive rework round occurred, below the three-round reassessment threshold.
Before/after hashes and correction diff remain in ignored evidence.

Root owns integration scheduling. Missing retained reader/index API, native capture
write bounds, actual raster output/decode retirement and selected scanner/delivery
contracts remain bounded next gates. A stopped owner is not proof of retired
separate workers; all pending bytes and uncertain workers remain charged until
reconciled. No product SPEC, production feature, staging or release action was
performed by the proposal lane. The whole implementation goal remains active.
