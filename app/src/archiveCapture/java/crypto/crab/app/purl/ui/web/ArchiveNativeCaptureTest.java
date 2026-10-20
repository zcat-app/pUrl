package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;

/** Excluded fixed-input checks of the production native-output primitive; not full archive acceptance. */
@IsolatedTorProbe
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public final class ArchiveNativeCaptureTest {
    private static final String URL = "https://capture.purl.invalid/page";
    private static final AtomicBoolean BUSY = new AtomicBoolean();

    @Test public void captureNativeMhtThroughBoundedFifo() throws Exception {
        exercise("small", 64 * 1024);
    }
    @Test public void refuseNativeFifoOverflowWithoutStoringExcess() throws Exception {
        exercise("overflow", 4096);
    }
    @Test public void retireNativeFifoWriterAfterExplicitCancellation() throws Exception {
        exercise("cancel", 128 * 1024);
    }

    @Test public void refuseLateNativeClaimAfterCancelledCollectorRetirement() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit owned-emulator archive trial", "true".equals(args.getString("purlArchiveCapture")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        final var stage = File.createTempFile("p053-before-native-", ".mht", context.getCacheDir());
        final var replacements = new java.util.ArrayList<ParcelFileDescriptor[]>();
        try {
            final var original = new ArchiveNativeCapture(stage, 4096, () -> true);
            final int stableNumber = original.anchor.getFd();
            assertThrows(java.io.InterruptedIOException.class, original::collect);
            assertTrue(original.noWriterProven); assertFalse(original.callbackSeen);
            assertFalse(original.reader.getFileDescriptor().valid()); assertFalse(original.anchor.getFileDescriptor().valid());
            assertNotNull(original.outputDescriptor); assertFalse(original.outputDescriptor.valid());
            assertNull(original.probe); assertEquals(0, stage.length());
            ParcelFileDescriptor[] reused = null;
            // Own every replacement; never force dup2 over an unrelated process FD.
            for (int i = 0; i < 4 && reused == null; i++) {
                final var pair = ParcelFileDescriptor.createPipe(); replacements.add(pair);
                if (pair[0].getFd() == stableNumber || pair[1].getFd() == stableNumber) reused = pair;
            }
            assertNotNull("Positive actual original descriptor-number reuse", reused);
            final var identity = Os.fstat(reused[0].getFileDescriptor());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    assertFalse("A late dispatch cannot claim its retired/reused pathname", original.beginNative()));
            assertTrue(reused[0].getFileDescriptor().valid()); assertTrue(reused[1].getFileDescriptor().valid());
            assertEquals(identity.st_ino, Os.fstat(reused[0].getFileDescriptor()).st_ino);
            final byte[] control = {83};
            assertEquals(1, Os.write(reused[1].getFileDescriptor(), control, 0, 1));
            control[0] = 0; assertEquals(1, Os.read(reused[0].getFileDescriptor(), control, 0, 1));
            assertEquals(83, control[0]);
            emit(new JSONObject().put("event", "before_native_refusal").put("production_primitive", true)
                    .put("actual_fd_number_reuse", true).put("late_claim", false).put("replacement_io_preserved", true));
        } finally {
            for (final var pair : replacements) for (final var descriptor : pair) descriptor.close();
            Files.deleteIfExists(stage.toPath());
        }
    }

    private static void exercise(String kind, int limit) throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit owned-emulator archive trial", "true".equals(args.getString("purlArchiveCapture")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        assertEquals(Integer.parseInt(args.getString("purlArchiveCaptureExpectedSdk")), android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        emit(new JSONObject().put("event", "identity").put("case", kind).put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("abi", "x86_64").put("page_size", 4096).put("provider", provider.packageName).put("version", provider.versionName)
                .put("fingerprint", android.os.Build.FINGERPRINT));
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var field = TorUtils.class.getDeclaredField("httpClientNoTor"); field.setAccessible(true);
        final var previous = TorUtils.getHttpClient(false);
        final String title = "p053_archive_" + kind;
        final String body = "small".equals(kind) ? "P053_OWNED_CAPTURE" : "q".repeat(8 * 1024);
        final String html = "<!doctype html><html><head><title>" + title + "</title><link rel=icon href='data:,'></head><body>"
                + body + "<a href='https://archive-source.example/post'>Owned link</a></body></html>";
        final var calls = new AtomicInteger();
        final var client = previous.newBuilder().dispatcher(new okhttp3.Dispatcher())
                .connectionPool(new okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS)).addInterceptor(chain -> {
                    if (!URL.equals(chain.request().url().toString()) || !"GET".equals(chain.request().method()))
                        throw new java.io.IOException("Only the fixed owned capture document");
                    calls.incrementAndGet();
                    return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200).message("Owned archive fixture").header("Content-Type", "text/html; charset=utf-8")
                            .header("Cache-Control", "no-store").body(okhttp3.ResponseBody.create(html,
                                    okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
                }).build();
        try {
            SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false); field.set(null, client);
            try (final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
                 final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                final var ready = new AtomicBoolean();
                final long until = SystemClock.elapsedRealtime() + 15000;
                do {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final WebView web = activity.findViewById(R.id.activity_web_view);
                        if (web == null || !title.equals(web.getTitle()) || web.getProgress() != 100) return;
                        assertFalse(web.getSettings().getJavaScriptEnabled()); assertDirect(activity); ready.set(true);
                    });
                    if (ready.get()) break;
                    SystemClock.sleep(50);
                } while (SystemClock.elapsedRealtime() < until);
                assertTrue("Actual owned document and Direct native lease", ready.get());
                final int before = calls.get();
                assertTrue("One original native capture including its control", BUSY.compareAndSet(false, true));
                final File control = File.createTempFile("p053-native-regular-", ".mht", context.getCacheDir());
                final var controlDone = new CountDownLatch(1);
                final var controlResult = new AtomicReference<String>();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView web = activity.findViewById(R.id.activity_web_view);
                    web.saveWebArchive(control.getAbsolutePath(), false, saved -> { controlResult.set(saved); controlDone.countDown(); });
                });
                assertTrue("Regular-file native capture positive", controlDone.await(15, TimeUnit.SECONDS));
                assertEquals(control.getAbsolutePath(), controlResult.get());
                assertTrue(control.length() > 0 && control.length() < 128 * 1024);
                try (final var input = new java.io.FileInputStream(control)) {
                    assertEquals(ArchiveDocument.Format.MHT, ArchiveDocument.read(input, () -> false).format);
                }
                emit(new JSONObject().put("event", "regular_control").put("case", kind).put("bytes", control.length()));
                Files.delete(control.toPath());
                try (final var capture = new Capture(context.getCacheDir(), limit, "cancel".equals(kind))) {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertDirect(activity);
                        final WebView web = activity.findViewById(R.id.activity_web_view);
                        assertTrue("One original native invocation claim", capture.original.beginNative());
                        web.saveWebArchive(capture.pipe.getAbsolutePath(), false, capture::saved);
                    });
                    if ("cancel".equals(kind)) {
                        assertTrue("Original native writer produced actual bytes", capture.firstData.await(8, TimeUnit.SECONDS));
                        BoundedActivityAction.onActivity(scenario, ignored -> capture.cancel());
                    }
                    assertTrue("Actual original native completion callback", capture.callback.await(15, TimeUnit.SECONDS));
                    capture.thread.join(2000); assertFalse("Original collector joined", capture.thread.isAlive());
                    assertNull("Original collector failure", capture.failure.get());
                    assertFalse(capture.reader.getFileDescriptor().valid()); assertFalse(capture.anchor.getFileDescriptor().valid());
                    assertNotNull(capture.original.outputDescriptor); assertFalse(capture.original.outputDescriptor.valid());
                    assertTrue("Stage size cannot exceed original selected bound", capture.stage.length() <= limit);
                    capture.proveNoWriter();
                    if ("small".equals(kind)) {
                        assertEquals(capture.pipe.getAbsolutePath(), capture.savedPath.get());
                        assertTrue("Original FIFO EOF after native completion", capture.eof);
                        assertFalse(capture.overflow); assertTrue(capture.stage.length() > 0);
                        final byte[] bytes = Files.readAllBytes(capture.stage.toPath());
                        final var document = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false);
                        assertEquals(ArchiveDocument.Format.MHT, document.format);
                        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY, document.sourceKind);
                        assertTrue(new String(ArchiveDocument.rawSource(bytes, () -> false).root.html, StandardCharsets.UTF_8)
                                .contains("P053_OWNED_CAPTURE"));
                        assertEquals("https://archive-source.example/post", document.index.links.get(0).url);
                    } else {
                        assertNull("Native writer reports original interrupted/overflow failure", capture.savedPath.get());
                        assertTrue(capture.received > 0);
                        if ("overflow".equals(kind)) {
                            assertTrue(capture.overflow); assertEquals(limit, capture.stage.length());
                        } else assertTrue(capture.cancelled.get());
                    }
                    assertEquals("Capture does not refetch resources", before, calls.get());
                    capture.verified = true;
                    emit(new JSONObject().put("event", "capture_result").put("case", kind).put("limit", limit)
                            .put("stored_bytes", capture.stage.length()).put("received_bytes", capture.received)
                            .put("pipe_capacity", capture.capacity).put("overflow", capture.overflow)
                            .put("callback_success", capture.savedPath.get() != null).put("original_eof", capture.eof)
                            .put("reader_joined", true).put("original_fds_closed", true).put("no_writer_probe", true).put("probe_drained_bytes", capture.probeDrained));
                }
            }
        } finally {
            field.set(null, previous); client.dispatcher().executorService().shutdownNow(); client.connectionPool().evictAll();
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private static void assertDirect(WebActivity activity) {
        try {
            final var field = WebActivity.class.getDeclaredField("renderer"); field.setAccessible(true);
            final var renderer = field.get(activity); assertNotNull(renderer);
            final var leaseField = renderer.getClass().getDeclaredField("lease"); leaseField.setAccessible(true);
            final var lease = (NativeFormProxyCoordinator.RouteLease) leaseField.get(renderer);
            assertNotNull(lease); assertTrue(lease.isCurrent()); assertEquals(NativeRouteIdentity.Policy.DIRECT_HTTP, lease.identity().policy());
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static void emit(JSONObject value) throws org.json.JSONException {
        value.put("wall_ms", System.currentTimeMillis()).put("elapsed_ms", SystemClock.elapsedRealtime());
        final var status = new android.os.Bundle(); status.putString("archive_capture", value.toString());
        InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
        android.util.Log.i("PurlCapture053", value.toString());
    }

    private static final class Capture implements AutoCloseable {
        final File directory, pipe, stage;
        final ParcelFileDescriptor reader, anchor;
        final ArchiveNativeCapture original;
        final CountDownLatch callback = new CountDownLatch(1), firstData = new CountDownLatch(1), release = new CountDownLatch(1);
        final AtomicReference<String> savedPath = new AtomicReference<>(), failure = new AtomicReference<>();
        final AtomicBoolean callbackSeen = new AtomicBoolean(), cancelled = new AtomicBoolean();
        final Thread thread;
        final int capacity;
        volatile long received;
        volatile int probeDrained;
        volatile boolean eof, overflow, noWriterProven, verified;

        Capture(File parent, int limit, boolean holdFirst) throws Exception {
            assertTrue("Original native capture admission retained from its completed control", BUSY.get());
            directory = Files.createTempDirectory(parent.toPath(), "p053-native-capture-").toFile();
            stage = new File(directory, "bounded.mht");
            final var held = new AtomicReference<ArchiveNativeCapture>();
            original = new ArchiveNativeCapture(stage, limit, () -> {
                final var value = held.get();
                if (holdFirst && value != null && value.received > 0 && !cancelled.get()) {
                    assertNotEquals("Only the collector may wait for the controlled UI cancel", android.os.Looper.getMainLooper(), android.os.Looper.myLooper());
                    firstData.countDown();
                    try {
                        if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Controlled UI cancellation not delivered");
                    } catch (InterruptedException error) {
                        Thread.currentThread().interrupt(); throw new IllegalStateException(error);
                    }
                }
                return cancelled.get();
            });
            held.set(original);
            reader = original.reader; anchor = original.anchor;
            pipe = new File(original.destination); capacity = original.capacity;
            final var identity = Os.fstat(reader.getFileDescriptor());
            assertEquals(OsConstants.S_IFIFO, identity.st_mode & OsConstants.S_IFMT);
            assertEquals(identity.st_ino, original.originalInode); assertEquals(identity.st_dev, original.originalDevice);
            assertEquals(4096, capacity);
            thread = new Thread(this::collect, "p053-native-capture"); thread.setDaemon(true); thread.start();
        }
        void saved(String value) {
            savedPath.set(value); original.complete(value); callbackSeen.set(true); callback.countDown();
        }
        void cancel() { cancelled.set(true); release.countDown(); }
        private void collect() {
            try { original.collect(); }
            catch (java.io.IOException error) {
                if (!(original.overflow && "Native archive output exceeds limit".equals(error.getMessage()))
                        && !(cancelled.get() && error instanceof java.io.InterruptedIOException))
                    failure.set(error.getClass().getSimpleName() + ": " + error.getMessage());
            } catch (Throwable error) { failure.set(error.toString()); }
            finally {
                received = original.received; probeDrained = original.probeDrained;
                eof = original.eof; overflow = original.overflow; noWriterProven = original.noWriterProven;
            }
        }
        void proveNoWriter() throws Exception {
            assertTrue(callbackSeen.get()); assertTrue("Original production collector proves same-inode EOF", original.noWriterProven);
            assertFalse(reader.getFileDescriptor().valid()); assertFalse(anchor.getFileDescriptor().valid());
            assertNotNull(original.probe); assertFalse(original.probe.getFileDescriptor().valid());
            assertNotNull(original.outputDescriptor); assertFalse(original.outputDescriptor.valid());
            assertTrue(original.probeDrained <= original.capacity);
        }
        @Override public void close() throws Exception {
            cancel(); thread.join(2000);
            emit(new JSONObject().put("event", "capture_cleanup").put("callback_seen", callbackSeen.get())
                    .put("production_primitive", true).put("callback_success", savedPath.get() != null)
                    .put("received_bytes", original.received).put("stored_bytes", stage.length())
                    .put("collector_alive", thread.isAlive()).put("reader_fd_valid", reader.getFileDescriptor().valid())
                    .put("anchor_fd_valid", anchor.getFileDescriptor().valid()).put("eof", original.eof).put("overflow", original.overflow)
                    .put("output_fd_valid", original.outputDescriptor != null && original.outputDescriptor.valid())
                    .put("verified", verified).put("no_writer_proven", original.noWriterProven).put("probe_drained_bytes", original.probeDrained)
                    .put("probe_fd_valid", original.probe != null && original.probe.getFileDescriptor().valid())
                    .put("failure", failure.get() == null ? JSONObject.NULL : failure.get()));
            if (original.noWriterProven && !thread.isAlive() && !reader.getFileDescriptor().valid()
                    && !anchor.getFileDescriptor().valid() && original.probe != null && !original.probe.getFileDescriptor().valid()
                    && original.outputDescriptor != null && !original.outputDescriptor.valid()) {
                BUSY.set(false);
                if (verified) { Files.deleteIfExists(stage.toPath()); Files.delete(directory.toPath()); }
            }
        }
    }
}
