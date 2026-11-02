# Screen-capture protection amendment

2026-10-09. **Exact default-on amendment approved and adopted as SPEC U-2; implementation and runtime verification are pending.**
[P-050](../plan/tickets/P-050-screen-capture-protection.md) owns implementation and verification.
The fresh Astra/medium review approved presentation; the user then explicitly approved
the exact six clauses. See the [approval receipt](../verification/P-050-screen-capture-approval/manifest.json) and preserved approved proposal.

## Recommended owner choice

Recommend one local **Protect screen content** switch in Settings, enabled when
its preference is absent, for both new installations and upgrades. This is a
proposed default requiring approval. The user can turn it off for screenshots,
remote support or tools that require screen pixels; there is no automatic expiry,
per-route exception or hidden temporary bypass. Off-by-default is the alternative
if preserving existing screenshot workflows matters more than initial protection.

Cover the whole pURL UI rather than only Tor: URL drafts, saved links, local
archives and request details can be sensitive on any route. A viewer-only control
would leave bookmark and console dialogs outside the obvious privacy boundary.

## Proposed SPEC addition: U-2 Screen-capture protection

1. Provide a persistent local Settings switch named **Protect screen content**.
   When no saved preference exists, it is enabled, including after an upgrade.
   Explain its screenshot, recording, screen-sharing and accessibility tradeoffs
   next to the switch. Labels, state and explanation use the four shipped locales.
2. When enabled, request Android secure-window protection for every pURL-owned
   Activity window and every pURL-owned dialog or popup window before displaying
   pURL content. This includes the editor, bookmarks/transfer, Direct and Tor
   viewers, imported archives, online archive children, confirmations and request
   inspection. UI-less routers apply the policy to any window they display.
3. A successful setting change updates all existing pURL-owned Activity and
   dialog/popup windows, including other visible windows in multi-window mode.
   New, resumed and recreated windows use the current setting. Do not recreate a
   viewer, reload a page, replay a request, reset a draft or restart a transfer to
   change this display policy. If saving the preference fails, keep the previous
   setting and window policy and show a localized failure; do not report success.
4. With protection enabled, ask Android not to make new content-bearing recent-task
   previews. On API 33+ explicitly disable Activity recents screenshots; on older
   supported Android use secure windows and verify the observed result. Blank or
   theme-only previews are acceptable. Disabling restores ordinary platform capture
   policy, without promising immediate replacement of an existing task preview.
5. This is a platform request with device-dependent enforcement, not a guarantee
   against all capture. It cannot stop a physical camera, a compromised OS, or
   erase earlier screenshots, recordings or task snapshots. It does not protect
   third-party browsers/Custom Tabs, the system share sheet, file pickers, keyboards
   or other applications, and does not prevent intentional copy/share/export.
6. Preserve accessibility labels, focus, actions, TalkBack and magnification.
   Protection does not deny accessibility-node access or make accessible text
   confidential. Tools relying on screenshots/OCR may lose access to pixels;
   explain that turning protection off may be necessary for such tools. Do not
   disable accessibility services, add capture-detection permissions, or claim
   DRM, secure erasure, networking, storage or malware protection from this setting.

## Platform basis and limits

Android's [FLAG_SECURE reference](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#FLAG_SECURE)
provides the window mechanism. The [Android security guide](https://developer.android.com/security/fraud-prevention/activities)
warns that enforcement and recording coverage have limitations, especially on
older devices, and that overlay attacks need separate controls. This proposal
adds no overlay-blocking feature or background service.

[setRecentsScreenshotEnabled](https://developer.android.com/reference/android/app/Activity#setRecentsScreenshotEnabled(boolean))
is available from API 33 and concerns recent-task imagery specifically. It does
not replace secure-window protection of the foreground UI.

The [AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#ERROR_TAKE_SCREENSHOT_SECURE_WINDOW)
separately documents a secure-window screenshot failure on API 34+ and
[getRootInActiveWindow](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#getRootInActiveWindow())
for retrieving accessibility nodes. Pixel protection and node access are distinct;
actual TalkBack compatibility remains a required device check.

These are official API/documentation facts, checked 2026-10-09. No pURL capture,
recent-task or assistive-technology runtime result is claimed by this proposal.
