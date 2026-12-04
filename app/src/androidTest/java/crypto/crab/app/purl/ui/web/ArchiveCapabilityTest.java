package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.result.ActivityResult;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * P-030 bounded investigation, not a product policy or a browser-wide containment test.
 * All intercepted HTTP is answered in-process with fixed synthetic data. Page-owned
 * title changes establish script execution; screenshots establish visible images.
 */
@RunWith(AndroidJUnit4.class)
public class ArchiveCapabilityTest {
    private static final String TAG = "PurlArchiveResearch";
    private Context context;
    private boolean oldTor, oldJs, oldProtection;
    private Field clientField;
    private OkHttpClient oldClient;
    private final List<File> owned = new ArrayList<>();
    private final AtomicInteger adapterCalls = new AtomicInteger();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldProtection = SharedPreferencesUtils.isAppProtectScreenContent(context);
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
        clientField.set(null, new OkHttpClient.Builder().addInterceptor(chain -> {
            adapterCalls.incrementAndGet();
            final String path = chain.request().url().encodedPath();
            final String type;
            final byte[] bytes;
            if ("/pixel.svg".equals(path)) {
                type = "image/svg+xml";
                bytes = Base64.decode(ArchiveResearchProvider.PIXEL, Base64.DEFAULT);
            } else if ("/external.js".equals(path)) {
                type = "application/javascript";
                bytes = "/* ORIGINAL_EXTERNAL_MARKER */window.externalMarker=true;".getBytes(StandardCharsets.UTF_8);
            } else if ("/page".equals(path)) {
                type = "text/html";
                bytes = ArchiveResearchProvider.bytes(false);
            } else {
                type = "text/plain";
                bytes = new byte[0];
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").header("Content-Type", type).header("Cache-Control", "no-store")
                    .body(ResponseBody.create(bytes, MediaType.parse(type))).build();
        }).build());
    }

    @After public void tearDown() throws Exception {
        try {
            if (clientField != null) clientField.set(null, oldClient);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            for (File file : owned) Files.deleteIfExists(file.toPath());
        } finally {
            assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldProtection));
        }
    }

    @Test public void identicalBytesThroughFileAndContentImports() throws Exception {
        for (boolean scripts : new boolean[]{false, true}) {
            SharedPreferencesUtils.setAppUseJavascript(context, scripts);
            for (boolean mht : new boolean[]{false, true}) {
                final File file = fixture(mht);
                try (var input = context.getContentResolver().openInputStream(ArchiveResearchProvider.uri(mht))) {
                    assertNotNull(input);
                    // InputStream.readAllBytes is unavailable on part of the supported API range.
                    var bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        bytes.write(buffer, 0, count);
                        assertTrue("Fixed synthetic provider stays bounded", bytes.size() < 32768);
                    }
                    assertArrayEquals("Both paths receive identical bytes", Files.readAllBytes(file.toPath()), bytes.toByteArray());
                }
                for (boolean content : new boolean[]{false, true}) {
                    try (var scenario = launch(null);
                         var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                        logProvider(scenario);
                        final Uri uri = content ? ArchiveResearchProvider.uri(mht) : Uri.fromFile(file);
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            try {
                                var callback = WebViewExportActivity.class.getDeclaredMethod("handleImportArchiveFileResult", ActivityResult.class);
                                callback.setAccessible(true);
                                callback.invoke(activity, new ActivityResult(Activity.RESULT_OK, new Intent().setData(uri)));
                            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                        });
                        awaitLoaded(scenario, null);
                        SystemClock.sleep(400);
                        final String title = read(scenario, a -> web(a).getTitle());
                        final String loaded = read(scenario, a -> web(a).getUrl());
                        assertEquals("P-035 fixed snapshot policy on both paths", "archive-probe", title);
                        assertFalse(read(scenario, a -> web(a).getSettings().getJavaScriptEnabled()));
                        log("IMPORT", new JSONObject().put("scripts", scripts).put("format", mht ? "mht" : "html")
                                .put("path", content ? "content" : "file").put("title", title)
                                .put("loadedScheme", loaded == null ? "null" : Uri.parse(loaded).getScheme())
                                .put("settings", read(scenario, a -> settings(web(a)))));
                        if (content && loaded != null && "file".equals(Uri.parse(loaded).getScheme())) {
                            File staged = new File(Uri.parse(loaded).getPath());
                            if (staged.getCanonicalFile().getParentFile().equals(context.getCacheDir().getCanonicalFile())
                                    && staged.getName().startsWith("webview_")) owned.add(staged);
                        }
                    }
                }
            }
        }
    }

    @Test public void embeddedImagesIndependentOfPageScripts() throws Exception {
        // Use a real serializer output with a verified visible source image. The handcrafted
        // MHT remains useful for script/import probes, but its image part was not a valid
        // positive rendering control on the tested provider (P-030 run 1).
        File archive = saveImageControl();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        List<String> failedControls = new ArrayList<>();
        for (boolean scripts : new boolean[]{false, true}) {
            for (boolean images : new boolean[]{true, false}) {
                // A fresh WebView was insufficient after an images-off load at this URI.
                // The diagnostic showed identical bytes at a new URI restored the image.
                File cell = File.createTempFile("p030-image-cell-", ".mht", context.getCacheDir());
                owned.add(cell);
                Files.write(cell.toPath(), Files.readAllBytes(archive.toPath()));
                try (var scenario = launch(null);
                     var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                    try (var probe = new Probe(scenario, scripts, images)) {
                        probe.load(cell);
                        int green = greenPixels();
                        log("IMAGE_MATRIX", new JSONObject().put("scripts", scripts).put("images", images)
                                .put("greenPixels", green).put("title", probe.title())
                                .put("settings", probe.settings()).put("deniedHttpCallbacks", probe.denied.get()));
                        if (images && green <= 100) failedControls.add("scripts=" + scripts);
                    }
                }
            }
        }
        assertTrue("All images-on controls must be visibly green: " + failedControls, failedControls.isEmpty());
    }

    private void awaitSourceImage(ActivityScenario<WebActivity> scenario) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        while (!read(scenario, android.app.Activity::hasWindowFocus)
                && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(25);
        assertTrue("Source window focused", read(scenario, android.app.Activity::hasWindowFocus));
        CountDownLatch painted = new CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, a -> web(a).postVisualStateCallback(1, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { painted.countDown(); }
        }));
        assertTrue("Source visual state ready", painted.await(5, TimeUnit.SECONDS));
        deadline = SystemClock.elapsedRealtime() + 5000;
        int green;
        do { green = greenPixels(); if (green > 100) return; SystemClock.sleep(50); }
        while (SystemClock.elapsedRealtime() < deadline);
        Bitmap screen = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        var colors = new java.util.HashMap<Integer, Integer>();
        if (screen != null) {
            try {
                for (int y = 0; y < screen.getHeight(); y += 4) for (int x = 0; x < screen.getWidth(); x += 4)
                    colors.merge(screen.getPixel(x, y), 1, Integer::sum);
            } finally { screen.recycle(); }
        }
        var dominant = new ArrayList<>(colors.entrySet());
        dominant.sort((left, right) -> Integer.compare(right.getValue(), left.getValue()));
        Log.i(TAG, "SOURCE_IMAGE_FAILURE green=" + green + " colors="
                + dominant.subList(0, Math.min(8, dominant.size())) + " view="
                + read(scenario, a -> "focus=" + a.hasWindowFocus() + ",title=" + web(a).getTitle()
                    + ",progress=" + web(a).getProgress() + "," + settings(web(a))));
        fail("Source image positive control: green pixels=" + green);
    }

    private File saveImageControl() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        File archive = File.createTempFile("p030-image-control-", ".mht", context.getCacheDir());
        owned.add(archive);
        try (var scenario = launch(ArchiveResearchProvider.BASE + "/page");
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitLoaded(scenario, "archive-probe-ran");
            awaitSourceImage(scenario);
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> saved = new AtomicReference<>();
            BoundedActivityAction.onActivity(scenario, a -> web(a).saveWebArchive(archive.getAbsolutePath(), false, path -> {
                saved.set(path); done.countDown();
            }));
            assertTrue("Image control save callback", done.await(12, TimeUnit.SECONDS));
            assertEquals(archive.getAbsolutePath(), saved.get());
            assertTrue(archive.length() > 0 && archive.length() < 256 * 1024);
            String encoded = Base64.encodeToString(Files.readAllBytes(archive.toPath()), Base64.NO_WRAP);
            for (int offset = 0; offset < encoded.length(); offset += 2400)
                log("IMAGE_MIME", new JSONObject().put("offset", offset)
                        .put("data", encoded.substring(offset, Math.min(offset + 2400, encoded.length()))));
        }
        return archive;
    }

    @Test public void productionSaveAndFreshReopenPreservation() throws Exception {
        for (boolean scripts : new boolean[]{false, true}) {
            SharedPreferencesUtils.setAppUseJavascript(context, scripts);
            File archive = File.createTempFile("p030-saved-", ".mht", context.getCacheDir());
            owned.add(archive);
            try (var scenario = launch(ArchiveResearchProvider.BASE + "/page");
                 var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                awaitLoaded(scenario, scripts ? "archive-probe-ran" : "archive-probe");
                if (scripts) awaitSourceImage(scenario);
                log("LIVE", new JSONObject().put("scripts", scripts).put("greenPixels", greenPixels())
                        .put("settings", read(scenario, a -> settings(web(a)))).put("adapterCalls", adapterCalls.get()));
                CountDownLatch done = new CountDownLatch(1);
                AtomicReference<String> saved = new AtomicReference<>();
                BoundedActivityAction.onActivity(scenario, activity -> web(activity).saveWebArchive(archive.getAbsolutePath(), false, path -> {
                    saved.set(path); done.countDown();
                }));
                assertTrue("Save callback within 12 seconds", done.await(12, TimeUnit.SECONDS));
                assertEquals(archive.getAbsolutePath(), saved.get());
                assertTrue("Bounded nonempty synthetic archive", archive.length() > 0 && archive.length() < 256 * 1024);
                String encoded = Base64.encodeToString(Files.readAllBytes(archive.toPath()), Base64.NO_WRAP);
                String id = scripts ? "scripts-on" : "scripts-off";
                for (int offset = 0; offset < encoded.length(); offset += 2400)
                    log("MIME", new JSONObject().put("id", id).put("offset", offset)
                            .put("data", encoded.substring(offset, Math.min(offset + 2400, encoded.length()))));
                log("SAVE", new JSONObject().put("id", id).put("bytes", archive.length()).put("base64Length", encoded.length()));
            }
            for (boolean reopenScripts : new boolean[]{false, true}) {
                // A fresh Activity and WebView: the live page cannot supply DOM or pixels.
                try (var scenario = launch(null);
                     var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                    try (var probe = new Probe(scenario, reopenScripts, true)) {
                        probe.load(archive);
                        final int green = greenPixels();
                        if (scripts) assertTrue("The saved image is visible in the fresh reader", green > 100);
                        log("REOPEN", new JSONObject().put("savedScripts", scripts).put("reopenScripts", reopenScripts)
                                .put("title", probe.title()).put("greenPixels", green)
                                .put("settings", probe.settings()).put("deniedHttpCallbacks", probe.denied.get()));
                    }
                }
            }
        }
    }

    private final class Probe implements AutoCloseable {
        private final ActivityScenario<WebActivity> scenario;
        private final AtomicInteger denied = new AtomicInteger();
        private final CountDownLatch finished = new CountDownLatch(1);
        private WebView view;
        Probe(ActivityScenario<WebActivity> scenario, boolean scripts, boolean images) {
            this.scenario = scenario;
            BoundedActivityAction.onActivity(scenario, activity -> {
                view = new WebView(activity);
                var settings = view.getSettings();
                settings.setJavaScriptEnabled(scripts);
                settings.setLoadsImagesAutomatically(images);
                settings.setDomStorageEnabled(false);
                settings.setBlockNetworkLoads(true);
                settings.setAllowFileAccess(true);
                settings.setAllowContentAccess(false);
                settings.setAllowFileAccessFromFileURLs(false);
                settings.setAllowUniversalAccessFromFileURLs(false);
                view.setWebViewClient(new WebViewClient() {
                    @Override public void onPageFinished(WebView web, String url) { finished.countDown(); }
                    @Override public WebResourceResponse shouldInterceptRequest(WebView web, WebResourceRequest request) {
                        if ("http".equals(request.getUrl().getScheme()) || "https".equals(request.getUrl().getScheme())) {
                            denied.incrementAndGet();
                            return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                        }
                        return null;
                    }
                });
                ((ViewGroup) activity.findViewById(android.R.id.content)).addView(view,
                        new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            });
        }
        void load(File file) throws Exception {
            BoundedActivityAction.onActivity(scenario, a -> view.loadUrl(Uri.fromFile(file).toString()));
            assertTrue("Fresh archive finishes within 12 seconds", finished.await(12, TimeUnit.SECONDS));
            assertTrue("Fresh archive title rendered", title() != null && title().startsWith("archive-probe"));
            CountDownLatch painted = new CountDownLatch(1);
            BoundedActivityAction.onActivity(scenario, a -> view.postVisualStateCallback(1, new WebView.VisualStateCallback() {
                @Override public void onComplete(long requestId) { painted.countDown(); }
            }));
            assertTrue("Visual state callback", painted.await(5, TimeUnit.SECONDS));
            SystemClock.sleep(500);
        }
        String title() { return read(scenario, a -> view.getTitle()); }
        String settings() { return read(scenario, a -> ArchiveCapabilityTest.settings(view)); }
        @Override public void close() {
            BoundedActivityAction.onActivity(scenario, a -> {
                view.stopLoading();
                ((ViewGroup) view.getParent()).removeView(view);
                view.destroy();
            });
        }
    }

    private File fixture(boolean mht) throws Exception {
        File file = File.createTempFile("p030-fixture-", mht ? ".mht" : ".html", context.getCacheDir());
        owned.add(file);
        Files.write(file.toPath(), ArchiveResearchProvider.bytes(mht));
        return file;
    }
    private ActivityScenario<WebActivity> launch(String url) {
        Intent intent = new Intent(context, WebActivity.class);
        if (url != null) intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url);
        return ActivityScenario.launch(intent);
    }
    private static WebView web(WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static <T> T read(ActivityScenario<WebActivity> scenario, Function<WebActivity,T> action) {
        AtomicReference<T> result = new AtomicReference<>();
        BoundedActivityAction.onActivity(scenario, activity -> result.set(action.apply(activity)));
        return result.get();
    }
    private static String settings(WebView view) {
        var s = view.getSettings();
        return "js=" + s.getJavaScriptEnabled() + ",images=" + s.getLoadsImagesAutomatically()
                + ",networkBlocked=" + s.getBlockNetworkLoads() + ",domStorage=" + s.getDomStorageEnabled();
    }
    private static void awaitLoaded(ActivityScenario<WebActivity> scenario, String title) {
        long end = SystemClock.elapsedRealtime() + 12000;
        while (SystemClock.elapsedRealtime() < end) {
            if (read(scenario, a -> web(a).getUrl() != null && !"about:blank".equals(web(a).getUrl())
                    && web(a).getProgress() == 100 && (title == null || title.equals(web(a).getTitle())))) return;
            SystemClock.sleep(50);
        }
        fail("Load deadline: " + read(scenario, a -> web(a).getUrl() + " title=" + web(a).getTitle() + " progress=" + web(a).getProgress()));
    }
    private static int greenPixels() {
        Bitmap screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull("Screenshot available", screenshot);
        int green = 0;
        try {
            for (int y = 0; y < screenshot.getHeight(); y += 4) for (int x = 0; x < screenshot.getWidth(); x += 4) {
                int pixel = screenshot.getPixel(x, y);
                if (Math.abs(Color.red(pixel) - 17) < 8 && Math.abs(Color.green(pixel) - 203) < 8
                        && Math.abs(Color.blue(pixel) - 119) < 8) green++;
            }
        } finally { screenshot.recycle(); }
        return green;
    }
    private static void log(String event, JSONObject values) { Log.i(TAG, event + " " + values); }
    private static void logProvider(ActivityScenario<WebActivity> scenario) {
        Log.i(TAG, "PROVIDER " + read(scenario, a -> {
            var info = WebView.getCurrentWebViewPackage();
            return info == null ? "unknown" : info.packageName + " " + info.versionName;
        }));
    }
}
