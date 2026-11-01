# P-054 Trusted names controls — 2026-11-01

## Verified problem

The Clear selected-record row contained both **Edit details** and **Replace…**.
Both copied the accepted record into the editing fields; Replace… additionally
focused Destination and scrolled to the draft. A separate **Review Replace**
command validated the draft. Thus the first Replace… could overwrite an edited
Destination, after which the real replacement review rejected an unchanged
candidate. Delete… was also a literal label, not proof of truncation.

An isolated, no-INTERNET Nokia G60/API34 reproduction established that path.
Both skins also correctly rejected unchanged replacements and duplicate Adds,
while a valid changed replacement opened the exact old/new review. The earlier
human click sequence was not instrumented: these reproductions do not establish
which action caused that particular reported Invalid message.

## Correction

- Keep one Edit command, retaining copy, Destination focus and draft scroll.
  Remove Clear's duplicate Replace… shortcut in both base and w600 layouts.
- Use complete localized Edit, Add, Replace, Delete, Accept and Cancel action labels. The adjacent
  explanation says these open review and nothing is saved until acceptance.
- Center wrapped Clear phone action rows; retain wider Clear composition and
  Zorro's full-width commands. Do not shrink text or targets.
- Preserve the existing byte-identical candidate refusal. Its typed unchanged
  reason now displays “No changes to review. Edit the details first.” The naming
  phase remains INVALID, without a confirmation or write. Duplicate/invalid
  input remains rejected. No SPEC contract or routing authority changes.

## Checks and limits

- Six focused actual-Activity host methods passed, including exact store actions,
  responsive command reachability/spacing, the retained Edit entry and
  the new no-op/duplicate/valid-change regression. Their profile loops include
  phone, 200%, compact 320×480 at 200%, and wide layouts. These are host checks.
- All 23 naming-session and 10 naming-store JVM cases passed, including the new
  unchanged-reason regression. Zero failures, errors or skips in these 39 distinct tests across the recorded focused executions.
- Isolated debug and Android-test assembly passed. Android lint passed.
- Nokia API34: 32 combinations passed (two skins × four languages × light/dark ×
  normal/200% text). Exact old/new replacement identities, Cancel for all three
  operations, byte-preserved accepted data, complete labels, no ellipses or
  mid-word label breaks, target height and parent-width bounds were checked.
  The harness invoked actual Activity callbacks; this is not physical-touch or
  human TalkBack proof, a new API30 check, or a process-kill claim.
- Both diagnostic APKs deny INTERNET. Only fresh isolated synthetic naming data
  was used. The ordinary installed app and clipboard were untouched. Font settings
  and the isolated installations were restored after each automated run.

The independent fresh-context Astra/high review (`/root/names_controls_review`)
initially returned REWORK for the missing Clear introduction binding. That finding
was verified and corrected in both Clear layouts; a new actual-Activity test
checks both skins, all locales and phone/200%/wide configurations. The reviewer
verified F1 resolved with no additional source defect and then returned BLOCKED
only for remaining runtime/manual/artifact evidence. The final evidence follow-up returned **APPROVE** for this bounded correction,
with the Clear label-only human-test qualification below. Previous REWORK/BLOCKED
reports are preserved. This is not full P-054 approval.

## Human checks and final restoration

Clear: the user confirmed Edit details, Replace, reading the review and Cancel
worked. The test recorded review opening, return and exact accepted bytes unchanged.
That aggregate later failed when the user misclicked Back in Zorro; its scoped
Clear result is retained, without calling the entire aggregate PASS. Clear's human
check used the F1 layout with longer labels. The only production differences from
the final candidate are the four localized resource files: the final short Clear
label speech was not separately heard by the human.

Zorro: a fresh Zorro-only test used the final short-label APK. The user confirmed
Edit, Replace, review and Cancel were clear and reachable. Its full single-method
run passed and accepted bytes stayed unchanged. Fixtures preselected the synthetic
name but did not automatically focus or activate the tested controls.

Final normal/200% automated Nokia matrices passed 32 combinations on this final
short-label APK, including the displayed explanation and one-word review labels.
Six final host methods and lint passed; the 33 model/store cases passed before the
subsequent resource-only changes, on the unchanged Java model source. These are
39 distinct cases across focused executions, not one new aggregate full-app run.

Ordinary artifact restoration completed: clean debug, unsigned release and lint
passed. Both actual APKs were scanned against 437 test/diagnostic descriptors and
manifest markers, with zero matches. Normal identity, API30 minimum, target36 and
ordinary INTERNET permission are present. All 967 production hashes matched the
final source freeze. This is not network testing. The isolated phone packages
were removed, original font/accessibility settings restored, and the ordinary
installed app and existing test package remain untouched.

The first earlier manual check also remains failed: it ended through normal
Activity finish before Edit, not a crash/timeout; exact control unknown. These
failed attempts have not been erased or converted to passing evidence.

Machine-local evidence: `.scratch/p054-names-fix-20261101/`, including before
snapshots, bounded patches/source hashes, the actual review reports, original
baseline receipts, focused XML, exact APK hashes, native device logs and
`final-evidence.md`. The first host compile failed on an obsolete removed-control
reference; corrected runs passed. C01 stays deferred. Other P-054 scopes and
acceptance/integration remain separate.
