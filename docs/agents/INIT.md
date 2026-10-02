# Repository initialization baseline

Generated on 2026-10-01 by inspecting the repository, before merging the existing
Claude guidance. This is a manually generated `/init` equivalent; the interactive
slash command was not available in this session. This snapshot is comparison
evidence, not active agent instructions. The active guide is [AGENTS.md](../../AGENTS.md).

## Project

pURL is a single-module Android application for cleaning URL parameters, sharing
links, browsing with optional Tor, and keeping an address book. The application
ID and namespace are `crypto.crab.app.purl`.

## Repository map

- `app/src/main/java/crypto/crab/app/purl/`: Java application sources.
  - `ui/`, `ui/preprocess/`, `ui/addressbook/`, `ui/web/`: Activities and adapters.
  - `utils/`: parsing, networking, preferences, localization, and UI helpers.
  - `url/`, `enums/`: URL data holders and known-site parameter rules.
  - `model/`: Realm entity and DAO; `tor/`: Tor activity base class.
- `app/src/main/res/`: XML layouts, strings, themes, and images.
- `app/src/main/AndroidManifest.xml`: entry points and permissions.
- `app/src/test/` and `app/src/androidTest/`: local and device tests.
- `gradle/libs.versions.toml`: dependency and plugin version catalog.
- `docs/HANDOFF.md`: prior session findings and proposed future work.

## Toolchain and commands

The checked-in configuration uses Gradle 8.13, Android Gradle Plugin 8.11.0,
Java 11 source/target compatibility, compile/target SDK 36, and minimum SDK 26.
Use the Gradle wrapper from the repository root and a configured Android SDK.

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
./gradlew :app:lint
./gradlew :app:connectedDebugAndroidTest
```

Device tests require an emulator or connected device. The two checked-in tests
are Android Studio templates, so a green result gives little behavior coverage.
Release signing is not configured in Gradle.

## Implementation conventions

- Keep Java and the existing Activity/XML layout style; use existing static helpers.
- Dependencies belong in the version catalog. Preserve Google, Maven Central,
  Guardian Project, and JitPack repositories used by the build.
- Store user-facing strings in resources. Locale resources are English (default),
  Czech, Spanish, and Russian.
- Address-book persistence uses Realm; settings use SharedPreferences.
- Run relevant tests/build/lint for code changes; describe device checks separately.
- Keep changes focused and preserve existing user work. Do not commit signing keys,
  local SDK configuration, build output, or packaged artifacts.

## Areas needing care

URL parsing and rebuilding, Tor request routing, Realm schema changes, and exported
intent handlers are central to app behavior. Inspect their callers before editing.
Consult the code and historical handoff to distinguish existing behavior from
proposed changes.
