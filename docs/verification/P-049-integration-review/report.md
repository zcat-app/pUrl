# P-049 independent integration review

2026-10-09. Actual fresh-context Astra/high verdict, recorded from
`/root/onion_integration_review_current`.

**APPROVE — for the bounded P-049 integration represented by this packet and its recorded dependencies.** The four previous blockers are corrected, with meaningful device evidence for the affected recovery paths. I found no remaining blocking P-049 defect. This verdict does not approve P-050, the entire working tree, or a release.

Reviewed identity:

- Reviewer: `/root/onion_integration_review_current`, fresh-context Astra/high, as dispatched.
- Base: `cfeb8cbff5bd22f5ccbbc579692e847fc7efa3fe`.
- Packet manifest SHA-256: `fd11afd4a44ae5cf830554494615b616715fc9baecaf3ed9b0c5e2cb3a517410`.
- Full 44-file diff SHA-256: `6e3fbf65c0879ff4f4fa8700f8ee6f829f0d1f027dae053175babbee2cd9c835`.
- Normal6 supplement SHA-256: `d589b2ab636db458d672844a3cf98cf14d6a885f35c3b998d1cb438c2b637425`.

All 44 working-file and snapshot hashes matched, including the final check. All 124 indexed evidence hashes and the supplement’s referenced evidence hashes matched. Inspection was read-only: no implementation, Git mutation, build, device, network, or additional-agent operation was performed.

Previous findings are resolved:

1. **R1 — failed pending owners:** `WebActivity.java:1470` now cancels navigation and retires the failed renderer. Timeout retirement at `:1485` follows the same ownership boundary. `retireRenderer` still releases membership and archive readers only after `WebView.destroy()` returns. The exact recovery11 evidence includes partial apply failure, broker construction failure, late apply completion, and pending Tor invalidation, followed by explicit Retry and Load with request-count assertions.

2. **R2 — renderer loss:** `WebActivity.java:1171` now records an actionable failure before renderer retirement. The Direct and Tor first-load tests terminate the actual API36 renderer, verify visible recovery, and distinguish the interrupted request from the subsequent explicit GET. This is stronger than a synthetic callback-only check.

3. **R3 — retained broker retirement:** `WebActivity.java:773` now connects production Retry to `retryRetirement()`, observes completion, bounds the recovery attempt, and prepares an empty replacement only after acceptable availability. The slow-connector device test verifies refusal while the original worker remains alive, no replacement multiplication, subsequent retirement proof, and no request from Retry. Coordinator tests preserve failed-clear quarantine independently of broker termination.

4. **R4 — privacy disclosure:** `WebActivity.java:730` displays the DNS/system-service/Safe Browsing limitation, and `:2133` includes it in onion override confirmation. The four locales contain the disclosure. Recorded device checks exercise ordinary Tor viewers with scripts off, pending consent and scripts on, plus the override/archive-child paths. The wording accurately distinguishes measured DNS hints from unverified Safe Browsing routing.

The broader integration preserves the important boundaries inspected: fixed policy/generation/client authority, admission before controlled connection, incompatible-owner refusal, destruction before lease release, current one-use archive-child confirmation, immutable snapshot ownership across recreation, and refusal of automatic navigation replay. Existing redirect/body/debugger controls remain connected to renderer-owned request state. No address-book schema or destructive persistence change is introduced.

Validation accepted within its actual scope:

- Independently parsed the preserved device XML: API36 recovery **11/0/0/0**, fallback **6/0/0/0**, earlier trusted onion HTTPS **1/0/0/0**, and current-source API26 **7/0/0/0**. Health and owned-cleanup receipts are separate from those XML counts.
- API26 uses Chrome69 and exercises unsupported-capability refusal; it is not evidence of WebView154 capability or successful online rendering on that provider.
- Independently parsed Normal6’s preserved JVM XML: **394 tests, zero failures/errors/skips**. The actual log records clean debug/test/unsigned-release assembly and lint success; lint XML contains no Error/Fatal issues.
- Rehashed all three preserved ordinary APKs. Their recorded all-DEX, manifest and resource exclusion checks accompany the current ordinary restoration.
- Earlier composition/preservation/native-form and public onion evidence retains its original source/provider scope. No historical run is represented as a current-source rerun.

The current screen-protection hooks require an explicit applicability distinction. The API36 recovery/fallback runs predate those hooks; the HTTPS positive also predates recovery corrections. Inspection of the intervening source shows the later production coupling adds Activity/window policy and dialog-display wrappers without changing P-049 route authority, request admission, navigation callbacks, or retirement transitions. The wrappers preserve existing dialog listeners. Current API26 evidence exercises the coupled source, including cancellation and archive transitions. I therefore accept the earlier P-049 observations for the unchanged behavior they measured; I do **not** claim a current-hook API36 recovery/fallback/public-HTTPS rerun.

**Required checks still missing for this bounded P-049 verdict: none.** The separately disclosed P-050 native HTML popup capture failure remains unresolved and outside this approval. Complete-app/U-2 acceptance remains unavailable. Any subsequent correction that changes shared viewer/dialog/lifecycle behavior needs proportionate verification and review of that coupling.

Optional follow-ups:

- Reconcile stale architecture prose at `docs/ARCHITECTURE.md:113`, `:316` and `:322`: historical contaminated boots, scripts remaining active after route loss, and incidental proxy inheritance are still described alongside the newer ownership model.
- Preserve the exact dependency boundary during integration. This approves the supplied executable configuration; the selected 44 files contain calls into the separately recorded P-050 helpers. Removing those hooks or changing those helpers produces a different configuration and should not silently inherit this verdict.
- Keep DNS leakage, unattributed Safe Browsing routing, provider limits and the separate P-050 failure visible in completion records. This approval establishes neither complete browser anonymity nor all-process network isolation.

Root disposition: R1–R4 resolved; no required checks remain for this bounded gate.
Architecture wording reconciled as a documentation-only follow-up. Reviewed
executable dependencies remain unchanged. P-050, I2P, scanning and transfer remain
incomplete; no release, signing, push or publication is authorized by this verdict.
