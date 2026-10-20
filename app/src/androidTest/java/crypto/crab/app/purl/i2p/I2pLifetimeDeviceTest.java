package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.widget.TextView;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.lifecycle.Lifecycle;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.file.Files;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Assume;
import org.junit.Test;

/** Real ordinary private-process lifetime checks, never an ordinary suite member. */
@IsolatedTorProbe
public final class I2pLifetimeDeviceTest {
    @Test public void realBackgroundRetiresOriginalRouteAndReturnRequiresFreshStartAndLoad() throws Exception {
        Assume.assumeTrue("Explicit lifetime functional check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pLifetime")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName()); I2pRunAdmission.requireAvailable();
        final var old = main(() -> (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (old != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE, main(() -> old.owner.snapshot().retirement));
        assertNull("Existing private work is never displaced", worker(context));
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final byte[] priorIdentity = Files.isRegularFile(key) ? boundedIdentity(key) : null;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var accepted = names.refresh();
            if (accepted.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                        names.commitAccepted(names.prepare(accepted, java.util.List.of())).status);
            else assertEquals("Existing naming authority is preserved", I2pNamingStore.Status.PRESENT, accepted.status);
        }
        final var oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final String url = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/en/";
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> activity.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            final var lastRefusal = new AtomicReference<I2pController.StartRefusal>();
            I2pBrowsingDeviceTest.await(scenario, activity -> {
                final var refusal = I2pController.get().startRefusal(activity, I2pVisitDestination.parse(url));
                if (lastRefusal.getAndSet(refusal) != refusal) {
                    final var status = new android.os.Bundle();
                    status.putString("i2p_admission", refusal.name());
                    final var parent = (AndroidI2pParentAdmission) I2pBrowsingDeviceTest.field(I2pController.get(), "parentFacts");
                    status.putString("i2p_visibility", parent.snapshot().visibility.name());
                    status.putString("i2p_facts_refusal", parent.snapshot().refusal.name());
                    status.putBoolean("i2p_activity_finishing", activity.isFinishing());
                    status.putBoolean("i2p_activity_destroyed", activity.isDestroyed());
                    InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
                }
                return refusal == I2pController.StartRefusal.NONE;
            }, 15000, "Actual foreground/unmetered admission");
            I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
            I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
            final var original = new AtomicReference<I2pController.Preparation>();
            final var route = new AtomicReference<I2pController.RendererRoute>();
            final var requests = new AtomicInteger();
            BoundedActivityAction.onActivity(scenario, activity -> {
                original.set(I2pBrowsingDeviceTest.preparation(activity));
                final WebView view = activity.findViewById(R.id.activity_web_view);
                route.set(activity.i2pRendererRoute(view)); assertTrue(route.get().isCurrent());
                assertFalse(view.getSettings().getJavaScriptEnabled());
                try {
                    final var observer = WebActivity.class.getDeclaredField("admittedRequestObserverForTests");
                    observer.setAccessible(true); observer.set(activity, (java.util.function.Consumer<Object>) ignored -> requests.incrementAndGet());
                } catch (ReflectiveOperationException failed) { throw new AssertionError(failed); }
                assertTrue(activity.findViewById(R.id.i2p_visit_load).performClick());
            });
            I2pBrowsingDeviceTest.await(scenario, activity -> {
                final var page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                if (page.startsWith(activity.getString(R.string.viewer_page_failed))) fail("Public I2P page failed before the background check");
                final WebView view = activity.findViewById(R.id.activity_web_view);
                return page.equals(activity.getString(R.string.viewer_page_loaded)) && view.getTitle() != null && view.getTitle().contains("I2P");
            }, 120000, "One explicitly loaded actual I2P page");
            assertTrue("The actual request adapter was used", requests.get() > 0);
            final var identity = boundedIdentity(key);
            if (priorIdentity != null) assertArrayEquals(priorIdentity, identity);
            scenario.moveToState(Lifecycle.State.CREATED);
            final var p = original.get();
            final long deadline = SystemClock.elapsedRealtime() + 30000;
            I2pGenerationOwner.Snapshot stopped;
            do {
                stopped = main(() -> p.owner.snapshot());
                assertNotEquals("Unproved retirement remains a failure", I2pGenerationOwner.Retirement.BLOCKED, stopped.retirement);
                if (stopped.retirement == I2pGenerationOwner.Retirement.COMPLETE) break;
                SystemClock.sleep(50);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals(I2pGenerationOwner.Cause.BACKGROUND, stopped.cause);
            assertEquals(I2pGenerationOwner.Retirement.COMPLETE, stopped.retirement);
            assertTrue(main(() -> p.binderDead.get() && p.processAbsent && p.namingReleased && p.retiredWriter != null && p.renderers.isEmpty()));
            assertFalse(route.get().isCurrent());
            assertTrue(I2pProcessIdentity.retired(p.workerIdentity));
            final int afterRetirement = requests.get();
            scenario.moveToState(Lifecycle.State.RESUMED);
            I2pBrowsingDeviceTest.await(scenario, activity -> {
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals("Returning retains the specific stopped reason", activity.getString(R.string.i2p_visit_background),
                        ((TextView) activity.findViewById(R.id.viewer_route_reason)).getText().toString());
                final WebView view = activity.findViewById(R.id.activity_web_view);
                assertTrue("Return never replays the previous page", view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
                return activity.findViewById(R.id.i2p_visit_start).isEnabled();
            }, 15000, "Retired background explanation and explicit Start");
            assertEquals(afterRetirement, requests.get());
            final var previousCounter = new AtomicReference<String>();
            BoundedActivityAction.onActivity(scenario, activity -> previousCounter.set(
                    ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString()));
            I2pBrowsingDeviceTest.start(scenario, false);
            I2pBrowsingDeviceTest.awaitReady(scenario, 3 * 60 * 1000L);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertNotSame(p, I2pBrowsingDeviceTest.preparation(activity));
                assertEquals("Start adds no requests to the cumulative viewer counter", previousCounter.get(),
                        ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                final WebView view = activity.findViewById(R.id.activity_web_view);
                assertNotNull(view); assertTrue(activity.i2pRendererRoute(view).isCurrent());
                assertTrue("Fresh Start leaves the new renderer empty",
                        view.getUrl() == null || "about:blank".equals(view.getUrl()));
            });
            assertEquals("Fresh Start alone never replays", afterRetirement, requests.get());
            I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario);
            assertArrayEquals(identity, boundedIdentity(key));
        } finally {
            try {
                awaitControllerRetirement(old);
                if (priorIdentity != null) assertArrayEquals("Failure cleanup also preserves the existing identity", priorIdentity, boundedIdentity(key));
            } finally { SharedPreferencesUtils.setAppUseJavascript(context, oldJs); }
        }
    }

    @Test public void unclaimedWorkerDeadlineRetiresOriginalBinderAndKernelWithoutRouterWork() throws Exception {
        Assume.assumeTrue("Explicit lifetime functional check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pLifetime")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        I2pRunAdmission.requireAvailable();
        final Object previous = main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals("An existing live generation is never displaced",
                I2pGenerationOwner.Retirement.COMPLETE,
                main(() -> ((I2pController.Preparation) previous).owner.snapshot().retirement));
        assertNull("No unowned existing private process", worker(context));
        final var oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final boolean existed = Files.exists(root);
        final var key = root.resolve("router.keys.dat");
        final byte[] identity = Files.isRegularFile(key) ? boundedIdentity(key) : null;
        final var binder = new AtomicReference<IBinder>();
        final var died = new AtomicBoolean();
        final var connectedTwice = new AtomicBoolean();
        final var intent = new Intent(context, I2pPreparationService.class);
        final var connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder service) {
                if (!binder.compareAndSet(null, service)) { connectedTwice.set(true); return; }
                try { service.linkToDeath(() -> died.set(true), 0); }
                catch (android.os.RemoteException alreadyDead) { died.set(true); }
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        boolean bound = false, started = false;
        I2pProcessIdentity.Snapshot original = null;
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://" + "a".repeat(52) + ".b32.i2p/"));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            assertSame(previous, main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
            final long requested = SystemClock.elapsedRealtime();
            started = true; assertNotNull(context.startService(intent));
            bound = context.bindService(intent, connection, 0);
            assertTrue("No auto-create binding or restart ownership", bound);
            final long connectLimit = requested + 5000;
            while (binder.get() == null && SystemClock.elapsedRealtime() < connectLimit) SystemClock.sleep(25);
            assertNotNull("Real private Binder connection", binder.get());
            original = worker(context); assertNotNull(original);
            assertTrue(binder.get().isBinderAlive());
            final long limit = requested + I2pPreparationProtocol.UNCLAIMED_MS + 10000;
            boolean retired = false;
            while (SystemClock.elapsedRealtime() < limit) {
                retired = I2pProcessIdentity.retired(original);
                if (died.get() && retired) break;
                SystemClock.sleep(25);
            }
            assertTrue("Matched Binder death from the independent watchdog", died.get());
            assertTrue("Original kernel incarnation is actually retired", retired);
            assertTrue("Service did not retire before its unclaimed deadline",
                    SystemClock.elapsedRealtime() - requested >= I2pPreparationProtocol.UNCLAIMED_MS);
            assertFalse(binder.get().isBinderAlive());
            // A no-auto-create binding must not recreate the dead service.
            SystemClock.sleep(1000);
            assertNull(worker(context)); assertFalse(connectedTwice.get());
            assertSame(previous, main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
            BoundedActivityAction.onActivity(scenario, activity -> assertEquals("No router or Visit authorization",
                    "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString()));
            assertEquals("Unclaimed service never creates router state", existed, Files.exists(root));
            if (identity != null) assertArrayEquals("Existing identity is untouched", identity, boundedIdentity(key));
            else assertFalse(Files.exists(key));
        } finally {
            try {
                if (started) context.stopService(intent);
                if (bound) context.unbindService(connection);
                if (original != null) {
                    final long limit = SystemClock.elapsedRealtime() + 10000;
                    while (!I2pProcessIdentity.retired(original) && SystemClock.elapsedRealtime() < limit) SystemClock.sleep(25);
                    assertTrue("Cleanup never substitutes an acknowledgement for retirement", I2pProcessIdentity.retired(original));
                }
            } finally { SharedPreferencesUtils.setAppUseJavascript(context, oldJs); }
        }
    }
    static byte[] boundedIdentity(java.nio.file.Path key) throws Exception {
        try (final var input = Files.newInputStream(key)) {
            final var value = boundedInput(input, 16384);
            assertTrue("Bounded existing identity", value.length > 0 && value.length <= 16384);
            return value;
        }
    }
    /** InputStream.readNBytes is unavailable on the API30 minimum cell. Retain at
     * most limit bytes and observe only one excess byte before refusing. */
    static byte[] boundedInput(java.io.InputStream input, int limit) throws java.io.IOException {
        if (limit < 1) throw new IllegalArgumentException("Positive test input limit required");
        final var output = new java.io.ByteArrayOutputStream(Math.min(limit, 4096));
        final byte[] buffer = new byte[4096];
        while (true) {
            final int count = input.read(buffer, 0, Math.min(buffer.length, limit - output.size() + 1));
            if (count == -1) return output.toByteArray();
            if (count == 0) throw new java.io.IOException("Test input made no progress");
            assertTrue("Bounded test input", count <= limit - output.size());
            output.write(buffer, 0, count);
        }
    }
    static void awaitControllerRetirement(I2pController.Preparation previous) throws Exception {
        final var owned = main(() -> (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (owned == null || owned == previous) return;
        final long deadline = SystemClock.elapsedRealtime() + 30000;
        do {
            final var state = main(() -> owned.owner.snapshot());
            assertNotEquals("Uncertain cleanup remains blocked", I2pGenerationOwner.Retirement.BLOCKED, state.retirement);
            if (state.retirement == I2pGenerationOwner.Retirement.COMPLETE) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Original fixture generation did not complete verified retirement");
    }
    private static I2pProcessIdentity.Snapshot worker(Context context) throws Exception {
        final var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        assertNotNull(manager); final var running = manager.getRunningAppProcesses(); assertNotNull(running);
        I2pProcessIdentity.Snapshot found = null;
        for (final var value : running) if ((context.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX).equals(value.processName)) {
            assertNull("One exact private process", found);
            assertEquals(Process.myUid(), value.uid);
            found = I2pProcessIdentity.read(value.pid, value.uid);
        }
        return found;
    }
    static <T> T main(Callable<T> work) throws Exception {
        final var task = new FutureTask<T>(work);
        final var handler = new Handler(Looper.getMainLooper()); assertTrue(handler.post(task));
        try { return task.get(2, TimeUnit.SECONDS); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }
}
