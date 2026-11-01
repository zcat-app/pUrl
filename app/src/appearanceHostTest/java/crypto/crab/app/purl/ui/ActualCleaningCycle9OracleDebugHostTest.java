package crypto.crab.app.purl.ui;

import android.app.Application;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.*;

/** Cycle 9 diagnostic (prints only): what the ordinary platform view does in this host for a tap then a pointer-less long click, and for a long press, with and without a selection callback. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9OracleDebugHostTest {
    @Test public void trace() {
        final int target = LONG.indexOf("needle") + 3;
        for (final boolean callback : new boolean[]{false, true}) {
            final TextView o = callback ? oracle(LONG) : ActualCleaningCycle7SelectionHostTest.attached(ActualCleaningCycle9SelectionHostTest.plainSelectable(LONG));
            final int[] alive = ActualCleaningCycle9SelectionHostTest.modes(o);
            final var g = new Gesture(o, UrlBreaks.pointForOffset(o, target, 0.5f)).alone();
            System.out.println("DBG callback=" + callback + " afterDown=" + o.getSelectionStart() + "-" + o.getSelectionEnd() + " focused=" + o.isFocused());
            g.tap();
            System.out.println("DBG callback=" + callback + " afterTap=" + o.getSelectionStart() + "-" + o.getSelectionEnd() + " focused=" + o.isFocused());
            idle();
            o.performLongClick();
            System.out.println("DBG callback=" + callback + " afterLongClick=" + o.getSelectionStart() + "-" + o.getSelectionEnd() + " modes=" + alive[0]);
            ActualCleaningCycle9SelectionHostTest.settleModes(alive, 1);
            System.out.println("DBG callback=" + callback + " afterIdle=" + o.getSelectionStart() + "-" + o.getSelectionEnd() + " modes=" + alive[0]);
            final TextView p = callback ? oracle(LONG) : ActualCleaningCycle7SelectionHostTest.attached(ActualCleaningCycle9SelectionHostTest.plainSelectable(LONG));
            final int[] pa = ActualCleaningCycle9SelectionHostTest.modes(p);
            final var h = new Gesture(p, UrlBreaks.pointForOffset(p, target, 0.5f)).alone().hold();
            System.out.println("DBG callback=" + callback + " longPressHeld=" + p.getSelectionStart() + "-" + p.getSelectionEnd() + " modes=" + pa[0]);
            h.move(1, 0).up(1, 0);
            System.out.println("DBG callback=" + callback + " longPressUp=" + p.getSelectionStart() + "-" + p.getSelectionEnd() + " modes=" + pa[0]);
            ActualCleaningCycle9SelectionHostTest.settleModes(pa, 1);
            System.out.println("DBG callback=" + callback + " longPressIdle=" + p.getSelectionStart() + "-" + p.getSelectionEnd() + " modes=" + pa[0]);
        }
    }
}
