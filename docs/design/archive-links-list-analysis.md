# Native archive Links list — implementation analysis

Original status: **feasibility selected; product policy not approved**, 2026-10-07. Requested after
[P-033](../verification/P-033-archive-accessible-activation.md). This note does not
amend [SPEC](../SPEC.md) or approve the earlier
[snapshot-policy proposal](archive-snapshot-policy.md).
The user subsequently authorized the bounded experiment in
[P-034](../plan/tickets/P-034-archive-links-feasibility.md).
After that experiment and two requested design opinions, the user selected uniform
Open online list semantics with mandatory confirmation. The current
[P-035 plan](../plan/tickets/P-035-archive-online-links.md) and
[approved amendment](archive-policy-B-amendment.md) supersede this note's
unselected alternatives. The B amendment is approved and applied to SPEC;
production implementation and verification remain outstanding in P-035.

## Diagnosis and recommendation

The problem is authorization: a WebView navigation request does not reliably tell
pURL which saved element the user selected. P-032 observed overlapping GET-form
and anchor request flags. P-033 did not establish actual WebView accessibility
action delivery, despite working native controls. Neither result establishes that
WebView accessibility is generally broken. More callback or hit-test conditions
would continue building on an unproven premise.

A native list changes that premise. pURL extracts supported anchors from saved
bytes, presents destinations, and creates a browsing request only after native
selection and confirmation. It no longer needs a WebView event to identify a link.
This is a clearer authorization boundary, but adds an untrusted-document parser
and a different interaction model. It does not establish archive rendering
containment, make destinations trustworthy, or fix WebView accessibility.

Recommend a bounded feasibility implementation of extraction and native selection
before committing to this product design. Do not implement a general MIME renderer
or rewrite archives to recover inline interactions. The simpler fallback is
snapshots with no outbound navigation; that is an explicit capability reduction.

## User-visible consequences

Proposed interaction: **open saved snapshot → Links → choose destination → confirm
destination and route → separate browsing viewer**. Back returns to the archive
while its Activity and owned file remain available. Process-death restoration is
additional work, not a property of launching a second Activity.

- In-page network links cannot continue opening directly. Where an activation is
  observable, feedback may point to Links, but must not promise that every input
  method produces such feedback. The persistent Links control must be discoverable.
- The list represents saved markup, not necessarily visible content. It may include
  hidden menus and repeated links, and cannot restore links that were never saved.
  Use plain labels with the destination prominently shown; labels are untrusted.
- Initial scope should be main-document HTML `a[href]` destinations only. Forms,
  resource URLs, refreshes, scripts, frame documents, SVG links and image maps are
  not automatically equivalent. Image anchors need an alt-text or URL fallback.
  Missing support must not be presented as “this page has no links.”
- Preserve source order. If deduplicating, use the complete canonical destination,
  retaining query and fragment; do not merge different actions on the same host.
  Do not replay `ping`, download attributes, target windows or archived form data.
- Same-document fragments must not accidentally become live-site requests. Preserve
  local navigation only where verified; otherwise disclose that limitation.
- A native list can use ordinary Android accessibility controls, but actual focus,
  selection, cancellation, keyboard operation, large text and TalkBack need checks.
  All four shipped locales need strings.

Script disablement, embedded images independent of browsing preferences, and removal
of standalone HTML are choices in the earlier policy proposal. **A native Links
list does not itself require dropping HTML import.** Those consequences must be
decided separately rather than smuggled into a Links implementation.

## Parsing and destination identity

MHT is structured MIME, not HTML with a header to strip. The root of
`multipart/related` is identified by `start`, or the first body part when absent;
searching all parts for the first HTML text can select a frame or unrelated part.
Transfer encodings, character encodings, nested parts and duplicate identifiers
require deliberate handling. Reject ambiguous root selection for indexing rather
than guessing. An HTTP Content-Location can identify embedded bytes without
authorizing a fetch. [RFC 2387](https://www.rfc-editor.org/rfc/rfc2387.html),
[RFC 2557](https://www.rfc-editor.org/rfc/rfc2557.html).

Relative links require the selected root's document location, MIME context and
HTML base semantics. In HTML the first applicable `base[href]` determines the
document base. Outer aggregate metadata, a cache filename and the root document's
location are not interchangeable. Support a documented, tested subset; unknown
or contradictory bases should leave affected links unavailable. An absolute-URL
only experiment can establish the native flow, but is not evidence of complete
archive link support. [HTML base element](https://html.spec.whatwg.org/multipage/semantics.html#the-base-element).

Parse MIME and HTML with suitable libraries, not regexes or injected page scripts.
jsoup and Apache Mime4j are candidates, not selected dependencies. Audit the actual
release for Android/Java 11 compatibility, license, transitive dependencies, APK
cost and enforceable limits. Streaming APIs do not by themselves guarantee bounded
resource use. [jsoup parsing](https://jsoup.org/cookbook/input/parse-document-from-string),
[Mime4j architecture](https://james.apache.org/mime4j/) (the latter site is dated;
it is not evidence of the current release's compatibility).

Resolve and validate once into an immutable destination used by both confirmation
and launch. Only HTTP(S) should enter this browsing flow. Do not dispatch file,
content, intent, javascript, data or other schemes to external handlers. Test URL
parser differences involving whitespace, backslashes, controls, percent encoding,
IDNs, IPv6 and scheme-relative references. Reject embedded credentials rather than
silently changing their meaning. Show the actual canonical host and full URL with
bidirectional-text handling; archive-supplied labels are not identity evidence.

Do not clean tracking parameters automatically during extraction: changing a saved
destination could change its action. Queries/fragments can themselves contain
sensitive values, and a GET may have server-side effects. Confirmation is a user
decision, not a statement that opening the link is safe.

## Bounds and ownership are part of this work

The earlier draft deferred import/resource limits. That is inadequate once this
parser is introduced. Bound raw input, header bytes/count, MIME parts/nesting,
decoded HTML bytes, DOM complexity, links, labels and URL length. Check cancellation
throughout. Select numeric budgets using a representative corpus and resource
measurements before production implementation; do not invent unmeasured safe limits.
Truncation or limit rejection must be visible and distinct from an empty result.
These parser bounds do not bound image decoding or all WebView renderer memory.

Current [import ownership](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java)
copies content-provider imports into unique owned staging files, but loads file
URIs directly. The parser and renderer must use the same stable bytes. Stage file
imports too for the proposed MHT policy, without rewriting the original. If HTML
import remains supported, copying breaks existing relative local-resource behavior;
that needs its own design rather than an incidental change.

Keep P-031's single cancellable worker, no unbounded queue, stale-result rejection
and file cleanup after WebView destruction. Parsing should be a stage of the owned
import operation, not a nested submission to its single worker or an unrelated
background task. Long indexing can delay other transfers; expose busy/cancel state
rather than adding workers to conceal it.

Represent a document generation with its owned file, index and fixed route. A new
import invalidates old indexing results and pending confirmations. Distinguish
loading, ready, empty, unsupported indexing, limit exceeded and failure. A safely
accepted document can remain viewable when indexing fails; malformed format
acceptance and link-index failure must not be conflated. No failure starts browsing.

## Viewer, route and lifecycle consequences

The list does not replace the proposed immutable archive policy.
[WebActivity](../../app/src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java)
currently reapplies browsing settings on resume, and has distinct retained-response,
native-form and HTTP-adapter paths. Archive refusal must precede those admissions
and remain effective through resume/recreation; simply hiding script controls or
blocking one navigation callback is insufficient. Verify popups, downloads and
unrelated local resources as well as HTTP(S) traffic. Preserve Safe Browsing and
avoid claiming that these document controls prove all-process offline operation.

[TorActivity](../../app/src/main/java/crypto/crab/app/purl/tor/TorActivity.java)
currently reads the global route preference for a new viewer. An archive's route
is fixed for its lifetime, so launching a child with just a URL can choose a
different route if settings changed. An internal launch contract must preserve the
parent's route. WebActivity is exported: a freely trusted external “use direct”
extra would introduce a bypass. Evaluate a non-exported internal entry or validated
session authority, retaining the current external-entry routing policy.

Both viewers share process-wide proxy ownership. Preserve leases until WebView
destruction; pausing the parent is not permission to release its lease. Route
conflict or unavailable Tor must fail without direct fallback. Readiness recovery
must not replay a refused destination automatically. Recheck document identity and
route at confirmation, suppress duplicate launches, and retain the parent's file
while the child is open.

The child should start a fresh GET with ordinary browsing controls and its own
required script consent. However, the existing
[cookie handling](../../app/src/main/java/crypto/crab/app/purl/utils/RedirectCookieUtils.java)
uses the shared CookieManager. A separate viewer is **not an isolated profile**:
ordinary cookies may be sent. “No archive body or headers forwarded” must not turn
into “anonymous” or “no cookies.” Do not fetch favicons, titles or reputation data
to populate the list. Extraction and selection need no network or application backend.

## Alternatives and decision criteria

| Approach | Benefit | Cost / reason to accept or reject |
| --- | --- | --- |
| Native Links list | Explicit app-owned selection; testable destination identity | Parser and import bounds, extra interaction, incomplete markup coverage; recommended feasibility direction |
| Snapshot with no outbound links | Smallest navigation surface and implementation | Removes a useful capability; user decision required |
| More callback/hit-test rules | Retains inline interaction | Current evidence does not establish reliable element provenance across input methods; do not keep patching this premise |
| Execute scripts to extract DOM links | Uses a browser-parsed DOM | Conflicts with the proposed scripts-off boundary; reject for this design |
| Rewrite MHT/HTML into app-controlled clickable content | Could preserve inline selection | Adds resource rewriting and rendering fidelity obligations; disproportionate initial scope |

## Ordered feasibility and implementation plan

1. **Corpus and bounded parser experiment.** Use synthetic edge cases plus available
   producer samples with known expected main-document links. Cover root selection,
   Base64/quoted-printable, charsets, bases, entities, duplicates, malformed/nested
   MIME, misleading filenames and explicit limit failures. Never fetch resources.
   Measure dependency and memory cost. Stop if acceptable coverage requires a new
   general archive renderer or unsupported parser controls.
2. **Native selection experiment.** Use known extracted destinations and a local
   observation endpoint. Prove touch, keyboard and actual accessibility activation
   reach the same confirmation and exact request. A successful accessibility API
   return is insufficient. Cover cancellation, duplicate clicks, hidden/image
   labels, large text, empty and partial results.
3. **Select behavior and exact amendment.** Report measured supported formats,
   relative-link coverage, bounds and omitted links. Obtain exact SPEC approval for
   the resulting product changes. The existing draft does not yet specify this UI
   and incorrectly leaves parser bounds deferred; do not treat it as ready to apply.
4. **Write the implementation ticket before production edits.** Define ownership,
   settings, route entry, file lifetime and every error transition. Implement import
   identity and bounded indexing, then native selection, then separate-viewer launch
   and immutable archive policy as explicit components with focused responsibilities.
5. **Validate the complete behavior.** Add meaningful parser JVM tests and device
   checks for mutable-file isolation, provider cancellation, stale completions,
   replacement, pause/rotation/destruction, Back, route changes, unavailable Tor,
   proxy conflict, script consent and shared-cookie expectations. Observe zero
   connections for parsing/list display and refused archive loads, with working
   positive controls; verify the confirmed child request. Exercise existing archive
   transfer, Tor, redirect and debugger regressions, then the full suite, assembly
   and lint using the guarded runner sequentially. Exact limits and compatibility
   claims require evidence, not just passing happy-path tests.
6. **Brief correction check and independent review.** Use the existing fresh Astra
   gate, with no extra pre-review agent. Integrate only an approved implementation.

The initial analysis used current source, recorded P-032/P-033 measurements and the
cited official format/API documentation, without new runtime tests or parser
benchmarks. Subsequent experiment results belong to P-034; neither document changes
production policy or SPEC.
