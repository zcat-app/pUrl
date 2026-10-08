# Improvement planning

This is a candidate list, not an implementation queue or release commitment.
Select a bounded problem, recheck its evidence, and use the
[ticket template](../process/ticket-template.md) with the
[workflow](../process/workflow.md). Selected work is listed below.

## Selected work

- [P-023: Adopt the tested form repair in production](tickets/P-023-production-form-repair.md).
- [P-022: Enforce referrer limits before followed HTTP requests](tickets/P-022-redirect-referrer.md).
- [P-021: Compare pURL feature preservation and repair costs](tickets/P-021-purl-fit.md).
- [P-020: Measure Gecko cookie and controller-loss gates](tickets/P-020-gecko-gates.md).
- [P-019: Measure CDP shutdown and cookie policy feasibility](tickets/P-019-cdp-gates.md).
- [P-018: Compare embedded viewer mechanisms](tickets/P-018-viewer-lab.md).
- [P-017: Measure redirect handoff compatibility](tickets/P-017-handoff-compatibility.md).
- [P-016: Own and cancel viewer requests and response streams](tickets/P-016-request-ownership.md).
- [P-015: Validate a shared navigation lifecycle and redirect response handoff](tickets/P-015-navigation-foundation.md).
- [P-014: Preserve site-issued cookies for same-origin page redirects](tickets/P-014-session-cookies.md).
- [P-013: Render responses without an HTTP reason phrase](tickets/P-013-response-reason.md).
- [P-012: Keep redirected viewer cookies within the destination's scope](tickets/P-012-redirect-cookie-scope.md).
- [P-011: Match known-site cleaning defaults against actual HTTP(S) hosts](tickets/P-011-known-site-hosts.md).
- [P-010: Opt into host GPU rendering](tickets/P-010-emulator-gpu.md).
- [P-009: Offer an informed JavaScript choice in Tor viewers](tickets/P-009-tor-javascript-choice.md).
- [P-008: Preserve the address book when storage cannot be opened or written](tickets/P-008-preserve-address-book.md).
- [P-007: Measure Tor traffic coverage and network-enabled native readiness](tickets/P-007-tor-traffic-coverage.md).
- [P-006: Keep Tor startup responsive and fail closed until verified ready](tickets/P-006-tor-startup.md).
- [P-005: Refresh the supported build and dependency baseline](tickets/P-005-upgrade-dependencies.md).
- [P-004: Bound local emulator test resource use](tickets/P-004-local-test-resources.md).
- [P-003: Preserve URL components and manual parameter choices](tickets/P-003-cleaning-consistency.md).
- [P-002: Stop automatic logging of sensitive network data](tickets/P-002-private-network-logging.md).
- [P-001: Honor JavaScript-off in the viewer](tickets/P-001-honor-javascript-off.md).

## Candidate order

| Order | Candidate work | Next useful evidence / dependency | Design |
| --- | --- | --- | --- |
| 1 | Enforce viewer settings and reduce production logging | Reproduce script execution with JavaScript off; inspect release capture behavior | [Browsing](../design/browsing.md) |
| 2 | Cleaner/editor regressions and shared rebuild behavior | Preserve a failing example; settle fragment and selection semantics | [Cleaning](../design/cleaning.md) |
| 3 | Tor ownership, readiness, endpoint discovery, recovery | Device reproduction and traffic observations; keep native restart hypothesis separate | [Browsing](../design/browsing.md) |
| 4 | HTTP adapter and request debugger repairs | Local-server cases and concurrent request/session scenarios | [Browsing](../design/browsing.md) |
| 5 | Data preservation, bookmark edits, archive handling | Upgrade fixture; rename/collision and archive policy decisions | [Data and archives](../design/data-and-archives.md) |
| 6 | Layouts, accessibility, input boundaries, compatibility | Inspect devices and exported entry points; select one bounded change | [Usability](../design/usability.md), [cleaning](../design/cleaning.md) |

This ordering reflects the 2026-10-01 review and can change with reproduced severity
or dependencies. Privacy fixes need their own regression checks; the cleaner work
is not a prerequisite for every other test. Schema-changing features depend on a
tested migration path. Viewer changes need integration checks across the affected
transport, settings, and debugger behavior.

## Investigations and future product choices

- Deep-link resolution: reproduce on supported Android versions before choosing a
  manifest change. Historical browser-registration explanations are unverified.
- Alternative WebView transport: compare routing coverage and inspection capability
  before selecting a replacement.
- Script-owned capture with page scripts blocked: keep the WebView engine on but add a
  nonce-only `Content-Security-Policy` to adapter responses so only pURL's capture
  script runs, restoring body inspection without native form forwarding (user idea,
  2026-10-04). Unselected: "scripts off" would then rely on CSP covering every
  response, `<noscript>` fallbacks would stop rendering, and it would need its own
  SPEC amendment. Compare against P-026 native forwarding before selecting.
- Search comparison: define providers, query disclosure, ranking/provenance, and the
  external-service trust boundary. Do not assume a pURL backend or shared API secret.
- Fingerprint resistance: establish a measurable threat model and research scope;
  it is not a property established by Tor routing alone.
- Smaller features: cleaning explanations/undo, per-site keep rules, alternative
  cleaning modes, request-domain summaries, and explicit
  redirect inspection remain unselected ideas.
- Distribution: license, release automation, signing setup, Obtainium/F-Droid
  support, and store assets are separate decisions, not part of this foundation.

## Tickets

Create selected tickets as `docs/plan/tickets/P-NNN-short-name.md`, using the next
unused number. Create the directory with the first ticket. Keep analysis inside a
single ticket; link a shared design note when several tickets implement one design.
Use `blocked_by` for actual dependencies. Avoid a second manually maintained status
board; each ticket owns its status, and Git records its history.

- [P-024: Preserve HTTP methods and response metadata](tickets/P-024-http-conversion.md).

- [P-025: Deliver supported redirects under their destination identity](tickets/P-025-redirect-identity.md).

- [P-026: Correlate and consume captured viewer request bodies](tickets/P-026-body-capture.md).

- [P-027: Send ISO-2022-JP form control characters as the browser does](tickets/P-027-legacy-control-chars.md).

- [P-028: Contain native browser traffic in scripts-on Tor viewers](tickets/P-028-tor-containment.md).

- [P-029: Make the request debugger target, release and cancel paused requests deterministically](tickets/P-029-request-debugger.md).

- [P-030: Establish archive capability and the import/export repair plan](tickets/P-030-archive-safety.md).

- [P-031: Own archive transfers across worker, picker and viewer lifetimes](tickets/P-031-archive-transfers.md).

- [P-032: Measure archive network refusal and hyperlink provenance](tickets/P-032-archive-policy-probes.md).

- [P-033: Identify actual accessible activation in archive probes](tickets/P-033-archive-accessible-activation.md).

- [P-034: Test bounded archive link extraction and native selection](tickets/P-034-archive-links-feasibility.md).

- [P-035: Open saved-page links online only after explicit confirmation](tickets/P-035-archive-online-links.md).

- [P-036: Measure minimum-API and native page-size compatibility](tickets/P-036-device-compatibility.md), completed locally with fresh Astra/high approval; failures and unavailable cells remain explicit.

- [P-037: Save bookmark edits atomically and use visible drafts](tickets/P-037-bookmark-editing.md).

- [P-038: Cleaner accessibility and layout](tickets/P-038-cleaning-accessibility.md) — complete locally; independently approved.

- [P-039: Bounded create-only bookmark transfer](tickets/P-039-bookmark-transfer.md) — complete locally; independently approved.

- [P-040: Cleaning explanations and bounded Undo](tickets/P-040-cleaning-explanations-undo.md) — complete locally; approved amendment implemented and independently approved.

- [P-045: Native hostname admission before hidden-network forwarding](tickets/P-045-hidden-route-feasibility.md).

- [P-046: Embedded I2P feasibility](tickets/P-046-embedded-i2p-feasibility.md).

- [P-047: Local archive scanner feasibility](tickets/P-047-local-archive-scanning-feasibility.md).

- [P-048: Selected saved-post content and owned private library](tickets/P-048-selected-post-and-library.md).

- [P-049: Public v3 onion routing and archive route ownership](tickets/P-049-public-onion-routing.md).
