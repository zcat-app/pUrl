# pURL 2.0.0 User Guide

Welcome to **pURL** — a friendly front door into everyday privacy tools on Android.

You do not need a technical background to use pURL. Start by cleaning links before you share them, and try private routes like **Tor**, **I2P**, **Nym**, offline snapshots, or **Magic Wormhole** file sharing whenever you are ready. Each section below explains the big picture in plain language and links to a visual, click-by-click walkthrough.

*Button names below match the English **Clear cards** UI in pURL 2.0.0 (the optional **Zorro** skin occasionally uses shorter labels). pURL also ships a built-in localized **Guide** (English, Czech, Spanish, Russian) under **Menu → Guide** or **About → Guide**.*

---

## Skins & Navigation

pURL comes with two visual styles (switch anytime in **Settings → Appearance**):

- **Clear cards** *(default)*: Four bottom tabs — **Clean**, **Saved**, **Visit**, and **Library** — plus top-right **Settings** and **Menu**.
- **Zorro**: A compact dark task home (**Clean**, **Visit**) with a top-right **Settings** icon and a bottom **Menu** sheet for everything else.

| Clear cards (Light) | Zorro (Night — default) |
| :---: | :---: |
| <img src="images/01-home-clear.png" alt="Clear cards Home screen" width="220"> | <img src="images/10-zorro-home-dark.png" alt="Zorro Night Home screen" width="220"> |

---

## 1. Getting Started: 4 Ways to Send a Link to pURL & Clean It

Many web links carry extra pieces after `?` that reveal where you came from or who shared the link. pURL strips extra parameters **locally on your phone** — without opening the website — while keeping the parts the page actually needs (like a YouTube video ID).

You can start from almost anywhere on your phone:
- **Share** a link from another app to **pURL**.
- **Highlight a link** in text and pick **`pURL - edit`** or **`pURL - cut`** from Android's contextual menu.
- **Tap any link** directly after setting pURL as Android's default browser.
- **Paste** a link inside pURL (pURL reads your clipboard only when you tap **Paste**).

| Clear cards — Parameter editor | Zorro (Night) — Parameter editor |
| :---: | :---: |
| <img src="images/02-cleaning-clear.png" alt="Cleaning parameters in Clear cards" width="220"> | <img src="images/11-zorro-cleaning-dark.png" alt="Cleaning parameters in Zorro Night" width="220"> |

👉 **[Step-by-step walkthrough: Send a link to pURL & clean it](guide/clean-links.md)**

---

## 2. Save, Organize & Back Up Links (`Saved`)

Keep your own bookmark list right on your phone — no account and no cloud sync required. Every saved link is automatically labeled **Web**, **Onion service**, or **I2P · Eepsite**, and you can filter by **Topics** or back everything up to a readable JSON file.

<img src="images/06-saved-clear.png" alt="Saved bookmarks with Web, Onion service, and I2P Eepsite badges" width="220">

👉 **[Step-by-step walkthrough: Save, organize & back up links](guide/saved-links.md)**

---

## 3. Browse Privately: Direct, Tor, I2P & Nym (`Visit`)

Instead of silently switching connections behind your back, pURL lets you pick **one fixed route** for each website you open — and never falls back to Direct if your private route is unavailable.

- **Direct**: Your phone's normal connection (including any system VPN you run).
- **Tor**: Routes a website — or a hidden **`.onion`** address — through the built-in Tor network without installing another app.
- **I2P**: Opens hidden **`.b32.i2p`** and trusted **`.i2p`** websites through pURL's built-in I2P router (chosen automatically from the `.i2p` address rather than the 3-button route toggle; requires an unmetered network while pURL is on screen).
- **Nym Mixnet**: Routes public **`https://`** websites through the Nym mixnet (available in release builds on supported Android 11+ devices, on unmetered networks while pURL is on screen).

| Choosing a route on Visit | Explicit I2P confirmation |
| :---: | :---: |
| <img src="images/05-visit-routes-clear.png" alt="Visit screen with Direct, Tor, and Nym route selector" width="220"> | <img src="images/08-i2p-visit-clear.png" alt="Visit through I2P confirmation dialog" width="220"> |

- 👉 **[Step-by-step walkthrough: Browse with Tor & open `.onion` sites](guide/tor-and-onion.md)**
- 👉 **[Step-by-step walkthrough: First-time I2P setup & opening `.i2p` sites](guide/i2p-setup.md)**
- 👉 **[Step-by-step walkthrough: Set up & browse with Nym Mixnet](guide/nym-mixnet.md)**

---

## 4. See What a Page Requests & Save Offline Snapshots

Curious what a webpage loads in the background, or want to save a page to read offline later?

- **Status & Network details**: See your active route, whether **Scripts** are on or off, and honest privacy warnings in one tap.
- **Debugging**: Pause page requests before they are sent, inspect them one by one, and choose to **Step** (allow) or **Drop** (block).
- **Offline snapshots**: Save any loaded page as an **MHT archive** and reopen it offline later — page scripts, forms, and document network fetches stay blocked *(not an all-process offline guarantee)*.

| Tor viewer & Network details | Direct viewer & Debugging panel |
| :---: | :---: |
| <img src="images/03-viewer-tor-clear.png" alt="Tor viewer with Network details" width="220"> | <img src="images/04-viewer-inspect-clear.png" alt="Direct viewer with Debugging panel open" width="220"> |

👉 **[Step-by-step walkthrough: Inspect requests & save offline snapshots](guide/debug-and-archive.md)**

---

## 5. Private Library & Live File Sharing (`Library` + Magic Wormhole)

- **Private library**: Import a saved webpage to keep either the whole **Raw saved page** or a cleaned **Selected post** (text you pick plus freshly re-encoded PNG images with EXIF/GPS container metadata stripped). Stored in Android's no-backup app storage (deleted if you uninstall pURL).
- **Magic Wormhole (`Send live` / `Receive live`)**: Send **any file** (up to your **File limit**, default 128 MiB) or a kept Library item end-to-end encrypted through a relay server to a friend using a one-time 6-word code — no account or cloud upload needed, as long as both phones are open at the same time.

<img src="images/07-library-clear.png" alt="Private library with Import, Receive live, Send live, and storage quota" width="220">

👉 **[Step-by-step walkthrough: Private library & Magic Wormhole live file sharing](guide/library-and-wormhole.md)**

---

## 6. Settings at a Glance

- **Connection**: **Browsing** (**Tor** default-route switch — off by default, **JavaScript** for Direct viewers, and **Site checks** / Safe Browsing — enabled by default with unverified lookup routing), **Nym Mixnet** (Entry & Exit defaults), **I2P addresses**, and **Transfer servers** (Official or Custom Magic Wormhole servers + **File limit**).
- **App**: **Appearance** (**Clear cards** or **Zorro**, each remembering its own light/dark/system mode), **Language** (`English`, `Čeština`, `Español`, `Русский`), and **Screen protection** (**Protect screen content**, enabled by default to help block screenshots and app previews — *turned off only while capturing these screenshots*).

<img src="images/09-settings-clear.png" alt="Settings screen showing Connection and App sections" width="220">

---

## Quick Reference: Routes & Limits

| Route | Works with | Network & lifetime | JavaScript default | WebRTC removal | MHT archiving |
| --- | --- | --- | --- | --- | --- |
| **Direct** | Ordinary `http(s)` | Any network | Global setting (on) | No | Yes |
| **Tor** | Ordinary `http(s)` & v3 `.onion` | Any network; process-lifetime Tor service | Off (asks first) | Yes | Yes |
| **I2P** | `.b32.i2p` & trusted `.i2p` (ports 80/443) | Foreground + unmetered only (30/40 min, 256 MiB) | Off (asks first) | Yes | Yes |
| **Nym** | Public `https` (port 443) | Foreground + unmetered only; idle data use | Off (asks first) | Yes | Yes |
| **Saved snapshot** | Local MHT/MHTML/HTML | Offline (network blocked) | Always off | N/A | N/A |

**Key limits**: Cleaning Undo `20 steps` · Bookmark JSON import `8 MiB / 10,000 rows` · Offline archive / Selected post `16 MiB` (HTML `2 MiB`) · Private library `256 MiB / 128 items` · Live file sharing `1–2047 MiB` (default `128 MiB`; `5 min` for sends ≤16 MiB and preview-mode receives, `2 h` for larger sends and file-only receives, `60 s` no-progress).

**Not available in 2.0.0**: **Receive later** (offline/async Wormhole transfers) · Direct post selection from a live web page (save as MHT first) · Active DNS/WebRTC leak tests (shown as **Not tested**) · Nym in debuggable builds.
