# Cleaning and editor state

Status: accepted P-003 behavior; P-011 host hardening implemented, validation/review pending. Contract: [C-1](../SPEC.md#c-1-local-processing),
[C-2](../SPEC.md#c-2-selection-policy), [C-3](../SPEC.md#c-3-consistent-output).

## Problem and evidence

Before P-003, `ParseURLUtils` split across query/fragment boundaries. Rebuilding
was duplicated in `PurlActivity`, `ClipboardActivity`, and dormant OpenLinkActivity
code. Editor selection and automatic defaults overwrote each other. Before P-011,
essential-parameter rules also matched against the entire base URL.

The 2026-10-01 review reported probe reproductions of lost fragments, `flag=null`,
fragment parameters moved into the query, collapsed duplicates, stale values after
editing, and an empty manual selection being repopulated. Source inspection also
showed substring host matching and an unguarded null input. P-003 reproduces and
repairs the component/selection defects and guards null input. P-011 replaces the
essential-query substring rules with explicit host rules below.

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

## Known-site query defaults (P-011)

`FastCleanEnum.forUrl` parses the raw base with `java.net.URI`. Only HTTP(S) inputs
with a parsed host are eligible. Compare host names in `Locale.ROOT` lowercase,
ignoring one trailing DNS dot. Each entry accepts its listed host and
**dot-delimited subdomains**. A listed `search.*` host does not enable siblings or
the provider's entire parent domain; for example, `uk.search.yahoo.com` matches,
while `mail.yahoo.com` does not. Host matching does not inspect credentials,
paths, query values, or fragments. Invalid URI syntax/authorities and ports beyond
65535 do not activate defaults. This is rule selection, not general input
validation, URL canonicalization, DNS lookup, or proof that a site is safe.

The 33 existing enum entries retain their parameter names and precedence. Only
the first exact raw key occurrence defaults to kept: duplicates, encoded keys,
case-sensitive parameter names, empty values and valueless flags retain existing
semantics. Manual selection/rebuilding is unchanged. Known host apexes and host
case variants now work consistently with their subdomains. Novinky fragment
recognition is unchanged and independent of essential-query defaults.

All domain data is bundled in the enum; cleaning makes no network request.
Open-ended country patterns such as `.google.` or `search.yahoo` have explicit
replacements. Their provenance was checked on 2026-10-03:

| Provider | Explicit domains / evidence |
| --- | --- |
| Google | All 187 entries from Google's [supported domain list](https://www.google.com/supported_domains), including `.com`, `.cz`, `.co.uk`, `.co.jp`, `.com.au`, `.cat`, etc. The source's leading dots are removed; no wildcard TLD is inferred. |
| Yandex | The 19 `yandex.*` country hosts in Yandex's [published host/CSP list](https://yandex.ru/blog/gamesfordevelopers/content-security-policy-i-novye-pravila-dostupa-k-khostam), including `.ru`, `.com`, `.by`, `.kz`, `.com.tr`, `.ua`, `.uz` and the other exact entries. This preserves known country hosts; it does not assert every endpoint still provides search. |
| Mojeek | `.com`, `.co.uk`, `.de`, `.fr`, all named in the provider's [regional search explanation](https://blog.mojeek.com/2017/10/shop-on-mojeek-ui-updates-and-more.html). |
| Qwant | `.com` plus `.fr`, `.ch`, `.de`, `.re`, `.bzh`, `.corsica`, `.eus`, `.net`. Direct HTTPS requests to `www` country hosts returned redirects to `www.qwant.com`, with corresponding language/region options. Examples: [French](https://www.qwant.fr/), [Swiss](https://www.qwant.ch/), [German](https://www.qwant.de/). The `.net` domain is identified by Qwant’s [current terms and legal contact information](https://about.qwant.com/legal/qwant-search/), although its `www` endpoint was unavailable. Aliases retain the preexisting `q` default; redirects need not preserve every input parameter. |
| Yahoo | `search.yahoo.com` and subdomains, plus `search.yahoo.co.jp` ([Japanese provider](https://search.yahoo.co.jp/)). Exact country aliases `.co.uk`, `.de`, `.fr`, `.it`, `.ca`, `.com.au`, `.co.in`, `.com.hk`, `.com.tw`, `.co.nz` returned HTTPS redirects to regional `*.search.yahoo.com` hosts. Examples: [UK](https://search.yahoo.co.uk/), [Germany](https://search.yahoo.de/), [Australia](https://search.yahoo.com.au/). |
| Baidu / Sogou | [baidu.com](https://www.baidu.com/) and [sogou.com](https://www.sogou.com/), respectively; do not infer other TLDs from the old patterns. |
| Naver / Seznam / Lycos | `search.naver.com` ([Naver's documented URL](https://searchadvisor.naver.com/guide/seo-advanced-url)), [search.seznam.cz](https://search.seznam.cz/), and `search.lycos.com` under [Lycos's existing domain](https://www.lycos.com/). Search-host scope is retained. |
| Other providers | Existing full domains from the enum, with boundary checks and no parameter-name changes. |

The alias redirects are observed compatibility evidence, not an exhaustive domain
ownership inventory. Some legacy-shaped aliases could not be verified (for
example `www.qwant.info` and `search.yahoo.com.br` refused/timed out); they are not
in the explicit list. No confirmed functioning search domain was deliberately
removed. Future additions need an actual provider URL, evidence linking the domain
to the provider, expected cleaned output, and positive plus misleading-host
regressions. Do not infer ownership from a matching brand label, DNS success, a
public suffix, or all possible country-code combinations. These local defaults
remain overridable by the user.

### Remaining proposals

General scheme validation and shared-prose extraction remain separate from raw URL
transformation. Null input is treated as empty to support editor/extra handling.

## Verification examples

P-003 acceptance examples:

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

- Define supported input schemes and malformed URL/shared-prose handling beyond the
  null-as-empty guard. Keep general text extraction separate from URL transformation.
- Investigate Android intent resolution before changing registration; explicit router
  tests do not settle the historical browser-filter hypothesis.
