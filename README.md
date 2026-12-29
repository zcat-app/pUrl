# pURL

**pURL** (*pure URL*) is a privacy-focused Android app for cleaning link parameters, managing local bookmarks, keeping an app-private offline library, sharing files live via Magic Wormhole, and opening websites with explicit per-viewer routing.

**Android 11+ (API 30+)** · **GPL-3.0-or-later** · **2 permissions on Android 11+** (`INTERNET`, `ACCESS_NETWORK_STATE`) · **No pURL backend**

---

## pURL 2.1.0 — AI slop for privacy!

[![A woman winks and flashes a peace sign beside the pURL logo. Download the pURL 2.1.0 video.](docs/images/purl-2.1.0-video.jpg)](https://github.com/zcat-app/pUrl/releases/download/purl-v2.1.0/pURL-2.1.0.mp4)

[Download the 101-second tour](https://github.com/zcat-app/pUrl/releases/download/purl-v2.1.0/pURL-2.1.0.mp4) · MP4 · 1080p · 179 MiB

## Preview

| Clear cards — Home | Clear cards — Parameter cleaning | Clear cards — Tor viewer & details | Zorro (Night) — Home |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/01-home-clear.png" alt="pURL Home in Clear cards" width="190"> | <img src="docs/images/02-cleaning-clear.png" alt="Cleaning URL parameters in Clear cards" width="190"> | <img src="docs/images/03-viewer-tor-clear.png" alt="Tor viewer with Network details in Clear cards" width="190"> | <img src="docs/images/10-zorro-home-dark.png" alt="pURL Home in Zorro Night skin" width="190"> |

See the visual **[User Guide](docs/USER_GUIDE.md)** for the main screens and step-by-step guides.

---

## Features

- **URL parameter cleaning**: Clean links from Home, Android Share, text selection (`pURL - edit` / `pURL - cut`), or by setting pURL as your default browser so tapped links open in the cleaner first. Parameters are dropped by default (without labeling them as trackers), known-site rules keep essential parameters, every choice is explained, and session-only **Undo** goes back up to 20 steps.
- **Saved links**: Local bookmark manager with `Topics` filtering, search, sorting, destination labels (`Web`, `Onion service`, `I2P · Eepsite`), atomic editing, and readable JSON `Import / Export` with pre-import review.
- **Routed in-app viewer**: Every online viewer uses one fixed route — **Direct**, **Tor** (`.onion` and public web), **I2P** (`.b32.i2p` and trusted local `.i2p` names), or **Nym†** (public HTTPS mixnet) — with no silent fallback to Direct. Direct follows your global JavaScript setting (on by default); Tor, I2P, and Nym keep scripts off until per-viewer consent (with document-start WebRTC removal). Includes request inspection/debugging (`Step`, `Drop`, `Run`) and offline MHT snapshots.
- **Private library & live sharing**: App-private, no-backup library for `Selected post` snapshots (plain text + re-encoded PNGs without EXIF/GPS container metadata) and `Raw saved page` archives, plus relay-only **Magic Wormhole** `Send live` / `Receive live` with configurable `File limit` (1–2047 MiB, default 128 MiB) and official or custom servers.
- **Skins, screen protection & languages**: `Clear cards` (default; `Follow system`, `Light`, `Dark`) and `Zorro` (`Night` default, `Paper`, `Follow system`), `Protect screen content` (enabled by default), and 4 languages (`English`, `Čeština`, `Español`, `Русский`).

<sub>† **Nym availability**: Included in non-debuggable release builds across supported Android 11+ ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) on WebView providers supporting `PROXY_OVERRIDE` (and `DOCUMENT_START_SCRIPT` for consented scripts).</sub>

---

## Privacy & Network Boundaries

**Stays local**
- Link cleaning, Saved links, Private library storage, and Settings edits run locally on your phone. There is no pURL application backend.
- Saved links and Settings are included in Android backup and device transfer; the Private library and WebView profile are excluded.
- Files are accessed only through Android's system file picker (no broad storage permissions on Android 11+).

**Uses the network**
- Opening websites (in-app viewer or external `Browser`), Tor bootstrap and routing, I2P HTTPS reseed (StormyCloud) and routing, Nym gateways, directory/certificate-revocation validation, and the selected Web DNS provider (Android by default for Direct, Quad9 Secure by default for Nym), Google Safe Browsing (`Site checks`, enabled by default; can be turned off in Settings), and Magic Wormhole live transfers.

**Known limitations**
- **DNS hints & Safe Browsing**: Browser DNS hints can use Android's system resolver outside Tor, I2P, and Nym even with JavaScript off. Google Safe Browsing lookup routing is unverified.
- **Status vs. leak tests**: Viewer network details (**Details** in Direct/Tor, **Options → Network details** in I2P, **⋮ → Network** in Nym) show a passive Android `VPN` observation plus `DNS leak: Not tested` and `WebRTC leak: Not tested` — pURL does not run active leak tests.
- **Not Tor Browser**: pURL does not promise Tor Browser-equivalent anonymity or fingerprint resistance. Closing a Tor viewer does not stop pURL's process-lifetime Tor service until Android ends the pURL process (for example via Force stop).
- **Private library & received files**: Kept items live in Android's `noBackupFilesDir` (excluded from Android backup and device transfer, deleted on uninstall or Clear data, not encrypted at rest, and have no file export — only `Send live`; `Save a copy…` applies to opaque received files). Received content is **Not scanned** for malware.

---

## Download, Requirements & Building

- [Changes in pURL 2.1.0](CHANGELOG.md)
- **Requirements**: Android 11 or newer (API 30+).
- **Download**: Universal APK releases are published on [GitHub Releases](https://github.com/zcat-app/pUrl/releases) with `SHA256SUMS` and signing verification receipts (see [Release & verification guide](docs/process/releasing.md)). There is currently no Google Play or official F-Droid store listing.
- **zcat-app F-Droid repository**: Install and update via F-Droid, Droid-ify, or Neo Store using the [1-tap repository page](https://zcat-app.github.io/fdroid/) or repo URL `https://zcat-app.github.io/fdroid/repo` (repo signing SHA-256: `A3:44:DE:A5:1A:6B:35:5F:F2:2D:1A:20:83:E9:8F:39:E9:E3:CC:8E:A0:27:CA:2E:42:83:0A:FC:CD:6A:2A:59`).
- **Obtainium**: Add `https://github.com/zcat-app/pUrl` using the **GitHub** source with release-title regex `^pURL [0-9]+\.[0-9]+\.[0-9]+$` and APK regex `^purl-[0-9]+\.[0-9]+\.[0-9]+\.apk$` (prereleases disabled, sort by date).
- **Signing certificate (AppVerifier / `apksigner`)**: Verify `crypto.crab.app.purl` (`CN=pURL, O=zcat-app`, RSA-4096) against the official SHA-256 fingerprint. The published 2.0.0 APK uses v3. Check each release with `apksigner verify --verbose --print-certs`.
  `96:3F:73:A9:76:50:86:88:7C:36:EA:7C:F4:7E:51:F7:41:24:CC:CC:6D:2C:38:EE:52:3C:90:AB:51:01:C5:2E`
- **Building from source**: Building requires JDK 25, a locally source-built Realm JNI Maven repository (OpenSSL 3.5.10), and native toolchains (Android NDK, Go for Magic Wormhole, and Rust for Nym). See the [Contributor guide](AGENTS.md), [Corresponding source index](corresponding-source/README.md), and [Dependency upgrade guide](docs/process/dependency-upgrade.md).

---

## Documentation & Licence

- **[User Guide](docs/USER_GUIDE.md)** — visual overview and step-by-step guides
- **[Product Specification](docs/SPEC.md)** — baseline product contract and privacy boundaries
- **[Architecture](docs/ARCHITECTURE.md)** — codebase structure, screens, and limitations
- **[Contributor Guide](AGENTS.md)** — build setup, validation, and workflow
- **[Local Device Testing](docs/process/local-testing.md)** — resource-aware emulator and device test runner
- **[Dependency Upgrade Guide](docs/process/dependency-upgrade.md)** — Tor, Nym, and Magic Wormhole upgrade notes
- **[Licences and Credits](docs/licensing.md)** — pURL-owned code is licensed under **[GPL-3.0-or-later](LICENSE)** ([scope](LICENSING.md)); third-party libraries and artwork keep their own licences

Contact: [GitHub](https://github.com/zcat-app/pUrl) · [Bluesky (`@zcat-app.bsky.social`)](https://bsky.app/profile/zcat-app.bsky.social)
