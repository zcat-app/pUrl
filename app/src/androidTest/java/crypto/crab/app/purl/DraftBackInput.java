package crypto.crab.app.purl;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

import android.app.Activity;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.WindowInsets;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import java.util.concurrent.atomic.AtomicReference;

/** Real Back input. Only exercise an edge swipe on a guest configured for system gestures. */
public final class DraftBackInput {
    public static boolean[] modes() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        boolean gesture = android.provider.Settings.Secure.getInt(context.getContentResolver(), "navigation_mode", -1) == 2;
        android.util.Log.i("PurlDraftBack", "gestureNavigation=" + gesture);
        return gesture ? new boolean[]{false, true} : new boolean[]{false};
    }

    public static <A extends Activity> void back(ActivityScenario<A> scenario, boolean gesture) {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var bounds = new AtomicReference<android.graphics.Rect>();
        androidx.test.espresso.Espresso.closeSoftKeyboard();
        long deadline = SystemClock.elapsedRealtime() + 5000;
        while (bounds.get() == null && SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                var insets = activity.getWindow().getDecorView().getRootWindowInsets();
                if (activity.hasWindowFocus() && insets != null && !insets.isVisible(WindowInsets.Type.ime()))
                    bounds.set(activity.getWindowManager().getCurrentWindowMetrics().getBounds());
            });
            if (bounds.get() == null) SystemClock.sleep(25);
        }
        assertNotNull("Editor owns Back", bounds.get());
        if (!gesture) {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        } else {
            var screen = bounds.get();
            long start = SystemClock.uptimeMillis();
            for (int step = 0; step <= 16; step++) {
                int action = step == 0 ? MotionEvent.ACTION_DOWN : step == 16 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
                var event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action,
                        screen.left + 1 + step * screen.width() / 40f, screen.centerY(), 0);
                event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                try { assertTrue(instrumentation.getUiAutomation().injectInputEvent(event, true)); }
                finally { event.recycle(); }
                SystemClock.sleep(12);
            }
        }
        instrumentation.waitForIdleSync();
    }

    public static void discard() {
        onView(withId(android.R.id.button2)).inRoot(isDialog()).check(matches(withText(R.string.draft_discard))).perform(click());
    }

    public static void finished(ActivityScenario<?> scenario) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        while (scenario.getState() != androidx.lifecycle.Lifecycle.State.DESTROYED && SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(25);
        assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.getState());
    }

    private DraftBackInput() {}
}
