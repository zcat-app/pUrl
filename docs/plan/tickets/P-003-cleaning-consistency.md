---
id: P-003
title: Preserve URL components and manual parameter choices
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#c-1-local-processing", "../../SPEC.md#c-2-selection-policy", "../../SPEC.md#c-3-consistent-output"]
design_refs: ["../../design/cleaning.md"]
---

# P-003: Preserve URL components and manual parameter choices

## Problem and evidence

Baseline `ef16346` reparses and rebuilds URLs differently in the editor and clipboard
route. The editor keeps selected values in a set independent of the current parse:
empty selection reapplies defaults, equal duplicate occurrences collapse, and source
edits can retain old values. Rebuilding always inserts `?` and `=`, losing fragment
location and turning a flag into `flag=null`. The parser absorbs ordinary anchors
into query values. OpenLinkActivity's duplicate rebuild method is dead code; its
active ACTION_VIEW path forwards to the editor.

Before-fix JVM checks: `ParseURLUtilsTest` reproduced a query value containing
`#section` and a `?` inside an ordinary anchor being parsed as a server query.
All four before-fix device checks also failed: removing the last YouTube `v`
re-added it; reversed selection produced `?empty=&a=1&flag=null` (lost duplicate,
wrong order); editing `v=old` to `v=new` retained `old`; dropping `utm_source` also
dropped `#section`. Raw red results are retained in ignored local evidence.

## Approach and boundaries

Use one pure-Java parse/rebuild helper, retaining raw key/value encoding, occurrence
order, query/fragment location, and valueless versus empty values. Keep selection on
the current parsed occurrences, with defaults applied only for a new original URL
or explicit reset. Any change to the original input starts fresh defaults; selection
survives output updates and Activity recreation. Existing manual output edits remain.

User requested host-specific fragment exceptions rather than a universal `=`
heuristic. Preserve fragments verbatim by default. The initial `novinky.cz` exception
handles flat `#name=value&…` fragments on that HTTP(S) domain and its subdomains. The user's supplied article URL and independently
observed Seznam links establish the syntax; request IDs are synthetic in tests.
Ordinary anchors and route fragments remain opaque; see the design for exact rules.

Preserve current essential-parameter defaults and local-only processing. Host matching
for the existing broad FastCleanEnum rules, general malformed URL/prose extraction,
new cleaning modes, deep-link registration, and Tor/browser behavior are separate
work. Do not activate the dormant open-link fast-clean path.

## Acceptance

- [x] Dropping query parameters preserves ordinary anchors, including `?` or `=` in
  fragments on hosts without an explicit exception.
- [x] Selected occurrences preserve order, duplicates, raw escapes, flags, empty
  values, and additional `=` in values; no fragment value becomes a server query.
- [x] Existing essential video/search defaults remain, but manually dropping every
  parameter stays empty until original input changes or explicit reset.
- [x] Source edits use current values/defaults and refresh visible parameter rows;
  choices and edited output survive recreation.
- [x] Editor, clipboard, and the actual open-link-to-editor route agree for equivalent
  inputs/default selections, using shared rebuilding without network access.
- [x] Site-specific fragment behavior is documented and tested against the agreed
  example and host-boundary counterexamples.

## Verification

Required: meaningful JVM parser/rebuild tests; device editor selection, editing,
recreation and explicit clipboard/open-link route checks; debug assembly and lint.
Run the existing connected suite to check integration. General OS resolver behavior
and real destination visits are not needed and are not established by these checks.

Final checks on 2026-10-03 with JDK 21:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lint \
  :app:connectedDebugAndroidTest
```

- All checks passed: 13 meaningful JVM cases plus the template; 15 device tests
  (nine cleaning regressions plus the existing six tests); lint zero errors and
  285 warnings.
- Device: Android 16/API 36 x86_64 emulator, WebView 133.0.6943.137. No real
  destination is opened by the cleaning tests. Existing viewer tests use fixtures.
- JVM coverage includes anchors, raw escapes, flag/empty values, duplicates,
  default/manual selections, null input, combined query/fragment, the supplied
  Novinky shape with synthetic request ID, and host-boundary counterexamples.
- Device coverage includes visible keep/drop controls, empty selection, duplicate
  choices/order, edits and refreshed rows, recreation, explicit reset, manual output,
  combined query/fragment choices, and matching outputs through actual clipboard
  and open-link-to-editor routes on three representative fixtures.
- An initial clipboard test waited for an unreliable listener notification across
  focus changes. The final check starts with a distinct sentinel and polls actual
  clipboard contents after focus returns; the focused test and full suite passed.
- The original four JVM checks produced two failures before the fix; all four initial
  editor regressions failed on baseline. Tests expanded after introducing the shared
  rebuild API and the user-selected fragment rule. Raw red/green logs stay ignored.
- Changed Markdown paths and diff whitespace pass. The exact supplied request ID is
  absent from committed fixtures. Parser code uses no network APIs.
- These checks cover one device/API combination and explicit intents, not system
  default-browser registration. Existing essential-query host substring matching
  remains a known separate defect; fragment host matching is independently strict.

## Review and completion

Independent reviewer: `/root/p003_reviewer`, model `gpt-6-astra`, reasoning effort
`high`, `fork_turns: none`. Verdict: **APPROVE**, no blocking findings or missing
required checks. The reviewer inspected red/green reports, source, lifecycle and
compatibility behavior, and independently reran all 13 parser JVM regressions.
Generated DEX inspection confirmed `Set.of` is backported for minimum-API compatibility.

Reviewed base: `ef16346`. Reviewed diff SHA-256:
`507dcc0f5e205b62582d1aea2908a350fa3159a31140909c8cfc52054cafd8ba`.
Only this review/completion bookkeeping changed after approval.

Optional follow-up: add a dedicated JVM case for leading/trailing empty query tokens
such as `?&a=1&&`; preservation is implemented and documented but not specifically
covered by the current tests. Existing essential-query host matching remains the
separate follow-up described above.

Acceptance, required validation, documentation, and independent review passed.
Integrated locally on `main` in `P-003: Preserve URL components and manual parameter
choices`. No push or release is recorded.
