← [Back to User Guide](../USER_GUIDE.md)

# Save, Organize & Back Up Links (`Saved`)

pURL includes a local bookmark manager that keeps your saved links on your phone — no pURL account and no pURL cloud server. *(Note: Saved links and Settings remain included in standard Android backup and device transfer if enabled on your phone; only the Private library and WebView profile are excluded.)*

> **How destination badges work (optional):** When you save a link, pURL inspects the address **locally** (without going online) and marks it as **Web**, **Onion service** (`.onion`), or **I2P · Eepsite** (`.i2p`). When you later tap **Visit**, pURL automatically picks the matching required route for Onion and I2P addresses.

---

## Step 1 — Browse, Filter & Open Saved Links

Open the **Saved** tab (or **Menu → Saved** in Zorro):

<img src="../images/guide/saved-01-list.png" alt="Saved list annotated with 1 Search, 2 Topics dropdown, 3 Destination badge, 4 Menu" width="260">

- **① Search saved links**: Type part of a name, address, or note to find a bookmark immediately.
- **② Topics dropdown (`Topics: All`)**: Tap to filter by one or more topics you created.
- **③ Destination badge**: Shows whether each link is **Web**, **Onion service**, or **I2P · Eepsite**. Tap a bookmark card to edit it, or tap its **`⋮`** button on the right to **Visit**, **Copy**, **Edit**, or **Delete**.
- **④ Top-right Menu (`⋮`)**: Tap here to **Add** a new bookmark, change **Sort** order (**Topics**, **A–Z**, **Z–A**, **Newest**, **Oldest**), or open **Import / Export**.

---

## Step 2 — Add or Edit a Link

1. Tap **Menu (`⋮`) → Add** (or tap **Save** from the Cleaning editor or viewer's **Save** sheet).
2. Enter a **Name** and the **Link** (`http://` or `https://` with a host — pURL saves your exact URL without altering it).
3. *(Optional)* Tap **Topic and description · optional** to assign a topic or add a short note.
4. Tap **Save**. If that exact URL is already saved, pURL warns you and keeps your edits intact without overwriting the existing bookmark.

---

## Step 3 — Back Up (Export) or Restore (Import) Links

Your bookmarks can be exported to a plain, human-readable JSON file anytime:

1. In **Saved**, tap **Menu (`⋮`) → Import / Export**.
2. **To back up**: Tap **Export** → tap **Save** → choose a folder on your phone in Android's file picker. *(Note: Saving to a cloud folder in Android's picker may use the internet.)*
3. **To import**: Tap **Import** → pick your JSON file.
4. Review **File results**: pURL sorts every row into **New**, **Already saved**, **Conflicts**, **Identical duplicates**, **Problem duplicates**, **Invalid**, and **Unsupported fields** — existing bookmarks are **never** overwritten or deleted.
5. Check the **New** links you want and tap **Import**.

---

← [Previous: Clean links](clean-links.md) · [Back to User Guide](../USER_GUIDE.md) · Next: [Browse with Tor & `.onion` →](tor-and-onion.md)
