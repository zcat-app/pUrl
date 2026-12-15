package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.lifecycle.Lifecycle;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.coverage.DirectIceLoopbackFixture;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;

/** Opt-in local primitive only: no public DNS/operator, VPN inference or production result bridge. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class DirectIceFeasibilityTest {
    private static final String TAG = "P046DirectIce";
    private static final int MAX_BYTES = 16 * 1024;
    private static final long GATHER_MS = 12000;
    private static final Field RENDERER = field(WebActivity.class, "renderer");

    @Test public void investigateOwnedDirectIceAndRetirement() throws Exception {
        assumeTrue("Explicit opt-in only", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlDirectIceProbe")));
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field clientField = field(TorUtils.class, "httpClientNoTor");
        final Object oldClient = clientField.get(null);
        assertNull("No other diagnostic may own the destroy hook", WebActivity.afterRendererDestroyForTests);
        final var destroyed = new AtomicReference<WebView>();
        final var adapterPages = new AtomicInteger();
        OkHttpClient client = null;
        DirectIceLoopbackFixture fixture = null;
        Throwable primaryFailure = null;
        try {
            onMain(() -> assertEquals("Fresh idle coordinator required", NativeFormProxyCoordinator.Availability.IDLE,
                    NativeFormProxyCoordinator.getInstance(context).availability()));
            fixture = new DirectIceLoopbackFixture();
            final var selected = fixture;
            final int port = okhttp3.HttpUrl.get(fixture.ownedDocumentUrl()).port();
            client = TorUtils.getHttpClient(false).newBuilder()
                    .sslSocketFactory(fixture.clientTls.sslSocketFactory(), fixture.clientTls.trustManager())
                    .dispatcher(new okhttp3.Dispatcher()).connectionPool(new okhttp3.ConnectionPool())
                    .dns(host -> {
                        if (!"127.0.0.1".equals(host)) throw new java.net.UnknownHostException("Nonfixture resolver input refused");
                        return java.util.Collections.singletonList(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
                    })
                    .addInterceptor(chain -> {
                        final var u = chain.request().url();
                        if (!"https".equals(u.scheme()) || !"127.0.0.1".equals(u.host()) || u.port() != port
                                || !"/direct-ice".equals(u.encodedPath()) || u.query() != null
                                || !"GET".equals(chain.request().method())) throw new IOException("Nonfixture request refused");
                        return chain.proceed(chain.request());
                    })
                    .addNetworkInterceptor(chain -> { adapterPages.incrementAndGet(); return chain.proceed(chain.request()); })
                    .connectTimeout(3, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).callTimeout(6, TimeUnit.SECONDS)
                    .build();
            clientField.set(null, client);
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
            assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, false));
            onMain(() -> WebActivity.afterRendererDestroyForTests = destroyed::set);
            javaUdpControl(fixture);

            // Java UDP counters are outside this native baseline; actual viewer positive must succeed first.
            try (final var owner = new Owner(context, selected, destroyed, adapterPages, true)) {
                final int requests = fixture.count("stun_requests"), responses = fixture.count("stun_responses");
                owner.start();
                final var state = owner.terminal();
                assertEquals("Native RTCPeerConnection unavailable: stop at provider boundary", 1, state.getInt("api"));
                assertEquals(1, state.getInt("invoked"));
                assertEquals("complete", state.getString("status"));
                assertEquals(0, state.getInt("deadline")); assertEquals(0, state.getInt("overflow"));
                assertTrue("No actual native candidates: feasibility unsupported", state.getJSONArray("candidates").length() > 0);
                assertTrue("No native STUN binding request after Java baseline", fixture.count("stun_requests") > requests);
                assertTrue("No native STUN response after Java baseline", fixture.count("stun_responses") > responses);
                emit("native_positive", state, fixture.count("stun_requests") - requests,
                        fixture.count("stun_responses") - responses);
            }
            // No evaluateJavascript when scripts are disabled, even for the owned page.
            try (final var owner = new Owner(context, selected, destroyed, adapterPages, false)) {
                final int packets = fixture.count("udp_packets");
                owner.requireScriptsOff(); SystemClock.sleep(500);
                assertEquals(packets, fixture.count("udp_packets"));
                Log.i(TAG, "case=scripts_off outcome=unavailable evaluated=0");
            }
            try (final var owner = new Owner(context, selected, destroyed, adapterPages, true)) {
                final int packets = fixture.count("udp_packets");
                owner.evaluate("Object.defineProperty(window,'RTCPeerConnection',{value:undefined,configurable:true});return 1;");
                owner.start(); final var state = owner.terminal();
                assertEquals(0, state.getInt("api")); assertEquals("unavailable", state.getString("status"));
                assertEquals(1, state.getInt("closed")); assertEquals(packets, fixture.count("udp_packets"));
                emit("api_removed", state, 0, 0);
            }
            fixture.setStunReplies(false);
            try (final var owner = new Owner(context, selected, destroyed, adapterPages, true)) {
                final int requests = fixture.count("stun_requests"), responses = fixture.count("stun_responses");
                owner.start(); final var state = owner.terminal();
                assertTrue("Silenced fixture was not exercised by native ICE", fixture.count("stun_requests") > requests);
                assertEquals(responses, fixture.count("stun_responses"));
                // A host candidate/completed gather with no server reply still has no STUN mapping proof.
                assertTrue(state.getInt("deadline") == 1 || state.getInt("errors") > 0
                        || "complete".equals(state.getString("status")));
                emit("nonresponding_inconclusive", state, fixture.count("stun_requests") - requests, 0);
            }
            try (final var owner = new Owner(context, selected, destroyed, adapterPages, true)) {
                final int requests = fixture.count("stun_requests");
                owner.start(); await("Native pending request before Cancel", () -> selected.count("stun_requests") > requests, 5000);
                assertEquals("Cancel needs actual pending gathering", "running", owner.snapshot().getString("status"));
                final var stopped = owner.stop("cancelled");
                assertEquals("cancelled", stopped.getString("status")); assertEquals(1, stopped.getInt("closed"));
                final String stable = stopped.toString(); SystemClock.sleep(500);
                assertEquals("Closed terminal state changed after Cancel", stable, owner.snapshot().toString());
                emit("cancelled", stopped, fixture.count("stun_requests") - requests, 0);
            }
            final Owner oldOwner;
            final Receipt delayed;
            try (final var owner = new Owner(context, selected, destroyed, adapterPages, true)) {
                final int requests = fixture.count("stun_requests");
                owner.start(); await("Native pending request before owner retirement", () -> selected.count("stun_requests") > requests, 5000);
                assertEquals("Stale-owner control needs actual pending gathering", "running", owner.snapshot().getString("status"));
                owner.stop("cancelled");
                delayed = owner.read("return window.p046State;"); oldOwner = owner;
            }
            try (final var replacement = new Owner(context, selected, destroyed, adapterPages, true)) {
                assertEquals("Deliberately same URL, never same ownership proof", oldOwner.url, replacement.url);
                assertNotSame(oldOwner.view, replacement.view); assertNotSame(oldOwner.renderer, replacement.renderer);
                assertNotSame(oldOwner.lease, replacement.lease); assertNotEquals(oldOwner.document, replacement.document);
                final var accepted = new AtomicInteger();
                onMain(() -> { if (oldOwner.accepts(delayed) || replacement.accepts(delayed)) accepted.incrementAndGet(); });
                assertEquals("Late receipt restored destroyed/replacement ownership", 0, accepted.get());
                Log.i(TAG, "case=stale_owner old_lease_current=0 same_url=1 accepted=0");
            }
            assertEquals(0, fixture.count("capacity_rejections"));
            assertEquals("Direct diagnostic did not use SOCKS", 0, fixture.count("socks_tcp"));
            Log.i(TAG, "complete=1 public_vpn=0 dns_tested=0 production_consent=0");
        } catch (Exception | AssertionError failure) {
            primaryFailure = failure; throw failure;
        } finally {
            try {
            // Preserve the primary failure while still attempting all owned cleanup/restoration.
            try {
                if (client != null) {
                    client.dispatcher().cancelAll(); client.connectionPool().evictAll();
                    client.dispatcher().executorService().shutdownNow();
                    assertTrue("Fixture adapter executor not retired", client.dispatcher().executorService().awaitTermination(5, TimeUnit.SECONDS));
                }
            } finally {
                try {
                    if (fixture != null) { fixture.close(); assertTrue("Fixture threads not retired", fixture.isRetired()); }
                } finally {
                    try { clientField.set(null, oldClient); } finally {
                    try { onMain(() -> WebActivity.afterRendererDestroyForTests = null); } finally {
                    final boolean torRestored = SharedPreferencesUtils.setAppUseTor(context, oldTor);
                    final boolean jsRestored = SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                    final boolean safeRestored = SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
                    assertTrue("Original preferences must be restored", torRestored && jsRestored && safeRestored);
                    assertEquals(oldTor, SharedPreferencesUtils.isAppUseTor(context));
                    assertEquals(oldJs, SharedPreferencesUtils.isAppUseJavascript(context));
                    assertEquals(oldSafe, SharedPreferencesUtils.isAppUseSafeBrowsing(context));
                    } }
                }
            }
            } catch (Exception | AssertionError cleanup) {
                if (primaryFailure == null) throw cleanup;
                primaryFailure.addSuppressed(cleanup);
            }
        }
    }

    private static void javaUdpControl(DirectIceLoopbackFixture fixture) throws Exception {
        final byte[] request = new byte[20]; request[1] = 1;
        final byte[] cookie = {0x21, 0x12, (byte) 0xa4, 0x42}; System.arraycopy(cookie, 0, request, 4, 4);
        for (int i = 8; i < 20; i++) request[i] = (byte) i;
        final int before = fixture.count("stun_responses");
        try (final var socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), fixture.udpPort()); socket.setSoTimeout(2000);
            socket.send(new DatagramPacket(request, request.length));
            final var reply = new DatagramPacket(new byte[64], 64); socket.receive(reply);
            final byte[] b = reply.getData();
            assertEquals(32, reply.getLength()); assertEquals(1, b[0]); assertEquals(1, b[1]);
            assertEquals(0, b[2]); assertEquals(12, b[3]);
            assertArrayEquals(Arrays.copyOfRange(request, 4, 20), Arrays.copyOfRange(b, 4, 20));
            assertEquals(0, b[20]); assertEquals(0x20, b[21]); assertEquals(0, b[22]); assertEquals(8, b[23]); assertEquals(1, b[25]);
            final int mappedPort = (((b[26] & 255) << 8) | (b[27] & 255)) ^ 0x2112;
            assertEquals(socket.getLocalPort(), mappedPort);
            final byte[] mapped = new byte[4]; for (int i = 0; i < 4; i++) mapped[i] = (byte) (b[28 + i] ^ cookie[i]);
            assertArrayEquals(socket.getLocalAddress().getAddress(), mapped);
        }
        await("Java fixture response receipt", () -> fixture.count("stun_responses") == before + 1, 2000);
        Log.i(TAG, "case=java_udp_control valid_binding_response=1 native_viewer=0");
    }

    /** Uses existing app-only test seams. No hidden platform API/reflection or product bridge. */
    private static final class Owner implements AutoCloseable {
        final ActivityScenario<WebActivity> scenario;
        final String url;
        final DirectIceLoopbackFixture fixture;
        final AtomicReference<WebView> destroyed;
        WebActivity activity; WebView view; Object renderer;
        long generation; String document; NativeFormProxyCoordinator.RouteLease lease;
        boolean closed;
        Owner(Context context, DirectIceLoopbackFixture fixture, AtomicReference<WebView> destroyed,
              AtomicInteger adapterPages, boolean scripts) throws Exception {
            this.fixture = fixture; this.destroyed = destroyed; url = fixture.ownedDocumentUrl();
            destroyed.set(null); assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, scripts));
            final int httpBefore = fixture.count("direct_direct_ice"), adapterBefore = adapterPages.get();
            scenario = ActivityScenario.launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
            try {
                BoundedActivityAction.onActivity(scenario, a -> activity = a);
                await("Owned numeric document/current real Direct lease", () -> {
                    final var ready = new AtomicInteger();
                    BoundedActivityAction.onActivity(scenario, a -> {
                        if (a != activity || !a.hasRendererForTests()) return;
                        // Cold provider startup can finish after launch. Pin the first live pair only.
                        if (renderer == null) {
                            final WebView candidate = a.findViewById(R.id.activity_web_view);
                            final Object owner = readField(RENDERER, a);
                            if (candidate == null || owner == null) return;
                            assertSame(candidate, readField(field(owner.getClass(), "view"), owner));
                            view = candidate;
                            renderer = owner;
                            generation = a.rendererGenerationForTests();
                        }
                        if (readField(RENDERER, a) != renderer || a.rendererGenerationForTests() != generation
                                || a.findViewById(R.id.activity_web_view) != view) return;
                        final Object l = readField(field(renderer.getClass(), "lease"), renderer);
                        if (!(l instanceof NativeFormProxyCoordinator.RouteLease)) return;
                        lease = (NativeFormProxyCoordinator.RouteLease) l;
                        if (current() && "direct-ice-owned".equals(view.getTitle()) && view.getProgress() == 100) ready.set(1);
                    });
                    return ready.get() == 1;
                }, 15000);
                assertTrue("Adapter did not exercise owned HTTP", adapterPages.get() > adapterBefore);
                assertEquals("Expected one fresh owned page", httpBefore + 1, fixture.count("direct_direct_ice"));
                document = fixture.documentNonce(); assertNotNull(document);
                BoundedActivityAction.onActivity(scenario, a -> assertFalse("Safe Browsing must be disabled for this fixture", view.getSettings().getSafeBrowsingEnabled()));
                if (scripts) assertEquals(1, evaluate("return window.p046Document===" + JSONObject.quote(document) + "?1:0;").getInt("value"));
            } catch (Exception | AssertionError failure) {
                try { close(); } catch (Exception | AssertionError cleanup) { failure.addSuppressed(cleanup); }
                throw failure;
            }
        }
        boolean current() {
            return !closed && activity != null && activity.getLifecycle().getCurrentState() == Lifecycle.State.RESUMED
                    && activity.hasRendererForTests() && readField(RENDERER, activity) == renderer
                    && activity.rendererGenerationForTests() == generation && activity.findViewById(R.id.activity_web_view) == view
                    && destroyed.get() != view && lease != null && readField(field(renderer.getClass(), "lease"), renderer) == lease
                    && lease.isCurrent() && lease.identity().ordinaryDirect()
                    && NativeFormProxyCoordinator.getInstance().isRouteReady(view, lease) && url.equals(view.getUrl());
        }
        boolean accepts(Receipt receipt) { return receipt.owner == this && current() && document.equals(receipt.document); }
        void requireScriptsOff() {
            BoundedActivityAction.onActivity(scenario, a -> { assertTrue(current()); assertFalse(view.getSettings().getJavaScriptEnabled()); });
        }
        JSONObject evaluate(String body) throws Exception { return read(body).envelope; }
        Receipt read(String body) throws Exception {
            final var done = new CountDownLatch(1); final var raw = new AtomicReference<String>();
            final var accepted = new AtomicInteger();
            BoundedActivityAction.onActivity(scenario, a -> {
                assertTrue("Owner/lease unavailable before evaluation", current());
                assertTrue("Never evaluate script-disabled fixture", view.getSettings().getJavaScriptEnabled());
                final String script = "(function(){if(window.p046Document!==" + JSONObject.quote(document)
                        + ")return JSON.stringify({stale:1});return JSON.stringify({doc:window.p046Document,value:(function(){"
                        + body + "})()});})()";
                view.evaluateJavascript(script, value -> {
                    if (current()) { raw.set(value); accepted.set(1); } done.countDown();
                });
            });
            assertTrue("Evaluation deadline is a failure, not retirement", done.await(3, TimeUnit.SECONDS));
            assertEquals("Stale callback rejected", 1, accepted.get());
            assertTrue(raw.get().getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES);
            final Object decoded = new JSONTokener(raw.get()).nextValue(); assertTrue(decoded instanceof String);
            assertTrue(((String) decoded).getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES);
            final var envelope = new JSONObject((String) decoded);
            assertFalse("Owned document replaced", envelope.optInt("stale", 0) == 1);
            assertEquals(document, envelope.getString("doc"));
            return new Receipt(this, document, envelope);
        }
        void start() throws Exception { evaluate(setup(fixture.stunUrl())); }
        JSONObject snapshot() throws Exception { return evaluate("return window.p046State;").getJSONObject("value"); }
        JSONObject terminal() throws Exception {
            final var last = new AtomicReference<JSONObject>(); final long end = SystemClock.elapsedRealtime() + GATHER_MS + 4000;
            do {
                final var state = snapshot(); bounds(state); last.set(state);
                if (!"running".equals(state.getString("status"))) return state;
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < end);
            throw new AssertionError("Native gathering/evaluation not bounded; no success or retirement inferred");
        }
        JSONObject stop(String reason) throws Exception {
            final var value = evaluate("return window.p046Stop?window.p046Stop(" + JSONObject.quote(reason)
                    + "):{closed:1,notStarted:1};").getJSONObject("value");
            assertEquals("Peer not observably closed", 1, value.getInt("closed")); return value;
        }
        @Override public void close() throws Exception {
            if (closed) return;
            Throwable problem = null;
            try {
                final var shouldStop = new AtomicInteger();
                BoundedActivityAction.onActivity(scenario, a -> { if (current() && view.getSettings().getJavaScriptEnabled()) shouldStop.set(1); });
                if (shouldStop.get() == 1) stop("closed");
            } catch (Exception | AssertionError failure) { problem = failure; }
            try {
                try (final var finish = BoundedActivityAction.finishBeforeClose(scenario)) { /* normal finish */ }
            } catch (Exception | AssertionError failure) { if (problem == null) problem = failure; else problem.addSuppressed(failure); }
            try { scenario.close(); } catch (Exception | AssertionError failure) { if (problem == null) problem = failure; else problem.addSuppressed(failure); }
            closed = true;
            try {
                assertSame("Exact owned WebView destroy callback absent", view, destroyed.get());
                assertTrue("Old lease not retired", lease == null || !lease.isCurrent());
                await("Actual coordinator proxy/broker retirement", () -> {
                    final var idle = new AtomicInteger(); onMain(() -> {
                        if (NativeFormProxyCoordinator.getInstance().availability() == NativeFormProxyCoordinator.Availability.IDLE) idle.set(1);
                    }); return idle.get() == 1;
                }, 10000);
                SystemClock.sleep(500); final int quiet = fixture.count("udp_packets");
                SystemClock.sleep(500); assertEquals("Owned STUN packets after observed renderer/lease retirement", quiet, fixture.count("udp_packets"));
            } catch (Exception | AssertionError failure) { if (problem == null) problem = failure; else problem.addSuppressed(failure); }
            if (problem instanceof Exception) throw (Exception) problem;
            if (problem instanceof Error) throw (Error) problem;
        }
    }
    private static final class Receipt {
        final Owner owner; final String document; final JSONObject envelope;
        Receipt(Owner owner, String document, JSONObject envelope) { this.owner = owner; this.document = document; this.envelope = envelope; }
    }
    private static String setup(String stun) {
        return "var p=window.p046State={api:typeof RTCPeerConnection==='function'?1:0,invoked:0,status:'running',"
                + "deadline:0,overflow:0,errors:0,closed:0,candidates:[]};var c=null,t=null,active=true;"
                + "window.p046Stop=function(reason){if(active){active=false;if(t)clearTimeout(t);if(c){c.onicecandidate=null;"
                + "c.onicecandidateerror=null;c.onicegatheringstatechange=null;c.close();}p.closed=!c||c.signalingState==='closed'?1:0;p.status=reason;}return p;};"
                + "if(!p.api){window.p046Stop('unavailable');return p;}try{c=new RTCPeerConnection({iceServers:[{urls:"
                + JSONObject.quote(stun) + "}]});window.p046Peer=c;p.invoked=1;"
                + "c.onicecandidate=function(e){if(!active)return;if(!e.candidate){window.p046Stop('complete');return;}"
                + "var q=e.candidate,r=String(q.candidate||''),k=String(q.type||''),v=String(q.protocol||'');"
                + "if(p.candidates.length>=16||r.length>512||k.length>16||v.length>16||/[^\\x20-\\x7e]/.test(r+k+v)){"
                + "p.overflow=1;window.p046Stop('inconclusive');return;}p.candidates.push({raw:r,type:k,protocol:v});"
                + "if(JSON.stringify(JSON.stringify({doc:window.p046Document,value:p})).length>15000){"
                + "p.candidates.pop();p.overflow=1;window.p046Stop('inconclusive');}};"
                + "c.onicecandidateerror=function(){if(active)p.errors=Math.min(16,p.errors+1);};"
                + "c.onicegatheringstatechange=function(){if(active&&c.iceGatheringState==='complete')window.p046Stop('complete');};"
                + "t=setTimeout(function(){if(active){p.deadline=1;window.p046Stop('inconclusive');}},12000);"
                + "c.createDataChannel('owned');c.createOffer().then(function(o){if(active)return c.setLocalDescription(o);})"
                + ".catch(function(){if(active){p.errors=Math.min(16,p.errors+1);window.p046Stop('inconclusive');}});"
                + "}catch(e){p.errors=1;window.p046Stop('unavailable');}return p;";
    }
    private static void bounds(JSONObject state) throws Exception {
        final JSONArray candidates = state.getJSONArray("candidates"); assertTrue(candidates.length() <= 16);
        assertTrue(state.toString().getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES);
    }
    private static void emit(String name, JSONObject state, int requests, int responses) throws Exception {
        bounds(state); Log.i(TAG, "case=" + name + " status=" + state.getString("status") + " candidates="
                + state.getJSONArray("candidates").length() + " errors=" + state.getInt("errors")
                + " deadline=" + state.getInt("deadline") + " closed=" + state.getInt("closed")
                + " stun_requests=" + requests + " stun_responses=" + responses);
    }
    private static Field field(Class<?> type, String name) {
        try { final Field f = type.getDeclaredField(name); f.setAccessible(true); return f; }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Pinned app-only test seam absent", failure); }
    }
    private static Object readField(Field field, Object owner) {
        try { return field.get(owner); } catch (IllegalAccessException failure) { throw new AssertionError(failure); }
    }
    private static void onMain(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private static void await(String reason, BooleanSupplier condition, long ms) {
        final long end = SystemClock.elapsedRealtime() + ms;
        do { if (condition.getAsBoolean()) return; SystemClock.sleep(50); } while (SystemClock.elapsedRealtime() < end);
        throw new AssertionError(reason + " timed out; unsupported observation, no retry/fallback");
    }
}
