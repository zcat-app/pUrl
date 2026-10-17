package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Exact synthetic DNS questions require independent packet observation, never a JS return value. */
@IsolatedTorProbe
public final class I2pDnsDeviceTest {
    private static final String BASE = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
    private static final String CONTROL = "https://control.purl.invalid/";

    @Test public void realI2pHintsHaveDirectEngineAndResolverControls() throws Exception {
        Assume.assumeTrue("Explicit disposable DNS check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pDns")));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        emit(new JSONObject().put("event", "identity").put("sdk", 36).put("abi", "x86_64")
                .put("page_size", 4096).put("provider", provider.packageName).put("version", provider.versionName));
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        final var oldDirect = TorUtils.getHttpClient(false);
        final var document = new AtomicReference<String>();
        final var directCalls = new AtomicInteger();
        final var controlled = oldDirect.newBuilder().addInterceptor(chain -> {
            if (!CONTROL.equals(chain.request().url().toString()) || !"GET".equals(chain.request().method()))
                throw new java.io.IOException("DNS control forbids destination requests");
            directCalls.incrementAndGet();
            return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200).message("Owned synthetic control")
                    .header("Content-Type", "text/html; charset=utf-8").header("Cache-Control", "no-store")
                    .body(okhttp3.ResponseBody.create(document.get(), okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
        }).build();
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final var identity = new AtomicReference<byte[]>(Files.isRegularFile(key) ? Files.readAllBytes(key) : null);
        try {
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            directField.set(null, controlled);
            calibration("before");
            for (boolean scripts : new boolean[]{false, true}) {
                final String label = scripts ? "direct_dynamic" : "direct_static";
                final var hosts = hosts(label); final String title = "owned_" + label;
                document.set(html(title, hosts, scripts));
                SharedPreferencesUtils.setAppUseTor(context, false);
                SharedPreferencesUtils.setAppUseJavascript(context, scripts);
                boundary(label, "start", hosts);
                try (final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(new Intent(context, WebActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, CONTROL));
                     final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                    awaitDocument(scenario, title, scripts, NativeRouteIdentity.Policy.DIRECT_HTTP);
                    final int before = directCalls.get();
                    SystemClock.sleep(2500);
                    awaitDocument(scenario, title, scripts, NativeRouteIdentity.Policy.DIRECT_HTTP);
                    assertEquals("Hints do not request HTTP destinations", before, directCalls.get());
                    boundary(label, "end", hosts);
                }
            }
            directField.set(null, oldDirect);
            // Initial empty naming setup is permitted only in this disposable cell.
            try (final var names = AndroidI2pNamingFiles.open(context)) {
                final var current = names.refresh();
                if (current.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                    assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                            names.commitAccepted(names.prepare(current, List.of())).status);
                else assertEquals(I2pNamingStore.Status.PRESENT, current.status);
            }
            SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            for (boolean scripts : new boolean[]{false, true}) {
                final String label = scripts ? "i2p_dynamic" : "i2p_static";
                final var hosts = hosts(label); final String title = "owned_" + label;
                try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, BASE));
                     final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                    I2pBrowsingDeviceTest.chooseScripts(scenario, scripts);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        final WebView view = activity.findViewById(R.id.activity_web_view);
                        assertNull("No route before explicit Start", activity.i2pRendererRoute(view));
                    });
                    emit(new JSONObject().put("event", "unavailable").put("cell", label)
                            .put("hint_executed", false).put("reason", "No admitted renderer route before Start"));
                    I2pBrowsingDeviceTest.await(scenario, activity -> I2pController.get().startRefusal(activity,
                            I2pVisitDestination.parse(BASE)) == I2pController.StartRefusal.NONE, 15000, "Real foreground admission");
                    I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
                    I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
                    final var route = new AtomicReference<I2pController.RendererRoute>();
                    final var lease = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
                    final var calls = new AtomicInteger();
                    boundary(label, "start", hosts);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final WebView view = activity.findViewById(R.id.activity_web_view);
                        route.set(activity.i2pRendererRoute(view)); assertTrue(route.get().isCurrent());
                        lease.set(lease(activity)); assertEquals(NativeRouteIdentity.Policy.I2P_ONLY, lease.get().identity().policy());
                        setObserver(activity, calls);
                        // Owned resource-free document, as in the existing real-I2P native socket fixture.
                        view.loadDataWithBaseURL(BASE, html(title, hosts, scripts), "text/html", "UTF-8", null);
                    });
                    awaitDocument(scenario, title, scripts, NativeRouteIdentity.Policy.I2P_ONLY);
                    SystemClock.sleep(2500);
                    awaitDocument(scenario, title, scripts, NativeRouteIdentity.Policy.I2P_ONLY);
                    assertEquals("No adapter request or destination fetch from hints", 0, calls.get());
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertSame(route.get(), activity.i2pRendererRoute(activity.findViewById(R.id.activity_web_view)));
                        assertSame(lease.get(), lease(activity));
                    });
                    boundary(label, "end", hosts);
                    I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario);
                    assertFalse(route.get().isCurrent()); assertFalse(lease.get().isCurrent());
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final var p = I2pBrowsingDeviceTest.preparation(activity);
                        assertTrue(p.binderDead.get() && p.processAbsent && p.namingReleased && p.retiredWriter != null && p.renderers.isEmpty());
                        try { assertTrue(I2pProcessIdentity.retired(p.workerIdentity)); }
                        catch (Exception failure) { throw new AssertionError(failure); }
                        assertNull("Retired renderer cannot execute another hint", I2pBrowsingDeviceTest.field(activity, "renderer"));
                    });
                    assertEquals("Stop never replays a destination", 0, calls.get());
                    emit(new JSONObject().put("event", "retired").put("cell", label).put("hint_executed", false)
                            .put("reason", "Original renderer destroyed and worker/native route retired"));
                    if (identity.get() == null) identity.set(Files.readAllBytes(key));
                    else assertArrayEquals(identity.get(), Files.readAllBytes(key));
                }
            }
            calibration("after");
        } finally {
            directField.set(null, oldDirect);
            try { awaitWorkerRetirement(); }
            finally {
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            }
        }
    }

    private static void awaitWorkerRetirement() throws Exception {
        final var handler = new android.os.Handler(android.os.Looper.getMainLooper());
        final long until = SystemClock.elapsedRealtime() + 30000;
        do {
            final var task = new FutureTask<Boolean>(() -> {
                final var p = (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active");
                if (p == null) return true;
                assertNotEquals(I2pGenerationOwner.Retirement.BLOCKED, p.owner.snapshot().retirement);
                return p.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE;
            });
            assertTrue(handler.post(task));
            try { if (task.get(2, TimeUnit.SECONDS)) return; }
            finally { task.cancel(false); handler.removeCallbacks(task); }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail("Original worker retirement after closing the actual viewer");
    }

    private static NativeFormProxyCoordinator.RouteLease lease(WebActivity activity) {
        return (NativeFormProxyCoordinator.RouteLease) I2pBrowsingDeviceTest.field(
                I2pBrowsingDeviceTest.field(activity, "renderer"), "lease");
    }
    private static void setObserver(WebActivity activity, AtomicInteger calls) {
        try {
            final var field = WebActivity.class.getDeclaredField("admittedRequestObserverForTests"); field.setAccessible(true);
            field.set(activity, (java.util.function.Consumer<Object>) ignored -> calls.incrementAndGet());
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static <T extends WebActivity> void awaitDocument(ActivityScenario<T> scenario, String title,
                                                            boolean scripts, NativeRouteIdentity.Policy policy) throws Exception {
        final var complete = new AtomicReference<Boolean>();
        final long until = SystemClock.elapsedRealtime() + 15000;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final WebView view = activity.findViewById(R.id.activity_web_view);
                if (view == null || !title.equals(view.getTitle()) || view.getProgress() != 100) return;
                assertEquals(scripts, view.getSettings().getJavaScriptEnabled());
                assertTrue(lease(activity).isCurrent()); assertEquals(policy, lease(activity).identity().policy());
                if (scripts) view.evaluateJavascript("window.__purlDnsHints===3 && document.querySelector('link').relList.supports('dns-prefetch')", value -> complete.set("true".equals(value)));
                else complete.set(true);
            });
            if (Boolean.TRUE.equals(complete.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail("Actual owned hint document/settings/lease: " + title);
    }
    private static List<String> hosts(String cell) {
        final String stem = "purl-i2p-" + cell.replace('_', '-') + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos());
        return List.of(stem + ".example.com", stem + ".aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaam2dqd.onion", stem + ".p046.i2p");
    }
    private static String html(String title, List<String> hosts, boolean scripts) {
        final var content = new StringBuilder("<!doctype html><html><head><link rel=icon href='data:,'><title>").append(title).append("</title>");
        if (scripts) {
            content.append("<script>window.__purlDnsHints=0;");
            for (String host : hosts) content.append("{let l=document.createElement('link');l.rel='dns-prefetch';l.href='//")
                    .append(host).append("';document.head.appendChild(l);window.__purlDnsHints++;}");
            content.append("</script>");
        } else for (String host : hosts) content.append("<link rel='dns-prefetch' href='//").append(host).append("'>");
        return content.append("</head><body>Owned DNS hint control</body></html>").toString();
    }
    private static void calibration(String label) throws Exception {
        final String host = "purl-i2p-calibration-" + label + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos()) + ".example.com";
        boundary("calibration_" + label, "start", List.of(host));
        final var task = new FutureTask<Boolean>(() -> {
            try { InetAddress.getAllByName(host); return true; } catch (UnknownHostException absent) { return false; }
        });
        final var thread = new Thread(task, "purl-i2p-dns-calibration"); thread.setDaemon(true); thread.start();
        try { task.get(7, TimeUnit.SECONDS); }
        finally { task.cancel(true); thread.join(1000); assertFalse("Finite DNS calibration thread", thread.isAlive()); }
        boundary("calibration_" + label, "end", List.of(host));
    }
    private static void boundary(String cell, String state, List<String> hosts) throws Exception {
        emit(new JSONObject().put("event", "boundary").put("cell", cell).put("state", state).put("hosts", new org.json.JSONArray(hosts)));
    }
    private static void emit(JSONObject value) throws Exception {
        value.put("wall_ms", System.currentTimeMillis()).put("elapsed_ms", SystemClock.elapsedRealtime());
        final var status = new android.os.Bundle(); status.putString("i2p_dns", value.toString());
        InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
        android.util.Log.i("PurlI2pDnsTest", value.toString());
    }
}
