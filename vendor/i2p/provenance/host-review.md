# Independent host-tool review

APPROVE

The frozen host-only transformation satisfies the selected packaging and structural-preservation gate. No blocking correctness, ownership, validation, or scope finding was identified. This verdict covers these exact pinned inputs and this frozen implementation; it does not establish Android verification, crypto compatibility, router lifecycle, network behavior, production integration, or license clearance.

## Identity and scope

- Reviewer agent: `/root/i2p_bc_host_independent_review`; fresh independent context, Astra (`gpt-6-astra`), high reasoning effort as required by the repository reviewer procedure. The parent should record its spawned agent run ID with this verdict.
- Base HEAD independently checked: `cfeb8cbff5bd22f5ccbbc579692e847fc7efa3fe`.
- Snapshot: `.scratch/P-046-bc-relocation-host-4/manifest.json`, SHA-256 `d7754868917841812df3b1feb17806ce14e8a600c4220efee27d46406e038b5a`.
- Read AGENTS.md, docs/process/reviewer-prompt.md, the P-046 selected host acceptance and correction requirements, and relevant SPEC I2P capability boundaries. Inspected complete Java transformer/tests, Python driver/parser, runner, freeze utility, maps/pins/identities, and retained evidence. Other existing repository modifications were excluded.
- No source, Git state, dependency artifact, or existing evidence was modified. Only this requested report was written. No compilation, target class loading, device, crypto, router, or network job was performed by the reviewer.

## Findings

None requiring rework. No unresolved required check for this bounded host slice.

## Evidence and counterexamples checked

The recorded guarded command was:

```bash
bash .scratch/P-046-bc-relocation-host-4/run-host.sh d7754868917841812df3b1feb17806ce14e8a600c4220efee27d46406e038b5a
```

Its retained run is `run-LkBYrsG7`: exit 0; empty compiler diagnostics; 18 named Java synthetic cases passed; independent semantic, array-owner, and ZIP-admission controls passed; four artifacts produced twice in separate directories. The recorded peak cgroup memory was 358,014,976 bytes, with all memory high/max/OOM counters zero. Runner inspection confirms the shared repository flock, memory admission floor, verified cgroup memory/CPU caps, finite scope and command deadlines, fresh owned run directories, and removal of injected JVM flags/classpaths before host compilation/execution. Target jars are parser inputs rather than runtime classpath entries, and no frame recomputation or target class loading is used.

Reviewer repeated the read-only frozen packet/input/tool/provenance verification successfully:

```bash
python3 -I -B .scratch/P-046-bc-relocation-host-4/host.py --manifest-sha256 d7754868917841812df3b1feb17806ce14e8a600c4220efee27d46406e038b5a
```

Reviewer separately hashed all eight derived files against `result.json`; every digest and length matched, including matching first/second artifacts. An independent direct ZIP-payload comparison found exactly 56 changed class payloads and 1,820 unchanged payloads, including 40 resources/manifests. Reviewer also reran the driver's read-only input admission, envelope check, independent class/member/string/payload comparison, declaration/collision checks, and access audit against retained artifacts. Results were 1,836 total declarations, 55 exact mapped declarations, 56 exact changed callers, no full-provider declaration collision, 424 resolved bundled edges, three inherited Enum edges, 19 external public edges, and zero package-access relation changes. The unchanged full BC and original source/header/license bytes passed pinned hash admission.

The preservation argument is composite: exact-name ASM remapping plus inverse Textifier structural/instruction/frame/access/string comparison; separate old-type rejection; raw modified-UTF8 String checks; independently parsed member multisets and public field/method identities; exact unchanged-payload checks; and final declaration/access inventories. Inverse equality alone cannot reject an already-original array owner. The eighteenth Java regression explicitly demonstrates that counterexample and verifies rejection by the old-type guard and actual whole-jar `check`; the other five array mutations retain inverse-semantic refusal. Python uses forward array-owner normalization with multiset comparison, preserving duplicate/lost-edge sensitivity. Literal-only classes and absent-subset provider references are checked as preserved rather than broadly prefix-rewritten.

Reviewer reran the retained independent negatives: under-relocation, over-relocation, access, String and member mutations; traversal, duplicate entries, ZIP symlinks, nonempty directories and digest manifests. All refused at the expected relevant guard. Additional in-memory checks for a missing resource, a malformed changed unaffected class, and an extra output payload also refused. Java synthetic source/evidence additionally covers unknown attributes, signature/service/module/multi-release/resource metadata, collision refusal, borrowed existing output preservation, partial-file cleanup, cleanup identity replacement, input/parent symlinks, and actual deterministic zero-extra writes under UTC/Prague/Los Angeles. The production envelope checker verifies local and central headers; original resources/manifests remain byte-identical.

## Required later gates and limits

No further check is required to accept this frozen host-only slice. Before any broader capability claim or integration, the separately selected Android dual-provider/verifier/digest/ML-KEM/private-worker gates remain unrun for these derived artifacts. This review supplies no evidence of public networking, I2P name resolution, real router readiness, Stop/restart guarantees, Android coexistence, or runtime reflection/serialization compatibility. Source receipt hashing establishes preservation of acquired provenance bytes, not source-to-binary equivalence or an application/release license decision. SPEC continues to leave production I2P unsupported pending separately approved integration.

Optional follow-ups: none required by this review. Any subsequent executable change needs its own checks and independent review.
