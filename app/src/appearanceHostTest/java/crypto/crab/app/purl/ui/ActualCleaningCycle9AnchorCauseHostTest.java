package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Context;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.*;

/**
 * Cycle 9, F2 cause isolation (diagnostic: prints ANCHOR lines, asserts nothing): who scrolls the container during a long press on an unfocused field, for the platform's own EditText
 * and for the Zorro field, in the cycle-8 geometry (the field at the top of a scroll view, the word in the middle of the window). Every scrollTo is logged with its caller.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9AnchorCauseHostTest {
    static final int W = 420;
    static final class LoggingScroll extends ScrollView {
        final String name;
        LoggingScroll(Context c, String name) { super(c); this.name = name; }
        @Override public void scrollTo(int x, int y) {
            final int before = getScrollY();
            super.scrollTo(x, y);
            if (getScrollY() == before && y == before) return;
            final var stack = new StringBuilder();
            final var frames = new Throwable().getStackTrace();
            for (int i = 1; i < frames.length; i++) {
                final var f = frames[i];
                final String c = f.getClassName();
                if (c.contains("ActualCleaningCycle8") || c.contains("junit")) break;
                if (f.getMethodName().contains("$$robo$$") || c.contains("robolectric")) continue;
                if (c.startsWith("android.") || c.startsWith("crypto.")) stack.append(c.replaceAll(".*\\.", "")).append('.').append(f.getMethodName()).append(':').append(f.getLineNumber()).append(" < ");
                if (stack.length() > 600) break;
            }
            System.out.println("ANCHOR " + name + " scrollTo asked=" + y + " " + before + "->" + getScrollY() + " childH=" + (getChildCount() > 0 ? getChildAt(0).getHeight() : -1) + " dirty? via " + stack);
        }
    }

    static <T extends TextView> T place(T v, String name) {
        final var activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final var scroll = new LoggingScroll(activity, name);
        final var column = new android.widget.LinearLayout(activity);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        column.addView(v, new android.widget.LinearLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(new android.view.View(activity), new android.widget.LinearLayout.LayoutParams(W, 1200));
        scroll.addView(column, new android.widget.FrameLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll, new android.view.ViewGroup.LayoutParams(W, 600));
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        final var layout = v.getLayout();
        scroll.scrollTo(0, Math.max(0, layout.getLineTop(layout.getLineForOffset(LONG.indexOf("needle"))) - 300));
        return v;
    }

    @Test public void whoScrollsDuringALongPressOnAnUnfocusedField() {
        final int target = LONG.indexOf("needle") + 3;
        for (final boolean ours : new boolean[]{false, true}) {
            final EditText f = place(ActualCleaningCycle9SelectionHostTest.raw(ours ? new UrlEditText(ActualCleaningCycle7HostTest.ctx()) : new EditText(ActualCleaningCycle7HostTest.ctx()), LONG), ours ? "zorroField" : "platformField");
            final float[] point = touchOf(f, target);
            final int[] at = new int[2];
            f.getLocationOnScreen(at);
            final int finger = Math.round(at[1] + point[1]);
            System.out.println("ANCHOR " + (ours ? "zorroField" : "platformField") + " start scroll=" + ((ScrollView) f.getParent().getParent()).getScrollY() + " fingerRow=" + finger + " fieldH=" + f.getHeight());
            final var g = new Gesture(f, point).alone().down();
            System.out.println("ANCHOR down done; holding");
            g.hold();
            f.getLocationOnScreen(at);
            System.out.println("ANCHOR held: charRow=" + Math.round(at[1] + ActualCleaningCycle7HostTest.pointOf(f, target)[1]) + " fingerRow=" + finger + " range=" + f.getSelectionStart() + "-" + f.getSelectionEnd() + " fieldH=" + f.getHeight() + " focused=" + f.isFocused());
            g.up(0, 0);
            idle();
            f.getLocationOnScreen(at);
            System.out.println("ANCHOR afterUp: charRow=" + Math.round(at[1] + ActualCleaningCycle7HostTest.pointOf(f, target)[1]) + " fingerRow=" + finger + " range=" + f.getSelectionStart() + "-" + f.getSelectionEnd());
        }
    }
}
