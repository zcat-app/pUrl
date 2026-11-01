package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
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
 * Cycle 6 owner checks on the host (B2 drag versus long-press, no-op resize/watcher behaviour, cost structure). Production classes on
 * attached fixtures; the host looper's virtual clock drives the platform's own long-press timer. Nothing here is a device observation.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6HostTest {
    private static Application app() { return ApplicationProvider.getApplicationContext(); }

    /** A selectable, long-clickable capped address field inside a live Activity window, laid out and taller than its cap. */
    private static ViewerUrlTextView field(ActivityController<Activity> controller, int widthDp, String value) {
        final Activity activity = controller.get();
        final FrameLayout frame = new FrameLayout(activity);
        final ViewerUrlTextView field = new ViewerUrlTextView(activity);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        field.setTypeface(android.graphics.Typeface.MONOSPACE);
        field.setTextIsSelectable(true);
        field.setText(value);
        frame.addView(field, new FrameLayout.LayoutParams(Math.round(widthDp * activity.getResources().getDisplayMetrics().density), android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(frame);
        controller.visible();
        ShadowLooper.idleMainLooper();
        assertTrue("laid out", field.getHeight() > 0 && field.getLayout() != null);
        return field;
    }

    private static boolean send(View view, int action, long down, float y) {
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 20f, y, 0);
        try { return view.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    private static int overflow(ViewerUrlTextView field) { return field.getLayout().getHeight() + field.getTotalPaddingTop() + field.getTotalPaddingBottom() - field.getHeight(); }

    private static final String LONG = ActualViewerSceneHostTest.LONG_URL + ActualViewerSceneHostTest.LONG_URL;

    private void drag(int pauseMs, boolean cancelInsteadOfUp) {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView field = field(controller, 120, LONG);
            assertTrue("the capped field overflows", overflow(field) > 0);
            final long down = SystemClock.uptimeMillis();
            send(field, MotionEvent.ACTION_DOWN, down, field.getHeight() - 5f);
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS);
            send(field, MotionEvent.ACTION_MOVE, down, field.getHeight() / 2f);
            if (pauseMs > 0) ShadowLooper.idleMainLooper(pauseMs, TimeUnit.MILLISECONDS);
            send(field, MotionEvent.ACTION_MOVE, down, 5f);
            assertTrue("the drag scrolled the field", field.getScrollY() > 0);
            assertFalse("a dragging field is not pressed (" + pauseMs + " ms drag)", field.isPressed());
            assertFalse("a drag never starts text selection (" + pauseMs + " ms drag; the platform long-press timer is " + ViewConfiguration.getLongPressTimeout() + " ms)", field.hasSelection());
            send(field, cancelInsteadOfUp ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, down, 5f);
            ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 200, TimeUnit.MILLISECONDS);
            assertFalse("still not pressed after the gesture ended", field.isPressed());
            assertFalse("a pending long-press never fires after the gesture ended", field.hasSelection());
            assertEquals("the text is untouched", LONG, field.getText().toString());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aShortDragScrollsWithoutPressOrSelection() { drag(0, false); }

    @Test public void aSlowDragPastTheLongPressDeadlineStillScrollsWithoutPressOrSelection() { drag(ViewConfiguration.getLongPressTimeout() + 300, false); }

    @Test public void aSlowDragThatIsCancelledLeavesNoPressedStateOrLateLongPress() { drag(ViewConfiguration.getLongPressTimeout() + 300, true); }

    // ---- B2: the rest of the gesture matrix -------------------------------------------------------------------------------------------

    @Test public void aDragScrollsExactlyByTheFingerTravelAndNeverPastTheEnd() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView field = field(controller, 120, LONG);
            final int overflow = overflow(field);
            final long down = SystemClock.uptimeMillis();
            final float from = field.getHeight() - 5f, to = 5f;
            send(field, MotionEvent.ACTION_DOWN, down, from);
            send(field, MotionEvent.ACTION_MOVE, down, from - 40f);
            send(field, MotionEvent.ACTION_MOVE, down, to);
            assertEquals("scrollY is the finger travel (bounded by the overflow)", Math.min(overflow, Math.round(from - to)), field.getScrollY());
            for (int i = 0; i < 12; i++) send(field, MotionEvent.ACTION_MOVE, down, i % 2 == 0 ? field.getHeight() - 1f : 1f);
            assertTrue("never beyond the last line or before the first", field.getScrollY() >= 0 && field.getScrollY() <= overflow);
            send(field, MotionEvent.ACTION_UP, down, to);
            assertFalse(field.isPressed());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aStationaryIntentionalLongPressStillStartsSelection() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView field = field(controller, 120, LONG);
            final long down = SystemClock.uptimeMillis();
            send(field, MotionEvent.ACTION_DOWN, down, 10f);
            ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
            assertTrue("a held press selects text (the platform's own long-press, undisturbed)", field.hasSelection());
            final String selected = field.getText().subSequence(field.getSelectionStart(), field.getSelectionEnd()).toString();
            assertTrue("the selection is exact characters of the address: \"" + selected + "\"", LONG.contains(selected));
            send(field, MotionEvent.ACTION_UP, down, 10f);
            assertEquals("a held press is not a scroll", 0, field.getScrollY());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aMoveAfterTheLongPressFiredIsLeftToSelectionNotScrolling() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView field = field(controller, 120, LONG);
            final long down = SystemClock.uptimeMillis();
            send(field, MotionEvent.ACTION_DOWN, down, 10f);
            ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
            assertTrue(field.hasSelection());
            send(field, MotionEvent.ACTION_MOVE, down, field.getHeight() - 5f);
            assertEquals("the field did not scroll under a selection drag", 0, field.getScrollY());
            send(field, MotionEvent.ACTION_UP, down, field.getHeight() - 5f);
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aTapDoesNotScrollAndLeavesNothingPressed() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView field = field(controller, 120, LONG);
            final long down = SystemClock.uptimeMillis();
            send(field, MotionEvent.ACTION_DOWN, down, 40f);
            assertTrue(field.isPressed());
            send(field, MotionEvent.ACTION_UP, down, 40f);
            ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 200, TimeUnit.MILLISECONDS);
            assertFalse(field.isPressed());
            assertEquals(0, field.getScrollY());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aFieldThatFitsIsNeverCaptured() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView field = field(controller, 300, "https://example.invalid/short");
            assertTrue(overflow(field) <= 0);
            final long down = SystemClock.uptimeMillis();
            send(field, MotionEvent.ACTION_DOWN, down, 2f);
            send(field, MotionEvent.ACTION_MOVE, down, field.getHeight() + 40f);
            assertEquals(0, field.getScrollY());
            send(field, MotionEvent.ACTION_UP, down, field.getHeight() + 40f);
        } finally { controller.pause().stop().destroy(); }
    }

    // ---- Resize / watchers / live-region events ---------------------------------------------------------------------------------------

    private static final class CountingWatcher implements android.text.TextWatcher {
        int before, on, after; final java.util.List<String> seen = new java.util.ArrayList<>();
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { before++; }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { on++; seen.add(s.toString()); }
        @Override public void afterTextChanged(android.text.Editable e) { after++; }
    }

    private static void relayout(ViewerUrlTextView field, int widthDp) {
        final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) field.getLayoutParams();
        params.width = Math.round(widthDp * field.getResources().getDisplayMetrics().density);
        field.setLayoutParams(params);
        ShadowLooper.idleMainLooper();
    }

    @Test public void aRebuildForANewWidthIsInvisibleToOutsideListenersAndKeepsTheSelection() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final String value = "https://example.invalid/" + "a".repeat(70) + "-bb-cc/" + "x".repeat(30);
            final ViewerUrlTextView field = field(controller, 400, value);
            final CountingWatcher watcher = new CountingWatcher();
            field.addTextChangedListener(watcher);
            final int installed = field.installs();
            // no unit crosses the width: nothing is rebuilt and nothing is reported
            relayout(field, 390);
            assertEquals("no unit crossed the width: no rebuild", installed, field.installs());
            assertEquals("no callback for an unchanged value", 0, watcher.on + watcher.before);
            // a width that makes the long label wider than the line is a real rebuild of the SAME text
            android.text.Selection.setSelection((android.text.Spannable) field.getText(), 3, 9);
            relayout(field, 150);
            assertTrue("the units changed with the width", field.installs() > installed);
            assertEquals("an outside listener never sees the internal rebuild (before)", 0, watcher.before);
            assertEquals("an outside listener never sees the internal rebuild (on)", 0, watcher.on);
            assertEquals(value, field.getText().toString());
            assertEquals("the selection survived the rebuild", 3, field.getSelectionStart());
            assertEquals(9, field.getSelectionEnd());
            // a genuine change IS reported, once, with the new canonical text; the listener was put back
            field.setText(value + "?q=1");
            assertEquals("a changed value is reported once", 1, watcher.on);
            assertEquals(value + "?q=1", watcher.seen.get(0));
            // removal still works after a rebuild
            field.removeTextChangedListener(watcher);
            relayout(field, 400);
            field.setText(value);
            assertEquals(1, watcher.on);
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void aHiddenViewPaysNothingAndTheSameValueSetTwiceIsOneRebuildAtMostPerMeasure() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final ViewerUrlTextView hidden = new ViewerUrlTextView(controller.get());
            hidden.setVisibility(View.GONE);
            final String value = ViewerCycle6HostTest.query(60_000);
            hidden.setText(value);
            hidden.setText(value);
            assertEquals("a view that was never measured applied no spans", 0, hidden.installs());
            assertEquals(0, hidden.unitSpans());
            assertEquals("its text is the canonical value all the same", value, hidden.getText().toString());
            final ViewerUrlTextView shown = field(controller, 300, value);
            assertEquals("one measure, one install", 1, shown.installs());
            shown.setText(value);
            ShadowLooper.idleMainLooper();
            assertEquals("the same value again installs once more, not repeatedly", 2, shown.installs());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void accessibilityEventsOfARelayoutMatchAPlainLiveRegionAndARebuildAddsAtMostOne() {
        final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        try {
            final android.view.accessibility.AccessibilityManager manager = (android.view.accessibility.AccessibilityManager) controller.get().getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
            final org.robolectric.shadows.ShadowAccessibilityManager shadow = org.robolectric.Shadows.shadowOf(manager);
            shadow.setEnabled(true);
            final String value = "https://example.invalid/" + "a".repeat(70) + "-bb-cc/" + "x".repeat(30);
            // the platform baseline: the same text in an ordinary live-region TextView, relaid out at the same two widths
            final Activity activity = controller.get();
            final FrameLayout frame = new FrameLayout(activity);
            final android.widget.TextView plain = new android.widget.TextView(activity);
            plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            plain.setTypeface(android.graphics.Typeface.MONOSPACE);
            plain.setText(value);
            plain.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            frame.addView(plain, new FrameLayout.LayoutParams(Math.round(400 * activity.getResources().getDisplayMetrics().density), -2));
            activity.setContentView(frame);
            controller.visible();
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
            int mark = shadow.getSentAccessibilityEvents().size();
            for (int dp : new int[] {390, 150}) { final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) plain.getLayoutParams(); lp.width = Math.round(dp * activity.getResources().getDisplayMetrics().density); plain.setLayoutParams(lp); ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS); }
            final int plainEvents = shadow.getSentAccessibilityEvents().size() - mark;

            final ViewerUrlTextView field = field(controller, 400, value);
            field.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
            mark = shadow.getSentAccessibilityEvents().size();
            relayout(field, 390);
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
            final int unchanged = shadow.getSentAccessibilityEvents().size() - mark;
            relayout(field, 150);
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
            final int both = shadow.getSentAccessibilityEvents().size() - mark;
            mark = shadow.getSentAccessibilityEvents().size();
            field.setText(value + "?q=1");
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
            final int changed = shadow.getSentAccessibilityEvents().size() - mark;
            System.out.println("A11Y-EVENTS live region: plain TextView two relayouts " + plainEvents + "; owner relayout without a rebuild " + unchanged + "; owner both relayouts (second rebuilds the same text) " + both + "; genuinely changed text " + changed);
            assertEquals("a relayout that rebuilds nothing sends what a plain live-region TextView sends", plainEvents / 2, unchanged);
            // cycle 8 (R8): the rebuild is an in-place unit swap, not a setText, so it adds no notification at all
            assertEquals("the same-text rebuild sends exactly what a plain live-region TextView sends (" + both + " vs plain " + plainEvents + ")", plainEvents, both);
            assertTrue("a genuine change is announced to a live region", changed > 0);
        } finally { controller.pause().stop().destroy(); }
    }

    // ---- Emergency splitting ----------------------------------------------------------------------------------------------------------

    private static ViewerUrlTextView fixed(String value, ViewerUrlBreaks.Kind kind, boolean zorro, int dp, float scale) {
        final ViewerUrlTextView view = new ViewerUrlTextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13 * scale);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        view.setSkinForTest(zorro);
        view.setKind(kind);
        view.setText(value);
        view.unbounded();
        final int w = Math.round(dp * view.getResources().getDisplayMetrics().density);
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        return view;
    }

    @Test public void anOverWideUnitIsCutAtItsOwnHyphenOrUnderscoreBeforeAnyMidWordCut() {
        final String[][] fixtures = {
                {"HOST", "very-long-subdomain-name.example.invalid"},       // Clear compact header: the unit "very-long-subdomain-name." is wider than the line
                {"URL", "https://very-long-subdomain-name.example.invalid/some_long_path_segment_name/file"},
                {"FILE", "website-very-long-subdomain-name_example_invalid-v_25-10-2026_18-39-43.mht"},
                {"PATH", "/storage/emulated/0/Download/website_very_long_subdomain_name.example.invalid-v_19-10-2026.mht"}};
        int cutsAtInternalBoundaries = 0;
        final java.util.List<String> findings = new java.util.ArrayList<>(), unavoidable = new java.util.ArrayList<>();
        for (boolean zorro : new boolean[] {false, true}) for (String[] fixture : fixtures) for (float scale : new float[] {1f, 2f}) for (int dp = 60; dp <= 260; dp += 2) {
            final ViewerUrlBreaks.Kind kind = ViewerUrlBreaks.Kind.valueOf(fixture[0]);
            final ViewerUrlTextView view = fixed(fixture[1], kind, zorro, dp, scale);
            ViewerTextProbes.scan((zorro ? "E " : "B ") + kind + " " + dp + "dp x" + scale, view, findings, unavoidable);
            assertEquals(fixture[1], view.getText().toString());
            final String text = view.getText().toString();
            for (int line = 0; line < view.getLineCount() - 1; line++) {
                final int end = view.getLayout().getLineEnd(line);
                if (end > 0 && end < text.length() && (text.charAt(end - 1) == '-' || text.charAt(end - 1) == '_') && Character.isLetterOrDigit(text.charAt(end))) cutsAtInternalBoundaries++;
            }
        }
        assertTrue("no avoidable mid-word cut where an internal hyphen or underscore boundary fits: " + findings.subList(0, Math.min(8, findings.size())), findings.isEmpty());
        assertTrue("the internal boundaries are actually used (" + cutsAtInternalBoundaries + " line ends)", cutsAtInternalBoundaries > 100);
    }

    @Test public void aTokenWithNoInternalBoundaryIsCutByThePlatformAtACharacterAndKeepsComplexClustersWhole() {
        // ASCII: no span per character, and the cut may fall at any character; the characters are untouched and every one is laid out
        final String ascii = "https://example.invalid/" + "abcdefghijklmnopqrstuvwxyz".repeat(8);
        final ViewerUrlTextView view = fixed(ascii, ViewerUrlBreaks.Kind.URL, true, 90, 1f);
        assertTrue("an unbroken ASCII token is not covered by per-character spans (" + view.unitSpans() + ")", view.unitSpans() <= 3);
        assertTrue(view.getLineCount() > 3);
        assertEquals(ascii.length(), view.getLayout().getLineEnd(view.getLineCount() - 1));
        // Indic conjuncts, combining marks and ZWJ emoji are atomic inside such a piece even though the platform alone would not keep them whole
        final String complex = "https://example.invalid/" + "नमस्ते-क्षत्रिय".repeat(2) + "संस्कृतभाषा".repeat(6) + "e\u0301".repeat(10) + "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67".repeat(4);
        final java.util.List<String> findings = new java.util.ArrayList<>(), unavoidable = new java.util.ArrayList<>();
        for (int dp = 50; dp <= 200; dp += 2) {
            final ViewerUrlTextView u = fixed(complex, ViewerUrlBreaks.Kind.URL, true, dp, 1f);
            ViewerTextProbes.scan("complex " + dp + "dp", u, findings, unavoidable);
            assertEquals(complex, u.getText().toString());
        }
        assertTrue("complex clusters stay whole: " + findings.subList(0, Math.min(6, findings.size())), findings.isEmpty());
    }

    static String query(int chars) {
        final StringBuilder b = new StringBuilder("https://example.invalid/");
        for (int i = 0; b.length() < chars; i++) b.append("seg-").append(i).append("/q=").append(i * 7).append('&');
        return b.toString();
    }
}
