# About: cycle 2 independent review (Opus 5.5, medium effort, read-only, host only)

## 1. Verdict: **REWORK** (TARGET NOT MET)

This covers the whole AboutActivity in Clear (B) and Zorro (E): both main layouts, the Clear wide rail, and the three owned dialogs (apps, Clear credits, and the new notices dialog).

All cycle-1 blockers (B1, B2, B3) are fixed, and in the matching frames Zorro now meets its original design. Two new problems on the connected surfaces block acceptance:

- **R1 – the notices list is not truthful about what ships.** The intro says the dialog lists the licence files bundled in the app. But the ordinary build also ships `third-party/i2p/LICENSE-BSD.txt`, `LICENSE-Bouncycastle.txt`, `upstream-license-inventory.txt` and `STATUS.md` (`gradle/i2p-vendor.gradle:31`). Those four files cannot be reached from the dialog, even though the credits text right above names I2P and Bouncy Castle.
- **R2 – the "Licence notices" button loses its icon.** In the Clear credits dialog, the full-width button shows no icon whenever the icon is not stacked above the text. Seen in the current host renders for en phone and ru wide200.

There is also a non-blocking accessibility gap: notice rows that expand have no expanded/collapsed indication, either visual or spoken (R3).

**Host limits:** Robolectric renders only. No device, TalkBack, IME, insets, real fonts, Custom Tabs/Tor, FLAG_SECURE effect on a real device, or process death. Wide and wide@200% dialogs are now rendered and asserted on the host, but that is not device proof.

## 2. What I inspected

**Read myself:**
- `AboutActivity.java:1-412` (current).
- Every About layout: `about_activity`, `e_about_activity`, `about_/e_about_apps_dialog`, `about_credits_dialog`, `about_/e_about_notices_dialog`, `about_/e_about_app_row`, `about_/e_about_notice_row`.
- `values/about_strings.xml`, plus the `B.Btn.Tonal` and `B.Btn.Outlined` styles (`b_styles.xml:112-140`).
- Asset folders: `app/src/main/assets/**`, `liveDeliveryNative/src/main/assets/**`, `vendor/i2p/notices/**`, the merged `mergeDebugAssets/**`, and `gradle/i2p-vendor.gradle`.
- Searched `DESIGN.md` for its `stateDescription` rules.
- `ActualAboutHostTest.java:540-740` (the notices, recreation and dialog-matrix assertions).
- Both review-1 reports, and this cycle's handoff (`about-02-sonnet.md`).

**Root-checked; I did not re-verify:**
- Hashes match across all 20 files, and they cover every changed/new file against the unit's own baseline.
- No source deletions; SPEC unchanged.
- assemble/lint BUILD SUCCESSFUL; the Sonnet process exited 0.

**Test evidence I read:**
- `xml-final`: `tests=8 skipped=0 failures=0 errors=0`; all 8 method names checked.
- `test-final.log`: BUILD SUCCESSFUL.
- I did not use development runs a–j or the before-run as acceptance.

**Implementer-only claims:**
- "23 bundled files": the actual roots contain **20** (1 libjpeg-turbo + 19 live-delivery), and the notices renders show 20 rows.
- The settle-loop behaviour of the layout listeners.

**Images opened:**

| Cell | Clear | Zorro |
|---|---|---|
| Original round6 phone-light | `option-b/round-6/about__phone-light` | `round-6-light/about__phone-light` |
| Current phone en | `clear-light-en-phone-full` | `zorro-light-en-phone-full` |
| Compact 320x480 @200%, ru | apps dialog, credits dialog | `zorro-dark-ru-compact…-full`, notices dialog |
| Wide @200% | `clear-light-ru-wide-font200` (rail), `clear-dark-ru-wide-font200-credits` | `zorro-dark-cs-wide-font200-apps` |
| Notices | `clear-light-es-wide-font200-notices` | `zorro-dark-ru-compact…-notices` |
| Credits, en phone | `clear-light-en-phone-credits` | N/A (credits are inline in Zorro) |

**Gaps:**
- Not opened this cycle: phone@200% current renders, Zorro wide main screen, original E font200/tablet. Their originals were scored in cycle 1 and kept fixed.
- Tall notices/apps sheets were viewed downscaled, which proves order only, not glyph fidelity.
- None of these gaps changes the verdict; R1 and R2 decide it on their own.

## 3. Preservation map and prior findings

**Preserved (source, plus host tests where noted):**
- Back via the dispatcher.
- Twitter, Website and all six apps go through `visitLink` (Direct and fixed-Tor tested).
- E-mail chooser: `plain/text`, `CONTACT_EMAIL`, subject `pURL`. The visible address gets a display-only zero-width space; the intent constant is unchanged.
- User guide opens via an explicit intent.
- `initChromeTabs`, locale handling and capture policy are inherited.
- Version comes from PackageManager, with a truthful fallback.
- Settings is reordered to front from the rail.
- Dialogs use `ScreenCapturePolicy.showDialog`; FLAG_SECURE is asserted on host window attributes only.
- No new network access, permissions or storage. Notices are read from local assets, bounded to 256 KiB.

**Cycle-1 findings:**

| Finding | Status | Evidence |
|---|---|---|
| B1 Zorro mascot/spot/style | **Resolved** | `e_about_activity.xml:12`; render matches the original E frame |
| B2 six distinct logos | **Resolved** | `AboutActivity.java:59-66`, row slots; logos seen in cs wide and ru compact renders |
| B3 ru guide button | **Resolved** | Compact ru render: icon above, "Руководство пользователя" whole |
| E spacing/typography (18dp header, 14dp gaps, Small credits) | **Resolved** | Layout source and phone render |
| N1 wide dialogs | **Resolved on host** | Profiles 0–4 rendered |
| N2 credits recreation / closed / no replay | **Resolved on host** | Test `:685-724` |
| N3 compact description width | **Resolved** | Descriptions full-width with logos kept. Over-hyphenation of fitting words ("окончатель-ное") remains — non-blocking, acknowledged |
| N4 e-mail line break | **Resolved** | Breaks as "zcat-app@ / tuta.io" |
| N5 truthful notices | **Unresolved (R1)** | — |
| N6 copy | **Resolved** | Own `about_title` / `about_user_guide` strings |
| N7 rail semantics | Unchanged shared code; About's own Settings-checked state is asserted | — |

**Dialog inventory and transitions (source):**
- Apps, credits (Clear only) and notices dialogs.
- Credits → notices *replaces* the credits dialog; Close closes it with no return step.
- Cancel guard: `dialog == created`. All dialogs are dismissed in `onDestroy`.
- `STATE_DIALOG` restores which dialog was open. It does **not** restore which notice was expanded (comes back collapsed; acceptable).
- Restoring starts nothing.

## 4. Scores (original columns fixed at 5)

| Dimension | Clear orig | Clear cur | Zorro orig | Zorro cur |
|---|---|---|---|---|
| Structure/hierarchy | 5 | 5 | 5 | 5 |
| Components | 5 | **4** (R2 icon lost) | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 |
| Icons/illustration | 5 | **4** (R2) | 5 | 5 |
| State presentation | 5 | **4** (R3) | 5 | **4** (R3) |
| Complete visible/reachable content | 5 | **4** (R1) | 5 | **4** (R1) |
| 48dp named targets | 5 | 5 | 5 | 5 |

The main screens match their round6 originals. The reduced cells come from defects on connected dialogs; those dialogs have no original frame and are judged against the app contract and DESIGN rules.

## 5. Findings

### Blocking

**R1 – The notices list leaves out bundled I2P and Bouncy Castle licence files, contradicting the intro.**
- **Source:**
  - `AboutActivity.java:52` lists only `{"licenses", "purl-live-delivery-notices"}`.
  - `gradle/i2p-vendor.gradle:31` adds `vendor/i2p/notices` to the ordinary assets.
  - `mergeDebugAssets/third-party/i2p/` holds 4 files, including `LICENSE-BSD.txt` and `LICENSE-Bouncycastle.txt`.
- **Copy it contradicts:** `about_notices_intro` says "These are the licence and notice files bundled in this app".
- **Image:** `clear-light-es-wide-font200-notices.png` shows 20 rows and no I2P entry.
- **Why the test passes anyway:** `shippedNotices()` (`ActualAboutHostTest.java:605-616`) walks the same two roots, so the "exactly the shipped files" assertion uses the same blind spot as the code.
- **Consequence:** the credits text says I2P and Bouncy Castle are used "under their own licences", but their bundled licence texts can't be opened from the notices dialog.
- **Options (product/legal presentation, so this is the user's call):**
  - (a) Add `third-party` as a root. `STATUS.md` says "Distribution remains NOT admitted…", so showing it verbatim needs a deliberate decision.
  - (b) Add only the two `LICENSE-*` files.
  - (c) Narrow the intro to exactly the components listed.
- **Test fix:** whichever option is chosen, derive the oracle from the merged asset roots, not from the code's own constant.
- **Evidence class:** source-derived proof plus render observation.

**R2 – The "Licence notices" button in the Clear credits dialog loses its icon unless the icon is stacked.**
- **Source:** `about_credits_dialog.xml:5` (`match_parent`, `app:icon`); `keepWordsWhole` (`AboutActivity.java:361-368`).
- **Likely cause:** the style's default `iconGravity` is START, so the listener always switches to TEXT_START and calls `setIcon(null)` then `setIcon(icon)` inside `onLayoutChange`.
- **Images:**
  - `clear-light-en-phone-credits.png` and `clear-dark-ru-wide-font200-credits.png`: no file icon.
  - `clear-light-ru-compact…-credits.png` (stacked/TEXT_TOP): the icon is drawn.
  - The wrap_content main-screen guide button keeps its icon.
- **Consequence:** a component's icon disappears in ordinary profiles. No test checks that the icon is drawn.
- **Unknown:** whether a device behaves the same. Material normally recomputes the icon position on layout, so this is a host reproduction, not device proof.
- **Fixes:**
  - Set `app:iconGravity="textStart"` on B buttons that use `keepWordsWhole`, so the swap only happens on a real change.
  - Or call `requestLayout()` / `post` after re-setting the icon.
  - Assert that the icon's drawable bounds intersect the button in every profile.

### Non-blocking

**R3 – Notice rows that expand give no state indication.**
- **Source:** `about_notice_row.xml:2` and `e_about_notice_row.xml:2` have no chevron or expand indicator. `toggleNotice` sets no `stateDescription` and no expand/collapse accessibility action.
- **Rule:** DESIGN B/E require state controls to carry `stateDescription` in code.
- **Fix:** add a rotating chevron, `setStateDescription(expanded/collapsed)` with localized strings, and `ViewCompat` EXPAND/COLLAPSE actions.

**Smaller items:**
- **R4:** The empty-list TextView (`:265-267`) has no skin style, so it may render in the default colour in Zorro dark.
- **R5:** `readNotice` reads up to 256 KiB on the UI thread. It is a local asset, but it could cause jank.
- **R6:** Licence texts hard-wrapped at about 80 columns re-wrap raggedly in narrow columns ("are / met:"). This is expected for verbatim text; consider horizontal scroll or no re-wrap.
- **R7:** Hyphenating the whole paragraph also cuts words that would fit (acknowledged by the implementer).
- **R8:** The handoff's "23 files" figure is wrong; it is 20.

### Evidence classes
- **Source-derived:** R1 (asset roots), R3, routes and lifecycle.
- **Host render observation:** R2, B1–B3 and N3/N4 resolution.
- **Root-checked:** hashes, build/lint, 8/8 XML results.
- **Unverified on device:** R2's device behaviour, TalkBack, real FLAG_SECURE, Custom Tabs/Tor, process death.

**Verdict: REWORK, TARGET NOT MET (R1, R2).** Root must ask the human how to resolve R1 (options a–c); do not pick one silently.