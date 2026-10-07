---
id: P-034
title: Test bounded archive link extraction and native selection
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#b-4-url-and-archive-entry-modes]
design_refs: [../../design/archive-links-list-analysis.md]
---

# P-034: Test bounded archive link extraction and native selection

## Problem, domain and choice

The user selected this feasibility work after the P-033 investigation and Links-list
analysis. WebView request flags do not establish whether an anchor or GET form was
activated. P-033's native control worked while WebView accessibility effects remained
unresolved. Choose explicit native selection from parsed saved anchors rather than
adding callback heuristics. Link-free snapshots remain the simpler alternative;
script injection and archive rewriting add different policy/fidelity obligations.

The current importer owns staged content-provider bytes but directly displays file
URIs; current viewers share cookies and process-wide route leases. This experiment
does not change those production paths. Use a test-only Java parser shared by JVM
and instrumentation, test-only dependencies, synthetic immutable input bytes, and a
native prototype installed by instrumentation into a test host Activity. No product
UI, SPEC, global preference, routing or release dependency change is authorized here.

## Risks and uncertainty

MIME root selection, decoding, base resolution and HTML semantics can change the
destination. Restrict the initial supported subset to flat multipart/related with
one unambiguous HTML root and HTML anchors; reject nested messages/multiparts and
ambiguous metadata explicitly. Use library parsers and explicit budgets, not regex
extraction. Unknown bases omit relative targets rather than inventing them. Exclude
forms/resources/non-HTTP schemes/fragment-only anchors. Report omitted links.

Experimental limits are deliberately small fixture budgets, not proposed product
limits. Bound encoded input, headers, parts, decoded root, DOM depth, anchors and
strings; cancellation must fail before publication. Never fetch during extraction.
The native UI holds an immutable result and a selected destination; Cancel sends
nothing and repeated confirmation cannot send twice. Local TLS fixture observes the
exact fresh GET only after confirmation. No claim about production Tor, cookies,
renderer containment, full TalkBack or every external archive producer follows.

## Ordered implementation and tests

1. Audit released MIME/HTML library APIs and runtime requirements; keep dependencies
   in test configurations only. Add a shared test fixture source directory, not a
   shipping parser. Stop if this requires broad build/runtime changes.
2. Implement bounded extraction plus JVM cases for explicit/default MIME root,
   quoted-printable/Base64/charset, relative/base URLs, malformed/ambiguous/nested
   MIME, hidden/duplicate/image anchors, unsupported schemes, credentials, controls,
   limits and cancellation. Include a retained real WebView synthetic archive.
3. Add native Links/list/confirmation instrumentation prototype. Test touch, keyboard
   and accessibility node action through actual controls and fixture receipts, plus
   cancellation and repeated confirmation. Parser runs off main. No WebView event
   or direct callback invocation substitutes for those actions.
4. Run JVM tests, assembly/lint and one focused guarded device class sequentially;
   inspect fresh XML timestamps/counts, renderer and resource evidence. Full product
   suite unnecessary while all behavior/dependencies remain test-only. Reassess if
   native selection still cannot produce observable actions; do not stack workarounds.
5. Report supported subset, measured costs, failures and production prerequisites.
   Brief correction check then fresh Astra/high CLI snapshot review. Only APPROVE
   allows branch commit and fast-forward main; no push. Exact product amendment
   remains a separate user decision after this evidence.

## Acceptance

- [x] Repeatable bounded extraction supports the documented fixture subset and
  rejects/omits unsupported or ambiguous input without guessing or network access.
- [x] Native selection/confirmation produces the exact local fixture request for
  each tested input method; cancellation and duplicate actions behave as recorded.
- [x] Results distinguish feasibility from production/privacy/accessibility claims;
  release code/dependencies and SPEC remain unchanged.

## Verification and review

Measurements complete; independent verdict APPROVE recorded below. See the
[verification report](../../verification/P-034-archive-links-feasibility.md).

First focused JVM run: 14/0/0/0. First guarded device run `local-test-lKWnAkOj`:
5 tests / 1 failure, XML2026-10-07T14:22:23Z, mtime14:22:24.073469Z. Touch and
accessibility produced the expected GET, cancellation sent nothing, and the saved
archive parsed on device. Keyboard opened the dialog (captured Espresso screenshot)
but the text assertion waited on the background Activity root, which lacked focus.
Correct that assertion to explicitly select the dialog root. Also disable the
theme's uppercase transformation on destination buttons and include destination
text in the row's accessibility description. No production code is changed.

Initial lint0/268 included a newer-version warning: the first official download
page returned stale 0.8.14 information. The current Apache page confirms 0.8.15,
whose added total header/part/nesting limits fit the probe. Upgrade the test-only
dependency and configure those limits; rerun all affected checks. Preserve first
source/XML/logs/screenshot in `.scratch/P-034-run-1`. API26/desugaring and complete
producer coverage remain untested production prerequisites, not prototype promises.

Final guarded run `local-test-WBCnCv1g`:5/0/0/0, XML14:26:02Z,
mtime14:26:03.279794Z. All three native input methods produced the expected fixture
GET after confirmation. Complete JVM195/0/0/0; assembly passed. Fresh lint after
invalidating stale analysis:0 errors/267 warnings. Test-only source/dependency scope
confirmed in Gradle configuration and shipping debug dex inspection. No production
viewer integration, broad corpus, minimum-API or full TalkBack claim is made.

Brief correction check: fresh XML counts/timestamps, raw receipts and failure
screenshot checked; first failure/source retained; no success inferred solely from
ACTION_CLICK; ordinary URL case preserved; post-parse resource checks and absent
production controls explicitly disclosed. SPEC digest unchanged. No pre-review agent.

## Independent review and completion

Fresh-context installed Codex CLI `gpt-6-astra`, high effort, thread
`01a116c6-5228-7d42-9573-b10b8e13e622`, snapshot `/tmp/p034-astra-r84pcaiz`:
**APPROVE**, no blocking findings or missing required checks for this investigation.
Reviewed patch `5d93ebd56803b719483fab5c1363353e7cb590f9d1f3201ff776d94542ff33fd`;
approval applies to source aggregate
`eeec430935afd02a9b2b2c6c0b1ae8ebe6905f7b6fd7b04a3b97ea534415243a`.
Reviewer verified all334 manifest files, retained passing sources,195 JVM results,
5 device results, raw receipts, original failure screenshot and fresh lint0/267.
No Gradle/device work was rerun by the reviewer. Optional broader corpus/boundary
tests and production compatibility/lifecycle/privacy work remain explicitly open.

All334 original files matched after review. The textual patch normalized the MHT
fixture while the approved snapshot retained its CRLF bytes. A narrow `.gitattributes`
entry prevents normalization during integration, preserving fixture SHA256
`1cbbadd521649bf57856d0f9add823f22036f8c6c1ba535c3721390e94ca2794` (1985 bytes).
No executable change followed approval; only review/completion records and this
byte-preservation attribute were added. Local branch commit then fast-forward main,
no push. Evidence: `.scratch/P-034-review-1`. Product behavior and exact SPEC amendment
remain a separate user decision; this verdict approves the feasibility investigation.
