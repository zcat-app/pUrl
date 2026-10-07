package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;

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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.MainActivity;

/** P-033 test-only action identity probe; never authorizes production archive navigation. */
@RunWith(AndroidJUnit4.class)
public class ArchiveAccessibleActivationTest {
    private static final String TAG = "PurlArchiveA11y";
    private final List<File> files = new ArrayList<>();
    private Context context;
    private UiAutomation automation;
    private AccessibilityServiceInfo oldInfo;

    @Before public void before() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        oldInfo = automation.getServiceInfo();
        var info = automation.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
                | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        automation.setServiceInfo(info);
    }
    @After public void after() throws Exception {
        try { for (File file : files) Files.deleteIfExists(file.toPath()); }
        finally { if (oldInfo != null) automation.setServiceInfo(oldInfo); }
    }

    @Test public void freshHtmlActions() throws Exception { measure(false); }
    @Test public void freshMhtActions() throws Exception { measure(true); }

    private void measure(boolean archive) throws Exception {
        String token = UUID.randomUUID().toString().replace("-", "");
        String marker = "DOCUMENT_" + token;
        String anchor = "ANCHOR_" + token, form = "FORM_" + token, check = "CHECK_" + token;
        String target = "https://archive-probe.invalid/" + token;
        String html = "<!doctype html><html><head><title>" + marker + "</title>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;font-size:16px}a,button,label{display:block;height:70px}</style>"
                + "</head><body><p>" + marker + "</p><a href='" + target + "?value=SYNTHETIC'>" + anchor + "</a>"
                + "<label><input type='checkbox' aria-label='" + check + "'>" + check + "</label>"
                + "<form action='" + target + "' method='get'><input type='hidden' name='value' value='SYNTHETIC'>"
                + "<button>" + form + "</button></form></body></html>";
        File source = file(".html", html.getBytes(StandardCharsets.UTF_8));
        if (archive) {
            try (var producer = new Host()) { producer.load(source, marker); source = producer.save(); }
            byte[] bytes = Files.readAllBytes(source.toPath());
            String encoded = Base64.encodeToString(bytes, Base64.NO_WRAP);
            for (int i = 0; i < encoded.length(); i += 2000)
                log("MIME", new JSONObject().put("offset", i).put("data", encoded.substring(i, Math.min(i + 2000, encoded.length()))));
        }
        try (var host = new Host()) {
            host.load(source, marker);
            // Native control shares the exact current Activity/window but has an independent effect.
            AccessibilityNodeInfo nativeNode = awaitNode(host.nativeLabel, false);
            assertNotNull("Current native button available", nativeNode);
            try { assertTrue("Native action accepted", nativeNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)); }
            finally { nativeNode.recycle(); }
            long deadline = SystemClock.elapsedRealtime() + 3000;
            while (host.nativeClicks.get() == 0 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            assertEquals("Native click actually delivered", 1, host.nativeClicks.get());
            AccessibilityNodeInfo document = awaitNode(marker, false);
            assertNotNull("Unique current document accessible", document); document.recycle();
            for (String label : new String[]{check, anchor, form}) {
                host.events.clear();
                AccessibilityNodeInfo node = awaitNode(label, true);
                JSONObject record = new JSONObject().put("format", archive ? "mht" : "html")
                        .put("control", label.split("_", 2)[0]).put("nativeClicks", host.nativeClicks.get())
                        .put("cacheApi", Build.VERSION.SDK_INT >= 34).put("available", node != null);
                if (node != null) {
                    try {
                        record.put("before", describe(node));
                        record.put("accepted", node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                    } finally { node.recycle(); }
                    // Observation window, not authorization or an automatic request decision.
                    SystemClock.sleep(1000);
                    AccessibilityNodeInfo after = awaitNode(label, true);
                    if (after != null) { try { record.put("after", describe(after)); } finally { after.recycle(); } }
                }
                record.put("callbacks", new JSONArray(host.events));
                log("ACTION", record);
            }
        }
    }

    private final class Host implements AutoCloseable {
        final ActivityScenario<MainActivity> scenario;
        final String nativeLabel = "NATIVE_" + UUID.randomUUID();
        final AtomicInteger nativeClicks = new AtomicInteger();
        final List<String> events = new CopyOnWriteArrayList<>();
        final CountDownLatch loaded = new CountDownLatch(1);
        WebView web;
        Host() {
            scenario = ActivityScenario.launch(new Intent(context, MainActivity.class));
            BoundedActivityAction.onActivity(scenario, activity -> {
                var layout = new LinearLayout(activity); layout.setOrientation(LinearLayout.VERTICAL);
                var button = new Button(activity); button.setText(nativeLabel);
                // Theme text transformations must not change this control's lookup identity.
                button.setContentDescription(nativeLabel);
                button.setOnClickListener(v -> nativeClicks.incrementAndGet());
                layout.addView(button, new LinearLayout.LayoutParams(-1, -2));
                web = new WebView(activity);
                web.getSettings().setJavaScriptEnabled(false);
                web.getSettings().setBlockNetworkLoads(true);
                web.getSettings().setAllowFileAccess(true);
                web.getSettings().setAllowContentAccess(false);
                web.getSettings().setSafeBrowsingEnabled(false); // Synthetic local test only.
                web.setWebViewClient(new WebViewClient() {
                    @Override public void onPageFinished(WebView view, String url) { loaded.countDown(); }
                    @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        var hit = view.getHitTestResult();
                        events.add("OVERRIDE " + request.getMethod() + " " + request.getUrl()
                                + " main=" + request.isForMainFrame() + " gesture=" + request.hasGesture()
                                + " node=" + hit.getType() + ":" + hit.getExtra());
                        return true;
                    }
                    @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        String scheme = request.getUrl().getScheme();
                        if (!"http".equals(scheme) && !"https".equals(scheme)) return null;
                        events.add("INTERCEPT " + request.getMethod() + " " + request.getUrl());
                        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                    }
                });
                layout.addView(web, new LinearLayout.LayoutParams(-1, 0, 1)); activity.setContentView(layout);
            });
        }
        void load(File file, String title) throws Exception {
            BoundedActivityAction.onActivity(scenario, a -> web.loadUrl(Uri.fromFile(file).toString()));
            assertTrue("Document completed", loaded.await(12, TimeUnit.SECONDS));
            CountDownLatch painted = new CountDownLatch(1);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(title, web.getTitle()); assertTrue("Current window focused", a.hasWindowFocus());
                web.postVisualStateCallback(33, new WebView.VisualStateCallback() {
                    @Override public void onComplete(long id) { painted.countDown(); }
                });
                Log.i(TAG, "PROVIDER " + WebView.getCurrentWebViewPackage().versionName);
            });
            assertTrue("Document painted", painted.await(5, TimeUnit.SECONDS));
        }
        File save() throws Exception {
            File target = file(".mht", new byte[0]); CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> path = new AtomicReference<>();
            BoundedActivityAction.onActivity(scenario, a -> web.saveWebArchive(target.getAbsolutePath(), false,
                    saved -> { path.set(saved); done.countDown(); }));
            assertTrue("MHT saved", done.await(10, TimeUnit.SECONDS)); assertEquals(target.getAbsolutePath(), path.get());
            assertTrue(target.length() > 0 && target.length() < 128 * 1024); return target;
        }
        @Override public void close() {
            try { BoundedActivityAction.onActivity(scenario, a -> {
                web.stopLoading(); ((ViewGroup) web.getParent()).removeView(web); web.destroy();
            }); } finally { scenario.close(); }
        }
    }

    private AccessibilityNodeInfo awaitNode(String label, boolean actionable) {
        long deadline = SystemClock.elapsedRealtime() + 4000;
        StringBuilder tree = new StringBuilder();
        do {
            if (Build.VERSION.SDK_INT >= 34) assertTrue("Accessibility cache cleared", automation.clearCache());
            AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if (root != null) {
                try {
                    tree.setLength(0);
                    describeTree(root, tree, 0, new int[]{0});
                    if (context.getPackageName().contentEquals(String.valueOf(root.getPackageName()))) {
                        AccessibilityNodeInfo found = find(root, label, actionable, 0, new int[]{0});
                        if (found != null) return found;
                    }
                } finally { root.recycle(); }
            }
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        Log.i(TAG, "NODE_UNAVAILABLE " + label + " tree=" + tree);
        return null;
    }
    private static void describeTree(AccessibilityNodeInfo node, StringBuilder tree, int depth, int[] count) {
        if (depth > 24 || ++count[0] > 200 || tree.length() > 2800) return;
        tree.append('[').append(node.getPackageName()).append(':').append(node.getClassName())
                .append(':').append(node.getText()).append(':').append(node.getContentDescription())
                .append(":visible=").append(node.isVisibleToUser()).append(']');
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i); if (child == null) continue;
            try { describeTree(child, tree, depth + 1, count); } finally { child.recycle(); }
        }
    }
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label, boolean actionable,
                                             int depth, int[] count) {
        if (depth > 24 || ++count[0] > 200) return null;
        if ((label.contentEquals(String.valueOf(node.getText())) || label.contentEquals(String.valueOf(node.getContentDescription())))
                && node.isVisibleToUser() && (!actionable || node.isClickable())) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i); if (child == null) continue;
            try { AccessibilityNodeInfo found = find(child, label, actionable, depth + 1, count); if (found != null) return found; }
            finally { child.recycle(); }
        }
        return null;
    }
    private static JSONObject describe(AccessibilityNodeInfo node) throws Exception {
        Rect bounds = new Rect(); node.getBoundsInScreen(bounds);
        return new JSONObject().put("class", String.valueOf(node.getClassName())).put("text", String.valueOf(node.getText()))
                .put("description", String.valueOf(node.getContentDescription())).put("window", node.getWindowId())
                .put("bounds", bounds.toShortString()).put("enabled", node.isEnabled()).put("checked", node.isChecked());
    }
    private File file(String suffix, byte[] bytes) throws Exception {
        File file = File.createTempFile("p033-", suffix, context.getCacheDir()); files.add(file); Files.write(file.toPath(), bytes); return file;
    }
    private static void log(String event, JSONObject record) { Log.i(TAG, event + " " + record); }
}
