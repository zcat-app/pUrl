---
id: P-070
title: Library and live transfer warning cards and details
status: done
kind: feature
blocked_by: []
spec_refs: [../../SPEC.md#b-4-url-and-archive-entry-modes, ../../SPEC.md#b-10-explicit-selected-post-snapshots, ../../SPEC.md#b-11-explicit-short-live-delivery, ../../SPEC.md#d-4-owned-private-content-and-explicit-local-library]
design_refs: [../../design/P-054/option-b-clear-cards/DESIGN.md, ../../design/P-054/option-e-zorro/DESIGN.md]
---

# P-070 Library and live transfer warning cards and details

## Acceptance

- Match the approved Library and Wormhole clickable preview. Use one horizontal row of peer warning cards where grouped, with a pinned top row on the Private Library landing. Place file and decision warnings at their owners. Clear and Zorro keep their own surfaces and type.
- A card exposes its title and Details. The full, localized message lives in a dialog with visible actions. Zorro's dialog uses the complete exclamation portrait and an inked title bubble. Clear uses warning icon and utility styling.
- Review send and Incoming offer keep Not scanned in the file facts after the warning is dismissed. A new file/offer gets a warning. Dismiss neither admits nor declines transfer, creates a code, grants a route, or acknowledges consent. Close returns to the same decision. A rebind of the same decision preserves dismissal.
- Preserve Received file's partial-copy consequence and scanner caution, disclosure and picker actions. Preserve exact content and endpoint facts, explicit transfer consent, guidance, and user-triggered Copy code. At 200%, Receive and Decline are still visible on separate rows and Session details starts expanded, with collapse available.
- Use the repository's current spec without amending it. The exact preview was approved in chat. Its local source is `.scratch/library-warning-dismiss-decisions-preview-1595799/proposal/index.html` from the original workspace.

## Implementation and evidence plan

The native Activity owns presentation and already guards callbacks against stale operations. The retained session owns file and live-offer identity and publishes snapshots to the main thread. Keep visual dismissal separate from consent and from the transport or storage worker. Scope it to the active selection or offer. Use compact shared warning rendering with contextual file metadata and the existing protected dialog host. Keep the screen's scrolling and decision capabilities independent of warning dismissal.

The previous native checkpoint contains in-scope Received file and Copy code groundwork. Read its diff and import the relevant app code into the current base. Keep both existing worktrees and the SPEC outside that import. Confirm the candidate source against the approved preview state by state before requesting review.

Use native host rendering and targeted device checks to cover Library, Import and select, Selected post, Raw and Links, Receive setup and review, full incoming offer, Received file and results, Send setup and review, active Send and settings scan status. Check Clear/Zorro, Light/Dark, 100/200 and the longer existing locales. Verify the visible icon, bubble tail, card geometry, viewport actions and focus. Test exact facts, alternate files, same-state redraw, fresh offers, and Copy code through their owning controls. Run debug assembly and lint for Java/resources. Compare actual native captures against the approved preview and correct discrepancies before the approval review. Keep any missing evidence explicit.

## Review and completion

One independent review and one independent re-review per the repository procedure. Freeze the complete candidate and list every changed path before submission. Record the actual verdict and covered checks before local integration.

## Initial verification status

- Reopened the approved clickable revision in eight profiles and captured 288 screen states. The separate same-page lifecycle check passed for a retained file, a new file, and a new offer with the same filename.
- Debug app and instrumentation assembly, ordinary JVM tests, and lint passed. The native host warning tests and the localized viewport comparisons passed. They cover the 312 dp preview profile and compact 320 × 480 at 200%, the separate Receive and Decline targets, the Receive confirmation order, retained scan metadata, received-file Send consent, and the compact Received file Close control.
- Full-screen comparisons record surrounding layout differences on Private Library, Selected post, and Raw Links. Native warning controls and dialogs remain available for comparison in those paths.
- The first method of the API 36 Direct run reached Raw Send review and failed when Espresso tried to click its partly visible second card. The superseded batch was interrupted during its next method. The focused rerun uses a horizontal swipe before tapping the card. The final API 30 and API 36 device checks remain open. The shared runner refused an attached device on repeated attempts and stopped the API 30 guest when another device appeared during boot.
- Independent review and main integration are pending the remaining verification.

### Layout correction and API 30/36 results

- Private Library uses the approved action rows, a separate kept catalog with search
  and paging, and Storage below the catalog entry. Selected post puts the record
  and record navigation first, collapses Attribution initially, and keeps the
  portrait-free Not scanned card beside the decision. Raw Links lists the
  destination category, label and host. Clear expands consent in the selected row
  and Zorro uses a separate themed confirmation.
- The Android host captures passed at 100% and 200% in Clear and Zorro, including
  Light/Dark, narrow layouts, and the Czech, Spanish and Russian cases. The local
  comparison contains the approved proposal, the previous Android renders and
  the corrected Android renders. The host renders use synthetic file data.
- Debug app and instrumentation assembly, 1,404 ordinary JVM tests, and lint passed
  against the corrected app. The device runs used the guarded local runner with
  hardware GLES and an isolated ADB listener after the shared slot and emulator
  Vulkan initialization caused failed attempts. All five Send and warning host
  regressions also passed, including warning dismissal, large-text layout and
  code withdrawal.
- **API 30:** Direct Selected post transfer passed with the actual native entry,
  offer decision, closed receipt and native preview. Reopening a kept Selected
  post through the catalog on a fresh Library owner passed.
- **API 36:** Direct empty, small and maximum-size opaque transfers, Selected post
  and Raw receipt/resend passed. The separate Raw Links check passed an inline
  Cancel with zero outgoing requests, one confirmed child GET and explicit local
  recovery of the original saved page. The Raw Links test scopes its assertions
  to the visible inline decision where the dialog also has hidden platform views.
- The product SPEC and approved clickable proposal remain unchanged. The corrected
  native renders are available for the owner's approval before independent review.
  The independent verdict and local integration are still pending.

### Independent review 1

- The owner approved the rendered Android screens for candidate `d5c54da`.
  Fresh Astra (`gpt-6-astra`, high) run `/root/p070_review` returned **REWORK**
  on that candidate against `8bf22b5`. It verified the patch and tree
  `b810d9259a450c872b6a48256537c9dd1ea45afc`, and inspected all 41 changed paths
  without carrying forward a previous verdict.
- The reviewer confirmed the two native render matrices, five warning host cases,
  assembly, lint, the 1,404-test JVM result, and the four scoped device receipts.
- P2: the early code-ready branch omitted the expiry and captured mailbox and
  relay from waiting Send. The ready-state render shortcut also skipped expiry
  updates. B-11 requires these facts during the operation, and the approved
  clickable waiting screen includes the expiry and Session details.
- The correction restores the countdown alongside Cancel, exposes the existing
  captured-pair disclosure during waiting, and updates the displayed expiry
  in place on the session's existing notifications. Recheck Copy feedback,
  scroll position, and captured endpoints under a settings change with the
  file still waiting for its peer. Recheck the Direct device Send entry.
- A re-review remains available after verification and the owner's approval of
  the corrected waiting Send renders. Local integration awaits approval.

### Approved warning and confirmation preview

The owner approved the revised clickable Library and Wormhole preview at
`.scratch/p070-warning-list-preview/proposal/index.html`. Android already shares a
horizontal warning row and its themed Details dialog. Optional scan cards still
have inconsistent dismissal rules, and confirmations mix the row with full inline
warning blocks. Transfer settings returns to the same native confirmation used
by Send or Receive setup.

Reuse the existing row and dialog. Show the full notices in Details and keep
the scan fact, exact endpoints and essential code and relay facts in their
decisions. Preserve the file panel, guide, consent checks, action placement and
runtime owners. Scope dismissals to the selection or transfer so a redraw keeps
the choice and a new code, file or offer receives its warnings. A separate
confirmation for Transfer settings would duplicate the same decision and guards.

Capture baseline and revised Android views with matched fixtures. Exercise
scrolling, Details, Close, Dismiss, persistent facts, redraws and fresh decisions
in Clear and Zorro at 100% and 200%. Run assembly, lint and the focused warning
regressions. The resulting Android comparison requires owner approval before
independent review.

The matched before renders use `9dac58d`. The current Android host captures
include the normal and scrolled confirmation, the actual Transfer settings
return path, dialog actions and retained scan facts. The gallery at
`.scratch/p070-android-confirmations/index.html` contains 160 matched pairs.
The confirmation test exercises the full code and server messages and checks
that a new Receive code restores the cards. The warning and Library viewport
matrices also passed in the two skins with narrow and localized profiles.

### Android approval corrections

The owner identified three states in the Android gallery at `16575e3`. Raw
Discard uses Clear's text-only destructive style instead of the approved
outline. The warning dialog lays out its button labels at the top of their
targets. The transfer result still puts code and server notices outside the
warning row, the nested row can take spare height, and Close uses a transparent
outlined surface.

Reuse the existing outlined destructive treatment for Raw. Center the labels
within equal-height warning buttons when they fit side by side. Measure the
warning row to the cards' content height and reuse the three-card confirmation
pattern for transfer results. Keep the exact outcome, dismissal, and Close
navigation. Set an opaque theme surface on result Close. Recheck the reported
Android states and nearby confirmation and warning controls at both text sizes
before returning the correction for visual approval.

The correction gallery at `.scratch/p070-android-corrections/index.html` has
24 matched Android host pairs and opens the transfer result's full code and
server notices. The reported layout checks verify uniform card widths in the
initial viewport, compact height, Raw Discard's red outline, and the opaque
Close surface. Dialog alignment, confirmation and result-dismissal regressions,
debug assembly, and lint passed.

### Final device checks and independent review

- The owner approved the corrected Android renders at `fdb3404`. The final
  candidate `aa264cf` changed only the Raw Send instrumentation action. The
  original API 36 run stopped when a fixed swipe left the second warning card
  partly outside Espresso's tap target. The fixture now positions that card
  before the same tap, and the complete transfer method passed on rerun. All
  four final device receipts share the same app APK SHA-256
  `10dbe8419b9a3a449911f7396cc69db2f319f8207827687c9dbd102481432cf0`.
- **API 30:** Direct Selected post receipt and resend, including the waiting
  expiry update, and fresh kept-item reopen, stale Delete refusal and explicit
  deletion passed.
- **API 36:** Direct empty, 32,769-byte and 16 MiB opaque receives, provider
  cancellation, maximum Selected post and Raw receipt/resend passed. Raw Links
  also passed consent, Cancel with zero requests, one confirmed child GET,
  and explicit recovery of the saved page. The device scope was Direct and
  Library. No new Tor test ran.
- Debug app and instrumentation assembly, 1,404 ordinary JVM tests, lint and
  the focused Android render tests passed. The final render tests checked the
  corrected cards and dialogs in both skins at both text sizes, including
  retained scan facts, the Raw Discard outline and transfer result Close.
- Fresh Astra (`gpt-6-astra`, high) run `/root/p070_round_2` returned **APPROVE**
  on `aa264cff685133c9d4b83db0c378ee273679330e` against
  `8968df971ee6c5350435151f95d8f81f58ddd15b`. It verified tree
  `b15a8e9f975fc27b2a0d1aa42fa405ef7b90cae2`, accounted for all 41 changed
  paths, and verified the four device receipts. It confirmed that waiting Send
  keeps the live countdown and captured endpoints, resolving the first-round
  finding. The reviewer reported no blocking findings or missing required
  checks.
