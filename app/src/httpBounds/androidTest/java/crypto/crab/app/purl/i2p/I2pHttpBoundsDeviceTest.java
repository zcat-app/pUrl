package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Intent;
import android.os.Build;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;
import okhttp3.internal.http2.PurlBoundsTrial;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Excluded original-I2P TLS composition; never production debugger activation. */
@IsolatedTorProbe @RunWith(AndroidJUnit4.class)
public final class I2pHttpBoundsDeviceTest {
    private record Endpoint(String name, String b32, String destination) { }

    @Test public void selectedPrivateCallsUseOriginalI2pRouteAndRetire() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var arguments = InstrumentationRegistry.getArguments();
        assertEquals("true", arguments.getString("purlHttpI2pTrial"));
        assertEquals(Integer.parseInt(arguments.getString("purlHttpI2pExpectedSdk")), Build.VERSION.SDK_INT);
        assertTrue(Build.VERSION.SDK_INT == 30 || Build.VERSION.SDK_INT == 36);
        assertEquals("x86_64", Build.SUPPORTED_ABIS[0]); assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        assertEquals("ranchu", Build.HARDWARE);
        final var context = instrumentation.getTargetContext();
        final var endpoints = new ArrayList<Endpoint>();
        final String nonce = arguments.getString("purlHttpI2pNonce", ""); assertTrue(nonce.matches("[a-f0-9]{32}"));
        try (final var input = instrumentation.getContext().getAssets().open("p053-http-i2p-profile.json")) {
            final var bytes = new java.io.ByteArrayOutputStream(); final var buffer = new byte[1024];
            for (int count; (count = input.read(buffer)) != -1;) {
                assertTrue(count > 0 && bytes.size() + count <= 4096); bytes.write(buffer, 0, count);
            }
            final var metadata = new org.json.JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            assertEquals("p053-owned-http-i2p-profile", metadata.getString("kind"));
            assertEquals(nonce, metadata.getString("nonce"));
        }
        try (final var input = instrumentation.getContext().getAssets().open("owned-i2p-destinations.tsv")) {
            final var out = new java.io.ByteArrayOutputStream(); final var buffer = new byte[4096];
            for (int count; (count = input.read(buffer)) != -1;) {
                assertTrue(count > 0 && out.size() + count <= 32768); out.write(buffer, 0, count);
            }
            for (final var line : new String(out.toByteArray(), StandardCharsets.US_ASCII).split("\n")) {
                final var fields = line.split("\t", -1); assertEquals(3, fields.length);
                assertEquals(fields[1], crypto.crab.app.purl.ui.web.I2pRoutePolicy.validateMapping(fields[0], fields[2]));
                endpoints.add(new Endpoint(fields[0], fields[1], fields[2]));
            }
        }
        assertEquals(List.of("purl-good.i2p", "purl-wrong-host.i2p", "purl-untrusted.i2p"),
                endpoints.stream().map(Endpoint::name).collect(java.util.stream.Collectors.toList()));
        final var previous = new ArrayList<I2pNamingCodec.Entry>();
        final var written = new ArrayList<I2pNamingCodec.Entry>();
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        boolean committed = false;
        try {
            try (final var names = AndroidI2pNamingFiles.open(context)) {
                final var current = names.refresh();
                assertTrue(current.status == I2pNamingStore.Status.NEVER_INITIALIZED || current.status == I2pNamingStore.Status.PRESENT);
                if (current.snapshot != null) previous.addAll(current.snapshot.entries);
                written.addAll(previous);
                for (final var endpoint : endpoints) {
                    final var existing = written.stream().filter(e -> e.name.equals(endpoint.name)).findFirst();
                    if (existing.isPresent()) assertEquals("Existing trust is never replaced", endpoint.destination, existing.get().destination);
                    else written.add(new I2pNamingCodec.Entry(endpoint.name, endpoint.destination, "Explicit owned P053 TLS fixture"));
                }
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, names.commitAccepted(names.prepare(current, written)).status);
                committed = true;
            }
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
            final var key = root.resolve("router.keys.dat");
            final byte[] originalIdentity = Files.isRegularFile(key) ? I2pLifetimeDeviceTest.boundedIdentity(key) : null;
            final String url = "https://" + endpoints.get(0).name + "/";
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario, activity -> activity.getWindow().addFlags(
                        android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                I2pBrowsingDeviceTest.await(scenario, activity -> I2pController.get().startRefusal(activity,
                        I2pVisitDestination.parse(url)) == I2pController.StartRefusal.NONE, 15000, "Original foreground/unmetered admission");
                I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
                I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
                final var captured = new AtomicReference<I2pController.RendererRoute>();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    assertFalse(view.getSettings().getJavaScriptEnabled());
                    captured.set(activity.i2pRendererRoute(view)); assertTrue(captured.get().isCurrent());
                    assertEquals("Prepare never navigates", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                    assertTrue(activity.findViewById(R.id.i2p_visit_load).performClick());
                });
                I2pBrowsingDeviceTest.await(scenario, activity -> "pURL owned I2P TLS".equals(
                        ((WebView) activity.findViewById(R.id.activity_web_view)).getTitle())
                        && activity.getString(R.string.viewer_page_loaded).contentEquals(
                        ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText()), 120000, "Original viewer named HTTPS Load");
                final var route = captured.get();
                fetch(route, "https://" + endpoints.get(0).name + "/", 0);
                fetch(route, "https://" + endpoints.get(0).b32 + "/", 0);
                fetch(route, "https://" + endpoints.get(1).b32 + "/", 1);
                fetch(route, "https://" + endpoints.get(2).b32 + "/", 2);
                final var identity = I2pLifetimeDeviceTest.boundedIdentity(key);
                if (originalIdentity != null) assertArrayEquals(originalIdentity, identity);
                I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario);
                assertFalse(route.isCurrent()); assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
                emit("original_worker_native_and_proxy_retired_identity_preserved");
            }
        } finally {
            try {
                if (committed) {
                    final long end = android.os.SystemClock.elapsedRealtime() + 30000;
                    while (true) {
                        final var active = I2pLifetimeDeviceTest.main(() ->
                                (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
                        if (active == null || I2pLifetimeDeviceTest.main(() -> active.owner.snapshot().retirement)
                                == I2pGenerationOwner.Retirement.COMPLETE) break;
                        assertTrue("Original retirement required before naming cleanup", android.os.SystemClock.elapsedRealtime() < end);
                        android.os.SystemClock.sleep(50);
                    }
                    try (final var names = AndroidI2pNamingFiles.open(context)) {
                        final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
                        assertEquals(entries(written), entries(current.snapshot.entries));
                        assertEquals(I2pNamingStore.CommitStatus.COMMITTED, names.commitAccepted(names.prepare(current, previous)).status);
                        assertEquals(entries(previous), entries(names.refresh().snapshot.entries));
                    }
                    emit("original_naming_values_restored");
                }
            } finally {
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs); SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            }
        }
    }

    private static void fetch(I2pController.RendererRoute route, String url, int refusal) throws Exception {
        assertTrue(route.admits(url)); final var socket = new AtomicReference<java.net.Socket>();
        final var acquired = new AtomicReference<Connection>(); final var dns = new AtomicInteger();
        final var attempts = new AtomicInteger(); final var failures = new AtomicInteger();
        try (final var selection = PurlBoundsTrial.begin()) {
            final var pool = new ConnectionPool(0, 1, TimeUnit.SECONDS);
            final var endpoint = route.endpoint();
            final var original = route.client();
            final var client = original.newBuilder().dispatcher(new Dispatcher()).connectionPool(pool).callTimeout(60, TimeUnit.SECONDS)
                    .eventListener(new okhttp3.EventListener() {
                        @Override public void dnsStart(Call call, String host) { dns.incrementAndGet(); }
                        @Override public void connectStart(Call call, InetSocketAddress target, Proxy proxy) {
                            attempts.incrementAndGet(); assertEquals(Proxy.Type.SOCKS, proxy.type()); assertEquals(endpoint, proxy.address());
                            assertEquals(call.request().url().host(), target.getHostString()); assertEquals(443, target.getPort());
                        }
                        @Override public void connectFailed(Call call, InetSocketAddress target, Proxy proxy, Protocol protocol, IOException error) {
                            failures.incrementAndGet();
                        }
                        @Override public void connectionAcquired(Call call, Connection connection) {
                            assertNotNull(connection.handshake()); assertEquals(Proxy.Type.SOCKS, connection.route().proxy().type());
                            assertEquals(endpoint, connection.route().proxy().address());
                            assertNull(acquired.getAndSet(connection)); socket.set(connection.socket());
                        }
                    }).build();
            assertSame(pool, client.connectionPool()); assertEquals(List.of(Protocol.HTTP_2, Protocol.HTTP_1_1), client.protocols());
            assertNotSame(original.dispatcher(), client.dispatcher());
            IOException error = null;
            try {
                final var call = client.newCall(new Request.Builder().url(url).build());
                try (final var response = call.execute()) {
                    assertEquals(0, refusal); assertEquals(200, response.code()); assertNotNull(response.handshake());
                    final var bytes = new java.io.ByteArrayOutputStream(); final var buffer = new byte[4096];
                    try (final var body = response.body().byteStream()) {
                        for (int count; (count = body.read(buffer)) != -1;) {
                            assertTrue(count > 0 && bytes.size() + count <= 32768); bytes.write(buffer, 0, count);
                        }
                    }
                    assertTrue(new String(bytes.toByteArray(), StandardCharsets.UTF_8).contains("Owned I2P TLS response"));
                }
            } catch (IOException expected) { error = expected; }
            finally { client.dispatcher().executorService().shutdown(); }
            assertEquals(0, dns.get()); assertEquals("One original SOCKS attempt", 1, attempts.get());
            if (refusal == 0) {
                assertNull(error); assertEquals(0, failures.get()); assertNotNull(socket.get());
                assertTrue("Original returned TLS socket actually closed", socket.get().isClosed());
            } else {
                assertNull(acquired.get()); assertEquals(1, failures.get());
                assertTrue("Actual chain/hostname refusal: " + error, refusal == 1
                        ? error instanceof javax.net.ssl.SSLPeerUnverifiedException : error instanceof javax.net.ssl.SSLHandshakeException);
            }
            assertEquals("Private pool empty before eviction", 0, pool.connectionCount());
            assertTrue(route.isCurrent()); emit("private_call=" + refusal + " dns=0 attempts=1 pool=0 original_socket_closed=" + (socket.get() != null));
        }
    }
    private static java.util.Map<String, List<String>> entries(List<I2pNamingCodec.Entry> values) {
        final var result = new java.util.TreeMap<String, List<String>>();
        for (final var value : values) result.put(value.name, List.of(value.destination, value.provenance));
        return result;
    }
    private static void emit(String value) { android.util.Log.i("PurlHttpI2p053", value); }
}
