---
id: P-039
title: Bounded create-only bookmark transfer
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md#d-1-data-preservation, ../../SPEC.md#d-2-bookmark-editing, ../../SPEC.md#d-3-local-bookmark-export-and-import, ../../SPEC.md#u-1-language-choice]
design_refs: []
---

# P-039: Bounded create-only bookmark transfer

## Problem and evidence

The address book currently exposes a filtered list and manual create/edit/delete,
but no user-selected interchange. The user approved the recommended D-3 amendment
(candidate SHA-256 `e21c425c9c6711a824a242036346f5bb810f1cdfe64d75cc7cbaac8331be774c`)
after approved D-2 integration. This is a selected feature, not a defect claim.
Example: export the entire book despite an active topic filter, then preview a
version-1 JSON file and add only selected new exact URL identities; conflicting
saved records and ambiguous file groups remain unchanged.

## Approach and boundaries

Current ownership: AddressBookActivity reads detached records through UrlRecordDao;
manual edits use original-key create/edit transactions and BookmarkUrlValidator.
AddressBookDatabase owns schema 1. A filtered list is unsuitable as export input,
and updateOrCreate in a loop cannot provide create-only batch atomicity. These are
observed API properties, not a suspected storage defect.

Introduce a dedicated plain Activity and an application-context transfer coordinator.
The coordinator retains a random session token, immutable parsed DTOs, selection and
terminal state, never an Activity, View or managed Realm. One non-Looper worker is
admitted without a queue. It owns provider streams and private prefixed stage files;
all read/write/flush/close work runs there. Cancellation immediately revokes read,
preview and picker authority, requests supported cancellation/interrupt, and leaves
an uncooperative worker occupying its slot until it returns. No replacement worker
starts while blocked. Rotation reattaches without replay; final departure cancels
pre-apply work. Apply crosses a documented cutoff into a short Realm transaction,
which may complete after departure; duplicate Apply and automatic retry are refused.

Use a bounded strict streaming JSON parser with explicit duplicate-name, depth,
member, field and ignored-material accounting. Compare Android JsonReader and a
small pure-Java parser: Android's reader supports bounded streaming but is unavailable
as a real implementation in JVM tests and its leniency/token behavior complicates
strict lexical guarantees. A small purpose-specific lexical reader keeps the exact
signed-long grammar, UTF-8 and duplicate-member behavior testable without a new
dependency. It creates DTOs only for bounded supported fields and structurally skips
unknown values; the 8 MiB immutable stage also bounds reader allocation. Serializer
checks every field and emits bounded UTF-8; no silent truncation or normalization.

Preview classifies all rows against one Realm snapshot. Identical repeated rows
collapse; any invalid/differing alternative with the same string URL excludes its
entire group. Saved equality includes all supported fields and timestamps. Only
valid unambiguous absent identities are selectable. A create-only transaction first
checks all selected identities and validates their immutable values, then inserts;
a new occupancy or write failure rolls back the whole batch. New occupancy causes
refreshed analysis requiring another explicit confirmation. Preview-excluded rows
never become additions merely because a concurrent edit removes them.

Export uses native sorted unfiltered Realm results on one background read version,
checks result count before traversal, and validates/streams each managed row inside
its owning scope. It never copies the entire book first. Only a fully closed private
stage reaches the create-document picker. A native legacy field may allocate before
its byte bound is checked; test this limitation rather than claiming preallocation
protection. No transaction is held during provider I/O. Null/empty optional values,
Unicode and signed-long milliseconds survive; legacy-invalid URL/name rows export
verbatim with a warning, but cannot be imported as new records.

Alternatives rejected: direct provider parsing at Apply rereads mutable content;
per-row upsert silently overwrites/partially applies; UI-owned jobs replay on rotation;
whole-book detached export adds unbounded copying; coupling archive transfer resources
creates unrelated lifecycle dependencies. SAF local-only is a picker request, not
provider network isolation. pURL makes no network or destination-opening calls.
Failure can leave a partial newly created export document; source/preexisting files
are never deleted. No schema, backend, merge, encryption, Undo or cleaning change.

Main risks: parser lexical corner cases, invisible duplicate ambiguity, coherent
Realm export during edits, late occupancy races, provider close failure, blocked
worker admission, stale callback/picker authority, lost commit feedback and accessible
selection/confirmation in every supported locale. Contradictory Realm snapshot or
provider cancellation evidence would require revisiting ownership, not weakening D-3.

## Implementation and test plan

1. Insert only the exactly approved normative D-3 text; document JSON v1 envelope,
   field grammar, bounds and privacy/provider limitations separately.
2. Add immutable transfer records, strict parser/serializer and classification with
   meaningful JVM boundary, Unicode, integer and duplicate-group regressions.
3. Add DAO snapshot/export streaming and create-only transaction APIs; retain schema
   and manual save behavior. Device checks cover reopened values, rollback after an
   early insert, preview/apply occupancy race, unavailable DB and coherent export.
4. Add one owned coordinator with bounded staging, cancellation, token/state gating
   and worker admission; controlled provider device checks cover mutable source,
   size/open/read/write/flush/close/null failures and uncooperative cancellation.
5. Add reachable Address Book import/export screen, recycled bounded preview rows,
   explicit selected count, unavailable/conflict/ignored feedback and four locales.
   Check picker actions/local-only request, rotation/Back/process recreation without
   replay and selected-count disablement. Broader compatibility/accessibility
   investigations are parked by user steering; they are not scope expansion here.
6. Root schedules checks sequentially: focused JVM regressions, debug assembly,
   affected lint, focused guarded device suite and broader affected regressions.
   Perform brief implementer correction check, then root-owned fresh Astra/high
   independent review. No separate pre-review agent; integration is root-owned.

## Acceptance

- [x] Exact approved D-3 and documented JSON v1 limits match implementation.
- [x] Export covers the entire coherent book, preserving exact fields or failing
  before provider output; success includes close, legacy admission limits are clear.
- [x] Import owns immutable bounded bytes, rejects structural failures, explains all
  classifications and ignored material, and applies only a nonempty selected set.
- [x] Create-only batch preserves timestamps and existing records; late occupancy
  causes zero inserts and refreshed explicit confirmation; errors roll back all.
- [x] Worker I/O, admission, lifecycle cancellation/cutoff and stale authority are
  bounded; no automatic retry, replay, network helper or bookmark visit occurs.
- [x] Reachable UI honors all four languages with visible fixed failure messages.

## Implementation record

The exactly approved normative D-3 was inserted without the proposal consequences
prose. `BookmarkTransferRecord`, `BookmarkTransferCodec` and `BookmarkTransferPreview`
implement immutable fields, strict streaming admission and complete classifications.
DAO APIs stream unfiltered export on one native-sorted read version, retain bounded
incoming equality markers for occupancy and perform validated create-only atomic
batch insertion. No schema/manual-edit/cleaning changes were made.

The dedicated Activity is reachable from Address Book, non-exported and localized
in all four existing locales. The coordinator owns one no-queue worker and all stream
close/cleanup. A private full export must finish before choosing a new destination;
import uses immutable staged bytes and never rereads a provider at Apply. UI state is
observed only while resumed. Retained token/selection support rotation, process-state
loss has a no-replay notice, and transaction admission is the cancellation cutoff.
Format details and further token bounds are in `docs/bookmark-transfer-format.md`.

Focused authored checks: codec JVM roundtrip and every structural budget, row-type
continuation and classification; Realm actual rollback/late occupancy/reopen/one-read-
version export/unsupported DB/legacy size; controlled provider immutable source,
blocked cancellation/admission, full closed export, failures and stage cleanup; actual
picker entry with local-only hints and rotation without automatic application. These
were executed by the root-owned serialized check queue as recorded below.

## Verification status

Root ran the guarded opt-in focused runner `.scratch/p039-focused-1.sh --smoke`
through its recorded supervisor. Its Gradle commands use JDK 25, `--no-daemon`,
`--max-workers=1`, `--no-parallel`, the ignored single-class Suite init script, and
`:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:testDebugUnitTest`,
`:app:lint`, then `:app:connectedDebugAndroidTest`. The opt-in Suite is outside
ordinary test discovery and includes the 16 P-039 cases, six manual-edit DAO cases,
seven preservation cases and one legacy-upgrade case. There is no permanent Suite
that duplicates those leaf cases on an unfiltered run.

Focused-3, 2026-10-08 01:13–01:14 UTC, passed assembly, all 228 JVM cases,
lint (zero errors, 272 warnings) and exactly 30/30 expected device identities with
zero failures/errors/skips/missing/extra/duplicates. Root verified raw XML and the
before/after `app/src` identity remained
`7ee5ec1f7d9ae7b337358128f3e8aeb487be0a021463a2a1bcbc5fd81679bb91`.
Receipts, raw results, expected identities and the executed runner are in ignored
original-root `.scratch/P-039-focused-3`. Root separately verified byte-for-byte
approved normative D-3 insertion with no other SPEC changes.

Environment: API 36 x86_64 AVD, hardware Intel rendering, guarded serial build
before emulator start and emulator stopped on exit. Peak cgroup memory was
5,369,311,232 bytes with high=59, max/OOM=0 and minimum host available memory
5,273 MiB; cleanup restored default font/power settings. These local synthetic
results do not establish compatibility on other providers/devices, all-process
offline behavior, actual process-kill commit recovery or broad accessibility.
The missing-session UI case simulates loss of retained state; stream failure cases
combine controlled provider I/O and owned copy streams. All four locale resource
sets and locale attachment were included in assembly/lint; no separate broad locale
or accessibility investigation was selected.

Earlier focused-1 stopped at Android-test compilation on package-private fixture
configuration access, corrected with a test-only model helper. Focused-2 built and
passed all 228 JVM cases/lint but failed four of 30 device fixture cases as diagnosed
below. Focused-3 reran the full exact 30 after the fixture-only correction; this
passing result supersedes the failed fixture result without weakening assertions.
This result applies to the prior source identity above; it precedes the small cleanup
correction described below. Focused-4 then verified the corrected final source.

Final focused-4, raw XML UTC 2026-10-08 01:20:18, passed assembly, 228/228 JVM
cases, lint (zero errors, 272 warnings), and exactly the same 30/30 expected device
identities with zero failures/errors/skips/missing/extra/duplicates. The actual
bounded cleanup/unrelated-cache preservation case passed. Root verified unchanged
before/after final `app/src` identity
`64a23a780f57e77fede07d0f1ce1fd00e4cadfa787747768064d58d876fdcbcb`.
Final evidence is original-root ignored `.scratch/P-039-focused-4`, including raw XML,
`verified-result.json`, `receipt.json` and executed runner/suite inputs. The guarded
5/6 GiB controls remained active; high=1, max/OOM=0, minimum host available memory
5,258 MiB, hardware Intel rendering and owned cleanup, with no host settings changes.
This is the current source verification; earlier focused runs remain historical
diagnostic evidence. Documentation-only bookkeeping after it changes no app source.

## Review and completion

Required focused verification passed on the frozen final source. Status is in-review
pending independent fresh-context Astra/high review and integration. Do not mark
done while those are pending.

Brief implementer correction check: reviewed exact normative insertion, format
accounting and transaction/pre-transaction cutoff against the plan; corrected a
cross-session worker-interrupt risk, prevented newly removed preview-excluded rows
from becoming additions, mapped runtime provider failures to fixed feedback and
kept oversized provider fixture bytes out of Binder transactions. This is an
implementer correction check, not an independent review or runtime proof.

Root's focused-2 verification ran 30 device cases: 26 passed and four new DAO
fixture cases failed. Inspection of the exact compiled transformer jars confirmed
that Android-test managed-field accesses retained JVM `getfield`/`putfield`, while
the production DAO used `realmGet$`/`realmSet$` accessors. The failed reopened read,
concurrent edit, oversized legacy field and null/empty legacy fixture all used direct
managed fields. Test-only correction uses detached `copyFromRealm` for reopened
assertions, unmanaged seeds with `copyToRealmOrUpdate`, and real production DAO edits
for the concurrent fixture (including thread-error capture). Assertions still require
exact Unicode/null/empty/extreme timestamps, full export size refusal and old coherent
export values alongside both newly committed records. This diagnoses the fixture
boundary; focused-3 and focused-4 passed the corrected runtime cases. Production code and SPEC
were unchanged by this correction. No independent review outcome is claimed.

After focused-3, the brief correction check found that the cleanup glob capped
matching deletions but could inspect unbounded nonmatching cache entries. Root
authorized the narrow correction: an unfiltered DirectoryStream counts every entry
up to 64 and checks cancellation before each advance, deleting only the owned prefix
and suffix. Both read/export pass their session into cleanup. The existing actual
export/provider test now uses a small isolated cache through a test-only ContextWrapper
and asserts that the worker removes its orphan stage while preserving unrelated bytes.
No directory abstraction, benchmark, new suite or weakened assertion was introduced.
Production parser/DAO/SPEC remained unchanged. Root reran all 30 in focused-4 after
this worker/test change and verified the exact passing identities. The brief
implementer correction check is complete; app source is frozen for independent review.

## Independent review round 1 and correction plan

Fresh-context Astra/high returned **REWORK** on the first substantive implementation
round. The reviewer verified the exact approved D-3 and 30 device/228 JVM cases, but
demonstrated two reachable blockers; passing earlier checks did not cover them.

1. Unknown strings/numbers/keys were charged, while skipped `true`/`false`/`null`
   and structural syntax were free. A 1,310,854-byte file with 262,145 unknown
   true/null literals (1,048,580 literal bytes) and a valid row was accepted despite
   the 1 MiB ignored-material contract; repeated false literals also reproduced it.
   The cause is asymmetric accounting in `Parser.value`, not a missing file-size
   bound or a reason to weaken D-3. Charge unknown decoded key/string payload plus
   quotes/colon, all number/literal bytes, container delimiters, commas/colons and
   whitespace within skipped values. Retain strict UTF-8, duplicate names, field,
   depth/member/row/file bounds and whole-file refusal. Compare alternatives:
   rejecting unknown fields would change the approved product choice; lower file
   size would mask the accounting error. Correct the existing streaming path.
2. The vertical fixed header/action rows consumed the short screen before the
   weighted RecyclerView. Programmatic performClick proved wiring but not physical
   visibility. Replace the height competition with a simple outer ScrollView and
   fixed bounded RecyclerView viewport; put Apply after the preview so inspection
   and confirmation are reachable by scrolling. Avoid wrap-content RecyclerView
   measurement of 10,000 rows and any generalized header/accessibility framework.
   Preserve token/rotation ownership, explicit Apply cutoff, no replay, SAF and
   atomic selected-only import. User-provided rows remain bounded native text.

Ordered correction/validation plan before coding:

1. Make ignored accounting symmetric in the existing parser and document its exact
   decoded-text/token/syntax charging. Add meaningful literal-heavy and empty-
   structure-heavy unknown-value fixtures with a valid candidate: exactly at the
   aggregate limit succeeds, one byte over rejects the entire file. Retain and
   adjust the existing string-heavy boundary for the newly charged syntax.
2. Change only transfer layout/view identifiers needed for real reachability. Keep
   recycled rows in a fixed 240dp viewport inside the outer scroll container, with
   scrollable counts/actions and no whole-list rendering or new dependencies.
3. Add one focused production-Activity test on root's owned ~800×320dp guest size
   (1400×560px at density 1.75): bring candidate controls into view, use actual
   visible clicks to deselect all (Apply disabled), reselect one and explicitly
   click visible Apply, then verify only that record committed. Straightforward
   recreation/title assertions cover all four existing locales in this same case;
   broad accessibility/compatibility investigations remain parked. Root may add a
   short-screen font-2 repeat if the fixed viewport still warrants it.
4. Freeze, let root run focused JVM/build/lint and all relevant device identities
   sequentially, make the brief correction check, then obtain a fresh independent
   Astra/high review of the corrected snapshot. Record the actual round verdict.

Root relayed the plan and authorized this correction. No separate pre-review agent
or heavy check is authorized here; root owns validation and fresh review.

Review-1 correction source record: ignored-budget charging now covers decoded
key/string payload and quotes/colon, the preceding unknown-member separator, all
literal/number tokens, container/member punctuation and skipped-value internal
whitespace. The original string-heavy exact boundary was adjusted for syntax;
new exact/one-byte-over fixtures cover true/false/null, empty objects/arrays and
objects with null members beside a valid candidate, including the reviewer's
concrete regressions. Full-file refusal retains exact approved SPEC unchanged.

The screen now has an outer ScrollView and a fixed 240dp recycled viewport with
Apply after it. The new method
`BookmarkTransferDeviceTest#shortScreenVisibleSelectionImportsOnlyOneAcrossLocales`
uses Espresso real visible clicks, scrolls bounded rows into view, verifies candidate
name/URL text, deselects both (visible Apply disabled), reselects one, clicks visible
Apply and asserts only that record committed. Four locale title/recreation checks
share that same retained preview, with one picker/provider open and no replay.
It runs normally as the 31st focused case and root separately selects the exact method
on its owned 1400×560px/280-density (800×320dp), font-1 guest profile. No new
production dependency, generalized layout framework, broad accessibility probe,
DAO/schema/provider/ownership change or SPEC amendment was added. Corrected source
is frozen for root checks; previous passing identities/results remain historical.

Focused-5 verified all 229 JVM cases, build and lint (0 errors/272 warnings), plus
the prior 30 device cases. The new 31st case failed in normal portrait after both
real visible candidate checkbox touches, at Espresso's scroll to disabled Apply.
Source `73b8d02a991cd056a60b523f1d014217898860871dc7b58d3959f0755f38ccff`
was unchanged during those checks. It is not a passing corrected snapshot.

Bounded diagnosis inspected the actual cached Espresso 3.7.0 ScrollToAction
bytecode: disabled views are allowed; after requestRectangleOnScreen and idle it
requires 90% displayed coverage. The final screenshot/window artifacts are after
Activity cleanup and do not reveal the failing target geometry. Root authorized
test-only before/failure logging of actual PREVIEW/selection, Apply visibility and
full/clipped rectangles, outer viewport/scroll/padding/child height and focus.
The same real scroll action, selection assertions and touches remain; diagnostic
failure is logged separately and the original action failure is rethrown. No
production change follows from this incomplete evidence. Source is frozen for
root's exact-leaf normal-portrait diagnostic replay before any causal correction.

The exact-leaf diagnostic replay (`.scratch/P-039-reachability-diagnostic-1` in
root's checkout) failed with unchanged diagnostic source
`9885abf9b6b4b65dd560ad220938460ab6e65a00c1c7a95fb24954b82e2b08ac`, one executed
identity, and establishes the cause. Before scrolling: PREVIEW, selected=0, Apply
VISIBLE/disabled/shown, full rectangle (0,1600)-(720,1750), outer ScrollView
height=1600, scrollY=345, padding top/bottom=42, child height=2149, usable window
(0,42)-(720,1558), no focus. After Espresso's one scroll: state unchanged,
scrollY=495, Apply full (0,1450)-(720,1600), clipped (0,1450)-(720,1558).
Only 108/150 pixels remain visible, below the unchanged 90% requirement. The
scroller's own inset padding clips 42px at its nominal bottom after its native
rectangle request. This is a viewport/inset ownership error introduced when the
original padded root LinearLayout became the ScrollView, not a disabled-view or
selection failure. The normal-profile font scale was not recorded; the rectangle
evidence suffices for this diagnosis and root's short profile explicitly uses 1.

Smallest causal correction plan, before source edits:

1. Keep `main` as the existing inset owner on a plain outer FrameLayout; place
   the native ScrollView inside it with match-parent dimensions and a dedicated
   id. The existing Activity listener then pads only the frame. Child measurement
   makes the actual scroll viewport fit inside system bars, so its rectangle
   requests agree with physical clipping. Preserve the inner vertical content,
   fixed 240dp recycled rows and Apply/Cancel placement.
2. Update only the diagnostic's ScrollView lookup to its dedicated id. Keep the
   real scroll, visibility/disabled assertions, visible checkbox touches and
   selected-only transaction postconditions, including four locales. No extra
   scroll, programmatic click, weaker coverage threshold, or font workaround.
3. Freeze for root's exact-leaf normal-portrait replay followed by the owned
   800x320dp/font-1 case; root then runs relevant checks/the exact full identities
   and obtains the fresh Astra/high corrected-snapshot gate.

Alternatives rejected: adding more scroll gestures or lowering Espresso coverage
would hide the physical clipping; changing native ScrollView internals would add
unneeded behavior. One plain container matches the prior inset-owner arrangement.
Risk is altered scroll/restoration geometry on recreation; the retained-preview
locale recreations and normal/short real-touch case exercise it. No parser,
provider, DAO, admission, schema, SPEC or ownership changes are proposed.

Root relayed this causal plan and authorized the narrow correction. `main` is now
the plain FrameLayout inset owner; the match-parent `transfer_scroll` child keeps
the same bounded content. The existing test-only facts now identify the child
scroller and include actual configuration width/height dp, font scale and
orientation, plus successful post-scroll geometry. The prior normal guest font
scale was 2.0 according to root; no normal-font-1 verification is claimed. Source
is frozen for normal exact-leaf replay, then explicit owned short/font-1 replay
and relevant full validation if those pass. There are no other behavior/SPEC
changes or weakened interaction assertions.

The owned short-profile exact leaf failed at the later reselect click, with fresh
XML UTC 2026-10-08T10:09:52 and unchanged source
`223a8166cf7075f990f3c4f03f88ae31391e73d4bc65540dd55fa126c6422026`.
Actual configuration facts are 800x320dp, fontScale=1.0, orientation=2. Both initial
real candidate deselections and all locale titles passed. Disabled Apply is now
fully visible: full/clipped (0,434)-(1400,518), usable outer viewport
(0,42)-(1400,518), height=476, scrollY=637, no scroller padding. This confirms the
inset-owner correction on this profile.

The next `scrollTo` targets the whole RecyclerView and logs "View is already
displayed. Returning." The test then positions row zero at the RecyclerView's top
and only checks nonempty visible intersection before requesting a real checkbox
click. The failed checkbox is enabled, 1358x56px, row-relative y=21px, and fails
the click's unchanged 90% area constraint. The container is 420px tall and ends
at Apply's y=434, so its top is y=14: 392/420px (93.3%) of the container is in the
outer viewport. That satisfies container ScrollToAction while its first checkbox,
derived y=35..91, loses 7/56px above y=42 (87.5%). These row coordinates are
derived from the measured container/Apply geometry and native row padding, not
an independently captured checkbox rectangle. The evidence fits nested viewport
targeting in the test; it does not demonstrate an unreachable production control.

Smallest discriminating correction plan before code:

1. After the existing bounded RecyclerView position request, target the actual
   tagged checkbox with native Espresso `scrollTo` before each actual click,
   rather than relying on 90% visibility of its much larger container. Retain
   candidate text checks, the same 90% scroll/click constraints, all real touches,
   visible disabled Apply, locale recreation and exact selected-only postconditions.
   This uses the native child rectangle request to bring that control into view;
   no manual extra scroll, weakened constraint or programmatic click is proposed.
2. Freeze for root's same short exact-leaf replay, then normal/full relevant
   identities if it passes. Passing the unchanged real click proves the intended
   physical control coverage; failure means collect actual target geometry before
   choosing any production change.

Alternatives: shrink the viewport or alter row padding would perturb production
to compensate for test targeting without evidence; lowering the click requirement
would abandon the review acceptance condition. Actual-control scrolling is a
test-only correction using the existing action, with no new helper/framework or
production/SPEC changes. Risk: native rectangle propagation through both scrolling
ancestors, resolved by root's actual short replay rather than assumed to work.

Root relayed and authorized this test-only plan. The tagged checkbox itself now
receives the existing native Espresso scroll action after bounded row positioning
and before each real click. Brief implementer correction check: all three clicks
retain native 90% coverage, both deselections and disabled Apply remain, reselect
and explicit enabled Apply still require physical visibility, and exact only-one
database postconditions/four locale retention remain. No production/SPEC edit,
new helper, extra manual gesture or test run occurred. Source is frozen for the
same owned short exact-leaf replay before any passing claim or fresh review.

Root's short-2 replay passed the exact single identity
`crypto.crab.app.purl.ui.addressbook.BookmarkTransferDeviceTest#shortScreenVisibleSelectionImportsOnlyOneAcrossLocales`
with fresh XML UTC 2026-10-08T10:20:41 and unchanged before/after source
`b572b0be087fec3abf6e77c09b9a9ee8f19f2354bdf860e9495e14d0cc43a3dc`.
Actual Activity configuration is 800x320dp, fontScale=1.0, orientation=2. The real
candidate controls, both deselections, visible disabled Apply, real reselect and
explicit Apply, four locale recreations and only-one exact database postconditions
all passed on that profile. The same root run passed assembly, all 229 JVM cases
and lint with zero errors/273 warnings. Raw results, verified identity/result and
guarded receipt are in original-root `.scratch/P-039-focused-short-2`. Root reports
owned cleanup, cgroup high=339/max-OOM=0 and minimum host available 5,556 MiB.
This single short-profile result does not claim broad device/accessibility coverage.

Brief implementer correction check of the finished change and actual results:
review-1's parser bypass has symmetric existing-path accounting plus passing
literal-/structure-/string-heavy exact/over-limit regressions beside valid rows;
its reachability blocker has a measured usable native viewport and passing
physical selected-only flow on the requested short profile. The inset-owner and
checkbox-target corrections retain schema/DAO atomicity, provider/staging
ownership, no replay, all original assertions and exact approved D-3. No further
production edit or full implementer review is warranted from the evidence.

Root's final focused-6 run passed exactly 31/31 expected device identities, with
no failures/errors/skips/missing/extra/duplicates, fresh XML UTC
2026-10-08T10:22:55 (receipt start 10:21:14). Assembly, all 229 JVM cases and lint
(zero errors/273 warnings) passed. Before/after app-source identity remained
`b572b0be087fec3abf6e77c09b9a9ee8f19f2354bdf860e9495e14d0cc43a3dc`.
Original-root `.scratch/P-039-focused-6` contains the exact identities, raw results
and verified receipt. Actual Activity diagnostics record **800x320dp, fontScale=1.0,
orientation=2**, despite the nominal normal wrapper; this is not a normal/portrait
verification claim. Disabled Apply is physically fully visible at (0,434)-(1400,518)
inside the measured usable viewport (0,42)-(1400,518). Root reports owned cleanup,
cgroup high=0/max-OOM=0 and minimum host available 5,333 MiB.

An earlier production-exact inset-corrected leaf in original-root
`.scratch/P-039-reachability-corrected-2` ran at 914x411dp/fontScale=2.0 on source
`223a8166cf7075f990f3c4f03f88ae31391e73d4bc65540dd55fa126c6422026`, before
the final test-only checkbox-scroll correction. It is separate historical profile
evidence, not the final-source 31-case profile. No broader profile coverage is claimed.

Final brief correction check reconciles the fresh full result with the passing
short leaf and both concrete review-1 corrections; all intended physical-selection
and immutable/atomic transfer postconditions remain intact. Ticket is in-review.
The entire tree is frozen for fresh-context Astra/high review-2; no review-2 verdict
or integration approval is claimed and no further code/test/host/Git work was done.


## Independent review2 and local completion — 2026-10-08

Fresh-context independent reviewer /root/bookmark_transfer_review_2 ran with
gpt-6-astra at high reasoning effort and returned **APPROVE**, with no blocking
findings or missing required checks. This supersedes the preceding pending-review
record. Both review1 findings are resolved: bounded ignored-material accounting
and short-screen control reachability. The reviewer independently ran 21 exact-source
boundary/reproduction checks and verified all 365 source-manifest entries, the full
patch hash and exact user-approved D-3 insertion.

Reviewed base 1ec51b3d4b1c318e4a94ece3915daf86fb90da26; full patch
cedbc300c788b94d380bdfa7af32e3a1d5e415203a3e65e57b19f2c36b4ad403;
app-source identity b572b0be087fec3abf6e77c09b9a9ee8f19f2354bdf860e9495e14d0cc43a3dc.
Actual verdict/runtime and sanitized raw evidence are retained in ignored
.scratch/P-039-review-2. There is no separate reviewer session UUID exposed by the
collaboration tool; the canonical agent run identifier is recorded above.

Locally integrated at 41b7bf3b80f06ded415ad0678299a5cc3dcfc209 on the original
checkout and local main. Integration verified identical reviewed/tested app source
and exact approved SPEC SHA 046b89742e0ffdc1fbff9b110e5bcfa06567f1b2fb1e6f42384a5074af378ade,
with no intervening executable changes. Final validation is 31/31 exact device
identities and 229 JVM cases, debug assembly and lint with 0 errors / 273 warnings; actual final
UI profile 800 × 320 dp / font scale 1.0 landscape. Owned emulator cleanup completed.
No push, publication or distribution signing.

Broader provider/device coverage, API 26 transfer checks, TalkBack, actual process
kill recovery and normal portrait remain unverified limitations of this bounded
change. Neither the short-screen results nor review imply those broader claims.
