# P-053 destination labels and confirmed network startup

Status: **user-approved scope, 2026-10-18**. The user clarified that the initial
intent was destination labels and destination-appropriate connections, not
remembered browsing configuration. They selected confirmation before starting
Tor/I2P rather than automatic service startup for hidden-network links.

This supersedes the earlier remembered-opening-setup proposal. Its exact reviewed
version is preserved in [the initial proposal snapshot](../verification/P-053-initial-proposal.md);
[Astra's REVISE verdict](../verification/P-053-proposal-review.md) remains historical
proposal evidence, not approval of this revision or of implementation.

## Accepted behavior

Bookmarks, ordinary archive snapshots and Raw saved pages use consistent local
destination categories: **Web**, **Onion service**, **I2P · Eepsite**. Derive a
bookmark/link category from the actual parsed hostname, not display text, path,
query, fragment or username. A Web destination accessed through Tor remains Web.
Unsupported or malformed special-network destinations remain visibly unsupported;
a label never grants route admission, reachability, authenticity or naming trust.

An app-created archive's source category comes from the actual captured page's
destination. Retain/derive it alongside the exact saved item so save, close and
reopen do not lose a known category. No JavaScript, Safe Browsing, image, DOM,
debugger, consent or historical route configuration is saved/restored for this
feature. Imported/received source information is declared/unverified; absent or
ambiguous source information shows **Unknown source**. Neither an archive filename
nor one of its outgoing links supplies the archive's original source category.

Show **Offline snapshot** separately from source category. Opening or listing a
saved snapshot remains offline and starts neither Tor nor I2P. Selected-post
attribution retains B-10's inert plain-text policy; this change adds no source
visit or network client to its native preview.

## Opening a link

- Web uses the existing selected Direct/Tor preference; an archive's ordinary
  preference remains frozen for that session under B-4. Category is not route history.
- Onion requires the supported embedded Tor viewer. If the visit requires starting
  Tor, show the exact destination, required network and Open/Cancel before startup,
  including when the ordinary Tor preference is already on. Preserve the existing
  confirmation when overriding an off preference. Do not rewrite global preferences.
- I2P requires the supported fixed I2P viewer and existing explicit Start/Load flow.
  Show destination, required network and current resource/network notice before
  starting or joining a generation as required by B-1/B-12. Missing trusted naming
  authority or unsupported capability refuses; a label is no accepted mapping.

An already authorized ready engine may be reused only through current route,
generation and native-lease admission. No restart or destination replay follows
backgrounding, readiness loss or a cancelled/stale confirmation. Cancel starts no
new engine/destination work for that action; it does not stop another authorized
owner. Existing JavaScript/form consent remains separate and fresh where required.

Archive Links always retain B-4's explicit online destination/route confirmation.
Combine compatible disclosures in an existing confirmation rather than stacking
duplicate prompts; an archive-origin receipt must never bypass a required service
Start or destination consent. Different-route children still require actual parent
renderer destruction and native retirement/proxy-clear barriers, with retained
local bytes and explicit recovery on cancellation/failure. Links inside a fixed
online viewer cannot automatically switch its route or start another engine.

## Persistence and scope

Bookmark categories are derived from the URL; schema 1, exact URL keys, atomic
editing and version-1 import/export fields remain unchanged. Editing a URL updates
its displayed category from the new parsed host without saving or starting a route.
There is no remembered-setup conflict to clear and no manual setup selector.

Use existing bounded archive parsing and snapshot/item ownership for category
derivation or a finite local category observation. Preserve exact exported/Raw
bytes and existing Selected-post/Wormhole protocols. Do not add fields to transfer
formats, auto-Keep an archive, migrate exports into Library or create a parallel
archive registry merely to display a label. Unknown legacy/imported categories
remain unknown unless the existing bounded bytes establish a source unambiguously.
Any necessary internal metadata change must preserve current items and original
v10 worker/renderer recovery and accounting; no new historical settings are needed.

## Contract and remaining gates

The approved amendment adds destination/source presentation to B-4/D-2/D-4 and
makes confirmation before a new onion-service Tor start explicit in B-1.
It keeps B-12's schema-1 and naming rules, B-10's inert Selected-post attribution
and B-13's truthful network status. There is no saved-setup opening action or
historical-configuration restoration.

This product decision does not establish implementation or runtime acceptance.
I2P debugging still requires the existing resource and worker-acknowledgement proof;
I2P archives require actual capture/immutable ownership/child-retirement and offline
roundtrip checks. DNS containment, actual compatibility cells and final independent
implementation review remain required. A new architecture or weaker contract for
those areas still requires a separate evidence-based decision.
