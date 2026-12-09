← [Back to User Guide](../USER_GUIDE.md)

# Getting Started: 4 Ways to Send a Link to pURL & Clean It

Every time you copy a link from a website, social app, or video platform, extra text after `?` is often tacked onto the end (for example `utm_source=...`, `fbclid=...`, or `si=...`). Cleaning happens **100% locally on your phone** — pURL never connects to the website while cleaning.

> **How URL parameters work (optional):** A web address often has two parts: the real destination (`youtube.com/watch`) and extra `name=value` pairs after `?`. Some are essential (like `v=...`, which tells YouTube which video to play). Others only tell the site who shared the link or where you clicked it. pURL drops parameters by default (without guessing whether each one is a "tracker"), keeps known essentials automatically, and lets you decide on the rest.

---

## Step 1 — Choose Any of 4 Ways to Bring a Link In

You don't have to open pURL first. Pick whichever way feels easiest:

1. **Android Share menu** *(easiest from YouTube, browsers, or chat apps)*: Tap **Share** in any app and pick **pURL**. The link opens directly in the cleaning editor (skip straight to Step 2).
2. **Contextual text-selection menu** *(great when a link is inside a message or article)*: Long-press and highlight the link → in Android's popup toolbar (sometimes under the three dots **`⋮`**):
   - Tap **`pURL - edit`** to open the link in pURL's cleaning editor.
   - Tap **`pURL - cut`** to clean it automatically and copy the clean link straight to your clipboard — without even opening pURL!
3. **Default browser** *(intercept links automatically)*: Go to Android **Settings → Apps → Default apps → Browser app** and pick **pURL**. From then on, tapping any `http://` or `https://` link opens it safely in pURL's cleaner first without contacting the website.
4. **Paste inside pURL**: Open pURL on the **Clean or visit** screen:

<img src="../images/guide/clean-01-home.png" alt="Home screen annotated with 1 Link box, 2 Paste, 3 Clean, 4 Visit" width="260">

- **① Link box**: Type a link here, or leave it ready for Paste.
- **② Paste**: Tap **Paste** to paste from your clipboard *(pURL never reads your clipboard until you tap this button)*.
- **③ Clean**: Opens the link in the cleaning editor (Step 2 below).
- **④ Visit (`Direct ▾`)**: Want to skip cleaning? Tap the small **`▾`** arrow to pick **Direct**, **Tor**, or **Nym**, then tap **Visit** — this opens the **Visit** screen with your link and route prefilled so you can review and tap **Open** (nothing connects until you tap **Open**).

---

## Step 2 — Check the Cleaned Link & Share, Copy, or Open It

As soon as a link enters the editor, pURL automatically prepares a clean version at the top:

<img src="../images/guide/clean-02-result.png" alt="Cleaning editor top annotated with 1 Cleaned link, 2 Share/Copy/Save, 3 Original link, 4 Visit" width="260">

- **① Cleaned link**: Your cleaned address is ready right here. Tap the **pencil icon** if you want to edit the text by hand.
- **② Share · Copy · Save**:
  - **Share** sends the clean link to another app (messaging, email, social).
  - **Copy** puts it on your clipboard.
  - **Save** opens a prefilled form to add the cleaned link to your local **Saved** bookmarks.
- **③ Original link**: Tap to expand and see the original link with dropped parts struck through.
- **④ Visit (`Web` · `Tor` · `Nym` · `Browser`)**: Open the cleaned link directly inside pURL using **Web** (Direct), **Tor**, or **Nym** — or tap **Browser** to open it in another browser app on your phone (if no other browser can open it, pURL opens it itself).

---

## Step 3 — Keep or Drop Individual Parameters (Optional)

Scroll down to **Parameters** if you want to customize what stays (for example, keeping a YouTube timestamp `t=42`):

| Clear cards (switches) | Zorro Night (portraits) |
| :---: | :---: |
| <img src="../images/guide/clean-03-params.png" alt="Parameters list annotated with 1 Undo/Reset, 2 Toggle switch, 3 Short reason" width="240"> | <img src="../images/11-zorro-cleaning-dark.png" alt="Zorro cleaning parameter portraits" width="240"> |

- **① Undo & Reset**: Made a mistake? Tap **Undo** (goes back up to 20 edits in this session) or **Reset** (reapplies the automatic rules to the original link).
- **② Keep or drop switch**: Flip any switch (**Clear cards**) or tap any Zorro portrait (**Zorro**: smiling with check = **Kept**, X-eyed portrait with a minus = **Dropped**). *(In the Clear screenshot above, `t = 42` was manually kept to show **Your choice**; in the Zorro screenshot it is shown in its default **Dropped** state.)*
- **③ Tap the short reason** (`Site rule`, `Your choice`, or `Default choice`) to see why pURL kept or dropped that exact parameter.

---

← [Back to User Guide](../USER_GUIDE.md) · Next: [Save, organize & back up links →](saved-links.md)
