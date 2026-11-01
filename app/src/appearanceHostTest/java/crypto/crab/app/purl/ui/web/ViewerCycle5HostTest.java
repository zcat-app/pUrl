package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * Cycle 5 component checks on the host: the E drawable and progress owners, drawn pixel by pixel. Nothing here starts a job, route or
 * network; the progress view is the production class on a detached fixture, advanced by the host's virtual clock.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle5HostTest {
    private static Application app() { return ApplicationProvider.getApplicationContext(); }

    private static int ink(Drawable drawable, int size) {
        final Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(new Canvas(bitmap));
        int ink = 0;
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) if ((bitmap.getPixel(x, y) >>> 24) > 0) ink++;
        return ink;
    }

    @Test public void theDropAndStepGlyphsDrawInkOnTheirOwn() {
        for (int resource : new int[] {R.drawable.e_ic_close, R.drawable.e_ic_step})
            assertTrue("glyph " + resource + " has ink", ink(app().getDrawable(resource), 68) > 100);
    }

    private static ViewerDashedProgress attached(FrameLayout parent) {
        final ViewerDashedProgress bar = new ViewerDashedProgress(app());
        parent.addView(bar, new FrameLayout.LayoutParams(-1, -2));
        return bar;
    }

    @Test public void dashedProgressAnimatesWhileAttachedVisibleAndStopsOtherwise() {
        final var controller = Robolectric.buildActivity(android.app.Activity.class).setup();
        final android.app.Activity activity = controller.get();
        final FrameLayout parent = new FrameLayout(activity);
        activity.setContentView(parent);
        final ViewerDashedProgress bar = attached(parent);
        bar.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        bar.layout(0, 0, 480, bar.getMeasuredHeight());
        assertTrue("attached, visible, animation allowed: the dashes are running", bar.animating());
        final float first = bar.phaseDp();
        ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS);
        final float later = bar.phaseDp();
        assertNotEquals("the dash phase advances with time", first, later, 0.01f);
        assertTrue("the phase stays inside one dash period", later >= 0 && later < 24.01f);
        // two frames drawn at different times differ in their pixels
        final Bitmap a = Bitmap.createBitmap(480, 40, Bitmap.Config.ARGB_8888), b = Bitmap.createBitmap(480, 40, Bitmap.Config.ARGB_8888);
        bar.draw(new Canvas(a));
        ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        bar.draw(new Canvas(b));
        assertFalse("the drawn dashes moved", a.sameAs(b));
        // hidden: stops (no further phase, not animating)
        bar.setVisibility(View.GONE);
        assertFalse("hidden: the animation stops", bar.animating());
        bar.setVisibility(View.VISIBLE);
        assertTrue("visible again: it runs again", bar.animating());
        // detached: stops, and no redraw is requested from a detached view
        parent.removeView(bar);
        assertFalse("detached: the animation is cancelled", bar.animating());
        assertEquals("a stopped bar holds its first frame", 0f, bar.phaseDp(), 0f);
        // role: an indeterminate progress bar, no range and no value
        final android.view.accessibility.AccessibilityNodeInfo node = bar.createAccessibilityNodeInfo();
        assertEquals(android.widget.ProgressBar.class.getName(), String.valueOf(node.getClassName()));
        assertNull("indeterminate: no range", node.getRangeInfo());
    }

    @Test public void dashedProgressHoldsStillWhenSystemAnimationIsOff() {
        Settings.Global.putFloat(app().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        try {
            final var controller = Robolectric.buildActivity(android.app.Activity.class).setup();
            final FrameLayout parent = new FrameLayout(controller.get());
            controller.get().setContentView(parent);
            final ViewerDashedProgress bar = attached(parent);
            assertFalse("animation scale 0 (reduced motion): the track stays still", bar.animating());
            ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(0f, bar.phaseDp(), 0f);
        } finally { Settings.Global.putFloat(app().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f); }
    }

    private static ViewerUrlTextView host(String value, int widthDp, float scale, int wrapLines) {
        final ViewerUrlTextView view = new ViewerUrlTextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18 * scale);
        view.setMaxLines(1);
        view.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        view.setKind(ViewerUrlBreaks.Kind.HOST);
        if (wrapLines > 1) view.wrapUpTo(wrapLines);
        view.setText(value);
        final int w = Math.round(widthDp * app().getResources().getDisplayMetrics().density);
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        return view;
    }

    @Test public void aLongHostIsOneMiddleEllipsizedLineWithItsEndVisibleAndAShortOneIsWhole() {
        final String longHost = "very-long-subdomain-name.example.invalid";
        final ViewerUrlTextView one = host(longHost, 200, 1f, 0);
        assertEquals("one line", 1, one.getLineCount());
        assertTrue("the ellipsis is drawn", one.getLayout().getEllipsisCount(0) > 0);
        final int start = one.getLayout().getEllipsisStart(0), hidden = one.getLayout().getEllipsisCount(0);
        assertTrue("start visible", start >= 3);
        assertTrue("the registrable end (\"invalid\") is visible after the ellipsis", longHost.substring(start + hidden).endsWith("invalid") && longHost.length() - (start + hidden) >= 7);
        final ViewerUrlTextView whole = host("example.invalid", 200, 1f, 0);
        assertEquals(0, whole.getLayout().getEllipsisCount(0));
        // compact: a host that fits two lines wraps by labels (no ellipsis); a longer one falls back to one ellipsized line, never a two-line clip
        final ViewerUrlTextView wraps = host("subdomain-name.example.invalid", 160, 1f, 2);
        assertTrue("wraps within two lines or ellipsizes on one, never clipped at two", wraps.getLineCount() <= 2 && (wraps.getLineCount() == 2 ? wraps.getLayout().getEllipsisCount(1) == 0 : wraps.getLayout().getEllipsisCount(0) > 0));
        final ViewerUrlTextView compact = host(longHost + ".another-very-long-label.example.invalid", 290, 2f, 2);
        assertEquals("over two lines: one line", 1, compact.getLineCount());
        assertTrue("with a drawn ellipsis", compact.getLayout().getEllipsisCount(0) > 0);
        final int s2 = compact.getLayout().getEllipsisStart(0), h2 = compact.getLayout().getEllipsisCount(0);
        assertTrue("and the host's own end visible", compact.getText().toString().substring(s2 + h2).endsWith("invalid"));
        assertEquals(longHost + ".another-very-long-label.example.invalid", compact.getText().toString());
    }

    private static boolean touch(View view, int action, long down, long now, float y) {
        final android.view.MotionEvent event = android.view.MotionEvent.obtain(down, now, action, 20f, y, 0);
        try { return view.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    @Test public void aBoundedFieldScrollsByDragAndNeverClipsItsAddress() {
        final ViewerUrlTextView field = new ViewerUrlTextView(app());
        field.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        field.setTypeface(android.graphics.Typeface.MONOSPACE);
        field.setTextIsSelectable(true);
        field.setText(ActualViewerSceneHostTest.LONG_URL + ActualViewerSceneHostTest.LONG_URL);
        final int w = Math.round(120 * app().getResources().getDisplayMetrics().density);
        field.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        field.layout(0, 0, field.getMeasuredWidth(), field.getMeasuredHeight());
        final int total = field.getLayout().getHeight() + field.getTotalPaddingTop() + field.getTotalPaddingBottom();
        assertTrue("the address is taller than its bounded field (" + total + " > " + field.getHeight() + ")", total > field.getHeight());
        assertEquals("every character is in the layout", field.getText().length(), field.getLayout().getLineEnd(field.getLineCount() - 1));
        assertEquals(0, field.getScrollY());
        final long t0 = android.os.SystemClock.uptimeMillis();
        touch(field, android.view.MotionEvent.ACTION_DOWN, t0, t0, field.getHeight() - 5f);
        touch(field, android.view.MotionEvent.ACTION_MOVE, t0, t0 + 30, field.getHeight() / 2f);
        touch(field, android.view.MotionEvent.ACTION_MOVE, t0, t0 + 60, 5f);
        touch(field, android.view.MotionEvent.ACTION_UP, t0, t0 + 90, 5f);
        assertTrue("a vertical drag scrolls the field to later lines", field.getScrollY() > 0);
        assertTrue("and never beyond the last line", field.getScrollY() <= total - field.getHeight());
        // a tap (no drag) does not scroll
        final int before = field.getScrollY();
        touch(field, android.view.MotionEvent.ACTION_DOWN, t0 + 200, t0 + 200, 40f);
        touch(field, android.view.MotionEvent.ACTION_UP, t0 + 200, t0 + 230, 40f);
        assertEquals(before, field.getScrollY());
        assertEquals("the text stays canonical", ActualViewerSceneHostTest.LONG_URL + ActualViewerSceneHostTest.LONG_URL, field.getText().toString());
    }

    private static int textInk(android.widget.TextView view) {
        final Bitmap bitmap = Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(android.graphics.Color.WHITE);
        view.draw(canvas);
        int ink = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) for (int x = 0; x < bitmap.getWidth(); x++) if (bitmap.getPixel(x, y) != android.graphics.Color.WHITE) ink++;
        return ink;
    }

    @Test public void aHostTitleIsActuallyDrawnInEveryMode() {
        for (int wrap : new int[] {0, 2}) for (String value : new String[] {"example.invalid", "very-long-subdomain-name.example.invalid"}) {
            final ViewerUrlTextView view = host(value, 300, 1f, wrap);
            view.setTextColor(android.graphics.Color.BLACK);
            assertTrue("drawn \"" + value + "\" wrap=" + wrap + " (" + view.getWidth() + "x" + view.getHeight() + ", lines " + view.getLineCount() + ")", textInk(view) > 150);
        }
    }

    @Test public void aTitleSetAfterItsFirstLayoutIsDrawn() {
        for (int mode = 0; mode < 3; mode++) {
            final ViewerUrlTextView view = new ViewerUrlTextView(app());
            view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            view.setTextColor(android.graphics.Color.BLACK);
            view.setMaxLines(1);
            view.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            if (mode == 2) view.wrapUpTo(2);
            final int w = Math.round(300 * app().getResources().getDisplayMetrics().density);
            final int spec = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
            view.measure(spec, free);
            view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
            view.setKind(ViewerUrlBreaks.Kind.HOST);
            view.setText(mode == 1 ? "very-long-subdomain-name.example.invalid" : "example.invalid");
            view.measure(spec, free);
            view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
            assertTrue("mode " + mode + ": drawn after a first layout with no text (" + view.getWidth() + "x" + view.getHeight() + ", cap " + view.capForTest() + ", maxLines " + view.getMaxLines() + ", layoutH " + view.getLayout().getHeight() + ", lines " + view.getLineCount() + ", ellipsis " + (view.getLayout() == null ? -1 : view.getLayout().getEllipsisCount(0)) + ")", textInk(view) > 150);
        }
    }
}
