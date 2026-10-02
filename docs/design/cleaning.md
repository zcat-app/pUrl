# Cleaning and editor state

Status: proposed design. Contract: [C-1](../SPEC.md#c-1-local-processing),
[C-2](../SPEC.md#c-2-selection-policy), [C-3](../SPEC.md#c-3-consistent-output).

## Problem and evidence

`ParseURLUtils` uses string splitting and matches known sites against the entire
base URL. Rebuilding is duplicated in `PurlActivity`, `ClipboardActivity`, and
`OpenLinkActivity`. Editor selection and automatic defaults can overwrite each other.

The 2026-10-01 review reported probe reproductions of lost fragments, `flag=null`,
fragment parameters moved into the query, collapsed duplicates, stale values after
editing, and an empty manual selection being repopulated. Source inspection also
shows substring host matching and an unguarded null input. Reproduce the relevant
case against the current tree before implementing a fix.

## Proposed approach

Use one parser/rebuilder shared by all three entry points. Represent query and
fragment separately. Retain raw encoding, parameter order, duplicate occurrences,
and the distinction between a valueless parameter and an empty value. Match known
sites against a parsed hostname with explicit domain boundaries.

Separate defaults for a new input from user choices on that input. An empty explicit
selection is valid. Editing the source must not carry old parameter values or another
host's rules into the new URL. Define when selections survive an edit using examples
before choosing a state representation.

Keep the existing Java/Activity/XML structure. A JVM-testable helper is preferred;
evaluate parser choices against raw round-trip behavior before adopting a URI library.
Fixing each Activity separately may be useful for an urgent defect but perpetuates
the consistency risk. New conservative/aggressive modes are a separate product change.

## Verification examples

These are proposed acceptance examples to resolve and encode in tickets:

| Input/action | Expected result |
| --- | --- |
| Drop the query from `https://example.org/p?utm_source=x#section` | `https://example.org/p#section` |
| Keep `flag` in `https://example.org/?flag` | Preserve `?flag`, without adding `=null` |
| Keep both occurrences in `https://example.org/?a=1&a=1` | Preserve both occurrences and order |
| Keep `x` in `https://example.org/#x=1` | Keep it in the fragment |
| Use `youtube.com.evil.example`, or put `.google.` in a path | Do not apply another site's rule |
| Drop the last automatically kept parameter | Keep the manual selection empty |
| Edit a selected parameter value or change host | Never serialize the old value or host's selection |

Add encoded separators, empty values, ordinary anchors, and combined query/fragment
cases. Check parity across editor, clipboard, and open-link routes. Device tests
cover selection UI, text editing, incoming intents, and recreation; helper tests
alone do not establish those behaviors.

## Decisions before implementation

- Define fragment-query recognition, including URLs containing both query and fragment.
- Define selection preservation when input changes; cover repeated parameters explicitly.
- Define supported input schemes and handling of null extras, malformed URLs, and shared
  prose. Keep general text extraction separate from the pure URL transformation.
- Investigate Android intent resolution on devices before selecting a manifest repair;
  the historical host-filter explanation remains a hypothesis.
