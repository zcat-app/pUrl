---
id: P-037
title: Save bookmark edits atomically and use visible drafts
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md#d-1-data-preservation, ../../SPEC.md#d-2-bookmark-editing, ../../SPEC.md#u-1-language-choice]
design_refs: [../../design/data-and-archives.md]
---

# P-037: Save bookmark edits atomically and use visible drafts

## Problem and evidence

The user explicitly approved the independently reviewed D-2 amendment on 2026-10-08.
Exact proposal evidence in the original checkout is
`.scratch/09-bookmark-proposal-review-1/proposal.md`, SHA-256
`e75a6e6d914d7d046ccec120e3e965b176e8aef03ff33084c3b454b76b7877d4`;
neighboring `verdict.md` records actual fresh-context Astra/high proposal approval.
This ticket implements only the two normative paragraphs of that amendment.
The bounded source analysis is `.scratch/09-bookmark-semantics-analysis-1/report.md`.

Before this change, the detail submitted an entered-URL-only upsert: editing A to unused B
inserts B while retaining A, and editing A to occupied B overwrites B. Copy/Visit
read the detached entry snapshot, ignoring the visible URL. These are inspected
control-flow consequences, not newly executed device observations. A successful
A→B save must instead leave only edited B; an occupied B must leave both original
records and the entire draft untouched.

## Approach and boundaries

The exact URL string is the schema-1 primary key. The Activity owns its four-field
draft, initial add/edit mode and original edit key; Realm operations own independent
instances and return detached copies. All actions remain synchronous UI-thread
operations under the production configuration. Copy performs no network operation;
Visit explicitly opens the ordinary WebActivity under its existing routing controls.

The cause is missing original identity at the Save boundary, not Realm migration.
Use explicit create/edit DAO operations with source/destination checks and mutation
inside one Realm transaction. Same-key edits update; renames insert destination and
delete source in the same transaction. Typed collision/missing-source outcomes remain
separate from sanitized storage exceptions. No schema change is needed. A stable ID
would require a migration without improving this scoped contract; Save As or merge/
overwrite would add unapproved capabilities. General optimistic concurrency and
identical-key delete/recreate detection remain outside scope.

Preserve explicit initial mode across recreation rather than re-resolving an intent
and converting a deleted edit into add. List launches explicitly identify existing
edits; viewer launches may intentionally prefill new drafts. Persist the original
key/name, all four entered fields, initial-load availability and visible feedback
resource IDs in saved Activity state. This preserves draft bytes and localized
errors even when storage changes while away. A rejected initial database remains
unavailable rather than being bypassed through restoration.

URL admission uses a local Java URI syntax check plus host/port authority checks,
including Unicode DNS validation through IDN without substituting its result into
the draft. Admit HTTP(S), DNS/localhost and IPv4/IPv6 with optional port; reject
whitespace, missing/malformed hosts, malformed escapes and unsupported schemes.
No trimming, cleaning, canonicalization, DNS lookup or network validation is added.
Save requires Name; Copy/Visit require only a valid URL, retain edit-only availability,
and do not persist. Delete always targets the original edit key.

Main risks are Realm primary-key mutation/rollback, destination races, stale source
recreation, Android framework restoration ordering, parser rejection of usable raw
Unicode/literal URLs, intent ambiguity, and untranslated failure paths. Preserve
D-1 database/schema/error behavior, nullable historical fields, detached ownership,
shared extras, existing topic trimming and last-successful-Save timestamp semantics.

## Implementation and test plan

1. Insert exact approved normative D-2 paragraphs after D-1; add narrow local URL
   validator and meaningful JVM accepted/rejected raw-input cases.
2. Add create/edit DAO transactions and typed results; preserve current database
   policy and existing preservation checks. Cover same-key, unused rename, occupied
   destination/new-add collision, missing source, exact distinct identities and
   nullable fields. Exercise actual transaction rollback after staged rename changes.
3. Wire detail Save, visible-URL Copy/Visit and localized conflict/missing feedback;
   explicitly retain edit identity, draft and errors across recreation. Mark list
   edit launches so stale rows cannot silently become additions. Keep Delete identity.
4. Add isolated device tests through visible controls for successful rename and list
   refresh, conflict/correction, recreated edit/new modes (including collision and
   write failure), source deletion, visible Copy and captured Visit without writes,
   blank Name and invalid URL, delete original key, and viewer prefilled add behavior.
5. Root schedules debug assembly, validator JVM checks, affected lint and resource-
   aware device checks sequentially after reviewed P-035 integration. Preserve P-008
   and upgrade regressions. Implementer then makes a brief correction check and root
   dispatches the required fresh independent Astra/high implementation review.

## Acceptance

- [x] Same-key edits and atomic unused-URL renames save all fields; timestamps change only on successful Save.
- [x] Destination/new-add collisions and missing sources make no writes and preserve drafts with localized feedback.
- [x] Save/Copy/Visit validate HTTP(S)+host locally and preserve entered URL identity; Name gates only Save.
- [x] Copy/Visit use visible URL without saving, retain existing availability, and Visit remains explicit ordinary routing.
- [x] Draft fields, original identity/mode and failure feedback survive Activity recreation; Delete targets original identity.
- [x] Required independent implementation review and integration are complete (D-1 preservation regressions and required validation have passed).

## Verification

Source implementation has passed the required root-owned validation and is ready
for independent implementation review. Added two JVM
validator tests, six isolated Realm tests and thirteen device UI tests. The UI tests
include all four supported language recreations and rejected-initial-load state;
Visit uses an Instrumentation monitor that captures and blocks the real explicit
intent before viewer/network startup. This proves editor routing/draft behavior,
not runtime viewer traffic. The additional real WebActivity Visit/Back regression
renders locally supplied HTML through a test-only OkHttp application interceptor
that never calls `proceed`, using only a loopback URL with scripts, Tor and Safe
Browsing disabled and restored after viewer destruction. It asserts exact Visit
intent, rendered title, unchanged address-book data on return, all draft fields,
and recreated original-key Save. It tests real viewer return lifecycle without
an external destination; it does not establish general viewer network isolation.
Rollback executes
the production transaction-body mutation inside a real Realm transaction and throws
a synthetic failure after destination creation/source deletion, before commit.
It tests storage rollback rather than simulating filesystem/power failure.

Source checks performed on 2026-10-08: `git diff --check` passed; Python XML parsing
confirmed unique string keys and the added failure/validation resources in en/cs/es/ru;
a direct text comparison confirmed the D-2 body exactly matches the approved two
normative paragraphs. A brief implementer correction check covered original-key
Save/Delete, initial edit/add intent distinction, restored errors/drafts, no raw URL
rewriting, one-transaction source/destination checks, rollback-test ownership and
explicit intercepted Visit. Corrected a test's unattached RecyclerView holder access
and admitted valid zero-padded port spelling without changing entered identity.
Those initial source checks preceded runtime validation; their pending-test state
is historical and superseded by the final results below. Source work remains in
the isolated managed bookmark checkout, with approved P-035 integrated before
validation (merge `3e3ad75`). Root owns all Gradle/JVM, emulator/ADB and heavy
validation; the implementation agent ran only read-only source/evidence checks.
No schema, dependencies, network installs, host settings or release changes.

### Final required validation — root focused5

Evidence is in the original orchestration checkout under
`.scratch/P-037-bookmark-focused-5/`; the source is in the isolated managed checkout.
The root identifies the validated source fingerprint as
`b2b40473001bdef70952c5a280360d20a1c92d4d7c7f2899ec338b1a76169c73`.
This completed run supersedes the earlier compile/task-fixture failures below.

- Debug app and test assembly: passed, `runner-evidence/build.log` ends BUILD SUCCESSFUL.
- JVM report: 222 cases, no failures/errors/skips across `jvm-results/*.xml`, including
  both validator tests. The final runner's unit-test task was up-to-date, reusing
  passed results with unchanged JVM/production sources; Android test fixtures changed.
- Device suite on Medium Phone API 36 emulator: exactly the selected 27 cases passed
  in `device-results/TEST-Medium_Phone_API_36.0(AVD) - 16.xml`. Read-only comparison
  against `expected.json` confirmed no missing, extra, duplicate, failed, errored or
  skipped cases: DAO6 + bookmark UI13 + existing preservation7 + legacy upgrade1.
- Lint: no errors, 268 warnings in `lint-results-debug.xml`. Root compared P-035's
  267 warnings: two changed dependency/tool notices and the absent ignored empty
  v26 mipmap-folder warning account for the difference; no implementation warning.
- Runner: exit0, emulator cleanup complete. `runner-evidence/summary.txt` records
  peak memory5374644224 bytes, high653, max/OOM/OOM-kill0, minimum host available
  5375MiB. The controlled run used host GPU under the existing resource guard.

| Observed acceptance | Evidence |
| --- | --- |
| Same-key and renamed fields, exact identity and successful-save timestamp | DAO same-key/rename/raw-key cases; UI same-key and actual list-row rename/resume |
| Collision, duplicate create, missing source, no-write/draft preservation | DAO conflict/missing/rollback; UI conflict/correction, new-add collision, deleted/stale source and blocked-write retry |
| HTTP(S)+host validation and exact entered URL; Name only gates Save | JVM accepted/rejected authority/Unicode/literal/port/escape cases; UI invalid action and blank-Name clipboard/Visit cases |
| Visible Copy/Visit without saving and explicit ordinary viewer return | Captured explicit intent/clipboard checks and actual locally supplied WebActivity Visit/Back with unchanged records |
| Recreation, mode/key/error/language preservation and original-key Delete | New/edit/conflict/failure/source-deletion recreations, all four locales, original-key Delete and actual Visit/Back/recreated Save |
| D-1 database/schema/detached-data boundaries | Existing AddressBookPreservationTest7 and RealmUpgradeTest1 plus new DAO rejected-database checks |

The rollback probe covers failure before transaction commit, not power loss. The
local viewer probe covers actual return lifecycle with supplied bytes, not general
network isolation. No broad optimistic concurrency, URL canonicalization, persistent
dismissed drafts or new-add Copy/Visit capability is claimed.

### Brief implementer correction check after validation

Compared the finished change against the original analysis, approved D-2 and final
validation evidence. Source/destination checks and both rename mutations remain in
one transaction; missing/conflict results never become storage success or insertions.
The production editor uses only typed create/edit operations; the legacy upsert
remains solely for unchanged preservation tests. Stored/copied/opened URLs remain
entered strings, Name gates only Save, and Delete uses the original key. Explicit
state restores draft/mode/key/errors without re-resolving an edit as an add; load
failure keeps Save disabled. Shared intent extras and all four resource locales
remain present. The final list test exercises the actual row's EDIT_EXISTING extra
and returns to the same list; the live viewer test exercises actual Back. Final
XML coverage matches the acceptance plan and preserves existing checks. No further
source correction or unsupported completion claim was found. This is the required
brief implementer check, not an independent review. Only ticket documentation was
updated after validation; application/test/build/SPEC sources remain frozen.

## Review and completion

Independent proposal approval is evidence for the product amendment only. Required
runtime validation has passed. Fresh-context Astra/high independent implementation
review and root-owned integration remain pending; the ticket remains in-review.
No independent implementation verdict is recorded yet.

### Historical first root validation compile correction (superseded by focused5)

Root's focused runner `.scratch/local-test-OL1K8Prg/build.log` failed at
`compileDebugAndroidTestJavaWithJavac`: an Intent-based `ActivityScenario.launch`
assigned to `var` inferred `Activity`, so the draft accessor rejected the callback
parameter at `BookmarkEditingActivityTest.java:180`. Corrected that launch with the
explicit `AddressBookDetailActivity` type argument. Checked every similar launch:
class-based launches retain their class type, and the edit helper's declared typed
return supplies the generic target. Added the actual local viewer Back regression
described above to cover return lifecycle beyond blocked intent capture.
`git diff --check` passed after source correction; no build/device rerun performed
by the implementation agent. Root owns compilation and runtime revalidation.

### Historical root list-return fixture correction (superseded by focused5)

Root's exact focused4 device XML records 20 passes out of the selected 21 tests;
only `visibleSaveRenamesAndListRefreshShowsOnlyDestination` fails because its list
Activity was already destroyed before the return assertion. The corresponding
Logcat proves the nested `ActivityScenario.launch(editor)` used `0x10008000`
(`NEW_TASK | CLEAR_TASK`) and the original list reached DESTROYED before Save.
This contradicts the test's task-ownership premise, not the production rename flow.
Changed this fixture to click the actual laid-out list row, capture the real child
with an Instrumentation monitor and assert its original URL/`EDIT_EXISTING` extras.
Bounded main actions edit/Save the child while ActivityScenario owns the original
list. The test waits for child destruction and actual list focus/renamed row, then
asserts the same list instance resumed with exactly one destination row. It never
relaunches the list and introduces no production behavior changes. Failure cleanup
finishes the child before closing its parent scenario and removes the monitor.
The root-reported real viewer Back and other twelve UI cases already passed before
this test-only correction; all affected validation remains root-owned.
`git diff --check` passed after source correction. No build, JVM/device execution,
Git mutation or SPEC modification performed by the implementation agent.

## Independent implementation approval — 2026-10-08

Fresh-context independent review returned **APPROVE**, no blocking findings or
missing required checks. Collaboration run ID
`/root/bookmark_implementation_review`, explicitly configured `gpt-6-astra`,
reasoning `high`, `fork_turns=none`; the API exposes this canonical agent ID
without a separate runtime UUID. Reviewed base
`05e5b08a215244189e11e376c32bf9fae2c607b5`, full patch SHA256
`a909fa6fb0da4c31c7103ed3930617352c1ebcf61ab226573f093be8538d0ef8`, source
`b2b40473001bdef70952c5a280360d20a1c92d4d7c7f2899ec338b1a76169c73`,
and approved SPEC SHA256
`f7c369798cc72c957a810c5afbddc96d8b36632d8a6337dbfc0ec601d475124b`.

The reviewer independently verified all351 manifest hashes, patch/source/spec
identities, exact D2 paragraphs, raw27 expected device and222 JVM cases,
assembly and lint0/268. Atomic source/destination checks, rollback, original-key
Save/Delete, draft Copy/Visit, recreation/localized failures and preserved database
configuration meet the contract. No optional follow-up is required for this scope.
Limits remain API36/x86_64, cached unchanged JVM tasks, synthetic pre-commit
rollback and local-viewer return lifecycle rather than general network isolation.
The review used the frozen snapshot read-only, with no Gradle/emulator/network
or source/Git mutations. Actual verdict/evidence are in ignored
`.scratch/P-037-review-1` in the integration checkout.

Executable and SPEC identities remain unchanged after approval; only this review
outcome/integration bookkeeping is added. Root integrates locally; no push.

## Local completion — 2026-10-08

Reviewed implementation was squashed locally at
`9906d066eb18b86e5515c6fd7d3916922474ca83` and local main fast-forwarded.
Integrated executable/SPEC identities exactly match the approved snapshot.
Acceptance, required checks and independent review are complete. No push, release
or distribution signing. This completion bookkeeping changes no executable or
product-spec text.
