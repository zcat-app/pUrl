package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.net.Uri;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.acsbendi.requestinspectorwebview.RequestInspectorJavaScriptInterface.RecordedRequest;
import com.acsbendi.requestinspectorwebview.WebViewRequest;
import com.acsbendi.requestinspectorwebview.WebViewRequestType;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Real Android Uri/CookieManager and upstream capture objects; no network or mocked Android APIs. */
@RunWith(AndroidJUnit4.class)
public class MatcherLifecycleTest {
    private static final String URL = "https://matcher-lifecycle.purl.invalid/body";
    private static final String FIRST = "x-purl-00000001-00000000-00000000-00000000";
    private static final String SECOND = "x-purl-00000002-00000000-00000000-00000000";
    private static final String FORM = "x-purl-capture-form";
    private static final String FORM_ID = "x-purl-capture-form-id";
    private static final String PENDING = "x-purl-capture-form-pending";
    private static final String CANCEL = "x-purl-capture-cancel";

    @Before public void initializeProviderOnMainThread() {
        assertNotEquals("Matcher waits belong off the UI thread", Looper.getMainLooper(), Looper.myLooper());
        InstrumentationRegistry.getInstrumentation().runOnMainSync(CookieManager::getInstance);
    }

    @Test public void sameUrlRequestsConsumeOnlyTheirOwnTokenOnceEvenWhenCallbacksArriveReversed() {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(marked(FIRST, URL, "POST", "first=ž"));
        matcher.addRecordedRequest(marked(SECOND, URL, "PUT", "second=café"));
        assertBody(matcher.createWebViewRequest(request(URL, "PUT", SECOND)), "PUT", "second=café");
        assertBody(matcher.createWebViewRequest(request(URL, "POST", FIRST)), "POST", "first=ž");
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));
        assertFailed(matcher.createWebViewRequest(request(URL, "PUT", SECOND)));
    }

    @Test public void duplicateCaptureAndDuplicateNativeTokenNeverSelectEitherBody() {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(marked(FIRST, URL, "POST", "first"));
        matcher.addRecordedRequest(marked(FIRST, URL, "POST", "conflicting"));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));

        matcher.addRecordedRequest(marked(SECOND, URL, "POST", "second"));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", SECOND + ", " + SECOND)));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", "x-purl-malformed")));
    }

    @Test public void fragmentDifferencesDoNotChangeTheHttpRequestButQueryDifferencesDo() {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(marked(FIRST, URL + "?x=1", "POST", "fragment=body"));
        assertBody(matcher.createWebViewRequest(request(URL + "?x=1#section", "POST", FIRST)),
                URL + "?x=1#section", "POST", "fragment=body");
        matcher.addRecordedRequest(marked(SECOND, URL + "?x=1", "POST", "wrong-query"));
        assertFailed(matcher.createWebViewRequest(request(URL + "?x=2#section", "POST", SECOND)));
    }

    @Test public void wrongUrlOrMethodFailsIncludingGetAndCannotReplayTheConsumedToken() {
        for (final String wrongMethod : new String[]{"PUT", "GET"}) {
            final var matcher = new AppRequestMatcher();
            matcher.addRecordedRequest(marked(FIRST, URL, "POST", "must-not-borrow"));
            assertFailed(matcher.createWebViewRequest(request(URL, wrongMethod, FIRST)));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));
        }
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(marked(FIRST, URL, "POST", "must-not-borrow"));
        assertFailed(matcher.createWebViewRequest(request(URL + "-different", "POST", FIRST)));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));
    }

    @Test public void clearedOrCanceledOldWorkloadCaptureCannotBeReusedByTheNextRequest() {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(marked(FIRST, URL, "POST", "retired"));
        matcher.clear();
        matcher.addRecordedRequest(marked(SECOND, URL, "POST", "current"));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));
        assertBody(matcher.createWebViewRequest(request(URL, "POST", SECOND)), "POST", "current");

        final var canceled = marked(FIRST, URL, "POST", "canceled");
        matcher.addRecordedRequest(canceled);
        final var headers = new HashMap<>(canceled.getHeaders());
        headers.put(CANCEL, "1");
        matcher.addRecordedRequest(record(URL, "POST", "", headers));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", FIRST)));
        assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
    }

    @Test public void onePendingFormCompletesForItsWaitingCallbackAndIsConsumedExactlyOnce() throws Exception {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(form(FIRST, "", PENDING));
        try (final var call = new PendingCall(matcher)) {
            call.awaitSelection();
            matcher.addRecordedRequest(form(FIRST, "value=caf%C3%A9", null));
            final var result = call.awaitResult();
            assertBody(result, "POST", "value=caf%C3%A9");
            assertEquals(WebViewRequestType.FORM, result.getType());
            assertEquals("café", result.getFormParameters().get("value"));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
            matcher.addRecordedRequest(form(FIRST, "late=must-not-reappear", null));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
        }
    }

    @Test public void clearingPendingFormWakesItsCallbackAndLateCompletionCannotRecreateIt() throws Exception {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(form(FIRST, "", PENDING));
        try (final var call = new PendingCall(matcher)) {
            call.awaitSelection();
            matcher.clear();
            assertFailed(call.awaitResult());
            matcher.addRecordedRequest(form(FIRST, "retired=body", null));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
        }
    }

    @Test public void cancelingPendingFormWakesItsCallbackAndLateCompletionCannotRecreateIt() throws Exception {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(form(FIRST, "", PENDING));
        try (final var call = new PendingCall(matcher)) {
            call.awaitSelection();
            matcher.addRecordedRequest(form(FIRST, "", CANCEL));
            assertFailed(call.awaitResult());
            matcher.addRecordedRequest(form(FIRST, "canceled=body", null));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
        }
    }

    @Test public void unfinishedFormTimesOutWithoutBorrowingALaterSubmissionAtTheSameUrl() throws Exception {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(form(FIRST, "", PENDING));
        try (final var call = new PendingCall(matcher)) {
            call.awaitSelection();
            assertFailed(call.awaitResult());
            matcher.addRecordedRequest(form(FIRST, "timed-out=body", null));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
            matcher.addRecordedRequest(form(SECOND, "", PENDING));
            matcher.addRecordedRequest(form(SECOND, "value=caf%C3%A9", null));
            assertBody(matcher.createWebViewRequest(request(URL, "POST", null)), "POST", "value=caf%C3%A9");
        }
    }

    @Test public void secondPendingSameUrlFormMakesTheWaitingCallbackAmbiguousWithoutChoosingOrder() throws Exception {
        final var matcher = new AppRequestMatcher();
        matcher.addRecordedRequest(form(FIRST, "", PENDING));
        try (final var call = new PendingCall(matcher)) {
            call.awaitSelection();
            matcher.addRecordedRequest(form(SECOND, "", PENDING));
            assertFailed(call.awaitResult());
            matcher.addRecordedRequest(form(FIRST, "first=body", null));
            matcher.addRecordedRequest(form(SECOND, "second=body", null));
            assertFailed(matcher.createWebViewRequest(request(URL, "POST", null)));
        }
    }

    private static RecordedRequest marked(final String id, final String url, final String method, final String body) {
        return record(url, method, body, Map.of("content-language", "cs, " + id, "content-type", "text/plain"));
    }

    private static RecordedRequest form(final String id, final String body, final String flag) {
        final var headers = new HashMap<String, String>();
        headers.put(FORM, "1");
        headers.put(FORM_ID, id);
        headers.put("content-type", "application/x-www-form-urlencoded");
        headers.put("x-purl-capture-form-fields", "[[\"value\",\"café\"]]");
        if (flag != null) headers.put(flag, "1");
        return record(URL, "POST", body, headers);
    }

    // Confirmed against javap of the pinned request-inspector 1.1.4 classes.jar.
    private static RecordedRequest record(final String url, final String method, final String body,
                                           final Map<String, String> headers) {
        return new RecordedRequest(WebViewRequestType.XML_HTTP, Uri.parse(url), method, body,
                Map.of(), headers, "synthetic capture trace", null);
    }

    private static WebResourceRequest request(final String url, final String method, final String token) {
        return request(url, method, token, null);
    }

    private static WebResourceRequest request(final String url, final String method, final String token,
                                               final CountDownLatch inspected) {
        final Uri uri = Uri.parse(url);
        final Map<String, String> headers = token == null ? Map.of() : Map.of("Content-Language", "cs, " + token);
        return new WebResourceRequest() {
            @Override public Uri getUrl() { if (inspected != null) inspected.countDown(); return uri; }
            @Override public String getMethod() { return method; }
            @Override public Map<String, String> getRequestHeaders() { return headers; }
            @Override public boolean isForMainFrame() { return false; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return true; }
        };
    }

    private static void assertFailed(final WebViewRequest result) {
        assertTrue("Capture failure must block transport", AppRequestMatcher.hasCaptureFailure(result));
        assertEquals("Rejected capture must expose no stale body", "", result.getBody());
        assertEquals(Map.of(AppRequestMatcher.CAPTURE_FAILURE_HEADER, "1"), result.getHeaders());
    }

    private static void assertBody(final WebViewRequest result, final String method, final String body) {
        assertBody(result, URL, method, body);
    }

    private static void assertBody(final WebViewRequest result, final String url, final String method, final String body) {
        assertFalse("Expected one valid correlated capture", AppRequestMatcher.hasCaptureFailure(result));
        assertEquals(url, result.getUrl());
        assertEquals(method, result.getMethod());
        assertEquals(body, result.getBody());
        assertEquals("synthetic capture trace", result.getTrace());
        for (final var header : result.getHeaders().entrySet()) {
            assertFalse("Captured-only metadata must not reach transport", header.getKey().startsWith("x-purl-"));
            assertFalse("Language correlation token must not reach transport", header.getValue().contains("x-purl-"));
        }
    }

    private static final class PendingCall implements AutoCloseable {
        private final CountDownLatch selected = new CountDownLatch(1);
        private final CountDownLatch finished = new CountDownLatch(1);
        private final AtomicReference<WebViewRequest> result = new AtomicReference<>();
        private final AtomicReference<Throwable> error = new AtomicReference<>();
        private final Thread worker;

        PendingCall(final AppRequestMatcher matcher) {
            worker = new Thread(() -> {
                try { result.set(matcher.createWebViewRequest(request(URL, "POST", null, selected))); }
                catch (Throwable failure) { error.set(failure); }
                finally { finished.countDown(); }
            }, "p026-pending-form-check");
            worker.start();
        }

        void awaitSelection() throws InterruptedException {
            // getUrl is inspected while selecting this existing form under the matcher lock.
            // The subsequent clear/update takes that same lock after the worker releases it.
            assertTrue("Pending form was not inspected", selected.await(2, TimeUnit.SECONDS));
        }

        WebViewRequest awaitResult() throws InterruptedException {
            assertTrue("Pending form callback exceeded its bounded wait", finished.await(3, TimeUnit.SECONDS));
            if (error.get() != null) throw new AssertionError("Matcher worker failed", error.get());
            assertNotNull(result.get());
            return result.get();
        }

        @Override public void close() throws InterruptedException {
            if (worker.isAlive()) worker.interrupt();
            worker.join(1000);
            assertFalse("Matcher worker leaked after test", worker.isAlive());
        }
    }
}
