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

The URL is currently the record identity. The earlier review found that editing it
can create another record or overwrite a record at the destination URL. Decide rename
and collision behavior before implementing a repair. A stable independent ID is one
option, but adds a schema migration; explicit rename handling may be sufficient.

Visit/copy actions should have an explicit relationship to unsaved edits. Choose
between using the validated draft or clearly requiring save first. Offline bookmark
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

Choose bookmark rename/collision semantics, backup scope, archive script/network
policy, size limits, and temporary-file cleanup. Keep these decisions independent
of optional encrypted bookmarks. Serialize schema-changing work and test upgrades
from every supported released schema before release.
