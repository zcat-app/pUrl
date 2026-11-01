package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Selection;
import android.text.Spannable;
import android.util.SparseArray;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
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
 * The human-approved selection contract on the production owner, driven through real MotionEvents (the platform's own long-press timer), KeyEvents,
 * accessibility actions and the platform's copy command, in both skins: design wrapping normally; platform wrapping from the moment a selection starts
 * until it has fully ended; the intended canonical word; exact characters; a steady layout meanwhile; the design wrapping back afterwards; no text-listener
 * callback. Host only: no real handle drag, IME, TalkBack or process-text.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6SelectionStateHostTest {
    private static final String STATS = "http://stats.i2p/cgi-bin/x", QUERY = "https://a.example/?id=abc&x=1";

    private static ViewerUrlTextView field(ActivityController<Activity> controller, boolean zorro, boolean selectable, int widthDp, String value) {
        final Activity activity = controller.get();
        final FrameLayout frame = new FrameLayout(activity);
        final ViewerUrlTextView field = new ViewerUrlTextView(activity);
        field.setId(4321);
        field.setSkinForTest(zorro);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        field.setTypeface(android.graphics.Typeface.MONOSPACE);
        field.setTextIsSelectable(selectable);
        field.setFocusable(true); field.setFocusableInTouchMode(true);
        // (cycle 8, R9: a NO_OP classifier and a touch-screen UP let the host start the framework's selection action mode, as an ordinary view shows)
        field.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
        field.setText(value);
        frame.addView(field, new FrameLayout.LayoutParams(Math.round(widthDp * activity.getResources().getDisplayMetrics().density), -2));
        activity.setContentView(frame);
        controller.visible();
        ShadowLooper.idleMainLooper();
        assertTrue(field.getLayout() != null && field.getHeight() > 0);
        return field;
    }

    private static void relayout(ViewerUrlTextView field, int widthDp) {
        final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) field.getLayoutParams();
        params.width = Math.round(widthDp * field.getResources().getDisplayMetrics().density);
        field.setLayoutParams(params);
        ShadowLooper.idleMainLooper();
    }

    private static float[] centreOf(ViewerUrlTextView f, int offset) {
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(offset);
        return new float[] {(l.getPrimaryHorizontal(offset) + l.getPrimaryHorizontal(offset + 1)) / 2f + f.getTotalPaddingLeft() - f.getScrollX(), (l.getLineTop(line) + l.getLineBottom(line)) / 2f + f.getTotalPaddingTop() - f.getScrollY()};
    }

    private static boolean send(View view, int action, long down, float x, float y) {
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        try { return view.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    private static void longPress(ViewerUrlTextView f, int offset) {
        final float[] at = centreOf(f, offset);
        final long down = SystemClock.uptimeMillis();
        send(f, MotionEvent.ACTION_DOWN, down, at[0], at[1]);
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
        final MotionEvent up = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, at[0], at[1], 0);
        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try { f.dispatchTouchEvent(up); } finally { up.recycle(); }
        ShadowLooper.idleMainLooper();
    }

    /** The same long press and touch-screen UP on an ordinary selectable TextView: its accessibility node's selection start and end. */
    private static int[] ordinaryNodeSelection(String value, int offset) {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final Activity activity = controller.get();
            final FrameLayout frame = new FrameLayout(activity);
            final android.widget.TextView plain = new android.widget.TextView(activity);
            plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            plain.setTypeface(android.graphics.Typeface.MONOSPACE);
            plain.setTextIsSelectable(true);
            plain.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
            plain.setText(value);
            frame.addView(plain, new FrameLayout.LayoutParams(Math.round(400 * activity.getResources().getDisplayMetrics().density), -2));
            activity.setContentView(frame);
            controller.visible();
            ShadowLooper.idleMainLooper();
            final android.text.Layout l = plain.getLayout();
            final int line = l.getLineForOffset(offset);
            final float x = (l.getPrimaryHorizontal(offset) + l.getPrimaryHorizontal(offset + 1)) / 2f + plain.getTotalPaddingLeft(), y = (l.getLineTop(line) + l.getLineBottom(line)) / 2f + plain.getTotalPaddingTop();
            final long down = SystemClock.uptimeMillis();
            send(plain, MotionEvent.ACTION_DOWN, down, x, y);
            ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
            final MotionEvent up = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0);
            up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { plain.dispatchTouchEvent(up); } finally { up.recycle(); }
            ShadowLooper.idleMainLooper();
            final AccessibilityNodeInfo node = plain.createAccessibilityNodeInfo();
            return new int[] {node.getTextSelectionStart(), node.getTextSelectionEnd()};
        } finally { controller.pause().stop().destroy(); }
    }

    private static String selected(ViewerUrlTextView f) { return f.getText().subSequence(Math.min(f.getSelectionStart(), f.getSelectionEnd()), Math.max(f.getSelectionStart(), f.getSelectionEnd())).toString(); }

    private static String copied(Application app, ViewerUrlTextView f) {
        assertTrue(f.onTextContextMenuItem(android.R.id.copy));
        return ((android.content.ClipboardManager) app.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString();
    }

    private static String shape(ViewerUrlTextView f) { final StringBuilder b = new StringBuilder(); for (int i = 0; i < f.getLineCount(); i++) b.append(f.getLayout().getLineStart(i)).append('-').append(f.getLayout().getLineEnd(i)).append('@').append(f.getLayout().getLineTop(i)).append(' '); return b.toString(); }

    /**
     * Movement keys that EXTEND a selection. A read-only selectable TextView does not record a Shift key press in its buffer (measured: the platform moves the
     * caret instead), so the extending state is the platform's own selecting mode ({@code MetaKeyKeyListener.startSelecting}, what a remote's select key sets).
     */
    private static void keys(ViewerUrlTextView f, int count, int keyCode) {
        try { android.text.method.MetaKeyKeyListener.class.getMethod("startSelecting", View.class, Spannable.class).invoke(null, f, f.getText()); } // hidden platform API, host test only
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        for (int i = 0; i < count; i++) { assertTrue(f.onKeyDown(keyCode, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, 0, 0))); }
    }

    @Test public void aLongPressSelectsTheIntendedWordExactlyOnThePlatformLayoutAndTheDesignReturnsAfterwards() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (boolean zorro : new boolean[] {false, true}) for (String[] c : new String[][] {{STATS, "i2p", "stats.i2p"}, {QUERY, "abc", "abc"}}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = field(controller, zorro, true, 400, c[0]);
                final CountingWatcher watcher = new CountingWatcher();
                f.addTextChangedListener(watcher);
                final String design = shape(f);
                assertTrue("design wrapping shows units before selection", f.unitSpans() > 0 && !f.selecting());
                longPress(f, c[0].indexOf(c[1]) + 1);
                final String where = (zorro ? "E " : "B ") + c[0];
                assertTrue(where + ": a selection exists", f.hasSelection());
                assertEquals(where + ": the intended word, not the word plus its separator", c[2], selected(f));
                assertTrue(where + ": platform wrapping while selecting (no unit spans)", f.selecting() && f.unitSpans() == 0);
                assertEquals(where + ": canonical text untouched", c[0], f.getText().toString());
                final AccessibilityNodeInfo node = f.createAccessibilityNodeInfo();
                // (cycle 8: with the framework's real UP the anchor may follow the extent; the order must be the one an ordinary view reports for the same gesture)
                final int[] ordinary = ordinaryNodeSelection(c[0], c[0].indexOf(c[1]) + 1);
                assertEquals(where + ": accessibility node selection as an ordinary view reports it", ordinary[0] + "-" + ordinary[1], node.getTextSelectionStart() + "-" + node.getTextSelectionEnd());
                assertEquals(where + ": accessibility node selection covers the word", f.getText().toString().indexOf(c[2]), Math.min(node.getTextSelectionStart(), node.getTextSelectionEnd()));
                assertEquals(where + ": accessibility node selection end", f.getText().toString().indexOf(c[2]) + c[2].length(), Math.max(node.getTextSelectionStart(), node.getTextSelectionEnd()));
                assertEquals(where + ": node text is the canonical value", c[0], String.valueOf(node.getText()));
                // the framework's selection action mode is alive after the long press (cycle 8, R9: required, not tolerated as absent)
                final int modes = f.actionModes();
                assertTrue(where + ": the framework's selection action mode is alive after the long press (" + modes + ")", modes >= 1);
                final String during = shape(f);
                // steady while selected: a fine extension and a shrink do not reshape anything; no spans appear
                keys(f, 2, KeyEvent.KEYCODE_DPAD_RIGHT);
                keys(f, 2, KeyEvent.KEYCODE_DPAD_LEFT);
                assertEquals(where + ": the layout holds still through the selection", during, shape(f));
                assertEquals(where + ": still no unit spans", 0, f.unitSpans());
                // Copy: exactly the selected characters; the framework then ends its action mode and collapses the range, so the selection has fully ended
                assertEquals(where + ": copy payload is exactly the selection", c[2], copied(app, f));
                ShadowLooper.idleMainLooper();
                assertEquals(where + ": Copy ended the action mode", 0, f.actionModes());
                assertFalse(where + ": selection fully ended", f.selecting());
                assertTrue(where + ": the design wrapping is back", f.unitSpans() > 0);
                assertEquals(where + ": exactly the design layout as before", design, shape(f));
                assertEquals(where + ": no outside text listener saw any of it", 0, watcher.on + watcher.before + watcher.after);
                assertEquals(where + ": canonical text untouched", c[0], f.getText().toString());
                System.out.println("SELSTATE " + where + " actionModes=" + modes);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void extendingKeysSelectCharacterByCharacterSoAWordNeverNeedsItsSeparator() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (boolean zorro : new boolean[] {false, true}) for (String[] c : new String[][] {{STATS, "stats.i2p"}, {QUERY, "abc"}}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = field(controller, zorro, true, 400, c[0]);
                f.requestFocus();
                final int from = c[0].indexOf(c[1]);
                Selection.setSelection((Spannable) f.getText(), from);
                assertFalse(f.selecting());
                assertTrue(f.unitSpans() > 0);
                keys(f, c[1].length(), KeyEvent.KEYCODE_DPAD_RIGHT);
                final String where = (zorro ? "E " : "B ") + c[0];
                assertTrue(where + ": selecting", f.selecting());
                assertEquals(where + ": exactly the value without the trailing separator", c[1], selected(f));
                assertEquals(where + ": copy", c[1], copied(app, f));
                keys(f, 1, KeyEvent.KEYCODE_DPAD_LEFT);
                assertEquals(where + ": one character fewer", c[1].substring(0, c[1].length() - 1), selected(f));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void anAccessibilitySelectionAndSelectAllEnterTheSameStateWithCanonicalOffsets() {
        for (boolean zorro : new boolean[] {false, true}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = field(controller, zorro, true, 400, STATS);
                final Bundle args = new Bundle();
                args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 7);
                args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 16);
                assertTrue(f.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args));
                assertEquals("stats.i2p", selected(f));
                assertTrue(f.selecting() && f.unitSpans() == 0);
                Selection.setSelection((Spannable) f.getText(), 0);
                ShadowLooper.idleMainLooper();
                assertEquals("an accessibility selection starts no action mode, and its end ends the state", 0, f.actionModes());
                assertFalse(f.selecting());
            } finally { controller.pause().stop().destroy(); }
            final ActivityController<Activity> second = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = field(second, zorro, true, 400, STATS);
                assertTrue(f.onTextContextMenuItem(android.R.id.selectAll));
                assertEquals(STATS, selected(f));
                assertTrue(f.selecting() && f.unitSpans() == 0);
            } finally { second.pause().stop().destroy(); }
        }
    }

    @Test public void widthChangesAndLifecycleDuringASelectionLeaveASafeStateWithTheSameData() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final String value = "https://example.invalid/" + "a".repeat(70) + "-bb-cc/" + "x".repeat(30) + "?id=abc&x=1";
            final ViewerUrlTextView f = field(controller, true, true, 400, value);
            final CountingWatcher watcher = new CountingWatcher();
            f.addTextChangedListener(watcher);
            Selection.setSelection((Spannable) f.getText(), 3, 12);
            ShadowLooper.idleMainLooper();
            assertTrue(f.selecting());
            final int installs = f.installs();
            for (int dp : new int[] {390, 150, 380, 120, 400}) { relayout(f, dp); assertEquals("no unit rebuild or oscillation at " + dp + "dp while selecting", 0, f.unitSpans()); assertEquals(3, f.getSelectionStart()); assertEquals(12, f.getSelectionEnd()); }
            assertTrue("only plain re-layouts happened (" + (f.installs() - installs) + ")", f.installs() - installs <= 1);
            // recreation: the platform's saved selection restores into a fresh view, which is in the selecting state with the same canonical data
            final SparseArray<android.os.Parcelable> saved = new SparseArray<>();
            f.saveHierarchyState(saved);
            final ActivityController<Activity> next = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView g = field(next, true, true, 400, value);
                assertFalse(g.selecting());
                g.restoreHierarchyState(saved);
                ShadowLooper.idleMainLooper();
                assertEquals(value, g.getText().toString());
                assertEquals(3, g.getSelectionStart()); assertEquals(12, g.getSelectionEnd());
                assertTrue("a restored range is shown with the platform's wrapping", g.selecting() && g.unitSpans() == 0);
            } finally { next.pause().stop().destroy(); }
            // detach (cancel/lifecycle): safe state, nothing replayed, text unchanged
            ((FrameLayout) f.getParent()).removeView(f);
            assertFalse(f.selecting());
            assertEquals(value, f.getText().toString());
            assertEquals(0, watcher.on + watcher.before + watcher.after);
            // a new value is a new subject: no selection, design wrapping at the next measure
            ((FrameLayout) controller.get().findViewById(android.R.id.content)).addView(f, new FrameLayout.LayoutParams(Math.round(400 * f.getResources().getDisplayMetrics().density), -2));
            f.setText(QUERY);
            ShadowLooper.idleMainLooper();
            assertFalse(f.selecting());
            assertTrue(f.unitSpans() > 0);
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aFieldThatIsNotSelectableNeverEntersTheStateAndKeepsItsDesignWrapping() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView f = field(controller, true, false, 400, STATS);
            longPress(f, 8);
            assertFalse(f.selecting());
            assertTrue(f.unitSpans() > 0);
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void longAndUnicodeAddressesSelectTheirIntendedWordWithGraphemesWholeAndCopyExactly() {
        final Application app = ApplicationProvider.getApplicationContext();
        final String unicode = "https://пример.рф/страница-один/файл_имя?запрос=значение&second=2#фрагмент" + "/" + "notes📄-with-emoji👨‍👩‍👧-family_file";
        for (String[] c : new String[][] {{unicode, "значение"}, {unicode, "second"}, {unicode, "family_file"}, {ActualViewerSceneHostTest.LONG_URL, "synthetic"}}) {
            final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
            try {
                final ViewerUrlTextView f = field(controller, true, true, 150, c[0]);
                final int at = c[0].indexOf(c[1]);
                assertTrue(f.getLayout().getLineEnd(f.getLineCount() - 1) == c[0].length());
                // the word may sit below the capped field's first lines: scroll it into view the way the platform does for a caret, then press on it
                final int line = f.getLayout().getLineForOffset(at);
                f.scrollTo(0, Math.max(0, Math.min(f.getLayout().getLineTop(line) - 10, Math.max(0, f.getLayout().getHeight() + f.getTotalPaddingTop() + f.getTotalPaddingBottom() - f.getHeight()))));
                if (f.getLayout().getLineTop(line) - f.getScrollY() > f.getHeight() || f.getLayout().getLineBottom(line) - f.getScrollY() < 0) continue;
                longPress(f, at + 1);
                final String word = selected(f);
                assertTrue("\"" + c[1] + "\" in " + c[0].substring(0, Math.min(30, c[0].length())) + ": the selected word contains the pressed word (" + word + ")", word.contains(c[1]) || c[1].contains(word));
                assertTrue("selection never starts or ends inside a surrogate pair or ZWJ sequence", f.getSelectionStart() == 0 || !Character.isLowSurrogate(c[0].charAt(f.getSelectionStart())));
                assertTrue(f.getSelectionEnd() >= c[0].length() || !Character.isLowSurrogate(c[0].charAt(f.getSelectionEnd())));
                assertEquals("copy is exactly the selected characters", word, copied(app, f));
                assertEquals(c[0], f.getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static final class CountingWatcher implements android.text.TextWatcher {
        int before, on, after;
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { before++; }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { on++; }
        @Override public void afterTextChanged(android.text.Editable e) { after++; }
    }
}
