# P-015 navigation prototype

Status: prototype measured and independently approved as an investigation. Production behavior is unchanged.
See [the ticket](../plan/tickets/P-015-navigation-foundation.md) and
[shared design](../design/navigation-lifecycle.md).

## What this experiment measures

The opt-in `RedirectHandoffProbeTest` creates a separate WebView in an archive-mode
host Activity. It uses the bundled request inspector, production redirect-cookie
policy and controlled TLS destinations. The fixture routes selected SOCKS traffic
to a distinct listener and counts direct connections. No real account is involved.

| Probe | Evidence sought |
| --- | --- |
| Same-origin and cross-origin final GET, direct and SOCKS | Final DOM URL/origin/base URI, relative-resource receipt, exact hop counts, destination-only cookie exclusion, no wire marker, delivered 200/404 metadata and Unicode body |
| Form POST → 303 → GET, direct and SOCKS | Real inspector-captured form bytes, one POST and one final GET; DOM and wire referrer behavior |
| Missing marker and cancelled retained response | Explicit failure without final-URL refetch; retained response closed |
| Unavailable selected proxy | Failure with no fixture HTTP receipt or direct connection |

The prototype uses an expected-target sentinel for its single experimental handoff.
This is not a production navigation registry: it does not solve same-URL replacement,
ambiguous old-document callbacks or a user's later legitimate visit to that target.
Cancellation is injected immediately before carrier loading, not across all request
or stream races. The actual Tor controller and consent UI are not under test.

The form probe deliberately checks a suspected limitation: app-driven navigation
loses `document.referrer` while OkHttp retains the original outgoing Referer. A
passing observation of that difference would not mean correct browser referrer
semantics. An unexpected outcome or inability to intercept a real form is recorded
as a failed feasibility assumption, not repaired by injecting a body or using XHR.

Safe Browsing is disabled and cache mode is LOAD_NO_CACHE in this isolated WebView.
Cache/service-worker interception, Safe Browsing cancellation, history/reload,
provider compatibility, compression/CSP, final non-GET and embedded/script redirects
remain outside this first experiment. No general routing or browser-safety claim.

## Reproduction

The test source is outside normal source sets. `scripts/navigation-probe.init.gradle`
adds it to the test APK only. On a connected dedicated test device, using the
repository JDK and equivalent resource care:

```bash
./gradlew --init-script scripts/navigation-probe.init.gradle \
  :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.utils.RedirectHandoffProbeTest
```

The opt-in script also adds the inspector's existing javac reference jar to the
debug test Realm transformer. Realm 10.19 otherwise cannot resolve the prototype's
superclass: that library is supplied by the application APK and omitted from its
test runtime references. It does not add a dependency, package the jar again, or
disable transformation. Keep this lookup narrow; adding the whole compile
classpath failed in the local investigation. Recheck it when changing AGP/Realm.

On this workstation retain the resource-aware runner. Prepare an ignored copy of
`scripts/test-local.sh` under `.scratch/`, changing only these two entries:

1. Add `--init-script scripts/navigation-probe.init.gradle` to its Gradle array.
2. Replace its smoke class selector with
   `crypto.crab.app.purl.utils.RedirectHandoffProbeTest` (the whole class).

Run that copy with the NVIDIA/Vulkan-disabled environment documented in
[local testing](../process/local-testing.md), using an absolute script path and
`--smoke`. This also runs debug/test assembly, JVM tests and lint before starting
the owned emulator. Keep every memory/CPU/timeout/cleanup guard unchanged. Inspect
all selected device XML results, including failed observations, before conclusions.

## Results

2026-10-03, API 36 x86_64 AVD, WebView 133.0.6943.137, JDK 25 / Gradle 9.8 / AGP 9.4.1.
The guarded final run `75r9Aw3h` completed **4/4 device methods**, zero failures,
errors or skips. Each method contains the explicit cases above; this is not four
independent devices or native Tor circuits.

- Final-GET method passed all four same/cross-origin × direct/SOCKS combinations.
  DOM URL, origin, base URI and WebView URL matched the destination. The relative
  image request reached its new directory/host. Each case had exactly three wire
  receipts: original page, redirected page and relative asset. Original eligible
  cookies were retained within the origin; destination-only cookies were excluded;
  cross-origin final requests had no cookies. No internal marker reached receipts.
  The delivered response metadata retained 200/404 and the fixture header; the DOM
  contained the expected Unicode text. Metadata assertions inspect the response
  handed to WebView, not an independent browser-network status API.
- Actual HTML form submission passed on direct and SOCKS transports. The server
  received exactly one POST with `value=fixture-post`, one final GET with no body,
  and the form/asset requests, four receipts total. No injected body or XHR substitute.
- Both form cases confirmed the limitation: final `document.referrer` was empty,
  while the actual redirected request retained the initial form-page Referer header.
  This is a reason to keep the handoff experimental, despite the passing assertions.
- Missing-marker and cancellation-before-carrier cases returned an explicit failure,
  closed the retained body, and produced only the two already-executed redirect hops.
  An unavailable selected SOCKS endpoint produced no HTTP receipt or direct connection.
- Debug/test assembly and lint passed (zero errors, 265 warnings). The unchanged
  JVM suite was UP-TO-DATE; its retained XML has 69 tests, zero failures/errors/skips.
  The regular 65-method device suite was not rerun: this change adds an opt-in probe
  and passive header observation to the test fixture, with no production edits.

Peak scope memory was 5369495552 bytes; high-watermark events 278, max/OOM 0; minimum
host availability 6876 MiB after launch. The 8 GiB launch guard and 6 GiB scope remained
unchanged. Vulkan was disabled with NVIDIA GLES. The owned emulator stopped and
ADB listed no devices before review. Local evidence: `.scratch/p015-probe-verified/`.

Earlier attempts are preserved rather than counted as passes:

- The first launch was refused at 6325 MiB available; no build/emulator started.
- Three build-only attempts exposed Realm reference lookup issues. Narrowly adding
  the inspector reference jar resolved the blocker; the application was unchanged.
- First device run `O4sdibd1` passed final-GET and unavailable-proxy cases, then
  crashed in cancellation with NetworkOnMainThreadException before the form test.
  Closing an unread OkHttp body can drain a socket. The prototype now closes pending
  responses on a bounded worker, awaits completion and shuts that worker down.
  The full four-method rerun passed. Prior source/XML/logs are in
  `.scratch/p015-probe-first/`.

## Next implementation decision

The first feasibility gate supports continuing a bounded adapter design rather
than committing to a browser transport replacement now. It does **not** support
shipping this experimental client directly.

Recommended next production slice: shared request ownership/cancellation and response
cleanup, reusable by the adapter and debugger, without changing supported navigation
capabilities. Test call-registration/cancellation races, body ownership, stale UI
updates and lifecycle/Tor invalidation. Keep archive handling distinct.

Before integrating a redirect handoff, resolve the measured referrer difference and
verify history/reload, cache/service-worker interactions, same-URL replacement,
marker loss/expiry and production consent/notice/transport-generation integration.
Final non-GET and embedded/script redirect policy still needs an explicit capability
decision if the implementation would restrict it. No new restriction or renderer
replacement has been selected. The existing production origin bug remains open.
