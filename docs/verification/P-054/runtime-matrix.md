Current final offline disposition, 2026-11-01: the20-Activity evidence map and
final three UI follow-ups are accepted within their recorded offline scope.
See [final UI follow-ups](../P-054-final-ui-followups.md) for native/host/manual
pairing, actual independent verdicts and qualified runner failures. Historical
NOT RUN tables below remain the original case inventory, not current blockers
or new claims of network coverage. C01 is deferred; see the
[local integration record](../P-054-local-integration.md) for completed integration.

# P-054 runtime plan and evidence pointers

Current boundary, 2026-10-31: the user authorized offline phone/emulator checks.
C01 is deferred and network testing remains excluded. The tables below are the
original required-case inventory, not assertions that every cell passed. Runtime
approval comes from the user, not from this document. Preserve existing data,
other projects' resource slots and all runner guards.

Actual scoped results are recorded in the
[ticket](../../plan/tickets/P-054-selectable-b-e-skins.md) and the machine-local
`.scratch/p054-device-verification/OFFLINE-COVERAGE-MAP.md`. These include API30/
API36 offline appearance and lifecycle checks, local snapshot/Library/transfer
flows, Nokia keyboard and selected manual TalkBack checks, and the later bounded
fix reviews. The latest completion run is
`.scratch/p054-offline-completion-20261031/`. Network-dependent route, live-delivery
and online archive-owner claims remain unverified by this offline work. Required
unrun cases must remain explicit before full acceptance and integration.

The user clarified that 320x480 at 200% is a stress case: readable and reachable
scrolling is acceptable; universal first-frame fit must not damage common layouts.

## Cells and appearance cases

Actual API30 and current Android, with the approved application minimum30 and
recorded SDK/ABI/page size/WebView facts. At least the affected lifecycle/routing
cases must pass on both cells; old API26 or static mock results do not count.

| Cases | Required observation |
| --- | --- |
| Fresh/upgrade/missing/invalid record | B Follow system; first E selection Midnight; unrelated preferences/data preserved |
| All B/E × System/Light/Dark | Correct actual template and mode; independent remembered values after switch/normal closure/restart |
| Durable write failures | Previous selection stays authoritative; localized failure; no success/policy change; original record and unrelated data preserved |
| Fixed modes + OS toggles | Fixed appearance stays fixed, no theme-induced lifecycle or action |
| Follow system + OS toggles | Existing owner stays safely pinned with visible deferral; new UI session follows current effective OS mode |
| Switch while stack exists | Saved choice visible, deferral explained; existing/new stack windows use original coherent presentation until normal final closure |
| Rotation/configuration gap | No false empty-stack activation; draft/selection/focus/session ownership follows original configuration policy |
| Process restoration | Persisted appearance restored; original feature restoration policy, no replay or restored pending authority |

## Real screen and feature coverage

| Flow | Cases and retained authority |
| --- | --- |
| Entry/navigation | B Clean landing, E typed task home, tabs/rail/task tiles, Back/Exit/About; Share/VIEW/selection-cut/edit and exact source provenance |
| Cleaning | Source/output editing, duplicate/query/fragment occurrences, real manual/rule/default explanations, independent Keep/Drop state/action, full bounded Undo/Reset, Copy/Save/Share/Open/Detail |
| Saved | Actual list/topics/search, add/edit/conflict/missing/storage errors, all metadata, copy/visit/delete; import/export preview/classification/selection/apply/cancel/real results |
| Ordinary per-visit opening | B global versus E next-visit scope is explicit; override does not change saved global default or another viewer; invalid destinations refuse before route/request |
| Special routes | Onion stays mandatory Tor with original confirmation; supported I2P keeps native Start/Load/naming/resource gates; no wrong-route/external/direct fallback |
| Viewer | Direct/Tor/I2P, exact route/readiness/blocked/loading/error/ready/completion, DNS/VPN and capture labels; actual scripts/forms consent; no hidden blocking reasons |
| Inspector | Request and Response information, actual queue, STEP/DROP/RUN/Reload, wait/expiry display, console, body/redirect feedback, no elapsed-time action |
| Archive | Import/capture/export/provider failure/cancel, script-independent bytes, Links; ordinary child Direct/Tor choice, mandatory special route, stale/cancel refusal, original renderer/reader/native barriers and exact-byte recovery |
| Library | Real quotas/cleanup/pending decisions, selection/ranges/order/remove, POST/RAW/final image fit/actual size, Keep/Delete/abandon; original no-backup/readers/workers/retirement |
| Live | Send and Receive setup, private code consent, exact server/route/bytes/kind/Not scanned confirmation, Tor readiness, offer Receive/Decline, progress/ACK/local receipt/errors/expiry/cancel, opaque warned save/delete |
| Settings/naming/help | All prior settings and failures, real trusted-name setup/add/replace/delete confirmation, guide/About/links; appearance creates no route/content/storage authority |

## Accessibility, adaptation and no-replay checks

Both modes of both skins:200% text, compact and wide, en/cs/es/ru, keyboard/IME,
focus restoration, actual named touch targets, meaningful selected/current states,
contrast and full privacy warnings. Check real scroll reachability and pinned
confirmation/decision actions rather than only screenshot viewports. Decorative
art must not mask content or accessibility text. Inspect meaningful announcement
behavior; host render success cannot establish installed accessibility speech.

Trace explicit choice AND automatic OS uiMode transitions while original work is
active: cleaning/bookmark drafts, archive reader/export/import, library pending
Keep/Delete, native raster/final pixels, Tor/I2P generations and consent, paused
requests/forms, live transfer/cancellation, parent-child transitions and blocked
retirement. No appearance action may simulate background loss, start/restart a
router, reroute an active viewer, replay data, repeat import/scan/derivation, drop
a pending decision, or release/refund readers/workers. Genuine background/Back/
Stop behavior and authentic retirement remain original-owner decisions.

Record source/artifact identity and actual result for each admitted case. Failed,
unavailable and unrun checks remain explicit. Final implementation review and
integration require completed evidence; a layout score is not runtime acceptance.

## Round4 presentation-specific checks — NOT RUN

These extend the existing acceptance plan; they grant no runtime permission.
The current source/host fixtures are unaccepted and must first pass their own
final checks and whole-batch design review.

| Case | Required real observation |
| --- | --- |
| Viewer header/dock/stage | All actual dock controls draw inside their ancestors/viewport; complete targets remain usable at compact200% and wide. No blank dock from clipped children, badge overlap or lost result/destination. Full warnings and recovery controls remain visibly scrollable and reachable. |
| Page versus state scene | Ready pages retain usable page space; blocked/recovery/I2P states use the available body without reserving a blank page or overlapping the dock. Opening/closing details does not recreate/replay a renderer or grant a route. |
| Host/address disclosure | The compact title and explicit disclosure retain the exact original full address. Disclosure alone sends nothing and preserves route, page state and focus/accessible state. |
| Kept-item Send entry | B's tile opens explicit selection; choosing the exact item performs original review, and Send remains a separate action. Empty, stale/refused and Raw-not-ready cases cannot auto-select/send or bypass admission. |
| E pre-start direction navigation | Available choices navigate the existing setup/review flows. Unavailable choices show the actual reason. No active transfer switches direction, pending decision disappears, or consent/start action occurs implicitly. |
| I2P presenter mapping | Actual original stage/time/limit and enabled-action facts drive visible states/reasons. Disabled Load cannot run; Start/Cancel/Stop/Check/Names and their scope remain reachable under the original ownership/background/retirement rules. |
| Consent composition | Real JS/forms/onion/name/archive/live decisions retain complete translated warnings, destination/scope and usable choices at200%; styling grants no consent or request authority. |
| Saved and Library states | Real populated data, grouped headers/type icons, overflow/direct actions, Limits disclosure and pending/empty/error states match both skins without altering record/content identity or decision ownership. |
