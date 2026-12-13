package crypto.crab.app.purl.i2p;

import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ViewerChecklist;

/** Pure engine/retirement projection. Full viewer Ready is derived separately from its exact renderer lease. */
public final class I2pVisitDisplay {
    public enum State { UNSTARTED, CONNECTING, PREPARING_VIEWER, STOPPING, BLOCKED, OFF }
    enum Phase { NONE, UNKNOWN, PRIVATE_WORKER, ROUTER_STATE, NAMING, BOOTSTRAP, CACHED_PEERS, PEERS, CLIENT, TUNNELS, VIEWER }
    static Phase phase(I2pGenerationOwner.Snapshot observed, String stage) {
        if (observed == null || observed.retirement != I2pGenerationOwner.Retirement.ACTIVE || observed.cause != null)
            return Phase.NONE;
        if (stage == null) return Phase.UNKNOWN;
        if (stage.matches("https-status-[0-9]{3}")) return Phase.BOOTSTRAP;
        return switch (stage) {
            case "private-worker-prepared", "receiving-terminal-record", "checking-terminal-identity",
                    "checking-terminal-flags", "mapping-terminal-record", "checking-terminal-header", "starting-router-worker" -> Phase.PRIVATE_WORKER;
            case "claiming-router-writer", "opening-router-state", "verifying-bootstrap-certificates",
                    "validating-router-state", "starting-router" -> Phase.ROUTER_STATE;
            case "reading-local-naming" -> Phase.NAMING;
            case "verifying-bootstrap", "https-fetch", "https-framing", "https-body", "https-eof",
                    "su3-magic", "su3-signature", "su3-metadata", "su3-verified", "signed-import", "signed-import-complete" -> Phase.BOOTSTRAP;
            case "using-cached-peers" -> Phase.CACHED_PEERS;
            case "peer-admission" -> Phase.PEERS;
            case "connecting-client" -> Phase.CLIENT;
            case "establishing-tunnels" -> Phase.TUNNELS;
            case "engine-route-ready" -> Phase.VIEWER;
            default -> Phase.UNKNOWN;
        };
    }
    // Router checks can recur and cached peers can bypass a download. Report
    // prerequisites proved by this observation, never a count of earlier phases.
    static int waitStep(I2pGenerationOwner.Snapshot snapshot, String stage) {
        return switch (phase(snapshot, stage)) {
            case NONE -> 0;
            case UNKNOWN -> R.string.i2p_phase_unknown;
            case PRIVATE_WORKER -> R.string.wait_i2p_worker;
            case ROUTER_STATE -> "starting-router".equals(stage) ? R.string.wait_i2p_start : R.string.i2p_phase_router_state;
            case NAMING -> R.string.i2p_phase_naming;
            case BOOTSTRAP -> R.string.wait_i2p_peers;
            case CACHED_PEERS -> R.string.wait_i2p_cached;
            case PEERS -> R.string.wait_i2p_check;
            case CLIENT -> R.string.wait_i2p_client;
            case TUNNELS -> R.string.wait_i2p_tunnels;
            case VIEWER -> R.string.wait_i2p_viewer;
        };
    }

    /** Observed progress for the check list: index of the current step, 6 when the engine route is ready, -1 when unknown/inactive. */
    static int step(I2pGenerationOwner.Snapshot observed, String stage) {
        return switch (phase(observed, stage)) {
            case PRIVATE_WORKER -> 0;
            case ROUTER_STATE -> 1;
            case NAMING -> 2;
            case BOOTSTRAP, CACHED_PEERS, PEERS -> 3;
            case CLIENT -> 4;
            case TUNNELS -> 5;
            case VIEWER -> 6;
            default -> -1;
        };
    }
    /**
     * Read-only restatement of an observed stop for the check list: the owner has withdrawn admission (a first-winner cause is
     * recorded). The worker and the native route are the two things the design lists separately, but the owner's snapshot carries
     * one joint retirement observation (its per-barrier flags are private and not observed here), so no row claims either one alone:
     * while retirement is incomplete BOTH are "not yet confirmed" (true of the joint proof), and once it is blocked a single failed
     * row states that the joint confirmation could not be obtained. Null when no stop is in progress.
     */
    static List<ViewerChecklist.Row> stopRows(I2pGenerationOwner.Snapshot observed) {
        if (observed == null || observed.cause == null || observed.retirement == I2pGenerationOwner.Retirement.COMPLETE) return null;
        return stopRows(observed.retirement == I2pGenerationOwner.Retirement.BLOCKED);
    }
    /** The rows for one observation, shared with host fixtures: no state of its own and no authority. */
    public static List<ViewerChecklist.Row> stopRows(boolean blocked) {
        final var admission = new ViewerChecklist.Row(ViewerChecklist.Mark.DONE, R.string.checklist_i2p_stop_admission);
        return blocked
                ? List.of(admission, new ViewerChecklist.Row(ViewerChecklist.Mark.FAILED, R.string.checklist_i2p_stop_blocked))
                : List.of(admission, new ViewerChecklist.Row(ViewerChecklist.Mark.PENDING, R.string.checklist_i2p_stop_worker),
                        new ViewerChecklist.Row(ViewerChecklist.Mark.PENDING, R.string.checklist_i2p_stop_native));
    }
    enum BootstrapRefusal { NONE, RATE_LIMITED, HTTP_REFUSED }
    private I2pVisitDisplay() { }
    /** A private deadline can retire before the main controller tick. Project
     * the positively observed ceiling without changing its first-winner cause,
     * routing authority or retirement proof. Specific wire reasons take priority.
     */
    static I2pGenerationDeadlines.Reason observedLimit(I2pGenerationOwner.Snapshot observed) {
        if (observed == null || observed.wireTerminal != null
                || (observed.cause != I2pGenerationOwner.Cause.DEADLINE
                    && observed.cause != I2pGenerationOwner.Cause.PROCESS_LOST)) return null;
        return switch (observed.deadlines.reason) {
            case STARTUP_LIMIT, SESSION_LIMIT -> observed.deadlines.reason;
            default -> null;
        };
    }
    static BootstrapRefusal bootstrapRefusal(I2pGenerationOwner.Snapshot observed, String stage) {
        if (observed == null || observed.cause != I2pGenerationOwner.Cause.PROCESS_LOST
                || observed.wireTerminal != null || stage == null || !stage.matches("https-status-[0-9]{3}")
                || stage.equals("https-status-200")) return BootstrapRefusal.NONE;
        return stage.equals("https-status-429") ? BootstrapRefusal.RATE_LIMITED : BootstrapRefusal.HTTP_REFUSED;
    }
    static State state(I2pGenerationOwner.Snapshot observed, String stage) {
        if (observed == null) return State.UNSTARTED;
        return switch (observed.retirement) {
            case COMPLETE -> State.OFF;
            case BLOCKED -> State.BLOCKED;
            case STOPPING -> State.STOPPING;
            case ACTIVE -> observed.cause != null ? State.STOPPING
                    : "engine-route-ready".equals(stage) ? State.PREPARING_VIEWER : State.CONNECTING;
        };
    }
}
