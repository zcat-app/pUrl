# Production I2P review — round 2

- Reviewer: `/root/i2p_review_round2`; fresh `gpt-6-astra`, high, no inherited conversation.
- Full patch SHA256: `789f25ad22630a727f240d40459bbfe77289b8491b89d71767d9190182054760`.
- Since-round-1 patch: `1eba070ba508f4e6a5f3795f5de6974ffb17e88eb3940e39eda5caf9da247b46`.
- Verdict: **REWORK**. Read-only; no new device operations by reviewer.

The reviewer independently verified all125 source/snapshot hashes, baselines,
context and87 JVM reports (1046 methods, zero failure/error/skip). Previous HTTPS
and stage-display findings are resolved. Supplied functional evidence is accepted
within its recorded TLS fixture, controlled Tor, DNS leak, interrupted-write,
byte overshoot and device scopes.

## Blocking finding P2

An empty initialized naming store admits a standard b32 destination. Start with
its default unchecked first-identity checkbox reaches RUN (`I2pVisitActivity:149`,
`I2pController:526`). The worker correctly refuses absent router-root creation
without consent (`I2pWriterOwnership:109`), before writer-v1 exists. Parent RUN
responsibility nevertheless requires that record (`I2pController:861`,
`I2pWriterOwnership:73`), so WRITERS stays blocked. Check Stop or reopening cannot
release the native reservation; later Direct/Tor ownership is blocked too.
Existing-identity unchecked reuse is valid. Existing tests choose first-use
consent or cancel the dialog and miss this sequence.

Required correction: positively admit the no-consent/absent-state refusal before
RUN responsibility, or authenticate a no-writer protocol. Missing provenance must
never waive retirement barriers. Disposable ordinary-package verification must
prove specific refusal, no identity/destination request, naming/preferences
preservation, released ownership, later Direct/Tor acquisition and a separately
consented first I2P Start. Retain unchecked existing reuse and ambiguous-state
refusal. At recording, this check and correction are pending.

Optional: remove/isolate unused config parser/alternate reseed implementation;
consolidate chronological current-state notes. Neither is a blocking finding.


Correction evidence: first-use-2 passes the exact ordinary-package case137.353s;
positive-absence preflight is before reservation/RUN; worker barriers unchanged.
Actual Direct/controlled-Tor native acquisition and real I2P first/reuse/Stop pass,
with malformed-root refusal and preserved names/preferences/identity. Final clean
build/all1046 JVM/lint/all75 runner regressions and packaging pass. This disposition
does not change the recorded REWORK verdict; a new independent review is required.
