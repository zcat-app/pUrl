# P-050 reassessment on integrated main — 2026-11-01

This is investigation evidence, not feature acceptance or a production repair.
C01 remains deferred. Nothing is merged, pushed, released or posted upstream.

Subsequent user decision: the [narrow U-2 additions](../design/P-050-webview-popup-scope-proposal.md)
were explicitly approved and adopted, with a clearer four-locale warning. This
does not change any measurement or turn the native-picker exposure into a
protection pass. See the [current acceptance map](P-050-acceptance-map.md) for the
authorized follow-up and remaining full-ticket gates. The measurement-phase
source identities and unchanged-source statements below describe that earlier
checkpoint, before the separately recorded four-resource notice change.

## Baseline and authorization

The canonical main commit is `0e88e55b8959e0e7395fa8abf1c874f18bb01658`,
including P-054's Clear/Zorro designs and P-056. No canonical P-050 branch existed
to rebase, so `codex/p050-reassessment` was created directly at that commit in
`.scratch/worktrees/p050-reassessment`. All 986 production files were compared
by SHA-256 before the excluded diagnostic was added. Old UI files were not ported.

The user authorized investigation before production coding, internet research and
a narrow public-page check such as `https://zecsite.org`. The only selected live
page was that site; no Tor/I2P/VPN or network-privacy suite was run. The native
picker control uses inline HTML with no server or external resource. Measurements
use an isolated debug identity on the resource-guarded, read-only API 36 emulator;
they do not touch the Nokia or an existing pURL installation.

Local evidence root: `.scratch/p050-reassessment-20261101/` in the original pURL
workspace. Diagnostic Java and manifests are admitted only by its opt-in init
script. Production source and SPEC are unchanged.

## What the old failure actually shows

The reviewed WebView 155 archived evidence is
`.scratch/P-050-capture-runtime-run-nc1frhi_/phase-fresh-popup1/`.
Its `synthetic-png/html-select-on.png` blacks out the Activity and page while the
separate native multi-select dialog remains readable. The ON matching-edge ratio
was 0.9553411932833155, against a stable OFF positive of 1.0, with Activity secure.
That is a popup exposure, not evidence that the whole page ignores FLAG_SECURE.
The archived screenshots show the old UI and must not be presented as a new build.

## Current-main page result

`current-main-attempt4` ran the actual current `WebActivity` against zecsite.org
with scripts off, Direct selected, normal text and light Clear/Zorro. The title
was `zecsite: choose a theme`. Saved OFF images visibly contain the site's heading
and theme links within the redesigned app. The tested viewport was 320 dp wide on API 36 with System WebView
133.0.6943.137 (recorded by WebViewFactory in the connected logcat). Current app
source does not mean the provider is the newest available version; the archived
155 finding remains separate evidence.

| Surface | OFF/repeat matching edges | ON matching edges | Result |
| --- | ---: | ---: | --- |
| Clear page body | 1.0 | 0.0 | Protected in this cell |
| Zorro page body | 1.0 | 0.0 | Protected in this cell |
| Inline ordinary system-WebView body | 1.0 | 0.0 | Protected in this cell |

The actual Activity flag was secure for each ON capture. The public-page method
passed; the separate picker method stopped at its accessibility-control locator,
so that run is **2 tests, 1 failure**, not a complete P-050 pass. Screenshots are
under `current-main-attempt4/images/`; the connected XML and logcats are retained.

Earlier attempts are retained without promotion: attempt1 could not execute the
copied runner; attempt2 passed the page method but lost image export and failed a
blank inline reference; attempt3 had blank references and failed both methods.
Starting protection OFF before renderer creation, waiting for focus and requiring
real glyph edges produced the valid attempt4 references. This corrects the
measurement protocol; it does not prove why every earlier screenshot was blank.
Neither title/progress nor a blank screenshot alone establishes protection.

## Fresh native-picker result: exposure reproduced

`current-main-popup-attempt6` reached the actual native multi-select dialog using
the control's observed accessibility bounds. On this provider, its HTML control
is exposed as `android.widget.ListView`; the preceding attempt 5 retained the
locator failure and hierarchy that established this. No guessed coordinates or
page-script clicks were used. JavaScript remained disabled throughout.

The inline body again had OFF/repeat 1.0 and ON 0.0. The newly opened native
dialog's OFF/repeat positive passed the unchanged >0.9 threshold. After protection
was enabled, its measured option text retained **0.9522031366691561** matching
edges. Activity window id 9 was secure; the native option belonged to distinct
window id 11. The final capture assertion therefore **failed**, as it should:
1 test, 1 failure. It is not a feature pass or a test expectation changed to
accept leakage.

Visual inspection of `images/popup-off.png` and `images/popup-on.png` confirms
the distinction: the body becomes black while the picker and its synthetic
option labels remain readable. This is a fresh ordinary-System-WebView control,
not a claim that zecsite.org itself displayed such a picker, nor a fresh
production-WebActivity native-picker test on WebView155. The older actual viewer
155 result and this current-baseline WebView 133 control independently exhibit the same
window separation; neither establishes every provider/device combination.

The exact diagnostic app/test APKs, SHA-256 manifest, inspected app manifest,
connected XML/logcats, source snapshot and images are preserved in attempt 6.
The opt-in init script/Activity do not form a product implementation. Memory-high
and socket-throttling events were recorded by the resource-aware runner; no
performance conclusions follow from these capture measurements.

## Public fixes and their actual scope

1. [React Native issue 38537](https://github.com/react/react-native/issues/38537)
   reports the same class of per-window leak. Its
   [merged fix 48317](https://github.com/facebook/react-native/pull/48317) copies
   the Activity's secure flag onto React Native's own modal Dialog. It does not
   repair an opaque System WebView picker. It demonstrates that a WebView fork
   is unnecessary when the application/framework owns the affected Window.
2. [Android's WebChromeClient reference](https://developer.android.com/reference/android/webkit/WebChromeClient)
   explicitly documents that default JavaScript dialogs do not inherit the parent
   secure flag. Public `onJsAlert`, `onJsConfirm`, `onJsPrompt` and
   `onJsBeforeUnload` callbacks can supply app-owned secure dialogs. Those are
   JavaScript dialogs, not HTML select controls. Current pURL does not install a
   WebChromeClient; adding new JS-dialog behavior is not the selected picker fix.
3. Current Chromium [SelectPopup](https://raw.githubusercontent.com/chromium/chromium/main/content/public/android/java/src/org/chromium/content/browser/input/SelectPopup.java)
   selects a native dialog/dropdown internally.
   [SelectPopupDialog](https://raw.githubusercontent.com/chromium/chromium/main/content/public/android/java/src/org/chromium/content/browser/input/SelectPopupDialog.java)
   obtains its AlertDialog through Chromium's
   [UiWidgetFactory](https://raw.githubusercontent.com/chromium/chromium/main/ui/android/java/src/org/chromium/ui/widget/UiWidgetFactory.java).
   These sources do not expose an Android embedding callback for the application
   to set that dialog's flag before showing it. The internal factory override is
   not a supported System WebView application API.
4. [WindowInspector](https://developer.android.com/reference/android/view/inspector/WindowInspector)
   exposes attached roots from API 29, so enumeration is available throughout
   pURL's current API 30+ range. Its change listener requires version 36.1.
   The documented contract does not promise notification before the first frame.
   Post-attach flagging is a possible mitigation to investigate, not demonstrated
   compliance with U-2's before-content requirement.
5. [View.setContentSensitivity](https://developer.android.com/reference/android/view/View#setContentSensitivity(int))
   is API 35+ and concerns the hosting window during MediaProjection. It is not
   a universal screenshot/pre-show policy for separate provider-created windows.

Historical first-hand reports include
[CommonsWare's window-leak report](https://commonsware.com/blog/2016/06/06/psa-flag-secure-window-leaks.html)
and [Doyensec's password-manager research](https://blog.doyensec.com/2019/08/22/modern-password-managers-flag-secure.html).
They corroborate the known per-window problem, not a current native-select fix.
The old Google tracker link and some Chromium issue pages are inaccessible or
login-only; no current resolution is inferred from them. Related Chromium select
popup lifecycle work is not evidence of secure-flag propagation.

## Recommendation before any production change

Keep existing Activity/app-dialog protection and preserve both designs, controls
and accessibility. Keep full P-050/U-2 acceptance open. No verified supported,
complete app-level native-picker repair was found in the searched official docs,
GitHub fixes and Google/Chromium issue sources; this is not a claim that no fix
could exist anywhere.

The preferred complete fix belongs in the WebView provider: propagate the owner
window's capture policy to native picker windows, including policy changes while
they are open. Prepare a minimal upstream report locally; do not post it without
authorization. A provider fix does not require pURL to ship its own WebView.

An alternative investigation can measure public root enumeration/flag updates,
including the first frame and an already-open picker on API 30/current Android.
It must not be sold as complete protection without timing proof. If a complete
supported mechanism cannot be established, accepting documented best-effort scope
is a product decision requiring explicit approval of a precise U-2 amendment.
Do not disable selects, rewrite arbitrary page controls, remove accessibility,
rely on hidden APIs or weaken tests to make this ticket pass.

## Restoration and final checks

- Focused ordinary JVM helpers: AppearanceTest6 and ViewerDestinationTest9,
  15 tests total, no failures/errors/skips. This is host-helper coverage, not
  capture-policy runtime acceptance.
- Ordinary debug, unsigned release and Android-test APK assembly completed after
  `:app:clean`, without the opt-in init script. The final queued restoration
  received SIGTERM during lint after all three assemblies; its log/status receipt
  is retained, and a focused ordinary lint retry completed successfully. The
  signal's cause was not established. Lint reports 0 errors and 1,212 warnings;
  it is not described as warning-free.
- Actual debug/release APK DEX and manifest inspection found none of 444 excluded
  diagnostic/test descriptors, including the P050WidgetActivity and test driver.
  Both APKs have ordinary `crypto.crab.app.purl` identity, minimum API30 and target
  API36; ExternalBrowserUtils remains present. Results and APK hashes are in
  `ordinary-inspection.json`; manifests are retained separately.
- All 986 production files still match the initial current-main snapshot;
  topic HEAD and main remain `0e88e55`. Only this report and ticket analysis differ
  in the topic worktree. SPEC and unrelated main work are untouched.
- The owned emulator was stopped by its runner; final explicit serial lookup
  reports `emulator-5556` not found. No phone operations occurred.

The final result is **page-body protection confirmed in the measured current-app
cell; native-picker exposure confirmed in the separate control; full U-2 still
unaccepted**. The measurement phase made no production or SPEC change; the later approved
amendment and notice are recorded separately in the current acceptance map.
