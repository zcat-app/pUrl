# Bookmark transfer JSON, version 1

The accepted behavior is [SPEC D-3](SPEC.md#d-3-local-bookmark-export-and-import).
This document describes its wire format and finite parser/token bounds.

```json
{"format":"purl-address-book","version":1,"records":[
  {"url":"https://example.invalid/č?q=%2f#část","name":"🦀",
   "topic":null,"description":"Line one\nLine two","timestampMs":-1}
]}
```

The envelope requires exact string `format`, integer token `version:1`, and array
`records`. By default, export emits every record, sorted by exact URL in Realm's native ascending
order (including legacy null keys), independently of the list's topic filter. Each
row exports all five fields in the order shown. No export time, device identifiers,
preferences, cookies or archive contents are included.

Import requires string URL/name, the shared D-2 HTTP(S)/host predicate and nonblank
name. Optional topic/description accept string or null; omission becomes null, and
empty strings remain distinct. `timestampMs` is required, a decimal JSON integer
without fraction/exponent, at most 20 characters and in signed 64-bit range. It is
parsed directly as a long, never through floating point. A wrong/missing known type,
invalid URL/name or out-of-range timestamp excludes the row, while analysis continues.
Strings remain exact: no trim, cleaning, Unicode normalization or rewritten escapes
are stored. Legacy-invalid URL/name rows may be exported but cannot become new records.

UTF-8 decoding is strict. All decoded strings must contain Unicode scalar values;
paired escaped surrogates are accepted, unpaired surrogates are rejected. Duplicate
object names anywhere, malformed/trailing JSON and unsupported envelopes reject the
entire file. Unknown members are structurally skipped and counted for a visible
ignored/not-retained notice; their values never enter a bookmark or execute.

| Limit | Version 1 |
| --- | --- |
| Encoded input or export | 8,388,608 bytes, counted from bytes rather than provider metadata |
| Rows, including invalid and duplicate rows | 10,000 |
| Decoded URL / name / topic / description | 16,384 / 4,096 / 4,096 / 65,536 UTF-8 bytes |
| Object/array nesting | 16 levels, root object counts as level 1 |
| Members per object / decoded member name | 32 / 256 UTF-8 bytes |
| Number token anywhere | 128 ASCII characters; timestamp has the stricter integer bound above |
| Unknown single string | 65,536 UTF-8 bytes |
| Aggregate ignored material | 1,048,576 bytes: decoded key/string UTF-8 payload, string/key delimiters, preceding member separator, number/literal tokens, container/member syntax and whitespace inside ignored values |

The streaming reader retains only bounded record fields and nesting/name sets. The
owned 8 MiB source snapshot is immutable before analysis. UTF-16 string length is
checked while decoding, then scalar validity and exact UTF-8 size are checked. Realm
may allocate one existing legacy String before an export bound can be checked; export
does not first detach the whole database. Only a URL over 16,384 UTF-8 bytes
can qualify a whole record for omission. The original book must pass the row
limit and all other fields must pass even on those records. The remaining
document must fit the byte limit. Only explicit approval for that nonempty
staged remainder allows destination selection. A full unsupported export never reaches
provider writing and is never silently truncated.

Ignored accounting uses decoded scalar text for key/string payloads, rather than
the length of its escape spelling; their quotes and key colon are also charged.
An unknown member in a supported envelope/row includes its preceding comma when
present. Inside unknown values, every literal (`null`, `true`, `false`), number,
brace/bracket, comma/colon, quote and internal whitespace contributes to the same
aggregate budget. Empty containers and literal-only arrays cannot bypass it.

Preview reports new, already-saved, saved-URL conflict, identical file duplicate,
ambiguous same-URL and invalid row counts, plus ignored fields and selected additions.
Equality compares all five supported fields exactly. Unknown members do not affect
equality. Any differing or individually invalid alternative with a repeated string
URL excludes its whole group. No first/last winner is chosen. Only valid unambiguous
new rows are selectable. A later occupancy invalidates the entire confirmed batch;
refreshed analysis needs another explicit Apply. Previously excluded rows cannot
become newly selectable because an unrelated edit removed their saved identity.
The transfer screen keeps system-bar insets on a plain outer container and scrolls
its controls/counts around a fixed 240dp recycled preview viewport, so short screens
can inspect rows and reach Apply without rendering the
whole admitted list. No selection changes or writes occur merely by scrolling.

Provider streams, staging and cleanup belong to one application-context worker with
no queue. Cancelling pre-transaction work revokes authority and interrupts the worker;
uncooperative provider calls can remain blocked and keep admission busy. The worker
owns close; the UI never closes provider streams. A 30-second notice offers Cancel,
never automatic completion. Rotation keeps only the session token and reattaches to
retained analysis/selection. Process death loses that state and never replays work.
After transaction admission, an explicitly authorized import may finish after the
screen leaves. Lost success feedback does not prove rollback; current contents or a
fresh reimport resolve the result.

Export first closes a full private JSON stage, then requests a new document with
`ACTION_CREATE_DOCUMENT`; import uses `ACTION_OPEN_DOCUMENT`. Both request
`CATEGORY_OPENABLE`, `application/json` and `EXTRA_LOCAL_ONLY`. This is a picker hint;
providers control their own network access. pURL adds no network call, destination
visit, backend or persistent URI grant. The JSON is readable, not encrypted. Export
success follows writing, flush and stream close; failure may leave an incomplete new
provider document. pURL never deletes source/preexisting documents. Owned cache files
are removed on release; subsequent admission examines at most 64 cache-directory
entries, counts unrelated entries too, and deletes only matching orphan stage files
using the dedicated prefix and suffix. Cancellation is checked while enumerating.
