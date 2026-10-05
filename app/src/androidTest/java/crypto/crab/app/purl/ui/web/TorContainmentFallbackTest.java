package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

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
    private static final String HTML = "<!doctype html><html><head><title>tor-page</title></head><body>Tor page</body></html>";

    private Context context;
    private boolean oldTor, oldJs;
    private TorFixtureController tor;
    private NativeFormProxyCoordinator previous;
    private FakeBackend backend;
    private final AtomicInteger requests = new AtomicInteger();

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseTor(context, true);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet();
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"), HTML)).build();
        }).build();
        // Like production, the Tor client proxies through the endpoint that P-028 leases.
        tor = new TorFixtureController(ENDPOINT, endpoint -> client.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).build());
        backend = new FakeBackend();
        onMain(() -> previous = NativeFormProxyCoordinator.setInstanceForTests(new NativeFormProxyCoordinator(backend)));
    }

    @After public void tearDown() {
        onMain(() -> NativeFormProxyCoordinator.setInstanceForTests(previous));
        TorBrowserContainment.documentStartUnsupportedForTests = false;
        if (tor != null) tor.close();
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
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
        final Object other = new Object();
        // Another owner holds a different (direct) route, as a consented direct form viewer would.
        onMain(() -> NativeFormProxyCoordinator.getInstance().acquire(other, null, new NativeFormProxyCoordinator.Callback() {
            @Override public void acquired() { }
            @Override public void failed(final NativeFormProxyCoordinator.Failure reason) { }
        }));
        try (final var scenario = launch()) {
            awaitMessage(scenario, R.string.tor_route_busy);
            SystemClock.sleep(500);
            assertEquals(0, requests.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            onMain(() -> NativeFormProxyCoordinator.getInstance().releaseAfterDestroy(other));
            scenario.moveToState(Lifecycle.State.RESUMED);
            awaitExplicitLoadWithoutRequests(scenario);
        }
    }

    @Test public void routeTimeoutRecoveredOnResumeNeedsExplicitLoad() throws Exception {
        backend.stall = true;
        try (final var scenario = launch()) {
            // WebActivity reports a route that never applies after 10 seconds.
            awaitMessage(scenario, R.string.tor_route_failed, 30000);
            assertEquals(0, requests.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            backend.stall = false;
            onMain(backend::completeHeldApply);
            scenario.moveToState(Lifecycle.State.RESUMED);
            awaitExplicitLoadWithoutRequests(scenario);
        }
    }

    /** P-028 review: an archive viewer shows its route state and recovers through Retry, without loading anything. */
    @Test public void archiveRouteTimeoutShowsVisibleErrorAndRetryRecoversWithoutLoading() throws Exception {
        backend.stall = true;
        try (final var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
            awaitMessage(scenario, R.string.tor_archive_links_preparing);
            scenario.onActivity(activity -> {
                assertEquals("Preparing is not a failure", View.GONE, activity.findViewById(R.id.tor_retry).getVisibility());
                try {
                    final var callback = WebViewExportActivity.class.getDeclaredMethod("handleImportArchiveFileResult",
                            androidx.activity.result.ActivityResult.class);
                    callback.setAccessible(true);
                    callback.invoke(activity, new androidx.activity.result.ActivityResult(android.app.Activity.RESULT_OK,
                            new Intent().setData(crypto.crab.app.purl.tor.ArchiveFixtureProvider.URI)));
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            // The local archive renders while the route is still preparing.
            await(scenario, activity -> "Archive fixture".equals(web(activity).getTitle()), "Archive rendered without the route");
            awaitMessage(scenario, R.string.tor_archive_links_failed, 30000);
            scenario.onActivity(activity -> {
                assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_retry).getVisibility());
                assertEquals("An archive viewer never offers a page Load", View.GONE, activity.findViewById(R.id.tor_load_page).getVisibility());
            });
            backend.stall = false;
            onMain(backend::completeHeldApply);
            scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_retry).performClick()));
            await(scenario, activity -> activity.findViewById(R.id.tor_connection_panel).getVisibility() == View.GONE
                    && NativeFormProxyCoordinator.getInstance().isOwnerReady(web(activity), ENDPOINT), "Archive route recovered by Retry");
            SystemClock.sleep(500);
            scenario.onActivity(activity -> {
                assertEquals("Archive fixture", web(activity).getTitle());
                assertEquals(View.GONE, activity.findViewById(R.id.tor_load_page).getVisibility());
            });
            assertEquals("Archive route recovery sends nothing", 0, requests.get());
        }
    }

    /**
     * P-028 pre-review: an explicit load waiting for the route (here: right after resume, before the
     * lease grant) is cancelled by a pause; a later resume loads nothing and offers explicit Load.
     * Resume, the load request and the pause run in one main-thread step, so the wait is deterministic.
     */
    @Test public void explicitLoadWaitingForTheRouteIsCancelledByPause() throws Exception {
        try (final var scenario = launch()) {
            await(scenario, activity -> "tor-page".equals(web(activity).getTitle()), "Initial Tor page");
            final int before = requests.get();
            scenario.moveToState(Lifecycle.State.CREATED);
            final var instrumentation = InstrumentationRegistry.getInstrumentation();
            final var waited = new AtomicReference<Boolean>(false);
            scenario.onActivity(activity -> {
                instrumentation.callActivityOnStart(activity);
                instrumentation.callActivityOnResume(activity);
                activity.restCalls(true); // explicit load; the lease grant is still queued
                waited.set(activity.findViewById(R.id.tor_connection_panel).getVisibility() == View.VISIBLE);
                instrumentation.callActivityOnPause(activity);
                instrumentation.callActivityOnStop(activity);
            });
            assertTrue("The explicit load was waiting for the route", waited.get());
            SystemClock.sleep(1000);
            scenario.moveToState(Lifecycle.State.RESUMED);
            awaitExplicitLoadWithoutRequests(scenario, before);
        }
    }

    private void awaitExplicitLoadWithoutRequests(final ActivityScenario<WebActivity> scenario) {
        awaitExplicitLoadWithoutRequests(scenario, 0);
    }

    private void awaitExplicitLoadWithoutRequests(final ActivityScenario<WebActivity> scenario, final int before) {
        await(scenario, activity -> activity.findViewById(R.id.tor_load_page).getVisibility() == View.VISIBLE,
                "Explicit Load offered after route recovery");
        SystemClock.sleep(1000);
        assertEquals("Route recovery alone must not load the page", before, requests.get());
        scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
        await(scenario, activity -> "tor-page".equals(web(activity).getTitle()) && requests.get() > before,
                "Explicitly loaded Tor page");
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
            scenario.onActivity(activity -> met.set(condition.test(activity)));
            if (met.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        final var shown = new AtomicReference<String>();
        scenario.onActivity(activity -> shown.set(((TextView) activity.findViewById(R.id.tor_connection_message)).getText()
                + " | panel=" + activity.findViewById(R.id.tor_connection_panel).getVisibility()));
        throw new AssertionError(what + " did not happen within " + timeout + " ms; shown: " + shown.get());
    }

    /** Simulated provider: unsupported, an apply that stalls until released, or immediate success. */
    private static final class FakeBackend implements NativeFormProxyCoordinator.Backend {
        private final Handler main = new Handler(Looper.getMainLooper());
        volatile boolean supported = true;
        volatile boolean stall;
        private Runnable heldApply;
        @Override public void assertMainThread() {
            if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("main thread required");
        }
        @Override public boolean isSupported() { return supported; }
        @Override public void apply(final InetSocketAddress endpoint, final Runnable completion) {
            if (stall) heldApply = completion; else main.post(completion);
        }
        @Override public void clear(final Runnable completion) { main.post(completion); }
        @Override public void post(final Runnable notification) { main.post(notification); }
        void completeHeldApply() {
            final var held = heldApply;
            heldApply = null;
            if (held != null) main.post(held);
        }
    }
}
