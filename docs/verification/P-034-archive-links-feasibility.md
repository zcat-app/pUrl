# P-034: Archive link extraction and native selection

2026-10-07. Test-only experiment; production sources and SPEC unchanged.

## Outcome

The bounded native-selection approach works on the tested API36 x86_64 emulator.
Touch, keyboard and accessibility node actions each selected an extracted anchor,
displayed its exact destination, and produced the expected local TLS GET only after
confirmation. This avoids using WebView callbacks to classify hyperlinks/forms.
It is not a production viewer, a Tor test, or end-to-end TalkBack validation.

The parser reads a bounded immutable copy, uses MIME root selection and HTML anchor
parsing, and performs no fetching. The supported subset is flat multipart/related
with an unambiguous HTML root. Explicit `start` and first-part defaults work;
quoted-printable/Base64, MIME/HTML charset handling, root Content-Location, first
HTML base, entities, relative/scheme-relative URLs, IDN/IPv6 and query/fragment
preservation have fixture coverage. A real 1985-byte synthetic WebView save from
P-033 extracts one expected anchor from two MIME parts on both JVM and device.

Forms, resources and refresh targets are not listed. Unsupported schemes,
credentials, controls, malformed URLs and fragment-only anchors are omitted.
Unknown/invalid bases omit relative links, preserving absolute supported links.
Hidden anchors remain included; exact duplicate URLs collapse in source order;
image links use alt text. This is saved-markup extraction, not a visible-link census.

## Limits and unresolved cases

Experimental budgets: 512 KiB encoded input, 64 KiB per decoded HTML part, 64 parts,
4096-character MIME lines, 8192-character individual headers, 64 headers per entity,
256 total headers and 16 KiB total header bytes. Mime4j also limits total parts and
nesting; nested multiparts/messages are unsupported by the experiment. Results
reject HTML depth128+, more than4096 nodes or128 anchors. URLs cap at2048 characters
and labels truncate to256. Limit failures do not publish a partial index.

These are fixture budgets, **not selected production import limits**. HTML node
and depth checks happen after parsing; bounded input and a parser stack cap do not
prove a hard heap/CPU deadline. Cancellation is checked during copying, MIME events
and node/link traversal, not inside every HTML parser operation. Provider reads can
still block. The parser is not a complete MIME validator, rendering sanitizer or
security boundary; unsupported producer conventions and browser/parser differences
still require a broader corpus before production use. Main-document anchors only;
no frame/SVG/image-map coverage, visibility calculation or missing-content recovery.

The native prototype uses an ordinary Activity replaced by test controls and a
fixture-only OkHttp client. It does not launch a production child viewer. Parent
file ownership, document replacement, process death, route inheritance/conflict,
Tor readiness, cookies, localized production UI and renderer containment remain
implementation prerequisites. No external producer, API26, ARM, large-font layout
or TalkBack service run was performed. Native ACTION_CLICK is supported here by
observed receipts, not its boolean return alone.

## Recorded checks

- Focused first JVM run:14/0/0/0, XML2026-10-07T14:16:42.607Z. Final complete JVM
  suite:195/0/0/0 (includes those14), run by the guarded runner.
- First device run `local-test-lKWnAkOj`:5 tests / 1 failure. XML14:22:23Z,
  mtime14:22:24.073469Z. Touch/accessibility requests, cancellation and real-archive
  parsing passed. Keyboard opened the confirmation dialog, but Espresso selected
  the background root for its text assertion. Screenshot and exception retained.
  Explicit dialog-root selection corrected that harness error. URL buttons also
  stopped uppercasing text, and row accessibility descriptions gained the URL.
- Final device run `local-test-WBCnCv1g`:**5/0/0/0**, XML14:26:02Z,
  mtime14:26:03.279794Z. Touch, accessibility and keyboard each received
  `GET /chosen?q=1&q=2`; the confirmed URL also contained `#saved`, correctly absent
  from the wire request. Before confirmation the fixture had zero connections.
  Cancel left confirmation false with zero connections. A stale second accessibility
  action was refused by Android and exactly one request completed; this does not
  separately exercise the callback's atomic guard under two delivered callbacks.
- Final saved-archive device extraction logged160ms (single cold observation,
  not a benchmark or upper bound). Failed-source run logged178ms.
- Debug/app-test assembly passed. Initial lint0/268 included a stale dependency
  warning for Mime4j0.8.14. Upgraded to0.8.15. Incremental lint reused the old issue
  despite the new catalog; `:app:lint --rerun-tasks` regenerated **0 errors /267
  warnings** without suppressing any issue. Fresh lint command used JDK25, one
  worker, no daemon reuse, 1536 MiB heap and the same host resource caps.

Both device runs used the official runner copied with only class selection and
bounded synthetic log capture changed. NVIDIA RTX4050 GLES, Vulkan disabled.
Final admission8984MiB, pre-emulator8887MiB, minimum5607MiB; memory-high1965,
memory-max/OOM0. Current-boot health admission passed, and the owned emulator stopped
before further Gradle/review work. No full product device suite was run for this
test-only scope. First failure diagnostics recorded no ANR; a final ANR dump is
not collected on successful runs, so no full-boot absence is claimed.

## Dependency and packaging observations

Only `testImplementation` and `androidTestImplementation` receive jsoup1.23.2 and
Mime4j core0.8.15. Shared `probeFixtures` sources/resources join only those source
sets. Mime4j brings Commons IO2.19.0. JAR sizes:537806,130341,556073 bytes respectively;
these are not installed APK overhead estimates. jsoup uses MIT; Apache components
use Apache2.0. The shipping debug APK's dex contains none of the parser/prototype
class descriptors; the test APK does. No release dependency declaration changed.

The current [jsoup documentation](https://jsoup.org/download) requests Android core
library desugaring. This API36 probe works without a product build change; that does
not validate minimum-API compatibility or waive the documented production setup.
[Mime4j0.8.15](https://james.apache.org/james/update/2026/09/03/mime4j-0.8.15.html)
adds parsing limits; released source/API and transitive POMs were inspected.
The older Apache CGI download page initially returned0.8.14; the
[current download page](https://james.apache.org/download.html) confirms0.8.15.

Raw failed/passing sources, XML, logs and screenshot: ignored
`.scratch/P-034-run-1` and `.scratch/P-034-run-2`. Final lint log:
`.scratch/P-034-lint-fresh.log`. Frozen review packet will retain those alongside
the exact source/diff identities. Fresh Astra/high CLI thread
`01a116c6-5228-7d42-9573-b10b8e13e622` returned **APPROVE**, no blockers or missing
required checks for this investigation. See the
[ticket](../plan/tickets/P-034-archive-links-feasibility.md#independent-review-and-completion)
for identities and the required preservation of the reviewed MIME fixture's CRLF bytes.
