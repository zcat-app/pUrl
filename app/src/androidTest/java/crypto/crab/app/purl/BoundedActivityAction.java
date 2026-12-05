package crypto.crab.app.purl;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import androidx.test.core.app.ActivityScenario;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Test UI dispatch without requiring whole-app idleness before observing asynchronous work. */
public final class BoundedActivityAction {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private BoundedActivityAction() { }

    public static <A extends Activity> void onActivity(final ActivityScenario<A> scenario,
                                                     final ActivityScenario.ActivityAction<A> action) {
        onActivity(scenario, action, 5000);
    }

    /**
     * Resolve the current Activity on main; never retain it across recreation. Actions must be
     * short/nonblocking: cancellation prevents queued execution, but cannot stop a running action.
     * Lifecycle operations such as launch/close/recreate retain ActivityScenario's own behavior.
     */
    public static <A extends Activity> void onActivity(final ActivityScenario<A> scenario,
                                              final ActivityScenario.ActivityAction<A> action,
                                              final long timeoutMs) {
        onMain(() -> scenario.onActivity(action), timeoutMs);
    }

    /** Declare after the scenario in try-with-resources so normal finish precedes close's idle wait. */
    public static <A extends Activity> Cleanup finishBeforeClose(final ActivityScenario<A> scenario) {
        return new Cleanup() {
            private boolean closed;
            @Override public void close() {
                if (closed) return;
                onActivity(scenario, Activity::finish);
                closed = true;
            }
        };
    }

    @FunctionalInterface
    public interface Cleanup extends AutoCloseable {
        @Override void close();
    }

    /** Run a short main-thread observation without an ActivityScenario owner. */
    public static void onMain(final Runnable action, final long timeoutMs) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("Wait for test UI actions off the main thread");
        }
        if (timeoutMs <= 0) throw new IllegalArgumentException("A positive timeout is required");
        final var task = new FutureTask<Void>(() -> { action.run(); return null; });
        if (!MAIN.post(task)) throw new AssertionError("Main thread rejected test UI action");
        try {
            task.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            throw new AssertionError("Test UI action did not finish within " + timeoutMs + " ms", timeout);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for test UI action", interrupted);
        } catch (ExecutionException failure) {
            final var cause = failure.getCause();
            if (cause instanceof Error) throw (Error) cause;
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            throw new AssertionError("Test UI action failed", cause);
        } finally {
            task.cancel(false);
            MAIN.removeCallbacks(task);
        }
    }
}
