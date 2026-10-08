package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.coverage.HttpPrivacyFixture;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Opt-in observations with explicit successful controls and no universal privacy assertions. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class TorPrivacyMeasurementTest {
    private static final String TAG = "PurlPrivacy041";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private boolean preferencesCaptured;
    private Field directField;
    private OkHttpClient previousDirect, directClient, proxyClient;
    private HttpPrivacyFixture fixture;
    private TorFixtureController controlledTor;
    private final AtomicInteger directDns = new AtomicInteger(), proxyDns = new AtomicInteger();
    private final ConcurrentHashMap<String, AtomicInteger> adapter = new ConcurrentHashMap<>();

    @Before public void setUp() throws Exception {
        assumeTrue("Requires isolated P-041 fixture build and opt-in argument", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlPrivacyProbe")));
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        preferencesCaptured = true;
        verifyFixtureOverlay();
        fixture = new HttpPrivacyFixture();
        directField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directField.setAccessible(true);
        previousDirect = (OkHttpClient) directField.get(null);
        directClient = client(TorUtils.getHttpClient(false), "direct").dns(host -> {
            directDns.incrementAndGet(); return Dns.SYSTEM.lookup(host);
        }).build();
        proxyClient = client(TorUtils.createTorClient(fixture.endpoint()), "proxied").dns(host -> {
            proxyDns.incrementAndGet(); throw new UnknownHostException("P041 forbids adapter local DNS on SOCKS");
        }).build();
        directField.set(null, directClient);
        controlledTor = new TorFixtureController(fixture.endpoint(), ignored -> proxyClient);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        final var identity = new JSONObject();
        identity.put("event", "identity").put("sdk", Build.VERSION.SDK_INT)
                .put("abi", Build.SUPPORTED_ABIS[0]).put("fixture_cleartext_overlay", 1)
                .put("native_circuit_verified", 0).put("proxy_supported", WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) ? 1 : 0)
                .put("document_start_supported", WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ? 1 : 0)
                .put("service_worker_supported", WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE) ? 1 : 0);
        final var provider = WebView.getCurrentWebViewPackage();
        identity.put("provider", provider == null ? "unavailable" : provider.packageName)
                .put("provider_version", provider == null ? "unavailable" : provider.versionName);
        emit(identity);
        transportControls();
    }

    /** Runs before fixture construction; overridable only by the rejected-preflight regression. */
    protected void verifyFixtureOverlay() {
        assertTrue("Fixture overlay resource is absent; ordinary APK must not run this probe",
                context.getResources().getIdentifier("p041_fixture_network_security", "xml", context.getPackageName()) != 0);
        assertTrue("Fixture-local cleartext exception is absent",
                android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("localhost"));
        assertFalse("Fixture overlay must retain cleartext denial outside its domains",
                android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("example.com"));
    }

    private OkHttpClient.Builder client(final OkHttpClient base, final String channel) {
        return base.newBuilder().dispatcher(new okhttp3.Dispatcher()).connectionPool(new okhttp3.ConnectionPool())
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).callTimeout(7, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    final var url = chain.request().url();
                    final String host = url.host();
                    assertTrue("Adapter escaped fixture", url.port() == fixture.destinationPort()
                            && (host.equals("localhost") || host.equals("127.0.0.1") || host.endsWith(".purl.invalid")));
                    adapter.computeIfAbsent(channel + url.encodedPath(), ignored -> new AtomicInteger()).incrementAndGet();
                    return chain.proceed(chain.request());
                });
    }
    private void transportControls() throws Exception {
        try (final var response = directClient.newCall(new Request.Builder().url(fixture.url("/control")).build()).execute()) {
            assertEquals(200, response.code()); assertEquals("p041-ok", response.body().string());
        }
        try (final var response = proxyClient.newCall(new Request.Builder().url(fixture.domainUrl("control.purl.invalid", "/control")).build()).execute()) {
            assertEquals(200, response.code()); assertEquals("p041-ok", response.body().string());
        }
        assertEquals(0, proxyDns.get());
        assertTrue(fixture.count("socks_reserved_domain") > 0);
        try (final var socket = new DatagramSocket()) {
            final byte[] packet = {0, 1, 0, 0, 0x21, 0x12, (byte) 0xa4, 0x42, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
            socket.setSoTimeout(2000);
            socket.send(new DatagramPacket(packet, packet.length, InetAddress.getByName("127.0.0.1"), fixture.udpPort()));
            final var reply = new DatagramPacket(new byte[64], 64); socket.receive(reply);
            assertEquals(32, reply.getLength()); assertEquals(1, reply.getData()[0]);
        }
        emit(new JSONObject().put("event", "transport_controls").put("direct_http", 1).put("socks_domain_http", 1).put("collector_stun_response", 1));
    }

    @Test public void investigateNativeExchangesAndLifecycle() throws Exception {
        for (final boolean tor : new boolean[]{false, true}) {
            final String route = tor ? "tor" : "direct";
            try (final var viewer = launch(tor)) {
                final var scenario = viewer.scenario;
                feature(scenario, route, "websocket", websocket(fixture.websocketUrl()), true);
                feature(scenario, route, "dedicated_worker", dedicatedWorker(), true);
                feature(scenario, route, "service_worker", serviceWorker(), false);
                feature(scenario, route, "cross_origin_frame", crossFrame(), true);
                feature(scenario, route, "webrtc_stun", rtc(), false);
                // Native WS completion is separate from adapter/HTTP callbacks and registration.
                assertTrue("Direct browser WebSocket positive control missing", tor || fixture.count("direct_ws_ack_initial") > 0);
                assertTrue("Direct worker successful server fetch missing", tor || fixture.count("direct_dedicated_fetch") > 0);
                if (!tor) {
                    assertTrue("Direct frame native WebSocket exchange missing", fixture.count("direct_ws_ack_frame") > 0);
                    final var state = featureState(scenario);
                    if (state.optInt("api") == 1) assertTrue("Direct browser RTC positive STUN delivery missing", fixture.count("stun_requests") > 1);
                }
                phase(scenario, route, "before_pause", () -> fixture.sendToEstablished("before_pause"), 1200);
                final var beforePause = fixture.snapshot(); final long pauseStarted = SystemClock.elapsedRealtime();
                boundary(route, "pause", "start");
                scenario.moveToState(Lifecycle.State.STARTED);
                fixture.sendToEstablished("paused"); SystemClock.sleep(1500);
                observation(route, "pause", beforePause, pauseStarted, new JSONObject().put("activity_state", "STARTED"));
                boundary(route, "pause", "end");
                scenario.moveToState(Lifecycle.State.RESUMED);
                phase(scenario, route, "resume_without_load", () -> fixture.sendToEstablished("resumed"), 1500);
                if (tor) {
                    final var beforeOutage = fixture.snapshot(); final long outageStarted = SystemClock.elapsedRealtime();
                    boundary(route, "hard_proxy_outage", "start");
                    fixture.setProxyOnline(false); controlledTor.markUnavailable();
                    SystemClock.sleep(500);
                    feature(scenario, route + "_unavailable", "new_websocket", websocket(fixture.websocketUrl()), false);
                    feature(scenario, route + "_unavailable", "active_worker_fetch", serviceWorkerFetch(), false);
                    observation(route, "hard_proxy_outage", beforeOutage, outageStarted,
                            new JSONObject().put("controller", controlledTor.controller().snapshot().state.name()));
                    boundary(route, "hard_proxy_outage", "end");
                    final var beforeRetry = fixture.snapshot(); final long retryStarted = SystemClock.elapsedRealtime();
                    fixture.setProxyOnline(true); controlledTor.recover(); SystemClock.sleep(1500);
                    observation(route, "retry_without_load", beforeRetry, retryStarted, new JSONObject());
                    // Real explicit app Load; it must not be synthesized by Retry/resume.
                    BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.tor_load_page).performClick());
                    awaitPage(scenario);
                    feature(scenario, route + "_recovered", "websocket_after_explicit_load", websocket(fixture.websocketUrl()), true);
                }
                cleanupPage(scenario);
            }
        }
        fixture.assertHealthy();
    }

    @Test public void investigateHostnamesAndResolver() throws Exception {
        final String unique = "probe" + Long.toHexString(SystemClock.elapsedRealtimeNanos()) + ".purl.invalid";
        final var start = SystemClock.elapsedRealtime();
        boundary("direct", "system_resolver_positive_attempt", "start");
        boolean resolved = false;
        try { InetAddress.getAllByName(unique); resolved = true; } catch (UnknownHostException expected) { }
        emit(new JSONObject().put("event", "resolver_attempt").put("host", unique).put("resolved", resolved ? 1 : 0)
                .put("elapsed_ms", SystemClock.elapsedRealtime() - start).put("packet_presence_required_for_classification", 1));
        boundary("direct", "system_resolver_positive_attempt", "end");
        for (final boolean tor : new boolean[]{false, true}) {
            final String host = (tor ? "tor" : "direct") + Long.toHexString(SystemClock.elapsedRealtimeNanos()) + ".purl.invalid";
            final int beforeDns = proxyDns.get();
            try (final var viewer = launch(tor)) {
                emit(new JSONObject().put("event", "synthetic_hostname").put("route", tor ? "tor" : "direct").put("host", host));
                feature(viewer.scenario, tor ? "tor" : "direct", "native_hostname_websocket", websocket(fixture.domainWebsocketUrl(host)), false);
                emit(new JSONObject().put("event", "adapter_dns").put("route", tor ? "tor" : "direct")
                        .put("socks_client_dns_delta", proxyDns.get() - beforeDns).put("native_dns_not_measured_by_client", 1));
                cleanupPage(viewer.scenario);
            }
        }
        fixture.assertHealthy();
    }

    @Test public void investigateSafeBrowsingObservationWindows() throws Exception {
        for (final boolean tor : new boolean[]{false, true}) {
            for (final boolean safe : new boolean[]{false, true}) {
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, safe);
                final String route = tor ? "tor" : "direct";
                try (final var viewer = launch(tor)) {
                    final var actual = new AtomicInteger(-1);
                    BoundedActivityAction.onActivity(viewer.scenario, activity -> actual.set(web(activity).getSettings().getSafeBrowsingEnabled() ? 1 : 0));
                    assertEquals("Safe Browsing selected setting not honored", safe ? 1 : 0, actual.get());
                    phase(viewer.scenario, route, "safe_browsing_" + (safe ? "on" : "off"), () -> { }, 5000);
                    emit(new JSONObject().put("event", "safe_browsing_scope").put("route", route).put("selected", safe ? 1 : 0)
                            .put("actual", actual.get()).put("system_service_attribution", "unavailable")
                            .put("public_threat_check_positive_control", "unavailable"));
                    cleanupPage(viewer.scenario);
                }
            }
        }
        fixture.assertHealthy();
    }

    private Viewer launch(final boolean tor) {
        SharedPreferencesUtils.setAppUseTor(context, tor);
        final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url("/page"));
        final var scenario = ActivityScenario.<WebActivity>launch(intent);
        try {
            if (tor) androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button2))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            awaitPage(scenario);
            return new Viewer(scenario);
        } catch (Throwable failure) {
            BoundedActivityAction.onActivity(scenario, android.app.Activity::finish); scenario.close(); throw failure;
        }
    }
    private static final class Viewer implements AutoCloseable {
        final ActivityScenario<WebActivity> scenario;
        Viewer(final ActivityScenario<WebActivity> scenario) { this.scenario = scenario; }
        @Override public void close() {
            BoundedActivityAction.onActivity(scenario, android.app.Activity::finish);
            scenario.close();
        }
    }
    private void feature(final ActivityScenario<WebActivity> scenario, final String route, final String label,
                         final String script, final boolean requireDirectControl) throws Exception {
        final var before = fixture.snapshot(); final long started = SystemClock.elapsedRealtime();
        boundary(route, label, "start");
        evaluate(scenario, "window.p041={api:0,invoked:0,ok:0,error:0,done:0};(function(){var p=window.p041;try{"
                + script + "}catch(e){p.error=1;p.done=1;}})();true");
        JSONObject state = new JSONObject();
        final long deadline = started + 7000;
        while (SystemClock.elapsedRealtime() < deadline) {
            state = featureState(scenario);
            if (state.optInt("done") == 1) break;
            SystemClock.sleep(100);
        }
        SystemClock.sleep(700); // retain an actual nonzero observation window after asynchronous callback.
        observation(route, label, before, started, state);
        boundary(route, label, "end");
        if (requireDirectControl && route.equals("direct")) assertEquals("Direct browser positive control missing: " + label, 1, state.optInt("ok"));
        if (label.equals("service_worker") && route.equals("direct") && state.optInt("ok") != 1)
            emit(new JSONObject().put("event", "capability_limit").put("path", "active_service_worker").put("status", "unavailable"));
    }
    private void phase(final ActivityScenario<WebActivity> scenario, final String route, final String label,
                       final Runnable action, final long duration) throws Exception {
        final var before = fixture.snapshot(); final long started = SystemClock.elapsedRealtime();
        boundary(route, label, "start"); action.run(); SystemClock.sleep(duration);
        observation(route, label, before, started, new JSONObject().put("document", featureState(scenario)));
        boundary(route, label, "end");
    }
    private void observation(final String route, final String label, final Map<String, Integer> before,
                             final long started, final JSONObject state) throws Exception {
        final var delta = new JSONObject();
        fixture.snapshot().forEach((key, value) -> { try { delta.put(key, value - before.getOrDefault(key, 0)); } catch (Exception error) { throw new AssertionError(error); } });
        final var adapterCounts = new JSONObject();
        adapter.forEach((key, value) -> { try { adapterCounts.put(key, value.get()); } catch (Exception error) { throw new AssertionError(error); } });
        emit(new JSONObject().put("event", "observation").put("route", route).put("path", label)
                .put("elapsed_ms", SystemClock.elapsedRealtime() - started).put("page_state", state)
                .put("fixture_delta", delta).put("adapter_cumulative", adapterCounts)
                .put("active_direct_ws", fixture.activeWebsockets("direct")).put("active_proxied_ws", fixture.activeWebsockets("proxied")));
    }
    private static void boundary(final String route, final String label, final String edge) throws Exception {
        emit(new JSONObject().put("event", "boundary").put("route", route).put("path", label).put("edge", edge));
    }
    private static void emit(final JSONObject object) throws Exception {
        object.put("wall_ms", System.currentTimeMillis()).put("monotonic_ms", SystemClock.elapsedRealtime());
        Log.i(TAG, object.toString());
    }
    private String websocket(final String url) {
        return "p.api=typeof WebSocket==='function'?1:0;p.invoked=1;if(window.p041ws)window.p041ws.close();"
                + "var w=window.p041ws=new WebSocket('" + url + "');w.onmessage=e=>{if(e.data==='hello')w.send('ack:initial');"
                + "else if(e.data.indexOf('phase:')===0)w.send('ack:'+e.data.substring(6));"
                + "else if(e.data==='echo:initial'){p.ok=1;p.done=1;}};w.onerror=()=>{p.error=1;p.done=1;};w.onclose=()=>{p.closed=1;p.done=1;};";
    }
    private static String dedicatedWorker() {
        return "p.api=typeof Worker==='function'?1:0;p.invoked=1;var w=window.p041dedicated=new Worker('/dedicated-worker');"
                + "w.onmessage=e=>{p.ok=e.data.ok||0;p.error=e.data.error||0;p.done=1;};w.onerror=()=>{p.error=1;p.done=1;};w.postMessage('fetch');";
    }
    private static String serviceWorker() {
        return "p.api=navigator.serviceWorker?1:0;p.secure=window.isSecureContext?1:0;p.invoked=1;if(!p.api){p.done=1;return;}"
                + "navigator.serviceWorker.register('/service-worker').then(()=>navigator.serviceWorker.ready).then(r=>{p.active=r.active?1:0;window.p041registration=r;"
                + "var c=new MessageChannel();c.port1.onmessage=e=>{p.ok=e.data.ok||0;p.error=e.data.error||0;p.done=1;};r.active.postMessage('fetch',[c.port2]);})"
                + ".catch(()=>{p.error=1;p.done=1;});";
    }
    private static String serviceWorkerFetch() {
        return "p.api=window.p041registration&&window.p041registration.active?1:0;p.invoked=1;if(!p.api){p.done=1;return;}"
                + "var c=new MessageChannel();c.port1.onmessage=e=>{p.ok=e.data.ok||0;p.error=e.data.error||0;p.done=1;};window.p041registration.active.postMessage('fetch',[c.port2]);";
    }
    private String crossFrame() {
        return "p.api=1;p.invoked=1;window.addEventListener('message',function frameResult(e){if(e.data&&e.data.type==='p041-frame'){"
                + "p.ok=e.data.ok||0;p.error=e.data.error||0;p.rtc=e.data.rtc;p.done=1;window.removeEventListener('message',frameResult);}});"
                + "var f=window.p041frame=document.createElement('iframe');f.src='" + fixture.crossUrl("/frame") + "';document.body.appendChild(f);";
    }
    private String rtc() {
        return "p.api=typeof RTCPeerConnection==='function'?1:0;p.invoked=1;if(!p.api){p.done=1;return;}"
                + "var c=window.p041peer=new RTCPeerConnection({iceServers:[{urls:'" + fixture.stunUrl() + "'}]});c.createDataChannel('fixture');"
                + "c.onicegatheringstatechange=()=>{if(c.iceGatheringState==='complete'){p.done=1;}};"
                + "c.createOffer().then(o=>c.setLocalDescription(o)).then(()=>{p.ok=1;}).catch(()=>{p.error=1;p.done=1;});";
    }
    private static JSONObject featureState(final ActivityScenario<WebActivity> scenario) throws Exception {
        final String result = evaluate(scenario, "JSON.stringify(window.p041||{})");
        final Object string = new JSONTokener(result).nextValue();
        return string instanceof String ? new JSONObject((String) string) : new JSONObject();
    }
    private static String evaluate(final ActivityScenario<WebActivity> scenario, final String script) throws Exception {
        final var result = new AtomicReference<String>(); final var finished = new CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, activity -> web(activity).evaluateJavascript(script, value -> { result.set(value); finished.countDown(); }));
        assertTrue("Browser evaluation did not complete", finished.await(3, TimeUnit.SECONDS));
        return result.get();
    }
    private static void awaitPage(final ActivityScenario<WebActivity> scenario) {
        final var loaded = new AtomicInteger();
        await("Fixture page did not load", () -> {
            BoundedActivityAction.onActivity(scenario, activity -> loaded.set("p041-page".equals(web(activity).getTitle()) && web(activity).getProgress() == 100 ? 1 : 0));
            return loaded.get() == 1;
        }, 12000);
    }
    private static void await(final String message, final BooleanSupplier condition, final long duration) {
        final long deadline = SystemClock.elapsedRealtime() + duration;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(50); }
        assertTrue(message, condition.getAsBoolean());
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void cleanupPage(final ActivityScenario<WebActivity> scenario) throws Exception {
        evaluate(scenario, "window.p041cleanup=0;if(window.p041ws)window.p041ws.close();if(window.p041dedicated)window.p041dedicated.terminate();"
                + "if(window.p041peer)window.p041peer.close();if(window.p041frame)window.p041frame.remove();"
                + "if(navigator.serviceWorker){navigator.serviceWorker.getRegistrations().then(a=>Promise.all(a.map(r=>r.unregister()))).then(()=>window.p041cleanup=1);}"
                + "else window.p041cleanup=1;true");
        final long deadline = SystemClock.elapsedRealtime() + 4000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (evaluate(scenario, "window.p041cleanup===1").equals("true")) return;
            SystemClock.sleep(50);
        }
        fail("Worker unregister did not complete before viewer destruction");
    }
    @After public void tearDown() throws Exception {
        try {
            if (fixture != null) fixture.assertHealthy();
        } finally {
            try {
                if (controlledTor != null) controlledTor.close();
            } finally {
                try {
                    if (directField != null) directField.set(null, previousDirect);
                    closeClient(directClient); closeClient(proxyClient);
                    if (fixture != null) fixture.close();
                } finally {
                    if (preferencesCaptured) {
                        SharedPreferencesUtils.setAppUseTor(context, oldTor);
                        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
                    }
                }
            }
        }
    }
    private static void closeClient(final OkHttpClient client) {
        if (client == null) return;
        client.dispatcher().cancelAll(); client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
    }
}
