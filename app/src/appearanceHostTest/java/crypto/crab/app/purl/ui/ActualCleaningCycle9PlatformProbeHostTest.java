package crypto.crab.app.purl.ui;

import android.app.Application;
import android.text.Layout;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Cycle 9 platform probe (diagnostic, plain platform TextView only, no production class): which relayout keeps the platform's selection controller (its remembered touch
 * offsets), the selection and its action mode. PROBE lines are printed; the asserted facts are the two the design depends on.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9PlatformProbeHostTest {
    static final String LONG = ActualCleaningCycle8GestureHostTest.LONG;

    private static int[] modes(TextView v) {
        final int[] alive = {0};
        v.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) { alive[0]++; return true; }
            @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }
            @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) { return false; }
            @Override public void onDestroyActionMode(ActionMode mode) { alive[0]--; }
        });
        return alive;
    }

    /** The platform starts a selection action mode asynchronously (a text-classifier task on a worker, then a main-thread message): wait for it, bounded. */
    static void settleModes(int[] alive, int want) {
        for (int i = 0; i < 200 && alive[0] != want; i++) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS);
            try { Thread.sleep(5); } catch (InterruptedException e) { throw new AssertionError(e); }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
    }

    private static void breakStrategyRelayout(TextView v) { final int s = v.getBreakStrategy(); v.setBreakStrategy(s == 0 ? 1 : 0); v.setBreakStrategy(s); ActualCleaningCycle7HostTest.measure(v, 420); }
    private static void hintRelayout(TextView v) { v.setHint(v.getHint()); }

    /** Tap on the word, a relayout, then a long click without a touch (accessibility/keyboard): does the platform still select the tapped word? */
    @Test public void aRelayoutThroughCheckForRelayoutKeepsTheRememberedTouchOffsets() {
        for (final int way : new int[]{0, 1}) {
            final var o = ActualCleaningCycle8GestureHostTest.oracle(LONG);
            final int target = LONG.indexOf("needle") + 2;
            new ActualCleaningCycle8GestureHostTest.Gesture(o, UrlBreaks.pointForOffset(o, target, 0.5f)).alone().tap();
            ActualCleaningCycle8GestureHostTest.idle();
            final Layout before = o.getLayout();
            if (way == 0) breakStrategyRelayout(o); else hintRelayout(o);
            final boolean replaced = o.getLayout() != before;
            o.performLongClick();
            ActualCleaningCycle8GestureHostTest.idle();
            System.out.println("PROBE remembered-offsets way=" + (way == 0 ? "breakStrategy(nullLayouts)" : "setHint(checkForRelayout)") + " layoutReplaced=" + replaced + " selected='" + ActualCleaningCycle8GestureHostTest.selected(o) + "'");
            if (way == 1) {
                assertTrue("the hint relayout makes a new layout", replaced);
                assertEquals("the remembered offsets survive it", "needle", ActualCleaningCycle8GestureHostTest.selected(o));
            }
        }
    }

    /** A selection and its action mode exist; then a relayout: does either end? */
    @Test public void aRelayoutThroughCheckForRelayoutKeepsTheSelectionAndItsActionMode() {
        for (final int way : new int[]{0, 1}) {
            final var o = ActualCleaningCycle8GestureHostTest.oracle(LONG);
            final int[] alive = modes(o);
            final int target = LONG.indexOf("needle") + 2;
            new ActualCleaningCycle8GestureHostTest.Gesture(o, UrlBreaks.pointForOffset(o, target, 0.5f)).alone().hold().up(0, 0);
            ActualCleaningCycle8GestureHostTest.idle();
            settleModes(alive, 1);
            final String was = ActualCleaningCycle8GestureHostTest.selected(o);
            final int modesBefore = alive[0];
            if (way == 0) breakStrategyRelayout(o); else hintRelayout(o);
            ActualCleaningCycle8GestureHostTest.idle();
            settleModes(alive, modesBefore);
            System.out.println("PROBE keep-selection way=" + (way == 0 ? "breakStrategy(nullLayouts)" : "setHint(checkForRelayout)") + " before='" + was + "' modesBefore=" + modesBefore
                    + " after='" + ActualCleaningCycle8GestureHostTest.selected(o) + "' modesAfter=" + alive[0]);
            if (way == 1) {
                assertEquals("needle", was);
                assertEquals("the selection survives", "needle", ActualCleaningCycle8GestureHostTest.selected(o));
                assertEquals("its action mode survives", modesBefore, alive[0]);
                assertEquals(1, modesBefore);
            }
        }
    }
}
