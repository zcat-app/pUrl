package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSystemClock;
import java.util.concurrent.TimeUnit;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.LONG;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.idle;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.selected;
import static crypto.crab.app.purl.ui.ActualCleaningCycle8GestureHostTest.touchOf;
import static crypto.crab.app.purl.ui.ActualCleaningCycle9SelectionHostTest.range;
import static crypto.crab.app.purl.ui.ActualCleaningCycle9SelectionHostTest.scrollOf;
import static org.junit.Assert.*;

/**
 * Cycle 10: the cycle-9 review's N-1 (B wide already-clean header), F2-b (the reveal absorbed only at the first event) and its evidence gaps (field mouse triple click, a same-process
 * production-geometry path measurement for F1-b). Host only (Robolectric NATIVE, API 36): no device frames, handles, magnifier, IME or TalkBack.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle10HostTest {
    // ------------------------------------------------------------------------------------------------ N-1
    /** On-screen [left, right] of {@code v}. */
    private static int[] span(View v) { final int[] at = new int[2]; v.getLocationOnScreen(at); return new int[]{at[0], at[0] + v.getWidth()}; }

    /**
     * The wide pane (100% and 200%), both skins: with an already clean link Clear's title and help stand on the centred single column (B tablet design: the title starts at the card's
     * edge, the header is the column's width), and they return to the wide header with the two panes; Zorro's full-width bar has no such header (E tablet design).
     */
    @Test public void wideAlreadyCleanHeaderStandsOnTheCentredColumnAndReturnsWithTheTwoPanes() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final int profile : new int[]{3, 4}) for (final var skin : Appearance.Skin.values()) {
            final String cell = skin + " profile " + profile;
            ActualCleaningHostTest.select(application, "en", profile, skin, Appearance.Mode.LIGHT);
            final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.NO_PARAMS)).setup();
            try {
                final PurlActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                ActualCleaningHostTest.layoutContent(content, profile);
                final View header = activity.findViewById(R.id.clean_header);
                if (skin == Appearance.Skin.ZORRO) { assertNull(cell + ": Zorro keeps its full-width bar (no column header)", header); continue; }
                final View group = activity.findViewById(R.id.clean_result_group);
                assertEquals(cell + ": one centred column", View.GONE, activity.findViewById(R.id.cleaning_scroll).getVisibility());
                final View card = ((ViewGroup) ((ViewGroup) ((ViewGroup) group).getChildAt(0)).getChildAt(0)).getChildAt(0);
                final View title = ((ViewGroup) header).getChildAt(0), help = activity.findViewById(R.id.action_info);
                final int[] h = span(header), g = span(group), c = span(card), t = span(title), q = span(help);
                System.out.println("N1 " + cell + " header=" + h[0] + ".." + h[1] + " column=" + g[0] + ".." + g[1] + " card=" + c[0] + ".." + c[1] + " title=" + t[0] + " help=" + q[0] + ".." + q[1]);
                assertEquals(cell + ": the header has the column's left edge", g[0], h[0], 1);
                assertEquals(cell + ": the header has the column's right edge", g[1], h[1], 1);
                assertEquals(cell + ": the title starts at the card's edge", c[0], t[0], 1);
                assertTrue(cell + ": help stays inside the column", q[1] <= g[1] && q[0] >= c[0]);
                final var output = (EditText) activity.findViewById(R.id.base_url);
                output.setText(output.getText() + "x");
                ActualCleaningHostTest.layoutContent(content, profile);
                assertEquals(cell + ": the two panes return", View.VISIBLE, activity.findViewById(R.id.cleaning_scroll).getVisibility());
                final int wide = Math.min(((View) header.getParent()).getWidth(), activity.getResources().getDimensionPixelSize(R.dimen.b_wide_max));
                assertEquals(cell + ": the wide header returns with them", wide, header.getWidth());
                assertEquals(cell + ": the header is the two panes' width again", span(group)[1] - span(group)[0], header.getWidth(), 1);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** Images of the wide already-clean state for the comparison with B/E {@code clean_noparams__tablet-light} (light 100%/200%, dark 100%; en and ru). */
    @Test public void wideAlreadyCleanRenders() throws Exception {
        ActualCleaningHostTest.matrix("c10-noparams", new int[]{3, 4}, new int[]{3}, ActualCleaningHostTest.NO_PARAMS, false, ActualCleaningCycle9CoverageHostTest.NO_PARAMS, new String[]{"en", "ru"});
    }

    /**
     * Diagnostic (prints; asserts only that the views exist): the line count of every action label of the result area, per profile/locale/skin, with the pane width. Found while
     * comparing the wide 200% cell (not opened by the cycle-9 review) with B {@code clean__phone-font200-light}, whose labels are all one line.
     */
    @Test public void actionLabelLinesPerCell() {
        final Application application = ApplicationProvider.getApplicationContext();
        final int[] ids = {R.id.action_share, R.id.action_copy, R.id.action_save, R.id.action_preview, R.id.editor_route, R.id.original_edit, R.id.edit_result};
        final String[] names = {"share", "copy", "save", "open", "route", "editOriginal", "editResult"};
        for (final var skin : Appearance.Skin.values()) for (final int profile : new int[]{1, 2, 3, 4}) for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN)).setup();
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final var line = new StringBuilder("LABELS " + skin + " p" + profile + " " + locale + " paneWidth=" + activity.findViewById(R.id.clean_result_group).getWidth());
                int multi = 0;
                for (int i = 0; i < ids.length; i++) {
                    final View v = activity.findViewById(ids[i]);
                    if (!(v instanceof TextView t) || !t.isShown() || t.getLayout() == null || t.getText().length() == 0) continue;
                    final int lines = t.getLayout().getLineCount();
                    line.append(" ").append(names[i]).append("=").append(lines);
                    if (lines > 1) {
                        multi++;
                        final int needed = (int) Math.ceil(t.getPaint().measureText(t.getText().toString())) + t.getCompoundPaddingLeft() + t.getCompoundPaddingRight();
                        final var parent = (View) t.getParent();
                        line.append("(w=").append(t.getWidth()).append(" max=").append(t.getMaxWidth()).append(" oneLineNeeds=").append(needed)
                                .append(" parent=").append(parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight()).append(")");
                    }
                }
                System.out.println(line.append(" multiLine=").append(multi));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ F2-b
    /** A finger fixed on the screen, as in the cycle-8 harness, whose events are sent WITHOUT the harness's idle before each one (so an event can precede the next frame). */
    private static final class Finger {
        final TextView view;
        final float x0, y0;
        final int[] origin = new int[2];
        long downTime;
        Finger(TextView view, float[] at) { this.view = view; x0 = at[0]; y0 = at[1]; view.getLocationOnScreen(origin); }
        void send(int action, float dx, float dy) {
            final long now = SystemClock.uptimeMillis();
            if (action == MotionEvent.ACTION_DOWN) downTime = now;
            final int[] here = new int[2];
            view.getLocationOnScreen(here);
            final var event = MotionEvent.obtain(downTime, now, action, x0 + dx + origin[0] - here[0], y0 + dy + origin[1] - here[1], 0);
            if (action != MotionEvent.ACTION_MOVE) event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);     // as the cycle-9 harness (MOVE: the host has no magnifier surface)
            view.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    private static void frame() { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); }

    /**
     * Long press, then: {@code moveFirst} a MOVE before the next frame (the device order the review describes: input precedes the traversal of the same frame), otherwise the frame first
     * (the cycle-9 harness order); then a drag by {@code dx} and UP. Returns {held range, final range, scroll at the long press, scroll at the first MOVE, scroll after the frame}.
     */
    private static String[] longPressThenDrag(TextView v, float[] at, boolean moveFirst, float dx) {
        ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
        final var f = new Finger(v, at);
        final String[] atPress = new String[3];
        // The long press runs in one message; the traversal it requests is a later message. A MOVE that reaches the view before that traversal is modelled by a message put at the
        // front of the queue from inside the long press (the platform calls the long-click listener there): it runs right after the long press, before any frame.
        v.setOnLongClickListener(view -> {
            new android.os.Handler(android.os.Looper.getMainLooper()).postAtFrontOfQueue(() -> {
                atPress[0] = range(v);
                atPress[1] = "" + scrollOf(v).getScrollY();
                if (moveFirst) { f.send(MotionEvent.ACTION_MOVE, 1, 1); atPress[2] = "" + scrollOf(v).getScrollY(); }
            });
            return false;
        });
        f.send(MotionEvent.ACTION_DOWN, 0, 0);
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 20, TimeUnit.MILLISECONDS);
        v.setOnLongClickListener(null);
        assertNotNull("the long press ran", atPress[0]);
        final String held = atPress[0];
        final String atLongPress = atPress[1];
        String atMove = atPress[2];
        frame();
        final int afterFrame = scrollOf(v).getScrollY();
        if (!moveFirst) { f.send(MotionEvent.ACTION_MOVE, 1, 1); atMove = "" + afterFrame; }
        frame();
        f.send(MotionEvent.ACTION_MOVE, dx / 2 + 1, 1);
        frame();
        f.send(MotionEvent.ACTION_MOVE, dx + 1, 1);
        frame();
        f.send(MotionEvent.ACTION_UP, dx + 1, 1);
        idle();
        return new String[]{held, range(v), atLongPress, atMove, "" + afterFrame};
    }

    /**
     * Diagnostic (prints, asserts only that each probe observed something): every scroll change of the parent during a long press on the unfocused field and read-only view, with the
     * frame it happened in (inside {@code Choreographer.doFrame} / {@code performTraversals}, or in the long-press message itself) and the platform caller.
     */
    /** A scroll view that records every scroll change synchronously (an OnScrollChangedListener is told once per drawn frame, which hides the steps). */
    private static final class RecordingScroll extends android.widget.ScrollView {
        final StringBuilder trace = new StringBuilder();
        long start;
        RecordingScroll(android.content.Context context) { super(context); }
        @Override protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            boolean traversal = false, longPress = false;
            String caller = "";
            for (final var e : new Throwable().getStackTrace()) {
                if (e.getMethodName().equals("performTraversals")) traversal = true;
                if (e.getClassName().contains("CheckForLongPress")) longPress = true;
                if (caller.isEmpty() && (e.getMethodName().equals("reaim") || e.getMethodName().equals("requestChildFocus") || e.getMethodName().equals("onLayout") || e.getMethodName().equals("scrollToChild")
                        || e.getMethodName().equals("requestChildRectangleOnScreen")))
                    caller = e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName();
            }
            trace.append(" [t+").append(SystemClock.uptimeMillis() - start).append(" ").append(oldt).append("->").append(t).append(traversal ? " in-traversal" : "").append(longPress ? " in-long-press" : "").append(" ").append(caller).append("]");
        }
    }

    /** {@link ActualCleaningCycle9SelectionHostTest#scrolling} with a {@link RecordingScroll}: the same window, room, attachment and initial scroll. */
    private static <T extends TextView> T recording(T v, int height, String text, String word, boolean above) {
        final var activity = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final var scroll = new RecordingScroll(activity);
        final var column = new android.widget.LinearLayout(activity);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        final int w = ActualCleaningCycle9SelectionHostTest.W;
        if (above) column.addView(new View(activity), new android.widget.LinearLayout.LayoutParams(w, 2 * height));
        column.addView(v, new android.widget.LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(new View(activity), new android.widget.LinearLayout.LayoutParams(w, 2 * height));
        scroll.addView(column, new android.widget.FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll, new ViewGroup.LayoutParams(w, height));
        scroll.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        scroll.layout(0, 0, w, height);
        ShadowLooper.idleMainLooper();
        final int top = v.getTop() + v.getLayout().getLineTop(v.getLayout().getLineForOffset(text.indexOf(word)));
        scroll.scrollTo(0, Math.max(0, top - height / 2));
        scroll.trace.setLength(0);
        return v;
    }

    @Test public void whereTheRevealOfALongPressHappens() {
        final int target = LONG.indexOf("needle") + 3;
        for (final boolean field : new boolean[]{false, true}) for (final boolean above : new boolean[]{false, true}) {
            final var v = recording((field ? FIELD : READ_ONLY).make(LONG), 600, LONG, "needle", above);
            final var scroll = (RecordingScroll) scrollOf(v);
            final var trace = scroll.trace;
            trace.append(" initial=").append(scroll.getScrollY());
            final var f = new Finger(v, touchOf(v, target));
            ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
            scroll.start = SystemClock.uptimeMillis();
            ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
            f.send(MotionEvent.ACTION_DOWN, 0, 0);
            ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout(), TimeUnit.MILLISECONDS);
            trace.append(" | idle-to-long-press done, selected=").append(range(v));
            frame();
            trace.append(" | frame");
            f.send(MotionEvent.ACTION_UP, 1, 1);
            idle();
            System.out.println("REVEAL-PROBE " + (field ? "field" : "read-only") + " above=" + above + " frameDelay=" + org.robolectric.shadows.ShadowChoreographer.getFrameDelay() + trace);
            assertTrue(trace.length() > 0);
        }
    }

    private interface Make { TextView make(String text); }
    private static final Make READ_ONLY = ActualCleaningCycle8GestureHostTest::unmeasured;
    private static final Make FIELD = text -> ActualCleaningCycle9SelectionHostTest.raw(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), text);
    private static final Make PLAIN_READ_ONLY = ActualCleaningCycle9SelectionHostTest::plainSelectable;
    private static final Make PLAIN_FIELD = text -> ActualCleaningCycle9SelectionHostTest.raw(new EditText(ActualCleaningCycle7HostTest.ctx()), text);

    /**
     * Unfocused views whose long press makes the scrolling parent reveal them (a layout is pending, so the reveal is deferred to the next frame's layout pass). The first MOVE comes
     * BEFORE that frame (precondition asserted: the scroll has not moved at the MOVE and moves in the frame). The intended word is kept after UP, as in the frame-first order.
     */
    @Test public void aMoveBeforeTheRevealFrameKeepsTheIntendedWord() {
        final int target = LONG.indexOf("needle") + 3;
        int deferred = 0;
        for (final boolean field : new boolean[]{false, true}) for (final boolean above : new boolean[]{false, true}) {
            final String cell = (field ? "field" : "read-only") + " above=" + above;
            final String[][] got = new String[2][];
            for (int order = 0; order < 2; order++) {
                final var v = ActualCleaningCycle9SelectionHostTest.scrolling((field ? FIELD : READ_ONLY).make(LONG), 600, LONG, "needle", above);
                got[order] = longPressThenDrag(v, touchOf(v, target), order == 0, 0);
                System.out.println("F2B " + cell + (order == 0 ? " move-first" : " frame-first") + " held=" + got[order][0] + " final=" + got[order][1] + " scroll longPress=" + got[order][2] + " move=" + got[order][3] + " frame=" + got[order][4]);
                final int from = Integer.parseInt(got[order][0].split("-")[0]), to = Integer.parseInt(got[order][0].split("-")[1]);
                // the platform's own result for each kind (cycle-9 c9-selection): the word on the read-only view, the whole link on the unfocused URI field
                assertEquals(cell + ": the long press selected what the platform selects", field ? LONG.length() + "" : "needle", field ? to - from + "" : LONG.substring(from, to));
                assertTrue(cell + ": ordinary wrapping while selected", UrlBreaks.isPlainDisplay(v) || !UrlBreaks.isShaped(v.getText()));
                assertEquals(LONG, v.getText().toString());
            }
            final boolean revealAfterMove = got[0][2].equals(got[0][3]) && !got[0][3].equals(got[0][4]);
            if (revealAfterMove) deferred++;
            if (field) assertTrue(cell + " move-first: precondition, the platform's reveal is deferred to the frame after the MOVE", revealAfterMove);
            assertEquals(cell + " move-first: the intended word is kept after UP", got[0][0], got[0][1]);
            assertEquals(cell + " frame-first: the intended word is kept after UP", got[1][0], got[1][1]);
            assertEquals(cell + ": the same result in both frame orders", got[1][1], got[0][1]);
        }
        assertTrue("the discriminating order really happened (a reveal landed after the first MOVE)", deferred >= 2);
    }

    /**
     * Extension after a reveal: a drag of 140 px from the long-pressed word of an UNFOCUSED view (revealed by its parent during the press) ends where the platform's own view ends
     * when it does not move (already focused: no reveal) for the same drag relative to the text; in both frame orders. Precondition: ours really moved (reveal >= 100 px).
     */
    @Test public void extendingAfterARevealIsMeasuredFromTheIntendedWord() {
        final int target = LONG.indexOf("needle") + 3;
        for (final boolean field : new boolean[]{false, true}) {
            final var o = ActualCleaningCycle9SelectionHostTest.scrolling((field ? PLAIN_FIELD : PLAIN_READ_ONLY).make(LONG), 600, LONG, "needle", false);
            o.requestFocus();
            idle();
            final int scrollFocused = scrollOf(o).getScrollY();
            final float[] oAt = UrlBreaks.pointForOffset(o, target, 0.5f);
            final String[] oracle = longPressThenDrag(o, oAt, false, 140);
            assertEquals((field ? "field" : "read-only") + ": the focused platform view did not move", scrollFocused, scrollOf(o).getScrollY());
            assertNotEquals("the platform extended the selection", oracle[0], oracle[1]);
            for (int order = 0; order < 2; order++) {
                final String cell = (field ? "field" : "read-only") + (order == 0 ? " move-first" : " frame-first");
                final var v = ActualCleaningCycle9SelectionHostTest.scrolling((field ? FIELD : READ_ONLY).make(LONG), 600, LONG, "needle", false);
                final float[] at = touchOf(v, target);
                final float fraction = UrlBreaks.fractionOf(v, target, at[0], at[1]);
                final var got = longPressThenDrag(v, at, order == 0, 140);
                System.out.println("F2B-EXTEND " + cell + " platform(focused, no reveal) held=" + oracle[0] + " final=" + oracle[1] + " | ours held=" + got[0] + " final=" + got[1]
                        + " scroll longPress=" + got[2] + " frame=" + got[4] + " fraction=" + fraction);
                if (field) assertTrue(cell + ": precondition, the parent revealed the field during the press", Math.abs(Integer.parseInt(got[4]) - Integer.parseInt(got[2])) >= 100);
                assertEquals(cell + ": the platform's held word", oracle[0], got[0]);
                assertEquals(cell + ": the extension is measured from the intended word", oracle[1], got[1]);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ F4 evidence gap: field triple click
    private static String[] clicks(TextView v, float[] at, int count, float dx) {
        final var properties = new MotionEvent.PointerProperties();
        properties.id = 0;
        properties.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        final int[] origin = new int[2];
        v.getLocationOnScreen(origin);
        final long[] down = {0};
        final java.util.function.BiConsumer<Integer, Float> send = (action, x) -> {
            final long now = SystemClock.uptimeMillis();
            if (action == MotionEvent.ACTION_DOWN) down[0] = now;
            final int[] here = new int[2];
            v.getLocationOnScreen(here);
            final var coordinates = new MotionEvent.PointerCoords();
            coordinates.x = at[0] + x + origin[0] - here[0]; coordinates.y = at[1] + origin[1] - here[1]; coordinates.pressure = 1f; coordinates.size = 1f;
            final int buttons = action == MotionEvent.ACTION_UP ? 0 : MotionEvent.BUTTON_PRIMARY;
            final var event = MotionEvent.obtain(down[0], now, action, 1, new MotionEvent.PointerProperties[]{properties}, new MotionEvent.PointerCoords[]{coordinates}, 0, buttons, 1f, 1f, 0, 0,
                    android.view.InputDevice.SOURCE_MOUSE, 0);
            v.dispatchTouchEvent(event);
            event.recycle();
        };
        ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
        for (int i = 0; i < count - 1; i++) {
            send.accept(MotionEvent.ACTION_DOWN, 0f);
            ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS);
            send.accept(MotionEvent.ACTION_UP, 0f);
            ShadowLooper.idleMainLooper(60, TimeUnit.MILLISECONDS);
        }
        send.accept(MotionEvent.ACTION_DOWN, 0f);
        final String pressed = range(v);
        frame(); send.accept(MotionEvent.ACTION_MOVE, dx / 2);
        frame(); send.accept(MotionEvent.ACTION_MOVE, dx);
        final String dragged = range(v);
        frame(); send.accept(MotionEvent.ACTION_UP, dx);
        idle();
        return new String[]{pressed, dragged, range(v)};
    }

    /** Mouse triple click (and a 140 px drag of the third) on the unfocused Zorro field: the platform field's ranges at the press, while dragging and after release; no owner edit. */
    @Test public void unfocusedFieldMouseTripleClickSelectsLikeThePlatformsOwn() {
        final String text = LONG + "\nsecond paragraph for the triple click";
        final int target = text.indexOf("needle") + 3;
        for (final float dx : new float[]{0, 140}) {
            final var e = ActualCleaningCycle7SelectionHostTest.attached(ActualCleaningCycle9SelectionHostTest.raw(new EditText(ActualCleaningCycle7HostTest.ctx()), text));
            final String[] expected = clicks(e, UrlBreaks.pointForOffset(e, target, 0.5f), 3, dx);
            assertNotEquals("the platform's field selected at the third press", e.getSelectionStart(), e.getSelectionEnd());
            final var f = ActualCleaningCycle7SelectionHostTest.attached(ActualCleaningCycle9SelectionHostTest.raw(new UrlEditText(ActualCleaningCycle7HostTest.ctx()), text));
            final int[] edits = {0};
            final boolean[] quiet = {false};
            f.setQuietEdit(run -> { quiet[0] = true; try { run.run(); } finally { quiet[0] = false; } });
            f.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                public void onTextChanged(CharSequence s, int a, int b, int c) { if (!quiet[0]) edits[0]++; }
                public void afterTextChanged(android.text.Editable s) { }
            });
            assertTrue("the design wrapping before the clicks", UrlBreaks.isShaped(f.getText()));
            final String[] got = clicks(f, touchOf(f, target), 3, dx);
            System.out.println("F4-FIELD-TRIPLE dx=" + dx + " platform=" + String.join("/", expected) + " ours=" + String.join("/", got));
            assertEquals("dx " + dx + ": at the press", expected[0], got[0]);
            assertEquals("dx " + dx + ": while dragging", expected[1], got[1]);
            assertEquals("dx " + dx + ": after release", expected[2], got[2]);
            assertEquals("the owner heard no edit", 0, edits[0]);
            assertEquals(text, f.getText().toString());
        }
    }

    // ------------------------------------------------------------------------------------------------ F1-b: the whole path, production Activity and geometry, same process
    private static long ms(long since) { return (System.nanoTime() - since) / 1_000_000; }

    /** A long press on character {@code target} of {@code v} through the platform's own long-press timer; returns its main-thread time (the press and the frame after it). */
    private static long longPress(TextView v, int target) {
        final float[] at = touchOf(v, target);
        ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
        final var f = new Finger(v, at);
        f.send(MotionEvent.ACTION_DOWN, 0, 0);
        final long s = System.nanoTime();
        ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 40, TimeUnit.MILLISECONDS);
        final long press = ms(s);
        f.send(MotionEvent.ACTION_UP, 0, 0);
        idle();
        return press;
    }

    /**
     * The user path to a selection in the Original, phone profile (411x891 dp at xhdpi, the production layout and widths), dense links of 32,768 / 131,072 / 262,144 characters: launch,
     * open the Original (phone: folded), long press on it; Zorro also the focus of its result field (ordinary wrapping while focused). Same process: the original screen's two
     * editable fields (lower bound of the original Activity) and a long press on its field. PATH lines are printed; only the structure is asserted (a selection on ordinary wrapping).
     * Host timing on this workstation, not device timing.
     */
    @Test public void pathToASelectionInTheOriginalAtProductionGeometry() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final int n : new int[]{4096, 32768, 131072, 262144}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            for (final var skin : Appearance.Skin.values()) {
                ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
                long s = System.nanoTime();
                final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, text));
                try {
                    controller.create().start().postCreate(null).resume().visible();
                    final PurlActivity activity = controller.get();
                    final View content = activity.findViewById(android.R.id.content);
                    ActualCleaningCycle5HostTest.layout(activity, 0, 3);
                    final long launch = ms(s);
                    long focus = -1;
                    if (skin == Appearance.Skin.ZORRO) {
                        final var base = (TextView) activity.findViewById(R.id.base_url);
                        s = System.nanoTime();
                        base.requestFocus();
                        ActualCleaningHostTest.layoutContent(content, 0);
                        focus = ms(s);
                        assertFalse("Zorro: the focused field shows the plain string", UrlBreaks.isShaped(base.getText()));
                        base.clearFocus();
                        ActualCleaningHostTest.layoutContent(content, 0);
                    }
                    s = System.nanoTime();
                    activity.findViewById(R.id.original_toggle).performClick();
                    ActualCleaningHostTest.layoutContent(content, 0);
                    final long open = ms(s);
                    final var original = (UrlTextView) activity.findViewById(R.id.original_view);
                    assertTrue(skin + " n=" + n + ": the Original is shown", original.isShown());
                    assertTrue(skin + " n=" + n + ": design wrapping before the selection", UrlBreaks.isShaped(original.getText()) && !UrlBreaks.isPlainDisplay(original));
                    final int designLines = original.getLayout().getLineCount();
                    final long press = longPress(original, 30);
                    assertTrue(skin + " n=" + n + ": the long press selected", original.getSelectionStart() < original.getSelectionEnd());
                    assertTrue(skin + " n=" + n + ": ordinary wrapping while selected", UrlBreaks.isPlainDisplay(original));
                    System.out.println("PATH skin=" + skin + " n=" + n + " launchMs=" + launch + (focus >= 0 ? " zorroFieldFocusMs=" + focus : "") + " openOriginalMs=" + open + " longPressMs=" + press
                            + " originalWidthPx=" + original.getWidth() + " designLines=" + designLines + " ordinaryLines=" + original.getLayout().getLineCount() + " selected=" + (original.getSelectionEnd() - original.getSelectionStart()));
                } finally { controller.pause().stop().destroy(); }
            }
            // the original screen, same process and profile: its two editable fields (ordinary wrapping, laid out at launch) in a window, then a long press on the first one
            ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
            final var ctx = new android.view.ContextThemeWrapper(host, androidx.appcompat.R.style.Theme_AppCompat_Light);
            final var fields = new ActualCleaningCycle7CostBaselineHostTest.CountingEdit[2];
            final var column = ActualCleaningCycle7CostBaselineHostTest.originalColumn(ctx, text, fields);
            final long s = System.nanoTime();
            host.setContentView(column, new ViewGroup.LayoutParams(ActualCleaningCycle7CostBaselineHostTest.WIDTH, 1600));
            ActualCleaningCycle7CostBaselineHostTest.forcePasses(column, 4);
            ShadowLooper.idleMainLooper();
            final long originalLaunch = ms(s);
            final long originalPress = longPress(fields[0], 30);
            System.out.println("PATH original-structure n=" + n + " twoFieldsLaunchMs=" + originalLaunch + " longPressMs=" + originalPress + " linesPerField=" + fields[0].getLayout().getLineCount()
                    + " selected=" + (fields[0].getSelectionEnd() - fields[0].getSelectionStart()));
        }
    }
}
