# Cleaning and editor state

Status: accepted P-003 behavior plus remaining proposals. Contract: [C-1](../SPEC.md#c-1-local-processing),
[C-2](../SPEC.md#c-2-selection-policy), [C-3](../SPEC.md#c-3-consistent-output).

## Problem and evidence

Before P-003, `ParseURLUtils` split across query/fragment boundaries. Rebuilding
was duplicated in `PurlActivity`, `ClipboardActivity`, and dormant OpenLinkActivity
code. Editor selection and automatic defaults overwrote each other. Existing
essential-parameter rules still match against the entire base URL.

The 2026-10-01 review reported probe reproductions of lost fragments, `flag=null`,
fragment parameters moved into the query, collapsed duplicates, stale values after
editing, and an empty manual selection being repopulated. Source inspection also
showed substring host matching and an unguarded null input. P-003 reproduces and
repairs the component/selection defects and guards null input; the broader
essential-query host rules remain follow-up work.

## Accepted approach (P-003)

One pure-Java parser/rebuilder serves the editor and clipboard path. Open-link's
active route forwards to the editor; its unused duplicate serializer is removed.
Separate query parameters from ordinary fragments before splitting literal `&`
and the first `=`. Retain raw encoding, parameter order, duplicate occurrences,
and valueless versus empty values. Selection belongs to each occurrence, not a set
of equal key/value pairs. Empty separator tokens remain independent occurrences if
present among query tokens; an empty query delimiter alone is removed.

Defaults apply only to a new original URL or explicit reset. On unchanged input,
keep/drop updates only serialize the current selection. Any source edit resets to
fresh defaults, refreshes visible rows, and discards old values. Saved Activity state
retains source, selection by occurrence, manually edited output, and detail visibility.

### Fragment exceptions

The user selected explicit host rules instead of the universal `=` heuristic.
`FragmentQueryRules` contains the initial `novinky.cz` entry (domain and
dot-delimited subdomains, case-insensitive, with optional trailing DNS dot).
Match the parsed HTTP(S) host, never a substring in a path, userinfo, or another
domain. Unparseable/partial authorities do not activate an exception.

For an enabled host, recognize a flat fragment beginning with a nonempty `name=`;
the first name must not contain `&`, `=`, `/`, `?`, or `#`. Parse that fragment as
ordered parameters with the same keep/drop controls. All-dropped removes the
fragment; kept values retain `#`, even when a server query is also present. Preserve
ordinary anchors and route-style fragments (`#section`, `#/route?x=1`) unchanged.
For all other hosts, preserve the complete fragment verbatim, even `#x=1`.

The user supplied a Novinky article URL with
`#dop_ab_variant=0&dop_id=40600317&dop_req_id=…&dop_source_zone_name=novinky.web.nexttoart`.
Tests substitute a synthetic request ID. Independently, Novinky article links on
[Seznam's homepage](https://www.seznam.cz/) on 2026-10-03 contained the same flat
format, including `dop_source_zone_name=novinky.sznhp.box`, `source`, `seq_no`, and
`utm_*` keys. This is evidence of syntax, not a claim that every key on that site is
always dispensable. Manual controls can retain any occurrence.

Add another host only with a representative URL, expected cleaned/kept results,
and negative host/ordinary-anchor tests. Do not turn every fragment into a query.
This preserves site-defined anchors and client routing on unrelated sites.

### Remaining proposals

Existing `FastCleanEnum` essential-query defaults, including first-match behavior,
remain unchanged. Its broad base-URL substring matching is a known follow-up:
replace it with explicit actual-host rules after defining supported domain variants.
This ticket's strict host matching applies to the new fragment exception list.
General scheme validation and shared-prose extraction remain separate from raw URL
transformation. Null input is treated as empty to support editor/extra handling.

## Verification examples

P-003 acceptance examples (broader host-rule changes remain proposed):

| Input/action | Expected result |
| --- | --- |
| Drop the query from `https://example.org/p?utm_source=x#section` | `https://example.org/p#section` |
| Keep `flag` in `https://example.org/?flag` | Preserve `?flag`, without adding `=null` |
| Keep both occurrences in `https://example.org/?a=1&a=1` | Preserve both occurrences and order |
| Keep `x` in `https://novinky.cz/#x=1` | Keep it in the fragment |
| Clean `https://example.org/#x=1` | Preserve the opaque fragment unchanged |
| Use `novinky.cz.evil.example`, or put `novinky.cz` in a path | Do not activate the fragment exception |
| Drop the last automatically kept parameter | Keep the manual selection empty |
| Edit a selected parameter value or change host | Never serialize the old value or host's selection |

Add encoded separators, empty values, ordinary anchors, and combined query/fragment
cases. Check parity across editor, clipboard, and open-link routes. Device tests
cover selection UI, text editing, incoming intents, and recreation; helper tests
alone do not establish those behaviors.

## Remaining decisions

- Define replacement host matching for all essential-query rules and domain variants.
- Define supported input schemes and malformed URL/shared-prose handling beyond the
  null-as-empty guard. Keep general text extraction separate from URL transformation.
- Investigate Android intent resolution before changing registration; explicit router
  tests do not settle the historical browser-filter hypothesis.
