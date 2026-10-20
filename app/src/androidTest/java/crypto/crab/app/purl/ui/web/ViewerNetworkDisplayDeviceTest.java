package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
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

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Controlled production-viewer presentation. The Tor backend and proxy application are fixtures;
 * an in-process HTTP interceptor records requests. This measures neither VPN traffic coverage,
 * native Tor readiness nor live DNS/WebRTC containment. No screenshots or screen-policy changes.
 */
@RunWith(AndroidJUnit4.class)
public class ViewerNetworkDisplayDeviceTest {
    private static final String URL = "https://purl.invalid/network-display";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private String oldLanguage;
    private NativeFormProxyCoordinator previous, coordinator;
    private FakeBackend backend;
    private TorFixtureController tor;
    private Field directField;
    private OkHttpClient previousDirect;
    private final AtomicInteger requests = new AtomicInteger();
    private final ConcurrentLinkedQueue<String> requestReceipts = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<okhttp3.Request> observedRequests = new ConcurrentLinkedQueue<>();
    private volatile int responseCode = 200;
    private volatile boolean requestFails;
    private volatile PageGate pageGate;

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context); oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        final var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            final int sequence = requests.incrementAndGet();
            if (sequence <= 32) {
                final String receipt = sequence + " " + chain.request().method() + " " + chain.request().url().encodedPath();
                requestReceipts.add(receipt);
                observedRequests.add(chain.request());
                android.util.Log.i("P052OwnedRequest", receipt);
            }
            final PageGate gate = URL.equals(chain.request().url().toString()) ? pageGate : null;
            try {
                if (gate != null) {
                    gate.entered.countDown();
                    try {
                        if (!gate.release.await(15, TimeUnit.SECONDS)) throw new java.io.IOException("Owned page gate timed out");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt(); throw new java.io.IOException("Owned page gate interrupted", interrupted);
                    }
                }
                if (requestFails) throw new javax.net.ssl.SSLHandshakeException("Synthetic main TLS refusal");
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                        .code(responseCode).message(responseCode == 200 ? "OK" : "Synthetic failure")
                        .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                        .body(ResponseBody.create(MediaType.parse("text/html"),
                                "<!doctype html><title>network-display</title><link rel='icon' href='data:,'><p>Owned response</p>"))
                        .build();
            } finally { if (gate != null) gate.exited.countDown(); }
        }).build();
        directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        previousDirect = (OkHttpClient) directField.get(null); directField.set(null, client);
        final var endpoint = new InetSocketAddress("127.0.0.1", 19050);
        tor = new TorFixtureController(endpoint, value -> client.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, value)).build());
        backend = new FakeBackend();
        onMain(() -> {
            previous = NativeFormProxyCoordinator.getInstance(context);
            assertEquals("Replace only an idle process coordinator", NativeFormProxyCoordinator.Availability.IDLE, previous.availability());
            coordinator = new NativeFormProxyCoordinator(backend);
            NativeFormProxyCoordinator.setInstanceForTests(coordinator);
        });
    }

    @After public void after() throws Exception {
        try {
            releasePageGate();
            onMain(() -> { backend.stall = false; backend.release(); });
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            final var state = new AtomicReference<NativeFormProxyCoordinator.Availability>();
            do { onMain(() -> state.set(coordinator.availability())); if (state.get() == NativeFormProxyCoordinator.Availability.IDLE) break;
                SystemClock.sleep(20); } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals("Actual fixture worker/proxy retirement", NativeFormProxyCoordinator.Availability.IDLE, state.get());
        } finally {
            onMain(() -> NativeFormProxyCoordinator.setInstanceForTests(previous));
            if (tor != null) tor.close();
            if (directField != null) directField.set(null, previousDirect);
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe); SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
        }
    }

    @Test public void directHasChecksWithoutRoutineStagesAndCancelCannotReplay() throws Exception {
        backend.stall = true;
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> backend.held != null, "Delayed native admission");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(a.getString(R.string.viewer_route_direct), text(a, R.id.viewer_route_summary));
                assertEquals(a.getString(R.string.viewer_dns_not_tested), text(a, R.id.viewer_dns_compact));
                assertEquals(a.getString(R.string.viewer_webrtc_not_tested), text(a, R.id.viewer_webrtc_compact));
                assertFalse(a.findViewById(R.id.tor_connection_message).isShown());
                assertTrue(a.findViewById(R.id.viewer_network_details_toggle).isShown());
                assertTrue(a.findViewById(R.id.viewer_cancel_loading).performClick());
            });
            onMain(backend::release);
            await(scenario, a -> a.findViewById(R.id.tor_load_page).isEnabled(), "Admitted empty Direct viewer");
            assertEquals("Cancel and delayed grant do not send GET", 0, requests.get());
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loaded)), "Explicit Direct load");
            assertEquals(1, requests.get());
        }
    }

    @Test public void rejectedOldMarkerAndOvertakenRefusalCannotFailNewSameAddressPage() throws Exception {
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loaded)), "Initial owned page");
            final var registry = new AtomicReference<RedirectHandoffRegistry<Object>>();
            final var old = new AtomicReference<RedirectHandoffRegistry.Ticket>();
            BoundedActivityAction.onActivity(scenario, a -> {
                @SuppressWarnings("unchecked") final var actual = (RedirectHandoffRegistry<Object>) field(a, "redirectHandoffs");
                registry.set(actual); old.set(actual.authorizeFetch(URL, SystemClock.uptimeMillis()));
                assertNotNull(old.get());
            });
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> requests.get() == 2 && text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loaded)), "New same-address page after old ticket invalidation");
            final var ownedWeb = new AtomicReference<WebView>();
            final var callback = new AtomicReference<android.webkit.WebViewClient>();
            BoundedActivityAction.onActivity(scenario, a -> {
                ownedWeb.set(a.findViewById(R.id.activity_web_view)); callback.set(ownedWeb.get().getWebViewClient());
            });
            final var marked = refusalRequest(java.util.Map.of(RedirectHandoffRegistry.HEADER, old.get().nonce));
            final var rejected = callback.get().shouldInterceptRequest(ownedWeb.get(), marked);
            assertNotNull("Stale marked carrier still refuses", rejected); assertEquals(502, rejected.getStatusCode());
            if (rejected.getData() != null) rejected.getData().close();
            assertUnchangedLoadedPage(scenario, 2);

            // Capture an actual unmarked REJECT decision before the next explicit Load.
            final var overtaken = registry.get().claim(java.util.Map.of(), URL, true, "GET", SystemClock.uptimeMillis());
            assertEquals(RedirectHandoffRegistry.Outcome.REJECT, overtaken.outcome);
            assertTrue(registry.get().isCurrent(overtaken));
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> requests.get() == 3 && text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loaded)), "Third explicit same-address page");
            assertFalse("Load invalidates the captured refusal decision", registry.get().isCurrent(overtaken));
            final var activity = new AtomicReference<WebActivity>(); final var renderer = new AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario, a -> { activity.set(a); renderer.set(field(a, "renderer")); });
            final var request = new AppRequestMatcher().createWebViewRequest(refusalRequest(java.util.Map.of()));
            final var record = WebActivity.class.getDeclaredMethod("recordReservedRedirectRefusal", renderer.get().getClass(),
                    com.acsbendi.requestinspectorwebview.WebViewRequest.class, RedirectHandoffRegistry.Decision.class);
            record.setAccessible(true); record.invoke(activity.get(), renderer.get(), request, overtaken);
            // Only this app-owned recording path is tested: no credential-less HTTP-error
            // callback is invented or claimed to carry the stale marker's identity.
            BoundedActivityAction.onActivity(scenario, a -> {
                ownedWeb.get().getWebViewClient().onPageFinished(ownedWeb.get(), URL);
                assertTrue(a.findViewById(R.id.viewer_network_details_toggle).performClick());
            });
            assertUnchangedLoadedPage(scenario, 3);
        }
    }

    private void assertUnchangedLoadedPage(ActivityScenario<WebActivity> scenario, int count) {
        final long deadline = SystemClock.elapsedRealtime() + 500;
        do {
            BoundedActivityAction.onActivity(scenario, a -> {
                final var page = (ViewerPageState) field(a, "displayedPage");
                assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
                assertEquals(0, page.failureMessage()); assertEquals(0, page.httpStatus());
                assertEquals(a.getString(R.string.viewer_page_loaded), text(a, R.id.viewer_page_summary));
            });
            assertEquals("Old marker/overtaken decision sends no extra request: " + requestReceipts, count, requests.get());
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
    }
    private android.webkit.WebResourceRequest refusalRequest(java.util.Map<String, String> headers) {
        return new android.webkit.WebResourceRequest() {
            @Override public android.net.Uri getUrl() { return android.net.Uri.parse(URL); }
            @Override public boolean isForMainFrame() { return true; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return false; }
            @Override public String getMethod() { return "GET"; }
            @Override public java.util.Map<String, String> getRequestHeaders() { return headers; }
        };
    }

    @Test public void torEngineReadyWithPendingLeaseIsPreparingAndDetailsSendsNothing() throws Exception {
        backend.stall = true;
        try (final var scenario = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> backend.held != null && text(a, R.id.viewer_route_summary).equals(a.getString(R.string.viewer_tor_preparing)), "Engine-ready/lease-pending display");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(View.GONE, a.findViewById(R.id.viewer_direct_checks).getVisibility());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, a.findViewById(R.id.viewer_route_summary).getAccessibilityLiveRegion());
            });
            assertEquals(0, requests.get()); click(scenario, R.id.viewer_network_details_toggle);
            assertEquals("Details is a local action", 0, requests.get());
            onMain(backend::release);
            await(scenario, a -> text(a, R.id.viewer_route_summary).equals(a.getString(R.string.viewer_tor_ready))
                    && text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loaded)), "Matching actual fixture lease plus completed page");
            assertEquals(1, requests.get());
        }
    }

    @Test public void directUnsupportedRefusalStaysCompactBesideUntestedChecks() throws Exception {
        backend.supported = false;
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_route_summary).contains(a.getString(R.string.archive_direct_unsupported)), "Direct actual lease refusal");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertTrue(a.findViewById(R.id.viewer_direct_checks).isShown());
                assertTrue(a.findViewById(R.id.tor_retry).isShown());
                assertFalse(a.hasRendererForTests());
                assertEquals(a.getString(R.string.viewer_page_not_loaded), text(a, R.id.viewer_page_summary));
            });
            click(scenario, R.id.viewer_network_details_toggle); assertEquals(0, requests.get());
        }
    }

    @Test public void httpFailureKeepsHealthyTorReadyThroughFinishAndRecreationDoesNotReplay() throws Exception {
        responseCode = 503;
        try (final var scenario = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_http_error, 503)), "Owned main HTTP failure");
            await(scenario, a -> ((WebView) a.findViewById(R.id.activity_web_view)).getProgress() == 100, "Provider finish of error page");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(a.getString(R.string.viewer_tor_ready), text(a, R.id.viewer_route_summary));
                assertTrue("A healthy Tor route keeps explicit Load reachable", a.findViewById(R.id.tor_load_page).isShown());
                assertTrue(text(a, R.id.viewer_page_summary).startsWith(a.getString(R.string.viewer_page_failed)));
            });
            assertEquals(1, requests.get()); scenario.recreate();
            await(scenario, a -> a.findViewById(R.id.tor_load_page).isShown()
                    || a.findViewById(R.id.tor_retry).isShown(), "Recreated empty viewer exposes Load or owned refusal");
            final var refused = new AtomicReference<Boolean>(false);
            BoundedActivityAction.onActivity(scenario, a -> {
                android.util.Log.i("P052RecreatedRoute", diagnostic(a));
                refused.set(a.findViewById(R.id.tor_retry).isShown());
                if (refused.get()) {
                    assertEquals("Only the existing owner-retirement BUSY barrier is expected: " + diagnostic(a),
                            NativeFormProxyCoordinator.Failure.BUSY, field(a, "displayedRouteFailure"));
                    assertTrue("BUSY refusal exposes its reason", text(a, R.id.viewer_route_summary)
                            .contains(a.getString(R.string.viewer_route_conflict)));
                    assertTrue("Explicit Retry is actionable", a.findViewById(R.id.tor_retry).isEnabled());
                    assertFalse("Refused recreated renderer is destroyed", a.hasRendererForTests());
                }
            });
            assertEquals("Recreation cannot replay: " + requestReceipts, 1, requests.get());
            if (refused.get()) {
                awaitIdle();
                click(scenario, R.id.tor_retry);
            }
            await(scenario, a -> a.findViewById(R.id.tor_load_page).isShown()
                    && a.findViewById(R.id.tor_load_page).isEnabled(), "Recreated/retried empty viewer requires explicit Load");
            BoundedActivityAction.onActivity(scenario, a ->
                    assertEquals(a.getString(R.string.viewer_tor_ready), text(a, R.id.viewer_route_summary)));
            assertEquals(1, requests.get());
        }
    }

    @Test public void ownedTlsFailureStaysVisibleWhileDirectAdmissionRemainsHealthy() throws Exception {
        requestFails = true;
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_tls_error)), "Owned TLS request failure");
            await(scenario, a -> ((WebView) a.findViewById(R.id.activity_web_view)).getProgress() == 100, "Browser completion of refused request");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(a.getString(R.string.viewer_route_direct), text(a, R.id.viewer_route_summary));
                assertTrue(text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_tls_error)));
                assertFalse("Adapter refusal must not invent destination HTTP 502",
                        text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_http_error, 502)));
            });
            assertTlsRequestIdentities();
        }
    }

    @Test public void controlledVpnResultsAndAllLocalesArePresentationOnly() throws Exception {
        // Inject only the already-derived observation for presentation; this is not a real VPN.
        for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
            SharedPreferencesUtils.setAppLanguage(context, locale);
            backend.stall = true;
            try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                await(scenario, a -> backend.held != null, "Empty localized viewer");
                BoundedActivityAction.onActivity(scenario, a -> {
                    try {
                        final var field = WebActivity.class.getDeclaredField("vpnResult"); field.setAccessible(true);
                        final var render = WebActivity.class.getDeclaredMethod("updateNetworkDisplay"); render.setAccessible(true);
                        final int[] expected = {R.string.viewer_vpn_unknown, R.string.viewer_vpn_no_default, R.string.viewer_vpn_reported, R.string.viewer_vpn_none};
                        int i = 0;
                        for (final var result : VpnObservation.Result.values()) {
                            field.set(a, result); render.invoke(a);
                            assertEquals(a.getString(expected[i++]), text(a, R.id.viewer_vpn_compact));
                        }
                        assertTrue(a.findViewById(R.id.viewer_network_details_toggle).getHeight() >= 48 * a.getResources().getDisplayMetrics().density);
                        assertEquals(a.getString(R.string.viewer_dns_not_tested), text(a, R.id.viewer_dns_compact));
                    } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                });
                assertEquals("Localized status never sends an endpoint probe", 0, requests.get());
            }
            onMain(() -> { backend.release(); backend.held = null; });
            awaitIdle();
        }
    }

    @Test public void observerUnregistersOnStopAndLocalImportRegistersNoObserver() throws Exception {
        backend.stall = true;
        final var delayed = new AtomicReference<android.net.ConnectivityManager.NetworkCallback>();
        final var observedNetwork = new AtomicReference<android.net.Network>();
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> backend.held != null, "Empty online viewer");
            BoundedActivityAction.onActivity(scenario, a -> {
                delayed.set((android.net.ConnectivityManager.NetworkCallback) observerCallback(a));
                assertNotNull(delayed.get());
                observedNetwork.set(((android.net.ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetwork());
            });
            scenario.moveToState(Lifecycle.State.CREATED);
            BoundedActivityAction.onActivity(scenario, a -> assertNull(observerCallback(a)));
            if (observedNetwork.get() != null) {
                onMain(() -> delayed.get().onCapabilitiesChanged(observedNetwork.get(),
                        new android.net.NetworkCapabilities()));
                BoundedActivityAction.onActivity(scenario, a -> {
                    try {
                        final var result = WebActivity.class.getDeclaredField("vpnResult"); result.setAccessible(true);
                        assertEquals("Old registration cannot publish after stop", VpnObservation.Result.UNKNOWN, result.get(a));
                    } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                });
            }
            assertEquals(0, requests.get());
        }
        onMain(backend::release); awaitIdle();
        try (final var scenario = ActivityScenario.launch(WebActivity.class); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(View.GONE, a.findViewById(R.id.viewer_network_panel).getVisibility());
                assertNull(observerCallback(a));
            });
            assertEquals(0, requests.get());
        }
    }

    /** The exact local-runner profile owns/restores the disposable emulator font setting. */
    @Test @IsolatedTorProbe public void largeTextLandscapeKeepsLocalizedStatusAndControlsReachable() throws Exception {
        assertTrue("Requires explicitly selected owned-emulator layout profile",
                Boolean.parseBoolean(InstrumentationRegistry.getArguments().getString("purlNetworkLayoutProbe", "false")));
        assertEquals("Layout profile requires explicit SDK36", "36",
                InstrumentationRegistry.getArguments().getString("purlExpectedSdk"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        android.util.Log.i("P053NetworkLayout", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
        final var previousLocale = java.util.Locale.getDefault();
        try {
            for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
                SharedPreferencesUtils.setAppLanguage(context, locale);
                backend.supported = false; backend.stall = false;
                final var originalOrientation = new AtomicInteger(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                try (final var scenario = launch(false)) {
                    boolean closedByControl = false;
                    try {
                        await(scenario, a -> a.findViewById(R.id.tor_retry).isShown(), "Controlled initial Direct refusal");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertTrue("Actual selected font scale is at least 1.6", a.getResources().getConfiguration().fontScale >= 1.6f);
                            originalOrientation.set(a.getRequestedOrientation());
                            a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                        });
                        await(scenario, a -> a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                                && a.hasWindowFocus() && !a.findViewById(R.id.main).isLayoutRequested()
                                && a.findViewById(R.id.main).getWidth() > a.findViewById(R.id.main).getHeight(), "Actual landscape viewer layout");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            final var config = a.getResources().getConfiguration();
                            assertTrue(config.fontScale >= 1.6f);
                            android.util.Log.i("P052NetworkLayout", "locale=" + locale + " font=" + config.fontScale
                                    + " orientation=" + config.orientation + " widthDp=" + config.screenWidthDp
                                    + " heightDp=" + config.screenHeightDp);
                            for (int id : new int[]{R.id.viewer_route_summary, R.id.viewer_vpn_compact,
                                    R.id.viewer_dns_compact, R.id.viewer_webrtc_compact, R.id.viewer_page_summary,
                                    R.id.tor_connection_message}) assertTextFits((TextView) a.findViewById(id));
                        });
                        revealControl(scenario, R.id.tor_retry);
                        onMain(() -> { backend.supported = true; backend.stall = true; });
                        click(scenario, R.id.tor_retry);
                        await(scenario, a -> backend.held != null, "Empty recovered viewer with controlled pending admission");
                        final int beforePresentation = requests.get();
                        revealControl(scenario, R.id.viewer_network_details_toggle);
                        keyboardActivate(scenario, R.id.viewer_network_details_toggle);
                        await(scenario, a -> a.findViewById(R.id.viewer_network_details).getVisibility() == View.VISIBLE, "Keyboard opened Details");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertTrue(a.findViewById(R.id.viewer_network_details_toggle).isFocused());
                            try {
                                final var field = WebActivity.class.getDeclaredField("vpnResult"); field.setAccessible(true);
                                field.set(a, VpnObservation.Result.VPN_REPORTED);
                                final var render = WebActivity.class.getDeclaredMethod("updateNetworkDisplay"); render.setAccessible(true); render.invoke(a);
                            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                        });
                        await(scenario, a -> !a.findViewById(R.id.main).isLayoutRequested(), "Status wrapping after passive presentation input");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertTrue("Presentation update does not steal keyboard focus", a.findViewById(R.id.viewer_network_details_toggle).isFocused());
                            assertTextFits((TextView) a.findViewById(R.id.viewer_vpn_compact));
                            final ViewGroup details = a.findViewById(R.id.viewer_network_details);
                            assertTrue("Actual localized Details includes wrapped prose", ((TextView) details.getChildAt(0)).getLineCount() > 1);
                            int hiddenI2pRows = 0;
                            for (int i = 0; i < details.getChildCount(); i++) {
                                final TextView row = (TextView) details.getChildAt(i);
                                if (row.getId() == R.id.i2p_visit_elapsed) {
                                    assertEquals("Direct must not show the I2P session clock", View.GONE, row.getVisibility());
                                    hiddenI2pRows++;
                                } else {
                                    assertEquals("Every Direct Details row is visible", View.VISIBLE, row.getVisibility());
                                    assertTextFits(row);
                                }
                            }
                            assertEquals("Only the exact shared I2P row is omitted", 1, hiddenI2pRows);
                        });
                        assertEquals("Status and keyboard Details send no request", beforePresentation, requests.get());
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertEquals(a.getString(R.string.viewer_page_not_loaded), text(a, R.id.viewer_page_summary));
                            assertEquals("Empty route admission has no page load to cancel", View.GONE,
                                    a.findViewById(R.id.viewer_cancel_loading).getVisibility());
                        });
                        onMain(backend::release);
                        await(scenario, a -> a.findViewById(R.id.tor_load_page).isEnabled(), "Empty recovered viewer becomes admitted");
                        assertEquals("Empty admission never sends a GET", beforePresentation, requests.get());
                        final var gate = new PageGate(); pageGate = gate;
                        revealControl(scenario, R.id.tor_load_page); keyboardActivate(scenario, R.id.tor_load_page);
                        await(scenario, a -> gate.entered.getCount() == 0
                                && text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loading))
                                && a.findViewById(R.id.viewer_cancel_loading).isShown(), "Owned actual page Loading offers Cancel");
                        assertEquals("Explicit first Load sends exactly one GET", beforePresentation + 1, requests.get());
                        revealControl(scenario, R.id.viewer_cancel_loading);
                        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.viewer_cancel_loading)
                                .performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)));
                        releasePageGate();
                        await(scenario, a -> a.findViewById(R.id.tor_load_page).isEnabled()
                                && text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_not_loaded)),
                                "Cancelled response cannot complete the retired page observation");
                        assertEquals("Cancel and released response do not replay", beforePresentation + 1, requests.get());
                        revealControl(scenario, R.id.tor_load_page); keyboardActivate(scenario, R.id.tor_load_page);
                        await(scenario, a -> text(a, R.id.viewer_page_summary).equals(a.getString(R.string.viewer_page_loaded)), "Keyboard Load is explicit fresh GET");
                        assertEquals("Only separate fresh Load adds one GET", beforePresentation + 2, requests.get());
                        revealControl(scenario, R.id.viewer_close);
                        // Restore the per-Activity orientation request and finish in this same short UI action;
                        // no global rotation setting or app Configuration object is changed.
                        BoundedActivityAction.onActivity(scenario, a -> {
                            a.setRequestedOrientation(originalOrientation.get());
                            assertTrue(a.findViewById(R.id.viewer_close).performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
                        });
                        closedByControl = true;
                    } finally {
                        try { releasePageGate(); }
                        finally {
                            if (!closedByControl && scenario.getState() != Lifecycle.State.DESTROYED) BoundedActivityAction.onActivity(scenario, a -> {
                                a.setRequestedOrientation(originalOrientation.get()); a.finish();
                            });
                        }
                    }
                }
                awaitIdle();
            }
            android.util.Log.i("P053NetworkLayout", "completed=en,cs,es,ru;font>=1.6;landscape=true;keyboard=details,retry,load;accessibility=cancel,close");
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
            java.util.Locale.setDefault(previousLocale);
        }
    }

    private void revealControl(ActivityScenario<WebActivity> scenario, int id) {
        BoundedActivityAction.onActivity(scenario, a -> {
            final View view = a.findViewById(id);
            assertTrue("Control enabled and shown: " + controlDiagnostic(a, id), view.isEnabled() && view.isShown());
            view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
        });
        await(scenario, a -> fullyVisible(a, a.findViewById(id)) && !a.findViewById(R.id.main).isLayoutRequested(),
                "Full control scrolls into viewport: " + context.getResources().getResourceEntryName(id), id);
        BoundedActivityAction.onActivity(scenario, a -> {
            final TextView control = a.findViewById(id);
            final float minimum = 48 * a.getResources().getDisplayMetrics().density;
            assertTrue("Measured 48dp control width: " + controlDiagnostic(a, id), control.getWidth() + 1 >= minimum);
            assertTrue("Measured 48dp control height: " + controlDiagnostic(a, id), control.getHeight() + 1 >= minimum);
            try { assertTextFits(control); }
            catch (AssertionError failure) { throw new AssertionError("Control text fits: " + controlDiagnostic(a, id), failure); }
        });
    }
    private void keyboardActivate(ActivityScenario<WebActivity> scenario, int id) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
        await(scenario, a -> !a.findViewById(id).isInTouchMode(), "Hardware keyboard leaves touch mode");
        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(id).requestFocus()));
        await(scenario, a -> a.hasWindowFocus() && a.findViewById(id).isFocused(), "Keyboard target focused");
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
    }
    private boolean fullyVisible(WebActivity activity, View view) {
        final var visible = new Rect(); final var frame = new Rect(); final int[] xy = new int[2];
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame); view.getLocationOnScreen(xy);
        final var full = new Rect(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight());
        return view.getGlobalVisibleRect(visible) && visible.intersect(frame) && visible.contains(full);
    }
    private void assertTextFits(TextView view) {
        final var layout = view.getLayout(); assertNotNull("Actual text layout id=" + view.getId() + " visibility=" + view.getVisibility(), layout); assertTrue(view.getWidth() > 0);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals("No ellipsis: " + view.getText(), 0, layout.getEllipsisCount(line));
            assertTrue("Each line fits: " + view.getText(), layout.getLineMax(line) <= layout.getWidth() + 1);
        }
        assertTrue("All text height is measured", layout.getHeight() <= view.getHeight()
                - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom() + 1);
    }

    private Object observerCallback(WebActivity activity) {
        try {
            Field owner = WebActivity.class.getDeclaredField("vpnObserver"); owner.setAccessible(true);
            Field callback = DefaultNetworkVpnObserver.class.getDeclaredField("callback"); callback.setAccessible(true);
            return callback.get(owner.get(activity));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private ActivityScenario<WebActivity> launch(boolean withTor) {
        SharedPreferencesUtils.setAppUseTor(context, withTor);
        return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
    }
    private void click(ActivityScenario<WebActivity> scenario, int id) {
        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(id).performClick()));
    }
    private String text(WebActivity activity, int id) { return ((TextView) activity.findViewById(id)).getText().toString(); }
    private void await(ActivityScenario<WebActivity> scenario, Predicate<WebActivity> condition, String description) {
        await(scenario, condition, description, 0);
    }
    private void await(ActivityScenario<WebActivity> scenario, Predicate<WebActivity> condition, String description, int controlId) {
        final long deadline = SystemClock.elapsedRealtime() + 15000; final var found = new AtomicReference<Boolean>(false);
        do { BoundedActivityAction.onActivity(scenario, a -> found.set(condition.test(a))); if (found.get()) return;
            SystemClock.sleep(25); } while (SystemClock.elapsedRealtime() < deadline);
        final var state = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, a -> state.set(controlId == 0 ? diagnostic(a) : controlDiagnostic(a, controlId)));
        fail(description + "; " + state.get());
    }
    private String controlDiagnostic(WebActivity activity, int id) {
        final View view = activity.findViewById(id);
        return activity.getResources().getResourceEntryName(id) + " visibility=" + view.getVisibility()
                + " shown=" + view.isShown() + " enabled=" + view.isEnabled() + " focused=" + view.isFocused()
                + " focusable=" + view.isFocusable() + " touchMode=" + view.isInTouchMode()
                + " width=" + view.getWidth() + " height=" + view.getHeight() + "; " + diagnostic(activity);
    }
    private void assertTlsRequestIdentities() {
        int main = 0, favicon = 0;
        final String faviconUrl = okhttp3.HttpUrl.parse(URL).resolve("/favicon.ico").toString();
        for (final var request : observedRequests) {
            assertEquals("Only observed synthetic GET requests are admitted: " + requestReceipts, "GET", request.method());
            if (URL.equals(request.url().toString())) main++;
            else if (faviconUrl.equals(request.url().toString())) favicon++;
            else fail("Unexpected full fixture URL: " + request.url() + "; " + requestReceipts);
        }
        assertEquals("Exactly one owned main GET: " + requestReceipts, 1, main);
        assertTrue("At most one actually observed owned favicon GET: " + requestReceipts, favicon <= 1);
        assertEquals("No unrecorded/other/duplicate request: " + requestReceipts, main + favicon, requests.get());
    }
    private void releasePageGate() throws InterruptedException {
        final var gate = pageGate; pageGate = null;
        if (gate == null) return;
        gate.release.countDown();
        if (gate.entered.getCount() == 0) assertTrue("Owned gated interceptor exits after release",
                gate.exited.await(5, TimeUnit.SECONDS));
    }
    private Object field(WebActivity activity, String name) {
        try { final var field = WebActivity.class.getDeclaredField(name); field.setAccessible(true); return field.get(activity); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private String diagnostic(WebActivity activity) {
        return "availability=" + coordinator.availability() + " renderer=" + activity.hasRendererForTests()
                + " generation=" + activity.rendererGenerationForTests() + " nativeReady=" + field(activity, "nativeFormsReady")
                + " failure=" + field(activity, "displayedRouteFailure") + " nativeFailure=" + field(activity, "nativeFormsFailure")
                + " routeAttemptAllowed=" + field(activity, "routeAttemptAllowed") + " needsLoad=" + field(activity, "needsExplicitLoad")
                + " route=" + text(activity, R.id.viewer_route_summary) + " page=" + text(activity, R.id.viewer_page_summary)
                + " requests=" + requestReceipts;
    }
    private void awaitIdle() {
        final long deadline = SystemClock.elapsedRealtime() + 10000; final var idle = new AtomicReference<Boolean>(false);
        do { onMain(() -> idle.set(coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE));
            if (idle.get()) return; SystemClock.sleep(20); } while (SystemClock.elapsedRealtime() < deadline);
        fail("Fixture retirement");
    }
    private static void onMain(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }

    private static final class PageGate {
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1), exited = new CountDownLatch(1);
    }

    private static final class FakeBackend implements NativeFormProxyCoordinator.Backend {
        private final Handler main = new Handler(Looper.getMainLooper());
        volatile boolean stall, supported = true;
        volatile Runnable held;
        @Override public void assertMainThread() { assertEquals(Looper.getMainLooper(), Looper.myLooper()); }
        @Override public boolean isSupported() { return supported; }
        @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
            if (stall) held = completion; else main.post(completion);
        }
        @Override public void clear(Runnable completion) { main.post(completion); }
        @Override public void post(Runnable action) { main.post(action); }
        void release() { stall = false; final var previous = held; held = null; if (previous != null) main.post(previous); }
    }
}
