# (HISTORICAL v1, superseded by proposed-console-copy-amendment.md) P-054 proposed SPEC amendment: viewer console "Copy console log"

Status: **proposal awaiting the human's exact approval.** No SPEC text was edited and no copy behavior was built. Round 10 (Sonnet 5.5) wrote it after tracing the sources below.

## Trace (why an amendment is needed)
- The shipped console (`WebActivity.showConsoleDialog`, `WebConsoleRecycleAdapter`, `consoleLogItems`) has **no copy command**: rows are selectable text only. `docs/design/P-054/FEATURES.md` §2.3.8 lists title, rows and Close only.
- SPEC mentions the console only in B-5 ("preserve the existing in-app inspection surface; retention/redaction is separate work"). No SPEC text offers or forbids copying console text; U-3.7 l.1121 says only that a status pill/warning "does not itself authorize clipboard access".
- The E reference (`option-e-zorro/res/layout/screen_viewer_console.xml`, string `viewer_console_copy_console_log` "Copy console log", `ic_copy` in the header) **has** the command; the B reference console (`screen_viewer_console.xml`) has **none**.
- Existing app clipboard writes are explicit user commands on the user's own cleaned/bookmark URL (`PurlActivity` Copy, `AddressBookDetailActivity` Copy). Console rows can carry request URLs and statuses, so this would be the first explicit clipboard write of observed browsing diagnostics: a new capability with a privacy consequence, hence a proposal.

## Proposed narrow amendment (new text for the viewer/inspection section, after B-5)
> **Console copy (Zorro).** The viewer's full console view may offer one explicit **Copy console log** command, in the Zorro skin only (the Clear console keeps its Close action). It copies, as plain text, exactly the rows currently listed in that console, oldest first, one per line as `<timestamp> <message>` (the same text the user can see; nothing added, nothing redacted beyond what is shown, no headers, no page content, no network access, no new log collection). It acts only when the user taps it; it never copies automatically, never reads the clipboard, and never runs when the log is empty (the command is then disabled with a visible reason). Success and failure are reported by a localized message; a failure (for example an oversized text) leaves the log and the clipboard unchanged. The clip is marked sensitive where the platform supports it. Copying does not change the log, the debugger queue, request handling, any route or the viewer lifecycle, and the clipboard text is outside pURL's control once copied.

## Data, scope and semantics
- **Source:** the in-memory `consoleLogItems` of the current viewer instance (what the dialog already lists). Not persisted, not shared across viewers.
- **Format:** `dd.MM.yy HH:mm:ss message` per line (the displayed timestamp format), UTF-8 plain text, `\n` separated.
- **Eligibility:** console view open and ≥1 row. Empty → disabled with the reason "No console messages yet".
- **Lifecycle:** snapshot at tap; the click handler is guarded like other viewer commands (`ViewUtils.isSafeContext`); no replay after recreation; no effect on Tor/I2P readiness.
- **Failure:** `ClipboardManager` exceptions (including an over-large clip) are caught; localized "Could not copy" message; nothing partial.
- **Privacy:** rows may contain full URLs and request outcomes, including from Tor/I2P viewers, so the clipboard may expose them to other apps or keyboards (Android 13+ also shows its own preview unless marked sensitive). Hence an explicit tap only, the sensitive flag, no auto-copy, and no weakening of B-5 (system logs stay free of URLs).
- **Not proposed:** Copy in the Clear console; copying the request/response inspector; export to a file; sharing; any automatic copy.

## What happens if the human declines
The E console keeps the template's header ("Console log", "Tor viewer · newest last") and rows, with Close, and the template's Copy icon is recorded as an unadopted design element. If approved, implementation is local: one header button, a bounded string build, `ClipData.newPlainText` with the sensitive extra, 4-locale strings and a host test of the string build/eligibility; no SPEC-owned behavior elsewhere changes.
