# P-054 round 6: correction of the round-5 compatibility record

**What was wrong.** [round5-compatibility-proposal.md](round5-compatibility-proposal.md) B.3 and `sonnet-round5.md` §6 said no viewer command
changes scripts after load and offered a new script-toggle command plus a SPEC question. That premise was false. Opus round 5 finding F3
([verbatim](opus-round5.md)) is source-correct; the root withdrew the human question.

**Source facts (rechecked in round 6).**
- `WebActivity` wires `R.id.native_forms_javascript` to `showNativeScriptExplanation(true)`. Its dialog states the explanation (plus the Tor/I2P
  warning for a private viewer); on confirmation it dismisses native dialogs, suspends native forms, stops loading, replaces request work, sets
  `sessionJavaScriptEnabled`, records the Tor/I2P script choice, marks the in-flight document scriptless and calls `configureViewer()`. It does not
  reload; it shows "Reload to use scripts".
- `configureViewer()` alone decides the effective result (`wantsJavaScript()`, `torScriptsContainable`, `torRouteReady()`, `torDocumentScriptless`);
  the WebRTC-incapable-engine rule keeps scripts off identically for any entry point. No entry-point-specific check exists.
- SPEC B-3 already requires "an adjacent option to enable JavaScript for this viewer".

**What round 6 does (presentation only, no new authority, no policy change).** The B "JavaScript off ›" pill's listener performs the same click as
that existing button (`native_forms_javascript.performClick()`), so every guard in `showNativeScriptExplanation` (resumed, safe context, no dialog
already shown) applies unchanged. It is pressable only while `updateNativeFormsNotice` shows the adjacent button (`!isImport && !effectiveJavaScriptEnabled`)
and shows the chevron only then; imports and effective-script states stay a plain status. No toggle, command, SPEC text or consent policy was added.
Zorro keeps its masthead text line, pressable under the same guard, without a chevron.

**Still open (not decided here):** B.1 Saved cards single overflow vs additional direct Delete (the direct control is **kept**); B.2 archive recovery
"cancelled" wording/state. Round 6 only added a neutral status string and surfaced the existing Import command in the recovery panel; it recorded no cancelled fact.

## Human resolution — 2026-10-23 (choices 1 and 2 are no longer pending)

The human accepted the root recommendations ("ok, apply those recommendations through Sonnet, then have Opus 5.5 medium review the whole round 6 batch"):
1. Saved cards: **one overflow menu** with the existing confirmed Delete inside; the extra direct Delete shortcut is removed (deletion stays fully available, confirmation and failure feedback unchanged).
2. Archive recovery: **neutral truthful wording** with the existing recovery actions including Import again; no cancellation logic, state or fact.
3. JavaScript: the pill opens the existing Enable JavaScript dialog (this record's mapping); question 3 stays withdrawn.
The human also approved "3 more rounds": recorded as up to three additional Sonnet→Opus cycles after round 6 (rounds 7–9), stopping early on actual supported success, with the B >= 8.4 / E >= 8.3 floors and all feature/fidelity requirements unchanged.
