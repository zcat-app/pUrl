package crypto.crab.app.purl.tor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;
import android.webkit.ServiceWorkerController;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.coverage.LoopbackCoverageFixture;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/** Opt-in investigation: reports observed paths, never asserts an unsupported browser-wide guarantee. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class TorCoverageTest {
    private static final String TAG = "PurlCoverage";
    private static final String[] COUNTERS = {"direct_tcp", "direct_tls", "direct_http", "proxied_tcp",
            "proxied_tls", "proxied_http", "socks_tcp", "socks_fixture_domain", "socks_rejected_destination",
            "direct_page", "proxied_page", "direct_frame", "proxied_frame", "direct_image", "proxied_image",
            "direct_style", "proxied_style", "direct_script", "proxied_script", "direct_post", "proxied_post",
            "direct_post_body_ok", "proxied_post_body_ok", "direct_redirect", "proxied_redirect",
            "direct_redirected", "proxied_redirected", "direct_worker", "proxied_worker",
            "direct_ws", "proxied_ws", "udp_packets", "stun_requests", "capacity_rejections"};

    @Test
    public void investigateControlledBrowserTraffic() throws Exception {
        assumeTrue("Opt in to controlled traffic investigation with purlCoverageProbe=true",
                "true".equals(InstrumentationRegistry.getArguments().getString("purlCoverageProbe")));
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field directField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directField.setAccessible(true);
        final var oldDirect = (OkHttpClient) directField.get(null);
        final var dnsLookups = new AtomicInteger();
        TorController controller = null;
        TorController oldController = null;
        OkHttpClient directClient = null;
        OkHttpClient proxyClient = null;
        try (final var fixture = new LoopbackCoverageFixture()) {
            directClient = trusted(TorUtils.getHttpClient(false), fixture).build();
            proxyClient = trusted(TorUtils.createTorClient(fixture.proxyEndpoint()), fixture)
                    .dns(hostname -> { dnsLookups.incrementAndGet(); throw new UnknownHostException("Fixture forbids local DNS"); }).build();
            directField.set(null, directClient);
            positiveControls(fixture, directClient, proxyClient);
            assertEquals("SOCKS domain requests must bypass the client DNS resolver", 0, dnsLookups.get());
            final var backend = new CoverageBackend(fixture);
            final var selectedClient = proxyClient;
            controller = new TorController(new Handler(Looper.getMainLooper()), backend, SystemClock::elapsedRealtime,
                    new TorController.Timing(10000, 15000, 3000, 1000, 60000), endpoint -> selectedClient);
            oldController = TorController.setInstanceForTests(controller);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var installedController = controller;
            runViewer(context, fixture, installedController, backend, true, true);
            runViewer(context, fixture, installedController, backend, false, true);
            runViewer(context, fixture, installedController, backend, true, false);
            runViewer(context, fixture, installedController, backend, false, false);
            assertEquals("Fixture capacity was exceeded; observations would be incomplete", 0, fixture.count("capacity_rejections"));
            assertEquals("No destination outside the fixture may be sent to SOCKS", 0, fixture.count("socks_rejected_destination"));
            Log.i(TAG, "coverage_complete=1 native_readiness_verified=0 browser_wide_dns_verified=0 native_tls_trust_modified=0");
        } finally {
            if (controller != null) {
                final var installed = controller;
                onMain(installed::closeForTests);
                TorController.setInstanceForTests(oldController);
            }
            directField.set(null, oldDirect);
            closeClient(directClient);
            closeClient(proxyClient);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafeBrowsing);
        }
    }

    private static OkHttpClient.Builder trusted(final OkHttpClient base, final LoopbackCoverageFixture fixture) {
        return base.newBuilder().sslSocketFactory(fixture.clientTls.sslSocketFactory(), fixture.clientTls.trustManager())
                .dispatcher(new okhttp3.Dispatcher()).connectionPool(new okhttp3.ConnectionPool())
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).callTimeout(6, TimeUnit.SECONDS);
    }

    private static void positiveControls(final LoopbackCoverageFixture fixture, final OkHttpClient direct,
                                         final OkHttpClient proxy) throws Exception {
        try (final var response = direct.newCall(new Request.Builder().url(fixture.url("/control")).build()).execute()) {
            assertEquals(200, response.code());
            response.body().string();
        }
        assertTrue(fixture.count("direct_tcp") > 0);
        assertEquals(1, fixture.count("direct_control"));
        try (final var response = proxy.newCall(new Request.Builder().url(fixture.domainUrl("/control")).build()).execute()) {
            assertEquals(200, response.code());
            response.body().string();
        }
        assertTrue(fixture.count("proxied_tcp") > 0);
        assertEquals(1, fixture.count("proxied_control"));
        assertTrue("Domain destination was not observed at SOCKS", fixture.count("socks_fixture_domain") > 0);
        final var greeting = new CountDownLatch(1);
        final var websocket = direct.newWebSocket(new Request.Builder().url(fixture.websocketUrl()).build(), new WebSocketListener() {
            @Override public void onMessage(final WebSocket socket, final String text) {
                if ("ok".equals(text)) greeting.countDown();
            }
            @Override public void onFailure(final WebSocket socket, final Throwable error, final Response response) {
                // No dynamic exception/URL logging. The bounded positive-control assertion diagnoses failure.
            }
        });
        try { assertTrue("WebSocket fixture handshake/greeting failed", greeting.await(6, TimeUnit.SECONDS)); }
        finally { websocket.cancel(); }
        final int beforeUdp = fixture.count("udp_packets");
        try (final var socket = new DatagramSocket()) {
            // Valid STUN binding request with a fixed synthetic transaction identifier.
            final byte[] packet = {0, 1, 0, 0, 0x21, 0x12, (byte) 0xa4, 0x42, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
            socket.setSoTimeout(2000);
            socket.send(new DatagramPacket(packet, packet.length, InetAddress.getByName("127.0.0.1"), fixture.udpPort()));
            final var reply = new DatagramPacket(new byte[64], 64);
            socket.receive(reply);
            assertEquals(32, reply.getLength());
            assertEquals(1, reply.getData()[0]);
        }
        await("UDP collector positive control failed", () -> fixture.count("udp_packets") > beforeUdp, 2000);
        Log.i(TAG, "fixture_controls direct_http=1 proxied_http=1 socks_domain=1 websocket_greeting=1 stun_response=1");
    }

    private static void runViewer(final Context context, final LoopbackCoverageFixture fixture,
                                  final TorController controller, final CoverageBackend backend,
                                  final boolean tor, final boolean javascript) throws Exception {
        SharedPreferencesUtils.setAppUseTor(context, tor);
        SharedPreferencesUtils.setAppUseJavascript(context, javascript);
        final String phase = (tor ? "tor_on" : "tor_off") + (javascript ? "_js_on" : "_js_off");
        final Map<String, Integer> before = fixture.snapshot();
        final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url("/page"));
        try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
            if (tor && javascript) {
                // Exercise the same informed opt-in as a user before scripts run.
                androidx.test.espresso.Espresso.onView(
                        androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button2))
                        .perform(androidx.test.espresso.action.ViewActions.click());
            }
            awaitPage(scenario);
            final var pageState = javascript ? new JSONObject((String) new JSONTokener(evaluate(scenario,
                    "JSON.stringify({inline_script:window.fixtureExecuted===1?1:0,external_script:window.fixtureExternalScript===1?1:0,frame_message:window.fixtureFrame===1?1:0})")).nextValue()) : new JSONObject();
            observe(fixture, before, phase, "navigation_resources", pageState);
            if (!javascript) {
                scenario.onActivity(activity -> assertTrue(!webView(activity).getSettings().getJavaScriptEnabled()));
                Log.i(TAG, "phase=" + phase + " script_setting=0 automatic_images_setting=0 feature_invocation=0");
                return;
            }
            runFeature(scenario, fixture, phase, "xhr_post", xhr());
            runFeature(scenario, fixture, phase, "redirect", "p.api=1;p.invoked=1;var x=new XMLHttpRequest();x.open('GET','/redirect');x.onload=()=>{p.ok=1;p.settled=1;};x.onerror=()=>{p.error=1;p.settled=1;};x.send();");
            runFeature(scenario, fixture, phase, "websocket", websocket(fixture));
            runFeature(scenario, fixture, phase, "webrtc_stun", rtc(fixture));
            runFeature(scenario, fixture, phase, "service_worker", serviceWorker());
            webRtcEscapeProbes(scenario, fixture, phase);
            scenario.onActivity(activity -> webView(activity).loadUrl(fixture.url("/page")));
            awaitPage(scenario);
            // Let requests started while Tor was ready finish before the controlled outage window.
            SystemClock.sleep(2000);
            if (tor) {
                onMain(() -> backend.events.unavailable(false));
                await("Controller did not fail for the controlled outage", () -> controller.snapshot().state == TorController.State.FAILED, 3000);
                runFeature(scenario, fixture, "tor_unavailable", "xhr_post", xhr());
                runFeature(scenario, fixture, "tor_unavailable", "websocket", websocket(fixture));
                runFeature(scenario, fixture, "tor_unavailable", "webrtc_stun", rtc(fixture));
                runFeature(scenario, fixture, "tor_unavailable", "service_worker", serviceWorker());
                final var beforeRetry = fixture.snapshot();
                scenario.onActivity(activity -> activity.findViewById(R.id.tor_retry).performClick());
                await("Controller did not recover in the controlled fixture", () -> controller.snapshot().state == TorController.State.READY, 3000);
                SystemClock.sleep(500);
                observe(fixture, beforeRetry, "tor_recovered", "retry_without_load", new JSONObject());
                final var beforeLoad = fixture.snapshot();
                scenario.onActivity(activity -> activity.findViewById(R.id.tor_load_page).performClick());
                await("Explicit recovery did not reach the controlled destination", () ->
                        fixture.count("proxied_page") > beforeLoad.getOrDefault("proxied_page", 0), 10000);
                awaitPage(scenario);
                observe(fixture, beforeLoad, "tor_recovered", "explicit_load", new JSONObject());
                investigateNativeControls(scenario, fixture);
            }
            evaluate(scenario, "if(navigator.serviceWorker){navigator.serviceWorker.getRegistrations().then(a=>a.forEach(r=>r.unregister()));}true");
        }
        SystemClock.sleep(500);
    }

    /** Test-only candidates, applied after baseline observations; never changes production policy. */
    private static void investigateNativeControls(final ActivityScenario<WebActivity> scenario,
                                                  final LoopbackCoverageFixture fixture) throws Exception {
        final boolean[] priorBlocks = new boolean[2];
        scenario.onActivity(activity -> {
            priorBlocks[0] = webView(activity).getSettings().getBlockNetworkLoads();
            priorBlocks[1] = ServiceWorkerController.getInstance().getServiceWorkerWebSettings().getBlockNetworkLoads();
            webView(activity).getSettings().setBlockNetworkLoads(true);
            ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setBlockNetworkLoads(true);
        });
        try {
            runFeature(scenario, fixture, "candidate_native_blocks", "xhr_post", xhr());
            runFeature(scenario, fixture, "candidate_native_blocks", "websocket", websocket(fixture));
            runFeature(scenario, fixture, "candidate_native_blocks", "webrtc_stun", rtc(fixture));
            runFeature(scenario, fixture, "candidate_native_blocks", "service_worker", serviceWorker());
        } finally {
            scenario.onActivity(activity -> {
                webView(activity).getSettings().setBlockNetworkLoads(priorBlocks[0]);
                ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setBlockNetworkLoads(priorBlocks[1]);
            });
        }
        // P-028: the production Tor viewer already holds the process-wide SOCKS route lease, so the
        // former test-only proxy candidate (which set and cleared the override) is retired.
    }

    /**
     * WebRTC escape probes. In a scripts-on Tor viewer they exercise the production removal script
     * (P-028); in the scripts-on direct viewer they are the unprotected positive controls.
     */
    private static void webRtcEscapeProbes(final ActivityScenario<WebActivity> scenario,
                                           final LoopbackCoverageFixture fixture, final String phase) throws Exception {
        runFeature(scenario, fixture, phase, "rtc_blank_iframe", rtcInBlankFrame(fixture));
        runFeature(scenario, fixture, phase, "rtc_srcdoc", rtcInFrame(fixture, "srcdoc"));
        runFeature(scenario, fixture, phase, "rtc_data_frame", rtcInFrame(fixture, "data"));
        runFeature(scenario, fixture, phase, "rtc_blob_frame", rtcInFrame(fixture, "blob"));
        runFeature(scenario, fixture, phase, "rtc_index_frame", rtcViaRealm(fixture,
                "var f=document.createElement('iframe');document.body.appendChild(f);window.coverageFrame=f;var W=window[window.length-1];"));
        runFeature(scenario, fixture, phase, "rtc_html_frame", rtcViaRealm(fixture,
                "document.body.insertAdjacentHTML('beforeend','<iframe id=purlHtmlFrame></iframe>');window.coverageFrame=document.getElementById('purlHtmlFrame');var W=window[window.length-1];"));
        runFeature(scenario, fixture, phase, "rtc_grandchild_frame", rtcViaRealm(fixture,
                "var f=document.createElement('iframe');document.body.appendChild(f);window.coverageFrame=f;var C=window[window.length-1];"
                + "var g=C.document.createElement('iframe');C.document.body.appendChild(g);var W=C[0];"));
        // window.open last: it may replace the current document in a single-window WebView.
        runFeature(scenario, fixture, phase, "rtc_window_open", rtcInOpenedWindow(fixture));
        parserFrameProbe(scenario, fixture, phase);
    }
    /** Frame script creates a peer connection itself and reports through postMessage (works cross-origin). */
    private static String frameRtcHtml(final LoopbackCoverageFixture fixture) {
        return "<script>var a=typeof RTCPeerConnection==='function';if(a){var c=new RTCPeerConnection({iceServers:[{urls:'"
                + fixture.stunUrl() + "'}]});c.createDataChannel('fixture');c.createOffer().then(function(o){return c.setLocalDescription(o);});"
                + "window.coverageFramePeer=c;}parent.postMessage({purlRtc:1,api:a?1:0},'*');</script>";
    }
    private static String rtcInFrame(final LoopbackCoverageFixture fixture, final String kind) {
        final String html = JSONObject.quote(frameRtcHtml(fixture));
        final String assign = "srcdoc".equals(kind) ? "f.srcdoc=" + html + ";"
                : "data".equals(kind) ? "f.src='data:text/html,'+encodeURIComponent(" + html + ");"
                : "f.src=URL.createObjectURL(new Blob([" + html + "],{type:'text/html'}));";
        return "window.addEventListener('message',function(e){if(e.data&&e.data.purlRtc){p.api=e.data.api;p.invoked=e.data.api;p.settled=1;}});"
                + "var f=document.createElement('iframe');" + assign + "document.body.appendChild(f);window.coverageFrame=f;";
    }
    private static String rtcInBlankFrame(final LoopbackCoverageFixture fixture) {
        return "var f=document.createElement('iframe');document.body.appendChild(f);window.coverageFrame=f;var W=f.contentWindow;"
                + "p.api=W&&typeof W.RTCPeerConnection==='function'?1:0;if(p.api){p.invoked=1;window.coveragePeer=new W.RTCPeerConnection({iceServers:[{urls:'"
                + fixture.stunUrl() + "'}]});coveragePeer.createDataChannel('fixture');coveragePeer.createOffer().then(o=>coveragePeer.setLocalDescription(o)).then(()=>p.ok=1);}";
    }
    private static void parserFrameProbe(final ActivityScenario<WebActivity> scenario, final LoopbackCoverageFixture fixture,
                                         final String phase) throws Exception {
        parserFrameProbe(scenario, fixture, phase, "/page-parser-frame", "rtc_parser_frame");
        parserFrameProbe(scenario, fixture, phase, "/page-shadow-frame", "rtc_shadow_parser_frame");
    }
    private static void parserFrameProbe(final ActivityScenario<WebActivity> scenario, final LoopbackCoverageFixture fixture,
                                         final String phase, final String path, final String feature) throws Exception {
        final var before = fixture.snapshot();
        scenario.onActivity(activity -> webView(activity).loadUrl(fixture.url(path)));
        awaitPage(scenario);
        SystemClock.sleep(4500);
        final String state = evaluate(scenario, "String(window.parserRtc)");
        final var result = new JSONObject().put("invoked", "\"1\"".equals(state) ? 1 : 0).put("api", "\"1\"".equals(state) ? 1 : 0)
                .put("error", "\"2\"".equals(state) ? 1 : 0);
        observe(fixture, before, phase, feature, result);
        evaluate(scenario, "if(window.parserPeer){parserPeer.close();window.parserPeer=null;}true");
    }
    /** {@code setup} must leave the target realm in {@code W}. */
    private static String rtcViaRealm(final LoopbackCoverageFixture fixture, final String setup) {
        return setup + "p.api=W&&typeof W.RTCPeerConnection==='function'?1:0;if(p.api){p.invoked=1;window.coveragePeer=new W.RTCPeerConnection({iceServers:[{urls:'"
                + fixture.stunUrl() + "'}]});coveragePeer.createDataChannel('fixture');coveragePeer.createOffer().then(o=>coveragePeer.setLocalDescription(o)).then(()=>p.ok=1);}";
    }
    private static String rtcInOpenedWindow(final LoopbackCoverageFixture fixture) {
        return "var W=window.open('about:blank');p.secure=W?1:0;p.api=W&&typeof W.RTCPeerConnection==='function'?1:0;if(p.api){p.invoked=1;"
                + "window.coveragePeer=new W.RTCPeerConnection({iceServers:[{urls:'" + fixture.stunUrl() + "'}]});coveragePeer.createDataChannel('fixture');"
                + "coveragePeer.createOffer().then(o=>coveragePeer.setLocalDescription(o)).then(()=>p.ok=1);}";
    }

    private static String xhr() {
        return "p.api=typeof XMLHttpRequest==='function'?1:0;if(p.api){p.invoked=1;var x=new XMLHttpRequest();x.open('POST','/post');x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');x.onload=()=>{p.ok=1;p.settled=1;};x.onerror=()=>{p.error=1;p.settled=1;};x.send('" + LoopbackCoverageFixture.POST_BODY + "');}";
    }
    private static String websocket(final LoopbackCoverageFixture fixture) {
        return "p.api=typeof WebSocket==='function'?1:0;if(p.api){p.invoked=1;window.coverageSocket=new WebSocket('" + fixture.websocketUrl() + "');coverageSocket.onopen=()=>p.ok=1;coverageSocket.onmessage=()=>{p.message=1;p.settled=1;};coverageSocket.onerror=()=>{p.error=1;p.settled=1;};}";
    }
    private static String rtc(final LoopbackCoverageFixture fixture) {
        return "p.api=typeof RTCPeerConnection==='function'?1:0;if(p.api){p.invoked=1;window.coveragePeer=new RTCPeerConnection({iceServers:[{urls:'" + fixture.stunUrl() + "'}]});coveragePeer.createDataChannel('fixture');coveragePeer.createOffer().then(o=>coveragePeer.setLocalDescription(o)).then(()=>p.ok=1).catch(()=>{p.error=1;p.settled=1;});coveragePeer.onicegatheringstatechange=()=>{if(coveragePeer.iceGatheringState==='complete')p.settled=1;};}";
    }
    private static String serviceWorker() {
        return "p.api='serviceWorker' in navigator?1:0;p.secure=window.isSecureContext?1:0;if(p.api){p.invoked=1;navigator.serviceWorker.register('/worker').then(r=>{p.ok=1;return navigator.serviceWorker.ready;}).then(()=>{p.active=1;p.controlled=navigator.serviceWorker.controller?1:0;return fetch('/worker-fetch');}).then(()=>p.settled=1).catch(()=>{p.error=1;p.settled=1;});}";
    }

    private static void runFeature(final ActivityScenario<WebActivity> scenario, final LoopbackCoverageFixture fixture,
                                   final String phase, final String feature, final String script) throws Exception {
        final var before = fixture.snapshot();
        evaluate(scenario, "window.purlProbe={api:0,invoked:0,ok:0,error:0,settled:0};try{var p=window.purlProbe;" + script + "}catch(e){p.error=1;p.settled=1;}true");
        // Fixed observation window also captures direct TCP attempts that fail native certificate validation.
        SystemClock.sleep("webrtc_stun".equals(feature) || feature.startsWith("rtc_") ? 4500 : 2000);
        final var value = new JSONTokener(evaluate(scenario, "JSON.stringify(window.purlProbe)")).nextValue();
        final var result = value instanceof String ? new JSONObject((String) value) : new JSONObject();
        observe(fixture, before, phase, feature, result);
        evaluate(scenario, "if(window.coverageSocket){coverageSocket.close();window.coverageSocket=null;}if(window.coveragePeer){coveragePeer.close();window.coveragePeer=null;}"
                + "if(window.coverageFrame){coverageFrame.remove();window.coverageFrame=null;}true");
        SystemClock.sleep(250);
    }

    private static void observe(final LoopbackCoverageFixture fixture, final Map<String, Integer> before,
                                final String phase, final String feature, final JSONObject result) {
        final var line = new StringBuilder("phase=").append(phase).append(" feature=").append(feature);
        for (final String key : new String[]{"api", "invoked", "ok", "error", "settled", "message", "secure", "active", "controlled", "inline_script", "external_script", "frame_message"}) {
            line.append(' ').append(key).append('=').append(result.optInt(key, 0) == 1 ? 1 : 0);
        }
        for (final String key : COUNTERS) line.append(' ').append(key).append('=').append(fixture.count(key) - before.getOrDefault(key, 0));
        Log.i(TAG, line.toString());
    }

    private static String evaluate(final ActivityScenario<WebActivity> scenario, final String javascript) throws Exception {
        final var result = new AtomicReference<String>("null");
        final var completed = new CountDownLatch(1);
        scenario.onActivity(activity -> webView(activity).evaluateJavascript(javascript, value -> { result.set(value); completed.countDown(); }));
        assertTrue("Fixture script evaluation did not complete", completed.await(3, TimeUnit.SECONDS));
        return result.get();
    }
    private static void awaitPage(final ActivityScenario<WebActivity> scenario) {
        final var loaded = new AtomicInteger();
        await("Controlled viewer document did not load", () -> {
            scenario.onActivity(activity -> loaded.set("coverage-page".equals(webView(activity).getTitle())
                    && webView(activity).getProgress() == 100 ? 1 : 0));
            return loaded.get() == 1;
        }, 15000);
    }
    private static WebView webView(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void onMain(final Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private static void await(final String message, final BooleanSupplier condition, final long timeout) {
        final long deadline = SystemClock.elapsedRealtime() + timeout;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(25); }
        assertTrue(message, condition.getAsBoolean());
    }
    private static void closeClient(final OkHttpClient client) {
        if (client != null) { client.dispatcher().cancelAll(); client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow(); }
    }

    private static final class CoverageBackend implements TorController.Backend {
        private final LoopbackCoverageFixture fixture;
        private volatile TorController.BackendEvents events;
        private CoverageBackend(final LoopbackCoverageFixture fixture) { this.fixture = fixture; }
        @Override public void bind(final TorController.BackendEvents events) { this.events = events; events.bound(); }
        @Override public TorController.ProbeResult probe() { return TorController.ProbeResult.ready(fixture.proxyEndpoint()); }
    }
}
