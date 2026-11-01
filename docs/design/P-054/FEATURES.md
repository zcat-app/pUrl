# pURL UI feature inventory (redesign brief)

Source of truth: code at `app/src/main` (versionName `1.1.1`, versionCode 9), English strings in
`res/values/*.xml`, `docs/ARCHITECTURE.md`, `docs/SPEC.md`. Strings are quoted exactly as they
appear in resources (whitespace collapsed). `%1$s`/`%1$d` are runtime placeholders.
"Button" below means a full-width Material button unless noted. All screens apply
`ScreenCapturePolicy` (secure window when "Protect screen content" is on), including dialogs.

Redesign constraints that come from the spec (they shape where things must live, not how they look):

- The viewer must always show its **fixed route** (Direct / Tor / I2P) with text + symbol, never a
  route switch; Direct shows three compact checks (VPN, DNS leak, WebRTC leak); never a green
  "Protected" badge (SPEC B-13).
- Consent prompts (Tor/I2P JavaScript, native forms, onion override, archive "Open online?",
  I2P Start/Stop, I2P name changes, library Delete, live Send/Receive) are mandatory steps; none
  may auto-reload or replay.
- Every visible blocking reason must remain visible in compact (collapsed) mode.
- Four locales (en, cs, es, ru) and large-text layouts; no colour-only state.

---

## 1. Entry points

| Trigger | Activity (label) | What happens | UI |
| --- | --- | --- | --- |
| Launcher icon (`@mipmap/purl_round`, label "pURL") | `ui.MainActivity` | Home menu | yes |
| Text selection menu "pURL - cut" (`ACTION_PROCESS_TEXT`, text/plain) | `ui.preprocess.ClipboardActivity` | Silent clean: parse → apply defaults → rebuild → copy to clipboard → Toast → finish. Toasts: "No URL was not found!" (empty/no base, sic), "Not valid URL! Does not start with http or https!" (non-http), success Toast shows the cleaned URL, or "URL copied" when screen protection is on. | none (toast only) |
| Text selection menu "pURL - edit" (`ACTION_PROCESS_TEXT`) | `ui.preprocess.ContextActivity` | Forwards selected text to the editor (`PurlActivity`, extra `URL_TO_PROCESS`) | editor |
| Share sheet "pURL" (`ACTION_SEND`, text/plain, `EXTRA_TEXT`) | `ui.ShareActivity` | Forwards shared text to the editor | editor |
| `ACTION_VIEW` http/https, any host, BROWSABLE | `ui.preprocess.OpenLinkActivity` | Forwards to the editor (`isWhitelist` stub always false, so never opens the viewer directly). Missing data → Toast "No URL was not found!". Manifest notes this works reliably only on older Android (browser-registration requirement). | editor |
| In-app only (not exported): `SharingServersActivity`, `PrivateLibraryActivity`, `I2pVisitActivity`, `I2pNamesActivity`, `BookmarkTransferActivity`, `ArchiveOnlineActivity` (trampoline) | — | Reached from Settings / Home / viewer / library | — |

When the editor is opened from outside (share, edit, view), it starts in "external" mode:
the Original URL field is read-only, the Edited URL field is editable, the reset icon is visible,
and the parameter detail list is shown immediately. Opened from Home ("Manual URL") it starts
in "manual" mode: Original URL is editable, Edited URL is read-only, no reset icon, details only
after tapping Detail.

Destination dispatch for in-app visits (`RequestUtils.viewerIntent`): `.i2p` destinations open
`I2pVisitActivity`; everything else opens `WebActivity`. Onion addresses force a Tor
confirmation (see viewer).

---

## 2. Screen-by-screen inventory

### 2.1 Home — `MainActivity` (`main_activity.xml`)

Purpose: launcher menu.

Controls / content (top to bottom):
- Title text "Welcome to pURL!" (30sp bold, cloud colour).
- Logo image `@mipmap/drop` 200x200dp (no contentDescription).
- Scrollable tagline box (`background_trans` gradient) "Get your browsing under control." (24sp bold).
- Button "Manual URL" → editor (manual mode).
- Button "Address Book" → Address book.
- Row of two half-width buttons: "Open Archive" → viewer in archive-import mode; "Private library" → Private library.
- Button "Receive live" → Private library opened directly into the Receive live flow.
- Button "Settings" → Settings.
- Button "About" → About.
- Button "Exit" → `finish()`.

All 8 buttons: violet tint (`#4A256B`), sand text (`#E0CCED`), 14sp, rendered uppercase by Material default.

States: none (static). Recreates when language changed elsewhere.

Sample data: none dynamic.

### 2.2 URL cleaning editor — `PurlActivity` (`purl_activity.xml`, `parameter_layout.xml`, `info_layout.xml`)

Purpose: the core flow — inspect a URL's query/fragment parameters, keep/drop each occurrence,
then Share or Preview the cleaned URL.

Header:
- Back circle (48dp touch target, grey circle, "❮" glyph; contentDescription "Back").
- Title "pURL" (20sp).

Original URL block:
- Label "Original URL:" + alert icon (`ic_dialog_alert`, 22dp, contentDescription "URL parameters found"; visible only when parameters exist).
- Bordered 75dp-tall scrolling multi-line field. Hint "Insert URL" (manual mode). Read-only in external mode.

Edited URL block:
- Label "Edited URL:" + reset icon (`ic_menu_rotate`, 48dp, contentDescription "Restore automatic parameter choices"; external mode only; resets to defaults and opens details).
- Bordered 75dp-tall multi-line field. Hint "Edit cleaned URL" in external mode. Read-only in manual mode.
- Warning line (hidden by default): "Edited URL was changed directly. Source parameter choices may no longer describe this output." (shown after a direct edit of output).
- Button "Undo" (enabled only when history exists; 48dp min). No Redo.
- History notice (hidden): "Earlier Undo history was cleared because a complete previous state exceeded its size limit. Later changes can start new history." (also a long Toast).
- Unused legacy string: "This field can be edited. Tap on the refresh button, if you want to set the initial value."

Control Panel card (`background_violet`):
- Heading "Control Panel" + info icon (`ic_dialog_info`, contentDescription "User Guide") → User Guide.
- Row: "Use Tor" + switch (global Tor preference, same as Settings). A hidden "Connecting …" text exists but is unused here.
- Button row "Detail" | "Preview" | "Share" (equal widths; automatically stacks vertically when a translated label does not fit).
  - Detail: (re)builds parameter list; if output empty shows red info row "Error: Edited URL is empty. Please insert the URL that should be checked."
  - Preview: opens the in-app viewer (or I2P visit) with the cleaned URL; same empty-URL error.
  - Share: Android share chooser with the cleaned URL; in external mode the editor then closes.

Parameter list (`dynamicLayout`, one card per occurrence, in order, duplicates preserved):
- Card background green `background_green` (kept) or red `background_red` (dropped).
- "Name:" heading + toggle icon (48dp): kept → `ic_delete` ("x") meaning "drop"; dropped → `ic_menu_add` ("+") meaning "keep".
  - contentDescription: "Keep parameter %1$d of %2$d, %3$s, %4$s" / "Drop parameter %1$d of %2$d, %3$s, %4$s" (index, total, "query"/"fragment", name or "empty name"); state description "Kept" / "Dropped".
- Name value text (spoken "Name: %1$s").
- "Value:" label + value text (spoken "Value: %1$s"; "no value (flag)" or "empty value" when applicable).
- Explanation line: "Occurrence %1$d · %2$s: %3$s" where %2$s is "query" or "fragment" and %3$s one of:
  - "Default: dropped. This does not classify it as tracking."
  - "Kept by the bundled %1$s rule: first matching occurrence." (%1$s is the raw enum name, e.g. `YOUTUBE`, `GOOGLE`, `DUCkDUCK`)
  - "Dropped by default: the bundled %1$s rule keeps only the first matching occurrence."
  - "Kept by your explicit choice."
  - "Dropped by your explicit choice."
- Empty state (violet info row): "No Parameters were found! The URL looks clean."
- Non-http notice row at top (violet): "Warning: URL is not http or https!"

Behaviour/state notes:
- Defaults: every parameter dropped, except the first matching essential parameter for a bundled host rule (`FastCleanEnum`: YouTube/youtu.be `v`; Google (187 domains), Bing, DuckDuckGo, Brave, Ecosia, Qwant, Mojeek, Seznam, Centrum… `q`; Yandex `text`; Yahoo/Yep `p`; Baidu `wd`; Naver/Rambler/Sogou/Swisscows/archive.org `query`; Wolfram `i`; Youdao `word`; goo `MT`; Egerin `s`; BASE `lookfor`).
- Fragment parameters (`#a=b&c=d`) are recognized only on `novinky.cz` (+subdomains); other fragments stay verbatim.
- Undo covers source edits, Keep/Drop toggles, Reset and direct output edits; max 20 steps/256 KiB; memory only.
- Draft (source, output, selections, carets, detail visibility) survives rotation and process-restore.

Navigation: from Home / Share / pURL-edit / ACTION_VIEW; to Viewer (Preview), User Guide (info), share chooser.

Sample data:
- Original: `https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abc123XyZ&utm_source=share&pp=ygUJcmljayByb2xs`
  - `v` = `dQw4w9WgXcQ` → Kept · "Occurrence 1 · query: Kept by the bundled YOUTUBE rule: first matching occurrence."
  - `si` = `abc123XyZ` → Dropped · "Occurrence 2 · query: Default: dropped. This does not classify it as tracking."
  - `utm_source` = `share` → Dropped; `pp` = `ygUJcmljayByb2xs` → Dropped.
  - Edited: `https://www.youtube.com/watch?v=dQw4w9WgXcQ`
- `https://www.google.com/search?q=privacy+android&sca_esv=5f2c&ei=Zk3xZ&ved=0ahUKEwj&uact=5&oq=privacy&gs_lp=Egxnd3Mtd2l6` → keeps `q` only.
- `https://www.amazon.de/dp/B0BSHF7WHW?ref_=ast_sto_dp&th=1&psc=1&tag=affil-21` → all dropped by default (user may Keep `th`).
- Duplicate example: `https://duckduckgo.com/?q=tor&q=i2p&t=h_` → first `q` kept by rule, second "Dropped by default: the bundled DUCkDUCK rule keeps only the first matching occurrence."
- Fragment example: `https://www.novinky.cz/clanek/domaci-xyz-40412345#dop_ab_variant=0&dop_source_zone_name=hpfeed&source=hp` → three "fragment" occurrences.
- Flag: `https://example.com/page?debug&lang=` → `debug` "no value (flag)", `lang` "empty value".

### 2.3 Viewer — `WebActivity` (`webview_activity.xml`; base classes `WebViewExportActivity`, `TorActivity`)

Purpose: focused in-app browser to open one URL, see route/network status, count/inspect/pause
requests, save to address book or MHT. Also hosts archive-import mode (2.4) and is the base of the
I2P visit (2.5). Everything is in one vertical ScrollView; the WebView sits at the bottom.

Header:
- Back circle (46dp, "❮", no contentDescription), title "Preview", "+" circle (46dp, `ic_input_add`, no contentDescription) → Save dialog (2.3.6). "+" hidden in archive mode.
- Bordered URL box showing the current URL (read-only text, 14sp; no address editing/omnibox).

Network panel (B-13 status; online modes only):
- Route summary line (polite live region), one of:
  - "◎ Direct"
  - "◌ Tor: Connecting" · "◌ Tor: Preparing viewer route" · "✓ Tor: Ready" · "↻ Tor: Retiring viewer route" · "! Tor: Blocked" · "! Direct: Blocked"
  - On Blocked a second line gives the reason (see "Blocking reasons" below).
- Route reason line (I2P only).
- Direct checks (hidden for Tor/I2P viewers):
  - VPN: "● VPN: VPN reported" / "○ VPN: No VPN reported" / "— VPN: No default network" / "? VPN: VPN unknown"
  - "◇ DNS leak: Not tested"
  - "△ WebRTC leak: Not tested"
- Page summary: "— Page: Not loaded" / "◌ Page: Loading" / "✓ Page: Loaded" / "! Page: Page failed" (+ "HTTP error: %1$d", "The main page failed a TLS check.", "The main-page request was dropped.", or "Error when processing HTTP request").
- Toggle button "Network details" / "Hide network details" expands:
  - Route details: Direct "pURL is not using Tor or I2P for this viewer; an external system VPN may still apply. Loading still requires this viewer’s matching native route. Direct admission is not a privacy test." / Tor "Tor readiness requires verified current Tor transport and this viewer’s matching native route. Preparing or retrying the route opens nothing. Closing this viewer does not stop pURL’s process-lifetime Tor service." / I2P details (2.5).
  - VPN line (repeat), "VPN observation scope: on pURL’s default network. pURL neither supplies nor controls a VPN.", "Android network observation only. This does not verify that every pURL connection uses the VPN, its split-tunnel rules, DNS handling, kill switch, other apps, or anonymity. It does not identify a provider or exit address, or prove Tor-over-VPN.", "◇ DNS leak: Not tested", "△ WebRTC leak: Not tested", "Active leak tests are not available in this version. Opening Details and network changes run no test.", the historical leak paragraph ("Earlier Tor-viewer measurements found native WebSocket/worker TCP and WebRTC STUN outside selected Tor. …"), "External-browser visits are outside this viewer status and pURL’s traffic controls.", "Page status describes the main page, not every embedded resource. Browser-forwarded native forms have limited request and response inspection."

Request counter / advanced toggle:
- "Requests" label + plain integer count of intercepted requests (starts "0").
- "Advanced" + down-arrow (12dp icon) toggles the advanced panel; label becomes "Hide" + up-arrow.

Tor privacy notice (violet, Tor viewers only): "DNS warning: page hints can use Android’s resolver outside Tor, even with JavaScript off. An external VPN may protect DNS; pURL has not verified this session. Safe Browsing lookup routing is unverified."

Tor / route connection panel (shown when not ready or explicit Load needed):
- Message, one of: "Connecting to Tor. Page requests are blocked until it is ready." · "Tor did not become ready in time. The page remains blocked. Retry checks the connection without resending the page." · "Tor is unavailable. The page remains blocked. Retry checks the connection without resending the page." · "Tor is not responding. Close pURL using Force stop in Android app settings, then reopen it. The page remains blocked." · "Tor is ready. Choose Load page to open this address again; forms will not be resent." · "Choose Load page to open this address again. Forms will not be resent." · "Routing the browser through Tor…" · route errors below.
- Button "Retry connection" (failure only).
- Button "Load page" (explicit fresh GET; enabled only when route ready).

Online actions:
- I2P controls container (I2P viewer only, 2.5).
- Button "Cancel / Stop loading" (visible while loading/route waiting).
- Button "Close viewer".

Status card: "Status:" + last status/console message (hardcoded English, e.g. "Starting loading the webpage for …", "DEBUG: Debug turned on.", "DEBUG: STEP - the oldest paused request continues.", "DEBUG: RUN - all paused requests continue; no further pauses.", "DEBUG: RELOAD - paused work cancelled; requesting a fresh load if available.", "DEBUG: DROP - …").

JavaScript panel (Tor/I2P viewers): notice text + button "Review JavaScript choice". Notice is one of:
- "JavaScript is off for this Tor viewer (recommended). This does not guarantee anonymity."
- "Reduced protection: JavaScript is on. Some page connections can bypass Tor and reveal your IP address."
- "JavaScript starts with the next page or file you open in this viewer, once the Tor route is ready. The current page keeps scripts off."
- "JavaScript stays off in Tor viewers: this device's browser engine cannot disable WebRTC, which could reveal your IP address."
- I2P equivalents: "JavaScript is off for this I2P viewer (recommended). This does not guarantee anonymity." / "JavaScript is on for this I2P viewer. Identifying data and unverified browser/system paths remain possible." / "JavaScript starts only in a new document after the exact I2P route is ready. The current scriptless document stays off." / "JavaScript stays off: this browser engine cannot remove WebRTC before page scripts run."

Info rows (`info_layout`, hidden until needed):
- Redirect cookies: "Some cookies were blocked during a redirect. You may need to sign in again." or "Cookies set by this site were used during a redirect."
- Body capture failure: "This request was blocked because its body could not be captured reliably."

Native forms notice (scripts off; violet card):
- Status text: "Scripts are off. Confirm form forwarding before submitting a form, or enable JavaScript for this viewer." / "Preparing the form connection…" / "Forms enabled: bodies and successful responses cannot be inspected, and redirect requests are not counted. Cookies and redirects follow browser rules." / errors: "This WebView cannot configure a form proxy. Forms remain blocked." · "Another open viewer is using a different form connection. Close it and retry here." · "Form connection unavailable. Retry after recovery. If preparation stays stuck, close the viewer or restart the app."
- Buttons (side by side): "Enable forms" / "Disable forms" / "Retry forms"; "Enable JavaScript"; info ImageButton 48dp (contentDescription "Why enable JavaScript?").
- Debug labels for native requests: "Preparing a native form request; body inspection is unavailable." / "Sending the original form through the browser; response and redirect inspection are unavailable."

Inspection notice (scripts off): "Request bodies cannot be inspected while JavaScript is off."

Advanced panel (request inspector + debugger; hidden by default):
- "Enable Debug:" + switch.
- Buttons "Step" | "Drop" | "Run" | "Reload" (violet; Step/Drop/Run alpha-dimmed + disabled unless a request is paused).
  - Step: oldest paused request continues. Drop: oldest paused request dropped. Run: release all and stop pausing. Reload: cancel paused work and request a fresh load. Turning debug off = Run.
- Paused header (plural): "%1$d paused · next: %2$s" (e.g. "2 paused · next: GET https://cdn.example.com/app.js"); response pauses labelled "%1$s (response; request already sent)".
- I2P debugger texts (I2P viewer only): notice "Only new requests pause after enabling I2P debugging. Connection and session limits keep running during inspection. STEP may fail after expiry; pURL never retries or sends because time elapsed."; timing lines "Connection idle remaining: %1$s · Active lifetime remaining: %2$s", "I2P session / generation remaining: %1$s", "Earliest observed pURL limit: %1$s · %2$s" (limit names "Session / generation", "Connection active lifetime", "Connection inactivity"), "⚠ Fifteen seconds or less remain for an observed pURL limit. STEP may fail after expiry.", "Connection time unavailable. This is not a fresh timeout allowance.", "Not connected: no connection deadline applies yet.", "This request released its connection; only session / generation time applies.", "Native form connection time unavailable; only pre-send inspection is supported.", "Other traffic can refresh shared connection inactivity. The server or network can close earlier."; errors "I2P debugger capacity reached: sixteen requests, including pending cleanup. No request was queued or retried.", "Cannot inspect this I2P response: current connection time is unavailable. The response was refused without retry.", "The inspected I2P response is no longer available; its connection may have expired. It was not reconnected or resent.". Legacy string "I2P debugging is unavailable: a finite HTTP/2 receive and cleanup resource policy has not been verified. …" is in layout but replaced at runtime by the notice.
- Console Log preview (90dp RecyclerView of last 20 lines; label "Console Log" hardcoded) — tapping the label opens Console dialog (2.3.7).
- Request card: "Type:" (method) + "Request", "URL:", "Proxy:" (e.g. "SOCKS:127.0.0.1:9050" or "-"), "User-Agent:". All value fields start as "Loading …".
- Response card: "HTTP:" (code) + "Response", "Date:", "Content Type:", "Content Length:".

WebView area: `Loading …` placeholder until first content, then the WebView.

Blocking reasons (shown under the route summary and/or Toast):
"This device's browser engine cannot route all of its connections through Tor. The page remains blocked." · "Another open viewer uses a different connection. Close it, then retry here. The page remains blocked." · "The browser could not be routed through Tor. The page remains blocked. Retry does not resend the page." · "The viewer connection is busy or closing. Close any other open viewers, then retry the connection here. The page remains blocked." · "The native route could not be cleared. It remains quarantined; loading is blocked." · "Retirement of the native route is unverified. Loading stays blocked." · "This viewer’s native route or Tor transport is stale. Retry prepares an empty viewer without replaying." · "The native route configuration failed. Loading stays blocked." · "The local routing worker could not start. Loading stays blocked." · "Preparing this viewer’s native route timed out. No page is replayed." · "The viewer route could not recover before refusal or the recovery deadline. Loading stays blocked." · "This destination is invalid or unsupported." · "I2P destinations are not supported."

Redirect/request feedback (Toasts): "pURL cannot display this redirect correctly. The response was blocked without an automatic retry." · request-failure plain-text page (HTTP 502, "Error when processing HTTP request"). Legacy: "Error :%1$s has occurred when loading the website. Please, try to refresh the page."

#### 2.3.1 Dialog — JavaScript with Tor / I2P (AlertDialog)
Shown before scripts run in a Tor/I2P viewer when the global JavaScript preference is on, and on "Review JavaScript choice".
- Title "JavaScript with Tor" / "JavaScript with I2P".
- Message (Tor): "Some page connections can bypass Tor and reveal your IP address when JavaScript is enabled. We recommend keeping JavaScript off. Continuing may help sites work, but reduces protection. JavaScript off does not guarantee anonymity. This choice applies only to this viewer."
- Message (I2P): "JavaScript can expose additional browser and system network paths, identifying data and fingerprinting. We recommend keeping it off for I2P. Enabling it is a choice for this viewer only and waits for its verified I2P route and document-start WebRTC removal. Scripts off does not guarantee anonymity. DNS hints, Safe Browsing and other unverified paths remain separate limitations."
- Buttons: positive "Keep off (recommended)", negative "Continue with JavaScript", neutral "Cancel" (keeps off, no load).

#### 2.3.2 Dialog — Native form consent
- Title "Allow forms with limited inspection?"
- Message "For this viewer, allow the browser engine to submit forms while scripts stay off. Bodies and successful responses cannot be inspected, and redirect requests are not counted. Cookies and redirects use normal browser rules instead of pURL’s extra restrictions. This enables future submissions only; no blocked form will be resent."
- Buttons "Enable form forwarding" / "Cancel".

#### 2.3.3 Dialog — Enable JavaScript (from forms notice) / Why enable JavaScript?
- Title "Enable JavaScript".
- Message "JavaScript lets websites run code and lets pURL inspect supported request bodies through its HTTP adapter. This restores adapter cookie, redirect and response controls for supported requests. Enable it only for sites you trust. The choice applies to this viewer, not your app-wide preference. Enabling scripts does not reload the page or resend a form." (+ Tor/I2P warning appended in private viewers).
- Enable variant: "Enable JavaScript" / "Cancel"; then Toast "JavaScript enabled for this viewer. Reload the page to use scripts and body inspection; Reload uses GET and does not resend a form."
- Help variant: "OK" only.

#### 2.3.4 Dialog — Onion override
Shown when an `.onion` URL is opened while Tor is off/not started.
- Title "Open onion destination with Tor?"
- Message "Open %1$s using Tor for this viewer? Your global routing preference will stay unchanged." + Tor DNS warning paragraph.
- Buttons "Open" / "Cancel" (Cancel/back closes the viewer).

#### 2.3.5 Dialog — Debugger 60-second prompt
- Title "Request still paused".
- Message "This request has been paused for over a minute:\n%1$s\nIt is not sent until you decide." or (response paused) "This request was already sent; its response has been paused for over a minute:\n%1$s\nDropping discards the response, but the server may already have acted on the request."
- Buttons "Keep waiting" / "Drop" / "Run all, debug off". Never auto-decides.

#### 2.3.6 Dialog — Save ("+") (`webview_save_dialog.xml`, custom Dialog, translucent violet `#9C602694`)
- Text "Select an action you want to perform."
- Buttons "Add To Address Book" (→ Address detail prefilled with URL and page title), "Download MHT archive" (→ capture, then system Create-document picker, default name `website-<host>-v_<dd-MM-yyyy_HH-mm-ss>.mht`), "Close".
- I2P refusal Toast: "I2P online archiving and I2P archive-child visits are unavailable until their separate routing and recovery checks pass. No archive or child request was started." (string still present; I2P export now gated per viewer).
- Unused strings: "Print To PDF", "Printing to PDF …", "Printing to PDF failed!".

#### 2.3.7 Dialog — Info/progress (`webview_info_dialog.xml`)
- Progress: "Archiving the website …" / "Opening saved snapshot…" with a "Cancel" button.
- Results: "Archiving was successful! Archived file can be found here: %1$s" · "The archive could not be saved. The destination may be incomplete." · "Saving the archive was interrupted. Start a new archive export when the page is available." · "Cannot open this snapshot. It may be unreadable, unsupported, ambiguous or over the import limits. Try an MHT/MHTML or standalone HTML file (at most 16 MiB; HTML at most 2 MiB)." — with "Close".
- Busy Toast: "A previous archive operation is still finishing. Please try again later."
- Permission Toasts: "The file read permission denied." / "The file write permission denied."

#### 2.3.8 Dialog — Console Log (`webview_console_dialog.xml`)
- Full-screen list of `dd.MM.yy HH:mm:ss` + message rows; title "Console Log"; button "Close".

Navigation: from editor Preview, address-book Visit, archive Links child, deep link routing; to Address detail, file pickers, I2P names (I2P), back.

Sample data:
- URL bar: `https://www.theguardian.com/technology/2026/oct/19/android-privacy-trackers`
- Route: "✓ Tor: Ready"; Page "✓ Page: Loaded"; Requests `37`.
- Direct sample: "◎ Direct" / "○ VPN: No VPN reported" / "◇ DNS leak: Not tested" / "△ WebRTC leak: Not tested" / "◌ Page: Loading".
- Request card: Type `GET` · URL `https://assets.guim.co.uk/static/frontend/js/bootstrap.js` · Proxy `SOCKS:127.0.0.1:9050` · User-Agent `Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0 Mobile Safari/537.36`.
- Response: HTTP `200` · Date `Mon, 19 Oct 2026 14:02:11 GMT` · Content Type `text/html; charset=utf-8` · Content Length `48213`.
- Console: `19.10.26 14:02:10  Sending GET request to https://www.theguardian.com/…` / `Received response for GET from …`.
- Debugger: "3 paused · next: POST https://www.example-shop.com/api/cart".

### 2.4 Archive import / saved snapshot viewer — `WebActivity` without URL ("Open Archive")

Purpose: open a local MHT/MHTML or standalone HTML snapshot with scripts off, no network resources, and optionally visit its links online after confirmation.

Initial (empty) state:
- Header "Preview" (no "+").
- Drop-zone: text "Open an MHT/MHTML or standalone HTML snapshot. Scripts stay off and missing resources are not fetched." + grey circle 46dp with upload icon (`stat_sys_upload`, no contentDescription) → system Open-document picker (`*/*`).
- Network panel and online actions hidden.

Archive panel (after import):
- Source category: "Offline snapshot" + "Source: %1$s (declared by saved page; unverified)" with %1$s "Web"/"Onion service"/"I2P · Eepsite", or "Unknown source".
- URL bar shows the snapshot file name, or "Saved snapshot".
- Notice: "Saved snapshot: scripts, forms and network resources are blocked. Missing content cannot be restored. Archives may contain sensitive information. Links may include hidden anchors and omit unsupported, duplicate or unsaved links."
- Recovery panel (when needed): status text ("Import the archive again." / "Display local snapshot" / "Preparing the confirmed online visit…" / "The online visit was cancelled. You can display the local snapshot." / "The local snapshot could not be displayed. Import again or try Display." / Tor/Direct preparation texts) + button "Display local snapshot" + "Cancel" (pending child).
- Links status: "Open a saved page to list its links." / "Links: %1$d · unsupported or unresolved: %2$d · duplicates omitted: %3$d" / "No supported online links were found in the saved main page." / "Links are unavailable because this page exceeds the indexing limits. The snapshot can still be viewed." / "This snapshot can be viewed, but its links cannot be interpreted reliably." / "The link list could not be prepared. No website was opened."
- Button "Links — open online".
- Tapping an in-page link: Toast "This is a saved snapshot. Use Links to confirm an online visit. Forms and automatic navigation are blocked."
- Tor archive link states: "Preparing the Tor route. Links from this archive to network pages are blocked until it is ready." · "Links from this archive to network pages are blocked because the browser is not routed through Tor. Retry connection checks the connection and opens nothing." · unsupported/busy/restart variants. Direct: "Preparing the direct browser connection…" · "This browser cannot establish the selected direct connection. The page stays blocked." · "The direct browser connection could not be prepared. Retry does not resend the page."

Dialog — Links list (AlertDialog): title "Links — open online"; each row three lines: destination label ("Web" / "Onion service" / "I2P · Eepsite" / "Invalid or unsupported destination"), anchor label, full URL; button "Close".

Dialog — Native Links confirmation: title "Open online?"; message "%1$s\n\nRoute: %2$s\n\nThis opens the live website in another viewer. It sends a fresh GET and may send ordinary browsing cookies. The fragment may be available to scripts enabled there. This confirmation does not promise safety or anonymity." (route "Tor"/"Direct"); for I2P: "%1$s\n\nRoute: I2P\n\nOpen the dedicated I2P viewer? It makes no connection until you confirm “Start I2P…”. Then choose “Load page” to send a fresh GET, which may send ordinary browsing cookies. …"; onion + Tor not started appends the onion message and DNS warning. Buttons "Open online" / "Cancel". Message text is selectable, LTR.

Sample data: file `website-www.bbc.com-v_19-10-2026_09-41-12.mht`; source "Source: Web (declared by saved page; unverified)"; "Links: 142 · unsupported or unresolved: 9 · duplicates omitted: 31"; row "Web\nClimate summit opens in Belém\nhttps://www.bbc.com/news/articles/c0lz3x".

### 2.5 I2P visit — `I2pVisitActivity` (extends viewer; inserts `i2p_visit_activity.xml` into the viewer's controls)

Purpose: dedicated fixed-I2P viewer with explicit Start/Load/Stop.

Inserted controls:
- Title "I2P visit" (24sp), destination URL (18sp), indeterminate ProgressBar 48dp (while connecting), notice text.
- Buttons: "Start I2P…" · "Cancel connecting" · "Stop I2P…" · "Load page" · "Check retirement again" · "I2P trusted names" (→ names editor).

Route summary (coloured text: off `#B3261E`/night `#FFB4AB`, pending `#A65E00`/`#F3BC66`, ready `#216E39`/`#9BD1A7`, plus symbols):
"◇ I2P: Not started" · "◌ I2P: Connecting" · "Connecting: %1$s" (phase) · "◌ I2P: Preparing viewer" · "✓ I2P route ready" · "◌ I2P: Stopping — stop not yet confirmed" · "● I2P off" · "⚠ I2P: Blocked" · "⚠ I2P: Recovery blocked — stop not confirmed".
Phases: "No active preparation", "Waiting for a startup observation", "Preparing private I2P worker", "Checking router state", "Reading trusted names", "Verifying bootstrap", "Using accepted cached peers", "Checking peer availability", "Connecting the I2P client", "Establishing tunnels".

Reason/notice line, one of: "I2P route ready. Choose Load for a fresh GET; a ready route does not prove that the page is reachable or authentic." · "Loading is unavailable until this viewer has a verified I2P generation and matching native route. No page request has been sent." · "I2P could not start: this Android version or the packaged I2P runtime is unsupported. …" · "This I2P URL form is unsupported. Use standard b32 or an accepted local readable name with HTTP port 80 or HTTPS port 443." · "No trusted local mapping exists for this exact name. The bookmark is unchanged; no router was started." · "Local naming authority is unavailable or needs explicit setup or recovery. Existing records have not been reset." · "Start was refused because current ownership or admission changed. …" · "Keep pURL in the foreground before starting I2P." · "I2P stopped or cannot start: the device is locked. …" · "I2P requires the device to be awake and interactive." · "I2P requires an unmetered network. Start was refused without starting a router." · "The required usable, unmetered default network is unavailable, blocked or cannot be verified. No automatic retry will run." · "Another viewer or I2P generation owns an incompatible route. …" · "Required foreground, device or network observations are unavailable. I2P remains blocked." · "Stopped: pURL left the foreground. Returning does not restart I2P or reload the page." · "Stopped: the required network was lost or changed. …" · "The previous session owner was lost or could not reattach. …" · "I2P stopped because a required resource or admission limit was reached. …" · "Connection failed: the ten-minute startup ceiling was reached. …" · "Session limit reached. …" · "The explicit stop or cancellation closed admission. …" · "Connection failed. No page or form will be replayed; …" · "This viewer’s I2P work was cancelled. Cancelling a viewer does not stop other I2P viewers." · "The bootstrap server rate limited this request. Wait, then choose Start again." · "The bootstrap server refused the request. Choose Start again later." · "Saved router state could not be prepared safely. …" · "To create the first I2P router identity, select the identity consent checkbox in Start. …" · wire-budget stops ("I2P stopped: the 256 MiB combined router/reseed traffic limit was reached." etc.).
Elapsed line: "Attempt: %1$d seconds elapsed; applicable limit: %2$d seconds remaining." + "I2P is still connecting. You can cancel at any time." / "Connecting is taking longer. We’ll keep trying; when ready, choose Load to open the page. The initial visit is no longer queued." / "I2P session expires within five minutes." / "I2P session expires within one minute."
Privacy notice: "I2P does not guarantee anonymity. DNS warning: controlled tests found page hints using Android’s resolver outside I2P with JavaScript off and on. …"
Details: "Route: fixed I2P; no clearnet or onion fallback. … Startup ceiling: 10 minutes; usable-session ceiling: 30 minutes …; generation ceiling: 40 minutes … Router direction limits: 64 KiB/s; combined router/reseed budget: 256 MiB; maximum 16 occupied connection slots. …" + "Observed stage: %1$s" + traffic "Last observed router/reseed channel bytes: received %1$d, sent %2$d, combined %3$d. Peer slots %4$d/%5$d; reseed slots %6$d/1. Observation age: %7$d seconds. …" or "Router/reseed traffic counters: not observed."

Dialog — Start I2P: title "I2P visit"; message = destination + "I2P uses network data and battery while connecting and browsing. This first version requires an unmetered network and stays active only while pURL is in the foreground. Leaving pURL, locking the device, losing the required network or changing networks ends the session. Coming back requires Start and then Load again."; unchecked checkbox "Create a first persistent router identity only if none exists. This separate choice never resets, replaces or repairs an existing or ambiguous identity. Leave unchecked to use an existing identity."; buttons "Open" / "Cancel".

Dialog — Stop I2P: title "Stop I2P…"; message "Stop ends all I2P work using this shared generation, including other compatible viewers. Sent data may be incomplete. Stopping remains visible until retirement and native route clearing are confirmed."; buttons "Stop I2P…" / "Cancel".

Sample data: `http://stats.i2p/cgi-bin/newhosts.cgi` or `http://ukeu3k5oycgaauneqgtnvselmt4yemvoilkln7jpvamvfx7dnkdq.b32.i2p/`; "Connecting: Establishing tunnels"; "Attempt: 74 seconds elapsed; applicable limit: 526 seconds remaining."; traffic "received 3481220, sent 911402, combined 4392622. Peer slots 9/16; reseed slots 0/1. Observation age: 2 seconds."

### 2.6 Address Book — `AddressBookActivity` (`address_book_activity.xml`, `address_book_item.xml`, `address_book_topic_item.xml`)

Purpose: saved links list with topic filtering.

Header: back circle "❮", title "Address Book", "+" circle (→ Add Address). No contentDescriptions.
- Button "Bookmark transfer" (→ 2.8).
- Topic row: label "Topics:" (12sp) + horizontal chip list: "All" then each topic ("No-Topic" for blank). Chip = 128dp-wide violet rounded box; selected = darker `#301547`, unselected = `#4A256B` (only difference is shade). Multi-select; "All" toggles every topic. Hidden when no topics.
- Record list (vertical cards, `background_violet`): name (15sp) + delete icon (36x32dp, `ic_delete`, no contentDescription); destination label ("Web" / "Onion service" / "I2P · Eepsite" / "Invalid or unsupported destination"); description (12sp); URL (15sp); topic (14sp, left) + timestamp `dd.MM.yy HH:mm:ss` (14sp, right). Tap card → edit (2.7).
- Empty: "No record found." (also shows "Loading …" first). Error: "The address book could not be opened. Saved data has not been reset. Try again later or use a compatible app version." (disables "+").

Dialog — Delete (`address_book_dialog_remove.xml`, translucent violet): "Do you really want to delete selected record: \n%1$s?" + "Yes" / "No" (TextViews styled as buttons); error line "The address could not be deleted. Try again later." Title string "Remove URL" (not visible on most themes).

Sample data:
- Topics: All · News · Privacy · Shopping · No-Topic
- Card: "Tor Project blog" · Web · "Release notes and security advisories" · `https://blog.torproject.org/` · Privacy · `14.10.26 21:07:33`
- Card: "DuckDuckGo onion" · Onion service · `https://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion/` · Privacy
- Card: "I2P stats" · I2P · Eepsite · `http://stats.i2p/` · No-Topic
- Card: "Headphones deal" · Web · `https://www.amazon.de/dp/B0BSHF7WHW` · Shopping

### 2.7 Add / Edit Address — `AddressBookDetailActivity` (`address_book_detail_activity.xml`)

Header: back circle, title "Add Address" or "Edit Address", delete circle (`ic_delete`, edit mode only).
- Storage error line (hidden): "The address could not be saved. Your edits are still here. Try again later." · "This URL already belongs to a saved address. No changes were saved. Your edits are still here." · "The original address is no longer saved. No changes were saved. Your edits are still here." · "The address book could not be opened. …" · "The address could not be deleted. Try again later."
- "Name:" field (hint "Insert Name"); error "Error: Name cannot be empty." (dark red `#840404` on grey).
- "Topic:" field (hint "Insert Topic"); free text (no picker of existing topics).
- "URL:" field (hint "Insert URL"); errors "Error: URL cannot be empty." / "Error: Enter a valid HTTP or HTTPS URL with a host."; live destination label under it.
- "Description:" 142dp multi-line field (hint "Insert Description (Optional)").
- Button row: "Clipboard" (edit only; copies URL; Toast "URL was copied to the clipboard: \n%1$s" or "URL copied") · "Save" · "Visit" (edit only → viewer/I2P visit).
- Delete dialog as in 2.6 (closes screen on success).

Entry: "+" in Address Book, tap card, viewer "Add To Address Book" (prefilled URL + page title).

Sample: Name "Guardian – Android trackers", Topic "News", URL `https://www.theguardian.com/technology/2026/oct/19/android-privacy-trackers`, Description "Read later; cleaned of utm_*".

### 2.8 Bookmark transfer — `BookmarkTransferActivity` (`bookmark_transfer_activity.xml`)

Purpose: export all bookmarks to readable JSON; import selected new bookmarks from JSON.
- Button "Back" (top, full width), title "Bookmark transfer".
- Buttons "Import bookmarks" (→ Open-document JSON picker), "Export all bookmarks" (prepares export), "Choose export destination" (visible in export-ready state; Create-document picker, default `purl-bookmarks.json`).
- Info text (state): "Readable JSON containing all bookmarks. Local storage is requested; document providers control their own network access. No bookmarked website is opened." · "Working… Cancel is available before application." · "The document provider is taking longer than 30 seconds. You can cancel. …" · "The complete readable JSON export is ready. Choose a new document. …" · "The complete export contains legacy URL or name values that cannot be imported as new bookmarks. …" · "Only selected new bookmarks are added. Saved, conflicting, duplicate, ambiguous and invalid rows are excluded. Unknown fields are ignored and not retained. Select at least one new bookmark to import." · "The address book changed. None of the selected batch was added. Review the refreshed result and explicitly confirm again." · "Finishing the authorized transaction. …" · "All bookmarks were exported and the document was closed successfully." · "Imported %1$d new bookmarks." · "Cancelled before application. No bookmarks were changed." · failures "Another transfer is still finishing …", "The full transfer is unsupported, malformed or exceeds its limits. …", "Address-book storage is unavailable. …", "Document transfer failed. …", "The previous transfer state was lost. …".
- Counts (preview): "New: %1$d · Already saved: %2$d · Conflicts: %3$d\nIdentical duplicates: %4$d · Ambiguous rows: %5$d · Invalid: %6$d\nIgnored fields: %7$d · Selected additions: %8$d".
- Preview list (240dp fixed height RecyclerView): per row a checkbox labelled with status ("New — selectable" enabled; "Already saved — excluded", "Saved URL conflict — excluded", "Identical file duplicate — excluded", "Ambiguous same-URL group — excluded", "Invalid row — excluded" disabled) and up to 6 lines: name / url / topic / description / timestamp (`(null)` for nulls).
- Button "Import %1$d new bookmarks" (preview only, needs ≥1 selected). Button "Cancel".

Sample: "New: 4 · Already saved: 12 · Conflicts: 1\nIdentical duplicates: 2 · Ambiguous rows: 0 · Invalid: 1\nIgnored fields: 3 · Selected additions: 4"; row "New — selectable / Mastodon privacy list / https://mastodon.social/@privacy / Privacy / (null) / 1760954400000".

### 2.9 Private library — `PrivateLibraryActivity` (programmatic RecyclerView in `private_library_activity.xml`)

Purpose: import saved HTML/MHT into private, no-backup storage as either a curated "Selected post" or the "Raw saved page"; review, Keep, Delete; Send live / Receive live.
Layout: title "Private library" (22sp), one RecyclerView of generated rows (16sp cloud TextViews, 48dp buttons, non-uppercase), bottom button "Back".
System back: in a pending state asks to abandon; while busy cancels.

Header (all modes): optional notice (live region) — "The previous process-local decision was lost. Import again for a new selection. Kept items appear when recovery completes." · "Select a valid text range or saved image, and check the format and size of edited fields." · "Saved content is malformed, unsupported, ambiguous or over a format limit. No selection was published." · "The selected document could not be read or closed. Nothing was imported." · "A private content limit was reached. …" · "The pending action was cancelled. Cleanup can remain pending." · "Cleanup is incomplete. Bytes remain counted and new work may be unavailable." · "Private content preparation is unavailable on this device. Bookmarks and ordinary browsing remain available." · "The private storage operation failed or its result is uncertain. …".
- Working: "Preparing private content…" / "Waiting for private resources to retire. New work remains unavailable." + "Cancel pending work".
- Always: "Not scanned. Malicious content may remain undetected. Validation and image conversion do not make content safe." + "Private library content is excluded from automatic backup and transfer. This is not encryption or secure erasure." + quota "Pending: %1$d bytes / 64 MiB. Kept: %2$d bytes / 256 MiB, %3$d / 128 items." + "Hidden items awaiting physical cleanup: %1$d".

Modes:
- LIBRARY: buttons "Receive live", intro "Import a saved file to select post content or review the whole raw page. Existing exports and bookmarks stay where they are.", "Import saved HTML/MHT" (Open-document picker), "Refresh / retry cleanup"; list of kept items as buttons labelled "%1$s · #%2$d · %3$d bytes" (kind "Selected post"/"Raw saved page"; Raw items add "Offline snapshot" + source line or "Source unavailable"); empty "No kept items.".
- CHOICE (after import): "Select text ranges and saved images yourself. Nothing is preselected. Saved CSS can hide offered text; extraction can change spacing. Attribution is unverified, and text or pixels can reveal sensitive details." + "Select post content" · "Review whole raw saved page" · "Delete pending content".
- SELECT: notice + "Selected items: %1$d. Saved candidates: %2$d." (+ "No usable saved text or supported images were found."); metadata fields "Source URL (optional, unverified)", "Author (optional, unverified)", "Date (optional, unverified)"; buttons "Prepare complete final preview", "Delete pending content"; selected items (editable text, or "Add saved image" label) each with "Move up" | "Move down" | "Remove"; section "Saved candidates — select explicitly"; text candidates (read-only selectable text; selection menu limited to Copy/Select all) + "Add selected text range"; images "Saved image %1$d × %2$d. Preview uses freshly converted pixels." + "Add saved image"; omitted "Image or media omitted: missing, unsupported or ambiguous saved bytes. Nothing is fetched."
- POST (final review): "Selected post", "Complete immutable preview. Review every record and all optional metadata. Attribution is unverified; visible text and pixels can reveal sensitive details.", "Images are newly encoded PNGs. Color or orientation can change; re-edit to remove an unwanted image. …", metadata lines (value or "Absent"), buttons "Keep"/"Kept" (disabled after), "Delete pending content"/"Delete", "Send live", "Re-edit selection"; record pager "Record %1$d of %2$d" with text or image ("Display final image", image 360dp fit or horizontal scroll at "Actual image size" / "Fit complete image"); "Previous record" / "Next record".
- RAW: "Offline snapshot", source line, "Raw saved page: the whole archive is retained, including hidden or sensitive data. This is not a sanitized Selected post. Scripts and online resources are blocked; missing content stays missing.", buttons "Keep"/"Kept", "Send live", "Delete pending content"/"Delete", "Links — open online" + links status (same Links dialogs as 2.4), "Display retained local page" → 480dp inline WebView (errors "The retained local page could not be displayed. Keep is unavailable until a fresh explicit local display succeeds.").
- Unused string: "Direct selection from a live page is unavailable: … Import a saved HTML/MHT file in the private library."

Dialogs: delete kept item "Delete this kept item? It disappears immediately; bytes remain counted until physical cleanup finishes. Delivered or exported copies cannot be recalled." · abandon "Delete this pending content and return to the library? The original document is not changed." — both "Delete" / "Cancel".

Sample: quota "Pending: 0 bytes / 64 MiB. Kept: 1843002 bytes / 256 MiB, 3 / 128 items."; items "Selected post · #12 · 48211 bytes", "Raw saved page · #13 · 1794791 bytes\nOffline snapshot\nSource: Web (declared by saved page; unverified)"; candidate text "Researchers found that 7 of 10 popular apps append tracking identifiers to shared links…"; image "Saved image 1200 × 675."; metadata Source `https://example-news.org/2026/10/link-tracking`, Author "J. Novak", Date "2026-10-18".

### 2.10 Send live / Receive live (inside Private library, LIVE / OPAQUE modes)

Purpose: short live peer-to-peer transfer via Magic Wormhole (both peers active).
Setup screen:
- Heading "Send live" or "Receive live"; "Both peers must remain active. The private code grants access to anyone who holds it; it does not prove a person’s identity. No automatic retry."; "The mailbox uses system-trusted TLS. The file relay uses the encrypted Wormhole file protocol without an outer TLS certificate. Custom peers must independently use the same servers."; servers "Mailbox: %1$s\nFile relay: %2$s:%3$d"; route "Tor"/"Direct"; route error "The confirmed Tor route is unavailable. Wait for readiness and confirm again; there is no Direct fallback."
- Send: kind + "%1$d bytes" (+ raw notice for Raw pages).
- Receive: field "Wormhole code" (no suggestions/autofill).
- Checkbox "Tor"; when checked, button "Start Tor" / "Retry connection" + status "Tor is ready. Confirm to start a fresh live session." / "Tor is preparing. No live session starts until you confirm." / "The confirmed Tor route is unavailable. …".
- Consent checkbox: send "I will share this fresh code privately with the intended friend." / receive "I received this code privately from the intended sender."
- Button "Confirm and create code" / "Confirm and connect" (requires consent) → confirmation dialog (servers, route, bytes, "Not scanned…", kind) with same button + "Cancel".
- Disabled button "Receive later" + "Later receipt is unavailable. Both peers must be active."; button "Close".
Running: code text (sender, e.g. 6 PGP words); offer "Unverified filename: %1$s\nDeclared size: %2$d bytes" + "Receive" / "Decline"; progress "%1$d / %2$d bytes"; "Expires in %1$d seconds"; "Cancel pending work".
End states (+ "Close"): "Transport acknowledged. The peer acknowledged the transport bytes; this does not prove saving, scanning or Keep." · "Offer declined. No payload was accepted." · "The pending action was cancelled. …" · "Received locally, but content admission was refused. No preview or Keep was allowed." · "The live session expired. Start again explicitly with a fresh code." · route lost · "The live operation ended without successful admission. Start again explicitly with a fresh code."
Received Selected post/Raw → goes to the normal POST/RAW review with Keep/Delete.
OPAQUE (unknown file): "Received locally. Stored bytes and their close/commit receipt were verified." + "Opaque file. Not scanned. No preview, extraction, installation or library Keep." + bytes + "The new external copy was written and closed successfully." + "Save to Downloads…" (warning dialog "Not scanned. Another application may process malicious content if you later open the copy. Choose a folder for a new generated file; existing files will not be overwritten. A failed or cancelled copy may leave a partial external file." → folder picker) + "Delete pending content".

Sample: code `7-guitarist-revenge-drumbeat-unicorn-tumor-hydraulic` (illustrative), "Unverified filename: notes-2026-10.pdf\nDeclared size: 248311 bytes", "120320 / 248311 bytes", "Expires in 212 seconds", "Mailbox: wss://relay.magic-wormhole.io:443/v1\nFile relay: transit.magic-wormhole.io:4001".

### 2.11 Sharing servers — `SharingServersActivity` (`sharing_servers_activity.xml`)

Purpose: choose Magic Wormhole servers for live delivery (local setting only).
- "Back" button, title "Sharing servers", "Magic Wormhole operates the official services shown below. pURL does not guarantee their availability, retention policy or the identity of your peer.", official pair text "Mailbox: %1$s\nMailbox host and port: %2$s\nFile relay: %3$s".
- Radio "Official Magic Wormhole servers" / "Custom servers".
- Fields (custom only): "Mailbox WSS URL (optional port and absolute path)", "File relay host (DNS name, IPv4 or IPv6)", "File relay port (1–65535)". Inline errors: "Enter a WSS URL with a valid host, optional numeric port and absolute path. Credentials, query, fragment, spaces and controls are not allowed." · "Mailbox URL exceeds 2048 UTF-8 bytes, including its canonical address." · "Enter a valid DNS name, IPv4, IPv6 or public v3 onion host, without a port, credentials or zone identifier." · "File relay host exceeds 255 UTF-8 bytes." · "Enter a numeric file-relay port from 1 to 65535." · "I2P endpoints are unavailable for Direct/Tor live delivery."
- "Effective addresses before Save" + pair or "Complete both endpoints to show their effective addresses. This draft has not been saved."
- Help texts: matching ("For custom servers, both people must independently set the same mailbox …"), roles ("The mailbox exchanges session messages over WSS and must use TLS 1.2 or later …"), privacy ("Server operators can observe connection IP addresses, timing, traffic sizes and rendezvous metadata. Tor does not guarantee anonymity. …").
- Status: "Loading saved servers…" · "Changes apply only to future explicit operations. Editing, Save and Restore make no connection, start no Tor router and create no code." · "Unsaved draft. Save applies this complete pair only to future explicit operations." · "Saving server pair…" · "Server pair saved. Current operations keep their previously captured servers." · "Saved server settings could not be read. …" · "Server pair could not be saved. …" · "A previous save is still finishing. …".
- Buttons "Save server pair", "Restore official defaults".

Sample: official `wss://relay.magic-wormhole.io:443/v1` / `relay.magic-wormhole.io:443` / `transit.magic-wormhole.io:4001`; custom `wss://wormhole.example.org/v1`, `transit.example.org`, `4001`.

### 2.12 I2P trusted names — `I2pNamesActivity` (`i2p_names_activity.xml`)

Purpose: local trust list mapping readable `.i2p` names to full Destinations. Never starts I2P.
- Heading "I2P trusted names", button "Back", notice "Local trust only. Pasted mappings and provenance are unverified until you explicitly accept them. This screen never starts I2P or visits a site. No reset or automatic repair."
- Status (+ "Mapping generation: %1$d"): "Reading or validating local mappings…" · "Local mappings. Editing a draft grants no trust." · "No naming setup has been accepted. Explicitly add a trusted mapping or review setup with no trusted names." · "Mapping record is corrupt. It is preserved; changes are blocked." · "Mapping state is ambiguous …" · "Mapping storage is unavailable. …" · "Another naming editor or write owns storage. …" · "Review the complete old/new mapping, then explicitly accept or cancel." · "Saving this exact accepted change… Closing the screen does not cancel the write." · "The mapping change was committed. Refresh before another decision." · "Unaccepted draft. Review again before making a change." · "Invalid, duplicate, conflicting, unchanged or oversized mapping. …" · "The accepted base became stale; …" · "The write outcome is uncertain …" · "Naming writer retirement failed …" · "Old I2P owners have not completed their real retirement barriers. …" · "Editor closed. Refresh to read storage; no decision is replayed." · "Local naming setup complete. No readable names are trusted. …"
- Buttons "Refresh from storage", "Review setup with no trusted names" (first use only).
- "Accepted mappings" single-choice ListView (192dp) of names; selected detail "Name: %1$s\nDestination: %2$s\nStandard b32: %3$s\nProvenance (unverified): %4$s" or "None"; button "Copy selected mapping to draft".
- Draft fields: "Exact ASCII name (.i2p)", "Full public Destination", "Your provenance (unverified)".
- Buttons "Review Add", "Review Replace", "Review Delete".
- Inline confirmation text: "%1$s\n\nOld mapping:\n%2$s\n\nNew mapping:\n%3$s\n\nAccept only if you trust this exact mapping. A change revokes the old I2P route; later browsing requires fresh Start and Load." or first-use "Start with no trusted names. Full .b32.i2p addresses can be used when I2P browsing is available. Readable .i2p names need mappings you explicitly trust. This step stores an empty name list and makes no network connection."
- Buttons "Explicitly accept this change" (or "Set up") and "Cancel this decision".

Sample (illustrative values, not a real matching pair): name `stats.i2p`; Destination (516+ chars base64) `Okd5sN9hFWx-sr0HH8EFaxkeIMi6PC5eGTcjM1KB7uQ0ffCUJ2nVKzcsKZFHQc7pLONjOs2LmG5H-2SheVH504EfLZnoB7vxoamhOMENnDABkIRGGoRisc5AcJXQ759LraLRdiGSR0WTHQ0O1TU0hAz7vAv3SOaDp9OwNDr9u902qFzzTKjUTG5vMTayjTkLo2kOwi6NVchDeEj9M7mjj5ySgySbD48QpzBgcqw1R27oIoHQmjgbtbmV2sBL-2Tpyh3lRe1Vip0-K0Sf4D-Zv78MzSh8ibdxNcZACmZiVODpgMj2ejWJHxAEz41RsfBpazPV0d38Mfg4wzaS95R5hBBo6SdAM4h5vcZ5ESRiheLxJbW0vBpLRd4mNvtKOrcEtyCvtvsP3FpA-6IKVswyZpHgr3wn6ndDHiVCiLAQZws4MsIUE1nkfxKpKtAnFZtPrrB8eh7QO9CkH2JBhj7bG0ED6mV5~X5iqi52UpsZ8gnjZTgyG5pOF8RcFrk86kHxAAAA`; b32 `7tbay5p4kzeekxvyvbf6v7eauazemsnnl2aoyqhg5jzpr5eke7tq.b32.i2p`; provenance "Copied from router console addressbook, 2026-10-12".

### 2.13 Settings — `SettingsActivity` (`settings_activity.xml`)

Header: back circle, title "Settings". Content in one violet scroll card:
- Switch "Protect screen content" (default ON) + description "Requests protection from screenshots, recordings, screen sharing and new recent-task previews of pURL. Device support varies. Turn off for screenshot/OCR tools or remote support. Accessibility text and external apps remain accessible. Cannot stop cameras, compromised devices or erase earlier captures. Copy, Share and Export still work." + status "Saving screen protection…" / "Screen protection could not be saved. The previous setting remains active." / "Screen protection could not be read. Protection is enabled until you save a new choice."
- Button "Sharing servers" (→ 2.11). Button "I2P trusted names" (→ 2.12). (Default Material purple buttons, not violet.)
- Section "TOR" (hardcoded heading): "TOR status" + switch (global Use Tor, default OFF) + description "If the TOR switch is enabled, the traffic of the application is redirected through the TOR network. TOR might make previews slower, and in extreme cases, it might not even work since some websites decide to block the TOR network traffic. Keep in mind that it is used only in the scope of this app (not outside of the app, like browser, etc.)."
- Section "JavaScript" (hardcoded): "Enable JavaScript" + switch (default ON) + "If turned on, the preview of the adjusted URL will load the website with allowed JavaScript. …"
- Section "Safe Browsing": "Enable Safe Browsing" + switch (default ON) + "Google Safe Browsing verifies URLs to protect users from potentially unsafe websites. When Safe Browsing is triggered, the app presents a warning and receives a network error."
- Section "Language": "The selected language is set for the whole app and related app features." + four flag tiles (50dp flag + label): "Czech" (cs flag), "English" (US flag), "Spanish", "Russian". Active tile darker violet. Tapping restarts Settings in the new locale.
- No theme setting: theme follows system DayNight. No I2P on/off toggle (I2P is per-visit Start/Stop). No Tor-start control here (switch only sets preference).

### 2.14 User Guide — `UserGuideActivity` (`guide_activity.xml` + 3 pages)

Header back circle, title "User Guide"; violet scroll area; bottom "Back" / "Next" buttons (Back hidden on page 1, Next hidden on page 3).
- Page 1 "How To Use": intro paragraph; "1. Context Menu" (+2 screenshots `guide_context1/2`), "2. Share Button" (+2 screenshots `guide_share1/2`), "3. Manual Entry".
- Page 2 "Parameters adjustments": intro + screenshot; "TOR switch" + screenshot; "Detail" + screenshot ("Removed parameters are highlighted with red color, while kept parameters with green color."); "Preview"; "Share".
- Page 3 "Dictionary": intro; "1. Tor" (two paragraphs), "2. URL", "3. URL parameters" (headings hardcoded English).
Content is from v1.1 era: no mention of Undo, explanations, I2P, archives, library, live sharing, Address Book, forms or debugger.

### 2.15 About — `AboutActivity` (`about_activity.xml`)

Header back circle, title "About". Sections:
- "App Version" → "v1.1.1" (hardcoded).
- "Description" → "pURL is a simple app that allows you to remove query string parameters from the URL. …" + button "User Guide".
- "Contact" → three tiles: "Twitter" (→ `https://twitter.com/zCat_App`), "E-mail" (→ mail chooser to `zcat-app@tuta.io`, subject "pURL"), "Website" (→ `https://cryptocrab.wz.cz/`). Labels hardcoded.
- "Our apps" → 6 promo cards (90dp icon + name + description), each opens Google Play: zCat, DeFi Overview, BTC Maxi, Taprot, Witcher Fan, Symbol Swap.
Note: links open via `websiteVisitRequest` (Custom Tab when Tor off).

### 2.16 Toasts and misc global feedback
- "URL was copied to the clipboard: \n%1$s" / "URL copied"; "This destination is invalid or unsupported."; "I2P destinations are not supported."; "Error: The URL must be an address of http or https protocol to be able to see the preview of the website." (legacy).

---

## 3. Current visual design summary

### Colour tokens (`values/colors.xml`)
| Token | Hex | Use |
| --- | --- | --- |
| `violet` | `#4A256B` | button tint, rounded tiles, chips |
| `sand` | `#E0CCED` | button text |
| `cloud` | `#D0CCD2` | primary text on gradient, borders |
| `sea` / `sand_font` | `#036D88` | status bar (`colorPrimaryVariant`), gradient end |
| `pink` | `#E4CDA9E4` | unused |
| `purple_200` | `#FFBB86FC` | night `colorPrimary` (default buttons) |
| `purple_500` | `#FF6200EE` | day `colorPrimary` (untinted buttons) |
| `purple_700` | `#FF3700B3` | unused |
| `teal_200` / `teal_700` | `#FF03DAC5` / `#FF018786` | secondary |
| `white` / `black` | — | text on cards |
| `i2p_visit_off/pending/ready` | day `#B3261E` / `#A65E00` / `#216E39`; night `#FFB4AB` / `#F3BC66` / `#9BD1A7` | I2P route summary text |

Themes: `Theme.PUrl` parent `Theme.MaterialComponents.DayNight.NoActionBar` (day) but `…DayNight.DarkActionBar` in `values-night` (dark mode shows an action bar with "pURL" above every screen's own custom header). Status bar `#036D88`.

### Drawables
- `background.xml`: full-screen vertical gradient `#522D7D` → `#A29C8E` → `#036D88` (90°). Used by almost every screen.
- `background_violet.xml`: card, translucent `#57803EBB`, 1dp cloud stroke, 5dp radius.
- `rectangle_border.xml`: field box, `#37C1C0C0`, 1dp cloud stroke, 5dp radius.
- `background_green.xml` `#4D8EFB91` / `background_red.xml` `#4FF67E7E`: kept/dropped parameter cards (and red error info rows).
- `background_rounded_violet.xml` `#4A256B` 10dp radius; `..._pushed.xml` `#301547` (selected state).
- `background_trans.xml`: top-rounded (100dp) translucent gradient behind home tagline.
- `circle_grey` (36dp, `colorControlHighlight`) for back/+/delete header buttons; `circle_green/orange/red` 15dp dots (only green referenced, as an unused `src` on the debug switch).
- Mipmaps: app icon `purl_round`, home logo `drop`, 20+ country flags (only cs/us/es/ru used), guide screenshots, contact icons, 6 promo app icons, unused `website_safe`/`website_threat`.

### Typography & dimensions
- System font only (no fontFamily). Sizes via `general_*` dimens in **sp** (8–30sp) and dp (−4 to 300dp); `values-sw600dp` scales everything ~1.5x for tablets.
- Headings 17–20sp cloud; body 13–16sp; promo copy 12sp; home title 30sp bold, tagline 24sp bold.
- Some text sizes wrongly use dp (`textSize="@dimen/general_16dp"` on the back "❮") so they ignore user font scale.

### Layout patterns
- Custom header row: 46dp grey circle "❮" back, centred 20sp title, optional right circle ("+" or delete). Newer screens (Bookmark transfer, Sharing servers, I2P names, Library) instead use a full-width "Back" button and a plain title, so headers are inconsistent.
- Content in translucent violet cards over the gradient; section headings = 17sp label + 2dp cloud divider + 13sp white description.
- Buttons: older screens tinted violet with sand text; newer screens default Material purple (`#6200EE` day / `#BB86FC` night). Uppercase on Material default, except Library (`setAllCaps(false)`).
- Feedback: Toasts and `info_layout` rows (16sp white text on red/violet card).
- Dialogs: mix of custom `Dialog` with translucent violet layouts (save, info, delete) and default `AlertDialog` (all consent flows, I2P, library, links).
- Everything is single-column, scroll-heavy; the viewer stacks ~15 panels above the WebView inside one ScrollView, so the page content starts far below the fold.

### UX / accessibility weaknesses noticed
- **Missing contentDescriptions**: header back/"+"/delete circles in Address Book, Address detail, Viewer, Settings, About, Guide (only the editor's back has one); address card delete icon; archive upload circle; home logo; flag tiles rely on child text only.
- **Small/odd targets**: address-card delete 36x32dp; advanced arrow 12dp; topic chips fixed 128dp wide (long topics truncate); `alert_params` 22dp; debug switch 24dp box.
- **Colour-only state**: parameter kept/dropped mainly green/red background (icon helps but "x" = keep-state and "+" = drop-state is counterintuitive); topic chip selection only by shade (`#4A256B` vs `#301547`); active language tile only by shade; I2P route colour (but has symbols).
- **Contrast**: cloud `#D0CCD2` text on the mid gradient (`#A29C8E` centre) is low contrast; translucent cards worsen it; green/red parameter cards with white text are low contrast.
- **Hardcoded / non-localized text**: "TOR", "JavaScript" headings; "Status:", "Console Log", "URL:", "Proxy:", "User-Agent:", "HTTP:", "Date:", "Content Type:", "Content Length:"; all "DEBUG: …" and request status lines; "v1.1.1"; "Twitter", "E-mail", "Website"; dictionary headings; dialog titles "Save dialog"/"Processing dialog"; placeholder "Error message", "description", "url", "Topic", "timestamp".
- **Raw internal names shown**: rule explanations display enum names (`YOUTUBE`, `DUCkDUCK`, `QUANT` for Qwant, `NATE` for Daum).
- **Hardcoded sizes**: 75dp URL fields, 142dp description, 240dp transfer list, 192dp I2P list, 90dp console preview, 360/480dp library images/web; dp-based text sizes.
- **Deep nesting**: RelativeLayout → LinearLayout → RelativeLayout → TextView chains; viewer is one ScrollView containing a WebView (nested scrolling conflict); duplicated legacy layouts `webview_import_activity.xml` and `web_preview.xml` are unused.
- **Wording**: very long legal-style notices everywhere (viewer, I2P, library, live) with no progressive disclosure; typos "No URL was not found!", "Error :%1$s"; "TOR status" switch actually toggles the global Tor preference.
- **Inconsistent navigation**: back circle vs "Back" button vs both; Home "Exit" button; dark mode adds an extra action bar.
- **Discoverability**: Advanced/debugger hidden behind a small text toggle; Address Book has no search/sort; topic is free-text with no suggestions; Send live only reachable from a library item review; Receive live duplicated on Home and Library.
- **User Guide outdated** (covers only v1.1 cleaning flow).
- **Viewer chrome**: no editable address bar, no back/forward/history, no progress bar; Load/Retry/Cancel/Close buttons full-width and stacked.
- Positive: editor already has 48dp targets, stacking action row, live regions on viewer status, inset handling, symbols+text in route status.

---

## 4. Feature priority guess

### Primary daily flow (must be one tap / front and centre)
1. Clean a link arriving via **Share** or **pURL - edit / pURL - cut** text selection (silent clipboard clean).
2. Editor: see Original vs Edited URL, parameter list with Keep/Drop, explanation, Undo, Reset.
3. **Share** cleaned URL (and implicitly copy).
4. **Preview** in the viewer with route status (Direct/Tor), page state, Load/Close.
5. Manual URL entry from Home.

### Secondary (regular, but one level deep)
- Address Book: list, topic filter, add/edit/delete, Visit, Clipboard; "Add To Address Book" from viewer.
- Global Tor switch (editor + Settings) and the Tor JavaScript decision dialog.
- Settings: language, JavaScript, Safe Browsing, Protect screen content.
- Download MHT archive from viewer; Open Archive (snapshot viewer) + Links — open online confirmation.
- Native forms consent / per-viewer Enable JavaScript (appears whenever scripts are off).
- User Guide, About.

### Advanced / expert (keep reachable, can be collapsed or behind "Advanced")
- Request inspector, console log, request debugger (Step/Drop/Run/Reload, 60 s prompt), I2P debugger timing.
- Network details (VPN/DNS/WebRTC scope text, leak limitations), route blocking diagnostics, Retry connection.
- Bookmark transfer (JSON import/export with per-row selection).
- Private library (Selected post curation, Raw saved page, Keep/Delete, quotas, cleanup).
- Send live / Receive live (Magic Wormhole) and Sharing servers configuration.
- I2P visit (Start/Cancel/Stop/Check retirement, identity consent, resource notice, phases, traffic counters) and I2P trusted names editor.
- Onion override confirmation (rare, automatic when needed).

### Candidates for removal/demotion (product decision, not assumed)
- Home "Exit" button, "Our apps" promo block, unused Print-to-PDF strings, unused legacy layouts and mipmaps.
