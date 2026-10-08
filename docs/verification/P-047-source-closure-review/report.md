APPROVE — the three-file source-only closure is supported by the retained source and receipts. No blocking findings were found. This verdict does not approve P-047 completion, an Android scanner, a full definition generation, distribution licensing, product policy, or any SPEC amendment.

Review identity

- Reviewer task/run identifier available in this session: /root/scanner_source_closure_review.
- Runtime: gpt-6-astra, high reasoning effort, independent fresh context.
- Base: d2385d2fa7cdce7225a326d4188f84b029fd0dcc.
- Exact reviewed diff SHA256: 4bf84414cb64dcc38984843ec7358d7627302e7ebaa4426fb52fda41a7b43b85.
- Scope: docs/plan/tickets/P-047-local-archive-scanning-feasibility.md and docs/verification/P-047-source-closure/{report.md,manifest.json}, frozen under this packet's snapshot/. Snapshot and live-file hashes matched at review time.
- Read AGENTS.md, docs/process/reviewer-prompt.md, ticket acceptance, SPEC B-4, the entire bounded diff and source report, durable manifest, raw receipts, and relevant exact release/recipe source. Unrelated working-tree changes were left untouched.

Independent checks and evidence

1. Recomputed the packet diff hash and all three file hashes. Recursively checked all 64 manifest entries carrying a path/hash against retained files, including byte lengths: zero mismatches/missing files. Recomputed the 63,702,396-byte official tar SHA256 as 1af1117a228f1b5bc7fa91a0dabc37848a99e7d25188e9be8043332ce721dfd3. Compared all 1,892 selectively extracted originals against their members in that tar: zero differences, 15,215,141 bytes. This is integrity evidence, not independent signature authentication.
2. Checked the frozen Termux commit API receipt, all 13 package-directory Git blob identities, patch helper ordering/substitution, nine patch bodies and sequential log. The log records all nine exit 0 and three fuzz-2 hunks. Independently ran patch --dry-run --batch --reverse -p1 against each exact patch in source-patched/: all nine exit 0. This confirms retained patch effects; it is not a rerun of the complete sequential experiment or an Android build.
3. Read source/CMakeLists.txt, CMakeOptions.cmake, cmake/FindRust.cmake, libclamav_rust/build.rs and pinned Termux recipe/helpers. Required engine libraries, lib-only exclusions, interpreter mode, CMake minimum, optional UnRAR/mspack, offline-but-not-automatically-locked Cargo, explicit API26 versus Termux API24, NDKr29/CMake4.4.2/Rust1.97.1 recipe facts, syncfs API boundary, and the cross-run override caveat are supported. The report does not represent target dependencies or toolchains as built.
4. Independently parsed Cargo.lock (291 packages) and 290 vendored Cargo manifests. Highest declared MSRV is 1.87.0, with the stated Git dependency commits. Checked license declarations and root/component license text, including UnRAR text directly from the retained tar. The report preserves the owner/distribution gate rather than claiming legal clearance.
5. Independently parsed the public certificate with openssl x509 -noout -subject -issuer -dates -fingerprint -sha256. Fingerprint, subject/issuer and validity match. Source/CMakeLists.txt:1050-1089 puts certs inside the non-lib-only app branch. Source/libclamav_rust/src/codesign.rs:567-625 builds its own certificate store and uses detached PKCS7/NOCRL; the signed-file read path buffers input. The report correctly limits these facts and does not claim feed authentication, revocation, or memory feasibility.
6. Source/libclamav_rust/src/cvd.rs:390-479 derives the versioned companion path, rejects invalid signatures, and blocks legacy fallback when requested. Source/libclamav/cvd.c:419-459 and 481-525 pass CL_DB_FIPS_LIMITS through to this CVD verification. Source/libclamav/clamav.h:168-170 explicitly documents the additional .fp/MD5/SHA1 policy effects. The proposed later immutable-CVD verification and load-policy distinction is accurately presented as design/testing work, not a proven integration.
7. Source/libclamav/clamav.h:956-959 distinguishes new callback abort from legacy pre-scan skip/clean at :1012 and :1052; :1212 states progress return values are ignored. The report does not turn a callback declaration into cancellation/process-retirement proof.
8. git diff --check passed. The new report and manifest paths resolve; acceptance still leaves actual API26 JNI/packaging, full-generation resource/runtime checks, owner decisions, and explicitly approved product/spec behavior unchecked. No production code or SPEC change belongs to the reviewed diff.

Required checks still missing

None for this bounded source-only receipt gate. For the broader P-047 work, the following remain required and unverified: pinned installed cross-toolchain and target dependency closure; API26/ABI/ELF/APK/runtime proof; harmless tiny-rule scanning; exact full-generation external-signature authentication; resource, coverage, cancellation, crash and isolation measurements; owner acceptance of license/distribution/threat/freshness/resource policy; and explicit SPEC amendment approval before production integration. This review performed no install, network fetch, native compile, downloaded-code execution, emulator operation, scanner run, or definition acquisition.

Optional follow-ups

No additional work is required to approve this packet. Record this verdict and its exact identity in the ticket without checking off broader runtime or owner gates. Existing historical wording about earlier unfetched artifacts is adequately qualified by the follow-up section and did not affect the source-only verdict.
