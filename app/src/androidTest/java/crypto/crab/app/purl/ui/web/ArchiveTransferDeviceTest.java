package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.activity.result.ActivityResult;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(AndroidJUnit4.class)
public class ArchiveTransferDeviceTest {
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private static final String ONLINE = "https://p053-archive-source.example/page";
    private final java.util.concurrent.atomic.AtomicInteger pickerLaunches = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger captures = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger requests = new java.util.concurrent.atomic.AtomicInteger();
    private java.lang.reflect.Field clientField;
    private okhttp3.OkHttpClient previousClient, fixtureClient;
    private HeldCapture heldCapture;
    private final AtomicReference<String> shownName = new AtomicReference<>();
    private final Set<String> originalExports = new HashSet<>();
    private record NativeCallback(int capture, boolean matchesDestination) { }

    private final AtomicReference<NativeCallback> lastNativeCallback = new AtomicReference<>();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, false);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        previousClient = crypto.crab.app.purl.utils.TorUtils.getHttpClient(false);
        clientField = crypto.crab.app.purl.utils.TorUtils.class.getDeclaredField("httpClientNoTor"); clientField.setAccessible(true);
        fixtureClient = previousClient.newBuilder().dispatcher(new okhttp3.Dispatcher())
                .connectionPool(new okhttp3.ConnectionPool(0, 1, java.util.concurrent.TimeUnit.SECONDS))
                .addInterceptor(chain -> {
                    if (largePage != null) return largeResponse(chain);
                    if (!ONLINE.equals(chain.request().url().toString()) || !"GET".equals(chain.request().method()))
                        throw new java.io.IOException("Only the owned export document");
                    requests.incrementAndGet();
                    return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200).message("Owned export fixture").header("Content-Type", "text/html; charset=utf-8")
                            .header("Cache-Control", "no-store").body(okhttp3.ResponseBody.create(
                                    "<!doctype html><html><head><title>archive-probe</title><link rel=icon href='data:,'></head>"
                                            + "<body>Owned export bytes<a href='https://archive-source.example/post'>Owned link</a></body></html>",
                                    okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
                }).build();
        clientField.set(null, fixtureClient);
        WebViewExportActivity.beforeArchivePickerLaunchForTests = intent -> {
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.getAction());
            assertEquals(shownName.get(), intent.getStringExtra(Intent.EXTRA_TITLE));
            pickerLaunches.incrementAndGet();
        };
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            final int capture = captures.incrementAndGet();
            view.saveWebArchive(path, false, result -> {
                lastNativeCallback.set(new NativeCallback(capture, path.equals(result)));
                callback.onReceiveValue(result);
            });
        };
        call("reset");
        File[] files = archiveDirectory().listFiles();
        if (files != null) for (File file : files) if (file.isFile()) originalExports.add(file.getName());
    }
    @After public void tearDown() throws Exception {
        call("release");
        if (heldCapture != null && heldCapture.callback != null) onMain(() -> heldCapture.finish(null));
        WebViewExportActivity.beforeArchivePickerLaunchForTests = null;
        WebViewExportActivity.archiveCaptureInvokerForTests = null;
        WebViewExportActivity.omitArchiveRetentionForTests = false;
        if (clientField != null) clientField.set(null, previousClient);
        if (fixtureClient != null) {
            fixtureClient.dispatcher().executorService().shutdownNow(); fixtureClient.connectionPool().evictAll();
        }
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        File[] files = archiveDirectory().listFiles();
        if (files != null) for (File file : files) if (file.isFile() && !originalExports.contains(file.getName())) Files.deleteIfExists(file.toPath());
    }

    private final Set<String> largeImages = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile byte[] largePng;
    private volatile String largePage;
    private volatile long nativeStart, nativeEnd;

    private crypto.crab.app.purl.model.ArchiveLimits largeProfile() throws java.io.IOException {
        String arg = InstrumentationRegistry.getArguments().getString("purlArchiveMiB");
        org.junit.Assume.assumeTrue("Explicit archive profile required", "64".equals(arg) || "128".equals(arg));
        return largeProfile(Integer.parseInt(arg));
    }

    private crypto.crab.app.purl.model.ArchiveLimits largeProfile(int mib) throws java.io.IOException {
        // Direct online images follow the global script preference. This owned
        // fixture contains only static markup and locally intercepted PNGs.
        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, true));
        var limits = crypto.crab.app.purl.model.ArchiveTestLimits.profile(mib);
        int[] pixels = new int[512 * 512];
        var random = new java.util.Random(71);
        for (int i = 0; i < pixels.length; i++) pixels[i] = 0xff000000 | random.nextInt(1 << 24);
        var bitmap = android.graphics.Bitmap.createBitmap(pixels, 512, 512, android.graphics.Bitmap.Config.ARGB_8888);
        try {
            var out = new ByteArrayOutputStream();
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out));
            largePng = out.toByteArray();
        } finally { bitmap.recycle(); }
        StringBuilder html = new StringBuilder("<!doctype html><title>archive-probe</title><link rel=icon href='data:,'><body>");
        for (int i = 0; i < (mib == 64 ? 53 : 106); i++) {
            largeImages.add(ONLINE + "/" + i + ".png");
            html.append("<img width=64 height=64 src='/page/").append(i).append(".png'>");
        }
        largePage = html.append("<p>Coastal trail</p></body>").toString();
        WebViewExportActivity.archiveCaptureInvokerForTests = new WebViewExportActivity.CaptureInvoker() {
            @Override public void save(WebView view, String path, android.webkit.ValueCallback<String> callback) {
                int capture = captures.incrementAndGet();
                nativeStart = SystemClock.elapsedRealtime();
                view.saveWebArchive(path, false, result -> {
                    nativeEnd = SystemClock.elapsedRealtime();
                    lastNativeCallback.set(new NativeCallback(capture, path.equals(result)));
                    callback.onReceiveValue(result);
                });
            }
        };
        return limits;
    }

    private okhttp3.Response largeResponse(okhttp3.Interceptor.Chain chain) throws IOException {
        requests.incrementAndGet();
        var request = chain.request();
        String url = request.url().toString();
        boolean root = ONLINE.equals(url);
        if (!"GET".equals(request.method()) || !root && !largeImages.contains(url)) throw new IOException("Fixture only");
        String mime = root ? "text/html; charset=utf-8" : "image/png";
        byte[] body = root ? largePage.getBytes(StandardCharsets.UTF_8) : largePng;
        return new okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("Fixture").header("Content-Type", mime).header("Cache-Control", "no-store")
                .header("Content-Length", Integer.toString(body.length))
                .body(okhttp3.ResponseBody.create(body, okhttp3.MediaType.get(mime))).build();
    }

    private static long javaKiB() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / 1024;
    }

    private final class Samples implements AutoCloseable {
        volatile boolean done;
        long peakHeap, peakPss;
        final Thread monitor = new Thread(() -> {
            while (!done) {
                peakHeap = Math.max(peakHeap, javaKiB());
                peakPss = Math.max(peakPss, android.os.Debug.getPss());
                SystemClock.sleep(120);
            }
        }, "archive-sample");
        Samples() {
            var provider = WebView.getCurrentWebViewPackage();
            android.util.Log.i("ArchiveS2", "sdk=" + android.os.Build.VERSION.SDK_INT + " webview=" + provider.versionName
                    + " descriptor=" + ArchiveContentCapture.supports(provider.packageName, provider.versionName)
                    + " png=" + largePng.length + " images=" + largeImages.size()
                    + " heapLimitMiB=" + (Runtime.getRuntime().maxMemory() >> 20)
                    + " freeMiB=" + (context.getCacheDir().getUsableSpace() >> 20)
                    + " initialHeapKiB=" + javaKiB() + " initialPssKiB=" + android.os.Debug.getPss());
            monitor.start();
        }
        @Override public void close() throws InterruptedException {
            done = true;
            monitor.join(3000);
            assertFalse(monitor.isAlive());
            android.util.Log.i("ArchiveS2", "nativeMs=" + (nativeEnd - nativeStart) + " requests=" + requests.get()
                    + " peakHeapKiB=" + peakHeap + " peakPssKiB=" + peakPss
                    + " postCloseHeapKiB=" + javaKiB() + " postClosePssKiB=" + android.os.Debug.getPss());
        }
    }

    private void awaitLargePage(ActivityScenario<WebActivity> scenario) {
        ViewerTestReadiness.awaitTitle(scenario, "archive-probe", 45000);
        assertTrue(read(scenario, a -> web(a).getSettings().getLoadsImagesAutomatically()));
        awaitLarge(() -> requests.get() >= largeImages.size() + 1 && read(scenario, WebActivity::canCaptureArchive)
                && read(scenario, a -> web(a).getProgress() == 100), "All fixture resources loaded");
        assertEquals(largeImages.size() + 1, requests.get());
    }

    private static void awaitLarge(Condition condition, String description) {
        long deadline = SystemClock.elapsedRealtime() + 45000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.get()) return; SystemClock.sleep(50); }
        fail(description);
    }

    @Test @IsolatedTorProbe public void largeArchiveRoundTrip() throws Exception {
        roundTrip(largeProfile(), null);
    }

    private static final class RetentionPass {
        final String label;
        ArchiveSnapshotOwners registry;
        java.lang.ref.WeakReference<WebActivity> live, offline;
        RetentionPass(int number, int mib) {
            label = "pid=" + android.os.Process.myPid() + " pass=" + number + " mib=" + mib;
        }

        void mounted(ActivityScenario<WebActivity> scenario, boolean imported) {
            var activity = read(scenario, a -> new java.lang.ref.WeakReference<>(a));
            if (imported) offline = activity;
            else live = activity;
            registry = read(scenario, WebViewExportActivity::snapshotOwners);
            assertNotNull(registry);
            android.util.Log.i("ArchiveS2", label + (imported ? " phase=reopened" : " phase=loadedBeforeCapture")
                    + " javaKiB=" + javaKiB() + " pssKiB=" + android.os.Debug.getPss()
                    + " " + read(scenario, ViewerTestReadiness::describe));
        }

        static String state(java.lang.ref.WeakReference<WebActivity> ref) {
            WebActivity activity = ref.get();
            if (activity == null) return "collected";
            return "destroyed=" + activity.isDestroyed() + ",renderer=" + activity.hasRendererForTests();
        }

        String rendererState() throws Exception {
            var result = new AtomicReference<String>();
            onMain(() -> result.set(" live=" + state(live) + " offline=" + state(offline)));
            return result.get();
        }
    }

    /** Test-only retained heap samples. GC is a request, never proof of renderer retirement. */
    @Test @IsolatedTorProbe public void largeArchiveRetention() throws Exception {
        org.junit.Assume.assumeTrue("Explicit retention measurement required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlArchiveRetention")));
        int number = 0;
        long baseline = 0, previous = 0;
        int mib = Integer.parseInt(InstrumentationRegistry.getArguments().getString("purlArchiveMiB", "0"));
        assertTrue(mib == 64 || mib == 128);
        for (int repeat = 0; repeat < 3; repeat++) {
            var pass = new RetentionPass(++number, mib);
            pickerLaunches.set(0);
            captures.set(0);
            requests.set(0);
            shownName.set(null);
            lastNativeCallback.set(null);
            nativeStart = nativeEnd = 0;
            call("reset");
            roundTrip(largeProfile(mib), pass);
            long closed = javaKiB();
            android.util.Log.i("ArchiveS2", pass.label + " phase=closed javaKiB=" + closed
                    + " pssKiB=" + android.os.Debug.getPss() + pass.rendererState());
            awaitLarge(() -> {
                var state = pass.registry.status();
                return state.owners == 0 && state.producers == 0 && state.readers == 0;
            }, "All snapshot owners retired");
            int expectedRequests = largeImages.size() + 1;
            WebViewExportActivity.archiveCaptureInvokerForTests = null;
            largePage = null;
            largePng = null;
            largeImages.clear();
            File[] files = archiveDirectory().listFiles();
            if (files != null) for (File file : files)
                if (file.isFile() && !originalExports.contains(file.getName())) Files.deleteIfExists(file.toPath());
            Runtime.getRuntime().gc();
            System.runFinalization();
            Runtime.getRuntime().gc();
            SystemClock.sleep(300);
            long retained = javaKiB();
            if (number == 1) baseline = previous = retained;
            var state = pass.registry.status();
            android.util.Log.i("ArchiveS2", pass.label + " phase=afterGc retainedKiB=" + retained
                    + " deltaFirstKiB=" + (retained - baseline) + " deltaPreviousKiB=" + (retained - previous)
                    + " pssKiB=" + android.os.Debug.getPss() + " owners=" + state.owners
                    + " readers=" + state.readers + " producers=" + state.producers
                    + " requests=" + requests.get() + " captures=" + captures.get()
                    + " pickers=" + pickerLaunches.get() + pass.rendererState());
            assertEquals(expectedRequests, requests.get());
            assertEquals(1, captures.get());
            assertEquals(1, pickerLaunches.get());
            previous = retained;
        }
    }

    private void roundTrip(crypto.crab.app.purl.model.ArchiveLimits limits, RetentionPass pass) throws Exception {
        try (var samples = new Samples()) {
            ArchiveDocument sealed;
            Uri target = ArchiveTransferProvider.uri("export");
            try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                awaitLargePage(scenario);
                if (pass != null) pass.mounted(scenario, false);
                startExport(scenario);
                awaitLarge(() -> read(scenario, this::currentJob) == null, "Capture finished");
                assertEquals(1, pickerLaunches.get());
                assertEquals(new NativeCallback(1, true), lastNativeCallback.get());
                var snapshot = pendingReceipt(scenario).snapshot;
                sealed = snapshot.document;
                android.util.Log.i("ArchiveS2", "sealed=" + sealed.index.bytes + " parts=" + sealed.index.parts
                        + " throughParserMs=" + (SystemClock.elapsedRealtime() - nativeStart));
                assertTrue(sealed.index.bytes >= limits.inputBytes * 0.90 && sealed.index.bytes <= limits.inputBytes);
                assertEquals(largeImages.size() + 1, sealed.index.parts);
                ArchiveTransferWorker.hash(snapshot.file, limits.inputBytes).verify(sealed);
                long started = SystemClock.elapsedRealtime();
                deliver(scenario, true, Activity.RESULT_OK, target);
                awaitLarge(() -> read(scenario, this::currentJob) == null && call("status").getInt("closed") > 0, "Export closed");
                assertFalse(dialogText(scenario).contains(context.getString(R.string.archive_export_fail)));
                android.util.Log.i("ArchiveS2", "exportMs=" + (SystemClock.elapsedRealtime() - started));
                try (var in = context.getContentResolver().openInputStream(target)) {
                    assertNotNull(in);
                    var digest = ArchiveWalk.sha256();
                    byte[] block = new byte[32768];
                    long total = 0;
                    for (int n; (n = in.read(block)) != -1;) {
                        assertTrue(n > 0 && n <= limits.inputBytes - total);
                        digest.update(block, 0, n);
                        total += n;
                    }
                    assertEquals(sealed.index.bytes, total);
                    assertArrayEquals(sealed.sourceDigest(), digest.digest());
                }
            }
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false));
            long started = SystemClock.elapsedRealtime();
            File reopened;
            try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                deliver(scenario, false, Activity.RESULT_OK, target);
                ViewerTestReadiness.awaitTitle(scenario, "archive-probe", 45000);
                awaitLarge(() -> read(scenario, a -> web(a).getProgress() == 100), "Reopen complete");
                assertTrue(read(scenario, a -> web(a).getSettings().getLoadsImagesAutomatically()));
                assertFalse(read(scenario, a -> web(a).getSettings().getJavaScriptEnabled()));
                if (pass != null) pass.mounted(scenario, true);
                var snapshot = read(scenario, WebActivity::archiveSnapshotForTests);
                assertEquals(sealed.index.bytes, snapshot.document.index.bytes);
                assertArrayEquals(sealed.sourceDigest(), snapshot.document.sourceDigest());
                reopened = snapshot.file;
                ArchiveTransferWorker.hash(reopened, limits.inputBytes).verify(sealed);
                android.util.Log.i("ArchiveS2", "reopenAndVerifyMs=" + (SystemClock.elapsedRealtime() - started)
                        + " bytes=" + sealed.index.bytes + " sha256=" + android.util.Base64.encodeToString(
                                sealed.sourceDigest(), android.util.Base64.NO_WRAP));
            }
            awaitLarge(() -> !reopened.exists(), "Original renderer retired");
            assertEquals(1, captures.get());
            assertEquals(largeImages.size() + 1, requests.get());
        } finally { call("reset"); }
    }

    @Test @IsolatedTorProbe public void largeDirectCaptureHandoff() throws Exception {
        var limits = largeProfile();
        try (var samples = new Samples(); var scenario = launchOnline();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitLargePage(scenario);
            Thread consumer = Thread.currentThread();
            var bridge = new AtomicReference<ArchiveHandoff>();
            var backend = new AtomicReference<ArchiveCapture>();
            var digest = ArchiveWalk.sha256();
            class CountingSink extends java.io.OutputStream {
                int count;
                boolean closed;
                @Override public void write(int value) { fail(); }
                @Override public void write(byte[] b, int off, int n) {
                    assertSame(consumer, Thread.currentThread());
                    assertFalse(closed);
                    assertTrue(n > 0 && n <= 32768);
                    digest.update(b, off, n);
                    count += n;
                }
                @Override public void close() { closed = true; }
            }
            var sink = new CountingSink();
            var provider = WebView.getCurrentWebViewPackage();
            boolean descriptor = ArchiveContentCapture.supports(provider.packageName, provider.versionName);
            var receipt = ArchiveHandoff.transfer(WebViewExportActivity.archiveWorker(), limits, handoff -> {
                assertNotSame(consumer, Thread.currentThread());
                bridge.set(handoff);
                ArchiveCapture capture = descriptor
                        ? new ArchiveContentCapture(context.getPackageName(), null, handoff, limits, handoff::cancelled)
                        : new ArchiveNativeCapture(null, handoff, limits, handoff::cancelled);
                backend.set(capture);
                try {
                    BoundedActivityAction.onActivity(scenario, a -> {
                        assertTrue(capture.beginNative());
                        WebViewExportActivity.archiveCaptureInvokerForTests.save(web(a), capture.destination(), capture::complete);
                    });
                } catch (RuntimeException | AssertionError failure) {
                    capture.refuseBeforeInvocation();
                    try { capture.collect(); } catch (IOException refused) { failure.addSuppressed(refused); }
                    throw failure;
                }
                return capture.collect();
            }, () -> sink, new ArchiveTransferWorker.Operation());
            assertTrue(sink.closed);
            assertTrue(bridge.get().detached());
            assertThrows(IOException.class, () -> bridge.get().write(1));
            if (descriptor) assertContentOpenRefused(((ArchiveContentCapture) backend.get()).uri());
            else assertPipeRetired((ArchiveNativeCapture) backend.get());
            assertTrue(sink.count >= limits.inputBytes * 0.90 && sink.count <= limits.inputBytes);
            receipt.verify(sink.count, digest.digest());
            assertEquals(0, pickerLaunches.get());
            assertEquals(1, captures.get());
            assertEquals(new NativeCallback(1, true), lastNativeCallback.get());
            assertEquals(largeImages.size() + 1, requests.get());
            android.util.Log.i("ArchiveS2", "handoffBytes=" + sink.count + " sha256=" + android.util.Base64.encodeToString(
                    receipt.digest(), android.util.Base64.NO_WRAP) + " handoffMs=" + (SystemClock.elapsedRealtime() - nativeStart)
                    + " descriptor=" + descriptor + " detached=true");
        }
    }

    @Test public void blockedImportCanBeCancelledAndNeverLoadsLate() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Provider open blocked");
            // This main-thread observation must remain responsive while a remote provider blocks.
            BoundedActivityAction.onActivity(scenario, activity -> {
                Dialog dialog = dialog(activity);
                assertNotNull(dialog);
                View cancel = dialog.findViewById(R.id.info_close);
                assertTrue(cancel.isShown()); assertTrue(cancel.isEnabled()); assertTrue(cancel.isClickable());
                assertTrue(cancel.performClick());
            });
            assertNull(read(scenario, this::currentJob));
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            assertNull("Busy worker must not queue another job", read(scenario, this::currentJob));
            assertEquals(1, call("status").getInt("opened"));
            call("release");
            await(() -> call("status").getInt("closed") >= 1, "Cancelled stream closed after provider returned");
            SystemClock.sleep(250);
            assertNull("Cancelled selection never navigates", read(scenario, a -> web(a).getUrl()));
        }
    }

    @Test public void contentCopyLivesUntilViewerDestruction() throws Exception {
        File imported;
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            awaitTitle(scenario);
            imported = new File(Uri.parse(read(scenario, a -> web(a).getUrl())).getPath());
            assertTrue(imported.exists());
            assertTrue("Original owned namespace remains under private cache", imported.getCanonicalFile().toPath().startsWith(context.getCacheDir().getCanonicalFile().toPath()));
            assertArrayEquals(ArchiveResearchProvider.bytes(true), Files.readAllBytes(imported.toPath()));
        }
        await(() -> !imported.exists(), "Exact owned copy removed after the renderer releases its reader");
    }

    @Test public void fileImportStagesSnapshotKeepsSourceAndDisablesSiblingScripts() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        File directory = Files.createTempDirectory(context.getCacheDir().toPath(), "p031-relative-").toFile();
        File source = new File(directory, "index.html"), script = new File(directory, "relative.js");
        byte[] html = "<html><head><title>waiting</title></head><body><script src='relative.js'></script></body></html>".getBytes(StandardCharsets.UTF_8);
        Files.write(source.toPath(), html);
        Files.write(script.toPath(), "document.title='relative-ok';".getBytes(StandardCharsets.UTF_8));
        try {
            try (var scenario = launch();
                 var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                deliver(scenario, false, Activity.RESULT_OK, Uri.fromFile(source));
                await(() -> "waiting".equals(read(scenario, a -> web(a).getTitle())), "Snapshot rendered with scripts disabled");
                assertNotEquals(Uri.fromFile(source).toString(), read(scenario, a -> web(a).getUrl()));
                assertFalse(read(scenario, a -> web(a).getSettings().getJavaScriptEnabled()));
            }
            assertArrayEquals("External source untouched", html, Files.readAllBytes(source.toPath()));
        } finally { Files.deleteIfExists(script.toPath()); Files.deleteIfExists(source.toPath()); Files.deleteIfExists(directory.toPath()); }
    }

    @Test public void pauseCancelsBlockedImportWithoutLoadingOnResume() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Provider open blocked");
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
            call("release");
            await(() -> call("status").getInt("closed") >= 1, "Cancelled source closed");
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            assertNull(read(scenario, this::currentJob));
            assertNull(read(scenario, ArchiveTransferDeviceTest::dialog));
            assertNull(read(scenario, a -> web(a).getUrl()));
        }
    }

    @Test public void destroyedViewerDiscardsBlockedImportAndDoesNotAffectNewViewer() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Provider open blocked");
        }
        call("release");
        await(() -> call("status").getInt("closed") >= 1, "Destroyed viewer source closed");
        try (var next = launch();
             var finish = BoundedActivityAction.finishBeforeClose(next)) {
            assertNull(read(next, ArchiveTransferDeviceTest::dialog));
            assertNull(read(next, a -> web(a).getUrl()));
            deliver(next, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            awaitTitle(next);
        }
    }

    @Test public void fileExportCompletesWithoutRetainedPrivateCopy() throws Exception {
        File destination = File.createTempFile("p031-export-", ".mht", context.getCacheDir());
        try {
            try (var scenario = launchOnline();
                 var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                awaitTitle(scenario);
                beginExport(scenario);
                deliver(scenario, true, Activity.RESULT_OK, Uri.fromFile(destination));
                await(() -> read(scenario, this::currentJob) == null, "File export completed");
                // The result presenter shows the saved path in its own well (info_path) below the message's lead-in (info_label); together they are the canonical message.
                assertEquals(context.getString(R.string.processing_mht_ok, destination.getAbsolutePath()).trim().replaceAll("\\s+", " "), read(scenario,
                        a -> (((TextView) dialog(a).findViewById(R.id.info_label)).getText() + " " + ((TextView) dialog(a).findViewById(R.id.info_path)).getText()).trim().replaceAll("\\s+", " ")));
                assertEquals(destination.getAbsolutePath(), read(scenario, a -> ((TextView) dialog(a).findViewById(R.id.info_path)).getText().toString()));
                assertTrue(new String(Files.readAllBytes(destination.toPath()), StandardCharsets.UTF_8).contains("multipart/related"));
                File[] files = archiveDirectory().listFiles();
                if (files != null) for (File file : files) if (file.isFile()) assertTrue("File export retains no private copy", originalExports.contains(file.getName()));
            }
        } finally { Files.deleteIfExists(destination.toPath()); }
    }

    @Test @IsolatedTorProbe public void contentCaptureRejectsNativeOverflowAndRetiresWriter() throws Exception {
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario);
            try (var owned = new ControlledContentCapture(context, 64)) {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(activity.canCaptureArchive());
                    assertTrue(owned.capture.beginNative());
                    web(activity).saveWebArchive(owned.capture.destination(), false, owned.capture::complete);
                });
                final var failure = assertThrows(ExecutionException.class, () -> owned.finished.get(15, TimeUnit.SECONDS));
                assertEquals("Native archive output exceeds limit", failure.getCause().getMessage());
                assertTrue("Only bytes within the limit can reach staging", owned.stage.length() <= 64);
                assertThrows(FileNotFoundException.class, () -> context.getContentResolver()
                        .openFileDescriptor(owned.capture.uri(), "wt"));
                assertEquals(0, pickerLaunches.get());
                assertEquals(1, requests.get());
            }
        }
    }

    @Test @IsolatedTorProbe public void contentCaptureHoldsStageUntilWriterClosesAfterCallback() throws Exception {
        final var resolver = context.getContentResolver();
        try (var owned = new ControlledContentCapture(context, 64)) {
            final Uri uri = owned.capture.uri();
            assertThrows(FileNotFoundException.class, () -> resolver.openFileDescriptor(uri, "wt"));
            onMain(() -> assertTrue(owned.capture.beginNative()));
            try (var writer = resolver.openFileDescriptor(uri, "wt")) {
                assertNotNull(writer);
                assertThrows(FileNotFoundException.class, () -> resolver.openFileDescriptor(uri, "r"));
                assertThrows(FileNotFoundException.class, () -> resolver.openFileDescriptor(uri, "wt"));
                final byte[] bytes = {19};
                assertEquals(1, Os.pwrite(writer.getFileDescriptor(), bytes, 0, bytes.length, 0));
                final var refused = assertThrows(ErrnoException.class,
                        () -> Os.pwrite(writer.getFileDescriptor(), bytes, 0, bytes.length, 2));
                assertEquals(OsConstants.EIO, refused.errno);
                onMain(() -> {
                    owned.capture.refuseBeforeInvocation();
                    owned.capture.complete(owned.capture.destination());
                });
                assertThrows(TimeoutException.class, () -> owned.finished.get(150, TimeUnit.MILLISECONDS));
                assertArrayEquals(bytes, Files.readAllBytes(owned.stage.toPath()));
            }
            final var failure = assertThrows(ExecutionException.class, () -> owned.finished.get(5, TimeUnit.SECONDS));
            assertEquals("Native archive write position unavailable", failure.getCause().getMessage());
            assertThrows(FileNotFoundException.class, () -> resolver.openFileDescriptor(uri, "wt"));
        }
    }

    private static final class ControlledContentCapture implements AutoCloseable {
        final File stage;
        final ArchiveContentCapture capture;
        final java.util.concurrent.ExecutorService worker;
        final java.util.concurrent.Future<Void> finished;

        ControlledContentCapture(Context context, int limit) throws IOException {
            stage = File.createTempFile("p072-capture-test-", ".mht", context.getCacheDir());
            capture = new ArchiveContentCapture(context.getPackageName(), stage, limit, () -> false);
            worker = Executors.newSingleThreadExecutor(task -> {
                final var thread = new Thread(task, "p072-capture-test");
                thread.setDaemon(true);
                return thread;
            });
            finished = worker.submit(() -> { capture.collect(); return null; });
        }

        @Override public void close() throws IOException {
            capture.refuseBeforeInvocation();
            worker.shutdownNow();
            if (finished.isDone()) Files.delete(stage.toPath());
        }
    }

    @Test public void cancelledPickerIsQuiet() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_CANCELED, null);
            deliver(scenario, true, Activity.RESULT_CANCELED, null);
            assertNull(read(scenario, ArchiveTransferDeviceTest::dialog));
            assertNull(read(scenario, this::currentJob));
            assertEquals(0, call("status").getInt("opened"));
        }
    }

    @Test public void exportClosesDestinationAndRoundTripsWithoutProviderChosenPath() throws Exception {
        byte[] output;
        try (var scenario = launchOnline();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario);
            int closedBefore = call("status").getInt("closed");
            beginExport(scenario);
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            await(() -> read(scenario, this::currentJob) == null, "Export completed");
            await(() -> call("status").getInt("closed") > closedBefore, "Destination closed");
            // The result presenter splits the canonical message: the lead-in in info_label, the saved path in its own well (info_path). A path the
            // provider chose could appear in either view, so the privacy and identity assertions read BOTH (the whole message the person sees).
            String message = read(scenario, a -> resultMessage(dialog(a)));
            assertFalse(message.contains("outside.mht"));
            assertFalse("no provider-chosen path in the path well either", read(scenario, a -> ((TextView) dialog(a).findViewById(R.id.info_path)).getText().toString()).contains("outside.mht"));
            assertFalse(message.contains(context.getString(R.string.archive_export_fail)));
            File[] copies = archiveDirectory().listFiles();
            assertNotNull(copies);
            File saved = null;
            for (File file : copies) if (file.isFile() && !originalExports.contains(file.getName())) saved = file;
            assertNotNull("Successful private copy retained", saved);
            assertTrue("Success identifies the retained private copy", message.contains(saved.getAbsolutePath()));
            try (var input = context.getContentResolver().openInputStream(ArchiveTransferProvider.uri("export"))) {
                assertNotNull(input); var bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[1024]; int n;
                while ((n = input.read(buffer)) != -1) { bytes.write(buffer, 0, n); assertTrue(bytes.size() < 65536); }
                output = bytes.toByteArray();
            }
            assertArrayEquals(Files.readAllBytes(saved.toPath()), output);
            assertTrue(new String(output, StandardCharsets.UTF_8).contains("multipart/related"));
        }
        try (var reopened = launch(); var close = BoundedActivityAction.finishBeforeClose(reopened)) {
            deliver(reopened, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            awaitTitle(reopened);
            assertArrayEquals(output, Files.readAllBytes(read(reopened, a -> a.archiveSnapshotForTests().file).toPath()));
            assertFalse(read(reopened, a -> web(a).getSettings().getJavaScriptEnabled()));
        }
    }

    @Test @IsolatedTorProbe public void completeExternalArchiveCanBeReopenedAfterPrivateRetentionRefusal() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        assertEquals("true", args.getString("purlP072RetentionDiagnostic"));
        assertEquals(getClass().getName() + "#completeExternalArchiveCanBeReopenedAfterPrivateRetentionRefusal",
                args.getString("class"));
        assertEquals("ranchu", android.os.Build.HARDWARE);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Build.VERSION.SDK_INT == 30 || android.os.Build.VERSION.SDK_INT == 36);
        assertNull("The disposable guest must be offline",
                context.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork());

        final Uri saved = ArchiveTransferProvider.uri("export");
        final Uri held = saved.buildUpon().appendQueryParameter("hold", "true").build();
        final byte[] sealed;
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario);
            beginExport(scenario);
            final var exactFile = pendingReceipt(scenario).snapshot.file.toPath();
            sealed = Files.readAllBytes(exactFile);
            final var ownerRoot = exactFile.getParent();
            assertTrue("Only this test's newly minted export owner may be used",
                    ownerRoot.startsWith(archiveDirectory().getCanonicalFile().toPath())
                            && ownerRoot.getFileName().toString().startsWith("session-"));
            final var manifest = ownerRoot.resolveSibling(ownerRoot.getFileName() + ".owner");
            assertTrue(Files.isRegularFile(manifest, java.nio.file.LinkOption.NOFOLLOW_LINKS));

            deliver(scenario, true, Activity.RESULT_OK, held);
            await(() -> call("status").getInt("opened") == 1, "One external provider open is waiting");
            assertTrue(read(scenario, a -> a.snapshotOwners().status().readers > 0));
            assertEquals(0, call("status").getInt("closed"));
            final var withheldManifest = Files.createTempFile(manifest.getParent(), ".p072-test-owner-", ".bak");
            try {
                // The reader owns the exact sealed bytes. Only private publication needs this manifest after close.
                Files.move(manifest, withheldManifest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                call("release");
                await(() -> read(scenario, this::currentJob) == null && call("status").getInt("closed") == 1,
                        "The destination stream closed and Save completed");
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final var result = dialog(activity);
                    final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity);
                    final TextView message = result.findViewById(R.id.info_label);
                    final TextView status = result.findViewById(zorro ? R.id.info_status_label : R.id.info_headline);
                    assertEquals(activity.getString(R.string.archive_saved_without_private_copy), message.getText().toString());
                    assertEquals(activity.getString(zorro ? R.string.archive_result_done : R.string.archive_result_saved_title),
                            status.getText().toString());
                    assertFalse(result.findViewById(R.id.info_path).isShown());
                });
                await(() -> !Files.exists(exactFile), "The synthetic private candidate retired");
                final File[] copies = archiveDirectory().listFiles(File::isFile);
                assertNotNull(copies);
                for (File copy : copies) assertTrue("No new private copy was published", originalExports.contains(copy.getName()));
                deliver(scenario, true, Activity.RESULT_OK, held);
                assertEquals("A duplicate result cannot write again", 1, call("status").getInt("opened"));
                assertEquals(1, captures.get());
                assertEquals(1, pickerLaunches.get());
            } finally {
                call("release");
                Files.deleteIfExists(withheldManifest);
            }
        }

        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var openFilter = new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        openFilter.addCategory(Intent.CATEGORY_OPENABLE);
        openFilter.addDataType("*/*");
        final var picker = instrumentation.addMonitor(openFilter,
                new android.app.Instrumentation.ActivityResult(Activity.RESULT_OK, new Intent().setData(saved)), true);
        try (var reopened = launch(); var finish = BoundedActivityAction.finishBeforeClose(reopened)) {
            BoundedActivityAction.onActivity(reopened, activity -> assertTrue(activity.findViewById(R.id.archive_choose_visual).performClick()));
            awaitTitle(reopened);
            assertEquals("Offline Open asked for an explicit document choice", 1, picker.getHits());
            assertArrayEquals("The chosen destination independently reopens with the exact native bytes",
                    sealed, Files.readAllBytes(read(reopened, a -> a.archiveSnapshotForTests().file).toPath()));
            assertFalse(read(reopened, a -> web(a).getSettings().getJavaScriptEnabled()));
            assertEquals(2, call("status").getInt("opened"));
            assertEquals(1, requests.get());
        } finally { instrumentation.removeMonitor(picker); }
    }

    @Test public void refusedImportLaunchRetainsPageAndDoesNotRetry() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var attempts = new java.util.concurrent.atomic.AtomicInteger();
        final var refusal = new android.app.Instrumentation.ActivityMonitor() {
            @Override public android.app.Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())) return null;
                attempts.incrementAndGet();
                throw new SecurityException("synthetic picker refusal");
            }
        };
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario);
            instrumentation.addMonitor(refusal);
            try {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    WebView original = web(activity);
                    activity.onImportArchive();
                    assertEquals(1, attempts.get());
                    assertTrue(dialog(activity).isShowing());
                    assertEquals(activity.getString(R.string.archive_picker_failed),
                            dialog(activity).<TextView>findViewById(R.id.info_label).getText().toString());
                    assertNull(currentJob(activity));
                    assertSame(original, web(activity));
                    assertEquals("archive-probe", original.getTitle());
                });
                assertEquals(1, requests.get());
                assertEquals(0, call("status").getInt("opened"));
            } finally { instrumentation.removeMonitor(refusal); }
        }
    }

    @Test public void destinationOpenFailureShowsFailureAndRemovesNewStage() throws Exception {
        try (var scenario = launchOnline();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario);
            beginExport(scenario);
            final int opensBefore = call("status").getInt("opened");
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("fail-export"));
            await(() -> read(scenario, this::currentJob) == null, "Failed export completed");
            assertEquals("The failing destination was opened exactly once",
                    opensBefore + 1, call("status").getInt("opened"));
            assertEquals(context.getString(R.string.archive_export_fail), read(scenario,
                    a -> ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString()));
            File[] files = archiveDirectory().listFiles();
            if (files != null) for (File file : files) if (file.isFile()) assertTrue("No failed staging retained", originalExports.contains(file.getName()));
        }
    }

    @Test public void failedCaptureNeverOpensDestination() throws Exception {
        installHeldCapture();
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario); startExport(scenario);
            await(() -> heldCapture.callback != null, "Capture dispatched on the original renderer");
            final var original = captureStage(scenario);
            assertTrue(original.stage().exists());
            // Report native refusal without opening the dispatched output.
            BoundedActivityAction.onActivity(scenario, a -> heldCapture.finish(null));
            await(() -> read(scenario, this::currentJob) == null, "Capture failure delivered");
            await(() -> !original.stage().exists(), "Original candidate cleanup completed");
            assertEquals(0, pickerLaunches.get()); assertEquals(0, call("status").getInt("opened"));
            assertEquals(context.getString(R.string.archive_export_fail), read(scenario,
                    a -> ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString()));
            if (original.capture() instanceof ArchiveNativeCapture pipe) assertPipeRetired(pipe);
            else assertContentOpenRefused(((ArchiveContentCapture) original.capture()).uri());
            assertEquals(1, captures.get()); assertEquals(1, requests.get());
        }
    }

    @Test public void destroyedViewerRejectsLateCaptureAndDeletesItsStage() throws Exception {
        installHeldCapture();
        final CaptureStage original;
        final byte[] prefix = {19};
        ParcelFileDescriptor writer = null;
        try {
            try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                awaitTitle(scenario); startExport(scenario);
                await(() -> heldCapture.callback != null, "Original native claim dispatched");
                original = captureStage(scenario);
                if (original.capture() instanceof ArchiveContentCapture content) {
                    writer = context.getContentResolver().openFileDescriptor(content.uri(), "wt");
                    assertNotNull(writer);
                    assertEquals(1, Os.pwrite(writer.getFileDescriptor(), prefix, 0, prefix.length, 0));
                }
            }
            assertTrue("Original producer remains charged while its native callback is missing", original.stage().exists());
            if (original.capture() instanceof ArchiveNativeCapture pipe) {
                final byte[] bytes = ArchiveResearchProvider.bytes(true);
                assertTrue(bytes.length < pipe.capacity);
                // The original stable FD remains reserved until this late writer closes and its callback arrives.
                try (var output = new java.io.FileOutputStream(heldCapture.path)) { output.write(bytes); }
                onMain(() -> heldCapture.finish(heldCapture.path));
            } else {
                final Uri destination = ((ArchiveContentCapture) original.capture()).uri();
                assertContentOpenRefused(destination);
                final var descriptor = writer.getFileDescriptor();
                final var refused = assertThrows(ErrnoException.class,
                        () -> Os.pwrite(descriptor, prefix, 0, prefix.length, prefix.length));
                assertEquals(OsConstants.EIO, refused.errno);
                onMain(() -> heldCapture.finish(heldCapture.path));
                assertArrayEquals("Late callback cannot retire the held writer or change its staged bytes",
                        prefix, Files.readAllBytes(original.stage().toPath()));
                assertContentOpenRefused(destination);
            }
        } finally {
            if (writer != null) writer.close();
        }
        await(() -> !original.stage().exists(), "Cancelled original producer and exact stage retired");
        if (original.capture() instanceof ArchiveNativeCapture pipe) assertPipeRetired(pipe);
        else assertContentOpenRefused(((ArchiveContentCapture) original.capture()).uri());
        assertEquals(0, pickerLaunches.get());
        assertEquals("Destroyed owner never opens a selected destination", 0, call("status").getInt("opened"));
        try (var next = launch(); var finish = BoundedActivityAction.finishBeforeClose(next)) {
            assertNull(read(next, ArchiveTransferDeviceTest::dialog));
            assertEquals(1, captures.get()); assertEquals(1, requests.get());
        }
    }

    @Test public void sealedCaptureSurvivesRotationAndExportsOnceWithoutRecapture() throws Exception {
        byte[] original; File saved;
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario); beginExport(scenario);
            final var receipt = pendingReceipt(scenario);
            original = Files.readAllBytes(receipt.snapshot.file.toPath());
            assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY, receipt.snapshot.document.sourceKind);
            assertEquals(1, captures.get()); assertEquals(1, requests.get());
            assertEquals(0, call("status").getInt("opened"));
            scenario.recreate();
            assertSame(receipt, pendingReceipt(scenario)); assertEquals(1, pickerLaunches.get());
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            await(() -> read(scenario, this::currentJob) == null && call("status").getInt("closed") == 1,
                    "Original sealed copy closed after recreation");
            // Find the user-owned saved file independently of feedback formatting.
            saved = null;
            for (File candidate : archiveDirectory().listFiles())
                if (candidate.isFile() && !originalExports.contains(candidate.getName())) saved = candidate;
            assertNotNull(saved); assertArrayEquals(original, Files.readAllBytes(saved.toPath()));
            final int opened = call("status").getInt("opened");
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            assertNull(read(scenario, this::currentJob)); assertEquals(opened, call("status").getInt("opened"));
            assertEquals(1, captures.get()); assertEquals(1, requests.get()); assertEquals(1, pickerLaunches.get());
        }
        try (var reopened = launch(); var finish = BoundedActivityAction.finishBeforeClose(reopened)) {
            deliver(reopened, false, Activity.RESULT_OK, Uri.fromFile(saved)); awaitTitle(reopened);
            assertArrayEquals(original, Files.readAllBytes(read(reopened, a -> a.archiveSnapshotForTests().file).toPath()));
            assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY,
                    read(reopened, a -> a.archiveSnapshotForTests().document.sourceKind));
            assertFalse(read(reopened, a -> web(a).getSettings().getJavaScriptEnabled()));
            assertEquals(1, captures.get()); assertEquals(1, requests.get());
        }
    }

    @Test public void cancelledSealedPickerRetiresOriginalBytesAndRefusesStaleResult() throws Exception {
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario); beginExport(scenario); final var receipt = pendingReceipt(scenario);
            assertTrue(receipt.snapshot.file.isFile());
            deliver(scenario, true, Activity.RESULT_CANCELED, null);
            await(() -> !receipt.snapshot.file.exists(), "Cancelled sealed capture physically retired");
            assertNull(read(scenario, a -> field(a, "pendingExport")));
            assertNull(read(scenario, this::currentJob)); assertNull(read(scenario, ArchiveTransferDeviceTest::dialog));
            assertEquals(0, call("status").getInt("opened"));
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            assertNull(read(scenario, this::currentJob)); assertEquals(0, call("status").getInt("opened"));
            assertEquals(1, captures.get()); assertEquals(1, requests.get()); assertEquals(1, pickerLaunches.get());
        }
    }

    @Test public void lostSealedReceiptRefusesStalePickerResultAndShowsNewExportRequired() throws Exception {
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario); beginExport(scenario); final var receipt = pendingReceipt(scenario);
            WebViewExportActivity.omitArchiveRetentionForTests = true;
            try { scenario.recreate(); } finally { WebViewExportActivity.omitArchiveRetentionForTests = false; }
            await(() -> dialogText(scenario).equals(context.getString(R.string.archive_export_again)), "Visible export-again refusal");
            await(() -> !receipt.snapshot.file.exists(), "Original lost receipt retired");
            assertNull(read(scenario, a -> field(a, "pendingExport")));
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            assertNull(read(scenario, this::currentJob)); assertEquals(0, call("status").getInt("opened"));
            assertEquals(1, captures.get()); assertEquals(1, requests.get()); assertEquals(1, pickerLaunches.get());
        }
    }

    @Test public void cancelledBlockedDestinationRetainsOriginalReaderAndNeverQueuesAnotherCapture() throws Exception {
        try (var scenario = launchOnline(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitTitle(scenario); beginExport(scenario); final var receipt = pendingReceipt(scenario);
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Original destination open blocked");
            BoundedActivityAction.onActivity(scenario, a -> assertTrue(dialog(a).findViewById(R.id.info_close).performClick()));
            assertNull(read(scenario, this::currentJob)); assertTrue(receipt.snapshot.file.exists());
            assertTrue(read(scenario, a -> a.snapshotOwners().status().readers > 0));
            startExport(scenario); assertNull(read(scenario, this::currentJob));
            assertEquals(1, captures.get()); assertEquals(1, pickerLaunches.get()); assertEquals(1, call("status").getInt("opened"));
            call("release");
            await(() -> call("status").getInt("closed") >= 1 && !receipt.snapshot.file.exists(),
                    "Original streams and transfer lease physically retired");
            assertEquals(1, captures.get()); assertEquals(1, requests.get());
        }
    }

    private static ArchiveSnapshotOwners.Exported pendingReceipt(ActivityScenario<WebActivity> scenario) {
        return read(scenario, a -> {
            final var pending = field(a, "pendingExport"); assertNotNull(pending);
            try { final var f = pending.getClass().getDeclaredField("receipt"); f.setAccessible(true); return (ArchiveSnapshotOwners.Exported) f.get(pending); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
    }
    /** Everything the result dialog shows about the outcome: the message view plus the saved-path well when it is visible. */
    private static String resultMessage(android.app.Dialog dialog) {
        final TextView label = dialog.findViewById(R.id.info_label), path = dialog.findViewById(R.id.info_path);
        return (label.getText() + (path != null && path.getVisibility() == android.view.View.VISIBLE ? " " + path.getText() : "")).trim();
    }

    private static String dialogText(ActivityScenario<WebActivity> scenario) {
        return read(scenario, a -> dialog(a) == null ? "" : ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString());
    }

    private static final class HeldCapture {
        volatile String path; volatile android.webkit.ValueCallback<String> callback;
        final java.util.concurrent.atomic.AtomicBoolean finished = new java.util.concurrent.atomic.AtomicBoolean();
        void accept(String path, android.webkit.ValueCallback<String> callback) { this.path = path; this.callback = callback; }
        void finish(String result) { if (callback != null && finished.compareAndSet(false, true)) callback.onReceiveValue(result); }
    }

    private void installHeldCapture() {
        heldCapture = new HeldCapture();
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            captures.incrementAndGet();
            heldCapture.accept(path, callback);
        };
    }

    private static void assertPipeRetired(ArchiveNativeCapture pipe) {
        assertTrue(pipe.noWriterProven);
        assertFalse(pipe.reader.getFileDescriptor().valid());
        assertFalse(pipe.anchor.getFileDescriptor().valid());
    }

    private void assertContentOpenRefused(Uri uri) {
        assertThrows(FileNotFoundException.class, () -> {
            try (var unexpected = context.getContentResolver().openFileDescriptor(uri, "wt")) {
                fail("Revoked native archive URI reopened");
            }
        });
    }

    private void startExport(ActivityScenario<WebActivity> scenario) {
        // A title can be delivered before the main response and onPageFinished agree.
        await(() -> read(scenario, WebActivity::canCaptureArchive), "Loaded page ready for Save");
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertTrue(activity.findViewById(R.id.add_address).performClick());
            assertNotNull(dialog(activity));
            final android.widget.TextView fileName = dialog(activity).findViewById(R.id.save_sheet_file_name);
            assertTrue(fileName.isShown());
            shownName.set(fileName.getText().toString());
            assertTrue(shownName.get(), shownName.get().startsWith("website-p053-archive-source_example-v_"));
            assertTrue(dialog(activity).findViewById(R.id.dialog_add_archive_mht).performClick());
        });
    }
    private void beginExport(ActivityScenario<WebActivity> scenario) {
        final int pickersBefore = pickerLaunches.get();
        final int capturesBefore = captures.get();
        startExport(scenario);
        try {
            await(() -> pickerLaunches.get() == pickersBefore + 1 && read(scenario, this::currentJob) == null,
                    "Actual native archive sealed before picker launch");
        } catch (AssertionError failure) {
            final int invoked = captures.get();
            final NativeCallback callback = lastNativeCallback.get();
            final String callbackStatus = callback != null && callback.capture() == invoked && invoked > capturesBefore
                    ? (callback.matchesDestination() ? "matched destination" : "missing or different destination") : "not observed";
            String receiptState = "receipt state unavailable";
            try {
                receiptState = read(scenario, activity -> "activeJob=" + (currentJob(activity) != null)
                        + ", pendingExport=" + (field(activity, "pendingExport") != null));
            } catch (RuntimeException | AssertionError observationFailed) {
                failure.addSuppressed(observationFailed);
            }
            throw new AssertionError("Archive export did not reach the expected sealed handoff; nativeInvocations="
                    + (invoked - capturesBefore) + ", nativeCallback=" + callbackStatus
                    + ", pickerRequests=" + (pickerLaunches.get() - pickersBefore) + ", " + receiptState, failure);
        }
        assertNotNull(read(scenario, a -> field(a, "pendingExport")));
    }
    private record CaptureStage(ArchiveCapture capture, File stage) {}

    private static CaptureStage captureStage(ActivityScenario<WebActivity> scenario) {
        return read(scenario, a -> {
            final var job = field(a, "archiveJob");
            try {
                final var captureField = job.getClass().getDeclaredField("capture");
                captureField.setAccessible(true);
                final var ownerField = job.getClass().getDeclaredField("owner");
                ownerField.setAccessible(true);
                final var owner = (ArchiveSnapshotOwners.Candidate) ownerField.get(job);
                final var stageField = ArchiveSnapshotOwners.Candidate.class.getDeclaredField("stage");
                stageField.setAccessible(true);
                final var stage = (ArchiveSnapshotSession.Stage) stageField.get(owner);
                return new CaptureStage((ArchiveCapture) captureField.get(job), stage.file());
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
    }
    private static void onMain(Runnable action) throws Exception {
        final var done = new java.util.concurrent.CountDownLatch(1); final var failure = new AtomicReference<Throwable>();
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try { action.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue("Bounded main dispatch", done.await(2, java.util.concurrent.TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private File archiveDirectory() { return new File(context.getExternalFilesDir(null), "SavedWebArchives"); }
    private android.os.Bundle call(String method) { return context.getContentResolver().call(ArchiveTransferProvider.uri("import"), method, null, null); }
    private ActivityScenario<WebActivity> launchOnline() { return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ONLINE)); }
    private ActivityScenario<WebActivity> launch() { return ActivityScenario.launch(new Intent(context, WebActivity.class)); }
    private static WebView web(WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private Object currentJob(WebActivity activity) { return field(activity, "archiveJob"); }
    private static Dialog dialog(WebActivity activity) { return (Dialog) field(activity, "dialog"); }
    private static Object field(WebActivity activity, String name) {
        try { var f = WebViewExportActivity.class.getDeclaredField(name); f.setAccessible(true); return f.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static <T> T read(ActivityScenario<WebActivity> scenario, Function<WebActivity,T> fn) {
        AtomicReference<T> result = new AtomicReference<>();
        BoundedActivityAction.onActivity(scenario, a -> result.set(fn.apply(a))); return result.get();
    }
    private static void deliver(ActivityScenario<WebActivity> scenario, boolean export, int result, Uri uri) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            try {
                var callback = WebViewExportActivity.class.getDeclaredMethod(export ? "handleExportArchiveFileResult" : "handleImportArchiveFileResult", ActivityResult.class);
                callback.setAccessible(true);
                callback.invoke(activity, new ActivityResult(result, uri == null ? null : new Intent().setData(uri)));
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
    }
    private static void awaitTitle(ActivityScenario<WebActivity> scenario) {
        ViewerTestReadiness.awaitTitle(scenario, "archive-probe", 12_000);
    }
    private interface Condition { boolean get(); }
    private static void await(Condition condition, String description) {
        long deadline = SystemClock.elapsedRealtime() + 12000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.get()) return; SystemClock.sleep(30); }
        fail(description);
    }
}
