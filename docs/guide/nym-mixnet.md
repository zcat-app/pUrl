← [Back to User Guide](../USER_GUIDE.md)

# Set Up & Browse with Nym Mixnet

**Nym** lets you visit regular public **`https://`** websites (port 443) through the Nym mixnet — built directly into pURL's non-debuggable release builds on Android 11+ across supported ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) when your Android WebView supports `PROXY_OVERRIDE`.

> **How Nym Mixnet works (optional):** Unlike a regular VPN (which sends packets straight through one server with the same timing), a **mixnet** breaks your traffic into fixed-size encrypted packets, mixes them with other users' packets and cover traffic across multiple hops, and sends them out through an Exit node. This makes timing correlation much harder.
>
> **Honest trade-offs:** Because a mixnet sends cover traffic, **Nym can use data even while a page sits idle** and requires an **unmetered network** (Wi-Fi) plus **pURL in the foreground**. Starting Nym also validates directory and certificate-revocation data (including cleartext CRL hosts), and loading a page sends DNS queries through Nym to Quad9 (which sees destination hostnames). Browser DNS hints can still use Android's resolver, and another app on the same phone can deliberately use the local Nym listener.

---

## Step 1 — *(Optional)* Choose Default Entry & Exit Nodes

You can leave both on **Automatic**, or pick your own defaults in **Settings → Nym Mixnet**:

<img src="../images/guide/nym-01-settings.png" alt="Nym Mixnet settings annotated with 1 Entry, 2 Exit" width="260">

- **① Entry**: Where your phone joins the Nym mixnet. Tap to search and pick a gateway, or leave **Automatic**.
- **② Exit**: Where your traffic leaves the Nym mixnet for the website. Tap to pick from verified exits, or leave **Automatic**. *(Note: **Automatic** excludes the Lille exit with Quad9 because Quad9 refuses queries from France; manually choosing Lille may fail DNS lookups. You can also override Entry or Exit for a single session inside the Start confirmation dialog.)*

---

## Step 2 — Pick `Nym` on the `Visit` Screen

Open **Visit** (or pick **Nym** from the Cleaning editor's **Visit** bar):

<img src="../images/guide/nym-02-visit.png" alt="Visit screen annotated with 1 Public https link, 2 Nym route, 3 Open" width="260">

- **① Enter a public `https://` address**: Nym admits public HTTPS hostnames on port 443 (IP literals, `.onion`, `.i2p`, local/private names, and non-443 ports are refused).
- **② Select `Nym`**: Applies to **this visit only** (your saved Direct/Tor default stays unchanged).
- **③ Tap `Open`**:
  - If your link contains embedded `user:pass@` sign-in info, pURL pauses and asks **Open this link?** — tap **Clean** *(recommended, strips the credentials)*, **Continue** *(keeps them for this initial load only)*, or **Cancel**.

---

## Step 3 — Confirm, Browse & Stop Nym

1. Review **Visit through Nym** (destination, Entry/Exit nodes, foreground + unmetered Wi-Fi rule, idle data use, Quad9 DNS disclosure, and privacy limits).
2. Tap **Connect and open** *(first Start of a new ordinary viewer — connects and opens the page once when ready)* or **Start Nym** *(prepares the route first; tap **Load** when **Nym ready** appears)*. *(When entering Nym from the `user:pass@` sign-in prompt or from an offline archive link, **Connect and open** is omitted — use **Start Nym**, then **Load**.)*
3. **JavaScript stays off by default** (recommended; enabling it requires per-viewer consent and WebView `DOCUMENT_START_SCRIPT` support for document-start WebRTC removal).
4. **When you are done**: Open the **three-dot menu (`⋮`)** in the viewer header and tap **Stop Nym** (closing the viewer also retires the Nym worker).

---

← [Previous: First-time I2P setup](i2p-setup.md) · [Back to User Guide](../USER_GUIDE.md) · Next: [Inspect requests & save offline snapshots →](debug-and-archive.md)
