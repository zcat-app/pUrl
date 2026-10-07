# P-030: Native archive capability measurements

These are synthetic-fixture observations on API 36 x86_64 with
`com.google.android.webview` **153.0.8010.36**. Production behavior is unchanged.
They inform an archive implementation decision; they do not establish browser-wide
network isolation or compatibility with other providers.

## Measurements

| Question | Observed result |
| --- | --- |
| Real archive, images on, page scripts off | Embedded SVG visibly rendered |
| Real archive, images on, page scripts on | Embedded SVG visibly rendered |
| Real archive, images off, either script setting | No green image pixels |
| Production save while scripts off | HTML part only; image had not loaded |
| Production save while scripts on | HTML plus SVG image part |
| Original inline/external script and onclick handler | Absent from both saved outputs |
| JSON script element | Absent from both outputs |
| Script-generated text | Preserved when scripts ran before saving |
| Input value | Original `INITIAL_FORM_VALUE` retained; runtime `CHANGED_FORM_VALUE` absent |
| HTML through file URI | Sentinel executes only with JavaScript enabled |
| Same HTML through content URI | Staged with `.mht` suffix; page title sentinel absent |
| MHT through either import path | Page renders; inline sentinel does not execute even with scripts enabled |

The content-URI HTML result is not classified as an empty page or an explicit error:
the recorded title was the staging filename. The probe establishes loss of its
expected sentinel, not a general parser or format guarantee. Chromium logged MHT
sandbox script denials. A retained title in a real export is saved DOM, not evidence
of script execution during reopen.

The canvas element survived serialization; this investigation does not establish
its visual preservation. Original input values can contain sensitive data. Do not
claim that saving removes secrets, scripts on every provider, all active content,
or all externally referenced resources.

## Test isolation finding

Repeatedly opening the same archive URI produced order-dependent image results.
A diagnostic recorded: first images-on load 4821 sampled green pixels; images-off 0;
subsequent images-on at the same URI 0; identical bytes at a fresh URI 4821.
A fresh Activity and WebView were insufficient to isolate these cases. The engine's
precise cache mechanism was not established.

Each final image-matrix cell therefore gets identical bytes at a unique owned file
URI. Source-image and reopened-image positive assertions remain in place. No
production cache clearing or renderer workaround was added.

## Validation and evidence

`ArchiveCapabilityTest` has three instrumentation methods:

- `identicalBytesThroughFileAndContentImports`: 8 format/path/script combinations;
  provider bytes are compared with the file fixture before loading.
- `embeddedImagesIndependentOfPageScripts`: 4 independently staged settings cells;
  screenshots measure visible green SVG pixels. The source image is checked first.
- `productionSaveAndFreshReopenPreservation`: 2 real saves and 4 fresh reopen cases;
  raw synthetic MIME is emitted in bounded Base64 chunks for offline inspection.

The first corrected run, `local-test-0VoCr17t`, passed 3/3 with no errors or skips.
Its XML timestamp was `2026-10-07T08:55:28`, file modification time
`2026-10-07T08:55:29.368574Z`. The method times were 10.412, 9.564 and 11.253 seconds.
Images-on cells had 4820 sampled green pixels, images-off cells 0. The real exports
were 1233 bytes (scripts off) and 1590 bytes (scripts on). The final source replaces
`InputStream.readAllBytes` with a bounded read loop for older Android API compatibility;
that source passed 3/3 in `local-test-SpiSecoj`, XML timestamp
`2026-10-07T08:59:29`, file mtime `2026-10-07T08:59:30.416112Z`.

Three earlier executed runs each failed one image-positive assertion. Their source,
XML and logs are preserved under ignored `.scratch/P-030-capability/run-{1,2,3}` and
runner directories `local-test-6S0O9GaI`, `local-test-mzVeUVWl`, `local-test-3drDYUIH`.
The initial MIME-format hypothesis was disproved by the later diagnostic; none of
these runs is counted as passing. Two resource refusals produced no device results.

JVM: 171 tests, no failures/errors/skips, cached/up-to-date for unchanged JVM sources.
Lint: 0 errors / 267 warnings. Debug app/test APK assembly succeeded. Full debug,
release, native traffic and additional provider runs were not selected for this
instrumentation-only investigation. The test's in-process HTTP fixture observes
adapter requests, not actual server connections or native browser sockets.

The guarded runner used one Gradle worker, the 6144 MiB admission floor and the
5 GiB job cap. The passing run recorded NVIDIA RTX 4050 GLES, Vulkan disabled, zero
max/OOM events and owned emulator cleanup. It recorded memory-high pressure; this
is not a claim of no resource contention.

## Reproduction

Use the documented [local runner and GPU setup](../process/local-testing.md).
For a focused investigation, the existing local runner copy differs from
`scripts/test-local.sh` only in the smoke class/listener selector and read-only
Logcat collection during cleanup. Select
`crypto.crab.app.purl.ui.web.ArchiveCapabilityTest`, and collect
`PurlArchiveResearch`, `chromium` and `AndroidRuntime` Logcat before emulator cleanup.
Keep all memory, timeout, serialization and cleanup guards.

The synthetic `MIME` records contain archive ID, Base64 offset and data. Join chunks
in contiguous offset order, validate the recorded `SAVE` byte and Base64 lengths,
and decode with a standard MIME parser. Inspect decoded HTML elements/attributes
and MIME resource parts; raw substring scanning of encoded MHT is insufficient.
The ignored analysis script and resulting JSON/decoded files are provided in the
review packet. No application/user archives are used.
