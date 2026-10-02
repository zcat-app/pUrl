---
id: P-002
title: Stop automatic logging of sensitive network data
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-5-routine-network-logging", "../../SPEC.md#b-3-viewer-controls"]
design_refs: ["../../design/browsing.md"]
---

# P-002: Stop automatic logging of sensitive network data

## Problem and evidence

On baseline `18c373b`, `TorUtils` installs a BODY-level logging interceptor in
both direct and Tor clients. The bundled request inspector 1.0.12 logs the full
page URL in `onPageStarted` and the request in its local-request fallback.
Two `WebActivity` failure handlers also send exception details to Logcat.
These paths can disclose URLs, headers/cookies, request/response bodies, and errors
containing those values. The in-app console is a separate inspection surface.

Reproduction with synthetic secrets, JDK 21 and an API 36 emulator:

```bash
./gradlew :app:connectedDebugAndroidTest \
  '-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.ui.web.NetworkLoggingTest'
```

Both tests failed before the fix with `Synthetic network secret appeared in app
Logcat`. Captured output includes OkHttp request/response values, inspector page and
local-request URLs/headers, and the viewer's synthetic error message/stack trace.
An initial fixture also fetched a favicon, replacing the last request shown in the
UI; specifying a data favicon removed that test ambiguity before the final red run.

The tests append a synthetic response interceptor to the actual production client
configurations, retaining any existing logging interceptors. No real destination or
Tor connection is needed. Logcat capture must contain a separate control marker
before absence of the per-test secret can pass. Viewer checks use the actual
Activity/WebView, inspector, and HTTP adapter; local and failure requests also
exercise its callbacks directly.

## Approach and boundaries

Remove the HTTP logging interceptor and unused dependency. Bypass the inspector's
local-request logger while preserving its null/platform fallback. Pass a fixed
redacted value to the inherited page-start callback: in the pinned 1.0.12 bytecode,
that parameter is used only for logging and the stock no-op WebViewClient callback;
script injection still uses the actual WebView. Keep app error diagnostics fixed,
without dynamic exception messages or throwable stack traces.

Preserve in-app request/response inspection and console details, request bodies,
JavaScript settings, client/proxy selection, Tor readiness gating, and archive entry
behavior. No new inspection-retention/redaction policy is adopted here.

This bounded fix covers routine application/inspector network diagnostics, not
browser-wide log silence. The dependency can still diagnose malformed bridge input
(e.g. an unsupported form encoding); page console output and WebView/OS diagnostics
are outside this guarantee. A hostile-page/bridge logging audit is separate work.
These tests do not establish Tor traffic coverage or full archive behavior.

## Acceptance

- [x] Both production HTTP client configurations preserve request/response content
  without logging synthetic URL/query, authorization, cookie, header, or body values.
- [x] Normal viewer navigation and inspected XHR POST retain body capture and in-app
  request details without disclosing synthetic secrets through Logcat.
- [x] Local-request fallback returns null without logging its URL/headers, and the
  viewer's request failure handler does not log dynamic error details.
- [x] The same checks pass for debug and a non-debuggable release variant.
- [x] Existing JavaScript preference regressions pass; routing/configuration remains
  unchanged apart from removing the logger.

## Verification

Required: debug assembly, JVM tests, lint, full connected debug suite, and connected
release suite using a local test-only signing override. Release distribution signing
and publishing are not part of this ticket. Record results and limitations below.

Results on 2026-10-03 (Europe/Prague), JDK 21, Android 16/API 36 x86_64,
WebView 133.0.6943.137:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lint \
  :app:connectedDebugAndroidTest
./gradlew --init-script scripts/test-release.init.gradle \
  :app:assembleRelease :app:connectedReleaseAndroidTest
```

- Both invocations passed. All six connected tests passed in each variant: two
  logging regressions, three existing JavaScript regressions, one context template.
- Debug JVM template passed; lint reported zero errors and 285 warnings.
- `aapt dump badging app/build/outputs/apk/release/app-release.apk` confirmed the
  tested release APK is non-debuggable (no `application-debuggable` flag).
- The opt-in init script uses the local debug key for instrumentation; normal
  release signing configuration and version numbers are unchanged. These are test
  artifacts, not a distribution build.
- Local links in changed documentation and diff whitespace checked. An unrelated
  relative link in the historical `docs/agents/CLAUDE.original.md` snapshot is
  unchanged. Exact pinned inspector bytecode was inspected for callback behavior.
- Results cover this emulator/WebView combination and synthetic intercepted traffic.
  Actual SOCKS transport, full archive import/export, unsupported/malformed bridge
  payloads, and page/platform logs were not tested; no broader claim is made.

## Review and completion

Independent reviewer: `/root/p002_reviewer`, model `gpt-6-astra`, reasoning effort
`high`, `fork_turns: none`. Verdict: **APPROVE**; no blocking findings or required
checks missing. The reviewer independently matched the callback disassembly to the
exact cached 1.0.12 AAR and inspected red/green reports, source, and release badging.
It did not rerun device suites.

Reviewed base: `18c373b`. Reviewed diff SHA-256:
`7911ae0583b7b8686ecd990b031341c3b95b5f17daa91f3caae4953a3c1f67da`.
Only this review/completion bookkeeping changed after approval.

Optional reviewer follow-up: directly test the request-body construction exception
branch with a sensitive value. Its fixed diagnostic is correct by inspection; the
current failure fixture exercises the outer request-processing Error handler.
This is not a missing acceptance check.

Acceptance, required validation, and independent review passed. Integrated locally
on `main` in `P-002: Stop automatic logging of sensitive network data`. No push or
release is recorded. The residual logging boundaries above remain separate work.
