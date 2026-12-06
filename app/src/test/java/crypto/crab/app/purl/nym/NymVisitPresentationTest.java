package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ViewerNetworkDisplay.Stage;

import org.junit.Test;

import static crypto.crab.app.purl.nym.NymVisitController.Failure.*;
import static crypto.crab.app.purl.nym.NymVisitController.State.*;
import static org.junit.Assert.assertEquals;

public class NymVisitPresentationTest {
    @Test public void preparingViewerAndConnectingToNymAreDistinctPhases() {
        assertEquals(new NymVisitPresentation(Stage.PREPARING, R.string.nym_preparing_viewer),
                NymVisitPresentation.from(null, NONE, true, true, false, 0, true));
        assertEquals(new NymVisitPresentation(Stage.NOT_STARTED, R.string.nym_not_started),
                NymVisitPresentation.from(null, NONE, true, true, false, 0, false));
        assertEquals(new NymVisitPresentation(Stage.CONNECTING, R.string.nym_starting),
                NymVisitPresentation.from(STARTING, NONE, true, true, false, 0, false));
        assertEquals(new NymVisitPresentation(Stage.BLOCKED, R.string.viewer_provider_start_failed),
                NymVisitPresentation.from(null, NONE, true, true, false, R.string.viewer_provider_start_failed, false));
    }

    @Test public void retirementTakesPriorityOverFailureAndPreflightRefusal() {
        assertEquals(new NymVisitPresentation(Stage.RETIRING, R.string.nym_stopping),
                NymVisitPresentation.from(STOPPING, LOAD_TIMEOUT, false, false, true, R.string.nym_start_unavailable, false));
        assertEquals(new NymVisitPresentation(Stage.BLOCKED, R.string.nym_retirement_unproved),
                NymVisitPresentation.from(RETIREMENT_UNPROVED, ROUTE_LOST, true, true, false, R.string.nym_start_unavailable, false));
    }

    @Test public void completedRetirementPreservesTheReasonForFailure() {
        assertStopped(UNAVAILABLE, Stage.BLOCKED, R.string.nym_start_unavailable);
        assertStopped(START_TIMEOUT, Stage.BLOCKED, R.string.nym_start_timeout);
        assertStopped(LOAD_TIMEOUT, Stage.BLOCKED, R.string.nym_load_timeout);
        assertStopped(ROUTE_LOST, Stage.BLOCKED, R.string.nym_route_lost);
        assertStopped(NONE, Stage.OFF, R.string.nym_stopped);
    }

    @Test public void readyRequiresAnEligibleDestinationQualifiedRequesterAndCurrentLease() {
        assertEquals(new NymVisitPresentation(Stage.BLOCKED, R.string.nym_requester_unavailable),
                NymVisitPresentation.from(WORKER_READY, NONE, true, false, true, 0, false));
        assertEquals(new NymVisitPresentation(Stage.BLOCKED, R.string.nym_destination_unavailable),
                NymVisitPresentation.from(WORKER_READY, NONE, false, true, true, 0, false));
        assertEquals(new NymVisitPresentation(Stage.PREPARING, R.string.nym_preparing),
                NymVisitPresentation.from(WORKER_READY, NONE, true, true, false, 0, false));
        assertEquals(new NymVisitPresentation(Stage.READY, R.string.nym_ready),
                NymVisitPresentation.from(WORKER_READY, NONE, true, true, true, 0, false));
    }

    private static void assertStopped(NymVisitController.Failure failure, Stage stage, int message) {
        assertEquals(new NymVisitPresentation(stage, message),
                NymVisitPresentation.from(STOPPED, failure, true, true, false, 0, false));
    }
}
