---
id: P-001
title: Honor JavaScript-off in the viewer
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-3-viewer-controls"]
design_refs: ["../../design/browsing.md"]
---

# P-001: Honor JavaScript-off in the viewer

## Problem and evidence

The viewer applies the JavaScript preference before constructing the bundled
request-inspector client. Version 1.0.12's constructor enables JavaScript and DOM
storage. `WebActivity.restCalls()` also starts loading before attaching that client.
Contract: [B-3 Viewer controls](../../SPEC.md#b-3-viewer-controls).

On the initial baseline `ba14b41`, an Android 16 / API 36 x86_64 emulator with
WebView 133.0.6943.137 reproduced the preference violation. The test
`WebActivityJavaScriptTest.javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation`
failed with `JavaScript-off was overridden during setup`: the actual WebView setting
was true. The exact bundled bytecode independently confirms the constructor change.
An earlier title-only probe hit an unhandled initial load (`Webpage not available`);
the explicit settings assertion isolates the JavaScript defect from that ordering issue.

Reproduction, using JDK 21 as described in the shared guide:

```bash
./gradlew :app:connectedDebugAndroidTest -Dorg.gradle.java.home="$JAVA_HOME" \
  '-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.ui.web.WebActivityJavaScriptTest#javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation'
```

The fixture supplies synthetic HTTPS responses through a test-only OkHttp interceptor.
It exercises the actual Activity, WebView, inspector, and HTTP adapter without relying
on an external website. The enabled-JavaScript POST-body control passed before the fix.

## Approach and boundaries

Attach the inspector before applying final viewer settings and before loading.
Preserve the existing JavaScript-linked image/storage/preraster behavior and Safe
Browsing setting; separating those preferences is later work. Skip script-based
inspection setup when JavaScript is disabled. Show a localized notice that request
bodies cannot be inspected in that mode; hide it when JavaScript is enabled.

Preserve the inspector and its request-body support when scripts are enabled, the
selected OkHttp/Tor client, readiness gating, and existing URL/archive entry modes.
Tor lifecycle, transport replacement, debugger synchronization, logging, archive
isolation, and new settings are outside this ticket. These tests do not prove Tor
traffic coverage or all body-bearing WebView request mechanisms.

## Acceptance

- [x] JavaScript-off remains off and the controlled page cannot execute its script
  on first load, reload, Activity recreation, or resume after a preference change.
- [x] Final DOM storage and Safe Browsing settings retain their existing preferences.
- [x] A visible, localized body-inspection limitation notice is shown with scripts
  off and hidden with scripts on; inspection must not enable JavaScript to remove it.
- [x] With scripts on, the controlled page executes and an inspected XHR POST reaches
  the existing HTTP adapter with its original body.
- [x] The client and final settings are installed before the first page load.

## Verification

Planned checks: `assembleDebug`, `testDebugUnitTest`, `lint`, and the connected device
suite with the three `WebActivityJavaScriptTest` regressions. The existing JVM and
device template checks are supplementary, not product evidence.

The new regressions map the first two acceptance items to initial/reload/recreation
and resume tests, the notice to their UI assertions, and body capture to
`javascriptOnExecutesScriptsAndPreservesPostBodyInspection`. The intercepted initial
fixture request plus source review checks installation before load. Local raw logs remain ignored.

Final results on 2026-10-02, using JDK 21:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lint \
  :app:connectedDebugAndroidTest -Dorg.gradle.java.home="$JAVA_HOME"
```

- Assembly, JVM test, lint, and connected suite passed.
- Four connected tests passed: the three viewer regressions and the existing
  context template. Tests use unique document titles and completed-page checks so
  reload cannot pass by observing the previous page.
- Lint reported zero errors and 286 existing warning instances.
- Device environment: Android 16 / API 36 x86_64, WebView 133.0.6943.137.
- All four locales contain the notice resource. Local Markdown links and diff
  whitespace are checked before review.
- Coverage is limited to this emulator/WebView combination; this is not Tor, archive,
  native form submission, or complete browser traffic validation.

## Review and completion

Independent review: `p001_reviewer` (`/root/p001_reviewer`), model `gpt-6-astra`,
reasoning effort `high`, `fork_turns: none`. Verdict: **APPROVE**, no blocking
findings or required checks missing. The reviewer independently inspected source,
bundled bytecode, the red/green logs, connected results, and lint results.

Reviewed base: `ba14b41`. Reviewed diff SHA-256:
`f67564de2d2ca1637e320ff7bb01189ef59ba16b28b1680fbd2b95196ae14734`.
Only ticket review/completion bookkeeping changes after that snapshot.

A supplemental normal-window emulator check confirmed the English notice is visible
with Advanced collapsed. This is a layout observation, not additional transport
coverage. Broader browser mechanisms, archive policy, and Tor coverage remain
separate work. Validation and review passed. Integrated locally on `main` in the
`P-001: Honor JavaScript-off in the viewer` commit; no release is recorded.
