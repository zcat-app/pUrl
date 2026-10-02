# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this app is

pURL ("pure URL") is an Android app (Java only, no Kotlin) for cleaning URLs of tracking query
parameters before sharing or opening them, plus a privacy-oriented viewer for the cleaned link
(optional Tor routing, JS off, page archiving). Package `crypto.crab.app.purl`, published on Play
Store. It is the author's solo learning/hobby project — expect pragmatic shortcuts over layering.

The only prose documentation is two posts by the author. Both pages are client-rendered, so fetch
the article body from the API path (`/api/zpage/<slug>`, content sits inside a `<pre>` block):

- `https://free2z.cash/api/zpage/purl-clean-the-url-from-tracking-query-parameters` — what the app
  does and the three cleaning entry points
- `https://free2z.cash/api/zpage/purl-the-newest-version-v110-was-released` — v1.1.0: address book,
  request debugger, MHT archiving, deep links, Tor stability, Safe Browsing

**Current work in flight:** read [`docs/HANDOFF.md`](docs/HANDOFF.md) first — it records the repo
state (no commits yet), the prioritized findings, the two open decisions (process weight, license),
and the planned spec/ticket structure.

## Build & test

```bash
./gradlew :app:assembleDebug          # debug APK -> app/build/outputs/apk/debug/
./gradlew :app:assembleRelease        # unsigned; signing is done in Android Studio (see below)
./gradlew :app:lint                   # Android lint
./gradlew clean
```

Unit tests **must run on JDK 21**; the system default JDK 25 fails at task-configuration time with
`Could not create task ':app:testDebugUnitTest' ... Type T not present` (Gradle 8.13 vs JDK 25).
Assembling works fine on JDK 25.

```bash
./gradlew :app:testDebugUnitTest -Dorg.gradle.java.home=/usr/lib/jvm/java-21-openjdk-amd64
# single test class / method:
./gradlew :app:testDebugUnitTest -Dorg.gradle.java.home=/usr/lib/jvm/java-21-openjdk-amd64 \
  --tests 'crypto.crab.app.purl.ExampleUnitTest.addition_isCorrect'
./gradlew :app:connectedDebugAndroidTest   # instrumented; needs a device/emulator
```

`app/src/test` and `app/src/androidTest` currently hold only the Android Studio template examples —
there is no real test coverage. `ParseURLUtils`, `WebViewUtils` and `TextUtils` are pure static
helpers and are the natural place to start if adding JVM tests.

Dependencies live in the version catalog `gradle/libs.versions.toml`. The Realm Gradle plugin is
applied the legacy way (`classpath libs.realm.gradle.plugin` in the root `buildscript` +
`apply plugin: "realm-android"` in `app/build.gradle`), and both the guardianproject maven repo
(Tor) and jitpack (request-inspector WebView) are required in `settings.gradle` *and* the root
`buildscript` block.

Release builds have **no `signingConfig`** in Gradle — the AAB is signed from Android Studio with
`purlKeystore.jks` (gitignored, kept in the repo root). `minifyEnabled` is off. Bump `versionCode`
and `versionName` in `app/build.gradle` when releasing.

## Architecture

### URL cleaning (the core)

`ParseURLUtils.parseURLWithParams(url)` splits a URL into `UrlWithParams{baseUrl, List<Parameter>}`.
Design point: **every parameter defaults to `shouldBeAdded = false`, i.e. dropped.** Nothing is
blacklisted; instead `FastCleanEnum` whitelists exactly one parameter per known host (`youtube.com`
→ `v`, `.google.` → `q`, `duckduckgo.com` → `q`, …) so search/video links still work after cleaning.
Adding support for a site means adding an enum constant, nothing else.

`findIndexOfStartOfParameters` also treats `#` as a query-string separator when the fragment
contains `=`, for sites that abuse the fragment.

The reverse step — rebuilding `baseUrl + "?" + k=v&…` from the kept parameters — is **hand-rolled
and duplicated** in `PurlActivity.updateUrls()`, `ClipboardActivity.getString()` and
`OpenLinkActivity.getString()`. Change one, change all three.

### Entry points (all declared in AndroidManifest.xml)

| Trigger | Activity | Behaviour |
| --- | --- | --- |
| Launcher | `ui.MainActivity` | menu → Purl / AddressBook / archive viewer / Settings / About |
| Text selection ("pURL - cut") | `ui.preprocess.ClipboardActivity` | silent clean, result straight to clipboard + toast, no UI |
| Text selection ("pURL - edit") | `ui.preprocess.ContextActivity` | forwards to `PurlActivity` for manual editing |
| Share sheet (`ACTION_SEND`) | `ui.ShareActivity` | forwards to `PurlActivity` |
| `ACTION_VIEW` http/https | `ui.preprocess.OpenLinkActivity` | forwards to `PurlActivity` (the `isWhitelist` fast path is a stub returning false) |

Deep linking via `ACTION_VIEW` is knowingly incomplete: the author documents it as working only on
older Android versions, since newer ones require registering as a browser. Treat it as unfinished
rather than broken-by-regression.

The preprocess/share activities are UI-less routers: they read the intent, put the URL in an extra
and `finish()`. Intent extra keys are public constants — `ViewUtils.URL_TO_PROCESS`,
`WebActivity.URL_TO_LOAD_IN_WEBVIEW`, `AddressBookDetailActivity.EDIT_URL_DETAIL` / `EDIT_URL_NAME`.

`PurlActivity` is the editor screen: it re-parses on every keystroke and renders one row per
parameter into a `LinearLayout` (`R.id.dynamicLayout`), green = kept, red = dropped, toggled by the
add/remove icons. Result can be shared, or previewed in `WebActivity`.

### Screen map (UI label → class)

Useful when a bug report names a screen. Layouts are in `res/layout/`. Screenshots of every flow sit
in `screens/` and `screens/1.1.0/` — present locally but **gitignored**, so they may be absent in a
fresh clone; the blog posts above illustrate the same flows.

| On screen | Class |
| --- | --- |
| Home: "Welcome to pURL!" + MANUAL URL / ADDRESS BOOK / OPEN ARCHIVE / SETTINGS / ABOUT / EXIT | `MainActivity` |
| "pURL": Original URL + Edited URL + Control Panel (TOR status, DETAIL / PREVIEW / SHARE) over the parameter rows | `PurlActivity` |
| "Preview": URL bar, TOR dot, `Requests: N`, `Advanced ▾`, Status line, WebView | `WebActivity` |
| Preview "+" menu: ADD TO ADDRESS BOOK / DOWNLOAD MHT ARCHIVE / CLOSE | `WebViewExportActivity.createSaveDialog` |
| Advanced panel: Enable Debug, STEP / DROP / RUN / RELOAD, Console Log, Request + Response info | `WebActivity.setAdvancedLayout` |
| "Address Book": topic filter chips ("All" + topics) over the record list, "+" to add | `AddressBookActivity` |
| "Add Address" / edit: Name*, Topic, URL*, Description, SAVE (+ visit / clipboard / remove when editing) | `AddressBookDetailActivity` |
| "Settings": TOR / JavaScript / Safe Browsing switches + four language flags | `SettingsActivity` |

Notes the screenshots make concrete: `MainActivity`'s OPEN ARCHIVE launches the *same* `WebActivity`
in import mode, showing an upload drop-zone instead of a page. Archive export goes through the
system file picker (Download by default) with the auto-generated name
`website-<host>-v_<dd-MM-yyyy_HH-mm-ss>.mht`, and the success dialog reports the app-private copy
under `Android/data/crypto.crab.app.purl/files/SavedWebArchives/`. A dropped or failed request
renders literally as the text `Failed request` in the WebView — that string comes from
`WebActivity.failedRequest()`, it is not a site error.

### Browsing stack — three-level inheritance

`tor.TorActivity` (abstract) → `ui.web.WebViewExportActivity` (abstract) → `ui.web.WebActivity`

- **TorActivity** owns the Tor lifecycle: binds `org.torproject.jni.TorService`, listens for
  `TorService.ACTION_STATUS` broadcasts, and exposes hooks `onTorConnectionStartResult()` /
  `Connecting()` / `StopResult()` / `FailResult()`. Subclasses do their network work by overriding
  `restCalls(boolean withTor)`, which the base class calls once Tor is actually ready
  (`torProtectedRestCalls()` — if Tor is enabled but not ready, **nothing is sent**).
  Deliberate design, do not "fix" it back: the service is bound to the **application** context, not
  the activity, and `onTorConnectionStop()` is intentionally a no-op with its unbind/shutdown code
  commented out. Following the tor-android sample and binding per-activity crashed on restart (a
  native memory error when the Tor binary is re-run), so the service is started once and stays alive
  for the process lifetime. Turning Tor "off" only switches which OkHttp client is used — it does not
  stop the service.
- **WebViewExportActivity** adds MHT archiving: save the live WebView via SAF
  (`ACTION_CREATE_DOCUMENT`) or load an existing `.mht` (`ACTION_OPEN_DOCUMENT`), plus the shared
  save/info `Dialog` helpers. Subclasses supply `getWebView()` and `loadLocalFile()`.
- **WebActivity** is the browser screen. The key trick: the WebView never does its own networking.
  `RequestInspectorWebViewClient.shouldInterceptRequest` catches every request, re-issues it through
  the OkHttp client from `TorUtils.getHttpClient(withTor)`, and hands back a hand-built
  `WebResourceResponse` (mime/encoding parsed off `content-type`, headers flattened). That
  indirection is what makes SOCKS/Tor routing and the request inspector possible.
  With no `URL_TO_LOAD_IN_WEBVIEW` extra, the same activity starts in "import" mode for opening a
  saved archive.

  The third-party `Android-Request-Inspector-WebView` is there for a specific reason: the stock
  `WebViewClient` does not expose request bodies, so POST/PUT requests could not be replayed through
  the Tor-proxied OkHttp client. Its known weak spot (per upstream) is iframes.

  The debug panel builds on this: when the debug switch is on, `runOrDebug()` blocks the request
  thread on a `lock` object at each checkpoint (30 s timeout), and STEP/DROP/RUN/RELOAD buttons
  notify it — DROP throws `WebActivity.DropException`. Every checkpoint also calls `processStatus()`,
  which feeds the console log (preview capped at 20 rows, full list in a dialog). The author ships
  debug mode as known-flaky, and logging is verbose-only with no levels or scopes.

  Rendering limits are expected, not bugs to chase: some sites (Twitter/X is the author's example)
  refuse to load in a WebView at all, Tor traffic is slow and sometimes blocked outright, and
  disabling JavaScript breaks many pages.

- All this touches UI from background request threads, hence the `ViewUtils.isSafeContext(context)`
  guard + `runOnUiThread` pattern repeated everywhere. Keep it when adding code to these classes.

### Networking

`TorUtils` holds two static `OkHttpClient` singletons built in `App.onCreate()` — one plain, one with
a SOCKS proxy to `localhost:9050`. The Tor client is built on a background thread; startup only
joins that thread when Tor is already enabled in preferences.

`RequestUtils.websiteVisitRequest(context, url, enabledTor)` is the single decision point for
opening a link: Tor on → in-app `WebActivity`; Tor off → Chrome Custom Tab, falling back to
`WebActivity` if no browser resolves.

### Persistence

- **Realm** (legacy `io.realm` 10.15.1) for the address book. One entity, `model.UrlRecord`
  (`@PrimaryKey url`, `@Index topic`), accessed only through the static `model.UrlRecordDao`, which
  opens and closes a `Realm` instance per call and returns detached `copyFromRealm` copies.
  The config in `App.onCreate()` uses `allowWritesOnUiThread(true)` and
  `deleteRealmIfMigrationNeeded()` — **any schema change silently wipes user data**; bump
  `schemaVersion` and write a real migration if that matters.
- **SharedPreferences** via `utils.SharedPreferencesUtils` only (Tor on/off, JavaScript, Safe
  Browsing, language). Add new settings as a constant + getter/setter pair there; the file is the
  de-facto settings schema.

### Localization

The app forces its own locale rather than following the system: `LanguageUtils.updateBaseContextLocale`
wraps the context and **every user-facing Activity overrides `attachBaseContext`** to call it — new
Activities must do the same or they render in the system language. `App.onCreate()` seeds the
preference from the device locale, falling back to `en`. Shipped languages are `cs`, `en`, `es`, `ru`
(`values-*/strings.xml`); adding one means a new `values-XX`, a button in `SettingsActivity`
(`onCreate` + the `onResume` switch), and the `Set.of(...)` in `App.onCreate()`. Language changes are
applied by relaunching the activity (`recreate()` / restart intent).

## Conventions in this codebase

- Java 11, no Kotlin, no DI, no ViewBinding, no fragments, no ViewModels — plain Activities with
  `findViewById`, and `var` / `final var` used liberally.
- Utility classes are `final`, all-static, with a private constructor (`ParseURLUtils`, `TorUtils`,
  `ViewUtils`, `TextUtils`, `WebViewUtils`, `CustomTabsUtils`, `SharedPreferencesUtils`).
- Dynamic lists are built two ways: `LayoutInflater` into a `LinearLayout` for parameter/guide rows,
  and a per-screen `RecyclerView.Adapter` for the address book and console log.
- Status/feedback goes through `Toast` and the in-screen info rows (`R.layout.info_layout` with
  `background_red` / `background_violet` drawables), not Snackbars.
- The app is fully offline/serverless by design — the author explicitly rejected features (e.g. a
  phishing-domain lookup) that would require running a backend. Ideas floated but not implemented:
  biometric/PIN lock and an encrypted second Realm for "secret" address-book records, and a
  non-Latin-alphabet check on URLs to flag likely scams.
