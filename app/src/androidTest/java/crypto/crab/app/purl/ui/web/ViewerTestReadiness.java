package crypto.crab.app.purl.ui.web;

import android.os.SystemClock;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;

/** Fixture title waits in a viewer whose Android WebView may still be mounting. */
public final class ViewerTestReadiness {
    private static final long DEFAULT_WAIT_MS = 10_000;

    private ViewerTestReadiness() { }

    public static void awaitTitle(ActivityScenario<WebActivity> scenario, String expected) {
        awaitTitle(scenario, expected, DEFAULT_WAIT_MS);
    }

    public static void awaitTitle(ActivityScenario<WebActivity> scenario, String expected, long timeoutMs) {
        onTitle(scenario, expected, timeoutMs, view -> { });
    }

    /** Dispatch a fixture action once, on the same live renderer that owns the ready title. */
    public static void onTitle(ActivityScenario<WebActivity> scenario, String expected, Consumer<WebView> action) {
        onTitle(scenario, expected, DEFAULT_WAIT_MS, action);
    }

    private static void onTitle(ActivityScenario<WebActivity> scenario, String expected, long timeoutMs,
                                Consumer<WebView> action) {
        final long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        final var first = new AtomicReference<String>();
        final var last = new AtomicReference<String>();
        final var matched = new AtomicBoolean();
        for (long remaining = timeoutMs; remaining > 0; remaining = deadline - SystemClock.elapsedRealtime()) {
            BoundedActivityAction.onActivity(scenario, viewer -> {
                final WebView view = viewer.findViewById(R.id.activity_web_view);
                if (!viewer.isFinishing() && !viewer.isDestroyed() && viewer.hasRendererForTests()
                        && view != null && expected.equals(view.getTitle())) {
                    action.accept(view);
                    matched.set(true);
                    return;
                }
                final String state = describe(viewer);
                first.compareAndSet(null, state);
                last.set(state);
            }, Math.min(5000, remaining));
            if (matched.get()) return;
            final long sleepMs = Math.min(50, deadline - SystemClock.elapsedRealtime());
            if (sleepMs > 0) SystemClock.sleep(sleepMs);
        }
        throw new AssertionError("Viewer did not reach the expected fixture title in " + timeoutMs
                + " ms; first " + first.get() + "; last " + last.get());
    }

    public static String describe(WebActivity viewer) {
        final String provider = viewer.viewerProviderAvailable() ? "ready"
                : viewer.viewerProviderFailed() ? "failed" : "pending";
        return "provider=" + provider + ", renderer=" + viewer.hasRendererForTests()
                + ", generation=" + viewer.rendererGenerationForTests()
                + ", lifecycle=" + ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(viewer);
    }
}
