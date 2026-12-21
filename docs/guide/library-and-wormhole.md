← [Back to User Guide](../USER_GUIDE.md)

# Private Library & Live File Sharing (Magic Wormhole)

On Home, open **Menu → Library** in Clear or Zorro. Clear also has a **Library** tab. To go straight to **Send a file** or **Receive a file**, choose **Menu → Transfer**.

Magic Wormhole transfers one file or Library item through a relay with end-to-end encryption. Both devices must stay active. Anyone with the code can access the transfer. The code does not prove identity.

With Direct, server operators can observe your IP address, timing and traffic size. Tor does not guarantee anonymity. pURL does not scan files for malware.

---

## Part 1 — Keep a Saved Webpage in Private Library

**Important before keeping items:** Private library items live in Android's app-private `noBackupFilesDir` (excluded from Android cloud backup and device transfer). They are **not encrypted at rest**, are **deleted if you uninstall pURL or clear app data**, and have **no file export** — you can only share kept items via **Send live**.

You can start from either a loaded page or a saved file.

- **From a loaded page**, choose **Save → Extract selected content**. pURL opens a temporary private copy in the composer. You do not need to export a file first.
- **From a file**, open **Library → Import saved HTML/MHT**. Choose a [saved archive](debug-and-archive.md#part-2--save-a-webpage-as-an-offline-mht-archive) or standalone HTML file. Tap **Select post content** to open the composer. To keep the complete archive instead, choose **Review whole raw saved page**, wait for the offline page to display, then tap **Keep** or **Discard**. The whole page includes hidden or sensitive data.

### Make a Selected post

1. Select the text you want in a saved candidate and tap **Add**. For a supported PNG or JPEG, tap **Add saved image**. Nothing is selected automatically.
2. Edit the text and use **Move up**, **Move down** or **Remove** to arrange your selection. You can add a **Source URL**, **Author** or **Date**. These details are unverified.
3. Tap **Preview**. pURL converts selected images into fresh static PNGs without EXIF/GPS metadata. Details visible in the picture remain visible. If the post exceeds **16 MiB**, remove an image or shorten the text and try again.
4. Review every item. Choose **Re-edit selection** to make changes, **Keep** to add the post to Library, or **Discard** to leave without keeping it.

---

## Part 2 — Send a file or kept item

1. Choose what to send.
   - **File on your phone** — Open **Library → Send a file → Choose a file** and pick one file.
   - **Kept item** — Open **Library → Send a file**, select the kept item and review it. For a Raw page, wait for the full page to display. If needed, tap **Display retained local page**. Tap **Send live** in the preview.
2. Check the item and its size. In **Transfer settings**, leave **Use Tor for this transfer** unchecked for Direct, or check **Use Tor for this transfer** and tap **Start Tor** if prompted. Check **File transfer limit** and **Sharing servers**.
3. Check **I will share this fresh code privately with the intended friend.** Tap **Review transfer**, verify the details and tap **Create code**.
4. Tap **Copy code**. Share the number and six words, including all hyphens, privately with the intended recipient. The code is for one attempt. Stay on screen until the transfer finishes. If you retry, create a fresh code.

**Transfer acknowledged** means the recipient’s device acknowledged the transferred data. It does not confirm that the recipient saved, scanned or kept the file.

---

## Part 3 — Receive a file or kept item

1. Open **Library → Receive a file** and enter the sender’s **Wormhole code** exactly, including the number, six words and hyphens.
2. Under **How to receive**, choose a mode before connecting.
   - **Preview** lets you review supported Raw saved pages and Selected posts. Pages must fit both the Web archive limit and the File transfer limit. Posts must fit both 16 MiB and the File transfer limit.
   - **File only** accepts files up to your File transfer limit without preview or Library storage. Use it for ordinary files or pages above the preview limit.
3. In **Transfer settings**, check the servers and route. Leave **Use Tor for this transfer** unchecked for Direct, or check it and tap **Start Tor** if prompted.
4. Check **I received this code privately from the intended sender.** Tap **Review connection**, verify the details and tap **Connect**.
5. Check the **Unverified filename** and **Declared size**. Choose **Receive** or **Decline** before the countdown ends (at most 60 seconds). If the offer exceeds your limit, decline it. Adjust the limit or choose **File only** if appropriate and ask the sender for a fresh code.
6. Review a previewed page or post and choose **Keep** or **Discard**. For a file without preview, tap **Save a copy…**, read the warning, tap **Save a copy…** again and choose a folder. A failed or cancelled save can leave a partial copy.

### How long transfers can take

The sender’s timer starts at code creation. Sends up to 16 MiB allow five minutes and larger sends allow two hours.

The recipient’s timer starts at **Connect**. For **Preview**, the displayed page limit determines the window. A limit up to 16 MiB allows five minutes and a higher limit allows two hours. **File only** allows two hours. Transfers stop after 60 seconds without progress.

---

## Part 4 — Adjust the File transfer limit or use custom servers

Open **Settings → Size limits**. **Web archive limit** defaults to **64 MiB**. Choose **128 MiB** for larger new pages. Lowering it later leaves kept pages available. Standalone HTML and the main HTML in an archive are limited to 2 MiB.

For example, with a 64 MiB archive limit and a 128 MiB file limit, you can receive a 90 MiB page using **File only**. With a 32 MiB file limit, pages can be received only up to 32 MiB in either mode.

In **File transfer limit**, choose **1–2047 MiB**.
The recommended default is **128 MiB**. Changes apply to the next transfer.
The **File transfer limit** shortcut in Library’s **Transfer settings** edits the same value.

To change servers, open **Settings → Sharing servers** or **Transfer settings → Sharing servers** during live setup. If you change servers during setup, close and reopen setup to use the new pair.

- **Servers (Official / Custom)**
  - **Official** uses the public Magic Wormhole servers (`wss://relay.magic-wormhole.io:443/v1` and `transit.magic-wormhole.io:4001`).
  - **Custom** lets you enter your own **Mailbox → WSS address** (requires TLS 1.2+ trusted by Android system CAs — self-signed/user CAs are rejected) and **Files → Host** and **Port** (end-to-end encrypted TCP without outer TLS; `.onion` relays require Tor).
  - **Both sender and receiver must enter the exact same custom server pair** — the Wormhole code carries no server addresses.
- **Save** applies your changes to future transfers without connecting immediately.

---

← [Previous: Debug requests & save snapshots](debug-and-archive.md) · [Back to User Guide](../USER_GUIDE.md)
