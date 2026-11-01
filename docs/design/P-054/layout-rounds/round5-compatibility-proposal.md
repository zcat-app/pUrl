> **Correction (round 6, 2026-10-23).** Item B.3 below ("No viewer command changes scripts after load") rested on a wrong premise and the
> human question built on it was withdrawn by the root. The original text is kept unchanged as historical evidence. See
> [round6-compatibility-correction.md](round6-compatibility-correction.md). Items B.1 (one overflow) and B.2 (neutral wording + Import again) were later approved by the human; see the correction record.

# P-054 round 5 compatibility proposal (for the human; no decision taken here)

Scope: the template items my first round-5 handoff called possibly incompatible. I investigated existing, ordinary
observation only (source reading, no runtime, no authority change). Result: most are **supported and now implemented**; three
items need a human choice.

## A. Supported by existing observation — implemented (no decision needed)

| Template feature | Existing observable facts (source) | Presentation implemented |
| --- | --- | --- |
| B "Why it is blocked" checklist (Tor viewer) | `WebActivity.updateNetworkDisplay` already reads: `TorController.snapshot().state` (`STARTING/READY/FAILED`), `requireReadyRoute().isCurrent()` (verified transport), the renderer lease/identity match (`matchingLease`), the route-failure expression (`displayedRouteFailure`/`nativeFormsFailure`/`!entryAdmitted`/`staleLease`) and `displayedPage.outcome()` | `ViewerChecklist.tor(...)` (pure) -> "Route checks" rows: Tor service, verified transport, this viewer's route, page. A step that was never reached is shown as *not reached*, never as done |
| E/B I2P "Connecting: Establishing tunnels" step list | `I2pVisitDisplay.phase(snapshot, preparation.observedStage)` already classifies the worker stage into worker / router state / naming / bootstrap / cached peers / peers / client / tunnels / viewer-ready | `I2pVisitDisplay.step` + `ViewerChecklist.i2p`: six rows (worker, router state, trusted names, bootstrap and peers, client, tunnels); unknown/inactive draws no list |
| B "Network details" card | existing task-bar Details command (`viewer_network_details_toggle`) | card row in the blocked/connecting panel that performs that same click |
| B tonal icon pills, Saved tonal type chips, E mascot/dashed Load/joined Send–Receive, B Visit check | presentation only | implemented |

Wording differences that follow from honest facts: the template's "Tor service started ✓ / transport did not become ready ✗" cannot be
produced because a Tor timeout is `State.FAILED` (no separate "started" fact exists), so the first row reads "Tor service not ready" and the next two
read "not checked". Bootstrap/cached-peers/peer-admission are one row because the stage strings do not separate "bootstrap verified" from the peer phases.

## B. Genuine choices (not decided; please pick)

1. **Saved cards: one overflow (⋮) only, as in both templates, versus today's overflow + direct Delete.**
   Overflow Delete already forwards to the same confirmed delete. Removing the direct button matches the template but loses the one-tap shortcut and needs six
   `address_remove` references in androidTest (not run) to be rewritten. *Option A (current)*: keep both. *Option B*: remove the direct button.
2. **Archive recovery "Online visit cancelled" heading and "Import again".** `archiveSuspended` is set when any non-matching-route child is opened; nothing records
   *cancelled*. *Option A*: neutral heading from existing text only (current). *Option B*: add a controller-observed "cancelled" fact (an authority/state change that needs approval).
   "Import again" is the existing `open_archive` command in the page pane; option to also surface it inside the recovery panel (same command).
3. **B "JavaScript off ›" as an actionable control.** No viewer command changes scripts after load (only the Tor consent dialog). *Option A (current)*: pill with code icon, no chevron
   (no false affordance). *Option B*: add a new script-toggle command (new behaviour; spec question).

No feature was removed to fit a design; no controller, route, lease, storage or consent authority changed.
