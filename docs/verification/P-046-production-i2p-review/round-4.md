# Production I2P independent review — round4

- Run `/root/i2p_review_round4`, fresh `gpt-6-astra`, high, no inherited context.
- Full patch ff30a06d9f8c250e92ed2448edef13cf1f2d48c7ddf81f2501ee701352a829e6.
- Three-file delta690ded649c73804092e170468a81c4c1c816a5340d0882ce51405306c01dceaf.
- Verdict **REWORK**, read-only; no device/project/Git changes.

Both previous fixes and exact current device checks are accepted. One P2 remains:
`I2pController:492` acquires naming RouteUse then constructs Preparation from a
captured revocable network fence. `AndroidI2pParentAdmission:125` registers its
network callbacks on another thread; loss/replacement/blocking/metering can revoke
the fence after networkFor succeeds. `I2pPreparationAdmission:36` throws
IllegalArgumentException, but `I2pVisitActivity:209` catches only IllegalStateException.
The Activity completion therefore crashes main and the acquired naming use is
stranded. networkFor holds no construction lock; Activity serial/visibility cannot
serialize network callbacks; the naming observer catch covers posting, not the
later callback. Compiled bytecode confirms the exception types. This integration
belongs to the submitted task, not unrelated initial dirty work.

Expected: visible recoverable refusal, no dispatch/replay, release pre-dispatch
naming ownership. Broadening the Activity catch alone is insufficient. Required
exact deterministic revocation after networkFor and before admission construction
must exercise the actual Activity completion on a disposable device, prove no
preparation/service/native reservation/request, released naming use, preserved
authority/preferences and later explicit recovery. Retain first-use/shared-owner
checks. Reviewer established source/bytecode reachability, not device reproduction.

Reviewer verifies126 source/snapshot/preimages,14 context hashes, exact patches,
shared owner159.714s and first use144.612s XML/APKs, all29 actual/final runtime entries,
all1046 JVM results/build/lint, unchanged75-test runner result. Earlier distinct
gates retain scopes. The read-only stop-between-local-read-phases timing is
explicitly **not another blocker**: a stale completion cannot prepare a router.
