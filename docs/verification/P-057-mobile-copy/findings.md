# Verified findings and corrections

This record distinguishes wording defects, test assumptions and unfinished checks.
It does not grant runtime, network, speech or capture-protection acceptance.

## Confirmed wording defects

- **Screen-protection exception:** U-2.5 names screenshots, recordings and screen
  sharing. The shortened exception initially enumerated only the first two while
  the introduction named all three. All four translations now name all three
  exception modes. Device dependence, accessibility text, external apps,
  Copy/Share/Export, support/OCR and camera/compromised-device/earlier-capture
  limits remain.
- **Sharing reset target:** `SharingServersActivity.showSaved()` hides Zorro's
  form explanation; `save(true)` immediately installs the official pair. A lone
  Restore label lost its target in that view. The labels now identify defaults
  or official settings. Pending-save copy uses the corresponding action names.
  No reset behavior or confirmation policy changed.
- **Lost Library selection:** `PrivateLibraryActivity` detects saved state without
  a retained owner. This does not establish process death. The four translations
  now say the previous selection is unavailable, retaining import-again and kept
  recovery instructions.
- **Failed live transfer:** a failed result does not establish that the peer
  received nothing. The four messages retain this uncertainty and require a new
  code. Receipt text distinguishes verified saved bytes from scanning or Keep.
- **Trusted-name stale state:** a stale result can also follow a failed pre-write
  check. The message does not assert that the stored names definitely changed.
  No writer, trust, retry or retirement behavior changed.

## Verified test assumptions

- **Transfer disclosures:** the destination hint displays the complete localized
  `transfer_provider_note`; the initial screen displays `transfer_notice`.
  Their meanings agree, but they are separate strings. Requiring one to be an
  identical substring of the other was not a visibility or policy test. Only
  those two literal-containment assertions were removed. Actual hint binding,
  complete text, READY versus Done, state, action and geometry checks remain.
- **Cleaning original link:** the existing bounded, selectable, internally
  scrollable field deliberately holds a longer Layout than its visible box.
  Its structural test now verifies complete text, whole visible lines, selection
  and a real scroll range rather than requiring every line on screen at once.
  Ordinary label clipping assertions remain. This is not device gesture evidence.
- **Core navigation:** the fixture now completes the existing 400ms scroll-settle
  interval before checking navigation. Its large-text pin expectation follows
  the unchanged production height threshold; short windows keep scrolling card
  actions. The resumed Core method passed.
- **About:** full-content synthetic sizing now converges on actual laid-out
  children. Command checks use the current explicit in-app fallback when the
  host has no external browser. Empty-notice expectations use the accepted copy.
  All 13 corrected methods passed.

## Preserved baseline discrepancies

- **Names reading gate:** the test compares the current viewport with a state
  intentionally latched after the mapping ends were reached. The same 64-cell
  test with the original Names resources reproduces all 16 current failures,
  in the same order. Aggregation retains the final failed assertion while
  allowing every cell's copy, complete identities, targets, state and geometry
  checks to run. This isolates the observed discrepancies from the rewrite;
  it does not establish production gate correctness or explain every earlier
  scroll/layout event. Keep the gate check visibly red for separate investigation.
- **I2P initial viewport:** all 768 current scene cells completed their structural
  checks before the final aggregate failed on 20 Connecting/Limit first-frame
  positions. The only revised I2P scene string is the stop note, which is GONE
  in those states. Their presenter, layout and visible copy are unchanged.
  This is a source-traced baseline limitation, not a separate baseline runtime
  experiment or a passing full I2P suite. A base/current comparison of those
  named cells is the next discriminating check before selecting a layout fix.

The Library failures were stale dialog accessors: the unchanged controller uses
`setView(customList)`, so AlertDialog's built-in `getListView()` returns null.
The corrected test traverses the real list, retaining three-row/index/click
checks. All six selected Library methods pass after the Russian receipt correction.
The route-sheet host resource failure was followed by per-cell dialog teardown
and Robolectric history cleanup; its full method then passed. No memory failure
is counted as a production app failure or a passing test.

The final ordinary artifacts exclude the temporary baseline resource overlay.
Actual APK resource inspection confirms the final four-language Names, receipt
and reset text. No production gate or responsive layout was changed by this pass.

Separate investigation tickets: [P-058: Names](../../plan/tickets/P-058-trusted-names-reading-gate.md)
and [P-059: I2P](../../plan/tickets/P-059-i2p-initial-viewport.md). Neither is marked resolved by P-057.
