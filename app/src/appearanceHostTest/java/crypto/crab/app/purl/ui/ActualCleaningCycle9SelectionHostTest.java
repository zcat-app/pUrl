package crypto.crab.app.purl.ui;

import android.app.Application;
import android.os.SystemClock;
import android.text.Selection;
import android.text.Spannable;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.Gesture;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.LONG;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.idle;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.oracle;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.selected;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.touchOf;
import static org.junit.Assert.*;

/**
 * Cycle 9: the starts and endings the cycle-8 review found unhooked or unanchored (F2 viewport anchor of unfocused views, F3 pointer-less long click after a tap, F4 mouse double and
 * triple click, F5 directed keyboard anchors, restore of the viewport), each against the ordinary platform view doing the same thing in the same harness. Every oracle result is asserted
 * non-empty where a selection is expected. Touch events carry the touch-screen source (cycle-9 harness correction), so the platform's selection action mode really starts.
 * Host evidence only: no device handles, IME, TalkBack, mouse hardware or toolbar.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9SelectionHostTest {
    static final int W = 420;

    // ------------------------------------------------------------------------------------------------ harness
    static String range(TextView v) { return v.getSelectionStart() + "-" + v.getSelectionEnd(); }
    static int screenY(TextView v, float localY) { final int[] at = new int[2]; v.getLocationOnScreen(at); return Math.round(at[1] + localY); }
    static int rowOf(TextView v, int offset) { return screenY(v, ActualCleaningCycle7HostTest.pointOf(v, offset)[1]); }

    /** Counts the selection action modes of {@code v} that are alive, around whatever callback the view already has (the production views keep their own). */
    static int[] modes(TextView v) {
        final int[] alive = {0};
        final ActionMode.Callback inner = v.getCustomSelectionActionModeCallback();
        v.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) { final boolean ok = inner == null || inner.onCreateActionMode(mode, menu); if (ok) alive[0]++; return ok; }
            @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return inner != null && inner.onPrepareActionMode(mode, menu); }
            @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) { return inner != null && inner.onActionItemClicked(mode, item); }
            @Override public void onDestroyActionMode(ActionMode mode) { alive[0]--; if (inner != null) inner.onDestroyActionMode(mode); }
        });
        return alive;
    }
    /** The platform starts a selection action mode asynchronously (a text-classifier task, then a main-thread message): wait for it, bounded. */
    static void settleModes(int[] alive, int want) {
        for (int i = 0; i < 200 && alive[0] != want; i++) {
            ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS);
            try { Thread.sleep(5); } catch (InterruptedException e) { throw new AssertionError(e); }
        }
        ShadowLooper.idleMainLooper();
    }

    /**
     * A view in a window whose scroll view really scrolls ({@code height} pixels), scrolled so that {@code word} is in the middle; room below so the scroll is never clamped, and with
     * {@code above} room above it too (otherwise the view starts at the top, as in the cycle-8 harness). The view is attached before its first layout.
     */
    static <T extends TextView> T scrolling(T v, int height, String text, String word, boolean above) {
        final var activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final var scroll = new android.widget.ScrollView(activity);
        final var column = new android.widget.LinearLayout(activity);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        if (above) column.addView(new android.view.View(activity), new android.widget.LinearLayout.LayoutParams(W, 2 * height));
        column.addView(v, new android.widget.LinearLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(new android.view.View(activity), new android.widget.LinearLayout.LayoutParams(W, 2 * height));
        scroll.addView(column, new android.widget.FrameLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll, new android.view.ViewGroup.LayoutParams(W, height));
        final int ws = android.view.View.MeasureSpec.makeMeasureSpec(W, android.view.View.MeasureSpec.EXACTLY);
        scroll.measure(ws, android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY));
        scroll.layout(0, 0, W, height);
        ShadowLooper.idleMainLooper();
        final int top = v.getTop() + v.getLayout().getLineTop(v.getLayout().getLineForOffset(text.indexOf(word)));
        scroll.scrollTo(0, Math.max(0, top - height / 2));
        assertTrue("the scroll view really scrolls", scroll.getScrollY() > 0);
        assertFalse("the view is not focused before the gesture", v.isFocused());
        return v;
    }
    static <T extends TextView> T scrolling(T v, int height, String text, String word) { return scrolling(v, height, text, word, true); }
    static android.widget.ScrollView scrollOf(TextView v) { return (android.widget.ScrollView) v.getParent().getParent(); }

    static UrlTextView readOnly(String text) { return ActualCleaningCycle8GestureHostTest.readOnly(text); }
    static TextView plainSelectable(String text) {
        final var v = new TextView(ActualCleaningCycle7HostTest.ctx());
        ActualCleaningCycle7HostTest.style(v, W);
        v.setTextIsSelectable(true);
        v.setText(text);
        return v;
    }
    /** Not measured: the harness attaches every view before its first layout, as an inflated view is. */
    static <E extends EditText> E raw(E field, String text) {
        ActualCleaningCycle7HostTest.style(field, W);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setText(text);
        return field;
    }

    // ------------------------------------------------------------------------------------------------ F3: a long click without a pointer, after a tap
    private interface LongClick { void run(TextView v); }
    private static final LongClick PERFORM = TextView::performLongClick;
    private static final LongClick ACCESSIBILITY = v -> v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null);
    private static final LongClick KEYBOARD = v -> {
        final long now = SystemClock.uptimeMillis();
        v.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0));
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 200, java.util.concurrent.TimeUnit.MILLISECONDS);
        final long later = SystemClock.uptimeMillis();
        v.dispatchKeyEvent(new KeyEvent(now, later, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0));
    };

    /** Tap on the deep word, then a long click that is not a touch (performLongClick, accessibility long click, keyboard confirm-key long press): the ordinary view's own result. */
    @Test public void pointerlessLongClickAfterATapSelectsLikeTheOrdinaryViewOnOrdinaryWrapping() {
        final String[] names = {"performLongClick", "accessibility", "keyboard"};
        final LongClick[] ways = {PERFORM, ACCESSIBILITY, KEYBOARD};
        final int target = LONG.indexOf("needle") + 3;
        for (int w = 0; w < ways.length; w++) {
            final var o = ActualCleaningCycle7SelectionHostTest.attached(plainSelectable(LONG));
            final int[] oModes = modes(o);
            new Gesture(o, UrlBreaks.pointForOffset(o, target, 0.5f)).alone().tap();
            idle();
            ways[w].run(o);
            idle();
            final String expected = range(o);
            assertEquals(names[w] + ": the ordinary view selects the tapped word", "needle", selected(o));

            final var v = readOnly(LONG);
            final float[] point = touchOf(v, target);
            new Gesture(v, point).alone().tap();
            idle();
            assertTrue(names[w] + ": the tap left the design wrapping", UrlBreaks.isShaped(v.getText()) && !UrlBreaks.isPlainDisplay(v));
            final int rowBefore = rowOf(v, target);
            ways[w].run(v);
            idle();
            assertEquals(names[w] + ": the ordinary view's range", expected, range(v));
            assertTrue(names[w] + ": ordinary wrapping while selected", UrlBreaks.isPlainDisplay(v));
            assertFalse(names[w] + ": not left pressed", v.isPressed());
            assertEquals(names[w] + ": the word stays where it was", rowBefore, rowOf(v, target), 1.5f);
            assertEquals(LONG, v.getText().toString());
            System.out.println("F3 " + names[w] + " oracle=" + expected + " modes=" + oModes[0] + " ours=" + range(v));
        }
    }

    /** No touch has ever reached the view: the ordinary view selects nothing either, and the design wrapping stays (not a vacuous check: the oracle is asked the same). */
    @Test public void pointerlessLongClickOnAnUntouchedViewSelectsNothingLikeTheOrdinaryView() {
        final var o = ActualCleaningCycle7SelectionHostTest.attached(plainSelectable(LONG));
        PERFORM.run(o);
        idle();
        final var v = readOnly(LONG);
        PERFORM.run(v);
        idle();
        assertEquals("the ordinary view's result", selected(o), selected(v));
        assertFalse(UrlBreaks.isPlainDisplay(v));
        assertFalse(v.isPressed());
    }

    // ------------------------------------------------------------------------------------------------ F2: unfocused views keep the word on the finger's row
    /**
     * The whole gesture (long press, jitter, UP) on an UNFOCUSED view, against the platform's own view of the same kind in the same window: the selection and the screen row of the
     * touched character, held and after UP, are the platform's (within 1.5 px). The platform's own view does not always keep the word under the finger: focusing it lets the scroll view
     * reveal it (its bottom edge in the window), and that is what an ordinary view does here too; where the platform keeps it under the finger, so must this view. Rows are printed.
     */
    private static void platformEquivalentLongPress(String what, TextView ours, TextView platform, String text, int target, boolean shaped) {
        final var point = touchOf(ours, target);
        final int fingerY = screenY(ours, point[1]);
        final float fraction = UrlBreaks.fractionOf(ours, target, point[0], point[1]);
        if (shaped) assertTrue(what + ": the design wrapping before the gesture", UrlBreaks.isShaped(ours.getText()) && !UrlBreaks.isPlainDisplay(ours));
        final float[] oPoint = UrlBreaks.pointForOffset(platform, target, fraction);
        assertEquals(what + ": the same finger row in both windows", fingerY, screenY(platform, oPoint[1]), 1.5f);
        final var og = new Gesture(platform, oPoint).alone().hold();
        final String oHeld = range(platform);
        final int oRow = rowOf(platform, target);
        og.move(1, 1).up(1, 1);
        idle();
        final String oAfter = range(platform);
        final int oRowAfter = rowOf(platform, target);
        assertNotEquals(what + ": the platform's view selected something", platform.getSelectionStart(), platform.getSelectionEnd());
        final var g = new Gesture(ours, point).alone().hold();
        final String held = range(ours);
        final int row = rowOf(ours, target);
        g.move(1, 1).up(1, 1);
        idle();
        System.out.println("F2 " + what + " fingerRow=" + fingerY + " platform held=" + oHeld + "@" + oRow + " after=" + oAfter + "@" + oRowAfter + " | ours held=" + held + "@" + row + " after=" + range(ours) + "@" + rowOf(ours, target)
                + " scroll platform=" + scrollOf(platform).getScrollY() + " ours=" + scrollOf(ours).getScrollY());
        assertEquals(what + ": held, the platform's range", oHeld, held);
        assertEquals(what + ": held, the platform's row", oRow, row, 1.5f);
        assertEquals(what + ": after UP, the platform's row", oRowAfter, rowOf(ours, target), 1.5f);
        // After UP the intended range is kept (approved clarification: the intended word). The platform's own view keeps it too unless its focus reveal scrolled the text under the
        // finger during the press; then its UP extends the word drag to wherever the finger now is. That divergence is deliberate and is asserted only together with its cause.
        assertEquals(what + ": after UP, the intended range is kept", held, range(ours));
        if (!oAfter.equals(oHeld)) assertNotEquals(what + ": the platform's range changed at UP only because its own view scrolled under the finger", fingerY, oRow, 1.5f);
        else assertEquals(what + ": after UP, the platform's range", oAfter, range(ours));
        assertTrue(what + ": ordinary wrapping while selected", !shaped || UrlBreaks.isPlainDisplay(ours) || !UrlBreaks.isShaped(ours.getText()));
        assertEquals(text, ours.getText().toString());
    }

    @Test public void unfocusedFieldLongPressGestureEndsWhereThePlatformsOwnFieldEnds() {
        final int target = LONG.indexOf("needle") + 3;
        for (final boolean above : new boolean[]{false, true}) {
            final var f = scrolling(raw(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), LONG), 600, LONG, "needle", above);
            final var o = scrolling(raw(new EditText(ActualCleaningCycle7HostTest.ctx()), LONG), 600, LONG, "needle", above);
            platformEquivalentLongPress("field above=" + above, f, o, LONG, target, true);
        }
    }

    @Test public void unfocusedReadOnlyLongPressGestureEndsWhereThePlatformsOwnViewEnds() {
        final String deep = ActualCleaningCycle8GestureHostTest.DEEP;
        for (final boolean above : new boolean[]{false, true}) {
            for (final String[] c : new String[][]{{LONG, "needle"}, {deep, "zebra"}}) {
                final var v = scrolling(ActualCleaningCycle8GestureHostTest.unmeasured(c[0]), 600, c[0], c[1], above);
                final var o = scrolling(plainSelectable(c[0]), 600, c[0], c[1], above);
                platformEquivalentLongPress("read-only " + c[1] + " above=" + above, v, o, c[0], c[0].indexOf(c[1]) + 2, true);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ F4: mouse double and triple click
    private static Gesture click(TextView v, float[] at, boolean first) {
        final var g = new Gesture(v, at).mouse();
        if (first) g.alone(); else g.down();
        return g;
    }
    /** {range after the last press, range while dragging by dx, range after release} for {@code clicks} quick clicks at {@code at}, the last one held and dragged. */
    private static String[] multiClick(TextView v, float[] at, int clicks, float dx) {
        for (int i = 0; i < clicks - 1; i++) { click(v, at, i == 0).tap(); ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS); }
        final var g = click(v, at, false);
        final String pressed = range(v);
        g.move(dx / 2, 0).move(dx, 0);
        final String dragged = range(v);
        g.up(dx, 0);
        idle();
        return new String[]{pressed, dragged, range(v)};
    }

    @Test public void readOnlyMouseDoubleAndTripleClickSelectLikeTheOrdinaryViewOnOrdinaryWrapping() {
        final String text = LONG + "\nsecond paragraph for the triple click";
        final int target = text.indexOf("needle") + 3;
        for (final int clicks : new int[]{2, 3}) {
            for (final float dx : new float[]{0, 140}) {
                final var o = ActualCleaningCycle7SelectionHostTest.attached(plainSelectable(text));
                final String[] expected = multiClick(o, UrlBreaks.pointForOffset(o, target, 0.5f), clicks, dx);
                assertNotEquals(clicks + " clicks: the ordinary view selected at the press", o.getSelectionStart() + "", o.getSelectionEnd() + "");
                final var v = readOnly(text);
                final float[] point = touchOf(v, target);
                final int rowBefore = rowOf(v, target);
                final String[] got = multiClick(v, point, clicks, dx);
                System.out.println("F4 clicks=" + clicks + " dx=" + dx + " oracle=" + String.join("/", expected) + " ours=" + String.join("/", got));
                assertEquals(clicks + " clicks, dx " + dx + ": at the press", expected[0], got[0]);
                assertEquals(clicks + " clicks, dx " + dx + ": while dragging", expected[1], got[1]);
                assertEquals(clicks + " clicks, dx " + dx + ": after release", expected[2], got[2]);
                assertTrue("ordinary wrapping while selected", UrlBreaks.isPlainDisplay(v));
                if (dx == 0) assertEquals("the clicked word stays where it was", rowBefore, rowOf(v, target), 1.5f);
                assertEquals(text, v.getText().toString());
            }
        }
    }

    @Test public void unfocusedFieldMouseDoubleClickSelectsLikeThePlatformsOwn() {
        final int target = LONG.indexOf("needle") + 3;
        for (final float dx : new float[]{0, 140}) {
            final var e = ActualCleaningCycle7SelectionHostTest.attached(raw(new EditText(ActualCleaningCycle7HostTest.ctx()), LONG));
            final String[] expected = multiClick(e, UrlBreaks.pointForOffset(e, target, 0.5f), 2, dx);
            assertNotEquals("the platform's field selected at the press", e.getSelectionStart(), e.getSelectionEnd());
            final var f = ActualCleaningCycle7SelectionHostTest.attached(raw(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), LONG));
            final int[] edits = {0};
            final boolean[] quiet = {false};
            f.setQuietEdit(run -> { quiet[0] = true; try { run.run(); } finally { quiet[0] = false; } });
            f.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                public void onTextChanged(CharSequence s, int a, int b, int c) { if (!quiet[0]) edits[0]++; }
                public void afterTextChanged(android.text.Editable s) { }
            });
            assertTrue(UrlBreaks.isShaped(f.getText()));
            final String[] got = multiClick(f, touchOf(f, target), 2, dx);
            System.out.println("F4-FIELD dx=" + dx + " platform=" + String.join("/", expected) + " ours=" + String.join("/", got));
            assertEquals("dx " + dx + ": at the press", expected[0], got[0]);
            assertEquals("dx " + dx + ": while dragging", expected[1], got[1]);
            assertEquals("dx " + dx + ": after release", expected[2], got[2]);
            assertEquals("the owner heard no edit", 0, edits[0]);
            assertEquals(LONG, f.getText().toString());
        }
    }

    // ------------------------------------------------------------------------------------------------ F5: keyboard selection, directed
    private static void key(TextView t, int code) {
        ActualCleaningCycle7HostTest.selecting(t, (Spannable) t.getText(), true);
        final long now = SystemClock.uptimeMillis();
        t.onKeyDown(code, new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0));
        t.onKeyUp(code, new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, 0));
    }

    /** Home/End/Page with the platform's selecting state, a frame, then Shift+Right twice and Left once: the ordinary view's DIRECTED anchor and focus after every key. */
    @Test public void keyboardSelectionKeepsThePlatformsDirectedAnchorAndFocusThroughLaterExtension() {
        final int[] keys = {KeyEvent.KEYCODE_MOVE_END, KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_PAGE_UP};
        final int[] then = {KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_DOWN};
        final int at = LONG.indexOf("needle") + 2;
        for (final int k : keys) {
            final var o = ActualCleaningCycle7SelectionHostTest.attached(plainSelectable(LONG));
            final var v = readOnly(LONG);
            for (final TextView t : new TextView[]{o, v}) { t.requestFocus(); Selection.setSelection((Spannable) t.getText(), at); }
            idle();
            key(o, k); key(v, k);
            idle();
            assertNotEquals("the ordinary view selected a range with key " + k, o.getSelectionStart(), o.getSelectionEnd());
            assertTrue("ordinary wrapping from key " + k, UrlBreaks.isPlainDisplay(v));
            final var trace = new StringBuilder("F5 key=" + k + " oracle=" + range(o) + " ours=" + range(v));
            assertEquals("key " + k + ": the platform's directed anchor and focus", range(o), range(v));
            for (final int next : then) {
                key(o, next); key(v, next);
                idle();
                trace.append(" | ").append(next).append(": ").append(range(o)).append(" vs ").append(range(v));
                assertEquals("key " + k + " then " + next + ": directed", range(o), range(v));
            }
            System.out.println(trace);
            assertTrue("still ordinary wrapping while selected", UrlBreaks.isPlainDisplay(v));
        }
    }

    // ------------------------------------------------------------------------------------------------ restore: the viewport does not jump
    /**
     * Long press, then the selection ends: the design wrapping returns and the caret stays where it is on the screen (no jump). For a view that was already focused (no reveal of the
     * platform's own between) the word is then back where it was before the selection, and the container's scroll is back too: the restored frame is the inactive frame.
     */
    @Test public void restoringTheDesignWrappingKeepsTheCaretWhereItIsAndReturnsToTheInactiveFrame() {
        final String text = ActualCleaningCycle8GestureHostTest.DEEP;
        final int target = text.indexOf("zebra") + 2;
        for (final boolean focusedFirst : new boolean[]{true, false}) {
            final var v = scrolling(ActualCleaningCycle8GestureHostTest.unmeasured(text), 600, text, "zebra");
            if (focusedFirst) { v.requestFocus(); idle(); }
            final int[] alive = modes(v);
            final int scrollInactive = scrollOf(v).getScrollY();
            final int rowInactive = rowOf(v, target);
            new Gesture(v, touchOf(v, target)).alone().hold().up(0, 0);
            settleModes(alive, 1);
            assertEquals("zebra", selected(v));
            assertTrue(UrlBreaks.isPlainDisplay(v));
            assertEquals("the platform started the action mode", 1, alive[0]);
            final int end = v.getSelectionEnd();
            Selection.setSelection((Spannable) v.getText(), end);
            settleModes(alive, 0);
            final int caretRowSelected = rowOf(v, end);
            ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals("no action mode is left", 0, alive[0]);
            assertFalse("the design wrapping is back", UrlBreaks.isPlainDisplay(v));
            System.out.println("RESTORE focusedFirst=" + focusedFirst + " scroll inactive=" + scrollInactive + " restored=" + scrollOf(v).getScrollY() + " caretRow selected=" + caretRowSelected
                    + " restored=" + rowOf(v, end) + " wordRow inactive=" + rowInactive + " restored=" + rowOf(v, target));
            assertEquals("the caret does not jump when the design wrapping returns", caretRowSelected, rowOf(v, end), 1.5f);
            if (focusedFirst) {
                assertEquals("the word is back where it was before the selection", rowInactive, rowOf(v, target), 1.5f);
                assertEquals("the container's scroll is back", scrollInactive, scrollOf(v).getScrollY(), 1.5f);
            }
        }
    }

    /**
     * The Zorro field in a scrolling window: a tap that focuses it (the swap to the plain string) leaves the tapped character on its row and puts the caret on it; when the focus
     * leaves, the design wrapping returns with the caret's character still on its row (no jump either way). The owner hears no edit.
     */
    @Test public void focusingTapAndUnfocusKeepTheFieldsCharacterWhereItIs() {
        final int target = LONG.indexOf("needle") + 3;
        final var f = scrolling(raw(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), LONG), 600, LONG, "needle", false);
        final int[] edits = {0};
        final boolean[] quiet = {false};
        f.setQuietEdit(run -> { quiet[0] = true; try { run.run(); } finally { quiet[0] = false; } });
        f.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (!quiet[0]) edits[0]++; }
            public void afterTextChanged(android.text.Editable s) { }
        });
        final var point = touchOf(f, target);
        final int fingerY = screenY(f, point[1]);
        final float fraction = UrlBreaks.fractionOf(f, target, point[0], point[1]);
        final var o = scrolling(raw(new EditText(ActualCleaningCycle7HostTest.ctx()), LONG), 600, LONG, "needle", false);
        new Gesture(o, UrlBreaks.pointForOffset(o, target, fraction)).alone().tap();
        idle();
        assertTrue("the platform's field is focused by the tap", o.isFocused());
        final int platformRow = rowOf(o, target);
        new Gesture(f, point).alone().tap();
        idle();
        assertTrue("focused by the tap", f.isFocused());
        assertFalse("the plain string while focused", UrlBreaks.isShaped(f.getText()));
        assertEquals("the caret is on the tapped character", target, f.getSelectionStart());
        System.out.println("FIELD-TAP fingerRow=" + fingerY + " platformRow=" + platformRow + " platformCaret=" + o.getSelectionStart() + " charRow=" + rowOf(f, target) + " scroll platform=" + scrollOf(o).getScrollY() + " ours=" + scrollOf(f).getScrollY());
        assertEquals("the tapped character ends where the platform's field puts it (its own focus reveal included)", platformRow, rowOf(f, target), 1.5f);
        final int caretRow = rowOf(f, f.getSelectionEnd());
        final var other = new android.view.View(f.getContext());
        other.setFocusable(true);
        other.setFocusableInTouchMode(true);
        other.setRevealOnFocusHint(false);      // the focus goes elsewhere without the scroll view revealing that view: only the field's own change is measured
        ((android.view.ViewGroup) f.getParent()).addView(other, new android.widget.LinearLayout.LayoutParams(W, 10));
        other.requestFocus();
        idle();
        assertTrue("unfocused: the design wrapping again", UrlBreaks.isShaped(f.getText()));
        System.out.println("FIELD-UNFOCUS caretRow focused=" + caretRow + " design=" + rowOf(f, target) + " scroll=" + scrollOf(f).getScrollY());
        assertEquals("the caret's character stays on its row when the design wrapping returns", caretRow, rowOf(f, target), 1.5f);
        assertEquals("the owner heard no edit", 0, edits[0]);
        assertEquals(LONG, f.getText().toString());
    }

    /** Long press, UP, then a quick tap on the same word (within the double-tap timeout of the UP): the ordinary view's result, for the read-only view and the unfocused field. */
    @Test public void aQuickTapAfterALongPressDoesWhatTheOrdinaryViewDoes() {
        final int target = LONG.indexOf("needle") + 3;
        for (final boolean field : new boolean[]{false, true}) {
            final TextView o = field ? ActualCleaningCycle7SelectionHostTest.attached(raw(new EditText(ActualCleaningCycle7HostTest.ctx()), LONG))
                    : ActualCleaningCycle7SelectionHostTest.attached(plainSelectable(LONG));
            final TextView v = field ? ActualCleaningCycle7SelectionHostTest.attached(raw(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), LONG)) : readOnly(LONG);
            final String[] results = new String[2];
            for (int k = 0; k < 2; k++) {
                final TextView t = k == 0 ? o : v;
                final float[] at = k == 0 ? UrlBreaks.pointForOffset(o, target, 0.5f) : touchOf(v, target);
                new Gesture(t, at).alone().hold().up(0, 0);
                final String held = range(t);
                ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
                new Gesture(t, at).down().tap();
                idle();
                results[k] = held + " then " + range(t);
            }
            System.out.println("QUICKTAP field=" + field + " ordinary=" + results[0] + " ours=" + results[1]);
            assertEquals("field=" + field + ": the ordinary view's result", results[0], results[1]);
        }
    }

    /** With the real touch-screen source the platform starts the action mode; the design wrapping returns only after it AND the range have ended. */
    @Test public void theDesignWrappingWaitsForTheActionModeAndTheRange() {
        final var v = readOnly(LONG);
        final int[] alive = modes(v);
        final int target = LONG.indexOf("needle") + 3;
        new Gesture(v, touchOf(v, target)).alone().hold().up(0, 0);
        settleModes(alive, 1);
        assertEquals("the platform started the selection action mode", 1, alive[0]);
        assertEquals("needle", selected(v));
        ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertTrue("held while the range and the action mode live", UrlBreaks.isPlainDisplay(v));
        Selection.setSelection((Spannable) v.getText(), v.getSelectionEnd());
        settleModes(alive, 0);
        ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        System.out.println("MODE after collapse alive=" + alive[0] + " plain=" + UrlBreaks.isPlainDisplay(v));
        if (alive[0] == 0) assertFalse("both ended: the design wrapping is back", UrlBreaks.isPlainDisplay(v));
        else assertTrue("the action mode still lives: the ordinary wrapping stays", UrlBreaks.isPlainDisplay(v));
    }
}
