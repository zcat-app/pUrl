package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.Okio;
import okio.Source;
import okio.Timeout;

/** Real viewer and OkHttp calls, with local application-interceptor responses and no network. */
@RunWith(AndroidJUnit4.class)
public class ViewerRequestLifecycleTest {
    private static final String URL = "https://lifecycle.purl.invalid/page";
    private static final long WAIT_MS = 12000;
    private Context context;
    private boolean previousTor, previousJavaScript, previousSafeBrowsing;
    private Field clientField;
    private OkHttpClient previousClient, fixtureClient;
    private final LinkedBlockingQueue<Exchange> planned = new LinkedBlockingQueue<>();
    private final List<Exchange> exchanges = new CopyOnWriteArrayList<>();
    private final AtomicInteger pageRequests = new AtomicInteger();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        previousTor = SharedPreferencesUtils.isAppUseTor(context);
        previousJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        previousClient = (OkHttpClient) clientField.get(null);
        fixtureClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"lifecycle.purl.invalid".equals(request.url().host())) {
                throw new IOException("Outside lifecycle fixture");
            }
            if (!"/page".equals(request.url().encodedPath())) {
                return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                        .code(204).message("No Content")
                        .body(ResponseBody.create(null, new byte[0])).build();
            }
            pageRequests.incrementAndGet();
            final var exchange = planned.poll();
            if (exchange == null) throw new IOException("Unplanned document request");
            exchange.call.set(chain.call());
            exchange.entered.countDown();
            try {
                awaitFixture(exchange.releaseResponse);
            } catch (IOException failure) {
                exchange.body.close();
                throw failure;
            }
            // Intentionally return even if cancellation happened while this interceptor waited.
            // This exercises disposal of a late body, rather than relying on cooperative IO.
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(exchange.code).message(exchange.reason)
                    .header("Content-Type", "text/html; charset=UTF-8")
                    .header("Cache-Control", "no-store")
                    .body(exchange.body).build();
        }).build();
        clientField.set(null, fixtureClient);
    }

    @After public void tearDown() throws Exception {
        for (final var exchange : exchanges) {
            exchange.releaseResponse.countDown();
            exchange.body.releaseRead.countDown();
        }
        if (clientField != null) clientField.set(null, previousClient);
        if (fixtureClient != null) {
            fixtureClient.dispatcher().cancelAll();
            fixtureClient.connectionPool().evictAll();
            fixtureClient.dispatcher().executorService().shutdownNow();
        }
        SharedPreferencesUtils.setAppUseTor(context, previousTor);
        SharedPreferencesUtils.setAppUseJavascript(context, previousJavaScript);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
    }

    @Test public void reloadCancelsOldCallAndLateResponseCannotReplaceNewPanel() {
        final var old = plan("old-document", 202, "Old response", true, false);
        final var current = plan("current-document", 201, "Current response", false, false);
        try (final var scenario = launch()) {
            await("First document did not enter the fixture", () -> old.entered.getCount() == 0);
            scenario.onActivity(activity ->
                    assertTrue(activity.findViewById(R.id.action_reload).performClick()));
            await("Reload did not cancel the old OkHttp call", () -> old.call.get().isCanceled());
            awaitTitle(scenario, "current-document");
            assertPanel(scenario, "201: Current response");
            old.releaseResponse.countDown();
            assertClosedOnceOffMain(old.body);
            assertClosedOnceOffMain(current.body);
            // Drain queued UI callbacks after the old interceptor has returned its body.
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            final long quietDeadline = SystemClock.elapsedRealtime() + 750;
            do {
                assertPanel(scenario, "201: Current response");
                SystemClock.sleep(25);
            } while (SystemClock.elapsedRealtime() < quietDeadline);
            awaitTitle(scenario, "current-document");
            assertEquals("Reload must create just one replacement document", 2, pageRequests.get());
        }
    }

    @Test public void pauseCancelsCallAndResumeDoesNotReplayIt() {
        final var exchange = plan("paused-document", 200, "OK", true, false);
        try (final var scenario = launch()) {
            await("Document did not enter the fixture", () -> exchange.entered.getCount() == 0);
            scenario.moveToState(Lifecycle.State.CREATED);
            await("Pause did not cancel the OkHttp call", () -> exchange.call.get().isCanceled());
            exchange.releaseResponse.countDown();
            assertClosedOnceOffMain(exchange.body);
            scenario.moveToState(Lifecycle.State.RESUMED);
            assertStableRequestCount(1);
        }
    }

    @Test public void destroyCancelsCallAndClosesItsLateBody() {
        final var exchange = plan("destroyed-document", 200, "OK", true, false);
        final var scenario = launch();
        try {
            await("Document did not enter the fixture", () -> exchange.entered.getCount() == 0);
        } finally {
            scenario.close();
        }
        await("Destroy did not cancel the OkHttp call", () -> exchange.call.get().isCanceled());
        exchange.releaseResponse.countDown();
        assertClosedOnceOffMain(exchange.body);
        assertEquals(1, pageRequests.get());
    }

    @Test public void rejectedStatusAndResponseConversionFailureCloseBodies() {
        // 799 hits the adapter status rejection; 304 passes its allowlist but Android rejects
        // redirect status codes in WebResourceResponse. Both paths must dispose of the body.
        for (final int code : new int[]{799, 304}) {
            final var exchange = plan("must-not-render", code, "Fixture", false, false);
            try (final var scenario = launch()) {
                await("Document did not enter the fixture", () -> exchange.entered.getCount() == 0);
                assertClosedOnceOffMain(exchange.body);
                assertEquals("Rejected response body must not be consumed", 0, exchange.body.readCalls.get());
                scenario.onActivity(activity ->
                        assertFalse("Rejected document rendered", "must-not-render".equals(web(activity).getTitle())));
            }
        }
    }

    @Test public void successfulResponseStaysOpenUntilConsumedThenCloses() {
        final var exchange = plan("consumed-document", 200, "OK", false, true);
        try (final var scenario = launch()) {
            await("WebView never started consuming the response", () -> exchange.body.readEntered.getCount() == 0);
            assertEquals("Adapter closed the response before WebView consumed it", 0, exchange.body.closeCalls.get());
            assertFalse("Response read ran on the main thread", exchange.body.readOnMain.get());
            exchange.body.releaseRead.countDown();
            awaitTitle(scenario, "consumed-document");
            assertClosedOnceOffMain(exchange.body);
            assertEquals(1, pageRequests.get());
        }
    }

    @Test public void pauseClosesResponseAlreadyTransferredToWebView() {
        final var exchange = plan("paused-stream", 200, "OK", false, true);
        try (final var scenario = launch()) {
            await("WebView never started consuming the response", () -> exchange.body.readEntered.getCount() == 0);
            assertEquals(0, exchange.body.closeCalls.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            assertClosedOnceOffMain(exchange.body);
            assertTrue("Pause did not cancel the transferred response's call", exchange.call.get().isCanceled());
            exchange.body.releaseRead.countDown();
            scenario.moveToState(Lifecycle.State.RESUMED);
            assertStableRequestCount(1);
        }
    }

    private Exchange plan(final String title, final int code, final String reason,
                          final boolean blockResponse, final boolean blockRead) {
        final var exchange = new Exchange(title, code, reason, blockResponse, blockRead);
        exchanges.add(exchange);
        planned.add(exchange);
        return exchange;
    }

    private ActivityScenario<WebActivity> launch() {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL);
        return ActivityScenario.launch(intent);
    }

    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }

    private static void assertPanel(final ActivityScenario<WebActivity> scenario, final String expected) {
        scenario.onActivity(activity -> {
            final TextView responseCode = activity.findViewById(R.id.response_code);
            assertEquals("A stale response replaced the current panel", expected, responseCode.getText().toString());
        });
    }

    private static void awaitTitle(final ActivityScenario<WebActivity> scenario, final String expected) {
        final var title = new AtomicReference<String>();
        await("Document title did not become " + expected, () -> {
            scenario.onActivity(activity -> title.set(web(activity).getTitle()));
            return expected.equals(title.get());
        });
    }

    private void assertStableRequestCount(final int expected) {
        final long deadline = SystemClock.elapsedRealtime() + 750;
        do {
            assertEquals("Resume automatically replayed a canceled document", expected, pageRequests.get());
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
    }

    private static void assertClosedOnceOffMain(final TrackedBody body) {
        await("Response body was not closed", () -> body.closed.getCount() == 0);
        assertEquals("Underlying source must close exactly once", 1, body.closeCalls.get());
        assertFalse("Response cleanup ran on the main thread", body.closedOnMain.get());
    }

    private static void await(final String message, final BooleanSupplier condition) {
        final long deadline = SystemClock.elapsedRealtime() + WAIT_MS;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(20);
        }
        assertTrue(message, condition.getAsBoolean());
    }

    private static void awaitFixture(final CountDownLatch latch) throws IOException {
        final long deadline = SystemClock.elapsedRealtime() + 30000;
        boolean interrupted = false;
        try {
            while (true) {
                final long remaining = deadline - SystemClock.elapsedRealtime();
                if (remaining <= 0) throw new IOException("Lifecycle fixture timed out");
                try {
                    if (latch.await(remaining, TimeUnit.MILLISECONDS)) return;
                    throw new IOException("Lifecycle fixture timed out");
                } catch (InterruptedException ignored) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private static final class Exchange {
        final int code;
        final String reason;
        final TrackedBody body;
        final AtomicReference<Call> call = new AtomicReference<>();
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch releaseResponse;

        Exchange(final String title, final int code, final String reason,
                 final boolean blockResponse, final boolean blockRead) {
            this.code = code;
            this.reason = reason;
            body = new TrackedBody(title, blockRead);
            releaseResponse = new CountDownLatch(blockResponse ? 1 : 0);
        }
    }

    private static final class TrackedBody extends ResponseBody {
        final AtomicInteger readCalls = new AtomicInteger();
        final AtomicInteger closeCalls = new AtomicInteger();
        final AtomicBoolean readOnMain = new AtomicBoolean();
        final AtomicBoolean closedOnMain = new AtomicBoolean();
        final CountDownLatch readEntered = new CountDownLatch(1);
        final CountDownLatch releaseRead;
        final CountDownLatch closed = new CountDownLatch(1);
        private final BufferedSource source;
        private final long length;

        TrackedBody(final String title, final boolean blockRead) {
            releaseRead = new CountDownLatch(blockRead ? 1 : 0);
            final var bytes = new Buffer().writeUtf8("<!doctype html><html><head>"
                    + "<link rel='icon' href='data:,'><title>" + title
                    + "</title></head><body>Lifecycle fixture</body></html>");
            length = bytes.size();
            source = Okio.buffer(new Source() {
                @Override public long read(final Buffer sink, final long byteCount) throws IOException {
                    readCalls.incrementAndGet();
                    if (Looper.myLooper() == Looper.getMainLooper()) readOnMain.set(true);
                    readEntered.countDown();
                    awaitFixture(releaseRead);
                    return bytes.read(sink, byteCount);
                }
                @Override public Timeout timeout() { return Timeout.NONE; }
                @Override public void close() {
                    closeCalls.incrementAndGet();
                    if (Looper.myLooper() == Looper.getMainLooper()) closedOnMain.set(true);
                    bytes.clear();
                    closed.countDown();
                }
            });
        }

        @Override public MediaType contentType() { return MediaType.parse("text/html; charset=UTF-8"); }
        @Override public long contentLength() { return length; }
        @Override public BufferedSource source() { return source; }
    }
}
