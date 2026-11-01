package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.os.SystemClock;
import android.text.Selection;
import android.text.Spannable;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.textclassifier.TextClassifier;
import android.graphics.RectF;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * Cycle 8 discriminating checks (host only: Robolectric NATIVE graphics, the real framework Editor, TextView, DynamicLayout and ScrollView Java; never a device, IME,
 * TalkBack, real handle or magnifier). The framework's selection state is read by TEST-ONLY reflection on its hidden Editor fields (production uses public API only).
 * Every gesture runs FIRST on an ordinary selectable TextView (the control), which must show the mechanism the owner is asserted to keep: an active drag after the long
 * press, extension into another word, and an action mode started at UP. The control's touch-screen UP and NO_OP TextClassifier are what let the host start that action
 * mode (the classifier's background task never completes on the host); the owner gets the same.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle8HostTest {
    static final String LONG = ActualViewerSceneHostTest.LONG_URL;
    static boolean TRACE = Boolean.getBoolean("purl.trace8");

    // ---- test-only reflection on the framework's hidden selection state -------------------------------------------------------------------

    static Object field(Object owner, Class<?> type, String name) {
        try { final java.lang.reflect.Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(owner); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** {drag accelerator mode, drag start offset, drag line, action mode alive (1/0)} of the framework Editor of {@code v}. */
    static int[] editor(TextView v) {
        final Object editor = field(v, TextView.class, "mEditor");
        assertNotNull("a selectable TextView has an Editor", editor);
        final Object controller = field(editor, editor.getClass(), "mSelectionModifierCursorController");
        final boolean mode = field(editor, editor.getClass(), "mTextActionMode") != null;
        if (controller == null) return new int[] {0, -1, -1, mode ? 1 : 0};
        return new int[] {(Integer) field(controller, controller.getClass(), "mDragAcceleratorMode"), (Integer) field(controller, controller.getClass(), "mStartOffset"),
                (Integer) field(controller, controller.getClass(), "mLineSelectionIsOn"), mode ? 1 : 0};
    }

    // ---- fixtures ---------------------------------------------------------------------------------------------------------------------------

    /** Where the field sits: a plain frame (a header), or a vertical ScrollView with content above it (a dialog body / Details pane). */
    enum Host { FRAME, SCROLL }

    static <T extends TextView> T attach(ActivityController<Activity> controller, T field, int widthDp, String value, Host host, int aboveDp) {
        final Activity activity = controller.get();
        final float density = activity.getResources().getDisplayMetrics().density;
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        field.setTypeface(android.graphics.Typeface.MONOSPACE);
        field.setTextIsSelectable(true);
        field.setTextClassifier(TextClassifier.NO_OP);
        field.setText(value);
        final FrameLayout root = new FrameLayout(activity);
        if (host == Host.FRAME) root.addView(field, new FrameLayout.LayoutParams(Math.round(widthDp * density), -2));
        else {
            final ScrollView scroll = new ScrollView(activity);
            final android.widget.LinearLayout column = new android.widget.LinearLayout(activity);
            column.setOrientation(android.widget.LinearLayout.VERTICAL);
            final View above = new View(activity);
            column.addView(above, new android.widget.LinearLayout.LayoutParams(-1, Math.round(aboveDp * density)));
            column.addView(field, new android.widget.LinearLayout.LayoutParams(Math.round(widthDp * density), -2));
            final View below = new View(activity);
            column.addView(below, new android.widget.LinearLayout.LayoutParams(-1, Math.round(900 * density)));
            scroll.addView(column);
            root.addView(scroll, new FrameLayout.LayoutParams(-1, Math.round(420 * density)));
        }
        activity.setContentView(root);
        controller.visible();
        ShadowLooper.idleMainLooper();
        return field;
    }

    static ViewerUrlTextView owner(Activity activity, boolean zorro, boolean capped) {
        final ViewerUrlTextView view = new ViewerUrlTextView(activity);
        view.setSkinForTest(zorro);
        view.setKind(ViewerUrlBreaks.Kind.URL);
        if (!capped) view.unbounded();
        return view;
    }

    static int[] windowOf(View v) { final int[] at = new int[2]; v.getLocationInWindow(at); return at; }

    /** Sends an event at a point of the FIELD (field coordinates at the time of DOWN) through the window's root, as a finger would. */
    static void send(View root, int action, long down, float windowX, float windowY, boolean touchscreen) {
        final int[] rootAt = windowOf(root);
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, windowX - rootAt[0], windowY - rootAt[1], 0);
        if (touchscreen) event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { root.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    static String selected(TextView f) { return f.hasSelection() ? f.getText().subSequence(Math.min(f.getSelectionStart(), f.getSelectionEnd()), Math.max(f.getSelectionStart(), f.getSelectionEnd())).toString() : ""; }

    static String shape(TextView f) { final StringBuilder b = new StringBuilder(); for (int i = 0; i < f.getLineCount(); i++) b.append(f.getLayout().getLineStart(i)).append('-').append(f.getLayout().getLineEnd(i)).append(' '); return b.toString(); }

    /** The window point of the middle of character {@code offset} on the field's CURRENT layout. */
    static float[] windowPointOf(TextView f, int offset) {
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(offset);
        final int[] at = windowOf(f);
        // (the last character of a line ends at the line's right edge, not at the next line's start)
        final float right = offset + 1 < f.length() && l.getLineForOffset(offset + 1) == line ? l.getPrimaryHorizontal(offset + 1) : l.getLineRight(line);
        return new float[] {at[0] + (l.getPrimaryHorizontal(offset) + right) / 2f + f.getTotalPaddingLeft() - f.getScrollX(),
                at[1] + (l.getLineTop(line) + l.getLineBottom(line)) / 2f + f.getTotalPaddingTop() - f.getScrollY()};
    }

    /** Window top and bottom of the line holding {@code offset}, on the current layout. */
    static float[] windowLineOf(TextView f, int offset) {
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(offset);
        final int[] at = windowOf(f);
        return new float[] {at[1] + l.getLineTop(line) + f.getTotalPaddingTop() - f.getScrollY(), at[1] + l.getLineBottom(line) + f.getTotalPaddingTop() - f.getScrollY()};
    }

    /** Brings the line of {@code offset} into the visible part of a capped field and of its scrolling host, as a person scrolls to it before pressing. */
    static void reveal(TextView f, int offset) {
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(offset);
        final int overflow = Math.max(0, l.getHeight() + f.getTotalPaddingTop() + f.getTotalPaddingBottom() - f.getHeight());
        f.scrollTo(0, Math.max(0, Math.min(overflow, l.getLineTop(line) - f.getHeight() / 3)));
        // in a scrolling host the whole field is shown when it fits (a field partly above the viewport is scrolled into view by the platform when it takes focus at the long
        // press, for an ordinary view too, which moves everything under the finger); a taller one puts the line at a third of the viewport
        if (f.getParent() instanceof ViewGroup column && column.getParent() instanceof ScrollView scroll) {
            scroll.scrollTo(0, Math.max(0, f.getHeight() <= scroll.getHeight() - 20 ? f.getTop() - 10 : f.getTop() + f.getTotalPaddingTop() + l.getLineTop(line) - f.getScrollY() - scroll.getHeight() / 3));
        }
        ShadowLooper.idleMainLooper();
    }

    /**
     * A character of another word on the SAME line of the current layout as the word {@code [ws, we)}, the one farthest from the finger's window x and more than a touch
     * slop away from it (by a quarter), so the move is a deliberate drag (a move across lines goes through the framework's line-switch and finger-offset logic, whose host handle metrics are
     * not a device's); -1 when the line holds no such word.
     */
    static int sameLineWord(TextView f, int ws, int we, float fingerX) {
        final CharSequence t = f.getText();
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(ws), ls = l.getLineStart(line), le = l.getLineEnd(line);
        final float slop = ViewConfiguration.get(f.getContext()).getScaledTouchSlop();
        int best = -1; float far = 1.25f * slop;
        for (int j = ls; j < le; j++) {
            if (j >= ws && j < we || !Character.isLetterOrDigit(t.charAt(j))) continue;
            final float d = Math.abs(windowPointOf(f, j)[0] - fingerX);
            if (d > far) { far = d; best = j; }
        }
        if (best < 0) { final StringBuilder b = new StringBuilder("TARGET8 none on line " + line + " [" + ls + "," + le + ") \"" + t.subSequence(ls, le) + "\" finger " + fingerX + " slop " + slop + ":");
            for (int j = ls; j < le; j++) b.append(' ').append(j).append('@').append(Math.round(windowPointOf(f, j)[0])); System.out.println(b); }
        return best;
    }

    static final class Outcome {
        String press = "", jitter = "", move = "", up = "", shapePress = "", shapeUp = "";
        int[] afterPress, afterMove, afterUp;
        int target = -1, residual, gap, modes, moveStart = -1, moveEnd = -1;
        float fingerY;
        float[] lineAfterPress;
        boolean selecting;
    }

    /** DOWN in the middle of {@code word}, hold past the long-press deadline, a jitter inside the slop, a deliberate move to the next word on the layout now shown, UP or CANCEL. */
    static Outcome gesture(TextView f, String value, String word, boolean cancel) {
        final View root = f.getRootView().findViewById(android.R.id.content);
        final int at = value.indexOf(word);
        final int pressed = at + word.length() / 2;
        reveal(f, pressed);
        final float[] p = windowPointOf(f, pressed);
        if (TRACE) System.out.println("TRACE8 after reveal windowY=" + windowOf(f)[1] + " press point " + p[0] + "," + p[1] + " scroll=" + (f.getParent().getParent() instanceof ScrollView s ? s.getScrollY() : -1));
        final Outcome o = new Outcome();
        o.fingerY = p[1];
        final long down = SystemClock.uptimeMillis();
        if (TRACE) f.setOnTouchListener((v, e) -> { System.out.println("TRACE8 field gets " + MotionEvent.actionToString(e.getActionMasked()) + " at " + e.getX() + "," + e.getY() + " t=" + (e.getEventTime() - e.getDownTime())); return false; });
        send(root, MotionEvent.ACTION_DOWN, down, p[0], p[1], false);
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
        o.press = selected(f);
        o.afterPress = editor(f);
        o.shapePress = shape(f);
        o.lineAfterPress = windowLineOf(f, pressed);
        if (f instanceof ViewerUrlTextView v) { o.residual = v.holdResidualForTest(); o.gap = v.gapForTest(); }
        final int slop = ViewConfiguration.get(f.getContext()).getScaledTouchSlop();
        send(root, MotionEvent.ACTION_MOVE, down, p[0] + slop / 4f, p[1] + 1, false);
        ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        send(root, MotionEvent.ACTION_MOVE, down, p[0] - slop / 4f, p[1], false);
        ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        o.jitter = selected(f);
        // the next word, on the layout that is on screen now (the finger sees this layout)
        o.target = sameLineWord(f, at, at + word.length(), p[0]);
        final float[] q = o.target >= 0 ? windowPointOf(f, o.target) : p;
        for (int step = 1; step <= 8; step++) {
            send(root, MotionEvent.ACTION_MOVE, down, p[0] + (q[0] - p[0]) * step / 8f, p[1] + (q[1] - p[1]) * step / 8f, false); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
            if (TRACE) { final Object ed = field(f, TextView.class, "mEditor"); final Object cc = field(ed, ed.getClass(), "mSelectionModifierCursorController");
                System.out.println("TRACE8 step " + step + " sel=\"" + selected(f) + "\" scroll=" + f.getScrollY() + " havent=" + field(cc, cc.getClass(), "mHaventMovedEnoughToStartDrag") + " switched=" + field(cc, cc.getClass(), "mSwitchedLines") + " line=" + field(cc, cc.getClass(), "mLineSelectionIsOn") + " stayed=" + field(cc, cc.getClass(), "mGestureStayedInTapRegion")); }
        }
        o.move = selected(f);
        o.moveEnd = f.hasSelection() ? Math.max(f.getSelectionStart(), f.getSelectionEnd()) : -1;
        o.moveStart = f.hasSelection() ? Math.min(f.getSelectionStart(), f.getSelectionEnd()) : -1;
        o.afterMove = editor(f);
        send(root, cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, down, q[0], q[1], true);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        o.up = selected(f);
        o.afterUp = editor(f);
        o.shapeUp = shape(f);
        if (f instanceof ViewerUrlTextView v) { o.modes = v.actionModes(); o.selecting = v.selecting(); }
        return o;
    }

    static String describe(String where, Outcome o) {
        return "GESTURE8 " + where + " press=\"" + o.press + "\" drag=" + java.util.Arrays.toString(o.afterPress) + " jitter=\"" + o.jitter + "\" target=" + o.target + " move=\"" + o.move + "\" dragMove="
                + java.util.Arrays.toString(o.afterMove) + " up=\"" + o.up + "\" afterUp=" + java.util.Arrays.toString(o.afterUp) + " modes=" + o.modes + " fingerY=" + o.fingerY + " line=" + java.util.Arrays.toString(o.lineAfterPress)
                + " residual=" + o.residual + " gap=" + o.gap;
    }

    // ---- R1: the framework's own gesture survives the switch of wrapping ---------------------------------------------------------------------

    @Test public void theOrdinaryControlShowsAnActiveDragExtensionAndAnActionModeOnThisHost() {
        for (String word : new String[] {"session", "synthetic", "resource"}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final TextView f = attach(controller, new TextView(controller.get()), 150, LONG, Host.FRAME, 0);
                final Outcome o = gesture(f, LONG, word, false);
                System.out.println(describe("control " + word, o));
                assertEquals("the pressed word", word, o.press);
                assertNotEquals("the framework's drag is active after the long press (word mode)", 0, o.afterPress[0]);
                assertTrue("its anchor is inside the word", o.afterPress[1] >= LONG.indexOf(o.press) && o.afterPress[1] <= LONG.indexOf(o.press) + o.press.length());
                assertEquals("a jitter inside the slop changes nothing", o.press, o.jitter);
                assertTrue("another word on the pressed line", o.target > 0);
                assertTrue("a deliberate move into another word on the line extends the selection (\"" + o.move + "\")", o.move.length() > o.press.length() && o.move.contains(o.press));
                assertTrue("the extension covers the word the finger moved to (" + o.moveStart + ".." + o.moveEnd + ", target " + o.target + ")", o.moveStart <= o.target && o.moveEnd > o.target);
                assertEquals("UP starts the selection action mode (the toolbar)", 1, o.afterUp[3]);
                assertTrue("UP keeps the extension", o.up.contains(o.move));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void aLongPressOnTheOwnerKeepsTheFrameworksDragExtensionAndToolbarInBothSkinsCappedAndUnbounded() {
        final StringBuilder report = new StringBuilder();
        for (boolean zorro : new boolean[] {false, true}) for (Host host : Host.values()) for (String word : new String[] {"session", "synthetic", "resource", "another"}) {
            final String where = (zorro ? "E " : "B ") + host + " " + word;
            final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
            final Outcome c;
            try { c = gesture(attach(twin, new TextView(twin.get()), 150, LONG, host, 300), LONG, word, false); } finally { twin.pause().stop().destroy(); }
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, host == Host.FRAME), 150, LONG, host, 300);
                assertTrue(where + ": the design layout carries units before the press", f.unitSpans() > 0);
                final String design = shape(f);
                final Outcome o = gesture(f, LONG, word, false);
                System.out.println(describe("owner " + where, o) + "\n" + describe("control " + where, c) + "\nSHAPES design " + design + "\n  owner " + o.shapePress + "\n  control " + c.shapePress);
                assertEquals(where + ": the word an ordinary view selects", c.press, o.press);
                assertNotEquals(where + ": the framework's drag is still active after the switch of wrapping", 0, o.afterPress[0]);
                final int ws = LONG.indexOf(o.press);
                assertTrue(where + ": its anchor is inside the word (" + o.afterPress[1] + ")", o.afterPress[1] >= ws && o.afterPress[1] <= ws + o.press.length());
                assertEquals(where + ": platform wrapping from the long press on", 0, f.unitSpans());
                assertEquals(where + ": a jitter inside the slop changes nothing", o.press, o.jitter);
                assertTrue(where + ": another word on the pressed line", o.target > 0);
                assertTrue(where + ": a deliberate move into another word extends (\"" + o.move + "\")", o.move.length() > o.press.length() && o.move.contains(o.press));
                assertTrue(where + ": the extension covers the word the finger moved to (" + o.moveStart + ".." + o.moveEnd + ", target " + o.target + ")", o.moveStart <= o.target && o.moveEnd > o.target);
                assertEquals(where + ": the same extension an ordinary view makes for the same move", c.move, o.move);
                assertEquals(where + ": UP starts the framework's selection action mode", 1, o.afterUp[3]);
                assertTrue(where + ": the owner sees that action mode", o.modes >= 1);
                assertEquals(where + ": UP ends where an ordinary view's does", c.up, o.up);
                assertEquals(where + ": the layout holds still from the press to UP", o.shapePress, o.shapeUp);
                assertEquals(where + ": the platform layout is the ordinary one", c.shapePress, o.shapePress);
                assertTrue(where + ": the pressed line stays under the finger (finger " + o.fingerY + ", line " + o.lineAfterPress[0] + ".." + o.lineAfterPress[1] + ", residual " + o.residual + ")",
                        o.fingerY >= o.lineAfterPress[0] - 1 && o.fingerY <= o.lineAfterPress[1] + 1);
                assertEquals(where + ": canonical text", LONG, f.getText().toString());
                // the selection ends fully: the range collapses, the action mode ends, the inset goes, and the design wrapping returns exactly
                Selection.setSelection((Spannable) f.getText(), Math.min(f.getSelectionStart(), f.getSelectionEnd()));
                ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
                assertEquals(where + ": no action mode", 0, f.actionModes());
                assertFalse(where + ": the selection state ended", f.selecting());
                assertEquals(where + ": no inset", 0, f.gapForTest());
                assertTrue(where + ": units again", f.unitSpans() > 0);
                assertEquals(where + ": exactly the design layout as before", design, shape(f));
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println(report);
    }

    // ---- double tap and CANCEL ------------------------------------------------------------------------------------------------------------

    /** Tap, then DOWN again at the same point inside the double-tap timeout: the framework selects the word in that DOWN and starts its drag; then a move, UP or CANCEL. */
    static Outcome doubleTap(TextView f, String value, String word, boolean cancel) {
        final View root = f.getRootView().findViewById(android.R.id.content);
        final int at = value.indexOf(word), pressed = at + word.length() / 2;
        reveal(f, pressed);
        final float[] p = windowPointOf(f, pressed);
        final Outcome o = new Outcome();
        o.fingerY = p[1];
        final long first = SystemClock.uptimeMillis();
        send(root, MotionEvent.ACTION_DOWN, first, p[0], p[1], false);
        ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS);
        send(root, MotionEvent.ACTION_UP, first, p[0], p[1], false);
        ShadowLooper.idleMainLooper(60, TimeUnit.MILLISECONDS);
        final long down = SystemClock.uptimeMillis();
        send(root, MotionEvent.ACTION_DOWN, down, p[0], p[1], false);
        o.press = selected(f);
        o.afterPress = editor(f);
        o.shapePress = shape(f);
        o.lineAfterPress = windowLineOf(f, pressed);
        if (f instanceof ViewerUrlTextView v) { o.residual = v.holdResidualForTest(); o.gap = v.gapForTest(); }
        ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        o.target = sameLineWord(f, at, at + word.length(), p[0]);
        final float[] q = o.target >= 0 ? windowPointOf(f, o.target) : p;
        for (int step = 1; step <= 8; step++) { send(root, MotionEvent.ACTION_MOVE, down, p[0] + (q[0] - p[0]) * step / 8f, p[1] + (q[1] - p[1]) * step / 8f, false); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); }
        o.move = selected(f);
        o.moveStart = f.hasSelection() ? Math.min(f.getSelectionStart(), f.getSelectionEnd()) : -1;
        o.moveEnd = f.hasSelection() ? Math.max(f.getSelectionStart(), f.getSelectionEnd()) : -1;
        o.afterMove = editor(f);
        send(root, cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, down, q[0], q[1], true);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        o.up = selected(f);
        o.afterUp = editor(f);
        o.shapeUp = shape(f);
        if (f instanceof ViewerUrlTextView v) { o.modes = v.actionModes(); o.selecting = v.selecting(); }
        return o;
    }

    @Test public void aDoubleTapSwitchesInsideTheFrameworksOwnDownAndKeepsItsDragAndToolbar() {
        for (boolean zorro : new boolean[] {false, true}) for (Host host : Host.values()) for (String word : new String[] {"session", "synthetic"}) {
            final String where = (zorro ? "E " : "B ") + host + " " + word;
            final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
            final Outcome c;
            try { c = doubleTap(attach(twin, new TextView(twin.get()), 150, LONG, host, 300), LONG, word, false); } finally { twin.pause().stop().destroy(); }
            System.out.println(describe("double-tap control " + where, c));
            assertEquals(where + ": the control selects the word at the second DOWN", word, c.press);
            assertNotEquals(where + ": the control's drag starts at that DOWN", 0, c.afterPress[0]);
            assertTrue(where + ": the control extends (\"" + c.move + "\")", c.move.length() > c.press.length());
            assertEquals(where + ": the control's action mode at UP", 1, c.afterUp[3]);
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, host == Host.FRAME), 150, LONG, host, 300);
                final Outcome o = doubleTap(f, LONG, word, false);
                System.out.println(describe("double-tap owner " + where, o) + " hold=" + java.util.Arrays.toString(f.lastHoldForTest()));
                assertEquals(where + ": the word", c.press, o.press);
                assertNotEquals(where + ": the framework's drag is active after the switch inside its DOWN", 0, o.afterPress[0]);
                assertTrue(where + ": its anchor is inside the word", o.afterPress[1] >= LONG.indexOf(word) && o.afterPress[1] <= LONG.indexOf(word) + word.length());
                assertEquals(where + ": platform wrapping", 0, f.unitSpans());
                assertTrue(where + ": the pressed line stays under the finger (finger " + o.fingerY + ", line " + o.lineAfterPress[0] + ".." + o.lineAfterPress[1] + ")", o.fingerY >= o.lineAfterPress[0] - 1 && o.fingerY <= o.lineAfterPress[1] + 1);
                assertEquals(where + ": the extension an ordinary view makes", c.move, o.move);
                assertEquals(where + ": the action mode at UP", 1, o.afterUp[3]);
                assertTrue(where + ": the owner sees it", o.modes >= 1);
                assertEquals(where + ": steady layout", o.shapePress, o.shapeUp);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void aCancelledLongPressLeavesTheSameStateAnOrdinaryViewLeavesAndASelfConsistentOwner() {
        for (boolean zorro : new boolean[] {false, true}) for (Host host : Host.values()) {
            final String where = (zorro ? "E " : "B ") + host;
            final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
            final Outcome c;
            try { c = gesture(attach(twin, new TextView(twin.get()), 150, LONG, host, 300), LONG, "session", true); } finally { twin.pause().stop().destroy(); }
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, host == Host.FRAME), 150, LONG, host, 300);
                final Outcome o = gesture(f, LONG, "session", true);
                System.out.println(describe("cancel owner " + where, o) + "\n" + describe("cancel control " + where, c));
                assertEquals(where + ": after CANCEL the same selection an ordinary view keeps", c.up, o.up);
                assertEquals(where + ": and the same action mode state", c.afterUp[3], o.afterUp[3]);
                assertEquals(where + ": the state follows the range: selecting exactly while a range or an action mode exists", f.hasSelection() || f.actionModes() > 0, f.selecting());
                assertEquals(where + ": canonical text", LONG, f.getText().toString());
                // the person taps elsewhere: the range goes, the design wrapping returns
                Selection.setSelection((Spannable) f.getText(), 0);
                ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
                assertFalse(where + ": ended", f.selecting());
                assertTrue(where + ": design wrapping back", f.unitSpans() > 0);
                assertEquals(where + ": no inset left", 0, f.gapForTest());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- R2: the pressed line is held under the finger, also where the field itself cannot scroll -------------------------------------------

    /** Long press only (DOWN, the timer, CANCEL): the window position of the pressed line before and after the switch, and the owner's hold. */
    static float[] pressOnly(ViewerUrlTextView f, String value, int pressed) {
        final View root = f.getRootView().findViewById(android.R.id.content);
        reveal(f, pressed);
        final float[] p = windowPointOf(f, pressed);
        final float[] before = windowLineOf(f, pressed);
        final long down = SystemClock.uptimeMillis();
        send(root, MotionEvent.ACTION_DOWN, down, p[0], p[1], false);
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
        final float[] after = windowLineOf(f, pressed);
        final boolean selectedHere = f.hasSelection();
        send(root, MotionEvent.ACTION_CANCEL, down, p[0], p[1], false);
        ShadowLooper.idleMainLooper();
        return new float[] {p[1], before[0], before[1], after[0], after[1], selectedHere ? 1 : 0};
    }

    @Test public void thePressedLineStaysUnderTheFingerInCappedUnboundedAndScrollHostedFieldsAtSeveralWidths() {
        final StringBuilder report = new StringBuilder();
        int cases = 0, held = 0, movedDown = 0, byInset = 0, byOwnScroll = 0, byAncestor = 0, byOver = 0;
        final java.util.List<String> unheld = new java.util.ArrayList<>();
        for (String value : new String[] {LONG, DOWN_CANDIDATES[0], DOWN_CANDIDATES[6]}) {
        final java.util.regex.Matcher words = java.util.regex.Pattern.compile("[a-z]{4,}").matcher(value);
        final java.util.List<Integer> presses = new java.util.ArrayList<>();
        while (words.find()) presses.add(words.start() + 2);
        for (int width : value == LONG ? new int[] {120, 150, 210} : value == DOWN_CANDIDATES[6] ? new int[] {110, 140} : new int[] {150, 200}) for (boolean zorro : new boolean[] {false, true}) for (Host host : Host.values()) for (boolean capped : new boolean[] {true, false}) {
            if (host == Host.SCROLL && capped) continue;
            for (int pressed : presses) {
                final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, capped), width, value, host, 300);
                    final float[] r = pressOnly(f, value, pressed);
                    final int[] hold = f.lastHoldForTest();
                    cases++;
                    final boolean ok = r[5] == 1 && r[0] >= r[3] - 1 && r[0] <= r[4] + 1;
                    if (ok) held++; else unheld.add(width + "dp " + (zorro ? "E " : "B ") + host + (capped ? " capped" : " unbounded") + " " + value.substring(8, 20) + " @" + pressed + " finger " + r[0] + " line " + r[3] + ".." + r[4] + " hold " + java.util.Arrays.toString(hold) + " selected " + r[5]);
                    if (hold[0] > 0) movedDown++;
                    if (hold[1] != 0) byOwnScroll++;
                    if (hold[2] != 0) byInset++;
                    if (hold[3] != 0) byAncestor++;
                    if (hold[5] != 0) byOver++;
                } finally { controller.pause().stop().destroy(); }
            }
        }
        }
        report.append("HOLD8 cases=").append(cases).append(" held=").append(held).append(" movedDown=").append(movedDown).append(" ownScroll=").append(byOwnScroll).append(" inset=").append(byInset).append(" ancestor=").append(byAncestor).append(" pastEnd=").append(byOver).append('\n');
        for (String u : unheld) report.append("HOLD8 NOT HELD ").append(u).append('\n');
        System.out.println(report);
        // cycle 9 (V5): a line that moved down in a field with nowhere else to scroll is held by the field's own scroll past its end, so the switch leaves NO press unheld; what
        // may remain is only a press whose line did not move at the switch (hold all 0) and that the platform's own selection-end scroll of a capped field moved afterwards
        for (String u : unheld) assertTrue("only the platform's own later scroll may move a pressed line: " + u, u.contains("hold [0, 0, 0, 0, 0, 0]") && !u.contains("selected 0.0"));
        assertTrue("the survey includes lines that move down (" + movedDown + ")", movedDown > 0);
        assertTrue("and lines held by a scrolling ancestor (" + byAncestor + ")", byAncestor > 0);
    }

    static final String[] DOWN_CANDIDATES = {
            "https://very.long.subdomain.chain.of.many.labels.example.invalid/some-path-with-hyphens/another?x=1&y=2",
            "https://abc.def.ghi.jkl.mno.pqr.stu.vwx.yzz.example.invalid/a-b-c-d-e-f-g-h-i-j-k-l-m-n",
            "https://e.invalid/?alpha-beta=gamma-delta&epsilon-zeta=eta-theta&iota-kappa=lambda-mu&nu-xi=omicron-pi",
            "https://news.example.co.uk/world-politics/2026/oct/19/a-very-long-headline-slug-with-many-words-in-it?utm_campaign=x.y.z",
            "https://cdn.static.images.assets.example.com/v2/x_y_z/file_name_with_underscores.final.version.png",
            "https://example.invalid/some/path/abc.def.ghi.jkl.mno.pqr.stu/next-words-here/and-more-words/final-segment?query-one=1&query-two=2",
            "https://example.invalid/a/b/c/one.two.three.four.five.six.seven/eight-nine-ten/eleven-twelve/thirteen-fourteen?fifteen=sixteen"};

    /** Print only: fixtures and widths where the platform's wrapping puts a character on a LOWER line than the design wrapping (its line moves down when a selection starts). */
    @Test public void diagnosticWhereThePlatformWrappingMovesAWordDown() {
        final Application app = ApplicationProvider.getApplicationContext();
        final StringBuilder b = new StringBuilder();
        for (int c = 0; c < DOWN_CANDIDATES.length; c++) for (boolean zorro : new boolean[] {false, true}) for (int width = 100; width <= 320; width += 10) {
            final String value = DOWN_CANDIDATES[c];
            final ViewerUrlTextView own = new ViewerUrlTextView(app);
            own.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); own.setTypeface(android.graphics.Typeface.MONOSPACE); own.setSkinForTest(zorro); own.unbounded(); own.setText(value);
            final TextView plain = new TextView(app);
            plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextIsSelectable(true); plain.setText(value);
            for (TextView v : new TextView[] {own, plain}) { v.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width * app.getResources().getDisplayMetrics().density), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight()); }
            // a WORD moves down when its middle character is on a lower line of the platform's wrapping
            final java.util.regex.Matcher m = java.util.regex.Pattern.compile("[a-z]{3,}").matcher(value);
            final StringBuilder moved = new StringBuilder();
            while (m.find()) { final int mid = (m.start() + m.end()) / 2; final int d = plain.getLayout().getLineForOffset(mid) - own.getLayout().getLineForOffset(mid); if (d > 0) moved.append(' ').append(m.group()).append('+').append(d); }
            if (moved.length() > 0) b.append("DOWN8 candidate ").append(c).append(zorro ? " E " : " B ").append(width).append("dp words down:").append(moved).append('\n');
        }
        System.out.println(b.length() == 0 ? "DOWN8 none" : b.toString());
    }

    @Test public void aWordThatMovesDownIsHeldByTheScrollingAncestorAndTheFrameworksTouchIsReanchoredSoItsDragStillWorks() {
        // hyphenated query words (separate words for the framework's word iterator) whose line the platform's wrapping puts lower (diagnosticWhereThePlatformWrappingMovesAWordDown)
        final String value = DOWN_CANDIDATES[6];
        int exercised = 0, extended = 0;
        for (boolean zorro : new boolean[] {false, true}) for (int width : new int[] {100, 110, 140}) for (String word : new String[] {"nine", "eleven", "twelve", "thirteen", "fifteen", "sixteen"}) {
            final String where = (zorro ? "E " : "B ") + width + "dp " + word;
            final ActivityController<Activity> probe = Robolectric.buildActivity(Activity.class).setup();
            final int moved;
            try { final ViewerUrlTextView f = attach(probe, owner(probe.get(), zorro, false), width, value, Host.SCROLL, 300); pressOnly(f, value, value.indexOf(word) + 1); moved = f.lastHoldForTest()[0]; } finally { probe.pause().stop().destroy(); }
            if (moved <= 0) continue;
            exercised++;
            final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
            final Outcome c;
            try { c = gesture(attach(twin, new TextView(twin.get()), width, value, Host.SCROLL, 300), value, word, false); } finally { twin.pause().stop().destroy(); }
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, false), width, value, Host.SCROLL, 300);
                final Outcome o = gesture(f, value, word, false);
                final int[] hold = f.lastHoldForTest();
                System.out.println(describe("down owner " + where, o) + " hold=" + java.util.Arrays.toString(hold) + "\n" + describe("down control " + where, c));
                assertTrue(where + ": the line moved down with the switch", hold[0] > 0);
                assertTrue(where + ": held by the scrolling ancestor", hold[3] > 0);
                assertEquals(where + ": nothing left", 0, hold[4]);
                assertTrue(where + ": the line stays under the finger (finger " + o.fingerY + ", line " + o.lineAfterPress[0] + ".." + o.lineAfterPress[1] + ")", o.fingerY >= o.lineAfterPress[0] - 1 && o.fingerY <= o.lineAfterPress[1] + 1);
                assertEquals(where + ": the word", c.press, o.press);
                assertNotEquals(where + ": the framework's drag is active after the re-anchor", 0, o.afterPress[0]);
                assertTrue(where + ": its anchor is inside the word", o.afterPress[1] >= value.indexOf(o.press) && o.afterPress[1] <= value.indexOf(o.press) + o.press.length());
                if (o.target >= 0) {
                    assertTrue(where + ": a deliberate move extends (\"" + o.move + "\")", o.move.length() > o.press.length() && o.move.contains(o.press));
                    assertEquals(where + ": the extension an ordinary view makes", c.move, o.move);
                    extended++;
                } else System.out.println("DOWN8 " + where + ": no other word on that line beyond the slop; extension not exercised here");
                assertEquals(where + ": the action mode at UP", 1, o.afterUp[3]);
                assertTrue(where + ": the owner sees it", o.modes >= 1);
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("DOWN8 exercised " + exercised + " moved-down gestures, " + extended + " with a deliberate extension");
        assertTrue("moved-down gestures that also extended (" + extended + ")", extended >= 2);
        assertTrue("moved-down gestures exercised the ancestor hold and the re-anchor (" + exercised + ")", exercised >= 3);
    }

    @Test public void diagnosticMovedDownPress() {
        final String value = DOWN_CANDIDATES[0];
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView f = attach(controller, owner(controller.get(), false, false), 150, value, Host.SCROLL, 300);
            System.out.println("MD8 design " + shape(f) + " units=" + f.unitSpans() + " width=" + f.getWidth());
            final TextView plain = new TextView(controller.get());
            plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextIsSelectable(true); plain.setText(value);
            plain.measure(View.MeasureSpec.makeMeasureSpec(f.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); plain.layout(0, 0, plain.getMeasuredWidth(), plain.getMeasuredHeight());
            System.out.println("MD8 plain  " + shape(plain));
            final float[] r = pressOnly(f, value, 20);
            System.out.println("MD8 after  " + shape(f) + " hold=" + java.util.Arrays.toString(f.lastHoldForTest()) + " r=" + java.util.Arrays.toString(r));
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void diagnosticBidiCarets() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (String value : new String[] {"تقرير-سنوي_٢٠٢٦.pdf", "report-דוח_2026-final.mht"}) {
            final ViewerUrlTextView own = new ViewerUrlTextView(app);
            own.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); own.setTypeface(android.graphics.Typeface.MONOSPACE); own.setSkinForTest(false); own.setKind(ViewerUrlBreaks.Kind.FILE); own.unbounded(); own.setText(value);
            final TextView plain = new TextView(app);
            plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextDirection(View.TEXT_DIRECTION_LTR); plain.setText(value);
            for (TextView v : new TextView[] {own, plain}) { v.setLayoutParams(new ViewGroup.LayoutParams(-1, -2)); v.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight()); }
            final StringBuilder b = new StringBuilder("BIDI8 " + value + " units=" + own.unitSpans() + ":");
            final android.text.Spanned s = (android.text.Spanned) own.getText();
            for (ViewerUrlBreaks.Unit u : s.getSpans(0, s.length(), ViewerUrlBreaks.Unit.class)) b.append(" [").append(s.getSpanStart(u)).append(',').append(s.getSpanEnd(u)).append(u.bidi() ? " bidi" : "").append(']');
            for (int i = 0; i <= value.length(); i++) b.append(String.format(" %d:%.0f/%.0f", i, own.getLayout().getPrimaryHorizontal(i), plain.getLayout().getPrimaryHorizontal(i)));
            System.out.println(b);
        }
    }

    // ---- R5: right-to-left phrases that contain spaces -------------------------------------------------------------------------------------

    static int[] ink(TextView view) {
        final android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFFFFFFFF);
        view.setTextColor(0xFF000000);
        view.draw(new android.graphics.Canvas(bitmap));
        final int[] px = new int[bitmap.getWidth() * bitmap.getHeight()];
        bitmap.getPixels(px, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        return px;
    }

    static boolean near(int value, int[] other, int row, int x, int w) {
        for (int dx = -1; dx <= 1; dx++) {
            final int k = row + x + dx;
            if (x + dx < 0 || x + dx >= w || k < 0 || k >= other.length) continue;
            if (Math.abs((other[k] & 0xFF) - (value & 0xFF)) < 64) return true;
        }
        return false;
    }

    static void layAt(TextView v, int px) {
        v.setLayoutParams(new ViewGroup.LayoutParams(-1, -2));
        v.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
    }

    static final Object[][] RTL_PHRASES = {
            // the reviewer's counterexample: a user-chosen imported file name (two hyphenated Hebrew tokens, a space, the extension), shown with FILE kind
            {"hebrew-file-phrase", ViewerUrlBreaks.Kind.FILE, "סיכום-ראשי דוח-שנתי.mht"},
            // the same name in a saved path (info_path)
            {"hebrew-path-phrase", ViewerUrlBreaks.Kind.PATH, "/storage/emulated/0/Download/סיכום-ראשי דוח-שנתי.mht"},
            {"arabic-phrase-digits", ViewerUrlBreaks.Kind.FILE, "تقرير سنوي ٢٠٢٦ نهائي.pdf"},
            {"hebrew-number", ViewerUrlBreaks.Kind.FILE, "דוח 2024 סופי.mht"},
            {"mixed-phrase", ViewerUrlBreaks.Kind.FILE, "report דוח שנתי final_version.mht"},
            {"hebrew-trailing-hyphen", ViewerUrlBreaks.Kind.FILE, "דוח- שנתי.mht"}};

    @Test public void rightToLeftPhrasesWithSpacesKeepOrdinaryTextsOrderInkAndCaretsOnEveryLineTheyShareWithIt() {
        final Application app = ApplicationProvider.getApplicationContext();
        final float density = app.getResources().getDisplayMetrics().density;
        final StringBuilder report = new StringBuilder();
        int bad = 0;
        for (boolean zorro : new boolean[] {false, true}) for (Object[] f : RTL_PHRASES) {
            final String value = (String) f[2];
            int single = 0, multi = 0, compared = 0;
            double worstCaret = 0; int worstInk = 0;
            for (int dp = 40; dp <= 900; dp += dp < 420 ? 10 : 480) {
                final TextView plain = new TextView(app);
                plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextDirection(View.TEXT_DIRECTION_LTR);
                plain.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                plain.setText(value);
                final ViewerUrlTextView own = new ViewerUrlTextView(app);
                own.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); own.setTypeface(android.graphics.Typeface.MONOSPACE); own.setSkinForTest(zorro); own.setKind((ViewerUrlBreaks.Kind) f[1]); own.unbounded();
                own.setText(value);
                layAt(plain, Math.round(dp * density)); layAt(own, Math.round(dp * density));
                assertEquals(value, own.getText().toString());
                if (!shape(own).equals(shape(plain))) continue; // only lines the design wrapping shares with ordinary text are comparable
                compared++;
                if (own.getLineCount() == 1) single++; else multi++;
                double caret = 0; int caretAt = -1;
                for (int i = 0; i <= value.length(); i++) { final double d = Math.abs(own.getLayout().getPrimaryHorizontal(i) - plain.getLayout().getPrimaryHorizontal(i)); if (d > caret) { caret = d; caretAt = i; } }
                // ink line by line, each line aligned on its own baseline (a line of units may be a pixel taller than ordinary text: the known per-script metric residual)
                final int[] a = ink(plain), b = ink(own);
                final int w = plain.getWidth();
                int inked = 0, differing = 0;
                for (int line = 0; line < plain.getLineCount(); line++) {
                    final int pb = plain.getLayout().getLineBaseline(line) + plain.getTotalPaddingTop(), ob = own.getLayout().getLineBaseline(line) + own.getTotalPaddingTop();
                    final int up = pb - plain.getLayout().getLineTop(line), down = plain.getLayout().getLineBottom(line) - pb;
                    for (int dy = -up; dy < down; dy++) for (int x = 0; x < w; x++) {
                        final int pa = (pb + dy) * w + x, oa = (ob + dy) * w + x;
                        final int pv = pa >= 0 && pa < a.length ? a[pa] : 0xFFFFFFFF, ov = oa >= 0 && oa < b.length ? b[oa] : 0xFFFFFFFF;
                        if (pv != 0xFFFFFFFF) inked++;
                        // a pixel differs only when no pixel of the other line within one column has nearly its value (a sub-pixel shift of anti-aliased ink is not a different glyph)
                        if (pv != ov && !near(pv, b, (ob + dy) * w, x, w) ) differing++;
                    }
                }
                worstCaret = Math.max(worstCaret, caret); worstInk = Math.max(worstInk, differing);
                if ((caret > 2 || differing > inked / 50) && dp == 900) try {
                    final java.io.File dir = new java.io.File("build/rtl8"); dir.mkdirs();
                    for (int k = 0; k < 2; k++) { final TextView tv = k == 0 ? plain : own; final android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(tv.getWidth(), tv.getHeight(), android.graphics.Bitmap.Config.ARGB_8888); bm.eraseColor(0xFFFFFFFF); tv.draw(new android.graphics.Canvas(bm));
                        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, (zorro ? "E-" : "B-") + f[0] + (k == 0 ? "-plain" : "-owner") + ".png"))) { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out); } }
                } catch (java.io.IOException e) { throw new AssertionError(e); }
                if (caret > 2 || differing > inked / 50) { bad++; report.append("RTL8 BAD ").append(zorro ? "E " : "B ").append(f[0]).append(' ').append(dp).append("dp lines=").append(own.getLineCount()).append(" caret=").append(caret).append("@").append(caretAt).append(" differing=").append(differing).append('/').append(inked).append('\n'); }
            }
            report.append(String.format("RTL8 %s %-22s compared widths=%d (single-line %d, multi-line %d) worstCaret=%.1fpx worstDifferingPixels=%d%n", zorro ? "E" : "B", f[0], compared, single, multi, worstCaret, worstInk));
            assertTrue(f[0] + ": compared on one line", single > 0);
            assertTrue(f[0] + ": compared on several lines", multi > 0);
        }
        System.out.println(report);
        assertEquals("right-to-left phrases draw and place their characters as ordinary text does:\n" + report, 0, bad);
    }

    @Test public void rightToLeftPhrasesKeepOrdinaryAccessibilityRectanglesAndTheirPressedCharacter() {
        final StringBuilder report = new StringBuilder();
        int compared = 0, mismatched = 0, hits = 0, hitMisses = 0, runEdges = 0;
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        final android.widget.LinearLayout column = new android.widget.LinearLayout(controller.get());
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        controller.get().setContentView(column);
        controller.visible();
        try {
            for (boolean zorro : new boolean[] {false, true}) for (Object[] f : RTL_PHRASES) for (int dp : new int[] {120, 200, 900}) {
                final String value = (String) f[2];
                column.removeAllViews();
                final TextView plain = new TextView(controller.get());
                plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextDirection(View.TEXT_DIRECTION_LTR); plain.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                plain.setText(value);
                final ViewerUrlTextView own = new ViewerUrlTextView(controller.get());
                own.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); own.setTypeface(android.graphics.Typeface.MONOSPACE); own.setSkinForTest(zorro); own.setKind((ViewerUrlBreaks.Kind) f[1]); own.unbounded();
                own.setText(value);
                final int w = Math.round(dp * controller.get().getResources().getDisplayMetrics().density);
                column.addView(plain, new android.widget.LinearLayout.LayoutParams(w, -2)); column.addView(own, new android.widget.LinearLayout.LayoutParams(w, -2));
                ShadowLooper.idleMainLooper();
                if (!shape(own).equals(shape(plain))) continue;
                final RectF[] a = ViewerCycle7HostTest.rects(plain), b = ViewerCycle7HostTest.rects(own);
                double worst = 0;
                for (int i = 0; i < Math.min(a.length, b.length); i++) {
                    if (a[i] == null || b[i] == null) continue;
                    final double d = Math.max(Math.abs(a[i].left - b[i].left), Math.abs(a[i].right - b[i].right));
                    compared++;
                    if (d > 1.0) mismatched++;
                    worst = Math.max(worst, d);
                }
                // the character an ordinary view finds under a point is the one the owner gives the framework at touch-down (its long press and drag use it)
                // (a quarter of the character's width in from each of its edges: an exact centre is a tie that ordinary text may break either way)
                for (int i = 0; i < Math.min(a.length, value.length()); i++) {
                    if (a[i] == null || a[i].width() < 2) continue;
                    final int line = plain.getLayout().getLineForOffset(i);
                    final float y = (plain.getLayout().getLineTop(line) + plain.getLayout().getLineBottom(line)) / 2f + plain.getTotalPaddingTop();
                    for (float x : new float[] {a[i].left + a[i].width() / 4f, a[i].right - a[i].width() / 4f}) {
                        hits++;
                        final int po = plain.getOffsetForPosition(x + plain.getTotalPaddingLeft(), y), oo = own.getOffsetForPosition(x + own.getTotalPaddingLeft(), y);
                        // an offset is a caret: where two offsets share one visual position (the edges of a right-to-left run), ordinary text may answer either; the owner must answer a
                        // caret at the same place, and it must be an edge of the pressed character itself (the word under the finger is the one selected)
                        final android.text.Layout pl = plain.getLayout();
                        final boolean samePlace = po == oo || Math.min(Math.min(Math.abs(pl.getPrimaryHorizontal(po) - pl.getPrimaryHorizontal(oo)), Math.abs(pl.getSecondaryHorizontal(po) - pl.getPrimaryHorizontal(oo))),
                                Math.min(Math.abs(pl.getPrimaryHorizontal(po) - pl.getSecondaryHorizontal(oo)), Math.abs(pl.getSecondaryHorizontal(po) - pl.getSecondaryHorizontal(oo)))) <= 1f;
                        if (po != oo) runEdges++;
                        if (!samePlace || oo != i && oo != i + 1) { hitMisses++; if (hitMisses <= 12) report.append("RTL8-HIT ").append(zorro ? "E " : "B ").append(f[0]).append(' ').append(dp).append("dp char ").append(i).append(" x=").append(x).append(" plain ").append(po).append(" owner ").append(oo).append(" samePlace ").append(samePlace).append('\n'); }
                    }
                }
                report.append(String.format("RTL8-A11Y %s %-22s %3ddp lines=%d worstRect=%.1fpx%n", zorro ? "E" : "B", f[0], dp, own.getLineCount(), worst));
            }
        } finally { controller.pause().stop().destroy(); }
        System.out.println(report + "RTL8-A11Y TOTAL rectangles compared=" + compared + " off>1px=" + mismatched + " pressed points=" + hits + " other offset at the same caret place (run edges)=" + runEdges + " wrong=" + hitMisses);
        assertTrue("rectangles were compared", compared > 200);
        assertEquals("character rectangles of right-to-left phrases equal ordinary text within 1 px (API 34+ path)", 0, mismatched);
        assertEquals("at every pressed point the owner answers ordinary text's caret place, at an edge of the pressed character", 0, hitMisses);
    }

    // ---- R6: dictionary scripts in an over-wide unbroken token ------------------------------------------------------------------------------

    @Test public void aLongDictionaryScriptTokenWrapsAtItsWordsLikeOrdinaryText() {
        final Application app = ApplicationProvider.getApplicationContext();
        final float density = app.getResources().getDisplayMetrics().density;
        final String[][] fixtures = {{"thai", ViewerCycle7HostTest.repeat("สวัสดีครับผม", 400)}, {"thai-mixed", ViewerCycle7HostTest.repeat("ภาษาไทยเป็นภาษาที่สวยงาม", 200)},
                {"lao", ViewerCycle7HostTest.repeat("ສະບາຍດີປະເທດລາວ", 200)}, {"khmer", ViewerCycle7HostTest.repeat("សួស្តីប្រទេសកម្ពុជា", 200)}, {"myanmar", ViewerCycle7HostTest.repeat("မင်္ဂလာပါမြန်မာ", 200)}};
        final StringBuilder report = new StringBuilder();
        for (boolean zorro : new boolean[] {false, true}) for (String[] f : fixtures) for (int dp : new int[] {100, 150, 200}) {
            final TextView plain = new TextView(app);
            plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextDirection(View.TEXT_DIRECTION_LTR); plain.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
            plain.setText(f[1]);
            final ViewerUrlTextView own = new ViewerUrlTextView(app);
            own.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); own.setTypeface(android.graphics.Typeface.MONOSPACE); own.setSkinForTest(zorro); own.setKind(ViewerUrlBreaks.Kind.URL); own.unbounded();
            own.setText(f[1]);
            layAt(plain, Math.round(dp * density)); layAt(own, Math.round(dp * density));
            assertEquals(f[1], own.getText().toString());
            final android.icu.text.BreakIterator words = android.icu.text.BreakIterator.getLineInstance(java.util.Locale.ROOT);
            words.setText(f[1]);
            final BreakIteratorChars graphemes = new BreakIteratorChars(f[1]);
            int atWord = 0, atGrapheme = 0, inside = 0, plainAtWord = 0;
            for (int line = 1; line < own.getLineCount(); line++) {
                final int b = own.getLayout().getLineStart(line);
                if (words.isBoundary(b)) atWord++; else if (graphemes.boundary(b)) atGrapheme++; else inside++;
            }
            for (int line = 1; line < plain.getLineCount(); line++) if (words.isBoundary(plain.getLayout().getLineStart(line))) plainAtWord++;
            report.append(String.format("DICT8 %s %-10s %3ddp lines owner/plain=%d/%d breaks at word %d, grapheme-only %d, inside a cluster %d (plain at word %d of %d) spans=%d%n",
                    zorro ? "E" : "B", f[0], dp, own.getLineCount(), plain.getLineCount(), atWord, atGrapheme, inside, plainAtWord, plain.getLineCount() - 1, own.unitSpans()));
            assertEquals(f[0] + " " + dp + "dp: no break inside a grapheme cluster", 0, inside);
            // where ordinary text wraps at the script's words, so does the owner (the line count follows; the greedy fill may pick a different word on a line)
            if (plainAtWord == plain.getLineCount() - 1) {
                assertEquals(f[0] + " " + dp + "dp: every break at a word, as ordinary text", own.getLineCount() - 1, atWord);
                assertTrue(f[0] + " " + dp + "dp: about as many lines as ordinary text (" + own.getLineCount() + " vs " + plain.getLineCount() + ")", Math.abs(own.getLineCount() - plain.getLineCount()) <= Math.max(1, plain.getLineCount() / 50));
            }
        }
        System.out.println(report);
    }

    static final class BreakIteratorChars {
        private final java.text.BreakIterator it;
        BreakIteratorChars(String s) { it = java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT); it.setText(s); }
        boolean boundary(int at) { return it.isBoundary(at); }
    }

    // ---- R8: a same-text rebuild is not an accessibility event ------------------------------------------------------------------------------

    @Test public void aSameTextRebuildSendsExactlyTheEventsOfAPlainLiveRegionAndAGenuineChangeIsStillAnnounced() {
        for (boolean selectable : new boolean[] {false, true}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final android.view.accessibility.AccessibilityManager manager = (android.view.accessibility.AccessibilityManager) controller.get().getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
                final org.robolectric.shadows.ShadowAccessibilityManager shadow = org.robolectric.Shadows.shadowOf(manager);
                shadow.setEnabled(true);
                final String value = "https://example.invalid/" + "a".repeat(70) + "-bb-cc/" + "x".repeat(30) + "?id=abc&x=1";
                final Activity activity = controller.get();
                final float density = activity.getResources().getDisplayMetrics().density;
                final FrameLayout frame = new FrameLayout(activity);
                final TextView plain = new TextView(activity);
                plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); plain.setTypeface(android.graphics.Typeface.MONOSPACE); plain.setTextIsSelectable(selectable);
                plain.setText(value);
                plain.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                final ViewerUrlTextView own = new ViewerUrlTextView(activity);
                own.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); own.setTypeface(android.graphics.Typeface.MONOSPACE); own.setTextIsSelectable(selectable); own.unbounded();
                own.setText(value);
                own.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                frame.addView(plain, new FrameLayout.LayoutParams(Math.round(400 * density), -2));
                frame.addView(own, new FrameLayout.LayoutParams(Math.round(400 * density), -2));
                activity.setContentView(frame);
                controller.visible();
                ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
                final int[] counts = new int[2];
                for (int k = 0; k < 2; k++) {
                    final TextView v = k == 0 ? plain : own;
                    final int mark = shadow.getSentAccessibilityEvents().size();
                    for (int dp : new int[] {390, 150, 400}) { final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams(); lp.width = Math.round(dp * density); v.setLayoutParams(lp); ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS); }
                    for (android.view.accessibility.AccessibilityEvent e : shadow.getSentAccessibilityEvents().subList(mark, shadow.getSentAccessibilityEvents().size())) if (e.getSource() == null || true) counts[k]++;
                }
                final int installs = own.installs();
                final int mark = shadow.getSentAccessibilityEvents().size();
                own.setText(value + "&changed=1");
                ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
                final int changed = shadow.getSentAccessibilityEvents().size() - mark;
                System.out.println("A11Y8 selectable=" + selectable + " three relayouts: plain " + counts[0] + " owner " + counts[1] + " (owner installs so far " + installs + "); genuine change " + changed);
                assertTrue("the owner rebuilt its units for the new widths (a same-text rebuild happened)", installs >= 2);
                assertEquals("a same-text rebuild sends exactly the events a plain live-region view sends for the same relayouts", counts[0], counts[1]);
                assertTrue("a genuine change of text is announced", changed > 0);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- R9: keys, with a frame between them and a control that shows the mechanism ------------------------------------------------------------

    static void startSelectingMode(TextView f) {
        try { android.text.method.MetaKeyKeyListener.class.getMethod("startSelecting", View.class, Spannable.class).invoke(null, f, f.getText()); } // hidden platform API, test only
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    static String keys(TextView f, int from, int count, boolean selectingMode, boolean shiftOnEvent) {
        f.requestFocus();
        Selection.setSelection((Spannable) f.getText(), from);
        ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        if (selectingMode) startSelectingMode(f);
        for (int i = 0; i < count; i++) {
            f.onKeyDown(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT, 0, shiftOnEvent ? android.view.KeyEvent.META_SHIFT_ON : 0));
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); // a frame between keys, as a person's key presses have
        }
        return selected(f) + "|" + f.getSelectionStart() + "-" + f.getSelectionEnd();
    }

    @Test public void movementKeysThatExtendSwitchOnceAndKeysThatOnlyMoveTheCaretCostNothingWithAFrameBetweenKeys() {
        final String value = "http://stats.i2p/cgi-bin/x?id=abc&x=1";
        for (boolean zorro : new boolean[] {false, true}) for (boolean selectingMode : new boolean[] {true, false}) {
            final String variant = (zorro ? "E " : "B ") + (selectingMode ? "selecting mode" : "Shift on the key event only");
            // control first, a fresh ordinary read-only TextView for each variant
            final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
            final String plain;
            try { plain = keys(attach(twin, new TextView(twin.get()), 300, value, Host.FRAME, 0), 7, 5, selectingMode, !selectingMode); } finally { twin.pause().stop().destroy(); }
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, true), 300, value, Host.FRAME, 0);
                final int before = f.installs();
                final String owned = keys(f, 7, 5, selectingMode, !selectingMode);
                final int during = f.installs() - before;
                System.out.println("SHIFT8 " + variant + ": control " + plain + " owner " + owned + " owner installs during the keys " + during + " selecting=" + f.selecting());
                assertEquals(variant + ": the owner moves or extends exactly as the ordinary view", plain, owned);
                final boolean extended = !plain.startsWith("|");
                if (selectingMode) assertTrue(variant + ": the control shows the extension (\"" + plain + "\")", extended && plain.startsWith("stats|"));
                if (extended) {
                    assertTrue(variant + ": while extending, platform wrapping", f.selecting() && f.unitSpans() == 0);
                    assertEquals(variant + ": one switch for the whole key sequence, in place, not one per key", 1, during);
                    Selection.setSelection((Spannable) f.getText(), 3);
                    ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
                    assertFalse(variant + ": ended", f.selecting());
                    assertTrue(variant + ": design back", f.unitSpans() > 0);
                } else {
                    assertEquals(variant + ": a key that only moves the caret switches nothing, key after key", 0, during);
                    assertTrue(variant + ": design wrapping all along", !f.selecting() && f.unitSpans() > 0);
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void diagnosticScrollHostTrace() {
        TRACE = true;
        try {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = attach(controller, owner(controller.get(), false, false), 150, LONG, Host.SCROLL, 300);
                final ScrollView scroll = (ScrollView) f.getParent().getParent();
                System.out.println("TRACE8 before reveal scroll=" + scroll.getScrollY() + " fieldTop=" + f.getTop() + " h=" + f.getHeight() + " windowY=" + windowOf(f)[1]);
                final Outcome o = gesture(f, LONG, "session", false);
                System.out.println(describe("diag owner B SCROLL session", o) + " scrollAfter=" + scroll.getScrollY() + " windowY=" + windowOf(f)[1]);
            } finally { controller.pause().stop().destroy(); }
        } finally { TRACE = false; }
    }
}
