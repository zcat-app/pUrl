package crypto.crab.app.purl.ui.web;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.model.RawStorageProbe.Balance;
import crypto.crab.app.purl.model.RawStorageProbe.Gate;
import crypto.crab.app.purl.model.RawStorageProbe.Point;
import crypto.crab.app.purl.model.SelectedPostCodec;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static crypto.crab.app.purl.model.RawStorageProbe.SOURCE_POOL_BYTES;
import static crypto.crab.app.purl.model.RawStorageProbe.archiveTemporaryBytes;
import static crypto.crab.app.purl.model.RawStorageProbe.assertFailedCleanupRetained;
import static crypto.crab.app.purl.model.RawStorageProbe.assertRetiredWorker;
import static crypto.crab.app.purl.model.RawStorageProbe.assertSettledEmptyLibrary;
import static crypto.crab.app.purl.model.RawStorageProbe.balance;
import static crypto.crab.app.purl.model.RawStorageProbe.nonArchivePending;
import static crypto.crab.app.purl.model.RawStorageProbe.sourcePoolBytes;
import static crypto.crab.app.purl.ui.web.PrivateLibrarySession.Notice;
import static crypto.crab.app.purl.ui.web.PrivateLibrarySession.State.*;
import static org.junit.Assert.*;

/** Disposable guests only for large profiles. seed128 and cold64 must run in
 * separate processes with a force-stop and the 64 MiB profile between them. */
@RunWith(AndroidJUnit4.class)
public final class ExtractLargeDeviceTest {
    private static final int MIB = 1024 * 1024;
    private static final String TAG = "ArchiveS4";
    private static final String ONLINE = "https://s4-extract-source.example/page";
    private static final String LIVE_ALPHA = "Live paragraph alpha";
    private static final String LIVE_OMEGA = "Live paragraph omega";

    private final android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field clientField;
    private OkHttpClient previousClient, fixtureClient;
    private final Set<String> liveImages = ConcurrentHashMap.newKeySet();
    private final Set<String> liveLoaded = ConcurrentHashMap.newKeySet();
    private final AtomicInteger liveRequests = new AtomicInteger();
    private volatile String livePage;
    private volatile byte[] liveFillerPng, liveMarkerPng, liveUnusedPng;
    private boolean expectRetired = true;

    @Before public void setUp() throws Exception {
        context = inst.getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        previousClient = TorUtils.getHttpClient(false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        fixtureClient = previousClient.newBuilder().dispatcher(new Dispatcher())
                .connectionPool(new ConnectionPool(0, 1, TimeUnit.SECONDS))
                .addInterceptor(this::liveResponse).build();
        clientField.set(null, fixtureClient);
        context.getContentResolver().call(ArchiveTransferProvider.uri("import"), "reset", null, null);
    }

    @After public void tearDown() throws Exception {
        PrivateLibrarySession.finishPostForTests = null;
        WebViewExportActivity.archiveCaptureInvokerForTests = null;
        WebViewExportActivity.extractionDeadlinesMsForTests = null;
        if (clientField != null && previousClient != null) clientField.set(null, previousClient);
        if (fixtureClient != null) {
            fixtureClient.dispatcher().executorService().shutdownNow();
            fixtureClient.connectionPool().evictAll();
        }
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        context.getContentResolver().call(ArchiveTransferProvider.uri("import"), "release", null, null);
        if (expectRetired) awaitOwnerRetired();
    }

    private void profile(int mib) throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("purlRawLarge")));
        crypto.crab.app.purl.model.ArchiveTestLimits.profile(mib);
    }

    private static Object field(Object owner, String name) {
        Class<?> type = owner.getClass();
        while (type != null) {
            try {
                var f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(owner);
            } catch (NoSuchFieldException next) { type = type.getSuperclass(); }
            catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        }
        throw new AssertionError("Missing field " + name + " on " + owner.getClass().getName());
    }

    private void awaitOwnerRetired() throws Exception {
        var active = PrivateLibrarySession.class.getDeclaredField("active");
        active.setAccessible(true);
        for (int i = 0; i < 600; i++) {
            synchronized (PrivateLibrarySession.class) {
                if (active.get(null) == null) return;
            }
            SystemClock.sleep(50);
        }
        fail("Library owner retirement missing");
    }

    private <T> T read(ActivityScenario<PrivateLibraryActivity> screen, Function<PrivateLibrarySession, T> fn) {
        var value = new AtomicReference<T>();
        BoundedActivityAction.onActivity(screen, a -> value.set(fn.apply((PrivateLibrarySession) field(a, "session"))));
        return value.get();
    }

    private void run(ActivityScenario<PrivateLibraryActivity> screen, Consumer<PrivateLibrarySession> fn) {
        read(screen, s -> { fn.accept(s); return true; });
    }

    private <T> T readActivity(PrivateLibraryActivity activity, Function<PrivateLibrarySession, T> fn) {
        var value = new AtomicReference<T>();
        inst.runOnMainSync(() -> value.set(fn.apply((PrivateLibrarySession) field(activity, "session"))));
        return value.get();
    }

    private void runActivity(PrivateLibraryActivity activity, Consumer<PrivateLibrarySession> fn) {
        readActivity(activity, s -> { fn.accept(s); return true; });
    }

    private void await(ActivityScenario<PrivateLibraryActivity> screen, PrivateLibrarySession.State target) {
        long start = SystemClock.uptimeMillis();
        while (SystemClock.uptimeMillis() - start < 180_000) {
            String result = read(screen, s -> {
                if (s.busy || s.state == OPENING) return null;
                return s.state == target ? "ok" : s.state + " / " + s.notice;
            });
            if (result != null) {
                assertEquals("Expected " + target, "ok", result);
                android.util.Log.i(TAG, target + " ms=" + (SystemClock.uptimeMillis() - start));
                return;
            }
            SystemClock.sleep(80);
        }
        fail("Timeout " + target + " got " + read(screen, s -> s.state + " / " + s.notice));
    }

    private void awaitActivity(PrivateLibraryActivity activity, PrivateLibrarySession.State target) {
        long start = SystemClock.uptimeMillis();
        while (SystemClock.uptimeMillis() - start < 180_000) {
            String result = readActivity(activity, s -> {
                if (s.busy || s.state == OPENING) return null;
                return s.state == target ? "ok" : s.state + " / " + s.notice;
            });
            if (result != null) {
                assertEquals("Expected " + target, "ok", result);
                android.util.Log.i(TAG, "handoff " + target + " ms=" + (SystemClock.uptimeMillis() - start));
                return;
            }
            SystemClock.sleep(80);
        }
        fail("Timeout " + target + " got " + readActivity(activity, s -> s.state + " / " + s.notice));
    }

    private void finishAndWait(PrivateLibraryActivity activity) throws Exception {
        inst.runOnMainSync(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) activity.finish();
        });
        for (int i = 0; i < 400 && !activity.isDestroyed(); i++) SystemClock.sleep(50);
        assertTrue("Launched PrivateLibraryActivity did not destroy", activity.isDestroyed());
        awaitOwnerRetired();
    }

    private static void clean(int files) throws IOException {
        assertRetiredWorker();
        var state = balance();
        assertEquals(files, state.files());
        assertEquals(0, state.temporary());
        assertEquals(0, state.derivedReaders());
        assertEquals(0, state.renderers());
        android.util.Log.i(TAG, "settled " + state);
    }

    private File payloadFile(long allocationId) {
        return new File(new File(context.getNoBackupFilesDir(), "owned-content-v1"),
                String.format(Locale.ROOT, "p-%016x", allocationId));
    }

    /** Copy exact sealed RAW_PAGE payload to the test provider for identical-byte import comparison. */
    private byte[] copySealedToCapturedProvider(OwnedLibraryClient.Item original) throws IOException {
        File source = payloadFile(original.id());
        assertTrue("Missing sealed payload " + source.getName(), source.isFile());
        assertEquals(original.length(), source.length());
        MessageDigest sha = ArchiveWalk.sha256();
        long copied = 0;
        byte[] buffer = new byte[32768];
        try (var in = new DigestInputStream(new FileInputStream(source), sha);
             var out = context.getContentResolver().openOutputStream(ArchiveTransferProvider.uri("s4-captured"), "wt")) {
            assertNotNull(out);
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
                copied += n;
            }
        }
        assertEquals(original.length(), copied);
        byte[] digest = sha.digest();
        assertArrayEquals(original.digest(), digest);
        return digest;
    }

    private static byte[] fixtureDigest(int mib) throws IOException {
        var hash = ArchiveWalk.sha256();
        ExtractLargeFixture.write(new DigestOutputStream(new OutputStream() {
            @Override public void write(int b) {}
            @Override public void write(byte[] b, int at, int n) {}
        }, hash), mib);
        return hash.digest();
    }

    private static boolean containsAscii(byte[] haystack, String needle) {
        byte[] pattern = needle.getBytes(StandardCharsets.US_ASCII);
        outer: for (int i = 0; i <= haystack.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) if (haystack[i + j] != pattern[j]) continue outer;
            return true;
        }
        return false;
    }

    private void assertPostWireClean(OwnedLibraryClient.Item postItem, String... forbiddenSentinels) throws IOException {
        byte[] wire = Files.readAllBytes(payloadFile(postItem.id()).toPath());
        assertEquals(postItem.length(), wire.length);
        assertArrayEquals(postItem.digest(), ArchiveWalk.sha256().digest(wire));
        SelectedPostCodec.decode(wire);
        for (String sentinel : forbiddenSentinels)
            assertFalse("Forbidden unselected sentinel present: " + sentinel, containsAscii(wire, sentinel));
    }

    private static void assertQuadrantPixels(Bitmap bitmap) {
        assertNotNull(bitmap);
        assertEquals(64, bitmap.getWidth());
        assertEquals(64, bitmap.getHeight());
        assertEquals(Color.RED, bitmap.getPixel(8, 8));
        assertEquals(Color.GREEN, bitmap.getPixel(48, 8));
        assertEquals(Color.BLUE, bitmap.getPixel(8, 48));
        assertEquals(Color.WHITE, bitmap.getPixel(48, 48));
    }

    private static void assertCyanJpegPixels(Bitmap bitmap) {
        assertNotNull(bitmap);
        assertEquals(32, bitmap.getWidth());
        assertEquals(16, bitmap.getHeight());
        int pixel = bitmap.getPixel(16, 8);
        assertEquals(255, Color.alpha(pixel));
        assertTrue(Color.red(pixel) <= 12);
        assertTrue(Color.green(pixel) >= 243);
        assertTrue(Color.blue(pixel) >= 243);
    }

    private void prepareLiveBrowserFixture(int mib) throws IOException {
        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, true));
        liveImages.clear();
        liveLoaded.clear();
        liveRequests.set(0);
        liveMarkerPng = ExtractLargeFixture.markerPng();
        liveUnusedPng = ExtractLargeFixture.unusedPng();
        int[] pixels = new int[512 * 512];
        var random = new Random(97);
        for (int i = 0; i < pixels.length; i++) pixels[i] = 0xff000000 | random.nextInt(1 << 24);
        var bitmap = Bitmap.createBitmap(pixels, 512, 512, Bitmap.Config.ARGB_8888);
        try {
            var out = new ByteArrayOutputStream();
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
            liveFillerPng = out.toByteArray();
        } finally { bitmap.recycle(); }
        int count = mib >= 128 ? 105 : mib >= 64 ? 52 : 2;
        liveImages.add(ONLINE + "/marker.png");
        liveImages.add(ONLINE + "/unused.png");
        var html = new StringBuilder("<!doctype html><title>s4-live</title><link rel=icon href='data:,'><body>"
                + "<p>" + LIVE_ALPHA + "</p><p>" + LIVE_OMEGA + "</p>"
                + "<img width=64 height=64 src='/page/marker.png'>"
                + "<img width=64 height=64 src='/page/unused.png'>"
                + "<video src='https://missing.invalid/v'>ignored</video>");
        for (int i = 0; i < count; i++) {
            liveImages.add(ONLINE + "/" + i + ".png");
            html.append("<img width=32 height=32 src='/page/").append(i).append(".png'>");
        }
        livePage = html.append("</body>").toString();
    }

    private Response liveResponse(okhttp3.Interceptor.Chain chain) throws IOException {
        liveRequests.incrementAndGet();
        var request = chain.request();
        String url = request.url().toString();
        boolean root = ONLINE.equals(url);
        if (!"GET".equals(request.method()) || (!root && !liveImages.contains(url)))
            throw new IOException("Fixture only");
        String mime = root ? "text/html; charset=utf-8" : "image/png";
        byte[] body = root ? livePage.getBytes(StandardCharsets.UTF_8)
                : url.endsWith("/marker.png") ? liveMarkerPng
                : url.endsWith("/unused.png") ? liveUnusedPng : liveFillerPng;
        liveLoaded.add(url);
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("Fixture").header("Content-Type", mime)
                .header("Cache-Control", "no-store")
                .header("Content-Length", Integer.toString(body.length))
                .body(ResponseBody.create(body, MediaType.get(mime))).build();
    }

    private void awaitLiveLoaded(ActivityScenario<WebActivity> scenario) {
        long start = SystemClock.uptimeMillis();
        ViewerTestReadiness.awaitTitle(scenario, "s4-live", 45_000);
        long deadline = SystemClock.elapsedRealtime() + 45_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            var ready = new AtomicReference<Boolean>(false);
            BoundedActivityAction.onActivity(scenario, a -> {
                WebView web = a.findViewById(R.id.activity_web_view);
                ready.set(liveLoaded.size() >= liveImages.size() + 1 && a.canCaptureArchive() && web.getProgress() == 100);
            });
            if (Boolean.TRUE.equals(ready.get())) {
                android.util.Log.i(TAG, "liveLoaded=" + liveLoaded.size() + "/" + (liveImages.size() + 1)
                        + " fillerPngBytes=" + liveFillerPng.length + " ms=" + (SystemClock.uptimeMillis() - start));
                return;
            }
            SystemClock.sleep(50);
        }
        fail("Live fixture did not finish loading; loaded=" + liveLoaded.size() + "/" + (liveImages.size() + 1)
                + " requests=" + liveRequests.get());
    }

    private static boolean isSessionActive() {
        try {
            var active = PrivateLibrarySession.class.getDeclaredField("active");
            active.setAccessible(true);
            synchronized (PrivateLibrarySession.class) { return active.get(null) != null; }
        } catch (Throwable ignored) { return false; }
    }

    private static void onLiveWeb(java.lang.ref.WeakReference<WebActivity> ref, Consumer<WebActivity> action) {
        if (ref == null) return;
        BoundedActivityAction.onMain(() -> {
            var a = ref.get();
            if (a != null && !a.isDestroyed()) action.accept(a);
        }, 5_000);
    }

    private static void finishWebQuietly(java.lang.ref.WeakReference<WebActivity> ref) {
        if (ref == null) return;
        try {
            BoundedActivityAction.onMain(() -> {
                var a = ref.get();
                if (a != null && !a.isFinishing() && !a.isDestroyed()) a.finish();
            }, 5_000);
        } catch (Throwable ignored) {}
    }

    private static String observeWebJobState(java.lang.ref.WeakReference<WebActivity> ref) {
        var state = new AtomicReference<String>("destroyed");
        try {
            onLiveWeb(ref, a -> {
                if (field(a, "archiveJob") != null) { state.set("running"); return; }
                var dlg = (Dialog) field(a, "dialog");
                state.set(dlg != null && dlg.isShowing() ? "failed_dialog" : "gone");
            });
        } catch (Throwable ignored) {}
        return state.get();
    }

    private String describeCaptureFailure(java.lang.ref.WeakReference<WebActivity> webRef, int mib, long elapsedMs) {
        var diag = new AtomicReference<String>("unavailable");
        try {
            onLiveWeb(webRef, a -> {
                var job = field(a, "archiveJob");
                var dlg = (Dialog) field(a, "dialog");
                String jobInfo = "null";
                if (job != null) {
                    var ext = (PrivateLibrarySession) field(job, "extraction");
                    jobInfo = "limit=" + field(job, "limit")
                            + ",completed=" + field(job, "completed")
                            + ",importFailed=" + field(job, "importFailed")
                            + ",ext=" + (ext == null ? "null" : ("state=" + ext.state + ",busy=" + ext.busy
                                    + ",capLimit=" + ext.captureLimit + ",capCap=" + ext.captureCapacityLimit
                                    + ",origBytes=" + (ext.original == null ? -1 : ext.original.length())));
                }
                String dlgInfo = "null";
                if (dlg != null) {
                    android.widget.TextView label = dlg.findViewById(R.id.info_label);
                    dlgInfo = "showing=" + dlg.isShowing() + ",label=" + (label == null ? "null" : label.getText());
                }
                var wv = WebView.getCurrentWebViewPackage();
                String provider = wv == null ? "null" : (wv.packageName + "/" + wv.versionName
                        + ",content=" + ArchiveContentCapture.supports(wv.packageName, wv.versionName));
                diag.set("mib=" + mib + " elapsedMs=" + elapsedMs + " loaded=" + liveLoaded.size() + "/" + (liveImages.size() + 1)
                        + " fillerBytes=" + liveFillerPng.length + " webview=" + provider
                        + " job={" + jobInfo + "} dialog={" + dlgInfo + "}");
            });
        } catch (Throwable ignored) {}
        String storeInfo = "unavailable";
        try {
            storeInfo = balance() + " nonArchivePending=" + nonArchivePending() + " tempBytes=" + archiveTemporaryBytes();
        } catch (Throwable ignored) {}
        return diag.get() + " sessionActive=" + isSessionActive() + " store={" + storeInfo + "}";
    }

    private static String topAppFrame(Thread thread) {
        if (thread == null) return "none";
        for (var el : thread.getStackTrace()) {
            if (el.getClassName().startsWith("crypto.crab.app.purl.")) {
                String cls = el.getClassName();
                int dot = cls.lastIndexOf('.');
                return (dot >= 0 ? cls.substring(dot + 1) : cls) + "." + el.getMethodName() + ":" + el.getLineNumber();
            }
        }
        return thread.getState().name();
    }

    private static String sampleWorkerFrames(PrivateLibrarySession ext) {
        var out = new StringBuilder();
        if (ext != null) {
            var worker = (Thread) field(ext, "ownerThread");
            if (worker != null) out.append("lib=").append(topAppFrame(worker));
        }
        for (var t : Thread.getAllStackTraces().keySet()) {
            String name = t.getName();
            if ("purl-archive-output".equals(name) || name.startsWith("archive-transfer") || name.startsWith("pool-")) {
                String frame = topAppFrame(t);
                if (!"none".equals(frame) && frame.contains(".")) {
                    if (out.length() > 0) out.append(',');
                    out.append(name).append('=').append(frame);
                }
            }
        }
        return out.toString();
    }

    private String sampleCaptureStage(java.lang.ref.WeakReference<WebActivity> webRef, long elapsedMs) {
        var stage = new AtomicReference<String>("t=" + elapsedMs + "ms");
        try {
            onLiveWeb(webRef, a -> {
                var job = field(a, "archiveJob");
                if (job == null) {
                    stage.set("t=" + elapsedMs + "ms job=null");
                    return;
                }
                var cap = field(job, "capture");
                var ext = (PrivateLibrarySession) field(job, "extraction");
                var dl = (DirectExtractionDeadline) field(job, "deadline");
                String extInfo = ext == null ? "null" : (
                        "state=" + ext.state
                        + ",busy=" + ext.busy
                        + ",handoff=" + (field(ext, "provider") != null)
                        + ",orig=" + (ext.original == null ? -1 : ext.original.length())
                        + ",draft=" + (ext.draft != null)
                        + ",limit=" + ext.captureLimit
                        + ",cap=" + ext.captureCapacityLimit);
                stage.set("t=" + elapsedMs + "ms"
                        + (dl == null ? "" : " phase=" + dl.phase())
                        + " cap=" + (cap == null ? "none" : cap.getClass().getSimpleName())
                        + " ext={" + extInfo + "} threads={" + sampleWorkerFrames(ext) + "}");
            });
        } catch (Throwable ignored) {}
        try {
            var b = balance();
            stage.set(stage.get() + " disk={files=" + b.files() + ",temp=" + b.temporary()
                    + ",tempKiB=" + (archiveTemporaryBytes() / 1024)
                    + ",pendingKiB=" + (b.pending() / 1024) + "}");
        } catch (Throwable ignored) {}
        return stage.get();
    }

    private PrivateLibraryActivity captureDirectToSelection(int mib) throws Exception {
        prepareLiveBrowserFixture(mib);
        var monitor = inst.addMonitor(PrivateLibraryActivity.class.getName(), null, false);
        PrivateLibraryActivity launched = null;
        boolean handedOff = false;
        try {
            long captureStart;
            long totalMs;
            var observedDeadline = new AtomicReference<DirectExtractionDeadline>();
            var timeline = new java.util.ArrayList<String>();
            var webRef = new AtomicReference<java.lang.ref.WeakReference<WebActivity>>();
            try (var web = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONLINE))) {
                try {
                    BoundedActivityAction.onActivity(web, a -> webRef.set(new java.lang.ref.WeakReference<>(a)));
                    awaitLiveLoaded(web);
                    captureStart = SystemClock.uptimeMillis();
                    BoundedActivityAction.onActivity(web, a -> {
                        webRef.set(new java.lang.ref.WeakReference<>(a));
                        assertTrue(a.findViewById(R.id.add_address).performClick());
                        var dialog = (Dialog) field(a, "dialog");
                        assertNotNull(dialog);
                        assertTrue(dialog.isShowing());
                        assertTrue(dialog.findViewById(R.id.dialog_extract_selected).performClick());
                        var job = field(a, "archiveJob");
                        if (job != null) observedDeadline.set((DirectExtractionDeadline) field(job, "deadline"));
                    });
                    long lastSample = -2000;
                    long monitorWindowMs = ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES
                            ? DirectExtractionDeadline.CAPTURE_TIMEOUT_MS + DirectExtractionDeadline.PREPARE_TIMEOUT_MS + 15_000L
                            : 45_000L;
                    long deadline = SystemClock.uptimeMillis() + monitorWindowMs;
                    while (SystemClock.uptimeMillis() < deadline) {
                        launched = (PrivateLibraryActivity) monitor.waitForActivityWithTimeout(250);
                        if (launched != null) break;
                        long elapsed = SystemClock.uptimeMillis() - captureStart;
                        if (elapsed - lastSample >= 2000) {
                            lastSample = elapsed;
                            String s = sampleCaptureStage(webRef.get(), elapsed);
                            timeline.add(s);
                            android.util.Log.i(TAG, "captureStage mib=" + mib + " " + s);
                        }
                        String jobState = observeWebJobState(webRef.get());
                        if (!"running".equals(jobState)) {
                            long launchWaitMs = "failed_dialog".equals(jobState) ? 1_000L : 15_000L;
                            long launchUntil = SystemClock.uptimeMillis() + launchWaitMs;
                            while (SystemClock.uptimeMillis() < launchUntil) {
                                launched = (PrivateLibraryActivity) monitor.waitForActivityWithTimeout(250);
                                if (launched != null) break;
                                if (!"failed_dialog".equals(jobState) && !isSessionActive()) {
                                    launched = (PrivateLibraryActivity) monitor.waitForActivityWithTimeout(500);
                                    break;
                                }
                            }
                            if (launched != null) break;
                            fail("Direct browser capture ended without launching PrivateLibraryActivity: "
                                    + describeCaptureFailure(webRef.get(), mib, SystemClock.uptimeMillis() - captureStart)
                                    + " timeline=" + timeline);
                        }
                    }
                    totalMs = SystemClock.uptimeMillis() - captureStart;
                    assertNotNull("Direct browser capture timed out waiting for PrivateLibraryActivity: "
                            + describeCaptureFailure(webRef.get(), mib, totalMs)
                            + " timeline=" + timeline, launched);
                } finally {
                    finishWebQuietly(webRef.get());
                }
            }
            var split = observedDeadline.get();
            if (ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES) {
                assertNotNull("Large direct extraction must use split phase deadline", split);
                assertEquals(DirectExtractionDeadline.Phase.COMPLETED, split.phase());
                long captureMs = split.captureElapsedMs();
                long prepMs = split.preparationElapsedMs();
                assertTrue("Capture phase exceeded 30s bound: " + captureMs + "ms",
                        captureMs > 0 && captureMs < DirectExtractionDeadline.CAPTURE_TIMEOUT_MS);
                assertTrue("Preparation phase exceeded 60s bound: " + prepMs + "ms",
                        prepMs >= 0 && prepMs < DirectExtractionDeadline.PREPARE_TIMEOUT_MS);
                android.util.Log.i(TAG, "directCaptureLaunched mib=" + mib + " totalMs=" + totalMs
                        + " captureMs=" + captureMs + " prepMs=" + prepMs);
            } else {
                assertNull("Ordinary 16 MiB extraction must not use large split deadline", split);
                assertTrue("Ordinary 16 MiB extraction exceeded 30s bound: " + totalMs + "ms",
                        totalMs < DirectExtractionDeadline.CAPTURE_TIMEOUT_MS);
                android.util.Log.i(TAG, "directCaptureLaunched mib=" + mib + " totalMs=" + totalMs);
            }
            awaitActivity(launched, SELECT);
            handedOff = true;
            return launched;
        } finally {
            if (!handedOff) {
                if (launched == null) launched = (PrivateLibraryActivity) monitor.getLastActivity();
                if (launched != null && !launched.isDestroyed()) {
                    try { finishAndWait(launched); } catch (Throwable ignored) {}
                }
            }
            inst.removeMonitor(monitor);
        }
    }

    private void assertEmptyLibraryStart() throws Exception {
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertTrue("Library must be empty at test start", read(screen, s -> s.items.isEmpty()));
            clean(0);
        }
        awaitOwnerRetired();
    }

    private record DirectCaptureSummary(long sourceLength, byte[] sourceDigest, long postLength, byte[] postDigest, long keptId) {}

    /** Runs direct browser capture handoff -> SELECT -> select/edit/reorder/metadata -> POST
     * -> verifies pixels & sentinels -> optional re-edit -> Keep -> finishes activity. */
    private DirectCaptureSummary runDirectCaptureFlow(int mib, boolean exerciseReedit) throws Exception {
        var launched = captureDirectToSelection(mib);
        try {
            var original = readActivity(launched, s -> s.original);
            assertNotNull(original);
            if (mib >= 128) assertTrue("Expected > 100 MiB MHT, got " + original.length(), original.length() > 100L * MIB && original.length() <= 128L * MIB);
            else if (mib >= 64) assertTrue("Expected > 50 MiB MHT, got " + original.length(), original.length() > 50L * MIB && original.length() <= 64L * MIB);
            if (ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES) {
                var during = balance();
                long tempBytes = archiveTemporaryBytes();
                long memoryPending = nonArchivePending();
                assertEquals(1, during.temporary());
                assertEquals(0, during.derivedReaders());
                assertTrue("Spooled rasters must be positive and smaller than whole MHT", tempBytes > 0 && tempBytes < original.length());
                assertTrue("16 MiB walk workspace and 8 MiB prepare workspace must be released before SELECT, got " + memoryPending, memoryPending < 8L * MIB);
                assertEquals(memoryPending + original.length() + tempBytes, during.pending());
            }
            byte[] capturedDigest = copySealedToCapturedProvider(original);
            long capturedLength = original.length();

            runActivity(launched, s -> {
                assertEquals(LIVE_ALPHA, s.draft.candidates().get(0).text());
                assertTrue(s.draft.candidates().get(2).image());
                assertEquals(64, s.draft.candidates().get(2).width());
                assertEquals(64, s.draft.candidates().get(2).height());
                assertEquals(SelectedPostSource.Omission.UNSUPPORTED, s.draft.candidates().get(4).omission());
                s.addRange(0, 0, LIVE_ALPHA.length());
                s.addImage(2);
                s.textChanged(0, "Direct edited " + mib);
                s.move(1, 0);
                s.metadataChanged(0, "https://example.invalid/direct-" + mib);
                s.metadataChanged(1, "S4 author");
                s.metadataChanged(2, "2026-12-18");
                s.previewSelected();
            });
            awaitActivity(launched, POST);
            if (ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES) {
                var inPost = balance();
                assertEquals(0, inPost.temporary());
                assertEquals(0, inPost.derivedReaders());
                assertEquals(0, archiveTemporaryBytes());
            }
            var firstPost = readActivity(launched, s -> s.item);
            assertNotNull(firstPost);
            assertQuadrantPixels(readActivity(launched, s -> s.picture.bitmap));
            runActivity(launched, s -> s.turn(1));
            awaitActivity(launched, POST);
            assertEquals("Direct edited " + mib, readActivity(launched, s -> s.description.records().get(1).text()));
            assertPostWireClean(firstPost, ExtractLargeFixture.SENTINEL_PNG, ExtractLargeFixture.SENTINEL_MARKER_META, LIVE_OMEGA);

            OwnedLibraryClient.Item finalPost = firstPost;
            if (exerciseReedit) {
                runActivity(launched, PrivateLibrarySession::selectSaved);
                awaitActivity(launched, SELECT);
                if (ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES) assertEquals(1, balance().temporary());
                runActivity(launched, s -> {
                    s.textChanged(1, "Direct re-edited " + mib);
                    s.previewSelected();
                });
                awaitActivity(launched, POST);
                if (ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES) {
                    var afterReedit = balance();
                    assertEquals(0, afterReedit.temporary());
                    assertEquals(0, afterReedit.derivedReaders());
                    assertEquals(0, archiveTemporaryBytes());
                }
                finalPost = readActivity(launched, s -> s.item);
                assertNotEquals(firstPost.id(), finalPost.id());
                assertQuadrantPixels(readActivity(launched, s -> s.picture.bitmap));
                assertEquals("Direct re-edited " + mib, readActivity(launched, s -> s.description.records().get(1).text()));
                assertPostWireClean(finalPost, ExtractLargeFixture.SENTINEL_PNG, ExtractLargeFixture.SENTINEL_MARKER_META, LIVE_OMEGA);
            }
            runActivity(launched, PrivateLibrarySession::keep);
            awaitActivity(launched, POST);
            assertTrue(readActivity(launched, s -> s.kept));
            long keptId = finalPost.id();
            long postLength = finalPost.length();
            byte[] postDigest = finalPost.digest();
            android.util.Log.i(TAG, "direct mib=" + mib + " sourceBytes=" + capturedLength + " postBytes=" + postLength + " id=" + keptId);
            return new DirectCaptureSummary(capturedLength, capturedDigest, postLength, postDigest, keptId);
        } finally {
            finishAndWait(launched);
        }
    }

    /** Imports the exact bytes captured from the live browser and proves identical
     * source identity and identical SELECTED_POST bytes when making the same selection. */
    private void verifySameBytesViaImport(ActivityScenario<PrivateLibraryActivity> screen, int mib,
                                          DirectCaptureSummary direct, boolean reedited) throws Exception {
        run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-captured")));
        await(screen, CHOICE);
        var imported = read(screen, s -> s.original);
        assertEquals(direct.sourceLength(), imported.length());
        assertArrayEquals(direct.sourceDigest(), imported.digest());
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        run(screen, s -> {
            s.addRange(0, 0, LIVE_ALPHA.length());
            s.addImage(2);
            s.textChanged(0, (reedited ? "Direct re-edited " : "Direct edited ") + mib);
            s.move(1, 0);
            s.metadataChanged(0, "https://example.invalid/direct-" + mib);
            s.metadataChanged(1, "S4 author");
            s.metadataChanged(2, "2026-12-18");
            s.previewSelected();
        });
        await(screen, POST);
        var post = read(screen, s -> s.item);
        assertEquals(direct.postLength(), post.length());
        assertArrayEquals(direct.postDigest(), post.digest());
        assertQuadrantPixels(read(screen, s -> s.picture.bitmap));
        run(screen, PrivateLibrarySession::delete);
        await(screen, LIBRARY);
    }

    /** Extracts a small post from exact mib MiB fixture (s4-64 / s4-128), exercising
     * repeated image references, JPEG, reorder/edit/remove, on-demand frame trace, and Keep. */
    private long extractExactFixtureAndKeep(ActivityScenario<PrivateLibraryActivity> screen, int mib) throws Exception {
        run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-" + mib)));
        await(screen, CHOICE);
        var original = read(screen, s -> s.original);
        assertEquals((long) mib * MIB, original.length());
        assertArrayEquals(fixtureDigest(mib), original.digest());
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        var during = balance();
        long expectedTemp = (long) ExtractLargeFixture.markerPng().length
                + ExtractLargeFixture.jpeg().length + ExtractLargeFixture.unusedPng().length;
        long memoryPending = nonArchivePending();
        assertEquals(1, during.temporary());
        assertEquals(0, during.derivedReaders());
        assertEquals(expectedTemp, archiveTemporaryBytes());
        assertTrue("16 MiB walk workspace and 8 MiB prepare workspace must be released before SELECT, got " + memoryPending, memoryPending < 8L * MIB);
        assertEquals(memoryPending + original.length() + expectedTemp, during.pending());
        assertEquals(7, (int) read(screen, s -> s.draft.candidates().size()));

        var client = read(screen, s -> (OwnedLibraryClient) field(s, "client"));
        try (var trace = new Gate(client, Point.TRACE)) {
            run(screen, s -> {
                s.addRange(0, 0, ExtractLargeFixture.PARA_1.length());
                s.addImage(2); // cid:marker
                s.addImage(3); // https://example.invalid/marker.png (same part)
                s.addImage(4); // cid:photo (JPEG)
                s.textChanged(0, "Fixture edited " + mib);
                s.move(3, 0); // JPEG first
                s.remove(2); // Remove duplicate marker occurrence
                s.metadataChanged(0, "https://example.invalid/s4-" + mib);
                s.metadataChanged(1, "Fixture author");
                s.metadataChanged(2, "2026");
                s.previewSelected();
            });
            await(screen, POST);
            // markerPng (~40.4 KiB) + jpeg (~0.8 KiB) span frames 0 & 1; frame 2 holds ONLY unusedPng.
            assertTrue("Expected frame 0 read", trace.frames.contains(0));
            assertTrue("Expected frame 1 read", trace.frames.contains(1));
            assertFalse("Unselected image frame 2 must never be read", trace.frames.contains(2));
        }
        var post = read(screen, s -> s.item);
        assertEquals(0, balance().temporary());
        assertEquals(0, balance().derivedReaders());
        assertEquals(0, archiveTemporaryBytes());
        assertPostWireClean(post, ExtractLargeFixture.SENTINEL_FONT, ExtractLargeFixture.SENTINEL_PNG,
                ExtractLargeFixture.SENTINEL_MARKER_META, ExtractLargeFixture.PARA_2);
        // Record 0 = JPEG, Record 1 = text, Record 2 = marker PNG.
        assertCyanJpegPixels(read(screen, s -> s.picture.bitmap));
        run(screen, s -> s.turn(1));
        await(screen, POST);
        assertEquals("Fixture edited " + mib, read(screen, s -> s.description.records().get(1).text()));
        run(screen, s -> s.turn(2));
        await(screen, POST);
        assertQuadrantPixels(read(screen, s -> s.picture.bitmap));
        run(screen, PrivateLibrarySession::keep);
        await(screen, POST);
        assertTrue(read(screen, s -> s.kept));
        long id = post.id();
        run(screen, PrivateLibrarySession::backToLibrary);
        await(screen, LIBRARY);
        android.util.Log.i(TAG, "fixture mib=" + mib + " kept postBytes=" + post.length() + " id=" + id);
        return id;
    }

    /** Races cancel() on main right ahead of an already-completed worker's queued finish runnable. */
    private void cancelBehindQueuedFinish(ActivityScenario<PrivateLibraryActivity> screen,
                                          PrivateLibrarySession.State targetState,
                                          Consumer<PrivateLibrarySession> trigger) throws Exception {
        var main = new android.os.Handler(android.os.Looper.getMainLooper());
        var armed = new AtomicBoolean(true);
        var cancelScheduled = new CountDownLatch(1);
        var finishEnqueued = new CountDownLatch(1);
        var cancelDone = new CountDownLatch(1);
        var publishedTarget = new AtomicBoolean(false);
        var unexpectedNext = new AtomicReference<PrivateLibrarySession.State>();
        var session = read(screen, s -> s);
        PrivateLibrarySession.finishPostForTests = (next, enqueue) -> {
            if (next != targetState || !armed.compareAndSet(true, false)) {
                if (armed.get()) unexpectedNext.compareAndSet(null, next);
                enqueue.run();
                return;
            }
            main.post(() -> {
                cancelScheduled.countDown();
                try {
                    if (!finishEnqueued.await(10, TimeUnit.SECONDS)) return;
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    return;
                }
                session.cancel();
                cancelDone.countDown();
            });
            try {
                if (!cancelScheduled.await(10, TimeUnit.SECONDS)) {
                    enqueue.run();
                    finishEnqueued.countDown();
                    return;
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                enqueue.run();
                finishEnqueued.countDown();
                return;
            }
            enqueue.run();
            finishEnqueued.countDown();
        };
        try {
            var origObserver = new AtomicReference<Runnable>();
            Runnable guardObserver = () -> {
                if (!session.busy && session.state == targetState) publishedTarget.set(true);
                Runnable inner = origObserver.get();
                if (inner != null) inner.run();
            };
            inst.runOnMainSync(() -> {
                @SuppressWarnings("unchecked")
                var weak = (java.lang.ref.WeakReference<Runnable>) field(session, "observer");
                origObserver.set(weak == null ? null : weak.get());
                session.attach(guardObserver);
            });
            try {
                run(screen, trigger);
                assertTrue("Worker finish barrier was not reached for " + targetState
                                + " unexpectedNext=" + unexpectedNext.get(),
                        cancelDone.await(30, TimeUnit.SECONDS));
                await(screen, LIBRARY);
                assertFalse("Late cancel after worker completion must never publish " + targetState,
                        publishedTarget.get());
                assertEquals(Notice.CANCELLED, read(screen, s -> s.notice));
                assertNull(read(screen, s -> s.draft));
                assertNull(read(screen, s -> s.item));
                assertNull(read(screen, s -> s.original));
                assertNull(read(screen, s -> s.picture));
                assertNull(read(screen, s -> s.reedit));
            } finally {
                inst.runOnMainSync(() -> {
                    Runnable inner = origObserver.get();
                    if (inner != null) session.attach(inner);
                });
                // Keep guardObserver strongly reachable until detached.
                assertNotNull(guardObserver);
            }
        } finally {
            PrivateLibrarySession.finishPostForTests = null;
        }
    }

    /** Races cancel() on main right ahead of a committed worker's queued finish runnable and
     * verifies the confirmed irreversible outcome is preserved without false cancellation or replay. */
    private void cancelBehindCommittedFinish(ActivityScenario<PrivateLibraryActivity> screen,
                                             PrivateLibrarySession.State targetState,
                                             Consumer<PrivateLibrarySession> trigger) throws Exception {
        var main = new android.os.Handler(android.os.Looper.getMainLooper());
        var armed = new AtomicBoolean(true);
        var cancelScheduled = new CountDownLatch(1);
        var finishEnqueued = new CountDownLatch(1);
        var cancelDone = new CountDownLatch(1);
        var unexpectedNext = new AtomicReference<PrivateLibrarySession.State>();
        var session = read(screen, s -> s);
        PrivateLibrarySession.finishPostForTests = (next, enqueue) -> {
            if (next != targetState || !armed.compareAndSet(true, false)) {
                if (armed.get()) unexpectedNext.compareAndSet(null, next);
                enqueue.run();
                return;
            }
            main.post(() -> {
                cancelScheduled.countDown();
                try {
                    if (!finishEnqueued.await(10, TimeUnit.SECONDS)) return;
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    return;
                }
                session.cancel();
                cancelDone.countDown();
            });
            try {
                if (!cancelScheduled.await(10, TimeUnit.SECONDS)) {
                    enqueue.run();
                    finishEnqueued.countDown();
                    return;
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                enqueue.run();
                finishEnqueued.countDown();
                return;
            }
            enqueue.run();
            finishEnqueued.countDown();
        };
        try {
            run(screen, trigger);
            assertTrue("Committed finish barrier was not reached for " + targetState
                            + " unexpectedNext=" + unexpectedNext.get(),
                    cancelDone.await(30, TimeUnit.SECONDS));
            await(screen, targetState);
            assertEquals(Notice.NONE, read(screen, s -> s.notice));
            assertFalse("Committed outcome must not remain cancelling", read(screen, PrivateLibrarySession::cancelling));
        } finally {
            PrivateLibrarySession.finishPostForTests = null;
        }
    }

    private android.os.Bundle awaitSingleExportClosed(android.content.ContentResolver testResolver,
                                                      long expectedLength, String expectedSha) {
        long closeDeadline = SystemClock.uptimeMillis() + 5_000L;
        android.os.Bundle exportStatus = null;
        while (SystemClock.uptimeMillis() < closeDeadline) {
            exportStatus = testResolver.call(LiveExportProvider.tree(), "status", null, null);
            if (exportStatus != null && exportStatus.getInt("closed") >= 1) break;
            SystemClock.sleep(30);
        }
        assertNotNull(exportStatus);
        assertEquals(1, exportStatus.getInt("created"));
        assertEquals(1, exportStatus.getInt("opened"));
        assertEquals(1, exportStatus.getInt("closed"));
        assertEquals(expectedLength, exportStatus.getLong("length"));
        assertEquals(expectedSha, exportStatus.getString("sha256"));
        return exportStatus;
    }

    private void awaitLibraryUiReady(ActivityScenario<PrivateLibraryActivity> screen) {
        long deadline = SystemClock.uptimeMillis() + 5_000L;
        var ready = new AtomicBoolean(false);
        var lastUi = new AtomicReference<String>("");
        while (SystemClock.uptimeMillis() < deadline && !ready.get()) {
            BoundedActivityAction.onActivity(screen, a -> {
                String ui = visibleText(a.findViewById(R.id.library_rows));
                lastUi.set(ui);
                android.view.View importRow = a.findViewById(R.id.library_import);
                if (ui.contains(a.getString(R.string.library_catalog_empty))
                        && importRow != null && importRow.isShown() && importRow.isEnabled()) {
                    ready.set(true);
                }
            });
            if (!ready.get()) SystemClock.sleep(50);
        }
        assertTrue("Library screen did not render usable empty-library UI: " + lastUi.get(), ready.get());
    }

    private void awaitSavedOpaqueUiAndExerciseActions(ActivityScenario<PrivateLibraryActivity> screen) {
        long textDeadline = SystemClock.uptimeMillis() + 5_000L;
        var sawSaved = new AtomicBoolean(false);
        var lastUi = new AtomicReference<String>("");
        while (SystemClock.uptimeMillis() < textDeadline && !sawSaved.get()) {
            BoundedActivityAction.onActivity(screen, a -> {
                String ui = visibleText(a.findViewById(R.id.library_rows));
                lastUi.set(ui);
                if (ui.contains(a.getString(R.string.live_saved))) sawSaved.set(true);
            });
            if (!sawSaved.get()) SystemClock.sleep(50);
        }
        assertTrue("Saved success text missing on OPAQUE screen: " + lastUi.get(), sawSaved.get());

        long actionDeadline = SystemClock.uptimeMillis() + 5_000L;
        var clicked = new AtomicBoolean(false);
        while (SystemClock.uptimeMillis() < actionDeadline && !clicked.get()) {
            BoundedActivityAction.onActivity(screen, a -> {
                android.view.View save = a.findViewById(R.id.live_save);
                android.view.View send = a.findViewById(R.id.live_send);
                android.view.View discard = a.findViewById(R.id.library_delete);
                if (save != null && save.isShown() && save.isEnabled()
                        && send != null && send.isShown() && send.isEnabled()
                        && discard != null && discard.isShown() && discard.isEnabled()) {
                    assertTrue("Pending Send action must be clickable after committed export", send.performClick());
                    clicked.set(true);
                    return;
                }
                androidx.recyclerview.widget.RecyclerView rows = a.findViewById(R.id.library_rows);
                if (rows != null && rows.getAdapter() != null && rows.getAdapter().getItemCount() > 1) {
                    rows.scrollToPosition(rows.getAdapter().getItemCount() - 1);
                }
            });
            if (!clicked.get()) SystemClock.sleep(50);
        }
        assertTrue("Usable pending OPAQUE actions (save/send/delete) missing after committed export", clicked.get());
        await(screen, LIVE);
        run(screen, PrivateLibrarySession::leaveLive);
        await(screen, OPAQUE);
        assertTrue("Returning from Send setup must keep opaqueSaved()", read(screen, PrivateLibrarySession::opaqueSaved));
    }

    private static String visibleText(android.view.View view) {
        if (view instanceof android.widget.TextView text) {
            return text.getText().toString()
                    .replace(String.valueOf(crypto.crab.app.purl.utils.DisplayBreaks.ZWSP), "")
                    .replace(String.valueOf(crypto.crab.app.purl.utils.DisplayBreaks.WJ), "")
                    .replace(crypto.crab.app.purl.utils.DisplayBreaks.NBSP, ' ');
        }
        var joined = new StringBuilder();
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) joined.append(visibleText(group.getChildAt(i))).append('\n');
        }
        return joined.toString();
    }

    /** Exercises near-ceiling inline data: image on 64/128 profiles: backing capacity, charges, success, and cancel. */
    private void verifyNearCeilingInlineAndCancel(ActivityScenario<PrivateLibraryActivity> screen,
                                                  Balance emptyBaseline) throws Exception {
        assertSettledEmptyLibrary(emptyBaseline);
        var beforeInline = balance();
        run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-inline-near")));
        await(screen, CHOICE);
        long origLen = read(screen, s -> s.original.length());
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        var during = balance();
        long memPending = nonArchivePending();
        long memDelta = memPending - beforeInline.pending();
        assertEquals(0, during.temporary());
        assertEquals(0, archiveTemporaryBytes());
        assertEquals(0, during.derivedReaders());
        assertTrue("Inline near-ceiling retained memory delta expected ~2.43 MiB (512 KiB raw + 512 KiB base + 1.5M inline), got " + memDelta,
                memDelta >= 2_500_000L && memDelta <= 2_650_000L);
        assertEquals(memPending + origLen, during.pending());
        run(screen, s -> { s.addImage(1); s.previewSelected(); });
        await(screen, POST);
        var b = read(screen, s -> s.picture.bitmap);
        assertEquals(2, b.getWidth()); assertEquals(2, b.getHeight());
        assertEquals(Color.RED, b.getPixel(0, 0)); assertEquals(Color.WHITE, b.getPixel(1, 1));
        assertEquals(0, balance().temporary());
        assertEquals(0, balance().derivedReaders());
        run(screen, PrivateLibrarySession::backToLibrary);
        await(screen, LIBRARY);
        assertSettledEmptyLibrary(emptyBaseline);
        var settledBaseline = balance();
        clean(0);

        run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-inline-near")));
        await(screen, CHOICE);
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        run(screen, s -> s.addImage(1));
        cancelBehindQueuedFinish(screen, POST, PrivateLibrarySession::previewSelected);
        assertSettledEmptyLibrary(settledBaseline);
        assertEquals(settledBaseline, balance());
        clean(0);
    }

    /** Exercises production 16 MiB post overflow (repeated image -> Notice.POST_LIMIT, retained draft,
     * recovery by removing records) and exact 16,777,216 vs 16,777,217 boundary with zero leaks. */
    private void verifyProductionPostOverflowAndExactBoundary(ActivityScenario<PrivateLibraryActivity> screen,
                                                              Balance emptyBaseline) throws Exception {
        run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-overflow")));
        await(screen, CHOICE);
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        var selectBalance = balance();
        assertEquals(1, selectBalance.temporary());
        assertEquals(0, selectBalance.derivedReaders());

        run(screen, s -> s.addImage(1));
        int bigLen = read(screen, s -> s.draft.sourceLength(s.draft.snapshot(), 0));
        int fitBase = (int) (16_470_000L / bigLen);
        int overflowCount = Math.min(6, (int) (SelectedPostCodec.MAX_PACKAGE_BYTES / bigLen) + 1);
        assertTrue("Expected overflowCount > fitBase, bigLen=" + bigLen, overflowCount > fitBase);
        run(screen, s -> {
            for (int c = 2; c <= overflowCount; c++) s.addImage(c);
            s.previewSelected();
        });
        await(screen, SELECT);
        assertEquals(Notice.POST_LIMIT, read(screen, s -> s.notice));
        assertNotNull(read(screen, s -> s.draft));
        assertEquals(overflowCount, (int) read(screen, s -> s.draft.count()));
        assertRetiredWorker();
        assertEquals(selectBalance, balance());

        // Remove overflowing repeated image(s) to recover to POST.
        run(screen, s -> {
            while (s.draft.count() > fitBase) s.remove(s.draft.count() - 1);
            s.previewSelected();
        });
        await(screen, POST);
        assertEquals(Notice.NONE, read(screen, s -> s.notice));
        assertEquals(0, balance().temporary());
        assertEquals(0, balance().derivedReaders());

        // Re-edit, add tuned helper image (candidate 7), and measure exact post length under 16 MiB.
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        run(screen, s -> { s.addImage(7); s.previewSelected(); });
        await(screen, POST);
        long basePostLen = read(screen, s -> s.item.length());
        assertTrue("Base post must sit cleanly below 16 MiB: " + basePostLen,
                basePostLen > 16_000_000L && basePostLen < SelectedPostCodec.MAX_PACKAGE_BYTES);
        int gap = (int) (SelectedPostCodec.MAX_PACKAGE_BYTES - basePostLen);
        assertTrue("Unexpected gap to 16 MiB boundary: " + gap,
                gap >= 16 && gap <= SelectedPostCodec.MAX_TOTAL_TEXT_BYTES - 64);

        // Re-edit, pad with text records to exact 16 MiB + 1 -> Notice.POST_LIMIT, draft retained, zero leaks.
        run(screen, PrivateLibrarySession::selectSaved);
        await(screen, SELECT);
        var boundarySelectBalance = balance();
        assertEquals(selectBalance, boundarySelectBalance);
        int remaining = gap + 1;
        int lastTextIndex = -1;
        int lastTextLen = 0;
        while (remaining > 0) {
            int textLen;
            if (remaining <= 32_008) textLen = remaining - 8;
            else if (remaining - 32_008 < 16) textLen = 16_000;
            else textLen = 32_000;
            assertTrue("Text record out of bounds: " + textLen,
                    textLen >= 2 && textLen <= SelectedPostCodec.MAX_TEXT_BYTES);
            final String payload = "a".repeat(textLen);
            run(screen, s -> {
                int idx = s.draft.count();
                s.addRange(0, 0, 1);
                assertTrue(s.textChanged(idx, payload));
            });
            lastTextIndex = read(screen, s -> s.draft.count() - 1);
            lastTextLen = textLen;
            remaining -= (8 + textLen);
        }
        run(screen, PrivateLibrarySession::previewSelected);
        await(screen, SELECT);
        assertEquals(Notice.POST_LIMIT, read(screen, s -> s.notice));
        assertNotNull(read(screen, s -> s.draft));
        assertRetiredWorker();
        assertEquals(boundarySelectBalance, balance());

        // Trim 1 byte -> exact 16,777,216 bytes succeeds and decodes cleanly.
        final int trimIdx = lastTextIndex;
        final String trimmed = "a".repeat(lastTextLen - 1);
        run(screen, s -> {
            assertTrue(s.textChanged(trimIdx, trimmed));
            s.previewSelected();
        });
        await(screen, POST);
        assertEquals(Notice.NONE, read(screen, s -> s.notice));
        var exactPost = read(screen, s -> s.item);
        assertEquals(SelectedPostCodec.MAX_PACKAGE_BYTES, exactPost.length());
        assertEquals(0, balance().temporary());
        assertEquals(0, balance().derivedReaders());
        assertPostWireClean(exactPost);

        run(screen, PrivateLibrarySession::backToLibrary);
        await(screen, LIBRARY);
        assertSettledEmptyLibrary(emptyBaseline);
        assertEquals(emptyBaseline, balance());
        clean(0);
    }

    /** Direct browser capture (combined SELECT_STORE path) refuses malformed and repeated MIME-Version cleanly. */
    private void verifyDirectCaptureRefusesMimeVersion() throws Exception {
        for (boolean repeated : new boolean[]{false, true}) {
            byte[] badMht = ExtractLargeFixture.mimeVersionMht(repeated);
            var writeOk = new AtomicBoolean(false);
            var observedDeadline = new AtomicReference<DirectExtractionDeadline>();
            var mimeMonitor = inst.addMonitor(PrivateLibraryActivity.class.getName(), null, false);
            WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
                var writer = new Thread(() -> {
                    boolean ok = false;
                    try (OutputStream out = path.startsWith("content://")
                            ? context.getContentResolver().openOutputStream(android.net.Uri.parse(path), "wt")
                            : new java.io.FileOutputStream(path)) {
                        assertNotNull(out);
                        out.write(badMht);
                        out.flush();
                        ok = true;
                    } catch (Throwable ignored) {}
                    writeOk.set(ok);
                    final String delivered = ok ? path : null;
                    new android.os.Handler(android.os.Looper.getMainLooper())
                            .post(() -> callback.onReceiveValue(delivered));
                }, "s4-mime-fixture");
                writer.setDaemon(true);
                writer.start();
            };
            try (var web = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONLINE));
                 var finish = BoundedActivityAction.finishBeforeClose(web)) {
                awaitLiveLoaded(web);
                BoundedActivityAction.onActivity(web, a -> {
                    assertTrue(a.findViewById(R.id.add_address).performClick());
                    var dialog = (Dialog) field(a, "dialog");
                    assertNotNull(dialog);
                    assertTrue(dialog.findViewById(R.id.dialog_extract_selected).performClick());
                    var job = field(a, "archiveJob");
                    assertNotNull(job);
                    observedDeadline.set((DirectExtractionDeadline) field(job, "deadline"));
                });
                long waitDone = SystemClock.uptimeMillis() + 20_000L;
                while (SystemClock.uptimeMillis() < waitDone) {
                    var cleared = new AtomicReference<Boolean>(false);
                    BoundedActivityAction.onActivity(web, a -> cleared.set(field(a, "archiveJob") == null));
                    if (Boolean.TRUE.equals(cleared.get())) break;
                    SystemClock.sleep(50);
                }
                assertTrue("MIME-Version fixture stream write failed (repeated=" + repeated + ")", writeOk.get());
                assertNotNull(observedDeadline.get());
                assertTrue("Receipt must seal and enter Phase 2 before SELECT_STORE refuses MIME-Version",
                        observedDeadline.get().preparationElapsedMs() >= 0L);
                var unexpected = (PrivateLibraryActivity) mimeMonitor.waitForActivityWithTimeout(500);
                if (unexpected != null) {
                    try { finishAndWait(unexpected); } catch (Throwable ignored) {}
                    fail("Malformed/repeated MIME-Version direct capture must never publish PrivateLibraryActivity (repeated=" + repeated + ")");
                }
                BoundedActivityAction.onActivity(web, a -> {
                    assertNull(field(a, "archiveJob"));
                    var dlg = (Dialog) field(a, "dialog");
                    assertNotNull(dlg);
                    assertTrue(dlg.isShowing());
                });
            } finally {
                var leaked = (PrivateLibraryActivity) mimeMonitor.getLastActivity();
                if (leaked != null && !leaked.isDestroyed()) {
                    try { finishAndWait(leaked); } catch (Throwable ignored) {}
                }
                inst.removeMonitor(mimeMonitor);
                WebViewExportActivity.archiveCaptureInvokerForTests = null;
            }
            awaitOwnerRetired();
            clean(0);
        }
    }

    @Test public void ordinary16() throws Exception {
        assertEquals(64 * MIB, ArchiveLimits.current().inputBytes);
        assertEmptyLibraryStart();
        var direct = runDirectCaptureFlow(16, false);
        clean(1);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertEquals(1, (int) read(screen, s -> s.items.size()));
            var kept = read(screen, s -> s.items.get(0));
            assertEquals(direct.keptId(), kept.id());
            run(screen, s -> s.open(kept));
            await(screen, POST);
            assertQuadrantPixels(read(screen, s -> s.picture.bitmap));
            run(screen, PrivateLibrarySession::delete);
            await(screen, LIBRARY);
            clean(0);
            verifySameBytesViaImport(screen, 16, direct, false);
            clean(0);
            var emptyBaseline = balance();
            assertSettledEmptyLibrary(emptyBaseline);
            // 4 MiB ordinary image: single-copy backing capacity, charges, success, and late cancellation.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-4m-ok")));
            await(screen, CHOICE);
            long orig4m = read(screen, s -> s.original.length());
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            var during4m = balance();
            long mem4m = nonArchivePending();
            long mem4mDelta = mem4m - emptyBaseline.pending();
            assertEquals(1, during4m.temporary());
            assertEquals(4L * MIB, archiveTemporaryBytes());
            assertEquals(0, during4m.derivedReaders());
            assertTrue("Selection must release walk and preparation workspace", mem4mDelta < 8L * MIB);
            assertEquals(mem4m + orig4m + archiveTemporaryBytes(), during4m.pending());
            run(screen, s -> { s.addImage(1); s.previewSelected(); });
            await(screen, POST);
            var b4m = read(screen, s -> s.picture.bitmap);
            assertEquals(2, b4m.getWidth()); assertEquals(2, b4m.getHeight());
            assertEquals(Color.RED, b4m.getPixel(0, 0)); assertEquals(Color.WHITE, b4m.getPixel(1, 1));
            run(screen, PrivateLibrarySession::backToLibrary);
            await(screen, LIBRARY);
            assertSettledEmptyLibrary(emptyBaseline);
            assertEquals(emptyBaseline, balance());
            clean(0);

            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-4m-ok")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> s.addImage(1));
            cancelBehindQueuedFinish(screen, POST, PrivateLibrarySession::previewSelected);
            assertSettledEmptyLibrary(emptyBaseline);
            assertEquals(emptyBaseline, balance());
            clean(0);
        }
    }

    @Test @IsolatedTorProbe public void seed128() throws Exception { seedExact(128); }
    @Test @IsolatedTorProbe public void a13Seed64() throws Exception { seedExact(64); }
    private void seedExact(int mib) throws Exception {
        profile(mib);
        assertEmptyLibraryStart();
        var direct = runDirectCaptureFlow(mib, true);
        clean(1);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertEquals(1, (int) read(screen, s -> s.items.size()));
            verifySameBytesViaImport(screen, mib, direct, true);
            clean(1);
            extractExactFixtureAndKeep(screen, mib);
            clean(2);
            // Boundary controls on both profiles: 4 MiB ok, 4 MiB + 1 refused, 512 ok, 513 refused.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-4m-ok")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> { s.addImage(1); s.previewSelected(); });
            await(screen, POST);
            var b = read(screen, s -> s.picture.bitmap);
            assertEquals(2, b.getWidth()); assertEquals(2, b.getHeight());
            assertEquals(Color.RED, b.getPixel(0, 0)); assertEquals(Color.WHITE, b.getPixel(1, 1));
            run(screen, PrivateLibrarySession::backToLibrary);
            await(screen, LIBRARY);
            clean(2);

            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-4m-over")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, CHOICE);
            assertEquals(Notice.ARCHIVE_LIMIT, read(screen, s -> s.notice));
            run(screen, PrivateLibrarySession::backToLibrary);
            await(screen, LIBRARY);
            clean(2);

            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-512")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            assertEquals(512, (int) read(screen, s -> s.draft.candidates().size()));
            run(screen, PrivateLibrarySession::backToLibrary);
            await(screen, LIBRARY);
            clean(2);

            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-513")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, CHOICE);
            assertEquals(Notice.ARCHIVE_ITEMS, read(screen, s -> s.notice));
            run(screen, PrivateLibrarySession::backToLibrary);
            await(screen, LIBRARY);
            clean(2);
            android.util.Log.i(TAG, "seed"+mib+" complete with 2 kept posts ready for cold reopen");
        }
    }

    @Test @IsolatedTorProbe public void cold64() throws Exception { coldExact(128, 64); }
    @Test @IsolatedTorProbe public void a13Cold64() throws Exception { coldExact(64, 64); }
    @Test @IsolatedTorProbe public void a13Cold128() throws Exception { coldExact(128, 128); }
    private void coldExact(int stored, int active) throws Exception {
        profile(active);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            var items = read(screen, s -> s.items);
            assertEquals(2, items.size());
            assertEquals(13, balance().version());
            int seenDirect = 0, seenFixture = 0;
            for (var kept : items) {
                assertEquals(OwnedLibraryClient.Kind.SELECTED_POST, kept.kind());
                run(screen, s -> s.open(kept));
                await(screen, POST);
                var desc = read(screen, s -> s.description);
                if (("https://example.invalid/direct-"+stored).equals(desc.source())) {
                    seenDirect++;
                    assertQuadrantPixels(read(screen, s -> s.picture.bitmap));
                    run(screen, s -> s.turn(1));
                    await(screen, POST);
                    assertEquals("Direct re-edited "+stored, read(screen, s -> s.description.records().get(1).text()));
                } else {
                    assertEquals("https://example.invalid/s4-"+stored, desc.source());
                    seenFixture++;
                    assertCyanJpegPixels(read(screen, s -> s.picture.bitmap));
                    run(screen, s -> s.turn(2));
                    await(screen, POST);
                    assertQuadrantPixels(read(screen, s -> s.picture.bitmap));
                }
                if (active == 128) run(screen, PrivateLibrarySession::backToLibrary);
                else run(screen, PrivateLibrarySession::delete);
                await(screen, LIBRARY);
            }
            assertEquals(1, seenDirect);
            assertEquals(1, seenFixture);
            if (active == 128) { clean(2); return; }
            clean(0);
        }
        awaitOwnerRetired();

        // 64 MiB direct browser capture + cold reopen + same bytes via import.
        var direct64 = runDirectCaptureFlow(64, false);
        clean(1);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertEquals(1, (int) read(screen, s -> s.items.size()));
            var kept = read(screen, s -> s.items.get(0));
            assertEquals(direct64.keptId(), kept.id());
            run(screen, s -> s.open(kept));
            await(screen, POST);
            assertQuadrantPixels(read(screen, s -> s.picture.bitmap));
            run(screen, PrivateLibrarySession::delete);
            await(screen, LIBRARY);
            clean(0);

            verifySameBytesViaImport(screen, 64, direct64, false);
            clean(0);

            // 64 MiB + 1 refused, exact 64 MiB extracted, kept, reopened, and deleted.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-over")));
            await(screen, LIBRARY);
            assertEquals(Notice.ARCHIVE_SIZE, read(screen, s -> s.notice));
            clean(0);

            long id64 = extractExactFixtureAndKeep(screen, 64);
            clean(1);
            var item64 = read(screen, s -> s.items.get(0));
            assertEquals(id64, item64.id());
            run(screen, s -> s.open(item64));
            await(screen, POST);
            assertCyanJpegPixels(read(screen, s -> s.picture.bitmap));
            run(screen, PrivateLibrarySession::delete);
            await(screen, LIBRARY);
            assertTrue(read(screen, s -> s.items.isEmpty() && s.status.kept() == 0 && s.status.tombstones() == 0));
            clean(0);
            verifyNearCeilingInlineAndCancel(screen, balance());
        }
    }

    @Test @IsolatedTorProbe public void faults128() throws Exception { faultsExact(128); }
    @Test @IsolatedTorProbe public void a13Faults64() throws Exception { faultsExact(64); }
    private void faultsExact(int mib) throws Exception {
        profile(mib);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertTrue("Library must be empty at test start", read(screen, s -> s.items.isEmpty()));
            clean(0);
            var emptyBaseline = balance();
            assertSettledEmptyLibrary(emptyBaseline);
            long initialSourcePool = sourcePoolBytes();
            var client = read(screen, s -> (OwnedLibraryClient) field(s, "client"));
            for (var point : new Point[]{Point.SELECT_OPEN, Point.INDEX}) {
                run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
                await(screen, CHOICE);
                try (var gate = new Gate(client, point)) {
                    run(screen, PrivateLibrarySession::selectSaved);
                    gate.await();
                    run(screen, PrivateLibrarySession::cancel);
                    gate.cancellation();
                    gate.release();
                    await(screen, LIBRARY);
                    assertEquals(Notice.CANCELLED, read(screen, s -> s.notice));
                    assertSettledEmptyLibrary(emptyBaseline);
                    assertEquals(emptyBaseline, balance());
                    clean(0);
                    android.util.Log.i(TAG, "cancelled delayed Binder " + point + " -> LIBRARY " + emptyBaseline);
                }
            }
            // Cancel during on-demand RAW_FRAME copy inside previewSelected():
            // must drain the derived reader before clearPending() settles back to LIBRARY.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            assertEquals(1, balance().temporary());
            assertEquals(0, balance().derivedReaders());
            run(screen, s -> s.addImage(2));
            try (var gate = new Gate(client, Point.FRAME)) {
                run(screen, PrivateLibrarySession::previewSelected);
                gate.await();
                run(screen, PrivateLibrarySession::cancel);
                gate.release();
                gate.assertDrained();
                await(screen, LIBRARY);
                assertEquals(Notice.CANCELLED, read(screen, s -> s.notice));
                assertSettledEmptyLibrary(emptyBaseline);
                assertEquals(emptyBaseline, balance());
                clean(0);
                android.util.Log.i(TAG, "cancelled delayed Binder FRAME during previewSelected -> drained & LIBRARY " + emptyBaseline);
            }
            // Late cancel after worker completion before queued main publication: import selection, preview, re-edit.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            cancelBehindQueuedFinish(screen, SELECT, PrivateLibrarySession::selectSaved);
            assertSettledEmptyLibrary(emptyBaseline);
            assertEquals(emptyBaseline, balance());
            clean(0);

            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> s.addImage(2));
            cancelBehindQueuedFinish(screen, POST, PrivateLibrarySession::previewSelected);
            // First completed previewSelected() invokes SOURCE_OPEN -> OwnedContentService.ensureSourcePool(),
            // which lazily reserves the one-time process-lifetime TRANSFER_COPY sourcePool (SOURCE_POOL_BYTES).
            assertSettledEmptyLibrary(emptyBaseline);
            assertEquals(SOURCE_POOL_BYTES, sourcePoolBytes());
            var warmedBaseline = balance();
            assertEquals(emptyBaseline.pending() + (SOURCE_POOL_BYTES - initialSourcePool), warmedBaseline.pending());
            clean(0);

            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> { s.addImage(2); s.previewSelected(); });
            await(screen, POST);
            cancelBehindQueuedFinish(screen, SELECT, PrivateLibrarySession::selectSaved);
            assertSettledEmptyLibrary(warmedBaseline);
            assertEquals(warmedBaseline, balance());
            clean(0);

            // Near-ceiling inline data: image on 128 profile (bounded scrubbed chunks, charges, and cancellation).
            verifyNearCeilingInlineAndCancel(screen, warmedBaseline);

            // Malformed (2.0) and repeated (1.0 twice) MIME-Version refused on import path with zero leaks.
            for (String path : new String[]{"s4-mime-bad", "s4-mime-dup"}) {
                run(screen, s -> s.importSaved(ArchiveTransferProvider.uri(path)));
                await(screen, LIBRARY);
                assertEquals(Notice.SOURCE, read(screen, s -> s.notice));
                assertSettledEmptyLibrary(warmedBaseline);
                assertEquals(warmedBaseline, balance());
                clean(0);
            }

            // Production 16 MiB post overflow, retained draft recovery, and exact 16 MiB / 16 MiB + 1 boundary.
            verifyProductionPostOverflowAndExactBoundary(screen, warmedBaseline);

            // Confirmed Delete late-cancel barrier: preserves deletion cleanly without false Notice.CANCELLED or replay.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> { s.addImage(2); s.previewSelected(); });
            await(screen, POST);
            run(screen, PrivateLibrarySession::keep);
            await(screen, POST);
            assertEquals(1, (int) read(screen, s -> s.items.size()));
            long keptId = read(screen, s -> s.item.id());
            cancelBehindCommittedFinish(screen, LIBRARY, PrivateLibrarySession::delete);
            assertTrue("Confirmed delete must remove kept item " + keptId, read(screen, s -> s.items.isEmpty()));
            assertSettledEmptyLibrary(warmedBaseline);
            assertEquals(warmedBaseline, balance());
            clean(0);

            // Post-commit, pre-sampling MEMORY_END cancel during Delete: cancel writes CLOSING while
            // descriptionMemory.close() reply is held after LIBRARY_DELETE; worker-local destination returns LIBRARY.
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> { s.addRange(0, 0, ExtractLargeFixture.PARA_1.length()); s.previewSelected(); });
            await(screen, POST);
            assertNull("Text-only record 0 must have no picture so first MEMORY_END is post-delete", read(screen, s -> s.picture));
            run(screen, PrivateLibrarySession::keep);
            await(screen, POST);
            assertEquals(1, (int) read(screen, s -> s.items.size()));
            long keptDeleteId = read(screen, s -> s.item.id());
            try (var gate = new Gate(client, Point.MEMORY_END)) {
                run(screen, PrivateLibrarySession::delete);
                gate.await();
                assertEquals("LIBRARY_DELETE must commit before MEMORY_END is held", 1, gate.deletes);
                assertTrue("Delete must remain busy while MEMORY_END reply is held", read(screen, s -> s.busy));
                run(screen, PrivateLibrarySession::cancel);
                assertEquals("Cancel during delete MEMORY_END must write CLOSING before sampling",
                        CLOSING, read(screen, s -> s.state));
                assertTrue(read(screen, s -> s.busy && s.cancelling()));
                gate.release();
                await(screen, LIBRARY);
                assertEquals("Committed delete must not replay", 1, gate.deletes);
            }
            assertEquals(Notice.NONE, read(screen, s -> s.notice));
            assertFalse("Committed delete must not remain cancelling", read(screen, PrivateLibrarySession::cancelling));
            assertTrue("Committed delete must remove kept item " + keptDeleteId, read(screen, s -> s.items.isEmpty()));
            assertTrue(read(screen, s -> s.status != null && s.status.kept() == 0 && s.status.tombstones() == 0));
            awaitLibraryUiReady(screen);
            assertSettledEmptyLibrary(warmedBaseline);
            assertEquals(warmedBaseline, balance());
            clean(0);

            // Confirmed OPAQUE export late-cancel barriers (queued finish + post-commit pre-sampling MEMORY_END)
            // plus retained active blocked-provider cancellation (Notice.COPY_CANCELLED, opaqueSaved == false).
            var testResolver = inst.getContext().getContentResolver();
            context.getContentResolver().call(ArchiveTransferProvider.uri("import"), "grant-live-export", null, null);
            testResolver.call(LiveExportProvider.tree(), "reset", null, null);
            try {
                run(screen, s -> s.importFile(ArchiveTransferProvider.uri("post")));
                await(screen, LIVE);
                run(screen, PrivateLibrarySession::leaveLive);
                await(screen, OPAQUE);
                var opaque = read(screen, s -> s.item);
                assertNotNull(opaque);
                String expectedSha = crypto.crab.app.purl.DeviceTestDigest.hex(opaque.digest());

                cancelBehindCommittedFinish(screen, OPAQUE, s -> s.exportOpaque(LiveExportProvider.tree()));
                assertTrue("Committed OPAQUE copy must preserve opaqueSaved()", read(screen, PrivateLibrarySession::opaqueSaved));
                awaitSingleExportClosed(testResolver, opaque.length(), expectedSha);

                // Post-commit, pre-sampling MEMORY_END cancel during exportOpaque:
                // hold successful LIBRARY_MEMORY_END reply after exact provider write/close, cancel on main, release.
                testResolver.call(LiveExportProvider.tree(), "reset", null, null);
                try (var gate = new Gate(client, Point.MEMORY_END)) {
                    run(screen, s -> s.exportOpaque(LiveExportProvider.tree()));
                    gate.await();
                    awaitSingleExportClosed(testResolver, opaque.length(), expectedSha);
                    assertTrue("Export must remain busy while MEMORY_END reply is held", read(screen, s -> s.busy));
                    run(screen, PrivateLibrarySession::cancel);
                    assertEquals("Cancel during export MEMORY_END must write CLOSING before sampling",
                            CLOSING, read(screen, s -> s.state));
                    assertTrue(read(screen, s -> s.busy && s.cancelling()));
                    gate.release();
                    await(screen, OPAQUE);
                }
                assertEquals(Notice.NONE, read(screen, s -> s.notice));
                assertFalse("Committed OPAQUE copy must not remain cancelling", read(screen, PrivateLibrarySession::cancelling));
                assertTrue("Committed OPAQUE copy must preserve opaqueSaved()", read(screen, PrivateLibrarySession::opaqueSaved));
                awaitSavedOpaqueUiAndExerciseActions(screen);
                awaitSingleExportClosed(testResolver, opaque.length(), expectedSha);

                // Active cancellation while provider is blocked in openDocument must still cancel with COPY_CANCELLED.
                testResolver.call(LiveExportProvider.tree(), "reset", null, null);
                testResolver.call(LiveExportProvider.tree(), "block", null, null);
                run(screen, s -> s.exportOpaque(LiveExportProvider.tree()));
                long blockDeadline = SystemClock.uptimeMillis() + 15_000L;
                while (SystemClock.uptimeMillis() < blockDeadline) {
                    var st = testResolver.call(LiveExportProvider.tree(), "status", null, null);
                    if (st != null && st.getInt("opened") >= 1) break;
                    SystemClock.sleep(30);
                }
                assertEquals(1, testResolver.call(LiveExportProvider.tree(), "status", null, null).getInt("opened"));
                run(screen, PrivateLibrarySession::cancel);
                assertTrue("Active blocked export must remain busy until provider unblocks", read(screen, s -> s.busy));
                testResolver.call(LiveExportProvider.tree(), "release", null, null);
                await(screen, OPAQUE);
                assertEquals(Notice.COPY_CANCELLED, read(screen, s -> s.notice));
                assertFalse("Cancelled export must not report opaqueSaved()", read(screen, PrivateLibrarySession::opaqueSaved));
                var cancelledStatus = testResolver.call(LiveExportProvider.tree(), "status", null, null);
                assertEquals(1, cancelledStatus.getInt("created"));
                assertEquals(1, cancelledStatus.getInt("opened"));
                assertEquals(0L, cancelledStatus.getLong("length"));

                run(screen, PrivateLibrarySession::delete);
                await(screen, LIBRARY);
                assertSettledEmptyLibrary(warmedBaseline);
                assertEquals(warmedBaseline, balance());
                clean(0);
            } finally {
                testResolver.call(LiveExportProvider.tree(), "reset", null, null);
                context.getContentResolver().call(ArchiveTransferProvider.uri("import"), "revoke-live-export", null, null);
            }
        }
        awaitOwnerRetired();

        // Direct browser capture cancellation mid-capture leaves zero leaked owners/files.
        prepareLiveBrowserFixture(16);
        var dispatched = new CountDownLatch(1);
        var heldCallback = new AtomicReference<android.webkit.ValueCallback<String>>();
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            heldCallback.set(callback);
            dispatched.countDown();
        };
        try (var web = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONLINE));
             var finish = BoundedActivityAction.finishBeforeClose(web)) {
            awaitLiveLoaded(web);
            BoundedActivityAction.onActivity(web, a -> {
                assertTrue(a.findViewById(R.id.add_address).performClick());
                var dialog = (Dialog) field(a, "dialog");
                assertNotNull(dialog);
                assertTrue(dialog.findViewById(R.id.dialog_extract_selected).performClick());
            });
            assertTrue("Held capture was not dispatched", dispatched.await(15, TimeUnit.SECONDS));
            web.moveToState(androidx.lifecycle.Lifecycle.State.STARTED);
            inst.runOnMainSync(() -> {
                var cb = heldCallback.getAndSet(null);
                if (cb != null) cb.onReceiveValue(null);
            });
        } finally {
            WebViewExportActivity.archiveCaptureInvokerForTests = null;
        }
        awaitOwnerRetired();
        clean(0);

        // Phase 1 deadline expiry fails closed off-main even while main thread is blocked, and rejects late callback.
        var phase1Dispatched = new CountDownLatch(1);
        var phase1Callback = new AtomicReference<android.webkit.ValueCallback<String>>();
        var phase1Path = new AtomicReference<String>();
        WebViewExportActivity.extractionDeadlinesMsForTests = new long[]{2_500L, 60_000L};
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            phase1Path.set(path);
            phase1Callback.set(callback);
            phase1Dispatched.countDown();
        };
        var phase1Monitor = inst.addMonitor(PrivateLibraryActivity.class.getName(), null, false);
        try (var web = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONLINE));
             var finish = BoundedActivityAction.finishBeforeClose(web)) {
            awaitLiveLoaded(web);
            var observedDeadline = new AtomicReference<DirectExtractionDeadline>();
            var observedOp = new AtomicReference<ArchiveTransferWorker.Operation>();
            BoundedActivityAction.onActivity(web, a -> {
                assertTrue(a.findViewById(R.id.add_address).performClick());
                var dialog = (Dialog) field(a, "dialog");
                assertNotNull(dialog);
                assertTrue(dialog.findViewById(R.id.dialog_extract_selected).performClick());
                var job = field(a, "archiveJob");
                assertNotNull(job);
                observedDeadline.set((DirectExtractionDeadline) field(job, "deadline"));
                observedOp.set((ArchiveTransferWorker.Operation) field(job, "operation"));
            });
            assertTrue("Held Phase 1 capture was not dispatched", phase1Dispatched.await(15, TimeUnit.SECONDS));
            var mainBlocked = new CountDownLatch(1);
            var releaseMain = new CountDownLatch(1);
            var mainUnblocked = new CountDownLatch(1);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                mainBlocked.countDown();
                try { releaseMain.await(6, TimeUnit.SECONDS); }
                catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                finally { mainUnblocked.countDown(); }
            });
            try {
                assertTrue("Main thread did not enter block", mainBlocked.await(5, TimeUnit.SECONDS));
                long waitOffMain = SystemClock.uptimeMillis() + 5_000L;
                while (SystemClock.uptimeMillis() < waitOffMain
                        && (observedDeadline.get().phase() != DirectExtractionDeadline.Phase.EXPIRED
                        || !observedOp.get().isCancelled())) {
                    SystemClock.sleep(25);
                }
                assertEquals("Phase 1 must expire off-main while main is still blocked",
                        DirectExtractionDeadline.Phase.EXPIRED, observedDeadline.get().phase());
                assertEquals(DirectExtractionDeadline.Phase.CAPTURE, observedDeadline.get().expiredPhase());
                assertTrue("Operation must be cancelled off-main while main is still blocked",
                        observedOp.get().isCancelled());
                assertEquals("Main must still be blocked when off-main expiry fires",
                        1L, mainUnblocked.getCount());
            } finally {
                releaseMain.countDown();
            }
            assertTrue("Main block did not finish", mainUnblocked.await(5, TimeUnit.SECONDS));
            inst.runOnMainSync(() -> {
                var cb = phase1Callback.getAndSet(null);
                if (cb != null) cb.onReceiveValue(phase1Path.get());
            });
            long waitClear = SystemClock.uptimeMillis() + 10_000L;
            while (SystemClock.uptimeMillis() < waitClear) {
                var cleared = new AtomicReference<Boolean>(false);
                BoundedActivityAction.onActivity(web, a -> cleared.set(field(a, "archiveJob") == null));
                if (Boolean.TRUE.equals(cleared.get())) break;
                SystemClock.sleep(50);
            }
            var unexpected1 = (PrivateLibraryActivity) phase1Monitor.waitForActivityWithTimeout(500);
            if (unexpected1 != null) {
                try { finishAndWait(unexpected1); } catch (Throwable ignored) {}
                fail("Late callback after Phase 1 expiry must never publish PrivateLibraryActivity");
            }
            BoundedActivityAction.onActivity(web, a -> {
                assertNull(field(a, "archiveJob"));
                var dlg = (Dialog) field(a, "dialog");
                assertNotNull(dlg);
                assertTrue(dlg.isShowing());
            });
        } finally {
            var leaked = (PrivateLibraryActivity) phase1Monitor.getLastActivity();
            if (leaked != null && !leaked.isDestroyed()) {
                try { finishAndWait(leaked); } catch (Throwable ignored) {}
            }
            inst.removeMonitor(phase1Monitor);
            WebViewExportActivity.archiveCaptureInvokerForTests = null;
            WebViewExportActivity.extractionDeadlinesMsForTests = null;
        }
        awaitOwnerRetired();
        clean(0);

        // Phase 2 deadline expiry after real capture receipt seals fails closed without publication and cleans up.
        WebViewExportActivity.extractionDeadlinesMsForTests = new long[]{15_000L, 1L};
        var phase2Monitor = inst.addMonitor(PrivateLibraryActivity.class.getName(), null, false);
        try (var web = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONLINE));
             var finish = BoundedActivityAction.finishBeforeClose(web)) {
            awaitLiveLoaded(web);
            var observedDeadline = new AtomicReference<DirectExtractionDeadline>();
            BoundedActivityAction.onActivity(web, a -> {
                assertTrue(a.findViewById(R.id.add_address).performClick());
                var dialog = (Dialog) field(a, "dialog");
                assertNotNull(dialog);
                assertTrue(dialog.findViewById(R.id.dialog_extract_selected).performClick());
                var job = field(a, "archiveJob");
                assertNotNull(job);
                observedDeadline.set((DirectExtractionDeadline) field(job, "deadline"));
            });
            long waitDone = SystemClock.uptimeMillis() + 20_000L;
            while (SystemClock.uptimeMillis() < waitDone) {
                var cleared = new AtomicReference<Boolean>(false);
                BoundedActivityAction.onActivity(web, a -> cleared.set(field(a, "archiveJob") == null));
                if (Boolean.TRUE.equals(cleared.get())) break;
                SystemClock.sleep(50);
            }
            assertEquals(DirectExtractionDeadline.Phase.EXPIRED, observedDeadline.get().phase());
            assertEquals(DirectExtractionDeadline.Phase.PREPARATION, observedDeadline.get().expiredPhase());
            var unexpected2 = (PrivateLibraryActivity) phase2Monitor.waitForActivityWithTimeout(500);
            if (unexpected2 != null) {
                try { finishAndWait(unexpected2); } catch (Throwable ignored) {}
                fail("Phase 2 expiry must never publish PrivateLibraryActivity");
            }
            BoundedActivityAction.onActivity(web, a -> {
                assertNull(field(a, "archiveJob"));
                var dlg = (Dialog) field(a, "dialog");
                assertNotNull(dlg);
                assertTrue(dlg.isShowing());
            });
        } finally {
            var leaked = (PrivateLibraryActivity) phase2Monitor.getLastActivity();
            if (leaked != null && !leaked.isDestroyed()) {
                try { finishAndWait(leaked); } catch (Throwable ignored) {}
            }
            inst.removeMonitor(phase2Monitor);
            WebViewExportActivity.extractionDeadlinesMsForTests = null;
        }
        awaitOwnerRetired();
        clean(0);
        verifyDirectCaptureRefusesMimeVersion();
    }

    @Test @IsolatedTorProbe public void refusedSelect64() throws Exception {
        profile(64);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertTrue("Library must be empty at test start", read(screen, s -> s.items.isEmpty()));
            clean(0);
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-1")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> s.addImage(2));
            var client = read(screen, s -> (OwnedLibraryClient) field(s, "client"));
            try (var gate = new Gate(client, Point.REFUSAL)) {
                run(screen, PrivateLibrarySession::previewSelected);
                gate.await();
                assertTrue(gate.alive());
                gate.release();
                await(screen, UNAVAILABLE);
                assertTrue(gate.alive());
                assertFalse(client.isAlive());
                assertEquals(Notice.CLEANUP, read(screen, s -> s.notice));
                android.util.Log.i(TAG, "live Binder refused RAW_FRAME in previewSelected, session fenced");
                // Disposable process ends here; unreachable owner cannot acknowledge cleanup.
                expectRetired = false;
            }
        }
    }

    /** Disposable guest only: injects real removePayload ENOENT failure during PackageLimitExceeded
     * abandonment on live Binder; proves UNAVAILABLE + Notice.CLEANUP (never POST_LIMIT), no publication,
     * and retained durable charge + recoveryBlocked in journal. */
    @Test @IsolatedTorProbe public void overflowCleanupFailure64() throws Exception {
        profile(64);
        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(screen, LIBRARY);
            assertTrue("Library must be empty at test start", read(screen, s -> s.items.isEmpty()));
            clean(0);
            run(screen, s -> s.importSaved(ArchiveTransferProvider.uri("s4-overflow")));
            await(screen, CHOICE);
            run(screen, PrivateLibrarySession::selectSaved);
            await(screen, SELECT);
            run(screen, s -> s.addImage(1));
            int bigLen = read(screen, s -> s.draft.sourceLength(s.draft.snapshot(), 0));
            int overflowCount = Math.min(6, (int) (SelectedPostCodec.MAX_PACKAGE_BYTES / bigLen) + 1);
            run(screen, s -> {
                for (int c = 2; c <= overflowCount; c++) s.addImage(c);
            });
            var client = read(screen, s -> (OwnedLibraryClient) field(s, "client"));
            try (var gate = new Gate(client, Point.ABANDON_FAIL)) {
                try {
                    run(screen, PrivateLibrarySession::previewSelected);
                    gate.await();
                    expectRetired = false;
                    await(screen, UNAVAILABLE);
                    assertTrue("Expected target SELECTED_POST abandonment to be intercepted", gate.abandonedId > 0);
                    long retainedBytes = gate.heldLength();
                    assertTrue("Expected written target bytes before overflow, got " + retainedBytes, retainedBytes > 0);
                    assertEquals(Notice.CLEANUP, read(screen, s -> s.notice));
                    assertNull("Overflow abandonment failure must never publish POST", read(screen, s -> s.item));
                    assertTrue("Service binding remains alive while recovery is blocked", client.isAlive());
                    assertNotNull(client.status());
                    assertTrue("Client status must report recoveryBlocked", client.status().recoveryBlocked());
                    assertFailedCleanupRetained(gate.abandonedId, retainedBytes);
                    BoundedActivityAction.onActivity(screen, a -> {
                        String ui = visibleText(a.findViewById(R.id.library_rows));
                        assertTrue("Unavailable title must be shown: " + ui,
                                ui.contains(a.getString(R.string.library_unavailable_title)));
                        assertTrue("Cleanup warning must be shown on UNAVAILABLE: " + ui,
                                ui.contains(a.getString(R.string.library_cleanup_error)));
                        assertFalse("Editable POST_LIMIT warning must never appear on UNAVAILABLE: " + ui,
                                ui.contains(a.getString(R.string.library_post_limit_error)));
                    });
                    android.util.Log.i(TAG, "overflow abandonment removePayload failure -> UNAVAILABLE/CLEANUP id="
                            + gate.abandonedId + " retainedBytes=" + retainedBytes);
                } finally {
                    gate.restoreHeld();
                }
            }
        }
    }
}
