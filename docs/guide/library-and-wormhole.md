← [Back to User Guide](../USER_GUIDE.md)

# Private Library & Live File Sharing (Magic Wormhole)

The **Library** tab combines two privacy tools: an app-private offline library for keeping saved posts/pages, and **Magic Wormhole** live file sharing to send **any file** or kept item straight to a friend without creating an account or uploading to cloud storage.

> **How Magic Wormhole works (optional):** When you tap **Send live**, pURL generates a fresh **6-word secret code** (for example `7-aardvark-absurd-accrue-acme-adrift-adult`). You tell your friend that code privately (in person, by voice, or via Signal). Both phones use that code to establish an end-to-end encrypted session and stream the file through a relay server between the two active devices. Nothing is stored in an online inbox — both phones must stay open at the same time.
>
> **Honest limits:** Magic Wormhole server operators can see connection IP addresses, timing, and file size (even over Tor, anonymity is not guaranteed). pURL does **not** scan files for malware (**Not scanned**).

---

## Part 1 — Keep a Saved Webpage in Private Library

**Important before keeping items:** Private library items live in Android's app-private `noBackupFilesDir` (excluded from Android cloud backup and device transfer). They are **not encrypted at rest**, are **deleted if you uninstall pURL or clear app data**, and have **no file export** — you can only share kept items via **Send live**.

<img src="../images/07-library-clear.png" alt="Private library screen with Import, Receive live, Send live, 1 kept item, and Storage quota" width="240">

1. First save a webpage as an `.mht` archive from the viewer ([see Part 2 of Debugging & Archiving](debug-and-archive.md#part-2--save-a-webpage-as-an-offline-mht-archive) — direct selection from a live webpage is not available in 2.0.0).
2. Open **Library → Import saved HTML/MHT** and pick your `.mht`, `.mhtml`, or `.html` file.
3. Choose how to keep it:
   - **`Select post content`** *(strips HTML & image metadata)*:
     1. *(Optional)* Add unverified **Source URL**, **Author**, or **Date**.
     2. Under **Saved candidates — select explicitly**, long-press/select the text you want and tap **Add**, or tap **Add saved image** on supported PNG/JPEG images.
     3. Tap **Preview** — pURL re-encodes selected images into fresh static PNGs with EXIF/GPS container metadata removed *(details visible inside the picture itself remain)*.
     4. Review every item, then tap **Keep** or **Discard**.
   - **`Review whole raw saved page`** *(keeps full archive bytes, including hidden data)*:
     1. Wait for the full offline page to finish displaying.
     2. Tap **Keep** or **Discard**.

---

## Part 2 — Send Any File or Archived Page Live (`Send live`)

1. **Pick what to send**:
   - **Any single file on your phone** (PDF, photo, `.mht` archive, ZIP, etc.): Open **Library → Send live → Choose a file** and select the file in Android's picker.
   - **A kept Library item**: Open **Library** → tap **Show 1 kept item** / **Show all N kept items** (or pick a kept item from inside **Send live**), review its preview (wait for a Raw page to finish displaying), then tap **Send live**.
2. On the **Send live** screen:

<img src="../images/guide/wormhole-01-send.png" alt="Send live screen annotated with 1 Chosen file and Not scanned notice, 2 Transfer settings, 3 Private code checkbox, 4 Review send" width="260">

- **① File & Not scanned notice**: Confirm the exact filename and byte size.
- **② Transfer settings**: Tap here if you want to switch between **Direct** and **Tor**, change **File limit**, or pick **Sharing servers** before sending.
- **③ Private code checkbox**: Check **I will share this fresh code privately with the intended friend.**
- **④ Review send → Create code**: Once checkbox **③** is checked, **Review send** becomes active — tap it, verify every detail, and tap **Create code**.
- Tap **Copy code** and share the 6-word **Wormhole code** privately with your friend, then **stay on screen** until they connect and receive the file!
  - *Note:* **Transport acknowledged** means your friend's device received the authenticated bytes — not that they saved, scanned, or kept the file.

---

## Part 3 — Receive a File or Archived Page (`Receive live`)

While your friend's **Send live** screen is showing the code, open **Library → Receive live**:

<img src="../images/guide/wormhole-02-receive.png" alt="Receive live screen annotated with 1 Wormhole code box, 2 Receive as a file without preview, 3 Code from sender checkbox, 4 Review connection" width="260">

- **① Wormhole code**: Type or paste the exact 6-word code from your friend.
- **② Receive mode (`Receive as a file, without preview`)**:
  - **Check this box** when receiving any ordinary file (photo, PDF, ZIP, video, etc.) up to your **File limit**.
  - **Leave unchecked** when receiving a pURL **Selected post** or **Raw saved page** (up to 16 MiB) that you want to preview and optionally **Keep** in Library.
- **③ Code from the sender**: Check **I received this code privately from the intended sender.** *(And tap **Transfer settings** right below it if you want to switch between **Direct** and **Tor**.)*
- **④ Review connection → Connect → Receive**:
  1. Once the code is entered and checkbox **③** is checked, **Review connection** becomes active — tap it, check the route and servers, and tap **Connect**.
  2. When the offer arrives, inspect the **Unverified filename** and **Declared size** (60-second offer window), then tap **Receive** (or **Decline**).
  3. **Save your received item**:
     - **Ordinary / opaque file**: Shows **Not scanned** (never previewed, opened automatically, or kept in Library). Tap **Save a copy…**, read the warning, and choose a folder in Android's picker.
     - **Selected post / Raw saved page**: Review the preview, then tap **Keep** or **Discard**.

---

## Part 4 — Adjust `File limit` or Use Custom Servers

Open **Settings → Transfer servers** (or **Transfer settings → Sharing servers** during live setup):

<img src="../images/guide/wormhole-03-servers.png" alt="Transfer servers screen annotated with 1 File limit, 2 Official/Custom servers selector, 3 Save" width="260">

- **① File limit (`128 MiB`)**: Tap to set any limit from **1** to **2047 MiB** (recommended default: 128 MiB; applies to your next transfer).
- **② Servers (`Official` / `Custom`)**:
  - **Official** uses the public Magic Wormhole servers (`wss://relay.magic-wormhole.io:443/v1` and `transit.magic-wormhole.io:4001`).
  - **Custom** lets you enter your own **Mailbox → WSS address** (requires TLS 1.2+ trusted by Android system CAs — self-signed/user CAs are rejected) and **Files → Host** and **Port** (end-to-end encrypted TCP without outer TLS; `.onion` relays require Tor).
  - **Both sender and receiver must enter the exact same custom server pair** — the Wormhole code carries no server addresses.
- **③ Save**: Applies your changes to future transfers without connecting immediately.

---

← [Previous: Debug requests & save snapshots](debug-and-archive.md) · [Back to User Guide](../USER_GUIDE.md)
