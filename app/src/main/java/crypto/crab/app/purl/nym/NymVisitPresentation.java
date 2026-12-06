package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ViewerNetworkDisplay.Stage;

/** Read-only presentation of the current controller, lease and preflight refusal. */
record NymVisitPresentation(Stage stage, int message) {
    static NymVisitPresentation from(NymVisitController.State state, NymVisitController.Failure failure,
                                     boolean eligibleUrl, boolean qualifiedRequester,
                                     boolean currentLease, int localRefusal, boolean viewerPending) {
        if (state == NymVisitController.State.RETIREMENT_UNPROVED)
            return new NymVisitPresentation(Stage.BLOCKED, R.string.nym_retirement_unproved);
        if (state == NymVisitController.State.STOPPING)
            return new NymVisitPresentation(Stage.RETIRING, R.string.nym_stopping);
        if (!eligibleUrl) return new NymVisitPresentation(Stage.BLOCKED, R.string.nym_destination_unavailable);
        if (!qualifiedRequester) return new NymVisitPresentation(Stage.BLOCKED, R.string.nym_requester_unavailable);
        if (localRefusal != 0) return new NymVisitPresentation(Stage.BLOCKED, localRefusal);
        if (state == null) return viewerPending
                ? new NymVisitPresentation(Stage.PREPARING, R.string.nym_preparing_viewer)
                : new NymVisitPresentation(Stage.NOT_STARTED, R.string.nym_not_started);
        if (state == NymVisitController.State.STARTING)
            return new NymVisitPresentation(Stage.CONNECTING, R.string.nym_starting);
        if (state == NymVisitController.State.WORKER_READY)
            return currentLease ? new NymVisitPresentation(Stage.READY, R.string.nym_ready)
                    : new NymVisitPresentation(Stage.PREPARING, R.string.nym_preparing);
        return switch (failure) {
            case NONE -> new NymVisitPresentation(Stage.OFF, R.string.nym_stopped);
            case ENTRY_UNAVAILABLE -> new NymVisitPresentation(Stage.BLOCKED, R.string.nym_entry_unavailable);
            case UNAVAILABLE -> new NymVisitPresentation(Stage.BLOCKED, R.string.nym_start_unavailable);
            case START_TIMEOUT -> new NymVisitPresentation(Stage.BLOCKED, R.string.nym_start_timeout);
            case LOAD_TIMEOUT -> new NymVisitPresentation(Stage.BLOCKED, R.string.nym_load_timeout);
            case ROUTE_LOST -> new NymVisitPresentation(Stage.BLOCKED, R.string.nym_route_lost);
        };
    }
}
