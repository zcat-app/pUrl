# Independent selected-post proposal review

**Verdict: REWORK.** The proposal has a sound immutable-content and explicit-library direction, but the exact adoption packet needs corrections before human SPEC adoption. It does not yet unambiguously gate original-source candidate previews, and its restart transition assumes away the separate native workers it proposes. The concrete codec also disagrees with the amendment about forbidden text. Bounded live capture remains a material unresolved capability, not a completed feature or an implicitly accepted import-only substitute.

Review date: 2026-10-08. Agent: `/root/selected_post_proposal_review`. Fresh-context proposal review; parent supplied the explicit user-selected Astra/medium override for proposal review, with implementation review remaining Astra/high. Baseline and inspected HEAD: `2ae72f51ae21ad8d4962913c155bbd43250d2c88`. Exact input SHA-256 values and lengths are in `source-hashes.json`; these identify the working-tree packet, including untracked proposal files. No implementation, SPEC edits, staging, commits, builds, emulator use, private-content reads or site visits were performed. Existing unrelated edits were left intact. This is a source/document review, not runtime verification.

## Findings requiring correction

### 1. P1 — Gate original-source admission before candidate publication and raster decoding

Evidence: `candidate-amendment.md:12-31,74-87,99-104`; ticket `P-048:121-127`; `codec-and-ownership.md:53-60`. These scratch paths are relative to `.scratch/selected-post-contract-1/`.

The exact amendment requires final-package admission and says “admitted source raster”, but never specifies that the immutable original archive/HTML must pass the applicable mandatory admission before publishing text candidates or candidate thumbnails. The supporting codec gates source thumbnails on the “selected source scan-admission step”, and the ticket explicitly gates raster decoding. Neither establishes original-source admission as the prerequisite for candidate publication. P-047's problem statement requires scanning received/captured private content before preview; its ownership and result-reuse design includes immutable originals and decoded byte sets. B-4 format acceptance is not that scan: production `WebViewExportActivity.java:414-430` performs bounded copy/ArchiveDocument parsing and then display, with no malware admission.

Counterexample: an accepted MHT has a benign selected PNG and a different source part that the mandatory original-archive scan would detect or fail to inspect. An implementation can derive/display the PNG thumbnail after raster-only admission, or publish extracted text candidates before any scan, while satisfying the literal final-package gate. Scanning the sanitized outgoing package later cannot retroactively admit that source preview. Merely calling a raster “admitted” does not close the original-byte boundary.

Correction: explicitly require original immutable archive/HTML admission under the separately approved scanner policy before candidate text/media publication; require applicable original-raster/decoded-part admission before any platform raster decode, including bounds probes and thumbnails. Distinguish bounded structural extraction needed to supply the scanner from UI publication or native media decoding. Preserve final-package admission and freshness/action rechecks. Do not apply new requirements silently to ordinary B-4 use; state the boundary of the new selected-post flow.

Repeatable verification: a synthetic archive with a benign candidate image and a harmless detection sentinel elsewhere must yield no candidate text/image preview or decoder call while original admission is detection/incomplete/unavailable. Add cancellation and stale-generation cases, plus admitted-source/final-package-positive controls. These checks have not run.

### 2. P1 — Main-process death does not establish retirement of every separate worker

Evidence: `codec-and-ownership.md:63-64,91-103`, especially the restart row at line 93 (“No live process leases remain”); amendment `127-160`; ticket `169-172`. P-047 also proposes a separate scanner process and observed worker death before replacement (`P-047:86-103`).

The proposed decoder and scanner can be separate processes. The restart row permits deleting abandoned stages on the assumption that no leases remain after process death, without specifying which process died or how surviving worker descriptors/writes retire. This conflicts with the general rule to retain reservations until actual retirement. No production decoder service currently establishes the missing guarantee.

Counterexample: the owner/UI process dies while a native decoder is stuck with an output descriptor. A restarted owner deletes its pending directory and releases quota under the restart row. The surviving worker can still retain disk blocks through an unlinked descriptor, or create late files if it retains path access; a replacement may then be admitted. Killing only the owner is not an observed worker-retirement event. The proposal's deadline/cancel rule is helpful but does not specify owner-loss handling.

Correction: replace the unconditional restart assumption with an explicit owner-epoch/worker-retirement contract. On owner loss, old workers must be fenced and their death/descriptor retirement established before cleanup, quota release or replacement; uncertainty must keep the operation charged and admission blocked. Specify how deletion/restart preserves this rule without automatically resuming work. No particular service architecture is selected by this review.

Repeatable verification: kill only the owner process with a controlled separate decoder/scanner holding an output descriptor; restart it; assert no replacement, publication, uncharged disk or premature deletion-success until old-worker retirement is established. Separately test whole-app termination and worker-only death. These are missing runtime checks, not observed failures.

### 3. P2 — Concrete wire contract permits controls that the amendment rejects

Evidence: `codec-and-ownership.md:36-41` versus `candidate-amendment.md:60-63`.

The codec says text rejects controls “except LF/TAB, CR and bidi U+202A..U+202E/U+2066..U+2069”, which literally exempts CR and the listed bidi controls. It then requires received packages to meet “that rule”. The amendment unambiguously rejects received CR and those bidi controls. Sender normalization does not define an interoperable receiver rule when the supporting exact codec says the opposite. The listed bidi characters are not Unicode Cc in any case, so their rejection must be separately explicit.

Correction: define the receiver rejection predicate directly: reject NUL, Cc other than LF/TAB, and the listed bidi ranges. Separately define sender normalization/escaping. Keep received bytes unmodified. Also carry the amendment's HTTP(S), host/credential admission rule for the source field into the concrete codec rather than leaving its field table with only UTF-8/length validation.

Repeatable verification: byte fixtures containing CR, U+202E and U+2066 must reject; LF/TAB and literal backslash-u text must pass within limits. Credentialed/non-HTTP source-field fixtures must reject. No codec implementation/tests presently exist in this packet.

## Adoption scope and unresolved material gates

The live-capture issue is accurately disclosed, not solved. `WebViewExportActivity.java:319-346` hands WebView a filename and waits 30 seconds for a callback; the bounded `ArchiveTransferWorker.copy` at `:66-85` controls later stream copying, not the native capture producer. The existing import path is bounded before parsing; it cannot prove live capture's write cap. Candidate `:15-18` allows visible capture refusal, while the ticket acknowledges an import-first alternative requires owner acceptance (`:173-179`). Do not count always-refused live capture as satisfying requested live-post capture.

Recommended adjustment: separate the corrected content-format/library requirements from explicit capability gates and later integration acceptance. Retain live capture as outstanding in the selected objective. Either obtain the bounded producer/retirement evidence before representing the complete capability as feasible, or present import-first as a specific reduced initial delivery requiring the user's acceptance, with live capture still open. This review does not select that reduction. Similarly, approval of abstract scanner/delivery seams must not be presented as selection of scanner coverage/freshness/licensing, delivery operator/protocol, or their executable feasibility. The numeric quotas remain proposed choices; no chosen full delivery/scanner path has been shown to fit them.

Missing before implementation completion: bounded live-capture producer test; actual API26/current decoder retirement and PNG metadata/pixel tests; retained archive reader lifecycle; original/part/final scanner admission and policy generation integration; selected delivery framing/cancellation/reader contract; atomic publication and process-restart fault tests; native preview request/cookie/accessibility checks; backup/transfer evidence. These absent tests are not reasons to invent runtime results, and ordinary future implementation tests alone need not prohibit adopting corrected conditional requirements. The first two feasibility boundaries do prevent calling the complete requested feature established.

## Ownership and preservation checks that are sound in the proposal

- Archive selection pins the exact immutable generation independently of renderer lifetime. This is a necessary planned change: production `WebViewExportActivity.java:119-124` deletes imported files when the Activity is destroyed. `ArchiveDocument.java:34-65,124-127` currently exposes a link index, not saved image bodies. Neither missing seam should be reported as implemented.
- Generated private paths, same-filesystem publication, idempotent Keep, no silent eviction/migration, and tombstones charged through physical deletion are coherent proposed controls. Pool accounting explicitly includes kept-item tombstones (`codec:106-117`) and requires later delivery copies to fit; the pending cap is aggregate, not a promise of several simultaneous full-size operations. Item/metadata overhead still requires reservation before publication. Parent-directory sync and fault behavior remain implementation evidence obligations.
- Ordinary B-4 raw display/Links and D-1 bookmark preservation are expressly retained. Unsupported extraction is distinguished from an empty source, and raw HTML/MIME is not described as sanitized selected content.
- The no-backup root includes sensitive indexes/journals/intermediates rather than only payloads. Existing manifest `:14-16` enables backup with placeholder rule files; existing external SavedWebArchives stages (`WebViewExportActivity.java:315-340`) cannot inherit the proposed protection. The proposal correctly preserves those existing exports as separate data and requires explicit import. Actual cloud/device/cross-platform exclusions are still unverified; no universal-device guarantee is established by this review.

All findings remain open. Re-review the corrected exact packet before presenting it as approved for human SPEC adoption. No scanner, delivery, project-license or reduced-capability choice was made here.
