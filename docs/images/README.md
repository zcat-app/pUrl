# Documentation Screenshots (`docs/images/`)

## Clean Screenshots

The 10 remaining clean PNG screenshots (`720×1600`) were captured from a fresh pURL 2.0.0 debug build (`main @ 673c272`) on a read-only Android 16 (API 36) emulator using synthetic/placeholder data only. The original numbering is preserved. Screenshot `07` was retired because its Library actions are outdated.

## Annotated Walkthrough Screenshots (`docs/images/guide/*.png`)

15 annotated lossless PNG screenshots (`720×1600`, ~1.32 MiB total) with rounded highlight borders and numbered callout badges (`1`–`4`) generated from Android `uiautomator` widget bounds and visual layout coordinates. Used across the dedicated step-by-step guides in `docs/guide/*.md`.

## Capture Setup

- **Status bar**: Android SystemUI demo mode (`12:00`, battery 100%, notifications hidden).
- **Screen protection**: **Protect screen content** (`FLAG_SECURE`) was temporarily turned off in **Settings → Screen protection** during capture so `adb exec-out screencap -p` could record pixels; it is **enabled by default** in pURL.
- **JavaScript setting**: Turned off in **Settings → Browsing** before capturing the Direct viewer screenshots so `Scripts off` is shown; JavaScript is **enabled by default** for Direct viewers.
- **Nym visibility in debug captures**: **Visit**, **Clean**, and **Settings** display Nym route controls based on URL syntax even in debug builds, while runtime Nym Start remains gated to non-debuggable release builds.
- **Optimization**: Re-encoded losslessly with Pillow (`optimize=True, compress_level=9`).

## Synthetic / Placeholder Dataset (Zero Personal Data)

- **Cleaning URL**: `https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42&si=demo_share&utm_source=demo` (standard public placeholder video ID; `v` kept by bundled YouTube `Site rule`, `t=42` toggled to `Your choice` in `02` / `clean-03-params`, `si` and `utm_source` dropped by `Default choice`).
- **Viewer & Visit URL**: `https://example.com` (IANA-reserved documentation domain).
- **Saved bookmarks**:
  - `Example Docs` → `https://example.com/docs` (`Web`)
  - `Example Onion` → synthetic valid-checksum v3 `.onion` derived from 32×`0x42` bytes (`Onion service`)
  - `Example Eepsite` → `http://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.b32.i2p/` (`I2P · Eepsite`)
- **I2P confirmation**: `http://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.b32.i2p/` after initializing an empty local `I2P addresses` list.
- **Private library & Send live**: Synthetic 471-byte HTML article (`demo-article.html`, *"Keeping Shared Links Clean"*).

## Store / Fastlane Reuse Notes

- For a store tour, use `01`–`06` and `08` in order. Verify each screen against the release build before publishing.
- Resolution is `720×1600` (9:20, matching the repo's emulator AVD).
