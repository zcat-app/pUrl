# P-053 remembered opening setup — proposed amendment

Status: **awaiting explicit user approval** (2026-10-18). This document is a
proposal, not accepted behavior. `docs/SPEC.md` has not been changed.

## Why approval is required

SPEC D-2 and D-3 currently require preserving the bookmark schema and exact transfer
fields. B-12 explicitly fixes schema 1 and derives route from the visible host.
B-4 freezes an archive's ordinary Direct/Tor preference independently of source
metadata. These commitments do not authorize persisting a viewer's setup or using
it to select a separate source visit. D-4 defines kept content, but no historical
capture-setup record or source-visit action. The user requested an amendment proposal
before implementation; AGENTS.md also requires explicit approval for spec changes.

## Proposed contract text

The following paragraphs would amend D-2/D-3/D-4, B-4 and B-12 together. Existing
privacy, consent, ownership, migration and transfer requirements otherwise continue.

### Destination presentation and evidence

Bookmarks and saved pages show a destination badge derived locally from the actual
parsed URL hostname: **Web**, **Onion · Tor**, or **I2P · Eepsite**. A hostname in a
path, query, fragment, username or display name cannot determine the badge. Invalid
or absent destination information is shown as unknown; unsupported destinations
remain visibly unsupported. A badge grants no naming trust, reachability, route
admission or authenticity. A Web destination visited through Tor remains Web;
its selected route is shown separately.

Saved-page presentation distinguishes **Offline snapshot**, historical source
destination and historical capture setup. Neither a source URL nor a capture route
makes snapshot display online. Listing, editing, saving and restoring these screens
starts no connection or router, resolves no hostname and performs no active leak test.

### Remembered opening setup

A bookmark saved from an actual viewer may retain that viewer's selected route
(Direct, Tor or I2P) and applicable browsing configuration. An app-captured page may
retain its actual source destination and capture configuration, bound to the exact
immutable captured item. Record both the requested JavaScript setting and observed
effective script state; the image/DOM-storage policy derived from it and the Safe
Browsing setting are shown as applicable. Unknown or unobserved values stay unknown.
These historical observations do not establish a successful fetch, authenticity,
DNS containment or future capability support.

Manual bookmark entry offers an explicit setup choice. Mark it as user-selected,
not observed viewer history. Existing items with no evidence have unknown setup;
never backfill from current global preferences, filename, source suffix or a later
visit. Preserve supported imported/received attribution as declared and unverified;
never promote sender/provider metadata to locally observed history or naming trust.

The record is finite, typed and versioned: source URL at most 16,384 UTF-8 bytes,
fixed route/setting/provenance values and optional observation timestamp, with a
20 KiB maximum complete record. Refuse malformed, contradictory or oversized new
metadata visibly without truncating or destroying the existing item. Library
metadata participates in existing owned-storage reservations and no-backup policy;
this amendment does not increase storage budgets or relabel bookmarks as protected.

### Explicit online use

Bookmarks offer **Open with saved setup** when a usable setup is present. Saved
pages with an admitted source offer **Visit source with saved setup** as a separate
online action. Before starting, show the exact destination, provenance, remembered
route and applicable settings. Offer an explicit alternative setup where supported.
Unknown setup is explained and requires an explicit current choice; no fabricated
saved setup is offered.

Restoring setup passes through existing destination validation, current capabilities,
connectivity, local trusted-name generation, route admission and readiness flows.
Require applicable fresh confirmed Start, JavaScript/form consent and warnings.
Remembered settings are configuration requests, never persisted consent or authority.
Persist no leases, controller generations, pause claims, live handles, headers,
request bodies, cookies or WebView history as opening setup. Do not change global
preferences merely to apply a per-visit setup. Never automatically navigate, reload,
resend a form, resume old work or restart an engine.

An unavailable or conflicting remembered route/settings combination explains the
specific reason and requires an explicit supported alternative. Never silently
fall back to Direct, switch network, weaken scripts/Safe Browsing controls or
substitute an unsupported protocol. Enabling scripts remains subject to existing
document-start support and fresh viewer consent where applicable.

A saved-page source visit uses B-4's one-use confirmation and existing immutable
snapshot/reader owners. If a different native route is needed, actual parent
renderer destruction and the required native retirement/proxy-clear barriers precede
child launch. A same-route child can retain compatible ownership only where already
permitted. Cancellation, recreation, stale confirmation or route loss invalidates
pending online authority. Retained bytes remain available for explicit local display
recovery; process loss never recreates a visit or reopens a provider. Opening or
reopening a snapshot starts neither Tor nor I2P.

For this new explicit source action, the confirmed saved or alternative setup may
select the child route. Ordinary archive Links retain B-4's frozen route rule.
Source metadata alone never changes an archive session's frozen preference.

### Preservation, editing and transfers

Permit a versioned, data-preserving local bookmark migration from schema 1 to schema
2 to add optional opening metadata. Preserve existing exact URL keys, all five
original fields, timestamps, detached DAO semantics, atomic original-key edits and
collision/missing-source refusal. Supported legacy databases migrate without
inventing setup; unsupported/corrupt schemas remain intact with visible refusal.
Library metadata upgrades preserve existing immutable payload bytes, identities,
publication/deletion state, original worker/renderer recovery and quota accounting.

Revalidate setup when a bookmark URL changes. When destination type changes or the
remembered route/settings conflict, explain the conflict and require an explicit
compatible choice or explicit clearing of setup before saving that edit. A URL edit
never turns old observed history into an observation of the new destination. Preserve
the draft on refusal; do not silently clear metadata, rewrite the URL or save partially.

Preserve existing transfer formats. Version-1 `purl-address-book` exports continue
to contain only their current fields; explain that local opening setup is omitted.
Version-1 imports have unknown opening setup, retain their existing classification
and ignore bounded unknown fields with the existing notice. Selected-post version-1,
exact Raw saved-page bytes and Wormhole file-v1 remain unchanged. Supported imported
source/author/date attribution stays declared/unverified; it supplies no route history.
Transferring opening setup in a new wire format would require a separate explicit
version proposal; no existing format silently gains fields or changes meaning.

In B-12, replace the schema-1-only restriction with the approved local migration
above. Actual parsed destination still constrains route: Onion requires Tor and
I2P requires the supported fixed I2P viewer. Remembered setup supplies no readable
name mapping, b32 override, circuit, identity reset or routing permission.

## Consequences and unchanged gates

Approval authorizes historical setup display, the local migration and new explicit
opening actions, including their scoped override of frozen archive child preference.
It does not approve a transfer-format change, new network architecture or endpoints,
raising minSdk, altered I2P deadlines, waived debugger resource bounds, or a weaker
DNS/privacy contract. B-12 debugger resource/acknowledgement proof, B-4 actual capture/
retirement checks and all claimed compatibility cells remain required.

If DNS containment requires a new architecture or supported APIs cannot meet the
existing debugger contract, present the concrete evidence and necessary decision
separately. Approval here does not prejudge those investigations.
