package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.B;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.acsbendi.requestinspectorwebview.RequestInspectorWebViewClient;
import com.acsbendi.requestinspectorwebview.WebViewRequest;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * EXPERIMENT ONLY: retained-response GET navigation, not a production routing guarantee.
 * Uses a separate WebView in an archive-mode Activity; does not exercise TorController,
 * consent, history fidelity, service-worker/cache bypasses, or production navigation tokens.
 * A passing probe is evidence only for the installed provider and the measured cases.
 */
@RunWith(AndroidJUnit4.class)
public class RedirectHandoffProbeTest {
    private Context context;
    private boolean oldTor, oldJs, oldSafe, oldAccept;
    private CookieManager cookies;
    private final List<String[]> cleanup = new ArrayList<>();

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            cookies = CookieManager.getInstance();
            oldAccept = cookies.acceptCookie();
            cookies.setAcceptCookie(true);
        });
    }

    @After public void tearDown() throws Exception {
        try {
            for (final var entry : cleanup) setCookie(entry[0], entry[1]);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> cookies.setAcceptCookie(oldAccept));
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    @Test public void finalGetHasDestinationIdentityAndOneWireFetchOnBothTransports() throws Exception {
        for (final boolean proxied : new boolean[]{false, true}) {
            for (final boolean crossOrigin : new boolean[]{false, true}) {
                try (final var fixture = new RedirectCookieFixture()) {
                    final String host = crossOrigin ? B : A;
                    final var start = fixture.url(A, "/p015/old/start");
                    final var end = fixture.url(host, "/p015/new/end");
                    final var original = "p015_original_" + UUID.randomUUID().toString().replace("-", "");
                    final var destination = "p015_destination_" + UUID.randomUUID().toString().replace("-", "");
                    seed(start, original, "/", "original");
                    seed(end, destination, "/p015/new/end", "secret");
                    fixture.redirect(A, "/p015/old/start", 302, end);
                    fixture.reply(host, "/p015/new/end", crossOrigin ? 200 : 404,
                            "X-Purl-Probe: retained\r\n", page("handoff-ready"));
                    fixture.page(host, "/p015/new/asset", "not-an-image");
                    try (final var probe = new Probe(fixture.client(proxied), Mode.NORMAL)) {
                        probe.load(start);
                        probe.awaitTitle("handoff-ready");
                        final var identity = probe.identity();
                        assertEquals(end, identity.getString(0));
                        assertEquals(HttpUrl.get(end).scheme() + "://" + HttpUrl.get(end).host()
                                + ":" + HttpUrl.get(end).port(), identity.getString(1));
                        assertEquals(end, identity.getString(2));
                        assertTrue(identity.getString(4).contains("žluťoučký"));
                        assertEquals(end, probe.viewUrl());
                        assertEquals(1, probe.handoffs.get());
                        assertEquals(1, probe.consumed.get());
                        assertEquals(crossOrigin ? 200 : 404, probe.deliveredStatus.get());
                        assertEquals("retained", probe.deliveredHeaders.get().get("X-Purl-Probe"));
                        assertNull(probe.failure.get());
                    }
                    final var first = only(fixture, A, "/p015/old/start");
                    final var last = only(fixture, host, "/p015/new/end");
                    assertTrue(first.cookie.contains(original + "=original"));
                    assertFalse(last.cookie != null && last.cookie.contains(destination + "=secret"));
                    if (crossOrigin) assertNull(last.cookie);
                    else assertTrue(last.cookie.contains(original + "=original"));
                    only(fixture, host, "/p015/new/asset");
                    assertEquals("No final-URL refetch or wrong-base asset", 3, fixture.receipts().size());
                    for (final var receipt : fixture.receipts()) {
                        assertEquals(proxied, receipt.proxied);
                        assertFalse("Internal marker reached the wire", receipt.headers.containsKey(Probe.MARKER));
                    }
                    if (proxied) assertEquals(0, fixture.directConnections.get());
                    fixture.assertHealthy();
                }
            }
        }
    }

    @Test public void formPost303HandsOffFinalGetWithoutReplayingEitherRequest() throws Exception {
        for (final boolean proxied : new boolean[]{false, true}) {
            try (final var fixture = new RedirectCookieFixture()) {
                final var start = fixture.url(A, "/p015/post/start");
                final var end = fixture.url(B, "/p015/new/end");
                fixture.page(A, "/p015/form", "<!doctype html><title>form-ready</title>"
                        + "<link rel='icon' href='data:,'><form id='f' method='post' action='" + start
                        + "'><input name='value' value='fixture-post'></form>");
                fixture.redirect(A, "/p015/post/start", 303, end);
                fixture.page(B, "/p015/new/end", page("post-ready"));
                fixture.page(B, "/p015/new/asset", "not-an-image");
                try (final var probe = new Probe(fixture.client(proxied), Mode.NORMAL)) {
                    probe.load(fixture.url(A, "/p015/form"));
                    probe.awaitTitle("form-ready");
                    probe.javascript("document.getElementById('f').requestSubmit()");
                    probe.awaitTitle("post-ready");
                    final var identity = probe.identity();
                    assertEquals(end, identity.getString(0));
                    // This is a deliberately recorded limitation, not accepted redirect semantics:
                    // app loadUrl starts a fresh navigation and loses the referring document.
                    assertEquals("Experimental carrier does not preserve document.referrer", "", identity.getString(3));
                    assertEquals(1, probe.consumed.get());
                    assertNull(probe.failure.get());
                }
                final var post = only(fixture, A, "/p015/post/start");
                assertEquals("POST", post.method);
                assertEquals("Inspector must capture the navigation form body", "value=fixture-post", post.body);
                final var get = only(fixture, B, "/p015/new/end");
                assertEquals("GET", get.method);
                assertEquals("", get.body);
                assertEquals(fixture.url(A, "/p015/form"), post.headers.get("referer"));
                assertEquals("OkHttp retains the original Referer while the carrier loses DOM referrer",
                        post.headers.get("referer"), get.headers.get("referer"));
                assertEquals(4, fixture.receipts().size());
                for (final var receipt : fixture.receipts()) {
                    assertEquals(proxied, receipt.proxied);
                    assertFalse(receipt.headers.containsKey(Probe.MARKER));
                }
                if (proxied) assertEquals(0, fixture.directConnections.get());
                fixture.assertHealthy();
            }
        }
    }

    @Test public void missingMarkerAndCancelledCarrierFailWithoutFinalUrlRefetch() throws Exception {
        for (final var mode : new Mode[]{Mode.OMIT_MARKER, Mode.CANCEL_BEFORE_LOAD}) {
            try (final var fixture = new RedirectCookieFixture()) {
                fixture.redirect(A, "/p015/start", 302, fixture.url(B, "/p015/end"));
                fixture.page(B, "/p015/end", "<title>must-not-render</title>");
                try (final var probe = new Probe(fixture.client(true), mode)) {
                    probe.load(fixture.url(A, "/p015/start"));
                    assertTrue("Carrier interception timeout", probe.rejected.await(10, TimeUnit.SECONDS));
                    probe.awaitTitle("probe-blocked");
                    assertTrue("Retained response cleanup timeout", probe.pendingClosed.await(5, TimeUnit.SECONDS));
                    assertEquals(0, probe.consumed.get());
                    assertEquals(1, probe.closedPending.get());
                    assertNull(probe.failure.get());
                }
                only(fixture, A, "/p015/start");
                only(fixture, B, "/p015/end");
                assertEquals(2, fixture.receipts().size());
                assertEquals(0, fixture.directConnections.get());
                fixture.assertHealthy();
            }
        }
    }

    @Test public void unavailableSelectedProxyFailsWithoutDirectReceipts() throws Exception {
        try (final var fixture = new RedirectCookieFixture();
             final var unavailable = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            final int port = unavailable.getLocalPort();
            unavailable.close();
            final var client = fixture.configure(TorUtils.createTorClient(new InetSocketAddress("127.0.0.1", port)));
            try (final var probe = new Probe(client, Mode.NORMAL)) {
                probe.load(fixture.url(A, "/p015/unavailable"));
                probe.awaitTitle("probe-blocked");
                assertTrue(probe.failure.get() instanceof IOException);
                assertEquals(0, probe.handoffs.get());
            }
            assertTrue(fixture.receipts().isEmpty());
            assertEquals(0, fixture.directConnections.get());
            fixture.assertHealthy();
        }
    }

    private enum Mode { NORMAL, OMIT_MARKER, CANCEL_BEFORE_LOAD }

    private final class Probe implements AutoCloseable {
        private static final String MARKER = "x-purl-test-handoff";
        final ActivityScenario<WebActivity> scenario;
        final AtomicInteger handoffs = new AtomicInteger(), consumed = new AtomicInteger(), closedPending = new AtomicInteger();
        final AtomicInteger deliveredStatus = new AtomicInteger();
        final AtomicReference<Map<String, String>> deliveredHeaders = new AtomicReference<>();
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final CountDownLatch rejected = new CountDownLatch(1);
        final CountDownLatch pendingClosed = new CountDownLatch(1);
        // Closing an unread OkHttp body may drain a socket. Never do it on the UI thread.
        final ThreadPoolExecutor cleanupWorker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(4));
        final AtomicReference<Pending> pending = new AtomicReference<>();
        final AtomicBoolean closed = new AtomicBoolean();
        volatile String expectedCarrier;
        WebView web;

        Probe(final OkHttpClient client, final Mode mode) {
            // No URL extra: the host Activity starts in archive mode without navigation.
            scenario = ActivityScenario.launch(new Intent(context, WebActivity.class));
            scenario.onActivity(activity -> {
                web = new WebView(activity);
                activity.addContentView(web, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                web.setWebViewClient(new RequestInspectorWebViewClient(web) {
                    @Override public boolean shouldOverrideUrlLoading(final WebView view, final WebResourceRequest request) {
                        return false; // Do not convert navigation POST or promote frames.
                    }

                    @Override public void onPageStarted(final WebView view, final String url, final Bitmap icon) {
                        super.onPageStarted(view, "[redacted]", icon);
                    }

                    @Override public WebResourceResponse shouldInterceptRequest(final WebView view, final WebViewRequest request) {
                        final String marker = request.getHeaders().get(MARKER);
                        if (closed.get()) return blocked();
                        if (marker != null || (request.isForMainFrame() && normalized(request.getUrl()).equals(expectedCarrier))) {
                            final var saved = pending.getAndSet(null);
                            if (saved != null && request.isForMainFrame() && request.getMethod().equals("GET")
                                    && saved.nonce.equals(marker) && saved.address.equals(normalized(request.getUrl()))) {
                                try {
                                    final var response = adapt(saved.response);
                                    deliveredStatus.set(response.getStatusCode());
                                    deliveredHeaders.set(response.getResponseHeaders());
                                    consumed.incrementAndGet();
                                    return response;
                                } catch (Exception error) {
                                    saved.response.close();
                                    failure.compareAndSet(null, error);
                                }
                            } else if (saved != null) closePending(saved);
                            rejected.countDown();
                            return blocked();
                        }
                        if (!request.getUrl().startsWith("https://")) return empty();
                        Response response = null;
                        try {
                            final var builder = new Request.Builder().url(request.getUrl());
                            for (final var header : request.getHeaders().entrySet()) {
                                if (!header.getKey().equalsIgnoreCase(MARKER)) builder.header(header.getKey(), header.getValue());
                            }
                            final var method = request.getMethod();
                            final var media = MediaType.parse(request.getHeaders().getOrDefault("content-type", "application/octet-stream"));
                            builder.method(method, method.equals("GET") || method.equals("HEAD")
                                    ? null : RequestBody.create(media, request.getBody()));
                            response = RedirectCookieUtils.createCall(client, builder.build(), request.isForMainFrame(),
                                    () -> { }, () -> { }).execute();
                            final String finalAddress = response.request().url().toString();
                            if (request.isForMainFrame() && !normalized(request.getUrl()).equals(normalized(finalAddress))) {
                                if (!response.request().method().equals("GET")) throw new IOException("Probe supports final GET only");
                                final var saved = new Pending(response, normalized(finalAddress));
                                final var replaced = pending.getAndSet(saved);
                                if (replaced != null) closePending(replaced);
                                response = null;
                                expectedCarrier = saved.address;
                                handoffs.incrementAndGet();
                                view.post(() -> {
                                    if (closed.get()) { discardPending(); return; }
                                    if (mode == Mode.CANCEL_BEFORE_LOAD) discardPending();
                                    final var headers = new HashMap<String, String>();
                                    if (mode != Mode.OMIT_MARKER) headers.put(MARKER, saved.nonce);
                                    view.loadUrl(finalAddress, headers);
                                });
                                return empty();
                            }
                            final var result = adapt(response);
                            response = null; // WebView owns the stream after this return.
                            return result;
                        } catch (Exception error) {
                            failure.compareAndSet(null, error);
                            return blocked();
                        } finally {
                            if (response != null) response.close();
                        }
                    }
                });
                // The inspector enables these during construction. Apply the probe's explicit settings last.
                web.getSettings().setJavaScriptEnabled(true);
                web.getSettings().setSafeBrowsingEnabled(false);
                web.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_NO_CACHE);
            });
        }

        void load(final String url) { scenario.onActivity(activity -> web.loadUrl(url)); }
        void javascript(final String script) { scenario.onActivity(activity -> web.evaluateJavascript(script, ignored -> { })); }
        String viewUrl() {
            final var value = new AtomicReference<String>();
            scenario.onActivity(activity -> value.set(web.getUrl()));
            return value.get();
        }
        JSONArray identity() throws Exception {
            final var done = new CountDownLatch(1);
            final var value = new AtomicReference<String>();
            scenario.onActivity(activity -> web.evaluateJavascript(
                    "JSON.stringify([document.URL,location.origin,document.baseURI,document.referrer,document.body.textContent])",
                    result -> { value.set(result); done.countDown(); }));
            assertTrue("DOM evaluation timeout", done.await(5, TimeUnit.SECONDS));
            return new JSONArray((String) new org.json.JSONTokener(value.get()).nextValue());
        }
        void awaitTitle(final String expected) {
            final var title = new AtomicReference<String>();
            final long deadline = SystemClock.elapsedRealtime() + 12000;
            do {
                scenario.onActivity(activity -> title.set(web.getTitle()));
                if (expected.equals(title.get())) return;
                SystemClock.sleep(50);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals("Probe did not reach expected document; adapter failure=" + failure.get(), expected, title.get());
        }
        void closePending(final Pending value) {
            cleanupWorker.execute(() -> {
                try { value.response.close(); }
                catch (Exception error) { failure.compareAndSet(null, error); }
                finally { closedPending.incrementAndGet(); pendingClosed.countDown(); }
            });
        }
        void discardPending() { final var value = pending.getAndSet(null); if (value != null) closePending(value); }
        @Override public void close() throws Exception {
            closed.set(true);
            discardPending();
            try {
                scenario.onActivity(activity -> {
                    web.stopLoading();
                    ((ViewGroup) web.getParent()).removeView(web);
                    web.destroy();
                });
            } finally {
                try {
                    cleanupWorker.shutdown();
                    assertTrue("Cleanup worker did not stop", cleanupWorker.awaitTermination(5, TimeUnit.SECONDS));
                } finally { scenario.close(); }
            }
        }
    }

    private static final class Pending {
        final Response response;
        final String address, nonce = UUID.randomUUID().toString();
        Pending(final Response response, final String address) { this.response = response; this.address = address; }
    }

    private static WebResourceResponse adapt(final Response response) throws IOException {
        final var type = response.body().contentType();
        final var headers = new HashMap<String, String>();
        for (final var name : response.headers().names()) {
            if (name.equalsIgnoreCase("Set-Cookie")) continue;
            final var values = response.headers(name);
            // This bounded fixture deliberately has no repeated headers. Refuse to invent folding semantics.
            if (values.size() != 1) throw new IOException("Probe does not flatten repeated headers");
            headers.put(name, values.get(0));
        }
        return new WebResourceResponse(type == null ? null : type.type() + "/" + type.subtype(),
                type == null || type.charset() == null ? null : type.charset().name(), response.code(),
                WebResponseUtils.reasonPhrase(response.message()), headers, response.body().byteStream());
    }
    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content", Map.of(), new ByteArrayInputStream(new byte[0]));
    }
    private static WebResourceResponse blocked() {
        return new WebResourceResponse("text/html", "UTF-8", 502, "Probe blocked", Map.of("Cache-Control", "no-store"),
                new ByteArrayInputStream("<title>probe-blocked</title><link rel='icon' href='data:,'>".getBytes(StandardCharsets.UTF_8)));
    }
    private static String normalized(final String url) {
        final var parsed = HttpUrl.parse(url);
        return parsed == null ? url : parsed.newBuilder().fragment(null).build().toString();
    }
    private static String page(final String title) {
        return "<!doctype html><meta charset='UTF-8'><title>loading</title><link rel='icon' href='data:,'>"
                + "<body>žluťoučký<script>function done(){document.title=" + JSONObject.quote(title)
                + ";}</script><img src='asset' onload='done()' onerror='done()'></body>";
    }
    private static RedirectCookieFixture.Receipt only(final RedirectCookieFixture fixture, final String host, final String path) {
        final var found = new ArrayList<RedirectCookieFixture.Receipt>();
        for (final var receipt : fixture.receipts()) if (receipt.host.equals(host) && receipt.path.equals(path)) found.add(receipt);
        assertEquals("Exactly one receipt at " + host + path, 1, found.size());
        return found.get(0);
    }
    private void seed(final String url, final String name, final String path, final String value) throws Exception {
        final var deletion = name + "=; Max-Age=0; Path=" + path + "; Secure";
        cleanup.add(new String[]{url, deletion});
        setCookie(url, deletion);
        setCookie(url, name + "=" + value + "; Path=" + path + "; Secure; HttpOnly");
    }
    private void setCookie(final String url, final String value) throws Exception {
        final var done = new CountDownLatch(1);
        final var accepted = new AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> cookies.setCookie(url, value, result -> {
            accepted.set(Boolean.TRUE.equals(result)); done.countDown();
        }));
        assertTrue("Cookie callback timeout", done.await(5, TimeUnit.SECONDS));
        assertTrue("Cookie rejected", accepted.get());
    }
}
