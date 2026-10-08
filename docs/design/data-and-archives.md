# Saved data and archives

Status: proposed design. Contract: [D-1](../SPEC.md#d-1-data-preservation),
[B-4](../SPEC.md#b-4-url-and-archive-entry-modes).

## Address book

`AddressBookDatabase` retains the released Realm schema version 1 without a
destructive fallback. Unsupported versions/shapes produce a visible storage
failure while leaving saved data intact; failed saves retain the draft. `UrlRecordDao`
returns detached copies; preserve that boundary. Introduce tested,
data-preserving migrations before changing the schema. Verification needs an old
database fixture with saved records, an upgrade, and checks of the actual retained
records; opening an empty database does not demonstrate preservation.

The URL remains the exact record identity. User-approved
[D-2](../SPEC.md#d-2-bookmark-editing) selects an atomic original-key rename,
refusal of occupied destinations/new-add collisions and missing sources, and
visible validated draft Copy/Visit without saving. [P-037](../plan/tickets/P-037-bookmark-editing.md)
implements this choice with no schema migration. Stable IDs, Save As, merge/overwrite
and generalized optimistic concurrency remain separate capabilities. Offline bookmark
export/import is a candidate feature with its own format and collision decisions.
The manifest's backup behavior also needs a deliberate policy; document what may
leave local storage before changing it.

## Archive handling

The earlier review identified unclosed streams, UI-thread copies, unfinished dialogs,
Tor-dependent import initialization, and a bare filesystem path passed to WebView.
Reproduce each relevant case against `WebViewExportActivity` and `WebActivity`.

Proposed direction: treat viewing an imported archive as an explicit offline mode,
with a defined script policy. Normalize local URLs, close resources on every path,
validate filenames, bound import size, and perform copying off the UI thread.
These are proposed requirements to settle in the spec before promising isolation.

Test import/export through multiple document providers with Tor both enabled and
disabled. Cover cancellation, malformed/oversized input, write failure, recreation,
and repeated operations. Check output content and reopenability, not just a success
dialog. Use an archive containing remote resource references to verify the chosen
network policy; a local file URL alone does not establish offline behavior.

## Decisions and boundaries

Bookmark editing follows D-2; choose backup scope, archive script/network
policy, size limits, and temporary-file cleanup. Keep these decisions independent
of optional encrypted bookmarks. Serialize schema-changing work and test upgrades
from every supported released schema before release.
