package crypto.crab.app.purl;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.core.app.ActivityScenario;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** Observe a touch target through a short quiet interval after scrolling or modal reflow. */
public final class ViewTapReadiness {
    private static final long QUIET_MS = 200;
    private static final long TIMEOUT_MS = 5_000;

    public static <A extends Activity> View await(ActivityScenario<A> scenario,
            Function<A, View> target, String description) {
        final var latest = new AtomicReference<Observation>();
        final long deadline = SystemClock.uptimeMillis() + TIMEOUT_MS;
        long quietSince = 0;
        Observation previous = null;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> latest.set(observe(target.apply(activity))));
            final Observation current = latest.get();
            final long now = SystemClock.uptimeMillis();
            if (!current.ready() || !current.equals(previous)) {
                quietSince = now;
            } else if (now - quietSince >= QUIET_MS) {
                return current.target();
            }
            previous = current;
            SystemClock.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError(description + " did not settle: " + latest.get());
    }

    /** Fail on a rejected press or release instead of silently injecting another tap. */
    public static <A extends Activity> void tapOnce(ActivityScenario<A> scenario,
            Function<A, View> target, String description) {
        final View settled = await(scenario, target, description);
        final var center = new float[2];
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var current = observe(target.apply(activity));
            if (current.target() != settled || !current.ready()) {
                throw new AssertionError(description + " lost its touch target");
            }
            center[0] = current.screen().exactCenterX();
            center[1] = current.screen().exactCenterY();
        });
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var automation = instrumentation.getUiAutomation();
        final long down = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, center[0], center[1], 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            try {
                if (!automation.injectInputEvent(event, true)) {
                    throw new AssertionError(description + " rejected " + MotionEvent.actionToString(action));
                }
            } finally {
                event.recycle();
            }
        }
        instrumentation.waitForIdleSync();
    }

    private static Observation observe(View target) {
        if (target == null) return new Observation(null, null, null, false);
        final var visible = new Rect();
        final var offset = new int[2];
        target.getLocationOnScreen(offset);
        final var screen = new Rect(offset[0], offset[1], offset[0] + target.getWidth(),
                offset[1] + target.getHeight());
        final boolean ready = target.isAttachedToWindow() && target.isShown() && target.isEnabled()
                && target.hasWindowFocus() && !target.isLayoutRequested() && !target.getRootView().isLayoutRequested()
                && target.getGlobalVisibleRect(visible) && !screen.isEmpty()
                && visible.width() == screen.width() && visible.height() == screen.height();
        return new Observation(target, screen, visible, ready);
    }

    private record Observation(View target, Rect screen, Rect visible, boolean ready) { }

    private ViewTapReadiness() { }
}
