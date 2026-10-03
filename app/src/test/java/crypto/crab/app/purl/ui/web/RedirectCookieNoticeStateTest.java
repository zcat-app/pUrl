package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class RedirectCookieNoticeStateTest {
    private static final String A = "https://a.purl.invalid/";
    private static final String B = "https://b.purl.invalid/";

    @Test public void reservedNavigationIsAdoptedAndConcurrentResourcesClaimOnlyOnce() throws Exception {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        state.prepareNavigation("https://A.PURL.INVALID:443/#fragment");
        final var main = state.requestStarted(A, true, false);
        final var start = new CountDownLatch(1);
        final var done = new CountDownLatch(8);
        final var shown = new AtomicInteger();
        final var threads = new ArrayList<Thread>();
        for (int i = 0; i < 8; i++) {
            final var resource = state.requestStarted(A + "resource" + i, false, false);
            assertTrue(RedirectCookieNoticeState.samePage(main, resource));
            final var thread = new Thread(() -> {
                try {
                    if (start.await(2, TimeUnit.SECONDS) && state.claim(resource)) shown.incrementAndGet();
                } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                finally { done.countDown(); }
            });
            threads.add(thread);
            thread.start();
        }
        start.countDown();
        assertTrue(done.await(3, TimeUnit.SECONDS));
        for (final var thread : threads) thread.join(1000);
        assertEquals(1, shown.get());
        assertFalse(state.claim(main));
    }

    @Test public void aNewNavigationSuppressesOldAndPendingDocumentCallbacks() {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        final var old = state.requestStarted(A, true, false);
        state.prepareNavigation(B);
        assertFalse(state.claim(old));
        assertNull(state.requestStarted(A + "late-resource", false, false));
        assertNull(state.requestStarted(A, true, false));
        final var fresh = state.requestStarted(B, true, false);
        assertTrue(state.claim(fresh));
        assertFalse(state.claim(old));
    }

    @Test public void rendererNavigationStartsNewPageButRedirectDoesNot() {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        final var first = state.requestStarted(A, true, false);
        assertTrue(state.claim(first));
        final var redirect = state.requestStarted(B, true, true);
        assertTrue(RedirectCookieNoticeState.samePage(first, redirect));
        assertFalse(state.claim(redirect));
        final var postOrReload = state.requestStarted(A, true, false);
        assertFalse(RedirectCookieNoticeState.samePage(first, postOrReload));
        assertTrue(state.claim(postOrReload));
    }

    @Test public void backgroundAndQueuedPrePauseRequestsStaySuppressedAfterResume() {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        final var beforePause = state.requestStarted(A, true, false);
        state.pause();
        assertFalse(state.claim(beforePause));
        final var background = state.requestStarted(A + "xhr", false, false);
        assertFalse(state.claim(background));
        state.resume();
        assertFalse(state.claim(beforePause));
        assertFalse(state.claim(background));
        assertTrue(state.claim(state.requestStarted(A + "new-xhr", false, false)));
        state.pause();
        state.resume();
        assertFalse("Resume must not grant a second notice on the same page",
                state.claim(state.requestStarted(A + "another-xhr", false, false)));
    }

    @Test public void issuedNoticeIsOncePerPageAndBlockingHasPriority() {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        final var token = state.requestStarted(A, true, false);
        assertTrue(state.claimIssued(token));
        assertFalse(state.claimIssued(token));
        assertTrue("Blocking can replace the informational notice", state.claim(token));
        assertFalse(state.claimIssued(token));
        assertFalse(state.claim(token));
        final var next = state.requestStarted(B, true, false);
        assertTrue(state.claim(next));
        assertFalse("Issued notice cannot replace a blocking notice", state.claimIssued(next));
    }

    @Test public void issuedNoticeRejectsOldPageAndLifecycleTokens() {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        final var old = state.requestStarted(A, true, false);
        state.pause();
        assertFalse(state.claimIssued(old));
        state.resume();
        assertFalse(state.claimIssued(old));
        final var fresh = state.requestStarted(A + "resource", false, false);
        assertTrue(state.claimIssued(fresh));
        state.prepareNavigation(B);
        assertFalse(state.claimIssued(fresh));
        assertTrue(state.claimIssued(state.requestStarted(B, true, false)));
    }

    @Test public void canceledOrDestroyedNavigationCannotDisplayOrRestart() {
        final var state = new RedirectCookieNoticeState();
        state.resume();
        final var token = state.requestStarted(A, true, false);
        state.cancelNavigation();
        assertFalse(state.claim(token));
        assertNull(state.requestStarted(A + "late", false, false));
        state.destroy();
        state.resume();
        state.prepareNavigation(B);
        assertNull(state.requestStarted(B, true, false));
        assertFalse(state.claim(token));
    }
}
