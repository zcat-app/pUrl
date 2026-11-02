# Focused re-review: bounded Names field touch scrolling

**Verdict: BLOCKED.** No concrete code-rework finding was established in the new touch-only production delta. The change addresses the demonstrated parent-interception failure with a discriminating host control and preserves the corrected IME test precondition. Overall implementation approval remains blocked by V1's pending final API30/API36 execution and installed-TalkBack retry.

## Reviewed identity and scope

- Reviewer: `/root/p058_p059_fix_review`, continuing the same independent `gpt-6-astra` / high review.
- Base: `9e708f1e149b233f07c72d10abd1e300376e96c0`.
- Diff SHA-256: `e2248401ab6ce18dd00730b24f3893c83713c3acd17bb021610e33c128c29569`.
- New-file snapshot hashes: `ViewerStateBar.java` = `7343793aae44643ef9640e79adee92984a796ddc6a8d27847b79a3eea5c63c9f`; `I2pPresentationDeviceTest.java` = `9bfc50a044b10647d35598b8f67d5a22c7b1ba115015757a4975f67a8df12220`.
- Verified saved/current diff identity and both saved/live new files. Inspected the new Names helper and attachment, the unchanged cleaning-editor counterpart, relevant default TextView/selection behavior, new host controls, native-test delta and supplied build/results. `git diff --check` passes.
- Read-only review; no build, ADB/device action, project edit or Git mutation. Only this report was written. This was a focused delta review, not another full review.

## Assessment and falsifiers

`I2pNamesActivity.java:89` attaches the helper to the three existing EditTexts. `enableDraftViewportScrolling` at line351 changes only ancestor interception for touchscreen gestures. It leaves normal TextView editing, clicks and selection handling in control by returning false; it does not edit text, invoke an action, read the clipboard or alter mapping/confirmation authority.

I verified that the helper's method body is exactly the same as the existing `PurlActivity.enableLinkViewportScrolling`, and that PurlActivity is unchanged. That reuse is supporting context, not the sole correctness evidence. The new tests independently distinguish the relevant paths:

- `bounded-inner-touch-control` fails when the gesture is dispatched through the root.
- In `bounded-inner-touch-positive-control`, the same direct-to-TextView gesture succeeds before root-dispatched scrolling fails. This falsifies the alternative that the text has no inner scroll range or that the gesture itself is ineffective.
- `bounded-editing-touch-final` passes all four selected methods, including touch scrolling, focus entry, retained full values and the original candidate/navigation race.
- `bounded-touch-edge-final` passes the expanded case in both skins: the root-dispatched gesture scrolls the field, the surrounding page stays still while the field can consume it, a further upward gesture at the bottom edge scrolls the page, and the complete Destination is unchanged.

Source counterchecks: the first DOWN protects an actual inner scroll range before the parent can intercept MOVE. Directional handoff uses `canScrollVertically`; UP/CANCEL releases ownership. The existing selection-drag branch retains the held-finger gesture at an edge rather than returning it to the page mid-selection. Non-touchscreen events fall through to platform handling. No new defect was demonstrated in these branches. The new tests do not establish every selection gesture or input device, and no such broad claim is made.

The native-test addition performs an actual swipe on the bounded Destination and checks positive inner scroll and exact text preservation. It retains review03's corrected positive IME-visible check immediately before Replace and the post-action heading/focus/IME-hidden assertion. V2's source-level masking correction therefore remains intact.

`manual-scroll-final` records successful offline debug assembly, Android-test compilation and lint for the isolated test package. Its recorded APK SHA-256 is `e1775b56dff4a781898a1536ce3074c1faaeeb58cbd0f86fcf7de8f812d1ec71`. These checks do not establish execution of the final native test.

## Disposition and retained gates

No further executable correction is requested for this delta. Keep V1 open until the final source-matched API30/API36 Names/I2P checks and the installed-TalkBack retry have passed and been reviewed. The exact-APK Clear/font2 and Zorro/font2 touch sanity observations are still in progress in the input packet and are not counted as passes here. Earlier Add/Replace/Delete cancellation walks retain their earlier source/input scope; they do not automatically validate this new touch handler. Invalid-skin attempts and helper-preclosed keyboard results remain excluded from the claims already identified in review03.

No new broad runtime campaign, Cartesian TalkBack matrix or C01 work is required. The previously agreed selected-phone/native-cell division remains sufficient when completed. Preserve the original failures and review history, and do not infer implementation APPROVE or integration from this focused code assessment.
