package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.ActivityNotFoundException;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Local adverse ownership only. Actual native proxy/broker; never I2P Start or fake readiness. */
@RunWith(AndroidJUnit4.class)
public final class ArchiveI2pChildDeviceTest {
    private static final String URL = "http://demo.i2p/a?q=1#saved";
    private static final byte[] BYTES = ("<!doctype html><title>P053_LOCAL_ADVERSE</title><a href='" + URL + "'>Visit</a>").getBytes(StandardCharsets.UTF_8);
    private Context context;
    private boolean oldJs, oldTor, oldSafe, torRunning;
    private String oldLanguage;
    private long torGeneration;
    private Object oldPreparation;
    private NativeFormProxyCoordinator previous, coordinator;
    private HeldClear backend;
    private WebView routeOwner;
    private final List<ActivityScenario<WebActivity>> screens = new ArrayList<>();
    private final List<File> sources = new ArrayList<>();
    private final AtomicInteger requests = new AtomicInteger(), launches = new AtomicInteger();
    private android.app.Instrumentation.ActivityMonitor monitor;

    @Before public void before() throws Exception {
        android.util.Log.i("P053ArchiveAdverseCell", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context); oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context); oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false)); assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, false));
        torRunning = TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class);
        main(() -> {
            assertFalse(WebActivity.deferChildLaunchForTests); assertNull(WebActivity.afterRendererDestroyForTests);
            assertNull(WebActivity.beforeArchiveChildLaunchForTests);
            previous = coordinator = NativeFormProxyCoordinator.getInstance(context);
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE, coordinator.availability());
            oldPreparation = field(controller(), "active"); torGeneration = TorController.get(context).snapshot().generation;
            return null;
        });
        monitor = InstrumentationRegistry.getInstrumentation().addMonitor(I2pVisitActivity.class.getName(), null, false);
    }
    @After public void after() throws Exception {
        final var failures = new ArrayList<Throwable>();
        cleanup(failures, () -> main(() -> {
            WebActivity.deferChildLaunchForTests = false; WebActivity.afterRendererDestroyForTests = null;
            WebActivity.beforeArchiveChildLaunchForTests = null;
            if (backend != null) backend.release();
            if (routeOwner != null) { routeOwner.destroy(); coordinator.releaseAfterDestroy(routeOwner); routeOwner = null; }
            return null;
        }));
        for (final var screen : new ArrayList<>(screens)) cleanup(failures, () -> close(screen));
        cleanup(failures, () -> await(() -> main(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE), "Original coordinator idle"));
        cleanup(failures, () -> main(() -> { if (coordinator != previous) { assertEquals(NativeFormProxyCoordinator.Availability.IDLE, coordinator.availability()); NativeFormProxyCoordinator.setInstanceForTests(previous); } return null; }));
        if (monitor != null) cleanup(failures, () -> InstrumentationRegistry.getInstrumentation().removeMonitor(monitor));
        for (final var source : sources) cleanup(failures, () -> Files.deleteIfExists(source.toPath()));
        cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, oldJs)));
        cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor)));
        cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe)));
        cleanup(failures, () -> assertTrue(SharedPreferencesUtils.setAppLanguage(context, oldLanguage)));
        if (!failures.isEmpty()) {
            final Throwable first = failures.get(0); for (int i = 1; i < failures.size(); i++) first.addSuppressed(failures.get(i));
            if (first instanceof Error error) throw error; if (first instanceof Exception error) throw error; throw new AssertionError(first);
        }
    }

    @Test public void cancelledPendingI2pChildCannotLaunchAfterFinalBoundaryRelease() throws Exception { pending(0); }
    @Test public void pausedPendingI2pChildCannotLaunchAfterResume() throws Exception { pending(1); }
    @Test public void recreatedPendingI2pChildCannotUseOriginalConfirmation() throws Exception { pending(2); }
    @Test public void finishedPendingI2pParentCannotLaunchLater() throws Exception { pending(3); }

    @Test public void localRecoverySurvivesInterruptionInBothSkins() throws Exception {
        final var originalAppearance = SharedPreferencesUtils.getAppearance(context);
        try {
            for (final var skin : crypto.crab.app.purl.utils.Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin)));
                final var parent = local();
                final var snapshot = read(parent, WebActivity::archiveSnapshotForTests);
                main(() -> { WebActivity.deferChildLaunchForTests = true; return null; });
                confirm(parent);
                await(() -> read(parent, WebActivity::hasPendingArchiveChildForTests), "Confirmed child held");
                BoundedActivityAction.onActivity(parent, a -> assertTrue(a.findViewById(R.id.archive_pending_cancel).performClick()));
                main(() -> { WebActivity.deferChildLaunchForTests = false; return null; });
                final var guideMonitor = InstrumentationRegistry.getInstrumentation().addMonitor(
                        crypto.crab.app.purl.ui.UserGuideActivity.class.getName(), null, false);
                Activity guide = null;
                try {
                    BoundedActivityAction.onActivity(parent, a -> assertTrue(a.findViewById(R.id.archive_display_snapshot).performClick()));
                    SystemClock.sleep(100);
                    final WebActivity viewer = read(parent, a -> a);
                    main(() -> {
                        final WebView view = viewer.findViewById(R.id.activity_web_view);
                        android.util.Log.i("P054LocalRecovery", "skin=" + skin + " before interruption progress=" + view.getProgress());
                        viewer.startActivity(new Intent(viewer, crypto.crab.app.purl.ui.UserGuideActivity.class)); return null;
                    });
                    guide = InstrumentationRegistry.getInstrumentation().waitForMonitorWithTimeout(guideMonitor, 10000);
                    assertNotNull("Guide covers Viewer", guide);
                    await(() -> parent.getState() == Lifecycle.State.CREATED, "Viewer stopped behind Guide");
                    final Activity displayed = guide;
                    main(() -> { displayed.finish(); return null; });
                    await(() -> parent.getState() == Lifecycle.State.RESUMED, "Viewer resumed");
                    await(() -> read(parent, a -> a.hasRendererForTests()
                            && "P053_LOCAL_ADVERSE".equals(((WebView) a.findViewById(R.id.activity_web_view)).getTitle())),
                            "Local page survives interruption");
                    assertSame(snapshot, read(parent, WebActivity::archiveSnapshotForTests));
                    assertArrayEquals(BYTES, Files.readAllBytes(snapshot.file.toPath()));
                    BoundedActivityAction.onActivity(parent, ArchiveI2pChildDeviceTest::settings);
                    noVisit();
                } finally {
                    if (guide != null) { final Activity displayed = guide; main(() -> { if (!displayed.isDestroyed()) displayed.finish(); return null; }); }
                    InstrumentationRegistry.getInstrumentation().removeMonitor(guideMonitor);
                    close(parent);
                }
            }
        } finally { assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> originalAppearance)); }
    }
    private void pending(int mode) throws Exception {
        final var parent = local(); final var snapshot = read(parent, WebActivity::archiveSnapshotForTests);
        final WebView original = read(parent, a -> a.findViewById(R.id.activity_web_view));
        final Object reader = read(parent, ArchiveI2pChildDeviceTest::reader);
        final var destroyed = new AtomicReference<WebView>(); final var liveAtDestroy = new AtomicBoolean();
        main(() -> {
            WebActivity.deferChildLaunchForTests = true;
            WebActivity.afterRendererDestroyForTests = view -> { if (view == original) { destroyed.set(view); liveAtDestroy.set(!(Boolean) field(reader, "released")); } };
            WebActivity.beforeArchiveChildLaunchForTests = intent -> launches.incrementAndGet(); return null;
        });
        confirm(parent);
        await(() -> read(parent, WebActivity::hasPendingArchiveChildForTests), "Confirmed I2P child held at actual final boundary");
        final WebActivity owner = read(parent, a -> a); final Object operation = read(parent, a -> field(a, "pendingChild"));
        assertSame(original, destroyed.get()); assertTrue(liveAtDestroy.get()); assertTrue((Boolean) field(reader, "released"));
        assertFalse(read(parent, WebActivity::hasRendererForTests)); assertArrayEquals(BYTES, Files.readAllBytes(snapshot.file.toPath()));
        if (mode == 0) BoundedActivityAction.onActivity(parent, a -> assertTrue(a.findViewById(R.id.archive_pending_cancel).performClick()));
        else if (mode == 1) { parent.moveToState(Lifecycle.State.CREATED); parent.moveToState(Lifecycle.State.RESUMED); }
        else if (mode == 2) parent.recreate();
        else close(parent);
        main(() -> { WebActivity.deferChildLaunchForTests = false; stale(owner, operation); return null; });
        noVisit();
        if (mode != 3) {
            assertFalse(read(parent, WebActivity::hasPendingArchiveChildForTests));
            assertFalse(read(parent, WebActivity::hasRendererForTests)); assertSame(snapshot, read(parent, WebActivity::archiveSnapshotForTests));
            recover(parent, snapshot); noVisit();
        } else await(() -> !snapshot.file.exists(), "Closed snapshot owner releases original bytes");
    }

    @Test public void failedActualI2pLaunchRevokesGrantAndRetainsExplicitLocalRecovery() throws Exception {
        final var parent = local(); final var snapshot = read(parent, WebActivity::archiveSnapshotForTests);
        final WebActivity owner = read(parent, a -> a); final var attempted = new AtomicReference<Intent>();
        main(() -> { WebActivity.beforeArchiveChildLaunchForTests = intent -> {
            assertFalse(owner.hasRendererForTests()); launches.incrementAndGet(); attempted.set(new Intent(intent));
            throw new ActivityNotFoundException("Controlled original launch-boundary failure");
        }; return null; });
        confirm(parent); await(() -> attempted.get() != null, "Actual launch attempted after parent destruction");
        main(() -> { WebActivity.beforeArchiveChildLaunchForTests = null; assertNull(ArchiveOnlineActivity.consumeI2pEntry(attempted.get())); return null; });
        assertEquals(1, launches.get()); assertEquals(0, monitor.getHits()); assertFalse(read(parent, WebActivity::hasPendingArchiveChildForTests));
        BoundedActivityAction.onActivity(parent, WebActivity::continueArchiveChildForTests);
        recover(parent, snapshot); assertEquals(1, launches.get()); assertNoEngineOrRequests(); assertEquals(0, monitor.getHits());
    }

    @Test public void actualHeldProxyClearCannotLaunchCancelledOrRecreatedI2pConfirmation() throws Exception {
        for (int mode = 0; mode < 2; mode++) {
            main(() -> {
                if (backend == null) {
                    backend = new HeldClear((NativeFormProxyCoordinator.Backend) field(previous, "backend"));
                    coordinator = new NativeFormProxyCoordinator(backend); NativeFormProxyCoordinator.setInstanceForTests(coordinator);
                }
                assertEquals(NativeFormProxyCoordinator.Availability.IDLE, coordinator.availability());
                routeOwner = new WebView(context);
                coordinator.acquire(routeOwner, NativeRouteIdentity.direct(), new NativeFormProxyCoordinator.RouteCallback() {
                    public void acquired(NativeFormProxyCoordinator.RouteLease lease) { assertTrue(lease.isCurrent()); }
                    public void failed(NativeFormProxyCoordinator.Failure reason) { throw new AssertionError(reason); }
                    public void invalidated(NativeFormProxyCoordinator.Failure reason) { }
                }); return null;
            });
            await(() -> main(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.READY), "Actual Direct native broker and Android proxy applied");
            final var parent = local(); final var snapshot = read(parent, WebActivity::archiveSnapshotForTests);
            main(() -> {
                backend.hold = true; routeOwner.destroy(); coordinator.releaseAfterDestroy(routeOwner); routeOwner = null; return null;
            });
            await(() -> main(() -> backend.pending != null && coordinator.availability() == NativeFormProxyCoordinator.Availability.CLEARING), "Actual provider clear completed but original notification held");
            confirm(parent);
            assertTrue(read(parent, WebActivity::hasPendingArchiveChildForTests)); assertFalse(read(parent, WebActivity::hasRendererForTests));
            final WebActivity owner = read(parent, a -> a); final Object operation = read(parent, a -> field(a, "pendingChild")); noVisit();
            if (mode == 0) BoundedActivityAction.onActivity(parent, a -> assertTrue(a.findViewById(R.id.archive_pending_cancel).performClick()));
            else parent.recreate();
            main(() -> { backend.release(); return null; });
            await(() -> main(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE
                    && ((NativeRouteRuntime) field(coordinator, "runtime")).state() == NativeRouteRuntime.State.EMPTY), "Original real native broker/proxy retirement");
            main(() -> { stale(owner, operation); return null; }); noVisit();
            assertSame(snapshot, read(parent, WebActivity::archiveSnapshotForTests)); assertFalse(read(parent, WebActivity::hasRendererForTests));
            recover(parent, snapshot); noVisit(); close(parent);
        }
    }

    @Test public void displayedFourLocaleI2pCategoryAndConfirmationCancelRemainLocal() throws Exception {
        for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, locale)); final var parent = local();
            final WebView original = read(parent, a -> a.findViewById(R.id.activity_web_view));
            BoundedActivityAction.onActivity(parent, a -> {
                assertEquals(locale, a.getResources().getConfiguration().getLocales().get(0).getLanguage());
                select(a); assertTrue(dialog(a).getButton(AlertDialog.BUTTON_NEGATIVE).performClick()); settings(a);
            });
            assertSame(original, read(parent, a -> a.findViewById(R.id.activity_web_view))); noVisit(); close(parent);
        }
    }

    private ActivityScenario<WebActivity> local() throws Exception {
        final File source = File.createTempFile("p053-owned-local-adverse-", ".html", context.getCacheDir()); sources.add(source); Files.write(source.toPath(), BYTES);
        final ActivityScenario<WebActivity> screen = ActivityScenario.launch(new Intent(context, WebActivity.class)); screens.add(screen);
        BoundedActivityAction.onActivity(screen, a -> {
            a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            observe(a); a.onArchiveSelected(Uri.fromFile(source));
        });
        await(() -> read(screen, a -> a.hasRendererForTests() && "P053_LOCAL_ADVERSE".equals(((WebView) a.findViewById(R.id.activity_web_view)).getTitle())), "Actual local archive rendered");
        final var snapshot = read(screen, WebActivity::archiveSnapshotForTests); assertArrayEquals(BYTES, Files.readAllBytes(snapshot.file.toPath()));
        assertEquals(1, snapshot.document.index.links.size()); assertEquals(URL, snapshot.document.index.links.get(0).url);
        BoundedActivityAction.onActivity(screen, ArchiveI2pChildDeviceTest::settings); Files.delete(source.toPath()); noVisit(); return screen;
    }
    private void recover(ActivityScenario<WebActivity> parent, ArchiveSnapshotSession.Snapshot snapshot) throws Exception {
        BoundedActivityAction.onActivity(parent, a -> { observe(a); assertTrue(a.findViewById(R.id.archive_display_snapshot).performClick()); });
        await(() -> read(parent, a -> a.hasRendererForTests() && "P053_LOCAL_ADVERSE".equals(((WebView) a.findViewById(R.id.activity_web_view)).getTitle())), "Explicit same-byte local recovery");
        assertSame(snapshot, read(parent, WebActivity::archiveSnapshotForTests)); assertArrayEquals(BYTES, Files.readAllBytes(snapshot.file.toPath()));
        assertEquals(URL, snapshot.document.index.links.get(0).url); BoundedActivityAction.onActivity(parent, ArchiveI2pChildDeviceTest::settings);
    }
    private void confirm(ActivityScenario<WebActivity> parent) { BoundedActivityAction.onActivity(parent, a -> { select(a); assertTrue(dialog(a).getButton(AlertDialog.BUTTON_POSITIVE).performClick()); }); }
    private static void select(WebActivity a) {
        assertTrue(a.findViewById(R.id.archive_links).performClick()); final var list = findList(dialog(a).getWindow().getDecorView());
        assertNotNull(list); assertEquals(1, list.getCount());
        assertTrue(list.getAdapter().getItem(0).toString().contains(a.getString(R.string.destination_eepsite)));
        assertTrue(list.performItemClick(list.getAdapter().getView(0, null, list), 0, list.getAdapter().getItemId(0)));
        final var message = findUrlMessage(dialog(a).getWindow().getDecorView()); assertNotNull(message);
        assertEquals(a.getString(R.string.archive_i2p_confirmation, URL, a.getString(R.string.i2p_visit_start), a.getString(R.string.load_page)),
                message.canonicalText());
    }
    private static android.widget.ListView findList(android.view.View view) {
        if (view instanceof android.widget.ListView list) return list;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            final var found = findList(group.getChildAt(i)); if (found != null) return found;
        }
        return null;
    }
    private static ViewerUrlTextView findUrlMessage(android.view.View view) {
        if (view instanceof ViewerUrlTextView message && view.isShown()) return message;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            final var found = findUrlMessage(group.getChildAt(i)); if (found != null) return found;
        }
        return null;
    }
    private static AlertDialog dialog(WebActivity a) { return (AlertDialog) field(field(a, "archiveLinks"), "dialog"); }
    private static void settings(WebActivity a) {
        final WebView view = a.findViewById(R.id.activity_web_view); assertFalse(view.getSettings().getJavaScriptEnabled());
        assertTrue(view.getSettings().getLoadsImagesAutomatically()); assertTrue(view.getSettings().getBlockNetworkLoads()); assertFalse(view.getSettings().getAllowContentAccess());
        assertEquals("0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
        assertEquals(a.getString(R.string.destination_offline_snapshot) + "\n" + a.getString(R.string.destination_source_unknown), ((TextView) a.findViewById(R.id.archive_source_category)).getText().toString());
    }
    private static Object reader(WebActivity a) { final var readers = (List<?>) field(field(a, "renderer"), "readers"); assertEquals(1, readers.size()); return readers.get(0); }
    private void observe(WebActivity a) { set(a, "admittedRequestObserverForTests", (Consumer<Object>) ignored -> requests.incrementAndGet()); }
    private void noVisit() throws Exception { assertEquals(0, launches.get()); assertEquals(0, monitor.getHits()); assertNoEngineOrRequests(); }
    private void assertNoEngineOrRequests() throws Exception {
        assertEquals(0, requests.get()); main(() -> { assertSame(oldPreparation, field(controller(), "active")); assertEquals(torGeneration, TorController.get(context).snapshot().generation); return null; });
        assertEquals(torRunning, TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
    }
    private void close(ActivityScenario<WebActivity> screen) throws Exception {
        if (screen.getState() != Lifecycle.State.DESTROYED) BoundedActivityAction.onActivity(screen, Activity::finish);
        await(() -> screen.getState() == Lifecycle.State.DESTROYED, "Original parent actually destroyed"); screen.close(); screens.remove(screen);
    }
    private static void stale(WebActivity a, Object operation) {
        try { final var m = WebActivity.class.getDeclaredMethod("progressArchiveChild", operation.getClass()); m.setAccessible(true); m.invoke(a, operation); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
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
    private static <T> T read(ActivityScenario<WebActivity> screen, Function<WebActivity,T> action) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(screen, a -> result.set(action.apply(a))); return result.get();
    }
    private static <T> T main(Callable<T> action) throws Exception {
        final var task = new FutureTask<T>(action); final var handler = new Handler(Looper.getMainLooper()); assertTrue(handler.post(task));
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (ExecutionException e) { if (e.getCause() instanceof Error error) throw error; if (e.getCause() instanceof Exception exception) throw exception; throw new AssertionError(e.getCause()); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }
    private static final class HeldClear implements NativeFormProxyCoordinator.Backend {
        final NativeFormProxyCoordinator.Backend delegate; boolean hold; Runnable pending;
        HeldClear(NativeFormProxyCoordinator.Backend delegate) { this.delegate = delegate; }
        public void assertMainThread() { delegate.assertMainThread(); }
        public boolean isSupported() { return delegate.isSupported(); }
        public void apply(java.net.InetSocketAddress endpoint, Runnable completion) { delegate.apply(endpoint, completion); }
        public void clear(Runnable completion) { delegate.clear(() -> { if (hold) { assertNull(pending); hold = false; pending = completion; } else completion.run(); }); }
        public void post(Runnable action) { delegate.post(action); }
        void release() { assertMainThread(); hold = false; final var original = pending; pending = null; if (original != null) original.run(); }
    }
    @FunctionalInterface private interface Action { void run() throws Exception; }
    private static void cleanup(List<Throwable> failures, Action action) { try { action.run(); } catch (Exception | AssertionError e) { failures.add(e); } }
    @FunctionalInterface private interface Check { boolean get() throws Exception; }
    private static void await(Check check, String label) throws Exception {
        final long end = SystemClock.elapsedRealtime() + 15000;
        do { if (check.get()) return; SystemClock.sleep(25); } while (SystemClock.elapsedRealtime() < end); fail(label + " did not complete");
    }
}
