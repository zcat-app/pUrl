---
id: P-042
title: Prepare signed and independently verifiable pURL releases from the Android monorepo
status: done
kind: feature
blocked_by: []
spec_refs: []
design_refs: []
---

# P-042: Signed GitHub release preparation

## Problem and evidence

The user selected pURL APK releases from `zcat-app/android`, alongside
`zCatAndroidSamples`, with Obtainium filtering between projects. The repository
currently builds an unsigned ordinary release. `app/build.gradle` has package
`crypto.crab.app.purl`, versionCode 9/versionName 1.1.1, min SDK 26/target SDK 36,
and no release signing configuration. `scripts/test-release.init.gradle` instead
assigns the Android debug key for local non-debuggable instrumentation only.

Read-only inspection on 2026-10-08 found that the current incremental
`app/build/outputs/apk/release/app-release.apk` is signed with the Android Debug
certificate. This is a local test artifact, not a distribution candidate. A
`release` directory name and `debuggable=false` do not identify an authentic release.
The ignored root `purlKeystore.jks` exists; its password, alias, key identity and
exposure status have not been inspected or assumed. No previously distributed APK
was found in the inspected app release/output directories. Old AABs are not proof
of an installed APK's signer or update compatibility.

## Approach and boundaries

Build inputs belong to the selected clean source revision and its reviewed
validation record. Gradle owns assembling an unsigned candidate; the SDK owns
alignment/signing/verification; the operator owns the existing distribution key
and secure password entry; GitHub owns repository-level release metadata and
assets. Signing must never modify the tested input, and publication must use the
exact verified output bytes. Checksums identify those bytes; a certificate digest
identifies the signer. Neither proves privacy, performance, source-to-binary
reproducibility, or absence of a compromised signer.

Choose local SDK signing after an unsigned build rather than adding secrets to
Gradle or GitHub Actions. This keeps existing device-test signing separate and
avoids selecting cloud secret storage or a new signing identity. A pure manual
checklist is an alternative, but the observed stale debug-signed release warrants
a small offline verifier that rejects debug/test manifests, unexpected package,
version or signer and missing native ABIs. A full release framework, CI deployment,
new app-signing key, key rotation and F-Droid are outside this ticket.

The signer fingerprint must come from a trusted existing distribution identity,
cross-checked against a prior APK. A historical exposure finding can invalidate
reuse even when the certificate matches; the history audit owns that decision.
Never derive the expected signer solely from the candidate being verified.
Preserve all project behavior, current SDK/ABI policy and unsigned default build.
Missing signer provenance or old APK blocks actual signing/update evidence, not
documentation and fail-closed verification preparation. Do not request passwords
in chat or log them. No build, signing, tag, push, release or upload occurs here.

## Implementation and test plan

1. Record the current build/artifact/key-presence facts without private material;
   verify current Android SDK, GitHub and Obtainium primary documentation.
2. Write `docs/process/releasing.md`: clean source/version freeze and validation;
   trusted signer provenance and secure interactive signing; native/ZIP alignment;
   package, manifest flags, API range, exact signer and byte-hash verification;
   bookmark/settings-preserving old-to-new update check on an owned device.
3. Prepare one offline `scripts/release-verify.py` verifier, taking explicit APK,
   SDK build-tools directory, expected versionCode/versionName and trusted signer
   SHA-256. It writes an explicit public receipt/checksum only on complete success;
   defaults do not infer trusted signer or claim release readiness. It never signs,
   uploads, builds, edits app data, or accesses a keystore.
4. Record monorepo tag `purl-v<version>`, title `pURL <version>`, exactly one universal
   asset `purl-<version>.apk`, checksum/certificate/notes, and Obtainium title/APK
   filters. Avoid repository-global `/releases/latest` for this multi-app repository.
   Publication commands remain a concrete manual final step after root approval.
5. With root's slot authorization, run lightweight verifier negative cases against
   the actual current debug-signed release and malformed/synthetic inputs. Positive
   signing/tamper verification uses ephemeral synthetic keys only if root schedules
   it. It cannot establish real distribution identity or installed update preservation.
6. Brief correction check, then fresh Astra/high independent review organized by
   root. Integration and any actual signed candidate remain root-owned.

## Acceptance

- [x] A bounded local signing/verification/publication procedure distinguishes
  ordinary unsigned builds, debug-key instrumentation and distribution assets.
- [x] The offline verifier rejects incorrect package/version/SDK/manifest flags,
  debug or unexpected signer, absent ABI, invalid signature and alignment failures;
  final public metadata and checksum identify exactly the verified bytes.
- [x] Monorepo tags/assets and Obtainium filters select pURL, excluding Samples.
- [x] Meaningful planned/actual checks, missing real signer/update prerequisites
  and independent review are recorded without claiming signing or publication.

## Verification

2026-10-08: inspected clean initial Git state at `e5a1b14`; app/build.gradle,
test-release init script, ignored key file presence and candidate manifest/signature.
Read-only SDK Build Tools 36.0.0 inspection found package/version/API/ABI facts above
and actual Android Debug signing on the current incremental release. No key opened,
password handled, build run, signing performed or remote changed at inventory.

Prepared `docs/process/releasing.md`, `scripts/release-verify.py` and its pure
`scripts/release-verify-tests.py`. The verifier never builds, signs, installs,
publishes or accesses a keystore. On root's authorized slot, actual SDK mechanics
were verified using copies of the historical P-036 unsigned artifact and two
ephemeral synthetic keys, not the distribution key:

- 15 pure unittest methods passed, including parser/flag/identity/ELF failures,
  source-byte mutation during SDK checks, existing-output preservation, failed
  alignment and successful receipt/checksum generation. SDK outputs are mocked in
  these control tests; they do not establish cryptographic validity.
- Six real SDK checks passed: synthetic signer A accepted; APK signed with B
  refused when A was expected; incorrect frozen checksum refused; unsigned APK
  refused; byte tampering refused directly by apksigner and by the full verifier
  even with a newly matching byte checksum. No failed case wrote success evidence.
- Synthetic input SHA-256 was
  `d95f277d37eafc5e2bd7a009c746049c37de0997ac169701f033bd5f57559021`, preserved
  P-036 source `8f38c720...`, catalog `8493ef8d...`; it is not a current release
  candidate. Test keys and private copies were deleted; original bytes stayed
  unchanged. UID 1000, 6144 MiB admission, user scope high/max 1 GiB/1536 MiB,
  swap 128 MiB/CPU 100%, Java heap 512 MiB; 11.058 seconds, observed child peak RSS
  129480 KiB. This RSS is not the whole scope peak. No build/emulator was started.
- Current stale local release SHA `775831d3...` was refused as Android Debug
  signed even with that debug fingerprint passed as expected. Read-only manifest
  checks passed, but its Tor ELF64 alignment is 4 KiB and was separately refused.
  Current debug APK native inventory passed 16 KiB ELF64 checks, while its debug
  manifest correctly failed. These are artifact-specific results, not source
  regressions or device compatibility claims.
- Five Obtainium regex fixtures select pURL and exclude Samples, debug assets,
  checksum suffixes and prereleases. This is not an installed Obtainium test.

Evidence: ignored `.scratch/P-042-verifier-1/` contains pure test output, actual
SDK/synthetic success receipt and refusal results, artifact inventory and filter
cases. CLI help and `git diff --check` passed. No real app key used, build/version
changed, tags created, source committed, remote changed or release published.

The user supplied `app/release/` as prior-release location. Both existing AABs
have the same public signing certificate SHA-256:
`90b5e94e6a3cd83188f863ed9b0975e6269b8efcb2d949a82f75d1d1237aa260`.
Their JAR signatures verify; strict verification records self-signed/untrusted
chain and absent timestamp. This public AAB signer may be an upload key and does
not prove an installed APK's signer. Root authorized public-only inspection of
the existing keystore: despite its `.jks` extension it reports PKCS12, one private
key entry, but no certificate chain without secure unlock. Blank stdin only was
used; no passwords guessed, private key exported or Android Studio credential
store read. Its integrity and certificate match remain unverified.

## Review and completion

Implementation and bounded verifier checks are prepared; fresh independent review
and local integration are pending root orchestration. No SPEC amendment is needed.
Actual distribution signing and old-to-new installation remain unavailable until
trusted signer provenance, prior APK and secure operator access are resolved.

### Actual independent review round 1 — REWORK

Fresh `gpt-6-astra`/high, no inherited context, canonical reviewer
`/root/release_preparation_review`, reviewed frozen full patch SHA
`29dbe6551553f1b8a70bcba8d78710c360701c423531d2bfd2b3b5140811f42e`.
Actual report: ignored `.scratch/P-042-review-1/actual-verdict.md`. It returned
**REWORK**, one P2 blocker R1; it did not approve the executable verifier.

The full manifest-range apksigner output can print only the newer v3 certificate
of a valid A-to-B lineage while API 26 authenticates older v2 certificate A.
One printed signer plus valid v2 therefore does not establish one identity across
APIs. A normal B can also hide an Android Debug A from the original subject check.
The ordinary signing instructions do not create a lineage, but external candidate
APKs make this verifier acceptance path reachable. Full-range validity and signer
continuity answer different questions; do not replace one with the other.

Correction keeps complete manifest-range SDK verification and adds an independent
authenticated API-26 check (`--min-sdk-version 26 --max-sdk-version 26`). Both
certificates must match the independently trusted certificate; both undergo the
debug-subject guard. Receipt records the API-26 identity explicitly. Three pure
distinguishing tests were added (different lower signer, hidden debug root, full
range retained); all 18 pure methods pass. The procedure now states Python 3.11+.

Root scheduled disposable SDK lineage discrimination with A/B and Android Debug
A as ephemeral test keys, original-v3 rotation minimum 28. The first repeat failed
on the ordinary same-key positive: the API-26 projection with `-Werr` rejects a
v2 anti-stripping reference to signature-scheme ID 3, although cryptographic
verification succeeds. This failed trial and exact harness SHA are preserved.
A three-case diagnostic established full-range `-Werr` success and API-26 success
with exactly that warning; it did not show an invalid signature. Diagnostic scope
peak was 267427840 bytes, no high/max/OOM events; private files were removed.

The revised lower-API check requires SDK success and permits only the exact single
scheme-ID-3 projection warning when full-range `-Werr` authenticated v3. All other
warning types, duplicate warnings, missing authenticated v3, invalid signatures,
unexpected identities and either debug subject fail. Full-range `-Werr` remains
mandatory; the lower projection supplements it. The receipt records any permitted
warning. This handles an SDK/platform projection artifact rather than weakening
APK signature validity or signer identity.

Final 21 pure methods passed, including unknown-warning/unauthenticated-v3 and
SDK-failure checks. Ten actual SDK observations/checks passed: the previous six
plus both real lineage discriminators and corrected refusals. In each lineage,
the SDK accepted full-range signatures and printed B, while its authenticated
API-26 projection printed A. The exact frozen round-1 verifier wrongly accepted
both with B expected. Corrected code rejected ordinary A-to-B for signer mismatch
and Android-Debug-A-to-B for the hidden debug signer; neither wrote success
evidence. The ordinary same-key positive passed with the narrow projection policy.

Final input remained the preserved historical P-036 unsigned SHA `d95f277d...`,
not a new release candidate. UID 1000, 6144 MiB admission, same 1 GiB/1536 MiB
high/max, swap 128 MiB/CPU 100%, Java heap 512 MiB; runtime 24.593 seconds, scope
peak 759492608 bytes, high/max/OOM events zero, child peak RSS 149236 KiB. All
private test keys/copies were removed and original input bytes remained unchanged.
Evidence and raw diagnostic: ignored `.scratch/P-042-verifier-2/`.

Brief implementer correction checked the warning exception against actual SDK
output, retained full-range verification and independent trust, both debug guards,
no false success receipts, first-failure preservation and scope/key cleanup. No
custom signature parser/library, real key access or product changes were added.
Fresh Astra/high re-review is required; R1 is corrected with discriminating
evidence, but round 1 remains an actual REWORK verdict, not retroactive approval.


### Actual independent review round 2 — APPROVE and integration

Fresh `gpt-6-astra`/high, no inherited context, canonical reviewer
`/root/release_preparation_review2`, returned **APPROVE** for bounded preparation.
Reviewed full patch SHA-256
`1b161be27703b9cd942392727586ce237a91b276822b3c4590184c142ff13b6b`;
correction delta SHA-256
`614530da50cceaf14ad746463f68b076a6f4f027582f6b867903a2d83ca83657`.
Actual report remains in ignored `.scratch/P-042-review-2/actual-verdict.md`.
The reviewer independently verified the 390-file snapshot and evidence hashes,
ran 21 pure tests and assessed the ten actual SDK observations. R1 is resolved;
no remaining blocker was found. Root independently repeated all 21 pure tests.

Only the four reviewed preparation files are integrated in this ticket commit,
with this factual status/review record added afterwards. Parallel privacy, design
and history work is preserved. Completion covers the procedure and verifier;
real distribution signing, trusted installed-APK continuity, exact signed update,
Obtainium runtime checks and authorized publication remain separate obligations.
