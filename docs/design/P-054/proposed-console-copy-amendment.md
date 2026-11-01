# P-054 proposed SPEC amendment (v2): viewer console "Copy console log" — PROPOSAL ONLY

Status: **APPROVED by the human on 2026-10-23, in BOTH skins ("Approve Copy in both skins — shared app capability").** The approved text is recorded in SPEC B-5a (first clause changed from Zorro-only to both skins; U-3.4 symmetry is preserved, no E-only exception). Implementation and host tests are recorded in the round 10 handoff. The sections below are the v2 proposal as asked; where they say "Zorro-only" the approval superseded them. v1 is kept as `proposed-console-copy-amendment.v1-historical.md`. This v2 corrects v1 where source reading showed it over-promised.

## 1. What is being asked (only the genuinely new capability)
One new **explicit, local clipboard write** of text the user can already see: the viewer console log. New localized labels, the console layout and the E header band are already authorized and implemented; they are not part of this question.

## 2. Source facts this proposal rests on (checked, not assumed)
- The console list is `WebActivity.consoleLogItems` (`List<WebConsoleItem>`: `timestamp` String formatted `dd.MM.yy HH:mm:ss`, `message` String). It is appended by `updateConsoleLog` and replaced on page start (`clear` + `addAll`, WebActivity l.~1465). All callers run on the UI thread (`processStatus` uses `runOnUiThread`; `processDebugDrop` is a UI command), so a single pass on the UI thread reads a consistent list.
- The list has **no size bound** (only the 20-row preview and the 20-row drop-feedback list are bounded). The console dialog updates **live** while open (`consoleLogDialogAdapter.notifyDataSetChanged()` on each new row).
- `ClipboardManager.setPrimaryClip(ClipData)` is `void` (Android 36 sources): it calls `clip.prepareToLeaveProcess(true)` and a binder call; a `RemoteException` is rethrown as a `RuntimeException` (`rethrowFromSystemServer`), and the server may throw its own runtime exceptions. **From an exception the caller cannot know whether the system stored the clip.** Reading the clipboard back would prove it but is itself a clipboard read (not proposed; U-3.4 keeps clipboard reads explicit and rare).
- `ClipDescription.EXTRA_IS_SENSITIVE` exists from API 33. The platform documents it as only a **rendering hint** ("does not change clipboard behavior or add additional security"). minSdk is 30, so API 30–32 cannot carry it.
- Existing app clipboard writes are explicit user commands on the user's own cleaned/bookmark URL (`PurlActivity` Copy, `AddressBookDetailActivity` Copy).

## 3. Proposed SPEC text (new paragraph under the viewer inspection surface, after B-5)
> **Console copy.** In the Zorro skin the full console view offers one **Copy console log** command. When the user taps it, pURL builds one plain-text string from exactly the rows listed in that console at that moment, in list order, and places it on the system clipboard as a single clip. A row is `<timestamp> <message>` using the displayed strings unchanged (message line breaks are kept; no header, no escaping, no added or removed text); rows are joined by a single `\n` with no trailing newline. The text is a Java/Android `String`; pURL makes no claim about the byte encoding a receiving application or the system applies.
> The command never runs by itself, never reads the clipboard, adds nothing to the console or any log, and does not change the log, debugger queue, request handling, route, consent or viewer lifecycle. It does no network access.
> **Bound.** The copied string may be at most **65,536 UTF-16 code units** (`String.length()`, separators included). If the full text would exceed that, pURL copies nothing and says so; it never truncates, samples or summarises, and the console history is neither shortened nor otherwise changed.
> **Eligibility.** The command is enabled only while the console view is open, the viewer context is still valid, and at least one row exists; with no rows it is disabled and the console states "No console messages yet."
> **Outcomes.** (a) *Not attempted* (empty, over the bound, or invalid context): a localized message says nothing was copied, and pURL made no clipboard call. (b) *Handed to the system*: `setPrimaryClip` returned normally; pURL says the log was copied to the clipboard and does not verify it. (c) *Uncertain*: building the clip or `setPrimaryClip` threw; pURL says it **could not confirm** the copy, that the clipboard may or may not have changed, and that it did not retry. pURL never retries automatically and never reports success it did not observe.
> **Privacy.** Console rows can contain full URLs and request outcomes, including those of Tor and I2P viewers. Once copied, the text is outside pURL's control (other applications, keyboards and clipboard managers may read it). On Android 13+ pURL marks the clip with the platform's sensitive-content hint, which only asks the system UI to obscure its preview; on Android 11–12 no such hint exists and the clip is ordinary. The text is never written to system logs (B-5 unchanged).

## 4. Exact payload bound and measurement (finite, implementable, host-testable)
- **Limit:** 65,536 UTF-16 code units. Rationale: a `ClipData` string crosses Binder as UTF-16 (about 2 bytes per unit, roughly 128 KiB plus overhead), far below the shared ~1 MiB Binder buffer, so the platform-size refusal is not expected to be the normal outcome. (This is a design margin, not a measured platform guarantee; the uncertain-outcome rule above covers a platform refusal anyway.)
- **Measurement without allocation:** `total = Σ (timestamp.length() + 1 + message.length()) + (rows − 1)` in `long`, stopping as soon as `total > 65,536`. Only when `total ≤ 65,536` is one `StringBuilder` of that capacity built. The list is read once on the UI thread; rows added after the tap are not included.
- **Result type (pure function, JVM-testable):** `EMPTY`, `TOO_LONG`, or `TEXT(String)`.

## 5. Failure semantics (what the code may and may not claim)
| Situation | pURL did | Message (localized, 4 locales) | Clipboard |
| --- | --- | --- | --- |
| No rows | no call | "No console messages yet." (already shown; command disabled) | untouched by pURL |
| Over 65,536 units | no call | "The console log is too long to copy (limit 65,536 characters). Nothing was copied." | untouched by pURL |
| Context invalid / dialog gone | no call | none (no UI to show it on) | untouched by pURL |
| `setPrimaryClip` returned | one call | "Console log copied." | set (unverified) |
| Exception from clip build or `setPrimaryClip` | one attempt | "Could not confirm the copy. The clipboard may or may not have changed. Nothing was retried." | **unknown** |
No retry, no read-back, no logging of the text or the exception message.

## 6. Why Zorro-only, and the genuine tension I am reporting
- Basis: the selected E reference (`screen_viewer_console.xml`, string `viewer_console_copy_console_log`) has a header Copy control; the selected B reference console (`viewer_console_full`) has none. The human asked for every original design feature faithfully, so E carries it and B does not.
- **Tension with SPEC U-3.4**: "Both [skins] expose the same existing capabilities." The word "existing" means this new capability is not covered, but an E-only clipboard command makes the two skins asymmetric by a *new* capability. Options for the human, **not chosen by me**: (1) **E only**, as the references are: the amendment keeps the sentence "in the Zorro skin" and explicitly records that U-3.4's symmetry applies to pre-existing capabilities; (2) **both skins**: B would need a new Copy composition that its reference does not contain (a design addition beyond the reference). The text above is written for (1); for (2) only the first clause changes.
- U-3.5 (all dialogs/menus follow the appearance) and U-3.7 (no new network/storage/content-processing authority from appearance) are unaffected: this command is not an appearance setting; it writes only to the clipboard.

## 7. What I can implement and test on the host without a device
Pure `ConsoleCopyText.build(List<row>, int max)` JVM tests (empty, one row, multi-row order, embedded newline kept, exactly 65,536 accepted, 65,537 refused, no truncation, input list unchanged); Robolectric `ClipboardManager` shadow tests (clip text and label, sensitive extra present on sdk 36, command disabled when empty and enabled when a row arrives, a throwing clipboard yields the "could not confirm" message and no retry); a source guard that the handler makes no `Log` call and no clipboard read. **Not testable on the host:** the real system clipboard, Android 13+ preview UI, other apps/keyboards reading the clip, and the API 30–32 branch beyond a predicate (`sensitiveHintSupported(sdk)`) unless the pinned Robolectric SDK 30 jars are available offline.

## 8. If the human declines
The E console keeps its header (title, route/order line, back) without a Copy icon; the template's Copy is recorded as an unadopted element. Nothing else changes.
