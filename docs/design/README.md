# Design notes

These notes connect the [product specification](../SPEC.md) to possible changes.
They are working proposals unless a decision is explicitly marked accepted.
[ARCHITECTURE.md](../ARCHITECTURE.md) remains the current implementation reference.

| Note | Scope |
| --- | --- |
| [Cleaning](cleaning.md) | Shared parse/rebuild behavior, editor state, external inputs |
| [Browsing](browsing.md) | Privacy settings, Tor ownership, transport, request debugger |
| [Navigation lifecycle](navigation-lifecycle.md) | Shared request ownership and redirect-handoff investigation |
| [Data and archives](data-and-archives.md) | Migrations, bookmark identity, archive handling, backup |
| [Archive Links list analysis](archive-links-list-analysis.md) | Proposed native link selection, bounded parsing, ownership and route consequences |
| [Archive policy B amendment](archive-policy-B-amendment.md) | Approved online-list contract in SPEC; implementation outstanding in P-035 |
| [Hidden networks and archive sharing](hidden-networks-and-archive-sharing.md) | Selected scope, reviewed planning and unresolved contracts; bounded onion integration approved, remaining feature gates open |
| [Selected-post/library amendment](selected-post-library-amendment.md) | Adopted SPEC B-10/D-4; P-048 native workflow implemented, scoped runtime checks and independent review complete; private Library requires API28+ admission; P-047 scanner remains optional and deferred |
| [Screen-capture protection amendment](screen-capture-protection-amendment.md) | Approved default-on SPEC U-2; Activity/dialog implementation exists, but measured WebView popup exposure blocks full acceptance |
| [Live-delivery amendment](live-delivery-amendment.md) | Approved conditional SPEC B-11/D-4 live-transfer contract; Android, operator and storage gates remain open; mandatory scanning superseded by the 2026-10-17 optional policy |
| [Usability](usability.md) | Adaptive layouts, accessibility, state restoration, device checks |

## Evidence and decisions

The initial notes summarize the repository review recorded on 2026-10-01 and
selected source checks during documentation setup on 2026-10-02. Prior probes and
device attempts were not rerun for this documentation change. Claims from that
review are leads to reproduce when drafting tickets, not new validation results.
The notes retain enough context to work in a fresh clone without local scratch files.

Keep each note focused on the problem, relevant code, constraints, alternatives,
verification, and unresolved decisions. For a single small change, put this
analysis in its ticket instead. For several related tickets, link one shared note.

Record durable decisions beside the relevant design using an ID such as `D-CLEAN-1`,
a status (`proposed`, `accepted`, or `superseded`), the decision, rationale, and
consequences. Acceptance follows the user's selected direction; documenting an
option does not select it. Promote changed product commitments into the spec and
update the architecture reference after implementation.

- [Viewer comparison lab](viewer-lab.md): selected three-engine experiment; no production replacement selected.
