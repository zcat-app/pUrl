package crypto.crab.app.purl.ui;

import android.app.Application;
import android.os.SystemClock;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

/**
 * Cycle 8: whole touch GESTURES (not component setSelection) on the production views, with a platform oracle. A gesture is DOWN, the long-press wait, MOVEs (jitter, deliberate
 * extension), then UP or CANCEL, as the platform delivers them. The oracle is an ordinary attached TextView / EditText with a selection action-mode callback (without one the host
 * platform selects nothing, which made earlier "equal to the plain view" checks vacuous): every expected range is asserted non-empty. Host evidence only: no device handles, IME,
 * TalkBack, mouse or toolbar.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle8GestureHostTest {
    private static final int W = 420;
    static final String PAD = "https://example.com/segment_name.part-two/page?x=1&";
    /** A deep word whose line moves when the wrapping changes. */
    static final String LONG = ("lorem ipsum https://example.org/a/b/c?d=e&f=g " + "word-").repeat(60) + "needle " + "tail ".repeat(60);

    /** The same, with a deep word at the very end, where the two wrappings differ most. */
    static final String DEEP = (PAD + "abc&def=ghi ").repeat(40) + "zebra tail";

    // ------------------------------------------------------------------------------------------------ harness
    /**
     * One touch gesture delivered straight to {@code view} (a parent is not part of the platform behaviour under test). The finger is fixed on the SCREEN: when something scrolls the
     * view's ancestors during the gesture (the platform reveals a selection, the view re-aims itself) the local coordinates of the next events change, as a parent's dispatch makes them.
     */
    static final class Gesture {
        final TextView view;
        final float x0, y0;
        final int[] origin = new int[2];
        long downTime;
        boolean mouse;
        Gesture mouse() { mouse = true; return this; }
        Gesture(TextView view, float[] at) { this.view = view; x0 = at[0]; y0 = at[1]; view.getLocationOnScreen(origin); }
        private void send(int action, float dx, float dy) {
            final long now = SystemClock.uptimeMillis();
            final int[] here = new int[2];
            view.getLocationOnScreen(here);
            final float x = x0 + dx + origin[0] - here[0], y = y0 + dy + origin[1] - here[1];
            final MotionEvent event;
            if (!mouse) {
                event = MotionEvent.obtain(downTime == 0 ? now : downTime, now, action, x, y, 0);
                // cycle 9: a finger's DOWN/UP/CANCEL come from the touch screen (the plain obtain() says only "a pointer", for which the platform never starts the selection action mode).
                // MOVEs stay plain pointer events: from a touch screen they show the platform's magnifier, which needs a real window surface the host does not have (host limit).
                if (action != MotionEvent.ACTION_MOVE) event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            } else {
                final var properties = new MotionEvent.PointerProperties();
                properties.id = 0;
                properties.toolType = MotionEvent.TOOL_TYPE_MOUSE;
                final var coordinates = new MotionEvent.PointerCoords();
                coordinates.x = x; coordinates.y = y; coordinates.pressure = 1f; coordinates.size = 1f;
                final int buttons = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ? 0 : MotionEvent.BUTTON_PRIMARY;
                event = MotionEvent.obtain(downTime == 0 ? now : downTime, now, action, 1, new MotionEvent.PointerProperties[]{properties}, new MotionEvent.PointerCoords[]{coordinates}, 0, buttons, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0);
            }
            view.dispatchTouchEvent(event);
            event.recycle();
        }
        /** A gesture on its own: the previous touch is long over (a fresh view must not see a multi-tap). */
        Gesture alone() { ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3)); return down(); }
        Gesture down() { downTime = SystemClock.uptimeMillis(); send(MotionEvent.ACTION_DOWN, 0, 0); return this; }
        Gesture hold() { ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 200, java.util.concurrent.TimeUnit.MILLISECONDS); return this; }
        Gesture move(float dx, float dy) { ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); send(MotionEvent.ACTION_MOVE, dx, dy); return this; }
        Gesture up(float dx, float dy) { ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); send(MotionEvent.ACTION_UP, dx, dy); ShadowLooper.idleMainLooper(); return this; }
        Gesture cancel() { ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); send(MotionEvent.ACTION_CANCEL, 0, 0); ShadowLooper.idleMainLooper(); return this; }
        Gesture tap() { ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); up(0, 0); return this; }
    }

    /**
     * Where a finger touches character {@code i} of {@code v}: the middle of the run of x positions on its line that the VIEW's own offset query maps to {@code i}. (The layout reports
     * only the left edge of a display unit for the characters inside it, so its caret positions are not where a finger lands.)
     */
    static float[] touchOf(TextView v, int i) {
        final float y = ActualCleaningCycle7HostTest.pointOf(v, i)[1];
        int first = -1, last = -1;
        for (int x = 0; x < v.getWidth(); x++) if (v.getOffsetForPosition(x, y) == i) { if (first < 0) first = x; last = x; }
        assertTrue("character " + i + " can be touched", first >= 0);
        return new float[]{(first + last) / 2f, y};
    }

    static void idle() { ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); }
    static String selected(TextView v) { return v.getSelectionStart() < 0 || v.getSelectionEnd() <= v.getSelectionStart() ? "" : v.getText().toString().substring(v.getSelectionStart(), v.getSelectionEnd()); }
    static int units(TextView v) { return ActualCleaningCycle7SelectionHostTest.units(v); }

    /** A plain TextView in a real window whose selection action mode exists (so that the platform actually selects). */
    static TextView oracle(String text) {
        final var v = new TextView(ActualCleaningCycle7HostTest.ctx());
        ActualCleaningCycle7HostTest.style(v, W);
        v.setTextIsSelectable(true);
        v.setText(text);
        v.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) { return true; }
            @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }
            @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) { return false; }
            @Override public void onDestroyActionMode(ActionMode mode) { }
        });
        return ActualCleaningCycle7SelectionHostTest.attached(v);
    }

    /** Attached BEFORE its first layout, as an inflated view is (cycle 9: a TextView laid out outside a window keeps its selection controller disabled until something rebuilds its layout). */
    static UrlTextView readOnly(String text) { return ActualCleaningCycle7SelectionHostTest.attached(unmeasured(text)); }
    static UrlTextView unmeasured(String text) {
        final var v = new UrlTextView(ActualCleaningCycle7HostTest.ctx());
        ActualCleaningCycle7HostTest.style(v, W);
        v.setTextIsSelectable(true);
        v.setExtendedBreaks(true);
        v.setText(text);
        return v;
    }

    /** The offset of the first character of {@code word} and the design-layout point of its middle character. */
    private record Aim(int at, int target, float[] point, float fraction) { }
    private static Aim aim(TextView v, String text, String word) {
        final int at = text.indexOf(word);
        assertTrue(word, at >= 0);
        final int target = at + word.length() / 2;
        final float[] point = touchOf(v, target);
        final float fraction = UrlBreaks.fractionOf(v, target, point[0], point[1]);
        assertTrue("the finger is inside the character: " + fraction, fraction > 0.3f && fraction < 0.7f);
        return new Aim(at, target, point, fraction);
    }

    /** The oracle's gesture: the same fingers, but on the ordinary layout where the same character is. Returns {range while the finger is down, range after UP/CANCEL}. */
    private static String[] oracleRange(String text, int target, float fraction, float dx, float dy, boolean cancel) {
        final var o = oracle(text);
        final var g = new Gesture(o, UrlBreaks.pointForOffset(o, target, fraction)).alone().hold();
        g.move(dx / 2, dy / 2).move(dx, dy);
        final String during = o.getSelectionStart() + "-" + o.getSelectionEnd();
        if (cancel) g.cancel(); else g.up(dx, dy);
        return new String[]{during, o.getSelectionStart() + "-" + o.getSelectionEnd()};
    }

    // ------------------------------------------------------------------------------------------------ NEW-1: the rest of a long-press gesture
    /** Long press on the deep word, then jitter of one and then two pixels, then UP: the selection is the intended word and does not move. */
    @Test public void readOnlyLongPressThenJitterKeepsTheIntendedWord() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        final var g = new Gesture(v, aim.point).alone().hold();
        assertEquals("the long press selects the intended word", "needle", selected(v));
        final float[] after = ActualCleaningCycle7HostTest.pointOf(v, aim.target);
        final double reflow = Math.hypot(after[0] - aim.point[0], after[1] - aim.point[1]);
        assertTrue("the case is meaningful only if the reflow moved the word by more than the touch slop (moved " + reflow + ")", reflow > ViewConfiguration.get(v.getContext()).getScaledTouchSlop());
        g.move(1, 0); assertEquals("1px jitter right", "needle", selected(v));
        g.move(0, 1); assertEquals("1px jitter down", "needle", selected(v));
        g.move(-2, -1); assertEquals("2px jitter", "needle", selected(v));
        g.up(-2, -1);
        assertEquals("after UP", "needle", selected(v));
        assertTrue("ordinary wrapping while selected", UrlBreaks.isPlainDisplay(v));
    }

    /** A deliberate extension is the platform's own extension of the same gesture on the ordinary layout (the oracle), and UP keeps it. */
    @Test public void readOnlyLongPressThenDeliberateExtensionEqualsTheOrdinaryViewsOwn() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        final String holdOnly = oracleRange(LONG, aim.target, aim.fraction, 0, 0, false)[1];
        assertEquals("the ordinary view selects the same word by a plain long press", aim.at + "-" + (aim.at + "needle".length()), holdOnly);
        for (final float[] d : new float[][]{{140, 0}, {-120, 0}, {60, 0}}) {
            final String[] expected = oracleRange(LONG, aim.target, aim.fraction, d[0], d[1], false);
            assertNotEquals("the oracle really extended (not vacuous) for " + d[0], holdOnly, expected[0]);
            final var fresh = readOnly(LONG);
            final var g = new Gesture(fresh, aim.point).alone().hold();
            assertEquals("needle", selected(fresh));
            g.move(d[0] / 2, d[1] / 2).move(d[0], d[1]);
            assertEquals("extension by " + d[0] + "," + d[1] + " while the finger is down", expected[0], fresh.getSelectionStart() + "-" + fresh.getSelectionEnd());
            g.up(d[0], d[1]);
            assertEquals("and after UP", expected[1], fresh.getSelectionStart() + "-" + fresh.getSelectionEnd());
            assertFalse("non-empty", selected(fresh).isEmpty());
        }
    }

    /** CANCEL after the long press (the parent took the gesture): the selection and its ordinary wrapping stay, nothing throws. */
    @Test public void readOnlyLongPressThenCancelKeepsTheSelection() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        final var g = new Gesture(v, aim.point).alone().hold();
        g.move(1, 1).cancel();
        idle();
        assertEquals("needle", selected(v));
        assertTrue(UrlBreaks.isPlainDisplay(v));
        assertEquals(LONG, v.getText().toString());
    }

    /** After the whole gesture the design wrapping returns only once the selection is gone. */
    @Test public void readOnlyLongPressGestureRestoresAfterTheSelectionEnds() {
        final var v = readOnly(LONG);
        final var design = ActualCleaningCycle7SelectionHostTest.lineEnds(v);
        final var aim = aim(v, LONG, "needle");
        new Gesture(v, aim.point).alone().hold().move(1, 0).up(1, 0);
        idle();
        assertEquals("needle", selected(v));
        assertTrue(UrlBreaks.isPlainDisplay(v));
        Selection.setSelection((Spannable) v.getText(), 0);
        idle();
        assertFalse(UrlBreaks.isPlainDisplay(v));
        ActualCleaningCycle7HostTest.measure(v, W);
        assertArrayEquals(design, ActualCleaningCycle7SelectionHostTest.lineEnds(v));
    }

    // ------------------------------------------------------------------------------------------------ NEW-2: double tap
    /** DOWN, UP, DOWN, UP on {@code word} (the second DOWN within the double-tap timeout). */
    private static void doubleTap(TextView v, float[] point) {
        new Gesture(v, point).alone().tap();
        ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
        new Gesture(v, point).down().tap();
        idle();
    }

    /** Oracle control: the platform's own double tap on an ordinary view in this host selects the word (otherwise no double-tap result below could be judged). */
    @Test public void oracleDoubleTapSelectsTheWordOnTheHost() {
        final String text = PAD + "abc&def=ghi " + PAD;
        final var o = oracle(text);
        final int target = text.indexOf("abc") + 1;
        doubleTap(o, touchOf(o, target));
        assertEquals("abc", selected(o));
    }

    /** Control: a short text whose word hardly moves when the wrapping changes — the platform's double tap is detected and selects the word. */
    @Test public void readOnlyDoubleTapControlOnAShortTextSelectsTheWord() {
        final String text = PAD + "abc&def=ghi " + PAD;
        final var v = readOnly(text);
        final var aim = aim(v, text, "abc");
        doubleTap(v, aim.point);
        assertEquals("abc", selected(v));
    }

    /** The deep word, whose line moves a long way when the wrapping changes: a double tap still selects exactly it. */
    @Test public void readOnlyDoubleTapOnTheDeepWordSelectsIt() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        doubleTap(v, aim.point);
        assertEquals("a double tap selects the intended word", "needle", selected(v));
        assertTrue(UrlBreaks.isPlainDisplay(v));
    }

    /** Tap, then a second DOWN that the parent turns into CANCEL (scrolling): the double tap already selected the word at that DOWN, so the selection and its ordinary wrapping stay (not interrupted). */
    @Test public void readOnlyDoubleTapWhoseSecondTapIsCancelledKeepsTheSelectionItMade() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        new Gesture(v, aim.point).alone().tap();
        ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
        new Gesture(v, aim.point).down().cancel();
        idle();
        assertEquals("needle", selected(v));
        assertTrue(UrlBreaks.isPlainDisplay(v));
    }

    /** The same on a later UP: a second tap that ends without a selection. */
    @Test public void readOnlySecondTapThatSelectsNothingRestoresTheDesignWrapping() {
        final var v = readOnly("https://example.com/");     // the tap is right of the text: a double tap there selects nothing, but the wrapping was switched for it
        new Gesture(v, new float[]{W - 4, 4}).alone().tap();
        ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
        new Gesture(v, new float[]{W - 4, 4}).down().cancel();
        idle();
        assertEquals("", selected(v));
        assertFalse("nothing selected, no action mode: the design wrapping is back", UrlBreaks.isPlainDisplay(v));
        ActualCleaningCycle7HostTest.measure(v, W);
        assertTrue(units(v) > 0 || v.getLayout().getLineCount() == 1);
    }

    // ------------------------------------------------------------------------------------------------ Zorro's unfocused editable field
    static <E extends EditText> E editable(E field, String text, int w) {
        ActualCleaningCycle7HostTest.style(field, w);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setText(text);
        return ActualCleaningCycle7SelectionHostTest.attached(field);       // in a scroll view, as in the production screens: as tall as its text
    }
    static UrlEditText field(String text, int w) { return editable(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), text, w); }

    /** A plain EditText of the same kind: the platform's own result for the same gesture, {during, after}. */
    private static String[] editOracle(String text, int target, float fraction, float dx, float dy) {
        final var e = editable(new EditText(ActualCleaningCycle7HostTest.ctx()), text, W);
        final var g = new Gesture(e, UrlBreaks.pointForOffset(e, target, fraction)).alone().hold();
        g.move(dx / 2, dy / 2).move(dx, dy);
        final String during = e.getSelectionStart() + "-" + e.getSelectionEnd();
        g.up(dx, dy);
        return new String[]{during, e.getSelectionStart() + "-" + e.getSelectionEnd()};
    }

    /** The unfocused Zorro field: long press, jitter, extension, UP — the platform's own field gives the same range, and the owner's listener hears nothing. */
    @Test public void unfocusedFieldLongPressGestureEqualsThePlatformsOwn() {
        final String text = LONG;
        final int target = text.indexOf("needle") + 3;
        for (final float[] d : new float[][]{{0, 0}, {1, 1}, {90, 0}, {-90, 0}}) {
            final var f = field(text, W);
            final float[] point = touchOf(f, target);
            final float fraction = UrlBreaks.fractionOf(f, target, point[0], point[1]);
            assertTrue("the finger is inside the character: " + fraction, fraction > 0.3f && fraction < 0.7f);
            final String[] expected = editOracle(text, target, fraction, d[0], d[1]);
            final int[] edits = {0};
            final boolean[] quiet = {false};      // what the owner's own watchers do while the field swaps its display text
            f.setQuietEdit(run -> { quiet[0] = true; try { run.run(); } finally { quiet[0] = false; } });
            f.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                public void onTextChanged(CharSequence s, int a, int b, int c) { if (!quiet[0]) edits[0]++; }
                public void afterTextChanged(android.text.Editable s) { }
            });
            assertTrue(UrlBreaks.isShaped(f.getText()));
            final var g = new Gesture(f, point).alone().hold();
            g.move(d[0] / 2, d[1] / 2).move(d[0], d[1]);
            final String during = f.getSelectionStart() + "-" + f.getSelectionEnd();
            g.up(d[0], d[1]);
            idle();
            final String got = f.getSelectionStart() + "-" + f.getSelectionEnd();
            final String[] range = expected[1].split("-");
            assertTrue("the platform's own field selected something: " + expected[1], Integer.parseInt(range[1]) > Integer.parseInt(range[0]));
            assertEquals("while the finger is down, gesture " + d[0] + "," + d[1], expected[0], during);
            assertEquals("after UP, gesture " + d[0] + "," + d[1], expected[1], got);
            assertEquals("the owner heard no edit", 0, edits[0]);
            assertEquals(text, f.getText().toString());
        }
    }

    // ------------------------------------------------------------------------------------------------ the production Activity, both skins
    @Test public void productionActivityLongPressGestureWithMovesSelectsTheIntendedWordInBothSkins() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String url = "https://example.com/stats.i2p/page?utm_source=abc&abc&id=77&" + "q=segment_name.part-two&".repeat(40) + "needle=1";
        for (final var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 3, skin, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 3, 3);
                final var original = (UrlTextView) activity.findViewById(R.id.original_view);
                assertTrue(skin + ": the Original is open in the wide pane", original.isShown() && original.getLayout() != null);
                final String text = original.getText().toString();
                final int target = text.indexOf("stats.i2p") + 4;
                final var undoBefore = activity.findViewById(R.id.action_undo).isEnabled();
                final var g = new Gesture(original, touchOf(original, target)).alone().hold();
                assertEquals(skin + ": the intended word", "stats.i2p", selected(original));
                g.move(1, 0).move(0, 1).up(0, 1);
                idle();
                assertEquals(skin + ": still the intended word after jitter and UP", "stats.i2p", selected(original));
                assertEquals(skin + ": the canonical text", url, original.getText().toString());
                assertEquals(skin + ": no Undo step", undoBefore, activity.findViewById(R.id.action_undo).isEnabled());
                Selection.setSelection((Spannable) original.getText(), 0);
                idle();
                assertFalse(skin + ": design wrapping back", UrlBreaks.isPlainDisplay(original));
            } finally { controller.pause().stop().destroy(); }
        }
    }
    // ------------------------------------------------------------------------------------------------ NEW-5: the word stays where the finger is
    /** A view in a scroll view that really scrolls (a window of {@code height} pixels), scrolled so that {@code word} is in the middle of it. */
    private static <T extends TextView> T scrolling(T v, int height, String text, String word, boolean focused) {
        final var activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final var scroll = new android.widget.ScrollView(activity);
        final var column = new android.widget.LinearLayout(activity);          // room below the text, so that the word can be in the middle of the window and the scroll is not clamped
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        column.addView(v, new android.widget.LinearLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(new android.view.View(activity), new android.widget.LinearLayout.LayoutParams(W, 2 * height));
        scroll.addView(column, new android.widget.FrameLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll, new android.view.ViewGroup.LayoutParams(W, height));
        scroll.measure(android.view.View.MeasureSpec.makeMeasureSpec(W, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY));
        scroll.layout(0, 0, W, height);
        column.measure(android.view.View.MeasureSpec.makeMeasureSpec(W, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
        column.layout(0, 0, W, column.getMeasuredHeight());
        if (focused) { v.requestFocus(); idle(); }       // the platform scrolls a parent to the view that takes focus; that is not what is measured here
        final var layout = v.getLayout();
        final int top = layout.getLineTop(layout.getLineForOffset(text.indexOf(word)));
        scroll.scrollTo(0, Math.max(0, top - height / 2));
        assertTrue("the scroll view really scrolls", scroll.getScrollY() > 0);
        return v;
    }
    private static int screenY(TextView v, float localY) { final int[] at = new int[2]; v.getLocationOnScreen(at); return Math.round(at[1] + localY); }
    private static android.widget.ScrollView scrollOf(TextView v) { return (android.widget.ScrollView) v.getParent().getParent(); }

    /** The long-pressed word is on the screen where the finger is (not merely visible somewhere), though the wrapping moved it, and the selection is still the word. */
    @Test public void readOnlyLongPressKeepsTheWordUnderTheFinger() {
        final var v = scrolling(ActualCleaningCycle7HostTest.readOnly(DEEP, W, true), 600, DEEP, "zebra", true);
        final var aim = aim(v, DEEP, "zebra");
        final int fingerY = screenY(v, aim.point[1]);
        final int scrollBefore = scrollOf(v).getScrollY();
        assertTrue("the finger is on the screen", fingerY >= 0 && fingerY < 600);
        final int designLines = v.getLayout().getLineCount();
        new Gesture(v, aim.point).alone().hold();
        assertEquals("zebra", selected(v));
        assertTrue(UrlBreaks.isPlainDisplay(v));
        final float[] now = ActualCleaningCycle7HostTest.pointOf(v, aim.target);
        assertNotEquals("the reflow moved the word inside the view, so the anchor had something to do", Math.round(aim.point[1]), Math.round(now[1]));
        assertNotEquals("and the container scrolled to bring it back", scrollBefore, scrollOf(v).getScrollY());
        assertEquals("the word is exactly where the finger is on the screen", fingerY, screenY(v, now[1]), 1.5f);
    }

    /**
     * OBSERVATION ONLY (prints, asserts nothing about the row): the unfocused editable field takes focus in the gesture. With the finger on the same screen row, the platform's own EditText
     * leaves the touched character on the finger's row, while this field (start source and candidate alike) ends with its container scrolled elsewhere; the cause (the focus swap's text
     * change revealing the selection end) is not isolated. Recorded as an OPEN item of the cycle-8 handoff; the selection itself is asserted equal to the platform's in the gesture tests.
     */
    @Test public void unfocusedFieldLongPressScreenRowObservation() {
        final int target = LONG.indexOf("needle") + 3;
        final var raw = new UrlEditText(ActualCleaningCycle7HostTest.ctx());
        ActualCleaningCycle7HostTest.style(raw, W);
        raw.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        raw.setText(LONG);
        ActualCleaningCycle7HostTest.measure(raw, W);
        final var f = scrolling(raw, 600, LONG, "needle", false);
        final var point = touchOf(f, target);
        final int fingerY = screenY(f, point[1]);
        final float fraction = UrlBreaks.fractionOf(f, target, point[0], point[1]);
        final var rawOracle = new EditText(ActualCleaningCycle7HostTest.ctx());
        ActualCleaningCycle7HostTest.style(rawOracle, W);
        rawOracle.setInputType(raw.getInputType());
        rawOracle.setText(LONG);
        ActualCleaningCycle7HostTest.measure(rawOracle, W);
        final var o = scrolling(rawOracle, 600, LONG, "needle", false);
        final float[] oPoint = UrlBreaks.pointForOffset(o, target, fraction);
        assertEquals("the same finger row in both containers", fingerY, screenY(o, oPoint[1]), 1.5f);
        new Gesture(o, oPoint).alone().hold();
        new Gesture(f, point).alone().hold();
        assertFalse("something is selected", selected(f).isEmpty());
        System.out.println("ANCHOR-FIELD-OBSERVATION fingerRow=" + fingerY + " platformFieldRow=" + screenY(o, ActualCleaningCycle7HostTest.pointOf(o, target)[1]) + " thisFieldRow=" + screenY(f, ActualCleaningCycle7HostTest.pointOf(f, target)[1]));
    }

    // ------------------------------------------------------------------------------------------------ NEW-4: starts the touch hooks do not see
    /** A mouse drag from the deep word: the platform's own character-based drag on the ordinary layout (the oracle), from the character that was pressed to the one under the pointer. */
    @Test public void readOnlyMouseDragSelectsLikeTheOrdinaryViewsOwn() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        final var o = oracle(LONG);
        final var og = new Gesture(o, UrlBreaks.pointForOffset(o, aim.target, aim.fraction)).mouse().alone();
        og.move(40, 0).move(120, 0);
        final String during = o.getSelectionStart() + "-" + o.getSelectionEnd();
        og.up(120, 0);
        final String expected = o.getSelectionStart() + "-" + o.getSelectionEnd();
        assertFalse("the ordinary view selected something by the drag", selected(o).isEmpty());
        final var g = new Gesture(v, aim.point).mouse().alone();
        g.move(1, 0).move(40, 0).move(120, 0);
        assertTrue("ordinary wrapping from the drag's start", UrlBreaks.isPlainDisplay(v));
        assertEquals("while the button is down", during, v.getSelectionStart() + "-" + v.getSelectionEnd());
        g.up(120, 0);
        idle();
        assertEquals("after the button is released", expected, v.getSelectionStart() + "-" + v.getSelectionEnd());
        assertEquals(LONG, v.getText().toString());
    }

    /** A mouse press that never drags is a click: it selects nothing and leaves the design wrapping alone. */
    @Test public void readOnlyMouseClickWithoutDragKeepsTheDesignWrapping() {
        final var v = readOnly(LONG);
        final var aim = aim(v, LONG, "needle");
        new Gesture(v, aim.point).mouse().alone().move(1, 1).up(1, 1);
        idle();
        assertFalse(UrlBreaks.isPlainDisplay(v));
        assertTrue(units(v) > 0);
    }

    /** The unfocused Zorro field: the same drag gives the platform's own range, with the owner hearing nothing. */
    @Test public void unfocusedFieldMouseDragSelectsLikeThePlatformsOwn() {
        final int target = LONG.indexOf("needle") + 3;
        final var f = field(LONG, W);
        final float[] point = touchOf(f, target);
        final float fraction = UrlBreaks.fractionOf(f, target, point[0], point[1]);
        final var e = editable(new EditText(ActualCleaningCycle7HostTest.ctx()), LONG, W);
        final var og = new Gesture(e, UrlBreaks.pointForOffset(e, target, fraction)).mouse().alone();
        og.move(40, 0).move(120, 0);
        final String during = e.getSelectionStart() + "-" + e.getSelectionEnd();
        og.up(120, 0);
        final String expected = e.getSelectionStart() + "-" + e.getSelectionEnd();
        assertNotEquals("the platform's own field selected a range", e.getSelectionStart(), e.getSelectionEnd());
        final int[] edits = {0};
        final boolean[] quiet = {false};
        f.setQuietEdit(run -> { quiet[0] = true; try { run.run(); } finally { quiet[0] = false; } });
        f.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (!quiet[0]) edits[0]++; }
            public void afterTextChanged(android.text.Editable s) { }
        });
        final var g = new Gesture(f, point).mouse().alone();
        g.move(1, 0).move(40, 0).move(120, 0);
        assertEquals("while the button is down", during, f.getSelectionStart() + "-" + f.getSelectionEnd());
        g.up(120, 0);
        idle();
        assertEquals("after release", expected, f.getSelectionStart() + "-" + f.getSelectionEnd());
        assertEquals("the owner heard no edit", 0, edits[0]);
        assertEquals(LONG, f.getText().toString());
    }

    /** Shift+Home / End / Page keys and select-all (menu item, Ctrl+A) start a selection too: ordinary wrapping before the platform selects, then the platform's own range. */
    @Test public void keyboardAndMenuStartsSelectThePlatformsOwnRangeOnOrdinaryWrapping() {
        final int[] keys = {KeyEvent.KEYCODE_MOVE_END, KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_PAGE_UP};
        for (final int key : keys) {
            final var v = readOnly(LONG);
            final var o = oracle(LONG);
            final int at = LONG.indexOf("needle") + 2;
            Selection.setSelection((Spannable) v.getText(), at);
            Selection.setSelection((Spannable) o.getText(), at);
            idle();
            for (final TextView t : new TextView[]{o, v}) {       // the platform's selecting state of a text (what "Select text" or Shift leaves on it), then the movement key
                ActualCleaningCycle7HostTest.selecting(t, (Spannable) t.getText(), true);
                final long now = SystemClock.uptimeMillis();
                t.onKeyDown(key, new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0, 0));
            }
            idle();
            assertNotEquals("the ordinary view selected a range with key " + key, o.getSelectionStart(), o.getSelectionEnd());
            assertTrue("ordinary wrapping from the key " + key, UrlBreaks.isPlainDisplay(v));
            // the same characters as the platform's own range (which end is the anchor differs in this host: see the cycle-8 handoff, OPEN item on Shift+Home/End orientation)
            // Home/End: exactly the platform's characters. A page is the platform's "globally visible height" of the view, which depends on where the harness window and scroll put the view, so for
            // Page keys the range is only required to be a real selection that contains the caret the key started from.
            if (key == KeyEvent.KEYCODE_MOVE_HOME || key == KeyEvent.KEYCODE_MOVE_END)
                assertEquals("the platform's own range for key " + key, Math.min(o.getSelectionStart(), o.getSelectionEnd()) + "-" + Math.max(o.getSelectionStart(), o.getSelectionEnd()),
                        Math.min(v.getSelectionStart(), v.getSelectionEnd()) + "-" + Math.max(v.getSelectionStart(), v.getSelectionEnd()));
            else assertTrue("a page key selects a range around the caret " + at, Math.min(v.getSelectionStart(), v.getSelectionEnd()) <= at && Math.max(v.getSelectionStart(), v.getSelectionEnd()) >= at);
            Selection.setSelection((Spannable) v.getText(), 0);
            idle();
            assertFalse("restored afterwards", UrlBreaks.isPlainDisplay(v));
        }
        final var v = readOnly(LONG);
        assertTrue(v.onTextContextMenuItem(android.R.id.selectAll));
        idle();
        assertEquals("select all selects the whole text", LONG.length(), v.getSelectionEnd() - v.getSelectionStart());
        assertTrue("on ordinary wrapping", UrlBreaks.isPlainDisplay(v));
        Selection.setSelection((Spannable) v.getText(), 0);
        idle();
        assertFalse(UrlBreaks.isPlainDisplay(v));
    }

    /** A long click that is not a touch (accessibility, a programmatic call) has no pointer to re-aim: the wrapping is not switched for a selection that will not start. */
    @Test public void aLongClickWithoutATouchLeavesTheDesignWrapping() {
        final var v = readOnly(LONG);
        v.performLongClick();
        idle();
        assertFalse(UrlBreaks.isPlainDisplay(v));
        assertTrue(units(v) > 0);
        final var f = field(LONG, W);
        f.performLongClick();
        idle();
        // the platform's own long click may select and so focus the field (a focused field is the plain string by the focus rule); what must not happen is a switch made for a pointer that is not there
        assertTrue("the field is either focused by the platform's own selection or still has its design wrapping", f.isFocused() || UrlBreaks.isShaped(f.getText()));
    }
}
