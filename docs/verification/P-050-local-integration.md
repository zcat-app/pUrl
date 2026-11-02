# P-050 local main integration — 2026-11-02

The user authorized completion, verification, local integration and done status.
Base is74da8ef; the integration commit is the commit introducing this record.
C01 remains deferred. No network testing, push or release.

## Accepted result

The previously approved afbb874 U-2 native HTML-select-picker limitation amendment
and evidence are composed on current main. The newer P-057 warning text in all
four languages/both designs stays unchanged. Current production Java, layouts,
resources and manifest have no difference from the base. No feature is removed.
The normal app APK remains byte-identical: SHA256
`9be37714c04d0361731bf66dc190b602e00758cc408b62feff4e621675a2a161`.
The executable delta is confined to opt-in Android-test corrections.

Fresh-context `gpt-6-astra`, high effort, `/root/p050_final_completion_review`,
returned **APPROVE** for reviewed tracked diff SHA256
`4191282d5333fb9f217c60dc773c79191954bba98ff54f021201b5579854d90d`
and its explicitly hashed new documents. The [actual report](P-050-completion/final-review.md)
records no blocking finding or required validation gap. Only completion bookkeeping
follows review; the reviewed test code and adopted U-2 section remain unchanged.

## Verification and qualifications

The [current map](P-050-acceptance-map.md) and [reconciliation](P-050-completion/evidence-reconciliation.md)
identify reused UI/copy/TalkBack evidence and genuine new observations. API30/API36
policy checks, cold defaults, rejected-save/real-process restart, screenshots,
finite system recordings and native Recents support the adopted Android-request
scope. API30 failed enclosing runs remain failed; their independently verified
components retain that qualification. No old failed assertion becomes a clean run.

Nokia/API34 confirms actual protected-window state and magnification at1.8957x;
the user confirms readable/reachable controls with one-finger scrolling. Existing
source/state-matched TalkBack observations are reused. Exact phone settings,
personal/test APKs and accepted test-data hashes were restored and verified.

Ordinary debug/test APK assembly, source compilation, lint and11 Store JVM cases
pass; cached tasks remain identified as such. Normal identities and checked
fixture exclusions are restored. No further device campaign follows integration.
System screenrecord is the actual recorder; a separate MediaProjection client,
physical simultaneous split-screen, two-finger pan, all-device/AAA/casting and
protection of the accepted native picker are not claimed. The final review accepts
these exact limits against the platform-request contract.

## Preservation

All29 original unfinished files were backed up and hashed before integration.
Two recovered approved P-050 proposal documents become tracked with identical
bytes. The planning board updates while its original unfinished preamble/suffix
remain unstaged; the other26 original files remain byte-identical. No unrelated
work is staged. The main index is clean; all other worktrees/checkpoints remain.
Raw command/XML/video/hash/restoration and recovery records stay in ignored
`.scratch/p050-completion-20261102/`. No push or release.
