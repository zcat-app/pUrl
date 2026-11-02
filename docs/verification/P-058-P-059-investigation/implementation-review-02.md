# Independent implementation re-review: P-058 / P-059

**Verdict: BLOCKED.** No concrete defect requiring executable rework was established in this snapshot. The revised measurement and child-parameter handling address the observed width failures, and the new native probe is appropriately bounded. V1 remains open: the final paragraph/Down source has not yet passed the required native checks, and the current installed-TalkBack observation is still in progress. Earlier results cannot be promoted to a pass for this snapshot.

## Identity and review actions

- Reviewer: `/root/p058_p059_fix_review`, the same independent fresh-context `gpt-6-astra` / high reviewer for this bounded follow-up.
- Base/HEAD: `9e708f1e149b233f07c72d10abd1e300376e96c0`.
- Diff SHA-256: `a69bf698ba54d5b7998e42b5704fc395d84ff0eda0a6bca025a5f29a4e2b6e0b`, verified against the current worktree and `review-02/identity.json`.
- New `ViewerStateBar.java`: `7343793aae44643ef9640e79adee92984a796ddc6a8d27847b79a3eea5c63c9f`.
- New `I2pPresentationDeviceTest.java`: `8e6ce1bf4532d7d4ad460ce171e5f94b8c9e85e4d834e3e9cde104581fc178f8`.
- Both untracked files were read in full, hash-checked and compared with the explicitly supplied snapshot copies. Rechecked the relevant guide/procedure, tickets, SPEC, changed source/resources/tests and surrounding owner/measurement code. Parsed the four viewer and four Names layouts to verify the complete XML changes, including wide qualifiers.
- Read-only inspection only; no device/ADB operation, Gradle/build, project edit or Git mutation. `git diff --check` passes. This report is the only output file written by the reviewer.

## V1 disposition and exact remaining checks

**V1 remains a validation blocker, not an established current-code defect.** The reachable changed paths include `app/src/main/java/crypto/crab/app/purl/ui/web/ViewerStateBar.java:13` (measure-time composition), `ViewerPresentation.java:677` (newly pinned child parameters), and `app/src/androidTest/java/crypto/crab/app/purl/i2p/I2pPresentationDeviceTest.java:109` (the revised actual keyboard traversal). The four localized `i2p_visit_destination_refused` strings now contain a real Android newline escape after the concise specific lead. These changes require the final runtime result, not the earlier space-separated/other-key input result.

Evidence and counterchecks:

- `native-36-settled` contains a passing Names method but an overall failing run due to I2P layout. `native-36-short-lead` contains the selected passing I2P method at its earlier resource/layout snapshot. Source manifests confirm material differences from this review snapshot.
- `native-30-space` failed both methods: the specific lead exceeded the visible viewport by 2 px, and the keyboard sequence left the Names reading gate closed. Those are retained failures, not current passing evidence.
- `native-30-paragraph-down/run.log` shows rejection by the attached-device ownership guard before guest startup. The copied XML in that directory still contains the previous API30 failures; it is not a new execution of the paragraph/Down source. The implementation document correctly labels the attempt blocked.
- `docs/verification/P-058-P-059-investigation/implementation.md:139` through its current closure section preserves these distinctions and records the selected-phone check as in progress.

To close V1, provide source/artifact-matched passing API30 and API36 results for the final native Names and I2P methods, with the guarded build/lint results for the final executable snapshot, plus the completed selected-phone installed-TalkBack record. Verify Names' initial unread frame, actual IME/input traversal, retained reading, new review/reset, recreation and no Cancel write; verify I2P's compact specific lead, whole commands and complete reachable guidance. Keep both skins and normal/large-text observations explicit. Reconcile the chronological documentation to the final evidence and retain the failures. Any further executable correction requires re-review.

### Clarification: no every-version TalkBack matrix is required

I found **no explicit instruction requiring installed TalkBack to be manually traversed on both emulator versions**. Review-01's checklist was not intended to require the Cartesian product of every input method and API cell. Passing actual API30/36 frame/IME/keyboard/native-accessibility checks, combined with current source-matched Nokia API34 installed-TalkBack traversal in both skins for the affected Names review and I2P notice/control flows, is sufficient for this bounded V1 scope. Record the phone's actual text/profile settings and what was traversed; retain the selected-device qualification. This is a statement of sufficient validation scope, not acceptance of still-pending results or an all-device accessibility claim.

## Executable assessment

- The new bar decides from its incoming measure width and rechecks after MaterialButton's first measurement. All four phone/wide Clear/Zorro viewer layouts use it. Each child's width/weight is reconciled independently of orientation, with no unnecessary setter when already correct. The prior vertical-child negative control fails with expected MATCH_PARENT versus actual width 0; the corrected case and narrow/wide/narrow first-measure tests pass in the recorded host runs. This tests the cause rather than merely repeating the implementation.
- The all-I2P width check preserves the existing Direct/Tor presentation rules and action owners. Existing text sizing, enabled flags, icons/visibility decisions and route authority are unchanged by the new widget. No additional text shrinking was introduced.
- Setup/Create/Add resources remain contextual in all four languages, with Setup opening the existing exact empty-list confirmation rather than accepting it. The full setup/status/consent text remains. The shorter unsupported-URL lead retains the supported URL/port guidance on the next paragraph; the test still demands a complete specific lead and reachable full text.
- The native probe is opt-in, carries the existing ordinary-suite exclusion marker and verifies the owned emulator/API cell. Names uses a temporary no-backup namespace and an initially unused owner; Cancel is checked against original accepted bytes. I2P enters the unsupported-port production refusal with Start/Load disabled, then supplies controlled waiting presentation without issuing a Start or Load. This remains local presentation/input evidence, not router or network verification.
- Inspected the selected host results in `final-caption-qualified` (3 pass), `final-qualified-measure` (2 pass), `final-responsive-host` (6 pass), and `final-bar-reconciliation` (4 pass), and the failing `vertical-child-control`. The latest refusal test has five causes across 64 profile/locale/skin/mode combinations: 320 cases. Historical 256-case results keep their earlier scope.

No additional code-rework finding is reported. No network/router campaign, expanded installed-TalkBack emulator matrix, or C01 work is required by this review. Keep both tickets in review until V1's final evidence is checked; do not record implementation APPROVE or integration from this report.
