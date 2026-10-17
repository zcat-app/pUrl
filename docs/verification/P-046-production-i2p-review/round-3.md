# Production I2P review — round3

- Run `/root/i2p_review_round3`, fresh `gpt-6-astra`, high, no inherited context.
- Full126-file patch221d278f50b0d05d1053a4415b7070f22a5014a863583cd18120b98ac51e641e.
- Ten-file delta from round2 c85013090e6eef38e11873223437482fd5f5a3d49152137cce31ce48962ecfc1.
- Verdict **REWORK**. Read-only; no device/project/Git changes by reviewer.

The first-use missing-consent defect is corrected. One introduced P2 remains:
I2pVisitActivity:196 calls readNamingAuthority from the async identity callback
without revalidating shared admission or handling refusal. Two visible screens can
confirm while active=null/namingRead=false and queue identity observations. First
callback takes naming read or creates preparation; second reaches the controller's
throw at97–99 on main, outside the later beginPreparation catch.

Per-Activity serial/reading flags do not serialize screens. Both can stay visible;
executor admits one running plus one queued task; manifest permits both instances.
The shared-owner test starts screen2 only after readiness and misses this race.
Expected: visible bounded refusal or a valid explicit join, preserving the winner
and all retirement barriers. Required deterministic actual-visible-owner checks
cover confirmations before identity completion, naming-read ownership and active
preparation; at most one router/preparation, no uncaught error/replay, preserved
data/preferences and recoverable losing controls. Existing first-use and shared
owner cases must remain. Reachable control flow establishes the defect; reviewer
did not claim a device reproduction.

Reviewer independently verified126 snapshot/baseline/current files,12 context
files, all87 JVM hashes/1046 passing methods, actual first-use137.353s XML, exact29
DEX/native/manifest runtime/final entries, successful clean build and75 runner
regressions. Previous gates retain their recorded limited scopes. This third
consecutive substantive REWORK requires workflow reassessment before patching.
