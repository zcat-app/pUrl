---
id: P-005
title: Refresh the supported build and dependency baseline
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md]
design_refs: []
---

# P-005: Refresh the supported build and dependency baseline

## Problem and evidence

The user requested newer build tooling, emulator, and application libraries after
JDK 25 failed unit-test configuration with Gradle 8.13. P-004 established resource
limits after host OOMs; those limits must survive this upgrade.

## Approach and boundaries

Check official stable releases and compatibility, then validate the newest usable
combination. Keep Java 11 source/target, minimum API 26, target API 36, existing
repositories, local-only persistence, and privacy controls. Compile API can rise
if required by libraries. Keep the API 36 / 2 GiB guest and bounded local runner.
Remove unused dependencies where source inspection proves they are unused.
Record version holds with concrete compatibility evidence. No release, push,
production signing, persistence rewrite, or product-policy changes.

## Acceptance

- [x] Supported Gradle/AGP/JDK combination builds and executes JVM tests and lint.
- [x] Stable emulator update runs under P-004 limits and stops after validation.
- [x] Direct application/test libraries are audited and upgraded where compatible;
      holds and unused removals are explicit.
- [x] Relevant device regressions preserve cleaning, JS controls, POST inspection,
      and routine Logcat privacy. Persistence/native Tor upgrades require additional
      data-upgrade/service evidence before adoption.
- [x] Docs and runner reflect the validated setup; independent Astra/high review.

## Verification

Validation uses the resource-limited Linux/systemd runner, JDK 25, emulator
37.2.12, and the existing API 36 x86_64 guest (2 cores / 2048 MiB / 720x1600).
Version research used Google SDK/Maven metadata, Maven Central, upstream source,
and official Gradle compatibility/release metadata.

| Check | Result |
| --- | --- |
| Official Gradle distribution and wrapper checksums | Passed; distribution SHA-256 committed in wrapper properties |
| `bash -n`, ShellCheck, runner fixture suite | Passed; all 6 refusal/cleanup/release-selection checks |
| `scripts/test-local.sh --full` | Passed; debug assembly, 14 JVM tests, lint, 17 device tests |
| `scripts/test-local.sh --release` | Passed; non-debuggable release assembly, 14 JVM tests, lint, 17 device tests |
| Legacy Realm fixture generation | Passed on baseline `ef672f7` / Realm 10.15.1; final asset hash and procedure recorded alongside asset |
| Realm 10.19 data preservation | Passed in debug and release: both legacy rows/all fields, detached copies, write and reopen |
| OkHttp no direct fallback | Passed in debug and release: real HTTPS positive control, failed Tor request, no second destination hit |

Debug evidence: `.scratch/local-test-8njGigDA/` and
`.scratch/p005-debug-verified/`. Peak scope memory was 5,369,409,536 bytes,
with zero max/OOM events; sampled emulator RSS reached 4,013,052 KiB.
Release evidence: `.scratch/local-test-9oZqG4V0/` and
`.scratch/p005-release-verified/`; peak scope memory 5,369,475,072 bytes,
zero max/OOM events, sampled emulator RSS 3,503,520 KiB. Both runs stopped the
emulator. Host available memory can fall below the launch floor during a run;
minimum samples were 4443 MiB (debug) and 3343 MiB (release).
Automatic graphics selected software rendering, so hardware GPU acceleration is
not claimed. Lint reports zero errors and 270 warnings in each variant.
The first release run was refused before emulator launch at 7946 MiB available;
its build checks passed, and a retry began only after memory recovered above 10 GiB.

Earlier checks exposed test/environment issues, retained in local logs: the old
baseline full suite had a window-focus failure before dependency edits; all nine
cleaning cases pass in the final debug run. The new transport fixture initially
used `localhost`, which this guest could not resolve; its HTTPS destination and
certificate now use literal loopback. No production DNS or TLS policy was changed.

Device coverage is limited to API 36 and these focused regressions. Manual visual,
other Android versions, public Tor circuits, and complete WebView traffic coverage
are not claimed. Tor native startup validation failed for the proposed upgrade,
so that version change is explicitly held below.

## Review and completion

APPROVE — independent reviewer `/root/p005_reviewer`, explicitly spawned with
`gpt-6-astra`, high reasoning effort, and no inherited context. Reviewed base
`ef672f7` against frozen diff SHA-256
`8a4da022f9320186bbc0196faf58d517ced239c4e2cec75f69fb1110fa12457d`.
No blocking findings or missing required checks. The reviewer independently checked
wrapper checksums, exact inspector/OkHttp bytecode, legacy fixture provenance,
JVM/device/lint evidence, and runner results; it reran shell syntax, ShellCheck,
and staged whitespace checks. No emulator was started during review.

Optional follow-ups: minimum-API/device coverage and native Tor startup/restart
investigation before adopting a newer native library. The existing Realm destructive
migration fallback and broader WebView traffic limitations remain unchanged.

Integrated locally on `main` in the P-005 ticket commit; no push or release.
Only this completion/review record changed after the reviewed snapshot.

## Version audit (2026-10-03)

| Component | Before | Selected |
| --- | --- | --- |
| Gradle wrapper | 8.13 | 9.8.0, regenerated wrapper and distribution SHA-256 |
| Android Gradle Plugin | 8.11.0 | 9.4.1 |
| Gradle JDK | 21 (25 failed with old Gradle) | 25; Java source/target remains 11 |
| Compile SDK | 36 | 37.1; target 36 / minimum 26 unchanged |
| Local emulator | 36.1.9 | stable 37.2.12; API 36 guest unchanged |
| Local command-line tools | absent | 23.0 |
| AppCompat | 1.7.0 | 1.8.0 |
| Material | 1.12.0 | 1.14.0 |
| Browser | 1.8.0 | 1.10.0 |
| WebKit | 1.13.0 | 1.17.1 |
| Request inspector | 1.0.12 | 1.1.4 |
| OkHttp | 3.11.0 | 5.5.0; test-only `okhttp-tls` uses the same pin |
| Realm plugin/runtime | 10.15.1 | 10.19.0 |
| tor-android | 0.4.8.12 | held at 0.4.8.12 after 0.4.9.13 failed native startup validation |
| AndroidX JUnit / Espresso | 1.2.1 / 3.6.1 | 1.3.0 / 3.7.0 |
| JUnit / jtorctl | 4.13.2 / 0.4.5.7 | unchanged; latest published stable versions |
| Retrofit / Gson converter | 2.4.0 | removed: no application source uses either API |
| Google Safe Browsing API alias | unused/commented | removed; WebView Safe Browsing setting remains |

Authoritative version and compatibility sources:
[AGP 9.4](https://developer.android.com/build/releases/agp-9-4-0-release-notes),
[Gradle compatibility](https://docs.gradle.org/9.8.0/userguide/compatibility.html),
[Gradle releases](https://services.gradle.org/versions/current),
[Google Maven](https://maven.google.com/),
[Maven Central](https://repo.maven.apache.org/maven2/),
[SDK repository](https://dl.google.com/android/repository/repository2-1.xml),
[inspector 1.1.4 source](https://github.com/acsbendi/Android-Request-Inspector-WebView/tree/1.1.4),
[Realm 10.19 source](https://github.com/realm/realm-java/tree/v10.19.0).

Compatibility findings:

- Realm 10.19 casts the Android extension to the legacy `BaseExtension`. An initial
  AGP 9.4 build failed at `debugRealmAccessorsTransformer`; the documented
  `android.newDsl.optOut=:app` restores compatibility. This is an explicit temporary
  compatibility setting, not a claim that Realm supports AGP 10.
- AAR metadata requires compile API 37 for OkHttp 5.5 and 37.1 for tor-android
  0.4.9.13. Only the compile platform was installed, avoiding a heavier API 37 test guest;
  the supported compile SDK remains 37.1 after holding the Tor upgrade.
- Inspector 1.1.4 registers document-start injection where supported. Its
  `onPageStarted` URL argument still only feeds its routine log and the stock
  superclass callback, so the existing redacted argument remains appropriate.
  JS-off and POST-body behavior require the device regressions below.
- Realm schema and production configuration are unchanged. A real 10.15.1 fixture
  was generated before the upgrade; provenance and reproduction are in
  `app/src/androidTest/assets/README.md`. The upgrade test explicitly omits a
  destructive migration fallback.
- Native Tor 0.4.9.13 failed the API 36 startup probe (`DisableNetwork 1`):
  `ControlSocket open: Connection refused`, followed by the existing unbounded
  Activity wait for a control connection. The run was stopped and the version
  upgrade reverted. This establishes a failed compatibility check, not that the
  old version is free of the issue or that the new version introduced it. Native
  startup/restart recovery must be investigated before adopting a newer Tor library.
  The final `TorTransportTest` instead verifies the upgraded OkHttp clients using
  real loopback HTTPS traffic with a generated test-only certificate and an unavailable production Tor endpoint. It does not
  claim native-service readiness or complete WebView traffic coverage.
- The initial legacy fixture generator wrote managed public fields from the test
  APK; those writes were not persisted. The corrected generator uses unmanaged
  records and `copyToRealm`, verifies its data, and runs with old Realm 10.15.1.
  The upgrade test likewise verifies detached copies, matching the DAO boundary.
