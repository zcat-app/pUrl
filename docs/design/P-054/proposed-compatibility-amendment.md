# Proposed routing amendments for full B/E design compatibility

Status: explicitly approved by the user in this chat on 2026-10-22 and adopted
into SPEC B-1/B-4. Implementation and host checks are authorized. Runtime testing
remains prohibited until separate approval.

The selected templates include B's global route control, E's one-visit Open route
sheet, and an archive online-confirmation route chooser. Preserve those affordances
with real semantics instead of silently converting/removing them.

## Proposed B-1 addition

An explicit app opening control may select Direct or Tor for the next ordinary
HTTP(S) visit without changing the saved global preference. Label whether a control
changes the global default or only the next visit. B's global route control retains
its stated scope; E's Open route sheet is a next-visit choice. A next-visit choice
creates a separate fixed-route viewer and cannot change an existing viewer's route.
It starts no route or request until the user completes the existing explicit Open
and applicable route/consent gates. Cancellation does not remember an unauthorized
opening, start a route or replay work. Public onion destinations still require Tor;
supported I2P destinations still require I2P and retain all original applicability,
naming, resource and Start/Load gates. Unsupported route/destination combinations
are visibly unavailable and never substitute Direct or an external browser.

## Proposed B-4 amendment

Replace the ordinary archive-child rule that every destination must use the
parent's frozen preference with this bounded choice: an explicit Open online?
confirmation may select Direct or Tor for an ordinary HTTP(S) destination, initially
showing the parent's frozen preference. The choice authorizes only a fresh separate
online child with that fixed route. It neither changes the saved global preference
nor changes the offline parent's policy or any existing child's route. Required
parent/renderer/reader retirement barriers complete before the selected child is
launched. Onion and I2P requirements remain mandatory as in B-1; unavailable
combinations remain visibly disabled. Merely opening the chooser or cancelling it
starts no router or request. Existing finite grants, consent, cancellation,
retirement and exact-byte local recovery requirements remain unchanged.

## Compatible work needing no routing amendment

Retain design Copy/Save/Paste, task-home URL drafts, original/result disclosure and
editing affordances, search/topic controls, adaptive panes, native tab semantics,
and both skins' typography/art/components. Bind them to shared original owners.
Preserve Exit and About/other-app capabilities in suitable overflow/About locations.
Extend B's incomplete Receive/confirmation/Response mock coverage using B's own
components. None of those omissions justify returning to legacy composition.
