package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ViewerPageStateTest {
    private static final String URL = "https://purl.invalid/page";

    private static final String RENAMED = "https://purl.invalid/renamed";

    @Test public void inlineHistoryNeedsOriginalEntryDisplayedVisitAndMatchingFinish() {
        for (boolean alreadyRewritten : new boolean[]{true, false}) {
            final var page = new ViewerPageState();
            final var token = navigation(cookies(), URL);
            page.request(token, URL, "GET");
            page.response(token, 200);
            page.navigationStarted();
            if (alreadyRewritten) page.originalEntry(URL, URL, RENAMED);
            else page.visited(URL, false);
            page.finished(RENAMED, RENAMED, true);
            assertFalse(page.hasFinishedDocument());
            page.visited(RENAMED, false);
            page.finished(RENAMED, URL, true);
            page.finished(RENAMED, RENAMED, false);
            assertFalse(page.canSave(RENAMED, true));
            assertEquals(ViewerPageState.Outcome.LOADING, page.outcome());
            page.finished(RENAMED, RENAMED, true);
            assertTrue(page.hasFinishedDocument());
            assertTrue(page.canSave(RENAMED, true));
            assertFalse(page.canSave(RENAMED, false));
            assertSame(token, page.documentIdentity());
            assertSame(token, page.loadedGet(URL));
            assertNull(page.loadedGet(RENAMED));
            page.visited(RENAMED + "?later", false);
            assertFalse(page.canSave(RENAMED, true));
            assertTrue(page.canSave(RENAMED + "?later", true));
            page.providerFailure(RENAMED + "?later", 123, 0);
            assertFalse(page.canSave(RENAMED + "?later", true));
            assertEquals(ViewerPageState.Outcome.FAILED, page.outcome());
        }
    }

    @Test public void inlineHistoryCannotSubstituteUnrelatedOriginalOrDisplayedOrigins() {
        for (String invalid : new String[]{null, "about:blank", "http://purl.invalid/renamed",
                "https://other.invalid/renamed", "https://purl.invalid:8443/renamed"}) {
            final var page = new ViewerPageState();
            final var token = navigation(cookies(), URL);
            page.request(token, URL, "GET");
            page.response(token, 200);
            page.navigationStarted();
            page.originalEntry(URL, URL, invalid);
            page.originalEntry(URL, URL + "/redirect", RENAMED);
            page.originalEntry(URL + "/stale", URL + "/stale", RENAMED);
            page.visited(RENAMED, false);
            page.finished(RENAMED, RENAMED, true);
            assertEquals(ViewerPageState.Outcome.LOADING, page.outcome());
            page.originalEntry(URL, URL, RENAMED);
            page.visited(invalid, false);
            page.finished(invalid, invalid, true);
            assertFalse(page.hasFinishedDocument());
            assertFalse(page.canSave(invalid, true));
        }
    }

    @Test public void inlineHistoryCommitCannotSurviveFailureReloadNavigationOrTokenChange() {
        for (String cause : new String[]{"no-response", "missing-entry", "reload", "navigation", "replacement",
                "redirect", "cancel", "http", "adapter", "provider", "refusal"}) {
            final var cookies = cookies();
            final var page = new ViewerPageState();
            final var token = navigation(cookies, URL);
            page.request(token, URL, "GET");
            if (!cause.equals("no-response")) page.response(token, 200);
            page.navigationStarted();
            if (!cause.equals("missing-entry")) page.originalEntry(URL, URL, RENAMED);
            switch (cause) {
                case "no-response" -> page.response(token, 200);
                case "reload" -> page.visited(URL, true);
                case "navigation" -> page.navigationStarted();
                case "replacement" -> {
                    final var next = navigation(cookies, URL);
                    page.request(next, URL, "GET");
                    page.response(next, 200);
                }
                case "redirect" -> assertTrue(page.retainedResponse(token, URL + "/redirect", 200));
                case "cancel" -> page.cancel();
                case "http" -> page.response(token, 503);
                case "adapter" -> page.fail(token, 123);
                case "provider" -> page.providerFailure(URL, 123, 0);
                case "refusal" -> assertTrue(page.refuse(token, URL, 123));
            }
            page.visited(RENAMED, false);
            page.finished(RENAMED, RENAMED, true);
            assertFalse(cause, page.canSave(RENAMED, true));
            assertNotEquals(cause, ViewerPageState.Outcome.LOADED, page.outcome());
        }
    }

    @Test public void mainHttpAndRequestFailureSurviveProviderCompletion() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL); page.request(token, URL);
        page.response(token, 503); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome()); assertEquals(503, page.httpStatus());
        page.fail(token, 123); page.providerFailure(URL, 0, 502); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome()); assertEquals(123, page.failureMessage());
        assertEquals("Actual adapter-observed HTTP status remains authoritative", 503, page.httpStatus());
        page.prepare(); final var failedToken = navigation(cookies, URL); page.request(failedToken, URL);
        page.fail(failedToken, 321); page.providerFailure(URL, 0, 502); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome()); assertEquals(321, page.failureMessage());
        assertEquals("Owned TLS/request failure has no destination HTTP response", 0, page.httpStatus());
        // Provider observation may arrive before the posted app-owned failure, too.
        page.prepare(); final var earlyToken = navigation(cookies, URL); page.request(earlyToken, URL);
        page.providerFailure(URL, 0, 502); page.fail(earlyToken, 123); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome()); assertEquals(123, page.failureMessage());
        assertEquals(0, page.httpStatus());
    }

    @Test public void documentRevealNeedsCurrentFinishEvenAfterFailureOrCancellation() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL);
        page.request(token, URL, "GET");
        page.response(token, 503);
        page.finished("about:blank");
        page.finished(URL + "/stale");
        assertFalse(page.hasFinishedDocument());
        page.finished(URL + "#section");
        assertTrue(page.hasFinishedDocument());
        assertNull(page.loadedGet(URL));
        page.prepare();
        page.finished(URL);
        assertFalse(page.hasFinishedDocument());
        final var replacement = navigation(cookies, URL);
        page.request(replacement, URL);
        page.finished(URL);
        assertFalse("An old finish alone cannot reveal an outstanding request", page.hasFinishedDocument());
        page.cancel();
        page.response(replacement, 503);
        page.providerFailure(URL, 0, 503);
        page.finished(URL);
        assertFalse(page.hasFinishedDocument());
        assertTrue(page.cancelled());
    }

    @Test public void oldRequestTokenCannotOverwriteNewSameAddressNavigation() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var old = navigation(cookies, URL); page.request(old, URL); page.response(old, 200);
        page.prepare(); final var current = navigation(cookies, URL); page.request(current, URL);
        page.fail(old, 123); page.response(old, 500); page.finished(URL);
        assertEquals("Finish alone cannot prove the unobserved new main response", ViewerPageState.Outcome.LOADING, page.outcome());
        page.response(current, 200); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.LOADED, page.outcome()); assertEquals(0, page.failureMessage());
    }

    @Test public void containmentBlankAndDifferentAddressCallbacksCannotFinishCurrentPage() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL); page.request(token, URL); page.response(token, 200);
        page.finished("about:blank"); page.finished("https://purl.invalid/old");
        page.providerFailure("https://purl.invalid/old", 123, 500);
        assertEquals(ViewerPageState.Outcome.LOADING, page.outcome());
        page.finished(URL + "#same-document"); assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
    }

    @Test public void captureRequiresTheLoadedAddressAndLosesAdmissionOnReplacementOrFailure() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL); page.request(token, URL);
        page.response(token, 200);
        assertFalse(page.isLoadedAt(URL));
        page.finished(URL);
        assertTrue(page.isLoadedAt(URL + "#section"));
        assertFalse(page.isLoadedAt("https://purl.invalid/other"));
        assertFalse(page.isLoadedAt(null));
        page.providerFailure(URL, 123, 0);
        assertFalse(page.isLoadedAt(URL));
        page.prepare();
        final var fresh = navigation(cookies, URL); page.request(fresh, URL);
        page.finished(URL);
        assertFalse(page.isLoadedAt(URL));
    }

    @Test public void refreshAdmissionRequiresLoadedOriginalGetAndExactPageGeneration() {
        final var cookies = cookies();
        final var page = new ViewerPageState();
        final var get = navigation(cookies, URL);
        page.request(get, URL, "GET");
        page.response(get, 200);
        assertNull(page.loadedGet(URL));
        page.finished(URL);
        assertSame(get, page.loadedGet(URL));
        page.prepare();
        assertNull(page.loadedGet(URL));
        final var unknown = navigation(cookies, URL);
        page.request(unknown, URL);
        page.response(unknown, 200);
        page.finished(URL);
        assertNull(page.loadedGet(URL));
        final var replacement = navigation(cookies, URL);
        page.request(replacement, URL, "GET");
        page.response(replacement, 200);
        page.finished(URL);
        assertSame(replacement, page.loadedGet(URL));
        assertNotSame(get, page.loadedGet(URL));
        page.providerFailure(URL, 1, 0);
        assertNull(page.loadedGet(URL));
    }

    @Test public void retainedGetAfterPostKeepsPostOrigin() {
        final var cookies = cookies();
        final var page = new ViewerPageState();
        final var post = navigation(cookies, URL);
        final var target = "https://purl.invalid/redirected";
        page.request(post, URL, "POST");
        assertTrue(page.retainedResponse(post, target, 200));
        page.request(post, target, "GET");
        page.finished(target);
        assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
        assertNull(page.loadedGet(target));
    }

    @Test public void nativeForwardedFormUsesOnlyScopedBrowserCompletionObservation() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL); page.request(token, URL);
        page.finished(URL); assertEquals(ViewerPageState.Outcome.LOADING, page.outcome());
        page.forwarded(token); page.finished(URL); assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
        page.providerFailure(URL, 321, 0); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome());
        page.reset(); page.finished(URL); assertEquals(ViewerPageState.Outcome.NOT_LOADED, page.outcome());
    }

    @Test public void finishAndResponseOrderingIsIndependentButRedirectMustFinishItsDestination() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL); page.request(token, URL);
        page.finished(URL);
        assertFalse(page.hasFinishedDocument());
        page.response(token, 200);
        assertTrue(page.hasFinishedDocument());
        assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
        final String destination = "https://purl.invalid/destination";
        assertTrue(page.retainedResponse(token, destination, 200));
        assertEquals("Source finish cannot complete retained destination", ViewerPageState.Outcome.LOADING, page.outcome());
        page.finished(URL);
        assertFalse(page.hasFinishedDocument());
        page.finished(destination); assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
        assertTrue(page.hasFinishedDocument());
    }

    @Test public void retainedWorkerAdmittedBeforeCancelCannotRestorePageOrAcceptDelayedFinish() throws Exception {
        retainedReplacementInterleaving(false);
    }

    @Test public void retainedWorkerAdmittedBeforeNewLoadCannotReplaceNewObservation() throws Exception {
        retainedReplacementInterleaving(true);
    }

    private void retainedReplacementInterleaving(boolean newLoad) throws Exception {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var old = navigation(cookies, URL); page.request(old, URL); page.response(old, 200);
        final String destination = "https://purl.invalid/retained";
        final var admitted = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var worker = Executors.newSingleThreadExecutor();
        try {
            final var result = worker.submit(() -> {
                // Existing renderer/work/cookie eligibility may already have been checked.
                assertTrue(cookies.isCurrent(old)); admitted.countDown();
                assertTrue(release.await(5, TimeUnit.SECONDS));
                return page.retainedResponse(old, destination, 503);
            });
            assertTrue(admitted.await(5, TimeUnit.SECONDS));
            final RedirectCookieNoticeState.Token current;
            if (newLoad) {
                page.prepare(); current = navigation(cookies, URL); page.request(current, URL);
            } else { cookies.cancelNavigation(); page.reset(); current = null; }
            release.countDown(); assertFalse(result.get(5, TimeUnit.SECONDS));
            page.finished(destination); page.providerFailure(destination, 321, 502);
            assertEquals(newLoad ? ViewerPageState.Outcome.LOADING : ViewerPageState.Outcome.NOT_LOADED, page.outcome());
            assertEquals(0, page.httpStatus()); assertEquals(0, page.failureMessage());
            if (newLoad) {
                page.finished(URL); assertEquals(ViewerPageState.Outcome.LOADING, page.outcome());
                page.response(current, 200); assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
            }
        } finally {
            release.countDown(); worker.shutdownNow(); assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test public void reservedRevisitRefusalCannotBecomeSyntheticHttpOrAdoptAnotherPage() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final var token = navigation(cookies, URL); page.request(token, URL);
        page.response(token, 200); page.finished(URL);
        assertTrue(page.refuse(token, URL, 123)); page.providerFailure(URL, 0, 502); page.finished(URL);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome()); assertEquals(123, page.failureMessage());
        assertEquals(0, page.httpStatus());
        page.prepare(); final var current = navigation(cookies, URL); page.request(current, URL);
        assertFalse(page.refuse(token, URL, 321));
        assertFalse(page.refuse(current, "https://purl.invalid/old", 321));
        assertEquals(ViewerPageState.Outcome.LOADING, page.outcome()); assertEquals(0, page.failureMessage());
        page.reset(); assertFalse(page.refuse(current, URL, 321));
        assertEquals(ViewerPageState.Outcome.NOT_LOADED, page.outcome());
    }

    @Test public void observedCrossAddressRefusalIsTerminalToPriorSameTokenWork() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final String target = "https://purl.invalid/reserved";
        final var token = navigation(cookies, URL); page.request(token, URL);
        page.response(token, 503); page.finished(URL);
        page.observeRefusalNavigation(token, URL, target);
        assertTrue(page.refuseNavigation(token, target, 123));
        page.response(token, 503); page.fail(token, 321); page.request(token, URL);
        assertFalse("Old same-token retained response cannot replace refusal", page.retainedResponse(token, URL, 503));
        page.providerFailure(URL, 321, 503); page.finished(URL);
        page.providerFailure(target, 0, 502); page.finished(target);
        assertEquals(ViewerPageState.Outcome.FAILED, page.outcome());
        assertEquals(123, page.failureMessage()); assertEquals("Prior source status is not refused target HTTP", 0, page.httpStatus());
        // Repeated observation/claim must preserve the already terminal reason.
        page.observeRefusalNavigation(token, target, target); assertTrue(page.refuseNavigation(token, target, 321));
        assertEquals(123, page.failureMessage());
        page.prepare(); final var fresh = navigation(cookies, URL); page.request(fresh, URL);
        page.response(fresh, 200); page.finished(URL); assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
    }

    @Test public void crossAddressRefusalRequiresObservedSourceTargetAndExistingToken() {
        final var cookies = cookies(); final var page = new ViewerPageState();
        final String target = "https://purl.invalid/reserved", other = "https://purl.invalid/other";
        final var old = navigation(cookies, URL); page.request(old, URL); page.response(old, 200); page.finished(URL);
        assertFalse("Unobserved different target cannot adopt page", page.refuseNavigation(old, target, 123));
        page.observeRefusalNavigation(old, other, target);
        assertFalse("Wrong source cannot authorize refusal observation", page.refuseNavigation(old, target, 123));
        page.observeRefusalNavigation(old, URL, target);
        assertFalse("Observation is exact target", page.refuseNavigation(old, other, 123));
        page.prepare(); final var current = navigation(cookies, URL); page.request(current, URL);
        page.observeRefusalNavigation(old, URL, target); assertFalse(page.refuseNavigation(old, target, 123));
        assertFalse("Preparation discarded old target receipt", page.refuseNavigation(current, target, 123));
        assertEquals(ViewerPageState.Outcome.LOADING, page.outcome()); assertEquals(0, page.failureMessage());
        page.observeRefusalNavigation(current, URL, target); page.reset();
        assertFalse("Cancel discarded receipt and ownership", page.refuseNavigation(current, target, 123));
        assertEquals(ViewerPageState.Outcome.NOT_LOADED, page.outcome());
    }

    @Test public void offlineRecoveryRequiresTheMainAndroidLookupAndPositiveObservation() {
        var lookup = new java.net.UnknownHostException();
        for (var observation : VpnObservation.Result.values()) {
            assertEquals(observation == VpnObservation.Result.NO_DEFAULT_NETWORK
                            ? ViewerPageState.LookupRecovery.CHECK_CONNECTION : ViewerPageState.LookupRecovery.DNS_SETTINGS,
                    ViewerPageState.lookupRecovery(true, true, lookup, observation));
            assertEquals(ViewerPageState.LookupRecovery.NONE, ViewerPageState.lookupRecovery(false, true, lookup, observation));
            assertEquals(ViewerPageState.LookupRecovery.NONE, ViewerPageState.lookupRecovery(true, false, lookup, observation));
            assertEquals(ViewerPageState.LookupRecovery.NONE, ViewerPageState.lookupRecovery(true, true, new java.net.ProtocolException(), observation));
            assertEquals(ViewerPageState.LookupRecovery.NONE, ViewerPageState.lookupRecovery(true, true, new javax.net.ssl.SSLException("TLS"), observation));
        }
    }

    @Test public void onlyLocalMainFailureUsesNativeSceneAndReplacementRetiresIt() {
        var page = new ViewerPageState();
        var cookies = cookies();
        var failed = navigation(cookies, URL);
        page.request(failed, URL);
        page.localFailure(failed, 123);
        page.providerFailure(URL, 0, 502);
        page.finished(URL);
        assertTrue(page.localErrorDocument());
        assertEquals(123, page.failureMessage());
        assertEquals(0, page.httpStatus());
        page.prepare();
        assertFalse(page.localErrorDocument());
        var next = navigation(cookies, URL);
        page.request(next, URL);
        page.localFailure(failed, 321);
        assertFalse(page.localErrorDocument());
        assertEquals(ViewerPageState.Outcome.LOADING, page.outcome());
        page.response(next, 502);
        page.finished(URL);
        assertEquals(502, page.httpStatus());
        assertFalse(page.localErrorDocument());
        page.localFailure(next, 456);
        assertFalse("A body-read failure keeps the real response", page.localErrorDocument());
        page.cancel();
        page.localFailure(next, 789);
        assertFalse(page.localErrorDocument());
    }

    private RedirectCookieNoticeState cookies() { final var state = new RedirectCookieNoticeState(); state.resume(); return state; }
    private RedirectCookieNoticeState.Token navigation(RedirectCookieNoticeState state, String address) {
        state.prepareNavigation(address); return state.requestStarted(address, true, false);
    }
}
