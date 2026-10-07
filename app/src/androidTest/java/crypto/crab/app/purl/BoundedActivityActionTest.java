package crypto.crab.app.purl;

import static org.junit.Assert.*;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.ref.WeakReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.ui.MainActivity;

@RunWith(AndroidJUnit4.class)
public class BoundedActivityActionTest {
    @Test public void busyQueueBlocksIdleWaitButStillAllowsBoundedActions() throws Exception {
        try (final var scenario = ActivityScenario.launch(MainActivity.class)) {
            final var handler = new Handler(Looper.getMainLooper());
            final var busy = new AtomicBoolean(true);
            final var started = new CountDownLatch(1);
            final Runnable keepBusy = new Runnable() {
                @Override public void run() {
                    started.countDown();
                    if (busy.get()) handler.post(this);
                }
            };
            final var legacyDone = new CountDownLatch(1);
            final var legacyFailure = new AtomicReference<Throwable>();
            final var legacy = new Thread(() -> {
                try { scenario.onActivity(activity -> { }); }
                catch (Throwable failure) { legacyFailure.set(failure); }
                finally { legacyDone.countDown(); }
            }, "idle-wait-regression");
            handler.post(keepBusy);
            try {
                assertTrue(started.await(2, TimeUnit.SECONDS));
                legacy.start();
                final long deadline = SystemClock.elapsedRealtime() + 2000;
                boolean waiting = false;
                do {
                    for (final var frame : legacy.getStackTrace()) {
                        if ("waitForIdleSync".equals(frame.getMethodName())) waiting = true;
                    }
                    if (!waiting) SystemClock.sleep(10);
                } while (!waiting && SystemClock.elapsedRealtime() < deadline);
                assertTrue("Legacy dispatch must be observed in the idle wait", waiting);
                final var acted = new AtomicBoolean();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertSame(Looper.getMainLooper(), Looper.myLooper());
                    assertFalse(activity.isDestroyed());
                    acted.set(true);
                });
                assertTrue(acted.get());
                assertEquals("Legacy action still requires global idleness", 1, legacyDone.getCount());
            } finally {
                busy.set(false);
                handler.removeCallbacks(keepBusy);
                legacy.join(5000);
            }
            assertFalse("Legacy waiter must finish after the busy queue stops", legacy.isAlive());
            assertNull(legacyFailure.get());
        }
    }

    @Test public void finishStartsNormalDestructionBeforeWaitingForIdle() throws Exception {
        try (var scenario = ActivityScenario.launch(MainActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            var handler = new Handler(Looper.getMainLooper());
            var busy = new AtomicBoolean(true);
            var started = new CountDownLatch(1);
            var finishSeen = new CountDownLatch(1);
            var callback = new AtomicReference<Runnable>();
            var destroyed = new CountDownLatch(1);
            var observer = new AtomicReference<androidx.test.runner.lifecycle.ActivityLifecycleCallback>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                androidx.test.runner.lifecycle.ActivityLifecycleCallback listener = (changed, stage) -> {
                    if (changed == activity && stage == androidx.test.runner.lifecycle.Stage.DESTROYED) destroyed.countDown();
                };
                observer.set(listener);
                androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(listener);
                Runnable loop = new Runnable() {
                    @Override public void run() {
                        started.countDown();
                        if (activity.isFinishing()) { finishSeen.countDown(); return; }
                        if (busy.get()) handler.post(this);
                    }
                };
                callback.set(loop);handler.post(loop);
            });
            try {
                assertTrue(started.await(2, TimeUnit.SECONDS));
                finish.close();
                assertTrue("Normal finish reaches the busy Activity", finishSeen.await(2, TimeUnit.SECONDS));
                assertTrue("Normal lifecycle reaches destruction", destroyed.await(5, TimeUnit.SECONDS));
                finish.close(); // Repeated cleanup is a no-op after the resource requested finish.
            } finally {
                busy.set(false);handler.removeCallbacks(callback.get());
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                        androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(observer.get()));
            }
        }
    }

    @Test public void timedOutQueuedActionCannotRunLater() throws Exception {
        try (final var scenario = ActivityScenario.launch(MainActivity.class)) {
            final var entered = new CountDownLatch(1);
            final var release = new CountDownLatch(1);
            final var acted = new AtomicBoolean();
            new Handler(Looper.getMainLooper()).post(() -> {
                entered.countDown();
                try { release.await(3, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            });
            try {
                assertTrue(entered.await(2, TimeUnit.SECONDS));
                try {
                    BoundedActivityAction.onActivity(scenario, activity -> acted.set(true), 100);
                    fail("Blocked main queue must time out");
                } catch (AssertionError expected) {
                    assertTrue(expected.getCause() instanceof TimeoutException);
                }
            } finally { release.countDown(); }
            // This later action cannot finish until the formerly blocked queue has drained.
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse(acted.get()));
        }
    }

    @Test public void recreationUsesCurrentActivityAndPreservesAssertionFailure() {
        try (final var scenario = ActivityScenario.launch(MainActivity.class)) {
            final var previous = new AtomicReference<WeakReference<MainActivity>>();
            BoundedActivityAction.onActivity(scenario, activity -> previous.set(new WeakReference<>(activity)));
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertNotSame(previous.get().get(), activity);
                assertFalse(activity.isDestroyed());
            });
            final var expected = new AssertionError("fixture assertion");
            try {
                BoundedActivityAction.onActivity(scenario, activity -> { throw expected; });
                fail("UI assertion must reach the test thread");
            } catch (AssertionError actual) { assertSame(expected, actual); }
        }
    }
}
