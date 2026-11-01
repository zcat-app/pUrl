# P-056 host validation — 2026-11-01

Scope: the `codex/p056-default-browser` continuation based on local main
`9735cf2f45bc0440465a4c1e2e2d9be9fc44f423`, with source adaptations uncommitted.
The preserved `0547aae` checkpoint and its clean worktree are unchanged.
This records host validation only; it grants no Android runtime/full review
approval and does not integrate P-056 into main. C01 remains deferred.

## Commands and actual results

Use the existing pinned local JDK25/Android37.1/Go1.26.9/NDK29 configuration,
Gradle offline, one worker, no parallel execution and1536MiB build heap.
The focused host invocation adds `-PpurlAppearanceHost=true`, with Robolectric
explicitly offline against its already cached SDK36 artifact:

```sh
./gradlew --offline --no-daemon --max-workers=1 --no-parallel \
  -PpurlAppearanceHost=true \
  :app:assembleDebug :app:assembleRelease :app:assembleDebugAndroidTest :app:lint \
  :app:testDebugUnitTest \
  --tests 'crypto.crab.app.purl.ui.P056BrowserActionHostTest' \
  --tests 'crypto.crab.app.purl.utils.ExternalBrowserHostTest' \
  --tests 'crypto.crab.app.purl.ui.web.ExplicitVisitIntentHostTest' \
  --tests 'crypto.crab.app.purl.utils.ViewerDestinationTest'
```

All requested builds, host/unit and instrumentation test-source compilation
passed. Final run:25 tests,0 failures/errors/skips. The UI matrix includes80
geometry scenes across four locales, both skins/fixed modes and five profiles;
it checks the short Browser action, full target/scroll reachability, complete
section text and retained original command ids. Four Zorro cases use actual
route-sheet/inline controls with opposite saved defaults, cancellation and fixed
in-app fallback/preview assertions. Four both-skin cases retain the edited draft
through recreation, refuse empty output and reject action replay. Resolver/entry
checks use synthetic candidates and recorded Intents; they create no real browser,
viewer, route or network request. These checks are narrower than device behavior.

Ordinary `:app:lint` also passed:0 errors,1212 warnings. Compared with main's
recorded ordinary lint, the one new signature is `UnusedResources` on the Zorro
Browser layout. Both Zorro result variants include it, and host cases exercise
its views. Dynamic skin selection prevents lint from following that resource
chain; the warning is retained, not suppressed or claimed fixed. Other warnings
are existing/unchanged source concerns; raw reports remain available.

Both debug/unsigned-release APKs retain the expected normal package and min30/
target36. DEX/manifest scans found0 diagnostic/test matches against441 descriptors;
the production dispatcher is present. The assembled test APK includes
`ExternalBrowserRoutingTest`, proving packaging/compilation, not execution.
All986 production files match the final pre-run source manifest without drift.

## Failure and evidence disposition

The first attempt failed app compilation before tests: the preserved code used
hidden `ResolveInfo.handleAllWebDataURI`. Installed public `android.jar` lacks
that field; installed Android36 sources mark it `@SystemApi`/hidden and expose
the equivalent predicate in `IntentFilter` source. The helper now requests public
resolved filters and uses public category/action/scheme/authority methods. Missing
filters fail closed. Test fixtures were updated to actual filter declarations;
self/default/duplicate/chooser/site-only/exact-URL and fallback assertions remain.
No hidden reflection or feature removal is used.

Attempt1 remains failed. Attempt2 passed its24 methods; an added focused lifecycle
case then produced the definitive attempt3 run with25 methods and complete source
capture, including untracked host sources. No passing aggregate erases the failure.
The artifact inspector initially expected the older `sdkVersion` badging label;
it now accepts the installed tool's `minSdkVersion`, checked against actual
manifest min30/target36. This was an inspection-tool assumption, not an APK defect.

Exact inputs, commands, original logs/XML, source snapshots, source/APK hashes,
manifest dumps and results are retained under the machine-local
`.scratch/p056-host-validation-20261101/`. `attempt3/validated-results.json` is
the current consolidated host result; ordinary lint and its normalized comparison
are separate files. Machine paths/tool locations are not production dependencies.

## Later authorized runtime phase

The user subsequently authorized offline runtime checks. Actual API30/API36
Settings/default-browser, implicit entry, installed-browser handoff/cancellation
and recorded fallback results are in the
[offline verification record](P-056-offline-verification.md). Ordinary artifacts
were cleaned, rebuilt and inspected afterward. The paragraph below records the
host phase boundary; it is not a claim that no later runtime checks occurred.

## Reviewed eligibility correction

The first independent Astra/high review found one permission-eligibility defect,
confirmed with an actual pre-fix API30 empty chooser. The corrected helper and four
new host permission cases passed29 focused methods, zero failures/errors/skips,
plus builds/lint/test-source compilation. Existing25 cases remained. Source and
original results are in `permission-host/` under the offline evidence root.
Subsequent actual API30/API36 protected-handler results and their precise scope
are recorded in the linked offline record. This later run supersedes the original
25-case total for the corrected helper; it does not erase the original evidence.

## Remaining gates at the end of the host phase

No emulator, phone, ADB or network testing ran. Actual API30/current-Android
role selection and implicit link routing, external browser/chooser behavior,
no-browser/removal/cancellation/fallback, adjacent routing/consent and real
keyboard/accessibility behavior still require separate authorization/evidence.
Keep both designs/four locales/normal and200%/compact and wide in that coverage.
A fresh Astra/high review of the full current source and actual evidence remains
pending. Earlier source-only BLOCKED verdicts and P-054 passes do not approve
this changed P-056 tree. Do not merge, push, release or mark the ticket done.
