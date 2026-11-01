# Root correction notes during Sonnet round2

These are concrete binding/test observations, not an independent review or score.
Recheck against the final round2 source; presentation remains Sonnet's assignment.

Root added `AppearanceSettingsHostTest` during continuation: actual B/E Settings
controls exercise independently remembered modes through the asynchronous writer,
window pinning/no-launch and an actual failed-write UI rollback. Its two cases are
now passing in the35-case final round2 run; they were not part of the earlier30.

## Current-platform status-inset concern (after round2 submission)

`AppearanceActivity` requests light status icons for Zorro Parchment, but its outer
View paints the status-inset padding with cream `purlBackground`. The theme's black
`statusBarColor` does not supply that background under current edge-to-edge rules.
[Android's official guidance](https://developer.android.com/develop/ui/views/layout/edge-to-edge)
confirms transparent system bars for this target and the need to match icon tone
to the app-drawn background. This is a source inference, not physical-device proof.

Root added `AppearanceChromeHostTest` to compare the actual app-drawn status inset
with the requested icon tone for both skins/modes using synthetic insets. Its
separate run **failed** on Zorro Light: contrast1.1549985:1 (1 test,1 failure).
This is **not** part of the35-case pass and is not a capture of actual system UI.
Sonnet must correct the app-owned chrome within the remaining authorized layout
round; do not rely on an opaque legacy status-bar colour. Device verification on
API30/current Android remains required regardless of the host result.

- The real core render matrix now passes (144 captures); this does not test
  accessibility labels or touch/keyboard/IME behavior.
- The current B result-card and E result-panel output headings omit
  `android:labelFor="@id/base_url"`. Existing P-038 coverage requires an actual
  field label. Original-source headings still label `original_url`. Restore
  actual label relationships, without hidden test-only views.
- Current MainActivity does not explicitly save/restore the folded Tips state.
  Android's ordinary View hierarchy state does not itself promise to restore a
  container's visibility. Root added actual-controller host coverage for the home
  draft/fold across configuration recreation, pending execution. Preserve the
  agreed per-screen fold state without introducing a permanent preference.
  Also update the tips action's accessible name with its displayed Show/Hide
  action; the current XML description always says Hide even after folding.
- The intermediate Original disclosure reports the navigation states Selected /
  Destination via `appearance_selected` / `appearance_destination`. Its actual
  state is expanded/collapsed. Use meaningful localized disclosure state rather
  than borrowing a navigation-state label.
- Existing cleaning device tests need legitimate adaptation to designed controls:
  B has a MaterialSwitch and E a MaterialButton for each occurrence; the old
  ImageView/first-child search is obsolete. Root changed the three test helpers
  to the actual row-local `parameter_name_add` action. This retains real click,
  identity, keyboard and accessibility assertions; none were executed.
- The designed code line combines key/value. Root adapted the old separate-value
  assertions to check exact combined raw text AND complete localized accessible
  name/value for all nine independent fixture occurrences, including flag/empty,
  duplicate, raw encoding and fragment distinctions. No `parameter_value` shim
  should be added to production.
- Root also adapted the accessibility test source for original disclosure/explicit
  Edit replaces initial always-visible source; both fields are editable; Reset
  is always available; the route sheet replaces the old Tor switch; B's template
  masthead has Settings rather than a graphic Back control; E retains graphic
  Back. Keep system Back and every actual reachable control. Test actual designed
  controls rather than reinstating legacy chrome for an old assertion. The
  independent Why action may intervene in real TAB order; bounded actual TAB
  traversal must still reach the next occurrence. Composite dock labels are
  checked recursively for clipping. The old fixed top-gravity assertion described
  legacy field styling; actual focus/IME/scroll reachability remains required.
- Root adapted the three screen-protection test sources to the CompoundButton
  interface used by MaterialSwitch. Clear separates the visible title from its
  toggle; the tests now require the real visible title plus the toggle's accessible
  name, and track the title's actual glyph lines. Native scrolling locates that
  section instead of assuming it is the first Settings child. Checked state,
  keyboard/node activation, failed-write authority, secure flags, actual captures,
  full warning/status glyph coverage and >=48dp real touch regions remain asserted.

All device tests remain **NOT RUN**. Host compilation is still required. These
notes do not grant runtime permission or replace actual acceptance.

## Resource-harness scope to reconcile before submission

At the observed intermediate round2 revision, `ProductionLayoutsTest` still
filters non-English renders to Clear/light/200% or Zorro/light/phone; it does not
provide both skins/modes at200% in every locale, genuine320dp/short compact
coverage, or complete dark/wide coverage. Core Activity renders are separate
and broader. Do not report the reduced secondary-screen sample as the full matrix.

The intermediate viewer fixture also replaces JavaScript/form consent bodies
and route/privacy details with short English "Synthetic ... notice" strings.
Keep identifiers/URLs/progress synthetic, but use complete real localized warning
bodies to assess their layout. Short test prose cannot establish that full privacy
warnings fit or remain reachable. Recheck the final harness: Sonnet is still
editing it, so these observations may already be corrected before handoff.
