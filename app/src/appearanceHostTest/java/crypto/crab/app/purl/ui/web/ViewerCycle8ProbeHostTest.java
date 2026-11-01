package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.textclassifier.TextClassifier;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Cycle 8 reproduction probe (print only): what the host framework Editor does for an ordinary view and for the cycle 7 owner. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle8ProbeHostTest {
    static Object field(Object owner, Class<?> type, String name) {
        try { final java.lang.reflect.Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(owner); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    static String state(TextView v) {
        final Object editor = field(v, TextView.class, "mEditor");
        if (editor == null) return "editor=null";
        final Object controller = field(editor, editor.getClass(), "mSelectionModifierCursorController");
        final Object mode = field(editor, editor.getClass(), "mTextActionMode");
        if (controller == null) return "controller=null mode=" + (mode != null);
        return "drag=" + field(controller, controller.getClass(), "mDragAcceleratorMode") + " start=" + field(controller, controller.getClass(), "mStartOffset")
                + " line=" + field(controller, controller.getClass(), "mLineSelectionIsOn") + " mode=" + (mode != null) + " sel=" + v.getSelectionStart() + "-" + v.getSelectionEnd()
                + " \"" + (v.hasSelection() ? v.getText().subSequence(Math.min(v.getSelectionStart(), v.getSelectionEnd()), Math.max(v.getSelectionStart(), v.getSelectionEnd())) : "") + "\"";
    }

    static void send(View view, int action, long down, float x, float y, boolean touchscreen) {
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        if (touchscreen) event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { view.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    private static void probe(String label, TextView f, String value, String word, String target) {
        final android.text.Layout l = f.getLayout();
        final int at = value.indexOf(word), to = value.indexOf(target);
        final int line = l.getLineForOffset(at + 1);
        final float x = (l.getPrimaryHorizontal(at + 1) + l.getPrimaryHorizontal(at + 2)) / 2 + f.getTotalPaddingLeft();
        final float y = (l.getLineTop(line) + l.getLineBottom(line)) / 2f + f.getTotalPaddingTop() - f.getScrollY();
        System.out.println("PROBE8 " + label + " shape lines=" + l.getLineCount() + " word line=" + line + " targetLine=" + l.getLineForOffset(to + 1));
        final long down = SystemClock.uptimeMillis();
        send(f, MotionEvent.ACTION_DOWN, down, x, y, false);
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
        System.out.println("PROBE8 " + label + " after long press: " + state(f));
        final android.text.Layout n = f.getLayout();
        final int tl = n.getLineForOffset(to + 1);
        final float tx = (n.getPrimaryHorizontal(to + 1) + n.getPrimaryHorizontal(to + 2)) / 2 + f.getTotalPaddingLeft();
        final float ty = (n.getLineTop(tl) + n.getLineBottom(tl)) / 2f + f.getTotalPaddingTop() - f.getScrollY();
        for (int s = 1; s <= 8; s++) { send(f, MotionEvent.ACTION_MOVE, down, x + (tx - x) * s / 8f, y + (ty - y) * s / 8f, false); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); }
        System.out.println("PROBE8 " + label + " after move to " + target + ": " + state(f));
        send(f, MotionEvent.ACTION_UP, down, tx, ty, true);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        System.out.println("PROBE8 " + label + " after UP: " + state(f) + (f instanceof ViewerUrlTextView o ? " ownerModes=" + o.actionModes() + " selecting=" + o.selecting() : ""));
    }

    private static TextView attach(ActivityController<Activity> c, TextView field, String value) {
        final FrameLayout frame = new FrameLayout(c.get());
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        field.setTypeface(android.graphics.Typeface.MONOSPACE);
        field.setTextIsSelectable(true);
        field.setTextClassifier(TextClassifier.NO_OP);
        field.setText(value);
        frame.addView(field, new FrameLayout.LayoutParams(Math.round(150 * c.get().getResources().getDisplayMetrics().density), -2));
        c.get().setContentView(frame);
        c.visible();
        ShadowLooper.idleMainLooper();
        return field;
    }

    @Test public void probeOrdinaryAndOwnerLongPressDrag() {
        final String value = ActualViewerSceneHostTest.LONG_URL;
        for (String[] pair : new String[][] {{"synthetic", "medium"}, {"session", "fragment"}, {"utm", "source"}}) {
            final ActivityController<Activity> c = Robolectric.buildActivity(Activity.class).setup();
            try { probe("control " + pair[0], attach(c, new TextView(c.get()), value), value, pair[0], pair[1]); } finally { c.pause().stop().destroy(); }
            for (boolean zorro : new boolean[] {false, true}) {
                final ActivityController<Activity> d = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final ViewerUrlTextView o = new ViewerUrlTextView(d.get());
                    o.setSkinForTest(zorro);
                    probe("owner " + (zorro ? "E " : "B ") + pair[0], attach(d, o, value), value, pair[0], pair[1]);
                } finally { d.pause().stop().destroy(); }
            }
        }
    }
}
