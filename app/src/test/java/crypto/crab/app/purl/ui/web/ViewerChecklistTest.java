package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.ui.web.ViewerChecklist.Mark.*;
import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;

/** The check list only restates existing observations and never reports an unreached step as done. */
public final class ViewerChecklistTest {
    private static List<ViewerChecklist.Mark> marks(List<ViewerChecklist.Row> rows) {
        return rows.stream().map(ViewerChecklist.Row::mark).toList();
    }

    @Test public void failedEngineMarksLaterRoutesNotReached() {
        final var rows = ViewerChecklist.tor(TorController.State.FAILED, false, false, false, ViewerPageState.Outcome.NOT_LOADED);
        assertEquals(List.of(FAILED, NONE, NONE, NONE), marks(rows));
        assertEquals(R.string.checklist_tor_service_failed, rows.get(0).label());
    }

    @Test public void startingEngineIsPendingNotDone() {
        final var rows = ViewerChecklist.tor(TorController.State.STARTING, false, false, false, ViewerPageState.Outcome.NOT_LOADED);
        assertEquals(List.of(PENDING, PENDING, NONE, NONE), marks(rows));
    }

    @Test public void readyRouteIsDoneOnlyWithVerifiedTransportAndMatchingLease() {
        assertEquals(List.of(DONE, DONE, DONE, DONE), marks(ViewerChecklist.tor(TorController.State.READY, true, true, false, ViewerPageState.Outcome.LOADED)));
        // Engine ready but this viewer's lease is not current: the route row stays pending, never done.
        assertEquals(List.of(DONE, DONE, PENDING, NONE), marks(ViewerChecklist.tor(TorController.State.READY, true, false, false, ViewerPageState.Outcome.NOT_LOADED)));
        assertEquals(List.of(DONE, PENDING, NONE, NONE), marks(ViewerChecklist.tor(TorController.State.READY, false, false, false, ViewerPageState.Outcome.NOT_LOADED)));
    }

    @Test public void observedRouteFailureShowsAsFailedAndPageOutcomesMap() {
        assertEquals(FAILED, ViewerChecklist.tor(TorController.State.READY, true, false, true, ViewerPageState.Outcome.NOT_LOADED).get(2).mark());
        assertEquals(PENDING, ViewerChecklist.tor(TorController.State.READY, true, true, false, ViewerPageState.Outcome.LOADING).get(3).mark());
        assertEquals(FAILED, ViewerChecklist.tor(TorController.State.READY, true, true, false, ViewerPageState.Outcome.FAILED).get(3).mark());
        assertEquals(NONE, ViewerChecklist.tor(TorController.State.READY, true, true, false, null).get(3).mark());
    }

    @Test public void i2pStepsAreOrderedAndUnknownDrawsNothing() {
        assertNull(ViewerChecklist.i2p(-1));
        assertEquals(List.of(PENDING, NONE, NONE, NONE, NONE, NONE), marks(ViewerChecklist.i2p(0)));
        assertEquals(List.of(DONE, DONE, DONE, DONE, DONE, PENDING), marks(ViewerChecklist.i2p(5)));
        assertEquals(List.of(DONE, DONE, DONE, DONE, DONE, DONE), marks(ViewerChecklist.i2p(6)));
    }
}
