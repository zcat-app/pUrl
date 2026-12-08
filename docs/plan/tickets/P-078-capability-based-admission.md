---
id: P-078
title: Replace hard-coded Nym and MHT capture allowlists with runtime capability checks
status: done
kind: feature
blocked_by: []
spec_refs:
  - ../../SPEC.md#b-1-routing-choice
  - ../../SPEC.md#b-3-viewer-controls
  - ../../SPEC.md#b-4-url-and-archive-entry-modes
  - ../../SPEC.md#b-13-shared-viewer-route-and-network-status
design_refs: []
---

# P-078: Replace hard-coded Nym and MHT capture allowlists with runtime capability checks

## Problem and evidence

1. `NymReleaseAdmission.BASIC_RELEASE` (`app/src/main/java/crypto/crab/app/purl/nym/NymReleaseAdmission.java:58-59`) hard-codes `Set.of(new Platform(34, "aarch64", true, 4096L))`, blocking Android 11–13, Android 15+, 16 KiB devices, and non-ARM64 supported ABIs (`armeabi-v7a`, `x86_64`) even when `libpurl_nym_native.so` is packaged for the running process ABI and the active WebView supports `PROXY_OVERRIDE`.
2. `NymReleaseAdmission` hard-codes `VERIFIED_GOOGLE_WEBVIEW = new ProviderBuild("com.google.android.webview", 810305003L)` (`lines 65-68`) for both `permitsNativeForms` and `permitsScriptNetwork`. Any Google WebView update or alternative WebView provider (GrapheneOS Vanadium, Mulch, Cromite, OEM WebViews) loses consented scripts-off native Forms and consented JavaScript under Nym.
3. `ArchiveContentCapture.supports(packageName, versionName)` (`app/src/main/java/crypto/crab/app/purl/ui/web/ArchiveContentCapture.java:28, 58-65`) restricts the `content://` MHT capture path to `"com.google.android.webview"` and `"com.android.webview"` with an exact 4-part `versionName` match (`matches()`). Non-Google Chromium 151+ WebViews (or builds with a 5th segment / trailing suffix) fall back to `ArchiveNativeCapture` (`/proc/self/fd`), which Chromium 151+ rejects due to `O_NOFOLLOW`.

## Approach and boundaries

- **Nym platform and capability admission (`NymReleaseAdmission.java`, `WebActivity.java`, `NymVisitActivity.java`, `TorBrowserContainment.java`):**
  - Keep `FLAG_DEBUGGABLE` restricted (`PLATFORM_UNQUALIFIED`), matching `SPEC.md` B-13 and existing refusal tests (`NymVisitEntryDeviceTest`, `NymQualificationDeviceTest`).
  - Admit any Android 11+ (`androidApi >= 30`) non-debuggable build across all supported app ABIs (`arm64-v8a`, `x86_64` on 4 KiB or 16 KiB page sizes; `armeabi-v7a` on 4 KiB page sizes) when `libpurl_nym_native` is packaged for the running process ABI (`WORKER_MISSING` if absent; `PLATFORM_UNQUALIFIED` otherwise). Retain `Os.uname().machine` so Robolectric host tests keep deterministic refusal semantics.
  - Update `app/src/main/nym/build-native.sh` and `scripts/release-verify.py` (+ `scripts/release-verify-tests.py`) to build, check, and package `libpurl_nym_native.so` for all three supported ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
  - Retain `excludedProviders` as an optional denylist for known-broken WebView builds (empty by default).
  - Admit `permitsNativeForms(context)` when basic Nym admission (`permits(context)`) succeeds (`PROXY_OVERRIDE` + non-excluded provider).
  - Admit `permitsScriptNetwork(context)` when basic Nym admission (`permits(context)`) succeeds AND `WebViewFeature.DOCUMENT_START_SCRIPT` is supported via the same synchronized, provider-keyed, `RuntimeException | LinkageError`-guarded probe as `WEBVIEW_PROXY`, verifying both probes observed the same non-null provider and honoring `TorBrowserContainment.documentStartUnsupportedForTests` via a shared helper. Preserve `WEBVIEW_PROXY` (`check`, `checkedProvider`) field names used by `NymQualificationDeviceTest` reflection.
  - Make `WebActivity.Renderer.nativeFormsSupported` and `scriptNetworkSupported` `volatile` and refresh them on the main thread when provider/admission state updates so a transient `PROBE_INCONCLUSIVE` at initial renderer creation cannot permanently lock forms/scripts off after a later probe succeeds.
  - Keep `nym_platform_unqualified` unchanged across all 4 locales. Reword `nym_javascript_unverified` across `en`/`cs`/`es`/`ru` so it truthfully explains that JavaScript stays off while Nym routing is unavailable in this WebView (and obtain explicit user approval of rendered previews before independent review per `AGENTS.md`).
- **MHT archive capture (`ArchiveContentCapture.java`):**
  - Remove the `"com.google.android.webview"` / `"com.android.webview"` allowlist; reject `null` or blank `packageName`.
  - Match any `versionName` starting with a 4-part Chromium tuple (`major.minor.build.patch`) whose major version is `>= 151`, optionally followed by a 5th numeric segment or build suffix (`.`, `-`, `+`, or space), while still rejecting malformed strings and overflow.
  - `ArchiveOutputProvider` remains non-exported (`android:exported="false"`, `android:grantUriPermissions="false"`) and continues enforcing `Binder.getCallingUid() == Process.myUid()`, `"wt"`, and the one-use UUID URI.
- **Explicitly approved SPEC amendment (user approved 2026-12-08):**
  - Amend `docs/SPEC.md` B-1 (`:212-214`, `:260-261`) and B-13 (`:1171-1212`) to adopt capability-based admission + optional denylist while honestly stating that runtime capability checks do not verify TLS, cleartext-443 downgrade, or invalid-certificate refusal on unexercised providers.
  - Update `docs/ARCHITECTURE.md`, `docs/verification/P-063-nym-release-qualification.md`, and `docs/process/dependency-upgrade.md` to separate capability-based runtime admission from directly verified hardware/emulator cells.
- **Preserved controls & unverified limits:**
  - All B-1 destination/credential/requester/resolver rules, B-2 worker/lease/no-fallback/retirement rules, B-3 informed per-viewer consent and document-start WebRTC removal, and B-4 archive ownership/bounds remain unchanged.
  - Workstation limits: 16 KiB ARM64 Nym execution, Android 11–13/15+ ARM64 Nym execution, and third-party WebView fork `versionName` / `"wt"` `saveWebArchive` runtime behavior are not directly exercisable locally and remain recorded honestly as unexercised cells.

## Implementation and test plan

1. Update `docs/SPEC.md` (B-1, B-13), `docs/ARCHITECTURE.md`, `docs/verification/P-063-nym-release-qualification.md`, and `docs/process/dependency-upgrade.md`.
2. Update `NymReleaseAdmission.java`, `TorBrowserContainment.java`, `WebActivity.java`, and `NymVisitActivity.java`.
3. Update `ArchiveContentCapture.java`.
4. Update `nym_javascript_unverified` in `values`, `values-cs`, `values-es`, and `values-ru`.
5. Update and run JVM unit tests (`NymReleaseAdmissionTest`, `ArchiveContentCaptureTest`, full `:app:testDebugUnitTest`), opt-in host tests (`-PpurlAppearanceHost=true` for `HomeVisitRoutesHostTest`, `ActualHomeResponsiveHostTest`), `:app:assembleDebug`, `:app:lint`, and emulator device checks via `scripts/test-local.sh` (`--check`, `NymVisitEntryDeviceTest`, `ArchiveTransferDeviceTest`, plus capability gate verification).
6. Capture and present UI previews for the updated `nym_javascript_unverified` notice across skins/locales and obtain explicit user approval before independent review.
7. Run independent fresh-context review per `AGENTS.md` and record verdict and evidence.

## Acceptance

- [x] `NymReleaseAdmission` admits Android 11+ (API 30+) non-debuggable builds across all supported app ABIs (64-bit 4 KiB/16 KiB and 32-bit 4 KiB) with packaged `libpurl_nym_native` and non-excluded `PROXY_OVERRIDE`-capable WebView providers; rejects `< 30`, blank/null arch, 32-bit 16 KiB, non-4/16 KiB page size, `FLAG_DEBUGGABLE`, missing worker, missing/excluded provider, and unsupported/inconclusive proxy probe.
- [x] `app/src/main/nym/build-native.sh` and `scripts/release-verify.py` support all three app ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- [x] `NymReleaseAdmission.permitsNativeForms` tracks basic Nym admission (`permits`); `permitsScriptNetwork` additionally requires provider-matched, guarded `DOCUMENT_START_SCRIPT` support (honoring `TorBrowserContainment.documentStartUnsupportedForTests`).
- [x] Transient `PROBE_INCONCLUSIVE` at initial `WebActivity.Renderer` creation does not permanently freeze `nativeFormsSupported` / `scriptNetworkSupported` false once a later probe succeeds in the same viewer.
- [x] `ArchiveContentCapture.supports(packageName, versionName)` admits any non-blank WebView `packageName` with Chromium major `>= 151` (including optional 5th segment / build suffix) and rejects `< 151`, blank/null `packageName`, null/malformed/overflow `versionName`.
- [x] `nym_javascript_unverified` accurately describes unavailable Nym routing in all 4 shipped locales (`en`, `cs`, `es`, `ru`), with rendered UI previews approved by the user before independent review (approved 2026-12-08).
- [x] `docs/SPEC.md`, `docs/ARCHITECTURE.md`, `docs/verification/P-063-nym-release-qualification.md`, and `docs/process/dependency-upgrade.md` consistently reflect capability-based admission and directly tested cells.
- [x] JVM tests, opt-in host tests, `:app:assembleDebug`, `:app:lint`, and scoped emulator device tests pass on the final candidate.

## Verification

- **Multi-ABI native build script & release verification:**
  - `bash -n app/src/main/nym/build-native.sh`: **PASSED** (exit 0).
  - `python3 scripts/release-verify-tests.py`: **PASSED** (22/22 tests passed).
  - Offline locked Rust 1.100.1 / NDK r30 (`30.0.16248370`) cross-compilation probe of the pinned Nym 3.0.1 crate graph for the two newly added targets: `x86_64-linux-android` produced an ELF64 X86-64 shared object with 16 KiB (`0x4000`) LOAD alignment, and `armv7-linux-androideabi` produced an ELF32 ARM shared object with 4 KiB (`0x1000`) LOAD alignment.
- **JVM unit tests, debug assembly, and lint:**
  - Command: `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lint -Dorg.gradle.java.home=/usr/lib/jvm/java-25-openjdk-amd64 -PpurlGoPath=.../go-1.27.4/go -PpurlRealmMaven=.../realm-maven`
  - Result: **PASSED** — all 1,429 debug JVM unit tests (including updated `NymReleaseAdmissionTest` [8/8] and `ArchiveContentCaptureTest` [3/3]), `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, and `:app:lint` passed.
- **Opt-in Robolectric appearance host tests & UI preview captures (`-PpurlAppearanceHost=true`):**
  - Commands: `./gradlew :app:testDebugUnitTest ... -PpurlAppearanceHost=true --tests crypto.crab.app.purl.ui.HomeVisitRoutesHostTest --tests crypto.crab.app.purl.ui.ActualHomeResponsiveHostTest.onlyDataTokensAreDistinctFromOrdinaryWords` and `--tests crypto.crab.app.purl.nym.P078NymCapabilityHostTest --tests crypto.crab.app.purl.nym.P077NymAckHostTest`
  - Result: **PASSED** — all 12 tests passed (`P078NymCapabilityHostTest` [2/2] verified live `refreshRendererCapabilities()` transition and zero-ellipsis rendering of the updated `nym_javascript_unverified` dialog across Clear/Zorro, 100%/200%, and `en`/`cs`/`es`/`ru`; `P077NymAckHostTest` [4/4], `HomeVisitRoutesHostTest` [5/5] after aligning its `AvailableNym` shadow with `offerRefusal`, and `ActualHomeResponsiveHostTest#onlyDataTokensAreDistinctFromOrdinaryWords` [1/1]).
- **Emulator device checks (`Medium_Phone_API_36.0`, API 36, `x86_64`, `com.google.android.webview` 133.0.6943.137):**
  - Note: `scripts/test-local.sh --check` passed (48 GiB free, KVM usable). Full `scripts/test-local.sh --full` hung in Phase 1 after Gradle reported `BUILD SUCCESSFUL in 21s` inside the systemd scope, so focused connected instrumentation was run directly on `Medium_Phone_API_36.0` with equivalent bounded emulator resources (`-read-only -no-snapshot-save -cores 4 -memory 3072 -gpu auto`, auto-killed on exit):
  - `NymVisitEntryDeviceTest`: **PASSED** (8/8 methods, including `unverifiedReleaseLeavesTheFixedViewerUnavailableAcrossRecreation`).
  - `NymQualificationDeviceTest#showsUnqualifiedPlatformAndKeepsDirectAndTorAvailable` (`purlNymQualification=platform`): **PASSED** (1/1).
  - `ArchiveTransferDeviceTest` ordinary suite (`notAnnotation=crypto.crab.app.purl.tor.IsolatedTorProbe`): **PASSED** (15/15 ordinary methods, including `exportClosesDestinationAndRoundTripsWithoutProviderChosenPath`, `sealedCaptureSurvivesRotationAndExportsOnceWithoutRecapture`, `destroyedViewerRejectsLateCaptureAndDeletesItsStage`, and `failedCaptureNeverOpensDestination`; on WebView 133 `supports()` is false so these exercise the `ArchiveNativeCapture` path).
  - `ArchiveTransferDeviceTest` explicit `@IsolatedTorProbe` content-capture probes (`contentCaptureRejectsNativeOverflowAndRetiresWriter`, `contentCaptureHoldsStageUntilWriterClosesAfterCallback`): **PASSED** (2/2; exercises `ArchiveContentCapture` and `ArchiveOutputProvider` `"wt"`/retirement barriers directly; the 3rd `@IsolatedTorProbe` diagnostic `completeExternalArchiveCanBeReopenedAfterPrivateRetentionRefusal` was not run).
- **Unexercised hardware/runtime cells (honestly recorded in `P-063-nym-release-qualification.md`):**
  - Android 11–13 and 15+ ARM64 Nym execution, 16 KiB ARM64/x86_64 page-size Nym runtime execution, live `x86_64` and `armeabi-v7a` Nym mixnet browsing/worker execution, and third-party Chromium 151+ WebView forks (Vanadium, Mulch, Cromite, OEM) `saveWebArchive` `content://` `"wt"` execution were not directly exercised on this workstation.

## Review and completion

Review allowance: default (one independent fresh-context review and one re-review). UI previews approved by user on 2026-12-08. Codex/Astra 6.2 (`gpt-6.2-astra`) session `01a2575f-cbb7-75f2-8ddf-46c9c699d07b` hit a Codex usage limit until Dec 12th, 2026 10:07 PM; user explicitly authorized **Antigravity-Neon (high)** + **OpenCode `zai-coding-plan/glm-5.4#max`** as the two independent fresh-context reviewers for the review gate.

- **Round 1 (`c356f40..c97b5b6db0b0f0212b784b85e73ac40dcc5cec88`, 23/23 files reviewed):**
  - **Antigravity-Neon (high)** (subagent `03eb7160-f598-4a2e-85a5-fa16768c12cc`): **APPROVE** — zero blocking findings; optional follow-ups noted stale ARM64-only wording (`scripts/release-verify.py:222`, `docs/process/releasing.md:141-143`, `gradle/nym-native.gradle:1`) and unused `import android.os.Build;` in `NymVisitEntryDeviceTest.java:10`.
  - **OpenCode `zai-coding-plan/glm-5.4#max`** (task `task-554`): **REWORK** (record/documentation only; zero product-code defects):
    - **F1 (Medium, evidence record):** Ticket line 82 cited the two `@IsolatedTorProbe` content-capture methods inside the 15/15 ordinary `ArchiveTransferDeviceTest` bullet. **Disposition:** Fixed — separated the 15/15 ordinary run from a fresh explicit run of the two `@IsolatedTorProbe` content-capture probes (2/2 PASSED on API 36 emulator).
    - **F2 (Low, stale `--with-nym-native` wording):** `scripts/release-verify.py:222`, `docs/process/releasing.md:140-143`, `gradle/nym-native.gradle:1`, and `corresponding-source/README.md:14,39,52` still described Nym native as ARM64-only / 25th library. **Disposition:** Fixed across all four files (`release-verify-tests.py` 22/22 PASSED).
    - **F3 (Trivial):** Unused `import android.os.Build;` in `NymVisitEntryDeviceTest.java:10`. **Disposition:** Removed (`NymVisitEntryDeviceTest` recompiled and 8/8 PASSED on API 36 emulator).
- **Round 2 re-review (`c356f40..d5ea4e9b97a12b389ff42fa2a2dbf206ee27962c`, 26/26 files accounted for; 6 changed since R1, 20 unchanged SHA-256 paths supported by applicable R1 evidence):**
  - **Antigravity-Neon (high)** (subagent `4e59d952-03a5-4aac-a493-6df68c7d23e7`): **APPROVE** — F1, F2, and F3 verified resolved; zero blocking findings; no required checks missing.
  - **OpenCode `zai-coding-plan/glm-5.4#max`** (task `task-605`): **APPROVE** — F1, F2, and F3 verified fixed; zero blocking findings; no required checks missing (optional non-blocking follow-ups noted for future release prep: `docs/licensing.md:15` and `docs/process/releasing.md:41` link text alongside the shipped 2.0.0 ARM64 notice attachments).
- **Integration status:** Squash-integrated into local `main` from `codex/purl-capability-based-admission` (`dcd7dd0`) after dual independent Round 2 `APPROVE` verdicts (not pushed).
