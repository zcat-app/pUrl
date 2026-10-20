package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pController;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Terminal proxy refusal: exact isolated method only; quarantine lasts until actual process death. */
@IsolatedTorProbe @RunWith(AndroidJUnit4.class)
public final class ArchiveQuarantinedChildDeviceTest {
    private static final String METHOD = "crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay";
    private static final String URL = "http://demo.i2p/a?q=1#saved";
    private static final byte[] BYTES = ("<!doctype html><title>P053_QUARANTINE</title><a href='" + URL + "'>Visit</a>").getBytes(StandardCharsets.UTF_8);
    private Context context;
    private boolean preferencesSaved, oldJs, oldTor, oldSafe, torRunning;
    private long torGeneration;
    private Object oldPreparation;
    private NativeFormProxyCoordinator coordinator;
    private FailedClear backend;
    private WebView routeOwner;
    private ActivityScenario<WebActivity> screen;
    private File source;
    private final AtomicInteger requests = new AtomicInteger(), launches = new AtomicInteger();
    private android.app.Instrumentation.ActivityMonitor monitor;

    @Test public void failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay() throws Exception {
        assertEquals(METHOD, InstrumentationRegistry.getArguments().getString("class"));
        assertEquals("true", InstrumentationRegistry.getArguments().getString("purlTerminalProxyTrial"));
        assertTrue(android.os.Build.VERSION.SDK_INT == 30 || android.os.Build.VERSION.SDK_INT == 36);
        assertEquals("ranchu", android.os.Build.HARDWARE);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        android.util.Log.i("P053QuarantineCell", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context); oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context); preferencesSaved = true;
        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false));
        assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, false));
        torRunning = TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class);
        main(() -> {
            final var previous = NativeFormProxyCoordinator.getInstance(context);
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE, previous.availability());
            assertNull(WebActivity.beforeArchiveChildLaunchForTests);
            assertFalse(WebActivity.deferChildLaunchForTests);
            oldPreparation = field(controller(), "active"); torGeneration = TorController.get(context).snapshot().generation;
            backend = new FailedClear((NativeFormProxyCoordinator.Backend) field(previous, "backend"));
            coordinator = new NativeFormProxyCoordinator(backend); NativeFormProxyCoordinator.setInstanceForTests(coordinator);
            routeOwner = new WebView(context);
            coordinator.acquire(routeOwner, NativeRouteIdentity.direct(), new NativeFormProxyCoordinator.RouteCallback() {
                public void acquired(NativeFormProxyCoordinator.RouteLease lease) { assertTrue(lease.isCurrent()); }
                public void failed(NativeFormProxyCoordinator.Failure failure) { throw new AssertionError(failure); }
                public void invalidated(NativeFormProxyCoordinator.Failure failure) { }
            });
            WebActivity.beforeArchiveChildLaunchForTests = intent -> launches.incrementAndGet();
            return null;
        });
        monitor = InstrumentationRegistry.getInstrumentation().addMonitor(I2pVisitActivity.class.getName(), null, false);
        await(() -> main(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.READY && backend.applied == 1), "Actual native broker and Android proxy application");
        source = File.createTempFile("p053-quarantine-", ".html", context.getCacheDir()); Files.write(source.toPath(), BYTES);
        screen = ActivityScenario.launch(new Intent(context, WebActivity.class));
        BoundedActivityAction.onActivity(screen, a -> { observe(a); a.onArchiveSelected(Uri.fromFile(source)); });
        await(() -> read(a -> a.hasRendererForTests() && "P053_QUARANTINE".equals(((WebView) a.findViewById(R.id.activity_web_view)).getTitle())), "Original offline snapshot rendered");
        final var snapshot = read(WebActivity::archiveSnapshotForTests); assertArrayEquals(BYTES, Files.readAllBytes(snapshot.file.toPath()));
        assertEquals(1, snapshot.document.index.links.size()); assertEquals(URL, snapshot.document.index.links.get(0).url);
        Files.delete(source.toPath()); noVisit();
        main(() -> {
            routeOwner.destroy(); coordinator.releaseAfterDestroy(routeOwner); routeOwner = null; return null;
        });
        await(() -> main(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.QUARANTINED
                && backend.failures == 1 && backend.late != null
                && ((NativeRouteRuntime) field(coordinator, "runtime")).state() == NativeRouteRuntime.State.EMPTY), "Failed original clear retains quarantine after actual native retirement");
        for (int attempt = 0; attempt < 2; attempt++) {
            final var reader = read(a -> { final var readers = (List<?>) field(field(a, "renderer"), "readers"); assertEquals(1, readers.size()); return readers.get(0); });
            BoundedActivityAction.onActivity(screen, a -> {
                assertTrue(a.findViewById(R.id.archive_links).performClick()); final var links = dialog(a);
                assertEquals(1, links.getListView().getCount());
                assertTrue(links.getListView().performItemClick(links.getListView().getChildAt(0), 0, links.getListView().getAdapter().getItemId(0)));
                assertEquals(a.getString(R.string.archive_i2p_confirmation, URL, a.getString(R.string.i2p_visit_start), a.getString(R.string.load_page)),
                        ((TextView) dialog(a).findViewById(android.R.id.message)).getText().toString());
                assertTrue(dialog(a).getButton(AlertDialog.BUTTON_POSITIVE).performClick());
            });
            await(() -> read(a -> !a.hasPendingArchiveChildForTests() && !a.hasRendererForTests()), "Quarantined route refuses confirmed I2P child");
            assertTrue((Boolean) field(reader, "released")); assertSame(snapshot, read(WebActivity::archiveSnapshotForTests)); noVisit();
            main(() -> { if (backend.late != null) { final var late = backend.late; backend.late = null; late.run(); } coordinator.retryRetirement(); return null; });
            BoundedActivityAction.onActivity(screen, WebActivity::continueArchiveChildForTests);
            assertQuarantined(); noVisit();
            BoundedActivityAction.onActivity(screen, a -> { observe(a); assertTrue(a.findViewById(R.id.archive_display_snapshot).performClick()); });
            await(() -> read(a -> a.hasRendererForTests() && "P053_QUARANTINE".equals(((WebView) a.findViewById(R.id.activity_web_view)).getTitle())), "Explicit same-byte offline recovery");
            assertSame(snapshot, read(WebActivity::archiveSnapshotForTests)); assertArrayEquals(BYTES, Files.readAllBytes(snapshot.file.toPath()));
            BoundedActivityAction.onActivity(screen, ArchiveQuarantinedChildDeviceTest::settings); noVisit();
            if (attempt == 0) {
                screen.recreate();
                await(() -> read(a -> a.hasRendererForTests() && "P053_QUARANTINE".equals(((WebView) a.findViewById(R.id.activity_web_view)).getTitle())), "Recreation retains only offline bytes");
                BoundedActivityAction.onActivity(screen, this::observe); assertSame(snapshot, read(WebActivity::archiveSnapshotForTests)); noVisit();
            }
        }
        assertQuarantined();
        android.util.Log.i("PurlArchive053", "originalProxyApplied=1 clearException=1 originalNativeRetired=true quarantineRetained=true lateClearIgnored=true childLaunches=0 explicitLocalRecoveries=2");
    }
    private void assertQuarantined() throws Exception {
        main(() -> { assertSame(coordinator, NativeFormProxyCoordinator.getInstance(context));
            assertEquals(NativeFormProxyCoordinator.Availability.QUARANTINED, coordinator.availability());
            assertEquals(1, backend.failures); assertEquals(1, backend.applied);
            assertEquals(NativeRouteRuntime.State.EMPTY, ((NativeRouteRuntime) field(coordinator, "runtime")).state()); return null; });
    }
    private void noVisit() throws Exception {
        assertEquals(0, requests.get()); assertEquals(0, launches.get()); assertEquals(0, monitor.getHits());
        main(() -> { assertSame(oldPreparation, field(controller(), "active")); assertEquals(torGeneration, TorController.get(context).snapshot().generation); return null; });
        assertEquals(torRunning, TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
    }
    private static void settings(WebActivity a) {
        final WebView view = a.findViewById(R.id.activity_web_view); assertFalse(view.getSettings().getJavaScriptEnabled());
        assertTrue(view.getSettings().getLoadsImagesAutomatically()); assertTrue(view.getSettings().getBlockNetworkLoads());
        assertFalse(view.getSettings().getAllowContentAccess());
        assertEquals("0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
    }
    private static AlertDialog dialog(WebActivity a) { return (AlertDialog) field(field(a, "archiveLinks"), "dialog"); }
    private void observe(WebActivity a) { set(a, "admittedRequestObserverForTests", (Consumer<Object>) ignored -> requests.incrementAndGet()); }
    private <T> T read(Function<WebActivity,T> action) { final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(screen, a -> result.set(action.apply(a))); return result.get(); }
    private static Object controller() {
        try { final var m = I2pController.class.getDeclaredMethod("get"); m.setAccessible(true); return m.invoke(null); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static Object field(Object object, String name) {
        for (Class<?> c = object.getClass(); c != null; c = c.getSuperclass()) {
            try { final var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(object); }
            catch (NoSuchFieldException absent) { } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        } throw new AssertionError("Missing original field " + name);
    }
    private static void set(Object object, String name, Object value) {
        try { final var f = WebActivity.class.getDeclaredField(name); f.setAccessible(true); f.set(object, value); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static <T> T main(Callable<T> action) throws Exception {
        final var task = new FutureTask<T>(action); final var handler = new Handler(Looper.getMainLooper()); assertTrue(handler.post(task));
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (ExecutionException e) { if (e.getCause() instanceof Error error) throw error; if (e.getCause() instanceof Exception exception) throw exception; throw new AssertionError(e.getCause()); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }
    private static final class FailedClear implements NativeFormProxyCoordinator.Backend {
        final NativeFormProxyCoordinator.Backend delegate; int applied, failures; Runnable late;
        FailedClear(NativeFormProxyCoordinator.Backend delegate) { this.delegate = delegate; }
        public void assertMainThread() { delegate.assertMainThread(); }
        public boolean isSupported() { return delegate.isSupported(); }
        public void apply(java.net.InetSocketAddress endpoint, Runnable completion) { delegate.apply(endpoint, () -> { applied++; completion.run(); }); }
        public void clear(Runnable completion) { assertMainThread(); assertNull(late); failures++; late = completion; throw new IllegalStateException("Controlled original proxy clear failure"); }
        public void post(Runnable action) { delegate.post(action); }
    }
    @After public void after() throws Exception {
        if (context == null) return;
        final var failures = new ArrayList<Throwable>();
        cleanup(failures, () -> main(() -> {
            WebActivity.beforeArchiveChildLaunchForTests = null;
            if (routeOwner != null) { routeOwner.destroy(); coordinator.releaseAfterDestroy(routeOwner); routeOwner = null; }
            return null;
        }));
        if (screen != null) cleanup(failures, () -> {
            if (screen.getState() != Lifecycle.State.DESTROYED) BoundedActivityAction.onActivity(screen, Activity::finish);
            await(() -> screen.getState() == Lifecycle.State.DESTROYED, "Original local renderer destroyed"); screen.close();
        });
        if (coordinator != null) cleanup(failures, this::assertQuarantined);
        // Never replace the quarantined singleton, forge IDLE or invoke real clear to recover.
        // This exact isolated run ends only with the runner's original process/emulator retirement.
        if (monitor != null) cleanup(failures, () -> InstrumentationRegistry.getInstrumentation().removeMonitor(monitor));
        if (source != null) cleanup(failures, () -> Files.deleteIfExists(source.toPath()));
        if (preferencesSaved) {
            cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, oldJs)));
            cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor)));
            cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe)));
        }
        if (!failures.isEmpty()) { final Throwable first = failures.get(0); for (int i = 1; i < failures.size(); i++) first.addSuppressed(failures.get(i));
            if (first instanceof Error error) throw error; if (first instanceof Exception error) throw error; throw new AssertionError(first); }
    }
    @FunctionalInterface private interface Action { void run() throws Exception; }
    private static void cleanup(List<Throwable> failures, Action action) { try { action.run(); } catch (Exception | AssertionError e) { failures.add(e); } }
    @FunctionalInterface private interface Check { boolean get() throws Exception; }
    private static void await(Check check, String label) throws Exception {
        final long end = SystemClock.elapsedRealtime() + 15000;
        do { if (check.get()) return; SystemClock.sleep(25); } while (SystemClock.elapsedRealtime() < end); fail(label + " did not complete");
    }
}
