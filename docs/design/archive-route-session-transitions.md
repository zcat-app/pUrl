# Proposed archive session transitions

The local snapshot session owner is independent from any WebView or Activity.
No row restores network history. Local display reuses the exact retained snapshot
with fixed B4 settings; no router readiness is required for local reconstruction.

| State/event | Snapshot owner | Renderer/native lease | Online authority / recovery |
| --- | --- | --- | --- |
| Normal snapshot / same-route child | Local session owner retained, both readers leased | Parent renderer and compatible parent/child leases; each lease lasts to its renderer destruction | Current one-use confirmation permits one child fresh GET; Back keeps local snapshot |
| Different-route confirmation | Session remains owned; ordinary Direct/Tor preference frozen | Parent block/stop/destroy then release; only then child may acquire its route | One-use pending child may start only if still current; no request before compatible ready lease |
| Cancel after destruction | Session retained while archive remains open | Parent renderer absent; no child may acquire; any pending acquisition retired | Pending authority revoked; visible local rebuild/recovery only |
| Router/proxy acquisition/launch failure | Session retained | No child online; failed/quarantined proxy state not stolen | Pending authority retired; local recovery, error, new explicit confirmation required |
| Failed proxy clear | Session retained | Released request not treated as successful clear; coordinator quarantine preserved | Local recovery remains possible; no online action until healthy compatible route |
| Rotation before child launch | Same local session moves to recreated archive UI | Old parent renderer destroyed; its lease released afterward; delayed child callback invalid | New UI may rebuild locally; new child confirmation required |
| Rotation while child active | Session retained by local owner across parent recreation | Child renderer/lease remains authoritative; recreated parent must not acquire conflicting route | Parent native local screen only; await child's destruction/release before old online route acquisition |
| Parent becomes foreground while child still owns route | Session retained | Parent cannot replace native route; local screen without renderer allowed | No fresh request; user can close child or dismiss pending action |
| Child Back/closure | Session retained unless parent session already closed | Child block/stop/destroy then release; parent local rebuild thereafter | No fresh request/history restoration; links require new confirmation |
| Parent closure while child active | Session closing; readers drain | Parent pending child actions retired, any remaining parent renderer destroyed/released; already-started child remains independent ordinary viewer | No new parent request; delete owned staging after all snapshot readers release |
| Process death | No session restoration promised; abandoned owned stage reclaimed at next startup | All process-local owners gone | Visible import-again UI; no automatic render/visit/transfer |
