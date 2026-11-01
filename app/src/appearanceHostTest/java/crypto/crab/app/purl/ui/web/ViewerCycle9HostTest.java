package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.text.Selection;
import android.text.Spannable;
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
import static crypto.crab.app.purl.ui.web.ViewerCycle8HostTest.*;
import static org.junit.Assert.*;

/**
 * Viewer cycle 9 (V5 of viewer-08-opus): a pressed line that moves DOWN with the switch to ordinary wrapping, in a field that cannot scroll that far and has no scrolling
 * ancestor (a header-like frame), is held by the field's own scroll past the end of its text. Every owner gesture is compared with an ordinary selectable TextView in the same
 * frame, which must first show the framework's drag, extension and action mode (the control's preconditions).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle9HostTest {

    @Test public void aLineThatMovesDownInAFrameThatCannotScrollIsHeldByTheFieldsOwnScrollAndTheGestureEqualsAnOrdinaryView() {
        int exercised = 0, extended = 0, capped = 0;
        for (String value : new String[] {DOWN_CANDIDATES[6], DOWN_CANDIDATES[0]})
        for (boolean zorro : new boolean[] {false, true}) for (boolean cap : new boolean[] {true, false})
        for (int width : value == DOWN_CANDIDATES[6] ? new int[] {110, 140} : new int[] {120}) {
            final java.util.regex.Matcher words = java.util.regex.Pattern.compile("[a-z]{4,}").matcher(value);
            while (words.find()) {
                final String word = words.group();
                if (value.indexOf(word) != words.start()) continue; // the gesture helper presses the first occurrence
                final String where = (zorro ? "E " : "B ") + width + "dp " + (cap ? "capped " : "unbounded ") + word;
                final ActivityController<Activity> probe = Robolectric.buildActivity(Activity.class).setup();
                final int[] probeHold;
                try { final ViewerUrlTextView f = attach(probe, owner(probe.get(), zorro, cap), width, value, Host.FRAME, 0); pressOnly(f, value, words.start() + word.length() / 2); probeHold = f.lastHoldForTest(); }
                finally { probe.pause().stop().destroy(); }
                if (probeHold[0] <= 0 || probeHold[5] <= 0) continue; // only lines that moved down further than anything else could hold
                exercised++;
                if (cap) capped++;
                final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
                final Outcome c;
                try { c = gesture(attach(twin, new TextView(twin.get()), width, value, Host.FRAME, 0), value, word, false); } finally { twin.pause().stop().destroy(); }
                // the control's preconditions: the framework's gesture really runs on this host for an ordinary view
                assertTrue(where + ": control selects the framework's word around the press (\"" + c.press + "\")", c.press.contains(word)); // its word iterator joins dotted labels
                assertNotEquals(where + ": control drag active", 0, c.afterPress[0]);
                assertEquals(where + ": control action mode at UP", 1, c.afterUp[3]);
                final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, cap), width, value, Host.FRAME, 0);
                    final int scrollBefore = f.getScrollY();
                    final Outcome o = gesture(f, value, word, false);
                    final int[] hold = f.lastHoldForTest();
                    System.out.println(describe("V5 owner " + where, o) + " hold=" + java.util.Arrays.toString(hold) + " over=" + f.overForTest() + "\n" + describe("V5 control " + where, c));
                    assertTrue(where + ": the line moved down with the switch", hold[0] > 0);
                    assertEquals(where + ": no scrolling ancestor", 0, hold[3]);
                    assertTrue(where + ": held by the field's own scroll past the end", hold[5] > 0);
                    assertEquals(where + ": nothing left unheld", 0, hold[4]);
                    assertTrue(where + ": the line stays under the finger after the platform's frame (finger " + o.fingerY + ", line " + o.lineAfterPress[0] + ".." + o.lineAfterPress[1] + ")",
                            o.fingerY >= o.lineAfterPress[0] - 1 && o.fingerY <= o.lineAfterPress[1] + 1);
                    assertEquals(where + ": the word an ordinary view selects", c.press, o.press);
                    assertNotEquals(where + ": the framework's drag is active", 0, o.afterPress[0]);
                    assertTrue(where + ": its anchor is inside the word", o.afterPress[1] >= value.indexOf(o.press) && o.afterPress[1] <= value.indexOf(o.press) + o.press.length());
                    assertEquals(where + ": the jitter changes nothing", o.press, o.jitter);
                    if (o.target >= 0 && c.target >= 0) {
                        assertEquals(where + ": the extension an ordinary view makes", c.move, o.move);
                        if (o.move.length() > o.press.length()) extended++;
                    }
                    assertEquals(where + ": the action mode at UP", 1, o.afterUp[3]);
                    assertTrue(where + ": the hold is still in place while the selection lasts", f.overForTest() > 0);
                    assertEquals(where + ": canonical text", value, f.getText().toString());
                    // the selection ends: the hold goes, the scroll returns, the design wrapping returns
                    Selection.setSelection((Spannable) f.getText(), 0);
                    ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
                    if (f.actionModes() > 0) { f.clearFocus(); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); }
                    assertFalse(where + ": ended", f.selecting());
                    assertEquals(where + ": no scroll past the end left", 0, f.overForTest());
                    assertEquals(where + ": the field's scroll is back", scrollBefore, f.getScrollY());
                    assertTrue(where + ": design wrapping back", f.unitSpans() > 0);
                } finally { controller.pause().stop().destroy(); }
            }
        }
        System.out.println("V5 exercised " + exercised + " moved-down presses in non-scrolling frames (" + capped + " capped), " + extended + " with a deliberate extension");
        assertTrue("moved-down presses in frames exercised (" + exercised + ")", exercised >= 6);
        assertTrue("capped and unbounded frames both exercised (" + capped + ")", capped > 0 && capped < exercised);
        assertTrue("with deliberate extensions (" + extended + ")", extended >= 2);
    }
}
