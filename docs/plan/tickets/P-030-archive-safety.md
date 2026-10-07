---
id: P-030
title: Establish native archive capability and the import/export repair plan
status: done
kind: investigation
blocked_by: []
spec_refs: ["../../SPEC.md#b-4-url-and-archive-entry-modes", "../../SPEC.md#b-2-no-direct-fallback-from-tor", "../../SPEC.md#b-3-viewer-controls"]
design_refs: ["../../design/data-and-archives.md"]
---

# P-030: Archive capability and ownership investigation

## Scope and current state

P-029 was integrated at `a624fe4`. This ticket investigates native MHT capture,
script/image behavior and import paths before choosing archive policy or repairing
import/export. It adds test-only fixtures; production sources and SPEC are unchanged.
The corrected matrix passed 3/3 in `local-test-0VoCr17t`. The final compatibility
correction to the test stream reader also passed 3/3 in `local-test-SpiSecoj`.
Independent Astra review approved the investigation; local integration follows this record.

The user requested optional archive JavaScript controls (allow/disable/ask, initially
off), with a two-setting fallback if detection is impractical. Research authorization
does not select that feature or the snapshot recommendation. The user has agreed that
confirmed archive links may open a new browsing screen inside pURL, with normal Tor/
JavaScript controls and Back returning to the archive. The broader exact SPEC proposal
below remains unapproved. Do not treat general continuation as permission to edit SPEC.

## Acceptance and exclusions

- Compare identical HTML and MHT bytes through production file/content import paths,
  with page scripts on/off and a valid HTML script positive control.
- Independently vary page scripts and automatic images when reopening real MHT output;
  use visible image pixels and a fresh Activity/WebView/file URI for each cell.
- Save a synthetic live page through the production WebView and inspect actual MIME
  for original code, handlers, generated DOM, image parts and input values. Reopen
  in a new viewer; a retained title alone is not evidence of script execution.
- Record provider/version, source changes, failed hypotheses, XML counts/timestamps,
  build/lint evidence and limits. Obtain the independent review before integration.
- Finish with an actionable ownership/policy plan, not an unmeasured privacy promise.

Excluded: production behavior changes, a content detector, new archive formats,
extraction/rewrite engines, developer flags, broad network-containment claims,
ordinary-browsing image policy, retention changes and unsupported-provider guarantees.

## Domain and causal analysis

`WebViewExportActivity` owns picker callbacks, dialogs and stream copying.
`WebActivity` owns the WebView, Tor route/script decisions, deferred imports and
request cancellation. Content imports copy on main into a `.mht` cache file; file
imports retain their URI. That distinction changes format handling. A new WebView
does not necessarily isolate repeated loads at the same archive URI.

Two root problems are separate:

1. **Operation ownership:** input/cursor/output lifetime spans picker, copying and
   asynchronous save completion without one owner. Source inspection found UI-thread
   copies, unclosed streams, stale completion risks and provider-controlled private
   filenames. Export opens a destination before save completion; file-scheme export
   has no callback result. Picker cancellation is reported as a permission error.
2. **Document policy:** import mode inherits browsing JavaScript settings, which also
   toggle images, DOM storage and network blocking. `isImport` stays true after a
   live link loads. A script permission would therefore affect more than scripting
   unless the document policy is explicitly separated.

The initial assumption that saved pages need their original JavaScript was not
established. Capture, engine execution policy and application permission are distinct:
rendered DOM may survive while source code does not; a file can contain script markup
that its renderer refuses. Conversely, a blanket claim that all MHT scripts can never
run is unsupported. Inspected upstream Chromium has a disabled-by-default
`kMHTML_Improvements` path allowing scripts; it is not an exact APK source match.
The measured provider/fixture is the runtime evidence.

A 17-case offline marker probe showed common MIME/encoding detection is possible but
missed nested data-HTML and unresolved child content; JSON scripts are a false positive.
It is not a safety classifier. Always ask does not require detection: permission can
be requested for every archive. A toggle still needs useful supported execution.

## Chosen investigation and alternatives

Use three bounded instrumentation methods with fixed synthetic provider resources
and an in-process HTTP fixture. The production import callback is exercised, while
an isolated ordinary WebView measures script/image settings independently. Save runs
on the UI thread; file reads and callback waits run on the instrumentation thread.
Page-owned title changes establish script execution; screenshots establish images.
No app-injected JavaScript is used as execution proof.

Alternatives considered: adding a detector/settings screen first would assume the
capability; extracting MHT changes origin/resource/security behavior and cannot
recover omitted code; an engine/format migration is a separate product project.
The small native matrix directly discriminates the uncertainty.

Risks and controls:

- Preserve production Tor, inspection and script consent; fixtures set/restore direct
  client and preferences, and close Activity scenarios.
- Test provider exposes only two fixed payloads, never arbitrary files/caller content.
- Imported staging and test files are deleted only after their viewer closes.
- Bounded main-thread actions avoid whole-app idle polling. Save/render waits have
  deadlines; no UI thread waits on a latch.
- Source/target identity must not contaminate matrix cells. Identical bytes at unique
  archive URIs isolate the discovered reuse effect.
- In-process HTTP observations do not establish native network isolation. MHT script
  behavior is recorded rather than assumed to be invariant across providers.

## Results and failed hypotheses

See [the verification record](../../verification/P-030-archive-capability.md).
On API 36 / WebView 153.0.8010.36:

- Real exports omitted original inline/external code, JSON script elements and onclick
  handlers. Scripts-on capture retained generated DOM and an SVG part; scripts-off
  capture retained original DOM and no image part. The original input value survived,
  its runtime replacement did not. This is not a sensitive-data-removal guarantee.
- Archived images rendered with scripts off when image loading was enabled.
- HTML file import executed with scripts on. Identical content-provider HTML was
  staged as `.mht` and lacked the page sentinel. MHT loaded through both paths but its
  page script did not execute; Chromium logged a sandbox denial.
- Fresh reopening cannot restore source or resources omitted during capture.

Three early runs each had 3 tests / 1 image-control failure. Initially attributing
this to hand-built MIME was incorrect: real output failed too. The discriminating
third run showed images-on first = 4821 green samples, images-off = 0, subsequent
images-on at the same URI = 0, identical bytes at a fresh URI = 4821. Thus a new
WebView alone did not isolate cells. The precise engine cache mechanism is unknown.
The final matrix gives each cell a unique URI, retaining image-positive assertions;
there is no production cache-clearing workaround. Failed sources/XML are preserved.

Memory refusals at 5844 MiB and after build at 5768 MiB produced no device results.
The 6144 MiB guard was retained. The later run admitted with over 9 GiB and passed.
JVM 171/171 are unchanged cached results; runner JVM tasks were up-to-date. Lint is
0 errors / 267 warnings. No full suite, release, other provider or native traffic
matrix was run for this test-only investigation. These are required for affected
production changes, not claimed as completed here.

## Independent research

User-requested Claude Code consultation succeeded on 2026-10-07: fresh session
`8c0619d9-c2d0-4598-9a18-ecc1163f74ac`, returned `claude-opus-5-5`, high effort,
exit 0, `is_error:false`, 304.19 seconds. Tools were disabled; a scoped code/evidence
packet was supplied on stdin through per-command host execution, with existing auth
and a 600-second timeout. No persistent network configuration changed. Earlier DNS
failures returned no opinion.

The researcher confirmed settings/ownership coupling and identified that the previous
HTML/MHT test varied both format and import path. It recommended snapshot mode.
We retained the recommendation as unapproved and qualified broad claims about all
providers, field trials and preservation of sensitive state. Its source discussion
relied on the supplied packet; this was not an independent web search or review gate.
Receipt/report: ignored `P-030-claude-host-fcf3ff11-19ec-4ba7-af55-2aecf22bc15d`.

## Next implementation plan

1. Repair ownership under the existing product policy: one bounded worker and an
   explicit operation identity across copy/save/completion. Close streams/cursors;
   use unique owned staging paths; provider labels do not select filesystem paths.
   Invalidate on destruction/leaving an active operation; preserve legitimate picker
   return. Stuck provider I/O must not create accumulating workers or queued jobs.
2. Import-file ownership lasts through deferred route/consent decisions until WebView
   destruction. Reject stale UI completions. Export reports success only after close;
   cancellation cannot promise rollback for arbitrary document providers. Preserve
   existing private exports unless a retention change is approved.
3. Prove behavior with a gated provider: responsive UI, cancellation, stale results,
   null/open/read/write/close failures, malicious/duplicate names and actual round
   trips. Then affected Tor/native-form/debugger cases, JVM, assembly/lint, full debug
   suite, brief correction check and fresh Astra review. Integrate APPROVE only.
4. Implement the separate archive document policy only after exact SPEC approval.
   Ordinary browsing image behavior also needs explicit consideration: changing archive
   rendering cannot recover images not saved, and export must not silently fetch them.

Topic 06 is not complete merely because this investigation finishes. Ownership and
any selected policy changes remain separate production work.

## Original policy amendment — superseded, not approved

The user requested independent assessment instead of approving this text. The
[revised proposal and verified feedback](../../design/archive-snapshot-policy.md)
supersede it. The original is retained here as assessment history; neither version
has changed SPEC. P-031 ownership repair is now integrated separately at `6be43f8`.

No edit to `docs/SPEC.md` is authorized by this proposal. If selected, append this
sentence to the first paragraph of B-3:

> Imported archives use the separate document policy in B-4.

Replace B-4's current paragraph with:

> Opening the viewer with a URL selects browsing. Opening it without a URL selects
> archive import. Preserve MHT import/export. Imported MHT archives are displayed
> as local snapshots: page JavaScript stays disabled and archived images may be
> displayed independently of ordinary browsing preferences. Archive viewing must
> refuse HTTP(S) resource loads through both WebView and the application's HTTP
> adapter. Following an HTTP(S) link requires confirmation and opens a separate
> browsing viewer using the selected route and ordinary browsing controls; Tor
> readiness and no-direct-fallback requirements in B-2 still apply. Recovery never
> follows a refused link automatically. Explain that saved pages may omit content
> and cannot restore scripts or resources that were not saved. Other import formats
> are unsupported. Import limits remain proposed work in the data and archive design.

This does not change ordinary browsing's image policy, relax any P-028 route lease,
claim protection of the unmeasured system-service paths in B-2, or authorize deleting
existing persistent private exports. Implementation must validate the stated archive
network boundaries before claiming completion. Alternative: do ownership/reliability
repairs under the existing policy and defer the above change. A supported interactive
archive format remains a separate capability choice.



## Review and integration

Brief implementer correction check: production/SPEC untouched; new provider bounded;
all result claims limited to supplied fixtures/provider; failed runs retained; test
stream reads use an API-compatible bounded loop. Final focused verification passed;
independent Astra/high review approved. No pre-review agent.


Final source validation: `local-test-SpiSecoj`, 3 tests / 0 failures / 0 errors /
0 skipped; XML timestamp 2026-10-07T08:59:29, file mtime 2026-10-07T08:59:30.416112Z.
Raw observations and saved MIME were decoded again with complete record counts.
Assembly/lint passed (0 errors / 267 warnings), JVM171/171 up-to-date. Emulator
cleanup completed, no max/OOM events. No production policy or SPEC edit is included.


### Independent review — APPROVE

Fresh-context Codex CLI `gpt-6-astra`, high effort, thread
`01a11599-0f73-7d93-9861-fab3e15d7b7f`, returned **APPROVE** with no blockers or
missing required checks for this investigation. Reviewed base
`a624fe4506a654e089b4ffa326820e283abf17db`, patch SHA256
`f7c1529e42ce809856979f3a002d6c0a66955d9f947963d66f50b2fa00afac83`.
The reviewer independently decoded MIME and checked fixture/control reachability.
Original source/docs hash was unchanged throughout review. Verdict and packet:
ignored `.scratch/P-030-review-1/`.

Optional follow-up: assert images-disabled outcomes if promoting these observations
to permanent cross-provider regression requirements. Current investigation records
those negatives without fixing a provider-dependent result as a universal contract.
The verdict does not approve the proposed SPEC amendment. Production ownership repair
continues as P-031; topic06 remains in progress. Integration is local, with no push.
