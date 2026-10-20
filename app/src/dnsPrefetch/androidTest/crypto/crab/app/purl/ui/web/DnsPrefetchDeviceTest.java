package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.dnsprefetch.StaticDnsPrefetchTrial;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.ResponseBody;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Excluded synthetic TLS/SOCKS investigation. No real Tor circuit or I2P composition claim. */
@IsolatedTorProbe
public final class DnsPrefetchDeviceTest {
    private String nonce;
    private final Map<String, Integer> patches = new ConcurrentHashMap<>();
    private final AtomicBoolean filtering = new AtomicBoolean();
    private final Map<String, String> policies = new ConcurrentHashMap<>();
    private final AtomicReference<String> currentCell = new AtomicReference<>("setup");

    @Test public void staticFilteringAndDynamicHoldoutsHavePositiveDnsAndCompatibilityControls() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit DNS-prefetch investigation", "true".equals(args.getString("purlDnsPrefetch")));
        nonce = args.getString("purlDnsPrefetchNonce");
        assertNotNull(nonce); assertTrue(nonce.matches("[0-9a-f]{32}"));
        assertEquals(Integer.parseInt(args.getString("purlDnsPrefetchExpectedSdk")), android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var cm = context.getSystemService(ConnectivityManager.class);
        for (final var network : cm.getAllNetworks()) {
            final var capabilities = cm.getNetworkCapabilities(network);
            assertFalse("Never change or measure across a preexisting VPN", capabilities != null
                    && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
        }
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        emit(new JSONObject().put("event", "identity").put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("abi", "x86_64").put("page_size", 4096).put("provider", provider.packageName)
                .put("version", provider.versionName).put("uid", android.os.Process.myUid()));
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var field = TorUtils.class.getDeclaredField("httpClientNoTor"); field.setAccessible(true);
        final var oldClient = TorUtils.getHttpClient(false);
        OkHttpClient direct = null, proxy = null;
        try (final var origin = new ArchivePolicyFixture(); final var socks = new ViewerOwnedSocksFixture(origin.url("/"), (host, port) -> {
            try {
                emit(new JSONObject().put("event", "refused_native_destination").put("cell", currentCell.get())
                        .put("host", host).put("port", port).put("expected_origin", origin.url("/"))
                        .put("forwarded", false));
            } catch (Exception failure) { throw new AssertionError(failure); }
        })) {
            final Interceptor filter = chain -> {
                if (!origin.owns(chain.request().url().toString())) throw new IOException("Outside synthetic origin");
                final var response = chain.proceed(chain.request());
                final String path = chain.request().url().encodedPath();
                final var builder = response.newBuilder();
                if (policies.containsKey(path)) builder.header("Content-Security-Policy", policies.get(path));
                if (path.contains("_header_")) builder.header("Link", "<//" + headerHost(path) + ">; rel=dns-prefetch");
                final var body = response.body();
                if (body == null || body.contentType() == null || !body.contentType().type().equals("text")
                        || !body.contentType().subtype().equals("html")) return builder.build();
                final byte[] bytes;
                try (body) { bytes = boundedBytes(body.byteStream()); }
                if (bytes.length > StaticDnsPrefetchTrial.MAX_BYTES) throw new IOException("Trial response bound");
                final boolean selected = filtering.get();
                final var result = selected ? StaticDnsPrefetchTrial.filter(bytes, () -> chain.call().isCanceled()) : null;
                patches.put(path, result == null ? 0 : result.changedAttributes);
                final byte[] delivered = result == null ? bytes : result.bytes;
                return builder.header("Content-Length", Integer.toString(delivered.length))
                        .body(ResponseBody.create(delivered, body.contentType())).build();
            };
            direct = origin.client.newBuilder().addInterceptor(filter).build();
            proxy = origin.client.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, socks.endpoint()))
                    .dns(host -> { throw new UnknownHostException("Selected proxy client forbids local DNS"); })
                    .addInterceptor(filter).build();
            field.set(null, direct);
            final var selectedProxy = proxy;
            try (final var controller = new TorFixtureController(socks.endpoint(), ignored -> selectedProxy)) {
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
                resolve("before");
                for (final boolean tor : new boolean[]{false, true}) {
                    SharedPreferencesUtils.setAppUseTor(context, tor);
                    for (final boolean filtered : new boolean[]{false, true}) {
                        filtering.set(filtered);
                        for (final String kind : new String[]{"static_off", "static_on", "dom", "write", "inner", "srcdoc", "header"}) {
                            final boolean scripts = !kind.equals("static_off");
                            final String cell = (tor ? "tor" : "direct") + "_" + kind + "_" + (filtered ? "filtered" : "baseline");
                            final String path = "/" + cell, host = host(cell);
                            currentCell.set(cell);
                            origin.html(path, document(kind, cell, host));
                            SharedPreferencesUtils.setAppUseJavascript(context, scripts);
                            try (final ActivityScenario<WebActivity> viewer = ActivityScenario.launch(new Intent(context, WebActivity.class)
                                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, origin.url(path)));
                                 final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                                if (tor && scripts) chooseScripts(viewer);
                                awaitTitle(viewer, cell, scripts, tor);
                                if (scripts) assertJavascript(viewer, "window.hintsCreated===1", "Actual static/dynamic fixture executed");
                                assertEquals("Static rel patch count", filtered && kind.startsWith("static") ? 1 : 0,
                                        (int) patches.get(path));
                                SystemClock.sleep(2500);
                                emit(new JSONObject().put("event", "hint").put("cell", cell).put("kind", kind)
                                        .put("route", tor ? "controlled_tor" : "direct").put("scripts", scripts)
                                        .put("filtered", filtered).put("host", host).put("patches", patches.get(path))
                                        .put("observation_ms", 2500));
                            }
                            awaitIdle(context);
                        }
                        compatibility(origin, tor, filtered);
                    }
                }
                resolve("after");
                assertTrue("Actual selected SOCKS/TLS exchanges", socks.connects.get() > 0);
                origin.healthy(); socks.healthy();
                emit(new JSONObject().put("event", "component_complete").put("http_requests", origin.receipts().size())
                        .put("socks_connects", socks.connects.get()).put("outside_observer_required", true)
                        .put("production_filter_enabled", false).put("i2p_composition_verified", false));
            }
        } finally {
            field.set(null, oldClient);
            for (final var client : new OkHttpClient[]{direct, proxy}) if (client != null) {
                client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
            }
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private void compatibility(ArchivePolicyFixture origin, boolean tor, boolean filtered) throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        final String cell = (tor ? "tor" : "direct") + "_compat_" + (filtered ? "filtered" : "baseline");
        final String base = "/" + cell;
        currentCell.set(cell);
        final String inline = "window.compatInline=1;fetch('" + base + "_fetch',{method:'POST',body:'fetch-č'})"
                + ".then(r=>r.text()).then(v=>window.fetchResult=v);let x=new XMLHttpRequest();"
                + "x.open('POST','" + base + "_xhr');x.onload=()=>window.xhrResult=x.responseText;x.send('xhr-č');";
        final String good = "window.goodSri=1;", bad = "window.badSri=1;";
        final String csp = "default-src 'self'; script-src 'self' 'sha256-" + hash(inline) + "'; style-src 'self'; img-src 'self' data:; frame-src 'self'; form-action 'self'";
        policies.put(base, csp);
        origin.put(base + "_css", "text/css; charset=utf-8", "#styleprobe{color:rgb(17, 34, 51)}".getBytes(StandardCharsets.UTF_8));
        origin.put(base + "_good", "application/javascript", good.getBytes(StandardCharsets.UTF_8));
        origin.put(base + "_bad", "application/javascript", bad.getBytes(StandardCharsets.UTF_8));
        origin.put(base + "_fetch", "text/plain; charset=utf-8", "fetch-ok".getBytes(StandardCharsets.UTF_8));
        origin.put(base + "_xhr", "text/plain; charset=utf-8", "xhr-ok".getBytes(StandardCharsets.UTF_8));
        origin.put(base + "_png", "image/png", Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="));
        origin.html(base + "_frame", "<!doctype html><html><head><title>frame</title></head><body>frame-ok</body></html>");
        origin.html(base + "_next", "<!doctype html><html><head><title>next</title></head><body>next-ok</body></html>");
        origin.html(base + "_form", "<!doctype html><html><head><title>form_result</title></head><body>form-ok</body></html>");
        origin.html(base, "<!doctype html><html><head><meta charset=utf-8><title>" + cell + "</title><link rel=icon href='data:,'>"
                + "<link id=mixed rel='dns-prefetch stylesheet' href='" + base + "_css'>"
                + "<script>" + inline + "</script><script>window.badCsp=1;</script>"
                + "<script src='" + base + "_good' integrity='sha256-" + hash(good) + "'></script>"
                + "<script src='" + base + "_bad' integrity='sha256-" + hash("different bytes") + "'></script></head>"
                + "<body><p id=text>Čeština 日本語 🙂</p><p id=styleprobe>style</p><img id=pixel src='" + base + "_png'>"
                + "<iframe id=frame src='" + base + "_frame'></iframe><a id=next href='" + base + "_next'>Next</a>"
                + "<form id=form method=post action='" + base + "_form'><input name=field value='form-č'><button id=submit>Send</button></form>"
                + "</body></html>");
        try (final ActivityScenario<WebActivity> viewer = ActivityScenario.launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, origin.url(base)));
             final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
            if (tor) chooseScripts(viewer);
            awaitTitle(viewer, cell, true, tor);
            assertJavascript(viewer, "window.compatInline===1 && window.goodSri===1 && typeof window.badSri==='undefined'"
                    + " && typeof window.badCsp==='undefined' && window.fetchResult==='fetch-ok' && window.xhrResult==='xhr-ok'"
                    + " && document.getElementById('text').textContent==='Čeština 日本語 🙂'"
                    + " && getComputedStyle(document.getElementById('styleprobe')).color==='rgb(17, 34, 51)'"
                    + " && document.getElementById('pixel').complete && document.getElementById('pixel').naturalWidth===1"
                    + " && document.getElementById('frame').contentDocument.body.textContent==='frame-ok'"
                    + " && document.getElementById('mixed').relList.contains('stylesheet')", "Normal resources, UTF-8 and actual CSP/SRI enforcement");
            assertEquals(filtered ? 1 : 0, (int) patches.get(base));
            assertWire(origin, "POST", base + "_fetch", "fetch-č"); assertWire(origin, "POST", base + "_xhr", "xhr-č");
            evaluate(viewer, "document.getElementById('next').click();true");
            awaitTitle(viewer, "next", true, tor);
        }
        awaitIdle(context);
        try (final ActivityScenario<WebActivity> viewer = ActivityScenario.launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, origin.url(base)));
             final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
            if (tor) chooseScripts(viewer);
            awaitTitle(viewer, cell, true, tor);
            evaluate(viewer, "document.getElementById('submit').click();true");
            awaitTitle(viewer, "form_result", true, tor);
            assertWire(origin, "POST", base + "_form", "field=form-%C4%8D");
        }
        awaitIdle(context);
        emit(new JSONObject().put("event", "compatibility").put("cell", cell).put("route", tor ? "controlled_tor" : "direct")
                .put("filtered", filtered).put("passed", true).put("csp", csp).put("security_controls_preserved", true));
    }

    private static String document(String kind, String title, String host) {
        final String link = "<link rel='dns-prefetch' href='//" + host + "'>";
        String hint = "", script = "window.hintsCreated=1;";
        if (kind.startsWith("static")) hint = link;
        else if (kind.equals("dom")) script += "let l=document.createElement('link');l.rel='dns-prefetch';l.href='//" + host + "';document.head.appendChild(l);";
        else if (kind.equals("write")) script += "document.write(\"" + link + "\");";
        else if (kind.equals("inner")) script += "let d=document.createElement('div');document.head.appendChild(d);d.innerHTML=\"" + link + "\";";
        else if (kind.equals("srcdoc")) hint = "<iframe srcdoc=\"<!doctype html><html><head>" + link + "</head><body>frame</body></html>\"></iframe>";
        return "<!doctype html><html><head><meta charset=utf-8><title>" + title + "</title><link rel=icon href='data:,'>"
                + (kind.equals("srcdoc") ? "" : hint) + "<script>" + script + "</script></head><body>Controlled hint fixture"
                + (kind.equals("srcdoc") ? hint : "") + "</body></html>";
    }

    private String host(String cell) { return "purl-i2p-pf-" + cell.replace('_', '-') + "-" + nonce.substring(0, 12) + ".example.com"; }
    private String headerHost(String path) { return host(path.substring(1)); }
    private static String hash(String value) throws Exception {
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }
    private static byte[] boundedBytes(java.io.InputStream input) throws IOException {
        final var out = new java.io.ByteArrayOutputStream();
        final byte[] buffer = new byte[4096];
        while (out.size() <= StaticDnsPrefetchTrial.MAX_BYTES) {
            final int count = input.read(buffer, 0, Math.min(buffer.length, StaticDnsPrefetchTrial.MAX_BYTES + 1 - out.size()));
            if (count < 0) return out.toByteArray();
            if (count == 0) throw new IOException("Trial stream made no progress");
            out.write(buffer, 0, count);
        }
        throw new IOException("Trial response bound");
    }
    private void resolve(String phase) throws Exception {
        final String host = host("resolver_" + phase);
        final var task = new FutureTask<>(() -> { try { InetAddress.getAllByName(host); } catch (UnknownHostException expected) { } return true; });
        final var thread = new Thread(task, "p053-prefetch-resolver-control"); thread.start();
        try { assertTrue(task.get(10, TimeUnit.SECONDS)); }
        finally { thread.join(1000); assertFalse("Original resolver control retired", thread.isAlive()); }
        emit(new JSONObject().put("event", "resolver").put("phase", phase).put("host", host));
    }
    private void emit(JSONObject event) throws Exception {
        android.util.Log.i("PurlDnsPrefetch053", event.put("nonce", nonce).put("wall_ms", System.currentTimeMillis())
                .put("elapsed_ms", SystemClock.elapsedRealtime()).toString());
    }
    private static void chooseScripts(ActivityScenario<WebActivity> scenario) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 5000;
        final var chosen = new AtomicBoolean();
        do {
            BoundedActivityAction.onActivity(scenario, activity -> {
                try {
                    final var field = WebActivity.class.getDeclaredField("torJavaScriptDialog"); field.setAccessible(true);
                    final var dialog = (androidx.appcompat.app.AlertDialog) field.get(activity);
                    if (dialog != null && dialog.isShowing()) {
                        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick(); chosen.set(true);
                    }
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            if (chosen.get()) return;
            SystemClock.sleep(40);
        } while (SystemClock.elapsedRealtime() < until);
        fail("Original viewer's explicit Tor script choice unavailable");
    }
    private static void awaitTitle(ActivityScenario<WebActivity> scenario, String title, boolean scripts, boolean tor) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 15000;
        final var ready = new AtomicBoolean();
        do {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final WebView web = activity.findViewById(R.id.activity_web_view);
                if (web == null || !title.equals(web.getTitle()) || web.getProgress() != 100) return;
                assertEquals(scripts, web.getSettings().getJavaScriptEnabled());
                final var notice = (TextView) activity.findViewById(R.id.tor_privacy_notice);
                if (tor) { assertEquals(View.VISIBLE, notice.getVisibility()); assertEquals(activity.getString(R.string.tor_network_privacy_limits), notice.getText().toString()); }
                try {
                    final var rendererField = WebActivity.class.getDeclaredField("renderer"); rendererField.setAccessible(true);
                    final var owner = rendererField.get(activity); assertNotNull(owner);
                    final var leaseField = owner.getClass().getDeclaredField("lease"); leaseField.setAccessible(true);
                    final var lease = (NativeFormProxyCoordinator.RouteLease) leaseField.get(owner);
                    assertNotNull(lease); assertTrue(lease.isCurrent());
                    assertEquals(tor ? NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION : NativeRouteIdentity.Policy.DIRECT_HTTP, lease.identity().policy());
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                ready.set(true);
            });
            if (ready.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail("Original renderer did not finish " + title);
    }
    private static void assertJavascript(ActivityScenario<WebActivity> scenario, String expression, String message) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 10000;
        do {
            if ("true".equals(evaluate(scenario, expression))) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail(message + ": " + expression);
    }
    private static String evaluate(ActivityScenario<WebActivity> scenario, String expression) throws Exception {
        final var value = new AtomicReference<String>(); final var done = new java.util.concurrent.CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                .evaluateJavascript(expression, result -> { value.set(result); done.countDown(); }));
        assertTrue("Bounded JavaScript observation", done.await(2, TimeUnit.SECONDS)); return value.get();
    }
    private static void awaitIdle(android.content.Context context) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 10000;
        do {
            final var task = new FutureTask<>(() -> NativeFormProxyCoordinator.getInstance(context).availability());
            final var handler = new Handler(Looper.getMainLooper()); handler.post(task);
            final NativeFormProxyCoordinator.Availability state;
            try { state = task.get(1000, TimeUnit.MILLISECONDS); }
            finally { task.cancel(false); handler.removeCallbacks(task); }
            if (state == NativeFormProxyCoordinator.Availability.IDLE) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail("Original renderer/native broker/proxy did not retire");
    }
    private static void assertWire(ArchivePolicyFixture origin, String method, String path, String body) {
        synchronized (origin.wireRequests) {
            assertTrue("Actual original request bytes " + path, origin.wireRequests.stream().anyMatch(request -> request.method.equals(method)
                    && request.path.equals(path) && new String(request.body, StandardCharsets.UTF_8).equals(body)));
        }
    }
}
