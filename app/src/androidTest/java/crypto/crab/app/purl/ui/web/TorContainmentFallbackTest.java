package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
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

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * P-028 provider fallbacks and route recovery with a simulated proxy backend. The Tor client
 * answers in-process and counts every request, so "nothing loads" is observable without a network.
 */
@RunWith(AndroidJUnit4.class)
public class TorContainmentFallbackTest {
    private static final String URL = "https://purl.invalid/tor-page";
    private static final InetSocketAddress ENDPOINT = new InetSocketAddress("127.0.0.1", 19050);
    private static final String HTML = "<!doctype html><html><head><title>tor-page</title>"
            // WebView 83 requested /favicon.ico with an empty data URI. Use a valid
            // transparent 16x16 PNG to keep the network receipt assertions exact.
            + "<link rel='icon' type='image/png' sizes='16x16' href='data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAYAAAAf8/9hAAAAEklEQVR4nGNgGAWjYBSMAggAAAQQAAFVN1rQAAAAAElFTkSuQmCC"
            + "'></head><body>Tor page</body></html>";

    private Context context;
    private boolean oldTor, oldJs;
    private TorFixtureController tor;
    private NativeFormProxyCoordinator previous;
    private FakeBackend backend;
    private NativeFormProxyCoordinator coordinator;
    private WebView competingOwner;
    private final AtomicBoolean cleanupRechecked = new AtomicBoolean();
    private final AtomicInteger requests = new AtomicInteger();
    private volatile CountDownLatch heldPage;
    private final AtomicInteger mainRequests = new AtomicInteger();
    private final java.util.concurrent.ConcurrentLinkedQueue<String> observedRequests = new java.util.concurrent.ConcurrentLinkedQueue<>();

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseTor(context, true);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            observedRequests.add(chain.request().method() + " " + chain.request().url().encodedPath());
            requests.incrementAndGet();
            if ("GET".equals(chain.request().method()) && URL.equals(chain.request().url().toString())) {
                final var gate = heldPage;
                mainRequests.incrementAndGet();
                if (gate != null) {
                    try {
                        if (!gate.await(50, TimeUnit.SECONDS)) throw new java.io.IOException("Held page deadline");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new java.io.IOException(interrupted);
                    }
                }
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"), HTML)).build();
        }).build();
        // Like production, the Tor client proxies through the endpoint that P-028 leases.
        tor = new TorFixtureController(ENDPOINT, endpoint -> client.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).build());
        backend = new FakeBackend();
        onMain(() -> {
            previous = NativeFormProxyCoordinator.getInstance();
            assertEquals("Only an idle process coordinator may be replaced", NativeFormProxyCoordinator.Availability.IDLE, previous.availability());
            coordinator = new NativeFormProxyCoordinator(backend);
            NativeFormProxyCoordinator.setInstanceForTests(coordinator);
        });
    }

    @After public void tearDown() {
        try {
            if (coordinator != null) {
                onMain(() -> { destroyCompetingOwner(); backend.stall = false; backend.completeHeldApply(); });
                awaitFixtureRetirement();
                onMain(() -> {
                    assertSame(coordinator, NativeFormProxyCoordinator.getInstance());
                    NativeFormProxyCoordinator.setInstanceForTests(previous);
                });
            }
        } finally {
            TorBrowserContainment.documentStartUnsupportedForTests = false;
            if (tor != null) tor.close();
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        }
    }

    @Test public void unsupportedProxyOverrideBlocksTorViewerWithoutAnyRequest() throws Exception {
        backend.supported = false;
        try (final var scenario = launch()) {
            awaitMessage(scenario, R.string.tor_route_unsupported);
            SystemClock.sleep(1000);
            assertEquals("Unsupported route must not load anything", 0, requests.get());
            scenario.onActivity(activity -> {
                final View retry = activity.findViewById(R.id.tor_retry);
                assertEquals(View.VISIBLE, retry.getVisibility());
                assertTrue(retry.performClick());
            });
            awaitMessage(scenario, R.string.tor_route_unsupported);
            SystemClock.sleep(500);
            assertEquals("Retry cannot bypass an unsupported route", 0, requests.get());
        }
    }

    @Test public void missingDocumentStartScriptsKeepTorScriptsOffWithExplanation() throws Exception {
        TorBrowserContainment.documentStartUnsupportedForTests = true;
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch()) {
            await(scenario, activity -> "tor-page".equals(web(activity).getTitle()), "Tor page with scripts off");
            scenario.onActivity(activity -> {
                assertFalse("Scripts stay off when WebRTC cannot be removed", web(activity).getSettings().getJavaScriptEnabled());
                assertEquals(activity.getString(R.string.tor_javascript_unavailable),
                        ((TextView) activity.findViewById(R.id.tor_javascript_notice)).getText().toString());
                assertEquals("No script choice is offered", View.GONE, activity.findViewById(R.id.tor_javascript_choice).getVisibility());
            });
            assertTrue(requests.get() > 0);
        }
    }

    @Test public void busyRouteReleasedWhileBackgroundedNeedsExplicitLoadAfterResume() throws Exception {
        final var heldLease = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
        final var refused = new AtomicReference<NativeFormProxyCoordinator.Failure>();
        onMain(() -> {
            competingOwner = new WebView(context);
            coordinator.acquire(competingOwner, NativeRouteIdentity.direct(), new NativeFormProxyCoordinator.RouteCallback() {
                @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) { heldLease.set(lease); }
                @Override public void failed(NativeFormProxyCoordinator.Failure reason) { refused.set(reason); }
                @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) { refused.set(reason); }
            });
        });
        awaitCoordinator(NativeFormProxyCoordinator.Availability.READY, "Actual fixed Direct cohort ready", () -> heldLease.get() != null);
        onMain(() -> { assertEquals(null, refused.get()); assertTrue(heldLease.get() != null);
            assertTrue(coordinator.isRouteReady(competingOwner, heldLease.get())); });
        try (final var scenario = launch()) {
            awaitMessage(scenario, R.string.viewer_route_conflict);
            await(scenario, activity -> !activity.hasRendererForTests() && activity.findViewById(R.id.tor_retry).isShown(),
                    "Failed conflicting candidate destroyed before recovery");
            SystemClock.sleep(500);
            assertEquals(0, requests.get());
            onMain(() -> assertTrue("Candidate cannot evict the fixed Direct owner", heldLease.get().isCurrent()));
            scenario.moveToState(Lifecycle.State.CREATED);
            onMain(this::destroyCompetingOwner);
            awaitCoordinator(NativeFormProxyCoordinator.Availability.IDLE, "Other owner destroyed, cleared and stopped");
            scenario.moveToState(Lifecycle.State.RESUMED);
            retryThenAwaitExplicitLoadWithoutRequests(scenario);
        }
    }

    @Test public void routeTimeoutRecoveredOnResumeNeedsExplicitLoad() throws Exception {
        backend.stall = true;
        try (final var scenario = launch()) {
            // Keep the production10s operation timeout; failed ownership must actually be destroyed.
            awaitMessage(scenario, R.string.tor_route_failed, 30000);
            await(scenario, activity -> !activity.hasRendererForTests() && activity.findViewById(R.id.tor_retry).isShown(),
                    "Timed-out pending renderer destroyed");
            assertEquals(0, requests.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            onMain(() -> { backend.stall = false; backend.completeHeldApply(); });
            awaitCoordinator(NativeFormProxyCoordinator.Availability.IDLE, "Late apply cleared after actual destroy");
            scenario.moveToState(Lifecycle.State.RESUMED);
            retryThenAwaitExplicitLoadWithoutRequests(scenario);
        }
    }

    /** Approved P049: imported local bytes neither acquire an online route nor depend on its readiness. */
    @Test public void localArchiveNeverAcquiresRouteAcrossControllerFailureAndRecovery() throws Exception {
        backend.supported = false; backend.stall = true;
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        tor.markUnavailable();
        try (final var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                try {
                    final var callback = WebViewExportActivity.class.getDeclaredMethod("handleImportArchiveFileResult",
                            androidx.activity.result.ActivityResult.class);
                    callback.setAccessible(true);
                    callback.invoke(activity, new androidx.activity.result.ActivityResult(android.app.Activity.RESULT_OK,
                            new Intent().setData(crypto.crab.app.purl.tor.ArchiveFixtureProvider.URI)));
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            await(scenario, activity -> "Archive fixture".equals(web(activity).getTitle()), "Archive rendered with unavailable Tor and unsupported proxy");
            assertLocalArchiveWithoutOnlineRoute(scenario);
            tor.recover();
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            await(scenario, activity -> "Archive fixture".equals(web(activity).getTitle()), "Local archive retained after controller recovery and resume");
            assertLocalArchiveWithoutOnlineRoute(scenario);
            assertEquals("Neither import nor controller recovery sends a destination request", 0, requests.get());
        }
    }

    private void assertLocalArchiveWithoutOnlineRoute(ActivityScenario<WebActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertFalse("Archive scripts remain off despite global on preference", web(activity).getSettings().getJavaScriptEnabled());
            assertTrue(web(activity).getSettings().getBlockNetworkLoads());
            assertEquals("No online route operation for local bytes", 0, backend.applies.get());
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE, coordinator.availability());
            assertEquals(View.GONE, activity.findViewById(R.id.tor_connection_panel).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.tor_retry).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.tor_load_page).getVisibility());
        });
        assertEquals(0, requests.get());
    }

    private void retryThenAwaitExplicitLoadWithoutRequests(ActivityScenario<WebActivity> scenario) {
        await(scenario, activity -> !activity.hasRendererForTests() && activity.findViewById(R.id.tor_retry).isShown(),
                "Resume offers explicit Retry for the destroyed candidate");
        SystemClock.sleep(500); assertEquals("Resume does not replay", 0, requests.get());
        BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.tor_retry).performClick()));
        awaitExplicitLoadWithoutRequests(scenario);
    }

    private void destroyCompetingOwner() {
        if (competingOwner == null) return;
        competingOwner.destroy();
        coordinator.releaseAfterDestroy(competingOwner);
        competingOwner = null;
    }

    private void awaitCoordinator(NativeFormProxyCoordinator.Availability expected, String what) {
        awaitCoordinator(expected, what, () -> true);
    }

    private void awaitCoordinator(NativeFormProxyCoordinator.Availability expected, String what, java.util.function.BooleanSupplier callbackReady) {
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        final var actual = new AtomicReference<NativeFormProxyCoordinator.Availability>();
        do {
            onMain(() -> actual.set(coordinator.availability()));
            if (actual.get() == expected && callbackReady.getAsBoolean()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(what + " did not happen within10000ms; state=" + actual.get());
    }

    @Test public void tappedTorLinkAndRedirectKeepTheOriginalRendererAndWaitAction() throws Exception {
        // Use the owned TLS origin so the response passes through the production redirect adapter.
        tor.close();
        tor = null;
        final var release = new CountDownLatch(1);
        final var held = new AtomicBoolean();
        final var trace = new TorRedirectTrace();
        try (var origin = new ArchivePolicyFixture(trace);
             var socks = new ViewerOwnedSocksFixture(origin.url("/"),
                     (host, port) -> trace.event("refused non-owned target port=" + port), trace)) {
            // WebView 83 and 133 can still fetch /favicon.ico despite the inline icon.
            // These two pages need only data images. Keep every wire receipt observable.
            final String redirectPage = HTML.replace("<head>",
                    "<head><meta http-equiv='Content-Security-Policy' content='img-src data:'>");
            origin.html("/tor-page", redirectPage.replace("Tor page", "<a href='/linked' "
                    + "style='display:block;height:100vh'>Tor page</a>"));
            origin.html("/linked", "");
            origin.html("/landed", redirectPage.replace("tor-page", "landed"));
            tor = new TorFixtureController(socks.endpoint(), endpoint -> origin.client.newBuilder()
                    .proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).followRedirects(true)
                    .callTimeout(20, TimeUnit.SECONDS).addNetworkInterceptor(chain -> {
                        final var path = chain.request().url().encodedPath();
                        trace.event("adapter " + path + " client=" + chain.connection().socket().getLocalPort()
                                + " proxy=" + chain.connection().route().proxy().type());
                        final var response = chain.proceed(chain.request());
                        if (path.equals("/linked"))
                            return response.newBuilder().code(302).message("Found").header("Location", "/landed").build();
                        if (path.equals("/landed")) {
                            held.set(true);
                            try {
                                if (!release.await(15, TimeUnit.SECONDS)) throw new java.io.IOException("Held redirect");
                            } catch (InterruptedException interrupted) {
                                Thread.currentThread().interrupt();
                                throw new java.io.IOException(interrupted);
                            }
                        }
                        return response;
                    }).build());
            try (var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, origin.url("/tor-page")));
                 var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                await(scenario, a -> web(a) != null && web(a).isShown() && web(a).getContentHeight() > 0
                        && "tor-page".equals(web(a).getTitle()) && !a.viewerPageLoading(), "Initial linked Tor page");
                final var original = new AtomicReference<WebView>();
                final var bounds = new android.graphics.Rect();
                try {
                    BoundedActivityAction.onActivity(scenario, a -> {
                        original.set(web(a));
                        assertTrue(web(a).getGlobalVisibleRect(bounds));
                    });
                    trace.event("tap");
                    final long down = SystemClock.uptimeMillis();
                    for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                        final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                                bounds.centerX(), bounds.centerY(), 0);
                        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(event); }
                        finally { event.recycle(); }
                        SystemClock.sleep(60);
                    }
                    await(scenario, a -> held.get() && pageWaitShown(a, R.string.viewer_opening, "127.0.0.1")
                            && web(a) == original.get(), "Redirect held with original page visible");
                } finally {
                    trace.event("release redirect");
                    release.countDown();
                }
                await(scenario, a -> web(a) == original.get() && origin.url("/landed").equals(web(a).getUrl())
                        && "landed".equals(web(a).getTitle()) && !a.viewerPageLoading()
                        && !a.findViewById(R.id.viewer_slow_load).isShown(), "Redirect target completed");
                trace.event("landed complete");
                final var expected = java.util.List.of("GET /tor-page", "GET /linked", "GET /landed");
                try {
                    assertEquals(expected, origin.receipts());
                    assertEquals(3, socks.connects.get());
                    trace.assertRelayed(expected);
                    BoundedActivityAction.onActivity(scenario, a -> {
                        final var history = web(a).copyBackForwardList();
                        assertEquals(2, history.getSize());
                        assertEquals(1, history.getCurrentIndex());
                        assertEquals(origin.url("/tor-page"), history.getItemAtIndex(0).getUrl());
                        assertEquals(origin.url("/landed"), history.getCurrentItem().getUrl());
                    });
                    origin.healthy();
                    socks.healthy();
                } catch (AssertionError mismatch) {
                    // Preserve the original failure. Allow one TLS read timeout for late request diagnostics.
                    trace.event("assertion failed");
                    throw new AssertionError(mismatch.getMessage() + " " + trace.describeAfterDrain(), mismatch);
                }
            }
        }
    }

    @Test public void heldTorPageKeepsOneStopActionThroughSlowWaitAndCancellation() throws Exception {
        try (final var scenario = launch(); final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> mainRequests.get() == 1 && web(a) != null && web(a).isShown()
                    && "tor-page".equals(web(a).getTitle()) && !a.viewerPageLoading()
                    && a.getString(R.string.reload).contentEquals(((TextView) a.findViewById(R.id.action_reload_label)).getText()),
                    "Initial Tor page");
            final var release = new CountDownLatch(1);
            heldPage = release;
            try {
                BoundedActivityAction.onActivity(scenario, a -> a.restCalls(true));
                await(scenario, a -> mainRequests.get() == 2 && pageWaitShown(a, R.string.viewer_opening),
                        "The replacement load keeps the page and its Stop action visible");
                final var original = new AtomicReference<View>();
                BoundedActivityAction.onActivity(scenario, a -> original.set(a.findViewById(R.id.viewer_cancel_loading)));
                await(scenario, a -> pageWaitShown(a, R.string.viewer_slow_load),
                        "A long wait changes the sentence on the current page", 35000);
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertSame(original.get(), a.findViewById(R.id.viewer_cancel_loading));
                    assertTrue(original.get().performClick());
                });
            } finally {
                heldPage = null;
                release.countDown();
            }
            await(scenario, a -> !a.viewerPageLoading() && !a.findViewById(R.id.viewer_slow_load).isShown()
                    && a.findViewById(R.id.tor_load_page).isEnabled() && a.findViewById(R.id.tor_load_page).isShown(),
                    "Page cancellation returns to explicit Load on the same route");
            BoundedActivityAction.onActivity(scenario, a -> assertTrue(reloadDockNamed(a)));
            assertEquals("Cancellation does not replay", 2, mainRequests.get());
        }
    }

    private static boolean reloadDockNamed(WebActivity activity) {
        final TextView label = activity.findViewById(R.id.action_reload_label);
        final View dock = activity.findViewById(R.id.action_reload);
        return activity.getString(R.string.nym_viewer_reload).contentEquals(label.getText())
                && activity.getString(R.string.nym_viewer_reload_description).contentEquals(dock.getContentDescription());
    }

    private static boolean pageWaitShown(WebActivity activity, int message) {
        return pageWaitShown(activity, message, "purl.invalid");
    }

    private static boolean pageWaitShown(WebActivity activity, int message, String host) {
        final TextView note = activity.findViewById(R.id.viewer_slow_load_note);
        final TextView stop = activity.findViewById(R.id.viewer_cancel_loading);
        return activity.viewerPageLoading() && web(activity).isShown() && reloadDockNamed(activity)
                && activity.findViewById(R.id.activity_web_view_loading).isShown()
                && note.isShown() && host.contentEquals(note.getText())
                && activity.getString(message).contentEquals(((TextView) activity.findViewById(R.id.viewer_wait_phase)).getText())
                && activity.findViewById(R.id.viewer_wait_elapsed).isShown()
                && stop.isShown() && activity.getString(R.string.viewer_stop_loading).contentEquals(stop.getText())
                && stop.getGlobalVisibleRect(new android.graphics.Rect())
                && !activity.findViewById(R.id.tor_load_page).isShown();
    }

    /** An explicit Load waiting for the route must clear on pause without replay after resume. */
    @Test public void explicitLoadWaitingForTheRouteIsCancelledByPause() throws Exception {
        try (final var scenario = launch(); final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, activity -> web(activity) != null && web(activity).getProgress() == 100
                    && "tor-page".equals(web(activity).getTitle()) && mainRequests.get() == 1, "Initial Tor page");
            assertEquals(java.util.List.of("GET /tor-page"), java.util.List.copyOf(observedRequests));
            final var pendingLoad = WebActivity.class.getDeclaredField("explicitRouteWait");
            pendingLoad.setAccessible(true);
            final int before = requests.get();
            scenario.moveToState(Lifecycle.State.CREATED);
            onMain(() -> backend.holdNotifications = true);
            try {
                scenario.moveToState(Lifecycle.State.RESUMED);
                BoundedActivityAction.onActivity(scenario, activity -> activity.restCalls(true));
                final var lastWaitingState = new AtomicReference<String>();
                try {
                    await(scenario, activity -> {
                        final TextView message = activity.findViewById(R.id.tor_connection_message);
                        final View cancel = activity.findViewById(R.id.viewer_cancel_loading);
                        final TextView status = activity.findViewById(R.id.viewer_route_summary);
                        final boolean waiting = pendingLoad(pendingLoad, activity);
                        final String summary = "pending=" + waiting + " coordinator=" + coordinator.availability()
                                + " held=" + backend.heldNotifications.size() + " route=" + status.getText()
                                + " message=" + message.getText() + " messageShown=" + message.isShown()
                                + " cancelShown=" + cancel.isShown();
                        if (!summary.equals(lastWaitingState.getAndSet(summary)))
                            android.util.Log.i("P028RouteWaiting", summary);
                        if (!waiting || backend.heldNotifications.isEmpty() || !message.isShown()
                                || !activity.getText(R.string.tor_route_preparing).toString().contentEquals(message.getText())
                                || message.getHeight() == 0) return false;
                        message.requestRectangleOnScreen(new android.graphics.Rect(0, 0, message.getWidth(), message.getHeight()), true);
                        return message.getGlobalVisibleRect(new android.graphics.Rect());
                    }, "The routing message is reachable while the explicit Load and route grant are pending");
                } catch (AssertionError failure) {
                    throw new AssertionError("Waiting presentation: " + lastWaitingState.get(), failure);
                }
                scenario.moveToState(Lifecycle.State.CREATED);
                BoundedActivityAction.onActivity(scenario, activity ->
                        assertFalse("Pause clears the exact pending Load", pendingLoad(pendingLoad, activity)));
            } finally {
                onMain(backend::releaseHeldNotifications);
            }
            scenario.moveToState(Lifecycle.State.RESUMED);
            awaitExplicitLoadWithoutRequests(scenario, before);
        }
    }

    private static boolean pendingLoad(final java.lang.reflect.Field field, final WebActivity activity) {
        try { return field.getBoolean(activity); }
        catch (IllegalAccessException failure) { throw new AssertionError(failure); }
    }

    @Test public void retryWhileBrokerRetiresRechecksLateStopReceiptWithoutReplay() throws Exception {
        final var releaseFirstReceipt = new java.util.concurrent.CountDownLatch(1);
        final var stopPending = new AtomicBoolean();
        final var firstStopEntered = new java.util.concurrent.CountDownLatch(1);
        final var attempts = new AtomicInteger();
        final var factories = new AtomicInteger();
        final var worker = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (final BoundedActivityAction.Cleanup stopWorker = () -> stopFixtureWorker(worker);
             final BoundedActivityAction.Cleanup retireFixture = () -> {
                 releaseFirstReceipt.countDown();
                 awaitFixtureRetirement();
             }) {
            onMain(() -> {
                final var main = new NativeRouteRuntime.Main() {
                    @Override public void assertMainThread() { backend.assertMainThread(); }
                    @Override public void post(Runnable action) { backend.post(action); }
                };
                final var runtime = new NativeRouteRuntime(main, worker, (identity, current, closed) -> {
                    final var broker = new NativeRouteBroker(true, current, NativeRouteConnector.tor(identity.upstream()), closed);
                    if (factories.incrementAndGet() != 1) return broker;
                    return new NativeRouteRuntime.Broker() {
                        @Override public InetSocketAddress endpoint() { return broker.endpoint(); }
                        @Override public void close() { broker.close(); }
                        @Override public boolean awaitStopped(long timeoutMs) throws InterruptedException {
                            if (attempts.incrementAndGet() != 1) return broker.awaitStopped(timeoutMs);
                            stopPending.set(true);
                            try {
                                firstStopEntered.countDown();
                                if (!releaseFirstReceipt.await(8, java.util.concurrent.TimeUnit.SECONDS))
                                    throw new IllegalStateException("Timed out waiting for the actual Retry click");
                                return false;
                            } finally {
                                stopPending.set(false);
                            }
                        }
                    };
                }, 250);
                coordinator = new NativeFormProxyCoordinator(backend, null, runtime);
                NativeFormProxyCoordinator.setInstanceForTests(coordinator);
            });
            try (final var scenario = launch(); final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                await(scenario, a -> web(a) != null && web(a).getProgress() == 100
                        && "tor-page".equals(web(a).getTitle()), "Original Tor page");
                assertEquals(java.util.List.of("GET /tor-page"), java.util.List.copyOf(observedRequests));
                tor.markUnavailable();
                assertTrue("Original broker stop check is held", firstStopEntered.await(5, java.util.concurrent.TimeUnit.SECONDS));
                tor.awaitProbeRetirementForBrokerRetry();
                assertTrue("Original stop still pending before recovery", stopPending.get());
                tor.recover();
                await(scenario, a -> !a.hasRendererForTests() && a.findViewById(R.id.tor_retry).isShown()
                        && coordinator.availability() == NativeFormProxyCoordinator.Availability.RETIRING,
                        "Retry offered while the exact stop receipt remains pending");
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertEquals(NativeFormProxyCoordinator.Availability.RETIRING, coordinator.availability());
                    assertTrue("Original stop still pending at Retry", stopPending.get());
                    assertTrue(a.findViewById(R.id.tor_retry).performClick());
                    assertEquals(1, factories.get());
                    assertFalse(a.hasRendererForTests());
                });
                releaseFirstReceipt.countDown();
                awaitExplicitLoadWithoutRequests(scenario, 1);
                assertEquals("Only the retained broker is rechecked", 2, attempts.get());
                assertEquals("A fresh owner follows verified retirement", 2, factories.get());
            }
        }
    }

    private static void stopFixtureWorker(ExecutorService worker) {
        worker.shutdownNow();
        try {
            assertTrue("Only this fixture's worker retires", worker.awaitTermination(5, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for the fixture worker to retire", interrupted);
        }
    }

    private void awaitFixtureRetirement() {
        final long deadline = SystemClock.elapsedRealtime() + 10_000;
        final var last = new AtomicReference<String>();
        final var idle = new AtomicBoolean();
        for (long remaining = 10_000; remaining > 0; remaining = deadline - SystemClock.elapsedRealtime()) {
            BoundedActivityAction.onMain(() -> {
                assertSame("Cleanup owns the installed coordinator", coordinator, NativeFormProxyCoordinator.getInstance());
                final var availability = coordinator.availability();
                final boolean proxyCleared = Boolean.TRUE.equals(coordinatorField("proxyCleared"));
                final boolean empty = ((java.util.Map<?, ?>) coordinatorField("members")).isEmpty();
                last.set(availability + ", proxyCleared=" + proxyCleared + ", empty=" + empty);
                idle.set(availability == NativeFormProxyCoordinator.Availability.IDLE && proxyCleared && empty);
                if (availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                        && proxyCleared && empty && cleanupRechecked.compareAndSet(false, true)) {
                    // A negative receipt requires an explicit recheck of this retired fixture.
                    android.util.Log.i("P028FixtureRetirement", "Rechecking the retired fixture once");
                    coordinator.retryRetirement();
                }
            }, Math.min(5000, remaining));
            if (idle.get()) return;
            SystemClock.sleep(50);
        }
        throw new AssertionError("Fixture coordinator did not retire; " + last.get());
    }

    private Object coordinatorField(String name) {
        try {
            final var field = NativeFormProxyCoordinator.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(coordinator);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private void awaitExplicitLoadWithoutRequests(final ActivityScenario<WebActivity> scenario) {
        awaitExplicitLoadWithoutRequests(scenario, 0);
    }

    private void awaitExplicitLoadWithoutRequests(final ActivityScenario<WebActivity> scenario, final int before) {
        await(scenario, activity -> activity.findViewById(R.id.tor_load_page).getVisibility() == View.VISIBLE,
                "Explicit Load offered after route recovery");
        SystemClock.sleep(1000);
        assertEquals("Route recovery alone must not send requests: " + observedRequests, before, requests.get());
        final int beforeMain = mainRequests.get();
        BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
        await(scenario, activity -> "tor-page".equals(web(activity).getTitle()) && mainRequests.get() == beforeMain + 1,
                "Explicitly loaded Tor page");
        assertEquals("One explicit fresh destination GET", beforeMain + 1, mainRequests.get());
        assertEquals("Only the new explicit Load sends a request: " + observedRequests, before + 1, requests.get());
    }

    private ActivityScenario<WebActivity> launch() {
        return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void onMain(final Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private static void awaitMessage(final ActivityScenario<WebActivity> scenario, final int message) {
        awaitMessage(scenario, message, 8000);
    }
    private static void awaitMessage(final ActivityScenario<WebActivity> scenario, final int message, final long timeout) {
        await(scenario, activity -> activity.findViewById(R.id.tor_connection_panel).getVisibility() == View.VISIBLE
                && activity.getString(message).contentEquals(((TextView) activity.findViewById(R.id.tor_connection_message)).getText()),
                "Tor panel message", timeout);
    }
    private static void await(final ActivityScenario<WebActivity> scenario, final Predicate<WebActivity> condition, final String what) {
        await(scenario, condition, what, 10000);
    }
    private static void await(final ActivityScenario<WebActivity> scenario, final Predicate<WebActivity> condition,
                              final String what, final long timeout) {
        final var met = new AtomicReference<Boolean>(false);
        final long deadline = SystemClock.elapsedRealtime() + timeout;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> met.set(condition.test(activity)));
            if (met.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        final var shown = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, activity -> shown.set(((TextView) activity.findViewById(R.id.tor_connection_message)).getText()
                + " | panel=" + activity.findViewById(R.id.tor_connection_panel).getVisibility()));
        throw new AssertionError(what + " did not happen within " + timeout + " ms; shown: " + shown.get());
    }

    /** Simulated provider: unsupported, an apply that stalls until released, or immediate success. */
    private static final class FakeBackend implements NativeFormProxyCoordinator.Backend {
        private final Handler main = new Handler(Looper.getMainLooper());
        volatile boolean supported = true;
        volatile boolean stall;
        private Runnable heldApply;
        private boolean unheld;
        private boolean holdNotifications;
        private final java.util.List<Runnable> heldNotifications = new java.util.ArrayList<>();
        final AtomicInteger applies = new AtomicInteger();
        @Override public void assertMainThread() {
            if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("main thread required");
        }
        @Override public boolean isSupported() { return supported; }
        @Override public void apply(final InetSocketAddress endpoint, final Runnable completion) {
            applies.incrementAndGet();
            if (stall && !unheld) heldApply = completion; else main.post(completion);
        }
        @Override public void clear(final Runnable completion) { main.post(completion); }
        @Override public void post(final Runnable notification) {
            main.post(() -> {
                if (holdNotifications) heldNotifications.add(notification);
                else notification.run();
            });
        }
        void releaseHeldNotifications() {
            holdNotifications = false;
            for (final Runnable notification : heldNotifications) main.post(notification);
            heldNotifications.clear();
        }
        void completeHeldApply() {
            unheld = true;
            final var held = heldApply;
            heldApply = null;
            if (held != null) main.post(held);
        }
    }
}
