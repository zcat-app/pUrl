package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.net.http.SslCertificate;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.OkHttpClient;

/**
 * Explicitly isolated topic-05 diagnostic: replaces the client's adapter after Activity bootstrap.
 * It does not implement a production native path, Tor readiness, TLS trust, or complete routing.
 */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class NativePostProxyTest {
    private static final String TAG = "PurlNativePostProbe";
    private Context context;
    private boolean oldTor, oldJs, oldSafe, oldAcceptCookies;
    private Field clientField;
    private OkHttpClient oldClient;
    private RedirectCookieFixture bootstrap;
    private NativePostProxyFixture fixture;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        assertTrue("This diagnostic requires proxy override", WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        onMain(() -> { oldAcceptCookies = CookieManager.getInstance().acceptCookie(); CookieManager.getInstance().setAcceptCookie(true); });
        // Connect accessibility for JS-off renderer-content assertions.
        InstrumentationRegistry.getInstrumentation().getUiAutomation();
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor"); clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
        bootstrap = new RedirectCookieFixture();
        bootstrap.page(RedirectCookieFixture.A, "/native-bootstrap", "<html><head><title>native-bootstrap</title><link rel='icon' href='data:,'></head><body>Bootstrap</body></html>");
        clientField.set(null, bootstrap.client(false));
        fixture = new NativePostProxyFixture();
    }

    @After public void tearDown() throws Exception {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) clearProxy();
            if (fixture != null) {
                final var removed = new CountDownLatch(3);
                onMain(() -> {
                    final var cookies = CookieManager.getInstance();
                    cookies.setCookie(fixture.url(0, "/"), fixture.seedCookie() + "=; Path=/; Max-Age=0", ignored -> removed.countDown());
                    cookies.setCookie(fixture.url(0, "/destination"), fixture.redirectCookie() + "=; Path=/destination; Max-Age=0", ignored -> removed.countDown());
                    cookies.setCookie(fixture.url(1, "/destination"), fixture.destinationCookie() + "=; Path=/destination; Max-Age=0", ignored -> removed.countDown());
                });
                assertTrue("Fixture cookie cleanup timed out", removed.await(5, TimeUnit.SECONDS));
            }
        } finally {
            if (clientField != null) clientField.set(null, oldClient);
            if (fixture != null) fixture.close();
            if (bootstrap != null) bootstrap.close();
            onMain(() -> CookieManager.getInstance().setAcceptCookie(oldAcceptCookies));
            if (context != null) {
                SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            }
        }
    }

    @Test public void jsOffNativePostCompletesThroughSocksAndRenders303Destination() throws Exception {
        final var client = new NativeClient();
        try (final var scenario = launch(client)) {
            applyProxy(fixture.proxyPort());
            load(scenario, fixture.url(0, "/form")); awaitTitle(scenario, "native-form-ready");
            tapForm(scenario);
            awaitTitle(scenario, "native-destination-rendered");
            assertDestination(scenario, 0);
            assertSuccessfulPost("/post", 0);
            report(client, "same_origin");
        }
        fixture.assertHealthy(); bootstrap.assertHealthy();
    }

    @Test public void originChangingNativeRedirectSendsDestinationCookieUnlikeAppB6DropRule() throws Exception {
        final var client = new NativeClient();
        try (final var scenario = launch(client)) {
            final var seeded = new CountDownLatch(1);
            onMain(() -> CookieManager.getInstance().setCookie(fixture.url(1, "/destination"), fixture.destinationCookie()
                    + "=seeded; Path=/destination; Secure; HttpOnly; SameSite=Lax", accepted -> { if (accepted) seeded.countDown(); }));
            assertTrue("Destination cookie could not be seeded", seeded.await(5, TimeUnit.SECONDS));
            applyProxy(fixture.proxyPort());
            load(scenario, fixture.url(0, "/form-cross")); awaitTitle(scenario, "native-form-ready");
            tapForm(scenario); awaitTitle(scenario, "native-destination-rendered");
            assertDestination(scenario, 1);
            assertSuccessfulPost("/post-cross", 1);
            final var destination = only("GET", "/destination");
            assertTrue("Native redirect observation: destination cookie was sent despite the app's origin-change drop rule",
                    hasCookie(destination, fixture.destinationCookie() + "=seeded"));
            assertFalse("Destination-path cookie must not be attributed to the initial POST",
                    hasCookie(only("POST", "/post-cross"), fixture.destinationCookie() + "=seeded"));
            Log.i(TAG, "cross_origin_destination_cookie_sent=1 app_B6_equivalent=0 origins_differ_by_port=1");
            report(client, "cross_origin");
        }
        fixture.assertHealthy(); bootstrap.assertHealthy();
    }

    @Test public void initialNativePostCanBeHeldAndDroppedBeforeReturningNull() throws Exception {
        final var client = new NativeClient();
        try (final var scenario = launch(client)) {
            applyProxy(fixture.proxyPort());
            load(scenario, fixture.url(0, "/form")); awaitTitle(scenario, "native-form-ready");
            final var drop = new Gate(); client.gate.set(drop);
            tapForm(scenario); assertTrue("POST never reached the diagnostic gate", drop.entered.await(5, TimeUnit.SECONDS));
            assertEquals("STEP-style hold must precede network POST", 0, count("POST", "/post"));
            drop.allow = false; drop.release.countDown();
            awaitTitle(scenario, "native-post-dropped");
            assertEquals("DROP must produce no native POST", 0, count("POST", "/post"));
            assertEquals(0, count("GET", "/destination"));

            load(scenario, fixture.url(0, "/form")); awaitTitle(scenario, "native-form-ready");
            final var step = new Gate(); client.gate.set(step);
            tapForm(scenario); assertTrue(step.entered.await(5, TimeUnit.SECONDS));
            assertEquals(0, count("POST", "/post"));
            step.allow = true; step.release.countDown();
            awaitTitle(scenario, "native-destination-rendered");
            assertDestination(scenario, 0); assertSuccessfulPost("/post", 0);
            Log.i(TAG, "initial_request_hold=1 initial_request_drop=1 released_native_post=1 response_body_hook=0");
            report(client, "gate");
        } finally { final var gate = client.gate.get(); if (gate != null) gate.release.countDown(); }
        fixture.assertHealthy(); bootstrap.assertHealthy();
    }

    @Test public void unavailableSocksDoesNotFallBackOrReplayPostWhenProxyRecovers() throws Exception {
        final var client = new NativeClient();
        try (final var scenario = launch(client)) {
            applyProxy(fixture.proxyPort());
            load(scenario, fixture.url(0, "/form")); awaitTitle(scenario, "native-form-ready");
            final int beforeReceipts = fixture.receipts().size();
            final int beforeDirect = fixture.directConnections.get(), beforeProxied = fixture.proxyConnections.get();
            final int unavailable;
            try (final var reservation = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) { unavailable = reservation.getLocalPort(); }
            applyProxy(unavailable);
            client.networkFailure = new CountDownLatch(1);
            tapForm(scenario);
            assertTrue("Native unavailable-proxy request did not report an error", client.networkFailure.await(20, TimeUnit.SECONDS));
            assertEquals(beforeReceipts, fixture.receipts().size());
            assertEquals("Unavailable proxy must not connect to a direct endpoint", beforeDirect, fixture.directConnections.get());
            assertEquals("Unavailable proxy must not use an old successful tunnel", beforeProxied, fixture.proxyConnections.get());
            assertEquals(0, count("POST", "/post"));
            applyProxy(fixture.proxyPort());
            // Explicit bounded recovery observation, not a claim about arbitrarily delayed retries.
            SystemClock.sleep(1000);
            assertEquals("Proxy recovery alone must not replay navigation or POST", beforeReceipts, fixture.receipts().size());
            assertEquals(beforeDirect, fixture.directConnections.get());
            assertEquals(beforeProxied, fixture.proxyConnections.get());
            load(scenario, fixture.url(0, "/form")); awaitTitle(scenario, "native-form-ready");
            tapForm(scenario); awaitTitle(scenario, "native-destination-rendered");
            assertDestination(scenario, 0); assertSuccessfulPost("/post", 0);
            Log.i(TAG, "unavailable_proxy_direct_connections=0 unavailable_proxy_requests=0 recovery_replay_1000ms=0 explicit_resubmit=1");
            report(client, "unavailable_recovery");
        }
        fixture.assertHealthy(); bootstrap.assertHealthy();
    }

    private NativeScenario launch(final NativeClient client) throws Exception {
        final var scenario = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, bootstrap.url(RedirectCookieFixture.A, "/native-bootstrap"))));
        try {
            awaitTitle(scenario, "native-bootstrap");
            scenario.onActivity(activity -> {
                final var view = web(activity);
                assertFalse(view.getSettings().getJavaScriptEnabled());
                view.setWebViewClient(client); // Test-only replacement: the production adapter is not exercised below.
                view.getSettings().setBlockNetworkLoads(false);
                CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);
            });
            return scenario;
        } catch (Throwable error) { scenario.close(); throw error; }
    }

    /** Clear the test-only certificate decision before the Activity destroys its WebView. */
    private static final class NativeScenario implements AutoCloseable {
        private final ActivityScenario<WebActivity> scenario;
        NativeScenario(final ActivityScenario<WebActivity> scenario) { this.scenario = scenario; }
        void onActivity(final ActivityScenario.ActivityAction<WebActivity> action) { scenario.onActivity(action); }
        @Override public void close() {
            try { scenario.onActivity(activity -> web(activity).clearSslPreferences()); }
            finally { scenario.close(); }
        }
    }

    private final class NativeClient extends WebViewClient {
        final List<String> intercepted = new CopyOnWriteArrayList<>();
        final AtomicReference<Gate> gate = new AtomicReference<>();
        volatile CountDownLatch networkFailure = new CountDownLatch(1);
        @Override public WebResourceResponse shouldInterceptRequest(final WebView view, final WebResourceRequest request) {
            final String url = request.getUrl().toString();
            if (!fixture.containsUrl(url)) return blocked("outside-fixture");
            intercepted.add(request.getMethod() + " " + request.getUrl().getPath());
            if ("POST".equals(request.getMethod())) {
                final var current = gate.get();
                if (current != null) {
                    current.entered.countDown();
                    try {
                        if (!current.release.await(10, TimeUnit.SECONDS) || !current.allow) return blocked("native-post-dropped");
                    } catch (InterruptedException error) { Thread.currentThread().interrupt(); return blocked("native-post-dropped"); }
                }
            }
            return null; // Native network stack retains the actual request body.
        }
        @Override public void onReceivedSslError(final WebView view, final SslErrorHandler handler, final android.net.http.SslError error) {
            final var saved = SslCertificate.saveState(error.getCertificate());
            final byte[] cert = saved == null ? null : saved.getByteArray("x509-certificate");
            if (fixture.containsUrl(error.getUrl()) && Arrays.equals(fixture.certificate, cert)) handler.proceed();
            else { handler.cancel(); networkFailure.countDown(); }
        }
        @Override public void onReceivedError(final WebView view, final WebResourceRequest request, final WebResourceError error) {
            if (request.isForMainFrame()) networkFailure.countDown();
        }
    }
    private static final class Gate { final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1); volatile boolean allow; }
    private static WebResourceResponse blocked(final String title) {
        return new WebResourceResponse("text/html", "UTF-8", 502, "Diagnostic blocked", Map.of("Cache-Control", "no-store"),
                new ByteArrayInputStream(("<html><head><title>" + title + "</title></head><body>Diagnostic block</body></html>").getBytes(StandardCharsets.UTF_8)));
    }
    private void assertSuccessfulPost(final String postPath, final int destinationOrigin) {
        final var post = only("POST", postPath); final var destination = only("GET", "/destination");
        assertArrayEquals(NativePostProxyFixture.BODY.getBytes(StandardCharsets.US_ASCII), post.body);
        assertEquals(0, post.origin); assertTrue(post.proxied);
        assertEquals(destinationOrigin, destination.origin); assertTrue(destination.proxied); assertEquals(0, destination.body.length);
        assertTrue("Cookie from the native form response must reach the POST", hasCookie(post, fixture.seedCookie() + "=ready"));
        assertTrue("Cookie from 303 must reach destination natively", hasCookie(destination, fixture.redirectCookie() + "=issued"));
        assertEquals("No direct endpoint TCP connection is permitted during native SOCKS routing", 0, fixture.directConnections.get());
        for (final var receipt : fixture.receipts()) assertTrue(receipt.proxied);
    }
    private void assertDestination(final NativeScenario scenario, final int origin) {
        scenario.onActivity(activity -> { assertFalse(web(activity).getSettings().getJavaScriptEnabled()); assertEquals(fixture.url(origin, "/destination"), web(activity).getUrl()); });
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            final var root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            if (root != null) try { if (hasRendererText(root, false)) return; } finally { root.recycle(); }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Destination body was not visible in the native renderer accessibility tree");
    }
    private static boolean hasRendererText(final android.view.accessibility.AccessibilityNodeInfo node, final boolean parentWeb) {
        final boolean inWeb = parentWeb || "android.webkit.WebView".contentEquals(node.getClassName() == null ? "" : node.getClassName());
        if (inWeb && node.getText() != null && node.getText().toString().contains("Native destination café")) return true;
        for (int i = 0; i < node.getChildCount(); i++) { final var child = node.getChild(i); if (child != null) try { if (hasRendererText(child, inWeb)) return true; } finally { child.recycle(); } }
        return false;
    }
    private int count(final String method, final String path) { int n = 0; for (final var receipt : fixture.receipts()) if (method.equals(receipt.method) && path.equals(receipt.path)) n++; return n; }
    private NativePostProxyFixture.Receipt only(final String method, final String path) {
        assertEquals("Expected exactly one " + method + " " + path, 1, count(method, path));
        for (final var receipt : fixture.receipts()) if (method.equals(receipt.method) && path.equals(receipt.path)) return receipt;
        throw new AssertionError("Missing synthetic receipt");
    }
    private static boolean hasCookie(final NativePostProxyFixture.Receipt receipt, final String token) { return Arrays.asList(receipt.headers.getOrDefault("cookie", "").split(";\\s*")).contains(token); }
    private void report(final NativeClient client, final String phase) {
        assertTrue("Initial POST callback must be observable", client.intercepted.stream().anyMatch(value -> value.startsWith("POST ")));
        Log.i(TAG, "phase=" + phase + " direct_tcp=" + fixture.directConnections.get() + " proxied_tcp=" + fixture.proxyConnections.get()
                + " socks_tcp=" + fixture.socksConnections.get() + " intercepted=" + client.intercepted
                + " pre_http_abandoned=" + fixture.preHttpAbandoned.get()
                + " relay_peer_closures=" + fixture.relayPeerClosures.get()
                + " successful_response_body_hook=0 javascript=0 test_certificate_override=1 production_integration=0");
    }
    private static void applyProxy(final int port) throws Exception {
        final var done = new CountDownLatch(1);
        onMain(() -> ProxyController.getInstance().setProxyOverride(new ProxyConfig.Builder()
                .addProxyRule("socks://127.0.0.1:" + port).removeImplicitRules().build(), Runnable::run, done::countDown));
        assertTrue("SOCKS override callback timed out", done.await(5, TimeUnit.SECONDS));
    }
    private static void clearProxy() throws Exception {
        final var done = new CountDownLatch(1);
        onMain(() -> ProxyController.getInstance().clearProxyOverride(Runnable::run, done::countDown));
        assertTrue("Proxy cleanup callback timed out", done.await(5, TimeUnit.SECONDS));
    }
    private static void load(final NativeScenario scenario, final String url) { scenario.onActivity(activity -> web(activity).loadUrl(url)); }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void onMain(final Runnable work) { InstrumentationRegistry.getInstrumentation().runOnMainSync(work); }
    private static void awaitTitle(final NativeScenario scenario, final String expected) {
        final var actual = new AtomicReference<String>(); final long deadline = SystemClock.elapsedRealtime() + 15000;
        do { scenario.onActivity(activity -> actual.set(web(activity).getTitle())); if (expected.equals(actual.get())) return; SystemClock.sleep(50); } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals(expected, actual.get());
    }
    private static void tapForm(final NativeScenario scenario) throws Exception {
        final var point = new float[2]; final var ready = new CountDownLatch(1);
        scenario.onActivity(activity -> {
            final var view = web(activity);
            assertFalse(view.getSettings().getJavaScriptEnabled());
            view.postVisualStateCallback(26, new WebView.VisualStateCallback() {
                @Override public void onComplete(final long requestId) { ready.countDown(); }
            });
        });
        assertTrue("Native form was not painted", ready.await(5, TimeUnit.SECONDS));
        // Title/paint completion can precede the host ScrollView's new layout,
        // particularly after the deliberately small dropped-response document.
        final var buttonVisible = new java.util.concurrent.atomic.AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            scenario.onActivity(activity -> {
                final var view = web(activity);
                final int buttonHeight = Math.round(220 * view.getScale());
                view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), buttonHeight), true);
                final var origin = new int[2]; view.getLocationOnScreen(origin);
                final var visible = new Rect();
                if (view.getGlobalVisibleRect(visible)
                        && visible.intersect(origin[0], origin[1], origin[0] + view.getWidth(),
                                origin[1] + buttonHeight)) {
                    point[0] = visible.exactCenterX(); point[1] = visible.exactCenterY();
                    buttonVisible.set(true);
                }
            });
            if (buttonVisible.get()) break;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue("Native form button was not visible", buttonVisible.get());
        final long downAt = SystemClock.uptimeMillis();
        final var down = MotionEvent.obtain(downAt, downAt, MotionEvent.ACTION_DOWN, point[0], point[1], 0); down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(down); } finally { down.recycle(); }
        SystemClock.sleep(60);
        final var up = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point[0], point[1], 0); up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(up); } finally { up.recycle(); }
    }
}
