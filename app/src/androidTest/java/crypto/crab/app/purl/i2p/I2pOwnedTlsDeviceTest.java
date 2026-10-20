package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;

/** Opt-in controlled TLS through the actual ordinary router/client/broker/renderer.
 * The dedicated debug profile adds a fixture CA, preserving chain/hostname validation.
 * The host endpoint and all payloads are owned synthetic fixtures, not alternate app backends.
 */
@IsolatedTorProbe
public final class I2pOwnedTlsDeviceTest {
    private record Endpoint(String name, String b32, String destination) { }
    @Test public void validAndRejectedTlsUseActualI2pAdapterAndNativeEngine() throws Exception { exercise(); }
    private static void exercise() throws Exception {
        Assume.assumeTrue("Explicit owned I2P TLS profile required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pOwnedTls")));
        assertTrue("The verification APK explicitly admits the intended TLS port", I2pBrowsingCapabilities.supportsPort(443));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        final var endpoints = new ArrayList<Endpoint>();
        try (final var input = instrumentation.getContext().getAssets().open("owned-i2p-destinations.tsv")) {
            final var bytes = crypto.crab.app.purl.DeviceTestInput.readBounded(input,32768); assertTrue(bytes.length <= 32768);
            for (final var line : new String(bytes, StandardCharsets.US_ASCII).split("\n")) {
                final var fields = line.split("\t", -1); assertEquals(3, fields.length);
                assertEquals(fields[1], crypto.crab.app.purl.ui.web.I2pRoutePolicy.validateMapping(fields[0], fields[2]));
                endpoints.add(new Endpoint(fields[0], fields[1], fields[2]));
            }
        }
        assertEquals(List.of("purl-good.i2p", "purl-wrong-host.i2p", "purl-untrusted.i2p"), endpoints.stream().map(Endpoint::name).toList());
        final var oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final var oldTor = SharedPreferencesUtils.isAppUseTor(context);
        SharedPreferencesUtils.setAppUseJavascript(context, true); SharedPreferencesUtils.setAppUseTor(context, true);
        final var originalNames = new ArrayList<I2pNamingCodec.Entry>();
        final var writtenNames = new ArrayList<I2pNamingCodec.Entry>();
        boolean committed = false;
        try {
            try (final var store = AndroidI2pNamingFiles.open(context)) {
                final var current = store.refresh();
                assertTrue(current.status == I2pNamingStore.Status.NEVER_INITIALIZED || current.status == I2pNamingStore.Status.PRESENT);
                final var entries = new ArrayList<I2pNamingCodec.Entry>();
                if (current.snapshot != null) entries.addAll(current.snapshot.entries);
                originalNames.addAll(entries);
                for (final var endpoint : endpoints) {
                    final var existing = entries.stream().filter(e -> e.name.equals(endpoint.name)).findFirst();
                    if (existing.isPresent()) assertEquals("Existing mapping is never replaced", endpoint.destination, existing.get().destination);
                    else entries.add(new I2pNamingCodec.Entry(endpoint.name, endpoint.destination, "Explicit owned pURL TLS functional fixture"));
                }
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(store.prepare(current, entries)).status);
                writtenNames.addAll(entries); committed = true;
            }
            final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
            final byte[] previous = Files.isRegularFile(root.resolve("router.keys.dat")) ? Files.readAllBytes(root.resolve("router.keys.dat")) : null;
            final String namedUrl = "https://" + endpoints.get(0).name + "/";
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, namedUrl));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario, activity -> activity.getWindow().addFlags(
                        android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                I2pBrowsingDeviceTest.chooseScripts(scenario, true);
                I2pBrowsingDeviceTest.await(scenario, activity -> I2pController.get().startRefusal(activity,
                        I2pVisitDestination.parse(namedUrl)) == I2pController.StartRefusal.NONE, 15000, "Real foreground/unmetered admission");
                I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
                I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
                phase("actual_router_and_native_route_ready");
                final var failedCall = new AtomicReference<java.io.IOException>();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    final var route = activity.i2pRendererRoute(view);
                    try {
                        final var client = I2pController.RendererRoute.class.getDeclaredField("client");
                        client.setAccessible(true);
                        client.set(route, route.client().newBuilder().eventListener(new okhttp3.EventListener() {
                            @Override public void callFailed(okhttp3.Call call, java.io.IOException failure) {
                                failedCall.compareAndSet(null, failure);
                            }
                        }).build());
                    } catch (ReflectiveOperationException | java.io.IOException failure) { throw new AssertionError(failure); }
                    assertEquals("Prepare never loads a page", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                    assertTrue(activity.findViewById(R.id.i2p_visit_load).performClick());
                });
                I2pBrowsingDeviceTest.await(scenario, activity -> {
                    final var page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                    if (page.startsWith(activity.getString(R.string.viewer_page_failed)))
                        throw new AssertionError("Owned named HTTPS page failed", failedCall.get());
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    return page.equals(activity.getString(R.string.viewer_page_loaded)) && "pURL owned I2P TLS".equals(view.getTitle());
                }, 120000, "Valid named HTTPS through the production adapter");
                phase("adapter_named_https_verified");
                final String b32 = "https://" + endpoints.get(0).b32;
                fetch(scenario, b32 + "/", null, true, "pURL owned I2P TLS");
                phase("adapter_b32_https_verified");
                fetch(scenario, "https://" + endpoints.get(0).name + "/echo", "pURL-owned-☃+%", true, "pURL-owned-☃+%");
                phase("actual_utf8_post_body_verified");
                final var adapter = new AtomicInteger();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    try {
                        final var field = WebActivity.class.getDeclaredField("admittedRequestObserverForTests"); field.setAccessible(true);
                        field.set(activity, (java.util.function.Consumer<Object>) ignored -> adapter.incrementAndGet());
                    } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                });
                socket(scenario, "wss://" + endpoints.get(0).name + "/ws", true);
                socket(scenario, "wss://" + endpoints.get(0).b32 + "/ws", true);
                phase("native_named_and_b32_tls_verified");
                for (int i = 1; i < endpoints.size(); i++) socket(scenario, "wss://" + endpoints.get(i).b32 + "/ws", false);
                assertEquals("Native TLS paths do not use the HTTP adapter", 0, adapter.get());
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    assertTrue("TLS refusals retain the exact healthy route", activity.i2pRendererRoute(view).isCurrent());
                    assertNotNull(I2pBrowsingDeviceTest.field(activity, "admittedRequestObserverForTests"));
                });
                phase("native_wrong_host_and_untrusted_root_refused");
                for (int i = 1; i < endpoints.size(); i++) fetch(scenario, "https://" + endpoints.get(i).b32 + "/", null, false, "");
                phase("adapter_wrong_host_and_untrusted_root_refused");
                scriptsOffWithoutReplay(scenario);
                navigate(scenario, "https://" + endpoints.get(0).name + "/form");
                nativeForms(scenario, "https://" + endpoints.get(0).name);
                final var identity = Files.readAllBytes(root.resolve("router.keys.dat"));
                if (previous != null) assertTrue("Existing authoritative identity is preserved", java.util.Arrays.equals(previous, identity));
                I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario);
                assertTrue("Stop preserves authoritative identity", java.util.Arrays.equals(identity, Files.readAllBytes(root.resolve("router.keys.dat"))));
                phase("original_worker_native_and_writer_retired");
            }
        } finally {
            try {
                if (committed) {
                    awaitRetirement();
                    try (final var store = AndroidI2pNamingFiles.open(context)) {
                        final var current = store.refresh();
                        assertEquals(I2pNamingStore.Status.PRESENT, current.status);
                        assertEquals("Only the exact fixture transaction may be cleaned up", entries(writtenNames), entries(current.snapshot.entries));
                        assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                                store.commitAccepted(store.prepare(current, originalNames)).status);
                    }
                }
            } finally {
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs); SharedPreferencesUtils.setAppUseTor(context, oldTor);
            }
        }
    }
    private static void scriptsOffWithoutReplay(ActivityScenario<I2pVisitActivity> scenario) {
        final var counter = new AtomicReference<String>();
        final var original = new AtomicReference<I2pController.Preparation>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            counter.set(((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
            original.set(I2pBrowsingDeviceTest.preparation(activity));
            assertTrue(activity.findViewById(R.id.tor_javascript_choice).performClick());
        });
        I2pBrowsingDeviceTest.await(scenario, activity -> I2pBrowsingDeviceTest.field(activity, "torJavaScriptDialog") != null,
                5000, "Actual I2P script-choice dialog");
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var dialog = (androidx.appcompat.app.AlertDialog) I2pBrowsingDeviceTest.field(activity, "torJavaScriptDialog");
            assertEquals(activity.getString(R.string.i2p_javascript_warning),
                    ((TextView) dialog.findViewById(android.R.id.message)).getText().toString());
            assertTrue(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick());
        });
        I2pBrowsingDeviceTest.await(scenario, activity -> {
            assertSame(original.get(), I2pBrowsingDeviceTest.preparation(activity));
            assertTrue("Viewer choice preserves the global preference", SharedPreferencesUtils.isAppUseJavascript(activity));
            assertEquals("Script choice never replays a request", counter.get(),
                    ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
            final WebView view = activity.findViewById(R.id.activity_web_view);
            return view != null && !view.getSettings().getJavaScriptEnabled()
                    && activity.i2pRendererRoute(view) != null && activity.i2pRendererRoute(view).isCurrent();
        }, 15000, "Same generation ready with scripts off and no replay");
    }
    private static void nativeForms(ActivityScenario<I2pVisitActivity> scenario, String origin) throws Exception {
        final var posts = new AtomicInteger();
        final var adapterPosts = new AtomicInteger();
        BoundedActivityAction.onActivity(scenario, activity -> {
            try {
                final var observer = WebActivity.class.getDeclaredField("admittedRequestObserverForTests"); observer.setAccessible(true);
                observer.set(activity, (java.util.function.Consumer<Object>) request -> {
                    if ("POST".equals(I2pBrowsingDeviceTest.field(request, "method"))) posts.incrementAndGet();
                });
                final var route = activity.i2pRendererRoute(activity.findViewById(R.id.activity_web_view));
                assertTrue(route.isCurrent());
                final var client = I2pController.RendererRoute.class.getDeclaredField("client"); client.setAccessible(true);
                client.set(route, route.client().newBuilder().addInterceptor(chain -> {
                    if ("POST".equals(chain.request().method())) adapterPosts.incrementAndGet();
                    return chain.proceed(chain.request());
                }).build());
            } catch (ReflectiveOperationException | java.io.IOException failure) { throw new AssertionError(failure); }
        });
        for (int attempt = 0; attempt < 2; attempt++) {
            if (attempt == 1) {
                navigate(scenario, origin + "/form");
                consent(scenario, false);
            }
            final int before = posts.get();
            tapNativeForm(scenario);
            I2pBrowsingDeviceTest.await(scenario, activity -> {
                assertFalse((Boolean) I2pBrowsingDeviceTest.field(activity, "nativeFormsConsent"));
                final var state = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                return posts.get() > before && state.startsWith(activity.getString(R.string.viewer_page_failed));
            }, 15000, "Unconsented actual POST is visibly refused");
            assertEquals(0, adapterPosts.get());
        }
        phase("native_form_default_and_declined_refused");
        navigate(scenario, origin + "/form"); consent(scenario, true);
        I2pBrowsingDeviceTest.await(scenario, activity -> activity.getString(R.string.native_forms_enabled).contentEquals(
                ((TextView) activity.findViewById(R.id.native_forms_status)).getText()), 15000, "Localized native-form consent readiness");
        tapNativeForm(scenario);
        I2pBrowsingDeviceTest.await(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            assertFalse(view.getSettings().getJavaScriptEnabled());
            assertTrue(activity.i2pRendererRoute(view).isCurrent());
            return (origin + "/echo").equals(view.getUrl()) && "pURL owned I2P echo".equals(view.getTitle());
        }, 120000, "Original native POST reaches the owned echo");
        assertEquals("Native forwarding never reconstructs an adapter POST", 0, adapterPosts.get());
        phase("native_form_consented_echo_verified");
        navigate(scenario, origin + "/redirect", origin + "/final");
        assertEquals(0, adapterPosts.get());
        phase("intercepted_get_redirect_final_address_verified");
    }
    static void consent(ActivityScenario<I2pVisitActivity> scenario, boolean accept) {
        androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.native_forms_enable))
                .perform(androidx.test.espresso.action.ViewActions.scrollTo(), androidx.test.espresso.action.ViewActions.click());
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var dialog = (androidx.appcompat.app.AlertDialog) I2pBrowsingDeviceTest.field(activity, "nativeFormsDialog");
            assertNotNull(dialog); assertEquals(activity.getString(R.string.native_forms_warning),
                    ((TextView) dialog.findViewById(android.R.id.message)).getText().toString());
            assertTrue(dialog.getButton(-1).isShown()); assertTrue(dialog.getButton(-2).isShown());
            assertTrue(dialog.getButton(accept ? -1 : -2).performClick());
        });
    }
    static void navigate(ActivityScenario<I2pVisitActivity> scenario, String url) { navigate(scenario, url, url); }
    private static void navigate(ActivityScenario<I2pVisitActivity> scenario, String url, String finalUrl) {
        final var previous = new AtomicReference<Object>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var page = I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity, "renderer"), "page");
            synchronized (page) { previous.set(I2pBrowsingDeviceTest.field(page, "token")); }
            ((WebView) activity.findViewById(R.id.activity_web_view)).loadUrl(url);
        });
        I2pBrowsingDeviceTest.await(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            final var page = I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity, "renderer"), "page");
            synchronized (page) {
                final var token = I2pBrowsingDeviceTest.field(page, "token");
                if (token != null && token != previous.get() && finalUrl.equals(I2pBrowsingDeviceTest.field(page, "address"))
                        && "FAILED".equals(I2pBrowsingDeviceTest.field(page, "outcome").toString()))
                    fail("Explicit owned navigation failed: " + ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText()
                            + "; " + ((TextView) activity.findViewById(R.id.status)).getText());
                if (token == null || token == previous.get() || !finalUrl.equals(I2pBrowsingDeviceTest.field(page, "address"))
                        || !Boolean.TRUE.equals(I2pBrowsingDeviceTest.field(page, "responseObserved"))
                        || !Boolean.TRUE.equals(I2pBrowsingDeviceTest.field(page, "finishObserved"))
                        || !"LOADED".equals(I2pBrowsingDeviceTest.field(page, "outcome").toString())) return false;
            }
            return finalUrl.equals(view.getUrl()) && (finalUrl.endsWith("/final") ? "pURL owned I2P final" : "pURL owned I2P TLS").equals(view.getTitle())
                    && activity.getString(R.string.viewer_page_loaded).contentEquals(
                            ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText());
        }, 120000, "Explicit owned navigation completion");
    }
    static void tapNativeForm(ActivityScenario<I2pVisitActivity> scenario) throws Exception {
        final var painted = new java.util.concurrent.CountDownLatch(1);
        final var point = new float[2];
        final var target = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            assertFalse(view.getSettings().getJavaScriptEnabled());
            view.postVisualStateCallback(46, new WebView.VisualStateCallback() {
                @Override public void onComplete(long id) { painted.countDown(); }
            });
        });
        assertTrue("Actual native form paint", painted.await(5, java.util.concurrent.TimeUnit.SECONDS));
        final var settled = new java.util.concurrent.CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            final int height = Math.round(220 * view.getScale());
            view.requestRectangleOnScreen(new android.graphics.Rect(0, 0, view.getWidth(), height), true);
            view.postOnAnimation(() -> view.postOnAnimation(settled::countDown));
        });
        assertTrue("Form layout settles before selecting an input point", settled.await(5, java.util.concurrent.TimeUnit.SECONDS));
        I2pBrowsingDeviceTest.await(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            if (!activity.hasWindowFocus()) return false; // Wait for focus; never inject into another window.
            final int height = Math.round(220 * view.getScale());
            final var origin = new int[2]; view.getLocationOnScreen(origin);
            final var visible = new android.graphics.Rect();
            if (!view.getGlobalVisibleRect(visible) || !visible.intersect(origin[0], origin[1], origin[0] + view.getWidth(), origin[1] + height)) return false;
            final var frame = new android.graphics.Rect(); view.getWindowVisibleDisplayFrame(frame);
            if (!visible.intersect(frame)) return false;
            final var root = activity.getWindow().getDecorView(); final var rootOrigin = new int[2]; root.getLocationOnScreen(rootOrigin);
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(root); assertNotNull(insets);
            final var bars = insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            if (!visible.intersect(rootOrigin[0] + bars.left, rootOrigin[1] + bars.top,
                    rootOrigin[0] + root.getWidth() - bars.right, rootOrigin[1] + root.getHeight() - bars.bottom)) return false;
            point[0] = visible.exactCenterX(); point[1] = visible.exactCenterY();
            target.set("point=" + point[0] + "," + point[1] + " visible=" + visible + " frame=" + frame
                    + " viewOrigin=" + origin[0] + "," + origin[1] + " root=" + root.getWidth() + "x" + root.getHeight());
            return true;
        }, 5000, "Visible native form target");
        final long at = android.os.SystemClock.uptimeMillis();
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            final var event = android.view.MotionEvent.obtain(at, android.os.SystemClock.uptimeMillis(), action, point[0], point[1], 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { InstrumentationRegistry.getInstrumentation().sendPointerSync(event); }
            catch (IllegalArgumentException failed) { throw new AssertionError("Targeted native form input refused: " + target.get(), failed); }
            finally { event.recycle(); }
            if (action == android.view.MotionEvent.ACTION_DOWN) android.os.SystemClock.sleep(60);
        }
    }
    private static java.util.Map<String, List<String>> entries(List<I2pNamingCodec.Entry> entries) {
        final var result = new java.util.TreeMap<String, List<String>>();
        for (final var entry : entries) result.put(entry.name, List.of(entry.destination, entry.provenance));
        return result;
    }
    private static void awaitRetirement() throws Exception {
        final long deadline = android.os.SystemClock.elapsedRealtime() + 30000;
        do {
            final var read = new java.util.concurrent.FutureTask<Boolean>(() -> {
                final var active = (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active");
                if (active == null) return true;
                final var state = active.owner.snapshot();
                assertNotEquals("Uncertain retirement preserves all naming data", I2pGenerationOwner.Retirement.BLOCKED, state.retirement);
                return state.retirement == I2pGenerationOwner.Retirement.COMPLETE;
            });
            new android.os.Handler(android.os.Looper.getMainLooper()).post(read);
            try { if (read.get(2, java.util.concurrent.TimeUnit.SECONDS)) return; }
            finally { read.cancel(false); }
            android.os.SystemClock.sleep(50);
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
        fail("Fixture cleanup requires original worker/native/writer retirement");
    }
    private static void fetch(ActivityScenario<I2pVisitActivity> scenario, String url, String body, boolean success, String expected) {
        final var options = body == null ? "{}" : "{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:" + org.json.JSONObject.quote(body) + "}";
        execute(scenario, "fetch(" + org.json.JSONObject.quote(url) + "," + options + ")"
                + ".then(r=>r.text()).then(t=>attempt.result=t.includes(" + org.json.JSONObject.quote(expected) + ")?'accepted':'wrong_body')"
                + ".catch(()=>attempt.result='refused');");
        assertEquals(success ? "\"accepted\"" : "\"refused\"", result(scenario));
    }
    private static void socket(ActivityScenario<I2pVisitActivity> scenario, String url, boolean success) {
        execute(scenario, "const socket=new WebSocket(" + org.json.JSONObject.quote(url) + ");"
                + "socket.onopen=function(){attempt.result='accepted';socket.close();};"
                + "socket.onerror=function(){if(attempt.result!=='accepted')attempt.result='refused';};"
                + "socket.onclose=function(){if(attempt.result==='pending')attempt.result='refused';};");
        assertEquals(success ? "\"accepted\"" : "\"refused\"", result(scenario));
    }
    private static void execute(ActivityScenario<I2pVisitActivity> scenario, String script) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            assertTrue("Actual current renderer and script consent required", view.getSettings().getJavaScriptEnabled() && activity.i2pRendererRoute(view).isCurrent());
            view.evaluateJavascript("(function(){const attempt={result:'pending'};window.__purlOwnedAttempt=attempt;"
                    + script + "})();", ignored -> { });
        });
    }
    private static String result(ActivityScenario<I2pVisitActivity> scenario) {
        final var observed = new AtomicReference<String>();
        I2pBrowsingDeviceTest.await(scenario, activity -> {
            ((WebView) activity.findViewById(R.id.activity_web_view)).evaluateJavascript(
                    "window.__purlOwnedAttempt&&window.__purlOwnedAttempt.result", observed::set);
            return observed.get() != null && !observed.get().equals("null") && !observed.get().equals("\"pending\"");
        }, 120000, "Owned TLS/browser completion");
        return observed.get();
    }
    private static void phase(String name) {
        final var result = new Bundle(); result.putString("purl_i2p_functional_stage", name);
        InstrumentationRegistry.getInstrumentation().sendStatus(2, result);
    }
}
