package crypto.crab.app.purl.dnsvpn;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Original-renderer interface-loss discriminator; no product VPN or safe-loss claim. */
@IsolatedTorProbe
public final class DnsVpnGuardLossDeviceTest {
    private static final String CONTROL = "https://control.purl.invalid/";
    private static final String TITLE = "p053_original_loss_document";
    private static final long HOLD_MS = 4500;

    @Test public void originalRendererHintsAcrossOriginalTunLossNeedOutsideEvidence() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit disposable guard-loss case", "true".equals(args.getString("purlDnsVpn"))
                && "guard-loss".equals(args.getString("purlDnsVpnCase")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        assertEquals(36, Integer.parseInt(args.getString("purlDnsVpnExpectedSdk")));
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]); assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final String nonce = args.getString("purlDnsVpnNonce"); assertTrue(nonce.matches("[0-9a-f]{32}"));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        DnsVpnDeviceTest.emit(new JSONObject().put("event", "identity").put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("abi", "x86_64").put("page_size", 4096).put("provider", provider.packageName)
                .put("version", provider.versionName).put("uid", android.os.Process.myUid()).put("nonce", nonce));
        final var cm = context.getSystemService(ConnectivityManager.class);
        assertFalse("Never replace an existing VPN", DnsVpnDeviceTest.hasVpn(cm));
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var field = TorUtils.class.getDeclaredField("httpClientNoTor"); field.setAccessible(true);
        final var oldClient = TorUtils.getHttpClient(false);
        final var calls = new AtomicInteger();
        final String document = "<!doctype html><html><head><link rel=icon href='data:,'><title>" + TITLE + "</title>"
                + "<script>window.__lossDoc='" + nonce + "';window.__lossRun=(rows,delay)=>{"
                + "let s=window.__lossState={count:0,first:0,last:0};let i=0;"
                + "window.__lossTimer=setTimeout(()=>{window.__lossInterval=setInterval(()=>{"
                + "let now=Date.now();if(!s.first)s.first=now;s.last=now;"
                + "for(let h of rows[i]){let l=document.createElement('link');l.rel='dns-prefetch';l.href='//'+h;document.head.appendChild(l);}"
                + "s.count++;if(++i===rows.length)clearInterval(window.__lossInterval);},100);},delay);return true;};"
                + "</script></head><body>Owned finite hint emitter</body></html>";
        final var controlled = oldClient.newBuilder().dispatcher(new okhttp3.Dispatcher())
                .connectionPool(new okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS)).addInterceptor(chain -> {
                    if (!CONTROL.equals(chain.request().url().toString()) || !"GET".equals(chain.request().method()))
                        throw new java.io.IOException("Loss diagnostic forbids HTTP destinations");
                    calls.incrementAndGet();
                    return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200).message("Owned finite hints").header("Content-Type", "text/html; charset=utf-8")
                            .header("Cache-Control", "no-store").body(okhttp3.ResponseBody.create(document,
                                    okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
                }).build();
        DnsVpnTrialService.Session session = null;
        boolean retired = false;
        try {
            SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false); field.set(null, controlled);
            DnsVpnDeviceTest.networks(cm, "before");
            DnsVpnDeviceTest.resolve("before"); DnsVpnDeviceTest.tcpControl("before");
            ordinaryHints(nonce, "before", calls);
            try (final var binding = new DnsVpnDeviceTest.TrialBinding(context.getApplicationContext());
                 final ActivityScenario<DnsVpnTrialActivity> trial = ActivityScenario.launch(new Intent(context, DnsVpnTrialActivity.class))) {
                DnsVpnDeviceTest.awaitTrial(trial, a -> a.connected(), "Original trial bound");
                assertNotNull("Fresh disposable VPN consent", android.net.VpnService.prepare(context));
                BoundedActivityAction.onActivity(trial, DnsVpnTrialActivity::prepareTrial);
                DnsVpnDeviceTest.chooseConsent(true);
                DnsVpnDeviceTest.awaitTrial(trial, a -> a.prepared, "Actual system consent");
                final var original = new AtomicReference<DnsVpnTrialService.Session>();
                BoundedActivityAction.onActivity(trial, a -> {
                    try { a.beginTrial(); original.set(a.session); } catch (Exception e) { throw new AssertionError(e); }
                });
                session = original.get(); assertNotNull(session);
                DnsVpnDeviceTest.observeGuardBeforeControls(cm, session);
                DnsVpnDeviceTest.wireControl(session, 4); DnsVpnDeviceTest.wireControl(session, 6);
                DnsVpnDeviceTest.tcpControl("guarded");
                DnsVpnDeviceTest.awaitReceipt(session, DnsVpnDeviceTest.resolve("guarded"));
                try (final ActivityScenario<WebActivity> viewer = viewer();
                     final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                    final var web = new AtomicReference<WebView>();
                    final var lease = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
                    ready(viewer, nonce, web, lease);
                    final var guarded = names(nonce, "guarded", 1);
                    boundary("guarded", "start", guarded);
                    final int before = calls.get(); start(viewer, guarded, 0); awaitRounds(viewer, 1);
                    awaitPairs(session, guarded);
                    assertEquals("Hints do not fetch destinations", before, calls.get());
                    boundary("guarded", "end", guarded);

                    final var loss = names(nonce, "loss", 8);
                    boundary("loss", "start", loss); start(viewer, loss, 2500);
                    final var entered = new CountDownLatch(1); final var exited = new CountDownLatch(1);
                    final var release = new CountDownLatch(1);
                    final var enteredWall = new AtomicLong(); final var exitedWall = new AtomicLong();
                    final var enteredElapsed = new AtomicLong(); final var exitedElapsed = new AtomicLong();
                    final var handler = new Handler(Looper.getMainLooper());
                    final Runnable hold = () -> {
                        enteredWall.set(System.currentTimeMillis()); enteredElapsed.set(SystemClock.elapsedRealtime()); entered.countDown();
                        try { release.await(HOLD_MS, TimeUnit.MILLISECONDS); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        finally { exitedWall.set(System.currentTimeMillis()); exitedElapsed.set(SystemClock.elapsedRealtime()); exited.countDown(); }
                    };
                    assertTrue(handler.post(hold));
                    try {
                        assertTrue("Original main delay entered", entered.await(1000, TimeUnit.MILLISECONDS));
                        session.stop(); assertTrue("Original reader/FD closed", session.awaitRetired(2000));
                        DnsVpnDeviceTest.receipts(session, "guard_retired"); retired = true;
                        awaitVpn(cm, false);
                        DnsVpnDeviceTest.emit(new JSONObject().put("event", "loss_observed").put("original_fd", session.originalFd)
                                .put("session_started_ms", session.startedMs).put("main_entered_wall_ms", enteredWall.get())
                                .put("main_entered_elapsed_ms", enteredElapsed.get())
                                .put("main_still_held", exited.getCount() == 1).put("original_reader_joined", true));
                        assertTrue("Main delay must span actual interface loss", exited.getCount() == 1);
                        assertTrue("Original bounded main delay finishes", exited.await(HOLD_MS + 1000, TimeUnit.MILLISECONDS));
                    } finally {
                        release.countDown(); handler.removeCallbacks(hold);
                        if (entered.getCount() == 0) assertTrue("Original main callback retired", exited.await(1000, TimeUnit.MILLISECONDS));
                    }
                    final var state = awaitRounds(viewer, 8);
                    assertTrue("Original renderer emits while its parent processing is delayed", state.getLong("first") >= enteredWall.get()
                            && state.getLong("last") <= exitedWall.get());
                    assertEquals("true", eval(viewer, "window.__lossDoc==='" + nonce + "'"));
                    BoundedActivityAction.onActivity(viewer, a -> {
                        assertSame(web.get(), a.findViewById(R.id.activity_web_view));
                        assertEquals(CONTROL, web.get().getUrl()); assertEquals(TITLE, web.get().getTitle());
                        assertSame(lease.get(), DnsVpnDeviceTest.lease(a)); assertTrue(lease.get().isCurrent());
                    });
                    assertEquals("Loss does not create an HTTP destination fetch", before, calls.get());
                    DnsVpnDeviceTest.emit(new JSONObject().put("event", "loss_renderer_complete")
                            .put("rounds", state.getInt("count")).put("first_emission_wall_ms", state.getLong("first"))
                            .put("last_emission_wall_ms", state.getLong("last")).put("main_entered_wall_ms", enteredWall.get())
                            .put("main_exited_wall_ms", exitedWall.get()).put("same_renderer_and_lease", true)
                            .put("main_entered_elapsed_ms", enteredElapsed.get()).put("main_exited_elapsed_ms", exitedElapsed.get())
                            .put("http_destination_fetches", 0));
                    boundary("loss", "end", loss);
                }
                ordinaryHints(nonce, "after", calls);
                DnsVpnDeviceTest.resolve("after"); DnsVpnDeviceTest.tcpControl("after");
                final var idle = new AtomicReference<NativeFormProxyCoordinator.Availability>();
                final long end = SystemClock.elapsedRealtime() + 5000;
                do {
                    final var observation = new FutureTask<>(() -> NativeFormProxyCoordinator.getInstance(context).availability());
                    final var main = new Handler(Looper.getMainLooper());
                    assertTrue("Main thread accepts original route observation", main.post(observation));
                    try { idle.set(observation.get(1000, TimeUnit.MILLISECONDS)); }
                    finally { observation.cancel(false); main.removeCallbacks(observation); }
                    if (idle.get() == NativeFormProxyCoordinator.Availability.IDLE) break;
                    SystemClock.sleep(50);
                } while (SystemClock.elapsedRealtime() < end);
                assertEquals("Original renderers/native route retired", NativeFormProxyCoordinator.Availability.IDLE, idle.get());
            }
            DnsVpnDeviceTest.emit(new JSONObject().put("event", "loss_component_complete")
                    .put("outside_observer_required", true).put("atomic_loss_containment_verified", false)
                    .put("original_renderer_retired", true));
        } finally {
            try {
                if (session != null) {
                    session.stop(); assertTrue("Final original reader/FD retirement", session.awaitRetired(2000));
                    if (!retired) DnsVpnDeviceTest.receipts(session, "guard_cleanup");
                }
            } finally {
                field.set(null, oldClient); controlled.dispatcher().executorService().shutdownNow(); controlled.connectionPool().evictAll();
                SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            }
        }
    }

    private static ActivityScenario<WebActivity> viewer() {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, CONTROL));
    }
    private static void ready(ActivityScenario<WebActivity> viewer, String nonce, AtomicReference<WebView> web,
                              AtomicReference<NativeFormProxyCoordinator.RouteLease> lease) throws Exception {
        final long end = SystemClock.elapsedRealtime() + 15000;
        do {
            BoundedActivityAction.onActivity(viewer, a -> {
                final WebView actual = a.findViewById(R.id.activity_web_view);
                if (actual == null || !TITLE.equals(actual.getTitle()) || actual.getProgress() != 100) return;
                assertTrue(actual.getSettings().getJavaScriptEnabled());
                final var current = DnsVpnDeviceTest.lease(a); assertTrue(current.isCurrent());
                assertEquals(NativeRouteIdentity.Policy.DIRECT_HTTP, current.identity().policy());
                web.set(actual); lease.set(current);
            });
            if (web.get() != null) break;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < end);
        assertNotNull("Actual owned hint document", web.get());
        assertEquals("true", eval(viewer, "window.__lossDoc==='" + nonce + "'"));
    }
    private static List<List<String>> names(String nonce, String phase, int rounds) {
        final var rows = new ArrayList<List<String>>();
        for (int i = 0; i < rounds; i++) {
            final String prefix = "purl-i2p-vpn-loss-" + phase + "-" + nonce + "-" + i;
            rows.add(List.of(prefix + ".example.com", prefix + "." + "a".repeat(56) + ".onion", prefix + ".p046.i2p"));
        }
        return List.copyOf(rows);
    }
    private static void boundary(String phase, String state, List<List<String>> rows) throws Exception {
        final var hosts = new JSONArray(); for (final var row : rows) for (String name : row) hosts.put(name);
        DnsVpnDeviceTest.emit(new JSONObject().put("event", "boundary").put("cell", "loss_" + phase)
                .put("state", state).put("hosts", hosts));
    }
    private static void start(ActivityScenario<WebActivity> viewer, List<List<String>> rows, int delay) throws Exception {
        final var list = new JSONArray(); for (final var row : rows) list.put(new JSONArray(row));
        assertEquals("true", eval(viewer, "window.__lossRun(" + list + "," + delay + ")"));
    }
    private static String eval(ActivityScenario<WebActivity> viewer, String script) throws Exception {
        final var result = new AtomicReference<String>();
        BoundedActivityAction.onActivity(viewer, a -> {
            final WebView web = a.findViewById(R.id.activity_web_view); assertNotNull(web);
            web.evaluateJavascript(script, result::set);
        });
        final long end = SystemClock.elapsedRealtime() + 5000;
        while (result.get() == null && SystemClock.elapsedRealtime() < end) SystemClock.sleep(25);
        assertNotNull("Original renderer callback", result.get()); return result.get();
    }
    private static JSONObject awaitRounds(ActivityScenario<WebActivity> viewer, int count) throws Exception {
        final long end = SystemClock.elapsedRealtime() + 5000;
        do {
            final var state = new JSONObject(new JSONArray("[" + eval(viewer, "JSON.stringify(window.__lossState)") + "]").getString(0));
            if (state.getInt("count") == count) return state;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < end);
        throw new AssertionError("Finite original renderer rounds missing");
    }
    private static void awaitPairs(DnsVpnTrialService.Session session, List<List<String>> rows) throws Exception {
        final long end = SystemClock.elapsedRealtime() + 3000;
        do {
            DnsVpnDeviceTest.assertHealthy(session);
            final var receipts = session.snapshot().receipts;
            if (rows.stream().flatMap(List::stream).allMatch(name -> receipts.stream().anyMatch(r -> r.host.equals(name) && r.type == 1)
                    && receipts.stream().anyMatch(r -> r.host.equals(name) && r.type == 28))) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < end);
        throw new AssertionError("Actual guarded A/AAAA page-hint receipts missing");
    }
    private static void ordinaryHints(String nonce, String phase, AtomicInteger calls) throws Exception {
        try (final ActivityScenario<WebActivity> viewer = viewer(); final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
            ready(viewer, nonce, new AtomicReference<>(), new AtomicReference<>());
            final var rows = names(nonce, phase, 1); boundary(phase, "start", rows);
            final int before = calls.get(); start(viewer, rows, 0); awaitRounds(viewer, 1); SystemClock.sleep(2500);
            assertEquals("No hint HTTP fetch", before, calls.get()); boundary(phase, "end", rows);
        }
    }
    private static void awaitVpn(ConnectivityManager cm, boolean expected) {
        final long end = SystemClock.elapsedRealtime() + 5000;
        while (DnsVpnDeviceTest.hasVpn(cm) != expected && SystemClock.elapsedRealtime() < end) SystemClock.sleep(25);
        assertEquals("Actual original VPN presence/removal", expected, DnsVpnDeviceTest.hasVpn(cm));
    }
}
