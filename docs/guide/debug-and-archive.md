← [Back to User Guide](../USER_GUIDE.md)

# Inspect Requests & Save Offline Snapshots

pURL's built-in viewer lets you see — and even pause — every web request a page makes, and lets you save any webpage as a self-contained **offline snapshot** you can reopen later with zero internet access.

> **Why inspect requests? (optional):** Even a simple webpage often triggers dozens of hidden background requests (images, scripts, fonts, trackers, analytics). Turning on **Debugging** pauses each request before it leaves your phone so you can see where it goes and choose whether to allow (**Step**) or block (**Drop**) it.

---

## Part 1 — Debug & Inspect HTTP Requests

In **Direct** or **Tor** viewers, tap **Debugging** on the bottom bar (the badge number shows how many requests have been recorded so far). *(On **I2P**, open **Options → Inspect**; on **Nym**, open the header three-dot menu **`⋮` (Tools) → Debug**.)*

<img src="../images/guide/debug-01-panel.png" alt="Debugging panel annotated with 1 Pause switch (Disabled/Enabled), 2 Step/Drop/Run/Load buttons, 3 Log and Console shortcuts" width="260">

- **① Turn on the pause switch (`Disabled` → `Enabled`) BEFORE loading**:
  - Flip the switch from **Disabled** to **Enabled** *(labeled **Pause new requests** on Nym and for screen readers)*.
  - Tap the **Load (`↻`)** button in row **②** *(labeled **Reload** on Nym)* to fetch the page from scratch while debugging is on. *(Requests that already started before you enabled debugging are not paused.)*
- **② What the 4 round control buttons mean** *(left to right)*:
  - **`▶|` Step**: Sends the **oldest paused request** — or releases its paused response to the page.
  - **`✕` Drop**: Cancels the oldest paused request before it is sent — or discards a paused response. *(Note: Dropping a response cannot undo a request that was already sent to the server!)*
  - **`▶` Run**: Releases **all** paused items at once and turns debugging off.
  - **`↻` Load**: Cancels paused work and starts a fresh page `GET` (forms are never resent).
  - *Paused requests wait forever until you choose — time passing never auto-sends or auto-drops them (after 1 minute, pURL pops up a reminder with **Wait** / **Drop** / **Run**).*
- **③ Open `Log` or `Console` to inspect full details**:
  - Tap **Log** (shows event count) or **Console** to open the full inspector and switch views via **View**:
    - **Queue**: Lists every paused request/response waiting for your decision.
    - **Requests**: Lists every captured request. Tap any row to see **Status**, **URL**, **Proxy**, **User-Agent**, **HTTP**, **Date**, **Content type**, **Content length**, and **Request** / **Response** data. *(Request bodies can only be inspected when **JavaScript** is enabled in that viewer.)*
    - **Console**: Shows page console output with a **Copy** button (**Open console → Copy log** on Nym; up to 65,536 characters — check for private URLs before pasting elsewhere).

> **I2P debugger tip:** On I2P, connection and session timers keep counting down while you inspect paused requests.

---

## Part 2 — Save a Webpage as an Offline MHT Archive

1. Load a page in **Direct**, **Tor**, **I2P** or **Nym**. Wait for it to finish loading.
2. Tap **Save**, then **Download MHT archive**. pURL captures the page and opens Android’s file picker so you can choose where to save the `.mht` file. Archives can contain private text and account details.
3. If the file is too large, check **Settings → Size limits → Web archive limit**. The default is **64 MiB**. You can choose **128 MiB** and try again. The main HTML must still fit within 2 MiB.

To save just the link, choose **Add To Address Book** on the Save sheet. To keep only selected text and images, choose **Extract selected content**. This opens a temporary private copy in the [Library composer](library-and-wormhole.md#part-1--keep-a-saved-webpage-in-private-library) without exporting a file.

---

## Part 3 — Reopen a Saved Snapshot Offline

1. Open **Visit → Tools → Saved page, offline** (or Home **Menu → Saved page, offline**).
2. Tap **Choose snapshot file** and select an `.mht` or `.mhtml` file within your **Web archive limit** (64 or 128 MiB), or a standalone `.html` file up to 2 MiB.
3. The page opens as a **Saved snapshot**: **page scripts, forms, redirects, and document network fetches are blocked** *(not an all-process offline guarantee)*. Missing external images stay missing.
4. **Want to open a link found inside the snapshot?**
   - Tapping links directly inside the saved page is blocked so nothing connects by accident.
   - Instead, tap **Links** (`Links — open online`), pick a link from the extracted list, check the exact URL and route (**Direct**, **Tor**, **Nym**, or **I2P**) in **Online?**, and tap **Online** to open it in a separate viewer — or **Cancel** to stay offline.

---

← [Previous: Browse with Nym Mixnet](nym-mixnet.md) · [Back to User Guide](../USER_GUIDE.md) · Next: [Private library & Magic Wormhole →](library-and-wormhole.md)
