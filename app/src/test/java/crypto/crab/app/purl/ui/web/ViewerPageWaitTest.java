package crypto.crab.app.purl.ui.web;

import org.junit.Test;
import static org.junit.Assert.*;

public class ViewerPageWaitTest {
    private static final String A = "https://example.i2p/path?private=value";
    private static final String B = "https://other.i2p/";
    private final ViewerPageState page = new ViewerPageState();
    private final RedirectCookieNoticeState notices = new RedirectCookieNoticeState();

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
