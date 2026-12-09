← [Back to User Guide](../USER_GUIDE.md)

# First-Time I2P Setup & Opening `.i2p` Sites

pURL includes a self-contained **I2P router** built in — you do not need to install a separate I2P app to browse hidden `.i2p` websites (*eepsites*).

> **How I2P works (optional):** Like Tor, I2P hides network locations by wrapping traffic in encrypted tunnels through volunteer peers — except I2P is designed specifically for hidden sites **inside** the I2P network rather than regular public websites.
>
> **Two kinds of I2P addresses:**
> - **`.b32.i2p` addresses** (52 characters like `http://aaaa...b32.i2p/`): Self-identifying cryptographic addresses that work right away without an address book entry.
> - **Readable `.i2p` names** (like `http://example.i2p/`): I2P has no central DNS, so pURL only trusts readable `.i2p` names you **explicitly add and accept** inside **I2P addresses**. *(Saving a `.i2p` link in Bookmarks does **not** trust the name!)*

---

## Before You Start (Important Conditions)

- Connect to an **unmetered network** (usually Wi-Fi) — I2P will refuse to start on metered mobile data.
- **Keep pURL in the foreground**: Leaving pURL, locking your phone, or switching networks immediately ends the I2P session (you will need to tap **Start** and **Load** again when you return).

---

## Step 1 — One-Time `I2P addresses` Setup (Required Before First Use)

Before your very first I2P visit, pURL asks you to initialize your local **I2P addresses** list. Open **Visit → Tools → I2P addresses** (or **Settings → I2P addresses**):

<img src="../images/guide/i2p-01-addresses.png" alt="I2P addresses screen annotated with 1 Add, 2 Setup" width="260">

Choose whichever fits what you want to open:

- **① Tap `+ Add`** *(if you want to visit a readable `.i2p` name)*:
  1. Enter the **Exact ASCII name (.i2p)** (e.g., `example.i2p`).
  2. Paste the **Full address** (the complete base64 I2P Destination you received from the site operator or a trusted source you verified out-of-band — pURL previews its derived **Standard b32** automatically).
  3. *(Optional)* Add a **Source note (unverified)** so you remember where you got it.
  4. Review the full mapping, **scroll to the bottom**, and tap **Accept**.
- **② Tap `Setup`** *(if you only want to visit `.b32.i2p` addresses)*:
  1. Read **Create empty list?** and tap **Create**.
  2. No network connection is made — your local list is now initialized and `.b32.i2p` visits are unlocked!

---

## Step 2 — Enter Your `.i2p` Address & Confirm `Visit through I2P`

1. Go to **Visit**, enter your `http://…b32.i2p/` or trusted `http://….i2p/` link (HTTP port 80 or HTTPS port 443 only), and tap **Open**. Nothing connects yet.
2. On the **I2P visit** screen, tap **Start** to open the **Visit through I2P** confirmation dialog:

<img src="../images/guide/i2p-02-confirm.png" alt="Visit through I2P dialog annotated with 1 Destination and route, 2 First persistent router identity checkbox, 3 Connect and open vs Start" width="260">

- **① Check `Destination and route`**: Confirm the exact address (and read **Connection conditions** further down the dialog for the foreground + unmetered Wi-Fi rule).
- **② First time only — check `Create the first persistent router identity`**:
  - On your **very first** I2P start, check this box so pURL creates your saved router identity.
  - On **later visits**, leave it unchecked so pURL reuses your existing identity.
- **③ Choose `Connect and open` or `Start`**:
  - **Connect and open** *(available on the first Start of a new viewer)*: Connects I2P and automatically loads the page once ready (within 120 seconds; if connecting takes longer, it keeps preparing and lets you tap **Load** when ready).
  - **Start**: Prepares the I2P route first without loading the page; when the strip turns green (**I2P: Ready**), tap **Load**.

---

## Step 3 — Wait for Readiness & Stop Cleanly

1. **First startup takes a little patience**: On first run, pURL downloads signed peer seeds over HTTPS (from StormyCloud) and builds encrypted tunnels. Startup has a 10-minute ceiling; once ready, sessions run up to 30 minutes (40 minutes total, 256 MiB combined traffic).
2. **JavaScript stays off by default** (recommended) and DNS-hint caveats apply — tap **Options → Network details** (or tap the status strip) to check route limits, and **I2P privacy** for the full DNS warning.
3. **When you are done**: Tap **Stop I2P** and wait until the status confirms **I2P off**.

---

← [Previous: Browse with Tor](tor-and-onion.md) · [Back to User Guide](../USER_GUIDE.md) · Next: [Browse with Nym Mixnet →](nym-mixnet.md)
