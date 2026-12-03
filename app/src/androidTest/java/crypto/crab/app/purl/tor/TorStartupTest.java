package crypto.crab.app.purl.tor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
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
import crypto.crab.app.purl.ui.web.ViewerDeviceDisclosures;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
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
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
    private static final String ONION_URL = "http://" + ONION + "/tor-fixture?exact=one&second=two";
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
    private NativeFormProxyCoordinator previousCoordinator, ownedCoordinator;
    private boolean coordinatorReplaced;
    private final java.util.List<ActivityScenario<WebActivity>> ownedScenarios = new java.util.ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger directRequests = new AtomicInteger();
    private final AtomicInteger pageRequests = new AtomicInteger();
    private final AtomicInteger postRequests = new AtomicInteger();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.util.Log.i("P053TorStartupCell", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
        previousTor = SharedPreferencesUtils.isAppUseTor(context);
        previousJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        onMain(() -> previousCoordinator = coordinatorInstance());
        awaitInactive(previousCoordinator, "Previous coordinator must retire before a controlled fixture");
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
        final var failures = new java.util.ArrayList<Throwable>();
        for (final var scenario : ownedScenarios) try {
            if (scenario.getState() != Lifecycle.State.DESTROYED) {
                BoundedActivityAction.onActivity(scenario, WebActivity::finish);
                scenario.close();
            }
            assertEquals(Lifecycle.State.DESTROYED, scenario.getState());
        } catch (Throwable failure) { failures.add(failure); }
        if (backend != null) backend.release.countDown();
        try {
            if (coordinatorReplaced) {
                if (ownedCoordinator == null) onMain(() -> ownedCoordinator = coordinatorInstance());
                awaitInactive(ownedCoordinator, "Original proxy and broker must retire before fixture restoration");
                for (final var scenario : ownedScenarios) assertEquals(Lifecycle.State.DESTROYED, scenario.getState());
                onMain(() -> {
                    assertTrue(inactive(previousCoordinator)); assertTrue(inactive(ownedCoordinator));
                    swapCoordinator(ownedCoordinator, previousCoordinator);
                });
            } else onMain(() -> assertSame(previousCoordinator, coordinatorInstance()));
            if (controller != null) {
                onMain(() -> {
                    assertSame(controller, staticField(TorController.class, "instance"));
                    assertEquals("No observer remains after original Activities/proxy/runtime retirement", 0, controller.listenerCountForTests());
                    controller.closeForTests();
                });
                assertSame(controller, TorController.setInstanceForTests(previousController));
            }
            if (directClientField != null) directClientField.set(null, previousDirectClient);
            SharedPreferencesUtils.setAppUseTor(context, previousTor);
            SharedPreferencesUtils.setAppUseJavascript(context, previousJavaScript);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
        } catch (Throwable failure) { failures.add(failure); } // Never overwrite an unresolved owner.
        if (!failures.isEmpty()) {
            final var failure = new AssertionError("Controlled startup fixture cleanup failed closed");
            for (final var cause : failures) failure.addSuppressed(cause);
            throw failure;
        }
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
    public void viewerCapabilitiesAndLifecycleDoNotReplayPageOrPost() {
        installController(4000);
        backend.ready = true;
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitPage(scenario, 1);
            final boolean scripts = scriptsSupported(scenario, "lifecycle");
            final int expectedPosts = scripts ? 1 : 0;
            if (scripts) {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(webView(activity).getSettings().getJavaScriptEnabled());
                    webView(activity).evaluateJavascript("sendFixture()", ignored -> { });
                });
                await("Inspected POST did not reach the controlled client", () -> postRequests.get() == 1);
                assertEquals(POST_BODY, receivedBody.get());
            } else assertEquals(0, postRequests.get());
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
            assertEquals(expectedPosts, postRequests.get());
            final var previousView = new AtomicReference<WebView>();
            BoundedActivityAction.onActivity(scenario, activity -> previousView.set(webView(activity)));
            scenario.recreate();
            assertListenerCount(1);
            prepareEmptyAfterRecreation(scenario, previousView.get());
            settle();
            assertEquals("Recreation must not silently request the document again", 1, pageRequests.get());
            assertEquals("Recreation must not send or resend a POST", expectedPosts, postRequests.get());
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
            final var previousView = new AtomicReference<WebView>();
            BoundedActivityAction.onActivity(scenario, activity -> previousView.set(webView(activity)));
            onMain(() -> backend.events.unavailable(false));
            awaitState(TorController.State.FAILED);
            assertEquals(TorController.Failure.UNAVAILABLE, controller.snapshot().failure);
            assertUnavailable();
            final var previousIntercepted = new AtomicInteger();
            awaitUi(scenario, "The stale renderer must actually retire", activity -> webView(activity) == null
                    && previousView.get().getParent() == null);
            assertFailurePanel(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                previousIntercepted.set(interceptedRequests(activity));
                showDebuggerControls(activity).setChecked(true);
                final View reload = activity.findViewById(R.id.action_reload_command);
                assertTrue("Reload is visible in Inspect", reload.isShown());
                assertTrue("The completed document enables Reload", reload.isEnabled());
                assertTrue("Visible Reload dispatches its actual action", reload.performClick());
            });
            settle();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals("Unavailable Reload is refused before request admission", previousIntercepted.get(), interceptedRequests(activity));
                assertEquals(0, activeViewerRequests(activity));
                ((androidx.appcompat.widget.SwitchCompat) activity.findViewById(R.id.enable_debug_switch)).setChecked(false);
            });
            assertEquals("An unavailable controller must not use its old Tor client", 1, pageRequests.get());
            assertEquals("An unavailable controller must not fall back directly", 0, directRequests.get());
            BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.tor_retry).performClick());
            awaitState(TorController.State.READY);
            awaitFreshScriptsOffLease(scenario, previousView.get());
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
            final boolean scripts = scriptsSupported(scenario, "paused_request");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final androidx.appcompat.widget.SwitchCompat debug = showDebuggerControls(activity);
                debug.setChecked(true);
                if (scripts) webView(activity).evaluateJavascript("sendFixture()", ignored -> { });
            });
            if (!scripts) {
                awaitUi(scenario, "The open debugger exposes its Reload command", activity -> {
                    final var reload = activity.findViewById(R.id.action_reload_command);
                    return reload.isShown() && reload.isEnabled();
                });
                BoundedActivityAction.onActivity(scenario,
                        activity -> assertTrue(activity.findViewById(R.id.action_reload_command).performClick()));
            }
            awaitUi(scenario, "The explicitly authorized request did not pause at its first checkpoint", activity ->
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

    @Test public void onionOpenWithOrdinaryTorOffStartsOnlyAfterCurrentConfirmation() {
        assertFreshOnionOpen(false, false);
    }

    @Test public void onionOpenWithOrdinaryTorOnRejectsOldRecreatedConfirmation() {
        assertFreshOnionOpen(true, true);
    }

    private void assertFreshOnionOpen(final boolean preference, final boolean recreate) {
        SharedPreferencesUtils.setAppUseTor(context, preference);
        installController(4000, ONION);
        backend.ready = true;
        try (final var scenario = launchOnion();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitOnionDialog(scenario);
            assertEquals(0, backend.binds.get()); assertEquals(0, backend.probes.get());
            onMain(() -> assertFalse(controller.hasStarted())); assertNoRequests();
            if (recreate) {
                final var previous = new AtomicReference<WebActivity>();
                final var oldOpen = new AtomicReference<View>();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    previous.set(activity);
                    oldOpen.set(onionDialog(activity).getButton(android.content.DialogInterface.BUTTON_POSITIVE));
                });
                scenario.recreate();
                awaitOnionDialog(scenario);
                assertTrue("The old confirmation's Activity was actually destroyed", previous.get().isDestroyed());
                onMain(() -> oldOpen.get().performClick());
                settle();
                assertEquals("An old dialog cannot authorize a new backend binding", 0, backend.binds.get());
                assertEquals(0, backend.probes.get());
                onMain(() -> assertFalse(controller.hasStarted())); assertNoRequests();
                awaitOnionDialog(scenario);
            }
            BoundedActivityAction.onActivity(scenario, activity -> assertTrue(onionDialog(activity)
                    .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()));
            awaitState(TorController.State.READY); awaitPage(scenario, 1); settle();
            assertEquals("Only current Open starts the controlled backend once", 1, backend.binds.get());
            assertEquals(1, pageRequests.get()); assertEquals(0, directRequests.get()); assertEquals(0, postRequests.get());
            assertEquals(preference, SharedPreferencesUtils.isAppUseTor(context));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(ONION_URL, webView(activity).getUrl());
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(onionDialogShowing(activity));
            });
        }
    }

    @Test public void onionReusesReadyTorWithoutAnotherBindingOrDestinationReplay() throws Exception {
        installController(4000, ONION); backend.ready = true;
        onMain(controller::start); awaitState(TorController.State.READY);
        final var route = controller.requireReadyRoute(); onMain(() -> assertTrue(controller.hasStarted()));
        assertEquals(1, backend.binds.get()); assertNoRequests();
        try (final var scenario = launchOnion();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitPage(scenario, 1); settle();
            assertEquals(1, pageRequests.get()); assertEquals(0, directRequests.get()); assertEquals(0, postRequests.get());
            assertEquals(1, backend.binds.get()); assertTrue(controller.isCurrent(route));
            assertTrue(SharedPreferencesUtils.isAppUseTor(context));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(ONION_URL, webView(activity).getUrl());
                assertFalse(onionDialogShowing(activity));
            });
        }
    }

    @Test public void onionCancelWithOrdinaryTorOffPreservesReadyEngineAndSendsNothing() throws Exception {
        SharedPreferencesUtils.setAppUseTor(context, false);
        installController(4000, ONION); backend.ready = true;
        onMain(controller::start); awaitState(TorController.State.READY);
        final var route = controller.requireReadyRoute();
        final var actual = new AtomicReference<WebActivity>();
        try (final var scenario = launchOnion()) {
            awaitOnionDialog(scenario); assertNoRequests();
            BoundedActivityAction.onActivity(scenario, activity -> {
                actual.set(activity);
                assertTrue(onionDialog(activity).getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick());
            });
            await("Cancel must destroy the current viewer", () -> actual.get().isDestroyed()); settle();
            assertNoRequests(); assertEquals(1, backend.binds.get());
            assertEquals(TorController.State.READY, controller.snapshot().state);
            assertTrue(controller.isCurrent(route));
            assertFalse(SharedPreferencesUtils.isAppUseTor(context));
        }
    }

    private ActivityScenario<WebActivity> launchOnion() {
        final var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONION_URL));
        ownedScenarios.add(scenario);
        return scenario;
    }

    private void awaitOnionDialog(final ActivityScenario<WebActivity> scenario) {
        awaitUi(scenario, "Current onion Open/Cancel disclosure must be visible", activity -> {
            final var dialog = onionDialog(activity);
            if (dialog == null || !dialog.isShowing()) return false;
            // the exact destination, the required Tor route, the complete warning and both answers (P-054 cycle 8 composition)
            final String missing = crypto.crab.app.purl.OnionDisclosure.problem(activity, dialog, ONION_URL, true);
            if ("destination not visible".equals(missing) || "answers not shown".equals(missing)) return false;
            assertNull("onion disclosure: " + missing, missing);
            return true;
        });
    }

    private static androidx.appcompat.app.AlertDialog onionDialog(final WebActivity activity) {
        try {
            final var field = WebActivity.class.getDeclaredField("onionOverrideDialog"); field.setAccessible(true);
            return (androidx.appcompat.app.AlertDialog) field.get(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static boolean onionDialogShowing(final WebActivity activity) {
        final var dialog = onionDialog(activity); return dialog != null && dialog.isShowing();
    }

    private void installController(final long timeoutMs) { installController(timeoutMs, "purl.invalid"); }

    private void installController(final long timeoutMs, final String fixtureHost) {
        backend = new FakeBackend();
        final var fixtureClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!fixtureHost.equals(request.url().host())) {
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
        onMain(() -> {
            assertTrue("Replace only a fully inactive original coordinator", inactive(previousCoordinator));
            swapCoordinator(previousCoordinator, null);
            coordinatorReplaced = true;
            ownedCoordinator = NativeFormProxyCoordinator.getInstance(context);
            assertEquals("Production proxy backend is retained", "AndroidBackend", field(ownedCoordinator, "backend").getClass().getSimpleName());
            assertSame("The fixture owns its exact captured controller", controller,
                    field(field(ownedCoordinator, "source"), "controller"));
        });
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
        onMain(() -> {
            final int transportObserver = ownedCoordinator != null && field(ownedCoordinator,"transportObservation") != null ? 1 : 0;
            assertEquals("Exact active Activities plus the original owned transport observer", expected + transportObserver,
                    controller.listenerCountForTests());
        });
    }

    private ActivityScenario<WebActivity> launchViewer() {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, FIXTURE_URL);
        final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(intent);
        ownedScenarios.add(scenario); // Track before any dialog/assertion can fail.
        if (SharedPreferencesUtils.isAppUseJavascript(context)) {
            awaitUi(scenario, "Current script choice or actual provider refusal", activity -> {
                if (webView(activity) == null) return false;
                if (!(boolean) field(activity, "torScriptsContainable")) {
                    assertScriptsUnavailable(activity);
                    return true;
                }
                final var dialog = (androidx.appcompat.app.AlertDialog) field(activity, "torJavaScriptDialog");
                if (dialog == null || !dialog.isShowing()) return false;
                assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick());
                return true;
            });
        }
        return scenario;
    }

    private boolean scriptsSupported(ActivityScenario<WebActivity> scenario,String use) {
        final var supported = new AtomicBoolean();
        BoundedActivityAction.onActivity(scenario, activity -> {
            supported.set((boolean) field(activity, "torScriptsContainable"));
            final boolean documentStart = androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT);
            if (supported.get()) {
                assertTrue(documentStart);
                assertTrue(webView(activity).getSettings().getJavaScriptEnabled());
            } else assertScriptsUnavailable(activity);
            final String report = "script_case=" + use + ",containable=" + supported.get()
                    + ",documentStart=" + documentStart + ",sdk=" + android.os.Build.VERSION.SDK_INT;
            android.util.Log.i("P053TorStartup", report);
            final var status = new android.os.Bundle(); status.putString("p053_tor_startup", report);
            InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
        });
        if (!supported.get()) ViewerDeviceDisclosures.assertLoadedUnsupportedScripts(
                action -> BoundedActivityAction.onActivity(scenario, action));
        return supported.get();
    }

    private void prepareEmptyAfterRecreation(ActivityScenario<WebActivity> scenario,WebView previous) {
        final var recovery = new AtomicBoolean();
        awaitUi(scenario, "Recreation must expose a fresh owner or explicit recovery", activity -> {
            assertTrue("The original view was removed during destruction", previous.getParent() == null);
            final var retry = activity.findViewById(R.id.tor_retry);
            if (retry.isShown() && retry.isEnabled()) { recovery.set(true); return true; }
            final var view = webView(activity);
            return view != null && (boolean) field(activity,"nativeFormsReady");
        });
        if (recovery.get()) BoundedActivityAction.onActivity(scenario, activity -> {
            final var retry = activity.findViewById(R.id.tor_retry);
            assertTrue(retry.isShown()); assertTrue(retry.isEnabled()); assertTrue(retry.performClick());
        });
        awaitFreshScriptsOffLease(scenario, previous);
        BoundedActivityAction.onActivity(scenario, activity -> {
            if (!(boolean) field(activity, "torScriptsContainable")) {
                ViewerDeviceDisclosures.assertInlineTorScriptNotice(activity, R.string.tor_javascript_unavailable);
            }
        });
    }

    private void awaitFreshScriptsOffLease(ActivityScenario<WebActivity> scenario,WebView previous) {
        awaitUi(scenario, "Explicit recovery prepares a fresh scripts-off lease without visiting", activity -> {
            final var view = webView(activity); final var owner = field(activity,"renderer");
            if (view == null || owner == null) return false;
            final var lease = (NativeFormProxyCoordinator.RouteLease) field(owner,"lease");
            final var load = activity.findViewById(R.id.tor_load_page);
            if (lease == null || !lease.isCurrent() || !ownedCoordinator.isRouteReady(view,lease)
                    || !load.isShown() || !load.isEnabled()) return false;
            assertTrue(view != previous);
            assertFalse(view.getSettings().getJavaScriptEnabled());
            return true;
        });
    }

    private static void assertScriptsUnavailable(WebActivity activity) {
        assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
        final var notice = (TextView) activity.findViewById(R.id.tor_javascript_notice);
        assertEquals(activity.getString(R.string.tor_javascript_unavailable), notice.getText().toString());
        final var dialog = (androidx.appcompat.app.AlertDialog) field(activity, "torJavaScriptDialog");
        assertTrue(dialog == null || !dialog.isShowing());
    }

    private static Object field(Object owner,String name) {
        try { final var field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(owner); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static Object staticField(Class<?> owner,String name) {
        try { final var field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(null); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static NativeFormProxyCoordinator coordinatorInstance() {
        return (NativeFormProxyCoordinator) staticField(NativeFormProxyCoordinator.class,"instance");
    }
    private static void swapCoordinator(NativeFormProxyCoordinator expected,NativeFormProxyCoordinator replacement) {
        assertSame(expected, coordinatorInstance());
        try {
            final var swap = NativeFormProxyCoordinator.class.getDeclaredMethod("setInstanceForTests",NativeFormProxyCoordinator.class);
            swap.setAccessible(true); assertSame(expected, swap.invoke(null,replacement));
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static boolean inactive(NativeFormProxyCoordinator value) {
        if (value == null) return true;
        final var runtime = field(value,"runtime");
        return value.availability() == NativeFormProxyCoordinator.Availability.IDLE
                && "IDLE".equals(field(value,"state").toString())
                && ((java.util.IdentityHashMap<?,?>) field(value,"members")).isEmpty()
                && ((java.util.IdentityHashMap<?,?>) field(value,"observations")).isEmpty()
                && Boolean.TRUE.equals(field(value,"proxyCleared")) && Boolean.FALSE.equals(field(value,"draining"))
                && Boolean.FALSE.equals(field(value,"fixedMode")) && field(value,"transportObservation") == null
                && field(value,"runtimeToken") == null && "EMPTY".equals(field(runtime,"state").toString())
                && Boolean.FALSE.equals(field(runtime,"inFlight")) && field(runtime,"token") == null;
    }
    private static void awaitInactive(NativeFormProxyCoordinator value,String message) {
        final var done = new AtomicBoolean();
        await(message,() -> { onMain(() -> done.set(inactive(value))); return done.get(); });
    }

    private static WebView webView(final WebActivity activity) {
        return activity.findViewById(R.id.activity_web_view);
    }

    private static androidx.appcompat.widget.SwitchCompat showDebuggerControls(WebActivity activity) {
        final var advanced = activity.findViewById(R.id.advanced_layout);
        if (advanced.getVisibility() != View.VISIBLE) {
            final var toggle = activity.findViewById(R.id.advanced);
            assertTrue("Advanced control is visible", toggle.isShown());
            assertTrue(toggle.performClick());
        }
        assertEquals(View.VISIBLE, advanced.getVisibility());
        final var debug = (androidx.appcompat.widget.SwitchCompat) activity.findViewById(R.id.enable_debug_switch);
        assertTrue("Debugger switch is actually shown", debug.isShown());
        return debug;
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
        try {
            await(message, () -> {
                BoundedActivityAction.onActivity(scenario, activity -> success.set(condition.test(activity)));
                return success.get();
            });
        } catch (RuntimeException | Error failure) {
            final var snapshot = new AtomicReference<>("state_unavailable");
            try {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final var view = webView(activity); final var coordinator = coordinatorInstance();
                    final var load = activity.findViewById(R.id.tor_load_page); final var retry = activity.findViewById(R.id.tor_retry);
                    snapshot.set("renderer=" + (field(activity,"renderer") != null) + ",view=" + (view != null)
                            + ",nativeReady=" + field(activity,"nativeFormsReady") + ",nativeFailure=" + field(activity,"nativeFormsFailure")
                            + ",needsLoad=" + field(activity,"needsExplicitLoad") + ",initialPending=" + field(activity,"initialNavigationPending")
                            + ",load=" + load.isShown() + "/" + load.isEnabled() + ",retry=" + retry.isShown() + "/" + retry.isEnabled()
                            + ",proxy=" + (coordinator == null ? "none" : coordinator.availability()));
                });
            } catch (Throwable unavailable) { failure.addSuppressed(unavailable); }
            throw new AssertionError(message + "; " + snapshot.get(),failure);
        }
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
        assertFalse(Looper.myLooper() == Looper.getMainLooper());
        final var task = new java.util.concurrent.FutureTask<Void>(() -> { runnable.run(); return null; });
        final var handler = new Handler(Looper.getMainLooper());
        assertTrue(handler.post(task));
        try { task.get(5,TimeUnit.SECONDS); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
        catch (java.util.concurrent.ExecutionException failure) {
            if (failure.getCause() instanceof Error error) throw error;
            if (failure.getCause() instanceof RuntimeException error) throw error;
            throw new AssertionError(failure.getCause());
        } catch (java.util.concurrent.TimeoutException failure) { throw new AssertionError("Bounded fixture UI action timed out",failure); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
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
