# Architecture reference

Detailed reference consolidated from the previous Claude guide and checked against
source during agent setup on 2026-10-01. Shared working instructions live in
[AGENTS.md](../AGENTS.md); read the relevant sections here for subsystem changes.
Behavior descriptions reflect the current implementation, not device verification.
The [product specification](SPEC.md) defines intended behavior; [design notes](design/README.md)
describe proposed changes. Existing defects described here do not override that contract.

## URL cleaning (the core)

`ParseURLUtils.parseURLWithParams(url)` separates the base, ordered parameter
occurrences, and an opaque fragment suffix. `rebuildURL` is the shared reverse step.
Each `Parameter` retains raw key/value text, whether it came from the fragment, and
its own `shouldBeAdded` flag. Parameters default to dropped; `FastCleanEnum` keeps
one matching essential parameter for known URL patterns (YouTube `v`, search `q`,
etc.). Its existing broad substring matching is not hardened yet.

Ordinary fragments stay untouched. `FragmentQueryRules` explicitly recognizes flat
`#name=value&…` fragments on `novinky.cz` and its subdomains, matching the actual
HTTP(S) host. These occurrences can be toggled but always rebuild after `#`.
Unknown hosts and route-style fragments stay opaque. See
[the cleaning design](design/cleaning.md) for exact recognition and extension rules.

The editor and clipboard route both call the shared rebuilder. OpenLinkActivity
forwards to the editor; its unused duplicate fast-clean/rebuild methods were removed.
Editor keep/drop updates serialize the current occurrences without reparsing or
reapplying defaults. Source changes/reset create fresh defaults; saved Activity state
preserves selection, source, output edits, and detail visibility across recreation.

## Entry points (all declared in AndroidManifest.xml)

| Trigger | Activity | Behaviour |
| --- | --- | --- |
| Launcher | `ui.MainActivity` | menu → Purl / AddressBook / archive viewer / Settings / About |
| Text selection ("pURL - cut") | `ui.preprocess.ClipboardActivity` | silent clean, result straight to clipboard + toast, no UI |
| Text selection ("pURL - edit") | `ui.preprocess.ContextActivity` | forwards to `PurlActivity` for manual editing |
| Share sheet (`ACTION_SEND`) | `ui.ShareActivity` | forwards to `PurlActivity` |
| `ACTION_VIEW` http/https | `ui.preprocess.OpenLinkActivity` | forwards to `PurlActivity` (the `isWhitelist` fast path is a stub returning false) |

Deep linking via `ACTION_VIEW` is knowingly incomplete: the manifest comment reports
it working only on older Android versions. The browser-registration explanation and
the proposed host-filter fix in the handoff require device verification.

The preprocess/share activities are UI-less routers: they read the intent, put the URL in an extra
and `finish()`. Intent extra keys are public constants — `ViewUtils.URL_TO_PROCESS`,
`WebActivity.URL_TO_LOAD_IN_WEBVIEW`, `AddressBookDetailActivity.EDIT_URL_DETAIL` / `EDIT_URL_NAME`.

`PurlActivity` is the editor screen: it re-parses on every keystroke and renders one row per
parameter into a `LinearLayout` (`R.id.dynamicLayout`), green = kept, red = dropped, toggled by the
add/remove icons. Result can be shared, or previewed in `WebActivity`.

## Screen map (UI label → class)

Useful when a bug report names a screen. Layouts are in `res/layout/`. The previous
guide records screenshots in `screens/` and `screens/1.1.0/`; these are **gitignored**
and may be absent in a fresh clone. The product-background links illustrate the flows.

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

## Browsing stack — three-level inheritance

`tor.TorActivity` (abstract) → `ui.web.WebViewExportActivity` (abstract) → `ui.web.WebActivity`

- **TorActivity** owns the Tor lifecycle: binds `org.torproject.jni.TorService`, listens for
  `TorService.ACTION_STATUS` broadcasts, and exposes hooks `onTorConnectionStartResult()` /
  `Connecting()` / `StopResult()` / `FailResult()`. Subclasses do their network work by overriding
  `restCalls(boolean withTor)`, which the base class calls when its readiness flag is set
  (`torProtectedRestCalls()` gates calls on `isTorReady`). That flag currently also
  becomes true merely when a service exists; it is not proof of a healthy SOCKS
  endpoint or circuit. See the [Tor design](design/browsing.md) for this known gap.
  Deliberate design, do not "fix" it back: the service is bound to the **application** context, not
  the activity, and `onTorConnectionStop()` is intentionally a no-op with its unbind/shutdown code
  commented out. The previous guide reports that following the tor-android sample and binding
  per-activity crashed on restart (a native memory error when the Tor binary is re-run), so the
  service is started once and stays alive
  for the process lifetime. This service-lifetime choice does not justify leaking Activity receivers.
  Turning Tor "off" only switches which OkHttp client is used — it does not
  stop the service.
- **WebViewExportActivity** adds MHT archiving: save the live WebView via SAF
  (`ACTION_CREATE_DOCUMENT`) or load an existing `.mht` (`ACTION_OPEN_DOCUMENT`), plus the shared
  save/info `Dialog` helpers. Subclasses supply `getWebView()` and `loadLocalFile()`.
- **WebActivity** is the browser screen. Remote page requests are intended to pass through
  `RequestInspectorWebViewClient.shouldInterceptRequest`, which re-issues intercepted requests through
  the OkHttp client from `TorUtils.getHttpClient(withTor)`, and hands back a hand-built
  `WebResourceResponse` (mime/encoding parsed off `content-type`, headers flattened). That
  indirection is what makes SOCKS/Tor routing and the request inspector possible.
  Requests using `context://` or `file://` return null for platform local/archive handling,
  bypassing the parent client's request logger.
  This design is not proof that every kind of WebView traffic is intercepted.
  Client construction precedes final user settings and loading, because the bundled
  inspector enables JavaScript/DOM storage in its constructor. Inspector 1.1.4
  registers a document-start script on supported WebViews, with an `onPageStarted`
  fallback on older implementations. With JavaScript off, scripts remain disabled,
  fallback injection is skipped, and the viewer shows a body-inspection limitation
  notice. With scripts on, request-body inspection remains available.
  With no `URL_TO_LOAD_IN_WEBVIEW` extra, the same activity starts in "import" mode for opening a
  saved archive.

  The third-party `Android-Request-Inspector-WebView` is there for a specific reason: the stock
  `WebViewClient` does not expose request bodies, so POST/PUT requests could not be replayed through
  the Tor-proxied OkHttp client. The previous guide records iframe limitations;
  upstream behavior was not rechecked during this setup.

  The debug panel builds on this: when the debug switch is on, `runOrDebug()` blocks the request
  thread on a `lock` object at each checkpoint (30 s timeout), and STEP/DROP/RUN/RELOAD buttons
  notify it — DROP throws `WebActivity.DropException`. Every checkpoint also calls `processStatus()`,
  which feeds the console log (preview capped at 20 rows, full list in a dialog). The author ships
  debug mode as known-flaky; the in-app console is verbose with no levels or scopes.

  Rendering limits are expected, not bugs to chase: some sites (Twitter/X is the author's example)
  refuse to load in a WebView at all, Tor traffic is slow and sometimes blocked outright, and
  disabling JavaScript breaks many pages.

- All this touches UI from background request threads, hence the `ViewUtils.isSafeContext(context)`
  guard + `runOnUiThread` pattern repeated everywhere. Keep it when adding code to these classes.

## Networking

`TorUtils` holds two static `OkHttpClient` singletons built in `App.onCreate()` — one plain, one with
a SOCKS proxy to `localhost:9050`. The Tor client is built on a background thread; startup only
joins that thread when Tor is already enabled in preferences. Neither client installs
an HTTP logging interceptor. Viewer callbacks suppress the bundled inspector's
routine URL/local-request logs and use fixed application error diagnostics; in-app
inspection details remain available. This does not suppress page console output,
platform logging, or malformed-input bridge diagnostics; see
[the logging boundary](SPEC.md#b-5-routine-network-logging).

`RequestUtils.websiteVisitRequest(context, url, enabledTor)` is the single decision point for
opening a link: Tor on → in-app `WebActivity`; Tor off → Chrome Custom Tab, falling back to
`WebActivity` if no browser resolves.

## Persistence

- **Realm** (legacy `io.realm` 10.19.0) for the address book. One entity, `model.UrlRecord`
  (`@PrimaryKey url`, `@Index topic`), accessed only through the static `model.UrlRecordDao`, which
  opens and closes a `Realm` instance per call and returns detached `copyFromRealm` copies.
  The config in `App.onCreate()` uses `allowWritesOnUiThread(true)` and
  `deleteRealmIfMigrationNeeded()` — **schema changes can silently wipe user data**; bump
  `schemaVersion` and write/test a data-preserving migration when changing the schema.
- **SharedPreferences** via `utils.SharedPreferencesUtils` only (Tor on/off, JavaScript, Safe
  Browsing, language). Add new settings as a constant + getter/setter pair there; the file is the
  de-facto settings schema.

## Localization

The app forces its own locale rather than following the system: `LanguageUtils.updateBaseContextLocale`
wraps the context and user-facing Activities use or inherit `attachBaseContext` locale wrapping — new
Activities must preserve that behavior or they render in the system language. `App.onCreate()` seeds the
preference from the device locale, falling back to `en`. Shipped languages are `cs`, `en`, `es`, `ru`
(`values-*/strings.xml`); adding one means a new `values-XX`, a button in `SettingsActivity`
(`onCreate` + the `onResume` switch), and the `Set.of(...)` in `App.onCreate()`. Language changes are
applied by relaunching the activity (`recreate()` / restart intent).

## Product background

The previous guide records pURL as the author's solo learning/hobby project,
published on Google Play, with pragmatic Activity-based code. It also records
unimplemented ideas: biometric/PIN protection, an encrypted second Realm for secret
records, and non-Latin URL checks. These are ideas rather than accepted requirements.

The author's posts are retained as optional background links from the previous
guide; their contents were not fetched again during this setup. The guide notes
that the API exposes article text inside a `<pre>` block:

- [Original pURL overview](https://free2z.cash/api/zpage/purl-clean-the-url-from-tracking-query-parameters)
- [Version 1.1.0 overview](https://free2z.cash/api/zpage/purl-the-newest-version-v110-was-released)
