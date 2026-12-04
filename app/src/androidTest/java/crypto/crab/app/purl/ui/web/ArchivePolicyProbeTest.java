package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslCertificate;
import android.net.http.SslError;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import okhttp3.Request;

/** Isolated P-032 capability measurements against synthetic documents. */
@RunWith(AndroidJUnit4.class)
public class ArchivePolicyProbeTest {
    private static final String TAG = "PurlArchivePolicy";
    private Context context;
    private ArchivePolicyFixture fixture;
    private boolean oldProtection;
    private AccessibilityServiceInfo previousAccessibility;
    private final List<File> owned = new ArrayList<>();

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldProtection = SharedPreferencesUtils.isAppProtectScreenContent(context);
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
        var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        previousAccessibility = automation.getServiceInfo();
        var info = automation.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
                | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        automation.setServiceInfo(info);
        fixture = new ArchivePolicyFixture();
        fixture.put("/embedded.svg", "image/svg+xml", Base64.decode(ArchiveResearchProvider.PIXEL, Base64.DEFAULT));
    }
    @After public void after() throws Exception {
        try { if (fixture != null) fixture.healthy(); }
        finally {
            try {
                if (fixture != null) fixture.close();
                for (File file : owned) Files.deleteIfExists(file.toPath());
                if (previousAccessibility != null) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                        .setServiceInfo(previousAccessibility);
            } finally {
                assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldProtection));
            }
        }
    }

    @Test public void embeddedImageWithNetworkBarriersAndWorkingObservers() throws Exception {
        String body = "<img width='160' height='160' src='" + fixture.url("/embedded.svg") + "'>"
                + "<img src='" + fixture.url("/missing.svg") + "'>"
                + "<link rel='stylesheet' href='" + fixture.url("/missing.css") + "'>"
                + "<iframe src='" + fixture.url("/missing-frame") + "'></iframe>";
        String html = html(body, "");
        File source = file(".html", html.getBytes(StandardCharsets.UTF_8));
        File archive;
        // Positive native WebView traffic, image rendering and real serialization.
        try (var probe = new Probe(false, false, false, false)) {
            probe.load(source);
            assertTrue("Native endpoint positive control", fixture.receipts().contains("GET /embedded.svg"));
            assertTrue("Source image visible", greenPixels() > 100);
            archive = probe.save();
            String mime = new String(Files.readAllBytes(archive.toPath()), StandardCharsets.UTF_8);
            assertTrue("Serialized image bytes exist", mime.contains("Content-Type: image/svg+xml"));
            String encoded = Base64.encodeToString(Files.readAllBytes(archive.toPath()), Base64.NO_WRAP);
            for (int offset = 0; offset < encoded.length(); offset += 2200)
                log("MIME", new JSONObject().put("offset", offset).put("data", encoded.substring(offset, Math.min(offset + 2200, encoded.length()))));
            log("NATIVE_CONTROL", new JSONObject().put("connections", fixture.connections.get())
                    .put("requests", new JSONArray(fixture.receipts())).put("archiveBytes", archive.length()));
        }
        SystemClock.sleep(500);
        // Adapter positive: native network blocking cannot prevent app-owned HTTP calls.
        int before = fixture.requests.size();
        try (var probe = new Probe(true, false, true, false)) {
            probe.load(file(".html", html.getBytes(StandardCharsets.UTF_8)));
            assertTrue("Adapter endpoint positive control", fixture.requests.size() > before);
            assertTrue("Adapter was used", probe.adapter.get() > 0);
            log("ADAPTER_CONTROL", new JSONObject().put("adapterCalls", probe.adapter.get())
                    .put("requestDelta", fixture.requests.size() - before));
        }
        for (String format : new String[]{"html", "mht"}) {
            SystemClock.sleep(500);
            int connections = fixture.connections.get(), requests = fixture.requests.size();
            byte[] bytes = "mht".equals(format) ? Files.readAllBytes(archive.toPath()) : html.getBytes(StandardCharsets.UTF_8);
            try (var probe = new Probe(true, true, true, false)) {
                probe.load(file("." + format, bytes));
                SystemClock.sleep(1000);
                int pixels = greenPixels();
                log("BARRIERS", new JSONObject().put("format", format).put("greenPixels", pixels)
                        .put("connectionDelta", fixture.connections.get() - connections)
                        .put("requestDelta", fixture.requests.size() - requests).put("denied", probe.denied.get())
                        .put("adapterCalls", probe.adapter.get()).put("callbacks", new JSONArray(probe.events)));
                assertEquals("No fixture connection with both barriers", connections, fixture.connections.get());
                assertEquals("No adapter call admitted", 0, probe.adapter.get());
                if ("mht".equals(format)) assertTrue("Embedded image survives barriers", pixels > 100);
                else assertEquals("Unsaved HTML image is not fetched", 0, pixels);
            }
        }
    }

    @Test public void navigationProvenanceAcrossRealInputMethods() throws Exception {
        String target = fixture.url("/target");
        String body = "<a class='row' href='" + target + "?value=SYNTHETIC'>ANCHOR</a>"
                + "<a class='row' href='" + target + "?value=SYNTHETIC'><img alt='IMAGE_LINK' width='40' height='40' src='data:image/svg+xml;base64," + ArchiveResearchProvider.PIXEL + "'></a>"
                + "<form method='get' action='" + target + "'><input type='hidden' name='value' value='SYNTHETIC'><button class='row'>GET_FORM</button></form>"
                + "<form method='post' action='" + target + "'><input type='hidden' name='value' value='SYNTHETIC'><button class='row'>POST_FORM</button></form>"
                + "<a class='row' target='_blank' href='" + target + "?value=SYNTHETIC'>BLANK_LINK</a>";
        byte[] html = html(body, "").getBytes(StandardCharsets.UTF_8);
        File archive;
        try (var probe = new Probe(true, true, true, true)) { probe.load(file(".html", html)); archive = probe.save(); }
        for (String format : new String[]{"html", "mht"}) {
            for (String action : new String[]{"tap-anchor", "tap-image", "tap-get", "tap-post", "tap-blank", "keyboard-anchor", "accessibility-anchor", "accessibility-get"}) {
                try (var probe = new Probe(true, true, true, true)) {
                    probe.load(file("." + format, "mht".equals(format) ? Files.readAllBytes(archive.toPath()) : html));
                    probe.events.clear();
                    boolean dispatched = true;
                    switch (action) {
                        case "tap-anchor": probe.tap(80, 28); break;
                        case "tap-image": probe.tap(20, 84); break;
                        case "tap-get": probe.tap(80, 140); break;
                        case "tap-post": probe.tap(80, 196); break;
                        case "tap-blank": probe.tap(80, 252); break;
                        case "keyboard-anchor":
                            probe.ui(() -> { probe.view.requestFocus(); probe.view.clearFocus(); probe.view.requestFocus(); });
                            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
                            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
                            break;
                        case "accessibility-anchor": dispatched = accessibilityClick("ANCHOR"); break;
                        case "accessibility-get": dispatched = accessibilityClick("GET_FORM"); break;
                    }
                    SystemClock.sleep(900);
                    log("ACTIVATION", new JSONObject().put("format", format).put("action", action)
                            .put("dispatched", dispatched).put("callbacks", new JSONArray(probe.events))
                            .put("node", probe.node()).put("href", probe.href()));
                    if (action.equals("tap-anchor")) assertTrue("Pointer anchor positive: " + format,
                            probe.events.stream().anyMatch(e -> e.startsWith("OVERRIDE ")));
                }
            }
        }
        assertEquals("No navigation forwarded to fixture", 0, fixture.requests.size());
    }

    @Test public void automaticNavigationAndStaleLastTappedNode() throws Exception {
        String target = fixture.url("/target");
        for (String mechanism : new String[]{"refresh", "frame"}) {
            String source = html("AUTO_FIXTURE" + (mechanism.equals("frame") ? "<iframe src='" + target + "'></iframe>" : ""),
                    mechanism.equals("refresh") ? "<meta http-equiv='refresh' content='1;url=" + target + "'>" : "");
            for (String format : new String[]{"html", "mht"}) {
                File archive;
                try (var p = new Probe(true, true, true, true)) { p.load(file(".html", source.getBytes(StandardCharsets.UTF_8))); archive = p.save(); }
                try (var p = new Probe(true, true, true, true)) {
                    p.load(file("." + format, format.equals("mht") ? Files.readAllBytes(archive.toPath()) : source.getBytes(StandardCharsets.UTF_8)));
                    SystemClock.sleep(1800);
                    log("AUTOMATIC", new JSONObject().put("format", format).put("mechanism", mechanism)
                            .put("callbacks", new JSONArray(p.events)).put("node", p.node()).put("href", p.href()));
                }
            }
        }
        // Same destination intentionally: equality against a stale anchor cannot disambiguate a form.
        String body = "<a class='row' href='" + target + "?value=SYNTHETIC'>ANCHOR</a>"
                + "<form method='get' action='" + target + "'><input type='hidden' name='value' value='SYNTHETIC'><button class='row'>GET_FORM</button></form>";
        try (var p = new Probe(true, true, true, true)) {
            p.load(file(".html", html(body, "").getBytes(StandardCharsets.UTF_8)));
            p.tap(80, 28); SystemClock.sleep(300);
            assertTrue("Anchor selected before stale-node trial", p.events.stream().anyMatch(e -> e.startsWith("OVERRIDE ")));
            String prior = p.href();
            p.events.clear();
            boolean dispatched = accessibilityClick("GET_FORM");
            SystemClock.sleep(700);
            log("STALE_NODE", new JSONObject().put("dispatched", dispatched).put("priorHref", prior)
                    .put("node", p.node()).put("href", p.href()).put("callbacks", new JSONArray(p.events)));
        }
        assertEquals("No automatic/form navigation forwarded", 0, fixture.requests.size());
    }

    private final class Probe implements AutoCloseable {
        final ActivityScenario<MainActivity> scenario;
        final AtomicInteger adapter = new AtomicInteger(), denied = new AtomicInteger();
        final List<String> events = new CopyOnWriteArrayList<>();
        final AtomicReference<Throwable> error = new AtomicReference<>();
        final CountDownLatch finished = new CountDownLatch(1);
        WebView view;
        Probe(boolean blockNative, boolean deny, boolean useAdapter, boolean navigation) {
            scenario = ActivityScenario.launch(new Intent(context, MainActivity.class));
            ui(() -> {
                view = new WebView(readActivity());
                var s = view.getSettings();
                s.setJavaScriptEnabled(false); s.setLoadsImagesAutomatically(true); s.setDomStorageEnabled(false);
                s.setSafeBrowsingEnabled(false); // Synthetic fixture only; no production preference change.
                s.setBlockNetworkLoads(blockNative); s.setAllowFileAccess(true); s.setAllowContentAccess(false);
                s.setAllowFileAccessFromFileURLs(false); s.setAllowUniversalAccessFromFileURLs(false);
                view.setWebViewClient(new WebViewClient() {
                    @Override public void onPageFinished(WebView v, String url) { finished.countDown(); }
                    @Override public void onReceivedSslError(WebView v, SslErrorHandler handler, SslError ssl) {
                        var state = SslCertificate.saveState(ssl.getCertificate());
                        if (fixture.owns(ssl.getUrl()) && state != null && Arrays.equals(fixture.certificate, state.getByteArray("x509-certificate"))) handler.proceed();
                        else handler.cancel();
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        events.add("OVERRIDE " + describe(r) + " node=" + nodeOnMain());
                        if (navigation) {
                            v.requestFocusNodeHref(new Handler(Looper.getMainLooper(), message -> {
                                events.add("HREF " + message.getData().getString("url") + " title=" + message.getData().getString("title"));
                                return true;
                            }).obtainMessage());
                        }
                        return true; // Observe, never forward a document navigation.
                    }
                    @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                        if (!"https".equals(r.getUrl().getScheme()) && !"http".equals(r.getUrl().getScheme())) return null;
                        events.add("INTERCEPT " + describe(r));
                        if (deny) { denied.incrementAndGet(); return empty(); }
                        if (!fixture.owns(r.getUrl().toString())) { error.compareAndSet(null, new AssertionError("Nonfixture URL")); return empty(); }
                        if (!useAdapter) return null;
                        adapter.incrementAndGet();
                        try (var response = fixture.client.newCall(new Request.Builder().url(r.getUrl().toString()).build()).execute()) {
                            byte[] bytes = response.body().bytes();
                            if (bytes.length > 256 * 1024) throw new AssertionError("Fixture response too large");
                            String type = response.header("Content-Type", "text/plain").split(";")[0];
                            return new WebResourceResponse(type, "UTF-8", new ByteArrayInputStream(bytes));
                        } catch (Throwable failure) { error.compareAndSet(null, failure); return empty(); }
                    }
                });
                readActivity().setContentView(view);
                var provider = WebView.getCurrentWebViewPackage();
                Log.i(TAG, "PROVIDER " + (provider == null ? "unknown" : provider.packageName + " " + provider.versionName));
            });
        }
        // Only used inside an already bounded main-thread ActivityScenario callback.
        MainActivity current;
        MainActivity readActivity() { return current; }
        void ui(Runnable action) { BoundedActivityAction.onActivity(scenario, a -> { current = a; try { action.run(); } finally { current = null; } }); }
        void load(File file) throws Exception {
            ui(() -> view.loadUrl(Uri.fromFile(file).toString()));
            assertTrue("Fixture load completed", finished.await(12, TimeUnit.SECONDS));
            AtomicReference<String> title = new AtomicReference<>();
            ui(() -> title.set(view.getTitle()));
            assertEquals("Fixture document rendered", "p032-probe", title.get());
            CountDownLatch painted = new CountDownLatch(1);
            ui(() -> view.postVisualStateCallback(32, new WebView.VisualStateCallback() {
                @Override public void onComplete(long id) { painted.countDown(); }
            }));
            assertTrue("Fixture painted", painted.await(5, TimeUnit.SECONDS));
            SystemClock.sleep(300);
        }
        File save() throws Exception {
            File target = file(".mht", new byte[0]);
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> path = new AtomicReference<>();
            ui(() -> view.saveWebArchive(target.getAbsolutePath(), false, saved -> { path.set(saved); done.countDown(); }));
            assertTrue("Archive save callback", done.await(10, TimeUnit.SECONDS));
            assertEquals(target.getAbsolutePath(), path.get());
            assertTrue(target.length() > 0 && target.length() < 256 * 1024);
            return target;
        }
        String nodeOnMain() { var h = view.getHitTestResult(); return h.getType() + ":" + h.getExtra(); }
        String node() { AtomicReference<String> value = new AtomicReference<>(); ui(() -> value.set(nodeOnMain())); return value.get(); }
        String href() throws Exception {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> value = new AtomicReference<>();
            ui(() -> view.requestFocusNodeHref(new Handler(Looper.getMainLooper(), m -> {
                value.set(m.getData().getString("url") + "|" + m.getData().getString("title")); done.countDown(); return true;
            }).obtainMessage()));
            assertTrue("Href response", done.await(3, TimeUnit.SECONDS)); return value.get();
        }
        void tap(int cssX, int cssY) {
            float[] point = new float[2];
            ui(() -> { int[] location = new int[2]; view.getLocationOnScreen(location);
                float scale = view.getResources().getDisplayMetrics().density;
                point[0] = location[0] + cssX * scale; point[1] = location[1] + cssY * scale;
                assertTrue("Tap in visible viewport", cssY * scale < view.getHeight()); });
            long now = SystemClock.uptimeMillis();
            for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                var event = MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, point[0], point[1], 0);
                event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                try { InstrumentationRegistry.getInstrumentation().sendPointerSync(event); } finally { event.recycle(); }
                if (action == MotionEvent.ACTION_DOWN) SystemClock.sleep(60);
            }
        }
        @Override public void close() {
            try { ui(() -> { view.stopLoading(); ((ViewGroup) view.getParent()).removeView(view); view.destroy(); }); }
            finally { scenario.close(); }
            if (error.get() != null) throw new AssertionError("Probe HTTP adapter", error.get());
            fixture.healthy();
        }
    }
    private static String describe(WebResourceRequest r) {
        return r.getMethod() + " " + r.getUrl() + " main=" + r.isForMainFrame() + " gesture=" + r.hasGesture() + " redirect=" + r.isRedirect();
    }
    private static WebResourceResponse empty() { return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0])); }
    private File file(String suffix, byte[] bytes) throws Exception {
        File f = File.createTempFile("p032-", suffix, context.getCacheDir()); owned.add(f); Files.write(f.toPath(), bytes); return f;
    }
    private static String html(String body, String head) {
        return "<!doctype html><html><head><title>p032-probe</title><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<link rel='icon' href='data:,'>" + head
                + "<style>body{margin:0;background:white}form{margin:0}.row{box-sizing:border-box;display:block;width:300px;height:56px;margin:0;padding:0;font-size:18px;line-height:56px}</style>"
                + "</head><body>" + body + "</body></html>";
    }
    private static boolean accessibilityClick(String text) {
        long deadline = SystemClock.elapsedRealtime() + 3000;
        StringBuilder lastTree = new StringBuilder();
        while (SystemClock.elapsedRealtime() < deadline) {
            AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            lastTree.setLength(0);
            if (root != null) {
                try { if (clickNode(root, text, 0, new int[]{0}, lastTree)) return true; }
                finally { root.recycle(); }
            }
            SystemClock.sleep(100);
        }
        Log.i(TAG, "ACCESSIBILITY_UNAVAILABLE " + text + " tree=" + lastTree);
        return false;
    }
    private static boolean clickNode(AccessibilityNodeInfo node, String text, int depth,
                                     int[] visited, StringBuilder tree) {
        if (depth > 20 || ++visited[0] > 150) return false;
        String label = String.valueOf(node.getText());
        if (tree.length() < 2500) tree.append('[').append(node.getClassName()).append(':')
                .append(label).append(':').append(node.getContentDescription()).append(':')
                .append(node.isClickable()).append(']');
        if ((text.equals(label) || text.contentEquals(String.valueOf(node.getContentDescription())))
                && node.isClickable() && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            try { if (clickNode(child, text, depth + 1, visited, tree)) return true; }
            finally { child.recycle(); }
        }
        return false;
    }
    private static int greenPixels() {
        Bitmap image = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(image); int count = 0;
        try { for (int y = 0; y < image.getHeight(); y += 4) for (int x = 0; x < image.getWidth(); x += 4) {
            int c = image.getPixel(x, y);
            if (Math.abs(Color.red(c) - 17) < 8 && Math.abs(Color.green(c) - 203) < 8 && Math.abs(Color.blue(c) - 119) < 8) count++;
        }} finally { image.recycle(); }
        return count;
    }
    private static void log(String event, JSONObject data) { Log.i(TAG, event + " " + data); }
}
