# P-050: narrow System WebView picker exception

2026-11-01. **Explicitly approved by the user and adopted into SPEC U-2.2, U-2.3 and U-2.5.**

The user approved the narrow exception and authorized its adoption, the clearer
warning in all four locales/both designs, evidence reconciliation and a fresh
Astra/high review. The four shared warning resources are updated; protection
logic is unchanged. No full P-050 acceptance is implied. C01 remains deferred;
no network testing is selected. The originally reviewed proposal snapshot
(SHA256 `98d6955e8506c3cae2c7cbc8aaad63cb81a25f29b5992cd6cc03dc47026d0bb3`)
is preserved with the independent feedback report.

## Reason and scope

The [current-main reassessment](../verification/P-050-current-main-reassessment.md)
confirms protected page-body captures in Clear and Zorro. A separate ordinary
System WebView HTML multi-select control exposes its native picker over a black,
secured Activity. The archived actual-viewer WebView155 result exhibits the same
separation. These are measured cells, not an all-provider claim.

The exception concerns only native HTML select picker windows created internally
by System WebView when the public embedding API offers no supported pre-display
window control. It is not an exception for website content in the WebView, the
hosting Activity, or any dialog/popup that pURL creates or controls. It does not
exclude all WebView-related windows by default.

A loading cover does not address the measured cause: the native picker is created
later, when the user activates the website control. A screenshot callback supplies
no supported pre-capture veto and is not invoked for a secured Activity. No timed
overlay, page rewriting, new capture-detection permission, hidden API or bundled
WebView implementation is selected.

## Exact approved SPEC additions

Keep the existing text of U-2.2 and append:

> Exception: native HTML select picker windows created internally by Android
> System WebView are outside this pre-display requirement when no supported
> public embedding API gives pURL control of their window before display. This
> exception does not cover the hosting Activity, the WebView page, or app-created
> dialogs and popups.

Keep the existing text of U-2.3 and append:

> The same narrow System WebView native-picker exception in U-2.2 applies to
> updates of an already-open provider-created picker.

Keep the existing text of U-2.5 and append:

> System WebView's internally created native HTML select pickers may not inherit
> this protection. Website option text and picker controls may remain visible in
> screenshots, recordings or screen sharing even when the hosting Activity and
> page are protected. Explain this limitation next to Protect screen content in
> all four shipped locales.

U-2.1, U-2.4 and U-2.6 otherwise remain unchanged. The protection switch stays
default-on and persistent. Required pre-display protection and live updates for
pURL-controlled windows, recents handling, failure behavior, no replay/recreation
and accessibility remain required in both designs.

## User-facing explanation now implemented

Add a short sentence to the existing localized Settings explanation:

> Some website selection menus may remain visible in captures, even when the page is protected.

The shared Settings explanation now includes this sentence in English and clear
Czech, Spanish and Russian equivalents. Both Clear and Zorro use that resource
in phone and wider layouts. It describes a limitation; it does not turn capture
protection off. Validation and remaining gates are recorded in the
[current acceptance map](../verification/P-050-acceptance-map.md).

## Consequences and completion gates

Approval accepts this specific residual capture risk. It would not establish
that picker protection works, authorize another exception, or erase the recorded
failed capture assertions. The current source and existing protection stay intact;
no website feature is removed and no own WebView is required.

Before completing P-050:

1. The approved U-2 additions and localized limitation notice are adopted.
   Complete their focused validation and preserve the other protection behavior.
2. Reconcile existing acceptance evidence against current main and identify any
   actual remaining gaps. This amendment does not waive unrelated screenshot,
   recording, recents, persistence, accessibility or lifecycle requirements.
3. Separate app-controlled-window acceptance checks from the excluded native-picker
   diagnostic. Preserve its actual exposure and historical failure results; do not
   silently change it to a protection pass or delete the reproducer.
4. Complete the required independent fresh Astra/high review of the final scoped
   change and evidence before marking the ticket done. No such review is claimed
   for this proposal.

This removes only the unsupported native-picker guarantee as a completion
blocker. It does not itself mark P-050 finished or authorize merge, push or release.
