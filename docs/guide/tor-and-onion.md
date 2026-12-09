← [Back to User Guide](../USER_GUIDE.md)

# Browse with Tor & Open `.onion` Sites

pURL includes Tor built right in — you do not need to install Orbot or another app to visit regular websites over Tor or open `.onion` addresses.

> **How Tor works (optional):** Normally your phone connects straight to a website, which sees your home or mobile IP address. Tor instead encrypts your connection in layers and bounces it through three volunteer relays around the world. The website only sees the last relay, not your home IP. For `.onion` addresses, the traffic stays completely inside the Tor network from end to end.
>
> **Honest limits:** Tor inside pURL is a helpful privacy step, **not** Tor Browser-equivalent anonymity. Some browser DNS hints can still use Android's resolver outside Tor even with JavaScript off, and other apps on your phone keep their own connections.

---

## Step 1 — Choose Tor on the `Visit` Screen

Open the **Visit** tab (or use **Tor** inside the Cleaning editor):

<img src="../images/guide/tor-01-visit.png" alt="Visit screen annotated with 1 Link to open, 2 Tor route, 3 Open" width="260">

- **① Link to open**: Enter any `http://` or `https://` website — or a public v3 `.onion` address.
- **② Pick `Tor`**: Select **Tor** under **Route for this visit**.
  - This affects **this visit only** (your saved default stays unchanged; to make Tor your default for all new visits, turn on **Settings → Browsing → Tor**).
  - For `.onion` links, pURL automatically locks the route to **Tor**.
- **③ Tap `Open`**:
  - For `.onion` links when global Tor is off or Tor is not yet running, pURL asks **Open onion destination with Tor?** — check the address and tap **Open with Tor** (or **Cancel and close viewer** to connect to nothing).

---

## Step 2 — Wait for `Tor: Ready` & Check `Network details`

While Tor starts, pURL shows **Tor: Connecting** and blocks all page requests until Tor is ready — it will **never** silently fall back to your regular connection.

<img src="../images/guide/tor-02-viewer.png" alt="Tor viewer annotated with 1 Status strip, 2 DNS warning banner, 3 Network details, 4 Bottom bar" width="260">

- **① Status strip**: Check **Tor: Ready** (green dot), **Loaded**, and **Scripts off**.
  - **JavaScript is off by default on Tor** (recommended). If a site needs scripts, tap **Scripts off** → read the warning → tap **Enable** (applies to this viewer only; pURL removes WebRTC before page scripts run).
- **② DNS warning banner**: Honest reminder that browser DNS hints can still use Android's resolver. Tap it to open the full notice (or **`✕`** to dismiss it for this visit).
- **③ Network details**: Tap **Details** on the bottom bar to view your active **Route**, passive **VPN** observation, full DNS warning, and **Leak checks** (**Not tested** — pURL 2.0.0 does not run active leak tests).
- **④ Bottom bar**:
  - **Load**: Reloads the page with a fresh `GET` (never resends forms).
  - **Save**: Bookmark the page or save an offline MHT snapshot.
  - **Debugging**: Inspect or pause HTTP requests.
  - **Details / Hide**: Opens or closes **Network details**.

> **Good to know:** Closing a Tor viewer closes the webpage, while pURL's built-in Tor service stays ready until Android ends the pURL process (for example via **Force stop** in Android app settings). If Tor ever fails to connect, tap **Retry connection**, then tap **Load** once **Tor: Ready** appears.

---

← [Previous: Saved links](saved-links.md) · [Back to User Guide](../USER_GUIDE.md) · Next: [First-time I2P setup →](i2p-setup.md)
