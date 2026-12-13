package crypto.crab.app.purl.ui.web;

import org.junit.Test;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController.State;
import static org.junit.Assert.*;

public class ViewerPageWaitTest {
    private static final String A = "https://example.i2p/path?private=value";
    private static final String B = "https://other.i2p/";
    private final ViewerPageState page = new ViewerPageState();
    private final RedirectCookieNoticeState notices = new RedirectCookieNoticeState();

    @Test public void progressReflectsOnlyTheObservedRouteOrPageStage() {
        for (int step : new int[]{0, R.string.wait_tor_start, R.string.nym_starting}) {
            assertEquals(VisitProgressPanel.Stage.STARTING, ViewerWait.stage(step, false));
        }
        for (int step : new int[]{R.string.wait_i2p_peers, R.string.wait_i2p_cached,
                R.string.wait_i2p_check, R.string.wait_tor_check}) {
            assertEquals(VisitProgressPanel.Stage.CONNECTING, ViewerWait.stage(step, false));
        }
        assertEquals(VisitProgressPanel.Stage.CLIENT, ViewerWait.stage(R.string.wait_i2p_client, false));
        assertEquals(VisitProgressPanel.Stage.TUNNELS, ViewerWait.stage(R.string.wait_i2p_tunnels, false));
        for (int step : new int[]{R.string.wait_i2p_viewer, R.string.wait_tor_viewer, R.string.wait_nym_viewer}) {
            assertEquals(VisitProgressPanel.Stage.VIEWER, ViewerWait.stage(step, false));
            assertEquals(VisitProgressPanel.Stage.PAGE, ViewerWait.stage(step, true));
        }
    }

    @Test public void torStepRequiresCurrentObservations() {
        assertEquals(0, ViewerWait.torStep(null, true));
        assertEquals(0, ViewerWait.torStep(State.FAILED, true));
        assertEquals(R.string.wait_tor_start, ViewerWait.torStep(State.STARTING, true));
        assertEquals(R.string.wait_tor_check, ViewerWait.torStep(State.READY, false));
        assertEquals(R.string.wait_tor_viewer, ViewerWait.torStep(State.READY, true));
    }

    @Test public void elapsedLabelsChangeAtBoundariesWithoutEstimatingCompletion() {
        for (boolean loading : new boolean[]{true, false}) {
            final long[] boundaries = loading ? new long[]{5000, 15000, 25000, 30000, 60000}
                    : new long[]{5000, 15000, 30000, 60000};
            assertEquals(0, ViewerWait.phase(loading, 0));
            for (int i = 0; i < boundaries.length; i++) {
                assertEquals(i, ViewerWait.phase(loading, boundaries[i] - 1));
                assertEquals(i + 1, ViewerWait.phase(loading, boundaries[i]));
            }
            assertEquals(boundaries.length, ViewerWait.phase(loading, 120000));
        }
        assertEquals("00:00", ViewerWait.clock(0));
        assertEquals("00:59", ViewerWait.clock(59999));
        assertEquals("01:00", ViewerWait.clock(60000));
        assertEquals("02:01", ViewerWait.clock(121999));
    }

    @Test public void elapsedContinuesPastSlowNoticeUntilReplacedOrPaused() {
        page.prepare();
        assertEquals(-1, page.observedWait(900));
        assertEquals(0, page.elapsedWait(1000, true));
        page.prepareRedirect();
        assertEquals(60000, page.observedWait(61000));
        assertEquals(60000, page.elapsedWait(61000, true));
        page.prepare();
        assertEquals(-1, page.observedWait(61500));
        assertEquals(0, page.elapsedWait(62000, true));
        assertEquals(-1, page.elapsedWait(65000, false));
        assertEquals(0, page.elapsedWait(75000, true));
        page.cancel();
        assertEquals(-1, page.elapsedWait(76000, true));
    }

    @Test public void replacementAt24SecondsGetsItsOwnWaitEvenForSameAddress() {
        page.prepare();
        assertEquals(25000, page.remainingWait(0, true));
        final var old = notices.requestStarted(A, true, false);
        page.request(old, A);
        assertEquals(1000, page.remainingWait(24000, true));
        page.prepare();
        assertEquals(25000, page.remainingWait(24000, true));
        page.request(notices.requestStarted(A, true, false), A);
        page.fail(old, 42);
        assertEquals(24000, page.remainingWait(25000, true));
        assertEquals(1, page.remainingWait(48999, true));
        assertEquals(0, page.remainingWait(49000, true));
    }

    @Test public void retainedAndBrowserRedirectsKeepWaitButRendererPostStartsNewWait() {
        final var first = notices.requestStarted(A, true, false);
        page.request(first, A);
        assertEquals(25000, page.remainingWait(0, true));
        assertTrue(page.retainedResponse(first, B, 200));
        assertEquals("other.i2p", page.displayHost());
        assertEquals(1000, page.remainingWait(24000, true));
        page.prepareRedirect();
        page.request(notices.requestStarted(A, true, true), A);
        assertEquals(0, page.remainingWait(25000, true));
        page.request(notices.requestStarted(A, true, false), A, "POST");
        assertEquals(25000, page.remainingWait(25500, true));
    }

    @Test public void holdsAndTerminalEventsCannotReportASlowSite() {
        final var token = notices.requestStarted(A, true, false);
        page.request(token, A);
        assertEquals(25000, page.remainingWait(0, true));
        assertEquals(-1, page.remainingWait(24000, false));
        assertEquals(25000, page.remainingWait(36000, true));
        page.response(token, 503);
        assertEquals(-1, page.remainingWait(70000, true));
        page.prepare();
        page.cancel();
        page.response(token, 200);
        assertTrue(page.cancelled());
        assertEquals(-1, page.remainingWait(90000, true));
        page.prepare();
        assertFalse(page.cancelled());
        page.reset();
        assertEquals(-1, page.remainingWait(120000, true));
        assertEquals(-1, new ViewerPageState().remainingWait(120000, true));
    }

    @Test public void waitOnlyDisplaysShortHostWithoutCredentialsPortOrPath() {
        page.request(notices.requestStarted(A, true, false), "https://user:secret@example.i2p:8443/path?q=secret");
        assertEquals("example.i2p", page.displayHost());
        page.request(notices.requestStarted(B, true, false), "http://" + "a".repeat(52) + ".b32.i2p/");
        assertEquals("", page.displayHost());
    }
}
