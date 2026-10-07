package crypto.crab.app.purl.tor;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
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
import java.net.InetSocketAddress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/**
 * Exercises the real viewer with controlled readiness and HTTP responses. The backend is fake:
 * these checks do not establish native Tor startup, circuit recovery, or all-WebView coverage.
 */
@RunWith(AndroidJUnit4.class)
public class TorStartupTest {
    private static final String FIXTURE_URL = "https://purl.invalid/tor-fixture";
    private static final String POST_BODY = "fixture=tor-startup";
    private static final InetSocketAddress ENDPOINT = new InetSocketAddress("127.0.0.1", 19050);
    private static final String HTML = "<!doctype html><html><head><title>tor-fixture-%d</title>"
            + "</head><body>Fixture<script>function sendFixture(){var x=new XMLHttpRequest();"
            + "x.open('POST','/body');x.setRequestHeader('Content-Type',"
            + "'application/x-www-form-urlencoded');x.send('" + POST_BODY + "');}"
            + "</script></body></html>";

    private Context context;
    private boolean previousTor;
    private boolean previousJavaScript;
    private boolean previousSafeBrowsing;
    private Field directClientField;
    private OkHttpClient previousDirectClient;
    private TorController previousController;
    private TorController controller;
    private FakeBackend backend;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger directRequests = new AtomicInteger();
    private final AtomicInteger pageRequests = new AtomicInteger();
    private final AtomicInteger postRequests = new AtomicInteger();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        previousTor = SharedPreferencesUtils.isAppUseTor(context);
        previousJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, true);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        directClientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directClientField.setAccessible(true);
        previousDirectClient = (OkHttpClient) directClientField.get(null);
        directClientField.set(null, new OkHttpClient.Builder().addInterceptor(chain -> {
            directRequests.incrementAndGet();
            return response(chain.request(), "direct-fixture");
        }).build());
        // Positive control: a request accidentally using the direct client is observable.
        try (final var response = TorUtils.getHttpClient(false).newCall(
                new Request.Builder().url(FIXTURE_URL).build()).execute()) {
            assertEquals("direct-fixture", response.body().string());
        }
        assertEquals(1, directRequests.get());
        directRequests.set(0);
    }

    @After
    public void tearDown() throws Exception {
        if (controller != null) {
            onMain(controller::closeForTests);
            TorController.setInstanceForTests(previousController);
        }
        if (backend != null) {
            backend.release.countDown();
        }
        if (directClientField != null) {
            directClientField.set(null, previousDirectClient);
        }
        SharedPreferencesUtils.setAppUseTor(context, previousTor);
        SharedPreferencesUtils.setAppUseJavascript(context, previousJavaScript);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
    }

    @Test
    public void stuckProbeTimesOutWithResponsiveUiAndRetryDoesNotAccumulateWorkers() throws Exception {
        installController(350);
        backend.block = true;
        backend.ready = true;
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            assertTrue("Probe never started", backend.entered.await(3, TimeUnit.SECONDS));
            final var heartbeat = new CountDownLatch(1);
            main.post(heartbeat::countDown);
            assertTrue("A stuck readiness probe blocked the main thread", heartbeat.await(2, TimeUnit.SECONDS));
            awaitState(TorController.State.FAILED);
            assertUnavailable();
            assertFailurePanel(scenario);
            final int probesBeforeRetry = backend.probes.get();
            for (int attempt = 0; attempt < 4; attempt++) {
                onMain(controller::retry);
            }
            assertEquals("A stuck native call requires restart", TorController.Failure.RESTART_REQUIRED,
                    controller.snapshot().failure);
            assertEquals("Retry must not queue more blocked probes", probesBeforeRetry, backend.probes.get());
            assertEquals(1, backend.maxConcurrent.get());
            assertNoRequests();
            backend.release.countDown();
            await("Blocked probe did not exit", () -> backend.active.get() == 0);
            settle();
            assertEquals("A late result from a timed-out probe must not mark Tor ready",
                    TorController.State.FAILED, controller.snapshot().state);
            assertNoRequests();
        }
        assertListenerCount(0);
    }

    @Test
    public void retryAfterTimeoutRequiresSeparateLoadPageAction() {
        installController(450);
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitState(TorController.State.FAILED);
            assertEquals(TorController.Failure.TIMEOUT, controller.snapshot().failure);
            assertUnavailable();
            assertFailurePanel(scenario);
            assertNoRequests();
            backend.ready = true;
            BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.tor_retry).performClick()));
            awaitState(TorController.State.READY);
            settle();
            assertNoRequests();
            BoundedActivityAction.onActivity(scenario, activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                assertEquals(View.VISIBLE, load.getVisibility());
                assertTrue(load.isEnabled());
                assertTrue(load.performClick());
            });
            awaitPage(scenario, 1);
            assertEquals(1, pageRequests.get());
            assertEquals(0, directRequests.get());
        }
        assertListenerCount(0);
    }

    @Test
    public void readyViewerDoesNotReplayPageOrInspectedPostAcrossResumeAndRecreation() {
        installController(4000);
        backend.ready = true;
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitPage(scenario, 1);
            BoundedActivityAction.onActivity(scenario, activity -> webView(activity).evaluateJavascript("sendFixture()", ignored -> { }));
            await("Inspected POST did not reach the controlled client", () -> postRequests.get() == 1);
            assertEquals(POST_BODY, receivedBody.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            assertListenerCount(0);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            scenario.moveToState(Lifecycle.State.RESUMED);
            assertListenerCount(1);
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse("Resume must reapply the JavaScript preference",
                    webView(activity).getSettings().getJavaScriptEnabled()));
            // Repeated starts and observer reattachment must not turn READY into a new navigation.
            onMain(controller::start);
            onMain(controller::start);
            final int beforeDuplicateStatus = backend.probes.get();
            onMain(() -> backend.events.bound());
            await("Duplicate bound event was not revalidated", () -> backend.probes.get() > beforeDuplicateStatus);
            assertEquals(TorController.State.READY, controller.snapshot().state);
            settle();
            assertEquals(1, pageRequests.get());
            assertEquals(1, postRequests.get());
            scenario.recreate();
            assertListenerCount(1);
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            settle();
            assertEquals("Recreation must not silently request the document again", 1, pageRequests.get());
            assertEquals("Recreation must not resend an inspected POST", 1, postRequests.get());
            assertEquals(0, directRequests.get());
        }
        assertListenerCount(0);
    }

    @Test
    public void connectionLossBlocksExistingViewerRequestsAndRecoveryDoesNotReplayThem() {
        installController(4000);
        backend.ready = true;
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitPage(scenario, 1);
            onMain(() -> backend.events.unavailable(false));
            awaitState(TorController.State.FAILED);
            assertEquals(TorController.Failure.UNAVAILABLE, controller.snapshot().failure);
            assertUnavailable();
            final var previousIntercepted = new AtomicInteger();
            BoundedActivityAction.onActivity(scenario, activity -> {
                previousIntercepted.set(interceptedRequests(activity));
                webView(activity).loadUrl("https://purl.invalid/blocked-after-loss");
            });
            awaitUi(scenario, "The blocked request did not reach the real viewer adapter",
                    activity -> interceptedRequests(activity) > previousIntercepted.get());
            settle();
            assertEquals("An unavailable controller must not use its old Tor client", 1, pageRequests.get());
            assertEquals("An unavailable controller must not fall back directly", 0, directRequests.get());
            BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.tor_retry).performClick());
            awaitState(TorController.State.READY);
            settle();
            assertEquals("Checking connectivity must not replay the blocked navigation", 1, pageRequests.get());
            BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.tor_load_page).performClick());
            awaitPage(scenario, 2);
            assertEquals(2, pageRequests.get());
            assertEquals(0, directRequests.get());
        }
        assertListenerCount(0);
    }

    @Test
    public void requestPausedBeforeCreationCannotCrossFailureAndRetry() {
        installController(4000);
        backend.ready = true;
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitPage(scenario, 1);
            settle();
            BoundedActivityAction.onActivity(scenario, activity -> {
                final androidx.appcompat.widget.SwitchCompat debug = activity.findViewById(R.id.enable_debug_switch);
                debug.setChecked(true);
                webView(activity).evaluateJavascript("sendFixture()", ignored -> { });
            });
            awaitUi(scenario, "POST did not pause at the first debugger checkpoint", activity ->
                    activity.findViewById(R.id.action_run).isEnabled());
            awaitUi(scenario, "Paused POST was not registered as owned work", activity -> activeViewerRequests(activity) > 0);
            assertEquals(0, postRequests.get());
            onMain(() -> backend.events.unavailable(false));
            awaitState(TorController.State.FAILED);
            BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.tor_retry).performClick());
            awaitState(TorController.State.READY);
            BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.action_run).performClick());
            awaitUi(scenario, "Old request ownership survived connection recovery", activity -> activeViewerRequests(activity) == 0);
            settle();
            BoundedActivityAction.onActivity(scenario, activity -> {
                final TextView status = activity.findViewById(R.id.status);
                assertFalse("Obsolete request updated the recovered viewer", status.getText().toString().contains("Tor connection changed"));
            });
            assertEquals("Retry must not authorize an old paused POST", 0, postRequests.get());
            assertEquals(1, pageRequests.get());
            assertEquals(0, directRequests.get());
        }
    }

    @Test
    public void startupRecreationAndStoppedViewerDoNotRetainActivityListeners() {
        installController(12000);
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            await("The bound backend was never probed", () -> backend.probes.get() > 0);
            assertEquals("Binding alone must not establish readiness", TorController.State.STARTING,
                    controller.snapshot().state);
            assertUnavailable();
            assertListenerCount(1);
            scenario.recreate();
            assertListenerCount(1);
            assertNoRequests();
            scenario.moveToState(Lifecycle.State.CREATED);
            assertListenerCount(0);
            backend.ready = true;
            awaitState(TorController.State.READY);
            assertNoRequests();
            scenario.moveToState(Lifecycle.State.RESUMED);
            settle();
            assertNoRequests();
            BoundedActivityAction.onActivity(scenario, activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                assertEquals(View.VISIBLE, load.getVisibility());
                assertTrue(load.performClick());
            });
            awaitPage(scenario, 1);
            assertListenerCount(1);
        }
        assertListenerCount(0);
        try (final var reopened = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(reopened)) {
            awaitPage(reopened, 2);
            assertListenerCount(1);
            settle();
            assertEquals("A new explicit viewer launch loads once", 2, pageRequests.get());
        }
        assertListenerCount(0);
        assertEquals("Activity recreation and reopening must reuse the process binding", 1, backend.binds.get());
    }

    private void installController(final long timeoutMs) {
        backend = new FakeBackend();
        final var fixtureClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"purl.invalid".equals(request.url().host())) {
                throw new IOException("Unexpected fixture destination");
            }
            if ("POST".equals(request.method())) {
                final var buffer = new Buffer();
                if (request.body() != null) request.body().writeTo(buffer);
                receivedBody.set(buffer.readUtf8());
                postRequests.incrementAndGet();
                return response(request, "post-received");
            }
            if ("/favicon.ico".equals(request.url().encodedPath())) {
                return response(request, "");
            }
            return response(request, String.format(java.util.Locale.ROOT, HTML, pageRequests.incrementAndGet()));
        }).build();
        controller = new TorController(main, backend, SystemClock::elapsedRealtime,
                new TorController.Timing(timeoutMs, timeoutMs, timeoutMs, 30, 60000), endpoint -> {
                    assertEquals("The verified SOCKS endpoint must select the client", ENDPOINT, endpoint);
                    // Like production, the Tor client proxies through the endpoint (P-028 leases it);
                    // the interceptor still answers before any connection is made.
                    return fixtureClient.newBuilder().proxy(new java.net.Proxy(java.net.Proxy.Type.SOCKS, endpoint)).build();
                });
        previousController = TorController.setInstanceForTests(controller);
    }

    private void assertUnavailable() {
        try {
            controller.requireReadyClient();
            fail("Unavailable Tor must reject governed requests");
        } catch (IOException expected) {
            // Expected gate, before any direct or Tor client is selected.
        }
    }

    private void assertFailurePanel(final ActivityScenario<WebActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_connection_panel).getVisibility());
            final TextView message = activity.findViewById(R.id.tor_connection_message);
            final var reason = controller.snapshot().failure;
            final int messageResource = reason == TorController.Failure.RESTART_REQUIRED
                    ? R.string.tor_restart_required : reason == TorController.Failure.TIMEOUT
                    ? R.string.tor_timeout : R.string.tor_unavailable;
            assertEquals("Startup failure must explain the current state using localized resources",
                    activity.getString(messageResource), message.getText().toString());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_retry).getVisibility());
        });
    }

    private void assertNoRequests() {
        assertEquals(0, pageRequests.get());
        assertEquals(0, postRequests.get());
        assertEquals(0, directRequests.get());
    }

    private void assertListenerCount(final int expected) {
        onMain(() -> assertEquals("Only active Activities may observe the controller", expected,
                controller.listenerCountForTests()));
    }

    private ActivityScenario<WebActivity> launchViewer() {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, FIXTURE_URL);
        final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(intent);
        if (SharedPreferencesUtils.isAppUseJavascript(context)) {
            // Exercise the production informed choice rather than bypassing it in the fixture.
            onView(withId(android.R.id.button2)).perform(click());
        }
        return scenario;
    }

    private static WebView webView(final WebActivity activity) {
        return activity.findViewById(R.id.activity_web_view);
    }

    private static int interceptedRequests(final WebActivity activity) {
        final TextView counter = activity.findViewById(R.id.request_counter_value);
        return Integer.parseInt(counter.getText().toString());
    }

    private static int activeViewerRequests(final WebActivity activity) {
        try {
            final var field = WebActivity.class.getDeclaredField("requestScope");
            field.setAccessible(true);
            final var scope = field.get(activity);
            final var count = scope.getClass().getDeclaredMethod("activeCount");
            count.setAccessible(true);
            return (Integer) count.invoke(scope);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private void awaitPage(final ActivityScenario<WebActivity> scenario, final int expectedRequests) {
        awaitUi(scenario, "Controlled document did not finish through the Tor-selected client", activity ->
                pageRequests.get() >= expectedRequests && webView(activity).getProgress() == 100
                        && ("tor-fixture-" + expectedRequests).equals(webView(activity).getTitle()));
    }

    private void awaitState(final TorController.State state) {
        await("Controller did not reach " + state, () -> controller.snapshot().state == state);
    }

    private static void awaitUi(final ActivityScenario<WebActivity> scenario, final String message,
                                final java.util.function.Predicate<WebActivity> condition) {
        final var success = new AtomicBoolean();
        await(message, () -> {
            BoundedActivityAction.onActivity(scenario, activity -> success.set(condition.test(activity)));
            return success.get();
        });
    }

    private static void await(final String message, final BooleanSupplier condition) {
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(25);
        }
        assertTrue(message, condition.getAsBoolean());
    }

    private static void onMain(final Runnable runnable) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(runnable);
    }

    private static void settle() {
        SystemClock.sleep(500);
        // Ongoing rendering is not a request-completion condition; UI checks use bounded dispatch.
    }

    private static Response response(final Request request, final String html) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                .header("Cache-Control", "no-store")
                .body(ResponseBody.create(MediaType.parse("text/html"), html)).build();
    }

    private static final class FakeBackend implements TorController.Backend {
        private volatile TorController.BackendEvents events;
        private volatile boolean ready;
        private volatile boolean block;
        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);
        private final AtomicInteger binds = new AtomicInteger();
        private final AtomicInteger probes = new AtomicInteger();
        private final AtomicInteger active = new AtomicInteger();
        private final AtomicInteger maxConcurrent = new AtomicInteger();

        @Override
        public void bind(final TorController.BackendEvents events) {
            this.events = events;
            binds.incrementAndGet();
            events.bound();
        }

        @Override
        public TorController.ProbeResult probe() {
            probes.incrementAndGet();
            maxConcurrent.accumulateAndGet(active.incrementAndGet(), Math::max);
            entered.countDown();
            try {
                if (block) {
                    // Model a native call that ignores Java interruption, then returns stale readiness.
                    while (release.getCount() != 0) {
                        try {
                            release.await();
                        } catch (InterruptedException ignored) { }
                    }
                }
                return ready ? TorController.ProbeResult.ready(ENDPOINT)
                        : TorController.ProbeResult.waitingForControl();
            } finally {
                active.decrementAndGet();
            }
        }
    }
}
