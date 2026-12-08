# Improvement planning

**2026-10-17 scanner decision:** P-047 remains deferred, with its work preserved on
`codex/p047-local-scanner-deferred` and in existing ignored evidence. It no longer
blocks P-048/P-051 under the approved optional-scanner policy in SPEC B-10/B-11/D-4.
Their remaining validation, raster/runtime, storage, routing, UI and review gates
remain open; neither topic is completed by this planning change.

This is a candidate list, not an implementation queue or release commitment.
Select a bounded problem, recheck its evidence, and use the
[ticket template](../process/ticket-template.md) with the
[workflow](../process/workflow.md). Selected work is listed below.

<!-- topic-board:start -->
## Topic status board

Generated from ticket statuses with `python3 scripts/update-topic-board.py`.
Edit the ticket status, then regenerate; do not edit these rows manually.
Completed means the ticket's recorded scope, including any stated limitations.
In progress includes review; Paused includes deferred work. These are topic
states, not an indication that an agent is currently running.

### New (1)

| Topic | Scope |
| --- | --- |
| [P-071](tickets/P-071-library-wormhole-recovery.md) | Recover Library after Wormhole failure and clarify its actions |

### In progress (1)

| Topic | Scope |
| --- | --- |
| [P-061](tickets/P-061-embedded-nym-phone-prototype.md) | Investigate an embedded Nym route for the pURL viewer on Android (in-review) |

### Paused (2)

| Topic | Scope |
| --- | --- |
| [P-047](tickets/P-047-local-archive-scanning-feasibility.md) | Establish a bounded local scanner and definition policy for private archives |
| [P-055](tickets/P-055-additional-c-d-skins.md) | Add Route first and Comic Ninja as later selectable skins |

### Completed (66)

| Topic | Scope |
| --- | --- |
| [P-001](tickets/P-001-honor-javascript-off.md) | Honor JavaScript-off in the viewer |
| [P-002](tickets/P-002-private-network-logging.md) | Stop automatic logging of sensitive network data |
| [P-003](tickets/P-003-cleaning-consistency.md) | Preserve URL components and manual parameter choices |
| [P-004](tickets/P-004-local-test-resources.md) | Bound local emulator test resource use |
| [P-005](tickets/P-005-upgrade-dependencies.md) | Refresh the supported build and dependency baseline |
| [P-006](tickets/P-006-tor-startup.md) | Keep Tor startup responsive and fail closed until verified ready |
| [P-007](tickets/P-007-tor-traffic-coverage.md) | Measure Tor traffic coverage and network-enabled native readiness |
| [P-008](tickets/P-008-preserve-address-book.md) | Preserve the address book when storage cannot be opened or written |
| [P-009](tickets/P-009-tor-javascript-choice.md) | Offer an informed JavaScript choice in Tor viewers |
| [P-010](tickets/P-010-emulator-gpu.md) | Opt into host GPU rendering without weakening local test limits |
| [P-011](tickets/P-011-known-site-hosts.md) | Match known-site cleaning defaults against actual HTTP(S) hosts |
| [P-012](tickets/P-012-redirect-cookie-scope.md) | Keep redirected viewer cookies within the destination's scope |
| [P-013](tickets/P-013-response-reason.md) | Render responses without an HTTP reason phrase |
| [P-014](tickets/P-014-session-cookies.md) | Preserve site-issued cookies for same-origin page redirects |
| [P-015](tickets/P-015-navigation-foundation.md) | Validate a shared navigation lifecycle and redirect response handoff |
| [P-016](tickets/P-016-request-ownership.md) | Own and cancel viewer requests and response streams |
| [P-017](tickets/P-017-handoff-compatibility.md) | Measure redirect handoff compatibility before production adoption |
| [P-018](tickets/P-018-viewer-lab.md) | Compare three embedded viewer inspection mechanisms |
| [P-019](tickets/P-019-cdp-gates.md) | Measure CDP shutdown and cookie policy feasibility |
| [P-020](tickets/P-020-gecko-gates.md) | Measure Gecko cookie and controller-loss gates |
| [P-021](tickets/P-021-purl-fit.md) | Compare pURL feature preservation and repair costs |
| [P-022](tickets/P-022-redirect-referrer.md) | Enforce referrer limits before followed HTTP requests |
| [P-023](tickets/P-023-production-form-repair.md) | Preserve named form fields without adding unnamed controls |
| [P-024](tickets/P-024-http-conversion.md) | Preserve HTTP methods and response metadata at the viewer boundary |
| [P-025](tickets/P-025-redirect-identity.md) | Deliver supported page redirects under their destination identity |
| [P-026](tickets/P-026-body-capture.md) | Correlate and consume captured viewer request bodies |
| [P-027](tickets/P-027-legacy-control-chars.md) | Send ISO-2022-JP form control characters as the browser does |
| [P-028](tickets/P-028-tor-containment.md) | Contain native browser traffic in scripts-on Tor viewers |
| [P-029](tickets/P-029-request-debugger.md) | Make the request debugger target, release and cancel paused requests deterministically |
| [P-030](tickets/P-030-archive-safety.md) | Establish native archive capability and the import/export repair plan |
| [P-031](tickets/P-031-archive-transfers.md) | Own archive transfers across worker, picker and viewer lifetimes |
| [P-032](tickets/P-032-archive-policy-probes.md) | Measure archive network refusal and hyperlink provenance |
| [P-033](tickets/P-033-archive-accessible-activation.md) | Identify actual accessible activation in archive probes |
| [P-034](tickets/P-034-archive-links-feasibility.md) | Test bounded archive link extraction and native selection |
| [P-035](tickets/P-035-archive-online-links.md) | Open saved-page links online only after explicit confirmation |
| [P-036](tickets/P-036-device-compatibility.md) | Measure minimum-API and native page-size compatibility |
| [P-037](tickets/P-037-bookmark-editing.md) | Save bookmark edits atomically and use visible drafts |
| [P-038](tickets/P-038-cleaning-accessibility.md) | Make cleaning-editor controls identifiable and reachable |
| [P-039](tickets/P-039-bookmark-transfer.md) | Bounded create-only bookmark transfer |
| [P-040](tickets/P-040-cleaning-explanations-undo.md) | Explain cleaning choices and restore bounded editor states |
| [P-041](tickets/P-041-tor-privacy-measurements.md) | Measure bounded native Tor traffic and remaining privacy observation limits |
| [P-042](tickets/P-042-signed-github-releases.md) | Prepare signed and independently verifiable pURL releases from the Android monorepo |
| [P-043](tickets/P-043-git-history-publication.md) | Publish only selected Android projects with preserved and audited history |
| [P-044](tickets/P-044-performance-design.md) | Measure responsiveness and critique reachable screen design |
| [P-045](tickets/P-045-hidden-route-feasibility.md) | Test native hostname admission before hidden-network forwarding |
| [P-046](tickets/P-046-embedded-i2p-feasibility.md) | Prove an owned Java I2P router behind the viewer policy broker |
| [P-048](tickets/P-048-selected-post-and-library.md) | Explicit saved-post selection and an owned no-backup content library |
| [P-049](tickets/P-049-public-onion-routing.md) | Public v3 onion visits through embedded Tor with fixed destination admission |
| [P-050](tickets/P-050-screen-capture-protection.md) | Optional Android screen-capture protection across pURL windows |
| [P-051](tickets/P-051-live-transfer-feasibility.md) | Integrate bounded Magic Wormhole live Send/Receive |
| [P-052](tickets/P-052-viewer-network-display.md) | Show truthful viewer route, passive network checks and page state |
| [P-053](tickets/P-053-i2p-follow-ups.md) | Complete I2P debugger, archives, destination labels, DNS and compatibility |
| [P-054](tickets/P-054-selectable-b-e-skins.md) | Ship Clear cards by default and a selectable Zorro skin with per-skin appearance |
| [P-056](tickets/P-056-default-browser.md) | Allow pURL as the default browser with editor-first entry and external handoff |
| [P-057](tickets/P-057-mobile-copy.md) | Make all app text short and clear |
| [P-058](tickets/P-058-trusted-names-reading-gate.md) | Fix the trusted-name reading gate presentation race |
| [P-059](tickets/P-059-i2p-initial-viewport.md) | Fix I2P compact causes and contextual action labels |
| [P-063](tickets/P-063-nym-viewer-integration.md) | Integrate Nym as an independent clearnet viewer route |
| [P-064](tickets/P-064-native-network-dependency-upgrade.md) | Update the Android Nym and Tor native dependencies |
| [P-065](tickets/P-065-settings-approved-sections.md) | Implement the approved themed Settings sections |
| [P-066](tickets/P-066-home-visit-routes.md) | Show address-dependent Visit routes on Home |
| [P-067](tickets/P-067-cleaning-composition.md) | Bring the approved Cleaning composition onto current main |
| [P-068](tickets/P-068-saved-links.md) | Bring the approved Saved links screens onto current main |
| [P-069](tickets/P-069-visit-info-i2p-sheets.md) | Port Visit, Info and the revised I2P sheets |
| [P-070](tickets/P-070-library-transfer-warnings.md) | Library and live transfer warning cards and details |
| [P-078](tickets/P-078-capability-based-admission.md) | Replace hard-coded Nym and MHT capture allowlists with runtime capability checks |

<!-- topic-board:end -->

### Preserved branch work

`codex/p047-local-scanner-deferred` preserves the existing scanner investigation:
integrated diagnostic sources, the current P-047 ticket, compatibility research and
options review. Ignored sources, prerequisite builds and runtime evidence remain
in their original scratch paths. P-047 is deferred; this branch is not a completed
scanner or a dependency of P-048/P-051.

`purl/P-010-emulator-gpu` retains unfinished historical work and four local
changes in `.scratch/worktrees/p010-canonical/pUrl/`. Its reconciliation is
pending; the completed P-010 ticket describes the scope recorded on main and
must not be used as proof that this separate worktree is integrated.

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

## Ticket ownership

Create selected tickets as `docs/plan/tickets/P-NNN-short-name.md`, using the next
unused number and the [ticket template](../process/ticket-template.md). Keep
analysis and authoritative status inside the ticket; use `blocked_by` for actual
dependencies. Regenerate the board above after changing ticket status or adding
a topic. Git records the history.
