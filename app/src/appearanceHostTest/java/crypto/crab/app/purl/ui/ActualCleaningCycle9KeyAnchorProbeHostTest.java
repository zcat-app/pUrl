package crypto.crab.app.purl.ui;

import android.app.Application;
import android.os.SystemClock;
import android.text.Selection;
import android.text.Spannable;
import android.view.KeyEvent;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.*;

/** Cycle 9, F5 cause isolation (diagnostic, prints KEY lines): where a backward Shift+Home selection turns forward. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9KeyAnchorProbeHostTest {
    static String r(TextView v) { return v.getSelectionStart() + "-" + v.getSelectionEnd(); }
    @Test public void spanLevel() {
        final var paint = new android.text.TextPaint();
        paint.setTextSize(30);
        for (final boolean shaped : new boolean[]{false, true}) {
            final Spannable t = shaped ? UrlBreaks.shaped(LONG, paint, 300, true) : new android.text.SpannableStringBuilder(LONG);
            Selection.setSelection(t, 3062);
            Selection.extendSelection(t, 3055);
            System.out.println("KEY spanLevel shaped=" + shaped + " start=" + Selection.getSelectionStart(t) + " end=" + Selection.getSelectionEnd(t));
            Selection.setSelection(t, 3062, 3055);
            System.out.println("KEY spanLevel setSelection(3062,3055) shaped=" + shaped + " start=" + Selection.getSelectionStart(t) + " end=" + Selection.getSelectionEnd(t));
        }
    }

    @Test public void viewLevel() {
        final int at = LONG.indexOf("needle") + 2;
        // (a) our view, Selection called directly with its own layout (no key handling)
        final var v = readOnly(LONG);
        v.requestFocus();
        UrlBreaks.setPlainDisplay(v, true);
        Selection.setSelection((Spannable) v.getText(), at);
        idle();
        ((Spannable) v.getText()).setSpan(new android.text.SpanWatcher() {
            public void onSpanAdded(Spannable t, Object what, int a, int b) { log("added", what, -1, -1, a, b); }
            public void onSpanRemoved(Spannable t, Object what, int a, int b) { log("removed", what, a, b, -1, -1); }
            public void onSpanChanged(Spannable t, Object what, int a, int b, int c, int d) { log("changed", what, a, b, c, d); }
            void log(String kind, Object what, int a, int b, int c, int d) {
                if (what != Selection.SELECTION_START && what != Selection.SELECTION_END) return;
                final var stack = new StringBuilder();
                for (final var f : new Throwable().getStackTrace()) { if (f.getMethodName().contains("$$robo$$") || f.getClassName().contains("robolectric")) continue; stack.append(f.getClassName().replaceAll(".*\\.", "")).append('.').append(f.getMethodName()).append(" < "); if (stack.length() > 900) break; }
                System.out.println("KEY watcher " + kind + " " + (what == Selection.SELECTION_START ? "START" : "END") + " " + a + "," + b + " -> " + c + "," + d + " via " + stack);
            }
        }, 0, v.length(), Spannable.SPAN_INCLUSIVE_INCLUSIVE);
        System.out.println("KEY viewLevel before extend ours=" + r(v) + " plain=" + UrlBreaks.isPlainDisplay(v));
        Selection.extendToLeftEdge((Spannable) v.getText(), v.getLayout());
        System.out.println("KEY viewLevel direct ours=" + r(v));
        // (b) the same Shaped text kept by a plain AppCompatTextView (no UrlTextView overrides), through the key path
        final var a = new androidx.appcompat.widget.AppCompatTextView(ActualCleaningCycle7HostTest.ctx());
        ActualCleaningCycle7HostTest.style(a, 420);
        a.setTextIsSelectable(true);
        a.setSpannableFactory(new Spannable.Factory() { @Override public Spannable newSpannable(CharSequence source) { return source instanceof UrlBreaks.Shaped s ? s : super.newSpannable(source); } });
        final var shaped = UrlBreaks.shaped(LONG, v.getPaint(), 300, true);
        ((UrlBreaks.Shaped) shaped).plainDisplay = true;
        a.setText(shaped, TextView.BufferType.SPANNABLE);
        ActualCleaningCycle7SelectionHostTest.attached(a);
        a.requestFocus();
        Selection.setSelection((Spannable) a.getText(), at);
        idle();
        ActualCleaningCycle7HostTest.selecting(a, (Spannable) a.getText(), true);
        final long now = SystemClock.uptimeMillis();
        a.onKeyDown(KeyEvent.KEYCODE_MOVE_HOME, new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MOVE_HOME, 0, 0));
        System.out.println("KEY viewLevel appCompatKeepingShaped kept=" + (a.getText() == shaped) + " range=" + r(a));
    }

    @Test public void trace() {
        final int at = LONG.indexOf("needle") + 2;
        for (final String variant : new String[]{"oracle", "ours", "oursAlreadyPlain", "oursPlainNoFocus", "appCompatPlainText", "platformViewShapedText"}) {
            final TextView v;
            if (variant.equals("oracle")) v = ActualCleaningCycle7SelectionHostTest.attached(ActualCleaningCycle9SelectionHostTest.plainSelectable(LONG));
            else if (variant.equals("appCompatPlainText")) {
                final var a = new androidx.appcompat.widget.AppCompatTextView(ActualCleaningCycle7HostTest.ctx());
                ActualCleaningCycle7HostTest.style(a, 420); a.setTextIsSelectable(true); a.setText(LONG);
                v = ActualCleaningCycle7SelectionHostTest.attached(a);
            } else if (variant.equals("platformViewShapedText")) {
                final var t = ActualCleaningCycle9SelectionHostTest.plainSelectable(LONG);
                final var shaped = UrlBreaks.shaped(LONG, t.getPaint(), 300, true);
                t.setText(shaped, TextView.BufferType.SPANNABLE);
                v = ActualCleaningCycle7SelectionHostTest.attached(t);
                System.out.println("KEY platformViewShapedText textClass=" + v.getText().getClass().getSimpleName() + " shaped=" + UrlBreaks.isShaped(v.getText()));
            } else v = readOnly(LONG);
            if (!variant.equals("oursPlainNoFocus")) v.requestFocus();
            Selection.setSelection((Spannable) v.getText(), at);
            idle();
            if (variant.startsWith("oursAlready") || variant.equals("oursPlainNoFocus")) { UrlBreaks.setPlainDisplay(v, true); idle(); }
            ActualCleaningCycle7HostTest.selecting(v, (Spannable) v.getText(), true);
            final long now = SystemClock.uptimeMillis();
            v.onKeyDown(KeyEvent.KEYCODE_MOVE_HOME, new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MOVE_HOME, 0, 0));
            final String afterDown = r(v);
            v.onKeyUp(KeyEvent.KEYCODE_MOVE_HOME, new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MOVE_HOME, 0, 0));
            final String afterUp = r(v);
            idle();
            System.out.println("KEY " + variant + " caret=" + at + " afterDown=" + afterDown + " afterUp=" + afterUp + " afterIdle=" + r(v) + " focused=" + v.isFocused());
        }
    }
}
