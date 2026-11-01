# Root checks of round3 handoff limitations

These are implementer source checks, not another design review or numerical score.
No production code is changed by this note. The third independent Opus verdict is
still required; no fourth design iteration is authorized.

## Kept-item Send entry

Sonnet reports no Send entry from the list and withholds the design's Send tile.
The absence of a direct list button is accurate; the claimed capability gap is
broader than the code supports. `PrivateLibrarySession.open(selected)` reviews the
exact kept item and enters POST or RAW. `openLive(false)` accepts those states when
review is present; it does not require an unkept item. The existing Activity offers
Send in those reviewed states. A kept-item Send tile could therefore enter explicit
selection/review and reuse the existing Send action. It must never send directly,
select bytes automatically or bypass review, raw readiness or confirmation.
This is an unimplemented presentation/navigation mapping, not established evidence
that a new backend or spec amendment is needed. The tile remains absent in the
submitted source; do not treat the missing design feature as accepted.

## Route and direction controls

B's own DESIGN mapping for `screen_send_setup` explicitly retains the Tor checkbox;
its presence is not by itself a conflict with B. Judge each skin against its actual
reference. A Send/Receive workflow selector cannot silently mutate an active
transfer or discard a pending decision. Distinguish navigational entry to existing
setup/review flows from changing a running protocol direction. No new authorization
or decision to drop a selected-design feature has been granted.

## Saved ordering and overflow

Topic grouping changes the old URL-only presentation order, but retains detached
record identities and sorts addresses within topics. This is presentation work
under the approved design requirement, not evidence of a storage/schema conflict.
The design overflow remains absent; keeping a direct Delete action does not itself
prevent also retaining the designed overflow affordance.

All genuine new behavior conflicts must still be reported before choosing a
resolution. Runtime acceptance, final Astra/high and integration remain unrun.
