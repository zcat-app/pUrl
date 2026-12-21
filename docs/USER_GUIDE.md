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

On Home, open **Menu → Library** in either skin. Clear also has a **Library** tab. For live sharing, **Menu → Transfer** opens the send and receive choices directly.

- On a loaded page, choose **Save → Extract selected content** to open a temporary private copy in the composer. Select a text range and tap **Add**, or choose **Add saved image**. Edit and arrange the items, then tap **Preview**. Only **Keep** adds the post to the Library. No separate file export or import is needed.
- **Library → Import saved HTML/MHT** lets you keep the whole **Raw saved page**, including hidden data, or create a **Selected post**. pURL converts selected images to fresh PNGs without EXIF/GPS metadata. Details visible in the picture remain visible. Android excludes Library items from backup and removes them when you uninstall pURL.
- For Magic Wormhole, choose **Send a file** or **Receive a file**. Both devices must stay active. The sender shares a fresh code privately after **Create code**. Before connecting, the recipient chooses **Preview** for supported pages and posts or **File only** to save a copy without preview or Library storage.

👉 **[Step-by-step walkthrough: Private library & Magic Wormhole live file sharing](guide/library-and-wormhole.md)**

---

## 6. Settings at a Glance

- **Connection**: **Browsing** (**Tor** default-route switch — off by default, **JavaScript** for Direct viewers, and **Site checks** / Safe Browsing — enabled by default with unverified lookup routing), **Nym Mixnet** (Entry & Exit defaults), **I2P addresses**, and **Sharing servers** (Official or Custom Magic Wormhole servers).
- **Size limits** has two independent settings.
  - **Web archive limit** starts at **64 MiB**. Choose **128 MiB** for larger new archives. Lowering it later leaves kept pages available.
  - **File transfer limit** sets the largest file you can send or receive through Magic Wormhole. The **File transfer limit** shortcut in Library changes the same setting.
- **App**: **Appearance** (**Clear cards** or **Zorro**, each remembering its own light/dark/system mode), **Language** (`English`, `Čeština`, `Español`, `Русский`), and **Screen protection** (**Protect screen content**, enabled by default to help block screenshots and app previews — *turned off only while capturing these screenshots*).

---

## Quick Reference: Routes & Limits

| Route | Works with | Network & lifetime | JavaScript default | WebRTC removal | MHT archiving |
| --- | --- | --- | --- | --- | --- |
| **Direct** | Ordinary `http(s)` | Any network | Global setting (on) | No | Yes |
| **Tor** | Ordinary `http(s)` & v3 `.onion` | Any network; process-lifetime Tor service | Off (asks first) | Yes | Yes |
| **I2P** | `.b32.i2p` & trusted `.i2p` (ports 80/443) | Foreground + unmetered only (30/40 min, 256 MiB) | Off (asks first) | Yes | Yes |
| **Nym** | Public `https` (port 443) | Foreground + unmetered only; idle data use | Off (asks first) | Yes | Yes |
| **Saved snapshot** | Local MHT/MHTML/HTML | Offline (network blocked) | Always off | N/A | N/A |

### Key limits

- Cleaning Undo retains 20 steps. Bookmark JSON import accepts up to 8 MiB and 10,000 rows.
- MHT/MHTML archives can be up to 64 MiB by default or 128 MiB by choice. Standalone HTML and the main HTML in an archive are limited to 2 MiB. A Selected post can be up to 16 MiB. Library holds up to 256 MiB across 128 items.
- Live file transfers accept **1–2047 MiB** as the configured limit, with **128 MiB** as the default. **Preview** uses the lower of the file and archive limits for pages, and the lower of the file limit and 16 MiB for posts.
- Sending up to 16 MiB allows five minutes. Larger sends allow two hours. **Preview** receives allow five minutes when the displayed page limit is at most 16 MiB and two hours above that. **File only** receives allow two hours. Transfers stop after 60 seconds without progress.

**Not available in 2.0.0**: **Receive later** (offline/async Wormhole transfers) · Active DNS/WebRTC leak tests (shown as **Not tested**) · Nym in debuggable builds.
